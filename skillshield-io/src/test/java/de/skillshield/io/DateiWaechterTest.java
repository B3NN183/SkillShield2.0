package de.skillshield.io;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Quelltext-Waechter der Dateiformate, Grundregeln (datei-import-stufe1 T-2, Plan Kap. 7; AK-65, AK-67). Gelesen
 * werden alle Quellen von {@code skillshield-io}.
 * <ul>
 * <li>In keiner Quelle: Fabriken und Leser, die XML-Entitaeten, Schemata oder Zusatzdokumente aufloesen koennten
 * ({@code newFactory(}, {@code newInstance(}, {@code DocumentBuilderFactory}, {@code SAXParserFactory},
 * {@code TransformerFactory}, {@code SchemaFactory}, {@code XPath}, {@code XInclude}), und die Archiv-Klassen des JDK
 * ({@code ZipFile}, {@code ZipInputStream}, {@code ZipOutputStream}, {@code JarFile}); die Office-Formate lesen mit
 * einem eigenen strengen Leser (T-4).</li>
 * <li>{@code java.util.zip} und {@code javax.xml} nur im Paket {@code office}; {@code XMLInputFactory} nur in
 * {@code office/XmlLeser.java} (die genauen Einstellungen dort fasst T-4 mit dem Leser).</li>
 * <li>In den neuen Klassen (alle ausser Profil- und Tresor-Klassen) kein regulaerer Ausdruck und keine Trennung an
 * Mustern: {@code java.util.regex}, {@code .matches(}, {@code .split(}, {@code replaceAll(}.</li>
 * </ul>
 * Geprueft wird wie in {@code LeseStellenTest}: Teilstring mit Wortgrenze, auch in Kommentaren, nach Aufloesen von
 * Unicode-Escapes und Leerraum. Ein Sicherheitsnetz gegen Versehen, kein Beweis; die Selbsttests zeigen, dass die
 * Suche anschlaegt und nicht zu breit ist.
 */
class DateiWaechterTest {

    private static final Path QUELLE = Path.of("src", "main", "java", "de", "skillshield", "io");

    static final List<String> IN_ALLEN_QUELLEN_VERBOTEN = List.of("newFactory(", "newInstance(",
            "DocumentBuilderFactory", "SAXParserFactory", "TransformerFactory", "SchemaFactory", "XPath", "XInclude",
            "ZipFile", "ZipInputStream", "ZipOutputStream", "JarFile");

    static final List<String> NUR_IM_OFFICE_PAKET = List.of("java.util.zip", "javax.xml");

    static final List<String> IN_NEUEN_KLASSEN_VERBOTEN = List.of("java.util.regex", ".matches(", ".split(",
            "replaceAll(", "replaceFirst(");

    /** Die Klassen, die es vor datei-import-stufe1 gab: sie fallen nicht unter die Regel fuer neue Klassen. */
    private static final Set<String> BESTAND = Set.of("ProfilDatei.java", "TresorAblage.java",
            "TresorDateiArt.java", "TresorLesestelle.java", "TresorSchreibstelle.java", "package-info.java");

    private static List<Path> quellen() throws IOException {
        try (Stream<Path> s = Files.walk(QUELLE)) {
            return s.filter(p -> p.toString().endsWith(".java")).sorted().toList();
        }
    }

    private static String text(Path datei) throws IOException {
        return Files.readString(datei, StandardCharsets.UTF_8);
    }

    private static boolean imOfficePaket(Path datei) {
        return QUELLE.relativize(datei).startsWith("office");
    }

    private static boolean istXmlLeser(Path datei) {
        return QUELLE.resolve("office").resolve("XmlLeser.java").equals(datei);
    }

    /**
     * Erweitert durch datei-import-pdf T-3 (Plan Kap. 9, A-10): die eine benannte Stelle ausserhalb von {@code office},
     * die {@code java.util.zip} benutzen darf, ist der Entpacker der PDF-Vorpruefung. Begruendung: AK-33 verlangt einen
     * eigenen Zaehler am Entpacken; die Regel "Entpacken nur mit Inflater und Zaehler" bleibt, es kommt genau diese
     * Datei hinzu (nur {@code Inflater} und {@code DataFormatException}, genau einmal {@code new Inflater(true)}).
     */
    private static boolean istEntpacker(Path datei) {
        return QUELLE.resolve("pdf").resolve("PdfEntpacker.java").equals(datei);
    }

    /**
     * Erweitert durch datei-import-screenshots T-6 (Plan Kap. 9, D-19): zwei weitere benannte Stellen ausserhalb von
     * {@code office} duerfen {@code java.util.zip} benutzen, beide im Paket {@code bild}: die Pruefung der PNG-Bloecke
     * ({@code CRC32}, die Pruefsumme jedes Blocks) und der Entpacker der PNG-Bilddaten (nur {@code Inflater} und
     * {@code DataFormatException}, genau einmal {@code new Inflater(}). Begruendung: AK-11 verlangt die Pruefsumme
     * jedes PNG-Blocks (der Leser des JDK prueft sie nicht, V-11), AK-36 einen eigenen Zaehler am Entpacken. Alle
     * anderen Regeln gelten wortgleich weiter; jede andere Datei des Pakets bleibt ohne {@code java.util.zip}.
     */
    private static boolean istPngEntpacker(Path datei) {
        return QUELLE.resolve("bild").resolve("PngEntpacker.java").equals(datei);
    }

    /** Siehe {@link #istPngEntpacker(Path)}: die Pruefung der PNG-Bloecke mit {@code CRC32}. */
    private static boolean istPngPruefung(Path datei) {
        return QUELLE.resolve("bild").resolve("PngPruefung.java").equals(datei);
    }

    private static boolean istNeueKlasse(Path datei) {
        return !BESTAND.contains(datei.getFileName().toString());
    }

    /**
     * Verstoesse einer Quelle: {@code imOfficePaket} (liegt im Paket {@code office}), {@code xmlLeser} (ist der Leser)
     * und {@code neueKlasse} (gab es vor dem Feature nicht).
     */
    static List<String> verstoesse(String text, boolean imOfficePaket, boolean xmlLeser, boolean neueKlasse) {
        List<String> verstoesse = new ArrayList<>(LeseStellenTest.treffer(text, IN_ALLEN_QUELLEN_VERBOTEN));
        if (!imOfficePaket) {
            verstoesse.addAll(LeseStellenTest.treffer(text, NUR_IM_OFFICE_PAKET));
        }
        if (!xmlLeser && LeseStellenTest.vorkommen(text, "XMLInputFactory") > 0) {
            verstoesse.add("XMLInputFactory");
        }
        if (neueKlasse) {
            verstoesse.addAll(LeseStellenTest.treffer(text, IN_NEUEN_KLASSEN_VERBOTEN));
        }
        return verstoesse;
    }

    @Test
    void dieQuellenVonIoHaltenDieGrundregeln() throws IOException {
        List<String> verstoesse = new ArrayList<>();
        int neue = 0;
        for (Path datei : quellen()) {
            if (istNeueKlasse(datei)) {
                neue++;
            }
            // Erweitert durch datei-import-pdf T-3: der Entpacker der PDF-Vorpruefung darf java.util.zip benutzen
            // Erweitert durch datei-import-screenshots T-6: dazu die beiden benannten Stellen der PNG-Vorpruefung
            boolean zipErlaubt = imOfficePaket(datei) || istEntpacker(datei) || istPngEntpacker(datei)
                    || istPngPruefung(datei);
            for (String v : verstoesse(text(datei), zipErlaubt, istXmlLeser(datei), istNeueKlasse(datei))) {
                verstoesse.add(QUELLE.relativize(datei) + ": " + v);
            }
        }
        assertTrue(neue >= 15, "die neuen Klassen wurden gefunden: " + neue);
        assertTrue(neue >= 25, "auch die Klassen von T-4 wurden gefunden: " + neue);
        assertTrue(neue >= 29, "auch die Klassen von datei-import-pdf T-3 wurden gefunden: " + neue);
        assertTrue(neue >= 31, "auch die Klassen von datei-import-pdf T-4 wurden gefunden: " + neue);
        assertTrue(neue >= 35, "auch die Klassen von datei-import-pdf T-5 (N-37) wurden gefunden: " + neue);
        assertTrue(neue >= 49, "auch die Klassen von datei-import-screenshots T-6 wurden gefunden: " + neue);
        assertTrue(neue >= 51, "auch die Klassen von datei-import-screenshots T-7 wurden gefunden: " + neue);
        assertTrue(neue >= 56, "auch die Klassen von datei-import-screenshots T-8 wurden gefunden: " + neue);
        assertTrue(neue >= 59, "auch die Klassen von datei-import-screenshots T-9 wurden gefunden: " + neue);
        assertEquals(List.of(), verstoesse);
    }

    @Test
    void esGibtGenauDieErwartetenNeuenKlassen() throws IOException {
        List<String> namen = new ArrayList<>();
        for (Path datei : quellen()) {
            if (istNeueKlasse(datei)) {
                namen.add(QUELLE.relativize(datei).toString().replace('\\', '/'));
            }
        }
        // T-2: die Fassade, die zwei Stellen, die Datentypen, Textdatei und der Datentyp Ersetzung
        // Erweitert durch datei-import-stufe1 T-4: die acht Klassen des Pakets office (ZIP, XML, Regeln, Paket)
        // Erweitert durch datei-import-stufe1 T-5: Auszug, WordAuszug, Resttexte (office), Ersetzungsplan, Restsuche
        // Erweitert durch datei-import-stufe1 T-6: ExcelAuszug und ExcelRegeln (office)
        // Erweitert durch datei-import-pdf T-3: Frist, PdfEntpacker, PdfLexer, PdfVorpruefung (pdf; package-info zaehlt
        // wie in den anderen Paketen nicht)
        // Erweitert durch datei-import-pdf T-4 (Teil a): PdfDatei und PdfLeser (pdf)
        // Erweitert durch datei-import-pdf T-4b: PdfBereinigung (pdf, rein, ohne Bibliothek)
        // Erweitert durch datei-import-pdf T-5 (N-37): PdfBudget, PdfEinordnung, PdfGlyphen, PdfZahlen (pdf, aus
        // PdfLeser ausgelagert, ohne Bibliothek)
        // Erweitert durch datei-import-screenshots T-6 (Kap. 9, D-19): die Klassen der Vorpruefung im neuen Paket bild
        // (Frist, JpegPruefung, Kernbild, PngEntpacker, PngPruefung; package-info zaehlt nicht)
        // Erweitert durch datei-import-screenshots T-7 (Kap. 14): BildDekodierer und Graustufen (bild)
        // Erweitert durch datei-import-screenshots T-8 (Kap. 14, A-T8-2): Texterkennung (io) und, im Paket bild,
        // OrtPruefung, SprachPruefung, TesseractAnbindung und TsvLeser
        // Erweitert durch datei-import-screenshots T-9 (Kap. 14): BildDatei, BildBereinigung, BildEinordnung (bild)
        Collections.sort(namen);
        assertEquals(List.of("Ablehnung.java", "AnwenderdateiLesestelle.java", "AnwenderdateiSchreibstelle.java",
                "Ausgabe.java", "DateiAbgelehnt.java", "Dateibericht.java", "Dateien.java", "Dateiformat.java",
                "Dateiname.java", "Dateiquelle.java", "GeladeneDatei.java", "Rueckgabe.java", "Teilart.java",
                "Texterkennung.java", "Zeichensatz.java", "Ziel.java", "bild/BildBereinigung.java",
                "bild/BildDatei.java", "bild/BildDekodierer.java", "bild/BildEinordnung.java", "bild/Frist.java",
                "bild/Graustufen.java", "bild/JpegPruefung.java", "bild/Kernbild.java", "bild/OrtPruefung.java",
                "bild/PngEntpacker.java", "bild/PngPruefung.java", "bild/SprachPruefung.java",
                "bild/TesseractAnbindung.java", "bild/TsvLeser.java", "export/Ersetzung.java",
                "export/Ersetzungsplan.java", "export/Restsuche.java", "office/Auszug.java", "office/Einheit.java",
                "office/ExcelAuszug.java", "office/ExcelRegeln.java", "office/Officepaket.java",
                "office/Paketregeln.java",
                "office/Resttexte.java", "office/Segment.java", "office/WordAuszug.java", "office/XmlLeser.java",
                "office/XmlSchreiber.java", "office/ZipLeser.java", "office/ZipSchreiber.java", "pdf/Frist.java",
                "pdf/PdfBereinigung.java", "pdf/PdfBudget.java", "pdf/PdfDatei.java", "pdf/PdfEinordnung.java",
                "pdf/PdfEntpacker.java", "pdf/PdfGlyphen.java", "pdf/PdfLeser.java", "pdf/PdfLexer.java",
                "pdf/PdfOperanden.java", "pdf/PdfVorpruefung.java", "pdf/PdfZahlen.java", "text/Textdatei.java"),
                namen);
    }

    // ------------------------------------------------------------------ Erweitert durch datei-import-stufe1 T-4

    /** Die Einstellungen des XML-Lesers (Plan OF-1 e): jede muss im Quelltext von {@code XmlLeser.java} stehen. */
    static final List<String> XML_LESER_EINSTELLUNGEN = List.of("XMLInputFactory.newDefaultFactory()",
            "setProperty(XMLInputFactory.SUPPORT_DTD, false)",
            "setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false)",
            "setProperty(XMLInputFactory.IS_VALIDATING, false)", "setProperty(XMLInputFactory.IS_COALESCING, true)",
            "setProperty(XMLInputFactory.IS_NAMESPACE_AWARE, true)",
            "setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, \"\")", "setXMLResolver(");

    /** Die Leser-Fabriken und Strom-Erzeuger: nur im XML-Leser. */
    static final List<String> NUR_IM_XML_LESER = List.of("XMLInputFactory", "createXMLStreamReader",
            "createXMLEventReader", "createFilteredReader", "XMLEventReader", "XMLOutputFactory", "StreamSource",
            "SAXSource", "DOMSource");

    /** Die erlaubten Klassen aus {@code java.util.zip} im ZIP-Leser und -Schreiber (kein Strom, keine Datei). */
    static final Set<String> ERLAUBT_ZIP = Set.of("java.util.zip.Inflater", "java.util.zip.Deflater",
            "java.util.zip.CRC32", "java.util.zip.DataFormatException");

    /** Die erlaubten Klassen aus {@code javax.xml} (nur im XML-Leser). */
    static final Set<String> ERLAUBT_XML = Set.of("javax.xml.XMLConstants", "javax.xml.stream.XMLInputFactory",
            "javax.xml.stream.XMLResolver", "javax.xml.stream.XMLStreamConstants",
            "javax.xml.stream.XMLStreamException", "javax.xml.stream.XMLStreamReader");

    /** Was in {@code XmlLeser.java} von den festen Einstellungen fehlt (leer = alles da, genau einmal die Fabrik). */
    static List<String> fehlendeEinstellungen(String xmlLeserText) {
        List<String> fehlt = new ArrayList<>();
        for (String e : XML_LESER_EINSTELLUNGEN) {
            if (LeseStellenTest.vorkommen(xmlLeserText, e) != 1) {
                fehlt.add(e);
            }
        }
        return fehlt;
    }

    /** Verstoesse gegen die Regeln der Klassen und Strom-Erzeuger ausser im XML-Leser. */
    static List<String> xmlVerstoesse(String text, boolean xmlLeser) {
        List<String> verstoesse = new ArrayList<>();
        if (!xmlLeser) {
            verstoesse.addAll(LeseStellenTest.treffer(text, NUR_IM_XML_LESER));
        }
        // Verschaerft (Durchlauf 2, S-4): nicht nur Importe, jedes Vorkommen eines Namens aus diesen Paketen
        String t = LeseStellenTest.normalisiert(text);
        for (String wurzel : List.of("java.util.zip.", "javax.xml.")) {
            boolean zip = wurzel.startsWith("java.");
            for (int i = t.indexOf(wurzel); i >= 0; i = t.indexOf(wurzel, i + 1)) {
                int ende = i;
                while (ende < t.length() && (Character.isJavaIdentifierPart(t.charAt(ende)) || t.charAt(ende) == '.')) {
                    ende++;
                }
                String name = t.substring(i, ende);
                boolean erlaubt = erlaubtAlsPraefix(name, zip ? ERLAUBT_ZIP : ERLAUBT_XML) && (zip || xmlLeser);
                if (!erlaubt) {
                    verstoesse.add(name);
                }
            }
        }
        return verstoesse;
    }

    /** Ob der Name genau eine erlaubte Klasse ist oder ein Mitglied von ihr ({@code Klasse.MITGLIED}). */
    private static boolean erlaubtAlsPraefix(String name, Set<String> erlaubt) {
        for (String klasse : erlaubt) {
            if (name.equals(klasse) || name.startsWith(klasse + ".") && !name.endsWith(".")) {
                return true;
            }
        }
        return false;
    }

    @Test
    void derXmlLeserHaeltDieFestenEinstellungenUndNurErHatDieFabrik() throws IOException {
        Path leser = QUELLE.resolve("office").resolve("XmlLeser.java");
        assertEquals(List.of(), fehlendeEinstellungen(text(leser)));
        assertEquals(1, LeseStellenTest.vorkommen(text(leser), "createXMLStreamReader"));
        List<String> verstoesse = new ArrayList<>();
        for (Path datei : quellen()) {
            for (String v : xmlVerstoesse(text(datei), istXmlLeser(datei))) {
                verstoesse.add(QUELLE.relativize(datei) + ": " + v);
            }
        }
        assertEquals(List.of(), verstoesse);
    }

    @Test
    void zipLeserUndSchreiberNutzenNurInflaterDeflaterUndPruefsumme() throws IOException {
        Path leser = QUELLE.resolve("office").resolve("ZipLeser.java");
        Path schreiber = QUELLE.resolve("office").resolve("ZipSchreiber.java");
        assertTrue(LeseStellenTest.vorkommen(text(leser), "new Inflater(true)") == 1);
        assertTrue(LeseStellenTest.vorkommen(text(leser), "Deflater") == 0);
        assertTrue(LeseStellenTest.vorkommen(text(schreiber), "new Deflater(STUFE, true)") == 1);
        assertTrue(LeseStellenTest.vorkommen(text(schreiber), "Inflater") == 0);
        for (Path datei : quellen()) {
            String name = datei.getFileName().toString();
            if (!name.equals("ZipLeser.java") && !name.equals("ZipSchreiber.java")) {
                // Erweitert durch datei-import-pdf T-3: genau eine weitere benannte Stelle darf Inflater benutzen
                // Erweitert durch datei-import-screenshots T-6: dazu der Entpacker der PNG-Vorpruefung
                if (!istEntpacker(datei) && !istPngEntpacker(datei)) {
                    assertEquals(0, LeseStellenTest.vorkommen(text(datei), "Inflater"), name);
                }
                assertEquals(0, LeseStellenTest.vorkommen(text(datei), "Deflater"), name);
            }
        }
    }

    /** Erweitert durch datei-import-pdf T-3 (A-10): der Entpacker der PDF-Vorpruefung, genau ein {@code Inflater}. */
    @Test
    void pdfEntpackerNutztNurInflaterUndDataFormatException_genauEinmalRoh() throws IOException {
        Path entpacker = QUELLE.resolve("pdf").resolve("PdfEntpacker.java");
        assertTrue(istEntpacker(entpacker));
        String t = text(entpacker);
        assertEquals(1, LeseStellenTest.vorkommen(t, "new Inflater(true)"));
        assertEquals(1, LeseStellenTest.vorkommen(t, "new Inflater("));
        assertEquals(0, LeseStellenTest.vorkommen(t, "Deflater"));
        assertEquals(List.of(), xmlVerstoesse(t, false));
        assertEquals(List.of(), verstoesse(t, true, false, true));
        // jedes Stueck von java.util.zip ausser Inflater und DataFormatException waere ein Verstoss
        assertEquals(List.of("java.util.zip.ZipEntry"), xmlVerstoesse(t + " java.util.zip.ZipEntry", false));
        assertEquals(List.of("java.util.zip.GZIPInputStream"),
                xmlVerstoesse(t + " java.util.zip.GZIPInputStream x;", false));
        // genau die Menge {Inflater, DataFormatException} (Durchlauf 2, R-3): auch CRC32 waere hier ein Verstoss
        assertEquals(List.of(), entpackerVerstoesse(t));
        assertTrue(t.contains("java.util.zip.Inflater") && t.contains("java.util.zip.DataFormatException"));
        // jede andere Datei des Pakets pdf bleibt ohne java.util.zip
        try (Stream<Path> s = Files.list(QUELLE.resolve("pdf"))) {
            for (Path p : s.filter(q -> q.toString().endsWith(".java")).toList()) {
                if (!istEntpacker(p)) {
                    assertEquals(List.of(), LeseStellenTest.treffer(text(p), NUR_IM_OFFICE_PAKET), p.toString());
                }
            }
        }
    }

    /** Namen aus {@code java.util.zip}, die der Entpacker nicht benutzen darf (erlaubt: Inflater und Ausnahme). */
    static List<String> entpackerVerstoesse(String text) {
        List<String> verstoesse = new ArrayList<>();
        String t = LeseStellenTest.normalisiert(text);
        for (int i = t.indexOf("java.util.zip."); i >= 0; i = t.indexOf("java.util.zip.", i + 1)) {
            int ende = i;
            while (ende < t.length() && (Character.isJavaIdentifierPart(t.charAt(ende)) || t.charAt(ende) == '.')) {
                ende++;
            }
            String name = t.substring(i, ende);
            if (!name.equals("java.util.zip.Inflater") && !name.equals("java.util.zip.DataFormatException")
                    && !name.startsWith("java.util.zip.Inflater.")) {
                verstoesse.add(name);
            }
        }
        return verstoesse;
    }

    /** Selbsttest zu R-3: der Entpacker-Waechter schlaegt bei CRC32 und Deflater an, nicht bei den erlaubten Namen. */
    @Test
    void selbsttest_entpackerDarfNurInflaterUndDataFormatException() {
        assertEquals(List.of(),
                entpackerVerstoesse("import java.util.zip.Inflater; import java.util.zip.DataFormatException;"));
        assertEquals(List.of("java.util.zip.CRC32"), entpackerVerstoesse("import java.util.zip.CRC32;"));
        assertEquals(List.of("java.util.zip.Deflater"), entpackerVerstoesse("java.util.zip.Deflater d;"));
        assertEquals(List.of("java.util.zip.CRC32"),
                entpackerVerstoesse("java.util.zip.Inflater i; java . util . zip . CRC32 c;"));
        assertEquals(List.of("java.util.zip."), entpackerVerstoesse("import java.util.zip.*;"));
    }

    // ------------------------------------------------------------------ Erweitert durch datei-import-screenshots T-6

    /** Namen aus {@code java.util.zip} im Text, die nicht in {@code erlaubt} stehen (auch als Praefix mit Mitglied). */
    static List<String> zipNamenAusser(String text, Set<String> erlaubt) {
        List<String> verstoesse = new ArrayList<>();
        String t = LeseStellenTest.normalisiert(text);
        for (int i = t.indexOf("java.util.zip."); i >= 0; i = t.indexOf("java.util.zip.", i + 1)) {
            int ende = i;
            while (ende < t.length() && (Character.isJavaIdentifierPart(t.charAt(ende)) || t.charAt(ende) == '.')) {
                ende++;
            }
            String name = t.substring(i, ende);
            if (!erlaubtAlsPraefix(name, erlaubt)) {
                verstoesse.add(name);
            }
        }
        return verstoesse;
    }

    /** Der Entpacker der PNG-Vorpruefung: nur {@code Inflater} und {@code DataFormatException}, genau ein Entpacker. */
    @Test
    void pngEntpackerNutztNurInflaterUndDataFormatException_genauEinmal() throws IOException {
        Path entpacker = QUELLE.resolve("bild").resolve("PngEntpacker.java");
        assertTrue(istPngEntpacker(entpacker));
        String t = text(entpacker);
        assertEquals(1, LeseStellenTest.vorkommen(t, "new Inflater("));
        assertEquals(0, LeseStellenTest.vorkommen(t, "Deflater"));
        assertEquals(0, LeseStellenTest.vorkommen(t, "CRC32"));
        assertEquals(List.of(),
                zipNamenAusser(t, Set.of("java.util.zip.Inflater", "java.util.zip.DataFormatException")));
        assertTrue(t.contains("java.util.zip.Inflater") && t.contains("java.util.zip.DataFormatException"));
        assertEquals(List.of(), xmlVerstoesse(t, false));
        assertEquals(List.of(), verstoesse(t, true, false, true));
    }

    /** Die Pruefung der PNG-Bloecke: nur {@code CRC32}, sonst nichts aus {@code java.util.zip}. */
    @Test
    void pngPruefungNutztNurCrc32() throws IOException {
        Path pruefung = QUELLE.resolve("bild").resolve("PngPruefung.java");
        assertTrue(istPngPruefung(pruefung));
        String t = text(pruefung);
        assertTrue(t.contains("java.util.zip.CRC32"));
        assertEquals(List.of(), zipNamenAusser(t, Set.of("java.util.zip.CRC32")));
        assertEquals(0, LeseStellenTest.vorkommen(t, "Inflater"));
        assertEquals(0, LeseStellenTest.vorkommen(t, "Deflater"));
        assertEquals(List.of(), xmlVerstoesse(t, false));
        assertEquals(List.of(), verstoesse(t, true, false, true));
    }

    /** Jede andere Datei des Pakets {@code bild} bleibt ohne {@code java.util.zip} und ohne regulaeren Ausdruck. */
    @Test
    void jedeAndereDateiDesPaketsBildBleibtOhneJavaUtilZip() throws IOException {
        int gefunden = 0;
        try (Stream<Path> s = Files.list(QUELLE.resolve("bild"))) {
            for (Path p : s.filter(q -> q.toString().endsWith(".java")).toList()) {
                gefunden++;
                if (!istPngEntpacker(p) && !istPngPruefung(p)) {
                    assertEquals(List.of(), LeseStellenTest.treffer(text(p), NUR_IM_OFFICE_PAKET), p.toString());
                }
                assertEquals(List.of(), verstoesse(text(p), istPngEntpacker(p) || istPngPruefung(p), false,
                        istNeueKlasse(p)), p.toString());
            }
        }
        assertTrue(gefunden >= 6, "die Klassen des Pakets bild wurden gefunden: " + gefunden);
    }

    @Test
    void selbsttest_zipNamenAusser() {
        Set<String> crc = Set.of("java.util.zip.CRC32");
        assertEquals(List.of(), zipNamenAusser("import java.util.zip.CRC32; java.util.zip.CRC32.class", crc));
        assertEquals(List.of("java.util.zip.Inflater"), zipNamenAusser("import java.util.zip.Inflater;", crc));
        assertEquals(List.of("java.util.zip.Deflater"), zipNamenAusser("java . util . zip . Deflater d;", crc));
        assertEquals(List.of("java.util.zip."), zipNamenAusser("import java.util.zip.*;", crc));
        assertEquals(List.of("java.util.zip.CRC32C"), zipNamenAusser("java.util.zip.CRC32C c;", crc));
        assertEquals(List.of(), zipNamenAusser("nur Woerter: java und zip", crc));
    }

    @Test
    void selbsttest_xmlLeserEinstellungenUndStromErzeuger() {
        String gut = String.join("\n", XML_LESER_EINSTELLUNGEN);
        assertEquals(List.of(), fehlendeEinstellungen(gut));
        assertEquals(List.of("setProperty(XMLInputFactory.SUPPORT_DTD, false)"),
                fehlendeEinstellungen(gut.replace("SUPPORT_DTD, false", "SUPPORT_DTD, true")));
        assertEquals(List.of("setXMLResolver("), fehlendeEinstellungen(gut.replace("setXMLResolver(", "")));
        assertEquals(List.of("XMLInputFactory.newDefaultFactory()"),
                fehlendeEinstellungen(gut + "\nXMLInputFactory.newDefaultFactory()"));
        assertEquals(List.of("XMLInputFactory"), xmlVerstoesse("XMLInputFactory f;", false));
        assertEquals(List.of(), xmlVerstoesse("XMLInputFactory f;", true));
        assertEquals(List.of("createXMLStreamReader"), xmlVerstoesse("f.createXMLStreamReader(x);", false));
        assertEquals(List.of("java.util.zip.ZipEntry"), xmlVerstoesse("import java.util.zip.ZipEntry;", true));
        assertEquals(List.of(), xmlVerstoesse("import java.util.zip.Inflater;", false));
        assertEquals(List.of("javax.xml.stream.XMLEventWriter"),
                xmlVerstoesse("import javax.xml.stream.XMLEventWriter;", true));
        assertEquals(List.of("javax.xml.stream.XMLStreamReader"),
                xmlVerstoesse("import javax.xml.stream.XMLStreamReader;", false));
        assertEquals(List.of(), xmlVerstoesse("import javax.xml.stream.XMLStreamReader;", true));
    }

    @Test
    void selbsttest_jedesVorkommenAusZipUndXmlPaketenWirdGeprueft_nichtNurImporte() {
        // ohne Import, mit voll qualifiziertem Namen im Text
        assertEquals(List.of("java.util.zip.ZipEntry"),
                xmlVerstoesse("java.util.zip.ZipEntry e = new java.util.zip.Inflater();", true));
        assertEquals(List.of("java.util.zip.ZipEntry", "java.util.zip.ZipEntry"),
                xmlVerstoesse("java.util.zip.ZipEntry a; java.util.zip.ZipEntry b; java.util.zip.Inflater c;", true));
        assertEquals(List.of("javax.xml.parsers.DocumentBuilder"),
                xmlVerstoesse("x = javax.xml.parsers.DocumentBuilder;", true));
        // Platzhalter-Import und blosse Paketnennung
        assertEquals(List.of("java.util.zip."), xmlVerstoesse("import java.util.zip.*;", true));
        assertEquals(List.of("javax.xml.stream."), xmlVerstoesse("import javax.xml.stream.*;", true));
        // erlaubte Klassen auch mit Mitglied, mit Leerraum um den Punkt, in Kommentaren
        assertEquals(List.of(), xmlVerstoesse("int e = javax.xml.stream.XMLStreamConstants.START_ELEMENT;", true));
        assertEquals(List.of("javax.xml.stream.XMLStreamConstants.START_ELEMENT"),
                xmlVerstoesse("javax . xml . stream . XMLStreamConstants . START_ELEMENT", false));
        assertEquals(List.of("java.util.zip.GZIPInputStream"), xmlVerstoesse("// java.util.zip.GZIPInputStream", true));
        assertEquals(List.of(), xmlVerstoesse("xml und zip als Woerter, javax ohne Punkt", true));
    }

    // ------------------------------------------------------------------ Selbsttests

    @Test
    void selbsttest_verbotenInAllenQuellen() {
        for (String schlecht : List.of("DocumentBuilderFactory.newInstance()", "SAXParserFactory f;",
                "TransformerFactory t;", "SchemaFactory s;", "XPathFactory x;", "XInclude y;", "new ZipFile(f)",
                "new ZipInputStream(s)", "new ZipOutputStream(s)", "new JarFile(f)", "XMLInputFactory.newFactory()",
                "Foo . newInstance ()", "Fil\\u0065.x XPath")) {
            assertFalse(verstoesse(schlecht, true, true, false).isEmpty(), schlecht);
        }
        assertEquals(List.of(), verstoesse("MyZipFileX z; getXPathLike(); newInstances(1);", true, true, false));
        assertEquals(List.of(), verstoesse("XMLInputFactory f = XMLInputFactory.newDefaultFactory();", true, true,
                false));
    }

    @Test
    void selbsttest_zipUndXmlNurImOfficePaket_xmlInputFactoryNurImLeser() {
        assertEquals(List.of(), verstoesse("import java.util.zip.Inflater; import javax.xml.stream.XMLStreamReader;",
                true, false, false));
        assertEquals(List.of("java.util.zip"), verstoesse("import java.util.zip.CRC32;", false, false, false));
        assertEquals(List.of("javax.xml"), verstoesse("import javax.xml.stream.XMLStreamReader;", false, false, false));
        assertEquals(List.of("XMLInputFactory"), verstoesse("XMLInputFactory f;", true, false, false));
        assertEquals(List.of(), verstoesse("XMLInputFactory f;", true, true, false));
        assertEquals(List.of("XMLInputFactory"), verstoesse("XMLInputFactory f;", false, false, false));
    }

    @Test
    void selbsttest_keinRegexInNeuenKlassen() {
        for (String schlecht : List.of("import java.util.regex.Pattern;", "s.matches(\"a\")", "s . split (\",\")",
                "s.replaceAll(a, b)", "s . replaceFirst (a, b)", "Pattern p = java.util.regex.Pattern.compile(x);")) {
            assertFalse(verstoesse(schlecht, true, true, true).isEmpty(), schlecht);
        }
        // fuer Bestandsklassen gilt die Regel nicht; harmlose Woerter loesen sie nicht aus
        assertEquals(List.of(), verstoesse("s.replaceAll(a, b)", true, true, false));
        assertEquals(List.of(), verstoesse("String.valueOf(1); text.equals(x); // splitten und matchen", true, true,
                true));
    }
}
