package de.skillshield.ui.swing;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.ui.swing.Bildschirmfrist.Fristen;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Die Frist fuer Tests mit Fenster (einsatzreife T-2, AK-4): Wird ein Dialog nie sichtbar, scheitert der Test nach
 * der Frist und gilt nie als bestanden; er haengt nicht. Alles ohne Bildschirm und ohne Fenster.
 */
@Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class BildschirmfristTest {

    @Test
    void nieErfuellteBedingung_scheitertNachDerFrist_nichtVorherUndNichtSpaeterAlsDieGrenze() {
        long start = System.nanoTime();
        AssertionError fehler = assertThrows(AssertionError.class,
                () -> Bildschirmfrist.warteBis(() -> false, Duration.ofSeconds(2), "Dialog sichtbar"));
        long dauerMs = (System.nanoTime() - start) / 1_000_000;
        assertTrue(dauerMs >= 2000, "nicht vor der Frist: " + dauerMs);
        assertTrue(dauerMs < 60_000, "weit vor den 60 s der Testklassen: " + dauerMs);
        assertTrue(fehler.getMessage().contains("Dialog sichtbar"), "die Meldung nennt den Schritt");
    }

    @Test
    void erfuellteBedingung_kehrtSofortZurueck() {
        long start = System.nanoTime();
        Bildschirmfrist.warteBis(() -> true, Duration.ofSeconds(2), "sofort");
        assertTrue((System.nanoTime() - start) / 1_000_000 < 1000);
    }

    @Test
    void spaetErfuellteBedingung_besteht() {
        AtomicInteger aufrufe = new AtomicInteger();
        Bildschirmfrist.warteBis(() -> aufrufe.incrementAndGet() > 5, Duration.ofSeconds(5), "spaet");
        assertTrue(aufrufe.get() > 5);
    }

    @Test
    void unterbrochenerFaden_scheitertStattZuHaengen() {
        Thread.currentThread().interrupt();
        try {
            assertThrows(AssertionError.class,
                    () -> Bildschirmfrist.warteBis(() -> false, Duration.ofSeconds(5), "unterbrochen"));
            assertTrue(Thread.interrupted(), "das Unterbrechungszeichen bleibt gesetzt");
        } finally {
            Thread.interrupted();
        }
    }

    /**
     * Die Nachstellung des Sonderfalls aus {@code BegriffDialogTest}: Die Anzeige liefert nie einen sichtbaren
     * Dialog und kehrt nicht zurueck. Der Test scheitert nach der (hier kurzen) Frist mit einem Fehlschlag.
     */
    @Test
    void dialogWirdNieSichtbar_scheitertNachDerFrist_nieBestanden() {
        CountDownLatch halten = new CountDownLatch(1);
        AtomicBoolean beobachtet = new AtomicBoolean();
        Fristen kurz = new Fristen(Duration.ofSeconds(2), Duration.ofMillis(100), Duration.ofSeconds(2));
        long start = System.nanoTime();
        try {
            AssertionError fehler = assertThrows(AssertionError.class, () -> Bildschirmfrist.zeigeUndSchliesse(() -> {
                try {
                    halten.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return "nie";
            }, kurz, dialog -> beobachtet.set(true)));
            assertTrue(fehler.getMessage().contains("Dialog sichtbar"), "scheitert beim Warten auf den Dialog");
        } finally {
            halten.countDown(); // den Ereignis-Thread freigeben
        }
        long dauerMs = (System.nanoTime() - start) / 1_000_000;
        assertTrue(dauerMs >= 2000 && dauerMs < 60_000, "scheitert zwischen 2 und 60 s: " + dauerMs);
        assertFalse(beobachtet.get(), "kein Dialog wurde beobachtet");
    }

    @Test
    void wartetBis_liefertFalseBeiAblaufDerFrist_undWirftNurBeiUnterbrechung() {
        assertFalse(Bildschirmfrist.wartetBis(() -> false, Duration.ofMillis(100)));
        assertTrue(Bildschirmfrist.wartetBis(() -> true, Duration.ofMillis(100)));
        Thread.currentThread().interrupt();
        try {
            assertThrows(AssertionError.class, () -> Bildschirmfrist.wartetBis(() -> false, Duration.ofSeconds(5)));
        } finally {
            Thread.interrupted();
        }
    }

    /**
     * Der Fehlerpfad verwirft sichtbare Dialoge. Ohne Bildschirm gibt es keinen sichtbaren Dialog (ein
     * {@code JDialog} laesst sich dort nicht erzeugen); geprueft wird daher, dass der Fehlerpfad ohne Dialog sauber
     * ablaeuft. Das Verwerfen eines echten Dialogs ist nur im Bildschirmlauf pruefbar (kein Fenster im Build).
     */
    @Test
    void verwerfeSichtbareDialoge_ohneDialog_tutNichtsUndWirftNicht() {
        assertDoesNotThrow(Bildschirmfrist::verwerfeSichtbareDialoge);
    }

    @Test
    void anzeigeEndetMitAusnahme_wirdUnveraendertWeitergegeben() {
        IllegalStateException erwartet = new IllegalStateException("fester Text");
        IllegalStateException erhalten = assertThrows(IllegalStateException.class,
                () -> Bildschirmfrist.zeigeUndSchliesse(() -> {
                    throw erwartet;
                }, Fristen.STANDARD, dialog -> { }));
        assertEquals(erwartet, erhalten);
    }
}
