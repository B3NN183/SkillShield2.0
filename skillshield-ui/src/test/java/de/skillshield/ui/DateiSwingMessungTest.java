package de.skillshield.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.plaf.basic.BasicFileChooserUI;
import javax.swing.text.BadLocationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Messungen der Oberflaeche zu datei-import-stufe1 T-1, ohne Bildschirm und ohne Fenster (Plan Kap. 11 T-1):
 * V-1 (Swing und Wagenruecklauf): Behaelt ein {@code JTextArea} bei {@code setText}/{@code getText} jedes {@code \r}
 * (CRLF, CR, gemischt) und stimmen Positionen und Auswahl mit denen des gesetzten Textes ueberein? V-4
 * ({@code JFileChooser}): Ist der Dialog ohne Bildschirm baubar, entfernt {@code FileChooser.readOnly} den Knopf
 * "Neuer Ordner", wirkt {@code BasicFileChooserUI.setFileName}, und wie sind die Beschriftungen auf Deutsch? Die
 * Messung laeuft unter der Standard-Optik (ohne FlatLaf); dieselbe Messung unter FlatLaf steht im Modul app
 * ({@code DateiFlatLafMessungTest}). Die Ergebnisse stehen in {@code target/datei-messung}; Meldungen nennen nur
 * Kennungen und Zahlen. Der Dialog wird nie angezeigt; der Ordner des Dialogs ist ein {@code @TempDir}, nie der
 * Benutzerordner. Alle Daten sind erfunden.
 */
class DateiSwingMessungTest {

    private static final Path MESSUNG = Path.of("target", "datei-messung");

    private static void schreibe(String name, List<String> zeilen) {
        try {
            Files.createDirectories(MESSUNG);
            Files.write(MESSUNG.resolve(name), String.join("\n", zeilen).concat("\n")
                    .getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // ------------------------------------------------------------------ V-1

    /** Misst ein Textfeld mit den Zeilenenden der Faelle; Ergebnis je Fall als eine Zeile ohne Text. */
    static List<String> messeV1() throws BadLocationException {
        String[][] faelle = {
            {"LF", "eins\nzwei\ndrei\nvier"},
            {"CRLF", "eins\r\nzwei\r\ndrei\r\nvier"},
            {"CR", "eins\rzwei\rdrei\rvier"},
            {"gemischt", "eins\r\nzwei\ndrei\rvier\r\n"},
            {"CRLF mit letztem Umbruch", "eins\r\nzwei\r\n"},
            {"nur CRLF", "\r\n"},
            {"mit Umlauten", "grün\r\nßt\r\n€"},
        };
        List<String> ausgabe = new ArrayList<>();
        for (String[] f : faelle) {
            String roh = f[1];
            JTextArea feld = new JTextArea();
            feld.setText(roh);
            String zurueck = feld.getText();
            int laengeDokument = feld.getDocument().getLength();
            boolean gleich = roh.equals(zurueck);
            boolean dokumentGleich = roh.equals(feld.getDocument().getText(0, laengeDokument));
            int stelle = roh.indexOf("drei");
            boolean positionGleich = stelle < 0 || zurueck.indexOf("drei") == stelle;
            boolean auswahlGleich = true;
            if (stelle >= 0) {
                feld.select(stelle, stelle + 4);
                auswahlGleich = "drei".equals(feld.getSelectedText());
            }
            // Befund von V-1, auf dem D-18 (T-3) aufbaut: Kippt er, muss dieser Test rot werden.
            assertTrue(gleich && dokumentGleich, "V-1 getText/Dokument gleich Eingabe: " + f[0]);
            assertEquals(roh.length(), laengeDokument, "V-1 Dokumentlaenge: " + f[0]);
            assertTrue(positionGleich && auswahlGleich, "V-1 Position und Auswahl: " + f[0]);
            ausgabe.add("V-1 " + f[0] + ": Zeichen gesetzt " + roh.length() + ", Dokument " + laengeDokument
                    + ", getText gleich " + gleich + ", Dokument gleich " + dokumentGleich + ", Position von 'drei'"
                    + " gleich " + positionGleich + ", Auswahl dort gleich " + auswahlGleich + ", Zeilen laut Feld "
                    + feld.getLineCount());
        }
        return ausgabe;
    }

    @Test
    void v1_textfeldBehaeltWagenruecklauf() throws Exception {
        List<String> ausgabe = messeV1();
        ausgabe.add(0, "V-1 Optik: " + UIManager.getLookAndFeel().getClass().getSimpleName());
        schreibe("v1-swing-standardoptik.txt", ausgabe);
        assertEquals(8, ausgabe.size());
        // die Messung ist nicht leer: LF muss in jedem Fall unveraendert bleiben
        assertTrue(ausgabe.get(1).contains("getText gleich true"), "LF");
    }

    // ------------------------------------------------------------------ V-4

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

    /** Baut den Dialog wie der Plan (D-29) auf dem Ereignis-Thread und misst; {@code readOnly} ist der Schluessel. */
    static List<String> messeV4(Path ordner, boolean readOnly, int[] knoepfeOut, boolean[] nameOut)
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
                        + UIManager.getString("FileChooser.openDialogTitleText", Locale.GERMANY)
                        + ", Dateiname "
                        + UIManager.getString("FileChooser.fileNameLabelText", Locale.GERMANY));
                ausgabe.add("V-4 headless: " + java.awt.GraphicsEnvironment.isHeadless());
            });
        } finally {
            UIManager.put("FileChooser.readOnly", vorher);
        }
        return ausgabe;
    }

    @Test
    void v4_dateiauswahlOhneBildschirm_readOnlyUndDateiname(@TempDir Path ordner) throws Exception {
        int[] nurLesen = new int[1];
        int[] schreibbar = new int[1];
        boolean[] name1 = new boolean[1];
        boolean[] name2 = new boolean[1];
        List<String> alle = new ArrayList<>(messeV4(ordner, true, nurLesen, name1));
        alle.addAll(messeV4(ordner, false, schreibbar, name2));
        schreibe("v4-filechooser-standardoptik.txt", alle);
        assertFalse(alle.isEmpty());
        // Befunde von V-4, auf denen D-29 (T-3) aufbaut: Kippt einer, muss dieser Test rot werden.
        assertTrue(nurLesen[0] > 0 && nurLesen[0] < schreibbar[0],
                "V-4 readOnly=true hat weniger Knoepfe als false: " + nurLesen[0] + " gegen " + schreibbar[0]);
        assertTrue(name1[0] && name2[0], "V-4 getFileName liefert den gesetzten Namen");
    }
}
