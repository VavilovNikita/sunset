-- "Staff (no POS)": a role below WAITER for people who never touch the till. Nobody's role is changed;
-- an administrator gives it on the Users page. Its own file: see V2 and CLAUDE.md's Migrations section.
ALTER TYPE "Role" ADD VALUE IF NOT EXISTS 'STAFF';
