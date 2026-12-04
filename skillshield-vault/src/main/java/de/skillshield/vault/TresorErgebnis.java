package de.skillshield.vault;

/**
 * Die Ergebnisse der Tresor-Handlungen nach aussen (tresor-grundlage T-4, Plan 2.2). Es gibt ausser diesen Werten
 * nichts, woraus man etwas ueber Passwort, Inhalt oder Datei lernen koennte (S-3): ein falsches Passwort und eine
 * veraenderte Datei sind nicht zu unterscheiden. Kein Wert traegt einen Text; die Oberflaeche (T-6) ordnet feste
 * Meldungen zu.
 */
public enum TresorErgebnis {
    /** Die Handlung ist gelungen. */
    OK,
    /** Das (neue) Passwort ist leer oder besteht nur aus Leerraum (D-5). */
    PASSWORT_LEER,
    /** Das (neue) Passwort hat weniger als 12 Zeichen (D-5). */
    PASSWORT_ZU_KURZ,
    /** Das (neue) Passwort hat mehr als 128 Zeichen (D-5). */
    PASSWORT_ZU_LANG,
    /** Die Wiederholung ist nicht zeichengleich (nach NFC) (D-5). */
    WIEDERHOLUNG_ABWEICHEND,
    /**
     * Das Passwort ist falsch oder die Datei ist veraendert (GCM-Pruefung); beim Entsperren auch fuer ein Passwort
     * ausserhalb der Laenge 12 bis 128, das nie gesetzt worden sein kann, und ohne Ableitung (D-4, Plan 1.3).
     */
    PASSWORT_FALSCH_ODER_VERAENDERT,
    /** Die Datei ist nicht lesbar (Struktur, Link, Ordner, zu gross, Lesefehler) (D-4, D-9). */
    NICHT_LESBAR,
    /**
     * Die Datei ist seit dem Entsperren nicht mehr mit dem Schluessel dieses Programms lesbar, oder die Handlung passt
     * nicht mehr zum Zustand der Datei (zum Beispiel: sie existiert inzwischen beim Einrichten). Es wurde nichts
     * geschrieben; der Schluessel ist verworfen, der Zustand folgt der frischen Datei, meist "gesperrt" (D-10).
     */
    VERAENDERT,
    /**
     * Schreiben gescheitert (Schreibstelle meldet einen Fehler). Es wurde nichts veraendert: die Datei ist der alte
     * Stand, der Zustand im Speicher bleibt unveraendert. Bei "Passwort aendern" heisst das ausdruecklich: das Passwort
     * wurde NICHT geaendert, das alte gilt weiter (AK-12, AK-28).
     */
    NICHT_GESPEICHERT,
    /** Mehr als 16 Eintraege oder mehr als 1 MiB Inhalt in Summe (D-7); nichts geschrieben. */
    GRENZE_UEBERSCHRITTEN,
    /** Der Tresor ist nicht entsperrt, ein Eintrag oder eine Aenderung ist nicht moeglich (AK-13). */
    GESPERRT
}
