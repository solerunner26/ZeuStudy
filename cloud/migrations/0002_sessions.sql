-- Attendance log: one row per study session (lesson, review, practice, mock, video), sent by the app on sync.
CREATE TABLE study_session (
  id TEXT PRIMARY KEY,
  learner TEXT NOT NULL REFERENCES learner(id) ON DELETE CASCADE,
  kind TEXT NOT NULL,          -- lesson | recall | practice | mock
  unit TEXT,
  chapter TEXT,
  origin TEXT NOT NULL,        -- path | own
  started INTEGER NOT NULL,    -- unix seconds, phone clock
  ended INTEGER NOT NULL,
  active_s INTEGER NOT NULL,   -- counted active seconds (idle and background excluded)
  video_s INTEGER NOT NULL DEFAULT 0,
  received INTEGER NOT NULL
);
CREATE INDEX study_session_learner ON study_session(learner, started);
