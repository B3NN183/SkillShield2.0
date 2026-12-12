package de.skillshield.io;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.io.Zufallsdateien.PruefFormat;
import de.skillshield.io.office.BoeseArchive;
import de.skillshield.io.office.Grenzfaelle;
import de.skillshield.io.office.LeckStellen;
import de.skillshield.io.office.OfficeFehlalarmKorpus;
import de.skillshield.io.office.ZipRohleser;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.SAXParserFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.helpers.DefaultHandler;

/**
 * Selbstpruefung der Bausteine des Pruefstands (datei-import-stufe1 T-1, Plan Kap. 8 "Selbstpruefung der Bausteine"):
 * Jede erzeugte Datei wird mit JDK {@code ZipFile} (und {@code ZipInputStream}) und DOM gelesen, nie mit Produktcode.
 * Jede Marke steht nachweislich an ihrer Stelle, bevor ein Lecktest sie sucht; jede Zufallsdatei hat die Einheiten, die
 * der Erzeuger nennt; jedes boese Archiv traegt genau ein Merkmal gegenueber der gueltigen Kontrolle; jeder Grenzfall
 * hat die Masse, die sein Name sagt. Meldungen nennen nur Kennungen und Zahlen, nie Inhalt. Alle Daten sind erfunden.
 */
class BausteinSelbstpruefungTest {

    // ------------------------------------------------------------------ Lesehilfen (nur Test-Code)

    static Document dom(byte[] xml) throws Exception {
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(true);
        f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        f.setXIncludeAware(false);
        f.setExpandEntityReferences(false);
        return f.newDocumentBuilder().parse(new ByteArrayInputStream(xml));
    }

    /** Alle Teile eines Archivs in Reihenfolge, gelesen mit {@code ZipFile} aus einer Datei in {@code @TempDir}. */
    static Map<String, byte[]> teile(byte[] archiv, Path ordner) throws IOException {
        Path datei = Files.createTempFile(ordner, "baustein", ".zip");
        Files.write(datei, archiv);
        Map<String, byte[]> teile = new LinkedHashMap<>();
        try (ZipFile z = new ZipFile(datei.toFile())) {
            for (Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements();) {
                ZipEntry eintrag = e.nextElement();
                try (var in = z.getInputStream(eintrag)) {
                    teile.put(eintrag.getName(), in.readAllBytes());
                }
            }
        }
        Files.delete(datei);
        return teile;
    }

    private static int vorkommen(byte[] daten, byte[] muster) {
        int n = 0;
        outer:
        for (int i = 0; i <= daten.length - muster.length; i++) {
            for (int j = 0; j < muster.length; j++) {
                if (daten[i + j] != muster[j]) {
                    continue outer;
                }
            }
            n++;
        }
        return n;
    }

    private static int vorkommen(String text, String muster) {
        int n = 0;
        for (int i = text.indexOf(muster); i >= 0; i = text.indexOf(muster, i + 1)) {
            n++;
        }
        return n;
    }

    private static void durchlaufe(Node n, java.util.function.Consumer<Node> f) {
        f.accept(n);
        NamedNodeMap attribute = n.getAttributes();
        if (attribute != null) {
            for (int i = 0; i < attribute.getLength(); i++) {
                f.accept(attribute.item(i));
            }
        }
        for (Node k = n.getFirstChild(); k != null; k = k.getNextSibling()) {
            durchlaufe(k, f);
        }
    }

    private static String lokal(Node n) {
        return n.getLocalName() != null ? n.getLocalName() : n.getNodeName();
    }

    /** Zaehlt die Vorkommen der Marke am Ort ({@code TEXT}, {@code ATTR:name}, {@code GETEILT:element}). */
    static int zaehleAmOrt(Document d, String ort, String marke) {
        int[] n = {0};
        int[] einzelneTextknoten = {0};
        durchlaufe(d.getDocumentElement(), k -> {
            if (ort.equals("TEXT")
                    && (k.getNodeType() == Node.TEXT_NODE || k.getNodeType() == Node.CDATA_SECTION_NODE)) {
                n[0] += vorkommen(k.getNodeValue(), marke);
            } else if (ort.startsWith("ATTR:") && k.getNodeType() == Node.ATTRIBUTE_NODE
                    && lokal(k).equals(ort.substring(5))) {
                n[0] += vorkommen(k.getNodeValue(), marke);
            } else if (ort.startsWith("GETEILT:") && k.getNodeType() == Node.ELEMENT_NODE
                    && lokal(k).equals(ort.substring(8)) && vorkommen(k.getTextContent(), marke) > 0) {
                n[0]++;
            }
            if ((k.getNodeType() == Node.TEXT_NODE) && ort.startsWith("GETEILT:")) {
                einzelneTextknoten[0] += vorkommen(k.getNodeValue(), marke);
            }
        });
        return ort.startsWith("GETEILT:") && einzelneTextknoten[0] > 0 ? -1 : n[0];
    }

    // ------------------------------------------------------------------ Lecktest-Stellen

    @Test
    void lecktestStellen_mindestens40_jedeMarkeStehtAnIhrerStelle(@TempDir Path ordner) throws Exception {
        List<LeckStellen.Stelle> stellen = LeckStellen.alle();
        assertTrue(stellen.size() >= 40, "mindestens 40 Stellen: " + stellen.size());
        Set<String> ids = new HashSet<>();
        Set<String> marken = new HashSet<>();
        List<String> fehler = new ArrayList<>();
        int nr = 0;
        for (LeckStellen.Stelle s : stellen) {
            nr++;
            String marke = LeckStellen.marke(nr);
            assertTrue(ids.add(s.id()), "Kennung doppelt: " + s.id());
            assertTrue(marken.add(marke), "Marke doppelt");
            byte[] archiv = s.bau().apply(marke);
            Map<String, byte[]> teile = teile(archiv, ordner);
            byte[] teil = teile.get(s.teil());
            if (teil == null) {
                fehler.add(s.id() + ": Teil fehlt");
                continue;
            }
            int imTeil = zaehleAmOrt(dom(teil), s.ort(), marke);
            if (imTeil != s.vorkommen()) {
                fehler.add(s.id() + ": Vorkommen am Ort " + imTeil + " statt " + s.vorkommen());
            }
            byte[] utf8 = marke.getBytes(StandardCharsets.UTF_8);
            byte[] utf16le = marke.getBytes(StandardCharsets.UTF_16LE);
            byte[] utf16be = marke.getBytes(StandardCharsets.UTF_16BE);
            int roh = vorkommen(teil, utf8);
            int erwartetRoh = s.ort().startsWith("GETEILT:") ? 0 : s.vorkommen();
            if (roh != erwartetRoh) {
                fehler.add(s.id() + ": rohe Vorkommen im Teil " + roh + " statt " + erwartetRoh);
            }
            for (Map.Entry<String, byte[]> e : teile.entrySet()) {
                if (!e.getKey().equals(s.teil())
                        && (vorkommen(e.getValue(), utf8) + vorkommen(e.getValue(), utf16le)
                        + vorkommen(e.getValue(), utf16be)) > 0) {
                    fehler.add(s.id() + ": Marke auch in einem anderen Teil");
                }
            }
            List<Finding> funde = de.skillshield.core.recognizer.TextScanner.standard().scan(marke);
            boolean email = funde.size() == 1 && funde.get(0).type() == FindingType.EMAIL
                    && funde.get(0).start() == 0 && funde.get(0).end() == marke.length();
            if (!email) {
                fehler.add(s.id() + ": Marke ist kein EMAIL-Fund des Standard-Scanners");
            }
            switch (s.erwartung()) {
                case ABGELEHNT -> assertTrue(s.ablehnung().startsWith("M-"), s.id());
                case RESTFUND -> assertEquals("M-14", s.ablehnung(), s.id());
                case ERSETZT, ENTFERNT -> assertEquals("", s.ablehnung(), s.id());
                default -> throw new IllegalStateException();
            }
            assertEquals(s.format() == LeckStellen.Format.DOCX, s.teil().startsWith("word/")
                    || (s.teil().startsWith("docProps/") && teile.containsKey("word/document.xml")), s.id());
        }
        assertEquals(List.of(), fehler);
        long docx = stellen.stream().filter(s -> s.format() == LeckStellen.Format.DOCX).count();
        assertTrue(docx >= 20 && stellen.size() - docx >= 20, "beide Formate: " + docx);
    }

    @Test
    void lecktestStellen_dieStellenAusAk35SindAlleDa() {
        Set<String> bereiche = new HashSet<>();
        LeckStellen.alle().forEach(s -> bereiche.add(s.format() + ":" + s.bereich()));
        for (String pflicht : List.of("DOCX:Absatz", "DOCX:Tabellenzelle", "DOCX:Fusszeile", "DOCX:Fussnote",
                "DOCX:Endnote", "DOCX:Text eines Hyperlinks", "DOCX:Ziel eines Hyperlinks", "DOCX:Feldanweisung",
                "DOCX:Lesezeichenname", "DOCX:Verweis auf eine Vorlage", "DOCX:Eigenschaft Autor",
                "DOCX:Eigenschaft Firma", "DOCX:Eigene Eigenschaft", "XLSX:verwaiste gemeinsame Zeichenfolge",
                "XLSX:Inline-Text", "XLSX:Text-Ergebnis einer Zelle", "XLSX:Blattname", "XLSX:ausgeblendetes Blatt",
                "XLSX:ausgeblendete Zeile", "XLSX:ausgeblendete Spalte", "XLSX:definierter Name",
                "XLSX:Ziel eines Hyperlinks", "XLSX:Datenpruefliste", "XLSX:Kopfzeile der Druckansicht",
                "XLSX:Fusszeile der Druckansicht", "XLSX:Eigenschaft Liste der Blattnamen")) {
            assertTrue(bereiche.contains(pflicht), "Stelle fehlt: " + pflicht);
        }
    }

    @Test
    void baukasten_gleicheEingabeGleicheBytes() {
        for (LeckStellen.Stelle s : LeckStellen.alle()) {
            String m = LeckStellen.marke(1);
            assertEquals(DateiTestHilfe.sha256(s.bau().apply(m)), DateiTestHilfe.sha256(s.bau().apply(m)), s.id());
        }
    }

    // ------------------------------------------------------------------ Fehlalarm-Korpus

    private static final Set<String> TEXTELEMENTE = Set.of("t", "instrText", "delText");

    private static List<String> einheitenDocx(Map<String, byte[]> teile) throws Exception {
        List<String> einheiten = new ArrayList<>();
        for (Map.Entry<String, byte[]> e : teile.entrySet()) {
            String n = e.getKey();
            if (n.matches("word/(document|header\\d+|footer\\d+|footnotes|endnotes)\\.xml")) {
                Document dok = dom(e.getValue());
                NodeList ps = dok.getElementsByTagNameNS(
                        "http://schemas.openxmlformats.org/wordprocessingml/2006/main", "p");
                for (int i = 0; i < ps.getLength(); i++) {
                    String text = absatzText((Element) ps.item(i));
                    if (!text.isEmpty()) {
                        einheiten.add(text);
                    }
                }
                // die Anweisung eines Feldes ist eine eigene Einheit (D-21)
                NodeList felder = dok.getElementsByTagNameNS(
                        "http://schemas.openxmlformats.org/wordprocessingml/2006/main", "instrText");
                for (int i = 0; i < felder.getLength(); i++) {
                    String anweisung = felder.item(i).getTextContent().trim();
                    if (!anweisung.isEmpty()) {
                        einheiten.add(anweisung);
                    }
                }
            }
        }
        return einheiten;
    }

    /** Text eines Absatzes: Laeufe in Reihenfolge, Tabulator und weicher Umbruch als je ein Zeichen. */
    static String absatzText(Element p) {
        StringBuilder b = new StringBuilder();
        durchlaufe(p, k -> {
            if (k.getNodeType() == Node.ELEMENT_NODE) {
                String name = lokal(k);
                if (name.equals("t")) {
                    b.append(k.getTextContent());
                } else if (name.equals("tab")) {
                    b.append('\t');
                } else if (name.equals("br")) {
                    b.append('\u000B');
                }
            }
        });
        return b.toString();
    }

    private static List<String> einheitenXlsx(Map<String, byte[]> teile) throws Exception {
        List<String> einheiten = new ArrayList<>();
        String s = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";
        byte[] sst = teile.get("xl/sharedStrings.xml");
        if (sst != null) {
            NodeList sis = dom(sst).getElementsByTagNameNS(s, "si");
            for (int i = 0; i < sis.getLength(); i++) {
                einheiten.add(sis.item(i).getTextContent());
            }
        }
        for (Map.Entry<String, byte[]> e : teile.entrySet()) {
            if (e.getKey().matches("xl/worksheets/sheet\\d+\\.xml")) {
                NodeList zellen = dom(e.getValue()).getElementsByTagNameNS(s, "c");
                for (int i = 0; i < zellen.getLength(); i++) {
                    Element c = (Element) zellen.item(i);
                    if ("inlineStr".equals(c.getAttribute("t"))) {
                        einheiten.add(c.getTextContent());
                    }
                }
            }
        }
        return einheiten;
    }

    @Test
    void fehlalarmKorpus_20docx_20xlsx_lesbar_jedeEinheitOhneFund(@TempDir Path ordner) throws Exception {
        List<OfficeFehlalarmKorpus.Datei> korpus = OfficeFehlalarmKorpus.alle();
        assertEquals(40, korpus.size());
        assertEquals(20, korpus.stream().filter(OfficeFehlalarmKorpus.Datei::docx).count());
        List<Function<String, List<Finding>>> scanner = List.of(DateiTestHilfe.standard(),
                DateiTestHilfe.mitProfil("profil/profil-a.txt"), DateiTestHilfe.mitProfil("profil/profil-b.txt"));
        Function<String, List<Finding>> standard = DateiTestHilfe.standard();
        List<String> funde = new ArrayList<>();
        Map<String, Integer> rest = new TreeMap<>();
        int einheitenGesamt = 0;
        for (OfficeFehlalarmKorpus.Datei d : korpus) {
            Map<String, byte[]> teile = teile(d.bytes(), ordner);
            List<String> einheiten = d.docx() ? einheitenDocx(teile) : einheitenXlsx(teile);
            assertFalse(einheiten.isEmpty(), d.id());
            einheitenGesamt += einheiten.size();
            for (String e : einheiten) {
                for (int i = 0; i < scanner.size(); i++) {
                    if (!scanner.get(i).apply(e).isEmpty()) {
                        funde.add(d.id() + " Scanner " + i + " Einheit " + einheiten.indexOf(e) + " Laenge "
                                + e.length() + " " + DateiTestHilfe.beschreibe(scanner.get(i).apply(e)));
                    }
                }
            }
            // Information fuer D-24 c: technische Werte (Attribute, Textknoten ausserhalb der Einheiten) mit Fund
            for (Map.Entry<String, byte[]> t : teile.entrySet()) {
                if (!t.getKey().endsWith(".xml") && !t.getKey().endsWith(".rels")) {
                    continue;
                }
                Document dom = dom(t.getValue());
                String artKennung = (d.docx() ? "docx " : "xlsx ") + t.getKey().replaceAll("\\d+", "N");
                durchlaufe(dom.getDocumentElement(), k -> {
                    String wert = null;
                    String name = null;
                    if (k.getNodeType() == Node.ATTRIBUTE_NODE && !((Attr) k).getName().startsWith("xmlns")) {
                        wert = k.getNodeValue();
                        name = "@" + k.getNodeName();
                    } else if (k.getNodeType() == Node.TEXT_NODE && !TEXTELEMENTE.contains(lokal(k.getParentNode()))
                            && !k.getNodeValue().isBlank()) {
                        wert = k.getNodeValue();
                        name = lokal(k.getParentNode());
                    }
                    if (wert != null && !standard.apply(wert).isEmpty()) {
                        rest.merge(artKennung + " " + name, 1, Integer::sum);
                    }
                });
            }
        }
        assertEquals(List.of(), funde, "Einheiten mit Fund (Fehlalarm im Korpus)");
        // Der Filter der Quellsaetze ist Teil des Prüfstands: genau ein Satz wird wegen eines Fundes ausgelassen.
        assertEquals(1, OfficeFehlalarmKorpus.ausgeschlossen(), "wegen eines Fundes ausgelassene Saetze");
        List<String> ausgabe = new ArrayList<>();
        ausgabe.add("Fehlalarm-Korpus: 40 Dateien, Einheiten gesamt " + einheitenGesamt + ", 0 Funde je Einheit"
                + " (ohne Profil, Profil A, Profil B); Saetze der Quellkorpora wegen eines Fundes nicht aufgenommen: "
                + OfficeFehlalarmKorpus.ausgeschlossen());
        ausgabe.add("Werte ausserhalb der Einheiten mit Fund des Standard-Scanners (Teil Name, Menge):"
                + (rest.isEmpty() ? " keine" : ""));
        rest.forEach((k, v) -> ausgabe.add("  " + k + ": " + v));
        DateiTestHilfe.schreibeMessung("fehlalarm-korpus-rest.txt", ausgabe);
    }

    // ------------------------------------------------------------------ Zufallsdateien

    private static String dekodiere(byte[] bytes, String zeichensatz) throws CharacterCodingException {
        Charset cs = zeichensatz.equals("WINDOWS_1252") ? Charset.forName("windows-1252") : StandardCharsets.UTF_8;
        int von = zeichensatz.equals("UTF8_MIT_KENNUNG") ? 3 : 0;
        return cs.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes, von, bytes.length - von)).toString();
    }

    /** Vergleicht zwei Texte; bei Abweichung nennt die Meldung nur Kennung, Laengen und den Index. */
    private static void gleichText(String kennung, String erwartet, String ist) {
        if (erwartet.equals(ist) && DateiTestHilfe.sha256(erwartet).equals(DateiTestHilfe.sha256(ist))) {
            return;
        }
        int i = 0;
        while (i < erwartet.length() && i < ist.length() && erwartet.charAt(i) == ist.charAt(i)) {
            i++;
        }
        throw new AssertionError(kennung + ": Texte verschieden (Laenge " + erwartet.length() + " gegen "
                + ist.length() + ", erste Abweichung bei Index " + i + ")");
    }

    /** Vergleicht zwei Listen von Einheiten; bei Abweichung nennt die Meldung nur Kennung, Zahlen und Indizes. */
    private static void gleichListe(String kennung, List<String> erwartet, List<String> ist) {
        if (erwartet.size() != ist.size()) {
            throw new AssertionError(kennung + ": Zahl der Einheiten " + erwartet.size() + " gegen " + ist.size());
        }
        for (int i = 0; i < erwartet.size(); i++) {
            if (!erwartet.get(i).equals(ist.get(i))) {
                throw new AssertionError(kennung + ": Einheit " + i + " verschieden (Laenge "
                        + erwartet.get(i).length() + " gegen " + ist.get(i).length() + ")");
            }
        }
    }

    @Test
    void zufallsdateien_600_lesbar_einheitenStimmen_undEsGibtFunde(@TempDir Path ordner) throws Exception {
        List<Zufallsdateien.Datei> alle = Zufallsdateien.alle();
        assertEquals(600, alle.size());
        Set<String> hashes = new HashSet<>();
        int mitFund = 0;
        Function<String, List<Finding>> scanner = DateiTestHilfe.standard();
        for (Zufallsdateien.Datei d : alle) {
            assertTrue(hashes.add(DateiTestHilfe.sha256(d.bytes())), "gleiche Bytes: " + d);
            assertFalse(d.einheiten().isEmpty(), d.toString());
            if (d.format() == PruefFormat.DOCX) {
                gleichListe(d.toString(), d.einheiten(), einheitenDocx(teile(d.bytes(), ordner)));
            } else if (d.format() == PruefFormat.XLSX) {
                gleichListe(d.toString(), d.einheiten(), einheitenXlsx(teile(d.bytes(), ordner)));
            } else {
                gleichText(d.toString(), d.einheiten().get(0), dekodiere(d.bytes(), d.zeichensatz()));
            }
            if (d.einheiten().stream().anyMatch(e -> !scanner.apply(e).isEmpty())) {
                mitFund++;
            }
        }
        assertTrue(mitFund > 300, "Dateien mit mindestens einem Fund: " + mitFund);
        for (PruefFormat f : PruefFormat.values()) {
            assertEquals(100, alle.stream().filter(d -> d.format() == f).count(), f.name());
        }
        assertEquals(20261211L, Zufallsdateien.SAAT);
    }

    // ------------------------------------------------------------------ Textdateien

    @Test
    void textdateienMatrix_24Faelle_dekodierenZumErwartetenText() throws Exception {
        List<Textdateien.Fall> matrix = Textdateien.matrix();
        assertEquals(24, matrix.size());
        Set<String> ids = new HashSet<>();
        for (Textdateien.Fall f : matrix) {
            assertTrue(ids.add(f.id()), "Kennung doppelt");
            assertEquals("OK", f.erwartet());
            gleichText(f.id(), f.text(), dekodiere(f.bytes(), f.zs().name()));
        }
        assertTrue(matrix.stream().anyMatch(f -> f.text().contains("\r") && !f.text().contains("\n")), "CR-Fall");
        assertTrue(matrix.stream().anyMatch(f -> f.text().contains("\r\n")), "CRLF-Fall");
        assertTrue(matrix.stream().anyMatch(f -> f.text().endsWith("\n") || f.text().endsWith("\r")),
                "letzter Umbruch");
        assertTrue(matrix.stream().anyMatch(f -> !f.text().endsWith("\n") && !f.text().endsWith("\r")), "ohne Umbruch");
        Textdateien.Fall w = Textdateien.nurWindows1252();
        try {
            dekodiere(w.bytes(), "UTF8");
            throw new AssertionError("nur-windows-1252 ist gueltiges UTF-8");
        } catch (CharacterCodingException erwartet) {
            gleichText(w.id(), w.text(), dekodiere(w.bytes(), "WINDOWS_1252"));
        }
    }

    @Test
    void textdateienAblehnungen_tragenGenauIhrenFehler() {
        List<Textdateien.Fall> f = Textdateien.ablehnungen();
        Set<String> ids = new HashSet<>();
        for (Textdateien.Fall fall : f) {
            assertTrue(ids.add(fall.id()), "Kennung doppelt");
            assertTrue(fall.erwartet().equals("M-3") || fall.erwartet().equals("M-6"), fall.id());
        }
        for (String id : List.of("unbelegtes-byte-81", "unbelegtes-byte-8d", "unbelegtes-byte-8f",
                "unbelegtes-byte-90", "unbelegtes-byte-9d")) {
            Textdateien.Fall fall = f.stream().filter(x -> x.id().equals(id)).findFirst().orElseThrow();
            assertThrowsKeinUtf8(fall.bytes(), id);
        }
        assertEquals(0, f.stream().filter(x -> x.id().equals("leer-0-byte")).findFirst().orElseThrow().bytes().length);
        Textdateien.Fall nul = f.stream().filter(x -> x.id().equals("nul-byte")).findFirst().orElseThrow();
        assertTrue(vorkommen(nul.bytes(), new byte[] {0}) == 1);
        assertTrue(f.size() >= 15, "Zahl der Ablehnungsfaelle: " + f.size());
    }

    private static void assertThrowsKeinUtf8(byte[] bytes, String id) {
        try {
            StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes));
            throw new AssertionError("gueltiges UTF-8: " + id);
        } catch (CharacterCodingException erwartet) {
            assertTrue(true);
        }
    }

    // ------------------------------------------------------------------ boese Archive

    @Test
    void boeseArchive_kontrolleIstGueltig_jederFallTraegtGenauEinMerkmal(@TempDir Path ordner) throws Exception {
        byte[] kontrolle = BoeseArchive.kontrolleBytes();
        Map<String, byte[]> teile = teile(kontrolle, ordner);
        assertEquals(BoeseArchive.kontrolleEintraege(), teile.size());
        assertTrue(teile.containsKey("[Content_Types].xml") && teile.containsKey("word/document.xml"));
        List<BoeseArchive.Fall> faelle = BoeseArchive.alle();
        assertTrue(faelle.size() >= 30, "Zahl der Faelle: " + faelle.size());
        Set<String> ids = new HashSet<>();
        for (BoeseArchive.Fall f : faelle) {
            assertTrue(ids.add(f.id()), "Kennung doppelt");
            assertEquals(1, f.merkmale().size(), f.id() + ": Merkmale " + f.merkmale().size());
            assertNotEquals(DateiTestHilfe.sha256(kontrolle), DateiTestHilfe.sha256(f.bytes()), f.id());
            assertTrue(List.of("M-7", "M-8", "M-10", "M-11").contains(f.erwartet()), f.id());
        }
        for (String grund : List.of("M-7", "M-8", "M-10", "M-11")) {
            assertTrue(faelle.stream().anyMatch(f -> f.erwartet().equals(grund)), grund);
        }
    }

    @Test
    void boeseArchive_bombeEntpacktUeberDieGrenze_auchBeiKleinerKopfangabe() throws Exception {
        for (String id : List.of("bombe-ehrlich")) {
            BoeseArchive.Fall f = BoeseArchive.alle().stream().filter(x -> x.id().equals(id)).findFirst().orElseThrow();
            long gelesen = 0;
            try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(f.bytes()))) {
                for (ZipEntry e = z.getNextEntry(); e != null; e = z.getNextEntry()) {
                    if (e.getName().equals("word/styles.xml")) {
                        byte[] puffer = new byte[65_536];
                        for (int n = z.read(puffer); n >= 0; n = z.read(puffer)) {
                            gelesen += n;
                        }
                    }
                }
            }
            assertEquals(16L * 1024 * 1024 + 1, gelesen, id);
            assertTrue(f.bytes().length < 200_000, "klein im Archiv: " + f.bytes().length);
        }
        BoeseArchive.Fall luege = BoeseArchive.alle().stream().filter(x -> x.id().equals("bombe-kopf-klein"))
                .findFirst().orElseThrow();
        assertTrue(luege.bytes().length < 200_000);
    }

    // ------------------------------------------------------------------ boese Archive nachgemessen (S-3)

    private static List<String> beide(String schluessel, String... felder) {
        List<String> t = new ArrayList<>();
        for (String f : felder) {
            t.add("L:~" + schluessel + ":" + f);
            t.add("C:~" + schluessel + ":" + f);
        }
        return t;
    }

    private static List<String> neu(String schluessel, boolean lokal, boolean verzeichnis, boolean anzahl) {
        List<String> t = new ArrayList<>();
        if (lokal) {
            t.add("L:+" + schluessel);
        }
        if (verzeichnis) {
            t.add("C:+" + schluessel);
        }
        if (anzahl) {
            t.add("E:anzahl");
        }
        return t;
    }

    private static Map<String, List<String>> erwarteteAbweichungen(int kontrolleEintraege) {
        String st = "word/styles.xml#0";
        Map<String, List<String>> m = new LinkedHashMap<>();
        m.put("bombe-ehrlich", beide(st, "m", "c", "u", "crc"));
        m.put("bombe-kopf-klein", beide(st, "m", "c", "u", "crc"));
        List<String> viele = new ArrayList<>(List.of("E:anzahl"));
        for (int i = kontrolleEintraege; i < 301; i++) {
            viele.addAll(neu("word/header" + (100 + i) + ".xml#0", true, true, false));
        }
        m.put("zu-viele-eintraege", viele);
        m.put("zip-im-zip", beide(st, "c", "u", "crc"));
        m.put("name-punktpunkt", neu("../aussen.xml#0", true, true, true));
        m.put("name-absolut", neu("/aussen.xml#0", true, true, true));
        m.put("name-laufwerk", neu("C:/aussen.xml#0", true, true, true));
        m.put("name-laufwerk-ohne-strich", neu("C:aussen.xml#0", true, true, true));
        m.put("name-rueckwaerts", neu("word\\aussen.xml#0", true, true, true));
        m.put("name-nul", neu("word/a\u0000b.xml#0", true, true, true));
        m.put("name-leeres-segment", neu("word//aussen.xml#0", true, true, true));
        m.put("name-punkt-segment", neu("word/./aussen.xml#0", true, true, true));
        m.put("name-nicht-ascii", neu("word/w\u00F6rter.xml#0", true, true, true));
        m.put("name-verzeichnis", neu("word/leer/#0", true, true, true));
        m.put("name-doppelt", neu("word/styles.xml#1", true, true, true));
        m.put("name-doppelt-andere-schreibweise", neu("WORD/Styles.xml#0", true, true, true));
        List<String> nurVerz = neu("word/versteckt.xml#0", false, true, true);
        m.put("verzeichnis-zusaetzlicher-eintrag", nurVerz);
        m.put("verzeichnis-fehlender-eintrag", neu("word/versteckt.xml#0", true, false, false));
        m.put("verzeichnis-name-abweichend", List.of("C:+word/stile.xml#0", "C:-word/styles.xml#0"));
        m.put("verzeichnis-groesse-abweichend", List.of("C:~" + st + ":u"));
        m.put("verzeichnis-crc-abweichend", List.of("C:~" + st + ":crc"));
        m.put("daten-crc-falsch", beide(st, "crc"));
        m.put("daten-hinter-dem-ende", List.of("E:rest"));
        m.put("kommentar-zu-kurz", List.of("E:kommentarfeld", "E:rest"));
        m.put("verschluesselt-bit", beide(st, "f"));
        m.put("aes-feld", beide(st, "m", "x"));
        m.put("zip64", List.of("E:anzahl", "E:zip64"));
        m.put("mehrteilig", List.of("E:scheibe"));
        m.put("methode-unbekannt", beide(st, "m"));
        return m;
    }

    @Test
    void boeseArchive_nachgemessen_jedesWeichtNurWieErwartetVonDerKontrolleAb(@TempDir Path ordner)
            throws Exception {
        byte[] kontrolle = BoeseArchive.kontrolleBytes();
        ZipRohleser.Ansicht k = ZipRohleser.lese(kontrolle);
        // der Rohleser wird an der Kontrolle gegen den JDK-Leser geprueft (Namen, Zahl der Eintraege)
        Set<String> jdkNamen = teile(kontrolle, ordner).keySet();
        Set<String> lokalNamen = new HashSet<>();
        k.lokal().keySet().forEach(n -> lokalNamen.add(n.substring(0, n.lastIndexOf('#'))));
        Set<String> verzNamen = new HashSet<>();
        k.verzeichnis().keySet().forEach(n -> verzNamen.add(n.substring(0, n.lastIndexOf('#'))));
        assertEquals(jdkNamen, lokalNamen, "Rohleser lokal gegen JDK");
        assertEquals(jdkNamen, verzNamen, "Rohleser Verzeichnis gegen JDK");
        assertEquals(List.of(), ZipRohleser.abweichungen(k, k));

        Map<String, List<String>> soll = erwarteteAbweichungen(k.verzeichnis().size());
        List<String> nichtNachmessbar = new ArrayList<>();
        List<String> bericht = new ArrayList<>();
        for (BoeseArchive.Fall f : BoeseArchive.alle()) {
            ZipRohleser.Ansicht a = ZipRohleser.lese(f.bytes());
            String jdk;
            try {
                jdk = "JDK-ZipFile liest: " + teile(f.bytes(), ordner).size() + " Eintraege";
            } catch (IOException | RuntimeException e) {
                jdk = "JDK-ZipFile liest nicht (" + e.getClass().getSimpleName() + ")";
            }
            if (a == null) {
                nichtNachmessbar.add(f.id());
                bericht.add(f.id() + ": nicht nachmessbar (kein Endsatz); " + jdk);
                continue;
            }
            List<String> erwartet = new ArrayList<>(new java.util.TreeSet<>(soll.get(f.id())));
            assertEquals(erwartet, ZipRohleser.abweichungen(k, a), f.id() + ": Abweichung von der Kontrolle");
            bericht.add(f.id() + ": " + erwartet.size() + " Abweichung(en) wie erwartet; " + jdk);
        }
        assertEquals(Set.of("abgeschnitten", "kein-zip", "alte-binaerkennung"), new HashSet<>(nichtNachmessbar));
        assertTrue(BoeseArchive.alle().stream().filter(f -> f.id().equals("bombe-kopf-klein")).findFirst()
                .map(f -> ZipRohleser.lese(f.bytes()).lokal().get("word/styles.xml#0").contains("|u=100|")
                        && ZipRohleser.lese(f.bytes()).verzeichnis().get("word/styles.xml#0").contains("|u=100|"))
                .orElse(false), "Kopf und Verzeichnis nennen die kleine Groesse");
        // die drei nicht nachmessbaren Faelle einzeln
        for (BoeseArchive.Fall f : BoeseArchive.alle()) {
            switch (f.id()) {
                case "abgeschnitten" -> {
                    assertTrue(f.bytes().length < kontrolle.length, f.id());
                    assertTrue(java.util.Arrays.equals(f.bytes(), java.util.Arrays.copyOf(kontrolle, f.bytes().length)),
                            f.id() + ": Anfang der Kontrolle");
                }
                case "kein-zip" -> assertFalse(f.bytes()[0] == 'P' && f.bytes()[1] == 'K', f.id());
                case "alte-binaerkennung" -> assertTrue((f.bytes()[0] & 0xFF) == 0xD0 && (f.bytes()[1] & 0xFF) == 0xCF,
                        f.id());
                default -> { }
            }
        }
        DateiTestHilfe.schreibeMessung("boese-archive-nachmessung.txt", bericht);
    }

    // ------------------------------------------------------------------ Grenzfaelle

    private static int tiefe(byte[] xml) throws Exception {
        int[] aktuell = {0};
        int[] max = {0};
        SAXParserFactory f = SAXParserFactory.newInstance();
        f.setNamespaceAware(true);
        f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        f.newSAXParser().parse(new ByteArrayInputStream(xml), new DefaultHandler() {
            @Override
            public void startElement(String u, String l, String q, org.xml.sax.Attributes a) {
                aktuell[0]++;
                max[0] = Math.max(max[0], aktuell[0]);
            }

            @Override
            public void endElement(String u, String l, String q) {
                aktuell[0]--;
            }
        });
        return max[0];
    }

    @Test
    void grenzfaelle_textUndOffice_habenDieMasseIhresNamens() throws Exception {
        for (Grenzfaelle.Fall f : Grenzfaelle.text()) {
            assertEquals(f.soll().get("bytes"), (long) f.bytes().length, f.id() + " Bytes");
            assertEquals(f.soll().get("zeichen"), (long) new String(f.bytes(), StandardCharsets.UTF_8).length(),
                    f.id() + " Zeichen");
        }
        for (Grenzfaelle.Fall f : Grenzfaelle.office()) {
            if (f.soll().containsKey("bytes")) {
                assertEquals(f.soll().get("bytes"), (long) f.bytes().length, f.id() + " Bytes");
            }
            long eintraege = 0;
            long max = 0;
            long gesamt = 0;
            Map<String, byte[]> kleine = new LinkedHashMap<>();
            try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(f.bytes()))) {
                for (ZipEntry e = z.getNextEntry(); e != null; e = z.getNextEntry()) {
                    byte[] daten = z.readAllBytes();
                    eintraege++;
                    max = Math.max(max, daten.length);
                    gesamt += daten.length;
                    if (daten.length < 6_000_000) {
                        kleine.put(e.getName(), daten);
                    }
                }
            }
            if (f.soll().containsKey("eintraege")) {
                assertEquals(f.soll().get("eintraege"), eintraege, f.id() + " Eintraege");
            }
            if (f.soll().containsKey("entpacktMax")) {
                assertEquals(f.soll().get("entpacktMax"), max, f.id() + " groesster Eintrag");
            }
            if (f.soll().containsKey("entpacktGesamt")) {
                assertEquals(f.soll().get("entpacktGesamt"), gesamt, f.id() + " entpackt gesamt");
                assertTrue(max <= 16L * 1024 * 1024, f.id() + " Eintrag ueber 16 MiB");
            }
            if (f.soll().containsKey("einheiten")) {
                long einheiten = f.art().equals("DOCX") ? einheitenDocx(kleine).size()
                        : einheitenXlsx(kleine).size();
                assertEquals(f.soll().get("einheiten"), einheiten, f.id() + " Einheiten");
            }
            if (f.soll().containsKey("tiefe")) {
                assertEquals(f.soll().get("tiefe"), (long) tiefe(kleine.get("word/document.xml")), f.id() + " Tiefe");
            }
        }
        assertEquals(14, Grenzfaelle.office().size());
    }
}
