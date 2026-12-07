package de.skillshield.app.paket;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Die Ergebnisdatei des Probe-Agenten (einsatzreife T-5, nur Testcode; Plan 1.3). Eine Zeile je Ereignis, nie ein
 * Wert aus dem Ticket, einem Passwort oder einem Begriff:
 * <ul>
 *   <li>{@code ok <schritt>}</li>
 *   <li>{@code fehler <schritt>: <fester Grund>}</li>
 *   <li>{@code nicht-geprueft <schritt>: <fester Grund>}</li>
 * </ul>
 * Schrittnamen bestehen aus Kleinbuchstaben, Ziffern und Bindestrich; Gruende aus Buchstaben, Ziffern, Leerzeichen und
 * wenigen Satzzeichen und sind kurz. Alles andere wird nicht geschrieben, sondern durch einen festen Text ersetzt.
 * Das ist nur eine grobe Sperre (sie schliesst Pfade, Adressen, Passwoerter mit Sonderzeichen und Umlaute aus); dass
 * nur feste Texte und Zahlen hineinkommen, liegt an den Aufrufen in {@code Szenarien}, und der Nachweis steht in
 * {@code HauptprobeIT} (Suche nach den Pflichtwerten in allen neuen Dateien). Die Klasse steht auch in der
 * {@code agent.jar}.
 */
final class Protokoll {

    private static final Pattern SCHRITT = Pattern.compile("[a-z0-9-]{1,60}");
    private static final Pattern GRUND = Pattern.compile("[A-Za-z0-9 .,:;()/_-]{1,120}");
    private static final String UNZULAESSIG = "unzulaessiger Schrittname";
    private static final String UNZULAESSIGER_GRUND = "unzulaessiger Grund";

    private Protokoll() {
    }

    /** Die Zeile {@code ok <schritt>}. */
    static String ok(String schritt) {
        return "ok " + schritt(schritt);
    }

    /** Die Zeile {@code fehler <schritt>: <grund>}. */
    static String fehler(String schritt, String grund) {
        return "fehler " + schritt(schritt) + ": " + grund(grund);
    }

    /** Die Zeile {@code nicht-geprueft <schritt>: <grund>}. */
    static String nichtGeprueft(String schritt, String grund) {
        return "nicht-geprueft " + schritt(schritt) + ": " + grund(grund);
    }

    private static String schritt(String name) {
        return name != null && SCHRITT.matcher(name).matches() ? name : UNZULAESSIG;
    }

    private static String grund(String text) {
        return text != null && GRUND.matcher(text).matches() ? text : UNZULAESSIGER_GRUND;
    }

    /** Haengt eine Zeile an die Ergebnisdatei an (UTF-8, LF). */
    static void schreibe(Path datei, String zeile) throws IOException {
        Files.writeString(datei, zeile + "\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                StandardOpenOption.APPEND);
    }

    /** Alle Zeilen der Ergebnisdatei; leer, wenn es sie nicht gibt. */
    static List<String> lesen(Path datei) throws IOException {
        return Files.exists(datei) ? Files.readAllLines(datei, StandardCharsets.UTF_8) : List.of();
    }

    /** Ob eine der Zeilen ein Fehler, ein Abbruch oder ein nicht geprueftes Ergebnis ist. */
    static boolean hatMangel(List<String> zeilen) {
        return zeilen.stream().anyMatch(z -> z.startsWith("fehler") || z.startsWith("abbruch")
                || z.startsWith("nicht-geprueft"));
    }
}
