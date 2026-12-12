package de.skillshield.ui.logik;

/** Bedienfunktionen, deren Aktivierung {@link Bedienzustand} festlegt. */
public enum Funktion {
    SCANNEN, EINGABE_BEARBEITEN, ALLE_ANWAEHLEN, FUND_UMSCHALTEN, MARKIERUNG_HINZUFUEGEN, FUER_KI_KOPIEREN,
    ZURUECKUEBERSETZEN, ERGEBNIS_KOPIEREN, ZURUECKSETZEN, BEENDEN,
    /** "Begriff merken" (eigene-begriffe): nach einem gueltigen Scan, bei angewendeten Begriffen. */
    BEGRIFF_MERKEN,
    /** "Eigene Begriffe verwalten" (eigene-begriffe): bei angewendeten Begriffen, solange kein Scan laeuft. */
    BEGRIFFE_VERWALTEN,
    /** "Datei öffnen …" (datei-import-stufe1): solange kein Scan und keine Dateiarbeit läuft. */
    DATEI_OEFFNEN,
    /** "Datei speichern …" (datei-import-stufe1): nur im Dateimodus nach einem gültigen Scan. */
    DATEI_SPEICHERN,
    /** "Datei zurückübersetzen …" (datei-import-stufe1): nur mit eingefrorener Zuordnung mit Platzhalter. */
    DATEI_ZURUECKUEBERSETZEN
}
