/**
 * Profilpruefung: liest den Inhalt einer Profildatei (Bytes), prueft ihn streng und liefert einen
 * {@link de.skillshield.core.profil.ProfilZustand}. Dieses Paket greift nicht auf Dateien zu; die Datei liest in
 * einem spaeteren Schritt genau eine Klasse des Moduls {@code skillshield-io}, der Kern bekommt nur die Bytes.
 *
 * <h2>Aufbau der Datei (D-3)</h2>
 * Kodierung UTF-8, streng geprueft (D-8). Ein Byte-Order-Mark am Dateianfang wird ignoriert. Zeilenende LF oder
 * CR LF; ein CR unmittelbar am Dateiende ohne LF gilt als Zeilenende, jedes andere einzelne CR ist ein Fehler.
 * Eine Zeile ist leer (nur Leerzeichen und Tabulator), ein Kommentar (erstes
 * Zeichen nach dem Leerraum ist {@code #}), ein Abschnittskopf {@code [TYPNAME]} oder ein Eintrag
 * {@code schluessel = wert}; der Wert beginnt hinter dem ersten {@code =}, Leerraum um Schluessel und Wert wird
 * ignoriert. Kommentare am Zeilenende gibt es nicht (G-13). Der Kopf vor dem ersten Abschnitt besteht aus
 * {@code profil-version = 1} und {@code profil-name = ...} (1 bis 60 Zeichen aus Buchstaben, Ziffern, Leerzeichen,
 * Bindestrich), je genau einmal. Eine Datei darf nur aus dem Kopf bestehen.
 *
 * <h2>Arten (D-4, D-5)</h2>
 * {@code wort} (3 bis 128 Zeichen), {@code praefix} (2 bis 128 Zeichen) und {@code muster} (hoechstens 128 Zeichen,
 * mindestens zwei feste Zeichen, hoechstens drei {@code *}); {@code *} steht fuer ein oder mehr Wortzeichen,
 * {@code ?} fuer genau ein Wortzeichen, {@code #} fuer genau eine ASCII-Ziffer. Ein Eintrag besteht nur aus
 * Wortzeichen (Buchstaben, Ziffern, {@code _}, {@code -}, kombinierende Zeichen) und im Muster zusaetzlich aus den
 * drei Platzhaltern. Ein Eintrag, der nie treffen kann (Anfang mit {@code -}, bei {@code wort} und {@code muster}
 * auch Ende mit {@code -}), ist ungueltig. Die Art {@code domaene} ist in dieser Version reserviert und ein Fehler.
 * Es gibt nur diese drei Arten und keine regulaeren Ausdruecke (G-1), Eintraege mit Leerzeichen sind nicht moeglich
 * (G-2).
 *
 * <h2>Optionen (D-6)</h2>
 * Je Abschnitt hoechstens einmal: {@code stufe} ({@code sicher}, {@code wahrscheinlich}, {@code fraglich}),
 * {@code kontext} (1 bis 64 Zeichen je Wort), {@code schreibweise} ({@code genau}, {@code egal}, {@code gross}),
 * {@code ausser} (1 bis 128 Zeichen je Wort) und {@code anzeige} (1 bis 40 Zeichen aus Buchstaben, Ziffern,
 * Leerzeichen, Bindestrich).
 *
 * <h2>Abschnitte und Typnamen (D-7)</h2>
 * Format {@code [A-Z][A-Z0-9]{0,31}}, kein Unterstrich. Die eingebauten Typen und {@code TEXT} sind verboten, jeder
 * Typname hoechstens einmal, jeder Abschnitt braucht mindestens eine Art.
 *
 * <h2>Obergrenzen (D-8)</h2>
 * Hoechstens 262 144 Byte, 512 Zeichen je Zeile (ohne Zeilenende, gezaehlt in Codepoints), 2 000 Eintraege (Zeilen
 * mit einer Art). Doppelte Eintraege (gleiche Art, gleicher Wert, Gross-/Kleinschreibung gleichgueltig) sind ein
 * Fehler.
 *
 * <h2>Fehler und Zustaende (D-9, D-10)</h2>
 * Ein Fehler irgendwo lehnt die ganze Datei ab (ganz oder gar nichts). Gemeldet werden hoechstens 10 Fehler, nach
 * Zeilennummer aufsteigend, je als Zeilennummer und {@link de.skillshield.core.profil.Fehlerart} (Dateifehler mit
 * Zeilennummer 0), dazu der Hinweis auf weitere Fehler. Eine Meldung enthaelt nie Zeileninhalt, Typnamen, Woerter
 * oder Muster der Datei (D-14). Ein einziger Fehler sperrt den Scan, auch in einem unwichtigen Abschnitt (G-14).
 * Zustaende: kein Profil, geladen, fehlerhaft.
 *
 * <h2>Bekannte Grenzen dieses Pakets</h2>
 * G-1 nur die Arten Wort, Praefix, Muster; G-2 nur ganze Einzelwoerter; G-13 keine Kommentare am Zeilenende;
 * G-14 jeder Fehler sperrt den Scan. Zu jeder Grenze gibt es in {@code ProfilLeserFormatTest} einen Test
 * {@code bekannteGrenze...}. Die Grenzen G-3 bis G-12 betreffen Erkenner, Oberflaeche und Lesestelle und stehen in
 * deren Beschreibung.
 *
 * <h2>Stand</h2>
 * Dieses Paket prueft die Datei, fuehrt die Abschnitte und baut daraus den
 * {@link de.skillshield.core.profil.ProfilErkenner} fuer die Arten Wort und Praefix mit allen Optionen
 * ({@link de.skillshield.core.profil.ProfilZustand#erkenner()}, nur im Zustand geladen). Bekannte Grenzen G-3, G-4,
 * G-5, G-6, G-11 und G-15 stehen im Javadoc des Erkenners. Muster-Eintraege eines gueltigen Profils werden in diesem
 * Stand weder gebaut noch ausgewertet (Vermerk entfaellt mit dem Task fuer Muster).
 */
package de.skillshield.core.profil;
