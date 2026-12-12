package de.skillshield.io.office;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Grenzfaelle der festen Grenzen D-5 (datei-import-stufe1 T-1, Plan Kap. 8 und Kap. 4 OF-10): je Grenze eine Datei
 * genau an der Grenze und eine bei Grenze plus eins, mit dem erwarteten Ergebnis ({@code OK} = wird verarbeitet,
 * sonst der Grund). Die Office-Grenzfaelle sind sonst gueltige Dateien des Baukastens; Fuellwerk ist unbedeutender
 * Leerraum hinter dem Wurzelelement oder ein Kommentar aus Buchstaben. {@link Fall#soll()} nennt die Messgroessen, die
 * der Selbsttest mit einem vom Produkt unabhaengigen Leser nachmisst. Hinweis zu den Textformaten (OF-10): Eine Million
 * Zeichen sind hoechstens 3.000.000 Byte UTF-8; eine Datei an der 4-MiB-Grenze besteht die Byteprufung und scheitert
 * dann an M-5. Eingefroren (Siegel); alle Daten sind erfunden.
 */
public final class Grenzfaelle {

    /** Ein Grenzfall. */
    public record Fall(String id, String art, byte[] bytes, String erwartet, Map<String, Long> soll) {
        @Override
        public String toString() {
            return "Fall[" + id + "]";
        }
    }

    static final long MIB = 1024L * 1024L;

    private Grenzfaelle() {
    }

    private static Map<String, Long> soll(Object... paare) {
        Map<String, Long> m = new LinkedHashMap<>();
        for (int i = 0; i < paare.length; i += 2) {
            m.put((String) paare[i], ((Number) paare[i + 1]).longValue());
        }
        return m;
    }

    // ------------------------------------------------------------------ Textformate

    private static byte[] ascii(int laenge, boolean zeilen) {
        byte[] b = new byte[laenge];
        Arrays.fill(b, (byte) 'a');
        if (zeilen) {
            for (int i = 79; i < laenge; i += 80) {
                b[i] = '\n';
            }
        }
        return b;
    }

    /** Die Grenzfaelle der Textformate (M-4 vor dem Dekodieren, M-5 nach dem Dekodieren). */
    public static List<Fall> text() {
        List<Fall> f = new ArrayList<>();
        f.add(new Fall("text-4mib-genau", "TEXT", ascii((int) (4 * MIB), true), "M-5",
                soll("bytes", 4 * MIB, "zeichen", 4 * MIB)));
        f.add(new Fall("text-4mib-plus-1", "TEXT", ascii((int) (4 * MIB) + 1, true), "M-4",
                soll("bytes", 4 * MIB + 1, "zeichen", 4 * MIB + 1)));
        f.add(new Fall("zeichen-1000000", "TEXT", ascii(1_000_000, true), "OK",
                soll("bytes", 1_000_000, "zeichen", 1_000_000)));
        f.add(new Fall("zeichen-1000001", "TEXT", ascii(1_000_001, true), "M-5",
                soll("bytes", 1_000_001, "zeichen", 1_000_001)));
        StringBuilder euro = new StringBuilder();
        euro.append("€".repeat(1_000_000));
        f.add(new Fall("zeichen-1000000-dreibyte", "TEXT", euro.toString().getBytes(StandardCharsets.UTF_8), "OK",
                soll("bytes", 3_000_000, "zeichen", 1_000_000)));
        StringBuilder crlf = new StringBuilder();
        while (crlf.length() < 1_000_000) {
            crlf.append("Zeile mit Zeilenende der Windows-Art").append("\r\n");
        }
        crlf.setLength(1_000_000);
        f.add(new Fall("zeichen-1000000-crlf", "TEXT", crlf.toString().getBytes(StandardCharsets.UTF_8), "OK",
                soll("bytes", 1_000_000, "zeichen", 1_000_000)));
        String paare = "😀".repeat(500_000);
        f.add(new Fall("zeichen-500000-ersatzpaare", "TEXT", paare.getBytes(StandardCharsets.UTF_8), "OK",
                soll("bytes", 2_000_000, "zeichen", 1_000_000)));
        f.add(new Fall("zeichen-500000-ersatzpaare-plus-1", "TEXT",
                (paare + "a").getBytes(StandardCharsets.UTF_8), "M-5",
                soll("bytes", 2_000_001, "zeichen", 1_000_001)));
        return f;
    }

    // ------------------------------------------------------------------ Office

    private static String padKommentar(long laenge) {
        Random r = new Random(20261211L);
        char[] alphabet = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789+/".toCharArray();
        StringBuilder b = new StringBuilder("\n<!--");
        long rest = laenge - 5 - 3;
        for (long i = 0; i < rest; i++) {
            b.append(alphabet[r.nextInt(alphabet.length)]);
        }
        return b.append("-->").toString();
    }

    private static OoxmlBaukasten.Teil teil(List<OoxmlBaukasten.Teil> teile, String name) {
        for (OoxmlBaukasten.Teil t : teile) {
            if (t.name().equals(name)) {
                return t;
            }
        }
        throw new IllegalArgumentException("Teil fehlt");
    }

    private static List<OoxmlBaukasten.Teil> ersetzt(List<OoxmlBaukasten.Teil> teile, String name, byte[] neu) {
        List<OoxmlBaukasten.Teil> liste = new ArrayList<>();
        for (OoxmlBaukasten.Teil t : teile) {
            liste.add(t.name().equals(name) ? new OoxmlBaukasten.Teil(name, neu) : t);
        }
        return liste;
    }

    private static byte[] mitLeerraum(byte[] xml, long zusatz) {
        byte[] r = Arrays.copyOf(xml, (int) (xml.length + zusatz));
        Arrays.fill(r, xml.length, r.length, (byte) ' ');
        return r;
    }

    private static List<OoxmlBaukasten.Teil> basis() {
        return BoeseArchive.entpacke(new OoxmlBaukasten.Docx().absatz("Betriebshandbuch Abrechnungsexport")
                .kopfzeile("default", "Kopf").bytes());
    }

    private static long summe(List<OoxmlBaukasten.Teil> teile) {
        long s = 0;
        for (OoxmlBaukasten.Teil t : teile) {
            s += t.daten().length;
        }
        return s;
    }

    /** Gespeichertes Archiv mit einem Fuellkommentar im Teil {@code styles.xml}, genau {@code ziel} Byte gross. */
    private static byte[] mitGroesse(long ziel) {
        List<OoxmlBaukasten.Teil> teile = basis();
        byte[] styles = teil(teile, "word/styles.xml").daten();
        long pad = ziel / 2;
        byte[] ergebnis = null;
        for (int versuch = 0; versuch < 3; versuch++) {
            byte[] komm = padKommentar(pad).getBytes(StandardCharsets.UTF_8);
            byte[] neu = new byte[styles.length + komm.length];
            System.arraycopy(styles, 0, neu, 0, styles.length);
            System.arraycopy(komm, 0, neu, styles.length, komm.length);
            BoeseArchive.Zip z = new BoeseArchive.Zip();
            for (OoxmlBaukasten.Teil t : ersetzt(teile, "word/styles.xml", neu)) {
                z.eintraege.add(new BoeseArchive.Eintrag(t.name(), t.daten()));
            }
            ergebnis = z.bytes();
            long diff = ziel - ergebnis.length;
            if (diff == 0) {
                return ergebnis;
            }
            pad += diff;
        }
        throw new IllegalStateException("Zielgroesse nicht erreicht");
    }

    private static byte[] mitEintraegen(int anzahl) {
        OoxmlBaukasten.Docx d = new OoxmlBaukasten.Docx().absatz("Betriebshandbuch Abrechnungsexport");
        int basis = BoeseArchive.entpacke(new OoxmlBaukasten.Docx().absatz("x").bytes()).size();
        // weitere Kopfzeilen-Teile (je ein Eintrag), von den Beziehungen des Haupttexts referenziert
        for (int i = 0; i < anzahl - basis; i++) {
            String name = "headerx" + i + ".xml";
            d.zusatz("word/" + name, ("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n<w:hdr xmlns:w=\""
                    + OoxmlBaukasten.W + "\"><w:p><w:r><w:t>Kopf</w:t></w:r></w:p></w:hdr>")
                    .getBytes(StandardCharsets.UTF_8),
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.header+xml");
            d.verweis("word/document.xml", OoxmlBaukasten.REL + "header", name, false);
        }
        return d.bytes();
    }

    private static byte[] mitEintragGroesse(long styles) {
        List<OoxmlBaukasten.Teil> teile = basis();
        byte[] alt = teil(teile, "word/styles.xml").daten();
        return OoxmlBaukasten.zip(ersetzt(teile, "word/styles.xml", mitLeerraum(alt, styles - alt.length)));
    }

    private static byte[] mitGesamt(long gesamt) {
        List<OoxmlBaukasten.Teil> teile = basis();
        long andere = summe(teile) - teil(teile, "word/styles.xml").daten().length
                - teil(teile, "word/fontTable.xml").daten().length;
        teile = ersetzt(teile, "word/styles.xml", mitLeerraum(teil(teile, "word/styles.xml").daten(), 16 * MIB
                - teil(teile, "word/styles.xml").daten().length));
        long rest = gesamt - andere - 16 * MIB;
        byte[] font = teil(teile, "word/fontTable.xml").daten();
        teile = ersetzt(teile, "word/fontTable.xml", mitLeerraum(font, rest - font.length));
        return OoxmlBaukasten.zip(teile);
    }

    private static byte[] mitAbsaetzen(int anzahl) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < anzahl; i++) {
            b.append("<w:p><w:r><w:t>a</w:t></w:r></w:p>");
        }
        return new OoxmlBaukasten.Docx().blockXml(b.toString()).bytes();
    }

    private static byte[] mitZeichenfolgen(int anzahl) {
        OoxmlBaukasten.Xlsx x = new OoxmlBaukasten.Xlsx();
        OoxmlBaukasten.Blatt blatt = x.blatt("Tabelle1");
        for (int i = 1; i <= anzahl; i++) {
            blatt.zelleText("A" + i, x.gemeinsam("a"));
            x.zaehleVerweis();
        }
        return x.bytes();
    }

    private static byte[] mitTiefe(int tiefe) {
        int k = tiefe - 5;
        StringBuilder b = new StringBuilder("<w:p>");
        for (int i = 0; i < k; i++) {
            b.append("<w:smartTag w:uri=\"urn:beispiel\" w:element=\"x\">");
        }
        b.append("<w:r><w:t>a</w:t></w:r>");
        for (int i = 0; i < k; i++) {
            b.append("</w:smartTag>");
        }
        return new OoxmlBaukasten.Docx().blockXml(b.append("</w:p>").toString()).bytes();
    }

    /** Die Grenzfaelle der Office-Formate (M-4, M-10, M-12). */
    public static List<Fall> office() {
        List<Fall> f = new ArrayList<>();
        f.add(new Fall("office-10mib-genau", "DOCX", mitGroesse(10 * MIB), "OK", soll("bytes", 10 * MIB)));
        f.add(new Fall("office-10mib-plus-1", "DOCX", mitGroesse(10 * MIB + 1), "M-4", soll("bytes", 10 * MIB + 1)));
        f.add(new Fall("eintraege-300", "DOCX", mitEintraegen(300), "OK", soll("eintraege", 300)));
        f.add(new Fall("eintraege-301", "DOCX", mitEintraegen(301), "M-10", soll("eintraege", 301)));
        f.add(new Fall("eintrag-16mib-genau", "DOCX", mitEintragGroesse(16 * MIB), "OK",
                soll("entpacktMax", 16 * MIB)));
        f.add(new Fall("eintrag-16mib-plus-1", "DOCX", mitEintragGroesse(16 * MIB + 1), "M-10",
                soll("entpacktMax", 16 * MIB + 1)));
        f.add(new Fall("gesamt-32mib-genau", "DOCX", mitGesamt(32 * MIB), "OK", soll("entpacktGesamt", 32 * MIB)));
        f.add(new Fall("gesamt-32mib-plus-1", "DOCX", mitGesamt(32 * MIB + 1), "M-10",
                soll("entpacktGesamt", 32 * MIB + 1)));
        f.add(new Fall("einheiten-docx-100000", "DOCX", mitAbsaetzen(100_000), "OK", soll("einheiten", 100_000 + 0)));
        f.add(new Fall("einheiten-docx-100001", "DOCX", mitAbsaetzen(100_001), "M-10", soll("einheiten", 100_001)));
        f.add(new Fall("einheiten-xlsx-100000", "XLSX", mitZeichenfolgen(100_000), "OK", soll("einheiten", 100_000)));
        f.add(new Fall("einheiten-xlsx-100001", "XLSX", mitZeichenfolgen(100_001), "M-10", soll("einheiten", 100_001)));
        f.add(new Fall("tiefe-100", "DOCX", mitTiefe(100), "OK", soll("tiefe", 100)));
        f.add(new Fall("tiefe-101", "DOCX", mitTiefe(101), "M-12", soll("tiefe", 101)));
        return f;
    }
}
