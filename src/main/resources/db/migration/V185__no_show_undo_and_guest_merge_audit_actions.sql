-- A no-show taken back and two guest cards merged are written to the history under actions of their own.
-- Nothing in this file uses the new values - see CLAUDE.md's Migrations section.
ALTER TYPE "AuditAction" ADD VALUE IF NOT EXISTS 'BOOKING_NO_SHOW_UNDONE';
ALTER TYPE "AuditAction" ADD VALUE IF NOT EXISTS 'GUESTS_MERGED';
