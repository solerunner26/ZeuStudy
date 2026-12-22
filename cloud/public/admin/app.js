// ZeuStudy owner dashboard and CMS. Vanilla JS, no build step. All text from the server is
// inserted with textContent (never innerHTML) so learner names and lesson text cannot inject markup.
'use strict';

const state = { csrf: null, me: null, catalog: null };
const $app = document.getElementById('app');

// ---------- tiny DOM helper ----------
function h(tag, attrs, ...kids) {
  const el = document.createElement(tag);
  for (const [k, v] of Object.entries(attrs || {})) {
    if (v == null || v === false) continue;
    if (k === 'class') el.className = v;
    else if (k.startsWith('on')) el.addEventListener(k.slice(2), v);
    else if (k === 'style') el.setAttribute('style', v);
    else if (v === true) el.setAttribute(k, '');
    else el.setAttribute(k, v);
  }
  for (const kid of kids.flat(Infinity)) {
    if (kid == null || kid === false) continue;
    el.append(kid instanceof Node ? kid : document.createTextNode(String(kid)));
  }
  return el;
}
const svg = (d) => {
  const s = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
  s.setAttribute('viewBox', '0 0 24 24'); s.setAttribute('fill', 'none'); s.setAttribute('stroke', 'currentColor');
  s.setAttribute('stroke-width', '2'); s.setAttribute('stroke-linecap', 'round'); s.setAttribute('stroke-linejoin', 'round');
  s.setAttribute('aria-hidden', 'true');
  const p = document.createElementNS('http://www.w3.org/2000/svg', 'path'); p.setAttribute('d', d); s.append(p);
  return s;
};

function toast(msg) {
  const t = document.getElementById('toast');
  t.textContent = msg; t.hidden = false;
  clearTimeout(toast.timer); toast.timer = setTimeout(() => { t.hidden = true; }, 3500);
}

// ---------- API ----------
async function api(path, data, method) {
  const opts = { method: method || (data === undefined ? 'GET' : 'POST'), headers: {}, credentials: 'same-origin' };
  if (opts.method !== 'GET') {
    opts.headers['content-type'] = 'application/json';
    if (state.csrf) opts.headers['x-csrf'] = state.csrf;
    opts.body = JSON.stringify(data ?? {});
  }
  const res = await fetch('/admin/api/' + path, opts);
  const body = await res.json().catch(() => ({ error: 'Unexpected response' }));
  if (res.status === 401 && path !== 'login') { state.csrf = null; renderLogin(); throw new Error(body.error); }
  if (!res.ok) throw new Error(body.error || 'Request failed');
  return body;
}
async function act(fn, ok) {
  try { const r = await fn(); if (ok) toast(ok); return r; } catch (e) { toast(e.message); return null; }
}

// ---------- formatting ----------
const fmtDate = (t) => t ? new Date(t * 1000).toLocaleString('en-IN', { day: 'numeric', month: 'short', hour: 'numeric', minute: '2-digit' }) : 'never';
const ago = (t) => {
  if (!t) return 'never';
  const s = Math.floor(Date.now() / 1000) - t;
  if (s < 90) return 'just now';
  if (s < 3600) return Math.floor(s / 60) + ' min ago';
  if (s < 86400) return Math.floor(s / 3600) + ' h ago';
  return Math.floor(s / 86400) + ' d ago';
};
const examName = (id) => state.catalog?.exams.find((e) => e.id === id)?.en || id;
const subjectName = (id) => state.catalog?.subjects.find((s) => s.id === id)?.en || id;
const chapterName = (id) => state.catalog?.chapters.find((c) => c.id === id)?.en || id;
const STATUS = {
  invited: ['Invite not used', 'grey'], 'not-synced': ['Not synced today', 'warn'], goal: ['Goal done', 'ok'],
  studying: ['Studying', 'acc'], 'not-started': ['Not started today', 'grey'],
};

// ---------- shell ----------
const TABS = [
  ['students', 'Students', 'M16 19v-1a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v1M9 10a3 3 0 1 0 0-6 3 3 0 0 0 0 6M22 19v-1a4 4 0 0 0-3-3.9M16 4.1a3 3 0 0 1 0 5.8'],
  ['reports', 'Reports', 'M4 15s1-1 4-1 5 2 8 2 4-1 4-1V3s-1 1-4 1-5-2-8-2-4 1-4 1zM4 22v-7'],
  ['content', 'Content', 'M3 5.5C5.5 4 9 4 12 6c3-2 6.5-2 9-.5V19c-2.5-1.5-6-1.5-9 .5-3-2-6.5-2-9-.5zM12 6v13.5'],
  ['settings', 'Settings', 'M12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z'],
];
function shell(active, ...content) {
  const badge = { reports: state.overview?.openReports, content: state.overview?.heldUnits };
  $app.replaceChildren(
    h('main', { class: 'wrap' }, ...content),
    h('nav', { class: 'tabs', 'aria-label': 'Main' }, TABS.map(([id, label, icon]) =>
      h('a', { href: '#' + id, class: active === id ? 'on' : '', 'aria-current': active === id ? 'page' : null },
        svg(icon), label, badge[id] ? h('span', { class: 'badge' }, badge[id]) : null))),
  );
  window.scrollTo(0, 0);
}

// ---------- login ----------
function renderLogin() {
  const pw = h('input', { type: 'password', autocomplete: 'current-password', id: 'pw', required: true });
  const msg = h('p', { class: 'muted small', role: 'alert' });
  $app.replaceChildren(h('main', { class: 'wrap login' },
    h('form', { class: 'card stack', onsubmit: async (e) => {
      e.preventDefault(); msg.textContent = '';
      try {
        const r = await api('login', { password: pw.value });
        state.csrf = r.csrf; pw.value = ''; await boot();
      } catch (err) { msg.textContent = err.message; }
    } },
      h('h1', {}, 'ZeuStudy'), h('p', { class: 'muted' }, 'Owner dashboard'),
      h('label', { class: 'field', for: 'pw' }, h('span', {}, 'PIN'), pw), msg,
      h('button', { class: 'btn p block', type: 'submit' }, 'Sign in'))));
  pw.focus();
}

// ---------- students ----------
async function renderStudents() {
  const data = await api('overview');
  state.overview = data;
  const add = h('button', { class: 'btn p', onclick: () => addStudent() }, '+ Student');
  const cards = data.learners.map((l) => {
    const [label, tone] = l.active ? STATUS[l.status] : ['Access removed', 'bad'];
    const path = l.today?.pathMin ?? 0, own = l.today?.ownMin ?? 0;
    return h('button', { class: 'card link stack', onclick: () => { location.hash = '#student/' + l.id; } },
      h('div', { class: 'spread' }, h('h2', {}, l.name), h('span', { class: 'pill ' + tone }, label)),
      h('div', { class: 'muted small' }, l.exams.length ? l.exams.map(examName).join(' · ') : 'Profile not created yet'),
      l.enrolled ? [
        h('div', { class: 'spread small' }, h('b', {}, `${path + own} / 30 min`),
          h('span', { class: 'muted' }, `Path ${path} · Own ${own}`)),
        h('div', { class: 'bar', role: 'img', 'aria-label': `${path} minutes on path, ${own} on own choice` },
          h('i', { style: `width:${Math.min(100, path / 30 * 100)}%;background:var(--path)` }),
          h('i', { style: `width:${Math.min(100 - Math.min(100, path / 30 * 100), own / 30 * 100)}%;background:var(--own)` })),
        h('div', { class: 'spread small muted' }, h('span', {}, `Streak ${l.streak.current} · best ${l.streak.best}`),
          h('span', {}, 'Synced ' + ago(l.lastSync))),
      ] : h('p', { class: 'small muted' }, 'Waiting for first sign-in.'));
  });
  shell('students',
    h('div', { class: 'top' }, h('div', {}, h('h1', {}, 'Students'), h('p', { class: 'muted small' }, `Today ${data.today} · IST`)), add),
    data.learners.length ? h('div', { class: 'grid' }, cards)
      : h('div', { class: 'card stack' }, h('h2', {}, 'No students yet'), h('p', { class: 'muted' }, 'Add a student to get a one-time invite code.')),
    h('p', { class: 'muted small' }, '“Not synced today” means the phone has not connected yet. It does not mean the student did not study.'));
}

function codeDialog(title, code, name) {
  const msg = `ZeuStudy invite for ${name}: ${code}\nInstall the app, then enter this code. It works once.`;
  const box = h('div', { class: 'card stack', role: 'dialog', 'aria-label': title },
    h('h2', {}, title), h('p', { class: 'muted small' }, 'Share it privately with the student. It stays on the student’s page until they sign in with it.'),
    h('div', { class: 'code' }, code),
    h('div', { class: 'row' },
      h('button', { class: 'btn s', onclick: async () => { await navigator.clipboard?.writeText(msg); toast('Copied'); } }, 'Copy message'),
      navigator.share ? h('button', { class: 'btn s', onclick: () => navigator.share({ text: msg }).catch(() => {}) }, 'Share') : null,
      h('button', { class: 'btn t', onclick: () => route() }, 'Done')));
  shell('students', box);
}

/** Name, exams, main exam, starting language and a private note: the owner's profile for one student. */
async function profileForm(l, onSave, cancelHref) {
  const cat = await loadCatalog();
  const exams = cat.exams.filter((e) => e.active || l?.exams?.includes(e.id));
  const inp = (id, label, value, more = {}) => {
    const el = h('input', { id, autocomplete: 'off', value: value || '', ...more });
    return [el, h('label', { class: 'field', for: id }, h('span', {}, label), el)];
  };
  const [first, firstF] = inp('nm', 'First name', l?.firstName ?? l?.name, { maxlength: 40, required: true });
  const [last, lastF] = inp('ln', 'Last name', l?.lastName, { maxlength: 40 });
  const [phone, phoneF] = inp('ph', 'Mobile number', l?.phone, { maxlength: 20, type: 'tel', inputmode: 'tel', placeholder: '+91 98765 43210' });
  const [email, emailF] = inp('em', 'Email', l?.email, { maxlength: 100, type: 'email' });
  const [city, cityF] = inp('ct', 'Location (city)', l?.city, { maxlength: 60 });
  const [dob, dobF] = inp('db', 'Date of birth', l?.dob, { type: 'date', min: '1950-01-01', max: new Date().toISOString().slice(0, 10) });
  const [batch, batchF] = inp('bt', 'Batch', l?.batch, { maxlength: 40 });
  const picked = new Set(l?.exams || []);
  const main = h('select', { id: 'mx' });
  const drawMain = () => {
    const keep = main.value || l?.primary;
    main.replaceChildren(...[...picked].map((id) => h('option', { value: id, selected: id === keep }, examName(id))));
  };
  const boxes = h('div', { class: 'stack' }, exams.map((e) => {
    const c = h('input', { type: 'checkbox', checked: picked.has(e.id), onchange: () => { c.checked ? picked.add(e.id) : picked.delete(e.id); drawMain(); } });
    return h('label', { class: 'row' }, h('span', { style: 'width:24px' }, c), e.en, e.active ? '' : h('span', { class: 'small muted' }, ' (inactive)'));
  }));
  const lang = h('select', { id: 'lg' }, [['hi', 'Hindi'], ['en', 'English']].map(([v, t]) => h('option', { value: v, selected: (l?.lang || 'hi') === v }, t)));
  const note = h('textarea', { id: 'nt', maxlength: 300, placeholder: 'Only you see this (phone number, batch, anything)' }, l?.note || '');
  drawMain();
  return h('form', { class: 'card stack', onsubmit: async (e) => {
    e.preventDefault();
    if (!picked.size) return toast('Choose at least one exam.');
    if (picked.size > 4) return toast('Choose at most 4 exams.');
    await onSave({ firstName: first.value, lastName: last.value, phone: phone.value, email: email.value, city: city.value,
      dob: dob.value, batch: batch.value, exams: [...picked], primary: main.value, lang: lang.value, note: note.value });
  } },
  h('div', { class: 'two' }, firstF, lastF), h('div', { class: 'two' }, phoneF, emailF),
  h('div', { class: 'two' }, cityF, dobF), batchF,
  h('div', { class: 'field' }, h('span', {}, 'Exams (1 to 4)'), boxes),
  h('label', { class: 'field', for: 'mx' }, h('span', {}, 'Main exam'), main),
  h('label', { class: 'field', for: 'lg' }, h('span', {}, 'App language at first sign-in'), lang),
  h('label', { class: 'field', for: 'nt' }, h('span', {}, 'Private note'), note),
  h('p', { class: 'small muted' }, 'The student sees these details (not the private note) in the app but cannot change them.'),
  h('div', { class: 'row' }, h('button', { class: 'btn p', type: 'submit' }, l ? 'Save' : 'Create student and invite code'),
    h('a', { class: 'btn t', href: cancelHref }, 'Cancel')));
}

/** Shrinks a picked image to a square JPEG of at most 320 px, small enough for the phone to fetch quickly. */
async function shrinkPhoto(file) {
  const img = await createImageBitmap(file);
  const side = Math.min(img.width, img.height), size = Math.min(320, side);
  const c = h('canvas', { width: size, height: size });
  c.getContext('2d').drawImage(img, (img.width - side) / 2, (img.height - side) / 2, side, side, 0, 0, size, size);
  const blob = await new Promise((ok) => c.toBlob(ok, 'image/jpeg', 0.82));
  const buf = new Uint8Array(await blob.arrayBuffer());
  let bin = ''; for (const b of buf) bin += String.fromCharCode(b);
  return btoa(bin);
}

function photoCard(l) {
  const pick = h('input', { type: 'file', accept: 'image/*', style: 'display:none', onchange: async () => {
    const f = pick.files[0]; if (!f) return;
    if (!f.type.startsWith('image/')) return toast('Choose a picture file.');
    let jpeg; try { jpeg = await shrinkPhoto(f); } catch { return toast('That picture could not be read.'); }
    if (await act(() => api(`learners/${l.id}/photo`, { jpeg }), 'Photo saved')) renderStudent(l.id);
  } });
  const initials = [l.firstName, l.lastName].filter(Boolean).map((x) => x[0]).join('').toUpperCase() || '?';
  return h('div', { class: 'card row' },
    l.photo ? h('img', { src: l.photo, alt: 'Photo of ' + l.name, style: 'width:72px;height:72px;border-radius:50%;object-fit:cover' })
      : h('div', { class: 'code', style: 'width:72px;height:72px;border-radius:50%;display:grid;place-items:center;font-size:24px' }, initials),
    h('div', { class: 'row' }, pick,
      h('button', { class: 'btn s', onclick: () => pick.click() }, l.photo ? 'Change photo' : 'Add photo'),
      l.photo ? h('button', { class: 'btn t', onclick: async () => { if (await act(() => api(`learners/${l.id}/photo`, { remove: true }), 'Photo removed')) renderStudent(l.id); } }, 'Remove photo') : null));
}

async function addStudent() {
  const form = await profileForm(null, async (p) => {
    const r = await act(() => api('learners', p));
    if (r) codeDialog('Invite code', r.code, [p.firstName, p.lastName].filter(Boolean).join(' '));
  }, '#students');
  shell('students', h('div', { class: 'stack' }, h('h1', {}, 'Add a student'), form));
  form.querySelector('#nm').focus();
}

async function editStudent(l) {
  const form = await profileForm(l, async (p) => {
    if (await act(() => api(`learners/${l.id}/profile`, p), 'Saved. The phone picks it up on its next sync.')) renderStudent(l.id);
  }, '#student/' + l.id);
  shell('students', h('div', { class: 'stack' }, h('h1', {}, 'Edit ' + l.name), form));
}

const TEMPLATES = [
  'Aaj ka 2-minute warm-up ready hai. Ek card se shuru karein? 🙂',
  'Kal wala topic yaad hai? Ek quick review aapka wait kar raha hai.',
  'Today’s first card takes two minutes. Start whenever you’re ready.',
  'Your percentage practice is right where you left it. One more step?',
];

async function renderStudent(id) {
  const l = await api('learners/' + id);
  const week = h('div', { class: 'week', role: 'img', 'aria-label': 'Minutes over the last 7 days' },
    l.week.map((d) => h('div', {}, h('b', { class: d.minutes == null ? 'none' : '', style: `height:${d.minutes == null ? 100 : Math.max(4, Math.min(100, d.minutes / 45 * 100))}%` }),
      d.minutes == null ? '–' : d.minutes, h('span', {}, d.day.slice(8)))));
  const text = h('textarea', { id: 'msg', maxlength: 160, placeholder: 'Write a friendly nudge…' });
  const link = h('select', { id: 'lnk' }, [['today', 'Open Today'], ['review', 'Open review'], ['learn', 'Open Learn'], ['mock', 'Open mini mock'], ['progress', 'Open progress']]
    .map(([v, t]) => h('option', { value: v }, t)));
  const counter = h('span', { class: 'small muted' }, '0/160');
  text.addEventListener('input', () => { counter.textContent = `${text.value.length}/160`; });
  const reminder = h('form', { class: 'card stack', onsubmit: async (e) => {
    e.preventDefault();
    const r = await act(() => api(`learners/${id}/message`, { text: text.value, link: link.value }));
    if (r) { toast(r.note); renderStudent(id); }
  } },
    h('h2', {}, 'Send a reminder'),
    h('div', { class: 'row' }, TEMPLATES.map((t) => h('button', { type: 'button', class: 'chip', onclick: () => { text.value = t; counter.textContent = `${t.length}/160`; } }, t.slice(0, 28) + '…'))),
    h('label', { class: 'field', for: 'msg' }, h('span', {}, 'Message'), text), counter,
    h('label', { class: 'field', for: 'lnk' }, h('span', {}, 'Tapping it opens'), link),
    h('p', { class: 'small muted' }, l.push.on ? (l.push.token ? 'Push is on for this phone.' : 'Push is on. It will arrive on the next background sync.')
      : 'Notifications are off on this phone. The message will wait inside the app.', ` Quiet hours ${l.push.quiet[0]}:00–${l.push.quiet[1]}:00 are respected.`),
    h('button', { class: 'btn p', type: 'submit' }, 'Send'));
  const topics = h('div', { class: 'scroll' }, h('table', {},
    h('thead', {}, h('tr', {}, ['Chapter', 'Opened', 'Done', 'Min', 'Correct', 'Last'].map((x) => h('th', {}, x)))),
    h('tbody', {}, l.topics.length ? l.topics.map((t) => h('tr', {}, h('td', {}, t.name), h('td', {}, t.opened), h('td', {}, t.finished),
      h('td', {}, Math.round(t.seconds / 60)), h('td', {}, t.attempted ? `${t.correct}/${t.attempted}` : '–'), h('td', {}, t.last.slice(5))))
      : h('tr', {}, h('td', { colspan: 6, class: 'muted' }, 'No chapters opened yet.')))));
  const mocks = l.mocks.length ? l.mocks.map((m) => h('div', { class: 'spread small' },
    h('span', {}, `${examName(m.exam)} · ${fmtDate(m.taken)}`), h('b', {}, `${m.correct}/${m.total} correct · ${m.score}/${m.max}`)))
    : h('p', { class: 'muted small' }, 'No mini mocks yet.');
  const messages = l.messages.length ? l.messages.map((m) => h('div', { class: 'spread small' },
    h('span', {}, m.text), h('span', { class: 'pill ' + (m.state === 'delivered' ? 'ok' : m.state === 'cancelled' ? 'bad' : 'grey') },
      m.state === 'delivered' ? 'Seen in app' : m.state === 'pushed' ? 'Pushed' : m.state === 'queued' ? 'Waiting for sync' : m.state)))
    : h('p', { class: 'muted small' }, 'No reminders sent.');
  const [label, tone] = l.active ? STATUS[l.status] : ['Access removed', 'bad'];
  shell('students',
    h('div', { class: 'top' }, h('a', { class: 'btn t', href: '#students' }, '‹ Students'), h('span', { class: 'pill ' + tone }, label)),
    h('div', { class: 'stack' },
      h('div', { class: 'card stack' }, h('div', { class: 'spread' }, h('h1', {}, l.name), h('button', { class: 'btn s', onclick: () => editStudent(l) }, 'Edit profile')),
        h('div', { class: 'muted small' }, (l.exams.map(examName).join(' · ') || 'No exams set yet') + (l.primary ? ` · main: ${examName(l.primary)}` : '')
          + ` · ${l.lang === 'en' ? 'English' : 'Hindi'}`),
        l.note ? h('p', { class: 'small' }, l.note) : null,
        h('div', { class: 'two' },
          h('div', {}, h('b', {}, l.today ? `${l.today.pathMin + l.today.ownMin} / 30 min today` : 'No data today'),
            h('p', { class: 'small muted' }, l.today ? `Path ${l.today.pathMin} · Own choice ${l.today.ownMin} · ${l.today.lessons} lessons · ${l.today.correct}/${l.today.practice} correct` : 'Synced ' + ago(l.lastSync))),
          h('div', {}, h('b', {}, `Streak ${l.streak.current} days`), h('p', { class: 'small muted' }, `Best ${l.streak.best} · ${l.streak.qualifying} goal days in 35`))),
        week, h('p', { class: 'small muted' }, 'Striped = no data synced for that day. App ' + (l.appVersion || '–') + ' · synced ' + ago(l.lastSync))),
      photoCard(l),
      h('div', { class: 'card stack' }, h('h2', {}, 'Details'),
        [['Mobile', l.phone], ['Email', l.email], ['Location', l.city], ['Date of birth', l.dob], ['Batch', l.batch]]
          .filter(([, v]) => v).map(([k, v]) => h('div', { class: 'spread small' }, h('span', { class: 'muted' }, k), h('b', {}, v))),
        [l.phone, l.email, l.city, l.dob, l.batch].some(Boolean) ? null : h('p', { class: 'small muted' }, 'No details yet. Use Edit profile.')),
      l.code ? h('div', { class: 'card stack' }, h('h2', {}, 'Invite code (not used yet)'), h('div', { class: 'code' }, l.code),
        h('div', { class: 'row' }, h('button', { class: 'btn s', onclick: () => codeDialog('Invite code', l.code, l.name) }, 'Copy or share'))) : null,
      reminder,
      h('div', { class: 'card stack' }, h('h2', {}, 'Attendance'),
        h('p', { class: 'small muted' }, 'Each study session as the phone recorded it. Offline sessions appear after the phone syncs.'),
        l.sessions.length ? h('div', { class: 'scroll' }, h('table', {},
          h('thead', {}, h('tr', {}, ['When', 'What', 'Active', 'Video'].map((x) => h('th', {}, x)))),
          h('tbody', {}, l.sessions.map((s) => h('tr', {},
            h('td', { class: 'small' }, fmtDate(s.started)),
            h('td', {}, ({ lesson: 'Lesson', recall: 'Review', practice: 'Practice', mock: 'Mini mock' }[s.kind] || s.kind) + (s.title ? ': ' + s.title : s.chapterName ? ': ' + s.chapterName : ''),
              h('div', { class: 'small muted' }, s.origin === 'path' ? 'Suggested path' : 'Own choice')),
            h('td', {}, Math.round(s.active_s / 60) + ' min'), h('td', {}, s.video_s ? Math.round(s.video_s / 60) + ' min' : '–'))))))
          : h('p', { class: 'muted small' }, 'No sessions synced yet.')),
      h('div', { class: 'card stack' }, h('h2', {}, 'Chapters'), topics),
      h('div', { class: 'card stack' }, h('h2', {}, 'Mini mocks'), mocks),
      h('div', { class: 'card stack' }, h('h2', {}, 'Reminder history'), messages),
      h('details', { class: 'card' }, h('summary', {}, 'Access'),
        h('div', { class: 'stack' },
          h('p', { class: 'small muted' }, 'A new invite code signs out the old phone. Use it when a student changes or loses their phone.'),
          h('div', { class: 'row' },
            h('button', { class: 'btn s', onclick: async () => { const r = await act(() => api(`learners/${id}/code`, {})); if (r) codeDialog('New invite code', r.code, l.name); } }, 'New invite code'),
            l.active ? h('button', { class: 'btn d', onclick: async () => { if (confirm(`Remove ${l.name}'s access? Their phone will be signed out.`)) { await act(() => api(`learners/${id}/revoke`, {}), 'Access removed'); renderStudent(id); } } }, 'Remove access')
              : h('button', { class: 'btn s', onclick: async () => { await act(() => api(`learners/${id}/restore`, {}), 'Access restored'); renderStudent(id); } }, 'Restore access'),
            h('button', { class: 'btn d', onclick: async () => { if (confirm(`Delete ${l.name} and all their study records? This cannot be undone.`)) { await act(() => api(`learners/${id}/delete`, {}), 'Deleted'); location.hash = '#students'; } } }, 'Delete student and data'))))));
}

// ---------- reports ----------
async function renderReports(stateName = 'open') {
  const rows = await api('reports?state=' + stateName);
  const seg = h('div', { class: 'seg' }, ['open', 'fixed', 'withdrawn', 'closed'].map((s) =>
    h('a', { href: '#reports/' + s, class: s === stateName ? 'on' : '' }, s[0].toUpperCase() + s.slice(1))));
  const list = rows.length ? rows.map((r) => {
    const note = h('input', { placeholder: 'Note (optional)', maxlength: 300 });
    const decide = (action, msg) => async () => { if (await act(() => api('reports/' + r.id, { action, note: note.value }), msg)) renderReports(stateName); };
    return h('div', { class: 'card stack' },
      h('div', { class: 'spread' }, h('h3', {}, r.unit_title || r.unit), h('span', { class: 'pill grey' }, 'v' + r.version)),
      h('p', { class: 'small' }, h('b', {}, r.reason), r.note ? ' — ' + r.note : ''),
      h('p', { class: 'small muted' }, `${r.learner_name || 'Former student'} · ${fmtDate(r.created)}${r.question ? ' · question ' + r.question : ''}`),
      stateName === 'open' ? [note, h('div', { class: 'row' },
        h('a', { class: 'btn s', href: '#unit/' + r.unit }, 'Open lesson'),
        h('button', { class: 'btn s', onclick: decide('fixed', 'Marked fixed. Publish to send the correction.') }, 'Fixed'),
        h('button', { class: 'btn d', onclick: decide('withdraw', 'Lesson withdrawn. Publish to remove it from phones.') }, 'Withdraw lesson'),
        h('button', { class: 'btn t', onclick: decide('close', 'Closed') }, 'Not an error'))]
        : h('p', { class: 'small muted' }, r.resolution || ''));
  }) : h('div', { class: 'card' }, h('p', { class: 'muted' }, stateName === 'open' ? 'No open reports. Students can report any question from the app.' : 'Nothing here.'));
  shell('reports', h('div', { class: 'top' }, h('h1', {}, 'Content reports')), seg, h('div', { class: 'stack' }, list));
}

// ---------- content ----------
function publishBar() {
  const me = state.me || {};
  return h('div', { class: 'card spread' },
    h('div', {}, h('b', {}, `Live content v${me.manifest || 0}`),
      h('p', { class: 'small muted' }, me.dirty ? 'You have unpublished changes. Phones update after you publish (or automatically at 6:00 IST).' : 'Phones have everything that is live.')),
    h('button', { class: 'btn p', onclick: async () => {
      const r = await act(() => api('publish', {}));
      if (r) { toast(r.changed.length ? 'Published: ' + r.changed.join(', ') : 'Nothing changed'); state.me = await api('me'); route(); }
    } }, 'Publish'));
}

function contentShell(sub, ...content) {
  const seg = h('div', { class: 'seg' }, [['create', 'Create'], ['upgrade', 'Upgrades'], ['lessons', 'Lessons'], ['queue', 'Needs review'], ['syllabus', 'Syllabus'], ['sources', 'PDFs & jobs']]
    .map(([id, t]) => h('a', { href: '#content/' + id, class: sub === id ? 'on' : '' }, t)));
  shell('content', h('div', { class: 'top' }, h('h1', {}, 'Content')), seg, h('div', { class: 'stack' }, publishBar(), ...content));
}

async function renderLessons(filters = {}) {
  await loadCatalog();
  const params = new URLSearchParams(Object.entries(filters).filter(([, v]) => v));
  const rows = await api('units?' + params);
  const subj = h('select', { 'aria-label': 'Subject' }, h('option', { value: '' }, 'All subjects'),
    state.catalog.subjects.map((s) => h('option', { value: s.id, selected: filters.subject === s.id }, s.en)));
  const status = h('select', { 'aria-label': 'Status' }, h('option', { value: '' }, 'Any status'),
    ['live', 'held', 'draft', 'withdrawn'].map((s) => h('option', { value: s, selected: filters.status === s }, s)));
  const q = h('input', { placeholder: 'Search', value: filters.q || '' });
  const apply = () => renderLessons({ subject: subj.value, status: status.value, q: q.value, queue: filters.queue });
  subj.onchange = apply; status.onchange = apply; q.onchange = apply;
  const list = rows.length ? h('div', { class: 'scroll card' }, h('table', {},
    h('thead', {}, h('tr', {}, ['Lesson', 'Chapter', 'Qs', 'Status'].map((x) => h('th', {}, x)))),
    h('tbody', {}, rows.map((u) => h('tr', {},
      h('td', {}, h('a', { href: '#unit/' + u.id }, u.title || u.id), u.problems.length ? h('div', { class: 'small', style: 'color:var(--warn)' }, `${u.problems.length} check(s) failed`) : null),
      h('td', { class: 'small' }, chapterName(u.chapter)), h('td', {}, u.questions),
      h('td', {}, h('span', { class: 'pill ' + ({ live: 'ok', held: 'warn', draft: 'grey', withdrawn: 'bad' }[u.status]) }, u.status)))))))
    : h('div', { class: 'card muted' }, filters.queue ? 'Nothing waiting. Lessons that fail an automatic check, or come from a source you have not marked trusted, appear here.' : 'No lessons match.');
  contentShell(filters.queue ? 'queue' : 'lessons',
    h('div', { class: 'row' }, subj, status, q, h('a', { class: 'btn s', href: '#unit/new' }, '+ Lesson')), list);
}

async function loadCatalog(force) {
  if (!state.catalog || force) state.catalog = await api('catalog');
  return state.catalog;
}

async function renderSyllabus() {
  const cat = await loadCatalog(true);
  const exams = cat.exams.map((e) => {
    const f = (k, v, type = 'text') => h('input', { value: v, type, step: 'any', 'data-k': k, 'aria-label': k });
    const form = h('form', { class: 'card stack', onsubmit: async (ev) => {
      ev.preventDefault();
      const g = (k) => form.querySelector(`[data-k="${k}"]`).value;
      await act(() => api('exams', { id: e.id, en: g('en'), hi: g('hi'), detail_en: g('detail_en'), detail_hi: g('detail_hi'), order: e.order,
        active: form.querySelector('[data-k=active]').checked,
        mock: { questions: +g('questions'), minutes: +g('minutes'), plus: +g('plus'), minus: +g('minus') } }), 'Exam saved');
      state.me = await api('me');
    } },
      h('div', { class: 'spread' }, h('h2', {}, e.en), h('label', { class: 'chip' }, h('input', { type: 'checkbox', 'data-k': 'active', checked: e.active }), 'Offered at sign-up')),
      h('div', { class: 'two' }, h('label', { class: 'field' }, h('span', {}, 'Name (English)'), f('en', e.en)),
        h('label', { class: 'field' }, h('span', {}, 'Name (Hindi)'), f('hi', e.hi)),
        h('label', { class: 'field' }, h('span', {}, 'Detail (English)'), f('detail_en', e.detail_en)),
        h('label', { class: 'field' }, h('span', {}, 'Detail (Hindi)'), f('detail_hi', e.detail_hi))),
      h('div', { class: 'row' }, h('b', { class: 'small' }, 'Mini mock:'),
        h('label', { class: 'field', style: 'width:90px' }, h('span', {}, 'Questions'), f('questions', e.mock.questions, 'number')),
        h('label', { class: 'field', style: 'width:90px' }, h('span', {}, 'Minutes'), f('minutes', e.mock.minutes, 'number')),
        h('label', { class: 'field', style: 'width:90px' }, h('span', {}, '+ Right'), f('plus', e.mock.plus, 'number')),
        h('label', { class: 'field', style: 'width:90px' }, h('span', {}, '− Wrong'), f('minus', e.mock.minus, 'number'))),
      h('p', { class: 'small muted' }, 'Subjects: ' + (e.subjects.map(subjectName).join(', ') || 'none yet — tick this exam on chapters below')),
      h('button', { class: 'btn s', type: 'submit' }, 'Save exam'));
    return form;
  });
  const newExam = h('details', { class: 'card' }, h('summary', {}, '+ Add an exam'), (() => {
    const id = h('input', { placeholder: 'id, e.g. rrb_ntpc' }), en = h('input', { placeholder: 'Name' }), hi = h('input', { placeholder: 'हिंदी नाम' });
    return h('form', { class: 'stack', onsubmit: async (ev) => { ev.preventDefault();
      if (await act(() => api('exams', { id: id.value, en: en.value, hi: hi.value, mock: { questions: 25, minutes: 15, plus: 1, minus: 0.25 } }), 'Exam added')) renderSyllabus(); } },
    id, en, hi, h('button', { class: 'btn s', type: 'submit' }, 'Add exam'));
  })());
  const bySubject = cat.subjects.map((s) => {
    const chapters = cat.chapters.filter((c) => c.subject === s.id);
    return h('details', { class: 'card' }, h('summary', {}, `${s.glyph} ${s.en} · ${chapters.length} chapters`),
      h('div', { class: 'stack' }, chapters.map((c) => chapterRow(c, cat)), chapterRow({ id: '', subject: s.id, en: '', hi: '', exams: [], units: {} }, cat)));
  });
  contentShell('syllabus',
    h('p', { class: 'muted small' }, 'Students see the chapters of the exams they chose at sign-up. Tick which exams each chapter belongs to.'),
    h('h2', {}, 'Exams'), ...exams, newExam, h('h2', {}, 'Subjects and chapters'), ...bySubject);
}

function chapterRow(c, cat) {
  const isNew = !c.id;
  const id = h('input', { value: c.id, placeholder: 'chapter_id', disabled: !isNew, 'aria-label': 'Chapter id' });
  const en = h('input', { value: c.en, placeholder: 'Chapter name', 'aria-label': 'English name' });
  const hi = h('input', { value: c.hi, placeholder: 'अध्याय', 'aria-label': 'Hindi name' });
  const boxes = cat.exams.map((e) => {
    const box = h('input', { type: 'checkbox', value: e.id, checked: c.exams.includes(e.id) });
    const chip = h('label', { class: 'chip' + (box.checked ? ' on' : '') }, box, e.en);
    box.onchange = () => chip.classList.toggle('on', box.checked);
    return chip;
  });
  const counts = Object.entries(c.units || {}).map(([k, n]) => `${n} ${k}`).join(' · ') || 'no lessons';
  return h('form', { class: 'qbox stack', onsubmit: async (ev) => {
    ev.preventDefault();
    const exams = boxes.map((b) => b.querySelector('input')).filter((b) => b.checked).map((b) => b.value);
    if (await act(() => api('chapters', { id: id.value, subject: c.subject, en: en.value, hi: hi.value, exams, order: c.order }), 'Chapter saved')) {
      state.me = await api('me'); if (isNew) renderSyllabus();
    }
  } },
    isNew ? h('b', { class: 'small' }, '+ New chapter') : h('div', { class: 'spread small' }, h('b', {}, c.id), h('span', { class: 'muted' }, counts)),
    isNew ? id : null, h('div', { class: 'two' }, en, hi), h('div', { class: 'row' }, boxes),
    h('div', { class: 'row' }, h('button', { class: 'btn s', type: 'submit' }, isNew ? 'Add' : 'Save'),
      !isNew && !Object.keys(c.units || {}).length ? h('button', { class: 'btn t', type: 'button', onclick: async () => {
        if (confirm('Delete this chapter?') && await act(() => api(`chapters/${c.id}/delete`, {}), 'Deleted')) renderSyllabus();
      } }, 'Delete') : null));
}

async function renderSources() {
  await loadCatalog();
  const [sources, jobs] = await Promise.all([api('sources'), api('jobs')]);
  const rights = { own: 'Made by me', licensed: 'Licensed', open: 'Open licence', reference: 'Bought (reference only)' };
  const list = sources.length ? sources.map((s) => h('div', { class: 'card stack' },
    h('div', { class: 'spread' }, h('h3', {}, s.title), h('span', { class: 'pill ' + (s.trusted ? 'ok' : 'grey') }, s.trusted ? 'Trusted' : 'Review each')),
    h('p', { class: 'small muted' }, `${rights[s.rights]} · ${s.exam ? examName(s.exam) : 'any exam'} · ${s.subject ? subjectName(s.subject) : 'any subject'}${s.pages ? ' · ' + s.pages + ' pages' : ''}`),
    h('label', { class: 'chip' + (s.trusted ? ' on' : '') }, h('input', { type: 'checkbox', checked: Boolean(s.trusted), onchange: async (e) => {
      await act(() => api('sources', { ...s, trusted: e.target.checked }), e.target.checked ? 'Lessons that pass every check now go live automatically' : 'Every lesson from this PDF now waits for you');
      renderSources();
    } }), 'Publish passing lessons automatically')))
    : h('div', { class: 'card muted' }, 'No PDFs yet. Add them in the Content Studio on your laptop.');
  const jobList = jobs.length ? h('div', { class: 'card scroll' }, h('table', {}, h('tbody', {}, jobs.map((j) => h('tr', {},
    h('td', {}, j.label, h('div', { class: 'small muted' }, j.detail)), h('td', {}, h('span', { class: 'pill ' + ({ done: 'ok', failed: 'bad', running: 'acc' }[j.state] || 'grey') }, j.state)),
    h('td', { class: 'small muted' }, ago(j.updated)))))))
    : h('div', { class: 'card muted' }, 'No studio jobs yet.');
  contentShell('sources',
    h('div', { class: 'card stack' }, h('h2', {}, 'How PDFs become lessons'),
      h('p', { class: 'small' }, 'On your laptop, open the Content Studio (studio/start-studio.cmd), choose the exam, subject and chapter, and drop a PDF. The studio reads a few pages at a time, writes bilingual lessons with the local model, checks answers, numbers, Hindi–English match and copying, then sends them here.'),
      h('p', { class: 'small muted' }, 'Bought PDFs never leave your laptop. Only the new lessons written from them are uploaded.')),
    h('h2', {}, 'PDF sources'), ...[list].flat(), h('h2', {}, 'Studio jobs'), jobList);
}

// ---------- lesson editor ----------
const blankQ = () => ({ id: 'q' + Math.random().toString(36).slice(2, 8), answer: 0,
  en: { stem: '', options: ['', '', '', ''], why: '', alternate: '', hint: '' }, hi: { stem: '', options: ['', '', '', ''], why: '', alternate: '', hint: '' } });

async function renderUnit(id) {
  const cat = await loadCatalog();
  const unit = id === 'new'
    ? { id: '', subject: cat.subjects[0].id, chapter: '', en: { title: '', idea: '', example: [''] }, hi: { title: '', idea: '', example: [''] }, questions: [blankQ()], status: 'draft', problems: [], issues: [] }
    : await api('units/' + id);
  const form = h('form', { class: 'stack' });
  const fld = (label, el) => h('label', { class: 'field' }, h('span', {}, label), el);
  const idIn = h('input', { value: unit.id, disabled: id !== 'new', placeholder: 'u-quant-percent-change' });
  const subjectSel = h('select', {}, cat.subjects.map((s) => h('option', { value: s.id, selected: s.id === unit.subject }, s.en)));
  const chapterSel = h('select', {});
  const fillChapters = () => chapterSel.replaceChildren(...cat.chapters.filter((c) => c.subject === subjectSel.value)
    .map((c) => h('option', { value: c.id, selected: c.id === unit.chapter }, c.en)));
  subjectSel.onchange = fillChapters; fillChapters();
  const lang = (l) => ({
    title: h('input', { value: unit[l].title, maxlength: 120 }),
    idea: h('textarea', {}, unit[l].idea),
    example: h('textarea', { rows: 4 }, (unit[l].example || []).join('\n')),
  });
  const L = { en: lang('en'), hi: lang('hi') };
  const qWrap = h('div', { class: 'stack' });
  const questions = unit.questions.map((q) => structuredClone(q));
  const qEditors = [];
  function drawQuestions() {
    qEditors.length = 0;
    qWrap.replaceChildren(...questions.map((q, n) => {
      const ed = { q, fields: {} };
      qEditors.push(ed);
      const side = (l) => {
        const f = ed.fields[l] = {
          stem: h('textarea', {}, q[l].stem),
          options: q[l].options.map((o) => h('input', { value: o })),
          why: h('textarea', {}, q[l].why), alternate: h('textarea', {}, q[l].alternate), hint: h('input', { value: q[l].hint }),
        };
        return h('div', { class: 'stack' }, h('b', {}, l === 'en' ? 'English' : 'हिंदी'), fld('Question', f.stem),
          ...f.options.map((o, i) => fld(`Option ${i + 1}`, o)), fld('Why (shown after answering)', f.why),
          fld('Another way (simpler explanation)', f.alternate), fld('Hint', f.hint));
      };
      const ans = h('select', {}, q.en.options.map((_, i) => h('option', { value: i, selected: i === q.answer }, `Option ${i + 1}`)));
      ed.answer = ans;
      return h('div', { class: 'qbox stack' },
        h('div', { class: 'spread' }, h('b', {}, `Question ${n + 1} · ${q.id}`),
          questions.length > 1 ? h('button', { type: 'button', class: 'btn t', onclick: () => { collect(); questions.splice(n, 1); drawQuestions(); } }, 'Remove') : null),
        fld('Correct answer', ans), q.visual ? h('p', { class: 'small muted' }, `Has a ${q.visual.type} chart (${q.visual.values.length} values).`) : null,
        h('div', { class: 'two' }, side('en'), side('hi')));
    }));
  }
  function collect() {
    for (const ed of qEditors) {
      for (const l of ['en', 'hi']) {
        const f = ed.fields[l];
        Object.assign(ed.q[l], { stem: f.stem.value, options: f.options.map((o) => o.value), why: f.why.value, alternate: f.alternate.value, hint: f.hint.value });
      }
      ed.q.answer = +ed.answer.value;
    }
  }
  drawQuestions();
  const build = () => {
    collect();
    const lines = (t) => t.value.split('\n').map((x) => x.trim()).filter(Boolean);
    const { status, problems, issues, version, source, pageRef, ...rest } = unit;
    return { ...rest, id: idIn.value.trim(), subject: subjectSel.value, chapter: chapterSel.value,
      en: { title: L.en.title.value, idea: L.en.idea.value, example: lines(L.en.example) },
      hi: { title: L.hi.title.value, idea: L.hi.idea.value, example: lines(L.hi.example) }, questions };
  };
  // Video per language: accepts a full YouTube link or the 11-character id.
  const ytId = (s) => (String(s).match(/(?:v=|youtu\.be\/|embed\/|shorts\/)([A-Za-z0-9_-]{11})/) || String(s).trim().match(/^([A-Za-z0-9_-]{11})$/) || [])[1] || '';
  const vid = { hi: h('input', { value: unit.video?.hi ? 'https://youtu.be/' + unit.video.hi.id : '', placeholder: 'YouTube link (Hindi)' }),
    en: h('input', { value: unit.video?.en ? 'https://youtu.be/' + unit.video.en.id : '', placeholder: 'YouTube link (English)' }) };
  const vidTitle = { hi: h('input', { value: unit.video?.hi?.title || '', placeholder: 'Video title' }), en: h('input', { value: unit.video?.en?.title || '', placeholder: 'Video title' }) };
  const extrasKeys = ['concept', 'worked', 'tricks', 'summary', 'cards', 'pairs', 'truths'];
  const extras = h('textarea', { rows: 12, spellcheck: 'false', style: 'font-family:ui-monospace,Consolas,monospace;font-size:12px' },
    JSON.stringify(Object.fromEntries(extrasKeys.filter((k) => unit[k] != null).map((k) => [k, unit[k]])), null, 1));
  const buildBase = build;
  const buildAll = () => {
    const u = buildBase();
    const video = {};
    for (const l of ['hi', 'en']) {
      const id = ytId(vid[l].value);
      if (id) video[l] = { ...(unit.video?.[l]?.id === id ? unit.video[l] : {}), id, title: vidTitle[l].value || unit.video?.[l]?.title || 'Video' };
    }
    delete u.video;
    if (Object.keys(video).length) u.video = video;
    let parsed = {};
    try { parsed = extras.value.trim() ? JSON.parse(extras.value) : {}; } catch { throw new Error('Tricks/flashcards JSON is not valid'); }
    for (const k of extrasKeys) { delete u[k]; if (parsed[k] != null) u[k] = parsed[k]; }
    return u;
  };
  const videoCard = h('div', { class: 'card stack' }, h('h2', {}, 'Video'),
    h('p', { class: 'small muted' }, 'Shown first in the lesson when the phone is online. The studio picks the most-viewed embeddable video; paste a link here to choose another.'),
    h('div', { class: 'two' }, h('div', { class: 'stack' }, fld('Hindi video', vid.hi), vidTitle.hi), h('div', { class: 'stack' }, fld('English video', vid.en), vidTitle.en)),
    unit.video?.hi || unit.video?.en ? h('p', { class: 'small muted' }, ['hi', 'en'].filter((l) => unit.video?.[l]).map((l) => `${l}: ${unit.video[l].channel || ''} ${unit.video[l].views ? '· ' + Number(unit.video[l].views).toLocaleString('en-IN') + ' views' : ''}`).join(' | ')) : null);
  const extrasCard = h('details', { class: 'card' }, h('summary', {}, 'Tricks, summary, flashcards and games (advanced)'),
    h('p', { class: 'small muted' }, 'Each item has "en" and "hi". tricks: name/steps/why/fails · summary: {en:[…], hi:[…]} · cards: front/back · pairs: left/right · truths: statement/why + answer true/false.'),
    extras);
  const problemsBox = h('div');
  const showProblems = (p) => problemsBox.replaceChildren(p?.length ? h('div', { class: 'problems' }, h('b', {}, 'Automatic checks'), h('ul', {}, p.map((x) => h('li', {}, x)))) : '');
  showProblems(unit.problems);
  const save = async (status) => {
    let u;
    try { u = buildAll(); } catch (e) { toast(e.message); return; }
    const r = await act(() => api('units', { unit: u, status }));
    if (!r) return;
    showProblems(r.problems);
    toast(r.problems.length ? `Saved as ${r.status}: fix the checks first` : `Saved v${r.version} as ${r.status}`);
    state.me = await api('me');
    if (id === 'new') location.hash = '#unit/' + r.id;
  };
  form.append(
    h('div', { class: 'card stack' },
      h('div', { class: 'spread' }, h('h2', {}, id === 'new' ? 'New lesson' : unit.en.title),
        h('span', { class: 'pill ' + ({ live: 'ok', held: 'warn', draft: 'grey', withdrawn: 'bad' }[unit.status]) }, `${unit.status}${unit.version ? ' · v' + unit.version : ''}`)),
      unit.source ? h('p', { class: 'small muted' }, `From ${unit.source}${unit.pageRef ? ', page ' + unit.pageRef : ''}`) : null,
      h('div', { class: 'two' }, fld('Lesson id', idIn), fld('Subject', subjectSel), fld('Chapter', chapterSel))),
    h('div', { class: 'card two' },
      h('div', { class: 'stack' }, h('b', {}, 'English'), fld('Title', L.en.title), fld('One idea', L.en.idea), fld('Worked example (one step per line)', L.en.example)),
      h('div', { class: 'stack' }, h('b', {}, 'हिंदी'), fld('शीर्षक', L.hi.title), fld('एक विचार', L.hi.idea), fld('हल किया उदाहरण (हर पंक्ति एक चरण)', L.hi.example))),
    videoCard, extrasCard,
    h('div', { class: 'card stack' }, h('h2', {}, 'Questions'), h('p', { class: 'small muted' }, 'Add several variants of the same skill. Review and recall use a different variant from the one the student first saw.'),
      qWrap, h('button', { type: 'button', class: 'btn s', onclick: () => { collect(); questions.push(blankQ()); drawQuestions(); } }, '+ Question')),
    problemsBox,
    h('div', { class: 'card row' },
      h('button', { type: 'button', class: 'btn p', onclick: () => save('live') }, 'Save and make live'),
      h('button', { type: 'button', class: 'btn s', onclick: () => save('draft') }, 'Save draft'),
      h('button', { type: 'button', class: 'btn t', onclick: async () => { try { showProblems((await api('units/check', { unit: buildAll() })).problems); } catch (e) { toast(e.message); } } }, 'Run checks'),
      unit.status === 'live' ? h('button', { type: 'button', class: 'btn d', onclick: async () => {
        if (confirm('Withdraw this lesson from every phone at the next publish?')) { await act(() => api(`units/${unit.id}/status`, { status: 'withdrawn' }), 'Withdrawn'); renderUnit(unit.id); }
      } }, 'Withdraw') : null),
    unit.issues?.length ? h('div', { class: 'card stack' }, h('h2', {}, 'Reports on this lesson'),
      unit.issues.map((i) => h('p', { class: 'small' }, h('b', {}, i.reason), ` ${i.note || ''} · ${i.state} · ${fmtDate(i.created)}`))) : null);
  shell('content', h('div', { class: 'top' }, h('a', { class: 'btn t', href: '#content/lessons' }, '‹ Lessons')), form);
}

// ---------- settings ----------
async function renderSettings() {
  const me = state.me = await api('me');
  shell('settings', h('div', { class: 'top' }, h('h1', {}, 'Settings')), h('div', { class: 'stack' },
    h('div', { class: 'card stack' }, h('h2', {}, 'Push notifications'),
      h('p', {}, me.push ? h('span', { class: 'pill ok' }, 'Firebase push is connected') : h('span', { class: 'pill warn' }, 'Firebase push is not connected')),
      h('p', { class: 'small muted' }, me.push ? 'Reminders reach phones within seconds.' : 'Reminders still arrive through the app’s background sync (within about 15 minutes when the phone is online). Add the Firebase secrets to send them instantly. See README, “Push”.')),
    h('div', { class: 'card stack' }, h('h2', {}, 'Install on your phone'),
      h('p', { class: 'small' }, 'In Chrome, open the menu and choose “Add to Home screen” or “Install app”. The dashboard then opens full-screen like an app.')),
    h('div', { class: 'card stack' }, h('h2', {}, 'What students agreed to'),
      h('p', { class: 'small' }, 'At sign-up each student sees that you can view only their ZeuStudy activity: daily minutes on the path and on their own choice, chapters opened and finished, practice and mock results, and when the phone last synced. Nothing outside the app is collected.')),
    h('button', { class: 'btn d', onclick: async () => { await act(() => api('logout', {})); state.csrf = null; renderLogin(); } }, 'Sign out')));
}

// ---------- router ----------
async function route() {
  if (!state.csrf) return;
  const [page, arg, arg2] = (location.hash.slice(1) || 'students').split('/');
  try {
    if (!state.catalog) await loadCatalog();
    if (page === 'students') await renderStudents();
    else if (page === 'student') await renderStudent(arg);
    else if (page === 'reports') await renderReports(arg || 'open');
    else if (page === 'content') {
      if (!state.me) state.me = await api('me');
      if (arg === 'create') await (await import('/admin/maker.js')).renderMaker({ h, api, act, toast, state, contentShell });
      else if (arg === 'upgrade') await (await import('/admin/upgrade.js')).renderUpgrade({ h, api, act, toast, contentShell });
      else if (arg === 'syllabus') await renderSyllabus();
      else if (arg === 'sources') await renderSources();
      else if (arg === 'queue') await renderLessons({ status: 'held', queue: true });
      else await renderLessons(arg2 ? { subject: arg2 } : {});
    } else if (page === 'unit') await renderUnit(arg);
    else if (page === 'settings') await renderSettings();
    else location.hash = '#students';
  } catch (e) { if (state.csrf) toast(e.message); }
}

async function boot() {
  try {
    state.me = await api('me');
    state.csrf = state.me.csrf;
    await route();
  } catch { renderLogin(); }
}

window.addEventListener('hashchange', route);
if ('serviceWorker' in navigator) navigator.serviceWorker.register('/admin/sw.js', { scope: '/admin/' }).catch(() => {});
boot();
