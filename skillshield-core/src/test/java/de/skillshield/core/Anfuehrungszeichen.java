package de.skillshield.core;

/**
 * Gemeinsame Quelle der dreizehn Anfuehrungszeichen-Arten der Grenzlast von {@code PathRecognizerUnixTest} und
 * {@code LaufzeitUnterLastTest} (einsatzreife T-3). Nicht-ASCII-Zeichen stehen nur als Escapes; die Texte sind
 * synthetisch.
 */
public final class Anfuehrungszeichen {

    /**
     * Die Codepunkte der dreizehn Arten in dieser Reihenfolge: {@code "}, U+201C, U+201D, U+201E, U+00AB, U+00BB,
     * {@code '}, U+2018, U+2019, U+201A, U+2039, U+203A und der Gravis. Sie stehen als Zahlen im Quelltext, der damit
     * nur aus ASCII besteht.
     */
    private static final int[] CODEPUNKTE = {0x22, 0x201C, 0x201D, 0x201E, 0xAB, 0xBB, 0x27, 0x2018, 0x2019, 0x201A,
        0x2039, 0x203A, 0x60};

    /** Die dreizehn Arten: gerade und typografische doppelte und einfache, Guillemets, Gravis. */
    public static final String[] ZEICHEN = zeichen();

    /**
     * Zahl der Funde von {@code PathRecognizer} und {@code TextScanner.standard()} im Text aus
     * {@link #gemischt(int)} mit 40 000 Wiederholungen (gemessen am Bestand, ohne Aenderung durch T-3).
     */
    public static final int FUNDE_BEI_40_000 = 240_007;

    private Anfuehrungszeichen() {
    }

    private static String[] zeichen() {
        String[] z = new String[CODEPUNKTE.length];
        for (int i = 0; i < z.length; i++) {
            z[i] = new String(Character.toChars(CODEPUNKTE[i]));
        }
        return z;
    }

    /** Eine Einheit: jedes Zeichen mit {@code /a/b c } dahinter (91 Zeichen). */
    public static String einheit() {
        StringBuilder sb = new StringBuilder();
        for (String q : ZEICHEN) {
            sb.append(q).append("/a/b c ");
        }
        return sb.toString();
    }

    /** Die Einheit {@code wiederholungen}-mal. */
    public static String gemischt(int wiederholungen) {
        return einheit().repeat(wiederholungen);
    }
}
