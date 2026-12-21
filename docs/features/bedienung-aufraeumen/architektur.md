# Architektur: Bedienung aufräumen (`bedienung-aufraeumen`)

Stand: 21.12.2026. Geschrieben vom architect. Grundlage: `anforderung.md` (AK-1 bis AK-25), die Entscheidungen der
Hauptsitzung zu OF-1 bis OF-5 und die Vorgabe des Nutzers vom 21.12.2026 (Bedienung vor Härtung, kleiner Umfang).
Kein neuer Erkenner, keine neue Sicherheitsfunktion.

## 1. Lösungsansatz

Drei kleine Eingriffe in `skillshield-ui`, dazu Dokumente:

1. **Hinweise:** Die Dauerhinweise der Bereiche 2 bis 4 werden je ein kurzer Satz. Der Dauerhinweis zu Dateien entfällt.
   An seine Stelle tritt ein Hinweis je Formatgruppe (Text/Office, PDF, Bild). Er ist nur im Dateimodus sichtbar und
   folgt demselben Lebenslauf wie der heutige Dateibericht.
2. **Start und Tresor:** Ohne Tresordatei gibt es keinen Startdialog mehr (`Tresorbedienung.startart()` ist dann leer).
   „Begriff merken …“ und „Eigene Begriffe …“ sind im Zustand „kein Tresor eingerichtet“ bedienbar und öffnen das
   vorhandene Formular „Tresor einrichten“ in der Bauart aus der Statuszeile (Gegenknopf „Abbrechen“, Esc = Abbrechen).
   Gelingt das Einrichten, geht es mit dem bisherigen Ablauf weiter (OF-2: Dialog „Begriff merken“ öffnet sich von selbst).
3. **Meldungen:** Das Formular „Tresor einrichten“ bekommt einen Satz zum Zweck. Fehlermeldungen im Formular bekommen ein
   festes Textkennzeichen, eine fette Schrift in Etikettgröße und eine Höhe, die nie abschneidet. „Nicht gespeichert“ und
   die drei Startzustände der Statuszeile bekommen einen neuen Wortlaut.

Alle Texte bleiben in `Texte`. io, vault, core, die Kryptografie und die Dateiformate bleiben unverändert.

## 2. Betroffene Module und Pakete

Nur `skillshield-ui` (Produktivcode). Dazu Tests in `skillshield-ui` und `skillshield-app`, ein Dokumenttest in
`skillshield-core` (`ProfilAnleitungTest`), Dokumente unter `docs/`. Die Abhängigkeitsrichtung ändert sich nicht.

### 2.1 `de.skillshield.ui.logik`

**`Texte`** (geändert, neue Konstanten). Die Wortlaute sind Vorschläge. Der engineer darf sie glätten, solange die
Prüfregeln aus Abschnitt 6 gelten.

| Konstante | Vorschlag |
|-----------|-----------|
| `HINWEIS_ERKENNUNG` (neu gefasst) | „Die Erkennung ist nicht vollständig: Prüfen Sie den Text und markieren Sie fehlende Stellen von Hand.“ |
| `HINWEIS_VOR_KOPIEREN` (neu gefasst) | „Prüfen Sie vor dem Kopieren, ob alle Namen, Telefonnummern und anderen persönlichen Angaben ersetzt sind.“ |
| `HINWEIS_ZUORDNUNG` (neu gefasst) | „Die Rückübersetzung gilt nur, solange das Programm geöffnet ist; die Zuordnung wird nicht gespeichert.“ |
| `HINWEIS_DATEIEN` | **entfällt** |
| `HINWEIS_DATEI_TEXT` (neu) | „Die Datei wird nur als Text geprüft; Eigenschaften wie der Autor werden entfernt. In Word- und Excel-Dateien führen Bilder, Kommentare, Änderungen und Formeln zur Ablehnung. Zahlen in Excel-Zellen und Dateinamen werden nicht geprüft.“ |
| `HINWEIS_DATEI_PDF` (neu) | „Die PDF-Datei wird nur als Text gelesen und als Textdatei gespeichert. Gescannte Seiten, Text in Bildern und Dateinamen werden nicht geprüft.“ |
| `HINWEIS_DATEI_BILD` (neu) | „Das Bild wird per Texterkennung gelesen und als Textdatei gespeichert; Grafiken und Metadaten werden nicht übernommen. Die Texterkennung kann Text auslassen oder falsch lesen: Vergleichen Sie den Text vor der Weitergabe mit dem Bild. Dateinamen werden nicht geprüft.“ |
| `PROFIL_KEIN` (neu gefasst) | „Kein Profil geladen (optional)“ |
| `TRESOR_KEIN` (neu gefasst) | „Kein Tresor eingerichtet (optional)“ |
| `BEGRIFFE_KEIN_TRESOR_STATUS` (neu, ersetzt im Zustand „nicht eingerichtet“ `BEGRIFFE_NICHT_ANGEWENDET + BEGRIFFE_GRUND_KEIN_TRESOR`) | „Keine eigenen Begriffe angewendet (optional)“ |
| `TRESOR_ZWECK` (neu) | „Der Tresor bewahrt Ihre gemerkten eigenen Begriffe verschlüsselt auf diesem Rechner auf.“ |
| `NAME_TRESOR_ZWECK` (neu) | „Zweck des Tresors“ |
| `KENNZEICHEN_FEHLER` (neu) | „Fehler: “ |
| `TRESOR_NICHT_GESPEICHERT` (neu gefasst) | „Der Tresor wurde nicht gespeichert, es wurde nichts verändert. Prüfen Sie Schreibrechte und freien Speicherplatz im Ordner für Anwendungsdaten Ihres Benutzerkontos oder fragen Sie die IT-Betreuung. Das Programm bleibt benutzbar, auch ohne Tresor.“ |
| `TRESOR_NICHT_EINGERICHTET_MELDUNG` (neu) | „Der Tresor wurde nicht eingerichtet.“ (wird immer mit `NICHTS_GEMERKT` verbunden) |

Neue Funktion:

```java
/** Der Hinweis zum Format der geladenen Datei (AK-4 bis AK-7); nie Name, Pfad oder Inhalt. */
public static String dateihinweis(Dateiformat format)   // TXT, MD, LOG, CSV, DOCX, XLSX -> TEXT; PDF -> PDF; PNG, JPEG -> BILD
```

Unverändert bleiben unter anderem `TRESOR_GESPERRT`, `TRESOR_NICHT_LESBAR_STATUS`, `TRESOR_OHNE_FORTGEFAHREN`,
`SCAN_OHNE_BEGRIFFE`, `PROFIL_GESPERRT`, `profilFehlerhaft(..)`, die übrigen `BEGRIFFE_GRUND_*`,
`PASSWORT_NICHT_GEAENDERT`, `NICHTS_GEMERKT`, `NICHTS_ENTFERNT`, alle Regelhinweise zum Passwort und alle Ablehnungstexte.
`BEGRIFFE_GRUND_KEIN_TRESOR` und `BEGRIFFE_SPERRE_KEIN_TRESOR` entfallen nur, wenn sie danach nirgends mehr gebraucht
werden (der engineer prüft das; kein toter Text).

**`Tresorbedienung`** (geändert)

- `startart()`: `KEIN_TRESOR -> Optional.empty()`. Der Wert `Startart.EINRICHTEN` entfällt.

**`Dialoge`** (geändert, nur die Vorgabe)

- `default void tresorStart(Tresorbedienung b)`: ruft `b.ohneTresorFortfahren()` nur, wenn `b.startart().isPresent()`.
  Ohne Datei bleibt der Zustand also „kein Tresor eingerichtet“, auch in Attrappen ohne Bildschirm.

**`Begriffsbedienung`** (geändert)

- `statustext()`: im Zustand `TRESOR_NICHT_EINGERICHTET` gilt `Texte.BEGRIFFE_KEIN_TRESOR_STATUS`, sonst bleibt alles gleich.

**`Sitzung`** (geändert)

```java
/** Der Hinweis zum Format der geladenen Datei; leer, solange kein Dateimodus besteht (AK-2, AK-4). */
public Optional<String> dateihinweis()     // datei.datei().map(d -> Texte.dateihinweis(d.format()))
```

- `bedienzustand()`: Ist der Begriffszustand `TRESOR_NICHT_EINGERICHTET` (und `begriffeAngebunden`, keine Tresor-Handlung
  läuft), gilt das wie „Begriffe bedienbar“. `BEGRIFF_MERKEN` braucht weiter einen gültigen Scan und keine laufende
  Dateiarbeit. `BEGRIFFE_VERWALTEN` braucht weiter keinen laufenden Scan. Alle anderen Zustände bleiben unverändert
  (OF-5, AK-12).
- `begriffMerken(start, ende)`: Nach der Prüfung der Markierung und vor `pruefeNeu`: Ist der Zustand
  `TRESOR_NICHT_EINGERICHTET`, wird `tresorEinrichtenAnbieten()` gerufen. Bei `false` setzt die Sitzung die Meldung
  `TRESOR_NICHT_EINGERICHTET_MELDUNG + NICHTS_GEMERKT` und hört auf. Bei `true` prüft sie, ob der Scan noch gültig und
  derselbe ist (wie heute nach dem Dialog), und läuft dann **unverändert** weiter: `pruefeNeu`, Dialog „Begriff merken“
  mit ausdrücklicher Wahl der Art, Markierung, Neu-Lesen, Schreiben (AK-16).
- `begriffeVerwalten()`: Dasselbe Angebot. Nach erfolgreichem Einrichten öffnet sich die (leere) Liste. Nach einem Abbruch
  gilt dieselbe Meldung wie oben.
- Neu, privat:

```java
/** Öffnet "Tresor einrichten" (Bauart Statuszeile); true nur, wenn danach die Begriffe angewendet werden. */
private boolean tresorEinrichtenAnbieten()  // dialoge.tresorDialog(tresorbedienung, TresorHandlung.EINRICHTEN);
                                            // begriffeNeuLesen(); informieren();
                                            // return begriffe.zustand() == Begriffszustand.ANGEWENDET;
```

- `scanfunktionOhneDatei()` (Zusatz der Hauptsitzung zu AK-21): `laufenderScanOhneBegriffe` wird nur `true`, wenn der
  Begriffszustand nicht `ANGEWENDET` **und nicht** `TRESOR_NICHT_EINGERICHTET` ist. Der Scanner selbst bleibt das
  objektgleiche Funktionsobjekt wie heute, die Fundliste ändert sich nicht (AK-11).

### 2.2 `de.skillshield.ui.swing`

**`EingabeBereich`** (geändert): Der `Hinweistext` `hinweisDateien` (Name und zugänglicher Name `NAME_HINWEIS_DATEIEN`
bleiben) startet leer und unsichtbar. In `dateiAnzeigen()` wird er wie `dateibericht` aus `sitzung.dateihinweis()`
gesetzt und nur sichtbar, wenn ein Wert da ist. Unsichtbar heißt in `BoxLayout`: kein Platz (V-1). Er bleibt nicht
fokussierbar, die Tab-Folge ändert sich nicht.

**`SwingDialoge.tresorStart`** (geändert): Der Zweig `EINRICHTEN` entfällt. Ist `startart()` leer, geschieht wie heute
nichts.

**`TresorFormular`** (geändert)

- Nur bei `Art.EINRICHTEN`: In der ersten Zeile (vor dem ersten Etikett) steht eine nicht fokussierbare Textfläche
  `tresorZweck` mit `Texte.TRESOR_ZWECK` und dem zugänglichen Namen `NAME_TRESOR_ZWECK` (AK-14). Weil es keinen Startdialog
  „Einrichten“ mehr gibt, steht sie in jedem Aufruf.
- Meldungsfläche (AK-19): Die Fläche zeigt `KENNZEICHEN_FEHLER + meldung`, sobald die Meldung nicht leer ist.
  `meldungText()` liefert weiter die feste Meldung ohne Kennzeichen, damit die Bestandstests stabil bleiben. Die Schrift
  ist die Etikettschrift (`Label.font`) in **fett**. Der Regelhinweis behält seine normale Schrift ohne Kennzeichen.
  Die Fläche meldet eine bevorzugte Höhe, die zur festen Breite des Formulars passt (gleiches Verfahren wie
  `Hinweistext.getPreferredSize`). Nach dem Setzen einer Meldung wird das Formular neu angeordnet, und das
  Fenster (`SwingUtilities.getWindowAncestor(this)`) wird mit `pack()` vergrößert, wenn seine Größe nicht mehr reicht. Es
  wird nie verkleinert.
- Bildschirmleser (AK-19 e): Der zugängliche Name der Fläche bleibt `NAME_TRESORMELDUNG`. Zusätzlich wird die angezeigte
  Meldung (fester Text mit Kennzeichen) als `AccessibleDescription` des ersten Passwortfeldes gesetzt. Dorthin geht der
  Fokus nach einem Fehlschlag schon heute. Beim nächsten Absenden wird sie geleert.

**`TresorDialog`**, **`HauptPanel`**, **`FundeBereich`**, **`KiTextBereich`**, **`AntwortBereich`**: kein Umbau.
`HauptPanel.tresorStart()` bleibt (für „entsperren“ und „nicht lesbar“). Die Aktionen „Begriff merken“ und „Eigene
Begriffe“ prüfen weiter nur `istAktiv`. Die neue Freigabe kommt aus der Sitzung.

### 2.3 `skillshield-app`

`SkillShieldApp`: **nur Javadoc und Kommentar** (der Startdialog erscheint nur bei vorhandener Datei). Der Aufruf
`EventQueue.invokeLater(bausatz.panel()::tresorStart)` bleibt, er tut ohne Datei nichts.

## 3. Wiederverwendung

`Tresor`, `TresorZustand`, `TresorHandlung` (vault, unverändert); `TresorAblage.imOrdner` (io, nur in Tests);
`Tresorbedienung.antwortFuer` (eine Stelle für „nicht gespeichert“, damit gilt AK-18 für alle fünf Handlungen ohne
weitere Änderung); `Dialoge.tresorDialog` mit `TresorHandlung.EINRICHTEN` und `TresorDialog.statuszeile` (Esc =
Abbrechen, schreibt nichts); `Hinweistext`; der Lebenslauf von `Sitzung.dateibericht()`; `Begriffszustand`;
`Begriffsbedienung.merken`; die vorhandenen Prüfhilfen `Statuszeilenpruefung` und `StatuszeileBreiteTest` (Layout mit
FlatLaf ohne Fenster bei 900 px); `BegriffeReferenzTicketTest.HEUTE` (eingefrorene Fundliste des Referenz-Tickets);
die Attrappen `BegriffeTestAufbau.BegriffeDialoge` und `TresorTestAufbau`; die Bild-Attrappe aus `SitzungBildTest`;
`Minidokument` (Prüf-PDF in app).

## 4. Neue Abhängigkeiten

Keine. Keine Bibliothek, kein Build-Plugin, keine neue Lese- oder Schreibstelle, kein Netzwerkzugriff (AK-24).

## 5. Sicherheits- und Datenschutzaspekte

- **Nichts wird stiller geschrieben als heute.** Der Tresor entsteht weiter nur durch ausdrückliches Einrichten mit
  Passwort und Knopfdruck. Beim Start, bei Abbrechen, Esc und Schließen wird nichts geschrieben (AK-11, AK-15). Die
  Schreibstelle in io bleibt unverändert (OF-3), der Wächter `LeseStellenTest` bleibt ohne Ausnahme.
- **Kein Begriff ohne Wahl.** Nach dem Einrichten läuft der bisherige Merken-Ablauf vollständig. Art und Bestätigung
  bleiben Sache des Anwenders (AK-16, eigene-begriffe D-8).
- **Kein Schutzverlust beim Scan.** Die Fundliste ist in jedem Zustand gleich der heutigen (AK-11, eingefroren in T-1).
  Der Anhang „Scan ohne eigene Begriffe.“ entfällt nur dort, wo es keine Tresordatei und damit keinen gemerkten
  Begriff geben kann (Abschnitt 8, A-1). In allen Zuständen mit Datei bleibt er.
- **Prüfhinweise bleiben.** Die Aussagen „nicht vollständig, prüfen“, „Namen“, „Telefon“, „nur solange geöffnet“ und
  alle Dateigrenzen bleiben im Fenster. Die Dateigrenzen erscheinen jetzt passend zur geladenen Datei, also zu dem
  Zeitpunkt, an dem sie gelten. Beispiele wandern in die Anleitung.
- **Kein Klartext in Texten.** Alle neuen Texte sind feste Konstanten in `Texte`. Die Meldung „nicht gespeichert“
  beschreibt den Ort nur allgemein (OF-4), ohne Laufwerk, Benutzernamen oder Pfad. Die zugängliche Beschreibung des
  Passwortfeldes enthält nur den festen Meldungstext, nie Feldinhalt. `KlartextFreiheitOberflaecheTest` deckt die
  neuen Konstanten ab (AK-22).
- **Passwörter:** Der Umgang mit `char[]` im Formular bleibt unverändert. Das Formular fasst die Felder nur dort neu an, wo
  es das schon heute tut.

## 6. Prüfregeln für Texte (OF-1, gilt in allen Tasks)

- **Satz:** ein Abschnitt, der mit „.“, „!“ oder „?“ endet, gefolgt von Leerzeichen oder Textende. Semikolon und
  Doppelpunkt trennen keinen Satz. Jeder Satz eines geänderten Hinweises hat höchstens 140 Zeichen.
- Dauerhinweise in den Bereichen 2 bis 4: genau ein Satz. Dateihinweise: höchstens drei Sätze. Statuszeilen nach AK-20:
  ein Satz ohne Schlusspunkt (wie heute).
- AK-9: Kein Text in `Texte` enthält „Bilder, Kommentare, Änderungen und Formeln führen zur Ablehnung“ ohne
  „Word- und Excel-Dateien“ im selben Satz. Kein Dateihinweis enthält zugleich „PNG“/„JPEG“/„Texterkennung“ und
  „Ablehnung“.

## 7. Tasks

**Gezielte Testläufe (engineer).** Einmal je Sitzung `mvn -B -q install -DskipTests`, damit ui und app gegen den
aktuellen Stand bauen. Danach je Task nur die genannten Läufe. `-Dsurefire.failIfNoSpecifiedTests=false` steht immer
dabei. Die `*IT`-Klassen laufen im `test`-Lauf nicht. Den vollen `mvn verify` (rund 95 Minuten) macht nur qa. Vermutung
V-6: Der vollständige Testlauf des Moduls ui dauert wenige Minuten. Dauert er länger als 15 Minuten, genügt `-Dtest`
mit den im Task genannten Klassen.

**Regel für unerwartete Fälle (alle Tasks).** Fällt ein Bestandstest rot, der im Task nicht genannt ist, gilt: Ist es
ein reiner Wortlautvergleich mit einer in diesem Task geänderten `Texte`-Konstante oder einem geänderten
Dokumentsatz, zieht der engineer ihn mit. Der Test muss danach dieselbe Schutzaussage prüfen, und der Fall steht im
Bericht. Alles andere (andere Fundliste, anderer Zustand, Schreibzugriff, Tab-Folge, Alt-Kürzel) wird **nicht**
angepasst. Der engineer hält an und meldet den Fall.

**Kein Lauf mit Bildschirm.** engineer, qa und security starten keine Läufe mit Fenster. Die Bildschirm-Szenarien in
`app/paket` (`Szenarien`, `HauptprobeIT`) werden nur so angepasst, dass sie kompilieren und zum neuen Ablauf passen.
Ohne Bildschirm melden sie „übersprungen“. Das ist kein PASS für AK-10 und AK-25, die Belege dafür stehen unten.

### T-1: Ausgangsstand einfrieren, Hinweise im Hauptfenster

- **Schritt 0 (vor jeder Änderung, auf dem alten Stand grün):**
  - Neuer Test `skillshield-ui/.../logik/StartOhneTresorFundlistenTest`. Es geht um eine Sitzung des Produktwegs
    (`mitProfilUndTresor`, kein Profil, `Tresor.ohneDatei()`), (a) ohne und (b) nach `tresorStart()`. Gescannt werden
    das Referenz-Ticket (Fundliste muss gleich `BegriffeReferenzTicketTest.HEUTE` sein, als Beschreibung aus Typ,
    Bereich, Konfidenz und Quelle) und der Beispieltext aus `docs/features/oberflaeche-mvp/sichtpruefung.md`
    (Fundliste gleich `TextScanner.standard()` auf demselben Text). Der Test bleibt bis zum Ende unverändert und
    belegt AK-11 (Vergleich alt gegen neu).
  - Nachmessung V-5 als kleiner Test in app (`TresorFehlenderOrdnerTest`): Die Ablage ist
    `TresorAblage.imOrdner(<tmp>/AppData/Local/SkillShield)`, ohne `AppData`. `einrichten` liefert
    `TresorErgebnis.NICHT_GESPEICHERT`, und unter `<tmp>` entsteht nichts. Liefert es etwas anderes: anhalten und melden
    (die Meldungsplanung in T-3 hängt daran).
- **Änderung:** `Texte` (drei Dauerhinweise, drei Dateihinweise, `dateihinweis(..)`, `HINWEIS_DATEIEN` entfernt),
  `Sitzung.dateihinweis()`, `EingabeBereich`.
- **Dokumente mitziehen:** `docs/betrieb/dateien-anleitung.md` (Hinweis formatbezogen; die Aussagen „Die Zuordnung gilt
  nur, solange das Programm geöffnet ist“ und „Die Texterkennung läuft nur auf diesem Rechner“ stehen dort),
  `docs/betrieb/erste-schritte.md` (Beispiele „Herr“, „Melder:“, „+49/0049“, „Adressen noch nicht“, „kein neuer Scan“
  stehen in der Anleitung, AK-3). Wortgrenze 900 Wörter beachten.
- **Bestandstests, die sich zwangsläufig ändern:** ui: `TexteHinweisTest` (neuer Wortlaut, Stichworte statt Beispiele),
  `DateiAblaufTest` (`derFesteHinweisZuDateienStehtImmer…` wird zu „erscheint nur im Dateimodus“, Messung bei
  Mindestbreite für jeden der drei Texte), `DateiMeldungenTest`, `KlartextFreiheitOberflaecheTest` (neue Konstanten),
  gegebenenfalls `HauptPanelAufbauTest`, `ZugaenglichkeitTest`, `FokusreihenfolgeTest` (Vermutung V-3: sie zählen
  Komponenten, nicht sichtbare; dann bleibt die Zahl 9). app: `StatuszeileBreiteTest` und `StatuszeileBreiteMessungTest`
  (Hinweis Bereich 3), `NameDokumenteTest`, `DokumenteWiderspruchsfreiTest` (Prüfung „keine alten Namens- und
  Telefonaussagen“ bleibt, Prüfung „Beispiele im Hinweis“ geht auf die Anleitung über), `DateiAnleitungTest`,
  `PdfDokumenteTest`, `BildGrenzenDokumenteTest`, `TexterkennungAnleitungTest`, `ErsteSchritteTest`.
- **Neue Tests:** `TexteHinweisTest`: Regeln aus Abschnitt 6, AK-3-Stichworte („nicht vollständig“, „prüfen“; „Namen“,
  „Telefon“; „geöffnet“, „nicht gespeichert“), AK-5 bis AK-7 (Pflichtaussagen je Hinweis und verbotene Wörter: Text/Office
  ohne „PDF“ und „Texterkennung“; PDF ohne „Excel“, „Formeln“, „Kommentare“ und „Texterkennung“; Bild ohne „Excel“,
  „Formeln“, „Kommentare“ und „Ablehnung“), AK-9 über alle `String`-Konstanten von `Texte`, `dateihinweis` für jeden
  `Dateiformat`-Wert. Sitzung (in `SitzungExcelTest`, `SitzungPdfTest`, `SitzungBildTest` je ein Fall):
  `dateihinweis()` leer vor dem Laden, **während eines laufenden Ladeauftrags** (V-2), nach Ablehnung und Ladefehler und
  nach „Zurücksetzen“; im Dateimodus der passende Text. `DateiAblaufTest`: unsichtbar im Normalzustand mit Höhe 0 im
  Layout (V-1), sichtbar mit Datei, Tab-Folge und Alt-Kürzel unverändert (bestehende Prüfung genügt). app
  `StatuszeileBreiteTest`: jeder der drei Dateihinweise ist im Bereich 1 bei 900 × 640 und 884 × 592 mit FlatLaf
  vollständig (vorhandene Prüfhilfe für abgeschnittene Zeichen); die neuen Hinweise der Bereiche 2 bis 4 ebenso.
- **AK:** AK-1, AK-2, AK-3, AK-4, AK-5, AK-6, AK-7, AK-8 (Teil 100 %), AK-9, AK-11 (Einfrieren), AK-22 (Teil).
- **Gezielter Lauf:** `mvn -B -pl skillshield-ui test`; `mvn -B -pl skillshield-app test
  -Dtest=TresorFehlenderOrdnerTest,StatuszeileBreite*,NameDokumenteTest,DokumenteWiderspruchsfreiTest,DateiAnleitungTest,PdfDokumenteTest,BildGrenzenDokumenteTest,TexterkennungAnleitungTest,ErsteSchritteTest,ErsteSchritteBeispielTest`.

### T-2: Start ohne Dialog, Tresor bei Bedarf

- **Änderung:** `Tresorbedienung.startart()` und `Startart`, `Dialoge.tresorStart` (Vorgabe), `SwingDialoge.tresorStart`,
  `Sitzung` (`bedienzustand`, `begriffMerken`, `begriffeVerwalten`, `tresorEinrichtenAnbieten`,
  `scanfunktionOhneDatei`), Javadoc in `SkillShieldApp`.
- **Dokumente mitziehen:** `docs/betrieb/tresor-anleitung.md` (Abschnitt Einrichten: kein Startdialog mehr; Einrichten
  über „Tresor …“, „Begriff merken …“ oder „Eigene Begriffe …“; Esc im Einrichten = Abbrechen; Startdialog nur bei
  vorhandener Datei), `docs/betrieb/erste-schritte.md` (Start), `docs/betrieb/eigene-begriffe-anleitung.md` (Merken ohne
  Tresor führt zum Einrichten; „Scan ohne eigene Begriffe.“ nur, wenn eine Tresordatei existiert), `README.md`
  (Startbeschreibung).
- **Bestandstests, die sich zwangsläufig ändern:** ui: `TresorbedienungTest` (`startart` bei `KEIN_TRESOR` leer),
  `SwingDialogeTest` (Zweig Einrichten: nichts angezeigt, Zustand bleibt `KEIN_TRESOR`), `SitzungTresorTest`,
  `SitzungBegriffeTest` (Sperre im Zustand „nicht eingerichtet“ entfällt; Anhang nach dem Scan entfällt dort, bleibt in
  „gesperrt“, „ohne Tresor fortgefahren“, „nicht lesbar“, „Begriffe nicht lesbar“), `BegriffsbedienungTest`,
  `BegriffeDateiTest`, `BegriffeNeustartTest`, `HauptPanelTresorTest`, `HauptPanelBegriffeTest` (Knöpfe bedienbar statt
  Sperrgrund). app: `TresorProbe` (Modus „ohne“: nach `tresorStart()` gilt `KEIN_TRESOR`; die Prüfung „keine Datei,
  kein Ordner“ in `SpurenfreiheitIT` bleibt unverändert und läuft bei qa), `BegriffeVerdrahtungTest`,
  `SkillShieldAppTest` (Startdialog wird weiter genau einmal angefragt, zeigt ohne Datei nichts), `ErsteSchritteTest`
  (Zeile mit `TRESOR_EINRICHTEN`/`OHNE_TRESOR_FORTFAHREN`/„Esc“: gilt jetzt für den Entsperr-Dialog),
  `TresorAnleitungTest`, `BegriffeAnleitungTexteTest`, `DokumenteWiderspruchsfreiTest`. Nur kompilieren (Bildschirm):
  `Szenarien` (fünf Aufrufe `startdialogOhneTresor(Texte.TRESOR_EINRICHTEN, …)` werden zu „kein Dialog beim Start“;
  Erwartung „Meldung enthält `SCAN_OHNE_BEGRIFFE`“ im Erststart ohne Datei wird umgedreht).
- **Neue Tests (ui, ohne Bildschirm, mit Attrappe `BegriffeDialoge`):** kein Tresor, `tresorStart()`: Zustand bleibt
  `KEIN_TRESOR`, kein Formular angefragt (AK-10). „Begriff merken“ im Zustand „nicht eingerichtet“ fragt
  `tresorDialog(EINRICHTEN)` an (AK-13). Abbruch: keine Schreibung in der Speicher-Ablage, Zustand `KEIN_TRESOR`,
  Meldung `TRESOR_NICHT_EINGERICHTET_MELDUNG + NICHTS_GEMERKT`, Fundliste unverändert (AK-15). Erfolgreiches Einrichten
  in der Attrappe: Der Dialog „Begriff merken“ wird danach angefragt. Gibt er „leer“ zurück, ist nichts gemerkt,
  „Eigene Begriffe: 0“ und die Fundliste unverändert. Mit Wahl der Art wird genau dieser Begriff gemerkt (AK-16).
  Dasselbe für „Eigene Begriffe …“ (Liste öffnet nach dem Einrichten, AK-13). Esc und Schließen im Formular aus diesem
  Weg rufen nicht `ohneTresorFortfahren` (`TresorDialog.statuszeile`, AK-15). Zustände mit Datei: Startdialog
  „entsperren“ und „nicht lesbar“ wie bisher, Esc = „Ohne Tresor fortfahren“, Knöpfe in „gesperrt“, „ohne Tresor
  fortgefahren“ und „nicht lesbar“ weiter gesperrt mit Sperrgrund (AK-12, OF-5). Anhang nach dem Scan je Zustand (A-1).
  `StartOhneTresorFundlistenTest` aus T-1 bleibt grün (AK-11).
- **AK:** AK-10, AK-11, AK-12, AK-13, AK-15, AK-16, AK-21 (Teil Anhang, mit A-1).
- **Gezielter Lauf:** `mvn -B -pl skillshield-ui test`; `mvn -B -pl skillshield-app test
  -Dtest=SkillShieldAppTest,BegriffeVerdrahtungTest,TresorAnleitungTest,BegriffeAnleitungTexteTest,ErsteSchritteTest,DokumenteWiderspruchsfreiTest,TresorProbeSicherungTest`.
  Die Kompilierung von `Szenarien` und `HauptprobeIT` belegt `test-compile` im selben Lauf.

### T-3: Formular „Tresor einrichten“, Meldungen und Statuszeilen

- **Änderung:** `Texte` (`TRESOR_ZWECK`, `NAME_TRESOR_ZWECK`, `KENNZEICHEN_FEHLER`, `TRESOR_NICHT_GESPEICHERT`,
  `PROFIL_KEIN`, `TRESOR_KEIN`, `BEGRIFFE_KEIN_TRESOR_STATUS`), `Begriffsbedienung.statustext`, `TresorFormular`.
- **Dokumente mitziehen:** `docs/betrieb/tresor-anleitung.md` (Meldungstabelle, Statustabelle, genaue Stelle des Ordners
  für die IT-Betreuung), `docs/betrieb/eigene-begriffe-anleitung.md` (Statustabelle), `docs/betrieb/profil-anleitung.md`
  („Kein Profil geladen (optional)“), `docs/betrieb/erste-schritte.md` (Statuszeile).
- **Bestandstests, die sich zwangsläufig ändern:** ui: `TresorbedienungTest` (Wortlaut „nicht gespeichert“, mit
  Zusatz beim Passwortwechsel), `SitzungBegriffeTest`, `BegriffsbedienungTest`, `BegriffslisteTest` (Merken/Entfernen
  scheitert: neuer Text + „Nichts gemerkt“/„Nichts entfernt“), `ProfilAnzeigeTest`, `ProfilGesamtnachweisTest`,
  `SitzungProfilTest`, `HauptPanelProfilTest`, `HauptPanelTresorTest`, `KlartextFreiheitOberflaecheTest`. app:
  `Statuszeilenpruefung`, `StatuszeileBreiteTest`, `StatuszeileBreiteMessungTest` (neue Startzustände, Breite bei 900 px),
  `SkillShieldAppTest`, `BegriffeVerdrahtungTest`, `TresorAnleitungTest`, `BegriffeAnleitungTexteTest`, `TresorProbe`
  (nur, falls dort Wortlaute stehen). core: `ProfilAnleitungTest` (Liste der Statustexte). Nur kompilieren:
  `Szenarien` (`PROFIL_KEIN` wird als Konstante verglichen, keine Änderung nötig).
- **Neue Tests:** ui `TresorFormularTest` (vorhandene Testklasse des Formulars erweitern oder neu, ohne Fenster): Bei
  `EINRICHTEN` gibt es `tresorZweck` mit `TRESOR_ZWECK`, oberhalb des ersten Feldes, nicht fokussierbar, mit zugänglichem
  Namen. Bei den drei anderen Arten fehlt es (AK-14). Für jede Fehlermeldung, die `antwortFuer` liefern kann (mit und
  ohne Passwortwechsel), und für `Texte.fehlerMeldung(..)`: Der Flächentext beginnt mit `KENNZEICHEN_FEHLER`. Die Schrift
  ist fett und mindestens so groß wie die der Feldetiketten, der Regelhinweis ist nicht fett und ohne Kennzeichen. Nach
  `setSize(getPreferredSize())` und rekursivem Layout liegt die ganze Meldung in der Fläche, nichts ist abgeschnitten
  (Position des letzten Zeichens über `modelToView2D` innerhalb der Flächengrenzen). Das erste Feld trägt die Meldung
  als zugängliche Beschreibung, der Fokus liegt im ersten Feld, „Abbrechen“ ist bedienbar (AK-19 a bis e, Teil 100 %).
  `TresorbedienungTest`: Der neue Text enthält „nicht gespeichert“, „nichts verändert“, „Schreibrechte“,
  „Speicherplatz“, „IT-Betreuung“, „benutzbar“ und „ohne Tresor“, aber keinen `\`, kein `:` hinter einem Buchstaben am
  Wortanfang (Laufwerk), kein `AppData`, kein `user.home` (AK-17). Die fünf Handlungen (Einrichten, Passwort ändern,
  Zurücksetzen, Begriff merken, Begriff entfernen) liefern ihn mit den unveränderten Zusätzen (AK-18). Statuszeilen:
  Die drei Startzustände haben einen Satz und enthalten „optional“. Die Aussage „keine eigenen Begriffe angewendet“ bleibt
  (AK-20 a, c). Im `HauptPanel` haben alle Zustände von Tresor- und Begriffszeile dieselbe Vordergrundfarbe, dieselbe
  Schrift und kein Symbol (AK-20 b, AK-21 Darstellung). `TRESOR_GESPERRT`, `TRESOR_NICHT_LESBAR_STATUS`,
  `PROFIL_GESPERRT`, `profilFehlerhaft(..)` und `SCAN_OHNE_BEGRIFFE` sind wortgleich zum alten Stand (AK-21 Wortlaut).
- **AK:** AK-14, AK-17, AK-18, AK-19, AK-20, AK-21 (Wortlaut und Darstellung), AK-22 (Teil).
- **Gezielter Lauf:** `mvn -B -pl skillshield-ui test`; `mvn -B -pl skillshield-core test -Dtest=ProfilAnleitungTest`;
  `mvn -B -pl skillshield-app test
  -Dtest=Statuszeile*,SkillShieldAppTest,BegriffeVerdrahtungTest,TresorAnleitungTest,BegriffeAnleitungTexteTest,ErsteSchritteTest,DokumenteWiderspruchsfreiTest,TresorFehlenderOrdnerTest`.

### T-4: Dokumente abgleichen, Abnahme am Fehlerbild des Nutzers

- **Änderung (nur Dokumente und ein Test):** `docs/features/oberflaeche-mvp/sichtpruefung.md` (geänderte Texte, neuer
  Startablauf, Schritt „Begriff merken ohne Tresor“). Letzter Abgleich aller Zitate in `docs/betrieb/*.md` und
  `README.md` gegen `Texte` (Liste „Zitat, Datei:Zeile, Konstante“ als Abschnitt in `pruefbericht.md` dieses Features,
  vom engineer vorbereitet und von qa geprüft; AK-23).
- **Neuer Test (app, ohne Bildschirm):** `BedienungAufraeumenAbnahmeTest` stellt AK-25 nach. Der Benutzerordner ist ein
  `@TempDir` ohne `AppData`, die Ablage `TresorAblage.imOrdner(<heim>/AppData/Local/SkillShield)`, der Tresor
  `Tresor.oeffnen(ablage::lesen, ablage::ersetzen)`, der Bau über `SkillShieldApp.bauen(..)` mit einer Attrappe der
  Dialoge. Schritte:
  (1) `panel.tresorStart()`: kein Formular angefragt, Statuszeilen nach AK-20.
  (2) Referenz-Ticket einfügen, scannen, „Für KI kopieren“ in eine Test-Zwischenablage. Die Hinweise der Bereiche 2
  bis 4 nach AK-1 bis AK-3, der Dateihinweis ist unsichtbar.
  (3) Markieren und „Begriff merken“: `tresorDialog(EINRICHTEN)` wird angefragt.
  (4) In der Attrappe liefert `einrichten` die Meldung `TRESOR_NICHT_GESPEICHERT`.
  (5) Abbrechen: Zustand `KEIN_TRESOR`, Meldung nach AK-15, unter `<heim>` keine Datei und kein Ordner.
  (6) Eine `.txt` und eine Prüf-PDF (`Minidokument`) laden. Der sichtbare Hinweis ist der passende. Bild: Beleg durch den
  Sitzungstest mit Bild-Attrappe aus T-1 (kein Tess4J in diesem Test).
- **Wächter (AK-24):** Keine Änderung an `QuelltextWaechterTest` (ui, app), `LeseStellenTest`, `PomPluginlisteTest` und
  den Bibliothekswächtern. qa belegt im vollen Lauf, dass sie ohne neue Ausnahme grün sind. Dazu kommt `git diff
  --stat` ohne Änderung unter `skillshield-core/src/main`, `skillshield-io/src/main`, `skillshield-vault/src/main` und an
  den `pom.xml`.
- **AK:** AK-22 (Gesamtabgleich), AK-23, AK-24, AK-25 (ohne Bildschirm). AK-8, AK-19 und AK-25 Punkt 4 als Sichtprüfung
  offen (Abschnitt 9).
- **Gezielter Lauf:** `mvn -B -pl skillshield-app test
  -Dtest=BedienungAufraeumenAbnahmeTest,ErsteSchritteTest,ErsteSchritteBeispielTest,DokumenteWiderspruchsfreiTest,DateiAnleitungTest,TresorAnleitungTest,BegriffeAnleitungTexteTest,NameDokumenteTest`;
  `mvn -B -pl skillshield-core test -Dtest=ProfilAnleitungTest`. Danach qa: voller `mvn verify`.

### Zuordnung AK zu Tasks

| AK | Task | AK | Task | AK | Task |
|----|------|----|------|----|------|
| AK-1 | T-1 | AK-10 | T-2 | AK-19 | T-3 |
| AK-2 | T-1 | AK-11 | T-1 (Einfrieren), T-2 | AK-20 | T-3 |
| AK-3 | T-1 | AK-12 | T-2 | AK-21 | T-2 (Anhang, A-1), T-3 |
| AK-4 | T-1 | AK-13 | T-2 | AK-22 | T-1, T-3, T-4 |
| AK-5 | T-1 | AK-14 | T-3 | AK-23 | T-1 bis T-3 (mitziehen), T-4 (Abgleich) |
| AK-6 | T-1 | AK-15 | T-2 | AK-24 | T-4 (Beleg im vollen Lauf) |
| AK-7 | T-1 | AK-16 | T-2 | AK-25 | T-4 |
| AK-8 | T-1 | AK-17 | T-3 | | |
| AK-9 | T-1 | AK-18 | T-3 | | |

## 8. Abweichungen

**Von Plan.md:** keine. Der Plan-Nachtrag vom 04.12.2026 („beim Start … wird nichts geschrieben“, Schreiben nur auf
ausdrückliche Handlung) gilt unverändert.

**Von der Anforderung:**

- **A-1 (Vorgabe der Hauptsitzung, zu AK-21 letzter Satz und eigene-begriffe AK-4/S-4):** Im Zustand „kein Tresor
  eingerichtet“ (keine Tresordatei) entfällt der Anhang „Scan ohne eigene Begriffe.“ nach dem Scan. Begründung: Ohne
  Datei kann es keinen gemerkten Begriff geben, der ungeschützt bliebe. Der Satz wirkt dort wie ein Fehler. In allen
  Zuständen mit Tresordatei („gesperrt“, „ohne Tresor fortgefahren“, „nicht lesbar“, „Begriffe nicht lesbar“) bleibt er
  in Wortlaut und Darstellung unverändert. Die Anforderung wird nicht nachgeschrieben, diese Zeile gilt.
- **A-2 (Entscheidung des architect, analog zu OF-2):** Nach erfolgreichem Einrichten über „Eigene Begriffe …“ öffnet
  sich die (leere) Liste von selbst. Die Anforderung legt das nur für „Begriff merken“ fest.
- **A-3 (Zuschnitt der Messung, zu AK-8 und AK-19 d):** „nicht abgeschnitten bei 125 % und 150 %“ wird ohne Bildschirm
  nur bei 100 % gemessen (Layout mit FlatLaf ohne Fenster). Vermutung V-4: Java skaliert mit `sun.java2d.uiScale`
  in logischen Pixeln, Schriftgrößen und Layout sind dann gleich wie bei 100 %. Der Teil 125 %/150 % bleibt „nicht
  geprüft, Sichtprüfung durch den Nutzer“ (Abschnitt 9).
- **A-4 (zu AK-3 c):** Der Hinweis in Bereich 4 nennt „kein neuer Scan gestartet“ nicht mehr. Der Satz steht in
  `erste-schritte.md`. AK-3 c verlangt ihn nicht.

## 9. Was ohne Bildschirm offen bleibt („nicht geprüft, Sichtprüfung durch den Nutzer“)

- AK-8 und AK-19 d bei 125 % und 150 % (A-3). Weg für den Nutzer: `SkillShield.cmd` mit Windows-Skalierung 125 % und 150 %,
  Fenster auf Mindestbreite, je ein Beispiel für Text/Office, PDF und Bild laden. „Begriff merken“ ohne Tresor auf
  einem Rechner, auf dem das Speichern scheitert (oder mit schreibgeschütztem Ordner), dann die Meldung ansehen.
- AK-25 Punkt 4 („ohne Suchen als Ursache erkennbar“) und die Sichtprüfung `oberflaeche-mvp/sichtpruefung.md` mit den
  geänderten Texten.
- Die angepassten Bildschirm-Szenarien (`Szenarien`, `HauptprobeIT`) sind kompiliert, aber nicht gelaufen.

## 10. Vermutungen (aus dem Code abgeleitet, Nachmessung geplant)

- **V-1:** `BoxLayout` gibt unsichtbaren Kindern keine Fläche. Nachmessung in T-1 (`DateiAblaufTest`, Höhe 0).
- **V-2:** Während eines laufenden Ladeauftrags und nach Ablehnung oder Ladefehler ist `Sitzung.geladeneDatei()` leer.
  Damit ist auch `dateihinweis()` leer. Nachmessung in T-1 (Sitzungstests).
- **V-3:** Die Zähltests der Hinweistexte (`ZugaenglichkeitTest`, `FokusreihenfolgeTest`) zählen Komponenten, nicht
  sichtbare. Nachmessung in T-1.
- **V-4:** wie A-3. Bleibt Sichtprüfung.
- **V-5:** Bei fehlendem `AppData\Local` liefert das Schreiben `NICHT_GESPEICHERT` und legt nichts an. Nachmessung in
  T-1 Schritt 0.
- **V-6:** Dauer des ui-Testlaufs, siehe Abschnitt 7.
- **V-7:** Eine gescheiterte Schreibung beim Merken oder Entfernen zeigt den vollständigen Text zusätzlich im
  Fehlerdialog (`letztesErgebnis` ist `NICHT_GESPEICHERT`, nicht `GESPERRT`). Die einzeilige Statusmeldung darf den
  längeren Text deshalb kürzen, ohne dass die Ursache verloren geht. Nachmessung in T-3 (`SitzungBegriffeTest`: der
  Fehlerdialog wird mit dem neuen Text angefragt).

## 11. Offene Punkte für die Freigabe

1. **Wortlaute** in Abschnitt 2.1 sind Vorschläge. Der Nutzer kann sie vor T-1 ändern. Die Prüfregeln aus Abschnitt 6
   bleiben.
2. **A-2:** Liste öffnet sich nach dem Einrichten über „Eigene Begriffe …“ von selbst. Einverstanden?
3. **Bildschirmlauf:** Soll die Hauptsitzung nach T-4 mit Ja des Nutzers einen gezielten Bildschirmlauf der angepassten
   Szenarien machen? Ohne ihn bleiben sie „kompiliert, nicht gelaufen“ (kein PASS).
4. **Sichtprüfung durch den Nutzer** für die Punkte aus Abschnitt 9.
