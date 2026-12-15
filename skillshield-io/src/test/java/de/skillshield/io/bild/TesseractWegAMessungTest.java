package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * [T] Messung "Weg A" (datei-import-screenshots T-2, D-23, Kap. 13 V-1, V-2, V-10; N-3 Nr. 2): Sind die
 * Schnittstellen-Klassen von Tess4J ohne dessen Lader und ohne die ausgeschlossenen Pakete nutzbar? Die Messung
 * laeuft in einer zweiten JVM ({@link WegAProbe}) mit umgelenktem Temp- und Heim-Ordner unter {@code target}, weil
 * der Lader von Tess4J beim ersten Zugriff Dateien in den Temp-Ordner schreibt. Wie {@code ZweiteJvm.starteGesichert}
 * (app): {@code LOCALAPPDATA} und {@code APPDATA} zeigen auf Fallenordner unter {@code target},
 * {@code JAVA_TOOL_OPTIONS} und Verwandte sind entfernt, {@code -XX:ErrorFile=NUL} und kein Core-Dump. Der Test
 * beruehrt den echten Temp- und Benutzerordner nicht. Tess4J ist im Test-Scope des Moduls, alle Zusatzpakete sind
 * ausgeschlossen (Parent-POM). Er braucht Tesseract am festen Ort nur fuer den Ladeversuch mit der
 * Programmbibliothek und wird ohne sie als "uebersprungen" gezaehlt.
 */
class TesseractWegAMessungTest {

    private static final Path ARBEIT = Path.of("target", "datei-messung", "weg-a");

    private static Map<String, String> werte;

    @BeforeAll
    static void messen() throws IOException, InterruptedException, URISyntaxException, ClassNotFoundException {
        Assumptions.assumeTrue(TesseractOrt.vorhanden(), "Tesseract mit deu und eng liegt nicht am festen Ort");
        Path temp = Files.createDirectories(ARBEIT.resolve("temp"));
        Path heim = Files.createDirectories(ARBEIT.resolve("heim"));
        Path jnaOrt = TesseractOrt.jnidispatchKopie(ARBEIT.resolve("jna-ort"));
        Set<String> orte = new LinkedHashSet<>();
        orte.add(Path.of(WegAProbe.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString());
        orte.add(TesseractOrt.jnaJar().toString());
        orte.add(Path.of(Class.forName("net.sourceforge.tess4j.ITesseract", false, WegAProbe.class.getClassLoader())
                .getProtectionDomain().getCodeSource().getLocation().toURI()).toString());
        Path aus = ARBEIT.resolve("aus.txt");
        Path fehler = ARBEIT.resolve("fehler.txt");
        Path leer = Files.writeString(ARBEIT.resolve("eingabe.txt"), "");
        Path falle = Files.createDirectories(ARBEIT.resolve("falle"));
        ProcessBuilder bauer = new ProcessBuilder(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-Djava.awt.headless=true",
                "-XX:-UsePerfData", "-XX:+DisableAttachMechanism", "-XX:ErrorFile=NUL", "-XX:-CreateCoredumpOnCrash",
                "-Djava.io.tmpdir=" + temp.toAbsolutePath(), "-Duser.home=" + heim.toAbsolutePath(),
                "-cp", String.join(java.io.File.pathSeparator, orte), "de.skillshield.io.bild.WegAProbe",
                jnaOrt.toAbsolutePath().toString(), TesseractOrt.bibliothek().toString())
                .redirectInput(leer.toFile()).redirectOutput(aus.toFile()).redirectError(fehler.toFile());
        bauer.environment().put("TEMP", temp.toAbsolutePath().toString());
        bauer.environment().put("TMP", temp.toAbsolutePath().toString());
        bauer.environment().put("USERPROFILE", heim.toAbsolutePath().toString());
        bauer.environment().put("LOCALAPPDATA", falle.resolve("local").toAbsolutePath().toString());
        bauer.environment().put("APPDATA", falle.resolve("roaming").toAbsolutePath().toString());
        bauer.environment().remove("JAVA_TOOL_OPTIONS");
        bauer.environment().remove("JDK_JAVA_OPTIONS");
        bauer.environment().remove("_JAVA_OPTIONS");
        Process p = bauer.start();
        if (!p.waitFor(120, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new IllegalStateException("zweite JVM hat die Zeitgrenze ueberschritten");
        }
        werte = new LinkedHashMap<>();
        for (String zeile : Files.readString(aus, StandardCharsets.UTF_8).split("\\R")) {
            int i = zeile.indexOf('=');
            if (i > 0) {
                werte.put(zeile.substring(0, i), zeile.substring(i + 1));
            }
        }
        Files.writeString(ARBEIT.resolve("ergebnis.txt"), werte + "\nFehlerstrom Zeichen: "
                + Files.readString(fehler, StandardCharsets.UTF_8).length() + "\n", StandardCharsets.UTF_8);
        assertEquals(0, p.exitValue(), "zweite JVM endet ohne Fehler: " + werte);
    }

    @Test
    void schnittstelleDerBibliothek_istDieKlasseMitDenFunktionen_nichtDasInterfaceDerKonstanten() {
        assertEquals("0", werte.get("tess4j.ITessAPI.methoden"), "ITessAPI traegt nur Konstanten und Hilfstypen");
        assertEquals("-1", werte.get("tess4j.TessAPI.methoden"),
                "TessAPI traegt die Funktionen, ihre Methoden lassen sich ohne die Zusatzpakete nicht einmal lesen");
    }

    @Test
    void ausgeschlosseneZusatzpaketeSindNichtImKlassenpfad() {
        assertEquals("false", werte.get("lept4j.Pix.vorhanden"));
        assertEquals("false", werte.get("slf4j.vorhanden"));
        assertEquals("false", werte.get("commonsIo.vorhanden"));
        assertEquals("false", werte.get("jbossVfs.vorhanden"));
    }

    @Test
    void wegAIstNichtNutzbar_dieFunktionsSchnittstelleBrauchtLept4jUndDerLaderCommonsIoUndJbossVfs() {
        String a1 = werte.get("A1.nativeLoadMitTessAPI");
        String a2 = werte.get("A2.TessAPIinitialisieren");
        String a3 = werte.get("A3.LoadLibsInitialisieren");
        assertNotEquals("geladen", a1, "A1: TessAPI laesst sich ohne lept4j nicht mit JNA binden");
        assertNotEquals("geladen", a2, "A2: TessAPI.INSTANCE (Lader) laeuft nicht ohne die Zusatzpakete");
        assertNotEquals("geladen", a3, "A3: LoadLibs laeuft nicht ohne die Zusatzpakete");
        assertEquals("geladen", werte.get("A4.ITessAPIinitialisieren"), "A4: das Konstanten-Interface laedt");
    }

    @Test
    void imFallenordnerFuerLocalappdataUndAppdataEntstehtNichts() throws IOException {
        try (java.util.stream.Stream<Path> s = Files.walk(ARBEIT.resolve("falle"))) {
            assertEquals(List.of(), s.filter(p -> !p.equals(ARBEIT.resolve("falle"))).toList());
        }
    }

    @Test
    void imUmgelenktenTempOrdnerEntstehtNichts_weilNichtsGeladenWurde() {
        assertEquals("0", werte.get("temp.neueEintraege"), "V-2: kein Entpacken beim Versuch, " + List.of(werte));
    }
}
