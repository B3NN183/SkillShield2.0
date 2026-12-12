package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests von {@link XmlLeser} (datei-import-stufe1 T-4; AK-27, AK-67, Vorgaben D-27 und V-3): DOCTYPE, Entitaeten
 * (intern, extern, Milliarden-Lachen), Tiefe, Kodierung, und: Weder ein Text noch die Ursache des Parsers gelangen in
 * eine Ausnahme; der Aufloeser wird nie aufgerufen. Alle Daten sind erfunden.
 */
class XmlLeserTest {

    private static final String MARKE = "marke-xml-7c1d-vertraulich";

    private static byte[] b(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    /** Zeichnet die Ereignisse als Text auf. */
    private static final class Aufzeichner implements XmlLeser.Besucher {
        final List<String> ereignisse = new ArrayList<>();

        @Override
        public void dokumentStart(boolean eigenstaendig, boolean angegeben) {
            ereignisse.add("D" + (angegeben ? (eigenstaendig ? "+" : "-") : "0"));
        }

        @Override
        public void elementStart(String praefix, String uri, String lokal, List<XmlLeser.Namensraum> d,
                List<XmlLeser.Attribut> a, int tiefe, int nr) {
            StringBuilder s = new StringBuilder("S" + tiefe + "#" + nr + ":" + praefix + "|" + uri + "|" + lokal);
            for (XmlLeser.Namensraum n : d) {
                s.append(" xmlns:").append(n.praefix()).append("=").append(n.uri());
            }
            for (XmlLeser.Attribut x : a) {
                s.append(" @").append(x.ordinal()).append(":").append(x.praefix()).append("|").append(x.uri())
                        .append("|").append(x.lokal()).append("=").append(x.wert());
            }
            ereignisse.add(s.toString());
        }

        @Override
        public void elementEnde(String praefix, String uri, String lokal, int tiefe) {
            ereignisse.add("E" + tiefe + ":" + lokal);
        }

        @Override
        public void text(String text, int ordinal) {
            ereignisse.add("T" + ordinal + ":" + text);
        }

        @Override
        public void kommentar(String text) {
            ereignisse.add("C:" + text);
        }

        @Override
        public void anweisung(String ziel, String daten) {
            ereignisse.add("P:" + ziel + "|" + daten);
        }
    }

    private static List<String> lesen(byte[] xml) throws DateiAbgelehnt {
        Aufzeichner a = new Aufzeichner();
        XmlLeser.lesen(xml, a);
        return a.ereignisse;
    }

    private static DateiAbgelehnt abgelehnt(byte[] xml) {
        return OfficeTestHilfe.abgelehnt(() -> XmlLeser.lesen(xml, new XmlLeser.Besucher() { }));
    }

    // ------------------------------------------------------------------ Ereignisse und Nummerierung

    @Test
    void ereignisseNamensraeumeAttributeUndNummerierung() throws DateiAbgelehnt {
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
                + "<a xmlns=\"urn:std\" xmlns:p=\"urn:p\" k=\"1\"><p:b p:m=\"2\" n=\"3\">eins</p:b><c/>zwei</a>";
        assertEquals(List.of("D+",
                "S1#0:|urn:std|a xmlns:=urn:std xmlns:p=urn:p @0:||k=1",
                "S2#1:p|urn:p|b @1:p|urn:p|m=2 @2:||n=3", "T0:eins", "E2:b",
                "S2#2:|urn:std|c", "E2:c", "T1:zwei", "E1:a"), lesen(b(xml)));
    }

    @Test
    void cdataUndVordefinierteEntitaetenSindEinTextknoten_zeichenbezuegeAufgeloest() throws DateiAbgelehnt {
        assertEquals(List.of("D0", "S1#0:||a", "T0:x<y>&z\"'A", "E1:a"),
                lesen(b("<a>x<![CDATA[<y>]]>&amp;z&quot;&apos;&#65;</a>")));
    }

    @Test
    void kommentareUndAnweisungenWerdenGemeldetEinKommentarTrenntTextknoten() throws DateiAbgelehnt {
        assertEquals(List.of("D0", "P:ziel|daten", "C: vor ", "S1#0:||a", "T0:a", "C:mitte", "T1:b", "P:leer|",
                "E1:a", "C:nach"),
                lesen(b("<?ziel daten?><!-- vor --><a>a<!--mitte-->b<?leer?></a><!--nach-->")));
    }

    @Test
    void leerraumZwischenElementenIstEinTextknoten_standaloneNeinWirdGemeldet() throws DateiAbgelehnt {
        assertEquals(List.of("D-", "S1#0:||a", "T0:\n  ", "S2#1:||b", "E2:b", "T1:\n", "E1:a"),
                lesen(b("<?xml version='1.0' standalone='no'?><a>\n  <b/>\n</a>")));
    }

    @Test
    void eineUtf8KennungUndKleinGeschriebeneKodierungSindErlaubt() throws DateiAbgelehnt {
        byte[] kennung = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
        byte[] inhalt = b("<?xml version=\"1.0\" encoding=\"utf-8\"?><a>ä😀</a>");
        byte[] alles = new byte[kennung.length + inhalt.length];
        System.arraycopy(kennung, 0, alles, 0, 3);
        System.arraycopy(inhalt, 0, alles, 3, inhalt.length);
        assertEquals(List.of("D0", "S1#0:||a", "T0:ä😀", "E1:a"), lesen(alles));
        assertEquals(List.of("D0", "S1#0:||a", "T0:ä😀", "E1:a"), lesen(inhalt));
    }

    // ------------------------------------------------------------------ Tiefe

    private static byte[] tief(int tiefe) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < tiefe; i++) {
            s.append("<a>");
        }
        for (int i = 0; i < tiefe; i++) {
            s.append("</a>");
        }
        return b(s.toString());
    }

    @Test
    void tiefe100IstErlaubtUndTiefe101EinsDarueberIstM12() {
        assertEquals(100, XmlLeser.MAX_TIEFE);
        AtomicInteger hoechste = new AtomicInteger();
        assertEquals(null, OfficeTestHilfe.abgelehntOderNull(() -> XmlLeser.lesen(tief(100),
                new XmlLeser.Besucher() {
                    @Override
                    public void elementStart(String p, String u, String l, List<XmlLeser.Namensraum> d,
                            List<XmlLeser.Attribut> a, int tiefe, int nr) {
                        hoechste.set(Math.max(hoechste.get(), tiefe));
                    }
                })));
        assertEquals(100, hoechste.get());
        assertEquals(Ablehnung.XML, abgelehnt(tief(101)).grund());
        assertEquals(Ablehnung.XML, abgelehnt(tief(10_000)).grund());
    }

    // ------------------------------------------------------------------ DOCTYPE, Entitaeten (AK-27)

    private static byte[] externeDatei(Path ordner, String inhalt) throws IOException {
        Path datei = ordner.resolve("geheim.txt");
        Files.writeString(datei, inhalt, StandardCharsets.UTF_8);
        return b(datei.toUri().toString());
    }

    /** Die 14 Faelle der Messung V-3 (T-1); Wert: das Dokument. */
    private static List<byte[]> faelleV3(Path ordner) throws IOException {
        String uri = new String(externeDatei(ordner, MARKE + "-aus-der-datei"), StandardCharsets.UTF_8);
        StringBuilder lachen = new StringBuilder("<!DOCTYPE a [<!ENTITY l0 \"" + MARKE + "\">");
        for (int i = 1; i <= 9; i++) {
            lachen.append("<!ENTITY l").append(i).append(" \"");
            lachen.append(("&l" + (i - 1) + ";").repeat(10)).append("\">");
        }
        lachen.append("]><a>&l9;</a>");
        return List.of(
                b("<a>" + MARKE + "</a>"),
                b("<!DOCTYPE a><a>" + MARKE + "</a>"),
                b("<!DOCTYPE a [<!ENTITY e \"" + MARKE + "\">]><a>&e;</a>"),
                b(lachen.toString()),
                b("<!DOCTYPE a [<!ENTITY x SYSTEM \"" + uri + "\">]><a>&x;</a>"),
                b("<!DOCTYPE a SYSTEM \"" + uri + "\"><a>" + MARKE + "</a>"),
                b("<a xmlns:xi=\"http://www.w3.org/2001/XInclude\"><xi:include href=\"" + uri + "\" parse=\"text\"/>"
                        + MARKE + "</a>"),
                b("<a>&" + MARKE + ";</a>"),
                b("<?xml version=\"1.0\" encoding=\"" + MARKE + "\"?><a/>"),
                b("<a><" + MARKE + "></a>"),
                b("<!DOCTYPE a [<!ENTITY % p SYSTEM \"" + uri + "\">%p;]><a>" + MARKE + "</a>"),
                tiefMitMarke(10_000),
                b("<a>" + MARKE + "\u0001</a>"),
                b("<a><!-- <!DOCTYPE " + MARKE + "> --></a>"));
    }

    private static byte[] tiefMitMarke(int tiefe) {
        return b("<a>".repeat(tiefe) + MARKE + "</a>".repeat(tiefe));
    }

    @Test
    void derAufloeserWirdInKeinemFallAufgerufenUndDerInhaltDerExternenDateiBleibtUnsichtbar(@TempDir Path ordner)
            throws IOException {
        List<byte[]> faelle = faelleV3(ordner);
        assertEquals(14, faelle.size());
        int abgelehnt = 0;
        int gelesen = 0;
        for (byte[] xml : faelle) {
            AtomicInteger aufrufe = new AtomicInteger();
            Aufzeichner a = new Aufzeichner();
            try {
                XmlLeser.lesen(xml, a, (publicId, systemId, baseUri, ns) -> {
                    aufrufe.incrementAndGet();
                    throw new javax.xml.stream.XMLStreamException("nein");
                });
                gelesen++;
            } catch (DateiAbgelehnt e) {
                abgelehnt++;
                assertEquals(Ablehnung.XML, e.grund());
                OfficeTestHilfe.ohneSpur(e, MARKE, "aus-der-datei", ordner.toString());
            }
            assertEquals(0, aufrufe.get(), "der Aufloeser wurde aufgerufen");
            for (String ereignis : a.ereignisse) {
                assertFalse(ereignis.contains("aus-der-datei"), "Inhalt der externen Datei in einem Ereignis");
            }
        }
        // nur der Fall "normal" und der XInclude-Fall (ein gewoehnliches Element) werden gelesen
        assertEquals(2, gelesen);
        assertEquals(12, abgelehnt);
    }

    @Test
    void doctypeEntityUndMilliardenLachenSindM12_AuchImKommentarUndImCdata() {
        for (String xml : List.of("<!DOCTYPE a><a/>", "<!DOCTYPE a [<!ENTITY e \"x\">]><a>&e;</a>",
                "<a><!-- <!ENTITY e> --></a>", "<a><![CDATA[<!DOCTYPE x>]]></a>",
                "<!DOCTYPE lolz [<!ENTITY lol \"lol\"><!ENTITY lol2 \"&lol;&lol;&lol;\">]><lolz>&lol2;</lolz>")) {
            assertEquals(Ablehnung.XML, abgelehnt(b(xml)).grund(), xml);
        }
        // ohne die Marke "<!D" oder "<!E": ein CDATA-Abschnitt und ein Kommentar sind erlaubt
        assertDoesNotThrowLesen("<a><![CDATA[x]]><!-- y --></a>");
    }

    private static void assertDoesNotThrowLesen(String xml) {
        try {
            lesen(b(xml));
        } catch (DateiAbgelehnt e) {
            throw new AssertionError("abgelehnt", e);
        }
    }

    @Test
    void keineParsermeldungUndKeineUrsacheInEinerAusnahme_MarkeImDokument(@TempDir Path ordner) throws IOException {
        // Messung V-3: der Parser nennt in 4 von 7 Faellen Inhalt des Dokuments in seiner Meldung (undeklarierte
        // Entitaet, schlecht geformt, interne und externe Entitaet); hier steht die Marke dort, wo er sie nennt.
        for (byte[] xml : faelleV3(ordner)) {
            try {
                XmlLeser.lesen(xml, new XmlLeser.Besucher() { });
            } catch (DateiAbgelehnt e) {
                OfficeTestHilfe.ohneSpur(e, MARKE, "marke", "vertraulich", "XMLStreamException", "ParseError");
            }
        }
    }

    @Test
    void derNachweisIstWirksam_dieRohenParsermeldungenNennenInhaltDesDokuments() {
        // Messung V-3: ohne den Umweg ueber den Aufzaehlungswert stuende die Marke in der Meldung des Parsers.
        // Faellt dieser Nachweis weg (das JDK nennt keinen Inhalt mehr), ist das gut, aber der Test oben wird dann
        // nicht mehr durch dieses Verhalten gefordert; er bleibt gueltig.
        int mitInhalt = 0;
        for (byte[] xml : List.of(b("<a>&" + MARKE + ";</a>"), b("<a><" + MARKE + "></a>"))) {
            try {
                javax.xml.stream.XMLInputFactory f = javax.xml.stream.XMLInputFactory.newDefaultFactory();
                f.setProperty(javax.xml.stream.XMLInputFactory.SUPPORT_DTD, false);
                javax.xml.stream.XMLStreamReader r = f.createXMLStreamReader(new java.io.ByteArrayInputStream(xml));
                while (r.hasNext()) {
                    r.next();
                }
            } catch (javax.xml.stream.XMLStreamException e) {
                if (String.valueOf(e.getMessage()).contains(MARKE)) {
                    mitInhalt++;
                }
            }
        }
        assertTrue(mitInhalt >= 1, "der JDK-Parser nennt Inhalt in der Meldung: " + mitInhalt + " von 2");
    }

    @Test
    void bekannteGrenzeG21_EinXmlTeilNichtInUtf8WirdAbgelehnt() {
        assertEquals(Ablehnung.XML, abgelehnt("<?xml version=\"1.0\" encoding=\"UTF-16\"?><a/>"
                .getBytes(StandardCharsets.UTF_16LE)).grund());
        assertEquals(Ablehnung.XML, abgelehnt(b("<?xml version=\"1.0\" encoding=\"ISO-8859-1\"?><a/>")).grund());
    }

    // ------------------------------------------------------------------ Kodierung

    @Test
    void nichtUtf8IstM12() {
        List<byte[]> faelle = new ArrayList<>();
        String a = "<?xml version=\"1.0\"?><a>hallo</a>";
        faelle.add(withBom(new byte[] {(byte) 0xFE, (byte) 0xFF}, a.getBytes(StandardCharsets.UTF_16BE)));
        faelle.add(withBom(new byte[] {(byte) 0xFF, (byte) 0xFE}, a.getBytes(StandardCharsets.UTF_16LE)));
        faelle.add(a.getBytes(StandardCharsets.UTF_16LE));
        faelle.add(a.getBytes(StandardCharsets.UTF_16BE));
        faelle.add(withBom(new byte[] {0, 0, (byte) 0xFE, (byte) 0xFF}, a.getBytes(java.nio.charset.Charset
                .forName("UTF-32BE"))));
        faelle.add(withBom(new byte[] {(byte) 0xFF, (byte) 0xFE, 0, 0}, a.getBytes(java.nio.charset.Charset
                .forName("UTF-32LE"))));
        faelle.add(b("<?xml version=\"1.0\" encoding=\"ISO-8859-1\"?><a>hallo</a>"));
        faelle.add(b("<?xml version=\"1.0\" encoding=\"UTF-16\"?><a>hallo</a>"));
        faelle.add(b("<?xml version=\"1.0\" encoding=\"UTF-8x\"?><a>hallo</a>"));
        faelle.add(b("<?xml version=\"1.0\" encoding=\"\"?><a>hallo</a>"));
        faelle.add(b("<?xml version=\"1.0\" encoding=UTF-8?><a>hallo</a>"));
        faelle.add(b("<?xml version=\"1.0\" encoding='windows-1252'?><a>hällo</a>"));
        for (byte[] xml : faelle) {
            assertEquals(Ablehnung.XML, abgelehnt(xml).grund());
        }
    }

    private static byte[] withBom(byte[] kennung, byte[] inhalt) {
        byte[] alles = new byte[kennung.length + inhalt.length];
        System.arraycopy(kennung, 0, alles, 0, kennung.length);
        System.arraycopy(inhalt, 0, alles, kennung.length, inhalt.length);
        return alles;
    }

    @Test
    void ungueltigesUtf8UeberallInDerDateiIstM12() {
        List<int[]> folgen = List.of(new int[] {0xC3, 0x28}, new int[] {0xC0, 0x80}, new int[] {0xC1, 0xBF},
                new int[] {0xED, 0xA0, 0x80}, new int[] {0xF4, 0x90, 0x80, 0x80},
                new int[] {0xF8, 0x88, 0x80, 0x80, 0x80},
                new int[] {0xE2, 0x82}, new int[] {0x80}, new int[] {0xFF}, new int[] {0xE0, 0x80, 0x80});
        for (int[] folge : folgen) {
            byte[] mitte = withFolge("<a>x", folge, "y</a>");
            assertEquals(Ablehnung.XML, abgelehnt(mitte).grund());
            byte[] amEnde = withFolge("<a/><!--x", folge, "");
            assertEquals(Ablehnung.XML, abgelehnt(amEnde).grund());
            byte[] imAttribut = withFolge("<a k=\"", folge, "\"/>");
            assertEquals(Ablehnung.XML, abgelehnt(imAttribut).grund());
        }
    }

    private static byte[] withFolge(String vorher, int[] folge, String nachher) {
        byte[] v = b(vorher);
        byte[] n = b(nachher);
        byte[] alles = new byte[v.length + folge.length + n.length];
        System.arraycopy(v, 0, alles, 0, v.length);
        for (int i = 0; i < folge.length; i++) {
            alles[v.length + i] = (byte) folge[i];
        }
        System.arraycopy(n, 0, alles, v.length + folge.length, n.length);
        return alles;
    }

    @Test
    void gueltigesUtf8InAllenLaengenIstErlaubt() throws DateiAbgelehnt {
        assertEquals(List.of("D0", "S1#0:||a", "T0:Aß€😀", "E1:a"),
                lesen(b("<a>Aß€😀</a>")));
    }

    @Test
    void andereVersionAlsEinsNullLeereDateiTextOhneXmlUndSchlechtGeformtesSindM12() {
        for (String xml : List.of("<?xml version=\"1.1\"?><a/>", "", "   ", "kein xml", "<a>", "<a></b>", "<a/><b/>",
                "<a b=1/>", "<a b=\"1\" b=\"2\"/>", "<p:a/>", "<a>&nbsp;</a>", "<a>&#0;</a>", "<a>&#x1;</a>",
                "<?xml version=\"1.0\"", "<?xml version=\"1.0\" encoding=\"UTF-8\"><a/>")) {
            assertEquals(Ablehnung.XML, abgelehnt(b(xml)).grund(), xml);
        }
    }

    @Test
    void einEmpfaengerDarfAblehnen_dieAblehnungBleibtUnveraendert() {
        DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> XmlLeser.lesen(b("<a><b/></a>"),
                new XmlLeser.Besucher() {
                    @Override
                    public void elementStart(String p, String u, String l, List<XmlLeser.Namensraum> d,
                            List<XmlLeser.Attribut> a, int tiefe, int nr) throws DateiAbgelehnt {
                        if (l.equals("b")) {
                            throw new DateiAbgelehnt(Ablehnung.NICHT_GEPRUEFT, de.skillshield.io.Teilart.BILDER);
                        }
                    }
                }));
        assertEquals(Ablehnung.NICHT_GEPRUEFT, e.grund());
        assertEquals(de.skillshield.io.Teilart.BILDER, e.teilart().orElseThrow());
    }

    @Test
    void einProgrammfehlerDesEmpfaengersIstKeinM12_undTraegtKeinenTextUndKeineUrsache() {
        byte[] xml = b("<?xml version=\"1.0\"?><?p d?><a><!--c-->t<b/></a>");
        List<java.util.function.Supplier<XmlLeser.Besucher>> besucher = new ArrayList<>();
        besucher.add(() -> new XmlLeser.Besucher() {
            @Override
            public void dokumentStart(boolean e, boolean a) {
                throw new IllegalStateException(MARKE);
            }
        });
        besucher.add(() -> new XmlLeser.Besucher() {
            @Override
            public void elementStart(String p, String u, String l, List<XmlLeser.Namensraum> d,
                    List<XmlLeser.Attribut> a, int tiefe, int nr) {
                throw new NullPointerException(MARKE);
            }
        });
        besucher.add(() -> new XmlLeser.Besucher() {
            @Override
            public void elementEnde(String p, String u, String l, int tiefe) {
                throw new RuntimeException(MARKE, new IllegalStateException(MARKE));
            }
        });
        besucher.add(() -> new XmlLeser.Besucher() {
            @Override
            public void text(String t, int o) {
                throw new IndexOutOfBoundsException(MARKE);
            }
        });
        besucher.add(() -> new XmlLeser.Besucher() {
            @Override
            public void kommentar(String t) {
                throw new IllegalArgumentException(MARKE);
            }
        });
        besucher.add(() -> new XmlLeser.Besucher() {
            @Override
            public void anweisung(String z, String d) {
                throw new UnsupportedOperationException(MARKE);
            }
        });
        for (java.util.function.Supplier<XmlLeser.Besucher> s : besucher) {
            RuntimeException e = org.junit.jupiter.api.Assertions.assertThrows(XmlLeser.BesucherFehler.class,
                    () -> XmlLeser.lesen(xml, s.get()));
            assertEquals(null, e.getCause());
            assertEquals(null, e.getMessage());
            assertEquals(0, e.getSuppressed().length);
            java.io.StringWriter stapel = new java.io.StringWriter();
            e.printStackTrace(new java.io.PrintWriter(stapel));
            assertFalse((e + "|" + stapel).contains(MARKE));
        }
        // ein Parserfehler bleibt M-12, auch mit einem Empfaenger, der sonst werfen wuerde
        assertEquals(Ablehnung.XML, OfficeTestHilfe.abgelehnt(() -> XmlLeser.lesen(b("<a><b></a>"), besucher.get(4)
                .get())).grund());
    }

    @Test
    void textUndAttributKennenKeinenWertInDerToStringDarstellung() {
        XmlLeser.Attribut a = new XmlLeser.Attribut("", "", "k", MARKE, 3);
        assertFalse(a.toString().contains(MARKE));
        assertTrue(new XmlLeser.Namensraum("p", "urn:" + MARKE).toString().indexOf(MARKE) < 0);
    }
}
