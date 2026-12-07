package de.skillshield.app.paket;

import java.awt.AWTException;
import java.awt.Component;
import java.awt.Container;
import java.awt.EventQueue;
import java.awt.Insets;
import java.awt.MouseInfo;
import java.awt.Point;
import java.awt.PointerInfo;
import java.awt.Robot;
import java.awt.Window;
import java.awt.datatransfer.Clipboard;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import javax.swing.AbstractButton;
import javax.swing.Action;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.text.JTextComponent;

/**
 * Bedient die Oberflaeche des Programms von aussen (einsatzreife T-5, Plan 1.3; nur Testcode, steht in der
 * {@code agent.jar}): Komponenten ueber ihre festen Namen ({@code setName}) und die Fenster des Prozesses finden,
 * Knoepfe mit {@code doClick} bedienen, Tasten als {@link KeyEvent} an eine Komponente senden, Text ueber die
 * Zwischenablage und ein Strg+V-Ereignis einfuegen, Dialoge ueber ihren Titel finden und ihre Knoepfe ueber die
 * Beschriftung bedienen. <b>Kein {@code Robot}</b>: Tasten gehen als Ereignis direkt an die Komponente des eigenen
 * Programms, nie an ein fremdes Fenster.
 *
 * <p>Alles, was Swing-Zustand liest oder aendert, laeuft auf dem Ereignis-Thread ({@link #edt}); Klicks und Tasten
 * werden mit {@code invokeLater} eingereiht und warten nie auf einen Dialog, den sie selbst oeffnen (ein modaler
 * Dialog haelt den Ereignis-Thread in einer eigenen Schleife). Jedes Warten hat eine Frist und scheitert mit einem
 * {@link ProbeFehler}, der nur den Schrittnamen und einen festen Grund nennt (etwa welche benannte Komponente nicht
 * gefunden wurde), nie einen Wert.
 *
 * <p>Die Fenster kommen von einem Lieferanten ({@link #amSystem()}: alle Fenster des Prozesses); ein Test kann
 * stattdessen eine Komponente ohne Fenster uebergeben und die Zwischenablage durch eine lokale ersetzen.
 */
final class Bedienung {

    /** Frist je Schritt (Plan Kap. 9). */
    static final Duration FRIST = Duration.ofSeconds(30);

    /** Fehler eines Schritts: Schrittname und fester Grund, nie ein Wert. */
    static final class ProbeFehler extends RuntimeException {
        private static final long serialVersionUID = 1L;
        private final String schritt;
        private final String grund;

        ProbeFehler(String schritt, String grund) {
            super(schritt + ": " + grund, null, false, false);
            this.schritt = schritt;
            this.grund = grund;
        }

        String schritt() {
            return schritt;
        }

        String grund() {
            return grund;
        }
    }

    private final Supplier<Clipboard> zwischenablage;
    private final Supplier<List<? extends Container>> wurzeln;
    private final Duration tastenFrist;
    private final boolean ersatzweg;

    /**
     * @param zwischenablage die Zwischenablage, ueber die eingefuegt wird (im Programm die des Systems)
     * @param wurzeln        liefert die Oberkomponenten, in denen gesucht wird (im Programm alle Fenster)
     */
    Bedienung(Clipboard zwischenablage, Supplier<List<? extends Container>> wurzeln) {
        this(zwischenablage, wurzeln, Duration.ofSeconds(3), true);
    }

    /**
     * @param tastenFrist so lange wird auf die Wirkung eines Tastenereignisses gewartet
     * @param ersatzweg   {@code true} nur im Test ohne Fenster: Ein Feld ohne Fenster nimmt keine Tastenereignisse an;
     *                    dann gilt nach der Frist die Aktion des Feldes. {@code false} (so im Programm, {@link
     *                    #amSystem()}): Wirkt die Taste nicht, scheitert der Schritt, statt den Fehler zu verdecken.
     */
    Bedienung(Clipboard zwischenablage, Supplier<List<? extends Container>> wurzeln, Duration tastenFrist,
              boolean ersatzweg) {
        this(() -> zwischenablage, wurzeln, tastenFrist, ersatzweg);
    }

    private Bedienung(Supplier<Clipboard> zwischenablage, Supplier<List<? extends Container>> wurzeln,
                      Duration tastenFrist, boolean ersatzweg) {
        this.zwischenablage = zwischenablage;
        this.wurzeln = wurzeln;
        this.tastenFrist = tastenFrist;
        this.ersatzweg = ersatzweg;
    }

    /** Ob nach einer wirkungslosen Taste die Aktion des Feldes ersatzweise gilt (nur im Test ohne Fenster). */
    boolean ersatzwegErlaubt() {
        return ersatzweg;
    }

    /**
     * Die Bedienung des laufenden Programms: Systemzwischenablage, alle Fenster des Prozesses. Beides wird erst beim
     * ersten Gebrauch geholt, nie schon in {@code premain}: Der Agent darf das Toolkit nicht vor dem Programm
     * anfassen.
     */
    static Bedienung amSystem() {
        return new Bedienung(() -> java.awt.Toolkit.getDefaultToolkit().getSystemClipboard(),
                () -> List.of(Window.getWindows()), Duration.ofSeconds(3), false);
    }

    // ------------------------------------------------------------------ Ereignis-Thread und Warten

    /** Fuehrt den Lieferanten auf dem Ereignis-Thread aus und gibt sein Ergebnis zurueck. */
    @SuppressWarnings("unchecked")
    <T> T edt(String schritt, Supplier<T> lieferant) {
        if (EventQueue.isDispatchThread()) {
            return lieferant.get();
        }
        Object[] ergebnis = new Object[1];
        Throwable[] fehler = new Throwable[1];
        try {
            EventQueue.invokeAndWait(() -> {
                try {
                    ergebnis[0] = lieferant.get();
                } catch (Throwable t) {
                    fehler[0] = t;
                }
            });
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ProbeFehler(schritt, "unterbrochen");
        } catch (InvocationTargetException e) {
            throw new ProbeFehler(schritt, "Ausnahme " + name(e.getCause()));
        }
        if (fehler[0] instanceof ProbeFehler pf) {
            throw pf;
        }
        if (fehler[0] != null) {
            throw new ProbeFehler(schritt, "Ausnahme " + name(fehler[0]));
        }
        return (T) ergebnis[0];
    }

    /** Fuehrt die Aktion auf dem Ereignis-Thread aus. */
    void edt(String schritt, Runnable aktion) {
        edt(schritt, () -> {
            aktion.run();
            return Boolean.TRUE;
        });
    }

    private static String name(Throwable t) {
        return t == null ? "unbekannt" : t.getClass().getSimpleName();
    }

    private static void pause(String schritt, long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ProbeFehler(schritt, "unterbrochen");
        }
    }

    /** Wartet, bis die Bedingung (auf dem Ereignis-Thread ausgewertet) gilt; liefert, ob sie in der Frist galt. */
    boolean wartet(String schritt, Supplier<Boolean> bedingung, Duration frist) {
        long ende = System.nanoTime() + frist.toNanos();
        while (true) {
            if (Boolean.TRUE.equals(edt(schritt, bedingung))) {
                return true;
            }
            if (System.nanoTime() > ende) {
                return false;
            }
            pause(schritt, 50);
        }
    }

    /**
     * Macht das Hauptfenster zum aktiven Fenster (einsatzreife T-6, AK-35, AK-36; nur im Bildschirmlauf): Es wird nach
     * vorn geholt; ist es nach 3 Sekunden nicht aktiv, folgt ein einziger Mausklick auf die eigene Titelleiste. Damit
     * er kein fremdes Fenster trifft, das das eigene verdeckt, steht das Fenster fuer den Klick "immer oben" (der alte
     * Wert wird danach wiederhergestellt; es wird kein Bildschirmfoto gemacht). Laesst sich "immer oben" nicht setzen,
     * wird nicht geklickt, sondern {@code false} geliefert (der Schritt ist dann "nicht geprueft"). Der Mauszeiger
     * kehrt danach an die vorherige Stelle zurueck, soweit {@code MouseInfo} sie kennt. Tasten werden nie ueber
     * {@code Robot} gesendet.
     *
     * @return ob das Fenster danach aktiv ist
     */
    boolean fensterAktivieren(String schritt, JFrame fenster) {
        edt(schritt, () -> {
            fenster.toFront();
            fenster.requestFocus();
        });
        if (wartet(schritt, fenster::isActive, Duration.ofSeconds(3))) {
            return true;
        }
        Point ziel = edt(schritt, () -> titelleistenpunkt(fenster));
        boolean unterstuetzt = edt(schritt, () -> fenster.isAlwaysOnTopSupported());
        if (ziel == null || !unterstuetzt) {
            return false;
        }
        boolean vorher = edt(schritt, () -> fenster.isAlwaysOnTop());
        try {
            boolean oben = edt(schritt, () -> immerObenSetzen(fenster));
            if (!klickErlaubt(unterstuetzt, oben, ziel)) {
                return false;
            }
            klickeAuf(ziel);
        } catch (AWTException | SecurityException e) {
            return false;
        } finally {
            edt(schritt, () -> fenster.setAlwaysOnTop(vorher));
        }
        return wartet(schritt, fenster::isActive, Duration.ofSeconds(3));
    }

    /** Setzt "immer oben"; {@code false}, wenn das nicht geht (Ausnahme oder Wert bleibt aus). */
    private static boolean immerObenSetzen(JFrame fenster) {
        try {
            fenster.setAlwaysOnTop(true);
            return fenster.isAlwaysOnTop();
        } catch (SecurityException e) {
            return false;
        }
    }

    /** Ob geklickt werden darf: "immer oben" wird unterstuetzt und ist gesetzt, und es gibt einen Zielpunkt. */
    static boolean klickErlaubt(boolean immerObenUnterstuetzt, boolean immerObenGesetzt, Point ziel) {
        return immerObenUnterstuetzt && immerObenGesetzt && ziel != null;
    }

    /** Ein Linksklick an dieser Stelle; der Mauszeiger kehrt an die vorherige Stelle zurueck, soweit bekannt. */
    private static void klickeAuf(Point ziel) throws AWTException {
        PointerInfo info = MouseInfo.getPointerInfo();
        Point vorher = info == null ? null : info.getLocation();
        Robot maus = new Robot();
        maus.mouseMove(ziel.x, ziel.y);
        maus.mousePress(InputEvent.BUTTON1_DOWN_MASK);
        maus.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
        if (vorher != null) {
            maus.mouseMove(vorher.x, vorher.y);
        }
    }

    /** Hoehe, ab der der Fensterrand eine Titelleiste ist (kleinere Raender sind nur Rahmen), in Pixeln. */
    static final int MIN_TITELLEISTE = 8;

    /** Ein Punkt in der Mitte der Titelleiste des Fensters (Bildschirmkoordinaten); {@code null} ohne Titelleiste. */
    static Point titelleistenpunkt(JFrame fenster) {
        Insets rand = fenster.getInsets();
        if (rand.top < MIN_TITELLEISTE || !fenster.isShowing()) {
            return null;
        }
        Point ort = fenster.getLocationOnScreen();
        return new Point(ort.x + fenster.getWidth() / 2, ort.y + rand.top / 2);
    }

    /** Wartet, bis die Bedingung gilt, sonst scheitert der Schritt mit dem festen Grund. */
    void warteBis(String schritt, String grund, Supplier<Boolean> bedingung, Duration frist) {
        if (!wartet(schritt, bedingung, frist)) {
            throw new ProbeFehler(schritt, grund);
        }
    }

    // ------------------------------------------------------------------ Finden

    private <T extends Component> T sucheInAllen(String name, Class<T> typ) {
        for (Container wurzel : wurzeln.get()) {
            T treffer = suche(wurzel, name, typ);
            if (treffer != null) {
                return treffer;
            }
        }
        return null;
    }

    /** Sucht eine Komponente mit dem festen Namen unterhalb der Wurzel (die Wurzel selbst eingeschlossen). */
    static <T extends Component> T suche(Container wurzel, String name, Class<T> typ) {
        if (name.equals(wurzel.getName()) && typ.isInstance(wurzel)) {
            return typ.cast(wurzel);
        }
        for (Component kind : wurzel.getComponents()) {
            if (name.equals(kind.getName()) && typ.isInstance(kind)) {
                return typ.cast(kind);
            }
            if (kind instanceof Container container) {
                T treffer = suche(container, name, typ);
                if (treffer != null) {
                    return treffer;
                }
            }
        }
        return null;
    }

    /** Sucht eine Komponente anhand ihres Namens in allen Fenstern, bis die Frist abgelaufen ist. */
    <T extends Component> T finde(String schritt, String name, Class<T> typ, Duration frist) {
        long ende = System.nanoTime() + frist.toNanos();
        while (true) {
            T treffer = edt(schritt, () -> sucheInAllen(name, typ));
            if (treffer != null) {
                return treffer;
            }
            if (System.nanoTime() > ende) {
                throw new ProbeFehler(schritt, "Komponente nicht gefunden: " + name);
            }
            pause(schritt, 50);
        }
    }

    /** Wie {@link #finde} mit der Frist je Schritt. */
    <T extends Component> T finde(String schritt, String name, Class<T> typ) {
        return finde(schritt, name, typ, FRIST);
    }

    /** Sucht eine Komponente in einem Dialog (ohne Warten); fehlt sie, scheitert der Schritt. */
    <T extends Component> T findeIn(String schritt, Container wurzel, String name, Class<T> typ) {
        T treffer = edt(schritt, () -> suche(wurzel, name, typ));
        if (treffer == null) {
            throw new ProbeFehler(schritt, "Komponente nicht gefunden: " + name);
        }
        return treffer;
    }

    /** Das Hauptfenster: ein sichtbarer {@code JFrame} mit genau diesem Titel. */
    JFrame hauptfenster(String schritt, String titel, Duration frist) {
        long ende = System.nanoTime() + frist.toNanos();
        while (true) {
            JFrame frame = edt(schritt, () -> {
                for (Container wurzel : wurzeln.get()) {
                    if (wurzel instanceof JFrame f && f.isShowing() && titel.equals(f.getTitle())) {
                        return f;
                    }
                }
                return null;
            });
            if (frame != null) {
                return frame;
            }
            if (System.nanoTime() > ende) {
                throw new ProbeFehler(schritt, "Hauptfenster nicht sichtbar");
            }
            pause(schritt, 100);
        }
    }

    /** Ein sichtbarer Dialog mit genau diesem Titel, oder {@code null}. Nur auf dem Ereignis-Thread. */
    private JDialog sichtbarerDialog(String titel) {
        for (Container wurzel : wurzeln.get()) {
            if (wurzel instanceof JDialog d && d.isShowing() && titel.equals(d.getTitle())) {
                return d;
            }
        }
        return null;
    }

    /** Wartet auf einen sichtbaren Dialog mit diesem Titel. */
    JDialog dialog(String schritt, String titel, Duration frist) {
        long ende = System.nanoTime() + frist.toNanos();
        while (true) {
            JDialog dialog = edt(schritt, () -> sichtbarerDialog(titel));
            if (dialog != null) {
                return dialog;
            }
            if (System.nanoTime() > ende) {
                throw new ProbeFehler(schritt, "Dialog nicht sichtbar");
            }
            pause(schritt, 50);
        }
    }

    /** Wie {@link #dialog(String, String, Duration)} mit der Frist je Schritt. */
    JDialog dialog(String schritt, String titel) {
        return dialog(schritt, titel, FRIST);
    }

    /** Die erste Komponente dieses Typs unterhalb der Wurzel, oder {@code null}. Nur auf dem Ereignis-Thread. */
    static <T extends Component> T sucheTyp(Container wurzel, Class<T> typ) {
        for (Component kind : wurzel.getComponents()) {
            if (typ.isInstance(kind)) {
                return typ.cast(kind);
            }
            if (kind instanceof Container container) {
                T treffer = sucheTyp(container, typ);
                if (treffer != null) {
                    return treffer;
                }
            }
        }
        return null;
    }

    /** Der Knopf mit genau dieser Beschriftung unterhalb der Wurzel, oder {@code null}. Nur auf dem Ereignis-Thread. */
    static AbstractButton knopfMitText(Container wurzel, String text) {
        for (Component kind : wurzel.getComponents()) {
            if (kind instanceof AbstractButton knopf && text.equals(knopf.getText())) {
                return knopf;
            }
            if (kind instanceof Container container) {
                AbstractButton treffer = knopfMitText(container, text);
                if (treffer != null) {
                    return treffer;
                }
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ Bedienen

    /** Wartet, bis der Knopf bedienbar ist, und reiht einen Klick ein; kehrt sofort zurueck. */
    void klick(String schritt, AbstractButton knopf) {
        warteBis(schritt, "Knopf nicht bedienbar", knopf::isEnabled, FRIST);
        EventQueue.invokeLater(() -> knopf.doClick(20));
    }

    /** Klickt den Knopf mit dieser Beschriftung im Dialog und wartet, bis der Dialog geschlossen ist. */
    void antworte(String schritt, String dialogTitel, String knopfText) {
        JDialog dialog = dialog(schritt, dialogTitel);
        AbstractButton knopf = edt(schritt, () -> knopfMitText(dialog, knopfText));
        if (knopf == null) {
            throw new ProbeFehler(schritt, "Knopf im Dialog nicht gefunden");
        }
        klick(schritt, knopf);
        warteBis(schritt, "Dialog bleibt offen", () -> !dialog.isShowing(), FRIST);
    }

    /** Sendet eine Taste (Druecken und Loslassen) als Ereignis direkt an die Komponente. */
    void taste(Component ziel, int tastencode, int modifikatoren, char zeichen) {
        EventQueue.invokeLater(() -> {
            long jetzt = System.currentTimeMillis();
            ziel.dispatchEvent(new KeyEvent(ziel, KeyEvent.KEY_PRESSED, jetzt, modifikatoren, tastencode, zeichen));
            ziel.dispatchEvent(new KeyEvent(ziel, KeyEvent.KEY_RELEASED, jetzt, modifikatoren, tastencode, zeichen));
        });
    }

    /**
     * Fuegt den Text in das Feld ein: Der Text kommt in die Zwischenablage, das Feld wird gewaehlt und bekommt ein
     * Strg+V-Ereignis. Wirkt das nicht binnen 3 Sekunden, wird ersatzweise die Aktion des Feldes fuer Einfuegen
     * ausgeloest (dieselbe Aktion, die auch Strg+V ruft).
     */
    void einfuegen(String schritt, JTextComponent feld, String text) {
        einfuegen(schritt, feld, text, tastenFrist);
    }

    /**
     * Wie {@link #einfuegen(String, JTextComponent, String)}, mit eigener Frist fuer die Wirkung der Taste.
     * Umgestellt durch einsatzreife T-6: Ein Text mit einer Million Zeichen braucht laenger als die 3 Sekunden der
     * Tasten (AK-32 c); das Verhalten der bisherigen Aufrufe ist unveraendert.
     */
    void einfuegen(String schritt, JTextComponent feld, String text, Duration wirkungsFrist) {
        zwischenablageSetzen(schritt, text);
        einfuegenAusZwischenablage(schritt, feld, text, wirkungsFrist);
    }

    /**
     * Wie {@link #einfuegen}, aber mit dem Text, der schon in der Zwischenablage liegt (etwa weil das Programm ihn
     * dort abgelegt hat): Das Feld ersetzt seinen Inhalt durch die Zwischenablage; erwartet wird genau {@code text}.
     */
    void einfuegenAusZwischenablage(String schritt, JTextComponent feld, String text) {
        einfuegenAusZwischenablage(schritt, feld, text, tastenFrist);
    }

    private void einfuegenAusZwischenablage(String schritt, JTextComponent feld, String text, Duration wirkungsFrist) {
        edt(schritt, () -> {
            feld.requestFocusInWindow();
            feld.selectAll();
        });
        taste(feld, KeyEvent.VK_V, InputEvent.CTRL_DOWN_MASK, 'v');
        if (wartet(schritt, () -> text.equals(feld.getText()), wirkungsFrist)) {
            return;
        }
        if (!ersatzweg) {
            throw new ProbeFehler(schritt, "Strg+V wirkt nicht");
        }
        edt(schritt, () -> {
            Action aktion = feld.getActionMap().get("paste-from-clipboard");
            if (aktion == null) {
                throw new ProbeFehler(schritt, "Aktion Einfuegen fehlt");
            }
            feld.selectAll();
            aktion.actionPerformed(new ActionEvent(feld, ActionEvent.ACTION_PERFORMED, "paste"));
        });
        warteBis(schritt, "Text nicht eingefuegt", () -> text.equals(feld.getText()), FRIST);
    }

    // ------------------------------------------------------------------ Zwischenablage

    /** Legt reinen Text in die Zwischenablage (wiederholt bei kurzer Sperre durch ein anderes Programm). */
    void zwischenablageSetzen(String schritt, String text) {
        for (int versuch = 0; versuch < 20; versuch++) {
            try {
                zwischenablage.get().setContents(new StringSelection(text), null);
                return;
            } catch (IllegalStateException gesperrt) {
                pause(schritt, 100);
            }
        }
        throw new ProbeFehler(schritt, "Zwischenablage nicht beschreibbar");
    }

    /** Der Text der Zwischenablage; leer, wenn sie keinen Text enthaelt. */
    Optional<String> zwischenablageText(String schritt) {
        for (int versuch = 0; versuch < 20; versuch++) {
            try {
                Clipboard ablage = zwischenablage.get();
                if (!ablage.isDataFlavorAvailable(DataFlavor.stringFlavor)) {
                    return Optional.empty();
                }
                Object daten = ablage.getData(DataFlavor.stringFlavor);
                return daten instanceof String s ? Optional.of(s) : Optional.empty();
            } catch (IllegalStateException gesperrt) {
                pause(schritt, 100);
            } catch (UnsupportedFlavorException | IOException e) {
                return Optional.empty();
            }
        }
        throw new ProbeFehler(schritt, "Zwischenablage nicht lesbar");
    }

    /** Die Datenarten, die die Zwischenablage gerade anbietet. */
    List<DataFlavor> zwischenablageFormate(String schritt) {
        for (int versuch = 0; versuch < 20; versuch++) {
            try {
                return new ArrayList<>(List.of(zwischenablage.get().getAvailableDataFlavors()));
            } catch (IllegalStateException gesperrt) {
                pause(schritt, 100);
            }
        }
        throw new ProbeFehler(schritt, "Zwischenablage nicht lesbar");
    }
}
