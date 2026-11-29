-- Medical (sick leave) certificates kept per employee and period, and the shift-code flag that says which
-- codes expect one. The audit values this feature writes are in V169 (an enum value cannot be used in the
-- transaction that adds it).

-- A classification like "kind", changed in place (see ShiftCodeService#updateRequiresCertificate). Only an
-- absence code can carry it; COALESCE so a code with no kind yet cannot.
ALTER TABLE "ShiftCode" ADD COLUMN "requiresCertificate" boolean NOT NULL DEFAULT false;
ALTER TABLE "ShiftCode" ADD CONSTRAINT shift_code_certificate_is_absence
    CHECK (NOT "requiresCertificate" OR COALESCE(kind = 'ABSENCE', false));

-- The hotel's own MC code, however it is typed. Retired versions are left as they were.
UPDATE "ShiftCode" SET "requiresCertificate" = true
 WHERE active AND lower(btrim(code)) = 'mc' AND kind = 'ABSENCE';

CREATE TABLE "MedicalCertificate" (
    id                 text PRIMARY KEY,
    "employeeUserId"   text NOT NULL REFERENCES "User" (id),
    "fromDate"         date NOT NULL,
    "toDate"           date NOT NULL,
    note               text CHECK (note IS NULL OR char_length(note) <= 300),
    "uploadedByUserId" text NOT NULL REFERENCES "User" (id),
    "createdAt"        timestamp(3) NOT NULL DEFAULT now(),
    "updatedAt"        timestamp(3) NOT NULL DEFAULT now(),
    -- Both ends inclusive, at most 90 days.
    CONSTRAINT medical_certificate_period CHECK ("toDate" >= "fromDate" AND "toDate" - "fromDate" <= 89)
);
CREATE INDEX "MedicalCertificate_employee_idx" ON "MedicalCertificate" ("employeeUserId", "fromDate");
CREATE INDEX "MedicalCertificate_period_idx" ON "MedicalCertificate" ("fromDate", "toDate");

-- The file itself is on disk under {uploads}/medical-certificates/{certificateId}/{storedName}, served only by
-- the authenticated download. The name it was uploaded with lives here and nowhere else.
CREATE TABLE "MedicalCertificateFile" (
    id              text PRIMARY KEY,
    "certificateId" text NOT NULL REFERENCES "MedicalCertificate" (id),
    "storedName"    text NOT NULL,
    "originalName"  text NOT NULL,
    "contentType"   text NOT NULL CHECK ("contentType" IN ('application/pdf', 'image/jpeg', 'image/png')),
    "sizeBytes"     bigint NOT NULL CHECK ("sizeBytes" > 0),
    "uploadedAt"    timestamp(3) NOT NULL DEFAULT now()
);
CREATE INDEX "MedicalCertificateFile_certificate_idx" ON "MedicalCertificateFile" ("certificateId");
CREATE UNIQUE INDEX "MedicalCertificateFile_stored_key" ON "MedicalCertificateFile" ("certificateId", "storedName");
