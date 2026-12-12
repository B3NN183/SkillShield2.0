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
            for (String v : verstoesse(text(datei), imOfficePaket(datei), istXmlLeser(datei), istNeueKlasse(datei))) {
                verstoesse.add(QUELLE.relativize(datei) + ": " + v);
            }
        }
        assertTrue(neue >= 15, "die neuen Klassen wurden gefunden: " + neue);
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
        Collections.sort(namen);
        assertEquals(List.of("Ablehnung.java", "AnwenderdateiLesestelle.java", "AnwenderdateiSchreibstelle.java",
                "Ausgabe.java", "DateiAbgelehnt.java", "Dateibericht.java", "Dateien.java", "Dateiformat.java",
                "Dateiname.java", "Dateiquelle.java", "GeladeneDatei.java", "Rueckgabe.java", "Teilart.java",
                "Zeichensatz.java", "Ziel.java", "export/Ersetzung.java", "text/Textdatei.java"), namen);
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
