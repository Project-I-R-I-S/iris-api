package com.iris.nutrition;

import com.iris.common.security.AuthenticatedUser;
import com.iris.nutrition.dto.FoodSearchResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Hybrid food lookup for the Add Food screen (see {@link FoodSearchService}):
 * the user's own foods, the Indian Nutrient Databank, Open Food Facts and USDA.
 */
@RestController
@RequestMapping("/api/v1/nutrition/food-search")
public class FoodSearchController {

    private static final int MAX_QUERY_LENGTH = 100;

    private final FoodSearchService foodSearchService;

    public FoodSearchController(FoodSearchService foodSearchService) {
        this.foodSearchService = foodSearchService;
    }

    @GetMapping
    public List<FoodSearchResult> search(@RequestParam String query,
                                         @RequestParam(defaultValue = "all") String scope) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        String q = query.length() > MAX_QUERY_LENGTH ? query.substring(0, MAX_QUERY_LENGTH) : query;
        return foodSearchService.search(AuthenticatedUser.currentUserId(), q, "local".equalsIgnoreCase(scope));
    }
}
