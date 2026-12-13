package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.io.Ausgabe;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.Dateien;
import de.skillshield.io.Dateiquelle;
import de.skillshield.io.GeladeneDatei;
import de.skillshield.io.Ziel;
import de.skillshield.io.Zufallsdateien.PruefFormat;
import de.skillshield.io.export.Restsuche;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Laufzeit der Dateiverarbeitung (datei-import-stufe1 T-7; AK-81, V-2, R-1): Laden, Pruefen, Scannen, Pseudonymisieren
 * und Schreiben einer Datei mit 1.000.000 Zeichen (Textformat) darf hoechstens das Dreifache, einer Office-Datei mit
 * 50.000 Einheiten hoechstens das Fuenffache des Scans desselben eingefuegten Textes brauchen (Verhaeltnis zu einem
 * Referenzlauf auf demselben Rechner, nicht absolute Sekunden; die Zeiten stehen in {@code target/datei-messung}).
 * Der Messweg ist selbst belegt: ein absichtlich verlangsamter Lauf besteht ihn nicht. Dazu die Laufzeit der
 * woertlichen Restsuche bei grossen Dateien (viele Werte mal Resttexte). Alle Daten sind erfunden.
 */
class DateiLaufzeitTest {

    private static final int MAX_ZEICHEN = Dateien.MAX_ZEICHEN;
    private static final int EINHEITEN = 50_000;
    private static final double FAKTOR_TEXT = 3.0;
    private static final double FAKTOR_OFFICE = 5.0;
    private static final long ZUSCHLAG_MS = 50;
    /** Zahl der abwechselnd gemessenen Paare (Median); fuenf statt drei, damit ein Ausreisser nicht entscheidet. */
    private static final int PAARE = 5;

    @TempDir
    Path wurzel;

    private static volatile long senke;

    private static final List<String> WERTE = List.of("max.beispiel@example.org", "192.0.2.47", "198.51.100.8",
            "srv-app07.kvbsp.local", "\\\\srv-fs02.kvbsp.local\\Freigabe\\Export", "/var/log/arvis/batch.log",
            "https://wiki.kvbsp.local/display/IT", "KVBSP\\tkrueger");

    /** Messergebnis: Zeiten in Millisekunden. */
    private record Messung(long referenzMs, long ketteMs) {
        double verhaeltnis() {
            return (double) ketteMs / Math.max(1, referenzMs);
        }

        boolean innerhalb(double faktor) {
            return ketteMs <= faktor * referenzMs + ZUSCHLAG_MS;
        }
    }

    private static long median(long[] werte) {
        long[] k = werte.clone();
        Arrays.sort(k);
        return k[k.length / 2];
    }

    /** Misst abwechselnd Referenz und Kette; liefert die Mediane. */
    private static Messung messe(Runnable referenz, Runnable kette) {
        long[] r = new long[PAARE];
        long[] k = new long[PAARE];
        for (int i = 0; i < PAARE; i++) {
            long t0 = System.nanoTime();
            referenz.run();
            long t1 = System.nanoTime();
            kette.run();
            long t2 = System.nanoTime();
            r[i] = (t1 - t0) / 1_000_000;
            k[i] = (t2 - t1) / 1_000_000;
        }
        return new Messung(median(r), median(k));
    }

    private static List<String> pool(int min, int max) {
        List<String> p = new ArrayList<>();
        for (String korpus : List.of("profil/negativkorpus.txt", "geheimnis/wortliste.txt",
                "geheimnis/negativkorpus.txt")) {
            for (String s : DateiTestHilfe.saetze(korpus)) {
                if (s.length() >= min && s.length() <= max && s.equals(s.strip()) && s.indexOf('\\') < 0
                        && s.chars().noneMatch(c -> c < ' ')) {
                    p.add(s);
                }
            }
        }
        return p;
    }

    /** Ein Text mit etwa einer Million Zeichen: ein Satz je Zeile, jede fuenfte Zeile mit einem Wert. */
    private static String grosserText() {
        List<String> pool = pool(30, 140);
        Random r = new Random(20261213L);
        StringBuilder b = new StringBuilder();
        int zeile = 0;
        while (true) {
            String satz = pool.get(r.nextInt(pool.size()));
            if (++zeile % 5 == 0) {
                satz = satz + " " + WERTE.get(r.nextInt(WERTE.size()));
            }
            if (b.length() + satz.length() + 1 > MAX_ZEICHEN - 200) {
                break;
            }
            b.append(satz).append('\n');
        }
        return b.toString();
    }

    /** 50.000 kurze Einheiten, jede zehnte mit einem Wert (nicht immer demselben), zusammen unter der Zeichengrenze. */
    private static List<String> einheiten() {
        List<String> pool = pool(3, 24);
        assertTrue(pool.size() > 100, "Pool kurzer Saetze: " + pool.size());
        Random r = new Random(20261214L);
        List<String> liste = new ArrayList<>();
        int zeichen = 0;
        for (int i = 0; i < EINHEITEN; i++) {
            String e = i % 10 == 9 ? "nutzer" + (i % 400) + "@example.org" : pool.get(r.nextInt(pool.size()));
            liste.add(e);
            zeichen += e.length() + 1;
        }
        assertTrue(zeichen < MAX_ZEICHEN, "unter der Zeichengrenze: " + zeichen);
        return liste;
    }

    /** Die Kette einer Datei ueber die Fassade bis zum Schreiben ins Ziel. */
    private void kette(Path datei, Function<String, List<Finding>> scanner, Path ziel) {
        try {
            Dateiquelle q = Dateiquelle.aus(datei.toString());
            GeladeneDatei d = Dateien.laden(q);
            Function<String, List<Finding>> je = d.einheitenweise(scanner);
            List<Finding> funde = je.apply(d.text());
            PseudonymizationResult r = new Pseudonymizer().pseudonymize(d.text(), funde);
            Ausgabe a = Dateien.pseudonymisiert(d, r.text(), funde, r.mapping(), je, Set.of());
            Ziel z = Dateien.zielPruefen(ziel.toString(), q.format(), List.of(q));
            Dateien.schreiben(z, a.bytes(), true);
        } catch (Exception e) {
            throw new IllegalStateException(e.getClass().getName());
        }
    }

    @Test
    void textdateiMitEinerMillionZeichenBrauchtHoechstensDasDreifacheDesScans() throws Exception {
        String text = grosserText();
        assertTrue(text.length() > 900_000 && text.length() <= MAX_ZEICHEN, "Zeichen: " + text.length());
        Path datei = Files.write(wurzel.resolve("gross.txt"), text.getBytes(StandardCharsets.UTF_8));
        Path ziel = wurzel.resolve("gross-aus.txt");
        Function<String, List<Finding>> scanner = DateiTestHilfe.standard();
        scanner.apply(text.substring(0, 50_000));
        kette(datei, scanner, ziel);

        Messung m = messe(() -> scanner.apply(text), () -> kette(datei, scanner, ziel));

        DateiTestHilfe.schreibeMessung("t7-laufzeit-text.txt", List.of("zeichen=" + text.length() + " bytes="
                + text.getBytes(StandardCharsets.UTF_8).length + " scanMs=" + m.referenzMs() + " ketteMs="
                + m.ketteMs() + " verhaeltnis=" + String.format(java.util.Locale.ROOT, "%.2f", m.verhaeltnis())
                + " grenze=" + FAKTOR_TEXT));
        assertTrue(m.innerhalb(FAKTOR_TEXT), "Text: Kette " + m.ketteMs() + " ms, Scan " + m.referenzMs() + " ms");
    }

    @Test
    void officeDateienMit50000EinheitenBrauchenHoechstensDasFuenffacheDesScans() throws Exception {
        List<String> einheiten = einheiten();
        String ganz = String.join("\n", einheiten);
        Function<String, List<Finding>> scanner = DateiTestHilfe.standard();
        List<String> zeilen = new ArrayList<>();
        for (PruefFormat f : List.of(PruefFormat.DOCX, PruefFormat.XLSX)) {
            byte[] bytes = GesamtHilfe.datei(f, ganz);
            Path datei = Files.write(wurzel.resolve("gross." + GesamtHilfe.endung(f)), bytes);
            Path ziel = wurzel.resolve("gross-aus." + GesamtHilfe.endung(f));
            GeladeneDatei probe = Dateien.laden(Dateiquelle.aus(datei.toString()));
            assertEquals(EINHEITEN, probe.einheitenzahl(), f + ": Einheiten");
            kette(datei, scanner, ziel);

            Messung m = messe(() -> scanner.apply(ganz), () -> kette(datei, scanner, ziel));

            zeilen.add(f + " | einheiten=" + EINHEITEN + " zeichen=" + ganz.length() + " dateiBytes=" + bytes.length
                    + " scanMs=" + m.referenzMs() + " ketteMs=" + m.ketteMs() + " verhaeltnis="
                    + String.format(java.util.Locale.ROOT, "%.2f", m.verhaeltnis()) + " grenze=" + FAKTOR_OFFICE);
            assertTrue(m.innerhalb(FAKTOR_OFFICE), f + ": Kette " + m.ketteMs() + " ms, Scan " + m.referenzMs()
                    + " ms");
        }
        DateiTestHilfe.schreibeMessung("t7-laufzeit-office.txt", zeilen);
    }

    @Test
    void einAbsichtlichVerlangsamterLaufBestehtDenMessWegNicht() {
        // Referenz: eine feste Rechenschleife; ihr Ergebnis geht in ein Feld, damit sie nicht wegoptimiert wird
        Runnable referenz = () -> {
            long h = 17;
            for (int i = 0; i < 20_000_000; i++) {
                h = h * 31 + i;
            }
            senke = h;
        };
        Runnable langsam = () -> {
            referenz.run();
            try {
                Thread.sleep(2_000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        };
        Messung gut = messe(referenz, referenz);
        Messung schlecht = messe(referenz, langsam);
        assertTrue(gut.innerhalb(FAKTOR_OFFICE), "gleich schnell besteht: " + gut);
        assertFalse(schlecht.innerhalb(FAKTOR_TEXT), "verlangsamt besteht nicht: " + schlecht);
    }

    // ------------------------------------------------------------------ woertliche Restsuche bei grossen Dateien

    @Test
    void dieWoertlicheRestsucheBleibtBeiGrossenDateienUnkritisch() throws Exception {
        List<String> zeilen = new ArrayList<>();
        List<String> einheiten = einheiten();
        String ganz = String.join("\n", einheiten);
        for (PruefFormat f : List.of(PruefFormat.DOCX, PruefFormat.XLSX)) {
            GeladeneDatei d = GesamtHilfe.laden(wurzel, "rest-" + f, f, GesamtHilfe.datei(f, ganz));
            List<String> rest = d.resttexte();
            long zeichen = rest.stream().mapToLong(String::length).sum();
            for (int werteZahl : new int[] {1_000, 10_000, 50_000}) {
                Set<String> werte = new HashSet<>();
                for (int i = 0; i < werteZahl; i++) {
                    werte.add("Vorname" + i + " Nachname" + i + "@example.org");
                }
                long t0 = System.nanoTime();
                int sperrend = Restsuche.pruefen(rest, Set.of(), text -> List.of(), Set.of(), werte)
                        .sperrend();
                long ms = (System.nanoTime() - t0) / 1_000_000;
                assertEquals(0, sperrend);
                zeilen.add(f + " | resttexte=" + rest.size() + " restZeichen=" + zeichen + " werte=" + werteZahl
                        + " ms=" + ms);
                assertTrue(ms < 20_000, f + " Restsuche " + ms + " ms bei " + werteZahl + " Werten");
            }
        }
        DateiTestHilfe.schreibeMessung("t7-laufzeit-restsuche.txt", zeilen);
    }
}
