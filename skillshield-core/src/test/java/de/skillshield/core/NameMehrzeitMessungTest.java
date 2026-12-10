package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.TextScannerStandName;
import de.skillshield.core.recognizer.name.NameRecognizer;
import de.skillshield.core.recognizer.telefon.TelefonRecognizer;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestReporter;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * Messung der Mehrzeit des Scans (Plan personennamen-erkennung, Kapitel 7.4, T-1; Anforderung AK-30). Angelegt in
 * T-1, ausgewertet in T-5 und T-6. An der Eingabe des Tests {@code LaufzeitUnterLastTest}
 * ({@code Anfuehrungszeichen.gemischt(40_000)}, rund 4,16 Millionen Zeichen; Vermutung V-7: sie enthaelt keinen
 * Ausloeser) laufen abwechselnd {@code ALT.scan} und {@code standard().scan}: ein Aufwaermlauf je Seite, dann
 * {@link #LAEUFE} Laeufe je Seite, Median. Dazu zur Einordnung der Telefon-Erkenner allein (Vergleichswert des Plans:
 * rund 130 bis 150 ms) und informativ der Ticket-Korpus ({@code SynthetischeServer.ticket()}) auf rund vier
 * Millionen Zeichen wiederholt. Ab T-3 kommt der {@code NameRecognizer} allein hinzu. Die Ausgabe laeuft ueber den
 * {@link TestReporter} und nach {@code target/name-mehrzeit.txt} (nur Zahlen). In T-1 stehen auf beiden Seiten
 * dieselben dreizehn Erkenner: Der Unterschied ist das Grundrauschen der Messung.
 *
 * <p>Die harte Pruefung "hoechstens 10 % Mehrzeit" laeuft nur mit {@code -Dskillshield.mehrzeit=pruefen}
 * ({@code @EnabledIfSystemProperty}); sie schwankt unter Last. qa fuehrt sie in T-5 und T-6 einzeln auf entlastetem
 * Rechner aus. {@code Laufzeitvergleich.K_PFAD_SCANNER} und {@code LaufzeitUnterLastTest} bleiben unberuehrt.
 */
class NameMehrzeitMessungTest {

    /** Zahl der gemessenen Laeufe je Seite (nach einem Aufwaermlauf). */
    static final int LAEUFE = 7;

    /** Hoechste zulaessige Mehrzeit in Prozent (AK-30). */
    static final double GRENZE_PROZENT = 10.0;

    private static long dauerMs(Function<String, List<Finding>> scan, String text) {
        long t0 = System.nanoTime();
        List<Finding> funde = scan.apply(text);
        long ms = (System.nanoTime() - t0) / 1_000_000;
        assertTrue(funde != null, "Fundliste");
        return ms;
    }

    private static long median(long[] werte) {
        long[] kopie = werte.clone();
        Arrays.sort(kopie);
        return kopie[kopie.length / 2];
    }

    /** Ergebnis: Median je Seite in Millisekunden und die Mehrzeit der zweiten Seite in Prozent. */
    record Messung(long altMs, long neuMs, double prozent, long[] alt, long[] neu) {
    }

    /** Misst abwechselnd zwei Scanfunktionen: ein Aufwaermlauf je Seite, dann {@code laeufe} Laeufe je Seite. */
    static Messung messeAbwechselnd(String text, Function<String, List<Finding>> alt,
            Function<String, List<Finding>> neu, int laeufe) {
        dauerMs(alt, text);
        dauerMs(neu, text);
        long[] a = new long[laeufe];
        long[] n = new long[laeufe];
        for (int i = 0; i < laeufe; i++) {
            a[i] = dauerMs(alt, text);
            n[i] = dauerMs(neu, text);
        }
        long ma = median(a);
        long mn = median(n);
        return new Messung(ma, mn, ma == 0 ? 0.0 : (mn - ma) * 100.0 / ma, a, n);
    }

    private static String zeile(String name, Messung m) {
        return name + ": alt=" + m.altMs() + "ms neu=" + m.neuMs() + "ms mehrzeit=" + String.format("%.1f", m.prozent())
                + "% laeufe=" + m.alt().length + " einzel_alt=" + Arrays.toString(m.alt()) + " einzel_neu="
                + Arrays.toString(m.neu()) + "\n";
    }

    private static void schreibe(String datei, String inhalt) throws IOException {
        Path ziel = Path.of("target", datei);
        Files.createDirectories(ziel.getParent());
        Files.writeString(ziel, inhalt, StandardCharsets.UTF_8);
    }

    private static Messung anDerEingabeVonLaufzeitUnterLast() {
        String text = Anfuehrungszeichen.gemischt(40_000);
        return messeAbwechselnd(text, TextScannerStandName.ALT::scan, TextScanner.standard()::scan, LAEUFE);
    }

    @Test
    void messung_anDerEingabeVonLaufzeitUnterLast_beideSeitenGleich_grundrauschen(TestReporter reporter)
            throws IOException {
        String text = Anfuehrungszeichen.gemischt(40_000);
        assertTrue(text.length() > 4_000_000, "rund 4,16 Millionen Zeichen");
        assertEquals(Anfuehrungszeichen.FUNDE_BEI_40_000, TextScannerStandName.ALT.scan(text).size(), "Funde ALT");
        assertEquals(Anfuehrungszeichen.FUNDE_BEI_40_000, TextScanner.standard().scan(text).size(),
                "Funde standard()");
        Messung m = messeAbwechselnd(text, TextScannerStandName.ALT::scan, TextScanner.standard()::scan, LAEUFE);
        StringBuilder bericht = new StringBuilder("Mehrzeit-Messung T-1 (nur Zahlen)\n");
        bericht.append("zeichen=").append(text.length()).append('\n');
        bericht.append(zeile("LaufzeitUnterLast-Eingabe", m));
        // der Telefon-Erkenner allein: Vergleichswert des Plans (Nachtrag zu T-4 des Telefon-Plans)
        TelefonRecognizer telefon = new TelefonRecognizer();
        telefon.detect(text);
        long[] t = new long[LAEUFE];
        for (int i = 0; i < LAEUFE; i++) {
            long t0 = System.nanoTime();
            telefon.detect(text);
            t[i] = (System.nanoTime() - t0) / 1_000_000;
        }
        bericht.append("Telefon-Erkenner allein: median=").append(median(t)).append("ms einzel=")
                .append(Arrays.toString(t)).append('\n');
        // ab T-3: der Namen-Erkenner allein, im selben Lauf gemessen (Plan 7.4, Vergleich mit dem Telefon-Erkenner)
        NameRecognizer namen = new NameRecognizer();
        namen.detect(text);
        long[] nt = new long[LAEUFE];
        for (int i = 0; i < LAEUFE; i++) {
            long t0 = System.nanoTime();
            namen.detect(text);
            nt[i] = (System.nanoTime() - t0) / 1_000_000;
        }
        bericht.append("Namen-Erkenner allein: median=").append(median(nt)).append("ms einzel=")
                .append(Arrays.toString(nt)).append('\n');
        reporter.publishEntry("namen_erkenner_ms_median", String.valueOf(median(nt)));
        reporter.publishEntry("eingabe_zeichen", String.valueOf(text.length()));
        reporter.publishEntry("alt_ms_median", String.valueOf(m.altMs()));
        reporter.publishEntry("neu_ms_median", String.valueOf(m.neuMs()));
        reporter.publishEntry("mehrzeit_prozent", String.format("%.1f", m.prozent()));
        reporter.publishEntry("laeufe_je_seite", String.valueOf(LAEUFE));
        reporter.publishEntry("telefon_erkenner_ms_median", String.valueOf(median(t)));
        schreibe("name-mehrzeit.txt", bericht.toString());
        assertEquals(LAEUFE, m.alt().length);
        assertEquals(LAEUFE, m.neu().length);
    }

    @Test
    void messung_ticketKorpusVierMillionenZeichen_informativ(TestReporter reporter) throws IOException {
        String ticket = SynthetischeServer.ticket();
        String text = ticket.repeat(4_000_000 / ticket.length() + 1);
        Messung m = messeAbwechselnd(text, TextScannerStandName.ALT::scan, TextScanner.standard()::scan, 3);
        reporter.publishEntry("ticket_zeichen", String.valueOf(text.length()));
        reporter.publishEntry("ticket_alt_ms_median", String.valueOf(m.altMs()));
        reporter.publishEntry("ticket_neu_ms_median", String.valueOf(m.neuMs()));
        reporter.publishEntry("ticket_laeufe_je_seite", "3");
        schreibe("name-mehrzeit-ticket.txt", "Ticket-Korpus, informativ (nur Zahlen), zeichen=" + text.length() + "\n"
                + zeile("Ticket-Korpus", m));
        assertEquals(3, m.alt().length);
    }

    @Test
    @EnabledIfSystemProperty(named = "skillshield.mehrzeit", matches = "pruefen")
    void pruefung_hoechstensZehnProzentMehrzeit_nurAufAnforderung(TestReporter reporter) {
        Messung m = anDerEingabeVonLaufzeitUnterLast();
        reporter.publishEntry("alt_ms_median", String.valueOf(m.altMs()));
        reporter.publishEntry("neu_ms_median", String.valueOf(m.neuMs()));
        reporter.publishEntry("mehrzeit_prozent", String.format("%.1f", m.prozent()));
        assertTrue(m.prozent() <= GRENZE_PROZENT, "Mehrzeit ueber " + GRENZE_PROZENT + " Prozent");
    }

    // ------------------------------------------------------------------ Gegenproben der Messung

    @Test
    void gegenprobe_medianUndMehrzeit_werdenRichtigBerechnet() {
        assertEquals(3, median(new long[] {5, 1, 3}));
        assertEquals(4, median(new long[] {9, 1, 4, 7, 2}));
        Messung m = messeAbwechselnd("abc", t -> List.of(), t -> List.of(), 5);
        assertEquals(5, m.alt().length);
        assertTrue(m.prozent() >= -100.0, "Prozent berechnet");
    }

    @Test
    void gegenprobe_einLangsamererScan_hatPositiveMehrzeit() {
        Function<String, List<Finding>> schnell = t -> List.of();
        Function<String, List<Finding>> langsam = t -> {
            long ende = System.nanoTime() + 3_000_000L;
            while (System.nanoTime() < ende) {
                Thread.onSpinWait();
            }
            return List.of();
        };
        Messung m = messeAbwechselnd("abc", schnell, langsam, 5);
        assertTrue(m.neuMs() >= 3, "der langsamere Scan braucht mindestens 3 ms");
        assertTrue(m.neuMs() > m.altMs(), "neu ist langsamer");
    }

    @Test
    void gegenprobe_zeileNenntNurZahlen() {
        Messung m = new Messung(100, 110, 10.0, new long[] {100}, new long[] {110});
        String z = zeile("x", m);
        assertTrue(z.startsWith("x: alt=100ms neu=110ms mehrzeit=10"), z);
        assertTrue(!z.contains("Herr"), "kein Text");
    }
}
