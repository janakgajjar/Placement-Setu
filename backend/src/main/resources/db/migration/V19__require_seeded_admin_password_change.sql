-- ============================================================================
-- H-04 Remediation: Force immediate password rotation for the bootstrap admin
-- account seeded in V2__seed_data.sql if it still retains the default hash.
-- Does not delete any user record or affect rotated admin passwords.
-- ============================================================================

UPDATE users
SET must_change_password = TRUE,
    updated_at = CURRENT_TIMESTAMP
WHERE email = 'admin@placementsetu.local'
  AND password_hash = '$2a$10$7EqJtq98hPqEX7fNZaFWoOhi5m3P1J1a9v1yhBt4C7CVVU2yBGfKa'
  AND must_change_password = FALSE;
