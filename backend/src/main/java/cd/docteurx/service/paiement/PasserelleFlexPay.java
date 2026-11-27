package cd.docteurx.service.paiement;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import cd.docteurx.domain.Paiement;

/**
 * FlexPay (RDC) : agrégateur Mobile Money (M-Pesa, Orange Money, Airtel Money, Afrimoney).
 * <ol>
 *   <li>{@code POST {url}/paymentService} avec le jeton marchand : FlexPay envoie l'invite au téléphone du client
 *       et renvoie {@code code = "0"} et un {@code orderNumber} ;</li>
 *   <li>FlexPay rappelle {@code callbackUrl} quand le client a répondu ;</li>
 *   <li>l'état n'est tenu pour acquis qu'après {@code GET {urlVerification}/check/{orderNumber}} :
 *       {@code transaction.status} « 0 » = réussi, « 1 » = échoué, sinon en attente.</li>
 * </ol>
 * Les URL, le code marchand et le jeton sont fournis par FlexPay (environnement de test puis de production).
 */
public class PasserelleFlexPay implements PasserellePaiement {

    private static final Logger LOG = LoggerFactory.getLogger(PasserelleFlexPay.class);

    public record Config(String url, String urlVerification, String marchand, String jeton, String urlRappel, String devise) {
        public boolean complete() {
            return present(url) && present(marchand) && present(jeton) && present(urlRappel);
        }
        private static boolean present(String s) { return s != null && !s.isBlank(); }
    }

    private final Config config;
    private final HttpClient http;
    private final ObjectMapper json = new ObjectMapper();

    public PasserelleFlexPay(Config config) {
        this(config, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build());
    }

    PasserelleFlexPay(Config config, HttpClient http) {
        this.config = config;
        this.http = http;
    }

    @Override public String code() { return "flexpay"; }

    @Override
    public Initiation initier(Paiement p) {
        Map<String, Object> corps = new LinkedHashMap<>();
        corps.put("merchant", config.marchand());
        corps.put("type", "1");                                  // 1 = Mobile Money
        corps.put("phone", telephone(p.getTelephone()));        // 243XXXXXXXXX (12 chiffres)
        corps.put("reference", p.getReference());
        corps.put("amount", String.valueOf(p.getMontant()));
        corps.put("currency", config.devise() == null || config.devise().isBlank() ? "CDF" : config.devise());
        corps.put("callbackUrl", config.urlRappel());
        corps.put("callback_url", config.urlRappel());          // les versions de l'API diffèrent sur ce nom
        JsonNode r = appeler(HttpRequest.newBuilder(URI.create(base(config.url()) + "/paymentService"))
                .POST(HttpRequest.BodyPublishers.ofString(ecrire(corps))));
        String code = texte(r, "code");
        String commande = texte(r, "orderNumber");
        String message = texte(r, "message");
        if ("0".equals(code) && commande != null)
            return new Initiation(true, commande, "Validez le paiement sur votre téléphone (code secret Mobile Money).");
        LOG.warn("FlexPay a refusé la demande {} : code {} · {}", p.getReference(), code, message);
        return new Initiation(false, commande, message == null ? "Demande refusée par le service de paiement." : "Paiement refusé : " + message);
    }

    @Override
    public Verification verifier(Paiement p) {
        if (p.getReferenceFournisseur() == null) return new Verification(Etat.EN_ATTENTE, null);
        String base = base(config.urlVerification() == null || config.urlVerification().isBlank() ? config.url() : config.urlVerification());
        JsonNode r = appeler(HttpRequest.newBuilder(URI.create(base + "/check/" + p.getReferenceFournisseur())).GET());
        if (!"0".equals(texte(r, "code"))) return new Verification(Etat.EN_ATTENTE, null);
        JsonNode t = r.has("transaction") ? r.get("transaction") : r.get("Transaction");
        String statut = t == null ? null : texte(t, "status");
        if ("0".equals(statut)) return new Verification(Etat.REUSSI, "Paiement confirmé par FlexPay.");
        if ("1".equals(statut)) return new Verification(Etat.ECHOUE, "Paiement refusé ou annulé sur le téléphone.");
        return new Verification(Etat.EN_ATTENTE, null);
    }

    private JsonNode appeler(HttpRequest.Builder b) {
        HttpRequest req = b.header("Authorization", "Bearer " + config.jeton())
                .header("Content-Type", "application/json").header("Accept", "application/json")
                .timeout(Duration.ofSeconds(30)).build();
        try {
            HttpResponse<String> rep = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (rep.statusCode() == 401 || rep.statusCode() == 403)
                throw new IllegalStateException("FlexPay refuse le jeton (HTTP " + rep.statusCode() + ") : vérifiez FLEXPAY_TOKEN.");
            if (rep.body() == null || rep.body().isBlank())
                throw new IllegalStateException("Réponse vide de FlexPay (HTTP " + rep.statusCode() + ").");
            return json.readTree(rep.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Appel FlexPay interrompu.", e);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("FlexPay injoignable : " + e.getMessage(), e);
        }
    }

    /** +243 81 000 0001 → 243810000001 */
    static String telephone(String t) {
        String chiffres = t == null ? "" : t.replaceAll("\\D", "");
        if (chiffres.startsWith("0") && chiffres.length() == 10) chiffres = "243" + chiffres.substring(1);
        return chiffres;
    }

    private static String base(String url) { return url.endsWith("/") ? url.substring(0, url.length() - 1) : url; }

    /** Lit un champ quelle que soit sa casse (FlexPay mélange « code » et « Code »). */
    private static String texte(JsonNode n, String champ) {
        if (n == null) return null;
        var it = n.fieldNames();
        while (it.hasNext()) {
            String f = it.next();
            if (f.equalsIgnoreCase(champ)) {
                JsonNode v = n.get(f);
                return v == null || v.isNull() ? null : v.asText();
            }
        }
        return null;
    }

    private String ecrire(Object o) {
        try { return json.writeValueAsString(o); }
        catch (com.fasterxml.jackson.core.JsonProcessingException e) { throw new IllegalStateException(e); }
    }
}
