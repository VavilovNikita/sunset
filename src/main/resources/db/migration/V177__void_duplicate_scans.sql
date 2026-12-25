-- A finger put on the terminal twice in a row was ignored by ingestion but never remembered, so the next
-- full read of the terminal's log brought it back; once the employee had a later punch that day it was
-- stored (AttendanceService#ingestDevicePunch, fixed together with this migration). Each such day read
-- 06:57-06:57, 16:02-? with no worked hours.
--
-- 1. Those repeats are voided, never deleted: a SCANNER punch less than two minutes after the previous
--    kept punch, or less than two minutes from a scanner punch a person had already corrected away when
--    the repeat was stored. MANUAL punches are not touched.
-- 2. The system does it, so a void may now have no user; the other three void columns still come together.
-- 3. The direction of SCANNER punches is set again by position (IN, OUT, IN, ...): the late repeats, and
--    any punch stored after a later one, had shifted it. This is the one exception to "a void is the only
--    change a punch ever gets"; from now on ingestion keeps the order itself.
--
-- Running it again changes nothing.
ALTER TABLE "AttendancePunch" DROP CONSTRAINT IF EXISTS attendance_punch_void_columns_together;
ALTER TABLE "AttendancePunch" ADD CONSTRAINT attendance_punch_void_columns_together
    CHECK (("voidedAt" IS NULL) = ("voidedByCorrectionId" IS NULL)
       AND ("voidedAt" IS NULL) = ("voidReason" IS NULL)
       AND ("voidedAt" IS NOT NULL OR "voidedByUserId" IS NULL));

DO $$
DECLARE
    punch RECORD;
    kept_employee text;
    kept_at timestamp;
    repeats text[] := '{}';
BEGIN
    FOR punch IN
        SELECT p.id, p."employeeUserId" AS employee, p."punchAt" AS at, p.source::text AS source,
               EXISTS (SELECT 1 FROM "AttendancePunch" v
                       WHERE v."employeeUserId" = p."employeeUserId"
                         AND v.source::text = 'SCANNER'
                         AND v."voidedByUserId" IS NOT NULL
                         AND v."voidedAt" < p."createdAt"
                         AND v."punchAt" > p."punchAt" - interval '2 minutes'
                         AND v."punchAt" < p."punchAt" + interval '2 minutes') AS corrected_away
        FROM "AttendancePunch" p
        WHERE p."voidedAt" IS NULL
        ORDER BY p."employeeUserId", p."punchAt", p.id
    LOOP
        IF punch.source = 'SCANNER'
           AND (punch.corrected_away
                OR (kept_employee = punch.employee AND punch.at - kept_at < interval '2 minutes')) THEN
            repeats := repeats || punch.id::text;
        ELSE
            kept_employee := punch.employee;
            kept_at := punch.at;
        END IF;
    END LOOP;

    UPDATE "AttendancePunch" p
    SET "voidedAt" = now() AT TIME ZONE 'UTC',
        "voidedByCorrectionId" = 'duplicate-scan:' || p."employeeUserId" || ':' || p."punchAt"::date,
        "voidReason" = 'Duplicate scan removed automatically'
    WHERE p.id = ANY (repeats);
END $$;

UPDATE "AttendancePunch" p
SET direction = CASE WHEN o.position % 2 = 1 THEN 'IN'::"PunchDirection" ELSE 'OUT'::"PunchDirection" END
FROM (SELECT id, row_number() OVER (PARTITION BY "employeeUserId", "punchAt"::date ORDER BY "punchAt", id) AS position
      FROM "AttendancePunch" WHERE "voidedAt" IS NULL) o
WHERE o.id = p.id
  AND p.source::text = 'SCANNER'
  AND p.direction IS DISTINCT FROM (CASE WHEN o.position % 2 = 1 THEN 'IN'::"PunchDirection" ELSE 'OUT'::"PunchDirection" END);
