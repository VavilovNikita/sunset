-- One row per guest request that was carried out with an Idempotency-Key: a repeat of the same request (the answer got
-- lost on a bad connection) finds its row and is answered with what the first one made. The primary key is what stops
-- two copies arriving together. "fingerprint" is a hash of the request, so a key can't be reused for another one.
CREATE TABLE "GuestRequest" (
    "key"         text PRIMARY KEY,
    "fingerprint" text NOT NULL,
    "bookingId"   text REFERENCES "Booking"("id") ON DELETE CASCADE,
    "orderId"     text REFERENCES "Order"("id") ON DELETE CASCADE,
    "createdAt"   timestamp(3) NOT NULL
);
CREATE INDEX "GuestRequest_bookingId_idx" ON "GuestRequest"("bookingId");
CREATE INDEX "GuestRequest_orderId_idx" ON "GuestRequest"("orderId");
