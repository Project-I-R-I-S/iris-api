package com.iris.nutrition;

import com.iris.nutrition.dto.FoodSearchResult;

import java.util.List;
import java.util.UUID;

/**
 * One place {@link FoodSearchService} can look foods up in. Implementations
 * should throw on failure; the orchestrator isolates each source so one
 * outage never fails the whole search.
 */
public interface FoodSource {

    /** Short id used in {@link FoodSearchResult#source()} and logs. */
    String name();

    /** External sources run in parallel under a time budget; local ones run inline. */
    boolean external();

    List<FoodSearchResult> search(UUID userId, String query);
}
