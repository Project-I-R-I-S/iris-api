package com.iris.nutrition;

import com.iris.nutrition.dto.FoodPortion;
import com.iris.nutrition.dto.FoodSearchResult;
import com.iris.nutrition.dto.UsdaSearchResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * USDA FoodData Central: broad coverage of generic (mostly Western) foods.
 * Lowest priority in the hybrid search.
 */
@Component
public class UsdaFoodSource implements FoodSource {

    private static final int MAX_RESULTS = 8;
    private static final BigDecimal PER_100 = BigDecimal.valueOf(100);

    // USDA's servingSizeUnit is normalised onto the mobile app's unit list
    // (AddFoodScreen SERVING_UNITS) so the unit dropdown always has a match.
    private static final List<String> KNOWN_UNITS =
            List.of("g", "kg", "mg", "ml", "l", "oz", "lb", "cup", "tbsp", "tsp", "piece(s)", "slice(s)", "serving");

    // USDA serving-unit codes -> our unit names.
    private static final Map<String, String> USDA_UNIT_ALIASES = Map.of(
            "grm", "g",
            "mlt", "ml"
    );

    // USDA nutrientName -> FoodSearchResult field. Matched by name rather than
    // nutrientId, since ids aren't stable across USDA's data types. Energy is
    // handled separately (see isKcalEnergy) because USDA reports kcal and kJ.
    private static final Map<String, String> NUTRIENT_NAME_TO_FIELD = Map.of(
            "Protein", "proteinG",
            "Carbohydrate, by difference", "carbsG",
            "Total lipid (fat)", "fatG",
            "Fiber, total dietary", "fiberG",
            "Sugars, total including NLEA", "sugarG",
            "Sodium, Na", "sodiumMg",
            "Caffeine", "caffeineMg"
    );

    private final RestClient usdaClient;
    private final String apiKey;
    private final SearchCache<FoodSearchResult> cache = new SearchCache<>(200, 10 * 60 * 1000L);

    public UsdaFoodSource(RestClient.Builder restClientBuilder,
                          @Value("${iris.nutrition.usda.base-url}") String baseUrl,
                          @Value("${iris.nutrition.usda.api-key}") String apiKey) {
        this.usdaClient = restClientBuilder.baseUrl(baseUrl).build();
        this.apiKey = apiKey;
    }

    @Override
    public String name() {
        return "usda";
    }

    @Override
    public boolean external() {
        return true;
    }

    @Override
    public List<FoodSearchResult> search(UUID userId, String query) {
        return search(query);
    }

    /** Throws {@link org.springframework.web.client.RestClientException} on failure. */
    public List<FoodSearchResult> search(String query) {
        String key = query.trim().toLowerCase();
        var cached = cache.get(key);
        if (cached.isPresent()) return cached.get();

        UsdaSearchResponse response = usdaClient.get()
                .uri(uriBuilder -> uriBuilder.path("/foods/search")
                        .queryParam("query", key)
                        .queryParam("pageSize", 15)
                        .queryParam("api_key", apiKey)
                        .build())
                .retrieve()
                .body(UsdaSearchResponse.class);

        List<FoodSearchResult> results = response == null || response.foods() == null
                ? List.of()
                : response.foods().stream().limit(MAX_RESULTS).map(this::toResult).toList();
        cache.put(key, results);
        return results;
    }

    private FoodSearchResult toResult(UsdaSearchResponse.UsdaFood food) {
        Map<String, BigDecimal> macros = new HashMap<>();
        BigDecimal kcal = null;
        if (food.foodNutrients() != null) {
            for (UsdaSearchResponse.UsdaNutrient nutrient : food.foodNutrients()) {
                if (nutrient.value() == null || nutrient.nutrientName() == null) continue;
                if (isKcalEnergy(nutrient)) {
                    // Prefer the plain "Energy" row over the Atwater-factor variants.
                    if (kcal == null || nutrient.nutrientName().equals("Energy")) kcal = nutrient.value();
                    continue;
                }
                String field = NUTRIENT_NAME_TO_FIELD.get(nutrient.nutrientName());
                if (field != null) macros.put(field, nutrient.value());
            }
        }

        // USDA's search endpoint reports every nutrient per 100 g (or 100 ml),
        // for all data types, Branded included; servingSize is only a label hint.
        String servingUnit = normalizeUnit(food.servingSizeUnit());
        String baseUnit = "ml".equals(servingUnit) ? "ml" : "g";
        boolean hasLabelServing = food.servingSize() != null
                && food.servingSize().signum() > 0
                && ("g".equals(servingUnit) || "ml".equals(servingUnit));

        List<FoodPortion> portions = new ArrayList<>();
        if (hasLabelServing) {
            portions.add(new FoodPortion("1 serving (" + food.servingSize().setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + " " + baseUnit + ")",
                    food.servingSize()));
        }
        portions.add(new FoodPortion("100 " + baseUnit, PER_100));

        return new FoodSearchResult(
                "usda:" + food.fdcId(),
                food.description(),
                food.brandOwner(),
                PER_100,
                baseUnit,
                kcal,
                macros.get("proteinG"),
                macros.get("carbsG"),
                macros.get("fatG"),
                macros.get("fiberG"),
                macros.get("sugarG"),
                macros.get("sodiumMg"),
                macros.get("caffeineMg"),
                hasLabelServing ? food.servingSize() : null,
                hasLabelServing ? servingUnit : null,
                name(),
                portions,
                null
        );
    }

    private static boolean isKcalEnergy(UsdaSearchResponse.UsdaNutrient nutrient) {
        return nutrient.nutrientName().startsWith("Energy")
                && (nutrient.unitName() == null || nutrient.unitName().equalsIgnoreCase("kcal"));
    }

    private String normalizeUnit(String usdaUnit) {
        if (usdaUnit == null) return "g";
        String lower = usdaUnit.trim().toLowerCase();
        String aliased = USDA_UNIT_ALIASES.getOrDefault(lower, lower);
        return KNOWN_UNITS.contains(aliased) ? aliased : "g";
    }
}
