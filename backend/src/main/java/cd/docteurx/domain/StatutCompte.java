package cd.docteurx.domain;

/**
 * État d'un compte. Patients et administrateurs sont actifs dès la création ;
 * un médecin reste EN_ATTENTE tant qu'un administrateur n'a pas vérifié son numéro d'Ordre.
 */
public enum StatutCompte {
    ACTIF("actif"), EN_ATTENTE("en_attente"), REFUSE("refuse"), SUSPENDU("suspendu");

    private final String code;
    StatutCompte(String code) { this.code = code; }
    public String code() { return code; }

    public static StatutCompte depuisCode(String code) {
        for (StatutCompte s : values()) if (s.code.equalsIgnoreCase(code)) return s;
        throw new IllegalArgumentException("Statut de compte inconnu : " + code);
    }
}
