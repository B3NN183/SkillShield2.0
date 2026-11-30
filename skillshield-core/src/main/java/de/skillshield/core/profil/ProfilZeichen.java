package de.skillshield.core.profil;

/**
 * Zeichenklassen der Profilregeln (Plan 1.4); gemeinsame Quelle fuer die Pruefung der Datei und spaeter fuer den
 * Erkenner. Gelesen wird nach Codepoints. Keine {@code Locale}, keine regulaeren Ausdruecke.
 */
final class ProfilZeichen {

    private ProfilZeichen() {
    }

    /**
     * Wortzeichen: Buchstabe, Ziffer, {@code _}, {@code -} und kombinierende Zeichen (Mn, Mc, Me), damit ein Wort
     * nie zwischen Grundzeichen und Akzent endet.
     */
    static boolean wortzeichen(int cp) {
        if (Character.isLetter(cp) || Character.isDigit(cp) || cp == '_' || cp == '-') {
            return true;
        }
        int typ = Character.getType(cp);
        return typ == Character.NON_SPACING_MARK || typ == Character.COMBINING_SPACING_MARK
                || typ == Character.ENCLOSING_MARK;
    }

    /** Die Platzhalter eines Musters: {@code *}, {@code ?}, {@code #}. */
    static boolean musterPlatzhalter(int cp) {
        return cp == '*' || cp == '?' || cp == '#';
    }

    /** Faltung nach {@code egal}: je Codepoint {@code Character.toLowerCase(int)}, ohne Locale. */
    static int falte(int cp) {
        return Character.toLowerCase(cp);
    }

    /** Faltung eines Textes: je Codepoint eine Zuordnung, die Laenge in Codepoints bleibt gleich. */
    static String falte(String text) {
        StringBuilder b = new StringBuilder(text.length());
        for (int i = 0; i < text.length();) {
            int cp = text.codePointAt(i);
            b.appendCodePoint(falte(cp));
            i += Character.charCount(cp);
        }
        return b.toString();
    }

    /** Grossschreibung nach {@code gross}: Grossbuchstabe, Ziffer, {@code _} oder {@code -}. */
    static boolean grossZeichen(int cp) {
        return Character.isUpperCase(cp) || Character.isDigit(cp) || cp == '_' || cp == '-';
    }

    /** Leerraum der Profildatei: nur Leerzeichen und Tabulator. */
    static boolean leerraum(char c) {
        return c == ' ' || c == '\t';
    }

    /** Entfernt Leerraum (Leerzeichen und Tabulator) an beiden Enden. */
    static String trimmen(String s) {
        int von = 0;
        int bis = s.length();
        while (von < bis && leerraum(s.charAt(von))) {
            von++;
        }
        while (bis > von && leerraum(s.charAt(bis - 1))) {
            bis--;
        }
        return s.substring(von, bis);
    }

    /** Ob der Text nur aus Wortzeichen besteht (der leere Text gilt als ja). */
    static boolean nurWortzeichen(String text) {
        for (int i = 0; i < text.length();) {
            int cp = text.codePointAt(i);
            if (!wortzeichen(cp)) {
                return false;
            }
            i += Character.charCount(cp);
        }
        return true;
    }

    /** Ob der Text nur aus Buchstaben, Ziffern, Leerzeichen und Bindestrich besteht (Name, Anzeigename). */
    static boolean nurNamenszeichen(String text) {
        for (int i = 0; i < text.length();) {
            int cp = text.codePointAt(i);
            if (!(Character.isLetter(cp) || Character.isDigit(cp) || cp == ' ' || cp == '-')) {
                return false;
            }
            i += Character.charCount(cp);
        }
        return true;
    }

    /** Laenge in Codepoints. */
    static int laenge(String text) {
        return text.codePointCount(0, text.length());
    }
}
