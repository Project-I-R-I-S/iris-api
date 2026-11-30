package com.iris.nutrition;

import com.iris.common.exception.ExternalServiceException;
import com.iris.nutrition.dto.FoodSearchResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Hybrid food search. Results come from several sources, in priority order:
 * <ol>
 *   <li>the user's own custom foods and recipes, then imported reference foods
 *       such as the Indian Nutrient Databank ({@link CatalogFoodSource});</li>
 *   <li>Open Food Facts for packaged products ({@link OpenFoodFactsSource});</li>
 *   <li>USDA FoodData Central for generic foods ({@link UsdaFoodSource}).</li>
 * </ol>
 * External sources run in parallel under a shared time budget. A source that
 * fails or runs out of time is skipped and logged, so a slow third party only
 * costs its own results. Only when every source fails is the search a 503.
 */
@Service
public class FoodSearchService {

    private static final Logger log = LoggerFactory.getLogger(FoodSearchService.class);
    static final int MAX_RESULTS = 25;

    private final List<FoodSource> sources;
    private final Duration externalBudget;

    @Autowired
    public FoodSearchService(CatalogFoodSource catalog, OpenFoodFactsSource openFoodFacts, UsdaFoodSource usda) {
        this(List.of(catalog, openFoodFacts, usda), Duration.ofSeconds(4));
    }

    FoodSearchService(List<FoodSource> sources, Duration externalBudget) {
        this.sources = List.copyOf(sources);
        this.externalBudget = externalBudget;
    }

    public List<FoodSearchResult> search(UUID userId, String rawQuery) {
        return search(userId, rawQuery, false);
    }

    /**
     * @param localOnly skip external sources: answers in milliseconds, so the app
     *                  can show the user's foods and Indian dishes while the full
     *                  search is still running.
     */
    public List<FoodSearchResult> search(UUID userId, String rawQuery, boolean localOnly) {
        String query = rawQuery.trim();
        List<FoodSource> sources = localOnly
                ? this.sources.stream().filter(s -> !s.external()).toList()
                : this.sources;
        Map<FoodSource, List<FoodSearchResult>> bySource = new LinkedHashMap<>();
        int failures = 0;

        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            Map<FoodSource, Future<List<FoodSearchResult>>> pending = new LinkedHashMap<>();
            for (FoodSource source : sources) {
                if (source.external()) pending.put(source, pool.submit(() -> source.search(userId, query)));
            }
            for (FoodSource source : sources) {
                if (source.external()) continue;
                try {
                    bySource.put(source, source.search(userId, query));
                } catch (RuntimeException ex) {
                    failures++;
                    log.warn("Food source {} failed: {}", source.name(), ex.toString());
                }
            }
            long deadline = System.nanoTime() + externalBudget.toNanos();
            for (var e : pending.entrySet()) {
                long remaining = Math.max(0, deadline - System.nanoTime());
                try {
                    bySource.put(e.getKey(), e.getValue().get(remaining, TimeUnit.NANOSECONDS));
                } catch (TimeoutException ex) {
                    failures++;
                    e.getValue().cancel(true);
                    log.warn("Food source {} timed out", e.getKey().name());
                } catch (ExecutionException ex) {
                    failures++;
                    log.warn("Food source {} failed: {}", e.getKey().name(), String.valueOf(ex.getCause()));
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    throw new ExternalServiceException("Food search was interrupted.", ex);
                }
            }
        }

        if (failures == sources.size()) {
            throw new ExternalServiceException(
                    "Food search is temporarily unavailable. You can still enter the details by hand.", null);
        }

        // Keep source priority order; drop the same product reported twice.
        Map<String, FoodSearchResult> merged = new LinkedHashMap<>();
        for (FoodSource source : sources) {
            for (FoodSearchResult r : bySource.getOrDefault(source, List.of())) {
                merged.putIfAbsent(r.dedupeKey(), r);
            }
        }
        List<FoodSearchResult> out = new ArrayList<>(merged.values());
        return out.size() > MAX_RESULTS ? out.subList(0, MAX_RESULTS) : out;
    }
}
