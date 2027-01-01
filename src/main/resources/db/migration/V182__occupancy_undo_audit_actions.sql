-- A check-in or check-out undone the same day is written to the history under actions of their own.
-- Separate migration file from anything that uses these values - see CLAUDE.md's Migrations section.
ALTER TYPE "AuditAction" ADD VALUE IF NOT EXISTS 'BOOKING_CHECK_IN_UNDONE';
ALTER TYPE "AuditAction" ADD VALUE IF NOT EXISTS 'BOOKING_CHECK_OUT_UNDONE';
