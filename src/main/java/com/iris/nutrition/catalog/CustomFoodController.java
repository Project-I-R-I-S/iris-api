package com.iris.nutrition.catalog;

import com.iris.common.security.AuthenticatedUser;
import com.iris.nutrition.catalog.dto.CustomFoodRequest;
import com.iris.nutrition.catalog.dto.CustomFoodResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/** The signed-in user's custom foods and recipes. They also appear first in food search. */
@RestController
@RequestMapping("/api/v1/nutrition/foods")
public class CustomFoodController {

    private final FoodCatalogService catalog;

    public CustomFoodController(FoodCatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping
    public List<CustomFoodResponse> list() {
        return catalog.listCustom(AuthenticatedUser.currentUserId());
    }

    @PostMapping
    public ResponseEntity<CustomFoodResponse> create(@RequestBody @Valid CustomFoodRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(catalog.createCustom(AuthenticatedUser.currentUserId(), req));
    }

    @PutMapping("/{id}")
    public CustomFoodResponse update(@PathVariable UUID id, @RequestBody @Valid CustomFoodRequest req) {
        return catalog.updateCustom(AuthenticatedUser.currentUserId(), id, req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        catalog.deleteCustom(AuthenticatedUser.currentUserId(), id);
    }
}
