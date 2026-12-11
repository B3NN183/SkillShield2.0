package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.OracleGrenzlastEingaben.Eingabe;
import de.skillshield.core.model.Finding;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.OracleStand;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.reidentify.ReidentificationResult;
import de.skillshield.core.reidentify.Reidentifier;
import java.util.BitSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Grenzlast des Features oracle-passwortluecke (Anforderung AK-25; Plan Kapitel 9, T-1): die sechs Eingaben aus
 * {@link OracleGrenzlastEingaben} mit mindestens einer Million Zeichen. Stand T-1 (nur die Basis, kein neuer
 * Produktcode): {@code TextScanner.standard()} ist gleich {@link OracleStand#ALT}. Je Eingabe gilt:
 * <ul>
 * <li>die Zahl der Funde der Oracle-Regeln ({@link OraclePruefstand#istOracleFund}) ist exakt die Zahl "alt" der
 * Eingabe; der Roundtrip ist zeichengleich, die Funde sind ueberlappungsfrei, keiner ist {@code zusammengelegt}, und
 * jeder Fund von {@code ALT} steht feldgleich und geschuetzt im Ergebnis;</li>
 * <li>Scan, Pseudonymisierung und Rueckuebersetzung wachsen linear ({@link Laufzeitvergleich#linear});</li>
 * <li>der Scan ist nicht langsamer als {@code ALT} ({@link Laufzeitvergleich#nichtLangsamerAls}): {@code t <= FAKTOR *
 * t(ALT) + ZUSCHLAG_MS} mit den Werten des Telefon- und des Namen-Features; gelockert wird nichts.</li>
 * </ul>
 * Seit T-2 gilt die Fundzahl {@link Eingabe#erwartetNeu()} (Formeln: G1 bis G4 null, G5 und G6 je 3n).
 * Jeder Einzellauf ist durch
 * {@link Laufzeitvergleich#HAENGEN} nur gegen Endlosschleifen begrenzt. Meldungen nennen nur Namen und Zahlen.
 */
class OracleGrenzlastTest {

    /** Faktor fuer den Scan gegen {@code ALT} (wie im Telefon- und im Namen-Feature). */
    static final double FAKTOR = 2.0;

    /** Zuschlag in Millisekunden fuer den Scan gegen {@code ALT}. */
    static final long ZUSCHLAG_MS = 50;

    private static final Pseudonymizer PSEUDONYMIZER = new Pseudonymizer();
    private static final Reidentifier REIDENTIFIER = new Reidentifier();
    private static final TextScanner SCANNER = TextScanner.standard();

    static Stream<Eingabe> eingaben() {
        return OracleGrenzlastEingaben.alle().stream();
    }

    private static long oracleFunde(List<Finding> funde) {
        return funde.stream().filter(OraclePruefstand::istOracleFund).count();
    }

    /** Die erwartete Zahl der Funde im aktuellen Stand: T-1 "alt", seit T-2 "neu" (Formeln der Eingaben). */
    private static int erwartet(Eingabe e) {
        return e.erwartetNeu();
    }

    // ------------------------------------------------------------------ Fundzahl, Roundtrip, Schutz

    @ParameterizedTest(name = "{0}")
    @MethodSource("eingaben")
    void fundzahl_roundtrip_ueberlappungsfrei_schutzgarantie(Eingabe e) {
        String text = e.text();
        assertTrue(text.length() >= OracleGrenzlastEingaben.MIN_ZEICHEN, e.name() + ": Text zu kurz");
        List<Finding> funde = assertTimeoutPreemptively(Laufzeitvergleich.HAENGEN, () -> SCANNER.scan(text));
        PseudonymizationResult pseudo = assertTimeoutPreemptively(Laufzeitvergleich.HAENGEN,
                () -> PSEUDONYMIZER.pseudonymize(text, funde));
        ReidentificationResult zurueck = assertTimeoutPreemptively(Laufzeitvergleich.HAENGEN,
                () -> REIDENTIFIER.restore(pseudo.text(), pseudo.mapping()));
        assertEquals(erwartet(e), oracleFunde(funde), e.name() + ": Zahl der Funde");
        assertTrue(text.equals(zurueck.text()), e.name() + ": Roundtrip nicht zeichengleich");
        assertTrue(zurueck.unresolved().isEmpty(), e.name() + ": unaufgeloeste Platzhalter");
        for (int i = 1; i < funde.size(); i++) {
            assertTrue(funde.get(i - 1).end() <= funde.get(i).start(), e.name() + ": Ueberlappung bei " + i);
        }
        for (Finding f : funde) {
            assertFalse(Finding.SOURCE_MERGED.equals(f.source()), e.name() + ": zusammengelegter Fund");
        }
        List<Finding> alt = OracleStand.ALT.scan(text);
        BitSet geschuetzt = new BitSet();
        for (Finding f : funde) {
            geschuetzt.set(f.start(), f.end());
        }
        Set<Finding> fundmenge = new HashSet<>(funde);
        for (Finding f : alt) {
            assertTrue(fundmenge.contains(f), e.name() + ": Fund von alt fehlt oder ist veraendert");
            assertEquals(f.end() - f.start(), geschuetzt.get(f.start(), f.end()).cardinality(),
                    e.name() + ": Position von alt nicht mehr geschuetzt");
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("eingaben")
    void alt_hatDieFormelzahl(Eingabe e) {
        List<Finding> alt = assertTimeoutPreemptively(Laufzeitvergleich.HAENGEN,
                () -> OracleStand.ALT.scan(e.text()));
        assertEquals(e.erwartetAlt(), oracleFunde(alt), e.name() + ": alt");
    }

    // ------------------------------------------------------------------ Wachstum

    /** Das Anfangsstueck der Eingabe in der Groesse {@code k}: gleiche Bauart in beiden Groessen. */
    private static String anfang(Eingabe e, int k) {
        return e.text().substring(0, k);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("eingaben")
    void scan_waechstLinear(Eingabe e) {
        Laufzeitvergleich.linear(e.name() + ", Scan", k -> anfang(e, k), e.text().length(), SCANNER::scan, 1, 3);
    }

    // ------------------------------------------------------------------ Vergleich mit dem Scanner vor dem Feature

    @ParameterizedTest(name = "{0}")
    @MethodSource("eingaben")
    void scan_nichtLangsamerAlsDerScannerVorDemFeature(Eingabe e) {
        Laufzeitvergleich.nichtLangsamerAls(e.name() + ", Scan gegen ALT", e.text(), OracleStand.ALT::scan,
                SCANNER::scan, FAKTOR, ZUSCHLAG_MS, 1, 3);
    }

    // ------------------------------------------------------------------ Aufbau

    @Test
    void eingaben_sechs_jeEineMillionZeichen_formelnPassen() {
        List<Eingabe> alle = OracleGrenzlastEingaben.alle();
        assertEquals(6, alle.size());
        assertEquals(List.of("G1", "G2", "G3", "G4", "G5", "G6"),
                alle.stream().map(e -> e.name().substring(0, 2)).toList());
        for (Eingabe e : alle) {
            assertTrue(e.text().length() >= OracleGrenzlastEingaben.MIN_ZEICHEN, e.name());
            assertTrue(e.text().length() < OracleGrenzlastEingaben.MIN_ZEICHEN + 100, e.name() + ": zu lang");
            assertTrue(e.n() >= 10_000 && e.n() <= 1_000_000, e.name() + ": Zahl der Wiederholungen " + e.n());
            assertEquals(0, e.erwartetAlt(), e.name() + ": alt liest in keiner Eingabe einen Fund");
        }
        assertEquals(0, alle.get(0).erwartetNeu());
        assertEquals(3 * alle.get(4).n(), alle.get(4).erwartetNeu());
        assertEquals(3 * alle.get(5).n(), alle.get(5).erwartetNeu());
    }

    @Test
    void eingaben_beginnenMitDemBaustein() {
        List<Eingabe> alle = OracleGrenzlastEingaben.alle();
        assertTrue(alle.get(0).text().startsWith("sqlplus -S -S -S sqlplus -S -S -S "));
        assertTrue(alle.get(1).text().startsWith("sqlplus \"sqlplus \""));
        assertTrue(alle.get(4).text().startsWith("sqlplus -S -L -M scott/"));
        assertTrue(alle.get(5).text().startsWith("sqlplus \"scott/"));
    }

    @Test
    void faktorUndZuschlag_sindDieWerteDerVorgaenger() {
        assertEquals(2.0, FAKTOR);
        assertEquals(50L, ZUSCHLAG_MS);
        assertEquals(TelefonGrenzlastTest.FAKTOR, FAKTOR);
        assertEquals(TelefonGrenzlastTest.ZUSCHLAG_MS, ZUSCHLAG_MS);
    }
}
