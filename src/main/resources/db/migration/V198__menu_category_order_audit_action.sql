-- The order of the menu's categories, written to the history under an action of its own.
-- Separate migration file from anything that uses this value - see CLAUDE.md's Migrations section.
ALTER TYPE "AuditAction" ADD VALUE IF NOT EXISTS 'MENU_CATEGORY_ORDER_CHANGED';
