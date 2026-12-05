package de.skillshield.ui.logik;

/**
 * Die sechs Zustaende der eigenen Begriffe (eigene-begriffe D-6, Plan 1.6). Der Zustand wird bei jedem Aufruf aus
 * {@code Tresor.zustand()} und dem gelesenen Stand abgeleitet; nur {@link #ANGEWENDET} wendet Begriffe an. Kein Wert
 * traegt einen Begriff, eine Art oder einen Inhalt.
 */
public enum Begriffszustand {
    /** Tresor entsperrt, Eintrag gueltig oder nicht vorhanden. */
    ANGEWENDET,
    /** Keine Tresordatei. */
    TRESOR_NICHT_EINGERICHTET,
    /** Tresor gesperrt. */
    TRESOR_GESPERRT,
    /** Der Anwender hat ohne Tresor fortgefahren. */
    OHNE_TRESOR_FORTGEFAHREN,
    /** Die Tresordatei ist nicht lesbar. */
    TRESORDATEI_NICHT_LESBAR,
    /** Tresor entsperrt, aber der Eintrag der Begriffe besteht die Pruefung nicht (oder wurde noch nicht gelesen). */
    BEGRIFFE_NICHT_LESBAR
}
