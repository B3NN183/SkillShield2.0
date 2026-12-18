package de.skillshield.io.bild;

import java.util.List;

/**
 * Der Abgleich der geladenen Sprachmodelle (datei-import-screenshots N-15 Nr. 4, D-7, AK-32): Tesseract meldet beim
 * Initialisieren mit {@code deu+eng} auch dann 0, wenn ein Modell fehlt (gemessen: es laedt dann nur das andere). Darum
 * muss die Liste der wirklich geladenen Sprachen genau {@code deu} und {@code eng} sein. Rein, ohne Bibliothek.
 * Grenzen: G-107 (nur diese beiden Sprachen, nur lateinische Schrift) und G-114 (das Ergebnis haengt von den Modellen
 * ab).
 */
final class SprachPruefung {

    /** Wert fuer {@code deu} in der Zahl von M-25. */
    static final int DEU = 1;
    /** Wert fuer {@code eng} in der Zahl von M-25. */
    static final int ENG = 2;
    /** Wert fuer beide Sprachen in der Zahl von M-25. */
    static final int BEIDE = DEU | ENG;

    private static final String NAME_DEU = "deu";
    private static final String NAME_ENG = "eng";
    private static final int ERWARTETE_ANZAHL = 2;

    private SprachPruefung() { }

    /**
     * Prueft die geladenen Sprachen.
     *
     * @param geladen die Namen der geladenen Sprachen, in beliebiger Reihenfolge
     * @return 0, wenn es genau {@code deu} und {@code eng} sind (je einmal); sonst die fehlenden Sprachen als
     *         {@link #DEU}, {@link #ENG} oder {@link #BEIDE}. Sind beide da, aber zusaetzliche oder doppelte Eintraege
     *         (zum Beispiel {@code osd}), ist der Zustand unklar: {@link #BEIDE}
     */
    static int fehlende(List<String> geladen) {
        int fehlend = 0;
        if (!geladen.contains(NAME_DEU)) {
            fehlend |= DEU;
        }
        if (!geladen.contains(NAME_ENG)) {
            fehlend |= ENG;
        }
        if (fehlend == 0 && geladen.size() != ERWARTETE_ANZAHL) {
            return BEIDE;
        }
        return fehlend;
    }
}
