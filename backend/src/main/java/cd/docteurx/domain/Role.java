package cd.docteurx.domain;

/**
 * Rôle d'un compte. Le code est la valeur échangée avec le frontend.
 * URGENTISTE : opérateur de régulation (pas forcément médecin) qui coordonne la prise en charge des urgences.
 * PHARMACIEN : titulaire d'une officine, vérifié par l'administration (numéro d'Ordre des pharmaciens).
 * CONTROLEUR : agent de l'autorité de contrôle (agence gouvernementale) qui vérifie les numéros d'Ordre
 *              des médecins et des pharmaciens et valide leurs comptes ; distinct de l'administrateur de la plateforme.
 */
public enum Role {
    PATIENT("patient"), MEDECIN("medecin"), ADMIN("admin"), URGENTISTE("urgentiste"), PHARMACIEN("pharmacien"), CONTROLEUR("controleur");

    private final String code;
    Role(String code) { this.code = code; }
    public String code() { return code; }

    public static Role depuisCode(String code) {
        for (Role r : values()) if (r.code.equalsIgnoreCase(code)) return r;
        throw new IllegalArgumentException("Rôle inconnu : " + code);
    }
}
