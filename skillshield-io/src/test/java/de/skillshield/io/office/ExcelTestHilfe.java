package de.skillshield.io.office;

import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateiformat;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Hilfen der Excel-Tests (datei-import-stufe1 T-6, nur Testcode): Laden eines Pakets und Auszugs aus Bytes und ein vom
 * Produkt unabhaengiger Leser mit JDK {@code ZipFile} und DOM (AK-57), der die Texte der Zeichenfolgen und Zellen aus
 * den fertigen Bytes zieht. Alle Daten sind erfunden; nichts nennt einen Wert in einer Meldung.
 */
public final class ExcelTestHilfe {

    static final String S = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";

    private ExcelTestHilfe() {
    }

    /** Das gepruefte Paket einer {@code .xlsx}. */
    public static Officepaket paket(byte[] xlsx) throws DateiAbgelehnt {
        return Officepaket.laden(xlsx, Dateiformat.XLSX);
    }

    /** Der Auszug einer {@code .xlsx}. */
    public static Auszug auszug(byte[] xlsx) throws DateiAbgelehnt {
        return ExcelAuszug.lesen(paket(xlsx));
    }

    /** Der Gesamttext der Einheiten einer {@code .xlsx}. */
    public static String text(byte[] xlsx) throws DateiAbgelehnt {
        return auszug(xlsx).text();
    }

    /** Die Zeilen des Gesamttextes. */
    public static List<String> zeilen(byte[] xlsx) throws DateiAbgelehnt {
        return List.of(text(xlsx).split("\n", -1));
    }

    /**
     * Der Text, den ein unabhaengiger Leser aus den fertigen Bytes bildet: erst die gemeinsamen Zeichenfolgen (mit
     * Laeufen, dann die phonetischen Texte), dann die Inline-Texte und Text-Ergebnisse je Blatt in Zeilenfolge, dann
     * die Ziele der Hyperlinks aus den Beziehungsteilen der Blaetter; ein Zeilenumbruch erscheint als U+000B.
     */
    public static String textUnabhaengig(byte[] xlsx) {
        Map<String, byte[]> teile = WordTestHilfe.teileMitJdk(xlsx);
        List<String> zeilen = new ArrayList<>();
        zeilen.addAll(gemeinsam(teile.get("xl/sharedStrings.xml")));
        List<String> blaetter = new ArrayList<>();
        for (String name : teile.keySet()) {
            if (name.startsWith("xl/worksheets/sheet") && name.endsWith(".xml")) {
                blaetter.add(name);
            }
        }
        blaetter.sort((a, b) -> Integer.compare(nummer(a), nummer(b)));
        for (String name : blaetter) {
            zeilen.addAll(zellen(teile.get(name)));
        }
        teile.keySet().stream().filter(n -> n.startsWith("xl/worksheets/_rels/") && n.endsWith(".rels")).sorted()
                .forEach(n -> zeilen.addAll(WordTestHilfe.externeZiele(teile.get(n))));
        return String.join("\n", zeilen);
    }

    private static int nummer(String name) {
        String s = name.substring("xl/worksheets/sheet".length(), name.length() - 4);
        return Integer.parseInt(s);
    }

    private static String anzeige(String text) {
        return text.replace('\n', '\u000B');
    }

    /** Die Texte der {@code si} in Reihenfolge; die phonetischen Texte folgen unmittelbar. */
    public static List<String> gemeinsam(byte[] sst) {
        List<String> liste = new ArrayList<>();
        if (sst == null) {
            return liste;
        }
        NodeList sis = WordTestHilfe.dom(sst).getElementsByTagNameNS(S, "si");
        for (int i = 0; i < sis.getLength(); i++) {
            liste.addAll(zeichenfolge((Element) sis.item(i)));
        }
        return liste;
    }

    /** Die Einheiten einer Zeichenfolge ({@code si} oder {@code is}): der Text, dann je {@code rPh} ein Text. */
    private static List<String> zeichenfolge(Element wurzel) {
        StringBuilder haupt = new StringBuilder();
        List<String> phonetisch = new ArrayList<>();
        for (Node k = wurzel.getFirstChild(); k != null; k = k.getNextSibling()) {
            if (!(k instanceof Element e) || !S.equals(e.getNamespaceURI())) {
                continue;
            }
            switch (e.getLocalName()) {
                case "t" -> haupt.append(e.getTextContent());
                case "r" -> {
                    NodeList ts = e.getElementsByTagNameNS(S, "t");
                    for (int j = 0; j < ts.getLength(); j++) {
                        haupt.append(ts.item(j).getTextContent());
                    }
                }
                case "rPh" -> {
                    String p = e.getTextContent();
                    if (!p.isEmpty()) {
                        phonetisch.add(anzeige(p));
                    }
                }
                default -> { }
            }
        }
        List<String> alle = new ArrayList<>();
        if (haupt.length() > 0) {
            alle.add(anzeige(haupt.toString()));
        }
        alle.addAll(phonetisch);
        return alle;
    }

    /** Die Inline-Texte und die Text-Ergebnisse eines Blatts in Dokumentreihenfolge. */
    public static List<String> zellen(byte[] blatt) {
        List<String> liste = new ArrayList<>();
        Document d = WordTestHilfe.dom(blatt);
        NodeList cs = d.getElementsByTagNameNS(S, "c");
        for (int i = 0; i < cs.getLength(); i++) {
            Element c = (Element) cs.item(i);
            String t = c.getAttribute("t");
            if (t.equals("inlineStr")) {
                NodeList is = c.getElementsByTagNameNS(S, "is");
                for (int j = 0; j < is.getLength(); j++) {
                    liste.addAll(zeichenfolge((Element) is.item(j)));
                }
            } else if (t.equals("str")) {
                NodeList vs = c.getElementsByTagNameNS(S, "v");
                for (int j = 0; j < vs.getLength(); j++) {
                    String text = vs.item(j).getTextContent();
                    if (!text.isEmpty()) {
                        liste.add(anzeige(text));
                    }
                }
            }
        }
        return liste;
    }

    /** Das Attribut {@code count} oder {@code uniqueCount} der gemeinsamen Zeichenfolgen, aus den Bytes gelesen. */
    public static String sstAttribut(byte[] xlsx, String name) {
        Element sst = WordTestHilfe.dom(WordTestHilfe.teileMitJdk(xlsx).get("xl/sharedStrings.xml"))
                .getDocumentElement();
        return sst.getAttribute(name);
    }

    /** Die Zellverweise ({@code v} der Zellen mit {@code t="s"}) eines Blatts, in Reihenfolge. */
    public static List<String> verweiseAufZeichenfolgen(byte[] blatt) {
        List<String> liste = new ArrayList<>();
        NodeList cs = WordTestHilfe.dom(blatt).getElementsByTagNameNS(S, "c");
        for (int i = 0; i < cs.getLength(); i++) {
            Element c = (Element) cs.item(i);
            if (c.getAttribute("t").equals("s")) {
                liste.add(c.getElementsByTagNameNS(S, "v").item(0).getTextContent());
            }
        }
        return liste;
    }
}
