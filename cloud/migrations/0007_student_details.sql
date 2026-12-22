-- Details the owner keeps for each student and the app shows read-only.
ALTER TABLE learner ADD COLUMN first_name TEXT NOT NULL DEFAULT '';
ALTER TABLE learner ADD COLUMN last_name TEXT NOT NULL DEFAULT '';
ALTER TABLE learner ADD COLUMN phone TEXT NOT NULL DEFAULT '';
ALTER TABLE learner ADD COLUMN email TEXT NOT NULL DEFAULT '';
ALTER TABLE learner ADD COLUMN city TEXT NOT NULL DEFAULT '';
ALTER TABLE learner ADD COLUMN dob TEXT NOT NULL DEFAULT '';
ALTER TABLE learner ADD COLUMN batch TEXT NOT NULL DEFAULT '';
-- Photo: a small JPEG (base64) and a short version string the phone uses to know when to fetch it again.
ALTER TABLE learner ADD COLUMN photo TEXT;
ALTER TABLE learner ADD COLUMN photo_v TEXT;
-- Existing students: their single name becomes the first name.
UPDATE learner SET first_name = name WHERE first_name = '';
