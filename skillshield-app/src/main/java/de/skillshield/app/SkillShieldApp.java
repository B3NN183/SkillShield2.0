package de.skillshield.app;

import com.formdev.flatlaf.FlatLightLaf;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.io.ProfilDatei;
import de.skillshield.io.TresorAblage;
import de.skillshield.vault.Tresor;
import de.skillshield.ui.logik.Dialoge;
import de.skillshield.ui.logik.Fehlerbehandlung;
import de.skillshield.ui.logik.Sitzung;
import de.skillshield.ui.logik.Texte;
import de.skillshield.ui.swing.AwtZwischenablage;
import de.skillshield.ui.swing.HauptFenster;
import de.skillshield.ui.swing.HauptPanel;
import de.skillshield.ui.swing.SwingDialoge;
import java.awt.Component;
import java.awt.EventQueue;
import java.awt.GraphicsEnvironment;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.datatransfer.Clipboard;
import java.io.PrintStream;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.IntConsumer;
import java.util.function.Supplier;
import javax.swing.UIManager;

/**
 * Startpunkt des Programms (OF-1). Der Start richtet nur ein und öffnet das Fenster auf dem Ereignis-Thread; er
 * schreibt von sich aus nichts auf die Platte (FlatLaf ohne native Bibliothek, keine gespeicherten Einstellungen)
 * und nichts auf die Konsole, mit einer Ausnahme: Ohne Bildschirm erscheint genau ein fester Text und der Prozess
 * endet mit Code 2. Gelesen werden beim Start nur die Profildatei neben der JAR ({@link ProfilDatei}, G-7) und, über
 * {@link #tresorOeffnen()}, die Struktur der Tresordatei am Benutzerort (ohne Ableitung, ohne Passwort).
 *
 * <p><b>Schreibstelle für den Tresor (tresor-grundlage, D-9; seit datei-import-stufe1 T-3 gibt es eine zweite, die
 * vom Anwender gewählte Ausgabedatei, nie am Benutzerort).</b> Am Benutzerort
 * wird nur die Tresordatei {@code skillshield-tresor.bin} und ihre Zwischendatei geschrieben, und nur durch eine
 * ausdrückliche Handlung der Anwenderin (Einrichten, Passwort ändern, Zurücksetzen; später Einträge). Beim Start,
 * mit "Ohne Tresor fortfahren", mit Esc oder beim Schließen des Startdialogs wird nichts geschrieben (AK-1, AK-7).
 * Die Ablage am Benutzerort wird in diesem Programm genau einmal geholt ({@link #tresorOeffnen()}); kein Argument,
 * keine Eingabe und keine Einstellung beeinflusst den Ort (AK-2, G-13).
 *
 * <p>Beenden läuft auf jedem Weg (Schließen-Kreuz, Alt+F4, Schaltfläche) über denselben Ablauf
 * ({@link #beendenAblauf}): erst {@code Sitzung.beendenAnfordern()} (das auch den Tresor sperrt, AK-13), nur bei
 * Erfolg Felder verwerfen und den Prozess wirklich beenden, damit kein Prozess mit Klartext im Speicher weiterlebt.
 * Ein Sperren während der Sitzung gibt es nicht (G-10).
 */
public final class SkillShieldApp {

    /** Fester Text ohne Bildschirm (OF-1, AK-51). */
    static final String KEIN_BILDSCHIRM = "SkillShield benötigt eine grafische Oberfläche.";

    /** Exit-Code ohne Bildschirm. */
    static final int CODE_KEIN_BILDSCHIRM = 2;

    /** Das Fenster, sobald es besteht; Elternfenster der Dialoge. */
    private static volatile Component fenster;

    private SkillShieldApp() {
    }

    /** Startet das Programm; endet nur im Fehlerfall von selbst (sonst durch "Beenden"). */
    public static void main(String[] args) {
        int code = starte(System.err);
        if (code != 0) {
            prozessBeendenMit(code);
        }
    }

    /**
     * Startet das Programm.
     *
     * @param fehlerausgabe Ziel des festen Textes ohne Bildschirm
     * @return 0, wenn das Öffnen des Fensters eingeplant wurde; 2 ohne Bildschirm
     */
    static int starte(PrintStream fehlerausgabe) {
        Objects.requireNonNull(fehlerausgabe, "fehlerausgabe");
        System.setProperty("flatlaf.useNativeLibrary", "false");
        Locale.setDefault(Locale.GERMANY);
        fehlerhandlerInstallieren(() -> fenster);
        if (GraphicsEnvironment.isHeadless()) {
            fehlerausgabe.println(KEIN_BILDSCHIRM);
            return CODE_KEIN_BILDSCHIRM;
        }
        EventQueue.invokeLater(SkillShieldApp::fensterOeffnen);
        return 0;
    }

    /**
     * Installiert den zentralen Fehler-Handler (AK-50, AK-51): Er ersetzt die Standardausgabe der JVM (Stacktrace),
     * zeigt nur den festen Text mit dem Klassennamen und verwirft still, wenn die Anzeige scheitert.
     */
    static Fehlerbehandlung fehlerhandlerInstallieren(Supplier<Component> eltern) {
        Fehlerbehandlung handler = new Fehlerbehandlung(new SwingDialoge(eltern)::fehler);
        Thread.setDefaultUncaughtExceptionHandler(handler);
        return handler;
    }

    /**
     * FlatLaf (hell) und deutsche Texte der Standarddialoge. Setzt voraus, dass {@link #starte} bereits
     * {@code flatlaf.useNativeLibrary=false} gesetzt hat (vor dem ersten Laden von FlatLaf).
     */
    static void oberflaecheEinrichten() {
        FlatLightLaf.setup();
        UIManager.put("OptionPane.yesButtonText", Texte.JA);
        UIManager.put("OptionPane.noButtonText", "Nein");
        UIManager.put("OptionPane.cancelButtonText", Texte.ABBRECHEN);
        UIManager.put("OptionPane.okButtonText", Texte.OK);
        UIManager.put("OptionPane.titleText", "Auswahl");
        UIManager.put("OptionPane.messageDialogTitle", "Meldung");
        UIManager.put("OptionPane.inputDialogTitle", "Eingabe");
    }

    /** Das Ergebnis des Zusammenbaus: Sitzung, Panel und der gemeinsame Beenden-Ablauf. */
    static final class Bausatz {
        private final Sitzung sitzung;
        private final HauptPanel panel;
        private final Runnable beenden;

        private Bausatz(Sitzung sitzung, HauptPanel panel, Runnable beenden) {
            this.sitzung = sitzung;
            this.panel = panel;
            this.beenden = beenden;
        }

        Sitzung sitzung() {
            return sitzung;
        }

        HauptPanel panel() {
            return panel;
        }

        /** Der Ablauf von Schaltfläche "Beenden", Schließen-Kreuz und Alt+F4. */
        Runnable beenden() {
            return beenden;
        }

        @Override
        public String toString() {
            return "Bausatz";
        }
    }

    /**
     * Baut Zwischenablage-Adapter, Dialoge, Sitzung und Panel zusammen (ohne Fenster, ohne Bildschirm aufrufbar).
     *
     * @param clipboard   die Zwischenablage (im Programm die des Systems)
     * @param dialoge     Rückfragen und Fehlerdialog (im Programm {@link SwingDialoge} mit dem Fenster als Eltern)
     * @param prozessEnde wird nach erfolgreichem Beenden-Ablauf gerufen und beendet den Prozess
     */
    static Bausatz bauen(Clipboard clipboard, Dialoge dialoge, Runnable prozessEnde) {
        return bauen(clipboard, dialoge, prozessEnde, ProfilZustand.keinProfil());
    }

    /**
     * Wie {@link #bauen(Clipboard, Dialoge, Runnable)}, aber mit dem beim Start geladenen Profilzustand
     * (profil-grundlage T-7): Ist er fehlerhaft, bleibt der Scan gesperrt, bis die Anwenderin "Ohne Profil
     * fortfahren" wählt.
     *
     * @param profil der Zustand der Profildatei (im Programm {@link ProfilDatei#ladenAmAnwendungsort(Class)})
     */
    static Bausatz bauen(Clipboard clipboard, Dialoge dialoge, Runnable prozessEnde, ProfilZustand profil) {
        return bauen(clipboard, dialoge, prozessEnde, profil, Tresor.ohneDatei());
    }

    /**
     * Wie {@link #bauen(Clipboard, Dialoge, Runnable, ProfilZustand)}, aber mit dem Tresor des Programms
     * (tresor-grundlage T-7). Der Beenden-Ablauf sperrt ihn über die Sitzung. Die älteren Überladungen bauen mit
     * {@link Tresor#ohneDatei()}: kein Tresor, kein Zugriff auf eine Datei.
     *
     * @param tresor der Tresor (im Programm {@link #tresorOeffnen()})
     */
    static Bausatz bauen(Clipboard clipboard, Dialoge dialoge, Runnable prozessEnde, ProfilZustand profil,
                         Tresor tresor) {
        Objects.requireNonNull(dialoge, "dialoge");
        Objects.requireNonNull(prozessEnde, "prozessEnde");
        Objects.requireNonNull(profil, "profil");
        Objects.requireNonNull(tresor, "tresor");
        AwtZwischenablage zwischenablage = new AwtZwischenablage(clipboard);
        Sitzung sitzung = Sitzung.mitProfilUndTresor(profil, tresor, zwischenablage, dialoge);
        AtomicReference<HauptPanel> panelRef = new AtomicReference<>();
        Runnable beenden = beendenAblauf(sitzung, () -> panelRef.get().felderVerwerfen(), prozessEnde);
        HauptPanel panel = new HauptPanel(sitzung, zwischenablage, dialoge, beenden);
        panelRef.set(panel);
        return new Bausatz(sitzung, panel, beenden);
    }

    /**
     * Der gemeinsame Beenden-Ablauf: {@code sitzung.beendenAnfordern()}; nur bei {@code true} werden die Felder
     * verworfen und danach der Prozess beendet.
     */
    static Runnable beendenAblauf(Sitzung sitzung, Runnable felderVerwerfen, Runnable prozessEnde) {
        return () -> {
            if (sitzung.beendenAnfordern()) {
                felderVerwerfen.run();
                prozessEnde.run();
            }
        };
    }

    /**
     * Der Tresor des Programms auf der Datei am Benutzerort (D-1): die einzige Stelle des Produkts, die die Ablage am
     * Benutzerort holt (Wächter in {@code LeseStellenTest}). Gelesen wird nur die Struktur der Datei, ohne Ableitung;
     * es wird nichts geschrieben und nichts angelegt. Lesen und Ersetzen laufen über die Lese- und die
     * Schreibstelle des Tresors ({@code TresorAblage}).
     */
    static Tresor tresorOeffnen() {
        TresorAblage ablage = TresorAblage.amBenutzerort();
        return Tresor.oeffnen(ablage::lesen, ablage::ersetzen);
    }

    /** Die einzige Stelle des Produkts, die die Systemzwischenablage holt. */
    private static Clipboard systemZwischenablage() {
        return Toolkit.getDefaultToolkit().getSystemClipboard();
    }

    /** Schließt das Fenster und beendet den Prozess (Code 0). */
    private static void prozessBeenden() {
        if (fenster instanceof Window w) {
            w.dispose();
        }
        prozessBeendenMit(0);
    }

    /** Die einzige Stelle des Produkts, die den Prozess beendet. */
    private static void prozessBeendenMit(int code) {
        System.exit(code);
    }

    /** Öffnet das Fenster; nur auf dem Ereignis-Thread. */
    private static void fensterOeffnen() {
        fensterGeschuetztOeffnen(SkillShieldApp::fensterErzeugen, SkillShieldApp::prozessBeendenMit);
    }

    /**
     * Führt den Schritt aus, der das Fenster erzeugt und zeigt. Scheitert er, zeigt der zentrale Handler den festen
     * Text (nie die Meldung) und der Prozess endet mit Code 1: Ohne Fenster gäbe es nichts zu bedienen.
     *
     * @param fensterSchritt erzeugt und zeigt das Fenster (im Test ersetzbar)
     * @param prozessEnde    beendet den Prozess mit dem Code (im Test ersetzbar)
     */
    static void fensterGeschuetztOeffnen(Runnable fensterSchritt, IntConsumer prozessEnde) {
        try {
            fensterSchritt.run();
        } catch (RuntimeException | Error e) {
            Thread.getDefaultUncaughtExceptionHandler().uncaughtException(Thread.currentThread(), e);
            prozessEnde.accept(1);
        }
    }

    private static void fensterErzeugen() {
        oberflaecheEinrichten();
        // Einmal beim Start; kein Nachladen (G-7). Wirft nie, ein fehlerhafter Zustand sperrt den Scan.
        ProfilZustand profil = ProfilDatei.ladenAmAnwendungsort(SkillShieldApp.class);
        Bausatz bausatz = bauen(systemZwischenablage(), new SwingDialoge(() -> fenster),
                SkillShieldApp::prozessBeenden, profil, tresorOeffnen());
        HauptFenster hauptFenster = new HauptFenster(bausatz.panel(), bausatz.beenden());
        fenster = hauptFenster;
        hauptFenster.anzeigen();
        // Der Startdialog des Tresors erscheint nur bei vorhandener Tresordatei (entsperren oder nicht lesbar) und
        // erst, wenn das Fenster steht (D-8); Esc und Schließen gelten als "Ohne Tresor fortfahren". Ohne Datei
        // geschieht nichts: Der Tresor wird erst bei Bedarf eingerichtet.
        EventQueue.invokeLater(bausatz.panel()::tresorStart);
    }
}
