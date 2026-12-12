-- Whether a booking's price was typed by staff when it was made (POST /bookings/staff with agreedTotal) and is
-- therefore an agreed price that follows the nights when the stay is shifted by dates. Set by the server at creation.
ALTER TABLE "Booking" ADD COLUMN "priceSetManually" BOOLEAN NOT NULL DEFAULT false;

-- Bookings made before the column existed: the only record is the history entry written at creation
-- ("...; price set manually: ..."), like V167 reading old moves from theirs.
UPDATE "Booking" b
SET "priceSetManually" = true
WHERE b."source" = 'STAFF'
  AND EXISTS (
    SELECT 1 FROM "AuditLog" a
    WHERE a."entityId" = b."id"
      AND a."action" = 'BOOKING_CREATED'
      AND position('; price set manually: ' IN a."summary") > 0);
