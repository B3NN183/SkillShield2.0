package de.skillshield.app;

/**
 * Brücke fuer den Probe-Agenten (einsatzreife T-1, nur Testcode): macht die Sicherung gegen den echten
 * Benutzerbereich aus {@link TresorProbe} ({@code darfLaufen}, paketintern) fuer {@code ProbeAgent} im Paket
 * {@code de.skillshield.app.paket} aufrufbar, ohne die Sicherung zu duplizieren oder {@code TresorProbe} zu
 * veraendern. Sie hat keine eigene Logik.
 */
public final class HeimSicherung {

    /** Rueckgabewert bei Abbruch der Sicherung (Konstante, wird beim Uebersetzen eingesetzt: laedt nichts). */
    public static final int CODE_ABBRUCH = TresorProbe.CODE_ABBRUCH;

    /** Rueckgabewert bei einem Fehler im Ablauf der Probe. */
    public static final int CODE_FEHLER = TresorProbe.CODE_FEHLER;

    private HeimSicherung() {
    }

    /**
     * Wahr, wenn die Probe laufen darf: {@code user.home} ist genau der erwartete Pfad, und dieser ist weder das
     * echte Heim noch dessen {@code AppData\Local} (siehe {@link TresorProbe}).
     */
    public static boolean darfLaufen(String userHome, String erwartet, String echtesHeim) {
        return TresorProbe.darfLaufen(userHome, erwartet, echtesHeim);
    }
}
