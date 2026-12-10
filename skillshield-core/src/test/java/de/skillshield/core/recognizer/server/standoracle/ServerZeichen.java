package de.skillshield.core.recognizer.server.standoracle;

/**
 * Zeichenklassen der Erkenner dieses Pakets (Plan server-hosts-erkennung, Kapitel 1.9, OF-5). Alles ist
 * paketintern; die Klasse hat keinen Zustand und liest nur.
 *
 * <p>Gelesen wird nach Codepoints. Ein <b>Wortzeichen</b> fuer Grenzpruefungen ist
 * {@link Character#isLetterOrDigit(int)} oder ein kombinierendes Zeichen (Mn, Mc, Me); damit beginnt und endet kein
 * Fund neben einem Umlaut oder Akzent (P-6). Innerhalb eines Funds gilt nur ASCII. Vergleiche mit Listen, Ankern und
 * Schluesseln erfolgen zeichenweise: {@code A-Z} wird zu {@code a-z}, jedes Nicht-ASCII-Zeichen passt nie (kein
 * {@code toLowerCase}, keine Locale, kein Sonderfall fuer den grossen Buchstaben I mit Punkt). Zeilenumbrueche sind
 * LF, CR (CR LF als einer), U+0085, U+2028 und U+2029; Leerraum ist {@link Character#isWhitespace(int)} oder
 * {@link Character#isSpaceChar(int)}, soweit es kein Zeilenumbruch ist.
 */
final class ServerZeichen {

    private ServerZeichen() {
    }

    /** Wortzeichen fuer Grenzpruefungen: Buchstabe, Ziffer (Unicode) oder kombinierendes Zeichen (Mn, Mc, Me). */
    static boolean istWortzeichen(int cp) {
        if (Character.isLetterOrDigit(cp)) {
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

    /** ASCII-Buchstabe {@code A-Z} oder {@code a-z}. */
    static boolean istAsciiBuchstabe(int c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
    }

    /** ASCII-Buchstabe oder -Ziffer. */
    static boolean istAsciiBuchstabeOderZiffer(int c) {
        return istAsciiZiffer(c) || istAsciiBuchstabe(c);
    }

    /** ASCII-Hexziffer {@code 0-9}, {@code a-f}, {@code A-F}. */
    static boolean istHexziffer(int c) {
        return istAsciiZiffer(c) || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
    }

    /** Kleinbuchstabe eines ASCII-Zeichens: {@code A-Z} wird zu {@code a-z}, alles andere bleibt gleich. */
    static int asciiKlein(int c) {
        return (c >= 'A' && c <= 'Z') ? c + ('a' - 'A') : c;
    }

    /** Zeilenumbruch-Zeichen: LF, CR, U+0085, U+2028, U+2029. */
    static boolean istZeilenumbruch(int cp) {
        return cp == '\n' || cp == '\r' || cp == 0x85 || cp == 0x2028 || cp == 0x2029;
    }

    /** Leerraum ohne Zeilenumbruch: {@link Character#isWhitespace(int)} oder {@link Character#isSpaceChar(int)}. */
    static boolean istLeerraum(int cp) {
        return !istZeilenumbruch(cp) && (Character.isWhitespace(cp) || Character.isSpaceChar(cp));
    }
}
