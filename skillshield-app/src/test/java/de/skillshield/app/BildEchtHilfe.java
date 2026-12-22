package de.skillshield.app;

import static org.junit.jupiter.api.Assertions.fail;

import de.skillshield.io.bild.MessBild;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Assumptions;

/**
 * Gemeinsame Hilfen der [T]-Tests mit der echten Texterkennung (datei-import-screenshots T-12b, N-136): die
 * Voraussetzung (übersprungen oder, mit {@code skillshield.texterkennung.pflicht=true}, Fehlschlag, D-30), die Bilder
 * mit dem Probetext, der Start der zweiten JVM mit leerer Umgebung, die Fallenordner und die Auswertung der Module des
 * Prozesses. Es wird nichts nach {@code C:\Program Files} geschrieben; der feste Ort wird nur gelesen. Nur Testcode;
 * alle Werte sind erfunden.
 */
final class BildEchtHilfe {

    /** Die Systemeigenschaft, die ein Fehlen der Voraussetzung zum Fehlschlag macht (D-30). */
    static final String PFLICHT = "skillshield.texterkennung.pflicht";
    /**
     * Der Programmordner ({@code skillshield.paket}, im Lauf {@code jar-tests} gesetzt; sonst der Pfad, den der
     * Bauschritt benutzt). Dort liegen {@code skillshield.jar} und der Ordner {@code texterkennung}.
     */
    static final Path PAKET = Path.of(System.getProperty("skillshield.paket", "target/SkillShield"))
            .toAbsolutePath().normalize();
    /** Der feste Ort von Tesseract und {@code jnidispatch.dll}: der Ordner {@code texterkennung} im Programmordner. */
    static final Path FESTER_ORT = PAKET.resolve("texterkennung");
    /** Die JAR des Standardwegs: die im Programmordner, neben der der feste Ort liegt. */
    static final Path PAKET_JAR = PAKET.resolve("skillshield.jar");
    /** Das Paket der Klassen von JNA, wie es im Klassenprotokoll steht. */
    static final String JNA_PAKET = "com.sun.jna";
    /** Die Hauptklasse der Probe. */
    static final String PROBE = "de.skillshield.app.BildEchtProbe";
    /** Der Dateiname der Programmbibliothek. */
    static final String BIBLIOTHEK = "libtesseract-5.dll";
    /** Der Dateiname der nativen Datei von JNA. */
    static final String JNIDISPATCH = "jnidispatch.dll";
    /** Zeitgrenze eines Laufs der zweiten JVM in Sekunden. */
    static final int ZEITGRENZE = 300;

    private static final String GRAU_FORMAT = "png";
    private static final int SCHRIFT = 40;

    /** Was ein Test tut, wenn die Voraussetzung fehlt oder da ist. */
    enum Entscheidung { LAUFEN, UEBERSPRINGEN, FEHLSCHLAGEN }

    private BildEchtHilfe() { }

    /** Die Regel von D-30: Ohne Voraussetzung wird übersprungen, mit der Pflicht-Eigenschaft schlägt der Test fehl. */
    static Entscheidung entscheide(boolean vorhanden, boolean pflicht) {
        if (vorhanden) {
            return Entscheidung.LAUFEN;
        }
        return pflicht ? Entscheidung.FEHLSCHLAGEN : Entscheidung.UEBERSPRINGEN;
    }

    /**
     * Ob die JAR und die Texterkennung (Programmbibliothek, beide Modelle, {@code jnidispatch.dll}) im Programmordner
     * liegen (nur Attribute). Fehlt die Quelle beim Bau, fehlt der Ordner {@code texterkennung}.
     */
    static boolean vorhanden() {
        return Files.isRegularFile(PAKET_JAR) && Files.isRegularFile(FESTER_ORT.resolve(BIBLIOTHEK))
                && Files.isRegularFile(FESTER_ORT.resolve("tessdata").resolve("deu.traineddata"))
                && Files.isRegularFile(FESTER_ORT.resolve("tessdata").resolve("eng.traineddata"))
                && Files.isRegularFile(FESTER_ORT.resolve(JNIDISPATCH));
    }

    /**
     * Der Klassenpfad der zweiten JVM mit der JAR aus dem Programmordner (nicht {@code target/skillshield.jar}):
     * Der Ort der Texterkennung ergibt sich aus dem Ordner der JAR, die den Code liefert.
     */
    static String klassenpfad(Path... weitere) throws Exception {
        String testklassen = System.getProperty("skillshield.testclasses");
        if (testklassen == null || !Files.isDirectory(Path.of(testklassen))) {
            throw new AssertionError("Testklassen fehlen (nur im Lauf jar-tests vorhanden)");
        }
        List<String> teile = new ArrayList<>(List.of(PAKET_JAR.toString(), testklassen,
                ZweiteJvm.klassenpfadDerKlassen(de.skillshield.io.FesteTexterkennung.class)));
        for (Path p : weitere) {
            teile.add(p.toString());
        }
        return String.join(java.io.File.pathSeparator, teile);
    }

    /** Stellt die Voraussetzung her: überspringen mit Begründung oder, mit der Pflicht, fehlschlagen. */
    static void voraussetzung() {
        String grund = "die Texterkennung liegt nicht im Programmordner (Paket ohne Quelle gebaut)";
        switch (entscheide(vorhanden(), Boolean.getBoolean(PFLICHT))) {
            case UEBERSPRINGEN -> Assumptions.assumeTrue(false, "uebersprungen, nicht geprueft: " + grund);
            case FEHLSCHLAGEN -> fail("Pflicht (" + PFLICHT + "): " + grund);
            default -> { }
        }
    }

    /** Ein Bild als PNG-Datei mit dem Text in den Zeilen (weißer Grund, schwarze Schrift, 8 Bit Grau). */
    static byte[] png(String... zeilen) throws IOException {
        MessBild.Bild b = MessBild.text(SCHRIFT, zeilen);
        BufferedImage bild = new BufferedImage(b.breite(), b.hoehe(), BufferedImage.TYPE_BYTE_GRAY);
        bild.getRaster().setDataElements(0, 0, b.breite(), b.hoehe(), b.grau());
        ByteArrayOutputStream aus = new ByteArrayOutputStream();
        ImageIO.setUseCache(false); // keine Cache-Datei im Temp-Ordner des Benutzers
        ImageIO.write(bild, GRAU_FORMAT, aus);
        return aus.toByteArray();
    }

    /** Das Standardbild der Messungen (die beiden Probezeilen) als PNG-Datei. */
    static byte[] probebild() throws IOException {
        return png(MessBild.ZEILE_1, MessBild.ZEILE_2);
    }

    /** Die erste Probezeile (der Test sucht ihre Wörter im erkannten Text). */
    static String zeile1() {
        return MessBild.ZEILE_1;
    }

    /**
     * Startet die Probe in der zweiten JVM mit leerer Umgebung ({@link ZweiteJvm#starteEcht}); {@code optionen}
     * stehen vor {@code -cp}, die Umgebung enthält nur die gewollten Einträge.
     */
    static ZweiteJvm.Ergebnis starte(ZweiteJvm jvm, List<String> optionen, Map<String, String> umgebung,
            String klassenpfad, String... args) throws Exception {
        List<String> befehl = new ArrayList<>(optionen);
        befehl.addAll(List.of("-cp", klassenpfad, PROBE));
        befehl.addAll(List.of(args));
        return jvm.starteEcht(befehl, umgebung, ZEITGRENZE);
    }

    /** Alle Zeilen {@code schlüssel=wert} der Berichtsdatei, auch bei mehrfachem Schlüssel. */
    static Map<String, List<String>> werteListen(Path bericht) throws IOException {
        Map<String, List<String>> m = new LinkedHashMap<>();
        for (String zeile : Files.readAllLines(bericht, StandardCharsets.UTF_8)) {
            int i = zeile.indexOf('=');
            if (i > 0) {
                m.computeIfAbsent(zeile.substring(0, i), k -> new ArrayList<>()).add(zeile.substring(i + 1));
            }
        }
        return m;
    }

    /** Der einzelne Wert eines Schlüssels. */
    static String wert(Map<String, List<String>> werte, String schluessel) {
        List<String> l = werte.get(schluessel);
        if (l == null || l.size() != 1) {
            throw new AssertionError("Schluessel nicht genau einmal im Bericht: " + schluessel);
        }
        return l.get(0);
    }

    // ------------------------------------------------------------------------------------------------ Module

    private static String klein(String pfad) {
        return pfad.replace('/', '\\').toLowerCase(Locale.ROOT);
    }

    private static boolean unter(String pfad, Path wurzel) {
        String w = klein(wurzel.toString());
        return klein(pfad).startsWith(w.endsWith("\\") ? w : w + "\\");
    }

    /**
     * Die Module, die weder unter dem festen Ort noch unter dem Systemordner von Windows noch im Ordner des JDK
     * liegen (der Test des Elternprozesses; das Kind ist ein Prozess mit demselben JDK).
     */
    static List<String> fremdeModule(List<String> module) {
        List<Path> erlaubt = new ArrayList<>(List.of(FESTER_ORT, Path.of(System.getProperty("java.home"))));
        String system = System.getenv("SystemRoot");
        if (system != null) {
            erlaubt.add(Path.of(system));
        }
        List<String> fremd = new ArrayList<>();
        for (String m : module) {
            if (erlaubt.stream().noneMatch(w -> unter(m, w))) {
                fremd.add(m);
            }
        }
        return fremd;
    }

    /** Die Module, die unter einem der Ordner liegen. */
    static List<String> moduleUnter(List<String> module, List<Path> ordner) {
        return module.stream().filter(m -> ordner.stream().anyMatch(o -> unter(m, o))).toList();
    }

    /** Die Pfade der Module mit dem Dateinamen, ohne Rücksicht auf Groß- und Kleinschreibung. */
    static List<String> modulMitName(List<String> module, String name) {
        return module.stream().filter(m -> klein(m).endsWith("\\" + name.toLowerCase(Locale.ROOT))).toList();
    }

    /** Ob das Modul unter dem festen Ort liegt. */
    static boolean amFestenOrt(String modul) {
        return unter(modul, FESTER_ORT);
    }

    /** Der Dateiname eines Moduls in Kleinschreibung. */
    static String dateiname(String modul) {
        String k = klein(modul);
        return k.substring(k.lastIndexOf('\\') + 1);
    }

    // ------------------------------------------------------------------------------------------------ Fallen

    /** Die Fallenordner eines Laufs; jeder enthält Kopien echter DLLs und Textdateien mit den Namen von Modellen. */
    record Fallen(Path tessdata, Path pfad, Path jna, Path jnaBoot, Path javaLib, Path jnaTmp, Path jnaPrefix,
            Path openssl, Path wurzel) {

        /** Alle Fallenordner, auch die für Modelle. */
        List<Path> ordner() {
            return List.of(tessdata, pfad, jna, jnaBoot, javaLib, jnaTmp, jnaPrefix, openssl);
        }
    }

    /** Die Fallen, die nur Text enthalten (Modelle und eine Konfiguration). */
    private static final List<String> FALLENTEXTE = List.of("deu.traineddata", "eng.traineddata", "tessdata.cfg");
    /** Die Fallen, die echte, ladbare Kopien von DLLs des festen Ortes sind (dort nur gelesen). */
    private static final List<String> FALLEN_DLLS = List.of(BIBLIOTHEK, "libleptonica-6.dll", JNIDISPATCH,
            "libcrypto-3-x64.dll", "libstdc++-6.dll", "libgcc_s_seh-1.dll", "libwinpthread-1.dll",
            "libpng16-16.dll", "libtiff-6.dll", "libjpeg-8.dll", "libarchive-13.dll");
    private static final String FALLENTEXT = "Falle: diese Datei darf nie geladen oder gelesen werden";

    /**
     * Legt die Fallenordner unter {@code wurzel/fallen} an: Kopien echter DLLs des festen Ortes (würde eine geladen,
     * stünde sie mit Fallenpfad in der Modulliste), Textdateien für Modelle, und im Fallenordner für Modelle ein
     * englisches Modell unter dem Namen {@code deu.traineddata}.
     */
    static Fallen fallenAnlegen(Path wurzel) throws IOException {
        Path fallen = Files.createDirectory(wurzel.resolve("fallen"));
        Fallen f = new Fallen(Files.createDirectory(fallen.resolve("tessdata")),
                Files.createDirectory(fallen.resolve("pfad")), Files.createDirectory(fallen.resolve("jna")),
                Files.createDirectory(fallen.resolve("jna-boot")), Files.createDirectory(fallen.resolve("java-lib")),
                Files.createDirectory(fallen.resolve("jna-tmp")), Files.createDirectory(fallen.resolve("jna-prefix")),
                Files.createDirectory(fallen.resolve("openssl")), fallen);
        for (Path ordner : f.ordner()) {
            fallenDateien(ordner);
        }
        Files.copy(FESTER_ORT.resolve("tessdata").resolve("eng.traineddata"), f.tessdata().resolve("deu.traineddata"),
                StandardCopyOption.REPLACE_EXISTING);
        return f;
    }

    /** Legt die Fallendateien (echte DLL-Kopien und Text) in den Ordner. */
    static void fallenDateien(Path ordner) throws IOException {
        for (String name : FALLENTEXTE) {
            Files.writeString(ordner.resolve(name), FALLENTEXT, StandardCharsets.UTF_8);
        }
        for (String name : FALLEN_DLLS) {
            Files.copy(FESTER_ORT.resolve(name), ordner.resolve(name));
        }
    }

    /** Legt eine echte, ladbare DLL unter dem gegebenen Namen in den Ordner (Kopie vom festen Ort). */
    static void fallenDll(Path ordner, String name) throws IOException {
        Files.copy(FESTER_ORT.resolve("libpng16-16.dll"), ordner.resolve(name));
    }

    // ------------------------------------------------------------------------------------------------ Lauf

    /** Ein Lauf der Probe im Modus {@code erkennen}: Ausgänge, Bericht der Probe und Klassenprotokoll. */
    record Lauf(ZweiteJvm.Ergebnis ergebnis, Map<String, List<String>> bericht, List<String> klassen) { }

    /** Legt Textdatei und zwei Probebilder im Ordner {@code quellen} unter der Wurzel an. */
    static Path quellenAnlegen(Path wurzel) throws IOException {
        Path quellen = Files.createDirectory(wurzel.resolve("quellen"));
        Files.writeString(quellen.resolve("daten.txt"), "Ein Satz ohne Besonderheiten.\n", StandardCharsets.UTF_8);
        Files.write(quellen.resolve("bild-1.png"), probebild());
        Files.write(quellen.resolve("bild-2.png"), probebild());
        return quellen;
    }

    /** Startet die Probe im Modus {@code erkennen} (Standardweg ohne Attrappe) und liest den Bericht. */
    static Lauf erkennen(ZweiteJvm jvm, Path wurzel, Path quellen, List<String> optionen,
            Map<String, String> umgebung) throws Exception {
        Path bericht = wurzel.resolve("bericht-erkennen.txt");
        Path klassenLog = wurzel.resolve("klassen-erkennen.log");
        List<String> alle = new ArrayList<>(optionen);
        alle.add(BildItHilfe.klassenProtokoll(klassenLog));
        ZweiteJvm.Ergebnis e = starte(jvm, alle, umgebung, klassenpfad(), BildEchtProbe.MODUS_ERKENNEN,
                quellen.resolve("daten.txt").toString(), quellen.resolve("bild-1.png").toString(),
                quellen.resolve("bild-2.png").toString(), bericht.toString());
        Map<String, List<String>> werte = Files.exists(bericht) ? werteListen(bericht) : Map.of();
        List<String> klassen = Files.exists(klassenLog) ? BildItHilfe.klassenZeilen(klassenLog) : List.of();
        return new Lauf(e, werte, klassen);
    }

    /** Ein Bild mit den Zeilen der Sitzung (enthält einen Fund). */
    static byte[] sitzungsbild() throws IOException {
        return png(SITZUNGSZEILEN);
    }

    /** Ein Lauf der Probe im Modus {@code sitzung}: Ausgänge, Bericht und Zielordner. */
    record SitzungsLauf(ZweiteJvm jvm, ZweiteJvm.Ergebnis ergebnis, Map<String, List<String>> bericht, Path ziele) { }

    /** Die Zeilen der beiden Bilder der Sitzung: ein Fund (Adresse im Dokumentationsnetz) und zwei lange Wörter. */
    private static final String[] SITZUNGSZEILEN = {"Der Server 192.0.2.7 meldet ein Zertifikat",
        "Konto beispiel_nutzer wurde gesperrt"};

    /**
     * Startet die Probe im Modus {@code sitzung} in {@code wurzel/name}; mit {@code basis} ohne Bild (nur die Module
     * des Prozesses als Vergleich). Der Namenshaken ist im Klassenpfad.
     */
    static SitzungsLauf sitzung(Path wurzel, String name, boolean basis) throws Exception {
        Path ordner = Files.createDirectory(wurzel.resolve(name));
        ZweiteJvm jvm = new ZweiteJvm(Files.createDirectory(ordner.resolve("jvm")));
        Path quellen = Files.createDirectory(ordner.resolve("quellen"));
        Path ziele = Files.createDirectory(ordner.resolve("ziele"));
        Files.write(quellen.resolve("bild-1.png"), png(SITZUNGSZEILEN));
        Files.write(quellen.resolve("bild-2.png"), png(SITZUNGSZEILEN));
        Path bericht = ordner.resolve("bericht.txt");
        List<String> args = new ArrayList<>(List.of(BildEchtProbe.MODUS_SITZUNG, quellen.toString(), ziele.toString(),
                bericht.toString()));
        if (basis) {
            args.add(BildEchtProbe.ZUSATZ_BASIS);
        }
        ZweiteJvm.Ergebnis e = starte(jvm, List.of(), Map.of(),
                klassenpfad(BildItHilfe.hakenOrdner(ordner)), args.toArray(String[]::new));
        return new SitzungsLauf(jvm, e, Files.exists(bericht) ? werteListen(bericht) : Map.of(), ziele);
    }

    private static final List<String> NETZ_MODULE = List.of("ws2_32.dll", "wsock32.dll", "mswsock.dll",
            "iphlpapi.dll", "dnsapi.dll", "winhttp.dll", "wininet.dll", "webio.dll", "urlmon.dll", "winnsi.dll",
            "nsi.dll", "fwpuclnt.dll", "dhcpcsvc.dll", "rasadhlp.dll");

    /** Die Dateinamen der Module in {@code nachher}, die in {@code vorher} nicht vorkommen (Kleinschreibung). */
    static List<String> neueModule(List<String> nachher, List<String> vorher) {
        List<String> alt = vorher.stream().map(BildEchtHilfe::dateiname).toList();
        return nachher.stream().map(BildEchtHilfe::dateiname).filter(n -> !alt.contains(n)).distinct().sorted()
                .toList();
    }

    /** Die Namen aus der Liste, die zu Modulen für Netz und Namensauflösung gehören. */
    static List<String> netzModule(List<String> dateinamen) {
        return dateinamen.stream().filter(NETZ_MODULE::contains).toList();
    }

    /** Die Zeilen des Klassenprotokolls, die zu den Klassen von JNA gehören. */
    static List<String> jnaKlassen(List<String> klassen) {
        return klassen.stream().filter(z -> z.contains(JNA_PAKET)).toList();
    }

    /** Die Zeilennummer der ersten Zeile des Klassenprotokolls mit dem Text, oder -1. */
    static int ersteZeile(List<String> klassen, String text) {
        for (int i = 0; i < klassen.size(); i++) {
            if (klassen.get(i).contains(text)) {
                return i;
            }
        }
        return -1;
    }
}
