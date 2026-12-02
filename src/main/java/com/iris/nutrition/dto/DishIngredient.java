package com.iris.nutrition.dto;

import java.math.BigDecimal;

/**
 * One adjustable ingredient of a dish search result (e.g. "Eggs: 2 egg").
 *
 * <p>{@code qty} is the default amount in {@code unit}, which is either "g" or a
 * household portion of the ingredient ("egg", "tsp", "slice"); one unit weighs
 * {@code unitGrams} grams. The client steps {@code qty} by {@code step} and
 * recomputes nutrition as {@code per100g * qty * unitGrams / 100}. The nutrient
 * fields are per 100 g and null when the source doesn't report them.
 */
public record DishIngredient(
        String code,
        String name,
        BigDecimal qty,
        String unit,
        BigDecimal unitGrams,
        BigDecimal step,
        BigDecimal calories,
        BigDecimal proteinG,
        BigDecimal carbsG,
        BigDecimal fatG,
        BigDecimal fiberG,
        BigDecimal sugarG,
        BigDecimal sodiumMg,
        BigDecimal caffeineMg
) {
    /** Grams of this ingredient at its current {@code qty}. */
    public BigDecimal grams() {
        return qty.multiply(unitGrams);
    }
}
