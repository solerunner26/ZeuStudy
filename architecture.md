# Proposed architecture | local study first

Status and alternatives live in decision.md. Screen names match flow.md. These are logical packages for one initial app module. Split modules only after measured build or ownership pressure.

```text
app/src/main/
  java/<namespace>/
    shell/                 activity, navigation, composition root
    design/                theme, controls, semantics
    feature/               welcome, today, practice, review, progress,
                           packs, revision, lessons, reports, settings
    domain/                session, scoring, clock, selection, ports
    data/local/            Room entities, DAO, migrations, transactions
    data/pack/             parser, verifier, staging and activation
    data/remote/           optional transport, auth and outbox adapters
  res/values/              strings, plurals, dimensions
app/src/{test,androidTest}/  synthetic data, fake clock, device checks
studio/                     optional isolated editorial UI
cloud/                      optional Worker contracts and storage adapters
```

Android 12+ proposed Kotlin/Compose client. Screen emits intent to a ViewModel. ViewModel exposes immutable state from domain use cases. Ports include StudyStore, Clock, PackSource, Identity and ReportSink. Only shell wires implementations. Domain imports neither Android nor SQL. UI never trusts transport responses directly. Room drives visible study state including after process death. Keep drafts durable on selection and derive feedback from committed attempts. Route arguments contain local keys only. Reopen by owner and validate every key.

## Proposed Room contract
PK means primary key, FK points to the named parent PK unless a field is specified, UQ means unique. All fields required except ?. Store UTC instants and explicit local day keys. Index each FK and the filtering columns indicated by access patterns.

|Table|Fields and constraints|
|---|---|
|Space|spaceId PK, kind, accountRef? UQ, createdAt. Single guest, opaque account references only.|
|Preference|spaceId PK FK Space, examFilter?, zone, reminderOn, reminderLocalTime?, summaryOn. Both switches default off.|
|Edition|editionId PK, sourceLabel, editionLabel, sourceDate, rightsRef, allowedUses, validUntil?, status. Only permitted display metadata travels.|
|Pack|revisionId PK, series, sequence, digest, format, keyRef, status, installedAt. UQ(series,sequence). Immutable verified payload.|
|Active|series PK, revisionId FK Pack. Series must agree. One verified active revision per series.|
|Item|itemId PK, stableKey, revisionId FK Pack, editionId FK Edition, subject, topic, stem, explanation, checkedOn, status. UQ(revisionId,stableKey). Index subject/topic/status.|
|Choice|itemId FK Item, ordinal, body, correct. PK(itemId,ordinal). Require distinct choices and exactly one correct before activation.|
|Session|sessionId PK, spaceId FK Space, mode, startedAt, cursor, state. At most one open session per space and mode.|
|Slot|sessionId FK Session, position, itemId FK Item, draftOrdinal?. PK(sessionId,position), UQ(sessionId,itemId). Draft references that item's Choice.|
|Attempt|sessionId, position, itemId, ordinal, outcome, submittedAt, ruleRef. PK(sessionId,position) FK Slot. Require same item as slot and FK(itemId,ordinal) to Choice. Append once.|
|Due|spaceId FK Space, stableKey, dueAt, reason, lastSession, lastPosition. PK(spaceId,stableKey). Last pair FK Attempt owned by space. Index spaceId/dueAt.|
|Slice|sliceId PK, spaceId FK Space, sessionId FK Session, dayKey, zone, startedAt, activeMs. Positive bounded non-overlapping per owner. Index spaceId/dayKey.|
|Badge|spaceId FK Space, threshold, awardedDay. PK(spaceId,threshold). Threshold in 10,20.|
|DailyCard|spaceId FK Space, dayKey, rank, itemId FK Item. PK(spaceId,dayKey,rank), ranks 1–10. Unique item per owner/day.|
|Lesson|sessionId PK FK Session, kind, topic, editionId? FK Edition. Authorized mode requires eligible edition. Max 20 Slot rows. No raw URL history.|
|Correction|oldItem PK FK Item, newItem? FK Item, reason, issuedAt. Null replacement means withdrawal. No cycles.|
|Report|reportId PK, spaceId FK Space, itemId FK Item, reasonCode, consentAt?, state, retryAt?. Only consented pending rows eligible. Index state/retryAt.|

Use restrictive deletes on referenced items. Historical attempts retain revision and outcome. Withdrawals suppress display even from saved sessions. Where rights demand removal, retain only permitted tombstone metadata and purge protected bodies through a reviewed migration. Do not activate an edition without a retention policy.

## Transaction and timing contracts
- Generate a queue from eligible active items for the visible filter. Exclude expired, withdrawn and unverified items. Sort due items first by dueAt, then stableKey and itemId. Deduplicate stableKey across series using a reviewed priority list. Skip conflicting duplicates. Persist ordered slots before showing the first question. Never silently change a filter.
- Submit validates owner, slot, eligibility and choice. In one transaction insert attempt and upsert Due for wrong or clear Due for correct. Duplicate submission reads the existing result. No negative marking proposed. “Next question” advances only after commit. Review resolves the latest eligible revision by stableKey.
- Proposed clock counts only visible, focused practice/review including interactive card or lesson questions. Start on deliberate engagement. Use monotonic deltas capped at last meaningful interaction plus a provisional 60 seconds. Ignore repeated no-op taps, passive playback and scrolling loops. Flush on interaction, short checkpoint, pause or background. Never count past a lost process checkpoint. Ignore overlapping writers using a single session lease and idempotent slice keys.
- Split at midnight in the stored study zone. Defer zone changes to next day. A wall-clock jump must never create duration. Sum milliseconds before rounding. At 1,800,000 ms qualify that day once. Derive distinct qualifying days and insert missing badges transactionally. See Q04.
- Stage bounded downloads privately. Verify signed manifest with pinned trust root, compatibility, sequence, sizes, digest, safe paths, schema and rights. Reject duplicates, traversal and decompression excess. Parse outside the UI thread. Commit validated rows and switch Active together. Keep old rows pinned while referenced. Retry failures without changing Active.

## Optional service boundary
Worker mediates all writes. Proposed D1 tables are Role(subject PK, role, disabled), Grant(editionId PK, evidenceRef, uses, expiry, reviewer), Draft(draftId PK, editionId FK Grant, author, digest, status), Review(draftId FK Draft, reviewer, verdict, reviewedDigest, PK draftId+reviewer), Release(series, sequence, draftId FK Draft, objectKey, digest, PK series+sequence), Inbox(reportId PK, itemRef, reasonCode, receivedAt), Audit(eventId PK, actorRef, action, targetRef, time). Restrict evidence and audit access. R2 holds immutable objects by digest. Publish the manifest last. Do not ship service credentials or studio roles in the app. Identity failure leaves local study usable. No progress upload endpoint proposed.

## Screen contracts
Each row uses controls in codex.md. Quoted strings are proposed English resource values. Loading preserves the last valid surface with progress. On first load use labeled progress with Back available. Empty and failure actions below must remain accessible.

|Surface and components|Action and transition|Empty, denied or failed|
|---|---|---|
|Welcome • goal picker, guest button|“Continue as guest” creates or reopens guest. “Sign in” opens optional identity flow.|“Skip for now” returns to guest. Failed creation offers “Retry” without duplicating Space.|
|Today • goal meter, subject chips, next card|“Start practice” builds slots. “Resume practice” opens existing. “Review mistakes” opens Due.|“All subjects” clears filter. “Manage packs” opens library. Database failure offers “Retry”, never a reset.|
|Practice • stem, radio choices, footer|“Check answer” disabled until selected. Lock during commit. Show verdict, explanation, source and date. “Next question” advances. “Finish” closes final result.|“Retry save” keeps draft. “Report issue” opens reason picker. Withdrawn slot shows “Skip unavailable question”.|
|Review • due count, same question controls|“Try again” creates a fresh review slot. “Back to Today” exits.|“No mistakes due” with “Back to Today”. A corrected item shows “Updated answer” before retry.|
|Progress • daily meter, badge list|“Resume study” starts a fresh interval on return to the question. “Share summary” opens preview only when enabled.|“No activity yet” links to “Start practice”. “Cancel” dismisses preview.|
|Packs • version list and size|“Download” stages. “Cancel download” discards staging. “Remove pack” requires confirmation and checks references.|“Retry download” retains active version. “In use” blocks removal and links to saved session.|
|Revision • dated cards|“Show answer” reveals rationale. “Next card” advances. “Share card” previews permitted fields only.|“No verified cards today” offers “Back to Today”. Denied sharing hides action with reason.|
|Lessons • URL, topic picker, provenance banner|“Use topic” selects bank. “Start lesson” requires authorized evidence. “Open video” pauses timer before leaving.|“Topic practice” banner for arbitrary links. Invalid URL shows inline error. No eligible items offers “Change topic”.|
|Reports • reason, disclosure preview|“Send report” queues once. “Cancel report” removes unsent work.|“Pending” survives offline. “Retry send” reuses reportId. Acknowledged state reads “Sent”.|
|Settings • account, reminders, summaries|“Enable reminders” opens time and permission flow. “Turn off” cancels jobs. “Sign out” restores guest.|Permission denial leaves switch off. “Open settings” only on request.|
|Studio • edition, evidence, review diff|“Submit for review” freezes digest. “Approve edition” records rights scope. “Publish” requires separate reviewed digest.|“Request changes” reopens draft and invalidates review. “Access denied” reveals no content.|

On compact screens use a scrollable column with inset-aware footer. Wider screens may show list and detail while keeping one selected item and one focus order. Back from a question saves the cursor. A write failure leaves controls for retry or explicit draft discard.