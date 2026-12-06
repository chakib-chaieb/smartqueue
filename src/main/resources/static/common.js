// Shared helpers for the SmartQueue web interfaces.
const SQ_KEY = 'sq_token_' + (new URLSearchParams(location.search).get('s') || '');
const SQ = {
  token: localStorage.getItem(SQ_KEY),
  user: null,
  STATUS: { WAITING: 'En attente', CALLED: 'Appelé', IN_PROGRESS: 'En cours', COMPLETED: 'Terminé', CANCELLED: 'Annulé', NO_SHOW: 'Absent' },

  async api(method, path, body) {
    const h = {};
    if (SQ.token) h['Authorization'] = 'Bearer ' + SQ.token;
    if (body !== undefined) h['Content-Type'] = 'application/json';
    const res = await fetch('/api' + path, { method, headers: h, body: body === undefined ? undefined : JSON.stringify(body) });
    const data = res.status === 204 ? null : await res.json().catch(() => null);
    if (res.status === 401 && SQ.token) { SQ.logout(); }
    if (!res.ok) throw new Error((data && data.error) || ('Erreur HTTP ' + res.status));
    return data;
  },

  async login(email, password, expectedRole) {
    const r = await SQ.api('POST', '/auth/login', { email, password });
    if (expectedRole && r.user.role !== expectedRole) throw new Error('Ce compte n\'a pas accès à cet espace.');
    SQ.setSession(r);
  },

  setSession(r) { SQ.token = r.token; SQ.user = r.user; localStorage.setItem(SQ_KEY, r.token); },

  forget() { SQ.token = null; SQ.user = null; localStorage.removeItem(SQ_KEY); },

  logout() { SQ.forget(); if (SQ.ws) SQ.ws.close(); location.reload(); },

  // WebSocket with auto-reconnect; onEvent receives {type: QUEUE_UPDATED | TICKET_UPDATED, ...}
  connect(onEvent) {
    const proto = location.protocol === 'https:' ? 'wss' : 'ws';
    const dot = document.getElementById('live');
    const open = () => {
      SQ.ws = new WebSocket(proto + '://' + location.host + '/ws?token=' + encodeURIComponent(SQ.token));
      SQ.ws.onopen = () => dot && dot.classList.add('on');
      SQ.ws.onmessage = e => { try { onEvent(JSON.parse(e.data)); } catch (_) { /* ignore */ } };
      SQ.ws.onclose = () => { dot && dot.classList.remove('on'); if (SQ.token) setTimeout(open, 3000); };
    };
    open();
  },

  toast(text, kind) {
    let box = document.getElementById('toasts');
    if (!box) { box = SQ.el('div'); box.id = 'toasts'; document.body.append(box); }
    const t = SQ.el('div', undefined, 'toast ' + (kind === true ? 'ok' : kind || 'err'));
    t.append(SQ.el('span', kind === true || kind === 'ok' ? '✓' : kind === 'info' ? 'ℹ' : '⚠'), SQ.el('span', text));
    box.append(t);
    setTimeout(() => t.remove(), 5500);
  },

  el(tag, text, cls) {
    const e = document.createElement(tag);
    if (text !== undefined) e.textContent = text;
    if (cls) e.className = cls;
    return e;
  },

  button(label, fn, cls) {
    const b = SQ.el('button', label, 'btn ' + (cls || ''));
    b.onclick = async () => { b.disabled = true; try { await fn(); } catch (e) { SQ.toast(e.message); } finally { b.disabled = false; } };
    return b;
  },

  chip(status) { return SQ.el('span', SQ.STATUS[status] || status, 'chip ' + status); },
  initials(name) { return (name || '?').split(/\s+/).map(p => p[0]).slice(0, 2).join('').toUpperCase(); },
  fmt(iso) { return iso ? new Date(iso).toLocaleString('fr-FR', { dateStyle: 'short', timeStyle: 'short' }) : ''; },
  time(iso) { return iso ? new Date(iso).toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' }) : ''; },

  // Top bar shared by the three spaces. active: 'client' | 'staff' | 'admin'
  header(active) {
    const q = location.search;
    const h = SQ.el('header', undefined, 'topbar');
    h.innerHTML = `<div class="topbar-in">
      <a class="brand" href="index.html${q}"><span class="logo">SQ</span><span>SmartQueue</span></a>
      <nav class="tabs"><a data-p="client" href="index.html${q}">Citoyen</a><a data-p="staff" href="staff.html${q}">Guichet</a><a data-p="admin" href="admin.html${q}">Administration</a></nav>
      <div class="right"><span id="live" class="live" title="Connexion temps réel"></span>
        <span id="userchip" class="userchip hidden"><span class="avatar" id="avatar"></span><span id="uname"></span></span>
        <button id="logoutBtn" class="btn ghost sm hidden">Déconnexion</button></div></div>`;
    h.querySelector(`[data-p="${active}"]`).classList.add('on');
    document.body.prepend(h);
    h.querySelector('#logoutBtn').onclick = SQ.logout;
  },

  showUser() {
    document.getElementById('avatar').textContent = SQ.initials(SQ.user.fullName);
    document.getElementById('uname').textContent = SQ.user.fullName;
    document.getElementById('userchip').classList.remove('hidden');
    document.getElementById('logoutBtn').classList.remove('hidden');
  }
};
