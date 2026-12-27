-- A cancelled folio payment and a refund are written to the history under actions of their own.
-- Separate migration file from anything that uses these values - see CLAUDE.md's Migrations section.
ALTER TYPE "AuditAction" ADD VALUE IF NOT EXISTS 'BOOKING_FOLIO_PAYMENT_CANCELLED';
ALTER TYPE "AuditAction" ADD VALUE IF NOT EXISTS 'BOOKING_FOLIO_REFUNDED';
