package de.skillshield.io;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Optional;

/**
 * Hauptklasse fuer die zweite JVM von {@link TresorAblageOrtTest} (tresor-grundlage T-5, nur Testcode): Sie benutzt
 * die Ablage am Benutzerort, so wie das Programm es tun wird, liest, schreibt drei Byte und liest noch einmal. Die
 * Ausgabe nennt nur feste Woerter und Zahlen, nie einen Pfad.
 *
 * <p><b>Sicherung gegen den echten Benutzerbereich (Nachtrag zu T-5, Punkt 1).</b> Die Probe bekommt zwei Argumente:
 * den erwarteten Heimpfad ({@value #LEER} fuer den leeren Wert) und den echten Heimpfad der Eltern-JVM. Vor jedem
 * Zugriff gilt: Ist {@code user.home} nicht genau der erwartete Pfad, oder ist der erwartete Heimordner derselbe
 * Ordner wie das echte Heim oder enthaelt er es (Vergleich ueber den wirklichen Ort, nicht die Schreibweise), oder
 * laesst sich der wirkliche Ort nicht bestimmen, gibt die Probe das Wort {@value #ABBRUCH} aus und endet mit Code 3,
 * ohne die Ablage auch nur zu erzeugen. Ebenfalls Abbruch, wenn der wirkliche Ort von
 * {@code <erwartetes Heim>\AppData\Local} derselbe ist wie der von {@code <echtes Heim>\AppData\Local} (Verbindungspunkt
 * im Wegwerf-Heim, Nachtrag zu T-5, Durchlauf 3). Ein Heimordner unter dem echten Heim ist erlaubt. Ein relativer oder leerer
 * erwarteter Wert hat keinen Ort (die Ablage kann dann nichts oeffnen); der Vergleich mit dem echten Heim entfaellt
 * dort, der Vergleich mit {@code user.home} bleibt. Der erwartete Heimordner muss vor dem Start existieren.
 */
public final class AblageProbe {

    /** Wort der Ausgabe bei Abbruch der Sicherung. */
    static final String ABBRUCH = "abbruch";

    /** Platzhalter fuer einen leeren erwarteten Heimpfad (ein leeres Argument ist nicht zuverlaessig uebergebbar). */
    static final String LEER = "<leer>";

    private AblageProbe() {
    }

    private static String lesen(TresorAblage ablage) {
        try {
            Optional<byte[]> inhalt = ablage.lesen();
            return inhalt.isPresent() ? "ja:" + inhalt.get().length : "leer";
        } catch (IOException e) {
            return "Fehler:" + e.getMessage();
        }
    }

    /**
     * Wahr, wenn die Probe laufen darf: {@code user.home} ist genau der erwartete Wert, und ein absoluter erwarteter
     * Heimordner ist weder derselbe Ordner wie das echte Heim noch enthaelt er es. Verglichen wird der wirkliche Ort
     * ({@code toRealPath()} beider Pfade und {@code Files.isSameFile}), nicht die Schreibweise; so werden Kurznamen,
     * ein angehaengter Punkt und {@code \\localhost\C$\...} erkannt. Dass der erwartete Pfad unter dem echten Heim
     * liegt, ist erlaubt (der Temp-Ordner liegt unter Windows ueblicherweise im Benutzerprofil). Laesst sich der
     * wirkliche Ort eines der beiden Pfade nicht bestimmen (fehlt, Fehler), ist das Ergebnis {@code false}.
     */
    static boolean darfLaufen(String userHome, String erwartet, String echtesHeim) {
        String soll = LEER.equals(erwartet) ? "" : erwartet;
        if (userHome == null || !userHome.equals(soll)) {
            return false;
        }
        try {
            Path pfad = Path.of(soll);
            if (!pfad.isAbsolute()) {
                return true; // kein Ort: die Ablage kann nichts oeffnen
            }
            Path echt = Path.of(echtesHeim).toRealPath();
            Path erwartetPfad = pfad.toRealPath();
            return !Files.isSameFile(erwartetPfad, echt) && !echt.startsWith(erwartetPfad)
                    && !elternordnerIdentisch(erwartetPfad, echt);
        } catch (IOException | RuntimeException e) {
            return false; // wirklicher Ort nicht bestimmbar: im Zweifel nicht laufen
        }
    }

    /**
     * Zweite Sperre (Nachtrag zu T-5, Durchlauf 3): Wahr, wenn der wirkliche Ort von {@code <erwartetes Heim>\AppData\Local}
     * (sonst {@code .local/share}) derselbe ist wie der von {@code <echtes Heim>\AppData\Local}. Das erkennt ein
     * Wegwerf-Heim, in dem {@code AppData} oder {@code Local} ein Verbindungspunkt auf den echten Ordner ist, obwohl
     * die beiden Heimordner verschieden sind. Fehlt einer der beiden Ordner, kann es keinen Alias geben (falsch);
     * jeder andere Fehler beim Bestimmen des Orts wird weitergereicht (die Probe laeuft dann nicht).
     */
    static boolean elternordnerIdentisch(Path erwartetesHeim, Path echtesHeim) throws IOException {
        Path erwartet = elternordner(erwartetesHeim);
        Path echt = elternordner(echtesHeim);
        Path erwartetWirklich;
        Path echtWirklich;
        try {
            echtWirklich = echt.toRealPath();
            erwartetWirklich = erwartet.toRealPath();
        } catch (NoSuchFileException e) {
            return false;
        }
        return erwartetWirklich.equals(echtWirklich) || Files.isSameFile(erwartetWirklich, echtWirklich);
    }

    private static Path elternordner(Path heim) {
        boolean windows = "\\".equals(heim.getFileSystem().getSeparator());
        return TresorAblage.ordnerUnter(heim, windows).getParent();
    }

    /** Argumente: erwarteter und echter Heimpfad. Gibt drei Zeilen aus: lesen1, schreiben, lesen2. */
    public static void main(String[] args) {
        if (args.length != 2 || !darfLaufen(System.getProperty("user.home"), args[0], args[1])) {
            System.out.print(ABBRUCH + "\n");
            System.out.flush();
            System.exit(3);
            return;
        }
        TresorAblage ablage = TresorAblage.amBenutzerort();
        String eins = lesen(ablage);
        String schreiben;
        try {
            ablage.ersetzen(new byte[] {7, 8, 9});
            schreiben = "OK";
        } catch (IOException e) {
            schreiben = "Fehler:" + e.getMessage();
        }
        String zwei = lesen(ablage);
        System.out.print("lesen1=" + eins + "\nschreiben=" + schreiben + "\nlesen2=" + zwei + "\n");
        System.out.flush();
    }
}
