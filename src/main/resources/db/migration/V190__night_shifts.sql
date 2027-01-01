-- A shift may end on the next day (22:00-06:00): an end that is not after its start means "next day". Equal start and
-- end stays refused. Only the last interval may cross midnight, so the first half of a split still ends after it
-- starts. Every existing row satisfied the stricter rule these replace, so the new ones validate. That the second half
-- starts after the first ends is the service's rule: older rows with overlapping halves exist and must stay readable.
ALTER TABLE "ShiftCode" DROP CONSTRAINT shift_code_interval1_order;
ALTER TABLE "ShiftCode" DROP CONSTRAINT shift_code_interval2_order;
ALTER TABLE "ShiftCode" ADD CONSTRAINT shift_code_interval1_order
    CHECK ("startTime1" IS NULL OR ("endTime1" <> "startTime1" AND ("startTime2" IS NULL OR "endTime1" > "startTime1")));
ALTER TABLE "ShiftCode" ADD CONSTRAINT shift_code_interval2_order
    CHECK ("startTime2" IS NULL OR "endTime2" <> "startTime2");

-- The work day an administrator put a punch on (PUT /attendance/day), also written when a correction voids a punch.
-- NULL - every scanned punch, and everything from before this - means the day is worked out on reading
-- (AttendanceWorkDays); nothing stored is rewritten.
ALTER TABLE "AttendancePunch" ADD COLUMN "workDate" date;
