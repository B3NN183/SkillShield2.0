package de.skillshield.io.bild;

import com.sun.jna.Native;
import de.skillshield.core.model.Finding;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/**
 * Startet die zweite JVM der Messungen mit dem Produkt (datei-import-screenshots T-13, N-146 Nr. 6 und 7): ein
 * eigener Prozess mit eigener Heap-Grenze, leerer Umgebung (nur {@code SystemRoot}, das Windows fuer seine DLLs
 * braucht, und was der Aufruf nennt), Temp-, Heim- und Profilordnern unter {@code target} ({@code user.home}, TEMP,
 * TMP, USERPROFILE, LOCALAPPDATA, APPDATA) ohne Absturzbericht und ohne Speicherabbild bei einem Absturz
 * ({@code -XX:ErrorFile=NUL -XX:-CreateCoredumpOnCrash}); seine Ausgaben gehen in Dateien
 * unter {@code target/datei-messung/t13}, nie in den Testlauf. Gelesen wird nur die Ausgabedatei von
 * {@link BildProduktKind} (Zahlen und Abdruecke). Die Klasse nennt JNA nur, um den Fundort des JAR fuer den
 * Klassenpfad des Kindes zu finden. Nur Testcode.
 */
final class BildKindStart {

    /**
     * Eine Zeile je Bild.
     *
     * @param name Name der Bilddatei
     * @param ausgang GELADEN oder M-Nummer
     * @param abdruck SHA-256 des Textes, gekuerzt
     * @param zeichen die Zahl der Zeichen
     * @param millis die Dauer des Lesens in Millisekunden
     */
    record Zeile(String name, String ausgang, String abdruck, int zeichen, long millis) { }

    /**
     * Das Ergebnis eines Laufs.
     *
     * @param zeilen je Bild eine Zeile
     * @param heapSpitze der hoechste belegte Heap in Bytes
     * @param heapMax die Heap-Grenze in Bytes
     * @param kerne die Zahl der Prozessoren, die die JVM sieht
     * @param haengende die Zahl der haengenden Erkennungsfaeden am Ende
     * @param wandMillis die Dauer des ganzen Prozesses
     * @param heimEintraege die Zahl der Eintraege im Heim-Ordner des Kindes nach dem Lauf (soll 0 sein)
     */
    record Lauf(List<Zeile> zeilen, long heapSpitze, long heapMax, int kerne, int haengende, long wandMillis,
            int heimEintraege) {
        List<String> abdruecke() {
            return zeilen.stream().map(Zeile::abdruck).toList();
        }
    }

    private static final String SPITZE = "SPITZE";
    private static final String SYSTEM_WURZEL = "SystemRoot";

    private BildKindStart() { }

    private static String klassenpfad() {
        Set<String> orte = new LinkedHashSet<>();
        try {
            for (Class<?> k : List.of(BildProduktKind.class, TesseractAnbindung.class, Native.class, Finding.class)) {
                orte.add(Path.of(k.getProtectionDomain().getCodeSource().getLocation().toURI()).toString());
            }
        } catch (URISyntaxException e) {
            throw new IllegalStateException("Fundort nicht lesbar");
        }
        return String.join(java.io.File.pathSeparator, orte);
    }

    /**
     * Startet den Prozess und wartet hoechstens {@code minuten}.
     *
     * @param name Kennung des Laufs (Dateiname unter {@code target})
     * @param xmx Heap-Grenze, zum Beispiel {@code 1g}
     * @param umgebung zusaetzliche Umgebungsvariablen
     * @param bilder die Bilddateien, alle unter {@code target/datei-messung/t13}
     */
    static Lauf starte(String name, String xmx, Map<String, String> umgebung, int minuten, List<Path> bilder) {
        Path ordner = BildProduktKind.ARBEIT.resolve("kind");
        Path aus = ordner.resolve(name + ".txt");
        try {
            Files.createDirectories(ordner);
            Files.deleteIfExists(aus);
            Path temp = Files.createDirectories(ordner.resolve("temp"));
            Path heim = Files.createDirectories(ordner.resolve("heim-" + name));
            List<String> befehl = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java")
                    .toString(), "-Xmx" + xmx, "-Djava.awt.headless=true", "-XX:-UsePerfData",
                    "-XX:-CreateCoredumpOnCrash", "-Djava.io.tmpdir=" + temp, "-Duser.home=" + heim));
            if (System.getProperty("os.name", "").startsWith("Windows")) {
                befehl.add("-XX:ErrorFile=NUL"); // NUL gibt es nur unter Windows
            }
            befehl.addAll(List.of("-cp", klassenpfad(), BildProduktKind.class.getName(), aus.toString()));
            bilder.forEach(b -> befehl.add(b.toString()));
            ProcessBuilder pb = new ProcessBuilder(befehl);
            Map<String, String> env = pb.environment();
            String systemRoot = env.get(SYSTEM_WURZEL);
            env.clear();
            if (systemRoot != null) {
                env.put(SYSTEM_WURZEL, systemRoot);
            }
            env.put("TEMP", temp.toString());
            env.put("TMP", temp.toString());
            env.put("USERPROFILE", heim.toString());
            env.put("LOCALAPPDATA", heim.toString());
            env.put("APPDATA", heim.toString());
            env.putAll(umgebung);
            pb.redirectOutput(ordner.resolve(name + ".out").toFile());
            pb.redirectError(ordner.resolve(name + ".err").toFile());
            long t0 = System.nanoTime();
            Process p = pb.start();
            try {
                if (!p.waitFor(minuten, TimeUnit.MINUTES)) {
                    throw new IllegalStateException("Kindprozess " + name + " hat die Frist ueberschritten");
                }
                long wand = (System.nanoTime() - t0) / 1_000_000;
                if (p.exitValue() != 0 || !Files.isRegularFile(aus)) {
                    throw new IllegalStateException("Kindprozess " + name + " endete mit Code " + p.exitValue());
                }
                return lesen(Files.readAllLines(aus), wand, eintraege(heim));
            } finally {
                beenden(p);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Kindprozess nicht ausfuehrbar", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("unterbrochen");
        }
    }

    /** Beendet den selbst gestarteten Prozess, falls er noch lebt (Frist, Unterbrechung, Fehler). */
    private static void beenden(Process p) {
        if (!p.isAlive()) {
            return;
        }
        p.destroyForcibly();
        try {
            p.waitFor(30, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Die Zahl der Eintraege im Heim-Ordner des Kindes (nur Anzahl, nie Namen). */
    private static int eintraege(Path ordner) throws IOException {
        try (Stream<Path> s = Files.list(ordner)) {
            return (int) s.count();
        }
    }

    private static Lauf lesen(List<String> zeilen, long wand, int heimEintraege) {
        List<Zeile> l = new ArrayList<>();
        long heap = -1;
        long max = -1;
        int kerne = 0;
        int haengende = -1;
        for (String z : zeilen) {
            String[] f = z.split("\t");
            if (f[0].equals(SPITZE)) {
                heap = Long.parseLong(f[1]);
                max = Long.parseLong(f[2]);
                kerne = Integer.parseInt(f[3]);
                haengende = Integer.parseInt(f[4]);
            } else {
                l.add(new Zeile(f[0], f[1], f[2], Integer.parseInt(f[3]), Long.parseLong(f[4])));
            }
        }
        return new Lauf(l, heap, max, kerne, haengende, wand, heimEintraege);
    }
}
