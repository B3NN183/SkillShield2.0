package de.skillshield.ui.swing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.ui.logik.Begriffsart;
import de.skillshield.ui.logik.Begriffsliste;
import de.skillshield.ui.logik.Rueckfrage;
import de.skillshield.ui.swing.BegriffeSwingAufbau.Aufbau;
import java.awt.EventQueue;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Die drei Dialog-Methoden der eigenen Begriffe reagieren bei einem Aufruf ausserhalb des Ereignis-Threads wie die
 * vorhandene Rueckfrage {@code bestaetigt} (einsatzreife T-2, AK-3, V-11): Die Anzeige laeuft direkt auf dem
 * aufrufenden Faden, das Ergebnis wird durchgereicht, eine Ausnahme wird unveraendert weitergegeben. Nur
 * {@code fehler} verlagert auf den Ereignis-Thread (zum Vergleich geprueft). Attrappen statt Dialoge, kein Fenster.
 */
@Timeout(60)
class SwingDialogeFadenTest {

    private static final List<Begriffsart> ARTEN = Begriffsart.zurWahl(ProfilZustand.keinProfil());

    private Thread aufrufer;

    @BeforeEach
    void keinEreignisThread() {
        aufrufer = Thread.currentThread();
        assertFalse(EventQueue.isDispatchThread(), "der Test ruft ausserhalb des Ereignis-Threads auf");
    }

    /** Die Anzeige von {@code bestaetigt}, mit Fadenmerker; liefert {@code antwort}. */
    private static SwingDialoge.Anzeige optionsAnzeige(AtomicReference<Thread> faden, int antwort) {
        return (eltern, text, titel, art, optionen, standard) -> {
            faden.set(Thread.currentThread());
            return antwort;
        };
    }

    private static SwingDialoge.Anzeige werfendeOptionsAnzeige(RuntimeException ausnahme) {
        return (eltern, text, titel, art, optionen, standard) -> {
            throw ausnahme;
        };
    }

    private static SwingDialoge dialoge(SwingDialoge.Anzeige anzeige, SwingDialoge.MerkenAnzeige merken,
                                        SwingDialoge.VerwaltenAnzeige verwalten) {
        return new SwingDialoge(() -> null, anzeige, (eltern, art, bedienung, start) -> false, merken, verwalten);
    }

    private static SwingDialoge.MerkenAnzeige keineMerkenAnzeige() {
        return (eltern, begriff, arten) -> Optional.empty();
    }

    private static SwingDialoge.VerwaltenAnzeige keineVerwaltenAnzeige() {
        return (eltern, liste) -> { };
    }

    // ------------------------------------------------------------------ Vergleichsmethode bestaetigt

    @Test
    void bestaetigt_anzeigeAufDemAufrufendenFaden_ergebnisDurchgereicht() {
        AtomicReference<Thread> faden = new AtomicReference<>();
        SwingDialoge d = dialoge(optionsAnzeige(faden, 0), keineMerkenAnzeige(), keineVerwaltenAnzeige());
        assertTrue(d.bestaetigt(Rueckfrage.BEENDEN));
        assertSame(aufrufer, faden.get());
    }

    @Test
    void bestaetigt_ausnahmeWirdUnveraendertWeitergegeben() {
        IllegalStateException ausnahme = new IllegalStateException("fester Text");
        SwingDialoge d = dialoge(werfendeOptionsAnzeige(ausnahme), keineMerkenAnzeige(), keineVerwaltenAnzeige());
        assertSame(ausnahme, assertThrows(IllegalStateException.class, () -> d.bestaetigt(Rueckfrage.BEENDEN)));
    }

    // ------------------------------------------------------------------ begriffMerken

    @Test
    void begriffMerken_anzeigeAufDemAufrufendenFaden_ergebnisDurchgereicht() {
        AtomicReference<Thread> faden = new AtomicReference<>();
        Begriffsart art = ARTEN.get(0);
        SwingDialoge d = dialoge(optionsAnzeige(new AtomicReference<>(), 0), (eltern, begriff, arten) -> {
            faden.set(Thread.currentThread());
            return Optional.of(art);
        }, keineVerwaltenAnzeige());
        assertEquals(Optional.of(art), d.begriffMerken("Beispielwort", ARTEN));
        assertSame(aufrufer, faden.get(), "wie bestaetigt: auf dem aufrufenden Faden");
    }

    @Test
    void begriffMerken_ausnahmeWirdUnveraendertWeitergegeben() {
        IllegalStateException ausnahme = new IllegalStateException("fester Text");
        SwingDialoge d = dialoge(optionsAnzeige(new AtomicReference<>(), 0), (eltern, begriff, arten) -> {
            throw ausnahme;
        }, keineVerwaltenAnzeige());
        assertSame(ausnahme, assertThrows(IllegalStateException.class,
                () -> d.begriffMerken("Beispielwort", ARTEN)));
    }

    // ------------------------------------------------------------------ begriffeVerwalten

    @Test
    void begriffeVerwalten_anzeigeAufDemAufrufendenFaden_listeDurchgereicht() {
        Begriffsliste liste = new Aufbau(BegriffeSwingAufbau.entsperrtMitE1()).liste();
        AtomicReference<Thread> faden = new AtomicReference<>();
        AtomicReference<Begriffsliste> gezeigt = new AtomicReference<>();
        SwingDialoge d = dialoge(optionsAnzeige(new AtomicReference<>(), 0), keineMerkenAnzeige(),
                (eltern, l) -> {
                    faden.set(Thread.currentThread());
                    gezeigt.set(l);
                });
        d.begriffeVerwalten(liste);
        assertSame(aufrufer, faden.get(), "wie bestaetigt: auf dem aufrufenden Faden");
        assertSame(liste, gezeigt.get());
    }

    @Test
    void begriffeVerwalten_ausnahmeWirdUnveraendertWeitergegeben() {
        Begriffsliste liste = new Aufbau(BegriffeSwingAufbau.entsperrtMitE1()).liste();
        IllegalStateException ausnahme = new IllegalStateException("fester Text");
        SwingDialoge d = dialoge(optionsAnzeige(new AtomicReference<>(), 0), keineMerkenAnzeige(), (eltern, l) -> {
            throw ausnahme;
        });
        assertSame(ausnahme, assertThrows(IllegalStateException.class, () -> d.begriffeVerwalten(liste)));
    }

    // ------------------------------------------------------------------ begriffEntfernenBestaetigt

    @Test
    void begriffEntfernenBestaetigt_anzeigeAufDemAufrufendenFaden_ergebnisDurchgereicht() {
        AtomicReference<Thread> faden = new AtomicReference<>();
        SwingDialoge ja = dialoge(optionsAnzeige(faden, 0), keineMerkenAnzeige(), keineVerwaltenAnzeige());
        assertTrue(ja.begriffEntfernenBestaetigt());
        assertSame(aufrufer, faden.get(), "wie bestaetigt: auf dem aufrufenden Faden");
        SwingDialoge abbrechen = dialoge(optionsAnzeige(faden, 1), keineMerkenAnzeige(), keineVerwaltenAnzeige());
        assertFalse(abbrechen.begriffEntfernenBestaetigt());
    }

    @Test
    void begriffEntfernenBestaetigt_ausnahmeWirdUnveraendertWeitergegeben() {
        IllegalStateException ausnahme = new IllegalStateException("fester Text");
        SwingDialoge d = dialoge(werfendeOptionsAnzeige(ausnahme), keineMerkenAnzeige(), keineVerwaltenAnzeige());
        assertSame(ausnahme, assertThrows(IllegalStateException.class, d::begriffEntfernenBestaetigt));
    }

    // ------------------------------------------------------------------ Gegenprobe: nur fehler verlagert

    @Test
    void fehler_verlagertAufDenEreignisThread_nichtAufDenAufrufer() throws InterruptedException {
        AtomicReference<Thread> faden = new AtomicReference<>();
        CountDownLatch angezeigt = new CountDownLatch(1);
        SwingDialoge d = dialoge((eltern, text, titel, art, optionen, standard) -> {
            faden.set(Thread.currentThread());
            angezeigt.countDown();
            return 0;
        }, keineMerkenAnzeige(), keineVerwaltenAnzeige());
        d.fehler("fester Text");
        assertTrue(angezeigt.await(30, TimeUnit.SECONDS), "der Fehlerdialog wird auf dem Ereignis-Thread gezeigt");
        assertFalse(faden.get() == aufrufer, "anders als die drei Begriffs-Methoden verlagert nur fehler");
    }
}
