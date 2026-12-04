package de.skillshield.ui.swing;

import de.skillshield.ui.logik.Texte;
import de.skillshield.ui.logik.Tresorbedienung;
import de.skillshield.ui.swing.TresorFormular.Art;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.Window;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.JDialog;
import javax.swing.SwingUtilities;

/**
 * Der modale Rahmen um das {@link TresorFormular} (tresor-grundlage T-6, Plan 1.8): ein {@code JDialog} mit festem
 * Titel, der das Formular zeigt, bis es erfolgreich war oder der Anwender die Gegenwahl trifft. Der Dialog braucht
 * einen Bildschirm und ist nur dort pruefbar; die Bauweise der Formulare mit ihren Gegenwahlen (Startdialog: "Ohne
 * Tresor fortfahren", Statuszeile: "Abbrechen") steht in {@link #start} und {@link #statuszeile} und ist ohne
 * Fenster testbar.
 *
 * <p><b>Esc und Schliessen.</b> Im Startdialog gelten Esc, Schliessen und der Gegenknopf als "Ohne Tresor fortfahren"
 * (D-8); aus der Statuszeile geoeffnet als "Abbrechen" (der Zustand bleibt). Waehrend eine Handlung laeuft, sind alle
 * drei gesperrt ({@link TresorFormular#beschaeftigt()}). Der Titel ist immer ein fester Text, nie ein Inhalt.
 */
final class TresorDialog {

    private TresorDialog() {
    }

    /**
     * Das Formular des Startdialogs: Gegenwahl, Esc und Schliessen merken "ohne Tresor fortgefahren" und schliessen.
     *
     * @param erfolg    wird nach einer gelungenen Handlung gerufen (der Rahmen schliesst)
     * @param schliessen schliesst den Rahmen
     */
    static TresorFormular start(Art art, Tresorbedienung bedienung, TresorFormular.Ausfuehrung ausfuehrung,
                                Runnable erfolg, Runnable schliessen) {
        return new TresorFormular(art, bedienung, Texte.OHNE_TRESOR_FORTFAHREN, ausfuehrung, erfolg, () -> {
            bedienung.ohneTresorFortfahren();
            schliessen.run();
        });
    }

    /** Das Formular einer Handlung aus der Statuszeile: Gegenwahl, Esc und Schliessen sind "Abbrechen". */
    static TresorFormular statuszeile(Art art, Tresorbedienung bedienung, TresorFormular.Ausfuehrung ausfuehrung,
                                      Runnable erfolg, Runnable schliessen) {
        return new TresorFormular(art, bedienung, Texte.ABBRECHEN, ausfuehrung, erfolg, schliessen);
    }

    /**
     * Zeigt den modalen Dialog und kehrt zurueck, wenn er geschlossen ist. Nur auf dem Ereignis-Thread; braucht einen
     * Bildschirm (sonst {@code HeadlessException}).
     *
     * @param eltern    Komponente im Hauptfenster; darf {@code null} sein
     * @param startdialog {@code true} fuer den Startdialog (Gegenwahl = "Ohne Tresor fortfahren")
     * @return {@code true}, wenn die Handlung gelungen ist; {@code false} bei der Gegenwahl
     */
    static boolean zeige(Component eltern, Art art, Tresorbedienung bedienung, boolean startdialog) {
        Window fenster = null;
        if (eltern instanceof Window w) {
            fenster = w;
        } else if (eltern != null) {
            fenster = SwingUtilities.getWindowAncestor(eltern);
        }
        JDialog dialog = new JDialog(fenster, TresorFormular.titel(art), Dialog.ModalityType.APPLICATION_MODAL);
        boolean[] gelungen = {false};
        Runnable schliessen = dialog::dispose;
        TresorFormular.Ausfuehrung ausfuehrung = TresorFormular.imHintergrund();
        TresorFormular[] formular = new TresorFormular[1];
        Runnable erfolg = () -> {
            gelungen[0] = true;
            formular[0].leeren();
            schliessen.run();
        };
        Runnable zu = () -> {
            formular[0].leeren();
            schliessen.run();
        };
        formular[0] = startdialog ? start(art, bedienung, ausfuehrung, erfolg, zu)
                : statuszeile(art, bedienung, ausfuehrung, erfolg, zu);
        dialog.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
        dialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                formular[0].gegenwahl();
            }

            @Override
            public void windowOpened(WindowEvent e) {
                formular[0].fokusErstesFeld();
            }
        });
        dialog.setContentPane(formular[0]);
        dialog.getRootPane().setDefaultButton(formular[0].hauptKnopf());
        dialog.pack();
        dialog.setLocationRelativeTo(fenster);
        dialog.setVisible(true);
        dialog.dispose();
        return gelungen[0];
    }
}
