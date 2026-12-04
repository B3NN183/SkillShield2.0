package de.skillshield.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.vault.TresorTestdaten.SpeicherAblage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestReporter;

/**
 * Ableitungsdauer mit dem Produktstandard (tresor-grundlage T-4; AK-20, Nachtrag zu T-1, Punkt 4 und 10): Das
 * Entsperren mit 1 000 000 Iterationen dauert hoechstens 3,5 Sekunden. Gemessen wird der ganze Aufruf
 * {@code entsperren} auf der In-Speicher-Ablage (Struktur, Ableitung, GCM); die Zeiten stehen im Testbericht
 * (und im Bericht des engineers). Der Test benutzt wie das Produkt {@code Tresor.oeffnen}, nicht den Testeinstieg.
 */
class TresorDauerTest {

    private static final long GRENZE_NANOS = 3500L * 1_000_000L;
    private static final int WIEDERHOLUNGEN = 5;

    @Test
    void entsperrenMitEinerMillionIterationen_dauertHoechstens3Komma5Sekunden(TestReporter bericht) {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor einrichter = Tresor.oeffnen(ablage::lesen, ablage::ersetzen);
        long start = System.nanoTime();
        assertEquals(TresorErgebnis.OK, einrichter.einrichten(TresorTestdaten.passwortA(),
                TresorTestdaten.passwortA()));
        long einrichten = System.nanoTime() - start;
        einrichter.sperren();
        assertEquals(1_000_000, TresorTestAufbau.kopf(ablage).iterationen());

        long kleinste = Long.MAX_VALUE;
        long groesste = 0;
        for (int i = 0; i < WIEDERHOLUNGEN; i++) {
            Tresor tresor = Tresor.oeffnen(ablage::lesen, ablage::ersetzen);
            long t0 = System.nanoTime();
            TresorErgebnis ergebnis = tresor.entsperren(TresorTestdaten.passwortA());
            long dauer = System.nanoTime() - t0;
            assertEquals(TresorErgebnis.OK, ergebnis, "lauf-" + i);
            kleinste = Math.min(kleinste, dauer);
            groesste = Math.max(groesste, dauer);
            assertTrue(dauer <= GRENZE_NANOS, "lauf-" + i + ": Entsperren laenger als 3,5 s");
        }

        bericht.publishEntry("einrichten-1000000-ms", Long.toString(einrichten / 1_000_000L));
        bericht.publishEntry("entsperren-1000000-ms-kleinste-groesste",
                kleinste / 1_000_000L + " bis " + groesste / 1_000_000L);
    }

    @Test
    void falschesPasswort_mitEinerMillionIterationen_dauertEbenfallsHoechstens3Komma5Sekunden() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor einrichter = Tresor.oeffnen(ablage::lesen, ablage::ersetzen);
        assertEquals(TresorErgebnis.OK, einrichter.einrichten(TresorTestdaten.passwortA(),
                TresorTestdaten.passwortA()));
        Tresor tresor = Tresor.oeffnen(ablage::lesen, ablage::ersetzen);

        long start = System.nanoTime();
        TresorErgebnis ergebnis = tresor.entsperren(TresorTestdaten.passwortB());
        long dauer = System.nanoTime() - start;

        assertEquals(TresorErgebnis.PASSWORT_FALSCH_ODER_VERAENDERT, ergebnis);
        assertTrue(dauer <= GRENZE_NANOS, "falsches Passwort: Entsperren laenger als 3,5 s");
    }
}
