# ZeuStudy architecture

```mermaid
flowchart LR
  subgraph Phone["Student phone (Android app)"]
    UI[Compose screens] --> Store[(Local store\nprogress, packs, profile)]
    Sync[Sync worker] --> Store
    Upd[Updater]
  end
  subgraph CF["Cloudflare"]
    W[Worker\ncloud/src/index.js]
    D1[(D1 database\nstudents, sessions, units, reports)]
    KV[(KV / R2\nsigned packs, manifest,\napp releases)]
    WF[Workflow\nAI pack generation]
    AI[Workers AI]
  end
  Admin[Admin portal\ncloud/public/admin] -->|cookie + CSRF| W
  Sync -->|bearer token /v1/sync| W
  Upd -->|/v1/app, /v1/app/apk| W
  W --> D1
  W --> KV
  W --> WF --> AI
  WF --> Gemini[Gemini API]
  W -->|FCM push| Phone
```

## Server (`cloud/`)

- `src/index.js` routes requests, adds security headers, and picks storage (`src/storage.js`: R2 when bound, otherwise KV).
- `src/student.js` is the phone API:
  - `/v1/login` takes a one-time invite code and returns a session token.
  - `/v1/sync` exchanges progress (study minutes, sessions, mocks, reports) for the profile, messages, the content
    manifest version and the latest app release.
  - `/v1/profile` lets the phone set only its language, focus subject and privacy consent; the Admin owns everything else.
  - `/v1/manifest` and `/v1/packs/...` serve signed content.
  - `/v1/photo` returns the student's photo; `/v1/app` and `/v1/app/apk` serve in-app updates.
- `src/admin.js` is the Admin API: password login with a cookie session and a CSRF token on every change; students
  (create, edit details, photo, new invite code, remove access, delete with all data); reminders; reports; content
  units; publishing.
- `src/codes.js` keeps unused invite codes sealed (AES-GCM with a key derived from the signing secret, bound to the
  student id) so the portal can show them again; the code is wiped on first sign-in.
- `src/content.js` checks units (`checkUnit`), builds one signed pack per subject plus a signed manifest (ECDSA P-256;
  the app holds the public key and rejects anything unsigned or altered).
- `src/gen/` is AI generation: `providers.js` (Gemini with a list of fallback models, Workers AI), `pipeline.js`
  (plan → day 1..7, each day checked and repaired), `workflow.js` (Cloudflare Workflow so long jobs survive restarts).
- `src/push.js` sends reminders through Firebase Cloud Messaging, respecting each student's quiet hours.
- `migrations/` holds the D1 schema, applied in order.
- `test/` holds unit tests (`npm test`) and `smoke.mjs`, an end-to-end run against a real server.

## Admin portal (`cloud/public/admin/`)

A small installable web app with no build step. `app.js` covers students, reports, content and settings; `maker.js`
is the Create page (PDF → 7-day pack, check, test push to the Admin's own phone, publish); `weekpack.js` builds packs
with the same rules as the server. All text is inserted with `textContent`, never `innerHTML`.

## Android app (`app/`)

- `data/` holds the local store, `Sync` (background and "Sync now"; the profile always comes from the server),
  `ProfilePhoto`, `Updater` (download, SHA-256 check, `PackageInstaller` session), and pack verification.
- `domain/` holds pure logic with unit tests: new-content detection, profile display, update decisions, scoring.
- `ui/` holds Compose screens: Today (bell for Admin messages, theme toggle, update card), Learn (with NEW badges),
  Lesson/Practice/Mock, Progress (milestones), Me (read-only profile, trophy shelf, sync summary, privacy link).
- Build configs: `-PzeuConfig=live|staging|debug` picks `app/config/<name>.properties` (server URL and public key only).

## Content flow

1. The Admin uploads a PDF on the Create page, or the Colab notebook (`tools/colab/`) generates the days on a GPU.
2. Every day is checked (`checkDay` / `checkUnit`): bilingual fields, answers among options, no repeated options, and so on.
3. The Admin reviews it, sends a test to their own phone, then approves it.
4. Publishing signs the packs; phones pick them up on their next sync, and the new lessons get a NEW badge.

## App releases

`tools/release-app.mjs` reads the version from the APK, refuses a version that is not newer, and uploads the APK and
`app/latest.json`. Phones compare `versionCode`, download with their token, verify size and SHA-256, and ask Android to
install over the existing app. The signing key must stay the same for every release.

## Security summary

- Invite codes are stored as hashes, and while unused also sealed with AES-GCM. They work once.
- Student sessions use bearer tokens (hashed in D1). The owner session uses an HttpOnly cookie with a CSRF token.
- Login attempts are rate-limited. Owner and student APIs are separate, so a student token cannot reach `/admin/api`.
- Content is signed. Photos and APKs are served only to signed-in students.
- Secrets live in Cloudflare secrets and `.dev.vars`, never in the repository.
