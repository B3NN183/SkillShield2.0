package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.xml.sax.SAXException;

/**
 * Gemeinsame Hilfen der Tests fuer ZIP, XML und Pakete (datei-import-stufe1 T-4): Pruefung, dass eine Ablehnung
 * nichts von einer Marke traegt (Meldung, Text, Ursache, unterdrueckte Ausnahmen, Stapel), Vergleich zweier XML-Baeume
 * mit dem JDK-DOM (nur im Test), Umrechnung der Grund-Kennungen {@code M-n}. Alle Daten sind erfunden.
 */
final class OfficeTestHilfe {

    private OfficeTestHilfe() {
    }

    /** {@code "M-11"} wird zu {@link Ablehnung#ARCHIVAUFBAU}. */
    static Ablehnung grund(String mNummer) {
        return Ablehnung.values()[Integer.parseInt(mNummer.substring(2)) - 1];
    }

    /** Die Ablehnung eines Aufrufs; schlaegt fehl, wenn nichts abgelehnt wird. */
    static DateiAbgelehnt abgelehnt(Aufruf aufruf) {
        try {
            aufruf.lauf();
        } catch (DateiAbgelehnt e) {
            return e;
        } catch (Exception e) {
            throw new AssertionError("Unerwartete Ausnahme " + e.getClass().getName(), e);
        }
        throw new AssertionError("Es wurde nicht abgelehnt");
    }

    /** Die Ablehnung eines Aufrufs oder {@code null}, wenn er gelingt. */
    static DateiAbgelehnt abgelehntOderNull(Aufruf aufruf) {
        try {
            aufruf.lauf();
            return null;
        } catch (DateiAbgelehnt e) {
            return e;
        } catch (Exception e) {
            throw new AssertionError("Unerwartete Ausnahme " + e.getClass().getName(), e);
        }
    }

    /** Ein Aufruf, der abgelehnt werden kann. */
    @FunctionalInterface
    interface Aufruf {
        void lauf() throws Exception;
    }

    /** D-27: keine Ursache, keine unterdrueckten Ausnahmen, Text nur der Name des Werts, keine Marke irgendwo. */
    static void ohneSpur(DateiAbgelehnt e, String... marken) {
        assertNull(e.getCause(), "keine Ursache");
        assertEquals(0, e.getSuppressed().length, "keine unterdrueckten Ausnahmen");
        assertEquals(e.grund().name(), e.getMessage());
        assertEquals(e.grund().name(), e.getLocalizedMessage());
        StringWriter stapel = new StringWriter();
        e.printStackTrace(new PrintWriter(stapel));
        String alles = e.getMessage() + "|" + e + "|" + stapel;
        assertNotNull(alles);
        for (String marke : marken) {
            assertFalse(alles.contains(marke), "Marke nicht in der Ausnahme");
        }
    }

    /** Parst mit dem JDK-DOM (nur Testcode, ohne DOCTYPE) und liefert die kanonische Form des Baums. */
    static String kanon(byte[] xml) {
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(true);
            f.setCoalescing(true);
            f.setExpandEntityReferences(false);
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            DocumentBuilder b = f.newDocumentBuilder();
            Document d = b.parse(new ByteArrayInputStream(xml));
            d.normalizeDocument();
            StringBuilder sb = new StringBuilder();
            kind(d, sb);
            return sb.toString();
        } catch (ParserConfigurationException | SAXException | IOException e) {
            throw new AssertionError("Test-XML nicht lesbar", e);
        }
    }

    private static void kind(Node n, StringBuilder sb) {
        switch (n.getNodeType()) {
            case Node.ELEMENT_NODE -> {
                sb.append('<').append(n.getNamespaceURI()).append('|').append(n.getLocalName()).append('|')
                        .append(n.getPrefix());
                NamedNodeMap attribute = n.getAttributes();
                List<Attr> liste = new ArrayList<>();
                for (int i = 0; i < attribute.getLength(); i++) {
                    liste.add((Attr) attribute.item(i));
                }
                liste.sort(Comparator.comparing((Attr a) -> a.getName()));
                for (Attr a : liste) {
                    sb.append(' ').append(a.getNamespaceURI()).append('|').append(a.getName()).append('=')
                            .append(a.getValue().replace("\"", "\\\""));
                }
                sb.append('>');
                for (Node k = n.getFirstChild(); k != null; k = k.getNextSibling()) {
                    kind(k, sb);
                }
                sb.append("</>");
            }
            case Node.TEXT_NODE, Node.CDATA_SECTION_NODE -> sb.append("T[").append(n.getNodeValue()).append(']');
            case Node.COMMENT_NODE -> sb.append("C[").append(n.getNodeValue()).append(']');
            case Node.PROCESSING_INSTRUCTION_NODE -> sb.append("P[").append(n.getNodeName()).append(' ')
                    .append(n.getNodeValue()).append(']');
            case Node.DOCUMENT_NODE -> {
                for (Node k = n.getFirstChild(); k != null; k = k.getNextSibling()) {
                    kind(k, sb);
                }
            }
            default -> sb.append("?").append(n.getNodeType());
        }
    }

    /** Ob die Bytefolge die Zeichenfolge in UTF-8, UTF-16 LE oder UTF-16 BE enthaelt. */
    static boolean enthaelt(byte[] daten, String text) {
        for (java.nio.charset.Charset cs : List.of(StandardCharsets.UTF_8, StandardCharsets.UTF_16LE,
                StandardCharsets.UTF_16BE)) {
            if (indexOf(daten, text.getBytes(cs)) >= 0) {
                return true;
            }
        }
        return false;
    }

    static int indexOf(byte[] daten, byte[] muster) {
        outer:
        for (int i = 0; i + muster.length <= daten.length; i++) {
            for (int j = 0; j < muster.length; j++) {
                if (daten[i + j] != muster[j]) {
                    continue outer;
                }
            }
            return i;
        }
        return -1;
    }

    /** Eine Kopie mit einem geaenderten Byte. */
    static byte[] mit(byte[] daten, int pos, int wert) {
        byte[] k = Arrays.copyOf(daten, daten.length);
        k[pos] = (byte) wert;
        return k;
    }
}
