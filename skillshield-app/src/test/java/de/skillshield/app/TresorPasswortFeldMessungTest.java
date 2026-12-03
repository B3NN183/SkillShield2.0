package de.skillshield.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.ui.FlatPasswordFieldUI;
import java.lang.reflect.Field;
import javax.swing.JPasswordField;
import javax.swing.LookAndFeel;
import javax.swing.TransferHandler;
import javax.swing.UIManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Messung V-8 (tresor-grundlage T-1, Plan Kap. 7.1; Anforderung AK-1, AK-30): Verhalten von {@link JPasswordField}
 * unter FlatLaf. Gemessen werden (a) die erlaubten Quellaktionen des {@link TransferHandler} (Kopieren und
 * Ausschneiden, Ziehen) und (b) ob FlatLaf ohne Eigenschaft einen Anzeigeknopf ("Passwort anzeigen") einblendet.
 * FlatLaf gibt es nur im Modul {@code skillshield-app}; deshalb steht diese Messung hier und nicht im Modul der
 * Oberflaeche. Der Test installiert FlatLaf ohne native Bibliothek (wie der Start) und stellt die vorherige
 * Oberflaeche und die Systemeigenschaft danach wieder her; er oeffnet kein Fenster, beruehrt die Zwischenablage
 * nicht und schreibt nichts. Ab Abnahme von T-1 sind die Ist-Werte eingefroren (Plan 6.2).
 *
 * <p>Gemessen am 03.12.2026 (FlatLaf 3.6.1, Temurin 21.0.13, ohne Bildschirm): Die erlaubten Quellaktionen eines
 * Passwortfelds sind {@code NONE}, mit {@code JPasswordField.cutCopyAllowed = TRUE} {@code COPY_OR_MOVE}; das
 * Ziehen ist aus. FlatLaf zeigt ohne Eigenschaft keinen Anzeigeknopf
 * ({@code PasswordField.showRevealButton = false}).
 * <b>Abweichung von der Plan-Annahme (1.5):</b> Die Client-Eigenschaft {@code JPasswordField.showRevealButton}, die
 * der Plan nennt, gibt es in FlatLaf 3.6.1 nicht und sie bewirkt nichts (auch mit {@code TRUE} bleibt der Knopf
 * aus).
 * Schalten laesst sich der Anzeigeknopf in dieser Version nur ueber den Stil ({@code FlatLaf.style =
 * "showRevealButton: ..."}) und die Voreinstellung {@code PasswordField.showRevealButton}; der Stil mit {@code true}
 * schaltet ihn ein, mit {@code false} ausdruecklich aus. Die Anzeige der Feststelltaste ({@code showCapsLock}) ist
 * dagegen standardmaessig an.
 */
class TresorPasswortFeldMessungTest {

    private static final String FLATLAF_EIGENSCHAFT = "flatlaf.useNativeLibrary";
    private static final String CUT_COPY = "JPasswordField.cutCopyAllowed";
    /** Die Client-Eigenschaft, die der Plan (1.5) nennt; FlatLaf 3.6.1 kennt sie nicht. */
    private static final String PLAN_EIGENSCHAFT = "JPasswordField.showRevealButton";

    private LookAndFeel vorherige;
    private String vorherigeEigenschaft;

    @BeforeEach
    void flatLafEinrichten() throws Exception {
        vorherigeEigenschaft = System.getProperty(FLATLAF_EIGENSCHAFT);
        System.setProperty(FLATLAF_EIGENSCHAFT, "false"); // wie im Start, vor dem Laden von FlatLaf
        vorherige = UIManager.getLookAndFeel();
        UIManager.setLookAndFeel(new FlatLightLaf());
    }

    @AfterEach
    void zuruecksetzen() throws Exception {
        UIManager.setLookAndFeel(vorherige);
        if (vorherigeEigenschaft == null) {
            System.clearProperty(FLATLAF_EIGENSCHAFT);
        } else {
            System.setProperty(FLATLAF_EIGENSCHAFT, vorherigeEigenschaft);
        }
    }

    private static boolean zeigtAnzeigeknopf(JPasswordField feld) throws Exception {
        assertTrue(feld.getUI() instanceof FlatPasswordFieldUI, "FlatLaf-Oberflaeche des Passwortfelds");
        Field f = FlatPasswordFieldUI.class.getDeclaredField("showRevealButton");
        f.setAccessible(true);
        return f.getBoolean(feld.getUI());
    }

    // ------------------------------------------------------------------ Kopieren, Ausschneiden, Ziehen

    @Test
    void passwortfeld_ohneEigenschaft_quellaktionenNone_ziehenAus() {
        JPasswordField feld = new JPasswordField(20);

        TransferHandler uebertragung = feld.getTransferHandler();
        assertNotNull(uebertragung, "Standard-TransferHandler vorhanden");
        assertEquals(TransferHandler.NONE, uebertragung.getSourceActions(feld), "weder Kopieren noch Ausschneiden");
        assertFalse(feld.getDragEnabled(), "Ziehen aus");
    }

    @Test
    void passwortfeld_mitCutCopyAllowed_erlaubtKopierenUndAusschneiden_nurDieseEigenschaftSchaltetEsEin() {
        JPasswordField feld = new JPasswordField(20);
        feld.putClientProperty(CUT_COPY, Boolean.TRUE);

        assertEquals(TransferHandler.COPY_OR_MOVE, feld.getTransferHandler().getSourceActions(feld),
                "mit cutCopyAllowed Kopieren und Ausschneiden");

        feld.putClientProperty(CUT_COPY, Boolean.FALSE);

        assertEquals(TransferHandler.NONE, feld.getTransferHandler().getSourceActions(feld), "ausdruecklich aus");
    }

    // ------------------------------------------------------------------ Anzeigeknopf

    @Test
    void flatLaf_ohneEigenschaft_zeigtKeinenAnzeigeknopf() throws Exception {
        assertFalse(UIManager.getBoolean("PasswordField.showRevealButton"), "Vorgabe von FlatLaf");

        assertFalse(zeigtAnzeigeknopf(new JPasswordField(20)), "kein Anzeigeknopf ohne Eigenschaft");
    }

    @Test
    void flatLaf_clientEigenschaftDesPlans_bewirktNichts() throws Exception {
        JPasswordField feld = new JPasswordField(20);
        feld.putClientProperty(PLAN_EIGENSCHAFT, Boolean.TRUE);

        assertFalse(zeigtAnzeigeknopf(feld), "JPasswordField.showRevealButton = TRUE schaltet nichts ein");
    }

    @Test
    void flatLaf_stilTrueSchaltetAnzeigeknopfEin_stilFalseSchaltetIhnAusdruecklichAus() throws Exception {
        JPasswordField feld = new JPasswordField(20);
        feld.putClientProperty(FlatClientProperties.STYLE, "showRevealButton: true");

        assertTrue(zeigtAnzeigeknopf(feld), "der Stil mit true schaltet den Anzeigeknopf ein");

        feld.putClientProperty(FlatClientProperties.STYLE, "showRevealButton: false");

        assertFalse(zeigtAnzeigeknopf(feld), "der Stil mit false schaltet den Anzeigeknopf ausdruecklich aus");
    }

    @Test
    void flatLaf_feststelltastenAnzeige_istStandardmaessigAn() {
        assertTrue(UIManager.getBoolean("PasswordField.showCapsLock"), "Vorgabe von FlatLaf: Feststelltaste");
    }
}
