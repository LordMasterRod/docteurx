// Vérifie la syntaxe de tous les scripts du frontend (fichiers .js et blocs <script> des pages HTML).
// Usage : node .github/scripts/verifier-frontend.mjs frontend/public
import { readdirSync, readFileSync, writeFileSync, mkdtempSync } from 'node:fs';
import { join } from 'node:path';
import { tmpdir } from 'node:os';
import { execFileSync } from 'node:child_process';

const dossier = process.argv[2] || 'frontend/public';
const tmp = mkdtempSync(join(tmpdir(), 'dx-'));
let erreurs = 0;
// Version de référence : DX_CONFIG.version dans sidebar.js
const version = readFileSync(join(dossier, 'sidebar.js'), 'utf8').match(/version:\s*'([^']+)'/)[1];
const verifier = (nom, code) => {
  const f = join(tmp, nom.replace(/[^\w.-]/g, '_') + '.js');
  writeFileSync(f, code);
  try { execFileSync(process.execPath, ['--check', f], { stdio: 'pipe' }); console.log('ok   ', nom); }
  catch (e) { erreurs++; console.error('ERREUR', nom, '\n' + e.stderr.toString()); }
};
for (const fichier of readdirSync(dossier).sort()) {
  const chemin = join(dossier, fichier);
  if (fichier.endsWith('.js')) verifier(fichier, readFileSync(chemin, 'utf8'));
  if (fichier.endsWith('.html')) {
    const html = readFileSync(chemin, 'utf8');
    const blocs = [...html.matchAll(/<script>([\s\S]*?)<\/script>/g)].map(m => m[1]);
    if (blocs.length) verifier(fichier, blocs.join('\n;\n'));
    for (const m of html.matchAll(/<script src="([^"]+)"/g)) {
      if (/^https?:/.test(m[1])) continue;
      const [nom, requete] = m[1].split('?');
      if (!readdirSync(dossier).includes(nom)) { erreurs++; console.error('ERREUR', fichier, ': script introuvable', nom); }
      // Chaque fichier local porte ?v=<version> : un navigateur ne garde jamais un ancien script après une mise à jour
      if (requete !== 'v=' + version) { erreurs++; console.error('ERREUR', fichier, `: ${m[1]} doit finir par ?v=${version}`); }
    }
    for (const m of html.matchAll(/<link rel="stylesheet" href="(styles\.css[^"]*)"/g))
      if (m[1] !== 'styles.css?v=' + version) { erreurs++; console.error('ERREUR', fichier, `: ${m[1]} doit finir par ?v=${version}`); }
  }
}
if (erreurs) { console.error(`${erreurs} erreur(s)`); process.exit(1); }
