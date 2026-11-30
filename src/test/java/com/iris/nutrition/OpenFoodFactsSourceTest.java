package com.iris.nutrition;

import com.iris.nutrition.dto.FoodSearchResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class OpenFoodFactsSourceTest {

    private static final String JSON = """
            {"products": [
              {"code": "8904004400755", "product_name": "Aloo Bhujia", "brands": "Haldiram's, Haldiram",
               "serving_quantity": "30", "serving_quantity_unit": "g",
               "nutriments": {"energy-kcal_100g": 607, "proteins_100g": "11.2", "carbohydrates_100g": 41,
                              "fat_100g": 44.5, "sodium_100g": 0.62}},
              {"code": "1", "product_name": "", "nutriments": {"energy-kcal_100g": 100}},
              {"code": "2", "product_name": "Mystery", "nutriments": {}},
              {"code": "3", "product_name": "Parle-G typo", "nutriments": {"energy-kcal_100g": 3.4,
                 "proteins_100g": 7, "carbohydrates_100g": 77, "fat_100g": 12}},
              {"code": "8901262010016", "product_name": "Amul Taaza Toned Milk", "brands": "Amul",
               "serving_quantity": 200, "serving_quantity_unit": "ml",
               "nutriments": {"energy-kcal_100g": 58, "proteins_100g": 3, "fat_100g": 3, "carbohydrates_100g": 4.7}}
            ]}
            """;

    private MockRestServiceServer server;
    private OpenFoodFactsSource source;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        source = new OpenFoodFactsSource(builder, "https://world.openfoodfacts.org", "india", "IRIS/test (+https://example.org)");
    }

    @Test
    void mapsProductsPer100gAndSkipsUnusableOnes() {
        server.expect(queryParam("search_terms", "bhujia"))
                .andExpect(queryParam("tag_0", "india"))
                .andExpect(header("User-Agent", "IRIS/test (+https://example.org)"))
                .andRespond(withSuccess(JSON, MediaType.APPLICATION_JSON));

        List<FoodSearchResult> results = source.search(UUID.randomUUID(), "Bhujia");

        assertThat(results).hasSize(2);
        FoodSearchResult bhujia = results.get(0);
        assertThat(bhujia.source()).isEqualTo("off");
        assertThat(bhujia.brand()).isEqualTo("Haldiram's");
        assertThat(bhujia.baseServingSize()).isEqualByComparingTo("100");
        assertThat(bhujia.calories()).isEqualByComparingTo("607");
        assertThat(bhujia.proteinG()).isEqualByComparingTo("11.2");
        assertThat(bhujia.sodiumMg()).isEqualByComparingTo("620"); // grams -> mg
        assertThat(bhujia.portions()).extracting(p -> p.label()).containsExactly("1 serving (30 g)", "100 g");

        FoodSearchResult milk = results.get(1);
        assertThat(milk.baseServingUnit()).isEqualTo("ml");
        assertThat(milk.portions().get(0).amount()).isEqualByComparingTo("200");
        server.verify();
    }

    @Test
    void implausibleEnergyIsRejected() {
        java.math.BigDecimal k = java.math.BigDecimal.valueOf(3.4);
        assertThat(OpenFoodFactsSource.plausible(k, java.math.BigDecimal.valueOf(7), java.math.BigDecimal.valueOf(77),
                java.math.BigDecimal.valueOf(12))).isFalse();
        assertThat(OpenFoodFactsSource.plausible(java.math.BigDecimal.valueOf(448), java.math.BigDecimal.valueOf(7),
                java.math.BigDecimal.valueOf(77), java.math.BigDecimal.valueOf(12))).isTrue();
    }
}
