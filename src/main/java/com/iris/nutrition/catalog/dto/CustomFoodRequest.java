package com.iris.nutrition.catalog.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/**
 * Create or replace a custom food. Two shapes:
 * <ul>
 *   <li><b>Simple food</b>: nutrients for {@code basisAmount basisUnit}
 *       (e.g. per 1 serving, or per 100 g), plus an optional named portion.</li>
 *   <li><b>Recipe</b>: {@code ingredients} plus {@code servings}; the server sums
 *       the ingredients and stores per-serving nutrition. The basis/nutrient
 *       fields are ignored.</li>
 * </ul>
 */
public record CustomFoodRequest(
        @NotBlank @Size(max = 255) String name,
        @Size(max = 120) String brand,
        @Positive BigDecimal basisAmount,
        @Size(max = 32) String basisUnit,
        @PositiveOrZero BigDecimal calories,
        @PositiveOrZero BigDecimal proteinG,
        @PositiveOrZero BigDecimal carbsG,
        @PositiveOrZero BigDecimal fatG,
        @PositiveOrZero BigDecimal fiberG,
        @PositiveOrZero BigDecimal sugarG,
        @PositiveOrZero BigDecimal sodiumMg,
        @PositiveOrZero BigDecimal caffeineMg,
        @Size(max = 64) String servingLabel,
        @Positive BigDecimal servingAmount,
        @Valid @Size(max = 60) List<RecipeIngredient> ingredients,
        @Positive @Max(100) Integer servings
) {
    public boolean isRecipe() {
        return ingredients != null && !ingredients.isEmpty();
    }
}
