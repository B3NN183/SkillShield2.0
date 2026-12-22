package de.skillshield.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
 * Der erste Test ist [L]; kein Bild wird mit der echten Erkennung geladen. Bericht:
 * {@code target/datei-messung/bild-t12a-nur-bei-bedarf.txt}.
 *
 * <p>Erweitert durch datei-import-screenshots T-12b (N-136 Nr. 3, AK-33 vollständig, [T]): Der zweite Test lädt über
 * den Standardweg echte Bilder und belegt aus dem Klassenprotokoll mit Marken vor und nach dem ersten Bild, dass
 * vorher keine Klasse von JNA und keine native Anbindung geladen ist, beim ersten Bild beide, und dass ein zweites
 * Bild die Bibliothek nicht neu lädt (dieselbe Modulliste des Prozesses). <b>Nicht belegt</b>: M-24 am echten festen
 * Ort (N-135). Bericht: {@code target/datei-messung/bild-t12b-nur-bei-bedarf.txt}.
 */
class BildNurBeiBedarfIT {

    private static final String JNA_PAKET = "com.sun.jna";
    private static final String ANBINDUNG_NATIV = "TesseractAnbindung$Nativ";

    @TempDir
    Path wurzel;

    @Test
    void startUndAlleFormateAusserBildern_ladenKeineKlasseVonJnaUndKeineNativeAnbindung() throws Exception {
        // Mit -Dtest gilt jeder Name in jeder Ausfuehrung: ohne die JAR (nur im Lauf jar-tests) wird uebersprungen
        org.junit.jupiter.api.Assumptions.assumeTrue(System.getProperty("skillshield.testclasses") != null
                && System.getProperty("skillshield.jar") != null, "nur im Lauf jar-tests nach package");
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

    @Test
    void jnaUndNativeAnbindungLadenErstBeimErstenBild_einZweitesBildLaedtDieBibliothekNichtNeu() throws Exception {
        BildEchtHilfe.voraussetzung();
        ZweiteJvm jvm = new ZweiteJvm(Files.createDirectory(wurzel.resolve("jvm")));
        Path quellen = BildEchtHilfe.quellenAnlegen(wurzel);

        BildEchtHilfe.Lauf l = BildEchtHilfe.erkennen(jvm, wurzel, quellen, List.of(), Map.of());

        assertEquals(0, l.ergebnis().code(), l.ergebnis().fehlerausgabe());
        List<String> klassen = l.klassen();
        int vor = BildEchtHilfe.ersteZeile(klassen, BildEchtProbe.MARKE_VOR_BILD);
        int nach = BildEchtHilfe.ersteZeile(klassen, BildEchtProbe.MARKE_NACH_BILD);
        assertTrue(vor > 0 && nach > vor, "beide Marken stehen im Klassenprotokoll, in der richtigen Reihenfolge");
        List<String> davor = klassen.subList(0, vor);
        List<String> beimBild = klassen.subList(vor, nach);
        assertEquals(List.of(), BildEchtHilfe.jnaKlassen(davor), "vor dem ersten Bild keine Klasse von JNA");
        assertEquals(List.of(), davor.stream().filter(z -> z.contains(ANBINDUNG_NATIV)).toList(),
                "vor dem ersten Bild keine native Anbindung");
        assertTrue(beimBild.stream().anyMatch(z -> z.contains(ANBINDUNG_NATIV)), "das erste Bild laedt die Anbindung");
        assertFalse(BildEchtHilfe.jnaKlassen(beimBild).isEmpty(), "das erste Bild laedt Klassen von JNA");
        assertEquals("GELADEN", BildEchtHilfe.wert(l.bericht(), "bild1.ergebnis"));
        assertEquals("GELADEN", BildEchtHilfe.wert(l.bericht(), "bild2.ergebnis"));
        List<String> nachBild1 = l.bericht().get("module1");
        List<String> nachBild2 = l.bericht().get("module2");
        assertFalse(nachBild1.isEmpty());
        assertEquals(nachBild1, nachBild2, "das zweite Bild laedt kein Modul nach und keines neu");
        BildItHilfe.bericht("bild-t12b-nur-bei-bedarf.txt", List.of(
                "T-12b BildNurBeiBedarfIT [T], AK-33 vollstaendig: echte Erkennung ueber den Standardweg",
                "Klassen vor dem ersten Bild: " + davor.size() + ", davon JNA: 0",
                "Klassen beim ersten Bild: " + beimBild.size() + ", davon JNA: "
                        + BildEchtHilfe.jnaKlassen(beimBild).size(),
                "Module nach Bild 1 und nach Bild 2: " + nachBild1.size() + " und " + nachBild2.size()));
    }
}
