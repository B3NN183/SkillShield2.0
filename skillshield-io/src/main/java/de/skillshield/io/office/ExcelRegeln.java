package de.skillshield.io.office;

import java.util.Set;

/**
 * Die reinen Formregeln fuer {@code .xlsx} (datei-import-stufe1 T-6, D-7, D-24 c; AK-43, AK-44): ohne Dateizugriff,
 * ohne regulaere Ausdruecke, jede Pruefung linear in der Laenge des Werts.
 *
 * <p><b>Wert einer Zelle ({@link #zellwertForm}).</b> Das Element {@code v} einer Zahl-, Datums-, Wahrheits- oder
 * Fehlerzelle darf die Restsuche nur auslassen, wenn der Wert die strenge Form seines Zelltyps hat: Zahl
 * (Vorzeichen, Ziffern, ein Dezimalpunkt, Exponent, hoechstens 32 Zeichen), Wahrheitswert ({@code 0} oder {@code 1}),
 * Fehler (eine der festen Fehlermarken), Datum (ISO 8601) und Verweis auf eine gemeinsame Zeichenfolge (eine Zahl
 * unterhalb der Zahl der Zeichenfolgen). Jeder andere Wert ist Resttext und wird durchsucht (Grenze G-2: Zahlen selbst
 * werden nicht geprueft).
 *
 * <p><b>Formeln ({@link #reinerBezug}, {@link #literaleListe}, {@link #externerBezug}).</b> Formeltext wird abgelehnt
 * (M-13 "Formeln", AK-44), ueberall: in Zellen, definierten Namen, bedingter Formatierung und Datenpruefung. Zwei
 * Ausnahmen, weil sie keine Formel im Sinn von D-7 sind: ein definierter Name oder eine Datenpruefung, deren Text nur
 * aus Zell- und Bereichsbezuegen besteht (Druckbereich, Liste aus einem Bereich), und die woertliche Liste einer
 * Datenpruefung ({@code "eins,zwei"}). Beides bleibt Resttext und wird durchsucht (AK-34). Ein Bezug auf eine andere
 * Mappe ({@code [1]Blatt!A1}) ist M-13 "externe Verweise".
 */
final class ExcelRegeln {

    private static final Set<String> FEHLER = Set.of("#NULL!", "#DIV/0!", "#VALUE!", "#REF!", "#NAME?", "#NUM!", "#N/A",
            "#GETTING_DATA");

    /** Laengste Zahl in Zeichen (T-6). */
    private static final int MAX_ZAHL = 32;

    /** Laengster Text eines Bezugs in Zeichen. */
    private static final int MAX_BEZUG = 2048;

    /** Hoechstens so viele Buchstaben hat der Spaltenteil eines Bezugs (XFD). */
    private static final int MAX_SPALTENBUCHSTABEN = 3;

    private ExcelRegeln() {
    }

    /**
     * Ob {@code wert} die strenge Form hat, die zum Zelltyp gehoert.
     *
     * @param zelltyp       das Attribut {@code t} der Zelle ({@code ""} = Zahl)
     * @param wert          der Text von {@code v}
     * @param zeichenfolgen die Zahl der gemeinsamen Zeichenfolgen (fuer {@code t="s"})
     */
    static boolean zellwertForm(String zelltyp, String wert, int zeichenfolgen) {
        return switch (zelltyp) {
            case "", "n" -> zahl(wert);
            case "b" -> wert.equals("0") || wert.equals("1");
            case "e" -> FEHLER.contains(wert);
            case "d" -> datum(wert);
            case "s" -> Paketregeln.zahlBis(wert, Math.max(0, zeichenfolgen - 1), 0) && zeichenfolgen > 0;
            default -> false;
        };
    }

    /** Eine Zahl: {@code [+-]ziffern[.ziffern][(E|e)[+-]ziffern]}, mindestens eine Ziffer, hoechstens 32 Zeichen. */
    static boolean zahl(String s) {
        int n = s.length();
        if (n == 0 || n > MAX_ZAHL) {
            return false;
        }
        int i = 0;
        if (s.charAt(i) == '-' || s.charAt(i) == '+') {
            i++;
        }
        int vorn = ziffernAb(s, i);
        int j = i + vorn;
        int hinten = 0;
        if (j < n && s.charAt(j) == '.') {
            hinten = ziffernAb(s, j + 1);
            j += 1 + hinten;
        }
        if (vorn + hinten == 0) {
            return false;
        }
        if (j < n && (s.charAt(j) == 'E' || s.charAt(j) == 'e')) {
            j++;
            if (j < n && (s.charAt(j) == '-' || s.charAt(j) == '+')) {
                j++;
            }
            int exponent = ziffernAb(s, j);
            if (exponent == 0 || exponent > 3) {
                return false;
            }
            j += exponent;
        }
        return j == n;
    }

    private static int ziffernAb(String s, int von) {
        int i = von;
        while (i < s.length() && s.charAt(i) >= '0' && s.charAt(i) <= '9') {
            i++;
        }
        return i - von;
    }

    /** Ein Datum nach ISO 8601: {@code JJJJ-MM-TT}, optional {@code Thh:mm:ss}, Sekundenbruch und {@code Z}. */
    static boolean datum(String s) {
        int n = s.length();
        if (n < 10 || n > 32 || !zifferngruppe(s, 0, 4) || s.charAt(4) != '-' || !zifferngruppe(s, 5, 2)
                || s.charAt(7) != '-' || !zifferngruppe(s, 8, 2)) {
            return false;
        }
        if (n == 10) {
            return true;
        }
        if (n < 19 || s.charAt(10) != 'T' || !zifferngruppe(s, 11, 2) || s.charAt(13) != ':'
                || !zifferngruppe(s, 14, 2) || s.charAt(16) != ':' || !zifferngruppe(s, 17, 2)) {
            return false;
        }
        int i = 19;
        if (i < n && s.charAt(i) == '.') {
            int bruch = ziffernAb(s, i + 1);
            if (bruch == 0) {
                return false;
            }
            i += 1 + bruch;
        }
        if (i < n && s.charAt(i) == 'Z') {
            i++;
        }
        return i == n;
    }

    private static boolean zifferngruppe(String s, int von, int anzahl) {
        return von + anzahl <= s.length() && ziffernAb(s.substring(von, von + anzahl), 0) == anzahl;
    }

    // ------------------------------------------------------------------ Formeln

    /** Ob der Text einen Bezug auf eine andere Mappe enthaelt: eine Zahl in eckigen Klammern, etwa {@code [1]}. */
    static boolean externerBezug(String text) {
        for (int i = text.indexOf('['); i >= 0; i = text.indexOf('[', i + 1)) {
            int ziffern = ziffernAb(text, i + 1);
            if (ziffern > 0 && i + 1 + ziffern < text.length() && text.charAt(i + 1 + ziffern) == ']') {
                return true;
            }
        }
        return false;
    }

    /** Eine woertliche Liste einer Datenpruefung: ein einziger Text in Anfuehrungszeichen ({@code ""} als Escape). */
    static boolean literaleListe(String text) {
        int n = text.length();
        if (n < 2 || text.charAt(0) != '"' || text.charAt(n - 1) != '"') {
            return false;
        }
        for (int i = 1; i < n - 1; i++) {
            if (text.charAt(i) == '"') {
                if (i + 1 >= n - 1 || text.charAt(i + 1) != '"') {
                    return false;
                }
                i++;
            }
        }
        return true;
    }

    /**
     * Ob der Text nur aus Bezuegen besteht: durch Komma getrennt, je Bezug ein optionaler Blattname (in einfachen
     * Anfuehrungszeichen oder ohne) mit {@code !}, dann eine Zelle, ein Zellbereich, ganze Spalten oder ganze Zeilen,
     * jeweils mit oder ohne {@code $}, innerhalb der Grenzen von Excel. Ein Blattname enthaelt keines der Zeichen
     * {@code [ ] : \ / ? *} und kein Steuerzeichen.
     */
    static boolean reinerBezug(String text) {
        if (text.isEmpty() || text.length() > MAX_BEZUG) {
            return false;
        }
        int i = 0;
        while (true) {
            i = bezug(text, i);
            if (i < 0) {
                return false;
            }
            if (i == text.length()) {
                return true;
            }
            if (text.charAt(i) != ',') {
                return false;
            }
            i++;
        }
    }

    /** Liest einen Bezug ab {@code von}; liefert die Stelle dahinter oder {@code -1}. */
    private static int bezug(String s, int von) {
        int i = von;
        if (i < s.length() && s.charAt(i) == '\'') {
            i++;
            int anfang = i;
            while (true) {
                if (i >= s.length()) {
                    return -1;
                }
                if (s.charAt(i) == '\'') {
                    if (i + 1 < s.length() && s.charAt(i + 1) == '\'') {
                        i += 2;
                        continue;
                    }
                    break;
                }
                if (!blattZeichen(s.charAt(i))) {
                    return -1;
                }
                i++;
            }
            if (i == anfang || i + 1 >= s.length() || s.charAt(i + 1) != '!') {
                return -1;
            }
            i += 2;
        } else {
            // ohne Anfuehrungszeichen nur nach Excel-Regel: Buchstaben, Ziffern, Unterstrich, Punkt, nicht mit einer
            // Ziffer beginnend (S-1: kein Operator, kein DDE-Trenner "|" als Teil eines Blattnamens)
            int anfang = i;
            while (i < s.length() && (Character.isLetterOrDigit(s.charAt(i)) || s.charAt(i) == '_'
                    || s.charAt(i) == '.')) {
                i++;
            }
            if (i < s.length() && s.charAt(i) == '!' && i > anfang && !Character.isDigit(s.charAt(anfang))) {
                i++;
            } else {
                i = anfang;
            }
        }
        return bereich(s, i);
    }

    /** Ein Zeichen eines Blattnamens in Anfuehrungszeichen: kein {@code [ ] : \ / ? * |} und kein Steuerzeichen. */
    private static boolean blattZeichen(char c) {
        return !(c < 0x20 || c == 0x7F || "[]:\\/?*|".indexOf(c) >= 0);
    }

    /** Liest {@code a} oder {@code a:b} (Zellen, Spalten oder Zeilen) ab {@code von}. */
    private static int bereich(String s, int von) {
        int[] erst = ecke(s, von);
        if (erst == null) {
            return -1;
        }
        int ende = erst[0];
        if (ende < s.length() && s.charAt(ende) == ':') {
            int[] zweit = ecke(s, ende + 1);
            if (zweit == null || zweit[1] != erst[1]) {
                return -1;
            }
            ende = zweit[0];
        }
        return ende;
    }

    private static boolean buchstabe(char c) {
        return c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z';
    }

    /**
     * Liest {@code [$]Spalte[$]Zeile} (beides oder eins von beiden) und liefert {@code {Ende, Art}} mit Art 1 = Zelle,
     * 2 = nur Spalte, 3 = nur Zeile; {@code null} bei ungueltiger Form oder Grenzueberschreitung.
     */
    private static int[] ecke(String s, int von) {
        int i = von;
        if (i < s.length() && s.charAt(i) == '$') {
            i++;
        }
        int sp = i;
        int spalte = 0;
        while (i < s.length() && buchstabe(s.charAt(i))) {
            spalte = spalte * 26 + (Character.toUpperCase(s.charAt(i)) - 'A' + 1);
            i++;
            if (i - sp > MAX_SPALTENBUCHSTABEN) {
                return null;
            }
        }
        boolean hatSpalte = i > sp;
        if (hatSpalte && spalte > Paketregeln.MAX_SPALTE) {
            return null;
        }
        if (i < s.length() && s.charAt(i) == '$' && hatSpalte) {
            i++;
        }
        int z = i;
        while (i < s.length() && s.charAt(i) >= '0' && s.charAt(i) <= '9') {
            i++;
        }
        boolean hatZeile = i > z;
        if (hatZeile && !Paketregeln.zahlBis(s.substring(z, i), Paketregeln.MAX_ZEILE, 1)) {
            return null;
        }
        if (!hatSpalte && !hatZeile) {
            return null;
        }
        return new int[] {i, hatSpalte && hatZeile ? 1 : hatSpalte ? 2 : 3};
    }
}
