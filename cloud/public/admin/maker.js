// Create page: choose a topic -> copy the prompt -> bring back the AI tool's replies -> check -> push to the app.
// The PDF is read inside this browser. Only "Write the days automatically" sends its text out: to this server,
// which passes it to the AI services set up there (Gemini, then Workers AI). The finished days still go through Check and Push.
import { DAYS, buildPack, fixRequest, makePrompt, newPackId, packTail, readDays } from './weekpack.js';

const KEY = 'zeu-maker';
const blank = () => ({ subject: '', chapter: '', concepts: [], pages: '', days: [], titleEn: '', titleHi: '', rights: '', genJob: '' });
const STAGE_NAMES = { plan: 'Plan', final: 'Final check', done: 'Done' };
const stageName = (s) => STAGE_NAMES[s] || s.replace('day', 'Day ');
let work = blank(), pdf = null, result = null, syllabus = null, board = null;
try { work = { ...blank(), ...JSON.parse(localStorage.getItem(KEY) || '{}') }; } catch { /* start empty */ }
const keep = () => { try { localStorage.setItem(KEY, JSON.stringify(work)); } catch { /* private window: works until the page closes */ } };
const getJson = async (f) => { const r = await fetch('/admin/' + f); if (!r.ok) throw new Error('Could not load ' + f); return r.json(); };

async function readPdf(file, onPage) {
  const lib = await import('./pdfjs/pdf.min.mjs');
  lib.GlobalWorkerOptions.workerSrc = '/admin/pdfjs/pdf.worker.min.mjs';
  const task = lib.getDocument({ data: await file.arrayBuffer(), isEvalSupported: false });
  const doc = await task.promise;
  const pages = [];
  for (let i = 1; i <= doc.numPages; i++) {
    const c = await (await doc.getPage(i)).getTextContent();
    pages.push(c.items.map((x) => (x.str ?? '') + (x.hasEOL ? '\n' : '')).join(''));
    if (i % 10 === 0) onPage(i, doc.numPages);
  }
  await task.destroy();
  return { name: file.name, pages };
}

export async function renderMaker({ h, api, act, toast, state, contentShell }) {
  syllabus ||= await getJson('syllabus.json');
  board ||= await getJson('india.json');
  const cat = state.catalog;
  const field = (label, el) => h('label', { class: 'field' }, h('span', {}, label), el);
  const changed = () => { result = null; keep(); drawResult(); };

  // ----- 1. prompt
  const subject = h('select', {}, h('option', { value: '' }, 'Choose'), cat.subjects.map((s) => h('option', { value: s.id, selected: s.id === work.subject }, s.en)));
  const chapter = h('select', {});
  const concepts = h('div', { class: 'stack' });
  const pagesIn = h('input', { value: work.pages, placeholder: 'All, or for example 12-40' });
  const prompt = h('textarea', { rows: 10, readonly: true, 'aria-label': 'Prompt' });
  const promptBox = h('div', { class: 'stack' });
  const topic = () => cat.chapters.find((c) => c.id === work.chapter);
  function drawPrompt() {
    const t = topic();
    if (!t) { promptBox.replaceChildren(); return; }
    prompt.value = makePrompt({ subject: cat.subjects.find((s) => s.id === t.subject).en, topic: t.en, concepts: work.concepts, pages: work.pages });
    if (promptBox.firstChild) return;
    promptBox.append(h('div', { class: 'row' }, h('button', { class: 'btn p', type: 'button', onclick: async () => {
      try { await navigator.clipboard.writeText(prompt.value); toast('Prompt copied'); } catch { prompt.closest('details').open = true; prompt.select(); toast('Press Ctrl+C to copy'); }
    } }, 'Copy prompt')), h('details', {}, h('summary', {}, 'Show prompt'), prompt),
      h('p', { class: 'small muted' }, 'Give the PDF and this prompt to any AI tool. It sends a plan first. Then write “Day 1”, “Day 2” and so on.'));
  }
  function drawConcepts() {
    const all = syllabus[work.chapter] || [];
    concepts.replaceChildren(...(all.length ? [h('details', { open: work.concepts.length > 0 }, h('summary', {}, 'Choose what to cover (optional)'),
      h('div', { class: 'row' }, all.map((c) => {
        const box = h('input', { type: 'checkbox', checked: work.concepts.includes(c) });
        const chip = h('label', { class: 'chip' + (box.checked ? ' on' : '') }, box, c);
        box.onchange = () => { chip.classList.toggle('on', box.checked); work.concepts = all.filter((x) => (x === c ? box.checked : work.concepts.includes(x))); keep(); drawPrompt(); };
        return chip;
      })))] : []));
  }
  const fillChapters = () => chapter.replaceChildren(h('option', { value: '' }, 'Choose'),
    ...cat.chapters.filter((c) => c.subject === subject.value).map((c) => h('option', { value: c.id, selected: c.id === work.chapter }, c.en)));
  subject.onchange = () => { work.subject = subject.value; work.chapter = ''; work.concepts = []; fillChapters(); drawConcepts(); drawPrompt(); changed(); };
  chapter.onchange = () => {
    work.chapter = chapter.value; work.concepts = [];
    work.titleEn = titleEn.value = topic()?.en || ''; work.titleHi = titleHi.value = topic()?.hi || '';
    drawConcepts(); drawPrompt(); changed();
  };
  pagesIn.oninput = () => { work.pages = pagesIn.value; keep(); drawPrompt(); };

  // ----- 2. files
  const pdfNote = h('p', { class: 'small muted', role: 'status' }, pdf ? `${pdf.name}: ${pdf.pages.length} pages read` : 'Used here to check every quote. It is not uploaded.');
  const pdfIn = h('input', { type: 'file', accept: 'application/pdf,.pdf', onchange: async () => {
    const f = pdfIn.files[0];
    if (!f) return;
    pdfNote.textContent = 'Reading the PDF…'; pdf = null; changed();
    try {
      const got = await readPdf(f, (i, n) => { pdfNote.textContent = `Reading page ${i} of ${n}…`; });
      const empty = got.pages.filter((p) => p.trim().length < 40).length;
      if (empty === got.pages.length) { pdfNote.textContent = 'This PDF has only pictures of pages, so quotes cannot be checked. Use a PDF with selectable text.'; return; }
      pdf = got;
      pdfNote.textContent = `${got.name}: ${got.pages.length} pages read${empty ? `, ${empty} without text` : ''}`;
    } catch (e) { pdfNote.textContent = e?.name === 'PasswordException' ? 'This PDF is locked with a password.' : `This PDF could not be read (${e?.message || e}).`; }
    changed();
  } });
  const dayRow = h('div', { class: 'row' });
  const drawDays = () => dayRow.replaceChildren(...[...Array(DAYS).keys()].map((i) => {
    const have = work.days.some((d) => d.day === i + 1);
    return h('span', { class: 'pill ' + (have ? 'ok' : 'grey') }, `Day ${i + 1}${have ? ' ✓' : ''}`);
  }), work.days.length ? h('button', { class: 'btn t', type: 'button', onclick: () => { if (confirm('Remove all added days?')) { work.days = []; drawDays(); changed(); } } }, 'Clear') : '');
  const readNote = h('div', { role: 'status' });
  function add(text, name) {
    const r = readDays(text, name);
    for (const d of r.days) work.days = [...work.days.filter((x) => x.day !== d.day), d].sort((a, b) => a.day - b.day);
    return r;
  }
  function added(results) {
    const errors = results.flatMap((r) => r.errors), n = results.flatMap((r) => r.days).map((d) => d.day);
    readNote.replaceChildren(errors.length ? h('div', { class: 'problems' }, h('ul', {}, errors.map((e) => h('li', {}, e)))) : '');
    if (n.length) toast('Added day ' + [...new Set(n)].sort().join(', '));
    drawDays(); changed();
  }
  const jsonIn = h('input', { type: 'file', multiple: true, accept: '.json,.txt,application/json,text/plain', onchange: async () => {
    const files = [...jsonIn.files];
    added(await Promise.all(files.map(async (f) => add(await f.text(), f.name))));
    jsonIn.value = '';
  } });
  const paste = h('textarea', { rows: 3, placeholder: 'Paste the AI tool’s reply' });
  const pasteBox = h('details', {}, h('summary', {}, 'Or paste a reply'), h('div', { class: 'stack' }, paste,
    h('button', { class: 'btn s', type: 'button', onclick: () => { if (!paste.value.trim()) return; const r = add(paste.value, 'This reply'); if (r.days.length) paste.value = ''; added([r]); } }, 'Add')));

  // ----- 2b. automatic: the server writes the seven days with outside AI services
  const auto = h('div', { class: 'stack', role: 'status' });
  let watching = 0;
  async function startAuto() {
    const missing = [[work.chapter, 'Choose the subject and topic'], [pdf, 'Add the PDF'],
      [work.titleEn.trim() && work.titleHi.trim(), 'Give the pack a name in both languages (step 3)'], [work.rights, 'Say where the PDF is from (step 3)']].find(([ok]) => !ok);
    if (missing) { toast(missing[1]); return; }
    if (!confirm('The text of this PDF will be sent to Google Gemini and, if Gemini is busy, to Cloudflare Workers AI. Nothing reaches students until you check and push. Continue?')) return;
    const r = await api('gen/jobs', { subject: topic().subject, chapter: work.chapter, titleEn: work.titleEn.trim(), titleHi: work.titleHi.trim(),
      rights: work.rights, pages: work.pages, concepts: work.concepts, pdf: { name: pdf.name, pages: pdf.pages } });
    work.genJob = r.id; work.genBg = r.background; keep();
    follow(r.background);
  }
  /** Shows the job and refreshes it. Without background runs (local test server) this page runs the stages itself. */
  async function follow(background = true) {
    const me = ++watching;
    while (me === watching && work.genJob && document.body.contains(auto)) {
      let j;
      try {
        j = background ? await api('gen/jobs/' + work.genJob) : await api(`gen/jobs/${work.genJob}/step`, {});
      } catch (e) {
        if (/Not found/.test(e.message)) { work.genJob = ''; keep(); auto.replaceChildren(); return; }
        if (!background && /already running/.test(e.message)) { await new Promise((ok) => setTimeout(ok, 5000)); continue; }
        auto.replaceChildren(h('p', { class: 'problems' }, e.message)); return;
      }
      drawAuto(j);
      if (['ready', 'cancelled', 'failed'].includes(j.status)) return;
      if (background || j.waiting) await new Promise((ok) => setTimeout(ok, background ? 6000 : 60000));
    }
  }
  function drawAuto(j) {
    const at = (s) => ['plan', 'day1', 'day2', 'day3', 'day4', 'day5', 'day6', 'day7', 'final', 'done'].indexOf(s);
    const row = j.report.reduce((m, r) => ({ ...m, ['day' + r.day]: r }), {});
    const pills = ['plan', 'day1', 'day2', 'day3', 'day4', 'day5', 'day6', 'day7', 'final'].map((s) => {
      const done = at(j.stage) > at(s), r = row[s];
      const cls = !done ? (s === j.stage && j.status === 'running' ? 'acc' : 'grey') : r && r.problems.length ? 'warn' : 'ok';
      return h('span', { class: 'pill ' + cls, title: r ? `${r.provider || ''} · ${r.tries} tries${r.problems.length ? ' · ' + r.problems.length + ' to fix' : ''}` : '' },
        stageName(s) + (done ? (r && r.problems.length ? ' !' : ' ✓') : s === j.stage && j.status === 'running' ? '…' : ''));
    });
    const head = j.status === 'ready' ? 'The seven days are written.' : j.status === 'cancelled' ? 'Stopped.' : j.status === 'failed' ? 'This run stopped with an error.'
      : j.error ? 'Waiting: the AI services are busy or out of free quota. It tries again by itself.' : `Writing: ${stageName(j.stage)}…`;
    const last = j.log?.filter((l) => l.ok).at(-1);
    auto.replaceChildren(h('p', {}, h('b', {}, head), last ? h('span', { class: 'small muted' }, ` · last answer from ${last.provider}`) : ''),
      h('div', { class: 'row' }, pills),
      j.error ? h('p', { class: 'small muted' }, j.error) : '',
      h('div', { class: 'row' },
        j.status === 'ready' ? h('button', { class: 'btn p', type: 'button', onclick: () => act(async () => {
          work.days = j.days; work.genJob = ''; keep(); drawDays(); changed(); auto.replaceChildren();
          toast(`Added ${j.days.length} days. Checking…`); await check();
        }) }, 'Use these days') : '',
        ['queued', 'running'].includes(j.status) ? h('button', { class: 'btn t', type: 'button', onclick: () => act(async () => {
          if (!confirm('Stop writing this pack?')) return; drawAuto(await api(`gen/jobs/${work.genJob}/cancel`, {}));
        }) }, 'Stop') : '',
        ['cancelled', 'failed', 'ready'].includes(j.status) ? h('button', { class: 'btn t', type: 'button', onclick: () => { watching++; work.genJob = ''; keep(); auto.replaceChildren(); } }, 'Close') : ''));
  }
  const testOut = h('div', { class: 'small', role: 'status' });
  const autoBox = h('details', { open: Boolean(work.genJob) }, h('summary', {}, 'Or let ZeuStudy write the days'),
    h('div', { class: 'stack' },
      h('p', { class: 'small muted' }, 'Sends the PDF text to the AI services set up on the server, writes all seven days and checks them. It runs on the server, so you can close this page. Choose fewer pages for a long PDF.'),
      h('div', { class: 'row' }, h('button', { class: 'btn s', type: 'button', onclick: () => act(startAuto) }, 'Write the days automatically'),
        h('button', { class: 'btn t', type: 'button', onclick: () => act(async () => {
          testOut.textContent = 'Testing…';
          const r = await api('gen/test', {});
          testOut.replaceChildren(h('ul', {}, r.map((p) => h('li', {}, h('span', { class: 'pill ' + (p.ok ? 'ok' : p.ready ? 'bad' : 'grey') }, p.name), ' ',
            p.ok ? `works (${p.model}, ${(p.ms / 1000).toFixed(1)} s)` : p.note,
            p.models?.length ? h('div', { class: 'small muted' }, 'Models this key can use: ' + p.models.join(', ')) : ''))));
        }) }, 'Test AI services')),
      testOut, auto));

  // ----- 3. check and push
  const titleEn = h('input', { value: work.titleEn, maxlength: 60, oninput: () => { work.titleEn = titleEn.value; changed(); } });
  const titleHi = h('input', { value: work.titleHi, maxlength: 60, lang: 'hi', oninput: () => { work.titleHi = titleHi.value; changed(); } });
  const rights = h('select', { onchange: () => { work.rights = rights.value; changed(); } }, [['', 'Choose'], ['own', 'Made by me'], ['open', 'Open licence'], ['licensed', 'I have permission'], ['reference', 'Bought, for reference only']]
    .map(([v, t]) => h('option', { value: v, selected: v === work.rights }, t)));
  const out = h('div', { class: 'stack' });

  async function check() {
    const missing = [[work.chapter, 'Choose the subject and topic'], [pdf, 'Add the PDF'], [work.days.length, 'Add the day files'],
      [work.titleEn.trim() && work.titleHi.trim(), 'Give the pack a name in both languages'], [work.rights, 'Say where the PDF is from']].find(([ok]) => !ok);
    if (missing) { toast(missing[1]); return; }
    out.replaceChildren(h('p', { class: 'muted' }, 'Checking…'));
    // Same topic and name as a pack already pushed: this one replaces it. Otherwise it goes after the packs before it.
    const tail = packTail(work.chapter, work.titleEn);
    const old = (await api(`units?chapter=${work.chapter}&q=${tail}`)).map((u) => u.id.match(/(p[0-9a-z]{5}-.+)-d\d$/)?.[1]).find((x) => x?.endsWith(tail));
    const r = buildPack({ id: old || newPackId(tail), days: work.days, pages: pdf.pages, subject: topic().subject, chapter: work.chapter, title: [work.titleEn.trim(), work.titleHi.trim()],
      source: pdf.name.replace(/\.pdf$/i, '').slice(0, 80), rights: work.rights, board });
    for (const u of r.units) { // the server's own gate, so a pack that passes here is not refused later
      const row = r.report.find((x) => x.day === u.day.n);
      if (!row.problems.length) row.problems = (await api('units/check', { unit: u })).problems;
    }
    result = { ...r, replaces: Boolean(old) };
    drawResult();
  }

  function preview(u) {
    const side = (l) => h('div', { class: 'stack', lang: l }, h('b', {}, u[l].title), u[l].idea.split(/\n+/).map((p) => h('p', {}, p)),
      h('b', {}, l === 'en' ? 'Example' : 'उदाहरण'), u[l].example.map((x) => h('p', {}, x)),
      h('b', {}, l === 'en' ? 'Quiz' : 'प्रश्न'), h('ol', {}, u.questions.map((q) => h('li', {}, q[l].stem, h('br'), h('b', {}, q[l].options[q.answer]),
        h('div', { class: 'small muted' }, q[l].options.filter((_, i) => i !== q.answer).join(' · ')), h('div', { class: 'small' }, q[l].why)))),
      h('b', {}, l === 'en' ? 'Flashcards' : 'फ़्लैशकार्ड'), h('ul', {}, u.cards.map((c) => h('li', {}, `${c[l].front}: ${c[l].back}`))),
      h('b', {}, l === 'en' ? 'True or false' : 'सही या ग़लत'), h('ul', {}, u.truths.map((t) => h('li', {}, t[l].statement, ' ', h('b', {}, l === 'en' ? (t.answer ? 'True' : 'False') : (t.answer ? 'सही' : 'ग़लत')), h('div', { class: 'small' }, t[l].why)))),
      u.tricks.map((t) => h('p', {}, h('b', {}, t[l].name + ': '), t[l].steps)),
      u.activity ? h('p', {}, h('b', {}, u.activity[l] + ': '), u.activity.targets.map((t) => `${t[l].label} (${u.activity.board.kind === 'map' ? t.y + ' N, ' + t.x + ' E' : t.x})`).join(', ')) : null);
    return h('div', { class: 'two' }, side('en'), side('hi'));
  }

  function drawResult() {
    if (!result) { out.replaceChildren(); return; }
    const bad = result.report.filter((r) => r.problems.length);
    const rows = result.report.map((r) => {
      const u = result.units.find((x) => x.day.n === r.day);
      const gone = r.problems[0] === 'missing';
      return h('details', { class: 'qbox', open: r.problems.length > 0 && !gone },
        h('summary', {}, h('span', { class: 'pill ' + (r.problems.length ? 'bad' : 'ok') }, gone ? 'Missing' : r.problems.length ? `${r.problems.length} to fix` : 'Passed'), ' ',
          `Day ${r.day}${r.title ? ': ' + r.title : ''}${r.minutes ? ` · about ${r.minutes} min` : ''}`),
        h('div', { class: 'stack' },
          r.problems.length && !gone ? [h('div', { class: 'problems' }, h('ul', {}, r.problems.map((p) => h('li', {}, p)))),
            h('button', { class: 'btn s', type: 'button', onclick: async () => { await navigator.clipboard.writeText(fixRequest(r.day, r.problems)); toast('Copied. Paste it in the AI tool.'); } }, 'Copy fix request')] : null,
          r.look.length ? h('p', { class: 'small muted' }, 'Please look: ' + r.look.join('; ')) : null,
          u && !r.problems.length ? preview(u) : null));
    });
    const box = [];
    if (!bad.length) {
      const ok = h('input', { type: 'checkbox' });
      const go = h('button', { class: 'btn p', type: 'button', disabled: true, onclick: push }, 'Push to app');
      ok.onchange = () => { go.disabled = !ok.checked; };
      box.push(h('label', { class: 'row' }, h('span', { style: 'width:24px' }, ok), 'I have read all seven days'), go);
    }
    out.replaceChildren(h('p', {}, h('b', {}, bad.length ? `${DAYS - bad.length} of ${DAYS} days passed` : 'All seven days passed'),
      ` · ${result.quotes} quotes found in the PDF${result.moved ? `, ${result.moved} page numbers corrected` : ''}`),
      result.replaces ? h('p', { class: 'problems' }, 'You already pushed a pack with this name. Pushing replaces it. To add a new pack, change the name and check again.') : '', ...rows, ...box,
      result.units.length ? testBox() : '');
  }

  // ---- test on a phone: the days that are written so far, as a separate "TEST" pack, removed with one tap ----
  const TEST_KEY = 'zeu-test-units';
  const testUnits = () => { try { return JSON.parse(localStorage.getItem(TEST_KEY) || '[]'); } catch { return []; } };
  function testBox() {
    const who = h('p', { class: 'small muted' }, 'Checking which phones are signed in…');
    api('overview').then((o) => {
      const on = o.learners.filter((l) => l.active && l.enrolled).map((l) => l.name);
      who.textContent = on.length ? `Every phone signed in now gets it: ${on.join(', ')}.` : 'No phone is signed in yet.';
    }).catch(() => { who.textContent = ''; });
    const days = result.units.map((u) => u.day.n).join(', ');
    const left = testUnits();
    return h('div', { class: 'card stack' }, h('h3', {}, 'Test on your phone'),
      h('p', { class: 'small' }, `Sends Day ${days} now as a separate pack named “TEST · ${work.titleEn.trim()}”, even with problems still to fix, so you can see it in the app. The real pack is not touched.`), who,
      h('div', { class: 'row' },
        h('button', { class: 'btn s', type: 'button', onclick: (e) => act(() => testPush(e.target)) }, 'Send test to phone'),
        left.length ? h('button', { class: 'btn d', type: 'button', onclick: (e) => act(() => testRemove(e.target)) }, `Remove the test pack (${left.length} day${left.length > 1 ? 's' : ''})`) : ''));
  }
  async function testPush(button) {
    button.disabled = true; button.textContent = 'Sending…';
    try {
      const tail = packTail(work.chapter, work.titleEn);
      const r = buildPack({ id: `ptest0-${tail}`.slice(0, 40), days: work.days, pages: pdf.pages, subject: topic().subject, chapter: work.chapter,
        title: ['TEST · ' + work.titleEn.trim(), 'TEST · ' + work.titleHi.trim()], source: pdf.name.replace(/\.pdf$/i, '').slice(0, 80), rights: work.rights, board });
      const sent = [], refused = [];
      for (const u of r.units) {
        // The server's own gate first: a day the app could not show is left out, and nothing of it is saved.
        const c = await api('units/check', { unit: u });
        if (c.problems.length) { refused.push(`Day ${u.day.n}: ${c.problems[0]}`); continue; }
        const s = await api('units', { unit: u, status: 'held' });
        if (s.problems.length) { refused.push(`Day ${u.day.n}: ${s.problems[0]}`); continue; }
        await api(`units/${u.id}/status`, { status: 'live' });
        sent.push(u.id);
      }
      if (!sent.length) throw new Error('No day could be sent. ' + refused.join('; '));
      localStorage.setItem(TEST_KEY, JSON.stringify([...new Set([...testUnits(), ...sent])]));
      const p = await api('publish', {});
      toast(`Test sent (content v${p.version}): ${sent.length} day${sent.length > 1 ? 's' : ''}. Open ZeuStudy on the phone.${refused.length ? ' Not sent: ' + refused.join('; ') : ''}`);
    } finally { drawResult(); }
  }
  async function testRemove(button) {
    button.disabled = true; button.textContent = 'Removing…';
    try {
      for (const id of testUnits()) await api(`units/${id}/status`, { status: 'withdrawn' });
      localStorage.removeItem(TEST_KEY);
      const p = await api('publish', {});
      toast(`Test pack removed (content v${p.version}). Phones drop it on their next sync.`);
    } finally { drawResult(); }
  }

  async function push(e) {
    const r = result, button = e.target;
    if (!confirm(`Push “${work.titleEn.trim()}” (7 days) to every student?${r.replaces ? ' It replaces the pack with the same name.' : ''}`)) return;
    button.disabled = true; button.textContent = 'Pushing…';
    try {
      await api('sources', { id: 'src-' + r.id, title: pdf.name.slice(0, 160), subject: topic().subject, rights: work.rights, pages: pdf.pages.length, note: 'Create page', trusted: false });
      // Save all seven first; nothing is approved or published unless every one is accepted.
      const before = Object.fromEntries((await api('units?subject=' + encodeURIComponent(topic().subject))).map((u) => [u.id, u.status]));
      for (const u of r.units) {
        const s = await api('units', { unit: u, status: before[u.id] === 'live' ? 'live' : 'held' });
        if (s.problems.length) throw new Error(`Day ${u.day.n}: ${s.problems[0]}`);
      }
      for (const u of r.units) await api(`units/${u.id}/status`, { status: 'live' });
      const p = await api('publish', {});
      state.me = await api('me');
      work = blank(); keep(); result = null; pdf = null;
      contentShell('create', h('div', { class: 'card stack' }, h('h2', {}, 'Pushed to the app'),
        h('p', {}, `Content v${p.version} is live. Each phone downloads it when ZeuStudy opens, or within about 15 minutes while online.`),
        h('div', { class: 'row' }, h('button', { class: 'btn p', type: 'button', onclick: () => renderMaker({ h, api, act, toast, state, contentShell }) }, 'Make the next pack'))));
    } catch (err) { toast(err.message); button.disabled = false; button.textContent = 'Push to app'; }
  }

  fillChapters(); drawConcepts(); drawPrompt(); drawDays(); drawResult();
  if (work.genJob) setTimeout(() => follow(work.genBg !== false), 0); // came back to the page: show the running job
  contentShell('create',
    h('div', { class: 'card stack' }, h('h2', {}, '1. Get the prompt'), h('div', { class: 'two' }, field('Subject', subject), field('Topic', chapter)), concepts, field('PDF pages to use', pagesIn), promptBox),
    h('div', { class: 'card stack' }, h('h2', {}, '2. Add the files'), field('The same PDF', pdfIn), pdfNote, field('Day files from the AI tool', jsonIn), dayRow, pasteBox, readNote, autoBox),
    h('div', { class: 'card stack' }, h('h2', {}, '3. Check and push'), h('div', { class: 'two' }, field('Pack name (English)', titleEn), field('Pack name (Hindi)', titleHi)),
      field('Where the PDF is from', rights), h('div', { class: 'row' }, h('button', { class: 'btn s', type: 'button', onclick: () => act(check) }, 'Check')), out));
}
