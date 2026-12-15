package cd.docteurx.email;

import cd.docteurx.domain.Notification;
import cd.docteurx.domain.Utilisateur;
import cd.docteurx.repository.NotificationRepository;
import cd.docteurx.temps.DiffuseurTempsReel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Copie des notifications par e-mail pour les utilisateurs qui ne sont pas sur la plateforme.
 * <ul>
 *   <li>non connecté (aucun flux temps réel ouvert depuis 90 s) : e-mail au prochain passage (≤ 30 s) ;</li>
 *   <li>connecté mais la notification reste non lue {@code delai-connecte-minutes} : e-mail aussi ;</li>
 *   <li>plusieurs notifications en attente : un seul e-mail récapitulatif ;</li>
 *   <li>une rafale de messages d'une même conversation : un seul e-mail tant qu'ils ne sont pas lus.</li>
 * </ul>
 * Secret médical : l'e-mail contient seulement le titre de la notification (ex. « Nouveau message de Dr X »),
 * jamais le contenu du message, le motif ni l'ordonnance. Il renvoie vers la plateforme, où la lecture exige la connexion.
 */
@Component
public class EmailsNotifications {

    private static final Logger LOG = LoggerFactory.getLogger(EmailsNotifications.class);
    private static final Duration TOLERANCE_PRESENCE = Duration.ofSeconds(90);
    private static final DateTimeFormatter HEURE = DateTimeFormatter.ofPattern("d MMM à HH:mm", Locale.FRENCH)
            .withZone(ZoneId.of("Africa/Kinshasa"));

    private final NotificationRepository notifications;
    private final DiffuseurTempsReel diffuseur;
    private final EmailService email;
    private final TransactionTemplate tx;
    private final Duration delaiConnecte;
    private final Instant demarrage = Instant.now();

    public EmailsNotifications(NotificationRepository notifications, DiffuseurTempsReel diffuseur, EmailService email,
                               PlatformTransactionManager txManager,
                               @Value("${docteurx.email.delai-connecte-minutes:15}") long delaiConnecteMinutes) {
        this.notifications = notifications;
        this.diffuseur = diffuseur;
        this.email = email;
        this.tx = new TransactionTemplate(txManager);
        this.delaiConnecte = Duration.ofMinutes(Math.max(1, delaiConnecteMinutes));
    }

    private record Lot(Utilisateur destinataire, List<Notification> liste) { }

    @Scheduled(fixedDelayString = "${docteurx.email.intervalle-ms:30000}", initialDelayString = "${docteurx.email.intervalle-ms:30000}")
    public void envoyer() {
        if (!email.actif()) return;
        // Pas de rattrapage des anciennes notifications au démarrage ni au-delà de 24 h
        Instant depuis = demarrage.isAfter(Instant.now().minus(Duration.ofHours(24))) ? demarrage.minusSeconds(1)
                : Instant.now().minus(Duration.ofHours(24));
        List<Lot> lots = tx.execute(s -> {
            Map<Long, Lot> parUtilisateur = new LinkedHashMap<>();
            for (Notification n : notifications.aEnvoyerParEmail(depuis)) {
                Utilisateur u = n.getDestinataire();
                parUtilisateur.computeIfAbsent(u.getId(), k -> new Lot(u, new ArrayList<>())).liste().add(n);
            }
            return new ArrayList<>(parUtilisateur.values());
        });
        if (lots == null) return;
        Instant limiteConnecte = Instant.now().minus(delaiConnecte);
        for (Lot lot : lots) {
            Utilisateur u = lot.destinataire();
            List<Long> ids = lot.liste().stream().map(Notification::getId).toList();
            if (!u.veutNotificationsEmail() || email.exclue(u.getEmail())) {
                marquer(ids, false);
                continue;
            }
            boolean present = diffuseur.present(u.getId(), TOLERANCE_PRESENCE);
            // Connecté : on attend qu'il lise sur la plateforme ; e-mail seulement si c'est resté non lu longtemps
            List<Notification> aEnvoyer = present
                    ? lot.liste().stream().filter(n -> n.getCreeLe().isBefore(limiteConnecte)).toList()
                    : lot.liste();
            if (aEnvoyer.isEmpty()) continue;
            boolean parti = email.envoyer(u.getEmail(), u.getNom(), sujet(aEnvoyer), html(u, aEnvoyer), texte(u, aEnvoyer));
            if (parti) marquer(aEnvoyer.stream().map(Notification::getId).toList(), true);
            else echecs(aEnvoyer);
        }
    }

    /** Trois échecs d'envoi pour une même notification : abandon (évite de réessayer indéfiniment). */
    private final Map<Long, Integer> tentatives = new java.util.concurrent.ConcurrentHashMap<>();

    private void echecs(List<Notification> liste) {
        List<Long> abandon = new ArrayList<>();
        for (Notification n : liste)
            if (tentatives.merge(n.getId(), 1, Integer::sum) >= 3) { abandon.add(n.getId()); tentatives.remove(n.getId()); }
        if (!abandon.isEmpty()) marquer(abandon, false);
    }

    private void marquer(List<Long> ids, boolean envoye) {
        if (ids.isEmpty()) return;
        tx.executeWithoutResult(s -> notifications.findAllById(ids).forEach(n -> n.emailTraite(envoye)));
    }

    /* ─────────────── Contenu ─────────────── */

    static String sujet(List<Notification> l) {
        if (l.size() == 1) return l.get(0).getTitre() + " · Docteur X";
        return l.size() + " nouvelles notifications · Docteur X";
    }

    private String lien(Notification n) {
        String chemin = n.getLien() == null || n.getLien().isBlank() ? "notifications.html" : n.getLien().replaceFirst("^/+", "");
        return email.urlPublique() + "/" + chemin;
    }

    private String texte(Utilisateur u, List<Notification> l) {
        StringBuilder sb = new StringBuilder("Bonjour " + u.getNom() + ",\n\n");
        sb.append(l.size() == 1 ? "Vous avez une nouvelle notification sur Docteur X :\n\n"
                : "Vous avez " + l.size() + " nouvelles notifications sur Docteur X :\n\n");
        for (Notification n : l) sb.append("• ").append(n.getTitre()).append(" (").append(HEURE.format(n.getCreeLe())).append(")\n  ")
                .append(lien(n)).append("\n");
        sb.append("\nPour protéger le secret médical, le détail n'est visible qu'après connexion à la plateforme.\n\n")
          .append("Vous recevez cet e-mail parce que vous n'étiez pas connecté. ")
          .append("Pour ne plus le recevoir : ").append(email.urlPublique()).append("/compte.html\n\nL'équipe Docteur X");
        return sb.toString();
    }

    private String html(Utilisateur u, List<Notification> l) {
        String base = email.urlPublique();
        StringBuilder items = new StringBuilder();
        for (Notification n : l) {
            items.append("<tr><td style=\"padding:14px 0;border-top:1px solid #e6ebf2\">")
                 .append("<div style=\"font-size:15px;font-weight:600;color:#0b2545\">").append(esc(n.getTitre())).append("</div>")
                 .append("<div style=\"font-size:12.5px;color:#6b7a90;margin-top:3px\">").append(esc(HEURE.format(n.getCreeLe())))
                 .append(n.getCompteur() > 1 ? " · " + n.getCompteur() + " éléments" : "").append("</div>")
                 .append("</td><td align=\"right\" style=\"padding:14px 0 14px 12px;border-top:1px solid #e6ebf2;white-space:nowrap\">")
                 .append("<a href=\"").append(esc(lien(n))).append("\" style=\"font-size:13px;font-weight:600;color:#155eef;text-decoration:none\">Ouvrir&nbsp;→</a>")
                 .append("</td></tr>");
        }
        String principal = lien(l.get(0));
        String intro = l.size() == 1 ? "Vous avez une nouvelle notification sur Docteur X."
                : "Vous avez " + l.size() + " nouvelles notifications sur Docteur X.";
        return "<!DOCTYPE html><html lang=\"fr\"><head><meta charset=\"UTF-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<title>Docteur X</title></head><body style=\"margin:0;background:#f3f6fb;font-family:Segoe UI,Roboto,Helvetica,Arial,sans-serif\">"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"background:#f3f6fb;padding:28px 12px\"><tr><td align=\"center\">"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"max-width:560px\">"
                + "<tr><td style=\"padding:0 4px 18px\"><img src=\"" + esc(base) + "/img/logo-docteurx.png\" alt=\"Docteur X\" height=\"36\" style=\"display:block;height:36px\"></td></tr>"
                + "<tr><td style=\"background:#ffffff;border-radius:16px;padding:28px 28px 22px;box-shadow:0 1px 3px rgba(11,37,69,.08)\">"
                + "<div style=\"font-size:20px;font-weight:700;color:#0b2545;margin-bottom:6px\">Bonjour " + esc(u.getNom()) + ",</div>"
                + "<div style=\"font-size:14.5px;color:#3d4b60;line-height:1.55;margin-bottom:14px\">" + intro + "</div>"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\">" + items + "</table>"
                + "<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" style=\"margin:22px 0 6px\"><tr><td style=\"background:#155eef;border-radius:10px\">"
                + "<a href=\"" + esc(principal) + "\" style=\"display:inline-block;padding:12px 22px;font-size:14.5px;font-weight:600;color:#ffffff;text-decoration:none\">Ouvrir Docteur X</a>"
                + "</td></tr></table>"
                + "<div style=\"font-size:12.5px;color:#6b7a90;line-height:1.5;margin-top:16px;padding:12px 14px;background:#f5f8fd;border-radius:10px\">"
                + "&#128274; Secret médical : le détail n'est visible qu'après connexion à la plateforme.</div>"
                + "</td></tr>"
                + "<tr><td style=\"padding:18px 6px 0;font-size:11.5px;color:#8a97aa;line-height:1.6;text-align:center\">"
                + "Vous recevez cet e-mail parce que vous n'étiez pas connecté à Docteur X.<br>"
                + "<a href=\"" + esc(base) + "/compte.html\" style=\"color:#8a97aa\">Gérer mes notifications par e-mail</a> · © Docteur X"
                + "</td></tr></table></td></tr></table></body></html>";
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
