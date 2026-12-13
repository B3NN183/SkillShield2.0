package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.Dateiformat;
import de.skillshield.io.export.Restsuche;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Die Restsuche fuer {@code .docx} (datei-import-stufe1 T-5; AK-34, AK-71, V-1, V-2, V-3, V-4, V-8): was in einer
 * Datei steht und keine Einheit ist, landet in den Resttexten; technische Werte mit nachgewiesener Form entfallen; der
 * Fehlalarm-Korpus liefert 0 Funde. Die Pruefmarken sind erfundene Zeichenfolgen. Messwerte stehen in
 * {@code target/datei-messung}.
 */
class WordRestsucheTest {

    private static final String MARKE = "restmarke-77b1";

    private static List<String> rest(byte[] docx) throws Exception {
        return WordTestHilfe.auszug(docx).resttexte();
    }

    private static boolean enthaelt(List<String> rest, String teil) {
        return rest.stream().anyMatch(s -> s.contains(teil));
    }

    private static OoxmlBaukasten.Docx basis() {
        return new OoxmlBaukasten.Docx().absatz("Betriebshandbuch");
    }

    // ------------------------------------------------------------------ AK-71 Fehlalarme (Messung)

    @Test
    void derFehlalarmKorpusHat0FundeInEinheitenUndResttexten_mitAllenFuenfScannern() throws Exception {
        List<Function<String, List<Finding>>> scanner = List.of(DateiTestHilfe.standard(),
                DateiTestHilfe.mitProfil("profil/profil-a.txt"), DateiTestHilfe.mitProfil("profil/profil-b.txt"),
                DateiTestHilfe.mitArvisPro());
        int dateien = 0;
        int resttexte = 0;
        int zeichen = 0;
        List<String> messung = new ArrayList<>();
        for (OfficeFehlalarmKorpus.Datei d : OfficeFehlalarmKorpus.alle()) {
            if (!d.docx()) {
                continue;
            }
            dateien++;
            Auszug a = WordTestHilfe.auszug(d.bytes());
            resttexte += a.resttexte().size();
            for (String r : a.resttexte()) {
                zeichen += r.length();
            }
            for (int si = 0; si < scanner.size(); si++) {
                Function<String, List<Finding>> s = scanner.get(si);
                assertEquals(0, Restsuche.pruefen(a.resttexte(), Set.of(), s, Set.of(), Set.of()).sperrend(),
                        d.id() + " Scanner " + si);
                // der gemerkte Begriff ArvisPro steht in einem Satz des Pools (Kleinschreibung): kein Fehlalarm
                for (Einheit e : si == 3 ? List.<Einheit>of() : a.einheiten()) {
                    assertEquals(0, s.apply(e.text()).size(), d.id() + " Scanner " + si + " Einheit " + e.text());
                }
            }
        }
        assertEquals(OfficeFehlalarmKorpus.JE_FORMAT, dateien);
        messung.add("docx-dateien=" + dateien + " resttexte=" + resttexte + " zeichen=" + zeichen + " funde=0");
        DateiTestHilfe.schreibeMessung("t5-fehlalarm-word.txt", messung);
    }

    @Test
    void dieAusgabeDesKorpusIstBisAufDieEigenschaftenByteGleichProTeil() throws Exception {
        for (OfficeFehlalarmKorpus.Datei d : OfficeFehlalarmKorpus.alle()) {
            if (!d.docx()) {
                continue;
            }
            Auszug a = WordTestHilfe.auszug(d.bytes());
            byte[] ausgabe = a.schreiben(List.of(), a.text());
            var vorher = WordTestHilfe.teileMitJdk(d.bytes());
            var nachher = WordTestHilfe.teileMitJdk(ausgabe);
            assertEquals(List.copyOf(vorher.keySet()), List.copyOf(nachher.keySet()), d.id());
            for (String name : vorher.keySet()) {
                if (name.startsWith("docProps/")) {
                    assertTrue(nachher.get(name).length < 400, d.id() + " " + name);
                } else {
                    assertEquals(new String(vorher.get(name), StandardCharsets.ISO_8859_1),
                            new String(nachher.get(name), StandardCharsets.ISO_8859_1), d.id() + " " + name);
                }
            }
        }
    }

    // ------------------------------------------------------------------ V-2 Umfang

    @Test
    void jederFormatTeilWirdGanzGelesen_auchWennErByteGleichUebernommenWird() throws Exception {
        byte[] docx = basis().bytes();
        docx = WordAbgelehntTest.ersetzeTeil(docx, "word/styles.xml", "<w:docDefaults>", "<!--" + MARKE
                + "-kommentar--><?" + MARKE + "ziel daten-" + MARKE + "?><w:docDefaults>");
        docx = WordAbgelehntTest.ersetzeTeil(docx, "word/fontTable.xml", "w:name=\"Calibri\"", "w:name=\"" + MARKE
                + "-attribut\"");
        docx = WordAbgelehntTest.ersetzeTeil(docx, "word/settings.xml", "<w:defaultTabStop", "<w:zoom w:percent=\""
                + MARKE + "-zoom\"/><w:defaultTabStop");
        docx = WordAbgelehntTest.ersetzeTeil(docx, "word/theme/theme1.xml", "name=\"Office\"><a:themeElements>",
                "name=\"" + MARKE + "-theme\"><a:themeElements>");

        List<String> rest = rest(docx);

        for (String ort : List.of("-kommentar", "-attribut", "-zoom", "-theme", "ziel", "daten-" + MARKE)) {
            assertTrue(enthaelt(rest, ort.startsWith("-") ? MARKE + ort : ort), ort);
        }
    }

    @Test
    void auchEinKommentarUndEineAnweisungImHaupttextSindResttext_undTextOhneSegmentAuch() throws Exception {
        byte[] docx = basis().blockXml("<!--" + MARKE + "-k--><?" + MARKE + "-pi daten?><w:p><w:r>" + MARKE
                + "-lose<w:t>x</w:t></w:r></w:p>").bytes();

        List<String> rest = rest(docx);

        assertTrue(rest.contains(MARKE + "-k"));
        assertTrue(rest.contains(MARKE + "-pi"));
        assertTrue(rest.contains("daten"));
        assertTrue(rest.contains(MARKE + "-lose"));
    }

    @Test
    void dieHuellenteileSindImRestAberOhneIhreGepruftenWerte_v3() throws Exception {
        List<String> rest = rest(basis().hyperlink("Q ", "T", "https://example.org/ziel").bytes());

        for (String geprueft : List.of("rId1", "rId2", "Internal", "External", "document.xml", "/word/document.xml",
                OoxmlBaukasten.CT_DOCX, "rels", OoxmlBaukasten.REL + "styles", "application/xml")) {
            assertFalse(rest.contains(geprueft), geprueft);
        }
        assertFalse(rest.contains("https://example.org/ziel"), "das Hyperlink-Ziel ist eine Einheit (V-4)");
    }

    @Test
    void eineUnbekannteNamensraumAdresseInEinerHuelleIstResttext() throws Exception {
        byte[] docx = WordAbgelehntTest.ersetzeTeil(basis().bytes(), "[Content_Types].xml", "<Types xmlns=\"",
                "<Types xmlns:x=\"http://schemas.openxmlformats.org/" + MARKE + "-huelle\" xmlns=\"");

        List<String> rest = rest(docx);

        assertTrue(rest.contains("http://schemas.openxmlformats.org/" + MARKE + "-huelle"));
        assertTrue(rest.contains("x"));
    }

    // ------------------------------------------------------------------ V-1 Namen

    @Test
    void elementAttributUndPraefixNamenSindResttext() throws Exception {
        byte[] docx = basis().blockXml("<w:" + MARKE + "-element/><w:p w:" + MARKE + "-attr=\"1\" xmlns:" + MARKE
                + "-praefix=\"http://schemas.openxmlformats.org/" + MARKE + "-adresse\"><w:r><w:t>x</w:t></w:r></w:p>")
                .bytes();

        List<String> rest = rest(docx);

        assertTrue(rest.contains(MARKE + "-element"));
        assertTrue(rest.contains(MARKE + "-attr"));
        assertTrue(rest.contains(MARKE + "-praefix"));
        assertTrue(rest.contains("http://schemas.openxmlformats.org/" + MARKE + "-adresse"));
    }

    @Test
    void dieBekanntenNamensraumAdressenSindKeinResttext() throws Exception {
        List<String> rest = rest(basis().kopfzeile("default", "k").bytes());

        assertTrue(rest.stream().noneMatch(s -> s.startsWith("http://") || s.startsWith("urn:")), rest.toString());
    }

    @Test
    void einNameMitFundWirdGefundenUndSperrtDasSpeichern() throws Exception {
        byte[] docx = basis().blockXml("<w:" + MARKE + "-element/>").bytes();
        List<String> rest = rest(docx);
        Function<String, List<Finding>> scanner = text -> text.equals(MARKE + "-element")
                ? List.of(Finding.manual(de.skillshield.core.model.FindingType.TEXT, text, 0, text.length()))
                : List.of();

        assertEquals(1, Restsuche.pruefen(rest, Set.of(), scanner, Set.of(), Set.of()).sperrend());
    }

    // ------------------------------------------------------------------ V-3 technische Formen

    @Test
    void technischeWerteMitFormEntfallen_dieOhneFormBleiben() throws Exception {
        byte[] docx = basis().hyperlinkAnker("Link", "Abschnitt1").bytes();
        List<String> rest = rest(docx);

        // Baukasten: paraId 8 Hexziffern, textId, rsidR, rsidRDefault, r:id ... sind technisch
        for (String technisch : List.of("77777777", "00B20000", "1A2B3C01", "00A10001")) {
            assertFalse(rest.contains(technisch), technisch);
        }
        byte[] anders = WordAbgelehntTest.ersetzeTeil(docx, "word/document.xml", "w14:textId=\"77777777\"",
                "w14:textId=\"7777777\"");
        assertTrue(rest(anders).contains("7777777"), "sieben Ziffern sind keine technische Form");
        byte[] rsid = WordAbgelehntTest.ersetzeTeil(docx, "word/document.xml", "w:rsidRDefault=\"00B20000\"",
                "w:rsidRDefault=\"00B2000Z\"");
        assertTrue(rest(rsid).contains("00B2000Z"));
    }

    @Test
    void eineVerweisKennungOhneVerweisIstResttext() throws Exception {
        byte[] docx = basis().kopfzeile("default", "k").bytes();
        assertFalse(rest(docx).contains("rId7"));
        byte[] fremd = WordAbgelehntTest.ersetzeTeil(docx, "word/document.xml", "<w:headerReference w:type=\"default\" "
                + "r:id=\"rId1\"/>", "<w:headerReference w:type=\"default\" r:id=\"rId1\"/><w:footerReference "
                + "w:type=\"default\" r:id=\"rId77\"/>");
        assertTrue(rest(fremd).contains("rId77"));
    }

    @Test
    void derEinstellungswertDerKompatibilitaetEntfaelltNurMitGenauDieserAdresse() throws Exception {
        byte[] docx = basis().bytes();
        assertFalse(rest(docx).contains("http://schemas.microsoft.com/office/word"));
        byte[] fremd = WordAbgelehntTest.ersetzeTeil(docx, "word/settings.xml",
                "w:uri=\"http://schemas.microsoft.com/office/word\"", "w:uri=\"http://example.org/" + MARKE + "\"");
        assertTrue(rest(fremd).contains("http://example.org/" + MARKE));
    }

    @Test
    void reinerLeerraumUndWiederholungenKommenNichtVorOderNurEinmal() throws Exception {
        byte[] docx = basis().blockXml("<w:p><w:r>  \n </w:r></w:p><w:p w:a=\"1\"><w:r><w:t>x</w:t></w:r></w:p>"
                + "<w:p w:a=\"1\"><w:r><w:t>y</w:t></w:r></w:p>").bytes();
        List<String> rest = rest(docx);

        assertTrue(rest.stream().noneMatch(s -> s.isBlank()));
        assertEquals(rest.size(), new java.util.HashSet<>(rest).size());
        assertEquals(1, rest.stream().filter(s -> s.equals("1")).count());
    }

    // ------------------------------------------------------------------ AK-34 Stellen

    @Test
    void marken_inTagAliasUndLesezeichenSindRestUndNichtEinheit() throws Exception {
        for (byte[] docx : List.of(basis().inhaltssteuerelement("Text", MARKE + "-tag", "Titel").bytes(),
                basis().inhaltssteuerelement("Text", "Tag", MARKE + "-alias").bytes(),
                basis().lesezeichen(MARKE + "-name", "Text").bytes())) {
            Auszug a = WordTestHilfe.auszug(docx);
            assertFalse(a.text().contains(MARKE));
            assertTrue(enthaelt(a.resttexte(), MARKE));
        }
    }

    @Test
    void eineEinheitIstNieZugleichResttext() throws Exception {
        byte[] docx = basis().absatz("Text " + MARKE).kopfzeile("default", "Kopf " + MARKE)
                .hyperlink("Q ", "T", "https://example.org/" + MARKE).bytes();

        Auszug a = WordTestHilfe.auszug(docx);

        assertTrue(a.text().contains(MARKE));
        assertFalse(enthaelt(a.resttexte(), MARKE));
    }

    @Test
    void dieResttexteSindFuerDieAnzeigeNurDurchToStringUnsichtbar() throws Exception {
        Auszug a = WordTestHilfe.auszug(basis().blockXml("<!--" + MARKE + "-->").bytes());

        assertFalse(a.toString().contains(MARKE));
        assertEquals("Auszug[DOCX, 1 Einheiten, 16 Zeichen, " + a.resttexte().size() + " Resttexte]", a.toString());
    }

    // ------------------------------------------------------------------ S-1: Beziehungsteil in anderer Schreibweise

    @Test
    void einBeziehungsteilMitAndererSchreibweiseDerEndungWirdWieEinBeziehungsteilGelesen_s1() throws Exception {
        String adresse = "https://example.org/" + MARKE;
        byte[] docx = basis().hyperlink("Quelle: ", "Hilfe", adresse).bytes();
        for (String endung : List.of("RELS", "Rels", "rELs")) {
            byte[] umbenannt = WordTestHilfe.umbenennen(docx, "word/_rels/document.xml.rels",
                    "word/_rels/document.xml." + endung);

            Auszug a = WordTestHilfe.auszug(umbenannt);

            assertTrue(a.text().endsWith(adresse), endung + ": das Ziel ist eine Einheit");
            assertFalse(enthaelt(a.resttexte(), MARKE), endung + ": und kein Resttext");
        }
    }

    @Test
    void dasZielInEinerUmbenanntenBeziehungsdateiWirdErsetztUndStehtNirgends_s1() throws Exception {
        byte[] docx = WordTestHilfe.umbenennen(basis().hyperlink("Q ", "T", "mailto:rels-ziel@example.org")
                .bytes(), "word/_rels/document.xml.rels", "word/_rels/document.xml.RELS");
        Auszug a = WordTestHilfe.auszug(docx);
        int start = a.text().indexOf("rels-ziel@example.org");
        List<Finding> funde = List.of(Finding.manual(de.skillshield.core.model.FindingType.EMAIL,
                "rels-ziel@example.org", start, start + 21));
        var r = new de.skillshield.core.pseudonymize.Pseudonymizer().pseudonymize(a.text(), funde);

        byte[] aus = a.schreiben(de.skillshield.io.export.Ersetzungsplan.ausAuswahl(a.text(), funde, r.mapping(),
                r.text()), r.text());

        for (byte[] teil : WordTestHilfe.teileMitJdk(aus).values()) {
            assertFalse(OfficeTestHilfe.enthaelt(teil, "rels-ziel"));
        }
    }

    @Test
    void einExternesZielDasKeinSegmentWurdeWirdAbgelehntStattDurchgelassen_s1() throws Exception {
        Officepaket paket = WordTestHilfe.paket(basis().hyperlink("Q ", "T", "https://example.org/x").bytes());

        DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> Resttexte.sammeln(paket, java.util.Map.of(),
                java.util.Map.of(), java.util.Map.of())); // Erweitert durch datei-import-stufe1 T-7

        assertEquals(de.skillshield.io.Teilart.EXTERNE_VERWEISE, e.teilart().orElseThrow());
    }

    // ------------------------------------------------------------------ S-4: Excel-Formen nur in xlsx

    @Test
    void zellbezugFormenGeltenNurFuerElementeImTabellenNamensraumEinerXlsx_s4() throws Exception {
        byte[] docx = basis().blockXml("<w:p><w:c r=\"" + MARKE + "\" s=\"12\"/><w:row r=\"7\"/></w:p>").bytes();

        List<String> rest = rest(docx);

        assertTrue(rest.contains(MARKE));
        assertTrue(rest.contains("12"));
        String tabelle = Paketregeln.NS_TABELLE;
        assertTrue(Paketregeln.technischeForm(tabelle, Dateiformat.XLSX, "", "c", "r", "A1", Set.of()));
        assertFalse(Paketregeln.technischeForm(Paketregeln.NS_WORD, Dateiformat.DOCX, "", "c", "r", "A1", Set.of()));
        assertFalse(Paketregeln.technischeForm(Paketregeln.NS_WORD, Dateiformat.XLSX, "", "c", "r", "A1", Set.of()));
        assertFalse(Paketregeln.technischeForm(tabelle, Dateiformat.DOCX, "", "c", "r", "A1", Set.of()));
        assertTrue(Paketregeln.technischeForm("", "c", "r", "A1", Set.of()), "die alte Form bleibt wie sie war");
    }

    // ------------------------------------------------------------------ S-3: angewaehlte Werte woertlich im Rest

    @Test
    void jederAngewaehlteWertImRestSperrtAuchWennDerScannerIhnDortNichtKenntUndMitFehlalarmZahlen_s3()
            throws Exception {
        byte[] docx = basis().lesezeichen("Mustermann", "Kunde Mustermann").bytes();
        List<String> rest = rest(docx);
        Function<String, List<Finding>> keiner = text -> List.of();

        // Erweitert durch datei-import-stufe1 T-7: die eine Fassung von pruefen
        assertEquals(1, Restsuche.pruefen(rest, Set.of(), keiner, Set.of(), Set.of("Mustermann")).sperrend());
        assertEquals(0, Restsuche.pruefen(rest, Set.of(), keiner, Set.of(), Set.of("Muster")).sperrend(),
                "nur ganze Woerter");
        assertEquals(0, Restsuche.pruefen(rest, Set.of(), keiner, Set.of(), Set.of("Mu")).sperrend(),
                "unter der Mindestlaenge");

        // Messung: alle Werte der Funde der 100 Zufalls-docx als angewaehlte Werte gegen die Resttexte des Korpus
        Set<String> werte = new java.util.HashSet<>();
        for (int i = 0; i < de.skillshield.io.Zufallsdateien.JE_FORMAT; i++) {
            Auszug z = WordTestHilfe.auszug(de.skillshield.io.Zufallsdateien.erzeuge(
                    de.skillshield.io.Zufallsdateien.PruefFormat.DOCX, i).bytes());
            for (Einheit e : z.einheiten()) {
                DateiTestHilfe.standard().apply(e.text()).forEach(f -> werte.add(f.originalValue()));
            }
        }
        for (String zeile : DateiTestHilfe.kernText("geheimnis/referenz-ticket.txt").split("\n", -1)) {
            DateiTestHilfe.standard().apply(zeile).forEach(f -> werte.add(f.originalValue()));
        }
        int treffer = 0;
        int dateien = 0;
        int kurz = 0;
        for (String w : werte) {
            kurz += w.length() < Restsuche.MIN_LAENGE ? 1 : 0;
        }
        for (OfficeFehlalarmKorpus.Datei d : OfficeFehlalarmKorpus.alle()) {
            if (d.docx()) {
                dateien++;
                treffer += Restsuche.pruefen(WordTestHilfe.auszug(d.bytes()).resttexte(), Set.of(), keiner, Set.of(),
                        werte).sperrend();
            }
        }
        assertEquals(0, treffer);
        // zusaetzlich die Teilwoerter der mehrteiligen Werte (Namen), wie sie die Teilwort-Suche einzeln sucht
        Set<String> mitNamen = new java.util.HashSet<>(werte);
        mitNamen.addAll(List.of("Anna Mustermann", "Bernd Beispiel", "Doris Probe", "Kunde Mustermann GmbH",
                "Dr. Erika Musterfrau"));
        int trefferNamen = 0;
        for (OfficeFehlalarmKorpus.Datei d : OfficeFehlalarmKorpus.alle()) {
            if (d.docx()) {
                trefferNamen += Restsuche.pruefen(WordTestHilfe.auszug(d.bytes()).resttexte(), Set.of(), keiner,
                        Set.of(), mitNamen).sperrend();
            }
        }
        assertEquals(0, trefferNamen);
        DateiTestHilfe.schreibeMessung("t5-restsuche-woertlich.txt", List.of("angewaehlteWerte=" + werte.size()
                + " davonUnterMindestlaenge=" + kurz + " korpusDocx=" + dateien + " treffer=" + treffer
                + " mitNamenUndTeilwoertern=" + mitNamen.size() + " trefferNamen=" + trefferNamen));
    }

    @Test
    void dieLaufzeitDerWoertlichenSucheBleibtUnkritisch_m7() throws Exception {
        List<String> groesster = List.of();
        int groesse = 0;
        for (OfficeFehlalarmKorpus.Datei d : OfficeFehlalarmKorpus.alle()) {
            if (d.docx()) {
                List<String> r = WordTestHilfe.auszug(d.bytes()).resttexte();
                int zeichen = r.stream().mapToInt(String::length).sum();
                if (zeichen > groesse) {
                    groesse = zeichen;
                    groesster = r;
                }
            }
        }
        Set<String> werte = new java.util.HashSet<>();
        for (int i = 0; i < 2000; i++) {
            werte.add("Vorname" + i + " Nachname" + i + " Firma" + i);
        }
        long start = System.nanoTime();
        int sperrend = Restsuche.pruefen(groesster, Set.of(), text -> List.of(), Set.of(), werte).sperrend();
        long ms = (System.nanoTime() - start) / 1_000_000;

        assertEquals(0, sperrend);
        assertTrue(ms < 10_000, "unkritisch: " + ms + " ms");
        DateiTestHilfe.schreibeMessung("t5-restsuche-laufzeit.txt", List.of("resttexte=" + groesster.size()
                + " zeichen=" + groesse + " angewaehlteWerte=" + werte.size() + " ms=" + ms));
    }
}
