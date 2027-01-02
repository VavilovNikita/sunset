-- "Days per week" of a weekly pattern was asked for and never used: the month is generated from the weekly day off
-- alone. The field is gone from the API and the screen. The column stays (nothing is lost, and an older build can
-- still run against it) and only gets a value of its own for new rows.
ALTER TABLE "EmployeePattern" ALTER COLUMN "workDaysPerWeek" SET DEFAULT 6;
