package de.skillshield.io.bild;

/**
 * Benannte Sonderzeichen fuer die Tests der Bereinigung (datei-import-screenshots T-9). Jedes Zeichen entsteht aus
 * seiner Codepunkt-Zahl, damit im Quelltext kein unsichtbares oder schwer lesbares Zeichen steht.
 */
final class Zeichen {

    /** Geschuetztes Leerzeichen U+00A0. */
    static final String GESCHUETZT = punkt(0xA0);
    /** Schmales geschuetztes Leerzeichen U+202F. */
    static final String SCHMAL_GESCHUETZT = punkt(0x202F);
    /** Weicher Trennstrich U+00AD. */
    static final String WEICH = punkt(0xAD);
    /** Zeichen ohne Breite U+200B. */
    static final String OHNE_BREITE = punkt(0x200B);
    /** Zeichen ohne Breite U+200C. */
    static final String OHNE_BREITE_NICHT_VERBINDEND = punkt(0x200C);
    /** Zeichen ohne Breite U+200D. */
    static final String OHNE_BREITE_VERBINDEND = punkt(0x200D);
    /** Wortverbinder U+2060. */
    static final String WORTVERBINDER = punkt(0x2060);
    /** Byte-Reihenfolge-Marke U+FEFF. */
    static final String BOM = punkt(0xFEFF);
    /** Ersatzzeichen U+FFFD. */
    static final String ERSATZ = punkt(0xFFFD);
    /** Nichtzeichen U+FFFE. */
    static final String NICHTZEICHEN_1 = punkt(0xFFFE);
    /** Nichtzeichen U+FFFF. */
    static final String NICHTZEICHEN_2 = punkt(0xFFFF);
    /** Seitenende U+000C. */
    static final String FORMFEED = punkt(0x0C);
    /** Ligatur ff U+FB00. */
    static final String LIGATUR_FF = punkt(0xFB00);
    /** Ligatur fi U+FB01. */
    static final String LIGATUR_FI = punkt(0xFB01);
    /** Ligatur fl U+FB02. */
    static final String LIGATUR_FL = punkt(0xFB02);
    /** Ligatur ffi U+FB03. */
    static final String LIGATUR_FFI = punkt(0xFB03);
    /** Ligatur ffl U+FB04. */
    static final String LIGATUR_FFL = punkt(0xFB04);
    /** Ligatur U+FB05. */
    static final String LIGATUR_LANGES_S_T = punkt(0xFB05);
    /** Ligatur st U+FB06. */
    static final String LIGATUR_ST = punkt(0xFB06);
    /** Umlaute und Eszett: ae oe ue gross und klein, ss. */
    static final String UMLAUTE = punkt(0xE4) + punkt(0xF6) + punkt(0xFC) + punkt(0xC4) + punkt(0xD6) + punkt(0xDC)
            + punkt(0xDF);
    /** Euro U+20AC. */
    static final String EURO = punkt(0x20AC);
    /** Doppeltes Anfuehrungszeichen unten U+201E. */
    static final String ANFUEHRUNG_UNTEN = punkt(0x201E);
    /** Doppeltes Anfuehrungszeichen oben U+201C. */
    static final String ANFUEHRUNG_OBEN = punkt(0x201C);
    /** Spitze Anfuehrungszeichen U+00BB und U+00AB. */
    static final String SPITZ_AUF = punkt(0xBB);
    static final String SPITZ_ZU = punkt(0xAB);
    /** Gedankenstrich U+2013. */
    static final String GEDANKENSTRICH = punkt(0x2013);
    /** Trennstrich U+2010 und fester Trennstrich U+2011. */
    static final String TRENNSTRICH = punkt(0x2010);
    static final String FESTER_TRENNSTRICH = punkt(0x2011);
    /** Kleines a mit zwei Punkten, ss mit Eszett: die Buchstaben der Beispielwoerter. */
    static final String AE = punkt(0xE4);
    static final String ESZETT = punkt(0xDF);

    private Zeichen() { }

    private static String punkt(int codepunkt) {
        return new String(Character.toChars(codepunkt));
    }
}
