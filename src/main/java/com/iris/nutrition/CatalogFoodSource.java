package com.iris.nutrition;

import com.iris.nutrition.catalog.FoodCatalogService;
import com.iris.nutrition.dto.FoodSearchResult;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/** The user's custom foods and recipes, then imported reference foods (Indian Nutrient Databank). */
@Component
public class CatalogFoodSource implements FoodSource {

    private static final int LIMIT = 12;

    private final FoodCatalogService catalog;

    public CatalogFoodSource(FoodCatalogService catalog) {
        this.catalog = catalog;
    }

    @Override
    public String name() {
        return "catalog";
    }

    @Override
    public boolean external() {
        return false;
    }

    @Override
    public List<FoodSearchResult> search(UUID userId, String query) {
        return catalog.search(userId, query, LIMIT);
    }
}
