-- An administrator corrected a staff email; a person signed themselves out on all devices.
-- Separate migration file from anything that uses these values - see CLAUDE.md's Migrations section.
ALTER TYPE "AuditAction" ADD VALUE IF NOT EXISTS 'USER_EMAIL_CHANGED';
ALTER TYPE "AuditAction" ADD VALUE IF NOT EXISTS 'USER_SIGNED_OUT_EVERYWHERE';
