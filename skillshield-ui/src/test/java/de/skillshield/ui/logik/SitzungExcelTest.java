package de.skillshield.ui.logik;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Teilart;
import de.skillshield.ui.Minidokument;
import de.skillshield.ui.logik.Attrappen.TestZwischenablage;
import de.skillshield.ui.logik.DateiAttrappen.DateiDialoge;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * datei-import-stufe1 T-6: eine Excel-Tabelle ueber die {@link Sitzung} (AK-4, AK-7, AK-34, AK-36, AK-42 bis AK-45,
 * AK-49, AK-57, AK-59 bis AK-63, AK-70, AK-76) ohne Bildschirm und ohne Dialog. Die Dateien baut {@link Minidokument}
 * in {@code @TempDir}; die gespeicherte Datei liest der Test unabhaengig mit JDK-ZIP und JDK-DOM. Alle Werte sind
 * erfunden.
 */
class SitzungExcelTest {

    private static final String MAIL = "anna.beispiel@example.org";
    private static final String AUTOR = "autormarke-t6@example.org";
    private static final String NAMENSMARKE = "namensmarke-x7";
    private static final String S = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";

    @TempDir
    Path ordner;

    private final DateiDialoge dialoge = new DateiDialoge();
    private final TestZwischenablage ablage = new TestZwischenablage();
    private Sitzung sitzung;

    @BeforeEach
    void aufbau() {
        sitzung = Sitzung.standard(ablage, dialoge);
    }

    private Path xlsx(String name, byte[] bytes) throws IOException {
        return Files.write(ordner.resolve(name), bytes);
    }

    private void laden(Path pfad) {
        dialoge.oeffnenPfade.add(pfad.toString());
        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiOeffnenAnfordern(""));
    }

    private void scannen() {
        Attrappen.scannen(sitzung, "wird im Dateimodus nicht gelesen");
    }

    private void speichern(Path ziel) {
        dialoge.speichernPfade.add(ziel.toString());
        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiSpeichernAnfordern());
    }

    /** Die gemeinsamen Zeichenfolgen und Inline-Texte der gespeicherten Datei, mit JDK-ZIP und DOM gelesen. */
    private static List<String> zellen(Path datei) throws Exception {
        List<String> liste = new ArrayList<>();
        try (ZipFile z = new ZipFile(datei.toFile())) {
            Enumeration<? extends ZipEntry> e = z.entries();
            List<String> namen = new ArrayList<>();
            while (e.hasMoreElements()) {
                namen.add(e.nextElement().getName());
            }
            namen.sort(null);
            for (String name : List.of("xl/sharedStrings.xml")) {
                if (namen.contains(name)) {
                    ergaenze(liste, z, name, "si");
                }
            }
            for (String name : namen) {
                if (name.startsWith("xl/worksheets/sheet")) {
                    ergaenze(liste, z, name, "is");
                }
            }
        }
        return liste;
    }

    private static void ergaenze(List<String> liste, ZipFile z, String name, String element) throws Exception {
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(true);
        f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        NodeList l = f.newDocumentBuilder()
                .parse(new ByteArrayInputStream(z.getInputStream(z.getEntry(name)).readAllBytes()))
                .getElementsByTagNameNS(S, element);
        for (int i = 0; i < l.getLength(); i++) {
            StringBuilder sb = new StringBuilder();
            NodeList ts = ((Element) l.item(i)).getElementsByTagNameNS(S, "t");
            for (int k = 0; k < ts.getLength(); k++) {
                sb.append(ts.item(k).getTextContent());
            }
            liste.add(sb.toString());
        }
    }

    /** Alle Teile der Datei als Zeichenketten (UTF-8), um nach einer Marke zu suchen. */
    private static String alleTeile(Path datei) throws IOException {
        StringBuilder sb = new StringBuilder();
        try (ZipFile z = new ZipFile(datei.toFile())) {
            Enumeration<? extends ZipEntry> e = z.entries();
            while (e.hasMoreElements()) {
                sb.append(new String(z.getInputStream(e.nextElement()).readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ Laden (AK-4, AK-7, AK-42, AK-44, AK-76)

    @Test
    void ladenZeigtEineZeileJeEinheit_MeldungOhneNamen_BerichtMitEigenschaftenUndAusgeblendetem() throws IOException {
        laden(xlsx("liste-" + NAMENSMARKE + ".xlsx", Minidokument.xlsxMitAusgeblendetemBlatt("Zelle eins",
                "Zelle versteckt " + MAIL)));

        assertEquals("Zelle eins\nZelle versteckt " + MAIL, sitzung.geladeneDatei().orElseThrow().text());
        assertEquals("Datei geladen: Excel-Tabelle, 2 Einheiten", sitzung.statusleiste().meldung());
        String bericht = sitzung.dateibericht().orElseThrow();
        assertTrue(bericht.contains("Excel-Tabelle"));
        assertTrue(bericht.contains("Einheiten: 2"), bericht);
        assertTrue(bericht.contains("Eigenschaften, die beim Speichern entfernt werden: 0"), bericht);
        assertTrue(bericht.contains("1 Blatt, 0 Zeilen, 0 Spalten"), bericht);
        assertTrue(bericht.contains("Zahlen-, Datums-, Wahrheits- und Fehlerzellen werden nicht geprüft"), bericht);
        assertFalse(bericht.contains("Zeichensatz"));
        assertFalse(bericht.contains(MAIL) || sitzung.statusleiste().meldung().contains(NAMENSMARKE));
        assertFalse(sitzung.bedienzustand().istAktiv(Funktion.EINGABE_BEARBEITEN));
    }

    /** bedienung-aufraeumen T-1 (AK-2, AK-4, V-2): der Hinweis zur Datei folgt dem Lebenslauf des Dateiberichts. */
    @Test
    void derDateihinweisIstLeerVorLadenWaehrendDesAuftragsNachAblehnungUndNachZuruecksetzen() throws IOException {
        assertTrue(sitzung.dateihinweis().isEmpty(), "vor dem Laden");

        dialoge.oeffnenPfade.add(xlsx("a.xlsx", Minidokument.xlsxMitAusgeblendetemBlatt("Zelle", "Zelle zwei"))
                .toString());
        Optional<DateiAuftrag> auftrag = sitzung.dateiOeffnenAnfordern("");
        assertTrue(auftrag.isPresent());
        assertTrue(sitzung.dateihinweis().isEmpty(), "während des laufenden Ladeauftrags");
        DateiAttrappen.ausfuehren(sitzung, auftrag);
        assertEquals(Texte.HINWEIS_DATEI_TEXT, sitzung.dateihinweis().orElseThrow(), "mit geladener Datei");

        assertTrue(sitzung.zuruecksetzenAnfordern());
        assertTrue(sitzung.dateihinweis().isEmpty(), "nach dem Zurücksetzen");

        laden(xlsx("kaputt.xlsx", new byte[] {1, 2, 3}));
        assertTrue(sitzung.geladeneDatei().isEmpty(), "die kaputte Datei wurde abgelehnt");
        assertTrue(sitzung.dateihinweis().isEmpty(), "nach der Ablehnung");
    }

    @Test
    void derBerichtEinerWordDateiHatKeinenAusgeblendetSatz() throws IOException {
        laden(xlsx("a.docx", Minidokument.docx("Zeile")));

        String bericht = sitzung.dateibericht().orElseThrow();
        assertFalse(bericht.contains("Ausgeblendet"), bericht);
        assertFalse(bericht.contains("Zahlen-"), bericht);
    }

    @Test
    void eineTabelleMitFormelWirdMitM13UndZahlAbgelehnt_ohneNamenUndOhneZustandsaenderung() throws IOException {
        laden(xlsx("formel-" + NAMENSMARKE + ".xlsx", Minidokument.xlsxMitFormel("Text")));

        String erwartet = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.NICHT_GEPRUEFT, Teilart.FORMELN, 1));
        assertEquals(erwartet, sitzung.statusleiste().meldung());
        assertTrue(erwartet.contains("Formeln (1 Stelle)"), erwartet);
        assertTrue(erwartet.contains("Als Werte einfügen"), erwartet);
        assertFalse(erwartet.contains(NAMENSMARKE));
        assertTrue(sitzung.geladeneDatei().isEmpty());
        assertEquals(List.of(erwartet), dialoge.fehler);
        assertEquals(0, sitzung.dateiStand());
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.DATEI_OEFFNEN));
    }

    // ------------------------------------------------------------------ Speichern (AK-31, AK-49, AK-57, AK-59)

    @Test
    void speichernErgibtBereich3JeEinheit_ohneEigenschaften_mitMeldungUndUnveraendertemOriginal() throws Exception {
        Path quelle = xlsx("quelle.xlsx", Minidokument.xlsxMitAutor(AUTOR, "Zelle eins", "Mail " + MAIL,
                "Wieder " + MAIL));
        byte[] vorher = Files.readAllBytes(quelle);
        laden(quelle);
        scannen();
        Path ziel = ordner.resolve("ausgabe.xlsx");

        speichern(ziel);

        assertEquals(List.of("Zelle eins", "Mail [[EMAIL_1]]", "Wieder [[EMAIL_1]]"), zellen(ziel));
        assertEquals(sitzung.textFuerKi(), String.join("\n", zellen(ziel)));
        assertEquals("Datei gespeichert (2 Stellen ersetzt). Die Originaldatei ist unverändert.",
                sitzung.statusleiste().meldung());
        assertFalse(alleTeile(ziel).contains(AUTOR), "die Eigenschaften sind entfernt (AK-31)");
        assertFalse(alleTeile(ziel).contains(MAIL));
        assertArrayEquals(vorher, Files.readAllBytes(quelle), "das Original bleibt byte-gleich");
        try (var dateien = Files.list(ordner)) {
            assertEquals(List.of("ausgabe.xlsx", "quelle.xlsx"),
                    dateien.map(p -> p.getFileName().toString()).sorted().toList());
        }
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN));
    }

    @Test
    void einFundInEinemAusgeblendetenBlattErscheintInDerFundtabelleUndWirdErsetzt() throws Exception {
        laden(xlsx("q.xlsx", Minidokument.xlsxMitAusgeblendetemBlatt("sichtbar", "heimlich " + MAIL)));
        scannen();
        Path ziel = ordner.resolve("ausgabe.xlsx");

        assertEquals(1, sitzung.zeilen().size());
        speichern(ziel);

        assertEquals(List.of("sichtbar", "heimlich [[EMAIL_1]]"), zellen(ziel));
        assertFalse(alleTeile(ziel).contains(MAIL));
    }

    @Test
    void inlineTextenUndZeichenfolgenWerdenGleichBehandelt() throws Exception {
        laden(xlsx("q.xlsx", Minidokument.xlsxInline("Zelle", "Mail " + MAIL)));
        scannen();
        Path ziel = ordner.resolve("ausgabe.xlsx");

        speichern(ziel);

        assertEquals(List.of("Zelle", "Mail [[EMAIL_1]]"), zellen(ziel));
    }

    @Test
    void speichernIstNurNachEinemGueltigenScanMoeglich() throws IOException {
        laden(xlsx("q.xlsx", Minidokument.xlsx("Mail " + MAIL)));

        assertFalse(sitzung.bedienzustand().istAktiv(Funktion.DATEI_SPEICHERN));
        assertTrue(sitzung.dateiSpeichernAnfordern().isEmpty());
        assertEquals(0, dialoge.speichernAufrufe);
    }

    @Test
    void zurueckuebersetztWirdDieGespeicherteTabelleZumOriginal() throws Exception {
        laden(xlsx("q.xlsx", Minidokument.xlsx("Mail " + MAIL + " gesendet", "zweite Zelle")));
        scannen();
        Path ziel = ordner.resolve("ausgabe.xlsx");
        speichern(ziel);
        assertEquals(List.of("Mail [[EMAIL_1]] gesendet", "zweite Zelle"), zellen(ziel));

        dialoge.fragen.clear();
        dialoge.oeffnenPfade.add(ziel.toString());
        Path rueck = ordner.resolve("rueck.xlsx");
        dialoge.speichernPfade.add(rueck.toString());
        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiZurueckuebersetzenAnfordern());

        assertEquals(List.of(Rueckfrage.KLARTEXT_SPEICHERN), dialoge.fragen);
        assertEquals(List.of("Mail " + MAIL + " gesendet", "zweite Zelle"), zellen(rueck));
        assertTrue(sitzung.statusleiste().meldung().startsWith("Datei gespeichert (1 Stelle zurückübersetzt)"));
    }

    // ------------------------------------------------------------------ AK-36 und AK-34

    @Test
    void eineMarkierungUeberZweiZellenIstM15UndAendertDenZustandNicht() throws IOException {
        laden(xlsx("q.xlsx", Minidokument.xlsx("erste Zelle", "zweite Zelle")));
        scannen();
        String vorher = sitzung.textFuerKi();
        int umbruch = sitzung.geladeneDatei().orElseThrow().text().indexOf('\n');

        sitzung.markierungHinzufuegen(umbruch - 3, umbruch + 4);

        assertEquals(Texte.markierungNichtErsetzbar(), sitzung.statusleiste().meldung());
        assertEquals(List.of(), sitzung.zeilen());
        assertEquals(vorher, sitzung.textFuerKi());
        assertEquals(ScanZustand.GUELTIG, sitzung.scanZustand());
    }

    @Test
    void einFundImBlattnamenSperrtDasSpeichern_M14MitZahl_derScanBleibtGueltig() throws Exception {
        laden(xlsx("q.xlsx", Minidokument.xlsxMitBlattname(MAIL, "Text ohne Fund")));
        scannen();
        Path ziel = ordner.resolve("ausgabe.xlsx");

        speichern(ziel);

        String erwartet = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.RESTFUND, 1));
        assertEquals(erwartet, sitzung.statusleiste().meldung());
        assertFalse(erwartet.contains(MAIL));
        assertFalse(Files.exists(ziel), "es wird nichts gespeichert");
        assertEquals(ScanZustand.GUELTIG, sitzung.scanZustand());
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.DATEI_SPEICHERN));
    }

    @Test
    void einVonHandMarkierterWertAlsBlattnameSperrtDasSpeichern_s3() throws Exception {
        laden(xlsx("q.xlsx", Minidokument.xlsxMitBlattname("Mustermann", "Kunde Mustermann")));
        scannen();
        int start = sitzung.geladeneDatei().orElseThrow().text().indexOf("Mustermann");
        sitzung.markierungHinzufuegen(start, start + "Mustermann".length());
        Path ziel = ordner.resolve("ausgabe.xlsx");

        speichern(ziel);

        assertEquals(Texte.ablehnung(new DateiAbgelehnt(Ablehnung.RESTFUND, 1)), sitzung.statusleiste().meldung());
        assertFalse(Files.exists(ziel));
    }

    // ------------------------------------------------------------------ AK-6, AK-69, AK-70

    @Test
    void dieTextdarstellungenNennenKeinenWertUndDasZuruecksetzenBeendetDenDateimodus() throws Exception {
        laden(xlsx("liste-" + NAMENSMARKE + ".xlsx", Minidokument.xlsxMitAutor(AUTOR, "Mail " + MAIL)));
        scannen();
        speichern(ordner.resolve("ausgabe.xlsx"));

        String alles = sitzung + " " + sitzung.dateibedienung() + " " + sitzung.geladeneDatei().orElseThrow();
        assertFalse(alles.contains(MAIL) || alles.contains(AUTOR) || alles.contains(NAMENSMARKE), alles);
        assertFalse(sitzung.statusleiste().meldung().contains(NAMENSMARKE));
        assertFalse(dialoge.fehler.toString().contains(NAMENSMARKE));
        assertTrue(sitzung.zuruecksetzenAnfordern());
        assertTrue(sitzung.geladeneDatei().isEmpty());
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.EINGABE_BEARBEITEN));
    }
}
