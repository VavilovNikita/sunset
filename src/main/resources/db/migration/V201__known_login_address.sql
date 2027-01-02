-- Where an account has signed in from lately (LoginAttemptLimiter): such an address is not held to the limits that
-- count strangers' guesses. It was kept in memory only, so after every release a guesser could shut everybody out.
-- "pair" is a hash of scope, address and account: nobody's address is readable here. Additive.
CREATE TABLE "KnownLoginAddress" (
    "pair" TEXT PRIMARY KEY,
    "lastSuccessAt" TIMESTAMP(3) NOT NULL
);
