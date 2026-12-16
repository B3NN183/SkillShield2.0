package de.skillshield.io;

/**
 * Die Gruende, aus denen eine Datei abgelehnt wird (datei-import-stufe1, D-13, D-27): die Meldungen M-1 bis M-18
 * der Stufe 1, M-19 bis M-22 der PDF-Stufe (datei-import-pdf D-21) und M-23 bis M-27 der Bilder
 * (datei-import-screenshots D-26), in dieser Reihenfolge. Der Wert traegt nie
 * Inhalt, Namen oder Pfade; den deutschen Text baut die Oberflaeche aus dem Wert (Teil von T-3). Welche Inhalte zu
 * M-13 und M-14 fuehren, steht in D-7 und D-8; die Grenzen dazu sind
 * G-1, G-10, G-19, G-34, G-35, G-42, G-45 bis G-49 (abgelehnt) und G-36 bis G-38, G-40, G-41, G-43, G-46, G-50, G-51
 * (Restsuche).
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
    NICHT_DARSTELLBAR,
    /** M-19 (datei-import-pdf): Seiten ohne Text, gescannt oder nur Bild (mit Zahl der Seiten). */
    SEITEN_OHNE_TEXT,
    /** M-20 (datei-import-pdf): Text nicht lesbar, Schrift ohne Zuordnung (mit Zahl der Seiten). */
    TEXT_UNLESBAR,
    /** M-21 (datei-import-pdf): Bearbeitung zu aufwendig (Zeit oder Speicher ueberschritten). */
    ZU_AUFWENDIG,
    /** M-22 (datei-import-pdf): eine PDF-Datei kann nicht zurueckuebersetzt werden. */
    PDF_NICHT_ZURUECK,
    /** M-23 (datei-import-screenshots): Bildmasse nicht zulaessig (zu klein oder zu gross, Pixelzahl). */
    BILDMASSE,
    /** M-24 (datei-import-screenshots): Texterkennung nicht verfuegbar (Programm oder Programmbibliothek). */
    TEXTERKENNUNG_FEHLT,
    /** M-25 (datei-import-screenshots): Sprachmodell fehlt oder ist beschaedigt (mit Zahl: 1 deu, 2 eng, 3 beide). */
    SPRACHMODELL_FEHLT,
    /** M-26 (datei-import-screenshots): Text nicht sicher lesbar (Zahl: unsichere Woerter, gesamt: alle Woerter). */
    NICHT_SICHER_LESBAR,
    /** M-27 (datei-import-screenshots): Texterkennung fehlgeschlagen (Fehler in der Erkennung). */
    TEXTERKENNUNG_FEHLER;

    /** Die Nummer der Meldung: 1 fuer M-1 bis 27 fuer M-27. */
    public int nummer() {
        return ordinal() + 1;
    }
}
