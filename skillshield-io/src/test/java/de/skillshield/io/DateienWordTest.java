package de.skillshield.io;

import static de.skillshield.io.TextDateiHilfe.lade;
import static de.skillshield.io.TextDateiHilfe.schreibe;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.pseudonymize.PlaceholderMapping;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.io.TextDateiHilfe.Zustand;
import de.skillshield.io.office.OoxmlBaukasten;
import de.skillshield.io.office.WordTestHilfe;
import de.skillshield.io.office.XmlLeser;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Die Fassade fuer {@code .docx} (datei-import-stufe1 T-5; AK-1, AK-3, AK-14 (Office), AK-23 (Office-Datei), AK-30,
 * AK-33, AK-34, AK-36 bis AK-38, AK-48, AK-49, AK-57, AK-61, AK-63, V-3, V-6): Laden ueber echte Dateien in
 * {@code @TempDir}, Pseudonymisieren, Rueckuebersetzen, Restsuche, feste Werte bei Programmfehlern. Alle Daten sind
 * erfunden; keine Meldung nennt einen Wert.
 */
class DateienWordTest {

    private static final String MARKE = "wortmarke-5e2a@example.org";

    @TempDir
    Path wurzel;

    private GeladeneDatei laden(byte[] docx) throws Exception {
        return lade(schreibe(wurzel, "q" + docx.length + ".docx", docx));
    }

    private static Function<String, List<Finding>> scan() {
        return DateiTestHilfe.standard();
    }

    /** Scannt wie die Sitzung (Umschlag je Einheit) und pseudonymisiert einmal ueber den ganzen Text. */
    private record Lauf(String bereich3, PlaceholderMapping zuordnung, List<Finding> funde,
            Function<String, List<Finding>> scanner) {
        @Override
        public String toString() {
            return "Lauf[funde=" + funde.size() + "]";
        }
    }

    private static Lauf lauf(GeladeneDatei d) {
        Function<String, List<Finding>> scanner = d.einheitenweise(scan());
        List<Finding> funde = scanner.apply(d.text());
        PseudonymizationResult r = new Pseudonymizer().pseudonymize(d.text(), funde);
        return new Lauf(r.text(), r.mapping(), funde, scanner);
    }

    private static Ausgabe speichern(GeladeneDatei d, Lauf l) throws DateiAbgelehnt {
        return Dateien.pseudonymisiert(d, l.bereich3(), l.funde(), l.zuordnung(), l.scanner(), Set.of());
    }

    // ------------------------------------------------------------------ Laden und Ablehnen

    @Test
    void eineDocxWirdGeladen_mitEinheitenTextUndBericht() throws Exception {
        byte[] docx = new OoxmlBaukasten.Docx().kern("creator", MARKE).app("Company", MARKE).eigene("P", MARKE)
                .absatz("Gemeldet von " + MARKE).tabelle(new String[][] {{"a", "b"}}).bytes();
        Path datei = schreibe(wurzel, "ticket.docx", docx);
        Zustand vorher = TextDateiHilfe.zustand(datei);

        GeladeneDatei d = lade(datei);

        assertEquals(Dateiformat.DOCX, d.format());
        assertEquals("Gemeldet von " + MARKE + "\na\nb", d.text());
        assertEquals(3, d.einheitenzahl());
        Dateibericht b = d.bericht();
        assertEquals(Dateiformat.DOCX, b.format());
        assertEquals(3, b.einheiten());
        assertEquals(3, b.eigenschaften(), "core, app und custom werden beim Speichern geleert");
        assertTrue(b.zeichensatz().isEmpty());
        assertEquals(0, b.ausgeblendeteBlaetter() + b.ausgeblendeteZeilen() + b.ausgeblendeteSpalten());
        assertFalse(d.toString().contains(MARKE));
        assertEquals("GeladeneDatei[format=DOCX, einheiten=3, zeichen=" + d.text().length() + "]", d.toString());
        assertTrue(vorher.gleich(TextDateiHilfe.zustand(datei)), "die Quelle bleibt unveraendert (AK-48)");
    }

    @Test
    void jedeAblehnungLaedtNichtsUndNenntKeinenInhalt() throws Exception {
        byte[] mitKommentar = new OoxmlBaukasten.Docx().kommentar("x", MARKE, MARKE).bytes();
        byte[] altesFormat = new byte[512];
        System.arraycopy(new byte[] {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A,
            (byte) 0xE1}, 0, altesFormat, 0, 8);
        Object[][] faelle = {{new byte[0], Ablehnung.KEIN_TEXT}, {"kein ZIP".getBytes(StandardCharsets.UTF_8),
            Ablehnung.UNGUELTIG}, {altesFormat, Ablehnung.GESCHUETZT}, {mitKommentar, Ablehnung.NICHT_GEPRUEFT},
            {new byte[] {1}, Ablehnung.UNGUELTIG}};
        int nr = 0;
        for (Object[] fall : faelle) {
            Path datei = schreibe(wurzel, "a" + nr++ + MARKE.substring(0, 4) + ".docx", (byte[]) fall[0]);
            Zustand vorher = TextDateiHilfe.zustand(datei);
            DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> lade(datei));
            assertEquals(fall[1], e.grund(), "Fall " + nr);
            assertFalse(TextDateiHilfe.sichtbar(e).contains(MARKE));
            assertFalse(TextDateiHilfe.sichtbar(e).contains(wurzel.toString()));
            assertTrue(vorher.gleich(TextDateiHilfe.zustand(datei)));
        }
    }

    @Test
    void dieOfficeGrenzeInByteGiltAnDerGrenzeUndEinsDarueber() throws Exception {
        Path anGrenze = wurzel.resolve("grenze.docx");
        Files.write(anGrenze, new byte[Dateien.MAX_OFFICEDATEI]);
        DateiAbgelehnt e1 = assertThrows(DateiAbgelehnt.class, () -> lade(anGrenze));
        assertEquals(Ablehnung.UNGUELTIG, e1.grund(), "an der Grenze: gelesen, aber kein ZIP");

        Path darueber = wurzel.resolve("darueber.docx");
        Files.write(darueber, new byte[Dateien.MAX_OFFICEDATEI + 1]);
        DateiAbgelehnt e2 = assertThrows(DateiAbgelehnt.class, () -> lade(darueber));
        assertEquals(Ablehnung.ZU_GROSS, e2.grund());
    }

    @Test
    void eineNichtVorhandeneDocxIstM2_dieEndungalleinGenuegtNicht() throws Exception {
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class,
                () -> Dateien.laden(Dateiquelle.aus(wurzel.resolve("gibt-es-nicht.docx").toString())));
        assertEquals(Ablehnung.NICHT_LESBAR, e.grund());
    }

    @Test
    void xlsxIstNichtMehrImZwischenstandM1() throws Exception {
        // Erweitert durch datei-import-stufe1 T-6: .xlsx geht jetzt; eine nicht vorhandene Datei ist M-2, nicht M-1
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class,
                () -> Dateien.laden(Dateiquelle.aus(wurzel.resolve("gibt-es-nicht.xlsx").toString())));
        assertEquals(Ablehnung.NICHT_LESBAR, e.grund());
    }

    // ------------------------------------------------------------------ V-6: feste Werte bei Programmfehlern

    @Test
    void einProgrammfehlerBeimLadenWirdZuEinemFestenWertOhneText() {
        byte[] bytes = {1, 2, 3};
        for (Throwable t : List.<Throwable>of(new IllegalStateException(MARKE), new NullPointerException(MARKE),
                new ArrayIndexOutOfBoundsException(MARKE))) {
            DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> Dateien.abgesichert(bytes, b -> {
                throw (RuntimeException) t;
            }));
            assertEquals(Ablehnung.UNGUELTIG, e.grund());
            assertEquals("UNGUELTIG", e.getMessage());
            assertEquals(null, e.getCause());
            assertFalse(TextDateiHilfe.sichtbar(e).contains(MARKE));
        }
    }

    @Test
    void einBesucherFehlerBeimLadenWirdZuM7() {
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> Dateien.abgesichert(new byte[] {1}, b -> {
            XmlLeser.lesen("<a/>".getBytes(StandardCharsets.UTF_8), new XmlLeser.Besucher() {
                @Override
                public void elementStart(String praefix, String uri, String lokal,
                        List<XmlLeser.Namensraum> deklarationen, List<XmlLeser.Attribut> attribute, int tiefe,
                        int elementNr) {
                    throw new IllegalStateException(MARKE);
                }
            });
            return null;
        }));
        assertEquals(Ablehnung.UNGUELTIG, e.grund());
        assertFalse(TextDateiHilfe.sichtbar(e).contains(MARKE));
    }

    @Test
    void einSpeichermangelBeimLadenWirdZuM10() {
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> Dateien.abgesichert(new byte[] {1}, b -> {
            throw new OutOfMemoryError(MARKE);
        }));
        assertEquals(Ablehnung.ARCHIVGRENZEN, e.grund());
        assertFalse(TextDateiHilfe.sichtbar(e).contains(MARKE));
    }

    @Test
    void einProgrammfehlerBeimSpeichernWirdZuM17OhneText() throws Exception {
        GeladeneDatei d = laden(new OoxmlBaukasten.Docx().absatz("Gemeldet von " + MARKE).bytes());
        Lauf l = lauf(d);
        for (Throwable t : List.<Throwable>of(new IllegalStateException(MARKE), new OutOfMemoryError(MARKE))) {
            Function<String, List<Finding>> kaputt = text -> {
                if (t instanceof Error fehler) {
                    throw fehler;
                }
                throw (RuntimeException) t;
            };
            DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> Dateien.pseudonymisiert(d, l.bereich3(),
                    l.funde(), l.zuordnung(), kaputt, Set.of()));
            assertEquals(Ablehnung.NICHT_GESPEICHERT, e.grund());
            assertEquals(null, e.getCause());
            assertFalse(TextDateiHilfe.sichtbar(e).contains(MARKE));
        }
    }

    // ------------------------------------------------------------------ Pseudonymisieren (AK-49, AK-57, AK-33)

    @Test
    void dieAusgabeIstGenauBereich3_vomUnabhaengigenLeserBestaetigt() throws Exception {
        byte[] docx = new OoxmlBaukasten.Docx().kern("creator", MARKE).absatz("Gemeldet von " + MARKE)
                .absatzLaeufe("Server ", "srv-app07", ".kvbsp.local ist down").kopfzeile("default", "Kopf")
                .fusszeile("default", "Fuss " + MARKE).bytes();
        GeladeneDatei d = laden(docx);
        Lauf l = lauf(d);

        Ausgabe a = speichern(d, l);

        assertEquals(l.bereich3(), WordTestHilfe.textOhneFelder(a.bytes()));
        assertEquals(l.bereich3(), WordTestHilfe.text(a.bytes()));
        assertEquals(l.funde().size(), a.ersetzt());
        assertEquals(0, a.stehenGeblieben());
        assertFalse(roh(a.bytes()).contains(MARKE));
        assertFalse(WordTestHilfe.teileMitJdk(a.bytes()).values().stream()
                .anyMatch(t -> new String(t, StandardCharsets.UTF_8).contains(MARKE)));
    }

    private static String roh(byte[] bytes) {
        return new String(bytes, StandardCharsets.ISO_8859_1);
    }

    @Test
    void zweimalMitGleicherAuswahlGespeichertIstByteGleich() throws Exception {
        GeladeneDatei d = laden(new OoxmlBaukasten.Docx().kern("creator", "x").absatz("Mail " + MARKE).bytes());
        Lauf l = lauf(d);

        assertArrayEquals(speichern(d, l).bytes(), speichern(d, l).bytes());
    }

    @Test
    void ohneFundeWirdOhneErsetzungGespeichert_eigenschaftenSindTrotzdemGeleert() throws Exception {
        byte[] docx = new OoxmlBaukasten.Docx().kern("creator", MARKE).absatz("Dienst neu gestartet").bytes();
        GeladeneDatei d = laden(docx);

        Ausgabe a = Dateien.pseudonymisiert(d, d.text(), List.of(), PlaceholderMapping.empty(), scan(), Set.of());

        assertEquals(0, a.ersetzt());
        assertEquals("Dienst neu gestartet", WordTestHilfe.text(a.bytes()));
        assertFalse(roh(a.bytes()).contains(MARKE));
        assertFalse(WordTestHilfe.teileMitJdk(a.bytes()).get("docProps/core.xml").length > 200,
                "die Eigenschaften sind ein leeres Wurzelelement");
    }

    @Test
    void einFundDerEineTrennstelleBeruehrtIstM15MitZahl() throws Exception {
        byte[] docx = new OoxmlBaukasten.Docx().absatzXml(OoxmlBaukasten.Docx.lauf("ab", "") + "<w:r><w:tab/></w:r>"
                + OoxmlBaukasten.Docx.lauf("cd", "")).bytes();
        GeladeneDatei d = laden(docx);
        assertEquals("ab\tcd", d.text());
        assertFalse(d.ersetzbar(0, 5));
        List<Finding> funde = List.of(Finding.manual(FindingType.TEXT, "ab\tcd", 0, 5));
        PseudonymizationResult r = new Pseudonymizer().pseudonymize(d.text(), funde);

        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> Dateien.pseudonymisiert(d, r.text(), funde,
                r.mapping(), scan(), Set.of()));

        assertEquals(Ablehnung.NICHT_ERSETZBAR, e.grund());
        assertEquals(1, e.zahl());
    }

    @Test
    void einFundAnNichtErsetzbarerStelleSperrtDasSpeichernMitZahl_m14() throws Exception {
        byte[] docx = new OoxmlBaukasten.Docx().absatz("Text").lesezeichen(MARKE.replace('@', '_'), "Abschnitt")
                .bytes();
        GeladeneDatei d = laden(docx);
        Lauf l = lauf(d);
        assertEquals(0, l.funde().size(), "im Absatztext steht nichts");

        // die Marke steht im Lesezeichennamen (Attribut), in Wirklichkeit eine Adresse
        byte[] mitAdresse = new OoxmlBaukasten.Docx().absatz("Text").lesezeichen(MARKE, "Abschnitt").bytes();
        GeladeneDatei d2 = laden(mitAdresse);
        Lauf l2 = lauf(d2);
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> speichern(d2, l2));

        assertEquals(Ablehnung.RESTFUND, e.grund());
        assertEquals(1, e.zahl());
        assertFalse(TextDateiHilfe.sichtbar(e).contains(MARKE));
    }

    @Test
    void hatDerAnwenderDenWertAbgewaehlt_wirdGespeichertUndDieZahlGenannt() throws Exception {
        byte[] docx = new OoxmlBaukasten.Docx().absatz("Text").lesezeichen(MARKE, "Abschnitt").bytes();
        GeladeneDatei d = laden(docx);
        Lauf l = lauf(d);

        Ausgabe a = Dateien.pseudonymisiert(d, l.bereich3(), l.funde(), l.zuordnung(), l.scanner(), Set.of(MARKE));

        assertEquals(1, a.stehenGeblieben());
        assertTrue(roh(a.bytes()).length() > 0);
    }

    @Test
    void einVonHandMarkierterWertImRestSperrtDasSpeichern_s3() throws Exception {
        GeladeneDatei d = laden(new OoxmlBaukasten.Docx().lesezeichen("Mustermann", "Kunde Mustermann").bytes());
        List<Finding> funde = List.of(Finding.manual(FindingType.TEXT, "Mustermann", 6, 16));
        PseudonymizationResult r = new Pseudonymizer().pseudonymize(d.text(), funde);

        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> Dateien.pseudonymisiert(d, r.text(), funde,
                r.mapping(), scan(), Set.of()));

        assertEquals(Ablehnung.RESTFUND, e.grund());
        assertEquals(1, e.zahl());
    }

    @Test
    void einWertDerAngewaehltIstWirdNichtDurchAbwahlAnAndererStelleFrei_s5() throws Exception {
        GeladeneDatei d = laden(new OoxmlBaukasten.Docx().lesezeichen("Mustermann", "Kunde Mustermann").bytes());
        List<Finding> funde = List.of(Finding.manual(FindingType.TEXT, "Mustermann", 6, 16));
        PseudonymizationResult r = new Pseudonymizer().pseudonymize(d.text(), funde);

        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> Dateien.pseudonymisiert(d, r.text(), funde,
                r.mapping(), scan(), Set.of("Mustermann")));

        assertEquals(Ablehnung.RESTFUND, e.grund());
    }

    @Test
    void dieRestsucheDurchsuchtJedenRestTextAlsGanzesNichtJeZeile() throws Exception {
        byte[] docx = new OoxmlBaukasten.Docx().absatz("Text").blockXml("<!--erste Zeile\nzweite Zeile-->").bytes();
        GeladeneDatei d = laden(docx);
        assertTrue(d.resttexte().contains("erste Zeile\nzweite Zeile"));
        List<String> gesehen = new ArrayList<>();
        Function<String, List<Finding>> beobachter = text -> {
            gesehen.add(text);
            return List.of();
        };
        Function<String, List<Finding>> umschlag = d.einheitenweise(beobachter);
        Lauf l = lauf(d);

        Dateien.pseudonymisiert(d, l.bereich3(), List.of(), PlaceholderMapping.empty(), umschlag, Set.of());

        assertTrue(gesehen.contains("erste Zeile\nzweite Zeile"), "der Resttext kam als Ganzes beim Scanner an");
        assertFalse(gesehen.contains("erste Zeile"));
    }

    // ------------------------------------------------------------------ Funde ueber Einheiten (AK-36, AK-37, D-19)

    @Test
    void derScanLaeuftJeEinheitMitFundenImGanzenText() throws Exception {
        GeladeneDatei d = laden(new OoxmlBaukasten.Docx().absatz("Mail a@example.org").absatz("und b@example.org")
                .bytes());
        List<Finding> funde = d.einheitenweise(scan()).apply(d.text());

        assertEquals(2, funde.size());
        for (Finding f : funde) {
            assertEquals(f.originalValue(), d.text().substring(f.start(), f.end()));
            assertTrue(d.ersetzbar(f.start(), f.end()));
        }
        assertEquals(List.of("a@example.org", "b@example.org"), funde.stream().map(Finding::originalValue).toList());
    }

    @Test
    void einFundKannNieUeberZweiEinheitenReichen_eineMarkierungSchon() throws Exception {
        // 192.0.2.4 und 7 in zwei Absaetzen: ueber den Zeilenumbruch sieht der Scanner keine Adresse
        GeladeneDatei d = laden(new OoxmlBaukasten.Docx().absatz("Adresse 192.0.2.4").absatz("7 ist offen").bytes());
        for (Finding f : d.einheitenweise(scan()).apply(d.text())) {
            // Erweitert durch datei-import-stufe1 T-7: die Abfrage liegt jetzt in GrenzenHilfe
            assertFalse(de.skillshield.io.office.GrenzenHilfe.ueberEinheitsgrenze(d.text(), f.start(), f.end()));
        }
        int umbruch = d.text().indexOf('\n');
        assertTrue(de.skillshield.io.office.GrenzenHilfe.ueberEinheitsgrenze(d.text(), umbruch - 3, umbruch + 3));
        assertFalse(d.ersetzbar(umbruch - 3, umbruch + 3));
    }

    @Test
    void einUmschlagMitLeererZeileScanntNichtsUndVerschiebtDieFundeKorrekt() throws Exception {
        GeladeneDatei d = laden(new OoxmlBaukasten.Docx().absatz("erste").absatz("Mail a@example.org").bytes());
        List<Finding> funde = d.einheitenweise(scan()).apply("erste\n\nMail a@example.org\n");

        assertEquals(1, funde.size());
        assertEquals(12, funde.get(0).start());
        assertEquals("a@example.org", funde.get(0).originalValue());
    }

    // ------------------------------------------------------------------ Hyperlink-Ziele (AK-30, V-4)

    @Test
    void dasZielEinesExternenHyperlinksStehtInDerFundtabelleUndWirdErsetzt() throws Exception {
        byte[] docx = new OoxmlBaukasten.Docx().hyperlink("Quelle: ", "Hilfeseite", "mailto:" + MARKE).bytes();
        GeladeneDatei d = laden(docx);
        Lauf l = lauf(d);

        assertEquals(1, l.funde().size());
        Ausgabe a = speichern(d, l);

        assertEquals(l.bereich3(), WordTestHilfe.text(a.bytes()));
        assertFalse(WordTestHilfe.teileMitJdk(a.bytes()).values().stream()
                .anyMatch(t -> new String(t, StandardCharsets.UTF_8).contains(MARKE)));
        assertEquals(1, l.zuordnung().size());
        assertTrue(l.bereich3().endsWith(l.zuordnung().placeholders().iterator().next()),
                "das Ziel steht als Platzhalter in der letzten Einheit");
    }

    // ------------------------------------------------------------------ Rueckuebersetzung (AK-61, AK-63)

    @Test
    void zurueckuebersetztMitMehrerenAbschnittenIstDasOriginal() throws Exception {
        byte[] docx = new OoxmlBaukasten.Docx().absatzLaeufe("Mail max.", "muster@exam", "ple.org gesendet")
                .kopfzeile("default", "Server srv-app07.kvbsp.local").bytes();
        GeladeneDatei d = laden(docx);
        Lauf l = lauf(d);
        Ausgabe a = speichern(d, l);
        GeladeneDatei pseudo = laden(schreibe(wurzel, "pseudo.docx", a.bytes()).toString());

        Rueckgabe r = Dateien.zurueckuebersetzt(pseudo, l.zuordnung());

        assertEquals(d.text(), r.text());
        assertEquals(0, r.offen().size());
        assertEquals(l.zuordnung().size(), r.platzhalterGesamt());
        assertEquals(d.text(), WordTestHilfe.textOhneFelder(r.bytes()));
    }

    private static GeladeneDatei laden(String pfad) throws DateiAbgelehnt {
        return Dateien.laden(Dateiquelle.aus(pfad));
    }

    @Test
    void einPlatzhalterUeberMehrereTextabschnitteWirdZurueckuebersetzt() throws Exception {
        PlaceholderMapping z = PlaceholderMapping.of(java.util.Map.of("[[EMAIL_1]]", "max@example.org"));
        byte[] docx = new OoxmlBaukasten.Docx().absatzLaeufe("Mail [[EMA", "IL_", "1]] bitte").bytes();
        GeladeneDatei d = laden(docx);

        Rueckgabe r = Dateien.zurueckuebersetzt(d, z);

        assertEquals("Mail max@example.org bitte", r.text());
        assertEquals("Mail max@example.org bitte", WordTestHilfe.text(r.bytes()));
        assertEquals(1, r.platzhalterGesamt());
    }

    @Test
    void nichtAufloesbarePlatzhalterBleibenStehenUndWerdenGemeldet() throws Exception {
        PlaceholderMapping z = PlaceholderMapping.of(java.util.Map.of("[[EMAIL_1]]", "max@example.org"));
        GeladeneDatei d = laden(new OoxmlBaukasten.Docx().absatz("A [[EMAIL_1]] B [[EMAIL_9]] C [EMAIL_1 D").bytes());

        Rueckgabe r = Dateien.zurueckuebersetzt(d, z);

        assertEquals("A max@example.org B [[EMAIL_9]] C [EMAIL_1 D", r.text());
        assertEquals(2, r.offen().size());
        assertEquals(3, r.platzhalterGesamt());
        assertEquals(r.text(), WordTestHilfe.text(r.bytes()));
    }

    @Test
    void einWertMitZeilenumbruchOderTabulatorIstM18_einUngueltigesXmlZeichenAuch() throws Exception {
        GeladeneDatei d = laden(new OoxmlBaukasten.Docx().absatz("A [[TEXT_1]] B").bytes());
        for (String wert : List.of("a\nb", "a\rb", "a\tb", "a\u000Bb", "a\u0001b")) {
            PlaceholderMapping z = PlaceholderMapping.of(java.util.Map.of("[[TEXT_1]]", wert));
            DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> Dateien.zurueckuebersetzt(d, z));
            assertEquals(Ablehnung.NICHT_DARSTELLBAR, e.grund(), wert.replace("\n", "N"));
        }
    }

    @Test
    void bekannteGrenzeG39_einOriginalwertMitTabulatorOderUmbruchLaesstSichInEinerOfficeDateiNichtZuruecksetzen()
            throws Exception {
        PlaceholderMapping z = PlaceholderMapping.of(java.util.Map.of("[[TEXT_1]]", "Zeile\u000Beins"));
        GeladeneDatei d = laden(new OoxmlBaukasten.Docx().absatz("A [[TEXT_1]] B").bytes());

        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> Dateien.zurueckuebersetzt(d, z));

        assertEquals(Ablehnung.NICHT_DARSTELLBAR, e.grund());
    }

    @Test
    void einWertMitXmlSonderzeichenUndRandLeerzeichenBleibtWohlgeformtUndGleich() throws Exception {
        String wert = " a & <b> \"c\" 'd' ";
        PlaceholderMapping z = PlaceholderMapping.of(java.util.Map.of("[[TEXT_1]]", wert));
        GeladeneDatei d = laden(new OoxmlBaukasten.Docx().absatz("A[[TEXT_1]]B").bytes());

        Rueckgabe r = Dateien.zurueckuebersetzt(d, z);

        assertEquals("A" + wert + "B", WordTestHilfe.text(r.bytes()));
        assertEquals("A" + wert + "B", WordTestHilfe.textOhneFelder(r.bytes()));
    }

    // ------------------------------------------------------------------ Rest

    @Test
    void jedePseudonymisierteDocxLaesstSichNochEinmalLadenUndScannt0Funde() throws Exception {
        GeladeneDatei d = laden(new OoxmlBaukasten.Docx().absatz("Mail " + MARKE).kopfzeile("default", MARKE).bytes());
        Ausgabe a = speichern(d, lauf(d));
        GeladeneDatei neu = laden(schreibe(wurzel, "zweite.docx", a.bytes()).toString());

        assertEquals(0, neu.einheitenweise(scan()).apply(neu.text()).size());
    }

    @Test
    void einAnderesFormatAlsDocxAusDemOfficeZweigIstNichtErreichbar() throws Exception {
        GeladeneDatei text = lade(schreibe(wurzel, "t.txt", "hallo".getBytes(StandardCharsets.UTF_8)));
        assertFalse(text.ersetzbar(0, 0));
        assertTrue(text.ersetzbar(0, 5));
        // Erweitert durch datei-import-stufe1 T-7: ueberEinheitsgrenze entfaellt im Produkt (nur Tests benutzten es)
        assertEquals(List.of(), text.resttexte());
    }
}
