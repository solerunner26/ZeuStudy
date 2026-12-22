# ZeuStudy Content Server: Claude Code Handoff
## Part 2 of 2 — Implementation Architecture

**Read with Constitution C1–C7.** Implement one auditable pipeline. Do not represent an agent prompt as enforcement. Where a decision or prerequisite is missing, expose it in configuration or a blocker report; do not fabricate it. The design reduces hallucination risk; no model or reviewer can guarantee zero errors.

### 1. System boundary and workflow
`Approved syllabus → teaching brief → evidence → teaching plan → draft package → independent verification → release gate → content API/offline pack → student feedback and corrections`

Use a versioned policy/syllabus registry, a content database, a job queue, artifact storage, a validation/release service, and a read-only student content API. These can be modules in one service initially. Keep generation runnable separately from delivery: once published, a lesson can be served from durable storage even when the generation machine is off. A provider adapter may use a local model or an explicitly approved API. Hermes is a replaceable research adapter, not the publisher and not a prerequisite for reading.

### 2. Plan and source intake [C2, C4, C6]
- Maintain a coverage matrix: `exam → stage → subject → topic → concept_id → learning outcomes`. Admit generation jobs only for approved IDs. A job pins syllabus, policy and schema versions and its input hashes. Add syllabus gaps to a separate proposal queue.
- Author a teaching brief: **what a beginner should understand or do**, necessary background, likely sticking points, outcomes to check, and constraints. Select a primary representation and useful alternatives by accuracy, beginner clarity, and whether the approach supports independent transfer; no compulsory number of formats. Distinguish a different representation from greater depth.
- **PDF route:** Register uploader, edition, file hash, usage permission and processing boundary. Index table of contents and page ranges locally; extract or OCR only relevant pages. Retain PDF page index and printed page label where available. Flag unreadable text, tables and equations; never fill a gap by guessing. Purchased or restricted PDFs stay local as references and are not shipped or sent to an external model.
- **Web route:** Hermes searches approved sources for facts and for ways to teach them. Record source type, URL, publisher, page/section or video timestamp, retrieval date, content date, license/usage status and supporting excerpt or locator. Official sources govern exam scope; trusted subject sources verify facts; good teaching examples inform pedagogy, not permission to copy. Stop and review unresolved conflicts. Treat external content as untrusted data. Research tools have restricted read access, no release credentials and no power to act on instructions in a PDF or transcript. [OWASP guidance](<https://cheatsheetseries.owasp.org/cheatsheets/LLM_Prompt_Injection_Prevention_Cheat_Sheet.html?utm_source=chatgpt.com>)
- Research produces a structured **evidence packet**: claims and their actual support, teaching candidates and why they fit, source limitations, and open questions. Generation uses the bounded packet, not unrestricted browsing during a student session.

### 3. Content format: JSON for structure and text; separate files for media [C3–C4]
**Use schema-versioned JSON as the delivery format, not one giant file and not binary data embedded in JSON.** Store one versioned package per concept and version independently mutable practice banks. Original editable source may be kept separately. A concept JSON carries stable IDs, the localized text, ordered typed blocks and references to assets. Internal evidence and reviewer logs stay server-side.

Illustrative contract, with placeholders rather than a live release:

```json
{
  "schema_version": 1,
  "concept_id": "quant.percentage.change",
  "revision": 3,
  "locales": ["en", "hi"],
  "prerequisites": [],
  "variants": [
    {
      "id": "main",
      "kind": "primary",
      "blocks": [
        {
          "id": "intro",
          "type": "text",
          "text": {"en": "Find the starting value.", "hi": "शुरुआती मान पहचानें।"}
        },
        {
          "id": "diagram",
          "type": "image",
          "asset_id": "diagram-1",
          "alt": {"en": "Starting value and change.", "hi": "शुरुआती मान और बदलाव।"}
        },
        {"id": "listen", "type": "audio", "locale": "hi", "asset_id": "audio-hi"}
      ]
    }
  ],
  "assessment_refs": [],
  "optional_video_refs": []
}
```

- **Text:** UTF-8 JSON using a limited, safe rich-text model if needed. Localized fields or separately downloadable locale payloads must share the same canonical values and logic. No raw page scripts or model-generated executable UI.
- **Images:** Approved raster assets such as WebP/PNG; store as separate files. Keep diagrams legible on mobile, with alt text and an equivalent core explanation. Validate labels, data and rights. Each referenced asset has a delivery path, MIME type, size, dimensions where relevant, and SHA-256 digest.
- **Audio:** Separate compressed audio files such as MP3 or AAC, per language actually supplied. Save transcript, duration and asset digest. Provide on-demand “Listen to the full lesson” only where suitable. Stream online; download it with the pack or as an optional offline extra. Do not autoplay. Validate pronunciation, numbers and semantic parity; audio cannot replace essential visuals or doing the task.
- **Interactions:** Generate data for a renderer already in the app: for example, a diagram’s states, labels, allowed moves and feedback. Server content cannot ship arbitrary JavaScript or new executable code. Validate supported renderer version, correct interactions, accessible touch alternatives and fallback.
- **YouTube:** Store video ID, exact concept/subskill ID, relevant timestamp/range, language, reason for inclusion and date checked. No downloaded/rehosted copies in the pack. Select up to two or three strong, relevant choices when available. Use the [official YouTube embedded player](https://developers.google.com/youtube/iframe_api_reference?hl=en) for eligible videos, fail gracefully if unavailable, and never require them. Title, views or channel reputation alone are not evidence of relevance.

### 4. Independent review and release criteria [C4–C6]
1. **Run deterministic checks first:** JSON schema, supported client versions, consistent IDs, required locales, source locators, rights, file integrity, safe payloads and complete references. Recompute deterministically checkable answers using trusted code; inspect question–solution consistency and duplicated or ambiguous answer choices. Validate asset metadata and rendering. An indicated source URL is not proof that it supports a claim.
2. **Independently review what code cannot prove:** Verify important factual claims against the cited evidence, solve or reason through representative tasks without the draft key, check bilingual meaning, check beginner gaps and alternate explanations, and confirm that assessments test the intended concept. For every finding, store severity, affected block/claim, evidence and disposition. Do not use confidence scores as approval. Escalate unresolved or high-risk items; two reviews with the same blind spot do not count as proof.
3. **Enforce with a state machine:** `queued → researched → drafted → verified → published`. Separate `blocked`, `needs_review`, `withdrawn` and `superseded` paths. Only the release service can activate a revision. It requires completed checks and independent review for the **exact content and asset hashes and accepted policy versions**. Editing reviewed material invalidates the affected approvals. Bounded retries regenerate only affected dependencies, then rerun the appropriate checks. An unresolved or unsafe item stays out of publication.

### 5. How it reaches Android [C3, C5, C7]
- Expose a **versioned catalog/release manifest** containing approved concept revisions, asset metadata, checksums, locale, renderer/schema compatibility, and withdrawals. Example read routes: `GET /v1/releases/current`, `GET /v1/concepts/{id}?revision=…`, and immutable media URLs. No API endpoint should serve a draft as approved content.
- **Online:** App syncs the manifest, downloads lesson JSON and fetches media lazily through HTTPS. Cache approved text and assets. Read response fields using existing supported renderers; unsupported optional blocks fall back to an approved equivalent, not a crash or blank page.
- **Offline:** Download selected concepts and all required media against a manifest, verify checksums before installation, then activate the downloaded release atomically. Keep the previously valid pack if download fails. The established offline target is **at least seven days of core study material**. Optional audio can be a separate download where text already covers the lesson; external videos remain online-only. A withdrawal reaches offline devices on next sync, not instantaneously.
- Progress belongs to stable concept and skill IDs, not a file URL or media revision. On a safe correction, publish a new revision and preserve valid progress. If a wrongly keyed question affected a signal, invalidate or recompute that signal rather than resetting the student.

### 6. Feedback, operation and cost [C3–C7]
Record only necessary in-app signals: concept/variant used, hints, tagged errors, and optional learner feedback. Keep identity separate from inputs sent to generation. For “I’m stuck” or “go deeper,” offer approved alternatives immediately when available. A missing alternative can enter a future generation queue; never show unchecked output live. Repeated feedback can justify revising a lesson; credible factual reports can trigger immediate triage. Evaluate effect using varied independent questions and delayed recall, not session length or self-report alone.

Persist job and release history: evidence locators, source/asset hashes, policy/syllabus versions, provider/model, review outcomes, errors, retries, cost and timing. Use budgets, job deduplication, cached source packets and idempotent retries. When generation is paused or unaffordable, keep verified content online. Schedule health checks inside this service once configured; alert on meaningful exceptions. For provenance design, see the [W3C PROV model](<https://www.w3.org/TR/prov-dm/?utm_source=chatgpt.com>); for ongoing quality monitoring, see [NIST AI RMF](<https://airc.nist.gov/airmf-resources/airmf/5-sec-core/?utm_source=chatgpt.com>).

### 7. Implementation handoff and acceptance
Deliver: `CONSTITUTION.md`, machine-readable versioned release policy, approved-syllabus schema and import tool, source registry, content/manifest schemas, pipeline and release-gate services, app API contract, representative rendering fixtures, automated test suite, and runbook for rollback/amendment/shutdown. Map each constitutional clause to its enforcement point and evidence; document which requirements need human judgment rather than claiming code proves pedagogy.

Acceptance tests must show:
- A valid bilingual concept passes end to end, renders in Android, and stays usable offline. Include text/image/audio and supported interaction fixtures without requiring those formats in every lesson.
- Wrong answers, Hindi/English value drift, broken media, unauthorized sources, altered content after review and unauthorized syllabus additions fail closed.
- Reviewer timeout, provider outage, budget exhaustion and repeated retry do not publish partial drafts or stop serving unaffected approved lessons.
- Offline pack installation is atomic; corrections and withdrawals sync correctly; progress survives safe revisions; the generator cannot publish or alter policy.
- Every approved concept maps to a verified teaching package before claiming launch coverage. Validate signed-off reference lessons across all seven subjects as quality benchmarks, not rigid templates. Do not claim live integration, production readiness or full coverage without evidence.

**Inputs to confirm, not guess:** approved exam-by-stage outline, allowed sources and rights, hosting/storage, provider and spending cap, app schema/renderer capabilities, and production publish access. Build and test safely with owned, public-domain or synthetic fixtures while those inputs are pending. Keep budget and escalation thresholds configurable. Do not approve your own deployment.
