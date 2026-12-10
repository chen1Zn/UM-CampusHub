/*
 * UM CampusHub - web front end.
 * This file only draws the screens and sends forms. Every rule, every piece of data and every save
 * happens in the Java backend: each action calls /api/... on the local Java web server
 * (campus.web.WebServer), which calls the same service classes as the Scanner text menu.
 */
'use strict';

// ===================================================================== helpers

const createSessionState = () => ({
  user: null,
  page: 'home',
  find: { q: '', kind: 'ALL', tab: 'browse' },
  study: { date: null },
  fix: { status: '', category: 'ELECTRICAL' },
  desk: { tab: 'map', from: '', to: '', coords: '', mode: 'walking', plan: null, clickStep: 0, placing: null },
  chat: [],
  report: 'find'
});
let state = createSessionState();
let map = null;          // Leaflet map of CampusDesk (re-created when the map tab is drawn)
let mapLayers = null;    // layer group for markers and routes

/** Escapes text before it is put into HTML. */
function esc(s) {
  return String(s == null ? '' : s)
    .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;').replace(/'/g, '&#39;');
}
const $ = (sel, root = document) => root.querySelector(sel);
const $$ = (sel, root = document) => Array.from(root.querySelectorAll(sel));

/**
 * Calls the Java backend. GET for reading, POST for changes. Returns the parsed JSON.
 * Throws an Error with the backend's message when the reply is an error.
 */
async function api(path, params = {}, method = 'GET') {
  const body = new URLSearchParams(params);
  let url = '/api/' + path;
  const opts = { method, credentials: 'same-origin', headers: {} };
  if (method === 'GET') {
    const qs = body.toString();
    if (qs) url += '?' + qs;
  } else {
    opts.body = body;
    opts.headers['Content-Type'] = 'application/x-www-form-urlencoded; charset=UTF-8';
  }
  let res;
  try {
    res = await fetch(url, opts);
  } catch (e) {
    throw new Error('Cannot reach the Java server. Is the program still running?');
  }
  let data = {};
  try { data = await res.json(); } catch (e) { /* not JSON */ }
  if (res.status === 401 && path !== 'login') {
    state.user = null;
    renderLogin();
    throw new Error(data.error || 'Please log in again.');
  }
  if (!res.ok) throw new Error(data.error || ('Error ' + res.status));
  return data;
}
const post = (path, params) => api(path, params, 'POST');

/** Shows a short message in the bottom-right corner. */
function toast(msg, type = 'ok') {
  const el = document.createElement('div');
  el.className = 'toast ' + type;
  el.innerHTML = (type === 'ok' ? icon('check', 18) : type === 'err' ? icon('alert', 18) : icon('info', 18)) +
    '<div>' + esc(msg) + '</div>';
  $('#toasts').appendChild(el);
  setTimeout(() => { el.style.opacity = '0'; el.style.transition = 'opacity .3s'; }, 4200);
  setTimeout(() => el.remove(), 4600);
}

/** Runs an action, shows its success message (or the error) and redraws the page. */
async function act(promise, redraw = true) {
  try {
    const r = await promise;
    if (r && r.message) toast(r.message, 'ok');
    if (redraw) await renderPage();
    return r;
  } catch (e) {
    toast(e.message, 'err');
    return null;
  }
}

/**
 * Opens a dialog. body is HTML (may contain a form). onOk receives the form fields and may return
 * a promise; the dialog closes when it succeeds and stays open (showing the error) when it fails.
 */
function modal({ title, sub = '', body = '', okText = 'Save', okClass = '', onOk = null, cancelText = 'Cancel', wide = false }) {
  const root = $('#modal-root');
  root.innerHTML = `
    <div class="overlay">
      <div class="modal" style="${wide ? 'max-width:720px' : ''}" role="dialog" aria-modal="true">
        <div class="modal-head"><div><h3>${esc(title)}</h3>${sub ? `<p>${sub}</p>` : ''}</div>
          <button class="x-btn" data-close aria-label="Close">${icon('x', 16)}</button></div>
        <form class="modal-body" id="modal-form" autocomplete="off">${body}</form>
        <div class="modal-foot">
          ${cancelText ? `<button class="btn secondary" data-close>${esc(cancelText)}</button>` : ''}
          ${onOk ? `<button class="btn ${okClass}" id="modal-ok">${esc(okText)}</button>` : ''}
        </div>
      </div>
    </div>`;
  const close = () => { root.innerHTML = ''; document.removeEventListener('keydown', onKey); };
  const onKey = (e) => { if (e.key === 'Escape') close(); };
  document.addEventListener('keydown', onKey);
  $$('[data-close]', root).forEach(b => b.addEventListener('click', (e) => { e.preventDefault(); close(); }));
  $('.overlay', root).addEventListener('mousedown', (e) => { if (e.target.classList.contains('overlay')) close(); });
  const form = $('#modal-form', root);
  const submit = async (e) => {
    e && e.preventDefault();
    if (!onOk) return;
    const btn = $('#modal-ok', root);
    btn.disabled = true;
    const fields = Object.fromEntries(new FormData(form).entries());
    try {
      const r = await onOk(fields, form);
      close();
      if (r && r.message) toast(r.message, 'ok');
      await renderPage();
    } catch (err) {
      toast(err.message, 'err');
      btn.disabled = false;
    }
  };
  form.addEventListener('submit', submit);
  if (onOk) $('#modal-ok', root).addEventListener('click', submit);
  const first = $('input:not([type=hidden]), textarea, select', form);
  if (first) setTimeout(() => first.focus(), 30);
  return { root, form, close };
}

function confirmBox(title, text, okText, onOk, danger = true) {
  modal({ title, body: `<p style="margin:0">${text}</p>`, okText, okClass: danger ? 'danger' : '', onOk });
}

const fmtDate = (d) => {
  if (!d || d === '-') return '-';
  const t = new Date(d + 'T00:00:00');
  if (isNaN(t)) return d;
  return t.toLocaleDateString('en-GB', { day: 'numeric', month: 'short', year: 'numeric' });
};
const dayName = (d) => new Date(d + 'T00:00:00').toLocaleDateString('en-GB', { weekday: 'short' });
const addDays = (d, n) => {
  const t = new Date(d + 'T00:00:00');
  t.setDate(t.getDate() + n);
  return t.getFullYear() + '-' + String(t.getMonth() + 1).padStart(2, '0') + '-' + String(t.getDate()).padStart(2, '0');
};
const todayLocal = () => { const t = new Date(); return t.getFullYear() + '-' + String(t.getMonth() + 1).padStart(2, '0') + '-' + String(t.getDate()).padStart(2, '0'); };
const initials = (name) => name.split(/\s+/).filter(Boolean).slice(0, 2).map(w => w[0].toUpperCase()).join('');
const isAdmin = () => state.user && state.user.role === 'ADMIN';
const field = (label, input, cls = '') => `<div class="field ${cls}"><label>${esc(label)}</label>${input}</div>`;
const emptyBox = (text, ic = 'inbox') => `<div class="empty">${icon(ic, 40)}<div>${esc(text)}</div></div>`;

// ===================================================================== icons (inline SVG)

const ICONS = {
  home: '<path d="M3 11l9-7 9 7"/><path d="M5 10v10h14V10"/><path d="M10 20v-6h4v6"/>',
  find: '<circle cx="11" cy="11" r="7"/><path d="M21 21l-4.3-4.3"/><path d="M11 8v3l2 2"/>',
  study: '<path d="M4 19V6a2 2 0 0 1 2-2h12v15"/><path d="M4 19a2 2 0 0 0 2 2h12"/><path d="M9 8h6M9 12h6"/>',
  fix: '<path d="M14.7 6.3a4 4 0 0 0-5.4 5.4L3 18l3 3 6.3-6.3a4 4 0 0 0 5.4-5.4l-2.5 2.5-2.4-.6-.6-2.4z"/>',
  desk: '<path d="M9 4L3 6v14l6-2 6 2 6-2V4l-6 2-6-2z"/><path d="M9 4v14M15 6v14"/>',
  records: '<path d="M8 3h8l4 4v14H4V3h4z"/><path d="M8 11h8M8 15h8M8 7h4"/>',
  report: '<path d="M4 20V10M10 20V4M16 20v-7M22 20H2"/>',
  logout: '<path d="M15 4h4v16h-4"/><path d="M10 16l4-4-4-4M14 12H4"/>',
  plus: '<path d="M12 5v14M5 12h14"/>',
  x: '<path d="M6 6l12 12M18 6L6 18"/>',
  check: '<path d="M5 12l5 5L20 7"/>',
  alert: '<circle cx="12" cy="12" r="9"/><path d="M12 8v5M12 16v.5"/>',
  info: '<circle cx="12" cy="12" r="9"/><path d="M12 11v5M12 8v.5"/>',
  pin: '<path d="M12 21s-7-6.2-7-12a7 7 0 0 1 14 0c0 5.8-7 12-7 12z"/><circle cx="12" cy="9" r="2.5"/>',
  calendar: '<rect x="3" y="5" width="18" height="16" rx="2"/><path d="M3 10h18M8 3v4M16 3v4"/>',
  clock: '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>',
  user: '<circle cx="12" cy="8" r="4"/><path d="M4 21c1.5-4 4.5-6 8-6s6.5 2 8 6"/>',
  swap: '<path d="M7 4v16M4 7l3-3 3 3M17 20V4M14 17l3 3 3-3"/>',
  route: '<circle cx="6" cy="19" r="2"/><circle cx="18" cy="5" r="2"/><path d="M8 19h7a3.5 3.5 0 0 0 0-7H9a3.5 3.5 0 0 1 0-7h7"/>',
  walk: '<circle cx="13" cy="4" r="2"/><path d="M10 21l2-6-3-3 1-5 4 3 3 1M9 12l-2 3"/>',
  sparkle: '<path d="M12 3l1.8 4.7L18.5 9.5l-4.7 1.8L12 16l-1.8-4.7L5.5 9.5l4.7-1.8z"/><path d="M19 15l.8 2.2L22 18l-2.2.8L19 21l-.8-2.2L16 18l2.2-.8z"/>',
  send: '<path d="M4 12l16-8-6 16-2-6-8-2z"/>',
  trash: '<path d="M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13"/>',
  edit: '<path d="M4 20h4L19 9l-4-4L4 16v4z"/>',
  inbox: '<path d="M3 13h5l2 3h4l2-3h5"/><path d="M5 5h14l2 8v6H3v-6z"/>',
  star: '<path d="M12 3l2.7 5.6 6.1.9-4.4 4.3 1 6.1L12 17l-5.4 2.9 1-6.1L3.2 9.5l6.1-.9z" fill="currentColor"/>',
  bolt: '<path d="M13 2L4 14h7l-1 8 9-12h-7z"/>',
  drop: '<path d="M12 3s6 6.5 6 11a6 6 0 0 1-12 0c0-4.5 6-11 6-11z"/>',
  chair: '<path d="M6 3v9h12V3M5 12h14v3H5zM7 15v6M17 15v6"/>',
  wifi: '<path d="M2 9a15 15 0 0 1 20 0M5 12.5a10 10 0 0 1 14 0M8.5 16a5 5 0 0 1 7 0"/><circle cx="12" cy="19.5" r="1"/>',
  snow: '<path d="M12 2v20M4 7l16 10M20 7L4 17"/>',
  dots: '<circle cx="5" cy="12" r="1.6"/><circle cx="12" cy="12" r="1.6"/><circle cx="19" cy="12" r="1.6"/>',
  download: '<path d="M12 4v11M7 10l5 5 5-5M5 20h14"/>',
  list: '<path d="M9 6h11M9 12h11M9 18h11"/><path d="M4 6l1 1 2-2M4 12l1 1 2-2M4 18l1 1 2-2"/>',
  target: '<circle cx="12" cy="12" r="8"/><circle cx="12" cy="12" r="3"/><path d="M12 2v3M12 19v3M2 12h3M19 12h3"/>'
};
function icon(name, size = 20) {
  return `<svg width="${size}" height="${size}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"
    stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${ICONS[name] || ''}</svg>`;
}
const CAT_ICON = { ELECTRICAL: 'bolt', PLUMBING: 'drop', FURNITURE: 'chair', INTERNET: 'wifi', AIRCOND: 'snow', OTHER: 'dots' };
const pretty = (s) => String(s || '').toLowerCase().replace(/_/g, ' ').replace(/\b\w/g, c => c.toUpperCase());

function statusBadge(s) {
  const map = {
    OPEN: 'b-blue', CLAIM_PENDING: 'b-orange', CLAIMED: 'b-green', RESOLVED: 'b-gray',
    BOOKED: 'b-green', WAITLISTED: 'b-orange', CANCELLED: 'b-gray',
    PENDING: 'b-orange', IN_PROGRESS: 'b-blue', DONE: 'b-green', CLOSED: 'b-gray'
  };
  return `<span class="badge ${map[s] || 'b-gray'}">${esc(pretty(s))}</span>`;
}

// ===================================================================== login

function renderLogin(mode = 'login') {
  if (map) { map.remove(); map = null; }
  $('#app').innerHTML = `
    <div class="login">
      <div class="login-art">
        <div class="bgmap"></div><div class="shade"></div>
        <div class="row" style="gap:12px">
          <div class="brand-logo">${logoSvg()}</div>
          <div><b style="font-size:18px">UM CampusHub</b><div style="color:#b8c5ee;font-size:13px">Universiti Malaya</div></div>
        </div>
        <div>
          <h1>Every campus service, in one place.</h1>
          <p>Report lost items, book a study room, fix your hostel room and find your way around campus,
             with an AI assistant that knows UM's places and procedures.</p>
          <div class="feature-list">
            <div class="feature"><b>CampusFind</b><span>Lost &amp; found with verified claims</span></div>
            <div class="feature"><b>StudySpace</b><span>Room booking with automatic waitlist</span></div>
            <div class="feature"><b>CampusFix</b><span>Hostel repairs you can track</span></div>
            <div class="feature"><b>CampusDesk</b><span>Campus map, routes, checklists &amp; AI</span></div>
          </div>
        </div>
        <div style="color:#9fb0e0;font-size:12px">WIX1002 FOP Hackathon · Campus Life &amp; Student Services · SDG 4 &amp; 11</div>
      </div>
      <div class="login-panel">
        <div class="login-card">
          <div class="tabs" style="margin-bottom:22px">
            <button class="tab ${mode === 'login' ? 'active' : ''}" data-mode="login">Log in</button>
            <button class="tab ${mode === 'register' ? 'active' : ''}" data-mode="register">Create student account</button>
          </div>
          ${mode === 'login' ? `
            <h2>Welcome back</h2>
            <p class="muted" style="margin:0 0 22px">Log in with your student ID or admin ID.</p>
            <form id="login-form" class="stack" style="gap:14px">
              ${field('User ID', '<input class="input" name="id" placeholder="e.g. 25000001" required>')}
              ${field('Password', '<input class="input" name="password" type="password" placeholder="Your password" required>')}
              <button class="btn block" style="padding:12px">Log in</button>
            </form>
            <div class="demo">Demo accounts:
              <button data-demo="25000001|pass123">Student 25000001</button>
              <button data-demo="A001|admin123">Admin A001</button>
            </div>` : `
            <h2>Create a student account</h2>
            <p class="muted" style="margin:0 0 22px">Admins are set up by the university, so only students register here.</p>
            <form id="register-form" class="stack" style="gap:14px">
              ${field('Matric number', '<input class="input" name="id" placeholder="8 digits, e.g. 25001234" inputmode="numeric" maxlength="8" required>')}
              ${field('Full name', '<input class="input" name="name" required>')}
              ${field('Residential college', '<select class="input" name="hostel" id="reg-hostel"><option value="">Loading…</option></select>')}
              ${field('Password', '<input class="input" name="password" type="password" required>')}
              <button class="btn block" style="padding:12px">Create account</button>
            </form>`}
        </div>
      </div>
    </div>`;
  $$('[data-mode]').forEach(b => b.onclick = () => renderLogin(b.dataset.mode));
  $$('[data-demo]').forEach(b => b.onclick = () => {
    const [id, pw] = b.dataset.demo.split('|');
    $('[name=id]').value = id;
    $('[name=password]').value = pw;
  });
  const lf = $('#login-form');
  if (lf) lf.onsubmit = async (e) => {
    e.preventDefault();
    const f = Object.fromEntries(new FormData(lf).entries());
    try {
      const r = await post('login', f);
      state.user = r.user;
      location.hash = '#/home';
      renderShell();
    } catch (err) { toast(err.message, 'err'); }
  };
  const rf = $('#register-form');
  if (rf) {
    api('hostels').then(h => {
      $('#reg-hostel').innerHTML = '<option value="">Choose your college…</option>' +
        h.hostels.map(k => `<option>${esc(k)}</option>`).join('') + `<option value="${esc(h.offCampus)}">Off campus</option>`;
    }).catch(() => {});
  }
  if (rf) rf.onsubmit = async (e) => {
    e.preventDefault();
    try {
      const r = await post('register', Object.fromEntries(new FormData(rf).entries()));
      toast(r.message, 'ok');
      renderLogin('login');
    } catch (err) { toast(err.message, 'err'); }
  };
}

function logoSvg() {
  return `<svg width="24" height="24" viewBox="0 0 32 32"><path d="M7 22V11l9-5 9 5v11" fill="none" stroke="#f5b82e"
    stroke-width="2.6" stroke-linejoin="round"/><rect x="13" y="15" width="6" height="8" rx="1" fill="#f5b82e"/></svg>`;
}

// ===================================================================== shell & router

const PAGES = {
  home: { title: 'Home', icon: 'home', sub: 'Overview of your campus services' },
  find: { title: 'CampusFind', icon: 'find', sub: 'Lost & found: post items and claim what is yours' },
  study: { title: 'StudySpace', icon: 'study', sub: 'Book a study room, or join the waitlist when it is full' },
  fix: { title: 'CampusFix', icon: 'fix', sub: 'Report hostel facility problems and track the repair' },
  desk: { title: 'CampusDesk', icon: 'desk', sub: 'Campus map, walking routes, errand checklists and the AI assistant' },
  records: { title: 'My Records', icon: 'records', sub: 'Everything you have done across the four services' },
  reports: { title: 'Reports', icon: 'report', sub: 'Module reports, saved to the reports/ folder on export' }
};

function navOrder() {
  return isAdmin() ? ['home', 'find', 'study', 'fix', 'desk', 'reports'] : ['home', 'find', 'study', 'fix', 'desk', 'records'];
}

function renderShell() {
  const u = state.user;
  $('#app').innerHTML = `
    <div class="shell">
      <aside class="sidebar">
        <div class="brand"><div class="brand-logo">${logoSvg()}</div>
          <div><b>UM CampusHub</b><small>${isAdmin() ? 'Admin console' : 'Student portal'}</small></div></div>
        <div class="nav-label">Menu</div>
        ${navOrder().map(p => `<a class="nav-item" href="#/${p}" data-page="${p}">${icon(PAGES[p].icon)}<span>${PAGES[p].title}</span></a>`).join('')}
        <div class="sidebar-foot">Java backend · plain arrays · text files<br>Map data © OpenStreetMap contributors</div>
      </aside>
      <div class="main">
        <header class="topbar">
          <div><h1 id="page-title"></h1><div class="sub" id="page-sub"></div></div>
          <div class="spacer"></div>
          <div class="user-chip"><div class="avatar">${esc(initials(u.name))}</div>
            <div class="who"><b>${esc(u.name)}</b><small>${esc(u.id)} · ${u.role === 'ADMIN' ? 'Admin' : 'Student'}${u.extra ? ' · ' + esc(u.extra) : ''}</small></div></div>
          <button class="btn secondary" id="logout">${icon('logout', 16)} Log out</button>
        </header>
        <main class="content" id="page"></main>
      </div>
    </div>`;
  $('#logout').onclick = async () => {
    try { await post('logout'); } catch (e) { /* ignore */ }
    state = createSessionState();
    location.hash = '';
    renderLogin();
  };
  route();
}

function route() {
  if (!state.user) return;
  const p = (location.hash.replace('#/', '') || 'home').split('?')[0];
  state.page = navOrder().includes(p) ? p : 'home';
  $$('.nav-item').forEach(a => a.classList.toggle('active', a.dataset.page === state.page));
  $('#page-title').textContent = PAGES[state.page].title;
  $('#page-sub').textContent = PAGES[state.page].sub;
  if (map) { map.remove(); map = null; }
  $('#page').innerHTML = '<div class="muted">Loading…</div>';
  renderPage();
}
window.addEventListener('hashchange', route);

async function renderPage() {
  if (!state.user) return;
  const previous = $('#page');
  // Give each render its own element so late responses cannot replace the current screen.
  const el = previous.cloneNode(false);
  previous.replaceWith(el);
  try {
    const fn = { home: pageHome, find: pageFind, study: pageStudy, fix: pageFix, desk: pageDesk,
      records: pageRecords, reports: pageReports }[state.page];
    await fn(el);
  } catch (e) {
    el.innerHTML = `<div class="card card-pad">${emptyBox(e.message, 'alert')}</div>`;
  }
}

// ===================================================================== home

async function pageHome(el) {
  if (isAdmin()) return adminHome(el);
  const [rec, mine, fix, errs] = await Promise.all([api('records'), api('study/mine'), api('fix/tickets'), api('desk/errands')]);
  const today = todayLocal();
  const upcoming = mine.bookings.filter(b => (b.status === 'BOOKED' || b.status === 'WAITLISTED') && b.date >= today)
    .sort((a, b) => (a.date + a.slot).localeCompare(b.date + b.slot));
  const openTickets = fix.tickets.filter(t => t.status !== 'DONE').length;
  const myFind = rec.records.filter(r => r.type === 'LOST_ITEM').length;
  const activeErr = errs.errands.filter(e => !e.complete).length;
  const recent = rec.records.slice().sort((a, b) => b.created.localeCompare(a.created)).slice(0, 6);
  el.innerHTML = `
    <div class="hero"><h2>${esc(state.user.welcome)}</h2>
      <p>${upcoming.length ? `Your next study session: ${esc(upcoming[0].roomId)} on ${fmtDate(upcoming[0].date)}, ${esc(upcoming[0].time)}.`
        : 'No study room booked yet. Need a quiet place? Book one in StudySpace.'}</p></div>
    <div class="grid grid-4">
      ${moduleCard('find', 'b-purple', '#7a3fd1', myFind, 'posts & claims', 'Lost something? Found something?')}
      ${moduleCard('study', 'b-green', '#12925a', upcoming.length, 'upcoming bookings', 'Book rooms up to 7 days ahead')}
      ${moduleCard('fix', 'b-orange', '#d97a06', openTickets, 'open repair tickets', 'Report a hostel problem')}
      ${moduleCard('desk', 'b-blue', '#2453d6', activeErr, 'checklists in progress', 'Map, routes & AI assistant')}
    </div>
    <div class="grid grid-2">
      <div class="card card-pad"><div class="row between"><h2>Upcoming bookings</h2>
        <a class="btn ghost sm" href="#/study">Open StudySpace</a></div>
        <div class="list">${upcoming.length ? upcoming.slice(0, 5).map(b => `
          <div class="list-row"><div class="date-box"><small>${dayName(b.date)}</small><b>${b.date.slice(8)}</b></div>
            <div class="grow"><div class="t">${esc(b.roomId)} · ${esc(b.time)}</div>
            <div class="s">${fmtDate(b.date)}${b.status === 'WAITLISTED' ? ' · waitlist #' + b.position : ''}</div></div>
            ${statusBadge(b.status)}</div>`).join('') : emptyBox('No upcoming bookings', 'calendar')}</div></div>
      <div class="card card-pad"><div class="row between"><h2>Recent activity</h2>
        <a class="btn ghost sm" href="#/records">All records</a></div>
        <div class="list">${recent.length ? recent.map(r => `
          <div class="list-row"><div class="module-icon" style="width:36px;height:36px;background:${typeColor(r.type)[1]};color:${typeColor(r.type)[0]}">
            ${icon(typeIcon(r.type), 18)}</div>
            <div class="grow"><div class="t">${esc(r.summary)}</div><div class="s">${esc(r.id)} · ${fmtDate(r.created)}</div></div></div>`).join('')
          : emptyBox('Nothing yet. Try one of the services above!')}</div></div>
    </div>`;
  $$('.module-card').forEach(c => c.onclick = () => { location.hash = '#/' + c.dataset.go; });
}

function moduleCard(page, badge, color, n, label, hint) {
  return `<div class="card module-card" data-go="${page}">
    <div class="module-icon" style="background:${color}1a;color:${color}">${icon(PAGES[page].icon, 22)}</div>
    <div><b>${PAGES[page].title}</b><div class="muted small">${esc(hint)}</div></div>
    <div class="row" style="align-items:baseline;gap:8px"><span class="big">${n}</span><span class="muted small">${esc(label)}</span></div>
  </div>`;
}
const typeIcon = (t) => ({ LOST_ITEM: 'find', BOOKING: 'study', REPAIR: 'fix', ERRAND: 'list' })[t] || 'records';
const typeColor = (t) => ({ LOST_ITEM: ['#7a3fd1', '#f0e8fd'], BOOKING: ['#2453d6', '#e8eefc'], REPAIR: ['#d97a06', '#fff1dc'],
  ERRAND: ['#12925a', '#e3f5ec'] })[t] || ['#5d667e', '#eef0f5'];

async function adminHome(el) {
  const [pending, items, fix, rooms, places] = await Promise.all([
    api('find/pending'), api('find/items'), api('fix/tickets'), api('study/rooms'), api('desk/places')]);
  const count = (s) => fix.tickets.filter(t => t.status === s).length;
  const avgUsage = rooms.rooms.length ? rooms.rooms.reduce((a, r) => a + r.usage, 0) / rooms.rooms.length : 0;
  el.innerHTML = `
    <div class="hero"><h2>${esc(state.user.welcome)}</h2>
      <p>${pending.items.length} claim(s) waiting for review · ${count('PENDING')} new repair ticket(s).</p></div>
    <div class="grid grid-4">
      ${statCard('Claims to review', pending.items.length, 'find', '#7a3fd1')}
      ${statCard('Open lost & found posts', items.items.filter(i => i.status === 'OPEN').length, 'inbox', '#2453d6')}
      ${statCard('Repairs pending / in progress', count('PENDING') + ' / ' + count('IN_PROGRESS'), 'fix', '#d97a06')}
      ${statCard("Today's room usage", Math.round(avgUsage * 100) + '%', 'study', '#12925a')}
    </div>
    <div class="grid grid-2">
      <div class="card card-pad"><div class="row between"><h2>Claims waiting for you</h2><a class="btn ghost sm" href="#/find">Review</a></div>
        <div class="list">${pending.items.length ? pending.items.map(i => `<div class="list-row">
          <div class="grow"><div class="t">${esc(i.name)} <span class="muted small">(${esc(i.id)})</span></div>
          <div class="s">Claimed by ${esc(i.claimantId)} · proof: ${esc(i.proof)}</div></div>${statusBadge(i.status)}</div>`).join('')
          : emptyBox('No claims waiting', 'check')}</div></div>
      <div class="card card-pad"><div class="row between"><h2>Newest repair tickets</h2><a class="btn ghost sm" href="#/fix">Manage</a></div>
        <div class="list">${fix.tickets.filter(t => t.status !== 'DONE').slice(-5).reverse().map(t => `<div class="list-row">
          <div class="module-icon" style="width:36px;height:36px;background:#fff1dc;color:#d97a06">${icon(CAT_ICON[t.category] || 'fix', 18)}</div>
          <div class="grow"><div class="t">${esc(t.hostel)} ${esc(t.roomNo)} · ${esc(pretty(t.category))}</div>
          <div class="s">${esc(t.description)}</div></div>${statusBadge(t.status)}</div>`).join('') || emptyBox('All repairs are done', 'check')}</div></div>
    </div>
    <div class="card card-pad"><h2>Campus at a glance</h2><p class="hint">${rooms.rooms.length} study rooms · ${places.places.length} campus places
      (${places.places.filter(p => p.onMap).length} on the map) · ${items.items.length} lost &amp; found posts · ${fix.tickets.length} repair tickets</p>
      <div class="grid grid-4">${rooms.rooms.map(r => `<div><div class="row between small"><b>${esc(r.name)}</b><span class="muted">${Math.round(r.usage * 100)}%</span></div>
        <div class="usage"><div style="width:${Math.round(r.usage * 100)}%"></div></div></div>`).join('')}</div></div>`;
}
function statCard(label, value, ic, color) {
  return `<div class="card stat"><div class="row between"><span class="label">${esc(label)}</span>
    <span style="color:${color}">${icon(ic, 20)}</span></div><div class="value">${esc(value)}</div></div>`;
}

// ===================================================================== CampusFind

async function pageFind(el) {
  const s = state.find;
  const admin = isAdmin();
  const tabs = admin ? `<div class="tabs"><button class="tab ${s.tab === 'browse' ? 'active' : ''}" data-tab="browse">All posts</button>
    <button class="tab ${s.tab === 'pending' ? 'active' : ''}" data-tab="pending">Claims to review</button></div>` : '';
  if (admin && s.tab === 'pending') {
    const p = await api('find/pending');
    el.innerHTML = `${tabs}<div class="grid grid-auto">${p.items.length ? p.items.map(i => `
      <div class="card item-card">${itemHead(i)}
        <div class="proof"><b>Claimed by ${esc(i.claimantId)}</b><br>Proof: ${esc(i.proof)}</div>
        <div class="muted small">Item description: ${esc(i.description)}</div>
        <div class="actions"><button class="btn success sm" data-approve="${esc(i.id)}">${icon('check', 15)} Approve</button>
          <button class="btn secondary sm" data-reject="${esc(i.id)}">${icon('x', 15)} Reject</button></div></div>`).join('')
      : `<div class="card card-pad" style="grid-column:1/-1">${emptyBox('No claims to review. Nice!', 'check')}</div>`}</div>`;
    bindFindTabs(el);
    $$('[data-approve]', el).forEach(b => b.onclick = () => act(post('find/approve', { itemId: b.dataset.approve })));
    $$('[data-reject]', el).forEach(b => b.onclick = () => act(post('find/reject', { itemId: b.dataset.reject })));
    return;
  }
  const data = await api('find/items', { q: s.q });
  const list = data.items.filter(i => s.kind === 'ALL' || (s.kind === 'MINE' ? i.mine || i.claimedByMe : i.kind === s.kind));
  el.innerHTML = `${tabs}
    <div class="row">
      <div class="search">${icon('find', 18)}<input class="input" id="find-q" placeholder="Search by item, description or place…" value="${esc(s.q)}"></div>
      <div class="chips">${['ALL', 'LOST', 'FOUND'].concat(admin ? [] : ['MINE']).map(k =>
        `<button class="chip ${s.kind === k ? 'active' : ''}" data-kind="${k}">${{ ALL: 'All', LOST: 'Lost', FOUND: 'Found', MINE: 'Mine' }[k]}</button>`).join('')}</div>
      ${admin ? '' : `<button class="btn" id="post-item">${icon('plus', 16)} Post an item</button>`}
    </div>
    <div class="grid grid-auto">${list.length ? list.map(i => findCard(i, admin)).join('')
      : `<div class="card card-pad" style="grid-column:1/-1">${emptyBox(s.q ? 'No items match "' + s.q + '"' : 'No items here yet')}</div>`}</div>`;
  bindFindTabs(el);
  const q = $('#find-q', el);
  let timer;
  q.oninput = () => { clearTimeout(timer); timer = setTimeout(() => { if (!q.isConnected) return; s.q = q.value; renderPage().then(() => {
    const n = $('#find-q'); if (n) { n.focus(); n.setSelectionRange(n.value.length, n.value.length); } }); }, 300); };
  $$('[data-kind]', el).forEach(b => b.onclick = () => { s.kind = b.dataset.kind; renderPage(); });
  if ($('#post-item', el)) $('#post-item', el).onclick = postItemDialog;
  $$('[data-claim]', el).forEach(b => b.onclick = () => claimDialog(list.find(i => i.id === b.dataset.claim)));
  $$('[data-resolve]', el).forEach(b => b.onclick = () => act(post('find/resolve', { itemId: b.dataset.resolve })));
  $$('[data-del-item]', el).forEach(b => b.onclick = () => confirmBox('Delete this post?',
    'Post ' + esc(b.dataset.delItem) + ' will be removed for everyone.', 'Delete', () => post('find/delete', { itemId: b.dataset.delItem })));
}
function bindFindTabs(el) {
  $$('[data-tab]', el).forEach(b => b.onclick = () => { state.find.tab = b.dataset.tab; renderPage(); });
}
function itemHead(i) {
  const lost = i.kind === 'LOST';
  return `<div class="row between"><span class="tag" style="background:${lost ? '#fdeaea' : '#e3f5ec'};color:${lost ? '#d33a3a' : '#12925a'}">
    ${lost ? 'LOST' : 'FOUND'}</span>${statusBadge(i.status)}</div>
    <div class="title">${esc(i.name)}</div>`;
}
function findCard(i, admin) {
  let actions = '';
  if (!admin && i.kind === 'FOUND' && !i.mine && i.status === 'OPEN') {
    actions += `<button class="btn sm" data-claim="${esc(i.id)}">This is mine, claim it</button>`;
  }
  if (!admin && i.kind === 'LOST' && i.mine && i.status !== 'RESOLVED') {
    actions += `<button class="btn success sm" data-resolve="${esc(i.id)}">${icon('check', 15)} I found it</button>`;
  }
  if (admin) actions += `<button class="btn secondary sm" data-del-item="${esc(i.id)}">${icon('trash', 15)} Delete</button>`;
  let note = '';
  if (i.claimedByMe) note = `<div class="note-box">${i.status === 'CLAIMED' ? 'Your claim was approved. Collect it from the finder or the admin office.' : 'Your claim is waiting for an admin to check it.'}</div>`;
  else if (i.mine) note = `<div class="muted small">Posted by you</div>`;
  return `<div class="card item-card">${itemHead(i)}
    ${i.photo ? `<img class="item-photo" style="max-width:100%;height:140px;object-fit:contain" src="data:image/jpeg;base64,${esc(i.photo)}" alt="Photo of ${esc(i.name)}">` : ''}
    <div class="muted small">${esc(i.description)}</div>
    <div class="item-meta">${icon('pin', 15)}<span>${esc(i.location)}</span>${icon('calendar', 15)}<span>${i.kind === 'LOST' ? 'Lost' : 'Found'} on ${fmtDate(i.eventDate)}</span>
      ${icon('info', 15)}<span>${esc(i.id)}${admin ? ' · by ' + esc(i.ownerId) : ''}</span></div>
    ${note}<div class="actions">${actions}</div></div>`;
}
async function attachPhoto(f, file) {
      if (file) {
        if (file.size > 10 * 1024 * 1024) throw new Error('Choose a photo under 10 MB.');
        const bitmap = await createImageBitmap(file);
        const canvas = document.createElement('canvas');
        const scale = Math.min(1, 400 / Math.max(bitmap.width, bitmap.height));
        canvas.width = Math.max(1, Math.round(bitmap.width * scale));
        canvas.height = Math.max(1, Math.round(bitmap.height * scale));
        canvas.getContext('2d').drawImage(bitmap, 0, 0, canvas.width, canvas.height);
        bitmap.close();
        for (const quality of [0.8, 0.55, 0.3, 0.12]) {
          f.photo = canvas.toDataURL('image/jpeg', quality).split(',')[1];
          if (f.photo.length <= 24000) break;
        }
      }
}

function postItemDialog() {
  modal({
    title: 'Post a lost or found item', sub: 'Other students can search for it. Found items can be claimed with proof.',
    okText: 'Post item',
    body: `<div class="form-grid">
      <div class="field full"><label>What happened?</label><div class="chips">
        <label class="chip active" data-k="LOST"><input type="radio" name="kind" value="LOST" checked hidden>I lost something</label>
        <label class="chip" data-k="FOUND"><input type="radio" name="kind" value="FOUND" hidden>I found something</label></div></div>
      ${field('Item photo (optional)', '<input class="input" type="file" accept="image/jpeg,image/png,image/webp" id="item-photo">', 'full')}
      ${field('Item name', '<input class="input" name="itemName" placeholder="e.g. Black umbrella" required>', 'full')}
      ${field('Description', '<textarea class="input" name="description" placeholder="Colour, brand, stickers… (for found items keep one detail secret to check claims)"></textarea>', 'full')}
      ${field('Where', '<input class="input" name="location" placeholder="e.g. FSKTM Lab 3">')}
      ${field('When', `<input class="input" type="date" name="eventDate" value="${todayLocal()}" max="${todayLocal()}">`)}
    </div>`,
    onOk: async (f, form) => {
      const file = form.querySelector('#item-photo').files[0];
      await attachPhoto(f,file);
      return post('find/post', f);
    }
  });
  $$('#modal-form [data-k]').forEach(l => l.onclick = () => {
    $$('#modal-form [data-k]').forEach(x => x.classList.toggle('active', x === l));
  });
}
function claimDialog(i) {
  modal({
    title: 'Claim "' + i.name + '"', sub: 'Describe something only the owner would know. An admin compares it with the item before approving.',
    okText: 'Send claim',
    body: field('Your proof of ownership', '<textarea class="input" name="proof" required placeholder="e.g. There is a scratch under the lid and my initials C.W.X. inside"></textarea>'),
    onOk: (f) => post('find/claim', { itemId: i.id, proof: f.proof })
  });
}

// ===================================================================== StudySpace

async function pageStudy(el) {
  const s = state.study;
  const first = await api('study/rooms', s.date ? { date: s.date } : {});
  s.date = first.date;
  const admin = isAdmin();
  const mine = admin ? { bookings: [] } : await api('study/mine');
  const days = [];
  for (let k = 0; k <= first.maxDaysAhead; k++) days.push(addDays(first.today, k));
  const myActive = mine.bookings.filter(b => b.status !== 'CANCELLED' && b.date >= first.today)
    .sort((a, b) => (a.date + a.slot).localeCompare(b.date + b.slot));
  const history = mine.bookings.filter(b => !myActive.includes(b)).sort((a, b) => b.date.localeCompare(a.date));
  const mineHere = (roomId, slot) => myActive.find(b => b.roomId === roomId && b.date === s.date && b.slot === slot);

  el.innerHTML = `
    <div class="card card-pad">
      <div class="row between" style="margin-bottom:14px"><div><h2>Choose a day</h2>
        <p class="hint" style="margin:0">Bookings open up to ${first.maxDaysAhead} days ahead · max ${first.maxPerDay} bookings or waitlist places per day.</p></div>
        <div class="legend"><span><i style="background:#e3f5ec"></i>Seats free</span><span><i style="background:#fff1dc"></i>Almost full</span>
          <span><i style="background:#fdeaea"></i>Full · join waitlist</span><span><i style="background:#eef0f5"></i>Closed</span></div></div>
      <div class="chips">${days.map(d => `<button class="chip ${d === s.date ? 'active' : ''}" data-day="${d}">
        ${d === first.today ? 'Today' : dayName(d)}<small>${fmtDate(d).replace(/ \d{4}$/, '')}</small></button>`).join('')}</div>
    </div>
    <div class="card card-pad" style="overflow-x:auto">
      <h2>Rooms on ${fmtDate(s.date)}</h2><p class="hint">${admin ? 'Seats booked per time slot.' : 'Click a slot to book it. Full slots let you join the waitlist: you get the seat automatically when someone cancels.'}</p>
      <table class="slot-table"><thead><tr><th class="room">Room</th>${first.slots.map(t => `<th>${esc(t)}</th>`).join('')}</tr></thead>
      <tbody>${first.rooms.map(r => `<tr><td class="room"><b>${esc(r.name)}</b><span>${esc(r.location)} · ${r.capacity} seats · ${esc(r.id)}</span>
        <div class="usage" title="Usage today"><div style="width:${Math.round(r.usage * 100)}%"></div></div></td>
        ${r.booked.map((n, k) => slotCell(r, n, k + 1, mineHere(r.id, k + 1))).join('')}</tr>`).join('')}</tbody></table>
      ${first.rooms.length ? '' : emptyBox('No study rooms yet')}
    </div>
    ${admin ? await roomAdminCard() : `
    <div class="grid grid-2">
      <div class="card card-pad"><h2>My upcoming bookings</h2><div class="list">${myActive.length ? myActive.map(b => bookingRow(b, true)).join('')
        : emptyBox('No upcoming bookings', 'calendar')}</div></div>
      <div class="card card-pad"><h2>History</h2><div class="list">${history.length ? history.slice(0, 8).map(b => bookingRow(b, false)).join('')
        : emptyBox('No past bookings yet', 'clock')}</div></div>
    </div>`}`;
  $$('[data-day]', el).forEach(b => b.onclick = () => { s.date = b.dataset.day; renderPage(); });
  if (!admin) {
    $$('[data-slot]', el).forEach(c => c.onclick = () => {
      const r = first.rooms.find(x => x.id === c.dataset.room);
      slotDialog(r, Number(c.dataset.slot), first, mineHere(r.id, Number(c.dataset.slot)));
    });
    $$('[data-cancel]', el).forEach(b => b.onclick = () => confirmBox('Cancel this booking?',
      'If someone is on the waitlist, they will get the seat.', 'Cancel booking', () => post('study/cancel', { bookingId: b.dataset.cancel })));
  } else {
    bindRoomAdmin(el, first.rooms);
  }
}
function slotCell(r, n, slot, mine) {
  if (r.status !== 'OPEN') return `<td><div class="cell closed">Closed</div></td>`;
  const left = r.capacity - n;
  const cls = left <= 0 ? 'full' : left <= Math.max(1, Math.floor(r.capacity / 4)) ? 'busy' : 'free';
  const label = mine ? (mine.status === 'BOOKED' ? '✓ Yours' : 'Waitlist #' + mine.position) : left <= 0 ? 'Full' : left + ' left';
  return `<td><div class="cell ${cls}" data-room="${esc(r.id)}" data-slot="${slot}" ${mine ? 'style="outline:2px solid #2453d6"' : ''}>
    ${label}<small>${n}/${r.capacity}</small></div></td>`;
}
function bookingRow(b, canCancel) {
  return `<div class="list-row"><div class="date-box"><small>${dayName(b.date)}</small><b>${b.date.slice(8)}</b></div>
    <div class="grow"><div class="t">${esc(b.roomId)} · ${esc(b.time)}</div>
    <div class="s">${esc(b.id)} · ${fmtDate(b.date)}${b.status === 'WAITLISTED' ? ' · you are #' + b.position + ' on the waitlist' : ''}</div></div>
    ${statusBadge(b.status)}${canCancel ? `<button class="btn secondary sm" data-cancel="${esc(b.id)}">Cancel</button>` : ''}</div>`;
}
function slotDialog(r, slot, info, mine) {
  const n = r.booked[slot - 1];
  const left = r.capacity - n;
  const time = info.slots[slot - 1];
  const summary = `<div class="list">
    <div class="list-row">${icon('study', 18)}<div class="grow"><div class="t">${esc(r.name)}</div><div class="s">${esc(r.location)}</div></div></div>
    <div class="list-row">${icon('calendar', 18)}<div class="grow"><div class="t">${fmtDate(info.date)} (${dayName(info.date)})</div><div class="s">${esc(time)}</div></div></div>
    <div class="list-row">${icon('user', 18)}<div class="grow"><div class="t">${left > 0 ? left + ' of ' + r.capacity + ' seats free' : 'All ' + r.capacity + ' seats are taken'}</div></div></div></div>`;
  if (mine) {
    modal({ title: 'You already have this slot', body: summary + `<p class="muted small">Status: ${esc(pretty(mine.status))} (${esc(mine.id)}).</p>`,
      okText: 'Cancel this booking', okClass: 'danger', cancelText: 'Close', onOk: () => post('study/cancel', { bookingId: mine.id }) });
  } else if (left > 0) {
    modal({ title: 'Book this slot?', body: summary, okText: 'Book seat', okClass: 'success',
      onOk: () => post('study/book', { roomId: r.id, date: info.date, slot }) });
  } else {
    modal({ title: 'This slot is full', sub: 'Join the waitlist and you will get a seat automatically if someone cancels.', body: summary,
      okText: 'Join waitlist', onOk: () => post('study/waitlist', { roomId: r.id, date: info.date, slot }) });
  }
}
async function roomAdminCard() {
  return `<div class="card card-pad"><div class="row between"><div><h2>Manage rooms</h2>
    <p class="hint" style="margin:0">Raising capacity moves waitlisted students into the new seats automatically.</p></div>
    <button class="btn" id="add-room">${icon('plus', 16)} Add room</button></div>
    <table class="data" style="margin-top:10px"><thead><tr><th>ID</th><th>Name</th><th>Location</th><th>Seats</th><th>Status</th><th></th></tr></thead>
    <tbody id="room-rows"></tbody></table></div>`;
}
function bindRoomAdmin(el, rooms) {
  $('#room-rows', el).innerHTML = rooms.map(r => `<tr><td>${esc(r.id)}</td><td><b>${esc(r.name)}</b></td><td>${esc(r.location)}</td>
    <td>${r.capacity}</td><td>${statusBadge(r.status)}</td><td style="text-align:right">
    <button class="btn secondary sm" data-edit-room="${esc(r.id)}">${icon('edit', 14)} Edit</button>
    <button class="btn secondary sm" data-del-room="${esc(r.id)}">${icon('trash', 14)}</button></td></tr>`).join('');
  const form = (r) => `<div class="form-grid">
    ${field('Room name', `<input class="input" name="name" value="${esc(r ? r.name : '')}" required>`, 'full')}
    ${field('Location', `<input class="input" name="location" value="${esc(r ? r.location : '')}" required>`, 'full')}
    ${field('Seats (1-100)', `<input class="input" type="number" min="1" max="100" name="capacity" value="${r ? r.capacity : 6}">`)}
    ${r ? field('Status', `<select class="input" name="status"><option ${r.status === 'OPEN' ? 'selected' : ''}>OPEN</option><option ${r.status === 'CLOSED' ? 'selected' : ''}>CLOSED</option></select>`) : ''}
  </div>`;
  $('#add-room', el).onclick = () => modal({ title: 'Add a study room', body: form(null), okText: 'Add room', onOk: (f) => post('study/addRoom', f) });
  $$('[data-edit-room]', el).forEach(b => b.onclick = () => {
    const r = rooms.find(x => x.id === b.dataset.editRoom);
    modal({ title: 'Edit ' + r.name, body: form(r), onOk: (f) => post('study/updateRoom', Object.assign({ roomId: r.id }, f)) });
  });
  $$('[data-del-room]', el).forEach(b => b.onclick = () => confirmBox('Delete room ' + b.dataset.delRoom + '?',
    'Rooms with current or future bookings cannot be deleted; set them to CLOSED instead.', 'Delete',
    () => post('study/deleteRoom', { roomId: b.dataset.delRoom })));
}

// ===================================================================== CampusFix

function stepper(status) {
  const steps = ['PENDING', 'IN_PROGRESS', 'DONE'];
  const at = steps.indexOf(status);
  return `<div class="stepper">${steps.map((st, k) => `${k ? `<div class="bar ${k <= at ? 'done' : ''}"></div>` : ''}
    <div class="st ${k < at || (k === at && st === 'DONE') ? 'done' : k === at ? 'now' : ''}"><div class="dot">${k < at || st === 'DONE' && k === at ? '✓' : k + 1}</div>${pretty(st)}</div>`).join('')}</div>`;
}
function starsHtml(n, interactive, id) {
  let out = `<span class="stars ${interactive ? '' : 'static'}">`;
  for (let k = 1; k <= 5; k++) {
    out += interactive ? `<button data-rate="${esc(id)}" data-v="${k}" title="${k} star${k > 1 ? 's' : ''}">${icon('star', 20)}</button>`
      : `<span class="${k <= n ? 'on' : ''}" style="color:${k <= n ? '#f5a524' : '#d3d9e6'}">${icon('star', 16)}</span>`;
  }
  return out + '</span>';
}

async function pageFix(el) {
  const s = state.fix;
  const admin = isAdmin();
  const data = await api('fix/tickets');
  if (admin) {
    const list = data.tickets.filter(t => !s.status || t.status === s.status).slice().reverse();
    el.innerHTML = `<div class="chips">${['', ...data.statuses].map(st => `<button class="chip ${s.status === st ? 'active' : ''}" data-st="${st}">
      ${st ? pretty(st) : 'All'} (${data.tickets.filter(t => !st || t.status === st).length})</button>`).join('')}</div>
      <div class="grid grid-auto">${list.length ? list.map(t => ticketCard(t, true)).join('')
        : `<div class="card card-pad" style="grid-column:1/-1">${emptyBox('No tickets with this status', 'check')}</div>`}</div>`;
    $$('[data-st]', el).forEach(b => b.onclick = () => { s.status = b.dataset.st; renderPage(); });
    $$('[data-next]', el).forEach(b => b.onclick = () => {
      const t = data.tickets.find(x => x.id === b.dataset.next);
      const next = data.statuses[data.statuses.indexOf(t.status) + 1];
      modal({ title: 'Move ' + t.id + ' to ' + pretty(next), sub: 'Tickets move one step at a time: Pending → In progress → Done.',
        body: field('Note for the student (optional)', `<textarea class="input" name="note" placeholder="${next === 'DONE' ? 'e.g. Replaced the faulty socket' : 'e.g. Technician will come on Friday morning'}"></textarea>`),
        okText: 'Move to ' + pretty(next), onOk: (f) => post('fix/update', { ticketId: t.id, status: next, note: f.note }) });
    });
    return;
  }
  const mine = data.tickets.slice().reverse();
  el.innerHTML = `<div class="grid" style="grid-template-columns:380px minmax(0,1fr);align-items:start">
    <div class="card card-pad"><h2>Report a problem</h2><p class="hint">The hostel office sees it right away.</p>
      <form id="fix-form" class="stack" style="gap:14px">
        <div class="form-grid">${field('Residential college', `<select class="input" name="hostel" required>${(data.myHostel && data.hostels.includes(data.myHostel) ? '' : '<option value="">Choose…</option>') +
          data.hostels.map(k => `<option ${k === data.myHostel ? 'selected' : ''}>${esc(k)}</option>`).join('')}</select>`)}
          ${field('Room no.', '<input class="input" name="roomNo" placeholder="e.g. B-3-12" required>')}</div>
        <div class="field"><label>Category</label><div class="cat-grid">${data.categories.map(c => `<button type="button" class="cat ${s.category === c ? 'active' : ''}" data-cat="${c}">
          ${icon(CAT_ICON[c] || 'dots', 20)}${pretty(c)}</button>`).join('')}</div></div>
        ${field('Damage photo (optional)', '<input class="input" id="repair-photo" type="file" accept="image/png,image/jpeg,image/webp">')}
        ${field('What is wrong?', '<textarea class="input" name="description" placeholder="e.g. The ceiling light flickers and then goes off" required></textarea>')}
        <button class="btn">${icon('send', 16)} Submit ticket</button>
      </form></div>
    <div class="stack" style="gap:14px"><h2 style="margin:0">My tickets</h2>${mine.length ? mine.map(t => ticketCard(t, false)).join('')
      : `<div class="card card-pad">${emptyBox('No tickets yet. Hopefully nothing is broken!', 'check')}</div>`}</div></div>`;
  $$('[data-cat]', el).forEach(b => b.onclick = () => {
    s.category = b.dataset.cat;
    $$('[data-cat]', el).forEach(x => x.classList.toggle('active', x === b));
  });
  $('#fix-form', el).onsubmit = (e) => {
    e.preventDefault();
    const form = e.target;
    const fields = Object.assign({category:s.category}, Object.fromEntries(new FormData(form)));
    const button = form.querySelector('button:not([type=button])');
    button.disabled = true;
    act(attachPhoto(fields, form.querySelector('#repair-photo').files[0])
      .then(() => post('fix/submit', fields))).finally(() => { button.disabled = false; });
  };
  $$('[data-rate]', el).forEach(b => {
    b.onmouseenter = () => $$(`[data-rate="${b.dataset.rate}"]`, el).forEach(x => x.classList.toggle('on', Number(x.dataset.v) <= Number(b.dataset.v)));
    b.onclick = () => act(post('fix/rate', { ticketId: b.dataset.rate, rating: b.dataset.v }));
  });
}
function ticketCard(t, admin) {
  const nextBtn = admin && t.status !== 'DONE'
    ? `<button class="btn sm" data-next="${esc(t.id)}">Move to ${t.status === 'PENDING' ? 'In progress' : 'Done'}</button>` : '';
  let rating = '';
  if (t.status === 'DONE') {
    rating = t.rated ? `<div class="row small muted">Rating ${starsHtml(t.rating, false)}</div>`
      : admin ? '<div class="muted small">Not rated yet</div>'
        : `<div class="row small"><b>How was the repair?</b>${starsHtml(0, true, t.id)}</div>`;
  }
  return `<div class="card item-card">
    <div class="row between"><div class="row"><div class="module-icon" style="width:38px;height:38px;background:#fff1dc;color:#d97a06">
      ${icon(CAT_ICON[t.category] || 'dots', 19)}</div><div><b>${esc(pretty(t.category))}</b>
      <div class="muted small">${esc(t.id)} · ${esc(t.hostel)} ${esc(t.roomNo)}${admin ? ' · ' + esc(t.ownerId) : ''}</div></div></div>
      <span class="muted small">${fmtDate(t.created)}</span></div>
    <div>${esc(t.description)}</div>${t.photo ? `<img class="repair-photo" style="max-width:100%;height:140px;object-fit:contain" alt="Reported damage" src="data:image/jpeg;base64,${esc(t.photo)}">` : ''}${stepper(t.status)}
    ${t.note && t.note !== '-' ? `<div class="note-box"><b>Hostel office:</b> ${esc(t.note)}</div>` : ''}
    ${rating}${nextBtn ? `<div class="actions">${nextBtn}</div>` : ''}</div>`;
}

// ===================================================================== CampusDesk

async function pageDesk(el) {
  const d = state.desk;
  if (map) { map.remove(); map = null; }
  const admin = isAdmin();
  const tabs = [['map', 'Map & routes'], ['guides', 'Errand checklists'], ['ai', 'Ask AI']].concat(admin ? [['manage', 'Places & routes']] : []);
  el.innerHTML = `<div class="tabs">${tabs.map(([k, t]) => `<button class="tab ${d.tab === k ? 'active' : ''}" data-dtab="${k}">${t}</button>`).join('')}</div>
    <div id="desk-body"></div>`;
  $$('[data-dtab]', el).forEach(b => b.onclick = () => { d.tab = b.dataset.dtab; if (map) { map.remove(); map = null; } renderPage(); });
  const body = $('#desk-body', el);
  if (d.tab === 'map') return deskMap(body);
  if (d.tab === 'guides') return deskGuides(body);
  if (d.tab === 'ai') return deskAI(body);
  return deskManage(body);
}

// ---- map (Google Maps embedded in the page; routes are drawn on the same map)

async function deskMap(body) {
  const d = state.desk;
  const pl = await api('desk/places');
  if (!body.isConnected) return;
  const places = pl.places;
  const embedKey = document.querySelector('meta[name="maps-embed-key"]')?.content.trim();
  const SUFFIX = ', Universiti Malaya, Kuala Lumpur';
  const shortName = (n) => n.replace(/\s*\(.*\)\s*$/, '').trim();
  // "to" can arrive as a place id (from "Show on map" in the errand checklists)
  const known = places.find(p => p.id === d.to);
  if (known) d.to = shortName(known.name);
  if (d.from && places.find(p => p.id === d.from)) d.from = shortName(places.find(p => p.id === d.from).name);
  d.coords = d.coords || '';

  body.innerHTML = `
    <div class="map-layout">
      <div class="card map-wrap"><iframe id="gmap" title="Google Maps" loading="lazy" referrerpolicy="strict-origin-when-cross-origin" allowfullscreen></iframe></div>
      <div class="map-side">
        <div class="card card-pad">
          <h2>Directions</h2>
          <p class="hint">Type a starting place or use your location, add a destination, and the route opens on this map.</p>
          <datalist id="campus-places">${places.map(p => `<option value="${esc(shortName(p.name))}">`).join('')}</datalist>
          <div class="route-form">
            ${field('From', `<input class="input" id="r-from" list="campus-places" placeholder="Starting place" autocomplete="off" value="${esc(d.from || '')}">`)}
            ${field('To', `<input class="input" id="r-to" list="campus-places" placeholder="e.g. Main Library or Faculty of Law" autocomplete="off" value="${esc(d.to || '')}">`)}
            <button class="swap-btn" id="r-swap" title="Swap start and destination">${icon('swap', 18)}</button>
          </div>
          <div class="row" style="margin-top:10px"><button class="btn secondary sm" id="use-location">${icon('target', 15)} Use my location</button><span role="status" id="location-status" class="muted small"></span></div>
          <label style="display:block;margin-top:10px">Travel mode<select class="input" id="r-mode">
            <option value="walking">Walking</option><option value="transit">Public transport</option><option value="driving">Driving</option></select></label>
          <div class="row" style="margin-top:12px"><button class="btn" id="r-go" style="flex:1">${icon('route', 16)} Show route</button>
            <button class="btn secondary" id="r-clear">Clear</button></div>
          <div class="actions" style="margin-top:12px;display:flex;gap:10px;flex-wrap:wrap;align-items:center">
            <a id="open-gmaps" class="small" target="_blank" rel="noopener noreferrer">Open in Google Maps app</a>
            <a class="small" href="https://jpphb.um.edu.my/img/Pengangkutan/Oct.24/JADUAL%20SHUTTLE%202024.pdf" target="_blank" rel="noopener noreferrer">UM shuttle schedule (2024 PDF)</a>
            <button class="btn ghost sm" id="ask-place">Ask AI about this place</button></div>
        </div>
        <div class="card card-pad" id="route-note"></div>
      </div>
    </div>`;

  const frame = $('#gmap', body), fromIn = $('#r-from', body), toIn = $('#r-to', body), modeSel = $('#r-mode', body);
  const status = $('#location-status', body), openLink = $('#open-gmaps', body), note = $('#route-note', body);
  frame.style.cssText = 'position:absolute;inset:0;width:100%;height:100%;border:0;border-radius:var(--radius)';
  const isCoords = (t) => /^-?\d+(\.\d+)?\s*,\s*-?\d+(\.\d+)?$/.test(t);
  const withCampus = (t) => (isCoords(t) ? t : shortName(t) + SUFFIX);
  const startText = () => d.coords || (fromIn.value.trim() ? withCampus(fromIn.value.trim()) : '');

  let routeVersion = 0;
  function showHome() {
    routeVersion++;
    frame.src = embedKey
      ? 'https://www.google.com/maps/embed/v1/place?' + new URLSearchParams({ key: embedKey, q: 'Universiti Malaya, Kuala Lumpur', zoom: '16' })
      : 'https://maps.google.com/maps?' + new URLSearchParams({ q: 'Universiti Malaya, Kuala Lumpur', z: '16', output: 'embed' });
    openLink.href = 'https://www.google.com/maps/search/?' + new URLSearchParams({ api: '1', query: 'Universiti Malaya, Kuala Lumpur' });
    note.innerHTML = '<h2>Route</h2>' + emptyBox('Choose a start and a destination, then press Show route.', 'walk');
  }

  async function showRoute() {
    const version = ++routeVersion;
    const from = startText(), to = toIn.value.trim() ? withCampus(toIn.value.trim()) : '';
    d.from = fromIn.value.trim(); d.to = toIn.value.trim(); d.mode = modeSel.value;
    if (!to) { toast('Enter a destination.', 'warn'); toIn.focus(); return; }
    if (!from) { toast('Enter a starting place or press Use my location.', 'warn'); fromIn.focus(); return; }
    const mode = modeSel.value;
    frame.src = embedKey
      ? 'https://www.google.com/maps/embed/v1/directions?' + new URLSearchParams({ key: embedKey, origin: from, destination: to, mode })
      : 'https://maps.google.com/maps?' + new URLSearchParams({ saddr: from, daddr: to, dirflg: { walking: 'w', transit: 'r', driving: 'd' }[mode], output: 'embed' });
    openLink.href = 'https://www.google.com/maps/dir/?' + new URLSearchParams({ api: '1', origin: from, destination: to, travelmode: mode });
    note.innerHTML = `<h2>Route</h2><div class="total-box">${icon('route', 28)}<div>
      <div style="font-size:13px;opacity:.85">${esc(d.coords ? 'My current location' : shortName(fromIn.value))} → ${esc(shortName(toIn.value))}</div>
      <b>${{ walking: 'Walking', transit: 'Public transport', driving: 'Driving' }[mode]}</b></div></div>
      <p class="hint" style="margin-top:10px">Steps and travel time are shown on the map. Use the panel inside the map to switch between route options.</p>`;
    if (mode === 'transit') {
      const guide = document.createElement('section');
      guide.setAttribute('aria-live', 'polite');
      guide.textContent = 'Checking UM shuttle routes…';
      note.append(guide);
      try {
        const trip = await api('desk/shuttle', { from: d.coords || d.from, to: d.to });
        if (!body.isConnected || version !== routeVersion) return;
        guide.innerHTML = `<h3>UM campus shuttle</h3><p>${esc(trip.text)}</p>
          <a class="small" href="${esc(trip.source)}" target="_blank" rel="noopener noreferrer">UM route guide (2024)</a>
          <span class="small muted"> · Check current service before travelling.</span>`;
      } catch (error) {
        guide.textContent = 'Shuttle guide unavailable. ' + error.message;
      }
    }
  }

  modeSel.value = d.mode || 'walking';
  fromIn.oninput = () => { d.coords = ''; status.textContent = ''; };
  $('#r-go', body).onclick = showRoute;
  $('#r-swap', body).onclick = () => {
    if (d.coords) { toIn.value = ''; fromIn.value = ''; d.coords = ''; status.textContent = ''; return; }
    const f = fromIn.value; fromIn.value = toIn.value; toIn.value = f;
    if (fromIn.value.trim() && toIn.value.trim()) showRoute();
  };
  $('#r-clear', body).onclick = () => { d.from = d.to = d.coords = ''; fromIn.value = toIn.value = ''; status.textContent = ''; showHome(); };
  [fromIn, toIn].forEach(i => i.addEventListener('keydown', e => { if (e.key === 'Enter') showRoute(); }));
  $('#use-location', body).onclick = () => {
    if (!navigator.geolocation) { status.textContent = 'Location not supported. Type your starting place.'; return; }
    status.textContent = 'Locating…';
    navigator.geolocation.getCurrentPosition(({ coords }) => {
      d.coords = coords.latitude.toFixed(6) + ',' + coords.longitude.toFixed(6);
      fromIn.value = 'My current location'; status.textContent = 'Location ready';
      if (toIn.value.trim()) showRoute();
    }, () => { status.textContent = 'Location unavailable. Type your starting place.'; }, { timeout: 10000 });
  };
  $('#ask-place', body).onclick = async () => {
    const name = toIn.value.trim();
    if (!name) { toIn.focus(); return; }
    const question = modeSel.value === 'transit'
      ? 'Which UM shuttle can I take ' + (fromIn.value.trim() && !d.coords ? 'from ' + fromIn.value.trim() + ' ' : '') + 'to ' + name + '? Where do I board and get off?'
      : 'How can I get to ' + name + ' at Universiti Malaya?';
    state.desk.tab = 'ai';
    await renderPage();
    const input = $('#chat-q');
    if (input) { input.value = question.slice(0, 300); input.focus(); }
  };

  if (d.from || d.to) { if (startText() && toIn.value.trim()) showRoute(); else showHome(); } else showHome();
}

// ---- errand guides & checklists

async function deskGuides(body) {
  const admin = isAdmin();
  const [g, e, pl] = await Promise.all([api('desk/guides'), admin ? { errands: [] } : api('desk/errands'), admin ? api('desk/places') : { places: [] }]);
  const started = (gid) => e.errands.find(x => x.guideId === gid);
  body.innerHTML = `
    ${admin ? '' : `<div class="card card-pad"><h2>My checklists</h2><p class="hint">Tick each step as you go. Your progress is saved.</p>
      <div class="grid grid-2">${e.errands.length ? e.errands.map(x => `<div class="card card-pad" style="box-shadow:none">
        <div class="row between"><b>${esc(x.title || x.guideId)}</b>${x.complete ? '<span class="badge b-green">Complete</span>' : `<span class="muted small">${x.doneCount}/${x.stepCount} done</span>`}</div>
        <div class="progress" style="margin:10px 0"><div style="width:${x.stepCount ? Math.round(100 * x.doneCount / x.stepCount) : 0}%"></div></div>
        ${x.steps.map((s, k) => `<div class="check-row ${x.done[k] ? 'done' : ''}" data-err="${esc(x.id)}" data-step="${k + 1}">
          <div class="check-box">${x.done[k] ? icon('check', 14) : ''}</div><div class="txt">${esc(s)}</div></div>`).join('')}
      </div>`).join('') : `<div style="grid-column:1/-1">${emptyBox('No checklists yet. Start one from a guide below.', 'list')}</div>`}</div></div>`}
    <div class="card card-pad"><div class="row between"><div><h2>Errand guides</h2>
      <p class="hint" style="margin:0">Step-by-step guides for common campus errands.</p></div>
      ${admin ? `<button class="btn" id="add-guide">${icon('plus', 16)} Add guide</button>` : ''}</div>
      <div class="grid grid-auto" style="margin-top:14px">${g.guides.map(x => `<div class="card item-card" style="box-shadow:none">
        <div class="row between"><span class="badge b-blue">${esc(x.id)}</span><span class="muted small">${x.steps.length} steps</span></div>
        <div class="title">${esc(x.title)}</div>
        <div class="item-meta">${icon('pin', 15)}<span>${esc(x.placeName)}</span></div>
        <ol class="step-list">${x.steps.map(s => `<li>${esc(s)}</li>`).join('')}</ol>
        <div class="actions">${admin ? `<button class="btn secondary sm" data-del-guide="${esc(x.id)}">${icon('trash', 14)} Delete</button>`
          : started(x.id) ? '<span class="badge b-green">In your checklists</span>'
            : `<button class="btn sm" data-start="${esc(x.id)}">${icon('list', 15)} Start checklist</button>`}
          <button class="btn ghost sm" data-goto="${esc(x.placeId)}">${icon('route', 15)} Show on map</button></div></div>`).join('')}</div></div>`;
  $$('[data-step]', body).forEach(r => r.onclick = () => act(post('desk/toggle', { errandId: r.dataset.err, step: r.dataset.step })));
  $$('[data-start]', body).forEach(b => b.onclick = () => act(post('desk/start', { guideId: b.dataset.start })));
  $$('[data-goto]', body).forEach(b => b.onclick = () => {
    state.desk.tab = 'map'; state.desk.to = b.dataset.goto; state.desk.plan = null; state.desk.clickStep = 0;
    toast('Destination set. Now choose where you start.', 'warn');
    renderPage();
  });
  $$('[data-del-guide]', body).forEach(b => b.onclick = () => confirmBox('Delete guide ' + b.dataset.delGuide + '?',
    'Students who started this checklist keep their progress record.', 'Delete', () => post('desk/deleteGuide', { guideId: b.dataset.delGuide })));
  if ($('#add-guide', body)) $('#add-guide', body).onclick = () => modal({
    title: 'Add an errand guide', okText: 'Add guide',
    body: `<div class="stack" style="gap:14px">${field('Title', '<input class="input" name="title" placeholder="e.g. Apply for a hostel room change" required>')}
      ${field('Where it happens', `<select class="input" name="placeId">${pl.places.map(p => `<option value="${esc(p.id)}">${esc(p.name)}</option>`).join('')}</select>`)}
      ${field('Steps (one per line)', '<textarea class="input" name="steps" rows="6" placeholder="Fill in the form on the portal\nGet your warden to sign it\nSubmit at the college office"></textarea>')}</div>`,
    onOk: (f) => post('desk/addGuide', { title: f.title, placeId: f.placeId, steps: f.steps.split('\n').map(s => s.trim()).filter(Boolean).join(';') })
  });
}

// ---- AI assistant

async function deskAI(body) {
  const ideas = ['How do I get from KK8 to the Main Library?', 'Where can I see a doctor on campus?',
    'What do I need to do to change my hostel room?', 'How do I open a bank account as a student?', 'Which UM shuttle goes from FSKTM to UM Clinic?'];
  body.innerHTML = `<div class="card chat">
    <div class="row" style="padding:16px 20px;border-bottom:1px solid var(--line)"><div class="module-icon" style="background:#e8eefc;color:#2453d6">${icon('sparkle', 22)}</div>
      <div><b>CampusDesk AI assistant</b><div class="muted small">Powered by ILMU · answers use UM's campus places and errand guides · max 300 characters</div></div></div>
    <div class="chat-log" id="chat-log"></div>
    <div class="suggestions" id="chat-ideas">${state.chat.length ? '' : ideas.map(q => `<button class="chip" data-q="${esc(q)}">${esc(q)}</button>`).join('')}</div>
    <form class="chat-input" id="chat-form"><input class="input" id="chat-q" maxlength="300" placeholder="Ask about campus places, routes or procedures…" autocomplete="off">
      <button class="btn" id="chat-send">${icon('send', 16)} Ask</button></form></div>`;
  const log = $('#chat-log', body);
  const drawChat = () => {
    log.innerHTML = state.chat.length ? state.chat.map(m => `<div class="msg ${m.who}">${m.who === 'user' ? '' :
      `<div class="from">${m.who === 'warn' ? 'Assistant unavailable' : 'CampusDesk AI'}</div>`}${m.typing ? '<span class="typing"><span></span><span></span><span></span></span>' : esc(m.text)}</div>`).join('')
      : `<div class="empty">${icon('sparkle', 40)}<div>Ask anything about getting around UM.<br>If the AI is offline, everything else still works.</div></div>`;
    log.scrollTop = log.scrollHeight;
  };
  drawChat();
  const ask = async (q) => {
    q = q.trim();
    if (!q) return;
    $('#chat-ideas').innerHTML = '';
    state.chat.push({ who: 'user', text: q });
    const pending = { who: 'bot', typing: true };
    state.chat.push(pending);
    drawChat();
    $('#chat-send').disabled = true;
    try {
      const r = await post('desk/ask', { question: q });
      pending.typing = false;
      if (r.ok) { pending.text = r.answer.replace(/\*\*(.+?)\*\*/g, '$1').replace(/^#+\s*/gm, ''); } else { pending.who = 'warn'; pending.text = r.message; }
    } catch (e) {
      pending.typing = false; pending.who = 'warn'; pending.text = e.message;
    }
    if ($('#chat-send')) { $('#chat-send').disabled = false; drawChat(); }
  };
  $('#chat-form', body).onsubmit = (e) => { e.preventDefault(); const i = $('#chat-q'); ask(i.value); i.value = ''; };
  $$('[data-q]', body).forEach(b => b.onclick = () => ask(b.dataset.q));
  $('#chat-q', body).focus();
}

// ---- admin: places & routes

async function deskManage(body) {
  const [pl, rt] = await Promise.all([api('desk/places'), api('desk/routes')]);
  const name = (id) => { const p = pl.places.find(x => x.id === id); return p ? p.name : id; };
  body.innerHTML = `<div class="grid grid-2" style="align-items:start">
    <div class="card card-pad"><div class="row between"><h2>Places</h2><button class="btn sm" id="add-place">${icon('plus', 15)} Add place</button></div>
      <table class="data" style="margin-top:10px"><thead><tr><th>ID</th><th>Name</th><th>Map</th><th></th></tr></thead><tbody>
      ${pl.places.map(p => `<tr><td>${esc(p.id)}</td><td><b>${esc(p.name)}</b><div class="muted small">${esc(p.hours)}</div></td>
        <td>${p.onMap ? '<span class="badge b-green">On map</span>' : '<span class="badge b-orange">Not placed</span>'}</td>
        <td style="text-align:right"><button class="btn secondary sm" data-del-place="${esc(p.id)}">${icon('trash', 14)}</button></td></tr>`).join('')}
      </tbody></table><p class="hint" style="margin-top:12px">To put a place on the map, open the Campus map tab and use "Place".</p></div>
    <div class="card card-pad"><div class="row between"><h2>Routes</h2><button class="btn sm" id="add-route">${icon('plus', 15)} Add route</button></div>
      <table class="data" style="margin-top:10px"><thead><tr><th>Between</th><th>Walk</th><th></th></tr></thead><tbody>
      ${rt.routes.map(r => `<tr><td><b>${esc(name(r.from))}</b> ↔ <b>${esc(name(r.to))}</b><div class="muted small">${esc(r.directions)}</div></td>
        <td>${r.minutes} min</td><td style="text-align:right"><button class="btn secondary sm" data-del-route="${esc(r.from)}|${esc(r.to)}">${icon('trash', 14)}</button></td></tr>`).join('')}
      </tbody></table></div></div>`;
  const opts = pl.places.map(p => `<option value="${esc(p.id)}">${esc(p.name)}</option>`).join('');
  $('#add-place', body).onclick = () => modal({
    title: 'Add a campus place', okText: 'Add place',
    body: `<div class="stack" style="gap:14px">${field('Name', '<input class="input" name="name" required>')}
      ${field('Description', '<input class="input" name="description">')}${field('Opening hours', '<input class="input" name="openingHours" placeholder="e.g. Mon-Fri 8:30am-5pm">')}
      ${field('Note', '<input class="input" name="note">')}</div>`,
    onOk: (f) => post('desk/addPlace', f)
  });
  $('#add-route', body).onclick = () => modal({
    title: 'Add a walking route', sub: 'Routes added here feed the offline walking guide and the AI assistant.', okText: 'Add route',
    body: `<div class="form-grid">${field('From', `<select class="input" name="from">${opts}</select>`)}${field('To', `<select class="input" name="to">${opts}</select>`)}
      ${field('Directions', '<textarea class="input" name="directions" required></textarea>', 'full')}
      ${field('Walking minutes', '<input class="input" type="number" min="1" max="300" name="minutes" value="5">')}</div>`,
    onOk: (f) => post('desk/addRoute', f)
  });
  $$('[data-del-place]', body).forEach(b => b.onclick = () => confirmBox('Delete ' + name(b.dataset.delPlace) + '?',
    'A place still used by a route or a guide cannot be deleted.', 'Delete', () => post('desk/deletePlace', { placeId: b.dataset.delPlace })));
  $$('[data-del-route]', body).forEach(b => b.onclick = () => {
    const [from, to] = b.dataset.delRoute.split('|');
    confirmBox('Delete this route?', esc(name(from)) + ' ↔ ' + esc(name(to)), 'Delete', () => post('desk/deleteRoute', { from, to }));
  });
}

// ===================================================================== records & reports

async function pageRecords(el) {
  const r = await api('records');
  const list = r.records.slice().sort((a, b) => b.created.localeCompare(a.created) || b.id.localeCompare(a.id));
  const cls = { LOST_ITEM: 't-find', BOOKING: '', REPAIR: 't-fix', ERRAND: 't-desk' };
  const label = { LOST_ITEM: 'CampusFind', BOOKING: 'StudySpace', REPAIR: 'CampusFix', ERRAND: 'CampusDesk' };
  el.innerHTML = `<div class="grid grid-4">${['LOST_ITEM', 'BOOKING', 'REPAIR', 'ERRAND'].map(t =>
      statCard(label[t], list.filter(x => x.type === t).length, typeIcon(t), typeColor(t)[0])).join('')}</div>
    <div class="card card-pad"><h2>Timeline</h2><p class="hint">All records come from one Java method that treats lost items, bookings,
      repairs and errands as one CampusRecord type.</p>
      ${list.length ? `<div class="timeline">${list.map(x => `<div class="tl-item ${cls[x.type] || ''}">
        <div class="row"><span class="badge" style="background:${typeColor(x.type)[1]};color:${typeColor(x.type)[0]}">${label[x.type] || esc(x.type)}</span>
          <span class="muted small">${fmtDate(x.created)} · ${esc(x.id)}</span></div>
        <div style="margin-top:5px;font-weight:600">${esc(x.summary)}</div></div>`).join('')}</div>` : emptyBox('No records yet')}</div>`;
}

async function pageReports(el) {
  const mods = [['find', 'CampusFind'], ['study', 'StudySpace'], ['fix', 'CampusFix'], ['desk', 'CampusDesk']];
  const r = await api('admin/report', { module: state.report });
  el.innerHTML = `<div class="row between"><div class="tabs">${mods.map(([k, t]) => `<button class="tab ${state.report === k ? 'active' : ''}" data-rep="${k}">${t}</button>`).join('')}</div>
      <button class="btn" id="export">${icon('download', 16)} Export all reports to files</button></div>
    <div class="card card-pad"><h2>${mods.find(m => m[0] === state.report)[1]} report</h2><p class="hint">Built live by the module's Java service (buildReport).</p>
      <pre class="report">${esc(r.report)}</pre></div>`;
  $$('[data-rep]', el).forEach(b => b.onclick = () => { state.report = b.dataset.rep; renderPage(); });
  $('#export', el).onclick = async () => {
    try {
      const x = await post('admin/export');
      modal({ title: 'Reports saved', body: '<div class="list">' + x.paths.map(p => `<div class="list-row">${icon('records', 18)}<div class="grow">${esc(p)}</div></div>`).join('') + '</div>',
        cancelText: 'Close' });
    } catch (e) { toast(e.message, 'err'); }
  };
}

// ===================================================================== start

(async function start() {
  try {
    const r = await api('me');
    state.user = r.user;
    renderShell();
  } catch (e) {
    renderLogin();
  }
})();
