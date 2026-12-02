package com.iris.nutrition.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * A food/drink match returned by {@code GET /api/v1/nutrition/food-search}, used
 * to prepopulate {@link FoodEntryRequest}'s nutrition fields when the user picks
 * a search result instead of typing calories/macros by hand.
 *
 * <p>Nutrient values are per {@code baseServingSize} {@code baseServingUnit}
 * (100 g / 100 ml for reference and packaged foods, or e.g. 1 serving for a
 * user's recipe). {@code portions} lists named amounts in that same unit, so the
 * client can offer "1 katori" or "1 bar" and scale linearly.
 *
 * <p>{@code source} is one of {@code custom}, {@code dish}, {@code core} (bundled
 * USDA ingredients), {@code indb}, {@code off} (Open Food Facts) or {@code usda};
 * {@code sourceId} is prefixed with it ("usda:173944").
 *
 * <p>{@code ingredients} is set for dishes only (base unit: 1 serving): the
 * adjustable ingredients whose sum gives the nutrient values, so the client can
 * change e.g. the number of eggs in an omelette. Null otherwise.
 * {@code suggestedServingSize}/{@code Unit} are kept for older clients and mirror
 * the first portion.
 */
public record FoodSearchResult(
        String sourceId,
        String name,
        String brand,
        BigDecimal baseServingSize,
        String baseServingUnit,
        BigDecimal calories,
        BigDecimal proteinG,
        BigDecimal carbsG,
        BigDecimal fatG,
        BigDecimal fiberG,
        BigDecimal sugarG,
        BigDecimal sodiumMg,
        BigDecimal caffeineMg,
        BigDecimal suggestedServingSize,
        String suggestedServingUnit,
        String source,
        List<FoodPortion> portions,
        List<DishIngredient> ingredients
) {
    /** Lower-cased name + brand, used to drop the same product reported by two sources. */
    public String dedupeKey() {
        return (name == null ? "" : name.trim().toLowerCase()) + "|" + (brand == null ? "" : brand.trim().toLowerCase());
    }
}
