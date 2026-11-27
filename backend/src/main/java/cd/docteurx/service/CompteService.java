package cd.docteurx.service;

import cd.docteurx.domain.DecisionCompte;
import cd.docteurx.domain.Medecin;
import cd.docteurx.domain.Role;
import cd.docteurx.domain.Specialites;
import cd.docteurx.domain.StatutCompte;
import cd.docteurx.domain.Utilisateur;
import cd.docteurx.repository.DecisionCompteRepository;
import cd.docteurx.repository.MedecinRepository;
import cd.docteurx.repository.UtilisateurRepository;
import cd.docteurx.web.ApiException;
import cd.docteurx.web.dto.CompteDtos.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Comptes professionnels : vérification du numéro d'Ordre par l'administration
 * (approbation, refus, suspension, réactivation) et profil tenu par le médecin.
 */
@Service
public class CompteService {

    private static final Map<String, String> LIBELLES_DISPO = Map.of(
            "now", "Disponible", "soon", "Bientôt disponible", "off", "Indisponible");

    private final UtilisateurRepository utilisateurs;
    private final MedecinRepository medecins;
    private final DecisionCompteRepository decisions;
    private final NotificationService notifications;
    private final AuthService auth;
    private final AuditService audit;
    private final cd.docteurx.repository.OfficineRepository officines;

    public CompteService(UtilisateurRepository utilisateurs, MedecinRepository medecins,
                         DecisionCompteRepository decisions, NotificationService notifications, AuthService auth,
                         AuditService audit, cd.docteurx.repository.OfficineRepository officines) {
        this.audit = audit;
        this.officines = officines;
        this.utilisateurs = utilisateurs;
        this.medecins = medecins;
        this.decisions = decisions;
        this.notifications = notifications;
        this.auth = auth;
    }

    /* ───────────── Administration ───────────── */

    /** statut : en_attente (par défaut), actif, refuse, suspendu ou tous. Les demandes en attente d'abord. */
    @Transactional(readOnly = true)
    public List<CompteProDto> lister(String statut, String recherche) {
        StatutCompte filtre = statut == null || statut.isBlank() || statut.equals("tous")
                ? null : StatutCompte.depuisCode(statut);
        String q = recherche == null ? "" : recherche.trim().toLowerCase();
        Map<Long, Medecin> fiches = medecins.findAllByOrderByIdAsc().stream()
                .filter(m -> m.getUtilisateur() != null)
                .collect(Collectors.toMap(m -> m.getUtilisateur().getId(), m -> m, (a, b) -> a));
        java.util.List<Utilisateur> pros = new java.util.ArrayList<>(utilisateurs.findAllByRoleOrderByIdDesc(Role.MEDECIN));
        pros.addAll(utilisateurs.findAllByRoleOrderByIdDesc(Role.PHARMACIEN));
        pros.sort(Comparator.comparing(Utilisateur::getId).reversed());
        return pros.stream()
                .filter(u -> filtre == null || u.getStatut() == filtre)
                .filter(u -> q.isEmpty() || (u.getNom() + " " + u.getEmail() + " " + u.getNumeroOrdre())
                        .toLowerCase().contains(q))
                .sorted(Comparator.comparing((Utilisateur u) -> u.getStatut() != StatutCompte.EN_ATTENTE))
                .map(u -> CompteProDto.de(u, fiches.get(u.getId()), officines.findByPharmacienId(u.getId()).orElse(null)))
                .toList();
    }

    @Transactional(readOnly = true)
    public DetailCompteDto detail(Long id) {
        Utilisateur u = medecin(id);
        return new DetailCompteDto(dto(u),
                decisions.findByUtilisateurIdOrderByCreeLeDescIdDesc(id).stream().map(DecisionDto::de).toList());
    }

    @Transactional
    public CompteProDto approuver(Utilisateur admin, Long id) {
        Utilisateur u = medecin(id);
        if (u.getStatut() == StatutCompte.ACTIF) throw ApiException.conflit("Ce compte est déjà actif.");
        if (u.getNumeroOrdre() == null)
            throw ApiException.conflit("Ce compte n'a pas de numéro d'Ordre : demandez au médecin de le renseigner.");
        u.decider(StatutCompte.ACTIF, null);
        decisions.save(new DecisionCompte(u, "approbation", admin, null));
        audit.noter(admin, AuditService.COMPTE_DECISION, "compte", u.getId(), "approbation · " + u.getNom());
        if (u.getRole() == Role.PHARMACIEN)
            notifications.notifier(u, NotificationService.COMPTE, "Compte pharmacien validé",
                    "Votre numéro d'Ordre a été vérifié : votre officine est visible des patients et peut recevoir des commandes.",
                    "officine.html", u.getId());
        else
            notifications.notifier(u, NotificationService.COMPTE, "Compte médecin validé",
                    "Votre numéro d'Ordre a été vérifié. Complétez votre profil puis indiquez votre disponibilité pour recevoir des patients.",
                    "profil.html", u.getId());
        apresDecision(u);
        return dto(u);
    }

    @Transactional
    public CompteProDto refuser(Utilisateur admin, Long id, DecisionRequete r) {
        Utilisateur u = medecin(id);
        if (u.getStatut() != StatutCompte.EN_ATTENTE)
            throw ApiException.conflit("Seule une demande en attente peut être refusée.");
        String motif = motif(r);
        u.decider(StatutCompte.REFUSE, motif);
        decisions.save(new DecisionCompte(u, "refus", admin, motif));
        audit.noter(admin, AuditService.COMPTE_DECISION, "compte", u.getId(), "refus · " + u.getNom() + " · " + motif);
        notifications.notifier(u, NotificationService.COMPTE, "Demande de compte refusée",
                "Motif : " + motif + " Corrigez votre profil puis renvoyez votre demande.", profilDe(u), u.getId());
        apresDecision(u);
        return dto(u);
    }

    @Transactional
    public CompteProDto suspendre(Utilisateur admin, Long id, DecisionRequete r) {
        Utilisateur u = medecin(id);
        if (u.getStatut() != StatutCompte.ACTIF) throw ApiException.conflit("Seul un compte actif peut être suspendu.");
        String motif = motif(r);
        u.decider(StatutCompte.SUSPENDU, motif);
        medecins.findByUtilisateurId(u.getId()).ifPresent(f -> f.majDisponibilite("off", "Indisponible"));
        officines.findByPharmacienId(u.getId()).ifPresent(cd.docteurx.domain.Officine::fermer);
        decisions.save(new DecisionCompte(u, "suspension", admin, motif));
        audit.noter(admin, AuditService.COMPTE_DECISION, "compte", u.getId(), "suspension · " + u.getNom() + " · " + motif);
        notifications.notifier(u, NotificationService.COMPTE, "Compte suspendu",
                "Motif : " + motif, profilDe(u), u.getId());
        apresDecision(u);
        return dto(u);
    }

    @Transactional
    public CompteProDto reactiver(Utilisateur admin, Long id) {
        Utilisateur u = medecin(id);
        if (u.getStatut() != StatutCompte.SUSPENDU) throw ApiException.conflit("Seul un compte suspendu peut être réactivé.");
        u.decider(StatutCompte.ACTIF, null);
        decisions.save(new DecisionCompte(u, "reactivation", admin, null));
        audit.noter(admin, AuditService.COMPTE_DECISION, "compte", u.getId(), "reactivation · " + u.getNom());
        notifications.notifier(u, NotificationService.COMPTE, "Compte réactivé",
                "Votre compte est de nouveau actif." + (u.getRole() == Role.PHARMACIEN ? " Rouvrez votre officine aux commandes depuis « Stock et officine »." : ""),
                profilDe(u), u.getId());
        apresDecision(u);
        return dto(u);
    }

    private void apresDecision(Utilisateur u) {
        notifications.marquerReferenceLue(u, NotificationService.VERIFICATION, u.getId());
        for (Role r : new Role[] {Role.ADMIN, Role.CONTROLEUR})
            for (Utilisateur v : utilisateurs.findAllByRole(r))
                notifications.marquerReferenceLue(v, NotificationService.VERIFICATION, u.getId());
        notifications.signaler(u, "compte", Map.of("statut", u.getStatut().code()));
    }

    /** Compte professionnel vérifié par l'administration : médecin ou pharmacien. */
    private Utilisateur medecin(Long id) {
        Utilisateur u = utilisateurs.findById(id).orElseThrow(() -> ApiException.introuvable("Compte"));
        if (u.getRole() != Role.MEDECIN && u.getRole() != Role.PHARMACIEN)
            throw ApiException.requeteInvalide("Ce compte n'est pas un compte professionnel.");
        return u;
    }

    private static String profilDe(Utilisateur u) { return u.getRole() == Role.PHARMACIEN ? "stock.html" : "profil.html"; }

    private static String motif(DecisionRequete r) {
        String m = r == null || r.motif() == null ? "" : r.motif().trim();
        if (m.length() < 5) throw ApiException.requeteInvalide("Indiquez le motif (au moins 5 caractères) : il sera envoyé au demandeur.");
        if (m.length() > 500) throw ApiException.requeteInvalide("Le motif ne peut pas dépasser 500 caractères.");
        return m.endsWith(".") ? m : m + ".";
    }

    private CompteProDto dto(Utilisateur u) {
        return CompteProDto.de(u, medecins.findByUtilisateurId(u.getId()).orElse(null),
                officines.findByPharmacienId(u.getId()).orElse(null));
    }

    /* ───────────── Profil du médecin ───────────── */

    @Transactional
    public ProfilMedecinDto profil(Utilisateur u) {
        return ProfilMedecinDto.de(u, fiche(u), Specialites.LISTE);
    }

    @Transactional
    public ProfilMedecinDto majProfil(Utilisateur moi, ProfilRequete r) {
        Utilisateur u = utilisateurs.findById(moi.getId()).orElseThrow(ApiException::nonAuthentifie);
        Medecin m = fiche(u);
        String specialite = r.specialite() == null ? m.getSpecialite() : r.specialite().trim();
        if (!Specialites.valide(specialite)) throw ApiException.requeteInvalide("Choisissez une spécialité dans la liste.");
        int experience = r.experience() == null ? m.getExperience() : r.experience();
        if (experience < 0 || experience > 60) throw ApiException.requeteInvalide("Années d'expérience : entre 0 et 60.");
        List<String> langues = nettoyer(r.langues(), 8, 25, "langue");
        String languesTexte = String.join(", ", langues);
        if (languesTexte.length() > 80) throw ApiException.requeteInvalide("Liste de langues trop longue (80 caractères au plus).");
        String bio = texte(r.bio(), 1500, "La présentation");
        List<String> parcours = nettoyer(r.parcours(), 12, 160, "expérience");
        List<String> formation = nettoyer(r.formation(), 10, 160, "formation");
        String lieu = texte(r.lieuExercice(), 160, "Le lieu d'exercice");
        String telephone = AuthService.telephoneObligatoire(r.telephone() == null ? u.getTelephone() : r.telephone());

        m.majProfil(specialite, experience, languesTexte.isEmpty() ? "Français" : languesTexte, bio,
                String.join("\n", parcours), String.join("\n", formation), lieu);
        u.setTelephone(telephone);

        // Changement de numéro d'Ordre : nouvelle vérification obligatoire.
        if (r.numeroOrdre() != null) {
            String numero = AuthService.normaliserNumeroOrdre(r.numeroOrdre());
            if (!numero.equals(u.getNumeroOrdre())) {
                auth.verifierNumeroOrdreLibre(numero, u.getId());
                u.setNumeroOrdre(numero);
                boolean etaitActif = u.getStatut() == StatutCompte.ACTIF;
                if (u.getStatut() != StatutCompte.SUSPENDU) u.soumettre();
                if (etaitActif) m.majDisponibilite("off", "Indisponible");
                decisions.save(new DecisionCompte(u, "modification_ordre", null, null));
                notifications.notifierVerificateurs(NotificationService.VERIFICATION, "Numéro d'Ordre modifié",
                        u.getNom() + " a changé son numéro d'Ordre pour " + numero + " : nouvelle vérification requise.",
                        "comptes.html?id=" + u.getId(), u.getId());
                notifications.signaler(u, "compte", Map.of("statut", u.getStatut().code()));
            }
        }
        return ProfilMedecinDto.de(u, m, Specialites.LISTE);
    }

    /** Renvoie une demande refusée après correction. */
    @Transactional
    public ProfilMedecinDto resoumettre(Utilisateur moi) {
        Utilisateur u = utilisateurs.findById(moi.getId()).orElseThrow(ApiException::nonAuthentifie);
        if (u.getStatut() != StatutCompte.REFUSE)
            throw ApiException.conflit("Seule une demande refusée peut être renvoyée.");
        if (u.getNumeroOrdre() == null) throw ApiException.requeteInvalide("Renseignez votre numéro d'Ordre avant de renvoyer la demande.");
        u.soumettre();
        decisions.save(new DecisionCompte(u, "soumission", null, null));
        Medecin m = fiche(u);
        notifications.notifierVerificateurs(NotificationService.VERIFICATION, "Compte médecin à vérifier",
                u.getNom() + " (" + m.getSpecialite() + ", N° d'Ordre " + u.getNumeroOrdre() + ") a renvoyé sa demande après correction.",
                "comptes.html?id=" + u.getId(), u.getId());
        notifications.notifier(u, NotificationService.COMPTE, "Demande renvoyée",
                "Votre demande est de nouveau en cours de vérification.", "profil.html", u.getId());
        return ProfilMedecinDto.de(u, m, Specialites.LISTE);
    }

    @Transactional
    public ProfilMedecinDto disponibilite(Utilisateur u, DisponibiliteRequete r) {
        String d = r == null || r.disponibilite() == null ? "" : r.disponibilite();
        if (!LIBELLES_DISPO.containsKey(d)) throw ApiException.requeteInvalide("Disponibilité inconnue.");
        String attente = r.attente() == null || r.attente().isBlank() ? LIBELLES_DISPO.get(d) : r.attente().trim();
        if (attente.length() > 40) throw ApiException.requeteInvalide("Message de disponibilité : 40 caractères au plus.");
        Medecin m = fiche(u);
        m.majDisponibilite(d, attente);
        return ProfilMedecinDto.de(u, m, Specialites.LISTE);
    }

    /** Fiche publique du médecin, créée si un ancien compte n'en a pas. */
    private Medecin fiche(Utilisateur u) {
        if (u.getRole() != Role.MEDECIN) throw ApiException.interdit();
        return medecins.findByUtilisateurId(u.getId()).orElseGet(() -> {
            Medecin m = new Medecin(u.getNom(), "Médecine générale", "off", "Indisponible", 0, 0, 0, "Français", "#155eef");
            m.setUtilisateur(u);
            return medecins.save(m);
        });
    }

    private static List<String> nettoyer(List<String> lignes, int max, int longueur, String quoi) {
        if (lignes == null) return List.of();
        List<String> l = lignes.stream().filter(s -> s != null && !s.isBlank())
                .map(s -> s.trim().replaceAll("\\s+", " ")).distinct().toList();
        if (l.size() > max) throw ApiException.requeteInvalide("Au plus " + max + " lignes pour : " + quoi + ".");
        for (String s : l)
            if (s.length() > longueur)
                throw ApiException.requeteInvalide("Chaque " + quoi + " fait au plus " + longueur + " caractères.");
        return l;
    }

    private static String texte(String t, int max, String quoi) {
        if (t == null || t.isBlank()) return null;
        String v = t.trim();
        if (v.length() > max) throw ApiException.requeteInvalide(quoi + " fait au plus " + max + " caractères.");
        return v;
    }
}
