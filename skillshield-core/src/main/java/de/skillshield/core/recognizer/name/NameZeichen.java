package de.skillshield.core.recognizer.name;

/**
 * Zeichenklassen der Erkenner dieses Pakets (Plan personennamen-erkennung, Kapitel 1.8, OF-A6). Alles ist
 * paketintern; die Klasse hat keinen Zustand und liest nur.
 *
 * <p>Gelesen wird nach Codepoints. Ein <b>Wortzeichen</b> fuer Grenzpruefungen ist
 * {@link Character#isLetterOrDigit(int)}, ein kombinierendes Zeichen (Mn, Mc, Me) oder {@code _}. <b>Luecken</b>
 * zwischen Ausloeser und Name sind U+0020, U+00A0 und U+202F (hinter einem Rollenwort zusaetzlich der Tabulator);
 * innerhalb einer Namensfolge steht nur ein U+0020 (G-15). Zeilenumbrueche sind LF, CR, U+0085, U+2028 und U+2029.
 * Der Vergleich der Ausloeser und der Ausnahmeliste (P-3) faltet nur {@code A-Z} zu {@code a-z} und die Umlaute
 * {@code U+00C4}, {@code U+00D6}, {@code U+00DC} zu {@code U+00E4}, {@code U+00F6}, {@code U+00FC}; es gibt keinen
 * {@code toLowerCase}-Aufruf und keine Locale. Damit passen {@code U+0130} und {@code U+1E9E} nie, und zerlegte
 * Umlaute passen nie.
 */
final class NameZeichen {

    private NameZeichen() {
    }

    /** Wortzeichen fuer Grenzpruefungen: Buchstabe, Ziffer (Unicode), kombinierendes Zeichen oder {@code _}. */
    static boolean istWortzeichen(int cp) {
        return cp == '_' || Character.isLetterOrDigit(cp) || istKombinierend(cp);
    }

    /** Kombinierendes Zeichen (Mn, Mc, Me). */
    static boolean istKombinierend(int cp) {
        int typ = Character.getType(cp);
        return typ == Character.NON_SPACING_MARK || typ == Character.COMBINING_SPACING_MARK
                || typ == Character.ENCLOSING_MARK;
    }

    /** Zeilenumbruch-Zeichen: LF, CR, U+0085, U+2028, U+2029. */
    static boolean istZeilenumbruch(int cp) {
        return cp == '\n' || cp == '\r' || cp == 0x85 || cp == 0x2028 || cp == 0x2029;
    }

    /**
     * Luecke zwischen Ausloeser und Name: U+0020, U+00A0, U+202F; mit {@code mitTab} auch der Tabulator.
     *
     * @param cp     das Zeichen
     * @param mitTab {@code true} hinter einem Rollenwort
     */
    static boolean istLueckenzeichen(int cp, boolean mitTab) {
        return cp == ' ' || cp == 0xA0 || cp == 0x202F || (mitTab && cp == '\t');
    }

    /** Grossbuchstabe oder Titelbuchstabe. */
    static boolean istGross(int cp) {
        return Character.isUpperCase(cp) || Character.isTitleCase(cp);
    }

    /** Faltet {@code A-Z} und die drei grossen Umlaute zu Kleinbuchstaben; jedes andere Zeichen bleibt. */
    static char falte(char c) {
        if ((c >= 'A' && c <= 'Z') || c == (char) 0xC4 || c == (char) 0xD6 || c == (char) 0xDC) {
            return (char) (c + 32);
        }
        return c;
    }

    /**
     * Ob der Text ab {@code pos} mit dem (kleingeschriebenen) Eintrag beginnt, nach dem Falten des Textes.
     *
     * @param text         der Text
     * @param pos          Position im Text
     * @param kleinEintrag der Eintrag der Liste, bereits gefaltet
     */
    static boolean beginntMit(String text, int pos, String kleinEintrag) {
        int laenge = kleinEintrag.length();
        if (pos + laenge > text.length()) {
            return false;
        }
        for (int k = 0; k < laenge; k++) {
            if (falte(text.charAt(pos + k)) != kleinEintrag.charAt(k)) {
                return false;
            }
        }
        return true;
    }
}
