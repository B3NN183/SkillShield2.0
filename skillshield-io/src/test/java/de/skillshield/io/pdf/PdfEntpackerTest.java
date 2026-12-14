package de.skillshield.io.pdf;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Tests des Entpackers und der Frist (datei-import-pdf T-3, D-15.6, AK-33, AK-32): Grenze und Grenze plus eins je
 * Strom und gesamt, der Zaehler ueberschreitet Grenze plus eins nie, Fehler im Kopf, abgeschnittene und kaputte
 * Daten, Bomben, Frist. Der Zaehler zaehlt die erzeugten Bytes, nie eine Angabe aus den Daten.
 */
@Timeout(60)
class PdfEntpackerTest {

    private static final Frist LANG = Frist.ab(60_000_000_000L);

    private static byte[] gepackt(byte[] daten) {
        return PdfBaukasten.flate(daten);
    }

    private static DateiAbgelehnt fehler(byte[] a, int grenze, long[] gesamt) {
        return assertThrows(DateiAbgelehnt.class,
                () -> PdfEntpacker.flate(a, 0, a.length, grenze, gesamt, true, LANG));
    }

    @Test
    void entpackt_undGibtDieBytesZurueck() throws DateiAbgelehnt {
        byte[] daten = "Zeile eins\nZeile zwei\n".getBytes(StandardCharsets.US_ASCII);
        byte[] a = gepackt(daten);
        long[] gesamt = {0, 1_000};
        assertArrayEquals(daten, PdfEntpacker.flate(a, 0, a.length, 100, gesamt, true, LANG));
        assertEquals(daten.length, gesamt[0]);
    }

    @Test
    void mitVorgeschaltetenBytes_liestNurDenAbschnitt() throws DateiAbgelehnt {
        byte[] daten = new byte[100];
        Arrays.fill(daten, (byte) 'a');
        byte[] g = gepackt(daten);
        byte[] a = new byte[g.length + 20];
        System.arraycopy(g, 0, a, 10, g.length);
        Arrays.fill(a, 0, 10, (byte) 'x');
        long[] gesamt = {0, 1_000};
        assertArrayEquals(daten, PdfEntpacker.flate(a, 10, 10 + g.length, 100, gesamt, true, LANG));
    }

    @Test
    void behaltenFalse_zaehltNurUndGibtNullZurueck() throws DateiAbgelehnt {
        byte[] a = gepackt(new byte[500]);
        long[] gesamt = {0, 1_000};
        assertNull(PdfEntpacker.flate(a, 0, a.length, 500, gesamt, false, LANG));
        assertEquals(500, gesamt[0]);
    }

    @Test
    void einzelstrom_genauAnDerGrenze_undGrenzePlusEins() throws DateiAbgelehnt {
        byte[] genau = gepackt(new byte[1_000]);
        long[] z1 = {0, 1_000_000};
        assertEquals(1_000, PdfEntpacker.flate(genau, 0, genau.length, 1_000, z1, true, LANG).length);
        assertEquals(1_000, z1[0]);
        byte[] plus1 = gepackt(new byte[1_001]);
        long[] z2 = {0, 1_000_000};
        DateiAbgelehnt e = fehler(plus1, 1_000, z2);
        assertEquals(Ablehnung.ARCHIVGRENZEN, e.grund());
        assertEquals(1_001, z2[0], "der Zaehler steht bei Grenze plus eins");
    }

    @Test
    void einzelstrom_grosseBombe_brichtBeiGrenzePlusEinsAb_nichtDanach() {
        int grenze = PdfVorpruefung.MAX_STROM;
        byte[] bombe = gepackt(new byte[grenze + 1_000_000]);
        assertTrue(bombe.length < 100_000, "die Bombe ist klein");
        long[] gesamt = {0, Long.MAX_VALUE / 2};
        DateiAbgelehnt e = fehler(bombe, grenze, gesamt);
        assertEquals(Ablehnung.ARCHIVGRENZEN, e.grund());
        assertEquals(grenze + 1L, gesamt[0]);
    }

    @Test
    void einzelstrom_genau16MiB_wirdEntpackt() throws DateiAbgelehnt {
        byte[] a = gepackt(new byte[PdfVorpruefung.MAX_STROM]);
        long[] gesamt = {0, PdfVorpruefung.MAX_STROEME};
        assertNull(PdfEntpacker.flate(a, 0, a.length, PdfVorpruefung.MAX_STROM, gesamt, false, LANG));
        assertEquals(PdfVorpruefung.MAX_STROM, gesamt[0]);
    }

    @Test
    void gesamtgrenze_genauUndPlusEins_ueberMehrereStroeme() throws DateiAbgelehnt {
        long[] gesamt = {0, 1_000};
        byte[] a = gepackt(new byte[400]);
        PdfEntpacker.flate(a, 0, a.length, 1_000, gesamt, false, LANG);
        PdfEntpacker.flate(a, 0, a.length, 1_000, gesamt, false, LANG);
        byte[] rest = gepackt(new byte[200]);
        PdfEntpacker.flate(rest, 0, rest.length, 1_000, gesamt, false, LANG);
        assertEquals(1_000, gesamt[0], "genau an der Grenze ist erlaubt");
        byte[] eins = gepackt(new byte[1]);
        DateiAbgelehnt e = fehler(eins, 1_000, gesamt);
        assertEquals(Ablehnung.ARCHIVGRENZEN, e.grund());
        assertEquals(1_001, gesamt[0]);
    }

    @Test
    void gesamtgrenze_derZaehlerBleibtBeiGrenzePlusEins_auchBeiGrosserBombe() {
        long[] gesamt = {900, 1_000};
        byte[] bombe = gepackt(new byte[10_000_000]);
        DateiAbgelehnt e = fehler(bombe, 1 << 27, gesamt);
        assertEquals(Ablehnung.ARCHIVGRENZEN, e.grund());
        assertEquals(1_001, gesamt[0]);
    }

    @Test
    void kopfFehler_sindM7() {
        byte[] g = gepackt(new byte[10]);
        byte[] cmf = g.clone();
        cmf[0] = 0x77;
        assertEquals(Ablehnung.UNGUELTIG, fehler(cmf, 100, new long[] {0, 100}).grund());
        byte[] pruef = g.clone();
        pruef[1] ^= 0x01;
        assertEquals(Ablehnung.UNGUELTIG, fehler(pruef, 100, new long[] {0, 100}).grund());
        byte[] woerterbuch = BoesePdfs.zlibMitWoerterbuch(new byte[10]);
        assertEquals(Ablehnung.UNGUELTIG, fehler(woerterbuch, 100, new long[] {0, 100}).grund());
        assertEquals(Ablehnung.UNGUELTIG, fehler(new byte[0], 100, new long[] {0, 100}).grund());
        assertEquals(Ablehnung.UNGUELTIG, fehler(new byte[] {0x78}, 100, new long[] {0, 100}).grund());
        assertEquals(Ablehnung.UNGUELTIG, fehler(new byte[] {0x78, (byte) 0x9C}, 100, new long[] {0, 100}).grund());
    }

    @Test
    void kaputteUndAbgeschnittene_sindM7() {
        byte[] g = gepackt("abcdefghij".repeat(50).getBytes(StandardCharsets.US_ASCII));
        for (int n = 3; n < g.length - 6; n += 3) {
            byte[] kurz = Arrays.copyOf(g, n);
            DateiAbgelehnt e = fehler(kurz, 10_000, new long[] {0, 10_000});
            assertEquals(Ablehnung.UNGUELTIG, e.grund(), "abgeschnitten bei " + n);
        }
        byte[] muell = g.clone();
        Arrays.fill(muell, 2, muell.length, (byte) 0xFF);
        assertEquals(Ablehnung.UNGUELTIG, fehler(muell, 10_000, new long[] {0, 10_000}).grund());
    }

    @Test
    void derFehlerTraegtKeinenInhalt() {
        byte[] g = gepackt("lecktest-98@example.org".getBytes(StandardCharsets.US_ASCII));
        g[0] = 0x77;
        DateiAbgelehnt e = fehler(g, 100, new long[] {0, 100});
        assertFalse(e.toString().contains("lecktest"));
        assertNull(e.getCause());
    }

    @Test
    void dieFristWirdGeprueft() {
        byte[] a = gepackt(new byte[1000]);
        assertThrows(Frist.Abgelaufen.class,
                () -> PdfEntpacker.flate(a, 0, a.length, 2000, new long[] {0, 2000}, true, Frist.ab(0)));
    }

    // ------------------------------------------------------------------------------------------ Frist

    @Test
    void frist_abgelaufen_wirftOhneTextUndUrsache() {
        Frist f = Frist.ab(0);
        Frist.Abgelaufen e = assertThrows(Frist.Abgelaufen.class, f::pruefen);
        assertNull(e.getMessage());
        assertNull(e.getCause());
        assertEquals(0, e.getStackTrace().length);
        assertTrue(f.restNanos() <= 0);
    }

    @Test
    void frist_negativeDauerIstAbgelaufen_langeDauerNicht() {
        assertThrows(Frist.Abgelaufen.class, () -> Frist.ab(-5).pruefen());
        Frist lang = Frist.ab(Long.MAX_VALUE);
        lang.pruefen();
        assertTrue(lang.restNanos() > 0);
        Frist f = Frist.ab(60_000_000_000L);
        long r1 = f.restNanos();
        long r2 = f.restNanos();
        assertTrue(r1 > 0 && r2 <= r1 && r1 <= 60_000_000_000L);
    }

    @Test
    void frist_laeuftNachDerDauerAb() throws InterruptedException {
        Frist f = Frist.ab(20_000_000L);
        long start = System.nanoTime();
        while (f.restNanos() > 0 && System.nanoTime() - start < 5_000_000_000L) {
            Thread.onSpinWait();
        }
        assertThrows(Frist.Abgelaufen.class, f::pruefen);
        assertTrue(System.nanoTime() - start >= 20_000_000L);
    }
}
