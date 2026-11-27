-- V1: the food log and the (single) user profile.
-- Flyway rule: never edit this file after it has run. Every schema change is a NEW V2__, V3__ ... file.

-- What the user ate. Values are stored ALREADY SCALED to the amount eaten,
-- so history never changes if a source (USDA, a label) changes later.
CREATE TABLE food_entry (
    id            BIGSERIAL        PRIMARY KEY,
    name          VARCHAR(200)     NOT NULL,
    brand         VARCHAR(200),
    barcode       VARCHAR(32),
    source        VARCHAR(20)      NOT NULL
                  CHECK (source IN ('LABEL', 'MEAL_PHOTO', 'VOICE', 'BARCODE', 'MANUAL')),
    ai_model      VARCHAR(100),                -- which AI model was involved (null = none)
    usda_fdc_id   BIGINT,                      -- which USDA food (null for labels)
    meal_type     VARCHAR(10)      NOT NULL
                  CHECK (meal_type IN ('BREAKFAST', 'LUNCH', 'DINNER', 'SNACK')),
    amount        DOUBLE PRECISION NOT NULL CHECK (amount > 0),
    unit          VARCHAR(2)       NOT NULL CHECK (unit IN ('g', 'ml')),
    kcal          DOUBLE PRECISION NOT NULL CHECK (kcal >= 0),
    protein_g     DOUBLE PRECISION CHECK (protein_g >= 0),   -- null = unknown, not 0
    carbs_g       DOUBLE PRECISION CHECK (carbs_g >= 0),
    fat_g         DOUBLE PRECISION CHECK (fat_g >= 0),
    sugar_g       DOUBLE PRECISION CHECK (sugar_g >= 0),
    logged_at     TIMESTAMPTZ      NOT NULL
);
-- Every screen asks "entries between two times": index that column.
CREATE INDEX idx_food_entry_logged_at ON food_entry (logged_at);

-- Single-user app: exactly one row, id = 1.
CREATE TABLE user_profile (
    id              SMALLINT PRIMARY KEY CHECK (id = 1),
    daily_kcal_goal INTEGER  NOT NULL CHECK (daily_kcal_goal BETWEEN 800 AND 6000)
);
INSERT INTO user_profile (id, daily_kcal_goal) VALUES (1, 2000);
