// tools/colab/check-entry.mjs
import { readFileSync } from "node:fs";

// cloud/public/admin/weekpack.js
var DAYS = 7;
var squash = (s) => String(s).normalize("NFKC").toLowerCase().replace(/[^\p{L}\p{N}]+/gu, "");
function numbers(s) {
  const t = String(s).normalize("NFKC").replace(/[०-९]/g, (d) => "\u0966\u0967\u0968\u0969\u096A\u096B\u096C\u096D\u096E\u096F".indexOf(d)).replace(/(\d),(?=\d)/g, "$1");
  return (t.match(/\d+(?:\.\d+)?/g) || []).sort();
}
var sameNumbers = (a, b) => JSON.stringify(numbers(a)) === JSON.stringify(numbers(b));
function evaluate(expr) {
  if (typeof expr !== "string" || expr.length > 300 || !/^[0-9.+*/() -]+$/.test(expr)) throw new Error("not a plain calculation");
  const t = expr.match(/\d+(?:\.\d+)?|[-+*/()]/g) || [];
  let i = 0;
  const unit = () => {
    const x = t[i++];
    if (x === "-") return -unit();
    if (x === "+") return unit();
    if (x === "(") {
      const v2 = sum();
      if (t[i++] !== ")") throw new Error("bracket missing");
      return v2;
    }
    if (!/^\d/.test(x || "")) throw new Error("number missing");
    return Number(x);
  };
  const product = () => {
    let v2 = unit();
    while (t[i] === "*" || t[i] === "/") v2 = t[i++] === "*" ? v2 * unit() : v2 / unit();
    return v2;
  };
  const sum = () => {
    let v2 = product();
    while (t[i] === "+" || t[i] === "-") v2 = t[i++] === "+" ? v2 + product() : v2 - product();
    return v2;
  };
  const v = sum();
  if (i !== t.length || !Number.isFinite(v)) throw new Error("cannot be calculated");
  return v;
}
function optionIs(option, value) {
  const n = numbers(option);
  if (n.length !== 1) return false;
  const v = new RegExp("[-\u2212]\\s*" + n[0].replace(".", "\\.")).test(option.replace(/,/g, "")) ? -n[0] : +n[0];
  const near = (x) => Math.abs(v - x) <= Math.max(6e-3, Math.abs(x) * 5e-4);
  return near(value) || option.includes("%") && near(value * 100);
}
var shingles = (text, n = 8) => {
  const w = String(text).toLowerCase().match(/[\p{L}\p{N}]+/gu) || [];
  return new Set(w.slice(0, Math.max(0, w.length - n + 1)).map((_, i) => w.slice(i, i + n).join(" ")));
};
function random(seed) {
  let a = 2166136261;
  for (const c of seed) a = Math.imul(a ^ c.charCodeAt(0), 16777619);
  return () => {
    a = a + 1831565813 | 0;
    let t = Math.imul(a ^ a >>> 15, 1 | a);
    t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t;
    return ((t ^ t >>> 14) >>> 0) / 4294967296;
  };
}
function shuffled(n, rnd) {
  const a = [...Array(n).keys()];
  for (let i = n - 1; i > 0; i--) {
    const j = Math.floor(rnd() * (i + 1));
    [a[i], a[j]] = [a[j], a[i]];
  }
  return a;
}
var pair = (v) => Array.isArray(v) && v.length === 2 && v.every((x) => typeof x === "string" && x.trim());
var LANG = ["en", "hi"];
var two = (f) => Object.fromEntries(LANG.map((l, i) => [l, f(i)]));
function packTail(chapter, title) {
  const rnd = random(squash(title));
  const tail = [...Array(6)].map(() => "abcdefghijkmnpqrstuvwxyz23456789"[Math.floor(rnd() * 32)]).join("");
  return `${chapter.replace(/_/g, "-").slice(0, 26)}-${tail}`;
}
var newPackId = (tail, at = Date.now()) => `p${Math.floor(at / 6e4).toString(36).padStart(5, "0")}-${tail}`;
function buildPack({ id, days, pages, subject, chapter, title, source, rights, board }) {
  const flat = pages.map(squash);
  const own = rights === "own";
  const total = { quotes: 0, moved: 0 };
  const units = [], report = [], stems = /* @__PURE__ */ new Map();
  for (let n = 1; n <= DAYS; n++) {
    const d = days.find((x) => x.day === n);
    if (!d) {
      report.push({ day: n, title: "", minutes: 0, problems: ["missing"], look: [] });
      continue;
    }
    const problems = [], look = [], used = /* @__PURE__ */ new Set();
    const bad = (m) => problems.push(m);
    const need = (v, what) => {
      if (pair(v)) return v;
      bad(`${what}: English and Hindi text are both needed`);
      return ["", ""];
    };
    const list = (v, what) => {
      if (Array.isArray(v)) return v;
      bad(`${what} is missing`);
      return [];
    };
    const quote = (src, what, digits) => {
      if (!Array.isArray(src) || src.length !== 2 || typeof src[1] !== "string") {
        bad(`${what}: page number and quote are missing`);
        return null;
      }
      const key = squash(src[1]), said = Number(src[0]);
      const hits = key.length < 10 ? [] : flat.flatMap((t, i) => t.includes(key) ? [i + 1] : []);
      if (!hits.length) {
        bad(`${what}: the quote "${src[1].slice(0, 70)}" is not in the PDF`);
        return null;
      }
      const page = hits.reduce((a, b) => Math.abs(b - said) < Math.abs(a - said) ? b : a);
      if (page !== said) total.moved++;
      total.quotes++;
      used.add(page);
      for (const x of numbers(digits ?? "")) if (!numbers(src[1]).some((y) => +y === +x)) bad(`${what}: the number ${x} is not in the quoted words`);
      return page;
    };
    const cite = (p) => p ? [` (PDF page ${p})`, ` (PDF \u092A\u0943\u0937\u094D\u0920 ${p})`] : ["", ""];
    const uid = `u-${subject}-${id}-d${n}`;
    const rnd = random(uid);
    try {
      const name = need(d.title, "title"), idea = need(d.idea, "idea");
      idea.forEach((t, i) => {
        if (t && (t.length < 400 || t.length > 1200)) bad(`the ${i ? "Hindi" : "English"} idea has ${t.length} characters; it needs 600 to 1100`);
      });
      const ideaSrc = list(d.idea_src, "idea_src");
      ideaSrc.forEach((s, i) => quote(s, `idea_src ${i + 1}`));
      if (Array.isArray(d.idea_src) && !ideaSrc.length) bad("idea_src is empty");
      const why = need(d.why, "why");
      why.forEach((t, i) => {
        if (t && (t.length < 80 || t.length > 700)) bad(`the ${i ? "Hindi" : "English"} "why" has ${t.length} characters; it needs 150 to 600`);
      });
      const exPairs = (key, lo, hi) => {
        const v = list(d[key] ?? (lo ? void 0 : []), key);
        if (v.length < lo || v.length > hi) bad(`${key}: ${lo} to ${hi} are needed, found ${v.length}`);
        return v.map((e, i) => {
          const x = need(e?.x, `${key} ${i + 1}`), note = need(e?.note, `${key} ${i + 1} note`);
          if (!sameNumbers(...x)) bad(`${key} ${i + 1}: the numbers differ between English and Hindi`);
          return two((l) => ({ text: x[l], note: note[l] }));
        });
      };
      const examples = exPairs("examples", 3, 5), exceptions = exPairs("exceptions", 0, 3);
      const worked = list(d.worked, "worked").map((w, i) => {
        const at = `worked example ${i + 1}`, prob = need(w?.problem, at), ans = need(w?.answer, `${at} answer`);
        const steps = list(w?.steps, `${at} steps`).map((x, k) => need(x, `${at} step ${k + 1}`));
        if (steps.length < 1 || steps.length > 6) bad(`${at}: 1 to 6 steps are needed`);
        if (!sameNumbers([prob[0], ...steps.map((x) => x[0]), ans[0]].join(" "), [prob[1], ...steps.map((x) => x[1]), ans[1]].join(" "))) bad(`${at}: the numbers differ between English and Hindi`);
        return two((l) => ({ problem: prob[l], steps: steps.map((x) => x[l]), answer: ans[l] }));
      });
      if (Array.isArray(d.worked) && (worked.length < 4 || worked.length > 7)) bad(`worked: 4 to 7 worked examples are needed, found ${worked.length}`);
      const picture = d.picture ? drawing(d.picture, need, bad) : null;
      if (!d.picture) look.push("no picture for the concept");
      const example = worked.length ? [
        [worked[0].en.problem, worked[0].hi.problem],
        ...worked[0].en.steps.map((x, k) => [x, worked[0].hi.steps[k]]),
        [worked[0].en.answer, worked[0].hi.answer]
      ] : list(d.example, "example").map((x, i) => need(x, `example line ${i + 1}`));
      const summary = list(d.summary, "summary").map((x, i) => need(x, `summary point ${i + 1}`));
      const tricks = list(d.tricks ?? [], "tricks").map((t, i) => {
        const v = Object.fromEntries(["name", "steps", "why", "fails"].map((k) => [k, need(t?.[k], `trick ${i + 1} ${k}`)]));
        return two((l) => Object.fromEntries(Object.entries(v).map(([k, x]) => [k, x[l]])));
      });
      const terms = list(d.terms, "terms").map((t, i) => {
        quote(t?.[2], `term ${i + 1}`);
        return [need(t?.[0], `term ${i + 1} front`), need(t?.[1], `term ${i + 1} back`)];
      });
      const truths = list(d.truths, "truths").map((t, i) => {
        const at = `truth ${i + 1}`, s = need(t?.s, at), why2 = need(t?.why, `${at} why`), c = cite(quote(t?.src, at));
        if (typeof t?.a !== "boolean") bad(`${at}: "a" must be true or false`);
        return { answer: t?.a === true, ...two((l) => ({ statement: s[l], why: why2[l] + c[l] })) };
      });
      const questions = list(d.questions, "questions").map((q, i) => {
        const at = `question ${i + 1}`, stem = need(q?.q, at), o = list(q?.o, `${at} options`).map((x, k) => need(x, `${at} option ${k + 1}`));
        const why2 = need(q?.why, `${at} why`), hint = need(q?.hint, `${at} hint`), alt = need(q?.alt, `${at} alt`), c = cite(quote(q?.src, at));
        if (o.length !== 4) bad(`${at}: 4 options are needed`);
        LANG.forEach((_, l) => {
          if (new Set(o.map((x) => x[l].trim().toLowerCase())).size !== o.length) bad(`${at}: two options are the same`);
        });
        if (!sameNumbers(...stem)) bad(`${at}: the numbers differ between English and Hindi`);
        o.forEach((x, k) => {
          if (!sameNumbers(...x)) bad(`${at} option ${k + 1}: the numbers differ between English and Hindi`);
        });
        if (q?.calc != null && o.length) {
          try {
            const v = evaluate(q.calc);
            if (!optionIs(o[0][0], v)) bad(`${at}: the first option "${o[0][0]}" is not ${q.calc} = ${+v.toFixed(4)}`);
            if (o.slice(1).some((x) => optionIs(x[0], v))) bad(`${at}: a wrong option also equals ${q.calc}`);
          } catch (e) {
            bad(`${at}: "calc" ${e.message}`);
          }
        }
        const key = squash(stem[0]);
        if (key && stems.has(key)) bad(`${at} repeats ${stems.get(key)}`);
        else stems.set(key, `question ${i + 1} of day ${n}`);
        if (![1, 2, 3].includes(q?.level)) bad(`${at}: "level" must be 1, 2 or 3`);
        const order = shuffled(o.length, rnd);
        return { id: `${uid}-q${i + 1}`, level: [1, 2, 3].includes(q?.level) ? q.level : 2, answer: order.indexOf(0), ...two((l) => ({ stem: stem[l], options: order.map((k) => o[k][l]), why: why2[l] + c[l], alternate: alt[l], hint: hint[l] })) };
      });
      if (Array.isArray(d.questions) && questions.length < 12) bad(`only ${questions.length} questions; 16 are needed`);
      if (Array.isArray(d.terms) && terms.length < 8) bad(`only ${terms.length} terms; 12 are needed`);
      if (Array.isArray(d.truths) && truths.length < 6) bad(`only ${truths.length} true/false statements; 8 are needed`);
      if (example.length && !sameNumbers(example.map((x) => x[0]).join(" "), example.map((x) => x[1]).join(" "))) bad("example: the numbers differ between English and Hindi");
      const pairs = terms.slice(0, 6);
      if (new Set(pairs.map((t) => t[1][0].toLowerCase())).size !== pairs.length) bad("two of the first 6 terms have the same back");
      const activity = d.activity ? place(d.activity, { board, bad, look, quote, need }) : null;
      if (!activity && !d.activity) look.push("no map or number-line activity on this day");
      const cited = [...used].sort((a, b) => a - b);
      if (questions.length && !(questions.some((q) => q.level === 1) && questions.some((q) => q.level === 3))) bad("questions need easy (level 1) and hard (level 3) ones");
      const concept = { ...two((l) => ({ why: why[l], examples: examples.map((e) => e[LANG[l]]), exceptions: exceptions.map((e) => e[LANG[l]]) })), ...picture ? { picture } : {} };
      const u = {
        id: uid,
        subject,
        chapter,
        ...two((l) => ({ title: name[l], idea: idea[l], example: example.map((x) => x[l]) })),
        concept,
        worked,
        summary: two((l) => summary.map((x) => x[l])),
        tricks,
        cards: terms.slice(0, 12).map(([a, b]) => two((l) => ({ front: a[l], back: b[l] }))),
        pairs: pairs.map(([a, b]) => two((l) => ({ left: a[l], right: b[l] }))),
        truths: truths.slice(0, 10),
        questions,
        ...activity ? { activity } : {},
        source: { label: `${source}, PDF p. ${cited.join(", ")}` }
      };
      const minutes = studyMinutes(u);
      u.day = { pack: id, n, of: DAYS, minutes, en: title[0], hi: title[1] };
      if (!problems.length && (minutes < 25 || minutes > 60)) bad(`about ${minutes} minutes of study; 30 to 60 are needed`);
      if (!own) {
        const src = shingles(cited.map((p) => pages[p - 1]).join(" "));
        const mine = shingles([idea[0], why[0], ...examples.flatMap((e) => [e.en.text, e.en.note]), ...worked.flatMap((w) => [w.en.problem, ...w.en.steps]), ...example.map((x) => x[0]), ...questions.flatMap((q) => [q.en.stem, q.en.why]), ...tricks.flatMap((t) => [t.en.steps, t.en.why]), ...terms.map((t) => t[1][0])].join(" \n "));
        const copied = [...mine].filter((x) => src.has(x));
        if (copied.length > 2) bad(`copies the PDF word for word, for example: "${copied[0]}". Write it in your own words`);
      }
      units.push(u);
      report.push({ day: n, title: name[0], minutes, problems: [...new Set(problems)], look });
    } catch (e) {
      report.push({ day: n, title: "", minutes: 0, problems: [`the format is wrong (${e.message})`], look });
    }
  }
  return { id, units, report, ...total };
}
function drawing(p, need, bad) {
  const cap = need(p.caption, "picture caption");
  const arr = (v, what, lo, hi) => {
    const a = Array.isArray(v) ? v : [];
    if (a.length < lo || a.length > hi) bad(`${what}: ${lo} to ${hi} needed`);
    return a;
  };
  if (p.type === "parts") {
    const parts = arr(p.parts, "picture parts", 2, 6).map((x, i) => [need(x?.text, `picture part ${i + 1}`), need(x?.tag, `picture part ${i + 1} tag`)]);
    return { type: "parts", ...two((l) => ({ caption: cap[l], parts: parts.map(([t, g]) => ({ text: t[l], tag: g[l] })) })) };
  }
  if (p.type === "flow") {
    const steps = arr(p.steps, "picture steps", 2, 6).map((x, i) => need(x, `picture step ${i + 1}`));
    return { type: "flow", ...two((l) => ({ caption: cap[l], steps: steps.map((x) => x[l]) })) };
  }
  if (p.type === "compare") {
    const side = (k) => ({ title: need(p[k]?.title, `picture ${k} title`), items: arr(p[k]?.items, `picture ${k} items`, 1, 5).map((x, i) => need(x, `picture ${k} item ${i + 1}`)) });
    const L = side("left"), R = side("right");
    const pick = (s, l) => ({ title: s.title[l], items: s.items.map((x) => x[l]) });
    return { type: "compare", ...two((l) => ({ caption: cap[l], left: pick(L, l), right: pick(R, l) })) };
  }
  bad("picture type must be parts, flow or compare");
  return null;
}
function place(a, { board, bad, look, quote, need }) {
  const targets = Array.isArray(a.targets) ? a.targets : [];
  const flat = a.board === "scale", num = (x) => typeof x === "number" && Number.isFinite(x);
  if (!flat && a.board !== "india") {
    bad('activity: board must be "india" or "scale"');
    return null;
  }
  if (targets.length < 3 || targets.length > 8) bad("activity: 3 to 8 targets are needed");
  let b;
  if (flat) {
    if (!(Array.isArray(a.bounds) && a.bounds.length === 2 && a.bounds.every(num) && a.bounds[0] < a.bounds[1] && Array.isArray(a.ticks) && a.ticks.every(num))) {
      bad("activity: bounds and ticks must be numbers");
      return null;
    }
    const unit = need(a.unit, "activity unit");
    b = { kind: "scale", bounds: a.bounds, ticks: a.ticks, en: unit[0], hi: unit[1] };
  } else b = { kind: "map", bounds: board.bounds, outline: board.outline, en: board.note[0], hi: board.note[1] };
  const r = b.bounds, at = (t) => flat ? [(t.x - r[0]) / (r[1] - r[0]), 0] : [(t.x - r[0]) / (r[2] - r[0]), (t.y - r[1]) / (r[3] - r[1])];
  const out = [];
  targets.forEach((t, i) => {
    const what = `activity target ${i + 1}`, label = need(t?.label, what), clue = need(t?.clue, `${what} clue`);
    if (!num(t?.x) || !flat && !num(t?.y)) {
      bad(`${what}: x${flat ? "" : " and y"} must be numbers`);
      return;
    }
    if (at(t).some((v) => v < 0 || v > 1)) bad(`${what}: outside the board`);
    if (t.approx && !flat) {
      quote(t.src, what);
      look.push(`check the map: is ${label[0]} in the right place?`);
    } else if (flat && t.calc) {
      try {
        if (Math.abs(evaluate(t.calc) - t.x) > 1e-6) bad(`${what}: ${t.calc} is not ${t.x}`);
      } catch (e) {
        bad(`${what}: "calc" ${e.message}`);
      }
    } else quote(t.src, what, flat ? String(t.x) : `${t.x} ${t.y}`);
    if (out.some((o) => Math.hypot(at(o)[0] - at(t)[0], at(o)[1] - at(t)[1]) < 0.09)) bad(`${what}: too close to another target`);
    out.push({ id: `t${i + 1}`, x: t.x, y: flat ? 0 : t.y, en: { label: label[0], clue: clue[0] }, hi: { label: label[1], clue: clue[1] } });
  });
  const title = need(a.title, "activity title");
  return { type: "place", v: 1, board: b, en: title[0], hi: title[1], targets: out };
}
function studyMinutes(u) {
  const c = u.concept?.en, w = (u.worked || []).map((x) => x.en);
  const words = [
    u.en.idea,
    ...u.en.example,
    c?.why || "",
    ...(c?.examples || []).flatMap((e) => [e.text, e.note]),
    ...(c?.exceptions || []).flatMap((e) => [e.text, e.note]),
    ...w.flatMap((x) => [x.problem, ...x.steps, x.answer]),
    ...u.summary.en,
    ...u.tricks.flatMap((t) => Object.values(t.en))
  ].join(" ").split(/\s+/).length;
  const q = u.subject === "quant" ? 70 : 45;
  return Math.round((words / 110 * 60 + 15 * u.en.example.length + 25 * u.cards.length + 15 * u.pairs.length + 20 * u.truths.length + 30 * (u.activity?.targets.length || 0) + q * 1.65 * u.questions.length) / 60);
}

// cloud/src/util.js
var enc = new TextEncoder();
function numbers2(s) {
  const t = String(s).normalize("NFKC").replace(/[०-९]/g, (d) => "\u0966\u0967\u0968\u0969\u096A\u096B\u096C\u096D\u096E\u096F".indexOf(d)).replace(/(\d),(?=\d)/g, "$1");
  return (t.match(/\d+(?:\.\d+)?/g) || []).sort();
}

// cloud/src/content.js
var LANGS = ["en", "hi"];
var DEVANAGARI = /[ऀ-ॿ]/;
var PLACEHOLDER = /\b(todo|tbd|placeholder|lorem ipsum|coming soon|xxx)\b/i;
function filled(v, max) {
  return typeof v === "string" && v.trim().length > 0 && v.length <= max && !PLACEHOLDER.test(v);
}
function checkUnit(u) {
  const p = [];
  const add = (cond, msg) => {
    if (!cond) p.push(msg);
  };
  add(u && typeof u === "object", "unit must be an object");
  if (!u || typeof u !== "object") return p;
  add(/^[a-z0-9][a-z0-9_-]{2,80}$/.test(u.id || ""), "id format");
  add(typeof u.subject === "string" && typeof u.chapter === "string", "subject and chapter required");
  for (const lang of LANGS) {
    const w = u[lang] || {};
    add(filled(w.title, 120), `${lang}.title`);
    add(filled(w.idea, u.concept != null ? 2500 : 1200), `${lang}.idea`);
    add(Array.isArray(w.example) && w.example.length >= 1 && w.example.length <= 12 && w.example.every((l) => filled(l, 400)), `${lang}.example lines`);
  }
  add(DEVANAGARI.test(u.hi?.idea || ""), "hi.idea must be in Hindi");
  add(
    JSON.stringify(numbers2((u.en?.example || []).join(" "))) === JSON.stringify(numbers2((u.hi?.example || []).join(" "))),
    "example numbers differ between English and Hindi"
  );
  const qs = u.questions;
  add(Array.isArray(qs) && qs.length >= 1 && qs.length <= 40, "between 1 and 40 questions");
  const ids = /* @__PURE__ */ new Set();
  for (const [n, q] of (Array.isArray(qs) ? qs : []).entries()) {
    const at = `question ${n + 1}`;
    add(/^[A-Za-z0-9_-]{2,80}$/.test(q.id || "") && !ids.has(q.id), `${at}: id missing or duplicated`);
    ids.add(q.id);
    const size = q.en?.options?.length;
    add(Number.isInteger(size) && size >= 2 && size <= 6, `${at}: 2 to 6 options`);
    add(Number.isInteger(q.answer) && q.answer >= 0 && q.answer < size, `${at}: answer index`);
    for (const lang of LANGS) {
      const w = q[lang] || {};
      add(filled(w.stem, 2500), `${at}: ${lang}.stem`);
      add(filled(w.why, 2e3), `${at}: ${lang}.why`);
      add(filled(w.alternate, 1200), `${at}: ${lang}.alternate`);
      add(filled(w.hint, 1200), `${at}: ${lang}.hint`);
      add(
        Array.isArray(w.options) && w.options.length === size && w.options.every((o) => filled(o, 300)),
        `${at}: ${lang}.options`
      );
      add(new Set((w.options || []).map((o) => String(o).trim().toLowerCase())).size === size, `${at}: ${lang} options repeat`);
    }
    for (let i = 0; i < (size || 0); i++) {
      add(
        JSON.stringify(numbers2(q.en.options[i])) === JSON.stringify(numbers2(q.hi?.options?.[i] ?? "")),
        `${at}: option ${i + 1} numbers differ between languages`
      );
    }
    add(
      JSON.stringify(numbers2(q.en?.stem || "")) === JSON.stringify(numbers2(q.hi?.stem || "")),
      `${at}: stem numbers differ between languages`
    );
    if (q.visual) {
      const v = q.visual;
      add(["bar", "table", "pie", "line"].includes(v.type), `${at}: visual type`);
      add(
        Array.isArray(v.values) && v.values.length >= 1 && v.values.length <= 12 && v.values.every((x) => typeof x === "number"),
        `${at}: visual values`
      );
      add(
        Array.isArray(v.en) && Array.isArray(v.hi) && v.en.length === v.values.length && v.hi.length === v.values.length,
        `${at}: visual labels`
      );
    }
  }
  checkExtras(u, add);
  checkConcept(u, add);
  checkDay(u, add);
  return p;
}
var sameNums = (a, b) => JSON.stringify(numbers2(a ?? "")) === JSON.stringify(numbers2(b ?? ""));
var both = (x, f) => LANGS.every((l) => f(x?.[l], l));
var items = (v, lo, hi) => Array.isArray(v) && v.length >= lo && v.length <= hi;
function checkConcept(u, add) {
  const qs = Array.isArray(u.questions) ? u.questions : [];
  qs.forEach((q, i) => {
    if (q.level != null) add([1, 2, 3].includes(q.level), `question ${i + 1}: level must be 1, 2 or 3`);
  });
  if (u.concept == null) {
    add(u.worked == null, "worked examples need a concept");
    return;
  }
  const c = u.concept;
  add(typeof c === "object", "concept must be an object");
  add(LANGS.every((l) => (u[l]?.idea || "").length >= 300), "concept: the explanation (idea) needs at least 300 characters");
  add(both(c, (w2) => filled(w2?.why, 700) && w2.why.length >= 80), "concept.why: 80 to 700 characters in both languages");
  add(DEVANAGARI.test(c.hi?.why || ""), "concept.hi.why must be in Hindi");
  const pairs = (key, lo, hi) => {
    add(
      both(c, (w2) => items(w2?.[key], lo, hi) && w2[key].every((e) => filled(e?.text, 400) && filled(e?.note, 500))),
      `concept.${key}: ${lo} to ${hi} items, each with text and note, in both languages`
    );
    add(c.en?.[key]?.length === c.hi?.[key]?.length, `concept.${key}: English and Hindi have different counts`);
    (c.en?.[key] || []).forEach((e, i) => add(sameNums(e?.text, c.hi?.[key]?.[i]?.text), `concept.${key} ${i + 1}: numbers differ between languages`));
  };
  pairs("examples", 3, 5);
  if (c.en?.exceptions != null || c.hi?.exceptions != null) pairs("exceptions", 0, 3);
  if (c.picture != null) checkPicture(c.picture, add);
  const w = u.worked;
  add(items(w, 4, 7), "worked: 4 to 7 worked examples");
  (Array.isArray(w) ? w : []).forEach((x, i) => {
    const at = `worked ${i + 1}`;
    add(
      both(x, (s) => filled(s?.problem, 600) && filled(s?.answer, 400) && items(s?.steps, 1, 6) && s.steps.every((t) => filled(t, 400))),
      `${at}: problem, 1 to 6 steps and answer in both languages`
    );
    add(x?.en?.steps?.length === x?.hi?.steps?.length, `${at}: English and Hindi have different step counts`);
    add(
      sameNums([x?.en?.problem, ...x?.en?.steps || [], x?.en?.answer].join(" "), [x?.hi?.problem, ...x?.hi?.steps || [], x?.hi?.answer].join(" ")),
      `${at}: numbers differ between languages`
    );
  });
  add(qs.length >= 5, "a concept lesson needs at least 5 questions");
  add(qs.every((q) => [1, 2, 3].includes(q.level)), "every question needs a level (1 easy, 2 medium, 3 hard)");
  add(qs.some((q) => q.level === 1) && qs.some((q) => q.level === 3), "questions need at least one easy (1) and one hard (3)");
}
function checkPicture(pic, add) {
  const t = pic.type;
  add(["parts", "flow", "compare"].includes(t), "picture type must be parts, flow or compare");
  add(both(pic, (w) => filled(w?.caption, 200)), "picture caption in both languages");
  if (t === "parts") {
    add(both(pic, (w) => items(w?.parts, 2, 6) && w.parts.every((x) => filled(x?.text, 80) && filled(x?.tag, 60))), "picture: 2 to 6 parts with text and tag");
    add(pic.en?.parts?.length === pic.hi?.parts?.length, "picture: part counts differ between languages");
  } else if (t === "flow") {
    add(both(pic, (w) => items(w?.steps, 2, 6) && w.steps.every((x) => filled(x, 200))), "picture: 2 to 6 steps");
    add(pic.en?.steps?.length === pic.hi?.steps?.length, "picture: step counts differ between languages");
  } else if (t === "compare") {
    add(
      both(pic, (w) => ["left", "right"].every((k) => filled(w?.[k]?.title, 60) && items(w?.[k]?.items, 1, 5) && w[k].items.every((x) => filled(x, 200)))),
      "picture: left and right each need a title and 1 to 5 items"
    );
    add(["left", "right"].every((k) => pic.en?.[k]?.items?.length === pic.hi?.[k]?.items?.length), "picture: item counts differ between languages");
  }
}
function pairOk(x, keys, max = 600) {
  return x && LANGS.every((l) => keys.every((k) => filled(x[l]?.[k], max)));
}
function checkExtras(u, add) {
  if (u.video != null) {
    add(typeof u.video === "object", "video must be an object");
    for (const [lang, v] of Object.entries(u.video || {})) {
      add(LANGS.includes(lang), "video language");
      add(v && /^[A-Za-z0-9_-]{11}$/.test(v.id || ""), `video.${lang}.id must be an 11-character YouTube id`);
      add(filled(v?.title, 200), `video.${lang}.title`);
    }
  }
  if (u.tricks != null) {
    add(Array.isArray(u.tricks) && u.tricks.length <= 4, "up to 4 tricks");
    (u.tricks || []).forEach((t, i) => {
      add(pairOk(t, ["name", "steps", "why", "fails"]), `trick ${i + 1}: name, steps, why and when-it-fails in both languages`);
      add(JSON.stringify(numbers2(t.en?.steps ?? "")) === JSON.stringify(numbers2(t.hi?.steps ?? "")), `trick ${i + 1}: numbers differ between languages`);
    });
  }
  if (u.summary != null) {
    add(LANGS.every((l) => Array.isArray(u.summary[l]) && u.summary[l].length >= 2 && u.summary[l].length <= 6 && u.summary[l].every((s) => filled(s, 300))), "summary needs 2-6 points in both languages");
    add(u.summary.en?.length === u.summary.hi?.length, "summary point counts differ");
  }
  if (u.cards != null) {
    add(Array.isArray(u.cards) && u.cards.length >= 3 && u.cards.length <= 12, "flashcards: 3 to 12");
    (u.cards || []).forEach((c, i) => add(pairOk(c, ["front", "back"], 300), `flashcard ${i + 1}: front and back in both languages`));
  }
  if (u.pairs != null) {
    add(Array.isArray(u.pairs) && u.pairs.length >= 3 && u.pairs.length <= 6, "match game: 3 to 6 pairs");
    (u.pairs || []).forEach((c, i) => add(pairOk(c, ["left", "right"], 120), `match pair ${i + 1}: both sides in both languages`));
    const lefts = (u.pairs || []).map((x) => String(x.en?.right).trim().toLowerCase());
    add(new Set(lefts).size === lefts.length, "match game answers repeat");
  }
  if (u.truths != null) {
    add(Array.isArray(u.truths) && u.truths.length >= 3 && u.truths.length <= 10, "true/false sprint: 3 to 10 statements");
    (u.truths || []).forEach((c, i) => {
      add(typeof c.answer === "boolean" && pairOk(c, ["statement", "why"], 300), `true/false ${i + 1}: statement, answer and why`);
      add(JSON.stringify(numbers2(c.en?.statement ?? "")) === JSON.stringify(numbers2(c.hi?.statement ?? "")), `true/false ${i + 1}: numbers differ`);
    });
  }
}
function checkDay(u, add) {
  if (u.day != null) {
    const d = u.day;
    add(/^[a-z0-9][a-z0-9-]{2,40}$/.test(d.pack || ""), "day.pack id");
    add(Number.isInteger(d.n) && Number.isInteger(d.of) && d.of >= 1 && d.of <= 14 && d.n >= 1 && d.n <= d.of, "day number");
    add(Number.isInteger(d.minutes) && d.minutes >= 5 && d.minutes <= 120, "day minutes");
    add(LANGS.every((l) => filled(d[l], 120)), "day pack title in both languages");
  }
  if (u.activity == null) return;
  const a = u.activity, b = a.board || {};
  const num = (x) => typeof x === "number" && Number.isFinite(x);
  add(a.type === "place" && a.v === 1, "activity type");
  add(LANGS.every((l) => filled(a[l], 120) && filled(b[l], 200)), "activity title and board note in both languages");
  const map = b.kind === "map";
  add(map || b.kind === "scale", "activity board kind");
  const r = Array.isArray(b.bounds) ? b.bounds : [];
  add(r.length === (map ? 4 : 2) && r.every(num) && (map ? r[0] < r[2] && r[1] < r[3] : r[0] < r[1]), "activity bounds");
  if (map) add(Array.isArray(b.outline) && b.outline.length >= 3 && b.outline.length <= 400 && b.outline.every((p) => Array.isArray(p) && p.length === 2 && p.every(num)), "activity outline");
  else add(Array.isArray(b.ticks) && b.ticks.length >= 2 && b.ticks.length <= 12 && b.ticks.every(num), "activity ticks");
  const t = Array.isArray(a.targets) ? a.targets : [];
  add(t.length >= 3 && t.length <= 8 && new Set(t.map((x) => x?.id)).size === t.length, "activity: 3 to 8 different places");
  for (const x of t) {
    add(
      num(x?.x) && num(x?.y) && (map ? x.x >= r[0] && x.x <= r[2] && x.y >= r[1] && x.y <= r[3] : x.x >= r[0] && x.x <= r[1]),
      `activity place ${x?.id}: outside the board`
    );
    add(LANGS.every((l) => filled(x?.[l]?.label, 60) && filled(x?.[l]?.clue, 160)), `activity place ${x?.id}: label and clue in both languages`);
  }
}

// cloud/src/gen/pipeline.js
var STAGES = ["plan", ...Array.from({ length: DAYS }, (_, i) => `day${i + 1}`), "final", "done"];
var packId = (job2) => newPackId(packTail(job2.chapter, job2.title_en), job2.created * 1e3);
function checkDay2(job2, d, earlier2, board) {
  const r = buildPack({
    id: packId(job2),
    days: [...earlier2, d],
    pages: job2.pages,
    subject: job2.subject,
    chapter: job2.chapter,
    title: [job2.title_en, job2.title_hi],
    source: job2.source,
    rights: job2.rights,
    board
  });
  const row = r.report.find((x) => x.day === d.day);
  let problems = row.problems;
  if (!problems.length) problems = checkUnit(r.units.find((u) => u.day.n === d.day));
  return { problems, look: row.look, minutes: row.minutes };
}

// cloud/public/admin/india.json
var india_default = {
  kind: "map",
  bounds: [68, 6, 98, 38],
  note: ["Simplified study sketch. Not to scale, islands not shown, not an official boundary map.", "\u0938\u0930\u0932 \u0905\u0927\u094D\u092F\u092F\u0928 \u0930\u0947\u0916\u093E\u091A\u093F\u0924\u094D\u0930\u0964 \u092A\u0948\u092E\u093E\u0928\u0947 \u092A\u0930 \u0928\u0939\u0940\u0902, \u0926\u094D\u0935\u0940\u092A \u0928\u0939\u0940\u0902 \u0926\u093F\u0916\u093E\u090F \u0917\u090F, \u092F\u0939 \u0906\u0927\u093F\u0915\u093E\u0930\u093F\u0915 \u0938\u0940\u092E\u093E-\u092E\u093E\u0928\u091A\u093F\u0924\u094D\u0930 \u0928\u0939\u0940\u0902 \u0939\u0948\u0964"],
  outline: [[72.6, 36.4], [73.8, 36.9], [74.9, 37], [76, 36.2], [77.8, 35.5], [79.5, 35.8], [80.3, 35.4], [79.8, 34.3], [78.8, 33.5], [79.2, 32.6], [78.5, 32.1], [78.8, 31.3], [79.8, 30.8], [81, 30.2], [80.2, 29.3], [80.1, 28.8], [81.9, 27.9], [83.3, 27.4], [84.6, 27.1], [85.9, 26.6], [88.1, 26.4], [88.1, 27.9], [88.8, 28.1], [88.9, 27.3], [89.7, 26.8], [92.1, 26.9], [91.7, 27.8], [92.6, 27.9], [94, 28.9], [96.2, 29.4], [97.3, 28.3], [97, 27.6], [95.2, 26.6], [94.6, 25.2], [94.2, 23.9], [93.3, 24], [93.1, 22.2], [92.6, 22], [92.3, 23.7], [91.6, 22.95], [91.2, 23.7], [92.2, 24.5], [92.4, 25], [89.9, 25.3], [89.8, 26], [88.5, 26.5], [88.1, 25.8], [88.9, 25.2], [88.1, 24.6], [88.7, 24], [88.9, 23], [89, 21.7], [87.9, 21.7], [87, 21.4], [86.9, 20.7], [86.4, 19.95], [85.2, 19.4], [84.1, 18.3], [82.3, 16.8], [81.3, 16.3], [80.3, 15.7], [80.1, 15], [80.3, 13.5], [79.9, 12], [79.8, 10.3], [79, 9.4], [78.2, 8.8], [77.5, 8.1], [76.6, 8.9], [76.2, 10], [75.5, 11.7], [74.8, 12.9], [74.4, 14.5], [73.6, 15.7], [73, 17.5], [72.75, 18.9], [72.7, 20.5], [72.7, 21.6], [72.1, 21.1], [70.9, 20.7], [69, 22.2], [70.4, 22.9], [69, 22.8], [68.2, 23.6], [68.8, 24.3], [71, 24.4], [70.1, 25.7], [69.6, 27], [70.4, 28], [71.9, 28], [73, 29.1], [73.9, 30], [74.6, 31.1], [75.3, 32.2], [74, 33], [73.6, 33.4], [73.5, 34.5], [73, 35.5]]
};

// tools/colab/check-entry.mjs
var [jobFile, dayFile, earlierFile] = process.argv.slice(2);
var read = (f) => JSON.parse(readFileSync(f, "utf8"));
var job = read(jobFile);
var day = read(dayFile);
var earlier = earlierFile ? read(earlierFile) : [];
process.stdout.write(JSON.stringify(checkDay2(job, day, earlier, india_default)));
