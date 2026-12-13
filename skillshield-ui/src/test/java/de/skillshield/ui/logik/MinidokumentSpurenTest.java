package de.skillshield.ui.logik;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.ui.Minidokument;
import de.skillshield.ui.logik.Attrappen.TestZwischenablage;
import de.skillshield.ui.logik.DateiAttrappen.DateiDialoge;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Die Bausteine der Spurenprobe (datei-import-stufe1 T-7, AK-56, AK-69): Tabellen und ein Dokument mit einem
 * erfundenen Wert in Blattname, definiertem Namen, Kopfzeile, Pfadangabe ({@code absPath}) und Hyperlink-Zielen laden
 * ueber die {@link Sitzung} wie vorgesehen: Wo der Wert eine Einheit ist, wird er ersetzt und steht nirgends in der
 * gespeicherten Datei; wo er im Rest steht, sperrt das Speichern (M-14) und es wird nichts geschrieben. Die Probe in
 * {@code SpurenfreiheitIT} benutzt dieselben Bausteine in einer zweiten JVM.
 */
class MinidokumentSpurenTest {

    private static final String MARKE = "spurenmarke.quarz@example.org";

    @TempDir
    Path ordner;

    private final DateiDialoge dialoge = new DateiDialoge();
    private final Sitzung sitzung = Sitzung.standard(new TestZwischenablage(), dialoge);

    private static String alleTeile(Path datei) throws IOException {
        StringBuilder sb = new StringBuilder();
        try (ZipFile z = new ZipFile(datei.toFile())) {
            Enumeration<? extends ZipEntry> e = z.entries();
            while (e.hasMoreElements()) {
                ZipEntry teil = e.nextElement();
                sb.append(teil.getName()).append('\n')
                        .append(new String(z.getInputStream(teil).readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return sb.toString();
    }

    private void laden(Path quelle) {
        dialoge.oeffnenPfade.add(quelle.toString());
        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiOeffnenAnfordern(""));
        assertTrue(sitzung.geladeneDatei().isPresent());
        Attrappen.scannen(sitzung, "");
    }

    private void speichern(Path ziel) {
        dialoge.speichernPfade.add(ziel.toString());
        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiSpeichernAnfordern());
    }

    @Test
    void zelleHyperlinkZielUndPfadangabeEinerTabelleWerdenErsetzt() throws IOException {
        Path quelle = Files.write(ordner.resolve("q.xlsx"), Minidokument.xlsxMitZielUndPfad("Kontakt " + MARKE,
                "mailto:" + MARKE, "C:\\Daten\\" + MARKE + "\\"));
        laden(quelle);
        assertTrue(sitzung.zeilen().size() >= 3, "Zelle, Pfadangabe und Hyperlink-Ziel: " + sitzung.zeilen().size());
        Path ziel = ordner.resolve("aus.xlsx");

        speichern(ziel);

        assertTrue(Files.exists(ziel), sitzung.statusleiste().meldung());
        assertFalse(alleTeile(ziel).contains(MARKE));
        assertFalse(alleTeile(ziel).contains("spurenmarke"));
    }

    @Test
    void blattnameDefinierterNameUndDruckkopfImRestSperrenDasSpeichern() throws IOException {
        Path quelle = Files.write(ordner.resolve("q.xlsx"), Minidokument.xlsxMitNamenImRest(MARKE, "n." + MARKE,
                "k." + MARKE, "Kontakt " + MARKE));
        laden(quelle);
        Path ziel = ordner.resolve("aus.xlsx");

        speichern(ziel);

        assertFalse(Files.exists(ziel));
        // mindestens drei Stellen: Blattname, definierter Name und Kopfzeile (der Wert der Zelle kommt dazu)
        String meldung = sitzung.statusleiste().meldung();
        int zahl = Integer.parseInt(meldung.substring(0, meldung.indexOf(' ')));
        assertTrue(zahl >= 3, meldung);
        assertEquals(Texte.ablehnung(new DateiAbgelehnt(Ablehnung.RESTFUND, zahl)), meldung);
        assertFalse(sitzung.statusleiste().meldung().contains(MARKE));
    }

    @Test
    void kopfzeileUndHyperlinkEinesDokumentsWerdenErsetzt() throws IOException {
        Path quelle = Files.write(ordner.resolve("q.docx"), Minidokument.docxMitKopfzeileUndLink("Kontakt " + MARKE,
                "Seite " + MARKE, "mailto:" + MARKE));
        laden(quelle);
        assertTrue(sitzung.zeilen().size() >= 3, "Text, Kopfzeile und Link-Ziel: " + sitzung.zeilen().size());
        Path ziel = ordner.resolve("aus.docx");

        speichern(ziel);

        assertTrue(Files.exists(ziel), sitzung.statusleiste().meldung());
        assertFalse(alleTeile(ziel).contains(MARKE));
        assertFalse(alleTeile(ziel).contains("spurenmarke"));
    }
}
