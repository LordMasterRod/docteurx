package cd.docteurx;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Parcours complet : patient → pré-diagnostic → médecin valide → tableau de bord admin. */
@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
class ApiIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        properties.add("spring.datasource.username", POSTGRES::getUsername);
        properties.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private String jeton(String role) throws Exception {
        String rep = mvc.perform(post("/api/auth/demo/" + role)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        String jeton = "Bearer " + json.readTree(rep).get("jeton").asText();
        // Le patient de démonstration donne son consentement aux données de santé (exigé avant un pré-diagnostic).
        if ("patient".equals(role)) mvc.perform(post("/api/compte/consentement").header("Authorization", jeton))
                .andExpect(status().isOk());
        return jeton;
    }

    /** Corps de la réponse lu en UTF-8 (MockMvc décode en ISO-8859-1 par défaut : accents illisibles). */
    private static org.springframework.test.web.servlet.ResultMatcher texte(org.hamcrest.Matcher<? super String> m) {
        return r -> org.hamcrest.MatcherAssert.assertThat(r.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8), m);
    }

    /**
     * Consultation patient ↔ médecin (v4.5.0) : le patient ne choisit plus son médecin,
     * il envoie une demande que ce médecin accepte. Les notifications sont ensuite remises à zéro.
     */
    private long consultation(String patient, String medecin) throws Exception {
        for (JsonNode d : corps(mvc.perform(get("/api/demandes/miennes").header("Authorization", patient))))
            if ("en_attente".equals(d.get("statut").asText()))
                mvc.perform(post("/api/demandes/" + d.get("id").asLong() + "/annulation").header("Authorization", patient));
        long demande = corps(mvc.perform(post("/api/demandes").header("Authorization", patient).contentType(MediaType.APPLICATION_JSON)
                .content("{\"motif\":\"Consultation de test\"}")).andExpect(status().isCreated())).get("id").asLong();
        long conv = corps(mvc.perform(post("/api/demandes/" + demande + "/acceptation").header("Authorization", medecin))
                .andExpect(status().isOk())).get("conversationId").asLong();
        mvc.perform(get("/api/conversations/" + conv + "/messages").header("Authorization", medecin));
        mvc.perform(get("/api/conversations/" + conv + "/messages").header("Authorization", patient));
        mvc.perform(post("/api/notifications/lecture-toutes").header("Authorization", patient));
        mvc.perform(post("/api/notifications/lecture-toutes").header("Authorization", medecin));
        return conv;
    }

    @Test
    void indiquePostgresqlCommeBaseServeur() throws Exception {
        mvc.perform(get("/api/info"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.base").value("PostgreSQL"));
    }

    @Test
    void parcoursOrdonnance() throws Exception {
        String patient = jeton("patient");
        mvc.perform(post("/api/notifications/lecture-toutes").header("Authorization", patient))
                .andExpect(status().isNoContent());
        String corps = """
            {"specialite":"Médecine générale","motif":"Fièvre / frissons — intensité modérée, 1 à 3 jours",
             "fievre":"Légère","orientation":"ordonnance","medicaments":["Paracétamol 500 mg"]}""";
        String cree = mvc.perform(post("/api/ordonnances").header("Authorization", patient)
                        .contentType(MediaType.APPLICATION_JSON).content(corps))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value("en_attente"))
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        long id = json.readTree(cree).get("id").asLong();

        // Un patient ne peut pas valider
        mvc.perform(post("/api/ordonnances/" + id + "/validation").header("Authorization", patient))
                .andExpect(status().isForbidden());

        String medecin = jeton("medecin");
        mvc.perform(get("/api/notifications").header("Authorization", medecin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notifications[0].titre").value("Nouvelle demande · Médecine générale"));
        mvc.perform(post("/api/ordonnances/" + id + "/validation").header("Authorization", medecin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("validee"))
                .andExpect(jsonPath("$.medecin").value("Dr Joseph Mukendi"));

        mvc.perform(get("/api/ordonnances/miennes").header("Authorization", patient))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].statut").value("validee"));
        mvc.perform(get("/api/notifications").header("Authorization", patient))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nonLues").value(2))
                .andExpect(jsonPath("$.notifications[0].titre").value("Ordonnance validée par Dr Joseph Mukendi"))
                .andExpect(jsonPath("$.notifications[1].titre").value("Demande envoyée aux médecins"));

        JsonNode stats = json.readTree(mvc.perform(get("/api/admin/stats").header("Authorization", jeton("admin")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
        assert stats.get("semaine").size() == 7;
    }

    @Test
    void sansJetonRefuse() throws Exception {
        mvc.perform(get("/api/medicaments")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.erreur").exists());
    }

    @Test
    void chatPersistantEtNotificationsReserveesAuxParticipants() throws Exception {
        String patient = jeton("patient");
        String medecin = jeton("medecin");
        mvc.perform(post("/api/notifications/lecture-toutes").header("Authorization", patient))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/notifications/lecture-toutes").header("Authorization", medecin))
                .andExpect(status().isNoContent());

        long id = consultation(patient, medecin);
        mvc.perform(get("/api/conversations/" + id).header("Authorization", patient))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correspondant").value("Dr Joseph Mukendi"));

        mvc.perform(post("/api/conversations/" + id + "/messages").header("Authorization", patient)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"contenu\":\"Bonjour docteur\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.contenu").value("Bonjour docteur"));

        mvc.perform(get("/api/notifications").header("Authorization", medecin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nonLues").value(1))
                .andExpect(jsonPath("$.notifications[0].type").value("CHAT"));

        mvc.perform(get("/api/conversations/" + id + "/messages").header("Authorization", medecin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.contenu == 'Bonjour docteur')]").isNotEmpty());
        mvc.perform(get("/api/notifications").header("Authorization", medecin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nonLues").value(0));

        mvc.perform(post("/api/conversations/" + id + "/messages").header("Authorization", medecin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"contenu\":\"Bonjour, comment allez-vous ?\"}"))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/notifications").header("Authorization", patient))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nonLues").value(1))
                .andExpect(jsonPath("$.notifications[0].type").value("CHAT"));

        String autrePatientRep = mvc.perform(post("/api/auth/inscription").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nom\":\"Autre Patient\",\"email\":\"autre@test.cd\",\"motDePasse\":\"motdepasse1\",\"cgu\":true,\"dateNaissance\":\"1990-01-01\",\"sexe\":\"F\",\"role\":\"patient\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        String autrePatient = "Bearer " + json.readTree(autrePatientRep).get("jeton").asText();
        mvc.perform(get("/api/conversations/" + id + "/messages").header("Authorization", autrePatient))
                .andExpect(status().isNotFound());

        mvc.perform(get("/api/conversations/" + id + "/messages").header("Authorization", jeton("admin")))
                .andExpect(status().isForbidden());
    }

    @Test
    void inscriptionPuisConnexion() throws Exception {
        mvc.perform(post("/api/auth/inscription").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nom\":\"Awa Test\",\"email\":\"awa@test.cd\",\"motDePasse\":\"motdepasse1\",\"cgu\":true,\"dateNaissance\":\"1990-01-01\",\"sexe\":\"F\",\"role\":\"patient\"}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/auth/connexion").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"awa@test.cd\",\"motDePasse\":\"mauvais\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/connexion").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"awa@test.cd\",\"motDePasse\":\"motdepasse1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.utilisateur.role").value("patient"));
    }

    /* ───────── v4.2 : comptes médecins, notifications regroupées, urgences, photos ───────── */

    private JsonNode corps(org.springframework.test.web.servlet.ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
    }

    private String inscrireMedecin(String suffixe, String numero) throws Exception {
        JsonNode rep = corps(mvc.perform(post("/api/auth/inscription").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nom\":\"Dr Test " + suffixe + "\",\"email\":\"medecin" + suffixe + "@test.cd\"," +
                                "\"motDePasse\":\"motdepasse1\",\"cgu\":true,\"role\":\"medecin\",\"numeroOrdre\":\"" + numero + "\"," +
                                "\"specialite\":\"Pédiatrie\",\"telephone\":\"+243 81 234 5678\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.utilisateur.statut").value("en_attente")));
        return rep.get("utilisateur").get("id").asText() + "|Bearer " + rep.get("jeton").asText();
    }

    @Test
    void medecinValideParAdministrateurApresVerificationDuNumeroOrdre() throws Exception {
        // Sans numéro d'Ordre : refusé
        mvc.perform(post("/api/auth/inscription").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nom\":\"Dr Sans Numero\",\"email\":\"sansnumero@test.cd\",\"motDePasse\":\"motdepasse1\",\"cgu\":true," +
                                "\"role\":\"medecin\",\"specialite\":\"Pédiatrie\",\"telephone\":\"+243812345678\"}"))
                .andExpect(status().isBadRequest());

        String[] m = inscrireMedecin("valide", "cnom/kin-1001").split("\\|");
        String id = m[0], medecin = m[1];
        String admin = jeton("admin");

        // Numéro déjà pris
        mvc.perform(post("/api/auth/inscription").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nom\":\"Dr Copie\",\"email\":\"copie@test.cd\",\"motDePasse\":\"motdepasse1\",\"cgu\":true,\"role\":\"medecin\"," +
                                "\"numeroOrdre\":\"CNOM/KIN-1001\",\"specialite\":\"Pédiatrie\",\"telephone\":\"+243812345678\"}"))
                .andExpect(status().isConflict());

        // En attente : profil accessible, exercice bloqué, invisible des patients
        mvc.perform(get("/api/medecins/moi").header("Authorization", medecin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.numeroOrdre").value("CNOM/KIN-1001"));
        mvc.perform(get("/api/ordonnances").header("Authorization", medecin)).andExpect(status().isForbidden());
        mvc.perform(get("/api/conversations").header("Authorization", medecin)).andExpect(status().isForbidden());
        mvc.perform(get("/api/medecins").header("Authorization", jeton("patient")))
                .andExpect(jsonPath("$[?(@.nom == 'Dr Test valide')]").isEmpty());

        // L'administration est prévenue et voit la demande
        mvc.perform(get("/api/admin/comptes").header("Authorization", admin))
                .andExpect(jsonPath("$[?(@.id == " + id + ")].statut").value("en_attente"));
        mvc.perform(get("/api/notifications/resume").header("Authorization", admin))
                .andExpect(jsonPath("$.comptesAVerifier").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));

        // Refus : motif obligatoire
        mvc.perform(post("/api/admin/comptes/" + id + "/refus").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motif\":\"non\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/admin/comptes/" + id + "/refus").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motif\":\"Numéro introuvable au tableau\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("refuse"));
        mvc.perform(post("/api/medecins/moi/soumission").header("Authorization", medecin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("en_attente"));

        // Approbation : le médecin exerce et devient visible
        mvc.perform(post("/api/admin/comptes/" + id + "/approbation").header("Authorization", admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("actif"));
        mvc.perform(get("/api/notifications").header("Authorization", medecin))
                .andExpect(jsonPath("$.notifications[0].titre").value("Compte médecin validé"));
        mvc.perform(get("/api/ordonnances").header("Authorization", medecin)).andExpect(status().isOk());
        mvc.perform(get("/api/admin/comptes/" + id).header("Authorization", admin))
                .andExpect(jsonPath("$.historique[0].action").value("approbation"))
                .andExpect(jsonPath("$.historique.length()").value(4));

        // Suspension : de nouveau bloqué
        mvc.perform(post("/api/admin/comptes/" + id + "/suspension").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motif\":\"Cotisation non réglée\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/ordonnances").header("Authorization", medecin)).andExpect(status().isForbidden());
    }

    @Test
    void profilMedecinModifiableEtVisibleDesPatients() throws Exception {
        String[] m = inscrireMedecin("profil", "CNOM/KIN-2002").split("\\|");
        String id = m[0], medecin = m[1];
        mvc.perform(put("/api/medecins/moi").header("Authorization", medecin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"telephone\":\"+243812345678\",\"specialite\":\"Pédiatrie\",\"experience\":7," +
                                "\"langues\":[\"Français\",\"Lingala\"],\"bio\":\"Pédiatre.\",\"parcours\":[\"Clinique Ngaliema\"]," +
                                "\"formation\":[\"UNIKIN\"],\"lieuExercice\":\"Kinshasa\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.langues.length()").value(2))
                .andExpect(jsonPath("$.parcours[0]").value("Clinique Ngaliema"));
        mvc.perform(put("/api/medecins/moi/disponibilite").header("Authorization", medecin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"disponibilite\":\"now\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/comptes/" + id + "/approbation").header("Authorization", jeton("admin")))
                .andExpect(status().isOk());
        mvc.perform(put("/api/medecins/moi/disponibilite").header("Authorization", medecin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"disponibilite\":\"now\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/medecins").header("Authorization", jeton("patient")))
                .andExpect(jsonPath("$[?(@.nom == 'Dr Test profil')].langues").value("Français, Lingala"))
                .andExpect(jsonPath("$[?(@.nom == 'Dr Test profil')].numeroOrdre").value("CNOM/KIN-2002"));
        // Changer de numéro d'Ordre relance la vérification
        mvc.perform(put("/api/medecins/moi").header("Authorization", medecin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"numeroOrdre\":\"CNOM/KIN-2003\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("en_attente"));
    }

    @Test
    void messagesRegroupesEtAccuseDeLecture() throws Exception {
        String patient = jeton("patient");
        String medecin = jeton("medecin");
        mvc.perform(post("/api/notifications/lecture-toutes").header("Authorization", medecin));
        long id = consultation(patient, medecin);
        for (int i = 1; i <= 3; i++)
            mvc.perform(post("/api/conversations/" + id + "/messages").header("Authorization", patient)
                    .contentType(MediaType.APPLICATION_JSON).content("{\"contenu\":\"Message " + i + "\"}"))
                    .andExpect(status().isCreated());
        mvc.perform(get("/api/notifications?filtre=messages&nonLues=true").header("Authorization", medecin))
                .andExpect(jsonPath("$.notifications.length()").value(1))
                .andExpect(jsonPath("$.notifications[0].compteur").value(3))
                .andExpect(jsonPath("$.notifications[0].titre").value("3 nouveaux messages de Didier Muamba"));
        mvc.perform(get("/api/conversations/" + id + "/messages").header("Authorization", medecin)).andExpect(status().isOk());
        mvc.perform(get("/api/conversations/" + id + "/messages").header("Authorization", patient))
                .andExpect(jsonPath("$[0].lu").value(true));
        mvc.perform(get("/api/notifications/resume").header("Authorization", medecin))
                .andExpect(jsonPath("$.conversationsNonLues").value(0));
    }

    @Test
    void alerteUrgencePriseEnChargeParLEquipe() throws Exception {
        String patient = jeton("patient");
        String medecin = jeton("medecin");
        mvc.perform(post("/api/urgences").header("Authorization", patient).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"situation\":\"Accident\"}"))
                .andExpect(status().isBadRequest());
        long id = corps(mvc.perform(post("/api/urgences").header("Authorization", patient)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"situation\":\"Douleur à la poitrine\",\"adresse\":\"Lemba, marché\",\"telephone\":\"+243810000009\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.alerte.statut").value("ouverte"))).get("alerte").get("id").asLong();
        mvc.perform(get("/api/urgences").header("Authorization", patient)).andExpect(status().isForbidden());
        mvc.perform(post("/api/urgences/" + id + "/messages").header("Authorization", medecin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"contenu\":\"Est-il conscient ?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alerte.statut").value("prise_en_charge"))
                .andExpect(jsonPath("$.alerte.prisEnChargePar").value("Dr Joseph Mukendi"));
        mvc.perform(post("/api/urgences/" + id + "/prise-en-charge").header("Authorization", jeton("admin")))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/urgences/" + id + "/cloture").header("Authorization", medecin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"note\":\"Orienté vers l'hôpital\"}"))
                .andExpect(jsonPath("$.alerte.statut").value("cloturee"));
    }

    @Test
    void photoJointeVisibleDuMedecinUniquement() throws Exception {
        String patient = jeton("patient");
        long id = corps(mvc.perform(post("/api/ordonnances").header("Authorization", patient)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"specialite\":\"Dermatologie\",\"motif\":\"Éruption\",\"medicaments\":[\"Crème\"]}"))).get("id").asLong();
        String png = java.util.Base64.getEncoder().encodeToString(java.util.HexFormat.of().parseHex(
                "89504e470d0a1a0a0000000d49484452000000010000000108060000001f15c4890000000d4944415478da63f8ffff3f0005fe02fea7d6a4b40000000049454e44ae426082"));
        mvc.perform(post("/api/ordonnances/" + id + "/photos").header("Authorization", patient)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"typeMime\":\"image/png\",\"donnees\":\"" + java.util.Base64.getEncoder().encodeToString("pas une image".getBytes()) + "\"}"))
                .andExpect(status().isBadRequest());
        long photo = corps(mvc.perform(post("/api/ordonnances/" + id + "/photos").header("Authorization", patient)
                .contentType(MediaType.APPLICATION_JSON).content("{\"typeMime\":\"image/png\",\"donnees\":\"" + png + "\"}"))
                .andExpect(status().isCreated())).get("id").asLong();
        mvc.perform(get("/api/ordonnances/" + id + "/photos/" + photo).header("Authorization", jeton("medecin")))
                .andExpect(status().isOk()).andExpect(content().contentType("image/png"));
        String autre = "Bearer " + corps(mvc.perform(post("/api/auth/inscription").contentType(MediaType.APPLICATION_JSON)
                .content("{\"nom\":\"Curieux\",\"email\":\"curieux@test.cd\",\"motDePasse\":\"motdepasse1\",\"cgu\":true,\"dateNaissance\":\"1990-01-01\",\"sexe\":\"F\"}")))
                .get("jeton").asText();
        mvc.perform(get("/api/ordonnances/" + id + "/photos/" + photo).header("Authorization", autre))
                .andExpect(status().isNotFound());
    }

    @Test
    void appelVideoSignalisationJournalEtAppelManque() throws Exception {
        String patient = jeton("patient");
        String medecin = jeton("medecin");
        long conv = consultation(patient, medecin);
        mvc.perform(get("/api/appels/config").header("Authorization", patient))
                .andExpect(jsonPath("$.iceServers[0].urls[0]").exists());
        mvc.perform(get("/api/appels/config").header("Authorization", jeton("pharmacien"))).andExpect(status().isForbidden());
        long appel = corps(mvc.perform(post("/api/appels").header("Authorization", patient)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"conversationId\":" + conv + ",\"type\":\"video\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.appel.statut").value("sonnerie"))
                .andExpect(jsonPath("$.appel.correspondant").value("Dr Joseph Mukendi"))).get("appel").get("id").asLong();
        mvc.perform(post("/api/appels").header("Authorization", patient)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"conversationId\":" + conv + ",\"type\":\"audio\"}"))
                .andExpect(status().isConflict());
        mvc.perform(get("/api/appels/actifs").header("Authorization", medecin))
                .andExpect(jsonPath("$[0].entrant").value(true));
        mvc.perform(post("/api/appels/" + appel + "/reponse").header("Authorization", patient)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"accepte\":true}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/appels/" + appel + "/reponse").header("Authorization", medecin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"accepte\":true}"))
                .andExpect(jsonPath("$.statut").value("en_cours"));
        mvc.perform(post("/api/appels/" + appel + "/signal").header("Authorization", patient)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"type\":\"offer\",\"donnees\":{\"type\":\"offer\",\"sdp\":\"v=0\"}}"))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/appels/" + appel + "/signal").header("Authorization", patient)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"type\":\"autre\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/appels/" + appel + "/fin").header("Authorization", medecin))
                .andExpect(jsonPath("$.statut").value("termine"));
        JsonNode fil = corps(mvc.perform(get("/api/conversations/" + conv + "/messages").header("Authorization", patient)));
        JsonNode journal = fil.get(fil.size() - 1);
        org.junit.jupiter.api.Assertions.assertEquals("appel", journal.get("genre").asText());
        org.junit.jupiter.api.Assertions.assertTrue(journal.get("contenu").asText().startsWith("Appel vidéo · "),
                journal.get("contenu").asText());

        // Appel annulé par l'appelant pendant la sonnerie → appel manqué notifié au médecin
        mvc.perform(post("/api/notifications/lecture-toutes").header("Authorization", medecin));
        long second = corps(mvc.perform(post("/api/appels").header("Authorization", patient)
                .contentType(MediaType.APPLICATION_JSON).content("{\"conversationId\":" + conv + ",\"type\":\"audio\"}")))
                .get("appel").get("id").asLong();
        mvc.perform(post("/api/appels/" + second + "/fin").header("Authorization", patient))
                .andExpect(jsonPath("$.statut").value("annule"));
        mvc.perform(get("/api/notifications?filtre=messages&nonLues=true").header("Authorization", medecin))
                .andExpect(jsonPath("$.notifications[0].type").value("APPEL"))
                .andExpect(jsonPath("$.notifications[0].titre").value("Appel audio manqué de Didier Muamba"));
        mvc.perform(post("/api/notifications/lecture-toutes").header("Authorization", medecin));
    }

    /* ───────── v4.3.4 : régulation des urgences, sessions, comptes, journal, consentement ───────── */

    @Test
    void regulationOperateurAmbulanceEtAppelDUrgence() throws Exception {
        String patient = jeton("patient");
        String operateur = jeton("urgentiste");
        String medecin = jeton("medecin");
        mvc.perform(put("/api/urgences/garde").header("Authorization", operateur)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"enGarde\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.enGarde").value(true));
        mvc.perform(put("/api/urgences/garde").header("Authorization", medecin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"enGarde\":true}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/notifications/lecture-toutes").header("Authorization", medecin));
        long id = corps(mvc.perform(post("/api/urgences").header("Authorization", patient)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"situation\":\"Malaise\",\"adresse\":\"Lemba\",\"telephone\":\"+243810000009\"}"))
                .andExpect(status().isCreated())).get("alerte").get("id").asLong();
        // Opérateur en garde : il est alerté seul ; le médecin ne l'est qu'en cas de relais.
        mvc.perform(get("/api/notifications?filtre=urgences&nonLues=true").header("Authorization", operateur))
                .andExpect(jsonPath("$.notifications[0].referenceId").value(id));
        mvc.perform(get("/api/notifications?filtre=urgences&nonLues=true").header("Authorization", medecin))
                .andExpect(jsonPath("$.notifications.length()").value(0));
        // Ambulance : étapes dans l'ordre, service obligatoire, patient prévenu.
        mvc.perform(post("/api/urgences/" + id + "/ambulance").header("Authorization", operateur)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"etape\":\"sur_place\"}"))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/urgences/" + id + "/ambulance").header("Authorization", operateur)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"etape\":\"engagee\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/urgences/" + id + "/ambulance").header("Authorization", operateur)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"etape\":\"engagee\",\"service\":\"SAMU Kinshasa\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alerte.statut").value("prise_en_charge"))
                .andExpect(jsonPath("$.alerte.prisEnChargeParRole").value("urgentiste"))
                .andExpect(jsonPath("$.alerte.ambulance.etape").value("engagee"));
        mvc.perform(get("/api/notifications?filtre=urgences").header("Authorization", patient))
                .andExpect(jsonPath("$.notifications[0].titre").value("Ambulance en route"));
        mvc.perform(post("/api/urgences/" + id + "/cloture").header("Authorization", operateur)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"note\":\"Fin\"}"))
                .andExpect(status().isConflict());
        // Appel depuis l'alerte : le patient est appelé, l'appel manqué est tracé dans le fil.
        long appel = corps(mvc.perform(post("/api/appels").header("Authorization", operateur)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"alerteId\":" + id + ",\"type\":\"audio\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.appel.alerteId").value(id))).get("appel").get("id").asLong();
        mvc.perform(post("/api/appels/" + appel + "/fin").header("Authorization", operateur))
                .andExpect(jsonPath("$.statut").value("annule"));
        mvc.perform(get("/api/notifications?filtre=urgences").header("Authorization", patient))
                .andExpect(jsonPath("$.notifications[0].type").value("APPEL_URG"));
        JsonNode fil = corps(mvc.perform(get("/api/urgences/" + id).header("Authorization", patient)));
        org.junit.jupiter.api.Assertions.assertTrue(fil.get("messages").toString().contains("Appel audio sans réponse"), fil.toString());
        for (String etape : new String[]{"sur_place", "transport", "arrivee"})
            mvc.perform(post("/api/urgences/" + id + "/ambulance").header("Authorization", operateur)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"etape\":\"" + etape + "\",\"destination\":\"Hôpital du Cinquantenaire\"}"))
                    .andExpect(status().isOk());
        mvc.perform(post("/api/urgences/" + id + "/cloture").header("Authorization", operateur)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/urgences/" + id + "/cloture").header("Authorization", operateur)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"note\":\"Admis aux urgences.\"}"))
                .andExpect(jsonPath("$.alerte.statut").value("cloturee"));
        mvc.perform(put("/api/urgences/garde").header("Authorization", operateur)
                .contentType(MediaType.APPLICATION_JSON).content("{\"enGarde\":false}"));
        // Sans opérateur en garde : l'équipe médicale est alertée immédiatement.
        long sansGarde = corps(mvc.perform(post("/api/urgences").header("Authorization", patient)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"situation\":\"Chute\",\"adresse\":\"Lemba\",\"telephone\":\"+243810000009\"}"))).get("alerte").get("id").asLong();
        mvc.perform(get("/api/notifications?filtre=urgences&nonLues=true").header("Authorization", medecin))
                .andExpect(jsonPath("$.notifications[0].referenceId").value(sansGarde));
        mvc.perform(post("/api/urgences/" + sansGarde + "/cloture").header("Authorization", patient)
                .contentType(MediaType.APPLICATION_JSON).content("{}"));
    }

    @Test
    void sessionParCookieHttpOnlyEtProtectionCsrf() throws Exception {
        var rep = mvc.perform(post("/api/auth/demo/patient")).andExpect(status().isOk()).andReturn().getResponse();
        String setCookie = rep.getHeader("Set-Cookie");
        org.junit.jupiter.api.Assertions.assertTrue(setCookie != null && setCookie.contains("HttpOnly") && setCookie.contains("SameSite=Lax"), setCookie);
        Cookie cookie = new Cookie("dx_session", json.readTree(rep.getContentAsString(java.nio.charset.StandardCharsets.UTF_8)).get("jeton").asText());
        mvc.perform(get("/api/auth/moi").cookie(cookie)).andExpect(status().isOk());
        mvc.perform(put("/api/compte").cookie(cookie).contentType(MediaType.APPLICATION_JSON).content("{\"telephone\":\"+243810000001\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/compte").cookie(cookie).header("X-Requested-With", "DocteurX")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"telephone\":\"+243810000001\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void connexionBloqueeApresCinqEchecsEtInscriptionSansCgu() throws Exception {
        mvc.perform(post("/api/auth/inscription").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nom\":\"Sans Cgu\",\"email\":\"sanscgu@test.cd\",\"motDePasse\":\"motdepasse1\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/inscription").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nom\":\"Bloque\",\"email\":\"bloque@test.cd\",\"motDePasse\":\"motdepasse1\",\"cgu\":true,\"dateNaissance\":\"1990-01-01\",\"sexe\":\"F\"}"))
                .andExpect(status().isCreated());
        for (int i = 0; i < 5; i++)
            mvc.perform(post("/api/auth/connexion").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"bloque@test.cd\",\"motDePasse\":\"faux" + i + "\"}"))
                    .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/connexion").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"bloque@test.cd\",\"motDePasse\":\"motdepasse1\"}"))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void consentementExigeAvantLePreDiagnostic() throws Exception {
        String nouveau = "Bearer " + corps(mvc.perform(post("/api/auth/inscription").contentType(MediaType.APPLICATION_JSON)
                .content("{\"nom\":\"Sans Accord\",\"email\":\"sansaccord@test.cd\",\"motDePasse\":\"motdepasse1\",\"cgu\":true,\"dateNaissance\":\"1990-01-01\",\"sexe\":\"F\"}")))
                .get("jeton").asText();
        String corps = "{\"specialite\":\"Dermatologie\",\"motif\":\"Éruption\",\"medicaments\":[\"Crème\"]}";
        mvc.perform(post("/api/ordonnances").header("Authorization", nouveau).contentType(MediaType.APPLICATION_JSON).content(corps))
                .andExpect(status().isPreconditionRequired());
        mvc.perform(post("/api/compte/consentement").header("Authorization", nouveau))
                .andExpect(jsonPath("$.consentementVersion").value("2026-11"));
        mvc.perform(post("/api/ordonnances").header("Authorization", nouveau).contentType(MediaType.APPLICATION_JSON).content(corps))
                .andExpect(status().isCreated());
    }

    @Test
    void adminCreeUnOperateurSuspendEtTraceDansLeJournal() throws Exception {
        String admin = jeton("admin");
        JsonNode cree = corps(mvc.perform(post("/api/admin/utilisateurs").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nom\":\"Opératrice Test\",\"email\":\"operatrice@test.cd\",\"role\":\"urgentiste\",\"telephone\":\"+243810003333\"}"))
                .andExpect(status().isCreated()));
        long id = cree.get("utilisateur").get("id").asLong();
        String temporaire = cree.get("motDePasseTemporaire").asText();
        mvc.perform(post("/api/auth/connexion").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"operatrice@test.cd\",\"motDePasse\":\"" + temporaire + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.utilisateur.doitChangerMotDePasse").value(true));
        mvc.perform(post("/api/admin/utilisateurs/" + id + "/suspension").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motif\":\"Fin de contrat\"}"))
                .andExpect(jsonPath("$.statut").value("suspendu"));
        mvc.perform(post("/api/auth/connexion").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"operatrice@test.cd\",\"motDePasse\":\"" + temporaire + "\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/journal?action=compte_suspendu").header("Authorization", admin))
                .andExpect(jsonPath("$[0].cibleId").value(id));
        mvc.perform(get("/api/admin/journal.csv").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("journal-audit-")));
        mvc.perform(get("/api/admin/journal").header("Authorization", jeton("urgentiste")))
                .andExpect(status().isForbidden());
    }

    /* ───────── v4.4 : pharmacie, ordonnance, paiement Mobile Money, remise ───────── */

    @Test
    void controleurValideLesComptesProsSansAccesAdministration() throws Exception {
        String controleur = jeton("controleur");
        String[] med = inscrireMedecin("ctl1", "CNOM-CTL-0001").split("\\|");
        mvc.perform(get("/api/admin/comptes?statut=en_attente").header("Authorization", controleur)).andExpect(status().isOk());
        mvc.perform(post("/api/admin/comptes/" + med[0] + "/approbation").header("Authorization", controleur))
                .andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("actif"));
        // Pas d'accès à l'administration de la plateforme
        mvc.perform(get("/api/admin/utilisateurs").header("Authorization", controleur)).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/journal").header("Authorization", controleur)).andExpect(status().isForbidden());
        // Inscription publique impossible ; création par un administrateur
        mvc.perform(post("/api/auth/inscription").contentType(MediaType.APPLICATION_JSON)
                .content("{\"nom\":\"Faux Controleur\",\"email\":\"faux.ctl@test.cd\",\"motDePasse\":\"motdepasse1\",\"cgu\":true,\"role\":\"controleur\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/utilisateurs").header("Authorization", jeton("admin")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"controleur\",\"nom\":\"Agent ONC\",\"email\":\"agent.onc@test.cd\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.utilisateur.role").value("controleur"));
    }

    @Test
    void pharmacienGereCategoriesProduitsStockEtJournal() throws Exception {
        String ph = jeton("pharmacien");
        long cat = corps(mvc.perform(post("/api/officine/categories").header("Authorization", ph).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nom\":\"Soins bébé CI\"}")).andExpect(status().isCreated())).get("id").asLong();
        long prod = corps(mvc.perform(post("/api/officine/produits").header("Authorization", ph).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nom\":\"Talc bébé CI\",\"categorie\":\"soins bébé ci\",\"prix\":3000,\"stock\":10}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.categorie").value("Soins bébé CI"))).get("id").asLong();
        String mvt = "/api/officine/stock/" + prod + "/mouvements";
        mvc.perform(post(mvt).header("Authorization", ph).contentType(MediaType.APPLICATION_JSON).content("{\"type\":\"entree\",\"quantite\":5}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.stock").value(15));
        mvc.perform(post(mvt).header("Authorization", ph).contentType(MediaType.APPLICATION_JSON).content("{\"type\":\"sortie\",\"quantite\":2}"))
                .andExpect(status().isBadRequest());   // motif obligatoire
        mvc.perform(post(mvt).header("Authorization", ph).contentType(MediaType.APPLICATION_JSON).content("{\"type\":\"sortie\",\"quantite\":2,\"motif\":\"Périmé\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.stock").value(13));
        mvc.perform(post(mvt).header("Authorization", ph).contentType(MediaType.APPLICATION_JSON).content("{\"type\":\"inventaire\",\"quantite\":11}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.stock").value(11));
        mvc.perform(get("/api/officine/mouvements?medicamentId=" + prod).header("Authorization", ph))
                .andExpect(jsonPath("$.length()").value(4)).andExpect(jsonPath("$[0].type").value("inventaire"));
        // Catégorie utilisée : suppression refusée ; renommage suivi par le produit
        mvc.perform(delete("/api/officine/categories/" + cat).header("Authorization", ph)).andExpect(status().isConflict());
        mvc.perform(put("/api/officine/categories/" + cat).header("Authorization", ph).contentType(MediaType.APPLICATION_JSON).content("{\"nom\":\"Bébé CI\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/officine/produits").header("Authorization", ph)).andExpect(texte(org.hamcrest.Matchers.containsString("Bébé CI")));
        // Les patients voient le produit ; l'autre pharmacie ne le voit pas dans son stock
        mvc.perform(get("/api/medicaments").header("Authorization", jeton("patient"))).andExpect(texte(org.hamcrest.Matchers.containsString("Talc bébé CI")));
        String autre = "Bearer " + corps(mvc.perform(post("/api/auth/connexion").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"pharmacien@docteurx.cd\",\"motDePasse\":\"docteurx2026\"}"))).get("jeton").asText();
        mvc.perform(get("/api/officine/stock").header("Authorization", autre)).andExpect(texte(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Talc bébé CI"))));
        mvc.perform(post(mvt).header("Authorization", autre).contentType(MediaType.APPLICATION_JSON).content("{\"type\":\"entree\",\"quantite\":1}"))
                .andExpect(status().isNotFound());
        // Journal de la pharmacie et suppression (jamais vendu : supprimé)
        mvc.perform(get("/api/officine/journal").header("Authorization", ph)).andExpect(texte(org.hamcrest.Matchers.containsString("Talc bébé CI")));
        mvc.perform(delete("/api/officine/produits/" + prod).header("Authorization", ph)).andExpect(jsonPath("$.resultat").value("supprime"));
        mvc.perform(delete("/api/officine/categories/" + cat).header("Authorization", ph)).andExpect(status().isNoContent());
    }

    @Test
    void ageEtSexeSurLOrdonnanceEtPiecesJointesEnTeleconsultation() throws Exception {
        // Sans date de naissance ni sexe : l'inscription patient est refusée
        mvc.perform(post("/api/auth/inscription").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nom\":\"Sans Age\",\"email\":\"sansage@test.cd\",\"motDePasse\":\"motdepasse1\",\"cgu\":true}"))
                .andExpect(status().isBadRequest());
        String patient = jeton("patient");
        String o = mvc.perform(post("/api/ordonnances").header("Authorization", patient).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"specialite\":\"Médecine générale\",\"motif\":\"Toux\",\"orientation\":\"ordonnance\",\"medicaments\":[\"Paracétamol 500 mg\"]}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        var ord = json.readTree(o);
        org.junit.jupiter.api.Assertions.assertTrue(ord.get("patientAge").asText().endsWith("ans"));
        org.junit.jupiter.api.Assertions.assertEquals("M", ord.get("patientSexe").asText());

        // Pièce jointe : photo PNG dans la conversation, lisible par les deux participants seulement
        long conv = consultation(patient, jeton("medecin"));
        String png = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==";
        long msg = corps(mvc.perform(post("/api/conversations/" + conv + "/fichiers").header("Authorization", patient)
                .contentType(MediaType.APPLICATION_JSON).content("{\"nom\":\"lesion.png\",\"type\":\"image/png\",\"donnees\":\"" + png + "\",\"texte\":\"Voici la lésion\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.fichier.nom").value("lesion.png"))).get("id").asLong();
        mvc.perform(get("/api/conversations/" + conv + "/messages/" + msg + "/fichier").header("Authorization", patient))
                .andExpect(status().isOk()).andExpect(header().string("Content-Type", "image/png"));
        mvc.perform(post("/api/conversations/" + conv + "/fichiers").header("Authorization", patient).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nom\":\"faux.pdf\",\"type\":\"application/pdf\",\"donnees\":\"" + png + "\"}"))
                .andExpect(status().isBadRequest());   // contenu ≠ type annoncé
        String autre = "Bearer " + corps(mvc.perform(post("/api/auth/inscription").contentType(MediaType.APPLICATION_JSON)
                .content("{\"nom\":\"Voisin\",\"email\":\"voisin@test.cd\",\"motDePasse\":\"motdepasse1\",\"cgu\":true,\"dateNaissance\":\"1985-02-02\",\"sexe\":\"M\"}")))
                .get("jeton").asText();
        mvc.perform(get("/api/conversations/" + conv + "/messages/" + msg + "/fichier").header("Authorization", autre))
                .andExpect(status().isNotFound());
        // Statut réel des médecins exposé aux patients
        mvc.perform(get("/api/medecins").header("Authorization", patient)).andExpect(jsonPath("$[0].statut").exists());
    }

    @Test
    void specialiteEtrangereCommandableSurImportation() throws Exception {
        String patient = jeton("patient");
        // Démonstration : l'apixaban (Eliquis) n'est pas disponible au pays, PharmaCongo l'importe sous 14 jours
        var cat = json.readTree(mvc.perform(get("/api/medicaments").header("Authorization", patient)).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
        JsonNode apixaban = null;
        for (JsonNode m : cat) if (m.get("nom").asText().startsWith("Apixaban")) apixaban = m;
        org.junit.jupiter.api.Assertions.assertNotNull(apixaban);
        org.junit.jupiter.api.Assertions.assertFalse(apixaban.get("enStock").asBoolean());
        org.junit.jupiter.api.Assertions.assertEquals(14, apixaban.get("importJours").asInt());
        mvc.perform(post("/api/commandes/devis").header("Authorization", patient).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lignes\":[{\"medicamentId\":" + apixaban.get("id").asLong() + ",\"quantite\":1}]}"))
                .andExpect(jsonPath("$[0].complet").value(true)).andExpect(jsonPath("$[0].importJours").value(14));
    }

    @Test
    void chaqueRoleAUnCompteDeDemonstration() throws Exception {
        for (String role : new String[] { "patient", "medecin", "urgentiste", "pharmacien", "admin", "controleur" }) {
            String rep = mvc.perform(post("/api/auth/demo/" + role)).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
            var u = json.readTree(rep).get("utilisateur");
            org.junit.jupiter.api.Assertions.assertEquals(role, u.get("role").asText());
            org.junit.jupiter.api.Assertions.assertEquals(role + ":actif", role + ":" + u.get("statut").asText());
        }
        // Le pharmacien de démonstration a bien son officine, visible des patients
        String ph = jeton("pharmacien");
        mvc.perform(get("/api/officine").header("Authorization", ph)).andExpect(status().isOk())
                .andExpect(jsonPath("$.nom").value("PharmaCongo Gombe"))
                .andExpect(jsonPath("$.visible").value(true));
    }

    @Test
    void commandePharmacieOrdonnancePaiementEtRemise() throws Exception {
        String patient = jeton("patient");
        String pharmacien = jeton("pharmacien");
        // Ordonnance validée par le médecin : elle reçoit un code de vérification.
        long ordo = corps(mvc.perform(post("/api/ordonnances").header("Authorization", patient)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"specialite\":\"Médecine générale\",\"motif\":\"Angine\",\"medicaments\":[\"Amoxicilline 500 mg\"]}"))).get("id").asLong();
        JsonNode validee = corps(mvc.perform(post("/api/ordonnances/" + ordo + "/validation").header("Authorization", jeton("medecin"))));
        String code = validee.get("codeVerification").asText();
        JsonNode catalogue = corps(mvc.perform(get("/api/medicaments").header("Authorization", patient)));
        long amox = 0, para = 0;
        for (JsonNode m : catalogue) {
            if (m.get("nom").asText().startsWith("Amoxicilline 500")) amox = m.get("id").asLong();
            if (m.get("nom").asText().startsWith("Paracétamol")) para = m.get("id").asLong();
        }
        String lignes = "[{\"medicamentId\":" + para + ",\"quantite\":2},{\"medicamentId\":" + amox + ",\"quantite\":1}]";
        JsonNode devis = corps(mvc.perform(post("/api/commandes/devis").header("Authorization", patient)
                .contentType(MediaType.APPLICATION_JSON).content("{\"lignes\":" + lignes + "}")).andExpect(status().isOk()));
        // La moins chère arrive en premier : PharmaCongo Gombe, l'officine du pharmacien de démonstration.
        long gombe = devis.get(0).get("officineId").asLong();
        org.junit.jupiter.api.Assertions.assertEquals("PharmaCongo Gombe", devis.get(0).get("nom").asText());
        String commande = "{\"officineId\":" + gombe + ",\"lignes\":" + lignes + ",\"mode\":\"retrait\",\"modePaiement\":\"mobile_money\"";
        mvc.perform(post("/api/commandes").header("Authorization", patient).contentType(MediaType.APPLICATION_JSON).content(commande + "}"))
                .andExpect(status().isBadRequest());
        JsonNode c = corps(mvc.perform(post("/api/commandes").header("Authorization", patient)
                        .contentType(MediaType.APPLICATION_JSON).content(commande + ",\"ordonnanceId\":" + ordo + "}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value("a_confirmer")));
        long id = c.get("id").asLong();
        String codeRemise = c.get("codeRemise").asText();
        mvc.perform(get("/api/officine/ordonnances/" + code).header("Authorization", pharmacien))
                .andExpect(jsonPath("$.valable").value(true));
        mvc.perform(post("/api/officine/commandes/" + id + "/acceptation").header("Authorization", pharmacien))
                .andExpect(jsonPath("$.statut").value("a_payer"));
        long paiement = corps(mvc.perform(post("/api/commandes/" + id + "/paiements").header("Authorization", patient)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"operateur\":\"mpesa\",\"telephone\":\"+243810000001\"}"))
                .andExpect(status().isCreated())).get("id").asLong();
        mvc.perform(post("/api/paiements/" + paiement + "/simulation").header("Authorization", patient)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"accepte\":true}"))
                .andExpect(jsonPath("$.statut").value("reussi"));
        mvc.perform(post("/api/officine/commandes/" + id + "/expedition").header("Authorization", pharmacien))
                .andExpect(jsonPath("$.statut").value("prete"));
        mvc.perform(post("/api/officine/commandes/" + id + "/remise").header("Authorization", pharmacien)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"" + ("0000".equals(codeRemise) ? "1111" : "0000") + "\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/officine/commandes/" + id + "/remise").header("Authorization", pharmacien)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"" + codeRemise + "\"}"))
                .andExpect(jsonPath("$.statut").value("retiree"));
        // L'ordonnance a été délivrée : elle ne sert pas une seconde fois.
        mvc.perform(post("/api/commandes").header("Authorization", patient).contentType(MediaType.APPLICATION_JSON)
                        .content(commande + ",\"ordonnanceId\":" + ordo + "}"))
                .andExpect(status().isConflict());
    }

    /* ───────── v4.5.0 : demandes de consultation, dossier complet, e-mails ───────── */

    @Test
    void lePremierMedecinQuiAccepteObtientLaConsultation() throws Exception {
        String patient = jeton("patient");
        String admin = jeton("admin");
        String[] a = inscrireMedecin("course-a", "CNOM/KIN-4510").split("\\|");
        String[] b = inscrireMedecin("course-b", "CNOM/KIN-4511").split("\\|");
        mvc.perform(post("/api/admin/comptes/" + a[0] + "/approbation").header("Authorization", admin)).andExpect(status().isOk());
        mvc.perform(post("/api/admin/comptes/" + b[0] + "/approbation").header("Authorization", admin)).andExpect(status().isOk());
        for (JsonNode d : corps(mvc.perform(get("/api/demandes/miennes").header("Authorization", patient))))
            if ("en_attente".equals(d.get("statut").asText()))
                mvc.perform(post("/api/demandes/" + d.get("id").asLong() + "/annulation").header("Authorization", patient));

        // Le patient ne choisit plus son médecin
        long fiche = json.readTree(mvc.perform(get("/api/medecins").header("Authorization", patient))
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8)).get(0).get("id").asLong();
        String nouveau = "Bearer " + corps(mvc.perform(post("/api/auth/inscription").contentType(MediaType.APPLICATION_JSON)
                .content("{\"nom\":\"Sans Choix\",\"email\":\"sanschoix@test.cd\",\"motDePasse\":\"motdepasse1\",\"cgu\":true,\"dateNaissance\":\"1990-01-01\",\"sexe\":\"F\"}")))
                .get("jeton").asText();
        mvc.perform(post("/api/conversations").header("Authorization", nouveau).contentType(MediaType.APPLICATION_JSON)
                .content("{\"medecinId\":" + fiche + "}")).andExpect(status().isConflict());

        // Demande de pédiatrie : les deux pédiatres la voient (âge et sexe, pas le nom)
        long d = corps(mvc.perform(post("/api/demandes").header("Authorization", patient).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"specialite\":\"Pédiatrie\",\"motif\":\"Fièvre depuis deux jours\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.statut").value("en_attente"))).get("id").asLong();
        mvc.perform(post("/api/demandes").header("Authorization", patient).contentType(MediaType.APPLICATION_JSON)
                .content("{\"motif\":\"Une deuxième demande\"}")).andExpect(status().isConflict());
        mvc.perform(get("/api/demandes/en-attente").header("Authorization", a[1]))
                .andExpect(jsonPath("$[?(@.id == " + d + ")].patientSexe").value(org.hamcrest.Matchers.contains("M")))
                .andExpect(jsonPath("$[?(@.id == " + d + ")].patient").isEmpty());
        mvc.perform(get("/api/notifications/resume").header("Authorization", b[1]))
                .andExpect(jsonPath("$.demandesEnAttente").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));

        // A accepte : B ne peut plus
        long conv = corps(mvc.perform(post("/api/demandes/" + d + "/acceptation").header("Authorization", a[1]))
                .andExpect(status().isOk()).andExpect(jsonPath("$.patient").value("Didier Muamba"))).get("conversationId").asLong();
        mvc.perform(post("/api/demandes/" + d + "/acceptation").header("Authorization", b[1]))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.erreur").value("Un autre médecin a déjà pris en charge cette demande."));
        mvc.perform(get("/api/demandes/en-attente").header("Authorization", b[1]))
                .andExpect(jsonPath("$[?(@.id == " + d + ")]").isEmpty());
        mvc.perform(get("/api/conversations/" + conv + "/dossier").header("Authorization", b[1])).andExpect(status().isNotFound());
        mvc.perform(get("/api/demandes/miennes").header("Authorization", patient))
                .andExpect(jsonPath("$[0].statut").value("acceptee"))
                .andExpect(jsonPath("$[0].conversationId").value(conv));
        mvc.perform(get("/api/conversations/" + conv + "/messages").header("Authorization", patient))
                .andExpect(jsonPath("$[?(@.genre == 'systeme')]").isNotEmpty())
                .andExpect(jsonPath("$[?(@.contenu == 'Fièvre depuis deux jours')]").isNotEmpty());

        // Annulation : plus acceptable
        long d2 = corps(mvc.perform(post("/api/demandes").header("Authorization", patient).contentType(MediaType.APPLICATION_JSON)
                .content("{\"motif\":\"Demande annulée ensuite\"}"))).get("id").asLong();
        mvc.perform(post("/api/demandes/" + d2 + "/annulation").header("Authorization", patient))
                .andExpect(jsonPath("$.statut").value("annulee"));
        mvc.perform(post("/api/demandes/" + d2 + "/acceptation").header("Authorization", b[1])).andExpect(status().isConflict());
    }

    @Test
    void leMedecinVoitLeDossierCompletAvecLesPhotosDesConsultationsPrecedentes() throws Exception {
        String patient = jeton("patient");
        String admin = jeton("admin");
        String[] a = inscrireMedecin("dossier-a", "CNOM/KIN-4520").split("\\|");
        mvc.perform(post("/api/admin/comptes/" + a[0] + "/approbation").header("Authorization", admin)).andExpect(status().isOk());
        String png = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==";

        // 1re consultation avec le médecin de démonstration : photo partagée
        long conv1 = consultation(patient, jeton("medecin"));
        long photo = corps(mvc.perform(post("/api/conversations/" + conv1 + "/fichiers").header("Authorization", patient)
                .contentType(MediaType.APPLICATION_JSON).content("{\"nom\":\"eruption.png\",\"type\":\"image/png\",\"donnees\":\"" + png + "\"}"))
                .andExpect(status().isCreated())).get("id").asLong();

        // 2e consultation avec un autre médecin : dossier complet
        long conv2 = consultation(patient, a[1]);
        mvc.perform(get("/api/conversations/" + conv2 + "/dossier").header("Authorization", a[1]))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.patient.nom").value("Didier Muamba"))
                .andExpect(jsonPath("$.patient.sexe").value("M"))
                .andExpect(jsonPath("$.patient.age").value(org.hamcrest.Matchers.endsWith("ans")))
                .andExpect(jsonPath("$.patient.dateNaissance").value("1994-03-12"))
                .andExpect(jsonPath("$.demande.motif").value("Consultation de test"))
                .andExpect(jsonPath("$.fichiers[?(@.messageId == " + photo + ")].courante").value(org.hamcrest.Matchers.contains(false)))
                .andExpect(jsonPath("$.consultations.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(2)));
        mvc.perform(get("/api/conversations/" + conv2 + "/dossier/fichiers/" + photo).header("Authorization", a[1]))
                .andExpect(status().isOk()).andExpect(header().string("Content-Type", "image/png"));
        // Pas d'accès direct à la conversation d'un confrère, ni au dossier pour le patient
        mvc.perform(get("/api/conversations/" + conv1 + "/messages/" + photo + "/fichier").header("Authorization", a[1]))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/conversations/" + conv2 + "/dossier").header("Authorization", patient)).andExpect(status().isForbidden());
        // Consultation du dossier tracée
        mvc.perform(get("/api/admin/journal?action=dossier_consulte").header("Authorization", admin)).andExpect(status().isOk());
    }

    @Test
    void preferenceDesNotificationsParEmail() throws Exception {
        String patient = jeton("patient");
        mvc.perform(get("/api/auth/moi").header("Authorization", patient)).andExpect(jsonPath("$.notificationsEmail").value(true));
        mvc.perform(put("/api/compte/preferences").header("Authorization", patient).contentType(MediaType.APPLICATION_JSON)
                .content("{\"notificationsEmail\":false}")).andExpect(jsonPath("$.notificationsEmail").value(false));
        mvc.perform(put("/api/compte/preferences").header("Authorization", patient).contentType(MediaType.APPLICATION_JSON)
                .content("{\"notificationsEmail\":true}")).andExpect(jsonPath("$.notificationsEmail").value(true));
        mvc.perform(get("/api/admin/emails").header("Authorization", jeton("admin")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.fournisseur").value("journal"));
        mvc.perform(get("/api/admin/emails").header("Authorization", patient)).andExpect(status().isForbidden());
    }
}
