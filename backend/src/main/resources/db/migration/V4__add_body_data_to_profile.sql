-- Phase 7c (2026-11-28): body data for the calculated kcal goal (Mifflin-St Jeor).
-- (PLAN.md numbered this V3; V2/V3 are already TEXT source and water.)
--
-- All body fields are NULL until the user completes onboarding (or forever, if they skip it).
-- The limits keep the formula in the range it was made for (adults) and match the app's checks.

ALTER TABLE user_profile
    ADD COLUMN sex            VARCHAR(6)       CHECK (sex IN ('MALE', 'FEMALE')),
    ADD COLUMN age            INTEGER          CHECK (age BETWEEN 18 AND 100),
    ADD COLUMN height_cm      INTEGER          CHECK (height_cm BETWEEN 120 AND 230),
    ADD COLUMN weight_kg      DOUBLE PRECISION CHECK (weight_kg BETWEEN 35 AND 300),
    ADD COLUMN activity_level VARCHAR(12)      CHECK (activity_level IN
                                                   ('SEDENTARY', 'LIGHT', 'MODERATE', 'ACTIVE', 'VERY_ACTIVE')),
    ADD COLUMN goal_type      VARCHAR(8)       CHECK (goal_type IN ('LOSE', 'MAINTAIN', 'GAIN')),
    -- TRUE once the user types their own kcal goal: then new body data no longer overwrites it.
    ADD COLUMN goal_overridden BOOLEAN NOT NULL DEFAULT FALSE,
    -- FALSE = the app shows onboarding on its next start (also after "Skip" it becomes TRUE).
    ADD COLUMN onboarding_done BOOLEAN NOT NULL DEFAULT FALSE;
