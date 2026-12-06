// Login / registration screen shared by the three spaces. Only static text is injected as HTML.
SQ.authView = function (root, o) {
  root.textContent = '';
  const wrap = SQ.el('div', undefined, 'auth');
  const perks = o.perks.map(p => `<li><span>${p[0]}</span>${p[1]}</li>`).join('');
  wrap.innerHTML = `
    <div class="hero">
      <div class="logo" style="background:rgba(255,255,255,.2);box-shadow:none">SQ</div>
      <h1>${o.title}</h1><p>${o.subtitle}</p>
      <ul class="perks">${perks}</ul>
    </div>
    <div class="auth-form">
      ${o.register ? '<div class="seg"><button type="button" id="tabLogin" class="on">Connexion</button><button type="button" id="tabReg">Inscription</button></div>' : '<h2 style="margin-bottom:18px">Connexion</h2>'}
      <div id="authErr" class="form-error hidden"></div>
      <form id="loginForm">
        <div class="field"><label for="le">Adresse e-mail</label><input id="le" type="email" autocomplete="username" placeholder="vous@exemple.com" required></div>
        <div class="field"><label for="lp">Mot de passe</label><input id="lp" type="password" autocomplete="current-password" placeholder="••••••••" required></div>
        <button class="btn block lg" id="loginBtn" type="submit">Se connecter</button>
      </form>
      ${o.register ? `<form id="regForm" class="hidden">
        <div class="field"><label for="rn">Nom complet</label><input id="rn" placeholder="Ahmed Ben Salah" required></div>
        <div class="field"><label for="re">Adresse e-mail</label><input id="re" type="email" placeholder="vous@exemple.com" required></div>
        <div class="field"><label for="rp">Mot de passe (8 caractères minimum)</label><input id="rp" type="password" minlength="8" placeholder="••••••••" required></div>
        <button class="btn block lg" id="regBtn" type="submit">Créer mon compte</button>
      </form>` : ''}
    </div>`;
  root.append(wrap);

  const err = wrap.querySelector('#authErr');
  const fail = e => { err.textContent = e.message; err.classList.remove('hidden'); };
  const $ = id => wrap.querySelector(id);

  $('#loginForm').onsubmit = async ev => {
    ev.preventDefault(); err.classList.add('hidden');
    try { await SQ.login($('#le').value, $('#lp').value, o.role); o.onDone(); } catch (e) { fail(e); }
  };

  if (o.register) {
    const show = reg => {
      $('#loginForm').classList.toggle('hidden', reg); $('#regForm').classList.toggle('hidden', !reg);
      $('#tabLogin').classList.toggle('on', !reg); $('#tabReg').classList.toggle('on', reg); err.classList.add('hidden');
    };
    $('#tabLogin').onclick = () => show(false); $('#tabReg').onclick = () => show(true);
    $('#regForm').onsubmit = async ev => {
      ev.preventDefault(); err.classList.add('hidden');
      try {
        const r = await SQ.api('POST', '/auth/register', { fullName: $('#rn').value, email: $('#re').value, password: $('#rp').value });
        SQ.setSession(r); o.onDone();
      } catch (e) { fail(e); }
    };
  }
};
