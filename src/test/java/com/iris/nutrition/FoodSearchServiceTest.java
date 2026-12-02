package com.iris.nutrition;

import com.iris.common.exception.ExternalServiceException;
import com.iris.nutrition.dto.FoodSearchResult;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FoodSearchServiceTest {

    private final UUID userId = UUID.randomUUID();

    private static FoodSearchResult result(String source, String name, String brand) {
        return new FoodSearchResult(source + ":" + name, name, brand, BigDecimal.valueOf(100), "g",
                BigDecimal.TEN, null, null, null, null, null, null, null, null, null, source, List.of(), null);
    }

    private static FoodSource source(String name, boolean external, List<FoodSearchResult> results) {
        return new FoodSource() {
            public String name() { return name; }
            public boolean external() { return external; }
            public List<FoodSearchResult> search(UUID u, String q) { return results; }
        };
    }

    private static FoodSource failing(String name, boolean external) {
        return new FoodSource() {
            public String name() { return name; }
            public boolean external() { return external; }
            public List<FoodSearchResult> search(UUID u, String q) { throw new IllegalStateException("down"); }
        };
    }

    private static FoodSource slow(String name) {
        return new FoodSource() {
            public String name() { return name; }
            public boolean external() { return true; }
            public List<FoodSearchResult> search(UUID u, String q) {
                try { Thread.sleep(2_000); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                return List.of(result(name, "late", null));
            }
        };
    }

    @Test
    void keepsSourcePriorityOrderAndDropsDuplicates() {
        var service = new FoodSearchService(List.of(
                source("catalog", false, List.of(result("indb", "Dal tadka", null))),
                source("off", true, List.of(result("off", "Bhujia", "Haldiram's"), result("off", "dal tadka", null))),
                source("usda", true, List.of(result("usda", "Lentils, cooked", null)))
        ), Duration.ofSeconds(2));

        List<FoodSearchResult> out = service.search(userId, "dal");

        assertThat(out).extracting(FoodSearchResult::name).containsExactly("Dal tadka", "Bhujia", "Lentils, cooked");
    }

    @Test
    void oneFailingSourceOnlyCostsItsOwnResults() {
        var service = new FoodSearchService(List.of(
                source("catalog", false, List.of(result("indb", "Poha", null))),
                failing("off", true),
                failing("usda", true)
        ), Duration.ofSeconds(2));

        assertThat(service.search(userId, "poha")).extracting(FoodSearchResult::name).containsExactly("Poha");
    }

    @Test
    void slowSourceIsDroppedAfterTheBudget() {
        var service = new FoodSearchService(List.of(
                source("catalog", false, List.of(result("indb", "Idli", null))),
                slow("usda")
        ), Duration.ofMillis(200));

        long start = System.nanoTime();
        List<FoodSearchResult> out = service.search(userId, "idli");

        assertThat(out).extracting(FoodSearchResult::name).containsExactly("Idli");
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofMillis(1_500));
    }

    @Test
    void everySourceFailingIsA503() {
        var service = new FoodSearchService(List.of(failing("catalog", false), failing("usda", true)), Duration.ofSeconds(1));

        assertThatThrownBy(() -> service.search(userId, "rice")).isInstanceOf(ExternalServiceException.class);
    }

    @Test
    void emptyResultsAreNotAFailure() {
        var service = new FoodSearchService(List.of(source("catalog", false, List.of()), source("usda", true, List.of())),
                Duration.ofSeconds(1));

        assertThat(service.search(userId, "zzzz")).isEmpty();
    }
}
