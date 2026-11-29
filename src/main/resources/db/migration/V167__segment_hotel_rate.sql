-- Whether a part's price is the hotel's own now and no longer what was agreed when the booking was made: set by a move
-- at the new room type's rate and by a reprice. The SiteMinder import reads it for a moved stay - a move that kept the
-- price still takes SiteMinder's new total, one that changed it is left to a person.
ALTER TABLE "BookingSegment" ADD COLUMN "hotelRate" BOOLEAN NOT NULL DEFAULT false;

-- Moves made before the column existed. Nothing but the history entry says which rate a move used ("; original rate
-- kept, total ..."; entries from before there was a choice repriced the moved nights and carry neither clause), so a
-- SiteMinder booking with any relocation that did not keep the rate, or a reprice by a member of staff (the import's
-- own entries have no role), is marked as a whole. A plain UPDATE: nothing else about the booking changes.
UPDATE "BookingSegment" s
SET "hotelRate" = true
FROM "Booking" b
WHERE s."bookingId" = b."id"
  AND b."source" = 'SITEMINDER'
  AND EXISTS (
    SELECT 1 FROM "AuditLog" a
    WHERE a."entityId" = b."id"
      AND ((a."action" = 'BOOKING_RELOCATED' AND position('; original rate kept, total ' IN a."summary") = 0)
        OR (a."action" = 'BOOKING_REPRICED' AND a."actorRole" IS NOT NULL)));
