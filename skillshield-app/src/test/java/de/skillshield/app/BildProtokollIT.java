package de.skillshield.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.bild.BildProbeQuellen;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * [L] Ströme auf Prozessebene, Protokollsystem und Verweise in Metadaten, in einer zweiten JVM mit fester Ausgabe der
 * Texterkennung (datei-import-screenshots T-12a; AK-55, AK-57, AK-62, AK-56 nur Netz und Prozess; N-125 Nr. 1).
 * Die Tests dieses Teils erkennen <b>nie echt</b>; der [T]-Test mit der echten Erkennung steht am Ende der Klasse
 * (T-12b). Standardausgabe und Standardfehlerausgabe der JVM gehen auf Prozessebene in Dateien; ein Handler
 * am Wurzel-Logger des Protokollsystems sammelt jeden Eintrag. Die Marken stehen im erkannten Text, in Datei- und
 * Ordnernamen und in den Metadaten der Bilder (Textblöcke, Kommentar, XMP, Farbprofil, EXIF). Gegenproben: Eine
 * Marke auf dem Fehlerstrom und eine Marke im Protokoll werden erkannt. AK-62 ist nur zum Teil belegt: Ein Zugriff auf
 * eine andere Datei wird nicht gemessen; belegt sind die unveränderte Falle, keine Namensauflösung, keine
 * Verbindung und kein Kindprozess.
 */
class BildProtokollIT {

    private static final String TEXT_MARKE = "protokoll.marker-esche@example.org";
    private static final String TEXT_ANFANG = "protokoll.marker-esche";
    private static final String NAMEN = "namensmarke-pr";
    private static final String META = "metamarke-pr";
    private static final String ADRESSE_HOST = "adresse-pr.example.invalid";
    private static final String PFAD_TEIL = "Ordner-pr";
    private static final String ERKANNT = "antwortet nicht";
    private static final List<String> VERBOTEN = List.of(TEXT_MARKE, TEXT_ANFANG, NAMEN, META, ADRESSE_HOST,
            PFAD_TEIL, ERKANNT);

    @TempDir
    Path wurzel;

    private record Lauf(ZweiteJvm jvm, ZweiteJvm.Ergebnis ergebnis, Path quellen, Path ziele, Path bericht) { }

    private static String adresse() {
        return "http://" + ADRESSE_HOST + "/profil";
    }

    private static String pfad(Path ordner) {
        return ordner.resolve(PFAD_TEIL).resolve("datei.txt").toString();
    }

    /** Legt die Bilder an: zwei gültige mit Marken und Verweisen, ein defektes, ein zu kleines und ein fremdes. */
    private static void bilderAnlegen(Path quellen, Path pfadBezug) throws IOException {
        Files.write(quellen.resolve("bild-1-" + NAMEN + ".png"),
                BildProbeQuellen.pngMitVerweisen(META + "-" + TEXT_MARKE, adresse(), pfad(pfadBezug)));
        Files.write(quellen.resolve("bild-2-" + NAMEN + ".jpg"),
                BildProbeQuellen.jpegMitVerweisen(META + "-" + TEXT_MARKE, adresse(), pfad(pfadBezug)));
        Files.write(quellen.resolve("defekt-" + NAMEN + ".png"), BildProbeQuellen.pngAbgeschnitten());
        Files.write(quellen.resolve("klein-" + NAMEN + ".png"), BildProbeQuellen.pngZuKlein());
        Files.write(quellen.resolve("fremd-" + NAMEN + ".gif"), "GIF89a".getBytes(StandardCharsets.UTF_8));
    }

    private Lauf protokoll(String gegenprobe) throws Exception {
        ZweiteJvm jvm = new ZweiteJvm(Files.createDirectory(wurzel.resolve("jvm")));
        Path quellen = Files.createDirectory(wurzel.resolve("quellen-" + NAMEN));
        Path ziele = Files.createDirectory(wurzel.resolve("ziele-" + NAMEN));
        Path bericht = wurzel.resolve("bericht.txt");
        bilderAnlegen(quellen, wurzel);
        List<String> args = new ArrayList<>(List.of(BildProbe.MODUS_PROTOKOLL, quellen.toString(), ziele.toString(),
                String.join(",", VERBOTEN), BildProbe.SCHLUESSEL_BERICHT + "=" + bericht));
        if (gegenprobe != null) {
            args.add(BildProbe.SCHLUESSEL_GEGENPROBE + "=" + gegenprobe);
        }
        ZweiteJvm.Ergebnis e = BildItHilfe.startProbe(jvm, BildItHilfe.klassenpfad(), List.of(),
                args.toArray(String[]::new));
        return new Lauf(jvm, e, quellen, ziele, bericht);
    }

    /** Die Strompruefung des Tests: keine verbotene Marke und kein Text auf Standardausgabe und Fehlerstrom. */
    private static void pruefeStroeme(ZweiteJvm.Ergebnis e) {
        for (String marke : VERBOTEN) {
            assertFalse(e.standardausgabe().contains(marke), "Standardausgabe enthaelt eine verbotene Marke");
            assertFalse(e.fehlerausgabe().contains(marke), "Fehlerstrom enthaelt eine verbotene Marke");
        }
        assertEquals("", e.standardausgabe(), "AK-55: die Standardausgabe bleibt leer");
        assertEquals("", e.fehlerausgabe(), "AK-55: der Fehlerstrom bleibt leer");
    }

    @Test
    void vollstaendigerDurchlaufMitMarkenInTextNamenUndMetadaten_erzeugtKeineAusgabeUndKeinenProtokolleintrag()
            throws Exception {
        Lauf l = protokoll(null);

        assertEquals(0, l.ergebnis().code(), l.ergebnis().fehlerausgabe());
        pruefeStroeme(l.ergebnis());
        Map<String, String> bericht = BildItHilfe.werte(Files.readString(l.bericht(), StandardCharsets.UTF_8));
        assertEquals("1", bericht.get("protokoll.eintraege"),
                "AK-55: im Protokollsystem steht nur der Eintrag des Selbsttests der Probe");
        assertTrue(Integer.parseInt(bericht.get("ausgaben.geprueft")) >= 10, "die Probe hat Ausgaben geprueft");
        assertTrue(Integer.parseInt(bericht.get("erkennungen")) >= 2, "die feste Erkennung lief");
        assertEquals(List.of(), l.jvm().spuren(), "AK-54: nichts in Arbeits-, Temp- und Heimordner");
        List<String> ziele;
        try (var s = Files.list(l.ziele())) {
            ziele = s.map(p -> p.getFileName().toString()).sorted().toList();
        }
        assertEquals(List.of("aus-bild-1-" + NAMEN + ".txt", "aus-bild-2-" + NAMEN + ".txt"), ziele,
                "im Zielordner entstehen nur die Zieldateien");
        BildItHilfe.bericht("bild-t12a-protokoll.txt", List.of(
                "T-12a BildProtokollIT [L] mit FesteTexterkennung, nicht die echte Erkennung",
                "Protokolleintraege (nur der Selbsttest der Probe): " + bericht.get("protokoll.eintraege"),
                "geprueft: " + bericht.get("ausgaben.geprueft") + " Ausgaben, Erkennungen "
                        + bericht.get("erkennungen"),
                "Standardausgabe und Fehlerstrom auf Prozessebene: leer"));
    }

    @Test
    void gegenprobeStrom_eineMarkeAufDemFehlerstromWirdVonDerStrompruefungErkannt() throws Exception {
        Lauf l = protokoll(BildProbe.GEGENPROBE_STROM);

        assertEquals(0, l.ergebnis().code(), "die Probe selbst lief durch");
        assertTrue(l.ergebnis().fehlerausgabe().contains(TEXT_MARKE), "die Marke ist im aufgefangenen Strom");
        assertThrows(AssertionError.class, () -> pruefeStroeme(l.ergebnis()));
    }

    @Test
    void gegenprobeProtokoll_eineMarkeImProtokollsystemLaesstDieProbeMitCode4EndenUndNenntNurDenSchritt()
            throws Exception {
        Lauf l = protokoll(BildProbe.GEGENPROBE_PROTOKOLL);

        assertEquals(BildProbe.CODE_PRUEFUNG, l.ergebnis().code());
        assertTrue(l.ergebnis().fehlerausgabe().contains("PROBE-FEHLER im Schritt"));
        assertTrue(l.ergebnis().fehlerausgabe().contains("ohne-marke"));
    }

    // ------------------------------------------------------------------------------------------------ [T]

    /**
     * [T] AK-55 mit der echten Erkennung (datei-import-screenshots T-12b, N-136 Nr. 7): Laden, Scan, Speichern als
     * {@code .txt} und Abbruch über die Sitzung mit der Voreinstellung des Produkts. Standardausgabe und Fehlerstrom
     * der JVM bleiben auf Prozessebene leer, auch gegenüber den Ausgaben nativer Teile; kein erkanntes Wort steht in
     * einer Ausgabe der Sitzung oder im Protokollsystem (die Probe prüft das hart). <b>Nicht belegt</b>: Ausgaben
     * außerhalb von Standardausgabe und Fehlerstrom (zum Beispiel Windows-Berichte).
     */
    @Test
    void echteErkennung_ladenScanSpeichernAbbruch_erzeugtKeineZeileAufDenStroemenUndImProtokoll() throws Exception {
        BildEchtHilfe.voraussetzung();

        BildEchtHilfe.SitzungsLauf l = BildEchtHilfe.sitzung(wurzel, "echt", false);

        ZweiteJvm.Ergebnis e = l.ergebnis();
        assertEquals(0, e.code(), e.fehlerausgabe());
        assertEquals("", e.standardausgabe(), "AK-55: die Standardausgabe bleibt leer");
        assertEquals("", e.fehlerausgabe(), "AK-55: der Fehlerstrom bleibt leer");
        Map<String, List<String>> w = l.bericht();
        assertEquals("0", BildEchtHilfe.wert(w, "protokoll.ab-info"),
                "AK-55: im Protokollsystem steht kein Eintrag ab INFO (der Konsole): "
                        + w.get("protokoll.quelle"));
        assertTrue(Integer.parseInt(BildEchtHilfe.wert(w, "woerter")) >= 2, "die Probe hat erkannte Woerter geprueft");
        assertEquals(List.of(), l.jvm().spuren(), "AK-54: nichts in Arbeits-, Temp- und Heimordner");
        try (var s = Files.list(l.ziele())) {
            assertEquals(List.of("aus-bild-1.txt", "aus-bild-2.txt"),
                    s.map(p -> p.getFileName().toString()).sorted().toList(), "nur die Zieldateien");
        }
        BildItHilfe.bericht("bild-t12b-protokoll.txt", List.of(
                "T-12b BildProtokollIT [T]: echte Erkennung ueber die Sitzung",
                "Standardausgabe und Fehlerstrom auf Prozessebene: leer",
                "Protokolleintraege insgesamt (Wurzel-Logger auf ALL, mit dem Selbsttest): "
                        + BildEchtHilfe.wert(w, "protokoll.eintraege"),
                "davon ab INFO: " + BildEchtHilfe.wert(w, "protokoll.ab-info"),
                "Quellen der Eintraege (Logger und Stufe): " + w.get("protokoll.quelle"),
                "geprueft: " + BildEchtHilfe.wert(w, "ausgaben.geprueft") + " Ausgaben gegen "
                        + BildEchtHilfe.wert(w, "woerter") + " erkannte Woerter"));
    }

    // ------------------------------------------------------------------------------------------------ AK-62

    @Test
    void verweiseInDenMetadaten_oeffnenKeineVerbindungUndKeinenKindprozessUndLassenDieFalleUnveraendert()
            throws Exception {
        ZweiteJvm jvm = new ZweiteJvm(Files.createDirectory(wurzel.resolve("jvm")));
        Path quellen = Files.createDirectory(wurzel.resolve("quellen-" + NAMEN));
        Path ziele = Files.createDirectory(wurzel.resolve("ziele-" + NAMEN));
        Path fallen = Files.createDirectory(wurzel.resolve("fallen"));
        Path falleOrdner = Files.createDirectory(fallen.resolve(PFAD_TEIL));
        Files.writeString(falleOrdner.resolve("datei.txt"), "Falle: diese Datei darf nie gelesen werden",
                StandardCharsets.UTF_8);
        bilderAnlegen(quellen, fallen);
        List<String> quellenVorher = BildItHilfe.stand(quellen);
        List<String> fallenVorher = BildItHilfe.stand(fallen);
        String klassenpfad = BildItHilfe.klassenpfad(BildItHilfe.hakenOrdner(wurzel));

        ZweiteJvm.Ergebnis e = BildItHilfe.startProbe(jvm, klassenpfad, List.of(), BildProbe.MODUS_VERWEISE,
                quellen.toString(), ziele.toString(), falleOrdner.getParent().toString());

        assertEquals(0, e.code(), e.fehlerausgabe());
        assertEquals("", e.standardausgabe());
        assertEquals("", e.fehlerausgabe());
        assertEquals(quellenVorher, BildItHilfe.stand(quellen), "die Quellen bleiben byte-gleich");
        assertEquals(fallenVorher, BildItHilfe.stand(fallen), "die Falle bleibt unveraendert, nichts entsteht darin");
        assertEquals(List.of(), jvm.spuren(), "nichts in Arbeits-, Temp- und Heimordner");
        try (var s = Files.list(ziele)) {
            assertEquals(2, s.count(), "nur die beiden Zieldateien");
        }
    }
}
