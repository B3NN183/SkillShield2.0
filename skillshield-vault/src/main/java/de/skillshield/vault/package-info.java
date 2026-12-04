/**
 * Tresor: verschluesselte Ablage benannter Eintraege je Benutzer, entsperrt mit einem Master-Passwort
 * (Feature tresor-grundlage). Das Modul rechnet nur: Dateiformat, Schluesselableitung, Verschluesselung, Eintraege
 * (Passwortregeln und Zustaende im {@code Tresor}); es oeffnet keine Datei und braucht ausser dem JDK nichts. Es
 * darf nur von skillshield-core abhaengen und importiert im Produktivcode nichts daraus.
 *
 * <p><b>Entscheidungen der Anforderung.</b> D-1 eine Datei {@code skillshield-tresor.bin} je Benutzer (Ort: spaeter
 * skillshield-io); D-2 nur JDK: AES-256-GCM mit 128-Bit-Tag, PBKDF2WithHmacSHA256, 256 Bit, 1 000 000 Iterationen
 * (Nachtrag zu T-1: statt 600 000), Salt 16 Byte aus SecureRandom; D-3 Aufbau der Datei mit allen Kopfangaben als
 * zugehoerige Daten, Schluessel und Passwort nie in oder neben der Datei; D-4 zuerst die Struktur, dann die
 * Ableitung, nur zwei Ausgaenge ("nicht lesbar", "Passwort falsch oder Tresordatei veraendert"); D-5 Passwort 12 bis
 * 128 Zeichen, vor der Ableitung in NFC; D-6 Eintraege aus Namen und Bytes, der Tresor kennt keine Inhaltsarten;
 * D-7 hoechstens 1 MiB Klartext, 16 Eintraege, Datei hoechstens 1 MiB plus 1 KiB; D-8 bis D-10 und D-12 (Zustaende,
 * Lesen vor Schreiben, Aendern, Zuruecksetzen) in {@code Tresor}, die Regeln aus D-5 in {@code Passwortregel}; D-11
 * Passwort nur als Zeichenfeld, Felder und Schluesselbytes werden ueberschrieben, soweit im JDK moeglich. Die Datei
 * bekommt der {@code Tresor} von aussen ({@code Tresor.Leser}, {@code Tresor.Schreiber}); D-9 (atomares Schreiben)
 * ist Sache von skillshield-io.
 *
 * <p><b>Dateiformat Version 1</b> (Byte fuer Byte in {@code TresorFormat}): Kennung
 * {@code SKSHTRES}, Version, Verfahren, Iterationszahl (100 000 bis 1 000 000), Salt, Nonce, Chiffratlaenge, dann
 * Chiffretext mit Tag; der ganze 47-Byte-Kopf ist AAD. Der Klartext (Aufbau in
 * {@code Eintraege}): Zahl der Eintraege, je Eintrag Namenslaenge, Name, Datenlaenge, Daten,
 * nach Name aufsteigend. Eine unabhaengige Pruefung ist damit allein mit den JDK-Klassen moeglich (AK-16, AK-38).
 *
 * <p><b>Bekannte Grenzen</b> (Anforderung G-1 bis G-12, G-14): G-1 PBKDF2 ist nicht speicherhart (Test
 * {@code bekannteGrenze_g1} in {@code TresorFormatTest}); G-2 Schluessel und Inhalt stehen im Speicher, das JDK
 * loescht Kopien nicht garantiert; gelesene Eintragsdaten liegen als Klartext-Kopien in {@code Lesung} und beim
 * Aufrufer, bis sie ueberschrieben werden; G-3 kein Wortlistenschutz; G-4 vergessenes Passwort bedeutet
 * verlorenen Inhalt;
 * G-5 die Datei ist als Tresor erkennbar (Test {@code bekannteGrenze_g5} in {@code TresorFormatTest}); G-6 eine Kopie
 * der Datei erlaubt Raten ohne Grenze; G-7 keine Sperre bei Fehlversuchen; G-8 aelterer Stand wird nicht erkannt;
 * G-9 zwei Programme koennen sich ueberschreiben; G-10 keine Sperre nach Zeit; G-11 Iterationszahl wird nicht
 * automatisch erhoeht; G-12 je Benutzer und Rechner; G-14 enthaelt ein Passwort ein Zeichen ab U+0300 (kombinierende
 * Zeichen, aber auch zum Beispiel das Euro-Zeichen, griechische oder kyrillische Buchstaben, Emoji), entstehen je
 * Angleichen an NFC bis zu zwei nicht loeschbare String-Kopien des Passworts bis zur Speicherbereinigung, insgesamt
 * gegebenenfalls mehr (zum Beispiel, wenn die Wiederholung in anderer Normalform kommt);
 * Passwoerter nur aus Zeichen unter U+0300 (ASCII, deutsche Umlaute und scharfes S als Einzelzeichen, uebliche
 * westeuropaeische Buchstaben) sind nicht betroffen. Die Tests zu G-2, G-3, G-4, G-7 bis G-11 und G-14
 * ({@code bekannteGrenze_gN_...}) stehen in {@code TresorGrenzenTest}; G-6 und G-12 folgen mit der Datei
 * (skillshield-io).
 */
package de.skillshield.vault;
