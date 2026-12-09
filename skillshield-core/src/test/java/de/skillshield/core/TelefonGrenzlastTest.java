package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.TelefonGrenzlastEingaben.Eingabe;
import de.skillshield.core.model.Finding;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.TextScannerStandTelefon;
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
 * Grenzlast des Telefon-Erkenners (Plan telefonnummern-erkennung, Kapitel 7.3, T-3; Anforderung AK-34; Plan P-8): die
 * 15 Eingaben aus {@link TelefonGrenzlastEingaben} mit mindestens einer Million Zeichen. Je Eingabe gilt:
 * <ul>
 * <li>die Zahl der Funde dieses Features ist exakt die Formel der Eingabe, solange die Kategorie der Eingabe in
 * {@link TelefonPruefstand#AKTIVE_KATEGORIEN} steht (Stand T-4: alle drei; in T-3 hatten die Eingaben der damals
 * nicht freigeschalteten Kategorien {@code KONTEXT} und {@code DURCHWAHL} 0 Funde, weil es die Kontextwort-Regeln
 * noch nicht gab); der Roundtrip ist zeichengleich, die Funde sind ueberlappungsfrei, und jeder Fund des Scanners
 * vor dem Feature steht feldgleich und geschuetzt im Ergebnis;</li>
 * <li>Scan, Pseudonymisierung und Rueckuebersetzung wachsen linear
 * ({@link Laufzeitvergleich#linear}: {@code t(n) <= 16 * max(t(n/8), 20 ms)}, Eingabe in der Groesse n und als
 * Anfangsstueck der Groesse n/8; je ein Aufwaermlauf und drei Paare, wie {@code LaufzeitUnterLastTest} und
 * {@code PathRecognizerUnixTest}, Nachtrag der Hauptsitzung zu einsatzreife T-3);</li>
 * <li>der Scan ist nicht langsamer als {@code ALT}, der Scanner vor dem Feature
 * ({@link Laufzeitvergleich#nichtLangsamerAls}): {@code t <= FAKTOR * t(ALT) + ZUSCHLAG_MS}. Messung (T-3, Rechner
 * ohne Last, frische JVM, 15 Eingaben, je Eingabe der Median aus sieben Laeufen nach zwei Aufwaermlaeufen): das
 * Verhaeltnis neu zu alt liegt zwischen 0,88 und 1,14, der Median bei 1,00; der Faktor {@value #FAKTOR} ist das
 * Zweifache des Medians (wie bei den Faktoren in {@link Laufzeitvergleich}), der Zuschlag von {@value #ZUSCHLAG_MS} ms
 * deckt Rauschen. Gelockert wird nichts, um einen Test gruen zu bekommen. Absolute Zeiten dieser Messung: alt 226 bis
 * 288 ms, neu 218 bis 282 ms je Eingabe (Scan); Pseudonymisierung und Rueckuebersetzung je hoechstens 1 ms.</li>
 * </ul>
 * Jeder Einzellauf ist durch {@link Laufzeitvergleich#HAENGEN} nur gegen Endlosschleifen begrenzt; die feste Grenze von
 * zwei Sekunden der Anforderung ist durch Wachstum und Vergleich ersetzt (P-8). Meldungen nennen nur Namen und Zahlen.
 */
class TelefonGrenzlastTest {

    /** Faktor fuer den Scan gegen {@code ALT}: zweimal der gemessene Median 1,00 des Verhaeltnisses. */
    static final double FAKTOR = 2.0;

    /** Zuschlag in Millisekunden fuer den Scan gegen {@code ALT}. */
    static final long ZUSCHLAG_MS = 50;

    private static final Pseudonymizer PSEUDONYMIZER = new Pseudonymizer();
    private static final Reidentifier REIDENTIFIER = new Reidentifier();
    private static final TextScanner SCANNER = TextScanner.standard();

    static Stream<Eingabe> eingaben() {
        return TelefonGrenzlastEingaben.alle().stream();
    }

    /** Die erwartete Zahl der Funde dieses Features: die Formel der Eingabe, solange ihre Kategorie aktiv ist. */
    static int erwartet(Eingabe e) {
        return TelefonPruefstand.AKTIVE_KATEGORIEN.contains(e.kategorie()) ? e.erwartet() : 0;
    }

    // ------------------------------------------------------------------ Fundzahl, Roundtrip, Schutz

    @ParameterizedTest(name = "{0}")
    @MethodSource("eingaben")
    void fundzahl_roundtrip_ueberlappungsfrei_schutzgarantie(Eingabe e) {
        String text = e.text();
        assertTrue(text.length() >= TelefonGrenzlastEingaben.MIN_ZEICHEN, e.name() + ": Text zu kurz");
        List<Finding> funde = assertTimeoutPreemptively(Laufzeitvergleich.HAENGEN, () -> SCANNER.scan(text));
        PseudonymizationResult pseudo = assertTimeoutPreemptively(Laufzeitvergleich.HAENGEN,
                () -> PSEUDONYMIZER.pseudonymize(text, funde));
        ReidentificationResult zurueck = assertTimeoutPreemptively(Laufzeitvergleich.HAENGEN,
                () -> REIDENTIFIER.restore(pseudo.text(), pseudo.mapping()));
        assertEquals(erwartet(e), TelefonPruefstand.telefonFunde(funde).size(), e.name() + ": Zahl der Funde");
        assertTrue(text.equals(zurueck.text()), e.name() + ": Roundtrip nicht zeichengleich");
        assertTrue(zurueck.unresolved().isEmpty(), e.name() + ": unaufgeloeste Platzhalter");
        for (int i = 1; i < funde.size(); i++) {
            assertTrue(funde.get(i - 1).end() <= funde.get(i).start(), e.name() + ": Ueberlappung bei " + i);
        }
        for (Finding f : TelefonPruefstand.telefonFunde(funde)) {
            assertFalse(Finding.SOURCE_MERGED.equals(f.source()), e.name() + ": zusammengelegter Fund");
        }
        List<Finding> alt = TextScannerStandTelefon.ALT.scan(text);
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

    // ------------------------------------------------------------------ Wachstum (P-8)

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
        // Die Funde je Eingabe entstehen im Aufwaermlauf (nicht gemessen) und werden fuer die Messung wiederverwendet.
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
        Laufzeitvergleich.nichtLangsamerAls(e.name() + ", Scan gegen ALT", e.text(), TextScannerStandTelefon.ALT::scan,
                SCANNER::scan, FAKTOR, ZUSCHLAG_MS, 1, 3);
    }

    // ------------------------------------------------------------------ Aufbau

    @Test
    void eingaben_stand_fuenfzehnMitDenKategorienDerFreischaltung() {
        List<String> namen = eingaben().map(Eingabe::name).toList();
        assertEquals(15, namen.size());
        assertTrue(namen.get(0).startsWith("G01") && namen.get(14).startsWith("G15"));
        // Umgestellt durch telefonnummern-erkennung T-4: alte Erwartung (Stand T-3) genau LANDESVORWAHL und 7 Eingaben
        // mit aktiver Formel; neue Erwartung alle drei Kategorien und alle 15 Eingaben
        long aktiv = eingaben().filter(e -> TelefonPruefstand.AKTIVE_KATEGORIEN.contains(e.kategorie())).count();
        assertEquals(15, aktiv, "Eingaben mit aktiver Kategorie (Stand T-4)");
        assertEquals(Set.of("KONTEXT", "DURCHWAHL", "LANDESVORWAHL"), TelefonPruefstand.AKTIVE_KATEGORIEN,
                "Freischaltung (Stand T-4)");
    }

    @Test
    void faktorUndZuschlag_sindDieGemessenenWerte() {
        assertEquals(2.0, FAKTOR);
        assertEquals(50L, ZUSCHLAG_MS);
    }
}
