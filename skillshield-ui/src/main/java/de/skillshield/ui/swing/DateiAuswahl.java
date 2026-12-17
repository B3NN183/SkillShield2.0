package de.skillshield.ui.swing;

import de.skillshield.io.Dateiformat;
import de.skillshield.ui.logik.Texte;
import java.awt.Component;
import java.util.Locale;
import java.util.Optional;
import javax.swing.JFileChooser;
import javax.swing.UIManager;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.plaf.basic.BasicFileChooserUI;

/**
 * Die einzige Klasse der Oberfläche mit einem {@code JFileChooser} (datei-import-stufe1 D-29, AK-8, OF-2): Sie gibt
 * nur den absoluten Pfad als Text heraus (nie ein Datei-Objekt), ohne abschließenden Schrägstrich (sonst M-16). Der
 * Dialog ist schreibgeschützt ({@code FileChooser.readOnly}: kein "Neuer Ordner", kein Umbenennen), deutsch und
 * filtert auf die zehn Endungen (seit datei-import-pdf T-6 mit {@code pdf}, seit datei-import-screenshots T-11 mit
 * {@code png}, {@code jpg} und {@code jpeg}) beziehungsweise beim Speichern auf die Endung der Ausgabe ({@code .txt}
 * bei einer PDF- oder Bildquelle, {@link Dateiformat#ausgabe()}). Den Vorschlagsnamen setzt
 * {@code BasicFileChooserUI.setFileName} über einen Text. Der native Dialog des Betriebssystems wird nicht benutzt,
 * weil er Einträge in "Zuletzt verwendet" anlegt (V-5).
 *
 * <p>Der Dialog liest nur Namen von Ordnern, nie Dateiinhalte; Windows kann den gewählten Namen in "Zuletzt
 * verwendet" merken (G-4). Er erscheint nur auf ausdrückliche Handlung ({@link #oeffnen}, {@link #speichern}); der
 * Aufbau ({@link #bauen}) zeigt nichts und ist ohne Bildschirm testbar. Der Startordner ist im Produkt der des
 * Systems, im Test ein Testordner.
 */
final class DateiAuswahl {

    private static final String[] ENDUNGEN = {"txt", "md", "log", "csv", "docx", "xlsx", "pdf", "png", "jpg", "jpeg"};

    private DateiAuswahl() {
    }

    /** Zeigt "Öffnen" und liefert den Pfad der gewählten Datei; leer bei "Abbrechen", Esc und Schließen. */
    static Optional<String> oeffnen(Component eltern) {
        JFileChooser dialog = bauen(null, false, null, null);
        return pfad(dialog, dialog.showOpenDialog(eltern));
    }

    /**
     * Zeigt "Speichern" mit dem Vorschlagsnamen und liefert den Pfad der Zieldatei; leer bei "Abbrechen", Esc und
     * Schließen.
     */
    static Optional<String> speichern(Component eltern, String vorschlag, Dateiformat format) {
        JFileChooser dialog = bauen(null, true, vorschlag, format);
        return pfad(dialog, dialog.showSaveDialog(eltern));
    }

    private static Optional<String> pfad(JFileChooser dialog, int antwort) {
        if (antwort != JFileChooser.APPROVE_OPTION || dialog.getSelectedFile() == null) {
            return Optional.empty();
        }
        return Optional.of(pfadOhneSchraegstrich(dialog.getSelectedFile().getAbsolutePath()));
    }

    /**
     * Baut den Dialog, ohne ihn anzuzeigen.
     *
     * @param startordner der Ordner, in dem der Dialog beginnt; {@code null}: der des Systems
     * @param speichern   {@code true} für "Speichern", sonst "Öffnen"
     * @param vorschlag   der Vorschlagsname beim Speichern; sonst {@code null}
     * @param format      das Format der Ausgabe beim Speichern (Filter auf seine Endung); sonst {@code null}
     */
    static JFileChooser bauen(String startordner, boolean speichern, String vorschlag, Dateiformat format) {
        UIManager.put("FileChooser.readOnly", Boolean.TRUE);
        JFileChooser dialog = new JFileChooser(startordner);
        dialog.setLocale(Locale.GERMANY);
        dialog.setFileSelectionMode(JFileChooser.FILES_ONLY);
        dialog.setMultiSelectionEnabled(false);
        dialog.setAcceptAllFileFilterUsed(false);
        dialog.setDialogTitle(speichern ? Texte.TITEL_DATEI_SPEICHERN : Texte.TITEL_DATEI_OEFFNEN);
        dialog.setApproveButtonText(speichern ? Texte.TITEL_DATEI_SPEICHERN : Texte.TITEL_DATEI_OEFFNEN);
        if (speichern && format != null) {
            dialog.setFileFilter(new FileNameExtensionFilter(Texte.formatName(format) + " (." + format.endung() + ")",
                    format.endung()));
        } else {
            dialog.setFileFilter(new FileNameExtensionFilter(Texte.FILTER_UNTERSTUETZT, ENDUNGEN));
        }
        if (speichern && vorschlag != null && dialog.getUI() instanceof BasicFileChooserUI ui) {
            ui.setFileName(vorschlag);
        }
        return dialog;
    }

    /**
     * Entfernt abschließende Schrägstriche und Rückwärtsschrägstriche eines Pfades (Vorgabe: ein Pfad mit
     * abschließendem Schrägstrich ergäbe M-16); ein Pfad nur aus Trennzeichen bleibt unverändert.
     */
    static String pfadOhneSchraegstrich(String pfad) {
        int ende = pfad.length();
        while (ende > 1 && (pfad.charAt(ende - 1) == '/' || pfad.charAt(ende - 1) == '\\')) {
            ende--;
        }
        return pfad.substring(0, ende);
    }
}
