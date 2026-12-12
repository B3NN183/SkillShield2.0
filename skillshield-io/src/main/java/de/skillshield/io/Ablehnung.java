package de.skillshield.io;

/**
 * Die Gruende, aus denen eine Datei abgelehnt wird (datei-import-stufe1, D-13, D-27): genau die Meldungen M-1 bis
 * M-18, in dieser Reihenfolge. Der Wert traegt nie Inhalt, Namen oder Pfade; den deutschen Text baut die Oberflaeche
 * aus dem Wert (Teil von T-3).
 */
public enum Ablehnung {
    /** M-1: Format nicht unterstuetzt (nur die Endung zaehlt). */
    FORMAT,
    /** M-2: Datei nicht gelesen (keine normale Datei, nicht vorhanden, kein Zugriff, waehrend des Lesens geaendert). */
    NICHT_LESBAR,
    /** M-3: Datei leer oder ohne Text. */
    KEIN_TEXT,
    /** M-4: Datei zu gross (vor dem Dekodieren). */
    ZU_GROSS,
    /** M-5: Text zu lang (mehr als 1.000.000 Zeichen). */
    ZU_LANG,
    /** M-6: Zeichensatz nicht unterstuetzt oder keine Textdatei. */
    ZEICHENSATZ,
    /** M-7: kein gueltiges Dokument. */
    UNGUELTIG,
    /** M-8: passwortgeschuetzt, verschluesselt oder altes Format. */
    GESCHUETZT,
    /** M-9: enthaelt Makros. */
    MAKROS,
    /** M-10: Archivgrenzen ueberschritten. */
    ARCHIVGRENZEN,
    /** M-11: unzulaessiger Archivaufbau. */
    ARCHIVAUFBAU,
    /** M-12: XML unzulaessig. */
    XML,
    /** M-13: nicht gepruefter Inhalt (mit Teilart). */
    NICHT_GEPRUEFT,
    /** M-14: Fund an nicht ersetzbarer Stelle (mit Zahl). */
    RESTFUND,
    /** M-15: Fund oder Markierung ueber mehrere Einheiten oder ueber eine Trennstelle (mit Zahl). */
    NICHT_ERSETZBAR,
    /** M-16: Ziel nicht zulaessig. */
    ZIEL,
    /** M-17: Datei nicht gespeichert. */
    NICHT_GESPEICHERT,
    /** M-18: Zeichen im Zielzeichensatz oder in XML nicht darstellbar (nur Rueckuebersetzung). */
    NICHT_DARSTELLBAR;

    /** Die Nummer der Meldung: 1 fuer M-1 bis 18 fuer M-18. */
    public int nummer() {
        return ordinal() + 1;
    }
}
