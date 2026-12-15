/* ═══════════════════════════════════════════════════════════════
   DOCTEUR X — api.js
   Client de l'API REST (/api/**) servie par Spring Boot + PostgreSQL.
   L'URL de l'API vient de config.js (variable API_URL du conteneur frontend) ;
   sans config.js, les appels partent vers /api sur la même origine.
   Même origine : la session tient dans un cookie HttpOnly posé par le serveur (illisible par un script) ;
   aucun jeton n'est gardé dans le navigateur. Chaque requête porte X-Requested-With (protection CSRF).
   API sur un autre domaine : le jeton est gardé pour la durée de l'onglet (sessionStorage) et envoyé en en-tête.
═══════════════════════════════════════════════════════════════ */

const DX_API = (() => {
  const CONFIGURED = typeof window.DX_API_BASE === 'string' && window.DX_API_BASE.trim() !== '';
  const BASE = (CONFIGURED ? window.DX_API_BASE.trim() : 'api').replace(/\/$/, '');

  class ApiError extends Error {
    constructor(message, status) { super(message); this.status = status; }
  }

  const store = {
    get(k) { try { return JSON.parse(localStorage.getItem(k)); } catch { return null; } },
    set(k, v) { try { localStorage.setItem(k, JSON.stringify(v)); } catch { /* indisponible */ } },
    del(k) { try { localStorage.removeItem(k); } catch { /* indisponible */ } },
  };
  const tabStore = {
    get(k) { try { return sessionStorage.getItem(k); } catch { return null; } },
    set(k, v) { try { sessionStorage.setItem(k, v); } catch { /* indisponible */ } },
    del(k) { try { sessionStorage.removeItem(k); } catch { /* indisponible */ } },
  };
  // Cookie HttpOnly sur la même origine ; jeton d'onglet seulement si l'API est ailleurs.
  const token = () => CONFIGURED ? tabStore.get('dx_token') : null;
  const baseHeaders = () => {
    const h = { 'X-Requested-With': 'DocteurX' };
    if (token()) h['Authorization'] = 'Bearer ' + token();
    return h;
  };

  // Sessions ouvertes avant la v4.3.4 : le jeton gardé dans le navigateur est échangé contre le cookie, puis effacé.
  const ancien = store.get('dx_token');
  const migration = ancien && !CONFIGURED
    ? fetch(BASE + '/auth/cookie', { method: 'POST', headers: { 'Authorization': 'Bearer ' + ancien, 'X-Requested-With': 'DocteurX' } })
        .catch(() => null).finally(() => store.del('dx_token'))
    : null;
  if (ancien && CONFIGURED) { tabStore.set('dx_token', ancien); store.del('dx_token'); }

  async function request(method, path, body, accept = 'application/json') {
    if (migration) await migration;
    const headers = { 'Accept': accept, ...baseHeaders() };
    if (body !== undefined) headers['Content-Type'] = 'application/json';
    let r;
    try {
      r = await fetch(BASE + path, { method, headers, credentials: CONFIGURED ? 'omit' : 'same-origin',
                                     body: body !== undefined ? JSON.stringify(body) : undefined });
    } catch {
      throw new ApiError("Serveur injoignable. Vérifiez votre connexion ; s'il vient de démarrer, réessayez dans une minute.", 0);
    }
    if (r.status >= 400) {
      const data = await r.json().catch(() => null);
      // Session expirée : retour à la connexion (sauf pendant la connexion elle-même)
      if (r.status === 401 && !path.startsWith('/auth/')) {
        clearSession();
        if (!/login\.html$/.test(location.pathname)) location.replace(typeof lienConnexion === 'function' ? lienConnexion() : 'login.html');
      }
      if (r.status === 429 && !(data && data.erreur)) throw new ApiError('Trop de requêtes : patientez un instant.', 429);
      throw new ApiError((data && data.erreur) || `Erreur ${r.status}`, r.status);
    }
    return r;
  }

  async function call(method, path, body) {
    const r = await request(method, path, body);
    return r.status === 204 ? null : r.json().catch(() => null);
  }

  /** Fichier protégé (photo jointe) → URL locale utilisable dans <img>. */
  async function blobUrl(path) {
    const r = await request('GET', path, undefined, 'image/*');
    return URL.createObjectURL(await r.blob());
  }

  function userFrom(u) {
    return { id: u.id, name: u.nom, email: u.email, role: u.role, statut: u.statut || 'actif',
             numeroOrdre: u.numeroOrdre || null, motif: u.motif || null, telephone: u.telephone || null,
             doitChangerMotDePasse: !!u.doitChangerMotDePasse, enGarde: !!u.enGarde,
             consentementSante: u.consentementSante || null,
             dateNaissance: u.dateNaissance || null, sexe: u.sexe || null,
             notificationsEmail: u.notificationsEmail !== false };
  }
  function openSession(s) {
    // Le jeton n'est gardé que si l'API est sur un autre domaine (sinon : cookie HttpOnly).
    if (CONFIGURED) tabStore.set('dx_token', s.jeton);
    store.set('dx_user', userFrom(s.utilisateur));
    return s.utilisateur;
  }
  function clearSession() { store.del('dx_token'); tabStore.del('dx_token'); store.del('dx_user'); }

  let infoCache = null;

  return {
    ApiError,
    base: BASE,
    get: (p) => call('GET', p),
    post: (p, b) => call('POST', p, b ?? {}),
    put: (p, b) => call('PUT', p, b ?? {}),
    del: (p) => call('DELETE', p),
    /** Téléchargement d'un fichier protégé (export CSV du journal). */
    async download(path, nom) {
      const r = await request('GET', path, undefined, 'text/csv');
      const url = URL.createObjectURL(await r.blob());
      const a = document.createElement('a');
      a.href = url; a.download = nom; document.body.appendChild(a); a.click(); a.remove();
      setTimeout(() => URL.revokeObjectURL(url), 5000);
    },
    blobUrl,
    /** Requête qui part même si la page se ferme (raccrocher en quittant). */
    beacon(p) {
      try {
        fetch(BASE + p, { method: 'POST', keepalive: true, body: '{}', credentials: CONFIGURED ? 'omit' : 'same-origin',
          headers: { 'Content-Type': 'application/json', ...baseHeaders() } });
      } catch { /* page en cours de fermeture */ }
    },
    info() { return infoCache ??= call('GET', '/info').catch(() => ({})); },

    async login(email, motDePasse) { return openSession(await call('POST', '/auth/connexion', { email, motDePasse })); },
    async register(r) { return openSession(await call('POST', '/auth/inscription', r)); },
    async demo(role) { return openSession(await call('POST', '/auth/demo/' + role)); },
    async logout() { try { await call('POST', '/auth/deconnexion'); } catch { /* déjà déconnecté */ } clearSession(); },
    /** Recharge le profil courant (statut du compte, etc.) et le garde en mémoire locale. */
    async refreshUser() {
      const u = userFrom(await call('GET', '/auth/moi'));
      store.set('dx_user', u);
      return u;
    },
    saveUser(u) { store.set('dx_user', u); },
    /** Met à jour l'utilisateur gardé localement à partir d'une réponse de l'API (UtilisateurDto). */
    saveFrom(dto) { const u = userFrom(dto); store.set('dx_user', u); return u; },
  };
})();
