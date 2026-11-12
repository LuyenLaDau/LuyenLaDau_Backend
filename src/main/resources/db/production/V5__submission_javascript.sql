-- Hibernate schema update does not widen CHECK constraints from older enums.
-- Keep existing submissions and permit every currently supported language.
ALTER TABLE submissions DROP CONSTRAINT IF EXISTS submissions_language_check;
ALTER TABLE submissions ADD CONSTRAINT submissions_language_check
    CHECK (language IN ('PYTHON', 'JAVASCRIPT', 'JAVA', 'CPP', 'GO')) NOT VALID;
ALTER TABLE submissions VALIDATE CONSTRAINT submissions_language_check;
