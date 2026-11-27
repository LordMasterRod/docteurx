/* ═══════════════════════════════════════════════════════════════
   DOCTEUR X — print.js
   Impression et export PDF (via « Enregistrer au format PDF » du navigateur) :
   le document est mis en page dans un cadre invisible (A4, en-tête, pied de page),
   puis la boîte d'impression s'ouvre. Rien ne quitte l'appareil.
═══════════════════════════════════════════════════════════════ */

const DX_PRINT = (() => {
  const e = s => String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const maintenant = () => new Date().toLocaleString('fr-FR', { dateStyle: 'long', timeStyle: 'short' });

  const STYLE = `
    @page { size: A4; margin: 16mm 14mm 18mm; }
    * { box-sizing: border-box; }
    body { margin: 0; font: 11pt/1.45 "Segoe UI", Roboto, "Helvetica Neue", Arial, sans-serif; color: #0f172a; }
    header.doc { display: flex; justify-content: space-between; align-items: flex-start; gap: 16px;
      border-bottom: 2.5px solid #0b2545; padding-bottom: 10px; margin-bottom: 16px; }
    .brand { display: flex; align-items: center; gap: 10px; }
    .mark { width: 34px; height: 34px; border-radius: 8px; background: #e9b949; color: #0b2545; display: grid; place-items: center;
      font-weight: 800; font-size: 22px; line-height: 1; }
    .brand b { display: block; font-size: 15pt; letter-spacing: .04em; color: #0b2545; }
    .brand small { color: #475569; font-size: 8.5pt; border-left: 1px solid #cbd5e1; padding-left: 10px; }
    .ref { text-align: right; font-size: 9pt; color: #475569; }
    .ref strong { display: block; font-size: 10.5pt; color: #0f172a; }
    h1 { font-size: 17pt; margin: 0 0 2px; color: #0b2545; }
    .sous { color: #475569; margin: 0 0 14px; }
    h2 { font-size: 11.5pt; margin: 18px 0 6px; color: #0b2545; text-transform: uppercase; letter-spacing: .05em; }
    table { width: 100%; border-collapse: collapse; margin: 4px 0 8px; }
    th, td { text-align: left; padding: 6px 8px; border-bottom: 1px solid #e2e8f0; vertical-align: top; font-size: 10pt; }
    th { background: #f1f5f9; font-size: 8.5pt; text-transform: uppercase; letter-spacing: .04em; color: #334155; }
    td.num, th.num { text-align: right; white-space: nowrap; }
    tr.total td { font-weight: 700; border-top: 2px solid #0b2545; border-bottom: 0; }
    tr { page-break-inside: avoid; }
    dl.champs { display: grid; grid-template-columns: 38% 62%; margin: 0; }
    dl.champs dt { color: #475569; padding: 4px 0; border-bottom: 1px dotted #cbd5e1; }
    dl.champs dd { margin: 0; padding: 4px 0; border-bottom: 1px dotted #cbd5e1; font-weight: 600; }
    .grille { display: grid; grid-template-columns: 1fr 1fr; gap: 6px 24px; }
    .encadre { border: 1.5px solid #0b2545; border-radius: 8px; padding: 10px 14px; margin: 12px 0; }
    .code { font: 700 20pt/1.1 "SFMono-Regular", Consolas, monospace; letter-spacing: .12em; color: #0b2545; }
    .muted { color: #64748b; }
    .badge { display: inline-block; padding: 1px 8px; border-radius: 99px; border: 1px solid #94a3b8; font-size: 8.5pt; }
    .signature { margin-top: 28px; display: flex; justify-content: flex-end; }
    .signature div { width: 60%; border-top: 1px solid #94a3b8; padding-top: 6px; text-align: center; color: #475569; font-size: 9pt; }
    ol.prescription { margin: 6px 0 0; padding-left: 20px; }
    ol.prescription li { padding: 5px 0; border-bottom: 1px dotted #cbd5e1; font-size: 11pt; }
    footer.doc { position: fixed; bottom: -12mm; left: 0; right: 0; font-size: 8pt; color: #64748b;
      display: flex; justify-content: space-between; border-top: 1px solid #e2e8f0; padding-top: 4px; }
    .mono { font-family: "SFMono-Regular", Consolas, monospace; }
  `;

  /** Document HTML complet (exposé pour les tests). */
  function html({ titre, sousTitre = '', reference = '', corps = '', fichier }) {
    return `<!doctype html><html lang="fr"><head><meta charset="utf-8"><title>${e(fichier || titre)}</title>
      <style>${STYLE}</style></head><body>
      <header class="doc">
        <div class="brand"><img src="${e(new URL('img/logo-docteurx.png', location.href).href)}" alt="Docteur X" style="height:46px;width:auto"><small>Plateforme de santé numérique · RDC</small></div>
        <div class="ref">${reference ? `<strong>${e(reference)}</strong>` : ''}Imprimé le ${e(maintenant())}</div>
      </header>
      <h1>${e(titre)}</h1>${sousTitre ? `<p class="sous">${e(sousTitre)}</p>` : ''}
      ${corps}
      <footer class="doc"><span>Docteur X · ${e(titre)}${reference ? ' · ' + e(reference) : ''}</span><span>Document généré par la plateforme</span></footer>
      </body></html>`;
  }

  /** Ouvre la boîte d'impression (choisir « Enregistrer au format PDF » pour un fichier PDF). */
  function imprimer(opts) {
    const doc = html(opts);
    const cadre = document.createElement('iframe');
    cadre.setAttribute('aria-hidden', 'true');
    cadre.style.cssText = 'position:fixed;right:0;bottom:0;width:0;height:0;border:0;visibility:hidden';
    document.body.appendChild(cadre);
    const w = cadre.contentWindow;
    w.document.open(); w.document.write(doc); w.document.close();
    const titreAvant = document.title;
    // Le nom proposé pour le PDF reprend le titre de la page qui imprime (Chrome, Edge)
    document.title = opts.fichier || opts.titre;
    const fin = () => { document.title = titreAvant; setTimeout(() => cadre.remove(), 500); };
    setTimeout(() => {
      try { w.focus(); w.print(); }
      catch { toast?.("Impression impossible sur ce navigateur.", 'alert'); }
      fin();
    }, 150);
    window.DX_PRINT_DERNIER = doc;   // pour les tests automatisés
  }

  /* ── Briques de mise en page ── */
  const champs = paires => `<dl class="champs">${paires.filter(p => p && p[1] !== undefined && p[1] !== null && p[1] !== '')
    .map(([k, v, brut]) => `<dt>${e(k)}</dt><dd>${brut ? v : e(v)}</dd>`).join('')}</dl>`;

  /** colonnes : [{ titre, num? }] ; lignes : tableaux de valeurs (texte échappé). total : ligne finale facultative. */
  function tableau(colonnes, lignes, total) {
    const th = colonnes.map(c => `<th class="${c.num ? 'num' : ''}">${e(c.titre)}</th>`).join('');
    const tr = l => `<tr>${l.map((v, i) => `<td class="${colonnes[i]?.num ? 'num' : ''}">${e(v)}</td>`).join('')}</tr>`;
    const tot = total ? `<tr class="total">${total.map((v, i) => `<td class="${colonnes[i]?.num ? 'num' : ''}">${e(v)}</td>`).join('')}</tr>` : '';
    return `<table><thead><tr>${th}</tr></thead><tbody>${lignes.map(tr).join('') || `<tr><td colspan="${colonnes.length}" class="muted">Aucune ligne.</td></tr>`}${tot}</tbody></table>`;
  }

  const SEXE = { F: 'Féminin', M: 'Masculin' };
  const fc = n => n == null ? '—' : Number(n).toLocaleString('fr-FR') + ' FC';
  const date = iso => iso ? new Date(iso).toLocaleString('fr-FR', { dateStyle: 'short', timeStyle: 'short' }) : '—';

  /* ── Documents métier ── */

  /** Ordonnance validée (OrdonnanceDto) : patient, médecin et n° d'Ordre, prescription, code de vérification. */
  function ordonnance(o) {
    const valide = o.statut !== 'en_attente';
    imprimer({
      titre: valide ? 'Ordonnance' : 'Ordonnance préliminaire (non validée)', reference: 'Ordonnance n° ' + o.id,
      fichier: `Ordonnance ${o.codeVerification || o.id} - ${o.patient || ''}`.trim(),
      sousTitre: [o.specialite, o.motif].filter(Boolean).join(' · '),
      corps: `<div class="grille">${champs([['Patient', o.patient], ['Âge', o.patientAge || 'Non renseigné'],
          ['Sexe', SEXE[o.patientSexe] || 'Non renseigné'], ['Date', date(o.traiteeLe || o.creeLe)]])}
          ${champs([['Médecin', o.medecin || '—'], ["N° d'Ordre", o.medecinNumeroOrdre || '—']])}</div>
        <h2>Prescription</h2>
        <ol class="prescription">${(o.medicaments || []).map(m => `<li>${e(m)}</li>`).join('') || '<li class="muted">Aucun médicament.</li>'}</ol>
        ${o.note ? `<h2>Note du médecin</h2><p>${e(o.note)}</p>` : ''}
        ${o.codeVerification ? `<div class="encadre"><div class="muted">Code de vérification à présenter en pharmacie</div>
          <div class="code">${e(o.codeVerification)}</div>
          <div class="muted" style="font-size:9pt">Le pharmacien vérifie l'authenticité de l'ordonnance sur Docteur X avec ce code. Une ordonnance n'est délivrée qu'une seule fois.
          ${o.delivreeLe ? `<br><b>Déjà délivrée</b> le ${e(date(o.delivreeLe))}${o.delivreePar ? ' par ' + e(o.delivreePar) : ''}.` : ''}</div></div>` : ''}
        ${valide ? `<div class="signature"><div>${e(o.medecin || 'Médecin')}${o.medecinNumeroOrdre ? ' · N° d\'Ordre ' + e(o.medecinNumeroOrdre) : ''}<br>Validée électroniquement sur Docteur X</div></div>`
                 : '<p class="encadre">Cette ordonnance n\'a pas encore été relue par un médecin : elle ne permet pas d\'obtenir de médicaments.</p>'}`,
    });
  }

  const STATUTS_COMMANDE = { a_confirmer: 'À confirmer par la pharmacie', a_payer: 'À payer', en_preparation: 'En préparation', en_livraison: 'En livraison',
    prete: 'Prête au retrait', livree: 'Livrée', retiree: 'Retirée', refusee: 'Refusée', annulee: 'Annulée' };

  /** Commande (CommandeDto). type : 'recu' (patient : reçu / facture) ou 'preparation' (pharmacien : bon de préparation). */
  function commande(c, type = 'recu') {
    const prep = type === 'preparation';
    const lignes = (c.lignes || []).map(l => prep
      ? [l.medicament + (l.surOrdonnance ? ' (ordonnance)' : '') + (l.importJours ? ` (à importer, ${l.importJours} j)` : ''), l.quantite, '☐']
      : [l.medicament + (l.surOrdonnance ? ' (ordonnance)' : '') + (l.importJours ? ` (spécialité étrangère, livraison sous ${l.importJours} jours)` : ''), l.quantite, fc(l.prixUnitaire), fc(l.prixUnitaire * l.quantite)]);
    const sousTotal = (c.lignes || []).reduce((t, l) => t + l.prixUnitaire * l.quantite, 0);
    const livraison = (c.total ?? sousTotal) - sousTotal;
    const payes = (c.paiements || []).filter(p => p.statut === 'reussi' || p.statut === 'a_rembourser' || p.statut === 'rembourse');
    imprimer({
      titre: prep ? 'Bon de préparation' : (c.payeeLe || payes.length ? 'Reçu de paiement' : 'Récapitulatif de commande'),
      reference: 'Commande n° ' + c.id, fichier: `${prep ? 'Preparation' : 'Recu'} commande ${c.id}`,
      sousTitre: `${c.officine || ''} · ${STATUTS_COMMANDE[c.statut] || c.statut}`,
      corps: `<div class="grille">
          ${champs([['Pharmacie', c.officine], ['Adresse', c.officineAdresse], ['Téléphone', c.officineTelephone]])}
          ${champs([['Patient', c.patient], ['Téléphone', c.telephone], ['Passée le', date(c.creeLe)],
            ['Réception', c.mode === 'livraison' ? 'Livraison : ' + (c.adresse || '') : 'Retrait à l\'officine']])}</div>
        <h2>Articles</h2>
        ${prep ? tableau([{ titre: 'Produit' }, { titre: 'Quantité', num: true }, { titre: 'Préparé', num: true }], lignes)
               : tableau([{ titre: 'Produit' }, { titre: 'Qté', num: true }, { titre: 'Prix unitaire', num: true }, { titre: 'Montant', num: true }],
                   lignes.concat(livraison > 0 ? [['Livraison', '', '', fc(livraison)]] : []), ['Total', '', '', fc(c.total)])}
        ${c.ordonnance ? `<h2>Ordonnance jointe</h2>${champs([['Code', c.ordonnance.code],
          ['Patient', [c.ordonnance.patient, c.ordonnance.patientAge, SEXE[c.ordonnance.patientSexe]].filter(Boolean).join(' · ')], ['Médecin', (c.ordonnance.medecin || '') + (c.ordonnance.medecinNumeroOrdre ? ' · N° ' + c.ordonnance.medecinNumeroOrdre : '')], ['Validée le', date(c.ordonnance.traiteeLe)]])}` : ''}
        <h2>Paiement</h2>
        ${champs([['Mode', c.modePaiement === 'mobile_money' ? 'Mobile Money' : 'À la remise (espèces)'],
          ['Statut', c.payeeLe ? 'Payée le ' + date(c.payeeLe) : 'Non payée'],
          ...payes.map(p => ['Transaction', `${(typeof OPERATEURS !== 'undefined' && OPERATEURS[p.operateur]) || p.operateur || ''} · ${p.telephone || ''} · ${fc(p.montant)} · réf. ${p.reference || ''}`])])}
        ${prep ? '<div class="signature"><div>Préparée par (nom, date, signature)</div></div>'
               : '<p class="muted" style="margin-top:18px;font-size:9pt">Document récapitulatif émis par Docteur X pour le compte de la pharmacie. Conservez-le avec votre ordonnance.</p>'}`,
    });
  }

  return { imprimer, html, champs, tableau, e, fc, date, ordonnance, commande };
})();

window.DX_PRINT = DX_PRINT;
