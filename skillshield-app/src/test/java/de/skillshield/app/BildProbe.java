package de.skillshield.app;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateien;
import de.skillshield.io.Dateiquelle;
import de.skillshield.io.FesteTexterkennung;
import de.skillshield.io.GeladeneDatei;
import de.skillshield.ui.logik.DateiAuftrag;
import de.skillshield.ui.logik.Rueckfrage;
import de.skillshield.ui.logik.ScanAuftrag;
import de.skillshield.ui.logik.Sitzung;
import java.awt.Window;
import java.awt.datatransfer.Clipboard;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import javax.imageio.spi.IIORegistry;
import javax.imageio.spi.ImageReaderSpi;

/**
 * Hauptklasse der zweiten JVM der Bild-ITs von datei-import-screenshots T-12a ({@code BildFestigkeitIT},
 * {@code BildProtokollIT}, {@code BildLeserIT}). Alle Modi benutzen eine <b>feste Ausgabe der Texterkennung</b>
 * ({@code FesteTexterkennung}): Es wird nie echt erkannt, und keine native Bibliothek wird geladen. Der Standardweg
 * des Programms am festen Ort kommt nie vor (er gehört zu T-12b).
 *
 * <p>Die Probe schreibt auf Erfolg weder auf die Konsole noch auf die Platte (außer dem Bericht, wenn der Test ihn
 * mit {@code bericht=<Datei>} bestellt) und endet dann mit Code 0. Ein Fehlschlag meldet nur den Schritt (Code 4)
 * oder die Klasse der Ausnahme (Code 3), nie eine Marke. Die Modi und ihre Argumente:
 * <ul>
 *   <li>{@code festigkeit <Ordner> <Liste>}: AK-40 [L], AK-58. Die Liste hat je Zeile
 *       {@code Gruppe|Name|zulaessig}.</li>
 *   <li>{@code protokoll <Quellordner> <Zielordner> <verboten> [Schlüssel=Wert ...]}: AK-55, AK-57. Die Marken in
 *       {@code verboten} (durch Komma getrennt; die erste ist die Marke im erkannten Text) dürfen nirgends
 *       erscheinen.</li>
 *   <li>{@code verweise <Quellordner> <Zielordner> <Fallenordner>}: AK-62, AK-56 (Teil Netz und Prozess).</li>
 *   <li>{@code leser}: Liste der angemeldeten Bildleser des JDK (Ausgabe {@code leser=Klasse|jdk=Wahrheitswert}).</li>
 *   <li>{@code fremd <Klassenordner> <Quellordner>}: ein fremder Anbieter mit dem Klassennamen des JDK-Anbieters.</li>
 * </ul>
 * Nur Testcode.
 */
public final class BildProbe {

    /** Modus der Festigkeit (AK-40 [L], AK-58). */
    public static final String MODUS_FESTIGKEIT = "festigkeit";
    /** Modus der Ströme und des Protokolls (AK-55, AK-57). */
    public static final String MODUS_PROTOKOLL = "protokoll";
    /** Modus der Verweise in Metadaten (AK-62). */
    public static final String MODUS_VERWEISE = "verweise";
    /** Modus der Liste der Bildleser. */
    public static final String MODUS_LESER = "leser";
    /** Modus des fremden Anbieters. */
    public static final String MODUS_FREMD = "fremd";

    /** Schlüssel für den Bericht (Datei, in die die Probe Zahlen schreibt). */
    public static final String SCHLUESSEL_BERICHT = "bericht";
    /** Schlüssel der Liste des Prüfstands im Modus {@code protokoll}. */
    public static final String SCHLUESSEL_LISTE = "liste";
    /** Schlüssel des Ordners der Prüfstandsdateien im Modus {@code protokoll}. */
    public static final String SCHLUESSEL_ORDNER = "ordner";
    /** Schlüssel der Gegenprobe (die Probe erzeugt absichtlich eine verbotene Ausgabe). */
    public static final String SCHLUESSEL_GEGENPROBE = "gegenprobe";
    /** Gegenprobe: die Marke geht auf den Fehlerstrom des Prozesses. */
    public static final String GEGENPROBE_STROM = "strom";
    /** Gegenprobe: die Marke geht an das Protokollsystem. */
    public static final String GEGENPROBE_PROTOKOLL = "protokoll";

    /** Code bei einer Ausnahme. */
    public static final int CODE_AUSNAHME = 3;
    /** Code bei einer gescheiterten Prüfung. */
    public static final int CODE_PRUEFUNG = 4;
    /** Name des Anbieters des PNG-Lesers im JDK. */
    public static final String ANBIETER_PNG = "com.sun.imageio.plugins.png.PNGImageReaderSpi";
    /** Die Marke im erkannten Text der Modi {@code festigkeit}, {@code verweise} und {@code fremd}. */
    public static final String TEXT_MARKE = "festigkeit.marker-kiefer@example.org";

    private static final int LADEN_OHNE_AUFTRAG = -1;
    private static final int LADEN_UNVORGESEHEN = -2;
    private static final String TRENNER_LISTE = "\\|";
    private static final String GELADEN = "GELADEN";
    private static final AtomicInteger UNGEFANGEN = new AtomicInteger();

    private BildProbe() { }

    /** Wird vom Prüfprozess gestartet. */
    public static void main(String[] args) {
        String[] schritt = {"start"};
        Thread.setDefaultUncaughtExceptionHandler((faden, fehler) -> UNGEFANGEN.incrementAndGet());
        try {
            switch (args[0]) {
                case MODUS_FESTIGKEIT -> festigkeit(Path.of(args[1]), Path.of(args[2]), schritt);
                case MODUS_PROTOKOLL -> protokoll(args, schritt);
                case MODUS_VERWEISE -> verweise(Path.of(args[1]), Path.of(args[2]), Path.of(args[3]), schritt);
                case MODUS_LESER -> leser();
                case MODUS_FREMD -> fremd(Path.of(args[1]), Path.of(args[2]), schritt);
                default -> pruefe(false, "unbekannter-modus", schritt);
            }
        } catch (Throwable e) {
            System.err.println("PROBE-FEHLER im Schritt " + schritt[0] + ": " + e.getClass().getName());
            System.exit(CODE_AUSNAHME);
        }
        pruefe(UNGEFANGEN.get() == 0, "keine-ungefangene-ausnahme", schritt);
        System.exit(0);
    }

    private static void pruefe(boolean bedingung, String schritt, String[] aktuell) {
        aktuell[0] = schritt;
        if (!bedingung) {
            System.err.println("PROBE-FEHLER im Schritt " + schritt);
            System.exit(CODE_PRUEFUNG);
        }
    }

    // ------------------------------------------------------------------------------------------------ Laden

    /**
     * Lädt eine Datei wie das Programm und gibt aus, wie es endete: 0 geladen, sonst die Nummer der Meldung;
     * {@code -1}, wenn es nicht einmal zu einem Auftrag kam, und {@code -2} bei einem unvorgesehenen Fehler (der der
     * Sitzung gemeldet wird wie im Programm).
     */
    static int laden(Sitzung sitzung, DateiProbe.ProbeDialoge dialoge, Path datei) {
        dialoge.oeffnen.add(datei.toString());
        Optional<DateiAuftrag> auftrag = sitzung.dateiOeffnenAnfordern("");
        if (auftrag.isEmpty()) {
            return LADEN_OHNE_AUFTRAG;
        }
        DateiAuftrag a = auftrag.get();
        try {
            sitzung.dateiAbgeschlossen(a, a.ausfuehren());
            return 0;
        } catch (DateiAbgelehnt e) {
            sitzung.dateiAbgelehnt(a, e);
            return e.grund().nummer();
        } catch (RuntimeException e) {
            sitzung.dateiFehlgeschlagen(a, e);
            return LADEN_UNVORGESEHEN;
        }
    }

    /** Scannt den geladenen Text (der Dateimodus scannt nie das Feld). */
    static void scanne(Sitzung sitzung) {
        ScanAuftrag scan = sitzung.scanAnfordern("").orElseThrow();
        sitzung.scanAbgeschlossen(scan, scan.ausfuehren());
    }

    /** Die Ordnernamen der Dateien eines Ordners mit dem Vorsatz, sortiert. */
    private static List<Path> dateienMitVorsatz(Path ordner, String vorsatz) throws IOException {
        try (Stream<Path> s = Files.list(ordner)) {
            return s.filter(p -> p.getFileName().toString().startsWith(vorsatz)).sorted().toList();
        }
    }

    /** Der Ausgang einer Datei als Text: {@code GELADEN} oder {@code M-n}. */
    private static String ausgang(int grund) {
        return grund == 0 ? GELADEN : "M-" + grund;
    }

    // ------------------------------------------------------------------------------------------------ Festigkeit

    private static void festigkeit(Path ordner, Path liste, String[] schritt) throws IOException {
        DateiProbe.ProbeDialoge dialoge = new DateiProbe.ProbeDialoge();
        FesteTexterkennung erkennung = FesteTexterkennung.fest(DateiProbe.bildText(TEXT_MARKE));
        Sitzung sitzung = DateiProbe.bildSitzung(new Clipboard("probe-festigkeit"), dialoge, erkennung);
        // Ein geladener Stand mit Funden, damit "Zustand nach einer Ablehnung unverändert" etwas bedeutet
        schritt[0] = "grundstand";
        pruefe(laden(sitzung, dialoge, ordner.resolve("basis.png")) == 0, "grundstand-geladen", schritt);
        scanne(sitzung);
        pruefe(!sitzung.zeilen().isEmpty(), "grundstand-funde", schritt);

        Map<String, Map<String, Integer>> statistik = listeDurchlaufen(sitzung, dialoge, ordner, liste, schritt);
        for (Map.Entry<String, Map<String, Integer>> e : statistik.entrySet()) {
            System.out.println(e.getKey() + " " + e.getValue());
        }
        System.out.println("headless=" + java.awt.GraphicsEnvironment.isHeadless());
        System.out.println("fenster=" + Window.getWindows().length);
        System.out.println("erkennungen=" + erkennung.aufrufe());
    }

    /**
     * Lädt jede Datei der Liste nacheinander über die Sitzung und prüft sie gegen die zulässigen Ausgänge: genau
     * eine Meldung bei einer Ablehnung, der Zustand danach unverändert, bei einem Erfolg ein neuer Stand. Gibt je
     * Gruppe die Zahl der Ausgänge zurück.
     */
    private static Map<String, Map<String, Integer>> listeDurchlaufen(Sitzung sitzung,
            DateiProbe.ProbeDialoge dialoge, Path ordner, Path liste, String[] schritt) throws IOException {
        return listeDurchlaufen(sitzung, dialoge, ordner, liste, schritt, null);
    }

    /**
     * Wie oben. Mit {@code abweichungen} (T-12b, echte Erkennung) bricht ein Ausgang außerhalb des Sollwerts nicht ab,
     * sondern wird als {@code Name|Soll|Ausgang} in die Liste geschrieben; alle anderen Prüfungen bleiben hart.
     */
    static Map<String, Map<String, Integer>> listeDurchlaufen(Sitzung sitzung, DateiProbe.ProbeDialoge dialoge,
            Path ordner, Path liste, String[] schritt, List<String> abweichungen) throws IOException {
        Map<String, Map<String, Integer>> statistik = new TreeMap<>();
        int nr = 0;
        for (String zeile : Files.readAllLines(liste, StandardCharsets.UTF_8)) {
            String[] teile = zeile.split(TRENNER_LISTE, -1);
            String gruppe = teile[0];
            List<String> zulaessig = Arrays.asList(teile[2].split(","));
            nr++;
            String name = gruppe + "-" + nr;
            int fehlerVorher = dialoge.fehler.size();
            long standVorher = sitzung.dateiStand();
            GeladeneDatei geladenVorher = sitzung.geladeneDatei().orElse(null);
            int zeilenVorher = sitzung.zeilen().size();

            int grund = laden(sitzung, dialoge, ordner.resolve(teile[1]));

            pruefe(grund >= 0, name + "-ohne-meldung-oder-unvorgesehen", schritt);
            if (abweichungen == null) {
                pruefe(zulaessig.contains(ausgang(grund)), name + "-sollwert", schritt);
            } else if (!zulaessig.contains(ausgang(grund))) {
                abweichungen.add(teile[1] + "|" + teile[2] + "|" + ausgang(grund));
            }
            if (grund == 0) {
                pruefe(dialoge.fehler.size() == fehlerVorher, name + "-geladen-ohne-meldung", schritt);
                pruefe(sitzung.dateiStand() != standVorher, name + "-neuer-stand", schritt);
                scanne(sitzung);
            } else {
                pruefe(dialoge.fehler.size() == fehlerVorher + 1, name + "-genau-eine-meldung", schritt);
                pruefe(sitzung.dateiStand() == standVorher, name + "-stand-unveraendert", schritt);
                pruefe(sitzung.geladeneDatei().orElse(null) == geladenVorher, name + "-datei-unveraendert",
                        schritt);
                pruefe(sitzung.zeilen().size() == zeilenVorher, name + "-funde-unveraendert", schritt);
            }
            statistik.computeIfAbsent(gruppe, g -> new TreeMap<>()).merge(ausgang(grund), 1, Integer::sum);
        }
        return statistik;
    }

    // ------------------------------------------------------------------------------------------------ Protokoll

    /** Sammelt jeden Eintrag des Protokollsystems (Logger, Stufe, Text, Parameter, Ausnahmen) als eine Zeile. */
    static final class Haken extends Handler {
        final List<String> zeilen = new CopyOnWriteArrayList<>();

        @Override
        public void publish(LogRecord eintrag) {
            StringBuilder b = new StringBuilder();
            b.append(eintrag.getLoggerName()).append(' ').append(eintrag.getLevel()).append(' ')
                    .append(eintrag.getMessage());
            if (eintrag.getParameters() != null) {
                for (Object p : eintrag.getParameters()) {
                    b.append(' ').append(p);
                }
            }
            for (Throwable t = eintrag.getThrown(); t != null; t = t.getCause()) {
                b.append(' ').append(t.getClass().getName()).append(' ').append(t.getMessage());
            }
            zeilen.add(b.toString());
        }

        @Override
        public void flush() { }

        @Override
        public void close() { }
    }

    private static Map<String, String> optionen(String[] args, int ab) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = ab; i < args.length; i++) {
            int gleich = args[i].indexOf('=');
            m.put(args[i].substring(0, gleich), args[i].substring(gleich + 1));
        }
        return m;
    }

    private static void protokoll(String[] args, String[] schritt) throws IOException {
        Path quellen = Path.of(args[1]);
        Path ziele = Path.of(args[2]);
        List<String> verboten = new ArrayList<>(Arrays.asList(args[3].split(",")));
        verboten.add(quellen.toString());
        verboten.add(ziele.toString());
        Map<String, String> optionen = optionen(args, 4);
        Haken haken = new Haken();
        Logger wurzel = Logger.getLogger("");
        wurzel.setLevel(Level.ALL);
        wurzel.addHandler(haken);
        Logger.getLogger("probe.selbsttest").fine("selbsttest");
        pruefe(haken.zeilen.size() == 1, "protokoll-haken-sieht-eintraege", schritt);

        DateiProbe.ProbeDialoge dialoge = new DateiProbe.ProbeDialoge();
        Clipboard ablage = new Clipboard("probe-protokoll");
        FesteTexterkennung erkennung = FesteTexterkennung.fest(DateiProbe.bildText(verboten.get(0)));
        Sitzung sitzung = DateiProbe.bildSitzung(ablage, dialoge, erkennung);
        List<String> ausgaben = new ArrayList<>();

        schritt[0] = "gueltige-bilder";
        List<Path> bilder = dateienMitVorsatz(quellen, "bild-");
        pruefe(bilder.size() >= 2, "bilder-vorhanden", schritt);
        for (Path bild : bilder) {
            String name = bild.getFileName().toString();
            pruefe(laden(sitzung, dialoge, bild) == 0, "geladen", schritt);
            scanne(sitzung);
            ausgaben.add(sitzung.dateibericht().orElse(""));
            ausgaben.add(sitzung.geladeneDatei().orElseThrow().toString());
            Path ziel = ziele.resolve(DateiProbe.zielName("aus-", name));
            dialoge.speichern.add(ziel.toString());
            ausfuehrenWieProgramm(sitzung, sitzung.dateiSpeichernAnfordern());
            pruefe(Files.isRegularFile(ziel), "gespeichert", schritt);
            dialoge.nein.add(Rueckfrage.ZIEL_ERSETZEN);
            dialoge.speichern.add(ziel.toString());
            ausfuehrenWieProgramm(sitzung, sitzung.dateiSpeichernAnfordern());
            dialoge.nein.add(Rueckfrage.TEXTERKENNUNG);
            ausfuehrenWieProgramm(sitzung, sitzung.dateiSpeichernAnfordern());
            dialoge.speichern.clear();
            dialoge.nein.clear();
            ausgaben.add(sitzung.statusleiste().meldung());
        }

        schritt[0] = "fehlerfaelle";
        for (String vorsatz : List.of("defekt-", "klein-", "fremd-")) {
            for (Path datei : dateienMitVorsatz(quellen, vorsatz)) {
                int fehlerVorher = dialoge.fehler.size();
                laden(sitzung, dialoge, datei);
                pruefe(dialoge.fehler.size() == fehlerVorher + 1, "fehlerfall-eine-meldung", schritt);
                ausgaben.add(sitzung.statusleiste().meldung());
            }
        }
        int fehlerVorher = dialoge.fehler.size();
        laden(sitzung, dialoge, quellen.resolve("fehlt-" + verboten.get(1) + ".png"));
        pruefe(dialoge.fehler.size() == fehlerVorher + 1, "fehlende-datei-eine-meldung", schritt);

        DateiProbe.erkennungAblehnungen(bilder.get(0), ablage, dialoge, verboten.get(0), schritt);

        if (optionen.containsKey(SCHLUESSEL_LISTE)) {
            Map<String, Map<String, Integer>> statistik = listeDurchlaufen(sitzung, dialoge,
                    Path.of(optionen.get(SCHLUESSEL_ORDNER)), Path.of(optionen.get(SCHLUESSEL_LISTE)), schritt);
            ausgaben.add(statistik.toString());
        }
        ausgaben.addAll(dialoge.fehler);
        ausgaben.add(sitzung.statusleiste().meldung());
        ausgaben.add(sitzung.toString());
        ausgaben.add(sitzung.geladeneDatei().map(GeladeneDatei::toString).orElse(""));

        if (GEGENPROBE_STROM.equals(optionen.get(SCHLUESSEL_GEGENPROBE))) {
            System.err.println(verboten.get(0));
        }
        if (GEGENPROBE_PROTOKOLL.equals(optionen.get(SCHLUESSEL_GEGENPROBE))) {
            Logger.getLogger("probe.gegenprobe").info(verboten.get(0));
        }

        schritt[0] = "ausgaben-ohne-marken";
        for (String text : ausgaben) {
            pruefe(ohne(verboten, text), "ausgabe-ohne-marke", schritt);
        }
        List<String> eintraege = new ArrayList<>(haken.zeilen);
        pruefe(eintraege.stream().allMatch(z -> ohne(verboten, z)), "protokoll-ohne-marke", schritt);
        bericht(optionen, List.of("protokoll.eintraege=" + eintraege.size(), "ausgaben.geprueft=" + ausgaben.size(),
                "erkennungen=" + erkennung.aufrufe()));
    }

    static boolean ohne(List<String> verboten, String text) {
        return verboten.stream().noneMatch(text::contains);
    }

    private static void bericht(Map<String, String> optionen, List<String> zeilen) throws IOException {
        String datei = optionen.get(SCHLUESSEL_BERICHT);
        if (datei != null) {
            Files.write(Path.of(datei), (String.join("\n", zeilen) + "\n").getBytes(StandardCharsets.UTF_8));
        }
    }

    /** Führt die Aufträge wie das Programm aus (Ablehnung und Fehler werden gemeldet). */
    static void ausfuehrenWieProgramm(Sitzung sitzung, Optional<DateiAuftrag> auftrag) {
        Optional<DateiAuftrag> aktuell = auftrag;
        while (aktuell.isPresent()) {
            DateiAuftrag a = aktuell.get();
            try {
                aktuell = sitzung.dateiAbgeschlossen(a, a.ausfuehren());
            } catch (DateiAbgelehnt e) {
                sitzung.dateiAbgelehnt(a, e);
                aktuell = Optional.empty();
            } catch (RuntimeException e) {
                sitzung.dateiFehlgeschlagen(a, e);
                aktuell = Optional.empty();
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ Verweise

    private static List<String> inhalt(Path ordner) throws IOException {
        try (Stream<Path> s = Files.walk(ordner)) {
            return s.map(p -> ordner.relativize(p) + ":" + (Files.isRegularFile(p) ? bytesAlsText(p) : "Ordner"))
                    .sorted().toList();
        }
    }

    private static String bytesAlsText(Path datei) {
        try {
            return Arrays.hashCode(Files.readAllBytes(datei)) + "/" + Files.size(datei);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static void verweise(Path quellen, Path ziele, Path fallen, String[] schritt) throws IOException {
        int[] vorher = DateiProbe.netzVorbereiten(schritt);
        DateiProbe.ProbeDialoge dialoge = new DateiProbe.ProbeDialoge();
        FesteTexterkennung erkennung = FesteTexterkennung.fest(DateiProbe.bildText(TEXT_MARKE));
        Sitzung sitzung = DateiProbe.bildSitzung(new Clipboard("probe-verweise"), dialoge, erkennung);
        List<String> fallenVorher = inhalt(fallen);
        List<String> quellenVorher = inhalt(quellen);
        List<Path> bilder = dateienMitVorsatz(quellen, "bild-");
        pruefe(bilder.size() >= 2 && !fallenVorher.isEmpty(), "verweise-vorhanden", schritt);

        for (Path bild : bilder) {
            schritt[0] = "verweise-laden";
            pruefe(laden(sitzung, dialoge, bild) == 0, "geladen", schritt);
            scanne(sitzung);
            Path ziel = ziele.resolve(DateiProbe.zielName("aus-", bild.getFileName().toString()));
            dialoge.speichern.add(ziel.toString());
            ausfuehrenWieProgramm(sitzung, sitzung.dateiSpeichernAnfordern());
            pruefe(Files.isRegularFile(ziel), "gespeichert", schritt);
        }
        pruefe(dialoge.fehler.isEmpty(), "ohne-meldung", schritt);
        pruefe(inhalt(quellen).equals(quellenVorher), "quellen-unveraendert", schritt);
        pruefe(inhalt(fallen).equals(fallenVorher), "fallen-unveraendert", schritt);
        pruefe(de.skillshield.app.NetzHaken.AUFLOESUNGEN.get() == vorher[0], "keine-aufloesung", schritt);
        pruefe(DateiProbe.PROXY_AUSWAHLEN.get() == vorher[1], "keine-verbindung", schritt);
        pruefe(ProcessHandle.current().children().count() == vorher[2], "kein-kindprozess", schritt);
    }

    // ------------------------------------------------------------------------------------------------ Leser

    private static void leser() {
        Iterator<ImageReaderSpi> it = IIORegistry.getDefaultInstance().getServiceProviders(ImageReaderSpi.class, true);
        List<String> zeilen = new ArrayList<>();
        while (it.hasNext()) {
            ImageReaderSpi anbieter = it.next();
            zeilen.add("leser=" + anbieter.getClass().getName() + "|jdk="
                    + (anbieter.getClass().getModule() == ImageIO.class.getModule()));
        }
        zeilen.stream().sorted().forEach(System.out::println);
    }

    /** Ein Klassenlader, der den fremden Anbieter vor dem JDK findet (die Klasse hat denselben Namen). */
    private static final class FremderLader extends URLClassLoader {
        FremderLader(URL[] urls) {
            super(urls, ClassLoader.getPlatformClassLoader());
        }

        @Override
        protected Class<?> loadClass(String name, boolean aufloesen) throws ClassNotFoundException {
            synchronized (getClassLoadingLock(name)) {
                Class<?> c = findLoadedClass(name);
                if (c == null && name.equals(ANBIETER_PNG)) {
                    c = findClass(name);
                }
                if (c != null) {
                    if (aufloesen) {
                        resolveClass(c);
                    }
                    return c;
                }
                return super.loadClass(name, aufloesen);
            }
        }
    }

    private static void fremd(Path klassen, Path quellen, String[] schritt) throws Exception {
        Path bild = quellen.resolve("basis.png");
        FesteTexterkennung erkennung = FesteTexterkennung.fest(DateiProbe.bildText(TEXT_MARKE));
        IIORegistry registry = IIORegistry.getDefaultInstance();
        Class<?> fremdeKlasse = Class.forName(ANBIETER_PNG, true, new FremderLader(new URL[] {
            klassen.toUri().toURL()}));
        pruefe(fremdeKlasse.getModule() != ImageIO.class.getModule(), "fremd-anderes-modul", schritt);
        ImageReaderSpi fremd = (ImageReaderSpi) fremdeKlasse.getDeclaredConstructor().newInstance();
        ImageReaderSpi jdk = jdkAnbieter(registry);
        pruefe(jdk != null && jdk.getClass() != fremdeKlasse, "jdk-anbieter-gefunden", schritt);
        registry.registerServiceProvider(fremd);
        pruefe(registry.contains(fremd), "fremd-angemeldet", schritt);

        // Beide angemeldet: das Bild wird mit dem Leser des JDK geladen, der fremde wird nie benutzt
        pruefe(ladenOhneSitzung(bild, erkennung) == 0, "fremd-und-jdk-geladen", schritt);
        pruefe(erzeugt(fremdeKlasse) == 0, "fremd-nie-benutzt", schritt);

        // Nur der fremde: es gibt keinen zulässigen Leser, das Bild wird mit M-7 abgelehnt und nie mit ihm gelesen
        pruefe(registry.deregisterServiceProvider(jdk, ImageReaderSpi.class), "jdk-abgemeldet", schritt);
        try {
            pruefe(ladenOhneSitzung(bild, erkennung) == Ablehnung.UNGUELTIG.nummer(), "nur-fremd-m7", schritt);
            pruefe(erzeugt(fremdeKlasse) == 0, "fremd-auch-dann-nie-benutzt", schritt);
        } finally {
            registry.registerServiceProvider(jdk);
        }
        pruefe(ladenOhneSitzung(bild, erkennung) == 0, "wieder-geladen", schritt);
        pruefe(erzeugt(fremdeKlasse) == 0, "fremd-am-ende-nie-benutzt", schritt);
        // Gegenprobe: Der Zähler zählt, wenn der fremde Anbieter wirklich einen Leser erzeugen soll
        try {
            fremd.createReaderInstance();
        } catch (IOException erwartet) {
            schritt[0] = "zaehler";
        }
        pruefe(erzeugt(fremdeKlasse) == 1, "zaehler-zaehlt", schritt);
    }

    private static ImageReaderSpi jdkAnbieter(IIORegistry registry) {
        Iterator<ImageReaderSpi> it = registry.getServiceProviders(ImageReaderSpi.class, true);
        while (it.hasNext()) {
            ImageReaderSpi a = it.next();
            if (a.getClass().getName().equals(ANBIETER_PNG) && a.getClass().getModule() == ImageIO.class.getModule()) {
                return a;
            }
        }
        return null;
    }

    private static int erzeugt(Class<?> fremdeKlasse) throws ReflectiveOperationException {
        return fremdeKlasse.getField("erzeugt").getInt(null);
    }

    private static int ladenOhneSitzung(Path bild, FesteTexterkennung erkennung) {
        try {
            Dateien.laden(Dateiquelle.aus(bild.toString()), erkennung);
            return 0;
        } catch (DateiAbgelehnt e) {
            return e.grund().nummer();
        }
    }
}
