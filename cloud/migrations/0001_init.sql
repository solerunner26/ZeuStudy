-- ZeuStudy cloud schema. Forward-only: add a new numbered migration for every change.

CREATE TABLE learner (
  id TEXT PRIMARY KEY,
  name TEXT NOT NULL,
  code_hash TEXT UNIQUE,              -- sha256 of the invite code; cleared after first sign-in
  active INTEGER NOT NULL DEFAULT 1,
  created INTEGER NOT NULL,
  enrolled INTEGER,                   -- first sign-in
  consent INTEGER,                    -- privacy notice accepted at
  exams TEXT NOT NULL DEFAULT '[]',   -- JSON array of exam ids chosen at profile creation
  primary_exam TEXT,
  lang TEXT NOT NULL DEFAULT 'hi',
  focus_subject TEXT,
  push_token TEXT,
  push_on INTEGER NOT NULL DEFAULT 0,
  quiet_start INTEGER NOT NULL DEFAULT 22,
  quiet_end INTEGER NOT NULL DEFAULT 8,
  last_sync INTEGER,
  app_version TEXT
);

CREATE TABLE session (
  hash TEXT PRIMARY KEY,
  learner TEXT REFERENCES learner(id) ON DELETE CASCADE,  -- NULL for the owner
  kind TEXT NOT NULL CHECK (kind IN ('student','owner')),
  csrf TEXT,
  created INTEGER NOT NULL,
  expires INTEGER NOT NULL
);
CREATE INDEX session_learner ON session(learner);

CREATE TABLE daily (
  learner TEXT NOT NULL REFERENCES learner(id) ON DELETE CASCADE,
  day TEXT NOT NULL,                  -- IST calendar day
  seq INTEGER NOT NULL,
  path_s INTEGER NOT NULL,            -- active seconds on the recommended path
  own_s INTEGER NOT NULL,             -- active seconds on self-chosen study
  lessons INTEGER NOT NULL,
  practice INTEGER NOT NULL,
  correct INTEGER NOT NULL,
  topics TEXT NOT NULL,               -- JSON {chapterId: {opened, finished, seconds, attempted, correct}}
  updated INTEGER NOT NULL,
  PRIMARY KEY (learner, day)
);

CREATE TABLE mock_result (
  id TEXT PRIMARY KEY,
  learner TEXT NOT NULL REFERENCES learner(id) ON DELETE CASCADE,
  exam TEXT NOT NULL,
  taken INTEGER NOT NULL,
  body TEXT NOT NULL                  -- JSON {total, attempted, correct, score, max, seconds, subjects}
);
CREATE INDEX mock_learner ON mock_result(learner, taken);

CREATE TABLE issue (
  id TEXT PRIMARY KEY,
  learner TEXT REFERENCES learner(id) ON DELETE SET NULL,
  unit TEXT NOT NULL,
  question TEXT,
  version INTEGER NOT NULL,
  reason TEXT NOT NULL,
  note TEXT NOT NULL DEFAULT '',
  created INTEGER NOT NULL,
  state TEXT NOT NULL DEFAULT 'open' CHECK (state IN ('open','fixed','withdrawn','closed')),
  resolution TEXT,
  reviewed INTEGER
);
CREATE INDEX issue_state ON issue(state, created);

CREATE TABLE message (
  id TEXT PRIMARY KEY,
  learner TEXT NOT NULL REFERENCES learner(id) ON DELETE CASCADE,
  text TEXT NOT NULL,
  link TEXT NOT NULL DEFAULT 'today',
  created INTEGER NOT NULL,
  state TEXT NOT NULL CHECK (state IN ('queued','pushed','delivered','cancelled')),
  channel TEXT,                       -- push or sync
  delivered INTEGER
);
CREATE INDEX message_learner ON message(learner, state);

-- CMS --------------------------------------------------------------------

CREATE TABLE exam (
  id TEXT PRIMARY KEY,
  en TEXT NOT NULL, hi TEXT NOT NULL,
  detail_en TEXT NOT NULL DEFAULT '', detail_hi TEXT NOT NULL DEFAULT '',
  mock TEXT NOT NULL,                 -- JSON {questions, minutes, plus, minus}
  ord INTEGER NOT NULL,
  active INTEGER NOT NULL DEFAULT 1
);

CREATE TABLE subject (
  id TEXT PRIMARY KEY,
  en TEXT NOT NULL, hi TEXT NOT NULL,
  glyph TEXT NOT NULL, tone TEXT NOT NULL,
  ord INTEGER NOT NULL
);

CREATE TABLE chapter (
  id TEXT PRIMARY KEY,
  subject TEXT NOT NULL REFERENCES subject(id),
  en TEXT NOT NULL, hi TEXT NOT NULL,
  ord INTEGER NOT NULL
);

CREATE TABLE exam_chapter (
  exam TEXT NOT NULL REFERENCES exam(id) ON DELETE CASCADE,
  chapter TEXT NOT NULL REFERENCES chapter(id) ON DELETE CASCADE,
  PRIMARY KEY (exam, chapter)
);

CREATE TABLE source (
  id TEXT PRIMARY KEY,
  title TEXT NOT NULL,
  exam TEXT,
  subject TEXT,
  rights TEXT NOT NULL CHECK (rights IN ('own','licensed','open','reference')),
  trusted INTEGER NOT NULL DEFAULT 0, -- gate-passing items from a trusted source go live automatically
  pages INTEGER,
  note TEXT NOT NULL DEFAULT '',
  created INTEGER NOT NULL
);

CREATE TABLE unit (
  id TEXT PRIMARY KEY,
  subject TEXT NOT NULL,
  chapter TEXT NOT NULL,
  ord INTEGER NOT NULL,
  version INTEGER NOT NULL,
  status TEXT NOT NULL CHECK (status IN ('draft','held','live','withdrawn')),
  body TEXT NOT NULL,                 -- JSON lesson unit (bilingual idea, example, question variants)
  source TEXT,
  page_ref TEXT,
  gate TEXT NOT NULL DEFAULT '{}',    -- JSON result of the automated checks
  updated INTEGER NOT NULL
);
CREATE INDEX unit_subject ON unit(subject, status, ord);

CREATE TABLE job (
  id TEXT PRIMARY KEY,
  source TEXT,
  label TEXT NOT NULL,
  state TEXT NOT NULL,
  detail TEXT NOT NULL DEFAULT '',
  created INTEGER NOT NULL,
  updated INTEGER NOT NULL
);

CREATE TABLE pack (
  series TEXT PRIMARY KEY,            -- a subject id, or 'catalog'
  version INTEGER NOT NULL,
  sha256 TEXT NOT NULL,
  bytes INTEGER NOT NULL,
  units INTEGER NOT NULL,
  published INTEGER NOT NULL
);

CREATE TABLE setting (k TEXT PRIMARY KEY, v TEXT NOT NULL);

CREATE TABLE audit (at INTEGER NOT NULL, actor TEXT NOT NULL, action TEXT NOT NULL, target TEXT);
CREATE INDEX audit_at ON audit(at);
