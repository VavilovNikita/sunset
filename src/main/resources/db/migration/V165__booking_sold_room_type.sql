-- The room type the channel sold, kept apart from the booking's own: a move to another type on a stay's first night
-- changes the whole segment in place, so afterwards neither "Booking"."roomId" nor the first segment says what was
-- booked, and every later change from SiteMinder was refused as "a different room type".
ALTER TABLE "Booking" ADD COLUMN "externalRoomId" TEXT;

-- Existing SiteMinder bookings: the type named when the reservation was imported (its BOOKING_CREATED history entry,
-- "... imported for <guest> in <room type> (<dates>) ..."), else - the type renamed since - the first segment's.
-- A plain UPDATE: "updatedAt" is written by the application, and the manager report dates cancellations by it.
UPDATE "Booking" b
SET "externalRoomId" = COALESCE(
    (SELECT r."id"
     FROM "AuditLog" a
     JOIN "Room" r ON position(' in ' || r."name" || ' (' IN a."summary") > 0
     WHERE a."entityId" = b."id" AND a."action" = 'BOOKING_CREATED'
     ORDER BY length(r."name") DESC
     LIMIT 1),
    (SELECT s."roomId" FROM "BookingSegment" s WHERE s."bookingId" = b."id" ORDER BY s."checkIn" LIMIT 1))
WHERE b."source" = 'SITEMINDER';
