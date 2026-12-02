package com.iris.nutrition;

import com.iris.nutrition.dto.FoodPortion;
import com.iris.nutrition.dto.FoodSearchResult;
import com.iris.nutrition.dto.OffSearchResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Open Food Facts: crowd-sourced packaged products (Haldiram's, Amul, Parle ...),
 * filtered to one country by default. Data is ODbL; the mobile app shows the
 * source on every result. OFF asks clients to identify themselves with a
 * User-Agent naming the app and a contact.
 */
@Component
public class OpenFoodFactsSource implements FoodSource {

    private static final int PAGE_SIZE = 8;
    private static final BigDecimal PER_100 = BigDecimal.valueOf(100);
    private static final BigDecimal THOUSAND = BigDecimal.valueOf(1000);
    private static final String FIELDS = "code,product_name,brands,nutriments,serving_quantity,serving_quantity_unit";

    private final RestClient client;
    private final String country;
    private final SearchCache<FoodSearchResult> cache = new SearchCache<>(200, 30 * 60 * 1000L);

    public OpenFoodFactsSource(RestClient.Builder restClientBuilder,
                               @Value("${iris.nutrition.open-food-facts.base-url}") String baseUrl,
                               @Value("${iris.nutrition.open-food-facts.country:}") String country,
                               @Value("${iris.nutrition.open-food-facts.user-agent}") String userAgent) {
        this.client = restClientBuilder.baseUrl(baseUrl).defaultHeader(HttpHeaders.USER_AGENT, userAgent).build();
        this.country = country == null ? "" : country.trim();
    }

    @Override
    public String name() {
        return "off";
    }

    @Override
    public boolean external() {
        return true;
    }

    @Override
    public List<FoodSearchResult> search(UUID userId, String query) {
        String key = query.trim().toLowerCase();
        var cached = cache.get(key);
        if (cached.isPresent()) return cached.get();

        OffSearchResponse response = client.get()
                .uri(b -> {
                    b.path("/cgi/search.pl")
                            .queryParam("search_terms", key)
                            .queryParam("search_simple", 1)
                            .queryParam("action", "process")
                            .queryParam("json", 1)
                            .queryParam("page_size", PAGE_SIZE)
                            .queryParam("fields", FIELDS);
                    if (!country.isEmpty()) {
                        b.queryParam("tagtype_0", "countries")
                                .queryParam("tag_contains_0", "contains")
                                .queryParam("tag_0", country);
                    }
                    return b.build();
                })
                .retrieve()
                .body(OffSearchResponse.class);

        List<FoodSearchResult> results = response == null || response.products() == null
                ? List.of()
                : response.products().stream().map(this::toResult).filter(r -> r != null).toList();
        cache.put(key, results);
        return results;
    }

    private FoodSearchResult toResult(OffSearchResponse.OffProduct p) {
        if (p.productName() == null || p.productName().isBlank()) return null;
        Map<String, Object> n = p.nutriments() == null ? Map.of() : p.nutriments();
        BigDecimal kcal = number(n.get("energy-kcal_100g"));
        BigDecimal protein = number(n.get("proteins_100g"));
        BigDecimal carbs = number(n.get("carbohydrates_100g"));
        BigDecimal fat = number(n.get("fat_100g"));
        if (kcal == null && protein == null && carbs == null && fat == null) return null; // nothing useful to log
        if (!plausible(kcal, protein, carbs, fat)) return null; // crowd-sourced entry contradicts itself

        // OFF reports sodium and caffeine in grams per 100 g; we use milligrams.
        BigDecimal sodiumMg = toMilli(number(n.get("sodium_100g")));
        BigDecimal caffeineMg = toMilli(number(n.get("caffeine_100g")));

        String unit = "ml".equalsIgnoreCase(trimToNull(p.servingQuantityUnit())) ? "ml" : "g";
        BigDecimal serving = number(p.servingQuantity());
        List<FoodPortion> portions = new ArrayList<>();
        if (serving != null && serving.signum() > 0) {
            portions.add(new FoodPortion("1 serving (" + serving.setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + " " + unit + ")", serving));
        }
        portions.add(new FoodPortion("100 " + unit, PER_100));

        return new FoodSearchResult(
                "off:" + p.code(),
                p.productName().trim(),
                firstBrand(p.brands()),
                PER_100,
                unit,
                kcal,
                protein,
                carbs,
                fat,
                number(n.get("fiber_100g")),
                number(n.get("sugars_100g")),
                sodiumMg,
                caffeineMg,
                serving != null && serving.signum() > 0 ? serving : null,
                serving != null && serving.signum() > 0 ? unit : null,
                name(),
                portions,
                null
        );
    }

    /**
     * Energy should roughly match 4 kcal/g protein and carbs + 9 kcal/g fat.
     * Entries that are off by more than half (e.g. a biscuit at 3 kcal/100 g)
     * are crowd-sourced typos and are dropped rather than logged.
     */
    static boolean plausible(BigDecimal kcal, BigDecimal protein, BigDecimal carbs, BigDecimal fat) {
        if (kcal == null || protein == null || carbs == null || fat == null) return true;
        double expected = 4 * protein.doubleValue() + 4 * carbs.doubleValue() + 9 * fat.doubleValue();
        if (expected < 20) return true; // drinks/very light foods: too small to judge
        return Math.abs(kcal.doubleValue() - expected) / expected <= 0.5;
    }

    static BigDecimal number(Object raw) {
        if (raw == null) return null;
        if (raw instanceof Number num) return new BigDecimal(num.toString()).setScale(2, RoundingMode.HALF_UP);
        String s = raw.toString().trim().replace(',', '.');
        if (s.isEmpty()) return null;
        try {
            return new BigDecimal(s).setScale(2, RoundingMode.HALF_UP);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static BigDecimal toMilli(BigDecimal grams) {
        return grams == null ? null : grams.multiply(THOUSAND).setScale(2, RoundingMode.HALF_UP);
    }

    private static String firstBrand(String brands) {
        if (brands == null || brands.isBlank()) return null;
        return brands.split(",")[0].trim();
    }

    private static String trimToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
