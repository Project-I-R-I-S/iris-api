package com.iris;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.iris.auth.dto.LoginRequest;
import com.iris.auth.dto.RefreshRequest;
import com.iris.auth.dto.SignupRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        // Keep the suite offline and fast: external food sources fail immediately.
        "iris.nutrition.usda.base-url=http://127.0.0.1:9",
        "iris.nutrition.open-food-facts.base-url=http://127.0.0.1:9"
})
@AutoConfigureMockMvc
class IrisApiApplicationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void contextLoads() {
    }

    @Test
    void signupLoginRefreshLogout_endToEndAgainstRealDatabase() throws Exception {
        String email = "e2e-" + UUID.randomUUID() + "@example.com";
        String password = "correct-horse-battery-staple";

        SignupRequest signup = new SignupRequest(email, password, "E2E Test User");
        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(signup)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").exists())
                .andExpect(jsonPath("$.refreshToken").exists())
                .andExpect(jsonPath("$.user.email").value(email));

        LoginRequest login = new LoginRequest(email, password);
        String loginBody = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").exists())
                .andExpect(jsonPath("$.refreshToken").exists())
                .andReturn().getResponse().getContentAsString();

        String loginRefreshToken = objectMapper.readTree(loginBody).get("refreshToken").asText();

        RefreshRequest refresh = new RefreshRequest(loginRefreshToken);
        String refreshBody = mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(refresh)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").exists())
                .andExpect(jsonPath("$.refreshToken").exists())
                .andReturn().getResponse().getContentAsString();

        String rotatedRefreshToken = objectMapper.readTree(refreshBody).get("refreshToken").asText();

        mockMvc.perform(post("/api/v1/auth/logout")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(new RefreshRequest(rotatedRefreshToken))))
                .andExpect(status().isNoContent());
    }

    @Test
    void refreshTokenReuse_revokesWholeFamily_againstRealDatabase() throws Exception {
        String email = "e2e-reuse-" + UUID.randomUUID() + "@example.com";
        String password = "correct-horse-battery-staple";

        SignupRequest signup = new SignupRequest(email, password, "E2E Reuse Test User");
        String signupBody = mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(signup)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String originalRefreshToken = objectMapper.readTree(signupBody).get("refreshToken").asText();

        String rotatedBody = mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(new RefreshRequest(originalRefreshToken))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String rotatedRefreshToken = objectMapper.readTree(rotatedBody).get("refreshToken").asText();

        // Reusing the already-rotated token must be treated as compromise and revoke the whole family.
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(new RefreshRequest(originalRefreshToken))))
                .andExpect(status().isUnauthorized());

        // The newest token in the family must now be revoked too, even though the request above threw.
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(new RefreshRequest(rotatedRefreshToken))))
                .andExpect(status().isUnauthorized());
    }

    private String signupToken(String prefix) throws Exception {
        String body = mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(new SignupRequest(
                                prefix + "-" + UUID.randomUUID() + "@example.com", "correct-horse-battery-staple", "T"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("accessToken").asText();
    }

    @Test
    void customFoodsAreSearchableFuzzilyAndPrivate_againstRealDatabase() throws Exception {
        String owner = signupToken("e2e-food");
        String other = signupToken("e2e-food-other");
        String recipe = """
                {"name": "Rajma chawal (home)", "servings": 2, "servingLabel": "plate",
                 "ingredients": [
                   {"name": "Rajma", "amount": 100, "basisAmount": 100, "unit": "g", "calories": 333, "proteinG": 22.5},
                   {"name": "Rice", "amount": 150, "basisAmount": 100, "unit": "g", "calories": 130}
                 ]}""";

        mockMvc.perform(post("/api/v1/nutrition/foods").header("Authorization", "Bearer " + owner)
                        .contentType("application/json").content(recipe))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.calories").value(264.0)); // (333 + 195) / 2

        // Substring and misspelling both find it; external sources are down but search still works.
        for (String q : new String[] {"rajma", "raajma chaaval", "rajmah chawal", "chawal rajma"}) {
            mockMvc.perform(get("/api/v1/nutrition/food-search").param("query", q)
                            .header("Authorization", "Bearer " + owner))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].name").value("Rajma chawal (home)"))
                    .andExpect(jsonPath("$[0].source").value("custom"))
                    .andExpect(jsonPath("$[0].portions[0].label").value("1 plate"));
        }

        // Another user never sees it.
        mockMvc.perform(get("/api/v1/nutrition/food-search").param("query", "rajma chawal (home)")
                        .header("Authorization", "Bearer " + other))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.source == 'custom')]").isEmpty());

        assertBundledDishesAndBasicsRankFirst(other);
    }

    /** Runs inside a test that already signed up (signups are rate limited per client). */
    private void assertBundledDishesAndBasicsRankFirst(String token) throws Exception {
        // An omelette is an adjustable dish: its eggs and oil come back as ingredients.
        mockMvc.perform(get("/api/v1/nutrition/food-search").param("query", "omelette").param("scope", "local")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].source").value("dish"))
                .andExpect(jsonPath("$[0].name").value("Omelette"))
                .andExpect(jsonPath("$[0].ingredients[0].code").value("egg-whole"))
                .andExpect(jsonPath("$[0].ingredients[0].unit").value("egg"))
                .andExpect(jsonPath("$[0].ingredients[0].unitGrams").value(50));

        // Plain staples resolve to the USDA basics, with household portions.
        mockMvc.perform(get("/api/v1/nutrition/food-search").param("query", "brown rice").param("scope", "local")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Rice, brown, boiled"))
                .andExpect(jsonPath("$[0].portions[0].label").value("1 katori (150 g)"));
        mockMvc.perform(get("/api/v1/nutrition/food-search").param("query", "rice").param("scope", "local")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].source").value("core"));
        mockMvc.perform(get("/api/v1/nutrition/food-search").param("query", "soya chunks").param("scope", "local")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.name == 'Soya chunks, dry')]").isNotEmpty());
    }
}
