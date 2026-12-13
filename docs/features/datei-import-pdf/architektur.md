# Architektur: Datei-Import, Stufe 2: PDF-Dateien (`datei-import-pdf`)

Status: Entwurf zur Freigabe, 13.12.2026. Grundlage: `anforderung.md` (AK-1 bis AK-70, D-1 bis D-13, M-19 bis M-22,
G-52 bis G-70, OF-1 bis OF-8, S-1 bis S-6). Bezugsstand: Commit `ae148c1`. Die Entscheidungen hier zählen ab D-14
weiter, neue Grenzen ab G-71. **(V-n)** = Vermutung über die Bibliothek oder den Bestand, die ich nicht aus Quelltext
oder Messung belegen kann; T-1 misst sie am echten JAR, bevor Produktcode entsteht (Kap. 13). Einzige neue Bibliothek:
Apache PDFBox mit ihren zwingenden Abhängigkeiten (Freigabe des Nutzers vom 11.12.2026). Kein neues Build-Plugin.

## 1. Lösungsansatz

Eine PDF-Datei geht denselben Weg wie eine Textdatei der Stufe 1 (eine Einheit, D-2), mit einem anderen Leser davor.
Die Bytes kommen aus der vorhandenen Lesestelle. Danach prüft eine **eigene Vorprüfung ohne Bibliothek** den Aufbau
der Datei streng (Kopf, Ende, Querverweise, Verschlüsselung, externe Ströme) und entpackt jeden Strom, den die
Bibliothek später entpacken könnte, mit einem eigenen Zähler (16 MiB je Strom, 32 MiB gesamt). Erst eine Datei, die
diese Prüfung besteht, bekommt PDFBox zu sehen, und zwar **nur als Bytes** und **nur in einer Klasse** (`PdfLeser`).
PDFBox liest streng (ohne Reparatur) und führt nur zwei eigene Durchgänge über die Seiten aus: einen Text-Durchgang
(Unterklasse des Text-Extraktors) und einen Zeichen-Durchgang (zählt Bilder, Zeichnungen und Bildfläche, ohne ein Bild
zu entpacken). Der gelesene Text wird nach D-4 bereinigt, die Seiten werden mit einer Leerzeile verbunden, und der Text
geht wie eingefügter Text an die `Sitzung`. Gespeichert wird genau Bereich 3 als `.txt` in UTF-8 ohne Kennung; die
Rückübersetzung ist die vorhandene für Textdateien. Das Lesen läuft in einem eigenen Arbeitsfaden mit Frist (60 s);
Protokollausgabe der Bibliothek ist abgeschaltet, Systemschriften werden nie gesucht.

```
Oberfläche (ui)                       skillshield-io                                             Datei
Datei öffnen --Pfad--> Dateien.laden(Dateiquelle .pdf)
                         -> AnwenderdateiLesestelle.lesen (<= 10 MiB + 1 Byte)          <-- Quelle (nur lesen)
                         -> pdf.PdfDatei.lesen(bytes)   [Arbeitsfaden, Frist 60 s]
                              1. PdfVorpruefung (PdfLexer, PdfEntpacker; ohne Bibliothek)
                              2. PdfLeser (einzige Klasse mit PDFBox; nur byte[])
                                   Text-Durchgang, Zeichen-Durchgang, Zählen
                              3. PdfBereinigung (D-4, D-5), Seiten verbinden, Einordnung
                       <- GeladeneDatei (Text, Dateibericht mit PDF-Zahlen)  -- Bytes überschrieben
Sitzung: Scan, Tabelle, Auswahl, Bereich 3 (unverändert wie bei .txt)
Datei speichern --> Rückfrage (D-11) --> Dateien.pseudonymisiert -> UTF-8 (Bereich 3)
                         -> AnwenderdateiSchreibstelle (Ziel .txt)                       --> Ziel .txt
Datei zurückübersetzen: .txt wie Stufe 1; .pdf -> M-22
```

## 2. Ist-Stand (gelesen)

- `Dateiformat` hat sechs Werte; `istText()` trennt Text und Office. Dieselbe Abfrage steuert `Dateien.laden`
  (Grenze, Zweig), `Dateibedienung.officeModus()` (`!istText()`) und `Texte.dateibericht` (Zeile „Eigenschaften“).
  Ein neuer Wert `PDF` mit `istText() == false` würde ohne Änderung als Office behandelt (Einheiten-Umschlag aus,
  weil `auszug == null`, aber `markierungBereich` kürzt Zeilenumbrüche). Darum bekommt `Dateiformat` `istOffice()`.
- `Ablehnung` hat M-1 bis M-18 in Reihenfolge, `nummer() = ordinal() + 1`; `Teilart` hat 7 Werte. `DateiAbgelehnt`
  trägt nur Wert, Teilart, Zahl. `Texte.ablehnung` baut die Texte; M-4 nennt „4 MiB bei Textdateien, 10 MiB bei Word-
  und Excel-Dateien“, M-10 „zu groß oder zu viele Teile“, M-16 nennt keine Endung, M-7 keinen Weg.
- `Dateien.zielPruefen` verlangt die Endung der Quelle (`format.endung()`); `Dateibedienung.vorschlag` hängt die
  Endung der Quelle an. `Sitzung.dateiZurueckuebersetzenAnfordern` lädt jede Quelle über `DateiAuftrag.uebersetzen`.
- `Textdatei` lehnt Dateien, die mit `%PDF-` beginnen, als M-6 ab (bleibt, AK-2).
- `DateiWaechterTest`: `java.util.zip` nur im Paket `office`, `Inflater` nur in `ZipLeser`/`ZipSchreiber`, kein
  regulärer Ausdruck in neuen Klassen, eine feste Liste der neuen Klassen. `LogikArchitekturTest`: ui-Logik darf aus io
  genau zwölf Typen importieren (darunter `Dateibericht`). `DateiauswahlWaechterTest`: verbietet in ui/app u. a.
  `de.skillshield.io.office|text|export`.
- Enforcer: Positivlisten (`exclude *` plus `includes`) nur in `skillshield-ui` und `skillshield-app`; io hat nur die
  Modulrichtung. `PomPluginlisteTest` friert die Plugin-Menge ein (`maven-jar-plugin`, `maven-shade-plugin` sind
  freigegeben). Shade nimmt bei gleichnamigen Einträgen den ersten; `StartbareJarIT` und `PaketInhaltIT` verlangen
  `META-INF/LICENSE` (FlatLaf) in der JAR, `PaketBauSchritt` kopiert sie als `Lizenz-FlatLaf.txt`. **(V-10)** Ob die
  PDFBox-JARs `META-INF/LICENSE` (ohne `.txt`) tragen, weiß ich nicht; dann würde die erste gewinnen und
  `Lizenz-FlatLaf.txt` enthielte still den falschen Text.
- `skillshield-vault` liefert bereits ein Test-JAR, das app benutzt; io hat keins (Stufe 1 arbeitete mit Kopien).
- Bestandstests, die `.pdf` als „Format nicht unterstützt“ benutzen: Kap. 11.
- `ZweiteJvm` startet eine zweite JVM mit umgelenktem `user.home`, `java.io.tmpdir` und Umgebung (Grundlage für AK-48).

## 3. Entscheidungen

- **D-14: Zwei Stufen, Bibliothek nur in einer Klasse.** Erst die eigene Vorprüfung (ohne PDFBox), dann PDFBox in
  `pdf/PdfLeser`. Begründung: Nach meinem Wissen (V-2) entpackt PDFBox Ströme ohne Größengrenze und zum Teil schon
  beim Laden (Querverweis- und Objektströme); AK-33 verlangt einen eigenen Zähler am Entpacken. Die Vorprüfung macht
  Grenzen, Verschlüsselung und Aufbau unabhängig vom Verhalten der Bibliothek nachweisbar.
- **D-15: Umfang der Vorprüfung (`PdfVorpruefung`, `PdfLexer`, `PdfEntpacker`).**
  1. Kopf an Byte 0: `%PDF-1.0` bis `%PDF-1.7` oder `%PDF-2.0`, danach Zeilenende (M-7). Am Ende: letztes `%%EOF`,
     danach nur Leerraum; davor `startxref` mit einer Zahl (M-7).
  2. **Verschlüsselung zuerst** (AK-18): Über `startxref` und die `/Prev`-Kette werden die Trailer- bzw.
     Querverweisstrom-Wörterbücher gelesen; ein Schlüssel `Encrypt` (Namen nach Auflösen von `#xx`) ergibt M-8, bevor
     ein Strom entpackt wird (verschlüsselte Ströme wären sonst „kaputtes Flate“ und M-7).
  3. **Gang über die oberste Ebene**, linear: erlaubt sind nur Leerraum, Kommentare, `n g obj … endobj` (ein Objekt,
     optional mit Strom), `xref`-Abschnitte (strenges 20-Byte-Format), `trailer << … >>`, `startxref n`, `%%EOF`.
     Alles andere ist M-7 (schützt gegen Mischdateien, AK-2). Der Lexer folgt ISO 32000-1 Kap. 7.2/7.3 (Leerraum,
     Trenner, Kommentar, Zahl, Name mit `#xx`, Zeichenfolge mit Klammern und Escapes, Hex-Zeichenfolge, Feld,
     Wörterbuch, `n g R`, `true`/`false`/`null`), Tiefe höchstens 100 (M-7), Objekte höchstens 100 000 (M-10).
  4. **Ströme:** `/Length` direkt: an Datenbeginn + Länge muss (nach Zeilenende) `endstream` stehen, sonst M-7. `/Length`
     als Verweis: das Ende wird über das nächste `endstream` gesucht und nach dem Gang gegen den Wert des verwiesenen
     Ganzzahl-Objekts geprüft (M-7 bei Abweichung). `/F`, `/FFilter`, `/FDecodeParms` (externer Strom): M-13
     „externe Verweise“. `/Filter`, `/Subtype`, `/Type` müssen direkt stehen (sonst M-7, G-72).
  5. **Filterregel (G-71):** Ein Strom ist **Bildstrom**, wenn `/Subtype /Image` oder der letzte Filter ein Bildfilter
     ist (`DCTDecode`, `JPXDecode`, `JBIG2Decode`, `CCITTFaxDecode`, Kurzformen); ein Strom mit `/Type /EmbeddedFile`
     ist **Anhang**. Bild- und Anhangsströme werden **nie entpackt und nie gezählt** (AK-36, AK-31); jeder Filter außer
     `Crypt` ist dort zulässig. Jeder andere Strom (Inhalt, Formular, Schrift, ToUnicode, Objekt-, Querverweisstrom,
     Metadaten, Farbprofil) darf nur keinen Filter oder genau `FlateDecode` (`Fl`) haben; sonst M-7. `Crypt`: M-8.
  6. **Entpacken mit Zähler:** Jeder Nicht-Bild-Strom mit `FlateDecode` wird mit `Inflater` entpackt (2-Byte-zlib-Kopf
     geprüft, Voreinstellungswörterbuch M-7, dann roher Deflate), Abbruch bei 16 MiB + 1 Byte je Strom bzw. 32 MiB + 1
     Byte gesamt (M-10). Gezählt wird die tatsächliche Ausgabe, nie eine Kopfangabe. Die entpackten Bytes werden nur für
     Objekt- und Querverweisströme behalten (danach verworfen).
  7. **Objektströme** (`/Type /ObjStm`): Kopf (`/N` Paare) und jedes enthaltene Objekt werden mit demselben Lexer
     gelesen (Tiefe, Syntax, keine Ströme darin).
  8. **Querverweise** (schließt eine Parser-Differenz zwischen Lexer und PDFBox): Jeder benutzte Eintrag einer
     `xref`-Tabelle und jeder Typ-1-Eintrag eines Querverweisstroms (PNG-Prädiktoren 10 bis 15 werden dafür selbst
     aufgelöst, TIFF-Prädiktor M-7) muss genau auf den Anfang eines im Gang gesehenen Objekts mit derselben Nummer
     zeigen; Typ-2-Einträge auf einen gesehenen Objektstrom mit gültigem Index; `startxref`, `/Prev` und `/XRefStm`
     auf einen gesehenen Abschnitt. Sonst M-7. `/Size` höchstens 100 000 (M-10). Damit kann PDFBox kein Objekt
     erreichen, das die Vorprüfung nicht gesehen, gezählt und entpackt hat.
- **D-16: Was PDFBox ausführen darf.** Laden streng (V-1) aus `byte[]` mit Speicher-Zwischenablage (V-5). Danach nur
  eigene Durchgänge auf Ebene der COS-Objekte oder eigener Unterklassen:
  - Seitenbaum, Lesezeichen, Namensbäume (`EmbeddedFiles`, `JavaScript`, `Dests`), Feldbaum: **eigene iterative
    Durchläufe** mit Besucht-Menge (Kreis M-7), Tiefe höchstens 50 (M-7), Seiten höchstens 200 (M-10); `/Count` wird
    nie benutzt (AK-34).
  - **Text-Durchgang:** Unterklasse von `PDFTextStripper`, `setSortByPosition(true)`, Zeilentrenner `\n`, Erfassung je
    Seite über die Seiten-Haken (V-9). Der Operator `Do` ist ersetzt: nur Formular-XObjekte werden (über das
    COS-Wörterbuch, ohne ein Bildobjekt zu bauen) betreten, mit eigenem Formular-Stapel (Kreis oder Tiefe > 20: M-7);
    Farboperatoren (`CS cs SC SCN sc scn G g RG rg K k`) werden übersprungen (keine Farbprofile, V-3). Jede Glyphe
    ohne gültige Unicode-Zuordnung wird nicht weitergegeben, sondern gezählt (D-19, V-8).
  - **Zeichen-Durchgang:** Unterklasse von `PDFStreamEngine` mit Positivliste der Operatoren: `q Q cm` (Lage),
    Pfad- und Malbefehle `m l c v y h re S s f F f* B B* b b* n W W*`, `sh`, `Tj TJ ' "`, `Do`, `BI` (alle nur
    „Zeichenvorgang gesehen“), `Do`/`BI` für Bilder: Zählung und Fläche aus der aktuellen Lage, **ohne** Bild-Objekt,
    ohne Entpacken. Alle anderen Operatoren sind ohne Wirkung.
  - Anmerkungen, AcroForm (ohne „Fixups“, V-16), optionale Inhalte, Katalog: nur Lesen von COS-Schlüsseln zum Zählen.
    `/XFA` im AcroForm: M-13 „Formulare (XFA)“. JavaScript „vorhanden“: Gang über alle Objekte der Querverweise (flach,
    keine Rekursion), ein Wörterbuch mit `/S /JavaScript` oder Schlüssel `/JS` genügt.
  - Nie aufgerufen (Wächter, Kap. 9): Speichern, Darstellen, Drucken, XFA-Auswertung, FDF/XFDF, Anhangsinhalt, Bild
    dekodieren, Entschlüsseln, Laden über Datei oder Pfad.
- **D-17: Zeit und Faden.** `PdfDatei` führt Vorprüfung und Lesen in **einem** eigenen Daemon-Faden aus und wartet
  höchstens bis zur Frist (60 s ab Beginn) plus 2 s. Die Frist wird kooperativ geprüft: in jeder Schleife der
  Vorprüfung, bei jedem Operator beider Durchgänge, je Seite, je Knoten der eigenen Durchläufe (M-21). Kehrt der Faden
  trotzdem nicht zurück (Bibliothek hängt intern), meldet `PdfDatei` M-21 und merkt den Faden; solange er lebt, wird
  jede weitere PDF-Datei sofort mit M-21 abgelehnt (keine Stapelung, G-75). Im Faden: `OutOfMemoryError` M-21,
  `StackOverflowError` M-7, jede andere Ausnahme M-7; nie mit Text oder Ursache. Keine Abbruchtaste (G-63).
- **D-18: Text bilden.** Je Seite der Text in Leserichtung der Bibliothek; Zeilen bleiben (D-5). Leere Zeilen am Anfang
  und Ende einer Seite entfallen (G-78); Seiten ohne Text entfallen; zwischen zwei Seiten steht genau eine Leerzeile
  (AK-9). Die Bereinigung D-4 ist zeichenweise; ihre Längenregel (`PdfBereinigung.laenge(codepoint)`) zählt schon im
  Text-Durchgang mit, so dass beim 1 000 001. bereinigten Zeichen abgebrochen wird (M-5, D-6 „nie mehr als Grenze plus
  ein Zeichen“). `\r\n` und einzelnes `\r` werden `\n`.
- **D-19: Lesbarkeit, Leere und Bildfläche (präzisiert AK-17, AK-19 bis AK-23).**
  - *Unlesbare Glyphe:* keine Unicode-Zuordnung (leer), oder die Zuordnung besteht nur aus U+FFFD, U+FFFE, U+FFFF oder
    Zeichen des privaten Bereichs (U+E000–U+F8FF, Ebenen 15 und 16). Sie wird entfernt und gezählt (G-77).
  - *Seite mit Text:* mindestens ein lesbares Nicht-Leerraum-Zeichen. *Unlesbare Seite:* unlesbar × 10 > (lesbar
    Nicht-Leerraum + unlesbar) → M-20 mit Zahl der Seiten.
  - *Leere Seite:* keine Glyphe (lesbar oder nicht), kein Zeichenvorgang (D-16), keine Anmerkung. *Seite ohne Text, nicht
    leer* (auch nur ein unsichtbarer Rahmen, eine Anmerkung oder ein `Tj` aus Leerzeichen): M-19 mit Zahl (G-66).
  - *Seitenfüllendes Bild:* ein einzelner Bildaufruf, dessen Fläche |a·d − b·c| der Lage-Matrix mindestens die Hälfte
    der Fläche der CropBox (sonst MediaBox) ist; nicht beschnitten (G-76).
  - Reihenfolge: M-19 vor M-20; danach alle Seiten leer: M-3.
- **D-20: Zählregeln des Berichts (AK-7, AK-27).** Bilder = Bildaufrufe (`Do` mit Bild, `BI`) auf allen Seiten, auch in
  Formularen. Links = Anmerkungen `/Link`. Kommentare und Anmerkungen = alle Anmerkungen außer `Link`, `Widget`,
  `Popup`, `FileAttachment`. Formularfelder = Endknoten des Feldbaums; ausgefüllt = `/V` vorhanden und nicht leer.
  Anhänge = Einträge des Namensbaums `EmbeddedFiles` plus `FileAttachment`-Anmerkungen. Ebenen = Länge von
  `/OCProperties /OCGs`. Lesezeichen = Knoten der Gliederung. Aufgelöste Zeichen = D-4 (1) und (2); entfernte Zeichen =
  D-4 (3) und (4); unlesbare Zeichen getrennt (D-19). Zeilen mit Trennstrich = Zeilen, die **vor** der Bereinigung auf
  `-`, U+2010, U+2011 oder U+00AD nach Buchstabe oder Ziffer enden (der weiche Trennstrich am Zeilenende ist genau die
  automatische Silbentrennung und wird sonst durch D-4 unsichtbar).
- **D-21: Meldungen.** `Ablehnung` bekommt am Ende `SEITEN_OHNE_TEXT` (M-19), `TEXT_UNLESBAR` (M-20), `ZU_AUFWENDIG`
  (M-21), `PDF_NICHT_ZURUECK` (M-22); `Teilart` bekommt `FORMULARE_XFA`. Die Texte der Stufe 1 bleiben für die
  Stufe-1-Fälle wortgleich (AK-58): `Texte.ablehnung(DateiAbgelehnt)` ändert sich nur in der Endungsliste von M-1.
  Neu ist `Texte.ablehnung(DateiAbgelehnt, Dateiformat quelle)`: Für die Quelle PDF gibt es eigene Fassungen von
  **M-4** („Die PDF-Datei ist zu groß (höchstens 10 MiB). Längere Dokumente bitte vorher teilen.“), **M-7** (Stufe-1-Text
  plus Weg „neu erzeugen: Als PDF speichern oder Drucken als PDF“), **M-10** („zu viele Seiten oder zu große Inhalte
  (höchstens 200 Seiten …)“) und **M-16** (Stufe-1-Text plus „Bei PDF-Dateien wird als Textdatei (.txt) gespeichert.“).
  Wortlaut im Einzelnen: engineer, Stichworte: Anforderung „Meldungen“.
- **D-22: Ausgabe und Rückübersetzung.** `Dateiformat.ausgabe()` (PDF → TXT, sonst das Format selbst) bestimmt
  Endung des Ziels, Vorschlag (`pseudonymisiert.txt`) und Filter des Speichern-Dialogs. `Dateien.pseudonymisiert` gibt
  für PDF genau Bereich 3 in UTF-8 ohne Kennung aus (`Textdatei.kodieren(…, UTF8)`). Eine `.pdf` als Quelle der
  Rückübersetzung lehnt die `Sitzung` mit M-22 ab, **bevor** ein Auftrag entsteht (AK-43: nichts geladen, Zustand
  bleibt); `Dateien.zurueckuebersetzt` lehnt eine geladene PDF zusätzlich mit M-22 ab (zweite Sicherung).
- **D-23: Protokoll, Schriften, Zwischenablage der Bibliothek.** Im statischen Initialisierer von `PdfLeser` (vor der
  ersten PDFBox-Klasse): JUL-Logger `org.apache.pdfbox`, `org.apache.fontbox`, `org.apache.commons.logging` auf
  `Level.OFF`, ohne Eltern-Handler, mit starker Referenz (V-3); Schriftzuordnung der Bibliothek auf einen Anbieter ohne
  Systemschriften gesetzt, so dass nur die eingebaute Ersatzschrift aus der JAR benutzt wird (V-4); Laden nur aus
  `byte[]` mit reiner Speicher-Zwischenablage (V-5). Keine Systemeigenschaft wird gesetzt, solange V-3/V-4 ohne sie
  auskommen.
- **D-24: Prüf-PDFs ohne Bibliothek, io-Test-JAR.** Alle Prüf-PDFs baut `PdfBaukasten` (io-Testbaum) aus Bytes nach
  ISO 32000-1 (mehr als die 15 aus AK-65). io bekommt ein Test-JAR (vorhandenes `maven-jar-plugin`, Ziel `test-jar`,
  wie in vault); ui und app nutzen es im Test-Scope. Begründung: eine Quelle statt Kopien wie in Stufe 1; die
  pom-Dateien ändern sich wegen PDFBox ohnehin.
- **D-25: Lizenztexte in der JAR unter eigenen Namen.** `META-INF/LICENSE` der startbaren JAR bleibt die von FlatLaf
  (byte-gleich wie heute). Lizenz- und NOTICE-Texte der vier neuen JARs stehen vollständig unter
  `META-INF/lizenzen/pdfbox/…` und `META-INF/lizenzen/commons-logging/…`; die Originaleinträge der vier JARs werden im
  Shade-Filter ausgeschlossen, die Kopien kommen über den `IncludeResourceTransformer` des vorhandenen Shade-Plugins aus
  `skillshield-app/src/main/lizenzen/` (in T-1 aus den JARs kopiert, ein Test vergleicht sie byte-gleich mit den
  Einträgen der JARs). Der Auslieferungsordner behält zehn Dateien (AK-67). Ausweichweg, falls T-1 zeigt, dass keine
  Namen kollidieren: Filter und Kopien entfallen, nur der Test bleibt.

## 4. Antworten auf die Fragen an den architect

**OF-1 (Machbarkeit je Kriterium, D-12).** Wo PDFBox nicht sicher trägt, übernimmt eine eigene Prüfung oder eine
strengere Ablehnung:

| Eigenschaft | Lösung | Abhängig von PDFBox? | Ersatzregel nach D-12, falls V widerlegt |
|---|---|---|---|
| strenges Lesen ohne Reparatur (AK-25) | Vorprüfung D-15 (Ende, Querverweise, Längen) **und** nicht-nachsichtiges Laden | nur zusätzlich (V-1) | keine nötig: die Vorprüfung allein erzwingt AK-25 |
| nur Bytes statt Pfad (AK-47) | `Loader.loadPDF(byte[])` bzw. `RandomAccessReadBuffer(byte[])`, Wächter | V-5 (Zwischenablage) | Speicher-Zwischenablage ausdrücklich übergeben |
| Bilder zählen ohne Entpacken (AK-36) | eigene `Do`/`BI`-Operatoren, Vorprüfung entpackt keine Bildströme | V-2, V-3 (Operator ersetzbar) | Bildströme werden in der Vorprüfung mitgezählt (M-10 bei großen Bildern); AK-36 dann nur „Maße groß, Strom klein“ |
| leere Seite / Bild- oder Zeichnungsseite (AK-19 bis AK-21) | Zeichen-Durchgang D-16, Regel D-19 | V-3 | jede Seite ohne Text ist M-19 (D-12, Beispiel der Anforderung) |
| Fläche eines Bildes (AK-23) | Lage-Matrix im Zeichen-Durchgang | V-3 | jedes Bild auf einer Seite gilt als seitenfüllend (mehr Rückfragen) |
| unsichtbarer, weißer, verdeckter, winziger Text; ausgeschaltete Ebene (AK-12) | Text-Extraktor prüft weder Farbe noch Darstellungsart (V-6) | V-6 | weiß/unsichtbar/winzig/verdeckt: muss gelingen, sonst Stopp; außerhalb des Rands, Ebene, gedrehte Seite: Grenze mit Test (D-12 erlaubt, das Fehlende steht nirgends) |
| Zählen von Kommentaren, Feldern, Anhängen, Ebenen, Lesezeichen (AK-27) | COS-Schlüssel, eigene Durchläufe | nein (nur COS-Zugriff) | – |
| Verschlüsselung jeder Art ohne Entschlüsselungsteil (AK-18) | Vorprüfung D-15.2 (`Encrypt`), `Crypt`-Filter; danach `isEncrypted()` | nein | – |
| XFA (AK-24) | Schlüssel `/XFA` im AcroForm-Wörterbuch (COS, ohne Fixups) | V-16 | AcroForm über den Katalog als COS-Wörterbuch lesen |

**OF-2 (Spuren und Protokoll).** (V-4) Nach meinem Wissen legt PDFBox beim ersten Bedarf an einer nicht eingebetteten
Schrift über `FontMappers` einen Suchlauf über die Systemschriften an und schreibt einen Zwischenspeicher
(`.pdfbox.cache` im Benutzerordner). Gegenmittel D-23: Schriftzuordnung ohne Systemschriften, nur die eingebaute
Ersatzschrift. (V-3) Protokoll läuft über `commons-logging`; ohne Log4j und SLF4J auf dem Klassenpfad bindet es an
`java.util.logging`; JUL-Logger auf `OFF` schaltet es lückenlos ab, unabhängig von der Reihenfolge der Initialisierung.
Nachweis: AK-48 (zweite JVM, leeres Heim und Temp) und AK-49 (Handler am Wurzel-Logger, umgeleitete Ströme) über alle
Prüf-PDFs und Fehlerfälle. Ausweichwege Kap. 13.

**OF-3 (Zeit und Speicher).** Grenzen für Entpacken, Objekte, Tiefe, Querverweise: Vorprüfung (D-15), also vor der
Bibliothek. Seitenbaum, Formulare, Gliederung, Namensbäume: eigene Durchläufe (D-16). Zeit: eigener Faden mit
kooperativer Frist und harter Wartegrenze (D-17). Speicher: Eingabe ≤ 10 MiB, entpackt ≤ 32 MiB, Text ≤ 1 000 000
Zeichen; `OutOfMemoryError` im Faden wird M-21. Ein Abbruch der Bibliothek von außen ist in Java nicht möglich; das
Restrisiko „Bibliothek hängt intern“ ist G-75.

**OF-4 (Bytes statt Pfad, Wächter).** Die Lesestelle bleibt die einzige Leserin (`LeseStellenTest` unverändert).
Ein neuer Wächter hält fest: Namen aus `org.apache.pdfbox`, `org.apache.fontbox`, `org.apache.commons.logging` stehen
im Produkt nur in `pdf/PdfLeser.java`; dort genau ein Ladeaufruf mit `byte[]`, keine Datei-, Pfad-, Temp- oder
Speicher-Methoden (Liste Kap. 9). Ein Test in app liest dafür die Quellen aller fünf Module.

**OF-5 (Bereinigung und Zeilen).** (V-6) Der Extraktor bildet Zeilen aus der Grundlinie, fügt zwischen Wörtern mit
größerem Abstand **ein** Wortzeichen (Leerzeichen) ein und gibt vorhandene Leerzeichen-Glyphen aus. Mit
`setSortByPosition(true)` stehen Beschriftung und Wert einer Tabellenzeile (gleiche Grundlinie) in einer Zeile,
Beschriftung zuerst (AK-10), Kopf- und Fußzeilen an ihrer Stelle (AK-11). Die Einstellung „überlappende Dubletten
unterdrücken“ bleibt an: Sie entfernt nur eine Glyphe, wenn dasselbe Zeichen an fast derselben Stelle schon steht (z. B.
Fettdruck durch Doppeldruck); das Zeichen bleibt einmal im Text, verdeckter **anderer** Text geht nicht verloren
(AK-12). T-1 misst AK-10 an der Tabellenfassung des Referenz-Tickets und AK-59 an allen Korpussätzen.

**OF-6 (Zahlen aus D-6).** Werte bleiben. T-1 misst an synthetischen PDFs realistischer Größe (Ticket-Export 5 Seiten,
Betriebshandbuch 150 Seiten mit Tabellen, Kopf- und Fußzeilen, 200 Seiten mit 1 000 000 Zeichen) Zeit, entpackte Größe
und den Faktor zu AK-64. Überschreitet der Faktor 10 oder trägt eine Grenze nicht: Bericht an die Hauptsitzung vor T-2
(Freigabe-Stopp nach AK-64).

**OF-7 (Version, Abhängigkeiten).** Kap. 12. Keine nicht zwingende Bibliothek nötig; die optionalen Teile (Bouncy Castle
für Entschlüsselung, JBIG2, JAI) werden nicht eingebunden (sie sind in PDFBox als `optional` deklariert, V-13).

**OF-8 (Prüf-PDFs ohne Bibliothek).** `PdfBaukasten` schreibt PDF-Syntax nach ISO 32000-1 (Kap. 7.5 Dateiaufbau, 7.3
Objekte, 7.4 Filter, 8/9 Inhaltsströme und Schrift, 12 Interaktives): Kopf, Objekte, Inhaltsströme mit `BT/Tf/Td/Tj`,
Standardschrift Helvetica mit `WinAnsiEncoding` und Type0-Schrift (Identity-H, ToUnicode-CMap, nicht eingebettet) für
beliebige Zeichen, Flate mit `java.util.zip.Deflater` (Testcode), Querverweistabelle **oder** Querverweisstrom mit
Objektströmen, inkrementelle Änderung. Böse PDFs entstehen aus einer gültigen Datei durch genau einen Eingriff (Kap.
10). Unabhängiger Lesetest: PDFBox selbst (nur in Testklassen mit Namen auf der Liste des Wächters) liest jede gültige
Prüfdatei; jede Marke wird vorher an ihrer Stelle in den Bytes bzw. im entpackten Strom nachgewiesen.

## 5. Antworten an security (architektonischer Teil)

- **S-1:** Bombe, Filterketten, Objekt- und Querverweisströme: D-15.5/6; Schleifen und Tiefe: D-15.3, D-16; riesige
  Zählangaben: nie benutzt bzw. `/Size` begrenzt; externer Strom: M-13. Meldungstext: nur Aufzählungswerte (D-21),
  Ausnahmen der Bibliothek werden im Faden gefangen und nie weitergereicht.
- **S-2:** D-23; Prüfung AK-48/AK-49 in zweiter JVM; keine Temp-Datei (Speicher-Zwischenablage, V-5).
- **S-3:** Text gelangt nur über den Text-Durchgang in den Text; Bereinigung entfernt oder ersetzt nur die Zeichen aus
  D-4; Seitentrenner ist `\n`; nichts anderes wird eingefügt; die Ausgabe ist Bereich 3 (AK-38). Gegenprobe: Lecktest
  mit 40 Stellen (Kap. 10).
- **S-4:** Keine Aktion, kein JavaScript, keine Schrift- oder Stromdatei wird geöffnet (D-16, D-23, M-13 für externe
  Ströme); Nachweis ohne Netz und ohne Prozess in der zweiten JVM über einen eigenen `ProxySelector`, einen eigenen
  `InetAddressResolverProvider` (nur Testcode) und die Zahl der Kindprozesse (V-14).
- **S-5:** Kein Reparaturmodus; die Vorprüfung lässt nur Objekte zu, auf die die Querverweise der aktuellen Fassung
  zeigen (D-15.8); verwaiste Objekte älterer Fassungen sind für PDFBox nicht erreichbar. Lecktest-Stelle „ältere Fassung“.
- **S-6:** Die gelesenen Bytes werden nach dem Lesen mit 0 überschrieben (`Dateien`), das PDFBox-Dokument wird im
  `finally` geschlossen; `GeladeneDatei` hält nur Text und Zahlen (AK-5). Ausnahme: ein hängender Faden (G-75) hält
  die Bytes bis zum Programmende.

## 6. Module, Pakete, Klassen

`skillshield-core`, `skillshield-vault`: keine Änderung. Neue Klassen nur in `de.skillshield.io.pdf`.

### 6.1 `skillshield-io`, Paket `de.skillshield.io` (geändert)

```java
public enum Dateiformat { TXT, MD, LOG, CSV, DOCX, XLSX, PDF;      // PDF: Endung "pdf", istText() false
    public boolean istOffice();                                     // DOCX, XLSX
    public Dateiformat ausgabe(); }                                 // PDF -> TXT, sonst this (D-22)
public enum Ablehnung { /* M-1 .. M-18 unverändert */, SEITEN_OHNE_TEXT, TEXT_UNLESBAR, ZU_AUFWENDIG,
    PDF_NICHT_ZURUECK }                                             // M-19 .. M-22
public enum Teilart { /* 7 wie bisher */, FORMULARE_XFA }
public record Dateibericht(Dateiformat format, Optional<Zeichensatz> zeichensatz, int einheiten, int eigenschaften,
        int ausgeblendeteBlaetter, int ausgeblendeteZeilen, int ausgeblendeteSpalten, Optional<Pdf> pdf) {
    public record Pdf(int seiten, int zeichen, int leereSeiten, int seitenMitGrossemBild, int bilder, int links,
            int kommentare, int formularfelder, int ausgefuellteFelder, int anhaenge, int ebenen,
            boolean javaScript, int lesezeichen, int aufgeloesteZeichen, int entfernteZeichen,
            int unlesbareZeichen, int zeilenMitTrennstrich) {
        public boolean rueckfrageNoetig(); } }                      // D-11: Kommentare, ausgefüllt, Anhänge, Bildseiten
// GeladeneDatei: static GeladeneDatei pdf(String text, Dateibericht.Pdf p)  // eine Einheit, Zeichensatz UTF8
// Dateien: public static final int MAX_PDFDATEI = 10_485_760;
//   laden: PDF -> Lesestelle(MAX_PDFDATEI) -> PdfDatei.lesen -> Bytes überschreiben
//   pseudonymisiert: PDF -> UTF-8 ohne Kennung von bereich3; zurueckuebersetzt: PDF -> M-22
//   zielPruefen: Endung format.ausgabe().endung()
```

Die nicht ausgegebenen Zahlen hängen am vorhandenen Typ `Dateibericht` (eingebetteter Record), damit die
Positivliste der ui-Logik (`LogikArchitekturTest`) unverändert bleibt.

### 6.2 Paket `de.skillshield.io.pdf` (neu)

```java
public final class PdfDatei {                                       // Fassade des Pakets, kein Zustand außer G-75
    public static final int MAX_SEITEN = 200, MAX_STROM = 16_777_216, MAX_STROEME = 33_554_432,
        MAX_OBJEKTE = 100_000, MAX_TIEFE = 100, MAX_DAUER_SEKUNDEN = 60;
    public record Ergebnis(String text, Dateibericht.Pdf bericht) { }   // toString ohne Text
    public static Ergebnis lesen(byte[] bytes) throws DateiAbgelehnt;   // Faden, Frist, Reihenfolge Kap. 8.2
    static Ergebnis lesen(byte[] bytes, Frist frist, Runnable bremse) throws DateiAbgelehnt; }  // Test: AK-35
final class Frist { static Frist ab(long dauerNanos); void pruefen() throws DateiAbgelehnt; long restNanos(); }
final class PdfVorpruefung { static void pruefen(byte[] b, Frist f) throws DateiAbgelehnt; }   // D-15
final class PdfLexer { /* Objekt-Lesen ab Position, Tiefe, Namen mit #xx; Werte: Zahl, Name, Text, Feld,
                          Wörterbuch, Verweis, Schlüsselwort; linear, ohne regulären Ausdruck */ }
final class PdfEntpacker { static byte[] flate(byte[] a, int von, int bis, int grenze, long[] gesamt, boolean behalten)
        throws DateiAbgelehnt; }                                    // einziger Inflater außerhalb office
final class PdfLeser {                                              // einzige Klasse mit PDFBox-Namen
    record Seite(String text, int lesbarNichtLeer, int unlesbar, boolean glyphen, boolean zeichnung, int bilder,
        double groessterBildanteil, int anmerkungen, int trennstrichZeilen) { }
    record Inhalt(List<Seite> seiten, int links, int kommentare, int felder, int ausgefuellt, int anhaenge,
        int ebenen, boolean javaScript, int lesezeichen) { }
    static Inhalt lesen(byte[] b, Frist f) throws DateiAbgelehnt; } // D-16; Zeichenbudget über PdfBereinigung
final class PdfBereinigung {                                        // D-4, D-5, D-18; rein, ohne Bibliothek
    static int laenge(int codepoint);                               // Beitrag zur bereinigten Länge (0, 1, 2, 3)
    record Ergebnis(String text, int aufgeloest, int entfernt) { }
    static Ergebnis seite(String roh); static String verbinden(List<String> seiten); }
```

`toString()` aller Records nennt nur Zahlen. Javadoc jeder Klasse nennt die Entscheidungen D-n und Grenzen G-n (AK-69).

### 6.3 `skillshield-ui`

- `logik/Texte`: `formatName(PDF)` = „PDF-Dokument“; `dateiGeladen` mit Seitenzahl bei PDF („Datei geladen:
  PDF-Dokument, 12 Seiten“, AK-55); `dateibericht` mit PDF-Zeilen und festem Satz (AK-7); `ERLAUBTE_ENDUNGEN` mit
  `.pdf`; Fälle M-19 bis M-22; `ablehnung(DateiAbgelehnt, Dateiformat)` (D-21); `teilartText(FORMULARE_XFA)` =
  „Formulare (XFA)“; `HINWEIS_DATEIEN` um die Aussagen aus AK-54 ergänzt; `DATEI_WIRD_GELESEN` („Datei wird gelesen …“,
  nur bei PDF, AK-56); `pdfNichtUebernommenFrage(Dateibericht.Pdf)` (AK-28).
- `logik/Rueckfrage`: `PDF_NICHT_UEBERNOMMEN`. `logik/Dialoge`: `default boolean bestaetigtMitText(Rueckfrage f, String
  text)` (Vorgabe: `bestaetigt(f)`, bestehende Attrappen bleiben).
- `logik/Sitzung`: Status „wird gelesen“ bei PDF; M-22 vor dem Rückübersetzungsauftrag; Rückfrage D-11 nach
  `OHNE_ERSETZUNG_SPEICHERN` und vor dem Ziel-Dialog; `ausgabe()` für Vorschlag, Dialog und Zielprüfung; Meldungen mit
  Quellformat (D-21). `logik/Dateibedienung`: `officeModus()` über `istOffice()`.
- `swing/DateiAuswahl`: `ENDUNGEN` um `pdf`; `swing/SwingDialoge`: `bestaetigtMitText` (Vorgabe „Abbrechen“, Esc).
- Keine neue Bedienfunktion, kein neues Kürzel (AK-57).

### 6.4 `skillshield-app` und Build

- Kein Produktcode. pom-Änderungen Kap. 12; Shade-Konfiguration D-25; `src/main/lizenzen/` (Kopien der Lizenztexte).
- Tests: Kap. 9 und 10.

## 7. Wiederverwendung

`AnwenderdateiLesestelle`, `AnwenderdateiSchreibstelle`, `Dateiquelle`, `Dateiname`, `DateiAbgelehnt`, `Textdatei.kodieren`
(UTF-8), `GeladeneDatei` (Einheit wie Text), `Dateien`-Fassade, der ganze Dateimodus der `Sitzung` (Scan, Tabelle,
Markieren, Bereich 3, Einfrieren beim Speichern, Rückübersetzung `.txt`), `DateiAuftrag`, `DateiStarter`, `Dialoge`-Muster
mit `default`, `Leerraum`, `Sitzung.MAX_ZEICHEN`, `Texte`. In Tests: `ZweiteJvm`, `DateiProbe`, `SpurenfreiheitIT`,
`DateiStandSiegelTest`, `PositivKorporaStandSiegelTest`, `ReferenzTicketStand` (Pflichtliste), Korpora des Kerns über
relative Pfade, `Zufallsdateien`, `Textdateien`, die Laufzeitmessung aus `DateiLaufzeitTest` (Referenzlauf).

## 8. Sicherheitskonzept

### 8.1 Feste Grenzen (Konstanten; je ein Test an der Grenze und an Grenze + 1)

| Konstante | Wert | Ort | Meldung |
|---|---|---|---|
| `MAX_PDFDATEI` | 10 485 760 Byte | `Dateien` | M-4 (vor dem Öffnen; Lesestelle) |
| `MAX_SEITEN` | 200 Blätter des Seitenbaums | `PdfDatei` | M-10 |
| `MAX_ZEICHEN` | 1 000 000 bereinigte Zeichen inkl. Trenner | `Dateien` (= `Sitzung.MAX_ZEICHEN`) | M-5 |
| `MAX_STROM` | 16 777 216 Byte entpackt je Strom | `PdfDatei` | M-10 |
| `MAX_STROEME` | 33 554 432 Byte entpackt gesamt | `PdfDatei` | M-10 |
| `MAX_DAUER_SEKUNDEN` | 60 | `PdfDatei` | M-21 |
| `MAX_OBJEKTE` | 100 000 (Objekte, `/Size`, Knoten der Durchläufe) | `PdfDatei` | M-10 |
| `MAX_TIEFE` | 100 (Verschachtelung im Lexer) | `PdfDatei` | M-7 |
| Formular-Tiefe, Baum-Tiefe | 20 bzw. 50 | `PdfLeser` | M-7 |

### 8.2 Feste Prüfreihenfolge (der erste Fehler gewinnt; Tests benutzen Dateien mit genau einem Fehler)

(1) Endung M-1 (ohne Dateizugriff). (2) Lesestelle: normale Datei M-2, Größe M-4 vor dem Öffnen, begrenztes Lesen,
Nachprüfung M-2/M-4. (3) 0 Byte M-3. (4) Kopf M-7. (5) Vorprüfung: Ende und `startxref` M-7; Verschlüsselung über die
Trailerkette M-8; Gang über die oberste Ebene (Syntax, Tiefe M-7; Objektzahl M-10; je Strom Länge M-7, extern M-13,
`Crypt` M-8, Filterregel M-7, Entpacken M-10/M-7; Objektströme); Querverweise und verwiesene Längen M-7; `/Size` M-10.
(6) PDFBox streng laden M-7, `isEncrypted()` M-8. (7) `/XFA` M-13 „Formulare (XFA)“. (8) Seitenbaum: fehlt/Kreis/Tiefe
M-7, mehr als 200 M-10, keine Seite M-3. (9) Zählen (Kreis M-7, Knoten M-10). (10) Seiten der Reihe nach:
Zeichen-Durchgang, Text-Durchgang (Formular-Kreis M-7, Zeichenbudget M-5). (11) Einordnung: M-19, dann M-20, dann alle
leer M-3. (12) Bereinigen und Verbinden; nur Leerraum M-3. Jederzeit: Frist M-21, `OutOfMemoryError` M-21,
`StackOverflowError` M-7, jede andere Ausnahme M-7.

### 8.3 Bedrohungen, Gegenmaßnahmen, Tests

| Bedrohung | Gegenmaßnahme | Test (Prüfstand Kap. 10) |
|---|---|---|
| Dekompressionsbombe im Inhaltsstrom, auch mit kleiner Längenangabe | eigener Zähler D-15.6, Abbruch bei Grenze + 1 | `bombe-inhalt-17mib`, `bombe-kleine-laenge`, Zähler ≤ Grenze + 1, Abbruch ≤ 10 s (AK-33) |
| Bombe in Objekt-, Querverweis-, Schriftstrom (vor/beim Laden entpackt) | Vorprüfung entpackt **jeden** Nicht-Bild-Strom vor PDFBox | `bombe-objektstrom`, `bombe-querverweisstrom`, `bombe-schrift` |
| Filterketten, Flate in Flate, LZW, RunLength | nur `FlateDecode` einzeln für Nicht-Bild-Ströme (G-71) | `kette-a85-flate`, `flate-flate`, `lzw-inhalt` → M-7 |
| viele Ströme über 32 MiB | Gesamtzähler | `viele-stroeme-32mib-plus1` → M-10, `…-genau` → geladen |
| Bild mit riesigen Maßen oder Bild-Bombe | Bildströme nie entpackt, `Do`/`BI` ohne Bild-Objekt | `bild-100000`, `bild-bombe` → geladen ≤ 5 s, Zähler 0 Bildbytes (AK-36) |
| Schleife im Seitenbaum, Objekt verweist auf sich, Kreis in Formularen, Schriften und Mustern | eigene Durchläufe mit Besucht-Menge; Muster werden nie betreten | `seitenbaum-kreis`, `selbstverweis`, `formular-kreis`, `schrift-muster-kreis` → M-7 ≤ 30 s |
| Verschachtelung 10 000 Ebenen (Objekt, Objektstrom, Inhaltsstrom) | Lexer-Tiefe 100; im Inhaltsstrom `StackOverflowError` → M-7 (V-10) | `tiefe-objekt`, `tiefe-objektstrom`, `tiefe-inhalt` |
| Seitenzahl 2 147 483 647, Querverweis mit 1 Mio. Einträgen, negative Länge, riesige Seitengröße | `/Count` ungenutzt; `/Size` ≤ 100 000; Längenprüfung; Fläche als `double` | je eine Datei, M-7/M-10, ≤ 30 s (AK-34) |
| Hängen der Bibliothek | Frist kooperativ, harte Wartegrenze, Sperre bei hängendem Faden (G-75) | `bremse` im Test (AK-35); Programm bedienbar |
| JavaScript, Aktionen beim Öffnen, Starten, Absenden, GoToR, URI | nie ausgeführt (keine Aktions-API benutzt), nur gezählt | AK-30-Datei; kein Kindprozess, keine Verbindung, Quelle byte-gleich |
| externer Strom (`/F` auf Datei im Testordner mit Marke) | M-13 „externe Verweise“ in der Vorprüfung | Marke nirgends (AK-30) |
| nicht eingebettete Schrift → Systemschriftsuche, Zwischenspeicher | D-23 | AK-48 in zweiter JVM |
| Mischdatei (Bytes vor `%PDF-`, ZIP/HTML/Text dahinter, Daten nach `%%EOF`) | Kopf an Byte 0, strenge oberste Ebene, nur Leerraum nach `%%EOF` | `vor-kopf-1-byte`, `zip-als-pdf`, `docx-als-pdf`, `anhang-nach-eof` → M-7 |
| Verschlüsselung (RC4, AES-128/256, nur Berechtigung, Zertifikat), auch `/Encr#79pt` | D-15.2 vor jedem Entpacken; `Crypt`; `isEncrypted()` | 5 Arten + Namensschreibweise → M-8, Marke nirgends (AK-18) |
| Reparatur liest Altes oder Verwaistes | kein Reparaturmodus; Querverweis-Prüfung D-15.8 | `xref-zerstoert` (Marke), `zwei-fassungen` (AK-25, AK-26) |
| Parser-Differenz eigener Lexer ↔ PDFBox (verstecktes Objekt in Bilddaten) | Querverweise müssen auf gesehene Objektanfänge zeigen | `objekt-in-bilddaten` → M-7 |
| Klartext in Meldungen, Protokoll, Strömen, `toString` | nur Aufzählungswerte; JUL aus; Ausnahmen gefangen | AK-37, AK-49, AK-52 |
| Farbprofile (ICC) als Angriffsfläche des JDK | Farboperatoren übersprungen (D-16) | Prüf-PDF mit kaputtem ICC-Profil lädt ohne Fehler |

### 8.4 Weitere Punkte

- **Original:** nur gelesen (Lesestelle), nie an die Bibliothek als Pfad gegeben.
- **Kein Klartext außerhalb des Arbeitsspeichers:** keine Temp-Datei, kein Schriftenspeicher, keine Protokollzeile.
- **Ausgabe:** genau Bereich 3 als UTF-8; keine Metadaten, keine Seitenmarken (S-3).
- **Laufzeit:** alle eigenen Schritte linear in der Eingabe (Lexer vorwärts, Suche nach `endstream` vorwärts ohne
  Rücksprung, Entpacken begrenzt, Bereinigung zeichenweise); kein regulärer Ausdruck (Wächter).

## 9. Wächter (erweitert, nie gelockert)

- **Neu `PdfWaechterTest` (io):** in `pdf/PdfLeser.java` genau ein Ladeaufruf aus `byte[]`; vorhanden: die drei
  JUL-Abschaltungen, die Schriftzuordnung ohne Systemschriften (Text nach V-4), die strenge Ladeart (nach V-1);
  verboten: `File`, `Path`, `Files.`, `RandomAccessReadBufferedFile`, `MemoryMapped`, `TempFile`, `ScratchFile`,
  `setupMixed`, `.save(`, `PDFRenderer`, `Printer`, `getXFA(`, `PDXFAResource`, `FDF`, `XFDF`, `getEmbeddedFile`,
  `PDImageXObject`, `getImage(`, `createInputStream(`, `toByteArray(`, `decrypt`, `StandardDecryptionMaterial`,
  `java.net`, `ProcessBuilder`, `Runtime`, `Desktop`, `System.out`, `System.err`, `printStackTrace`. Selbsttests.
- **Neu `PdfBibliothekWaechterTest` (app, liest `../skillshield-*/src`):** `org.apache.pdfbox`, `org.apache.fontbox`,
  `org.apache.commons.logging` kommen in den Hauptquellen aller fünf Module nur in `skillshield-io/…/pdf/PdfLeser.java`
  vor; in Testquellen nur in benannten Dateien (`PdfVorabMessungTest`, `PdfBaukastenSelbstpruefungTest`,
  `PdfSpurenMessung` und `JarLizenzenTest`). `de.skillshield.io.pdf` wird in ui und app nicht importiert.
- **`DateiWaechterTest` (io), Erweiterung mit Begründung:** Liste der neuen Klassen um die sieben Klassen von `pdf`;
  `java.util.zip` zusätzlich genau in `pdf/PdfEntpacker.java`, dort nur `Inflater` und `DataFormatException`, genau
  einmal `new Inflater(true)`; die Regel „kein `Inflater` sonst“ bekommt genau diese eine benannte Datei. Begründung:
  AK-33 verlangt einen eigenen Zähler am Entpacken; die Regel „Entpacken nur mit `Inflater` und Zähler“ bleibt, es kommt
  eine benannte Stelle hinzu. Alle übrigen Regeln wortgleich; die Regel ohne regulären Ausdruck gilt auch für `pdf`.
- **Unverändert:** `LeseStellenTest` (eine Lese-, eine Schreibstelle), `QuelltextWaechterTest` (ui, app),
  `ArchitekturRegelnTest`, `LogikArchitekturTest`, `DateiauswahlWaechterTest`, `KernQuellenSiegelTest`, Siegeltests,
  `PomPluginlisteTest`.
- **`SpurenfreiheitIT`/`DateiProbe` (app):** neue Fälle mit echten Prüf-PDFs (nicht eingebettete Schriften, Fehlerfälle,
  Abbruch); zusätzlich Netz- und Prozesshaken in der zweiten JVM (nur Testcode). `ZweiteJvm` bleibt unverändert.

## 10. Prüfstand und Testkonzept

Der Prüfstand entsteht in T-2 vor jeder Lese-Logik und wird mit SHA-256 über alle erzeugten Bytes eingefroren
(`PdfPruefstandSiegelTest`). **Ein Treffer im Prüfstand ändert das Produkt, nie den Prüfstand.** Alle Daten sind
erfunden; Marken haben die Form `lecktest-NN@kv-beispiel.example`; keine Datei ist eine Ressource echter Herkunft; feste
Erzeugerangaben (`/Producer (Pruefstand)`, festes Datum), keine Angaben eines Rechners.

- **`PdfBaukasten` (io-Testbaum, ohne PDFBox, D-24):** Seiten mit Textzeilen (Lage, Schrift, Größe, Farbe,
  Darstellungsart), Tabellen (Zellen als Textstücke), Kopf-/Fußzeilen, Formular-XObjekte (Kasten), Bilder (XObjekt
  mit Maßen, Filter, Daten; Inline-Bild), Pfade, Anmerkungen (Link, Text, FreeText, Stamp, Popup, FileAttachment,
  Widget), AcroForm mit Feldern und Werten, XFA, Anhänge (auch PDF in PDF, auch mit Kennwortkennung), Ebenen (an/aus),
  Gliederung, JavaScript (Namensbaum, OpenAction, Feldaktion), Info und XMP, Seitenbezeichnungen, benannte Ziele,
  Strukturbaum mit Alt-Text, Signaturfeld mit Beschriftung, `/Rotate`, MediaBox/CropBox, inkrementelle Änderung,
  Querverweistabelle oder -strom mit Objektströmen, Ligaturen und Sonderzeichen über ToUnicode.
- **`BoesePdfs`:** je ein Eingriff in eine gültige Datei: Kopf (Text, docx, xlsx, ZIP mit `.pdf`, 1 Byte davor,
  `%PDF-3.0`), Ende (abgeschnitten, ohne `%%EOF`, Daten danach), Querverweis (falsche Einträge, zerstört mit Marke),
  Länge (falsch, negativ, Verweis falsch), kein Seitenbaum, Verschlüsselung (5 Arten, `#xx`-Name), XFA, externer Strom,
  alle Fälle aus Kap. 8.3, Seite nur Bild (erste/mittlere/letzte von 10), Seite nur Rahmen, nur unsichtbare Linie, nur
  Anmerkung, alle Seiten leer, keine Seite, Schrift ohne Zuordnung (genau 10 %, 10 % + 1 Zeichen), Bild genau halb /
  knapp darunter, 200/201 Seiten, 1 000 000 / 1 000 001 Zeichen, 10 MiB / + 1 Byte, Strom 16 MiB / + 1, gesamt
  32 MiB / + 1.
- **`PdfLeckStellen` (≥ 40 Stellen, AK-29):** Seitentext sichtbar, Kopfzeile, Fußzeile, Tabellenzelle, Kasten, weiß,
  unsichtbar, Größe 1, außerhalb des Rands, hinter Bild, ausgeschaltete Ebene, gedrehte Seite; Info (Autor, Titel,
  Thema, Schlagwörter, Ersteller, Erzeuger); XMP (auch `CreatorTool`); Lesezeichentitel; Link-Ziel; Kommentartext und
  -autor; Popup; Freitext; Stempelname; Feldname und -wert; Erscheinungsbild eines Feldes; Anhangsname und -inhalt;
  PDF im Anhang; JavaScript; Schriftname; Seitenbezeichnung; benanntes Ziel; Alt-Text; `ActualText`; Ebenenname; ältere
  Fassung; Bildname und Bild-Metadaten; Vorschaubild; Signaturbeschriftung; Dateiname und Ordnername der Quelle;
  verschlüsselte Datei; beschädigte Datei; externe Datei; XFA. Je Stelle: Baufunktion, Selbstprüfung „Marke steht an
  ihrer Stelle“, Erwartung „ersetzt“, „nicht übernommen“, „Grenze“ (nur AK-12-Fälle mit D-12) oder „abgelehnt M-n“.
- **`PdfFehlalarmKorpus` (AK-60):** 32 PDFs, zusammen ≥ 120 Seiten: Ticket-Exporte, Betriebsdokumentation,
  Tabellen, „Seite 3 von 12“, Datumsangaben, Versionen, Ticket- und Change-Nummern, Fachbegriffe, Ligaturen,
  Umlaute, geschützte Leerzeichen, mehrere Schriften; T-2 prüft den Text selbst mit dem Scanner (0 Funde), sonst ist
  der Korpus fehlerhaft, nicht das Produkt.
- **`PdfKorpusSaetze` (AK-14, AK-59):** Referenz-Ticket und alle Positiv- und Negativkorpora, ein Satz je Zeile, breite
  Seite, kleine Schrift, aufgeteilt auf PDFs mit ≤ 200 Seiten; dazu je Satz eine Fassung mit eingestreuten Ligaturen,
  geschützten Leerzeichen und weichen Trennstrichen.
- **`ReferenzTicketPdf` (AK-61 bis AK-63):** Fließtext, Tabelle, Umbruch nach 60 Zeichen.
- **`ZufallsPdfs` (AK-42):** 100 Dateien, Startzahl `20261213L`, Sätze aus Korpus und Ticket, 1–5 Seiten, gemischte
  Schriften und Aufbau.
- **Selbstprüfung `PdfBaukastenSelbstpruefungTest`:** Jede gültige Prüfdatei liest PDFBox (direkt, als unabhängiger
  Leser) ohne Fehler; jede böse Datei trägt genau ihren einen Fehler (ihr gültiger Zwilling liest sich).
- **Vergleich alt gegen neu (AK-58):** bleibt bei den vorhandenen Siegeln (`DateiStandSiegelTest`,
  `PositivKorporaStandSiegelTest`, `KernQuellenSiegelTest`, `ReferenzTicketStand`); neu in T-1:
  `DateiAusgabeSiegelTest` (io: SHA-256 der Ausgaben und Rückfassungen aller Stufe-1-Prüfdateien: Textdateien-Matrix,
  100 Zufallsdateien je Format, Referenz-Ticket in sechs Formaten) und `MeldungenSiegelTest` (ui: Text jeder Meldung
  M-1 bis M-18 je Teilart und Zahl 0/1/2; für M-1 ist die Endungsliste als einzige erlaubte Änderung festgeschrieben).
- **Fundgleichheit (AK-59):** Der bereinigte Text der Korpus-PDFs, an `\n` getrennt, ist zeichengleich die Satzliste;
  der Scan je Zeile ergibt dieselben Funde wie je Satz (Typ, Fundtext, Konfidenz, Quelle, Lage).
- **Laufzeit (AK-64):** Verhältnis zum Scan desselben Textes auf demselben Rechner; ein Test mit `bremse` zeigt, dass
  die Prüfung anschlägt. `LaufzeitUnterLastTest` und `Laufzeitvergleich.K_PFAD_SCANNER` bleiben unberührt.
- **Alle Tests** schreiben nur in `@TempDir` oder `target`.

## 11. Bestandstests, die sich zwangsläufig ändern

Kein Test entfällt, keiner wird schwächer; die alte Absicht bleibt erhalten.

1. `AblehnungTest` (io, T-4/T-5): Namensliste 18 → 22, `Teilart` 7 → 8; Zeile 85 löst M-1 mit `a.png` statt `a.pdf` aus.
2. `DateiformatTest` (io, T-5): `a.pdf` aus `ABGELEHNT` in die angenommenen Endungen; Wertliste um `PDF`; die
   Pfad-Beispiele mit `.pdf` (Zeilen 92/93) behalten ihre Erwartung oder bekommen eine andere abgelehnte Endung.
3. `DateienTextTest` (io, T-5) Zeile 573: `x.pdf` → `x.png` (M-1 bleibt Prüfziel). Zeile 142 ff. (`%PDF-` in Textendung
   M-6) bleibt unverändert.
4. `DateiBekannteGrenzenTest.bekannteGrenzeG14_…` (io, T-5): ohne `a.pdf`, neuer Name
   `bekannteGrenzeG14_bilderWerdenAlsFormatAbgelehnt`; dazu der Eintrag in `DateiGrenzenVollstaendigTest` (app, T-5).
5. `SitzungDateiTest:144`, `DateiMeldungenTest:172`, `DateiAblaufTest:225` (ui, T-5): die Datei für „Format abgelehnt“
   wird `.png`; die PDF-Fälle kommen als neue Tests dazu.
6. `DateiWaechterTest` (io, T-3, T-4): Kap. 9.
7. `DateiMeldungenTest` (ui, T-4, T-6): Matrix um M-19 bis M-22 und die PDF-Fassungen; M-1-Stichworte mit `.pdf`.
8. Pom-Positivlisten (ui, app, T-1): je vier Einträge (AK-45).
9. `SpurenfreiheitIT`/`DateiProbe` (app, T-6): die bisherige „PDF“-Quelle (`%PDF-1.4`, nur Kopf) wird als Fall
   „abgelehntes Format“ eine `.png`-Datei; PDF-Fälle neu; `erwarteteZiele` berücksichtigt `pseudonymisiert`-Ziele `.txt`
   aus PDF-Quellen.
10. Tests auf `HINWEIS_DATEIEN`, `ERLAUBTE_ENDUNGEN` und `DateiAuswahl.ENDUNGEN` (V, T-6): Stichworte bzw. Liste ergänzt.
11. `ErsteSchritteTest` Punkt 7, `DokumenteWiderspruchsfreiTest` (PDF jetzt unterstützt; „PDF und Screenshots“ wird
    alte Aussage), `DateiAnleitungTest` (Stichworte, Beispiele), `DateiGrenzenVollstaendigTest` (G-52 bis G-78)
    (app, T-7).

**Regel für unerwartete Fälle:** Schlägt ein anderer Bestandstest an, prüft der engineer, ob die Ursache allein ein
**hinzugefügtes** Element ist (neuer Aufzählungswert, neue Endung, neuer Text, neue Abhängigkeit in der JAR) und jede
alte Erwartung als Teil der neuen erhalten bleibt. Ja: Erwartung ergänzen, Kommentar `Erweitert durch
datei-import-pdf T-n`, einzeln im Bericht. Nein (veränderter Fund, veränderte Ausgabe eines Stufe-1-Formats, veränderter
Stufe-1-Meldungstext, gelockerter Wächter, geänderte Reihenfolge): **anhalten** und der Hauptsitzung melden.
`LaufzeitUnterLastTest`, `Laufzeitvergleich.K_PFAD_SCANNER`, `KernQuellenSiegelTest` und die Siegeltests werden nie
geändert.

## 12. Neue Abhängigkeiten

Nur in `skillshield-io` (Scope `compile`), transitiv in ui und app. Versionen fest in `pom.xml` (Eigenschaften
`pdfbox.version`, `commons-logging.version`, `dependencyManagement` für alle vier, damit keine andere Version
hereinrutscht).

| Koordinate | Version (Vorschlag) | Lizenz | Begründung |
|---|---|---|---|
| `org.apache.pdfbox:pdfbox` | 3.0.5 | Apache-2.0 (gebündelte Ressourcen: Adobe-AFM-Metriken, Glyphenliste, CMaps unter Adobe-/BSD-artigen Lizenzen, Ersatzschrift Liberation Sans unter SIL OFL 1.1; laut LICENSE der JAR, V-10) | vom Nutzer freigegeben; Text-Extraktion |
| `org.apache.pdfbox:fontbox` | 3.0.5 | Apache-2.0 | zwingend (Schriften, Zeichenzuordnung) |
| `org.apache.pdfbox:pdfbox-io` | 3.0.5 | Apache-2.0 | zwingend (Ein-/Ausgabeschicht seit 3.0) |
| `commons-logging:commons-logging` | 1.3.5 (V-13: die von pdfbox 3.0.5 deklarierte Version gilt) | Apache-2.0 | zwingend (Protokollschnittstelle der Bibliothek) |

- **Versionswahl:** die 3.0-Linie ist die gepflegte Hauptlinie (Laden aus `byte[]` über `Loader`, eigene
  Ein-/Ausgabeschicht, die Lücken der 2.0-Linie wie CVE-2018-11797, CVE-2021-27807, CVE-2021-27906, CVE-2021-31811,
  CVE-2021-31812 sind vor 3.0.0 behoben). 3.0.5 ist die jüngste mir bekannte Version; mein Wissen kann veraltet sein.
  **Regel:** T-1 nimmt die jüngste 3.0.x, die beim Herunterladen verfügbar ist, schreibt sie fest und nennt sie im Bericht;
  eine 3.1 oder 4.x nur nach Rückfrage. Mir ist für die 3.0-Linie und commons-logging 1.3 keine Lücke bekannt (V-13);
  security prüft zum Prüfzeitpunkt (AK-46).
- **Ausgeschlossen:** Bouncy Castle (`bcprov`, `bcpkix`, `bcutil`; in PDFBox `optional`), JBIG2-, JAI- und
  JPEG2000-Leser, `xmpbox`, `preflight`, `pdfbox-tools`, Log4j, SLF4J. Die Positivlisten (Enforcer) in ui und app
  bekommen genau diese vier Einträge mit fester Version; eine fünfte Abhängigkeit lässt den Build scheitern.
- **Kein neues Plugin.** Geändert wird die Konfiguration vorhandener Plugins: `maven-jar-plugin` (Test-JAR in io),
  `maven-shade-plugin` (Filter und `IncludeResourceTransformer` für Lizenztexte, D-25), `maven-enforcer-plugin`
  (Positivlisten).
- **Herunterladen (Schritt mit Netzzugriff, vor T-1, klärt die Hauptsitzung mit dem Nutzer):** Der Build läuft sonst
  offline (`mvn -o`). Nach der pom-Änderung von T-1 einmal `mvn -C verify` **ohne** `-o` (strenge Prüfsummen), damit
  die vier JARs, ihre POMs und die Eltern-POMs (`pdfbox-parent`, `apache`, `commons-parent` und deren importierte
  Stücklisten) ins lokale Maven-Verzeichnis kommen; kein `dependency:`-Aufruf (das wäre ein weiteres Plugin). Die SHA-256
  der vier JARs stehen danach im Messbericht. Danach wieder `mvn -o`.

## 13. Annahmen über die Bibliothek (T-1 misst; Ausweichweg)

| V | Annahme | Ausweichweg, wenn widerlegt |
|---|---|---|
| V-1 | Es gibt ein nicht-nachsichtiges Laden (`PDFParser.parse(false)` o. ä.) ohne Suche nach verwaisten Objekten | AK-25 trägt die Vorprüfung allein; zusätzlich Ablehnung, wenn PDFBox eine Abweichung meldet |
| V-2 | PDFBox entpackt ohne Größengrenze, Objekt- und Querverweisströme schon beim Laden; Bildobjekte werden beim Bauen nicht oder nur für JPX entpackt | ändert nichts (Vorprüfung entpackt vorher); misst nur, ob die eigene `Do`-Behandlung nötig ist |
| V-3 | `addOperator` ersetzt einen Operator; `processOperator` ist überschreibbar; `PDFStreamEngine` ist ohne Darstellung nutzbar | Bildströme werden mitgezählt (D-12: AK-36 nur „Maße groß, Strom klein“), Seite ohne Text ist immer M-19 |
| V-4 | Schriftzuordnung ist öffentlich ersetzbar (Anbieter ohne Systemschriften), danach kein Zwischenspeicher, keine Systemschrift | eigener `FontMapper`, der die eingebaute Ersatzschrift liefert; sonst **Stopp und Rückfrage** (keine Bibliotheksänderung) |
| V-5 | Laden aus `byte[]` nutzt nur Arbeitsspeicher | Speicher-Zwischenablage ausdrücklich übergeben |
| V-6 | Extraktor liefert weißen, unsichtbaren (Tr 3), winzigen, verdeckten Text; Tabellenzeile mit genau einem Leerzeichen; Ligaturen und Sonderzeichen unverändert | außerhalb des Rands, ausgeschaltete Ebene, gedrehte Seite: Grenze mit Test (D-12); bei den übrigen oder bei AK-10: Stopp und Bericht |
| V-7 | Korpussätze kommen zeichengleich zurück (AK-59) | Baukasten anpassen, wenn der Fehler beim Bauen liegt; sonst Liste der Abweichungen an die Hauptsitzung vor T-2 |
| V-8 | Glyphen ohne Zuordnung sind in `showGlyph` erkennbar | Erkennung in `processTextPosition` über leere oder private Zuordnung |
| V-9 | Seiten-Haken `startPage`/`endPage` sind überschreibbar | je Seite `setStartPage/setEndPage` (200 Seiten, unkritisch) |
| V-10 | `StackOverflowError` bei 10 000 Ebenen ist im Faden fangbar; böse PDFs aus Kap. 8.3 enden ohne Hängen | Verschachtelung auch im Inhaltsstrom in der Vorprüfung zählen (Lexer im Inhaltsmodus) |
| V-11 | Lesen läuft mit `java.awt.headless=true` | Stopp und Bericht |
| V-12 | `isEncrypted()` nach dem Laden ist zuverlässig | ändert nichts (Vorprüfung zuerst) |
| V-13 | Abhängigkeiten genau wie Kap. 12; keine bekannte Lücke | andere zwingende Abhängigkeit: **Stopp und Rückfrage** beim Nutzer; Lücke: andere 3.0.x |
| V-14 | `ProxySelector` und `InetAddressResolverProvider` in der zweiten JVM sehen jede absichtliche Verbindung (Selbsttest) | Nachweis nur über Wächter und Quelltext; AK-30 „keine Netzverbindung“ dann „teilweise nicht geprüft“ |
| V-15 | Lizenz-/NOTICE-Einträge der vier JARs und mögliche Namensgleichheit mit `META-INF/LICENSE` | D-25 Ausweichweg |
| V-16 | AcroForm ist ohne Fixups lesbar | COS-Zugriff über den Katalog |
| V-17 | Faktor AK-64 ≤ 10, 60 s reichen für 200 Seiten | Freigabe-Stopp mit Messung |

## 14. Tasks

Nach jedem Task: `mvn -o verify` grün (außer der angenommenen Ausnahme `LaufzeitUnterLastTest`), Testzahlen je Modul im
Bericht, jede Bestandstest-Änderung einzeln begründet, `bekannteGrenze…`-Tests für die berührten Grenzen.

### T-1: Bibliothek einbinden, Stand einfrieren, am echten JAR messen (kein Produktcode in `src/main/java`)

- **Voraussetzung:** Herunterladen nach Kap. 12 (Netz, mit dem Nutzer geklärt).
- **Dateien:** `pom.xml` (Versionen, `dependencyManagement`), `skillshield-io/pom.xml` (Abhängigkeit, Test-JAR),
  `skillshield-ui/pom.xml` und `skillshield-app/pom.xml` (Positivliste, io-Test-JAR im Test-Scope; app: Shade D-25),
  `skillshield-app/src/main/lizenzen/*` (nach V-15); Tests: io `DateiAusgabeSiegelTest`, `pdf/PdfBaukasten` (Grundteil:
  Seiten, Zeilen, Helvetica/WinAnsi, Type0/ToUnicode, Flate, Tabelle, Querverweistabelle und -strom),
  `pdf/PdfVorabMessungTest`; ui `MeldungenSiegelTest`; app `PdfSpurenMessung` + `PdfSpurenMessungIT` (zweite JVM),
  `JarLizenzenTest` (in `StartbareJarIT` oder eigen); `docs/features/datei-import-pdf/messung-t1.txt`.
- **Abnahme:** `git diff` ohne `src/main/java`; Positivlisten genau um vier Einträge; `PomPluginlisteTest`,
  `StartbareJarIT`, `PaketInhaltIT` unverändert grün; `META-INF/LICENSE` byte-gleich zu FlatLaf, Lizenztexte der vier
  JARs vollständig in der JAR; Siegel stehen; `messung-t1.txt` beantwortet V-1 bis V-17 und OF-6 mit Zahlen (Zeiten,
  Größen, Faktor, Liste der Abweichungen AK-59, Log-Bindung, Dateien in Heim/Temp vor und nach D-23-Einstellung),
  JAR-Prüfsummen, Version. Weicht eine V mit „Stopp“ ab: Bericht an die Hauptsitzung vor T-2.
- **AK:** 45, 46 (Bericht), 47 (Positivliste), 58 (einfrieren); vorbereitet: 10, 48, 49, 59, 64.

### T-2: Prüfstand bauen und einfrieren (kein Produktcode)

- **Dateien (io-Testbaum `pdf/`):** `PdfBaukasten` (vollständig), `BoesePdfs`, `PdfLeckStellen`,
  `PdfFehlalarmKorpus`, `PdfKorpusSaetze`, `ReferenzTicketPdf`, `ZufallsPdfs`, `PdfPruefstandSiegelTest`,
  `PdfBaukastenSelbstpruefungTest`, `PdfTestdatenTest` (keine Binärressource, feste Erzeugerangaben, keine Rechnerdaten).
- **Abnahme:** ≥ 40 Lecktest-Stellen, Korpus ≥ 30 Dateien/≥ 100 Seiten mit 0 Funden im Text, ≥ 15 (alle) Prüf-PDFs
  ohne PDFBox gebaut; jede gültige Datei von PDFBox lesbar; jede böse Datei mit genau einem Fehler; Siegel stehen.
- **AK:** 65 ([L]; [Betrachter] nicht geprüft); vorbereitet: 29, 33, 34, 59, 60, 61, 62, 63.

### T-3: io – Vorprüfung ohne Bibliothek (Fassade unverändert, `.pdf` weiter M-1)

- **Dateien:** `pdf/PdfLexer`, `pdf/PdfEntpacker`, `pdf/PdfVorpruefung`, `pdf/Frist`, `pdf/package-info`; Tests
  `PdfLexerTest`, `PdfEntpackerTest`, `PdfVorpruefungTest` (alle böse Dateien der Vorprüfung, Grenzen an der Grenze und
  + 1, Zähler ≤ Grenze + 1, Bombe ≤ 10 s, Bildströme ungezählt, Querverweise, Mischdateien, Verschlüsselung vor
  Entpacken, externer Strom M-13, Ausnahmen ohne Text), `DateiWaechterTest` (Kap. 9).
- **Abnahme:** jede Datei des Prüfstands, die die Vorprüfung betrifft, ergibt den erwarteten Wert; alle gültigen
  Prüf-PDFs bestehen (0 Fehlalarm-Ablehnungen der Vorprüfung am Korpus und an den Zufalls-PDFs); Laufzeit linear
  (doppelte Größe ≤ 2,5-fache Zeit).
- **AK:** 2, 18 (Vorprüfung), 25 (Vorprüfung), 26 (Querverweise), 30 (externer Strom), 32 (Ströme), 33, 34 (Teil),
  36 (Zähler), 37 (io, Vorprüfung).

### T-4: io – Text lesen mit PDFBox (Fassade noch ohne PDF)

- **Dateien:** `pdf/PdfLeser` (Laden, D-23, Seitenbaum, Text-Durchgang, Formular-`Do`, Zeichenbudget),
  `pdf/PdfBereinigung`, `pdf/PdfDatei` (Faden, Frist, Reihenfolge bis Schritt 8 und Text, M-5, M-3, M-20),
  `Ablehnung` (+ M-19 bis M-22), `Teilart` (+ `FORMULARE_XFA`), `Dateibericht` (+ `Pdf`); ui `Texte` (Texte M-19 bis
  M-22, damit der Build grün bleibt); Tests `PdfBereinigungTest` (D-4 je Punkt, D-5, AK-13, AK-14), `PdfTextTest`
  (AK-8 bis AK-12, AK-15, AK-16 Textteil, AK-17), `PdfZeitTest` (AK-35, Faden-Sperre G-75), `PdfGrenzenTest` (Seiten,
  Zeichen), `PdfProtokollTest` (AK-49 über alle Prüf-PDFs im Lauf), `PdfFundgleichheitTest` (AK-59),
  `PdfWaechterTest`, app `PdfBibliothekWaechterTest`; Bestandstests Kap. 11 Nr. 1, 6, 7.
- **Abnahme:** AK-8 bis AK-17 mit Prüfstand; Korpussätze zeichengleich; Zeitgrenze als Konstante 60, Abbruch mit
  `bremse`; keine Ausgabe auf Strömen und JUL; `PdfDatei.Ergebnis` hält keine Bytes und keine Bibliotheksobjekte.
- **AK:** 5 (io), 8–17, 32 (Seiten, Zeichen, Zeit), 34 (Teil), 35, 47 (Wächter), 49, 50, 51 (Texte M-19 bis M-22),
  52 (io), 59.

### T-5: io – Ablehnungen, nicht übernommene Inhalte, Fassade frei

- **Dateien:** `pdf/PdfLeser` (Zeichen-Durchgang, Zählen D-20, XFA, `isEncrypted`), `pdf/PdfDatei` (Einordnung D-19,
  Bericht), `Dateiformat` (+ `PDF`, `istOffice`, `ausgabe`), `GeladeneDatei` (`pdf`), `Dateien` (Laden, Ausgabe UTF-8,
  M-22, Ziel `.txt`, Bytes überschreiben); ui minimal: `Texte.formatName`, `Dateibedienung.officeModus`,
  `Texte.dateibericht` (Bedingung `istOffice`); Tests `PdfAbgelehntTest` (AK-18 bis AK-25 über die Fassade),
  `PdfInhalteTest` (AK-26, AK-27, AK-31, AK-23), `PdfAktionenTest` (AK-30 im Prozess), `PdfLecktestIoTest` (AK-29 auf
  io-Ebene: Ausgabebytes UTF-8/UTF-16, Text, Ausnahmen), `PdfFehlalarmTest` (AK-60 io: 0 Funde, 0 Ablehnungen),
  `DateienPdfTest` (AK-1, AK-3 je Ablehnungsfall, AK-38/AK-39 io); Bestandstests Kap. 11 Nr. 2–5.
- **Abnahme:** jede Lecktest-Stelle „abgelehnt“ oder Marke nirgends; Zählungen genau; Ausgabe = Bereich 3 als UTF-8;
  `.pdf` als Ziel M-16; böse Dateien ≤ 30 s; Zwischenstand per Test festgehalten (Speichern aus der Oberfläche noch
  ohne Rückfrage D-11, Vorschlagsname noch mit falscher Endung → M-16, also nie eine falsche Ausgabe).
- **AK:** 1 (io), 2, 3, 7 (io-Zahlen), 18–27, 29 (io), 30, 31, 32 (Datei), 33, 34, 36, 37 (io), 38 (io), 39 (io),
  43 (io), 51 (io), 60 (io).

### T-6: ui und app – Dateimodus, Speichern als `.txt`, Rückübersetzung, Spuren

- **Dateien:** ui `Texte`, `Rueckfrage`, `Dialoge`, `Sitzung`, `Dateibedienung`, `swing/DateiAuswahl`,
  `swing/SwingDialoge`; app `DateiProbe`, `SpurenfreiheitIT` (PDF mit nicht eingebetteten Schriften, Fehler, Abbruch;
  Netz- und Prozesshaken); Tests `SitzungPdfTest` (AK-4 bis AK-6, AK-16 Markieren, AK-28, AK-40 bis AK-44, AK-55),
  `DateiMeldungenTest` (vollständige Matrix M-1 bis M-22 mit PDF-Fassungen, Marken in Name/Ordner/Metadaten/Schrift/
  Text), `DateiAblaufTest` (HauptPanel ohne Bildschirm: Laden PDF, Status, Hinweis, Breite 900), `DateiTastaturTest`
  (unverändert grün, AK-57), `PdfRoundtripTest` (AK-42 über Sitzung: Referenz-Ticket und 100 Zufalls-PDFs, byte-gleich);
  Bestandstests Kap. 11 Nr. 7, 9, 10.
- **Abnahme:** Ablauf wie bei `.txt`; Rückfrage mit Zahlen nur bei Inhalt, Vorgabe „Abbrechen“, bei „Abbrechen“ nichts
  geschrieben; `.pdf` als Rückübersetzungsquelle M-22 ohne Laden; Spurenprobe: nur Zieldateien, Ströme leer, Heim und
  Temp unverändert, kein Kindprozess, keine Verbindung.
- **AK:** 1 (ui), 3, 4, 5, 6, 7, 16, 28, 30 (zweite JVM), 37, 38–44, 48, 51, 52, 53 ([U], Logik), 54, 55,
  56 ([U], Logik), 57.

### T-7: Gesamtprüfung und Dokumente

- **Dateien:** io `PdfLecktestGesamtTest` (≥ 40 Stellen, mit Bericht-, Status-, Dialog- und Meldungstexten über die
  Sitzung), `ReferenzTicketPdfTest` (AK-61 bis AK-63, ohne Profil und mit Beispielprofil, Pflichtliste und
  Handmarkierungen wie Stufe 1), `PdfLaufzeitTest` (AK-64), `PdfFehlalarmTest` über die Sitzung (AK-60),
  Vergleich der Siegel aus T-1 (AK-58, Zahlen je Korpus vorher/nachher im Bericht), voller Lauf AK-49;
  `docs/betrieb/dateien-anleitung.md` (Abschnitt PDF), `docs/betrieb/erste-schritte.md` (Punkt 7, ≤ 900 Wörter, nicht
  mehr Wörter als bisher), `README.md` (Format, Bibliothek, Lizenzhinweis in der JAR, Grenzen),
  `docs/features/datei-import-pdf/anforderung.md` (Nachtrag G-71 bis G-78), Kap. 16/Nachträge dieser Datei; Tests
  `ErsteSchritteTest`, `DokumenteWiderspruchsfreiTest`, `DateiAnleitungTest`, `DateiGrenzenVollstaendigTest`
  (G-52 bis G-78), Javadoc-Prüfung (D-n, G-n in den Klassen von `pdf`); Bestandstests Kap. 11 Nr. 11.
- **Abnahme:** alle Lecktest-Stellen; Korpus 0 Funde, 0 Ablehnungen (Dateien, Seiten, Zeichen im Bericht); Muss-stehen-
  bleiben-Liste unverändert; Siegel gleich; Stufe-1-Ausgaben byte-gleich; Faktor ≤ 10 (absolute Zeiten im Bericht);
  Anleitung belegt jedes Beispiel; Paket zehn Dateien, `Anleitung-Dateien.txt` byte-gleich; Bericht mit Bibliothek,
  Version, Lizenzen, Lücken, allen Bestandstest-Änderungen und der Liste „nicht geprüft“ (Kap. 17).
- **AK:** 29, 42, 45 (Bericht), 46, 47 (Bericht), 49, 58, 60, 61, 62, 63, 64, 66, 67, 68, 69, 70.

## 15. Zuordnung AK → Task

| AK | Task | AK | Task | AK | Task | AK | Task |
|---|---|---|---|---|---|---|---|
| 1 | T-5, T-6 | 19 | T-5 | 37 | T-3, T-5, T-6 | 55 | T-6 |
| 2 | T-3, T-5 | 20 | T-5 | 38 | T-5, T-6 | 56 | T-6 [U] |
| 3 | T-5, T-6 | 21 | T-5 | 39 | T-5, T-6 | 57 | T-6 |
| 4 | T-6 | 22 | T-5 | 40 | T-6 | 58 | T-1, T-7 |
| 5 | T-4, T-6 | 23 | T-5 | 41 | T-6 | 59 | T-4 (T-1) |
| 6 | T-6 | 24 | T-5 | 42 | T-6, T-7 | 60 | T-2, T-5, T-7 |
| 7 | T-5, T-6 | 25 | T-3, T-5 | 43 | T-5, T-6 | 61 | T-7 (T-2) |
| 8 | T-4 | 26 | T-3, T-5 | 44 | T-6 | 62 | T-7 (T-2) |
| 9 | T-4 | 27 | T-5 | 45 | T-1, T-7 | 63 | T-7 (T-2) |
| 10 | T-4 (T-1) | 28 | T-6 | 46 | T-1, T-7 | 64 | T-7 (T-1) |
| 11 | T-4 | 29 | T-5, T-7 | 47 | T-1, T-4, T-7 | 65 | T-2 ([Betrachter] nicht geprüft) |
| 12 | T-4 | 30 | T-3, T-5, T-6 | 48 | T-6 (T-1) | 66 | T-7 |
| 13 | T-4 | 31 | T-5 | 49 | T-4, T-7 (T-1) | 67 | T-7 |
| 14 | T-4 | 32 | T-3, T-4, T-5 | 50 | T-4 | 68 | T-7 |
| 15 | T-4 | 33 | T-3, T-5 | 51 | T-4, T-5, T-6 | 69 | T-7 (Grenztests je Task) |
| 16 | T-4, T-6 | 34 | T-3, T-4, T-5 | 52 | T-4, T-6 | 70 | jeder Task, T-7 |
| 17 | T-4 | 35 | T-4 | 53 | T-6 [U] | | |
| 18 | T-3, T-5 | 36 | T-3, T-5 | 54 | T-6 | | |

## 16. Neue bekannte Grenzen (je ein Test `bekannteGrenze…`)

- **G-71** Nur `FlateDecode` für Inhalte: Andere Kompressionsarten (LZW, RunLength, ASCII85, ASCIIHex, Filterketten)
  außerhalb von Bildern und Anhängen lehnen die Datei ab (M-7, Weg: neu erzeugen).
- **G-72** Strenger Aufbau: Bytes vor `%PDF-`, Daten nach dem letzten `%%EOF`, unbekannte Wörter zwischen den Objekten,
  Verschachtelung über 100, über 100 000 Objekte, `/Filter`, `/Subtype` oder `/Type` eines Stroms als Verweis, falsche
  Querverweise und Längen, TIFF-Prädiktor im Querverweisstrom, Formulare tiefer als 20 lehnen ab (M-7 bzw. M-10).
- **G-73** Ein Strom, dessen Daten in einer externen Datei liegen, lehnt die Datei ab (M-13 „externe Verweise“).
- **G-74** Beginnt der gelesene Text mit `%PDF-`, lässt sich die gespeicherte Textdatei nicht wieder laden (M-6).
- **G-75** Hängt die Bibliothek ausnahmsweise ohne Rückkehr, meldet das Programm nach 60 Sekunden M-21; der Lesevorgang
  läuft im Hintergrund bis zum Beenden weiter, hält die Datei im Arbeitsspeicher, und weitere PDF-Dateien werden bis
  dahin mit M-21 abgelehnt.
- **G-76** Die Bildfläche wird aus der Lage berechnet, nicht am Seitenrand beschnitten; ein über den Rand reichendes Bild
  zählt voll (mehr Rückfragen, nie weniger).
- **G-77** Zeichen aus dem privaten Bereich von Unicode (oft Aufzählungszeichen von Symbolschriften) gelten als
  unlesbar, werden entfernt und gezählt.
- **G-78** Leere Zeilen am Anfang und Ende einer Seite entfallen; Seiten ohne Text erscheinen nicht im Text.

Grenzen aus der Anforderung, die von der Messung abhängen (D-12): G-56 (Leserichtung) und AK-12 für Text außerhalb des
Rands, in ausgeschalteten Ebenen und auf gedrehten Seiten werden nach V-6 als „im Text“ oder „Grenze“ festgehalten.

## 17. Nicht geprüft (ohne Bildschirm, ohne PDF-Betrachter, ohne echte PDFs)

- AK-53 und AK-56 (Darstellung, Neuzeichnen), die Darstellung von AK-54 (Breite wird ohne Bildschirm gemessen).
- AK-65 [Betrachter]: Stichprobe von 5 Prüf-PDFs in einem echten PDF-Betrachter.
- Verhalten an echten PDFs (Ticketsystem, Wiki, Word, LibreOffice, Browser-Druck, Scanner): Leserichtung, Zeilenumbrüche
  in Werten, Reparaturbedarf, Schriften ohne Zuordnung, Anteil gescannter Seiten (Probelauf, Frage 1 und 2 der
  Anforderung).
- AK-46, soweit eine Prüfung gegen eine aktuelle Schwachstellen-Datenbank Netzzugriff braucht (OWASP-Lauf mit
  NVD-Schlüssel nur mit dem Nutzer); sonst Prüfung von Hand durch security mit Stand.
- Laufzeit auf dem Zielrechner, symbolische Links (wie Stufe 1), „Zuletzt verwendet“ unter Windows (G-4).
- V-14-Grenze: Verbindungen außerhalb von `Socket`/`URLConnection`/Namensauflösung (falls der Selbsttest das zeigt).

## 18. Abweichungen

Von `Plan.md`:

- **A-1 (Kap. 3):** „Export“ einer PDF ist eine Textdatei (aus der Anforderung, D-1).
- **A-2 (Kap. 4):** PDFBox wie vorgesehen; zusätzlich die zwingenden Abhängigkeiten `fontbox`, `pdfbox-io`,
  `commons-logging` (im Plan nicht genannt, von der Freigabe „PDFBox samt nötigen Abhängigkeiten“ gedeckt).
- **A-3 (Kap. 5, 11):** In `io` läuft das PDF-Lesen in einem eigenen Faden (D-17). Lese- und Schreibstellen unverändert.

Von der Anforderung (beim Freigabe-Stopp sichtbar):

- **A-4 (AK-58, D-13):** Stufe-1-Meldungen bleiben für Stufe-1-Fälle wortgleich; für PDF-Quellen gibt es eigene
  Fassungen von M-4, M-7, M-10, M-16 (D-21), weil die Stufe-1-Texte die PDF-Stichworte („200“, „.txt“) und den Weg nicht
  tragen.
- **A-5 (D-6):** Die Stromgrenzen gelten für **alle** Nicht-Bild-Ströme der Datei (auch solche, die nie gelesen
  würden), nicht nur für gelesene; Bild- und Anhangsströme nie. Strenger, einfacher nachweisbar.
- **A-6 (D-12):** Zusätzliche Ablehnungen G-71 bis G-73 (seltene Kompression, strenger Aufbau, externe Ströme).
- **A-7 (AK-7, D-4, D-5):** Präzisierungen: „aufgelöste“ und „entfernte“ Zeichen als zwei Zahlen, unlesbare getrennt;
  Trennstrich-Zeilen zählen auch U+2010, U+2011 und den weichen Trennstrich am Zeilenende.
- **A-8 (AK-17, AK-19, AK-21):** „unlesbar“ umfasst U+FFFD und den privaten Bereich (G-77); „Seite ohne Text“ heißt
  ohne lesbares Nicht-Leerraum-Zeichen; ein `Tj` nur aus Leerzeichen ist ein Zeichenvorgang (M-19, G-66).
- **A-9 (AK-65):** Alle Prüf-PDFs ohne PDFBox gebaut (mehr als 15); dafür ein io-Test-JAR (D-24).
- **A-10 (AK-47):** `DateiWaechterTest` bekommt eine benannte Stelle für `Inflater` in `pdf/PdfEntpacker.java` (Kap. 9).
- **A-11 (AK-56):** Der Text „Datei wird gelesen …“ erscheint nur bei PDF; die anderen Formate behalten „Datei wird
  geprüft …“.
- Streichungen nach D-12: **keine** im Plan. Ob AK-12 für Rand, Ebene und gedrehte Seite als Grenze endet, entscheidet
  die Messung V-6 (von D-12 und AK-12 ausdrücklich zugelassen).

## 19. Risiken

- **R-1** Mein Wissen über die PDFBox-Schnittstelle (V-1 bis V-17) kann veraltet sein; T-1 misst vor jedem Produktcode,
  mit Stopp-Regeln.
- **R-2** Die strenge Vorprüfung lehnt echte Dateien ab (Bytes nach `%%EOF`, ASCII85 aus älteren Werkzeugen, Reparatur
  nötig); gewollt (G-59, G-71, G-72), aber spürbar. Gegenmittel: Probelauf mit echten Dateien (Frage 1 der Anforderung).
- **R-3** Die Vorprüfung ist ein eigener kleiner PDF-Leser (Lexer, Querverweise, Prädiktor); T-3 ist dadurch der
  zweitgrößte Task. Passt er nicht in einen Durchlauf, wird er mit der Hauptsitzung geteilt (Lexer und Gang zuerst,
  Querverweise danach).
- **R-4** Hängen in der Schriftenverarbeitung der Bibliothek ist nicht von außen abbrechbar (G-75).
- **R-5** Leserichtung und Leerzeichen echter PDFs (Tabellen aus Ticketsystemen) können Kontextwort und Wert trennen
  (G-56); nur der Probelauf zeigt das Ausmaß.
- **R-6** Die JAR wird um etwa 5 MB größer (V-15 misst); Startzeit unverändert, weil PDFBox erst beim ersten PDF lädt.
- **R-7** T-7 bündelt Gesamtprüfung und Dokumente; die meisten Gesamttests entstehen schon in T-4 bis T-6. Passt T-7
  nicht in einen Durchlauf: Dokumente als eigener Schritt nach Absprache mit der Hauptsitzung.

## 20. Offene Punkte für die Freigabe

1. **Herunterladen mit Netzzugriff (vor T-1):** einmal `mvn -C verify` online nach der pom-Änderung; Version: die jüngste
   3.0.x beim Herunterladen (Vorschlag 3.0.5, mir ist keine neuere bekannt). Bitte bestätigen, dass `fontbox`,
   `pdfbox-io` und `commons-logging` als zwingende Abhängigkeiten unter die Freigabe vom 11.12.2026 fallen.
2. **Lizenzhinweise nur in der JAR (D-25):** Der Auslieferungsordner bleibt bei zehn Dateien (AK-67); die Lizenztexte von
   PDFBox und commons-logging stehen in `skillshield.jar` unter `META-INF/lizenzen/`, das README nennt sie. Alternative
   wäre eine elfte Datei `Lizenz-PDFBox.txt` (widerspricht AK-67). Empfehlung: in der JAR.
3. **Schwachstellenprüfung (AK-46):** Ein OWASP-Lauf braucht Netz und den NVD-Schlüssel des Nutzers; ohne ihn prüft
   security von Hand und nennt den Stand, sonst „nicht geprüft“.
4. Zur Kenntnis: die Abweichungen A-4 bis A-11 und die neuen Grenzen G-71 bis G-78; aus der Anforderung unverändert
   Frage 1 bis 3 (Probelauf mit echten PDFs empfohlen).
