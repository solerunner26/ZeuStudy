# ZeuStudy | Decision ledger

Read constraint.md before acting. U means a supplied product direction. ADR entries below are proposals unless a later entry records a decision with evidence. M identifies a milestone in roadmap.md, Q a gate in Checklist.md, R a risk in bugs.md and D a change in DIFFS.md. Use Mxx.nn for an atomic ticket, preserving letter suffixes.

## Product commitments
- U01 • Separate rebuild, Android 12+, offline-first, guest by default. Account access is optional. Protect earlier work.
- U02 • Government exams broadly. Cover General Awareness, Maths, Reasoning and English. Verified banks, explanations and a correction route matter more than volume.
- U03 • Count 30 meaningful active minutes daily. Idle and external video time earn nothing. Recognize 10 and 20 days. Gentle reminders and summaries require opt-in. No leaderboards, social features or profile sharing.
- U04 • Protect administrative actions. For daily revision, approve rights once per source edition, automatically match trusted questions, omit ambiguous matches, show source and date, cap at 10 and exclude IDs from shares.
- U05 • Lesson sets cap at 20. Use authorized captions only. Arbitrary public YouTube links permit clearly labeled topic practice without claims about video contents.

## Choices to validate
### ADR01 • Client and storage | U01 | M00–M02
Prefer Kotlin, Compose and Room for a single Android target, observable local queries and transactional writes. A web shell complicates process restoration and offline file handling. Raw files make joining corrections to attempts expensive. Cost is Android-specific skills and migration testing. Revisit if a second platform is funded or a representative low-memory device fails Q02.

### ADR02 • Selection and visual identity | U02 | M01
Pilot SSC CGL as a selectable filter with a general path. Hardcoding the exam into question identity would duplicate shared topics. Start with system light/dark surfaces, restrained accent and readable type. Compare two large-text prototypes with learners before freezing colors or exam ordering. Neither theme nor pilot priority is settled.

### ADR03 • Fair progress | U03 | M05
Propose qualifying days accumulated across gaps, with each badge awarded once locally. Consecutive streaks impose a penalty for missed days. A foreground stopwatch rewards inactivity. Prefer bounded interaction intervals per architecture.md. This may undercount long reading. Compare assisted reading and rapid taps using Q04 before choosing the timeout, qualifying-day rule and time-zone policy.

### ADR04 • Publication | U02, U04 | M06–M08
Prefer immutable signed packs and an atomic active pointer. Live question queries fail without data service. In-place updates can change an answer mid-session. Keeping prior revisions consumes space. Measure peak storage and rehearse rollback.md before release. A Worker with D1 metadata and R2 objects is optional. Static signed hosting suffices until editorial roles and correction queues need a service.

### ADR05 • Identity | U01, U04 | M10
Keep guest history device-local. Offer explicit sign-in without automatic merge. Mandatory login loses first-run access. Silent merge risks attaching a shared device's history to the wrong person. Separate local spaces cost duplicate preferences. Require a separate conflict and deletion design before adding backup.

### ADR06 • Evidence over coverage | U04, U05 | M07A, M09A
Use exact reviewed mappings and permission-scoped source material. Fuzzy matches improve recall but can reverse a negation or confuse editions. Unrestricted transcript extraction lacks evidence of authorization. Accept shorter sets. Measure excluded reasons on synthetic samples and require content review before relaxing matching.

## Change protocol
Append a superseding ADR with date, decision owner, alternatives, affected U/M/Q, evidence link, compatibility, rollback and residual uncertainty. Preserve previous wording and mark superseded only after a recorded decision. A proposal cannot change U by implication. Link the D record, update architecture.md and flow.md together and retest affected examples. Unknown evidence stays explicitly unknown.