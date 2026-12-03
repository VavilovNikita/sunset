-- Payslips (Staff -> Payslips): pay is a monthly salary the accountant keeps off-system, so a payslip is typed in by
-- hand, stored, totalled by the server and printed by the browser. Nothing here reads the roster, attendance or pay
-- rates. The audit values this feature writes are in V171.

-- The template a NEW payslip copies: the printed texts and the two ordered label lists. Singleton like
-- "ServiceChargeSettings" (V161): id pinned to 1 by a CHECK, seeded here, only ever updated.
CREATE TABLE "PayslipSettings" (
    id               integer PRIMARY KEY CHECK (id = 1),
    title            text NOT NULL,
    "companyNameTh"  text NOT NULL,
    "addressTh"      text NOT NULL,
    "addressEn"      text NOT NULL,
    "updatedAt"      timestamp(3) NOT NULL DEFAULT now()
);
INSERT INTO "PayslipSettings" (id, title, "companyNameTh", "addressTh", "addressEn") VALUES (
    1,
    U&'\0E43\0E1A\0E2A\0E33\0E04\0E31\0E0D\0E01\0E32\0E23\0E08\0E48\0E32\0E22\0E40\0E07\0E34\0E19\0E40\0E14\0E37\0E2D\0E19 / Pay Slip',
    U&'\0E1A\0E23\0E34\0E29\0E31\0E17 \0E0B\0E32\0E21\0E32\0E22\0E32 \0E0B\0E32\0E21\0E39\0E22\0E32 \0E08\0E33\0E01\0E31\0E14',
    U&'126/9 \0E2B\0E21\0E39\0E48\0E17\0E35\0E48 3 \0E15.\0E15\0E25\0E34\0E48\0E07\0E07\0E32\0E21 \0E2D.\0E40\0E01\0E32\0E30\0E2A\0E21\0E38\0E22 \0E08.\0E2A\0E38\0E23\0E32\0E29\0E0E\0E23\0E4C\0E18\0E32\0E19\0E35 84140 \0E42\0E17\0E23 077 428 200',
    '126/9 Moo 3 T.Taling Ngam, A.Koh Samui, Suratthani 84140 Tel : 077 428 200'
);

CREATE TABLE "PayslipTemplateLine" (
    id            text PRIMARY KEY,
    side          text NOT NULL CHECK (side IN ('INCOME', 'DEDUCTION')),
    position      integer NOT NULL CHECK (position >= 0),
    label         text NOT NULL CHECK (char_length(btrim(label)) BETWEEN 1 AND 60),
    "allowsNote"  boolean NOT NULL DEFAULT false,
    UNIQUE (side, position) DEFERRABLE INITIALLY IMMEDIATE
);
INSERT INTO "PayslipTemplateLine" (id, side, position, label, "allowsNote") VALUES
    ('payslip-template-income-0', 'INCOME', 0, 'Salary', false),
    ('payslip-template-income-1', 'INCOME', 1, 'Service Charge', false),
    ('payslip-template-income-2', 'INCOME', 2, 'Payroll Taxes', false),
    ('payslip-template-income-3', 'INCOME', 3, 'Social Security', false),
    ('payslip-template-income-4', 'INCOME', 4, 'Staff Meal', false),
    ('payslip-template-income-5', 'INCOME', 5, 'Tip', false),
    ('payslip-template-income-6', 'INCOME', 6, 'Other', true),
    ('payslip-template-deduction-0', 'DEDUCTION', 0, 'Social Security', false),
    ('payslip-template-deduction-1', 'DEDUCTION', 1, 'Payroll Taxes', false),
    ('payslip-template-deduction-2', 'DEDUCTION', 2, 'Staff Meal', false),
    ('payslip-template-deduction-3', 'DEDUCTION', 3, 'Electricity', false),
    ('payslip-template-deduction-4', 'DEDUCTION', 4, 'Over- OC', false),
    ('payslip-template-deduction-5', 'DEDUCTION', 5, 'Other', true),
    ('payslip-template-deduction-6', 'DEDUCTION', 6, 'Provident Fund', false);

-- One payslip: the employee's month as it is printed. The texts are copies (name, department ... and the company
-- block), so a later change to the user record or the template never alters a slip. status is DRAFT -> ISSUED ->
-- (VOID); an issued slip is never edited or deleted.
CREATE TABLE "Payslip" (
    id                  text PRIMARY KEY,
    "employeeUserId"    text NOT NULL REFERENCES "User" (id),
    period              text NOT NULL CHECK (period ~ '^[0-9]{4}-(0[1-9]|1[0-2])$'),
    "employeeName"      text NOT NULL CHECK (char_length(btrim("employeeName")) >= 1),
    department          text CHECK (department IS NULL OR char_length(department) <= 80),
    position            text CHECK (position IS NULL OR char_length(position) <= 80),
    "joinDate"          date,
    "codeName"          text CHECK ("codeName" IS NULL OR char_length("codeName") <= 80),
    title               text NOT NULL,
    "companyNameTh"     text NOT NULL,
    "addressTh"         text NOT NULL,
    "addressEn"         text NOT NULL,
    status              text NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'ISSUED', 'VOID')),
    "issuedAt"          timestamp(3),
    "issuedByUserId"    text REFERENCES "User" (id),
    "voidedAt"          timestamp(3),
    "voidedByUserId"    text REFERENCES "User" (id),
    "voidReason"        text,
    "createdByUserId"   text NOT NULL REFERENCES "User" (id),
    "updatedByUserId"   text NOT NULL REFERENCES "User" (id),
    "createdAt"         timestamp(3) NOT NULL DEFAULT now(),
    "updatedAt"         timestamp(3) NOT NULL DEFAULT now()
);
-- One live payslip per employee and month: the database decides a race, not a check two requests can both pass.
CREATE UNIQUE INDEX "Payslip_one_live_per_month" ON "Payslip" ("employeeUserId", period) WHERE status <> 'VOID';
CREATE INDEX "Payslip_period_idx" ON "Payslip" (period);
CREATE INDEX "Payslip_employee_idx" ON "Payslip" ("employeeUserId", period DESC);

CREATE TABLE "PayslipLine" (
    id            text PRIMARY KEY,
    "payslipId"   text NOT NULL REFERENCES "Payslip" (id) ON DELETE CASCADE,
    side          text NOT NULL CHECK (side IN ('INCOME', 'DEDUCTION')),
    position      integer NOT NULL CHECK (position >= 0),
    label         text NOT NULL,
    "allowsNote"  boolean NOT NULL DEFAULT false,
    note          text CHECK (note IS NULL OR char_length(note) <= 60),
    amount        numeric(12, 2) NOT NULL DEFAULT 0 CHECK (amount >= 0 AND amount <= 9999999.99)
);
CREATE INDEX "PayslipLine_payslip_idx" ON "PayslipLine" ("payslipId", side, position);
