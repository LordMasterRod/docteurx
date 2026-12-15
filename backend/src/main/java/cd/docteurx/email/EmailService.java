package cd.docteurx.email;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Envoi d'e-mails transactionnels par API HTTP (aucun port SMTP requis, compatible Render) :
 * <ul>
 *   <li>{@code brevo} : api.brevo.com (offre gratuite 300 e-mails/jour) ;</li>
 *   <li>{@code resend} : api.resend.com ;</li>
 *   <li>{@code journal} (défaut) : rien n'est envoyé, les e-mails sont écrits dans les logs et visibles par l'administrateur ;</li>
 *   <li>{@code aucun} : désactivé.</li>
 * </ul>
 */
@Service
public class EmailService {

    private static final Logger LOG = LoggerFactory.getLogger(EmailService.class);

    /** E-mail produit (envoyé ou simplement journalisé). */
    public record EmailJournal(Instant le, String destinataire, String sujet, String texte, boolean envoye, String erreur) { }

    private final String fournisseur;
    private final String cleApi;
    private final String expediteur;
    private final String nomExpediteur;
    private final String urlApi;
    private final String urlPublique;
    private final List<String> exclusions;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final ObjectMapper json = new ObjectMapper();
    private final Deque<EmailJournal> derniers = new ArrayDeque<>();

    public EmailService(@Value("${docteurx.email.fournisseur:journal}") String fournisseur,
                        @Value("${docteurx.email.cle-api:}") String cleApi,
                        @Value("${docteurx.email.expediteur:notifications@docteurx.com}") String expediteur,
                        @Value("${docteurx.email.nom-expediteur:Docteur X}") String nomExpediteur,
                        @Value("${docteurx.email.url-api:}") String urlApi,
                        @Value("${docteurx.url-publique:https://docteurx.com}") String urlPublique,
                        @Value("${docteurx.email.exclusions:@docteurx.cd,@test.cd,@exemple.cd}") String exclusions) {
        this.fournisseur = fournisseur == null ? "journal" : fournisseur.trim().toLowerCase(Locale.ROOT);
        this.cleApi = cleApi == null ? "" : cleApi.trim();
        this.expediteur = expediteur;
        this.nomExpediteur = nomExpediteur;
        this.urlApi = urlApi == null ? "" : urlApi.trim();
        this.urlPublique = urlPublique.replaceAll("/+$", "");
        this.exclusions = Arrays.stream(exclusions.split(",")).map(String::trim).filter(x -> !x.isEmpty())
                .map(x -> x.toLowerCase(Locale.ROOT)).toList();
        if (("brevo".equals(this.fournisseur) || "resend".equals(this.fournisseur)) && this.cleApi.isEmpty())
            LOG.warn("EMAIL_FOURNISSEUR={} sans EMAIL_CLE_API : aucun e-mail ne partira.", this.fournisseur);
        else LOG.info("E-mails : fournisseur « {} », expéditeur {}", this.fournisseur, expediteur);
    }

    public boolean actif() { return !"aucun".equals(fournisseur); }
    public String fournisseur() { return fournisseur; }
    public String urlPublique() { return urlPublique; }

    /** Adresses de démonstration ou de test : jamais d'envoi réel (évite les rebonds qui nuisent à la réputation). */
    public boolean exclue(String adresse) {
        if (adresse == null || !adresse.contains("@")) return true;
        String a = adresse.toLowerCase(Locale.ROOT);
        return exclusions.stream().anyMatch(a::endsWith);
    }

    /** Envoie l'e-mail ; renvoie vrai s'il est parti (ou a été journalisé en mode journal). */
    public boolean envoyer(String a, String nom, String sujet, String html, String texte) {
        if (!actif()) return false;
        try {
            switch (fournisseur) {
                case "brevo" -> brevo(a, nom, sujet, html, texte);
                case "resend" -> resend(a, nom, sujet, html, texte);
                default -> LOG.info("E-mail (mode journal, non envoyé) → {} : {}", a, sujet);
            }
            garder(new EmailJournal(Instant.now(), a, sujet, texte, true, null));
            return true;
        } catch (Exception e) {
            LOG.warn("Échec d'envoi d'e-mail à {} ({}) : {}", a, fournisseur, e.getMessage());
            garder(new EmailJournal(Instant.now(), a, sujet, texte, false, e.getMessage()));
            return false;
        }
    }

    /** Derniers e-mails produits (contrôle par l'administrateur, tests). */
    public synchronized List<EmailJournal> derniers() { return new ArrayList<>(derniers); }

    private synchronized void garder(EmailJournal e) {
        derniers.addFirst(e);
        while (derniers.size() > 50) derniers.removeLast();
    }

    private void brevo(String a, String nom, String sujet, String html, String texte) throws Exception {
        exigerCle();
        Map<String, Object> corps = new LinkedHashMap<>();
        corps.put("sender", Map.of("name", nomExpediteur, "email", expediteur));
        corps.put("to", List.of(nom == null || nom.isBlank() ? Map.of("email", a) : Map.of("email", a, "name", nom)));
        corps.put("subject", sujet);
        corps.put("htmlContent", html);
        corps.put("textContent", texte);
        poster(urlApi.isEmpty() ? "https://api.brevo.com/v3/smtp/email" : urlApi, Map.of("api-key", cleApi), corps);
    }

    private void resend(String a, String nom, String sujet, String html, String texte) throws Exception {
        exigerCle();
        Map<String, Object> corps = new LinkedHashMap<>();
        corps.put("from", nomExpediteur + " <" + expediteur + ">");
        corps.put("to", List.of(a));
        corps.put("subject", sujet);
        corps.put("html", html);
        corps.put("text", texte);
        poster(urlApi.isEmpty() ? "https://api.resend.com/emails" : urlApi, Map.of("Authorization", "Bearer " + cleApi), corps);
    }

    private void exigerCle() {
        if (cleApi.isEmpty()) throw new IllegalStateException("EMAIL_CLE_API manquante");
    }

    private void poster(String url, Map<String, String> entetes, Object corps) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/json").header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(corps)));
        entetes.forEach(b::header);
        HttpResponse<String> r = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() / 100 != 2) {
            String detail = r.body() == null ? "" : r.body();
            throw new IllegalStateException("HTTP " + r.statusCode() + " " + (detail.length() > 200 ? detail.substring(0, 200) : detail));
        }
    }
}
