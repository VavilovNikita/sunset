-- Separate migration file from anything that uses this value - see CLAUDE.md's Migrations section.
ALTER TYPE "AuditAction" ADD VALUE IF NOT EXISTS 'PAYSLIP_PROFILE_UPDATED';
