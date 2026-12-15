package de.skillshield.ui.swing;

import de.skillshield.io.Dateiformat;
import de.skillshield.ui.logik.Begriffsart;
import de.skillshield.ui.logik.Begriffsliste;
import de.skillshield.ui.logik.Dialoge;
import de.skillshield.ui.logik.Rueckfrage;
import de.skillshield.ui.logik.Texte;
import de.skillshield.ui.logik.Tresorbedienung;
import de.skillshield.ui.logik.Tresorbedienung.Startart;
import de.skillshield.ui.swing.TresorFormular.Art;
import de.skillshield.vault.TresorHandlung;
import java.awt.Component;
import java.awt.EventQueue;
import java.awt.KeyboardFocusManager;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

/**
 * Dialoge mit {@link JOptionPane} und festen deutschen Beschriftungen (A-3, AK-2, Sicherheitsvorgabe 7). Rückfragen
 * haben "Ja" und "Abbrechen" (Standard "Abbrechen"), die Rückfrage {@link Rueckfrage#ZWISCHENABLAGE_NICHT_GELEERT}
 * "Erneut versuchen" (Standard) und "Trotzdem beenden", der Fehlerdialog "OK". Dialogtexte sind nur feste Texte aus
 * {@link Texte} und {@link Rueckfrage} (plus der Klassenname einer Ausnahme beim Fehlerdialog), nie Anwenderinhalt.
 *
 * <p>Die Entscheidungslogik (Optionen, Standardoption, Zuordnung Rückgabewert zu Antwort) steckt in statischen
 * Methoden, die ohne sichtbaren Dialog testbar sind. Eine Ausnahme beim Anzeigen einer Rückfrage wird nie in eine
 * Antwort umgedeutet, sondern weitergegeben. Ausgenommen ist {@link #fehler(String)}, wenn der Dialog über
 * {@code invokeLater} auf dem Ereignis-Thread erscheint: Dort wird eine Ausnahme beim Anzeigen still verworfen (kein
 * Stacktrace, kein Inhalt), weil es keinen Aufrufer mehr gibt, der sie bekommen könnte.
 *
 * <p><b>Faden:</b> Alle Rückfrage- und Dialog-Methoden außer {@link #fehler(String)} rufen ihre Anzeige direkt auf
 * dem aufrufenden Faden und reichen Ergebnis und Ausnahme unverändert durch; sie verlagern nichts auf den
 * Ereignis-Thread. Aufrufer ist im Produkt der Ereignis-Thread (Knöpfe und Tastenkürzel der Oberfläche). Das gilt
 * auch für {@link #begriffMerken}, {@link #begriffeVerwalten} und {@link #begriffEntfernenBestaetigt}
 * (einsatzreife AK-3).
 */
public final class SwingDialoge implements Dialoge {

    /** Umbruchbreite des Fragetextes in Zeichen. */
    static final int UMBRUCH = 60;

    /** Zeigt einen Optionsdialog und liefert den Index der gewählten Option oder einen negativen Wert. */
    @FunctionalInterface
    interface Anzeige {
        int zeige(Component eltern, String text, String titel, int meldungsart, Object[] optionen, Object standard);
    }

    /**
     * Zeigt das modale Formular des Tresors und liefert, ob die Handlung gelungen ist ({@code false}: Gegenwahl).
     * Das Produkt zeigt einen {@code JDialog} ({@link TresorDialog#zeige}); im Test steuerbar.
     */
    @FunctionalInterface
    interface FormularAnzeige {
        boolean zeige(Component eltern, Art art, Tresorbedienung bedienung, boolean startdialog);
    }

    /**
     * Zeigt den modalen Dialog "Begriff merken" und liefert die gewählte Art oder leer (eigene-begriffe T-5). Das
     * Produkt zeigt einen {@code JDialog} ({@link BegriffDialog#merken}); im Test steuerbar.
     */
    @FunctionalInterface
    interface MerkenAnzeige {
        Optional<Begriffsart> zeige(Component eltern, String begriff, List<Begriffsart> arten);
    }

    /**
     * Zeigt den modalen Dialog "Eigene Begriffe" (eigene-begriffe T-5). Das Produkt zeigt einen {@code JDialog}
     * ({@link BegriffDialog#verwalten}); im Test steuerbar.
     */
    @FunctionalInterface
    interface VerwaltenAnzeige {
        void zeige(Component eltern, Begriffsliste liste);
    }

    /**
     * Zeigt den Auswahldialog für Dateien und liefert den Pfad oder leer (datei-import-stufe1 D-29). Das Produkt
     * zeigt {@link DateiAuswahl}; im Test steuerbar, damit nie ein Dialog erscheint.
     */
    @FunctionalInterface
    interface DateiAnzeige {
        Optional<String> zeige(Component eltern, boolean speichern, String vorschlag, Dateiformat format);
    }

    private final Supplier<Component> eltern;
    private final Anzeige anzeige;
    private final FormularAnzeige formularAnzeige;
    private final MerkenAnzeige merkenAnzeige;
    private final VerwaltenAnzeige verwaltenAnzeige;
    private final DateiAnzeige dateiAnzeige;

    /** @param eltern liefert das Elternfenster der Dialoge; darf {@code null} liefern */
    public SwingDialoge(Supplier<Component> eltern) {
        this(eltern, SwingDialoge::mitJOptionPane);
    }

    SwingDialoge(Supplier<Component> eltern, Anzeige anzeige) {
        this(eltern, anzeige, TresorDialog::zeige);
    }

    SwingDialoge(Supplier<Component> eltern, Anzeige anzeige, FormularAnzeige formularAnzeige) {
        this(eltern, anzeige, formularAnzeige, BegriffDialog::merken, BegriffDialog::verwalten);
    }

    SwingDialoge(Supplier<Component> eltern, Anzeige anzeige, FormularAnzeige formularAnzeige,
                 MerkenAnzeige merkenAnzeige, VerwaltenAnzeige verwaltenAnzeige) {
        this(eltern, anzeige, formularAnzeige, merkenAnzeige, verwaltenAnzeige,
                (e, speichern, vorschlag, format) -> speichern ? DateiAuswahl.speichern(e, vorschlag, format)
                        : DateiAuswahl.oeffnen(e));
    }

    SwingDialoge(Supplier<Component> eltern, Anzeige anzeige, FormularAnzeige formularAnzeige,
                 MerkenAnzeige merkenAnzeige, VerwaltenAnzeige verwaltenAnzeige, DateiAnzeige dateiAnzeige) {
        this.dateiAnzeige = Objects.requireNonNull(dateiAnzeige, "dateiAnzeige");
        this.eltern = Objects.requireNonNull(eltern, "eltern");
        this.anzeige = Objects.requireNonNull(anzeige, "anzeige");
        this.formularAnzeige = Objects.requireNonNull(formularAnzeige, "formularAnzeige");
        this.merkenAnzeige = Objects.requireNonNull(merkenAnzeige, "merkenAnzeige");
        this.verwaltenAnzeige = Objects.requireNonNull(verwaltenAnzeige, "verwaltenAnzeige");
    }

    private static int mitJOptionPane(Component eltern, String text, String titel, int meldungsart,
                                      Object[] optionen, Object standard) {
        return JOptionPane.showOptionDialog(eltern, text, titel, JOptionPane.DEFAULT_OPTION, meldungsart, null,
                optionen, standard);
    }

    /** Optionen einer Rückfrage in der Reihenfolge der Schaltflächen. */
    static Object[] optionen(Rueckfrage frage) {
        return frage == Rueckfrage.ZWISCHENABLAGE_NICHT_GELEERT
                ? new Object[] {Texte.ERNEUT_VERSUCHEN, Texte.TROTZDEM_BEENDEN}
                : new Object[] {Texte.JA, Texte.ABBRECHEN};
    }

    /** Standardoption: "Abbrechen" bzw. "Erneut versuchen". */
    static Object standardOption(Rueckfrage frage) {
        return optionen(frage)[frage == Rueckfrage.ZWISCHENABLAGE_NICHT_GELEERT ? 0 : 1];
    }

    /** {@code true} nur bei "Ja" (Index 0); Abbrechen, Schließen und Esc ergeben {@code false}. */
    static boolean bestaetigtNach(int rueckgabe) {
        return rueckgabe == 0;
    }

    /** {@code false} nur bei ausdrücklichem "Trotzdem beenden" (Index 1); Schließen und Esc gelten als "Erneut". */
    static boolean erneutVersuchenNach(int rueckgabe) {
        return rueckgabe != 1;
    }

    /** Bricht einen Text an Leerzeichen auf Zeilen von höchstens {@code breite} Zeichen um (Wörter bleiben ganz). */
    static String umbrechen(String text, int breite) {
        StringBuilder aus = new StringBuilder(text.length() + 8);
        int zeile = 0;
        for (String wort : text.split(" ")) {
            if (zeile > 0 && zeile + 1 + wort.length() > breite) {
                aus.append('\n');
                zeile = 0;
            } else if (zeile > 0) {
                aus.append(' ');
                zeile++;
            }
            aus.append(wort);
            zeile += wort.length();
        }
        return aus.toString();
    }

    /**
     * @throws IllegalArgumentException für {@link Rueckfrage#ZWISCHENABLAGE_NICHT_GELEERT}: Diese Rückfrage hat
     *                                  andere Antworten und läuft nur über {@link #erneutVersuchen}
     */
    @Override
    public boolean bestaetigt(Rueckfrage frage) {
        Objects.requireNonNull(frage, "frage");
        if (frage == Rueckfrage.ZWISCHENABLAGE_NICHT_GELEERT) {
            throw new IllegalArgumentException("Diese Rückfrage hat andere Antworten");
        }
        return bestaetigtNach(fragen(frage));
    }

    /**
     * Wirft bei einer Ausnahme beim Anzeigen (etwa ohne Bildschirm) die Ausnahme weiter und liefert nie still
     * "erneut versuchen": Das Beenden liefe sonst in eine Endlosschleife ohne Bedienmöglichkeit.
     *
     * @throws IllegalArgumentException für jede andere Rückfrage als {@link Rueckfrage#ZWISCHENABLAGE_NICHT_GELEERT}
     */
    @Override
    public boolean erneutVersuchen(Rueckfrage frage) {
        Objects.requireNonNull(frage, "frage");
        if (frage != Rueckfrage.ZWISCHENABLAGE_NICHT_GELEERT) {
            throw new IllegalArgumentException("Diese Rückfrage hat andere Antworten");
        }
        return erneutVersuchenNach(fragen(frage));
    }

    private int fragen(Rueckfrage frage) {
        return anzeige.zeige(eltern.get(), umbrechen(frage.text(), UMBRUCH), Texte.TITEL_RUECKFRAGE,
                JOptionPane.QUESTION_MESSAGE, optionen(frage), standardOption(frage));
    }

    /** Optionen des Dialogs "Profilfehler": "Ohne Profil fortfahren" und "Abbrechen". */
    static Object[] profilOptionen() {
        return new Object[] {Texte.OHNE_PROFIL_FORTFAHREN, Texte.ABBRECHEN};
    }

    /** Standardoption des Dialogs "Profilfehler": "Abbrechen". */
    static Object profilStandardOption() {
        return profilOptionen()[1];
    }

    /** {@code true} nur bei "Ohne Profil fortfahren" (Index 0); Abbrechen, Schließen und Esc ergeben {@code false}. */
    static boolean fortfahrenNach(int rueckgabe) {
        return rueckgabe == 0;
    }

    /** Bricht jede Zeile eines mehrzeiligen Textes für sich um; Leerzeilen bleiben. */
    static String zeilenUmbrechen(String text, int breite) {
        String[] zeilen = text.split("\n", -1);
        for (int i = 0; i < zeilen.length; i++) {
            zeilen[i] = umbrechen(zeilen[i], breite);
        }
        return String.join("\n", zeilen);
    }

    /**
     * Zeigt die Fehlerliste des Profils mit "Ohne Profil fortfahren" und "Abbrechen" (Standard). Der Text kommt aus
     * {@link Texte#profilFehlerliste} und enthält nie Inhalt der Profildatei. Eine Ausnahme beim Anzeigen wird
     * weitergegeben und nie als "Fortfahren" gedeutet.
     */
    @Override
    public boolean ohneProfilFortfahren(String fehlerliste) {
        Objects.requireNonNull(fehlerliste, "fehlerliste");
        return fortfahrenNach(anzeige.zeige(eltern.get(), zeilenUmbrechen(fehlerliste, UMBRUCH),
                Texte.TITEL_PROFILFEHLER, JOptionPane.WARNING_MESSAGE, profilOptionen(), profilStandardOption()));
    }

    // ------------------------------------------------------------------ Tresor (tresor-grundlage T-6)

    /** Optionen der Meldung "nicht lesbar" beim Start: "Ohne Tresor fortfahren" (Vorgabe) und "Tresor zurücksetzen". */
    static Object[] tresorNichtLesbarOptionen() {
        return new Object[] {Texte.OHNE_TRESOR_FORTFAHREN, Texte.TRESOR_ZURUECKSETZEN};
    }

    /** Standardoption der Meldung "nicht lesbar": "Ohne Tresor fortfahren". */
    static Object tresorNichtLesbarStandard() {
        return tresorNichtLesbarOptionen()[0];
    }

    /** {@code true} nur bei "Tresor zurücksetzen" (Index 1); Fortfahren, Schließen und Esc ergeben {@code false}. */
    static boolean zuruecksetzenGewaehltNach(int rueckgabe) {
        return rueckgabe == 1;
    }

    /** Optionen der Bestätigung vor dem Zurücksetzen: "Tresor zurücksetzen" und "Abbrechen". */
    static Object[] tresorZuruecksetzenOptionen() {
        return new Object[] {Texte.TRESOR_ZURUECKSETZEN, Texte.ABBRECHEN};
    }

    /** Standardoption der Bestätigung vor dem Zurücksetzen: "Abbrechen". */
    static Object tresorZuruecksetzenStandard() {
        return tresorZuruecksetzenOptionen()[1];
    }

    /** {@code true} nur bei "Tresor zurücksetzen" (Index 0); Abbrechen, Schließen und Esc ergeben {@code false}. */
    static boolean zuruecksetzenBestaetigtNach(int rueckgabe) {
        return rueckgabe == 0;
    }

    /**
     * Der Startdialog (D-8): einrichten oder entsperren mit dem Formular, bei nicht lesbarer Datei die Wahl "Ohne
     * Tresor fortfahren" (Vorgabe) oder "Tresor zurücksetzen". Esc und Schließen gelten als "Ohne Tresor fortfahren".
     * Ist kein Startdialog nötig (entsperrt, ohne Tresor fortgefahren), geschieht nichts. Ausnahmen beim Anzeigen
     * (etwa ohne Bildschirm) werden weitergegeben und nie als "fortfahren" gedeutet.
     */
    @Override
    public void tresorStart(Tresorbedienung bedienung) {
        Objects.requireNonNull(bedienung, "bedienung");
        Optional<Startart> art = bedienung.startart();
        if (art.isEmpty()) {
            return;
        }
        switch (art.get()) {
            case EINRICHTEN -> formularAnzeige.zeige(eltern.get(), Art.EINRICHTEN, bedienung, true);
            case ENTSPERREN -> formularAnzeige.zeige(eltern.get(), Art.ENTSPERREN, bedienung, true);
            case NICHT_LESBAR -> nichtLesbarStart(bedienung);
        }
    }

    /** Wahl bei nicht lesbarer Datei; nach einem abgebrochenen Zurücksetzen erscheint die Wahl erneut. */
    private void nichtLesbarStart(Tresorbedienung bedienung) {
        while (true) {
            int wahl = anzeige.zeige(eltern.get(), umbrechen(Texte.TRESOR_NICHT_LESBAR, UMBRUCH), Texte.TRESOR_TITEL,
                    JOptionPane.WARNING_MESSAGE, tresorNichtLesbarOptionen(), tresorNichtLesbarStandard());
            if (!zuruecksetzenGewaehltNach(wahl)) {
                bedienung.ohneTresorFortfahren();
                return;
            }
            if (zuruecksetzenAblauf(bedienung)) {
                return;
            }
            if (bedienung.startart().orElse(null) != Startart.NICHT_LESBAR) {
                tresorStart(bedienung);
                return;
            }
        }
    }

    /** Die Handlung aus der Statuszeile; "Zurücksetzen" fragt vorher (Vorgabe "Abbrechen"). */
    @Override
    public void tresorDialog(Tresorbedienung bedienung, TresorHandlung handlung) {
        Objects.requireNonNull(bedienung, "bedienung");
        Objects.requireNonNull(handlung, "handlung");
        switch (handlung) {
            case EINRICHTEN -> formularAnzeige.zeige(eltern.get(), Art.EINRICHTEN, bedienung, false);
            case ENTSPERREN -> formularAnzeige.zeige(eltern.get(), Art.ENTSPERREN, bedienung, false);
            case PASSWORT_AENDERN -> formularAnzeige.zeige(eltern.get(), Art.AENDERN, bedienung, false);
            case ZURUECKSETZEN -> zuruecksetzenAblauf(bedienung);
        }
    }

    /**
     * Zurücksetzen: erst die Datei erneut prüfen (Nachtrag zu T-4, Punkt 7), dann fragen, dann das Formular. Liefert
     * {@code true} nur, wenn zurückgesetzt wurde.
     */
    private boolean zuruecksetzenAblauf(Tresorbedienung bedienung) {
        if (!bedienung.zuruecksetzenVorbereiten() || !tresorZuruecksetzenBestaetigt()) {
            return false;
        }
        return formularAnzeige.zeige(eltern.get(), Art.ZURUECKSETZEN, bedienung, false);
    }

    /** Fragt mit "Tresor zurücksetzen" und "Abbrechen" (Vorgabe); der Text nennt den unwiederbringlichen Verlust. */
    @Override
    public boolean tresorZuruecksetzenBestaetigt() {
        return zuruecksetzenBestaetigtNach(anzeige.zeige(eltern.get(),
                umbrechen(Texte.TRESOR_ZURUECKSETZEN_FRAGE, UMBRUCH), Texte.TRESOR_ZURUECKSETZEN,
                JOptionPane.WARNING_MESSAGE, tresorZuruecksetzenOptionen(), tresorZuruecksetzenStandard()));
    }

    // ------------------------------------------------------------------ Eigene Begriffe (eigene-begriffe T-5)

    /** Optionen der Rückfrage vor dem Entfernen eines Begriffs: "Entfernen" und "Abbrechen". */
    static Object[] begriffEntfernenOptionen() {
        return new Object[] {Texte.ENTFERNEN, Texte.ABBRECHEN};
    }

    /** Standardoption der Rückfrage vor dem Entfernen: "Abbrechen". */
    static Object begriffEntfernenStandard() {
        return begriffEntfernenOptionen()[1];
    }

    /** {@code true} nur bei "Entfernen" (Index 0); Abbrechen, Schließen und Esc ergeben {@code false}. */
    static boolean begriffEntferntNach(int rueckgabe) {
        return rueckgabe == 0;
    }

    /**
     * Zeigt "Begriff merken" (keine Vorauswahl der Art; Esc, Schließen und "Abbrechen" ergeben ein leeres Ergebnis).
     * Der Begriff steht nur im Dialog selbst. Eine Ausnahme beim Anzeigen (etwa ohne Bildschirm) wird weitergegeben
     * und nie als Wahl gedeutet.
     */
    @Override
    public Optional<Begriffsart> begriffMerken(String begriff, List<Begriffsart> arten) {
        Objects.requireNonNull(begriff, "begriff");
        Objects.requireNonNull(arten, "arten");
        Optional<Begriffsart> gewaehlt = merkenAnzeige.zeige(eltern.get(), begriff, arten);
        return gewaehlt == null ? Optional.empty() : gewaehlt.filter(arten::contains);
    }

    /** Zeigt die Liste der Begriffe modal; Öffnen und Schließen schreiben nichts. */
    @Override
    public void begriffeVerwalten(Begriffsliste liste) {
        Objects.requireNonNull(liste, "liste");
        verwaltenAnzeige.zeige(eltern.get(), liste);
    }

    /**
     * Fragt vor dem Entfernen mit "Entfernen" und "Abbrechen" (Vorgabe "Abbrechen"); Esc und Schließen sind
     * "Abbrechen". Der Text nennt den Begriff nicht. Die Frage erscheint über dem Fenster, das gerade aktiv ist (die
     * Liste der Begriffe), sonst über dem Hauptfenster: Ein Dialog, der einem blockierten Fenster gehört, wäre sonst
     * selbst blockiert.
     */
    @Override
    public boolean begriffEntfernenBestaetigt() {
        Component aktiv = KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow();
        return begriffEntferntNach(anzeige.zeige(aktiv != null ? aktiv : eltern.get(),
                umbrechen(Texte.FRAGE_BEGRIFF_ENTFERNEN, UMBRUCH), Texte.TITEL_BEGRIFF_ENTFERNEN,
                JOptionPane.WARNING_MESSAGE, begriffEntfernenOptionen(), begriffEntfernenStandard()));
    }

    // ------------------------------------------------------------------ Dateien (datei-import-stufe1 T-3)

    /** Zeigt den Dialog "Öffnen"; nur auf ausdrückliche Handlung (Knopf, Kürzel). Ohne Bildschirm eine Ausnahme. */
    @Override
    public Optional<String> dateiZumOeffnen() {
        Optional<String> pfad = dateiAnzeige.zeige(eltern.get(), false, null, null);
        return pfad == null ? Optional.empty() : pfad;
    }

    /** Zeigt den Dialog "Speichern" mit dem allgemeinen Vorschlagsnamen. */
    @Override
    public Optional<String> dateiZumSpeichern(String vorschlag, Dateiformat format) {
        Objects.requireNonNull(vorschlag, "vorschlag");
        Objects.requireNonNull(format, "format");
        Optional<String> pfad = dateiAnzeige.zeige(eltern.get(), true, vorschlag, format);
        return pfad == null ? Optional.empty() : pfad;
    }

    /** Die Rückfrage mit Zahl im Text (CSV, AK-18): "Ja" und "Abbrechen", Vorgabe "Abbrechen". */
    @Override
    public boolean bestaetigtMitZahl(Rueckfrage frage, int zahl) {
        Objects.requireNonNull(frage, "frage");
        if (frage != Rueckfrage.CSV_AUFBAU) {
            return bestaetigt(frage);
        }
        return bestaetigtNach(anzeige.zeige(eltern.get(), umbrechen(Texte.csvAufbauFrage(zahl), UMBRUCH),
                Texte.TITEL_RUECKFRAGE, JOptionPane.QUESTION_MESSAGE, optionen(frage), standardOption(frage)));
    }

    /**
     * Die Rückfrage mit festem Text (PDF, AK-28): "Ja" und "Abbrechen", Vorgabe "Abbrechen"; Esc und Schließen sind
     * "Abbrechen".
     */
    @Override
    public boolean bestaetigtMitText(Rueckfrage frage, String text) {
        Objects.requireNonNull(frage, "frage");
        Objects.requireNonNull(text, "text");
        return bestaetigtNach(anzeige.zeige(eltern.get(), umbrechen(text, UMBRUCH), Texte.TITEL_RUECKFRAGE,
                JOptionPane.QUESTION_MESSAGE, optionen(frage), standardOption(frage)));
    }

    /** Zeigt den Fehlertext mit "OK"; von einem anderen Thread aus wird der Dialog auf dem Ereignis-Thread gezeigt. */
    @Override
    public void fehler(String text) {
        Objects.requireNonNull(text, "text");
        if (EventQueue.isDispatchThread()) {
            fehlerZeigen(text);
        } else {
            SwingUtilities.invokeLater(() -> fehlerZeigenOhneAusnahme(text));
        }
    }

    /** Scheitert die Anzeige auf dem Ereignis-Thread (etwa ohne Bildschirm), wird das verworfen: kein Stacktrace. */
    private void fehlerZeigenOhneAusnahme(String text) {
        try {
            fehlerZeigen(text);
        } catch (RuntimeException e) {
            // bewusst verworfen; die Meldung der Ausnahme wird nicht ausgegeben
        }
    }

    private void fehlerZeigen(String text) {
        anzeige.zeige(eltern.get(), umbrechen(text, UMBRUCH), Texte.TITEL_FEHLER, JOptionPane.ERROR_MESSAGE,
                new Object[] {Texte.OK}, Texte.OK);
    }
}
