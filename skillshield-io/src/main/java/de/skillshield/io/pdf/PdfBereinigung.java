package de.skillshield.io.pdf;

import java.util.List;

/**
 * Die Bereinigung des gelesenen PDF-Textes (datei-import-pdf D-4, D-5, D-18, N-6; Grenzen G-55, G-77, G-78, G-85). Rein
 * und ohne Bibliothek, zeichenweise und linear (kein regulaerer Ausdruck). Der Text wird nur in diesen Punkten
 * veraendert:
 * <ol>
 * <li>(1) Ligaturen U+FB00 bis U+FB06 werden in ihre Buchstaben aufgeloest (zweite Sicherung: die Bibliothek loest
 * sie schon selbst auf, N-6; hier wird nur gezaehlt, was noch uebrig ist).</li>
 * <li>(2) Geschuetzte Leerzeichen (U+00A0, U+202F) werden normale Leerzeichen (gezaehlt als aufgeloest).</li>
 * <li>(3) Weiche Trennstriche (U+00AD) und Zeichen ohne Breite (U+200B bis U+200D, U+2060, U+FEFF) werden
 * entfernt.</li>
 * <li>(4) Steuerzeichen ausser Zeilenumbruch und Tabulator, unpaarige Ersatzzeichen und U+FFFD, U+FFFE, U+FFFF werden
 * entfernt.</li>
 * <li>(5) {@code \r\n} und einzelnes {@code \r} werden {@code \n}.</li>
 * </ol>
 * Alles andere (Umlaute, {@code ss}, Eurozeichen, Anfuehrungszeichen, Bindestriche, Tabulatoren) bleibt unveraendert;
 * Zeilen bleiben, wie die Bibliothek sie liefert, es wird keine Silbentrennung aufgeloest (D-5, G-55). Leere Zeilen am
 * Anfang und Leerraum am Ende einer Seite entfallen, Seiten ohne Text erscheinen nicht, zwischen zwei Seiten steht
 * genau eine Leerzeile (D-18, G-78). Die Zahlen {@code aufgeloest} (1, 2) und {@code entfernt} (3, 4) stehen im
 * Dateibericht. Kein Text steht in einer Ausnahme oder einer Textdarstellung.
 */
final class PdfBereinigung {

    /** Der Trenner zwischen zwei Seiten mit Text: genau eine Leerzeile (AK-9). */
    static final String SEITENTRENNER = "\n\n";

    private PdfBereinigung() { }

    /** Das Ergebnis einer Seite; {@code toString} nennt nur Zahlen. */
    record Ergebnis(String text, int aufgeloest, int entfernt) {

        @Override
        public String toString() {
            return "Ergebnis[zeichen=" + text.length() + ", aufgeloest=" + aufgeloest + ", entfernt=" + entfernt + "]";
        }
    }

    /** Ob der Codepunkt eine Ligatur U+FB00 bis U+FB06 ist (D-4 (1)). */
    private static boolean ligatur(int c) {
        return c >= 0xFB00 && c <= 0xFB06;
    }

    /** Ob der Codepunkt nach D-4 (3) entfernt wird. */
    private static boolean ohneBreite(int c) {
        return c == 0xAD || c >= 0x200B && c <= 0x200D || c == 0x2060 || c == 0xFEFF;
    }

    /** Ob der Codepunkt nach D-4 (4) entfernt wird (Zeilenumbruch, Tabulator und Wagenruecklauf nicht). */
    private static boolean entferntBeiVier(int c) {
        if (c == '\n' || c == '\t' || c == '\r') {
            return false;
        }
        return Character.getType(c) == Character.CONTROL || c == 0xFFFD || c == 0xFFFE || c == 0xFFFF
                || c >= Character.MIN_SURROGATE && c <= Character.MAX_SURROGATE;
    }

    /** Ob der Codepunkt nach der Bereinigung Leerraum ist (auch Zeilenumbruch und Tabulator). */
    static boolean istLeerraum(int c) {
        return Character.isWhitespace(c) || Character.isSpaceChar(c);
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
     * Der Beitrag eines Codepunkts zur bereinigten Laenge in Zeichen (UTF-16-Einheiten, wie {@code String.length()}):
     * 0 fuer ein entferntes Zeichen und fuer den Wagenruecklauf (der in der Ausgabe zum Zeilenumbruch wird, hier eine
     * untere Schranke), 2 oder 3 fuer eine Ligatur, 2 fuer ein Zeichen ausserhalb der Grundebene, sonst 1. Das Zaehlen
     * schon im Text-Durchgang (D-18) stuetzt sich darauf: beim ersten Zeichen ueber der Grenze wird abgebrochen.
     */
    static int laenge(int codepoint) {
        if (codepoint == '\r' || ohneBreite(codepoint) || entferntBeiVier(codepoint)) {
            return 0;
        }
        if (ligatur(codepoint)) {
            return buchstaben(codepoint).length();
        }
        return Character.charCount(codepoint);
    }

    /**
     * Bereinigt den rohen Text einer Seite nach D-4 und schneidet Leerzeilen am Anfang und Leerraum am Ende ab
     * (D-18, G-78). Die Einrueckung der ersten Textzeile bleibt.
     */
    static Ergebnis seite(String roh) {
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
            } else if (c == 0xA0 || c == 0x202F) {
                b.append(' ');
                aufgeloest++;
            } else if (ligatur(c)) {
                b.append(buchstaben(c));
                aufgeloest++;
            } else if (ohneBreite(c) || entferntBeiVier(c)) {
                entfernt++;
            } else {
                b.appendCodePoint(c);
            }
        }
        return new Ergebnis(zuschneiden(b.toString()), aufgeloest, entfernt);
    }

    /** Entfernt Leerzeilen am Anfang (die Einrueckung der ersten Textzeile bleibt) und allen Leerraum am Ende. */
    private static String zuschneiden(String s) {
        int erstes = 0;
        while (erstes < s.length()) {
            int c = s.codePointAt(erstes);
            if (!istLeerraum(c)) {
                break;
            }
            erstes += Character.charCount(c);
        }
        if (erstes >= s.length()) {
            return "";
        }
        int start = erstes == 0 ? 0 : s.lastIndexOf('\n', erstes - 1) + 1;
        int ende = s.length();
        while (ende > start) {
            int c = s.codePointBefore(ende);
            if (!istLeerraum(c)) {
                break;
            }
            ende -= Character.charCount(c);
        }
        return s.substring(start, ende);
    }

    /** Verbindet die bereinigten Seiten: Seiten ohne Text entfallen, dazwischen steht genau eine Leerzeile (AK-9). */
    static String verbinden(List<String> seiten) {
        StringBuilder b = new StringBuilder();
        for (String s : seiten) {
            if (s.isEmpty()) {
                continue;
            }
            if (b.length() > 0) {
                b.append(SEITENTRENNER);
            }
            b.append(s);
        }
        return b.toString();
    }

    /**
     * Zaehlt beim Schreiben einer Seite mit, wie viele bereinigte Zeichen sicher im Text der Seite stehen (untere
     * Schranke der Laenge nach {@link #seite(String)}): Leerzeilen am Anfang und Leerraum am Ende zaehlen erst, wenn
     * danach ein Zeichen kommt. So bricht der Text-Durchgang beim Zeichenbudget nie zu frueh ab (D-18). Ohne
     * Wagenruecklaeufe ist der Wert am Ende der Seite genau die Laenge des bereinigten Textes.
     */
    static final class Mitzaehler {

        private long sicher;
        private long wartend;
        private long wartendNachZeilenende;
        private boolean begonnen;

        /** Nimmt den naechsten Codepunkt des rohen Textes auf. */
        void zeichen(int codepoint) {
            if (codepoint == '\r') {
                wartendNachZeilenende = 0;
                return;
            }
            int l = laenge(codepoint);
            if (l == 0) {
                return;
            }
            int bereinigt = codepoint == 0xA0 || codepoint == 0x202F ? ' ' : codepoint;
            if (istLeerraum(bereinigt)) {
                wartend += l;
                wartendNachZeilenende = bereinigt == '\n' ? 0 : wartendNachZeilenende + l;
            } else {
                sicher += (begonnen ? wartend : wartendNachZeilenende) + l;
                begonnen = true;
                wartend = 0;
                wartendNachZeilenende = 0;
            }
        }

        /** Die Zahl der sicher gezaehlten bereinigten Zeichen dieser Seite. */
        long sicher() {
            return sicher;
        }
    }
}
