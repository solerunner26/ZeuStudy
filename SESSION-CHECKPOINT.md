# Session checkpoint — updated 2026-12-22

## 2026-12-22 evening: in-app updates + GitHub
- App 1.2.0 (versionCode 4) adds in-app updates (Updater.kt, PackageInstaller). Installed on the owner's Pixel over USB (signed out; needs New invite code). Signing = this laptop's debug keystore; backup at C:\Users\jaldi\ZeuStudy-Keys\debug.keystore (NOT in git). Every future APK must use it.
- Server: /v1/app, /v1/app/apk, sync carries `app`. Release with `node tools/release-app.mjs <apk> --notes ".." [--target staging]` (stores app/apk/<code> + app/latest.json in KV PACKS_KV on live). Tested on staging (smoke passes). NOT yet deployed live and no live release uploaded (deploy needs owner OK).
- GitHub: https://github.com/solerunner26/ZeuStudy (PUBLIC) main = f37f598; release v1.2.0 has the APK. .gitignore keeps out secrets, keystores, APKs, staging state, studio/library, wk02, Colab job text, content/plan, PDFs (except own monuments sample).

## 2026-12-22 later: student details + app 1.1.0
- Migration 0007 (first_name, last_name, phone, email, city, dob, batch, photo base64, photo_v) LIVE; server version 293715ef. Portal: details fields + photo upload (shrunk to 320px JPEG). /v1/photo serves the photo to the signed-in student; profile JSON carries details + photo version, never the private note. Smoke test covers it (all pass).
- App 1.1.0 (versionCode 3): teal one-colour design, line icons, profile card, no personal names ("Admin"), red NEW badges, sync summary, bell + theme toggle on Today, milestones behind a button + trophy shelf, privacy link at bottom of Me. 42 unit tests pass. Installed on the owner's Pixel over USB; it opens on the sign-in screen (the owner had uninstalled the old app), no crash. Owner needs a New invite code from the portal to sign in.

## 2026-12-22: owner-managed students (LIVE, server version 60683a8d)
- Migration 0006 (learner.code_enc, learner.note) applied on live. Owner creates a student with name + 1-4 exams + main exam + start language + private note; the unused invite code is kept sealed (AES-GCM, key = HKDF of PACK_SIGNING_KEY.d, bound to learner id, `src/codes.js`) and shown on the student page until first sign-in, then cleared. Edit profile: POST /admin/api/learners/<id>/profile. Delete removes sessions and all study records (checked on staging: no orphans).
- /v1/profile now accepts only lang, focus, consent; exams/name from the phone are ignored. Smoke test (`test/smoke.mjs`, run with ZEU_APP_CONFIG=../app/config/staging.properties against 8789) covers all of it and passes.
- App 1.0.1 (versionCode 2) built by a subagent: no exam chooser, read-only exams, "teacher is setting up your profile" screen, server wins on name/exams. `deliverables/ZeuStudy-live.apk` (previous kept as ZeuStudy-live-previous.apk). NOT installed or tested on a phone yet.
- Existing live learners keep their exams; Karan (not signed in) has no exams and no saved code: owner must Edit profile and press New invite code.
- "Test on your phone" button deployed (fab3b0ba). Colab rerun of the Analogy pack still in progress.

## 2026-12-22: live test result, and Colab
- Live job `g-38aa7617…` (Analogy) finished as "ready" at 14:36 IST on 12-21, all written by gemini-flash-lite-latest (bigger models were busy). Only 3 of 7 days saved; Day 1: 32 problems (missing quotes), Day 2: 13 (quotes not in PDF, Hindi missing), Day 4: 1 (duplicate option), Days 3/5/6/7: no usable JSON. Not loaded, not pushed. Fix ideas: put stronger models first and wait instead of falling to lite; make "missing" days retry.
- Colab real run 2026-12-22 (owner's Chrome, L4, Qwen3-14B-AWQ, Drive folder zeustudy-colab/Qwen3-14B-AWQ): plan 36 s; Day 1 try 1 = 11 problems, try 2 = 11, try 3 crashed (prompt over 32k: tokenize=True returned a dict, and repair turns piled up). Fixed colab_generate.py: counts tokens from text, sends only the latest answer back, survives a failed try, saves the best day at once. Re-uploaded and cell 6 restarted ~11:05 IST.
- NEW (not deployed): Create page "Test on your phone" (maker.js testBox/testPush/testRemove). Sends the days written so far as a separate pack "TEST · <name>" (id ptest0-…) even with quote problems; days failing the server gate (units/check) are left out and not saved; "Remove the test pack" withdraws them. Unit ids kept in localStorage zeu-test-units. Tested on staging 8789: send, re-send, remove all work. Live learners now: 2 owner test accounts signed in + Karan (not signed in). Needs the owner's OK to deploy.
- Owner wants to try Colab (Google Pro, 24 GB GPU). Built `tools/colab/`: `ZeuStudy-Colab.ipynb` (upload 3 files, vLLM + Qwen3-14B-AWQ, saves to Drive, downloads pack.zip), `colab_generate.py` (same prompt, order, checks and 2 repairs as the server; tested with --fake), `check.mjs` (esbuild bundle of the portal's checkDay; rebuild with `cloud/node_modules/.bin/esbuild tools/colab/check-entry.mjs --bundle --platform=node --format=esm --outfile=tools/colab/check.mjs`), `make-input.mjs` (PDF -> job.json via pdf.js + server prompt), `analogy-job.json` ready. NOT run on a real GPU yet: the owner runs it in Colab and brings back pack.zip; then compare with Gemini.

## PAUSED 2026-12-21 ~14:35 IST: owner went out. On "resume", continue from here
**Where things stand**
- The Gemini key is set on live. "Test AI services" works. `gemini-flash-latest` was answering 503 (high demand), so providers.js now tries several Gemini models in turn (`GEMINI_MODEL` in `[vars]` of `wrangler.live.toml`: flash-latest, 3.5-flash, 2.5-flash, flash-lite-latest) and leaves room for thinking tokens. Deployed: version `4056f86d`. Tests: 27 pass.
- REAL TEST RUNNING on live: job `g-38aa7617-7f47-4adf-99b8-0fdd92600368`, Reasoning > Analogy, from `Desktop\SSC-CGL\Reasoning\1766567315_03-Analogy-Test.pdf` (10 pages, rights "I have permission"). The plan was written by gemini-flash-lite-latest. Day 1 ended with 32 problems after 3 tries, all from flash-lite (the bigger models were busy). Day 2 was running at pause. Expect weak results from the lite model: on resume read the problems, then consider putting the stronger models first or waiting for them, and possibly Stop this job. NOT pushed. To check it: open live Create; the job id is in that browser's localStorage `zeu-maker.genJob`, or GET `/admin/api/gen/jobs/<id>`. When it is ready: "Use these days" -> Check, then report quality to the owner (which model wrote each day, problems, Hindi quality). Do not push without the owner.
- The owner is signed in to the live portal in the built-in browser pane (tab on zeustudy.specifly.in), valid about 12 h from 14:00 IST.

**Next steps (owner asked to solve the problems)**
1. Finish the live test above and report.
2. The Hindi PDFs use the Walkman Chanakya font (plus BHARTIYA-HINDI headings), NOT Kruti Dev. Their text extracts as gibberish. The online converter found was wrong; do not hand-write a mapping. Plan: let Gemini read the PDF itself (inline application/pdf, in 5-page chunks) and transcribe it to Unicode, as a new first stage "read". The laptop splits the PDF into chunks; the server keeps them in KV until read. Spot-check pages against rendered images (PyMuPDF `fitz` can render pages; poppler is not installed).
3. English PDFs: keep only spans in Latin fonts (UtopiaStd, TimesNewRoman, Calibri…) and drop the Chanakya/BHARTIYA Hindi glosses. PyMuPDF `get_text('dict')` gives each span's font.
4. Phase 4: a laptop script (Python, PyMuPDF) reads `content/plan/ssc-cgl-plan.json` and the folder, extracts text, logs in with the PIN the owner types in the terminal (never stored), and creates "planned" jobs in plan order. Server: status `planned` plus a week number (new migration), and the daily cron starts the next planned job while fewer than N packs wait for review. The Create page needs a list of ready jobs.
5. Add the 2 missing app topics when their packs exist: Reasoning "Mathematical operations" (new chapter), and the SSC CGL tag on "Puzzles and seating".
6. Owner's idea, for topics without PDFs: a "notes first" step (Gemini writes notes from the syllabus, the owner skims them, then the normal pipeline uses them). Proposed, not built.
- Still unanswered: pace (1 pack a week = 33 weeks, or 2-3 a week).

Read this first when continuing. It records where work stopped and what is next.

## How to resume tomorrow
In a terminal:
```
cd C:\Users\jaldi\ZeuStudy-Rebuild
claude --continue
```
`--continue` reopens the most recent conversation started in this folder. If that ever opens the wrong one, use `claude --resume` and pick "ZeuStudy" from the list.
If neither works, start `claude` in this folder and type: **Read SESSION-CHECKPOINT.md and continue from it.**

## Using the app (no password added)
- ZeuStudy Dev on the phone is **already signed in**. Sign-ins last 60 days, so no password or key is needed. Just open the app.
- Away from the laptop, everything already on the phone works offline. Sync, new downloads and signing in again need the laptop (the dev server plus the phone link).
- **Do not sign out.** Signing back in needs a fresh invite code from the owner dashboard. If that happens, ask Claude to issue one. No password feature was added.

## Live portal (since 2026-12-20)
- Address: `https://zeustudy.jaldip-sac.workers.dev/admin/` on the owner's Cloudflare account. Deploy: `npm run deploy:live` in `cloud/` (config `cloud/wrangler.live.toml`; `wrangler.toml` is local only). Database D1 `zeustudy`, published files in KV `zeustudy-packs` (R2 is not switched on; `cloud/src/storage.js` adapts).
- PIN: `node cloud/scripts/set-owner-pin.mjs --live` (8 to 12 digits). Only the owner runs it. The owner set the live PIN on 2026-12-21.
- The 2 accounts, their progress and the 130 live lessons were copied with the owner's OK. Held lessons and the demo packs were not copied. The server on 8788 is now only for local tests: do not treat its student data as current.
- The owner's phone runs a build for the live server (`-PzeuConfig=live`, `app/config/live.properties`), same app id and same signing key, still signed in. The other student needs `deliverables/ZeuStudy-live.apk`.
- **Content > Create**: subject, topic, optional concepts (from the master concept list through `studio/make_syllabus.py`) -> prompt -> PDF and day files -> checks -> Push to app. Code: `cloud/public/admin/maker.js` (page) and `weekpack.js` (prompt and checks). The PDF is read in the browser (bundled pdf.js 6.5.438) and never uploaded. Tests: `node --test cloud/test/weekpack.test.mjs`.
- 111 of 487 concepts have no topic in the app yet: Computer Awareness (47), SSC statistics and finance (41), spatial reasoning (9), reasoning judgment (10), written English (4).
- `https://zeustudy.specifly.in/admin/` works since 2026-12-21 (India time). specifly.in uses the Cloudflare nameservers (elias, magdalena); it is still registered and renewed at GoDaddy, auto-renew off, expires 2027-03-23. `khetihisab.specifly.in` is a WORKING site (A 118.139.177.181): keep its record. The bare domain used to forward from GoDaddy to an old Cloud Run address that answers 503. Phones keep using the workers.dev address.
- Not tried yet: a push on the live portal (needs the owner's PIN), and a day made by a real outside AI tool.

## Automatic generation, Phase 1 of 5 (2026-12-21) — built and tested locally, NOT deployed
Owner chose Cloudflare (not n8n). Plan: 1 AI chain + jobs, 2 Workflow + "Generate automatically" button, 3 review screen + "pack ready" message, 4 weekly schedule from a topic queue, 5 go live (owner's OK).
- `cloud/src/gen/providers.js`: Gemini -> Workers AI -> Groq -> OpenRouter, each only if its secret is set; used-up limit, wrong key, outage, cut-off or empty answer moves to the next. Keys only from Worker secrets.
- `cloud/src/gen/pipeline.js`: stages plan, day1-7, final. PDF text goes in the prompt (page markers). Each day is checked with the Create page's checks plus the server gate; up to 2 repair requests per day. Earlier days' questions are listed so they are not repeated.
- `cloud/src/gen/jobs.js` + migration `0005_gen_jobs.sql` (table `gen_job`): owner routes `/admin/api/gen/providers`, `gen/jobs` (GET list, POST create), `gen/jobs/<id>` , `/step` (runs one stage; lease stops double runs; no answer from any service = stays queued with the reason), `/cancel`. Writes no units and publishes nothing.
- Tests: `cloud/test/gen.test.mjs` (fake AI services, in-memory SQLite from the real migrations). `npm test` now runs `test/*.test.mjs` (the old `node --test test/` failed on Windows): 21 pass. Bundle checked with `wrangler deploy --dry-run`.
- Not done: migration not applied anywhere (local or live); no real AI service called yet; no [ai] binding yet; default model names (gemini-2.5-flash, llama-3.3-70b) to be confirmed with real keys in Phase 2.
- Owner decided 2026-12-21: PDF text MAY go to Gemini and Workers AI. Still open: where the "pack ready" message goes.

## Automatic generation, Phase 2 (2026-12-21): built and tested locally, NOT deployed
- Background run: Cloudflare Workflow `zeustudy-gen` (`GEN_WORKFLOW`, class `GenWorkflow` in `src/gen/workflow.js`, loop in `src/gen/drive.js`), one job at a time. A stage is one durable step. If no service answers, it sleeps 10 min ×2, then 1 h, then 6 h; it gives up after 60 rounds and the job stays queued, so Start runs it again.
- `wrangler.toml` (local) has the workflow. `wrangler.live.toml` has the workflow plus `[ai] binding = "AI"`. Gemini default model is `gemini-flash-latest` (alias). Workers AI refuses prompts too long for its 24k window before calling it. New routes: `POST gen/test` (Test AI services), `POST gen/jobs/<id>/start`. Creating a job starts it.
- Create page: "Or let ZeuStudy write the days" (in step 2) has Write the days automatically, Test AI services, a progress row (Plan, Day 1–7, Final check), Stop, and Use these days, which loads the days and runs the normal Check. Pushing is still the owner's tick plus Push.
- Tests: `npm test` 27 pass. `node tools/gen-demo/e2e.mjs [--keep]` runs the isolated server on 8789 with a FAKE Gemini on 8790 and the real local Workflow: passed (7 days, day 4 repaired, nothing saved as lessons). The page was also tried by hand in the browser pane on 8789: written, used, "All seven days passed". Not pushed.
- Owner's key steps: `cloud/AI-SETUP.md`. Nothing sent to any real AI service yet.
- LIVE since 2026-12-21 14:04 IST (owner's OK): migration 0005 applied on live D1; deployed version `34ad8142`; Workflow `zeustudy-gen` exists; AI binding on. Checked: /health ok on both addresses, gen routes need sign-in (401), the new Create section is served, phones' API unchanged (401 without token).
- Not yet: `GEMINI_API_KEY` is NOT set on live (only ADMIN_PASSWORD_HASH and PACK_SIGNING_KEY). Until the owner sets it, only Workers AI is available. Then Test AI services and a first real pack, which stays unpushed until the owner pushes it. Phases 3 (pack-ready message) and 4 (weekly topic queue) are not built.

## SSC CGL plan from the owner's folder (2026-12-21): DRAFT
- Owner's folder: `C:\Users\jaldi\OneDrive\Desktop\SSC-CGL` (guide plus 43 Drishti IAS PDFs in English, General Awareness, Quant and Reasoning). Draft plan of 33 weekly packs: `content/plan/ssc-cgl-plan.md` and `.json`.
- Rights settled 2026-12-21: the author allowed use for this project (about 10 students); packs are marked `licensed`. Open: Kruti Dev Hindi conversion, 2 missing app topics, pace. Next: Phase 4 laptop script (folder -> text -> topic queue on live) after the owner approves the plan.

## Owner dashboard
- Sign in at `http://127.0.0.1:8788/admin/` with a PIN. To set or change it: `node cloud/scripts/set-owner-pin.mjs` (restarts the local server and tests the PIN itself).
- Do not use `npm run setup -- --force` for this: it replaces the lesson signing key and the phone would refuse new content.

## State right now
- **One app only:** ZeuStudy Dev (`org.zeustudy.app.dev`). The separate "Lesson Test" app and the `lessontest` build type were removed.
- **Installed on the phone (2026-12-19 01:30):** the build containing every fix below. **Not yet verified on screen.** The owner is testing it.
- **Dev server** (`cloud/`, port 8788) was restarted on 2026-12-20 and runs detached. Nothing restarts it automatically while the Hermes job is paused.
- **Phone link:** wireless adb dropped after the laptop restarted. To reconnect: on the phone, Settings → Developer options → Wireless debugging → note the IP:port, then run `adb connect <IP:port>` and `adb reverse tcp:8788 tcp:8788`.
- **Hermes:** the job "ZeuStudy content agents" (`250d4a5538b6`) is **paused** because Ollama was freezing the laptop. It used to keep the dev server and Ollama alive. Resume with `hermes cron resume 250d4a5538b6`. The job "ZeuStudy daily content review" (20:50 IST) is still active and loads Ollama.
- **Backup** of the source from before all of this work: `C:\Users\jaldi\ZeuStudy-Rebuild-backup-20261218-2133.zip`, kept next to the project on purpose.

## Weekly pack demo (added 2026-12-20)
**Owner's decision (2026-12-20): both demo packs are test content only. Never publish them.** They are marked `test_only`, so `push --to dev` refuses them.
Week 1 was uploaded to the dev server as `held` (7 lessons, not visible to students) before this decision. Do not approve it; remove it in the clean-up.
**Clean-up:** wait until the owner says to clean the contents. Then back up, list exactly what will go, confirm, clear the old content, and add only what the owner provides. Keep sign-ins and accounts.
The new app build was installed on the phone on 2026-12-20 and opens signed in. The new screens are still unseen there.

One concept PDF → one batch job → one checked seven-day pack → saved here → pushed. Built into the existing app, server and studio; no second app.

- **Commands** (`studio/weekpack.py`): `ingest`, `export` (GPU batch folder, uploads nothing), `import`, `build` (checks, then saves), `push --to staging|dev`, `status`.
- **Packs saved**: `studio/weekpacks/wk01-monuments` (7 days, 33–34 min planned) and `wk02-percentages` (7 days, 32–33 min planned). Open `review.html` in each to read the pack, see each fact's PDF page, and try the map.
- **App**: lessons can carry `activity` (place things on a map or scale, all data from the pack) and `day`. New: `domain/Place.kt`, `ui/PlaceBoard.kt`, weekly card on Today, "Put it in place" lesson stage, pack tile. Older app versions ignore both fields.
- **Server**: `checkUnit` in `cloud/src/content.js` also checks `activity` and `day`. The dev server on 8788 may have picked this up by itself.
- **Demo**: `node tools/weekpack-demo/classroom.mjs` runs an isolated server on 8789 (own keys and database) with 10 **simulated** students: held → approve → publish → download → offline study → sync → next pack.
- **Passed**: 14 pack tests (`python studio/test_weekpack.py`), 16 app unit tests, the classroom demo, the existing smoke test on 8789, debug build.
- **Not verified**: the new app screens have never been seen on a phone or emulator. The emulator hung or quit in all 5 tries on this laptop. Neither pack has been published.
- **Simulated / not working yet**: the GPU batch model (a Claude session wrote both packs; `studio/kaggle/batch_generate.py` ran only with `--fake`); instant push (students get packs when the app syncs: on opening, or about every 15 minutes when online). Map activity scores stay on the phone.
- **Needs a person**: facts and Hindi of both packs; a properly approved India map outline to replace the sketch in `studio/boards/india.json`; rights for week 2, whose source book is marked `reference`.
- **Sample PDF**: `studio/samples/monuments-of-india.pdf` was written by Claude because no PDF was supplied.
- **Kaggle**: terms allow only personal, non-commercial use, not work for third parties. See `studio/kaggle/README.md`.

## Owner's own content (how it comes in)
The owner makes content with any AI tool using `studio/CONTENT-PROMPT.md` (attach the PDF and `studio/samples/day-example.json`), and puts the PDF, plan and `day1.json`–`day7.json` in `content/inbox/<topic>/`. `weekpack.py import` accepts that folder; then `build` checks it. Choose the subject and chapter from `app/src/main/assets/content/catalog.json`. Read out the "please look" lines to the owner. The prompt has not been tried in another AI tool yet.

## Saved in this folder
- `deliverables/ZeuStudy-Content-Demo-v0.1.zip` (SHA-256 `1eb1ddee…`) and `deliverables/ZeuStudy-Content-Demo-v0.2.zip` (`cdf0be5d…`): the two reference-candidate lessons, independent review pending.
- `tools/phone-test/`: phone test scripts (`step.py "tap X ; show"`, `matrix.py`, `interact.py`; they refuse to act unless ZeuStudy is in front), `publish-dev.mjs` (publishes the demo lessons to the dev server), DI content fix (`fix_di.py`, `push_di.mjs`) and the isolated staging tools (`setup-staging.mjs`, `stage.mjs`). No secrets are stored.
- All code changes are in `app/`, `cloud/` and `tools/seed_content.py`. The list is below.

## Fixed in code, built and installed, awaiting phone verification
1. MCQ options could not be selected / Check did nothing (practice, lesson questions, mocks). Cause: Compose strong skipping reused lambdas over a mutated JSONObject. Values are now lifted into locals, and `version` is read in `Round`/`PlayStage`. Verified on the phone for lesson, practice, pack quiz, mini mock and concept mock before the final round of fixes.
2. "Back to Today" now goes to Today (Session, Lesson, Mock).
3. Lesson questions show one at a time, with a "Next question" button scrolled into view.
4. The pack no longer promises a concept mock when a lesson has fewer than 4 questions.
5. Honest labels: "Full pack: …" lists only what exists; "Full lesson: idea to quiz" when there is no video.
6. DI questions no longer repeat their chart data in the question text. Fixed on the dev server (di pack v2), in the bundled copy (identical to v2) and in `tools/seed_content.py`.
7. "Almost there" only from 45%; "Keep practising" below that.
8. The reminders switch has an accessible label; "1 preview lesson" uses the correct plural.
9. Icon glare waits for the entrance animation and uses a crisper glint (`ui/Effects.kt`).
10. Redesigned typed-lesson screen (`ui/PkgLesson.kt`). The two demo lessons passed 8/8 on the phone in the real app.
11. Typed lesson packages travel through the real signed manifest: `cloud/src/lessons.js`, migration `0004`, `/studio/lessons` and `/admin/api/lessons`. Demo lessons are allowed only where `ALLOW_DEMO_LESSONS='1'` (dev only, in `cloud/.dev.vars`).

## Known gaps (content, not code)
- No lesson has reels, games, tricks, videos or summaries, so the game and flashcard screens are untested.
- English, GA and GK lessons have only 2 questions each, so they never get a concept mock.

## Next, in the owner's chosen order
0. Weekly packs: check the new screens on the phone, get both packs reviewed by a person, then push to the dev server with the owner's OK. Use the owner's own content, not the demo packs.
1. Collect the owner's bug list from their phone test, verify the fixes above on screen, and fix new bugs.
2. Screens not yet tested: Watch your own video, Report an issue, Save-and-exit/resume, Quick review (needs due items), sign-in edge cases.
3. Security audit of `cloud/`, `app/` and `studio/`. Report first; auth or role fixes only with a per-fix OK.
4. UI feedback system (loading, empty, error, offline states) across all screens.
5. Review of the content-pipeline workflow against the Constitution and Architecture.
6. Telegram/Hermes demand-signal pipeline. Opinion given: anonymised and read-only, using a separate account. The owner types the api_id/hash into a local file; never paste them into chat.

## 2026-12-22 — Lesson format v2 (concept-first) released
- Constitution C4.1 / Amendment A1 defines a concept lesson; docs/LESSON-FORMAT.md is its checked form.
- Live: server version 04f36682 (gate, prompt, Content → Upgrades page); app 1.3.0 (versionCode 5, sha256 ffffb2ac…821e) is the live release. GitHub main = dbdc379. GitHub release v1.3.0 NOT created (blocked; owner can create it).
- 30 upgraded English lessons in tools/upgrade/out (check with tools/upgrade/check.mjs). NOT live: owner loads them in Content → Upgrades, sends TEST copies to phone, approves.
- Owner phone is signed out: needs a New invite code from the portal.
- Next: other subjects (di, ga, gk, quant, reasoning) to v2; Colab Analogy days are old format.

## 2026-12-22 — All 130 lessons upgraded to v2 and published
- 130 lessons (English 30, GK 30, GA 30, Quant 15, DI 15, Reasoning 10) rewritten concept-first (tools/upgrade/out), checked, published via Content → Upgrades. Live content manifest v6; live D1 shows every live unit has a concept.
- No app/server code changed, so no new app release (1.3.0 stays current).
- Pending: Colab Analogy days (licensed PDF — keep out of git) need the v2 rewrite before sending; owner to check DICGC limit and Hindi transliterations (आनैमलाई, कोटली/पाटली दून).
- Later the same day: the Colab Analogy run produced nothing usable (day 1 had 42 check problems and copied the PDF; days 2–7 had no valid JSON). Instead, 4 Analogy lessons were written from the licensed PDF in v2 format (word relations, letter groups, number pairs, number groups; 34 questions) and published as content v7, chapter `analogy`. Source files are kept OUTSIDE git (licensed).
- 4 Classification lessons (words, letter groups, numbers and pairs, word pairs; 33 questions) written from the licensed PDF and published as content v8 in chapter `analogy`. Kept outside git.
