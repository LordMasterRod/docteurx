package cd.docteurx.domain;

import java.util.List;

/** Spécialités proposées sur la plateforme (mêmes libellés que la page Consultation). */
public final class Specialites {
    private Specialites() { }

    public static final List<String> LISTE = List.of(
            "Médecine générale", "Pédiatrie", "Gynécologie", "Cardiologie", "Dermatologie",
            "Neurologie", "Ophtalmologie", "ORL", "Psychiatrie", "Chirurgie générale",
            "Gastro-entérologie", "Médecine interne");

    public static boolean valide(String s) { return s != null && LISTE.contains(s); }
}
