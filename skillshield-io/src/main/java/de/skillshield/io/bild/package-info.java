/**
 * Bilddateien (PNG, JPEG) lesen (datei-import-screenshots, D-19). Die Vorpruefung ohne Bibliothek (D-20) prueft Kopf,
 * Masse vor jedem Pixel, Bloecke und Abschnitte, Pruefsummen, Varianten und das Zaehlen beim Entpacken und baut die
 * Kernbytes, eine Kopie nur mit den Teilen, die das Dekodieren braucht; Metadaten, Textbloecke, Vorschaubilder,
 * Animationen und Bytes nach dem Bildende gelangen nie weiter. Danach folgen Dekodieren mit dem JDK, Graustufen und
 * die Texterkennung ueber die Schnittstelle {@code de.skillshield.io.Texterkennung}. Die Fassade {@code BildDatei}
 * fuehrt alles in einem Faden mit Frist aus, {@code BildBereinigung} und {@code BildEinordnung} bereinigen den Text
 * und bilden den Bericht (T-9); die Fassade {@code Dateien} bleibt bis T-10 unveraendert.
 * Nichts in diesem Paket traegt Dateiinhalt in eine Meldung: Ablehnungen sind {@code DateiAbgelehnt} mit einem
 * Aufzaehlungswert.
 */
package de.skillshield.io.bild;
