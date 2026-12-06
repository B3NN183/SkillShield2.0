package de.skillshield.ui.swing;

import static de.skillshield.ui.swing.SwingAttrappen.edt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import de.skillshield.ui.TresorTestAufbau;
import de.skillshield.ui.logik.Tresorbedienung;
import de.skillshield.ui.swing.TresorFormular.Art;
import de.skillshield.vault.TresorZustand;
import java.awt.GraphicsEnvironment;
import java.awt.HeadlessException;
import java.awt.Window;
import java.awt.event.WindowEvent;
import javax.swing.JDialog;
import javax.swing.Timer;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Der modale Rahmen des Tresor-Formulars (tresor-grundlage T-6; AK-12, AK-35). Ohne Bildschirm wirft die Anzeige
 * eine {@code HeadlessException}, und der Zustand des Tresors bleibt unveraendert (keine Ausnahme wird als "ohne
 * Tresor fortfahren" gedeutet). Die Tests mit echtem Dialog brauchen einen Bildschirm
 * ({@code -Dui.headless=false}); ohne Bildschirm gelten sie als uebersprungen, also "nicht geprueft" (AK-55).
 * Der Dialog wird dann kurz sichtbar und ueber das Schliessen-Ereignis beendet.
 *
 * <p>Umgestellt durch einsatzreife T-2: keine Zeitgrenze → {@code @Timeout(60 s, SEPARATE_THREAD)} an der Klasse
 * (AK-4); haengt der Dialog, scheitert der Test, statt zu blockieren.
 */
@Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class TresorDialogTest {

    @Test
    void ohneBildschirm_wirftDieAnzeige_undDerZustandBleibt() {
        Assumptions.assumeTrue(GraphicsEnvironment.isHeadless(), "nur ohne Bildschirm");
        for (boolean start : new boolean[] {true, false}) {
            Tresorbedienung bedienung = new Tresorbedienung(TresorTestAufbau.keinTresor());
            assertThrows(HeadlessException.class, () -> edt(() -> TresorDialog.zeige(null, Art.EINRICHTEN,
                    bedienung, start)));
            assertEquals(TresorZustand.KEIN_TRESOR, bedienung.tresor().zustand());
        }
    }

    private static void schliessenNach(int millisekunden) {
        Timer timer = new Timer(millisekunden, e -> {
            for (Window fenster : Window.getWindows()) {
                if (fenster instanceof JDialog dialog && dialog.isShowing()) {
                    dialog.dispatchEvent(new WindowEvent(dialog, WindowEvent.WINDOW_CLOSING));
                }
            }
        });
        timer.setRepeats(false);
        timer.start();
    }

    @Test
    void mitBildschirm_startdialogSchliessenIstOhneTresorFortfahren() {
        Assumptions.assumeFalse(GraphicsEnvironment.isHeadless(), "braucht einen Bildschirm (-Dui.headless=false)");
        Tresorbedienung bedienung = new Tresorbedienung(TresorTestAufbau.keinTresor());
        schliessenNach(300);
        boolean gelungen = edt(() -> TresorDialog.zeige(null, Art.EINRICHTEN, bedienung, true));
        assertFalse(gelungen);
        assertEquals(TresorZustand.OHNE_TRESOR_FORTGEFAHREN, bedienung.tresor().zustand());
    }

    @Test
    void mitBildschirm_statuszeileSchliessenIstAbbrechen_derZustandBleibt() {
        Assumptions.assumeFalse(GraphicsEnvironment.isHeadless(), "braucht einen Bildschirm (-Dui.headless=false)");
        Tresorbedienung bedienung = new Tresorbedienung(TresorTestAufbau.gesperrt());
        schliessenNach(300);
        boolean gelungen = edt(() -> TresorDialog.zeige(null, Art.ENTSPERREN, bedienung, false));
        assertFalse(gelungen);
        assertEquals(TresorZustand.GESPERRT, bedienung.tresor().zustand());
    }
}
