-- Automatic pack generation: one row per seven-day pack the server writes with outside AI services.
-- The job moves one stage at a time (plan, day1 … day7, final) so a crash or a used-up free limit loses at most one stage.
-- Nothing here reaches students: a finished job waits for the owner to review it.
CREATE TABLE gen_job (
  id TEXT PRIMARY KEY,
  status TEXT NOT NULL,              -- queued | running | ready | failed | cancelled
  stage TEXT NOT NULL,               -- plan | day1 … day7 | final | done
  subject TEXT NOT NULL,
  chapter TEXT NOT NULL,
  subject_name TEXT NOT NULL,        -- English names, as the prompt names them
  topic_name TEXT NOT NULL,
  title_en TEXT NOT NULL,
  title_hi TEXT NOT NULL,
  rights TEXT NOT NULL,
  source TEXT NOT NULL,              -- PDF file name, for the owner
  concepts TEXT NOT NULL DEFAULT '[]',
  page_spec TEXT NOT NULL DEFAULT '',
  pages TEXT NOT NULL,               -- JSON array of the PDF's page text; pages[0] is page 1
  plan TEXT NOT NULL DEFAULT '',
  days TEXT NOT NULL DEFAULT '[]',   -- JSON array of day objects as the AI sent them (after repairs)
  report TEXT NOT NULL DEFAULT '[]', -- JSON [{day, problems, look, minutes, provider, tries}]
  log TEXT NOT NULL DEFAULT '[]',    -- JSON [{at, stage, provider, model, ok, kind, note}], newest last, capped
  error TEXT NOT NULL DEFAULT '',
  lease INTEGER NOT NULL DEFAULT 0,  -- a stage is running until this time; stops two runs of one job
  created INTEGER NOT NULL,
  updated INTEGER NOT NULL
);
CREATE INDEX gen_job_updated ON gen_job (updated DESC);
