-- A student pasted their own YouTube link. The laptop studio reads its captions, finds the concept and
-- links (or writes) the matching ZeuStudy pack. One row per learner and video.
CREATE TABLE video_request (
  id TEXT PRIMARY KEY,                -- phone-made id, idempotent across retries
  learner TEXT NOT NULL REFERENCES learner(id) ON DELETE CASCADE,
  video TEXT NOT NULL,                -- 11-character YouTube id
  title TEXT,
  state TEXT NOT NULL DEFAULT 'new' CHECK (state IN ('new','working','ready','failed')),
  unit TEXT,                          -- the pack (lesson unit id) for this video once ready
  detail TEXT NOT NULL DEFAULT '',
  created INTEGER NOT NULL,
  updated INTEGER NOT NULL,
  UNIQUE (learner, video)
);
CREATE INDEX video_request_state ON video_request(state, created);
