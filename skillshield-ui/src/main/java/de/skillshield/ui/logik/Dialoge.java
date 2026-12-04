package de.skillshield.ui.logik;

import de.skillshield.vault.TresorHandlung;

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
     * {@link Tresorbedienung#startart()}. Esc und Schließen gelten als "Ohne Tresor fortfahren". Vorgabe ohne
     * Bildschirm: fortfahren (bestehende Attrappen brauchen keine Änderung).
     */
    default void tresorStart(Tresorbedienung bedienung) {
        bedienung.ohneTresorFortfahren();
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

    /** Zeigt einen Fehlertext (fester Text mit Klassenname der Ausnahme, nie deren Meldung) mit "OK". */
    void fehler(String text);
}
