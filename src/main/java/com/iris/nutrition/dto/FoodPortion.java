package com.iris.nutrition.dto;

import java.math.BigDecimal;

/**
 * A named amount of a food, in the search result's {@code baseServingUnit}:
 * e.g. {@code ("1 katori", 150)} when the base unit is grams, or
 * {@code ("1 serving", 1)} for a recipe whose base unit is servings.
 */
public record FoodPortion(String label, BigDecimal amount) { }
