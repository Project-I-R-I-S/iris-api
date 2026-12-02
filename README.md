# iris-api

Backend service for **I.R.I.S** (Intelligent Rest & Insight Suite) — a diet
and wellness tracking app.

- **Java**: 21 (LTS)
- **Framework**: Spring Boot 3.3
- **Build**: Maven
- **Database**: PostgreSQL (Neon serverless Postgres for hosted, local Postgres or Docker for dev)
- **Hosting**: Render free web service, auto-deployed from `main` after CI passes
- **Auth**: JWT (access + refresh), email/password + Google Sign-In
- **Schema management**: Flyway
- **API docs**: OpenAPI 3 via springdoc — Swagger UI at `/swagger-ui.html`

## Architecture

Package-by-feature. Each feature owns its own model, repository, service, and
controller — no shared `/controllers` or `/services` folders.

```
com.iris
├── IrisApiApplication.java
├── common/              — cross-cutting: security, config, exception handling
├── auth/                — signup, login, refresh, Google OAuth
├── user/                — profile, preferences
├── nutrition/           — food and drink logging (reference implementation)
├── hydration/           — water logging
├── weight/              — weight + BMI
├── sleep/               — sleep logging
├── progress/            — cross-feature aggregation (dashboards, streaks)
└── notification/        — reminders + push delivery
```

Features marked as skeletons (README only) follow the same pattern as
`nutrition` — copy it as your template.

## Running locally

**Prerequisites**: JDK 21, PostgreSQL 16 (a native install or Docker), a Google OAuth client ID.

Point `.env` at the local database for development, so local runs never write to the hosted one.

```bash
# 1. Start Postgres locally
docker run -d --name iris-db \
  -e POSTGRES_DB=iris \
  -e POSTGRES_USER=postgres \
  -e POSTGRES_PASSWORD=postgres \
  -p 5432:5432 \
  postgres:16

# 2. Copy env template and fill in values
cp .env.example .env
# edit .env — set JWT_SECRET and GOOGLE_CLIENT_ID

# 3. Load env and run
export $(cat .env | xargs)
./mvnw spring-boot:run
```

App boots on `http://localhost:8080`. Swagger UI at
`http://localhost:8080/swagger-ui.html`.

## API surface (v1)

| Feature     | Base path                          |
| ----------- | ---------------------------------- |
| Auth        | `/api/v1/auth/*`                   |
| Users       | `/api/v1/users/me`                 |
| Nutrition   | `/api/v1/nutrition/entries`        |
| Food search | `/api/v1/nutrition/food-search`    |
| My foods    | `/api/v1/nutrition/foods`          |
| Hydration   | `/api/v1/hydration/entries`        |
| Weight      | `/api/v1/weight/entries`           |
| Sleep       | `/api/v1/sleep/entries`            |
| Progress    | `/api/v1/progress/{daily,weekly}`  |
| Reminders   | `/api/v1/reminders`                |

Every endpoint except `/api/v1/auth/**` and `/actuator/health` requires a
`Authorization: Bearer <access-token>` header.

## Food data (hybrid search)

`GET /api/v1/nutrition/food-search?query=...` merges several sources, in this order:

| Source | What it covers | How it's reached |
| ------ | -------------- | ---------------- |
| **My foods** (`custom`) | The user's own foods and recipes (recipe nutrition = sum of ingredients / servings) | `foods` table, private per user |
| **Dishes** (`dish`) | About 20 everyday dishes (omelette, dal tadka, chai, soya curry...) whose ingredients the user can adjust: eggs, oil, milk... | Bundled, built from core foods |
| **Core foods** (`core`) | About 90 plain ingredients and staples (white / brown rice, eggs, dals, soya chunks, oils, milk, fruit...) with household portions | Bundled, USDA SR Legacy (public domain) |
| **Indian Nutrient Databank** (`indb`) | About 1,000 cooked Indian dishes, per 100 g plus a household serving (katori, bowl, chapati...) | `foods` table, imported locally |
| **Open Food Facts** (`off`) | Packaged products, filtered to India by default (`OFF_COUNTRY`) | Live API, ODbL; credited in the app |
| **USDA FoodData Central** (`usda`) | Generic foods | Live API (`USDA_API_KEY`; `DEMO_KEY` is heavily rate-limited) |

External sources run in parallel under a 4 s budget; a failing or slow source
only loses its own results. `scope=local` skips them and answers in
milliseconds, so the app shows local results first. Names are normalised for
common romanisation variants (daal/dal, paneer/panir, chawal/chaval), words can
appear in any order, and a small synonym list maps everyday names (plain rice,
roti, dahi, okra...) onto how datasets name them.

Local results rank your own foods first, then dishes and core foods, then the
Indian Nutrient Databank, whose recipe-derived values are less reliable for
simple foods (e.g. its boiled egg is about a third of the real energy).

### Core foods and dishes

`src/main/resources/catalog/core-foods.json` is generated from USDA FoodData
Central SR Legacy by `tools/build_core_foods.py` (the curated list and the
household portions live in that script). `dishes.json` is hand-written: each
dish lists core-food ingredients with a default amount and the unit they are
adjusted in. `CoreCatalogSeeder` syncs both into the `foods` table on every
startup (`iris.catalog.seed=false` turns it off), so editing the files and
restarting is all a change needs. To regenerate core foods:

```bash
# download and unzip https://fdc.nal.usda.gov/fdc-datasets/FoodData_Central_sr_legacy_food_csv_2018-04.zip
python tools/build_core_foods.py path/to/FoodData_Central_sr_legacy_food_csv_2018-04
```

### Importing the Indian Nutrient Databank

The INDB repository (github.com/lindsayjaacks/Indian-Nutrient-Databank-INDB-)
has **no licence file**, and its data derives from ICMR-NIN tables. So the
spreadsheet is **not committed** here (`/data/` is gitignored): download
`INDB.xlsx` yourself, put it at `data/INDB.xlsx`, and run:

```bash
./mvnw spring-boot:run -Dspring-boot.run.arguments=--iris.import.indb-file=data/INDB.xlsx
```

The import is idempotent (upsert by food code) and the app keeps running
afterwards. Get written permission from the INDB authors / ICMR-NIN before
importing into a public deployment.

## Adding a new feature

1. Add a Flyway migration under `src/main/resources/db/migration/`
   (e.g. `V2__add_workouts.sql`).
2. Copy the `nutrition/` package as a template.
3. Rename the package and classes.
4. Wire endpoints under `/api/v1/<feature>`.

## Deploying

Production runs on free tiers: a **Render** web service (defined in `render.yaml`)
backed by a **Neon** serverless Postgres database. Once set up, merging to `main`
deploys automatically after the CI workflow passes. There is no manual deploy step.

### One-time setup

1. **Neon:** create a project in **AWS Asia Pacific (Singapore)** so it sits next to
   the Render service. Under *Connection details*, copy the **direct** connection
   (not the pooled one): Flyway takes session-level locks that a transaction pooler
   doesn't support. Convert it to JDBC form, keeping the user and password separate:

   ```
   DB_URL=jdbc:postgresql://<endpoint-host>/<database>?sslmode=require
   DB_USERNAME=<role>
   DB_PASSWORD=<password>
   ```

2. **Render:** *New → Blueprint*, select this repository. Render reads `render.yaml`
   and asks for the secret values: the three `DB_*` values above, `JWT_SECRET`
   (`openssl rand -base64 48`), `GOOGLE_CLIENT_ID`, `CORS_ALLOWED_ORIGINS` (the web
   app's origin plus the dev origins) and `USDA_API_KEY`.

3. **First deploy:** Flyway creates the schema and `CoreCatalogSeeder` loads the core
   foods and dishes on startup. The deploy goes live once `/actuator/health` reports
   `UP`, which includes a database check. The Indian Nutrient Databank isn't imported
   automatically; see the licensing note above before importing it.

### Free-tier behaviour

- The Render service **sleeps after 15 minutes without traffic** and takes about a
  minute (sometimes more, on the free instance's 0.1 CPU) to wake on the next request.
- Neon **suspends after 5 idle minutes** and wakes on the next connection. The `prod`
  profile keeps no idle connections, so Neon can suspend, and allows 30 s for a cold
  connection.
- The JVM is capped to fit the free instance's 512 MB (see `JAVA_TOOL_OPTIONS` in
  `render.yaml`); it uses about 250 MB after startup.
- Auth rate-limit counters are in memory, so they reset when the service restarts or wakes.

## License

Private / TBD.
