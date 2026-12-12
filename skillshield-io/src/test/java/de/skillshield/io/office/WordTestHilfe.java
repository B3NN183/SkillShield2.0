package de.skillshield.io.office;

import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateiformat;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

/**
 * Hilfen der Word-Tests (datei-import-stufe1 T-5, nur Testcode): Laden eines Paktes und Auszugs aus Bytes und ein vom
 * Produkt unabhaengiger Leser mit JDK {@code ZipFile} und DOM (AK-57), der die Texte der Absaetze aus den fertigen
 * Bytes zieht. Alle Daten sind erfunden; nichts nennt einen Wert in einer Meldung.
 */
public final class WordTestHilfe {

    private static final String W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";

    private WordTestHilfe() {
    }

    /** Das gepruefte Paket einer {@code .docx}. */
    public static Officepaket paket(byte[] docx) throws DateiAbgelehnt {
        return Officepaket.laden(docx, Dateiformat.DOCX);
    }

    /** Der Auszug einer {@code .docx}. */
    public static Auszug auszug(byte[] docx) throws DateiAbgelehnt {
        return WordAuszug.lesen(paket(docx));
    }

    /** Der Gesamttext der Einheiten einer {@code .docx}. */
    public static String text(byte[] docx) throws DateiAbgelehnt {
        return auszug(docx).text();
    }

    /** Die Zeilen des Gesamttextes. */
    public static List<String> zeilen(byte[] docx) throws DateiAbgelehnt {
        return List.of(text(docx).split("\n", -1));
    }

    /** Alle Teile des Archivs, mit dem JDK entpackt (nur im Test), in Reihenfolge des Archivs. */
    public static Map<String, byte[]> teileMitJdk(byte[] archiv) {
        Map<String, byte[]> teile = new LinkedHashMap<>();
        try {
            java.nio.file.Path datei = java.nio.file.Files.createTempFile(java.nio.file.Path.of("target"),
                    "wordhilfe", ".zip");
            try {
                java.nio.file.Files.write(datei, archiv);
                try (ZipFile z = new ZipFile(datei.toFile())) {
                    Enumeration<? extends ZipEntry> e = z.entries();
                    while (e.hasMoreElements()) {
                        ZipEntry eintrag = e.nextElement();
                        try (var s = z.getInputStream(eintrag)) {
                            teile.put(eintrag.getName(), s.readAllBytes());
                        }
                    }
                }
            } finally {
                java.nio.file.Files.deleteIfExists(datei);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return teile;
    }

    /** Baut das Archiv neu, in dem ein Teil einen anderen Namen hat (Inhalt und Reihenfolge bleiben). */
    public static byte[] umbenennen(byte[] archiv, String alt, String neu) {
        List<OoxmlBaukasten.Teil> teile = new ArrayList<>();
        for (OoxmlBaukasten.Teil t : BoeseArchive.entpacke(archiv)) {
            teile.add(t.name().equals(alt) ? new OoxmlBaukasten.Teil(neu, t.daten()) : t);
        }
        return OoxmlBaukasten.zip(teile);
    }

    /** Ein Eintrag der Archivhuelle, mit dem JDK gelesen: Name, Zeit (lokal), Zusatzfeld, Kommentar. */
    public record Huelle(String name, java.time.LocalDateTime zeit, byte[] zusatz, String kommentar) {
    }

    /** Die Huelle jedes Eintrags und der Archivkommentar (letzter Eintrag der Liste hat den Namen {@code ""}). */
    public static List<Huelle> huelle(byte[] archiv) {
        List<Huelle> liste = new ArrayList<>();
        try {
            java.nio.file.Path datei = java.nio.file.Files.createTempFile(java.nio.file.Path.of("target"),
                    "wordhuelle", ".zip");
            try {
                java.nio.file.Files.write(datei, archiv);
                try (ZipFile z = new ZipFile(datei.toFile())) {
                    Enumeration<? extends ZipEntry> e = z.entries();
                    while (e.hasMoreElements()) {
                        ZipEntry eintrag = e.nextElement();
                        liste.add(new Huelle(eintrag.getName(), eintrag.getTimeLocal(), eintrag.getExtra(),
                                eintrag.getComment()));
                    }
                    liste.add(new Huelle("", null, null, z.getComment()));
                }
            } finally {
                java.nio.file.Files.deleteIfExists(datei);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return liste;
    }

    /** Parst mit dem JDK-DOM (nur Testcode, ohne DOCTYPE). */
    public static Document dom(byte[] xml) {
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(true);
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            DocumentBuilder b = f.newDocumentBuilder();
            return b.parse(new ByteArrayInputStream(xml));
        } catch (ParserConfigurationException | SAXException | IOException e) {
            throw new AssertionError("Test-XML nicht lesbar", e);
        }
    }

    /**
     * Die Absatztexte eines Teils, unabhaengig vom Produkt gelesen: je {@code w:p} die Textknoten der {@code w:t} in
     * Dokumentreihenfolge, {@code w:tab} als Tabulator, {@code w:br} und {@code w:cr} als U+000B; nicht leere Absaetze.
     */
    public static List<String> absaetze(byte[] teil) {
        List<String> liste = new ArrayList<>();
        NodeList ps = dom(teil).getElementsByTagNameNS(W, "p");
        for (int i = 0; i < ps.getLength(); i++) {
            StringBuilder sb = new StringBuilder();
            sammle(ps.item(i), sb);
            if (sb.length() > 0) {
                liste.add(sb.toString());
            }
        }
        return liste;
    }

    private static void sammle(Node knoten, StringBuilder sb) {
        for (Node k = knoten.getFirstChild(); k != null; k = k.getNextSibling()) {
            if (k instanceof Element e && W.equals(e.getNamespaceURI())) {
                switch (e.getLocalName()) {
                    case "t" -> sb.append(e.getTextContent());
                    case "br", "cr" -> sb.append('\u000B');
                    case "tab" -> {
                        if (e.getParentNode() instanceof Element p && "r".equals(p.getLocalName())) {
                            sb.append('\t');
                        }
                    }
                    default -> sammle(e, sb);
                }
            } else if (k instanceof Element e) {
                sammle(e, sb);
            }
        }
    }

    /**
     * Der Aufbau eines Teils ohne Textknoten und ohne das Leerraum-Kennzeichen {@code xml:space}: Elemente,
     * Namensraeume, Attribute (sortiert) und ihre Reihenfolge. Zwei Teile mit gleichem Aufbau unterscheiden sich nur
     * im Text (und
     * darin, wie er auf die Laeufe verteilt ist).
     */
    public static String aufbau(byte[] xml) {
        StringBuilder sb = new StringBuilder();
        aufbau(dom(xml), sb);
        return sb.toString();
    }

    private static void aufbau(Node n, StringBuilder sb) {
        if (n instanceof Element e) {
            sb.append('<').append(e.getNamespaceURI()).append('|').append(e.getLocalName());
            List<String> attribute = new ArrayList<>();
            for (int i = 0; i < e.getAttributes().getLength(); i++) {
                Node a = e.getAttributes().item(i);
                if (!"http://www.w3.org/XML/1998/namespace".equals(a.getNamespaceURI())
                        || !"space".equals(a.getLocalName())) {
                    attribute.add(a.getNamespaceURI() + "|" + a.getNodeName() + "=" + a.getNodeValue());
                }
            }
            attribute.sort(null);
            attribute.forEach(a -> sb.append(' ').append(a));
            sb.append('>');
        }
        for (Node k = n.getFirstChild(); k != null; k = k.getNextSibling()) {
            if (k.getNodeType() != Node.TEXT_NODE && k.getNodeType() != Node.CDATA_SECTION_NODE) {
                aufbau(k, sb);
            }
        }
        if (n instanceof Element) {
            sb.append("</>");
        }
    }

    /** Die Texte der {@code w:t} je Absatz eines Teils, in Reihenfolge (fuer den Vergleich der Laufverteilung). */
    public static List<List<String>> laufTexte(byte[] teil) {
        List<List<String>> absaetze = new ArrayList<>();
        NodeList ps = dom(teil).getElementsByTagNameNS(W, "p");
        for (int i = 0; i < ps.getLength(); i++) {
            List<String> ts = new ArrayList<>();
            NodeList l = ((Element) ps.item(i)).getElementsByTagNameNS(W, "t");
            for (int k = 0; k < l.getLength(); k++) {
                ts.add(l.item(k).getTextContent());
            }
            absaetze.add(ts);
        }
        return absaetze;
    }

    /** Die Ziele der externen Verweise eines Beziehungsteils, mit dem JDK gelesen. */
    public static List<String> externeZiele(byte[] rels) {
        List<String> ziele = new ArrayList<>();
        NodeList l = dom(rels).getElementsByTagNameNS("http://schemas.openxmlformats.org/package/2006/relationships",
                "Relationship");
        for (int i = 0; i < l.getLength(); i++) {
            Element e = (Element) l.item(i);
            if ("External".equals(e.getAttribute("TargetMode"))) {
                ziele.add(e.getAttribute("Target"));
            }
        }
        return ziele;
    }

    /**
     * Der Text, den ein unabhaengiger Leser aus den fertigen Bytes bildet: erst die Teile des Haupttextes und der
     * Texte in der Reihenfolge von AK-37, die Anweisungen der Felder hinter dem Absatz. Nur fuer Dokumente ohne
     * Felder verwendbar (der Test benutzt es fuer Absaetze, Tabellen, Kopf- und Fusszeilen ohne Felder).
     */
    public static String textOhneFelder(byte[] docx) {
        Map<String, byte[]> teile = teileMitJdk(docx);
        List<String> zeilen = new ArrayList<>();
        zeilen.addAll(absaetze(teile.get("word/document.xml")));
        for (String art : List.of("header", "footer", "footnotes", "endnotes")) {
            teile.keySet().stream().filter(n -> n.startsWith("word/" + art)).sorted()
                    .forEach(n -> zeilen.addAll(absaetze(teile.get(n))));
        }
        teile.keySet().stream().filter(n -> n.endsWith(".rels")).sorted()
                .forEach(n -> zeilen.addAll(externeZiele(teile.get(n))));
        return String.join("\n", zeilen);
    }
}
