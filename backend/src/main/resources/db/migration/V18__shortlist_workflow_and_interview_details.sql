-- ============================================================================
-- V18 — Shortlist Submission, Interview Details, Officer Review & Email Sync
-- Forward-only migration. Preserves all existing migrations and data.
-- ============================================================================

-- 1. Extend notification_type ENUM for shortlist submission lifecycle events
ALTER TYPE notification_type ADD VALUE IF NOT EXISTS 'SHORTLIST_SUBMITTED';
ALTER TYPE notification_type ADD VALUE IF NOT EXISTS 'SHORTLIST_REVISION_REQUESTED';
ALTER TYPE notification_type ADD VALUE IF NOT EXISTS 'SHORTLIST_REJECTED';

-- 2. Explicit pre-check for legacy APPROVED records before altering shortlists.status
DO $$
DECLARE
    v_approved_count INTEGER;
BEGIN
    SELECT COUNT(*) INTO v_approved_count
    FROM shortlists
    WHERE status::text = 'APPROVED';

    IF v_approved_count > 0 THEN
        RAISE EXCEPTION 'V18 migration aborted: % existing shortlists have legacy status APPROVED. Manual remediation required before applying the new ShortlistStatus lifecycle.', v_approved_count;
    END IF;
END $$;

-- 3. Convert shortlists.status from PostgreSQL ENUM to VARCHAR(30) with CHECK constraint
ALTER TABLE shortlists
    ALTER COLUMN status DROP DEFAULT;

ALTER TABLE shortlists
    ALTER COLUMN status TYPE VARCHAR(30) USING status::text;

ALTER TABLE shortlists
    ALTER COLUMN status SET DEFAULT 'DRAFT';

ALTER TABLE shortlists
    DROP CONSTRAINT IF EXISTS chk_shortlists_status;

ALTER TABLE shortlists
    ADD CONSTRAINT chk_shortlists_status CHECK (
        status IN (
            'DRAFT',
            'SUBMITTED',
            'UNDER_REVIEW',
            'REVISION_REQUESTED',
            'REJECTED',
            'EMAIL_SENDING',
            'EMAIL_PARTIALLY_SENT',
            'EMAIL_SENT'
        )
    );

-- 4. Add interview details, submission, review, and email-trigger tracking columns to shortlists
ALTER TABLE shortlists
    ADD COLUMN IF NOT EXISTS interview_date DATE,
    ADD COLUMN IF NOT EXISTS interview_time VARCHAR(50),
    ADD COLUMN IF NOT EXISTS interview_venue VARCHAR(255),
    ADD COLUMN IF NOT EXISTS interview_instructions TEXT,
    ADD COLUMN IF NOT EXISTS submitted_by UUID REFERENCES users(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS reviewed_by UUID REFERENCES users(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS reviewed_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS review_remarks TEXT,
    ADD COLUMN IF NOT EXISTS email_triggered_by UUID REFERENCES users(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS email_triggered_at TIMESTAMPTZ;

CREATE INDEX IF NOT EXISTS idx_shortlists_status ON shortlists(status);

-- 5. Add shortlist and application correlation columns to email_outbox
ALTER TABLE email_outbox
    ADD COLUMN IF NOT EXISTS shortlist_id UUID REFERENCES shortlists(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS application_id UUID REFERENCES applications(id) ON DELETE SET NULL;

CREATE INDEX IF NOT EXISTS idx_email_outbox_shortlist_id ON email_outbox(shortlist_id);
CREATE INDEX IF NOT EXISTS idx_email_outbox_shortlist_status ON email_outbox(shortlist_id, status);
