package de.skillshield.ui.swing;

import de.skillshield.ui.logik.Begriffsart;
import de.skillshield.ui.logik.Begriffsliste;
import de.skillshield.ui.logik.Texte;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dialog;
import java.awt.Window;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.event.WindowListener;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import javax.swing.JButton;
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
 * Schließen verworfen und vergessen den Begriff in ihren Komponenten. Das gilt auch, wenn der Anzeigeschritt mit
 * einer Ausnahme endet (einsatzreife AK-2): Verwerfen und Leeren stehen in einem {@code finally}.
 */
final class BegriffDialog {

    /**
     * Der austauschbare Schritt "Dialog erzeugen und modal zeigen" (einsatzreife T-2). Das Produkt zeigt einen
     * {@link JDialog} ({@link #zeigeModal}); ein Test ersetzt ihn, auch ohne Bildschirm.
     */
    @FunctionalInterface
    interface Anzeigeschritt {
        /**
         * Erzeugt den Rahmen, zeigt ihn und kehrt erst zurück, wenn er geschlossen ist.
         *
         * @param eltern           das Elternfenster; darf {@code null} sein
         * @param titel            fester Titel
         * @param inhalt           der Inhalt des Rahmens
         * @param standardKnopf    der Standardknopf des Rahmens
         * @param ereignisse       Fensterereignisse (Schließen, Öffnen)
         * @param schliesserMelden meldet, womit der Rahmen verworfen wird; sofort nach dem Erzeugen zu rufen, damit
         *                         das {@code finally} des Aufrufers auch nach einer Ausnahme verwirft
         */
        void zeige(Window eltern, String titel, Container inhalt, JButton standardKnopf, WindowListener ereignisse,
                   Consumer<Runnable> schliesserMelden);
    }

    private BegriffDialog() {
    }

    private static Window fensterVon(Component eltern) {
        if (eltern instanceof Window w) {
            return w;
        }
        return eltern != null ? SwingUtilities.getWindowAncestor(eltern) : null;
    }

    /** Der Anzeigeschritt des Produkts: ein modaler {@link JDialog}. */
    private static void zeigeModal(Window eltern, String titel, Container inhalt, JButton standardKnopf,
                                   WindowListener ereignisse, Consumer<Runnable> schliesserMelden) {
        JDialog dialog = new JDialog(eltern, titel, Dialog.ModalityType.APPLICATION_MODAL);
        schliesserMelden.accept(dialog::dispose);
        dialog.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
        dialog.addWindowListener(ereignisse);
        dialog.setContentPane(inhalt);
        dialog.getRootPane().setDefaultButton(standardKnopf);
        dialog.pack();
        dialog.setLocationRelativeTo(eltern);
        dialog.setVisible(true);
    }

    /**
     * Zeigt "Begriff merken" modal und liefert die gewählte Art; leer bei "Abbrechen", Esc und Schließen. Nur auf dem
     * Ereignis-Thread; braucht einen Bildschirm (sonst {@code HeadlessException}).
     *
     * @param eltern Komponente im Hauptfenster; darf {@code null} sein
     */
    static Optional<Begriffsart> merken(Component eltern, String begriff, List<Begriffsart> arten) {
        return merken(eltern, begriff, arten, BegriffDialog::zeigeModal);
    }

    /** Wie {@link #merken(Component, String, List)}, mit austauschbarem Anzeigeschritt (Test). */
    static Optional<Begriffsart> merken(Component eltern, String begriff, List<Begriffsart> arten,
                                        Anzeigeschritt schritt) {
        Window fenster = fensterVon(eltern);
        Begriffsart[] gewaehlt = new Begriffsart[1];
        Runnable[] schliesser = {() -> { }};
        BegriffMerkenFormular formular = new BegriffMerkenFormular(begriff, arten, art -> {
            gewaehlt[0] = art;
            schliesser[0].run();
        }, () -> schliesser[0].run());
        WindowListener ereignisse = new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                formular.abbrechen();
            }

            @Override
            public void windowOpened(WindowEvent e) {
                formular.fokusListe();
            }
        };
        try {
            schritt.zeige(fenster, Texte.TITEL_BEGRIFF_MERKEN, formular, formular.merkenKnopf(), ereignisse,
                    z -> schliesser[0] = z);
        } finally {
            // Erst leeren, dann verwerfen; verschachtelt, damit beides auch laeuft, wenn eines von beiden wirft.
            try {
                formular.leeren();
            } finally {
                schliesser[0].run();
            }
        }
        return Optional.ofNullable(gewaehlt[0]);
    }

    /**
     * Zeigt "Eigene Begriffe" modal, bis der Anwender schließt. Nur auf dem Ereignis-Thread; braucht einen Bildschirm
     * (sonst {@code HeadlessException}).
     *
     * @param eltern Komponente im Hauptfenster; darf {@code null} sein
     */
    static void verwalten(Component eltern, Begriffsliste begriffe) {
        verwalten(eltern, BegriffeListePanel.von(begriffe), BegriffDialog::zeigeModal);
    }

    /** Wie {@link #verwalten(Component, Begriffsliste)}, mit austauschbarer Quelle und Anzeigeschritt (Test). */
    static void verwalten(Component eltern, BegriffeListePanel.Quelle quelle, Anzeigeschritt schritt) {
        Window fenster = fensterVon(eltern);
        Runnable[] schliesser = {() -> { }};
        BegriffeListePanel panel = new BegriffeListePanel(quelle, () -> schliesser[0].run());
        WindowListener ereignisse = new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                panel.schliessen();
            }

            @Override
            public void windowOpened(WindowEvent e) {
                panel.fokusAnfang();
            }
        };
        try {
            schritt.zeige(fenster, Texte.TITEL_BEGRIFFE, panel, panel.schliessenKnopf(), ereignisse,
                    z -> schliesser[0] = z);
        } finally {
            // Erst leeren, dann verwerfen; verschachtelt, damit beides auch laeuft, wenn eines von beiden wirft.
            try {
                panel.leeren();
            } finally {
                schliesser[0].run();
            }
        }
    }
}
