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
 * ({@code BegriffePruefstand.ECHT}), die Pseudonymisierung und die Rueckuebersetzung. Die drei Schritte bestehen die
 * Zeitpruefung im Verhaeltnis (siehe unten), nicht mehr mit einer festen Grenze von zwei Sekunden; die Zahl der
 * eigenen Funde ist exakt die erwartete, und die Gesamtzahl ist die des
 * Scans ohne Begriffe plus die eigenen Funde (Obermenge: jeder Fund ohne Begriffe bleibt unveraendert). Der Aufbau des
 * Erkenners aus 500 Begriffen dauert weniger als eine Sekunde.
 *
 * <p>Ohne Begriffe (Inhalt nur mit dem Kopf: dieselbe Scanfunktion wie vor dem Feature) darf der Scan jeder der
 * dreizehn Eingaben im Median aus fuenf abwechselnden Paaren hoechstens {@code 1,25 * Referenzlauf + 50 ms} brauchen;
 * der Referenzlauf ist der Weg ohne Begriffsstufe ({@code BegriffePruefstand.REFERENZ}: Bestandsscanner mit dem
 * Admin-Profil), im selben Test auf demselben Rechner gemessen.
 *
 * <p>Umgestellt durch einsatzreife T-3: Die festen Grenzen (2 Sekunden je Schritt, {@code 1,25 * V-9 + 50 ms} mit den
 * in T-1 gemessenen Millisekunden) scheiterten auf einem ausgelasteten Rechner aus dem falschen Grund. Jetzt gilt:
 * der Scan mit 500 Begriffen braucht hoechstens {@link Laufzeitvergleich#K_MIT_BEGRIFFEN} mal so lange wie der Scan
 * ohne Begriffe (abwechselnd gemessen), Pseudonymisierung und Rueckuebersetzung hoechstens {@link
 * Laufzeitvergleich#K_PSEUDO} bzw. {@link Laufzeitvergleich#K_RESTORE} mal die Kalibrierung plus 50 ms (Faktoren mit
 * Messung im Javadoc von {@code Laufzeitvergleich}); jeder Einzellauf ist nur gegen Endlosschleifen auf 60 Sekunden
 * begrenzt. Die Fundzahlen, die Obermengen-Pruefung und der Roundtrip sind unveraendert. Meldungen nennen nur Namen,
 * Nummern und Zahlen, nie Text oder Begriffe. Die gemessenen Zeiten eines Laufs stehen als Eintraege im Testbericht.
 */
class BegriffeGrenzlastTest {

    private static final long ZUSCHLAG_MS = 50;
    private static final Pseudonymizer PSEUDONYMIZER = new Pseudonymizer();
    private static final Reidentifier REIDENTIFIER = new Reidentifier();

    private static void melde(TestReporter reporter, String schluessel, String wert) {
        reporter.publishEntry(schluessel, wert);
    }

    static Stream<Integer> nummern() {
        return IntStream.range(0, BegriffeGrenzlastEingaben.eingaben().size()).boxed();
    }

    /** Nur gegen Endlosschleifen: {@link Laufzeitvergleich#HAENGEN} (60 Sekunden), keine Aussage ueber Tempo. */
    private static <T> T begrenzt(Supplier<T> schritt) {
        return assertTimeoutPreemptively(Laufzeitvergleich.HAENGEN, schritt::get);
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
    void ak51_eingabe_dreiSchritteImVerhaeltnis_exakteFundzahl_obermenge_roundtrip(int nummer,
                                                                                  TestReporter reporter) {
        pruefeEingabe(nummer, reporter);
    }

    /**
     * Die Pruefung einer Eingabe (auch fuer {@code LaufzeitUnterLastTest}): drei Schritte im Zeitverhaeltnis, exakte
     * Fundzahl, Obermenge, Roundtrip.
     */
    static void pruefeEingabe(int nummer, TestReporter reporter) {
        BegriffeGrenzlastEingaben.Eingabe e = BegriffeGrenzlastEingaben.eingaben().get(nummer);
        String id = "Eingabe " + nummer + " (" + e.name() + ")";
        String text = e.text();
        Function<String, List<Finding>> scan = mitBegriffen();
        Function<String, List<Finding>> ohne = ohneBegriffe();

        long t0 = System.nanoTime();
        List<Finding> funde = begrenzt(() -> scan.apply(text));
        long t1 = System.nanoTime();
        PseudonymizationResult pseudo = begrenzt(() -> PSEUDONYMIZER.pseudonymize(text, funde));
        long t2 = System.nanoTime();
        ReidentificationResult zurueck = begrenzt(() -> REIDENTIFIER.restore(pseudo.text(), pseudo.mapping()));
        long t3 = System.nanoTime();
        melde(reporter, "eingabe_" + nummer + "_ms_scan_pseudo_zurueck",
                (t1 - t0) / 1_000_000 + ", " + (t2 - t1) / 1_000_000 + ", " + (t3 - t2) / 1_000_000);

        // 1 Aufwaermlauf und 3 Paare statt 2 und 5: angenommene Abweichung, architektur.md, Nachtrag zu T-3
        Laufzeitvergleich.nichtLangsamerAls(id + ", Scan mit Begriffen gegen Scan ohne", text, ohne, scan,
                Laufzeitvergleich.K_MIT_BEGRIFFEN, ZUSCHLAG_MS, 1, 3);
        Laufzeitvergleich.gegenKalibrierung(id + ", Pseudonymisierung", text,
                t -> PSEUDONYMIZER.pseudonymize(t, funde), Laufzeitvergleich.K_PSEUDO, ZUSCHLAG_MS);
        // Die Kalibrierung laeuft ueber den Originaltext, damit alle Schritte an derselben Referenzgroesse haengen,
        // obwohl die Rueckuebersetzung auf pseudo.text() arbeitet (der Faktor K_RESTORE ist so gemessen).
        Laufzeitvergleich.gegenKalibrierung(id + ", Rueckuebersetzung", text,
                t -> REIDENTIFIER.restore(pseudo.text(), pseudo.mapping()), Laufzeitvergleich.K_RESTORE,
                ZUSCHLAG_MS);

        // exakte Fundzahl: erwartete eigene Funde, und alles, was ohne Begriffe gefunden wird, bleibt unveraendert
        List<Finding> alt = ohne.apply(text);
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
    void ak51_ohneBegriffe_nichtLangsamerAlsDerReferenzlauf_medianHoechstens125ProzentPlus50ms() {
        for (int n = 0; n < BegriffeGrenzlastEingaben.eingaben().size(); n++) {
            pruefeOhneBegriffe(n);
        }
    }

    /** Der Scan ohne Begriffe einer Eingabe gegen den Referenzlauf (auch fuer {@code LaufzeitUnterLastTest}). */
    static void pruefeOhneBegriffe(int nummer) {
        BegriffeGrenzlastEingaben.Eingabe e = BegriffeGrenzlastEingaben.eingaben().get(nummer);
        Function<String, List<Finding>> referenz = BegriffePruefstand.REFERENZ.bauen(
                BegriffeGrenzlastEingaben.adminProfil(), EigeneBegriffeTestdaten.nurKopf());
        String fall = "Eingabe " + nummer + " (" + e.name() + "), Scan ohne Begriffe";
        Laufzeitvergleich.nichtLangsamerAls(fall, e.text(), referenz, ohneBegriffe(), 1.25, ZUSCHLAG_MS);
    }
}
