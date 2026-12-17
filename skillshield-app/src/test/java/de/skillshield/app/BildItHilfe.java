package de.skillshield.app;

import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.FesteTexterkennung;
import de.skillshield.io.bild.BildProbeQuellen.Pruefdatei;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Gemeinsame Hilfen der Bild-ITs von datei-import-screenshots T-12a: Klassenpfad der zweiten JVM (gebaute JAR,
 * Testklassen, Test-JAR von io mit {@code FesteTexterkennung}), Namenshaken, Protokoll der geladenen Klassen,
 * Quellordner mit Prüfdateien, Bericht unter {@code target/datei-messung}. Nur Testcode; alle Werte sind erfunden.
 */
final class BildItHilfe {

    /** Der Name der Hauptklasse der Probe. */
    static final String PROBE = "de.skillshield.app.BildProbe";

    private static final String DIENST = "java.net.spi.InetAddressResolverProvider";
    private static final Path MESSUNG = Path.of("target", "datei-messung");

    private BildItHilfe() { }

    /** Die gebaute JAR (nur im Lauf {@code jar-tests} vorhanden). */
    static Path jar() {
        String pfad = System.getProperty("skillshield.jar");
        assertTrue(pfad != null && Files.isRegularFile(Path.of(pfad)),
                "skillshield.jar fehlt (nur im Lauf jar-tests nach package vorhanden)");
        return Path.of(pfad);
    }

    /**
     * Klassenpfad der zweiten JVM: die JAR zuerst (ihre Klassen gehen vor), die Testklassen von app, das Test-JAR
     * von io (für {@code FesteTexterkennung}) und die weiteren Ordner.
     */
    static String klassenpfad(Path... weitere) throws Exception {
        String testklassen = System.getProperty("skillshield.testclasses");
        assertTrue(testklassen != null && Files.isDirectory(Path.of(testklassen)), "Testklassen fehlen");
        List<String> teile = new ArrayList<>(List.of(jar().toString(), testklassen,
                ZweiteJvm.klassenpfadDerKlassen(FesteTexterkennung.class)));
        for (Path p : weitere) {
            teile.add(p.toString());
        }
        return String.join(File.pathSeparator, teile);
    }

    /** Ein Ordner mit der Dienstdatei für den Namenshaken ({@link NetzHaken}); gehört in den Klassenpfad. */
    static Path hakenOrdner(Path wurzel) throws IOException {
        Path spi = Files.createDirectories(wurzel.resolve("spi").resolve("META-INF").resolve("services"));
        Files.writeString(spi.resolve(DIENST), "de.skillshield.app.NetzHaken\n", StandardCharsets.UTF_8);
        return wurzel.resolve("spi");
    }

    /** Startet die Probe im gegebenen Modus; {@code optionen} stehen vor der Hauptklasse. */
    static ZweiteJvm.Ergebnis startProbe(ZweiteJvm jvm, String klassenpfad, List<String> optionen, String... args)
            throws Exception {
        List<String> befehl = new ArrayList<>(optionen);
        befehl.addAll(List.of("-cp", klassenpfad, PROBE));
        befehl.addAll(List.of(args));
        return jvm.starte(befehl);
    }

    /** Die Option, die jede geladene Klasse in die Datei schreibt. */
    static String klassenProtokoll(Path datei) {
        return "-Xlog:class+load=info:file=" + datei;
    }

    /** Die Zeilen des Klassenprotokolls (ISO-8859-1, damit nichts scheitert). */
    static List<String> klassenZeilen(Path datei) throws IOException {
        return Files.readAllLines(datei, StandardCharsets.ISO_8859_1);
    }

    /** Die Zeilen {@code schluessel=wert} einer Ausgabe. */
    static Map<String, String> werte(String ausgabe) {
        Map<String, String> m = new LinkedHashMap<>();
        for (String zeile : ausgabe.split("\\R")) {
            int i = zeile.indexOf('=');
            if (i > 0) {
                m.put(zeile.substring(0, i), zeile.substring(i + 1));
            }
        }
        return m;
    }

    /** Schreibt die Dateien in den Ordner und gibt die Zeilen der Liste ({@code Gruppe|Name|zulaessig}) zurück. */
    static List<String> schreibe(Path ordner, String gruppe, List<Pruefdatei> dateien) throws IOException {
        List<String> liste = new ArrayList<>();
        for (Pruefdatei d : dateien) {
            Files.write(ordner.resolve(d.name()), d.bytes());
            liste.add(gruppe + "|" + d.name() + "|" + d.zulaessig());
        }
        return liste;
    }

    /** Alle Dateien eines Ordners mit Größe und Inhaltsprüfzahl, sortiert (zum Vergleich vorher gegen nachher). */
    static List<String> stand(Path ordner) throws IOException {
        try (Stream<Path> s = Files.walk(ordner)) {
            List<String> l = new ArrayList<>();
            for (Path p : s.sorted().toList()) {
                l.add(ordner.relativize(p) + ":" + (Files.isRegularFile(p) ? Files.size(p) + "/"
                        + java.util.Arrays.hashCode(Files.readAllBytes(p)) : "Ordner"));
            }
            return l;
        }
    }

    /** Schreibt einen Bericht nach {@code target/datei-messung}. */
    static void bericht(String name, List<String> zeilen) throws IOException {
        Files.createDirectories(MESSUNG);
        Files.write(MESSUNG.resolve(name), (String.join("\n", zeilen) + "\n").getBytes(StandardCharsets.UTF_8));
    }
}
