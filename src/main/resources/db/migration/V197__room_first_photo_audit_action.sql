-- "Make this the first photo" on a room type is written to the history under an action of its own.
-- Separate migration file from anything that uses this value - see CLAUDE.md's Migrations section.
ALTER TYPE "AuditAction" ADD VALUE IF NOT EXISTS 'ROOM_FIRST_PHOTO_CHANGED';
