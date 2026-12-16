package de.skillshield.io.bild;

import com.sun.jna.Native;
import de.skillshield.core.model.Finding;
import de.skillshield.io.bild.OcrMessHilfe.Einstellung;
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

/**
 * Startet die zweite JVM der Guetemessung (datei-import-screenshots T-5, V-8, V-12; Plan A-8): erkennt Pruefbilder in
 * einem eigenen Prozess mit eigener Heap-Grenze und eigenen Umgebungsvariablen und liest die Zahlen zurueck, die
 * {@link OcrKindProzess} schreibt. Der Prozess schreibt nur in Dateien unter {@code target}; seine Ausgaben gehen in
 * Dateien, nie in den Testlauf. Nur Testcode.
 */
final class GuetemessungKind {

    /** Zeile je Bild. */
    record Zeile(String name, String masse, String abdruck, int laenge, long dekodierMs, long vorbereitungMs,
            long erkennenMs) { }

    /**
     * Ergebnis eines Laufs.
     *
     * @param zeilen je Bild eine Zeile
     * @param spitzeArbeitsset hoechster Arbeitsspeicher des Prozesses in Bytes (Windows)
     * @param spitzeZugesagt hoechster zugesagter Speicher in Bytes
     * @param heapSpitze hoechster Java-Heap in Bytes
     * @param heapMax Heap-Grenze in Bytes
     * @param kerne Zahl der Prozessoren, die die JVM sieht
     * @param wandMs Gesamtdauer des Prozesses in Millisekunden
     */
    record Lauf(List<Zeile> zeilen, long spitzeArbeitsset, long spitzeZugesagt, long heapSpitze, long heapMax,
            int kerne, long wandMs) {
        /** Abdruecke der Bilder in der Reihenfolge der Bilder. */
        List<String> abdruecke() {
            List<String> l = new ArrayList<>();
            zeilen.forEach(z -> l.add(z.abdruck()));
            return l;
        }
    }

    private GuetemessungKind() { }

    private static String klassenpfad() {
        Set<String> orte = new LinkedHashSet<>();
        try {
            for (Class<?> k : List.of(OcrKindProzess.class, Native.class, Finding.class)) {
                orte.add(Path.of(k.getProtectionDomain().getCodeSource().getLocation().toURI()).toString());
            }
        } catch (URISyntaxException e) {
            throw new IllegalStateException("Fundort nicht lesbar");
        }
        return String.join(java.io.File.pathSeparator, orte);
    }

    /**
     * Startet den Prozess und wartet (hoechstens {@code minuten}).
     *
     * @param name Kennung des Laufs (Dateiname unter {@code target})
     * @param xmx Heap-Grenze der zweiten JVM, zum Beispiel {@code 1g}
     * @param umgebung zusaetzliche Umgebungsvariablen des Prozesses
     */
    static Lauf starte(String name, Einstellung e, List<Path> bilder, String xmx, Map<String, String> umgebung,
            int minuten) {
        Path ordner = OcrMessHilfe.ARBEIT.resolve("kind");
        Path aus = ordner.resolve(name + ".txt");
        Path fehler = ordner.resolve(name + ".err");
        try {
            Files.createDirectories(ordner);
            Files.deleteIfExists(aus);
            List<String> befehl = new ArrayList<>();
            befehl.add(Path.of(System.getProperty("java.home"), "bin", "java").toString());
            befehl.add("-Xmx" + xmx);
            befehl.add("-Djava.awt.headless=true");
            befehl.add("-XX:-UsePerfData");
            // ohne TEMP und TMP darf nichts in den Windows-Ordner fallen: eigener Temp-Ordner unter target
            Path temp = Files.createDirectories(ordner.resolve("temp"));
            befehl.add("-Djava.io.tmpdir=" + temp);
            befehl.add("-cp");
            befehl.add(klassenpfad());
            befehl.add(OcrKindProzess.class.getName());
            befehl.add(e.kennung());
            befehl.add(aus.toString());
            bilder.forEach(b -> befehl.add(b.toString()));
            ProcessBuilder pb = new ProcessBuilder(befehl);
            // Umgebung leeren: nichts vom Testprozess (Pfade, Optionen, Benutzerordner) gelangt in das Kind. Windows
            // braucht SystemRoot, damit die DLLs des Systems gefunden werden; sonst nur, was der Aufruf nennt.
            Map<String, String> env = pb.environment();
            String systemRoot = env.get("SystemRoot");
            env.clear();
            if (systemRoot != null) {
                env.put("SystemRoot", systemRoot);
            }
            env.putAll(umgebung);
            pb.redirectErrorStream(false);
            pb.redirectOutput(ordner.resolve(name + ".out").toFile());
            pb.redirectError(fehler.toFile());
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
                return lesen(Files.readAllLines(aus), wand);
            } finally {
                beenden(p);
            }
        } catch (IOException ex) {
            throw new UncheckedIOException("Kindprozess nicht ausfuehrbar", ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("unterbrochen");
        }
    }

    /** Beendet das Kind, solange es lebt (Frist, Unterbrechung, Fehler), und wartet auf sein Ende. */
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

    private static long zahl(String s) {
        return "-".equals(s) ? -1 : Long.parseLong(s);
    }

    private static Lauf lesen(List<String> zeilen, long wand) {
        List<Zeile> l = new ArrayList<>();
        long ws = -1;
        long pf = -1;
        long heap = -1;
        long max = -1;
        int kerne = 0;
        for (String z : zeilen) {
            String[] f = z.split("\t");
            if (f[0].equals("SPITZE")) {
                ws = zahl(f[1]);
                pf = zahl(f[2]);
                heap = zahl(f[3]);
                max = zahl(f[4]);
                kerne = (int) zahl(f[5]);
            } else {
                l.add(new Zeile(f[0], f[1], f[2], Integer.parseInt(f[3]), zahl(f[4]), zahl(f[5]), zahl(f[6])));
            }
        }
        return new Lauf(l, ws, pf, heap, max, kerne, wand);
    }
}
