-- V17: Approve pre-existing COMPLETE student profiles that were defaulted to DRAFT when V12 added approval_status
UPDATE student_profiles
SET approval_status = 'APPROVED',
    reviewed_at = COALESCE(reviewed_at, NOW())
WHERE profile_status = 'COMPLETE'
  AND approval_status = 'DRAFT';
