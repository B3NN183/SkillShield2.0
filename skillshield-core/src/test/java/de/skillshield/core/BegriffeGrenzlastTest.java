package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.profil.EigeneBegriffe;
import de.skillshield.core.profil.EigeneBegriffeTestdaten;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.reidentify.ReidentificationResult;
import de.skillshield.core.reidentify.Reidentifier;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestReporter;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Grenzlast des Kerns mit eigenen Begriffen (eigene-begriffe T-6, Plan 7.3 und 1.10; Anforderung AK-51): Alle dreizehn
 * Eingaben mit je einer Million Zeichen aus {@link BegriffeGrenzlastEingaben#eingaben()} laufen mit 500 Begriffen
 * (der 500er-Satz ohne Ticket-Woerter) und dem Maximalprofil als Admin-Profil durch den Scan des Produkts
 * ({@code BegriffePruefstand.ECHT}), die Pseudonymisierung und die Rueckuebersetzung. Jeder der drei Schritte braucht
 * weniger als zwei Sekunden; die Zahl der eigenen Funde ist exakt die erwartete, und die Gesamtzahl ist die des
 * Scans ohne Begriffe plus die eigenen Funde (Obermenge: jeder Fund ohne Begriffe bleibt unveraendert). Der Aufbau des
 * Erkenners aus 500 Begriffen dauert weniger als eine Sekunde.
 *
 * <p>Ohne Begriffe (Inhalt nur mit dem Kopf: dieselbe Scanfunktion wie vor dem Feature) darf der Scan der elf
 * Eingaben des Vorgaengers im Median aus fuenf Laeufen hoechstens {@code 1,25 * V-9 + 50 ms} brauchen; V-9 sind die
 * in T-1 gemessenen Mediane von {@code BegriffeVorabMessungTest}. Die Messung ist lastempfindlich; bei einem Fehlschlag
 * auf einem ausgelasteten Rechner ist der Test allein zu wiederholen. Meldungen nennen nur Namen, Nummern und Zahlen,
 * nie Text oder Begriffe. Die gemessenen Zeiten stehen als Eintraege im Testbericht.
 */
class BegriffeGrenzlastTest {

    private static final Duration GRENZE = Duration.ofSeconds(2);
    private static final Pseudonymizer PSEUDONYMIZER = new Pseudonymizer();
    private static final Reidentifier REIDENTIFIER = new Reidentifier();

    /** Scan der Eingaben 0 bis 10 mit dem Maximalprofil ohne Begriffe, Median in ms (V-9, gemessen in T-1). */
    private static final long[] V9_SCAN_MS = {312, 306, 268, 250, 278, 301, 244, 583, 277, 307, 335};

    private static void melde(TestReporter reporter, String schluessel, String wert) {
        reporter.publishEntry(schluessel, wert);
    }

    static Stream<Integer> nummern() {
        return IntStream.range(0, BegriffeGrenzlastEingaben.eingaben().size()).boxed();
    }

    private static <T> T begrenzt(Supplier<T> schritt) {
        return assertTimeoutPreemptively(GRENZE, schritt::get);
    }

    private static long eigene(List<Finding> funde) {
        return funde.stream().filter(f -> EigeneBegriffe.QUELLE.equals(f.source())).count();
    }

    private static Function<String, List<Finding>> mitBegriffen() {
        return BegriffePruefstand.ECHT.bauen(BegriffeGrenzlastEingaben.adminProfil(),
                BegriffeGrenzlastEingaben.begriffe());
    }

    private static Function<String, List<Finding>> ohneBegriffe() {
        return BegriffePruefstand.ECHT.bauen(BegriffeGrenzlastEingaben.adminProfil(),
                EigeneBegriffeTestdaten.nurKopf());
    }

    @Test
    void eingaben_dreizehnStueckMitEinerMillionZeichen() {
        List<BegriffeGrenzlastEingaben.Eingabe> liste = BegriffeGrenzlastEingaben.eingaben();
        assertEquals(13, liste.size());
        for (BegriffeGrenzlastEingaben.Eingabe e : liste) {
            assertEquals(BegriffeGrenzlastEingaben.LAENGE, e.text().length(), "Laenge: " + e.name());
        }
    }

    @Test
    void ak51_aufbauAusFuenfhundertBegriffen_dauertWenigerAlsEineSekunde(TestReporter reporter) {
        byte[] inhalt = BegriffeGrenzlastEingaben.begriffe();
        long[] zeiten = new long[5];
        for (int i = 0; i < zeiten.length; i++) {
            long t0 = System.nanoTime();
            EigeneBegriffe e = EigeneBegriffe.lesen(inhalt).orElseThrow();
            assertEquals(500, e.anzahl());
            assertTrue(e.erkenner().isPresent(), "Erkenner");
            zeiten[i] = (System.nanoTime() - t0) / 1_000_000;
        }
        Arrays.sort(zeiten);
        melde(reporter, "aufbau_500_ms_median", String.valueOf(zeiten[2]));
        assertTrue(zeiten[2] < 1_000, "Aufbau in ms: " + Arrays.toString(zeiten));
    }

    @ParameterizedTest(name = "Eingabe {0}")
    @MethodSource("nummern")
    void ak51_eingabe_dreiSchritteUnterZweiSekunden_exakteFundzahl_obermenge_roundtrip(int nummer,
                                                                                      TestReporter reporter) {
        BegriffeGrenzlastEingaben.Eingabe e = BegriffeGrenzlastEingaben.eingaben().get(nummer);
        String id = "Eingabe " + nummer + " (" + e.name() + ")";
        String text = e.text();
        Function<String, List<Finding>> scan = mitBegriffen();

        long t0 = System.nanoTime();
        List<Finding> funde = begrenzt(() -> scan.apply(text));
        long t1 = System.nanoTime();
        PseudonymizationResult pseudo = begrenzt(() -> PSEUDONYMIZER.pseudonymize(text, funde));
        long t2 = System.nanoTime();
        ReidentificationResult zurueck = begrenzt(() -> REIDENTIFIER.restore(pseudo.text(), pseudo.mapping()));
        long t3 = System.nanoTime();
        melde(reporter, "eingabe_" + nummer + "_ms_scan_pseudo_zurueck",
                (t1 - t0) / 1_000_000 + ", " + (t2 - t1) / 1_000_000 + ", " + (t3 - t2) / 1_000_000);

        // exakte Fundzahl: erwartete eigene Funde, und alles, was ohne Begriffe gefunden wird, bleibt unveraendert
        List<Finding> alt = ohneBegriffe().apply(text);
        assertEquals((long) e.funde(), eigene(funde), id + ": eigene Funde");
        assertEquals(0L, eigene(alt), id + ": ohne Begriffe kein eigener Fund");
        assertEquals(alt.size() + e.funde(), funde.size(), id + ": Gesamtzahl der Funde");
        assertTrue(new HashSet<>(funde).containsAll(alt), id + ": jeder Fund ohne Begriffe bleibt unveraendert");
        assertTrue(text.equals(zurueck.text()), id + ": Roundtrip nicht zeichengleich");
        assertTrue(zurueck.unresolved().isEmpty(), id + ": unaufgeloeste Platzhalter");
        if (!funde.isEmpty()) {
            assertFalse(pseudo.text().equals(text), id + ": Text mit Funden blieb unveraendert");
        }
    }

    @Test
    void ak51_ohneBegriffe_nichtLangsamerAlsHeute_medianHoechstens125ProzentVonV9Plus50ms(TestReporter reporter) {
        Function<String, List<Finding>> scan = ohneBegriffe();
        List<BegriffeGrenzlastEingaben.Eingabe> eingaben = BegriffeGrenzlastEingaben.eingaben();
        List<String> ist = new ArrayList<>();
        List<String> zu = new ArrayList<>();
        for (int n = 0; n < eingaben.size(); n++) {
            long[] zeiten = new long[5];
            for (int lauf = 0; lauf < zeiten.length; lauf++) {
                long t0 = System.nanoTime();
                scan.apply(eingaben.get(n).text());
                zeiten[lauf] = (System.nanoTime() - t0) / 1_000_000;
            }
            Arrays.sort(zeiten);
            ist.add(n + "=" + zeiten[2]);
            if (n < V9_SCAN_MS.length) {
                long grenze = V9_SCAN_MS[n] * 125 / 100 + 50;
                if (zeiten[2] > grenze) {
                    zu.add("Eingabe " + n + ": " + zeiten[2] + " ms > " + grenze + " ms");
                }
            }
        }
        melde(reporter, "ohne_begriffe_scan_ms_median", String.join(", ", ist));
        assertEquals(List.of(), zu, "Scan ohne Begriffe langsamer als 1,25 * V-9 + 50 ms");
    }
}
