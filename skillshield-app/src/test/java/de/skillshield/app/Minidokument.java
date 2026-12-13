package de.skillshield.app;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Das kleinste gueltige Word-Dokument aus Zeichenketten (datei-import-stufe1 T-5, Plan Kap. 8): Absaetze mit einem
 * Lauf, dazu ein paar Sonderformen (mehrere Laeufe, Tabulator, Kommentaranker, Lesezeichen, Eigenschaften). Seit T-6
 * auch die kleinste gueltige Excel-Tabelle (Zellen aus Zeichenketten, Inline-Texte, Formel, Blattname, ausgeblendetes
 * Blatt, Eigenschaften). Das
 * Modul io hat kein Test-JAR; diese Klasse ist eine kleine Kopie fuer die Tests von ui, eine zweite gleicher Art
 * liegt im Modul app, und ein Test vergleicht beide Quelltexte zeilenweise (ausser der Paketzeile). Gebaut wird mit dem
 * JDK-{@code ZipOutputStream} und handgeschriebenem XML, nie mit Word, nie aus einer Ressource; alle Werte, die ein
 * Test einsetzt, sind erfunden. Nichts davon wird auf die Platte geschrieben.
 */
public final class Minidokument {

    private static final String KOPF = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n";
    private static final String W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
    private static final String REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";
    private static final String PAKET = "http://schemas.openxmlformats.org/package/2006/";
    private static final LocalDateTime ZEIT = LocalDateTime.of(2026, 1, 1, 12, 0, 0);

    private Minidokument() {
    }

    private static String x(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static String lauf(String text) {
        String preserve = text.startsWith(" ") || text.endsWith(" ") ? " xml:space=\"preserve\"" : "";
        return "<w:r><w:t" + preserve + ">" + x(text) + "</w:t></w:r>";
    }

    /** Ein Dokument mit einem Absatz je Zeichenkette. */
    public static byte[] docx(String... absaetze) {
        StringBuilder body = new StringBuilder();
        for (String a : absaetze) {
            body.append("<w:p>").append(lauf(a)).append("</w:p>");
        }
        return bauen(body.toString(), null);
    }

    /** Ein Dokument mit einem Absatz, dessen Text auf mehrere Laeufe verteilt ist. */
    public static byte[] docxLaeufe(String... laeufe) {
        StringBuilder body = new StringBuilder("<w:p>");
        for (String l : laeufe) {
            body.append(lauf(l));
        }
        return bauen(body.append("</w:p>").toString(), null);
    }

    /** Ein Dokument mit einem Absatz, in dem zwischen zwei Texten ein Tabulator (Trennstelle) steht. */
    public static byte[] docxMitTabulator(String vorher, String nachher) {
        return bauen("<w:p>" + lauf(vorher) + "<w:r><w:tab/></w:r>" + lauf(nachher) + "</w:p>", null);
    }

    /** Ein Dokument mit einem Kommentaranker (wird abgelehnt, M-13). */
    public static byte[] docxMitKommentaranker(String text) {
        return bauen("<w:p><w:r><w:commentReference w:id=\"0\"/></w:r>" + lauf(text) + "</w:p>", null);
    }

    /** Ein Dokument mit einem Lesezeichen, dessen Name ein Text ist (Rest, nicht Einheit). */
    public static byte[] docxMitLesezeichen(String name, String text) {
        return bauen("<w:p><w:bookmarkStart w:id=\"1\" w:name=\"" + x(name) + "\"/>" + lauf(text)
                + "<w:bookmarkEnd w:id=\"1\"/></w:p>", null);
    }

    /** Ein Dokument mit Absaetzen und dem Autor in den Kerneigenschaften (werden beim Speichern entfernt). */
    public static byte[] docxMitAutor(String autor, String... absaetze) {
        StringBuilder body = new StringBuilder();
        for (String a : absaetze) {
            body.append("<w:p>").append(lauf(a)).append("</w:p>");
        }
        return bauen(body.toString(), autor);
    }

    // ------------------------------------------------------------------ Excel (datei-import-stufe1 T-6)

    private static final String S = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    private static final String SP = "application/vnd.openxmlformats-officedocument.spreadsheetml.";

    /** Eine Tabelle mit einer gemeinsamen Zeichenfolge je Zeichenkette (Spalte A, eine Zeile je Zelle). */
    public static byte[] xlsx(String... zellen) {
        return bauenXlsx(zellen, null, null, null, null, false);
    }

    /** Wie {@link #xlsx}, mit dem Autor in den Kerneigenschaften (werden beim Speichern entfernt). */
    public static byte[] xlsxMitAutor(String autor, String... zellen) {
        return bauenXlsx(zellen, autor, null, null, null, false);
    }

    /** Eine Tabelle, deren Zellen Inline-Texte sind (Spalte A, eine Zeile je Zelle). */
    public static byte[] xlsxInline(String... zellen) {
        return bauenXlsx(zellen, null, null, null, null, true);
    }

    /** Eine Tabelle mit einer Formelzelle (wird abgelehnt, M-13). */
    public static byte[] xlsxMitFormel(String text) {
        return bauenXlsx(new String[] {text}, null, "1+1", null, null, false);
    }

    /** Eine Tabelle, deren Blattname ein Text ist (Rest, nicht Einheit). */
    public static byte[] xlsxMitBlattname(String blattname, String text) {
        return bauenXlsx(new String[] {text}, null, null, blattname, null, false);
    }

    /** Eine Tabelle mit einem zweiten, ausgeblendeten Blatt, das einen Text enthaelt. */
    public static byte[] xlsxMitAusgeblendetemBlatt(String sichtbar, String versteckt) {
        return bauenXlsx(new String[] {sichtbar}, null, null, null, versteckt, false);
    }

    // ------------------------------------------------------------------ Spurenprobe (datei-import-stufe1 T-7)

    private static final String MC = "http://schemas.openxmlformats.org/markup-compatibility/2006";
    private static final String PFAD_NS = "http://schemas.microsoft.com/office/spreadsheetml/2010/11/ac";

    /** Baut ein Archiv um: Ersetzungen {Teil, alt, neu} in bestehenden Teilen, dann neue Teile {Name, Inhalt}. */
    private static byte[] umbauen(byte[] archiv, String[][] ersetzungen, String[][] neueTeile) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (java.util.zip.ZipInputStream ein = new java.util.zip.ZipInputStream(
                new java.io.ByteArrayInputStream(archiv)); ZipOutputStream z = new ZipOutputStream(bytes)) {
            for (ZipEntry e = ein.getNextEntry(); e != null; e = ein.getNextEntry()) {
                String inhalt = new String(ein.readAllBytes(), StandardCharsets.UTF_8);
                for (String[] r : ersetzungen) {
                    if (r[0].equals(e.getName())) {
                        if (!inhalt.contains(r[1])) {
                            throw new IllegalStateException("Ersetzung ohne Treffer: " + r[0]);
                        }
                        inhalt = inhalt.replace(r[1], r[2]);
                    }
                }
                teil(z, e.getName(), inhalt);
            }
            for (String[] n : neueTeile) {
                teil(z, n[0], n[1]);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    /**
     * Eine Tabelle, deren Zelle, Hyperlink-Ziel und Pfadangabe der Arbeitsmappe (absPath) denselben erfundenen Wert
     * tragen; alle drei sind Einheiten und werden ersetzt.
     */
    public static byte[] xlsxMitZielUndPfad(String zelle, String linkZiel, String pfad) {
        return umbauen(xlsxInline(zelle), new String[][] {
            {"xl/worksheets/sheet1.xml", "</sheetData>", "</sheetData><hyperlinks><hyperlink xmlns:r=\"" + REL
                    + "\" ref=\"A1\" r:id=\"rId1\"/></hyperlinks>"},
            {"xl/workbook.xml", "<sheets>", "<mc:AlternateContent xmlns:mc=\"" + MC + "\"><mc:Choice Requires=\"x15\">"
                    + "<x15ac:absPath xmlns:x15ac=\"" + PFAD_NS + "\" url=\"" + x(pfad) + "\"/></mc:Choice>"
                    + "</mc:AlternateContent><sheets>"}}, new String[][] {
            {"xl/worksheets/_rels/sheet1.xml.rels", KOPF + "<Relationships xmlns=\"" + PAKET + "relationships\">"
                    + "<Relationship Id=\"rId1\" Type=\"" + REL + "/hyperlink\" Target=\"" + x(linkZiel)
                    + "\" TargetMode=\"External\"/></Relationships>"}});
    }

    /**
     * Eine Tabelle, deren Blattname, definierter Name und Kopfzeile der Druckansicht denselben erfundenen Wert tragen;
     * alle drei sind keine Einheiten (Rest), ein Fund dort sperrt das Speichern (M-14).
     */
    public static byte[] xlsxMitNamenImRest(String blattname, String definierterName, String druckkopf,
            String zelle) {
        return umbauen(xlsxMitBlattname(blattname, zelle), new String[][] {
            {"xl/worksheets/sheet1.xml", "</sheetData>", "</sheetData><headerFooter><oddHeader>" + x(druckkopf)
                    + "</oddHeader></headerFooter>"},
            {"xl/workbook.xml", "</sheets>", "</sheets><definedNames><definedName name=\"" + x(definierterName)
                    + "\">$A$1</definedName></definedNames>"}}, new String[0][]);
    }

    /** Ein Dokument mit Kopfzeile und Hyperlink (Text und Ziel): alle drei Werte sind Einheiten. */
    public static byte[] docxMitKopfzeileUndLink(String text, String kopf, String linkZiel) {
        return umbauen(docx(text), new String[][] {
            {"[Content_Types].xml", "</Types>", "<Override PartName=\"/word/header1.xml\" ContentType=\"application/"
                    + "vnd.openxmlformats-officedocument.wordprocessingml.header+xml\"/></Types>"},
            {"word/document.xml", "</w:body>", "<w:p><w:hyperlink r:id=\"rId2\"><w:r><w:t>Link</w:t></w:r>"
                    + "</w:hyperlink></w:p><w:sectPr><w:headerReference w:type=\"default\" r:id=\"rId1\"/>"
                    + "</w:sectPr></w:body>"}}, new String[][] {
            {"word/_rels/document.xml.rels", KOPF + "<Relationships xmlns=\"" + PAKET + "relationships\">"
                    + "<Relationship Id=\"rId1\" Type=\"" + REL + "/header\" Target=\"header1.xml\"/>"
                    + "<Relationship Id=\"rId2\" Type=\"" + REL + "/hyperlink\" Target=\"" + x(linkZiel)
                    + "\" TargetMode=\"External\"/></Relationships>"},
            {"word/header1.xml", KOPF + "<w:hdr xmlns:w=\"" + W + "\"><w:p>" + lauf(kopf) + "</w:p></w:hdr>"}});
    }

    private static byte[] bauenXlsx(String[] zellen, String autor, String formel, String blattname,
            String verstecktesBlatt, boolean inline) {
        StringBuilder zeilen = new StringBuilder();
        StringBuilder gemeinsam = new StringBuilder();
        for (int i = 0; i < zellen.length; i++) {
            String ref = "A" + (i + 1);
            if (inline) {
                zeilen.append("<row r=\"").append(i + 1).append("\"><c r=\"").append(ref)
                        .append("\" t=\"inlineStr\"><is><t>").append(x(zellen[i])).append("</t></is></c></row>");
            } else {
                zeilen.append("<row r=\"").append(i + 1).append("\"><c r=\"").append(ref).append("\" t=\"s\"><v>")
                        .append(i).append("</v></c></row>");
                gemeinsam.append("<si><t>").append(x(zellen[i])).append("</t></si>");
            }
        }
        if (formel != null) {
            zeilen.append("<row r=\"").append(zellen.length + 1).append("\"><c r=\"A").append(zellen.length + 1)
                    .append("\"><f>").append(x(formel)).append("</f><v>2</v></c></row>");
        }
        String name = blattname == null ? "Tabelle1" : blattname;
        String blatt = KOPF + "<worksheet xmlns=\"" + S + "\"><sheetData>" + zeilen + "</sheetData></worksheet>";
        String versteckt = verstecktesBlatt == null ? "" : KOPF + "<worksheet xmlns=\"" + S
                + "\"><sheetData><row r=\"1\"><c r=\"A1\" t=\"inlineStr\"><is><t>" + x(verstecktesBlatt)
                + "</t></is></c></row></sheetData></worksheet>";
        String mappe = KOPF + "<workbook xmlns=\"" + S + "\" xmlns:r=\"" + REL + "\"><sheets><sheet name=\""
                + x(name) + "\" sheetId=\"1\" r:id=\"rId1\"/>" + (verstecktesBlatt == null ? ""
                : "<sheet name=\"Intern\" sheetId=\"2\" state=\"hidden\" r:id=\"rId2\"/>") + "</sheets></workbook>";
        String mappeVerweise = KOPF + "<Relationships xmlns=\"" + PAKET + "relationships\"><Relationship Id=\"rId1\" "
                + "Type=\"" + REL + "/worksheet\" Target=\"worksheets/sheet1.xml\"/>"
                + (verstecktesBlatt == null ? "" : "<Relationship Id=\"rId2\" Type=\"" + REL
                        + "/worksheet\" Target=\"worksheets/sheet2.xml\"/>")
                + (gemeinsam.length() == 0 ? "" : "<Relationship Id=\"rId3\" Type=\"" + REL
                        + "/sharedStrings\" Target=\"sharedStrings.xml\"/>") + "</Relationships>";
        String typen = KOPF + "<Types xmlns=\"" + PAKET + "content-types\"><Default Extension=\"rels\" "
                + "ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Override "
                + "PartName=\"/xl/workbook.xml\" ContentType=\"" + SP + "sheet.main+xml\"/><Override "
                + "PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"" + SP + "worksheet+xml\"/>"
                + (verstecktesBlatt == null ? "" : "<Override PartName=\"/xl/worksheets/sheet2.xml\" ContentType=\""
                        + SP + "worksheet+xml\"/>")
                + (gemeinsam.length() == 0 ? "" : "<Override PartName=\"/xl/sharedStrings.xml\" ContentType=\"" + SP
                        + "sharedStrings+xml\"/>")
                + (autor == null ? "" : "<Override PartName=\"/docProps/core.xml\" ContentType=\"application/vnd."
                        + "openxmlformats-package.core-properties+xml\"/>") + "</Types>";
        String wurzel = KOPF + "<Relationships xmlns=\"" + PAKET + "relationships\"><Relationship Id=\"rId1\" "
                + "Type=\"" + REL + "/officeDocument\" Target=\"xl/workbook.xml\"/>"
                + (autor == null ? "" : "<Relationship Id=\"rId2\" Type=\"" + PAKET
                        + "relationships/metadata/core-properties\" Target=\"docProps/core.xml\"/>")
                + "</Relationships>";
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(bytes)) {
            teil(z, "[Content_Types].xml", typen);
            teil(z, "_rels/.rels", wurzel);
            teil(z, "xl/workbook.xml", mappe);
            teil(z, "xl/_rels/workbook.xml.rels", mappeVerweise);
            teil(z, "xl/worksheets/sheet1.xml", blatt);
            if (verstecktesBlatt != null) {
                teil(z, "xl/worksheets/sheet2.xml", versteckt);
            }
            if (gemeinsam.length() > 0) {
                teil(z, "xl/sharedStrings.xml", KOPF + "<sst xmlns=\"" + S + "\" count=\"" + zellen.length
                        + "\" uniqueCount=\"" + zellen.length + "\">" + gemeinsam + "</sst>");
            }
            if (autor != null) {
                teil(z, "docProps/core.xml", KOPF + "<cp:coreProperties xmlns:cp=\"" + PAKET
                        + "metadata/core-properties\" xmlns:dc=\"http://purl.org/dc/elements/1.1/\"><dc:creator>"
                        + x(autor) + "</dc:creator></cp:coreProperties>");
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    private static byte[] bauen(String body, String autor) {
        String typen = KOPF + "<Types xmlns=\"" + PAKET + "content-types\"><Default Extension=\"rels\" "
                + "ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Override "
                + "PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument."
                + "wordprocessingml.document.main+xml\"/>"
                + (autor == null ? "" : "<Override PartName=\"/docProps/core.xml\" ContentType=\"application/vnd."
                        + "openxmlformats-package.core-properties+xml\"/>") + "</Types>";
        String wurzel = KOPF + "<Relationships xmlns=\"" + PAKET + "relationships\"><Relationship Id=\"rId1\" "
                + "Type=\"" + REL + "/officeDocument\" Target=\"word/document.xml\"/>"
                + (autor == null ? "" : "<Relationship Id=\"rId2\" Type=\"" + PAKET
                        + "relationships/metadata/core-properties\" Target=\"docProps/core.xml\"/>")
                + "</Relationships>";
        String dokument = KOPF + "<w:document xmlns:w=\"" + W + "\" xmlns:r=\"" + REL + "\"><w:body>" + body
                + "</w:body></w:document>";
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(bytes)) {
            teil(z, "[Content_Types].xml", typen);
            teil(z, "_rels/.rels", wurzel);
            teil(z, "word/document.xml", dokument);
            if (autor != null) {
                teil(z, "docProps/core.xml", KOPF + "<cp:coreProperties xmlns:cp=\"" + PAKET
                        + "metadata/core-properties\" xmlns:dc=\"http://purl.org/dc/elements/1.1/\"><dc:creator>"
                        + x(autor) + "</dc:creator></cp:coreProperties>");
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    private static void teil(ZipOutputStream z, String name, String inhalt) throws IOException {
        ZipEntry e = new ZipEntry(name);
        e.setTimeLocal(ZEIT);
        z.putNextEntry(e);
        z.write(inhalt.getBytes(StandardCharsets.UTF_8));
        z.closeEntry();
    }
}
