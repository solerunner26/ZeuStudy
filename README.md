# ZeuStudy

ZeuStudy is an invite-only Android study app for a small class (about 10 students) preparing for Indian government exams
such as SSC CGL. Students study short bilingual (Hindi + English) lessons offline on their phones. The teacher (Admin)
manages students, content and reminders from a web portal, and can generate week-long content packs from a PDF with AI.

This repository holds the whole system: the Android app, the server, the admin portal, the content tools and the docs.
See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for how the parts fit together.

## What is where

| Folder | What it is |
|---|---|
| `app/` | Android app (Kotlin, Jetpack Compose). Offline-first; syncs with the server. |
| `cloud/` | Cloudflare Worker: student API (`/v1/*`), admin API (`/admin/api/*`), D1 database migrations, AI generation workflow, tests. |
| `cloud/public/admin/` | Admin portal (plain JavaScript, served by the Worker): students, content, reports, Create (PDF → 7-day pack). |
| `studio/` | Python content studio (older local tooling for building packs). |
| `tools/` | Release script, staging server, Colab generator, phone test helpers. |
| `content/seed/` | Seed units used for a fresh database. |
| `docs/` + the `*.md` files in the root | Architecture, decisions, flows, roadmap, rollback and handover notes. |

## Main features

- **Students:** the Admin adds each student (name, mobile, email, location, date of birth, batch, photo, 1–4 exams).
  The student gets a one-time invite code (kept sealed on the server and shown again until it is used) and signs in with it.
  Students see their profile but cannot change it.
- **Learning:** daily path, lessons, practice, spaced review, mini mocks, progress, streaks, milestones and a trophy shelf.
  New content gets a red "NEW" badge; "Sync now" lists what arrived per subject.
- **Admin portal:** student list and detail (study minutes, attendance, chapters, mocks), reminders that arrive as
  notifications, content reports, content publishing with signed packs.
- **AI pack generation:** upload a PDF on the Create page; Gemini / Workers AI write a 7-day pack, every day is checked
  by the same rules the server enforces, and nothing reaches students until the Admin approves it.
- **In-app updates:** the app checks the server for a newer version and installs it in place (student data is kept).

## Run it locally

Requirements: Node 22+, JDK 17, Android SDK, a Cloudflare account for deployment.

```sh
cd cloud
npm install
npm run setup          # creates local secrets (.dev.vars) and app/config/debug.properties
npm run migrate:local
npm run dev            # http://127.0.0.1:8788/admin/
npm test               # unit tests
```

Staging server with its own fresh database (port 8789) and the end-to-end test:

```sh
node tools/weekpack-demo/staging.mjs --fresh
cd cloud && ZEU_API=http://127.0.0.1:8789 ZEU_APP_CONFIG=../app/config/staging.properties ZEU_OWNER_PASSWORD=<from .staging/secrets.json> node test/smoke.mjs
```

Android app:

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug                    # local server config
./gradlew :app:testDebugUnitTest :app:assembleDebug -PzeuConfig=live   # live server config
```

## Releasing

1. Server: `cd cloud && npm run migrate:live && npm run deploy:live`.
2. App: raise `versionCode` and `versionName` in `app/build.gradle`, build with `-PzeuConfig=live`, then
   `node tools/release-app.mjs deliverables/ZeuStudy-live.apk --notes "What changed"`.
   Phones on 1.2.0 or later show "Update available" and install it in place.
   **Every release must be signed with the same key**, or Android refuses to install it over the existing app.
   The signing key is not in this repository; keep a backup of it.

## What is not in this repository

Secrets (`.dev.vars`, Cloudflare secrets, signing keys, staging passwords), built APKs (attached to GitHub Releases
instead), student data, and the licensed source PDFs and their extracted text. The author of those PDFs allowed their
use for this class only.
