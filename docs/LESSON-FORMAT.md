# Lesson format v2: teach the concept first

This format is the machine-checked form of Constitution C4.1 (Amendment A1, in ZeuStudy-Content-Constitution-and-Architecture/CONSTITUTION.md).

A lesson used to open with "One idea": one line of rule and one example. That is not enough for self-study.
From v2 a lesson teaches the concept fully before the student practises:

1. **Concept** (several short screens)
   - **Why it matters**: why we need it, where it is used, how it shows up in the exam.
   - **Understand it**: the explanation in short paragraphs, built up step by step (`idea`).
   - **Picture**: a diagram the student can tap through (`concept.picture`), when one fits.
   - **Examples**: 3 to 5 examples, each with a note on why it works.
   - **Exceptions / careful**: 0 to 3 cases where the rule changes or students slip.
   - **Check-in**: "I understand this concept" moves on; "Explain again" goes back to the start of the concept.
2. **Worked examples**: 4 to 7 different uses of the concept, revealed step by step with gentle animation.
3. **Your turn**: 3 to 5 questions, easy to hard (`level` 1 to 3), with hint, explanation and another way to see it.
4. The rest is unchanged: tricks, games, quick quiz, summary.

Units without `concept` (older content) still work and show the old "One idea" screen.

## Unit JSON (what the server stores and the app reads)

All new keys are optional for old units. When `concept` is present, everything marked *required* must be there in
**both** `en` and `hi`, with the same number of items in each language.

```jsonc
{
  "id": "u-english-subject-agreement",
  "subject": "english", "chapter": "agreement",
  "en": { "title": "Subject–verb agreement",
          "idea": "Paragraph 1...\n\nParagraph 2...",      // the explanation, 300–2500 chars, paragraphs split by \n\n
          "example": ["..."] },                              // kept for old apps: first worked example as lines
  "hi": { ... same keys ... },

  "concept": {
    "en": {
      "why": "Why it matters and where it is used (80–700 chars)",          // required
      "examples": [ { "text": "The key to the lockers is missing.",       // required, 3–5
                      "note": "The main noun is 'key' (singular), so 'is'." } ],
      "exceptions": [ { "text": "...", "note": "..." } ]                     // 0–3
    },
    "hi": { ... same shape ... },
    "picture": {                                                               // optional, one of three types
      "type": "parts",          // a sentence or formula split into labelled parts; student taps each part
      "en": { "caption": "...", "parts": [ { "text": "The key", "tag": "subject" }, ... ] },   // 2–6 parts
      "hi": { "caption": "...", "parts": [ ... same count ... ] }
    }
    // "type": "flow"    -> en/hi: { "caption", "steps": ["...", ...] }  2–6 steps, revealed one by one
    // "type": "compare" -> en/hi: { "caption", "left": { "title", "items": [..] }, "right": { "title", "items": [..] } }  1–5 items each
  },

  "worked": [                                                  // 4–7 when concept is present
    { "en": { "problem": "...", "steps": ["...", "..."], "answer": "..." },   // 1–6 steps
      "hi": { ... same counts ... } }
  ],

  "questions": [ { "id": "...", "level": 1, ... } ]           // level 1 easy, 2 medium, 3 hard. With concept: at least 5 questions,
                                                               // at least one at level 1 and one at level 3.
}
```

Numbers written in digits must match between English and Hindi in every example, worked example and question.

## Day JSON for AI generation (week packs)

New keys a day must carry (each text is `[EN, HI]`):

- `why`: why the topic matters and where it is used.
- `idea`: the explanation, as before (600–1100 characters, short paragraphs).
- `examples`: 3–5 of `{"x": [EN, HI], "note": [EN, HI]}`.
- `exceptions`: 0–3 of the same shape (use `[]` when there are none).
- `picture`: optional; `{"type": "parts", "caption": [EN, HI], "parts": [{"text": [EN, HI], "tag": [EN, HI]}]}`,
  `{"type": "flow", "caption": [EN, HI], "steps": [[EN, HI], ...]}` or
  `{"type": "compare", "caption": [EN, HI], "left": {"title": [EN, HI], "items": [[EN, HI], ...]}, "right": {...}}`.
- `worked`: 4–7 of `{"problem": [EN, HI], "steps": [[EN, HI], ...], "answer": [EN, HI]}`. Replaces `example`.
- every question gets `"level": 1 | 2 | 3`, easy to hard.
