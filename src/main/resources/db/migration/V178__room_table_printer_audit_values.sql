-- Deleting a room type and every change of a table or a printer are written to the history.
-- Separate migration file from anything that uses these values - see CLAUDE.md's Migrations section.
ALTER TYPE "AuditAction" ADD VALUE IF NOT EXISTS 'ROOM_DELETED';
ALTER TYPE "AuditAction" ADD VALUE IF NOT EXISTS 'POS_TABLE_CREATED';
ALTER TYPE "AuditAction" ADD VALUE IF NOT EXISTS 'POS_TABLE_UPDATED';
ALTER TYPE "AuditAction" ADD VALUE IF NOT EXISTS 'POS_TABLE_DELETED';
ALTER TYPE "AuditAction" ADD VALUE IF NOT EXISTS 'PRINTER_CREATED';
ALTER TYPE "AuditAction" ADD VALUE IF NOT EXISTS 'PRINTER_UPDATED';
ALTER TYPE "AuditAction" ADD VALUE IF NOT EXISTS 'PRINTER_DELETED';
ALTER TYPE "AuditEntityType" ADD VALUE IF NOT EXISTS 'PRINTER';
