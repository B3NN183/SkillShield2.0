# Architektur: Datei-Import, Stufe 2: PDF-Dateien (`datei-import-pdf`)

Status: vom Nutzer am 14.12.2026 freigegeben. Nachträge vom 14.12.2026 nach T-1 und T-2 (Kap. 21, N-1 bis N-16), nach
der security-Prüfung von T-3 (N-17 bis N-22), nach der security-Prüfung von T-4 Teil a (N-23 bis N-30), nach den
Prüfungen von T-4b (N-31 bis N-39), nach den Prüfungen von T-5 (N-40 bis N-50) und vom 15.12.2026 nach T-6 (N-51 bis
N-55); sie gehen dem Text davor vor, wo beide sich widersprechen, und die betroffenen Stellen sind mit „(N-n)“
nachgezogen. Die Entscheidung zur Schriftressource (N-29) hat der Nutzer am 14.12.2026 mit Weg (a) getroffen (Kap. 20).
T-5 ist umgesetzt; reviewer und security haben im 3. Durchlauf **FAIL** gemeldet; der Nutzer hat am 14.12.2026
entschieden „So abnehmen, als Grenze“ (G-94, N-42). T-6 ist abgenommen (Commit `88de67c`, N-51). Grundlage:
`anforderung.md` (AK-1 bis AK-70, D-1 bis D-13, M-19 bis M-22, G-52 bis G-70, OF-1 bis OF-8, S-1 bis S-6),
`messung-t1.txt`. Bezugsstand der Freigabe: Commit `ae148c1`. Die Entscheidungen hier zählen ab D-14 weiter, neue
Grenzen ab G-71. **(V-n)** = Vermutung über die Bibliothek oder den Bestand; T-1 hat sie gemessen (Ergebnis in
`messung-t1.txt`, Folgen in Kap. 21). Einzige neue Bibliothek: Apache PDFBox mit ihren zwingenden Abhängigkeiten
(Freigabe des Nutzers vom 11.12.2026, Version am 14.12.2026). Kein neues Build-Plugin.

## 1. Lösungsansatz

Eine PDF-Datei geht denselben Weg wie eine Textdatei der Stufe 1 (eine Einheit, D-2), mit einem anderen Leser davor.
Die Bytes kommen aus der vorhandenen Lesestelle. Danach prüft eine **eigene Vorprüfung ohne Bibliothek** den Aufbau
der Datei streng (Kopf, Ende, Querverweise, Verschlüsselung, externe Ströme) und entpackt jeden Strom, den die
Bibliothek später entpacken könnte, mit einem eigenen Zähler (16 MiB je Strom, 32 MiB gesamt). Wo die Vorprüfung eine
Datei anders lesen könnte als PDFBox, wird abgelehnt (N-18). Erst eine Datei, die diese Prüfung besteht, bekommt PDFBox
zu sehen, und zwar **nur als Bytes** und **nur in einer Klasse** (`PdfLeser`). PDFBox liest streng (ohne Reparatur);
der Leser prüft danach den Objektgraphen auf Widersprüche (Selbstverweise, Seitenbaum mit `/Parent`, Seitenmaß,
Ressourcen-Kreise, ungezählte Ströme an entpackten Stellen; N-2, N-17, N-25) und führt nur zwei eigene Durchgänge über
die Seiten aus: einen Zeichen-Durchgang (zählt Bilder, Zeichnungen und Bildfläche, ohne ein Bild zu entpacken) und
danach einen Text-Durchgang (Unterklasse des Text-Extraktors, mit selbst geführten Ressourcen, N-31); vor jedem
Inhaltsstrom zählt eine eigene Operanden-Zählung (N-41). Der gelesene Text wird nach D-4 bereinigt, die Seiten werden
mit einer Leerzeile verbunden, und der Text geht wie eingefügter Text an die `Sitzung`. Gespeichert wird genau
Bereich 3 als `.txt` in UTF-8 ohne Kennung; die Rückübersetzung ist die vorhandene für Textdateien. Das Lesen läuft in
einem eigenen Arbeitsfaden mit Frist (60 s); Protokollausgabe der Bibliothek ist abgeschaltet, Systemschriften werden
nie gesucht.

```
Oberfläche (ui)                       skillshield-io                                             Datei
Datei öffnen --Pfad--> Dateien.laden(Dateiquelle .pdf)
                         -> AnwenderdateiLesestelle.lesen (<= 10 MiB + 1 Byte)          <-- Quelle (nur lesen)
                         -> pdf.PdfDatei.lesen(bytes)   [Arbeitsfaden, Frist 60 s]
                              1. PdfVorpruefung (PdfLexer, PdfEntpacker; ohne Bibliothek)
                                   -> Befund: Menge der ungezählten Ströme (N-17)
                              2. PdfLeser (einzige Klasse mit PDFBox; nur byte[])
                                   Graph-Prüfungen, Zeichen-Durchgang, Text-Durchgang, Zählen
                                   (PdfOperanden, PdfBudget, PdfGlyphen, PdfZahlen ohne Bibliothek)
                              3. PdfBereinigung (D-4, D-5), Seiten verbinden, PdfEinordnung
                       <- GeladeneDatei (Text, Dateibericht mit PDF-Zahlen)  -- Bytes überschrieben
Sitzung: Scan, Tabelle, Auswahl, Bereich 3 (unverändert wie bei .txt)
Datei speichern --> Rückfrage (D-11) --> Dateien.pseudonymisiert -> UTF-8 (Bereich 3)
                         -> AnwenderdateiSchreibstelle (Ziel .txt)                       --> Ziel .txt
Datei zurückübersetzen: .txt wie Stufe 1; .pdf -> M-22
```

## 2. Ist-Stand (gelesen, Stand vor T-1)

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
  `de.skillshield.io.office|text|export`. `LeseStellenTest` sperrt Lesewege (darunter `getResourceAsStream`) außerhalb
  benannter Dateien (N-29).
- Enforcer: Positivlisten (`exclude *` plus `includes`) nur in `skillshield-ui` und `skillshield-app`; io hat nur die
  Modulrichtung. `PomPluginlisteTest` friert die Plugin-Menge ein (`maven-jar-plugin`, `maven-shade-plugin` sind
  freigegeben). Shade nimmt bei gleichnamigen Einträgen den ersten; `StartbareJarIT` und `PaketInhaltIT` verlangen
  `META-INF/LICENSE` (FlatLaf) in der JAR, `PaketBauSchritt` kopiert sie als `Lizenz-FlatLaf.txt`. T-1 hat bestätigt
  (V-15): Alle drei PDFBox-JARs tragen `META-INF/LICENSE`; ohne D-25 stünde in `Lizenz-FlatLaf.txt` still der Text von
  pdfbox.
- `skillshield-vault` liefert bereits ein Test-JAR, das app benutzt; io hatte keins (Stufe 1 arbeitete mit Kopien).
- Bestandstests, die `.pdf` als „Format nicht unterstützt“ benutzen: Kap. 11.
- `ZweiteJvm` startet eine zweite JVM mit umgelenktem `user.home`, `java.io.tmpdir` und Umgebung (Grundlage für AK-48).

## 3. Entscheidungen

- **D-14: Zwei Stufen, Bibliothek nur in einer Klasse.** Erst die eigene Vorprüfung (ohne PDFBox), dann PDFBox in
  `pdf/PdfLeser`. Begründung: PDFBox entpackt Ströme ohne Größengrenze und Objektströme schon beim Laden (gemessen,
  V-2); AK-33 verlangt einen eigenen Zähler am Entpacken. Die Vorprüfung macht Grenzen, Verschlüsselung und Aufbau
  unabhängig vom Verhalten der Bibliothek nachweisbar. Bibliotheksfreie Teile des Lesers stehen in eigenen
  paketinternen Klassen (N-37, erledigt in T-5: N-46).
- **D-15: Umfang der Vorprüfung (`PdfVorpruefung`, `PdfLexer`, `PdfEntpacker`).**
  1. Kopf an Byte 0: `%PDF-1.0` bis `%PDF-1.7` oder `%PDF-2.0`, danach Zeilenende (M-7). Am Ende: letztes `%%EOF`,
     danach nur Leerraum; davor `startxref` mit einer Zahl (M-7). (PDFBox prüft Kopf und Ende auch streng nicht, V-1.)
  2. **Verschlüsselung zuerst** (AK-18, N-9): Über `startxref`, die `/Prev`-Kette und `/XRefStm` werden **alle**
     Trailer- und Querverweisstrom-Wörterbücher gelesen; ein Schlüssel `Encrypt` (Namen nach Auflösen von `#xx`) in
     irgendeinem davon ergibt M-8, bevor ein Strom entpackt und bevor PDFBox aufgerufen wird (PDFBox entschlüsselt mit
     leerem Kennwort selbst, V-12, und wirft bei Zertifikatsschutz einen `NoClassDefFoundError`). Die Kette hat eine
     Besucht-Menge über die normierte Startstelle; jeder Abschnitt wird nur einmal gelesen (N-18 e).
  3. **Gang über die oberste Ebene**, linear: erlaubt sind nur Leerraum, Kommentare, `n g obj … endobj` (ein Objekt,
     optional mit Strom), `xref`-Abschnitte (strenges 20-Byte-Format), `trailer << … >>`, `startxref n`, `%%EOF`.
     Alles andere ist M-7 (schützt gegen Mischdateien, AK-2). Der Lexer folgt ISO 32000-1 Kap. 7.2/7.3 (Leerraum,
     Trenner, Kommentar, Zahl, Name mit `#xx`, Zeichenfolge mit Klammern und Escapes, Hex-Zeichenfolge, Feld,
     Wörterbuch, `n g R`, `true`/`false`/`null`), Tiefe höchstens 100 (M-7), Objekte höchstens 100 000 (M-10). Strenge
     Formen (N-18, G-87): `#` im Namen nur mit zwei Hexziffern, Zahlen höchstens 18 Stellen, nach `stream` nur LF oder
     CRLF; sonst M-7.
  4. **Ströme:** `/Length` direkt: an Datenbeginn + Länge muss (nach Zeilenende) `endstream` stehen, sonst M-7. `/Length`
     als Verweis: das Ende wird über das nächste `endstream` gesucht und nach dem Gang gegen den Wert des verwiesenen
     Ganzzahl-Objekts geprüft (M-7 bei Abweichung oder wenn das verwiesene Objekt keine Ganzzahl ist, z. B. der Strom
     selbst). `/F`, `/FFilter`, `/FDecodeParms` (externer Strom): M-13 „externe Verweise“. `/Filter`, `/Subtype`,
     `/Type` müssen direkt stehen (sonst M-7, G-72). `/DP` im Stromwörterbuch: M-7; `/DecodeParms` an einem
     ausgewerteten Strom ohne `FlateDecode`: M-7 (N-18 b, c).
  5. **Filterregel (G-71):** Ein Strom ist **Bildstrom**, wenn `/Subtype /Image` oder der letzte Filter ein Bildfilter
     ist (`DCTDecode`, `JPXDecode`, `JBIG2Decode`, `CCITTFaxDecode`, Kurzformen); ein Strom mit `/Type /EmbeddedFile`
     ist **Anhang**. Bild- und Anhangsströme werden **nie entpackt und nie gezählt** (AK-36, AK-31); jeder Filter außer
     `Crypt` ist dort zulässig. Jeder andere Strom (Inhalt, Formular, Schrift, ToUnicode, Objekt-, Querverweisstrom,
     Metadaten, Farbprofil) darf nur keinen Filter oder genau `FlateDecode` (`Fl`) haben; sonst M-7. `Crypt`: M-8.
     **Die Beschriftung allein ist keine Garantie (N-17):** Objekt- und Querverweisströme werden immer entpackt und
     gezählt (eine Beschriftung als Bild oder Anhang dazu ist M-7); die Vorprüfung liefert die Menge der ungezählten
     Ströme, und der Leser lehnt mit M-7 ab, wenn ein solcher Strom an einer Stelle steht, die PDFBox entpacken würde.
  6. **Entpacken mit Zähler:** Jeder Nicht-Bild-Strom mit `FlateDecode` wird mit `Inflater` entpackt (2-Byte-zlib-Kopf
     geprüft, Voreinstellungswörterbuch M-7, dann roher Deflate), Abbruch bei 16 MiB + 1 Byte je Strom bzw. 32 MiB + 1
     Byte gesamt (M-10). Gezählt wird die tatsächliche Ausgabe, nie eine Kopfangabe. Die entpackten Bytes werden nur für
     Objekt- und Querverweisströme behalten (danach verworfen).
  7. **Objektströme** (`/Type /ObjStm`): Kopf (`/N` Paare) und jedes enthaltene Objekt werden mit demselben Lexer
     gelesen (Tiefe, Syntax, keine Ströme darin).
  8. **Querverweise** (schließt eine Parser-Differenz zwischen Lexer und PDFBox): Jeder benutzte Eintrag einer
     `xref`-Tabelle und jeder Typ-1-Eintrag eines Querverweisstroms (PNG-Prädiktoren 10 bis 15 werden dafür selbst
     aufgelöst, TIFF-Prädiktor M-7) muss genau auf den Anfang eines im Gang gesehenen Objekts mit derselben Nummer
     zeigen. **Typ-2-Einträge** müssen auf genau den gezählten Objektstrom an der Stelle zeigen, auf die der geltende
     Querverweis für dessen Nummer zeigt (Typ 1, Generation 0), mit gültigem Index; eine Objektnummer, die in der Datei
     mehrfach vorkommt und von der eine Fassung ein ungezählter Strom ist, ist M-7 (N-24). `startxref`, `/Prev` und
     `/XRefStm` müssen auf einen gesehenen Abschnitt zeigen. Eine Objektnummer ab `/Size` und ein `/Index`-Bereich über
     `/Size` hinaus sind M-7 (N-27). Sonst M-7. `/Size` höchstens 100 000; die Summe der Einträge aller
     Querverweisströme über alle Abschnitte höchstens 100 000 (M-10, N-18 d). Damit kann PDFBox kein Objekt erreichen,
     das die Vorprüfung nicht gesehen hat.
  9. **Grundsatz (N-18):** Wo die Vorprüfung eine Datei anders lesen kann als PDFBox, wird abgelehnt (M-7), nie
     „nach bestem Wissen“ weitergelesen. Bekannter Fall: In einer Klammer-Zeichenfolge, in der auf `)` bei noch offenen
     Klammern ein Zeilenende und dann `/` oder `>` folgt, beendet PDFBox die Zeichenfolge vorzeitig; das ist M-7 (sonst
     ließen sich `/Encrypt` oder `/Filter` verstecken). Derselbe Grundsatz gilt im Leser (N-25: `/Parent`; N-31:
     Ressourcen). Für die Operanden-Zählung im Inhaltsstrom ist er noch nicht erreicht (G-94, N-42).
- **D-16: Was PDFBox ausführen darf.** Laden streng mit `PDFParser(…).parse(false)` aus `byte[]` mit
  `IOUtils.createMemoryOnlyStreamCache()` (V-1, V-5). Danach nur eigene Prüfungen und Durchgänge auf Ebene der
  COS-Objekte oder eigener Unterklassen:
  - **Graph-Prüfungen nach dem Laden (N-2, N-17):** flacher Gang über alle Objekte der Querverweise mit
    Selbstverweis-Prüfung (M-7, G-81; ein Objekt ohne Wert wird übersprungen, N-35); Prüfung der entpackten Stellen
    gegen die ungezählten Ströme der Vorprüfung (M-7, G-86; auch Schriften aus `/ExtGState` und `/UseCMap`, N-26);
    Kreisprüfung über Type3-Schriften und Muster der Seitenressourcen (M-7, G-82).
  - Seitenbaum, Lesezeichen, Namensbäume (`EmbeddedFiles`, `JavaScript`, `Dests`), Feldbaum: **eigene iterative
    Durchläufe** mit Besucht-Menge (Kreis M-7), Tiefe höchstens 50 (M-7), Seiten höchstens 200 (M-10); ein Feld, das
    zweimal im Feldbaum vorkommt, und ein `/Annots`, das kein Feld und nicht `null` ist, sind M-7 (N-44, G-98). `/Count`
    wird **nie zum Zählen** benutzt; der `/Count` der Wurzel muss aber eine Ganzzahl und gleich der selbst gezählten
    Seitenzahl sein, sonst M-7 (N-2, G-80). Breite und Höhe von MediaBox und CropBox jeder Seite höchstens 14 400
    Einheiten, sonst M-10 (N-2, G-79). **Seitenbaum-Strenge (N-25, N-27, N-31, G-88, G-89):** Jeder Knoten ist ein
    Wörterbuch, jeder innere Knoten (auch die Wurzel) trägt `/Type /Pages`, `/Kids` ist ein Feld, jede Box ein Feld aus
    vier Zahlen; jedes Kind trägt `/Parent` (ersatzweise `/P`) identisch mit dem Knoten, aus dessen `/Kids` es kommt, die
    Wurzel trägt kein `/Parent`; sonst M-7.
  - **Operanden-Zählung vor jedem Inhaltsstrom (N-41, G-93, G-94):** `PdfOperanden` (ohne PDFBox) zählt die Token
    zwischen zwei Operatoren (höchstens 10 000, sonst M-10) und die Verschachtelung (höchstens 100, sonst M-7), bevor die
    Bibliothek den Strom parst: alle `/Contents` einer Seite als eine Folge, Formular-XObjekte, Type3-Zeichenprozeduren.
  - **Zeichen-Durchgang (zuerst, über alle Seiten, N-45):** Unterklasse von `PDFStreamEngine` mit Positivliste der
    Operatoren: `q Q cm` (Lage; `q`-Tiefe N-40), Pfad- und Malbefehle `m l c v y h re S s f F f* B B* b b* n W W*`, `sh`,
    `Tj TJ ' "`, `Do`, `BI` (alle nur „Zeichenvorgang gesehen“), `Do`/`BI` für Bilder: Zählung und Fläche aus der
    aktuellen Lage, **ohne** Bild-Objekt, ohne Entpacken; Formulare mit Stapel, Zähler und Nutzungsprüfung; Ressourcen
    selbst geführt (N-31); Glyphengrenze als untere Schranke (Bytes/4, N-45). Alle anderen Operatoren sind ohne Wirkung.
  - **Text-Durchgang (danach):** Unterklasse von `PDFTextStripper`, `setSortByPosition(true)`,
    `setShouldSeparateByBeads(false)`, alle Trenner ausdrücklich auf `\n` oder leer (N-7), Erfassung je Seite über die
    Seiten-Haken (V-9); eine Seite, die nicht aus dem eigenen Seitenbaum stammt, ist M-7 (N-35). **Ressourcen führt der
    Leser selbst** (N-31): für die Seite aus dem eigenen Baum (geerbt über die geprüfte `/Parent`-Kette), für Formulare
    über ihr COS-Wörterbuch, für Type3 über das Schriftwörterbuch; vorhandenes `/Resources`, das kein Wörterbuch ist, ist
    M-7 (G-89). Der Operator `Do` ist ersetzt: nur Formular-XObjekte werden (über das COS-Wörterbuch, ohne ein Bildobjekt
    zu bauen) betreten, mit eigenem Formular-Stapel (Kreis oder Tiefe > 20: M-7) und Zähler (mehr als 10 000
    Formularaufrufe: M-10, N-4); vor dem Betreten wird geprüft, dass das Formular kein ungezählter Strom ist (N-17).
    `q`-Tiefe und offene markierte Inhalte wie im Zeichen-Durchgang (N-40). Farboperatoren
    (`CS cs SC SCN sc scn G g RG rg K k`) werden übersprungen (keine Farbprofile, V-3). Jede Glyphe ohne gültige
    Unicode-Zuordnung wird nicht weitergegeben, sondern gezählt (D-19; bei Type0 mit ToUnicode über die eigene
    Auswertung der CMap, N-5; bei Type0 ohne ToUnicode N-34). Jede Glyphe zählt gegen `MAX_GLYPHEN`, bevor ihre
    Textposition gesammelt wird (N-32). Aufgelöste Zeichen werden am Glyphen-Haken gezählt (N-6, N-33).
  - **Abbruch aus Haken** (Frist, Kreis, Tiefe, Zähler, Zeichenbudget, Glyphengrenze, `q`-Tiefe) immer als ungeprüfte
    Ausnahme, weil PDFBox `IOException` aus Operatoren abfängt und weiterliest (N-3, N-19). Die Frist wird im
    Text-Durchgang je Operator und alle 256 Glyphen geprüft (N-35).
  - Anmerkungen, AcroForm (COS-Weg, V-16), optionale Inhalte, Katalog: nur Lesen von COS-Schlüsseln zum Zählen.
    `/XFA` im AcroForm: M-13 „Formulare (XFA)“. JavaScript „vorhanden“: derselbe flache Gang über alle Objekte, ein
    Wörterbuch mit `/S /JavaScript` oder Schlüssel `/JS` genügt.
  - Nie aufgerufen (Wächter, Kap. 9): Speichern, Darstellen, Drucken, XFA-Auswertung, FDF/XFDF, Anhangsinhalt, Bild
    dekodieren, Entschlüsseln, Laden über Datei oder Pfad.
- **D-17: Zeit und Faden.** `PdfDatei` führt Vorprüfung und Lesen in **einem** eigenen Daemon-Faden aus und wartet
  höchstens bis zur Frist (60 s ab Beginn) plus 2 s Nachlauf. Die Frist wird kooperativ geprüft: in jeder Schleife der
  Vorprüfung, bei jedem Operator beider Durchgänge, alle 256 Glyphen, je Seite, je Knoten der eigenen Durchläufe;
  `Frist.pruefen()` wirft die ungeprüfte Ausnahme `Frist.Abgelaufen`, die `PdfDatei` am Rand zu M-21 macht (N-19). Kehrt
  der Faden trotzdem nicht zurück (Bibliothek hängt intern), meldet `PdfDatei` M-21 und merkt den Faden; solange er lebt,
  wird jede weitere PDF-Datei sofort mit M-21 abgelehnt (keine Stapelung, G-75). Im Faden wird **jedes `Throwable`**
  gefangen (N-9, N-28): `OutOfMemoryError` M-21, jedes andere (auch `StackOverflowError`, `NoClassDefFoundError`,
  `ExceptionInInitializerError`) M-7; nie mit Text oder Ursache. Keine Abbruchtaste (G-63).
- **D-18: Text bilden.** Je Seite der Text in Leserichtung der Bibliothek; Zeilen bleiben (D-5). Leere Zeilen am Anfang
  und Ende einer Seite entfallen (G-78); Seiten ohne Text entfallen; zwischen zwei Seiten steht genau eine Leerzeile
  (AK-9). Die Bereinigung D-4 ist zeichenweise; ihre Längenregel (`PdfBereinigung.laenge(codepoint)`) zählt schon im
  Text-Durchgang mit, so dass beim 1 000 001. bereinigten Zeichen abgebrochen wird (M-5, D-6 „nie mehr als Grenze plus
  ein Zeichen“); davor schützt die Glyphengrenze die Sammlung der Textpositionen (N-32). `\r\n` und einzelnes `\r`
  werden `\n`.
- **D-19: Lesbarkeit, Leere und Bildfläche (präzisiert AK-17, AK-19 bis AK-23).**
  - *Unlesbare Glyphe:* keine Unicode-Zuordnung (leer; bei Type0 mit ToUnicode: Code fehlt in der CMap, N-5; Type0 ohne
    ToUnicode: N-34), oder die Zuordnung besteht nur aus U+FFFD, U+FFFE, U+FFFF oder Zeichen des privaten Bereichs
    (U+E000–U+F8FF, Ebenen 15 und 16). Sie wird entfernt und gezählt (G-77); bei einfachen Schriften wird nie der
    Rohcode als Zeichen ausgegeben.
  - *Seite mit Text:* mindestens ein lesbares Nicht-Leerraum-Zeichen (schon eines verhindert M-19, G-96). *Unlesbare
    Seite:* unlesbar × 10 > (lesbar Nicht-Leerraum + unlesbar) → M-20 mit Zahl der Seiten (verdünnbar, G-97).
  - *Leere Seite:* keine Glyphe (lesbar oder nicht), kein Zeichenvorgang (D-16), keine Anmerkung. *Seite ohne Text, nicht
    leer* (auch nur ein unsichtbarer Rahmen, eine Anmerkung oder ein `Tj` aus Leerzeichen): M-19 mit Zahl (G-66).
  - *Seite mit großem Bild (N-43):* Die Flächen |a·d − b·c| aller Bildaufrufe einer Seite werden aufsummiert und auf die
    Seitenfläche (CropBox, sonst MediaBox) gedeckelt; erreicht die Summe mindestens die Hälfte, ist es eine Seite mit
    großem Bild (G-76). Bilder in Mustern, Type3-Glyphen und Anmerkungs-Erscheinungen zählen nicht (G-95).
  - Reihenfolge: M-19 vor M-20; danach keine Seite oder alle Seiten leer: M-3 (N-2).
- **D-20: Zählregeln des Berichts (AK-7, AK-27).** Bilder = Bildaufrufe (`Do` mit Bild, `BI`) auf allen Seiten, auch in
  Formularen. Links = Anmerkungen `/Link`. Kommentare und Anmerkungen = alle Anmerkungen außer `Link`, `Widget`,
  `Popup`, `FileAttachment`. Formularfelder = Endknoten des Feldbaums plus Waisen-Widgets (Widget-Anmerkung, deren Feld
  nicht im Feldbaum steht, N-44); ausgefüllt = `/V` vorhanden und nicht leer (`/V` konservativ geerbt; bei Waisen das
  eigene `/V`). Anhänge = Einträge des Namensbaums `EmbeddedFiles` plus `FileAttachment`-Anmerkungen (ein Anhang, der an
  beiden Stellen steht, zählt doppelt). Ebenen = Länge von `/OCProperties /OCGs`. Lesezeichen = Knoten der Gliederung.
  Aufgelöste Zeichen = am Glyphen-Haken gezählte Zeichen, die die Bibliothek tatsächlich umformt (N-6, N-33), plus
  D-4 (2); entfernte Zeichen = D-4 (3) und (4) (darunter U+FEFF); unlesbare Zeichen getrennt (D-19). Zeilen mit
  Trennstrich = Zeilen, die **vor** der Bereinigung auf `-`, U+2010, U+2011 oder U+00AD nach Buchstabe oder Ziffer
  enden (der weiche Trennstrich am Zeilenende ist genau die automatische Silbentrennung und wird sonst durch D-4
  unsichtbar).
- **D-21: Meldungen.** `Ablehnung` bekommt am Ende `SEITEN_OHNE_TEXT` (M-19), `TEXT_UNLESBAR` (M-20), `ZU_AUFWENDIG`
  (M-21), `PDF_NICHT_ZURUECK` (M-22); `Teilart` bekommt `FORMULARE_XFA`. Die Texte der Stufe 1 bleiben für die
  Stufe-1-Fälle wortgleich (AK-58): `Texte.ablehnung(DateiAbgelehnt)` ändert sich nur in der Endungsliste von M-1.
  Neu ist `Texte.ablehnung(DateiAbgelehnt, Dateiformat quelle)`: Für die Quelle PDF gibt es eigene Fassungen von
  **M-4** („Die PDF-Datei ist zu groß (höchstens 10 MiB). Längere Dokumente bitte vorher teilen.“), **M-7** (Stufe-1-Text
  plus Weg „neu erzeugen: Als PDF speichern oder Drucken als PDF“), **M-10** („zu viele Seiten oder zu große Inhalte
  (höchstens 200 Seiten …)“) und **M-16** (Stufe-1-Text plus „Bei PDF-Dateien wird als Textdatei (.txt) gespeichert.“).
  `Texte.teilartText(FORMULARE_XFA)` = „Formulare (XFA)“ (N-14). Das Quellformat eines Auftrags liefert die
  paketinterne Methode `DateiAuftrag.quellformat()` (N-51). Wortlaut im Einzelnen: engineer, Stichworte: Anforderung
  „Meldungen“.
- **D-22: Ausgabe und Rückübersetzung.** `Dateiformat.ausgabe()` (PDF → TXT, sonst das Format selbst) bestimmt
  Endung des Ziels, Vorschlag (`pseudonymisiert.txt`) und Filter des Speichern-Dialogs. `Dateien.pseudonymisiert` gibt
  für PDF genau Bereich 3 in UTF-8 ohne Kennung aus (`Textdatei.kodieren(…, UTF8)`). Eine `.pdf` als Quelle der
  Rückübersetzung lehnt die `Sitzung` mit M-22 ab, **bevor** ein Auftrag entsteht (AK-43: nichts geladen, Zustand
  bleibt); `Dateien.zurueckuebersetzt` lehnt eine geladene PDF zusätzlich mit M-22 ab (zweite Sicherung).
- **D-23: Protokoll, Schriften, Zwischenablage der Bibliothek.** Im statischen Initialisierer von `PdfLeser` (vor der
  ersten Nutzung einer PDFBox-Klasse, N-8): JUL-Logger `org.apache.pdfbox`, `org.apache.fontbox`,
  `org.apache.commons.logging` auf `Level.OFF`, ohne Eltern-Handler, mit starker Referenz (V-3 bestätigt); eigener
  `FontMapper` (geschachtelte Klasse in `PdfLeser`, nach der Vorlage `PdfSchriftMapper`), gesetzt über
  `FontMappers.set` (V-4: ein öffentlicher Anbieter ohne Systemschriften ist nicht erreichbar); Laden nur aus `byte[]`
  mit reiner Speicher-Zwischenablage (V-5). Keine Systemeigenschaft wird gesetzt. Die Ersatzschrift (Liberation Sans
  aus der pdfbox-JAR) liest `PdfLeser` per `getResourceAsStream` über die vom Nutzer am 14.12.2026 freigegebene, eng
  benannte Ausnahme in `LeseStellenTest` (Weg (a), N-29, N-36).
- **D-24: Prüf-PDFs ohne Bibliothek, io-Test-JAR.** Alle Prüf-PDFs baut `PdfBaukasten` (io-Testbaum) aus Bytes nach
  ISO 32000-1 (mehr als die 15 aus AK-65). io bekommt ein Test-JAR (vorhandenes `maven-jar-plugin`, Ziel `test-jar`,
  wie in vault); ui und app nutzen es im Test-Scope. Begründung: eine Quelle statt Kopien wie in Stufe 1; die
  pom-Dateien ändern sich wegen PDFBox ohnehin.
- **D-25: Lizenztexte in der JAR unter eigenen Namen.** `META-INF/LICENSE` der startbaren JAR bleibt die von FlatLaf
  (byte-gleich wie heute). Lizenz- und NOTICE-Texte der vier neuen JARs stehen vollständig unter
  `META-INF/lizenzen/pdfbox/{pdfbox,fontbox,pdfbox-io}/…` und `META-INF/lizenzen/commons-logging/…`; die
  Originaleinträge (auch `NOTICE`, `DEPENDENCIES`) werden im Shade-Filter ausgeschlossen, die Kopien kommen über den
  `IncludeResourceTransformer` des vorhandenen Shade-Plugins aus `skillshield-app/src/main/lizenzen/`; `JarLizenzenIT`
  vergleicht sie byte-gleich mit den Einträgen der JARs. Der Auslieferungsordner behält zehn Dateien (AK-67). In T-1
  umgesetzt (V-15).

## 4. Antworten auf die Fragen an den architect

**OF-1 (Machbarkeit je Kriterium, D-12).** Wo PDFBox nicht sicher trägt, übernimmt eine eigene Prüfung oder eine
strengere Ablehnung (Spalte „Messung“ nach T-1):

| Eigenschaft | Lösung | Messung T-1 | Ersatzregel nach D-12 |
|---|---|---|---|
| strenges Lesen ohne Reparatur (AK-25) | Vorprüfung D-15 (Ende, Querverweise, Längen) **und** `parse(false)` | V-1 bestätigt | nicht nötig |
| nur Bytes statt Pfad (AK-47) | `PDFParser` aus `byte[]`, Speicher-Zwischenablage, Wächter | V-5 bestätigt | nicht nötig |
| Bilder zählen ohne Entpacken (AK-36) | eigene `Do`/`BI`-Operatoren, Vorprüfung entpackt keine Bildströme; Nutzungsprüfung N-17 | V-2, V-3 bestätigt (Standardauszug baut gar kein Bildobjekt) | nicht nötig |
| leere Seite / Bild- oder Zeichnungsseite (AK-19 bis AK-21) | Zeichen-Durchgang D-16, Regel D-19 | V-3 bestätigt | nicht nötig |
| Fläche eines Bildes (AK-23) | Lage-Matrix im Zeichen-Durchgang, Summe je Seite (N-43) | V-3 bestätigt | nicht nötig |
| verborgener Text, ausgeschaltete Ebene, gedrehte Seite (AK-12) | Text-Extraktor prüft weder Farbe noch Darstellungsart | V-6: alle zwölf Marken im Text | keine Grenze nötig (N-16) |
| Zählen von Kommentaren, Feldern, Anhängen, Ebenen, Lesezeichen (AK-27) | COS-Schlüssel, eigene Durchläufe | V-16 bestätigt | – |
| Verschlüsselung jeder Art ohne Entschlüsselungsteil (AK-18) | Vorprüfung D-15.2, `Crypt`-Filter; danach `isEncrypted()` | V-12: Vorprüfung zwingend | – |
| XFA (AK-24) | Schlüssel `/XFA` im AcroForm-Wörterbuch (COS) | V-16 bestätigt | – |

**OF-2 (Spuren und Protokoll).** Gemessen (V-4): Schon eine nicht eingebettete Standardschrift lässt PDFBox die
Systemschriften durchsuchen und `{user.home}/.pdfbox.cache` schreiben. Gegenmittel D-23 (eigener `FontMapper`); mit ihm
entsteht nichts in Heim-, Temp-, Arbeitsordner, und die Suchklassen werden nicht geladen. Protokoll (V-3):
`commons-logging` bindet an `java.util.logging`; JUL auf `OFF` → 0 Einträge, 0 Zeichen auf beiden Strömen (vorher kam
ein Schriftname mit Marke auf den Fehlerstrom). Nachweis im Produkt: AK-48, AK-49.

**OF-3 (Zeit und Speicher).** Grenzen für Entpacken, Objekte, Tiefe, Querverweise: Vorprüfung (D-15), also vor der
Bibliothek; dass PDFBox keinen ungezählten Strom entpackt, sichern die Objektstrom-Regel N-24 und die Nutzungsprüfung
N-17/N-26. Seitenbaum, Formulare, Gliederung, Namensbäume: eigene Durchläufe und Zähler (D-16). Inhaltsströme:
Operanden-Zählung (N-41) und `q`-Tiefe (N-40); die Operanden-Zählung ist umgehbar (G-94, vom Nutzer angenommen). Zeit:
eigener Faden mit kooperativer Frist und harter Wartegrenze (D-17). Speicher: Eingabe ≤ 10 MiB, entpackt ≤ 32 MiB,
Glyphen ≤ 2 000 000, Text ≤ 1 000 000 Zeichen; `OutOfMemoryError` im Faden wird M-21. Das Produkt setzt mindestens
1 GiB Heap voraus (N-32, G-90). Ein Abbruch der Bibliothek von außen ist in Java nicht möglich; das Restrisiko
„Bibliothek hängt intern“ ist G-75.

**OF-4 (Bytes statt Pfad, Wächter).** Die Lesestelle bleibt die einzige Leserin von Anwenderdateien. Ein neuer Wächter
hält fest: Namen aus `org.apache.pdfbox`, `org.apache.fontbox`, `org.apache.commons.logging` stehen im Produkt nur in
`pdf/PdfLeser.java`; dort genau ein Ladeaufruf mit `byte[]`, keine Datei-, Pfad-, Temp- oder Speicher-Methoden (Liste
Kap. 9). Ein Test in app liest dafür die Quellen aller fünf Module. `LeseStellenTest` hat genau eine benannte Ausnahme
für das Lesen der Ersatzschrift (N-29, N-36).

**OF-5 (Bereinigung und Zeilen).** Gemessen (V-6): Mit `setSortByPosition(true)` stehen Beschriftung und Wert einer
Tabellenzeile in einer Zeile mit genau einem Leerzeichen (AK-10), Kopf- und Fußzeilen an ihrer Stelle (AK-11). Die
Einstellung „überlappende Dubletten unterdrücken“ bleibt an: Sie entfernt nur eine Glyphe, wenn dasselbe Zeichen an
fast derselben Stelle schon steht; verdeckter **anderer** Text geht nicht verloren (AK-12). Die Bibliothek löst
Ligaturen und Präsentationsformen selbst auf und schreibt Zeilen- und Seitenende mit CRLF; Folgen N-6, N-7, N-33.

**OF-6 (Zahlen aus D-6).** Werte bleiben. Gemessen (V-17): Faktor 1,2 bis 3,2, 200 Seiten unter 2 s.

**OF-7 (Version, Abhängigkeiten).** Kap. 12. Keine nicht zwingende Bibliothek nötig; die optionalen Teile (Bouncy Castle
für Entschlüsselung, JBIG2, JAI) sind nicht eingebunden.

**OF-8 (Prüf-PDFs ohne Bibliothek).** `PdfBaukasten` schreibt PDF-Syntax nach ISO 32000-1 (Kap. 7.5 Dateiaufbau, 7.3
Objekte, 7.4 Filter, 8/9 Inhaltsströme und Schrift, 12 Interaktives): Kopf, Objekte, Inhaltsströme mit `BT/Tf/Td/Tj`,
Standardschrift Helvetica mit `WinAnsiEncoding` und Type0-Schrift (Identity-H, ToUnicode-CMap, nicht eingebettet) für
beliebige Zeichen, Flate mit `java.util.zip.Deflater` (Testcode), Querverweistabelle **oder** Querverweisstrom mit
Objektströmen, inkrementelle Änderung. Böse PDFs entstehen aus einer gültigen Datei durch genau einen Eingriff (Kap.
10). Unabhängiger Lesetest: PDFBox selbst (nur in Testklassen auf der Liste des Wächters) liest jede gültige
Prüfdatei; jede Marke wird vorher an ihrer Stelle in den Bytes bzw. im entpackten Strom nachgewiesen.

## 5. Antworten an security (architektonischer Teil)

- **S-1:** Bombe, Filterketten, Objekt- und Querverweisströme: D-15.5/6; falsch beschriftete Ströme an entpackten
  Stellen: N-17, N-26; doppelte Objektnummern: N-24; Lesedifferenzen zwischen Vorprüfung, Leser und PDFBox: Grundsatz
  N-18, N-25, N-31; Schleifen und Tiefe: D-15.3, D-16, N-40; riesige Zählangaben: nie zum Zählen benutzt, gegen die
  eigene Zählung geprüft bzw. `/Size` und Querverweis-Einträge begrenzt; Seitenmaß begrenzt; Glyphenflut begrenzt
  (N-32); Operandenflut begrenzt, aber umgehbar (N-41, G-94); externer Strom: M-13. Meldungstext: nur Aufzählungswerte
  (D-21), Ausnahmen der Bibliothek werden im Faden gefangen und nie weitergereicht.
- **S-2:** D-23; Prüfung AK-48/AK-49 in zweiter JVM; keine Temp-Datei (Speicher-Zwischenablage, V-5).
- **S-3:** Text gelangt nur über den Text-Durchgang in den Text; Bereinigung entfernt oder ersetzt nur die Zeichen aus
  D-4 (die Bibliothek formt zusätzlich Präsentationsformen um, G-85); Seitentrenner ist `\n`; nichts anderes wird
  eingefügt; die Ausgabe ist Bereich 3 (AK-38). Ein `/ActualText` im Inhaltsstrom ersetzt den sichtbaren Text; der
  Ersatztext ist dann Seitentext und wird geprüft (G-84). Gegenprobe: Lecktest mit 58 Stellen (Kap. 10).
- **S-4:** Keine Aktion, kein JavaScript, keine Schrift- oder Stromdatei wird geöffnet (D-16, D-23, M-13 für externe
  Ströme); Nachweis ohne Netz und ohne Prozess in der zweiten JVM über `NetzHaken` (`InetAddressResolverProvider`), einen
  zählenden `ProxySelector` (nur Testcode) und die Zahl der Kindprozesse (V-14 bestätigt; Lücken der Probe: N-52).
- **S-5:** Kein Reparaturmodus; die Vorprüfung lässt nur Objekte zu, auf die die Querverweise der aktuellen Fassung
  zeigen (D-15.8); verwaiste Objekte älterer Fassungen sind für PDFBox nicht erreichbar. Gemessen (V-1): Die Reparatur
  hätte bei zerstörtem Ende die **alte** Fassung gelesen. Lecktest-Stelle „ältere Fassung“.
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
//   (Dateibericht.zeichensatz bei PDF leer, N-45)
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
    public static final int MAX_SEITEN = 200, MAX_DAUER_SEKUNDEN = 60,
        MAX_SEITENKANTE = 14_400, MAX_FORMULARAUFRUFE = 10_000;     // N-2, N-4
    // MAX_STROM, MAX_STROEME, MAX_OBJEKTE, MAX_TIEFE stehen in PdfVorpruefung und werden nur referenziert (N-20)
    public record Ergebnis(String text, Dateibericht.Pdf bericht) { }   // toString ohne Text
    public static Ergebnis lesen(byte[] bytes) throws DateiAbgelehnt;   // Faden, Frist, Reihenfolge Kap. 8.2
    static Ergebnis lesen(byte[] bytes, Frist frist, Runnable bremse) throws DateiAbgelehnt; }  // Test: AK-35
final class Frist { static Frist ab(long dauerNanos); void pruefen();  // wirft Frist.Abgelaufen (ungeprüft, N-19)
    long restNanos(); static final class Abgelaufen extends RuntimeException { } }
final class PdfVorpruefung {                                        // D-15
    static final int MAX_STROM = 16_777_216, MAX_STROEME = 33_554_432, MAX_OBJEKTE = 100_000, MAX_TIEFE = 100;
    record Befund(Set<Long> ungezaehlteStroeme) { }                 // Objektnummer << 16 | Generation (N-17)
    static Befund pruefen(byte[] b, Frist f) throws DateiAbgelehnt; }
final class PdfLexer { /* Objekt-Lesen ab Position, Tiefe, Namen mit #xx; Werte: Zahl, Name, Text, Feld,
                          Wörterbuch, Verweis, Schlüsselwort; linear, ohne regulären Ausdruck */ }
final class PdfEntpacker { static byte[] flate(byte[] a, int von, int bis, int grenze, long[] gesamt, boolean behalten)
        throws DateiAbgelehnt; }                                    // einziger Inflater außerhalb office
final class PdfLeser {                                              // einzige Klasse mit PDFBox-Namen (≤ 1 200 Zeilen)
    // statischer Initialisierer: Protokoll aus, eigener FontMapper mit Ersatzschrift ERSATZ (D-23, N-8, N-36)
    // private static final class Abbruch extends RuntimeException  // trägt nur die Ablehnung (N-3)
    // MAX_GLYPHEN = 2 * MAX_ZEICHEN (N-32); MAX_CMAP_KETTE = 16, getrennt von MAX_VERWEISKETTE (N-35)
    record Seite(/* int-Zähler je Seite: lesbar, unlesbar, Glyphen, Zeichenvorgänge, Bilder, Bildfläche (gedeckelte
        Summe), Anmerkungen, Trennstrich-Zeilen, aufgelöst, rohCr (Javadoc-begründet) */) { }   // N-45
    record Inhalt(/* Seiten und int-Zähler: Links, Kommentare, Felder, ausgefüllt, Anhänge, Ebenen, JavaScript,
        Lesezeichen */) { }                                         // N-45
    static Inhalt lesen(byte[] b, PdfVorpruefung.Befund v, Frist f) throws DateiAbgelehnt; }  // D-16, N-17
final class PdfBereinigung {                                        // D-4, D-5, D-18; rein, ohne Bibliothek
    static int laenge(int codepoint);                               // Beitrag zur bereinigten Länge (0, 1, 2, 3)
    record Ergebnis(String text, int aufgeloest, int entfernt) { }
    static Ergebnis seite(String roh); static String verbinden(List<String> seiten); }
// ausgelagert in T-5 (N-37, N-46), ohne PDFBox-Namen:
final class PdfGlyphen { }     // D-19, N-6, N-33, N-34 auf Zeichen- und Codeebene
final class PdfBudget { }      // Glyphen, Zeichen, Formularaufrufe, q-Tiefe, markierte Inhalte (MAX_Q_TIEFE = 1 000)
final class PdfZahlen { }      // Zählregeln D-20
final class PdfEinordnung { }  // D-19 Einordnung, Bericht
final class PdfOperanden { }   // N-41: MAX_OPERANDEN = 10 000, Verschachtelung 100, Gesamtdeckel 4 * MAX_STROEME
```

`toString()` aller Records nennt nur Zahlen. Javadoc jeder Klasse nennt die Entscheidungen D-n und Grenzen G-n (AK-69).

### 6.3 `skillshield-ui`

- `logik/Texte`: `formatName(PDF)` = „PDF-Dokument“; `dateiGeladen` mit Seitenzahl bei PDF („Datei geladen:
  PDF-Dokument, 12 Seiten“, AK-55); `dateibericht` mit PDF-Zeilen und festem Satz (AK-7); `ERLAUBTE_ENDUNGEN` mit
  `.pdf`; Fälle M-19 bis M-22; `ablehnung(DateiAbgelehnt, Dateiformat)` (D-21); `teilartText(FORMULARE_XFA)` =
  „Formulare (XFA)“; `HINWEIS_DATEIEN` um die Aussagen aus AK-54 ergänzt; `DATEI_WIRD_GELESEN` („Datei wird gelesen …“,
  nur bei PDF, AK-56); `pdfNichtUebernommenFrage(Dateibericht.Pdf)` (AK-28).
- `logik/Rueckfrage`: `PDF_NICHT_UEBERNOMMEN`. `logik/Dialoge`: `default boolean bestaetigtMitText(Rueckfrage f, String
  text)` (Vorgabe: `bestaetigt(f)`, bestehende Attrappen bleiben; nimmt freien Text, offener Punkt N-52).
- `logik/DateiAuftrag`: paketinterne Methode `quellformat()` (N-51).
- `logik/Sitzung`: Status „wird gelesen“ bei PDF; M-22 vor dem Rückübersetzungsauftrag; Rückfrage D-11 nach
  `OHNE_ERSETZUNG_SPEICHERN` und vor dem Ziel-Dialog; `ausgabe()` für Vorschlag, Dialog und Zielprüfung; Meldungen mit
  Quellformat (D-21). `logik/Dateibedienung`: `officeModus()` über `istOffice()`.
- `swing/DateiAuswahl`: `ENDUNGEN` um `pdf`; `swing/SwingDialoge`: `bestaetigtMitText` (Vorgabe „Abbrechen“, Esc).
- Keine neue Bedienfunktion, kein neues Kürzel (AK-57).

### 6.4 `skillshield-app` und Build

- Kein Produktcode. pom-Änderungen Kap. 12; Shade-Konfiguration D-25; `src/main/lizenzen/` (acht Kopien der
  Lizenztexte); `.gitattributes` (`-text` für die Kopien, N-15). Startweg ohne `-Xmx` unter 1 GiB (N-32, T-7).
- Tests: Kap. 9 und 10.

## 7. Wiederverwendung

`AnwenderdateiLesestelle`, `AnwenderdateiSchreibstelle`, `Dateiquelle`, `Dateiname`, `DateiAbgelehnt`, `Textdatei.kodieren`
(UTF-8), `GeladeneDatei` (Einheit wie Text), `Dateien`-Fassade, der ganze Dateimodus der `Sitzung` (Scan, Tabelle,
Markieren, Bereich 3, Einfrieren beim Speichern, Rückübersetzung `.txt`), `DateiAuftrag`, `DateiStarter`, `Dialoge`-Muster
mit `default`, `Leerraum`, `Sitzung.MAX_ZEICHEN`, `Texte`. Aus T-1 als Vorlagen (Testcode, nicht benutzt): `PdfSchriftMapper`
(FontMapper), `PdfMessEngines` (Text- und Zeichen-Durchgang, CMap-Auswertung, Formular-Stapel und Zähler). In Tests:
`ZweiteJvm`, `DateiProbe`, `SpurenfreiheitIT`, `NetzHaken`, `DateiStandSiegelTest`, `PositivKorporaStandSiegelTest`,
`ReferenzTicketStand` (Pflichtliste), Korpora des Kerns über relative Pfade, `Zufallsdateien`, `Textdateien`, die
Laufzeitmessung aus `DateiLaufzeitTest` (Referenzlauf).

## 8. Sicherheitskonzept

### 8.1 Feste Grenzen (Konstanten; je ein Test an der Grenze und an Grenze + 1)

| Konstante | Wert | Ort | Meldung |
|---|---|---|---|
| `MAX_PDFDATEI` | 10 485 760 Byte | `Dateien` | M-4 (vor dem Öffnen; Lesestelle) |
| `MAX_SEITEN` | 200 Blätter des Seitenbaums | `PdfDatei` | M-10 |
| `MAX_ZEICHEN` | 1 000 000 bereinigte Zeichen inkl. Trenner | `Dateien` (= `Sitzung.MAX_ZEICHEN`) | M-5 |
| `MAX_GLYPHEN` (N-32) | 2 000 000 Glyphen der Datei (2 × `MAX_ZEICHEN`, auch unlesbare und später entfernte) | `PdfLeser`/`PdfBudget` | M-5 |
| `MAX_STROM` | 16 777 216 Byte entpackt je Strom | `PdfVorpruefung` (N-20) | M-10 |
| `MAX_STROEME` | 33 554 432 Byte entpackt gesamt | `PdfVorpruefung` (N-20) | M-10 |
| `MAX_DAUER_SEKUNDEN` | 60 (plus 2 s Nachlauf der Wartegrenze) | `PdfDatei` | M-21 |
| `MAX_OBJEKTE` | 100 000 (Objekte, `/Size`, Summe der Querverweisstrom-Einträge, Knoten der Durchläufe) | `PdfVorpruefung` (N-20) | M-10 |
| `MAX_TIEFE` | 100 (Verschachtelung im Lexer) | `PdfVorpruefung` (N-20) | M-7 |
| `MAX_SEITENKANTE` (N-2) | 14 400 Einheiten (Breite und Höhe von MediaBox und CropBox je Seite) | `PdfDatei` | M-10 |
| `MAX_FORMULARAUFRUFE` (N-4) | 10 000 je Durchgang und Datei | `PdfDatei` | M-10 |
| `MAX_CMAP_KETTE` (N-35) | 16 (Kette über `/UseCMap`), getrennt von `MAX_VERWEISKETTE` (Wert im Code) | `PdfLeser` | M-7 |
| `MAX_Q_TIEFE` (N-40) | 1 000 offene Grafikzustände (über Seite und Formulare); ebenso 1 000 offene markierte Inhalte (über alle Seiten) | `PdfBudget` | M-10 |
| `MAX_OPERANDEN` (N-41) | 10 000 Token zwischen zwei Operatoren; Verschachtelung höchstens 100 (M-7); Gesamtdeckel 4 × `MAX_STROEME` Byte | `PdfOperanden` | M-10 |
| Formular-Tiefe, Baum-Tiefe | 20 bzw. 50 | `PdfLeser` | M-7 |
| Mindest-Heap (N-32) | 1 GiB (Voraussetzung, keine Konstante im Code) | Anleitung, Startweg (T-7) | – |

### 8.2 Feste Prüfreihenfolge (der erste Fehler gewinnt; Tests benutzen Dateien mit genau einem Fehler)

(1) Endung M-1 (ohne Dateizugriff). (2) Lesestelle: normale Datei M-2, Größe M-4 vor dem Öffnen, begrenztes Lesen,
Nachprüfung M-2/M-4. (3) 0 Byte M-3. (4) Kopf M-7. (5) Vorprüfung: Ende und `startxref` M-7; Verschlüsselung über alle
Trailer der Kette M-8 (Kette mit Besucht-Menge); Gang über die oberste Ebene (Syntax und strenge Formen nach N-18, Tiefe
M-7; Objektzahl M-10; je Strom Länge M-7, extern M-13, `Crypt` M-8, `/DP` und `/DecodeParms` ohne Flate M-7,
Filterregel M-7, Beschriftung an Objekt- oder Querverweisstrom M-7, Entpacken M-10/M-7; Objektströme); Querverweise
(Typ-2 auf den gezählten Objektstrom, doppelte Nummer mit ungezählter Fassung, Nummer ab `/Size`, `/Index` über
`/Size`; N-24, N-27) und verwiesene Längen M-7; `/Size` und Summe der Querverweisstrom-Einträge M-10. (6) PDFBox streng
laden M-7, `isEncrypted()` M-8. (6a, N-2) Flacher Gang über alle Objekte: Selbstverweis M-7. (7) `/XFA` M-13
„Formulare (XFA)“. (8, N-27) Seitenbaum-Durchlauf: mehr als 200 Blätter **sofort** M-10; Strukturfehler (fehlt, Kreis,
Tiefe, kein Wörterbuch, innerer Knoten ohne `/Type /Pages`, `/Kids` kein Feld, `/Parent` passt nicht, Box nicht vier
Zahlen, `/Resources` kein Wörterbuch, `/Count` keine Ganzzahl oder ungleich der Zählung) werden **aufgeschoben**;
danach (8a, N-17/N-26) die Nutzungsprüfung der ungezählten Ströme über die gesammelten Seiten M-7; dann der
aufgeschobene Seitenbaum-Fehler M-7; dann Seitenmaß über 14 400 M-10 und Kreis über Type3-Schriften und Muster M-7.
(9) Zählen (Kreis M-7, Knoten M-10, Feld doppelt im Feldbaum M-7, `/Annots` kein Feld M-7; N-44). (10, N-45)
Zeichen-Durchgang über alle Seiten, danach Text-Durchgang; vor jedem Inhaltsstrom die Operanden-Zählung (N-41: über
10 000 Token M-10, Verschachtelung über 100 M-7); in den Durchgängen `q`-Tiefe und markierte Inhalte M-10 (N-40),
Ressourcen-Strenge N-31 M-7, unbekannte Seite M-7, Formular-Kreis und -Tiefe M-7, ungezähltes Formular M-7,
Formularaufrufe M-10, Glyphengrenze M-5, Zeichenbudget M-5. (11) Einordnung: M-19, dann M-20, dann keine Seite oder
alle leer M-3. (12) Bereinigen und Verbinden; nur Leerraum M-3. Jederzeit: Frist M-21, `OutOfMemoryError` M-21, jedes
andere `Throwable` (auch `StackOverflowError`) M-7.

### 8.3 Bedrohungen, Gegenmaßnahmen, Tests

| Bedrohung | Gegenmaßnahme | Test (Prüfstand `BoesePdfs`, Kap. 10) |
|---|---|---|
| Dekompressionsbombe im Inhaltsstrom, auch mit kleiner Längenangabe | eigener Zähler D-15.6, Abbruch bei Grenze + 1 | `bombe-inhalt-17mib`, `bombe-kleine-laenge`, Zähler ≤ Grenze + 1, Abbruch ≤ 10 s (AK-33) |
| Bombe in Objekt-, Querverweis-, Schriftstrom (vor/beim Laden entpackt) | Vorprüfung entpackt **jeden** Nicht-Bild-Strom vor PDFBox; Objekt- und Querverweisströme immer | `bombe-objektstrom`, `bombe-querverweisstrom`, `bombe-schrift` |
| Objektstrom unter doppelter Nummer: gültiger Objektstrom gezählt, danach eine Flate-Bombe mit Bild-Beschriftung unter derselben Nummer, Querverweis zeigt auf die Bombe | Typ-2-Einträge nur auf den gezählten Objektstrom an seiner Stelle; doppelte Nummer mit ungezählter Fassung M-7 (N-24) | Test in T-4a (eigene Datei), M-7 ≤ 10 s, nichts entpackt |
| Bombe in einem Strom, der als Bild oder Anhang beschriftet ist (`/Subtype /Image`, `/Type /EmbeddedFile`, Kette `[/FlateDecode /DCTDecode]`), aber als Seiteninhalt, Formular, Schrift (auch über `/ExtGState /Font`), Zeichenzuordnung oder `/UseCMap` benutzt wird | Vorprüfung liefert die ungezählten Ströme; Leser lehnt sie an entpackten Stellen ab (N-17, N-26, G-86) | `PdfUngezaehltTest` (T-4a statisch, T-4b im eigenen `Do`); M-7 ≤ 10 s |
| Seitenbaum oder Ressourcen, die PDFBox anders sieht als unser Gang (`/Parent` zeigt woanders hin; `/Resources` kein Wörterbuch; Type3-Zeichenprozedur mit eigenen Ressourcen) | `/Parent` muss passen (N-25, G-88); Ressourcen selbst geführt, Abweichung M-7 (N-31, G-89) | Tests in T-4a und T-4b, M-7 |
| Glyphenflut (Millionen Glyphen, auch unlesbare oder später entfernte, auf einer Seite) | `MAX_GLYPHEN` vor dem Sammeln der Textposition (N-32); Mindest-Heap 1 GiB (G-90) | Test in T-4b, M-5 in ≈ 2 s; zweite JVM mit kleinem Heap: offen (N-32) |
| Tiefe Grafikzustände (`q` ohne `Q`) oder offene markierte Inhalte (`BMC`/`BDC`) | `MAX_Q_TIEFE` 1 000 vor dem Kopieren des Zustands, markierte Inhalte 1 000 (N-40, G-92) | Tests in T-5 (markierte Inhalte); `q`-Haken im Text-Durchgang nicht einzeln belegt (N-48) |
| Operandenflut im Inhaltsstrom (riesiges Feld, lange Operandenfolge, tiefe Verschachtelung) | `PdfOperanden` vor dem Parsen der Bibliothek (N-41, G-93) | Tests in T-5; **umgehbar** (`[RRRR…]`, `[[]x[]x…]`, Ende von Klammer-Zeichenfolgen; N-42, G-94, vom Nutzer angenommen); Gesamtdeckel nicht einzeln belegt |
| Lesedifferenz zwischen Vorprüfung und PDFBox (vorzeitig beendete Zeichenfolge, `/DP`, `/DecodeParms` ohne Flate, zirkuläre Querverweiskette, Nummer ab `/Size`) | Grundsatz N-18: Ablehnung | Tests in T-3 |
| Filterketten, Flate in Flate, LZW, RunLength | nur `FlateDecode` einzeln für Nicht-Bild-Ströme (G-71) | `kette-a85-flate`, `flate-flate`, `lzw-inhalt`, `runlength-inhalt` → M-7 |
| viele Ströme über 32 MiB | Gesamtzähler | `viele-stroeme-32mib-plus1` → M-10, `…-genau` → geladen |
| Bild mit riesigen Maßen oder Bild-Bombe; Anhang-Bombe | Bild- und Anhangsströme nie entpackt, `Do`/`BI` ohne Bild-Objekt | `bild-100000`, `bild-bombe`, `anhang-bombe-nie-entpackt` → geladen ≤ 5 s, Zähler 0 Bildbytes (AK-36) |
| Schleife im Seitenbaum (auch Ring über drei Knoten), Kreis in Formularen | eigene Durchläufe mit Besucht-Menge bzw. Formular-Stapel | `seitenbaum-kreis`, `seitenbaum-ring`, `formular-kreis`, `formular-gegenseitig` → M-7 ≤ 30 s |
| Objekt verweist auf sich selbst (benutzter oder unbenutzter Schlüssel) | Selbstverweis-Prüfung (N-2, G-81); verwiesene Länge in der Vorprüfung | `selbstverweis`, `selbstverweis-annots`, `selbstverweis-extgstate`, `selbstverweis-laenge` → M-7 |
| Kreis zwischen Schriften und Mustern | Kreisprüfung über Type3-Schriften und Muster (N-2, G-82) | `schrift-muster-kreis` → M-7 |
| Verzweigungsgeflecht von Formularen ohne Kreis | Zähler der Formularaufrufe (N-4) | Test mit Geflecht 12 × 3 → M-10 |
| Verschachtelung 10 000 Ebenen (Objekt, Objektstrom, Inhaltsstrom) | Lexer-Tiefe 100; im Inhaltsstrom Operanden-Verschachtelung 100 (N-41), sonst `StackOverflowError` → M-7 (V-10) | `tiefe-objekt`, `tiefe-objektstrom`, `tiefe-inhalt` |
| Seitenzahl 2 147 483 647, Querverweis mit 1 Mio. Einträgen, negative Länge, riesige Seitengröße | `/Count` gegen Zählung (N-2); `/Size` und Einträge ≤ 100 000; Längenprüfung; Seitenmaß ≤ 14 400 (N-2) | `seitenzahl-riesig` (M-7), `xref-eine-million` (M-10), `laenge-negativ` (M-7), `seite-riesig` (M-10), ≤ 30 s (AK-34) |
| Hängen der Bibliothek | Frist kooperativ (je Operator, alle 256 Glyphen), harte Wartegrenze mit 2 s Nachlauf, Sperre bei hängendem Faden (G-75) | `bremse` im Test (AK-35); Programm bedienbar |
| JavaScript, Aktionen beim Öffnen, Starten, Absenden, GoToR, URI | nie ausgeführt (keine Aktions-API benutzt), nur gezählt | `aktionen-nie-ausfuehren`; kein Kindprozess, keine Verbindung, Quelle byte-gleich |
| externer Strom oder externer Filter (`/F`, `/FFilter`) | M-13 „externe Verweise“ in der Vorprüfung | `extern-strom`, `externer-filter`; Marke nirgends (AK-30) |
| nicht eingebettete Schrift → Systemschriftsuche, Zwischenspeicher | D-23 | AK-48 in zweiter JVM |
| Mischdatei (Bytes vor `%PDF-`, ZIP/Office mit `.pdf`, Daten nach `%%EOF`) | Kopf an Byte 0, strenge oberste Ebene, nur Leerraum nach `%%EOF` | `kopf-1-byte-davor`, `kopf-zip`, `kopf-docx`, `kopf-xlsx`, `ende-daten-danach`, `ende-zip-nach-eof`, `muell-zwischen-objekten` → M-7 |
| Verschlüsselung (RC4, AES-128/256, nur Berechtigung, Zertifikat), auch `/Encr#79pt`, im Querverweisstrom, nur im älteren Trailer | D-15.2 vor jedem Entpacken und jedem PDFBox-Aufruf; `Crypt`; `isEncrypted()`; Faden fängt `Throwable` | `verschluesselt-*`, `verschluesselt-name-mit-hex`, `verschluesselt-*-xrefstrom`, `verschluesselt-nur-aelterer-trailer`, `crypt-filter` → M-8, Marke nirgends (AK-18) |
| Reparatur liest Altes oder Verwaistes | kein Reparaturmodus; Querverweis-Prüfung D-15.8 | `xref-zerstoert`, `zwei-fassungen-zerstoert`, `zwei-fassungen` (AK-25, AK-26) |
| Parser-Differenz eigener Lexer ↔ PDFBox (verstecktes Objekt in Bilddaten) | Querverweise müssen auf gesehene Objektanfänge zeigen | `objekt-in-bilddaten` → M-7 |
| Klartext in Meldungen, Protokoll, Strömen, `toString` | nur Aufzählungswerte; JUL aus; Ausnahmen gefangen | AK-37, AK-49, AK-52 |
| Farbprofile (ICC) als Angriffsfläche des JDK | Farboperatoren übersprungen (D-16) | `farbprofil-kaputt` lädt ohne Fehler |

### 8.4 Weitere Punkte

- **Original:** nur gelesen (Lesestelle), nie an die Bibliothek als Pfad gegeben.
- **Kein Klartext außerhalb des Arbeitsspeichers:** keine Temp-Datei, kein Schriftenspeicher, keine Protokollzeile.
- **Ausgabe:** genau Bereich 3 als UTF-8; keine Metadaten, keine Seitenmarken (S-3).
- **Laufzeit:** alle eigenen Schritte linear in der Eingabe (Lexer vorwärts, Suche nach `endstream` vorwärts ohne
  Rücksprung, Entpacken begrenzt, Selbstverweis-, Nutzungs-, `/Parent`- und Kreisprüfung je Objekt einmal,
  Operanden-Zählung einmal je Strom, Bereinigung zeichenweise); kein regulärer Ausdruck (Wächter).

## 9. Wächter (erweitert, nie gelockert)

- **Neu `PdfWaechterTest` (io):** in `pdf/PdfLeser.java` genau ein Ladeaufruf aus `byte[]`; vorhanden: die drei
  JUL-Abschaltungen, `FontMappers.set` mit dem eigenen Mapper im statischen Initialisierer, `parse(false)`,
  `createMemoryOnlyStreamCache`; verboten: `File`, `Path`, `Files.`, `RandomAccessReadBufferedFile`, `MemoryMapped`,
  `TempFile`, `ScratchFile`, `setupMixed`, `.save(`, `PDFRenderer`, `Printer`, `getXFA(`, `PDXFAResource`, `FDF`,
  `XFDF`, `getEmbeddedFile`, `PDImageXObject`, `getImage(`, `createInputStream(`, `toByteArray(`, `decrypt`,
  `StandardDecryptionMaterial`, `FileSystemFontProvider`, `java.net`, `ProcessBuilder`, `Runtime`, `Desktop`,
  `System.out`, `System.err`, `printStackTrace`. Selbsttests. Obergrenze 1 200 Zeilen für `PdfLeser.java` (N-37;
  nach T-5: 1 188, N-46).
- **Neu `PdfBibliothekWaechterTest` (app, liest `../skillshield-*/src`, N-12):** `org.apache.pdfbox`,
  `org.apache.fontbox`, `org.apache.commons.logging` kommen in den Hauptquellen aller fünf Module nur in
  `skillshield-io/…/pdf/PdfLeser.java` vor; in Testquellen nur in diesen benannten Dateien: io (Paket
  `de.skillshield.io.pdf`) `PdfSchriftMapper`, `PdfMessHilfe`, `PdfMessEngines`, `PdfVorabMessungTest`,
  `PdfVorabKorpusMessungTest`, `PdfPruefLese`, `PdfBaukastenSelbstpruefungTest`, `PdfSchriftMapperWaechterTest`; app
  `PdfSpurenMessung`, `PdfSpurenMessungIT`. Jede weitere Datei ist ein Verstoß. `de.skillshield.io.pdf` wird in ui und
  app nicht importiert.
- **`PdfSchriftMapperWaechterTest` (io, aus T-1, verschärft in T-4a, N-12):** erkennt als Ladeaufruf auch `new
  PDDocument(` und die Erzeugung von Dokumenten oder Durchgängen über Unterklassen und Hilfen aus `PdfMessEngines` und
  `PdfMessHilfe`; Selbsttest mit genau dem Fall aus dem security-Hinweis zu T-2.
- **`DateiWaechterTest` (io), Erweiterung mit Begründung:** Liste der neuen Klassen um die Klassen von `pdf`
  (einschließlich der in T-5 ausgelagerten `PdfGlyphen`, `PdfBudget`, `PdfZahlen`, `PdfEinordnung`, `PdfOperanden`);
  `java.util.zip` zusätzlich genau in `pdf/PdfEntpacker.java`, dort nur `Inflater` und `DataFormatException`, genau
  einmal `new Inflater(true)`; die Regel „kein `Inflater` sonst“ bekommt genau diese eine benannte Datei. Begründung:
  AK-33 verlangt einen eigenen Zähler am Entpacken; die Regel „Entpacken nur mit `Inflater` und Zähler“ bleibt, es kommt
  eine benannte Stelle hinzu. Alle übrigen Regeln wortgleich; die Regel ohne regulären Ausdruck gilt auch für `pdf`.
- **`LeseStellenTest` (io), Ausnahme nach Weg (a) (N-29, N-36):** `getResourceAsStream` ist genau in
  `pdf/PdfLeser.java` erlaubt, genau einmal, mit der festen Konstante `ERSATZ` als Ressourcenname; vor der Prüfung werden
  Unicode-Escapes aufgelöst sowie Kommentare und Zeichenketten entfernt; der Bezeichner `ERSATZ` kommt in
  `PdfLeser.java` genau zweimal vor (Festlegung und Aufruf). Selbsttests (zweiter Aufruf, anderer Name, andere Datei,
  versteckt per Escape). Alle übrigen Regeln wortgleich. Umfang der Nutzerfreigabe vom 14.12.2026 unverändert.
- **Unverändert:** `QuelltextWaechterTest` (ui, app), `ArchitekturRegelnTest`, `LogikArchitekturTest`,
  `DateiauswahlWaechterTest`, `KernQuellenSiegelTest`, Siegeltests, `PomPluginlisteTest`.
- **`SpurenfreiheitIT`/`DateiProbe` (app):** neue Fälle mit echten Prüf-PDFs (nicht eingebettete Schriften, Fehlerfälle,
  Abbruch); zusätzlich Netz- und Prozesshaken in der zweiten JVM (`NetzHaken`, nur Testcode; Lücken der Probe sind
  offen, N-52). `ZweiteJvm` bleibt unverändert.

## 10. Prüfstand und Testkonzept

Der Prüfstand entsteht in T-2 vor jeder Lese-Logik und wird mit SHA-256 über alle erzeugten Bytes und die
Sollwert-Zeilen eingefroren (`PdfPruefstandSiegelTest`). **Ein Treffer im Prüfstand ändert das Produkt, nie den
Prüfstand.** Alle Daten sind erfunden; Marken haben die Form `lecktest-NN@example.org` wie im eingefrorenen Prüfstand
(N-13, N-22); keine Datei ist eine Ressource echter Herkunft; feste Erzeugerangaben, festes Datum, keine Angaben eines
Rechners. Tests, die nach dem Einfrieren dazukommen (z. B. N-17, N-18, N-24 bis N-27, N-31, N-32, N-34, N-40, N-41),
bauen ihre Dateien mit `PdfBaukasten` in der eigenen Testklasse und ändern den eingefrorenen Prüfstand nicht.

- **`PdfBaukasten` (io-Testbaum, ohne PDFBox, D-24):** Seiten mit Textzeilen (Lage, Schrift, Größe, Farbe,
  Darstellungsart), Tabellen, Kopf-/Fußzeilen, Formular-XObjekte (Kasten), Bilder (XObjekt mit Maßen, Filter, Daten;
  Inline-Bild), Pfade, Anmerkungen (Link, Text, FreeText, Stamp, Popup, FileAttachment, Widget), AcroForm mit Feldern
  und Werten, XFA, Anhänge (auch PDF in PDF, auch mit Kennwortkennung), Ebenen (an/aus), Gliederung, JavaScript
  (Namensbaum, OpenAction, Feldaktion), Info und XMP, Seitenbezeichnungen, benannte Ziele, Strukturbaum mit Alt-Text und
  `ActualText`, Signaturfeld mit Beschriftung, `/Rotate`, MediaBox/CropBox, inkrementelle Änderung, Querverweistabelle
  oder -strom mit Objektströmen, Ligaturen und Sonderzeichen über ToUnicode, Verschlüsselung (`PdfVerschluesselung`).
- **`BoesePdfs` (121 Dateien):** je Datei genau ein Sollwert (`M-n` oder `GELADEN` nur für gültige Grenzdateien und nie
  entpackte Bilder/Anhänge), eine **Stufe** (`LESESTELLE`, `VORPRUEFUNG`, `LESER`, `EINORDNUNG`, `KEINE`; Bedeutung
  N-1), eine Frist (30 s, Bomben und Ströme 10 s, Bilder 5 s), Zwilling und Nachweis. Gruppen: Kopf, Ende, Querverweis,
  Länge, Seitenbaum und Aufbau, Verschlüsselung, Formular/extern, Bomben, Filter, Stromgrenzen, Bilder, Seiten
  (M-19/M-3), Schriften (M-20), Grenzpaare (Größe, Seiten, Zeichen, `/Size`, Lexer-Tiefe, Baum-Tiefe, Formular-Tiefe),
  Selbstverweise, Vorprüfungs-Aufbau, Bild in CropBox.
- **`PdfLeckStellen` (58 Stellen, AK-29):** Seitentext (sichtbar, Kopf, Fuß, Tabelle, Kasten, weiß, unsichtbar, Größe 1,
  außerhalb des Rands, hinter Bild, ausgeschaltete Ebene, gedrehte Seite, `ActualText` im Inhaltsstrom) → ersetzt; Info,
  XMP, Lesezeichen (auch UTF-16), Link-Ziel, Kommentare, Popup, Freitext, Stempel, Feldname/-wert/-erscheinungsbild,
  Anhänge (auch PDF, auch mit Kennwort, Anhang-Anmerkung), JavaScript, Schriftname, Seitenbezeichnung, benanntes Ziel,
  Alt-Text, `ActualText` im Strukturbaum, Ebenenname, ältere Fassung, Bildname/-metadaten/-inhalt, Vorschaubild,
  Signatur, Quell-Datei- und Ordnername → nicht übernommen; verschlüsselt, beschädigt, extern, XFA → abgelehnt (M-7,
  M-8, M-13).
- **`PdfFehlalarmKorpus` (AK-60):** ≥ 30 PDFs, zusammen ≥ 100 Seiten ohne schützenswerte Werte; T-2 prüft den Text
  selbst mit dem Scanner (0 Funde).
- **`PdfKorpusSaetze` (AK-14, AK-59):** Referenz-Ticket und alle Positiv- und Negativkorpora, ein Satz je Zeile
  (Seite 4 000 breit, 1 000 Zeilen), dazu Fassungen mit Ligaturen, geschützten Leerzeichen und weichen Trennstrichen.
- **`ReferenzTicketPdf` (AK-61 bis AK-63):** Fließtext, Tabelle, Umbruch nach 60 Zeichen.
- **`ZufallsPdfs` (AK-42):** 100 Dateien, Startzahl `20261213L`.
- **Selbstprüfung `PdfBaukastenSelbstpruefungTest`, Lesehilfe `PdfPruefLese`:** Jede gültige Prüfdatei liest PDFBox
  (direkt, als unabhängiger Leser) ohne Fehler; jede böse Datei trägt genau ihren einen Fehler.
- **Vergleich alt gegen neu (AK-58):** vorhandene Siegel plus `DateiAusgabeSiegelTest` (io, 13 Gruppen) und
  `MeldungenSiegelTest` (ui) aus T-1.
- **Fundgleichheit (AK-59):** Der bereinigte Text der Korpus-PDFs, an `\n` getrennt, ist zeichengleich die Satzliste
  (in T-1 mit dem Standardauszug 5 758 von 5 758 Sätzen); der Scan je Zeile ergibt dieselben Funde wie je Satz.
- **Laufzeit (AK-64):** Verhältnis zum Scan desselben Textes auf demselben Rechner; ein Test mit `bremse` zeigt, dass
  die Prüfung anschlägt. `LaufzeitUnterLastTest` und `Laufzeitvergleich.K_PFAD_SCANNER` bleiben unberührt.
- **Alle Tests** schreiben nur in `@TempDir` oder `target`.

## 11. Bestandstests, die sich zwangsläufig ändern

Kein Test entfällt, keiner wird schwächer; die alte Absicht bleibt erhalten.

1. `AblehnungTest` (io, T-4a/T-5): Namensliste 18 → 22, `Teilart` 7 → 8; Zeile 85 löst M-1 mit `a.png` statt `a.pdf` aus.
   Zwei Altzeilen über 120 Zeichen (22/23) bricht T-7 um, sofern sie es noch sind (N-50, N-55).
2. `DateiformatTest` (io, T-5): `a.pdf` aus `ABGELEHNT` in die angenommenen Endungen; Wertliste um `PDF`; die
   Pfad-Beispiele mit `.pdf` (Zeilen 92/93) behalten ihre Erwartung oder bekommen eine andere abgelehnte Endung.
3. `DateienTextTest` (io, T-5) Zeile 573: `x.pdf` → `x.png` (M-1 bleibt Prüfziel). Zeile 142 ff. (`%PDF-` in Textendung
   M-6) bleibt unverändert.
4. `DateiBekannteGrenzenTest.bekannteGrenzeG14_…` (io, T-5): ohne `a.pdf`, neuer Name
   `bekannteGrenzeG14_bilderWerdenAlsFormatAbgelehnt`; dazu der Eintrag in `DateiGrenzenVollstaendigTest` (app, T-5).
5. `SitzungDateiTest:144`, `DateiMeldungenTest:172`, `DateiAblaufTest:225` (ui, T-5): die Datei für „Format abgelehnt“
   wird `.png`; die PDF-Fälle kommen als neue Tests dazu.
6. `DateiWaechterTest` (io, T-3, T-4a, T-5): Kap. 9. `PdfSchriftMapperWaechterTest` (io, T-4a): Kap. 9 (verschärft).
   `LeseStellenTest` (io, T-4a): eine benannte Ausnahme nach Weg (a), verschärft in T-4b (N-36).
7. `DateiMeldungenTest` (ui, T-4a, T-6): Matrix um M-19 bis M-22 und die PDF-Fassungen; M-1-Stichworte mit `.pdf`.
8. Pom-Positivlisten (ui, app, T-1): je vier Einträge (AK-45). Erledigt.
9. `SpurenfreiheitIT`/`DateiProbe` (app, T-6): die bisherige „PDF“-Quelle (`%PDF-1.4`, nur Kopf) wird als Fall
   „abgelehntes Format“ eine `.png`-Datei; PDF-Fälle neu; `erwarteteZiele` berücksichtigt `.txt`-Ziele aus PDF-Quellen.
10. Tests auf `HINWEIS_DATEIEN`, `ERLAUBTE_ENDUNGEN` und `DateiAuswahl.ENDUNGEN` (V, T-6): Stichworte bzw. Liste ergänzt.
11. `ErsteSchritteTest` Punkt 7, `DokumenteWiderspruchsfreiTest` (PDF jetzt unterstützt; „PDF und Screenshots“ wird
    alte Aussage), `DateiAnleitungTest` (Stichworte, Beispiele; PDF als siebtes Format, Stolperdraht
    `values().length == 7`), `DateiGrenzenVollstaendigTest` (G-52 bis G-98) (app, T-7).
12. Tests von T-3, die `PdfVorpruefung.pruefen` als `void` aufrufen (T-4a, N-17): Rückgabe `Befund` wird ignoriert oder
    geprüft; keine Erwartung entfällt.
13. **Zwischenstand bis T-7 (N-30):** `DateiAnleitungTest` ist bis T-7 auf die Meldungen M-1 bis M-18 begrenzt; ein
    Stolperdraht-Test schlägt an, sobald die Anleitung eine Meldung ab M-19 nennt oder die Begrenzung nicht mehr nötig
    ist. T-7 hebt die Begrenzung auf und entfernt den Stolperdraht. `DateiGrenzenVollstaendigTest` lässt im Paket `pdf`
    bis T-7 nur Grenztests bis G-87 zu; die Grenztests für G-88 bis G-98 und der volle Abgleich mit Anforderung,
    Architektur, Anleitung und README folgen in T-7 (N-38, N-50).
14. `DateibedienungTest.derVorschlagNenntNurEndungUndAllgemeinenNamen` (ui, T-6): um den PDF-Vorschlag mit Endung `.txt`
    ergänzt (AK-40); außerhalb der ursprünglichen Liste, vom reviewer als berechtigt bewertet (N-51).

**Regel für unerwartete Fälle:** Schlägt ein anderer Bestandstest an, prüft der engineer, ob die Ursache allein ein
**hinzugefügtes** Element ist (neuer Aufzählungswert, neue Endung, neuer Text, neue Abhängigkeit in der JAR) und jede
alte Erwartung als Teil der neuen erhalten bleibt. Ja: Erwartung ergänzen, Kommentar `Erweitert durch
datei-import-pdf T-n`, einzeln im Bericht. Nein (veränderter Fund, veränderte Ausgabe eines Stufe-1-Formats, veränderter
Stufe-1-Meldungstext, gelockerter Wächter, geänderte Reihenfolge): **anhalten** und der Hauptsitzung melden.
`LaufzeitUnterLastTest`, `Laufzeitvergleich.K_PFAD_SCANNER`, `KernQuellenSiegelTest` und die Siegeltests werden nie
geändert; der Prüfstand nach dem Einfrieren auch nicht.

## 12. Neue Abhängigkeiten

Nur in `skillshield-io` (Scope `compile`), transitiv in ui und app. Versionen fest in `pom.xml` (Eigenschaften
`pdfbox.version`, `commons-logging.version`, `dependencyManagement` für alle vier). Gewählt und vom Nutzer am 14.12.2026
freigegeben; SHA-256 der JARs in `messung-t1.txt`.

| Koordinate | Version | Lizenz | Begründung |
|---|---|---|---|
| `org.apache.pdfbox:pdfbox` | 3.0.5 | Apache-2.0 (gebündelte Ressourcen: Adobe Glyph List und AFM-Metriken, Unicode-Bidi-Daten, CMaps, Liberation Sans unter SIL OFL 1.1; NOTICE nennt TwelveMonkeys und ein CC0-Farbprofil) | vom Nutzer freigegeben; Text-Extraktion |
| `org.apache.pdfbox:fontbox` | 3.0.5 | Apache-2.0 | zwingend (Schriften, Zeichenzuordnung) |
| `org.apache.pdfbox:pdfbox-io` | 3.0.5 | Apache-2.0 | zwingend (Ein-/Ausgabeschicht seit 3.0) |
| `commons-logging:commons-logging` | 1.3.5 | Apache-2.0 | zwingend (Protokollschnittstelle der Bibliothek) |

- **Versionswahl:** die 3.0-Linie ist die gepflegte Hauptlinie; die Lücken der 2.0-Linie (CVE-2018-11797,
  CVE-2021-27807, CVE-2021-27906, CVE-2021-31811, CVE-2021-31812) sind vor 3.0.0 behoben. Eine 3.1 oder 4.x nur nach
  Rückfrage. Bekannte Lücken: security prüft zum Prüfzeitpunkt (AK-46; offline nicht belegt).
- **Ausgeschlossen:** Bouncy Castle, JBIG2-, JAI- und JPEG2000-Leser, `xmpbox`, `preflight`, `pdfbox-tools`, Log4j, SLF4J.
  Die Positivlisten (Enforcer) in ui und app haben genau diese vier Einträge mit fester Version.
- **Kein neues Plugin.** Geändert ist die Konfiguration vorhandener Plugins: `maven-jar-plugin` (Test-JAR in io),
  `maven-shade-plugin` (Filter und `IncludeResourceTransformer`, D-25), `maven-enforcer-plugin` (Positivlisten).

## 13. Annahmen über die Bibliothek (T-1 hat gemessen)

| V | Annahme | Ergebnis T-1 | Folge |
|---|---|---|---|
| V-1 | nicht-nachsichtiges Laden | bestätigt (`parse(false)`); Kopf/Ende prüft PDFBox nicht | D-15.1 bleibt nötig |
| V-2 | Entpacken ohne Grenze, Objektströme beim Laden | bestätigt; Bilder baut der Standardauszug gar nicht | eigenes `Do` nur zum Zählen; PDFBox entpackt nach Nutzung und Objektnummer, nicht nach Beschriftung (T-3, T-4a) → N-17, N-24, N-26 |
| V-3 | Operatoren ersetzbar | bestätigt; PDFBox fängt `IOException` aus Operatoren; JUL-Bindung | N-3, D-23 |
| V-4 | Schriftzuordnung ersetzbar | öffentlicher Anbieter nicht erreichbar; eigener `FontMapper` wirkt | N-8, N-29 |
| V-5 | nur Arbeitsspeicher | bestätigt; Textpositionen einer Seite sammelt die Bibliothek vor dem Zeichenbudget (T-4b); der Operanden-Parser der Bibliothek kennt keine Grenze (T-5) | N-32, N-41, N-42 |
| V-6 | verborgener Text, Tabelle, Sonderzeichen | alle zwölf Marken im Text; AK-10 bestätigt; Bibliothek löst Ligaturen und Präsentationsformen selbst auf; CRLF als Trenner | N-6, N-7, N-16, N-33, G-85 |
| V-7 | Korpussätze zeichengleich | 5 758 / 5 758 (mit Liberation Sans als Ersatzschrift) | N-29 |
| V-8 | Glyphen ohne Zuordnung erkennbar | nicht bei Type0 mit lückenhafter ToUnicode; (a) „Type0 ohne ToUnicode liefert null“ war falsch (T-4b) | N-5, N-34 |
| V-9 | Seiten-Haken | bestätigt | – |
| V-10 | Stapelüberlauf fangbar, kein Hängen | bestätigt; gegenseitige Formulare hängen ohne eigene Prüfung | N-4 |
| V-11 | headless | bestätigt | – |
| V-12 | `isEncrypted()` | bestätigt; PDFBox entschlüsselt selbst; Zertifikat → `NoClassDefFoundError` (T-2) | N-9 |
| V-13 | Abhängigkeiten | bestätigt (vier) | – |
| V-14 | Netz-/Prozesshaken | bestätigt (mit Lücken der Probe, N-52) | – |
| V-15 | Lizenzeinträge | Konflikt vorhanden, D-25 wirkt | – |
| V-16 | AcroForm ohne Fixups | bestätigt, COS-Weg | – |
| V-17 | Faktor, 60 s | Faktor ≤ 3,3, < 2 s | – |

## 14. Tasks

Nach jedem Task: `mvn -o verify` grün (außer der angenommenen Ausnahme `LaufzeitUnterLastTest`), Testzahlen je Modul im
Bericht, jede Bestandstest-Änderung einzeln begründet, `bekannteGrenze…`-Tests für die berührten Grenzen. Für jede
Prüfstand-Datei der Stufe eines Tasks gilt ihr Sollwert genau (N-1). T-4 ist nach R-7 in T-4a und T-4b geteilt (N-23);
der Umfang ist derselbe.

### T-1: Bibliothek einbinden, Stand einfrieren, am echten JAR messen (abgenommen)

- **Dateien:** poms, `skillshield-app/src/main/lizenzen/*`, `.gitattributes`; Tests io `DateiAusgabeSiegelTest`,
  `pdf/PdfBaukasten` (Grundteil), `pdf/PdfVorabMessungTest`, `pdf/PdfVorabKorpusMessungTest`, `pdf/PdfSchriftMapper`,
  `pdf/PdfMessHilfe`, `pdf/PdfMessEngines`, `pdf/PdfSchriftMapperWaechterTest`; ui `MeldungenSiegelTest`; app
  `PdfSpurenMessung`, `PdfSpurenMessungIT`, `NetzHaken`, `JarLizenzenIT`; `messung-t1.txt`.
- **AK:** 45, 46 (Bericht), 47 (Positivliste), 58 (einfrieren); vorbereitet: 10, 48, 49, 59, 64.

### T-2: Prüfstand bauen und einfrieren (kein Produktcode)

- **Dateien (io-Testbaum `pdf/`):** `PdfBaukasten` (vollständig), `PdfVerschluesselung`, `BoesePdfs` (121),
  `PdfLeckStellen` (58), `PdfFehlalarmKorpus`, `PdfKorpusSaetze`, `ReferenzTicketPdf`, `ZufallsPdfs`, `PdfPruefLese`,
  `PdfPruefstandSiegelTest`, `PdfBaukastenSelbstpruefungTest`, Testdaten-Prüfung.
- **Abnahme:** wie freigegeben; dazu Sollwert, Stufe und Frist je Datei im Siegel.
- **AK:** 65 ([L]; [Betrachter] nicht geprüft); vorbereitet: 29, 33, 34, 59, 60, 61, 62, 63.

### T-3: io – Vorprüfung ohne Bibliothek (Fassade unverändert, `.pdf` weiter M-1)

- **Dateien:** `pdf/PdfLexer`, `pdf/PdfEntpacker`, `pdf/PdfVorpruefung`, `pdf/Frist`, `pdf/package-info`; Tests
  `PdfLexerTest`, `PdfEntpackerTest`, `PdfVorpruefungTest` (alle Dateien mit Stufe `VORPRUEFUNG` mit genau ihrem
  Sollwert in ihrer Frist; alle Dateien mit Stufe `LESER`/`EINORDNUNG`/`KEINE` bestehen die Vorprüfung, ausgenommen die
  benannte Liste nach N-1; Grenzen an der Grenze und + 1, Zähler ≤ Grenze + 1, Bildströme ungezählt, Querverweise,
  Mischdateien, Verschlüsselung über alle Trailer vor Entpacken, externer Strom M-13, Ausnahmen ohne Text),
  `DateiWaechterTest` (Kap. 9).
- **Durchlauf 2 (security-Befunde, N-18):** vorzeitig beendete Klammer-Zeichenfolge M-7; `/DecodeParms` ohne
  `FlateDecode` M-7; `/DP` im Stromwörterbuch M-7; Summe der Querverweisstrom-Einträge höchstens `MAX_OBJEKTE` M-10;
  Besucht-Menge der Querverweiskette über die normierte Startstelle. `Frist.pruefen()` wirft die ungeprüfte
  `Frist.Abgelaufen` (N-19); die Konstanten stehen in `PdfVorpruefung` (N-20).
- **Abnahme:** wie freigegeben; 0 Fehlalarm-Ablehnungen der Vorprüfung am Korpus, an den Zufalls-PDFs und an allen
  `GELADEN`-Dateien; Laufzeit linear (doppelte Größe ≤ 2,5-fache Zeit).
- **AK:** 2, 18 (Vorprüfung), 25 (Vorprüfung), 26 (Querverweise), 30 (externer Strom), 32 (Ströme), 33, 34 (Teil),
  36 (Zähler), 37 (io, Vorprüfung).

### T-4a: io – Laden mit PDFBox, Graph- und Nutzungsprüfungen, Seitenbaum, Faden und Frist (N-23)

- **Dateien:** `pdf/PdfVorpruefung` (`Befund` mit den ungezählten Strömen, Beschriftung an Objekt-/Querverweisstrom M-7,
  Objektstrom-Regel und doppelte Nummern N-24, Nummer ab `/Size` und `/Index` über `/Size` N-27, soweit nicht aus T-3),
  `pdf/PdfLeser` (statischer Initialisierer mit Protokoll aus und eigenem `FontMapper` (N-8, Ersatzschrift nach Weg (a));
  strenges Laden; `Abbruch` (N-3); flacher Gang mit Selbstverweis-Prüfung; Seitenbaum mit Strenge, `/Parent` (N-25),
  `/Count`, aufgeschobenem Fehler und Seitenmaß (N-27, N-2); statische Nutzungsprüfung der ungezählten Ströme über die
  Ressourcen jeder Seite, auch `/ExtGState /Font` und `/UseCMap` (N-17, N-26); Kreisprüfung Type3/Muster),
  `pdf/PdfDatei` (Faden, Frist 60 s plus 2 s Nachlauf, `Frist.Abgelaufen` → M-21 getrennt von `Abbruch`,
  `OutOfMemoryError` → M-21, jedes andere `Throwable` → M-7 (N-28), Sperre bei hängendem Faden, Konstanten aus
  `PdfVorpruefung` referenziert, Reihenfolge bis Schritt 8a), `Ablehnung` (+ M-19 bis M-22), `Teilart`
  (+ `FORMULARE_XFA`); ui `Texte` (Fälle M-19 bis M-22 und `teilartText(FORMULARE_XFA)` = „Formulare (XFA)“, N-14);
  `LeseStellenTest` (Ausnahme nach Weg (a)).
- **Tests:** `PdfLeserBoeseTest` (Dateien mit Stufe `LESER`, die ohne Text-Durchgang entschieden werden:
  `seitenbaum-fehlt`, `-kreis`, `-ring`, `-tiefe-51`, `selbstverweis`, `-annots`, `-extgstate`, `schrift-muster-kreis`,
  `seitenzahl-riesig`, `seite-riesig`, `seiten-201`; genau ihr Sollwert in ihrer Frist), `PdfUngezaehltTest` (statisch),
  `PdfGraphTest` (N-24, N-25, N-27), `PdfZeitTest`, `PdfGrenzenTest` (Seiten, Seitenkante), `PdfWaechterTest`,
  `PdfSchriftMapperWaechterTest` (verschärft, N-12), app `PdfBibliothekWaechterTest`; Bestandstests Kap. 11 Nr. 1, 6, 7,
  12, 13.
- **Abnahme:** alle genannten Dateien mit genau ihrem Sollwert; kein ungezählter Strom wird entpackt; keine Ausgabe auf
  Strömen und JUL beim Laden; `bekannteGrenze…`-Tests G-79 bis G-82, G-86.
- **AK:** 32 (Seiten, Zeit), 33 (N-17, N-24), 34 (Teil), 35, 47 (Wächter), 49 (Laden), 50 (Laden), 51 (Texte M-19 bis
  M-22).

### T-4b: io – Text-Durchgang, Bereinigung, Bericht (N-23; umgesetzt in T-4b)

- **Dateien:** `pdf/PdfLeser` (Text-Durchgang mit selbst geführten Ressourcen und Strenge (N-31), Formular-`Do`, Stapel,
  Tiefe, Zähler (N-4), dynamischer Nutzungsprüfung im eigenen `Do` (N-17), CMap-Auswertung (N-5) mit `MAX_CMAP_KETTE`,
  Type0 ohne ToUnicode (N-34), Zählung aufgelöster Zeichen (N-6, N-33), Trennern (N-7), `MAX_GLYPHEN` (N-32), Frist je
  Operator und alle 256 Glyphen, `setShouldSeparateByBeads(false)`, unbekannte Seite M-7 (N-35), Zeichenbudget),
  `pdf/PdfBereinigung`, `pdf/PdfDatei` (Text, `Ergebnis`, M-5, M-20, M-3), `Dateibericht` (+ `Pdf`); `LeseStellenTest`
  (Ausnahme verschärft, N-36).
- **Tests:** `PdfBereinigungTest` (D-4 je Punkt, D-5, AK-13, AK-14), `PdfTextTest` (AK-8 bis AK-12, AK-15, AK-16
  Textteil, AK-17), `PdfLeserBoeseTest` (übrige `LESER`-Dateien: `formular-kreis`, `-gegenseitig`, `-tiefe-21`,
  `tiefe-inhalt`, `zeichen-1000001`), `PdfUngezaehltTest` (Formular im eigenen `Do`), `PdfGrenzenTest` (Zeichen,
  Glyphen, Formularaufrufe), Tests zu N-31 und N-34, `PdfProtokollTest` (AK-49 über alle Prüf-PDFs im Lauf),
  `PdfFundgleichheitTest` (AK-59).
- **Abnahme:** AK-8 bis AK-17 mit Prüfstand; Korpussätze zeichengleich; kein `\r` im Text; `PdfDatei.Ergebnis` hält keine
  Bytes und keine Bibliotheksobjekte; `bekannteGrenze…`-Tests G-83, G-85 (G-89 bis G-91: T-7, N-38).
- **AK:** 5 (io), 8–17, 32 (Zeichen), 33 (Formular), 34 (Teil), 49, 50, 52 (io), 59.

### T-5: io – Ablehnungen, nicht übernommene Inhalte, Fassade frei (umgesetzt in T-5; 3 Durchläufe; reviewer und security im 3. Durchlauf FAIL; Nutzer am 14.12.2026: „So abnehmen, als Grenze“ (G-94))

- **Zuerst (N-37, erledigt N-46):** bibliotheksfreie Teile aus `PdfLeser` ausgelagert in `PdfGlyphen`, `PdfBudget`,
  `PdfZahlen`, `PdfEinordnung`, `PdfOperanden`; `PdfLeser.java` 1 188 Zeilen, Wächter-Obergrenze 1 200.
- **Dateien:** `pdf/PdfLeser` (Zeichen-Durchgang über alle Seiten vor dem Text-Durchgang (N-45), mit Formular-Stapel,
  Zähler, Nutzungsprüfung und selbst geführten Ressourcen; Type3-Zeichenprozeduren nach N-31 (e) abgesichert; `q`-Tiefe
  und markierte Inhalte (N-40); Operanden-Zählung vor jedem Inhaltsstrom (N-41); Zählen D-20 mit Waisen-Widgets und
  Feldbaum-Strenge (N-44), XFA, `isEncrypted`), `pdf/PdfDatei` (Einordnung D-19 mit Bildflächen-Summe (N-43) und M-3 für
  „keine Seite“ in Schritt 11, Bericht), ausgelagerte Klassen (N-46), `Dateiformat` (+ `PDF`, `istOffice`, `ausgabe`),
  `GeladeneDatei` (`pdf`), `Dateien` (Laden, Ausgabe UTF-8, M-22, Ziel `.txt`, Bytes überschreiben, `Throwable` → fester
  Wert); ui minimal: `Texte.formatName`, `Dateibedienung.officeModus`, `Texte.dateibericht` (Bedingung `istOffice`).
- **Tests:** `PdfAbgelehntTest` (alle 121 Dateien über die Fassade: genau der Sollwert in der Frist), `PdfInhalteTest`
  (AK-26, AK-27, AK-31, AK-23), `PdfAktionenTest` (AK-30 im Prozess), `PdfLecktestIoTest` (AK-29 auf io-Ebene, 58
  Stellen, Ausgabebytes UTF-8/UTF-16, Text, Ausnahmen; Stelle 57 als G-84), `PdfFehlalarmTest` (AK-60 io; Ergebnis
  N-48), `PdfOperandenTest` (N-41), Einzeltests je Schicht des Zeichenbudgets (N-38), `DateienPdfTest` (AK-1, AK-3 je
  Ablehnungsfall, AK-38/AK-39 io); Bestandstests Kap. 11 Nr. 2–6. Feld `rohCr` bleibt, im Javadoc begründet (N-45).
- **Abnahme:** wie freigegeben; `bekannteGrenze…` G-84, G-87. Offene Prüfermängel als vom Nutzer angenommene Grenze
  G-94 (N-42).
- **AK:** 1 (io), 2, 3, 7 (io-Zahlen), 18–27, 29 (io), 30, 31, 32 (Datei), 33, 34, 36, 37 (io), 38 (io), 39 (io),
  43 (io), 51 (io), 60 (io).

### T-6: ui und app – Dateimodus, Speichern als `.txt`, Rückübersetzung, Spuren (abgenommen, Commit `88de67c`, Tag `pdf-t6-oberflaeche`; N-51)

- **Zwischenstand aus N-49 geschlossen:** Rückfrage (AK-28), Bericht (AK-7), `ausgabe()` im Vorschlag (AK-40),
  Dateiauswahl mit `.pdf` (AK-53). `PdfLeser.java` nicht angefasst. `PdfOperanden.java:19` umgebrochen (N-42 (c) erledigt).
- **Dateien:** ui `Texte`, `Rueckfrage`, `Dialoge`, `Sitzung`, `Dateibedienung`, `DateiAuftrag` (`quellformat()`,
  N-51), `swing/DateiAuswahl`, `swing/SwingDialoge`; app `DateiProbe`, `SpurenfreiheitIT`; Tests `SitzungPdfTest`,
  `DateiMeldungenTest`, `DateiAblaufTest`, `DateiTastaturTest`, `PdfRoundtripTest`, `DateibedienungTest` (N-51);
  Bestandstests Kap. 11 Nr. 7, 9, 10, 14.
- **Abnahme (erreicht):** 2 Engineer-Durchläufe; reviewer D1 FAIL (fehlende Tests AK-5/6/44 mit PDF), D2 PASS; security
  PASS (höchste Schwere niedrig, Hinweise N-52); qa PASS (voller Lauf: core 8339 mit dem erlaubten Fehlschlag, io 2006,
  vault 360, ui 1252, app 358, IT 76).
- **AK:** 1 (ui), 3, 4, 5, 6, 7, 16, 28, 30 (zweite JVM), 37, 38–44, 48, 51, 52, 53 ([U], Logik), 54, 55,
  56 ([U], Logik), 57.

### T-7: Gesamtprüfung und Dokumente

- **Dateien:** io `PdfLecktestGesamtTest` (58 Stellen, mit Bericht-, Status-, Dialog- und Meldungstexten über die
  Sitzung; dazu Pflicht nach N-52: M-2 und M-17 mit PDF-Quelle über die Sitzung ausgelöst, die übrigen Gründe der
  Matrix als für PDF nicht erreichbar benannt), `ReferenzTicketPdfTest` (AK-61 bis AK-63), `PdfLaufzeitTest` (AK-64),
  `PdfFehlalarmTest` über die Sitzung (AK-60), Vergleich der Siegel aus T-1 (AK-58), voller Lauf AK-49;
  `docs/betrieb/dateien-anleitung.md` (Abschnitt PDF; PDF als siebtes Format; Grenzen G-52 bis G-98; Meldungen M-19 bis
  M-22; Mindest-Heap 1 GiB; G-94 in einfachen Worten: „PDF-Dateien aus unbekannter Quelle können das Programm zum
  Absturz bringen; dann neu starten“), `docs/betrieb/erste-schritte.md`, `README.md` (Mindest-Heap), `anforderung.md`
  (Nachtrag G-71 bis G-98), Nachträge dieser Datei; Tests `ErsteSchritteTest`, `DokumenteWiderspruchsfreiTest`,
  `DateiAnleitungTest` (Begrenzung auf M-1 bis M-18 und Stolperdraht aufgehoben, Stolperdraht `values().length == 7`
  erfüllt; N-30, N-50), `DateiGrenzenVollstaendigTest` (G-52 bis G-98, voller Abgleich, Grenztests G-88 bis G-98; keine
  neue Grenze aus T-6, N-52), ein Test, dass der Startweg (`SkillShield.cmd`) kein `-Xmx` unter 1 GiB setzt (N-32),
  Javadoc-Prüfung; Altzeilen 22/23 in `AblehnungTest` umbrechen, sofern noch über 120 Zeichen; Prüfschleifen-Vermerke
  („T-5, Durchlauf 3“) in `PdfOperanden` und `PdfOperandenTest` durch die Plan-Nummern (N-41, N-42, G-93, G-94)
  ersetzen; Bestandstests Kap. 11 Nr. 1, 11, 13.
- **Abnahme:** wie freigegeben; dazu Mindest-Heap und G-94 in Anleitung genannt, Startweg geprüft, M-2/M-17 mit
  PDF-Quelle belegt.
- **AK:** 29, 42, 45 (Bericht), 46, 47 (Bericht), 49, 58, 60, 61, 62, 63, 64, 66, 67, 68, 69, 70.

## 15. Zuordnung AK → Task

| AK | Task | AK | Task | AK | Task | AK | Task |
|---|---|---|---|---|---|---|---|
| 1 | T-5, T-6 | 19 | T-5 | 37 | T-3, T-5, T-6 | 55 | T-6 |
| 2 | T-3, T-5 | 20 | T-5 | 38 | T-5, T-6 | 56 | T-6 [U] |
| 3 | T-5, T-6 | 21 | T-5 | 39 | T-5, T-6 | 57 | T-6 |
| 4 | T-6 | 22 | T-5 | 40 | T-6 | 58 | T-1, T-7 |
| 5 | T-4b, T-6 | 23 | T-5 | 41 | T-6 | 59 | T-4b (T-1) |
| 6 | T-6 | 24 | T-5 | 42 | T-6, T-7 | 60 | T-2, T-5, T-7 |
| 7 | T-5, T-6 | 25 | T-3, T-5 | 43 | T-5, T-6 | 61 | T-7 (T-2) |
| 8 | T-4b | 26 | T-3, T-5 | 44 | T-6 | 62 | T-7 (T-2) |
| 9 | T-4b | 27 | T-5 | 45 | T-1, T-7 | 63 | T-7 (T-2) |
| 10 | T-4b (T-1) | 28 | T-6 | 46 | T-1, T-7 | 64 | T-7 (T-1) |
| 11 | T-4b | 29 | T-5, T-7 | 47 | T-1, T-4a, T-7 | 65 | T-2 ([Betrachter] nicht geprüft) |
| 12 | T-4b | 30 | T-3, T-5, T-6 | 48 | T-6 (T-1) | 66 | T-7 |
| 13 | T-4b | 31 | T-5 | 49 | T-4a, T-4b, T-7 (T-1) | 67 | T-7 |
| 14 | T-4b | 32 | T-3, T-4a, T-4b, T-5 | 50 | T-4a, T-4b | 68 | T-7 |
| 15 | T-4b | 33 | T-3, T-4a, T-4b, T-5 | 51 | T-4a, T-5, T-6 | 69 | T-7 (Grenztests je Task) |
| 16 | T-4b, T-6 | 34 | T-3, T-4a, T-4b, T-5 | 52 | T-4b, T-6 | 70 | jeder Task, T-7 |
| 17 | T-4b | 35 | T-4a | 53 | T-6 [U] | | |
| 18 | T-3, T-5 | 36 | T-3, T-5 | 54 | T-6 | | |

## 16. Neue bekannte Grenzen (je ein Test `bekannteGrenze…`)

- **G-71** Nur `FlateDecode` für Inhalte: Andere Kompressionsarten (LZW, RunLength, ASCII85, ASCIIHex, Filterketten,
  doppeltes Flate) außerhalb von Bildern und Anhängen lehnen die Datei ab (M-7, Weg: neu erzeugen).
- **G-72** Strenger Aufbau: Bytes vor `%PDF-`, Daten nach dem letzten `%%EOF`, unbekannte Wörter zwischen den Objekten,
  Verschachtelung über 100, über 100 000 Objekte oder Querverweis-Einträge, `/Filter`, `/Subtype` oder `/Type` eines
  Stroms als Verweis, `/DP` oder `/DecodeParms` ohne Flate, falsche Querverweise und Längen, Objektnummern ab `/Size`,
  `/Index`-Bereiche über `/Size`, Formulare tiefer als 20 lehnen ab (M-7 bzw. M-10).
- **G-73** Ein Strom, dessen Daten in einer externen Datei liegen, lehnt die Datei ab (M-13 „externe Verweise“).
- **G-74** Beginnt der gelesene Text mit `%PDF-`, lässt sich die gespeicherte Textdatei nicht wieder laden (M-6).
- **G-75** Hängt die Bibliothek ausnahmsweise ohne Rückkehr, meldet das Programm nach 60 Sekunden (plus 2 s Nachlauf)
  M-21; der Lesevorgang läuft im Hintergrund bis zum Beenden weiter, hält die Datei im Arbeitsspeicher, und weitere
  PDF-Dateien werden bis dahin mit M-21 abgelehnt.
- **G-76 (geändert durch N-43)** Die Bildflächen einer Seite werden aus der Lage berechnet und aufsummiert, nicht am
  Seitenrand beschnitten, die Summe aber auf die Seitenfläche gedeckelt; ab der Hälfte gilt die Seite als Seite mit
  großem Bild (mehr Rückfragen, nie weniger; auch mehrere kleine Bilder zusammen lösen die Rückfrage aus).
- **G-77** Zeichen aus dem privaten Bereich von Unicode (oft Aufzählungszeichen von Symbolschriften) gelten als
  unlesbar, werden entfernt und gezählt.
- **G-78** Leere Zeilen am Anfang und Ende einer Seite entfallen; Seiten ohne Text erscheinen nicht im Text.
- **G-79 (N-2)** Seiten breiter oder höher als 14 400 Einheiten (200 Zoll; MediaBox oder CropBox) lehnen die Datei ab
  (M-10).
- **G-80 (N-2)** Stimmt die Seitenzahl im Kopf des Seitenbaums (`/Count`) nicht mit den tatsächlichen Seiten überein
  oder ist sie keine Ganzzahl, wird die Datei abgelehnt (M-7), auch wenn sie sich sonst lesen ließe.
- **G-81 (N-2)** Ein Objekt, das auf sich selbst verweist, lehnt die Datei ab (M-7), auch an einer Stelle, die nie
  gelesen würde.
- **G-82 (N-2)** Ein Kreis über Type3-Schriften und Muster in den Ressourcen lehnt die Datei ab (M-7), auch wenn er nie
  gezeichnet würde; Ressourcen, die von Formularen gemeinsam benutzt werden, sind davon nicht betroffen.
- **G-83 (N-4)** Mehr als 10 000 Formularaufrufe in einem Durchgang lehnen die Datei ab (M-10).
- **G-84 (N-10)** Trägt Text im Inhalt einen Ersatztext (`/ActualText`), steht im Text der Datei der Ersatztext, nicht
  der sichtbare Text; der Ersatztext wird geprüft und ersetzt, der sichtbare Text fehlt in der Ausgabe.
- **G-85 (N-6)** Die Bibliothek formt Präsentationsformen (Ligaturen, armenische, hebräische und arabische
  Darstellungsformen) und Richtungszeichen wie U+202E selbst um; der Text kann darin vom Original abweichen
  (Ergänzung zu G-64 und G-70).
- **G-86 (N-17, N-24, N-26, N-47)** Ein Strom, der als Bild oder Anhang beschriftet ist (auch über einen Bildfilter am
  Ende der Filterkette), aber als Seiteninhalt, Formular, Schriftdatei (auch über `/ExtGState`), Zeichenzuordnung (auch
  `/UseCMap`), Type3-Glyphe oder Muster benutzt wird, lehnt die Datei ab (M-7). Ebenso eine Objektnummer, die mehrfach
  vorkommt und von der eine Fassung ein solcher ungezählter Strom ist, auch in einer älteren Fassung einer inkrementell
  gespeicherten Datei. **Gemessen in T-5:** inkrementell gespeicherte gültige PDFs mit ersetztem Bild (gleiche Nummer,
  zweite Fassung) werden abgelehnt, 3 von 3 (security bestätigt die Richtung).
- **G-87 (N-18, N-21, N-39)** Strenge Schreibweisen: Namen mit `#` ohne zwei Hexziffern, Zahlen mit mehr als 18
  Stellen, ein Querverweis-Eintrag, der nicht genau 20 Byte lang ist, `stream` ohne LF oder CRLF danach, TIFF-Prädiktor
  im Querverweisstrom, eine Objektnummer ab `/Size` oder ein `/Index`-Bereich über `/Size` hinaus und eine
  Klammer-Zeichenfolge, die PDFBox anders beendet (`)` mit noch offenen Klammern, dann Zeilenende und `/` oder `>`),
  lehnen die Datei ab (M-7), auch wenn ein nachsichtiger Leser sie lesen würde.
- **G-88 (N-25, N-27)** Strenger Seitenbaum: Jeder Knoten und jede Seite ist ein Wörterbuch, `/Kids` ist ein Feld, jede
  Seitenbox ein Feld aus vier Zahlen, und jedes Kind verweist mit `/Parent` (ersatzweise `/P`) genau auf den Knoten, in
  dessen `/Kids` es steht; die Wurzel hat kein `/Parent`. Sonst M-7. Hat die Datei mehr als 200 Seiten, gewinnt M-10
  auch dann, wenn der Seitenbaum danach einen Fehler hätte.
- **G-89 (N-31)** Strenge Ressourcen: Ein innerer Knoten des Seitenbaums (auch die Wurzel) ohne `/Type /Pages`, ein
  vorhandenes `/Resources` an Seite, Knoten oder Formular, das kein Wörterbuch ist (auch leer oder `null`), ein
  vorhandenes `/ToUnicode` einer Type0-Schrift, das kein Strom ist, und eine Type3-Zeichenprozedur mit eigenem Schlüssel
  `/Resources` lehnen die Datei ab (M-7). Seltene gültige Dateien können so abgelehnt werden; T-5 misst.
- **G-90 (N-32)** Mehr als 2 000 000 Glyphen in einer Datei (auch unlesbare und später entfernte) lehnen sie ab (M-5).
  Das Programm setzt mindestens 1 GiB Arbeitsspeicher für Java voraus; mit weniger (256–512 MiB gemessen) kann eine
  Glyphenflut vor der Grenze einen Speicherfehler auslösen, der auch andere Teile des Programms trifft (die Datei endet
  dann mit M-21).
- **G-91 (N-34)** Eine Type0-Schrift ohne `/ToUnicode` gilt als unlesbar (Identity-H/-V und jede andere Ordnung, z. B.
  Adobe-Japan1); ihr Text wird entfernt und gezählt, über 10 % einer Seite M-20. Mögliche Ablehnung gültiger Dateien mit
  ostasiatischen Schriften ohne ToUnicode; T-5 misst.
- **G-92 (N-40)** Mehr als 1 000 offene Grafikzustände (`q` ohne `Q`, über Seite und verschachtelte Formulare gezählt)
  oder mehr als 1 000 offene markierte Inhalte (`BMC`/`BDC` ohne `EMC`) lehnen die Datei ab (M-10). Die markierten
  Inhalte werden über alle Seiten weitergezählt (wie in der Bibliothek); vielseitige Dateien mit nicht geschlossenen
  Markierungen können so abgelehnt werden.
- **G-93 (N-41)** Mehr als 10 000 Token zwischen zwei Operatoren eines Inhaltsstroms (jede Klammer zählt mit) lehnen
  die Datei ab (M-10), eine Verschachtelung über 100 ebenso (M-7). Mögliche Ablehnung gültiger Dateien mit einem sehr
  langen Feld oder einer sehr langen Operandenfolge (z. B. `TJ` mit sehr vielen Einzelteilen).
- **G-94 (N-42; vom Nutzer am 14.12.2026 als Grenze angenommen)** **Die Operanden-Zählung ist umgehbar.** Eine wenige KB
  große, gezielt gebaute PDF kann beim Lesen rechnerisch 0,5 bis 1,4 GB Arbeitsspeicher belegen (Felder mit
  unbekannten Wörtern oder `R`, z. B. `[RRRR…]`, `[[]x[]x…]`; möglicherweise auch anders beendete Klammer-Zeichenfolgen).
  Die Datei wird abgelehnt (M-21), ein Speicherfehler kann aber andere Teile des Programms treffen, auch bei 1 GiB Heap;
  dann muss das Programm neu gestartet werden. Kein Datenleck: Es geht nur um Speicher und Verfügbarkeit. Am Bytecode
  von PDFBox 3.0.5 belegt, nicht gemessen.
- **G-95 (N-47)** Bilder in Mustern, in Type3-Glyphen und in Anmerkungs-Erscheinungen zählen nicht als Bild (weder in
  der Bildzahl noch in der Bildfläche noch für M-19).
- **G-96 (N-47)** Schon ein einziges lesbares Zeichen auf einer Bildseite (z. B. eine Seitenzahl über einem Scan)
  verhindert M-19; dann bleibt nur die Rückfrage über die Bildfläche (D-11).
- **G-97 (N-47)** Die Schwelle von 10 % unlesbarer Zeichen je Seite (M-20) lässt sich mit lesbaren Füllzeichen
  unterschreiten; unlesbare Glyphen werden trotzdem nie ausgegeben (kein Leck).
- **G-98 (N-44)** Ein Formularfeld, das zweimal im Feldbaum vorkommt, und ein `/Annots` einer Seite, das kein Feld und
  nicht `null` ist, lehnen die Datei ab (M-7).

Aus T-6 entsteht keine neue Grenze; die Hinweise der security zu T-6 sind offene Punkte (N-52). Die Grenzfälle aus
AK-12 (außerhalb des Rands, ausgeschaltete Ebene, gedrehte Seite) werden gelesen (V-6); sie sind keine Grenze (N-16).

## 17. Nicht geprüft (ohne Bildschirm, ohne PDF-Betrachter, ohne echte PDFs)

- AK-53 und AK-56 (Sichtprüfung am echten Fenster: Darstellung, Neuzeichnen), die Darstellung von AK-54 (Breite wird ohne
  Bildschirm gemessen); auch nach T-6 nicht geprüft (N-54).
- AK-65 [Betrachter]: Stichprobe von 5 Prüf-PDFs in einem echten PDF-Betrachter.
- Verhalten an echten PDFs (Ticketsystem, Wiki, Word, LibreOffice, Browser-Druck, Scanner): Leserichtung, Zeilenumbrüche
  in Werten, Reparaturbedarf, Schriften ohne Zuordnung, Anteil gescannter Seiten, Häufigkeit der neuen Ablehnungen
  G-79 bis G-82, G-86 bis G-93 und G-98, insbesondere G-86 bei inkrementell gespeicherten Dateien, G-88/G-89 bei
  Werkzeugen, die Seitenbaum und Ressourcen nachlässig schreiben, G-91 bei ostasiatischen Schriften und G-92 bei nicht
  geschlossenen Markierungen (Probelauf, Frage 1 und 2 der Anforderung).
- Fehlalarm-Bericht T-5 (N-48): 284 gültige synthetische Dateien, 0 abgelehnt; keine regelgenaue Messung je
  Strenge-Regel; echte PDFs nicht gemessen.
- AK-46, soweit eine Prüfung gegen eine aktuelle Schwachstellen-Datenbank Netzzugriff braucht (auch nach T-6, N-54).
- Laufzeit auf dem Zielrechner, symbolische Links (wie Stufe 1), „Zuletzt verwendet“ unter Windows (G-4).
- Das in T-1 einmal beobachtete Hängen des Standardauszugs bei sich gegenseitig aufrufenden Formularen ist nicht als
  Test belassen (es ist nicht abbrechbar); belegt wird nur, dass die eigene Prüfung abbricht (N-4).
- **Offen (N-32, N-48):** Kein Test mit einer zweiten JVM und kleinem Heap; die Werte stammen aus einer Messung von
  security. Der `q`-Haken im Text-Durchgang und der Gesamtdeckel der Operanden-Zählung sind nicht einzeln durch einen
  Test belegt.
- **Offen (N-42, G-94):** Die Umgehung der Operanden-Zählung ist am Bytecode belegt, nicht gemessen; die abweichende
  Endregel für Klammer-Zeichenfolgen (b) ist nicht durch einen Test belegt.
- **Offen (N-52):** Die Netz- und Prozessprobe in `DateiProbe` erfasst `SocketChannel`, `DatagramSocket` und
  `java.net.http.HttpClient` zu IP-Adressen nicht und Kindprozesse nur als Endstand (Zusatzsicherung; die Sperre sind
  die Quelltext-Wächter).

## 18. Abweichungen

Von `Plan.md`:

- **A-1 (Kap. 3):** „Export“ einer PDF ist eine Textdatei (aus der Anforderung, D-1).
- **A-2 (Kap. 4):** PDFBox wie vorgesehen; zusätzlich die zwingenden Abhängigkeiten `fontbox`, `pdfbox-io`,
  `commons-logging` (vom Nutzer am 14.12.2026 bestätigt).
- **A-3 (Kap. 5, 11):** In `io` läuft das PDF-Lesen in einem eigenen Faden (D-17). Lese- und Schreibstellen für
  Anwenderdateien unverändert; das Programm liest zusätzlich genau eine Ressource aus der eigenen JAR (Ersatzschrift,
  vom Nutzer am 14.12.2026 freigegeben, N-29, N-36).

Von der Anforderung (beim Freigabe-Stopp sichtbar):

- **A-4 (AK-58, D-13):** Stufe-1-Meldungen bleiben für Stufe-1-Fälle wortgleich; für PDF-Quellen gibt es eigene
  Fassungen von M-4, M-7, M-10, M-16 (D-21).
- **A-5 (D-6):** Die Stromgrenzen gelten für **alle** Nicht-Bild-Ströme der Datei, nicht nur für gelesene.
- **A-6 (D-12):** Zusätzliche Ablehnungen G-71 bis G-73; nach T-2 auch G-79 bis G-83 (N-2, N-4); nach T-3 G-86 und
  G-87 (N-17, N-18); nach T-4a G-88 und die Erweiterungen von G-86 (N-24 bis N-27); nach T-4b G-89 bis G-91 (N-31,
  N-32, N-34); nach T-5 G-92, G-93 und G-98 (N-40, N-41, N-44).
- **A-7 (AK-7, D-4, D-5):** „aufgelöste“ und „entfernte“ Zeichen als zwei Zahlen, unlesbare getrennt; Trennstrich-
  Zeilen zählen auch U+2010, U+2011 und den weichen Trennstrich am Zeilenende.
- **A-8 (AK-17, AK-19, AK-21):** „unlesbar“ umfasst U+FFFD und den privaten Bereich (G-77) sowie Type0 ohne ToUnicode
  (G-91); „Seite ohne Text“ heißt ohne lesbares Nicht-Leerraum-Zeichen; ein `Tj` nur aus Leerzeichen ist ein
  Zeichenvorgang (M-19, G-66).
- **A-9 (AK-65):** Alle Prüf-PDFs ohne PDFBox gebaut; dafür ein io-Test-JAR (D-24).
- **A-10 (AK-47):** `DateiWaechterTest` bekommt eine benannte Stelle für `Inflater` in `pdf/PdfEntpacker.java`.
- **A-11 (AK-56):** „Datei wird gelesen …“ erscheint nur bei PDF.
- **A-12 (D-4 (1), AK-13, N-6):** Ligaturen löst schon die Bibliothek auf; dazu formt sie weitere Präsentationsformen um
  (G-85). D-4 sagt „alles andere bleibt unverändert“; für diese Bereiche gilt das nicht.
- **A-13 (D-3, N-10):** `/ActualText` im Inhalt: Ersatztext statt sichtbarem Text (G-84), keine Ablehnung.
- **A-14 (Umfangsrahmen „höchstens 7 Tasks“, N-23):** T-4 ist nach R-7 in T-4a und T-4b geteilt; der Inhalt ist
  derselbe, es sind acht Durchläufe statt sieben.
- **A-15 (D-6, N-32):** Zusätzlich zur Zeichengrenze gibt es eine Glyphengrenze (2 000 000, M-5) und die Voraussetzung
  von mindestens 1 GiB Heap.
- **A-16 (D-11, AK-23, N-43):** „Seitenfüllend“ heißt: die gedeckelte Summe der Bildflächen einer Seite erreicht die
  Hälfte, nicht ein einzelnes Bild. Strenger in Richtung Rückfrage.
- **A-17 (AK-33/AK-34, N-42):** Die Operanden-Zählung erreicht den Grundsatz N-18 nicht vollständig; vom Nutzer am
  14.12.2026 als Grenze G-94 angenommen (Verfügbarkeit, kein Leck).
- Streichungen nach D-12: **keine**.

## 19. Risiken

- **R-1** Mein Wissen über die PDFBox-Schnittstelle war in Teilen veraltet; T-1 hat gemessen, die Folgen stehen in Kap. 21.
- **R-2** Die strenge Prüfung lehnt echte Dateien ab (Bytes nach `%%EOF`, ASCII85, Reparatur nötig, falsches `/Count`,
  Selbstverweis, sehr große Seiten, strenge Schreibweisen, nachlässiges `/Parent` oder `/Resources`, Bild unter
  wiederverwendeter Nummer, ostasiatische Schriften ohne ToUnicode, offene Markierungen, lange Operandenfolgen); gewollt
  (G-59, G-71, G-72, G-79 bis G-82, G-86 bis G-93, G-98), aber spürbar. Gegenmittel: Probelauf.
- **R-3** Die Vorprüfung ist ein eigener kleiner PDF-Leser; jede Lesedifferenz zu PDFBox ist eine Angriffsstelle. Der
  Grundsatz N-18 macht jede gefundene Differenz zur Ablehnung; die Operanden-Zählung erreicht ihn noch nicht (G-94).
- **R-4** Hängen in der Schriftenverarbeitung der Bibliothek ist nicht von außen abbrechbar (G-75).
- **R-5** Leserichtung und Leerzeichen echter PDFs können Kontextwort und Wert trennen (G-56).
- **R-6** Die JAR wird um etwa 5 MB größer; Startzeit unverändert, weil PDFBox erst beim ersten PDF lädt.
- **R-7** T-4 ist geteilt (N-23). T-7 bündelt Gesamtprüfung und Dokumente; passt T-7 nicht in einen Durchlauf, werden
  die Dokumente nach Absprache mit der Hauptsitzung ein eigener Schritt.
- **R-8** Erledigt: Die Entscheidung N-29 ist am 14.12.2026 gefallen (Weg (a)).
- **R-9** Erledigt in T-5: Auslagerung (N-46); `PdfLeser` steht mit 1 188 Zeilen knapp unter der Obergrenze 1 200; jede
  weitere Änderung dort braucht vorher eine Auslagerung.
- **R-10** Auf Rechnern mit weniger als 1 GiB Heap kann eine böswillige Glyphenflut einen Speicherfehler auch in anderen
  Teilen des Programms auslösen (G-90); nicht durch einen Test belegt (Kap. 17).
- **R-11** Eine gezielt gebaute, kleine PDF kann über die umgehbare Operanden-Zählung das Programm in einen
  Speicherfehler treiben (G-94); vom Nutzer angenommen. Empfohlene spätere Behebung: N-42.
- **R-12** `Sitzung.java` hat rund 1 590 Zeilen (N-53); weitere Änderungen dort werden schwer prüfbar.

## 20. Offene Punkte für die Freigabe

Erledigt mit der Freigabe vom 14.12.2026 (Herunterladen, Version, Abhängigkeiten, Lizenzen in der JAR), mit der
Entscheidung des Nutzers vom 14.12.2026 zu N-29 (**Weg (a)**: eng benannte Ausnahme in `LeseStellenTest` für das Lesen
der Ersatzschrift aus der pdfbox-JAR) und mit der Entscheidung des Nutzers vom 14.12.2026, T-5 trotz FAIL von reviewer
und security im 3. Durchlauf „so abzunehmen, als Grenze“ (G-94, N-42). Offen bleiben AK-46 (Schwachstellenprüfung mit
Netz), der empfohlene Probelauf mit echten PDFs, die fehlenden Tests aus Kap. 17 (kleiner Heap, `q`-Haken,
Gesamtdeckel), die empfohlene spätere Behebung von G-94 (N-42 (a) und (b); ein eigenes Feature oder ein Nachtrag nach
Auftrag des Nutzers), die niedrigen Hinweise der security zu T-6 (N-52, ohne Auftrag außer dem Pflichtpunkt für T-7)
und die optionalen Anmerkungen des reviewers zu T-6 (N-53, ohne Auftrag).

## 21. Nachträge nach T-1 und T-2 (14.12.2026)

Grundlage: `messung-t1.txt`, Prüfstand `BoesePdfs` (121 Dateien mit Sollwert, Stufe, Frist) und `PdfLeckStellen`
(58 Stellen); ab N-17 die security-Prüfung von T-3, ab N-23 die von T-4 Teil a, ab N-31 die Prüfungen von T-4b, ab
N-40 die Prüfungen von T-5, ab N-51 die von T-6. Entscheidungsregel des Nutzers: im Zweifel mehr ablehnen und schützen;
bei Zielkonflikt fehlalarmärmer, kleiner, einfacher.

- **N-1 Bedeutung der Stufe im Prüfstand (Kap. 10, 14; T-3, T-4a, T-4b, T-5).** Je Datei gilt genau ein Sollwert;
  „geladen“ ist für eine böse Datei nie zulässig. Die Stufe ist die **späteste** Stufe, die mit genau diesem Sollwert
  ablehnen muss; dass eine frühere Stufe **mit demselben Sollwert** ablehnt, ist nur für Dateien einer benannten Liste im
  Test von T-3 zulässig, jede andere frühere Ablehnung und jeder andere Sollwert ist ein Fehler. Die Liste hat heute einen
  Eintrag: `selbstverweis-laenge` (Stufe `LESER`): Die Vorprüfung lehnt sie nach D-15.4 schon ab (M-7), weil die
  verwiesene Länge kein Ganzzahl-Objekt ist, sondern der Strom selbst. Empfehlung an die Hauptsitzung: Die Stufe dieser
  Datei vor dem Einfrieren auf `VORPRUEFUNG` setzen; dann bleibt die Liste leer. Ist der Prüfstand schon eingefroren,
  gilt die Liste.
- **N-2 Sollwerte, die der freigegebene Plan nicht erreichte (D-16, Kap. 8.1–8.3, 16; T-4a, T-5).**
  1. `seitenzahl-riesig` (M-7, `LESER`): Der `/Count` der Wurzel des Seitenbaums muss eine Ganzzahl und gleich der
     selbst gezählten Zahl der Blätter sein, sonst M-7 (G-80). Geprüft nach dem eigenen Durchlauf; mehr als 200 Blätter
     gewinnt vorher mit M-10 (der Durchlauf bricht beim 201. Blatt ab). Nur die Wurzel, nicht die Zwischenknoten (kleiner,
     weniger Fehlalarm). `/Count` wird weiter nie zum Zählen benutzt.
  2. `seite-riesig` (M-10, `LESER`): neue Konstante `MAX_SEITENKANTE = 14 400` (die Obergrenze der Seitengröße nach
     ISO 32000, 200 Zoll). Breite und Höhe von MediaBox und CropBox jeder Seite (geerbt, wie die Bibliothek sie liefert)
     je höchstens 14 400, sonst M-10 (G-79); `/UserUnit` wird nicht verrechnet. Geprüft im Prüfstand: Die größte gültige
     Seite ist 4 000 × 9 100 (`PdfKorpusSaetze`, `zeichenDatei`, `ZufallsPdfs`: 4 000 breit, `ReferenzTicketPdf` 3 000), die
     böse Datei hat 10^15; kein gültiges Prüf-PDF wird getroffen.
  3. `selbstverweis`, `selbstverweis-annots`, `selbstverweis-extgstate` (M-7, `LESER`): Selbstverweis-Prüfung im flachen
     Gang über alle Objekte der Querverweise, direkt nach dem Laden (Schritt 6a): Enthält Objekt `n g` innerhalb seiner
     direkten Werte (eingebettete Wörterbücher und Felder eingeschlossen, ohne einem anderen Verweis zu folgen; bei
     Strömen das Stromwörterbuch) einen Verweis `n g R`, ist das M-7 (G-81). Verweise wie `/Parent`, `/P`, `/Popup`,
     `/Kids` zeigen auf **andere** Objekte und sind nicht betroffen; gültige PDFs brauchen keinen Selbstverweis. Linear (die
     Tiefe ist durch die Vorprüfung auf 100 begrenzt). Derselbe Gang liefert „JavaScript vorhanden“ (T-5).
  4. `seitenbaum-ring` (M-7, `LESER`): Besucht-Menge des eigenen Seitenbaum-Durchlaufs (schon D-16); ebenso
     `seitenbaum-kreis`. Die Besucht-Mengen der Anmerkungs-, Feld-, Lesezeichen- und Namensbaum-Durchläufe bleiben.
  5. `schrift-muster-kreis` (M-7, `LESER`): Der Kreis liegt zwischen einer Type3-Schrift und einem Muster, die beide nie
     gezeichnet werden; keine Ablauf-Prüfung sieht ihn. Neue Kreisprüfung nach dem Seitenbaum (Schritt 8): Tiefensuche von
     den Ressourcen jeder Seite, die nur Kanten zu Type3-Schriften (`/Font` → `/Resources`) und Mustern (`/Pattern` →
     `/Resources`) folgt; ein Knoten, der auf dem aktuellen Pfad wiederkehrt, ist M-7 (G-82). Formulare werden hier nicht
     verfolgt (ihre Kreise erkennt der Formular-Stapel beim Zeichnen, und gemeinsam benutzte Ressourcen von Formularen
     sind in gültigen PDFs häufig: Fehlalarm vermeiden). Fertig besuchte Knoten werden nicht erneut betreten (linear).
  6. `keine-seite` (M-3, `EINORDNUNG`): Eine Datei ohne Seite wird nicht mehr in Schritt 8, sondern in der Einordnung
     (Schritt 11) mit M-3 abgelehnt; der Seitenbaum-Durchlauf liefert dann eine leere Liste.
  7. **Abgleich aller 121 Dateien gegen D-14 bis D-16:** Außer 1. bis 6. und N-1 stimmen Sollwert und Stufe mit dem Plan
     überein: Kopf, Ende, Querverweis (auch Querverweisstrom, `/XRefStm`, Objekt in Bilddaten), Länge, Aufbau
     (Müll, fehlendes `endobj`/`endstream`, Verweise bei `/Filter`/`/Subtype`/`/Type`, zlib-Kopf, Voreinstellungswörterbuch,
     Objektstrom mit Strom, Syntaxfehler, falsches `/N`), Lexer-Tiefe, `/Size`, Verschlüsselung (alle Arten, `#xx`-Name,
     im Querverweisstrom, nur im älteren Trailer), Crypt, externe Ströme/Filter, Bomben, Filter, Stromgrenzen →
     `VORPRUEFUNG`; Seitenbaum fehlt/Kreis/Ring/Tiefe 51, Formular-Kreis/gegenseitig/Tiefe 21, Tiefe im Inhalt
     (Stapelüberlauf, M-7), XFA, 201 Seiten, 1 000 001 Zeichen → `LESER`; M-19, M-20, M-3 → `EINORDNUNG`; 0 Byte und
     10 MiB + 1 → `LESESTELLE`; gültige Grenzdateien, nie entpackte Bild- und Anhangsbomben, Aktionen, kaputtes Farbprofil,
     zwei Fassungen → `GELADEN`.
- **N-3 Abbrüche als ungeprüfte Ausnahme (D-16, D-17; T-4a, T-4b).** PDFBox fängt `IOException` aus Operatoren und liest
  weiter (V-3). Formular-Kreis, -Tiefe, -Zähler, Zeichenbudget, Glyphengrenze und die Graph-Prüfungen werfen darum eine
  eigene ungeprüfte Ausnahme (`PdfLeser.Abbruch`, trägt nur den Aufzählungswert), die am Rand von `PdfLeser` zu
  `DateiAbgelehnt` wird. Die Tiefengrenze bricht ab, sie kehrt nicht nur zurück. Die Frist hat ihre eigene ungeprüfte
  Ausnahme (N-19).
- **N-4 Zähler der Formularaufrufe (D-16, Kap. 8.1; T-4b, T-5).** Zusätzlich zu Kreis und Tiefe 20: höchstens
  `MAX_FORMULARAUFRUFE = 10 000` Formularaufrufe je Durchgang und Datei, sonst M-10 (G-83). Grund (V-10): ein
  Verzweigungsgeflecht ohne Kreis (12 Ebenen × 3 Aufrufe) ergibt 177 147 Aufrufe; zwei sich gegenseitig aufrufende
  Formulare ließen den Standardauszug über 20 s laufen. Der Prototyp bricht bei 10 000 nach 0,4 s ab.
- **N-5 Unlesbare Zeichen bei Type0 mit ToUnicode (D-19; T-4b).** `PDType0Font.toUnicode` liefert für einen Code, der in
  der ToUnicode-CMap fehlt, den Code selbst als Zeichen (V-8). Der Leser liest die ToUnicode-CMap jeder Type0-Schrift
  einmal selbst (öffentlicher `CMapParser`, Zwischenspeicher je Dokument nach Identität der Schrift; der Strom ist von der
  Vorprüfung gezählt und nach N-17 kein ungezählter Strom) und wertet einen fehlenden Eintrag als unlesbar. Bei einfachen
  Schriften ist `toUnicode == null` unlesbar; der Rohcode wird nie ausgegeben. Type0 ohne ToUnicode: N-34.
- **N-6 Aufgelöste Zeichen am Glyphen-Haken (D-20; T-4b).** Die Bibliothek löst Ligaturen und Präsentationsformen selbst
  auf (V-6: U+FB00–U+FDFF, U+FE70–U+FEFF; zudem U+202E). Gezählt wird darum am Glyphen-Haken (enger gefasst in N-33).
  `PdfBereinigung` behält D-4 (1) als zweite Sicherung, zählt dort aber nur, was noch übrig ist (keine Doppelzählung).
  Die übrigen Umformungen sind G-85; der AK-13-Test hält sie fest.
- **N-7 Trenner (D-16, D-18; T-4b).** Die Bibliothek schreibt Zeilen- und Seitenende mit dem Systemzeilenende (CRLF).
  Gesetzt werden `setLineSeparator("\n")`, `setPageStart("")`, `setPageEnd("\n")`, Absatz- und Artikeltrenner leer; ein
  Test verlangt, dass der Rohtext jeder Seite kein `\r` enthält, das nicht aus einer Glyphe stammt.
- **N-8 Schriftzuordnung und Protokoll (D-23; T-4a).** Kein öffentlicher Anbieter ohne Systemschriften (V-4). `PdfLeser`
  setzt im statischen Initialisierer zuerst das Protokoll ab, dann `FontMappers.set` mit einem eigenen `FontMapper`
  (geschachtelte Klasse, nach `PdfSchriftMapper`, für `getTrueTypeFont`, `getFontBoxFont`, `getCIDFont`). Quelle der
  Ersatzschrift: N-29, N-36. Ein Fehler im Initialisierer wird im Faden als `Throwable` gefangen (N-9).
- **N-9 Verschlüsselung und Fehler der Bibliothek (D-15.2, D-17; T-3, T-4a, T-5).** Zertifikatsschutz lässt PDFBox einen
  `NoClassDefFoundError` werfen (Bouncy Castle fehlt), leeres Benutzerkennwort entschlüsselt sie selbst. Darum prüft die
  Vorprüfung `Encrypt` in allen Trailern, Querverweisstrom-Wörterbüchern und entlang `/Prev` und `/XRefStm`, bevor
  irgendein PDFBox-Aufruf geschieht (Prüfstand: `verschluesselt-*-xrefstrom`, `verschluesselt-nur-aelterer-trailer`).
  `PdfDatei` fängt im Faden jedes `Throwable` (N-28); `Dateien` fängt beim Aufruf von `PdfDatei` zusätzlich jedes
  `Throwable` außer `DateiAbgelehnt` und macht daraus M-7.
- **N-10 `/ActualText` im Inhaltsstrom (S-3, Kap. 16; T-5, T-7).** Gemessen: Der Auszug gibt den Ersatztext statt des
  sichtbaren Textes aus (Lecktest-Stelle 57: Marke im Ersatztext → ersetzt; Stelle 43 im Strukturbaum → nicht
  übernommen). Entscheidung: **bekannte Grenze G-84, keine Ablehnung.** Begründung: Die Leitregel D-3 bleibt erfüllt;
  ausgegeben wird nur, was im Eingabefeld steht und geprüft ist; der sichtbare Text gelangt nicht in die Ausgabe, kann also
  nicht lecken. Eine Ablehnung würde getaggte, barrierefreie PDFs (z. B. aus Word) treffen, ohne Schutz zu gewinnen. Die
  Anleitung nennt die Grenze (T-7); keine neue Zahl im Bericht (kleiner).
- **N-11 Doppelte Flate-Kette (G-71; keine Änderung).** PDFBox entfernt doppelte Filter und liest den Strom dann falsch;
  die Vorprüfung lehnt `flate-flate` ohnehin mit M-7 ab. Nur Begründung.
- **N-12 Wächter (Kap. 9; T-4a).** Liste der Testdateien mit Bibliotheksnamen nachgezogen (Kap. 9). Offener niedriger
  security-Hinweis aus T-2: `PdfSchriftMapperWaechterTest` erkennt `new PDDocument()` mit einer Unterklasse aus
  `PdfMessEngines` nicht. Behebung in T-4a mit Selbsttest für genau diesen Fall.
- **N-13 Namen (Kap. 8.3, 9, 10, 14).** Marken `lecktest-NN@example.org` (die Test-Wächter in ui und app lassen nur
  `example.org/.com/.net/.invalid` zu); Prüfstand-Namen `kopf-1-byte-davor`, `kopf-zip`, `kopf-docx`,
  `ende-daten-danach` (statt der Plannamen); `JarLizenzenIT` statt `JarLizenzenTest` (liest die gebaute JAR, Lauf
  `jar-tests`); Lecktest 58 Stellen, böse Dateien 121.
- **N-14 `FORMULARE_XFA` in T-4a (D-21).** Mit dem neuen Wert von `Teilart` braucht `Texte.teilartText` den Fall
  „Formulare (XFA)“, weil der `switch` vollständig sein muss.
- **N-15 Build (Kap. 6.4, 12; T-1).** Version 3.0.5 und commons-logging 1.3.5 festgeschrieben; acht Lizenzkopien statt
  vier (pdfbox, fontbox, pdfbox-io je LICENSE und NOTICE, commons-logging zwei); neue Datei `.gitattributes` (`-text` für
  die Kopien), damit Git die Zeilenenden nicht umbaut.
- **N-16 AK-12 vollständig (Kap. 4, 16).** Alle zwölf verborgenen Stellen werden gelesen; die nach D-12 erlaubte Grenze
  für Rand, Ebene und gedrehte Seite entfällt. Die Lecktest-Stellen 9, 11, 12 sind darum „ersetzt“.

### Nachträge nach der security-Prüfung von T-3 (14.12.2026)

- **N-17 Beschriftung gegen Nutzung der ungezählten Ströme (D-15.5, D-16, Kap. 6.2, 8.2, 8.3, 16; T-4a, T-4b, T-5).**
  Befund (security, gemessen an PDFBox 3.0.5): Ein Flate-Inhaltsstrom, den die Seite als `/Contents` benutzt, mit
  `/Subtype /Image`, mit `/Type /EmbeddedFile` oder mit der Filterkette `[/FlateDecode /DCTDecode]` besteht die
  Vorprüfung, weil sie ihn nach der Beschriftung als Bild oder Anhang nicht entpackt; PDFBox entpackt ihn dann ohne
  Grenze (20 MiB gemessen). AK-33 wäre umgangen. Entscheidung (Vorschlag von security, so übernommen):
  1. `PdfVorpruefung.pruefen` liefert einen `Befund` mit der Menge der **ungezählten Ströme** (Objektnummer und
     Generation aller Bild- und Anhangsströme nach D-15.5). Objekt- und Querverweisströme werden unabhängig von jeder
     Beschriftung immer entpackt und gezählt; tragen sie eine Bild- oder Anhangsbeschriftung, ist das M-7.
  2. `PdfLeser` lehnt mit M-7 ab (Schritt 8a, G-86), wenn ein Strom aus dieser Menge an einer Stelle steht, die PDFBox in
     unserem Ablauf entpacken würde: `/Contents` einer Seite (Strom oder Feld von Strömen), ein Formular-XObjekt, das ein
     Durchgang betreten würde (geprüft vor dem Betreten im eigenen `Do`), eine Schriftdatei (`/FontFile`, `/FontFile2`,
     `/FontFile3` im Schriftdeskriptor, auch der Nachkommen einer Type0-Schrift, auch einer Schrift aus
     `/ExtGState /Font`, N-26), eine `/ToUnicode`-CMap, eine `/Encoding`-CMap als Strom samt `/UseCMap` (N-26), eine
     `/CIDToGIDMap` als Strom, die `/CharProcs` einer Type3-Schrift und ein Muster. Die Prüfung läuft statisch über die
     Ressourcen jeder Seite (lineare Tiefensuche mit Fertig-Menge, auch über Formulare; T-4a) und zusätzlich dynamisch im
     eigenen `Do` (T-4b); Bilder, die nur über `Do`/`BI` als Bild gezeichnet werden, bleiben ungezählt und erlaubt.
  3. Tests (`PdfUngezaehltTest`, eigene Dateien, der eingefrorene Prüfstand bleibt): die drei gemessenen Fälle als
     `/Contents`, dazu als Formular, Schriftdatei, ToUnicode, `/ExtGState /Font` und `/UseCMap`; je M-7 in ≤ 10 s, ohne
     dass entpackt wird; Gegenprobe mit echten Bild- und Anhangsbomben aus dem Prüfstand (`bild-bombe`,
     `anhang-bombe-nie-entpackt`: weiter geladen).
  4. Liefert T-3 den `Befund` noch nicht, kommt er in T-4a dazu (Änderung der Rückgabe von `void` auf `Befund`, Kap. 11
     Nr. 12). Restgrenze G-86 für gültige, aber falsch beschriftete Dateien (selten; Ablehnung ist die sichere Richtung).
- **N-18 Grundsatz „anders gelesen → abgelehnt“ und die Regeln aus T-3 Durchlauf 2 (D-15.2–15.4, D-15.9, Kap. 8.2, 16;
  T-3).** Wo die Vorprüfung eine Datei anders lesen kann als PDFBox, wird mit M-7 abgelehnt. Umgesetzt in T-3:
  (a) Klammer-Zeichenfolge, in der auf `)` bei noch offenen Klammern ein Zeilenende und dann `/` oder `>` folgt → M-7
  (PDFBox beendet dort die Zeichenfolge vorzeitig; sonst ließen sich `/Encrypt` und `/Filter` verstecken);
  (b) `/DecodeParms` an einem ausgewerteten Strom ohne `FlateDecode` → M-7; (c) `/DP` in einem Stromwörterbuch → M-7;
  (d) Summe der Einträge aller Querverweisströme über alle Abschnitte höchstens `MAX_OBJEKTE` (100 000), sonst M-10;
  (e) Besucht-Menge der Querverweiskette über die normierte Startstelle, jeder Abschnitt nur einmal. Grenzen: G-72
  (erweitert), G-87.
- **N-19 Frist als ungeprüfte Ausnahme (D-17, Kap. 6.2; T-3, T-4a).** `Frist.pruefen()` wirft in T-3 die ungeprüfte
  `Frist.Abgelaufen` (M-21 gibt es dort noch nicht). T-4a fängt sie am Rand von `PdfDatei` getrennt von
  `PdfLeser.Abbruch` und macht daraus M-21; da sie ungeprüft ist, wirkt sie auch aus Haken innerhalb von PDFBox (N-3).
  Ein Test belegt, dass sie nie als M-7 endet.
- **N-20 Ort der Konstanten (Kap. 6.2, 8.1; T-3, T-4a).** `MAX_STROM`, `MAX_STROEME`, `MAX_OBJEKTE`, `MAX_TIEFE` stehen in
  `PdfVorpruefung`; `PdfDatei` und `PdfLeser` referenzieren sie und doppeln sie nicht. In `PdfDatei` stehen
  `MAX_SEITEN`, `MAX_DAUER_SEKUNDEN`, `MAX_SEITENKANTE`, `MAX_FORMULARAUFRUFE`.
- **N-21 Strenge als sichtbare Fehlalarmquelle (G-87 bis G-89, G-91; T-5, T-7).** Folgende Regeln sind strenger als
  PDFBox und können echte Dateien treffen: Namen mit `#` ohne zwei Hexziffern, Zahlen mit mehr als 18 Stellen, strenges
  20-Byte-Format der Querverweistabelle, `stream` nur mit LF oder CRLF, TIFF-Prädiktor, Objektnummer ab `/Size` und
  `/Index`-Bereich über `/Size` (N-27, N-39), N-18 a bis c, die Seitenbaum-Strenge aus N-25 und N-27, die
  Ressourcen-Strenge aus N-31 und Type0 ohne ToUnicode (N-34); jeweils M-7 bzw. unlesbar. Sie bleiben (Richtung Schutz).
  Damit sie sichtbar bleiben, nennt der Bericht von `PdfFehlalarmTest` (T-5) je Regel die Zahl der Treffer am Korpus und
  an den Zufalls-PDFs (Soll 0), und die Anleitung (T-7) nennt sie unter G-87 bis G-91 mit dem Weg „neu erzeugen“.
- **N-22 Marken (Kap. 10).** Plan an den eingefrorenen Prüfstand angeglichen: `lecktest-NN@example.org`.

### Nachträge nach der security-Prüfung von T-4 Teil a (14.12.2026)

- **N-23 Schnitt T-4a/T-4b (Kap. 14, 15, 18; R-7).** T-4 ist geteilt. **T-4a:** Laden, Graph- und Nutzungsprüfungen
  (statisch), Seitenbaum, `PdfDatei` mit Faden und Frist, M-19 bis M-22 in `Ablehnung`/`Texte`, Wächter. **T-4b:**
  Text-Durchgang, `PdfBereinigung`, `Dateibericht.Pdf`, G-83 bis G-85, Nutzungsprüfung im eigenen `Do`. Dateien, Tests
  und AK je Teil in Kap. 14, Zuordnung in Kap. 15. Inhalt und Abnahme zusammen wie das bisherige T-4; acht Durchläufe
  statt sieben (A-14).
- **N-24 Objektstrom nur über die richtige Stelle (D-15.8, Kap. 8.2, 8.3, 16; T-4a).** Befund: Die Vorprüfung ordnete
  Objektströme nur über die Nummer zu; mit zwei Objekten gleicher Nummer (gültiger Objektstrom, danach eine Flate-Bombe
  mit Bild-Beschriftung, der Querverweis zeigt auf die Bombe) entpackt PDFBox die Bombe schon beim Laden. Regel:
  Typ-2-Einträge müssen auf genau den gezählten Objektstrom an der Stelle zeigen, auf die der geltende Querverweis seiner
  Nummer zeigt (Typ 1, Generation 0), sonst M-7; eine Objektnummer, die mehrfach vorkommt und von der eine Fassung ein
  ungezählter Strom ist, ist M-7 (G-86). Test in T-4a mit eigener Datei.
- **N-25 `/Parent` und `/Kids` müssen übereinstimmen (D-15.9, D-16, Kap. 8.2, 8.3, 16; T-4a).** Befund: PDFBox vererbt
  Ressourcen und Maße über `/Parent` (ersatzweise `/P`), unser Gang folgt `/Kids`; zeigen beide auf verschiedene Knoten,
  sieht PDFBox andere Ressourcen als unsere Nutzungsprüfung. Regel: Jedes Kind trägt `/Parent` (oder ersatzweise `/P`)
  identisch mit dem Knoten, aus dessen `/Kids` es kommt; die Wurzel trägt kein `/Parent`; sonst M-7 (G-88). Grundsatz
  N-18 im Leser.
- **N-26 Nutzungsprüfung ergänzt (N-17.2; T-4a).** Eine Schrift aus `/ExtGState` → `/Font [ref size]` gehört zur
  Nutzungsprüfung (PDFBox lädt die Schrift und entpackt ihre Schriftdatei bei `gs`); ebenso eine `/UseCMap` als Strom.
- **N-27 Weitere Strenge in T-4a und Reihenfolge (D-15.8, D-16, Kap. 8.2, 16; T-3, T-4a, T-5).** Je M-7: Seite oder
  Kind des Seitenbaums kein Wörterbuch, `/Kids` kein Feld, eine Box kein Feld aus vier Zahlen, `/Count` als Kommazahl;
  aus T-3: Objektnummer ab `/Size`, `/Index`-Bereich über `/Size`. Reihenfolge: Mehr als 200 Seiten meldet M-10 sofort,
  auch wenn der Seitenbaum danach einen Fehler hätte; Strukturfehler des Seitenbaums werden aufgeschoben, zuerst läuft
  die Nutzungsprüfung über die gesammelten Seiten (M-7), dann wird der aufgeschobene Seitenbaum-Fehler gemeldet (M-7).
  G-86 ist um die doppelte Nummer erweitert, auch in einer älteren Fassung (mögliche Ablehnung gültiger, inkrementell
  gespeicherter PDFs mit ersetztem Bild); T-5 misst das im Fehlalarm-Bericht (Ergebnis N-47). Grenzen G-72 (erweitert),
  G-88 (neu).
- **N-28 Fehlerabbildung in `PdfDatei` (D-17; T-4a).** Im Faden: `OutOfMemoryError` → M-21, jedes andere `Throwable`
  (auch `StackOverflowError`) → M-7, `Frist.Abgelaufen` → M-21; die Wartegrenze ist die Frist plus 2 s Nachlauf.
- **N-29 Quelle der Ersatzschrift (D-23, Kap. 9, 20; T-4a).** Die Vorlage liest Liberation Sans per `getResourceAsStream`
  aus der pdfbox-JAR; das widersprach der Zusage „`LeseStellenTest` unverändert“. Wege (a) eng benannte Ausnahme und (b)
  im Code erzeugte Minimal-Schrift standen in Kap. 20 zur Wahl, Empfehlung (a). **Entschieden vom Nutzer am 14.12.2026:
  Weg (a).** Verschärfung der Ausnahme: N-36.
- **N-30 Zwischenstände von Bestandstests bis T-7 (Kap. 11 Nr. 13).** `DateiAnleitungTest` ist bis T-7 auf M-1 bis M-18
  begrenzt, mit einem Stolperdraht-Test; T-7 hebt die Begrenzung auf. `DateiGrenzenVollstaendigTest` lässt die
  Grenztests des Pakets `pdf` bis T-7 nur bis G-87 zu; der volle Abgleich und die Grenztests G-88 bis G-98 folgen in T-7
  (N-38, N-50).

### Nachträge nach den Prüfungen von T-4b (14.12.2026; umgesetzt in T-4b)

- **N-31 Ressourcen selbst geführt, Strenge (D-15.9, D-16, Kap. 8.2, 8.3, 16; umgesetzt in T-4b; T-5).** `PdfLeser`
  führt im Text-Durchgang die Ressourcen selbst (Seite aus dem eigenen Baum, Formulare über ihr COS-Wörterbuch, Type3
  über das Schriftwörterbuch), statt die Bibliothek zu fragen. Damit beide dasselbe sehen (Grundsatz N-18), ist je M-7:
  (a) innerer Knoten des Seitenbaums ohne `/Type /Pages`, auch die Wurzel; (b) vorhandenes `/Resources`, dessen
  aufgelöster Wert kein Wörterbuch ist, an Seite oder Knoten; (c) dasselbe am Formular; (d) Type0-Schrift mit
  vorhandenem `/ToUnicode`, das kein Strom ist; (e) Type3-Zeichenprozedur mit eigenem Schlüssel `/Resources`. Grenze
  G-89 (seltene gültige Dateien, u. a. leeres oder `null`-`/Resources`, Type3 mit eigenen Ressourcen). T-5: der
  Zeichen-Durchgang führt die Ressourcen ebenso, Type3-Zeichenprozeduren bleiben nach (e) abgesichert; der
  Fehlalarm-Bericht zählt (a) bis (e) je Regel.
- **N-32 Glyphengrenze und Mindest-Heap (D-6, D-16, D-18, Kap. 6.4, 8.1, 16, 17; umgesetzt in T-4b; T-7).**
  `MAX_GLYPHEN = 2 × MAX_ZEICHEN` (2 000 000) für alle Glyphen der Datei einschließlich unlesbarer und später
  entfernter, geprüft vor dem Sammeln der Textposition; Überschreitung M-5. Grund: Die Bibliothek sammelt alle
  Textpositionen einer Seite, bevor das Zeichenbudget zählt. Gemessen (security): ab etwa 1 GiB Heap endet jede Flut nach
  rund 2 s mit M-5 ohne Speicherfehler in anderen Fäden; bei 256–512 MiB kann vorher ein `OutOfMemoryError` auftreten,
  der auch andere Fäden trifft (die Datei endet dann mit M-21). **Festlegung:** Das Produkt setzt mindestens 1 GiB Heap
  voraus; T-7 nennt das in Anleitung und README und prüft, dass der Startweg (`SkillShield.cmd`) kein `-Xmx` unter 1 GiB
  setzt. Grenze G-90. **Offen:** kein Test mit zweiter JVM und kleinem Heap (Kap. 17).
- **N-33 N-6 enger gefasst (D-20; umgesetzt in T-4b).** Am Glyphen-Haken zählen als „aufgelöst“ nur Zeichen, die die
  Bibliothek tatsächlich umformt (deren NFKC-Form sich unterscheidet, dazu U+202E); U+FEFF zählt nur als „entfernt“.
- **N-34 Type0 ohne `/ToUnicode` ist unlesbar (D-19, V-8; umgesetzt in T-4b; T-5).** Bei `Identity-H`/`-V` ohne
  ToUnicode liefert die Bibliothek über die Ersatzschrift ein Zeichen des Schriftbilds, nicht `null` (die Annahme
  V-8 (a) war falsch); solche Glyphen gelten als unlesbar. Belegt nur für die Ordnung „Identity“; jede andere
  `/CIDSystemInfo`-Ordnung (z. B. Adobe-Japan1) wird ebenso als unlesbar gezählt (Richtung Schutz). Grenze G-91; T-5
  misst mögliche Fehlalarme im Fehlalarm-Bericht.
- **N-35 Kleinere Festlegungen (D-16, D-17, Kap. 8.1; umgesetzt in T-4b).** Frist im Text-Durchgang je Operator und alle
  256 Glyphen; `setShouldSeparateByBeads(false)`; eine Seite im Text-Durchgang, die nicht aus dem eigenen Seitenbaum
  stammt, ist M-7; ein Objekt ohne Wert wird im flachen Gang übersprungen; `MAX_CMAP_KETTE = 16` (Kette über `/UseCMap`)
  getrennt von `MAX_VERWEISKETTE`.
- **N-36 Wächter-Ausnahme für die Ersatzschrift verschärft (Kap. 9; umgesetzt in T-4b).** `LeseStellenTest` löst vor der
  Prüfung Unicode-Escapes auf und entfernt Kommentare und Zeichenketten; der Bezeichner `ERSATZ` kommt in
  `PdfLeser.java` genau zweimal vor (Festlegung und Aufruf). Umfang der Nutzerfreigabe vom 14.12.2026 unverändert.
- **N-37 Auslagerung aus `PdfLeser` (D-14, Kap. 6.2, 9; T-5, verbindlich).** `PdfLeser` hatte nach T-4b rund 1 100 Zeilen.
  Entscheidung: Die Bibliothek bleibt in genau einer Klasse (D-14); darum bleiben Seitenbaum und Ressourcenführung, die
  COS-Typen brauchen, in `PdfLeser`, und keine zweite Klasse bekommt PDFBox-Namen. Ausgelagert werden zu Beginn von T-5
  alle Teile, die keine Bibliotheksklasse brauchen, in paketinterne Klassen ohne PDFBox-Namen: Glyphen- und
  Zeichenregeln (D-19, N-6, N-33, N-34 auf Zeichen- und Codeebene), Budgets und Zähler (Glyphen, Zeichen,
  Formularaufrufe, Frist-Takt), Einordnung und Bericht (D-19, D-20). Neue T-5-Logik ohne PDFBox-Bedarf kommt nie in
  `PdfLeser`. `PdfWaechterTest` hält danach eine Obergrenze von 1 200 Zeilen für `PdfLeser.java` fest; `DateiWaechterTest`
  und `PdfBibliothekWaechterTest` nehmen die neuen Klassen auf (ohne PDFBox-Namen). Erledigt: N-46.
- **N-38 Aufträge an spätere Tasks (Kap. 11, 14; T-5, T-7).** T-5: Fehlalarm-Bericht deckt auch N-31 und N-34 ab; Feld
  `rohCr` in `PdfLeser.Seite` (nur für den Test von N-7) entfernen oder im Javadoc begründen (erledigt: N-45);
  Einzeltests je Schicht des Zeichenbudgets (Glyphengrenze, Zählung im Durchgang, Endprüfung; niedrig). T-7: Grenztests
  G-88 bis G-98 und `DateiGrenzenVollstaendigTest` für das Paket `pdf` bis G-98 (N-50).
- **N-39 G-87 und N-21 nachgetragen.** „Objektnummer ab `/Size`“ und „`/Index`-Bereich über `/Size`“ (N-27) standen in
  G-72, aber nicht in der Liste von G-87/N-21; beide sind dort jetzt aufgeführt.

### Nachträge nach den Prüfungen von T-5 (14.12.2026; umgesetzt in T-5, 3 Durchläufe; reviewer und security im 3. Durchlauf FAIL; Nutzer: „So abnehmen, als Grenze“)

- **N-40 `q`-Tiefe und offene markierte Inhalte (D-16, Kap. 8.1–8.3, 16; umgesetzt in T-5).** `MAX_Q_TIEFE = 1 000`
  offene Grafikzustände, über Seite und verschachtelte Formulare hinweg gezählt, in beiden Durchgängen; Überschreitung
  M-10, geprüft vor dem Kopieren des Zustands (`PdfBudget`). Dieselbe Grenze 1 000 für offene markierte Inhalte
  (`BMC`/`BDC`); dieser Zähler läuft über alle Seiten weiter, weil die Bibliothek ihren Stapel ebenfalls nicht je Seite
  leert. Grenze G-92.
- **N-41 Operanden-Zählung vor dem Parsen der Bibliothek (D-16, Kap. 6.2, 8.1–8.3, 16; umgesetzt in T-5).**
  `PdfOperanden` (ohne PDFBox): höchstens `MAX_OPERANDEN = 10 000` Token zwischen zwei Operatoren, sonst M-10; jede
  Klammer zählt als Token; Verschachtelung über 100 im Inhaltsstrom M-7; Inline-Bild-Rohdaten werden übersprungen;
  abgedeckt alle `/Contents` je Seite als eine Folge, Formular-XObjekte, Type3-Zeichenprozeduren; Gesamtdeckel
  4 × `MAX_STROEME` Byte. Grenze G-93.
- **N-42 Angenommene Grenze: Operanden-Zählung umgehbar (D-15.9, Kap. 16 G-94, 17, 18 A-17, 19 R-11, 20; T-5, T-7).**
  Stand der Prüfung von T-5 (3. Durchlauf): reviewer und security **FAIL**. Befunde: (a) security, mittel, am Bytecode
  von PDFBox 3.0.5 belegt, nicht gemessen: Innerhalb von Feldern (und vermutlich Wörterbüchern) setzt die Zählung bei
  jedem unbekannten Wort bzw. `R` zurück, die Bibliothek beendet das Feld dort aber nicht (`[RRRR…]`, `[[]x[]x…]`); eine
  wenige KB große, gezielt gebaute PDF kann so gerechnet 0,5 bis 1,4 GB belegen; die Datei wird abgelehnt (M-21), ein
  Speicherfehler kann aber andere Programmteile treffen, auch bei 1 GiB Heap. (b) reviewer, nicht am Bibliothekscode
  belegt: Das Ende einer Klammer-Zeichenfolge wird in der Zählung möglicherweise anders bestimmt als in der Bibliothek
  (`PdfLexer.endetBeiPdfbox` wird dort nicht verwendet); kein Test. (c) formal: `PdfOperanden.java:19` ist länger als
  120 Zeichen (**erledigt in T-6**, N-55). **Entscheidung des Nutzers am 14.12.2026: „So abnehmen, als Grenze“** (G-94).
  Kein Datenleck: nur Speicher und Verfügbarkeit. **Empfohlene spätere Behebung:** innerhalb von `[ ]` und `<< >>` setzt
  kein Wort die Zählung zurück; eine gemeinsame Endregel für Klammer-Zeichenfolgen mit `PdfLexer` (`endetBeiPdfbox`);
  Tests mit `[RRRR…]`, `[[]x…]`, `<< /a x … >>` und unausgeglichenen Klammern. T-7 nennt G-94 in der Anleitung in
  einfachen Worten („PDF-Dateien aus unbekannter Quelle können das Programm zum Absturz bringen; dann neu starten“).
- **N-43 Bildflächen je Seite aufsummiert (D-11, D-19, Kap. 16 G-76, 18 A-16; umgesetzt in T-5).** Die Flächen aller
  Bildaufrufe einer Seite werden aufsummiert und auf die Seitenfläche gedeckelt; „Seite mit großem Bild“, wenn die Summe
  mindestens die halbe Seitenfläche erreicht. Weicht von der bisherigen Fassung von D-19/G-76 („ein einzelner
  Bildaufruf“) ab; beide sind nachgezogen. Richtung: mehr Rückfragen, nie weniger.
- **N-44 Formularfelder und Anmerkungen (D-16, D-20, Kap. 8.2, 16 G-98; umgesetzt in T-5).** Waisen-Widgets
  (Widget-Anmerkung, deren Feld nicht im Feldbaum steht) zählen als Feld, ausgefüllt bei nicht leerem eigenem `/V`.
  Neue Strengen, je M-7: Feld, das zweimal im Feldbaum vorkommt; `/Annots`, das kein Feld und nicht `null` ist (G-98).
  `/V` wird konservativ geerbt. Anhänge, die im Namensbaum und als Anmerkung stehen, zählen doppelt (D-20 wörtlich).
- **N-45 Umsetzung weicht in Einzelheiten von den Signaturen ab (Kap. 6.1, 6.2, 8.2; umgesetzt in T-5).** `Seite` und
  `Inhalt` tragen `int`-Zähler statt der im Plan genannten `boolean`/`double`; der Zeichen-Durchgang läuft über alle
  Seiten, danach der Text-Durchgang; die Glyphengrenze wirkt im Zeichen-Durchgang als untere Schranke (Bytes/4);
  `Dateibericht.zeichensatz` ist bei PDF leer; `rohCr` bleibt, im Javadoc begründet.
- **N-46 Auslagerung erledigt (N-37; umgesetzt in T-5).** `PdfGlyphen`, `PdfBudget`, `PdfZahlen`, `PdfEinordnung`,
  `PdfOperanden`; `PdfLeser.java` 1 188 Zeilen, Wächter-Obergrenze 1 200.
- **N-47 Bekannte Grenzen ohne Behebung (Kap. 16).** G-95: Bilder in Mustern, Type3-Glyphen und Anmerkungs-Erscheinungen
  zählen nicht als Bild. G-96: Ein einziges lesbares Zeichen auf einer Bildseite verhindert M-19 (D-19); dann bleibt nur
  die Rückfrage über die Bildfläche. G-97: Die 10-%-Schwelle für unlesbare Zeichen ist mit Füllzeichen verdünnbar (ohne
  Leck). G-86 gemessen: inkrementell gespeicherte PDFs mit ersetztem Bild (gleiche Nummer, zweite Fassung) werden
  abgelehnt, 3 von 3 (security bestätigt die Richtung).
- **N-48 Fehlalarm-Bericht und offene Belege aus T-5 (Kap. 17).** 284 gültige synthetische Dateien, 0 abgelehnt; keine
  regelgenaue Messung je Strenge-Regel; echte PDFs nicht gemessen. Nicht einzeln durch einen Test belegt: der `q`-Haken
  im Text-Durchgang und der Gesamtdeckel der Operanden-Zählung; kein Test mit zweiter JVM und kleinem Heap.
- **N-49 Auftrag an T-6: Zwischenstand schließen (Kap. 14 T-6).** Nach T-5 war eine `.pdf` über einen eingetippten
  Pfad ladbar, ohne Rückfrage trotz `rueckfrageNoetig`, ohne PDF-Zahlen im Bericht, und der Speichervorschlag endete auf
  `.pdf` (mit M-16 abgelehnt). T-6 liefert Rückfrage, Bericht, `ausgabe()` im Vorschlag und die Dateiauswahl.
  **Geschlossen in T-6 (N-51).**
- **N-50 Aufträge an T-7 (Kap. 11, 14 T-7; nachgeprüft in N-55).** Grenztests und `DateiGrenzenVollstaendigTest` bis
  G-98; Anleitung nennt PDF als siebtes Format (der Stolperdraht `values().length == 7` in `DateiAnleitungTest` wartet
  darauf), den Mindest-Heap (N-32) und G-94 in einfachen Worten; zwei Altzeilen über 120 Zeichen in `AblehnungTest`
  (22/23) umbrechen; Prüfschleifen-Vermerke („T-5, Durchlauf 3“) in `PdfOperanden` und `PdfOperandenTest` durch die
  Plan-Nummern (N-41, N-42, G-93, G-94) ersetzen.

### Nachträge nach T-6 (15.12.2026; T-6 abgenommen, Commit `88de67c`, Tag `pdf-t6-oberflaeche`)

- **N-51 T-6 abgenommen, Abweichungen (D-21, Kap. 6.3, 11 Nr. 14, 14 T-6).** 2 Engineer-Durchläufe; reviewer D1 FAIL
  (fehlende Tests AK-5, AK-6, AK-44 mit PDF), D2 PASS; security PASS (höchste Schwere niedrig); qa PASS (voller Lauf:
  core 8339 mit dem einen erlaubten Fehlschlag, io 2006, vault 360, ui 1252, app 358, IT 76). Zwischenstand N-49
  geschlossen. Vom reviewer als berechtigt bewertete Abweichungen: neue paketinterne Methode `DateiAuftrag.quellformat()`
  (liefert das Quellformat für die PDF-Fassungen der Meldungen, D-21); Anpassung von
  `DateibedienungTest.derVorschlagNenntNurEndungUndAllgemeinenNamen` um den PDF-Vorschlag mit `.txt` (AK-40), außerhalb
  der Liste in Kap. 11 (dort jetzt Nr. 14).
- **N-52 Hinweise der security zu T-6 (niedrig; Entscheidung: keine neue Grenze, keine G-Nummer).** Begründung: Alle
  drei betreffen Testabdeckung oder eine Schnittstellen-Feinheit ohne Wirkung für den Anwender; eine bekannte Grenze
  braucht ein für den Anwender sichtbares Verhalten und einen `bekannteGrenze…`-Test. `DateiGrenzenVollstaendigTest`
  bleibt darum bei G-52 bis G-98; T-7 muss dafür nichts tun.
  1. `DateiProbe` (app-Test, Zeilen 136–137, 143–181): Die Netz- und Prozessprobe erfasst `SocketChannel`,
     `DatagramSocket` und `java.net.http.HttpClient` zu IP-Adressen nicht, Kindprozesse nur als Endstand. **Offener
     Punkt, kein Auftrag** (Zusatzsicherung; die Sperre sind die Quelltext-Wächter). Kap. 17.
  2. `DateiMeldungenTest` (Zeilen 428–493): Die PDF-Matrix löst M-2, M-6, M-9, M-11, M-12, M-14, M-15, M-17, M-18 nicht
     über die Sitzung aus (die Texte sind als feste Texte für alle Gründe belegt). **Pflicht für T-7**, aber nur, was mit
     einer PDF-Quelle erreichbar ist: `PdfLecktestGesamtTest` löst M-2 (Quelle nicht lesbar) und M-17 (Schreibfehler beim
     Speichern) mit PDF-Quelle über die Sitzung aus und prüft den Text ohne Marke; M-6, M-9, M-11, M-12, M-14, M-15 sind
     für PDF nicht erreichbar (Text- bzw. Office-Gründe) und M-18 nur bei der Rückübersetzung einer `.txt` – der Test
     benennt sie als nicht anwendbar.
  3. `Dialoge.bestaetigtMitText(Rueckfrage, String)` / `SwingDialoge` (Zeilen 428–433): nimmt freien Text; es gibt genau
     einen Aufrufer mit festem Text und Zahlen. **Offener Punkt, kein Auftrag an T-7** (T-7 ändert keinen Produktcode der
     Oberfläche; eine spätere Einschränkung auf `PDF_NICHT_UEBERNOMMEN` ist möglich).
- **N-53 Optionale Anmerkungen des reviewers zu T-6 (offen, kein Auftrag).** `Sitzung.java` hat rund 1 590 Zeilen
  (R-12), ihr Klassen-Javadoc nennt noch „Stand T-5“; `Sitzung.java:1251` ruft mit `null` auf; Kleinigkeiten in
  `PdfRoundtripTest`.
- **N-54 Nicht geprüft nach T-6 (Kap. 17).** Sichtprüfung am echten Fenster (AK-53, AK-56); AK-46 (Schwachstellenprüfung
  mit Netz).
- **N-55 Prüfung des T-7-Auftrags N-50 (Kap. 11, 14 T-7).** Erledigt in T-6: der Umbruch von `PdfOperanden.java:19`
  (N-42 (c); `ZeilenlaengeTest` wieder grün). Unverändert gültig: alle übrigen Punkte aus N-50; die Altzeilen 22/23 in
  `AblehnungTest` nur, sofern sie noch über 120 Zeichen lang sind. Neu: der Pflichtpunkt aus N-52 Nr. 2. Der vollständige
  T-7-Umfang steht in Kap. 14.

Entscheidungen des Nutzers sind für N-51 bis N-55 nicht nötig: keine neue Bibliothek, kein neues Plugin, keine Änderung
am freigegebenen Umfang, keine neue Grenze.

### Nachträge nach T-7 (15.12.2026; T-7 abgenommen, Commit `1eb3e97`, Tag `pdf-t7-abschluss`)

- **N-56 T-7 abgenommen, Messungen, Abweichungen (Kap. 10, 14 T-7).** 2 Engineer-Durchläufe; D1: reviewer FAIL
  (`PdfLecktestGesamtTest.java:39` über 120 Zeichen; `README.md:209` ungemessene Tatsachenbehauptung zum
  Standard-Heap), security PASS; D2: reviewer PASS, security PASS (höchste Schwere niedrig), qa PASS. Voller Lauf der qa
  (`mvn -B -o clean verify`, 1:21 h): core 8339 (1 erlaubter Fehlschlag `LaufzeitUnterLastTest`, einzeln grün;
  2 übersprungen), io 2047 (15 übersprungen), vault 360, ui 1315 (6 übersprungen), app 368, IT 76 (17 übersprungen);
  übersprungene Tests nicht gestiegen; pom-Diff leer, `PdfLeser.java` und `LeseStellenTest` unverändert, alle
  Siegeltests grün.
  1. Messungen: Fehlalarm über die Sitzung (`PdfFehlalarmSitzungTest`): 32 Dateien, 136 Seiten, 231 835 Zeichen,
     0 Funde, 0 abgelehnt. Laufzeit (`PdfLaufzeitTest`, 200 Seiten, 990 185 Zeichen): Lesen 590 ms (Median aus 3),
     Scan 296 ms, Faktor 1,99 bei Obergrenze 10. Referenz-Ticket mit Umbruch bei 60 Zeichen: verloren TELEFON 1 (G-55),
     sonst gleich.
  2. Abweichungen vom Plan, von den Prüfern gebilligt: `PdfLecktestGesamtTest` und `PdfFehlalarmSitzungTest` liegen im
     ui-Testbaum (nicht io), weil sie über die Sitzung laufen; dafür gibt es die Test-Brücke
     `skillshield-ui/src/test/java/de/skillshield/io/pdf/PruefstandZugang.java` (ui-Testbaum, Paketname von io), die nur
     Records aus `PdfLeckStellen`/`PdfFehlalarmKorpus` weiterreicht. `PdfBibliothekWaechterTest` verschärft (jetzt
     6 Tests): außerhalb von skillshield-io darf nur `PruefstandZugang.java` die Paketangabe `de.skillshield.io.pdf`
     tragen und keine Produktklasse nennen. Zusätzliche Grenztests: `PdfBekannteGrenzenTextTest` (G-52 bis G-70 ohne
     G-55, 19 Tests), `PdfBekannteGrenzenSicherheitTest` (G-71 bis G-76, G-88 bis G-98, 18 Tests); `PdfDokumenteTest`
     (6 Tests, u. a. Startweg ohne `-Xmx` unter 1 GiB).
  3. Produktcode: nur Javadoc in `PdfOperanden.java` und `PdfZahlen.java` (Plan-Nummern statt Prüfschleifen-Vermerken,
     „G-72“).
  4. N-52 Nr. 2 (M-2/M-17 über die Sitzung) ist mit `PdfLecktestGesamtTest` erledigt. G-94 bleibt die vom Nutzer am
     14.12.2026 angenommene Grenze.
- **N-57 Offen und nicht geprüft nach T-7 (Kap. 17, 20; keine G-Nummer).**
  1. AK-63 von der qa als „teilweise erfüllt“ eingestuft: Die Umbruchfassung des Referenz-Tickets hat 0 Zeilen mit
     Bindestrich am Ende, die Vorgabe „auch nach einem Bindestrich umbrechen“ ist an diesem Ticket nicht belegt; der
     Umbruch trifft nur 1 von 9 Fundtypen. Lücke der eingefrorenen Prüfdaten, keine Abschwächung; die
     Bindestrich-Mechanik ist anderweitig belegt (AK-15).
  2. security (niedrig): Der Text-Wächter in `PdfBibliothekWaechterTest` erkennt verschleierte Paketangaben nicht.
  3. N-52 Nr. 1 und Nr. 3 bleiben offen.
  4. Optionale Anmerkungen des reviewers (u. a. unsichtbare Zeichen in `PdfBekannteGrenzenTextTest`, Größe von
     `Sitzung.java`, R-12).
  5. `PdfLaufzeitTest`: Restrisiko unter Last (im vollen Lauf grün).
  6. Nicht geprüft: AK-46 (dependency-check nicht ausgeführt), AK-53 und AK-56 (Sichtprüfung am Fenster), AK-65
     Betrachter-Teil, echte PDFs, Lauf mit kleinem Heap/zweiter JVM. Die qa hat AK-1 bis AK-44 und weitere nur über den
     grünen Gesamtlauf und die früheren Abnahmen belegt, nicht einzeln einem Test zugeordnet.
