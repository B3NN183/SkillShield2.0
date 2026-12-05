package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.profil.EigeneBegriffe;
import de.skillshield.core.profil.EigeneBegriffeTestdaten;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestReporter;

/**
 * Laufzeit des Kerns von eigene-begriffe (Plan T-3; Anforderung AK-51): der Aufbau des Erkenners aus 500 Begriffen
 * dauert weniger als eine Sekunde, und ein Scan der Eingaben mit 1 000 000 Zeichen aus
 * {@code BegriffeGrenzlastEingaben} mit 500 Begriffen und dem Maximalprofil dauert weniger als zwei Sekunden und
 * liefert die erwartete Zahl eigener Funde. Die Messwerte stehen als Eintraege im Testbericht. Den Gesamtnachweis
 * mit Pseudonymisierung und Rueckuebersetzung fuehrt T-6 ({@code BegriffeGrenzlastTest}).
 */
class BegriffeLaufzeitTest {

    private static final long GRENZE_AUFBAU_MS = 1_000;
    private static final long GRENZE_SCAN_MS = 2_000;

    @Test
    void ak51_aufbauAus500Begriffen_dauertWenigerAlsEineSekunde(TestReporter reporter) {
        byte[] inhalt = EigeneBegriffeTestdaten.inhalt500();
        List<Long> zeiten = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            long t0 = System.nanoTime();
            EigeneBegriffe e = EigeneBegriffe.lesen(inhalt).orElseThrow();
            assertTrue(e.erkenner().isPresent(), "Erkenner");
            zeiten.add((System.nanoTime() - t0) / 1_000_000);
        }
        Collections.sort(zeiten);
        reporter.publishEntry("aufbau_500_begriffe_ms_median_aus_5", String.valueOf(zeiten.get(2)));
        assertTrue(zeiten.get(2) < GRENZE_AUFBAU_MS, "Aufbau in ms: " + zeiten);
    }

    @Test
    void ak51_scanMitFuenfhundertBegriffenUndMaximalprofil_jeEineMillionZeichen(TestReporter reporter) {
        Function<String, List<Finding>> scan = BegriffePruefstand.ECHT.bauen(BegriffeGrenzlastEingaben.adminProfil(),
                BegriffeGrenzlastEingaben.begriffe());
        List<String> zeiten = new ArrayList<>();
        for (BegriffeGrenzlastEingaben.Eingabe e : BegriffeGrenzlastEingaben.eingaben()) {
            long t0 = System.nanoTime();
            List<Finding> funde = scan.apply(e.text());
            long ms = (System.nanoTime() - t0) / 1_000_000;
            zeiten.add(e.name() + "=" + ms);
            assertEquals(e.funde(), BegriffePruefstand.eigeneFunde(funde), "Zahl eigener Funde in " + e.name());
            assertTrue(ms < GRENZE_SCAN_MS, "Scan in ms: " + e.name() + "=" + ms);
        }
        reporter.publishEntry("scan_ms_je_eingabe", String.join(", ", zeiten));
    }
}
