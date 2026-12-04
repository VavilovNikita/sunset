-- Payroll profile (Staff -> Payslips -> Employees): the facts about a person that do not change from one payslip to
-- the next - the name as printed, department, position, join date, code name - and the standard amounts of the
-- template's lines. A new payslip is prefilled from it (see PayslipService). One row per employee, updated in place:
-- it is a fact about the person, not an agreed term; history is in the audit log and in the issued slips.
-- The audit value is in V173.
CREATE TABLE "EmployeePayrollProfile" (
    id                text PRIMARY KEY,
    "employeeUserId"  text NOT NULL UNIQUE REFERENCES "User" (id),
    "displayName"     text CHECK ("displayName" IS NULL OR char_length("displayName") BETWEEN 1 AND 80),
    department        text CHECK (department IS NULL OR char_length(department) BETWEEN 1 AND 80),
    position          text CHECK (position IS NULL OR char_length(position) BETWEEN 1 AND 80),
    "joinDate"        date,
    "codeName"        text CHECK ("codeName" IS NULL OR char_length("codeName") BETWEEN 1 AND 80),
    "updatedByUserId" text REFERENCES "User" (id),
    "createdAt"       timestamp(3) NOT NULL DEFAULT now(),
    "updatedAt"       timestamp(3) NOT NULL DEFAULT now()
);

-- A standard amount is matched to a template line by side + label (not by id: the template's lines are replaced
-- wholesale when it is edited). A label the template no longer has is kept here and ignored when a slip is made.
CREATE TABLE "EmployeePayrollStandardLine" (
    id            text PRIMARY KEY,
    "profileId"   text NOT NULL REFERENCES "EmployeePayrollProfile" (id) ON DELETE CASCADE,
    side          text NOT NULL CHECK (side IN ('INCOME', 'DEDUCTION')),
    label         text NOT NULL CHECK (char_length(btrim(label)) BETWEEN 1 AND 60),
    amount        numeric(12, 2) NOT NULL CHECK (amount >= 0 AND amount <= 9999999.99),
    UNIQUE ("profileId", side, label)
);
