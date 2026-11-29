-- V168 asked for a certificate on the active MC rows only, so a day entered under an older version of the code
-- showed neither the paperclip nor "No certificate". Every version of MC asks for one. Running this twice changes
-- nothing: both statements only touch rows that are not yet as they should be.

-- The flag belongs to absence codes (shift_code_certificate_is_absence). A version older than the "kind" column
-- may still have none; one with no hours that does not count as worked is exactly what ABSENCE means. A version of
-- MC that has hours or counts as worked is not an absence and is left as it is.
UPDATE "ShiftCode" SET kind = 'ABSENCE'
 WHERE lower(btrim(code)) = 'mc'
   AND kind IS NULL
   AND "startTime1" IS NULL AND "startTime2" IS NULL
   AND NOT "countsAsWorked";

UPDATE "ShiftCode" SET "requiresCertificate" = true
 WHERE lower(btrim(code)) = 'mc'
   AND kind = 'ABSENCE'
   AND NOT "requiresCertificate";
