-- Separate migration file from anything that uses these values - see CLAUDE.md's Migrations section.
ALTER TYPE "AuditAction" ADD VALUE IF NOT EXISTS 'SHIFT_CODE_RETIRED';
ALTER TYPE "AuditAction" ADD VALUE IF NOT EXISTS 'SHIFT_CODE_RESTORED';
