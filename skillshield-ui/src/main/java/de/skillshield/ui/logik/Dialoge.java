package de.skillshield.ui.logik;

import de.skillshield.io.Dateiformat;
import de.skillshield.vault.TresorHandlung;
import java.util.List;
import java.util.Optional;

/** Dialoge der Oberfläche; im Test durch eine Attrappe ersetzbar. */
public interface Dialoge {

    /** Stellt die Rückfrage mit "Ja" und "Abbrechen"; {@code true} nur bei "Ja". */
    boolean bestaetigt(Rueckfrage frage);

    /**
     * Stellt die Rückfrage mit den Antworten {@link Texte#ERNEUT_VERSUCHEN} (Standard) und
     * {@link Texte#TROTZDEM_BEENDEN} (V-2, bewusste Erweiterung gegenüber A-3). Gedacht für
     * {@link Rueckfrage#ZWISCHENABLAGE_NICHT_GELEERT}.
     *
     * @return {@code true} bei "Erneut versuchen"; {@code false} nur bei einem ausdrücklichen "Trotzdem beenden".
     *         Schließt der Anwender den Dialog anders, gilt "Erneut versuchen": Das Programm beendet sich dann
     *         nicht stillschweigend mit Text aus SkillShield in der Zwischenablage.
     */
    boolean erneutVersuchen(Rueckfrage frage);

    /**
     * Zeigt die Fehlerliste des Profils (profil-grundlage, AK-8, AK-9) mit den Antworten
     * {@link Texte#OHNE_PROFIL_FORTFAHREN} und {@link Texte#ABBRECHEN} (Standard). Der Text besteht nur aus festen
     * Texten und Zeilennummern ({@link Texte#profilFehlerliste}), nie aus Inhalt der Profildatei.
     *
     * @return {@code true} nur bei der ausdrücklichen Antwort "Ohne Profil fortfahren"; "Abbrechen", Schließen und
     *         Esc ergeben {@code false}. Vorgabe: {@code false} (bestehende Attrappen brauchen keine Änderung).
     */
    default boolean ohneProfilFortfahren(String fehlerliste) {
        return false;
    }

    /**
     * Startdialog des Tresors (tresor-grundlage, D-8): einrichten, entsperren oder Meldung "nicht lesbar", je nach
     * {@link Tresorbedienung#startart()}. Esc und Schließen gelten als "Ohne Tresor fortfahren". Ohne Tresordatei gibt
     * es keinen Startdialog (bedienung-aufraeumen T-2). Vorgabe ohne Bildschirm: fortfahren, aber nur wenn ein
     * Startdialog nötig wäre; ohne Datei bleibt der Zustand "kein Tresor eingerichtet".
     */
    default void tresorStart(Tresorbedienung bedienung) {
        if (bedienung.startart().isPresent()) {
            bedienung.ohneTresorFortfahren();
        }
    }

    /** Dialog einer Handlung aus der Statuszeile (Einrichten, Entsperren, Passwort ändern, Zurücksetzen). */
    default void tresorDialog(Tresorbedienung bedienung, TresorHandlung handlung) {
    }

    /**
     * Fragt vor dem Zurücksetzen des Tresors mit "Tresor zurücksetzen" und "Abbrechen" (Standard); der Text weist auf
     * den unwiederbringlichen Verlust hin ({@link Texte#TRESOR_ZURUECKSETZEN_FRAGE}).
     *
     * @return {@code true} nur bei der ausdrücklichen Antwort "Tresor zurücksetzen"; Abbrechen, Schließen und Esc
     *         ergeben {@code false}. Vorgabe: {@code false}.
     */
    default boolean tresorZuruecksetzenBestaetigt() {
        return false;
    }

    /**
     * Dialog "Begriff merken" (eigene-begriffe D-8, Plan 1.9): zeigt den Begriff als reinen Text, den Hinweis, dass er
     * ab dem naechsten Scan in jedem Text ersetzt wird, und die Arten ohne Vorauswahl; "Merken" erst nach der Wahl.
     *
     * @param begriff das markierte Wort (nur fuer die Anzeige im Dialog)
     * @param arten   die Arten zur Wahl in fester Reihenfolge
     * @return die gewaehlte Art; leer bei "Abbrechen", Esc und Schliessen (dann geschieht nichts). Vorgabe: leer
     *         (bestehende Attrappen brauchen keine Aenderung).
     */
    default Optional<Begriffsart> begriffMerken(String begriff, List<Begriffsart> arten) {
        return Optional.empty();
    }

    /**
     * Dialog "Eigene Begriffe verwalten" (D-10, Plan 1.9): zeigt die Begriffe mit ihrer Art als reinen Text und
     * erlaubt, einzelne zu entfernen ({@link Begriffsliste#entfernen}). Vorgabe: nichts.
     */
    default void begriffeVerwalten(Begriffsliste liste) {
    }

    /**
     * Bestaetigungsfrage vor dem Entfernen eines Begriffs, mit der Vorgabe "Abbrechen"; Esc und Schliessen gelten als
     * "Abbrechen". Die Frage nennt den Begriff nicht.
     *
     * @return {@code true} nur bei der ausdruecklichen Bestaetigung. Vorgabe: {@code false}.
     */
    default boolean begriffEntfernenBestaetigt() {
        return false;
    }

    /**
     * Auswahldialog "Öffnen" (datei-import-stufe1 D-29): liefert den absoluten Pfad der gewählten Datei als Text ohne
     * abschließenden Schrägstrich; leer bei "Abbrechen" und Esc. Der Dialog erscheint nur auf ausdrückliche Handlung.
     * Vorgabe ohne Bildschirm: leer (bestehende Attrappen brauchen keine Änderung).
     */
    default Optional<String> dateiZumOeffnen() {
        return Optional.empty();
    }

    /**
     * Auswahldialog "Speichern" mit dem allgemeinen Vorschlagsnamen (D-10): liefert den absoluten Pfad der Zieldatei
     * ohne abschließenden Schrägstrich; leer bei "Abbrechen" und Esc. Vorgabe: leer.
     *
     * @param vorschlag der Vorschlagsname mit Endung, nie vom Namen der Quelle abgeleitet
     * @param format    das Format der Ausgabe (die Endung muss die der Quelle sein)
     */
    default Optional<String> dateiZumSpeichern(String vorschlag, Dateiformat format) {
        return Optional.empty();
    }

    /**
     * Wie {@link #bestaetigt(Rueckfrage)}, mit einer Zahl für den Fragetext ({@link Rueckfrage#CSV_AUFBAU}). Vorgabe:
     * die Rückfrage ohne Zahl.
     */
    default boolean bestaetigtMitZahl(Rueckfrage frage, int zahl) {
        return bestaetigt(frage);
    }

    /**
     * Wie {@link #bestaetigt(Rueckfrage)}, mit einem festen Fragetext der Oberflaechen-Logik statt des Textes der
     * Rueckfrage ({@link Rueckfrage#PDF_NICHT_UEBERNOMMEN}, datei-import-pdf AK-28): "Ja" und "Abbrechen", Vorgabe
     * "Abbrechen". Der Text enthaelt nur feste Woerter und Zahlen. Vorgabe: die Rueckfrage ohne eigenen Text.
     */
    default boolean bestaetigtMitText(Rueckfrage frage, String text) {
        return bestaetigt(frage);
    }

    /** Zeigt einen Fehlertext (fester Text mit Klassenname der Ausnahme, nie deren Meldung) mit "OK". */
    void fehler(String text);
}
