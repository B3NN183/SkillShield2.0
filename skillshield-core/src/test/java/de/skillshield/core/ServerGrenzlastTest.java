package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.ServerGrenzlastEingaben.Eingabe;
import de.skillshield.core.model.Finding;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.TextScannerStandServer;
import de.skillshield.core.reidentify.ReidentificationResult;
import de.skillshield.core.reidentify.Reidentifier;
import java.time.Duration;
import java.util.BitSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Grenzlast der Server-Erkenner (Plan server-hosts-erkennung, Kapitel 7.3; Anforderung AK-49), Endstand T-7: alle 15
 * Eingaben aus {@link ServerGrenzlastEingaben} (FQDN, IPv6, ODBC, Oracle) mit mindestens einer Million Zeichen, dazu
 * die Schutzgarantie gegen den Scanner vor dem Feature. Scan
 * ({@code standard()}), Pseudonymisierung und Rueckuebersetzung brauchen je weniger als 2 Sekunden (je Schritt
 * einzeln mit {@code assertTimeoutPreemptively}); die Zahl der Funde dieses Features stimmt exakt mit der Formel der
 * Eingabe ueberein, der Roundtrip ist zeichengleich, die Funde sind ueberlappungsfrei, und jede vom Scanner vor dem
 * Feature geschuetzte Position bleibt geschuetzt. Meldungen nennen nur Namen und Zahlen.
 */
class ServerGrenzlastTest {

    private static final Duration GRENZE = Duration.ofSeconds(2);
    private static final Pseudonymizer PSEUDONYMIZER = new Pseudonymizer();
    private static final Reidentifier REIDENTIFIER = new Reidentifier();

    private static <T> T zeitbegrenzt(Supplier<T> schritt) {
        return assertTimeoutPreemptively(GRENZE, schritt::get);
    }

    static Stream<Eingabe> eingaben() {
        return ServerGrenzlastEingaben.alle().stream()
                .filter(e -> ServerPruefstand.AKTIVE_KATEGORIEN.contains(e.kategorie()));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("eingaben")
    void scanPseudonymisierungUndRueckuebersetzung_jeUnterZweiSekunden_exakteFundzahl_roundtrip(Eingabe e) {
        String text = e.text();
        assertTrue(text.length() >= ServerGrenzlastEingaben.MIN_ZEICHEN, e.name() + ": Text zu kurz");
        TextScanner scanner = TextScanner.standard();
        List<Finding> funde = zeitbegrenzt(() -> scanner.scan(text));
        PseudonymizationResult pseudo = zeitbegrenzt(() -> PSEUDONYMIZER.pseudonymize(text, funde));
        ReidentificationResult zurueck = zeitbegrenzt(() -> REIDENTIFIER.restore(pseudo.text(), pseudo.mapping()));
        assertEquals(e.erwartet(), ServerPruefstand.serverFunde(funde).size(), e.name() + ": Zahl der Funde");
        assertTrue(text.equals(zurueck.text()), e.name() + ": Roundtrip nicht zeichengleich");
        assertTrue(zurueck.unresolved().isEmpty(), e.name() + ": unaufgeloeste Platzhalter");
        for (int i = 1; i < funde.size(); i++) {
            assertTrue(funde.get(i - 1).end() <= funde.get(i).start(), e.name() + ": Ueberlappung bei " + i);
        }
        for (Finding f : ServerPruefstand.serverFunde(funde)) {
            assertFalse(Finding.SOURCE_MERGED.equals(f.source()), e.name() + ": zusammengelegter Fund");
        }
        // Schutzgarantie (T-7): jeder Fund des Scanners vor dem Feature steht feldgleich im Ergebnis, und jede
        // Position, die er schuetzte, bleibt geschuetzt.
        List<Finding> alt = TextScannerStandServer.ALT.scan(text);
        BitSet geschuetzt = new BitSet();
        for (Finding f : funde) {
            geschuetzt.set(f.start(), f.end());
        }
        Set<Finding> fundmenge = new HashSet<>(funde);
        for (Finding f : alt) {
            assertTrue(fundmenge.contains(f), e.name() + ": Fund von alt fehlt oder ist veraendert");
            assertTrue(geschuetzt.get(f.start(), f.end()).cardinality() == f.end() - f.start(),
                    e.name() + ": Position von alt nicht mehr geschuetzt");
        }
    }

    @Test
    void eingaben_stand_alleFuenfzehn_fqdnG01BisG05_ipv6G06BisG10_odbcG11G12_oracleG13BisG15() {
        // Umgestellt durch server-hosts-erkennung T-4: alte Erwartung: fuenf Eingaben (IPv6, G06 bis G10); neue
        // Erwartung: zehn Eingaben, davor die fuenf FQDN-Eingaben G01 bis G05 (die Formeln bleiben unveraendert).
        // Umgestellt durch server-hosts-erkennung T-5: alte Erwartung: zehn Eingaben; neue Erwartung: dreizehn,
        // dahinter die drei Oracle-Eingaben G13 bis G15 (die Formeln bleiben unveraendert, G14 = 2n - 1).
        // Umgestellt durch server-hosts-erkennung T-6: alte Erwartung: dreizehn Eingaben (ohne G11 und G12); neue
        // Erwartung: alle fuenfzehn, G11 und G12 (ODBC) stehen vor den Oracle-Eingaben (Formeln unveraendert).
        List<String> namen = eingaben().map(Eingabe::name).toList();
        assertEquals(15, namen.size());
        assertTrue(namen.get(0).startsWith("G01") && namen.get(4).startsWith("G05"));
        assertTrue(namen.get(5).startsWith("G06") && namen.get(9).startsWith("G10"));
        assertTrue(namen.get(10).startsWith("G11") && namen.get(11).startsWith("G12"));
        assertTrue(namen.get(12).startsWith("G13") && namen.get(13).startsWith("G14")
                && namen.get(14).startsWith("G15"));
    }
}
