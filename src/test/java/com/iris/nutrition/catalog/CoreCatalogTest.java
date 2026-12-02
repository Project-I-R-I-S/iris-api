package com.iris.nutrition.catalog;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.iris.nutrition.dto.DishIngredient;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class CoreCatalogTest {

    private final CoreCatalog catalog = CoreCatalog.loadFromClasspath(new ObjectMapper());

    @Test
    void bundledCatalogLoadsAndEveryDishResolves() {
        assertThat(catalog.foods()).hasSizeGreaterThan(80);
        assertThat(catalog.dishes()).hasSizeGreaterThan(15);
        assertThat(catalog.dishes()).allSatisfy(d -> {
            assertThat(d.ingredients()).isNotEmpty();
            assertThat(d.perServing().calories()).isPositive();
        });
    }

    @Test
    void everyCoreFoodHasAPortionAndPlausibleEnergy() {
        assertThat(catalog.foods()).allSatisfy(f -> {
            assertThat(f.portions()).isNotEmpty();
            assertThat(f.per100g().calories()).isBetween(BigDecimal.ZERO, BigDecimal.valueOf(902));
            // Atwater check: 4 kcal/g protein and carbs, 9 kcal/g fat, within 15% (+5 kcal for near-zero foods).
            double atwater = 4 * d(f.per100g().proteinG()) + 4 * d(f.per100g().carbsG()) + 9 * d(f.per100g().fatG());
            assertThat(d(f.per100g().calories())).as(f.code()).isCloseTo(atwater, within(atwater * 0.15 + 5));
        });
    }

    @Test
    void omeletteIsTheSumOfItsIngredients() {
        CoreCatalog.Dish omelette = dish("omelette");

        DishIngredient eggs = omelette.ingredients().get(0);
        assertThat(eggs.code()).isEqualTo("egg-whole");
        assertThat(eggs.unit()).isEqualTo("egg");
        assertThat(eggs.qty()).isEqualByComparingTo("2");
        assertThat(eggs.unitGrams()).isEqualByComparingTo("50");
        assertThat(eggs.step()).isEqualByComparingTo("1");
        assertThat(eggs.name()).isEqualTo("Egg, whole");

        // 100 g egg (143 kcal) + 4.5 g oil (39.8) + 20 g onion (8) + 20 g tomato (3.6) + 0 cheese
        assertThat(d(omelette.perServing().calories())).isCloseTo(194.4, within(0.5));
        assertThat(d(omelette.perServing().proteinG())).isCloseTo(12.56 + 0.22 + 0.18, within(0.05));
    }

    @Test
    void sumFollowsChangedQuantities() {
        List<DishIngredient> base = dish("omelette").ingredients();
        DishIngredient eggs = base.get(0);
        DishIngredient threeEggs = new DishIngredient(eggs.code(), eggs.name(), BigDecimal.valueOf(3), eggs.unit(),
                eggs.unitGrams(), eggs.step(), eggs.calories(), eggs.proteinG(), eggs.carbsG(), eggs.fatG(),
                eggs.fiberG(), eggs.sugarG(), eggs.sodiumMg(), eggs.caffeineMg());

        CoreCatalog.Nutrients n = CoreCatalog.sum(List.of(threeEggs));

        assertThat(d(n.calories())).isCloseTo(214.5, within(0.01));
        assertThat(d(n.proteinG())).isCloseTo(18.84, within(0.01));
    }

    @Test
    void stepsSuitTheUnit() {
        assertThat(CoreCatalog.step("egg", BigDecimal.TWO)).isEqualByComparingTo("1");
        assertThat(CoreCatalog.step("tsp", BigDecimal.ONE)).isEqualByComparingTo("0.5");
        assertThat(CoreCatalog.step("g", BigDecimal.valueOf(20))).isEqualByComparingTo("5");
        assertThat(CoreCatalog.step("g", BigDecimal.valueOf(40))).isEqualByComparingTo("10");
        assertThat(CoreCatalog.step("g", BigDecimal.valueOf(150))).isEqualByComparingTo("25");
    }

    @Test
    void displayNameDropsRaw() {
        assertThat(CoreCatalog.displayName("Egg, whole, raw")).isEqualTo("Egg, whole");
        assertThat(CoreCatalog.displayName("Onion, raw")).isEqualTo("Onion");
        assertThat(CoreCatalog.displayName("Spinach (palak), raw")).isEqualTo("Spinach (palak)");
        assertThat(CoreCatalog.displayName("Soya chunks, dry")).isEqualTo("Soya chunks, dry");
    }

    private CoreCatalog.Dish dish(String code) {
        return catalog.dishes().stream().filter(d -> d.code().equals(code)).findFirst().orElseThrow();
    }

    private static double d(BigDecimal v) {
        return v == null ? 0 : v.doubleValue();
    }
}
