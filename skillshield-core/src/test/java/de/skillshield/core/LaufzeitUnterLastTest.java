package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.general.PathRecognizer;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestReporter;

/**
 * Nachweis unter Last (einsatzreife T-3, Plan 1.5 Punkt 6; AK-5): Ein Hilfsprozess ({@link Lastgenerator}) lastet
 * alle Prozessorkerne aus; waehrenddessen bestehen die umgestellten Zeitpruefungen an drei Stellvertretern dreimal
 * hintereinander:
 * <ol>
 * <li>der Aufbau von {@code PathRecognizerUnixTest.ak49DreizehnAnfuehrungszeichenArtenMitUnixKoepfen} (alle dreizehn
 * Anfuehrungszeichen, Erkenner und Scanner gegen die Kalibrierung, dazu das Wachstum des Erkenners);</li>
 * <li>der laengste Fall von {@link BegriffeGrenzlastTest} (Eingabe 7: Scan mit Begriffen, Pseudonymisierung,
 * Rueckuebersetzung, Scan ohne Begriffe gegen den Referenzlauf);</li>
 * <li>ein {@code ak49}-Fall mit einer Million Zeichen ({@code "/a/b "} 200 000-mal) mit exakter Fundzahl.</li>
 * </ol>
 * Die Pruefungen werden dabei nicht gelockert: es gelten dieselben Faktoren und Grenzen wie ohne Last. Der Test
 * startet nur einen Java-Prozess mit der Testklasse {@link Lastgenerator} (nur Rechnen, keine Datei, kein Netz), liest
 * von ihm eine Zeile und beendet ihn im {@code finally}; seine eigene Zeitgrenze sichert den Abbruch des Tests. Die
 * Kalibrierzeit ohne und mit Last steht als Eintrag im Testbericht.
 */
class LaufzeitUnterLastTest {

    private static final int WIEDERHOLUNGEN = 3;
    /**
     * Eigene Zeitgrenze des Lastgenerators: Der Test braucht etwa 160 Sekunden (gemessen, ein Durchgang 3 mal drei
     * Stellvertreter); 400 Sekunden sind das Zweieinhalbfache und lassen einem langsameren Rechner Rand. Endet die
     * Test-JVM hart, beendet sich der Lastgenerator ausserdem, sobald seine Standardeingabe schliesst.
     */
    private static final int LAST_SEKUNDEN = 400;
    private static final long ZUSCHLAG_MS = 50;
    /** Der laengste Fall der Grenzlast mit Begriffen (gemessen: Eingabe 7, 1,4 Sekunden ohne Last). */
    private static final int LAENGSTER_BEGRIFFE_FALL = 7;

    private static Process starten(int kerne, int sekunden) throws IOException, URISyntaxException {
        Path klassen = Path.of(Lastgenerator.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        String programm = System.getProperty("java.home") + File.separator + "bin" + File.separator
                + (System.getProperty("os.name", "").startsWith("Windows") ? "java.exe" : "java");
        ProcessBuilder pb = new ProcessBuilder(programm, "-cp", klassen.toString(),
                Lastgenerator.class.getName(), String.valueOf(kerne), String.valueOf(sekunden));
        pb.redirectErrorStream(true);
        return pb.start();
    }

    private static String ersteZeile(Process p) {
        return assertTimeoutPreemptively(Laufzeitvergleich.HAENGEN, () -> {
            BufferedReader leser = new BufferedReader(
                    new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8));
            return leser.readLine();
        });
    }

    private static long kalibrierMs(String text) {
        long[] t = new long[3];
        for (int i = 0; i < t.length; i++) {
            long t0 = System.nanoTime();
            Laufzeitvergleich.kalibrierung(text);
            t[i] = (System.nanoTime() - t0) / 1_000_000;
        }
        Arrays.sort(t);
        return t[1];
    }

    // ------------------------------------------------------------------ die drei Stellvertreter

    private static void stellvertreterPfadDreizehnArten() {
        PathRecognizer erkenner = new PathRecognizer();
        TextScanner scanner = TextScanner.standard();
        String e = Anfuehrungszeichen.einheit();
        String text = Anfuehrungszeichen.gemischt(40_000);
        List<Finding> r = Laufzeitvergleich.gegenKalibrierung("Pfad dreizehn Arten, Erkenner", text,
                erkenner::detect, Laufzeitvergleich.K_PFAD_ERKENNER, ZUSCHLAG_MS);
        List<Finding> s = Laufzeitvergleich.gegenKalibrierung("Pfad dreizehn Arten, Scanner", text,
                scanner::scan, Laufzeitvergleich.K_PFAD_SCANNER, ZUSCHLAG_MS);
        assertEquals(Anfuehrungszeichen.FUNDE_BEI_40_000, r.size(), "Fundzahl Erkenner");
        assertEquals(Anfuehrungszeichen.FUNDE_BEI_40_000, s.size(), "Fundzahl Scanner");
        // 1 Aufwaermlauf und 3 Paare: angenommene Abweichung, architektur.md, Nachtrag der Hauptsitzung zu T-3
        Laufzeitvergleich.linear("Pfad dreizehn Arten, Wachstum", k -> e.repeat(k), 10_000, erkenner::detect, 1, 3);
    }

    private static void stellvertreterBegriffe(TestReporter reporter) {
        BegriffeGrenzlastTest.pruefeEingabe(LAENGSTER_BEGRIFFE_FALL, reporter);
        BegriffeGrenzlastTest.pruefeOhneBegriffe(LAENGSTER_BEGRIFFE_FALL);
    }

    private static void stellvertreterEineMillionZeichen() {
        PathRecognizer erkenner = new PathRecognizer();
        TextScanner scanner = TextScanner.standard();
        String text = "/a/b ".repeat(200_000);
        assertEquals(1_000_000, text.length(), "Eine Million Zeichen");
        List<Finding> r = Laufzeitvergleich.gegenKalibrierung("Pfad eine Million, Erkenner", text, erkenner::detect,
                Laufzeitvergleich.K_PFAD_ERKENNER, ZUSCHLAG_MS);
        List<Finding> s = Laufzeitvergleich.gegenKalibrierung("Pfad eine Million, Scanner", text, scanner::scan,
                Laufzeitvergleich.K_PFAD_SCANNER, ZUSCHLAG_MS);
        assertEquals(200_000, r.size(), "Fundzahl Erkenner");
        assertEquals(200_000, s.size(), "Fundzahl Scanner");
    }

    // ------------------------------------------------------------------ der Nachweis

    @Test
    void stellvertreter_bestehenDreimalHintereinanderBeiVollerLastAllerKerne(TestReporter reporter)
            throws Exception {
        int kerne = Runtime.getRuntime().availableProcessors();
        String probe = "abcdefghij".repeat(100_000);
        kalibrierMs(probe);
        long ohneLast = kalibrierMs(probe);
        Process last = starten(kerne, LAST_SEKUNDEN);
        try {
            assertEquals("bereit " + kerne, ersteZeile(last), "Der Lastgenerator meldet alle Faeden");
            assertTrue(last.isAlive(), "Der Lastgenerator laeuft");
            reporter.publishEntry("kerne", String.valueOf(kerne));
            reporter.publishEntry("kalibrierung_ms_ohne_last_und_mit_last", ohneLast + ", " + kalibrierMs(probe));
            for (int lauf = 1; lauf <= WIEDERHOLUNGEN; lauf++) {
                stellvertreterPfadDreizehnArten();
                stellvertreterBegriffe(reporter);
                stellvertreterEineMillionZeichen();
                assertTrue(last.isAlive(), "Der Lastgenerator lief waehrend des " + lauf + ". Durchgangs weiter");
            }
        } finally {
            last.destroyForcibly();
            assertTrue(last.waitFor(30, TimeUnit.SECONDS), "Der Lastgenerator ist beendet");
        }
    }

    /**
     * Stirbt die Test-JVM hart, schliesst die Leitung zur Standardeingabe des Hilfsprozesses; er darf dann nicht bis
     * zu seiner Zeitgrenze weiterrechnen. Belegt, indem die Leitung hier geschlossen wird, ohne den Prozess zu
     * beenden: er endet in kurzer Frist von selbst (Zeitgrenze 300 Sekunden, Frist 30 Sekunden).
     */
    @Test
    void lastgenerator_endetVonSelbst_sobaldDieStandardeingabeSchliesst() throws Exception {
        Process last = starten(1, 300);
        try {
            assertEquals("bereit 1", ersteZeile(last), "Der Lastgenerator meldet seinen Faden");
            assertTrue(last.isAlive(), "Der Lastgenerator laeuft, solange die Leitung offen ist");
            last.getOutputStream().close();
            assertTrue(last.waitFor(30, TimeUnit.SECONDS), "Der Lastgenerator endet nach dem Schliessen der Leitung");
            assertEquals(0, last.exitValue(), "Ende ohne Fehler");
        } finally {
            last.destroyForcibly();
            last.waitFor(30, TimeUnit.SECONDS);
        }
    }
}
