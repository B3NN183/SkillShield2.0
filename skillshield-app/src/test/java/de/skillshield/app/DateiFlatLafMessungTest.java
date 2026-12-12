package de.skillshield.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.formdev.flatlaf.FlatLightLaf;
import java.awt.Component;
import java.awt.Container;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JTextArea;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.plaf.basic.BasicFileChooserUI;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Messung unter FlatLaf zu datei-import-stufe1 T-1, ohne Bildschirm und ohne Fenster (Plan Kap. 11 T-1, V-4 und V-1):
 * Ist der {@code JFileChooser} unter FlatLaf ohne Bildschirm baubar, entfernt {@code FileChooser.readOnly} den
 * Knopf "Neuer Ordner", wirkt {@code BasicFileChooserUI.setFileName}, welche Beschriftungen hat der Dialog auf
 * Deutsch? Ausserdem V-1 unter FlatLaf (Wagenruecklauf im {@code JTextArea}) und, als Untergrenze fuer V-7, der
 * belegte Heap nach dem Aufbau von FlatLaf und Dialog. Die native Bibliothek von FlatLaf ist abgeschaltet (wie im
 * Programm). Der Dialog wird nie angezeigt; sein Ordner ist ein {@code @TempDir}. Die Ergebnisse stehen in
 * {@code target/datei-messung}; Meldungen nennen nur Kennungen und Zahlen. Alle Daten sind erfunden.
 */
class DateiFlatLafMessungTest {

    private static final String FLATLAF_EIGENSCHAFT = "flatlaf.useNativeLibrary";
    private static final Path MESSUNG = Path.of("target", "datei-messung");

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

    private static void schreibe(String name, List<String> zeilen) {
        try {
            Files.createDirectories(MESSUNG);
            Files.write(MESSUNG.resolve(name), String.join("\n", zeilen).concat("\n")
                    .getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void sammle(Component c, List<JButton> knoepfe) {
        if (c instanceof JButton b) {
            knoepfe.add(b);
        }
        if (c instanceof Container k) {
            for (Component kind : k.getComponents()) {
                sammle(kind, knoepfe);
            }
        }
    }

    private static List<String> messeV4(Path ordner, boolean readOnly, int[] knoepfeOut, boolean[] nameOut)
            throws Exception {
        Object vorher = UIManager.get("FileChooser.readOnly");
        List<String> ausgabe = new ArrayList<>();
        try {
            UIManager.put("FileChooser.readOnly", readOnly ? Boolean.TRUE : Boolean.FALSE);
            SwingUtilities.invokeAndWait(() -> {
                JFileChooser fc = new JFileChooser(ordner.toFile());
                fc.setLocale(Locale.GERMANY);
                fc.setFileSelectionMode(JFileChooser.FILES_ONLY);
                fc.setMultiSelectionEnabled(false);
                fc.setAcceptAllFileFilterUsed(false);
                fc.setFileFilter(new FileNameExtensionFilter("Textdateien", "txt", "md", "log", "csv"));
                assertNotNull(fc.getUI());
                List<JButton> knoepfe = new ArrayList<>();
                sammle(fc, knoepfe);
                List<String> tips = new ArrayList<>();
                for (JButton b : knoepfe) {
                    String t = b.getToolTipText();
                    tips.add(t == null ? "-" : t);
                }
                knoepfeOut[0] = knoepfe.size();
                boolean neuerOrdner = tips.stream().anyMatch(t -> t.toLowerCase(Locale.ROOT).contains("ordner")
                        || t.toLowerCase(Locale.ROOT).contains("folder"));
                ausgabe.add("V-4 FileChooser.readOnly=" + readOnly + ": Optik "
                        + UIManager.getLookAndFeel().getClass().getSimpleName() + ", UI " + fc.getUI().getClass()
                        .getSimpleName() + ", Knoepfe " + knoepfe.size() + ", Knopf 'Neuer Ordner' vorhanden "
                        + neuerOrdner + ", Kurzinfos " + tips);
                if (fc.getUI() instanceof BasicFileChooserUI ui) {
                    ui.setFileName("pseudonymisiert.txt");
                    nameOut[0] = "pseudonymisiert.txt".equals(ui.getFileName());
                    ausgabe.add("V-4 setFileName wirkt: " + "pseudonymisiert.txt".equals(ui.getFileName()));
                } else {
                    ausgabe.add("V-4 setFileName: UI ist kein BasicFileChooserUI");
                }
                ausgabe.add("V-4 Beschriftung (Locale GERMANY): Oeffnen "
                        + UIManager.getString("FileChooser.openButtonText", Locale.GERMANY) + ", Abbrechen "
                        + UIManager.getString("FileChooser.cancelButtonText", Locale.GERMANY) + ", Dialogtitel "
                        + UIManager.getString("FileChooser.openDialogTitleText", Locale.GERMANY) + ", Dateiname "
                        + UIManager.getString("FileChooser.fileNameLabelText", Locale.GERMANY));
                ausgabe.add("V-4 headless: " + java.awt.GraphicsEnvironment.isHeadless());
            });
        } finally {
            UIManager.put("FileChooser.readOnly", vorher);
        }
        return ausgabe;
    }

    @Test
    void v4_dateiauswahlUnterFlatLaf_readOnlyUndDateiname(@TempDir Path ordner) throws Exception {
        int[] nurLesen = new int[1];
        int[] schreibbar = new int[1];
        boolean[] name1 = new boolean[1];
        boolean[] name2 = new boolean[1];
        List<String> alle = new ArrayList<>(messeV4(ordner, true, nurLesen, name1));
        alle.addAll(messeV4(ordner, false, schreibbar, name2));
        schreibe("v4-filechooser-flatlaf.txt", alle);
        assertFalse(alle.isEmpty());
        // Befunde von V-4, auf denen D-29 (T-3) aufbaut: Kippt einer, muss dieser Test rot werden.
        assertTrue(nurLesen[0] > 0 && nurLesen[0] < schreibbar[0],
                "V-4 readOnly=true hat weniger Knoepfe als false: " + nurLesen[0] + " gegen " + schreibbar[0]);
        assertTrue(name1[0] && name2[0], "V-4 getFileName liefert den gesetzten Namen");
        assertTrue(alle.get(0).contains("FlatLightLaf"), "die Messung lief unter FlatLaf");
    }

    @Test
    void v1_textfeldUnterFlatLaf_behaeltWagenruecklauf() throws Exception {
        String[][] faelle = {
            {"LF", "eins\nzwei\ndrei\nvier"},
            {"CRLF", "eins\r\nzwei\r\ndrei\r\nvier"},
            {"CR", "eins\rzwei\rdrei\rvier"},
            {"gemischt", "eins\r\nzwei\ndrei\rvier\r\n"},
        };
        List<String> ausgabe = new ArrayList<>();
        ausgabe.add("V-1 Optik: " + UIManager.getLookAndFeel().getClass().getSimpleName());
        SwingUtilities.invokeAndWait(() -> {
            for (String[] f : faelle) {
                JTextArea feld = new JTextArea();
                feld.setText(f[1]);
                int stelle = f[1].indexOf("drei");
                feld.select(stelle, stelle + 4);
                // Befund von V-1, auf dem D-18 (T-3) aufbaut: Kippt er, muss dieser Test rot werden.
                assertTrue(f[1].equals(feld.getText()), "V-1 getText gleich Eingabe unter FlatLaf: " + f[0]);
                assertEquals(f[1].length(), feld.getDocument().getLength(), "V-1 Dokumentlaenge: " + f[0]);
                assertTrue("drei".equals(feld.getSelectedText()), "V-1 Auswahl unter FlatLaf: " + f[0]);
                ausgabe.add("V-1 " + f[0] + " unter FlatLaf: getText gleich " + f[1].equals(feld.getText())
                        + ", Dokumentlaenge " + feld.getDocument().getLength() + " von " + f[1].length()
                        + ", Auswahl gleich " + "drei".equals(feld.getSelectedText()));
            }
        });
        schreibe("v1-swing-flatlaf.txt", ausgabe);
        assertEquals(5, ausgabe.size());
    }

    @Test
    void v7_heapMitGeladenemFlatLafUndDateidialog_grundbedarfDerOberflaeche(@TempDir Path ordner) throws Exception {
        for (int i = 0; i < 3; i++) {
            System.gc();
        }
        long mitFlatLaf = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed();
        JFileChooser[] halter = new JFileChooser[1];
        SwingUtilities.invokeAndWait(() -> {
            halter[0] = new JFileChooser(ordner.toFile());
            halter[0].setLocale(Locale.GERMANY);
        });
        for (int i = 0; i < 3; i++) {
            System.gc();
        }
        long mitDialog = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed();
        assertNotNull(halter[0].getUI());
        List<String> ausgabe = List.of("V-7 Grundbedarf der Oberflaeche (Untergrenze, das Programm selbst ist nicht"
                + " gestartet): belegter Heap mit geladenem FlatLaf " + mitFlatLaf / 1048576 + " MiB, mit"
                + " gehaltenem Dateidialog " + mitDialog / 1048576 + " MiB (Test-JVM mit JUnit)");
        schreibe("v7-flatlaf-heap.txt", ausgabe);
        assertEquals(1, ausgabe.size());
    }
}
