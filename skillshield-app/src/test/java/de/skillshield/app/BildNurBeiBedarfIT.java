package de.skillshield.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * [L] Teil "Klassen" von AK-33 (datei-import-screenshots T-12a, N-125 Nr. 1): {@code DateiProbe} läuft in einer
 * zweiten JVM mit der gebauten JAR und ohne Bildschirm. Sie baut die Sitzung über {@code SkillShieldApp.bauen} (mit
 * Panel, wie der Start) und lädt, scannt, speichert und übersetzt zurück alle Formate außer Bildern. Dabei wird keine
 * Klasse aus {@code com.sun.jna} und keine Klasse der Anbindung von Tesseract außer ihrer äußeren Klasse geladen;
 * es gibt keine Meldung und keine Ausnahme. Gemessen wird das Klassenprotokoll ({@code -Xlog:class+load}).
 * <b>Nicht belegt</b> (gehört zu T-12b): ob das Laden eines Bildes mit der echten Erkennung erst beim ersten Bild
 * lädt, und ob ein Bild ohne native Datei vor dem Laden mit M-24 endet; der Zustand des festen Ortes ist hier ohne
 * Bedeutung, kein Bild wird mit der echten Erkennung geladen. Bericht:
 * {@code target/datei-messung/bild-t12a-nur-bei-bedarf.txt}.
 */
class BildNurBeiBedarfIT {

    private static final String JNA_PAKET = "com.sun.jna";
    private static final String ANBINDUNG_NATIV = "TesseractAnbindung$Nativ";

    @TempDir
    Path wurzel;

    @Test
    void startUndAlleFormateAusserBildern_ladenKeineKlasseVonJnaUndKeineNativeAnbindung() throws Exception {
        ZweiteJvm jvm = new ZweiteJvm(Files.createDirectory(wurzel.resolve("jvm")));
        Path quellen = Files.createDirectory(wurzel.resolve("quellen-" + SpurenfreiheitIT.NAMENS_MARKE));
        Path ziele = Files.createDirectory(wurzel.resolve("ziele-" + SpurenfreiheitIT.NAMENS_MARKE));
        Map<String, byte[]> alle = SpurenfreiheitIT.dateiQuellen();
        alle.keySet().removeIf(DateiProbe::istBild);
        for (Map.Entry<String, byte[]> e : alle.entrySet()) {
            Files.write(quellen.resolve(e.getKey()), e.getValue());
        }
        Path klassenLog = wurzel.resolve("klassen.log");

        ZweiteJvm.Ergebnis e = jvm.starte(List.of(BildItHilfe.klassenProtokoll(klassenLog), "-cp",
                BildItHilfe.klassenpfad(), "de.skillshield.app.DateiProbe", quellen.toString(), ziele.toString(),
                SpurenfreiheitIT.DATEI_MARKE));

        assertEquals(0, e.code(), e.fehlerausgabe());
        assertEquals("", e.standardausgabe(), "Start ohne Meldung");
        assertEquals("", e.fehlerausgabe(), "Start ohne Ausnahme");
        List<String> klassen = BildItHilfe.klassenZeilen(klassenLog);
        List<String> jna = klassen.stream().filter(z -> z.contains(JNA_PAKET)).toList();
        List<String> nativ = klassen.stream().filter(z -> z.contains(ANBINDUNG_NATIV)).toList();
        assertEquals(List.of(), jna, "keine Klasse von JNA geladen");
        assertEquals(List.of(), nativ, "die native Anbindung ist nicht geladen");
        assertTrue(klassen.stream().anyMatch(z -> z.contains("de.skillshield.app.SkillShieldApp")),
                "das Klassenprotokoll hat den Start erfasst");
        assertEquals(List.of(), jvm.spuren(), "nichts in Arbeits-, Temp- und Heimordner der zweiten JVM");
        BildItHilfe.bericht("bild-t12a-nur-bei-bedarf.txt", List.of(
                "T-12a BildNurBeiBedarfIT [L], Teil Klassen von AK-33; kein Bild, keine echte Erkennung",
                "geladene Klassen insgesamt: " + klassen.size(), "davon aus com.sun.jna: " + jna.size(),
                "davon TesseractAnbindung$Nativ: " + nativ.size()));
    }
}
