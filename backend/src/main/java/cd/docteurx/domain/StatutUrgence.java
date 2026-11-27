package cd.docteurx.domain;

public enum StatutUrgence {
    OUVERTE("ouverte"), PRISE_EN_CHARGE("prise_en_charge"), CLOTUREE("cloturee");

    private final String code;
    StatutUrgence(String code) { this.code = code; }
    public String code() { return code; }
}
