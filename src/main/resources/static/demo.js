// Scripted demo: drives the real SmartQueue pages (two iframes) while French subtitles are shown.
// Narration texts live in demo/narration.json. When the video pipeline (demo/make_video.py) runs this page it injects
// window.__AUDIO_MS = {sceneId: milliseconds of voice-over}, so every scene lasts at least as long as its sentence.
// After the run, window.__cues = [{id, start, text}] (ms since window.__t0Epoch) is used to build subtitles and audio.
const D = (() => {
  const $ = id => document.getElementById(id);
  const sleep = ms => new Promise(r => setTimeout(r, ms));
  const ts = Date.now().toString(36);
  const PW = 'DemoPass123';
  const SERVICE = "Renouvellement de carte d'identité";
  const cues = [];
  let t0 = 0, NARR = {};
  const now = () => Date.now() - t0;

  const fmt = ms => { const p = (n, l = 2) => String(Math.max(0, n)).padStart(l, '0');
    return `${p(Math.floor(ms / 3600000))}:${p(Math.floor(ms / 60000) % 60)}:${p(Math.floor(ms / 1000) % 60)},${p(ms % 1000, 3)}`; };
  const srt = () => cues.map((c, i) => `${i + 1}\n${fmt(c.start)} --> ${fmt(i + 1 < cues.length ? cues[i + 1].start - 80 : now())}\n${c.text}\n`).join('\n');

  async function scene(id, minMs, fn) {
    const text = NARR[id] || '';
    $('caption').innerHTML = '';
    if (text) { const s = document.createElement('span'); s.textContent = text; $('caption').append(s); }
    cues.push({ id, start: now(), text });
    const audio = (window.__AUDIO_MS || {})[id] || 0;
    const timer = sleep(Math.max(minMs, audio + 700));
    if (fn) await fn();
    await timer;
  }

  // ---- iframe helpers ----
  const frames = { L: $('fL'), R: $('fR') };
  const doc = k => frames[k].contentDocument;
  const win = k => frames[k].contentWindow;
  const HL = `.demo-hl{outline:4px solid #f59e0b!important;outline-offset:3px;border-radius:10px;transition:outline .1s}
              html{scroll-behavior:smooth}`;

  function layout(mode, lblL, lblR) {
    $('paneR').classList.toggle('hidden', mode === 'single');
    $('lblL').textContent = lblL || ''; $('lblR').textContent = lblR || '';
    $('lblR').style.display = mode === 'single' ? 'none' : '';
  }

  function load(k, url) {
    return new Promise(res => {
      frames[k].onload = () => { const s = doc(k).createElement('style'); s.textContent = HL; doc(k).head.append(s); setTimeout(res, 700); };
      frames[k].src = url;
    });
  }

  async function waitFor(fn, ms = 12000) {
    const end = Date.now() + ms;
    while (Date.now() < end) { try { const v = fn(); if (v) return v; } catch (_) { /* retry */ } await sleep(100); }
    throw new Error('Timeout: ' + fn.toString().slice(0, 120));
  }

  async function mark(el) { el.classList.add('demo-hl'); await sleep(500); el.classList.remove('demo-hl'); }

  async function type(k, sel, text) {
    const el = await waitFor(() => doc(k).querySelector(sel));
    el.scrollIntoView({ block: 'center' }); el.focus(); el.value = '';
    for (const ch of text) { el.value += ch; el.dispatchEvent(new Event('input', { bubbles: true })); await sleep(42); }
  }

  async function click(k, sel) {
    const el = await waitFor(() => doc(k).querySelector(sel));
    el.scrollIntoView({ block: 'center' }); await mark(el); el.click();
  }

  async function clickText(k, text, within) {
    const el = await waitFor(() => {
      const root = within ? [...doc(k).querySelectorAll(within.sel)].find(c => c.textContent.includes(within.text)) : doc(k);
      return root && [...root.querySelectorAll('button')].find(b => b.textContent.trim() === text && !b.disabled);
    });
    el.scrollIntoView({ block: 'center' }); await mark(el); el.click();
  }

  async function pick(k, sel, optionText) {
    const s = await waitFor(() => { const e = doc(k).querySelector(sel); return e && [...e.options].some(o => o.textContent.includes(optionText)) && e; });
    s.value = [...s.options].find(o => o.textContent.includes(optionText)).value;
    s.dispatchEvent(new Event('change', { bubbles: true })); await mark(s);
  }

  const shown = (k, sel) => () => { const e = doc(k).querySelector(sel); return e && !e.classList.contains('hidden'); };
  const has = (k, sel, text) => () => [...doc(k).querySelectorAll(sel)].some(e => e.textContent.includes(text));

  async function card(title, p1, p2) {
    $('cardT').textContent = title; $('cardP1').textContent = p1 || ''; $('cardP2').textContent = p2 || '';
    $('card').style.display = 'flex';
  }
  const hideCard = () => { $('card').style.display = 'none'; };

  async function smoothScroll(k, to, ms) {
    const w = win(k), from = w.scrollY, steps = 30;
    for (let i = 1; i <= steps; i++) { w.scrollTo({ top: from + (to - from) * i / steps, behavior: 'instant' }); await sleep(ms / steps); }
  }

  async function run() {
    NARR = await fetch('demo/narration.json').then(r => r.json());
    t0 = Date.now(); window.__t0Epoch = t0;
    const adminU = '/admin.html?s=a', staffU = '/staff.html?s=e', cA = '/index.html?s=c1', cB = '/index.html?s=c2';
    const emp = `agent-${ts}@demo.local`, ana = `ahmed-${ts}@demo.local`, leila = `leila-${ts}@demo.local`;

    await scene('s01', 5000, () => card('SmartQueue', 'Gestion intelligente des files d\'attente', 'Spring Boot · PostgreSQL · REST · WebSocket · JWT'));
    hideCard();

    layout('single', 'Administrateur');
    await load('L', adminU);
    await scene('s02', 7000, async () => {
      await type('L', '#le', 'admin@test.local'); await type('L', '#lp', 'AdminPass123');
      await click('L', '#loginBtn'); await waitFor(has('L', '.kpis', 'Tickets'));
    });
    await scene('s03', 5500);
    await scene('s04', 7000, async () => {
      await clickText('L', 'Services'); await type('L', '#sn', SERVICE); await type('L', '#sd', 'Services administratifs');
      await click('L', '#addService'); await waitFor(has('L', 'td', SERVICE));
    });
    await scene('s05', 7000, async () => {
      await clickText('L', 'Utilisateurs'); await type('L', '#un', 'Sami Agent'); await type('L', '#ue', emp); await type('L', '#up', PW);
      await click('L', '#addUser'); await waitFor(has('L', 'td', emp));
    });
    await scene('s06', 8000, async () => {
      await clickText('L', 'Guichets'); await type('L', '#cn', 'Guichet 1'); await pick('L', '#cs', SERVICE); await pick('L', '#ce', 'Sami Agent');
      await click('L', '#addCounter'); await waitFor(has('L', 'td', 'Guichet 1'));
    });

    layout('split', 'Citoyen : Ahmed', 'Employé : Sami (Guichet 1)');
    await load('L', cA); await load('R', staffU);
    await scene('s07', 9000, async () => {
      await click('L', '#tabReg'); await type('L', '#rn', 'Ahmed Ben Salah'); await type('L', '#re', ana); await type('L', '#rp', PW);
      await click('L', '#regBtn'); await waitFor(has('L', '#services .service', SERVICE));
    });
    await scene('s08', 6500, async () => {
      await type('R', '#le', emp); await type('R', '#lp', PW);
      await click('R', '#loginBtn'); await waitFor(has('R', '.serving', 'Guichet libre'));
    });
    await scene('s09', 9000, async () => {
      await clickText('L', 'Prendre un ticket', { sel: '#services .service', text: SERVICE });
      await waitFor(has('L', '#active .lbl', 'Mon ticket'));
    });
    await scene('s10', 7500, async () => { await waitFor(has('R', '#queue .row-item', 'SQ-')); });

    layout('split', 'Citoyenne : Leila', 'Employé : Sami (Guichet 1)');
    await load('L', cB);
    await scene('s11', 10500, async () => {
      await click('L', '#tabReg'); await type('L', '#rn', 'Leila Trabelsi'); await type('L', '#re', leila); await type('L', '#rp', PW);
      await click('L', '#regBtn'); await waitFor(has('L', '#services .service', SERVICE));
      await clickText('L', 'Prendre un ticket', { sel: '#services .service', text: SERVICE });
      await waitFor(has('L', '#active .kv', '2e'));
    });

    layout('split', 'Citoyen : Ahmed', 'Employé : Sami (Guichet 1)');
    await load('L', cA);
    await scene('s12', 8500, async () => {
      await clickText('R', 'Appeler le suivant'); await waitFor(has('L', '#active .chip', 'Appelé'));
    });
    await scene('s13', 9500, async () => {
      await clickText('R', 'Commencer le traitement'); await waitFor(has('L', '#active .chip', 'En cours'));
      await sleep(1500);
      await clickText('R', 'Terminer'); await waitFor(has('L', '#history .chip', 'Terminé'));
    });

    layout('split', 'Citoyenne : Leila', 'Employé : Sami (Guichet 1)');
    await load('L', cB);
    await scene('s14', 12000, async () => {
      await waitFor(has('L', '#notes li', 'Votre tour approche'));
      await sleep(3500);
      await clickText('L', 'Annuler mon ticket'); await waitFor(has('L', '#history .chip', 'Annulé'));
    });

    layout('single', 'Contrôle des rôles');
    await scene('s15', 7500, async () => {
      await load('L', '/admin.html?s=c1');
      await waitFor(() => doc('L').querySelector('#toasts .toast'));
    });

    layout('single', 'Administrateur');
    await load('L', adminU);
    await scene('s16', 12000, async () => {
      await waitFor(has('L', '.kpis', 'Tickets'));
      await sleep(3000); await smoothScroll('L', 420, 3500);
    });
    await scene('s17', 7500, async () => {
      await smoothScroll('L', 0, 500); await clickText('L', 'Historique'); await waitFor(has('L', 'td', 'SQ-'));
    });

    await scene('s18', 11000, () => card('9 tests automatisés réussis',
      '10 clients simultanés : 10 numéros distincts · 4 guichets simultanés : 4 tickets différents', 'WebSocket · rôles et sécurité · cycle de vie des tickets'));
    await scene('s19', 6500, () => card('Merci !', 'SmartQueue – Développement d\'Applications Réparties', ''));

    window.__srt = srt(); window.__cues = cues; window.__durationMs = now(); window.__done = true;
  }
  return { run };
})();

(async () => {
  const auto = new URLSearchParams(location.search).has('auto');
  const start = async () => {
    const c = document.getElementById('count');
    if (!auto) for (let i = 3; i > 0; i--) { c.textContent = i; await new Promise(r => setTimeout(r, 1000)); }
    document.getElementById('start').style.display = 'none';
    try { await D.run(); } catch (e) { window.__error = String(e); document.getElementById('caption').textContent = 'Erreur de démo : ' + e.message; }
  };
  document.getElementById('go').onclick = start;
  if (auto) setTimeout(start, 500);
})();
