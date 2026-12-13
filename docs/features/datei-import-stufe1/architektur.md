# Architektur: Datei-Import und -Export, Stufe 1 (`datei-import-stufe1`)

Status: Entwurf zur Freigabe, 11.12.2026. Grundlage: `anforderung.md` (AK-1 bis AK-85, D-1 bis D-15, M-1 bis M-18,
G-1 bis G-18, OF-1 bis OF-11). Bezugsstand: Commit `6e946f6`. Die Entscheidungen hier zählen ab D-16 weiter, neue
Grenzen ab G-19. **(V)** = Vermutung aus dem Lesen von Code und JDK-Verhalten; T-1 misst sie nach, bevor Produktcode
entsteht. Keine neue Bibliothek, kein neues Build-Plugin, keine Änderung an einer `pom.xml`.

## 1. Lösungsansatz

Eine Datei wird an **einer** neuen Lesestelle in `skillshield-io` begrenzt in den Arbeitsspeicher gelesen, dort in
**Einheiten** zerlegt (Textformate: der ganze Text; Word: Absätze und Feldanweisungen; Excel: Zeichenfolgen) und als
Text (eine Zeile je Einheit) an die bestehende `Sitzung` gegeben. Scan, Fundtabelle, Auswahl, Markieren und Bereich 3
bleiben die des eingefügten Textes; bei Office läuft derselbe Scanner nur Einheit für Einheit. Beim Speichern baut
`skillshield-io` aus dem Text von Bereich 3 die Ausgabedatei im selben Format und gibt sie an **eine** neue
Schreibstelle. Office-Dateien werden mit einem eigenen, strengen ZIP-Leser (nur `java.util.zip.Inflater`) und StAX
(`javax.xml.stream`, ohne DTD) gelesen und **immer neu geschrieben**: In die Ausgabe gelangt nur, was das Programm
selbst geparst, geprüft und durchsucht hat. Alle Teile, die nicht auf einer festen Positivliste stehen, lassen die Datei
scheitern; zugelassen sind nur XML-Teile, sodass die Restsuche (D-8) jeden übrigen Text sieht.

```
Oberfläche (ui)                         skillshield-io                                  Datei
DateiAuswahl --Pfad als String--> Dateien.laden(Dateiquelle)
                                    -> AnwenderdateiLesestelle.lesen (<= Grenze+1 Byte)  <-- Quelldatei (nur lesen)
                                    -> text.Textdatei | office.Officepaket (+ Word-/ExcelAuszug)
                                  <- GeladeneDatei (Text, Einheiten, Bericht, Resttexte)
Sitzung: Scan je Einheit, Tabelle, Auswahl, Bereich 3 (unverändert)
Dateibedienung --Bereich 3, Funde, Zuordnung--> Dateien.ausgabe(...)
                                    -> export.Ersetzungsplan, export.Restsuche, Gegenprobe
                                    -> AnwenderdateiSchreibstelle.schreiben               --> Zieldatei (neu/atomar)
```

## 2. Ist-Stand (gelesen)

- `skillshield-io` hat `ProfilDatei`, `TresorLesestelle`, `TresorSchreibstelle`, `TresorAblage`, `TresorDateiArt`; die
  Pakete `text`, `office`, `export` sind leer. `LeseStellenTest` sperrt in allen fünf Modulen `Files.`, `java.nio.file`,
  `Path.of`, `java.io.File`, `new File(`, `ZipFile`, `newByteChannel`, `FileChannel` u. a. außerhalb benannter Dateien
  (Ausnahmen über Dateinamen) und sperrt Schreib-APIs außer in `TresorSchreibstelle.java`. `java.util.zip.Inflater`,
  `Deflater` und `javax.xml.stream` stehen auf keiner Verbotsliste.
- `QuelltextWaechterTest` (ui, app) verbietet Netz, Schreiben, Konsole; `AUSNAHMEN` ist leer, ein Selbsttest hält das
  fest. `JFileChooser` steht auf keiner Liste. `ArchitekturRegelnTest` gilt nur für `skillshield-core`.
- `Sitzung` scannt den ganzen Eingabetext mit einer `Function<String, List<Finding>>` (`scanfunktion()`), pseudonymisiert
  die angewählten Funde in einem Aufruf (`Live`), friert die Zuordnung beim Kopieren ein; Rückübersetzung nur mit
  eingefrorener Zuordnung (S-2). `HauptPanel.markieren` arbeitet nur, wenn `eingabe.getText()` gleich dem gescannten
  Text ist; der Kommentar dort sagt, die Offsets passen „auch bei Zeilenenden mit Wagenrücklauf“ (V-1: das Dokument des
  `JTextArea` behält `\r` bei `setText`).
- `TextaktionenTest.ablegenNimmtNurTextAn` verlangt: Dateilisten (`javaFileListFlavor`) werden **nie** abgelegt.
- `Dialoge` ist ein Interface mit `default`-Methoden (Muster für neue Dialoge ohne Bruch der Test-Stubs).
- `Pseudonymizer` nummeriert je Aufruf über alle Funde; `PlaceholderSyntax.tokenize` ist öffentlich, linear, kennt nur
  ASCII-Leerzeichen in Platzhaltern (ein Platzhalter enthält nie `\n`).
- Referenz-Ticket und Korpora liegen im Testbaum des Kerns (`src/test/resources/de/skillshield/core/...`); `app` liest
  Korpora über relative Pfade (`KorpusZahlenTest`), `ui` über das Test-JAR des Kerns. `io` hat kein Test-JAR.
- Java 21 wird auf dem Zielrechner vorausgesetzt (kein eigenes Laufzeitbild); `java.xml` ist damit vorhanden.
- Paket: `PaketBauSchritt.ANLEITUNGEN` (Liste), `PaketInhaltIT.POSITIVLISTE`, `QUELLEN` und zwei Zählprüfungen (9, 5).

## 3. Entscheidungen

- **D-16 (D-1, Streichregel): `.docx` und `.xlsx` bleiben, mit benannten Teilstreichungen.** Begründung: Alle Kriterien
  der Abschnitte C bis E lassen sich mit JDK-Mitteln sicher und durch Tests nachweisbar erfüllen (OF-1). Gestrichen bzw.
  auf „Datei abgelehnt“ gesetzt wird, was ohne Bibliothek nicht nachweisbar sicher geht:
  1. **Ziehen und Ablegen (AK-9) entfällt.** Eine abgelegte Datei kommt nur als `java.util.List<java.io.File>` an; die
     Oberfläche dürfte dafür `java.io.File` benutzen (Wächter aufweichen), und `TextaktionenTest.ablegenNimmtNurTextAn`
     müsste fallen. Grenze G-23; der Satz in AK-2 „Ablegen mehrerer Dateien ergibt M-2“ entfällt mit.
  2. **Textfelder, Formen (samt Alt-Text) und SmartArt werden abgelehnt**, nicht durchsucht. Sie stecken in
     `w:drawing`/`w:pict`/`mc:AlternateContent` und stehen dort zweimal (DrawingML und VML-Ersatz); beide Fassungen
     gleich und umkehrbar zu ersetzen, ist ohne Bibliothek nicht nachweisbar sicher. Meldung M-13 „Diagramme oder
     Objekte“. Grenze G-19. AK-35 bleibt erfüllt („Datei abgelehnt“); der Prüffall „Alt-Text einer Form“ aus AK-34 endet
     mit M-13 statt M-14.
  3. Weitere Ablehnungen am Rand (G-21): XML-Teile nicht in UTF-8, Teilnamen mit Nicht-ASCII-Zeichen, ZIP64,
     Verzeichniseinträge im Archiv, Namensräume außerhalb fester Herstellerpräfixe (D-24).
- **D-17: Format nur aus der Endung, Prüfung ohne Dateizugriff.** `Dateiformat.ausDateiname` wertet nur den Namen aus
  (letzter Punkt, Groß-/Kleinschreibung egal, kein Punkt am Ende); alles andere ist M-1, bevor etwas geöffnet wird.
- **D-18 (OF-4): Die Sitzung hält den dekodierten Text, nicht das Feld.** Im Dateimodus scannt die Sitzung genau
  `GeladeneDatei.text()` (Textformate: der dekodierte Text mit allen `\r`, ohne BOM), nie den Feldinhalt. Das Feld zeigt
  denselben String und ist schreibgeschützt. Damit sind Fundstellen, Bereich 3, Ausgabe und Rückübersetzung
  zeichengenau; Zeilenenden und BOM bleiben byte-gleich, weil nur die Fundbereiche ersetzt werden und das Kodieren
  (gleicher Zeichensatz, gleiche Kennung) das Dekodieren umkehrt. Markieren nutzt Feld-Offsets nur, wenn das Feld genau
  den Text zeigt (bestehende Prüfung in `HauptPanel`). Ausweichweg, falls T-1 V-1 widerlegt: Das Feld zeigt eine
  zeilenendvereinheitlichte Fassung, und eine kleine Abbildung `Feldabbildung` (sortierte Liste entfernter `\r`, binäre
  Suche, linear aufgebaut) übersetzt Markierungsgrenzen; Scan und Ausgabe bleiben auf dem Originaltext.
- **D-19 (OF-5): Scan je Einheit, Pseudonymisieren einmal.** Bei Office legt die Sitzung um ihre Scanfunktion den
  Umschlag `GeladeneDatei.einheitenweise(f)`: Er ruft `f` je Einheit auf und verschiebt die Funde um den Einheitenanfang.
  Pseudonymisiert wird wie heute **einmal** über den ganzen Text; damit sind die Platzhalter über alle Einheiten gleich
  nummeriert (gleiche Zeichenfolge, gleicher Platzhalter). Textformate: kein Umschlag (Funde wie beim eingefügten Text).
- **D-20: Darstellung der Office-Einheiten.** Einheiten werden mit `\n` verbunden; eine Einheit enthält nie `\n`. Ein
  Zeilenumbruch im Absatz (`w:br`, `w:cr`) und ein `\n` in einem Zelltext erscheinen als `\u000B` (Word-Konvention für
  den weichen Umbruch), `w:tab`/`w:ptab` als `\t`, `w:noBreakHyphen` als `‑`, `w:softHyphen` als `­`, `w:sym`
  als `￼`. Diese Zeichen sind **Trennstellen**: Ein Fund, der eine Trennstelle enthält, ist nicht ersetzbar
  (AK-38, M-15). Ein Tabulator, der wörtlich in `w:t` steht, ist normaler Text. Folge: AK-37 „eine Zeile je Einheit“
  gilt wörtlich; der weiche Umbruch ist beim Scan Leerraum, kein Zeilenende (G-20).
- **D-21 (OF-3): Segmente und Verteilregel.** Eine Einheit ist eine Folge von Segmenten (Inhalt eines `w:t` bzw. `t`,
  oder ein ganzer Attributwert wie `w:fldSimple/@w:instr` oder ein Hyperlink-Ziel) und Trennstellen. Eine Ersetzung
  `[start, ende) -> neu` wird so verteilt: `neu` steht im Segment, in dem `start` liegt; die übrigen Segmente verlieren
  nur ihre Zeichen im Bereich; jedes Element bleibt erhalten, auch leer; nichts außerhalb des Bereichs ändert sich.
  Ein Segment mit führendem oder abschließendem Leerraum bekommt `xml:space="preserve"`, falls es fehlt (AK-40). Für
  Rückübersetzung dieselbe Regel mit den Platzhalter-Token als Bereichen (AK-61, G-7).
- **D-22: Ersetzungsplan statt Textvergleich.** Für Office berechnet `export.Ersetzungsplan` die Bereiche: die
  angewählten Funde plus die Token, die der Literalschutz des `Pseudonymizer` in den Lücken ersetzt (dieselbe Regel:
  zuerst mit den Typen der Funde tokenisieren, bei einem Treffer `TEXT` dazunehmen und neu tokenisieren). Platzhalter
  aus der Zuordnung (Rückweg über Typ und Wert). **Pflichtprobe:** Die Bereiche auf den Text angewandt müssen genau
  Bereich 3 ergeben; sonst wird nicht gespeichert (M-17). So ist AK-49 per Konstruktion erfüllt, und eine Abweichung
  vom `Pseudonymizer` kann nur zu „nicht gespeichert“ führen, nie zu einer falschen Datei.
- **D-23: Office wird immer neu gepackt.** Eigene Klasse `ZipSchreiber` (Deflate über `Deflater(nowrap)`, keine
  Datenbeschreiber, keine Zusatzfelder, kein Kommentar, Zeit 1.1.1980 00:00 im DOS-Format, Reihenfolge und Namen des
  Originals). Teile ohne Ersetzung werden mit ihren entpackten Bytes byte-gleich übernommen; Teile mit Ersetzung werden
  aus dem StAX-Strom mit eigenem Serialisierer neu geschrieben (baumgleich, D-21); Eigenschaftsteile werden durch feste
  leere Wurzelelemente ersetzt. **Gegenprobe im Produkt:** Die fertigen Bytes werden mit demselben Leser erneut gelesen;
  die Einheitentexte müssen genau Bereich 3 entsprechen und es darf keine Ablehnung entstehen, sonst M-17.
- **D-24 (OF-6): Restsuche und technische Ausnahmen.** Beim Laden sammelt der Auszug jeden Textknoten, Kommentar- und
  PI-Inhalt und Attributwert, der nicht zu einem Segment gehört, als **Resttext** (bei Eigenschaftsteilen nicht, sie
  werden geleert). Ausgenommen sind nur:
  (a) Namensraumdeklarationen und `mc:Ignorable`/`mc:ProcessContent`; zulässig sind dafür nur Namensräume mit festen
  Präfixen (`http://schemas.openxmlformats.org/`, `http://schemas.microsoft.com/office/`, `http://purl.org/dc/`,
  `http://www.w3.org/XML/1998/namespace`, `http://www.w3.org/2001/XMLSchema-instance`, `urn:schemas-microsoft-com:`);
  ein anderer Namensraum ist M-13 „sonstiges“ (G-24).
  (b) Werte, die anderswo gegen eine feste Liste geprüft sind: `[Content_Types].xml` (`ContentType`, `Extension`,
  `PartName`), `.rels` (`Id`, `Type`, interne `Target`, `TargetMode`).
  (c) Eine feste Tabelle **Element/Attribut -> technische Form** (Javadoc von `Paketregeln`), z. B. `w:rsid*`,
  `w14:paraId`, `w14:textId` = genau 8 Hex-Zeichen; `r:id`/`r:embed` = Kennung eines vorhandenen Verweises; `c/@r`,
  `row/@r`, `@s`, `@t`, `@spans`, `col/@min|max` = Zellbezug bzw. Zahl; `v` einer Zahl-, Datums-, Wahrheits- oder
  Fehlerzelle (D-7, G-2). **Eine Ausnahme greift nur, wenn der Wert die technische Form hat**; sonst wird er durchsucht.
  Jeder verschiedene Resttext wird einmal gescannt (Zwischenspeicher je Speichervorgang). Ein Fund, dessen Wert der
  Anwender in der Fundtabelle nicht abgewählt hat, sperrt das Speichern (M-14 mit Zahl); sonst wird gespeichert und die
  Zahl der stehen gebliebenen Funde genannt. Trifft AK-71 technische Werte, wird Tabelle (c) mit Formregel erweitert und
  als Grenze dokumentiert, nie der Scanner geändert.
- **D-25: Speichern friert die Zuordnung ein.** „Datei speichern“ wirkt für die Zuordnung wie „Für KI kopieren“ (A-2):
  Danach ist Rückübersetzung möglich. „Datei zurückübersetzen …“ ist aktiv, wenn eine eingefrorene Zuordnung mit
  mindestens einem Platzhalter besteht (AK-60) und keine Hintergrundarbeit läuft.
- **D-26: Ziel nie gleich einer Quelle der Sitzung.** M-16 gilt, wenn das Ziel dieselbe Datei ist wie die geladene Datei
  **oder** wie die Quelle der laufenden Rückübersetzung (D-10: das Original wird nie verändert, auch nicht durch eine
  zurückübersetzte Datei). Vergleich mit `Files.isSameFile` (erfasst Schreibweise, Kurzname, harte Verknüpfung,
  Verbindung) nur, wenn das Ziel besteht; besteht es nicht, kann es keine Quelle sein.
- **D-27: Meldungen sind Aufzählungswerte.** `skillshield-io` wirft nur `DateiAbgelehnt` mit `Ablehnung` (M-1 bis M-18),
  optional `Teilart` und Zahl; die Ausnahme hat keine Ursache, keine weitergereichte Meldung, ihr `getMessage()` ist der
  Name des Werts. Den deutschen Text baut `Texte` in `ui` aus Wert, Teilart und Zahl. Damit kann keine Meldung Inhalt,
  Pfad, Teilname oder Parsertext tragen (AK-68).
- **D-28: Tastatur und Platz.** „Datei öffnen …“ (Alt+D, Strg+O) im Kopf von Bereich 1 hinter „Scannen“, „Datei
  speichern …“ (Alt+H, Strg+S) im Kopf von Bereich 3 hinter „Für KI kopieren“, „Datei zurückübersetzen …“ (Alt+U,
  Strg+Umschalt+D) im Kopf von Bereich 4 hinter „Rückübersetzten Text kopieren“. Tab-Reihenfolge: jeder Knopf direkt
  hinter dem genannten Element; die bisherige Reihenfolge bleibt als Teilfolge unverändert. Belegte Alt-Kürzel heute:
  S, A, M, K, R, T, Z, E, O, B, G, P, 1 bis 4; ein Test prüft Kollisionsfreiheit ohne Bildschirm. Unter dem Eingabefeld
  stehen das Anzeigefeld mit Dateiname (nur im Dateimodus) und Dateibericht sowie der feste Hinweis (AK-74) als
  `Hinweistext` (wie Bereich 3, Breitenmessung wie `personennamen-erkennung` D-16).
- **D-29: Dateiauswahl.** Eine einzige Oberflächenklasse `swing/DateiAuswahl` benutzt `JFileChooser`; sie gibt nur den
  absoluten Pfad als `String` heraus (`getSelectedFile().getAbsolutePath()`, kein `java.io.File` im Quelltext). Der
  Dialog ist schreibgeschützt (`UIManager`-Schlüssel `FileChooser.readOnly` = `true`: kein „Neuer Ordner“, kein
  Umbenennen), deutsch (`setLocale(Locale.GERMANY)`, eigene Knopftexte), filtert auf die sechs Endungen. Den
  Vorschlagsnamen setzt sie über `BasicFileChooserUI.setFileName(String)` (kein `File`-Objekt). `java.awt.FileDialog`
  wird nicht benutzt (der native Dialog legt Einträge in „Zuletzt verwendet“ an; V-5).

## 4. Antworten auf die offenen Fragen

- **OF-1 (Machbarkeit, a, e, f):** Ja, beide Formate.
  - ZIP (a): `office.ZipLeser` liest das Archiv aus dem `byte[]` selbst, ohne `ZipFile`/`ZipInputStream`: genau ein
    Ende-Datensatz (`PK\5\6`) am Ende, Kommentarlänge passt exakt bis Dateiende (sonst „Daten hinter dem Ende“, M-11),
    keine ZIP64-Marke, keine Mehrteiligkeit, Zahl der Einträge ≤ 300 (M-10). Für jeden Verzeichniseintrag wird der
    lokale Kopf gelesen und verglichen (Name, Methode, Flags, CRC, Größen; bei Bit 3 der Datenbeschreiber). Die
    Einträge müssen den Bereich `[0, Verzeichnisanfang)` **lückenlos und überlappungsfrei** belegen (Kopf, Daten,
    ggf. Beschreiber); so gibt es keinen Eintrag nur im Kopf oder nur im Verzeichnis (AK-26). Namen: nur druckbares
    ASCII, kein `\`, `:`, NUL, kein führendes `/`, kein leeres Segment, kein `.`/`..`-Segment, keine Dopplung ohne
    Beachtung der Groß-/Kleinschreibung (M-11). Verschlüsselungsbit oder Methode 99/AES-Zusatzfeld `0x9901`: M-8.
    Methoden nur 0 und 8. Entpacken mit `Inflater(true)` in einen Zähler-Puffer, Abbruch bei Grenze + 1 Byte je Eintrag
    und gesamt (M-10), CRC-Prüfung (M-7). Ein entpackter Teil, der mit `PK\3\4`/`PK\5\6` beginnt: M-10 (ZIP im ZIP,
    AK-24).
  - XML (e): `office.XmlLeser` ist die einzige Stelle mit `XMLInputFactory`, und zwar `newDefaultFactory()` (kein
    Dienstsuchlauf), mit `SUPPORT_DTD=false`, `IS_SUPPORTING_EXTERNAL_ENTITIES=false`, `IS_VALIDATING=false`,
    `IS_COALESCING=true`, `IS_NAMESPACE_AWARE=true`, `ACCESS_EXTERNAL_DTD=""`, einem `XMLResolver`, der immer wirft.
    Davor eine Bytesuche: Kommt `<!D` oder `<!E` irgendwo vor (auch in Kommentaren, sichere Richtung): M-12. Im Strom
    sind `DTD`- und `ENTITY_REFERENCE`-Ereignisse M-12. Nur UTF-8 (BOM erlaubt, Deklaration ohne oder mit `UTF-8`),
    XML 1.0; Tiefe > 100: M-12. Jede `XMLStreamException` wird zu M-12 ohne Text. Nicht angefasste Teile bleiben
    byte-gleich (D-23); geänderte werden mit eigenem Serialisierer aus **demselben** Ereignisstrom geschrieben (kein
    zweiter Parser, keine Parser-Differenz innerhalb des Programms). Nachweis: XXE-, Milliarden-Lach-, Tiefen- und
    Kodierungsdateien in T-4; ein Wächtertest hält die Einstellungen am Quelltext fest.
  - Excel (f): Gemeinsame Zeichenfolgen (`si`, auch mit `r`-Läufen) je eine Einheit, phonetischer Text (`rPh/t`) je eine
    eigene Einheit hinter ihrer Zeichenfolge, Inline-Text (`is`) und Text-Ergebnis (`t="str"`, `v`) je eine Einheit;
    Zahlen-, Datums-, Wahrheits- und Fehlerzellen unberührt (G-2). Verwaiste Zeichenfolgen sind normale Einheiten. Es
    wird kein `si` hinzugefügt oder entfernt (AK-46). `_xHHHH_`-Maskierungen werden nicht aufgelöst (G-22).
- **OF-2 (d):** D-29. `Path.of` steht nur in den zwei neuen Stellen; `Dateiquelle` und die Fassade tragen Strings.
  Wächter: Kap. 7.
- **OF-3:** D-21, D-22. Roundtrip-Nachweis: AK-62 mit den benannten Abweichungen G-5, G-7 und `xml:space` (G-7).
- **OF-4:** D-18. T-1 misst V-1 (`setText`/`getText` mit CRLF, CR, gemischt, ohne Bildschirm).
- **OF-5:** D-19. T-1 misst den Mehraufwand des Einzelscans (50 000 kurze Einheiten einzeln gegen am Stück, ohne und
  mit Profil). Liegt das Verhältnis über 4, hält der engineer nach T-1 an (AK-81 erlaubt 5, inklusive Lesen und
  Schreiben); der Kern darf nicht geändert werden.
- **OF-6:** D-24.
- **OF-7:** Neues Ziel: `FileChannel.open` mit `CREATE_NEW`, `WRITE`, `NOFOLLOW_LINKS`, schreiben, `force(true)`; bei
  Fehler wird **die eigene** gerade angelegte Datei gelöscht. Ersetzen: Zwischendatei
  `skillshield-ausgabe-<16 Hex aus SecureRandom>.tmp` im Zielordner, angelegt wie oben, dann `Files.move` mit
  `ATOMIC_MOVE` (unter Windows ersetzt das das Ziel atomar). Kein Ausweichen ohne `ATOMIC_MOVE` (M-17), keine
  Wiederholung, kein Aufräumen nach Namensmuster in Anwenderordnern (nur die eigene Datei dieses Aufrufs wird im
  `finally` gelöscht; G-12). Kein Zusammenspiel mit der Tresor-Schreibstelle: anderer Ordner, anderes Muster, und deren
  Aufräumen ist auf ihren eigenen Ordner und ihr eigenes Muster beschränkt.
- **OF-8:** gestrichen (D-16.1).
- **OF-9:** Attribute ohne Linkverfolgung vor dem Öffnen (normale Datei, Größe ≤ Grenze, sonst M-2/M-4), Öffnen mit
  `READ` und `NOFOLLOW_LINKS`, `readNBytes(Grenze + 1)`, Schließen, Attribute erneut: weiterhin normale Datei, Größe
  gleich der Zahl gelesener Bytes, Änderungszeit unverändert; sonst M-2. Mehr gibt das JDK ohne Bibliothek nicht her
  (G-17 bleibt).
- **OF-10:** Die Werte aus D-5 bleiben. T-1 misst synthetische Dateien realistischer Größe (Word: 200 Seiten Ticket- und
  Betriebstext mit Tabellen, Kopf-/Fußzeilen; Excel: 50 000 Textzellen) gegen alle Grenzen und schreibt die Zahlen in
  `messung-t1.txt`. Hinweis zur Bytegrenze der Textformate: Eine Million Zeichen sind höchstens 3 000 000 Byte UTF-8;
  eine Datei an der 4-MiB-Grenze besteht die Byteprüfung und scheitert dann an M-5. Der Grenztest prüft das so.
- **OF-11:** Eine Zeile `new Kopie("Anleitung-Dateien.txt", "dateien-anleitung.md")` in `PaketBauSchritt.ANLEITUNGEN`;
  kein Plugin. Im Pakettest ändern sich zwangsläufig vier Stellen (Positivliste, Quellenliste, zwei Zählungen), alle für
  diese eine Datei (Abweichung A-5).

## 5. Module, Pakete, Klassen

`skillshield-core`, `skillshield-vault`: **keine Änderung** (auch kein Test). `skillshield-app`: kein Produktcode;
`SkillShieldApp` bleibt, weil `Sitzung` die statische Fassade von `io` direkt nutzt.

### 5.1 `skillshield-io`, Paket `de.skillshield.io` (öffentliche Schnittstelle und die zwei Stellen)

```java
public enum Dateiformat { TXT, MD, LOG, CSV, DOCX, XLSX;
    public static Optional<Dateiformat> ausDateiname(String name);  // D-17, ohne Dateizugriff
    public String endung(); public boolean istText(); }
public enum Ablehnung { FORMAT, NICHT_LESBAR, KEIN_TEXT, ZU_GROSS, ZU_LANG, ZEICHENSATZ, UNGUELTIG, GESCHUETZT,
    MAKROS, ARCHIVGRENZEN, ARCHIVAUFBAU, XML, NICHT_GEPRUEFT, RESTFUND, NICHT_ERSETZBAR, ZIEL, NICHT_GESPEICHERT,
    NICHT_DARSTELLBAR }                                                // M-1 bis M-18 in dieser Reihenfolge
public enum Teilart { BILDER, KOMMENTARE, AENDERUNGEN, FORMELN, OBJEKTE, EXTERNE_VERWEISE, SONSTIGES }
public final class DateiAbgelehnt extends Exception {                 // D-27: keine Ursache, kein Text
    public Ablehnung grund(); public Optional<Teilart> teilart(); public int zahl(); }
public enum Zeichensatz { UTF8, UTF8_MIT_KENNUNG, WINDOWS_1252 }
public record Dateibericht(Dateiformat format, Optional<Zeichensatz> zeichensatz, int einheiten, int eigenschaften,
    int ausgeblendeteBlaetter, int ausgeblendeteZeilen, int ausgeblendeteSpalten) { }
public final class Dateiquelle {                                       // undurchsichtig; toString ohne Pfad und Name
    public static Dateiquelle aus(String pfad) throws DateiAbgelehnt;  // nur M-1/M-2 aus dem Namen
    public Dateiformat format(); public String anzeigename(); }        // Name ohne Ordner, nur fürs Anzeigefeld
public final class GeladeneDatei {                                     // toString: Format, Einheiten, Zeichen
    public Dateiformat format(); public String text(); public int einheitenzahl(); public Dateibericht bericht();
    public Function<String, List<Finding>> einheitenweise(Function<String, List<Finding>> scanner); // D-19
    public boolean ersetzbar(int start, int ende);                     // keine Trennstelle, eine Einheit (AK-38)
    public boolean ueberEinheitsgrenze(int start, int ende);           // AK-36
    public List<String> resttexte(); }                                 // D-24, nur Office; sonst leer
public record Ausgabe(byte[] bytes, int ersetzt, int stehenGeblieben) { }  // toString ohne Inhalt
public record Rueckgabe(String text, List<UnresolvedPlaceholder> offen, int platzhalterGesamt, byte[] bytes) { }
public final class Dateien {                                           // statische Fassade, kein Zustand
    public static GeladeneDatei laden(Dateiquelle q) throws DateiAbgelehnt;
    public static Ausgabe pseudonymisiert(GeladeneDatei d, String bereich3, List<Finding> angewaehlt,
        PlaceholderMapping zuordnung, Function<String, List<Finding>> scanner, Set<String> abgewaehlteWerte)
        throws DateiAbgelehnt;                                         // Plan, Restsuche, Bauen, Gegenprobe
    public static Rueckgabe zurueckuebersetzt(GeladeneDatei d, PlaceholderMapping zuordnung) throws DateiAbgelehnt;
    public static Ziel zielPruefen(String pfad, Dateiformat format, List<Dateiquelle> quellen) throws DateiAbgelehnt;
    public static void schreiben(Ziel ziel, byte[] bytes, boolean ersetzenBestaetigt) throws DateiAbgelehnt; }
public final class Ziel { public boolean besteht(); }                  // undurchsichtig, toString ohne Pfad
final class AnwenderdateiLesestelle {                                  // einzige Lesestelle für Anwenderdateien
    static byte[] lesen(String pfad, int grenze) throws DateiAbgelehnt;   // OF-9
    static byte[] lesen(InputStream strom, int grenze) throws DateiAbgelehnt; }  // AK-3, Strom ohne Ende
final class AnwenderdateiSchreibstelle {                               // einzige Schreibstelle für Anwenderdateien
    enum Schritt { ANLEGEN, SCHREIBEN, SICHERN, ERSETZEN }
    interface Stoerung { void vor(Schritt s) throws IOException; }
    static AnwenderdateiSchreibstelle imProgramm(); static AnwenderdateiSchreibstelle mitStoerung(Stoerung s);
    Ziel pruefen(String pfad, String endung, List<String> quellen) throws DateiAbgelehnt;   // AK-50, -52, -53
    void schreiben(Ziel ziel, byte[] bytes, boolean ersetzen) throws DateiAbgelehnt; }    // OF-7, AK-54, -55
final class Dateiname { static boolean zulaessig(String name); static String mitEndung(String name, String endung); }
```

`Dateiname` ist rein (keine Datei-API): Doppelpunkt, Gerätenamen (`CON`, `PRN`, `AUX`, `NUL`, `COM1`–`COM9`,
`LPT1`–`LPT9`, auch mit Endung), Punkt oder Leerzeichen am Ende, Steuerzeichen, `<>"|?*`, leer. Gilt für Ziel (M-16) und
Quelle (M-2).

### 5.2 Paket `de.skillshield.io.text`

```java
public final class Textdatei {
    public record Inhalt(String text, Zeichensatz zeichensatz) { }      // toString ohne Text
    public static Inhalt dekodieren(byte[] bytes) throws DateiAbgelehnt;  // D-6, Reihenfolge Kap. 6.2
    public static byte[] kodieren(String text, Zeichensatz zs) throws DateiAbgelehnt; }  // M-18, nie Ersatzzeichen
```

### 5.3 Paket `de.skillshield.io.office`

```java
public final class ZipLeser { public record Teil(String name, byte[] daten) { }
    public static List<Teil> lesen(byte[] archiv) throws DateiAbgelehnt; }        // OF-1 a, Reihenfolge des Archivs
public final class ZipSchreiber { public static byte[] schreiben(List<ZipLeser.Teil> teile); }  // D-23
public final class XmlLeser { interface Besucher { ... }                         // Cursor-API, Tiefe, Prüfungen
    public static void lesen(byte[] teil, Besucher b) throws DateiAbgelehnt; }
public final class XmlSchreiber { ... }      // serialisiert den Strom; Ersetzung je Segment-Ordinal; xml:space
public final class Paketregeln { ... }       // Positivlisten: Inhaltstypen, Verweistypen je Quellteil, Namensräume,
                                             // technische Formen (D-24 c); Regel und Teilart je Inhaltstyp
public final class Officepaket { static Officepaket laden(byte[] b, Dateiformat f) throws DateiAbgelehnt;
    byte[] schreiben(Map<Integer, List<Ersetzung>> jeEinheit) throws DateiAbgelehnt; }
public record Segment(int teil, int ordinal, boolean attribut) { }
public record Einheit(List<Segment> segmente, ...) { }                           // Text, Trennstellen, Offsets
final class WordAuszug { ... }    // Einheiten, Felder, Hyperlink-Ziele, verbotene Elemente, Resttexte (docx)
final class ExcelAuszug { ... }   // Zeichenfolgen, Inline, Text-Ergebnisse, Formeln, Ausgeblendetes, Resttexte (xlsx)
```

### 5.4 Paket `de.skillshield.io.export`

```java
public record Ersetzung(int start, int ende, String neu) { }                     // toString ohne neu
public final class Ersetzungsplan {
    public static List<Ersetzung> ausAuswahl(String text, List<Finding> angewaehlt, PlaceholderMapping z,
        String bereich3) throws DateiAbgelehnt;                                   // D-22, Pflichtprobe
    public static List<Ersetzung> ausPlatzhaltern(String einheit, PlaceholderMapping z); }  // Rückweg, AK-61
public final class Restsuche {
    public static int sperrendeFunde(List<String> resttexte, Function<String, List<Finding>> scanner,
        Set<String> abgewaehlteWerte); }                                          // D-24, AK-34
```

### 5.5 `skillshield-ui`

- `logik/Dateibedienung` (neu): hält `Dateiquelle`, `GeladeneDatei`, die Scanfunktion des letzten Scans und die Quelle
  der Rückübersetzung; Abläufe Öffnen, Speichern, Zurückübersetzen mit Rückfragen; Bedienzustand der drei Funktionen.
  `toString` nur Zustand und Zahlen.
- `logik/DateiAuftrag` (neu): Momentaufnahme für die Hintergrundarbeit (Laden, Speichern, Zurückübersetzen), wie
  `ScanAuftrag`.
- `logik/Sitzung` (geändert): Feld `Dateibedienung`; `scanfunktion()` mit Umschlag D-19 im Office-Modus;
  `EINGABE_BEARBEITEN` gesperrt im Dateimodus; `markierungHinzufuegen` lehnt über Einheitsgrenzen ab (M-15);
  `nichtErsetzbar(int zeile)`; `verwerfeAlles()` verwirft den Dateimodus; `zuordnungEinfrieren()` nach dem Speichern
  (D-25); Zugriff auf angewählte Funde und Zuordnung für den Ersetzungsplan.
- `logik/Funktion` (+ `DATEI_OEFFNEN`, `DATEI_SPEICHERN`, `DATEI_ZURUECKUEBERSETZEN`), `logik/Rueckfrage`
  (+ `EINGABE_ERSETZEN`, `OHNE_ERSETZUNG_SPEICHERN`, `ZIEL_ERSETZEN`, `KLARTEXT_SPEICHERN`, `CSV_AUFBAU`),
  `logik/Dialoge` (+ `default Optional<String> dateiZumOeffnen()`, `default Optional<String>
  dateiZumSpeichern(String vorschlag, Dateiformat f)`, Vorgabe leer), `logik/Texte` (M-1 bis M-18, Bericht, Status,
  Hinweis, Beschriftungen, Sperrgründe).
- `swing/DateiAuswahl` (neu, D-29), `swing/DateiStarter` (neu, `SwingWorker` wie `ScanStarter`), `swing/SwingDialoge`
  (implementiert die neuen Dialoge), `swing/HauptPanel`, `EingabeBereich`, `KiTextBereich`, `AntwortBereich`,
  `Tastatur` (Kürzel D-28), `FundTabellenModell` (Zusatz „nicht ersetzbar“ in der Typspalte, AK-38).

### 5.6 Wiederverwendung

`Finding`, `Pseudonymizer` (über `Sitzung`), `PlaceholderMapping`, `PlaceholderSyntax.tokenize`/`format`,
`Reidentifier`, `UnresolvedPlaceholder`, `TextScanner`/`ProfilScanner` (nur über die Scanfunktion der Sitzung),
`Sitzung.MAX_ZEICHEN`, `Leerraum.istLeer` (M-3 für „nur Leerraum“), `ManuellerFund`, `Rueckuebersetzung` (Liste
„Nicht zurückübersetzt“), `Hinweistext`, `Bausteine`, `Tastatur`, `Kontext.sicher`, `ScanStarter`-Muster, `Dialoge`-
Muster mit `default`, das Muster von `TresorSchreibstelle` (Stör-Haken, `CREATE_NEW`, `ATOMIC_MOVE`; die Klasse selbst
wird nicht benutzt), `TresorDateiArt`-Regel als Kopie der zwei Zeilen in der neuen Lesestelle (die Nutzerregel von
`TresorDateiArt` bleibt wortgleich). In Tests: `ProfilDatei` (Beispielprofil), `ZweiteJvm`, `SitzungsProbe`-Muster.

## 6. Sicherheitskonzept

### 6.1 Feste Grenzen (Konstanten, je ein Test an der Grenze und an Grenze + 1)

| Konstante | Wert | Ort | Meldung |
|---|---|---|---|
| `MAX_TEXTDATEI` | 4 194 304 Byte | `Dateien` | M-4 (vor dem Dekodieren) |
| `MAX_OFFICEDATEI` | 10 485 760 Byte | `Dateien` | M-4 |
| `MAX_ZEICHEN` | 1 000 000 (Text inkl. Trenner `\n`) | `Dateien`, Test: gleich `Sitzung.MAX_ZEICHEN` | M-5 |
| `MAX_EINTRAEGE` | 300 | `ZipLeser` | M-10 |
| `MAX_ENTPACKT_EINTRAG` | 16 777 216 Byte | `ZipLeser` | M-10 |
| `MAX_ENTPACKT_GESAMT` | 33 554 432 Byte | `ZipLeser` | M-10 |
| `MAX_EINHEITEN` | 100 000 nicht leere | `Officepaket` | M-10 |
| `MAX_TIEFE` | 100 | `XmlLeser` | M-12 |

Gelesen werden höchstens Grenze + 1 Byte; entpackt je Eintrag höchstens Grenze + 1 Byte, gezählt am Ausgang des
`Inflater`, nie nach Kopfangaben.

### 6.2 Feste Prüfreihenfolge (der erste Fehler gewinnt; Tests verwenden Dateien mit genau einem Fehler)

Alle Formate: (1) Endung M-1, (2) Name/Pfad/Dateiart M-2, Größe M-4, begrenztes Lesen, Nachprüfung M-2, (3) 0 Byte M-3.
Text: (4) UTF-16/32-Kennung, NUL-Byte, Anfang `%PDF-` oder `PK\3\4` M-6, (5) streng UTF-8 (mit Kennung: muss gültig
sein, sonst M-6), sonst Windows-1252 außer bei 0x81, 0x8D, 0x8F, 0x90, 0x9D (M-6), (6) > 1 000 000 Zeichen M-5,
(7) nur Leerraum M-3 (in `ui` mit `Leerraum.istLeer`).
Office: (4) Anfang `D0 CF 11 E0 A1 B1 1A E1` M-8, kein `PK\3\4` M-7, (5) Archivaufbau M-11/M-10/M-8/M-7 (OF-1 a),
(6) Entpacken M-10/M-7, (7) `[Content_Types].xml` fehlt M-7, Hauptteil fehlt oder falscher Typ M-7, makrofähig M-9,
Vorlage M-7, Word-Inhalt in `.xlsx` und umgekehrt M-7, (8) jeder Teil: Inhaltstyp auf der Liste, sonst M-9 (VBA,
ActiveX) bzw. M-13 mit Teilart, (9) jeder XML-Teil: M-12, Namensraum M-13, (10) Verweise: Typ je Quellteil zulässig,
Ziel ein vorhandener zugelassener Teil, extern nur Hyperlink, sonst M-13 „externe Verweise“ bzw. Teilart, (11) Inhalt:
verbotene Elemente M-13 (Änderungen, Kommentaranker, Zeichnungen und Objekte, `w:altChunk`, `w:subDoc`,
`w:customXml`, `w:control`), Formeln M-13 „Formeln“ mit Zahl, (12) Einheiten M-10, Zeichen M-5, keine nicht leere
Einheit M-3.

### 6.3 Positivliste der Teile (Javadoc `Paketregeln`, Anleitung)

| Teilart | docx | xlsx | Regel |
|---|---|---|---|
| Hauptteil | `document.main+xml` | `sheet.main+xml` | durchsucht und ersetzt |
| Text | Kopf-, Fußzeilen, Fuß-, Endnoten | Blätter, `sharedStrings` | durchsucht und ersetzt |
| Format | `styles`, `stylesWithEffects`, `settings`, `webSettings`, `fontTable`, `numbering`, `theme` | `styles`, `theme` | byte-gleich übernommen, Restsuche |
| Hülle | `[Content_Types].xml`, `.rels` | ebenso | übernommen (Hyperlink-Ziele ersetzt), Restsuche |
| Eigenschaften | `core`, `app`, `custom` | ebenso | geleert (feste leere Wurzel) |
| Kommentare, Personen | `comments*`, `people` | `comments`, `threadedComments`, `persons` | M-13 Kommentare |
| Bilder | `image/*`, Miniaturansicht | ebenso | M-13 Bilder |
| Diagramme, Objekte | `chart`, `diagram*`, `embeddings`, `vml`, `drawing` | ebenso | M-13 Diagramme oder Objekte |
| Makros | `vbaProject`, `activeX`, `macroEnabled` | ebenso | M-9 |
| Extern | `externalLink`, externe Verweise außer Hyperlink | ebenso | M-13 externe Verweise |
| Formeln | — | `calcChain`, `f` in Zellen | M-13 Formeln |
| Sonstiges | `customXml`, `glossary`, eingebettete Schriften, alles andere | `table`, `pivot*`, `connections`, `printerSettings`, `customXml`, alles andere | M-13 sonstiges |

Es gibt keinen zugelassenen Binärteil; jeder zugelassene Teil ist XML und wird ganz gelesen (D-24).

### 6.4 Weitere Punkte

- **Original:** nur `READ`, nie zum Schreiben geöffnet; Ziel ist nie eine Quelle der Sitzung (D-26).
- **Kein Klartext außerhalb des Arbeitsspeichers:** kein Entpacken auf die Platte, kein Temp-Ordner, keine Sicherung,
  kein Protokoll. Einzige Zwischendatei: beim Ersetzen, im Zielordner (G-12).
- **Meldungen, Ausnahmen, `toString`:** D-27; `Dateiquelle`, `Ziel`, `GeladeneDatei`, `Ausgabe`, `Rueckgabe`,
  `Ersetzung`, `Dateibedienung`, `DateiAuftrag` nennen nur Format und Zahlen. Fenstertitel bleibt „SkillShield“; nur das
  Anzeigefeld zeigt den Dateinamen (D-11).
- **Auswahldialog:** schreibgeschützt (D-29); er liest Ordnerinhalte (Namen), keine Dateiinhalte. Windows kann
  Dateinamen merken (G-4).
- **Speicher (S-6):** Quellbytes, entpackte Teile und Ausgabebytes leben bis zum Verwerfen in `GeladeneDatei` bzw. nur
  während des Speicherns; nach Zurücksetzen, neuem Laden und Beenden hält der Zustand keinen Verweis mehr (AK-6).
- **Rückübersetzung:** fester Hinweis vor dem Speichern (Rückfrage, Vorgabe „Abbrechen“); M-18 bei Zeichen, die in
  Windows-1252 nicht kodierbar sind, die XML 1.0 verbietet, oder bei `\r`, `\n`, `\t`, `\u000B` in einem einzusetzenden
  Wert einer Office-Datei.
- **Laufzeit:** kein regulärer Ausdruck im neuen Produktcode (Wächter); alle Schritte linear in der Eingabe.

## 7. Wächter (erweitert, nie gelockert)

- **`LeseStellenTest` (io):** zwei neue Konstanten `ANWENDER_LESESTELLE`, `ANWENDER_SCHREIBSTELLE`. Der Haupttest
  überspringt die neue Lesestelle (eigener, engerer Test, wie bei `TresorLesestelle`); die neue Schreibstelle bekommt
  ihre eigene freie Menge `{"Files.", "FileChannel", "java.nio.file", "Path.of"}`. Der Schreibtest bekommt die zweite
  Ausnahme (Regel „genau eine Schreibstelle je Zweck“); der Netztest den Fall der Schreibstelle (`FileChannel`-Import).
  Neue Tests: Lesestelle nur `readAttributes` (zweimal: vor und nach dem Lesen) und `newInputStream` (einmal) mit
  `READ`, `NOFOLLOW_LINKS`, `readNBytes(`, genaue Importliste; Schreibstelle nur `readAttributes`, `isSameFile`,
  `move` mit `ATOMIC_MOVE`, `deleteIfExists`, `FileChannel.open` mit `CREATE_NEW`, `WRITE`, `NOFOLLOW_LINKS`, kein
  `newInputStream`, kein `newDirectoryStream`, kein `REPLACE_EXISTING`, genau ein `new SecureRandom()`, genaue
  Importliste; beide werden nur aus `Dateien.java` benutzt (eigene Karte `ANWENDER_NUTZER`; `ERLAUBTE_NUTZER` bleibt
  wortgleich); `mitStoerung` nur an seiner Definition. Alle Regeln und Selbsttests für `ProfilDatei`, `TresorLesestelle`,
  `TresorSchreibstelle`, `TresorAblage`, `TresorDateiArt` bleiben wortgleich.
- **`DateiWaechterTest` (io, neu):** `XMLInputFactory` nur in `XmlLeser.java`, dort genau `newDefaultFactory()` und
  jede Einstellung aus OF-1 e; in allen Quellen von io verboten: `newFactory(`, `newInstance(`,
  `DocumentBuilderFactory`, `SAXParserFactory`, `TransformerFactory`, `SchemaFactory`, `XPath`, `XInclude`,
  `ZipFile`, `ZipInputStream`, `ZipOutputStream`, `JarFile`; `java.util.zip` und `javax.xml` nur im Paket `office`;
  in den neuen Klassen kein `java.util.regex`, `.matches(`, `.split(`, `replaceAll(`; Selbsttests.
- **`DateiauswahlWaechterTest` (ui, neu):** `JFileChooser`, `getSelectedFile`, `FileChooser.readOnly`,
  `BasicFileChooserUI` nur in `DateiAuswahl.java`, dort mit genauen Zahlen; `FileDialog`, `FileSystemView`,
  `TransferHandler.TransferSupport`-Dateiimport, `javaFileListFlavor`, `java.util.zip`, `javax.xml`,
  `de.skillshield.io.office`, `de.skillshield.io.text`, `de.skillshield.io.export` in keiner Quelle von ui und app
  (app: gleicher Test als Kopie im app-Modul oder gemeinsamer Lauf über beide Quellbäume). `QuelltextWaechterTest` in ui
  und app bleibt **unverändert** (keine Ausnahme nötig, beide Stellen liegen in io).
- **`ArchitekturRegelnTest`:** unverändert; der Kern bleibt ohne ZIP und XML (die bestehende JDK-Positivliste deckt das).
- **`SpurenfreiheitIT` / `ZweiteJvm` (app):** neuer Lauf `DateiProbe` in der zweiten JVM (Heim, Temp, Arbeitsordner wie
  bisher, dazu Quell- und Zielordner im Wegwerfbereich): Laden, Scan, Speichern, Abbruch, Fehler und Rückübersetzung
  für alle Formate mit Marken in Inhalt, Datei- und Ordnernamen. Erwartet: Standardströme leer, keine Marke, als neue
  Dateien nur die Zieldateien. `ZweiteJvm` bekommt eine zusätzliche Methode für eine Liste erlaubter, vom Test selbst
  angelegter Dateien; `spuren()` bleibt unverändert.

## 8. Testkonzept

- **Testdaten im Test erzeugt, keine Binärressourcen.** Office-Dateien baut `OoxmlBaukasten` (io-Testbaum, JDK
  `ZipOutputStream` und handgeschriebenes XML nach ECMA-376: Absätze, Läufe mit Formatierung, Tabellen, Kopf-/Fußzeilen
  erste/gerade/ungerade, Fuß-/Endnoten, Felder, Hyperlinks, Inhaltssteuerelemente, Lesezeichen, Stile und Design in
  realistischem Umfang, Blätter, ausgeblendete Blätter/Zeilen/Spalten, definierte Namen, Datenprüfung, Druckkopfzeilen).
  `BoeseArchive` baut Archive byteweise (Bombe mit kleiner Kopfangabe, viele Einträge, ZIP im ZIP, Zip-Slip-Namen,
  Doppelnamen auch in anderer Schreibweise, unstimmiges Verzeichnis, Daten hinter dem Ende, Verschlüsselungsbit,
  AES-Feld, ZIP64, abgeschnitten, alte Binärkennung). Begründung: lesbar, reproduzierbar, ohne Eigenschaften echter
  Rechner, wächterkonform. Weil `io` kein Test-JAR hat und keine `pom.xml` geändert wird, haben `ui` und `app` je eine
  kleine Kopie `Minidokument` (Absätze bzw. Zellen aus Strings); ein Test vergleicht die Kopien zeilenweise. Korpora
  und Referenz-Ticket liest `io` über relative Pfade aus dem Kern-Testbaum (wie `KorpusZahlenTest`).
- **Selbstprüfung der Bausteine:** Jede erzeugte Datei wird mit JDK `ZipFile` und DOM (Test-Code) gelesen; jede Marke
  steht nachweislich an ihrer Stelle, bevor ein Lecktest sie sucht (AK-35).
- **Prüfstand vor der Logik (T-1, danach eingefroren, SHA-256 über die erzeugten Bytes):** Lecktest-Stellenliste (≥ 40,
  je Stelle Baufunktion und erwartetes Ergebnis „abgelehnt mit Grund“ oder „ersetzt“ oder „M-14“), Office-Fehlalarm-
  Korpus (20 `.docx`, 20 `.xlsx` ohne schützenswerte Werte), Zufallsdateien (100 je Format, Startzahl `20261211L`),
  Textdateien-Matrix (Zeichensatz × Kennung × Zeilenende × letzter Umbruch), Grenzfälle D-5. **Ein Treffer im Prüfstand
  ändert das Produkt, nie den Prüfstand.**
- **Vergleich alt gegen neu (AK-77):** T-1 friert Fundlisten (Typ, Bereich, Konfidenz, Quelle; nie Wert) und Zahlen für
  das Referenz-Ticket (ohne Profil, Beispielprofil, gemerktes `ArvisPro`) und alle Korpora als Siegel ein; T-7 prüft
  Gleichheit. `KernQuellenSiegelTest` bleibt grün ohne Nachtrag.
- **Fundgleichheit (AK-78 bis AK-80):** Textdateien (UTF-8 mit/ohne Kennung, Windows-1252 wo darstellbar, LF und CRLF):
  Funde über den Dateiweg gleich denen von `Sitzung.scanAnfordern` mit demselben String. Office: Funde je Einheit gleich
  dem Einzelscan des Satzes. T-1 misst zusätzlich nur zur Information, ob die Korpora mit CRLF andere Funde liefern als
  mit LF (Eigenschaft des Bestands, nicht dieses Features).
- **Roundtrip:** Textformate byte-gleich; Office Einheitentexte gleich, XML baumgleich bis auf G-5, G-7, `xml:space`.
- **Böswillige Dateien:** AK-22 bis AK-29 je eigene Datei; XXE mit externer Entität auf eine Datei im `@TempDir`, deren
  Inhalt in keiner Meldung, Ausgabe und keinem Zustand steht; Makros; Passwortschutz (alte Binärkennung).
- **Laufzeit:** Verhältnis zu einem Referenzlauf auf demselben Rechner (AK-81), verlangsamter Leser lässt die Prüfung
  scheitern; ZIP-Bombe bricht in ≤ 5 s ab; absolute Zeiten im Bericht. `LaufzeitUnterLastTest` bleibt unberührt.
- **Nur am Bildschirm ([U], ohne Bildschirmlauf „nicht geprüft“):** AK-8 (Dialog, Esc), AK-10 (Neuzeichnen, Anzeige der
  Statusleiste während der Arbeit), AK-73 (Darstellung; Kollisionsfreiheit und Tab-Reihenfolge laufen ohne Bildschirm),
  AK-74 (Darstellung; Breitenmessung ohne Bildschirm). Ein Bildschirmlauf ist nicht eingeplant; die Hauptsitzung kann
  ihn mit Ja des Nutzers wie in `einsatzreife` 1.4 nachholen. **Nur mit Word/Excel ([Office]):** AK-58, sonst „nicht
  geprüft (kein Office)“. Symbolische Links: wo das System sie ohne Administratorrechte nicht zulässt, mit Zahl
  „nicht geprüft“ (wie `einsatzreife` AK-38); Kurznamen nur, wo der Datenträger sie führt.
- **Alle Tests** schreiben nur in `@TempDir` oder `target`, nie in den Benutzerbereich oder den echten Temp-Ordner.

## 9. Bestandstests, die sich zwangsläufig ändern

Kein Test entfällt, keiner wird schwächer; jede alte Erwartung bleibt als Teil der neuen.

1. `LeseStellenTest` (T-2): Kap. 7; Tresor- und Profilregeln wortgleich.
2. `ZweiteJvm` (T-3): neue Methode, bestehende unverändert. `SpurenfreiheitIT` (T-3, T-7): neue Tests.
3. Tests mit vollständiger Tab-Reihenfolge, Alt-Kürzel-Liste oder Tastenkürzel-Liste (V: `TastaturTest`,
   Fokus-/Reihenfolgetests) (T-3): drei Einträge ergänzt, alte Reihenfolge als Teilfolge unverändert.
4. Tests, die alle Werte von `Funktion` oder `Rueckfrage` mit Text/Sperrgrund aufzählen (V) (T-3): neue Werte ergänzt.
5. Layouttests der Mindestgröße 900 × 640 (V) (T-3): bleiben unverändert; passt das Layout nicht, ändert sich das
   Layout, nicht der Test.
6. `ErsteSchritteTest.GRENZEN` Punkt 7 (T-8): statt „Dateien (Word, Excel, PDF)“ die Stichworte „PDF“, „Screenshots“,
   „Anleitung-Dateien.txt“; ggf. die Liste der Anleitungen im Abschnitt Fragen um „Anleitung-Dateien.txt“ ergänzt.
7. `DokumenteWiderspruchsfreiTest` (T-8): „genau eine Schreibstelle“ → „zwei Schreibstellen“ (Tresordatei und vom
   Anwender gewählte Ausgabedatei), „genau diese neun Dateien“ → „zehn“, „Dateien und Screenshots“ → „PDF und
   Screenshots“; die alten Aussagen kommen in `alteAussagen`.
8. `PaketInhaltIT` (T-8): `POSITIVLISTE` und `QUELLEN` je ein Eintrag, Zählungen 9 → 10 und 5 → 6.
   `PaketBauSchritt` (T-8): ein Eintrag in `ANLEITUNGEN`, Javadoc „zehn Dateien“.

**Regel für unerwartete Fälle:** Schlägt ein anderer Bestandstest an, prüft der engineer, ob die Ursache allein ein
**hinzugefügtes** Element ist (neuer Knopf, neue Funktion, neuer Text, neue Datei) und jede alte Erwartung als Teil der
neuen erhalten bleibt. Ja: Erwartung ergänzen, Kommentar `Erweitert durch datei-import-stufe1 T-n`, einzeln im
Bericht. Nein (veränderter Fund, veränderter bestehender Text, geänderte bisherige Reihenfolge, gelockerter Wächter,
verändertes Verhalten ohne Datei): **anhalten** und der Hauptsitzung melden. `LaufzeitUnterLastTest`,
`KernQuellenSiegelTest` und `TextaktionenTest.ablegenNimmtNurTextAn` werden nie geändert.

## 10. Neue Abhängigkeiten

Keine. Keine Bibliothek, kein Plugin, keine Änderung an einer `pom.xml`. Nur JDK 21: `java.nio.file`,
`java.nio.channels.FileChannel` (nur Schreibstelle), `java.util.zip.Inflater`/`Deflater`/`CRC32`, `javax.xml.stream`,
`javax.swing.JFileChooser`.

## 11. Tasks

Nach jedem Task: `mvn verify` grün (außer der angenommenen Ausnahme `LaufzeitUnterLastTest`), Testzahlen je Modul im
Bericht, jede Bestandstest-Änderung einzeln begründet, `bekannteGrenze…`-Tests für die im Task berührten Grenzen.

### T-1: Stand einfrieren, vorab messen, Prüfstand bauen (kein Produktcode)

- **Dateien:** io-Testbaum: `DateiStandSiegelTest` (Fundlisten-Siegel, AK-77), `DateiVorabMessungTest`,
  `office/OoxmlBaukasten`, `office/BoeseArchive`, `office/LeckStellen`, `office/OfficeFehlalarmKorpus`,
  `Zufallsdateien`, `Textdateien`, `DateiPruefstandSiegelTest`, `BausteinSelbstpruefungTest`; ui-Testbaum:
  `DateiSwingMessungTest`; app-Testbaum: `DateiFlatLafMessungTest`; `docs/features/datei-import-stufe1/messung-t1.txt`.
- **Inhalt:** Siegel nach Kap. 8; Messungen V-1 (Swing und `\r`), V-2 (Mehraufwand Einzelscan, OF-5), V-3 (StAX-Verhalten
  bei DOCTYPE, ENTITY, externer Entität mit den Einstellungen aus OF-1 e), V-4 (`JFileChooser` ohne Bildschirm baubar,
  `FileChooser.readOnly` entfernt „Neuer Ordner“, `setFileName` wirkt, unter FlatLaf), V-5 (nur Lesen: Doku des JDK
  zu `FileDialog`), V-6 (Links ohne Administratorrechte anlegbar), V-7 (Speicher: Startskript und Standard-Heap gegen
  32 MiB entpackt plus Modell), OF-10 (Größen), CRLF/LF-Information; Prüfstand nach Kap. 8 mit Selbstprüfung.
- **Abnahme:** `git diff` ohne `src/main`; Siegel stehen; Bausteine selbstgeprüft (jede Marke an ihrer Stelle, jede
  Datei mit JDK lesbar, böse Dateien tragen genau ihren einen Fehler); `messung-t1.txt` beantwortet V-1 bis V-7 und
  OF-10. Weicht V-1 ab: Ausweichweg D-18 gilt (Bericht). V-2 > 4 oder V-3/V-4 widerlegt: Bericht an die Hauptsitzung
  vor T-2.
- **AK:** 72; vorbereitet: 23, 35, 62, 71, 77, 79, 80, 81.

### T-2: io – Lese- und Schreibstelle, Textformate, Meldungsgründe, Wächter

- **Dateien:** `Dateiformat`, `Ablehnung`, `Teilart`, `DateiAbgelehnt`, `Zeichensatz`, `Dateibericht`, `Dateiquelle`,
  `GeladeneDatei` (Textteil), `Ausgabe`, `Rueckgabe`, `Ziel`, `Dateien` (Textformate; `.docx`/`.xlsx` noch M-1,
  Zwischenstand per Test festgehalten), `AnwenderdateiLesestelle`, `AnwenderdateiSchreibstelle`, `Dateiname`,
  `text/Textdatei`, `export/Ersetzung` (nur Record); Tests: `DateiformatTest`, `DateinameTest`,
  `AnwenderdateiLesestelleTest`, `AnwenderdateiSchreibstelleTest`, `TextdateiTest`, `DateienTextTest`,
  `DateiGrenzenTextTest`, `LeseStellenTest` (Kap. 7), `DateiWaechterTest` (Grundregeln).
- **Abnahme:** Endungsliste AK-1 (Textendungen angenommen, alle genannten abgelehnt ohne Dateizugriff); AK-2 bis AK-3
  (1-GiB-Strom, Löschen/Verschieben direkt nach dem Laden unter Windows); Zeichensatzmatrix byte-gleich außerhalb
  ersetzter Stellen; AK-12 bis AK-16 einschließlich Fund in Zeile 4 einer CRLF-Datei; CSV-Felder und -Zeilen gleich;
  Schreibstelle: AK-48, AK-50, AK-52 bis AK-55 mit Stör-Haken (kein Recht, Ordner fehlt, Datenträger voll, Pfad zu lang,
  gesperrt, Ziel entsteht zwischen Prüfung und Schreiben), Original byte-, größen-, zeit- und attributgleich; keine
  Zwischendatei bleibt. Jede Ablehnung mit Marken in Name, Ordner und Inhalt: kein Marker im Ausnahmetext.
- **AK:** 1 (Textteil), 2, 3, 11–19 (io-Teil), 48 (io), 50, 52, 53, 54, 55, 65, 66 (io), 67, 68 (io-Teil), 72.

### T-3: ui – Dateimodus für Textformate (Öffnen, Speichern, Zurückübersetzen)

- **Dateien:** `Dateibedienung`, `DateiAuftrag`, `Sitzung`, `Funktion`, `Rueckfrage`, `Dialoge`, `Texte`,
  `DateiAuswahl`, `DateiStarter`, `SwingDialoge`, `HauptPanel`, `EingabeBereich`, `KiTextBereich`, `AntwortBereich`,
  `Tastatur`; Tests: `DateibedienungTest`, `SitzungDateiTest`, `DateiAblaufTest` (HauptPanel ohne Bildschirm),
  `DateiTastaturTest`, `DateiMeldungenTest` (M-1 bis M-18 mit Stichworten, Marken), `DateiFundgleichheitTest` (AK-78
  über Referenz-Ticket und Korpora), `DateiauswahlWaechterTest`, `Minidokument` (ui), Bestandstests Kap. 9 Nr. 3–5;
  app: `DateiProbe`, `SpurenfreiheitIT` (Textformate), `ZweiteJvm`.
- **Abnahme:** AK-4 bis AK-7, AK-10 (Hintergrund, ohne Darstellung), AK-49, AK-51, AK-59 bis AK-64, AK-70, AK-73
  (ohne Darstellung), AK-74 (Text, Breite), AK-75, AK-76 für Textformate; Roundtrip byte-gleich über die
  Textdateien-Matrix und die Zufallsdateien; AK-6 mit schwachem Verweis; Spurenprobe: nur Zieldateien, Ströme leer.
- **AK:** 4, 5, 6, 7 (Text), 8 ([U], Logik), 10, 17, 18 (Hinweis), 49, 51, 56 (Text), 57 (Text), 59, 60–64 (Text),
  66 (ui), 69 (Text), 70, 73, 74, 75, 76, 78.

### T-4: io – sichere ZIP- und XML-Grundlage, Positivliste, Eigenschaften

- **Dateien:** `office/ZipLeser`, `office/ZipSchreiber`, `office/XmlLeser`, `office/XmlSchreiber`,
  `office/Paketregeln`, `office/Officepaket` (Laden bis „Paket geprüft“, Eigenschaften leeren, Segment-Schreiben
  generisch), `office/Segment`, `office/Einheit`; Tests: `ZipLeserTest`, `ZipSchreiberTest`, `XmlLeserTest`
  (XXE, Milliarden-Lach, Tiefe, Kodierung, Parsertext nie in Meldung), `XmlSchreiberTest` (Baumgleichheit über alle
  Prüfstand-Teile), `PaketregelnTest`, `OfficepaketTest`, `DateiWaechterTest` (XML-Regeln). `.docx`/`.xlsx` bleiben an
  der Fassade M-1.
- **Abnahme:** AK-20 bis AK-27 mit je eigener Datei, Grenzen je an der Grenze und Grenze + 1, Bombe ≤ 5 s und Zähler
  ≤ Grenze + 1; Zip-Slip legt nichts außerhalb an; AK-28/AK-29 auf Teil- und Verweisebene (unbekannter Teil:
  „sonstiges“, Meldung ohne Teilname); AK-31 (Marken in allen Eigenschaften, roh/entpackt, UTF-8/UTF-16); AK-32
  (Hülle, zweimal gleich); AK-33 generisch (unveränderte Teile Prüfsumme gleich, Serialisierer baumgleich).
- **AK:** 20–27, 28 (Teile), 29, 31, 32, 33 (generisch), 65 (ZIP/XML-Ort), 67 (XML), 68 (Office-Gründe).

### T-5: `.docx` vollständig, mit Einheitenmodus der Oberfläche

- **Dateien:** `office/WordAuszug`, `export/Ersetzungsplan`, `export/Restsuche`, `GeladeneDatei` (Office-Teil),
  `Dateien` (DOCX frei); ui: `Sitzung` (D-19, M-15, `nichtErsetzbar`), `Dateibedienung` (Restsuche, M-14, M-15,
  Bericht), `FundTabellenModell`; Tests: `WordAuszugTest`, `WordAbgelehntTest` (AK-41, je Zeile D-7), `WordRestsucheTest`
  (AK-34 docx), `WordLaeufeTest` (AK-39, AK-40), `ErsetzungsplanTest` (Literalschutz, Pflichtprobe),
  `WordRoundtripTest`, `WordGegenprobeTest` (AK-57 mit JDK `ZipFile` und DOM), ui `SitzungOfficeTest`.
- **Abnahme:** AK-37 bis AK-41; AK-30, AK-34, AK-36 für Word; Felder und Seitenzahl in Fußzeile zulässig; Platzhalter
  über drei Läufe; Rückübersetzung mit Platzhalter über mehrere Läufe; Roundtrip über die 100 Zufalls-`.docx`; die
  Word-Stellen der Lecktest-Liste.
- **AK:** 1 (docx), 7 (Office), 28 (docx), 30, 33 (docx), 34, 36, 37–41, 49, 57, 60–63 (docx).

### T-6: `.xlsx` vollständig

- **Dateien:** `office/ExcelAuszug`, `Dateien` (XLSX frei), `Texte` (Bericht xlsx); Tests: `ExcelAuszugTest`,
  `ExcelAbgelehntTest` (AK-47), `ExcelFormelnTest` (AK-44, auch ausgeblendet, gemeinsame und Matrixformeln, Zahl),
  `ExcelAusgeblendetTest` (AK-45), `ExcelVerweiseTest` (AK-46), `ExcelRestsucheTest`, `ExcelRoundtripTest`.
- **Abnahme:** AK-42 bis AK-47; AK-30, AK-34 für Excel; AK-7 (ausgeblendete Blätter, Zeilen, Spalten, Satz zu
  Zahlenzellen); Roundtrip über die 100 Zufalls-`.xlsx`; Excel-Stellen der Lecktest-Liste.
- **AK:** 1 (xlsx), 7 (xlsx), 28 (xlsx), 30, 33 (xlsx), 34, 42–47, 57, 60–63 (xlsx).

### T-7: Gesamtabnahme – Lecktest, Fehlalarme, Roundtrip, Referenz-Ticket, Laufzeit, Spuren

- **Dateien:** io: `LecktestGesamtTest` (AK-35, ≥ 40 Stellen), `OfficeFehlalarmTest` (AK-71), `NegativkorpusOfficeTest`
  (AK-79), `RoundtripGesamtTest` (AK-62), `ReferenzTicketDateienTest` (AK-80, sechs Formate, ohne Profil und mit
  Beispielprofil, Pflichtliste aus `einsatzreife` AK-26, Handmarkierungen im Test), `DateiLaufzeitTest` (AK-81),
  `DateiStandSiegelTest` (Vergleich); ui: `DateiMeldungenTest` (vollständige Matrix AK-68); app: `DateiProbe`,
  `SpurenfreiheitIT` (Office, AK-56, AK-69); ggf. Tabelle D-24 c mit Formregel.
- **Abnahme:** Lecktest: jede Stelle „abgelehnt“ oder Marke nirgends (entpackt und roh, UTF-8 und UTF-16);
  Fehlalarm-Korpus 0 Funde, 0 Restsuch-Ablehnungen, Ausgabe gleich bis auf Eigenschaften; Negativkorpora je Satz gleiche
  Fundzahl; Muss-stehen-bleiben-Liste unverändert in allen sechs Formaten; Siegel AK-77 gleich (Zahlen vorher/nachher je
  Korpus im Bericht); Laufzeit ≤ 3-fach (Text) bzw. ≤ 5-fach (Office), absolute Zeiten im Bericht.
- **AK:** 35, 56, 62, 68, 69, 71, 77, 79, 80, 81.

### T-8: Dokumente und Abschluss

- **Dateien:** `docs/betrieb/dateien-anleitung.md` (neu), `docs/betrieb/erste-schritte.md`, `README.md`,
  `PaketBauSchritt`, `PaketInhaltIT`, `ErsteSchritteTest`, `DokumenteWiderspruchsfreiTest`, app `DateiAnleitungTest`
  (jedes Beispiel belegt, Fachwortliste aus `einsatzreife` AK-40), `DateiGrenzenVollstaendigTest` (zu jeder Grenze G-1
  bis G-26 ein `bekannteGrenze…`-Test), Javadoc der neuen Klassen (D-n, G-n), Bericht mit Liste „nicht geprüft“.
- **Abnahme:** Anleitung nach AK-82 (fünf Schritte, Formate, Ablehnungen mit Weg, Grenzen G-1 bis G-26, „Zuletzt
  verwendet“), „Erste Schritte“ ≤ 900 Wörter (Zahl im Bericht); Paket enthält zusätzlich genau `Anleitung-Dateien.txt`,
  byte-gleich; README nennt zwei Schreibstellen, Formate, Grenzen; voller Lauf mit Testzahlen; AK-58, AK-8 und die
  übrigen [U]-Teile als „nicht geprüft“, AK-9 als gestrichen.
- **AK:** 58 ([Office], nicht geprüft ohne Office), 82, 83, 84, 85.

## 12. Zuordnung AK → Task

| AK | Task | AK | Task | AK | Task | AK | Task |
|---|---|---|---|---|---|---|---|
| 1 | T-2, T-5, T-6 | 23 | T-4 (T-1) | 45 | T-6 | 67 | T-2, T-4, T-8 |
| 2 | T-2 (Ablegen entfällt) | 24 | T-4 | 46 | T-6 | 68 | T-2, T-4, T-7 |
| 3 | T-2 | 25 | T-4 | 47 | T-6 | 69 | T-3, T-7 |
| 4 | T-3 | 26 | T-4 | 48 | T-2, T-3 | 70 | T-3 |
| 5 | T-3 | 27 | T-4 | 49 | T-3, T-5 | 71 | T-7 (T-1) |
| 6 | T-3 | 28 | T-4, T-5, T-6 | 50 | T-2 | 72 | T-1 bis T-8 |
| 7 | T-3, T-5, T-6 | 29 | T-4 | 51 | T-3 | 73 | T-3 [U] |
| 8 | T-3 [U] | 30 | T-5, T-6 | 52 | T-2 | 74 | T-3 [U] |
| 9 | **gestrichen** (D-16.1, G-23) | 31 | T-4 | 53 | T-2 | 75 | T-3 |
| 10 | T-3 [U] | 32 | T-4 | 54 | T-2 | 76 | T-3 |
| 11 | T-2, T-3 | 33 | T-4, T-5, T-6 | 55 | T-2 | 77 | T-1, T-7 |
| 12 | T-2 | 34 | T-5, T-6 (Alt-Text: M-13) | 56 | T-3, T-7 | 78 | T-3 |
| 13 | T-2 | 35 | T-7 (T-1) | 57 | T-3, T-5, T-6 | 79 | T-7 |
| 14 | T-2 | 36 | T-5 | 58 | T-8 [Office] | 80 | T-7 |
| 15 | T-2 | 37 | T-5 | 59 | T-3 | 81 | T-7 (T-1) |
| 16 | T-2 | 38 | T-5 | 60 | T-3, T-5, T-6 | 82 | T-8 |
| 17 | T-2, T-3 | 39 | T-5 | 61 | T-3, T-5, T-6 | 83 | T-8 |
| 18 | T-2, T-3 | 40 | T-5 | 62 | T-3, T-5, T-6, T-7 | 84 | T-8 (je Task) |
| 19 | T-2 | 41 | T-5 | 63 | T-3, T-5, T-6 | 85 | jeder Task, T-8 |
| 20 | T-4 | 42 | T-6 | 64 | T-3 | | |
| 21 | T-4 | 43 | T-6 | 65 | T-2, T-4 | | |
| 22 | T-4 | 44 | T-6 | 66 | T-2, T-3, T-7 | | |

## 13. Neue bekannte Grenzen (je ein Test `bekannteGrenze…`)

- **G-19** Textfelder, Formen (mit Alt-Text) und SmartArt führen zur Ablehnung (M-13 „Diagramme oder Objekte“).
- **G-20** Ein Zeilenumbruch innerhalb eines Absatzes oder einer Zelle gilt beim Scan als Leerraum, nicht als
  Zeilenende; ein Fund darüber ist nicht ersetzbar.
- **G-21** Abgelehnt werden auch: XML-Teile in anderer Kodierung als UTF-8, Teilnamen mit Nicht-ASCII-Zeichen, ZIP64,
  Verzeichniseinträge im Archiv.
- **G-22** Excel-Maskierungen der Form `_x000D_` werden nicht aufgelöst; der Scanner sieht sie als Text.
- **G-23** Kein Ziehen und Ablegen von Dateien.
- **G-24** Nur Namensräume der festen Herstellerpräfixe; andere führen zur Ablehnung („sonstiges“).
- **G-25** Ein ersetzter Hyperlink-Ziel ist danach keine gültige Adresse mehr; der Link führt ins Leere, bis
  zurückübersetzt wird.
- **G-26** Eine Textdatei nur mit Wagenrücklauf als Zeilenende erscheint im Eingabefeld als eine Zeile (nur Anzeige).
- Präzisierung **G-7**: Auch das hinzugefügte `xml:space="preserve"` bleibt nach der Rückübersetzung stehen.

**Nachtrag T-8 (13.12.2026): G-27 bis G-51.** Sie entstanden in T-2 bis T-7 (die Nummern gelten nur in diesem Feature).
G-1 bis G-18 stehen in der Anforderung („Bekannte Grenzen“), G-19 bis G-26 oben und in der Anforderung (Nachtrag). Zu
jeder Grenze G-1 bis G-51 gibt es einen Test `bekannteGrenze…` oder einen benannten gleichwertigen Test; die Zuordnung
steht in `DateiGrenzenVollstaendigTest` (app).

- **G-27** (T-2) Eine harte Verknüpfung als Quelle wird wie eine normale Datei gelesen; AK-2 ist dafür nicht erfüllbar.
- **G-28** (T-2) Eine Windows-1252-Datei, die mit den Bytes FF FE beginnt, wird als UTF-16 abgelehnt (M-6).
- **G-29** (T-2) Das Schreibschutz-Attribut kennt nur Systeme mit DOS-Attributen; sonst entscheidet das Betriebssystem
  beim Verschieben.
- **G-30** (T-4) Ein Typeneintrag ohne Teil oder eine Standard-Endung, die kein Teil benutzt, ergibt M-7.
- **G-31** (T-4) Kommentare, Text und unbekannte Elemente in `[Content_Types].xml` und `.rels` ergeben M-7.
- **G-32** (T-4) Ein geänderter Teil wird neu serialisiert (Baum gleich, nicht byte-gleich).
- **G-33** (T-4) Unübliche Teilnamen, Verweis-Kennungen (`rId` plus höchstens sechs Ziffern), Endungen und Ziele werden
  abgelehnt; Restrisiko V-8: Die Ziffern einer Kennung sind kein Resttext.
- **G-34** (T-5) `mc:AlternateContent` in Word wird abgelehnt (Diagramme oder Objekte), auch ohne Zeichnung.
- **G-35** (T-5) Die Sperrliste der Feldnamen mit externer Quelle ist eine Liste von Namen; ein anderes Feld wird
  verarbeitet.
- **G-36** (T-5) Namen von Elementen und Attributen und unbekannte Namensraum-Adressen sind Resttext; ein Fund dort
  sperrt das Speichern.
- **G-37** (T-5, erweitert T-6, T-7) Grenzen der Restsuche: Wert als Wortteil, Wert unter 3 Zeichen, Teilwort unter 4
  Buchstaben, Umlaut ohne Punkte, Kurzformen wie `-ab`, Werte ohne Buchstabe oder Ziffer; ein angewählter Wert gleich
  einem Elementnamen sperrt das Speichern.
- **G-38** (T-5) Text außerhalb von `w:t` ist Rest und wird nie ersetzt.
- **G-39** (T-5) Ein Originalwert mit Tabulator oder Umbruch lässt sich in einer Office-Datei nicht zurücksetzen (M-18).
- **G-40** (T-6) Eingebaute Office-Namen an Standardstellen werden nicht als Teilwort gesucht.
- **G-41** (T-6) Druckzeile in Excel: Dem Fund hängt ein Formatcode an.
- **G-42** (T-6) Jede Formel lehnt die Datei ab (außer reinen Bezügen, Zahlen und wörtlichen Datenprüflisten).
- **G-43** (T-6) Zelltext mit Wagenrücklauf ist Rest und nicht ersetzbar.
- **G-44** (T-6) Zellgrenze 32.767 Zeichen: Ein Platzhalter darf sie nicht überschreiten (M-17).
- **G-45** (T-6) Positivliste der Kindelemente von `workbook` und `worksheet`.
- **G-46** (T-6) Unbekannte Elemente in Herstellernamensräumen werden geladen und nur durchsucht.
- **G-47** (T-7) Ein unbekanntes Kind in `mc:Choice` oder `mc:Fallback` und ein Element im leeren Namensraum lehnen die
  Datei ab.
- **G-48** (T-7) `securityDescriptor`, `fileSharing/@userName` und persönliche Ansicht lehnen die Datei ab (nicht
  abgelehnt: Ansichten ohne `personalView`, Kennungen im x14-Namensraum).
- **G-49** (T-7) `w:mailMerge` lehnt die Datei ab.
- **G-50** (T-7) Die Positivliste gilt nur in Tiefe 2 und einer `mc`-Ebene.
- **G-51** (T-7) Kennwort-Prüfwerte, `w:docVars` und `protectedRange/@name` bleiben durchsuchter Resttext.

## 14. Abweichungen

Von `Plan.md`:

- **A-1 (Kap. 4):** Apache POI entfällt in Stufe 1; Office mit JDK-Bordmitteln (ZIP selbst geprüft, `javax.xml.stream`).
- **A-2 (Kap. 11, Nachtrag 04.12.2026):** Zweite Schreibstelle (vom Anwender gewählte Ausgabedatei) und zweite
  Lesestelle (vom Anwender gewählte Datei); Regel „genau eine Schreibstelle je Zweck“. Die Zuordnung bleibt nur im
  Arbeitsspeicher (keine Änderung).
- **A-3 (Kap. 3, 14):** Export als Datei nur für `.txt`, `.md`, `.log`, `.csv`, `.docx`, `.xlsx`; PDF und Bilder folgen.

Von der Anforderung (alle nach D-1 bzw. als Präzisierung, beim Freigabe-Stopp sichtbar):

- **A-4:** AK-9 gestrichen; der Satz zum Ablegen in AK-2 entfällt mit (D-16.1).
- **A-5:** AK-83 „in dieser einen Zeile“: im Pakettest sind es vier Stellen für dieselbe Datei (OF-11).
- **A-6:** D-7 „Textfelder durchsucht“ wird zu „abgelehnt“; AK-34 Prüffall Alt-Text endet mit M-13 (D-16.2).
- **A-7:** AK-66 nennt `QuelltextWaechterTest` und `ArchitekturRegelnTest`: Dort ist keine Ausnahme nötig; die neuen
  Regeln stehen in neuen Wächtertests (Kap. 7), die bestehenden bleiben unverändert.

Anhängepunkte für PDF (Stufe 2) und Bilder (Stufe 3), ohne Vorrat: neuer Wert in `Dateiformat`, ein Zweig in
`Dateien.laden`/`pseudonymisiert`/`zurueckuebersetzt`, dieselbe Lese- und Schreibstelle, derselbe Dateimodus.

## 15. Risiken

- **R-1** Mehraufwand des Einzelscans (AK-81, Faktor 5) ist unbekannt; T-1 misst vor jedem Produktcode (V-2).
- **R-2** Fehlalarme der Restsuche an echten Word-/Excel-Dateien (Stile, Design, definierte Namen), die der synthetische
  Korpus nicht zeigt; Gegenmittel D-24 c. Empfehlung: Probelauf mit eigenen, unkritischen Dateien beim Nutzer.
- **R-3** Ob Word und Excel die Ausgabe ohne Reparaturmeldung öffnen (geleerte Eigenschaften, neu gepacktes Archiv,
  Platzhalter in Hyperlink-Zielen), ist ohne Office nicht prüfbar (AK-58).
- **R-4** Die Positivliste lehnt viele echte Dokumente ab (Bilder, Textfelder, `customXml` aus SharePoint,
  `mc:AlternateContent`); gewollt (G-1, G-10, G-19), aber spürbar.
- **R-5** V-1 (Swing und `\r`), V-4 (`JFileChooser` unter FlatLaf ohne Bildschirm) sind Vermutungen; Ausweichwege
  stehen in D-18 bzw. T-1.
- **R-6** T-5 ist der größte Task (Word plus Einheitenmodus der Oberfläche); passt er nicht in einen Durchlauf, wird er
  in Absprache mit der Hauptsitzung geteilt (Oberflächenteil zuerst gegen `Minidokument`).
- **R-7** Restrisiko Parser-Unterschied Word gegen JDK in byte-gleich übernommenen Teilen; eingeengt durch nur UTF-8,
  keine DTD, keine Entitäten, nur zugelassene Namensräume.

## 16. Offene Punkte für die Freigabe

Keine technische Entscheidung des Nutzers nötig. Zur Kenntnis beim Freigabe-Stopp: die Streichungen A-4 und A-6, die
Präzisierungen A-5 und A-7, und aus der Anforderung unverändert Frage 1 (Zuordnung speichern: Annahme „nicht jetzt“)
und Frage 2 (Rechner mit Word und Excel für AK-58; ohne ihn „nicht geprüft“).

## 17. Nachträge (T-8, 13.12.2026): Abweichungen vom Plan in T-2 bis T-7

Diese Abweichungen entstanden bei der Umsetzung und sind abgenommen (reviewer, security, qa je Task). Sie gehen dem Text
oben vor, wo sie sich widersprechen.

- **N-1 Klasse `Auszug`:** Word und Excel teilen sich eine Klasse `Auszug` (Gesamttext, Einheiten, Grenzen, Gegenprobe
  M-17, Resttexte, Ersetzen) in `de.skillshield.io.office`; `WordAuszug` und `ExcelAuszug` zerlegen nur das Format.
  Im Plan stand je Format ein eigener Auszug.
- **N-2 Klasse `ExcelRegeln`:** Die strengen Wertformen der Zellen (Zahl, Datum, Wahrheits- und Fehlerwert), der
  Bezug-Parser und die Prüfung wörtlicher Listen stehen in der neuen Klasse `ExcelRegeln` (T-6); sie ist im Plan nicht
  genannt, die Regeln sind die von D-7 und AK-43 bis AK-45.
- **N-3 `ausPlatzhaltern` auf dem Gesamttext:** `Ersetzungsplan.ausPlatzhaltern` arbeitet auf dem Gesamttext der Datei
  (ein Platzhalter enthält nie `\n`), nicht je Einheit; so wird auch ein über mehrere Textabschnitte verteilter
  Platzhalter gefunden.
- **N-4 Wörtliche Datenprüfliste und reine Bezüge sind keine Formel:** Eine Datenprüfliste aus Wörtern in Anführungszeichen,
  ein definierter Name mit reinem Zellbezug und eine Zahl lehnen die Datei nicht ab; jede andere Formel mit Zahl der
  Stellen und Weg „Als Werte einfügen“ (M-13, G-42).
- **N-5 Zelltext mit Umbruch ist Segment:** Ein Zeilenumbruch (LF) im Zelltext ist ein Segment mit Trennstelle
  (`U+000B`, nicht ersetzbar nach D-20); nur ein Wagenrücklauf macht den Text zum Resttext (G-43).
- **N-6 `absPath` als Einheit:** Die Pfadangabe der Arbeitsmappe (`absPath/@url`, der Pfad des Rechners, auf dem sie
  zuletzt gespeichert wurde) ist eine Einheit der Fundtabelle und wird ersetzt; der Plan nennt sie nicht (ein Pfad des
  Rechners ist ein klassischer Fund).
- **N-7 `tableParts` bleibt abgelehnt:** Tabellenobjekte (`tableParts`), Pivot und weitere Elemente ohne Prüfung lehnen
  die Excel-Datei ab (M-13 „sonstiges“, G-10, G-45); eine Aufnahme in die Positivliste wäre eine spätere Entscheidung.
- **N-8 AK-36 kürzt Zeilenumbrüche am Markierungsrand:** Enthält eine Markierung von Hand am Rand Zeilenumbrüche
  (zum Beispiel eine ganze Zeile samt Umbruch), wird sie um diese gekürzt, statt als „über mehrere Einheiten“ abgelehnt
  zu werden. Eine Markierung, die wirklich mehrere Einheiten berührt, bleibt M-15. Die Plan-Methode
  `ueberEinheitsgrenze` (Zeile 232) ist durch `ersetzbar` ersetzt.
- **N-9 Restsuche und angewählter Wert nur aus Bindestrichen:** In T-6 warf `Restsuche.suche` bei einem angewählten Wert
  nur aus Bindestrichen eine Ausnahme (M-17: die Datei war bis zur Abwahl nicht speicherbar, kein Datenabfluss, nicht
  durch einen Test belegt). Der Nutzer nahm das am 13.12.2026 als Grenze an. In T-7 behoben: Mindestlänge und
  „Buchstabe oder Ziffer“ gelten jetzt für die gesuchte Form, nicht für den Wert; ein solcher Wert wird nicht gesucht
  und wirft nie (G-37).
- **N-10 `nurGanz`, Liste eingebauter Namen:** Die Teilwort-Ausnahme gilt nur für eingebaute Office-Namen
  (`Paketregeln.eingebaut`, verlegt aus `Restsuche`) an Standardstellen mit geprüftem Elternelement (G-40). `pruefen`
  hat nur noch eine Fassung; nur von Tests genutzte Produktmethoden wurden entfernt (T-7).
- **N-11 Geänderte Erwartungen in Bestandstests (T-7):** `ExcelRestsucheTest` (`-ab` und `eN-` sperren nicht mehr, die
  `nurGanz`-Assertion ist umgekehrt) und entfallene `ueberEinheitsgrenze`-Assertions, ersetzt durch die
  `ersetzbar`-Prüfung beziehungsweise `GrenzenHilfe`; Grund: G-37, Fehlalarme vermeiden.
- **N-12 Grenzen G-27 bis G-51:** siehe Kap. 13. Die Grenzen G-1 bis G-18 stehen in der Anforderung, G-19 bis G-26 in
  Kap. 13; G-23 gehört zur Streichung von AK-9 (A-4).
- **N-13 T-8 (Dokumente):** Der Plan sah in Kap. 9 Nr. 8 nur `PaketBauSchritt` und `PaketInhaltIT` vor. Auch
  `PaketBauTest` zählte die Dateien des Pakets (9 → 10); die Erwartung wurde nach der Regel für unerwartete Fälle um
  die eine neue Datei ergänzt. `tresor-anleitung.md` und das Javadoc von `SkillShieldApp` (Klassenkopf und
  `tresorOeffnen()`) nannten den Tresor als einzige Schreibstelle; beide sind berichtigt: Am Benutzerort wird nur der
  Tresor geschrieben, dazu kommt die vom Anwender gewählte Ausgabedatei (seit T-3), `TresorAblage` ist „die Lese- und
  Schreibstelle des Tresors“ (ohne Klassennamen der Anwenderdatei, an dem `LeseStellenTest` anschlüge).
  `SpurenfreiheitIT`: nur ein Kommentar ist umbrochen, Zeile 84 (Abschnittskommentar „Tresor (tresor-grundlage T-7, AK-1,
  …, AK-32)“) wurde zu zwei Zeilen; Grund: Zeilenlänge über 120 Zeichen. Keine Erwartung und kein Test ist geändert.
- **N-15 Umfang der Grenzen:** Anleitung und `DateiGrenzenVollstaendigTest` decken G-1 bis G-51 ab; der Plan nannte
  G-1 bis G-26. In der Anleitung sind G-7 und G-13 auf das durch Tests Belegte beschränkt (G-7: Platzhalter im ersten
  Abschnitt, Leerzeichen-Kennzeichen bleibt; G-13: Zeitpunkt des Speicherns).
- **N-14 Nicht geprüft (ohne Bildschirm, ohne Office):** AK-58 (Öffnen in Word und Excel), AK-8, AK-10, AK-73, AK-74
  (Darstellung) und die übrigen [U]-Teile, echte mit Office erzeugte Dateien, Laufzeit echter großer Dokumente, AK-9
  (gestrichen).
