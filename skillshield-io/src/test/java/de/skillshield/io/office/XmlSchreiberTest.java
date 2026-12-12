package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Zufallsdateien;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Tests von {@link XmlSchreiber} (datei-import-stufe1 T-4; AK-33, AK-40): Baumgleichheit ueber alle Teile des
 * Pruefstands, Ersetzung von Textknoten und Attributwerten ueber ihre Nummer, {@code xml:space}, Maskierung,
 * nicht darstellbare Zeichen. Alle Daten sind erfunden.
 */
class XmlSchreiberTest {

    private static byte[] b(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    private static String s(byte[] daten) {
        return new String(daten, StandardCharsets.UTF_8);
    }

    private static List<String> ereignisse(byte[] xml) throws DateiAbgelehnt {
        List<String> liste = new ArrayList<>();
        XmlLeser.lesen(xml, new XmlLeser.Besucher() {
            @Override
            public void dokumentStart(boolean e, boolean a) {
                liste.add("D" + (a ? (e ? "+" : "-") : "0"));
            }

            @Override
            public void elementStart(String p, String u, String l, List<XmlLeser.Namensraum> d,
                    List<XmlLeser.Attribut> a, int tiefe, int nr) {
                StringBuilder sb = new StringBuilder("S" + tiefe + ":" + p + "|" + u + "|" + l);
                d.forEach(n -> sb.append(" ns:" + n.praefix() + "=" + n.uri()));
                a.forEach(x -> sb.append(" @" + x.praefix() + "|" + x.uri() + "|" + x.lokal() + "=" + x.wert()));
                liste.add(sb.toString());
            }

            @Override
            public void elementEnde(String p, String u, String l, int tiefe) {
                liste.add("E" + tiefe);
            }

            @Override
            public void text(String t, int o) {
                liste.add("T" + o + ":" + t);
            }

            @Override
            public void kommentar(String t) {
                liste.add("C:" + t);
            }

            @Override
            public void anweisung(String z, String d) {
                liste.add("P:" + z + "|" + d);
            }
        });
        return liste;
    }

    private static boolean istXml(String name) {
        return name.endsWith(".xml") || name.endsWith(".rels");
    }

    // ------------------------------------------------------------------ Baumgleichheit (AK-33)

    private static int pruefeBaumgleich(byte[] archiv) throws DateiAbgelehnt {
        int teile = 0;
        for (ZipLeser.Teil t : ZipLeser.lesen(archiv)) {
            if (!istXml(t.name())) {
                continue;
            }
            byte[] neu = XmlSchreiber.schreiben(t.daten(), Map.of(), Map.of());
            assertEquals(OfficeTestHilfe.kanon(t.daten()), OfficeTestHilfe.kanon(neu), "Baum von " + t.name());
            assertEquals(ereignisse(t.daten()).subList(1, ereignisse(t.daten()).size()),
                    ereignisse(neu).subList(1, ereignisse(neu).size()));
            teile++;
        }
        return teile;
    }

    @Test
    void ohneErsetzungIstDerBaumAllerTeileDesPruefstandsGleich() throws DateiAbgelehnt {
        int teile = 0;
        for (LeckStellen.Stelle st : LeckStellen.alle()) {
            teile += pruefeBaumgleich(st.bau().apply(LeckStellen.marke(7)));
        }
        for (OfficeFehlalarmKorpus.Datei d : OfficeFehlalarmKorpus.alle()) {
            teile += pruefeBaumgleich(d.bytes());
        }
        for (Zufallsdateien.Datei d : Zufallsdateien.alle()) {
            if (d.format() == Zufallsdateien.PruefFormat.DOCX || d.format() == Zufallsdateien.PruefFormat.XLSX) {
                teile += pruefeBaumgleich(d.bytes());
            }
        }
        teile += pruefeBaumgleich(BoeseArchive.kontrolleBytes());
        assertTrue(teile > 2000, "es wurden Teile geprueft: " + teile);
    }

    @Test
    void kopfzeileKommentarAnweisungStandaloneUndLeereElementeBleiben() throws DateiAbgelehnt {
        byte[] xml = b("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n<?ziel daten?><!--vor-->"
                + "<a xmlns=\"urn:std\" xmlns:p=\"urn:p\" p:k=\"1\" l=\"a&amp;b\"><leer/><b></b>x<![CDATA[<y>]]></a>"
                + "<!--nach-->");
        byte[] neu = XmlSchreiber.schreiben(xml, Map.of(), Map.of());
        assertEquals(ereignisse(xml), ereignisse(neu));
        String text = s(neu);
        assertTrue(text.startsWith("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"), text);
        assertTrue(text.contains("<leer/>"));
        assertEquals(OfficeTestHilfe.kanon(xml), OfficeTestHilfe.kanon(neu));
    }

    // ------------------------------------------------------------------ Ersetzen

    private static final byte[] DOKUMENT = b("<w:p xmlns:w=\"urn:w\" w:id=\"7\" w:name=\"Name\">"
            + "<w:r><w:t>Hallo</w:t></w:r>"
            + "<w:r><w:t>Welt</w:t></w:r></w:p>");

    @Test
    void einTextknotenUndEinAttributwertWerdenUeberIhreNummerErsetztNichtsAnderesAendertSich() throws DateiAbgelehnt {
        byte[] neu = XmlSchreiber.schreiben(DOKUMENT, Map.of(1, "[X_1]"), Map.of(1, "[N_1]"));
        List<String> alt = ereignisse(DOKUMENT);
        List<String> nun = ereignisse(neu);
        assertEquals(alt.size(), nun.size());
        List<String> unterschiede = new ArrayList<>();
        for (int i = 0; i < alt.size(); i++) {
            if (!alt.get(i).equals(nun.get(i))) {
                unterschiede.add(alt.get(i) + " -> " + nun.get(i));
            }
        }
        assertEquals(2, unterschiede.size(), unterschiede.toString());
        assertTrue(s(neu).contains("<w:t>Hallo</w:t>") && s(neu).contains("<w:t>[X_1]</w:t>"));
        assertTrue(s(neu).contains("w:name=\"[N_1]\"") && s(neu).contains("w:id=\"7\""));
        assertFalse(OfficeTestHilfe.enthaelt(neu, "Welt"));
    }

    @Test
    void einLeererNeuerTextLaesstDasElementStehen() throws DateiAbgelehnt {
        byte[] neu = XmlSchreiber.schreiben(DOKUMENT, Map.of(0, ""), Map.of());
        List<String> e = ereignisse(neu);
        assertEquals(ereignisse(DOKUMENT).size() - 1, e.size(), "nur der Textknoten fehlt");
        assertTrue(s(neu).contains("<w:t></w:t>"), s(neu));
        assertEquals(2, s(neu).split("<w:r>", -1).length - 1);
    }

    @Test
    void textMitLeerraumAmRandBekommtXmlSpacePreserve_einVorhandenerWertWirdGesetzt() throws DateiAbgelehnt {
        String neuMitRand = s(XmlSchreiber.schreiben(DOKUMENT, Map.of(0, " [X_1] "), Map.of()));
        assertTrue(neuMitRand.contains("<w:t xml:space=\"preserve\"> [X_1] </w:t>"), neuMitRand);
        assertTrue(neuMitRand.contains("<w:t>Welt</w:t>"), "der andere Textknoten bleibt");
        for (String rand : List.of("a ", " a", "\ta", "a\n", "\r")) {
            String xml = s(XmlSchreiber.schreiben(DOKUMENT, Map.of(1, rand), Map.of()));
            assertTrue(xml.contains("xml:space=\"preserve\""), rand);
        }
        for (String ohne : List.of("a b", "a", "")) {
            assertFalse(s(XmlSchreiber.schreiben(DOKUMENT, Map.of(1, ohne), Map.of())).contains("xml:space"), ohne);
        }
        byte[] mitDefault = b("<a><t xml:space=\"default\">x</t><t xml:space=\"preserve\">y</t></a>");
        String ersetzt = s(XmlSchreiber.schreiben(mitDefault, Map.of(0, " x", 1, " y"), Map.of()));
        assertEquals(2, ersetzt.split("xml:space=\"preserve\"", -1).length - 1, ersetzt);
        assertFalse(ersetzt.contains("default"));
        assertEquals(List.of("D0", "S1:||a", "S2:||t @xml|http://www.w3.org/XML/1998/namespace|space=preserve",
                "T0: x", "E2", "S2:||t @xml|http://www.w3.org/XML/1998/namespace|space=preserve", "T1: y", "E2",
                "E1"), ereignisse(b(ersetzt)));
    }

    @Test
    void xmlSpaceBleibtNachDemZurueckersetzenStehen_G7() throws DateiAbgelehnt {
        byte[] ersetzt = XmlSchreiber.schreiben(DOKUMENT, Map.of(0, " [X_1] "), Map.of());
        byte[] zurueck = XmlSchreiber.schreiben(ersetzt, Map.of(0, "Hallo"), Map.of());
        assertTrue(s(zurueck).contains("<w:t xml:space=\"preserve\">Hallo</w:t>"), s(zurueck));
        // sonst baumgleich zum Original
        assertEquals(OfficeTestHilfe.kanon(DOKUMENT),
                OfficeTestHilfe.kanon(b(s(zurueck).replace(" xml:space=\"preserve\"", ""))));
    }

    @Test
    void sonderzeichenWerdenSoMaskiertDassSieBeimLesenGleichSind() throws DateiAbgelehnt {
        String text = "a&b<c>d\re\n\tf\"g'hä😀]]>";
        byte[] neu = XmlSchreiber.schreiben(b("<a k=\"x\">y</a>"), Map.of(0, text), Map.of(0, text));
        List<String> e = ereignisse(neu);
        assertTrue(e.contains("T0:" + text), e.toString());
        assertTrue(e.get(1).endsWith("k=" + text), e.get(1));
        assertEquals('<', neu[0], "UTF-8 ohne Kennung");
        assertTrue(s(neu).startsWith("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"), s(neu));
    }

    @Test
    void zeichenDieXml10NichtDarstellenKannSindM18_gueltigeSonderfaelleNicht() throws DateiAbgelehnt {
        for (String schlecht : List.of("\u0001", "a\u0000b", "\u000B", "￾", "￿", "\uD800", "\uDC00",
                "\uD83Dx")) {
            assertEquals(Ablehnung.NICHT_DARSTELLBAR, OfficeTestHilfe.abgelehnt(
                    () -> XmlSchreiber.schreiben(DOKUMENT, Map.of(0, schlecht), Map.of())).grund());
            assertEquals(Ablehnung.NICHT_DARSTELLBAR, OfficeTestHilfe.abgelehnt(
                    () -> XmlSchreiber.schreiben(DOKUMENT, Map.of(), Map.of(0, schlecht))).grund());
        }
        for (String gut : List.of("\t\n\r", " ", "퟿", "", "�", "😀")) {
            XmlSchreiber.schreiben(DOKUMENT, Map.of(0, gut), Map.of(0, gut));
        }
    }

    @Test
    void eineNummerDieEsNichtGibtIstM17() {
        assertEquals(Ablehnung.NICHT_GESPEICHERT, OfficeTestHilfe.abgelehnt(
                () -> XmlSchreiber.schreiben(DOKUMENT, Map.of(2, "x"), Map.of())).grund());
        assertEquals(Ablehnung.NICHT_GESPEICHERT, OfficeTestHilfe.abgelehnt(
                () -> XmlSchreiber.schreiben(DOKUMENT, Map.of(), Map.of(2, "x"))).grund());
        assertEquals(Ablehnung.NICHT_GESPEICHERT, OfficeTestHilfe.abgelehnt(
                () -> XmlSchreiber.schreiben(DOKUMENT, Map.of(0, "a", 9, "x"), Map.of())).grund());
    }

    @Test
    void keinWertDerErsetztWurdeBleibtInDerAusgabeUndKeineMarkeEntsteht() throws DateiAbgelehnt {
        String marke = "marke-schreiber-5e1b";
        byte[] xml = b("<a n=\"" + marke + "\">" + marke + "<b>" + marke + "</b></a>");
        byte[] neu = XmlSchreiber.schreiben(xml, Map.of(0, "[X]", 1, "[Y]"), Map.of(0, "[Z]"));
        assertFalse(OfficeTestHilfe.enthaelt(neu, marke));
    }

    @Test
    void einUngueltigerTeilIstM12UndKeinTextDesParsersKommtMit() {
        DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> XmlSchreiber.schreiben(b("<a><marke-1></a>"), Map.of(),
                Map.of()));
        assertEquals(Ablehnung.XML, e.grund());
        OfficeTestHilfe.ohneSpur(e, "marke-1");
    }

    @Test
    void einGrosserTeilMitVielenErsetzungenIstSchnell() throws DateiAbgelehnt {
        StringBuilder xml = new StringBuilder("<a>");
        Map<Integer, String> neu = new java.util.HashMap<>();
        for (int i = 0; i < 100_000; i++) {
            xml.append("<t>zeile ").append(i).append("</t>");
            if (i % 2 == 0) {
                neu.put(i, " [X_" + i + "] ");
            }
        }
        xml.append("</a>");
        byte[] teil = b(xml.toString());
        // Verhaeltnismessung statt fester Grenze: Schreiben (zwei Durchlaeufe und Maskieren) im Vergleich zum Lesen
        long lesen = Long.MAX_VALUE;
        long schreiben = Long.MAX_VALUE;
        byte[] ergebnis = null;
        for (int lauf = 0; lauf < 3; lauf++) {
            long t0 = System.nanoTime();
            XmlLeser.lesen(teil, new XmlLeser.Besucher() { });
            long t1 = System.nanoTime();
            ergebnis = XmlSchreiber.schreiben(teil, neu, Map.of());
            long t2 = System.nanoTime();
            lesen = Math.min(lesen, t1 - t0);
            schreiben = Math.min(schreiben, t2 - t1);
        }
        assertTrue(schreiben < 30 * Math.max(lesen, 20_000_000L), "Lesen " + lesen / 1_000_000 + " ms, Schreiben "
                + schreiben / 1_000_000 + " ms");
        assertTrue(ergebnis.length > teil.length);
    }
}
