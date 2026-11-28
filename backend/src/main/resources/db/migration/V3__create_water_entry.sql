-- Phase 7b (2026-11-28): water tracking.
-- (PLAN.md numbered this V2; V2 is already the TEXT source from Phase 6.)

-- One row per glass/bottle the user taps (+250 / +500 ml). Like food entries, stored as they
-- happened, so a day's total is a SUM over that day's rows in the user's time zone.
CREATE TABLE water_entry (
    id         BIGSERIAL   PRIMARY KEY,
    amount_ml  INTEGER     NOT NULL CHECK (amount_ml BETWEEN 1 AND 2000),
    logged_at  TIMESTAMPTZ NOT NULL
);

-- Today's water is always read by time range, like food_entry.
CREATE INDEX water_entry_logged_at_idx ON water_entry (logged_at);

-- The daily water goal lives with the kcal goal in the single profile row.
-- 2000 ml is a common default; the user can change it (500-6000 ml).
ALTER TABLE user_profile
    ADD COLUMN daily_water_goal_ml INTEGER NOT NULL DEFAULT 2000
        CHECK (daily_water_goal_ml BETWEEN 500 AND 6000);
