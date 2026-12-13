# Anforderung: Datei-Import und -Export, Stufe 1 (`datei-import-stufe1`)

Stand: 11.12.2026. Geschrieben vom product-owner. Alle Beispiele sind erfunden. Dieses Feature baut **keinen neuen
Erkenner** und ändert keinen bestehenden. Es lässt das Programm Dateien lesen, mit den vorhandenen Erkennern prüfen,
pseudonymisiert im selben Format speichern und (mit der Zuordnung der laufenden Sitzung) zurückübersetzen. Es ist
das erste Mal, dass das Programm beliebige Dateien des Anwenders liest und schreibt.

Grundlagen: `Plan.md` (Kap. 2, 3, 4, 5, 10, 11, 13, 14 und die Nachträge vom 24.11., 04.12., 07.12., 09.12. und
10.12.2026), `docs/features/uebersicht-it-infrastruktur.md` (Abschnitt 1, 6, 7), `docs/features/oberflaeche-mvp/
anforderung.md`, `docs/features/einsatzreife/anforderung.md`, `docs/features/tresor-grundlage/anforderung.md` und
`README.md`.

Reihenfolge der Datei-Features (vom Nutzer am 11.12.2026 genehmigt): (1) dieses Feature, ohne neue Bibliothek;
(2) später PDF mit PDFBox; (3) später Screenshots und OCR mit Tess4J. **PDF und Bilder gehören nicht zu diesem
Feature** (siehe Abgrenzung).

## Was ich nachgeprüft habe (Lesebefund, nichts gebaut, nichts ausgeführt)

- **Heute nur eingefügter Text.** Das Programm nimmt Text aus dem Eingabefeld (höchstens 1.000.000 Zeichen,
  `oberflaeche-mvp` D-10). Dateien sind laut `README.md` und Einsatzgrenzen (`einsatzreife` AK-42, Punkt 7) nicht
  unterstützt. Die Ordner `text`, `office`, `pdf`, `image`, `export` in `skillshield-io` enthalten keine Klassen.
- **Zuordnung nur im Arbeitsspeicher** (`oberflaeche-mvp` D-5). Der Tresor speichert nur eigene Begriffe, keine
  Zuordnung (Plan-Nachtrag vom 04.12.2026). Eine Rückübersetzung ist deshalb nur in der Sitzung möglich, in der
  gescannt wurde. Das gilt auch für Dateien (D-12, G-6).
- **Heute genau eine Schreibstelle und zwei Lesestellen.** Schreiben darf nur `TresorSchreibstelle`; lesen dürfen nur
  `ProfilDatei` und `TresorLesestelle`. `LeseStellenTest` sperrt in allen fünf Modulen Datei-APIen (`Files.`,
  `java.nio.file`, `ZipFile`, `java.io.File`, `new File(` und weitere) außerhalb dieser Klassen. Dieses Feature braucht
  deshalb **zwei neue, benannte Ausnahmen** (eine Lesestelle, eine Schreibstelle für Anwenderdateien) und erweiterte
  Wächter (AK-65, AK-66). Die Aussage „das Programm hat genau eine Schreibstelle“ in `README.md` stimmt danach nicht mehr.
- **Plan.md enthält zu Dateiformaten nur die Gliederung** (Kap. 3 „Export“, Kap. 4 „Apache POI, PDFBox“, Kap. 14
  „v0.3 Dateien“); es gibt kein ausführliches Kapitel. Apache POI wird in diesem Feature **nicht** verwendet (keine
  neue Bibliothek). Die Abweichung von Kap. 4 ist gewollt und wird per Nachtrag in `Plan.md` vermerkt (Aufgabe der
  Hauptsitzung, nicht dieses Features).
- **Nicht gelesen:** `docs/betrieb/erste-schritte.md` im Wortlaut (nur die Vorgaben dazu aus `einsatzreife`:
  höchstens 900 Wörter, Auslieferungsordner mit genau neun Dateien) und die Quelltexte der Oberfläche. Wo sich das
  auf Kriterien auswirkt, steht es bei „Offene Fragen an den architect“.

## Kennzeichnung der Kriterien

- **[L]** = ohne Bildschirm prüfbar (läuft in `mvn verify`, auch headless). **[U]** = nur am Bildschirm prüfbar; ein
  Prüfer ohne Bildschirm meldet [U]-Kriterien als „nicht geprüft“, nicht als bestanden. **[Office]** = nur auf einem
  Rechner mit Word beziehungsweise Excel prüfbar; sonst „nicht geprüft“.
- Geltung: ohne Zusatz für alle Formate. **[T]** nur Textformate (`.txt`, `.md`, `.log`, `.csv`). **[O]** nur
  Office-Formate (`.docx`, `.xlsx`). **[W]** nur `.docx`. **[X]** nur `.xlsx`.
- „Einheit“ = die kleinste Textmenge, die einzeln geprüft wird (D-4). „Fund“ wie im Kern (`Finding`).
- „Marke“ = eine eindeutige erfundene Zeichenfolge (zum Beispiel `lecktest-07@kv-beispiel.example`), die ein Test an
  einer Stelle der Eingabedatei einbaut, um zu prüfen, ob sie in Ausgabe, Meldungen oder Spuren auftaucht.

## Entscheidungen (ohne Rückfrage getroffen: möglichst viel schützen, im Zweifel kleiner und einfacher)

- **D-1: Umfang und Streichregel.** Formate: `.txt`, `.md`, `.log`, `.csv`, `.docx`, `.xlsx`. Die Office-Formate
  sollen mit Bordmitteln des JDK (ZIP und XML) gelesen und geschrieben werden. Kann der architect für ein Office-Format
  nicht nachweisen, dass die Kriterien der Abschnitte C bis E ohne neue Bibliothek erfüllt werden, **entfällt dieses
  Format als dokumentierte Grenze**: Seine Endung wird dann wie jede unbekannte Endung abgelehnt (AK-1), alle mit
  [W] beziehungsweise [X] gekennzeichneten Kriterien entfallen, die Anleitung und der Bericht nennen es als Grenze.
  Fällt eine gemeinsame Grundlage aus (AK-22 bis AK-27 nicht erfüllbar), entfallen beide Office-Formate. Die
  Textformate und alles übrige bleiben gültig; das Feature kippt nicht. Der architect begründet die Entscheidung
  in `architektur.md`, sie wird beim Freigabe-Stopp sichtbar.
- **D-2: Eine Datei zur Zeit, das Format bestimmt die Endung.** Der Anwender wählt genau eine Datei. Die Endung
  (Groß-/Kleinschreibung egal) legt das Format fest; ein Format wird nie aus dem Inhalt erraten. Bei Office-Dateien
  muss der Inhalt zur Endung passen (AK-20). Alles andere wird mit fester Meldung abgelehnt.
- **D-3: Dateimodus statt zweitem Ablauf.** Eine geladene Datei erscheint als Text im Eingabefeld (Textformate: der
  ganze Text; Office: eine Zeile je Einheit). Solange eine Datei geladen ist, ist das Eingabefeld schreibgeschützt,
  damit die Fundstellen zur Datei passen. Danach läuft alles wie bei eingefügtem Text: Scannen, Fundtabelle, Abwählen,
  „Alle anwählen“, von Hand markieren, Text für die KI in Bereich 3. Neu sind nur: Datei öffnen, Datei speichern,
  Datei zurückübersetzen. Es gilt dieselbe Regel „Schutz geht vor“ (alle Funde angewählt, keine Funktion „Alle
  abwählen“).
- **D-4: Gleicher Scanner, Einheiten.** Dieselben Erkenner wie bei eingefügtem Text, mit Profil und eigenen Begriffen
  (soweit geladen beziehungsweise entsperrt). **Textformate: die ganze Datei ist eine Einheit** (Funde damit gleich
  denen des eingefügten Textes). **Office: jede Einheit wird für sich gescannt** (docx: ein Absatz; xlsx: eine
  Zeichenfolge, siehe AK-37 und AK-42). Folge: Ein Fund reicht nie über zwei Einheiten, und ein Stichwort in der
  Nachbarzelle oder im Absatz davor wird nicht gesehen (G-3). Begründung: Ein Fund über zwei Absätze oder Zellen
  ließe sich nicht in zwei getrennte Textstellen der Datei schreiben; die kleinere, sichere Lösung ist, ihn gar nicht
  erst entstehen zu lassen.
- **D-5: Größen- und Mengengrenzen (fest, je ein Test an der Grenze).** Die Zahlen sind eine Festlegung des product-owner
  nach dem Richtwert „Dokumente ohne Bilder sind klein“; der architect darf sie nur mit gemessener Begründung ändern,
  und der Nutzer sieht es beim Freigabe-Stopp.

  | Grenze | Wert |
  |--------|------|
  | Textdatei (Bytes) | höchstens 4 MiB |
  | Office-Datei (Bytes, komprimiert) | höchstens 10 MiB |
  | Text einer Datei (Zeichen, nach dem Dekodieren, alle Formate) | höchstens 1.000.000 (wie bei eingefügtem Text) |
  | Einträge im ZIP | höchstens 300 |
  | entpackte Größe je Eintrag | höchstens 16 MiB |
  | entpackte Größe aller Einträge | höchstens 32 MiB |
  | Einheiten (nur nicht leere) | höchstens 100.000 |
  | Verschachtelungstiefe im XML | höchstens 100 |

  Es wird nie mehr als Grenze plus ein Byte gelesen oder entpackt. Größenangaben im ZIP-Kopf werden nicht geglaubt;
  gezählt wird, was tatsächlich gelesen wird.
- **D-6: Zeichensatz bei Textformaten.** Gelesen werden UTF-8 (mit und ohne Kennung am Dateianfang, „BOM“) und
  Windows-1252 („ANSI“). Ablauf: Zuerst strenge UTF-8-Prüfung; besteht sie, ist es UTF-8. Besteht sie nicht, gilt
  Windows-1252, außer die Datei enthält eines der fünf in Windows-1252 nicht belegten Bytes (0x81, 0x8D, 0x8F, 0x90,
  0x9D); dann wird sie abgelehnt. UTF-16, UTF-32 und Dateien mit NUL-Byte werden abgelehnt (keine Textdatei im
  gemeinten Sinn). Geschrieben wird im **selben Zeichensatz mit derselben Kennung** wie gelesen. Der Anwender kann den
  Zeichensatz nicht wählen (kleinere Lösung); der Dateibericht nennt ihn (G-8). Ein Zeichen, das im Zeichensatz der
  Datei nicht darstellbar ist, wird nie durch ein Ersatzzeichen ersetzt; die Datei wird dann nicht gespeichert.
- **D-7: Office: Positivliste statt Verbotsliste.** Eine Office-Datei wird nur verarbeitet, wenn **jeder** Teil des
  Archivs auf einer festen Liste bekannter Teile steht und für jede Teilart genau eine der Regeln „durchsucht und
  ersetzt“, „unverändert übernommen“, „entfernt“ oder „Datei abgelehnt“ gilt. Was nicht auf der Liste steht, lässt die
  Datei scheitern. Damit wird nie stillschweigend etwas durchgelassen, das niemand geprüft hat. Begründung: Ein Word-
  oder Excel-Paket kann Text an vielen Stellen verstecken (gelöschter Text der Änderungsverfolgung, Kommentare,
  Diagramme, Bilder, Druckereinstellungen, Vorlagenverweise); eine Verbotsliste würde jede vergessene Stelle
  durchlassen. Die Regeln:

  | Inhalt | Regel | Grund |
  |--------|-------|-------|
  | Haupttext, Tabellen, Textfelder (docx); Texte in Zellen (xlsx: gemeinsame Zeichenfolgen, Inline-Texte, Text-Ergebnisse) | durchsucht und ersetzt | Kern der Aufgabe |
  | Kopf- und Fußzeilen, Fuß- und Endnoten (docx) | durchsucht und ersetzt | Servernamen und Namen stehen oft in Fußzeilen |
  | ausgeblendete Blätter, Zeilen, Spalten, ausgeblendeter Text | durchsucht und ersetzt wie sichtbarer Text; im Dateibericht gezählt | Ausblenden schützt nicht |
  | Feldanweisungen (docx) und Ziele von Hyperlinks | durchsucht und ersetzt | Webadressen und Pfade stehen dort |
  | Dokumenteigenschaften (Autor, zuletzt gespeichert von, Titel, Thema, Schlagwörter, Kategorie, Beschreibung, Firma, Manager, eigene Eigenschaften, Liste der Blattnamen) | **entfernt** (der Teil bleibt, sein Inhalt ist leer) | klassische Leckstelle; nicht umkehrbar (G-5) |
  | Kommentare, Antworten auf Kommentare, Personenliste | **Datei abgelehnt** | Autorennamen und Text; Anwender löscht sie und lädt neu |
  | Änderungsverfolgung jeder Art (eingefügter, gelöschter, verschobener Text, Formatänderungen) | **Datei abgelehnt** | gelöschter Text bleibt sonst in der Datei |
  | Bilder, Miniaturansicht, Diagramme, Zeichnungen, SmartArt, eingebettete Objekte und Dateien | **Datei abgelehnt** | Text in Bildern ist erst mit Stufe 3 (OCR) prüfbar |
  | Zellformeln (xlsx) | **Datei abgelehnt** | Text in Formeln, Werte aus anderen Blättern; Weg: „als Werte einfügen“ |
  | Makros, ActiveX, makrofähige Inhaltstypen | **Datei abgelehnt** | ausführbarer Inhalt |
  | externe Verknüpfungen (Dateien, Daten, Vorlagen, externe Bilder), außer Hyperlinks | **Datei abgelehnt** | Pfade, Netzzugriffe beim Öffnen |
  | benutzerdefinierte XML-Daten, Tabellenobjekte, Pivot, Datenverbindungen, Druckeinstellungen, alles Übrige außerhalb der Liste | **Datei abgelehnt** | nicht geprüft (G-10) |
  | Zahlen, Datums-, Wahrheits- und Fehlerwerte in Zellen (xlsx) | unverändert, **nicht geprüft** (G-2) | keine Texte; ausdrücklich im Dateibericht genannt |
  | Formatvorlagen, Design, Schriften, Nummerierung, Seiteneinstellungen (reine Formatteile) | unverändert übernommen (byte-gleich) | tragen keinen frei eingegebenen Text; Restsuche (D-8) |
  | Passwortschutz auf Dateiebene, alte Binärformate (`.doc`, `.xls`) | **Datei abgelehnt** | nicht lesbar, ohne Bibliothek nicht sicher |

- **D-8: Restsuche als Netz unter der Positivliste.** Nach der Umwandlung durchsucht das Programm **alles übrige
  Textliche** der Ausgabe mit demselben Scanner: alle Textknoten und Attributwerte der übernommenen Teile (zum Beispiel
  Blattnamen, Lesezeichennamen, Alt-Texte von Formen, Marken von Inhaltssteuerelementen, definierte Namen, Kopf- und
  Fußzeilen der Druckansicht in Excel), ausgenommen Namensraumangaben und eine feste, dokumentierte Liste technischer
  Stellen, die laut Format keinen frei eingegebenen Text aufnehmen (zum Beispiel Zellbezüge, Stilnummern, numerische
  Zellwerte). Gibt es dort einen Fund, den der Anwender nicht ausdrücklich abgewählt hat, wird **nicht gespeichert**
  (Meldung ohne Inhalt, mit Zahl). Begründung: Das Programm kann nicht jeden Ort kennen, an dem Word oder Excel Text
  ablegen; eine solche Stelle darf nie stillschweigend durchgehen. Gegenmittel gegen Fehlalarme: AK-71.
- **D-9: Metadaten und ZIP-Hülle.** Eigenschaften werden entfernt (D-7). Die Ausgabe-ZIP wird neu geschrieben: nur
  Name und Inhalt je Teil, feste Zeit (1. Januar 1980), kein Kommentar, keine Zusatzfelder (Zeiten, Benutzerkennungen,
  Dateisystemangaben des Originals). Gleiche Eingabe und gleiche Auswahl ergeben byte-gleiche Ausgabe.
- **D-10: Speichern.** Das Original wird nie verändert und nie zum Schreiben geöffnet. Der Anwender wählt Ort und Name.
  Der Vorschlag ist ein allgemeiner Name (`pseudonymisiert` mit der Endung der Quelle), **nicht** vom Namen der Quelle
  abgeleitet, weil Dateinamen Namen enthalten können und die Ausgabedatei weitergegeben wird. Die Endung muss die der
  Quelle sein (Datei „im selben Format“; schützt vor dem Speichern als ausführbare Datei). Ziel gleich Quelle ist
  verboten. Eine vorhandene Zieldatei wird nur nach Rückfrage (Vorgabe „Abbrechen“) ersetzt. Kein Zwischenspeichern von
  Klartext außerhalb des Arbeitsspeichers: Das Programm entpackt nie auf die Platte und legt keine Dateien im
  Temp-Ordner an. Einzige Ausnahme: Beim **Ersetzen** einer vorhandenen Datei liegt kurz eine Zwischendatei mit dem
  Ergebnis im Zielordner, die bei Erfolg, Fehler und Abbruch entfernt wird (G-12); neue Ziele werden direkt
  geschrieben.
- **D-11: Dateinamen sind nicht prüfbar und nicht sichtbar in Meldungen.** Das Programm prüft Dateinamen und Ordnernamen
  nicht auf schützenswerte Werte (G-4). Es zeigt den Dateinamen (ohne Ordner) nur in einem Anzeigefeld im Fenster, nie im
  Fenstertitel, in der Statuszeile, in Meldungen oder Dialogtexten.
- **D-12: Rückübersetzung nur mit der Zuordnung der Sitzung.** Der Bestand kann für Text nur zurückübersetzen, solange
  die Zuordnung im Arbeitsspeicher besteht (`oberflaeche-mvp` D-5). Für Dateien gilt dasselbe, ohne Ausnahme: Die
  Zuordnung wird nicht gespeichert, auch nicht im Tresor. Das Programm kann damit eine pseudonymisierte Datei auch dann
  zurückübersetzen, wenn sie zwischendurch von der KI bearbeitet wurde, aber nur bis zum Beenden, zum nächsten Scan
  oder zum Zurücksetzen. Die Rückfragen vor diesen drei Ereignissen bleiben unverändert (AK-75).
- **D-13: Feste Meldungen.** Jede Ablehnung hat einen festen deutschen Text aus der folgenden Liste. Eine Meldung
  nennt den Grund und, wo es einen gibt, den Weg („Kommentare löschen und erneut laden“), nie einen Dateinamen,
  Ordnernamen, Teilnamen, Inhalt oder Ausnahmetext. Der genaue Wortlaut ist Sache des engineers; die Stichworte stehen im
  Test.

  | Nr | Grund | Stichworte |
  |----|-------|------------|
  | M-1 | Format nicht unterstützt | „Format“, die erlaubten Endungen |
  | M-2 | Datei nicht lesbar (keine normale Datei, nicht vorhanden, kein Zugriff) | „nicht gelesen“ |
  | M-3 | Datei leer oder ohne Text | „kein Text“ |
  | M-4 | Datei zu groß | „zu groß“, Grenze in MiB |
  | M-5 | Text zu lang | „zu lang“, 1.000.000 |
  | M-6 | Zeichensatz nicht unterstützt oder keine Textdatei | „Zeichensatz“ |
  | M-7 | kein gültiges Dokument (Aufbau, Endung passt nicht, defekt) | „gültig“ |
  | M-8 | passwortgeschützt, verschlüsselt oder altes Format | „Passwort“, „verschlüsselt“ |
  | M-9 | enthält Makros | „Makros“ |
  | M-10 | Archivgrenzen überschritten (Größe, Menge) | „zu groß oder zu viele Teile“ |
  | M-11 | unzulässiger Archivaufbau (Pfade, doppelte Namen, unstimmiges Verzeichnis) | „Aufbau“ |
  | M-12 | XML unzulässig (DOCTYPE, Entität, defekt) | „XML“ |
  | M-13 | nicht geprüfter Inhalt, mit Teilart: Bilder, Kommentare, Änderungen, Formeln, Diagramme oder Objekte, externe Verweise, sonstiges | die Teilart; „nicht geprüft“ |
  | M-14 | Fund an nicht ersetzbarer Stelle (Restsuche), mit Zahl | „Stelle“, Zahl |
  | M-15 | Fund oder Markierung reicht über mehrere Einheiten oder über Tabulator/Zeilenumbruch eines Absatzes | „nicht ersetzbar“, Zahl |
  | M-16 | Ziel nicht zulässig (Name, Endung, gleich Quelle, Ordner, Link, schreibgeschützt) | „Ziel“ |
  | M-17 | Datei nicht gespeichert (Schreibfehler) | „nicht gespeichert“ |
  | M-18 | Zeichen im Zielzeichensatz oder in XML nicht darstellbar (nur Rückübersetzung) | „nicht darstellbar“ |

- **D-14: Keine Fremdbibliothek, kein Plugin, kein Netz.** Nur JDK (Dateizugriff, `java.util.zip`, `javax.xml`). Das
  Positivlisten-Enforcer-Regelwerk bleibt unverändert. Wäre doch eine Bibliothek nötig, **hält der architect an und
  fragt den Nutzer**; er setzt nichts voraus (dann greift D-1).
- **D-15: Dateisystem-Eigenschaften.** Gelesen wird nur eine normale Datei (kein Ordner, kein Gerät, keine Pipe, kein
  symbolischer Link, keine Verbindung oder anderer Reparse-Punkt als die Datei selbst; Links werden nicht verfolgt).
  Ordner **im Pfad** dürfen Links sein, weil der Anwender den Ort wählt. Dateien auf Netzlaufwerken sind erlaubt (der
  Zugriff gehört dem Betriebssystem, das Programm enthält keinen Netzcode; G-11). Verknüpfungsdateien (`.lnk`) werden
  nicht aufgelöst (Endung nicht unterstützt).

## User Story

Als Kollegin oder Kollege der KV-IT, die oder der interne Tickets und Betriebsdokumentation für eine KI aufbereitet,
möchte ich eine Datei (Text, Markdown, Log, CSV, Word, Excel) auswählen, die erkannten sensiblen Stellen wie bei
eingefügtem Text prüfen und die pseudonymisierte Datei im selben Format speichern, damit ich ganze Dokumente statt
einzelner Textstücke weitergeben kann, ohne dass Namen, Server, Konten oder Passwörter in der Datei oder in ihren
versteckten Teilen (Eigenschaften, Kommentare, Fußzeilen) mitgehen, und damit die Antwort der KI als Datei wieder mit den
Originalwerten lesbar wird.

Als IT-Verantwortlicher möchte ich, dass das Programm Dateien, die es nicht vollständig prüfen kann, mit einer klaren
Meldung ablehnt, statt sie halb geprüft durchzulassen, und dass das Lesen und Schreiben von Dateien an genau zwei
bewachten Stellen im Programm liegt, damit ich das Programm freigeben kann.

## Akzeptanzkriterien

Je Beispiel Ja/Nein. Alle Beispiele und Testdaten sind erfunden; Testdateien werden zur Laufzeit im Test erzeugt oder
liegen als Ressourcen mit synthetischem Inhalt (keine mit Word oder Excel erzeugten echten Dateien, weil sie
Eigenschaften der Entwickler enthalten könnten). „Byte-gleich“ heißt: Inhalt, Größe und Änderungszeit sind unverändert.

### A. Datei wählen und Ablauf

- **AK-1 (Endungen) [L].** Angenommen werden `.txt`, `.md`, `.log`, `.csv`, `.docx`, `.xlsx` in beliebiger Groß-/
  Kleinschreibung. Abgelehnt mit M-1, ohne etwas zu laden und ohne Zustand zu ändern: `.pdf`, `.png`, `.jpg`, `.doc`,
  `.xls`, `.docm`, `.xlsm`, `.dotx`, `.dotm`, `.xltx`, `.rtf`, `.odt`, `.html`, `.json`, `.xml`, `.zip`, `.exe`, `.lnk`,
  `.docx.exe`, eine Datei ohne Endung und eine Datei mit Endung `.txt.` (Punkt am Ende).
- **AK-2 (nur eine normale Datei) [L].** Eine Datei wird gelesen, nie mehrere gleichzeitig. Ein Ordner, ein Gerät, eine
  nicht vorhandene Datei, eine Datei ohne Leserecht, ein symbolischer Link und eine Verbindung auf die Datei selbst
  (Link wird nicht verfolgt) ergeben M-2, ohne etwas zu laden. Das Ablegen mehrerer Dateien oder eines Ordners (AK-9)
  ergibt M-2. Tests mit symbolischen Links laufen, wo das Betriebssystem es ohne Administratorrechte erlaubt; sonst
  stehen sie mit ihrer Zahl als „nicht geprüft“ im Bericht (wie `einsatzreife` AK-38).
- **AK-3 (Laden) [L].** Die Datei wird höchstens bis Grenze plus ein Byte gelesen (Test am Eingabestrom mit einer
  1 GiB großen Datei: abgelehnt, nicht mehr als Grenze plus ein Byte gelesen), vollständig in den Arbeitsspeicher
  genommen und sofort wieder geschlossen: Direkt nach dem Laden lässt sich die Quelldatei löschen und verschieben
  (Test, auch unter Windows). Die Quelldatei wird nur zum Lesen geöffnet.
- **AK-4 (Dateimodus) [L].** Nach erfolgreichem Laden zeigt das Eingabefeld den Text der Datei (Textformate: ganzer
  Text; Office: eine Zeile je Einheit), ist schreibgeschützt, und die bisherige Fundliste ist geleert (wie `oberflaeche-
  mvp` D-4); die Zuordnung bleibt unverändert bis zum nächsten Scan. Stand vorher nicht leerer Text im Eingabefeld,
  fragt das Programm vor dem Laden „Der Text im Eingabefeld wird ersetzt. Fortfahren?“ mit Vorgabe „Abbrechen“; bei
  „Abbrechen“ ändert sich nichts. Während eines laufenden Scans ist „Datei öffnen“ gesperrt.
- **AK-5 (Scan wie bei Text) [L].** Scannen, Fundtabelle (Typ, Fundtext, Stufe, Platzhalter), Abwählen, „Alle
  anwählen“ (es gibt weiterhin kein „Alle abwählen“ und keine Stufenfilter), Markieren von Hand (alle Vorkommen),
  Bereich 3 und die Rückfrage vor einem Scan, der eine bestehende Zuordnung ersetzt, verhalten sich wie bei
  eingefügtem Text. Profil, eigene Begriffe und die Sperre bei Profilfehler gelten ebenso. Nach dem Scan sind alle
  Funde angewählt.
- **AK-6 (Datei verwerfen) [L].** „Zurücksetzen“ und das Laden einer anderen Datei beenden den Dateimodus: Das
  Eingabefeld ist wieder bearbeitbar beziehungsweise zeigt die neue Datei; Inhalt, Einheiten und Ausgabebytes der alten
  Datei sind aus dem Zustand des Programms entfernt (Test: der Zustand hält keinen Verweis mehr). Dasselbe gilt beim
  Beenden.
- **AK-7 (Dateibericht) [L].** Nach dem Laden zeigt das Programm einen Bericht aus festen Texten und Zahlen, ohne
  Inhalt, Namen und Pfade: Format, bei Textformaten der Zeichensatz (und ob mit Kennung), Zahl der Einheiten, bei
  Office die Zahl der Eigenschaften, die beim Speichern entfernt werden, die Zahl ausgeblendeter Blätter, Zeilen und
  Spalten (xlsx), und bei xlsx der Satz, dass Zahlen- und Datumszellen nicht geprüft werden. Der Bericht bleibt sichtbar,
  bis die Datei verworfen wird.
- **AK-8 (Dialog und Bedienung) [U].** „Datei öffnen…“ öffnet einen deutschen Auswahldialog („Öffnen“, „Abbrechen“); der
  Dialog erscheint nur auf ausdrückliche Handlung; „Abbrechen“ und Esc ändern nichts. Alle drei neuen Funktionen sind
  allein mit der Tastatur erreichbar (AK-73).
- **AK-9 (Ziehen und Ablegen) [U].** Das Ablegen **einer** Datei auf das Fenster wirkt genau wie „Datei öffnen“ (gleiche
  Prüfung, gleiche Meldungen); es gibt keinen anderen Weg. Dieses Kriterium darf **entfallen**, wenn der architect
  begründet, dass Ziehen und Ablegen im Bestand nicht ohne neue Bibliothek und ohne Aufweichen der Wächter möglich ist;
  der Bericht nennt es dann als Grenze, alle übrigen Kriterien bleiben gültig.
- **AK-10 (Fenster friert nicht ein) [U].** Laden, Prüfen und Speichern laufen im Hintergrund; die Statusleiste zeigt
  „Datei wird geprüft“ beziehungsweise „Datei wird gespeichert“, das Fenster zeichnet sich neu.

### B. Textformate (`.txt`, `.md`, `.log`, `.csv`)

- **AK-11 (Zeichensätze) [T] [L].** UTF-8 ohne Kennung, UTF-8 mit Kennung und Windows-1252 werden gelesen
  (Umlaute, `ß`, `€`, `„`, `“` richtig). Gespeichert wird im selben Zeichensatz und mit derselben Kennung (oder ohne).
  Ein Test je Zeichensatz: pseudonymisieren, speichern, die Ausgabe ist außerhalb der ersetzten Stellen byte-gleich zur
  Eingabe.
- **AK-12 (Erkennung und Ablehnung) [T] [L].** Reihenfolge nach D-6. Eine Datei mit Bytes, die kein gültiges UTF-8
  sind, aber nur in Windows-1252 belegte Bytes enthält, gilt als Windows-1252. Eine Datei, die kein gültiges UTF-8 ist
  und eines der Bytes 0x81, 0x8D, 0x8F, 0x90, 0x9D enthält, ergibt M-6. Der Zeichensatz steht im Dateibericht.
- **AK-13 (UTF-16, UTF-32, Binärdateien) [T] [L].** Dateien mit Kennung für UTF-16 (FF FE, FE FF) oder UTF-32, Dateien
  mit einem NUL-Byte und Dateien, die ein ZIP oder PDF sind und `.txt` heißen, ergeben M-6.
- **AK-14 (leer) [T] [L].** Eine Datei mit 0 Bytes und eine Datei nur aus Leerraum ergeben M-3; es wird nichts geladen.
- **AK-15 (Länge) [T] [L].** Eine Datei mit genau 1.000.000 Zeichen wird geladen; mit 1.000.001 Zeichen ergibt sie M-5,
  nichts wird abgeschnitten. Eine Datei über 4 MiB ergibt M-4, **bevor** dekodiert wird.
- **AK-16 (Zeilenenden) [T] [L].** Zeilenenden CRLF, LF, CR und gemischt sowie ein fehlender oder vorhandener letzter
  Zeilenumbruch bleiben in der Ausgabe genau wie in der Eingabe. Ein Fund nach drei CRLF-Zeilen wird an der richtigen
  Stelle ersetzt (Test mit Fund in Zeile 4 einer CRLF-Datei; kein Versatz).
- **AK-17 (Struktur bleibt) [T] [L].** Die Ausgabe ist außerhalb der ersetzten Stellen byte-gleich zur Eingabe
  (Leerzeilen, Tabulatoren, Einrückung, Markdown-Zeichen, ANSI-Farbfolgen in Logs, Sonderzeichen); die Ausgabe
  entspricht dem Text aus Bereich 3 (AK-49).
- **AK-18 (CSV) [T] [L].** Trennzeichen (`,` `;` Tabulator), Anführungszeichen und Zeilenzahl bleiben unverändert, wenn
  kein ersetzter Wert eines dieser Zeichen oder einen Zeilenumbruch enthält (Test: Zahl der Zeilen und Felder je Zeile
  vor und nach der Umwandlung gleich). Enthält ein angewählter Fund ein solches Zeichen, nennt das Programm vor dem
  Speichern die Zahl solcher Funde und den Hinweis, den Spaltenaufbau zu prüfen; Speichern bleibt möglich (der Mensch
  entscheidet; G-16).
- **AK-19 (`.md` und `.log`) [T] [L].** `.md` und `.log` werden wie `.txt` behandelt, ohne Sonderregel; Markdown-Code
  und Logzeilen sind Text.

### C. Office-Dateien allgemein (`.docx`, `.xlsx`)

- **AK-20 (Aufbau und Endung) [O] [L].** Die Datei muss ein ZIP-Archiv mit `[Content_Types].xml` und passendem
  Hauptteil sein. Eine Datei mit der alten Binärkennung (D0 CF 11 E0 A1 B1 1A E1; das sind auch passwortgeschützte
  Dateien) ergibt M-8. Kein ZIP, abgeschnitten, defektes Archiv, `.docx` mit Excel-Inhalt und `.xlsx` mit Word-Inhalt
  ergeben M-7.
- **AK-21 (Makros) [O] [L].** `.docm` und `.xlsm` werden schon an der Endung abgelehnt (AK-1). Eine Datei, die `.docx`
  oder `.xlsx` heißt, aber einen makrofähigen Inhaltstyp, einen VBA-Teil oder ActiveX enthält, ergibt M-9.
- **AK-22 (ZIP-Verschlüsselung) [O] [L].** Ein Eintrag mit gesetzter Verschlüsselungskennung (auch die AES-Erweiterung)
  ergibt M-8.
- **AK-23 (Grenzen) [O] [L].** Jede Grenze aus D-5 hat zwei Tests: genau an der Grenze wird die Datei verarbeitet, bei
  Grenze plus eins wird sie abgelehnt (M-4, M-5, M-10; Verschachtelungstiefe ergibt M-12, Einheiten ergeben M-10).
- **AK-24 (ZIP-Bombe) [O] [L].** Ein Archiv, das klein ist und entpackt viel größer (Test: Eintrag mit mehr als
  16 MiB entpackt, auch mit einer im Kopf als klein angegebenen Größe; viele kleine Einträge; ein ZIP in einem ZIP)
  wird mit M-10 abgelehnt. Es werden nie mehr als Grenze plus ein Byte entpackt (Zähler am Entpacken), und der Abbruch
  geschieht in höchstens 5 Sekunden.
- **AK-25 (Pfade im Archiv, „Zip-Slip“) [O] [L].** Ein Archiv mit einem Eintrag, dessen Name ein Segment `..`, einen
  absoluten Pfad, einen Laufwerksbuchstaben, einen Rückwärtsschrägstrich, ein NUL-Zeichen, ein leeres Segment oder einen
  schon vorhandenen Namen (auch nur in anderer Groß-/Kleinschreibung) hat, ergibt M-11. Das Programm entpackt nie auf
  die Platte; ein Test mit einem Eintrag `../außerhalb.xml` bestätigt, dass außerhalb des Testordners nichts entsteht.
- **AK-26 (unstimmiges Verzeichnis) [O] [L].** Ein Archiv, in dem das Verzeichnis am Ende andere Einträge nennt als die
  Köpfe der Einträge (zusätzlicher oder fehlender Eintrag, abweichender Name oder Größe) oder bei dem hinter dem Ende
  des Archivs weitere Daten stehen, ergibt M-11. Begründung: Word und Excel lesen das Verzeichnis am Ende; ein nur dort
  verzeichneter Eintrag bliebe sonst ungeprüft.
- **AK-27 (XML, „XXE“) [O] [L].** Jeder XML-Teil wird ohne DOCTYPE gelesen; ein Teil mit DOCTYPE oder ENTITY (auch
  intern, auch eine verschachtelte „Milliarden-Lach“-Entität) ergibt M-12. Eine externe Entität, die auf eine Datei im
  Testordner zeigt, ergibt M-12; der Inhalt dieser Datei steht in keiner Meldung, keiner Ausgabe und keinem Zustand
  des Programms. Der Leser löst keine externe Ressource auf (kein Dateizugriff, kein Netz), kennt kein XInclude und
  prüft kein Schema. Nicht wohlgeformtes XML, ungültige Zeichen, eine unbekannte Kodierung und eine größere
  Verschachtelungstiefe als 100 ergeben M-12. Die Meldung enthält nie Text des Parsers.
- **AK-28 (Positivliste der Teile) [O] [L].** Die Liste der bekannten Teile steht in der Dokumentation und im Javadoc.
  Für **jede Zeile der Tabelle in D-7** mit der Regel „Datei abgelehnt“ gibt es eine Testdatei, die mit M-13
  (und der richtigen Teilart) beziehungsweise dem Grund der Zeile abgelehnt wird (mindestens 25 Testdateien für
  beide Formate zusammen, darunter Kommentare, Änderungsverfolgung, Bild, Miniaturansicht, Diagramm, eingebettetes Objekt,
  benutzerdefiniertes XML, Druckeinstellungen, Tabellenobjekt, externe Verknüpfung, Vorlagenverweis). Ein Archiv mit
  einem einzigen unbekannten Teil wird abgelehnt (M-13, „sonstiges“). Die Meldung nennt die Teilart, nie den Teilnamen.
- **AK-29 (Inhaltstypen) [O] [L].** Ein Teil, dessen Inhaltstyp in `[Content_Types].xml` nicht zu seiner Teilart passt
  (zum Beispiel der Hauptteil als Vorlage oder als makrofähig, `document.xml` als Bild), ergibt M-7 beziehungsweise M-9.
- **AK-30 (Verweise) [O] [L].** Hyperlink-Ziele (externe Verweise vom Typ Hyperlink) werden wie Text durchsucht und
  ersetzt (Funde erscheinen in der Fundtabelle). Jeder andere externe Verweis (Bild, Objekt, Vorlage, Daten, Rahmen)
  ergibt M-13 („externe Verweise“). Verweise auf Teile, die nicht auf der Liste stehen, ergeben M-13.
- **AK-31 (Eigenschaften entfernt) [O] [L].** In der Ausgabe enthalten `docProps/core.xml`, `app.xml` und `custom.xml`
  keinen Eigenschaftswert; sie sind leere Wurzelelemente (Test mit Marken in: Autor, zuletzt gespeichert von, Titel,
  Thema, Schlagwörter, Kategorie, Beschreibung, Firma, Manager, einer eigenen Eigenschaft und der Blattnamenliste: keine
  Marke in der Ausgabe, weder roh noch entpackt, weder in UTF-8 noch in UTF-16). Der Dateibericht nennt das vorab (AK-7).
- **AK-32 (ZIP-Hülle) [O] [L].** Die Ausgabe enthält je Teil nur Namen und Inhalt: kein Archivkommentar, keine
  Zusatzfelder, als Zeit den 1. Januar 1980; Reihenfolge und Namen der Teile sind die des Originals (kein Teil kommt
  hinzu oder fällt weg, weil abgelehnte Teile die Datei gar nicht erst zulassen und Eigenschaften nur geleert werden).
  Zweimal mit gleicher Auswahl gespeichert ergibt byte-gleiche Dateien.
- **AK-33 (Teile bleiben gleich) [O] [L].** Teile, die nach D-7 „unverändert übernommen“ sind, sind in der Ausgabe
  byte-gleich zum Original (Prüfsumme je Teil). Jeder geänderte Teil unterscheidet sich vom Original nur in den
  ersetzten Textstellen (Test: Ersetzung im Testcode rückgängig gemacht, dann sind die geparsten XML-Bäume gleich:
  Elemente, Attribute, Reihenfolge, Namensräume).
- **AK-34 (Restsuche) [O] [L].** D-8 ist umgesetzt: Steht an einer Stelle, die das Programm nicht ersetzen kann, ein
  Fund (Testmarken in: Alt-Text einer Form, Lesezeichenname, Marke eines Inhaltssteuerelements, Blattname, definierter
  Name, Kopfzeile der Excel-Druckansicht, Datenprüfliste), ergibt das M-14 mit der Zahl; es wird nichts gespeichert.
  Hat der Anwender genau diesen Fund abgewählt (gleiche Zeichenfolge), wird gespeichert; das Programm nennt dabei die
  Zahl der stehen gebliebenen Funde.
- **AK-35 (Lecktest über alle Stellen) [O] [L].** Das ist das zentrale Sicherheitskriterium. Für jede der folgenden
  Stellen baut ein Test eine Marke ein (und prüft zuerst, dass sie dort in der Eingabe steht); das Ergebnis ist in jedem
  Fall entweder „Datei abgelehnt“ oder „die Marke steht nirgends in der Ausgabe“ (Suche in allen entpackten Teilen und
  in den rohen Bytes, UTF-8 und UTF-16): [W] Absatz, Tabellenzelle, Textfeld, Kopfzeile (erste, gerade, ungerade),
  Fußzeile, Fußnote, Endnote, Text eines Hyperlinks, Ziel eines Hyperlinks, Feldanweisung, Text und Marke eines
  Inhaltssteuerelements, Lesezeichenname, Alt-Text einer Form, Verweis auf eine Vorlage, jede der Eigenschaften aus
  AK-31; [X] gemeinsame Zeichenfolge (mit Formatierungsabschnitten), verwaiste gemeinsame Zeichenfolge, Inline-Text,
  Text-Ergebnis einer Zelle, Blattname, ausgeblendetes Blatt, ausgeblendete Zeile und Spalte, definierter Name,
  Hyperlink-Ziel, Datenprüfliste, Kopf-/Fußzeile der Druckansicht, jede der Eigenschaften aus AK-31. Mindestens 40 Stellen
  insgesamt.
- **AK-36 (Markierung über Einheitsgrenzen) [O] [L].** Eine von Hand gesetzte Markierung, die über mehr als eine
  Einheit reicht, wird abgelehnt (M-15), ohne den Zustand zu ändern. Funde des Scanners können nie über eine Grenze
  reichen, weil jede Einheit einzeln durchsucht wird; Vorkommen derselben markierten Zeichenfolge, die über eine Grenze
  reichen würden, kann es deshalb ebenfalls nicht geben.

### D. Word (`.docx`)

- **AK-37 (Einheiten) [W] [L].** Eine Einheit ist ein Absatz (auch in Tabellenzellen und Textfeldern). Die Reihenfolge ist
  fest: Haupttext, Kopfzeilen, Fußzeilen, Fußnoten, Endnoten, je Teilart nach Teilname aufsteigend. Die **Anweisung eines
  Feldes** ist eine eigene Einheit (damit sie nicht mit dem sichtbaren Text verschmilzt). Leere Einheiten werden nicht
  aufgeführt. Der Text im Eingabefeld ist je Einheit eine Zeile.
- **AK-38 (Absatztext) [W] [L].** Der Text eines Absatzes ist die Aneinanderreihung seiner Textabschnitte in
  Dokumentreihenfolge. Ein Tabulator und ein Zeilenumbruch im Absatz zählen im Suchtext als je ein Zeichen. Würde ein Fund
  ein solches Zeichen enthalten, ist er nicht ersetzbar: Die Fundtabelle kennzeichnet ihn, das Speichern ist gesperrt,
  solange er angewählt ist (M-15 mit Zahl); der Anwender kann ihn abwählen.
- **AK-39 (Fund über mehrere Textabschnitte) [W] [L].** Ein Fund, der über zwei oder drei Textabschnitte (Läufe) eines
  Absatzes mit verschiedener Formatierung reicht (Test: eine E-Mail-Adresse, an zwei Stellen mit Fettdruck und Kursiv
  unterbrochen), wird ersetzt: Der Platzhalter steht in dem Abschnitt, in dem der Fund beginnt, die übrigen Abschnitte
  verlieren nur die zugehörigen Zeichen, jeder Abschnitt bleibt als Element mit seiner Formatierung erhalten (auch ein
  leer gewordener), der Text davor und danach ist unverändert.
- **AK-40 (Leerzeichen und Sonderzeichen) [W] [L].** Textabschnitte mit führendem oder abschließendem Leerzeichen behalten
  beziehungsweise bekommen die Kennzeichnung „Leerraum erhalten“ (`xml:space="preserve"`), so dass kein Leerzeichen
  verloren geht. Ein Wert mit `&`, `<`, `>`, `"` oder `'` (Rückübersetzung) wird so maskiert, dass die Datei wohlgeformt
  bleibt; ein Zeichen, das in XML 1.0 nicht vorkommen darf, ergibt M-18 (AK-63).
- **AK-41 (abgelehnte Teile) [W] [L].** Mindestens je eine Testdatei: Kommentare, Änderungsverfolgung (eingefügt,
  gelöscht, Formatänderung), Bild, Miniaturansicht, Diagramm, eingebettetes Objekt, SmartArt, benutzerdefiniertes XML,
  extern verknüpfte Vorlage, Makro: jeweils abgelehnt mit dem Grund aus D-7 und ohne dass die Ausgabe entsteht.
  Felder wie Seitenzahl in der Fußzeile und Hyperlinks sind **zulässig** und werden verarbeitet.

### E. Excel (`.xlsx`)

- **AK-42 (Einheiten) [X] [L].** Einheiten sind: jede gemeinsame Zeichenfolge **einmal** (auch mit Formatierungsabschnitten
  und phonetischem Text), jeder Inline-Text, jedes Text-Ergebnis einer Zelle. Verwaiste gemeinsame Zeichenfolgen, auf die
  keine Zelle mehr zeigt, werden mitgeprüft und ersetzt. Die Reihenfolge ist fest (gemeinsame Zeichenfolgen in
  Tabellenreihenfolge, dann Zelltexte je Blatt in Blattreihenfolge, Zeile für Zeile). Der Text im Eingabefeld ist je
  Einheit eine Zeile.
- **AK-43 (Zahlen nicht geprüft) [X] [L].** Zahlen, Datums-, Wahrheits- und Fehlerwerte in Zellen werden nie geprüft und
  nie verändert; der Dateibericht sagt es (AK-7). Das ist Grenze G-2.
- **AK-44 (Formeln) [X] [L].** Enthält irgendein Blatt (auch ein ausgeblendetes, auch gemeinsame und Matrixformeln) eine
  Zelle mit Formel, ergibt das M-13 („Formeln“) mit der Zahl der Formelzellen und dem Weg („als Werte einfügen“). Es wird
  nichts geladen.
- **AK-45 (Ausgeblendetes) [X] [L].** Ausgeblendete Blätter (`hidden` und `veryHidden`), Zeilen und Spalten werden
  geprüft wie sichtbare. Der Dateibericht nennt ihre Zahl. Ein Fund in einem ausgeblendeten Blatt erscheint in der
  Fundtabelle und wird ersetzt (Test).
- **AK-46 (Verweise bleiben gültig) [X] [L].** Es wird keine Zeichenfolge hinzugefügt, entfernt oder umgeordnet:
  Zellverweise auf gemeinsame Zeichenfolgen, `count` und `uniqueCount` sind in der Ausgabe unverändert.
- **AK-47 (abgelehnte Teile) [X] [L].** Mindestens je eine Testdatei: Kommentare (alt und mit Antworten), Zeichnung,
  Bild, Diagramm, Pivot, Tabellenobjekt, Datenverbindung, externe Verknüpfung, Druckeinstellungen, Makro, benutzerdefiniertes
  XML: jeweils abgelehnt wie in AK-41.

### F. Speichern

- **AK-48 (Original unverändert) [L].** Nach jedem Ablauf (Laden, Scan, Speichern, Abbruch, Fehler, Ablehnung beim
  Speichern, Ersetzen-Abbruch, Rückübersetzung) sind Bytes, Größe, Änderungszeit und Attribute der Quelldatei
  unverändert. Die neue Lesestelle hat keine Schreib-API (AK-65).
- **AK-49 (Voraussetzungen und Ausgabe) [L].** „Datei speichern“ ist nur nach einem gültigen Scan der geladenen Datei
  möglich (nicht vor dem Scan, nicht nach einer Änderung des Zustands). Sind keine Funde angewählt, fragt das Programm
  „Es ist kein Fund zum Ersetzen angewählt. Die Datei wird ohne Ersetzungen gespeichert. Fortfahren?“ mit Vorgabe
  „Abbrechen“. Der Text der Ausgabedatei ist **genau der Text aus Bereich 3**: bei Textformaten die dekodierte Ausgabe
  zeichengleich, bei Office je Einheit die Zeile.
- **AK-50 (Name und Endung des Ziels) [L].** Die Endung des Ziels muss die der Quelle sein; fehlt sie, wird sie
  angehängt; eine andere Endung ergibt M-16. Ebenso ergeben M-16: ein Doppelpunkt im Dateinamen (Windows-Datenströme),
  Gerätenamen (`CON`, `NUL`, `COM1` und weitere, auch mit Endung), ein Name mit Punkt oder Leerzeichen am Ende,
  Steuerzeichen, eines der Zeichen `<>"|?*`, ein leerer Name.
- **AK-51 (Vorschlag und Namen) [L].** Der vorgeschlagene Name ist `pseudonymisiert` plus Endung der Quelle und enthält
  nichts vom Namen der Quelle (Test mit einer Marke im Quellnamen). Kein Dateiname und kein Ordnername steht in
  einer Meldung, im Fenstertitel oder in der Statuszeile (D-11, AK-68 und AK-70).
- **AK-52 (Ziel gleich Quelle) [L].** Ein Ziel, das dieselbe Datei meint wie die Quelle (gleicher Pfad in anderer
  Schreibweise, Kurzname, harte Verknüpfung, Pfad über eine Verbindung oder einen Link), ergibt M-16, ohne Rückfrage und
  ohne etwas zu schreiben.
- **AK-53 (Ersetzen nur nach Rückfrage) [L].** Existiert das Ziel, fragt das Programm „Die Datei existiert schon. Ersetzen?“
  mit Vorgabe „Abbrechen“. Bei „Abbrechen“ und Esc ist die Zieldatei byte-gleich. Bei „Ersetzen“ wird atomar ersetzt (die
  Zieldatei ist danach der alte oder der vollständige neue Stand, nie ein halber); ist atomares Ersetzen nicht möglich,
  scheitert das Speichern mit M-17 (kein Ausweichen auf nicht-atomares Schreiben). Ist das Ziel ein Ordner, ein Link oder
  ein Gerät oder schreibgeschützt, ergibt das M-16; das Programm ändert nie ein Schreibschutz-Attribut.
- **AK-54 (neu anlegen, nie versehentlich überschreiben) [L].** Ein neues Ziel wird nur „neu anlegen“ geöffnet. Entsteht die
  Datei zwischen Rückfrage und Schreiben (Test mit nachgestelltem Ereignis), wird sie **nicht** überschrieben (M-17).
- **AK-55 (Schreibfehler) [L].** Kann nicht geschrieben werden (kein Recht, Ordner fehlt, Datenträger voll, Pfad zu lang,
  Datei gesperrt; je ein Test mit nachgestelltem Fehler), meldet das Programm M-17 ohne Pfad, Namen und Ausnahmetext. Es
  bleibt keine unvollständige Zieldatei (eine vom Programm angelegte Teildatei wird entfernt) und keine Zwischendatei
  liegen; eine vorhandene Zieldatei ist unverändert; das Programm bleibt bedienbar; der Scan bleibt gültig, so dass erneut
  gespeichert werden kann.
- **AK-56 (nur die Ausgabedatei entsteht) [L].** Nach Laden, Scan, Speichern, Abbruch und Fehler enthalten Quellordner,
  Zielordner und der Temp-Ordner (Lauf in einer zweiten JVM mit eigenem Temp-Ordner, wie `SpurenfreiheitIT`) nichts
  Neues außer der Zieldatei. Es gibt keine Sicherung, kein Protokoll, keine entpackte Kopie, keinen Eintrag im
  Benutzerordner des Programms. Das Programm legt nie etwas im Quellordner an, außer der Anwender wählt ihn als Ziel.
- **AK-57 (unabhängige Gegenprobe) [L].** Ein Test liest die gespeicherte Datei mit einem vom Produkt unabhängigen Leser
  (im Test: JDK-ZIP und JDK-XML, bei Textformaten Dekodieren der Bytes) und erhält den Text aus Bereich 3.
- **AK-58 (Öffnen in Word und Excel) [O] [Office].** Die gespeicherten `.docx` und `.xlsx` lassen sich mit Word
  beziehungsweise Excel ohne Reparaturmeldung öffnen; Aussehen und Formatierung stimmen mit dem Original überein (außer an
  den ersetzten Stellen). Nur auf einem Rechner mit Office prüfbar; sonst „nicht geprüft (kein Office)“. Dieses
  Kriterium kann nicht durch einen Test ersetzt werden; AK-57 ist nur der Ersatz für die Struktur.
- **AK-59 (Meldung nach dem Speichern) [L].** Nach dem Speichern meldet die Statuszeile „Datei gespeichert (n Stellen
  ersetzt). Die Originaldatei ist unverändert.“ ohne Namen und Pfad.

### G. Rückübersetzung von Dateien

- **AK-60 (Freigabe) [L].** „Datei zurückübersetzen…“ ist nur aktiv, wenn eine Zuordnung mit mindestens einem Platzhalter
  besteht (wie die Rückübersetzung von Text); sonst ist sie gesperrt und die Statusleiste nennt den Grund. Als Quelle ist
  jede der sechs Endungen zulässig (auch ein anderes Format als die gescannte Datei). Die Quelle durchläuft alle Prüfungen
  und Ablehnungen wie beim Laden (AK-1 bis AK-47, ohne den Scan).
- **AK-61 (Ergebnis) [L].** Das Ergebnis ist `Reidentifier.restore` auf den Text der Einheiten (Textformate: ganzer Text)
  mit der Zuordnung der Sitzung. Ein Platzhalter, der in einem Absatz über mehrere Textabschnitte verteilt ist (docx), wird
  gefunden und zurückübersetzt. Nicht auflösbare Platzhalter bleiben unverändert stehen und erscheinen in der Liste „Nicht
  zurückübersetzt“ wie bei Text; die Statusleiste nennt die Zahl.
- **AK-62 (Roundtrip) [L].** Datei laden, scannen (alle Funde angewählt), speichern, die gespeicherte Datei
  zurückübersetzen, speichern: Bei Textformaten ist das Ergebnis **byte-gleich** zum Original (mit Kennung, Zeilenenden,
  Zeichensatz). Bei Office sind alle Einheitentexte gleich zum Original und alle geprüften Teile XML-gleich (AK-33), mit
  zwei benannten Ausnahmen: entfernte Eigenschaften (G-5) und die Abschnittsgrenzen an Funden, die über Abschnitte mit
  verschiedener Formatierung reichten (G-7). Der Test läuft für das Referenz-Ticket in allen sechs Formaten und für je
  100 zufällige synthetische Dateien je Format (fester Seed).
- **AK-63 (Klartext-Hinweis und nicht darstellbare Werte) [L].** Vor dem Speichern einer zurückübersetzten Datei zeigt das
  Programm den festen Hinweis, dass die Datei wieder die Originalwerte enthält und nicht an die KI weitergegeben werden
  darf. Ist ein einzusetzender Originalwert im Zeichensatz der Datei (Windows-1252) oder in XML nicht darstellbar, wird
  nichts gespeichert (M-18). Für CSV gilt der Hinweis aus AK-18 auch hier.
- **AK-64 (ohne Zuordnung) [L].** Nach „Beenden“, nach einem neuen Scan (nach Rückfrage) und nach „Zurücksetzen“ kann eine
  frühere pseudonymisierte Datei nicht mehr zurückübersetzt werden; die Anleitung und der Hinweis in AK-74 sagen das (G-6).

### H. Sicherheit

- **AK-65 (Wächter für alle Dateizugriffe) [L].** Genau **eine** neue Klasse in `skillshield-io` liest Anwenderdateien und
  genau **eine** neue Klasse schreibt sie; keine andere Klasse in einem der fünf Module benutzt Datei-APIen für
  Anwenderdateien. Die neue Lesestelle hat keine Schreib-API; die neue Schreibstelle liest keine Anwenderdateien (außer
  den Eigenschaften des Ziels). Die Klassen für ZIP und XML liegen nur in `skillshield-io` und werden von keiner
  Oberflächenklasse benutzt.
- **AK-66 (Wächter erweitert, nie gelockert) [L].** `LeseStellenTest`, `QuelltextWaechterTest`, `SpurenfreiheitIT` und
  `ArchitekturRegelnTest` sind um genau diese zwei Ausnahmen erweitert; die Regeln für `ProfilDatei`, `TresorLesestelle`,
  `TresorSchreibstelle` und `TresorAblage` bleiben wortgleich. Jede Ausnahme steht einzeln mit Begründung im Bericht.
  Eine Regel „genau eine Schreibstelle“ wird zu „genau eine Schreibstelle je Zweck“ (Tresor, Anwenderdatei).
- **AK-67 (keine Fremdbibliothek, kein Netz) [L].** Keine neue Laufzeitabhängigkeit, kein neues Build-Plugin; die
  Positivliste (Enforcer) und `mvn clean verify` sind grün; der Quelltext enthält keinen Netzwerkzugriff (die Regeln
  der Wächter gelten unverändert); der XML-Leser kann keine externe Ressource laden (AK-27).
- **AK-68 (Meldungen) [L].** Es gibt genau die Meldungen M-1 bis M-18; jede ist durch einen Test belegt (Ablehnung
  ausgelöst, Stichwort in der Meldung). Für jeden Ablehnungsgrund prüft ein Test mit Marken in Dateiname, Ordnername,
  Teilnamen und Inhalt, dass die Meldung keine dieser Marken, keinen Pfad, keinen Ausnahmetext und keinen Text des Parsers
  enthält.
- **AK-69 (kein Klartext in Strömen und Textdarstellungen) [L].** Ein vollständiger Durchlauf über alle Formate und alle
  Fehlerfälle mit umgeleiteten Standardströmen erzeugt keine Marke dort. `toString()` der neuen Zustandsobjekte enthält
  weder Inhalte noch Pfade noch Namen (wie `oberflaeche-mvp` AK-49, AK-51).
- **AK-70 (Titel, Statuszeile, Dialoge) [L].** Der Fenstertitel bleibt genau „SkillShield“. Statuszeile, Dialogtexte und
  Meldungen nennen nie Dateiname oder Pfad (Test mit Marken in Namen). Nur das Anzeigefeld im Fenster zeigt den
  Dateinamen ohne Ordner.
- **AK-71 (Fehlalarme der Restsuche) [L].** An einem synthetischen Office-Korpus von mindestens 40 Dateien (20 `.docx`,
  20 `.xlsx`: Tickets, Tabellen, Kopf- und Fußzeilen mit Seitenzahlfeld, Hyperlinks, mehrere Textabschnitte je Absatz,
  ausgeblendetes Blatt, Umlaute), die **keinen** schützenswerten Wert enthalten, gibt es 0 Funde, 0 Ablehnungen durch
  die Restsuche und eine Ausgabe, die außer den entfernten Eigenschaften zum Original byte- beziehungsweise XML-gleich
  ist. Trifft die Restsuche technische Werte (zum Beispiel Kennungen von Absätzen), wird die Ausnahmeliste der technischen
  Stellen (D-8) enger gefasst und als Grenze dokumentiert, nicht der Scanner geändert.
- **AK-72 (Tests schreiben nie in den Benutzerbereich) [L].** Alle Tests schreiben nur in eigens angelegte Testordner,
  nie in den echten Benutzerbereich und nie in den echten Temp-Ordner; `SpurenfreiheitIT` ist ohne Lockerung des
  Bestehenden erweitert. Alle Testdaten sind synthetisch, die Testdaten-Wächter sind grün.

### I. Oberfläche

- **AK-73 (Bedienelemente) [U].** „Datei öffnen…“, „Datei speichern…“ und „Datei zurückübersetzen…“ haben deutsche
  Beschriftungen, zugängliche Namen, Alt-Kürzel (ohne Kollision mit den bestehenden Kürzeln S, A, M, K, R, T, Z, E; ein
  Test prüft die Kollisionsfreiheit auch ohne Bildschirm), Tastenkürzel (festgelegt vom architect, ohne Kollision mit
  Strg+Enter, Strg+Umschalt+C, Strg+Umschalt+R, Strg+M) und liegen in der Tabulatorreihenfolge; gesperrte Funktionen
  nennen den Grund als Hinweis. Die bestehende Tab-Reihenfolge und die bestehenden Kürzel bleiben unverändert.
- **AK-74 (Hinweistext) [L].** Im Programm steht dauerhaft ein fester kurzer Hinweis: Dateien werden nur als Text geprüft;
  Bilder, Kommentare, Änderungen und Formeln führen zur Ablehnung; Eigenschaften wie Autor werden entfernt; Zahlen in
  Excel-Zellen und Dateinamen werden nicht geprüft; die Zuordnung gilt nur, solange das Programm geöffnet ist.
  Die Stichworte stehen im Test; der Text ist bei 900 Pixeln Fensterbreite nicht abgeschnitten ([U] für die
  Darstellung; die Breitenmessung ohne Bildschirm wie bei `personennamen-erkennung` D-16).
- **AK-75 (Bestehende Rückfragen unverändert) [L].** Beenden, Zurücksetzen und ein Scan fragen bei bestehender Zuordnung wie
  bisher (Vorgabe „Abbrechen“). Das Beenden leert die Zwischenablage wie bisher. Die Dateifunktionen berühren die
  Zwischenablage nicht.
- **AK-76 (Statuszeile) [L].** Die Statuszeile zeigt im Dateimodus Format und Zahl der Einheiten („Datei geladen: Word-
  Dokument, 212 Einheiten“) ohne Namen und Pfad und nach dem Speichern die Meldung aus AK-59.

### J. Bestehendes bleibt, Fehlalarme, Referenz-Ticket

- **AK-77 (Erkenner unverändert) [L].** Der Quelltext der Erkenner, `ConflictResolver`, `Pseudonymizer`, `Reidentifier`,
  `Finding`, die Platzhaltersyntax und die Konfidenzwerte sind unverändert (`KernQuellenSiegelTest` und die weiteren
  eingefrorenen Vergleiche grün ohne Nachtrag). Für das Referenz-Ticket in drei Fassungen (ohne Profil, mit Beispiel-
  profil, mit gemerktem `ArvisPro`) und alle vorhandenen Positiv- und Negativkorpora sind Fundlisten (Typ, Bereich,
  Konfidenz, Quelle) und Fundzahlen **gleich** denen vor dem Feature (Vergleich alt gegen neu; der Bericht nennt je
  Korpus die Zahl vorher und nachher; keine Abweichung ist zulässig).
- **AK-78 (Fundgleichheit Textdatei gegen eingefügten Text) [T] [L].** Für das Referenz-Ticket und alle vorhandenen
  Korpora, als `.txt`, `.md`, `.log`, `.csv` gespeichert (UTF-8 mit und ohne Kennung; Windows-1252, wo darstellbar), sind
  die Funde (Typ, Bereich, Konfidenz, Quelle) **identisch** mit denen des eingefügten Textes. Das schließt Fehlalarme
  ein: Wo der Negativkorpus beim Einfügen 0 Funde liefert, liefert er es auch aus der Datei.
- **AK-79 (Fehlalarme Office) [O] [L].** Jeder Satz der vorhandenen Negativkorpora, als Absatz in `.docx` und als Zelle
  in `.xlsx`, liefert dieselbe Fundzahl wie der eingefügte Satz (also 0 Fehlalarme dort, wo es beim Einfügen 0 sind). Die
  Muss-stehen-bleiben-Liste der Übersicht (Abschnitt 6: `Ticket #48213`, `Version 4.2`, `CHG0012345`, `Export`,
  `Abrechnungsexport`, `Dienst neu gestartet`, `Berechtigungsfehler`, `jdbc:oracle:thin:@`, `:1521` und die übrigen)
  steht in Ausgaben aller sechs Formate unverändert da.
- **AK-80 (Abnahme am Referenz-Ticket) [L].** Das Referenz-Ticket (Testfassung der Übersicht, Abschnitt 7) liegt als
  `.txt`, `.md`, `.log`, `.csv`, `.docx` (ein Absatz je Zeile) und `.xlsx` (eine Zeichenfolge je Zeile) vor. Für jede
  Fassung (ohne Profil und mit Beispielprofil) gilt: Alles, was der Scan beim **eingefügten** Ticket ersetzt, steht in der
  Ausgabedatei nicht mehr (Pflichtliste aus `einsatzreife` AK-26: nur die Werte, die der Scan ersetzt; Werte, die nur von
  Hand zu markieren sind, markiert der Test von Hand und prüft sie ebenso); alles, was beim eingefügten Ticket stehen
  bleibt, bleibt stehen. Die Funde sind gleich denen des Absatz-für-Absatz-Scans. Die Rückübersetzung der Ausgabe ergibt das
  Ticket zeichengleich (Textformate byte-gleich).
- **AK-81 (Laufzeit) [L].** Laden, Prüfen, Scannen, Pseudonymisieren und Schreiben einer Datei mit 1.000.000 Zeichen
  (Textformat) dauert höchstens das Dreifache des Scans desselben eingefügten Textes, eine Office-Datei mit 50.000
  Einheiten höchstens das Fünffache (Verhältnis zu einem Referenzlauf auf demselben Rechner, nicht absolute Sekunden,
  wie `einsatzreife` AK-5; ein absichtlich verlangsamter Leser lässt die Prüfung scheitern). Die absoluten Zeiten stehen
  im Bericht.

### K. Dokumentation und Bestand

- **AK-82 (Anleitung für Anwender) [L].** Eine eigene Anleitung `docs/betrieb/dateien-anleitung.md` (einfache Sprache, keine
  Fachwörter aus der Liste von `einsatzreife` AK-40) erklärt: den Ablauf in fünf Schritten; welche Formate gehen; was
  abgelehnt wird, jeweils mit dem Weg (Kommentare löschen, Änderungen annehmen, Bilder entfernen, Formeln als Werte
  einfügen, Passwortschutz entfernen, Makros ablehnen); was entfernt wird (Eigenschaften); dass Zahlen in Excel-Zellen und
  Dateinamen nicht geprüft werden; dass die Zuordnung nach dem Beenden weg ist (G-6); die Grenzen G-1 bis G-18; wohin
  man gespeicherte Dateien legt und dass Windows den Dateinamen in der Liste „Zuletzt verwendet“ merken kann. Jedes Beispiel
  wird von einem Test belegt (wie `einsatzreife` AK-41). Die Datei „Erste Schritte“ bleibt bei höchstens 900 Wörtern,
  nennt Dateien im Abschnitt der Einsatzgrenzen nicht mehr als „nur eingefügter Text“ und verweist auf die neue
  Anleitung; PDF und Screenshots bleiben dort als nicht unterstützt genannt.
- **AK-83 (Paket, README, Plan) [L].** Der Auslieferungsordner enthält zusätzlich genau eine Datei, die Anleitung
  (`Anleitung-Dateien.txt`, byte-gleich zur Quelle); die Positivliste und der Test des Pakets sind **in dieser einen
  Zeile** geändert, nichts sonst. `README.md` nennt die zwei Schreibstellen (Tresordatei und vom Anwender gewählte
  Ausgabedatei), die Formate und die Grenzen. `Plan.md` bekommt einen Nachtrag (Aufgabe der Hauptsitzung): Abweichung von
  Kap. 4 (kein Apache POI in Stufe 1), zweite Schreibstelle, Stand der Umsetzung.
- **AK-84 (Grenzen und Javadoc) [L].** Zu jeder bekannten Grenze G-n gibt es einen Test `bekannteGrenze…`; das Javadoc
  der neuen Klassen nennt die Entscheidungen D-n und Grenzen G-n, auf die sie sich stützen.
- **AK-85 (Bestandstests) [L].** Alle bisherigen Tests laufen unverändert grün (Ausgangswert ist der Stand des letzten
  Laufs, einschließlich der bekannten Ausnahme `LaufzeitUnterLastTest`). Geändert werden dürfen nur die in AK-66 und
  AK-83 genannten Wächter und die eine Zeile der Paketliste; jede Änderung steht einzeln mit Begründung im Bericht, kein
  Test wird nur gelockert, um grün zu werden. Läuft ein Test ohne Bildschirm nicht, steht er als „übersprungen“ im Bericht,
  nie als bestanden.

## Bekannte Grenzen (Absicht, je als Test `bekannteGrenze…` festgehalten)

- **G-1 Viele echte Dokumente werden abgelehnt.** Dateien mit Bildern, Screenshots, Kommentaren, Änderungsverfolgung,
  Diagrammen, Formeln (Excel) oder eingebetteten Objekten laufen erst nach Bereinigung durch den Anwender. Bilder und
  Screenshots folgen mit Stufe 3. Das ist gewollt: Ungeprüftes wird nie durchgelassen.
- **G-2 Zahlen und Datumswerte in Excel-Zellen** werden nicht geprüft und nicht verändert (ein Zellwert, der nur aus
  Ziffern besteht, kann eine Nummer sein). Der Anwender prüft solche Spalten selbst.
- **G-3 Kontext reicht nicht über Einheiten.** Ein Stichwort in der Nachbarzelle oder im Absatz davor („Tel.“ in einer Zelle,
  die Nummer in der nächsten) wird nicht gesehen; ebenso Nummern, die über einen Absatzwechsel umbrochen sind. Von Hand
  markieren.
- **G-4 Dateinamen und Ordnernamen werden nicht geprüft** und der Vorschlag ist allgemein; was der Anwender selbst als
  Namen wählt, liegt bei ihm. Windows kann den gewählten Namen in „Zuletzt verwendet“ und im Verlauf des
  Auswahldialogs speichern; das Programm kann das nicht verhindern.
- **G-5 Eigenschaften werden entfernt und nicht wiederhergestellt.** Auch eine zurückübersetzte Datei hat keinen Autor,
  keinen Titel und keine Firma mehr.
- **G-6 Zuordnung nur im Arbeitsspeicher.** Nach dem Beenden, einem neuen Scan oder „Zurücksetzen“ ist eine gespeicherte
  pseudonymisierte Datei nicht mehr zurückübersetzbar.
- **G-7 Formatierung bei Funden über Abschnitte.** Reicht ein Fund über Textabschnitte mit verschiedener Formatierung, hat
  der Platzhalter die Formatierung des ersten Abschnitts; die Rückübersetzung stellt die ursprünglichen Abschnittsgrenzen
  nicht her.
- **G-8 Zeichensatz.** Nur UTF-8 und Windows-1252; die Erkennung kann sich irren, wenn eine Windows-1252-Datei zufällig
  gültige UTF-8-Folgen enthält. Der Anwender kann den Zeichensatz nicht wählen.
- **G-9 Höchstens 1.000.000 Zeichen.** Größere Logdateien müssen vorher vom Anwender gekürzt werden; das Programm schneidet
  nie ab und teilt nicht auf.
- **G-10 Die Positivliste kann zu eng sein.** Echte Word- und Excel-Dateien enthalten Teile, die hier abgelehnt werden
  (zum Beispiel Tabellenobjekte, Druckeinstellungen). Eine Erweiterung der Liste ist nur nach Prüfung des jeweiligen Teils
  vorgesehen.
- **G-11 Netzlaufwerke.** Das Programm hat keinen Netzcode; liegt eine Datei auf einem Netzlaufwerk, liest und schreibt das
  Betriebssystem. Eine zurückübersetzte Datei auf einem Netzlaufwerk liegt dort im Klartext.
- **G-12 Zwischendatei beim Ersetzen.** Stürzt das Programm beim Ersetzen einer Datei ab, kann im Zielordner eine
  Zwischendatei mit dem Ergebnis bleiben (bei Rückübersetzung mit Klartext). Sie enthält nur das Ergebnis, das der Anwender
  ohnehin speichern wollte.
- **G-13 Dateisystemangaben.** Die Ausgabedatei trägt den Zeitpunkt des Speicherns und die Rechte des Zielordners; Besitzer,
  Datenströme und Herkunftskennzeichnung der Quelle (zum Beispiel Internet-Herkunft) werden nicht übernommen.
- **G-14 Kein PDF, keine Bilder.** Siehe Abgrenzung.
- **G-15 Kein Abbruch beim Laden.** Das Laden hat keine Abbruchfunktion; die Grenzen aus D-5 begrenzen die Dauer.
- **G-16 CSV-Aufbau.** Ein ersetzter Wert mit Trennzeichen, Anführungszeichen oder Zeilenumbruch kann die Spalten ändern; das
  Programm warnt nur.
- **G-17 Änderung zwischen Prüfen und Lesen.** Wird die Quelle zwischen Auswahl und Öffnen ausgetauscht, gilt, was beim
  Öffnen gelesen wurde (Prüfung nach dem Öffnen, soweit im JDK möglich).
- **G-18 Reihenfolge.** Die Reihenfolge der Einheiten im Eingabefeld folgt AK-37 und AK-42, nicht der Anzeigereihenfolge in Word
  oder Excel. Das Eingabefeld zeigt keine Formatierung, keine Tabellenform und keine Zellkoordinaten.

### Nachtrag zu den Grenzen: G-19 bis G-51 (datei-import-stufe1 T-8, 13.12.2026)

G-19 bis G-26 stehen seit dem Architektur-Plan (Kap. 13); G-27 bis G-51 entstanden in T-2 bis T-7 und standen bisher nur
in Tests und Commit-Nachrichten. Alle sind je durch einen Test `bekannteGrenze…` oder einen benannten gleichwertigen
Test festgehalten; die Zuordnung prüft `DateiGrenzenVollstaendigTest` gegen dieses Dokument, gegen Kap. 13 der
Architektur und gegen die Anleitung. Die Nummern gelten nur in diesem Feature (andere Features haben eigene G-n).

- **G-19 Textfelder, Formen (mit Alt-Text) und SmartArt** führen zur Ablehnung (M-13 „Diagramme oder Objekte“).
- **G-20 Zeilenumbruch im Absatz** gilt beim Scan als Leerraum, nicht als Zeilenende; ein Fund darüber ist nicht
  ersetzbar.
- **G-21 Weitere Ablehnungen:** XML-Teile in anderer Kodierung als UTF-8, Teilnamen mit Nicht-ASCII-Zeichen, ZIP64,
  Verzeichniseinträge im Archiv.
- **G-22 Excel-Maskierungen** der Form `_x000D_` werden nicht aufgelöst; der Scanner sieht sie als Text.
- **G-23 Kein Ziehen und Ablegen** (AK-9 gestrichen).
- **G-24 Nur Namensräume der festen Herstellerpräfixe;** andere führen zur Ablehnung („sonstiges“).
- **G-25 Ersetztes Hyperlink-Ziel** ist danach keine gültige Adresse mehr, bis zurückübersetzt wird.
- **G-26 Textdatei nur mit Wagenrücklauf** als Zeilenende erscheint im Eingabefeld als eine Zeile (nur Anzeige).
- **G-27 Harte Verknüpfung als Quelle** wird wie eine normale Datei gelesen (nicht unterscheidbar); AK-2 ist dafür nicht
  erfüllbar.
- **G-28 Windows-1252-Datei, die mit den Bytes FF FE beginnt** (die Zeichen „ÿþ“), wird als UTF-16 abgelehnt (M-6).
- **G-29 Schreibschutz-Attribut:** Nur mit DOS-Attributen (Windows) ist ein schreibgeschütztes Ziel M-16; ohne sie
  entscheidet das Betriebssystem erst beim Verschieben.
- **G-30 Eintrag im Typenverzeichnis ohne Teil** oder eine Standard-Endung, die kein Teil benutzt, ergibt M-7.
- **G-31 Kommentare, Text und unbekannte Elemente** in `[Content_Types].xml` und in den Verweisdateien ergeben M-7.
- **G-32 Ein geänderter Teil wird neu serialisiert:** Baum gleich, Bytes nicht gleich; die Kopfzeile des Teils wird
  einheitlich neu geschrieben.
- **G-33 Unübliche Teilnamen, Verweis-Kennungen (`rId` und höchstens sechs Ziffern), Endungen und Ziele** werden
  abgelehnt; Restrisiko: Die Ziffern einer Kennung werden nicht durchsucht.
- **G-34 `mc:AlternateContent` in Word** wird auch ohne Zeichnung als Objekt abgelehnt.
- **G-35 Felder mit externer Quelle:** Abgelehnt werden nur die Namen der Liste (`INCLUDETEXT`, `INCLUDEPICTURE`,
  `INCLUDE`, `LINK`, `DDE`, `DDEAUTO`, `IMPORT`, `EMBED`, `DATABASE`, `MACROBUTTON`, `RD`); ein anderes Feld wird
  verarbeitet und seine Anweisung als Einheit geprüft.
- **G-36 Namen und unbekannte Namensraum-Adressen** sind Resttext; ein Fund dort sperrt das Speichern (Fehlalarm möglich,
  aber sicher).
- **G-37 Grenzen der Restsuche:** Ein Fund im Rest ist nur durch Abwahl desselben Wertes frei. Nicht gefunden werden: ein
  Wert als Wortteil, ein Wert unter 3 Zeichen, ein Teilwort unter 4 Buchstaben, ein Umlaut ohne Punkte, Kurzformen mit
  Bindestrich am Rand (`-ab`) und Werte ohne Buchstabe oder Ziffer (Kennwort nur aus Sonderzeichen). Ein angewählter
  Wert gleich einem Elementnamen sperrt das Speichern.
- **G-38 Text außerhalb von `w:t`** (Formeltext, Textknoten mit Zeilenumbruch) ist Rest und wird nie ersetzt.
- **G-39 Originalwert mit Tabulator oder Zeilenumbruch** lässt sich in einer Office-Datei nicht zurücksetzen (M-18).
- **G-40 Eingebaute Office-Namen** (Liste in `Paketregeln`) an Standardstellen werden nicht als Teilwort gesucht.
- **G-41 Druckzeile in Excel:** Dem Fund hängt ein Formatcode an (`&L`); abwählen lässt sich nur der Wert samt Code.
- **G-42 Jede Formel lehnt die Datei ab,** auch eine einfache Summe; nicht abgelehnt werden reine Bezüge, Zahlen und eine
  wörtliche Datenprüfliste.
- **G-43 Zelltext mit Wagenrücklauf** ist Rest und nicht ersetzbar.
- **G-44 Zellgrenze 32.767 Zeichen:** Ein Platzhalter darf eine Zelle nicht darüber heben (M-17).
- **G-45 Positivliste der Kindelemente von `workbook` und `worksheet`:** Ein Kind ohne Eintrag lehnt die Datei ab, auch
  wenn es harmlos ist.
- **G-46 Unbekannte Elemente in Herstellernamensräumen** werden geladen und nur durchsucht.
- **G-47 Unbekanntes Kind in `mc:Choice` oder `mc:Fallback`** und ein Element im leeren Namensraum direkt unter der Wurzel
  lehnen die Excel-Datei ab.
- **G-48 Benutzerangaben in Excel:** Eine nicht leere `securityDescriptor`, ein `fileSharing/@userName` und eine
  persönliche Ansicht (`personalView`) lehnen die Datei ab. Nicht abgelehnt werden Ansichten ohne `personalView` und
  Kennungen im x14-Namensraum.
- **G-49 `w:mailMerge`** (Serienbrief-Datenverbindung) lehnt die Datei ab.
- **G-50 Die Positivliste gilt nur in Tiefe 2** und einer `mc`-Ebene; tiefer läuft nur die Sperrliste.
- **G-51 Kennwort-Prüfwerte, `w:docVars` und `protectedRange/@name`** bleiben als durchsuchter Resttext stehen und werden
  nicht entfernt.

## Abgrenzung

Nicht Teil dieses Features:

- **PDF-Dateien** (Stufe 2, mit PDFBox, genehmigt; eigenes Feature danach) und **Bilder und Screenshots mit OCR** (Stufe 3,
  mit Tess4J, genehmigt; eigenes Feature danach). Beide kommen in diesem Feature nur als abgelehnte Endungen (AK-1) und als
  Hinweis vor.
- Jede neue Fremdbibliothek und jedes neue Build-Plugin (auch Apache POI).
- **Weitere Formate:** `.doc`, `.xls`, `.docm`, `.xlsm`, `.odt`, `.ods`, `.rtf`, `.pptx`, `.html`, `.json`, `.xml`, `.yaml`,
  `.msg`, `.eml`, Archive.
- **Mehrere Dateien oder Ordner** auf einmal (Stapelverarbeitung).
- **Speichern der Zuordnung** (auch im Tresor) und damit die Rückübersetzung nach einem Neustart (D-12; Frage 1).
- Verarbeiten statt Ablehnen: Kommentare, Änderungsverfolgung, Formeln, Bilder, Diagramme (Entfernen, Schwärzen, Auswerten).
- **Prüfen von Dateinamen und Ordnernamen**, Pseudonymisieren des Dateinamens.
- Zeichensatz-Auswahl, weitere Zeichensätze, Eingabe eines Passworts zum Öffnen geschützter Dateien.
- Vorschau der Datei in ihrer ursprünglichen Darstellung, Bearbeiten der Datei im Programm.
- Einstellungen und Verläufe („zuletzt geöffnet“, letzter Ordner), Sicherungskopien, Protokolle.
- **Neue Erkenner und Änderungen an Erkennern** (auch an `ConflictResolver`, `Pseudonymizer`, `Reidentifier`).
- Prompt-Hülle, Skill-ZIP, Leak-Check, Auto-Lock, Installationspaket.
- Die Anpassung von `Plan.md` (Aufgabe der Hauptsitzung nach der Freigabe).

## Bezug zu Plan.md

- Kap. 2: offline, keine KI, der Mensch entscheidet (Rückfragen, Abwählen, kein Überschreiben ohne Rückfrage), umkehrbar
  (D-12, AK-62), strukturerhaltend (AK-17, AK-33, AK-39).
- Kap. 3: Ablauf (Eingabe, Scan, Prüfen, Export, Rückübersetzung); hier „Export“ als Datei.
- Kap. 4: Technologie. **Abweichung:** Apache POI wird nicht verwendet; ZIP und XML aus dem JDK (D-1, D-14).
- Kap. 5: Architektur (Modul `skillshield-io`; die Unterordner `text`, `office` und `export` sind vorgesehen).
- Kap. 10: Oberfläche (Statuszeile, Tastatur, Hinweistexte).
- Kap. 11: Sicherheit (kein Netzwerk-Code, kein Klartext in Logs, **zweite Schreibstelle**, keine Zwischenspeicherung von
  Klartext).
- Kap. 13: Qualitätssicherung (Roundtrip, Negativkorpus, synthetische Testdaten, Fuzz-ähnliche Zufallsdateien).
- Kap. 14: Roadmap v0.3 „Dateien“ (hier Stufe 1; PDF und Bilder folgen).
- Nachträge vom 24.11.2026 (Schwerpunkt, Fehlalarme, Fremdbibliotheken), 04.12.2026 (Tresor als bisher einzige
  Schreibstelle), 07.12.2026 (Datei-Import „nicht umgesetzt“), 09.12. und 10.12.2026 (Hinweistexte).
- `uebersicht-it-infrastruktur.md`: Abschnitt 1 (Leitlinien), 6 (Referenz-Ticket), 7 (Testdaten wächterkonform).

## Umfangsrahmen

Gedacht als **höchstens 8 Tasks** (die Aufteilung bestimmt der architect): (1) neue Lese- und Schreibstelle, Wächter,
Meldungen, Textformate; (2) Oberfläche für Öffnen, Speichern und Rückübersetzen; (3) sichere ZIP- und XML-Grundlage
(Grenzen, Pfade, Bombe, Verzeichnis, XXE, Positivliste); (4) `.docx`; (5) `.xlsx`; (6) Lecktest, Restsuche, Korpora und
Fehlalarm-Messung, Laufzeit; (7) Anleitung, README, Paket; (8) Abschluss und Bericht.

## Offene Fragen

### An den Nutzer (nicht blockierend, Annahme steht dabei)

1. **Zuordnung speichern?** Eine pseudonymisierte Datei lässt sich nur zurückübersetzen, solange das Programm offen ist und
   kein neuer Scan lief (D-12, G-6). Bei Dateien, die man über Stunden oder Tage mit einer KI bearbeitet, wird das spürbar.
   Eine dauerhafte, verschlüsselte Zuordnung im Tresor wäre ein eigenes Feature, das die Abgrenzung des Tresors und den
   Grundsatz „die Zuordnung wird nie gespeichert“ ändert. Annahme: **nicht jetzt**; Stufe 1 bleibt bei der Zuordnung im
   Arbeitsspeicher. Zu entscheiden ist nur, ob das Feature später gewünscht ist.
2. **Gibt es für die Abnahme einen Rechner mit Word und Excel?** AK-58 (die Dateien öffnen sich ohne Reparaturmeldung) ist
   nur dort prüfbar. Ohne Office steht es als „nicht geprüft (kein Office)“ im Bericht; die Struktur ist dann nur durch
   unabhängiges Lesen im Test belegt (AK-57).

Zur Kenntnis (kein Beschluss nötig): Dokumente mit Bildern, Kommentaren, Änderungsverfolgung oder Excel-Formeln werden in
dieser Stufe abgelehnt (D-7, G-1). Das entspricht der Leitlinie „im Zweifel die sicherere, kleinere Lösung“; es heißt,
dass viele Betriebsdokumentationen mit Bildschirmfotos erst mit Stufe 3 oder nach Entfernen der Bilder gehen.

### An den architect (technisch, keine Fachfrage an den Nutzer)

- **OF-1 Machbarkeit je Format (D-1).** Reichen `java.util.zip` und `javax.xml` für AK-20 bis AK-36? Insbesondere:
  Wie wird das Verzeichnis am Ende des Archivs gegen die Köpfe geprüft (AK-26), ohne die Archiv-Klasse des JDK zu
  benutzen, die der Wächter außerhalb der Lesestelle verbietet, und ohne Bibliothek? Wie wird „kein DOCTYPE, keine
  externe Ressource“ (AK-27) mit dem JDK-Leser durchgesetzt und getestet?
- **OF-2 Lesestelle und Wächter.** Wie liest die neue Klasse den Pfad, den die Oberfläche liefert, wenn die Wächter
  `java.io.File` und `new File(` in `skillshield-ui` verbieten und ein Auswahldialog üblicherweise ein `File` liefert? Wie
  werden `LeseStellenTest`, `QuelltextWaechterTest`, `SpurenfreiheitIT` und `ZweiteJvm` mit genau zwei Ausnahmen erweitert,
  ohne zu lockern (AK-66)?
- **OF-3 Textabschnitte (Läufe).** Wie wird der Fund über mehrere Textabschnitte so ersetzt, dass Elemente und
  Formatierung erhalten bleiben (AK-39), und wie bleibt der Roundtrip nachweisbar (AK-62)?
- **OF-4 Zeilenenden im Eingabefeld.** Das Swing-Textfeld vereinheitlicht Zeilenenden. Wie bleiben Fundstellen und Ausgabe
  zeilenendegenau (AK-16)? Darf der Scan auf einem Text ohne dieses Feld laufen?
- **OF-5 Einheiten und Leistung.** Wie wird Einheit für Einheit gescannt, ohne dass 100.000 Einheiten den Scan über das
  Fünffache verlängern (AK-81)? Wie werden die Platzhalter über alle Einheiten fortlaufend gleich nummeriert (gleiche
  Zeichenfolge, gleicher Platzhalter)?
- **OF-6 Restsuche.** Welche technischen Stellen gehören in die Ausnahmeliste (D-8), und wie wird belegt, dass sie keinen
  frei eingegebenen Text aufnehmen können (AK-71)?
- **OF-7 Atomares Ersetzen und Zwischendatei.** Welches JDK-Mittel ersetzt im Zielordner atomar (wie beim Tresor), wie
  wird die Zwischendatei benannt, und wie wird „neu anlegen“ ohne Zwischendatei bei Fehlern wieder entfernt (AK-53 bis
  AK-55)? Zusammenspiel mit der Zwischendatei der Tresor-Schreibstelle.
- **OF-8 Ziehen und Ablegen (AK-9).** Ist es im Bestand ohne Bibliothek und ohne Aufweichen der Wächter möglich?
- **OF-9 Prüfung nach dem Öffnen (G-17).** Wie wird sichergestellt, dass die geprüfte und die gelesene Datei dieselbe sind
  (Eigenschaften nach dem Öffnen, nicht vorher)?
- **OF-10 Zahlenwerte aus D-5.** Tragen 10 MiB, 300 Einträge, 100 000 Einheiten und die Verschachtelungstiefe 100 für
  typische Word- und Excel-Dateien ohne Bilder? Messung an synthetischen Dateien in realistischer Größe.
- **OF-11 Paketliste.** Wie wird die eine neue Datei im Auslieferungsordner (AK-83) gebaut, ohne neues Plugin?

### An security (für die Prüfung vorbereitet)

- **S-1 Datei-Lesestelle und -Schreibstelle:** Rennen zwischen Prüfung und Öffnen (Link wird ausgetauscht), Verhalten bei
  Reparse-Punkten (OneDrive, Verbindungen), Ziel gleich Quelle über Aliasse, Windows-Namensfallen (Datenströme, Gerätenamen,
  Kurznamen).
- **S-2 ZIP und XML:** Bombe, Zip-Slip, doppelte Namen, unstimmiges Verzeichnis, Archiv in Archiv, XXE, DOCTYPE,
  Milliarden-Lach-Angriff, Tiefe, Fehlermeldungen des Parsers (können Inhalt enthalten).
- **S-3 Vollständigkeit der Positivliste:** Gibt es eine Stelle in Word- und Excel-Paketen, an der Text steht und die weder
  durchsucht noch abgelehnt noch von der Restsuche erfasst wird? (Der Lecktest AK-35 ist die Gegenprobe; die Liste der
  Stellen ist zu prüfen.)
- **S-4 Spuren:** Temp-Ordner, Auslagerung, Zwischendatei beim Ersetzen, „Zuletzt verwendet“ in Windows, Auswahldialog.
- **S-5 Klartext:** Meldungen, Ausnahmen, `toString()`, Statuszeile, Dateiname; Rückübersetzung erzeugt Klartextdateien
  an einem Ort, den der Anwender wählt.
- **S-6 Speicher:** Dateiinhalt und Ausgabebytes im Arbeitsspeicher bis zum Verwerfen (G-2 des Tresors gilt entsprechend).
