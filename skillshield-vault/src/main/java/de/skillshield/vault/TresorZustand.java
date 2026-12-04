package de.skillshield.vault;

/**
 * Die fuenf Zustaende des Tresors, die die Statuszeile dauernd zeigt (tresor-grundlage T-4, D-8, Plan 1.4).
 * {@link Tresor#zustand()} liefert {@link #ENTSPERRT}, sonst bei gesetztem Merker "ohne Tresor fortgefahren"
 * {@link #OHNE_TRESOR_FORTGEFAHREN}, sonst den Zustand der Datei. Die Namen sind fest; kein Zustand traegt Pfad, Name,
 * Zahl oder Inhalt.
 */
public enum TresorZustand {
    /** Es gibt keine Tresordatei (D-8 Zustand 1). */
    KEIN_TRESOR,
    /** Die Datei ist vorhanden und strukturell lesbar, der Tresor ist nicht entsperrt (D-8 Zustand 2). */
    GESPERRT,
    /** Der Anwender hat fuer diese Sitzung ausdruecklich ohne Tresor weitergemacht (D-8 Zustand 5). */
    OHNE_TRESOR_FORTGEFAHREN,
    /** Die Datei ist vorhanden, aber nicht lesbar: Struktur, Link, Ordner, zu gross oder Lesefehler (D-8 Zustand 4). */
    NICHT_LESBAR,
    /** Das richtige Passwort ist eingegeben, der Schluessel liegt im Speicher (D-8 Zustand 3). */
    ENTSPERRT
}
