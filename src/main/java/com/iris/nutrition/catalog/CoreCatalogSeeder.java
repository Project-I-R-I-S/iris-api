package com.iris.nutrition.catalog;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.iris.nutrition.catalog.model.Food;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Keeps the shared core foods and dishes in the {@code foods} table in step with
 * the bundled catalog ({@link CoreCatalog}) on every startup: inserts new rows,
 * updates changed ones and removes ones dropped from the files. Unchanged rows
 * cost a read and no write. Disable with {@code iris.catalog.seed=false}.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "iris.catalog.seed", havingValue = "true", matchIfMissing = true)
public class CoreCatalogSeeder implements ApplicationRunner {

    private final FoodRepository foodRepository;
    private final ObjectMapper objectMapper;

    public CoreCatalogSeeder(FoodRepository foodRepository, ObjectMapper objectMapper) {
        this.foodRepository = foodRepository;
        this.objectMapper = objectMapper;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        CoreCatalog catalog = CoreCatalog.loadFromClasspath(objectMapper);

        Set<String> coreCodes = new HashSet<>();
        for (CoreCatalog.CoreFood f : catalog.foods()) {
            coreCodes.add(f.code());
            Food food = load(Food.SOURCE_CORE, f.code());
            food.setName(f.name());
            food.setBasisAmount(BigDecimal.valueOf(100));
            food.setBasisUnit("g");
            setNutrients(food, f.per100g());
            food.setServingLabel(null);
            food.setServingAmount(null);
            food.setPortionsJson(json(f.portions()));
            food.refreshSearchText(f.aliases());
            foodRepository.save(food);
        }

        Set<String> dishCodes = new HashSet<>();
        for (CoreCatalog.Dish d : catalog.dishes()) {
            dishCodes.add(d.code());
            Food food = load(Food.SOURCE_DISH, d.code());
            food.setName(d.name());
            food.setBasisAmount(BigDecimal.ONE);
            food.setBasisUnit("serving");
            setNutrients(food, d.perServing());
            food.setServingLabel(d.serving());
            food.setServingAmount(BigDecimal.ONE);
            food.setRecipeJson(json(d.ingredients()));
            food.refreshSearchText(d.aliases());
            foodRepository.save(food);
        }

        int removed = removeStale(Food.SOURCE_CORE, coreCodes) + removeStale(Food.SOURCE_DISH, dishCodes);
        log.info("Food catalog ready: {} core foods, {} dishes{}", coreCodes.size(), dishCodes.size(),
                removed > 0 ? ", removed " + removed + " old entries" : "");
    }

    private Food load(String source, String code) {
        return foodRepository.findBySourceAndSourceCode(source, code)
                .orElseGet(() -> Food.builder().source(source).sourceCode(code).build());
    }

    private int removeStale(String source, Set<String> keep) {
        List<Food> stale = foodRepository.findBySource(source).stream()
                .filter(f -> !keep.contains(f.getSourceCode()))
                .toList();
        foodRepository.deleteAll(stale);
        return stale.size();
    }

    private static void setNutrients(Food food, CoreCatalog.Nutrients n) {
        food.setCalories(n.calories());
        food.setProteinG(n.proteinG());
        food.setCarbsG(n.carbsG());
        food.setFatG(n.fatG());
        food.setFiberG(n.fiberG());
        food.setSugarG(n.sugarG());
        food.setSodiumMg(n.sodiumMg());
        food.setCaffeineMg(n.caffeineMg());
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not serialise catalog data", e);
        }
    }
}
