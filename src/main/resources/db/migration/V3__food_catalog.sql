-- =========================================================================
-- Food catalog: imported reference foods (e.g. the Indian Nutrient Databank)
-- plus each user's private custom foods and recipes. Searched by
-- FoodSearchService alongside the external sources (Open Food Facts, USDA).
-- =========================================================================

CREATE EXTENSION IF NOT EXISTS pg_trgm;   -- fuzzy matching: "daal" finds "dal"

CREATE TABLE foods (
    id              UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    source          VARCHAR(16)   NOT NULL,          -- 'indb' (imported) | 'custom' (user-owned)
    source_code     VARCHAR(64),                     -- id in the source dataset, e.g. INDB 'ASC001'
    owner_user_id   UUID          REFERENCES users(id) ON DELETE CASCADE,
    name            VARCHAR(255)  NOT NULL,
    brand           VARCHAR(120),
    -- Nutrient values below are for `basis_amount` `basis_unit`
    -- (100 g for reference foods; e.g. 1 serving for a recipe).
    basis_amount    NUMERIC(10, 2) NOT NULL CHECK (basis_amount > 0),
    basis_unit      VARCHAR(32)   NOT NULL,
    calories        NUMERIC(10, 2),
    protein_g       NUMERIC(10, 2),
    carbs_g         NUMERIC(10, 2),
    fat_g           NUMERIC(10, 2),
    fiber_g         NUMERIC(10, 2),
    sugar_g         NUMERIC(10, 2),
    sodium_mg       NUMERIC(10, 2),
    caffeine_mg     NUMERIC(10, 2),
    -- A named household portion, expressed in basis_unit (e.g. 'katori', 150 g).
    serving_label   VARCHAR(64),
    serving_amount  NUMERIC(10, 2) CHECK (serving_amount IS NULL OR serving_amount > 0),
    servings        INTEGER       CHECK (servings IS NULL OR servings > 0),
    recipe_json     VARCHAR(16000),                  -- ingredient list for recipes, for display/editing
    search_text     VARCHAR(600)  NOT NULL,          -- lower-cased name + brand
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CHECK ((source = 'custom') = (owner_user_id IS NOT NULL))
);

CREATE UNIQUE INDEX uq_foods_source_code ON foods (source, source_code) WHERE source_code IS NOT NULL;
CREATE INDEX idx_foods_owner ON foods (owner_user_id);
CREATE INDEX idx_foods_search_trgm ON foods USING gin (search_text gin_trgm_ops);
