package com.iris.nutrition.catalog.importer;

import com.iris.nutrition.catalog.FoodRepository;
import com.iris.nutrition.catalog.model.Food;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Imports the Indian Nutrient Databank (INDB.xlsx: about 1,000 cooked Indian
 * recipes with nutrients per 100 g plus a household serving such as "katori")
 * into the {@code foods} catalog. Idempotent: rows are upserted by food_code.
 *
 * <p>Licensing: the INDB repository carries no licence file and is derived from
 * ICMR-NIN tables. The spreadsheet is therefore not committed to this repo; it is
 * loaded from a local path. Get permission from the INDB authors / ICMR-NIN
 * before redistributing it or launching publicly.
 */
@Component
public class IndbImporter {

    private static final Logger log = LoggerFactory.getLogger(IndbImporter.class);
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final FoodRepository foodRepository;

    public IndbImporter(FoodRepository foodRepository) {
        this.foodRepository = foodRepository;
    }

    @Transactional
    public int importFile(Path file) throws IOException {
        List<Map<String, String>> rows = XlsxReader.readFirstSheet(file);
        int imported = 0;
        for (Map<String, String> row : rows) {
            Optional<Food> mapped = toFood(row);
            if (mapped.isEmpty()) continue;
            Food incoming = mapped.get();
            Food food = foodRepository.findBySourceAndSourceCode(Food.SOURCE_INDB, incoming.getSourceCode())
                    .orElseGet(() -> Food.builder().source(Food.SOURCE_INDB).sourceCode(incoming.getSourceCode()).build());
            copy(incoming, food);
            food.refreshSearchText();
            foodRepository.save(food);
            imported++;
        }
        log.info("INDB import: {} foods upserted from {} rows", imported, rows.size());
        return imported;
    }

    /** Maps one INDB row; empty when the row has no code or name. */
    static Optional<Food> toFood(Map<String, String> row) {
        String code = trim(row.get("food_code"));
        String name = trim(row.get("food_name"));
        if (code == null || name == null) return Optional.empty();

        BigDecimal kcal = num(row.get("energy_kcal"));
        Food food = Food.builder()
                .source(Food.SOURCE_INDB)
                .sourceCode(code)
                .name(name.length() > 255 ? name.substring(0, 255) : name)
                .basisAmount(HUNDRED)
                .basisUnit("g")
                .calories(kcal)
                .proteinG(num(row.get("protein_g")))
                .carbsG(num(row.get("carb_g")))
                .fatG(num(row.get("fat_g")))
                .fiberG(num(row.get("fibre_g")))
                .sugarG(num(row.get("freesugar_g")))
                .sodiumMg(num(row.get("sodium_mg")))
                .build();

        // The serving's weight isn't a column; derive it from any nutrient that is
        // reported both per 100 g and per serving (serving/100g x 100).
        String servingLabel = trim(row.get("servings_unit"));
        BigDecimal servingGrams = servingGrams(row);
        if (servingLabel != null && servingGrams != null) {
            food.setServingLabel(servingLabel.length() > 64 ? servingLabel.substring(0, 64) : servingLabel);
            food.setServingAmount(servingGrams);
        }
        return Optional.of(food);
    }

    static BigDecimal servingGrams(Map<String, String> row) {
        for (String nutrient : List.of("energy_kcal", "carb_g", "protein_g", "fat_g")) {
            BigDecimal per100 = num(row.get(nutrient));
            BigDecimal perServing = num(row.get("unit_serving_" + nutrient));
            if (per100 != null && perServing != null && per100.signum() > 0 && perServing.signum() > 0) {
                BigDecimal grams = perServing.multiply(HUNDRED).divide(per100, 0, RoundingMode.HALF_UP);
                return grams.signum() > 0 ? grams : null;
            }
        }
        return null;
    }

    private static void copy(Food from, Food to) {
        to.setName(from.getName());
        to.setBasisAmount(from.getBasisAmount());
        to.setBasisUnit(from.getBasisUnit());
        to.setCalories(from.getCalories());
        to.setProteinG(from.getProteinG());
        to.setCarbsG(from.getCarbsG());
        to.setFatG(from.getFatG());
        to.setFiberG(from.getFiberG());
        to.setSugarG(from.getSugarG());
        to.setSodiumMg(from.getSodiumMg());
        to.setServingLabel(from.getServingLabel());
        to.setServingAmount(from.getServingAmount());
    }

    private static String trim(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    static BigDecimal num(String raw) {
        String s = trim(raw);
        if (s == null || s.equalsIgnoreCase("NA") || s.equalsIgnoreCase("N") || s.equalsIgnoreCase("Tr")) return null;
        try {
            return new BigDecimal(s).setScale(2, RoundingMode.HALF_UP);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
