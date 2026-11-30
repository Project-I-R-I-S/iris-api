package com.iris.nutrition.catalog;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.iris.common.exception.ResourceNotFoundException;
import com.iris.nutrition.catalog.dto.CustomFoodRequest;
import com.iris.nutrition.catalog.dto.CustomFoodResponse;
import com.iris.nutrition.catalog.dto.RecipeIngredient;
import com.iris.nutrition.catalog.model.Food;
import com.iris.nutrition.dto.FoodSearchResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class FoodCatalogServiceTest {

    private FoodRepository repo;
    private FoodCatalogService service;
    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        repo = mock(FoodRepository.class);
        when(repo.save(any(Food.class))).thenAnswer(inv -> inv.getArgument(0));
        service = new FoodCatalogService(repo, new ObjectMapper().findAndRegisterModules());
    }

    private static BigDecimal d(String v) {
        return new BigDecimal(v);
    }

    private static RecipeIngredient ingredient(String name, String amount, String basis, String kcal, String protein) {
        return new RecipeIngredient(name, d(amount), d(basis), "g", kcal == null ? null : d(kcal),
                protein == null ? null : d(protein), null, null, null, null, null, null);
    }

    @Test
    void recipeNutritionIsTheIngredientSumDividedByServings() {
        // 200 g toor dal @ 343 kcal/100 g + 20 g ghee @ 900 kcal/100 g, serves 4
        var req = new CustomFoodRequest("Mom's dal", null, null, null, null, null, null, null, null, null, null, null,
                "katori", null,
                List.of(ingredient("Toor dal", "200", "100", "343", "22"), ingredient("Ghee", "20", "100", "900", null)),
                4);

        CustomFoodResponse res = service.createCustom(userId, req);

        // (686 + 180) / 4 = 216.5 kcal; protein (44 + unknown) / 4 = 11
        assertThat(res.calories()).isEqualByComparingTo("216.5");
        assertThat(res.proteinG()).isEqualByComparingTo("11");
        assertThat(res.carbsG()).isNull(); // nobody reported carbs: unknown, not zero
        assertThat(res.basisUnit()).isEqualTo("serving");
        assertThat(res.servings()).isEqualTo(4);
        assertThat(res.ingredients()).hasSize(2);
    }

    @Test
    void simpleFoodNeedsABasis() {
        var req = new CustomFoodRequest("Thing", null, null, null, d("100"), null, null, null, null, null, null, null,
                null, null, null, null);

        assertThatThrownBy(() -> service.createCustom(userId, req)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void simpleFoodKeepsItsBasisAndPortion() {
        var req = new CustomFoodRequest("Poha (home)", null, d("1"), "serving", d("250"), d("5"), d("45"), d("6"),
                null, null, null, null, "plate", d("1"), null, null);

        CustomFoodResponse res = service.createCustom(userId, req);

        assertThat(res.basisUnit()).isEqualTo("serving");
        assertThat(res.servingLabel()).isEqualTo("plate");
        verify(repo).save(argThat(f -> f.getOwnerUserId().equals(userId) && f.getSearchText().equals("poha home")));
    }

    @Test
    void cannotEditSomeoneElsesFood() {
        UUID id = UUID.randomUUID();
        when(repo.findByIdAndOwnerUserId(id, userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deleteCustom(userId, id)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void searchResultForIndbFoodOffersTheHouseholdServingThen100g() {
        Food dal = Food.builder().source("indb").sourceCode("ASC123").name("Dal tadka").basisAmount(d("100"))
                .basisUnit("g").calories(d("120")).servingLabel("katori").servingAmount(d("150")).build();

        FoodSearchResult r = FoodCatalogService.toSearchResult(dal);

        assertThat(r.sourceId()).isEqualTo("indb:ASC123");
        assertThat(r.portions()).extracting(p -> p.label()).containsExactly("1 katori (150 g)", "100 g");
        assertThat(r.suggestedServingSize()).isEqualByComparingTo("150");
    }

    @Test
    void searchEscapesLikeWildcardsAndIgnoresTinyQueries() {
        when(repo.search(any(), any(), any(), anyInt())).thenReturn(List.of());

        assertThat(service.search(userId, "a", 10)).isEmpty();
        service.search(userId, "50%_off", 10);

        verify(repo).search(userId, "50 off", "50 off", 10); // punctuation folded away, nothing left to escape
    }
}
