package de.skillshield.io.pdf;

import static de.skillshield.io.pdf.PdfLeckStellen.marke;
import static de.skillshield.io.pdf.PdfLeseHilfe.geladen;
import static de.skillshield.io.pdf.PdfLeseHilfe.lauf;
import static de.skillshield.io.pdf.PdfLeseHilfe.sollwert;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import java.io.IOException;
import java.io.InputStream;
import java.lang.management.ManagementFactory;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

/**
 * Beschriftung gegen Nutzung (datei-import-pdf N-17, G-86, AK-33): Ein Flate-Strom von 20 MiB, der als Bild oder Anhang
 * beschriftet ist ({@code /Subtype /Image}, {@code /Type /EmbeddedFile}, Kette {@code [/FlateDecode /DCTDecode]}), wird
 * von der Vorpruefung nicht entpackt und nicht gezaehlt; die Bibliothek wuerde ihn dort aber ohne Grenze entpacken, wo
 * die Datei ihn als Seiteninhalt, Formular, Schriftdatei, Zeichenzuordnung, Zeichenprozedur oder Muster benutzt. Jeder
 * dieser Faelle ist M-7 in hoechstens 10 Sekunden. Dass dabei nichts entpackt wird, belegt die Messung der
 * zugeteilten Bytes des Fadens: unter 8 MiB gegen mindestens 20 MiB bei der Kontrolle, die denselben Strom ueber die
 * Bibliothek selbst liest (nur eigene Dateien dieser Klasse, kein Pruefstand). Die Gegenprobe zeigt, dass echte Bilder
 * und Anhaenge, die nur als Bild gezeichnet oder als Anhang abgelegt sind, weiter geladen werden.
 */
class PdfUngezaehltTest {

    private static final int MIB = 1 << 20;
    /** 20 MiB Nullbytes, als Flate gepackt (unter 30 KiB). */
    private static final byte[] GROSS = PdfBaukasten.flate(new byte[20 * MIB]);

    private static final String BILD = "/Subtype /Image /Filter /FlateDecode";
    private static final String ANHANG = "/Type /EmbeddedFile /Filter /FlateDecode";
    private static final String KETTE = "/Filter [/FlateDecode /DCTDecode]";

    private static PdfBaukasten basis(int nr) {
        return BoesePdfs.einSeite(marke(nr));
    }

    /** Ein Strom mit den Beschriftungen {@code woerterbuch}, der die 20 MiB traegt; liefert die Objektnummer. */
    private static int gross(PdfBaukasten k, String woerterbuch) {
        return k.strom(woerterbuch, GROSS, false);
    }

    private static final String SCHRIFTKOPF = "/Type /FontDescriptor /FontName /Probe /Flags 32 /FontBBox "
            + "[0 0 900 800] /ItalicAngle 0 /Ascent 900 /Descent -200 /CapHeight 700 /StemV 80";

    /** Eine einfache Schrift mit Schriftdatei unter dem Schluessel {@code dateiSchluessel}. */
    private static byte[] schriftdatei(int nr, String beschriftung, String untertyp, String dateiSchluessel) {
        PdfBaukasten k = basis(nr);
        int s = gross(k, beschriftung);
        int d = k.objekt("<< " + SCHRIFTKOPF + " " + dateiSchluessel + " " + s + " 0 R >>");
        int f = k.objekt("<< /Type /Font /Subtype /" + untertyp + " /BaseFont /Probe /FontDescriptor " + d
                + " 0 R /FirstChar 32 /LastChar 32 /Widths [500] >>");
        k.schriftZusatz("/F9 " + f + " 0 R");
        return k.bytes();
    }

    private static byte[] type0(int nr, String beschriftung, String nachkommeSchluessel, boolean imNachkomme) {
        PdfBaukasten k = basis(nr);
        int s = gross(k, beschriftung);
        String desc = "<< /Type /Font /Subtype /CIDFontType2 /BaseFont /Probe /CIDSystemInfo << /Registry (Adobe) "
                + "/Ordering (Identity) /Supplement 0 >> /DW 600" + (imNachkomme ? " " + nachkommeSchluessel + " "
                + s + " 0 R" : "") + " >>";
        int f = k.objekt("<< /Type /Font /Subtype /Type0 /BaseFont /Probe /Encoding "
                + (imNachkomme ? "/Identity-H" : nachkommeSchluessel.equals("/Encoding") ? s + " 0 R"
                        : "/Identity-H /ToUnicode " + s + " 0 R")
                + " /DescendantFonts [" + desc + "] >>");
        k.schriftZusatz("/F9 " + f + " 0 R");
        return k.bytes();
    }

    private static byte[] type0MitDatei(int nr, String beschriftung, String dateiSchluessel) {
        PdfBaukasten k = basis(nr);
        int s = gross(k, beschriftung);
        int d = k.objekt("<< " + SCHRIFTKOPF + " " + dateiSchluessel + " " + s + " 0 R >>");
        String desc = "<< /Type /Font /Subtype /CIDFontType2 /BaseFont /Probe /CIDSystemInfo << /Registry (Adobe) "
                + "/Ordering (Identity) /Supplement 0 >> /DW 600 /FontDescriptor " + d + " 0 R >>";
        int f = k.objekt("<< /Type /Font /Subtype /Type0 /BaseFont /Probe /Encoding /Identity-H /DescendantFonts ["
                + desc + "] >>");
        k.schriftZusatz("/F9 " + f + " 0 R");
        return k.bytes();
    }

    private static byte[] inhalt(int nr, String beschriftung) {
        PdfBaukasten k = basis(nr);
        k.seite(1).inhaltRoh(beschriftung, GROSS);
        return k.bytes();
    }

    private static byte[] inhaltsfeld(int nr, String beschriftung) {
        PdfBaukasten k = basis(nr);
        int s = gross(k, beschriftung);
        k.seite(1).seitenZusatz("/Contents [" + s + " 0 R]");
        return k.bytes();
    }

    private static byte[] formular(int nr, String beschriftung) {
        PdfBaukasten k = basis(nr);
        // ohne /Type /XObject: die Beschriftung als Anhang braucht ein eigenes /Type, ein Schluessel gilt nur einmal
        int f = gross(k, "/Subtype /Form /BBox [0 0 10 10] " + beschriftung);
        k.seite(1).xobjekt("Fm1", f).roh("/Fm1 Do");
        return k.bytes();
    }

    /** Die Seite ruft ein gewoehnliches Formular, dessen Ressourcen die ungezaehlte Zeichenzuordnung nutzen. */
    private static byte[] formularMitSchrift(int nr) {
        PdfBaukasten k = basis(nr);
        int s = gross(k, ANHANG);
        int f = k.objekt("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /ToUnicode " + s + " 0 R >>");
        int fm = k.formular("/Font << /F9 " + f + " 0 R >>", "BT /F9 10 Tf (x) Tj ET");
        k.seite(1).xobjekt("Fm1", fm).roh("/Fm1 Do");
        return k.bytes();
    }

    private static byte[] muster(int nr) {
        PdfBaukasten k = basis(nr);
        int m = gross(k, "/Type /Pattern /PatternType 1 /PaintType 1 /TilingType 1 /BBox [0 0 10 10] /XStep 10 "
                + "/YStep 10 /Resources << >> " + KETTE);
        k.seite(1).ressourcen("/Pattern << /P1 " + m + " 0 R >>");
        return k.bytes();
    }

    private static byte[] zeichenprozedur(int nr) {
        PdfBaukasten k = basis(nr);
        int s = gross(k, BILD);
        int f = k.objekt("<< /Type /Font /Subtype /Type3 /FontBBox [0 0 10 10] /FontMatrix [0.1 0 0 0.1 0 0] "
                + "/CharProcs << /a " + s + " 0 R >> /Encoding << /Type /Encoding /Differences [97 /a] >> "
                + "/FirstChar 97 /LastChar 97 /Widths [10] >>");
        k.schriftZusatz("/F9 " + f + " 0 R");
        return k.bytes();
    }

    private static byte[] zuordnung(int nr) {
        PdfBaukasten k = basis(nr);
        int s = gross(k, KETTE);
        String desc = "<< /Type /Font /Subtype /CIDFontType2 /BaseFont /Probe /CIDSystemInfo << /Registry (Adobe) "
                + "/Ordering (Identity) /Supplement 0 >> /DW 600 /CIDToGIDMap " + s + " 0 R >>";
        int f = k.objekt("<< /Type /Font /Subtype /Type0 /BaseFont /Probe /Encoding /Identity-H /DescendantFonts ["
                + desc + "] >>");
        k.schriftZusatz("/F9 " + f + " 0 R");
        return k.bytes();
    }

    /** Alle Faelle: gleiche Strom-Bombe an einer Stelle, die die Bibliothek entpacken wuerde. */
    private static Map<String, Supplier<byte[]>> faelle() {
        Map<String, Supplier<byte[]>> m = new LinkedHashMap<>();
        m.put("contents-als-bild", () -> inhalt(301, BILD));
        m.put("contents-als-anhang", () -> inhalt(302, ANHANG));
        m.put("contents-mit-bildfilter-kette", () -> inhalt(303, KETTE));
        m.put("contents-feld-mit-bild", () -> inhaltsfeld(304, BILD));
        m.put("formular-als-anhang", () -> formular(305, ANHANG));
        m.put("formular-mit-bildfilter-kette", () -> formular(306, KETTE));
        m.put("formular-im-formular", () -> formularMitSchrift(307));
        m.put("schriftdatei-fontfile2", () -> schriftdatei(308, ANHANG, "TrueType", "/FontFile2"));
        m.put("schriftdatei-fontfile", () -> schriftdatei(309, BILD, "Type1", "/FontFile"));
        m.put("schriftdatei-fontfile3", () -> schriftdatei(310, KETTE, "Type1", "/FontFile3"));
        m.put("schriftdatei-im-nachkommen-der-type0", () -> type0MitDatei(311, ANHANG, "/FontFile2"));
        m.put("tounicode-einfache-schrift", () -> {
            PdfBaukasten k = basis(312);
            int s = gross(k, ANHANG);
            int f = k.objekt("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /ToUnicode " + s + " 0 R >>");
            k.schriftZusatz("/F9 " + f + " 0 R");
            return k.bytes();
        });
        m.put("tounicode-type0", () -> type0(313, BILD, "/ToUnicode", false));
        m.put("encoding-cmap-als-strom", () -> type0(314, ANHANG, "/Encoding", false));
        m.put("cid-to-gid-map", () -> zuordnung(315));
        m.put("zeichenprozedur-type3", () -> zeichenprozedur(316));
        m.put("muster", () -> muster(317));
        return m;
    }

    @TestFactory
    Stream<DynamicTest> jedeBeschriftungAnJederNutzungsstelle_istM7_inZehnSekunden() {
        return faelle().entrySet().stream().map(e -> DynamicTest.dynamicTest(e.getKey(), () -> {
            byte[] datei = e.getValue().get();
            DateiAbgelehnt a = lauf(datei, 10, e.getKey());
            sollwert("M-7", a, e.getKey());
        }));
    }

    /** Die Vorpruefung selbst laesst jede dieser Dateien durch (die Stroeme gelten als Bild oder Anhang). */
    @TestFactory
    Stream<DynamicTest> dieVorpruefungBestehtJedeDatei_dieAblehnungKommtVomLeser() {
        return faelle().entrySet().stream().map(e -> DynamicTest.dynamicTest(e.getKey(), () -> {
            PdfVorpruefung.Befund v = PdfVorpruefung.pruefen(e.getValue().get(), Frist.ab(30_000_000_000L));
            assertEquals(1, v.ungezaehlteStroeme().size(), e.getKey() + ": genau der eine grosse Strom ist ungezaehlt");
        }));
    }

    // ------------------------------------------------------------------------------ /UseCMap (N-26, reviewer R-A)

    private static final byte[] CMAP = "/CIDInit /ProcSet findresource begin end".getBytes(
            java.nio.charset.StandardCharsets.ISO_8859_1);

    /** Eine einfache Schrift, deren {@code /ToUnicode} ein kleiner Strom mit {@code zusatz} im Woerterbuch ist. */
    private static PdfBaukasten schriftMitCmap(int nr, java.util.function.IntFunction<String> zusatz, int bombe) {
        PdfBaukasten k = basis(nr);
        int tu = k.naechsteNr();
        k.strom(zusatz.apply(tu + 1), CMAP, false);
        if (bombe > 0) {
            gross(k, ANHANG);
        }
        int f = k.objekt("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /ToUnicode " + tu + " 0 R >>");
        k.schriftZusatz("/F9 " + f + " 0 R");
        return k;
    }

    @Test
    void useCMapAlsUngezaehlterStrom_istM7_ohneEntpacken() {
        byte[] datei = schriftMitCmap(360, n -> "/UseCMap " + n + " 0 R", 1).bytes();
        assertEquals(1, assertDoesNotThrowBefund(datei).ungezaehlteStroeme().size(), "die Vorpruefung besteht");
        sollwert("M-7", lauf(datei, 10, "UseCMap ungezaehlt"), "UseCMap ungezaehlt");
        PdfLeseHilfe.ohneEntpacken("M-7", datei, "UseCMap ungezaehlt");
    }

    private static PdfVorpruefung.Befund assertDoesNotThrowBefund(byte[] datei) {
        try {
            return PdfVorpruefung.pruefen(datei, Frist.ab(30_000_000_000L));
        } catch (DateiAbgelehnt e) {
            throw new AssertionError("Vorpruefung lehnt ab: " + e.grund(), null);
        }
    }

    @Test
    void useCMapAlsNameOderAlsGezaehlterStrom_ladet() {
        assertEquals(1, geladen(schriftMitCmap(361, n -> "/UseCMap /Identity-H", 0).bytes(), 10, "Name").seiten());
        PdfBaukasten k = basis(362);
        int tu = k.naechsteNr();
        k.strom("/UseCMap " + (tu + 1) + " 0 R", CMAP, false);
        k.strom("", CMAP, false);
        int f = k.objekt("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /ToUnicode " + tu + " 0 R >>");
        k.schriftZusatz("/F9 " + f + " 0 R");
        assertEquals(1, geladen(k.bytes(), 10, "gezaehlter Strom").seiten());
    }

    @Test
    void useCMapKreisUndZuLangeKette_sindM7_eineKurzeKetteLaedt() {
        PdfBaukasten kreis = basis(363);
        int a = kreis.naechsteNr();
        kreis.strom("/UseCMap " + (a + 1) + " 0 R", CMAP, false);
        kreis.strom("/UseCMap " + a + " 0 R", CMAP, false);
        int f = kreis.objekt("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /ToUnicode " + a + " 0 R >>");
        kreis.schriftZusatz("/F9 " + f + " 0 R");
        sollwert("M-7", lauf(kreis.bytes(), 10, "Kreis"), "UseCMap-Kreis");

        assertEquals(1, geladen(kette(364, 3), 10, "Kette 3").seiten());
        assertEquals(1, geladen(kette(365, 17), 10, "Kette 17").seiten());
        sollwert("M-7", lauf(kette(366, 18), 10, "Kette 18"), "Kette ueber 17 Glieder");
        sollwert("M-7", lauf(kette(367, 40), 10, "Kette 40"), "Kette 40");
    }

    /** Eine {@code /ToUnicode}-Zuordnung mit einer Kette von {@code glieder} Stroemen ueber {@code /UseCMap}. */
    private static byte[] kette(int nr, int glieder) {
        PdfBaukasten k = basis(nr);
        int erste = k.naechsteNr();
        for (int i = 0; i < glieder; i++) {
            k.strom(i < glieder - 1 ? "/UseCMap " + (erste + i + 1) + " 0 R" : "", CMAP, false);
        }
        int f = k.objekt("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /ToUnicode " + erste + " 0 R >>");
        k.schriftZusatz("/F9 " + f + " 0 R");
        return k.bytes();
    }

    @Test
    void befund_nenntObjektnummerUndGenerationDesUngezaehltenStroms() throws DateiAbgelehnt {
        PdfBaukasten k = basis(320);
        k.seite(1).inhaltRoh(BILD, GROSS);
        byte[] datei = k.bytes();
        PdfVorpruefung.Befund v = PdfVorpruefung.pruefen(datei, Frist.ab(30_000_000_000L));
        assertEquals(java.util.Set.of((long) k.inhaltsobjekt(1) << 16), v.ungezaehlteStroeme());
        assertEquals("Befund[ungezaehlteStroeme=1]", v.toString(), "nur eine Zahl");
    }

    @Test
    void ohneUngezaehlteStroeme_istDerBefundLeer() throws DateiAbgelehnt {
        PdfVorpruefung.Befund v = PdfVorpruefung.pruefen(BoesePdfs.gut(marke(321)), Frist.ab(30_000_000_000L));
        assertTrue(v.ungezaehlteStroeme().isEmpty());
    }

    // ------------------------------------------------------------------------------------- nichts wird entpackt

    private static long zugeteilt() {
        com.sun.management.ThreadMXBean mx = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        return mx.getCurrentThreadAllocatedBytes();
    }

    /** Vorpruefung und Leser im aktuellen Faden; liefert die Ablehnung oder {@code null}. */
    private static DateiAbgelehnt direkt(byte[] datei) {
        try {
            PdfVorpruefung.Befund v = PdfVorpruefung.pruefen(datei, Frist.ab(30_000_000_000L));
            PdfLeser.lesen(datei, v, Frist.ab(30_000_000_000L));
            return null;
        } catch (DateiAbgelehnt e) {
            return e;
        }
    }

    @Test
    void nichtsWirdEntpackt_dieZugeteiltenBytesBleibenWeitUnterDenZwanzigMebibyte() {
        // Aufwaermen: Klassen laden, damit nur der eigentliche Lauf gemessen wird.
        assertEquals(null, direkt(BoesePdfs.gut(marke(330))));
        for (Map.Entry<String, Supplier<byte[]>> e : faelle().entrySet()) {
            byte[] datei = e.getValue().get();
            long vor = zugeteilt();
            DateiAbgelehnt a = direkt(datei);
            long nach = zugeteilt();
            sollwert("M-7", a, e.getKey());
            assertTrue(nach - vor < 8L * MIB, e.getKey() + ": zugeteilt " + (nach - vor) + " Bytes");
        }
    }

    /**
     * Kontrolle der Messung: Liest man denselben Strom ueber die Bibliothek selbst (nur diese eigene Datei, gebaut
     * mit dem Baukasten, kein Pruefstand), werden mindestens 20 MiB zugeteilt. Ohne diese Gegenprobe sagte die
     * Schranke von 8 MiB nichts.
     */
    @Test
    void kontrolle_dieBibliothekEntpacktDenStromOhneGrenze_dieMessungSiehtEs() throws IOException {
        byte[] datei = inhalt(331, BILD);
        long vor;
        long nach;
        long gelesen;
        try (var doc = PdfMessHilfe.streng(datei)) {
            vor = zugeteilt();
            try (InputStream in = doc.getPage(0).getContents()) {
                gelesen = in.readAllBytes().length;
            }
            nach = zugeteilt();
        }
        assertEquals(20L * MIB, gelesen, "die Bibliothek entpackt alle 20 MiB");
        assertTrue(nach - vor >= 20L * MIB, "zugeteilt " + (nach - vor));
    }

    // ------------------------------------------------------------------------------------------- Gegenprobe

    @Test
    void gegenprobe_echteBilderUndAnhaenge_werdenWeiterGeladen_ohneEntpacken() {
        // Ein Bild, das nur als Bild gezeichnet wird (Do), auch mit Bildfilter am Ende der Kette
        PdfBaukasten k = basis(340);
        int bild = k.bild(100_000, 100_000, GROSS, false, "/Filter /FlateDecode");
        int kette = k.bild(100_000, 100_000, GROSS, false, "/Filter [/FlateDecode /DCTDecode]");
        k.seite(1).xobjekt("Im1", bild).xobjekt("Im2", kette).zeichne("Im1", 40, 40, 50, 600)
                .zeichne("Im2", 40, 40, 100, 600);
        // ein Anhang mit der Bombe als Inhalt, im Namensbaum, und als Anhangs-Anmerkung
        int spez = k.anhang("anlage.bin", GROSS, "/Filter /FlateDecode");
        k.anhangAnmerkung(k.seite(1), spez);
        byte[] datei = k.bytes();
        PdfVorpruefung.Befund v;
        try {
            v = PdfVorpruefung.pruefen(datei, Frist.ab(30_000_000_000L));
        } catch (DateiAbgelehnt e) {
            throw new AssertionError("Vorpruefung lehnt ab: " + e.grund(), null);
        }
        assertEquals(3, v.ungezaehlteStroeme().size());
        PdfDatei.Ergebnis r = geladen(datei, 10, "bilder-und-anhaenge");
        assertEquals(1, r.seiten());
        assertEquals(null, direkt(datei), "Aufwaermen");
        long vor = zugeteilt();
        assertEquals(null, direkt(datei));
        long nach = zugeteilt();
        assertTrue(nach - vor < 8L * MIB, "auch beim Laden wird nichts entpackt: " + (nach - vor));
    }

    @Test
    void gegenprobe_diePruefstandDateienBildBombeUndAnhangBombe_ladenWeiter() {
        for (String name : new String[] {"bild-bombe", "anhang-bombe-nie-entpackt", "bild-100000"}) {
            byte[] datei = PdfLeseHilfe.boese(name).datei().get();
            assertEquals(null, lauf(datei, 5, name), name);
        }
    }

    /** Ersetzt das erste {@code alt} nach der ersten Stelle {@code anker} durch {@code neu} gleicher Laenge. */
    private static byte[] ersetzeNach(byte[] datei, String anker, String alt, String neu) {
        assertEquals(alt.length(), neu.length(), "gleiche Laenge, damit alle Versaetze gueltig bleiben");
        String t = BoesePdfs.text(datei);
        int a = t.indexOf(anker);
        assertTrue(a >= 0, "Anker " + anker);
        int p = t.indexOf(alt, a);
        assertTrue(p >= 0, "Stelle " + alt);
        return BoesePdfs.latin1(t.substring(0, p) + neu + t.substring(p + alt.length()));
    }

    /**
     * N-17.1: Objekt- und Querverweisstroeme werden immer entpackt und gezaehlt; tragen sie eine Beschriftung als Bild,
     * ist das M-7. (Die Datei ist auch ohne diese Regel nicht lesbar, weil der Strom dann nicht ausgewertet wuerde;
     * der Test haelt das Ergebnis fest, nicht die Stelle.)
     */
    @Test
    void objektstromUndQuerverweisstrom_mitBildBeschriftung_sindM7_derZwillingLaedt() {
        byte[] zwilling = BoesePdfs.einSeite(marke(350)).xrefStrom(true).flate(true).bytes();
        assertEquals(null, lauf(zwilling, 10, "zwilling"));
        String alt = "/Filter /FlateDecode";
        String neu = "/Subtype /Image     ";
        for (String anker : new String[] {"/Type /ObjStm", "/Type /XRef"}) {
            byte[] boese = ersetzeNach(zwilling, anker, alt, neu);
            DateiAbgelehnt a = assertThrows(DateiAbgelehnt.class,
                    () -> PdfVorpruefung.pruefen(boese, Frist.ab(30_000_000_000L)), anker);
            assertEquals(Ablehnung.UNGUELTIG, a.grund(), anker);
            sollwert("M-7", lauf(boese, 10, anker), anker);
        }
    }

    // ------------------------------------------------------------------ T-4b: Formulare im eigenen Do (N-17)

    private static final String FORMULAR = "/Subtype /Form /BBox [0 0 10 10] ";

    /** Die Seite ruft ein gewoehnliches Formular, das seinerseits das ungezaehlte Formular ruft (zwei Ebenen). */
    private static byte[] formularImFormularImDo(int nr, String beschriftung) {
        PdfBaukasten k = basis(nr);
        int schlecht = gross(k, FORMULAR + beschriftung);
        int aussen = k.formular("/XObject << /Fm2 " + schlecht + " 0 R >>", "/Fm2 Do");
        k.seite(1).xobjekt("Fm1", aussen).roh("/Fm1 Do");
        return k.bytes();
    }

    /** Die Zeichenprozedur einer Type3-Schrift ruft mit eigenen Ressourcen das ungezaehlte Formular. */
    private static byte[] formularInZeichenprozedur(int nr, String beschriftung) {
        PdfBaukasten k = basis(nr);
        int schlecht = gross(k, FORMULAR + beschriftung);
        int prozedur = k.strom("", "100 0 0 0 10 10 d1 /Fm2 Do".getBytes(java.nio.charset.StandardCharsets.ISO_8859_1),
                false);
        int f = k.objekt("<< /Type /Font /Subtype /Type3 /FontBBox [0 0 10 10] /FontMatrix [0.1 0 0 0.1 0 0] "
                + "/CharProcs << /a " + prozedur + " 0 R >> /Encoding << /Type /Encoding /Differences [97 /a] >> "
                + "/FirstChar 97 /LastChar 97 /Widths [10] /Resources << /XObject << /Fm2 " + schlecht
                + " 0 R >> >> >>");
        k.schriftZusatz("/F9 " + f + " 0 R");
        k.seite(1).roh("BT /F9 12 Tf 50 600 Td (a) Tj ET");
        return k.bytes();
    }

    /** Ein Objekt, dessen Wert die Bibliothek als nichts liest (der Koerper ist nur ein Verweis), neben einer Seite. */
    private static byte[] objektOhneWert(int nr) {
        PdfBaukasten k = basis(nr);
        k.objekt("1 0 R");
        return k.bytes();
    }

    @TestFactory
    Stream<DynamicTest> einUngezaehltesFormularImEigenenDo_istM7_ohneEntpacken() {
        Map<String, Supplier<byte[]>> m = new LinkedHashMap<>();
        m.put("im-formular-als-anhang", () -> formularImFormularImDo(370, ANHANG));
        m.put("im-formular-mit-bildfilter-kette", () -> formularImFormularImDo(371, KETTE));
        m.put("in-zeichenprozedur-als-anhang", () -> formularInZeichenprozedur(372, ANHANG));
        m.put("in-zeichenprozedur-mit-bildfilter-kette", () -> formularInZeichenprozedur(373, KETTE));
        return m.entrySet().stream().map(e -> DynamicTest.dynamicTest(e.getKey(), () -> {
            byte[] datei = e.getValue().get();
            PdfVorpruefung.Befund v = PdfVorpruefung.pruefen(datei, Frist.ab(30_000_000_000L));
            assertEquals(1, v.ungezaehlteStroeme().size(), e.getKey() + ": der Strom gilt als ungezaehlt");
            PdfLeseHilfe.ohneEntpacken("M-7", datei, e.getKey());
            sollwert("M-7", lauf(datei, 10, e.getKey()), e.getKey());
        }));
    }

    @Test
    void einObjektOhneWert_wirftKeineAusnahmeImFlachenGang() {
        // Erweitert durch T-4b: der flache Gang uebersprang bis dahin einen fehlenden Wert nicht (NullPointerException
        // beim Lesen eines Objekts, dessen Koerper nur ein Verweis ist); ueber PdfDatei war das schon M-7
        byte[] datei = objektOhneWert(374);
        assertDoesNotThrow(() -> PdfVorpruefung.pruefen(datei, Frist.ab(30_000_000_000L)));
        assertDoesNotThrow(() -> direkt(datei));
        DateiAbgelehnt a = lauf(datei, 10, "Objekt ohne Wert");
        assertTrue(a == null || a.grund() == Ablehnung.UNGUELTIG, "geladen oder M-7, nie etwas anderes");
    }

    @Test
    void einBildDasNurGezeichnetWird_bleibtImDoUngezaehltUndErlaubt() {
        PdfBaukasten k = basis(376);
        int bild = gross(k, BILD);
        k.seite(1).xobjekt("Im1", bild).zeichne("Im1", 40, 40, 50, 600);
        assertEquals(1, geladen(k.bytes(), 10, "Bild im Do").seiten());
    }
}
