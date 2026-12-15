package de.skillshield.io.pdf;

import static de.skillshield.io.pdf.PdfLeckStellen.marke;
import static de.skillshield.io.pdf.PdfLeseHilfe.geladen;
import static de.skillshield.io.pdf.PdfLeseHilfe.lauf;
import static de.skillshield.io.pdf.PdfLeseHilfe.sollwert;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.Ausgabe;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateibericht;
import de.skillshield.io.GeladeneDatei;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Die bekannten Grenzen G-71 bis G-76 und G-88 bis G-98 (datei-import-pdf T-7, AK-69; Plan Kap. 16): je ein Test
 * {@code bekannteGrenzeGnn_...}. Die Grenzen der Ablehnung zeigen eine Datei, die ein nachsichtiger Leser lesen wuerde
 * und die das Programm trotzdem ablehnt (im Zweifel ablehnen, Weg: neu erzeugen). G-90 und G-94 laufen klein und
 * sicher: G-90 mit einer kleinen Glyphengrenze, G-94 nur ueber die Zaehlung ({@link PdfOperanden}) ohne die Bibliothek;
 * kein Test fuellt den Speicher der Pruef-JVM. G-94 ist vom Nutzer am 14.12.2026 als Grenze angenommen (N-42) und wird
 * hier nur belegt, nicht behoben. Alle Dateien baut {@link PdfBaukasten} oder der Pruefstand ({@link BoesePdfs}); alle
 * Daten sind erfunden.
 */
class PdfBekannteGrenzenSicherheitTest {

    @TempDir
    Path wurzel;

    private static byte[] pruefdatei(String name) {
        return PdfLeseHilfe.boese(name).datei().get();
    }

    private static byte[] seite(String inhalt) {
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().zeile(50, 700, 12, "Text").roh(inhalt);
        return k.bytes();
    }

    private static PdfLeser.Abbruch zaehle(String inhalt) {
        PdfOperanden o = new PdfOperanden(new PdfBudget.Takt(Frist.ab(60_000_000_000L), () -> { }));
        byte[] b = inhalt.getBytes(StandardCharsets.ISO_8859_1);
        o.fuettere(b, b.length);
        try {
            o.pruefen();
            return null;
        } catch (PdfLeser.Abbruch a) {
            return a;
        }
    }

    // ------------------------------------------------------------------------------------------ G-71 bis G-76

    @Test
    void bekannteGrenzeG71_nurFlateDecodeFuerInhalte_andereKompressionsartenLehnenDieDateiAb() {
        for (String name : List.of("lzw-inhalt", "runlength-inhalt", "kette-a85-flate", "flate-flate")) {
            sollwert("M-7", lauf(pruefdatei(name), 30, name), name);
        }
    }

    @Test
    void bekannteGrenzeG72_strengerAufbauLehntAb_auchWennEinNachsichtigerLeserLesenWuerde() {
        for (String name : List.of("kopf-1-byte-davor", "ende-daten-danach", "muell-zwischen-objekten",
                "tiefe-lexer-101", "formular-tiefe-21", "filter-als-verweis", "xref-eintrag-falsch")) {
            sollwert("M-7", lauf(pruefdatei(name), 30, name), name);
        }
        sollwert("M-10", lauf(pruefdatei("size-100001"), 30, "size-100001"), "size-100001");
        assertNull(lauf(pruefdatei("size-100000"), 30, "size-100000"), "genau an der Grenze wird gelesen");
    }

    @Test
    void bekannteGrenzeG73_einStromMitDatenInEinerExternenDateiLehntDieDateiAb_M13() {
        sollwert("M-13", lauf(pruefdatei("extern-strom"), 30, "extern-strom"), "extern-strom");
        DateiAbgelehnt e = lauf(pruefdatei("extern-strom"), 30, "extern-strom");
        assertEquals(Ablehnung.NICHT_GEPRUEFT, e.grund());
    }

    @Test
    void bekannteGrenzeG74_beginntDerGeleseneTextMitPdfKopf_laesstSichDieGespeicherteTextdateiNichtLaden()
            throws Exception {
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().zeile(50, 700, 12, "%PDF-1.4 Beispieltext");
        GeladeneDatei d = PdfFassadeHilfe.laden(PdfFassadeHilfe.schreibe(wurzel, "a.pdf", k.bytes()));
        assertTrue(d.text().startsWith("%PDF-"));
        Ausgabe a = PdfFassadeHilfe.ausgabe(d, PdfFassadeHilfe.pseudonymisiere(d));
        Path txt = PdfFassadeHilfe.schreibe(wurzel, "a.txt", a.bytes());

        DateiAbgelehnt e = PdfFassadeHilfe.ablehnung(txt, 30);

        assertNotNull(e, "die Textdatei wird nicht geladen");
        assertEquals(Ablehnung.ZEICHENSATZ, e.grund(), "M-6");
    }

    @Test
    void bekannteGrenzeG75_haengtDieBibliothekOhneRueckkehr_meldetDasProgrammM21_undLehntWeitereDateienBisDahinAb()
            throws Exception {
        AtomicBoolean frei = new AtomicBoolean();
        Runnable blockade = () -> {
            while (!frei.get()) {
                try {
                    Thread.sleep(10);
                } catch (InterruptedException e) {
                    // bewusst ignoriert: die Bibliothek haengt intern und reagiert nicht
                }
            }
        };
        byte[] gut = BoesePdfs.gut(marke(721));
        try {
            DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class,
                    () -> PdfDatei.lesen(gut, Frist.ab(TimeUnit.MILLISECONDS.toNanos(100)), blockade));
            assertEquals(Ablehnung.ZU_AUFWENDIG, e.grund(), "M-21 nach der Frist");
            assertEquals(Ablehnung.ZU_AUFWENDIG, assertThrows(DateiAbgelehnt.class, () -> PdfDatei.lesen(gut)).grund(),
                    "weitere Dateien werden bis dahin mit M-21 abgelehnt");
        } finally {
            frei.set(true);
        }
        long ende = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < ende) {
            try {
                assertEquals(1, PdfDatei.lesen(gut).seiten());
                return;
            } catch (DateiAbgelehnt weiter) {
                Thread.sleep(20);
            }
        }
        throw new AssertionError("der haengende Faden endete nicht");
    }

    @Test
    void bekannteGrenzeG76_dieBildflaechenEinerSeiteWerdenAufsummiert_auchMehrereKleineBilderLoesenDieRueckfrageAus() {
        PdfBaukasten k = PdfBaukasten.neu();
        int bild = k.bild(8, 8, new byte[64], false, "");
        k.seite().zeile(50, 800, 12, "Text").xobjekt("Im1", bild).zeichne("Im1", 595, 211, 0, 0)
                .zeichne("Im1", 595, 211, 0, 300);
        Dateibericht.Pdf b = geladen(k.bytes(), 30, "G-76").bericht();
        assertEquals(2, b.bilder());
        assertEquals(1, b.seitenMitGrossemBild(), "zusammen mindestens die halbe Seitenflaeche");
        assertTrue(b.rueckfrageNoetig());
    }

    // ------------------------------------------------------------------------------------------ G-88 bis G-92

    @Test
    void bekannteGrenzeG88_strengerSeitenbaum_einKindMitFalschemParentIstM7_ueber200SeitenGewinntM10() {
        byte[] gut = BoesePdfs.gut(marke(722));
        sollwert("M-7", lauf(BoesePdfs.ersetzeErste(gut, "/Parent 2 0 R", "/Parent 1 0 R"), 30, "falsches Parent"),
                "Kind mit falschem Parent");
        sollwert("M-7", lauf(BoesePdfs.ersetzeErste(gut, "/Parent 2 0 R", "/Parenx 2 0 R"), 30, "Parent fehlt"),
                "Kind ohne Parent");
        sollwert("M-10", lauf(pruefdatei("seiten-201"), 30, "201 Seiten"), "mehr als 200 Seiten");
    }

    @Test
    void bekannteGrenzeG89_strengeRessourcen_einLeeresOderNullResourcesUndEinKnotenOhneTypePagesLehnenAb() {
        byte[] gut = BoesePdfs.gut(marke(723));
        String res = "/Resources << /Font << /F1 3 0 R /F2 7 0 R >> >>";
        assertEquals(1, geladen(gut, 10, "Gegenprobe").seiten());
        for (String wert : new String[] {"/Resources null", "/Resources []"}) {
            byte[] boese = BoesePdfs.ersetzeErste(gut, res, wert + " ".repeat(res.length() - wert.length()));
            sollwert("M-7", lauf(boese, 10, wert), wert);
        }
        sollwert("M-7", lauf(BoesePdfs.ersetzeErste(gut, "/Type /Pages", "/Type /Pagez"), 10, "ohne Pages"),
                "Wurzel ohne /Type /Pages");
    }

    @Test
    void bekannteGrenzeG90_mehrAls2000000GlyphenLehnenDieDateiAb_M5_mitKleinerGrenzeGeprueft() {
        assertEquals(2_000_000L, PdfLeser.MAX_GLYPHEN);
        assertEquals(2L * de.skillshield.io.Dateien.MAX_ZEICHEN, PdfLeser.MAX_GLYPHEN);
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().zeile(50, 700, 12, "a".repeat(101), PdfBaukasten.Schrift.TYPE0);
        byte[] datei = k.bytes();
        assertNull(lesenMitGrenze(datei, 101), "genau an der Grenze wird gelesen");
        sollwert("M-5", lesenMitGrenze(datei, 100), "eine Glyphe darueber (kleine Grenze)");
    }

    private static DateiAbgelehnt lesenMitGrenze(byte[] datei, long max) {
        try {
            PdfVorpruefung.Befund v = PdfVorpruefung.pruefen(datei, Frist.ab(30_000_000_000L));
            PdfLeser.lesen(datei, v, Frist.ab(30_000_000_000L), new AtomicInteger()::incrementAndGet, max);
            return null;
        } catch (DateiAbgelehnt e) {
            return e;
        }
    }

    @Test
    void bekannteGrenzeG91_eineType0SchriftOhneToUnicodeGiltAlsUnlesbar_ueber10ProzentM20() {
        Dateibericht.Pdf b = geladen(BoesePdfs.schriftAnteil(189, 11), 30, "G-91").bericht();
        assertEquals(11, b.unlesbareZeichen(), "die Zeichen ohne ToUnicode werden entfernt und gezaehlt");
        sollwert("M-20", lauf(BoesePdfs.schriftAnteil(0, 20), 30, "nur unlesbar"), "nur Type0 ohne ToUnicode");
    }

    @Test
    void bekannteGrenzeG92_mehrAls1000OffeneGrafikzustaendeOderMarkierteInhalteLehnenDieDateiAb_M10() {
        assertNull(lauf(seite("q ".repeat(1_000)), 30, "1000 q"));
        sollwert("M-10", lauf(seite("q ".repeat(1_001)), 30, "1001 q"), "1001 q");
        assertNull(lauf(seite("/a BMC ".repeat(1_000)), 30, "1000 BMC"));
        sollwert("M-10", lauf(seite("/a BMC ".repeat(1_001)), 30, "1001 BMC"), "1001 BMC");
    }

    // ------------------------------------------------------------------------------------------ G-93 bis G-98

    @Test
    void bekannteGrenzeG93_mehrAls10000TokenZwischenZweiOperatorenLehnenAb_M10_eineVerschachtelungUeber100M7() {
        assertEquals(10_000, PdfOperanden.MAX_OPERANDEN);
        assertNull(zaehle("1 ".repeat(10_000)));
        assertEquals(Ablehnung.ARCHIVGRENZEN, zaehle("1 ".repeat(10_001)).ablehnung().grund());
        assertNull(zaehle("[".repeat(100) + "]".repeat(100)));
        assertEquals(Ablehnung.UNGUELTIG, zaehle("[".repeat(101)).ablehnung().grund());
        sollwert("M-10", lauf(seite("1 ".repeat(10_001)), 30, "ueber die Datei"), "10001 Token");
    }

    /**
     * G-94, vom Nutzer als Grenze angenommen (N-42): Die Zaehlung ist umgehbar. Hier nur ueber die Zaehlung selbst,
     * ohne die Bibliothek und ohne Speicherlast: Ein Feld voller unbekannter Woerter ({@code R}) wird nicht
     * abgelehnt, weil jedes Wort die Zaehlung zuruecksetzt; dieselbe Zahl Zahlen im Feld wird abgelehnt. Die
     * Bibliothek wuerde das Feld erst am {@code ]} beenden und alle Eintraege sammeln (am Bytecode von PDFBox 3.0.5
     * belegt, nicht gemessen). Empfohlene spaetere Behebung: N-42.
     */
    @Test
    void bekannteGrenzeG94_dieOperandenZaehlungIstUmgehbar_einFeldMitUnbekanntenWoertern_wirdNichtAbgelehnt() {
        int n = 20_000;
        assertEquals(Ablehnung.ARCHIVGRENZEN, zaehle("[" + "1 ".repeat(n) + "]").ablehnung().grund(),
                "ein Feld aus Zahlen wird gezaehlt und abgelehnt");
        assertNull(zaehle("[" + "R ".repeat(n) + "]"), "dasselbe Feld aus Woertern umgeht die Zaehlung");
        assertNull(zaehle("[" + "[]x ".repeat(n / 4) + "]"), "verschachtelte leere Felder mit Wort dazwischen");
        assertNull(zaehle("<< " + "/a x ".repeat(n / 3) + ">>"), "ein Woerterbuch mit unbekannten Woertern");
    }

    @Test
    void bekannteGrenzeG95_bilderInMusternZaehlenNichtAlsBild() {
        PdfBaukasten k = PdfBaukasten.neu();
        int bild = k.bild(8, 8, new byte[64], false, "");
        int muster = k.strom("/Type /Pattern /PatternType 1 /PaintType 1 /TilingType 1 /BBox [0 0 8 8] /XStep 8 "
                + "/YStep 8 /Resources << /XObject << /Im1 " + bild + " 0 R >> >>",
                "q 8 0 0 8 0 0 cm /Im1 Do Q".getBytes(StandardCharsets.ISO_8859_1), false);
        k.seite().zeile(50, 800, 12, "Text").ressourcen("/Pattern << /P1 " + muster + " 0 R >>")
                .roh("/Pattern cs /P1 scn 0 0 595 842 re f");
        Dateibericht.Pdf b = geladen(k.bytes(), 30, "G-95").bericht();
        assertEquals(0, b.bilder(), "das Bild im Muster zaehlt nicht");
        assertEquals(0, b.seitenMitGrossemBild());
    }

    @Test
    void bekannteGrenzeG96_einEinzigesLesbaresZeichenAufEinerBildseiteVerhindertM19_dannBleibtNurDieRueckfrage() {
        PdfBaukasten k = PdfBaukasten.neu();
        int bild = k.bild(8, 8, new byte[64], false, "");
        k.seite().xobjekt("Im1", bild).zeichne("Im1", 595, 842, 0, 0).zeile(50, 20, 10, "3");
        Dateibericht.Pdf b = geladen(k.bytes(), 30, "G-96").bericht();
        assertEquals(1, b.seitenMitGrossemBild());
        assertTrue(b.rueckfrageNoetig(), "es bleibt die Rueckfrage ueber die Bildflaeche");
        sollwert("M-19", lauf(pruefdatei("bild-seite-erste"), 30, "ohne Textzeichen"), "dieselbe Seite ohne Zeichen");
    }

    @Test
    void bekannteGrenzeG97_dieSchwelleVon10ProzentUnlesbarerZeichenLaesstSichMitFuellzeichenVerduennen_keinLeck() {
        sollwert("M-20", lauf(BoesePdfs.schriftAnteil(89, 11), 30, "11 Prozent"), "ueber der Schwelle");
        PdfDatei.Ergebnis r = geladen(BoesePdfs.schriftAnteil(189, 11), 30, "G-97");
        assertEquals(11, r.bericht().unlesbareZeichen());
        assertFalse(r.text().contains("Ĭ"), "unlesbare Zeichen werden nie ausgegeben");
    }

    @Test
    void bekannteGrenzeG98_einFeldDasZweimalImFeldbaumStehtUndEinAnnotsDasKeinFeldIstLehnenAb_M7() {
        PdfBaukasten doppelt = PdfBaukasten.neu();
        doppelt.seite().zeile(50, 700, 12, "Text");
        int feld = doppelt.objekt("<< /FT /Tx /T (a) >>");
        doppelt.katalogZusatz("/AcroForm << /Fields [" + feld + " 0 R " + feld + " 0 R] >>");
        sollwert("M-7", lauf(doppelt.bytes(), 30, "Feld zweimal"), "Feld zweimal im Feldbaum");
        PdfBaukasten einmal = PdfBaukasten.neu();
        einmal.seite().zeile(50, 700, 12, "Text");
        int eins = einmal.objekt("<< /FT /Tx /T (a) >>");
        einmal.katalogZusatz("/AcroForm << /Fields [" + eins + " 0 R] >>");
        assertNull(lauf(einmal.bytes(), 30, "Feld einmal"), "einmal ist gueltig");
        PdfBaukasten annots = PdfBaukasten.neu();
        annots.seite().zeile(50, 700, 12, "Text").seitenZusatz("/Annots 5");
        sollwert("M-7", lauf(annots.bytes(), 30, "Annots"), "Annots ist kein Feld");
    }

    @Test
    void dieGrenzenDateienFuehrenKeinenNamenInDerAblehnung() throws IOException {
        DateiAbgelehnt e = PdfFassadeHilfe.ablehnung(PdfFassadeHilfe.schreibe(wurzel.resolve("o-" + marke(724)),
                "d-" + marke(724) + ".pdf", pruefdatei("lzw-inhalt")), 30);
        assertEquals(Ablehnung.UNGUELTIG, e.grund());
        assertFalse(PdfFassadeHilfe.sichtbar(e).contains(marke(724)));
    }
}
