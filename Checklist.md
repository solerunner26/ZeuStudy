# Verification gates

All runtime gates start NOT RUN. Record PASS only with observed expected results, FAIL with actual mismatch and reproduction, BLOCKED with missing prerequisite or NOT RUN with reason. Mark each observation as local fixture, emulator, physical device, isolated staging or authorized live. A mocked receipt cannot prove delivery.

## Q01 | Build and scope after scaffold
From a verified standalone Git root in PowerShell, inspect before and after. Run only tasks present in the approved wrapper. Offline cold-cache failures are blockers. Do not fetch silently.

```powershell
git rev-parse --show-toplevel
git status --short --untracked-files=all
git diff --check
git diff --cached --check
git diff --name-status
git diff --cached --name-status
.\gradlew.bat --offline :app:tasks --all
.\gradlew.bat --offline :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
adb devices
.\gradlew.bat --offline :app:connectedDebugAndroidTest
```

Use an isolated test device only. Redact device serials. Verify nonzero test counts and skipped suites in reports. Inspect new files separately, merged manifest, dependency changes and generated schemas. Build success alone proves no UI behavior.

## Acceptance matrix
|Gate|Fixture and action|Observable pass condition|
|---|---|---|
|Q02|Fresh Android 12 and newer test device, radios off, fake transport counts requests. Launch, skip sign-in, filter each subject, restart and try empty bank.|Guest retained, zero transport calls, checked starter available or honest empty action. Repeat with storage read failure and no reset.|
|Q03|Choose wrong, tap submit twice, kill after commit, reopen, retry correct. Inject a failed write and a missing slot.|One original attempt, one due then zero after retry. No partial state. Cursor and draft restored or safe unavailable state.|
|Q04|Fake monotonic clock at 1,799,999 then 1,800,000 ms. Pause, idle beyond limit, open video, overlap writers, cross midnight, change wall time and reboot.|Only threshold qualifies. No credit for gaps, overlap or replay. Split dates correctly. Check 9/10/11 and 19/20/21 days plus skipped day.|
|Q05|TalkBack, switch and keyboard, dark/light, 200% text, compact landscape, RTL sample, long formula, dialog dismissal.|No clipping or lost sign. Check 48 dp targets and contrast per codex.md. One announcement per verdict, logical focus and reachable recovery.|
|Q06|Valid, forged, oversized, wrong digest, duplicate key, traversal, unknown format, low storage, interrupted switch and older sequence.|Only valid payload activates. Old revision remains usable and pinned. Remove in-use denied. Check integrity and row counts after restart.|
|Q07|Missing, expired, replayed and wrong-audience tokens, learner mutation, disabled staff, self-review, changed digest, switch accounts.|No unauthorized reads or writes, no exposed secrets. Guest remains separate. Allowed fixture user succeeds within role.|
|Q08|0, 1, 10 and 11 matches, duplicate locator, changed minus sign, expired edition, second run same day and share denied.|Skip ambiguity, cap 10, stable ordering, visible source/date. Inspect chooser payload for IDs, metadata and unlicensed text.|
|Q09|Queue offline, cancel, retry lost receipt, reject reason, replace then withdraw.|One accepted report per key, no private history, corrected notice visible, old attempt preserved and withdrawn text hidden.|
|Q10|Malformed URL, lookalike host, arbitrary public link, wrong caption binding, revoked permission and 21 verified questions.|No scraping, explicit topic banner and choice, authorized set at most 20, external time excluded.|
|Q11|Fresh install, deny permission, opt in, quiet hours, zone change, complete goal, opt out and cancel summary.|No unsolicited delivery, at most one eligible reminder daily, no queued work after opt-out and no profile in preview.|
|Q12|Upgrade synthetic prior schema with open session, interrupt pack switch, rehearse rollback.md, inspect logs and release artifact.|No orphan rows, lost attempts, real endpoints, debug grants, keys or learner data. Document space and recovery time.|

## Evidence contract
For each applicable gate record D ticket, command or manual steps, environment, input fixture digest, expected and actual, exit code when applicable, counts, redacted evidence path and unresolved R. Compare first-run and warm-start offline traces. Gradle offline mode alone says nothing about app traffic. Repeat impacted gates after any fix. Release stays on hold for failed critical paths, unknown rights or missing evidence.