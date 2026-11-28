-- Phase 6 (2026-11-28): food typed as a description ("two eggs and a banana") gets its own source, TEXT.
-- Berk replaced the planned voice input with it. 'VOICE' stays allowed: removing it would change nothing.
--
-- V1 must never be edited once it has run, so the CHECK constraint is replaced here.
-- Its name is PostgreSQL's automatic one for V1's inline CHECK (checked in pg_constraint).
-- No IF EXISTS on purpose: if the name were different, this should fail loudly
-- instead of leaving the old rule in place. Flyway runs it in one transaction.

ALTER TABLE food_entry DROP CONSTRAINT food_entry_source_check;

ALTER TABLE food_entry ADD CONSTRAINT food_entry_source_check
    CHECK (source IN ('LABEL', 'MEAL_PHOTO', 'VOICE', 'BARCODE', 'MANUAL', 'TEXT'));
