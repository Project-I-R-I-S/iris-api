package com.iris.nutrition.dto;

import java.math.BigDecimal;

/**
 * A food/drink match returned by {@code GET /api/v1/nutrition/food-search}, used
 * to prepopulate {@link FoodEntryRequest}'s nutrition fields when the user picks
 * a search result instead of typing calories/macros by hand. Fields mirror
 * {@link FoodEntryResponse} (minus the entry-specific id/mealType/notes/consumedAt)
 * so the mobile client can reuse one nutrition-fields shape for both.
 *
 * <p>Nutrient values are per {@code baseServingSize} {@code baseServingUnit},
 * which is always 100 g or 100 ml (USDA's search basis). {@code suggestedServingSize}
 * and {@code suggestedServingUnit} carry the product label's serving when USDA
 * has one (Branded foods), so the client can default to it and scale.
 *
 * <p>{@code sourceId} is prefixed with the data source ("usda:173944") so more
 * sources (Nutritionix, Edamam) can be added later behind the same shape.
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
        String suggestedServingUnit
) { }
