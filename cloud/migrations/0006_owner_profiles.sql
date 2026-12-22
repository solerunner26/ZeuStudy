-- The owner sets each student's profile, and the portal can show an invite code again until it is used.
-- code_enc: the unused invite code, AES-GCM sealed with a key derived from the server's signing key. Cleared on first sign-in.
ALTER TABLE learner ADD COLUMN code_enc TEXT;
ALTER TABLE learner ADD COLUMN note TEXT NOT NULL DEFAULT '';
