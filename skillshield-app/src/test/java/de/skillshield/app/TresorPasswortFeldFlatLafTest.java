package de.skillshield.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.ui.FlatPasswordFieldUI;
import de.skillshield.ui.logik.Tresorbedienung;
import de.skillshield.vault.Tresor;
import java.awt.datatransfer.Clipboard;
import java.awt.event.ActionEvent;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.swing.Action;
import javax.swing.JComponent;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.TransferHandler;
import javax.swing.UIManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Messung unter FlatLaf mit den echten Passwortfeldern des Tresor-Formulars (tresor-grundlage T-7; Nachtrag zu T-6,
 * Durchlauf 1, Punkt 5; AK-30, AK-35): (a) Die Tastenbelegungen fuer Kopieren und Ausschneiden (Strg+C, Strg+X, Strg+Einfg,
 * Umschalt+Entf) fuehren bei einem Passwortfeld zu keinem Export; der echte Transfer-Handler von FlatLaf wird dabei mit
 * einer eigenen {@link Clipboard} betrieben, die leer bleibt. Als Gegenprobe exportiert ein gewoehnliches Textfeld
 * mit demselben Aufbau, die Messung ist also nicht leer. (b) {@code showRevealButton: false} schaltet den
 * Anzeigeknopf der Felder aus. Die System-Zwischenablage wird nie benutzt: Der Pruefhandler reicht jeden Export an
 * eine eigene {@code Clipboard} weiter. Das Formular ist im Modul der Oberflaeche paketintern; es wird hier ueber
 * Reflection gebaut, weil FlatLaf nur im Modul {@code app} vorhanden ist. Kein Fenster, keine Datei.
 */
class TresorPasswortFeldFlatLafTest {

    private static final String FLATLAF_EIGENSCHAFT = "flatlaf.useNativeLibrary";
    private static final String FORMULAR = "de.skillshield.ui.swing.TresorFormular";

    private LookAndFeel vorherige;
    private String vorherigeEigenschaft;

    @BeforeEach
    void flatLafEinrichten() throws Exception {
        vorherigeEigenschaft = System.getProperty(FLATLAF_EIGENSCHAFT);
        System.setProperty(FLATLAF_EIGENSCHAFT, "false");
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

    /** Alle Passwortfelder des echten Formulars der gegebenen Art, gebaut auf dem Ereignis-Thread. */
    @SuppressWarnings("unchecked")
    private static List<JPasswordField> felder(String art) throws Exception {
        List<JPasswordField>[] ergebnis = new List[1];
        Throwable[] fehler = new Throwable[1];
        SwingUtilities.invokeAndWait(() -> {
            try {
                Class<?> formular = Class.forName(FORMULAR);
                Class<?> artKlasse = Class.forName(FORMULAR + "$Art");
                Class<?> ausfuehrung = Class.forName(FORMULAR + "$Ausfuehrung");
                Object wert = null;
                for (Object konstante : artKlasse.getEnumConstants()) {
                    if (konstante.toString().equals(art)) {
                        wert = konstante;
                    }
                }
                assertNotNull(wert, art);
                Method hintergrund = formular.getDeclaredMethod("imHintergrund");
                hintergrund.setAccessible(true);
                Constructor<?> bauer = formular.getDeclaredConstructor(artKlasse, Tresorbedienung.class,
                        String.class, ausfuehrung, Runnable.class, Runnable.class);
                bauer.setAccessible(true);
                Object objekt = bauer.newInstance(wert, new Tresorbedienung(Tresor.ohneDatei()), "Abbrechen",
                        hintergrund.invoke(null), (Runnable) () -> { }, (Runnable) () -> { });
                Method liste = formular.getDeclaredMethod("felder");
                liste.setAccessible(true);
                ergebnis[0] = new ArrayList<>((List<JPasswordField>) liste.invoke(objekt));
            } catch (ReflectiveOperationException e) {
                fehler[0] = e;
            }
        });
        assertNull(fehler[0], "Formular ueber Reflection gebaut");
        return ergebnis[0];
    }

    private static final List<String> ARTEN = List.of("EINRICHTEN", "ENTSPERREN", "AENDERN", "ZURUECKSETZEN");

    private static final List<String> KOPIER_TASTEN = List.of("ctrl C", "ctrl INSERT", "ctrl X", "shift DELETE");

    /** Leitet jeden Export an eine eigene Clipboard um (nie die des Systems) und zaehlt ihn. */
    private static final class Pruefhandler extends TransferHandler {
        private final TransferHandler echt;
        final Clipboard eigene = new Clipboard("messung");
        int exporte;

        Pruefhandler(TransferHandler echt) {
            this.echt = echt;
        }

        @Override
        public int getSourceActions(JComponent c) {
            return echt.getSourceActions(c);
        }

        @Override
        public void exportToClipboard(JComponent comp, Clipboard clip, int action) {
            exporte++;
            echt.exportToClipboard(comp, eigene, action);
        }
    }

    /** Fuehrt die Aktion aus, die die Taste im Feld ausloest; {@code false}, wenn die Taste nicht belegt ist. */
    private static boolean tasteDruecken(JComponent feld, String taste) throws Exception {
        boolean[] belegt = {false};
        SwingUtilities.invokeAndWait(() -> {
            Object name = feld.getInputMap(JComponent.WHEN_FOCUSED).get(KeyStroke.getKeyStroke(taste));
            Action aktion = name == null ? null : feld.getActionMap().get(name);
            if (aktion != null) {
                belegt[0] = true;
                aktion.actionPerformed(new ActionEvent(feld, ActionEvent.ACTION_PERFORMED, ""));
            }
        });
        return belegt[0];
    }

    // ------------------------------------------------------------------ Kopiersperre

    @Test
    void unterFlatLaf_fuehrenStrgCUndStrgXBeiEinemPasswortfeldZuKeinemExport_dieEigeneClipboardBleibtLeer()
            throws Exception {
        for (String art : ARTEN) {
            for (JPasswordField feld : felder(art)) {
                String fall = art + "/" + feld.getName();
                assertTrue(feld.getUI() instanceof FlatPasswordFieldUI, "FlatLaf-Oberflaeche: " + fall);
                assertNotEquals(Boolean.TRUE, feld.getClientProperty("JPasswordField.cutCopyAllowed"), fall);
                Pruefhandler handler = new Pruefhandler(feld.getTransferHandler());
                SwingUtilities.invokeAndWait(() -> {
                    feld.setText("Messung-Feldinhalt-1"); // erfundener Inhalt, kein Testpasswort
                    feld.selectAll();
                    feld.setTransferHandler(handler);
                });
                char[] vorher = feld.getPassword();

                int belegt = 0;
                for (String taste : KOPIER_TASTEN) {
                    if (tasteDruecken(feld, taste)) {
                        belegt++;
                    }
                }
                SwingUtilities.invokeAndWait(() -> {
                    feld.copy();
                    feld.cut();
                });

                assertTrue(belegt >= 2, "mindestens Strg+C und Strg+X sind belegt: " + fall);
                assertEquals(0, handler.exporte, "kein Export in eine Zwischenablage: " + fall);
                assertNull(handler.eigene.getContents(null), "die eigene Clipboard blieb leer: " + fall);
                char[] nachher = feld.getPassword();
                assertTrue(Arrays.equals(vorher, nachher), "Ausschneiden hat nichts entfernt: " + fall);
                assertEquals(nachher.length, feld.getSelectionEnd() - feld.getSelectionStart(),
                        "die Auswahl blieb: " + fall);
                assertEquals(TransferHandler.NONE, handler.getSourceActions(feld), "Quellaktionen: " + fall);
                Arrays.fill(vorher, '\0');
                Arrays.fill(nachher, '\0');
            }
        }
    }

    @Test
    void gegenprobe_einTextfeldExportiertMitDemselbenAufbau_dieMessungIstNichtLeer() throws Exception {
        JTextField textfeld = new JTextField("Gegenprobe-Text", 20);
        Pruefhandler handler = new Pruefhandler(textfeld.getTransferHandler());
        SwingUtilities.invokeAndWait(() -> {
            textfeld.selectAll();
            textfeld.setTransferHandler(handler);
        });

        boolean belegt = tasteDruecken(textfeld, "ctrl C");

        assertTrue(belegt, "Strg+C ist im Textfeld belegt");
        assertTrue(handler.exporte >= 1, "der Handler wurde erreicht");
        assertNotNull(handler.eigene.getContents(null), "die eigene Clipboard hat den Text");
    }

    @Test
    void gegenprobe_mitCutCopyAllowedErreichenDieTastenDenHandler_nurDieseEigenschaftSchaltetEsEin()
            throws Exception {
        JPasswordField feld = new JPasswordField("Gegenprobe-Feld", 20);
        feld.putClientProperty("JPasswordField.cutCopyAllowed", Boolean.TRUE);
        Pruefhandler handler = new Pruefhandler(feld.getTransferHandler());
        SwingUtilities.invokeAndWait(() -> {
            feld.selectAll();
            feld.setTransferHandler(handler);
        });

        assertTrue(tasteDruecken(feld, "ctrl C"));

        assertTrue(handler.exporte >= 1, "mit der Eigenschaft erreicht Strg+C den Handler");
        assertNotNull(handler.eigene.getContents(null));
    }

    // ------------------------------------------------------------------ Anzeigeknopf

    private static boolean zeigtAnzeigeknopf(JPasswordField feld) throws Exception {
        assertTrue(feld.getUI() instanceof FlatPasswordFieldUI, "FlatLaf-Oberflaeche des Passwortfelds");
        Field f = FlatPasswordFieldUI.class.getDeclaredField("showRevealButton");
        f.setAccessible(true);
        return f.getBoolean(feld.getUI());
    }

    @Test
    void unterFlatLaf_zeigenDieFelderDesFormularsKeinenAnzeigeknopf_derStilIstGesetzt() throws Exception {
        for (String art : ARTEN) {
            List<JPasswordField> felder = felder(art);
            assertFalse(felder.isEmpty(), art);
            for (JPasswordField feld : felder) {
                String fall = art + "/" + feld.getName();
                assertEquals("showRevealButton: false", feld.getClientProperty("FlatLaf.style"), fall);
                assertFalse(zeigtAnzeigeknopf(feld), "kein Anzeigeknopf: " + fall);
            }
        }
    }

    @Test
    void gegenprobe_ohneDenStilUndMitStilTrueWaereDerKnopfEinstellbar_derStilFalseSchaltetIhnAus() throws Exception {
        JPasswordField feld = new JPasswordField(20);
        feld.putClientProperty("FlatLaf.style", "showRevealButton: true");
        assertTrue(zeigtAnzeigeknopf(feld), "mit Stil true waere der Knopf an: die Messung ist nicht leer");

        feld.putClientProperty("FlatLaf.style", "showRevealButton: false");

        assertFalse(zeigtAnzeigeknopf(feld), "mit Stil false ist er aus");
    }
}
