package com.iris.nutrition.catalog;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.iris.common.exception.ResourceNotFoundException;
import com.iris.nutrition.catalog.dto.CustomFoodRequest;
import com.iris.nutrition.catalog.dto.CustomFoodResponse;
import com.iris.nutrition.catalog.dto.RecipeIngredient;
import com.iris.nutrition.catalog.model.Food;
import com.iris.nutrition.dto.DishIngredient;
import com.iris.nutrition.dto.FoodPortion;
import com.iris.nutrition.dto.FoodSearchResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

/**
 * The food catalog: shared reference foods (Indian Nutrient Databank) plus each
 * user's custom foods and recipes. Owns search over the catalog and the recipe
 * maths (sum ingredients, divide by servings).
 */
@Service
public class FoodCatalogService {

    static final int MAX_CUSTOM_FOODS = 500;
    private static final String SERVING = "serving";

    private final FoodRepository foodRepository;
    private final ObjectMapper objectMapper;

    public FoodCatalogService(FoodRepository foodRepository, ObjectMapper objectMapper) {
        this.foodRepository = foodRepository;
        this.objectMapper = objectMapper;
    }

    // ------------------------------------------------------------------ search

    @Transactional(readOnly = true)
    public List<FoodSearchResult> search(UUID userId, String query, int limit) {
        String q = SearchNormalizer.normalize(query);
        if (q.length() < 2) return List.of();
        String like = q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return foodRepository.search(userId, q, like, limit).stream().map(FoodCatalogService::toSearchResult).toList();
    }

    private static final ObjectMapper JSON = new ObjectMapper();

    static FoodSearchResult toSearchResult(Food f) {
        List<FoodPortion> portions = new ArrayList<>();
        if (f.getPortionsJson() != null) {
            for (StoredPortion p : read(f.getPortionsJson(), new TypeReference<List<StoredPortion>>() { }, List.of())) {
                portions.add(new FoodPortion(portionLabel(p.label(), p.grams(), f.getBasisUnit()), p.grams()));
            }
        }
        if (f.getServingLabel() != null && f.getServingAmount() != null) {
            portions.add(new FoodPortion(portionLabel(f.getServingLabel(), f.getServingAmount(), f.getBasisUnit()),
                    f.getServingAmount()));
        }
        boolean massBased = "g".equals(f.getBasisUnit()) || "ml".equals(f.getBasisUnit());
        if (massBased) {
            portions.add(new FoodPortion("100 " + f.getBasisUnit(), BigDecimal.valueOf(100)));
        } else if (portions.isEmpty()) {
            portions.add(new FoodPortion("1 " + f.getBasisUnit(), f.getBasisAmount()));
        }
        FoodPortion first = portions.get(0);
        boolean custom = Food.SOURCE_CUSTOM.equals(f.getSource());
        List<DishIngredient> ingredients = Food.SOURCE_DISH.equals(f.getSource()) && f.getRecipeJson() != null
                ? read(f.getRecipeJson(), new TypeReference<List<DishIngredient>>() { }, null)
                : null;
        return new FoodSearchResult(
                custom ? "custom:" + f.getId() : f.getSource() + ":" + f.getSourceCode(),
                f.getName(),
                f.getBrand(),
                f.getBasisAmount(),
                f.getBasisUnit(),
                f.getCalories(), f.getProteinG(), f.getCarbsG(), f.getFatG(),
                f.getFiberG(), f.getSugarG(), f.getSodiumMg(), f.getCaffeineMg(),
                first.amount(), f.getBasisUnit(),
                f.getSource(),
                portions,
                ingredients);
    }

    /** A household portion as stored in {@code portions_json}. */
    record StoredPortion(String label, BigDecimal grams) { }

    private static <T> T read(String json, TypeReference<T> type, T fallback) {
        try {
            return JSON.readValue(json, type);
        } catch (JsonProcessingException e) {
            return fallback;
        }
    }

    private static String portionLabel(String label, BigDecimal amount, String unit) {
        boolean massBased = "g".equals(unit) || "ml".equals(unit);
        String base = label.matches("^\\d.*") ? label : "1 " + label;
        if (!massBased || base.contains("(")) return base;
        return base + " (" + amount.setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + " " + unit + ")";
    }

    // ------------------------------------------------------------------ custom foods

    @Transactional(readOnly = true)
    public List<CustomFoodResponse> listCustom(UUID userId) {
        return foodRepository.findByOwnerUserIdOrderByNameAsc(userId).stream().map(this::toResponse).toList();
    }

    @Transactional
    public CustomFoodResponse createCustom(UUID userId, CustomFoodRequest req) {
        if (foodRepository.findByOwnerUserIdOrderByNameAsc(userId).size() >= MAX_CUSTOM_FOODS) {
            throw new IllegalArgumentException("You can save up to " + MAX_CUSTOM_FOODS + " custom foods.");
        }
        Food food = Food.builder().source(Food.SOURCE_CUSTOM).ownerUserId(userId).build();
        apply(food, req);
        return toResponse(foodRepository.save(food));
    }

    @Transactional
    public CustomFoodResponse updateCustom(UUID userId, UUID foodId, CustomFoodRequest req) {
        Food food = loadOwned(userId, foodId);
        apply(food, req);
        return toResponse(food);
    }

    @Transactional
    public void deleteCustom(UUID userId, UUID foodId) {
        foodRepository.delete(loadOwned(userId, foodId));
    }

    private Food loadOwned(UUID userId, UUID foodId) {
        return foodRepository.findByIdAndOwnerUserId(foodId, userId)
                .orElseThrow(() -> ResourceNotFoundException.forId("Custom food", foodId));
    }

    private void apply(Food food, CustomFoodRequest req) {
        food.setName(req.name().trim());
        food.setBrand(blankToNull(req.brand()));
        if (req.isRecipe()) {
            applyRecipe(food, req);
        } else {
            if (req.basisAmount() == null || blankToNull(req.basisUnit()) == null) {
                throw new IllegalArgumentException("Give either ingredients, or basisAmount and basisUnit.");
            }
            food.setBasisAmount(req.basisAmount());
            food.setBasisUnit(req.basisUnit().trim());
            food.setCalories(req.calories());
            food.setProteinG(req.proteinG());
            food.setCarbsG(req.carbsG());
            food.setFatG(req.fatG());
            food.setFiberG(req.fiberG());
            food.setSugarG(req.sugarG());
            food.setSodiumMg(req.sodiumMg());
            food.setCaffeineMg(req.caffeineMg());
            food.setServingLabel(blankToNull(req.servingLabel()));
            food.setServingAmount(food.getServingLabel() == null ? null : req.servingAmount());
            food.setServings(null);
            food.setRecipeJson(null);
        }
        food.refreshSearchText();
    }

    /** Recipe nutrition per serving = sum(ingredient nutrient x amount / basisAmount) / servings. */
    private void applyRecipe(Food food, CustomFoodRequest req) {
        int servings = req.servings() == null ? 1 : req.servings();
        List<RecipeIngredient> ingredients = req.ingredients();
        food.setBasisAmount(BigDecimal.ONE);
        food.setBasisUnit(SERVING);
        food.setCalories(perServing(ingredients, RecipeIngredient::calories, servings));
        food.setProteinG(perServing(ingredients, RecipeIngredient::proteinG, servings));
        food.setCarbsG(perServing(ingredients, RecipeIngredient::carbsG, servings));
        food.setFatG(perServing(ingredients, RecipeIngredient::fatG, servings));
        food.setFiberG(perServing(ingredients, RecipeIngredient::fiberG, servings));
        food.setSugarG(perServing(ingredients, RecipeIngredient::sugarG, servings));
        food.setSodiumMg(perServing(ingredients, RecipeIngredient::sodiumMg, servings));
        food.setCaffeineMg(perServing(ingredients, RecipeIngredient::caffeineMg, servings));
        food.setServingLabel(blankToNull(req.servingLabel()) == null ? "serving" : req.servingLabel().trim());
        food.setServingAmount(BigDecimal.ONE);
        food.setServings(servings);
        try {
            food.setRecipeJson(objectMapper.writeValueAsString(ingredients));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not store recipe ingredients", e);
        }
        if (food.getRecipeJson().length() > 16_000) {
            throw new IllegalArgumentException("Recipe is too large. Use fewer or shorter ingredient names.");
        }
    }

    /** Null when no ingredient reports this nutrient, so "unknown" isn't shown as zero. */
    static BigDecimal perServing(List<RecipeIngredient> ingredients,
                                 Function<RecipeIngredient, BigDecimal> nutrient,
                                 int servings) {
        BigDecimal total = null;
        for (RecipeIngredient i : ingredients) {
            BigDecimal value = nutrient.apply(i);
            if (value == null) continue;
            BigDecimal contribution = value.multiply(i.amount()).divide(i.basisAmount(), 6, RoundingMode.HALF_UP);
            total = total == null ? contribution : total.add(contribution);
        }
        return total == null ? null : total.divide(BigDecimal.valueOf(servings), 2, RoundingMode.HALF_UP);
    }

    private CustomFoodResponse toResponse(Food f) {
        List<RecipeIngredient> ingredients = null;
        if (f.getRecipeJson() != null) {
            try {
                ingredients = objectMapper.readValue(f.getRecipeJson(), new TypeReference<>() { });
            } catch (JsonProcessingException e) {
                ingredients = List.of();
            }
        }
        return new CustomFoodResponse(f.getId(), f.getName(), f.getBrand(), f.getBasisAmount(), f.getBasisUnit(),
                f.getCalories(), f.getProteinG(), f.getCarbsG(), f.getFatG(), f.getFiberG(), f.getSugarG(),
                f.getSodiumMg(), f.getCaffeineMg(), f.getServingLabel(), f.getServingAmount(), f.getServings(),
                ingredients, f.getCreatedAt());
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
