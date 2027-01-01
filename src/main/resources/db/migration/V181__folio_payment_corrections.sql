-- A wrong folio payment can be cancelled and money can be given back (owner's decision, 27 December
-- 2026: ADMIN only). Both are rows of their own with the amount signed the other way, never a change
-- of the row they correct: every reader that sums payments (the folio, the shift, the summary, the
-- revenue export) stays right without knowing corrections exist, and a closed shift keeps its figures.
--
--   PAYMENT       amount > 0, money taken from the guest
--   REFUND        amount < 0, money given back
--   CANCELLATION  the opposite of the row in "cancelsPaymentId", which was a mistake
CREATE TYPE "FolioPaymentKind" AS ENUM ('PAYMENT', 'REFUND', 'CANCELLATION');

ALTER TABLE "FolioPayment"
    ADD COLUMN "kind"             "FolioPaymentKind" NOT NULL DEFAULT 'PAYMENT',
    ADD COLUMN "cancelsPaymentId" text REFERENCES "FolioPayment"(id),
    ADD COLUMN "reason"           text;

-- A row is cancelled at most once, whoever presses twice.
CREATE UNIQUE INDEX "FolioPayment_cancelsPaymentId_key" ON "FolioPayment" ("cancelsPaymentId");

ALTER TABLE "FolioPayment"
    ADD CONSTRAINT "FolioPayment_kind_check" CHECK (
        ("kind" = 'PAYMENT' AND "cancelsPaymentId" IS NULL)
        OR ("kind" = 'REFUND' AND amount < 0 AND "cancelsPaymentId" IS NULL AND "reason" IS NOT NULL)
        OR ("kind" = 'CANCELLATION' AND "cancelsPaymentId" IS NOT NULL AND "reason" IS NOT NULL)
    );
