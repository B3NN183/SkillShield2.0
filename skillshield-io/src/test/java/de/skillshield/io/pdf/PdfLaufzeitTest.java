package de.skillshield.io.pdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.GeladeneDatei;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Laufzeit (datei-import-pdf T-7, AK-64): Laden, Lesen und Bereinigen einer Pruef-PDF mit 200 Seiten und rund
 * 1.000.000 Zeichen ueber die Fassade dauert hoechstens das Zehnfache des Scans desselben eingefuegten Textes
 * (Verhaeltnis auf demselben Rechner, Median von drei Laeufen, nie absolute Sekunden); ein absichtlich verlangsamter
 * Leser (eine Bremse, die elf Scandauern wartet) laesst dieselbe Pruefung scheitern. Die absoluten Zeiten stehen im
 * Bericht ({@code target/datei-messung}). Die Obergrenze von 60 Sekunden (D-6) gilt weiter. Alle Daten sind erfunden.
 */
class PdfLaufzeitTest {

    private static final double MAX_FAKTOR = 10.0;
    private static final int LAEUFE = 3;

    @TempDir
    Path wurzel;

    /** 200 Seiten mit je 50 Zeilen zu 98 Zeichen aus erfundenen Woertern; nur ein kleiner Teil traegt Funde. */
    private static byte[] grossesDokument() {
        String[] woerter = {"Dienst", "neu", "gestartet", "Berechtigungsfehler", "Ticket", "Export", "Version",
            "Server", "Abrechnungsexport", "Melder", "Rolle", "Schema", "Update", "Doku", "Verbindung", "Benutzer"};
        PdfBaukasten k = PdfBaukasten.neu().flate(true);
        int pos = 0;
        for (int s = 0; s < 200; s++) {
            PdfBaukasten.Seite seite = k.seite();
            double y = 800;
            for (int z = 0; z < 50; z++) {
                StringBuilder b = new StringBuilder();
                if ((s * 50 + z) % 97 == 0) {
                    b.append("kollege").append((s + z) % 90).append("@example.org ");
                }
                while (b.length() < 98) {
                    b.append(woerter[pos++ % woerter.length]).append(' ');
                }
                seite.zeile(50, y, 6, b.substring(0, 97).stripTrailing() + ".");
                y -= 8.5;
            }
        }
        return k.bytes();
    }

    /** Median der Zeiten in Millisekunden von {@code LAEUFE} Laeufen. */
    private static long median(Callable<?> lauf) throws Exception {
        long[] zeit = new long[LAEUFE];
        for (int i = 0; i < LAEUFE; i++) {
            long t0 = System.nanoTime();
            lauf.call();
            zeit[i] = (System.nanoTime() - t0) / 1_000_000;
        }
        Arrays.sort(zeit);
        return zeit[LAEUFE / 2];
    }

    /** Das Verhaeltnis der Zeit des Lesers zur Zeit des Scans; die Pruefung der Obergrenze. */
    static double faktor(long leserMs, long scanMs) {
        return (double) leserMs / Math.max(1, scanMs);
    }

    @Test
    void ak64_dasLesenDauertHoechstensDasZehnfacheDesScansDesselbenTextes_undUnter60Sekunden() throws Exception {
        byte[] bytes = grossesDokument();
        Path datei = PdfFassadeHilfe.schreibe(wurzel, "gross.pdf", bytes);
        Function<String, List<Finding>> scanner = DateiTestHilfe.standard();
        GeladeneDatei geladen = PdfFassadeHilfe.laden(datei);
        String text = geladen.text();
        assertEquals(200, geladen.bericht().pdf().orElseThrow().seiten());
        assertTrue(text.length() >= 950_000 && text.length() <= 1_000_000, "Zeichen: " + text.length());

        long leser = median(() -> PdfFassadeHilfe.laden(datei));
        long scan = median(() -> scanner.apply(text));
        double faktor = faktor(leser, scan);

        DateiTestHilfe.schreibeMessung("t7-laufzeit.txt", List.of("AK-64 (T-7): 200 Seiten, " + text.length()
                + " Zeichen, Datei " + bytes.length + " Byte", "Laden, Lesen, Bereinigen (Median von " + LAEUFE
                + "): " + leser + " ms; Scan desselben Textes: " + scan + " ms; Faktor "
                + String.format(Locale.ROOT, "%.2f", faktor) + " (Obergrenze " + MAX_FAKTOR + ", 60 s)"));
        assertTrue(faktor <= MAX_FAKTOR, "Faktor " + faktor);
        assertTrue(leser < 60_000, "Zeit " + leser + " ms");
    }

    @Test
    void ak64_einAbsichtlichVerlangsamterLeserLaesstDiePruefungScheitern() throws Exception {
        byte[] bytes = grossesDokument();
        Path datei = PdfFassadeHilfe.schreibe(wurzel, "gross.pdf", bytes);
        Function<String, List<Finding>> scanner = DateiTestHilfe.standard();
        String text = PdfFassadeHilfe.laden(datei).text();
        long scan = median(() -> scanner.apply(text));
        long bremse = (long) (MAX_FAKTOR + 1) * Math.max(1, scan);

        long t0 = System.nanoTime();
        Thread.sleep(bremse); // die Bremse: elf Scandauern Wartezeit vor dem Lesen
        PdfFassadeHilfe.laden(datei);
        long langsam = (System.nanoTime() - t0) / 1_000_000;

        assertFalse(faktor(langsam, scan) <= MAX_FAKTOR, "die Pruefung schlaegt beim langsamen Leser an: Faktor "
                + faktor(langsam, scan));
        assertTrue(faktor(10, 1) <= MAX_FAKTOR && faktor(11, 1) > MAX_FAKTOR, "die Pruefung selbst: 10 besteht");
    }
}
