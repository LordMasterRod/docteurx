/* ═══════════════════════════════════════════════════════════════
   DOCTEUR X — appel.js
   Appels audio et vidéo de téléconsultation (WebRTC, pair à pair).
   Le serveur gère la sonnerie, l'état, le journal et les notifications ;
   l'offre, la réponse et les candidats ICE transitent par le flux temps réel.
   Chargé automatiquement par sidebar.js pour les patients et les médecins actifs.
═══════════════════════════════════════════════════════════════ */

const DX_CALL = (() => {
  let config = null;
  let etat = null;          // appel courant : { appel, pc, local, distant, file, debut, minuteur, ... }
  let sonnerie = null;      // { arreter() }
  let overlay = null;

  const $ = sel => overlay?.querySelector(sel);
  const libelle = t => t === 'video' ? 'Appel vidéo' : 'Appel audio';

  /* ── Configuration ICE (STUN / TURN) fournie par le serveur ── */
  async function iceServers() {
    if (!config) {
      try { config = await DX_API.get('/appels/config'); }
      catch { config = { iceServers: [{ urls: ['stun:stun.l.google.com:19302'] }], sonnerieSecondes: 45 }; }
    }
    return config.iceServers;
  }

  function supporte() {
    if (!window.RTCPeerConnection || !navigator.mediaDevices?.getUserMedia) {
      toast(window.isSecureContext === false
        ? "Les appels nécessitent une connexion sécurisée (https)."
        : "Votre navigateur ne permet pas les appels. Essayez une version récente de Chrome, Firefox ou Safari.", 'alert');
      return false;
    }
    return true;
  }

  /** Micro (et caméra pour la vidéo). Repli sur l'audio seul si la caméra est indisponible. */
  async function media(type) {
    try {
      return await navigator.mediaDevices.getUserMedia({
        audio: { echoCancellation: true, noiseSuppression: true },
        video: type === 'video' ? { width: { ideal: 1280 }, height: { ideal: 720 }, facingMode: 'user' } : false,
      });
    } catch (e) {
      if (type === 'video' && e.name !== 'NotAllowedError') {
        try {
          const s = await navigator.mediaDevices.getUserMedia({ audio: true });
          toast('Caméra indisponible : l’appel continue en audio.', 'info');
          return s;
        } catch { /* on tombe sur l'erreur ci-dessous */ }
      }
      const msg = e.name === 'NotAllowedError'
        ? 'Autorisez l’accès au micro' + (type === 'video' ? ' et à la caméra' : '') + ' dans votre navigateur pour appeler.'
        : e.name === 'NotFoundError' ? 'Aucun micro détecté sur cet appareil.'
        : 'Micro ou caméra indisponible (déjà utilisé par une autre application ?).';
      throw new Error(msg);
    }
  }

  /* ── Sonnerie (sans fichier audio) + notification système si l'onglet est caché ── */
  function sonner(entrant) {
    arreterSonnerie();
    let ctx = null, timer = null;
    try {
      ctx = new (window.AudioContext || window.webkitAudioContext)();
      ctx.resume?.();
      const bip = () => {
        const freqs = entrant ? [880, 660] : [440];
        freqs.forEach((f, i) => {
          const o = ctx.createOscillator(), g = ctx.createGain();
          o.frequency.value = f; o.type = 'sine';
          g.gain.setValueAtTime(0.0001, ctx.currentTime + i * 0.35);
          g.gain.exponentialRampToValueAtTime(entrant ? 0.25 : 0.08, ctx.currentTime + i * 0.35 + 0.03);
          g.gain.exponentialRampToValueAtTime(0.0001, ctx.currentTime + i * 0.35 + 0.32);
          o.connect(g).connect(ctx.destination);
          o.start(ctx.currentTime + i * 0.35); o.stop(ctx.currentTime + i * 0.35 + 0.34);
        });
        if (entrant) navigator.vibrate?.([300, 200, 300]);
      };
      bip(); timer = setInterval(bip, entrant ? 2000 : 3000);
    } catch { /* audio bloqué : l'écran d'appel reste visible */ }
    const titre = document.title;
    const clignote = entrant ? setInterval(() => {
      document.title = document.title === titre ? '📞 Appel entrant' : titre;
    }, 1000) : null;
    sonnerie = {
      arreter() {
        clearInterval(timer); clearInterval(clignote);
        document.title = titre;
        ctx?.close?.().catch(() => {});
        navigator.vibrate?.(0);
      },
    };
  }
  function arreterSonnerie() { sonnerie?.arreter(); sonnerie = null; }

  function notifierSysteme(appel) {
    if (!document.hidden || !('Notification' in window) || Notification.permission !== 'granted') return;
    try {
      const n = new Notification(`${libelle(appel.type)} de ${appel.correspondant}`, {
        body: 'Ouvrez Docteur X pour répondre.', tag: 'dx-appel-' + appel.id, requireInteraction: true,
      });
      n.onclick = () => { window.focus(); n.close(); };
      etat && (etat.notifSysteme = n);
    } catch { /* non pris en charge */ }
  }

  /* ── Interface ── */
  function construire() {
    if (overlay) return;
    overlay = document.createElement('div');
    overlay.className = 'call-overlay';
    overlay.hidden = true;
    overlay.setAttribute('role', 'dialog');
    overlay.setAttribute('aria-modal', 'true');
    overlay.setAttribute('aria-labelledby', 'call-name');
    overlay.innerHTML = `
      <div class="call-stage">
        <video class="call-remote" autoplay playsinline></video>
        <div class="call-ident">
          <span class="call-avatar"></span>
          <strong id="call-name"></strong>
          <span class="call-context"></span>
          <span class="call-status" role="status" aria-live="polite"></span>
        </div>
        <video class="call-local" autoplay playsinline muted></video>
      </div>
      <div class="call-controls">
        <div class="call-incoming">
          <button type="button" class="call-btn danger" data-act="refuser" aria-label="Refuser">${icon('phone-off')}<span>Refuser</span></button>
          <button type="button" class="call-btn success" data-act="accepter" aria-label="Répondre">${icon('phone')}<span>Répondre</span></button>
        </div>
        <div class="call-active">
          <button type="button" class="call-btn" data-act="micro" aria-pressed="false" aria-label="Couper le micro">${icon('mic')}<span>Micro</span></button>
          <button type="button" class="call-btn" data-act="camera" aria-pressed="false" aria-label="Couper la caméra">${icon('video')}<span>Caméra</span></button>
          <button type="button" class="call-btn" data-act="switch" hidden aria-label="Changer de caméra (avant / arrière)">${icon('switch-camera')}<span>Changer</span></button>
          <button type="button" class="call-btn danger" data-act="raccrocher" aria-label="Raccrocher">${icon('phone-off')}<span>Raccrocher</span></button>
        </div>
      </div>`;
    overlay.addEventListener('click', e => {
      const b = e.target.closest('[data-act]');
      if (!b) return;
      ({ accepter, refuser, raccrocher: () => raccrocher(false), micro: basculerMicro, camera: basculerCamera, switch: changerCamera })[b.dataset.act]?.();
    });
    document.body.appendChild(overlay);
  }

  function afficher(mode) {
    construire();
    const a = etat.appel;
    overlay.hidden = false;
    overlay.dataset.mode = mode;                 // entrant | sortant | actif
    overlay.dataset.type = a.type;
    $('.call-avatar').textContent = initials(a.correspondant);
    $('#call-name').textContent = a.correspondant;
    $('.call-context').textContent = a.contexte || '';
    $('.call-context').hidden = !a.contexte;
    $('[data-act="camera"]').hidden = a.type !== 'video';
    $('.call-local').hidden = !etat.local?.getVideoTracks().length;
    document.body.classList.add('in-call');
    if (mode === 'entrant') setTimeout(() => $('[data-act="accepter"]')?.focus(), 50);
  }
  function statut(texte) { if (overlay) $('.call-status').textContent = texte; }

  function demarrerMinuteur() {
    etat.debut = Date.now();
    const tick = () => {
      const s = Math.floor((Date.now() - etat.debut) / 1000);
      statut(`${String(Math.floor(s / 60)).padStart(2, '0')}:${String(s % 60).padStart(2, '0')}`);
    };
    tick(); etat.minuteur = setInterval(tick, 1000);
  }

  /* ── Connexion WebRTC ── */
  async function creerConnexion() {
    const pc = new RTCPeerConnection({ iceServers: await iceServers() });
    etat.pc = pc;
    etat.file = [];
    etat.local.getTracks().forEach(t => pc.addTrack(t, etat.local));
    // L'émetteur vidéo est gardé pour remplacer la piste lors d'un changement de caméra
    etat.emetteurVideo = pc.getSenders().find(x => x.track && x.track.kind === 'video') || null;
    pc.onicecandidate = e => { if (e.candidate) envoyer('ice', e.candidate.toJSON()); };
    pc.ontrack = e => {
      const v = $('.call-remote');
      if (v.srcObject !== e.streams[0]) { v.srcObject = e.streams[0]; v.play?.().catch(() => {}); }
    };
    pc.onconnectionstatechange = () => {
      if (!etat || etat.pc !== pc) return;
      const s = pc.connectionState;
      if (s === 'connected') {
        clearTimeout(etat.delaiConnexion);
        overlay.dataset.mode = 'actif';
        overlay.classList.remove('reconnecting');
        if (!etat.debut) demarrerMinuteur();
      } else if (s === 'disconnected') {
        overlay.classList.add('reconnecting');
        statut('Connexion instable…');
      } else if (s === 'failed') {
        echec();
      }
    };
    // Sans connexion au bout de 25 s (pare-feu, réseau mobile sans TURN) : on abandonne proprement
    etat.delaiConnexion = setTimeout(() => {
      if (etat?.pc === pc && pc.connectionState !== 'connected') echec();
    }, 25000);
    return pc;
  }

  function echec() {
    if (!etat) return;
    toast('La connexion n’a pas pu être établie. Vérifiez votre réseau, ou continuez par messages.', 'alert',
      { tone: 'tone-red', duree: 9000 });
    raccrocher(!etat.debut);
  }

  function envoyer(type, donnees) {
    if (!etat) return;
    DX_API.post(`/appels/${etat.appel.id}/signal`, { type, donnees }).catch(() => {});
  }

  async function viderFile() {
    for (const c of etat.file.splice(0)) await etat.pc.addIceCandidate(c).catch(() => {});
  }

  async function surSignal({ appelId, type, donnees }) {
    if (!etat || etat.appel.id !== appelId || !etat.pc) {
      // Candidat reçu avant la création de la connexion : on le garde
      if (etat && etat.appel.id === appelId && type === 'ice') (etat.attente ??= []).push(donnees);
      return;
    }
    const pc = etat.pc;
    try {
      if (type === 'offer') {
        await pc.setRemoteDescription(donnees);
        const answer = await pc.createAnswer();
        await pc.setLocalDescription(answer);
        envoyer('answer', { type: answer.type, sdp: answer.sdp });
        await viderFile();
      } else if (type === 'answer') {
        await pc.setRemoteDescription(donnees);
        await viderFile();
      } else if (type === 'ice') {
        if (pc.remoteDescription) await pc.addIceCandidate(donnees).catch(() => {});
        else etat.file.push(donnees);
      }
    } catch (e) {
      console.warn('[appel] signalisation', e);
    }
  }

  /* ── Actions ── */
  /** cible : id de conversation (téléconsultation) ou { alerteId } (urgence). */
  async function lancer(cible, type) {
    if (etat) return toast('Un appel est déjà en cours.', 'info');
    if (!supporte()) return;
    let local;
    try { local = await media(type); }
    catch (e) { return toast(e.message, 'alert', { duree: 8000 }); }
    try {
      const corps = typeof cible === 'object' && cible ? { alerteId: cible.alerteId, type } : { conversationId: cible, type };
      const r = await DX_API.post('/appels', corps);
      etat = { appel: r.appel, local, sortant: true };
      afficher('sortant');
      montrerLocal();
      statut(r.joignable ? 'Ça sonne…' : 'Appel en cours… (votre correspondant n’est pas connecté : il verra un appel manqué)');
      sonner(false);
      iceServers();
    } catch (e) {
      local.getTracks().forEach(t => t.stop());
      etat = null;
      toast(e.message, 'alert');
    }
  }

  function montrerLocal() {
    const v = $('.call-local');
    v.srcObject = etat.local;
    v.hidden = !etat.local.getVideoTracks().length;
    miroir();
    proposerChangement();
  }

  /* ── Changement de caméra (avant / arrière, ou autre webcam) ── */
  /** Caméra frontale (ou inconnue, cas d'une webcam) : l'aperçu est affiché en miroir, comme dans un selfie. */
  function miroir() {
    const t = etat?.local?.getVideoTracks()[0];
    const face = t?.getSettings?.().facingMode;
    $('.call-local')?.classList.toggle('mirror', !!t && face !== 'environment');
  }
  async function cameras() {
    try { return (await navigator.mediaDevices.enumerateDevices()).filter(d => d.kind === 'videoinput'); }
    catch { return []; }
  }
  /** Le bouton n'apparaît que pour la vidéo et si l'appareil a au moins deux caméras. */
  async function proposerChangement() {
    const b = $('[data-act="switch"]');
    if (!b) return;
    b.hidden = true;
    if (!etat?.local?.getVideoTracks().length) return;
    b.hidden = (await cameras()).length < 2;
  }
  async function changerCamera() {
    const ancienne = etat?.local?.getVideoTracks()[0];
    if (!ancienne || etat.changement) return;
    etat.changement = true;
    const b = $('[data-act="switch"]');
    b.disabled = true;
    const actif = ancienne.enabled;
    const reglages = ancienne.getSettings?.() || {};
    const liste = await cameras();
    const i = liste.findIndex(d => d.deviceId === reglages.deviceId);
    const suivante = liste.length ? liste[(i + 1) % liste.length] : null;
    const qualite = { width: { ideal: 1280 }, height: { ideal: 720 } };
    // Sur beaucoup de téléphones, une seule caméra peut être ouverte à la fois : on libère l'actuelle d'abord.
    ancienne.stop();
    let flux = null;
    const essais = [
      suivante && suivante.deviceId ? { ...qualite, deviceId: { exact: suivante.deviceId } } : null,
      { ...qualite, facingMode: { exact: reglages.facingMode === 'environment' ? 'user' : 'environment' } },
      { ...qualite, deviceId: reglages.deviceId ? { exact: reglages.deviceId } : undefined },   // retour à la caméra d'origine
    ].filter(Boolean);
    for (const video of essais) {
      try { flux = await navigator.mediaDevices.getUserMedia({ video, audio: false }); break; }
      catch { /* essai suivant */ }
    }
    if (!flux || !etat) {
      flux?.getTracks().forEach(t => t.stop());
      if (etat) toast('Impossible de changer de caméra sur cet appareil.', 'alert');
      etat && (etat.changement = false); b.disabled = false;
      return;
    }
    const nouvelle = flux.getVideoTracks()[0];
    nouvelle.enabled = actif;
    etat.local.removeTrack(ancienne);
    etat.local.addTrack(nouvelle);
    try { await etat.emetteurVideo?.replaceTrack(nouvelle); }
    catch (e) { console.warn('[appel] remplacement de la piste vidéo', e); }
    const v = $('.call-local');
    v.srcObject = null; v.srcObject = etat.local; v.play?.().catch(() => {});
    miroir();
    const face = nouvelle.getSettings?.().facingMode;
    toast(face === 'environment' ? 'Caméra arrière' : face === 'user' ? 'Caméra avant' : 'Caméra changée', 'switch-camera', { duree: 1800 });
    etat.changement = false; b.disabled = false;
  }

  async function accepter() {
    if (!etat || etat.reponse) return;
    etat.reponse = true;
    arreterSonnerie();
    etat.notifSysteme?.close();
    if (!supporte()) return refuser();
    statut('Connexion…');
    try { etat.local = await media(etat.appel.type); }
    catch (e) { toast(e.message, 'alert', { duree: 8000 }); etat.reponse = false; return refuser(); }
    overlay.dataset.mode = 'connexion';
    montrerLocal();
    try {
      // La connexion existe avant que l'offre n'arrive
      await creerConnexion();
      for (const c of etat.attente || []) etat.file.push(c);
      await DX_API.post(`/appels/${etat.appel.id}/reponse`, { accepte: true });
    } catch (e) {
      toast(e.message, 'alert');
      nettoyer();
    }
  }

  async function refuser() {
    if (!etat) return;
    const id = etat.appel.id;
    nettoyer();
    DX_API.post(`/appels/${id}/reponse`, { accepte: false }).catch(() => {});
  }

  function raccrocher(echecConnexion) {
    if (!etat) return;
    const id = etat.appel.id;
    nettoyer();
    DX_API.post(`/appels/${id}/fin${echecConnexion ? '?echec=true' : ''}`).catch(() => {});
  }

  function basculerMicro() {
    const t = etat?.local?.getAudioTracks()[0];
    if (!t) return;
    t.enabled = !t.enabled;
    const b = $('[data-act="micro"]');
    b.setAttribute('aria-pressed', String(!t.enabled));
    b.innerHTML = `${icon(t.enabled ? 'mic' : 'mic-off')}<span>${t.enabled ? 'Micro' : 'Micro coupé'}</span>`;
  }
  function basculerCamera() {
    const t = etat?.local?.getVideoTracks()[0];
    if (!t) return;
    t.enabled = !t.enabled;
    const b = $('[data-act="camera"]');
    b.setAttribute('aria-pressed', String(!t.enabled));
    b.innerHTML = `${icon(t.enabled ? 'video' : 'video-off')}<span>${t.enabled ? 'Caméra' : 'Caméra coupée'}</span>`;
    $('.call-local').classList.toggle('off', !t.enabled);
  }

  function nettoyer() {
    arreterSonnerie();
    if (!etat) return;
    clearInterval(etat.minuteur);
    clearTimeout(etat.delaiConnexion);
    etat.notifSysteme?.close();
    etat.local?.getTracks().forEach(t => t.stop());
    try { etat.pc?.close(); } catch { /* déjà fermée */ }
    etat = null;
    if (overlay) {
      overlay.hidden = true;
      overlay.classList.remove('reconnecting');
      $('.call-remote').srcObject = null;
      $('.call-local').srcObject = null;
      ['micro', 'camera'].forEach(k => $(`[data-act="${k}"]`).setAttribute('aria-pressed', 'false'));
      $('[data-act="micro"]').innerHTML = `${icon('mic')}<span>Micro</span>`;
      $('[data-act="camera"]').innerHTML = `${icon('video')}<span>Caméra</span>`;
      $('.call-local').classList.remove('off', 'mirror');
      $('[data-act="switch"]').hidden = true;
      $('[data-act="switch"]').disabled = false;
    }
    document.body.classList.remove('in-call');
  }

  /* ── Événements du serveur ── */
  const MESSAGES_FIN = {
    refuse: a => a.entrant ? null : `${a.correspondant} n’est pas disponible pour le moment.`,
    manque: a => a.entrant ? null : `${a.correspondant} n’a pas répondu.`,
    annule: () => null,
    termine: a => `${libelle(a.type)} terminé · ${duree(a.duree)}`,
    echec: () => 'Appel interrompu : connexion impossible.',
  };
  function duree(s) { return s < 60 ? `${s} s` : `${Math.floor(s / 60)} min ${String(s % 60).padStart(2, '0')} s`; }

  async function surEvenement({ evenement, appel }) {
    if (evenement === 'entrant') {
      if (etat) return;      // déjà en ligne : le serveur a refusé l'appel en amont, sécurité
      etat = { appel, entrant: true };
      afficher('entrant');
      statut(`${libelle(appel.type)} entrant…`);
      sonner(true);
      notifierSysteme(appel);
      iceServers();
      return;
    }
    if (!etat || etat.appel.id !== appel.id) return;
    etat.appel = { ...etat.appel, ...appel };
    if (evenement === 'accepte') {
      if (etat.entrant) {
        // Décroché sur un autre appareil ou onglet
        if (!etat.reponse) { nettoyer(); toast('Appel pris sur un autre appareil.', 'info'); }
        return;
      }
      arreterSonnerie();
      statut('Connexion…');
      overlay.dataset.mode = 'connexion';
      const pc = await creerConnexion();
      for (const c of etat.attente || []) etat.file.push(c);
      const offer = await pc.createOffer();
      await pc.setLocalDescription(offer);
      envoyer('offer', { type: offer.type, sdp: offer.sdp });
    } else if (evenement === 'refuse' || evenement === 'fin') {
      const msg = (MESSAGES_FIN[appel.statut] || (() => null))(appel);
      nettoyer();
      if (msg) toast(msg, appel.statut === 'termine' ? 'phone' : 'phone-off', { duree: 6000 });
    }
  }

  window.addEventListener('dx:appel', e => surEvenement(e.detail));
  window.addEventListener('dx:appel-signal', e => surSignal(e.detail));

  // Quitter la page pendant un appel : on raccroche côté serveur (l'autre participant est prévenu)
  window.addEventListener('pagehide', () => {
    if (!etat) return;
    const id = etat.appel.id;
    if (etat.entrant && !etat.reponse) return;            // la sonnerie continue sur les autres onglets
    DX_API.beacon(`/appels/${id}/fin`);
  });
  window.addEventListener('beforeunload', e => {
    if (etat && (etat.pc || etat.sortant)) { e.preventDefault(); e.returnValue = ''; }
  });

  // Page ouverte pendant qu'un appel sonne (ex. clic sur la notification système)
  DX_API.get('/appels/actifs').then(liste => {
    const entrant = (liste || []).find(a => a.entrant && a.statut === 'sonnerie');
    if (entrant && !etat) surEvenement({ evenement: 'entrant', appel: entrant });
  }).catch(() => {});

  return {
    lancer,
    enCours: () => !!etat,
    raccrocher: () => raccrocher(false),
    changerCamera,
    // Pour les tests
    _etat: () => etat && { id: etat.appel.id, statut: etat.appel.statut, connexion: etat.pc?.connectionState || null,
      camera: etat.local?.getVideoTracks()[0]?.label || null, emetteur: etat.emetteurVideo?.track?.label || null },
  };
})();

window.DX_CALL = DX_CALL;
window.dispatchEvent(new CustomEvent('dx:appel-pret'));
