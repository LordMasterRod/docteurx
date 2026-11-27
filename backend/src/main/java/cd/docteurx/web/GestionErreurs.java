package cd.docteurx.web;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import java.util.Map;

/** Transforme toutes les erreurs de l'API en JSON lisible par le frontend. */
@RestControllerAdvice
public class GestionErreurs {

    private static final Logger LOG = LoggerFactory.getLogger(GestionErreurs.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<Map<String, String>> metier(ApiException e) {
        return ResponseEntity.status(e.getStatut()).body(Map.of("erreur", e.getMessage()));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, IllegalArgumentException.class})
    public ResponseEntity<Map<String, String>> requete(Exception e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("erreur", "Requête invalide : vérifiez les données envoyées."));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, String>> inattendue(Exception e) {
        // Navigateur fermé pendant un flux temps réel : rien à répondre, rien d'anormal.
        if (clientParti(e)) {
            LOG.debug("Client déconnecté : {}", e.getMessage());
            return null;
        }
        // Erreurs standard de Spring MVC (404 ressource absente, 405 méthode, paramètre manquant…)
        if (e instanceof ErrorResponse er) {
            return ResponseEntity.status(er.getStatusCode())
                    .body(Map.of("erreur", er.getStatusCode().value() == 404 ? "Ressource introuvable." : "Requête refusée."));
        }
        LOG.error("Erreur inattendue", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("erreur", "Erreur interne du serveur."));
    }

    private static boolean clientParti(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            String n = t.getClass().getSimpleName();
            if (n.equals("ClientAbortException") || n.equals("AsyncRequestNotUsableException")
                    || (t instanceof java.io.IOException && t.getMessage() != null
                        && (t.getMessage().contains("Broken pipe") || t.getMessage().contains("Connection reset"))))
                return true;
        }
        return false;
    }
}
