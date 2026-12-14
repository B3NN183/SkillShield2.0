package de.skillshield.io.pdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.pdf.PdfBaukasten.Schrift;
import de.skillshield.io.pdf.PdfBaukasten.Seite;
import de.skillshield.io.pdf.PdfMessEngines.TextDurchgang;
import de.skillshield.io.pdf.PdfMessEngines.ZeichenDurchgang;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Vorab-Messungen am echten PDFBox-JAR 3.0.5 (datei-import-pdf T-1, Plan Kap. 13, V-1 bis V-17 ausser V-4, V-5, V-11,
 * V-14, die in der zweiten JVM der Module app gemessen werden, und V-7, V-17, die {@code PdfVorabKorpusMessungTest}
 * misst). Jede Messung haelt fest, was die Bibliothek tut, und pinnt es mit Assertions auf die Version 3.0.5; der
 * Bericht geht nach {@code target/datei-messung/pdf-vorab-messung.txt}, die Zusammenfassung steht in
 * {@code docs/features/datei-import-pdf/messung-t1.txt}. Alle Daten sind erfunden. Die Schriftzuordnung der Bibliothek
 * ist vor jeder Messung durch {@link PdfSchriftMapper} ersetzt (V-4): Die Standardzuordnung wuerde die Systemschriften
 * des Rechners (auch im Benutzerprofil) lesen und einen Zwischenspeicher im Benutzerordner anlegen; sie wird hier nie
 * aufgerufen. Nichts hier schreibt ausserhalb von {@code target}.
 */
class PdfVorabMessungTest {

    private static final PdfMessHilfe.Bericht BERICHT = new PdfMessHilfe.Bericht("pdf-vorab-messung.txt");

    @BeforeAll
    static void vorbereiten() {
        PdfSchriftMapper.installieren();
    }

    @AfterAll
    static void schreiben() {
        BERICHT.schreibe();
    }

    static String marke(int nr) {
        return String.format(Locale.ROOT, "lecktest-%02d@example.org", nr);
    }

    private static String zeichen(String s) {
        StringBuilder b = new StringBuilder();
        s.codePoints().forEach(c -> b.append(c < 0x7F && c >= 0x20 ? String.valueOf((char) c)
                : String.format("<U+%04X>", c)));
        return b.toString();
    }

    private static byte[] ascii(String s) {
        return s.getBytes(StandardCharsets.ISO_8859_1);
    }

    // ------------------------------------------------------------------------------------------------- V-1

    /** Haengt eine inkrementelle Aenderung an (Objekt {@code nr} neu, eigene Querverweistabelle mit /Prev). */
    private static byte[] inkrementell(byte[] basis, int nr, String strominhalt) {
        String s = new String(basis, StandardCharsets.ISO_8859_1);
        int p = s.lastIndexOf("startxref");
        long prev = Long.parseLong(s.substring(p + 10, s.indexOf('\n', p + 10)).trim());
        int q = s.indexOf("/Size ");
        int size = Integer.parseInt(s.substring(q + 6, s.indexOf(' ', q + 6)));
        ByteArrayOutputStream a = new ByteArrayOutputStream();
        a.writeBytes(basis);
        long off = a.size();
        byte[] inhalt = ascii(strominhalt);
        a.writeBytes(ascii(nr + " 0 obj\n<< /Length " + inhalt.length + " >>\nstream\n"));
        a.writeBytes(inhalt);
        a.writeBytes(ascii("\nendstream\nendobj\n"));
        long xref = a.size();
        a.writeBytes(ascii("xref\n" + nr + " 1\n" + String.format("%010d 00000 n \n", off)));
        a.writeBytes(ascii("trailer\n<< /Size " + size + " /Root 1 0 R /Prev " + prev + " >>\nstartxref\n" + xref
                + "\n%%EOF\n"));
        return a.toByteArray();
    }

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] r = java.util.Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, r, a.length, b.length);
        return r;
    }

    /** Streng laden und lesen: {@code geladen} oder der Klassenname der Ausnahme. */
    private static String streng(byte[] b) {
        try (PDDocument d = PdfMessHilfe.streng(b)) {
            return PdfMessHilfe.text(d).contains("Marke") ? "geladen und gelesen" : "geladen";
        } catch (IOException | RuntimeException e) {
            return e.getClass().getSimpleName();
        }
    }

    private static byte[] startxrefZerstoert(byte[] b) {
        String s = new String(b, StandardCharsets.ISO_8859_1);
        int p = s.lastIndexOf("startxref");
        return ascii(s.substring(0, p) + "startxref\n7\n%%EOF\n");
    }

    @Test
    void v1_strengesLadenOhneReparatur() throws IOException {
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().zeile(50, 700, 12, "Marke " + marke(1));
        byte[] gueltig = k.bytes();
        assertTrue(PdfMessHilfe.text(gueltig).contains(marke(1)));
        // Querverweisstrom mit Objektstrom, gepackt: laedt ebenfalls streng
        PdfBaukasten k2 = PdfBaukasten.neu().flate(true).xrefStrom(true);
        k2.seite().zeile(50, 700, 12, "Marke " + marke(2));
        assertTrue(PdfMessHilfe.text(k2.bytes()).contains(marke(2)), "Querverweisstrom + Objektstrom streng lesbar");

        // (a) falsche Offsets in der Tabelle: nachsichtig repariert, streng abgelehnt
        String s = new String(gueltig, StandardCharsets.ISO_8859_1);
        int x = s.lastIndexOf("xref\n0 ");
        int eintrag1 = s.indexOf('\n', s.indexOf('\n', x) + 1) + 1;          // Zeile von Objekt 0
        int obj1 = eintrag1 + 20;                                             // Zeile von Objekt 1
        byte[] kaputt = gueltig.clone();
        byte[] falsch = ascii("0000000999");
        System.arraycopy(falsch, 0, kaputt, obj1, 10);
        String strengFehler = "keiner";
        try (PDDocument d = PdfMessHilfe.streng(kaputt)) {
            strengFehler = "geladen";
        } catch (IOException e) {
            strengFehler = e.getClass().getSimpleName();
        }
        String nachsichtigText;
        try (PDDocument d = PdfMessHilfe.nachsichtig(kaputt)) {
            nachsichtigText = PdfMessHilfe.text(d).contains(marke(1)) ? "repariert, Marke gelesen"
                    : "geladen ohne Marke";
        } catch (IOException e) {
            nachsichtigText = "Fehler " + e.getClass().getSimpleName();
        }
        BERICHT.zeile("V-1 (a) falscher Eintrag der Querverweistabelle: streng=" + strengFehler + "; nachsichtig="
                + nachsichtigText);
        assertTrue(!"geladen".equals(strengFehler), "streng lehnt falschen Querverweis ab");
        assertEquals("repariert, Marke gelesen", nachsichtigText, "nachsichtig repariert (zum Vergleich)");

        // (b) zerstoertes startxref
        byte[] ohneStart = startxrefZerstoert(gueltig);
        String strengB;
        try (PDDocument d = PdfMessHilfe.streng(ohneStart)) {
            strengB = "geladen";
        } catch (IOException e) {
            strengB = e.getClass().getSimpleName();
        }
        String nachB;
        try (PDDocument d = PdfMessHilfe.nachsichtig(ohneStart)) {
            nachB = PdfMessHilfe.text(d).contains(marke(1)) ? "repariert, Marke gelesen" : "geladen ohne Marke";
        } catch (IOException e) {
            nachB = "Fehler " + e.getClass().getSimpleName();
        }
        BERICHT.zeile("V-1 (b) zerstoertes startxref: streng=" + strengB + "; nachsichtig=" + nachB);
        assertTrue(!"geladen".equals(strengB));

        // (c) zwei Fassungen: gueltige Aenderung liest die neue; zerstoertes Ende liest nachsichtig irgendeine
        byte[] zwei = inkrementell(gueltig, 8, PdfBaukasten.bt("F1", 12, 50, 700, "(NEU " + marke(3) + ")") + "\n");
        String neu = PdfMessHilfe.text(zwei);
        assertTrue(neu.contains(marke(3)) && !neu.contains(marke(1)), "gueltige Aenderung: neue Fassung");
        byte[] zweiKaputt = startxrefZerstoert(zwei);
        String strengC;
        try (PDDocument d = PdfMessHilfe.streng(zweiKaputt)) {
            strengC = "geladen";
        } catch (IOException e) {
            strengC = e.getClass().getSimpleName();
        }
        String nachC;
        try (PDDocument d = PdfMessHilfe.nachsichtig(zweiKaputt)) {
            String t = PdfMessHilfe.text(d);
            nachC = (t.contains(marke(1)) ? "ALTE Marke" : "") + (t.contains(marke(3)) ? " NEUE Marke" : "");
        } catch (IOException e) {
            nachC = "Fehler " + e.getClass().getSimpleName();
        }
        BERICHT.zeile("V-1 (c) zwei Fassungen, zerstoertes Ende: streng=" + strengC + "; nachsichtig liest: " + nachC);
        assertTrue(!"geladen".equals(strengC));
        // (d) Fassungen, Daten nach %%EOF: streng
        byte[] hinten = new byte[gueltig.length + 8];
        System.arraycopy(gueltig, 0, hinten, 0, gueltig.length);
        System.arraycopy(ascii("MUELL123"), 0, hinten, gueltig.length, 8);
        String strengD;
        try (PDDocument d = PdfMessHilfe.streng(hinten)) {
            strengD = "geladen (Daten nach %%EOF werden von der Bibliothek hingenommen)";
        } catch (IOException e) {
            strengD = e.getClass().getSimpleName();
        }
        BERICHT.zeile("V-1 (d) Daten nach %%EOF: streng=" + strengD);
        // (e) Kopf: ein Byte davor, falsche Version, Text statt PDF
        String vorKopf = streng(concat(ascii("X"), gueltig));
        String falscheVersion = streng(ascii(new String(gueltig, StandardCharsets.ISO_8859_1).replace("%PDF-1.7",
                "%PDF-3.0")));
        String kein = streng(ascii("das ist keine PDF-Datei, nur Text"));
        BERICHT.zeile("V-1 (e) Kopf: ein Byte vor %PDF-: " + vorKopf + "; %PDF-3.0: " + falscheVersion
                + "; Text statt PDF: " + kein);
        BERICHT.zeile("V-1 Ergebnis: PDFParser.parse(false) vorhanden; streng lehnt (a) (b) (c) ab. Die Bibliothek "
                + "prueft Kopf, Ende und Daten nach %%EOF nicht streng; das bleibt der Vorpruefung (D-15)");
    }

    // ------------------------------------------------------------------------------------------------- V-2

    @Test
    void v2_entpackenOhneGroessengrenze() throws IOException {
        int polster = 64 << 20;
        PdfBaukasten k = PdfBaukasten.neu().flate(true);
        k.seite().zeile(50, 700, 12, "Marke " + marke(4)).polster(polster);
        byte[] inhaltsbombe = k.bytes();
        long t0 = System.nanoTime();
        String t;
        try (PDDocument d = PdfMessHilfe.streng(inhaltsbombe)) {
            t = PdfMessHilfe.text(d);
        }
        long ms = (System.nanoTime() - t0) / 1_000_000;
        BERICHT.zeile("V-2 Inhaltsstrom 64 MiB entpackt (Datei " + inhaltsbombe.length + " Byte): Text gelesen in " + ms
                + " ms, ohne Abbruch");
        assertTrue(t.contains(marke(4)), "Bibliothek entpackt 64 MiB ohne Grenze und liest den Text");

        PdfBaukasten k2 = PdfBaukasten.neu().flate(true).xrefStrom(true).objstmPolster(polster);
        k2.seite().zeile(50, 700, 12, "Marke " + marke(5));
        byte[] objstmBombe = k2.bytes();
        t0 = System.nanoTime();
        long nachLaden;
        try (PDDocument d = PdfMessHilfe.streng(objstmBombe)) {
            nachLaden = (System.nanoTime() - t0) / 1_000_000;
            assertNotNull(d.getDocumentCatalog());
        }
        long gesamt = (System.nanoTime() - t0) / 1_000_000;
        BERICHT.zeile("V-2 Objektstrom 64 MiB entpackt (Datei " + objstmBombe.length + " Byte): Laden bis Katalog "
                + nachLaden + " ms (Laden ohne Lesen des Textes), insgesamt " + gesamt + " ms");
        // Vergleich: dieselbe Datei ohne Polster
        PdfBaukasten k3 = PdfBaukasten.neu().flate(true).xrefStrom(true);
        k3.seite().zeile(50, 700, 12, "Marke " + marke(5));
        long t1 = System.nanoTime();
        try (PDDocument d = PdfMessHilfe.streng(k3.bytes())) {
            assertNotNull(d.getDocumentCatalog());
        }
        long klein = (System.nanoTime() - t1) / 1_000_000;
        BERICHT.zeile("V-2 Vergleich Objektstrom ohne Polster: " + klein + " ms (Das Laden entpackt den Objektstrom "
                + (nachLaden > klein * 5 + 10 ? "schon beim Laden" : "nicht erkennbar beim Laden") + ")");
        assertTrue(nachLaden > klein, "Objektstrom wird beim Laden (nicht erst beim Text) entpackt");
    }

    @Test
    void v2v3_bilderWerdenNichtEntpacktUndDoLaesstSichErsetzen() throws IOException {
        int polster = 64 << 20;
        byte[] spaces = new byte[polster];
        java.util.Arrays.fill(spaces, (byte) 0);
        PdfBaukasten k = PdfBaukasten.neu();
        int bild = k.strom("/Type /XObject /Subtype /Image /Width 100000 /Height 100000 /ColorSpace /DeviceGray "
                + "/BitsPerComponent 8", spaces, true);
        k.seite().roh(PdfBaukasten.cm(400, 400, 50, 300) + " /Im1 Do Q")
                .ressourcen("/XObject << /Im1 " + bild + " 0 R >>")
                .zeile(50, 700, 12, "Marke " + marke(6));
        byte[] bombe = k.bytes();
        long t0 = System.nanoTime();
        String text;
        try (PDDocument d = PdfMessHilfe.streng(bombe)) {
            text = PdfMessHilfe.text(d);
        }
        long ms = (System.nanoTime() - t0) / 1_000_000;
        assertTrue(text.contains(marke(6)));
        BERICHT.zeile("V-2 Bild 100000 x 100000 mit 64 MiB Flate-Strom, Standard-Textauszug: " + ms + " ms "
                + "(Bildobjekt wird nicht entpackt)");
        assertTrue(ms < 5000, "Standard-Textauszug entpackt das Bild nicht: " + ms + " ms");

        // JPX: die Bibliothek entpackt es schon beim Bauen des Bildobjekts (Ausnahme laut Plan)
        PdfBaukasten j = PdfBaukasten.neu();
        int jpx = j.strom("/Type /XObject /Subtype /Image /Width 10 /Height 10 /ColorSpace /DeviceGray "
                + "/BitsPerComponent 8 /Filter /JPXDecode", ascii("kein JPX-Strom, nur Bytes"), false);
        j.seite().roh(PdfBaukasten.cm(100, 100, 50, 300) + " /Im1 Do Q")
                .ressourcen("/XObject << /Im1 " + jpx + " 0 R >>")
                .zeile(50, 700, 12, "Marke " + marke(7));
        byte[] jpxDatei = j.bytes();
        String standardJpx;
        try {
            standardJpx = PdfMessHilfe.text(jpxDatei).contains(marke(7)) ? "Text gelesen" : "kein Text";
        } catch (IOException | RuntimeException e) {
            standardJpx = "Ausnahme " + e.getClass().getSimpleName();
        }
        BERICHT.zeile("V-2 JPX-Bild mit Muellbytes, Standard-Textauszug: " + standardJpx);
        // JPX nach Flate mit 64-MiB-Bombe: wird der Strom schon beim Bauen des Bildobjekts entpackt?
        PdfBaukasten jb = PdfBaukasten.neu();
        int jbomb = jb.strom("/Type /XObject /Subtype /Image /Width 100000 /Height 100000 /ColorSpace /DeviceGray "
                + "/BitsPerComponent 8 /Filter [/FlateDecode /JPXDecode]", PdfBaukasten.flate(new byte[polster]),
                false);
        jb.seite().roh(PdfBaukasten.cm(100, 100, 50, 300) + " /Im1 Do Q")
                .ressourcen("/XObject << /Im1 " + jbomb + " 0 R >>")
                .zeile(50, 700, 12, "Marke " + marke(7));
        byte[] jpxBombe = jb.bytes();
        long tj = System.nanoTime();
        String jpxErgebnis;
        try {
            jpxErgebnis = PdfMessHilfe.text(jpxBombe).contains(marke(7)) ? "Text gelesen" : "kein Text";
        } catch (IOException | RuntimeException e) {
            jpxErgebnis = "Ausnahme " + e.getClass().getSimpleName();
        }
        long jms = (System.nanoTime() - tj) / 1_000_000;
        BERICHT.zeile("V-2 Bild mit Filterkette Flate+JPX (64 MiB Flate-Bombe), Standard-Textauszug: " + jpxErgebnis
                + " in " + jms + " ms (zum Vergleich Bild ohne JPX: " + ms + " ms)");

        // V-3: ersetztes Do: kein Bildobjekt, kein Entpacken, Zaehlen und Flaeche
        try (PDDocument d = PdfMessHilfe.streng(bombe)) {
            TextDurchgang td = new TextDurchgang(true);
            long t1 = System.nanoTime();
            String text2 = td.lies(d);
            long ms2 = (System.nanoTime() - t1) / 1_000_000;
            assertTrue(text2.contains(marke(6)));
            assertEquals(1, td.bild.bilder, "Bild gezaehlt");
            assertEquals(160000.0, td.bild.groessteFlaeche, 1.0, "Flaeche aus der Lage-Matrix");
            BERICHT.zeile("V-3 ersetztes Do: Bilder=" + td.bild.bilder + ", Flaeche=" + td.bild.groessteFlaeche + ", "
                    + ms2 + " ms");
        }
        try (PDDocument d = PdfMessHilfe.streng(jpxDatei)) {
            TextDurchgang td = new TextDurchgang(true);
            String text3 = td.lies(d);
            assertTrue(text3.contains(marke(7)), "mit ersetztem Do auch JPX-Bild ohne Ausnahme");
            assertEquals(1, td.bild.bilder);
            BERICHT.zeile("V-3 ersetztes Do bei JPX-Bild mit Muellbytes: gezaehlt, keine Ausnahme");
        }
        // Zeichen-Durchgang (PDFStreamEngine mit Positivliste)
        try (PDDocument d = PdfMessHilfe.streng(bombe)) {
            ZeichenDurchgang zd = new ZeichenDurchgang();
            zd.seite(d.getPage(0));
            assertEquals(1, zd.bild.bilder);
            assertEquals(160000.0, zd.bild.groessteFlaeche, 1.0);
            BERICHT.zeile("V-3 Zeichen-Durchgang (PDFStreamEngine, addOperator): Bilder=" + zd.bild.bilder
                    + ", Flaeche=" + zd.bild.groessteFlaeche + " von " + (595 * 842) + " (Seite)");
        }
        // Inline-Bild
        PdfBaukasten ib = PdfBaukasten.neu();
        ib.seite().roh(PdfBaukasten.cm(300, 300, 10, 10) + " BI /W 2 /H 2 /CS /G /BPC 8 ID abcd EI Q");
        try (PDDocument d = PdfMessHilfe.streng(ib.bytes())) {
            ZeichenDurchgang zd = new ZeichenDurchgang();
            zd.seite(d.getPage(0));
            assertEquals(1, zd.inlineBilder, "BI ist ersetzbar und wird gezaehlt");
        }
        BERICHT.zeile("V-3 Ergebnis: addOperator ersetzt Operatoren (Do, BI), processPage ohne Darstellung nutzbar; "
                + "PDFStreamEngine ist ohne Rendern verwendbar");
    }

    @Test
    void v3_farboperatorenUndKaputtesFarbprofil() throws IOException {
        PdfBaukasten k = PdfBaukasten.neu();
        int icc = k.strom("/N 3 /Alternate /DeviceRGB", ascii("das ist kein ICC-Profil, nur Bytes"), false);
        k.seite().ressourcen("/ColorSpace << /Cs1 [/ICCBased " + icc + " 0 R] >>")
                .roh("/Cs1 cs 0.5 0.5 0.5 sc")
                .zeile(50, 700, 12, "Marke " + marke(8));
        byte[] datei = k.bytes();
        String standard;
        try {
            standard = PdfMessHilfe.text(datei).contains(marke(8)) ? "Text gelesen" : "kein Text";
        } catch (IOException | RuntimeException e) {
            standard = "Ausnahme " + e.getClass().getSimpleName();
        }
        BERICHT.zeile("V-3 kaputtes ICC-Profil, Standard-Textauszug: " + standard);
        try (PDDocument d = PdfMessHilfe.streng(datei)) {
            TextDurchgang td = new TextDurchgang(true);
            assertTrue(td.lies(d).contains(marke(8)));
        }
        BERICHT.zeile("V-3 kaputtes ICC-Profil, Farboperatoren uebersprungen: Text gelesen, keine Ausnahme");
    }

    // ------------------------------------------------------------------------------------------------- V-6

    @Test
    void v6_extraktorUndVerborgenerText() throws IOException {
        PdfBaukasten k = PdfBaukasten.neu();
        int bild = k.strom("/Type /XObject /Subtype /Image /Width 1 /Height 1 /ColorSpace /DeviceGray "
                + "/BitsPerComponent 8", new byte[] {(byte) 128}, false);
        int ocg = k.objekt("<< /Type /OCG /Name (Ebene) >>");
        k.katalogZusatz("/OCProperties << /OCGs [" + ocg + " 0 R] /D << /OFF [" + ocg + " 0 R] /Order [" + ocg
                + " 0 R] >> >>");
        Seite s = k.seite();
        s.ressourcen("/XObject << /Im1 " + bild + " 0 R >> /Properties << /MC0 " + ocg + " 0 R >>");
        s.zeile(50, 800, 12, "sichtbar " + marke(10));
        s.roh("1 1 1 rg");
        s.zeile(50, 780, 12, "weiss " + marke(11));
        s.roh("0 g");
        s.roh("3 Tr");
        s.zeile(50, 760, 12, "unsichtbar " + marke(12));
        s.roh("0 Tr");
        s.zeile(50, 740, 1, "klein " + marke(13));
        s.zeile(-600, 720, 12, "links " + marke(14));
        s.zeile(900, 700, 12, "rechts " + marke(15));
        s.zeile(50, 950, 12, "oben " + marke(16));
        s.zeile(50, -80, 12, "unten " + marke(17));
        s.zeile(50, 600, 12, "hinterBild " + marke(18));
        s.roh(PdfBaukasten.cm(595, 100, 0, 560) + " /Im1 Do Q");
        s.zeile(50, 500, 12, "hinterRechteck " + marke(19));
        s.roh("1 g 40 480 400 40 re f 0 g");
        s.roh("/OC /MC0 BDC");
        s.zeile(50, 400, 12, "ebeneAus " + marke(20));
        s.roh("EMC");
        k.seite().drehung(90).zeile(50, 700, 12, "gedreht " + marke(21));
        byte[] datei = k.bytes();
        String text = PdfMessHilfe.text(datei);
        StringBuilder b = new StringBuilder("V-6 verborgener Text im Standard-Textauszug:");
        String[] namen = {"sichtbar", "weiss", "unsichtbar", "klein(Groesse 1)", "links ausserhalb",
            "rechts ausserhalb", "oben ausserhalb", "unten ausserhalb", "hinter Bild", "hinter Rechteck",
            "ausgeschaltete Ebene", "gedrehte Seite"};
        for (int i = 0; i < namen.length; i++) {
            b.append(' ').append(namen[i]).append('=').append(text.contains(marke(10 + i)) ? "gelesen" : "FEHLT");
        }
        BERICHT.zeile(b.toString());
        // AK-12 verlangt die ersten fuenf (sichtbar, weiss, unsichtbar, Groesse 1, hinter Bild/Rechteck); die
        // Grenzfaelle des Plans (ausserhalb, ausgeschaltete Ebene, gedrehte Seite) werden von PDFBox 3.0.5 ebenfalls
        // gelesen: das ist hier als Ist-Verhalten dieser Version festgehalten (mehr Text gelesen = mehr geschuetzt).
        for (int nr = 10; nr <= 21; nr++) {
            assertTrue(text.contains(marke(nr)), "Marke " + nr + " (" + namen[nr - 10] + ") wird gelesen");
        }
        BERICHT.zeile("V-6 Hinweis: auch die Grenzfaelle des Plans (D-12) werden von 3.0.5 gelesen (Ist-Verhalten)");
        // mit dem Text-Durchgang (ersetztes Do, Haken) gleich
        try (PDDocument d = PdfMessHilfe.streng(datei)) {
            TextDurchgang td = new TextDurchgang(true);
            String t2 = td.lies(d);
            assertEquals(text, t2, "Text-Durchgang mit ersetztem Do liefert denselben Text");
        }
    }

    @Test
    void v6_tabelleKopfFussZeilenUndSonderzeichen() throws IOException {
        // AK-10: Beschriftung und Wert auf derselben Grundlinie, genau ein Leerzeichen dazwischen
        String ticket = DateiTestHilfe.kernText("geheimnis/referenz-ticket.txt");
        List<String[]> zellen = new ArrayList<>();
        List<String> erwartet = new ArrayList<>();
        for (String zeile : ticket.split("\n")) {
            int i = zeile.indexOf(": ");
            if (i > 0 && i < 20 && !zeile.startsWith("Seit") && !zeile.startsWith("Tempor")) {
                zellen.add(new String[] {zeile.substring(0, i + 1), zeile.substring(i + 2)});
                erwartet.add(zeile);
            }
        }
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().groesse(1400, 842).tabelle(new double[] {50, 150}, 800, 20, 10, zellen.toArray(new String[0][]));
        String text = PdfMessHilfe.text(k.bytes());
        List<String> ist = new ArrayList<>();
        for (String z : text.split("\n")) {
            if (!z.isEmpty()) {
                ist.add(z);
            }
        }
        BERICHT.zeile("V-6 AK-10 Tabelle (" + erwartet.size() + " Zeilen aus dem Referenz-Ticket, Beschriftung links, "
                + "Wert rechts): Zeilen gleich der einzeiligen Fassung = " + ist.equals(erwartet));
        for (int i = 0; i < Math.max(ist.size(), erwartet.size()); i++) {
            String a = i < erwartet.size() ? erwartet.get(i) : "";
            String b = i < ist.size() ? ist.get(i) : "";
            if (!a.equals(b)) {
                int p = 0;
                while (p < a.length() && p < b.length() && a.charAt(p) == b.charAt(p)) {
                    p++;
                }
                BERICHT.zeile("V-6 AK-10 Zeile " + i + " weicht ab ab Zeichen " + p + ": erwartet "
                        + zeichen(a.substring(Math.min(p, a.length()), Math.min(p + 6, a.length()))) + " gelesen "
                        + zeichen(b.substring(Math.min(p, b.length()), Math.min(p + 6, b.length()))));
            }
        }
        assertEquals(erwartet.size(), ist.size(), "gleiche Zeilenzahl");
        PdfPruefLese.gleich(erwartet, ist, "AK-10: jede Tabellenzeile ist zeichengleich der einzeiligen Fassung");

        // AK-11: Kopf- und Fusszeile an ihrer Stelle, in Leserichtung von oben nach unten
        PdfBaukasten h = PdfBaukasten.neu();
        for (int i = 1; i <= 3; i++) {
            h.seite().zeile(50, 20, 10, "Seite " + i + " von 3").zeile(50, 500, 12, "Inhalt " + i)
                    .zeile(50, 820, 10, "Kopf " + i);
        }
        String ht = PdfMessHilfe.text(h.bytes());
        assertTrue(ht.indexOf("Kopf 1") < ht.indexOf("Inhalt 1") && ht.indexOf("Inhalt 1") < ht.indexOf("Seite 1 von 3")
                && ht.indexOf("Seite 1 von 3") < ht.indexOf("Kopf 2"), "Kopf, Inhalt, Fuss je Seite in Leserichtung");
        BERICHT.zeile("V-6 AK-11 Kopf/Fuss: Reihenfolge je Seite Kopf, Inhalt, Fuss; Text je Seite: "
                + zeichen(ht.replace("\n", "|")));

        // Ligaturen und Sonderzeichen ueber Type0/ToUnicode
        String sonder = "Geﬁl te­r​x 😀 äöüß ﬂ ﬃ é";
        PdfBaukasten sk = PdfBaukasten.neu();
        sk.seite().zeile(50, 700, 12, sonder, Schrift.TYPE0);
        String st = PdfMessHilfe.text(sk.bytes());
        String gelesen = st.replace("\n", "");
        BERICHT.zeile("V-6 Sonderzeichen ueber ToUnicode: eingegeben " + zeichen(sonder));
        BERICHT.zeile("V-6 Sonderzeichen ueber ToUnicode: gelesen    " + zeichen(gelesen));
        BERICHT.zeile("V-6 Sonderzeichen unveraendert = " + sonder.equals(gelesen));
        // Ist-Verhalten 3.0.5: nur die Ligaturen werden aufgeloest, alles andere bleibt zeichengleich
        String erwartetGelesen = sonder.replace("ﬁ", "fi").replace("ﬂ", "fl").replace("ﬃ", "ffi");
        assertFalse(sonder.equals(gelesen), "V-6: Ligaturen werden vom Extraktor veraendert");
        assertEquals(erwartetGelesen, gelesen, "V-6: ausser den Ligaturen bleibt jedes Zeichen gleich");
    }

    // ------------------------------------------------------------------------------------------------- V-8

    @Test
    void v8_glyphenOhneZuordnungSindImHakenErkennbar() throws IOException {
        PdfBaukasten k = PdfBaukasten.neu();
        int diff = k.objekt("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding << /Type /Encoding "
                + "/Differences [65 /xyzzy /plugh] >> >>");
        k.schriftZusatz("/F3 " + diff + " 0 R");
        Seite s = k.seite();
        s.zeile(50, 700, 12, "ab�cd", Schrift.TYPE0);
        s.roh(PdfBaukasten.bt("F2", 12, 50, 650, "<00FF00FE>"));
        s.roh(PdfBaukasten.bt("F3", 12, 50, 600, "(ABC)"));
        byte[] datei = k.bytes();
        try (PDDocument d = PdfMessHilfe.streng(datei)) {
            org.apache.pdfbox.pdmodel.font.PDFont f3 = d.getPage(0).getResources()
                    .getFont(COSName.getPDFName("F3"));
            org.apache.pdfbox.pdmodel.font.PDSimpleFont sf = (org.apache.pdfbox.pdmodel.font.PDSimpleFont) f3;
            for (int code = 65; code <= 67; code++) {
                String name = sf.getEncoding() == null ? "(keine Kodierung)" : sf.getEncoding().getName(code);
                BERICHT.zeile("V-8 einfache Schrift Code " + code + ": Glyphenname " + name + ", toUnicode="
                        + zeichen(String.valueOf(f3.toUnicode(code))) + ", Glyphenliste="
                        + zeichen(String.valueOf(sf.getGlyphList().toUnicode(name))) + ", Klasse "
                        + f3.getClass().getSimpleName());
            }
            TextDurchgang td = new TextDurchgang(true);
            String t = td.lies(d);
            BERICHT.zeile("V-8 Glyphenliste: " + td.glyphLog);
            BERICHT.zeile("V-8 Glyphen=" + td.glyphen + ", mit Text=" + td.gutMitText + ", ohne Zuordnung(null/leer)="
                    + td.ohneZuordnung + ", U+FFFD=" + td.ersatzzeichen + ", privat=" + td.privat
                    + "; Ausgabe: " + zeichen(t.replace("\n", "|")));
            BERICHT.zeile("V-8 davon Codes einer Type0-Schrift mit ToUnicode, aber ohne Eintrag fuer den Code "
                    + "(toUnicode() liefert dort den Code selbst, nie null; nur ueber die eigene CMap erkannt): "
                    + td.ohneZuordnungEinfach);
            assertEquals(2, td.ohneZuordnungEinfach, "Codes 255 und 254 fehlen in der ToUnicode-CMap");
            assertEquals(2 + 2, td.ohneZuordnung, "zwei fehlende CMap-Eintraege, zwei unbekannte Glyphennamen");
            assertEquals(1, td.ersatzzeichen);
            assertEquals(1, td.privat);
        }
        // zusammengesetzte Schrift ganz ohne ToUnicode
        PdfBaukasten o = PdfBaukasten.neu().ohneToUnicode(true);
        o.seite().zeile(50, 700, 12, "abc", Schrift.TYPE0);
        try (PDDocument d = PdfMessHilfe.streng(o.bytes())) {
            TextDurchgang td = new TextDurchgang(true);
            String t = td.lies(d);
            BERICHT.zeile("V-8 Type0 ganz ohne ToUnicode: Glyphen " + td.glyphLog + ", ohne Zuordnung="
                    + td.ohneZuordnung + ", Ausgabe " + zeichen(t.replace("\n", "|")));
            // Code 3 ist die Leerzeichen-Glyphe der Ersatzschrift (Identity-Zuordnung), die anderen sind null
            assertTrue(td.ohneZuordnung >= 2, "ohne ToUnicode ist toUnicode() null und wird gezaehlt");
            assertFalse(t.contains("a"), "der Text der Pruefdatei erscheint nicht");
        }
    }

    // ------------------------------------------------------------------------------------------------- V-9

    @Test
    void v9_seitenHakenSindUeberschreibbar() throws IOException {
        PdfBaukasten k = PdfBaukasten.neu().flate(true);
        for (int i = 1; i <= 3; i++) {
            k.seite().zeile(50, 700, 12, "Seite" + i + " " + marke(30 + i)).zeile(50, 680, 12, "zweite Zeile " + i);
        }
        try (PDDocument d = PdfMessHilfe.streng(k.bytes())) {
            TextDurchgang td = new TextDurchgang(false);
            String gesamt = td.lies(d);
            assertEquals(3, td.seitenTexte.size());
            assertEquals(gesamt, String.join("", td.seitenTexte), "Seitentexte ergeben den Gesamttext");
            assertTrue(td.seitenTexte.get(1).contains(marke(32)) && !td.seitenTexte.get(1).contains(marke(31)));
            BERICHT.zeile("V-9 startPage/endPage ueberschreibbar: 3 Seitentexte, Summe = Gesamttext; Seitentext 2 = "
                    + zeichen(td.seitenTexte.get(1).replace("\n", "|")));
        }
    }

    // ------------------------------------------------------------------------------------------------- V-10

    private static String tiefeZeile(String was, PdfMessHilfe.Lauf l) {
        return "V-10 Verschachtelung " + was + ": " + l.ergebnis() + " (" + l.millis() + " ms)";
    }

    private static String tiefe(int n) {
        return "[".repeat(n) + "]".repeat(n);
    }

    @Test
    void v10_tiefeVerschachtelungUndBoeseDateien() throws IOException {
        PdfMessHilfe.Lauf inhalt = ohneSteckenbleiben(() -> {
            PdfBaukasten k = PdfBaukasten.neu();
            k.seite().roh(tiefe(10_000)).zeile(50, 700, 12, "Marke " + marke(40));
            return PdfMessHilfe.text(k.bytes()).contains(marke(40)) ? "gelesen" : "kein Text";
        });
        BERICHT.zeile(tiefeZeile("10000 im Inhaltsstrom", inhalt));
        PdfMessHilfe.Lauf inhalt2 = ohneSteckenbleiben(() -> {
            PdfBaukasten k = PdfBaukasten.neu();
            k.seite().roh(tiefe(200_000)).zeile(50, 700, 12, "Marke " + marke(41));
            return PdfMessHilfe.text(k.bytes()).contains(marke(41)) ? "gelesen" : "kein Text";
        });
        BERICHT.zeile(tiefeZeile("200000 im Inhaltsstrom", inhalt2));
        PdfMessHilfe.Lauf objekt = ohneSteckenbleiben(() -> {
            PdfBaukasten k = PdfBaukasten.neu();
            k.seite().seitenZusatz("/X " + tiefe(10_000)).zeile(50, 700, 12, "Marke " + marke(42));
            return PdfMessHilfe.text(k.bytes()).contains(marke(42)) ? "gelesen" : "kein Text";
        });
        BERICHT.zeile(tiefeZeile("10000 in einem Objekt", objekt));
        PdfMessHilfe.Lauf objekt2 = ohneSteckenbleiben(() -> {
            PdfBaukasten k = PdfBaukasten.neu();
            k.seite().seitenZusatz("/X " + tiefe(200_000)).zeile(50, 700, 12, "Marke " + marke(43));
            return PdfMessHilfe.text(k.bytes()).contains(marke(43)) ? "gelesen" : "kein Text";
        });
        BERICHT.zeile(tiefeZeile("200000 in einem Objekt", objekt2));
        PdfMessHilfe.Lauf objstm = ohneSteckenbleiben(() -> {
            PdfBaukasten k = PdfBaukasten.neu().flate(true).xrefStrom(true);
            k.seite().seitenZusatz("/X " + tiefe(200_000)).zeile(50, 700, 12, "Marke " + marke(44));
            return PdfMessHilfe.text(k.bytes()).contains(marke(44)) ? "gelesen" : "kein Text";
        });
        BERICHT.zeile(tiefeZeile("200000 in einem Objektstrom", objstm));
        for (PdfMessHilfe.Lauf l : List.of(inhalt, inhalt2, objekt, objekt2, objstm)) {
            assertTrue(l.ergebnis().startsWith("StackOverflowError"), "Stapelueberlauf im Faden gefangen: "
                    + l.ergebnis());
        }
        // die JVM ist danach unversehrt
        assertTrue(PdfMessHilfe.text(PdfBaukasten.einfach("danach " + marke(45))).contains(marke(45)));

        // boese Dateien aus Kap. 8.3, jede mit Frist; der Text-Durchgang ist der mit ersetztem Do
        List<String> zeilen = new ArrayList<>();
        zeilen.add(boese("selbstverweis", () -> {
            PdfBaukasten k = PdfBaukasten.neu();
            int nr = 3;
            k.objekt(nr + " 0 R");
            k.seite().seitenZusatz("/Foo " + nr + " 0 R").zeile(50, 700, 12, "Marke " + marke(46));
            return k.bytes();
        }));
        zeilen.add(boese("seitenbaum-kreis", () -> {
            PdfBaukasten k = PdfBaukasten.neu().kinderZusatz("2 0 R");
            k.seite().zeile(50, 700, 12, "Marke " + marke(47));
            return k.bytes();
        }));
        zeilen.add(boese("formular-kreis", () -> {
            PdfBaukasten k = PdfBaukasten.neu();
            int nr = formular(k, "/XObject << /Fm1 3 0 R >> /Font << /F1 << /Type /Font /Subtype /Type1 "
                    + "/BaseFont /Helvetica >> >>", PdfBaukasten.bt("F1", 12, 50, 600, "(Marke " + marke(48) + ")")
                    + " /Fm1 Do");
            k.seite().ressourcen("/XObject << /Fm1 " + nr + " 0 R >>").roh("/Fm1 Do");
            return k.bytes();
        }));
        // zwei Formulare, die sich gegenseitig je dreimal aufrufen (exponentiell); der Standard-Auszug der Bibliothek
        // wurde bei der Entwicklung dieser Messung einmal darauf losgelassen und lief ueber 20 s ohne Ende
        // (Faden nicht abbrechbar); er wird hier nicht mehr gestartet, damit kein Faden weiterrechnet.
        byte[] gegenseitig = gegenseitig();
        zeilen.add(eigenerDurchgang("formular-kreis-lang mit Kreispruefung", gegenseitig, true, 20));
        zeilen.add(eigenerDurchgang("formular-kreis-lang ohne Kreispruefung, nur Frist 3 s", gegenseitig, false, 3));
        zeilen.add(eigenerDurchgang("formular-verzweigung (12 Ebenen mal 3, kein Kreis)", verzweigung(12), true, 20));
        zeilen.forEach(BERICHT::zeile);
        // Kernaussagen (V-10): Abbruchart tritt ein, nichts haengt
        assertTrue(zeilen.get(0).contains("Standard-Auszug=Text") && zeilen.get(0).contains("Text-Durchgang=fertig"),
                zeilen.get(0));
        assertTrue(zeilen.get(1).contains("Standard-Auszug=Text") && zeilen.get(1).contains("Text-Durchgang=fertig"),
                zeilen.get(1));
        assertTrue(zeilen.get(2).contains("Standard-Auszug=Text") && zeilen.get(2).contains("Abbruch(Kreis)"),
                zeilen.get(2));
        assertTrue(zeilen.get(3).contains("Abbruch(Kreis) nach 2 Formularaufrufen"), zeilen.get(3));
        assertTrue(zeilen.get(4).contains("Abbruch(Tiefe) nach 20 Formularaufrufen"), zeilen.get(4));
        assertTrue(zeilen.get(5).contains("Abbruch(Zaehler) nach 10001 Formularaufrufen"), zeilen.get(5));
        // Tiefe, ab der der Inhaltsstrom einen Stapelueberlauf ausloest
        StringBuilder grenzen = new StringBuilder("V-10 Inhaltsstrom-Verschachtelung, Ergebnis je Tiefe:");
        for (int tiefe : new int[] {100, 500, 1000, 2000, 5000, 10_000}) {
            PdfMessHilfe.Lauf l = ohneSteckenbleiben(() -> {
                PdfBaukasten k = PdfBaukasten.neu();
                k.seite().roh(tiefe(tiefe)).zeile(50, 700, 12, "Marke " + marke(49));
                return PdfMessHilfe.text(k.bytes()).contains(marke(49)) ? "gelesen" : "kein Text";
            });
            grenzen.append(' ').append(tiefe).append('=').append(l.ergebnis().startsWith("StackOverflow") ? "SOE"
                    : l.ergebnis());
        }
        BERICHT.zeile(grenzen.toString());
        assertTrue(grenzen.toString().contains(" 100=gelesen 500=gelesen") && grenzen.toString().endsWith("10000=SOE"),
                grenzen.toString());
    }

    private static byte[] gegenseitig() {
        PdfBaukasten k = PdfBaukasten.neu();
        int a = formular(k, "/XObject << /Fm2 4 0 R >>", "/Fm2 Do /Fm2 Do /Fm2 Do");
        formular(k, "/XObject << /Fm1 3 0 R >>", "/Fm1 Do /Fm1 Do /Fm1 Do");
        k.seite().ressourcen("/XObject << /Fm1 " + a + " 0 R >>").roh("/Fm1 Do");
        return k.bytes();
    }

    /** Formular 1 ruft Formular 2 dreimal auf, 2 ruft 3 ..., das letzte enthaelt Text: 3 hoch (n-1) Aufrufe. */
    private static byte[] verzweigung(int n) {
        PdfBaukasten k = PdfBaukasten.neu();
        for (int i = 1; i <= n; i++) {
            String inhalt = i < n ? "/Fm Do /Fm Do /Fm Do"
                    : PdfBaukasten.bt("F1", 12, 50, 600, "(Marke " + marke(48) + ")");
            String res = i < n ? "/XObject << /Fm " + (3 + i) + " 0 R >>"
                    : "/Font << /F1 << /Type /Font /Subtype /Type1 /BaseFont /Helvetica >> >>";
            formular(k, res, inhalt);
        }
        k.seite().ressourcen("/XObject << /Fm 3 0 R >>").roh("/Fm Do");
        return k.bytes();
    }

    private String eigenerDurchgang(String name, byte[] datei, boolean kreisPruefung, int sekunden) {
        PdfMessHilfe.Lauf l = PdfMessHilfe.mitFrist(() -> {
            try (PDDocument d = PdfMessHilfe.streng(datei)) {
                TextDurchgang td = new TextDurchgang(true);
                td.bild.kreisPruefung = kreisPruefung;
                try {
                    td.lies(d);
                    return "fertig";
                } catch (PdfMessEngines.DoOhneBild.Abbruch e) {
                    return "Abbruch(" + e.getMessage() + ") nach " + td.bild.formulare + " Formularaufrufen";
                }
            }
        }, sekunden);
        return "V-10 " + name + ": " + l.ergebnis() + " (" + l.millis() + " ms)";
    }

    @Test
    void v3_ausnahmeAusOperatorBeiDoWirdVonDerBibliothekGeschluckt() throws IOException {
        PdfBaukasten k = PdfBaukasten.neu();
        int bild = k.strom("/Type /XObject /Subtype /Image /Width 1 /Height 1 /ColorSpace /DeviceGray "
                + "/BitsPerComponent 8", new byte[] {1}, false);
        k.seite().ressourcen("/XObject << /Im1 " + bild + " 0 R >>").roh("/Im1 Do").zeile(50, 700, 12,
                "Marke " + marke(70));
        try (PDDocument d = PdfMessHilfe.streng(k.bytes())) {
            TextDurchgang td = new TextDurchgang(true);
            td.addOperator(new org.apache.pdfbox.contentstream.operator.OperatorProcessor(td) {
                @Override
                public String getName() {
                    return "Do";
                }

                @Override
                public void process(org.apache.pdfbox.contentstream.operator.Operator operator, List<COSBase> a)
                        throws IOException {
                    throw new IOException("Abbruch aus dem Operator");
                }
            });
            String t = td.lies(d);
            BERICHT.zeile("V-3 IOException aus dem Operator Do: von der Bibliothek geschluckt, Auszug laeuft weiter "
                    + "(Text gelesen: " + t.contains(marke(70)) + "); Abbrueche muessen ungeprueft sein");
            assertTrue(t.contains(marke(70)));
        }
    }

    /** Legt ein Formular-XObject mit richtiger Laengenangabe an und liefert die Objektnummer. */
    private static int formular(PdfBaukasten k, String ressourcen, String inhalt) {
        byte[] b = ascii(inhalt);
        return k.stromRoh("<< /Type /XObject /Subtype /Form /BBox [0 0 600 800] /Resources << " + ressourcen
                + " >> /Length " + b.length + " >>", b);
    }

    private String boese(String name, java.util.concurrent.Callable<byte[]> bauen) {
        byte[] datei;
        try {
            datei = bauen.call();
        } catch (Exception e) {
            return "V-10 " + name + ": Datei nicht baubar " + e.getClass().getSimpleName();
        }
        PdfMessHilfe.Lauf standard = PdfMessHilfe.mitFrist(() -> {
            try (PDDocument d = PdfMessHilfe.streng(datei)) {
                return PdfMessHilfe.text(d).isEmpty() ? "leer" : "Text";
            }
        }, 20);
        PdfMessHilfe.Lauf eigen = PdfMessHilfe.mitFrist(() -> {
            try (PDDocument d = PdfMessHilfe.streng(datei)) {
                new TextDurchgang(true).lies(d);
                return "fertig";
            } catch (PdfMessEngines.DoOhneBild.Abbruch e) {
                return "Abbruch(" + e.getMessage() + ")";
            } catch (StackOverflowError e) {
                return "StackOverflowError (gefangen)";
            }
        }, 20);
        return "V-10 " + name + ": Standard-Auszug=" + standard.ergebnis() + " (" + standard.millis() + " ms); "
                + "Text-Durchgang=" + eigen.ergebnis() + " (" + eigen.millis() + " ms)";
    }

    /** Fuehrt aus und faengt auch einen Stapelueberlauf; das Ergebnis ist nur eine Kennung. */
    private PdfMessHilfe.Lauf ohneSteckenbleiben(java.util.concurrent.Callable<String> aufgabe) {
        return PdfMessHilfe.mitFrist(() -> {
            try {
                return aufgabe.call();
            } catch (StackOverflowError e) {
                return "StackOverflowError gefangen";
            } catch (IOException | RuntimeException e) {
                return "Ausnahme " + e.getClass().getSimpleName();
            }
        }, 60);
    }

    // ------------------------------------------------------------------------------------------------- V-12

    /** Das feste Auffuellmuster des Standard-Sicherheitsverfahrens (ISO 32000-1, 7.6.3.3), 32 Byte. */
    private static final byte[] PAD = HexFormat.of()
            .parseHex("28BF4E5E4E758A4164004E56FFFA01082E2E00B6D0683E802F0CA9FE6453697A");

    private static byte[] rc4(byte[] schluessel, byte[] daten) {
        try {
            Cipher c = Cipher.getInstance("ARCFOUR");
            c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(schluessel, "ARCFOUR"));
            return c.doFinal(daten);
        } catch (java.security.GeneralSecurityException e) {
            throw new IllegalStateException(e.getClass().getSimpleName());
        }
    }

    private static byte[] md5(byte[]... teile) throws java.security.NoSuchAlgorithmException {
        MessageDigest m = MessageDigest.getInstance("MD5");
        for (byte[] t : teile) {
            m.update(t);
        }
        return m.digest();
    }

    /** RC4 40 Bit, Revision 2, leeres Benutzerkennwort; nur der Inhaltsstrom ist verschluesselt. */
    private static byte[] verschluesselt(byte[] kennwortU) throws Exception {
        byte[] id = HexFormat.of().parseHex(PdfBaukasten.ID_HEX);
        byte[] o = rc4(java.util.Arrays.copyOf(md5(PAD), 5), PAD);
        byte[] p = {(byte) 0xFC, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF};
        byte[] key = java.util.Arrays.copyOf(md5(PAD, o, p, id), 5);
        byte[] u = rc4(key, kennwortU != null ? kennwortU : PAD);
        PdfBaukasten k = PdfBaukasten.neu();
        k.trailerZusatz("/Encrypt << /Filter /Standard /V 1 /R 2 /O <" + HexFormat.of().formatHex(o) + "> /U <"
                + HexFormat.of().formatHex(u) + "> /P -4 >>");
        k.inhaltFilter((nr, bytes) -> {
            try {
                byte[] objKey = java.util.Arrays.copyOf(md5(key, new byte[] {(byte) (int) nr, (byte) (nr >> 8),
                    (byte) (nr >> 16), 0, 0}), 10);
                return rc4(objKey, bytes);
            } catch (java.security.NoSuchAlgorithmException e) {
                throw new IllegalStateException(e.getClass().getSimpleName());
            }
        });
        k.seite().zeile(50, 700, 12, "Marke " + marke(50));
        return k.bytes();
    }

    @Test
    void v12_isEncryptedNachDemLaden() throws Exception {
        byte[] mitLeerKennwort = verschluesselt(null);
        try (PDDocument d = PdfMessHilfe.streng(mitLeerKennwort)) {
            assertTrue(d.isEncrypted(), "isEncrypted() nach dem Laden einer Datei mit leerem Benutzerkennwort");
            String t = PdfMessHilfe.text(d);
            BERICHT.zeile("V-12 RC4-40 mit leerem Kennwort: isEncrypted=" + d.isEncrypted() + "; die Bibliothek "
                    + "entschluesselt selbst und liest den Text: " + t.contains(marke(50)));
        }
        byte[] anderesKennwort = verschluesselt(HexFormat.of().parseHex("00112233445566778899AABBCCDDEEFF"
                + "00112233445566778899AABBCCDDEEFF"));
        String fehler;
        try (PDDocument d = PdfMessHilfe.streng(anderesKennwort)) {
            fehler = "geladen, isEncrypted=" + d.isEncrypted();
        } catch (IOException e) {
            fehler = e.getClass().getSimpleName();
        }
        BERICHT.zeile("V-12 verschluesselt mit unbekanntem Kennwort: " + fehler + " (nie ein Text)");
        assertTrue(fehler.contains("InvalidPassword") || fehler.contains("IOException"), fehler);
    }

    // ------------------------------------------------------------------------------------------------- V-13

    private static String quelle(Class<?> c) throws Exception {
        java.nio.file.Path p = java.nio.file.Path.of(c.getProtectionDomain().getCodeSource().getLocation().toURI());
        return p.getFileName() + " SHA-256 " + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(java.nio.file.Files.readAllBytes(p)));
    }

    @Test
    void v13_abhaengigkeitenUndVersion() throws Exception {
        BERICHT.zeile("V-13 JAR pdfbox: " + quelle(PDDocument.class));
        BERICHT.zeile("V-13 JAR fontbox: " + quelle(org.apache.fontbox.ttf.TrueTypeFont.class));
        BERICHT.zeile("V-13 JAR pdfbox-io: " + quelle(org.apache.pdfbox.io.RandomAccessRead.class));
        BERICHT.zeile("V-13 JAR commons-logging: " + quelle(org.apache.commons.logging.LogFactory.class));
        Properties v = new Properties();
        try (InputStream in = PDDocument.class.getResourceAsStream("/org/apache/pdfbox/resources/version.properties")) {
            v.load(in);
        }
        BERICHT.zeile("V-13 version.properties: " + v.getProperty("pdfbox.version"));
        assertEquals("3.0.5", v.getProperty("pdfbox.version"));
        for (String klasse : List.of("org.bouncycastle.jce.provider.BouncyCastleProvider",
                "org.apache.logging.log4j.LogManager", "org.slf4j.LoggerFactory", "org.apache.log4j.Logger",
                "javax.imageio.plugins.jpeg2000.J2KImageReadParam", "com.levigo.jbig2.JBIG2ImageReader")) {
            boolean da;
            try {
                Class.forName(klasse, false, PdfVorabMessungTest.class.getClassLoader());
                da = true;
            } catch (ClassNotFoundException e) {
                da = false;
            }
            BERICHT.zeile("V-13 Klasse " + klasse + " auf dem Klassenpfad: " + da);
            if (!klasse.startsWith("javax.imageio")) {
                assertFalse(da, klasse + " darf nicht auf dem Klassenpfad stehen");
            }
        }
        String logger = org.apache.commons.logging.LogFactory.getLog("de.skillshield.messung").getClass().getName();
        BERICHT.zeile("V-3 commons-logging bindet an: " + logger);
        assertEquals("org.apache.commons.logging.impl.Jdk14Logger", logger);
    }

    // ------------------------------------------------------------------------------------------------- V-3 (Protokoll)

    @Test
    void v3_protokollDerBibliothekIstAus() throws IOException {
        List<String> aufzeichnung = new ArrayList<>();
        Logger kontrolle = Logger.getLogger("andere.messung");
        kontrolle.setUseParentHandlers(false);
        Handler h = new Handler() {
            @Override
            public void publish(LogRecord r) {
                aufzeichnung.add(r.getLoggerName() + "|" + r.getLevel());
            }

            @Override
            public void flush() { }

            @Override
            public void close() { }
        };
        h.setLevel(java.util.logging.Level.ALL);
        Logger wurzel = Logger.getLogger("");
        wurzel.addHandler(h);
        kontrolle.addHandler(h);
        try {
            PdfBaukasten k = PdfBaukasten.neu();
            int diff = k.objekt("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding << /Type /Encoding "
                    + "/Differences [65 /xyzzy] >> >>");
            k.schriftZusatz("/F3 " + diff + " 0 R");
            k.seite().roh(PdfBaukasten.bt("F3", 12, 50, 600, "(ABC)"));
            PdfMessHilfe.text(k.bytes());
            kontrolle.warning("Kontrolle");
        } finally {
            wurzel.removeHandler(h);
            kontrolle.removeHandler(h);
        }
        BERICHT.zeile("V-3 Handler am Wurzel-Logger (JUL OFF fuer org.apache.*): Aufzeichnung = " + aufzeichnung);
        assertEquals(List.of("andere.messung|WARNING"), aufzeichnung, "nur die Kontrolle kommt an");
    }

    // ------------------------------------------------------------------------------------------------- V-16

    @Test
    void v16_acroFormOhneFixupsUndXfaPerCos() throws IOException {
        PdfBaukasten k = PdfBaukasten.neu();
        int feld = k.objekt("<< /FT /Tx /T (Feld1) /V (Wert " + marke(60) + ") /Type /Annot /Subtype /Widget "
                + "/Rect [50 600 " + "200 620] >>");
        int xfa = k.strom("", ascii("<xdp:xdp xmlns:xdp=\"http://ns.adobe.com/xdp/\"/>"), false);
        k.katalogZusatz("/AcroForm << /Fields [" + feld + " 0 R] /XFA [(template) " + xfa + " 0 R] >>");
        k.seite().zeile(50, 700, 12, "Formular");
        try (PDDocument d = PdfMessHilfe.streng(k.bytes())) {
            COSDictionary katalog = d.getDocumentCatalog().getCOSObject();
            COSBase form = katalog.getDictionaryObject(COSName.ACRO_FORM);
            assertTrue(form instanceof COSDictionary);
            COSDictionary fd = (COSDictionary) form;
            assertNotNull(fd.getDictionaryObject(COSName.XFA), "XFA ueber COS lesbar");
            var felder = fd.getCOSArray(COSName.FIELDS);
            COSDictionary f1 = (COSDictionary) felder.getObject(0);
            BERICHT.zeile("V-16 AcroForm ueber COS (Katalog, ohne PDAcroForm und ohne Fixups): Felder="
                    + felder.size() + ", XFA vorhanden=" + (fd.getDictionaryObject(COSName.XFA) != null)
                    + ", /V vorhanden=" + (f1.getDictionaryObject(COSName.V) != null));
            var form2 = d.getDocumentCatalog().getAcroForm(null);
            BERICHT.zeile("V-16 getAcroForm(null) (ohne Fixup-Objekt) vorhanden: " + (form2 != null)
                    + "; getAcroForm() ohne Argument benutzt den Standard-Fixup und wird nicht gebraucht");
        }
    }
}
