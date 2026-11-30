package com.iris.nutrition;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Small bounded TTL cache for external search results, so a user typing the
 * same query (or many users searching "chai") doesn't hammer a third party.
 * Single-instance only, like the rate limiter.
 */
final class SearchCache<T> {

    private final int maxEntries;
    private final long ttlMillis;
    private final Map<String, Entry<T>> entries = new ConcurrentHashMap<>();

    SearchCache(int maxEntries, long ttlMillis) {
        this.maxEntries = maxEntries;
        this.ttlMillis = ttlMillis;
    }

    Optional<List<T>> get(String key) {
        Entry<T> e = entries.get(key);
        if (e == null || System.currentTimeMillis() - e.cachedAt() >= ttlMillis) return Optional.empty();
        return Optional.of(e.values());
    }

    void put(String key, List<T> values) {
        if (entries.size() >= maxEntries && !entries.containsKey(key)) {
            entries.entrySet().stream()
                    .min((a, b) -> Long.compare(a.getValue().cachedAt(), b.getValue().cachedAt()))
                    .map(Map.Entry::getKey)
                    .ifPresent(entries::remove);
        }
        entries.put(key, new Entry<>(values, System.currentTimeMillis()));
    }

    private record Entry<T>(List<T> values, long cachedAt) { }
}
