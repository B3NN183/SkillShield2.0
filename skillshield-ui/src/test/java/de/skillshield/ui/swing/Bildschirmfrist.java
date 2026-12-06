package de.skillshield.ui.swing;

import static de.skillshield.ui.swing.SwingAttrappen.edt;

import java.awt.Window;
import java.awt.event.WindowEvent;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.JDialog;
import javax.swing.SwingUtilities;

/**
 * Fristen fuer Tests, die auf ein Fenster oder einen Dialog warten (einsatzreife T-2, AK-4). Ein Test wartet nie
 * unbegrenzt: Nach Ablauf der Frist scheitert er mit einem {@link AssertionError}, er gilt nie als bestanden. Die
 * Fristen liegen unter den 60 Sekunden, die {@code @Timeout} an den Testklassen als aeusserste Grenze setzt.
 * Keine Fenster, keine Zwischenablage; ohne Bildschirm gibt es nur keine sichtbaren Dialoge.
 */
final class Bildschirmfrist {

    /** Die Fristen der drei Schritte "Dialog sichtbar", "Dialog aktiv" und "Dialog geschlossen". */
    record Fristen(Duration sichtbar, Duration aktivierung, Duration geschlossen) {

        /** 30 s + 3 s + 20 s: zusammen unter der Zeitgrenze von 60 s der Testklassen. */
        static final Fristen STANDARD =
                new Fristen(Duration.ofSeconds(30), Duration.ofSeconds(3), Duration.ofSeconds(20));
    }

    private Bildschirmfrist() {
    }

    /**
     * Wartet, bis die Bedingung gilt.
     *
     * @param schritt fester Name des Schritts fuer die Meldung (nie ein Inhalt)
     * @throws AssertionError wenn die Frist ablaeuft oder der Faden unterbrochen wird
     */
    static void warteBis(BooleanSupplier bedingung, Duration frist, String schritt) {
        if (!wartetBis(bedingung, frist)) {
            throw new AssertionError("Frist abgelaufen: " + schritt + " (" + frist.toMillis() + " ms)");
        }
    }

    /**
     * Wie {@link #warteBis}, liefert aber {@code false} statt eines Fehlers, wenn die Frist ablaeuft.
     *
     * @throws AssertionError wenn der Faden unterbrochen wird
     */
    static boolean wartetBis(BooleanSupplier bedingung, Duration frist) {
        long ende = System.nanoTime() + frist.toNanos();
        while (!bedingung.getAsBoolean()) {
            if (System.nanoTime() - ende >= 0) {
                return false;
            }
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AssertionError("Unterbrochen beim Warten", e);
            }
        }
        return true;
    }

    /** Verwirft jeden sichtbaren Dialog ueber den Ereignis-Thread (auch wenn dieser gerade blockiert ist: spaeter). */
    static void verwerfeSichtbareDialoge() {
        for (Window fenster : Window.getWindows()) {
            if (fenster instanceof JDialog dialog && dialog.isShowing()) {
                SwingUtilities.invokeLater(dialog::dispose);
            }
        }
    }

    private static JDialog sichtbarerDialog() {
        for (Window fenster : Window.getWindows()) {
            if (fenster instanceof JDialog dialog && dialog.isShowing()) {
                return dialog;
            }
        }
        return null;
    }

    /**
     * Zeigt auf dem Ereignis-Thread mit {@code anzeige} einen modalen Dialog und schliesst ihn, sobald er sichtbar ist
     * (nach hoechstens {@code fristen.aktivierung()} fuer die Aktivierung; ein Betriebssystem kann sie verweigern).
     * Zwischen Sichtbarwerden und Schliessen wird {@code beobachter} auf dem Ereignis-Thread mit dem Dialog gerufen.
     * Wird nie ein Dialog sichtbar, scheitert der Aufruf nach {@code fristen.sichtbar()}; schliesst sich der Dialog
     * nicht, nach {@code fristen.geschlossen()}. Endet die Anzeige mit einer Ausnahme (auch ohne Bildschirm), wird sie
     * unveraendert weitergegeben.
     *
     * @return das Ergebnis der Anzeige
     */
    static <T> T zeigeUndSchliesse(Supplier<T> anzeige, Fristen fristen, Consumer<JDialog> beobachter) {
        CompletableFuture<T> ergebnis = new CompletableFuture<>();
        SwingUtilities.invokeLater(() -> {
            try {
                ergebnis.complete(anzeige.get());
            } catch (Throwable t) {
                ergebnis.completeExceptionally(t);
            }
        });
        try {
            warteBis(() -> ergebnis.isDone() || sichtbarerDialog() != null, fristen.sichtbar(), "Dialog sichtbar");
            JDialog dialog = sichtbarerDialog();
            if (dialog != null && !ergebnis.isDone()) {
                // Keine Aktivierung innerhalb der Frist ist kein Fehler: Der Beobachter sieht dann keinen
                // Fokusbesitzer (nicht geprueft). Eine Unterbrechung dagegen scheitert (wartetBis wirft).
                wartetBis(dialog::isFocused, fristen.aktivierung());
                edt(() -> beobachter.accept(dialog));
                SwingUtilities.invokeLater(
                        () -> dialog.dispatchEvent(new WindowEvent(dialog, WindowEvent.WINDOW_CLOSING)));
            }
            warteBis(ergebnis::isDone, fristen.geschlossen(), "Dialog geschlossen");
        } catch (AssertionError | RuntimeException e) {
            verwerfeSichtbareDialoge(); // Frist abgelaufen: kein offener Dialog bleibt fuer spaetere Tests zurueck
            throw e;
        }
        try {
            return ergebnis.join();
        } catch (CompletionException e) {
            if (e.getCause() instanceof RuntimeException r) {
                throw r;
            }
            if (e.getCause() instanceof Error fehler) {
                throw fehler;
            }
            throw new AssertionError("Unerwartet auf dem Ereignis-Thread", e.getCause());
        }
    }
}
