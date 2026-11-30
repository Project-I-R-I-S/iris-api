package com.iris.nutrition.catalog.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * One ingredient of a recipe. The client copies the nutrition of whatever it
 * picked (a search result from any source, or typed values): nutrients are for
 * {@code basisAmount unit}, and {@code amount} is how much of it (same unit)
 * went into the whole recipe.
 */
public record RecipeIngredient(
        @NotBlank @Size(max = 255) String name,
        @NotNull @Positive BigDecimal amount,
        @NotNull @Positive BigDecimal basisAmount,
        @NotBlank @Size(max = 32) String unit,
        @PositiveOrZero BigDecimal calories,
        @PositiveOrZero BigDecimal proteinG,
        @PositiveOrZero BigDecimal carbsG,
        @PositiveOrZero BigDecimal fatG,
        @PositiveOrZero BigDecimal fiberG,
        @PositiveOrZero BigDecimal sugarG,
        @PositiveOrZero BigDecimal sodiumMg,
        @PositiveOrZero BigDecimal caffeineMg
) { }
