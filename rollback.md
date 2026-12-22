# Recovery playbook

Match recovery to the failing layer. Reverting source cannot repair local data or revoke a published object. Follow constraint.md and preserve a record in DIFFS.md.

## Before touching Git
Verify the root, branch and actual baseline. Commands below are future examples only. Inspect the file's staged and unstaged hunks separately. Use only the exact allowlisted path from the ticket.

```powershell
git rev-parse --show-toplevel
git status --short --branch --untracked-files=all
git rev-parse --verify HEAD
git diff -- path/to/owned-file
git diff --cached -- path/to/owned-file
```

If there is no repository or first commit, compare with a separately preserved baseline. Do not initialize Git as recovery. If changes are mixed, stop automated restoration and prepare a reviewed inverse patch for just the owned lines. Preserve untracked work and staged selections. Obtain permission for any discard. Never use hard reset, force push, blanket restore, clean or automatic stash.

## Narrow source recovery
- An accidental staging operation on an exclusively owned tracked path can be undone with `git restore --staged -- path/to/owned-file` after confirming HEAD exists and the index contained no prior user changes. Working content remains.
- For exclusively owned unstaged edits, preserve a reviewed copy first. With explicit discard authority and verified index, `git restore --worktree -- path/to/owned-file` copies the index into that path. It can overwrite edits. Inspect again before running.
- For a shared committed change use a clean reviewed branch. Inspect `git show --stat <actual-commit>` and full patch. After authorization use `git revert <actual-commit>` with a real reviewed non-merge commit. On conflict stop and inspect. Only abort a revert started by this ticket when the pre-revert state is known clean.
- For new untracked files compare against the creation record. Preserve them unless removal has been explicitly authorized. Never remove a directory as a shortcut.

## Data rehearsal | Q12
Example proposed change adds a reason to Due. Capture a consistent synthetic database snapshot through the storage layer with writes paused. Record schema identity, row counts, foreign-key checks and a sample open cursor. Rehearse upgrade on a copy, interrupt it, reopen and check attempt counts, owner isolation and due ordering. If an older client cannot read the new schema, block downgrade. Ship a reviewed forward repair. Never edit a shipped migration or use destructive fallback. Real restore needs explicit owner consent, compatible backup and reconciliation of newer work.

## Pack and service recovery | Q06, Q09
If validation fails before activation, isolate only the failed staging entry. If a published answer is wrong, stop distribution and issue a higher signed sequence pointing to reviewed permitted material. Never bypass anti-rollback or re-enable withdrawn content. Locally select a still-authorized fallback only under approved recovery policy. Otherwise display unavailable. Preserve historical attempts and publish a correction notice.

For an interrupted cloud release freeze publication, compare object digest with manifest and audit event, then complete or supersede the authorized operation once. Never delete referenced objects. Recheck Q02, Q03, Q06, Q09 and Q12 as applicable. Record actual restored state, unresolved exposure and who can resume.