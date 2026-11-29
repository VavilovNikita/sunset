-- The morning summary's "Room conflicts: N" block, with its own switch like every other block; on by default.
ALTER TABLE "StaffBotSettings" ADD COLUMN "summaryRoomConflicts" BOOLEAN NOT NULL DEFAULT TRUE;
