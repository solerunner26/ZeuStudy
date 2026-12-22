# Change and release ledger

## Current baseline
This pack describes planned work. No Git commit, branch, application release, approval or executed application test is asserted. The documentation inventory is in handover.md. A ZIP digest is delivery evidence only. Never use it as a Git commit.

## Record structure
Allocate the next unused D number per atomic ticket. Keep one chronological series. Append transitions with real timestamps and references. Do not overwrite rejected proposals. A revision to scope returns to proposed status.

|State|Required record|Exit condition|
|---|---|---|
|Proposed|M ticket, U/ADR basis, observed baseline or unknown, read set, exact writable list, exclusions, expected behavior, risk, Q and recovery|Scope and dependencies understood.|
|Approved|Actor, source of authorization, precise scope, environment, validity and exceptions|Authority covers this operation. No inferred permission for adjacent work.|
|Applied|Actual paths including new files, before/after behavior, relevant hunks, commands, unexpected outputs, owner and model attribution|Diff reconciled to proposal. Mark uncommitted work clearly.|
|Verified|Gate-by-gate observations, fixture or real environment, redacted evidence, skipped checks, review and open R/B|Required gates pass for the claimed stage only.|
|Released or rolled back|Actual artifact digest, distributed target, approval, migration and pack references, prior compatible state, recovery result|Reconcile deployed state and remaining risk.|

A blocked or abandoned entry preserves the last reached state and reason. No blank line or checkbox means approved. Evidence for a human decision can be a dated request with precise scope. Keep credentials and private chat text outside this log.

## Worked proposal only
For M03.02 the expected behavior is one saved verdict after two rapid taps. The planned diff would add a unique slot write and a Due update in the same transaction. Name the concrete DAO, use case and test after the scaffold exists. Exclude scoring formula changes, cloud and lockfiles. Link R02, Q03 and rollback.md. No record number, implementation or approval is implied by this illustration.

## Trace checks
Compare Git status, staged and working patches and new file contents with the declared paths. Inspect actual parent and resulting commits when available. If there is no commit, say so and record the observed local diff. Distinguish Git object ID, artifact SHA-256, pack digest and schema identity. Never paste guessed values.

For a release follow artifact to build inputs to verified D entries to tickets and recovery point. Reverse the chain during incident review. Include whether any installed database can safely use the earlier client. A failed rollback remains an open incident in bugs.md. Update handover.md with the next action.