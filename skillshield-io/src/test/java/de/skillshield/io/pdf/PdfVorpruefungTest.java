package de.skillshield.io.pdf;

import static de.skillshield.io.pdf.BoesePdfs.einSeite;
import static de.skillshield.io.pdf.BoesePdfs.gut;
import static de.skillshield.io.pdf.BoesePdfs.hinten;
import static de.skillshield.io.pdf.BoesePdfs.latin1;
import static de.skillshield.io.pdf.BoesePdfs.text;
import static de.skillshield.io.pdf.PdfLeckStellen.marke;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Teilart;
import de.skillshield.io.pdf.BoesePdfs.Boese;
import de.skillshield.io.pdf.BoesePdfs.Stufe;
import de.skillshield.io.pdf.PdfLeckStellen.Stelle;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

/**
 * Tests der Vorpruefung (datei-import-pdf T-3, D-15, N-1, N-9): alle Pruefstand-Dateien mit der Stufe
 * {@code VORPRUEFUNG} werden mit genau ihrem Sollwert in ihrer Frist abgelehnt; alle Dateien spaeterer Stufen und alle
 * gueltigen Dateien (Zwillinge, Fehlalarm-Korpus, Korpus-PDFs, Referenz-Ticket, Zufalls-PDFs, Berichtsdateien)
 * bestehen sie, ausser der benannten Liste nach N-1. Dazu die Grenzen an der Grenze und plus eins, Zaehler, die
 * Reihenfolge Verschluesselung vor Entpacken, Querverweise, Mischdateien, abgeschnittene Dateien und Ketten von
 * {@code /Prev}, die Frist. Der Pruefstand wird nicht veraendert: ein Treffer waere ein Fehler des Produkts.
 */
class PdfVorpruefungTest {

    private static final long LANG = 60_000_000_000L;

    /** Anzahl der Pruefstand-Dateien mit Stufe VORPRUEFUNG (Auftrag T-3, Plan Kap. 14). */
    private static final int ANZAHL_VORPRUEFUNG = 68;

    /**
     * Die benannte Liste nach N-1: Dateien spaeterer Stufe, die die Vorpruefung schon ablehnt, mit dem Sollwert. Die
     * Verweisung der Laenge auf den Strom selbst ist nach D-15.4 schon in der Vorpruefung M-7 (die verwiesene Laenge
     * ist kein Ganzzahl-Objekt); der Pruefstand fuehrt sie als Stufe LESER, der Sollwert M-7 ist gleich.
     */
    private static final Map<String, String> STUFE_AUSNAHMEN = Map.of("selbstverweis-laenge", "M-7");

    private static void pruefen(byte[] b) throws DateiAbgelehnt {
        PdfVorpruefung.pruefen(b, Frist.ab(LANG));
    }

    private static DateiAbgelehnt abgelehnt(byte[] b) {
        return assertThrows(DateiAbgelehnt.class, () -> pruefen(b));
    }

    private static void sollwert(String soll, DateiAbgelehnt e, String name) {
        assertEquals(Integer.parseInt(soll.substring(2)), e.grund().nummer(), name + " " + soll);
        assertEquals(e.grund().name(), e.getMessage(), "die Meldung ist nur der Aufzaehlungswert: " + name);
        assertNull(e.getCause(), name);
        if (e.grund() == Ablehnung.NICHT_GEPRUEFT) {
            assertEquals(Teilart.EXTERNE_VERWEISE, e.teilart().orElseThrow(), name);
        }
    }

    private static Boese datei(String name) {
        return BoesePdfs.alle().stream().filter(b -> b.name().equals(name)).findFirst().orElseThrow();
    }

    /** Fuehrt die Vorpruefung in der Frist der Datei aus und gibt die Ablehnung oder {@code null} zurueck. */
    private static DateiAbgelehnt lauf(byte[] bytes, int fristSekunden, String name) {
        return assertTimeoutPreemptively(Duration.ofSeconds(fristSekunden), () -> {
            try {
                pruefen(bytes);
                return null;
            } catch (DateiAbgelehnt e) {
                return e;
            }
        }, "Frist ueberschritten: " + name);
    }

    // ------------------------------------------------------------------------------------------ Pruefstand

    @TestFactory
    Stream<DynamicTest> stufeVorpruefung_jedeDateiGenauMitIhremSollwertInIhrerFrist() {
        List<Boese> liste = BoesePdfs.alle().stream().filter(b -> b.stufe() == Stufe.VORPRUEFUNG).toList();
        assertEquals(ANZAHL_VORPRUEFUNG, liste.size(), "die Zahl der Dateien der Stufe VORPRUEFUNG");
        return liste.stream().map(b -> DynamicTest.dynamicTest(b.name(), () -> {
            assertFalse(b.gueltig(), b.name());
            DateiAbgelehnt e = lauf(b.datei().get(), b.fristSekunden(), b.name());
            assertTrue(e != null, "die Vorpruefung muss ablehnen: " + b.name() + " soll " + b.erwartung());
            sollwert(b.erwartung(), e, b.name());
        }));
    }

    /**
     * Messung gegen Mehrdeutigkeit: an welcher Stelle der Vorpruefung jede Datei der Stufe VORPRUEFUNG abgelehnt wird
     * (Methode und Zeile des Wurfs); die Datei {@code target/datei-messung/pdf-vorpruefung-stellen.txt} lesen Mensch
     * und Pruefer, der Test selbst verlangt nur, dass je Datei eine Stelle in der Vorpruefung liegt.
     */
    @Test
    void messung_stelleDerAblehnungJeDatei_liegtInDerVorpruefung() {
        List<String> zeilen = new ArrayList<>();
        for (Boese b : BoesePdfs.alle()) {
            if (b.stufe() != Stufe.VORPRUEFUNG && !STUFE_AUSNAHMEN.containsKey(b.name())) {
                continue;
            }
            DateiAbgelehnt e = lauf(b.datei().get(), b.fristSekunden(), b.name());
            StackTraceElement stelle = Arrays.stream(e.getStackTrace())
                    .filter(f -> f.getClassName().contains("PdfVorpruefung")
                            || f.getClassName().contains("PdfLexer") || f.getClassName().contains("PdfEntpacker"))
                    .filter(f -> !f.getMethodName().equals("ungueltig") && !f.getMethodName().equals("zuViel"))
                    .findFirst().orElseThrow();
            zeilen.add(b.name() + "|" + b.erwartung() + "|" + stelle.getClassName().replaceAll(".*\\.", "") + "."
                    + stelle.getMethodName() + ":" + stelle.getLineNumber());
        }
        de.skillshield.io.DateiTestHilfe.schreibeMessung("pdf-vorpruefung-stellen.txt", zeilen);
        assertEquals(ANZAHL_VORPRUEFUNG + 1, zeilen.size());
    }

    @Test
    void spaetereStufenUndGueltigeDateien_bestehenDieVorpruefung_ausserDerBenanntenListe() {
        List<String> fehler = new ArrayList<>();
        List<String> abgelehntAusnahmen = new ArrayList<>();
        int geprueft = 0;
        for (Boese b : BoesePdfs.alle()) {
            if (b.stufe() == Stufe.VORPRUEFUNG || b.stufe() == Stufe.LESESTELLE) {
                continue;
            }
            geprueft++;
            DateiAbgelehnt e = lauf(b.datei().get(), b.fristSekunden(), b.name());
            if (e == null) {
                if (STUFE_AUSNAHMEN.containsKey(b.name())) {
                    fehler.add("Ausnahme besteht doch: " + b.name());
                }
            } else if (STUFE_AUSNAHMEN.containsKey(b.name())) {
                abgelehntAusnahmen.add(b.name());
                assertEquals(STUFE_AUSNAHMEN.get(b.name()), b.erwartung(), "gleicher Sollwert wie im Pruefstand");
                sollwert(STUFE_AUSNAHMEN.get(b.name()), e, b.name());
            } else {
                fehler.add(b.name() + " (" + b.stufe() + ") abgelehnt mit " + e.grund());
            }
        }
        assertEquals(List.of(), fehler);
        assertEquals(List.copyOf(STUFE_AUSNAHMEN.keySet()), abgelehntAusnahmen);
        long lesestelle = BoesePdfs.alle().stream().filter(b -> b.stufe() == Stufe.LESESTELLE).count();
        assertEquals(2, lesestelle, "null-byte und datei-10-mib-plus1");
        assertEquals(121, BoesePdfs.alle().size());
        assertEquals(121 - ANZAHL_VORPRUEFUNG - lesestelle, geprueft);
    }

    @Test
    void stufeLesestelle_liegtVorDerVorpruefung_dieDateienSindEntwederGueltigOderM7() {
        for (Boese b : BoesePdfs.alle()) {
            if (b.stufe() != Stufe.LESESTELLE) {
                continue;
            }
            DateiAbgelehnt e = lauf(b.datei().get(), b.fristSekunden(), b.name());
            if (b.datei().get().length == 0) {
                assertEquals(Ablehnung.UNGUELTIG, e.grund(), b.name());
            } else {
                assertNull(e, b.name() + ": nur zu gross, sonst gueltig");
            }
        }
    }

    @Test
    void jederZwillingBestehtDieVorpruefung() {
        int n = 0;
        for (Boese b : BoesePdfs.alle()) {
            if (b.zwilling() != null) {
                n++;
                assertNull(lauf(b.zwilling().get(), 30, "Zwilling von " + b.name()), "Zwilling von " + b.name());
            }
        }
        assertEquals(100, n, "die boesen Dateien mit Zwilling (die uebrigen 21 sind gueltige Grenzdateien)");
    }

    @Test
    void leckStellen_dieAbgelehntenMitIhremSollwert_alleanderenbestehen() {
        int abgelehnt = 0;
        for (Stelle s : PdfLeckStellen.alle()) {
            DateiAbgelehnt e = lauf(s.datei().get(), 30, s.name());
            boolean vorpruefung = switch (s.erwartung()) {
                case M7, M8, M13 -> !s.name().equals("xfa-formular");
                default -> false;
            };
            if (!vorpruefung) {
                assertNull(e, "Stelle " + s.nr() + " " + s.name());
                continue;
            }
            abgelehnt++;
            String soll = switch (s.erwartung()) {
                case M7 -> "M-7";
                case M8 -> "M-8";
                default -> "M-13";
            };
            assertTrue(e != null, "Stelle " + s.nr() + " " + s.name());
            sollwert(soll, e, s.name());
        }
        assertEquals(3, abgelehnt, "verschluesselt, beschaedigt, extern");
    }

    @Test
    void fehlalarmKorpus_nullAblehnungen() {
        List<PdfFehlalarmKorpus.Pdf> alle = PdfFehlalarmKorpus.alle();
        assertEquals(PdfFehlalarmKorpus.DATEIEN, alle.size());
        for (PdfFehlalarmKorpus.Pdf p : alle) {
            assertNull(lauf(p.bytes(), 30, p.name()), p.name());
        }
    }

    @Test
    void korpusPdfsReferenzTicketBerichtUndZufalls_nullAblehnungen() {
        int n = 0;
        for (PdfKorpusSaetze.KorpusPdf k : PdfKorpusSaetze.standard()) {
            assertNull(lauf(k.bytes(), 30, k.korpus()), k.korpus());
            n++;
        }
        for (PdfKorpusSaetze.KorpusPdf k : PdfKorpusSaetze.mitStoerzeichen()) {
            assertNull(lauf(k.bytes(), 30, k.korpus()), k.korpus());
            n++;
        }
        assertNull(lauf(ReferenzTicketPdf.fliesstext(), 30, "fliesstext"));
        assertNull(lauf(ReferenzTicketPdf.tabelle(), 30, "tabelle"));
        assertNull(lauf(ReferenzTicketPdf.umbruch(), 30, "umbruch"));
        assertNull(lauf(PdfBerichtDateien.silbentrennung(), 30, "silbentrennung"));
        assertNull(lauf(PdfBerichtDateien.zaehlung(), 30, "zaehlung"));
        for (ZufallsPdfs.ZufallsPdf z : ZufallsPdfs.alle()) {
            assertNull(lauf(z.bytes(), 30, "zufall-" + z.nr()), "zufall-" + z.nr());
            n++;
        }
        assertEquals(26 + 100, n);
    }

    // ------------------------------------------------------------------------------------------ Grenzen

    @Test
    void strom_16MiB_genauUndPlusEins_zaehlerNieUeberGrenzePlusEins() throws DateiAbgelehnt {
        long[] genau = {0, PdfVorpruefung.MAX_STROEME};
        PdfVorpruefung.pruefen(datei("strom-16mib-genau").datei().get(), Frist.ab(LANG), genau,
                PdfVorpruefung.MAX_STROM);
        assertEquals(PdfVorpruefung.MAX_STROM, genau[0]);
        long[] plus = {0, PdfVorpruefung.MAX_STROEME};
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> PdfVorpruefung.pruefen(
                datei("strom-16mib-plus1").datei().get(), Frist.ab(LANG), plus, PdfVorpruefung.MAX_STROM));
        assertEquals(Ablehnung.ARCHIVGRENZEN, e.grund());
        assertEquals(PdfVorpruefung.MAX_STROM + 1L, plus[0]);
    }

    @Test
    void gesamt_32MiB_genauUndPlusEins_zaehlerNieUeberGrenzePlusEins() throws DateiAbgelehnt {
        long[] genau = {0, PdfVorpruefung.MAX_STROEME};
        PdfVorpruefung.pruefen(datei("viele-stroeme-32mib-genau").datei().get(), Frist.ab(LANG), genau,
                PdfVorpruefung.MAX_STROM);
        assertEquals(PdfVorpruefung.MAX_STROEME, genau[0]);
        long[] plus = {0, PdfVorpruefung.MAX_STROEME};
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> PdfVorpruefung.pruefen(
                datei("viele-stroeme-32mib-plus1").datei().get(), Frist.ab(LANG), plus, PdfVorpruefung.MAX_STROM));
        assertEquals(Ablehnung.ARCHIVGRENZEN, e.grund());
        assertEquals(PdfVorpruefung.MAX_STROEME + 1L, plus[0]);
    }

    @Test
    void bomben_brechenBeiGrenzePlusEinsAb() {
        for (String name : List.of("bombe-inhalt-17mib", "bombe-kleine-laenge", "bombe-objektstrom",
                "bombe-querverweisstrom", "bombe-schrift")) {
            long[] z = {0, PdfVorpruefung.MAX_STROEME};
            DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> PdfVorpruefung.pruefen(
                    datei(name).datei().get(), Frist.ab(LANG), z, PdfVorpruefung.MAX_STROM), name);
            assertEquals(Ablehnung.ARCHIVGRENZEN, e.grund(), name);
            // der abbrechende Strom steht bei Grenze plus eins; davor koennen nur die kleinen Stroeme der Seite stehen
            assertTrue(z[0] >= PdfVorpruefung.MAX_STROM + 1L && z[0] <= PdfVorpruefung.MAX_STROM + 1L + 4_096,
                    name + ": " + z[0]);
        }
    }

    @Test
    void bildUndAnhangStroeme_werdenWederEntpacktNochGezaehlt() throws DateiAbgelehnt {
        for (String name : List.of("bild-bombe", "anhang-bombe-nie-entpackt", "bild-100000")) {
            long[] z = {0, PdfVorpruefung.MAX_STROEME};
            PdfVorpruefung.pruefen(datei(name).datei().get(), Frist.ab(LANG), z, PdfVorpruefung.MAX_STROM);
            assertEquals(0, z[0], name);
        }
    }

    @Test
    void eigenerKleinerStromGrenzwert_wirdBeiGrenzeUndPlusEinsErzwungen() throws DateiAbgelehnt {
        PdfBaukasten k = einSeite(marke(97));
        k.strom("/Type /PruefStrom", new byte[300], true);
        byte[] datei = k.bytes();
        long[] zGenau = {0, 10_000};
        PdfVorpruefung.pruefen(datei, Frist.ab(LANG), zGenau, 300);
        assertEquals(300, zGenau[0], "genau an der Grenze wird entpackt");
        long[] zEng = {0, 10_000};
        DateiAbgelehnt e1 = assertThrows(DateiAbgelehnt.class,
                () -> PdfVorpruefung.pruefen(datei, Frist.ab(LANG), zEng, 299));
        assertEquals(Ablehnung.ARCHIVGRENZEN, e1.grund());
        assertEquals(300, zEng[0], "der Zaehler steht bei Grenze plus eins");
        long[] zGesamtGenau = {0, 300};
        PdfVorpruefung.pruefen(datei, Frist.ab(LANG), zGesamtGenau, 1_000);
        assertEquals(300, zGesamtGenau[0]);
        long[] zGesamt = {0, 299};
        DateiAbgelehnt e2 = assertThrows(DateiAbgelehnt.class,
                () -> PdfVorpruefung.pruefen(datei, Frist.ab(LANG), zGesamt, 1_000));
        assertEquals(Ablehnung.ARCHIVGRENZEN, e2.grund());
        assertEquals(300, zGesamt[0], "der Zaehler steht bei Grenze plus eins");
    }

    @Test
    void objekte_hunderttausendErlaubt_hunderttausendUndEinsM10() {
        assertNull(lauf(vieleObjekte(PdfVorpruefung.MAX_OBJEKTE), 30, "100000 Objekte"));
        DateiAbgelehnt e = lauf(vieleObjekte(PdfVorpruefung.MAX_OBJEKTE + 1), 30, "100001 Objekte");
        assertEquals(Ablehnung.ARCHIVGRENZEN, e.grund());
    }

    /** Eine Datei mit {@code n} Objekten gleicher Nummer (die Tabelle nennt nur das letzte), {@code /Size} 2. */
    private static byte[] vieleObjekte(int n) {
        ByteArrayOutputStream a = new ByteArrayOutputStream();
        a.writeBytes(latin1("%PDF-1.7\n"));
        int letzter = 0;
        for (int i = 0; i < n; i++) {
            letzter = a.size();
            a.writeBytes(latin1("1 0 obj\nnull\nendobj\n"));
        }
        int xref = a.size();
        a.writeBytes(latin1("xref\n0 2\n" + String.format("%010d 65535 f \n%010d 00000 n \n", 0, letzter)
                + "trailer\n<< /Size 2 /Root 1 0 R >>\nstartxref\n" + xref + "\n%%EOF\n"));
        return a.toByteArray();
    }

    @Test
    void objektstrom_mitMehrAlsHunderttausendObjekten_istM10() {
        byte[] g = einSeite(marke(96)).xrefStrom(true).bytes();
        String s = text(g);
        int i = s.indexOf("/Type /ObjStm /N ");
        int j = s.indexOf(" >>", i);
        String alt = s.substring(i - 3, j + 3);
        String n = alt.substring(alt.indexOf("/N ") + 3, alt.indexOf(" /First"));
        String neu = alt.replace(" /", "/").replace("<< ", "<<").replace(" >>", ">>").replace("/N " + n,
                "/N " + (PdfVorpruefung.MAX_OBJEKTE + 1));
        assertTrue(neu.length() <= alt.length(), "die Ersetzung ist nicht laenger");
        neu = neu + " ".repeat(alt.length() - neu.length());
        byte[] kaputt = latin1(s.substring(0, i - 3) + neu + s.substring(j + 3));
        assertEquals(g.length, kaputt.length);
        DateiAbgelehnt e = abgelehnt(kaputt);
        assertEquals(Ablehnung.ARCHIVGRENZEN, e.grund());
    }

    // ------------------------------------------------------------------------------------------ Verschluesselung

    @Test
    void verschluesselungInEinemAelterenTrailer_wirdVorDemEntpackenGefunden() {
        PdfBaukasten k = einSeite(marke(95));
        PdfVerschluesselung.anwenden(k, PdfVerschluesselung.Art.AES_128, false);
        byte[] basis = k.bytes();
        byte[] bombe = PdfBaukasten.flate(new byte[PdfVorpruefung.MAX_STROM + 1_000_000]);
        byte[] datei = PdfBaukasten.aendern(basis, k.inhaltsobjekt(1),
                PdfBaukasten.stromObjekt("/Filter /FlateDecode", bombe));
        long[] z = {0, PdfVorpruefung.MAX_STROEME};
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> PdfVorpruefung.pruefen(datei, Frist.ab(LANG), z,
                PdfVorpruefung.MAX_STROM));
        assertEquals(Ablehnung.GESCHUETZT, e.grund(), "M-8 und nicht M-10: nichts wurde entpackt");
        assertEquals(0, z[0]);
    }

    @Test
    void verschluesselungImNeuestenTrailer_einerDateiMitZweiFassungen() {
        PdfBaukasten k = einSeite(marke(94));
        byte[] basis = k.bytes();
        byte[] neu = PdfBaukasten.aendern(basis, k.inhaltsobjekt(1), PdfBaukasten.stromObjekt("", latin1("q Q\n")));
        assertNull(lauf(neu, 30, "ohne"));
        String s = text(neu);
        int t = s.lastIndexOf("/Root 1 0 R");
        byte[] mit = latin1(s.substring(0, t) + "/Encrypt 1 0 R" + s.substring(t + "/Root 1 0 R".length()));
        // die Laenge aendert sich: die Tabelle der neuen Fassung wurde vor dem Trailer geschrieben, startxref bleibt
        assertEquals(Ablehnung.GESCHUETZT, abgelehnt(mit).grund());
    }

    @Test
    void encryptMitHexName_undAlsNull_wirdAbgelehnt() {
        byte[] g = gut(marke(93));
        String s = text(g);
        int t = s.lastIndexOf("/Root 1 0 R");
        byte[] hex = latin1(s.substring(0, t) + "/Encr#79pt null " + s.substring(t));
        assertEquals(Ablehnung.GESCHUETZT, abgelehnt(hex).grund());
    }

    // ------------------------------------------------------------------------------------------ Kopf und Ende

    @Test
    void kopf_dieErlaubtenUndDieAbgelehntenFassungen() {
        byte[] g = gut(marke(92));
        for (String v : List.of("1.0", "1.1", "1.2", "1.3", "1.4", "1.5", "1.6", "1.7", "2.0")) {
            byte[] b = BoesePdfs.ersetzeErste(g, "%PDF-1.7", "%PDF-" + v);
            assertNull(lauf(b, 30, v), "Fassung " + v);
        }
        for (String v : List.of("1.8", "1.9", "2.1", "3.0", "0.9", "1.x", "1,7")) {
            byte[] b = BoesePdfs.ersetzeErste(g, "%PDF-1.7", "%PDF-" + v);
            assertEquals(Ablehnung.UNGUELTIG, abgelehnt(b).grund(), "Fassung " + v);
        }
        byte[] cr = BoesePdfs.ersetzeErste(g, "%PDF-1.7\n", "%PDF-1.7\r");
        assertNull(lauf(cr, 30, "Zeilenende CR"));
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(BoesePdfs.ersetzeErste(g, "%PDF-1.7\n", "%PDF-1.7 ")).grund());
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(BoesePdfs.ersetzeErste(g, "%PDF-1.7", "%pdf-1.7")).grund());
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(BoesePdfs.ersetzeErste(g, "%PDF-1.7", "%PDF 1.7")).grund());
    }

    @Test
    void leerKurzUndKeinKopf_sindM7() {
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(new byte[0]).grund());
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(new byte[] {'%'}).grund());
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(latin1("%PDF-1.7")).grund());
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(latin1("%PDF-1.7\n")).grund());
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(latin1("%PDF-1.7\n%%EOF\n")).grund());
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(latin1("Dies ist eine Textdatei.\n")).grund());
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(new byte[100]).grund());
        byte[] zufall = new byte[5_000];
        new java.util.Random(7L).nextBytes(zufall);
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(zufall).grund());
    }

    @Test
    void muellNachEof_nurLeerraumIstErlaubt() {
        byte[] g = gut(marke(91));
        assertNull(lauf(hinten(g, " \r\n\t\0\f"), 30, "Leerraum danach"));
        assertNull(lauf(hinten(g, "\n\n\n"), 30, "Leerzeilen danach"));
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(hinten(g, "x")).grund());
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(hinten(g, "\n\n%")).grund());
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(hinten(g, "\0\0\0 1")).grund());
        byte[] ohneEnde = Arrays.copyOf(g, g.length - 1);
        assertNull(lauf(ohneEnde, 30, "ohne das letzte Zeilenende"));
    }

    @Test
    void abgeschnitteneDateien_jedeKuerzungVonZweiBisHundertBytes_istM7() {
        byte[] eine = gut(marke(90));
        byte[] zwei = BoesePdfs.zweiFassungen(marke(89), marke(88));
        for (byte[] g : List.of(eine, zwei)) {
            // bis 100 Bytes bleibt der Schnitt in der letzten Fassung (danach waere die aeltere Fassung eine gueltige
            // Datei)
            for (int n = 2; n <= 100 && n < g.length; n++) {
                DateiAbgelehnt e = lauf(Arrays.copyOf(g, g.length - n), 10, "gekuerzt um " + n);
                assertTrue(e != null, "gekuerzt um " + n);
                assertEquals(Ablehnung.UNGUELTIG, e.grund(), "gekuerzt um " + n);
            }
        }
    }

    @Test
    void jedesAbschneidenAnJederStelle_stuerztNieAbMitFremderAusnahme() {
        byte[] g = BoesePdfs.zweiFassungen(marke(87), marke(86));
        int bestanden = 0;
        for (int n = 0; n < g.length; n++) {
            byte[] kurz = Arrays.copyOf(g, n);
            DateiAbgelehnt e = lauf(kurz, 10, "Praefix " + n);
            if (e == null) {
                bestanden++;
            } else {
                assertEquals(Ablehnung.UNGUELTIG, e.grund(), "Praefix " + n);
            }
        }
        // nur die Enden der ersten Fassung (mit und ohne Zeilenende) sind selbst gueltige Dateien
        assertTrue(bestanden >= 1 && bestanden <= 4, "bestanden: " + bestanden);
    }

    // ------------------------------------------------------------------------------------------ Ketten

    @Test
    void dreiFassungen_kettenVonPrev_bestehen() {
        PdfBaukasten k = einSeite(marke(85));
        byte[] basis = k.bytes();
        int nr = k.inhaltsobjekt(1);
        byte[] eins = PdfBaukasten.aendern(basis, nr, PdfBaukasten.stromObjekt("", latin1("q Q\n")));
        byte[] zwei = PdfBaukasten.aendern(eins, nr, PdfBaukasten.stromObjekt("", latin1("Q q\n")));
        assertEquals(3, text(zwei).split("%%EOF", -1).length - 1, "drei Fassungen");
        assertNull(lauf(zwei, 30, "drei Fassungen"));
    }

    /** Eine Seite mit einem Bild von 20 000 Byte: die Versaetze der Fassungen haben alle fuenf Stellen. */
    private static PdfBaukasten grosseBasis(String marke) {
        PdfBaukasten k = einSeite(marke);
        int bild = k.bild(8, 8, new byte[20_000], false, "");
        k.seite(1).xobjekt("Im1", bild).zeichne("Im1", 10, 10, 50, 600);
        return k;
    }

    @Test
    void prevAufDenEigenenAbschnitt_istM7() {
        PdfBaukasten k = grosseBasis(marke(84));
        byte[] basis = k.bytes();
        byte[] zwei = PdfBaukasten.aendern(basis, k.inhaltsobjekt(1), PdfBaukasten.stromObjekt("", latin1("q Q\n")));
        assertNull(lauf(zwei, 30, "zwei Fassungen"));
        String s = text(zwei);
        int sx = s.lastIndexOf("startxref\n") + 10;
        String neuerOffset = s.substring(sx, s.indexOf('\n', sx));
        int p = s.lastIndexOf("/Prev ") + 6;
        int e = s.indexOf(' ', p);
        byte[] selbst = latin1(s.substring(0, p) + neuerOffset + s.substring(e));
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(selbst).grund(), "Prev auf den eigenen Abschnitt");
    }

    @Test
    void zweierkreis_mitDreiFassungen_istM7() {
        PdfBaukasten k = grosseBasis(marke(82));
        byte[] basis = k.bytes();
        int nr = k.inhaltsobjekt(1);
        byte[] eins = PdfBaukasten.aendern(basis, nr, PdfBaukasten.stromObjekt("", latin1("q Q\n")));
        byte[] zwei = PdfBaukasten.aendern(eins, nr, PdfBaukasten.stromObjekt("", latin1("Q q\n")));
        String s = text(zwei);
        int sx = s.lastIndexOf("startxref\n") + 10;
        String neuesteStelle = s.substring(sx, s.indexOf('\n', sx));
        int zweitePrev = s.lastIndexOf("/Prev ") + 6;
        int erstePrev = s.lastIndexOf("/Prev ", zweitePrev - 7) + 6;
        int ende = s.indexOf(' ', erstePrev);
        String alt = s.substring(erstePrev, ende);
        assertTrue(neuesteStelle.length() <= alt.length(), "gleich lange Zahl moeglich");
        String gleichLang = "0".repeat(alt.length() - neuesteStelle.length()) + neuesteStelle;
        byte[] kreis = latin1(s.substring(0, erstePrev) + gleichLang + s.substring(ende));
        assertEquals(zwei.length, kreis.length);
        assertNull(lauf(zwei, 30, "ohne Kreis"));
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(kreis).grund());
    }

    @Test
    void hybridMitXRefStm_bestehtMitGueltigemStrom_undScheitertBeiTabelle() {
        byte[] g = einSeite(marke(81)).xrefStrom(true).bytes();
        String s = text(g);
        int sx = s.lastIndexOf("startxref\n") + 10;
        int x = Integer.parseInt(s.substring(sx, s.indexOf('\n', sx)));
        int si = s.lastIndexOf("/Size ") + 6;
        String size = s.substring(si, s.indexOf(' ', si));
        int t = g.length;
        String anhang = "xref\n0 1\n0000000000 65535 f \ntrailer\n<< /Size " + size + " /Root 1 0 R /XRefStm " + x
                + " >>\nstartxref\n" + t + "\n%%EOF\n";
        assertNull(lauf(hinten(g, anhang), 30, "Hybrid"));
        byte[] tabelle = gut(marke(80));
        String ts = text(tabelle);
        int tx = Integer.parseInt(ts.substring(ts.lastIndexOf("startxref\n") + 10, ts.lastIndexOf("\n%%EOF")));
        String falsch = "xref\n0 1\n0000000000 65535 f \ntrailer\n<< /Size 9 /Root 1 0 R /XRefStm " + tx
                + " >>\nstartxref\n" + tabelle.length + "\n%%EOF\n";
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(hinten(tabelle, falsch)).grund());
    }

    // ------------------------------------------------------------------------------------------ Querverweisstrom

    /** Packt den Querverweisstrom mit PNG-Vorhersage (Typ 2 = Up) und Flate; {@code zeilenTyp} ist das Typbyte. */
    private static byte[] xrefMitPng(byte[] b, int zeilenTyp, int ueberzaehlig) {
        return xrefMitPng(b, zeilenTyp, ueberzaehlig, true, "DecodeParms");
    }

    /** Wie oben; {@code flate} false laesst den Strom ungefiltert, {@code schluessel}: DecodeParms oder DP. */
    private static byte[] xrefMitPng(byte[] b, int zeilenTyp, int ueberzaehlig, boolean flate, String schluessel) {
        String s = text(b);
        int p = s.lastIndexOf("startxref\n") + 10;
        int x = Integer.parseInt(s.substring(p, s.indexOf('\n', p)));
        int ds = s.indexOf("stream\n", x) + 7;
        int de = s.indexOf("\nendstream", ds);
        byte[] roh = Arrays.copyOfRange(b, ds, de);
        int zeilen = roh.length / 7;
        byte[] vor = new byte[zeilen * 8 + ueberzaehlig];
        for (int r = 0; r < zeilen; r++) {
            vor[r * 8] = (byte) zeilenTyp;
            for (int c = 0; c < 7; c++) {
                int oben = r > 0 ? roh[(r - 1) * 7 + c] : 0;
                vor[r * 8 + 1 + c] = (byte) (roh[r * 7 + c] - (zeilenTyp == 2 ? oben : 0));
            }
        }
        byte[] gepackt = flate ? PdfBaukasten.flate(vor) : vor;
        String kopf = s.substring(x, ds);
        int lp = kopf.lastIndexOf("/Length ");
        String neuerKopf = kopf.substring(0, lp) + (flate ? "/Filter /FlateDecode " : "") + "/" + schluessel
                + " << /Predictor 12 /Columns 7 >> /Length " + gepackt.length + " >>\nstream\n";
        ByteArrayOutputStream a = new ByteArrayOutputStream();
        a.write(b, 0, x);
        a.writeBytes(latin1(neuerKopf));
        a.writeBytes(gepackt);
        a.writeBytes(latin1("\nendstream\nendobj\nstartxref\n" + x + "\n%%EOF\n"));
        return a.toByteArray();
    }

    @Test
    void querverweisstrom_mitPngVorhersage_wirdAufgeloestUndGeprueft() {
        byte[] g = einSeite(marke(79)).xrefStrom(true).bytes();
        assertNull(lauf(xrefMitPng(g, 2, 0), 30, "PNG Up"));
        assertNull(lauf(xrefMitPng(g, 0, 0), 30, "PNG ohne"));
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(xrefMitPng(g, 5, 0)).grund(), "unbekannter Zeilentyp");
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(xrefMitPng(g, 2, 3)).grund(), "Zeile unvollstaendig");
        // eine Vorhersage gegen falsche Zeilentypen liefert andere Eintraege: der Querverweis stimmt nicht mehr
        byte[] kaputt = xrefMitPng(g, 1, 0);
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(kaputt).grund());
    }

    // ------------------------------------------------------------------------------- Mischdateien, Ausnahmen

    @Test
    void mischdateien_werdenAbgelehnt() {
        byte[] g = gut(marke(78));
        byte[] zip = BoesePdfs.zip("a.txt", latin1("Marke " + marke(78)));
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(BoesePdfs.anhaengen(zip, g)).grund(), "Zip vor der PDF");
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(BoesePdfs.anhaengen(g, zip)).grund(), "Zip nach der PDF");
        // gleiche Laenge, damit allein der Gang ueber die oberste Ebene den Fehler findet: der Kommentar nach dem Kopf
        String kommentar = "%âãÏÓ";
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(BoesePdfs.ersetzeErste(g, kommentar, "TEXT!")).grund(),
                "Text zwischen den Objekten");
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(BoesePdfs.ersetzeErste(g, kommentar, "<<>> ")).grund(),
                "Woerterbuch ohne Objekt");
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(BoesePdfs.ersetzeErste(g, kommentar, "12 34")).grund(),
                "Zahlen ohne Objekt");
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(BoesePdfs.ersetzeErste(g, kommentar, "[1 2]")).grund(),
                "Feld ohne Objekt");
    }

    @Test
    void kommentareZwischenObjekten_sindErlaubt() {
        byte[] g = gut(marke(77));
        String kommentar = "%âãÏÓ";
        assertNull(lauf(BoesePdfs.ersetzeErste(g, kommentar, "%abcd"), 30, "anderer Kommentar"));
        assertNull(lauf(BoesePdfs.ersetzeErste(g, kommentar, "%    "), 30, "Kommentar aus Leerzeichen"));
        assertNull(lauf(BoesePdfs.ersetzeErste(g, kommentar, "     "), 30, "Leerraum"));
    }

    @Test
    void ausnahmenTragenKeinenText() {
        byte[] g = gut(marke(76));
        DateiAbgelehnt e = abgelehnt(hinten(g, "lecktest-76@example.org"));
        assertFalse(e.toString().contains("lecktest"));
        assertFalse(String.valueOf(e.getMessage()).contains("lecktest"));
        assertNull(e.getCause());
        assertEquals(0, e.getSuppressed().length);
    }

    @Test
    void dieFristWirdInDerVorpruefungGeprueft() {
        byte[] g = gut(marke(75));
        assertThrows(Frist.Abgelaufen.class, () -> PdfVorpruefung.pruefen(g, Frist.ab(0)));
        assertDoesNotThrow(() -> pruefen(g));
    }

    @Test
    void externeStroeme_sindM13_mitTeilartExterneVerweise() {
        for (String name : List.of("extern-strom", "externer-filter")) {
            DateiAbgelehnt e = abgelehnt(datei(name).datei().get());
            assertEquals(Ablehnung.NICHT_GEPRUEFT, e.grund(), name);
            assertEquals(Teilart.EXTERNE_VERWEISE, e.teilart().orElseThrow(), name);
        }
        PdfBaukasten k = einSeite(marke(74));
        k.stromRoh("<< /FDecodeParms << >> /Length 0 >>", new byte[0]);
        assertEquals(Ablehnung.NICHT_GEPRUEFT, abgelehnt(k.bytes()).grund());
    }

    // ------------------------------------------------------------------------------------------ Laufzeit

    private static long besteZeit(byte[] b, int wiederholungen) throws DateiAbgelehnt {
        long beste = Long.MAX_VALUE;
        for (int i = 0; i < wiederholungen; i++) {
            long t0 = System.nanoTime();
            pruefen(b);
            beste = Math.min(beste, System.nanoTime() - t0);
        }
        return beste;
    }

    @Test
    void laufzeit_linear_doppelteGroesseHoechstensDasZweieinhalbfache() throws DateiAbgelehnt {
        byte[] klein = BoesePdfs.mitSize(marke(73), 45_000);
        byte[] gross = BoesePdfs.mitSize(marke(73), 90_000);
        besteZeit(klein, 3);
        long t1 = besteZeit(klein, 7);
        long t2 = besteZeit(gross, 7);
        assertTrue(t2 <= 2.5 * t1 + 5_000_000L, "Objekte: " + t1 + " -> " + t2 + " ns");
        byte[] k = flateStrom(6 * BoesePdfs.MIB);
        byte[] g = flateStrom(12 * BoesePdfs.MIB);
        besteZeit(k, 2);
        long s1 = besteZeit(k, 5);
        long s2 = besteZeit(g, 5);
        assertTrue(s2 <= 2.5 * s1 + 5_000_000L, "Entpacken: " + s1 + " -> " + s2 + " ns");
    }

    private static byte[] flateStrom(int groesse) {
        PdfBaukasten k = einSeite(marke(72));
        k.strom("/Type /PruefStrom", new byte[groesse], true);
        return k.bytes();
    }

    // ------------------------------------------------------------------------------------------ Quellen

    @Test
    void dieVorpruefungBenutztKeineBibliothekKeinNetzKeineAusgabe() throws IOException {
        // nur die Dateien der Vorpruefung: der Leser mit der Bibliothek (T-4) liegt im selben Paket
        Path wurzel = Path.of("src", "main", "java", "de", "skillshield", "io", "pdf");
        List<Path> dateien;
        try (Stream<Path> s = Files.list(wurzel)) {
            dateien = s.filter(p -> List.of("Frist.java", "PdfEntpacker.java", "PdfLexer.java",
                    "PdfVorpruefung.java").contains(p.getFileName().toString())).sorted().toList();
        }
        assertEquals(4, dateien.size(), "die Quellen der Vorpruefung wurden gefunden");
        for (Path p : dateien) {
            String t = Files.readString(p, StandardCharsets.UTF_8);
            for (String verboten : List.of("org.apache", "java.net", "System.out", "System.err", "printStackTrace",
                    "java.util.regex", ".matches(", ".split(", "replaceAll(", "Files.", "java.io.File")) {
                assertFalse(t.contains(verboten), p.getFileName() + " enthaelt " + verboten);
            }
        }
    }

    // ------------------------------------------------------------------------------ Durchlauf 2: Lesedifferenzen

    /** S-1: Die Bibliothek beendet eine Klammer-Zeichenfolge bei ) mit Zeilenende und / oder >; der Lexer nicht. */
    @Test
    void klammerText_offeneKlammerZeilenendeUndSchraegstrich_versteckteSchluesselSindM7() {
        byte[] g = gut(marke(70));
        String s = text(g);
        int t = s.lastIndexOf("/Root 1 0 R");
        for (String trenner : List.of("\n", "\r", "\r\n", "\n  ", "\r\n\t", "\n\n")) {
            for (String ziel : List.of("/", ">")) {
                String versteck = "/X (a(b)" + trenner + ziel + "Encrypt 5 0 R %)";
                byte[] b = latin1(s.substring(0, t) + versteck + " " + s.substring(t));
                assertEquals(Ablehnung.UNGUELTIG, abgelehnt(b).grund(), "Trailer " + trenner.length() + ziel);
            }
        }
        PdfBaukasten strom = einSeite(marke(70));
        strom.stromRoh("<< /X (a(b)\n/Filter /FlateDecode %) /Length 0 >>", new byte[0]);
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(strom.bytes()).grund(), "Stromwoerterbuch");
        PdfBaukasten objstm = einSeite(marke(70)).xrefStrom(true);
        objstm.objekt("<< /X (a(b)\r\n/Filter /A %) >>");
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(objstm.bytes()).grund(), "Objektstrom");
    }

    /** M-A: Auch eine maskierte schliessende Klammer laeuft bei der Bibliothek durch die Endepruefung. */
    @Test
    void klammerText_maskierteKlammerZeilenendeUndSchraegstrich_versteckteSchluesselSindM7() {
        byte[] g = gut(marke(63));
        String s = text(g);
        int t = s.lastIndexOf("/Root 1 0 R");
        for (String trenner : List.of("\n", "\r", "\r\n")) {
            for (String ziel : List.of("/", ">")) {
                String name = trenner.length() + ziel;
                byte[] trailer = latin1(s.substring(0, t) + "/X (a\\)" + trenner + ziel + "Encrypt 5 0 R %) "
                        + s.substring(t));
                assertEquals(Ablehnung.UNGUELTIG, abgelehnt(trailer).grund(), "Trailer " + name);
                PdfBaukasten strom = einSeite(marke(63));
                strom.stromRoh("<< /X (a\\)" + trenner + ziel + "Filter /FlateDecode %) /Length 0 >>", new byte[0]);
                assertEquals(Ablehnung.UNGUELTIG, abgelehnt(strom.bytes()).grund(), "Stromwoerterbuch " + name);
            }
        }
        for (String gueltig : List.of("(a\\) b)", "(a\\))", "(a\\)\nplain)", "(a\\)\\\n/b)", "(a\\051\n/b)")) {
            byte[] b = latin1(s.substring(0, t) + "/X " + gueltig + " " + s.substring(t));
            assertNull(lauf(b, 30, gueltig), gueltig);
        }
    }

    @Test
    void klammerText_gewoehnlicheFaelleBleibenGueltig() {
        byte[] g = gut(marke(69));
        String s = text(g);
        int t = s.lastIndexOf("/Root 1 0 R");
        // geschlossen, danach Zeilenende und Schluessel: echter Schluessel (M-8), kein Fehler des Lexers
        byte[] echt = latin1(s.substring(0, t) + "/X (abc)\n/Encrypt 5 0 R " + s.substring(t));
        assertEquals(Ablehnung.GESCHUETZT, abgelehnt(echt).grund());
        // offene Klammer, Zeilenende, aber kein Schluessel danach
        byte[] ohne = latin1(s.substring(0, t) + "/X (a(b)\nplain) " + s.substring(t));
        assertNull(lauf(ohne, 30, "Zeilenende ohne Schluessel"));
        byte[] inner = latin1(s.substring(0, t) + "/X (a(b) /c) " + s.substring(t));
        assertNull(lauf(inner, 30, "Schluessel ohne Zeilenende"));
    }

    /** S-2: Vorhersagefilter ohne Flate liest die Bibliothek nicht; ein ungefilterter Strom mit Parametern ist M-7. */
    @Test
    void decodeParmsOhneFlate_istM7() {
        byte[] g = einSeite(marke(68)).xrefStrom(true).bytes();
        assertNull(lauf(xrefMitPng(g, 0, 0, true, "DecodeParms"), 30, "mit Flate"));
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(xrefMitPng(g, 0, 0, false, "DecodeParms")).grund(),
                "ungefilterter Querverweisstrom mit Predictor");
        PdfBaukasten k = einSeite(marke(68));
        k.stromRoh("<< /DecodeParms << /Predictor 12 /Columns 6 >> /Length 0 >>", new byte[0]);
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(k.bytes()).grund(), "ungefilterter Strom");
        PdfBaukasten leer = einSeite(marke(68));
        leer.stromRoh("<< /DecodeParms null /Length 0 >>", new byte[0]);
        assertNull(lauf(leer.bytes(), 30, "DecodeParms null"));
    }

    /** S-3: Die Bibliothek liest Parameter ersatzweise aus /DP. */
    @Test
    void abkuerzungDp_inEinemStromwoerterbuch_istM7() {
        byte[] g = einSeite(marke(67)).xrefStrom(true).bytes();
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(xrefMitPng(g, 0, 0, true, "DP")).grund(),
                "Flate-Querverweisstrom mit DP");
        PdfBaukasten k = einSeite(marke(67));
        k.strom("/DP << /Predictor 12 /Columns 6 >>", new byte[100], true);
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(k.bytes()).grund(), "Flate-Strom mit DP");
    }

    /** S-4: Eine Stelle mit Leerraum davor ist derselbe Abschnitt; er wird einmal gelesen. */
    @Test
    void xrefStmUeberVieleVersatze_wirdNurEinmalGelesen_dannM7() {
        byte[] g = einSeite(marke(66)).xrefStrom(true).bytes();
        String s = text(g);
        int sx = s.lastIndexOf("startxref\n");
        int x = Integer.parseInt(s.substring(sx + 10, s.indexOf('\n', sx + 10)));
        int si = s.lastIndexOf("/Size ") + 6;
        String size = s.substring(si, s.indexOf(' ', si));
        int neu = x + 400;
        StringBuilder a = new StringBuilder(s.substring(0, x)).append("\n".repeat(400)).append(s, x, sx)
                .append("startxref\n").append(neu).append("\n%%EOF\n");
        int vorher = -1;
        for (int i = 1; i <= 400; i++) {
            int off = a.length();
            a.append("xref\n0 1\n0000000000 65535 f \ntrailer\n<< /Size ").append(size).append(" /Root 1 0 R /XRefStm ")
                    .append(neu - i).append(vorher >= 0 ? " /Prev " + vorher : "").append(" >>\nstartxref\n")
                    .append(off).append("\n%%EOF\n");
            vorher = off;
        }
        long[] z = {0, PdfVorpruefung.MAX_STROEME, 0};
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> PdfVorpruefung.pruefen(latin1(a.toString()),
                Frist.ab(LANG), z, PdfVorpruefung.MAX_STROM));
        assertEquals(Ablehnung.UNGUELTIG, e.grund());
        assertTrue(z[2] <= 3, "gelesene Abschnitte: " + z[2]);
    }

    /**
     * S-5, Plan N-18 d: Die Summe der Eintraege aller Querverweisstroeme ist hoechstens {@code MAX_OBJEKTE}: zehn
     * Abschnitte zu je 10 000 Eintraegen bestehen, ein Abschnitt mit einem Eintrag mehr ist M-10.
     */
    @Test
    void eintraegeAusQuerverweisstroemen_summeGenauHunderttausendUndPlusEins() {
        int[] genau = new int[10];
        Arrays.fill(genau, 10_000);
        assertNull(lauf(xrefKette(genau), 30, "genau 100000 Eintraege"));
        int[] plus = genau.clone();
        plus[0] = 10_001;
        DateiAbgelehnt e = lauf(xrefKette(plus), 30, "100001 Eintraege");
        assertEquals(Ablehnung.ARCHIVGRENZEN, e.grund());
    }

    /** Eine Kette von Querverweisstroemen mit je {@code anzahl[i]} freien Eintraegen (Flate). */
    private static byte[] xrefKette(int[] anzahl) {
        ByteArrayOutputStream a = new ByteArrayOutputStream();
        a.writeBytes(latin1("%PDF-1.7\n"));
        int vorher = -1;
        int start = 0;
        for (int i = 1; i <= anzahl.length; i++) {
            byte[] daten = PdfBaukasten.flate(new byte[7 * anzahl[i - 1]]);
            start = a.size();
            a.writeBytes(latin1(i + " 0 obj\n<< /Type /XRef /Size 100000 /W [1 4 2] /Index [0 " + anzahl[i - 1]
                    + "] /Filter /FlateDecode" + (vorher >= 0 ? " /Prev " + vorher : "") + " /Length "
                    + daten.length + " >>\nstream\n"));
            a.writeBytes(daten);
            a.writeBytes(latin1("\nendstream\nendobj\n"));
            vorher = start;
        }
        a.writeBytes(latin1("startxref\n" + start + "\n%%EOF\n"));
        return a.toByteArray();
    }

    @Test
    void eintragMitNummerAbSize_istM7() {
        byte[] g = gut(marke(65));
        String s = text(g);
        int i = s.lastIndexOf("/Size ") + 6;
        int e = s.indexOf(' ', i);
        byte[] klein = latin1(s.substring(0, i) + "2" + s.substring(e));
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(klein).grund());
        assertNull(lauf(g, 30, "Original"));
    }

    // ------------------------------------------------------------------------------ Durchlauf 2: Pruefreihenfolge

    /** R-1: Encrypt nur im ueber /XRefStm erreichten Querverweisstrom, mit einer Bombe davor. */
    @Test
    void verschluesselungNurImXRefStmStrom_wirdVorDemEntpackenGefunden() {
        PdfBaukasten k = PdfVerschluesselung.anwenden(einSeite(marke(64)).xrefStrom(true),
                PdfVerschluesselung.Art.AES_128, false);
        k.strom("/Type /PruefStrom", new byte[PdfVorpruefung.MAX_STROM + 1_000], true);
        byte[] g = k.bytes();
        String s = text(g);
        int sx = s.lastIndexOf("startxref\n") + 10;
        int x = Integer.parseInt(s.substring(sx, s.indexOf('\n', sx)));
        int si = s.lastIndexOf("/Size ") + 6;
        String size = s.substring(si, s.indexOf(' ', si));
        byte[] hybrid = hinten(g, "xref\n0 1\n0000000000 65535 f \ntrailer\n<< /Size " + size
                + " /Root 1 0 R /XRefStm " + x + " >>\nstartxref\n" + g.length + "\n%%EOF\n");
        assertFalse(text(hybrid).substring(text(hybrid).lastIndexOf("\nxref\n")).contains("/Encrypt"),
                "der Encrypt-Eintrag steht nur im Querverweisstrom");
        long[] z = {0, PdfVorpruefung.MAX_STROEME};
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> PdfVorpruefung.pruefen(hybrid, Frist.ab(LANG), z,
                PdfVorpruefung.MAX_STROM));
        assertEquals(Ablehnung.GESCHUETZT, e.grund(), "M-8 und nicht die Bombe davor");
        assertEquals(0, z[0]);
    }

    /** R-2: /Size ueber der Grenze (M-10) kommt nach den Fehlern des Gangs und der Querverweise. */
    @Test
    void zweiFehler_sizeUeberGrenzeUndAndererFehler_derFruehereInDerPlanreihenfolgeGewinnt() {
        for (String name : List.of("extern-strom", "xref-eintrag-falsch", "strom-ohne-endstream",
                "crypt-filter")) {
            Boese b = datei(name);
            byte[] g = b.datei().get();
            String s = text(g);
            int i = s.lastIndexOf("/Size ") + 6;
            int e = s.indexOf(' ', i);
            byte[] zwei = latin1(s.substring(0, i) + (PdfVorpruefung.MAX_OBJEKTE + 1) + s.substring(e));
            DateiAbgelehnt ab = abgelehnt(zwei);
            sollwert(b.erwartung(), ab, name + " mit /Size ueber der Grenze");
        }
        byte[] nur = datei("size-100001").datei().get();
        assertEquals(Ablehnung.ARCHIVGRENZEN, abgelehnt(nur).grund());
    }
}
