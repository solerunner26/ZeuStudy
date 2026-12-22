# Delivery order | one row per prompt

All rows are proposed and unstarted. M00–M12 are milestones, with M07A and M09A independently gated. “After” requires evidence for the preceding row, never a calendar assumption. Path hints use architecture.md package names. Expand to exact files, matching tests and named evidence documents before editing under constraint.md. Separate any required dependency, migration or protected exception. Do not batch adjacent rows.

|Ticket|After|Single outcome and touch hints|Acceptance|
|---|---|---|---|
|M00.01|planning request|Toolchain compatibility proposal • dependency.md|Record verified sources, pins proposed, compatibility and rejected alternatives, Q01.|
|M00.02|M00.01|Minimal Android shell • settings, wrapper, catalog, app build, manifest, shell, discovery pointer|Launch blank local surface on Android 12 with no network permission, Q01.|
|M01.01|M00.02|Reusable question layout prototype • design, strings|All control states and large text pass Q05 using invented choices.|
|M01.02|M01.01|Guest welcome • welcome, shell, fake Identity|Skip account, choose general path or pilot, Back never traps user, Q02.|
|M02.01|M00.02|Local space persistence • data/local Space and Preference|Reopen guest without duplicate or account leakage, Q02.|
|M02.02|M02.01|Starter bank reader • local Edition, Pack, Active, Item, Choice|Synthetic valid set opens offline, invalid answer key rejected, Q06.|
|M02.03|M02.02 + M01.02|Today selection • today, domain selection|Four subjects, visible filter, deterministic empty action, Q02.|
|M03.01|M02.03|Resumable session • Session, Slot, practice|Draft and cursor survive process restart, Q03.|
|M03.02|M03.01|Submit once • scoring, Attempt, Due, practice feedback|Atomic verdict and due update, double tap and failure cases Q03.|
|M03.03|M03.02|Finish session • practice footer, session state|Final answer survives return to Today without reopening completed work, Q03.|
|M04.01|M03.03|Mistake retry • review, Due query|Wrong remains due, correct clears once and preserves history, Q03.|
|M05.01|M04.01|Meaningful time • clock, Slice, progress meter|Pause, midnight and threshold examples Q04.|
|M05.02|M05.01|Day badges • Badge, progress|10 and 20 distinct days award once under agreed gap rule, Q04.|
|M06.01|M02.02|Pack verification • data/pack, synthetic signed fixture|Reject every malformed sample without writes, Q06.|
|M06.02|M06.01 + M03.03|Install or cancel • packs, staging, Active|Interrupt before switch, retry and prove pinned session, Q06.|
|M06.03|M06.02|Remove unused pack • packs, reference query|Cancel leaves data, referenced revision cannot be removed, Q06.|
|M07.01|M06.01|Studio access boundary • studio gate, fake role service|Direct mutation denied for learner and expired staff, Q07.|
|M07.02|M07.01|Edition rights record • studio Grant form|Scope, expiry and evidence required, Q07.|
|M07.03|M07.02|Question review • Draft and Review views|Self-review blocked, changed digest invalidates verdict, Q07.|
|M07.04|M07.03 + M06.02|Release simulation • fake publication adapter|Object precedes manifest, interrupted publish retains prior set, Q06/Q07.|
|M07A.01|M07.04|Edition matcher • reviewed locator index|One approval per edition, exact unique matches only, Q08.|
|M07A.02|M07A.01|Daily cards • DailyCard, revision|Stable set of 0–10 with source/date, expiry suppression, Q08.|
|M07A.03|M07A.02|Card preview • revision share formatter|Only licensed text, no identifiers, cancellation sends nothing, Q08.|
|M08.01|M07.04 + M04.01|Report queue • Report, reports, fake sink|Consent, offline cancellation and idempotent receipt, Q09.|
|M08.02|M08.01|Correction notice • Correction, review, studio triage|Replacement and withdrawal preserve prior verdict, Q09.|
|M09.01|M05.01|Video handoff • lessons, URL validator|Reject deceptive host, pause before leaving, Q10.|
|M09A.01|M09.01 + M07.03|Topic practice • lessons, Lesson, selection|Public link uses explicit topic, no transcript request or video claim, Q10.|
|M09A.02|M09A.01|Authorized lesson set • caption grant adapter, lessons|Binding and rights checked, at most 20 verified slots, Q10.|
|M10.01|M02.03|Optional account entry • settings, fake Identity|Bad callback or cancellation preserves guest, Q07.|
|M10.02|M10.01 + M08.01|Sign-out isolation • Space, jobs, settings|No cross-owner drafts or queued reports, Q07/Q09.|
|M11.01|M05.02 + M10.02|Gentle reminders • settings, scheduler|Off by default, denial and reschedule cases Q11.|
|M11.02|M05.02|Summary preview • progress, settings|Separate consent and safe chooser text, Q11.|
|M12.01|M07A.03 + M08.02 + M09A.02 + M11.01 + M11.02 + M06.03|Integrated rehearsal • test plan and evidence|Repeat Q01–Q12 with synthetic data and document unresolved blockers.|
|M12.02|M12.01|Readiness decision • DIFFS.md, handover.md|Record go or hold with rights, recovery and review evidence. No deployment implied.|

A full learner rehearsal starts in airplane mode, selects Maths, makes one mistake, restarts, retries, reaches the daily goal and cancels sharing. A separate editor rehearsal withdraws that question and checks the next sync. Live adapters, public distribution and production migrations require later explicit tickets and approvals. The master sequence does not authorize them.