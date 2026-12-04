package de.skillshield.io;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.Assumptions;

/**
 * Gemeinsame Hilfen der Datei-Tests des Tresors (tresor-grundlage T-5, nur Testcode): synthetische Inhalte,
 * Verbindungspunkte ({@code mklink /J}, braucht keine Administratorrechte) und symbolische Links mit Annahme
 * ("nicht geprueft", wenn nicht anlegbar), Ordnerinhalt. Alles arbeitet nur in dem Ordner, den der Test
 * uebergibt (immer {@code @TempDir}); nichts beruehrt den echten Benutzerbereich.
 */
final class TresorDateiTestHilfe {

    static final LinkOption[] OHNE_FOLGEN = {LinkOption.NOFOLLOW_LINKS};

    private TresorDateiTestHilfe() {
    }

    static boolean windows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
    }

    /** Synthetischer, erfundener Inhalt der Laenge {@code laenge}; verschiedene {@code muster} geben verschiedene. */
    static byte[] inhalt(int laenge, int muster) {
        byte[] daten = new byte[laenge];
        for (int i = 0; i < laenge; i++) {
            daten[i] = (byte) (31 * i + 7 * muster + 3);
        }
        return daten;
    }

    static boolean gleich(byte[] a, byte[] b) {
        return Arrays.equals(a, b);
    }

    /** Die Namen aller Eintraege des Ordners, sortiert. */
    static List<String> namen(Path ordner) throws IOException {
        try (Stream<Path> s = Files.list(ordner)) {
            return s.map(p -> p.getFileName().toString()).sorted().toList();
        }
    }

    /** Die Namen aller Eintraege des Ordners, die dem Namensmuster der Zwischendateien entsprechen. */
    static List<String> zwischendateien(Path ordner) throws IOException {
        return namen(ordner).stream().filter(TresorSchreibstelle::istZwischendateiname).toList();
    }

    /**
     * Legt mit {@code mklink /J} einen Verbindungspunkt an; sonst "nicht geprueft" (Annahme). Der Aufrufer loescht den
     * Punkt im {@code finally} mit {@link Files#delete(Path)} (das loescht nur den Punkt, nie das Ziel).
     */
    static Path verbindungspunkt(Path punkt, Path ziel) throws Exception {
        Assumptions.assumeTrue(windows(), "keine Windows-Junction auf diesem System: nicht geprueft");
        Assumptions.assumeTrue((punkt.toString() + ziel).chars().noneMatch(c -> "&|<>^%\"!".indexOf(c) >= 0),
                "TempDir-Pfad mit cmd-Metazeichen: nicht ausfuehrbar");
        Process prozess = new ProcessBuilder("cmd", "/c", "mklink", "/J", punkt.toString(), ziel.toString())
                .redirectErrorStream(true).start();
        boolean fertig = prozess.waitFor(30, TimeUnit.SECONDS);
        if (!fertig) {
            prozess.destroyForcibly();
            prozess.waitFor(10, TimeUnit.SECONDS);
        }
        Assumptions.assumeTrue(fertig, "mklink nicht rechtzeitig fertig: nicht ausfuehrbar");
        prozess.getInputStream().readAllBytes();
        Assumptions.assumeTrue(prozess.exitValue() == 0 && Files.exists(punkt, OHNE_FOLGEN),
                "Junction nicht anlegbar: nicht geprueft");
        return punkt;
    }

    /** Symbolische Links nur mit Annahme: ohne Sonderrecht (Windows) nicht anlegbar, dann "nicht geprueft". */
    static Path symbolischerLink(Path link, Path ziel) {
        try {
            return Files.createSymbolicLink(link, ziel);
        } catch (IOException | UnsupportedOperationException | SecurityException e) {
            Assumptions.abort("symbolischer Link nicht anlegbar: nicht geprueft");
            return link;
        }
    }
}
