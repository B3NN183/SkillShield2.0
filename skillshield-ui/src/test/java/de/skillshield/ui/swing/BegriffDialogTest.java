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
import de.skillshield.ui.swing.Bildschirmfrist.Fristen;
import java.awt.Component;
import java.awt.GraphicsEnvironment;
import java.awt.HeadlessException;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Die modalen Rahmen der Begriffe (eigene-begriffe T-5; AK-13, AK-14, AK-42). Ohne Bildschirm wirft die Anzeige eine
 * {@code HeadlessException} und wird nie als Wahl gedeutet. Die Tests mit echtem Dialog brauchen einen Bildschirm
 * ({@code -Dui.headless=false}); ohne Bildschirm gelten sie als uebersprungen, also "nicht geprueft". Der Dialog wird
 * dann kurz sichtbar und ueber das Schliessen-Ereignis beendet.
 *
 * <p>Umgestellt durch einsatzreife T-2: Timer ohne Frist fuer das erste Sichtbarwerden → {@link Bildschirmfrist}
 * (scheitert nach 30 s, wenn nie ein Dialog sichtbar wird) und {@code @Timeout(60 s, SEPARATE_THREAD)} an den
 * beiden Tests mit Bildschirm.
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
     * Zeigt den Dialog ueber {@link Bildschirmfrist#zeigeUndSchliesse}: Sobald er sichtbar ist, wird er (nach
     * hoechstens {@link #AKTIVIERUNG_MS} fuer die Aktivierung) beobachtet und ueber das Schliessen-Ereignis
     * beendet. Der Fokusbesitzer eines Fensters ist nur bei aktivem Fenster gesetzt; ein Betriebssystem kann die
     * Aktivierung verweigern. Wird nie ein Dialog sichtbar, scheitert der Test nach der Frist (einsatzreife AK-4),
     * er haengt nicht.
     */
    private static <T> T zeigeUndSchliesse(Supplier<T> anzeige, AtomicReference<Component> fokus,
                                           AtomicReference<String> titel, AtomicReference<String> zustand) {
        Fristen fristen = new Fristen(Fristen.STANDARD.sichtbar(), Duration.ofMillis(AKTIVIERUNG_MS),
                Fristen.STANDARD.geschlossen());
        return Bildschirmfrist.zeigeUndSchliesse(anzeige, fristen, dialog -> {
            fokus.set(dialog.getFocusOwner());
            titel.set(dialog.getTitle());
            Component zuletzt = dialog.getMostRecentFocusOwner();
            zustand.set("focused=" + dialog.isFocused() + ", active=" + dialog.isActive()
                    + ", Fokusbesitzer=" + (fokus.get() == null ? null : fokus.get().getName())
                    + ", zuletzt angefordert=" + (zuletzt == null ? null : zuletzt.getName()));
        });
    }

    @Test
    @Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void mitBildschirm_merkenSchliessenIstAbbrechen_derFokusBeginntInDerListe_festerTitel() {
        Assumptions.assumeFalse(GraphicsEnvironment.isHeadless(), "braucht einen Bildschirm (-Dui.headless=false)");
        AtomicReference<Component> fokus = new AtomicReference<>();
        AtomicReference<String> titel = new AtomicReference<>();
        AtomicReference<String> zustand = new AtomicReference<>();
        Optional<Begriffsart> gewaehlt = zeigeUndSchliesse(() -> BegriffDialog.merken(null, "Wort", ARTEN),
                fokus, titel, zustand);
        assertTrue(gewaehlt.isEmpty(), "Schliessen: nichts gewaehlt");
        assertEquals(Texte.TITEL_BEGRIFF_MERKEN, titel.get());
        // Ohne aktives Fenster gibt es keinen Fokusbesitzer: Der Fokus ist dann NICHT GEPRUEFT (uebersprungen).
        Assumptions.assumeTrue(fokus.get() != null, "Fokus nicht geprueft: keine Aktivierung des Dialogs innerhalb von "
                + AKTIVIERUNG_MS + " ms (" + zustand.get() + ")");
        assertEquals("begriffMerkenArten", fokus.get().getName(), "der Fokus beginnt in der Liste");
    }

    @Test
    @Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void mitBildschirm_listeSchliessenSchreibtNichts_festerTitel() {
        Assumptions.assumeFalse(GraphicsEnvironment.isHeadless(), "braucht einen Bildschirm (-Dui.headless=false)");
        Aufbau a = new Aufbau(BegriffeSwingAufbau.entsperrtMitE1());
        Begriffsliste liste = a.liste();
        AtomicReference<Component> fokus = new AtomicReference<>();
        AtomicReference<String> titel = new AtomicReference<>();
        zeigeUndSchliesse(() -> {
            BegriffDialog.verwalten(null, liste);
            return null;
        }, fokus, titel, new AtomicReference<>());
        assertEquals(Texte.TITEL_BEGRIFFE, titel.get());
        assertEquals(2, a.sitzung.begriffsbedienung().anzahl(), "Oeffnen und Schliessen schreiben nichts");
    }
}
