package de.skillshield.io.office;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Baukasten fuer synthetische Word- und Excel-Dateien (datei-import-stufe1 T-1, Plan Kap. 8): Die Dateien werden im
 * Test mit dem JDK-{@code ZipOutputStream} und handgeschriebenem XML nach ECMA-376 gebaut, nie mit Word oder Excel
 * und nie aus Ressourcen (keine Eigenschaften echter Rechner). Der Baukasten ist ein Pruefstand-Baustein und wird
 * nach der Abnahme von T-1 nicht mehr geaendert; er enthaelt Absaetze, Laeufe mit Formatierung, Tabellen, Kopf- und
 * Fusszeilen (erste, gerade, ungerade), Fuss- und Endnoten, Felder, Hyperlinks, Inhaltssteuerelemente, Lesezeichen,
 * Stile, Design, Blaetter (auch ausgeblendete), ausgeblendete Zeilen und Spalten, definierte Namen, Datenpruefung und
 * Druckkopfzeilen sowie die Teile, die das Produkt spaeter ablehnen muss (Kommentare, Aenderungen, Bilder und so
 * weiter).
 *
 * <p>Der Ausgabe-Strom ist bei gleicher Eingabe byte-gleich (feste Zeit, feste Reihenfolge, fester Zaehler fuer
 * Kennungen). Alle Werte sind erfunden. Der Baukasten schreibt nichts auf die Platte.
 */
public final class OoxmlBaukasten {

    /** Fester Zeitstempel der Archiveintraege (lokale Zeit, damit die Bytes nicht von der Zeitzone abhaengen). */
    private static final LocalDateTime ZEIT = LocalDateTime.of(2026, 1, 1, 12, 0, 0);

    static final String REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships/";
    static final String PKG_REL = "http://schemas.openxmlformats.org/package/2006/relationships/";
    static final String W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
    static final String S = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    static final String CT_DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml";
    static final String CT_XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml";
    private static final String WP = "application/vnd.openxmlformats-officedocument.wordprocessingml.";
    private static final String SP = "application/vnd.openxmlformats-officedocument.spreadsheetml.";
    private static final String XML_KOPF = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n";
    private static final String VT = "http://schemas.openxmlformats.org/officeDocument/2006/docPropsVTypes";

    private OoxmlBaukasten() {
    }

    /** Ein Teil des Archivs. */
    public record Teil(String name, byte[] daten) {
    }

    /** Maskiert Text und Attributwerte fuer XML. */
    public static String x(String s) {
        StringBuilder b = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '&' -> b.append("&amp;");
                case '<' -> b.append("&lt;");
                case '>' -> b.append("&gt;");
                case '"' -> b.append("&quot;");
                case '\'' -> b.append("&apos;");
                default -> b.append(c);
            }
        }
        return b.toString();
    }

    private static byte[] utf8(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    /** Packt Teile in der gegebenen Reihenfolge mit dem JDK (Deflate, feste Zeit, ohne Kommentar). */
    public static byte[] zip(List<Teil> teile) {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(bos)) {
            z.setLevel(6);
            for (Teil t : teile) {
                ZipEntry e = new ZipEntry(t.name());
                e.setTimeLocal(ZEIT);
                z.putNextEntry(e);
                z.write(t.daten());
                z.closeEntry();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bos.toByteArray();
    }

    // ================================================================== gemeinsame Paketlogik

    /** Teile, Inhaltstypen und Beziehungen eines Pakets; {@code bytes()} setzt sie zum Archiv zusammen. */
    abstract static class Paket<T extends Paket<T>> {
        final Map<String, byte[]> teile = new LinkedHashMap<>();
        final Map<String, String> overrides = new LinkedHashMap<>();
        final Map<String, String> defaults = new LinkedHashMap<>();
        final Map<String, List<String[]>> rels = new LinkedHashMap<>();
        final Map<String, String> kern = new LinkedHashMap<>();
        final Map<String, String> appFelder = new LinkedHashMap<>();
        final Map<String, String> eigene = new LinkedHashMap<>();
        int zaehler = 100;

        abstract T selbst();

        /** Haengt einen Teil mit Inhaltstyp-Override an (oder ersetzt ihn). */
        T teil(String name, String xml, String typ) {
            teile.put(name, utf8(xml));
            if (typ != null) {
                overrides.put("/" + name, typ);
            }
            return selbst();
        }

        /** Haengt einen beliebigen Teil an; {@code typ} ist ein Override, {@code null} heisst Standardtyp. */
        public T zusatz(String name, byte[] daten, String typ) {
            teile.put(name, daten);
            if (typ != null) {
                overrides.put("/" + name, typ);
            }
            return selbst();
        }

        /** Standard-Inhaltstyp einer Endung. */
        public T standardTyp(String endung, String typ) {
            defaults.put(endung, typ);
            return selbst();
        }

        /** Setzt oder ueberschreibt den Inhaltstyp eines Teils. */
        public T typ(String name, String typ) {
            overrides.put("/" + name, typ);
            return selbst();
        }

        /** Entfernt einen Teil samt Override (Beziehungen bleiben). */
        public T entferne(String name) {
            teile.remove(name);
            overrides.remove("/" + name);
            return selbst();
        }

        /** Neue Beziehung von {@code quelle} ({@code ""} = Wurzel); liefert die Kennung. */
        String beziehung(String quelle, String typ, String ziel, boolean extern) {
            List<String[]> liste = rels.computeIfAbsent(quelle, k -> new ArrayList<>());
            String id = "rId" + (liste.size() + 1);
            liste.add(new String[] {id, typ, ziel, extern ? "External" : null});
            return id;
        }

        /** Oeffentliche Form von {@link #beziehung}, ohne Rueckgabe. */
        public T verweis(String quelle, String typ, String ziel, boolean extern) {
            beziehung(quelle, typ, ziel, extern);
            return selbst();
        }

        /** Setzt ein Feld der Kerneigenschaften (creator, lastModifiedBy, title, subject, keywords, ...). */
        public T kern(String feld, String wert) {
            kern.put(feld, wert);
            return selbst();
        }

        /** Setzt ein Feld der erweiterten Eigenschaften (Company, Manager, ...). */
        public T app(String feld, String wert) {
            appFelder.put(feld, wert);
            return selbst();
        }

        /** Setzt eine benutzerdefinierte Eigenschaft. */
        public T eigene(String name, String wert) {
            eigene.put(name, wert);
            return selbst();
        }

        String kernXml() {
            StringBuilder b = new StringBuilder(XML_KOPF);
            b.append("<cp:coreProperties xmlns:cp=\"http://schemas.openxmlformats.org/package/2006/metadata/"
                    + "core-properties\" xmlns:dc=\"http://purl.org/dc/elements/1.1/\" "
                    + "xmlns:dcterms=\"http://purl.org/dc/terms/\" xmlns:dcmitype=\"http://purl.org/dc/dcmitype/\" "
                    + "xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\">");
            b.append(feld("dc:title", kern.get("title")));
            b.append(feld("dc:subject", kern.get("subject")));
            b.append(feld("dc:creator", kern.get("creator")));
            b.append(feld("cp:keywords", kern.get("keywords")));
            b.append(feld("dc:description", kern.get("description")));
            b.append(feld("cp:lastModifiedBy", kern.get("lastModifiedBy")));
            b.append("<cp:revision>1</cp:revision>");
            b.append("<dcterms:created xsi:type=\"dcterms:W3CDTF\">2026-01-01T12:00:00Z</dcterms:created>");
            b.append("<dcterms:modified xsi:type=\"dcterms:W3CDTF\">2026-01-02T12:00:00Z</dcterms:modified>");
            b.append(feld("cp:category", kern.get("category")));
            return b.append("</cp:coreProperties>").toString();
        }

        private static String feld(String name, String wert) {
            return wert == null ? "<" + name + "/>" : "<" + name + ">" + x(wert) + "</" + name + ">";
        }

        String appXml(String anwendung, String extra) {
            StringBuilder b = new StringBuilder(XML_KOPF);
            b.append("<Properties xmlns=\"http://schemas.openxmlformats.org/officeDocument/2006/extended-properties\""
                    + " xmlns:vt=\"" + VT + "\">");
            b.append("<TotalTime>0</TotalTime><Application>").append(anwendung).append("</Application>");
            b.append(extra);
            b.append(feld("Company", appFelder.get("Company")));
            b.append(feld("Manager", appFelder.get("Manager")));
            b.append("<AppVersion>16.0000</AppVersion></Properties>");
            return b.toString();
        }

        String customXml() {
            StringBuilder b = new StringBuilder(XML_KOPF);
            b.append("<Properties xmlns=\"http://schemas.openxmlformats.org/officeDocument/2006/custom-properties\""
                    + " xmlns:vt=\"" + VT + "\">");
            int pid = 2;
            for (Map.Entry<String, String> e : eigene.entrySet()) {
                b.append("<property fmtid=\"{D5CDD505-2E9C-101B-93" + "97-08002B2CF9AE}\" pid=\"").append(pid++)
                        .append("\" name=\"").append(x(e.getKey())).append("\"><vt:lpwstr>").append(x(e.getValue()))
                        .append("</vt:lpwstr></property>");
            }
            return b.append("</Properties>").toString();
        }

        static String typenXml(Map<String, String> defaults, Map<String, String> overrides) {
            StringBuilder b = new StringBuilder(XML_KOPF);
            b.append("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">");
            for (Map.Entry<String, String> e : defaults.entrySet()) {
                b.append("<Default Extension=\"").append(e.getKey()).append("\" ContentType=\"")
                        .append(x(e.getValue())).append("\"/>");
            }
            for (Map.Entry<String, String> e : overrides.entrySet()) {
                b.append("<Override PartName=\"").append(x(e.getKey())).append("\" ContentType=\"")
                        .append(x(e.getValue())).append("\"/>");
            }
            return b.append("</Types>").toString();
        }

        static String relsXml(List<String[]> liste) {
            StringBuilder b = new StringBuilder(XML_KOPF);
            b.append("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">");
            for (String[] r : liste) {
                b.append("<Relationship Id=\"").append(r[0]).append("\" Type=\"").append(r[1]).append("\" Target=\"")
                        .append(x(r[2])).append('"');
                if (r[3] != null) {
                    b.append(" TargetMode=\"").append(r[3]).append('"');
                }
                b.append("/>");
            }
            return b.append("</Relationships>").toString();
        }

        /** Setzt das Archiv zusammen: Inhaltstypen, Wurzelbeziehungen, Beziehungen je Quelle, Teile. */
        byte[] archiv() {
            List<Teil> alle = new ArrayList<>();
            alle.add(new Teil("[Content_Types].xml", utf8(typenXml(defaults, overrides))));
            alle.add(new Teil("_rels/.rels", utf8(relsXml(rels.getOrDefault("", List.of())))));
            Map<String, byte[]> sortiert = new LinkedHashMap<>(teile);
            for (Map.Entry<String, byte[]> e : sortiert.entrySet()) {
                alle.add(new Teil(e.getKey(), e.getValue()));
                String quelle = e.getKey();
                List<String[]> r = rels.get(quelle);
                if (r != null && !quelle.isEmpty()) {
                    int i = quelle.lastIndexOf('/');
                    String relName = quelle.substring(0, i + 1) + "_rels/" + quelle.substring(i + 1) + ".rels";
                    alle.add(new Teil(relName, utf8(relsXml(r))));
                }
            }
            return zip(alle);
        }
    }

    // ================================================================== Word

    /** Baut eine {@code .docx}; jede Methode haengt Inhalt an das Ende des Haupttexts. */
    public static final class Docx extends Paket<Docx> {

        private static final String NS = "xmlns:w=\"" + W + "\" xmlns:r=\"" + REL.substring(0, REL.length() - 1)
                + "\" xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\""
                + " xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\""
                + " xmlns:pic=\"http://schemas.openxmlformats.org/drawingml/2006/picture\""
                + " xmlns:w14=\"http://schemas.microsoft.com/office/word/2010/wordml\""
                + " xmlns:wps=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\""
                + " xmlns:mc=\"http://schemas.openxmlformats.org/markup-compatibility/2006\""
                + " xmlns:v=\"urn:schemas-microsoft-com:vml\" mc:Ignorable=\"w14\"";

        private final StringBuilder body = new StringBuilder();
        private final List<String> fussnoten = new ArrayList<>();
        private final List<String> endnoten = new ArrayList<>();
        private final Map<String, String> kopfIds = new LinkedHashMap<>();
        private final Map<String, String> fussIds = new LinkedHashMap<>();
        private boolean geradeUngerade;
        private boolean ersteSeite;
        private int absatzNr;
        private String sectExtra = "";
        private String settingsExtra = "";
        private String settingsRelId;
        private boolean metadatenEigenschaften = true;

        @Override
        Docx selbst() {
            return this;
        }

        private String absatzKopf() {
            absatzNr++;
            return String.format("<w:p w14:paraId=\"%08X\" w14:textId=\"77777777\" w:rsidR=\"%08X\" "
                    + "w:rsidRDefault=\"%08X\">", 0x1A2B3C00 + absatzNr, 0x00A10000 + absatzNr, 0x00B20000);
        }

        /** Ein Lauf ({@code w:r}) mit Text und optionalen Laufeigenschaften. */
        public static String lauf(String text, String rpr) {
            String t = "<w:t" + (text.startsWith(" ") || text.endsWith(" ") ? " xml:space=\"preserve\"" : "") + ">"
                    + x(text) + "</w:t>";
            return "<w:r>" + (rpr.isEmpty() ? "" : "<w:rPr>" + rpr + "</w:rPr>") + t + "</w:r>";
        }

        /** Ein Absatz aus einem Lauf. */
        public Docx absatz(String text) {
            body.append(absatzKopf()).append(lauf(text, "")).append("</w:p>");
            return this;
        }

        /** Ein Absatz aus mehreren Laeufen mit abwechselnd fetter, kursiver und normaler Formatierung. */
        public Docx absatzLaeufe(String... laeufe) {
            body.append(absatzKopf());
            String[] format = {"<w:b/>", "<w:i/>", ""};
            for (int i = 0; i < laeufe.length; i++) {
                body.append(lauf(laeufe[i], format[i % 3]));
            }
            body.append("</w:p>");
            return this;
        }

        /** Ein Absatz mit rohem Inhalt (Laeufe, Tabulatoren, Umbrueche, Felder). */
        public Docx absatzXml(String inneres) {
            body.append(absatzKopf()).append(inneres).append("</w:p>");
            return this;
        }

        /** Roher Block im Haupttext (zum Beispiel Aenderungen, Inhaltssteuerelemente). */
        public Docx blockXml(String xml) {
            body.append(xml);
            return this;
        }

        /** Eine Tabelle; jede Zelle enthaelt einen Absatz. */
        public Docx tabelle(String[][] zellen) {
            body.append("<w:tbl><w:tblPr><w:tblStyle w:val=\"TableGrid\"/><w:tblW w:w=\"0\" w:type=\"auto\"/>"
                    + "</w:tblPr><w:tblGrid>");
            for (int i = 0; i < zellen[0].length; i++) {
                body.append("<w:gridCol w:w=\"2400\"/>");
            }
            body.append("</w:tblGrid>");
            for (String[] zeile : zellen) {
                body.append("<w:tr>");
                for (String zelle : zeile) {
                    body.append("<w:tc><w:tcPr><w:tcW w:w=\"2400\" w:type=\"dxa\"/></w:tcPr>").append(absatzKopf())
                            .append(lauf(zelle, "")).append("</w:p></w:tc>");
                }
                body.append("</w:tr>");
            }
            body.append("</w:tbl>");
            return this;
        }

        /** Kopfzeile der Art {@code first}, {@code default} oder {@code even}. */
        public Docx kopfzeile(String art, String text) {
            kopfIds.put(art, text);
            if (art.equals("first")) {
                ersteSeite = true;
            }
            if (art.equals("even")) {
                geradeUngerade = true;
            }
            return this;
        }

        /** Fusszeile der Art {@code first}, {@code default} oder {@code even}; {@code seitenzahl} fuegt PAGE an. */
        public Docx fusszeile(String art, String text) {
            fussIds.put(art, text);
            if (art.equals("first")) {
                ersteSeite = true;
            }
            if (art.equals("even")) {
                geradeUngerade = true;
            }
            return this;
        }

        /** Fusszeile mit Text und dem Feld Seitenzahl (zulaessig). */
        public Docx fusszeileMitSeitenzahl(String art, String text) {
            return fusszeile(art, text + "\u0001PAGE");
        }

        /** Absatz mit Verweis auf eine Fussnote. */
        public Docx fussnote(String absatzText, String notiz) {
            fussnoten.add(notiz);
            int id = fussnoten.size();
            body.append(absatzKopf()).append(lauf(absatzText, ""))
                    .append("<w:r><w:rPr><w:rStyle w:val=\"FootnoteReference\"/></w:rPr><w:footnoteReference w:id=\"")
                    .append(id).append("\"/></w:r></w:p>");
            return this;
        }

        /** Absatz mit Verweis auf eine Endnote. */
        public Docx endnote(String absatzText, String notiz) {
            endnoten.add(notiz);
            int id = endnoten.size();
            body.append(absatzKopf()).append(lauf(absatzText, ""))
                    .append("<w:r><w:rPr><w:rStyle w:val=\"EndnoteReference\"/></w:rPr><w:endnoteReference w:id=\"")
                    .append(id).append("\"/></w:r></w:p>");
            return this;
        }

        /** Absatz mit externem Hyperlink (Text und Ziel). */
        public Docx hyperlink(String vorher, String text, String ziel) {
            String id = beziehung("word/document.xml", REL + "hyperlink", ziel, true);
            body.append(absatzKopf()).append(lauf(vorher, "")).append("<w:hyperlink r:id=\"").append(id)
                    .append("\" w:history=\"1\">").append(lauf(text, "<w:rStyle w:val=\"Hyperlink\"/>"))
                    .append("</w:hyperlink></w:p>");
            return this;
        }

        /** Absatz mit Hyperlink auf ein Lesezeichen im Dokument (kein externes Ziel). */
        public Docx hyperlinkAnker(String text, String anker) {
            body.append(absatzKopf()).append("<w:hyperlink w:anchor=\"").append(x(anker)).append("\" w:history=\"1\">")
                    .append(lauf(text, "<w:rStyle w:val=\"Hyperlink\"/>")).append("</w:hyperlink></w:p>");
            return this;
        }

        /** Absatz mit einem komplexen Feld (Anweisung und angezeigtes Ergebnis). */
        public Docx feld(String vorher, String anweisung, String ergebnis) {
            body.append(absatzKopf()).append(lauf(vorher, "")).append(feldXml(anweisung, ergebnis)).append("</w:p>");
            return this;
        }

        private static String feldXml(String anweisung, String ergebnis) {
            return "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText xml:space=\"preserve\"> "
                    + x(anweisung) + " </w:instrText></w:r><w:r><w:fldChar w:fldCharType=\"separate\"/></w:r>"
                    + lauf(ergebnis, "") + "<w:r><w:fldChar w:fldCharType=\"end\"/></w:r>";
        }

        /** Absatz mit einem einfachen Feld ({@code w:fldSimple}). */
        public Docx feldEinfach(String anweisung, String ergebnis) {
            body.append(absatzKopf()).append("<w:fldSimple w:instr=\" ").append(x(anweisung)).append(" \">")
                    .append(lauf(ergebnis, "")).append("</w:fldSimple></w:p>");
            return this;
        }

        /** Inhaltssteuerelement (Textfeld) mit Text, Marke ({@code w:tag}) und Titel ({@code w:alias}). */
        public Docx inhaltssteuerelement(String text, String tag, String alias) {
            body.append("<w:sdt><w:sdtPr><w:alias w:val=\"").append(x(alias)).append("\"/><w:tag w:val=\"")
                    .append(x(tag)).append("\"/><w:id w:val=\"").append(1000 + absatzNr).append("\"/><w:text/>"
                            + "</w:sdtPr><w:sdtContent>").append(absatzKopf()).append(lauf(text, ""))
                    .append("</w:p></w:sdtContent></w:sdt>");
            return this;
        }

        /** Absatz mit einem Lesezeichen um den Text. */
        public Docx lesezeichen(String name, String text) {
            body.append(absatzKopf()).append("<w:bookmarkStart w:id=\"").append(absatzNr).append("\" w:name=\"")
                    .append(x(name)).append("\"/>").append(lauf(text, "")).append("<w:bookmarkEnd w:id=\"")
                    .append(absatzNr).append("\"/></w:p>");
            return this;
        }

        /** Textfeld (DrawingML mit VML-Ersatz; der Text steht zweimal im Teil). */
        public Docx textfeld(String text) {
            String inhalt = "<w:txbxContent>" + absatzKopf() + lauf(text, "") + "</w:p></w:txbxContent>";
            body.append(absatzKopf()).append("<w:r><mc:AlternateContent><mc:Choice Requires=\"wps\"><w:drawing>"
                    + "<wp:inline distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\"><wp:extent cx=\"1800000\" "
                    + "cy=\"600000\"/><wp:docPr id=\"11\" name=\"Textfeld 11\"/><a:graphic><a:graphicData "
                    + "uri=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\"><wps:wsp>"
                    + "<wps:cNvSpPr txBox=\"1\"/><wps:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"1800000\" "
                    + "cy=\"600000\"/></a:xfrm></wps:spPr><wps:txbx>").append(inhalt).append("</wps:txbx>"
                    + "</wps:wsp></a:graphicData></a:graphic></wp:inline></w:drawing></mc:Choice><mc:Fallback>"
                    + "<w:pict><v:shape id=\"Textfeld11\" type=\"#_x0000_t202\"><v:textbox>").append(inhalt)
                    .append("</v:textbox></v:shape></w:pict></mc:Fallback></mc:AlternateContent></w:r></w:p>");
            return this;
        }

        /** Form ohne Bild mit Alt-Text ({@code descr}). */
        public Docx formMitAltText(String altText) {
            body.append(absatzKopf()).append("<w:r><w:drawing><wp:inline distT=\"0\" distB=\"0\" distL=\"0\" "
                    + "distR=\"0\"><wp:extent cx=\"900000\" cy=\"300000\"/><wp:docPr id=\"12\" name=\"Form 12\" "
                    + "descr=\"").append(x(altText)).append("\"/><a:graphic><a:graphicData "
                    + "uri=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\"><wps:wsp>"
                    + "<wps:cNvSpPr/><wps:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"900000\" cy=\"300000\"/>"
                    + "</a:xfrm></wps:spPr></wps:wsp></a:graphicData></a:graphic></wp:inline></w:drawing></w:r>"
                    + "</w:p>");
            return this;
        }

        /** Verweis auf eine angehaengte Vorlage (externe Beziehung der Einstellungen). */
        public Docx vorlage(String ziel) {
            settingsRelId = beziehung("word/settings.xml", REL + "attachedTemplate", ziel, true);
            settingsExtra = "<w:attachedTemplate r:id=\"" + settingsRelId + "\"/>";
            return this;
        }

        /** Abschnittseigenschaften ergaenzen (roh). */
        public Docx abschnitt(String xml) {
            sectExtra = xml;
            return this;
        }

        /** Absatz im Haupttext mit eingefuegtem und geloeschtem Text der Aenderungsverfolgung. */
        public Docx aenderungen(String eingefuegt, String geloescht, String autor) {
            body.append(absatzKopf()).append("<w:ins w:id=\"901\" w:author=\"").append(x(autor))
                    .append("\" w:date=\"2026-01-02T12:00:00Z\">").append(lauf(eingefuegt, ""))
                    .append("</w:ins><w:del w:id=\"902\" w:author=\"").append(x(autor))
                    .append("\" w:date=\"2026-01-02T12:00:00Z\"><w:r><w:delText>").append(x(geloescht))
                    .append("</w:delText></w:r></w:del></w:p>");
            return this;
        }

        /** Kommentar samt Verankerung im Text. */
        public Docx kommentar(String absatzText, String kommentarText, String autor) {
            teil("word/comments.xml", XML_KOPF + "<w:comments " + NS + "><w:comment w:id=\"0\" w:author=\""
                    + x(autor) + "\" w:date=\"2026-01-02T12:00:00Z\" w:initials=\"XY\"><w:p>" + lauf(kommentarText, "")
                    + "</w:p></w:comment></w:comments>", WP + "comments+xml");
            beziehung("word/document.xml", REL + "comments", "comments.xml", false);
            body.append(absatzKopf()).append("<w:commentRangeStart w:id=\"0\"/>").append(lauf(absatzText, ""))
                    .append("<w:commentRangeEnd w:id=\"0\"/><w:r><w:commentReference w:id=\"0\"/></w:r></w:p>");
            return this;
        }

        /** Ohne die Standard-Eigenschaftsteile bauen (Teile docProps entfallen). */
        public Docx ohneEigenschaftsteile() {
            metadatenEigenschaften = false;
            return this;
        }

        private String teilXml(String wurzel, String inneres) {
            return XML_KOPF + "<w:" + wurzel + " " + NS + ">" + inneres + "</w:" + wurzel + ">";
        }

        private String kopfFussXml(String wurzel, String text) {
            String[] teile = text.split("\u0001", -1);
            StringBuilder b = new StringBuilder("<w:p><w:pPr><w:pStyle w:val=\""
                    + (wurzel.equals("hdr") ? "Header" : "Footer") + "\"/></w:pPr>");
            b.append(lauf(teile[0], ""));
            if (teile.length > 1) {
                b.append(feldXml(teile[1], "1"));
            }
            return teilXml(wurzel, b.append("</w:p>").toString());
        }

        /** Das fertige Archiv. */
        public byte[] bytes() {
            StringBuilder sect = new StringBuilder("<w:sectPr>");
            int nr = 0;
            for (Map.Entry<String, String> e : kopfIds.entrySet()) {
                nr++;
                String name = "word/header" + nr + ".xml";
                teil(name, kopfFussXml("hdr", e.getValue()), WP + "header+xml");
                String id = beziehung("word/document.xml", REL + "header", "header" + nr + ".xml", false);
                sect.append("<w:headerReference w:type=\"").append(e.getKey()).append("\" r:id=\"").append(id)
                        .append("\"/>");
            }
            nr = 0;
            for (Map.Entry<String, String> e : fussIds.entrySet()) {
                nr++;
                String name = "word/footer" + nr + ".xml";
                teil(name, kopfFussXml("ftr", e.getValue()), WP + "footer+xml");
                String id = beziehung("word/document.xml", REL + "footer", "footer" + nr + ".xml", false);
                sect.append("<w:footerReference w:type=\"").append(e.getKey()).append("\" r:id=\"").append(id)
                        .append("\"/>");
            }
            sect.append("<w:pgSz w:w=\"11906\" w:h=\"16838\"/><w:pgMar w:top=\"1417\" w:right=\"1417\" "
                    + "w:bottom=\"1134\" w:left=\"1417\" w:header=\"708\" w:footer=\"708\" w:gutter=\"0\"/>");
            if (ersteSeite) {
                sect.append("<w:titlePg/>");
            }
            sect.append(sectExtra).append("</w:sectPr>");

            teil("word/document.xml", teilXml("document", "<w:body>" + body + sect + "</w:body>"), CT_DOCX);
            teil("word/styles.xml", XML_KOPF + STYLES, WP + "styles+xml");
            teil("word/settings.xml", teilXml("settings", (geradeUngerade ? "<w:evenAndOddHeaders/>" : "")
                    + settingsExtra + "<w:defaultTabStop w:val=\"708\"/><w:compat><w:compatSetting "
                    + "w:name=\"compatibilityMode\" w:uri=\"http://schemas.microsoft.com/office/word\" "
                    + "w:val=\"15\"/></w:compat>"), WP + "settings+xml");
            teil("word/webSettings.xml", teilXml("webSettings", "<w:optimizeForBrowser/>"), WP + "webSettings+xml");
            teil("word/fontTable.xml", teilXml("fonts", "<w:font w:name=\"Calibri\"><w:panose1 "
                    + "w:val=\"020F0502020204030204\"/><w:charset w:val=\"00\"/><w:family w:val=\"swiss\"/>"
                    + "<w:pitch w:val=\"variable\"/></w:font>"), WP + "fontTable+xml");
            teil("word/numbering.xml", teilXml("numbering", "<w:abstractNum w:abstractNumId=\"0\"><w:lvl "
                    + "w:ilvl=\"0\"><w:start w:val=\"1\"/><w:numFmt w:val=\"bullet\"/><w:lvlText w:val=\"-\"/>"
                    + "</w:lvl></w:abstractNum><w:num w:numId=\"1\"><w:abstractNumId w:val=\"0\"/></w:num>"),
                    WP + "numbering+xml");
            teil("word/theme/theme1.xml", XML_KOPF + THEME, "application/vnd.openxmlformats-officedocument.theme+xml");
            if (!fussnoten.isEmpty()) {
                teil("word/footnotes.xml", notenXml("footnotes", "footnote", "FootnoteText", "FootnoteReference",
                        "footnoteRef", fussnoten), WP + "footnotes+xml");
                beziehung("word/document.xml", REL + "footnotes", "footnotes.xml", false);
            }
            if (!endnoten.isEmpty()) {
                teil("word/endnotes.xml", notenXml("endnotes", "endnote", "EndnoteText", "EndnoteReference",
                        "endnoteRef", endnoten), WP + "endnotes+xml");
                beziehung("word/document.xml", REL + "endnotes", "endnotes.xml", false);
            }
            for (String[] r : new String[][] {{"styles", "styles.xml"}, {"settings", "settings.xml"},
                {"webSettings", "webSettings.xml"}, {"fontTable", "fontTable.xml"}, {"numbering", "numbering.xml"},
                {"theme", "theme/theme1.xml"}}) {
                beziehung("word/document.xml", REL + r[0], r[1], false);
            }
            beziehung("", REL + "officeDocument", "word/document.xml", false);
            if (metadatenEigenschaften) {
                beziehung("", PKG_REL + "metadata/core-properties", "docProps/core.xml", false);
                beziehung("", REL + "extended-properties", "docProps/app.xml", false);
                teil("docProps/core.xml", kernXml(),
                        "application/vnd.openxmlformats-package.core-properties+xml");
                teil("docProps/app.xml", appXml("Microsoft Office Word",
                        "<Pages>1</Pages><Words>1</Words>"),
                        "application/vnd.openxmlformats-officedocument.extended-properties+xml");
                if (!eigene.isEmpty()) {
                    beziehung("", REL + "custom-properties", "docProps/custom.xml", false);
                    teil("docProps/custom.xml", customXml(),
                            "application/vnd.openxmlformats-officedocument.custom-properties+xml");
                }
            }
            defaults.putIfAbsent("rels", "application/vnd.openxmlformats-package.relationships+xml");
            defaults.putIfAbsent("xml", "application/xml");
            return archiv();
        }

        private String notenXml(String wurzel, String note, String stil, String refStil, String refElement,
                List<String> texte) {
            StringBuilder b = new StringBuilder();
            b.append("<w:").append(note).append(" w:type=\"separator\" w:id=\"-1\"><w:p><w:r><w:separator/></w:r>"
                    + "</w:p></w:").append(note).append(">");
            b.append("<w:").append(note).append(" w:type=\"continuationSeparator\" w:id=\"0\"><w:p><w:r>"
                    + "<w:continuationSeparator/></w:r></w:p></w:").append(note).append(">");
            for (int i = 0; i < texte.size(); i++) {
                b.append("<w:").append(note).append(" w:id=\"").append(i + 1).append("\"><w:p><w:pPr><w:pStyle "
                        + "w:val=\"").append(stil).append("\"/></w:pPr><w:r><w:rPr><w:rStyle w:val=\"")
                        .append(refStil).append("\"/></w:rPr><w:").append(refElement).append("/></w:r>")
                        .append(lauf(" " + texte.get(i), "")).append("</w:p></w:").append(note).append(">");
            }
            return teilXml(wurzel, b.toString());
        }

        private static final String STYLES = "<w:styles xmlns:w=\"" + W + "\"><w:docDefaults><w:rPrDefault><w:rPr>"
                + "<w:rFonts w:asciiTheme=\"minorHAnsi\" w:hAnsiTheme=\"minorHAnsi\"/><w:sz w:val=\"22\"/>"
                + "<w:lang w:val=\"de-DE\"/></w:rPr></w:rPrDefault><w:pPrDefault><w:pPr><w:spacing w:after=\"160\" "
                + "w:line=\"259\" w:lineRule=\"auto\"/></w:pPr></w:pPrDefault></w:docDefaults>"
                + "<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Standard\"><w:name w:val=\"Normal\"/>"
                + "<w:qFormat/></w:style><w:style w:type=\"paragraph\" w:styleId=\"Header\"><w:name "
                + "w:val=\"header\"/><w:basedOn w:val=\"Standard\"/></w:style><w:style w:type=\"paragraph\" "
                + "w:styleId=\"Footer\"><w:name w:val=\"footer\"/><w:basedOn w:val=\"Standard\"/></w:style>"
                + "<w:style w:type=\"paragraph\" w:styleId=\"FootnoteText\"><w:name w:val=\"footnote text\"/>"
                + "<w:basedOn w:val=\"Standard\"/></w:style><w:style w:type=\"character\" "
                + "w:styleId=\"FootnoteReference\"><w:name w:val=\"footnote reference\"/><w:rPr><w:vertAlign "
                + "w:val=\"superscript\"/></w:rPr></w:style><w:style w:type=\"paragraph\" "
                + "w:styleId=\"EndnoteText\"><w:name w:val=\"endnote text\"/><w:basedOn w:val=\"Standard\"/>"
                + "</w:style><w:style w:type=\"character\" w:styleId=\"EndnoteReference\"><w:name "
                + "w:val=\"endnote reference\"/><w:rPr><w:vertAlign w:val=\"superscript\"/></w:rPr></w:style>"
                + "<w:style w:type=\"character\" w:styleId=\"Hyperlink\"><w:name w:val=\"Hyperlink\"/><w:rPr>"
                + "<w:color w:val=\"0563C1\"/><w:u w:val=\"single\"/></w:rPr></w:style><w:style w:type=\"table\" "
                + "w:styleId=\"TableGrid\"><w:name w:val=\"Table Grid\"/><w:tblPr><w:tblBorders><w:top "
                + "w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"auto\"/></w:tblBorders></w:tblPr></w:style>"
                + "</w:styles>";
    }

    private static final String THEME = "<a:theme xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" "
            + "name=\"Office\"><a:themeElements><a:clrScheme name=\"Office\"><a:dk1><a:sysClr val=\"windowText\" "
            + "lastClr=\"000000\"/></a:dk1><a:lt1><a:sysClr val=\"window\" lastClr=\"FFFFFF\"/></a:lt1><a:dk2>"
            + "<a:srgbClr val=\"44546A\"/></a:dk2><a:lt2><a:srgbClr val=\"E7E6E6\"/></a:lt2><a:accent1>"
            + "<a:srgbClr val=\"4472C4\"/></a:accent1></a:clrScheme><a:fontScheme name=\"Office\"><a:majorFont>"
            + "<a:latin typeface=\"Calibri Light\"/></a:majorFont><a:minorFont><a:latin typeface=\"Calibri\"/>"
            + "</a:minorFont></a:fontScheme><a:fmtScheme name=\"Office\"><a:fillStyleLst><a:solidFill>"
            + "<a:schemeClr val=\"phClr\"/></a:solidFill></a:fillStyleLst></a:fmtScheme></a:themeElements></a:theme>";

    // ================================================================== Excel

    /** Ein Blatt der Arbeitsmappe. */
    public static final class Blatt {
        final String name;
        String zustand;
        final TreeMap<Integer, List<String>> zeilen = new TreeMap<>();
        final List<Integer> ausgeblendeteZeilen = new ArrayList<>();
        final List<Integer> ausgeblendeteSpalten = new ArrayList<>();
        final List<String> hyperlinks = new ArrayList<>();
        final List<String[]> hyperlinkZiele = new ArrayList<>();
        String datenpruefung = "";
        String kopfFuss = "";
        String zusatzNachDaten = "";
        boolean mitZeichnung;

        Blatt(String name) {
            this.name = name;
        }

        /** Setzt den Zustand ({@code hidden} oder {@code veryHidden}). */
        public Blatt zustand(String zustand) {
            this.zustand = zustand;
            return this;
        }

        private static int zeileVon(String ref) {
            int i = 0;
            while (!Character.isDigit(ref.charAt(i))) {
                i++;
            }
            return Integer.parseInt(ref.substring(i));
        }

        private Blatt zelle(String ref, String xml) {
            zeilen.computeIfAbsent(zeileVon(ref), k -> new ArrayList<>()).add(xml);
            return this;
        }

        /** Zelle mit einer gemeinsamen Zeichenfolge (Index in der Tabelle der Mappe). */
        public Blatt zelleText(String ref, int index) {
            return zelle(ref, "<c r=\"" + ref + "\" t=\"s\"><v>" + index + "</v></c>");
        }

        /** Zelle mit Inline-Text. */
        public Blatt zelleInline(String ref, String text) {
            return zelle(ref, "<c r=\"" + ref + "\" t=\"inlineStr\"><is><t>" + x(text) + "</t></is></c>");
        }

        /** Zelle mit Text-Ergebnis ({@code t="str"}). */
        public Blatt zelleErgebnis(String ref, String text) {
            return zelle(ref, "<c r=\"" + ref + "\" t=\"str\"><v>" + x(text) + "</v></c>");
        }

        /** Zahlenzelle (wird nie geprueft). */
        public Blatt zelleZahl(String ref, String zahl) {
            return zelle(ref, "<c r=\"" + ref + "\" s=\"1\"><v>" + zahl + "</v></c>");
        }

        /** Zelle mit Formel (das Produkt lehnt die Datei ab). */
        public Blatt zelleFormel(String ref, String formel, String ergebnis) {
            return zelle(ref, "<c r=\"" + ref + "\"><f>" + x(formel) + "</f><v>" + ergebnis + "</v></c>");
        }

        /** Blendet eine Zeile aus. */
        public Blatt zeileAusgeblendet(int nr) {
            ausgeblendeteZeilen.add(nr);
            return this;
        }

        /** Blendet eine Spalte aus (1 = A). */
        public Blatt spalteAusgeblendet(int nr) {
            ausgeblendeteSpalten.add(nr);
            return this;
        }

        /** Datenpruefung mit Liste. */
        public Blatt datenpruefliste(String ref, String liste) {
            datenpruefung = "<dataValidations count=\"1\"><dataValidation type=\"list\" allowBlank=\"1\" "
                    + "showInputMessage=\"1\" showErrorMessage=\"1\" sqref=\"" + ref + "\"><formula1>\"" + x(liste)
                    + "\"</formula1></dataValidation></dataValidations>";
            return this;
        }

        /** Kopf- und Fusszeile der Druckansicht. */
        public Blatt druckkopf(String kopf, String fuss) {
            kopfFuss = "<headerFooter><oddHeader>&amp;L" + x(kopf) + "</oddHeader><oddFooter>&amp;R" + x(fuss)
                    + "</oddFooter></headerFooter>";
            return this;
        }

        /** Hyperlink einer Zelle (externes Ziel). */
        public Blatt hyperlink(String ref, String ziel) {
            hyperlinks.add(ref);
            hyperlinkZiele.add(new String[] {ref, ziel});
            return this;
        }
    }

    /** Baut eine {@code .xlsx}. */
    public static final class Xlsx extends Paket<Xlsx> {

        private final List<String> gemeinsam = new ArrayList<>();
        private int verweise;
        private final List<Blatt> blaetter = new ArrayList<>();
        private final List<String[]> definierteNamen = new ArrayList<>();
        private boolean mitEigenschaften = true;

        @Override
        Xlsx selbst() {
            return this;
        }

        /** Neue gemeinsame Zeichenfolge aus einem Lauf; liefert den Index. */
        public int gemeinsam(String text) {
            gemeinsam.add("<si><t" + (text.startsWith(" ") || text.endsWith(" ") ? " xml:space=\"preserve\"" : "")
                    + ">" + x(text) + "</t></si>");
            return gemeinsam.size() - 1;
        }

        /** Neue gemeinsame Zeichenfolge aus mehreren formatierten Laeufen. */
        public int gemeinsamGeteilt(String... laeufe) {
            StringBuilder b = new StringBuilder("<si>");
            for (int i = 0; i < laeufe.length; i++) {
                b.append("<r><rPr>").append(i % 2 == 0 ? "<b/>" : "<i/>").append("<sz val=\"11\"/></rPr><t>")
                        .append(x(laeufe[i])).append("</t></r>");
            }
            gemeinsam.add(b.append("</si>").toString());
            return gemeinsam.size() - 1;
        }

        /** Neues Blatt. */
        public Blatt blatt(String name) {
            Blatt b = new Blatt(name);
            blaetter.add(b);
            return b;
        }

        /** Merkt, dass eine Zelle auf eine gemeinsame Zeichenfolge zeigt (fuer {@code count}). */
        public Xlsx zaehleVerweis() {
            verweise++;
            return this;
        }

        /** Definierter Name mit Wert. */
        public Xlsx definierterName(String name, String wert) {
            definierteNamen.add(new String[] {name, wert});
            return this;
        }

        /** Ohne die Standard-Eigenschaftsteile bauen. */
        public Xlsx ohneEigenschaftsteile() {
            mitEigenschaften = false;
            return this;
        }

        private static String blattXml(Blatt b, String relHyperlinkIds) {
            StringBuilder s = new StringBuilder(XML_KOPF);
            s.append("<worksheet xmlns=\"").append(S).append("\" xmlns:r=\"")
                    .append(REL, 0, REL.length() - 1).append("\"><dimension ref=\"A1\"/><sheetViews><sheetView "
                    + "workbookViewId=\"0\"/></sheetViews><sheetFormatPr defaultRowHeight=\"15\"/>");
            if (!b.ausgeblendeteSpalten.isEmpty()) {
                s.append("<cols>");
                for (int c : b.ausgeblendeteSpalten) {
                    s.append("<col min=\"").append(c).append("\" max=\"").append(c)
                            .append("\" width=\"9\" hidden=\"1\" customWidth=\"1\"/>");
                }
                s.append("</cols>");
            }
            s.append("<sheetData>");
            for (Map.Entry<Integer, List<String>> z : b.zeilen.entrySet()) {
                s.append("<row r=\"").append(z.getKey()).append('"');
                if (b.ausgeblendeteZeilen.contains(z.getKey())) {
                    s.append(" hidden=\"1\"");
                }
                s.append(" spans=\"1:").append(z.getValue().size()).append("\">");
                z.getValue().forEach(s::append);
                s.append("</row>");
            }
            for (int nr : b.ausgeblendeteZeilen) {
                if (!b.zeilen.containsKey(nr)) {
                    throw new IllegalStateException("ausgeblendete Zeile ohne Inhalt");
                }
            }
            s.append("</sheetData>").append(b.datenpruefung);
            if (!b.hyperlinks.isEmpty()) {
                s.append("<hyperlinks>");
                String[] ids = relHyperlinkIds.split(",");
                for (int i = 0; i < b.hyperlinks.size(); i++) {
                    s.append("<hyperlink ref=\"").append(b.hyperlinks.get(i)).append("\" r:id=\"").append(ids[i])
                            .append("\"/>");
                }
                s.append("</hyperlinks>");
            }
            s.append("<pageMargins left=\"0.7\" right=\"0.7\" top=\"0.75\" bottom=\"0.75\" header=\"0.3\" "
                    + "footer=\"0.3\"/>").append(b.kopfFuss).append(b.zusatzNachDaten).append("</worksheet>");
            return s.toString();
        }

        /** Das fertige Archiv. */
        public byte[] bytes() {
            if (blaetter.isEmpty()) {
                blatt("Tabelle1");
            }
            StringBuilder mappe = new StringBuilder(XML_KOPF);
            mappe.append("<workbook xmlns=\"").append(S).append("\" xmlns:r=\"").append(REL, 0, REL.length() - 1)
                    .append("\"><bookViews><workbookView/></bookViews><sheets>");
            for (int i = 0; i < blaetter.size(); i++) {
                Blatt b = blaetter.get(i);
                String quelle = "xl/worksheets/sheet" + (i + 1) + ".xml";
                List<String> hl = new ArrayList<>();
                for (String[] h : b.hyperlinkZiele) {
                    hl.add(beziehung(quelle, REL + "hyperlink", h[1], true));
                }
                teil(quelle, blattXml(b, String.join(",", hl)), SP + "worksheet+xml");
                String id = beziehung("xl/workbook.xml", REL + "worksheet", "worksheets/sheet" + (i + 1) + ".xml",
                        false);
                mappe.append("<sheet name=\"").append(x(b.name)).append("\" sheetId=\"").append(i + 1).append('"');
                if (b.zustand != null) {
                    mappe.append(" state=\"").append(b.zustand).append('"');
                }
                mappe.append(" r:id=\"").append(id).append("\"/>");
            }
            mappe.append("</sheets>");
            if (!definierteNamen.isEmpty()) {
                mappe.append("<definedNames>");
                for (String[] n : definierteNamen) {
                    mappe.append("<definedName name=\"").append(x(n[0])).append("\">").append(x(n[1]))
                            .append("</definedName>");
                }
                mappe.append("</definedNames>");
            }
            mappe.append("</workbook>");
            teil("xl/workbook.xml", mappe.toString(), CT_XLSX);

            StringBuilder sst = new StringBuilder(XML_KOPF);
            sst.append("<sst xmlns=\"").append(S).append("\" count=\"").append(verweise).append("\" uniqueCount=\"")
                    .append(gemeinsam.size()).append("\">");
            gemeinsam.forEach(sst::append);
            teil("xl/sharedStrings.xml", sst.append("</sst>").toString(), SP + "sharedStrings+xml");
            beziehung("xl/workbook.xml", REL + "sharedStrings", "sharedStrings.xml", false);
            teil("xl/styles.xml", XML_KOPF + "<styleSheet xmlns=\"" + S + "\"><fonts count=\"1\"><font><sz val=\"11\"/>"
                    + "<name val=\"Calibri\"/></font></fonts><fills count=\"1\"><fill><patternFill "
                    + "patternType=\"none\"/></fill></fills><borders count=\"1\"><border><left/><right/><top/>"
                    + "<bottom/><diagonal/></border></borders><cellStyleXfs count=\"1\"><xf numFmtId=\"0\" "
                    + "fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs><cellXfs count=\"2\"><xf "
                    + "numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/><xf numFmtId=\"2\" "
                    + "fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/></cellXfs></styleSheet>",
                    SP + "styles+xml");
            beziehung("xl/workbook.xml", REL + "styles", "styles.xml", false);
            teil("xl/theme/theme1.xml", XML_KOPF + THEME, "application/vnd.openxmlformats-officedocument.theme+xml");
            beziehung("xl/workbook.xml", REL + "theme", "theme/theme1.xml", false);
            beziehung("", REL + "officeDocument", "xl/workbook.xml", false);
            if (mitEigenschaften) {
                beziehung("", PKG_REL + "metadata/core-properties", "docProps/core.xml", false);
                beziehung("", REL + "extended-properties", "docProps/app.xml", false);
                teil("docProps/core.xml", kernXml(),
                        "application/vnd.openxmlformats-package.core-properties+xml");
                StringBuilder titel = new StringBuilder("<HeadingPairs><vt:vector size=\"2\" baseType=\"variant\">"
                        + "<vt:variant><vt:lpstr>Arbeitsblätter</vt:lpstr></vt:variant><vt:variant><vt:i4>")
                        .append(blaetter.size()).append("</vt:i4></vt:variant></vt:vector></HeadingPairs>"
                        + "<TitlesOfParts><vt:vector size=\"").append(blaetter.size())
                        .append("\" baseType=\"lpstr\">");
                blaetter.forEach(b -> titel.append("<vt:lpstr>").append(x(b.name)).append("</vt:lpstr>"));
                titel.append("</vt:vector></TitlesOfParts>");
                teil("docProps/app.xml", appXml("Microsoft Excel", titel.toString()),
                        "application/vnd.openxmlformats-officedocument.extended-properties+xml");
                if (!eigene.isEmpty()) {
                    beziehung("", REL + "custom-properties", "docProps/custom.xml", false);
                    teil("docProps/custom.xml", customXml(),
                            "application/vnd.openxmlformats-officedocument.custom-properties+xml");
                }
            }
            defaults.putIfAbsent("rels", "application/vnd.openxmlformats-package.relationships+xml");
            defaults.putIfAbsent("xml", "application/xml");
            return archiv();
        }
    }

    /** Hilfsmethode fuer Tests: Archiv aus Name-Inhalt-Paaren (UTF-8). */
    public static byte[] ausPaaren(String... nameInhalt) {
        List<Teil> teile = new ArrayList<>();
        for (int i = 0; i < nameInhalt.length; i += 2) {
            teile.add(new Teil(nameInhalt[i], utf8(nameInhalt[i + 1])));
        }
        return zip(teile);
    }
}
