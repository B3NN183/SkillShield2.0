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
 * Lauf, dazu ein paar Sonderformen (mehrere Laeufe, Tabulator, Kommentaranker, Lesezeichen, Eigenschaften). Das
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
