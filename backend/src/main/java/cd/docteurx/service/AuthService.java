package cd.docteurx.service;

import cd.docteurx.domain.DecisionCompte;
import cd.docteurx.domain.DossierPatient;
import cd.docteurx.domain.Medecin;
import cd.docteurx.domain.Role;
import cd.docteurx.domain.Session;
import cd.docteurx.domain.Specialites;
import cd.docteurx.domain.StatutCompte;
import cd.docteurx.domain.Utilisateur;
import cd.docteurx.repository.DecisionCompteRepository;
import cd.docteurx.repository.DossierPatientRepository;
import cd.docteurx.repository.MedecinRepository;
import cd.docteurx.repository.SessionRepository;
import cd.docteurx.repository.UtilisateurRepository;
import cd.docteurx.web.ApiException;
import cd.docteurx.web.dto.AuthDtos.ConnexionRequete;
import cd.docteurx.web.dto.AuthDtos.InscriptionRequete;
import cd.docteurx.web.dto.AuthDtos.SessionDto;
import cd.docteurx.web.dto.AuthDtos.UtilisateurDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/** Inscription, connexion et sessions par jeton. */
@Service
public class AuthService {

    /** Comptes créés par {@code DonneesDemo}, utilisés par les boutons de démonstration. */
    public static final Map<Role, String> COMPTES_DEMO = Map.of(
            Role.PATIENT, "patient@docteurx.cd",
            Role.MEDECIN, "medecin@docteurx.cd",
            Role.ADMIN, "admin@docteurx.cd",
            Role.URGENTISTE, "urgentiste@docteurx.cd",
            Role.PHARMACIEN, "pharmacie.gombe@docteurx.cd",
            Role.CONTROLEUR, "controleur@docteurx.cd");

    /** Version des conditions d'utilisation et de la politique de confidentialité en vigueur. */
    public static final String VERSION_CGU = "2026-11";
    /** Version du texte de consentement au traitement des données de santé. */
    public static final String VERSION_CONSENTEMENT = "2026-11";

    private static final Pattern EMAIL = Pattern.compile("^\\S+@\\S+\\.\\S+$");
    private static final Pattern NUMERO_ORDRE = Pattern.compile("^[A-Z0-9][A-Z0-9 /-]{1,38}[A-Z0-9]$");

    private final UtilisateurRepository utilisateurs;
    private final SessionRepository sessions;
    private final DossierPatientRepository dossiers;
    private final MedecinRepository medecins;
    private final NotificationService notifications;
    private final DecisionCompteRepository decisions;
    private final cd.docteurx.repository.OfficineRepository officines;
    private final LimiteurConnexion limiteur;
    private final AuditService audit;
    private final boolean connexionDemo;
    private final BCryptPasswordEncoder encodeur = new BCryptPasswordEncoder();
    private final SecureRandom aleatoire = new SecureRandom();
    private final Duration dureeSession;

    public AuthService(UtilisateurRepository utilisateurs, SessionRepository sessions,
                       DossierPatientRepository dossiers, MedecinRepository medecins,
                       NotificationService notifications, DecisionCompteRepository decisions,
                       LimiteurConnexion limiteur, AuditService audit,
                       cd.docteurx.repository.OfficineRepository officines,
                       @Value("${docteurx.session.duree-heures:12}") long dureeHeures,
                       @Value("${docteurx.demo.connexion:true}") boolean connexionDemo) {
        this.utilisateurs = utilisateurs;
        this.sessions = sessions;
        this.dossiers = dossiers;
        this.medecins = medecins;
        this.notifications = notifications;
        this.decisions = decisions;
        this.limiteur = limiteur;
        this.audit = audit;
        this.officines = officines;
        this.connexionDemo = connexionDemo;
        this.dureeSession = Duration.ofHours(dureeHeures);
    }

    public String hacher(String motDePasse) { return encodeur.encode(motDePasse); }

    public boolean connexionDemoActive() { return connexionDemo; }

    public Duration dureeSession() { return dureeSession; }

    @Transactional
    public SessionDto inscrire(InscriptionRequete r) {
        String nom = r.nom() == null ? "" : r.nom().trim().replaceAll("\\s+", " ");
        String email = normaliser(r.email());
        String mdp = r.motDePasse() == null ? "" : r.motDePasse();
        if (nom.length() < 2 || nom.length() > 120) throw ApiException.requeteInvalide("Indiquez votre nom complet.");
        if (!EMAIL.matcher(email).matches() || email.length() > 160)
            throw ApiException.requeteInvalide("Saisissez une adresse e-mail valide.");
        if (mdp.length() < 8) throw ApiException.requeteInvalide("Le mot de passe doit contenir au moins 8 caractères.");
        Role role = r.role() == null ? Role.PATIENT : Role.depuisCode(r.role());
        // Administrateurs, opérateurs de régulation et contrôleurs sont créés par l'administration, pas depuis l'inscription.
        if (role == Role.ADMIN || role == Role.URGENTISTE || role == Role.CONTROLEUR) throw ApiException.interdit();
        if (!Boolean.TRUE.equals(r.cgu()))
            throw ApiException.requeteInvalide("Acceptez les conditions d'utilisation et la politique de confidentialité pour créer un compte.");
        if (utilisateurs.existsByEmailIgnoreCase(email))
            throw ApiException.conflit("Un compte existe déjà avec cette adresse. Connectez-vous.");

        if (role == Role.MEDECIN) return inscrireMedecin(r, nom, email, mdp);
        if (role == Role.PHARMACIEN) return inscrirePharmacien(r, nom, email, mdp);

        Utilisateur u = new Utilisateur(nom, email, role, hacher(mdp));
        u.setStatut(StatutCompte.ACTIF);
        u.setTelephone(telephoneOptionnel(r.telephone()));
        u.setIdentite(dateNaissance(r.dateNaissance(), true), sexe(r.sexe(), true));
        u.accepterCgu(VERSION_CGU);
        u = utilisateurs.save(u);
        creerDossier(u);
        notifications.notifier(u, NotificationService.COMPTE, "Bienvenue sur Docteur X",
                "Votre compte est prêt. Lancez une consultation ou écrivez à un médecin disponible.",
                "home.html", null);
        return ouvrirSession(u);
    }

    /**
     * Un médecin s'inscrit avec son numéro d'Ordre : le compte reste « en attente »
     * jusqu'à la vérification par un administrateur.
     */
    private SessionDto inscrireMedecin(InscriptionRequete r, String nom, String email, String mdp) {
        String numero = normaliserNumeroOrdre(r.numeroOrdre());
        verifierNumeroOrdreLibre(numero, null);
        String specialite = r.specialite() == null ? "" : r.specialite().trim();
        if (!Specialites.valide(specialite)) throw ApiException.requeteInvalide("Choisissez votre spécialité dans la liste.");
        String telephone = telephoneObligatoire(r.telephone());

        Utilisateur u = new Utilisateur(nom, email, Role.MEDECIN, hacher(mdp));
        u.setNumeroOrdre(numero);
        u.setTelephone(telephone);
        u.accepterCgu(VERSION_CGU);
        u.soumettre();
        u = utilisateurs.save(u);
        Medecin fiche = new Medecin(nom, specialite, "off", "Indisponible", 0, 0, 0, "Français", "#155eef");
        fiche.setUtilisateur(u);
        medecins.save(fiche);
        decisions.save(new DecisionCompte(u, "soumission", null, null));

        notifications.notifier(u, NotificationService.COMPTE, "Demande de compte reçue",
                "Nous vérifions votre numéro d'Ordre " + numero + ". Vous serez notifié dès la décision de l'administration.",
                "profil.html", u.getId());
        notifications.notifierVerificateurs(NotificationService.VERIFICATION, "Compte médecin à vérifier",
                nom + " (" + specialite + ", N° d'Ordre " + numero + ") attend la vérification de son inscription.",
                "comptes.html?id=" + u.getId(), u.getId());
        return ouvrirSession(u);
    }

    /**
     * Un pharmacien s'inscrit avec son numéro d'inscription à l'Ordre des pharmaciens et son officine :
     * le compte reste « en attente » ; l'officine n'est visible des patients qu'après approbation.
     */
    private SessionDto inscrirePharmacien(InscriptionRequete r, String nom, String email, String mdp) {
        String numero = normaliserNumeroOrdre(r.numeroOrdre());
        verifierNumeroOrdreLibre(numero, null);
        String telephone = telephoneObligatoire(r.telephone());
        String officine = texteObligatoire(r.officineNom(), 120, "Indiquez le nom de votre officine.");
        String adresse = texteObligatoire(r.officineAdresse(), 250, "Indiquez l'adresse de votre officine.");
        String commune = texteObligatoire(r.commune(), 80, "Indiquez la commune de votre officine.");

        Utilisateur u = new Utilisateur(nom, email, Role.PHARMACIEN, hacher(mdp));
        u.setNumeroOrdre(numero);
        u.setTelephone(telephone);
        u.accepterCgu(VERSION_CGU);
        u.soumettre();
        u = utilisateurs.save(u);
        officines.save(new cd.docteurx.domain.Officine(u, officine, adresse, commune, telephone));
        decisions.save(new DecisionCompte(u, "soumission", null, null));
        notifications.notifier(u, NotificationService.COMPTE, "Demande de compte reçue",
                "Nous vérifions votre numéro d'Ordre " + numero + ". En attendant, renseignez votre stock et vos prix : votre officine sera visible des patients dès l'approbation.",
                "stock.html", u.getId());
        notifications.notifierVerificateurs(NotificationService.VERIFICATION, "Compte pharmacien à vérifier",
                nom + " (" + officine + ", " + commune + ", N° d'Ordre " + numero + ") attend la vérification de son inscription.",
                "comptes.html?id=" + u.getId(), u.getId());
        return ouvrirSession(u);
    }

    private static String texteObligatoire(String v, int max, String message) {
        String t = v == null ? "" : v.trim().replaceAll("\\s+", " ");
        if (t.length() < 2) throw ApiException.requeteInvalide(message);
        if (t.length() > max) throw ApiException.requeteInvalide("Texte trop long (" + max + " caractères au plus).");
        return t;
    }

    /** Format accepté : lettres, chiffres, espaces, / et -, 3 à 40 caractères ; stocké en majuscules. */
    public static String normaliserNumeroOrdre(String brut) {
        String n = brut == null ? "" : brut.trim().replaceAll("\\s+", " ").toUpperCase(java.util.Locale.ROOT);
        if (!NUMERO_ORDRE.matcher(n).matches())
            throw ApiException.requeteInvalide("Saisissez votre numéro d'inscription à l'Ordre (3 à 40 caractères : lettres, chiffres, / ou -).");
        return n;
    }

    /** Un numéro d'Ordre ne peut appartenir qu'à un seul compte. */
    public void verifierNumeroOrdreLibre(String numero, Long sauf) {
        utilisateurs.findByNumeroOrdreIgnoreCase(numero)
                .filter(autre -> !autre.getId().equals(sauf))
                .ifPresent(autre -> { throw ApiException.conflit(
                        "Ce numéro d'Ordre est déjà utilisé par un autre compte. Contactez l'administration si c'est une erreur."); });
    }

    /** Date de naissance AAAA-MM-JJ, dans le passé, après 1900. */
    public static java.time.LocalDate dateNaissance(String brut, boolean obligatoire) {
        if (brut == null || brut.isBlank()) {
            if (obligatoire) throw ApiException.requeteInvalide("Indiquez votre date de naissance : le médecin en a besoin pour prescrire.");
            return null;
        }
        java.time.LocalDate d;
        try { d = java.time.LocalDate.parse(brut.trim()); }
        catch (java.time.format.DateTimeParseException e) { throw ApiException.requeteInvalide("Date de naissance invalide."); }
        if (d.isAfter(java.time.LocalDate.now()) || d.isBefore(java.time.LocalDate.of(1900, 1, 1)))
            throw ApiException.requeteInvalide("Date de naissance invalide.");
        return d;
    }

    /** F ou M. */
    public static String sexe(String brut, boolean obligatoire) {
        if (brut == null || brut.isBlank()) {
            if (obligatoire) throw ApiException.requeteInvalide("Indiquez votre sexe : le médecin en a besoin pour prescrire.");
            return null;
        }
        String s = brut.trim().toUpperCase(java.util.Locale.ROOT);
        if (s.startsWith("F")) return "F";
        if (s.startsWith("M") || s.startsWith("H")) return "M";
        throw ApiException.requeteInvalide("Sexe invalide (F ou M).");
    }

    public static String telephoneObligatoire(String brut) {
        String t = telephoneOptionnel(brut);
        if (t == null) throw ApiException.requeteInvalide("Indiquez un numéro de téléphone joignable.");
        return t;
    }

    public static String telephoneOptionnel(String brut) {
        if (brut == null || brut.isBlank()) return null;
        String t = brut.replaceAll("[\\s.()-]", "");
        if (!t.matches("\\+?[0-9]{9,15}"))
            throw ApiException.requeteInvalide("Numéro de téléphone invalide (9 à 15 chiffres, ex. +243 81 234 5678).");
        return t;
    }

    @Transactional
    public SessionDto connecter(ConnexionRequete r, String ip) {
        String email = normaliser(r.email());
        if (!EMAIL.matcher(email).matches()) throw ApiException.requeteInvalide("Saisissez une adresse e-mail valide.");
        if (r.motDePasse() == null || r.motDePasse().isEmpty())
            throw ApiException.requeteInvalide("Saisissez votre mot de passe.");
        long attente = limiteur.attente(email, ip);
        if (attente > 0) {
            audit.noterHorsTransaction(null, AuditService.CONNEXION_BLOQUEE, "compte", null, email);
            throw new ApiException(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS,
                    "Trop de tentatives de connexion. Réessayez dans " + attente + " minute" + (attente > 1 ? "s" : "") + ".");
        }
        Optional<Utilisateur> trouve = utilisateurs.findByEmailIgnoreCase(email);
        if (trouve.isEmpty() || !encodeur.matches(r.motDePasse(), trouve.get().getMotDePasse())) {
            limiteur.echec(email, ip);
            audit.noterHorsTransaction(trouve.orElse(null), AuditService.CONNEXION_ECHEC, "compte",
                    trouve.map(Utilisateur::getId).orElse(null), email);
            // Même message dans les deux cas : on ne révèle pas quelles adresses ont un compte.
            throw new ApiException(org.springframework.http.HttpStatus.UNAUTHORIZED, "Adresse e-mail ou mot de passe incorrect.");
        }
        Utilisateur u = trouve.get();
        limiteur.succes(email);
        // Un médecin ou un pharmacien suspendu garde l'accès à son profil ; les autres comptes suspendus ne se connectent plus.
        if (u.getRole() != Role.MEDECIN && u.getRole() != Role.PHARMACIEN && u.getStatut() == StatutCompte.SUSPENDU) {
            audit.noterHorsTransaction(u, AuditService.CONNEXION_ECHEC, "compte", u.getId(), "Compte suspendu");
            throw new ApiException(org.springframework.http.HttpStatus.FORBIDDEN, "Votre compte est suspendu"
                    + (u.getMotifDecision() == null ? "." : " : " + u.getMotifDecision()) + " Contactez l'administration.");
        }
        u.connecte();
        audit.noter(u, AuditService.CONNEXION, "compte", u.getId(), null);
        return ouvrirSession(u);
    }

    /** Change le mot de passe et ferme les sessions ouvertes sur les autres appareils. */
    @Transactional
    public UtilisateurDto changerMotDePasse(Utilisateur moi, String jetonCourant, String actuel, String nouveau) {
        Utilisateur u = utilisateurs.findById(moi.getId()).orElseThrow(ApiException::nonAuthentifie);
        if (actuel == null || !encodeur.matches(actuel, u.getMotDePasse()))
            throw ApiException.requeteInvalide("Le mot de passe actuel est incorrect.");
        verifierNouveauMotDePasse(nouveau);
        if (encodeur.matches(nouveau, u.getMotDePasse()))
            throw ApiException.requeteInvalide("Choisissez un mot de passe différent de l'actuel.");
        u.setMotDePasse(hacher(nouveau));
        u.setDoitChangerMotDePasse(false);
        if (jetonCourant != null) sessions.revoquerAutres(u.getId(), jetonCourant);
        else sessions.revoquerToutes(u.getId());
        audit.noter(u, AuditService.MOT_DE_PASSE, "compte", u.getId(), "Mot de passe changé par l'utilisateur");
        notifications.notifier(u, NotificationService.COMPTE, "Mot de passe modifié",
                "Votre mot de passe vient d'être changé. Si ce n'est pas vous, contactez l'administration.", null, u.getId());
        return UtilisateurDto.de(u);
    }

    public static void verifierNouveauMotDePasse(String mdp) {
        if (mdp == null || mdp.length() < 8)
            throw ApiException.requeteInvalide("Le mot de passe doit contenir au moins 8 caractères.");
        if (mdp.length() > 128) throw ApiException.requeteInvalide("Le mot de passe fait au plus 128 caractères.");
    }

    /** Mot de passe temporaire lisible (sans 0/O, 1/l) de 12 caractères. */
    public String motDePasseTemporaire() {
        String alphabet = "ABCDEFGHJKMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz23456789";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 12; i++) sb.append(alphabet.charAt(aleatoire.nextInt(alphabet.length())));
        return sb.toString();
    }

    /** Ferme toutes les sessions d'un compte. */
    @Transactional
    public void revoquerSessions(Utilisateur u) { sessions.revoquerToutes(u.getId()); }

    /** Session existante (ancien jeton du navigateur) reprise pour poser le cookie. */
    @Transactional(readOnly = true)
    public Optional<Session> session(String jeton) {
        return jeton == null ? Optional.empty() : sessions.findById(jeton).filter(s -> !s.estExpiree());
    }

    @Transactional
    public SessionDto connecterDemo(String codeRole) {
        if (!connexionDemo) throw ApiException.introuvable("Connexion de démonstration");
        Role role = Role.depuisCode(codeRole);
        String email = COMPTES_DEMO.get(role);
        Utilisateur u = (email == null ? Optional.<Utilisateur>empty() : utilisateurs.findByEmailIgnoreCase(email))
                .orElseThrow(() -> ApiException.introuvable("Compte de démonstration"));
        u.connecte();
        audit.noter(u, AuditService.CONNEXION, "compte", u.getId(), "Compte de démonstration");
        return ouvrirSession(u);
    }

    @Transactional
    public void deconnecter(String jeton) {
        if (jeton != null) sessions.deleteById(jeton);
    }

    @Transactional(readOnly = true)
    public Optional<Utilisateur> utilisateurDuJeton(String jeton) {
        return sessions.findById(jeton).filter(s -> !s.estExpiree()).map(Session::getUtilisateur);
    }

    /** Crée le dossier de suivi d'un nouveau patient (code DX-xxx). */
    void creerDossier(Utilisateur u) {
        String code = String.format("DX-%03d", dossiers.count() + 1);
        while (dossiers.findByCode(code).isPresent()) code = code + "B";
        DossierPatient d = new DossierPatient(code, u.getNom(), null, "—", "Nouveau patient", "blue", Instant.now());
        d.setUtilisateur(u);
        dossiers.save(d);
    }

    private SessionDto ouvrirSession(Utilisateur u) {
        sessions.supprimerExpirees(Instant.now());
        byte[] octets = new byte[24];
        aleatoire.nextBytes(octets);
        Session s = sessions.save(new Session(HexFormat.of().formatHex(octets), u, Instant.now().plus(dureeSession)));
        return new SessionDto(s.getJeton(), s.getExpireLe(), UtilisateurDto.de(u));
    }

    private static String normaliser(String email) { return email == null ? "" : email.trim().toLowerCase(); }
}
