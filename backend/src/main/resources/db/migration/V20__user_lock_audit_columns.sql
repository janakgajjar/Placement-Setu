-- ============================================================================
-- Change 3: Account Lock Audit Columns on users table
-- Adds locked_at, unlocked_by, and unlocked_at for 15-minute lockout & officer unlock.
-- ============================================================================

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS locked_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS unlocked_by UUID REFERENCES users(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS unlocked_at TIMESTAMPTZ;
