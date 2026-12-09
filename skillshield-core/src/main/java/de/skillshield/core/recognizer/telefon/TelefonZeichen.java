package de.skillshield.core.recognizer.telefon;

/**
 * Zeichenklassen der Erkenner dieses Pakets (Plan telefonnummern-erkennung, Kapitel 1.8, OF-A5). Alles ist
 * paketintern; die Klasse hat keinen Zustand und liest nur.
 *
 * <p>Gelesen wird nach Codepoints. Ein <b>Wortzeichen</b> fuer Grenzpruefungen ist
 * {@link Character#isLetterOrDigit(int)}, ein kombinierendes Zeichen (Mn, Mc, Me) oder {@code _}. Innerhalb einer
 * Nummer gelten nur ASCII-Ziffern; arabisch-indische oder volle Breite sind Wortzeichen und keine Ziffern.
 * <b>Leerzeichen</b> (P-7) sind U+0020, U+00A0, U+2007 und U+202F. Zeilenumbrueche sind LF, CR, U+0085, U+2028 und
 * U+2029. Der Vergleich der Kontextwoerter (P-5) faltet nur {@code A-Z} zu {@code a-z} und den Umlaut U+00DC zu
 * U+00FC; es gibt keinen {@code toLowerCase}-Aufruf und keine Locale.
 */
final class TelefonZeichen {

    private TelefonZeichen() {
    }

    /** Wortzeichen fuer Grenzpruefungen: Buchstabe, Ziffer (Unicode), kombinierendes Zeichen oder {@code _}. */
    static boolean istWortzeichen(int cp) {
        if (cp == '_' || Character.isLetterOrDigit(cp)) {
            return true;
        }
        int typ = Character.getType(cp);
        return typ == Character.NON_SPACING_MARK || typ == Character.COMBINING_SPACING_MARK
                || typ == Character.ENCLOSING_MARK;
    }

    /** ASCII-Ziffer {@code 0-9}. */
    static boolean istAsciiZiffer(int c) {
        return c >= '0' && c <= '9';
    }

    /** Leerzeichen (P-7): U+0020, U+00A0, U+2007, U+202F. */
    static boolean istLeerzeichen(int cp) {
        return cp == ' ' || cp == 0xA0 || cp == 0x2007 || cp == 0x202F;
    }

    /** Zeichen, das zwischen zwei Ziffergruppen stehen darf: Leerzeichen, {@code -} oder {@code /} (D-7). */
    static boolean istTrenner(int cp) {
        return istLeerzeichen(cp) || cp == '-' || cp == '/';
    }

    /** Zeilenumbruch-Zeichen: LF, CR, U+0085, U+2028, U+2029. */
    static boolean istZeilenumbruch(int cp) {
        return cp == '\n' || cp == '\r' || cp == 0x85 || cp == 0x2028 || cp == 0x2029;
    }

    /**
     * Vergleich eines Textzeichens mit einem Zeichen der (kleingeschriebenen) Liste ohne Beachtung der
     * Gross-/Kleinschreibung (P-5): nur {@code A-Z} und der Umlaut U+00DC werden gefaltet, jedes andere Zeichen muss
     * genau passen.
     *
     * @param textZeichen  das Zeichen im Text
     * @param listenZeichen das Zeichen der Liste (kleingeschrieben)
     * @return {@code true}, wenn beide nach dem Falten des Textzeichens gleich sind
     */
    static boolean gleichOhneGross(char textZeichen, char listenZeichen) {
        char c = textZeichen;
        if (c >= 'A' && c <= 'Z') {
            c = (char) (c + ('a' - 'A'));
        } else if (c == (char) 0xDC) {
            c = (char) 0xFC;
        }
        return c == listenZeichen;
    }
}
