package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.NameGrenzlastEingaben.Eingabe;
import de.skillshield.core.NamePruefstand.Status;
import de.skillshield.core.model.Finding;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.TextScannerStandName;
import de.skillshield.core.reidentify.ReidentificationResult;
import de.skillshield.core.reidentify.Reidentifier;
import java.util.BitSet;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Grenzlast des Namen-Erkenners (Plan personennamen-erkennung, Kapitel 7.4, T-3; Anforderung AK-30; Plan P-10): die
 * Eingaben aus {@link NameGrenzlastEingaben} mit mindestens einer Million Zeichen, soweit ihre Quelle in
 * {@link NamePruefstand#QUELLEN_STATUS} den Status {@code AKTIV} hat (Stand T-5: alle fuenf Quellen, also alle
 * vierzehn Eingaben G01 bis G14; Stand T-4: {@code name-anrede} und {@code name-rolle}, also G01 bis G04 und G10 bis
 * G14). Je Eingabe gilt:
 * <ul>
 * <li>die Zahl der Funde dieses Features ist exakt die Formel der Eingabe; der Roundtrip ist zeichengleich, die Funde
 * sind ueberlappungsfrei, kein Fund ist {@code zusammengelegt}, und jeder Fund des Scanners vor dem Feature steht
 * feldgleich und geschuetzt im Ergebnis;</li>
 * <li>Scan, Pseudonymisierung und Rueckuebersetzung wachsen linear ({@link Laufzeitvergleich#linear}, wie
 * {@code TelefonGrenzlastTest});</li>
 * <li>der Scan ist nicht langsamer als {@code ALT}, der Scanner vor dem Feature
 * ({@link Laufzeitvergleich#nichtLangsamerAls}): {@code t <= FAKTOR * t(ALT) + ZUSCHLAG_MS}. Der Faktor und der
 * Zuschlag sind die des Telefon-Features (Median des Verhaeltnisses rund 1,00, Faktor das Zweifache, Zuschlag fuer das
 * Rauschen); gelockert wird nichts. Die absolute Zeit je Eingabe steht im Surefire-Bericht.</li>
 * </ul>
 * Jeder Einzellauf ist durch {@link Laufzeitvergleich#HAENGEN} nur gegen Endlosschleifen begrenzt. Meldungen nennen
 * nur Namen und Zahlen.
 */
class NameGrenzlastTest {

    /** Faktor fuer den Scan gegen {@code ALT} (wie im Telefon-Feature). */
    static final double FAKTOR = 2.0;

    /** Zuschlag in Millisekunden fuer den Scan gegen {@code ALT}. */
    static final long ZUSCHLAG_MS = 50;

    private static final Pseudonymizer PSEUDONYMIZER = new Pseudonymizer();
    private static final Reidentifier REIDENTIFIER = new Reidentifier();
    private static final TextScanner SCANNER = TextScanner.standard();

    static Stream<Eingabe> eingaben() {
        return NameGrenzlastEingaben.alle().stream()
                .filter(e -> NamePruefstand.QUELLEN_STATUS.get(e.quelle()) == Status.AKTIV);
    }

    // ------------------------------------------------------------------ Fundzahl, Roundtrip, Schutz

    @ParameterizedTest(name = "{0}")
    @MethodSource("eingaben")
    void fundzahl_roundtrip_ueberlappungsfrei_schutzgarantie(Eingabe e) {
        String text = e.text();
        assertTrue(text.length() >= NameGrenzlastEingaben.MIN_ZEICHEN, e.name() + ": Text zu kurz");
        List<Finding> funde = assertTimeoutPreemptively(Laufzeitvergleich.HAENGEN, () -> SCANNER.scan(text));
        PseudonymizationResult pseudo = assertTimeoutPreemptively(Laufzeitvergleich.HAENGEN,
                () -> PSEUDONYMIZER.pseudonymize(text, funde));
        ReidentificationResult zurueck = assertTimeoutPreemptively(Laufzeitvergleich.HAENGEN,
                () -> REIDENTIFIER.restore(pseudo.text(), pseudo.mapping()));
        assertEquals(e.erwartet(), NamePruefstand.nameFunde(funde).size(), e.name() + ": Zahl der Funde");
        assertTrue(text.equals(zurueck.text()), e.name() + ": Roundtrip nicht zeichengleich");
        assertTrue(zurueck.unresolved().isEmpty(), e.name() + ": unaufgeloeste Platzhalter");
        for (int i = 1; i < funde.size(); i++) {
            assertTrue(funde.get(i - 1).end() <= funde.get(i).start(), e.name() + ": Ueberlappung bei " + i);
        }
        for (Finding f : NamePruefstand.nameFunde(funde)) {
            assertFalse(Finding.SOURCE_MERGED.equals(f.source()), e.name() + ": zusammengelegter Fund");
        }
        List<Finding> alt = TextScannerStandName.ALT.scan(text);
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

    @ParameterizedTest(name = "{0}")
    @MethodSource("eingaben")
    void pseudonymisierung_waechstLinear(Eingabe e) {
        Map<String, List<Finding>> funde = new IdentityHashMap<>();
        Function<String, Object> schritt = text -> PSEUDONYMIZER.pseudonymize(text,
                funde.computeIfAbsent(text, SCANNER::scan));
        Laufzeitvergleich.linear(e.name() + ", Pseudonymisierung", k -> anfang(e, k), e.text().length(), schritt, 1,
                3);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("eingaben")
    void rueckuebersetzung_waechstLinear(Eingabe e) {
        Map<String, PseudonymizationResult> ergebnisse = new IdentityHashMap<>();
        Function<String, Object> schritt = text -> {
            PseudonymizationResult p = ergebnisse.computeIfAbsent(text,
                    t -> PSEUDONYMIZER.pseudonymize(t, SCANNER.scan(t)));
            return REIDENTIFIER.restore(p.text(), p.mapping());
        };
        Laufzeitvergleich.linear(e.name() + ", Rueckuebersetzung", k -> anfang(e, k), e.text().length(), schritt, 1,
                3);
    }

    // ------------------------------------------------------------------ Vergleich mit dem Scanner vor dem Feature

    @ParameterizedTest(name = "{0}")
    @MethodSource("eingaben")
    void scan_nichtLangsamerAlsDerScannerVorDemFeature(Eingabe e) {
        Laufzeitvergleich.nichtLangsamerAls(e.name() + ", Scan gegen ALT", e.text(), TextScannerStandName.ALT::scan,
                SCANNER::scan, FAKTOR, ZUSCHLAG_MS, 1, 3);
    }

    // ------------------------------------------------------------------ Aufbau

    @Test
    void eingaben_stand_alleVierzehnEingabenSindAktiv() {
        // Umgestellt durch personennamen-erkennung T-5 (Stand folgt dem Status der Quellen): alt neun Eingaben
        // (T-4: name-anrede und name-rolle); neu alle vierzehn, dazu die fuenf mit von-, Signatur- und Gruss-Formel.
        List<String> namen = eingaben().map(Eingabe::name).toList();
        assertEquals(14, namen.size(), "Stand T-5: alle fuenf Quellen sind aktiv");
        List<String> nummern = namen.stream().map(n -> n.substring(0, 3)).toList();
        assertEquals(List.of("G01", "G02", "G03", "G04", "G05", "G06", "G07", "G08", "G09", "G10", "G11", "G12",
                "G13", "G14"), nummern);
        assertEquals(14, NameGrenzlastEingaben.alle().size());
    }

    @Test
    void faktorUndZuschlag_sindDieWerteDesTelefonFeatures() {
        assertEquals(2.0, FAKTOR);
        assertEquals(50L, ZUSCHLAG_MS);
        assertEquals(TelefonGrenzlastTest.FAKTOR, FAKTOR);
        assertEquals(TelefonGrenzlastTest.ZUSCHLAG_MS, ZUSCHLAG_MS);
    }
}
