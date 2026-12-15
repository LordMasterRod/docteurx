# Docteur X

Plateforme de santé numérique : pré-diagnostic en ligne, ordonnances relues par un médecin,
téléconsultation, pharmacie, urgence et tableau de bord administrateur.

```
docteurx/
├── backend/            API REST Spring Boot 3 + PostgreSQL (Java 17)
│   ├── Dockerfile
│   └── src/…           domain · repository · service · web · config
├── frontend/           pages HTML/CSS/JS servies par nginx
│   ├── Dockerfile
│   ├── nginx.conf.template
│   ├── docker-entrypoint.d/40-docteurx-config.sh   écrit config.js depuis API_URL
│   └── public/         index.html, login.html, … api.js, sidebar.js, styles.css
├── Dockerfile          image unique pour Render (API + pages)
├── render.yaml         déploiement Render (1 service Docker)
├── docker-compose.yml  test local des deux parties
└── .github/workflows/ci.yml   tests Maven + construction des images
```

## 1. Publier sur GitHub

```bash
cd docteurx
git remote add origin https://github.com/<votre-compte>/docteurx.git
git push -u origin main
```

(Le dépôt Git est déjà initialisé avec un premier commit sur la branche `main`.)

## 2. Déployer sur Render

Le `Dockerfile` à la racine construit **une seule image** : le backend Spring Boot sert l'API
(`/api/…`) et les pages du frontend sur la même adresse.

**Service déjà créé à la main** (Web Service → Docker) : laissez *Root Directory* vide et
*Dockerfile Path* sur `./Dockerfile`, puis **Manual Deploy → Deploy latest commit**. Dans les
variables d'environnement du service, définissez `DB_URL` sur l'URL JDBC PostgreSQL ci-dessous,
`DB_USER` sur `doctx_user` et `DB_PASSWORD` avec le mot de passe de la base (champ secret).
Le service web et PostgreSQL doivent être dans la même région Render (Oregon) pour utiliser
l'adresse PostgreSQL interne avec TLS :

```text
jdbc:postgresql://dpg-dbs3la0ae00c73div42g-a:5432/doctx?sslmode=require
```

Si le service web n'est pas dans la même région ou le même compte Render que la base, utilisez
à la place son adresse externe `dpg-dbs3la0ae00c73div42g-a.oregon-postgres.render.com`.

**Ou avec le Blueprint** : New → Blueprint → choisir le dépôt (`render.yaml` crée le service `docteurx`).

Vérifications après le déploiement :
- `https://<votre-service>.onrender.com/api/info` renvoie `{"mode":"serveur", …}`
- `https://<votre-service>.onrender.com` affiche l'accueil, avec le repère « Base PostgreSQL » une fois connecté.

Hibernate crée/met à jour automatiquement les tables au démarrage
(`spring.jpa.hibernate.ddl-auto=update`). Avec `DEMO_DATA=true`, les comptes, le catalogue et les
exemples sont insérés une seule fois lorsque la table des utilisateurs est vide. Pour une base de
production, passez ensuite `DEMO_DATA=false`.

La cloche du site regroupe les notifications enregistrées pour chaque compte (messages, ordonnances,
rendez-vous et rappels administratifs). La messagerie patient-médecin conserve les échanges et
actualise les nouveaux messages périodiquement. Ces notifications sont internes à l'application ;
aucun SMS ou e-mail n'est envoyé.

À savoir sur l'offre gratuite de Render :
- Un service sans visite pendant 15 minutes se met en veille. La visite suivante attend
  environ une minute le temps qu'il redémarre.
- La base PostgreSQL séparée conserve les données lors des redéploiements et redémarrages.

Les Dockerfile de `backend/` et `frontend/` servent à déployer les deux parties séparément
(ex. `docker-compose.yml`) ; dans ce cas, renseignez `API_URL` sur le frontend.

## 3. Tester en local

Avec Docker (PostgreSQL et ses données sont conservés dans le volume `postgres-data`) :

```bash
docker compose up --build
```

- Site : http://localhost:8081
- API : http://localhost:8080/api/info
- PostgreSQL local : `localhost:5432`, base/utilisateur `doctx`. Le mot de passe local par défaut est `doctx` ; remplacez-le avec `DB_PASSWORD` si nécessaire.

Sans Docker : configurez `DB_URL`, `DB_USER` et `DB_PASSWORD` pour votre PostgreSQL, puis lancez
`cd backend && mvn spring-boot:run`. Ouvrez ensuite `frontend/public/index.html` après avoir mis
`window.DX_API_BASE = "http://localhost:8080/api";` dans `frontend/public/config.js`.
Les tests d'intégration Maven démarrent leur propre PostgreSQL avec Testcontainers et nécessitent Docker.

## Comptes de démonstration

| Rôle    | E-mail               | Mot de passe  |
|---------|----------------------|---------------|
| Patient | patient@docteurx.cd  | docteurx2026  |
| Médecin | medecin@docteurx.cd  | docteurx2026  |
| Opérateur d'urgence | urgentiste@docteurx.cd | docteurx2026 |
| Pharmacien (PharmaCongo Gombe, bouton « Pharmacien ») | pharmacie.gombe@docteurx.cd | docteurx2026 |
| Pharmacien (Pharmacie Centrale de Lemba, sans bouton) | pharmacien@docteurx.cd | docteurx2026 |
| Contrôleur (autorité de contrôle) | controleur@docteurx.cd | docteurx2026 |
| Admin   | admin@docteurx.cd    | docteurx2026  |

La page de connexion publique n'affiche plus de comptes de démonstration. Pour les tests internes, ouvrez
`login.html?demo` : les boutons « Patient / Médecin / Urgentiste / Pharmacien / Contrôleur / Admin » y ouvrent directement ces comptes
(uniquement si `DEMO_LOGIN=true`). On peut aussi se connecter normalement avec les e-mails ci-dessus.
Le médecin de démonstration est déjà vérifié (numéro d'Ordre fictif `DEMO-0001`).
Un compte administrateur ne peut pas être créé depuis la page d'inscription.

⚠️ Ces mots de passe sont publics : en production, définissez `ADMIN_PASSWORD` sur Render et
passez `DEMO_LOGIN=false` dès que des personnes réelles utilisent la plateforme.

## Variables d'environnement

**Backend**

| Variable       | Défaut                                                        | Rôle                                   |
|----------------|---------------------------------------------------------------|----------------------------------------|
| `PORT`         | `8080`                                                        | Port HTTP (fourni par Render)          |
| `DB_URL`       | `jdbc:postgresql://localhost:5432/doctx`                      | URL JDBC PostgreSQL                    |
| `DB_USER` / `DB_PASSWORD` | `doctx` / `doctx`                                  | Identifiants PostgreSQL                |
| `DEMO_DATA`    | `true`                                                        | Données de démo si la base est vide    |
| `DEMO_LOGIN`   | `true`                                                        | Boutons « compte de démonstration » (mettre `false` à l'ouverture au public) |
| `ADMIN_PASSWORD` | vide                                                        | Remplace au démarrage le mot de passe de `admin@docteurx.cd` (12 caractères min.) |
| `STUN_URLS` | STUN publics Google | Serveurs STUN des appels (séparés par des virgules) |
| `TURN_URLS` / `TURN_USERNAME` / `TURN_CREDENTIAL` | vide | Serveur TURN des appels (conseillé en production) |
| `CORS_ORIGINS` | `http://localhost:*,http://127.0.0.1:*,https://*.onrender.com`| Sites autorisés à appeler l'API        |
| `SESSION_HEURES` | `12`                                                        | Durée d'une session                    |
| `PAIEMENT_FOURNISSEUR` | `test` | Paiement Mobile Money : `test` (simulation, aucun argent réel), `flexpay` (agrégateur FlexPay) ou `aucun` (paiement à la remise seulement) |
| `FLEXPAY_URL` | vide | Adresse de l'API FlexPay fournie avec les identifiants (environnement de test, puis de production), ex. `https://…/api/rest/v1` |
| `FLEXPAY_CHECK_URL` | `FLEXPAY_URL` | Adresse de vérification des transactions, si FlexPay en donne une distincte |
| `FLEXPAY_MERCHANT` / `FLEXPAY_TOKEN` | vide | Code marchand et jeton (Bearer) FlexPay : à saisir comme secrets sur Render |
| `PAIEMENT_URL_RAPPEL` | vide | Adresse publique de rappel, ex. `https://docteurx.com/api/paiements/rappel` |
| `PAIEMENT_DEVISE` | `CDF` | Devise des paiements (`CDF` ou `USD`) |
| `URGENCE_RELAIS_SECONDES` | `120`                                              | Délai avant qu'une alerte non prise en charge par un opérateur soit relayée aux médecins et admins |
| `APP_URL` | `https://docteurx.com` | Adresse publique du site (liens des e-mails) |
| `DEMANDE_EXPIRATION_HEURES` | `24` | Une demande de consultation sans médecin est close après ce délai (le patient est prévenu) |
| `EMAIL_FOURNISSEUR` | `journal` | `brevo`, `resend`, `journal` (rien n'est envoyé, visible dans les logs et par l'admin) ou `aucun` |
| `EMAIL_CLE_API` | vide | Clé API du fournisseur d'e-mails : secret Render uniquement |
| `EMAIL_EXPEDITEUR` / `EMAIL_NOM_EXPEDITEUR` | `notifications@docteurx.com` / `Docteur X` | Expéditeur (domaine vérifié chez le fournisseur) |
| `EMAIL_EXCLUSIONS` | `@docteurx.cd,@test.cd,@exemple.cd` | Adresses jamais écrites (comptes de démonstration) |
| `EMAIL_DELAI_CONNECTE_MINUTES` | `15` | Utilisateur connecté : e-mail seulement si la notification reste non lue ce temps |

**Frontend**

| Variable  | Rôle |
|-----------|------|
| `API_URL` | URL publique de l'API si le frontend est servi à part, ex. `https://docteurx-api.onrender.com/api`. Vide : appels vers `/api` sur la même origine. |

## Rôles et comptes

| Rôle | Création | Accès |
|------|----------|-------|
| Patient | Inscription libre | Actif tout de suite : consultation, messagerie, pharmacie, urgence |
| Médecin | Inscription avec **numéro d'Ordre**, spécialité et téléphone | **En attente** jusqu'à l'approbation par un administrateur : il ne voit que « Mon profil » et ses notifications |
| Pharmacien | Inscription avec **numéro d'Ordre des pharmaciens** et officine (nom, adresse, commune) | **En attente** jusqu'à l'approbation : il renseigne déjà son stock et ses prix ; son officine n'apparaît aux patients qu'une fois le compte vérifié |
| Opérateur d'urgence (`urgentiste`) | Créé par un administrateur (mot de passe temporaire à changer à la première connexion) ; pas forcément médecin | Page **Régulation** : prend la garde, reçoit les alertes en premier, appelle le patient, engage l'ambulance et suit ses étapes, clôture |
| Contrôleur (`controleur`) | Créé par un administrateur (page Utilisateurs) ; destiné à l'agence gouvernementale de contrôle | **Comptes pros** uniquement : vérifie les numéros d'Ordre des médecins et des pharmaciens, approuve, refuse, suspend, réactive, imprime la fiche de vérification. N'a accès ni aux utilisateurs, ni aux dossiers, ni au journal d'audit |
| Administrateur | Par un autre administrateur (page Utilisateurs), jamais par l'inscription publique | Tableau de bord, comptes pros (comme le contrôleur), utilisateurs, ordonnances, urgences, journal d'audit |

Cycle d'un compte médecin : `en_attente` → `actif` (approuvé) ou `refuse` (motif obligatoire, le médecin corrige et renvoie) ; un compte actif peut être `suspendu` puis réactivé. Changer de numéro d'Ordre relance la vérification. Chaque décision est tracée (table `decision_compte`).

Au premier démarrage de cette version, les médecins déjà inscrits sans numéro d'Ordre passent en attente (sauf le compte de démonstration) : ils renseignent leur numéro dans « Mon profil ».

## Pharmacie et paiement

**Gestion de l'officine (pharmacien).**

| Page | Contenu |
|------|---------|
| Commandes | Commandes à traiter, en cours, terminées ; bon de préparation et reçu imprimables |
| Stock | Prix et stock de chaque produit ; **ajustements** : entrée (réception), sortie (périmé, cassé, perdu… motif obligatoire), inventaire (stock compté) ; onglet **Mouvements** (historique complet, ventes et retours d'annulation compris) ; fiche d'inventaire imprimable avec colonne « stock compté » |
| Produits et catégories | **Produits propres** à l'officine (parapharmacie, hygiène, produits locaux) : créer, modifier, supprimer (un produit déjà commandé est archivé, retiré de la vente, et reste dans l'historique) ; **catégories** propres : créer, renommer (les produits suivent), supprimer si vide. Les catégories du catalogue commun restent en lecture seule |
| Journal | Tout ce qui s'est passé dans l'officine : connexions, commandes reçues, acceptées, payées, remises, ordonnances vérifiées, prix, stock, produits, catégories ; filtres et impression |
| Mon officine | Fiche montrée aux patients (adresse, horaires, autorisation, livraison), ouverture aux commandes |

Un produit propre n'est visible que de son officine (et des patients) ; les autres pharmacies ne le voient pas.

**Spécialités étrangères.** Un médicament non disponible au pays peut être proposé « sur importation » : dans Stock
(colonne « Importation (jours) ») ou à la création d'un produit, le pharmacien indique le délai de livraison. Le patient
le voit « Sur importation · livraison sous N jours », peut le commander sans stock, et la commande affiche la date de
livraison estimée. Ces lignes ne sont pas retirées du stock.

**Commande et paiement.**

1. Chaque pharmacien vérifié tient le **prix et le stock** de son officine (page « Stock »).
   Le patient voit, pour chaque médicament, le meilleur prix et le nombre de pharmacies qui l'ont en stock.
2. Au moment de commander, le patient **compare les pharmacies** capables de servir tout son panier
   (prix, frais de livraison), choisit livraison ou retrait, et paiement Mobile Money ou à la remise.
3. Médicament sur ordonnance : le patient joint une **ordonnance validée par un médecin**. Elle porte un
   **code de vérification** (`XXXX-XXXX`) que le pharmacien contrôle ; elle n'est délivrée qu'une fois.
4. Le pharmacien **accepte** (stock réservé, ordonnance marquée délivrée) ou **refuse** avec un motif.
5. Mobile Money : le patient paie une fois la commande acceptée. L'agrégateur envoie l'invite sur son téléphone ;
   le résultat est **vérifié auprès de l'agrégateur** (rappel sur `/api/paiements/rappel` ou interrogation toutes
   les 10 s), jamais cru sur la seule foi du rappel. Sans validation en 10 minutes, la demande expire.
6. Préparation → livraison ou retrait → **remise contre le code à 4 chiffres** que seul le patient connaît
   (5 essais par quart d'heure). Paiement à la remise : encaissé à ce moment-là.
7. Annulation après paiement : stock remis, paiement « à rembourser », administrateurs prévenus.

**Agrégateur Mobile Money.** Le code passe par l'interface `PasserellePaiement` (initier, vérifier). Deux agrégateurs :

- `test` : simule la validation sur le téléphone, n'encaisse rien ; les patients voient « Mobile Money bientôt disponible »
  et peuvent essayer le parcours (boutons de simulation) ou payer à la remise ;
- `flexpay` (`PasserelleFlexPay`) : `POST {FLEXPAY_URL}/paymentService` (marchand, type 1 = Mobile Money, téléphone `243XXXXXXXXX`,
  référence, montant, devise, adresse de rappel) puis `GET {FLEXPAY_CHECK_URL}/check/{orderNumber}` ; le statut de la transaction
  (`0` réussi, `1` échoué) fait foi, le rappel ne fait que déclencher la vérification.

Adresses de production connues (à confirmer avec FlexPay, qui fournit aussi celles de test) :
`FLEXPAY_URL=https://corporateapi.flexpay.cd/api/rest/v1` et `FLEXPAY_CHECK_URL=https://apicheck.flexpaie.com/api/rest/v1`.

Activer FlexPay en test : `PAIEMENT_FOURNISSEUR=flexpay`, `FLEXPAY_URL`, `FLEXPAY_MERCHANT`, `FLEXPAY_TOKEN`, `PAIEMENT_URL_RAPPEL`.
S'il manque une variable, le serveur le signale au démarrage et désactive Mobile Money (paiement à la remise seulement).

## Impression et PDF

Les documents s'impriment depuis le navigateur (choisir « Enregistrer au format PDF » pour un fichier) ; ils sont mis en page en A4
avec l'en-tête Docteur X et ne quittent pas l'appareil.

| Document | Où | Pour |
|----------|-----|------|
| Ordonnance (prescription, médecin et n° d'Ordre, code de vérification) | Accueil du patient, Ordonnances du médecin | Patient, médecin |
| Reçu de paiement / récapitulatif de commande | Pharmacie (patient), Commandes (pharmacien) | Patient, pharmacien |
| Bon de préparation (cases à cocher, visa) | Commandes | Pharmacien |
| Fiche d'inventaire, mouvements de stock, liste des produits, journal, fiche de l'officine | Espace pharmacien | Pharmacien |
| Fiche de vérification professionnelle (historique des décisions, visa) | Comptes pros | Contrôleur, admin |
| Fiche d'intervention d'urgence (alerte, ambulance, échanges horodatés) | Régulation | Opérateur, médecin, admin |
| Journal d'audit (filtres en cours) | Journal d'audit | Admin |

## Demande de consultation : le premier médecin disponible

Depuis la v4.5.0, **le patient ne choisit plus son médecin**.

1. Le patient décrit son besoin (`teleconsultation.html`), avec une spécialité facultative et, s'il vient d'un
   pré-diagnostic, le dossier joint. Une seule demande en attente à la fois ; il peut l'annuler.
2. La demande est envoyée aux **médecins disponibles et connectés** de la spécialité. S'il n'y en a aucun, elle va aux
   généralistes disponibles. Si personne n'est en ligne, elle va à tous les médecins de la spécialité,
   qui sont prévenus par notification et **par e-mail**.
3. Les médecins voient la demande en temps réel (page **Consultations**) avec l'âge, le sexe et le motif, sans le nom du patient.
4. **Le premier qui accepte l'obtient** : la prise est atomique en base, et les autres reçoivent « Un autre médecin a déjà pris
   en charge cette demande ». La demande disparaît chez eux et leur notification est retirée.
5. La conversation s'ouvre seule chez le patient, avec le motif comme premier message. Le médecin voit aussitôt le **dossier complet**.
6. Une demande sans réponse est close après `DEMANDE_EXPIRATION_HEURES` (24 h par défaut), et le patient est prévenu.

Les conversations existantes restent accessibles. Le patient peut toujours écrire ou appeler un médecin avec qui il a déjà consulté.

**Dossier complet du patient** (bouton « Dossier » de la conversation, réservé au médecin de la consultation) :

- l'identité : nom, sexe, âge, date de naissance, téléphone ;
- le motif de la demande en cours ;
- les **photos et documents de toutes ses consultations**, y compris avec d'autres médecins ;
- ses pré-diagnostics et ordonnances, avec leurs photos ;
- la liste de ses consultations et de ses alertes d'urgence.

Chaque ouverture est tracée dans le journal d'audit (`dossier_consulte`, `photo_consultee`). Le médecin ne lit pas
les conversations de ses confrères : il voit seulement les pièces jointes et la liste des consultations.

## Téléconsultation : disponibilité et pièces jointes

**Disponibilité réelle des médecins**, mise à jour toute seule (événement temps réel « presence », vérifié toutes les 5 s) :

| Statut | Quand |
|--------|-------|
| Disponible | Le médecin s'est mis disponible et il est connecté |
| En consultation | Il est en appel audio ou vidéo |
| Sur une urgence | Il a pris en charge une alerte d'urgence en cours |
| Bientôt disponible | Choisi par le médecin (avec son message, ex. « Dans 15 min ») |
| Hors ligne | Disponible mais déconnecté depuis plus de 90 s |
| Indisponible | Choisi par le médecin |

**Pièces jointes** dans la messagerie (patient et médecin) : photo (JPEG, PNG, WebP) ou PDF, 5 Mo au plus,
par le trombone ou « Prendre une photo » (caméra arrière par défaut). Le contenu est vérifié (signature du fichier)
et seuls les deux participants peuvent l'ouvrir. Le pré-diagnostic accepte toujours jusqu'à 3 photos.

## Âge et sexe du patient

Date de naissance et sexe sont obligatoires à l'inscription d'un patient ; pour les comptes plus anciens, ils sont demandés
une fois avant le premier pré-diagnostic (et modifiables dans « Mon compte »). Ils sont recopiés sur l'ordonnance au moment
de la demande et affichés au médecin (« 38 ans · Femme »), au pharmacien et sur l'ordonnance imprimée.

## Caméras

Pendant un appel vidéo (téléconsultation ou urgence), le bouton **Changer** bascule entre les caméras de l'appareil
(avant / arrière sur un téléphone) sans couper l'appel : la nouvelle image est envoyée au correspondant.
Dans le pré-diagnostic, **Prendre une photo** ouvre la caméra arrière dans l'application, avec le même bouton de changement ;
« Choisir une image » reste possible. Le bouton n'apparaît que si l'appareil a au moins deux caméras.

## Régulation des urgences

1. Le patient signale une urgence (page Urgence ou orientation « ambulance » du pré-diagnostic).
2. L'alerte part aux **opérateurs en garde**. S'il n'y en a aucun, ou si personne ne la prend en charge
   en 2 minutes (`URGENCE_RELAIS_SECONDES`), elle est **relayée** aux médecins vérifiés et aux administrateurs.
3. L'opérateur prend en charge, écrit au patient, l'**appelle en audio ou en vidéo depuis l'alerte**
   (le patient peut le rappeler), puis enregistre l'**ambulance** qu'il a engagée auprès d'un service réel :
   `engagee` (service obligatoire) → `sur_place` → `transport` (hôpital de destination) → `arrivee`, ou `annulee` (motif).
   Le patient est notifié à chaque étape. Aucune ambulance n'est annoncée sans action d'un opérateur.
4. Clôture avec une note obligatoire, refusée tant qu'une ambulance est en intervention.

## Sécurité des comptes

- Session dans un **cookie HttpOnly** (`dx_session`, SameSite=Lax, Secure en HTTPS) : aucun jeton lisible par le JavaScript
  des pages. Les requêtes qui modifient des données portent l'en-tête `X-Requested-With` (protection CSRF).
  Les clients d'API (tests, frontend sur un autre domaine) utilisent toujours `Authorization: Bearer`.
- **5 essais** de connexion incorrects par compte (20 par adresse IP) sur 15 minutes, puis 429 ; message identique
  que le compte existe ou non.
- Changement de mot de passe dans « Mon compte » : les autres appareils sont déconnectés.
- Suspension ou réinitialisation par l'administration : toutes les sessions du compte sont fermées.
- **Journal d'audit** (`journal_audit`, page `journal.html`, export CSV) : connexions et échecs, consultations
  de dossiers et de photos, décisions d'ordonnance, décisions sur les comptes, gardes, urgences et ambulances,
  consentements. Aucune route ne permet de modifier ou supprimer une entrée.
- **Consentement** explicite, daté et versionné, au traitement des données de santé avant le pré-diagnostic
  (retirable dans « Mon compte ») ; acceptation des CGU à l'inscription. Textes : `cgu.html`, `confidentialite.html`
  (projets à faire valider par un juriste).
- Au démarrage, `MigrationsSchema` retire les contraintes CHECK qu'Hibernate pose sur les colonnes d'énumération
  (sinon le nouveau rôle serait refusé par une base existante). À remplacer par Flyway.

## Notifications

- **Temps réel** : flux Server-Sent Events `/api/notifications/flux` ouvert avec un ticket à usage unique (`POST /api/notifications/ticket`). Repli automatique sur une interrogation toutes les 30 s si le flux est coupé.
- **Regroupement** : plusieurs messages d'une même conversation donnent une seule notification (« 3 nouveaux messages de… »).
- **Centre de notifications** dans la barre du haut, page d'historique `notifications.html` (filtres, non lues, pagination), pastilles du menu (messages, ordonnances, comptes à vérifier, urgences), compteur dans le titre de l'onglet, alertes du navigateur sur demande.
- **E-mail** : quand l'utilisateur n'est pas connecté (aucun onglet ouvert depuis 90 s), ses nouvelles notifications lui sont
  envoyées par e-mail en moins de 30 s, regroupées en un seul message. S'il est connecté mais ne lit pas une notification pendant
  15 min (`EMAIL_DELAI_CONNECTE_MINUTES`), il la reçoit aussi. Une rafale de messages d'une même conversation donne un seul e-mail
  tant qu'ils ne sont pas lus.
  **Secret médical** : l'e-mail contient seulement le titre (« Nouveau message de Dr X », « Demande de consultation · Pédiatrie »),
  jamais le contenu d'un message, le motif ni l'ordonnance. Le lien ouvre la page après connexion (`login.html?suite=…`).
  Chacun peut désactiver ces e-mails dans **Mon compte**. Les adresses de démonstration (`@docteurx.cd`) ne reçoivent rien.
- **Mise en service des e-mails** (Brevo, gratuit jusqu'à 300 e-mails/jour) : créer un compte sur brevo.com, puis
  *Senders, Domains & Dedicated IPs → Domains → Add a domain* `docteurx.com`. Ajouter chez LWS (Zone DNS) les enregistrements TXT
  (code Brevo, DKIM) et ajuster le SPF et le DMARC indiqués par Brevo. Créer ensuite une clé API
  (*SMTP & API → API Keys*). Sur Render, mettre `EMAIL_FOURNISSEUR=brevo` et `EMAIL_CLE_API=<clé>` (secret).
  L'admin vérifie l'envoi avec `POST /api/admin/emails/test` et voit les derniers envois avec `GET /api/admin/emails`.
- Les connexions temps réel sont gardées en mémoire : prévu pour **une seule instance** du service. Pour plusieurs instances, il faudra un relais (Redis, PostgreSQL LISTEN/NOTIFY).

## Appels audio et vidéo

- Bouton téléphone / caméra en tête de chaque conversation (patient ↔ médecin vérifié). L'appel sonne
  sur **toutes les pages** ouvertes du correspondant (écran plein, sonnerie, alerte du navigateur si
  l'onglet est caché) ; décrocher sur un appareil arrête la sonnerie sur les autres.
- Média en direct entre les navigateurs (WebRTC, chiffré DTLS-SRTP) ; le serveur ne relaie que la
  signalisation, par le flux temps réel. Sonnerie de 45 s, puis **appel manqué** : notification
  « Appel vidéo manqué de… » (regroupée) avec lien vers la conversation.
- Journal dans le fil : « Appel vidéo · 3 min 05 s », « Appel audio manqué », « refusé », « sans réponse ».
- Un seul appel à la fois par personne (409 si occupé). Quitter la page raccroche.
- **Réseaux mobiles** : le STUN public suffit sur la plupart des connexions, mais derrière certains
  opérateurs (NAT symétrique) il faut un serveur **TURN** : renseignez `TURN_URLS`, `TURN_USERNAME`,
  `TURN_CREDENTIAL` (ex. coturn sur un petit VPS, ou un service TURN managé). Sans TURN, l'appel
  échoue proprement après 25 s avec un message invitant à continuer par écrit.
- Exige HTTPS (Render le fournit) et l'accord du navigateur pour le micro / la caméra.

## API REST

Préfixe `/api`, authentification par cookie de session (navigateur) ou `Authorization: Bearer <jeton>` (clients d'API), erreurs au format `{"erreur": "…"}`.

| Méthode  | Route                                   | Rôle                     | Usage |
|----------|-----------------------------------------|--------------------------|-------|
| GET      | /info · /specialites                    | public                   | Santé du serveur, spécialités |
| POST     | /auth/inscription · /auth/connexion     | public                   | Compte (médecin : `numeroOrdre`, `specialite`, `telephone`) |
| POST     | /auth/demo/{role}                       | public (si `DEMO_LOGIN`) | Comptes de démonstration |
| GET      | /auth/moi                               | connecté                 | Profil et statut du compte |
| POST     | /auth/mot-de-passe · /auth/deconnexion · /auth/cookie | connecté   | Changer le mot de passe, se déconnecter, reprendre une ancienne session |
| PUT      | /compte                                 | connecté                 | Nom, téléphone |
| PUT      | /compte/preferences                     | connecté                 | `notificationsEmail` : copie des notifications par e-mail |
| POST/DELETE | /compte/consentement                 | patient                  | Donner / retirer le consentement aux données de santé |
| GET      | /notifications?avant=&filtre=&nonLues=  | connecté                 | Historique paginé |
| GET      | /notifications/resume                   | connecté                 | Compteurs du menu |
| POST     | /notifications/{id}/lecture · /lecture-toutes | connecté           | Marquer lu |
| POST/GET | /notifications/ticket · /notifications/flux?ticket= | connecté     | Temps réel (SSE) |
| GET/PUT  | /medecins/moi                           | médecin (même en attente) | Profil professionnel |
| POST     | /medecins/moi/soumission                | médecin refusé           | Renvoyer la demande |
| PUT      | /medecins/moi/disponibilite             | médecin vérifié          | Disponible, bientôt, absent |
| GET      | /medecins · /medecins/{id}              | connecté                 | Médecins vérifiés uniquement |
| GET      | /admin/comptes?statut= · /admin/comptes/{id} | admin, contrôleur   | Demandes et historique |
| POST     | /admin/comptes/{id}/approbation · /refus · /suspension · /reactivation | admin, contrôleur | Décisions |
| POST     | /demandes                                | patient                  | Demande de consultation (`motif`, `specialite` facultative, `ordonnanceId`) |
| GET      | /demandes/miennes · /demandes/{id}       | patient, médecin         | Suivi de la demande (médecin attribué, conversation) |
| GET      | /demandes/en-attente                     | médecin vérifié          | File des demandes visibles par ce médecin |
| POST     | /demandes/{id}/acceptation · /annulation | médecin vérifié / patient | Prendre la demande (le premier gagne, les autres reçoivent 409) / annuler |
| GET/POST | /conversations · /conversations/{id}/messages | patient, médecin vérifié | Messagerie (accusés de lecture). `POST /conversations` reprend seulement une conversation existante |
| GET      | /conversations/{id}/dossier · /dossier/fichiers/{messageId} | médecin de la conversation | Dossier complet du patient, pièces jointes de ses consultations |
| GET/POST | /ordonnances · /ordonnances/{id}/validation · /ajustement | médecin vérifié, admin | Forum |
| POST/GET | /ordonnances/{id}/photos · /photos/{photo} | patient / soignants   | Photos jointes (3 max., 3 Mo) |
| POST/GET | /urgences · /urgences/miennes            | patient                  | Signaler, suivre |
| GET      | /urgences?filtre=actives\|toutes         | opérateur, médecin vérifié, admin | File de régulation |
| GET/PUT  | /urgences/garde                          | opérateur (PUT), équipe (GET) | Prendre / quitter la garde |
| POST     | /urgences/{id}/messages · /prise-en-charge · /cloture | participants | Échanges et statut (note obligatoire pour l'équipe) |
| POST     | /urgences/{id}/ambulance                 | équipe                   | Étape d'ambulance (`engagee`, `sur_place`, `transport`, `arrivee`, `annulee`) |
| GET      | /appels/config · /appels/actifs          | participants             | Serveurs ICE, appel en sonnerie |
| POST     | /appels                                  | participants             | Lancer (`conversationId` ou `alerteId`, `type` audio\|video) |
| POST     | /appels/{id}/reponse · /signal · /fin    | participants             | Décrocher/refuser, signalisation WebRTC, raccrocher |
| GET      | /medicaments                             | connecté                 | Catalogue : meilleur prix et nombre de pharmacies |
| POST     | /commandes/devis · /commandes            | patient                  | Comparer les pharmacies, commander |
| GET      | /commandes/miennes · /commandes/ordonnances | patient               | Suivi, ordonnances utilisables |
| POST     | /commandes/{id}/annulation · /commandes/{id}/paiements | patient    | Annuler, payer par Mobile Money |
| GET/POST | /paiements/config · /paiements/{id}/simulation · /paiements/rappel | patient / public | Mode de paiement, simulation (test), rappel de l'agrégateur |
| GET/PUT  | /officine · /officine/stock              | pharmacien (même en attente) | Fiche de l'officine, prix et stock |
| GET/POST | /officine/commandes · /{id}/acceptation · /refus · /annulation · /expedition · /remise | pharmacien vérifié | Traitement des commandes |
| GET      | /officine/ordonnances/{code}             | pharmacien vérifié       | Vérifier une ordonnance par son code |
| GET/POST/PUT/DELETE | /officine/categories · /officine/categories/{id} | pharmacien | Catégories propres |
| GET/POST/PUT/DELETE | /officine/produits · /officine/produits/{id} · POST /{id}/restauration | pharmacien | Produits propres (suppression ou archivage) |
| POST     | /officine/stock/{medicamentId}/mouvements | pharmacien             | Entrée, sortie (motif), inventaire |
| DELETE   | /officine/stock/{medicamentId}           | pharmacien               | Ne plus vendre un article du catalogue commun |
| GET      | /officine/mouvements?medicamentId=&type=&avant= · /officine/journal?q=&avant= | pharmacien | Mouvements de stock, journal de la pharmacie |
| GET/POST | /admin/utilisateurs · /admin/utilisateurs/{id}/suspension · /reactivation · /reinitialisation | admin | Comptes (création d'opérateurs, de contrôleurs et d'admins, mot de passe temporaire) |
| GET      | /admin/journal · /admin/journal.csv      | admin                    | Journal d'audit, export |
| GET/POST | /admin/emails · /admin/emails/test       | admin                    | Fournisseur, derniers e-mails, e-mail de test |
| GET/POST | /admin/stats · /admin/dossiers · /admin/rendez-vous · /admin/actions/{type} | admin | Pilotage |

## CI/CD

Le fichier `.github/workflows/ci.yml` s'exécute à chaque push et pull request :

1. **Frontend** : vérification de la syntaxe de tous les scripts des pages.
2. **Backend** : `mvn verify` (tests d'intégration sur un vrai PostgreSQL via Testcontainers).
3. **Image** : construction du `Dockerfile` racine, démarrage avec PostgreSQL et contrôle de `/api/info`.
4. **Déploiement** : sur `main`, Render déploie seulement si ces étapes réussissent.

Réglage côté Render (une seule fois) : service → **Settings → Auto-Deploy → « After CI Checks Pass »** (équivalent de `autoDeployTrigger: checksPass` dans `render.yaml`).
Variante : créer un *Deploy Hook* dans Render, l'enregistrer dans GitHub comme secret `RENDER_DEPLOY_HOOK_URL`, et mettre l'Auto-Deploy de Render sur « Off » ; le job `deploy` déclenchera alors le déploiement.

## Avant une vraie mise en production

- Numéro d'urgence réel : `DX_CONFIG.emergencyDisplay` et `emergencyTel` dans `frontend/public/sidebar.js`.
- Le mot de passe PostgreSQL transmis dans une conversation doit être renouvelé, puis renseigné
  uniquement comme variable secrète `DB_PASSWORD` sur Render.
- Un serveur TURN pour les appels sur réseaux mobiles (`TURN_URLS`, `TURN_USERNAME`, `TURN_CREDENTIAL`).
- `ADMIN_PASSWORD` défini, `DEMO_LOGIN=false`, `DEMO_DATA=false`, `CORS_ORIGINS` limité au domaine du site, `APP_URL=https://docteurx.com`.
- La vérification du numéro d'Ordre reste manuelle (pas de registre public en ligne) : conservez
  la confirmation écrite de l'Ordre pour chaque approbation.
- FlexPay en production : identifiants de production, `FLEXPAY_URL` de production et test d'un vrai paiement de faible montant ;
  en attendant, mettre `PAIEMENT_FOURNISSEUR=aucun` dès que de vrais patients commandent (pas de mode test en public).
- Créer les comptes des agents de l'autorité de contrôle (rôle Contrôleur) et leur transmettre la procédure de vérification.
- Supprimer ou désactiver les deux officines de démonstration (`DEMO_DATA=false` sur une base neuve).
- Créer les comptes des opérateurs d'urgence réels (page Utilisateurs) et organiser leurs gardes.
- Faire valider `cgu.html` et `confidentialite.html` par un juriste et les compléter (responsable, délégué).
- E-mails : brancher Brevo (voir « Notifications ») et vérifier le domaine `docteurx.com`. Sinon les e-mails restent en mode journal.
- Non encore branchés : SMS, e-mail de mot de passe oublié, QR code sur
  l'ordonnance imprimée (le code de vérification y figure déjà), migrations Flyway. Les ambulances sont enregistrées
  par l'opérateur après confirmation du service : aucune liaison automatique avec un service d'ambulance.
