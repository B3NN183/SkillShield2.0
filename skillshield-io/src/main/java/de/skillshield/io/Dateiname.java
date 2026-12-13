package de.skillshield.io;

import java.util.List;
import java.util.Locale;

/**
 * Die reine Namensregel (datei-import-stufe1 AK-50, D-17; keine Datei-API): Ein Dateiname ist zulaessig, wenn er nicht
 * leer ist, kein Steuerzeichen und keines der Zeichen {@code < > : " | ? * / \} enthaelt (der Doppelpunkt sperrt
 * Windows-Datenstroeme), nicht mit Punkt oder Leerzeichen endet und kein Geraetename ist ({@code CON}, {@code PRN},
 * {@code AUX}, {@code NUL}, {@code COM1} bis {@code COM9}, {@code LPT1} bis {@code LPT9}, auch mit Endung und mit
 * Leerzeichen vor dem ersten Punkt). Die Regel gilt fuer das Ziel (M-16) und fuer die Quelle (M-2). Sie prueft den
 * Namen nur auf Zulaessigkeit, nie auf schuetzenswerte Werte (D-11, Grenze G-4).
 */
final class Dateiname {

    private static final String VERBOTENE_ZEICHEN = "<>:\"|?*/\\";

    private static final List<String> GERAETE = List.of("CON", "PRN", "AUX", "NUL", "CONIN$", "CONOUT$");

    private Dateiname() {
    }

    /** {@code true}, wenn der Name nach der Namensregel zulaessig ist. */
    static boolean zulaessig(String name) {
        if (name == null || name.isEmpty()) {
            return false;
        }
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (Character.isISOControl(c) || VERBOTENE_ZEICHEN.indexOf(c) >= 0) {
                return false;
            }
        }
        char letztes = name.charAt(name.length() - 1);
        if (letztes == '.' || letztes == ' ') {
            return false;
        }
        return !geraetename(name);
    }

    private static boolean geraetename(String name) {
        int punkt = name.indexOf('.');
        String stamm = (punkt < 0 ? name : name.substring(0, punkt)).stripTrailing().toUpperCase(Locale.ROOT);
        if (GERAETE.contains(stamm)) {
            return true;
        }
        if (stamm.length() == 4 && (stamm.startsWith("COM") || stamm.startsWith("LPT"))) {
            char ziffer = stamm.charAt(3);
            return (ziffer >= '1' && ziffer <= '9') || ziffer == '¹' || ziffer == '²' || ziffer == '³';
        }
        return false;
    }

    /**
     * Haengt die Endung an, wenn der Name keine hat, und prueft das Ergebnis. Ein Name mit Punkt traegt eine Endung;
     * sie muss die verlangte sein (Gross- und Kleinschreibung egal), sonst M-16. Strenger als {@link #zulaessig}: Jeder
     * Name mit fuehrendem Punkt ist M-16 (auch ".verborgen" und ".txt"), weil ein Ausgabename immer einen Namen vor
     * der Endung haben soll; {@code zulaessig} laesst solche Namen als Quelle zu.
     *
     * @param name   der Dateiname ohne Ordner
     * @param endung die verlangte Endung ohne Punkt
     * @return der Name mit der verlangten Endung
     * @throws DateiAbgelehnt M-16, wenn der Name eine andere Endung hat oder nicht zulaessig ist
     */
    static String mitEndung(String name, String endung) throws DateiAbgelehnt {
        if (name == null || name.isEmpty() || name.charAt(0) == '.') {
            // ein leerer Name; auch ein Name nur aus Endung (".txt") hat keinen Namen
            throw new DateiAbgelehnt(Ablehnung.ZIEL);
        }
        String ergebnis;
        int punkt = name.lastIndexOf('.');
        if (punkt < 0) {
            ergebnis = name + "." + endung;
        } else if (Dateiformat.kleinAscii(name.substring(punkt + 1)).equals(Dateiformat.kleinAscii(endung))) {
            ergebnis = name;
        } else {
            throw new DateiAbgelehnt(Ablehnung.ZIEL);
        }
        if (!zulaessig(ergebnis)) {
            throw new DateiAbgelehnt(Ablehnung.ZIEL);
        }
        return ergebnis;
    }
}
