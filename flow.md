# End-to-end contracts

These proposed sequences use the tables and exact controls in architecture.md. Each transition must also work after rotation, Back and process restart. Run Checklist.md with synthetic actors.

## Guest and optional identity | M01, M10
```mermaid
flowchart TD
  Launch --> Local{Known space?}
  Local -->|yes| Today
  Local -->|no| Welcome
  Welcome -->|Continue as guest| Guest --> Today
  Welcome -->|Sign in| Provider
  Provider -->|cancel or fail| Guest
  Provider -->|validated callback| SeparateSpace --> Today
  SeparateSpace -->|Sign out| Guest
```
No token is needed for guest study. Restore only a locally authorized space. On a shared device require re-entry before exposing locked account history. Provider adapter binds a single-use state and verifier to the request, checks redirect, issuer, audience and expiry, and rejects replay. Persist tokens only through protected storage. A cancelled flow keeps prior guest answers. Sign-out clears credentials, stops account jobs and hides its local space. Do not transfer drafts between owners.

## Today to feedback and review | M02–M05
```mermaid
sequenceDiagram
  actor Learner
  participant UI as Today and Practice
  participant Store as Room
  Learner->>UI: Start practice
  UI->>Store: Resolve active items and save ordered slots
  Store-->>UI: First slot or empty reason
  Learner->>UI: Select and Check answer
  UI->>Store: Commit attempt and due change together
  alt Write failed
    Store-->>UI: Keep draft and Retry save
  else Saved
    Store-->>UI: Verdict and explanation
    Learner->>UI: Finish then Review mistakes
    UI->>Store: Query due for current owner
    Store-->>UI: New review slots or No mistakes due
  end
```
No HTTP call on this path. A wrong answer creates one Due. A correct retry clears it. A crash after commit restores feedback without adding another attempt. If a pack changes mid-session, pin the old item except when suppressed. Cancel or background closes the active interval. Resume never credits the gap.

## Editorial controls and distribution | M06–M08
```mermaid
flowchart LR
  Staff --> Gate{Valid token and role?}
  Gate -->|no| Denied
  Gate -->|yes| Rights --> Draft --> IndependentReview
  IndependentReview -->|reject| Draft
  IndependentReview -->|approve digest| Publish --> Manifest
  Manifest --> Stage --> Verify{All checks valid?}
  Verify -->|yes| Switch
  Verify -->|no| KeepOld
```
1. Proposed studio requires staff authentication with additional factor. Worker validates token signature, issuer, audience, expiry, active role and operation on every request. Reject unauthenticated access with 401 and insufficient permission with 403. Protect browser mutations against cross-site requests. A hidden route is never authorization.
2. Rights reviewer records edition evidence, allowed transformations, distribution, sharing, territory and expiry. Editor imports only permitted material. Validate subject, explanation, source date, unique choices and a single correct answer. Preview learner rendering. A second reviewer checks evidence and answer against the frozen digest. Authors cannot approve themselves.
3. Publisher rechecks permissions, rights and digest, writes immutable payload, confirms readability, then publishes signed metadata. Record an audit event per action. On interruption keep the prior manifest. Retry with the same operation key. Expired grants block new distribution.
4. Learner explicitly downloads a public eligible pack without personal tokens. Private distribution requires a separately scoped entitlement. Resume partial bytes only for the same digest. Revalidate complete bytes before switching. Low disk, bad signature or incompatible format leaves the old pack usable. No background download by default.

## Daily revision | M07A
Approve once per edition and allowed use. Recheck validity automatically on each run. New edition, revoked grant or expanded use needs new evidence. Match only checked bank items using edition, reviewed locator and exact normalized stem plus choices. Normalize spacing, preserve signs, numbers and negation. Skip zero, multiple, contradictory or stale hits. Deduplicate stable keys, order by source date descending then stableKey, freeze at most 10 per owner/day. Removal may shorten a set. Do not refill past the daily cap. Display source and date. “Share card” requires sharing permission and a preview built from approved public text, source and date only. Exclude IDs, deep links, tracking data and account details.

## Lessons | M09, M09A
Validate an HTTPS video host and recognized video path locally. Reject credentials, deceptive suffixes and malformed IDs. Never fetch arbitrary URLs. A pasted public YouTube link starts with topic selection and the banner “Topic practice — based on your selected topic, not the video”. Match only eligible bank items. An authorized adapter must establish video binding, caption permission, language, edition and permitted derivative use before lesson-specific questions enter editorial review. Do not scrape, infer a transcript or silently switch modes. Offer “Use topic” on denial. Freeze at most 20 distinct verified questions. Empty sets offer “Change topic”. “Open video” stops timing even on return until engagement resumes.

## Correction, reminder and summary | M08, M11
```mermaid
flowchart TD
  Preview -->|Send report| Pending --> Receipt --> Triage
  Pending -->|Cancel report before dispatch| Cancelled
  Triage -->|confirmed| NewRevision --> Notice --> Retry
  OptIn --> Permission --> Schedule --> Recheck --> LocalNotice
  OptOut --> CancelJobs
```
Send a reason code, random idempotency key and item reference only. Queue offline after consent. Retry transient failures with bounded backoff. An uncertain receipt requires lookup before retry. A rejected report shows the reason safely. An editor reproduces the issue, links replacement or withdrawal and repeats independent review. On the next verified update flag affected history and offer a retry. Never silently rescore.

Reminders default off. Ask platform permission when required after the learner picks a local time. Recheck preference, quiet hours, day, completion and duplicate delivery before showing one gentle local reminder. Suppress missed notifications. On time-zone change reschedule. Tapping opens Today without exposing answer text. Summary opt-in is separate. Preview day, minutes and badge text only. Explicit “Share” invokes the system chooser. Cancelling sends nothing.