/* ═══════════════════════════════════════════════════════════════
   DOCTEUR X — consentement.js
   Consentement explicite au traitement des données de santé, demandé avant
   le pré-diagnostic (loi n° 23-010 du 13 mars 2023, Code du numérique).
   Daté, versionné et retirable depuis « Mon compte ».
═══════════════════════════════════════════════════════════════ */
const DX_CONSENT = (() => {
  let attente = null;

  function construire() {
    let m = document.getElementById('consent-modal');
    if (m) return m;
    m = document.createElement('div');
    m.id = 'consent-modal';
    m.className = 'modal-backdrop';
    m.setAttribute('role', 'dialog');
    m.setAttribute('aria-modal', 'true');
    m.setAttribute('aria-labelledby', 'consent-title');
    m.innerHTML = `
      <div class="modal" style="max-width:560px">
        <div class="modal-head"><h3 id="consent-title">Vos données de santé</h3></div>
        <div class="modal-body stack-16" style="font-size:14px;line-height:1.6">
          <p>Le pré-diagnostic vous pose des questions sur vos symptômes. Ces réponses sont des <b>données de santé</b> : nous ne les traitons qu'avec votre accord.</p>
          <ul style="padding-left:18px;display:grid;gap:6px">
            <li>Elles servent uniquement à préparer votre ordonnance et à la faire relire par un médecin vérifié.</li>
            <li>Seuls les médecins vérifiés et l'administration y ont accès ; chaque consultation de dossier est tracée.</li>
            <li>Vous pouvez retirer votre accord à tout moment depuis « Mon compte ».</li>
          </ul>
          <label class="check-line"><input type="checkbox" id="consent-ok"> <span>J'accepte que Docteur X traite mes données de santé pour le pré-diagnostic et la relecture par un médecin, selon la <a class="text-link" href="confidentialite.html" target="_blank" rel="noopener">politique de confidentialité</a>.</span></label>
          <p class="muted" style="font-size:12.5px">Urgence vitale ? Pas besoin de consentement : <a class="text-link" href="urgence.html">alertez l'équipe d'urgence</a>.</p>
        </div>
        <div class="modal-foot">
          <a class="btn btn-ghost" href="home.html">Plus tard</a>
          <button class="btn btn-primary" type="button" id="consent-btn" disabled>Donner mon accord</button>
        </div>
      </div>`;
    document.body.appendChild(m);
    const ok = m.querySelector('#consent-ok'), btn = m.querySelector('#consent-btn');
    ok.addEventListener('change', () => { btn.disabled = !ok.checked; });
    btn.addEventListener('click', async () => {
      btn.disabled = true;
      try {
        const u = await DX_API.post('/compte/consentement');
        DX_API.saveFrom(u);
        m.classList.remove('show');
        toast('Merci : vous pouvez commencer le pré-diagnostic.');
        attente?.(true); attente = null;
      } catch (e) { toast(e.message, 'alert'); btn.disabled = false; }
    });
    return m;
  }

  /** Résout true quand le patient a consenti (immédiatement s'il l'a déjà fait). */
  function exiger() {
    const u = getUser();
    if (!u || u.role !== 'patient' || u.consentementSante) return Promise.resolve(true);
    const m = construire();
    hydrateIcons?.();
    m.classList.add('show');
    setTimeout(() => m.querySelector('#consent-ok')?.focus(), 50);
    return new Promise(res => { attente = res; });
  }

  return { exiger };
})();

/* Date de naissance et sexe : demandés une fois avant le premier pré-diagnostic s'ils manquent au profil
   (comptes créés avant la v4.4.2). Le médecin en a besoin pour prescrire. */
const DX_IDENTITE = (() => {
  let attente = null;
  function construire() {
    let m = document.getElementById('identite-modal');
    if (m) return m;
    m = document.createElement('div');
    m.id = 'identite-modal';
    m.className = 'modal-backdrop';
    m.setAttribute('role', 'dialog');
    m.setAttribute('aria-modal', 'true');
    m.setAttribute('aria-labelledby', 'identite-title');
    m.innerHTML = `
      <div class="modal" style="max-width:480px">
        <div class="modal-head"><h3 id="identite-title">Votre âge et votre sexe</h3></div>
        <form class="modal-body" id="identite-form" style="display:grid;gap:14px">
          <p style="margin:0;font-size:14px;line-height:1.6">Le médecin en a besoin pour adapter la prescription (dose, contre-indications). Ils figureront sur votre ordonnance.</p>
          <div><label class="label" for="id-naissance">Date de naissance</label><input class="input" type="date" id="id-naissance" required></div>
          <div><span class="label" id="id-sexe-lbl">Sexe</span>
            <div class="seg seg-2" role="radiogroup" aria-labelledby="id-sexe-lbl">
              <label><input type="radio" name="id-sexe" value="F" required> <span>Féminin</span></label>
              <label><input type="radio" name="id-sexe" value="M"> <span>Masculin</span></label>
            </div></div>
        </form>
        <div class="modal-foot">
          <a class="btn btn-ghost" href="home.html">Plus tard</a>
          <button class="btn btn-primary" type="submit" form="identite-form" id="identite-btn">Continuer</button>
        </div>
      </div>`;
    document.body.appendChild(m);
    m.querySelector('#id-naissance').max = new Date().toISOString().slice(0, 10);
    m.querySelector('#identite-form').addEventListener('submit', async e => {
      e.preventDefault();
      const dateNaissance = m.querySelector('#id-naissance').value;
      const sexe = m.querySelector('input[name=id-sexe]:checked')?.value;
      if (!dateNaissance || !sexe) return toast('Indiquez votre date de naissance et votre sexe.', 'alert');
      const btn = m.querySelector('#identite-btn'); btn.disabled = true;
      try {
        DX_API.saveFrom(await DX_API.put('/compte', { dateNaissance, sexe }));
        m.classList.remove('show');
        attente?.(true); attente = null;
      } catch (err) { toast(err.message, 'alert'); }
      finally { btn.disabled = false; }
    });
    return m;
  }
  function exiger() {
    const u = getUser();
    if (!u || u.role !== 'patient' || (u.dateNaissance && u.sexe)) return Promise.resolve(true);
    const m = construire();
    m.classList.add('show');
    setTimeout(() => m.querySelector('#id-naissance')?.focus(), 50);
    return new Promise(res => { attente = res; });
  }
  return { exiger };
})();
