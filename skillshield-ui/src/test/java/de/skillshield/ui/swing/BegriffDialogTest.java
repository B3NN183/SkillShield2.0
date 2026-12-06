package de.skillshield.ui.swing;

import static de.skillshield.ui.swing.SwingAttrappen.edt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.ui.logik.Begriffsart;
import de.skillshield.ui.logik.Begriffsliste;
import de.skillshield.ui.logik.Texte;
import de.skillshield.ui.swing.BegriffeSwingAufbau.Aufbau;
import java.awt.Component;
import java.awt.GraphicsEnvironment;
import java.awt.HeadlessException;
import java.awt.Window;
import java.awt.event.WindowEvent;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JDialog;
import javax.swing.Timer;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/**
 * Die modalen Rahmen der Begriffe (eigene-begriffe T-5; AK-13, AK-14, AK-42). Ohne Bildschirm wirft die Anzeige eine
 * {@code HeadlessException} und wird nie als Wahl gedeutet. Die Tests mit echtem Dialog brauchen einen Bildschirm
 * ({@code -Dui.headless=false}); ohne Bildschirm gelten sie als uebersprungen, also "nicht geprueft". Der Dialog wird
 * dann kurz sichtbar und ueber das Schliessen-Ereignis beendet.
 */
class BegriffDialogTest {

    private static final List<Begriffsart> ARTEN = Begriffsart.zurWahl(ProfilZustand.keinProfil());

    /** Hoechstzeit fuer die Aktivierung des Dialogs (Vordergrund aus einem Hintergrundprozess). */
    private static final int AKTIVIERUNG_MS = 3000;

    @Test
    void ohneBildschirm_werfenBeideAnzeigenEineHeadlessException() {
        Assumptions.assumeTrue(GraphicsEnvironment.isHeadless(), "nur ohne Bildschirm");
        assertThrows(HeadlessException.class, () -> edt(() -> BegriffDialog.merken(null, "Wort", ARTEN)));
        Begriffsliste liste = new Aufbau(BegriffeSwingAufbau.entsperrtMitE1()).liste();
        assertThrows(HeadlessException.class, () -> edt(() -> BegriffDialog.verwalten(null, liste)));
    }

    /**
     * Wartet, bis der sichtbare Dialog das fokussierte Fenster ist (hoechstens {@link #AKTIVIERUNG_MS}), merkt dann
     * Fokusbesitzer, Titel und Zustand und sendet das Schliessen-Ereignis. Der Fokusbesitzer eines Fensters ist nur
     * bei aktivem Fenster gesetzt; ein Betriebssystem kann die Aktivierung verweigern.
     */
    private static void schliessenNachAktivierung(AtomicReference<Component> fokus, AtomicReference<String> titel,
                                                  AtomicReference<String> zustand) {
        long start = System.currentTimeMillis();
        Timer timer = new Timer(50, null);
        timer.addActionListener(e -> {
            boolean abgelaufen = System.currentTimeMillis() - start >= AKTIVIERUNG_MS;
            if (abgelaufen) {
                timer.stop(); // Gesamtfrist: der Timer endet auch, wenn nie ein Dialog sichtbar wurde
            }
            for (Window fenster : Window.getWindows()) {
                if (fenster instanceof JDialog dialog && dialog.isShowing()) {
                    if (!dialog.isFocused() && !abgelaufen) {
                        return;
                    }
                    timer.stop();
                    fokus.set(dialog.getFocusOwner());
                    titel.set(dialog.getTitle());
                    Component zuletzt = dialog.getMostRecentFocusOwner();
                    zustand.set("focused=" + dialog.isFocused() + ", active=" + dialog.isActive()
                            + ", Fokusbesitzer=" + (fokus.get() == null ? null : fokus.get().getName())
                            + ", zuletzt angefordert=" + (zuletzt == null ? null : zuletzt.getName()));
                    dialog.dispatchEvent(new WindowEvent(dialog, WindowEvent.WINDOW_CLOSING));
                    return;
                }
            }
        });
        timer.start();
    }

    @Test
    void mitBildschirm_merkenSchliessenIstAbbrechen_derFokusBeginntInDerListe_festerTitel() {
        Assumptions.assumeFalse(GraphicsEnvironment.isHeadless(), "braucht einen Bildschirm (-Dui.headless=false)");
        AtomicReference<Component> fokus = new AtomicReference<>();
        AtomicReference<String> titel = new AtomicReference<>();
        AtomicReference<String> zustand = new AtomicReference<>();
        schliessenNachAktivierung(fokus, titel, zustand);
        Optional<Begriffsart> gewaehlt = edt(() -> BegriffDialog.merken(null, "Wort", ARTEN));
        assertTrue(gewaehlt.isEmpty(), "Schliessen: nichts gewaehlt");
        assertEquals(Texte.TITEL_BEGRIFF_MERKEN, titel.get());
        // Ohne aktives Fenster gibt es keinen Fokusbesitzer: Der Fokus ist dann NICHT GEPRUEFT (uebersprungen).
        Assumptions.assumeTrue(fokus.get() != null, "Fokus nicht geprueft: keine Aktivierung des Dialogs innerhalb von "
                + AKTIVIERUNG_MS + " ms (" + zustand.get() + ")");
        assertEquals("begriffMerkenArten", fokus.get().getName(), "der Fokus beginnt in der Liste");
    }

    @Test
    void mitBildschirm_listeSchliessenSchreibtNichts_festerTitel() {
        Assumptions.assumeFalse(GraphicsEnvironment.isHeadless(), "braucht einen Bildschirm (-Dui.headless=false)");
        Aufbau a = new Aufbau(BegriffeSwingAufbau.entsperrtMitE1());
        Begriffsliste liste = a.liste();
        AtomicReference<Component> fokus = new AtomicReference<>();
        AtomicReference<String> titel = new AtomicReference<>();
        schliessenNachAktivierung(fokus, titel, new AtomicReference<>());
        edt(() -> BegriffDialog.verwalten(null, liste));
        assertEquals(Texte.TITEL_BEGRIFFE, titel.get());
        assertEquals(2, a.sitzung.begriffsbedienung().anzahl(), "Oeffnen und Schliessen schreiben nichts");
    }
}
