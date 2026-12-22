// Content → Upgrades: load improved versions of existing lessons (JSON files), review them, try them on your own phone,
// then approve. The live lesson stays as it is until you approve, so students never lose a lesson in between.
const TEST_KEY = 'zeu-test-upgrades';
const testIds = () => { try { return JSON.parse(localStorage.getItem(TEST_KEY) || '[]'); } catch { return []; } };
const testCopy = (u) => ({ ...structuredClone(u), id: `${u.id}-t`.slice(0, 80),
  en: { ...u.en, title: 'TEST · ' + u.en.title }, hi: { ...u.hi, title: 'TEST · ' + u.hi.title },
  questions: u.questions.map((q) => ({ ...q, id: `${q.id}-t`.slice(0, 80) })) });

export async function renderUpgrade({ h, api, act, toast, contentShell }) {
  let items = [];           // { unit, problems, current }
  const list = h('div', { class: 'stack' });
  const pick = h('input', { type: 'file', accept: '.json,application/json', multiple: true, style: 'display:none', onchange: () => load(pick.files) });

  async function load(files) {
    const units = [];
    for (const f of files) {
      try {
        const v = JSON.parse(await f.text());
        for (const u of Array.isArray(v) ? v : [v]) if (u && typeof u === 'object' && u.id) units.push(u);
      } catch { toast(`${f.name} is not valid JSON`); }
    }
    items = [];
    for (const u of units) {
      const { problems } = await api('units/check', { unit: u });
      let current = null;
      try { current = await api('units/' + u.id); } catch { /* new lesson */ }
      items.push({ unit: u, problems, current });
    }
    draw();
  }

  const preview = (u) => {
    const en = u.en, c = u.concept?.en;
    return h('details', {}, h('summary', { class: 'small' }, 'Read it'),
      h('div', { class: 'stack small', style: 'padding-top:8px' },
        c ? [h('b', {}, 'Why it matters'), h('p', {}, c.why)] : null,
        h('b', {}, 'Explanation'), en.idea.split('\n\n').map((p) => h('p', {}, p)),
        c ? [h('b', {}, 'Examples'), c.examples.map((e) => h('p', {}, '• ', h('i', {}, e.text), ' – ', e.note)),
          c.exceptions?.length ? [h('b', {}, 'Be careful'), c.exceptions.map((e) => h('p', {}, '• ', h('i', {}, e.text), ' – ', e.note))] : null,
          u.concept.picture ? [h('b', {}, `Picture (${u.concept.picture.type})`), h('p', { class: 'muted' }, u.concept.picture.en.caption)] : null] : null,
        u.worked ? [h('b', {}, `Worked examples (${u.worked.length})`), u.worked.map((w, i) => h('div', {},
          h('p', {}, h('b', {}, `${i + 1}. `), w.en.problem), w.en.steps.map((s) => h('p', { class: 'muted' }, '→ ', s)), h('p', {}, '✓ ', w.en.answer)))] : null,
        h('b', {}, `Questions (${u.questions.length})`),
        u.questions.map((q, i) => h('div', {}, h('p', {}, `${i + 1}. [${['', 'easy', 'medium', 'hard'][q.level] || '–'}] ${q.en.stem}`),
          h('p', { class: 'muted' }, q.en.options.map((o, k) => (k === q.answer ? `✓ ${o}` : o)).join('  ·  '))))));
  };

  function draw() {
    const ok = items.filter((x) => !x.problems.length);
    const tests = testIds();
    list.replaceChildren(...[
      items.length ? h('div', { class: 'card stack' },
        h('div', { class: 'spread' }, h('b', {}, `${ok.length} of ${items.length} lessons pass the checks`),
          h('div', { class: 'row' },
            h('button', { class: 'btn s', disabled: !ok.length, onclick: (e) => act(() => sendTest(e.target, ok)) }, 'Send test to my phone'),
            h('button', { class: 'btn p', disabled: !ok.length, onclick: (e) => act(() => approve(e.target, ok)) }, `Approve and publish (${ok.length})`)))) : null,
      tests.length ? h('div', { class: 'card spread' }, h('span', { class: 'small' }, `${tests.length} test lesson(s) are on your phone, titled “TEST · …”.`),
        h('button', { class: 'btn d', onclick: (e) => act(() => removeTests(e.target)) }, 'Remove test lessons')) : null,
      items.map(({ unit: u, problems, current }) => h('div', { class: 'card stack' },
        h('div', { class: 'spread' }, h('h3', {}, u.en.title),
          h('span', { class: 'pill ' + (problems.length ? 'bad' : 'ok') }, problems.length ? `${problems.length} problem(s)` : 'Ready')),
        h('p', { class: 'small muted' }, `${u.id} · ${current ? `replaces live v${current.version} (${current.status})` : 'new lesson'} · `
          + `${u.concept ? `${u.concept.en.examples.length} examples, ${u.worked?.length || 0} worked, ` : 'no concept, '}${u.questions.length} questions`),
        problems.length ? h('ul', { class: 'small' }, problems.slice(0, 8).map((p) => h('li', {}, p))) : null,
        preview(u)))].flat(Infinity).filter(Boolean));
  }

  async function sendTest(button, ok) {
    button.disabled = true; button.textContent = 'Sending…';
    const sent = [];
    try {
      for (const { unit } of ok) {
        const t = testCopy(unit);
        const s = await api('units', { unit: t, status: 'held' });
        if (s.problems.length) continue;
        await api(`units/${t.id}/status`, { status: 'live' });
        sent.push(t.id);
      }
      localStorage.setItem(TEST_KEY, JSON.stringify([...new Set([...testIds(), ...sent])]));
      const p = await api('publish', {});
      toast(`${sent.length} test lesson(s) sent (content v${p.version}). On the phone: Sync now, then look for “TEST · …”.`);
    } finally { draw(); }
  }

  async function removeTests(button) {
    button.disabled = true; button.textContent = 'Removing…';
    try {
      for (const id of testIds()) await api(`units/${id}/status`, { status: 'withdrawn' });
      localStorage.removeItem(TEST_KEY);
      const p = await api('publish', {});
      toast(`Test lessons removed (content v${p.version}).`);
    } finally { draw(); }
  }

  async function approve(button, ok) {
    if (!confirm(`Replace ${ok.length} lesson(s) on every student's phone with these upgraded versions?`)) return;
    button.disabled = true; button.textContent = 'Publishing…';
    const failed = [];
    for (const it of ok) {
      const s = await api('units', { unit: it.unit, status: 'live' });
      if (s.status !== 'live') failed.push(`${it.unit.id}: ${s.problems[0] || s.status}`);
    }
    const p = await api('publish', {});
    toast(`Published content v${p.version}: ${ok.length - failed.length} lesson(s) upgraded.${failed.length ? ' Not live: ' + failed.join('; ') : ''}`);
    items = items.filter((x) => failed.some((f) => f.startsWith(x.unit.id + ':')) || x.problems.length);
    draw();
  }

  contentShell('upgrade',
    h('div', { class: 'card stack' }, h('h2', {}, 'Upgrade lessons'),
      h('p', { class: 'small muted' }, 'Load improved lessons (JSON files). Read them, send them to your own phone as “TEST · …” lessons, and approve when you are happy. Until you approve, students keep the current version.'),
      h('div', { class: 'row' }, pick, h('button', { class: 'btn p', onclick: () => pick.click() }, 'Choose lesson files'))),
    list);
}
