package de.skillshield.io.office;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;
import javax.xml.XMLConstants;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLResolver;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/**
 * Die einzige Stelle, die XML liest (datei-import-stufe1 T-4, OF-1 e, D-27; AK-27). Gelesen wird mit dem
 * Strom-Leser des JDK (StAX), ohne Dienstsuchlauf, ohne DTD, ohne externe Entitaeten, ohne
 * Pruefung gegen ein Schema und mit einem Aufloeser, der immer wirft; er wird nie aufgerufen, weil nichts aufgeloest
 * wird (Messung V-3). Jede Datei durchlaeuft vorher feste Pruefungen am Byte-Strom, danach liefert der Leser seine
 * Ereignisse an einen {@link Besucher}. Der Besucher ist derselbe Weg fuer das Pruefen, das Auszaehlen und das
 * Schreiben ({@link XmlSchreiber} liest mit demselben Leser noch einmal): es gibt keinen zweiten Parser und keine
 * Parser-Unterschiede im Programm.
 *
 * <p><b>Ablehnung M-12</b> (ohne Text des Parsers, D-27; die Messung V-3 zeigt, dass Parsermeldungen in 4 von 7
 * Faellen Dokumentinhalt enthalten):
 * <ul>
 * <li>nicht UTF-8: eine Kennung fuer UTF-16 oder UTF-32, ein Nullbyte am Anfang, eine Kodierungsangabe ausser
 * {@code UTF-8}, ungueltige UTF-8-Folgen (strenge Pruefung der ganzen Datei; eine UTF-8-Kennung am Anfang ist
 * erlaubt);</li>
 * <li>eine andere XML-Version als 1.0;</li>
 * <li>die Bytefolge {@code <!D} oder {@code <!E} irgendwo (DOCTYPE, ENTITY; auch in Kommentaren oder
 * CDATA-Abschnitten, in sicherer Richtung), ein DTD- oder Entitaets-Ereignis im Strom;</li>
 * <li>mehr als {@value #MAX_TIEFE} ineinander liegende Elemente (der Strom-Leser hat selbst keine Grenze);</li>
 * <li>jede Ausnahme des Parsers (nicht wohlgeformt, ungueltiges Zeichen, undeklarierte Entitaet und so weiter).</li>
 * </ul>
 *
 * <p>Einstellungen des Lesers: {@code SUPPORT_DTD=false}, {@code IS_SUPPORTING_EXTERNAL_ENTITIES=false},
 * {@code IS_VALIDATING=false}, {@code IS_COALESCING=true} (ein Textknoten ist ein Ereignis),
 * {@code IS_NAMESPACE_AWARE=true}, {@code ACCESS_EXTERNAL_DTD=""}. {@code DateiWaechterTest} haelt sie am Quelltext
 * fest.
 *
 * <p><b>Nummerierung.</b> Der Leser zaehlt Elemente ({@code elementNr}), Textknoten ({@code ordinal} in
 * {@link Besucher#text}) und Attributwerte ({@link Attribut#ordinal()}) je Teil in Dokumentreihenfolge ab 0; ein
 * Textknoten ist der zusammengefasste Text zwischen zwei Markierungen (CDATA-Abschnitte und vordefinierte Entitaeten
 * sind darin aufgeloest), auch reiner Leerraum. Die Zaehlung ist Teil der Schnittstelle zu {@link XmlSchreiber} und
 * {@link Segment}. Ein Teil in anderer Kodierung als UTF-8 wird abgelehnt (G-21); Maskierungen wie
 * {@code _x000D_} loest der Leser nicht auf (G-22).
 */
public final class XmlLeser {

    /** Hoechste Verschachtelungstiefe (D-5, M-12); die Wurzel hat Tiefe 1. */
    public static final int MAX_TIEFE = 100;

    private static final XMLResolver WIRFT = (publicId, systemId, baseUri, ns) -> {
        throw new XMLStreamException("Aufloesen nicht erlaubt");
    };

    private XmlLeser() {
    }

    /** Eine Namensraum-Deklaration eines Elements ({@code praefix} leer bei der Standard-Deklaration). */
    public record Namensraum(String praefix, String uri) {
        @Override
        public String toString() {
            return "Namensraum";
        }
    }

    /** Ein Attribut mit der laufenden Nummer seines Wertes im Teil. {@code toString()} nennt den Wert nicht. */
    public record Attribut(String praefix, String uri, String lokal, String wert, int ordinal) {
        @Override
        public String toString() {
            return "Attribut[" + ordinal + "]";
        }
    }

    /** Empfaenger der Ereignisse; jede Methode darf eine Ablehnung werfen, sie bricht das Lesen ab. */
    public interface Besucher {
        /** Anfang des Teils; {@code eigenstaendig} nur, wenn {@code standalone} angegeben und wahr ist. */
        default void dokumentStart(boolean eigenstaendig, boolean eigenstaendigAngegeben) throws DateiAbgelehnt {
        }

        /** Ein Element beginnt; {@code tiefe} ist 1 fuer die Wurzel, {@code elementNr} zaehlt ab 0. */
        default void elementStart(String praefix, String uri, String lokal, List<Namensraum> deklarationen,
                List<Attribut> attribute, int tiefe, int elementNr) throws DateiAbgelehnt {
        }

        /** Ein Element endet. */
        default void elementEnde(String praefix, String uri, String lokal, int tiefe) throws DateiAbgelehnt {
        }

        /** Ein Textknoten; {@code ordinal} zaehlt ab 0. */
        default void text(String text, int ordinal) throws DateiAbgelehnt {
        }

        /** Ein Kommentar. */
        default void kommentar(String text) throws DateiAbgelehnt {
        }

        /** Eine Verarbeitungsanweisung ({@code daten} kann leer sein). */
        default void anweisung(String ziel, String daten) throws DateiAbgelehnt {
        }
    }

    /**
     * Liest den Teil und meldet die Ereignisse.
     *
     * <p>Jede {@code RuntimeException} des Parsers gilt als M-12 (ohne Text, D-27). Eine {@link DateiAbgelehnt} des
     * Empfaengers geht unveraendert durch; jede {@code RuntimeException} des Empfaengers (ein Programmfehler) kommt als
     * textloser {@link BesucherFehler} heraus und wird nie als M-12 getarnt.
     *
     * @param teil die Bytes des XML-Teils
     * @param b    der Empfaenger
     * @throws DateiAbgelehnt M-12 oder was der Empfaenger wirft
     */
    public static void lesen(byte[] teil, Besucher b) throws DateiAbgelehnt {
        lesen(teil, b, WIRFT);
    }

    /**
     * Wie {@link #lesen(byte[], Besucher)}, aber mit einem eigenen Aufloeser (nur fuer den Nachweis, dass der
     * Aufloeser nie aufgerufen wird); die Einstellungen sind dieselben.
     */
    static void lesen(byte[] teil, Besucher b, XMLResolver aufloeser) throws DateiAbgelehnt {
        int start = pruefeBytes(teil);
        XMLStreamReader r = null;
        try {
            r = fabrik(aufloeser).createXMLStreamReader(new ByteArrayInputStream(teil, start, teil.length - start));
            strom(r, new Schutz(b));
        } catch (BesucherFehler e) {
            throw e;
        } catch (XMLStreamException | RuntimeException e) {
            // D-27: weder Text noch Ursache des Parsers werden weitergegeben
            throw new DateiAbgelehnt(Ablehnung.XML);
        } finally {
            schliessen(r);
        }
    }

    /**
     * Ein Programmfehler eines Empfaengers (eine {@code RuntimeException}, die keine Ablehnung ist). Er wird nicht als
     * "XML unzulaessig" getarnt; er traegt weder Text noch Ursache noch unterdrueckte Ausnahmen (D-27), damit auch ein
     * Fehler mit Dokumentinhalt in der Meldung nichts preisgibt.
     */
    public static final class BesucherFehler extends RuntimeException {
        private static final long serialVersionUID = 1L;

        BesucherFehler() {
            super(null, null, false, false);
        }
    }

    /** Reicht die Ereignisse weiter; jede {@code RuntimeException} des Empfaengers wird ein textloser Fehler. */
    private static final class Schutz implements Besucher {
        private final Besucher ziel;

        Schutz(Besucher ziel) {
            this.ziel = ziel;
        }

        @Override
        public void dokumentStart(boolean eigenstaendig, boolean angegeben) throws DateiAbgelehnt {
            try {
                ziel.dokumentStart(eigenstaendig, angegeben);
            } catch (BesucherFehler e) {
                throw e;
            } catch (RuntimeException e) {
                throw new BesucherFehler();
            }
        }

        @Override
        public void elementStart(String praefix, String uri, String lokal, List<Namensraum> deklarationen,
                List<Attribut> attribute, int tiefe, int elementNr) throws DateiAbgelehnt {
            try {
                ziel.elementStart(praefix, uri, lokal, deklarationen, attribute, tiefe, elementNr);
            } catch (BesucherFehler e) {
                throw e;
            } catch (RuntimeException e) {
                throw new BesucherFehler();
            }
        }

        @Override
        public void elementEnde(String praefix, String uri, String lokal, int tiefe) throws DateiAbgelehnt {
            try {
                ziel.elementEnde(praefix, uri, lokal, tiefe);
            } catch (BesucherFehler e) {
                throw e;
            } catch (RuntimeException e) {
                throw new BesucherFehler();
            }
        }

        @Override
        public void text(String text, int ordinal) throws DateiAbgelehnt {
            try {
                ziel.text(text, ordinal);
            } catch (BesucherFehler e) {
                throw e;
            } catch (RuntimeException e) {
                throw new BesucherFehler();
            }
        }

        @Override
        public void kommentar(String text) throws DateiAbgelehnt {
            try {
                ziel.kommentar(text);
            } catch (BesucherFehler e) {
                throw e;
            } catch (RuntimeException e) {
                throw new BesucherFehler();
            }
        }

        @Override
        public void anweisung(String ziel, String daten) throws DateiAbgelehnt {
            try {
                this.ziel.anweisung(ziel, daten);
            } catch (BesucherFehler e) {
                throw e;
            } catch (RuntimeException e) {
                throw new BesucherFehler();
            }
        }
    }

    private static XMLInputFactory fabrik(XMLResolver aufloeser) {
        XMLInputFactory f = XMLInputFactory.newDefaultFactory();
        f.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        f.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        f.setProperty(XMLInputFactory.IS_VALIDATING, false);
        f.setProperty(XMLInputFactory.IS_COALESCING, true);
        f.setProperty(XMLInputFactory.IS_NAMESPACE_AWARE, true);
        f.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        f.setXMLResolver(aufloeser);
        return f;
    }

    private static void schliessen(XMLStreamReader r) {
        if (r != null) {
            try {
                r.close();
            } catch (XMLStreamException e) {
                // der Teil ist ohnehin fertig oder abgelehnt; ein Fehler beim Schliessen aendert nichts
                return;
            }
        }
    }

    // ------------------------------------------------------------------ Strom

    private static void strom(XMLStreamReader r, Besucher b) throws XMLStreamException, DateiAbgelehnt {
        String version = r.getVersion();
        if (version != null && !"1.0".equals(version)) {
            throw new DateiAbgelehnt(Ablehnung.XML);
        }
        b.dokumentStart(r.standaloneSet() && r.isStandalone(), r.standaloneSet());
        int tiefe = 0;
        int elementNr = 0;
        int textNr = 0;
        int attributNr = 0;
        int ereignis = r.getEventType();
        while (true) {
            switch (ereignis) {
                case XMLStreamConstants.START_ELEMENT -> {
                    tiefe++;
                    if (tiefe > MAX_TIEFE) {
                        throw new DateiAbgelehnt(Ablehnung.XML);
                    }
                    List<Namensraum> deklarationen = new ArrayList<>(r.getNamespaceCount());
                    for (int i = 0; i < r.getNamespaceCount(); i++) {
                        deklarationen.add(new Namensraum(leer(r.getNamespacePrefix(i)), leer(r.getNamespaceURI(i))));
                    }
                    List<Attribut> attribute = new ArrayList<>(r.getAttributeCount());
                    for (int i = 0; i < r.getAttributeCount(); i++) {
                        attribute.add(new Attribut(leer(r.getAttributePrefix(i)), leer(r.getAttributeNamespace(i)),
                                r.getAttributeLocalName(i), r.getAttributeValue(i), attributNr++));
                    }
                    b.elementStart(leer(r.getPrefix()), leer(r.getNamespaceURI()), r.getLocalName(), deklarationen,
                            attribute, tiefe, elementNr++);
                }
                case XMLStreamConstants.END_ELEMENT -> {
                    b.elementEnde(leer(r.getPrefix()), leer(r.getNamespaceURI()), r.getLocalName(), tiefe);
                    tiefe--;
                }
                case XMLStreamConstants.CHARACTERS, XMLStreamConstants.CDATA, XMLStreamConstants.SPACE ->
                    b.text(r.getText(), textNr++);
                case XMLStreamConstants.COMMENT -> b.kommentar(r.getText());
                case XMLStreamConstants.PROCESSING_INSTRUCTION -> {
                    String daten = r.getPIData();
                    b.anweisung(r.getPITarget(), daten == null ? "" : daten);
                }
                case XMLStreamConstants.DTD, XMLStreamConstants.ENTITY_REFERENCE,
                        XMLStreamConstants.ENTITY_DECLARATION, XMLStreamConstants.NOTATION_DECLARATION ->
                    throw new DateiAbgelehnt(Ablehnung.XML);
                case XMLStreamConstants.END_DOCUMENT -> {
                    return;
                }
                default -> {
                    // START_DOCUMENT und andere Ereignisse ohne Inhalt
                }
            }
            if (!r.hasNext()) {
                return;
            }
            ereignis = r.next();
        }
    }

    private static String leer(String s) {
        return s == null ? "" : s;
    }

    // ------------------------------------------------------------------ Pruefungen am Byte-Strom

    /**
     * Prueft die Bytes vor dem Parsen und liefert den Anfang des Inhalts hinter einer UTF-8-Kennung.
     */
    private static int pruefeBytes(byte[] t) throws DateiAbgelehnt {
        if (t.length == 0) {
            throw new DateiAbgelehnt(Ablehnung.XML);
        }
        int start = 0;
        if (t.length >= 3 && (t[0] & 0xFF) == 0xEF && (t[1] & 0xFF) == 0xBB && (t[2] & 0xFF) == 0xBF) {
            start = 3;
        } else if (t.length >= 2 && ((t[0] & 0xFF) == 0xFE && (t[1] & 0xFF) == 0xFF
                || (t[0] & 0xFF) == 0xFF && (t[1] & 0xFF) == 0xFE || t[0] == 0 || t[1] == 0)) {
            // UTF-16, UTF-32 (mit und ohne Kennung)
            throw new DateiAbgelehnt(Ablehnung.XML);
        }
        if (!gueltigesUtf8(t, start) || enthaeltDtdMarke(t, start)) {
            throw new DateiAbgelehnt(Ablehnung.XML);
        }
        pruefeDeklaration(t, start);
        return start;
    }

    /** Die Bytefolge {@code <!D} oder {@code <!E} (DOCTYPE, ENTITY, auch in Kommentaren). */
    private static boolean enthaeltDtdMarke(byte[] t, int start) {
        for (int i = start; i + 2 < t.length; i++) {
            if (t[i] == '<' && t[i + 1] == '!' && (t[i + 2] == 'D' || t[i + 2] == 'E')) {
                return true;
            }
        }
        return false;
    }

    /** Ist eine Kodierung angegeben, muss sie {@code UTF-8} sein (ohne Beachtung der Schreibweise). */
    private static void pruefeDeklaration(byte[] t, int start) throws DateiAbgelehnt {
        if (!beginntMit(t, start, "<?xml") || start + 5 >= t.length || !leerraum(t[start + 5])) {
            return;
        }
        int ende = -1;
        int grenze = Math.min(t.length - 1, start + 512);
        for (int i = start; i < grenze; i++) {
            if (t[i] == '?' && t[i + 1] == '>') {
                ende = i;
                break;
            }
        }
        if (ende < 0) {
            throw new DateiAbgelehnt(Ablehnung.XML);
        }
        int e = suche(t, start, ende, "encoding");
        if (e < 0) {
            return;
        }
        int i = ueberspringe(t, e + 8, ende);
        if (i >= ende || t[i] != '=') {
            throw new DateiAbgelehnt(Ablehnung.XML);
        }
        i = ueberspringe(t, i + 1, ende);
        if (i >= ende || t[i] != '"' && t[i] != '\'') {
            throw new DateiAbgelehnt(Ablehnung.XML);
        }
        byte anfuehrung = t[i];
        int wertStart = i + 1;
        int wertEnde = wertStart;
        while (wertEnde < ende && t[wertEnde] != anfuehrung) {
            wertEnde++;
        }
        if (wertEnde - wertStart != 5 || !beginntMitIgnorierend(t, wertStart, "utf-8")) {
            throw new DateiAbgelehnt(Ablehnung.XML);
        }
    }

    /** Leerraum im Sinne von XML 1.0: Leerzeichen, Tabulator, Zeilenumbruch, Wagenruecklauf (die einzige Stelle). */
    static boolean xmlLeerraum(char c) {
        return c == ' ' || c == '\t' || c == '\r' || c == '\n';
    }

    private static boolean leerraum(byte b) {
        return xmlLeerraum((char) (b & 0xFF));
    }

    private static int ueberspringe(byte[] t, int von, int bis) {
        int i = von;
        while (i < bis && leerraum(t[i])) {
            i++;
        }
        return i;
    }

    private static boolean beginntMit(byte[] t, int pos, String muster) {
        if (pos + muster.length() > t.length) {
            return false;
        }
        for (int i = 0; i < muster.length(); i++) {
            if (t[pos + i] != muster.charAt(i)) {
                return false;
            }
        }
        return true;
    }

    private static boolean beginntMitIgnorierend(byte[] t, int pos, String klein) {
        for (int i = 0; i < klein.length(); i++) {
            int b = t[pos + i];
            if (b >= 'A' && b <= 'Z') {
                b += 32;
            }
            if (b != klein.charAt(i)) {
                return false;
            }
        }
        return true;
    }

    private static int suche(byte[] t, int von, int bis, String muster) {
        for (int i = von; i + muster.length() <= bis; i++) {
            if (beginntMit(t, i, muster)) {
                return i;
            }
        }
        return -1;
    }

    /** Strenges UTF-8: keine zu langen Folgen, keine Ersatzzeichen-Halbpaare, nichts ueber U+10FFFF. */
    static boolean gueltigesUtf8(byte[] t, int start) {
        int i = start;
        while (i < t.length) {
            int b = t[i] & 0xFF;
            if (b < 0x80) {
                i++;
                continue;
            }
            int folge;
            int min;
            int wert;
            if (b >= 0xC2 && b <= 0xDF) {
                folge = 1;
                min = 0x80;
                wert = b & 0x1F;
            } else if (b >= 0xE0 && b <= 0xEF) {
                folge = 2;
                min = 0x800;
                wert = b & 0x0F;
            } else if (b >= 0xF0 && b <= 0xF4) {
                folge = 3;
                min = 0x10000;
                wert = b & 0x07;
            } else {
                return false;
            }
            if (i + folge >= t.length) {
                return false;
            }
            for (int k = 1; k <= folge; k++) {
                int c = t[i + k] & 0xFF;
                if ((c & 0xC0) != 0x80) {
                    return false;
                }
                wert = wert << 6 | (c & 0x3F);
            }
            if (wert < min || wert > 0x10FFFF || wert >= 0xD800 && wert <= 0xDFFF) {
                return false;
            }
            i += folge + 1;
        }
        return true;
    }
}
