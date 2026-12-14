/**
 * PDF-Dateien lesen (datei-import-pdf). Dieses Paket enthaelt in T-3 nur die Vorpruefung ohne Bibliothek
 * (D-14, D-15): Lexer, Entpacker mit hartem Zaehler, Frist und die Pruefung selbst. Der Leser mit PDFBox folgt in
 * T-4; die Fassade {@code Dateien} bleibt in T-3 unveraendert, {@code .pdf} wird weiter mit M-1 abgelehnt.
 * Nichts in diesem Paket traegt Dateiinhalt in eine Meldung: Ablehnungen sind {@code DateiAbgelehnt} mit einem
 * Aufzaehlungswert.
 */
package de.skillshield.io.pdf;
