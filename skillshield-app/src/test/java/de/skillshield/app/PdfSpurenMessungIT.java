package de.skillshield.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.pdf.PdfBaukasten;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Spurenmessung mit PDFBox in einer zweiten JVM (datei-import-pdf T-1; V-3, V-4, V-5, V-11, V-14; Vorbereitung von
 * AK-30, AK-48, AK-49). Arbeits-, Temp- und Heim-Ordner der zweiten JVM sind leer und liegen in einem
 * {@code @TempDir}; {@code LOCALAPPDATA} und {@code APPDATA} zeigen auf einen Fallenordner in diesem {@code @TempDir},
 * damit die Standardzuordnung der Bibliothek (sie liest die Schriften des Benutzers und schreibt
 * {@code .pdfbox.cache} in den Benutzerordner) nie das echte Benutzerprofil beruehrt. Der Test schreibt nur dort
 * und nach {@code target/datei-messung}; er laeuft ohne Bildschirm, ohne Netz und startet nur diese eine JVM je Modus.
 * Er gehoert in den Lauf {@code jar-tests}, braucht die JAR aber nicht (Klassenpfad aus den Ordnern).
 */
class PdfSpurenMessungIT {

    private static final List<String> BERICHT = new ArrayList<>();

    @TempDir
    Path wurzel;

    @AfterAll
    static void schreiben() throws IOException {
        Path ordner = Path.of("target", "datei-messung");
        Files.createDirectories(ordner);
        Files.write(ordner.resolve("pdf-spuren-messung.txt"), (String.join("\n", BERICHT) + "\n")
                .getBytes(StandardCharsets.UTF_8));
    }

    private record Lauf(ZweiteJvm.Ergebnis ergebnis, Map<String, String> werte, List<String> spuren,
            List<String> falle, String klassen) { }

    private Lauf starte(String modus) throws Exception {
        Path modusOrdner = Files.createDirectory(wurzel.resolve(modus));
        ZweiteJvm jvm = new ZweiteJvm(Files.createDirectory(modusOrdner.resolve("jvm")));
        Path falle = Files.createDirectory(modusOrdner.resolve("falle"));
        Path lokal = Files.createDirectory(falle.resolve("local"));
        Path roaming = Files.createDirectory(falle.resolve("roaming"));
        Path spi = Files.createDirectories(modusOrdner.resolve("spi").resolve("META-INF").resolve("services"));
        Files.writeString(spi.resolve("java.net.spi.InetAddressResolverProvider"), "de.skillshield.app.NetzHaken\n",
                StandardCharsets.UTF_8);
        Path klassenLog = modusOrdner.resolve("klassen.log");
        String cp = ZweiteJvm.klassenpfadDerKlassen(PdfSpurenMessung.class, PdfBaukasten.class,
                org.apache.pdfbox.pdmodel.PDDocument.class, org.apache.fontbox.ttf.TrueTypeFont.class,
                org.apache.pdfbox.io.RandomAccessRead.class, org.apache.commons.logging.LogFactory.class)
                + java.io.File.pathSeparator + modusOrdner.resolve("spi");
        ZweiteJvm.Ergebnis e = jvm.starteGesichert(List.of("-Xlog:class+load=info:file=" + klassenLog, "-cp", cp,
                "de.skillshield.app.PdfSpurenMessung", modus, jvm.heim().toString(), falle.toString(),
                jvm.heim().resolveSibling("temp").toString()),
                Map.of("LOCALAPPDATA", lokal.toString(), "APPDATA", roaming.toString()));
        Map<String, String> werte = new LinkedHashMap<>();
        for (String zeile : e.standardausgabe().split("\\R")) {
            int i = zeile.indexOf('=');
            if (i > 0) {
                werte.put(zeile.substring(0, i), zeile.substring(i + 1));
            }
        }
        List<String> inFalle = new ArrayList<>();
        try (Stream<Path> s = Files.walk(falle)) {
            s.filter(p -> !p.equals(falle) && !p.equals(lokal) && !p.equals(roaming))
                    .forEach(p -> inFalle.add(falle.relativize(p).toString().replace('\\', '/')));
        }
        String klassen = Files.exists(klassenLog) ? Files.readString(klassenLog, StandardCharsets.ISO_8859_1) : "";
        BERICHT.add("== " + modus + ": Code " + e.code() + ", Werte " + werte + ", Spuren in Arbeit/Temp/Heim "
                + jvm.spuren() + ", Spuren im Fallenordner " + inFalle + ", stderr " + e.fehlerausgabe().length()
                + " Zeichen");
        assertEquals(0, e.code(), modus + ": die zweite JVM endet ohne Fehler; Ausgabe " + e.standardausgabe());
        assertFalse(werte.containsKey("abbruch"), modus + ": Umlenkung stimmt");
        return new Lauf(e, werte, jvm.spuren(), inFalle, klassen);
    }

    @Test
    void schriftenMitStandardzuordnung_zeigenWasDieBibliothekAnlegtOhneDasProfilZuBeruehren() throws Exception {
        Lauf l = starte("schriften-ohne");
        BERICHT.add("V-4 Standardzuordnung: Spuren " + l.spuren() + ", Fallenordner " + l.falle()
                + ", Klasse FileSystemFontProvider geladen: " + l.klassen().contains("FileSystemFontProvider"));
        assertFalse(l.werte().values().stream().anyMatch(w -> w.contains("EXTERNE MARKE")));
    }

    @Test
    void schriftenOhneSystemschriften_legenNichtsAnUndLadenKeinenSchriftenSuchlauf() throws Exception {
        Lauf l = starte("schriften-mit");
        assertEquals(List.of(), l.spuren(), "V-4: Heim, Temp und Arbeitsordner bleiben leer");
        assertEquals(List.of(), l.falle(), "V-4: im Fallenordner (LOCALAPPDATA, APPDATA) nichts angelegt");
        assertFalse(l.klassen().contains("FileSystemFontProvider"), "V-4: kein Suchlauf nach Systemschriften");
        assertFalse(l.klassen().contains("DefaultFontProvider"), "V-4: kein Standardanbieter");
        assertEquals("", l.ergebnis().fehlerausgabe().strip(), "keine Ausgabe auf dem Fehlerstrom");
        assertEquals("", l.ergebnis().standardausgabe().lines().filter(z -> !z.contains("=")).findFirst().orElse(""));
        assertEquals("true", l.werte().get("headless"), "V-11: die zweite JVM laeuft ohne Bildschirm");
        assertTrue(l.werte().get("datei.einfach").startsWith("gelesen,Marke"), "V-11: Lesen ohne Bildschirm");
        assertEquals("Fehler:IOException", l.werte().get("datei.kaputt"), "zerstoertes Ende wird streng abgelehnt");
        long awt = l.klassen().lines().filter(z -> z.contains("sun.awt.") || z.contains("java.awt.Frame")).count();
        BERICHT.add("V-11 geladene Klassen mit sun.awt. oder java.awt.Frame: " + awt + "; GraphicsEnvironment "
                + "headless=" + l.werte().get("headless"));
    }

    @Test
    void protokoll_dieBibliothekSchreibtNachProtokollAusNichts() throws Exception {
        Lauf l = starte("protokoll");
        String fehler = l.ergebnis().fehlerausgabe();
        int marker = fehler.indexOf("--nach--");
        assertTrue(marker >= 0, "Trennzeile steht im Fehlerstrom");
        String vor = fehler.substring(0, marker);
        String nach = fehler.substring(marker + "--nach--".length()).strip();
        BERICHT.add("V-3 Protokoll vor dem Abschalten: Handler-Eintraege "
                + l.werte().get("protokoll.vorher.handlerEintraege") + ", Fehlerstrom " + vor.length()
                + " Zeichen; nach dem Abschalten: Handler-Eintraege "
                + l.werte().get("protokoll.nach.handlerEintraege") + ", Fehlerstrom " + nach.length() + " Zeichen");
        BERICHT.add("V-3 Schriftname 'MarkeSchriftname' im Protokoll vor dem Abschalten: "
                + vor.contains("MarkeSchriftname"));
        assertEquals("0", l.werte().get("protokoll.nach.handlerEintraege"),
                "AK-49: Handler am Wurzel-Logger bleibt leer");
        assertEquals("", nach, "AK-49: nach dem Abschalten kommt nichts auf dem Fehlerstrom an");
        assertEquals("0", l.werte().get("protokoll.nach.stdoutBytes"));
        assertEquals("0", l.werte().get("protokoll.nach.stderrBytes"));
        assertEquals(List.of(), l.spuren());
    }

    @Test
    void netzUndProzess_hakenSehenAbsichtlicheVerbindungenUndDieBibliothekMachtKeine() throws Exception {
        Lauf l = starte("netz");
        assertTrue(Integer.parseInt(l.werte().get("netz.selbsttest.aufloesungen")) >= 1,
                "V-14: der Haken sieht eine absichtliche Namensaufloesung");
        assertTrue(Integer.parseInt(l.werte().get("netz.selbsttest.proxyAuswahl")) >= 1,
                "V-14: der Haken sieht eine absichtliche Verbindung (Proxy-Auswahl)");
        assertEquals("0", l.werte().get("netz.pdf.aufloesungen"), "AK-30: keine Namensaufloesung durch PDF-Dateien");
        assertEquals("0", l.werte().get("netz.pdf.proxyAuswahl"), "AK-30: keine Verbindung durch PDF-Dateien");
        assertEquals("0", l.werte().get("netz.pdf.neueKindprozesse"), "AK-30: kein Prozess durch PDF-Dateien");
        assertEquals(l.werte().get("kindprozesse.start"), l.werte().get("kindprozesse.ende"),
                "AK-30: die Zahl der Kindprozesse (Grundstand der JVM) aendert sich nicht");
        assertFalse(l.werte().get("datei.externer-strom").contains("EXTERNE MARKE"),
                "AK-30: der externe Strom wird nicht gelesen");
        assertTrue(l.werte().get("datei.aktionen").startsWith("gelesen,Marke"), "Aktionen werden nur gelesen");
        assertEquals(List.of(), l.spuren());
    }

    @Test
    void speicher_grosseStromeLaufenOhneTempDateien() throws Exception {
        Lauf l = starte("speicher");
        assertEquals("gelesen", l.werte().get("speicher.streng"));
        assertEquals("gelesen", l.werte().get("speicher.loaderByteArray"));
        assertEquals(List.of(), l.spuren(), "V-5: Laden aus byte[] legt keine Temp-Datei an");
        assertEquals(List.of(), l.falle());
    }
}
