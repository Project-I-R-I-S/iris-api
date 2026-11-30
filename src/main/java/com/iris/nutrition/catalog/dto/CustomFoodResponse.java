package com.iris.nutrition.catalog.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CustomFoodResponse(
        UUID id,
        String name,
        String brand,
        BigDecimal basisAmount,
        String basisUnit,
        BigDecimal calories,
        BigDecimal proteinG,
        BigDecimal carbsG,
        BigDecimal fatG,
        BigDecimal fiberG,
        BigDecimal sugarG,
        BigDecimal sodiumMg,
        BigDecimal caffeineMg,
        String servingLabel,
        BigDecimal servingAmount,
        Integer servings,
        List<RecipeIngredient> ingredients,
        Instant createdAt
) { }
