package de.skillshield.ui.swing;

import de.skillshield.ui.logik.Begriffsart;
import de.skillshield.ui.logik.Begriffsliste;
import de.skillshield.ui.logik.Texte;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.Window;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;
import java.util.Optional;
import javax.swing.JDialog;
import javax.swing.SwingUtilities;

/**
 * Die modalen Rahmen der Begriffe (eigene-begriffe T-5, Plan 1.9): "Begriff merken" um das
 * {@link BegriffMerkenFormular} und "Eigene Begriffe" um das {@link BegriffeListePanel}. Beide Dialoge brauchen einen
 * Bildschirm und sind nur dort prüfbar; Aufbau und Bedienung der Inhalte sind ohne Fenster testbar. Die Titel sind
 * immer feste Texte, nie ein Begriff.
 *
 * <p><b>Esc und Schließen</b> sind in beiden Dialogen "Abbrechen" bzw. "Schließen": Beim Merken wird dann nichts
 * gemerkt (leeres Ergebnis, AK-14); die Liste schreibt beim Schließen nichts (AK-42). Beide Dialoge werden nach dem
 * Schließen verworfen und vergessen den Begriff in ihren Komponenten.
 */
final class BegriffDialog {

    private BegriffDialog() {
    }

    private static Window fensterVon(Component eltern) {
        if (eltern instanceof Window w) {
            return w;
        }
        return eltern != null ? SwingUtilities.getWindowAncestor(eltern) : null;
    }

    /**
     * Zeigt "Begriff merken" modal und liefert die gewählte Art; leer bei "Abbrechen", Esc und Schließen. Nur auf dem
     * Ereignis-Thread; braucht einen Bildschirm (sonst {@code HeadlessException}).
     *
     * @param eltern Komponente im Hauptfenster; darf {@code null} sein
     */
    static Optional<Begriffsart> merken(Component eltern, String begriff, List<Begriffsart> arten) {
        Window fenster = fensterVon(eltern);
        JDialog dialog = new JDialog(fenster, Texte.TITEL_BEGRIFF_MERKEN, Dialog.ModalityType.APPLICATION_MODAL);
        Begriffsart[] gewaehlt = new Begriffsart[1];
        BegriffMerkenFormular[] formular = new BegriffMerkenFormular[1];
        formular[0] = new BegriffMerkenFormular(begriff, arten, art -> {
            gewaehlt[0] = art;
            dialog.dispose();
        }, dialog::dispose);
        dialog.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
        dialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                formular[0].abbrechen();
            }

            @Override
            public void windowOpened(WindowEvent e) {
                formular[0].fokusListe();
            }
        });
        dialog.setContentPane(formular[0]);
        dialog.getRootPane().setDefaultButton(formular[0].merkenKnopf());
        dialog.pack();
        dialog.setLocationRelativeTo(fenster);
        dialog.setVisible(true);
        dialog.dispose();
        formular[0].leeren();
        return Optional.ofNullable(gewaehlt[0]);
    }

    /**
     * Zeigt "Eigene Begriffe" modal, bis der Anwender schließt. Nur auf dem Ereignis-Thread; braucht einen Bildschirm
     * (sonst {@code HeadlessException}).
     *
     * @param eltern Komponente im Hauptfenster; darf {@code null} sein
     */
    static void verwalten(Component eltern, Begriffsliste begriffe) {
        Window fenster = fensterVon(eltern);
        JDialog dialog = new JDialog(fenster, Texte.TITEL_BEGRIFFE, Dialog.ModalityType.APPLICATION_MODAL);
        BegriffeListePanel panel = new BegriffeListePanel(BegriffeListePanel.von(begriffe), dialog::dispose);
        dialog.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
        dialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                panel.schliessen();
            }

            @Override
            public void windowOpened(WindowEvent e) {
                panel.fokusAnfang();
            }
        });
        dialog.setContentPane(panel);
        dialog.getRootPane().setDefaultButton(panel.schliessenKnopf());
        dialog.pack();
        dialog.setLocationRelativeTo(fenster);
        dialog.setVisible(true);
        dialog.dispose();
        panel.leeren();
    }
}
