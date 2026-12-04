package de.skillshield.vault;

import java.util.List;

/**
 * Ergebnis von {@link Tresor#namen()} (tresor-grundlage T-4, Plan 2.2): die Namen aller Eintraege aufsteigend, leer,
 * wenn {@code ergebnis} nicht {@link TresorErgebnis#OK} ist. Die Liste ist unveraenderlich. {@link #toString()} nennt
 * nur das Ergebnis, nie einen Namen.
 *
 * @param ergebnis Ergebnis des Lesens
 * @param namen    Namen der Eintraege, aufsteigend
 */
public record Namensliste(TresorErgebnis ergebnis, List<String> namen) {

    /** Unveraenderliche Kopie der Namen; {@code null} ist ein Programmfehler. */
    public Namensliste {
        if (ergebnis == null) {
            throw new NullPointerException("ergebnis");
        }
        if (namen == null) {
            throw new NullPointerException("namen");
        }
        namen = List.copyOf(namen);
    }

    @Override
    public String toString() {
        return "Namensliste[" + ergebnis + "]";
    }
}
