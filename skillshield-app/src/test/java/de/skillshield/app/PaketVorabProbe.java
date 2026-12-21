package de.skillshield.app;

import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateien;
import de.skillshield.io.Dateiquelle;
import de.skillshield.io.GeladeneDatei;
import de.skillshield.io.PaketVorab;
import de.skillshield.io.Texterkennung;
import java.awt.datatransfer.Clipboard;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Hauptklasse der zweiten JVM der Vorab-Messung von installationspaket T-1 (nur Testcode). Sie schreibt nur Zahlen,
 * Kennungen, Namen der Module und Pruefsummen in die Berichtsdatei, nie einen erkannten Text. Die Modi:
 * <ul>
 *   <li>{@code bilder standard - <Bilderordner> <Bericht>}: der heutige Standardweg ({@code Dateien.laden(q)}).</li>
 *   <li>{@code bilder ort <Ordner> <Bilderordner> <Bericht>}: derselbe Weg mit der Texterkennung an einem anderen
 *       Ort ({@link PaketVorab#texterkennungAm}).</li>
 *   <li>{@code tief <Ordner> <utf8|ansi> <Bericht>}: der Modellordner wird dem Aufruf in der Kodierung uebergeben.</li>
 *   <li>{@code laufzeit <Dokumentenordner> <Bericht>}: Probe fuer ein Laufzeitbild ohne Bildschirm.</li>
 * </ul>
 */
public final class PaketVorabProbe {

    private static final int CODE_AUSNAHME = 3;
    private static final int TAUSEND = 1234;
    private static final int MILLIONEN = 1_000_000;

    private PaketVorabProbe() { }

    /** Wird vom Messtest gestartet. */
    public static void main(String[] args) {
        List<String> bericht = new ArrayList<>();
        try {
            switch (args[0]) {
                case "bilder" -> bilder(args[1], args[2], Path.of(args[3]), bericht);
                case "tief" -> bericht.addAll(PaketVorab.tief(Path.of(args[1]), args[2]));
                case "laufzeit" -> laufzeit(Path.of(args[1]), bericht);
                default -> throw new IllegalArgumentException("Modus");
            }
            if (!"laufzeit".equals(args[0])) {
                module(bericht);
            }
            Files.write(Path.of(args[args.length - 1]), (String.join("\n", bericht) + "\n")
                    .getBytes(StandardCharsets.UTF_8));
        } catch (Throwable e) {
            System.err.println("PROBE-FEHLER: " + e.getClass().getName() + fehlendeKlasse(e));
            System.exit(CODE_AUSNAHME);
        }
        System.exit(0);
    }

    /** Bei fehlenden Klassen oder Modulen steht der Name der Klasse dabei (kein Anwendertext). */
    private static String fehlendeKlasse(Throwable e) {
        return e instanceof LinkageError || e instanceof ClassNotFoundException ? " " + e.getMessage() : "";
    }

    private static String sha256(byte[] bytes) throws java.security.NoSuchAlgorithmException {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }

    private static void module(List<String> bericht) {
        new LinkedHashSet<>(PaketVorab.modulPfade()).forEach(m -> bericht.add("modul=" + m));
    }

    private static void bilder(String modus, String ort, Path ordner, List<String> bericht) throws Exception {
        Texterkennung t = "standard".equals(modus) ? null : PaketVorab.texterkennungAm(Path.of(ort));
        List<Path> dateien;
        try (Stream<Path> s = Files.list(ordner)) {
            dateien = s.sorted().toList();
        }
        long beginn = System.nanoTime();
        boolean erstes = true;
        for (Path datei : dateien) {
            long t0 = System.nanoTime();
            String name = datei.getFileName().toString();
            try {
                Dateiquelle q = Dateiquelle.aus(datei.toString());
                GeladeneDatei d = t == null ? Dateien.laden(q) : Dateien.laden(q, t);
                bericht.add("bild=" + name + ";" + d.text().length() + ";"
                        + sha256(d.text().getBytes(StandardCharsets.UTF_8)));
            } catch (DateiAbgelehnt e) {
                bericht.add("bild=" + name + ";M-" + e.grund().nummer() + ";-");
            }
            if (erstes) {
                bericht.add("millis.erstes=" + (System.nanoTime() - t0) / MILLIONEN);
                erstes = false;
            }
        }
        bericht.add("millis.gesamt=" + (System.nanoTime() - beginn) / MILLIONEN);
        bericht.add("bilder.anzahl=" + dateien.size());
    }

    private static void laufzeit(Path dokumente, List<String> bericht) throws IOException {
        bericht.add("java.runtime.version=" + System.getProperty("java.runtime.version"));
        bericht.add("java.home-endet-auf-laufzeit=" + System.getProperty("java.home").endsWith("laufzeit"));
        bericht.add("charset.windows-1252=" + Charset.isSupported("windows-1252"));
        bericht.add("format.deutsch=" + String.format(Locale.GERMANY, "%,d", TAUSEND));
        System.setProperty("flatlaf.useNativeLibrary", "false");
        SkillShieldApp.oberflaecheEinrichten();
        bericht.add("flatlaf=ok");
        SkillShieldApp.Bausatz bausatz = SkillShieldApp.bauen(new Clipboard("probe-laufzeit"),
                new DateiProbe.ProbeDialoge(), () -> { });
        bericht.add("hauptpanel=" + (bausatz.panel() != null));
        bericht.add("headless=" + java.awt.GraphicsEnvironment.isHeadless());
        List<Path> dateien;
        try (Stream<Path> s = Files.list(dokumente)) {
            dateien = s.sorted().toList();
        }
        for (Path datei : dateien) {
            String name = datei.getFileName().toString();
            try {
                GeladeneDatei d = Dateien.laden(Dateiquelle.aus(datei.toString()));
                bericht.add("dokument=" + name + ";" + d.format() + ";" + d.text().length());
            } catch (DateiAbgelehnt e) {
                bericht.add("dokument=" + name + ";M-" + e.grund().nummer());
            }
        }
        module(bericht);
    }
}
