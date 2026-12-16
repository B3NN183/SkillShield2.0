/**
 * Bilddateien (PNG, JPEG) lesen (datei-import-screenshots, D-19). Dieses Paket enthaelt in T-6 nur die Vorpruefung
 * ohne Bibliothek (D-20): Kopf, Masse vor jedem Pixel, Bloecke und Abschnitte, Pruefsummen, Varianten und das Zaehlen
 * beim Entpacken. Sie baut die Kernbytes, eine Kopie nur mit den Teilen, die das Dekodieren braucht; Metadaten,
 * Textbloecke, Vorschaubilder, Animationen und Bytes nach dem Bildende gelangen nie weiter. Dekodieren, Graustufen,
 * Texterkennung und die Fassade folgen in spaeteren Tasks; die Fassade {@code Dateien} bleibt unveraendert.
 * Nichts in diesem Paket traegt Dateiinhalt in eine Meldung: Ablehnungen sind {@code DateiAbgelehnt} mit einem
 * Aufzaehlungswert.
 */
package de.skillshield.io.bild;
