package com.iris.nutrition.catalog;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.iris.nutrition.dto.DishIngredient;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * The bundled reference catalog: core foods (plain ingredients, USDA values per
 * 100 g, with household portions) and dishes built from them. Read from
 * {@code catalog/core-foods.json} and {@code catalog/dishes.json} on the
 * classpath; see {@code tools/build_core_foods.py}.
 */
public final class CoreCatalog {

    public record Portion(String label, BigDecimal grams) { }

    public record Nutrients(BigDecimal calories, BigDecimal proteinG, BigDecimal carbsG, BigDecimal fatG,
                            BigDecimal fiberG, BigDecimal sugarG, BigDecimal sodiumMg, BigDecimal caffeineMg) { }

    public record CoreFood(String code, String name, List<String> aliases, Nutrients per100g, List<Portion> portions) { }

    /** A dish: nutrition is per serving (the sum of its ingredients at their default amounts). */
    public record Dish(String code, String name, List<String> aliases, String serving,
                       List<DishIngredient> ingredients, Nutrients perServing) { }

    private final List<CoreFood> foods;
    private final List<Dish> dishes;

    private CoreCatalog(List<CoreFood> foods, List<Dish> dishes) {
        this.foods = foods;
        this.dishes = dishes;
    }

    public List<CoreFood> foods() {
        return foods;
    }

    public List<Dish> dishes() {
        return dishes;
    }

    public static CoreCatalog loadFromClasspath(ObjectMapper mapper) {
        try (InputStream core = resource("catalog/core-foods.json");
             InputStream dishes = resource("catalog/dishes.json")) {
            return parse(mapper.readTree(core), mapper.readTree(dishes));
        } catch (IOException e) {
            throw new IllegalStateException("Could not read the bundled food catalog", e);
        }
    }

    private static InputStream resource(String path) throws IOException {
        InputStream in = CoreCatalog.class.getClassLoader().getResourceAsStream(path);
        if (in == null) throw new IOException("Missing classpath resource " + path);
        return in;
    }

    static CoreCatalog parse(JsonNode coreRoot, JsonNode dishRoot) {
        Map<String, CoreFood> byCode = new LinkedHashMap<>();
        for (JsonNode f : coreRoot.path("foods")) {
            List<Portion> portions = new ArrayList<>();
            for (JsonNode p : f.path("portions")) {
                portions.add(new Portion(p.path("label").asText(), p.path("grams").decimalValue()));
            }
            CoreFood food = new CoreFood(f.path("code").asText(), f.path("name").asText(), strings(f.path("aliases")),
                    nutrients(f.path("per100g")), List.copyOf(portions));
            if (byCode.put(food.code(), food) != null) {
                throw new IllegalStateException("Duplicate core food code " + food.code());
            }
        }

        List<Dish> dishes = new ArrayList<>();
        for (JsonNode d : dishRoot.path("dishes")) {
            String code = d.path("code").asText();
            List<DishIngredient> ingredients = new ArrayList<>();
            for (JsonNode i : d.path("ingredients")) {
                CoreFood food = byCode.get(i.path("food").asText());
                if (food == null) {
                    throw new IllegalStateException("Dish " + code + " uses unknown core food " + i.path("food").asText());
                }
                ingredients.add(ingredient(code, food, i.path("qty").decimalValue(), i.path("unit").asText()));
            }
            dishes.add(new Dish(code, d.path("name").asText(), strings(d.path("aliases")), d.path("serving").asText(),
                    List.copyOf(ingredients), sum(ingredients)));
        }
        return new CoreCatalog(List.copyOf(byCode.values()), List.copyOf(dishes));
    }

    private static DishIngredient ingredient(String dish, CoreFood food, BigDecimal qty, String unit) {
        BigDecimal unitGrams = "g".equals(unit) ? BigDecimal.ONE : food.portions().stream()
                .filter(p -> p.label().equals("1 " + unit))
                .map(Portion::grams)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "Dish " + dish + ": " + food.code() + " has no portion '1 " + unit + "'"));
        Nutrients n = food.per100g();
        return new DishIngredient(food.code(), displayName(food.name()), qty, unit, unitGrams, step(unit, qty),
                n.calories(), n.proteinG(), n.carbsG(), n.fatG(), n.fiberG(), n.sugarG(), n.sodiumMg(), n.caffeineMg());
    }

    /** How much one tap of + or - changes an ingredient. */
    static BigDecimal step(String unit, BigDecimal qty) {
        if ("g".equals(unit)) {
            int step = qty.compareTo(BigDecimal.valueOf(100)) >= 0 ? 25 : qty.compareTo(BigDecimal.valueOf(30)) >= 0 ? 10 : 5;
            return BigDecimal.valueOf(step);
        }
        return "tsp".equals(unit) || "tbsp".equals(unit) ? new BigDecimal("0.5") : BigDecimal.ONE;
    }

    /** "Egg, whole, raw" reads as "Egg, whole" inside a dish. */
    static String displayName(String name) {
        return name.replaceAll(",? \\(?raw\\)?$", "");
    }

    /** Nutrition of the ingredients at their current amounts; null where no ingredient reports a nutrient. */
    public static Nutrients sum(List<DishIngredient> ingredients) {
        return new Nutrients(
                total(ingredients, DishIngredient::calories), total(ingredients, DishIngredient::proteinG),
                total(ingredients, DishIngredient::carbsG), total(ingredients, DishIngredient::fatG),
                total(ingredients, DishIngredient::fiberG), total(ingredients, DishIngredient::sugarG),
                total(ingredients, DishIngredient::sodiumMg), total(ingredients, DishIngredient::caffeineMg));
    }

    private static BigDecimal total(List<DishIngredient> ingredients, Function<DishIngredient, BigDecimal> per100g) {
        BigDecimal total = null;
        for (DishIngredient i : ingredients) {
            BigDecimal v = per100g.apply(i);
            if (v == null) continue;
            BigDecimal part = v.multiply(i.grams()).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP);
            total = total == null ? part : total.add(part);
        }
        return total == null ? null : total.setScale(2, RoundingMode.HALF_UP);
    }

    private static Nutrients nutrients(JsonNode n) {
        return new Nutrients(num(n, "calories"), num(n, "proteinG"), num(n, "carbsG"), num(n, "fatG"),
                num(n, "fiberG"), num(n, "sugarG"), num(n, "sodiumMg"), num(n, "caffeineMg"));
    }

    private static BigDecimal num(JsonNode n, String field) {
        JsonNode v = n.get(field);
        return v == null || v.isNull() ? null : v.decimalValue();
    }

    private static List<String> strings(JsonNode array) {
        List<String> out = new ArrayList<>();
        array.forEach(s -> out.add(s.asText()));
        return List.copyOf(out);
    }
}
