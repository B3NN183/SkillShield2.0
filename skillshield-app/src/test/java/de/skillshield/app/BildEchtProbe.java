package de.skillshield.app;

import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateien;
import de.skillshield.io.Dateiquelle;
import de.skillshield.io.GeladeneDatei;
import de.skillshield.io.ProfilDatei;
import de.skillshield.io.bild.ProzessModule;
import de.skillshield.ui.logik.Rueckfrage;
import de.skillshield.ui.logik.Sitzung;
import de.skillshield.ui.swing.AwtZwischenablage;
import java.awt.Window;
import java.awt.datatransfer.Clipboard;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Hauptklasse der zweiten JVM der [T]-Tests von datei-import-screenshots T-12b (N-136): Alle Modi benutzen die
 * <b>echte Texterkennung des Produkts</b> ({@code Dateien.laden(q)} und die Sitzung mit ihrer Voreinstellung), nie eine
 * feste Ausgabe. Die Probe schreibt auf Erfolg weder auf die Konsole noch auf die Platte außer dem Bericht
 * ({@code Schlüssel=Wert}, eine Zeile je Wert) und endet mit Code 0; ein Fehlschlag meldet nur den Schritt (Code 4)
 * oder die Klasse der Ausnahme (Code 3). Die Modi:
 * <ul>
 *   <li>{@code erkennen <Textdatei> <Bild1> <Bild2> <Bericht>}: Standardweg (AK-33, AK-34, AK-54).</li>
 *   <li>{@code sitzung <Quellen> <Ziele> <Bericht> [basis]}: Laden, Scan, Speichern, Abbruch (AK-54 bis AK-56);
 *       mit {@code basis} ohne Bild, nur die Module des Prozesses als Vergleich.</li>
 *   <li>{@code festigkeit <Ordner> <Liste> <Bericht>}: Prüfstand und Zufallsbilder (AK-40 [T]).</li>
 * </ul>
 * Nur Testcode.
 */
public final class BildEchtProbe {

    /** Modus des Standardwegs. */
    public static final String MODUS_ERKENNEN = "erkennen";
    /** Modus der Sitzung. */
    public static final String MODUS_SITZUNG = "sitzung";
    /** Modus der Festigkeit. */
    public static final String MODUS_FESTIGKEIT = "festigkeit";
    /** Zusatz des Modus {@code sitzung}: nur die Module des Prozesses, ohne Bild. */
    public static final String ZUSATZ_BASIS = "basis";
    /** Code bei einer gescheiterten Prüfung. */
    public static final int CODE_PRUEFUNG = 4;
    /** Code bei einer Ausnahme. */
    public static final int CODE_AUSNAHME = 3;

    /** Die fünf festen Eigenschaften von JNA, die das Produkt beim ersten Bild setzt (N-88). */
    public static final List<String> JNA_EIGENSCHAFTEN = List.of("jna.boot.library.path", "jna.boot.library.name",
            "jna.nosys", "jna.noclasspath", "jna.nounpack");

    /** Marke im Klassenprotokoll: kurz vor dem ersten Bild. */
    public static final String MARKE_VOR_BILD = "BildEchtProbe$MarkeVorBild";
    /** Marke im Klassenprotokoll: gleich nach dem ersten Bild. */
    public static final String MARKE_NACH_BILD = "BildEchtProbe$MarkeNachBild";

    private static final int MINDESTLAENGE_WORT = 8;
    private static final Pattern WORT = Pattern.compile("\\p{L}{" + MINDESTLAENGE_WORT + ",}");
    private static final String GELADEN = "GELADEN";
    private static final int BERICHT_ERKENNEN = 4;
    private static final int BERICHT_SONST = 3;
    private static final String ORDNER_IM_PROGRAMM = "texterkennung";

    private BildEchtProbe() { }

    /** Wird vor dem ersten Bild geladen. */
    static final class MarkeVorBild { }

    /** Wird nach dem ersten Bild geladen. */
    static final class MarkeNachBild { }

    /** Wird vom Prüfprozess gestartet. */
    public static void main(String[] args) {
        String[] schritt = {"start"};
        List<String> bericht = new ArrayList<>();
        try {
            switch (args[0]) {
                case MODUS_ERKENNEN -> erkennen(Path.of(args[1]), Path.of(args[2]), Path.of(args[3]), bericht);
                case MODUS_SITZUNG -> sitzung(args, bericht, schritt);
                case MODUS_FESTIGKEIT -> festigkeit(Path.of(args[1]), Path.of(args[2]), bericht, schritt);
                default -> pruefe(false, "unbekannter-modus", schritt);
            }
            Files.write(Path.of(args[MODUS_ERKENNEN.equals(args[0]) ? BERICHT_ERKENNEN : BERICHT_SONST]),
                    (String.join("\n", bericht) + "\n").getBytes(StandardCharsets.UTF_8));
        } catch (Throwable e) {
            System.err.println("PROBE-FEHLER im Schritt " + schritt[0] + ": " + e.getClass().getName());
            System.exit(CODE_AUSNAHME);
        }
        System.exit(0);
    }

    private static void pruefe(boolean bedingung, String schritt, String[] aktuell) {
        aktuell[0] = schritt;
        if (!bedingung) {
            System.err.println("PROBE-FEHLER im Schritt " + schritt);
            System.exit(CODE_PRUEFUNG);
        }
    }

    private static int anzahl(Path ordner) throws IOException {
        try (Stream<Path> s = Files.list(ordner)) {
            return (int) s.count();
        }
    }

    /** Die Kindprozesse als {@code Kennung:Programmdatei}, sortiert. */
    private static List<String> kinder() {
        return ProcessHandle.current().children()
                .map(h -> h.pid() + ":" + h.info().command().orElse("unbekannt")).sorted().toList();
    }

    private static List<String> module() {
        return new ArrayList<>(new LinkedHashSet<>(ProzessModule.pfade()));
    }

    private static void eigenschaften(String vorsatz, List<String> bericht) {
        for (String name : JNA_EIGENSCHAFTEN) {
            bericht.add(vorsatz + name + "=" + System.getProperty(name));
        }
    }

    private static String ausgang(DateiAbgelehnt e) {
        return "M-" + e.grund().nummer();
    }

    // ------------------------------------------------------------------------------------------------ erkennen

    private static void erkennen(Path textdatei, Path bild1, Path bild2, List<String> bericht)
            throws IOException, ClassNotFoundException {
        Path temp = Path.of(System.getProperty("java.io.tmpdir"));
        eigenschaften("vorher.", bericht);
        bericht.add("kindprozesse.vorher=" + ProcessHandle.current().children().count());
        kinder().forEach(c -> bericht.add("kind.vorher=" + c));
        bericht.add("temp.vorher=" + anzahl(temp));
        try {
            bericht.add("andereformate.format=" + Dateien.laden(Dateiquelle.aus(textdatei.toString())).format());
        } catch (DateiAbgelehnt e) {
            bericht.add("andereformate.format=" + ausgang(e));
        }
        Class.forName(BildEchtProbe.class.getName() + "$MarkeVorBild");
        bild("bild1", bild1, bericht);
        Class.forName(BildEchtProbe.class.getName() + "$MarkeNachBild");
        eigenschaften("nachher.", bericht);
        bericht.add("nachher.jnidispatch.path=" + System.getProperty("jnidispatch.path"));
        bericht.add("temp.nach1=" + anzahl(temp));
        module().forEach(m -> bericht.add("module1=" + m));
        bild("bild2", bild2, bericht);
        bericht.add("temp.nach2=" + anzahl(temp));
        module().forEach(m -> bericht.add("module2=" + m));
        bericht.add("kindprozesse.nachher=" + ProcessHandle.current().children().count());
        kinder().forEach(c -> bericht.add("kind.nachher=" + c));
    }

    private static void bild(String name, Path datei, List<String> bericht) {
        try {
            GeladeneDatei d = Dateien.laden(Dateiquelle.aus(datei.toString()));
            bericht.add(name + ".ergebnis=" + GELADEN);
            bericht.add(name + ".text=" + d.text().replaceAll("\\s+", " ").strip());
        } catch (DateiAbgelehnt e) {
            bericht.add(name + ".ergebnis=" + ausgang(e));
        }
    }

    // ------------------------------------------------------------------------------------------------ sitzung

    private static Sitzung neueSitzung(Clipboard ablage, DateiProbe.ProbeDialoge dialoge) {
        return new Sitzung(TextScanner.standard()::scan, new AwtZwischenablage(ablage), dialoge);
    }

    /** Ob die Zeile des Protokollhakens ({@code Logger STUFE Text}) die Stufe INFO oder höher hat (Konsole). */
    private static boolean abInfo(String zeile) {
        String stufe = zeile.split(" ", 3)[1];
        return Level.parse(stufe).intValue() >= Level.INFO.intValue();
    }

    private static List<String> woerter(String text) {
        Set<String> w = new LinkedHashSet<>();
        Matcher m = WORT.matcher(text);
        while (m.find()) {
            w.add(m.group());
        }
        return new ArrayList<>(w);
    }

    private static void sitzung(String[] args, List<String> bericht, String[] schritt) throws IOException {
        Path quellen = Path.of(args[1]);
        Path ziele = Path.of(args[2]);
        if (args.length > 4 && ZUSATZ_BASIS.equals(args[4])) {
            basis(bericht);
            return;
        }
        int[] vorher = DateiProbe.netzVorbereiten(schritt);
        BildProbe.Haken haken = new BildProbe.Haken();
        Logger wurzel = Logger.getLogger("");
        wurzel.setLevel(Level.ALL);
        wurzel.addHandler(haken);
        Logger.getLogger("probe.selbsttest").fine("selbsttest");
        pruefe(haken.zeilen.size() == 1, "protokoll-haken-sieht-eintraege", schritt);
        DateiProbe.ProbeDialoge dialoge = new DateiProbe.ProbeDialoge();
        Clipboard ablage = new Clipboard("probe-echt");
        Sitzung sitzung = neueSitzung(ablage, dialoge);
        List<String> ausgaben = new ArrayList<>();
        List<String> verboten = new ArrayList<>(List.of(quellen.toString(), ziele.toString()));
        List<Path> bilder;
        try (Stream<Path> s = Files.list(quellen)) {
            bilder = s.filter(p -> p.getFileName().toString().startsWith("bild-")).sorted().toList();
        }
        pruefe(bilder.size() >= 2, "bilder-vorhanden", schritt);
        for (Path bild : bilder) {
            String name = bild.getFileName().toString();
            pruefe(BildProbe.laden(sitzung, dialoge, bild) == 0, "geladen", schritt);
            verboten.addAll(woerter(sitzung.geladeneDatei().orElseThrow().text()));
            BildProbe.scanne(sitzung);
            pruefe(!sitzung.zeilen().isEmpty(), "funde", schritt);
            ausgaben.add(sitzung.dateibericht().orElse(""));
            ausgaben.add(sitzung.geladeneDatei().orElseThrow().toString());
            Path ziel = ziele.resolve(DateiProbe.zielName("aus-", name));
            dialoge.nein.add(Rueckfrage.TEXTERKENNUNG);
            dialoge.speichern.add(ziel.toString());
            BildProbe.ausfuehrenWieProgramm(sitzung, sitzung.dateiSpeichernAnfordern());
            pruefe(Files.notExists(ziel), "abbruch-ohne-datei", schritt);
            dialoge.speichern.clear();
            dialoge.nein.clear();
            dialoge.speichern.add(ziel.toString());
            BildProbe.ausfuehrenWieProgramm(sitzung, sitzung.dateiSpeichernAnfordern());
            dialoge.speichern.clear();
            pruefe(Files.isRegularFile(ziel) && Files.size(ziel) > 0, "gespeichert", schritt);
            ausgaben.add(sitzung.statusleiste().meldung());
        }
        ausgaben.addAll(dialoge.fehler);
        ausgaben.add(sitzung.toString());
        pruefe(dialoge.fehler.isEmpty(), "ohne-meldung", schritt);
        pruefe(!verboten.subList(2, verboten.size()).isEmpty(), "erkannte-woerter", schritt);
        schritt[0] = "ausgaben-ohne-text";
        for (String text : ausgaben) {
            pruefe(BildProbe.ohne(verboten, text), "ausgabe-ohne-text", schritt);
        }
        pruefe(haken.zeilen.stream().allMatch(z -> BildProbe.ohne(verboten, z)), "protokoll-ohne-text", schritt);
        pruefe(de.skillshield.app.NetzHaken.AUFLOESUNGEN.get() == vorher[0], "keine-aufloesung", schritt);
        pruefe(DateiProbe.PROXY_AUSWAHLEN.get() == vorher[1], "keine-verbindung", schritt);
        pruefe(ProcessHandle.current().children().count() == vorher[2], "kein-kindprozess", schritt);
        bericht.add("protokoll.eintraege=" + haken.zeilen.size());
        bericht.add("protokoll.ab-info=" + haken.zeilen.stream().filter(BildEchtProbe::abInfo).count());
        haken.zeilen.stream().map(z -> z.split(" ", 3)).map(t -> t[0] + " " + t[1]).distinct()
                .forEach(q -> bericht.add("protokoll.quelle=" + q));
        bericht.add("ausgaben.geprueft=" + ausgaben.size());
        bericht.add("woerter=" + (verboten.size() - 2));
        module().forEach(m -> bericht.add("module=" + m));
    }

    /** Ohne Bild: dieselben Einstellungen von JNA wie im Produkt, damit die Module des Prozesses lesbar sind. */
    private static void basis(List<String> bericht) {
        String fester = ProfilDatei.anwendungsordner(Dateien.class).orElseThrow().resolve(ORDNER_IM_PROGRAMM)
                .toString();
        System.setProperty(JNA_EIGENSCHAFTEN.get(0), fester);
        System.setProperty(JNA_EIGENSCHAFTEN.get(1), "jnidispatch");
        for (String name : JNA_EIGENSCHAFTEN.subList(2, JNA_EIGENSCHAFTEN.size())) {
            System.setProperty(name, "true");
        }
        module().forEach(m -> bericht.add("module=" + m));
    }

    // ------------------------------------------------------------------------------------------------ festigkeit

    private static void festigkeit(Path ordner, Path liste, List<String> bericht, String[] schritt)
            throws IOException {
        DateiProbe.ProbeDialoge dialoge = new DateiProbe.ProbeDialoge();
        Sitzung sitzung = neueSitzung(new Clipboard("probe-echt-festigkeit"), dialoge);
        schritt[0] = "grundstand";
        pruefe(BildProbe.laden(sitzung, dialoge, ordner.resolve("basis.png")) == 0, "grundstand-geladen", schritt);
        BildProbe.scanne(sitzung);
        pruefe(!sitzung.zeilen().isEmpty(), "grundstand-funde", schritt);
        List<String> abweichungen = new ArrayList<>();
        long beginn = System.nanoTime();
        var statistik = BildProbe.listeDurchlaufen(sitzung, dialoge, ordner, liste, schritt, abweichungen);
        long millis = (System.nanoTime() - beginn) / 1_000_000L;
        statistik.forEach((gruppe, zahlen) -> bericht.add("statistik." + gruppe + "=" + zahlen));
        abweichungen.forEach(a -> bericht.add("abweichung=" + a));
        bericht.add("millis=" + millis);
        bericht.add("headless=" + java.awt.GraphicsEnvironment.isHeadless());
        bericht.add("fenster=" + Window.getWindows().length);
        bericht.add("sprache=" + Locale.getDefault());
    }
}
