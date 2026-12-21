package de.skillshield.ui.logik;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Dateibericht;
import de.skillshield.io.Dateiformat;
import de.skillshield.io.pdf.PdfBaukasten;
import de.skillshield.ui.logik.Attrappen.TestZwischenablage;
import de.skillshield.ui.logik.DateiAttrappen.DateiDialoge;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * datei-import-pdf T-6: Laden, Bericht, Scannen, Markieren, Rückfrage, Speichern als {@code .txt} und Rückübersetzen
 * mit einer PDF-Quelle über die {@link Sitzung} (AK-4 bis AK-6, AK-7, AK-16, AK-28, AK-39 bis AK-44, AK-55; N-49),
 * ohne Bildschirm und ohne Dialog. Die PDF-Dateien baut {@link PdfBaukasten} (Testbaum von skillshield-io, ohne
 * Bibliothek); alle Werte sind erfunden, alle Dateien liegen in {@code @TempDir}.
 */
class SitzungPdfTest {

    private static final String MAIL = "anna.beispiel@example.org";
    private static final String MAIL2 = "bernd.beispiel@example.org";
    /** Eine Marke im Namen von Datei und Ordner: darf nirgends außer im Anzeigefeld erscheinen (AK-40). */
    private static final String NAMENSMARKE = "pdfnamensmarke-xk4";
    private static final String EINLEITUNG = "Aus dieser PDF-Datei wird nur der Seitentext übernommen. "
            + "Nicht übernommen: ";

    @TempDir
    Path ordner;

    private final DateiDialoge dialoge = new DateiDialoge();
    private final TestZwischenablage ablage = new TestZwischenablage();
    private Sitzung sitzung;

    @BeforeEach
    void aufbau() {
        sitzung = Sitzung.standard(ablage, dialoge);
    }

    /** Eine zweiseitige Datei mit zwei verschiedenen Adressen und einem Wiederholungsfund; ohne Zusatzinhalt. */
    private static PdfBaukasten zweiSeiten() {
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().zeile(50, 800, 12, "Ticket eins, Melder " + MAIL).zeile(50, 784, 12, "Dienst neu gestartet");
        k.seite().zeile(50, 800, 12, "Weiter mit " + MAIL2 + " und noch einmal " + MAIL);
        return k;
    }

    private Path schreibe(String name, byte[] bytes) throws IOException {
        return Files.write(ordner.resolve(name), bytes);
    }

    private void laden(Path pfad) {
        dialoge.oeffnenPfade.add(pfad.toString());
        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiOeffnenAnfordern(""));
    }

    private void scannen() {
        Attrappen.scannen(sitzung, "ignoriert im Dateimodus");
    }

    private Optional<DateiAuftrag> speichernAnfordern(Path ziel) {
        dialoge.speichernPfade.add(ziel.toString());
        return sitzung.dateiSpeichernAnfordern();
    }

    /** bedienung-aufraeumen T-1 (AK-2, AK-4, AK-6, V-2): der Hinweis zur Datei folgt dem Lebenslauf des Berichts. */
    @Test
    void derDateihinweisIstLeerVorLadenWaehrendDesAuftragsNachAblehnungUndNachZuruecksetzen() throws IOException {
        assertTrue(sitzung.dateihinweis().isEmpty(), "vor dem Laden");

        dialoge.oeffnenPfade.add(schreibe("a.pdf", zweiSeiten().bytes()).toString());
        Optional<DateiAuftrag> auftrag = sitzung.dateiOeffnenAnfordern("");
        assertTrue(auftrag.isPresent());
        assertTrue(sitzung.dateihinweis().isEmpty(), "während des laufenden Ladeauftrags");
        DateiAttrappen.ausfuehren(sitzung, auftrag);
        assertEquals(Texte.HINWEIS_DATEI_PDF, sitzung.dateihinweis().orElseThrow(), "mit geladener PDF-Datei");

        assertTrue(sitzung.zuruecksetzenAnfordern());
        assertTrue(sitzung.dateihinweis().isEmpty(), "nach dem Zurücksetzen");

        laden(schreibe("kaputt.pdf", new byte[] {1, 2, 3}));
        assertTrue(sitzung.geladeneDatei().isEmpty(), "die kaputte Datei wurde abgelehnt");
        assertTrue(sitzung.dateihinweis().isEmpty(), "nach der Ablehnung");
    }

    // ------------------------------------------------------------------ Laden und Bericht (AK-4, AK-7, AK-55)

    @Test
    void ladenMeldetDieSeitenzahlOhneNamenUndZeigtDenBerichtMitDenZahlen() throws IOException {
        Path ordnerMitMarke = Files.createDirectory(ordner.resolve("ordner-" + NAMENSMARKE));
        Path quelle = Files.write(ordnerMitMarke.resolve("datei-" + NAMENSMARKE + ".pdf"), zweiSeiten().bytes());

        laden(quelle);

        assertEquals("Datei geladen: PDF-Dokument, 2 Seiten", sitzung.statusleiste().meldung());
        String bericht = sitzung.dateibericht().orElseThrow();
        assertTrue(bericht.startsWith("Format: PDF-Dokument. Seiten: 2. "), bericht);
        for (String stichwort : List.of("Zeichen: ", "Seiten ohne Inhalt: 0", "Seiten mit seitenfüllendem Bild: 0",
                "Bilder: 0", "Links: 0", "Kommentare und Anmerkungen: 0", "Formularfelder: 0 (davon ausgefüllt: 0)",
                "Anhänge: 0", "Ebenen: 0", "JavaScript vorhanden: nein", "Lesezeichen: 0", "Aufgelöste Zeichen: ",
                "Entfernte Zeichen: ", "Zeilen mit Bindestrich am Ende: 0")) {
            assertTrue(bericht.contains(stichwort), stichwort + " in " + bericht);
        }
        assertTrue(bericht.endsWith("Metadaten, Lesezeichen und Link-Ziele werden nicht übernommen; "
                + "Text in Bildern wird nicht geprüft."), bericht);
        assertFalse(bericht.contains("Einheiten") || bericht.contains("Zeichensatz"), "bei PDF ohne Zeichensatz");
        assertFalse(sitzung.bedienzustand().istAktiv(Funktion.EINGABE_BEARBEITEN));
        assertEquals(ScanZustand.KEIN_SCAN, sitzung.scanZustand());
        StringBuilder alles = new StringBuilder(sitzung.statusleiste().meldung());
        alles.append(sitzung).append(sitzung.dateibedienung()).append(bericht).append(dialoge.fehler)
                .append(sitzung.bedienzustand().sperrgrund().values());
        assertFalse(alles.toString().contains(NAMENSMARKE), "Name und Ordner stehen nur im Anzeigefeld");
        assertTrue(sitzung.dateianzeige().orElseThrow().contains(NAMENSMARKE));
    }

    @Test
    void derBerichtNenntDieZahlenAllerNichtUebernommenenInhalte() throws IOException {
        PdfBaukasten k = PdfBaukasten.neu();
        PdfBaukasten.Seite s = k.seite().zeile(50, 800, 12, "Text mit Zusatz");
        k.kommentar(s, "Hinweis", "Autor");
        k.link(s, "https://beispiel.example.invalid/");
        k.feld(s, "F1", "Wert", null);
        k.feld(s, "F2", null, null);
        k.anhang("anlage.txt", "x".getBytes(StandardCharsets.ISO_8859_1));
        k.javascript("var x = 1;");
        k.ebene("E", true);
        k.gliederung(PdfBaukasten.lit("Kapitel"));

        laden(schreibe("zusatz.pdf", k.bytes()));

        String bericht = sitzung.dateibericht().orElseThrow();
        assertTrue(bericht.contains("Links: 1. Kommentare und Anmerkungen: 1. Formularfelder: 2 (davon ausgefüllt: 1). "
                + "Anhänge: 1. Ebenen: 1. JavaScript vorhanden: ja. Lesezeichen: 1."), bericht);
        for (String nie : List.of("Hinweis", "Autor", "beispiel.example.invalid", "Wert", "anlage", "Kapitel")) {
            assertFalse(bericht.contains(nie), "kein Inhalt im Bericht: " + nie);
        }
    }

    @Test
    void waehrendDesLesensStehtBeiPdfDatei_wirdGelesen_beiTextDatei_wirdGeprueft() throws IOException {
        dialoge.oeffnenPfade.add(schreibe("a.pdf", zweiSeiten().bytes()).toString());
        Optional<DateiAuftrag> pdf = sitzung.dateiOeffnenAnfordern("");
        assertEquals(Texte.DATEI_WIRD_GELESEN, sitzung.statusleiste().meldung());
        DateiAttrappen.ausfuehren(sitzung, pdf);

        dialoge.oeffnenPfade.add(Files.writeString(ordner.resolve("b.txt"), "Text " + MAIL).toString());
        Optional<DateiAuftrag> text = sitzung.dateiOeffnenAnfordern("");
        assertEquals(Texte.DATEI_WIRD_GEPRUEFT, sitzung.statusleiste().meldung());
        DateiAttrappen.ausfuehren(sitzung, text);
    }

    @Test
    void eineGeladenePdfIstKeinOfficeModusUndDerVorschlagNenntDieAusgabeEndung() throws IOException {
        laden(schreibe("a.pdf", zweiSeiten().bytes()));

        assertFalse(sitzung.dateibedienung().officeModus(), "PDF hat keine Einheiten mit Trennstellen");
        assertEquals("pseudonymisiert.txt", Dateibedienung.vorschlag(Dateiformat.PDF, Texte.VORSCHLAG_NAME));
        assertEquals("pseudonymisiert.docx", Dateibedienung.vorschlag(Dateiformat.DOCX, Texte.VORSCHLAG_NAME));
        assertEquals("rueckuebersetzt.csv", Dateibedienung.vorschlag(Dateiformat.CSV, Texte.VORSCHLAG_NAME_RUECK));
    }

    // ------------------------------------------------------------------ Scannen und Markieren (AK-5, AK-6, AK-16)

    @Test
    void derScanImDateimodusNimmtDenTextDerPdfDateiUndBereich3ErsetztDieAngewaehltenFunde() throws IOException {
        laden(schreibe("a.pdf", zweiSeiten().bytes()));
        String text = sitzung.geladeneDatei().orElseThrow().text();
        assertTrue(text.contains(MAIL) && text.contains(MAIL2));

        ScanAuftrag auftrag = sitzung.scanAnfordern("etwas ganz anderes ohne Fund").orElseThrow();
        sitzung.scanAbgeschlossen(auftrag, auftrag.ausfuehren());

        assertEquals(ScanZustand.GUELTIG, sitzung.scanZustand());
        assertEquals(3, sitzung.zeilen().size(), "drei Vorkommen im Text der Datei, nicht im Feldinhalt");
        assertEquals(text.replace(MAIL, "[[EMAIL_1]]").replace(MAIL2, "[[EMAIL_2]]"), sitzung.textFuerKi());
    }

    @Test
    void einVonHandMarkierterWertImPdfTextWirdWieBeiTextdateienErsetzt() throws IOException {
        laden(schreibe("a.pdf", zweiSeiten().bytes()));
        scannen();
        String text = sitzung.geladeneDatei().orElseThrow().text();
        int start = text.indexOf("Dienst neu gestartet");

        sitzung.markierungHinzufuegen(start, start + "Dienst".length());

        assertTrue(sitzung.zeilen().size() > 3, "ein manueller Fund kam dazu");
        assertFalse(sitzung.textFuerKi().contains("Dienst neu"), sitzung.textFuerKi());
        assertTrue(sitzung.textFuerKi().contains(" neu gestartet"));
    }

    // ------------------------------------------------------------------ Speichern als .txt (AK-38 bis AK-41)

    @Test
    void speichernSchreibtBereich3AlsTxtInUtf8SchlaegtPseudonymisiertTxtVorUndLaesstDieQuelleUnveraendert()
            throws IOException {
        Path ordnerMitMarke = Files.createDirectory(ordner.resolve("ordner-" + NAMENSMARKE));
        Path quelle = Files.write(ordnerMitMarke.resolve("datei-" + NAMENSMARKE + ".pdf"), zweiSeiten().bytes());
        byte[] vorher = Files.readAllBytes(quelle);
        laden(quelle);
        scannen();
        Path ziel = ordner.resolve("ausgabe.txt");

        DateiAttrappen.ausfuehren(sitzung, speichernAnfordern(ziel));

        String erwartet = sitzung.textFuerKi();
        assertArrayEquals(erwartet.getBytes(StandardCharsets.UTF_8), Files.readAllBytes(ziel), "UTF-8 ohne Kennung");
        assertEquals(List.of("pseudonymisiert.txt"), dialoge.vorschlaege, "AK-40: allgemeiner Name ohne die Quelle");
        assertEquals(List.of(Dateiformat.TXT), dialoge.speichernFormate, "AK-53: der Dialog filtert auf .txt");
        assertArrayEquals(vorher, Files.readAllBytes(quelle), "AK-41: die Quelle bleibt unverändert");
        assertEquals("Datei gespeichert (3 Stellen ersetzt). Die Originaldatei ist unverändert.",
                sitzung.statusleiste().meldung());
        assertEquals(List.of(), dialoge.fragen, "ohne nicht Übernommenes keine Rückfrage (AK-28)");
        assertFalse(erwartet.contains(MAIL) || erwartet.contains(MAIL2));
        assertFalse(dialoge.vorschlaege.get(0).contains(NAMENSMARKE));
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN), "Zuordnung eingefroren");
    }

    @Test
    void linksLesezeichenEbenenUndJavaScriptLoesenKeineRueckfrageAus() throws IOException {
        PdfBaukasten k = PdfBaukasten.neu();
        PdfBaukasten.Seite s = k.seite().zeile(50, 800, 12, "Text " + MAIL);
        k.link(s, "https://beispiel.example.invalid/");
        k.ebene("E", true);
        k.javascript("var x = 1;");
        k.gliederung(PdfBaukasten.lit("Kapitel"));
        laden(schreibe("a.pdf", k.bytes()));
        scannen();

        DateiAttrappen.ausfuehren(sitzung, speichernAnfordern(ordner.resolve("a.txt")));

        assertEquals(List.of(), dialoge.fragen);
        assertEquals(List.of(), dialoge.fragetexte);
        assertTrue(Files.exists(ordner.resolve("a.txt")));
    }

    @Test
    void einZielOhneEndungBekommtTxtEineAndereEndungAuchPdfIstM16MitDemWegZurTextdatei() throws IOException {
        Path quelle = schreibe("a.pdf", zweiSeiten().bytes());
        laden(quelle);
        scannen();

        DateiAttrappen.ausfuehren(sitzung, speichernAnfordern(ordner.resolve("ohne-endung")));
        assertTrue(Files.exists(ordner.resolve("ohne-endung.txt")), "AK-39: fehlt die Endung, wird .txt angehängt");

        byte[] pdfVorher = Files.readAllBytes(quelle);
        for (String name : List.of("aus.pdf", "aus.docx", "aus.exe")) {
            DateiAttrappen.ausfuehren(sitzung, speichernAnfordern(ordner.resolve(name)));
            String meldung = sitzung.statusleiste().meldung();
            assertTrue(meldung.contains("Ziel") && meldung.contains("nicht zulässig"), name + ": " + meldung);
            assertTrue(meldung.contains("Bei PDF-Dateien wird als Textdatei (.txt) gespeichert."), meldung);
            assertFalse(Files.exists(ordner.resolve(name)), name + " wurde nicht geschrieben");
            assertEquals(meldung, dialoge.fehler.get(dialoge.fehler.size() - 1));
        }
        assertArrayEquals(pdfVorher, Files.readAllBytes(quelle));
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.DATEI_SPEICHERN), "der Scan bleibt gültig");
    }

    @Test
    void einBestehendesZielWirdNurNachRueckfrageErsetzt() throws IOException {
        laden(schreibe("a.pdf", zweiSeiten().bytes()));
        scannen();
        Path ziel = Files.writeString(ordner.resolve("alt.txt"), "alt");
        dialoge.antworten.put(Rueckfrage.ZIEL_ERSETZEN, false);

        DateiAttrappen.ausfuehren(sitzung, speichernAnfordern(ziel));

        assertEquals("alt", Files.readString(ziel), "bei Abbrechen bleibt die Zieldatei");
        assertEquals(List.of(Rueckfrage.ZIEL_ERSETZEN), dialoge.fragen);

        dialoge.antworten.put(Rueckfrage.ZIEL_ERSETZEN, true);
        DateiAttrappen.ausfuehren(sitzung, speichernAnfordern(ziel));
        assertEquals(sitzung.textFuerKi(), Files.readString(ziel, StandardCharsets.UTF_8));
    }

    @Test
    void ohneAngewaehltenFundFragtDasProgrammZuerstOhneErsetzungUndDannNachDemNichtUebernommenen() throws IOException {
        PdfBaukasten k = PdfBaukasten.neu();
        k.kommentar(k.seite().zeile(50, 800, 12, "Text ohne Fund"), "Hinweis", "Autor");
        laden(schreibe("a.pdf", k.bytes()));
        scannen();
        Path ziel = ordner.resolve("a.txt");

        DateiAttrappen.ausfuehren(sitzung, speichernAnfordern(ziel));

        assertEquals(List.of(Rueckfrage.OHNE_ERSETZUNG_SPEICHERN, Rueckfrage.PDF_NICHT_UEBERNOMMEN), dialoge.fragen);
        assertEquals("Text ohne Fund", Files.readString(ziel, StandardCharsets.UTF_8));
    }

    // ------------------------------------------------------------------ Rückfrage (AK-28, D-11)

    private PdfBaukasten mitInhalt(String art) {
        PdfBaukasten k = PdfBaukasten.neu();
        PdfBaukasten.Seite s = k.seite().zeile(50, 800, 12, "Text " + MAIL);
        switch (art) {
            case "kommentar" -> {
                k.kommentar(s, "Hinweis", "Autor");
                k.freitext(s, "Freitext");
            }
            case "feld" -> {
                k.feld(s, "F1", "Wert", null);
                k.feld(s, "F2", "Wert", null);
                k.feld(s, "F3", null, null);
            }
            case "anhang" -> k.anhang("anlage.txt", "x".getBytes(StandardCharsets.ISO_8859_1));
            case "bild" -> {
                int nr = k.bild(8, 8, new byte[64], false, "");
                s.xobjekt("Im1", nr).zeichne("Im1", 595, 842, 0, 0);
            }
            default -> throw new IllegalArgumentException(art);
        }
        return k;
    }

    @Test
    void jederAusloeserDerRueckfrageNenntNurSeineZahlUndEndetMitFortfahren() throws IOException {
        String[][] erwartet = {
            {"kommentar", "2 Kommentare oder Anmerkungen"},
            {"feld", "2 ausgefüllte Formularfelder"},
            {"anhang", "1 Anhang"},
            {"bild", "1 Seite mit seitenfüllendem Bild"}};
        for (String[] fall : erwartet) {
            DateiDialoge d = new DateiDialoge();
            Sitzung s = Sitzung.standard(new TestZwischenablage(), d);
            d.oeffnenPfade.add(schreibe(fall[0] + ".pdf", mitInhalt(fall[0]).bytes()).toString());
            DateiAttrappen.ausfuehren(s, s.dateiOeffnenAnfordern(""));
            Attrappen.scannen(s, "x");
            Path ziel = ordner.resolve(fall[0] + ".txt");
            d.speichernPfade.add(ziel.toString());

            DateiAttrappen.ausfuehren(s, s.dateiSpeichernAnfordern());

            assertEquals(List.of(Rueckfrage.PDF_NICHT_UEBERNOMMEN), d.fragen, fall[0]);
            assertEquals(1, d.fragetexte.size(), fall[0]);
            String text = d.fragetexte.get(0);
            assertEquals(EINLEITUNG + fall[1] + ". Fortfahren?", text, fall[0]);
            assertTrue(Files.exists(ziel), fall[0] + ": nach Ja wird geschrieben");
        }
    }

    @Test
    void mehrereAusloeserStehenZusammenInDerReihenfolgeDerAnforderung() throws IOException {
        PdfBaukasten k = mitInhalt("kommentar");
        PdfBaukasten.Seite s = k.seite(1);
        k.feld(s, "F1", "Wert", null);
        k.anhang("anlage.txt", "x".getBytes(StandardCharsets.ISO_8859_1));
        laden(schreibe("a.pdf", k.bytes()));
        scannen();

        DateiAttrappen.ausfuehren(sitzung, speichernAnfordern(ordner.resolve("a.txt")));

        assertEquals(EINLEITUNG + "2 Kommentare oder Anmerkungen, 1 ausgefülltes Formularfeld, 1 Anhang. Fortfahren?",
                dialoge.fragetexte.get(0));
    }

    @Test
    void abbrechenBeiDerRueckfrageSchreibtNichtsUndLaesstDenScanGueltigDanachGehtEsMitJa() throws IOException {
        laden(schreibe("a.pdf", mitInhalt("kommentar").bytes()));
        scannen();
        String vorher = sitzung.statusleiste().meldung();
        dialoge.antworten.put(Rueckfrage.PDF_NICHT_UEBERNOMMEN, false);
        Path ziel = ordner.resolve("a.txt");

        Optional<DateiAuftrag> auftrag = speichernAnfordern(ziel);

        assertTrue(auftrag.isEmpty());
        assertFalse(Files.exists(ziel), "bei Abbrechen wird nichts geschrieben");
        assertEquals(0, dialoge.speichernAufrufe, "kein Zieldialog vor der Rückfrage");
        assertEquals(vorher, sitzung.statusleiste().meldung());
        assertEquals(ScanZustand.GUELTIG, sitzung.scanZustand());
        assertFalse(sitzung.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN), "nichts eingefroren");

        dialoge.antworten.put(Rueckfrage.PDF_NICHT_UEBERNOMMEN, true);
        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiSpeichernAnfordern());
        assertEquals(1, dialoge.speichernAufrufe);
        assertTrue(Files.exists(ziel));
    }

    @Test
    void dieRueckfrageStehtAuchImBerichtAlsZahlDerGeladenenDatei() throws IOException {
        laden(schreibe("a.pdf", mitInhalt("kommentar").bytes()));
        Dateibericht.Pdf pdf = sitzung.geladeneDatei().orElseThrow().bericht().pdf().orElseThrow();

        assertTrue(pdf.rueckfrageNoetig());
        assertEquals(2, pdf.kommentare());
        assertEquals(Texte.pdfNichtUebernommenFrage(pdf), EINLEITUNG + "2 Kommentare oder Anmerkungen. Fortfahren?");
    }

    // ------------------------------------------------------------------ Rückübersetzen (AK-42 bis AK-44)

    @Test
    void eineTxtAusEinerPdfWirdZurueckuebersetztEinePdfAlsQuelleIstM22OhneZustandsaenderung() throws IOException {
        laden(schreibe("a.pdf", zweiSeiten().bytes()));
        scannen();
        String original = sitzung.geladeneDatei().orElseThrow().text();
        Path ausgabe = ordner.resolve("ausgabe.txt");
        DateiAttrappen.ausfuehren(sitzung, speichernAnfordern(ausgabe));
        var zuordnung = sitzung.statusleiste().zuordnung();
        String meldungVorher = sitzung.statusleiste().meldung();
        String bedienungVorher = sitzung.dateibedienung().toString();

        // eine PDF-Datei als Quelle der Rückübersetzung: M-22, bevor ein Auftrag entsteht
        dialoge.oeffnenPfade.add(schreibe("andere.pdf", zweiSeiten().bytes()).toString());
        Optional<DateiAuftrag> auftrag = sitzung.dateiZurueckuebersetzenAnfordern();

        assertTrue(auftrag.isEmpty(), "kein Auftrag für eine PDF-Quelle");
        String m22 = sitzung.statusleiste().meldung();
        assertTrue(m22.contains("Textdatei") && m22.contains("zurück") && m22.contains("PDF"), m22);
        assertEquals(m22, dialoge.fehler.get(dialoge.fehler.size() - 1));
        assertFalse(m22.contains("andere"), "kein Name in der Meldung");
        assertEquals(zuordnung, sitzung.statusleiste().zuordnung());
        assertEquals(bedienungVorher, sitzung.dateibedienung().toString());
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN), "der Zustand bleibt");
        assertNotEquals(meldungVorher, m22);
        assertTrue(sitzung.dateibedienung().toString().contains("quellen=1"),
                "die Quelle der Rückübersetzung wurde nicht gemerkt");

        // die Textdatei aus der PDF lässt sich zurückübersetzen: byte-gleich zum Text der Datei (AK-42)
        Path rueck = ordner.resolve("rueck.txt");
        dialoge.oeffnenPfade.add(ausgabe.toString());
        dialoge.speichernPfade.add(rueck.toString());
        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiZurueckuebersetzenAnfordern());
        assertArrayEquals(original.getBytes(StandardCharsets.UTF_8), Files.readAllBytes(rueck));
        assertTrue(dialoge.fragen.contains(Rueckfrage.KLARTEXT_SPEICHERN), "AK-44: der Klartext-Hinweis bleibt");
    }

    @Test
    void nachZuruecksetzenKannDieTextdateiNichtMehrZurueckuebersetztWerden() throws IOException {
        laden(schreibe("a.pdf", zweiSeiten().bytes()));
        scannen();
        DateiAttrappen.ausfuehren(sitzung, speichernAnfordern(ordner.resolve("ausgabe.txt")));
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN));

        assertTrue(sitzung.zuruecksetzenAnfordern());

        assertFalse(sitzung.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN));
        assertFalse(sitzung.bedienzustand().sperrgrund().get(Funktion.DATEI_ZURUECKUEBERSETZEN).isBlank(),
                "der Sperrgrund ist sichtbar");
        assertTrue(sitzung.dateiZurueckuebersetzenAnfordern().isEmpty());
        assertEquals(1, dialoge.oeffnenAufrufe, "nur das Laden öffnete den Dialog");
    }

    // ------------------------------------------------------------------ Rückfragen und Verwerfen (AK-5, AK-6, AK-44)

    /** Eine PDF laden, scannen und als .txt speichern: die Zuordnung ist eingefroren, Zurückübersetzen frei. */
    private Path pdfGespeichert() throws IOException {
        laden(schreibe("a.pdf", zweiSeiten().bytes()));
        scannen();
        Path ausgabe = ordner.resolve("ausgabe.txt");
        DateiAttrappen.ausfuehren(sitzung, speichernAnfordern(ausgabe));
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN));
        return ausgabe;
    }

    private void istNichtMehrZurueckuebersetzbar() {
        assertFalse(sitzung.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN));
        int aufrufe = dialoge.oeffnenAufrufe;
        assertTrue(sitzung.dateiZurueckuebersetzenAnfordern().isEmpty());
        assertEquals(aufrufe, dialoge.oeffnenAufrufe, "kein Auswahldialog bei gesperrter Funktion");
    }

    @Test
    void einNeuerScanNachDemPdfSpeichernFragtMitNeuerScanAbbrechenLaesstAllesUndJaMachtDieTxtUnbrauchbar()
            throws IOException {
        pdfGespeichert();
        String bereich3 = sitzung.textFuerKi();
        var zuordnung = sitzung.statusleiste().zuordnung();
        dialoge.fragen.clear();
        dialoge.antworten.put(Rueckfrage.NEUER_SCAN, false);

        assertTrue(sitzung.scanAnfordern("egal").isEmpty(), "AK-6: Abbrechen startet keinen Scan");

        assertEquals(List.of(Rueckfrage.NEUER_SCAN), dialoge.fragen);
        assertEquals(ScanZustand.GUELTIG, sitzung.scanZustand());
        assertEquals(bereich3, sitzung.textFuerKi());
        assertEquals(zuordnung, sitzung.statusleiste().zuordnung());
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN), "alles wie vorher");

        dialoge.antworten.put(Rueckfrage.NEUER_SCAN, true);
        ScanAuftrag auftrag = sitzung.scanAnfordern("egal").orElseThrow();
        sitzung.scanAbgeschlossen(auftrag, auftrag.ausfuehren());

        assertEquals(List.of(Rueckfrage.NEUER_SCAN, Rueckfrage.NEUER_SCAN), dialoge.fragen);
        istNichtMehrZurueckuebersetzbar();
    }

    @Test
    void beendenFragtMitBeendenAbbrechenLaesstAllesUndJaVerwirftDieDateiUndDieZuordnung() throws IOException {
        pdfGespeichert();
        String bereich3 = sitzung.textFuerKi();
        dialoge.fragen.clear();
        dialoge.antworten.put(Rueckfrage.BEENDEN, false);

        assertFalse(sitzung.beendenAnfordern(), "AK-6: Abbrechen beim Beenden");

        assertEquals(List.of(Rueckfrage.BEENDEN), dialoge.fragen);
        assertTrue(sitzung.geladeneDatei().isPresent());
        assertTrue(sitzung.dateibedienung().dateimodus());
        assertEquals(bereich3, sitzung.textFuerKi());
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN));

        dialoge.antworten.put(Rueckfrage.BEENDEN, true);
        assertTrue(sitzung.beendenAnfordern());

        assertEquals(List.of(Rueckfrage.BEENDEN, Rueckfrage.BEENDEN), dialoge.fragen);
        assertTrue(sitzung.geladeneDatei().isEmpty(), "AK-44: die Datei ist verworfen");
        assertFalse(sitzung.dateibedienung().dateimodus());
        assertEquals("", sitzung.textFuerKi());
        istNichtMehrZurueckuebersetzbar();
    }

    @Test
    void zuruecksetzenFragtMitZuruecksetzenAbbrechenLaesstAllesUndJaVerwirftDieDateiDenBerichtUndDieZuordnung()
            throws IOException {
        pdfGespeichert();
        String bereich3 = sitzung.textFuerKi();
        dialoge.fragen.clear();
        dialoge.antworten.put(Rueckfrage.ZURUECKSETZEN, false);

        assertFalse(sitzung.zuruecksetzenAnfordern(), "AK-6: Abbrechen beim Zurücksetzen");

        assertEquals(List.of(Rueckfrage.ZURUECKSETZEN), dialoge.fragen);
        assertTrue(sitzung.geladeneDatei().isPresent());
        assertTrue(sitzung.dateibericht().isPresent());
        assertEquals(bereich3, sitzung.textFuerKi());
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN));

        dialoge.antworten.put(Rueckfrage.ZURUECKSETZEN, true);
        assertTrue(sitzung.zuruecksetzenAnfordern());

        assertTrue(sitzung.geladeneDatei().isEmpty(), "AK-44: die Datei ist verworfen");
        assertFalse(sitzung.dateibedienung().dateimodus());
        assertTrue(sitzung.dateibericht().isEmpty());
        assertTrue(sitzung.dateianzeige().isEmpty());
        assertEquals("", sitzung.textFuerKi());
        assertEquals(ScanZustand.KEIN_SCAN, sitzung.scanZustand());
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.EINGABE_BEARBEITEN), "das Eingabefeld ist wieder frei");
        istNichtMehrZurueckuebersetzbar();
    }

    @Test
    void dasLadenEinerAnderenDateiVerwirftDiePdfDenBerichtUndDenScanAberNichtDieZuordnung() throws IOException {
        pdfGespeichert();
        long stand = sitzung.dateiStand();
        String pdfText = sitzung.geladeneDatei().orElseThrow().text();

        laden(Files.writeString(ordner.resolve("b.txt"), "Andere Datei " + MAIL2, StandardCharsets.UTF_8));

        assertTrue(sitzung.dateiStand() > stand);
        assertEquals("Andere Datei " + MAIL2, sitzung.geladeneDatei().orElseThrow().text());
        assertFalse(sitzung.geladeneDatei().orElseThrow().text().contains(pdfText.substring(0, 12)));
        assertTrue(sitzung.dateibedienung().dateimodus());
        assertEquals("b.txt", sitzung.dateianzeige().orElseThrow());
        assertFalse(sitzung.dateibericht().orElseThrow().contains("PDF"), "kein PDF-Bericht mehr");
        assertEquals(ScanZustand.KEIN_SCAN, sitzung.scanZustand());
        assertEquals("", sitzung.textFuerKi());
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN),
                "die Zuordnung bleibt bis zum nächsten Scan (Stufe 1)");
    }
}
