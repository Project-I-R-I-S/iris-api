package com.iris.nutrition.catalog.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * A catalog food: an imported reference food (owner null) or a user's custom
 * food / recipe. Nutrients are for {@code basisAmount basisUnit}.
 */
@Entity
@Table(name = "foods")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Food {

    public static final String SOURCE_CUSTOM = "custom";
    public static final String SOURCE_INDB = "indb";
    /** Plain ingredients from USDA FoodData Central, bundled with the app. */
    public static final String SOURCE_CORE = "core";
    /** Everyday dishes built from core foods; {@code recipeJson} holds adjustable ingredients. */
    public static final String SOURCE_DISH = "dish";

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false)
    private String source;

    @Column(name = "source_code")
    private String sourceCode;

    @Column(name = "owner_user_id")
    private UUID ownerUserId;

    @Column(nullable = false)
    private String name;

    private String brand;

    @Column(name = "basis_amount", nullable = false)
    private BigDecimal basisAmount;

    @Column(name = "basis_unit", nullable = false)
    private String basisUnit;

    private BigDecimal calories;

    @Column(name = "protein_g")
    private BigDecimal proteinG;

    @Column(name = "carbs_g")
    private BigDecimal carbsG;

    @Column(name = "fat_g")
    private BigDecimal fatG;

    @Column(name = "fiber_g")
    private BigDecimal fiberG;

    @Column(name = "sugar_g")
    private BigDecimal sugarG;

    @Column(name = "sodium_mg")
    private BigDecimal sodiumMg;

    @Column(name = "caffeine_mg")
    private BigDecimal caffeineMg;

    @Column(name = "serving_label")
    private String servingLabel;

    @Column(name = "serving_amount")
    private BigDecimal servingAmount;

    private Integer servings;

    @Column(name = "recipe_json")
    private String recipeJson;

    /** Extra household portions, JSON [{"label": "1 egg", "grams": 50}]; core foods only. */
    @Column(name = "portions_json")
    private String portionsJson;

    @Column(name = "search_text", nullable = false)
    private String searchText;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Recomputes {@link #searchText} (normalised name + brand). Call before saving. */
    public void refreshSearchText() {
        refreshSearchText(java.util.List.of());
    }

    /** As {@link #refreshSearchText()}, also indexing other names the food goes by ("anda", "chawal"). */
    public void refreshSearchText(java.util.List<String> aliases) {
        String text = (name == null ? "" : name) + (brand == null || brand.isBlank() ? "" : " " + brand)
                + (aliases.isEmpty() ? "" : " " + String.join(" ", aliases));
        String normalized = com.iris.nutrition.catalog.SearchNormalizer.indexText(text);
        this.searchText = normalized.length() > 600 ? normalized.substring(0, 600) : normalized;
    }
}
