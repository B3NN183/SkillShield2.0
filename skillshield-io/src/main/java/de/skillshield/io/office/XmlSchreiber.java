package de.skillshield.io.office;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Schreibt einen XML-Teil aus dem Ereignisstrom von {@link XmlLeser} neu (datei-import-stufe1 T-4, D-21, D-23;
 * AK-33, AK-40). Es gibt keinen zweiten Parser: der Teil wird mit demselben Leser gelesen und Ereignis fuer Ereignis
 * serialisiert; ersetzt werden nur Textknoten und Attributwerte, die ueber ihre laufende Nummer (siehe
 * {@link XmlLeser}) benannt sind.
 *
 * <p><b>Ausgabe.</b> UTF-8 ohne Kennung, Kopfzeile {@code <?xml version="1.0" encoding="UTF-8"?>} (mit
 * {@code standalone}, wenn das Original es angab), danach ein Zeilenumbruch. Elemente, Namensraum-Deklarationen,
 * Attribute (in der Reihenfolge des Originals), Kommentare und Verarbeitungsanweisungen bleiben erhalten; leere
 * Elemente werden als {@code <a/>} geschrieben. CDATA-Abschnitte werden zu gewoehnlichem Text (derselbe Baum). Text und
 * Attributwerte werden so maskiert, dass sie beim erneuten Lesen gleich sind ({@code &}, {@code <}, {@code >},
 * Wagenruecklauf; im Attribut zusaetzlich Anfuehrungszeichen, Tabulator und Zeilenumbruch).
 *
 * <p><b>xml:space (AK-40).</b> Beginnt oder endet ein eingesetzter Text mit Leerraum (Leerzeichen, Tabulator,
 * Zeilenumbruch), bekommt das umgebende Element {@code xml:space="preserve"}, ein vorhandener Wert {@code default}
 * wird auf {@code preserve} gesetzt. Das Attribut bleibt nach einer Rueckuebersetzung stehen (Grenze G-7). Ein
 * eingesetzter Text mit Zeichen, die XML 1.0 nicht darstellen kann, ist {@code M-18}; eine Nummer, die es im Teil
 * nicht gibt, ist {@code M-17}.
 */
public final class XmlSchreiber {

    private static final String XML_NAMENSRAUM = "http://www.w3.org/XML/1998/namespace";
    private static final int GROSS = 1 << 16;

    private XmlSchreiber() {
    }

    /**
     * Schreibt den Teil mit den Ersetzungen.
     *
     * @param teil       die Bytes des Teils (UTF-8)
     * @param texte      neue Texte je Nummer des Textknotens
     * @param attribute  neue Werte je Nummer des Attributwerts
     * @return die Bytes des neuen Teils
     * @throws DateiAbgelehnt M-12 (der Teil), M-18 (nicht darstellbarer Text), M-17 (unbekannte Nummer)
     */
    public static byte[] schreiben(byte[] teil, Map<Integer, String> texte, Map<Integer, String> attribute)
            throws DateiAbgelehnt {
        for (String neu : texte.values()) {
            pruefeDarstellbar(neu);
        }
        for (String neu : attribute.values()) {
            pruefeDarstellbar(neu);
        }
        Set<Integer> bewahren = elementeMitLeerraum(teil, texte);
        Schreiber s = new Schreiber(texte, attribute, bewahren);
        XmlLeser.lesen(teil, s);
        s.beenden();
        if (s.benutzt != texte.size() + attribute.size()) {
            throw new DateiAbgelehnt(Ablehnung.NICHT_GESPEICHERT);
        }
        return s.bytes();
    }

    /** Ob alle Zeichen in XML 1.0 erlaubt sind (Tabulator, Zeilenumbruch, Wagenruecklauf, Bereiche, Paare). */
    static boolean darstellbar(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == 0x9 || c == 0xA || c == 0xD || c >= 0x20 && c <= 0xD7FF || c >= 0xE000 && c <= 0xFFFD) {
                continue;
            }
            if (Character.isHighSurrogate(c) && i + 1 < text.length() && Character.isLowSurrogate(text.charAt(i + 1))) {
                i++;
                continue;
            }
            return false;
        }
        return true;
    }

    private static void pruefeDarstellbar(String text) throws DateiAbgelehnt {
        if (!darstellbar(text)) {
            throw new DateiAbgelehnt(Ablehnung.NICHT_DARSTELLBAR);
        }
    }

    private static boolean randLeerraum(String text) {
        if (text.isEmpty()) {
            return false;
        }
        return XmlLeser.xmlLeerraum(text.charAt(0)) || XmlLeser.xmlLeerraum(text.charAt(text.length() - 1));
    }

    /** Erster Durchlauf: die Elemente, deren eingesetzter Text Leerraum am Rand hat. */
    private static Set<Integer> elementeMitLeerraum(byte[] teil, Map<Integer, String> texte) throws DateiAbgelehnt {
        Set<Integer> ergebnis = new HashSet<>();
        boolean noetig = false;
        for (String neu : texte.values()) {
            noetig |= randLeerraum(neu);
        }
        if (!noetig) {
            return ergebnis;
        }
        Deque<Integer> offen = new ArrayDeque<>();
        XmlLeser.lesen(teil, new XmlLeser.Besucher() {
            @Override
            public void elementStart(String praefix, String uri, String lokal, List<XmlLeser.Namensraum> d,
                    List<XmlLeser.Attribut> a, int tiefe, int elementNr) {
                offen.push(elementNr);
            }

            @Override
            public void elementEnde(String praefix, String uri, String lokal, int tiefe) {
                offen.pop();
            }

            @Override
            public void text(String text, int ordinal) {
                String neu = texte.get(ordinal);
                if (neu != null && randLeerraum(neu) && !offen.isEmpty()) {
                    ergebnis.add(offen.peek());
                }
            }
        });
        return ergebnis;
    }

    /** Zweiter Durchlauf: serialisiert. */
    private static final class Schreiber implements XmlLeser.Besucher {
        private final Map<Integer, String> texte;
        private final Map<Integer, String> attribute;
        private final Set<Integer> bewahren;
        private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        private final StringBuilder sb = new StringBuilder();
        private boolean offen;
        int benutzt;

        Schreiber(Map<Integer, String> texte, Map<Integer, String> attribute, Set<Integer> bewahren) {
            this.texte = texte;
            this.attribute = attribute;
            this.bewahren = bewahren;
        }

        @Override
        public void dokumentStart(boolean eigenstaendig, boolean angegeben) {
            sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"");
            if (angegeben) {
                sb.append(eigenstaendig ? " standalone=\"yes\"" : " standalone=\"no\"");
            }
            sb.append("?>\n");
        }

        private void schliesseStartTag() {
            if (offen) {
                sb.append('>');
                offen = false;
            }
        }

        private static String name(String praefix, String lokal) {
            return praefix.isEmpty() ? lokal : praefix + ":" + lokal;
        }

        @Override
        public void elementStart(String praefix, String uri, String lokal, List<XmlLeser.Namensraum> deklarationen,
                List<XmlLeser.Attribut> attribs, int tiefe, int elementNr) {
            schliesseStartTag();
            sb.append('<').append(name(praefix, lokal));
            for (XmlLeser.Namensraum n : deklarationen) {
                sb.append(" xmlns");
                if (!n.praefix().isEmpty()) {
                    sb.append(':').append(n.praefix());
                }
                sb.append("=\"");
                maskiereAttribut(n.uri());
                sb.append('"');
            }
            boolean preserve = bewahren.contains(elementNr);
            boolean preserveGeschrieben = false;
            for (XmlLeser.Attribut a : attribs) {
                String wert = a.wert();
                String neu = attribute.get(a.ordinal());
                if (neu != null) {
                    wert = neu;
                    benutzt++;
                }
                boolean leerraumAttribut = XML_NAMENSRAUM.equals(a.uri()) && "space".equals(a.lokal());
                if (leerraumAttribut && preserve) {
                    wert = "preserve";
                    preserveGeschrieben = true;
                } else if (leerraumAttribut) {
                    preserveGeschrieben = true;
                }
                sb.append(' ').append(name(a.praefix(), a.lokal())).append("=\"");
                maskiereAttribut(wert);
                sb.append('"');
            }
            if (preserve && !preserveGeschrieben) {
                sb.append(" xml:space=\"preserve\"");
            }
            offen = true;
        }

        @Override
        public void elementEnde(String praefix, String uri, String lokal, int tiefe) {
            if (offen) {
                sb.append("/>");
                offen = false;
            } else {
                sb.append("</").append(name(praefix, lokal)).append('>');
            }
            weitergeben();
        }

        @Override
        public void text(String text, int ordinal) {
            schliesseStartTag();
            String neu = texte.get(ordinal);
            if (neu != null) {
                benutzt++;
                maskiereText(neu);
            } else {
                maskiereText(text);
            }
            weitergeben();
        }

        @Override
        public void kommentar(String text) {
            schliesseStartTag();
            sb.append("<!--").append(text).append("-->");
        }

        @Override
        public void anweisung(String ziel, String daten) {
            schliesseStartTag();
            sb.append("<?").append(ziel);
            if (!daten.isEmpty()) {
                sb.append(' ').append(daten);
            }
            sb.append("?>");
        }

        private void maskiereText(String t) {
            for (int i = 0; i < t.length(); i++) {
                char c = t.charAt(i);
                switch (c) {
                    case '&' -> sb.append("&amp;");
                    case '<' -> sb.append("&lt;");
                    case '>' -> sb.append("&gt;");
                    case '\r' -> sb.append("&#13;");
                    default -> sb.append(c);
                }
            }
        }

        private void maskiereAttribut(String t) {
            for (int i = 0; i < t.length(); i++) {
                char c = t.charAt(i);
                switch (c) {
                    case '&' -> sb.append("&amp;");
                    case '<' -> sb.append("&lt;");
                    case '>' -> sb.append("&gt;");
                    case '"' -> sb.append("&quot;");
                    case '\t' -> sb.append("&#9;");
                    case '\n' -> sb.append("&#10;");
                    case '\r' -> sb.append("&#13;");
                    default -> sb.append(c);
                }
            }
        }

        /** Gibt den Puffer an die Bytes weiter, wenn er gross ist (nur zwischen ganzen Zeichenfolgen). */
        private void weitergeben() {
            if (sb.length() > GROSS) {
                bytes.writeBytes(sb.toString().getBytes(StandardCharsets.UTF_8));
                sb.setLength(0);
            }
        }

        void beenden() {
            bytes.writeBytes(sb.toString().getBytes(StandardCharsets.UTF_8));
            sb.setLength(0);
        }

        byte[] bytes() {
            return bytes.toByteArray();
        }
    }
}
