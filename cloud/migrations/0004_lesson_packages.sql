-- Typed-block lesson packages (schema_version 1). One row per concept: the latest saved revision.
-- Placement (subject, chapter) is chosen by the owner at upload; a package's own exam tags are never used for exam views.
CREATE TABLE lesson_pkg (
  concept_id TEXT PRIMARY KEY,
  revision INTEGER NOT NULL,
  status TEXT NOT NULL,              -- live | held | withdrawn
  subject TEXT NOT NULL,
  chapter TEXT NOT NULL,
  body TEXT NOT NULL,                -- exact JSON bytes that students receive
  sha256 TEXT NOT NULL,
  assets TEXT NOT NULL,              -- JSON array of {path, sha256, bytes, mime}
  gate TEXT NOT NULL,                -- JSON {problems, checked}
  updated INTEGER NOT NULL
);
