# Anforderung: Datei-Import, Stufe 3: Screenshots und Bilder per Texterkennung (`datei-import-screenshots`)

Stand: 14.12.2026. Geschrieben vom product-owner. Alle Beispiele sind erfunden. Dieses Feature baut **keinen neuen
Erkenner** und ändert keinen bestehenden. Es lässt das Programm den **Text in einem Bild** (PNG oder JPEG) mit einer lokalen
Texterkennung (OCR) lesen, mit den vorhandenen Erkennern prüfen und als **Textdatei** pseudonymisiert speichern. Das Bild selbst
wird nie verändert und nie wieder als Bild ausgegeben.

Grundlagen: `Plan.md` (Kap. 2, 3, 4, 5, 9, 10, 11, 13, 14 und die Nachträge vom 24.11. bis 13.12.2026),
`docs/features/uebersicht-it-infrastruktur.md` (Abschnitt 1, 6, 7), `docs/features/datei-import-stufe1/anforderung.md`
(„Stufe 1“: D-1 bis D-15, AK-1 bis AK-85, M-1 bis M-18, G-1 bis G-51), `docs/features/datei-import-pdf/anforderung.md`
(„PDF“: D-1 bis D-13, AK-1 bis AK-70, M-19 bis M-22, G-52 bis G-70), `docs/betrieb/dateien-anleitung.md`.

Reihenfolge der Datei-Features (vom Nutzer am 11.12.2026 genehmigt): (1) Stufe 1, fertig; (2) PDF mit PDFBox (Stand der Umsetzung:
siehe Frage A-1 an den architect); (3) **dieses Feature, Screenshots und OCR mit Tess4J und einem lokal installierten Tesseract**.
Apache POI ist nicht genehmigt.

## Was ich nachgeprüft habe (Lesebefund, nichts gebaut, nichts ausgeführt)

- **Das PDF-Feature hat den Anhängepunkt vorbereitet:** Die Ausgabe ist dort eine Textdatei (PDF D-1), der Text der Datei ist eine
  Einheit (PDF D-2), es gibt Bericht, Rückfrage vor dem Speichern, Zeit- und Größengrenzen, Wächter, Spuren- und Protokolltests.
  Dieses Feature folgt demselben Muster. Wo ein Kriterium wörtlich übernommen ist, steht der Verweis („wie PDF AK-n“).
- **M-19 (PDF) lehnt gescannte Seiten ab und verweist auf „Texterkennung folgt später“.** M-20 lehnt unlesbare Schriften ab. Dieses
  Feature **schließt gescannte PDFs nicht an** (D-12); es ändert nur den Wegsatz von M-19.
- **`.png`, `.jpg`, `.jpeg` sind heute überall als „nicht unterstützt“ festgehalten:** Stufe 1 AK-1, `dateien-anleitung.md` (Abschnitt „Welche
  Dateien gehen“ und G-14), `erste-schritte.md` Punkt 7, `README.md` und die Tests dazu. Das sind zwangsläufige Änderungen (AK-84).
- **Plan.md Kap. 9** nennt „Tess4J-Boxen, Schwärzen, EXIF entfernen; Hinweis Tesseract = lokales neuronales Netz“. Dieses Feature weicht
  in der Ausgabe ab (D-1) und übernimmt den Hinweis (D-8, AK-64, AK-82).
- **Nicht gelesen und nicht vorausgesetzt:** die Schnittstellen und das Verhalten von Tess4J, JNA, Tesseract und Leptonica im Einzelnen
  (Entpacken nativer Dateien, Protokollausgabe, Suchpfade für Bibliotheken und Sprachmodelle, Umgang mit Umgebungsvariablen, Verhalten bei
  Abstürzen des nativen Teils). Wo ein Kriterium davon abhängt, steht es unter „Offene Fragen an den architect“ und unter der Streichregel D-15.

## Kennzeichnung der Kriterien

- **[L]** = ohne Bildschirm und **ohne installiertes Tesseract** prüfbar (läuft in `mvn verify`, auch headless). Der Test ersetzt dazu
  die Texterkennung durch eine feste Ausgabe oder einen verlangsamten, fehlerhaften oder fehlenden Erkenner.
- **[T]** = braucht ein installiertes Tesseract mit den Sprachmodellen `deu` und `eng` auf dem Prüfrechner. Fehlt es, meldet der Prüfer
  das Kriterium als „nicht geprüft“ (im Bericht „übersprungen“), nie als bestanden.
- **[U]** = nur am Bildschirm prüfbar (ohne Bildschirm „nicht geprüft“). **[Prüfer]** = durch Lesen und Prüfen der Bibliotheken
  durch security, nicht durch Test.
- „Text der Datei“ = der von der Texterkennung gelieferte und nach D-9 bereinigte Text; er steht im Eingabefeld und ist die einzige
  Einheit (D-2). „Fund“ wie im Kern (`Finding`).
- „Marke“ = eine eindeutige erfundene Zeichenfolge, die ein Test an einer Stelle der Eingabedatei einbaut (zum Beispiel
  `lecktest-07@kv-beispiel.example`). Die Marke wird in jedem Fall entweder als Fund ersetzt oder steht nirgends roh in der Ausgabe.
  Marken in Bildern (Pixeltext) werden von der Texterkennung eventuell falsch gelesen; Lecktests prüfen deshalb sowohl die ganze Marke
  als auch ihren eindeutigen Kern (zum Beispiel `lecktest-07`).
- „Prüfbild“ = ein im Test erzeugtes Bild (D-18).

## Entscheidungen (ohne Rückfrage getroffen: möglichst viel schützen, im Zweifel kleiner und einfacher)

- **D-1: Die Ausgabe ist nur Text (`.txt`), nie ein Bild, auch nicht zusätzlich.** Abgewogen wurde gegen „geschwärztes Bild“:

  | | Erkannten Text als Textdatei ausgeben | zusätzlich oder statt dessen Bild mit Schwärzung |
  |---|---|---|
  | Was im Ergebnis steht | nur, was die Texterkennung gelesen hat und der Scanner geprüft hat | **alle Pixel des Bildes**, auch jeden Text, den die Texterkennung übersehen oder falsch gelesen hat |
  | Wirkung eines Erkennungsfehlers | Text fehlt oder ist entstellt: Information geht verloren, aber ein übersehener Wert **gelangt nicht in die Ausgabe** | übersehener Text bleibt **lesbar im Bild** und geht an die KI: ein Leck |
  | Genauigkeit des Schwärzens | nicht nötig | Rahmen der Texterkennung sind ungenau (Teile von Buchstaben, Unterlängen, Schattenränder, geglättete Kanten bleiben sichtbar) |
  | Verborgenes (Metadaten, EXIF, GPS, Vorschaubild, Textblöcke, angehängte Daten nach dem Bildende) | gelangt nie ins Ergebnis, weil nichts davon ausgegeben wird | müsste einzeln gefunden und entfernt werden; jede übersehene Stelle leckt |
  | Nachweis „nichts durchgelassen“ | einfach: Ausgabe gleich dem geprüften Text (wie PDF AK-38) | sehr schwer: es gibt keinen „Text der Ausgabe“, den ein Test mit Marken vollständig prüfen könnte |
  | Rückübersetzung | die vorhandene für Textdateien | unmöglich (Schwärzung ist nicht umkehrbar) |
  | Nutzen für den Zweck (eine KI lernt, wie Tickets und Dokumentation geschrieben werden) | voll: Wortlaut, Satzbau und Fachbegriffe bleiben | die KI bräuchte Bildverständnis; der Zweck verlangt es nicht |
  | Aufwand und Risiko | klein | groß |

  Entscheidung: **Text.** Das Original bleibt unberührt. Farben, Layout, Logos und Grafiken gehen bewusst verloren (G-71). Ein
  geschwärztes Bild ist nicht Teil dieses Features und wird nicht nachgereicht. Die Plan-Punkte „Tess4J-Boxen, Schwärzen, EXIF entfernen“ entfallen
  deshalb: Ohne Bildausgabe gibt es nichts zu schwärzen und keine Metadaten, die mitgehen könnten.
- **D-2: Der Text der Datei ist eine Einheit, und es gilt die Leitregel „Was ausgegeben wird, wird geprüft; was nicht ausgegeben wird,
  kann nicht lecken.“** Der Scanner sieht den ganzen gelesenen Text wie eingefügten Text. Ausgegeben wird **nur** dieser Text: kein Dateiname,
  keine Metadaten, kein Bildinhalt außer dem gelesenen Text, kein Bericht, kein Hinweistext. Es gibt keine Einheitengrenzen und keine
  Restsuche (keine Meldungen M-14 und M-15).
- **D-3: Formate: nur `.png`, `.jpg`, `.jpeg` (jede Schreibweise der Endung).** Begründung: PNG ist das Format von Bildschirmfotos
  (Windows, Snipping-Programme), JPEG das der Kameras, Messenger und mancher Wiki-Exporte. Beide sind mit den Bordmitteln des JDK
  prüfbar. Abgelehnt werden `.gif`, `.bmp`, `.tif`, `.tiff`, `.webp`, `.heic`, `.heif`, `.svg`, `.ico`, `.jpe`, `.jfif`, `.apng` und jede andere Endung (M-1):
  mehr Formate wären mehr Angriffsfläche und mehr Fehlermöglichkeiten ohne Nutzen für den Zweck. Der Anwender speichert das Bild dann als PNG.
  Die Endung muss zum Dateikopf passen (AK-2); ein Bild enthält genau ein Bild (G-80).
- **D-4: Größen- und Mengengrenzen (fest, je ein Test an der Grenze).** Die Zahlen sind eine Festlegung des product-owner nach Schätzung
  (ein 4K-Bildschirm hat 8,3 Millionen Pixel, zwei nebeneinander 16,6 Millionen); der architect darf sie nur mit gemessener Begründung ändern,
  und der Nutzer sieht es beim Freigabe-Stopp.

  | Grenze | Wert | Meldung |
  |---|---|---|
  | Bilddatei (Bytes) | höchstens 10 MiB (wie Office und PDF) | M-4 |
  | Breite und Höhe je | mindestens 20 und höchstens 10.000 Pixel | M-23 |
  | Pixelzahl (Breite mal Höhe) | höchstens 25.000.000 | M-23 |
  | Text der Datei (Zeichen, nach der Bereinigung) | höchstens 1.000.000 | M-5 |
  | Gesamtdauer von Dekodieren und Texterkennung | höchstens 60 Sekunden | M-21 |

  Die Maße werden aus dem Dateikopf gelesen und geprüft, **bevor** ein einziges Pixel dekodiert wird; zusätzlich zählt das Programm
  beim Dekodieren die tatsächlich entstehenden Pixel und bricht bei Grenze plus eins ab (die Angabe im Kopf allein genügt nicht).
  Es wird nie mehr als Grenze plus ein Byte gelesen.
- **D-5: Strenges Dekodieren, kein Reparieren.** Ein Bild mit Fehler (abgeschnitten, falsche Prüfsumme, fehlende Teile, Warnung des
  Dekoders) wird abgelehnt (M-7), nicht „so gut es geht“ gelesen: Ein halb dekodiertes Bild ergäbe einen halben Text, den der Anwender für
  vollständig halten könnte. **Transparenz** wird auf weißem Grund dargestellt (dunkler Text auf transparentem Grund bleibt lesbar). Von einer
  Bilddatei mit mehreren Bildern oder Einzelbildern (Animation) wird nur das Standardbild gelesen. Eine **Drehung** aus den Metadaten (EXIF
  Orientation) wird **nicht** angewandt (D-6, G-78). Daten nach dem Ende des Bildes (nach `IEND` beziehungsweise `EOI`) werden nicht gelesen und
  nicht ausgegeben.
- **D-6: Metadaten werden nie ausgegeben und nicht für die Erkennung benutzt.** Das gilt für EXIF (auch GPS, Kamera, Autor, Software, Zeitangaben,
  Vorschaubild), IPTC, XMP, JPEG-Kommentare, PNG-Textblöcke, Farbprofil-Namen, Zeitstempel und Auflösungsangaben. Der Bericht sagt das in einem
  festen Satz (AK-7). Folge: Eine Auflösungsangabe im Bild beeinflusst die Erkennung nicht (Wiederholbarkeit, AK-23); der architect legt
  die Auflösung fest (A-6).
- **D-7: Texterkennung mit festen Sprachen `deu` und `eng`, beide Pflicht, nicht wählbar.** Tickets sind deutsch mit englischen
  Fehlermeldungen. Fehlt eines der beiden Sprachmodelle, läuft die Erkennung **nicht** (M-25): ein stilles Weiterarbeiten mit einer Sprache würde
  die Erkennungsgüte unbemerkt senken. Es gibt keine Auswahl der Sprache, keinen Parameter, keine eigenen Wörterbücher und keine Benutzerwortlisten.
- **D-8: Das Programm verändert den gelieferten Text nicht (keine Nachkorrektur), außer durch die feste Bereinigung D-9.** Begründung: Jede
  eigene „Verbesserung“ (zum Beispiel `O` zu `0`) wäre eine neue Erkennungsregel mit Fehlalarmen und würde Strukturerhaltung verletzen. Der Preis
  ist G-72 (ein falsch gelesener Wert wird eventuell nicht erkannt). **Texterkennung und „keine KI“:** Das Grundprinzip „keine KI im Produkt“
  wird nach Plan.md Kap. 9 so verstanden: Tesseract ist ein lokal laufendes Erkennungsprogramm mit einem fest installierten Modell (nach
  Plan Kap. 9 ein „lokales neuronales Netz“); es sendet nichts, lernt nichts und erzeugt keinen Text, den das Bild nicht zeigt. Dieser
  Hinweis steht in der Anleitung und im README (AK-79, AK-82); er ist für Datenschutz- und Informationssicherheitsbeauftragte gedacht.
- **D-9: Textbereinigung wie PDF D-4, fest und vollständig,** und Zeilen bleiben, wie die Texterkennung sie liefert (wie PDF D-5; keine
  Silbentrennung wird aufgelöst, der Bericht nennt die Zahl der Zeilen mit Bindestrich am Ende). Zusätzlich wird das Seitenende-Zeichen
  (U+000C, Formfeed), das Tesseract anhängen kann, wie jedes Steuerzeichen entfernt (PDF D-4 Punkt 4). Mehrere Leerzeilen am Anfang und Ende werden
  nicht verändert (nichts anderes wird gekürzt). Ein Text, der nach der Bereinigung nur aus Leerraum besteht, zählt als „kein Text“ (M-3).
- **D-10: Sicherheit der Erkennung (Konfidenz).** Die Texterkennung liefert je Wort eine Sicherheit von 0 bis 100. Ein Wort mit Sicherheit
  **unter 60** heißt „unsicher“. Entscheidungen:
  (1) **Kein Wort wird entfernt, ersetzt oder verändert**, weil es unsicher ist (D-8). Ein entstelltes Passwort darf nicht verschwinden, sondern
  muss im Eingabefeld stehen, damit der Anwender es von Hand markieren kann. (2) Der Bericht nennt Zahl der Wörter, Zahl und Anteil der unsicheren
  Wörter und Zahl der Zeilen mit unsicheren Wörtern. (3) Liegt der Anteil unsicherer Wörter **über 50 %** (bei mindestens 10 Wörtern), wird die Datei
  abgelehnt (M-26): Der Text ist dann überwiegend geraten und täuscht eine Prüfbarkeit vor. (4) Bei weniger als 10 Wörtern gibt es keine Ablehnung nach dem
  Anteil. Die Schwellen 60 und 50 % sind eine Festlegung (G-74); der architect darf sie nur mit gemessener Begründung ändern.
- **D-11: Rückfrage vor jedem Speichern einer Datei aus einem Bild.** Anders als bei PDF gibt es hier **immer** eine Rückfrage, weil es die Lücke
  „Text übersehen“ gibt, die kein Bericht zählen kann (G-73): „Der Text stammt aus einer Texterkennung. Sie kann Text auslassen oder falsch
  lesen. Haben Sie das Ergebnis mit dem Bild verglichen?“ mit „Fortfahren?“, Vorgabe „Abbrechen“ (Esc ebenso). Der Mensch entscheidet; es
  gibt keine Möglichkeit, die Rückfrage dauerhaft auszuschalten. Begründung: Eine Rückfrage kostet einen Klick, ein ungeprüftes Bild kann einen Namen
  an die KI geben.
- **D-12: Gescannte PDFs werden nicht angeschlossen, sondern ausdrücklich abgegrenzt.** Abgewogen: (a) PDF-Seiten als Bild darstellen (mit PDFBox) und dann
  dieselbe Texterkennung; (b) M-19 bleibt. Gegen (a): Darstellen braucht Schriften, Bildfilter und Java-Grafik der PDF-Bibliothek (neue Spuren-, Zeit- und
  Speicherrisiken: PDF D-8), vergrößert die Angriffsfläche und den Umfang um etwa die Hälfte; der Zweck (Screenshots von Fehlermeldungen, Konsolen und Tickets) verlangt es
  nicht. Entscheidung: **(b).** M-19 und M-20 bleiben mit ihren Stichworten; **nur der Wegsatz von M-19** („Texterkennung folgt später“) wird ersetzt
  durch: die Seite als Bild (PNG) speichern und diese Bilddatei öffnen. Das ist ein Weg, den es mit diesem Feature gibt. Ein späteres Feature
  „gescannte PDFs“ hängt davon ab, wie viele der Unterlagen gescannt sind (Frage B-3).
- **D-13: Kein Einfügen aus der Zwischenablage, keine Vorschau, kein Bearbeiten.** Das Bild kommt immer aus einer Datei, die der Anwender wählt.
  Das Eingabefeld ist wie bei jeder Datei schreibgeschützt; ein falsch gelesener Wert wird durch **Markieren von Hand** geschützt, nicht durch
  Korrigieren. Eine Bildvorschau im Programm gibt es nicht; der Anwender vergleicht in seinem Bildbetrachter (Hinweis in Anleitung, Bericht und Rückfrage). Begründung: Die Zwischenablage ist eine zweite
  Eingangsstelle für Bilder mit eigener Größen- und Formatprüfung (Frage B-1), und eine Vorschau erhöht Umfang und Speicherbedarf, ohne die Lücke
  „Text übersehen“ zu schließen.
- **D-14: Ort der Texterkennung fest, Prüfung nur bei Bedarf, ausfallsicher.** Das Programm sucht Tesseract, die Programmbibliothek und die
  Sprachmodelle **an genau einem festen Ort**, den die IT mit der Installation festlegt (welcher Ort: Frage F-5). Der Ort kommt **nie** vom Anwender, nie
  aus dem Bild, nie aus Eingabe, Einstellung oder Umgebungsvariable (sonst könnte jemand eine eigene Programmbibliothek oder ein eigenes Sprachmodell
  einschieben). Die Bibliothek wird **erst beim ersten Bild geladen**, nicht beim Programmstart und nicht bei anderen Dateien: Ein Rechner ohne Tesseract
  startet und arbeitet mit Text, Word, Excel und PDF wie bisher. Ist die Texterkennung nicht verfügbar, gibt es eine klare Meldung (M-24, M-25) und keinen Absturz.
- **D-15: Bibliotheken, Freigabe und Streichregel.** Genehmigt sind (11.12.2026) Tess4J und ein lokal installiertes Tesseract. **Jede weitere**
  Bibliothek, jedes Begleitpaket (auch jede zwingende Abhängigkeit von Tess4J), jedes Sprachmodell, jede mitgelieferte native Datei und jeder Download braucht
  vorher die ausdrückliche Freigabe des Nutzers (Abschnitt „Fragen zur Freigabe“). Der architect **hält an und fragt**, wenn sich etwas Weiteres als
  nötig zeigt; er nimmt keine Freigabe vorweg. Kann der architect für ein Kriterium nicht nachweisen, dass es mit der freigegebenen Auswahl erfüllbar ist, gilt wie bei PDF D-12: Ein Kriterium,
  das Ungeprüftes verhindern soll, wird **nicht gestrichen, sondern durch eine strengere Ablehnung ersetzt**. Kriterien, die nur Vollständigkeit oder
  Güte betreffen (AK-18, AK-23, AK-26, AK-69, AK-71 bis AK-74), dürfen als Grenze entfallen oder ihre Zahl ändern, **nur mit Messung und sichtbar beim Freigabe-Stopp**. Ein
  Kriterium zu Spuren oder Protokollausgabe (AK-54, AK-55) wird nicht gelockert: Ist es mit der freigegebenen Auswahl nicht erfüllbar, ist das eine Frage an
  den Nutzer, kein Grund, es zu streichen.
- **D-16: Meldungen.** Wie Stufe 1 D-13: fester deutscher Text, Grund und Weg, nie Dateiname, Ordnername, Bildinhalt, Metadaten, erkannter Text,
  Ausnahmetext oder Text der Bibliotheken. Neu und geändert siehe Abschnitt „Meldungen“.
- **D-17: Messvorgaben für die Güte (Festlegung des product-owner, vorläufig).** Die Zahlen in AK-18, AK-23, AK-26 und AK-69 bis AK-74 sind Schätzungen vor der ersten Messung.
  Der architect misst sie **vor dem ersten Produktcode** an Prüfbildern (Aufgabe 1) und darf sie mit Messung ändern; der Nutzer sieht jede Änderung
  beim Freigabe-Stopp. Eine Zahl wird nie nachträglich so gesetzt, dass sie die Messung gerade erreicht, ohne dass der Bericht die gemessene Zahl nennt.
- **D-18: Prüfbilder sind synthetisch und werden zur Laufzeit erzeugt.** Der Test zeichnet bekannten Text mit den Mitteln des JDK (Java 2D, headless,
  logische Schriften wie „Dialog“ und „Monospaced“) in ein Bild und speichert es als PNG oder JPEG; es gibt keine echten Bildschirmfotos und keine mit
  einem echten Werkzeug erzeugten Dateien (sie könnten Eigenschaften des Entwicklers enthalten). Die Schrift und das Betriebssystem stehen im Bericht,
  weil das Aussehen und damit die Erkennung davon abhängen. Beschädigte und böswillige Dateien (Abschnitt E) werden **ohne** das Bild-Programmpaket
  des JDK aus Bytes gebaut (AK-78), damit Erzeuger und Leser nicht dieselbe Bibliothek sind.

## User Story

Als Kollegin oder Kollege der KV-IT, die oder der interne Tickets und Betriebsdokumentation für eine KI aufbereitet, möchte ich ein
Bildschirmfoto (zum Beispiel einer Fehlermeldung, einer Konsole, einer Verwaltungsoberfläche oder einer Ticket-Ansicht) auswählen, seinen
Text per Texterkennung lesen, wie eingefügten Text prüfen und als pseudonymisierte Textdatei speichern, damit auch Informationen, die nur als Bild
vorliegen, einer KI als Lernbeispiel dienen können, ohne dass Namen, Server, Konten oder Passwörter oder verborgene Angaben des Bildes (Metadaten, Aufnahmeort, Vorschaubild)
mitgehen, und damit die Antwort der KI als Text wieder mit den Originalwerten lesbar wird.

Als IT-Verantwortlicher möchte ich, dass das Programm Bilder, die es nicht sicher lesen kann (beschädigt, zu groß, ohne Text, überwiegend unsicher gelesen,
böswillig gebaut), mit einer klaren Meldung ablehnt, dass der Anwender vor dem Speichern immer auf die Fehler der Texterkennung hingewiesen wird, dass
fehlendes Tesseract oder ein fehlendes Sprachmodell keinen Absturz und keine Auswirkung auf die übrigen Dateiformate hat und dass die neuen Bibliotheken nichts
schreiben, nichts protokollieren, nichts nachladen und kein Netz benutzen, damit ich das Programm freigeben kann.

## Akzeptanzkriterien

Je Beispiel Ja/Nein. Alle Beispiele und Testdaten sind erfunden. Grenz- und Fehlerfälle nennen die Meldung nach Abschnitt „Meldungen“.

### A. Datei wählen und Ablauf

- **AK-1 (Endung) [L].** `.png`, `.jpg` und `.jpeg` (beliebige Groß-/Kleinschreibung) werden angenommen. Abgelehnt mit M-1, ohne etwas zu laden:
  `.png.exe`, `.png.` (Punkt am Ende), `.pngx`, `.jpg.exe`, `.jpe`, `.jfif`, `.gif`, `.bmp`, `.tif`, `.tiff`, `.webp`, `.heic`, `.heif`, `.svg`, `.ico`, `.apng`.
  Alle bisher angenommenen Endungen (Stufe 1 und PDF) bleiben angenommen, alle übrigen bisher abgelehnten bleiben abgelehnt; die Endungsliste in M-1 nennt `.png`, `.jpg`, `.jpeg`.
- **AK-2 (Dateikopf muss zur Endung passen) [L].** Eine `.png`-Datei muss an Byte 0 mit der 8-Byte-PNG-Kennung beginnen, eine `.jpg`- oder `.jpeg`-Datei an Byte 0 mit
  `FF D8 FF`. Sonst M-7: eine Textdatei, eine PDF-, Word-, ZIP- oder GIF-Datei mit Endung `.png`; eine echte JPEG-Datei mit Endung `.png` (und umgekehrt);
  eine Datei mit einem Byte vor der Kennung. Eine leere Datei (0 Bytes) mit einer dieser Endungen ergibt M-3. Eine `.txt`-Datei mit Bildinhalt ergibt weiter M-6 (Stufe 1 AK-13).
- **AK-3 (nur lesen, begrenzt, eine normale Datei) [L].** Stufe 1 AK-2 und AK-3 gelten unverändert auch für Bilder (Ordner, Gerät, fehlende Datei, kein Recht, Link: M-2;
  höchstens Grenze plus ein Byte gelesen; Quelle sofort geschlossen, danach löschbar und verschiebbar). Je Ablehnungsfall gibt es mindestens einen Test mit einer Bilddatei.
- **AK-4 (Dateimodus) [L].** Nach erfolgreichem Laden zeigt das Eingabefeld den Text der Datei, ist schreibgeschützt, und die bisherige Fundliste ist geleert; die Zuordnung bleibt
  bis zum nächsten Scan. Stand vorher nicht leerer Text im Eingabefeld, fragt das Programm wie in Stufe 1 AK-4 vor dem Laden (Vorgabe „Abbrechen“). Während eines laufenden Scans oder Ladens ist „Datei öffnen“ gesperrt.
- **AK-5 (jeder Fehler lässt den Zustand unverändert) [L].** Bei jeder Ablehnung und jedem Fehler beim Laden (jede Meldung dieses Features, auch M-21, M-24 bis M-27) sind Eingabefeld, Fundliste, Zuordnung,
  Bericht und Statuszeile **unverändert** gegenüber dem Stand vor dem Laden; es entsteht keine halbe Ausgabe und kein Text im Zustand.
- **AK-6 (nur der Text wird gehalten) [L].** Nach dem Laden hält der Zustand des Programms den Text der Datei und die Zahlen des Berichts, **nicht** die Bytes des Bildes, keine Pixeldaten, kein Bildobjekt
  und kein Objekt der Texterkennung (Test: kein Verweis darauf). Nach Zurücksetzen, nach dem Laden einer anderen Datei und beim Beenden hält er auch den Text nicht mehr.
- **AK-7 (Bedienung wie bei Text, Dateibericht) [L].** Scannen, Fundtabelle, Abwählen, „Alle anwählen“, Markieren von Hand, Rückfragen vor Scan, Beenden und Zurücksetzen, Profil und eigene Begriffe verhalten sich wie
  bei Textdateien (wie PDF AK-6); die Dateifunktionen berühren die Zwischenablage nicht. Der Bericht nach dem Laden besteht aus festen Texten und Zahlen, ohne Inhalt, Namen und Pfade:
  Format (PNG oder JPEG); Breite mal Höhe in Pixeln; Zahl der Zeilen; Zahl der Wörter; Zahl und Anteil der unsicheren Wörter (D-10); Zahl der Zeilen mit unsicheren Wörtern; Zahl der Zeilen mit
  Bindestrich am Ende; Zahl aufgelöster und entfernter Zeichen (D-9); „Sprachen: deu, eng“; und die festen Sätze: „Der Text stammt aus einer Texterkennung. Sie kann Text auslassen oder falsch lesen.
  Vergleichen Sie das Ergebnis mit dem Bild.“ sowie „Metadaten, Grafiken und Text, den die Texterkennung nicht liest, werden nicht übernommen.“ Der Bericht bleibt sichtbar, bis die Datei verworfen wird.

### B. Bildprüfung ohne Texterkennung

- **AK-8 (Maße vor dem Dekodieren) [L].** Eine Prüfdatei, deren Kopf Maße über der Grenze nennt (zum Beispiel 100.000 mal 100.000 Pixel, auch bei winzigem Datenteil), wird mit M-23 abgelehnt,
  **ohne dass ein Pixel dekodiert wird** (Test: Zähler an der Dekodierung zeigt 0) und in höchstens 5 Sekunden.
- **AK-9 (Maß- und Pixelgrenzen) [L].** Je ein Test an der Grenze nach D-4: 20 mal 20 Pixel wird verarbeitet, 19 mal 20 und 20 mal 19 ergeben M-23; 10.000 Pixel Breite (und ebenso Höhe) wird verarbeitet, 10.001 ergibt M-23;
  genau 25.000.000 Pixel (zum Beispiel 5.000 mal 5.000) werden verarbeitet, 25.000.001 oder mehr ergeben M-23 (auch bei Breite und Höhe je unter 10.000). Die Meldung nennt die erlaubten Grenzen.
- **AK-10 (Dateigröße) [L].** Eine Bilddatei mit genau 10 MiB wird verarbeitet, eine mit 10 MiB plus einem Byte ergibt M-4, **bevor** sie gelesen wird (Stufe 1 AK-3).
- **AK-11 (strenges Dekodieren) [L].** Je eine Datei mit abgeschnittenem Ende, falscher Prüfsumme in einem PNG-Block, zu kurzem Bilddatenteil, fehlendem Bildende (`IEND` beziehungsweise `EOI`) und fehlendem Kopfblock ergibt M-7.
  Für ein abgeschnittenes JPEG und ein abgeschnittenes PNG, deren erste Hälfte noch Text enthält (Prüfbild mit Marke in der oberen Hälfte), steht die Marke weder in der Ausgabe noch in einer Meldung noch im Zustand: es wird nicht halb gelesen.
- **AK-12 (nicht unterstützte Varianten, kein Absturz) [L].** Je eine Datei mit: JPEG in CMYK oder YCCK; JPEG mit 12 Bit; PNG mit unzulässiger Kombination aus Farbtyp und Bittiefe; PNG und JPEG mit Breite oder Höhe 0; PNG mit einem unbekannten
  **kritischen** Block; PNG mit zwei Kopfblöcken. Jede endet mit M-7 oder M-23, ohne Absturz, ohne Ausnahmetext in der Meldung. Gültige Varianten werden geladen: PNG in Graustufen, mit Palette, mit Alphakanal, mit 16 Bit je Kanal, mit
  Zeilenverschränkung (Adam7); JPEG in Graustufen und in YCbCr, als Baseline und als Progressive. Je Variante ein Test (geladen, Maße im Bericht richtig).
- **AK-13 (Transparenz und Drehung) [L/T].** [L] Ein PNG mit Alphakanal wird auf Weiß dargestellt: dunkle Pixel auf vollständig transparentem Grund liegen danach auf Weiß (Prüfung der Pixelwerte). [T] Ein Prüfbild mit dunklem Text auf transparentem
  Grund ergibt denselben Text wie dasselbe Bild auf weißem Grund. [L] Ein JPEG mit EXIF-Drehung „90 Grad“ wird **nicht gedreht**: Die Maße im Bericht sind die der gespeicherten Pixel (D-5, G-78).
- **AK-14 (Daten nach dem Bildende, Standardbild) [L].** Ein PNG und ein JPEG mit einer Marke in angehängten Bytes nach `IEND` beziehungsweise `EOI` werden verarbeitet; die Marke steht nirgends. Ein PNG mit Animationsblöcken (APNG) und ein
  PNG mit zwei Bildern liest nur das Standardbild; Marken in späteren Einzelbildern stehen nirgends.

### C. Texterkennung und Text

- **AK-15 (Grundfall) [T].** Ein Prüfbild mit 5 Zeilen Text, darin je eine Marke (E-Mail-Adresse, IP-Adresse, Pfad, Servername mit Kontextwort, Kennwort mit Kontextwort), liefert den Text im Eingabefeld in der Reihenfolge der Zeilen von oben nach unten; jede
  Marke steht genau einmal im Text und wird vom Scanner als Fund gezeigt (Typ, Fundtext). Bild und Text stimmen in der Zeilenzahl überein.
- **AK-16 (feste Sprachen) [L].** Die Texterkennung wird mit genau den zwei Sprachmodellen `deu` und `eng` aufgerufen und mit keinem anderen (Test am Aufruf); der Bericht nennt „Sprachen: deu, eng“. Es gibt keine Bedienung und keine Einstellung dafür.
- **AK-17 (Umlaute und englische Meldungen) [T].** Ein Prüfbild mit je 10 Zeilen deutschem Text (Umlaute, `ß`) und englischen Fehlermeldungen liefert diese Zeilen mit höchstens dem in AK-72 genannten Zeichenfehler.
- **AK-18 (Tabellenzeile) [T].** Ein Prüfbild einer Ticket-Ansicht (linke Spalte Beschriftung, rechte Spalte Wert, einzeilige Zellen, 20 Zeilen) liefert für mindestens 90 % der Zeilen die Beschriftung und den Wert in **derselben Textzeile**, die Beschriftung zuerst. Ist das
  nicht erreichbar, gilt D-15 (gemessener Wert, Grenze G-75 mit Zahl; die Anforderung wird nicht stillschweigend gesenkt).
- **AK-19 (Bereinigung) [L].** Ein Test je Punkt von PDF D-4 mit fester Ausgabe der Texterkennung: Ligatur wird aufgelöst; geschütztes Leerzeichen wird Leerzeichen; weicher Trennstrich und Zeichen ohne Breite werden entfernt (auch mitten in einer Marke: sie wird danach
  als Fund erkannt); Steuerzeichen, unpaariges Ersatzzeichen, `U+FFFD` und das Formfeed `U+000C` am Ende werden entfernt; Umlaute, `ß`, `€`, Anführungszeichen, Bindestriche und Tabulatoren bleiben unverändert; die Zahl im Bericht stimmt.
- **AK-20 (Bereinigung ohne Fehlalarm) [L].** Die Bereinigung erzeugt keinen Fund: Jeder Satz der vorhandenen Negativkorpora, mit eingestreuten Ligaturen, geschützten Leerzeichen und weichen Trennstrichen als Texterkenner-Ausgabe, liefert dieselbe Fundzahl wie der eingefügte Satz.
- **AK-21 (Zeilen, Silbentrennung) [L].** Eine feste Ausgabe mit drei Zeilen, die auf einen Bindestrich nach Buchstabe oder Ziffer enden (zum Beispiel `…dbsrv-` und `ora01` in der nächsten Zeile), erscheint im Text mit unveränderten Zeilen; der Bericht nennt „3“.
  Kein Zeilenumbruch wird entfernt oder eingefügt. Ein Wert über ein Zeilenende wird nicht erkannt (G-76, Test `bekannteGrenze…`); eine von Hand gesetzte Markierung über beide Zeilen wird wie bei eingefügtem Text ersetzt, und die Ausgabe enthält den Wert nicht mehr.
- **AK-22 (keine Nachkorrektur) [L].** Liefert die Texterkennung (feste Ausgabe) `Sommer2O26!` mit dem Buchstaben O oder `rn` statt `m`, steht im Eingabefeld **genau dieser** gelieferte Text; das Programm ändert nichts (D-8). Der Text der Datei ist zeichengleich der bereinigten Ausgabe.
- **AK-23 (Wiederholbarkeit) [T].** Dasselbe Prüfbild zweimal geladen ergibt zeichengleichen Text (im selben Lauf und in einer zweiten JVM). Wird das mit der freigegebenen Auswahl nicht erreicht, steht die Abweichung (Zahl der abweichenden Zeichen je 1.000) im Bericht und als Grenze (G-86).
- **AK-24 (unsichere Wörter, Zählung) [L].** Mit fester Ausgabe samt Sicherheitswerten: ein Wort mit Sicherheit 60 gilt als sicher, mit 59 als unsicher (Test an der Grenze); der Bericht nennt Zahl und Anteil der unsicheren Wörter und der Zeilen mit unsicheren Wörtern richtig;
  das unsichere Wort steht **unverändert** im Text (D-10).
- **AK-25 (Ablehnung bei überwiegend unsicherem Text) [L].** Bei 10 Wörtern, davon 5 unsicher (genau 50 %), wird geladen; bei 6 von 10 (60 %) und bei 51 von 100 wird mit M-26 abgelehnt (Zahl der unsicheren Wörter und Anteil in der Meldung); bei 9 Wörtern, alle unsicher, gibt es keine Ablehnung nach dem Anteil (aber die Rückfrage nach D-11 und den Bericht).
- **AK-26 (Bild ohne Text) [L/T].** [L] Liefert die Texterkennung nichts, nur Leerraum oder nur Zeichen, die die Bereinigung entfernt, ergibt das M-3 („kein Text“); das Eingabefeld wird nicht geleert und nicht verändert (AK-5). [T] Von 20 Prüfbildern **ohne Text** (einfarbig weiß, einfarbig schwarz, Verlauf, Linien und Kreise, Schachbrett, farbiges Rauschen, Bild
  mit sehr kleinen Mustern, Bild mit Text nur aus Linien) wird keines geladen: jedes endet mit M-3 oder M-26. Wird das mit der Messung nicht erreicht, gilt D-15 und die Zahl wird mit Messung im Bericht genannt.
- **AK-27 (sehr kurzer Text) [T].** Ein Prüfbild mit einem einzigen Wort („Zugriffsfehler“) wird geladen (1 Wort, kein Mindestumfang); es gilt die Rückfrage nach D-11.
- **AK-28 (Text zu lang) [L].** Liefert die Texterkennung (feste Ausgabe) 1.000.000 Zeichen, wird geladen; bei 1.000.001 Zeichen (nach der Bereinigung gezählt) wird mit M-5 abgelehnt.
- **AK-29 (Fundgleichheit mit eingefügtem Text) [L].** Für das Referenz-Ticket und alle vorhandenen Positiv- und Negativkorpora gilt: Der Text, den die Texterkennung (feste Ausgabe) liefert, ergibt im Scanner **dieselben Funde** (Typ, Fundtext, Konfidenz, Quelle, Lage) wie derselbe Text, der
  eingefügt wird. Der Weg „Bild“ ändert den Scanner nicht.

### D. Verfügbarkeit der Texterkennung

- **AK-30 (Tesseract nicht vorhanden) [L].** Ist Tesseract am festen Ort nicht vorhanden (Test mit nachgestelltem Fehlen, ohne die echte Installation zu verändern), ergibt jedes Bild M-24; kein Absturz, kein Ausnahmetext, kein Pfad in der Meldung; der Zustand ist unverändert (AK-5);
  die Meldung nennt den Weg („Texterkennung nicht installiert, bitte die IT fragen“, Wortlaut Sache des engineers).
- **AK-31 (Programmbibliothek nicht ladbar) [L].** Ist die Programmbibliothek vorhanden, aber nicht ladbar (falsche Bauart 32/64 Bit, beschädigte Datei, abhängige Datei fehlt, nachgestellt), ergibt das M-24; die JVM läuft weiter; das nächste Bild nach Behebung wird verarbeitet,
  ohne dass das Programm neu gestartet werden muss, **oder** der Neustart steht im Wegsatz der Meldung (Entscheidung des architect, im Bericht).
- **AK-32 (Sprachmodell fehlt) [L].** Fehlt `deu`, fehlt `eng`, fehlen beide, oder ist eine der beiden Dateien leer oder beschädigt (nachgestellt), ergibt das M-25. Die Meldung nennt das betroffene Modell mit dem festen Namen `deu` oder `eng` (nie einen Pfad). Es wird **nicht** mit einer Sprache weitergearbeitet.
- **AK-33 (Prüfung nur bei Bedarf) [L].** Programmstart, Laden und Speichern von Text-, Word-, Excel- und PDF-Dateien und alle übrigen Funktionen laden weder Tess4J noch die Programmbibliothek noch ein Sprachmodell (Test: Zähler am Laden bleibt 0; Programmstart in zweiter JVM ohne Tesseract ohne Meldung und ohne Ausnahme).
  Beim ersten Bild wird geprüft (D-14).
- **AK-34 (fester Ort) [L].** Weder ein Pfad im Text oder im Bild, noch ein Wert im Dateinamen, noch eine Umgebungsvariable, noch eine Systemeigenschaft, noch eine Einstellung ändern den Ort, aus dem Programmbibliothek und Sprachmodelle geladen werden (Test in zweiter JVM: eine Umgebungsvariable und eine Systemeigenschaft zeigen auf einen Testordner mit
  einer Marke als Sprachmodell-Datei; die Marke wird nicht gelesen, das Modell dort nicht benutzt). Es gibt keine Bedienung für den Ort.

### E. Grenzen und böswillig gebaute Dateien

- **AK-35 (Grenzen) [L].** Jede Grenze aus D-4 hat zwei Tests (an der Grenze verarbeitet, Grenze plus eins abgelehnt): M-4 für 10 MiB, M-23 für Maße und Pixel (AK-9), M-5 für 1.000.000 Zeichen (AK-28), M-21 für die Zeit (AK-37).
- **AK-36 (Dekompressionsbombe) [L].** Ein PNG, dessen Bilddatenteil klein ist und entpackt viel größer als die Maße im Kopf verlangen (zum Beispiel 1 GiB Nullen), ein PNG mit sehr vielen kleinen Bilddatenblöcken, ein PNG mit einem Farbprofil-Block, der entpackt mehr als 16 MiB ergibt, ein JPEG mit
  Maßen 65.535 mal 65.535 und kleinem Datenteil und ein JPEG mit sehr vielen Fortschrittsstufen werden mit M-7, M-21 oder M-23 abgelehnt, in höchstens 10 Sekunden; es werden nie mehr als die erlaubten Pixel dekodiert (Zähler) und nie mehr als Grenze plus ein Byte entpackt; kein `OutOfMemoryError`.
- **AK-37 (Zeitgrenze) [L].** Die Zeitgrenze 60 Sekunden ist eine benannte Konstante (Test: Wert). Der Abbruchweg wird mit einer im Test verkürzten Grenze und einer absichtlich verlangsamten Texterkennung geprüft: M-21, kein Zustand, keine halbe Ausgabe, das Programm bleibt bedienbar, und das **verspätet eintreffende** Ergebnis der Erkennung wird verworfen und
  verändert Eingabefeld, Fundliste und Zuordnung nicht (Test: Ergebnis kommt nach der Meldung an). Eine laufende Erkennung blockiert eine folgende nicht (zweites Bild nach M-21 wird verarbeitet). Es gibt keine Abbruchtaste (G-77).
- **AK-38 (böswillig gebaute Dateien) [L].** Je eine Datei mit: einer Million winziger PNG-Blöcke; PNG-Blocklänge 4 GiB im Kopf; JPEG mit 100.000 Marker-Abschnitten; JPEG mit Abschnittslänge 65.535 über das Dateiende hinaus; Zeilenverschränkung bei der größten erlaubten Größe; PNG mit Palette, deren Einträge über der
  Anzahl liegen; PNG mit sich widersprechenden Maßen in zwei Blöcken. Jede endet in höchstens 30 Sekunden mit M-7, M-21 oder M-23; es gibt keinen Absturz, kein Hängen, keinen ungefangenen `OutOfMemoryError`, das Programm bleibt bedienbar, der Zustand ist unverändert, und die Meldung enthält nur den festen Text.
- **AK-39 (Speicher) [L].** Ein Prüfbild mit genau 25.000.000 Pixeln wird in der Standard-Speichereinstellung des Programms (der Wert steht im Bericht) ohne `OutOfMemoryError` dekodiert und an die (feste) Erkennung übergeben; der Spitzenverbrauch steht im Bericht. Nach dem Laden sind die Pixel nicht mehr erreichbar (AK-6).
- **AK-40 (Festigkeit der Texterkennung) [T].** Mindestens 200 verfälschte Bilddateien (zufällig veränderte gültige PNG- und JPEG-Dateien, fester Seed, Veränderungen in Kopf, Blöcken und Daten) werden in einer **zweiten JVM** nacheinander geladen: 0 Abstürze der JVM, 0 ungefangene Ausnahmen, jede Datei ist geladen oder mit genau einer Meldung abgelehnt,
  der Zustand nach jeder Ablehnung ist unverändert. Dasselbe Korpus läuft [L] mit fester Ausgabe der Erkennung.
- **AK-41 (Meldungen ohne Inhalt) [L].** Für jeden Ablehnungsgrund prüft ein Test mit Marken in Dateiname, Ordnername, Metadaten, Bildtext und Ausnahmetext, dass die Meldung keine dieser Marken, keinen Pfad, keinen Ausnahmetext, keinen Text der Bibliotheken (Tess4J, Tesseract, JNA, Bildbibliothek) und keinen erkannten Text enthält.

### F. Speichern

- **AK-42 (Ausgabe) [L].** Die Ausgabe ist eine `.txt`-Datei in UTF-8 ohne Kennung mit `\n` als Zeilenende. Ihr Text ist **genau der Text aus Bereich 3** (zeichengleich). Ein vom Produkt unabhängiger Test liest die Bytes streng als UTF-8 und vergleicht (wie PDF AK-38). Die Ausgabe enthält keinen anderen Text als den geprüften:
  keinen Bildnamen, keinen Bericht, keine Meldung, keine Metadaten.
- **AK-43 (Endung und Namen) [L].** Die Endung des Ziels ist `.txt`; fehlt sie, wird sie angehängt; jede andere Endung, auch `.png`, `.jpg` und `.jpeg`, ergibt M-16. Stufe 1 AK-50 gilt unverändert.
- **AK-44 (Vorschlag) [L].** Der vorgeschlagene Name ist `pseudonymisiert.txt` und enthält nichts vom Namen der Quelle (Test mit einer Marke im Quellnamen).
- **AK-45 (Voraussetzungen und Schreiben) [L].** Stufe 1 AK-48 (Original unverändert, Prüfsumme gleich), AK-49 (nur nach gültigem Scan; Rückfrage ohne angewählten Fund), AK-52 bis AK-55 (Ziel gleich Quelle, Ersetzen nur nach Rückfrage und atomar, neu anlegen, Schreibfehler) und AK-59 (Statuszeile „Datei gespeichert (n Stellen ersetzt). Die Originaldatei ist unverändert.“)
  gelten unverändert; je ein Test mit einer Bildquelle.
- **AK-46 (Rückfrage Texterkennung, immer) [L].** Vor jedem Speichern einer Datei aus einem Bild fragt das Programm nach D-11, **auch wenn der Bericht keine unsicheren Wörter nennt**; Vorgabe „Abbrechen“, Esc ebenso; bei „Abbrechen“ wird nichts geschrieben. Die Rückfrage kommt vor den übrigen Rückfragen
  (ohne angewählten Fund; vorhandenes Ziel). Sie lässt sich nicht abschalten. Text des Dialogs enthält weder Namen noch Inhalt.

### G. Rückübersetzung

- **AK-47 (Roundtrip) [L/T].** Bild laden, scannen (alle Funde angewählt), als `.txt` speichern, diese `.txt` mit „Datei zurückübersetzen…“ lesen und speichern: Das Ergebnis ist **byte-gleich** zum Text der Datei vor dem Ersetzen (UTF-8 ohne Kennung, `\n`). [L] mit fester Ausgabe der Erkennung für 100 zufällige
  synthetische Texte (fester Seed) und für das Referenz-Ticket; [T] mit echter Erkennung für das Referenz-Ticket (Fassungen aus AK-73) und 20 Prüfbilder. Verglichen wird mit dem **gelieferten** Text, nicht mit dem Soll-Text des Bildes (G-72).
- **AK-48 (Bild ist keine Quelle der Rückübersetzung) [L].** Wird eine `.png`, `.jpg` oder `.jpeg` als Quelle der Rückübersetzung gewählt, ergibt das M-22; nichts wird geladen, die Texterkennung wird nicht aufgerufen (Zähler 0), der Zustand bleibt.
- **AK-49 (falsch gelesener Wert, von Hand markiert) [L].** Wird ein von der Erkennung entstellter Wert (feste Ausgabe `Sommer2O26!`) von Hand markiert und ersetzt, liefert die Rückübersetzung den **gelesenen** Wert zurück, nicht den auf dem Bild stehenden; das ist Grenze G-72, Test `bekannteGrenze…`.
- **AK-50 (ohne Zuordnung) [L].** Nach „Beenden“, nach einem neuen Scan (nach Rückfrage) und nach „Zurücksetzen“ kann die pseudonymisierte Textdatei nicht mehr zurückübersetzt werden (G-6 gilt unverändert). Der feste Hinweis vor dem Speichern einer zurückübersetzten Datei (Stufe 1 AK-63) ist unverändert.

### H. Sicherheit

- **AK-51 (nur freigegebene Bibliotheken) [L].** Die Laufzeitabhängigkeiten sind **genau** Tess4J und die Pakete, die der Nutzer einzeln freigegeben hat (Fragen F-1 bis F-3); die Positivliste (Enforcer) ist um genau diese Einträge erweitert und um nichts sonst; kein neues Build-Plugin; jedes Paket,
  das nicht freigegeben wurde, ist ausgeschlossen, und das Programm läuft ohne es (Test: Klassenpfad enthält es nicht). `mvn clean verify` ist grün. Der Bericht nennt je Paket Name, Version, Lizenz, Zweck und „aufgenommen“ oder „ausgeschlossen“ mit Grund. Die Fremdbibliothek für PDF (PDFBox) bleibt in der freigegebenen Version
  (kein zweites, abweichendes Paket derselben Bibliothek im Klassenpfad).
- **AK-52 (Version und Schwachstellen) [L/Prüfer].** Der Bericht nennt für Tess4J, jedes aufgenommene Paket, Tesseract und die Bildbibliothek des Tesseract (Leptonica, falls benutzt) die gewählte Version und die zum Prüfzeitpunkt bekannten Sicherheitslücken samt Behandlung. Eine Version mit bekannter, nicht behandelter Lücke
  zu Speicher, Endlosschleife, Ausführen von Code oder externen Ressourcen ist nicht zulässig. Was sich mit den vorhandenen Mitteln nicht prüfen lässt (native Teile), steht als „nicht geprüft“, nie als „unbedenklich“.
- **AK-53 (Wächter) [L].** Klassen von Tess4J und JNA werden nur in **einem** Paket des Moduls `skillshield-io` benutzt (Test über die Importe aller fünf Module); die Texterkennung erhält nur Pixeldaten oder Bytes, **nie einen Dateipfad** (kein Laden des Bildes durch die native Bibliothek); die bestehenden Wächter (`LeseStellenTest`, `QuelltextWaechterTest`,
  `SpurenfreiheitIT`, `ArchitekturRegelnTest`, die Wächter gegen Netzwerk und Prozessstart) sind **nicht gelockert**; jede Erweiterung steht einzeln mit Begründung im Bericht. Es gibt weiter genau eine Lese- und eine Schreibstelle für Anwenderdateien; die Sprachmodelle und die
  Programmbibliothek gehören nicht dazu und werden nur von der Texterkennung selbst gelesen, nie von Java-Code des Programms.
- **AK-54 (Spuren) [L].** Nach Laden, Scan, Speichern, Abbruch, Zeitüberschreitung und jedem Fehler (auch M-24, M-25, M-27) mit Bilddateien enthalten Quellordner, Zielordner, Temp-Ordner und der Benutzerordner (`user.home`) der zweiten JVM **nichts Neues** außer der Zieldatei (wie `SpurenfreiheitIT`): insbesondere keine
  entpackte native Datei (JNA, Tess4J), kein Zwischenspeicher, keine Debug- oder Protokolldatei der Texterkennung, keine Kopie von Sprachmodellen, keine Bildkopie. Ist das mit der freigegebenen Auswahl nicht erfüllbar (zum Beispiel wenn eine Bibliothek ihre native Datei in den Temp-Ordner entpackt),
  **hält der architect an und fragt den Nutzer** (D-15); das Kriterium wird nicht gelockert.
- **AK-55 (keine Ausgabe der Bibliotheken) [L].** Bei einem vollständigen Durchlauf über alle Prüfbilder und alle Fehlerfälle in einer zweiten JVM, deren Standardausgabe und Standardfehlerausgabe **auf Prozessebene** aufgefangen werden (damit auch Ausgaben nativer Teile erfasst sind), und mit einem Handler am Protokollsystem
  kommt **keine Ausgabe** an, die einen erkannten Text, eine Marke, einen Dateinamen oder einen Pfad enthält. Bleibt eine Ausgabe der Bibliotheken ohne Inhalt (zum Beispiel Hinweise zur Auflösung), nennt der Bericht jede solche Zeile; ist sie abschaltbar, wird sie abgeschaltet. Der Test erzeugt dazu Prüfbilder mit Marken im Text, im Namen und in den Metadaten.
- **AK-56 (kein Netz, kein Nachladen, kein Prozess) [L/Prüfer].** [L] Die Wächter gegen Netz- und Prozess-APIen bleiben unverändert grün; das Programm startet keinen Prozess (Tesseract wird als Programmbibliothek benutzt, nicht als Programm) und öffnet keine Verbindung. [Prüfer] security bestätigt für Tess4J, JNA, Tesseract und Leptonica, dass sie im benutzten Weg keine
  Verbindung öffnen, nichts nachladen und keine Dateien außer Programmbibliothek und Sprachmodellen lesen.
- **AK-57 (kein Klartext in Zuständen und Strömen) [L].** `toString()` der neuen Zustandsobjekte enthält weder Inhalte noch Pfade noch Namen; ein vollständiger Durchlauf über alle Prüfbilder mit umgeleiteten Standardströmen erzeugt keine Marke dort; Ausnahmetexte und Texte der Bibliotheken erreichen nie eine Meldung, ein Protokoll oder die Statuszeile.
- **AK-58 (ohne Bildschirm) [L].** Laden, Dekodieren und Erkennung laufen mit `java.awt.headless=true` im Maven-Lauf; es öffnet sich kein Fenster, es wird keine Systemschrift für den Produktcode benötigt (Prüfbilder brauchen sie, D-18).
- **AK-59 (Manipulationsschutz der Programmbibliothek und der Modelle) [L/Prüfer].** Das Programm lädt die Programmbibliothek und die Sprachmodelle nur aus dem festen Ort (AK-34). Ob zusätzlich eine feste Prüfsumme vor dem Laden geprüft wird, entscheidet der Nutzer (Frage F-6); bis dahin ist die Antwort im Bericht „nicht geprüft“, und die Anleitung für die IT
  nennt den Schutz des Ortes durch Dateirechte (nur die IT darf schreiben).
- **AK-60 (Meldungen vollständig) [L].** Es gibt die Meldungen M-1 bis M-22 wie bisher belegt, dazu M-23 bis M-27; jede neue und jede für Bilder neu belegte (M-1, M-3, M-4, M-5, M-7, M-16, M-19 mit neuem Wegsatz, M-21, M-22) ist durch einen Test belegt (Ablehnung ausgelöst, Stichwort in der Meldung).

### I. Lecktest

- **AK-61 (Lecktest über alle Stellen) [L/T].** Das ist das zentrale Sicherheitskriterium. Für jede der folgenden Stellen baut ein Test eine Marke in eine Prüfdatei ein (und prüft zuerst, dass sie dort steht); das Ergebnis ist in jedem Fall entweder „Datei abgelehnt“ oder „die Marke steht nirgends roh in der Ausgabe“ (Suche in den rohen Bytes, UTF-8 und
  UTF-16, und im Text; zusätzlich nicht in Bericht, Statuszeile, Fenstertitel, Meldungen, Dialogtexten, Standardströmen und Protokoll). Stellen: JPEG-EXIF (Autor, Urheber, Bildbeschreibung, Benutzerkommentar, Software, Kamerahersteller und -modell, Seriennummer, Aufnahmezeit, GPS-Angaben), eingebettetes Vorschaubild
  mit Marke als Pixeltext, JPEG-Kommentarabschnitt, IPTC, XMP, Farbprofil-Name; PNG-Textblöcke (`tEXt`, `zTXt`, `iTXt`), `eXIf`, `tIME`, Farbprofil-Name (`iCCP`), `sPLT`; angehängte Bytes nach `IEND` und nach `EOI`; zweites Einzelbild einer Animation; Dateiname und Ordnername des Bildes; Name der Zieldatei; Text in einer Ebene
  der Bildmetadaten; Pixeltext in **zwei Schriftgrößen**, in Hell auf Dunkel und auf einem Hintergrundmuster, wo die Marke als Text gelesen und als Fund ersetzt wird **oder** (nicht gelesen) nirgends in der Ausgabe steht. Mindestens 25 Stellen insgesamt. Bei Pixeltext, der falsch gelesen wird, prüft der Test den eindeutigen Kern der Marke
  (Festlegung zu „Marke“); ein entstellter Rest im Text ist kein Lecktest-Fehler, aber im Bericht aufgeführt (Zahl).
- **AK-62 (Aktionen und externe Verweise) [L].** Ein Bild mit Pfaden, Adressen und Verweisen in den Metadaten (XMP mit `rdf:about`-Adresse, ICC-Profil mit Web-Adresse, EXIF mit Dateipfad) verursacht keine Verbindung und keinen Zugriff auf eine andere Datei; die Quelle ist byte-gleich; die Wächter bleiben grün.

### J. Oberfläche

- **AK-63 (Auswahldialog) [U].** Der Öffnen-Dialog zeigt `.png`, `.jpg`, `.jpeg` zusätzlich in der Liste der Dateitypen; der Speichern-Dialog bei einer Bildquelle bietet `.txt` mit dem Namen `pseudonymisiert.txt`; „Abbrechen“ und Esc ändern nichts.
- **AK-64 (Hinweistext) [L/U].** Der dauerhafte Hinweistext (Stufe 1 AK-74, PDF AK-54) enthält zusätzlich die Aussagen: Bilder werden per Texterkennung gelesen und als **Textdatei** gespeichert; die Texterkennung kann Text auslassen oder falsch lesen; das Ergebnis mit dem Bild vergleichen; Grafiken und Metadaten werden nicht übernommen;
  Texterkennung läuft nur auf diesem Rechner. Die Stichworte stehen im Test [L]; der Text ist bei 900 Pixeln Fensterbreite nicht abgeschnitten ([U] für die Darstellung; Breitenmessung ohne Bildschirm wie in Stufe 1).
- **AK-65 (Statuszeile) [L].** Die Statuszeile zeigt nach dem Laden „Datei geladen: Bild (PNG), 1920 × 1080 Pixel, 143 Wörter“ (Zahlen je nach Datei), ohne Namen und Pfad; nach dem Speichern die Meldung aus Stufe 1 AK-59.
- **AK-66 (Fenster friert nicht ein) [U].** Laden und Erkennen laufen im Hintergrund; die Statusleiste zeigt „Texterkennung läuft“; das Fenster zeichnet sich neu; „Datei öffnen“ und „Scannen“ sind währenddessen gesperrt.
- **AK-67 (Bedienelemente unverändert) [L].** Es gibt keine neue Funktion in der Oberfläche; Beschriftungen, Alt-Kürzel, Tastenkürzel und Tabulatorreihenfolge sind unverändert (der Test auf Kollisionsfreiheit läuft ohne Bildschirm).

### K. Bestehendes bleibt, Güte, Fehlalarme, Referenz-Ticket

- **AK-68 (Bestehendes unverändert, alt gegen neu) [L].** Der Quelltext der Erkenner, `ConflictResolver`, `Pseudonymizer`, `Reidentifier`, `Finding`, die Platzhaltersyntax und die Konfidenzwerte sind unverändert (`KernQuellenSiegelTest` und die weiteren eingefrorenen Vergleiche grün ohne Nachtrag). Für das
  Referenz-Ticket in drei Fassungen (ohne Profil, mit Beispielprofil, mit gemerktem `ArvisPro`) und alle vorhandenen Positiv- und Negativkorpora sind Fundlisten und Fundzahlen **gleich** denen vor dem Feature (Bericht nennt je Korpus Zahl vorher und nachher). Für Text, Markdown, Log, CSV, Word, Excel und PDF sind die gespeicherten
  Ausgaben der Prüfdateien **byte-gleich** zu denen vor dem Feature (Prüfsummen, eingefroren vor dem ersten Produktcode), und alle Meldungen M-1 bis M-22 sind außer der Endungsliste in M-1, dem Wegsatz von M-19 und der Quellenangabe in M-22 wortgleich.
- **AK-69 (Fehlalarm-Messung am Bildkorpus) [T].** An einem synthetischen Korpus von mindestens 40 Prüfbildern (zusammen mindestens 3.000 Wörter: Ticket-Ansichten, Konsolen mit Eingabeaufforderung, Fehlermeldungen mit Fehlercodes wie `0x80070005`, Stack-Zeilen, Verwaltungsoberflächen mit Menüs und Tabellen, Protokollzeilen mit
  Uhrzeiten, Datumsangaben, Versionsnummern, Ticket- und Change-Nummern, Fachbegriffe; hell auf dunkel und dunkel auf hell; Schriftgrößen 9 bis 16; PNG und JPEG), die **keinen** schützenswerten Wert enthalten, gibt es höchstens **1 Fund je 1.000 Wörter** (Vorgabe, D-17) und höchstens 5 Ablehnungen wegen M-26. Jeder Fund und jede Ablehnung wird mit
  Ursache im Bericht geführt: „Fehler der Texterkennung“ (der Soll-Text hätte keinen Fund ergeben) oder „Fehler des Erkenners“ (auch der Soll-Text ergibt ihn; gehört zum Erkenner, nicht hierher). Der Bericht nennt Zahl der Bilder, Wörter und Zeichen, das Ergebnis je Bild und die Fundzahl für den Soll-Text.
- **AK-70 (Muss stehen bleiben) [T].** Die Liste der Übersicht (Abschnitt 6: `Ticket #48213`, `Version 4.2`, `CHG0012345`, `Export`, `Abrechnungsexport`, `Dienst neu gestartet`, `Berechtigungsfehler`, `jdbc:oracle:thin:@`, `:1521` und die übrigen) wird von keinem Fund erfasst, wenn die Texterkennung sie richtig liest; liest sie sie falsch (zum Beispiel `CHGOO12345`),
  steht die Abweichung im Bericht, und es wird trotzdem kein Fund daraus, soweit der Erkenner es beim Einfügen des gelesenen Textes nicht tut (AK-29).
- **AK-71 (Erkennungsgüte, Wiederfinden) [T].** Ein Positivkorpus aus mindestens 40 Prüfbildern mit zusammen mindestens 150 Marken aller Typen, die der Scanner heute erkennt (je Typ mindestens 10 Marken; Marken stehen in Fließtext, Tabelle und Konsole), wird in vier Fassungen erzeugt: **sauber** (dunkel auf hell, Schriftgröße 11 bis 14, PNG), **dunkel** (hell auf dunkel, Konsole),
  **klein** (Schriftgröße 8 bis 9) und **JPEG** (Qualität 75). „Wiedergefunden“ heißt: Ein Fund deckt die Marke **vollständig** ab (Fundtext gleich Marke, richtiger Typ); ein zu kurzer, zu langer oder falscher Fund zählt als „teilweise“ und wird gesondert gezählt. Vorgabewerte (D-17): sauber mindestens 90 % insgesamt und mindestens 80 % je Typ; dunkel
  mindestens 80 %; klein und JPEG mindestens 70 %. Der Bericht nennt je Fassung und je Typ Zahl der Marken, wiedergefunden, teilweise, nicht gefunden und die Ursache jedes Misserfolgs („Zeile fehlt“, „Zeichen falsch gelesen“, „Kontextwort getrennt vom Wert“, „Erkenner“). Die Zeichenfehlerrate der Texterkennung je Fassung steht im Bericht
  (Vorgabe für sauber: höchstens 3 %).
- **AK-72 (Zeichenfehler) [T].** Die Zeichenfehlerrate im Sinne von AK-71 ist die Zahl der falschen, fehlenden und überzähligen Zeichen geteilt durch die Zahl der Zeichen des Soll-Textes; AK-17 gilt als erfüllt, wenn sie für die Umlaut-Prüfbilder höchstens 5 % beträgt.
- **AK-73 (Abnahme am Referenz-Ticket) [T].** Das Referenz-Ticket (Testfassung der Übersicht, Abschnitt 7) liegt als Prüfbild in drei Fassungen vor: **A** Ticket-Ansicht als Fließtext (Proportionalschrift 12 pt, dunkel auf hell, 100 %, PNG), **B** Konsolenausgabe (Monospace, hell auf dunkel, PNG), **C** Ticket-Ansicht als Tabelle (Beschriftung links, Wert rechts, PNG). Für jede Fassung, ohne Profil und
  mit Beispielprofil, gilt: Jeder Wert, den der Scan beim **eingefügten** Ticket ersetzt, steht in der Ausgabe nicht mehr (Pflichtliste wie Stufe 1 AK-80, auch von Hand markierte Werte) **oder** steht mit Ursache in der Lückenliste im Bericht („nicht gelesen“, „falsch gelesen“, „Kontextwort getrennt“). Der Anteil der Pflichtwerte, die ersetzt sind, beträgt mindestens 90 % bei A und mindestens 80 % bei B
  und C (Vorgabe, D-17). Alles, was beim eingefügten Ticket stehen bleibt, bleibt stehen (AK-70). Die Rückübersetzung der Ausgabe ergibt den gelieferten Text zeichengleich (AK-47). Die Lückenliste ist Teil des Prüfberichts, **nicht** versteckt: Die Anleitung nennt die Arten der Lücken (G-72, G-73).
- **AK-74 (Laufzeit) [T].** Laden und Erkennen eines Prüfbildes mit 1.920 mal 1.080 Pixeln und etwa 500 Wörtern dauert höchstens **15 Sekunden**, eines mit 25.000.000 Pixeln (D-4) höchstens **60 Sekunden** auf dem Prüfrechner (Vorgabe, D-17; die absoluten Zeiten, Prozessor und Zahl der Kerne stehen im Bericht). Der Anteil des Dekodierens und des Prüfens
  am Gesamtwert steht ebenfalls im Bericht. Ein absichtlich verlangsamter Erkenner lässt die Prüfung scheitern (AK-37).
- **AK-75 (Vorgabewerte werden vor dem Produktcode gemessen) [Prüfer].** Der Bericht des ersten Tasks nennt die gemessenen Werte zu AK-18, AK-23, AK-26, AK-69, AK-71 bis AK-74 und die Entscheidung, welche Vorgabe unverändert bleibt und welche mit Begründung geändert wird (D-17). Ein nicht erreichtes Kriterium wird nicht gestrichen, sondern als Frage an den Nutzer
  und als Grenze mit Zahl geführt.
- **AK-76 (Prüfdateien) [L].** Alle Prüfbilder sind synthetisch (Testdaten-Wächter grün; keine Metadaten eines Entwicklers; keine Programmangabe, kein Zeitstempel, keine Auflösungsangabe, die auf einen Rechner schließen ließe). Mindestens 15 beschädigte oder böswillige Dateien (Abschnitt E, AK-11, AK-12, AK-36, AK-38) sind **ohne** `javax.imageio` aus Bytes gebaut (AK-78).
  Prüfbilder für die Güte (AK-69, AK-71, AK-73) werden zur Laufzeit erzeugt, die Schrift und das Betriebssystem stehen im Bericht (D-18). Wo Tesseract fehlt, stehen die [T]-Kriterien als „übersprungen“ im Bericht.
- **AK-77 (Aufbau der Prüfbilder aus Bytes) [L].** Die in AK-76 genannten Dateien sind für einen unabhängigen Lesetest als gültig oder gezielt ungültig nachweisbar (gültige: ein Fremdleser des JDK liest sie; ungültige: er lehnt sie ab oder liefert ein anderes Ergebnis als das Programm; die Abweichung wird nicht zum Ausnutzen geführt).
- **AK-78 (Prüfbilder ohne das Bildpaket des JDK) [L].** Der Aufbau der Dateien nach AK-76 benutzt weder `javax.imageio` noch Tess4J noch Leptonica; Erzeuger und Leser sind nicht dieselbe Bibliothek (Test über die Importe der Testklassen).

### L. Dokumentation und Bestand

- **AK-79 (Anleitung für Anwender) [L].** `docs/betrieb/dateien-anleitung.md` bekommt einen Abschnitt „Bilder und Screenshots“ (keine neue Datei; einfache Sprache, keine Fachwörter der Verbotsliste): Ablauf in den fünf Schritten; Bild als **PNG** speichern, nicht aus der Zwischenablage; **die Ausgabe ist eine Textdatei, nie ein Bild**; **die Texterkennung macht Fehler**
  (verwechselt zum Beispiel `0` und `O`, `1` und `l`, lässt kleinen Text oder Text auf buntem Hintergrund aus) und „Vergleichen Sie das Ergebnis mit dem Bild“; was der Bericht und die Rückfrage vor dem Speichern bedeuten; was abgelehnt wird mit dem Weg (M-23 bis M-27); Bildqualität (100 % Anzeige, PNG statt JPEG, auf den Textbereich zuschneiden, kein
  Foto vom Bildschirm; **jede Empfehlung ist durch die Messung in AK-71 belegt**, sonst steht sie nicht dort); ein falsch gelesener Wert wird von Hand markiert; dass Metadaten und Grafiken nicht übernommen werden und das Original nicht weitergegeben wird; gescannte PDFs: Seite als PNG speichern (D-12); die Grenzen G-71 bis G-86 in einfachen Worten. Jedes Beispiel wird von einem Test
  belegt (wie Stufe 1 AK-82). Der Abschnitt „Welche Dateien gehen“ und G-14 („Kein PDF, keine Bilder“) werden angepasst. Die Anleitung wird weiter als `Anleitung-Dateien.txt` ausgeliefert, byte-gleich zur Quelle.
- **AK-80 (Anleitung für die IT) [L].** Eine kurze Anleitung für die IT beschreibt: Version und Herkunft von Tesseract und der Sprachmodelle (nach Freigabe F-4 und F-5), den festen Ort, Dateirechte (nur die IT schreibt), Prüfsummen der Modelle, einen Ablauf „läuft die Texterkennung?“ ohne echte Daten, Verhalten bei fehlender Installation und die Wirkung auf die Erkennung bei Versionswechsel
  (Güte-Messung wiederholen, G-86). Wo sie liegt und ob sie in die Auslieferung gehört, ist Frage A-5 an den architect; der Auslieferungsordner enthält ohne ausdrückliche Entscheidung weiter genau zehn Dateien.
- **AK-81 (Erste Schritte, Paket) [L].** `docs/betrieb/erste-schritte.md` bleibt bei höchstens 900 Wörtern; Punkt 7 nennt Bilder als „per Texterkennung, siehe Anleitung“ mit **nicht mehr Wörtern als bisher**. Die Positivliste des Pakets und der Test des Pakets bleiben unverändert, **ausgenommen** die neuen Einträge nach AK-51 und eine dort begründete Aufnahme der Tesseract-Dateien (nur nach Freigabe F-5).
- **AK-82 (README) [L].** `README.md` nennt Bilder (PNG, JPEG) als unterstütztes Format (Texterkennung, Ausgabe `.txt`), Tess4J und Tesseract als Fremdkomponenten mit Version und Lizenz, die Sprachmodelle, die Tatsache, dass die Texterkennung ein lokales Erkennungsmodell ist (D-8, Plan Kap. 9), und die Grenzen; die widersprüchlichen Stellen („Screenshots werden nicht bearbeitet“) sind angepasst
  (`DokumenteWiderspruchsfreiTest` grün).
- **AK-83 (Grenzen und Javadoc) [L].** Zu jeder bekannten Grenze G-71 bis G-86 gibt es einen Test `bekannteGrenze…`; `DateiGrenzenVollstaendigTest` ist auf G-71 bis G-86 erweitert (Abgleich mit Anforderung, Architektur, Anleitung und README); das Javadoc der neuen Klassen nennt die Entscheidungen D-n dieses Features und die Grenzen G-n.
- **AK-84 (Bestandstests) [L].** Alle bisherigen Tests laufen unverändert grün (Ausgangswert ist der Stand des letzten Laufs einschließlich der bekannten Ausnahme `LaufzeitUnterLastTest`). Geändert werden dürfen nur Tests, die `.png`, `.jpg`, `.jpeg` oder „Bilder“ als „abgelehnt“ oder „nicht unterstützt“ festhielten (Stufe-1-Test zu AK-1, `ErsteSchritteTest` Punkt 7, `DokumenteWiderspruchsfreiTest`, `DateiAnleitungTest`,
  `DateiGrenzenVollstaendigTest` für G-14, die Prüfung des Wegsatzes von M-19), die Enforcer-Positivliste (AK-51) und die Wächter nach AK-53; jede Änderung steht einzeln mit Begründung im Bericht, kein Test wird nur gelockert, um grün zu werden. Läuft ein Test ohne Bildschirm oder ohne Tesseract nicht, steht er als „übersprungen“ im Bericht, nie als bestanden.

## Meldungen

Neu und geändert; die übrigen aus Stufe 1 und PDF bleiben wortgleich. Wortlaut ist Sache des engineers; die Stichworte stehen im Test (AK-60). Jede Meldung nennt den Grund und, wo es einen gibt, den Weg; nie Dateiname, Ordner, Bildinhalt, Metadaten, erkannten Text, Ausnahmetext oder Text der Bibliotheken.

| Nr | Grund | Stichworte | Status |
|---|---|---|---|
| M-1 | Format nicht unterstützt | „Format“, die erlaubten Endungen (jetzt mit `.png`, `.jpg`, `.jpeg`) | geändert (Endungsliste) |
| M-3 | Datei leer oder **im Bild wurde kein Text erkannt** | „kein Text“; bei Bildern zusätzlich „erkannt“ | gilt auch für Bilder |
| M-4 | Bilddatei über 10 MiB | „zu groß“, „10“ | gilt auch für Bilder |
| M-5 | Text über 1.000.000 Zeichen | „zu lang“, 1.000.000 | gilt auch für Bilder |
| M-7 | kein gültiges Bild (Kopf, Endung passt nicht, abgeschnitten, beschädigt, nicht unterstützte Variante) | „gültig“, „Bild“ | gilt auch für Bilder |
| M-16 | Ziel nicht zulässig (auch: Endung nicht `.txt`) | „Ziel“, „.txt“ | gilt auch für Bilder |
| M-19 | gescannte PDF-Seiten ohne Text; Zahl der Seiten | „ohne Text“, „gescannt“, Zahl | **geändert (nur Wegsatz: Seite als PNG-Bild speichern und diese Datei öffnen; „Texterkennung folgt später“ entfällt)** |
| M-21 | Bearbeitung zu aufwendig (Zeit oder Speicher überschritten) | „zu aufwendig“ | gilt auch für Bilder |
| M-22 | PDF **oder Bild** kann nicht zurückübersetzt werden; die pseudonymisierte Textdatei wählen | „Textdatei“, „zurück“ | geändert (Quellen) |
| **M-23** | **Bildmaße nicht zulässig (zu klein oder zu groß; Pixelzahl); nennt die erlaubten Grenzen** | „Maße“, „Pixel“, die Grenzen | **neu** |
| **M-24** | **Texterkennung nicht verfügbar (Tesseract oder Programmbibliothek nicht vorhanden oder nicht ladbar); Weg: die IT** | „Texterkennung“, „nicht verfügbar“ | **neu** |
| **M-25** | **Sprachmodell fehlt oder ist beschädigt; nennt `deu` oder `eng`; Weg: die IT** | „Sprachmodell“, „deu“ beziehungsweise „eng“ | **neu** |
| **M-26** | **Text nicht sicher lesbar (mehr als die Hälfte der Wörter unsicher); Zahl und Anteil; Weg: größere Darstellung, Textbereich zuschneiden, PNG** | „nicht sicher“, Zahl | **neu** |
| **M-27** | **Texterkennung fehlgeschlagen (Fehler in der Erkennung, nicht Zeit und nicht Verfügbarkeit); erneut versuchen, bei Wiederholung die IT** | „Texterkennung“, „fehlgeschlagen“ | **neu** |

Nicht belegt für Bilder: M-6, M-8 bis M-15, M-18, M-20 (gelten nicht); M-2 und M-17 gelten unverändert. Auch für Bilder gilt: Ein Bild ist nie verschlüsselt, nie mit Makros; ein Bild mit Kennwort gibt es nicht.

## Bekannte Grenzen (Absicht, je als Test `bekannteGrenze…` festgehalten)

Nummern setzen die von PDF fort (G-52 bis G-70). Ändert sich die Zahl bei PDF noch, rückt die Nummerierung hier nach; die Zuordnung zu den AK bleibt.

- **G-71 Nur Text, nie ein Bild.** Farben, Layout, Logos, Grafiken, Diagramme, Symbole und Hintergründe gehen verloren. Die Rückübersetzung liefert eine Textdatei.
- **G-72 Die Texterkennung irrt.** Sie verwechselt Zeichen (`0` und `O`, `1`, `l` und `I`, `rn` und `m`, `5` und `S`), lässt Zeichen aus oder fügt welche ein. Ein **falsch gelesener Wert wird eventuell nicht erkannt** (Beispiel: ein Passwort mit einem Buchstaben O statt der Null in der Mitte ist
  weiter ein Passwort, kann aber unter die Regeln fallen). Nach dem Markieren von Hand enthält die Ausgabe den falsch gelesenen Wert nicht mehr; die Rückübersetzung liefert den **gelesenen** Wert, nicht den auf dem Bild stehenden. Das Programm korrigiert nichts (D-8).
- **G-73 Die Texterkennung kann Text auslassen**, ohne dass das Programm es merkt: kleine oder blasse Schrift, geringer Kontrast, Schrift auf Mustern oder Fotos, Hell auf Dunkel, Hinweisfenster und Tooltips, Text über Bildkanten, Text in Grafiken, Text hinter Überlagerungen. Der Bericht kann Fehlendes nicht zählen. Das Gegenmittel ist der Vergleich mit dem Bild durch den
  Anwender (Rückfrage nach D-11). Fehlender Text gelangt nicht in die Ausgabe (D-1).
- **G-74 Schwellen.** „Unsicher“ unter 60 und die Ablehnung über 50 % unsichere Wörter sind Festlegungen (D-10). Unsichere Wörter werden gezählt, nicht im Eingabefeld markiert. Ein falsch gelesenes Wort kann mit hoher Sicherheit gelesen werden.
- **G-75 Leserichtung und Spalten.** Mehrspaltige Seiten, Seitenleisten und Menüs neben dem Inhalt, Tabellen mit mehrzeiligen Zellen, Registerkarten und überlappende Fenster können in einer anderen Reihenfolge ausgegeben oder vermischt werden; ein Kontextwort kann dann von seinem Wert getrennt sein
  (Erkennung des Kontextworts schlägt fehl). Zugesichert sind nur die Zeilenreihenfolge einspaltiger Bilder und die Messwerte nach AK-18.
- **G-76 Zeilenumbruch und Silbentrennung** wie G-55: Ein Wert über ein Zeilenende wird nicht erkannt; das Programm löst keine Trennung auf. Der Bericht nennt die Zahl der Zeilen mit Bindestrich am Ende; Gegenmittel: von Hand markieren. Umbrüche der Anzeige (zum Beispiel ein langer Pfad in einem schmalen Fenster) wirken wie Umbrüche im Text.
- **G-77 Keine Abbruchtaste.** Erkennen lässt sich nicht abbrechen; die Zeitgrenze von 60 Sekunden begrenzt die Dauer (wie G-15, G-63). Bei sehr großen Bildern kann das Laden bis zu einer Minute dauern.
- **G-78 Gedrehte, gespiegelte, verzerrte Bilder und Fotos vom Bildschirm.** Die EXIF-Drehung wird nicht angewandt; schräg aufgenommene, gedrehte oder von Spiegelungen gestörte Bilder werden schlecht oder gar nicht gelesen. Zugesichert ist nur das Bildschirmfoto (Screenshot). Fotos vom Bildschirm sind nicht ausgeschlossen, aber nicht zugesichert; sie enden oft in M-26 oder M-3.
- **G-79 Nur lateinische Schrift in Deutsch und Englisch.** Andere Schriftsysteme (kyrillisch, griechisch, chinesisch und andere), Handschrift, Noten, Formeln und Barcodes/QR-Codes werden falsch oder nicht gelesen. Der Inhalt eines QR-Codes wird nicht gelesen und nicht ausgegeben.
- **G-80 Formate und Bilder je Datei.** Nur PNG und JPEG; je Datei ein Bild (Standardbild). Transparenz wird auf Weiß dargestellt: weiße Schrift auf transparentem Grund ist danach unsichtbar. Kleiner als 20 Pixel oder größer als 10.000 Pixel Kante, mehr als 25 Millionen Pixel oder über 10 MiB: abgelehnt.
- **G-81 Metadaten werden weder geprüft noch ausgegeben.** Das Original behält EXIF (auch GPS), Kamerangaben, Kommentare und angehängte Daten unverändert; es darf deshalb nicht weitergegeben werden. Die Ausgabe enthält sie nicht.
- **G-82 Kein Schwärzen im Bild.** Das Programm erzeugt kein geschwärztes Bild. Wer ein Bild an eine KI geben will, muss es selbst schwärzen; das Programm prüft es nicht.
- **G-83 Kein Einfügen aus der Zwischenablage, keine Vorschau, kein Ziehen und Ablegen.** Das Bild muss als Datei vorliegen (G-23).
- **G-84 Gescannte PDFs werden nicht gelesen** (M-19). Der Weg: die Seite als PNG speichern und diese Datei öffnen.
- **G-85 Absturz des nativen Teils.** Fällt der native Teil der Texterkennung trotz aller Prüfungen so aus, dass der Prozess endet (Fehler in nativem Code lassen sich in Java nicht fangen), geht die Zuordnung der laufenden Sitzung verloren (G-6). Speichern Sie die pseudonymisierte Datei, bevor Sie weitere Bilder laden. **Gilt nur, falls der architect keine Entkopplung nachweist** (Frage A-3); sonst
  entfällt die Grenze.
- **G-86 Ergebnis hängt von Version und Modellen ab.** Ein anderes Tesseract, andere Sprachmodelle (zum Beispiel „schnell“ statt „genau“), eine andere Auflösung der Eingabe oder eine andere Zahl von Rechenkernen kann den Text ändern; die Messwerte (AK-71, AK-73) gelten für die im Bericht genannte Auswahl. Nach jedem Wechsel ist die Messung zu wiederholen (Anleitung für die IT, AK-80).

## Abgrenzung

Nicht Teil dieses Features:

- **Bild als Ausgabe**, Schwärzen, Verpixeln, Überdecken, Entfernen von Metadaten aus dem Bild; jede Bildbearbeitung.
- **Gescannte PDFs und PDF-Seiten als Bild** (D-12); Mehrseiten-TIFF; Dateien mit mehreren Bildern.
- **Einfügen aus der Zwischenablage**, Aufnehmen von Bildschirmfotos im Programm, Vorschau des Bildes, Ziehen und Ablegen, Ordner und mehrere Dateien auf einmal.
- **Korrigieren des erkannten Textes** im Programm, Rechtschreibprüfung, Nachbearbeitung der Texterkennung, eigene Wörterbücher, Training eigener Sprachmodelle, Auswahl anderer Sprachen, Einstellungen zur Erkennung.
- **Lesen von Barcodes, QR-Codes, Handschrift, Formeln, Tabellen als Tabellen**, Wiederherstellen von Layout, Spalten und Leserichtung.
- **Neue Erkenner und Änderungen an Erkennern** (auch an `ConflictResolver`, `Pseudonymizer`, `Reidentifier`); jede weitere Bibliothek, jedes neue Build-Plugin, Apache POI; jeder Download und jedes nicht freigegebene Sprachmodell.
- **Erkennen und Auslassen von „Text übersehen“** durch das Programm (das kann kein Programm zuverlässig; Gegenmittel ist der Vergleich durch den Anwender).
- **Speichern der Zuordnung** (auch im Tresor), Prüfen von Dateinamen und Bildnamen (G-4).
- Änderungen am Verhalten von Text, Markdown, Log, CSV, Word, Excel und PDF (AK-68) außer der Endungsliste in M-1, dem Wegsatz von M-19 und der Quellenangabe in M-22.
- Die Anpassung von `Plan.md` (Aufgabe der Hauptsitzung nach der Freigabe).

## Bezug zu Plan.md

- Kap. 2: offline (kein Netz, Tesseract nur lokal, nichts nachgeladen: D-14, AK-34, AK-56), **keine KI** (Auslegung D-8 nach Kap. 9: lokales Erkennungsmodell, nicht lernend, nicht erzeugend), der Mensch entscheidet (immer Rückfrage D-11, Abwählen, Markieren von Hand), umkehrbar (AK-47), strukturerhaltend (D-8, D-9).
- Kap. 3: Ablauf (Eingabe, Scan, Prüfen, Export, Rückübersetzung). **Abweichung:** Der „Export“ ist bei Bildern eine Textdatei, nicht ein Bild (D-1).
- Kap. 4: Technologie. Tess4J ist dort vorgesehen und vom Nutzer genehmigt; Tesseract lokal installiert; **nicht** genehmigt: Apache POI und alles unter „Fragen zur Freigabe“ (D-15).
- Kap. 5: Architektur (Modul `skillshield-io`, ein eigenes Paket für die Texterkennung; Name bestimmt der architect).
- Kap. 9: Bilder/Screenshots. **Abweichung:** keine Tess4J-Boxen, kein Schwärzen, kein EXIF-Entfernen, weil kein Bild ausgegeben wird (D-1); übernommen: der Hinweis „Tesseract = lokales neuronales Netz“ (D-8).
- Kap. 10: Oberfläche (Statuszeile, Hinweistexte, Tastatur).
- Kap. 11: Sicherheit (kein Netzwerk-Code, kein Klartext in Logs, Schreibstellen unverändert zwei, keine Spuren: AK-53 bis AK-57).
- Kap. 13: Qualitätssicherung (Roundtrip, Negativkorpus, Fehlalarm-Messung, Recall je Typ, synthetische Testdaten, Zufallsdateien).
- Kap. 14: Roadmap v0.4 „Screenshots“.
- Nachträge vom 24.11.2026 (Schwerpunkt, Fehlalarme, Fremdbibliotheken), 13.12.2026 (Stufe 1, zweite Schreibstelle, Folgefeatures PDFBox und Tess4J) und der Stand des PDF-Features.
- `uebersicht-it-infrastruktur.md`: Abschnitt 1 (Leitlinien), 6 (Referenz-Ticket), 7 (Testdaten wächterkonform).

## Umfangsrahmen

Gedacht als **höchstens 7 Tasks** (die Aufteilung bestimmt der architect): (1) Stand einfrieren (Prüfsummen alt), Freigaben klären, Bibliotheken einbinden mit Enforcer, Wächter, Spuren und Protokoll, Prüfbild-Bau, **Messung der Vorgabewerte** (AK-51 bis AK-59, AK-75, AK-76, AK-78); (2) Bildprüfung ohne Texterkennung: Format, Maße, strenges Dekodieren, Grenzen,
böswillige Dateien (AK-1 bis AK-14, AK-35, AK-36, AK-38, AK-39, AK-41); (3) Texterkennung anbinden: Verfügbarkeit, Meldungen, Bereinigung, Konfidenz, Bericht, Zeitgrenze (AK-15 bis AK-34, AK-37, AK-40); (4) Oberfläche, Speichern, Rückübersetzung (AK-42 bis AK-50, AK-63 bis AK-67); (5) Gesamtprüfung: Lecktest, Fehlalarm-Korpus, Güte, Referenz-Ticket, Roundtrip, Laufzeit (AK-61, AK-62, AK-68 bis AK-74, AK-77); (6) Anleitung, IT-Anleitung, README, Erste Schritte (AK-79 bis AK-83); (7) Abschluss und Bericht (AK-84).

## Fragen zur Freigabe (an den Nutzer; nichts davon ist vorweggenommen, nichts wird ohne ausdrückliche Antwort eingebunden, geladen oder installiert)

- **F-1: Tess4J** (genehmigt am 11.12.2026): Welche Version darf es sein? Der architect schlägt eine vor und nennt Lizenz und bekannte Sicherheitslücken; der Nutzer bestätigt.
- **F-2: Mitgelieferte Abhängigkeiten von Tess4J.** Tess4J bringt weitere Pakete mit (nach Angabe des Nutzers unter anderem JNA und Bildbibliotheken; weitere sind möglich, zum Beispiel für Protokollausgabe, Dateihilfen oder PDF). Der architect liefert die vollständige Liste mit Name, Version, Lizenz und Zweck; der Nutzer gibt **jedes
  Paket einzeln** frei oder lehnt es ab. Besonders zu entscheiden: (a) **JNA** (lädt native Dateien; entpackt sie womöglich in einen temporären Ordner, was AK-54 verletzt); (b) **Bildbibliotheken** (zum Beispiel für zusätzliche Bildformate): ausschließen, wenn nicht nötig, denn Formate außer PNG und JPEG gehören nicht zum Feature (D-3);
  (c) eine **Protokollbibliothek**; (d) ein Paket, das eine schon freigegebene Bibliothek in eigener Fassung mitbringt (zum Beispiel PDFBox): gleiche Version oder Ausschluss.
- **F-3: Ausschluss.** Darf der architect Pakete von Tess4J, die für den benutzten Weg nicht nötig sind, ausschließen (im Bauplan), auch wenn Tess4J sie als Abhängigkeit nennt? Und: Darf er, wenn das Programm ohne ein Paket nicht läuft, dafür eine Rückfrage stellen statt es aufzunehmen? (Vorschlag des product-owner: ja, ausschließen und fragen.)
- **F-4: Tesseract selbst** (lokal installiert, genehmigt): Welche Version, aus welcher Quelle (Herausgeber des Windows-Installers), mit welcher Lizenzprüfung, von wem installiert (die IT oder der Anwender), auf welchen Rechnern (Anwender-Rechner, Entwicklungs- und Prüfrechner), und ob Programmdateien von Tesseract
  **mit dem Programm ausgeliefert** werden dürfen (Begleitpaket) oder nur eine Installation außerhalb des Programms in Frage kommt.
- **F-5: Sprachmodelle `deu` und `eng`** (Trainingsdateien, „traineddata“): Welche Fassung (schnell, Standard oder genau), von welcher Quelle, **wer lädt sie wann herunter** (das Programm lädt nie), mit welcher Prüfsumme, unter welcher Lizenz, auf welchen Rechnern und an welchem **festen Ort** sie liegen (D-14). Dieselbe Frage zum Ort von Tesseract. Ob die im Tess4J-Archiv mitgelieferten
  nativen Windows-Dateien (falls vorhanden) benutzt oder ausgeschlossen werden und stattdessen das lokal installierte Tesseract verwendet wird.
- **F-6: Prüfsumme vor dem Laden.** Soll das Programm vor dem Laden der Programmbibliothek und der Modelle eine fest hinterlegte Prüfsumme prüfen (Schutz gegen Austausch; aber jede neue Version von Tesseract oder jedes Modell verlangt dann eine neue Programmversion)? Vorschlag des product-owner: zunächst nein, nur Dateirechte und Dokumentation; entscheiden
  nach der Sicherheitsprüfung.
- **F-7: Prüfrechner.** Darf auf dem Entwicklungs- und Prüfrechner Tesseract mit beiden Modellen installiert und dürfen dort die [T]-Kriterien ausgeführt werden? Ohne diese Freigabe bleiben alle [T]-Kriterien „nicht geprüft“, also auch die Güte-, Fehlalarm- und Referenz-Ticket-Messungen (AK-69, AK-71, AK-73).
- **F-8: Kein Download im Produkt, einmaliger Download außerhalb.** Bestätigung, dass jeder Download (Tesseract, Modelle, Bibliotheken) **außerhalb** des Programms und nur durch die vom Nutzer benannte Person geschieht, und dass der Build danach ohne Netz läuft (soweit Maven die Bibliotheken schon im lokalen Speicher hat; der Nutzer nennt, ob der Build weiter Netz haben darf).

## Offene Fragen

### An den Nutzer (nicht blockierend, Empfehlung steht dabei; die Fragen zur Freigabe oben stehen davor)

1. **B-1: Einfügen aus der Zwischenablage später?** Der übliche Weg ist heute „Bildschirmausschnitt in die Zwischenablage“. Hier muss der Anwender das Bild vorher als PNG-Datei speichern (D-13). Empfehlung: **jetzt nicht**; erst der Probelauf (B-2) zeigt, ob es stört. Ein Einfügen wäre ein eigenes Feature mit eigener Größen- und Formatprüfung.
2. **B-2: Probelauf mit echten, unkritischen Bildschirmfotos nach der Fertigstellung?** Das Feature wird nur an erfundenen Prüfbildern getestet. Echte Bildschirmfotos haben Eigenheiten (Skalierung von 125 % oder 150 %, dunkle Darstellung, Schriftglättung, Fensterschatten, Menüs neben dem Inhalt), die kein Test zeigt.
   Empfehlung: **Ja**, mit 5 bis 10 eigenen Bildern ohne schützenswerte Inhalte (Ticket-Ansicht, Konsole, Fehlermeldungsfenster, Verwaltungsoberfläche), und die Antwort, **aus welchem Werkzeug** sie stammen und ob es Fotos vom Bildschirm sind. Ohne Probelauf bleibt die Praxistauglichkeit „nicht geprüft“.
3. **B-3: Wie viele eurer PDFs sind gescannt?** Diese werden weiter abgelehnt (M-19, D-12). Zählen Sie nach dem Probelauf; sind es viele, wäre „PDF-Seiten als Bild lesen“ ein eigenes Feature mit eigener Prüfung von Zeit, Speicher und Spuren der PDF-Bibliothek. Empfehlung: jetzt nicht.
4. **B-4: Zur Kenntnis, mit Bitte um Bestätigung:** Plan.md Kap. 9 hält fest, dass Tesseract ein lokales neuronales Netz ist; das Grundprinzip „keine KI im Produkt“ wird deshalb so ausgelegt, dass ein lokales, nicht lernendes Erkennungsmodell ohne Netz zulässig ist (D-8). Wenn die KV-Richtlinie das anders sieht, gilt diese Auslegung nicht, und das Feature ist nicht freigebbar. Empfehlung: bestätigen, und den Hinweis in
   die Freigabeunterlagen (Datenschutz und Informationssicherheit) übernehmen.

Zur Kenntnis (kein Beschluss nötig): Die Ausgabe ist Text (D-1); die Rückfrage vor dem Speichern gibt es immer (D-11); die Prüfung auf Tesseract geschieht erst beim ersten Bild (D-14), die übrigen Formate sind davon unabhängig.

### An den architect (technisch, keine Fachfrage an den Nutzer)

- **A-1 Stand und Bezug zum PDF-Feature.** Beim Schreiben ist das PDF-Feature nicht abgeschlossen (die Änderungen von M-19 bis M-22, der Dateibericht, die Bereinigung D-4, der Wächter für die Bibliothek und die Anleitungsänderungen sind in Arbeit). Dieses Feature setzt sie voraus (Bereinigung, Bericht, Rückfrage, Zeitgrenze, `.txt`-Ausgabe). Beginn erst nach Abschluss von PDF oder mit einer Abstimmung, welche Teile
  gemeinsam genutzt werden; die Nummern M-19 bis M-22 und G-52 bis G-70 sind sonst anzupassen.
- **A-2 Dekodieren und Bildbibliotheken.** Wer dekodiert: das Bild-Paket des JDK oder die native Bibliothek? Beachte: Zusätzliche Bildpakete im Klassenpfad (aus Tess4J) können im JDK-Bildpaket weitere Leser **einschieben**, die ohne Freigabe weitere Formate lesen (Gegenprobe zu D-3, AK-1, AK-2). Wie wird das verhindert (nur PNG und JPEG zulassen; Dateikopf selbst prüfen)? Wie werden Maße vor dem Dekodieren und das Zählen
  der Pixel (AK-8, AK-36) erreicht, wenn der Dekoder keine Grenzen kennt? Wie wird „keine Warnung, strenges Dekodieren“ (AK-11) mit dem JDK-Leser erreicht?
- **A-3 Absturz des nativen Teils (G-85).** Tess4J ruft native Funktionen im selben Prozess auf; ein Fehler dort beendet das Programm. Ein Prozessstart ist durch die Wächter ausgeschlossen. Gibt es eine Entkopplung ohne Prozessstart und ohne neue Bibliothek? Wenn nein: Grenze G-85 bleibt, und die Anleitung nennt den Weg („vor dem Laden weiterer Bilder speichern“). AK-40 beweist die Häufigkeit am Korpus.
- **A-4 Zeit und Speicher (D-4, AK-37, AK-39).** Wie wird die Zeitgrenze erzwungen, wenn der native Aufruf nicht unterbrochen werden kann (verspätetes Ergebnis verwerfen, Arbeitsfaden, Zahl der Kerne)? Wie viel Speicher braucht ein Bild mit 25 Millionen Pixeln mit der freigegebenen Auswahl, und trägt die Standardeinstellung des Programms? Messung an Prüfbildern; die Zahlen aus D-4 dürfen mit Messung geändert werden.
- **A-5 IT-Anleitung (AK-80).** Wo liegt sie, und gehört sie in die Auslieferung (heute zehn Dateien)? Empfehlung: in `docs/betrieb/`, nicht in die Auslieferung für Anwender.
- **A-6 Auflösung, Seitenaufteilung, Wörterbuch.** Welche Einstellungen (Seitenaufteilung für Zeilen und Tabellen, Auflösung der Eingabe, Vergrößern kleiner Bilder, Wörterbuch der Erkennung) ergeben die besten Werte für AK-18, AK-26, AK-69 und AK-71 an synthetischen Prüfbildern? Wichtig für Strukturerhaltung: Ein Wörterbuch der Erkennung kann Fachbegriffe, Pfade und Servernamen
  „verbessern“, also verändern (D-8 gilt für das Programm, nicht für die Erkennung); der architect misst, ob eine Einstellung ohne Wörterbuch zu weniger entstellten Werten führt, und entscheidet mit Messung. Die Auflösungsangabe kommt nicht aus den Metadaten des Bildes (D-6).
- **A-7 Spuren und Protokoll der Bibliotheken (AK-54, AK-55).** Entpacken Tess4J oder JNA native Dateien (Temp-Ordner, Benutzerordner)? Schreibt Tesseract Dateien (Debug- oder Protokolldatei) oder meldet es auf die Standardfehlerausgabe? Wie wird das lückenlos abgeschaltet, ohne Umgebungsvariablen oder Einstellungen zu benutzen, die ein Anwender setzen kann (AK-34)?
- **A-8 Wiederholbarkeit (AK-23).** Ist die Erkennung bei mehreren Kernen reproduzierbar? Wenn nein: Wie wird das erreicht, ohne die Zeitgrenze zu reißen?
- **A-9 Tests ohne Tesseract (AK-30 bis AK-33).** Wie wird die Texterkennung austauschbar, ohne den Produktcode für Tests zu öffnen (feste Ausgabe, verlangsamt, fehlend, beschädigt)? Wie wird „fehlt“ nachgestellt, ohne die echte Installation zu verändern?
- **A-10 Prüfbild-Aufbau (AK-76 bis AK-78, D-18).** Wie werden mindestens 15 beschädigte oder böswillige Dateien aus Bytes gebaut (PNG-Blöcke mit Prüfsummen, JPEG-Abschnitte), ohne das Format selbst zu erfinden? Welche logischen Schriften des JDK liefern auf Windows und im Maven-Lauf stabile Prüfbilder, und wie werden sie im Bericht benannt?
- **A-11 Versionsstand.** Welche Version von Tess4J, welche Abhängigkeiten, welche Lizenzen, welche bekannten Lücken (AK-51, AK-52)? Braucht Tess4J ein Paket, das nicht „zwingend“ ist? Dann **Frage an den Nutzer**, nicht aufnehmen.

### An security (für die Prüfung vorbereitet)

- **S-1 Native Angriffsfläche:** Bilddekoder (im JDK, in Tess4J-Paketen, in Leptonica), die Modell-Dateien von Tesseract (werden sie geprüft, bevor sie benutzt werden? Ein manipuliertes Modell ist ein Eingabeweg in nativen Code), und JNA (Laden beliebiger nativer Dateien über Suchpfad).
- **S-2 Ladeort und Austausch:** Suchpfad der Programmbibliothek (Reihenfolge der Suche: Programmordner, Systempfad, aktueller Ordner); Wirkung von Umgebungsvariablen (zum Beispiel für den Ort der Modelle); Schutz des festen Ortes durch Dateirechte; Frage F-6.
- **S-3 Spuren und Ausgabe:** entpackte Dateien, Debug- und Protokolldatei, Standardausgabe nativer Teile, Klartext in Fehlertexten (Ausnahmetexte von Tess4J enthalten Pfade oder Bilddaten?).
- **S-4 Vollständigkeit „was ausgegeben wird, wird geprüft“ (D-2):** Gibt es eine Stelle, an der Text oder Bildinhalt in die Ausgabe gelangt, ohne den Scanner zu durchlaufen (zum Beispiel Bereinigung, Meldung, Version der Texterkennung)? Der Lecktest AK-61 ist die Gegenprobe; die Liste der Stellen ist zu prüfen. Prüfen, ob die Versionskennung der Texterkennung irgendwo ausgegeben wird (nur im Prüfbericht, nicht in der Oberfläche).
- **S-5 Speicher und Zeit:** Dekompressionsbomben in PNG (Bilddaten, Farbprofil, Textblöcke), JPEG mit extremen Maßen und Fortschrittsstufen, sehr viele Blöcke; Abbruch eines nativen Aufrufs; verspätetes Ergebnis nach Zeitüberschreitung (AK-37).
- **S-6 Der Text lebt bis zum Verwerfen im Arbeitsspeicher (AK-6); die Pixeldaten und die Bytes des Bildes werden nach der Erkennung nicht gehalten.** Gibt es Zwischenspeicher der Bibliothek (Bildpuffer, Seitenpuffer), die Bildinhalte länger halten (nativer Speicher, der nicht freigegeben wird)?
- **S-7 Falsch positives Vertrauen:** Fehlt der Hinweis, dass die Texterkennung Text auslässt, oder lässt sich die Rückfrage (D-11) umgehen (zum Beispiel über eine Tastenfolge oder einen Pfad, der die Rückfrage nicht auslöst)?

## Nachtrag T-14 (18.12.2026): Nummern der bekannten Grenzen

Dieser Nachtrag geht dem Text davor vor, wo beide sich widersprechen. Im Code, in den Tests und in den Dokumenten heißen die
Grenzen dieses Features **G-99 bis G-125**, nicht G-71 bis G-86 (Abweichung A-7 der Architektur).

**Zuordnung der Nummern.** Die Grenzen G-71 bis G-86 der Anforderung heißen G-99 bis G-114, in derselben Reihenfolge und mit
demselben Inhalt: G-71 ist G-99, G-72 ist G-100, G-73 ist G-101, G-74 ist G-102, G-75 ist G-103, G-76 ist G-104, G-77 ist
G-105, G-78 ist G-106, G-79 ist G-107, G-80 ist G-108, G-81 ist G-109, G-82 ist G-110, G-83 ist G-111, G-84 ist G-112,
G-85 ist G-113 und G-86 ist G-114. Wo der Text davor „G-71“ bis „G-86“ nennt, sind die neuen Nummern gemeint.

**Neue Grenzen G-115 bis G-125** (Entstehung in der Architektur: Kap. 16, N-39, N-76, N-85, N-121):

- **G-115 Strenger Bildaufbau.** Ein Bild mit nicht sicher deutbarem Aufbau (falsche Prüfsumme, abweichende Längen, unbekannter Pflichtblock, fehlendes Ende, nicht unterstützte JPEG-Art, JPEG mit ungewöhnlicher Farbkennzeichnung) wird mit M-7 abgelehnt, auch wenn ein nachsichtiges Programm es zeigt.
- **G-116 Hängende Erkennung.** Kehrt die Texterkennung nach der Frist nicht zurück, meldet das Programm M-21; sie läuft im Hintergrund weiter, ein weiteres Bild geht, bei zwei hängenden wird jedes weitere Bild mit M-21 abgelehnt.
- **G-117 Graustufen.** Farbiger Text, der so hell ist wie sein Hintergrund (zum Beispiel Rot auf Grün), wird nicht gelesen.
- **G-118 Vergrößerung nur bis zur Pixelgrenze.** Kleine Bilder werden auf das Doppelte vergrößert, große nur so weit, dass 25 Millionen Pixel nicht überschritten werden; kleiner Text in sehr großen Bildern wird schlechter gelesen.
- **G-119 Farbprofile werden nicht angewandt.** Bei PNG ändert das nichts; bei JPEG mit eingebettetem Profil kann die Helligkeit abweichen (gemessen bis zu 56 von 255 Stufen).
- **G-120 Programmbibliothek, Modelle und abhängige DLLs.** Rechte und Besitzer werden nur für die Dateien des festen Ortes geprüft, nicht für die rund 25 weiteren DLLs; deren Schutz ist Sache der IT.
- **G-121 Wertarten, die oft nicht vollständig erkannt werden.** Gemessen bei sauberen Bildern: 73,5 % statt 90 %, dunkel 65,5 % statt 80 %; Servernamen, Datenbankdienste, Pfade, Webadressen und Tokens am schwächsten.
- **G-122 Kleine Schrift.** Bei Schriftgröße 8 bis 9 wurden 24,0 % statt 70 % wiedergefunden; 13 von 44 kleinen Bildern lehnt das Produkt mit M-26 ab.
- **G-123 Große, dicht beschriebene Bilder.** Eine volle Seite in 25 Megapixeln wird nach der Frist von 60 Sekunden mit M-21 abgelehnt (gemessen rund 61 Sekunden); dünn beschriebene Bilder brauchen rund 3 Sekunden.
- **G-124 Erkennen der Administratoren-Gruppe.** Die Besitzer-Prüfung erkennt die Gruppe über ein Verhalten von Java, das nicht zugesichert ist; ändert es sich, lehnt das Programm Bilder mit M-24 oder M-25 ab, bis es angepasst ist (kein Leck).
- **G-125 Kopieren markierter Textteile.** Strg+C auf einem markierten Ausschnitt des geladenen Textes kopiert den Originaltext ohne Rückfrage, auch bei Bildern; für die Weitergabe an eine KI gilt „Für KI kopieren“.

**Abweichung von AK-82.** Die README nennt JNA 5.19.1 (Apache-2.0) statt Tess4J, weil Tess4J nicht im Produkt ist (Weg B). Der Hinweis „Tesseract = lokales neuronales Netz“ steht im README und in der Anleitung für die IT.

