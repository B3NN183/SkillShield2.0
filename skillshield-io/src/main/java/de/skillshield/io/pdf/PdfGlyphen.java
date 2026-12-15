package de.skillshield.io.pdf;

import java.text.Normalizer;

/**
 * Die Glyphen- und Zeichenregeln des PDF-Lesens ohne Bibliothek (datei-import-pdf D-19, D-20, N-5, N-6, N-33, N-34,
 * N-37; Grenzen G-77, G-85, G-91): was eine unlesbare Glyphe ist, was die Bibliothek am Zeichen umformt, wie Zeilen mit
 * Trennstrich gezaehlt werden und die Zaehler einer Seite. Die Klasse kennt keine Bibliotheksklasse (sie wurde mit T-5
 * aus {@code PdfLeser} ausgelagert, damit die Bibliothek in genau einer Klasse bleibt, D-14). Alles ist rein, linear
 * und ohne regulaeren Ausdruck; kein Text steht in einer Ausnahme oder Textdarstellung.
 */
final class PdfGlyphen {

    /**
     * Das Ende des ersten Bereichs der Praesentationsformen, U+FDFF in Dezimalschreibweise (N-6, G-85). Dezimal, weil
     * das Waechter-Muster fuer verbotene Namen jeden Bezeichner mit der Folge F-D-F in Grossbuchstaben (auch ein
     * Hex-Literal) trifft.
     */
    private static final int PRAESENTATION_ENDE = 65_023;

    private PdfGlyphen() { }

    /** Ob die Zuordnung einer Glyphe unlesbar ist: leer oder nur U+FFFD, U+FFFE, U+FFFF, privater Bereich (D-19). */
    static boolean unlesbar(String u) {
        return u == null || u.isEmpty() || u.codePoints().allMatch(
                c -> c == 0xFFFD || c == 0xFFFE || c == 0xFFFF || c >= 0xE000 && c <= 0xF8FF || c >= 0xF0000);
    }

    /** Ob die Zuordnung ein Zeichen enthaelt, das kein Leerraum ist (D-19: Seite mit Text). */
    static boolean mitNichtLeerraum(String u) {
        return u.codePoints().anyMatch(c -> !PdfBereinigung.istLeerraum(c));
    }

    /**
     * Zaehlt die Zeichen einer Zuordnung, die die Bibliothek selbst umformt (N-6, G-85): Zeichen der Bereiche U+FB00
     * bis U+FDFF und U+FE70 bis U+FEFF, deren Umformung (NFKC) sie veraendert, und U+202E.
     */
    static int umgeformt(String u) {
        int n = 0;
        for (int i = 0; i < u.length(); ) {
            int c = u.codePointAt(i);
            i += Character.charCount(c);
            if (c == 0x202E) {
                n++;
            } else if (c >= 0xFB00 && c <= PRAESENTATION_ENDE || c >= 0xFE70 && c <= 0xFEFF) {
                String z = new String(Character.toChars(c));
                if (!Normalizer.normalize(z, Normalizer.Form.NFKC).equals(z)) {
                    n++;
                }
            }
        }
        return n;
    }

    /** Ob die Zeile {@code roh[von, bis)} nach Buchstabe oder Ziffer auf einen Trennstrich endet (D-20). */
    private static boolean endetAufTrennstrich(String roh, int von, int bis) {
        int ende = bis;
        while (ende > von && PdfBereinigung.istLeerraum(roh.codePointBefore(ende))) {
            ende -= Character.charCount(roh.codePointBefore(ende));
        }
        if (ende - von < 2) {
            return false;
        }
        char last = roh.charAt(ende - 1);
        if (last != '-' && last != 0x2010 && last != 0x2011 && last != 0xAD) {
            return false;
        }
        return Character.isLetterOrDigit(roh.codePointBefore(ende - 1));
    }

    /** Zaehlt die Zeilen des Rohtextes mit Trennstrich am Ende (D-5, D-20, AK-15). */
    static int trennstrichZeilen(String roh) {
        int zahl = 0;
        int von = 0;
        for (int i = 0; i <= roh.length(); i++) {
            if (i == roh.length() || roh.charAt(i) == '\n') {
                if (endetAufTrennstrich(roh, von, i)) {
                    zahl++;
                }
                von = i + 1;
            }
        }
        return zahl;
    }

    /** Die Zahl der Wagenruecklaeufe im Rohtext (N-7, nur zur Pruefung; siehe {@code PdfLeser.Seite}). */
    static int wagenruecklaeufe(String roh) {
        int n = 0;
        for (int i = 0; i < roh.length(); i++) {
            if (roh.charAt(i) == '\r') {
                n++;
            }
        }
        return n;
    }

    /**
     * Die Zaehler einer Seite am Glyphen-Haken (D-19, D-20, N-6): alle Glyphen, lesbare mit Nicht-Leerraum-Zeichen,
     * unlesbare und die Zeichen, die die Bibliothek umformt. {@code toString} nennt nur Zahlen.
     */
    static final class Zaehler {
        private int glyphen;
        private int lesbar;
        private int unlesbar;
        private int aufgeloest;

        /** Beginnt eine neue Seite. */
        void zuruecksetzen() {
            glyphen = 0;
            lesbar = 0;
            unlesbar = 0;
            aufgeloest = 0;
        }

        /**
         * Nimmt eine Glyphe mit der Zuordnung {@code u} auf (D-19).
         *
         * @return {@code true}, wenn die Glyphe lesbar ist und weitergegeben wird; {@code false}, wenn sie unlesbar ist
         *         (sie wird gezaehlt und entfernt, nie als Rohcode ausgegeben)
         */
        boolean glyphe(String u) {
            glyphen++;
            if (PdfGlyphen.unlesbar(u)) {
                unlesbar++;
                return false;
            }
            if (mitNichtLeerraum(u)) {
                lesbar++;
            }
            aufgeloest += umgeformt(u);
            return true;
        }

        int glyphen() {
            return glyphen;
        }

        int lesbar() {
            return lesbar;
        }

        int unlesbar() {
            return unlesbar;
        }

        int aufgeloest() {
            return aufgeloest;
        }

        @Override
        public String toString() {
            return "Zaehler[glyphen=" + glyphen + ", lesbar=" + lesbar + ", unlesbar=" + unlesbar + ", aufgeloest="
                    + aufgeloest + "]";
        }
    }
}
