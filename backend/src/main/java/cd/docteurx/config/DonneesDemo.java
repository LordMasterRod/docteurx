package cd.docteurx.config;

import cd.docteurx.domain.*;
import cd.docteurx.repository.*;
import cd.docteurx.service.AuthService;
import cd.docteurx.service.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Remplit la base au premier démarrage (base vide) :
 * comptes de démonstration, catalogue, médecins, dossiers et ordonnances.
 * Désactivable avec docteurx.demo.donnees=false.
 */
@Component
public class DonneesDemo implements CommandLineRunner {

    private static final Logger LOG = LoggerFactory.getLogger(DonneesDemo.class);
    /** Mot de passe des trois comptes de démonstration. */
    public static final String MOT_DE_PASSE_DEMO = "docteurx2026";
    /** Numéro d'Ordre fictif du médecin de démonstration. */
    public static final String NUMERO_ORDRE_DEMO = "DEMO-0001";

    private final boolean actif;
    private final AuthService auth;
    private final UtilisateurRepository utilisateurs;
    private final MedicamentRepository medicaments;
    private final MedecinRepository medecins;
    private final DossierPatientRepository dossiers;
    private final OrdonnanceRepository ordonnances;
    private final DecisionCompteRepository decisions;
    private final NotificationService notifications;
    private final OfficineRepository officines;
    private final OffreRepository offres;
    private final cd.docteurx.service.OrdonnanceService ordonnanceService;
    private final String motDePasseAdmin;
    private final cd.docteurx.repository.CategorieProduitRepository categoriesProduits;
    private final cd.docteurx.repository.MouvementStockRepository mouvementsStock;

    public DonneesDemo(@Value("${docteurx.demo.donnees:true}") boolean actif, AuthService auth,
                       UtilisateurRepository utilisateurs, MedicamentRepository medicaments,
                       MedecinRepository medecins, DossierPatientRepository dossiers,
                       OrdonnanceRepository ordonnances, DecisionCompteRepository decisions,
                       NotificationService notifications, OfficineRepository officines, OffreRepository offres,
                       cd.docteurx.service.OrdonnanceService ordonnanceService,
                       @Value("${docteurx.admin.mot-de-passe:}") String motDePasseAdmin,
                       cd.docteurx.repository.CategorieProduitRepository categoriesProduits,
                       cd.docteurx.repository.MouvementStockRepository mouvementsStock) {
        this.categoriesProduits = categoriesProduits;
        this.mouvementsStock = mouvementsStock;
        this.decisions = decisions;
        this.notifications = notifications;
        this.officines = officines;
        this.offres = offres;
        this.ordonnanceService = ordonnanceService;
        this.motDePasseAdmin = motDePasseAdmin;
        this.actif = actif;
        this.auth = auth;
        this.utilisateurs = utilisateurs;
        this.medicaments = medicaments;
        this.medecins = medecins;
        this.dossiers = dossiers;
        this.ordonnances = ordonnances;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (!actif || utilisateurs.count() > 0) {
            lierProfilsMedecinsExistants();
            migrerStatuts();
            definirMotDePasseAdmin();
            renommerAdministrateur();
            if (actif) { assurerOperateurDemo(); assurerControleurDemo(); assurerPharmaciesDemo(); assurerGestionOfficineDemo(); assurerIdentitePatientDemo(); assurerSpecialiteEtrangereDemo(); }
            int codes = ordonnanceService.attribuerCodesManquants();
            if (codes > 0) LOG.info("{} ordonnance(s) validée(s) ont reçu leur code de vérification.", codes);
            return;
        }
        String mdp = auth.hacher(MOT_DE_PASSE_DEMO);

        Utilisateur patient = new Utilisateur("Didier Muamba", "patient@docteurx.cd", Role.PATIENT, mdp);
        patient.setStatut(StatutCompte.ACTIF);
        patient.setTelephone("+243810000001");
        patient.setIdentite(java.time.LocalDate.of(1994, 3, 12), "M");
        patient = utilisateurs.save(patient);
        Utilisateur medecin = new Utilisateur("Dr Joseph Mukendi", "medecin@docteurx.cd", Role.MEDECIN, mdp);
        medecin.setStatut(StatutCompte.ACTIF);
        medecin.setNumeroOrdre(NUMERO_ORDRE_DEMO);
        medecin.setTelephone("+243810000002");
        medecin = utilisateurs.save(medecin);
        Utilisateur admin = new Utilisateur(NOM_ADMIN, "admin@docteurx.cd", Role.ADMIN, mdp);
        admin.setStatut(StatutCompte.ACTIF);
        utilisateurs.save(admin);
        assurerOperateurDemo();
        assurerControleurDemo();

        medicaments.saveAll(List.of(
            new Medicament("Paracétamol 500 mg",  "Antalgique",         2500,  "Pharmacie Centrale", true,  false, "Boîte de 16 comprimés", null),
            new Medicament("Amoxicilline 500 mg", "Antibiotique",       8000,  "PharmaCongo",        true,  true,  "Boîte de 12 gélules", null),
            new Medicament("Ibuprofène 400 mg",   "Anti-inflammatoire", 4500,  "Pharmacie Générale", false, false, "Boîte de 20 comprimés", null),
            new Medicament("Metformine 850 mg",   "Antidiabétique",     12000, "PharmaMed",          true,  true,  "Boîte de 30 comprimés", null),
            new Medicament("Amlodipine 5 mg",     "Antihypertenseur",   15000, "Pharmacie Centrale", false, true,  "Boîte de 30 comprimés", "3 à 5 jours"),
            new Medicament("Vitamine C 500 mg",   "Supplément",         1500,  "PharmaCongo",        true,  false, "Tube de 20 comprimés", null),
            new Medicament("Amoxiclav 625 mg",    "Antibiotique",       11000, "PharmaMed",          true,  true,  "Boîte de 14 comprimés", null),
            new Medicament("Loratadine 10 mg",    "Antihistaminique",   3500,  "Pharmacie Générale", true,  false, "Boîte de 10 comprimés", null)));

        Medecin medecinPrincipal = new Medecin("Dr Joseph Mukendi", "Médecine générale", "now", "Disponible", 4.8, 1240, 12, "FR · Lingala", "#155eef");
        medecinPrincipal.setUtilisateur(medecin);
        medecinPrincipal.majProfil("Médecine générale", 12, "Français, Lingala",
                "Médecin généraliste à Kinshasa. Je prends en charge les fièvres, infections courantes et le suivi des maladies chroniques.",
                "Médecin généraliste, Centre de santé de Lemba (depuis 2018)\nMédecin urgentiste, Hôpital du Cinquantenaire (2014–2018)",
                "Doctorat en médecine, Université de Kinshasa (2013)",
                "Kinshasa, Lemba");
        medecinPrincipal.majDisponibilite("now", "Disponible");
        medecins.saveAll(List.of(
            medecinPrincipal,
            new Medecin("Dr Marie Kabongo",  "Pédiatrie",         "soon", "Dans 5 min",  4.9, 876,  9,  "FR · Swahili",  "#6d4ae0"),
            new Medecin("Dr Paul Ilunga",    "Cardiologie",       "now",  "Disponible",  4.7, 2103, 18, "FR · EN",       "#0b8a8a"),
            new Medecin("Dr Sarah Mbuyi",    "Gynécologie",       "soon", "Dans 20 min", 4.6, 654,  7,  "FR · Tshiluba", "#0e9f6e")));

        Instant now = Instant.now();
        DossierPatient d1 = new DossierPatient("DX-001", "Didier Muamba", 32, "Rhinopharyngite", "Suivi actif", "green", now.minus(Duration.ofMinutes(5)));
        d1.setUtilisateur(patient);
        dossiers.saveAll(List.of(d1,
            new DossierPatient("DX-002", "Françoise Kalala", 58, "Hypertension",   "Rappel médicament",     "blue",   now.minus(Duration.ofHours(1))),
            new DossierPatient("DX-003", "Marcel Tshala",    45, "Diabète type 2", "RDV demain",            "violet", now.minus(Duration.ofDays(1))),
            new DossierPatient("DX-004", "Patrick Banza",    27, "Gastrite",       "Ordonnance en attente", "amber",  now.minus(Duration.ofDays(1))),
            new DossierPatient("DX-005", "Karine Lunda",     34, "Anémie",         "Suivi actif",           "green",  now.minus(Duration.ofDays(2)))));

        // Cas du forum (mêmes exemples que la maquette)
        ordo(null, "Patient DX-001", "Médecine générale", "Rhinopharyngite légère", "Légère", List.of("Paracétamol 500 mg", "Vitamine C 500 mg"), StatutOrdonnance.EN_ATTENTE, null, now.minus(Duration.ofMinutes(5)));
        ordo(null, "Patient DX-002", "Médecine générale", "Trouble digestif bénin", "Non", List.of("Smecta", "Réhydratation orale"), StatutOrdonnance.VALIDEE, medecin, now.minus(Duration.ofMinutes(20)));
        ordo(null, "Patient DX-003", "Médecine générale", "Syndrome grippal", "Élevée", List.of("Paracétamol 1 g", "Ibuprofène 400 mg"), StatutOrdonnance.MODIFIEE, medecin, now.minus(Duration.ofHours(1)));
        ordo(null, "Patient DX-004", "Médecine générale", "Gastrite chronique", "Non", List.of("Oméprazole 20 mg"), StatutOrdonnance.VALIDEE, medecin, now.minus(Duration.ofHours(2)));
        ordo(null, "Patient DX-005", "Cardiologie", "Hypertension légère", "Non", List.of("Amlodipine 5 mg"), StatutOrdonnance.EN_ATTENTE, null, now.minus(Duration.ofHours(3)));

        // Historique de la semaine (alimente le graphique du tableau de bord)
        String[][] historique = {
            {"Médecine générale", "Paludisme simple", "Élevée", "Artéméther-luméfantrine"},
            {"Pédiatrie", "Diarrhée aiguë", "Légère", "Réhydratation orale"},
            {"Dermatologie", "Eczéma localisé", "Non", "Crème hydratante"},
            {"ORL", "Angine", "Légère", "Amoxicilline 500 mg"},
            {"Médecine générale", "Céphalées", "Non", "Paracétamol 500 mg"},
            {"Cardiologie", "Contrôle tension", "Non", "Amlodipine 5 mg"},
        };
        int[] parJour = {2, 4, 3, 5, 4, 2};
        int n = 0;
        for (int jour = 1; jour <= parJour.length; jour++) {
            for (int k = 0; k < parJour[jour - 1]; k++, n++) {
                String[] h = historique[n % historique.length];
                ordo(null, String.format("Patient DX-%03d", 10 + n), h[0], h[1], h[2], List.of(h[3]),
                     StatutOrdonnance.VALIDEE, medecin, now.minus(Duration.ofDays(jour)).minus(Duration.ofHours(k * 2L)));
            }
        }
        utilisateurs.flush();
        assurerPharmaciesDemo();
        assurerGestionOfficineDemo();
        assurerSpecialiteEtrangereDemo();
        ordonnanceService.attribuerCodesManquants();
        LOG.info("Base initialisée avec les données de démonstration.");
    }

    /**
     * Comptes créés avant la vérification des médecins : patients et admins deviennent actifs,
     * le médecin de démonstration aussi ; les autres médecins passent en attente de vérification.
     */
    private void migrerStatuts() {
        int enAttente = 0;
        for (Utilisateur u : utilisateurs.findAll()) {
            if (u.getStatutBrut() != null) continue;
            if (u.getRole() != Role.MEDECIN) {
                u.setStatut(StatutCompte.ACTIF);
            } else if (AuthService.COMPTES_DEMO.get(Role.MEDECIN).equalsIgnoreCase(u.getEmail())) {
                u.setStatut(StatutCompte.ACTIF);
                if (u.getNumeroOrdre() == null && utilisateurs.findByNumeroOrdreIgnoreCase(NUMERO_ORDRE_DEMO).isEmpty())
                    u.setNumeroOrdre(NUMERO_ORDRE_DEMO);
            } else {
                u.soumettre();
                decisions.save(new DecisionCompte(u, "soumission", null, "Compte créé avant la vérification des numéros d'Ordre."));
                notifications.notifier(u, NotificationService.COMPTE, "Vérification de votre compte requise",
                        "Renseignez votre numéro d'inscription à l'Ordre dans votre profil : l'administration doit le vérifier avant que vous puissiez recevoir des patients.",
                        "profil.html", u.getId());
                enAttente++;
            }
        }
        if (enAttente > 0) {
            notifications.notifierVerificateurs(NotificationService.VERIFICATION, "Comptes médecins à vérifier",
                    enAttente + " compte(s) médecin existant(s) doivent être vérifiés avant de pouvoir exercer.",
                    "comptes.html", null);
            LOG.info("{} compte(s) médecin placé(s) en attente de vérification.", enAttente);
        }
    }

    /** Nom affiché du compte administrateur (aucun nom de personne). */
    private static final String NOM_ADMIN = "Administration Docteur X";

    /** Les bases créées avant la v4.4.2 portaient un nom de personne pour l'administrateur. */
    private void renommerAdministrateur() {
        utilisateurs.findByEmailIgnoreCase("admin@docteurx.cd")
                .filter(a -> a.getNom().equalsIgnoreCase("Corneil Bilolo"))
                .ifPresent(a -> { a.setNom(NOM_ADMIN); LOG.info("Compte administrateur renommé : {}", NOM_ADMIN); });
    }

    /** Patient de démonstration : date de naissance et sexe (exigés pour la prescription depuis la v4.4.2). */
    private void assurerIdentitePatientDemo() {
        utilisateurs.findByEmailIgnoreCase("patient@docteurx.cd").filter(p -> !p.identiteComplete())
                .ifPresent(p -> p.setIdentite(java.time.LocalDate.of(1994, 3, 12), "M"));
    }

    /** Agent de l'autorité de contrôle de démonstration (vérifie les numéros d'Ordre, valide les comptes pros). */
    private void assurerControleurDemo() {
        String email = AuthService.COMPTES_DEMO.get(Role.CONTROLEUR);
        if (utilisateurs.existsByEmailIgnoreCase(email)) return;
        Utilisateur c = new Utilisateur("Insp. Jean-Paul Lukusa", email, Role.CONTROLEUR, auth.hacher(MOT_DE_PASSE_DEMO));
        c.setStatut(StatutCompte.ACTIF);
        c.setTelephone("+243810000007");
        utilisateurs.save(c);
        LOG.info("Compte contrôleur de démonstration créé : {}", email);
    }

    /** Opérateur de régulation de démonstration (ajouté aussi aux bases créées avant la v4.3.4). */
    private void assurerOperateurDemo() {
        String email = AuthService.COMPTES_DEMO.get(Role.URGENTISTE);
        if (utilisateurs.existsByEmailIgnoreCase(email)) return;
        Utilisateur op = new Utilisateur("Grâce Kabila", email, Role.URGENTISTE, auth.hacher(MOT_DE_PASSE_DEMO));
        op.setStatut(StatutCompte.ACTIF);
        op.setTelephone("+243810000004");
        op.setEnGarde(false);
        utilisateurs.save(op);
        LOG.info("Compte opérateur d'urgence de démonstration créé : {}", email);
    }

    /**
     * Deux officines de démonstration (ajoutées aussi aux bases créées avant la v4.4) :
     * PharmaCongo Gombe (compte du bouton « Pharmacien », pharmacie.gombe@docteurx.cd), la moins chère, donc
     * celle que le patient choisit par défaut, et la Pharmacie Centrale de Lemba (pharmacien@docteurx.cd).
     */
    private void assurerPharmaciesDemo() {
        String email = AuthService.COMPTES_DEMO.get(Role.PHARMACIEN);
        if (utilisateurs.existsByEmailIgnoreCase(email)) return;
        String mdp = auth.hacher(MOT_DE_PASSE_DEMO);
        Officine lemba = officine(new Utilisateur("Pharm. Esther Mbuyi", "pharmacien@docteurx.cd", Role.PHARMACIEN, mdp), "DEMO-PH-0001",
                "+243810000005", "Pharmacie Centrale de Lemba", "Avenue de l'Université n° 12, rond-point Ngaba", "Lemba", 2000);
        Officine gombe = officine(new Utilisateur("Pharm. Patrick Ilunga", email, Role.PHARMACIEN, mdp),
                "DEMO-PH-0002", "+243810000006", "PharmaCongo Gombe", "Boulevard du 30 Juin n° 45", "Gombe", 3000);
        for (Medicament m : medicaments.findAllByOrderByIdAsc()) {
            boolean rupture = m.getNom().startsWith("Ibuprofène") || m.getNom().startsWith("Amlodipine");
            Offre a = new Offre(lemba, m, m.getPrix(), rupture ? 0 : 40);
            if (rupture) a.maj(m.getPrix(), 0, m.getDelai() == null ? "2 à 3 jours" : m.getDelai());
            offres.save(a);
            if (!m.getNom().startsWith("Metformine"))
                offres.save(new Offre(gombe, m, (int) Math.round(m.getPrix() * 0.92 / 50.0) * 50, 15));
        }
        LOG.info("Officines de démonstration créées : {} et {}", lemba.getNom(), gombe.getNom());
    }

    private Officine officine(Utilisateur ph, String numero, String tel, String nom, String adresse, String commune, int frais) {
        ph.setStatut(StatutCompte.ACTIF);
        ph.setNumeroOrdre(numero);
        ph.setTelephone(tel);
        ph = utilisateurs.save(ph);
        Officine o = new Officine(ph, nom, adresse, commune, tel);
        o.maj(nom, adresse, commune, tel, "Lun–sam 8h–21h, dim 9h–13h", "AUT-DEMO", true, true, frais);
        return officines.save(o);
    }

    /**
     * PharmaCongo Gombe (pharmacien de démonstration) : une catégorie et un produit qui lui sont propres,
     * pour montrer la gestion de l'officine (ajouté aussi aux bases créées avant la v4.4.1).
     */
    private void assurerGestionOfficineDemo() {
        Utilisateur ph = utilisateurs.findByEmailIgnoreCase(AuthService.COMPTES_DEMO.get(Role.PHARMACIEN)).orElse(null);
        if (ph == null) return;
        Officine o = officines.findByPharmacienId(ph.getId()).orElse(null);
        if (o == null || !categoriesProduits.findByOfficineIdOrderByNomAsc(o.getId()).isEmpty()) return;
        categoriesProduits.save(new cd.docteurx.domain.CategorieProduit(o, "Hygiène et soins", "Gels, savons, soins du quotidien"));
        Medicament gel = medicaments.save(Medicament.propre(o, "Gel hydroalcoolique 100 ml", "Hygiène et soins", "Flacon de 100 ml",
                false, "Produit de la maison PharmaCongo", 2500));
        Offre x = offres.save(new Offre(o, gel, 2500, 30));
        mouvementsStock.save(new cd.docteurx.domain.MouvementStock(o, gel, cd.docteurx.domain.MouvementStock.REFERENCEMENT,
                30, 30, "Création du produit", ph, null));
        LOG.info("Produit de démonstration ajouté à {} : {} (stock {})", o.getNom(), gel.getNom(), x.getStock());
    }

    /**
     * Spécialité étrangère de démonstration : non disponible au pays, PharmaCongo Gombe la fait venir
     * sur commande (livraison sous 14 jours).
     */
    private void assurerSpecialiteEtrangereDemo() {
        String nom = "Apixaban 5 mg (Eliquis)";
        if (!medicaments.homonymes(nom, -1L).isEmpty()) return;
        Utilisateur ph = utilisateurs.findByEmailIgnoreCase(AuthService.COMPTES_DEMO.get(Role.PHARMACIEN)).orElse(null);
        Officine o = ph == null ? null : officines.findByPharmacienId(ph.getId()).orElse(null);
        if (o == null) return;
        Medicament m = medicaments.save(new Medicament(nom, "Anticoagulant", 145000, o.getNom(), false, true,
                "Boîte de 60 comprimés · importé", null));
        Offre x = offres.save(new Offre(o, m, 145000, 0));
        x.importation(14);
        LOG.info("Spécialité étrangère de démonstration : {} (importation sous 14 jours chez {})", nom, o.getNom());
    }

    /** ADMIN_PASSWORD (si défini) remplace le mot de passe du compte admin de démonstration. */
    private void definirMotDePasseAdmin() {
        if (motDePasseAdmin == null || motDePasseAdmin.isBlank()) return;
        if (motDePasseAdmin.length() < 12) {
            LOG.warn("ADMIN_PASSWORD ignoré : 12 caractères minimum.");
            return;
        }
        utilisateurs.findByEmailIgnoreCase(AuthService.COMPTES_DEMO.get(Role.ADMIN))
                .ifPresent(a -> a.setMotDePasse(auth.hacher(motDePasseAdmin)));
    }

    private void lierProfilsMedecinsExistants() {
        List<Medecin> profils = medecins.findAllByOrderByIdAsc();
        for (Utilisateur utilisateur : utilisateurs.findAllByRole(Role.MEDECIN)) {
            if (profils.stream().anyMatch(m -> m.getUtilisateur() != null
                    && m.getUtilisateur().getId().equals(utilisateur.getId()))) continue;
            Medecin profil = profils.stream()
                    .filter(m -> m.getUtilisateur() == null && m.getNom().equalsIgnoreCase(utilisateur.getNom()))
                    .findFirst()
                    .orElseGet(() -> new Medecin(utilisateur.getNom(), "Médecine générale", "now", "Disponible",
                            5.0, 0, 0, "FR", "#155eef"));
            profil.setUtilisateur(utilisateur);
            profils.add(medecins.save(profil));
        }
    }

    private void ordo(Utilisateur patient, String nom, String spec, String motif, String fievre, List<String> meds,
                      StatutOrdonnance statut, Utilisateur medecin, Instant quand) {
        Ordonnance o = new Ordonnance(patient, nom, spec, motif);
        o.setFievre(fievre);
        o.setMedicaments(meds);
        o.setOrientation("ordonnance");
        o.setCreeLe(quand);
        if (statut != StatutOrdonnance.EN_ATTENTE) o.traiter(statut, medecin);
        ordonnances.save(o);
    }
}
