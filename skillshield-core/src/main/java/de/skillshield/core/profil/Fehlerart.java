package de.skillshield.core.profil;

/**
 * Fehlerarten der Profilpruefung (D-9). Der Text jeder Art ist fest und enthaelt nie Dateiinhalt, Typnamen, Woerter
 * oder Muster. {@link #dateiweit()} unterscheidet die beiden Arten, die die ganze Datei betreffen (Zeilennummer 0).
 */
public enum Fehlerart {

    /** Die Datei hat mehr als 262 144 Byte (D-8). Dateifehler ohne Zeilennummer. */
    DATEI_ZU_GROSS("Datei zu gro" + Z.SZ, true),
    /** Die Datei ist keine normale Datei oder nicht lesbar (D-10). Dateifehler ohne Zeilennummer. */
    KEINE_NORMALE_DATEI("keine normale Datei oder nicht lesbar", true),
    /** Ungueltige UTF-8-Folge oder unzulaessiges Zeichen (Steuerzeichen, einzelnes CR). */
    UNGUELTIGES_ZEICHEN("ung" + Z.UE + "ltiges UTF-8 oder unzul" + Z.AE + "ssiges Zeichen", false),
    /** Mehr als 512 Zeichen in der Zeile. */
    ZEILE_ZU_LANG("Zeile zu lang", false),
    /** Die Zeile ist weder Kommentar noch Abschnittskopf noch Eintrag. */
    ZEILE_UNVERSTAENDLICH("Zeile weder Kommentar, Abschnittskopf noch Eintrag", false),
    /** Der Schluessel eines Eintrags ist unbekannt. */
    UNBEKANNTER_SCHLUESSEL("unbekannter Schl" + Z.UE + "ssel", false),
    /** Die Art {@code domaene} ist in dieser Version reserviert (D-4). */
    ART_NICHT_UNTERSTUETZT("Art in dieser Version nicht unterst" + Z.UE + "tzt", false),
    /** Eine Option steht im selben Abschnitt mehr als einmal. */
    OPTION_DOPPELT("Option doppelt", false),
    /** Der Wert einer Option ist ungueltig. */
    UNGUELTIGER_OPTIONSWERT("ung" + Z.UE + "ltiger Optionswert", false),
    /** Eine Kopfangabe fehlt, steht doppelt, steht im Abschnitt oder ist ungueltig. */
    KOPFANGABE("Kopfangabe fehlt, doppelt oder ung" + Z.UE + "ltig", false),
    /** Der Typname im Abschnittskopf hat nicht die Form {@code [A-Z][A-Z0-9]{0,31}}. */
    UNGUELTIGER_TYPNAME("ung" + Z.UE + "ltiger Typname", false),
    /** Der Typname ist ein eingebauter Typ oder {@code TEXT} (D-7). */
    EINGEBAUTER_TYPNAME("eingebauter Typname", false),
    /** Der Typname steht schon als Abschnitt in der Datei. */
    ABSCHNITT_DOPPELT("Abschnitt doppelt", false),
    /** Der Abschnitt hat keinen Eintrag mit einer Art. */
    ABSCHNITT_OHNE_EINTRAG("Abschnitt ohne Eintrag", false),
    /** Eine Art oder Option steht vor dem ersten Abschnitt. */
    EINTRAG_VOR_ABSCHNITT("Eintrag vor dem ersten Abschnitt", false),
    /** Zeichen, Laenge, zu wenige feste Zeichen oder zu viele {@code *} im Eintrag. */
    UNGUELTIGER_EINTRAG("ung" + Z.UE + "ltiger Eintrag", false),
    /** Gleiche Art und gleicher Wert stehen schon in der Datei. */
    DOPPELTER_EINTRAG("doppelter Eintrag", false),
    /** Mehr als 2 000 Eintraege; gemeldet an der Zeile des 2 001. Eintrags. */
    ZU_VIELE_EINTRAEGE("zu viele Eintr" + Z.AE + "ge", false);

    private final String text;
    private final boolean dateiweit;

    Fehlerart(String text, boolean dateiweit) {
        this.text = text;
        this.dateiweit = dateiweit;
    }

    /** Der feste Text der Fehlerart (deutsch, ohne Dateiinhalt). */
    public String text() {
        return text;
    }

    /** Ob die Fehlerart die ganze Datei betrifft und deshalb ohne Zeilennummer (0) gemeldet wird. */
    public boolean dateiweit() {
        return dateiweit;
    }

    /** Umlaute ohne Escape-Folgen im Quelltext. */
    private static final class Z {
        static final char AE = (char) 0xE4;
        static final char UE = (char) 0xFC;
        static final char SZ = (char) 0xDF;

        private Z() {
        }
    }
}
