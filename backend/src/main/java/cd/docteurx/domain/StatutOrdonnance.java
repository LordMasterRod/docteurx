package cd.docteurx.domain;

/** Cycle de vie d'une ordonnance proposée par le pré-diagnostic. */
public enum StatutOrdonnance {
    EN_ATTENTE("en_attente"), VALIDEE("validee"), MODIFIEE("modifiee");

    private final String code;
    StatutOrdonnance(String code) { this.code = code; }
    public String code() { return code; }

    public static StatutOrdonnance depuisCode(String code) {
        for (StatutOrdonnance s : values()) if (s.code.equalsIgnoreCase(code)) return s;
        throw new IllegalArgumentException("Statut inconnu : " + code);
    }
}
