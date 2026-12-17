package de.skillshield.io.bild;

/**
 * Die Bereinigung des erkannten Textes eines Bildes (datei-import-screenshots D-9, D-25, AK-19, AK-20, AK-22; Grenzen
 * G-72, G-76). Rein und ohne Bibliothek, zeichenweise und linear (kein regulaerer Ausdruck). Die Regeln sind die der
 * PDF-Bereinigung (datei-import-pdf D-4, Klasse {@code PdfBereinigung}); die Klasse ist eigen, damit die PDF-Ausgaben
 * byte-gleich bleiben (AK-68). Der Text wird nur in diesen Punkten veraendert:
 * <ol>
 * <li>(1) Ligaturen U+FB00 bis U+FB06 werden in ihre Buchstaben aufgeloest (gezaehlt als aufgeloest).</li>
 * <li>(2) Geschuetzte Leerzeichen (U+00A0, U+202F) werden normale Leerzeichen (gezaehlt als aufgeloest).</li>
 * <li>(3) Weiche Trennstriche (U+00AD) und Zeichen ohne Breite (U+200B bis U+200D, U+2060, U+FEFF) werden
 * entfernt (gezaehlt als entfernt).</li>
 * <li>(4) Steuerzeichen ausser Zeilenumbruch und Tabulator (auch das Seitenende U+000C, das Tesseract anhaengen
 * kann), unpaarige Ersatzzeichen und U+FFFD, U+FFFE, U+FFFF werden entfernt (gezaehlt als entfernt).</li>
 * <li>(5) {@code \r\n} und einzelnes {@code \r} werden {@code \n}.</li>
 * </ol>
 * Alles andere (Umlaute, {@code ss}, Eurozeichen, Anfuehrungszeichen, Bindestriche, Tabulatoren) bleibt unveraendert.
 * Anders als bei PDF wird <b>nichts gekuerzt</b>: Leerzeilen am Anfang und Leerraum am Ende bleiben (D-9). Zeilen
 * bleiben, wie die Texterkennung sie liefert; es wird keine Silbentrennung aufgeloest und kein Zeichen korrigiert
 * (D-8, G-72, G-76). Die Zahl der Zeilen mit Trennstrich am Ende zaehlt der Rohtext ({@link #zeilenMitTrennstrich}).
 * Kein Text steht in einer Ausnahme oder einer Textdarstellung.
 */
final class BildBereinigung {

    private static final int ERSTE_LIGATUR = 0xFB00;
    private static final int LETZTE_LIGATUR = 0xFB06;
    private static final int GESCHUETZT = 0xA0;
    private static final int SCHMAL_GESCHUETZT = 0x202F;
    private static final int WEICHER_TRENNSTRICH = 0xAD;
    private static final int OHNE_BREITE_VON = 0x200B;
    private static final int OHNE_BREITE_BIS = 0x200D;
    private static final int WORTVERBINDER = 0x2060;
    private static final int BYTE_ORDER_MARK = 0xFEFF;
    private static final int ERSATZ_BILD = 0xFFFD;
    private static final int KEIN_ZEICHEN_1 = 0xFFFE;
    private static final int KEIN_ZEICHEN_2 = 0xFFFF;
    private static final int TRENNSTRICH_TYP_1 = 0x2010;
    private static final int TRENNSTRICH_TYP_2 = 0x2011;
    private static final int KUERZESTE_ZEILE_MIT_TRENNSTRICH = 2;

    private BildBereinigung() { }

    /** Das Ergebnis; {@code toString} nennt nur Zahlen. */
    record Ergebnis(String text, int aufgeloest, int entfernt) {

        @Override
        public String toString() {
            return "Ergebnis[zeichen=" + text.length() + ", aufgeloest=" + aufgeloest + ", entfernt=" + entfernt + "]";
        }
    }

    private static boolean ligatur(int c) {
        return c >= ERSTE_LIGATUR && c <= LETZTE_LIGATUR;
    }

    private static boolean ohneBreite(int c) {
        return c == WEICHER_TRENNSTRICH || c >= OHNE_BREITE_VON && c <= OHNE_BREITE_BIS || c == WORTVERBINDER
                || c == BYTE_ORDER_MARK;
    }

    /** Ob Punkt (4) das Zeichen entfernt: Steuerzeichen (nicht Umbruch, Tabulator), Ersatz- und Nichtzeichen. */
    private static boolean istSteuerOderUngueltigesZeichen(int c) {
        if (c == '\n' || c == '\t' || c == '\r') {
            return false;
        }
        return Character.getType(c) == Character.CONTROL || c == ERSATZ_BILD || c == KEIN_ZEICHEN_1
                || c == KEIN_ZEICHEN_2 || c >= Character.MIN_SURROGATE && c <= Character.MAX_SURROGATE;
    }

    /** Die Buchstaben einer Ligatur. */
    private static String buchstaben(int c) {
        return switch (c) {
            case 0xFB00 -> "ff";
            case 0xFB01 -> "fi";
            case 0xFB02 -> "fl";
            case 0xFB03 -> "ffi";
            case 0xFB04 -> "ffl";
            default -> "st";
        };
    }

    /**
     * Bereinigt den rohen Text nach den Punkten (1) bis (5); gekuerzt wird nichts.
     *
     * @param roh der Text der Texterkennung
     * @return der bereinigte Text und die Zahl aufgeloester und entfernter Zeichen
     */
    static Ergebnis bereinigen(String roh) {
        StringBuilder b = new StringBuilder(roh.length());
        int aufgeloest = 0;
        int entfernt = 0;
        int n = roh.length();
        for (int i = 0; i < n; ) {
            int c = roh.codePointAt(i);
            i += Character.charCount(c);
            if (c == '\r') {
                if (i < n && roh.charAt(i) == '\n') {
                    continue; // \r\n: das \n folgt
                }
                b.append('\n');
            } else if (c == GESCHUETZT || c == SCHMAL_GESCHUETZT) {
                b.append(' ');
                aufgeloest++;
            } else if (ligatur(c)) {
                b.append(buchstaben(c));
                aufgeloest++;
            } else if (ohneBreite(c) || istSteuerOderUngueltigesZeichen(c)) {
                entfernt++;
            } else {
                b.appendCodePoint(c);
            }
        }
        return new Ergebnis(b.toString(), aufgeloest, entfernt);
    }

    /** Ob der Codepunkt nach der Bereinigung Leerraum ist (auch Zeilenumbruch und Tabulator). */
    static boolean istLeerraum(int c) {
        return Character.isWhitespace(c) || Character.isSpaceChar(c);
    }

    /** Ob die Zeile {@code roh[von, bis)} nach Buchstabe oder Ziffer auf einen Trennstrich endet (D-25). */
    private static boolean endetAufTrennstrich(String roh, int von, int bis) {
        int ende = bis;
        while (ende > von && istLeerraum(roh.codePointBefore(ende))) {
            ende -= Character.charCount(roh.codePointBefore(ende));
        }
        if (ende - von < KUERZESTE_ZEILE_MIT_TRENNSTRICH) {
            return false;
        }
        char letztes = roh.charAt(ende - 1);
        if (letztes != '-' && letztes != TRENNSTRICH_TYP_1 && letztes != TRENNSTRICH_TYP_2
                && letztes != WEICHER_TRENNSTRICH) {
            return false;
        }
        return Character.isLetterOrDigit(roh.codePointBefore(ende - 1));
    }

    /**
     * Zaehlt die Zeilen des Rohtextes (vor der Bereinigung), die nach Buchstabe oder Ziffer auf {@code -}, U+2010,
     * U+2011 oder U+00AD enden (D-25, AK-21). Zeilenende ist {@code \n}, {@code \r\n} oder einzelnes {@code \r}.
     */
    static int zeilenMitTrennstrich(String roh) {
        int zahl = 0;
        int von = 0;
        for (int i = 0; i <= roh.length(); i++) {
            if (i == roh.length() || roh.charAt(i) == '\n' || roh.charAt(i) == '\r') {
                if (endetAufTrennstrich(roh, von, i)) {
                    zahl++;
                }
                von = i + 1;
            }
        }
        return zahl;
    }
}
