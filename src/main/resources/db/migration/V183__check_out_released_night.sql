-- The nights an early check-out took off a stay, as they were (room, price): what undoing that check-out
-- puts back. Without them the nights could only return at today's rates, not at the agreed ones.
CREATE TABLE "CheckOutReleasedNight" (
    id           text PRIMARY KEY,
    "bookingId"  text NOT NULL REFERENCES "Booking" (id) ON DELETE CASCADE,
    date         date NOT NULL,
    "roomId"     text NOT NULL REFERENCES "Room" (id) ON DELETE CASCADE,
    "roomUnitId" text REFERENCES "RoomUnit" (id) ON DELETE SET NULL,
    "hotelRate"  boolean NOT NULL,
    price        numeric(10, 2) NOT NULL,
    UNIQUE ("bookingId", date)
);
