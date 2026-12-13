package de.skillshield.io.export;

import java.util.Objects;

/**
 * Eine Ersetzung {@code [start, ende) -> neu} in einem Text (datei-import-stufe1 5.4). In T-2 nur der Datentyp; der
 * Ersetzungsplan folgt mit T-5. {@code toString()} nennt den neuen Text nicht (D-13). Stuetzt sich auf D-4 (eine
 * Ersetzung liegt in einer Einheit) und die Grenzen G-3 (kein Kontext ueber Einheiten) und G-7 (Formatierung bei
 * Funden ueber Abschnitte).
 *
 * @param start Anfang, inklusive, mindestens 0
 * @param ende  Ende, exklusive, nicht kleiner als {@code start}
 * @param neu   der einzusetzende Text
 */
public record Ersetzung(int start, int ende, String neu) {

    public Ersetzung {
        Objects.requireNonNull(neu, "neu");
        if (start < 0 || ende < start) {
            throw new IllegalArgumentException("Ungueltiger Bereich");
        }
    }

    @Override
    public String toString() {
        return "Ersetzung[start=" + start + ", ende=" + ende + ", laenge=" + neu.length() + "]";
    }
}
