-- =========================================================================
-- Core foods and dishes, plus a daily fibre goal.
--
-- foods.source gains two shared (owner-less) sources, seeded at startup from
-- src/main/resources/catalog by CoreCatalogSeeder:
--   'core' - plain ingredients from USDA FoodData Central (public domain)
--   'dish' - everyday dishes built from core foods; recipe_json holds the
--            adjustable ingredient list (eggs, oil...)
-- =========================================================================

-- Extra household portions for a food, as JSON: [{"label": "1 egg", "grams": 50}, ...]
ALTER TABLE foods ADD COLUMN portions_json VARCHAR(2000);

ALTER TABLE users ADD COLUMN daily_fiber_goal_g INTEGER NOT NULL DEFAULT 30;
