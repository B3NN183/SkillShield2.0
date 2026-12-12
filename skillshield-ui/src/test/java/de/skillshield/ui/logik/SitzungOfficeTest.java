package de.skillshield.ui.logik;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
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
 * datei-import-stufe1 T-5: eine Word-Datei ueber die {@link Sitzung} (AK-4, AK-7, AK-31, AK-34, AK-36, AK-38, AK-41,
 * AK-49, AK-57, AK-59 bis AK-63, AK-70, AK-76) ohne Bildschirm und ohne Dialog. Die Dateien baut {@link Minidokument}
 * in {@code @TempDir}; die gespeicherte Datei liest der Test unabhaengig mit JDK-ZIP und JDK-DOM. Alle Werte sind
 * erfunden.
 */
class SitzungOfficeTest {

    private static final String MAIL = "anna.beispiel@example.org";
    private static final String AUTOR = "autormarke-k4x@example.org";
    private static final String NAMENSMARKE = "namensmarke-w9";
    private static final String W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";

    @TempDir
    Path ordner;

    private final DateiDialoge dialoge = new DateiDialoge();
    private final TestZwischenablage ablage = new TestZwischenablage();
    private Sitzung sitzung;

    @BeforeEach
    void aufbau() {
        sitzung = Sitzung.standard(ablage, dialoge);
    }

    private Path docx(String name, byte[] bytes) throws IOException {
        return Files.write(ordner.resolve(name), bytes);
    }

    private void laden(Path pfad) {
        dialoge.oeffnenPfade.add(pfad.toString());
        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiOeffnenAnfordern(""));
    }

    private void scannen() {
        Attrappen.scannen(sitzung, "wird im Dateimodus nicht gelesen");
    }

    private Optional<DateiAuftrag> speichernAnfordern(Path ziel) {
        dialoge.speichernPfade.add(ziel.toString());
        return sitzung.dateiSpeichernAnfordern();
    }

    private void speichern(Path ziel) {
        DateiAttrappen.ausfuehren(sitzung, speichernAnfordern(ziel));
    }

    /** Die Absatztexte der gespeicherten Datei, mit JDK-ZIP und DOM gelesen (nicht vom Produkt). */
    private static List<String> absaetze(Path datei) throws Exception {
        List<String> liste = new ArrayList<>();
        try (ZipFile z = new ZipFile(datei.toFile())) {
            ZipEntry e = z.getEntry("word/document.xml");
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(true);
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            NodeList ps = f.newDocumentBuilder().parse(new ByteArrayInputStream(z.getInputStream(e).readAllBytes()))
                    .getElementsByTagNameNS(W, "p");
            for (int i = 0; i < ps.getLength(); i++) {
                StringBuilder sb = new StringBuilder();
                NodeList ts = ((Element) ps.item(i)).getElementsByTagNameNS(W, "t");
                for (int k = 0; k < ts.getLength(); k++) {
                    sb.append(ts.item(k).getTextContent());
                }
                liste.add(sb.toString());
            }
        }
        return liste;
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

    // ------------------------------------------------------------------ Laden (AK-4, AK-7, AK-76)

    @Test
    void ladenZeigtEineZeileJeEinheit_MeldungOhneNamen_BerichtMitEigenschaften() throws IOException {
        laden(docx("ticket-" + NAMENSMARKE + ".docx", Minidokument.docxMitAutor(AUTOR, "Zeile eins",
                "Zeile zwei " + MAIL)));

        assertTrue(sitzung.geladeneDatei().isPresent());
        assertEquals("Zeile eins\nZeile zwei " + MAIL, sitzung.geladeneDatei().orElseThrow().text());
        assertEquals("Datei geladen: Word-Dokument, 2 Einheiten", sitzung.statusleiste().meldung());
        String bericht = sitzung.dateibericht().orElseThrow();
        assertTrue(bericht.contains("Word-Dokument"));
        assertTrue(bericht.contains("Einheiten: 2"));
        assertTrue(bericht.contains("Eigenschaften, die beim Speichern entfernt werden: 1"), bericht);
        assertFalse(bericht.contains("Zeichensatz"));
        assertFalse(bericht.contains(AUTOR) || sitzung.statusleiste().meldung().contains(NAMENSMARKE));
        assertFalse(sitzung.bedienzustand().istAktiv(Funktion.EINGABE_BEARBEITEN));
    }

    @Test
    void eineDocxMitKommentaranker_wirdMitM13AbgelehntOhneNamenUndOhneZustandsaenderung() throws IOException {
        laden(docx("kommentar-" + NAMENSMARKE + ".docx", Minidokument.docxMitKommentaranker("Text")));

        String erwartet = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.NICHT_GEPRUEFT, Teilart.KOMMENTARE));
        assertEquals(erwartet, sitzung.statusleiste().meldung());
        assertTrue(erwartet.contains("Kommentare"));
        assertFalse(erwartet.contains(NAMENSMARKE));
        assertTrue(sitzung.geladeneDatei().isEmpty());
        assertEquals(List.of(erwartet), dialoge.fehler);
        assertEquals(0, sitzung.dateiStand());
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.DATEI_OEFFNEN));
    }

    // ------------------------------------------------------------------ Speichern (AK-31, AK-49, AK-57, AK-59)

    @Test
    void speichernErgibtBereich3JeEinheit_ohneEigenschaften_mitMeldungUndUnveraendertemOriginal() throws Exception {
        Path quelle = docx("quelle.docx", Minidokument.docxMitAutor(AUTOR, "Zeile eins", "Mail " + MAIL,
                "Wieder " + MAIL));
        byte[] vorher = Files.readAllBytes(quelle);
        laden(quelle);
        scannen();
        Path ziel = ordner.resolve("ausgabe.docx");

        speichern(ziel);

        assertEquals(List.of("Zeile eins", "Mail [[EMAIL_1]]", "Wieder [[EMAIL_1]]"), absaetze(ziel));
        assertEquals(List.of(sitzung.textFuerKi().split("\n", -1)).size(), absaetze(ziel).size());
        assertEquals(sitzung.textFuerKi(), String.join("\n", absaetze(ziel)));
        assertEquals("Datei gespeichert (2 Stellen ersetzt). Die Originaldatei ist unverändert.",
                sitzung.statusleiste().meldung());
        assertFalse(alleTeile(ziel).contains(AUTOR), "die Eigenschaften sind entfernt (AK-31)");
        assertFalse(alleTeile(ziel).contains(MAIL));
        assertArrayEquals(vorher, Files.readAllBytes(quelle), "das Original bleibt byte-gleich");
        try (var dateien = Files.list(ordner)) {
            assertEquals(List.of("ausgabe.docx", "quelle.docx"),
                    dateien.map(p -> p.getFileName().toString()).sorted().toList());
        }
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN));
    }

    @Test
    void ohneAngewaehltenFundFragtDasProgrammUndSpeichertDieDateiOhneErsetzungen() throws Exception {
        laden(docx("q.docx", Minidokument.docx("Dienst neu gestartet")));
        scannen();
        Path ziel = ordner.resolve("ohne.docx");

        speichern(ziel);

        assertEquals(List.of(Rueckfrage.OHNE_ERSETZUNG_SPEICHERN), dialoge.fragen);
        assertEquals(List.of("Dienst neu gestartet"), absaetze(ziel));
    }

    @Test
    void speichernIstNurNachEinemGueltigenScanMoeglich() throws IOException {
        laden(docx("q.docx", Minidokument.docx("Mail " + MAIL)));

        assertFalse(sitzung.bedienzustand().istAktiv(Funktion.DATEI_SPEICHERN));
        assertTrue(sitzung.dateiSpeichernAnfordern().isEmpty());
        assertEquals(0, dialoge.speichernAufrufe);
    }

    @Test
    void einFundUeberDreiTextabschnitteWirdErsetztUndKommtZurueck() throws Exception {
        laden(docx("q.docx", Minidokument.docxLaeufe("Mail anna.beis", "piel@exam", "ple.org gesendet")));
        scannen();
        Path ziel = ordner.resolve("ausgabe.docx");

        speichern(ziel);

        assertEquals(List.of("Mail [[EMAIL_1]] gesendet"), absaetze(ziel));
        // zurueckuebersetzen (AK-61): die Quelle ist die gespeicherte Datei, das Ergebnis die Originalfassung
        dialoge.fragen.clear();
        dialoge.oeffnenPfade.add(ziel.toString());
        Path rueck = ordner.resolve("rueck.docx");
        dialoge.speichernPfade.add(rueck.toString());

        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiZurueckuebersetzenAnfordern());

        assertEquals(List.of(Rueckfrage.KLARTEXT_SPEICHERN), dialoge.fragen);
        assertEquals(List.of("Mail " + MAIL + " gesendet"), absaetze(rueck));
        assertEquals("Mail " + MAIL + " gesendet", sitzung.rueckuebersetzung().orElseThrow().text());
        assertTrue(sitzung.statusleiste().meldung().startsWith("Datei gespeichert (1 Stelle zurückübersetzt)"));
    }

    // ------------------------------------------------------------------ AK-38: Trennstellen

    private Sitzung mitFundUeberTabulator() {
        Sitzung s = new Sitzung(text -> {
            int i = text.indexOf("ab\tcd");
            return i < 0 ? List.of() : List.of(Finding.manual(FindingType.TEXT, "ab\tcd", i, i + 5));
        }, ablage, dialoge);
        return s;
    }

    @Test
    void einFundUeberEinenTabulatorIstGekennzeichnetUndSperrtDasSpeichernBisErAbgewaehltIst() throws Exception {
        sitzung = mitFundUeberTabulator();
        laden(docx("q.docx", Minidokument.docxMitTabulator("ab", "cd")));
        scannen();

        assertEquals(1, sitzung.zeilen().size());
        assertTrue(sitzung.nichtErsetzbar(0));
        assertFalse(sitzung.nichtErsetzbar(1), "eine ungueltige Zeile ist nicht gekennzeichnet");
        assertFalse(sitzung.bedienzustand().istAktiv(Funktion.DATEI_SPEICHERN));
        String grund = sitzung.bedienzustand().sperrgrund().get(Funktion.DATEI_SPEICHERN);
        assertTrue(grund.contains("1 Fund ist nicht ersetzbar"), grund);
        assertTrue(sitzung.dateiSpeichernAnfordern().isEmpty());

        sitzung.anwaehlen(0, false);

        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.DATEI_SPEICHERN));
        Path ziel = ordner.resolve("ausgabe.docx");
        speichern(ziel);
        assertEquals(List.of("abcd"), absaetze(ziel), "die Textabschnitte bleiben, der Tabulator bleibt Element");
    }

    @Test
    void beiTextformatenGibtEsKeinenNichtErsetzbarenFund() throws IOException {
        sitzung = mitFundUeberTabulator();
        Path txt = Files.writeString(ordner.resolve("a.txt"), "ab\tcd", StandardCharsets.UTF_8);
        laden(txt);
        scannen();

        assertFalse(sitzung.nichtErsetzbar(0));
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.DATEI_SPEICHERN));
    }

    // ------------------------------------------------------------------ AK-36: Markierung

    @Test
    void eineMarkierungUeberZweiEinheitenIstM15UndAendertDenZustandNicht() throws IOException {
        laden(docx("q.docx", Minidokument.docx("erste Zeile", "zweite Zeile")));
        scannen();
        String vorher = sitzung.textFuerKi();
        int umbruch = sitzung.geladeneDatei().orElseThrow().text().indexOf('\n');

        sitzung.markierungHinzufuegen(umbruch - 3, umbruch + 4);

        assertEquals(Texte.markierungNichtErsetzbar(), sitzung.statusleiste().meldung());
        assertTrue(sitzung.statusleiste().meldung().contains("nicht ersetzbar"));
        assertEquals(List.of(), sitzung.zeilen());
        assertEquals(vorher, sitzung.textFuerKi());
        assertEquals(ScanZustand.GUELTIG, sitzung.scanZustand());
    }

    @Test
    void eineMarkierungUeberEineTrennstelleIstM15() throws IOException {
        laden(docx("q.docx", Minidokument.docxMitTabulator("ab", "cd")));
        scannen();

        sitzung.markierungHinzufuegen(1, 4);

        assertEquals(Texte.markierungNichtErsetzbar(), sitzung.statusleiste().meldung());
        assertEquals(List.of(), sitzung.zeilen());
    }

    @Test
    void eineGanzeMarkierteZeileMitZeilenumbruchIstEineEinheitUndWirdHinzugefuegt() throws IOException {
        laden(docx("q.docx", Minidokument.docx("Server srv-alpha", "anderes", "Server srv-alpha")));
        scannen();

        sitzung.markierungHinzufuegen(0, "Server srv-alpha\n".length());

        assertEquals(2, sitzung.zeilen().size(), "beide Vorkommen derselben Zeile");
        assertEquals("Server srv-alpha", sitzung.zeilen().get(0).fund().originalValue());
        assertFalse(sitzung.nichtErsetzbar(0));
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.DATEI_SPEICHERN));
    }

    @Test
    void eineMarkierungInnerhalbEinerEinheitWirdWieBeiTextHinzugefuegt() throws Exception {
        laden(docx("q.docx", Minidokument.docx("Kunde Mustermann meldet sich", "Mustermann ruft an")));
        scannen();
        int start = sitzung.geladeneDatei().orElseThrow().text().indexOf("Mustermann");

        sitzung.markierungHinzufuegen(start, start + "Mustermann".length());

        assertEquals(2, sitzung.zeilen().size());
        Path ziel = ordner.resolve("ausgabe.docx");
        speichern(ziel);
        assertEquals(List.of("Kunde [[TEXT_1]] meldet sich", "[[TEXT_1]] ruft an"), absaetze(ziel));
    }

    @Test
    void eineUngueltigeMarkierungWirftWieBisher() throws IOException {
        laden(docx("q.docx", Minidokument.docx("kurz")));
        scannen();

        org.junit.jupiter.api.Assertions.assertThrows(IndexOutOfBoundsException.class,
                () -> sitzung.markierungHinzufuegen(0, 100));
    }

    // ------------------------------------------------------------------ AK-34: Restsuche

    @Test
    void einFundAnNichtErsetzbarerStelleSperrtDasSpeichern_M14MitZahl_derScanBleibtGueltig() throws Exception {
        laden(docx("q.docx", Minidokument.docxMitLesezeichen(MAIL, "Text ohne Fund")));
        scannen();
        Path ziel = ordner.resolve("ausgabe.docx");

        speichern(ziel);

        String erwartet = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.RESTFUND, 1));
        assertEquals(erwartet, sitzung.statusleiste().meldung());
        assertTrue(erwartet.contains("1 Stelle nicht ersetzbar"));
        assertFalse(erwartet.contains(MAIL));
        assertFalse(Files.exists(ziel), "es wird nichts gespeichert");
        assertEquals(ScanZustand.GUELTIG, sitzung.scanZustand());
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.DATEI_SPEICHERN), "erneut speichern bleibt moeglich");
        assertEquals(List.of(erwartet), dialoge.fehler);
    }

    @Test
    void einWertDerAnEinerStelleAngewaehltBleibtGibtDenRestfundNichtFrei_s5() throws Exception {
        laden(docx("q.docx", Minidokument.docxMitLesezeichen(MAIL, "Erste Mail " + MAIL + " und " + MAIL)));
        scannen();
        assertEquals(2, sitzung.zeilen().size());
        sitzung.anwaehlen(0, false);
        Path ziel = ordner.resolve("ausgabe.docx");

        speichern(ziel);

        assertEquals(Texte.ablehnung(new DateiAbgelehnt(Ablehnung.RESTFUND, 1)), sitzung.statusleiste().meldung());
        assertFalse(Files.exists(ziel));
        sitzung.anwaehlen(1, false);
        speichern(ziel);
        assertTrue(Files.exists(ziel), "erst wenn jedes Vorkommen abgewaehlt ist, ist der Wert frei");
    }

    @Test
    void einVonHandMarkierterWertAlsLesezeichenNameSperrtDasSpeichern_s3() throws Exception {
        laden(docx("q.docx", Minidokument.docxMitLesezeichen("Mustermann", "Kunde Mustermann")));
        scannen();
        int start = sitzung.geladeneDatei().orElseThrow().text().indexOf("Mustermann");
        sitzung.markierungHinzufuegen(start, start + "Mustermann".length());
        Path ziel = ordner.resolve("ausgabe.docx");

        speichern(ziel);

        assertEquals(Texte.ablehnung(new DateiAbgelehnt(Ablehnung.RESTFUND, 1)), sitzung.statusleiste().meldung());
        assertFalse(Files.exists(ziel));
    }

    @Test
    void hatDerAnwenderDenWertAbgewaehlt_wirdGespeichertUndDieZahlDerStehenGebliebenenGenannt() throws Exception {
        laden(docx("q.docx", Minidokument.docxMitLesezeichen(MAIL, "Mail " + MAIL)));
        scannen();
        assertEquals(1, sitzung.zeilen().size());
        sitzung.anwaehlen(0, false);
        Path ziel = ordner.resolve("ausgabe.docx");
        dialoge.antworten.put(Rueckfrage.OHNE_ERSETZUNG_SPEICHERN, true);

        speichern(ziel);

        assertTrue(Files.exists(ziel));
        assertTrue(sitzung.statusleiste().meldung().contains("1 Fund blieb an einer Stelle stehen"),
                sitzung.statusleiste().meldung());
        assertTrue(sitzung.statusleiste().meldung().startsWith("Datei gespeichert (0 Stellen ersetzt)."));
    }

    // ------------------------------------------------------------------ AK-6, AK-69, AK-70

    @Test
    void dieTextdarstellungenNennenKeinenWertUndDasZuruecksetzenBeendetDenDateimodus() throws Exception {
        laden(docx("ticket-" + NAMENSMARKE + ".docx", Minidokument.docxMitAutor(AUTOR, "Mail " + MAIL)));
        scannen();
        speichern(ordner.resolve("ausgabe.docx"));

        String alles = sitzung + " " + sitzung.dateibedienung() + " " + sitzung.geladeneDatei().orElseThrow();
        assertFalse(alles.contains(MAIL) || alles.contains(AUTOR) || alles.contains(NAMENSMARKE), alles);
        assertFalse(sitzung.statusleiste().meldung().contains(NAMENSMARKE));
        assertFalse(dialoge.fehler.toString().contains(NAMENSMARKE));
        assertTrue(sitzung.zuruecksetzenAnfordern());
        assertTrue(sitzung.geladeneDatei().isEmpty());
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.EINGABE_BEARBEITEN));
    }
}
