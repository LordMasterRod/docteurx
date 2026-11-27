/* ═══════════════════════════════════════════════════════════════
   DOCTEUR X — camera.js
   Prise de photo dans l'application, avec changement de caméra
   (arrière pour montrer une lésion ou une boîte de médicament, avant pour soi).
   DX_CAMERA.prendre({ face: 'environment' }) → Promise<File | null>
═══════════════════════════════════════════════════════════════ */

const DX_CAMERA = (() => {
  let modal = null, flux = null, liste = [], index = 0, face = 'environment', resoudre = null, cliche = null;
  const $ = s => modal.querySelector(s);

  const disponible = () => !!navigator.mediaDevices?.getUserMedia;

  function construire() {
    if (modal) return;
    modal = document.createElement('div');
    modal.className = 'modal-backdrop cam-modal';
    modal.setAttribute('role', 'dialog');
    modal.setAttribute('aria-modal', 'true');
    modal.setAttribute('aria-label', 'Prendre une photo');
    modal.innerHTML = `<div class="modal">
      <div class="modal-head"><h3>Prendre une photo</h3><button class="icon-btn" type="button" data-cam="fermer" aria-label="Fermer">${icon('x')}</button></div>
      <div class="modal-body" style="display:grid;gap:14px">
        <div class="cam-stage"><video class="cam-preview" autoplay playsinline muted></video><img class="cam-photo" alt="Photo prise" hidden></div>
        <p class="hint cam-etat" style="margin:0;text-align:center" role="status"></p>
        <div class="cam-tools">
          <button class="btn btn-secondary" type="button" data-cam="changer" hidden>${icon('switch-camera', 'ico-sm')} Changer de caméra</button>
          <button class="btn btn-primary" type="button" data-cam="prendre">${icon('camera', 'ico-sm')} Prendre la photo</button>
          <button class="btn btn-secondary" type="button" data-cam="reprendre" hidden>${icon('refresh', 'ico-sm')} Reprendre</button>
          <button class="btn btn-primary" type="button" data-cam="utiliser" hidden>${icon('check', 'ico-sm')} Utiliser cette photo</button>
        </div>
      </div></div>`;
    modal.addEventListener('click', e => {
      const b = e.target.closest('[data-cam]');
      if (e.target === modal) return terminer(null);
      if (!b) return;
      ({ fermer: () => terminer(null), changer, prendre: capturer, reprendre, utiliser })[b.dataset.cam]?.();
    });
    document.addEventListener('keydown', e => { if (e.key === 'Escape' && modal.classList.contains('show')) terminer(null); });
    document.body.appendChild(modal);
  }

  function arreter() { flux?.getTracks().forEach(t => t.stop()); flux = null; }

  async function ouvrirFlux(contraintes) {
    arreter();
    flux = await navigator.mediaDevices.getUserMedia({ audio: false, video: { width: { ideal: 1920 }, height: { ideal: 1440 }, ...contraintes } });
    const v = $('.cam-preview');
    v.srcObject = flux;
    await v.play?.().catch(() => {});
    const r = flux.getVideoTracks()[0]?.getSettings?.() || {};
    v.classList.toggle('mirror', r.facingMode === 'user');
    $('.cam-etat').textContent = r.facingMode === 'environment' ? 'Caméra arrière' : r.facingMode === 'user' ? 'Caméra avant' : (flux.getVideoTracks()[0]?.label || '');
    try { liste = (await navigator.mediaDevices.enumerateDevices()).filter(d => d.kind === 'videoinput'); } catch { liste = []; }
    const i = liste.findIndex(d => d.deviceId === r.deviceId);
    if (i >= 0) index = i;
    $('[data-cam="changer"]').hidden = liste.length < 2;
  }

  async function changer() {
    const b = $('[data-cam="changer"]');
    b.disabled = true;
    const precedent = flux?.getVideoTracks()[0]?.getSettings?.() || {};
    const suivante = liste[(index + 1) % liste.length];
    try {
      await ouvrirFlux(suivante?.deviceId ? { deviceId: { exact: suivante.deviceId } } : { facingMode: precedent.facingMode === 'user' ? 'environment' : 'user' });
    } catch {
      try { await ouvrirFlux({ facingMode: precedent.facingMode === 'user' ? 'environment' : 'user' }); }
      catch { toast('Impossible de changer de caméra.', 'alert'); try { await ouvrirFlux(precedent.deviceId ? { deviceId: { exact: precedent.deviceId } } : {}); } catch { /* rien */ } }
    }
    b.disabled = false;
  }

  function capturer() {
    const v = $('.cam-preview');
    if (!v.videoWidth) return toast('La caméra n’est pas encore prête.', 'info');
    const c = document.createElement('canvas');
    c.width = v.videoWidth; c.height = v.videoHeight;
    const ctx = c.getContext('2d');
    if (v.classList.contains('mirror')) { ctx.translate(c.width, 0); ctx.scale(-1, 1); }
    ctx.drawImage(v, 0, 0);
    c.toBlob(b => {
      cliche = b;
      const img = $('.cam-photo');
      img.src = URL.createObjectURL(b);
      img.hidden = false; v.hidden = true;
      etapes(true);
    }, 'image/jpeg', 0.9);
  }
  function reprendre() {
    URL.revokeObjectURL($('.cam-photo').src);
    $('.cam-photo').hidden = true; $('.cam-preview').hidden = false; cliche = null;
    etapes(false);
  }
  function etapes(photo) {
    $('[data-cam="prendre"]').hidden = photo;
    $('[data-cam="changer"]').hidden = photo || liste.length < 2;
    $('[data-cam="reprendre"]').hidden = !photo;
    $('[data-cam="utiliser"]').hidden = !photo;
  }
  function utiliser() {
    if (!cliche) return;
    terminer(new File([cliche], `photo-${Date.now()}.jpg`, { type: 'image/jpeg' }));
  }
  function terminer(fichier) {
    arreter();
    if (modal) { modal.classList.remove('show'); reprendreSilencieux(); }
    const r = resoudre; resoudre = null;
    r?.(fichier);
  }
  function reprendreSilencieux() {
    const img = $('.cam-photo');
    if (img.src) URL.revokeObjectURL(img.src);
    img.hidden = true; $('.cam-preview').hidden = false; cliche = null; etapes(false);
  }

  /** Ouvre la caméra (arrière par défaut) ; renvoie le fichier JPEG ou null si l'utilisateur annule. */
  async function prendre(opts = {}) {
    if (!disponible()) { toast(window.isSecureContext === false ? 'La caméra nécessite une connexion sécurisée (https).' : 'Caméra non disponible sur ce navigateur.', 'alert'); return null; }
    construire();
    face = opts.face || 'environment';
    modal.classList.add('show');
    $('.cam-etat').textContent = 'Ouverture de la caméra…';
    etapes(false);
    try { await ouvrirFlux({ facingMode: { ideal: face } }); }
    catch (e) {
      modal.classList.remove('show');
      toast(e.name === 'NotAllowedError' ? 'Autorisez l’accès à la caméra dans votre navigateur.' : 'Aucune caméra disponible.', 'alert');
      return null;
    }
    return new Promise(r => { resoudre = r; });
  }

  return { prendre, disponible };
})();

window.DX_CAMERA = DX_CAMERA;
