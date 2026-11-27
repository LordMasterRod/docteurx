package cd.docteurx.service;

import cd.docteurx.domain.Role;
import cd.docteurx.domain.StatutCompte;
import cd.docteurx.domain.Utilisateur;
import cd.docteurx.repository.UtilisateurRepository;
import cd.docteurx.web.ApiException;
import cd.docteurx.web.dto.UtilisateurAdminDtos.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Gestion de tous les comptes par l'administration : recherche, création des opérateurs de régulation
 * et des administrateurs, suspension, réactivation et réinitialisation du mot de passe.
 * Les décisions sur les comptes médecins (numéro d'Ordre) restent dans {@link CompteService}.
 */
@Service
public class UtilisateurAdminService {

    private static final Pattern EMAIL = Pattern.compile("^\\S+@\\S+\\.\\S+$");

    private final UtilisateurRepository utilisateurs;
    private final AuthService auth;
    private final AuditService audit;
    private final NotificationService notifications;

    public UtilisateurAdminService(UtilisateurRepository utilisateurs, AuthService auth, AuditService audit,
                                   NotificationService notifications) {
        this.utilisateurs = utilisateurs;
        this.auth = auth;
        this.audit = audit;
        this.notifications = notifications;
    }

    /** Recherche par nom, e-mail, téléphone ou numéro d'Ordre ; filtres de rôle et de statut. */
    @Transactional(readOnly = true)
    public ListeUtilisateursDto lister(String q, String role, String statut) {
        String texte = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        Role r = role == null || role.isBlank() || "tous".equals(role) ? null : Role.depuisCode(role);
        StatutCompte st = statut == null || statut.isBlank() || "tous".equals(statut) ? null : StatutCompte.depuisCode(statut);
        List<Utilisateur> tous = utilisateurs.findAll();
        Map<String, Long> compteurs = new LinkedHashMap<>();
        for (Role x : Role.values()) compteurs.put(x.code(), tous.stream().filter(u -> u.getRole() == x).count());
        List<UtilisateurAdminDto> liste = tous.stream()
                .filter(u -> r == null || u.getRole() == r)
                .filter(u -> st == null || u.getStatut() == st)
                .filter(u -> texte.isEmpty() || (u.getNom() + " " + u.getEmail() + " " + nul(u.getTelephone()) + " " + nul(u.getNumeroOrdre()))
                        .toLowerCase(Locale.ROOT).contains(texte))
                .sorted(Comparator.comparing(Utilisateur::getId).reversed())
                .limit(300)
                .map(UtilisateurAdminDto::de).toList();
        return new ListeUtilisateursDto(liste, compteurs);
    }

    @Transactional
    public CompteCreeDto creer(Utilisateur admin, NouveauCompteRequete r) {
        String nom = r.nom() == null ? "" : r.nom().trim().replaceAll("\\s+", " ");
        String email = r.email() == null ? "" : r.email().trim().toLowerCase(Locale.ROOT);
        if (nom.length() < 2 || nom.length() > 120) throw ApiException.requeteInvalide("Indiquez le nom complet.");
        if (!EMAIL.matcher(email).matches() || email.length() > 160)
            throw ApiException.requeteInvalide("Saisissez une adresse e-mail valide.");
        Role role;
        try { role = Role.depuisCode(r.role() == null ? "" : r.role()); }
        catch (IllegalArgumentException e) { throw ApiException.requeteInvalide("Choisissez le rôle : opérateur d'urgence, contrôleur ou administrateur."); }
        if (role != Role.URGENTISTE && role != Role.ADMIN && role != Role.CONTROLEUR)
            throw ApiException.requeteInvalide("Seuls les opérateurs d'urgence, les contrôleurs et les administrateurs sont créés ici : les patients s'inscrivent eux-mêmes et les médecins passent par la vérification de l'Ordre.");
        if (utilisateurs.existsByEmailIgnoreCase(email)) throw ApiException.conflit("Un compte existe déjà avec cette adresse.");
        String telephone = role == Role.URGENTISTE ? AuthService.telephoneObligatoire(r.telephone())
                : AuthService.telephoneOptionnel(r.telephone());
        String temporaire = auth.motDePasseTemporaire();
        Utilisateur u = new Utilisateur(nom, email, role, auth.hacher(temporaire));
        u.setStatut(StatutCompte.ACTIF);
        u.setTelephone(telephone);
        u.setDoitChangerMotDePasse(true);
        if (role == Role.URGENTISTE) u.setEnGarde(false);
        u = utilisateurs.save(u);
        audit.noter(admin, AuditService.COMPTE_CREE, "compte", u.getId(), role.code() + " · " + nom + " · " + email);
        notifications.notifier(u, NotificationService.COMPTE, "Bienvenue sur Docteur X",
                role == Role.URGENTISTE
                        ? "Votre compte d'opérateur d'urgence est prêt. Choisissez votre mot de passe, puis prenez la garde depuis la page Régulation."
                        : role == Role.CONTROLEUR
                        ? "Votre compte de contrôleur est prêt. Choisissez votre mot de passe, puis vérifiez les numéros d'Ordre en attente depuis « Comptes pros »."
                        : "Votre compte administrateur est prêt. Choisissez votre mot de passe.",
                "compte.html", u.getId());
        return new CompteCreeDto(UtilisateurAdminDto.de(u), temporaire);
    }

    @Transactional
    public UtilisateurAdminDto suspendre(Utilisateur admin, Long id, MotifRequete r) {
        Utilisateur u = cible(admin, id);
        if (u.getStatut() != StatutCompte.ACTIF) throw ApiException.conflit("Seul un compte actif peut être suspendu.");
        if (u.getRole() == Role.ADMIN && utilisateurs.actifsDuRole(Role.ADMIN).size() <= 1)
            throw ApiException.conflit("Impossible de suspendre le dernier administrateur actif.");
        String motif = motif(r);
        u.decider(StatutCompte.SUSPENDU, motif);
        if (u.getRole() == Role.URGENTISTE) u.setEnGarde(false);
        auth.revoquerSessions(u);
        audit.noter(admin, AuditService.COMPTE_SUSPENDU, "compte", u.getId(), u.getNom() + " · " + motif);
        notifications.signaler(u, "compte", Map.of("statut", u.getStatut().code()));
        return UtilisateurAdminDto.de(u);
    }

    @Transactional
    public UtilisateurAdminDto reactiver(Utilisateur admin, Long id) {
        Utilisateur u = cible(admin, id);
        if (u.getStatut() != StatutCompte.SUSPENDU) throw ApiException.conflit("Seul un compte suspendu peut être réactivé.");
        u.decider(StatutCompte.ACTIF, null);
        audit.noter(admin, AuditService.COMPTE_REACTIVE, "compte", u.getId(), u.getNom());
        notifications.notifier(u, NotificationService.COMPTE, "Compte réactivé", "Votre compte est de nouveau actif.", null, u.getId());
        return UtilisateurAdminDto.de(u);
    }

    /** Nouveau mot de passe temporaire ; toutes les sessions du compte sont fermées. */
    @Transactional
    public CompteCreeDto reinitialiser(Utilisateur admin, Long id) {
        Utilisateur u = utilisateurs.findById(id).orElseThrow(() -> ApiException.introuvable("Compte"));
        if (u.getId().equals(admin.getId()))
            throw ApiException.requeteInvalide("Pour votre propre compte, changez votre mot de passe depuis « Mon compte ».");
        String temporaire = auth.motDePasseTemporaire();
        u.setMotDePasse(auth.hacher(temporaire));
        u.setDoitChangerMotDePasse(true);
        auth.revoquerSessions(u);
        audit.noter(admin, AuditService.MDP_REINITIALISE, "compte", u.getId(), u.getNom());
        notifications.notifier(u, NotificationService.COMPTE, "Mot de passe réinitialisé",
                "L'administration vous a remis un mot de passe temporaire : choisissez-en un nouveau à la connexion.", "compte.html", u.getId());
        return new CompteCreeDto(UtilisateurAdminDto.de(u), temporaire);
    }

    /** Les médecins sont suspendus depuis « Comptes médecins » (décision tracée avec le numéro d'Ordre). */
    private Utilisateur cible(Utilisateur admin, Long id) {
        Utilisateur u = utilisateurs.findById(id).orElseThrow(() -> ApiException.introuvable("Compte"));
        if (u.getId().equals(admin.getId())) throw ApiException.requeteInvalide("Vous ne pouvez pas suspendre votre propre compte.");
        if (u.getRole() == Role.MEDECIN || u.getRole() == Role.PHARMACIEN)
            throw ApiException.requeteInvalide("Les comptes médecins et pharmaciens se gèrent depuis « Comptes pros ».");
        return u;
    }

    private static String motif(MotifRequete r) {
        String m = r == null || r.motif() == null ? "" : r.motif().trim();
        if (m.length() < 5) throw ApiException.requeteInvalide("Indiquez le motif (au moins 5 caractères).");
        if (m.length() > 500) throw ApiException.requeteInvalide("Le motif ne peut pas dépasser 500 caractères.");
        return m.endsWith(".") ? m : m + ".";
    }

    private static String nul(String s) { return s == null ? "" : s; }
}
