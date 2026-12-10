# Architektur: Erkennung von Personennamen hinter eindeutigen Auslösern

Feature-Kurzname: `personennamen-erkennung` (Feature 7 der Übersicht `docs/features/uebersicht-it-infrastruktur.md`).
Grundlage: `anforderung.md` (D-1 bis D-19, AK-1 bis AK-35, G-1 bis G-13, OF-A1 bis OF-A9), `Plan.md` (Nachträge vom
24.11.2026, 07.12.2026 und 09.12.2026), Code-Stand nach `telefonnummern-erkennung` T-5 (Commit `cd56f64`). Vorbild für
Aufbau, Prüfstand und Vergleich alt gegen neu: `docs/features/telefonnummern-erkennung/architektur.md` samt Nachträgen
(im Folgenden „Telefon-Plan“).

Alle Aussagen über das heutige Verhalten stammen aus dem Lesen von Quelltext und Tests. Ich kann keinen Code
ausführen. Mit **(V)** markierte Angaben sind Vermutungen; T-1 misst sie nach, bevor Erkennerlogik entsteht.

## 0. Zusammenfassung in normaler Sprache

- **Ein neuer Erkenner** `NameRecognizer` im neuen Paket `de.skillshield.core.recognizer.name`, Typ `NAME`, fünf
  Quellen (`name-anrede`, `name-rolle`, `name-von`, `name-signatur`, `name-gruss`). Er liest den Text einmal von links
  nach rechts, von Hand, ohne regulären Ausdruck, ohne Wörterbuch. Geprüft wird nur an Wortanfängen, deren erstes
  Zeichen ein Auslöser beginnen kann.
- **NAME ist wirklich die letzte Stufe**, auch hinter Profil und eigenen Begriffen (D-11). Das geht nur mit zwei kleinen
  Änderungen im Zusammenbau: `TextScanner` (neue Lückenstufe am Ende, Zugang „Scan bis vor die NAME-Stufe“) und
  `ProfilScanner` (legt die NAME-Stufe hinter Profil und eigene Begriffe). Die Logik aller bisherigen Stufen bleibt
  wörtlich gleich. Das ist **Freigabepunkt 1** (OF-A2).
- **Bestand geht vor, beweisbar.** Ohne NAME-Kandidaten ist jede Fundliste objektgleich die von heute. Mit Kandidaten
  kommen nur NAME-Funde in Lücken dazu; Reststücke ohne Buchstaben entfallen.
- **Prüfstand vor der Logik** (T-2): Negativkorpus, Hold-out, gemischter Ticket-Korpus, Positivkorpus, Generatoren,
  Grenzlast – eingefroren, bevor eine Zeile Erkennerlogik existiert.
- **Weglass-Regel D-19 hat feste Stellen:** gemessen in T-3 (Anrede), T-4 (Rolle), T-5 (von, Signatur, Gruß,
  Hold-out); entschieden von der Hauptsitzung; eine Quelle wird durch Löschen ihrer Liste und ihres Zweigs
  abgeschaltet, der Prüfstand führt sie dann als `ENTFALLEN`, ein Wächter prüft das (Kap. 6.6).
- **6 Tasks:** Messung, Prüfstand, Anrede + Einordnung, Rolle + Referenz-Ticket, übrige Quellen + Hold-out + Mehrzeit,
  Texte + Dokumente + Gesamtnachweis. Ab T-4 voller Build.

## 1. Lösungsansatz

### 1.1 Einordnung im Scan (OF-A2, D-11)

**Heutiger Zusammenbau (gelesen):** Die Oberfläche (`Sitzung.bauen`, `Sitzung.scanfunktion`) kennt drei Wege:
`TextScanner.standard()::scan` (ohne Profil, ohne Begriffe), `new ProfilScanner(standard(), profil)::scan` und
`new ProfilScanner(standard(), profilOderLeer, begriffe)::scan`. `ProfilScanner.scan` ruft `basis.scan(text)` und legt
Profil-, dann Begriffs-Kandidaten mit `TextScanner.luecken` in die Lücken. Die Reihenfolge heute ist also: Standard
(mit Geheimnis-, IPv6-, Server-, Telefon-Stufe), Profil, eigene Begriffe – die Vermutung der Anforderung stimmt.

**Problem:** Hängt NAME nur im `TextScanner` als letzte Lückenstufe, läuft sie **vor** Profil und Begriffen. Ein
gepflegtes `Beispielmann` (Profil, Typ `PROGRAMM`) läge dann ganz in einem NAME-Fund und entfiele – Verstoß gegen D-11
und AK-15. Hängt NAME nur im `ProfilScanner`, fehlt sie im Weg ohne Profil – Verstoß gegen AK-27.

**Lösung (zwei kleine Änderungen, keine Änderung an bestehender Stufenlogik):**

1. `TextScanner.scan` legt beim Einsammeln Kandidaten vom Typ `NAME` (`NameTypen.istNametyp`) beiseite – Prüfreihenfolge
   Geheimnis, IPv6, Server, Telefon, **Name**, nachrangig. Der bisherige Ablauf läuft unverändert bis
   `e4 = lueckenMitZiffern(text, telefon, e3)` (heute die Rückgabe). Neu ist eine paketinterne Methode
   `Stufen stufen(String text)`, die `e4` und die NAME-Kandidaten zurückgibt, und
   `scan(text) = lueckenMitBuchstaben(text, s.namen(), s.bisher())`.
2. `ProfilScanner.scan` ruft statt `basis.scan(text)` nun `basis.stufen(text)`, legt Profil- und Begriffs-Kandidaten wie
   bisher in die Lücken von `s.bisher()` und hängt **danach** `TextScanner.lueckenMitBuchstaben(text, s.namen(),
   ergebnis)` an.

Daraus folgt ohne weitere Beweisarbeit: `s.bisher()` ist feldgleich die heutige Ausgabe von `basis.scan` (die
NAME-Kandidaten nehmen an keiner früheren Stufe teil). Profil- und Begriffs-Funde entstehen also genau wie heute. Die
NAME-Stufe hat die Eigenschaften (a) bis (e) der Lückenregel (Javadoc `TextScanner`): (a) jeder frühere Fund steht
feldgleich im Ergebnis; (b) jeder weitere Fund hat den Typ `NAME`; (c) Abdeckung = alte Abdeckung ∪ NAME-Kandidaten,
**ausgenommen Reststücke ohne Buchstaben** (nur Leerzeichen, Komma, Punkt der Initiale; Telefon-Plan Nachtrag T-3
Nr. 2 sinngemäß); (d) unabhängig von der Reihenfolge der Erkenner; (e) keine Quelle `zusammengelegt`, weil der
Erkenner überlappungsfreie Kandidaten liefert. Ohne NAME-Kandidaten gibt `lueckenMitBuchstaben` die übergebene Liste
selbst zurück: Scan und Profil-Scan sind dann Schritt für Schritt und objektgleich die heutigen.

**`Bestand.luecken`:** Der heutige Schalter `boolean nurMitZiffer` wird durch eine private Aufzählung
`Rest { ALLE, MIT_ZIFFER, MIT_BUCHSTABE }` ersetzt; `luecken(...)` nutzt `ALLE`, die Telefon-Stufe `MIT_ZIFFER`, die
neue Stufe `MIT_BUCHSTABE` (mindestens ein Codepoint mit `Character.isLetter`). Für die bestehenden Stufen ist das eine
rein mechanische Umbenennung; `TextScannerTelefonStufeTest` belegt gleiches Verhalten.

**Fehlerindex:** Der `NameRecognizer` steht in `standard()` an Index 13; eine Ausnahme meldet „Index 13“. Der
Profil-Erkenner meldet im `ProfilScanner` künftig Index 14, die Begriffe Index 15 (heute 13 und 14), weil
`basis.recognizers().size()` um eins wächst. Die Liste `ProfilScanner.recognizers()` bleibt „Basis, Profil, Begriffe“;
ihr Javadoc sagt, dass die NAME-Stufe trotz Index 13 als letzte läuft.

**Profil-Funde vom Typ `NAME`** (Abschnitt `[NAME]`, D-14) laufen nie durch den `TextScanner`, nur durch die
Profil-Stufe. Filter in Tests arbeiten deshalb nach **Quelle**, nicht nach Typ (wie Telefon-Plan 1.1).

**Verworfen:** (1) NAME nur im `TextScanner` (verletzt D-11/AK-15). (2) NAME nur im `ProfilScanner` und die Oberfläche
immer über `ProfilScanner` (ändert `Sitzung`, verletzt AK-27/AK-28). (3) Profil-Kandidaten mit Vorrang in die
NAME-Stufe einmischen (ändert die Profil-Stufe). (4) `nachrangig()` (falsche Regel, kürzt und senkt Konfidenz).

### 1.2 Aufbau des Pakets `de.skillshield.core.recognizer.name`

| Klasse | Sichtbarkeit | Inhalt |
|--------|--------------|--------|
| `package-info` | – | Paketbeschreibung, Konfidenztabelle D-3, Gruppen der Ausnahmeliste, alle G-n |
| `NameTypen` | `public final` | `NAME`, `istNametyp(FindingType)` |
| `NameRecognizer` | `public final`, `Recognizer` | Hauptschleife (1.7), Quellen- und Konfidenzkonstanten, Regeln je Quelle (1.6), Javadoc D-3 bis D-12, G-n |
| `Ausloeser` | paketintern | die geschlossenen Listen D-4 bis D-7, Abgleich an einem Wortanfang (1.3) |
| `Namensfolge` | paketintern | liest eine Namensfolge nach D-8 und D-10 ab einer Position, Rechtsform D-9 Nr. 2 (1.4) |
| `Ausnahmen` | paketintern | geschlossene Ausnahmeliste D-9 Nr. 1, höchstens 200 Einträge (1.5) |
| `NameZeichen` | paketintern | Zeichenklassen, Wortgrenzen, Vergleich ohne `Locale` (1.8) |

Ein Erkenner für alle Quellen, weil dieselbe Namensfolge von mehreren Auslösern getroffen werden kann
(`Hallo Herr Beispielmann,`) und die Ausgabe überlappungsfrei sein muss.

### 1.3 Auslöser (D-4 bis D-7)

- **Listen** als `private static final List<String>` in `Ausloeser`, je mit Javadoc „geschlossene Liste (D-n)“, in
  Kleinschreibung, gruppiert nach Art: `ANREDE` (`herr`, `herrn`, `hr.`, `frau`, `fr.`, `dr.`, `prof.`), `KOLLEGE`
  (`kollege`, `kollegin`), `ROLLE` (D-5, 20 Einträge, `assigned to` zweiwortig), `VON` (D-6, 11 Einträge),
  `SIGNATUR` (D-7.1, 17 Einträge), `GRUSS` (D-7.2, 9 Einträge), `TITEL` (`dr.`, `prof.`, `med.`).
- **Wortanfang:** Geprüft wird nur an Position `i`, vor der kein Wortzeichen (1.8) und keines von `_ - . @ \ /` steht
  (`xHerr`, `Haus-Dr.`, `\Herr` sind keine Auslöser).
- **Erstes Zeichen als Schnellfilter:** `Ausloeser` hält eine Tabelle `boolean[128]`, die für jedes ASCII-Zeichen sagt,
  ob ein Listeneintrag damit beginnt (groß und klein). Ist das Zeichen an `i` nicht ASCII oder nicht in der Tabelle,
  geht die Hauptschleife sofort weiter. Sonst werden nur die Einträge mit diesem Anfangsbuchstaben verglichen (Eimer je
  Buchstabe, feste Schranke: höchstens rund 10 Einträge zu höchstens 24 Zeichen).
- **Längster Eintrag gewinnt**, wenn sein Ende passt (`herrn` vor `herr`, `im auftrag von` vor `im auftrag`,
  `liebe grüße` (Signatur) vor `liebe` (Gruß), `guten morgen` vor allem anderen mit `g`).
- **Mehrwort-Einträge** (`gemeldet von`, `Mit freundlichen Grüßen`, `Assigned to`, `i. A.`): zwischen den Wörtern ein
  oder mehr U+0020 derselben Zeile; bei `i. A.`/`i. V.` auch null (`i.A.`, `i.V.`) wie in D-6.
- **Zeilenanfang** (Signatur, Gruß): Die Hauptschleife führt einen Merker „bisher nur Leerzeichen/Tab in dieser Zeile“;
  es wird nie zurückgelesen. `SIGNATUR` und `GRUSS` werden nur verglichen, wenn der Merker gesetzt ist.
- **Ende des Auslösers:** Für `ANREDE`, `KOLLEGE`, `VON`, `GRUSS` muss direkt dahinter eine Lücke (1.4 Nr. 0) beginnen –
  damit sind `Herrmann`, `Herrschaft`, `Frauenhofer`, `Kollegen`, `vonAnna` ohne Sonderregel ausgeschlossen. Für
  `ROLLE` gilt D-5 (`:`/`=`, davor höchstens ein Leerzeichen). Für `SIGNATUR` gilt 1.6.

### 1.4 Namensfolge (D-8, D-9 Nr. 2 bis 5, D-10)

`Namensfolge.lese(text, pos, kommaForm)` liefert einen Wert-Record ohne Text (`start`, `ende`, `woerter`, `ok`) oder
„keine Folge“. Gelesen wird nur vorwärts mit fester Schranke.

0. **Lücke vor der Folge:** 1 bis n Zeichen aus U+0020, U+00A0, U+202F; bei `ROLLE` zusätzlich Tab und 0 Zeichen
   (`Melder:Carl Testmann`). Kein Zeilenumbruch. Hinter `ANREDE` und `dr.`/`prof.` werden Titel (`Dr.`, `Prof.`,
   `med.`, beliebig viele, je mit Lücke) übersprungen; sie gehören nicht zum Fund (P-7).
1. **Initiale (optional):** Großbuchstabe, `.`, genau ein U+0020, dann muss ein Namenswort folgen; sonst keine Folge
   (`Dr. I. K. …`, P-6).
2. **Namenswort** (höchstens 30 Zeichen; das Lesen bricht beim 31. Zeichen ab): erster Codepoint Großbuchstabe
   (`isUpperCase` oder `isTitleCase`); danach nur Buchstaben ohne Großbuchstaben; innen ein `-` oder ein Apostroph
   (`'`, `’`) nur zwischen zwei Buchstaben, danach darf ein Großbuchstabe stehen. **Jeder Bindestrich-Teil** muss für
   sich die Form erfüllen (kein Teil nur aus Großbuchstaben, kein innerer Großbuchstabe) und darf nicht auf der
   Ausnahmeliste stehen (P-4: `Support-Team`, `IT-Betrieb`, `Hersteller-Hotline`, `Monitoring-System` sind keine
   Namenswörter). Gesamtlänge mindestens 2. Kein Namenswort ist auch ein Wort, hinter dem direkt ein kombinierendes
   Zeichen, eine Ziffer, `_`, `@`, `\`, `/` steht oder `.`/`-` mit folgendem Buchstaben oder folgender Ziffer
   (`Beispielmann.pdf`, `Beispielmann_2`, zerlegtes `u` + U+0308 → G-6).
3. **Ausnahmeliste:** Steht das ganze Wort darauf (1.5), ist es kein Namenswort. An erster Stelle: keine Folge. An
   zweiter Stelle: die Folge endet nach dem ersten Wort.
4. **Zweites Namenswort (optional):** genau ein U+0020, optional ein Partikel (`von`, `van`, `de`, `zu`, `vom`, `zur`,
   `der`, `den`, `ten`, `ter`) mit genau einem U+0020, dann ein Namenswort nach 2./3. Scheitert es, endet die Folge
   nach dem ersten Wort (der Partikel gehört dann nicht dazu). Ein drittes Wort wird nie gelesen (G-10).
5. **Komma-Form (nur wenn `kommaForm`, also hinter `ROLLE`, D-10):** Bestand die Folge aus genau einem Namenswort ohne
   Initiale und folgt `, ` (Komma, genau ein U+0020) und ein Namenswort nach 2./3., ist der Fund `Wort, Wort`
   einschließlich Komma (`Melder: Beispielmann, Tel. …` → nur `Beispielmann`, weil `Tel` auf der Liste steht).
6. **Rechtsform (D-9 Nr. 2):** Folgt auf die Folge ein U+0020 und ein ganzes Wort aus `GmbH`, `AG`, `KG`, `mbH`, `eG`,
   `e. V.`, `e.V.`, `OHG`, `UG`, `Co.`, ist es keine Folge. `Firma` und `Fa` stehen auf der Ausnahmeliste.
7. **Ende:** Satzzeichen hinter dem letzten Wort gehören nicht zum Fund. Genitiv-`s` gehört zum Wort (D-8).
   `[[NAME_1]]` beginnt mit `[` und ist nie eine Folge (D-9 Nr. 5).

### 1.5 Ausnahmeliste (D-9 Nr. 1, OF-A5, AK-35)

- Klasse `Ausnahmen` mit `private static final Set<String>` (kleingeschrieben, gefaltet nach 1.8), Javadoc mit den
  Gruppen (a) bis (e), höchstens 200 Einträge. Abgleich `enthaelt(text, von, bis)`: Länge prüfen, dann gefaltete Kopie
  von höchstens 30 Zeichen in einem wiederverwendbaren Puffer je Aufruf, dann Mengenabfrage – nur an Auslösern, also
  ohne Einfluss auf die Grundlaufzeit.
- Inhalt: alle Beispiele aus D-9 Nr. 1, dazu (P-5): **jedes einwortige Auslöserwort** aus D-4 bis D-7 ohne Punkt
  (`Melder`, `Bearbeiter`, …, `Hallo`, `Moin`, `Gruß`, …; sonst wäre `Melder: Melder:` ein Fund), die Titel- und
  Firmenkürzel ohne Punkt (`Dr`, `Prof`, `Hr`, `Fr`, `Fa`, `Dipl`, `Ing`, `Med`), Mehrzahlformen der Beispiele
  (`Kunden`, `Mitarbeitende`, …), Tageszeiten zu Gruppe (e) (`Morgen`, `Vormittag`, `Mittag`, `Nachmittag`, `Abend`,
  `Nacht`; wegen `Fr. Nachmittag`), und Werkzeugnamen aus den Negativbeispielen der AKs (`Web` wegen `Dr. Web`).
  Keine Personennamen, nichts Organisationsspezifisches, nichts aus Hold-out oder Ticket-Korpus abgeleitet.
- **Pflege nach der ersten Messung:** jede Ergänzung steht im Bericht des Tasks mit dem auslösenden Fall (Korpus, ID).
  Der Test `AusnahmenTest` prüft: höchstens 200; jeder Eintrag hinter `Herr ` und hinter `Melder: ` ergibt 0 Funde;
  kein Eintrag ist ein Vorname oder Nachname-Baustein aus `SynthetischeNamen`; jedes einwortige Auslöserwort steht darauf.

### 1.6 Regeln je Quelle

| Quelle | Auslöser | Danach | Konfidenz |
|--------|----------|--------|-----------|
| `name-anrede` | `ANREDE` (+ Titel) | Lücke, Folge (1.4) | 0,90 |
| `name-anrede` | `KOLLEGE` | Lücke, Folge | 0,85 |
| `name-rolle` | `ROLLE`, höchstens ein U+0020, dann `:` oder `=` | Lücke mit Tab, auch leer; Folge mit Komma-Form | 0,85 |
| `name-von` | `VON` | Lücke, Folge | 0,80 |
| `name-signatur` | `SIGNATUR` am Zeilenanfang | siehe unten | 0,80 |
| `name-gruss` | `GRUSS` am Zeilenanfang | Lücke, Folge, **direkt** `,` oder `!` | 0,75 |

**Signatur (D-7.1):** Hinter der Formel (a) auf derselben Zeile: optional `,`, dann Lücke, dann eine Folge, dann
optional ein `,` oder `.`, dann nur U+0020/Tab bis Zeilenende oder Textende; oder (b) optional `,` und nur
U+0020/Tab bis zum Zeilenende, dann die nächste Zeile oder – wenn diese nur U+0020/Tab enthält – die übernächste. Die
Namenszeile besteht aus optionalem führendem U+0020/Tab, einer Folge, optional `,` oder `.`, optional U+0020/Tab,
dann Zeilenende oder Textende. Sonst kein Fund. Zeilenumbruch: LF, CR, CR LF (als ein Umbruch), U+0085, U+2028,
U+2029. Gelesen werden höchstens die Formelzeile, eine Leerzeile und eine Namenszeile; die Namenszeile wird nach
höchstens 2 × 30 + Partikel + Initiale + wenigen Zeichen abgebrochen (feste Schranke).

**Weiterlesen nach einem Auslöser (P-8):** Mit Fund liest die Hauptschleife hinter dem Fund weiter. Ohne Fund liest sie
am **Anfang des Worts hinter der Lücke** weiter (nie davor). So werden `Hallo Herr Beispielmann,` (Gruß scheitert an
`Herr`, dann trifft die Anrede) und `Frau und Herr Beispielmann` richtig behandelt.

### 1.7 Hauptschleife, Linearität, Sparsamkeit (OF-A4, AK-30)

```
i = 0; zeilenanfang = true
solange i < n:
  c = text.charAt(i)
  wenn Zeilenumbruch(c): zeilenanfang = true; i++; weiter
  wenn c == ' ' oder c == '\t': i++; weiter
  wenn c < 128 und ERSTES[c] und Wortanfang(i):          // Tabelle, ein Zeichen zurück
      t = Ausloeser.laengster(text, i, zeilenanfang)
      wenn t != null: r = regel(t); ggf. Fund; i = r.weiter (> i); zeilenanfang = r.zeilenanfang; weiter
  zeilenanfang = false; i += Länge des Codepoints
```

- Jede Position wird von der Hauptschleife höchstens einmal betreten. Nach einem gescheiterten Auslöser wird das Wort
  hinter der Lücke höchstens noch einmal gelesen; die Namensfolge liest höchstens rund 80 Zeichen (2 Wörter zu 30,
  Partikel, Initiale, Komma-Form, Rechtsform), dann bricht sie ab. Lücken und Titelketten werden genau einmal
  übersprungen und nie wiederholt. Zurückgelesen wird genau ein Zeichen (Wortanfang). Zusätzlicher Speicher konstant
  plus Funde. Kein regulärer Ausdruck, keine Rekursion.
- **Kosten ohne Auslöser:** ein `charAt`, ein Vergleich und ein Tabellenzugriff je Zeichen; der Auslöservergleich
  scheitert meist am zweiten Zeichen. Ziel: Erkenner allein deutlich unter den rund 130–150 ms des Telefon-Erkenners
  an der Eingabe von `LaufzeitUnterLastTest` (Telefon-Plan Nachtrag T-4 Nr. 5).
- **Ausgabe** sortiert und überlappungsfrei (jeder Fund beginnt hinter dem vorigen), Voraussetzung für (e).
- **Grenzlast (AK-30), erwartete Fundzahl je Eingabe** (Formeln in T-2 festgeschrieben; `k` = Wiederholungen): `Herr `
  → 0; `Herr Beispielmann ` → k; `Melder: ` → 0 (`Melder` auf der Liste); `Melder: Anna Beispielfrau` LF → k;
  `Viele Grüße` LF → 0; `Viele Grüße` LF LF → 0; `Hallo Anna,` LF → k; `i. A. ` → 0; `gemeldet von ` → 0; `Dr. ` → 0;
  `Herr ` + ein Wort aus einer Million Buchstaben → 0; `Melder: ` + Großbuchstaben-Wörter → 0; `Herr` + eine Million
  Leerzeichen → 0; `Melder: Anna` + eine Million `-` → 1.

### 1.8 Zeichenklassen (OF-A6, AK-29)

Gelesen wird nach Codepoints (`codePointAt`, `Character.charCount`), wie in `TelefonZeichen`.

- **Wortzeichen** (Grenzen): `Character.isLetterOrDigit(cp)`, kombinierende Zeichen (Mn, Mc, Me) und `_`.
- **Leerzeichen:** zwischen Auslöser/Titel und Name U+0020, U+00A0, U+202F (geschütztes Leerzeichen ist in
  `Herr Beispielmann` typografisch üblich; mehr Schutz, kein zusätzliches Fehlalarmrisiko, weil der Auslöser bleibt);
  Tab nur hinter `ROLLE`. **Innerhalb** der Namensfolge nur genau ein U+0020 (Leitlinie „im Zweifel zählt nicht“,
  neue Grenze G-15).
- **Vergleich der Auslöser und der Ausnahmeliste (P-3):** zeichenweise; ASCII `A`–`Z` → `a`–`z`, `Ä Ö Ü` → `ä ö ü`;
  jedes andere Zeichen nur exakt. Kein `toLowerCase` auf Text. Das entspricht für diese Listen `Locale.ROOT` ohne dessen
  Längenänderungen: `İ` und `ẞ` passen nie (`Hİ Anna,` ist kein Gruß), zerlegte Umlaute passen nie.
- **Fundgrenzen** liegen immer vor einem Großbuchstaben bzw. hinter einem Buchstaben; kein Fund beginnt oder endet in
  einem Surrogatpaar.

### 1.9 Platzhalter, Profil, Oberfläche

- `Pseudonymizer` nummeriert über alle Typen fortlaufend (Telefon-Plan P-1, gelesen in `TelefonReferenzTicketTest`). Im
  Referenz-Ticket steht der Name vor der E-Mail-Adresse: `Melder: [[NAME_1]] ([[EMAIL_2]]), Tel. [[TELEFON_3]]`; alle
  späteren Platzhalter verschieben sich um eins (P-1). AK-4 lautet entsprechend `Melder: [[NAME_1]], Tel. [[TELEFON_2]]`.
- `Beschriftungen`: Eintrag `NameTypen.NAME.name()` → „Personenname“ in der bestehenden `Map.ofEntries`; eingebaute
  Beschriftung vor Profil-Anzeigename wie bisher.
- Profil: `ProfilLeser.EINGEBAUTE_TYPEN` und `EigeneBegriffe.VERBOTENE_TYPEN` enthalten `NAME` nicht (gelesen);
  nichts zu ändern (D-14).

## 2. Betroffene Module, Pakete, Typen

### 2.1 Produktivdateien

| Datei | Task | Änderung |
|-------|------|----------|
| `core/…/recognizer/name/package-info.java` (neu) | T-3, T-6 | Paketbeschreibung |
| `core/…/recognizer/name/NameTypen.java` (neu) | T-3 | Typ, Einordnungsprüfung |
| `core/…/recognizer/name/NameZeichen.java` (neu) | T-3 | 1.8 |
| `core/…/recognizer/name/Ausnahmen.java` (neu) | T-3, ggf. T-4/T-5 | 1.5 (Ergänzungen nur mit Bericht) |
| `core/…/recognizer/name/Namensfolge.java` (neu) | T-3, T-4 | 1.4 (Komma-Form in T-4) |
| `core/…/recognizer/name/Ausloeser.java` (neu) | T-3, T-4, T-5 | `ANREDE`, `KOLLEGE`, `TITEL` (T-3); `ROLLE` (T-4); `VON`, `SIGNATUR`, `GRUSS` (T-5) |
| `core/…/recognizer/name/NameRecognizer.java` (neu) | T-3, T-4, T-5, T-6 | 1.6/1.7 je Quelle; Javadoc vollständig in T-6 |
| `core/…/recognizer/TextScanner.java` | T-3 | Einordnung, `stufen`, `lueckenMitBuchstaben`, `Rest`, Index 13, Javadoc (nur in T-3) |
| `core/…/recognizer/ProfilScanner.java` | T-3 | NAME-Stufe hinter Profil und Begriffen, Javadoc (nur in T-3) |
| `ui/…/logik/Beschriftungen.java` | T-3 | ein Eintrag |
| `ui/…/logik/Texte.java` | T-6 | `HINWEIS_VOR_KOPIEREN`, `HINWEIS_ERKENNUNG` (D-16), `LEER_NACH_SCAN` (P-11, Freigabepunkt 4) |
| `docs/betrieb/erste-schritte.md`, `README.md`, `Plan.md` | T-6 | AK-33.2 bis AK-33.4 |

Unverändert (belegt durch `KernQuellenSiegelTest` bzw. Differenztests): das Profil-Paket, `ConflictResolver`,
`Recognizer`, `Finding`, `FindingType`, `ConfidenceLevel`, `Pseudonymizer`, `Reidentifier`, `PlaceholderSyntax`, alle
bisherigen Erkenner, `Sitzung`, alles in `io`, `vault`, Produktcode von `app`, alle POMs.

### 2.2 Signaturskizzen

```java
package de.skillshield.core.recognizer.name;

public final class NameTypen {
    public static final FindingType NAME = new FindingType("NAME");
    public static boolean istNametyp(FindingType type) { ... }      // NullPointerException "type"
}

public final class NameRecognizer implements Recognizer {
    public static final String QUELLE_ANREDE = "name-anrede";
    public static final String QUELLE_ROLLE = "name-rolle";
    public static final String QUELLE_VON = "name-von";
    public static final String QUELLE_SIGNATUR = "name-signatur";
    public static final String QUELLE_GRUSS = "name-gruss";
    // KONFIDENZ_ANREDE 0.90, KONFIDENZ_KOLLEGE 0.85, KONFIDENZ_ROLLE 0.85, KONFIDENZ_VON 0.80,
    // KONFIDENZ_SIGNATUR 0.80, KONFIDENZ_GRUSS 0.75
    @Override public List<Finding> detect(String text) { ... }        // NullPointerException "text"
}

// paketintern
final class Ausloeser {
    enum Art { ANREDE, KOLLEGE, ROLLE, VON, SIGNATUR, GRUSS }
    record Treffer(int ende, Art art) { }                             // nur Zahlen
    static Treffer laengster(String text, int pos, boolean zeilenanfang) { ... }
    static boolean kannBeginnen(char c) { ... }
}
final class Namensfolge {
    record Folge(int start, int ende, int woerter) { }                // nur Zahlen
    static int lueckeEnde(String text, int pos, boolean mitTab) { ... }
    static int titelEnde(String text, int pos) { ... }
    static Folge lese(String text, int pos, boolean kommaForm) { ... } // null = keine Folge
}
final class Ausnahmen { static boolean enthaelt(String text, int von, int bis) { ... } static int anzahl() { ... } }
final class NameZeichen { static boolean istWortzeichen(int cp); static boolean istZeilenumbruch(int cp);
    static boolean istLueckenzeichen(int cp, boolean mitTab); static char falte(char c); }
```

```java
// TextScanner, Skizze der Aenderung (Paket recognizer)
record Stufen(List<Finding> bisher, List<Finding> namen) { }          // paketintern
Stufen stufen(String text) { ... bisheriger Ablauf ...; return new Stufen(lueckenMitZiffern(text, telefon, e3), namen); }
public List<Finding> scan(String text) { Stufen s = stufen(text); return lueckenMitBuchstaben(text, s.namen(), s.bisher()); }
static List<Finding> lueckenMitBuchstaben(String text, List<Finding> kandidaten, List<Finding> alt) { ... }
// standard(): ..., new TelefonRecognizer(), new NameRecognizer()     (Index 13)

// ProfilScanner.scan
TextScanner.Stufen s = basis.stufen(text);
List<Finding> ergebnis = TextScanner.luecken(text, detect(profil, text, 0), s.bisher());
if (begriffe != null) { ergebnis = TextScanner.luecken(text, detect(begriffe, text, 1), ergebnis); }
return TextScanner.lueckenMitBuchstaben(text, s.namen(), ergebnis);
```

`Stufen` bleibt paketintern; `Finding.toString()` enthält keinen Originalwert (gelesen), es entsteht also auch über
das Record kein Klartext.

## 3. Wiederverwendung

- **Produkt:** Lückenregel und `Bestand` im `TextScanner` (samt Beweis), `ConflictResolver`, `Recognizer`, `Finding`,
  `FindingType`, `ConfidenceLevel`, `Pseudonymizer`/`Reidentifier`, `ProfilScanner`, `Beschriftungen.typ`. Muster des
  handgeschriebenen Lesers: `TelefonRecognizer`, `Kontextwoerter`, `TelefonZeichen`.
- **Tests:** `TextScannerStandTelefon`/`TelefonStand` (Vorlage Kopie und Stand), `TelefonDifferenzTest` (Regeln 1–5, mit
  Profil A/B und Begriffen), `TelefonPruefstand` mit `AKTIVE_KATEGORIEN` und Wächter der Freischaltung,
  `TelefonPositivKorpus`, `Telefon*Generator`, `TelefonGrenzlastEingaben`/`TelefonGrenzlastTest`, `TelefonGesamtTest`
  (Grenze→Test, Javadoc-Prüfung), `TelefonKorpusWaechterTest` (Vorlage Wächter mit Selbsttests),
  `ProfilStandSiegelTest.NAMEN` (die 22 Bestandsmengen), `profil-a.txt`, `profil-b.txt`, `SynthetischeTelefon` (`N2`),
  `SynthetischeKvNummern`, `SynthetischeGeheimnisse`, `Laufzeitvergleich`, `Anfuehrungszeichen` (Eingabe von
  `LaufzeitUnterLastTest`), `KlartextFreiheitTest`, `ArchitekturRegelnTest`, `KernQuellenSiegelTest`,
  `BeschriftungenTest`, app `ReferenzTicketStand`, `ErsteSchritteBeispielTest` (läuft neue Beispiele automatisch mit).

## 4. Neue Abhängigkeiten

Keine. Keine Bibliothek, kein Build-Plugin, keine POM-Änderung, keine Namensliste. Produkt nur `java.lang` und
`java.util` (Positivliste von `ArchitekturRegelnTest`).

## 5. Sicherheits- und Datenschutzaspekte

- **Offline:** kein Netzwerk-, DNS-, Datei- oder Prozesszugriff, kein Wörterbuch (AK-31; security sucht im Paket `name`
  nach `java.net`, `java.io`, `java.nio`, `InetAddress`, `Files`, `ProcessBuilder`).
- **Schutz geht nie zurück:** NAME-Stufe als letzte Lückenstufe, auch hinter Profil und Begriffen (1.1); kein
  bestehender Fund ändert sich; entfallen dürfen nur Reststücke ohne Buchstaben.
- **Kein Klartext:** neue Klassen werfen nur `NullPointerException("text"/"type")`, haben keinen Zustand und kein
  `toString()` mit Inhalt; die Records enthalten nur Zahlen. Testmeldungen nennen Fall-IDs, Zeilen und Zahlen, nie
  Namen (`KlartextFreiheitTest` erweitert, AK-26).
- **DoS:** linear, feste Schranken, kein regulärer Ausdruck (1.7); 14 Grenzlast-Eingaben.
- **Restrisiko, bewusst:** freistehende Namen bleiben stehen (G-1); Hinweistexte und Anleitung sagen das ab T-6.
- **Fehlalarme** geben nichts preis, schaden aber dem Ziel (Lernbeispiele mit ersetzten Fachbegriffen); sie werden je
  Quelle gemessen, und eine Quelle mit nicht behebbaren Fehlalarmen entfällt (6.6).
- **Testdaten:** nur erfundene Namen aus `SynthetischeNamen`; `Thomas Krüger` steht in **keiner** neuen Datei als
  Literal (Testwerte werden zur Laufzeit dem Ticket entnommen, P-9).

## 6. Verbindliche Regeln für engineer und Prüfer

Weiter gelten Kap. 6 des Telefon-Plans und seine Nachträge: kein regulärer Ausdruck im Produkt, Zeilen höchstens
120 Zeichen, keine `\uXXXX`-Escapes in neuen oder geänderten Produktzeilen (Sonderzeichen als `(char) 0x…`), kein
`System.out`/`System.err`, keine Mindestzahl gesenkt, kein Seed geändert, Testmeldungen ohne Textinhalt, Dateien nur mit
Edit/Write, **kein `mvn install`**, Tests schreiben nur in `@TempDir` oder `target`.

### 6.1 Builds

- **Abschlusslauf eines Tasks** (ab T-4, voller Build, rund 45 Minuten):
  `mvn -B -o clean verify -Dmaven.test.failure.ignore=true`. Erlaubt ist **nur** der bekannte Fehlschlag in
  `LaufzeitUnterLastTest` (Telefon-Plan Nachtrag T-4 Nr. 6); jeder andere Fehlschlag oder Fehler ist ein Mangel. Der
  Bericht nennt Tests, Fehlschläge und Übersprungene je Modul aus den Surefire-/Failsafe-Berichten.
- T-1, T-2: `mvn -B -o -pl skillshield-core clean verify -Dmaven.test.failure.ignore=true` (gleiche Regel).
- T-3: `mvn -B -o -pl skillshield-core,skillshield-ui clean verify -Dmaven.test.failure.ignore=true` und gezielt
  `mvn -B -o -pl skillshield-app -am test -Dtest=ReferenzTicketStandTest,BedienungTest,ErsteSchritteBeispielTest,KorpusZahlenTest
  -Dsurefire.failIfNoSpecifiedTests=false` (T-3 darf keine App-Fundliste ändern; der Lauf bestätigt das).
- Tests mit Bildschirm (`-Dui.headless=false`) laufen nie automatisch; was nur dort prüfbar ist, ist „nicht geprüft“.
- Ein abgebrochener Build ist „nicht ausgeführt“. Zeitprüfungen nach Telefon-Plan 6.1 (einmal auf entlastetem Rechner
  wiederholen, beide Läufe berichten, nichts lockern). `Laufzeitvergleich.K_PFAD_SCANNER` und `LaufzeitUnterLastTest`
  werden nicht angefasst.

### 6.2 Testdaten und Wächter (D-18, AK-32, OF-A8)

- **`de.skillshield.core.SynthetischeNamen`** (T-1, danach nur Ergänzungen): Vornamen `Anna`, `Berta`, `Carl`, `Dora`,
  `Emil`, `Frieda`, `Jürgen`, `Maria`; Nachnamen nur aus Vorsilben `Beispiel`, `Muster`, `Test`, `Demo`, `Probe`,
  `Fiktiv`, `Prüf` (Umlaut-Baustein) und Endungen `mann`, `frau`, `berg`, `stein`, `hof`; Formen mit Bindestrich
  (`Beispiel-Musterfrau`), Apostroph (`O'Beispiel`), Genitiv-`s`; Partikel aus D-8. Methoden für Generatoren
  (Zufall mit übergebenem `Random`). Keine echten Personen-, Arzt- oder Patientennamen.
- **Keine zerlegten Literale:** Außerhalb von `SynthetischeNamen` wird kein Name aus Teilen zusammengesetzt
  (`"Beispiel" + "mann"`), damit der Wächter alles sieht. Generatoren nehmen Namen nur aus `SynthetischeNamen`.
- **`NamenWaechterTest`** (T-1, ergänzt in T-2): prüft jede Kern-Testdatei, deren Name mit `Name` beginnt oder die
  `SynthetischeNamen` benutzt, dazu `recognizer/TextScannerStandName.java`, alles unter `src/test/resources/de/
  skillshield/core/name/`, sowie `../docs/betrieb/erste-schritte.md` und `../README.md`. Verstoß: ein Namenswort
  (eigene, einfache Referenzlesung im Test) direkt hinter einem Auslöser aus D-4 bis D-7 (alle Listen, eigene Kopie im
  Test), das weder aus den Bausteinen gebildet ist noch auf der Erlaubnisliste des Wächters steht (Fachwörter aus
  `name/wortliste.txt` ab T-2, dazu die Nicht-Namen aus den AK-Beispielen wie `Web`, `Welt`, `Nagios`). Zusätzlich:
  (1) die Menge der geprüften Dateien enthält jede Datei nach obiger Regel (Selbstprüfung gegen das Vergessen neuer
  Dateien, Telefon-Erfahrung); (2) in T-3, T-4, T-5 je ein Test, dass jede Produktliste aus `Ausloeser` in der Kopie des
  Wächters enthalten ist; (3) Selbsttests je Verstoßart mit einem Namen außerhalb der Bausteine (zur Laufzeit gebildet).
  Meldung: Datei, Zeile, Art – nie der Wert. `Thomas Krüger` braucht keine Ausnahme (P-9).
- **Bestehende Wächter bleiben unverändert** (`TestdatenSynthetischTest`, `ErsteSchritteWaechterTest`,
  `TestdatenWaechterTest`). Rufnummern nur `SynthetischeTelefon.N2`.
- Korpusdateien UTF-8 ohne BOM, LF, `# Kategorie: …`, `\n`/`\t` als Zeichenpaare (Leser wie im Telefon-Prüfstand).

### 6.3 Eingefroren

- Ab Abnahme T-1: `TextScannerStandName`, `NameStand` (nur Ergänzungen), `SynthetischeNamen` (nur Ergänzungen), die
  Ist-Werte in `NameVorabMessungTest`.
- Ab Abnahme T-2: alle Korpusdateien unter `name/`, `NamePositivKorpus`, Generatoren samt Seeds,
  `NameGrenzlastEingaben` samt Formeln, die Prüflogik der Prüfstandtests, alle `SIEGEL_*`. Danach erlaubt: Status in
  `QUELLEN_STATUS` ändern (6.6), Ist-Zahlen eintragen, Erlaubnisliste des Wächters nur um Fachwörter ergänzen (mit
  Bericht). **Ein Treffer in einem Korpus ändert die Regel, nie den Korpus.** Die Referenzlesungen (Wächter,
  Differenztest Regel 5) ändern sich nur mit Zustimmung der Hauptsitzung an genau der benannten Stelle (OF-A9 b).
- Immer: alle eingefrorenen Kopien, Siegel, Generatoren und Seeds der Vorgänger – Ausnahmen nur nach 6.4 und 6.5.

### 6.4 Umstellregeln für Bestandstests (AK-14)

Nur die in Kap. 8 genannten Umstellungen sind vorgesehen. Schlägt ein anderer bestehender Test an, prüft der engineer
mit `NameDifferenzTest`, ob der einzige Unterschied **zusätzliche** Funde mit einer Quelle aus D-3 sind.

- **Regel „Liste“:** Ein Test hält die Erkennerliste von `standard()` fest → `NameRecognizer` an Index 13, Zahl 13 → 14;
  ein Test hält den Fehlerindex des Profil-/Begriffs-Erkenners fest → 13 → 14 bzw. 14 → 15.
- **Regel 1 (Filter nur wo nötig):** Der Test vergleicht Fundlisten oder Siegel mit einem Stand vor diesem Feature
  **und wird ohne Filter nachweislich rot** → Scanfunktion mit `NameStand.ohneNamenFunde(…)` umhüllen oder
  `NameStand.standardOhneName()` nehmen. Erwartungswerte und Siegel bleiben. Kommentar
  `Umgestellt durch personennamen-erkennung T-n: <Menge>, <Zahl> NAME-Funde`. Wo der Test ohne Filter grün ist, kommt
  kein Filter hinein (Telefon-Plan Nachtrag T-3 Nr. 5).
- **Regel 2 (Erwartung umstellen):** Der Test hält „kein Fund“ für einen Text fest, in dem dieses Feature jetzt einen
  Namen hinter einem Auslöser erkennt → Erwartung auf den NAME-Fund umstellen, alte und neue Erwartung im Kommentar.
- **Regel 3:** Ein Test, der über die `Sitzung` läuft und das Referenz-Ticket festhält, kann nicht filtern → Erwartung
  um den NAME-Eintrag ergänzen (Regel 2 sinngemäß).
- **Regel 4 (Befund):** Jede andere Abweichung → anhalten, der Hauptsitzung melden. Insbesondere: ein neuer Fund in einer
  Zeile ohne Auslöser, ein veränderter Bestandsfund, ein entfallener Profil- oder Begriffs-Fund, ein Fund über einem
  Nicht-Namen (Fehlalarm → 6.6).

Jede Umstellung steht einzeln im Bericht des Tasks (Test, Regel, Menge, Zahl). `NameStand.QUELLEN` ist ein Literal mit
den fünf Quellen; T-6 gleicht es mit den Produktkonstanten ab.

### 6.5 Siegel-Nachtrag `KernQuellenSiegelTest`

- T-3: neue Ausnahme `de/skillshield/core/recognizer/name/` (nur während der Entwicklung, mit Selbsttest); neuer Wert
  für `TextScanner.java`. Kommentar `Siegel-Nachtrag personennamen-erkennung T-3: TextScanner – Lueckenstufe NAME,
  stufen(), NameRecognizer an Index 13`. `ProfilScanner.java` ist dort bereits Ausnahme (gelesen); seine Änderung belegen
  `ProfilScannerNameStufeTest` und der Differenztest. Ab T-4 wird `TextScanner.java` nicht mehr angefasst.
- T-6: Die Ausnahme `name/` entfällt; die sieben Dateien des Pakets bekommen feste Siegelwerte (wie Telefon T-5).

### 6.6 Weglass-Regel D-19: Messung, Entscheidung, Abschaltung

- **Messung je Quelle:** in dem Task, der die Quelle baut (T-3 `name-anrede`, T-4 `name-rolle`, T-5 `name-von`,
  `name-signatur`, `name-gruss`), an Negativkorpus, Negativ-Generator, Ticket-Korpus (je Quelle: richtig, Fehlalarm,
  übersehen) und an den Zusatzfunden in den Bestandsmengen; in T-5 zusätzlich am Hold-out über alle Quellen.
  **Fehlalarm** ist ein NAME-Fund, der keinen markierten Namen trifft **oder über den markierten Namen hinausreicht**
  (zum Beispiel `Musterfrau Rückmeldung` statt `Musterfrau`). Ein Fund, der nur einen Teil des Namens trifft (G-10),
  zählt als „teilweise übersehen“.
- **Was der engineer selbst darf (mit Bericht je Fall):** (a) einen Eintrag der Ausnahmeliste ergänzen (Gruppe passend,
  kein Personenname, höchstens 200); (b) eine engere Form derselben Regel aus dieser Liste anwenden: E-1 Endungsregel
  (ein Namenswort, das auf eine kleine geschlossene Liste von Fachwort-Endungen wie `team`, `system`, `dienst`,
  `gruppe`, `rechte`, `zugriff`, `support` endet, ist keines); E-2 zweites Namenswort nicht, wenn es auf `ung`, `heit`,
  `keit`, `schaft`, `tion`, `tät`, `nis` endet; E-3 bei `name-gruss` nur ein Namenswort. Jede engere Form ist eine neue
  Grenze (G-n) im Bericht.
- **Was er nicht darf:** Korpus ändern, Referenzlesung ändern, eine Quelle eigenmächtig abschalten.
- **Entscheidung:** Bleibt nach (a)/(b) ein Fehlalarm, hält der engineer an und meldet Fall-ID, Quelle und Text-Art
  (ohne Namen). **Die Hauptsitzung entscheidet** nach D-19; Reihenfolge: zuerst `name-gruss`, dann `name-von`,
  `name-signatur`, `name-rolle`, zuletzt `name-anrede` (gilt, wenn ein Fehlalarm aus dem Zusammenspiel zweier Quellen
  entsteht; sonst entfällt die Quelle des Fehlalarms).
- **Abschaltung:** Liste und Zweig der Quelle werden aus `Ausloeser`/`NameRecognizer` gelöscht (kein Schalter im
  Produkt). Im Prüfstand wechselt ihr Status in `QUELLEN_STATUS` auf `ENTFALLEN`: Positivfälle und Generatorfälle dieser
  Quelle erwarten dann **keinen** NAME-Fund an der markierten Stelle (Korpus unverändert); ihre AK gelten als entfallen;
  die Quelle wandert in die Grenzen (Javadoc, Dokumente, T-6), Hinweistexte nennen sie nicht (D-16 ggf. durch die
  Hauptsitzung angepasst).
- **Wächter der Freischaltung** (`NameQuellenWaechterTest`, T-2): Status je Quelle `AUS` (noch nicht gebaut), `AKTIV`,
  `ENTFALLEN`. Über alle Korpora und die ersten 20 000 Texte je Generator darf kein Fund eine Quelle mit Status `AUS` oder
  `ENTFALLEN` tragen; ab T-6 gilt außerdem: Menge der Produktkonstanten = Menge `AKTIV`.

## 7. Messplan

### 7.1 Vermutungen, die T-1 bestätigen muss (OF-A1, OF-A3)

| Nr. | Vermutung (durch Lesen) | Folge bei Abweichung |
|-----|--------------------------|----------------------|
| V-1 | Referenz-Ticket mit `ALT`: die zehn Funde aus `ReferenzTicketStand.OHNE_PROFIL`; `[62,75)` (`Thomas Krüger`) ist frei; ebenso mit Profil A (11 Funde), Profil B (20), `ArvisPro` gemerkt (11) | Name abgedeckt → **anhalten**, AK-34 nicht wie gefordert erreichbar |
| V-2 | Platzhalter nach dem Feature: `NAME_1`, `EMAIL_2`, `TELEFON_3`, alle späteren +1 | Erwartung in T-4 nach Messung |
| V-3 | `D:\Daten\Herr Beispielmann\Export.log`: PFAD-Fund endet am Leerzeichen; `Herr` steht hinter `\` (kein Wortanfang) und `Beispielmann` vor `\` (kein Namenswort) → kein NAME-Fund, Rest bleibt Klartext (Bestandslücke wie Telefon Nachtrag T-3 Nr. 3) | als Grenze festhalten, melden |
| V-4 | `https://wiki.kv-beispiel.example/Frau-Musterfrau`: ein URL-Fund über alles | Bestand geht vor |
| V-5 | `Herr Beispielmann@kv-beispiel.example`, `Melder: anna.beispielfrau@…`, `Name <adresse>`, `Herr Beispielmann (KVBSP\abeispiel)` mit und ohne Profil-Domäne: EMAIL- bzw. Konto-Fund wie heute, keine Überlappung mit dem künftigen Namensbereich | Teilüberlappung einzeln berichten |
| V-6 | Bestandstexte mit Auslöser + großgeschriebenem Wort (Grep): `RoundtripKorpusTest` (`ak12-vier-woerter`, `kl-sperr-gegenprobe-vier-fuellwoerter`, `kt-ak18-vier-fuellwoerter`, `kn-ak9-vier-fuellwoerter`, `ko-ak11-kontextwort-weit-weg`), `RoundtripFuzzTest` (`Frau Beispiel`, `Herr Beispiel, `, `Herrn Muster.`), Telefon-Tests mit `Herr Muster` (`TelefonKontextTest`, `TelefonPositivKorpus`, `TelefonProfilTest`), `telefon/negativkorpus.txt` (4 Zeilen), `begriffe-negativkorpus.txt` (3 Zeilen), Referenz-Ticket Z. 2. KV-Fälle mit Initialen (`Prof. I. K. …`, `Dr. M. A. …`, `Herr A I K`) ergeben keinen Fund (1.4 Nr. 1) | Liste vervollständigen, je Eintrag Regel aus 6.4 |
| V-7 | Die Eingaben von `LaufzeitUnterLastTest` (`Anfuehrungszeichen.gemischt(40_000)`, `"/a/b " × 200 000`, Begriffe-Fall 7) enthalten keinen Auslöser → keine NAME-Funde; die festen Fundzahlen dort bleiben | sonst **anhalten** (der Test darf nicht angefasst werden) |
| V-8 | Profil A/B und gemerkte Begriffe überlappen in keiner Bestandsmenge einen künftigen NAME-Bereich | jede Überlappung einzeln berichten |
| V-9 | Tests, die den Fehlerindex 13/14 des Profil-/Begriffs-Erkenners festhalten (`ProfilScannerTest`, `ProfilScannerStufenTest`, ggf. `KlartextFreiheitTest`) | Liste ergänzen (Regel „Liste“) |
| V-10 | Kein Bestandstest außer den in V-6 genannten enthält einen Gruß am Zeilenanfang mit Namen, `gemeldet von`/`i. A.` mit Namen oder ein Rollenwort mit `:` (außer Telefon-Tests mit `Melder:` und dem Ticket) | Liste für T-4/T-5 ergänzen |
| V-11 | Basiswerte: Laufzeit `ALT` an den 14 Grenzlast-Eingaben und an der Eingabe von `LaufzeitUnterLastTest`; Zustand von `LaufzeitUnterLastTest` einzeln (grün) und im vollen Lauf (rot, angenommene Grenze) | Basiswert im Bericht |

Allgemein: Liegt bei einem Positivbeispiel heute ein Fund auf dem Namen, gilt „Bestandsfund unverändert, Reststücke
nach Lückenregel“, einzeln berichtet; trifft das ein ganzes AK, meldet die Hauptsitzung es vor dem betreffenden Task.

### 7.2 Einfrieren und Differenztest (AK-14, AK-15)

- **`TextScannerStandName`** (T-1, Paket `de.skillshield.core.recognizer`): wörtliche Kopie von `TextScanner` (Stand
  T-1) ohne `standard()`, statt dessen `ALT` mit den 13 heutigen Erkennern in derselben Reihenfolge.
- **`NameStand`** (T-1): `QUELLEN`, `istNameFund`, `ohneNamenFunde(List)`, `ohneNamenFunde(Function)`,
  `altMitProfil(P)`, `altMitProfilUndBegriffen(P, B)` (Kopie der Lückenregel zweimal hinter `ALT.scan`); ab T-3
  `standardOhneName()`.
- **`NameDifferenzTest`** (T-1, fortgeschrieben bis T-6) über die 22 Mengen aus `ProfilStandSiegelTest.NAMEN`, die
  Korpora von Server und Telefon, die Name-Korpora (außer Hold-out bis T-5) und die ersten 20 000 Texte jedes Generators
  der Vorgänger und dieses Features (vollständig in T-6): (1) jeder Fund von `ALT` steht feldgleich in `standard()`;
  (2) jeder weitere Fund hat Typ `NAME`, eine Quelle aus D-3 mit Status `AKTIV` und überlappt keinen Fund von `ALT`;
  (3) Abdeckung neu = alt ∪ (NAME-Kandidaten ohne Reststücke ohne Buchstaben); (4) keine Quelle `zusammengelegt`;
  (5) **jeder weitere Fund liegt in einer Zeile mit Auslöser** (einfache, unabhängige Suche im Test; bei
  `name-signatur` in einer der zwei Zeilen davor). **Mit Profil A, B und Begriffen:** `ProfilScanner(standard(), P[, B])`
  gegen `altMitProfil(UndBegriffen)`: jeder alte Fund feldgleich (auch die Profil- und Begriffs-Funde – nach 1.1
  ausnahmslos); weitere Funde nur NAME. Zahl der Zusatzfunde je Menge exakt festgehalten (T-1: alle 0) und jeder
  einzeln im Bericht (`messung-tN-zusatzfunde.txt`: Menge, Index, Bereich, Quelle, Einordnung gewollt/Fehlalarm).

### 7.3 Prüfstand (T-2, vor jeder Erkennerlogik)

- **Negativkorpus (AK-19):** `name/negativkorpus.txt`, mindestens 400 Sätze, Kategorien (a) bis (i) je mindestens 25,
  darunter alle Negativbeispiele aus AK-3, AK-6 bis AK-8, AK-10 bis AK-13 und die Fast-Treffer (Wortteil, Zeilenumbruch,
  fehlender Doppelpunkt, Markdown, Rechtsform, nur Großbuchstaben, innerer Großbuchstabe, Ziffer, Unterstrich).
  Erwartung: 0 NAME-Funde.
- **Hold-out (AK-20):** `name/holdout.txt`, mindestens 100 Sätze der Kategorien a, c, d, f, i, eigene Datei, eigenes
  Siegel; der Test `NameHoldoutTest` ist bis T-5 abgeschaltet (Status-Konstante, Wächter prüft, dass sie erst in T-5
  umgestellt wird). Die Trennung ist organisatorisch: Wer in T-3 bis T-5 Regeln oder Ausnahmeliste schreibt, öffnet die
  Datei nicht; reviewer prüft, dass keine Ergänzung der Ausnahmeliste ein Wort nur aus dem Hold-out enthält.
- **Gemischter Ticket-Korpus (AK-24):** `name/ticketkorpus.txt`, mindestens 300 Tickets (Betreff, Melderzeile,
  Beschreibung, Lösung, Gruß), mindestens 60 davon einzeln geschrieben, der Rest aus Bausteinen kombiniert und
  **als Datei** eingefroren. Markierung im Text: `{{N:<quelle>|<Name>}}` = an dieser Stelle muss genau dieser Fund mit
  dieser Quelle entstehen; `{{F|<Name>}}` = freistehender Name ohne Auslöser (kein Fund, wird nur gezählt). Bewusst
  enthalten: großgeschriebene Hauptwörter direkt hinter einem einzelnen Nachnamen (`Frau {{N:name-anrede|Musterfrau}}
  Rückmeldung geben`), Auslöser ohne Namen, Werkzeug-, Team- und Firmennamen hinter Auslösern. Bericht je Quelle:
  richtig, Fehlalarm, übersehen, teilweise übersehen; dazu Zahl der freistehenden Namen.
- **Positivkorpus (AK-22):** `NamePositivKorpus` (Java), mindestens 80 Fälle mit Fall-ID, Quelle, Text mit Markierung,
  Konfidenz; alle Positivbeispiele aus AK-1, AK-2, AK-4 bis AK-6, AK-8, AK-9, AK-11, alle Formen aus D-8, CRLF/LF,
  mehrere Funde je Zeile, mehrzeilige Briefe.
- **Generatoren (AK-21, AK-23):** `NameNegativGenerator` (fester Seed, zwei Läufe zu je 100 000: Wortliste mit Zahlen,
  Kennungen, Hosts, Pfaden, E-Mail-Adressen, Konten und erfundenen Namen **ohne** Auslöser; Auslöser in verletzter Form
  je Kategorie aus AK-21). `NamePositivGenerator` (fester Seed, 100 000 gültige Fälle, Namen nur aus `SynthetischeNamen`).
  Damit der erwartete Bereich stimmt, folgt auf den Namen immer ein Satzzeichen, Zeilenende oder ein kleingeschriebenes
  Wort; ein großgeschriebenes Wort direkt dahinter misst nur der Ticket-Korpus. `name/wortliste.txt`: mindestens 300
  Wörter, davon mindestens 150 großgeschriebene Hauptwörter und Fachbegriffe, keine Personennamen (security prüft).
- **Grenzlast (AK-30):** `NameGrenzlastEingaben` mit den 14 Eingaben zu je mindestens 1 000 000 Zeichen und den Formeln
  aus 1.7 (Herleitung im Javadoc).
- **`NamePruefstand`:** Korpusleser, Scanfunktion `Function<String, List<Finding>>`, `QUELLEN_STATUS` (alle `AUS` in
  T-2), Gegenproben (alles Fund, nichts Fund, falscher Bereich/Quelle/Konfidenz; jeder Prüfstandtest schlägt an), Siegel
  über Dateien und Generatorausgaben. Ab T-3 ist die Scanfunktion `TextScanner.standard()::scan`.

### 7.4 Laufzeit und Mehrzeit (AK-30)

- **`NameGrenzlastTest`:** je Eingabe Scan, Pseudonymisierung und Rückübersetzung mit `Laufzeitvergleich.linear` und den
  Scan mit `Laufzeitvergleich.nichtLangsamerAls` gegen `TextScannerStandName.ALT`, 60 s gegen Hängen, exakte Fundzahl;
  absolute Zeit im Testbericht (Ziel < 2 s auf entlastetem Rechner; P-10).
- **`NameMehrzeitMessungTest`** (T-1 angelegt, ausgewertet in T-5 und T-6): an `Anfuehrungszeichen.gemischt(40_000)`
  (V-7) abwechselnd `ALT.scan` und `standard().scan`, ein Aufwärmlauf, je 7 Läufe, Median; dazu der `NameRecognizer`
  allein und informativ der Ticket-Korpus auf rund 4 Millionen Zeichen wiederholt. Ausgabe über `TestReporter`. Die
  harte Prüfung „höchstens 10 % Mehrzeit“ läuft nur mit `-Dskillshield.mehrzeit=pruefen` (`@EnabledIfSystemProperty`);
  qa führt sie in T-5 und T-6 einzeln auf entlastetem Rechner aus. In T-1 zeigt die Messung (beide Seiten gleich) das
  Grundrauschen.
- **`LaufzeitUnterLastTest`:** Zustand einzeln und im vollen Lauf in T-1 (vorher) und T-6 (nachher); er darf nicht
  häufiger oder deutlicher scheitern (bester Lauf im Bericht).
- **Option, nicht eingeplant (O-1):** Dieselbe Schnellprüfung über das erste Zeichen (Tabelle `boolean[128]`, Eimer je
  Anfangsbuchstabe) in `telefon/Kontextwoerter.laengster` würde den Anteil des Telefon-Erkenners (rund 130–150 ms von
  1,4 s) vermutlich deutlich senken und könnte `LaufzeitUnterLastTest` entlasten. Das ist eine Änderung an einem
  versiegelten Erkenner und braucht einen eigenen Auftrag.

### 7.5 Abnahme am Referenz-Ticket (AK-34, T-4)

`NameReferenzTicketTest`: (1) ohne Profil die zehn Funde von heute feldgleich plus genau `NAME[62,75)0.85:name-rolle`;
Zeile 2 pseudonymisiert `Melder: [[NAME_1]] ([[EMAIL_2]]), Tel. [[TELEFON_3]]` (P-1); Fachbegriffe aus AK-34.3 frei;
Rückübersetzung zeichengleich. (2) Profil A: 11 + 1; Profil B: 20 + 1; mit gemerktem `ArvisPro`: 11 + 1 (Zahlen nach
V-1). Der Name wird zur Laufzeit aus dem Ticket gelesen, nicht als Literal geschrieben.

## 8. Bestandstests, die sich ändern

### 8.1 Zwangsläufig (durch Lesen; T-1 bestätigt die Liste)

| Test | Task | Änderung | Regel |
|------|------|----------|-------|
| `TextScannerTest.ak22_…`, `TextScannerKvnrTest.ak21_…`, `BsnrKlartextFreiheitTest.abgleich_…`, `BsnrScannerKollisionenTest.ak33_…`, `TokenKontextTest.ak43_…`, `KvStandDatumTest.altDatum_aufbauWieStandard`, `ProfilScannerTest` (Erkennerliste, Fehlerindex), `ProfilScannerStufenTest` (Fehlerindex, V-9), Telefon-Tests mit Listenabgleich (`TelefonGesamtTest`, `TextScannerTelefonStufeTest`, soweit sie `standard().recognizers()` zählen) | T-3 | Index 13, Zahl 14; Fehlerindex +1 | Liste |
| `KernQuellenSiegelTest` | T-3, T-6 | 6.5 | 6.5 |
| `RoundtripKorpusTest`: `ak12-vier-woerter`, `kl-sperr-gegenprobe-vier-fuellwoerter`, `kt-ak18-vier-fuellwoerter` (`Frau Beispiel`), `kn-ak9-vier-fuellwoerter` (`Herrn Mueller`), `ko-ak11-kontextwort-weit-weg` | T-3 | „kein Fund“ → ein NAME-Fund `name-anrede` | 2 |
| `RoundtripFuzzTest`, Telefon-Prüfstand (`TelefonPositivKorpusTest`, `TelefonKontextTest.komma-rest`, `TelefonProfilTest`), `TelefonDifferenzTest`, `ProfilScannerDifferenzTest` (Stand-Seite mit `standardOhneName()` als Basis) – nur wo ohne Filter rot | T-3 | Filter | 1 |
| `ReferenzTicketTest`, `ServerReferenzTicketTest`, `ProfilReferenzTicketTest`, `TelefonReferenzTicketTest`, `ProfilStandSiegelTest`, `ProfilDifferenzTest`, `ServerDifferenzTest`, `GeheimnisDifferenzTest`, `BegriffeDifferenzTest`, `BegriffePruefstandTest`, `TelefonGesamtTest`, `TelefonKontextTest` (`Melder:`) – soweit sie das Ticket oder betroffene Mengen mit `standard()` vergleichen und ohne Filter rot sind | T-4 | Filter | 1 |
| ui `ProfilGesamtnachweisTest`, ui `BegriffeReferenzTicketTest` | T-4 | `HEUTE` + `NAME[62,75)0.85:name-rolle`, Zahlen + 1 | 3 |
| app `ReferenzTicketStand` (**eingefroren, Freigabepunkt 2**) | T-4 | `OHNE_PROFIL`, `BEISPIELPROFIL`, `MIT_ARVISPRO` + NAME-Eintrag (11/21/12); Name aus `HANDARBEIT_OHNE_PROFIL` und `HANDARBEIT_MIT_PROFIL` entfernt; Javadoc | Freigabe |
| app `ReferenzTicketStandTest` | T-4 | Zahlen 10 → 11, 20 → 21, 11 → 12; „Name ist NAME-Fund, nicht in Handarbeit“ | Freigabe |
| app `Szenarien.zweitesVorkommen` | T-4 | Name aus `PFLICHT_SCHUTZ.get(1)` statt `HANDARBEIT_MIT_PROFIL.get(0)` (Ablauf und Aussage gleich) | Freigabe |
| app `KorpusZahlenTest` | T-4 | lokaler Filter nach den fünf Quellen, nur wenn rot (Kern-Testcode ist in app nicht sichtbar) | 1 |
| ui `TexteHinweisTest` (`WORTLAUT`, Wortlaut `HINWEIS_ERKENNUNG`), app `ErsteSchritteTest` (`GRENZEN` 1: `Melder`, `Bearbeiter`, `Ansprechpartner` → `ohne Anrede oder Stichwort`, `Fließtext`; `PRUEFLISTE`), app `DokumenteWiderspruchsfreiTest` (Satz `Telefonnummern nur mit Stichwort davor` → `Telefonnummern nur nach Stichwort`, P-12; neue Prüfung für Namen), app `StatuszeileBreiteMessungTest.messungHinweisBereich3_V7` (Erwartung = gemessene Zeilenzahl, höchstens 3) | T-6 | an neuen Wortlaut angepasst, nicht gelockert | AK-33 |

Nur ergänzt: `BeschriftungenTest`, `KlartextFreiheitTest`. Unverändert grün, ausdrücklich zu bestätigen: die
KV-Erkennertests, die einzelne Erkenner prüfen (`BsnrRecognizerTest` mit `Frau Muster Dr BSNR` u. a.),
`HauptPanelAufbauTest`, `StatuszeileBreiteTest`, `ErsteSchritteBeispielTest` (vergleicht mit dem Scan; neue Beispiele
laufen mit), `LaufzeitUnterLastTest` (Fundzahlen, V-7).

### 8.2 Möglich, gemessen ab T-3

Generatoren der Vorgänger mit großgeschriebenen Wörtern hinter `Herr`/`Frau`, `GrenzlastTest`, `GeheimnisRoundtripTest`,
`ScannerVergleichT5Test`, `VerbindungVergleichT7Test`, `TokenFormenVergleichT6Test`, `PaketInhaltIT`, Szenarien mit
`Hallo`/`Gruß` in Eingabetexten (T-5). Jede tatsächliche Umstellung nennt der Bericht einzeln mit Regel.

**Regel für unerwartete Fälle:** 6.4 Regel 4 – anhalten und melden, nicht anpassen.

## 9. Tasks

Jeder Task: engineer → reviewer + security → qa. Allgemeine Prüfhinweise: kein regulärer Ausdruck im Produkt, keine
Zeile über 120 Zeichen, kein Klartext in Meldungen, Umstellungen nur nach 6.4/6.5, eingefrorene Dateien per `git diff`
unverändert, Build nach 6.1, D-19-Vorgehen nach 6.6. Berichte zu Messungen liegen als
`docs/features/personennamen-erkennung/messung-tN-*.txt`.

### T-1: Heutigen Stand messen und einfrieren (kein Produktcode)

- **Dateien (Kern-Testbaum):** `recognizer/TextScannerStandName.java`, `recognizer/NameStand.java`,
  `SynthetischeNamen.java`, `NamenWaechterTest.java`, `NameVorabMessungTest.java`, `NameDifferenzTest.java`,
  `NameMehrzeitMessungTest.java`; Bericht `messung-t1.txt`.
- **Inhalt:** 7.1, 7.2 (Stand T-1: volle Gleichheit `standard()` = `ALT`, mit Profil A/B und Begriffen gleich „alt mit
  Profil (und Begriffen)“). `NameVorabMessungTest` hält als Ist-Tabelle fest (Typ, Bereich, Konfidenz, Quelle): das
  Referenz-Ticket (ohne Profil, A, B, `ArvisPro`), alle Beispiele aus AK-1 bis AK-18 und AK-34, die OF-A3-Fälle, die
  Grenzlast-Eingaben (Zeit, nur Bericht); außerdem die **Vorhersage der Zusatzfunde**: alle Stellen in den Bestandsmengen
  und Korpora, an denen ein Auslöser aus D-4 bis D-7 vor einem großgeschriebenen Wort steht (Liste je Menge, OF-A1).
  `LaufzeitUnterLastTest` einzeln laufen lassen und Zustand berichten (V-11).
- **AK:** AK-14 und AK-15 (Grundlage), AK-30 (Basiswerte), AK-32 (Wächter), AK-34 (Messung), Vorbereitung AK-16, AK-17.
- **Tests:** die neuen Tests; Selbsttests des Wächters je Art; Gegenprobe des Differenztests (künstlicher Erkenner mit
  NAME-Fund in einer Lücke → gezählt; über Bestand → Verstoß; in einer Zeile ohne Auslöser → Verstoß nach Regel 5);
  alle bestehenden Tests unverändert.
- **Abnahme:** jede Vermutung V-1 bis V-11 mit Ist-Wert bestätigt oder als Abweichung mit Folge gemeldet (V-1/V-7:
  anhalten); Kern-Build nach 6.1 ohne neuen Fehlschlag.

### T-2: Prüfstand für Fehlalarme und Treffer, eingefroren (kein Produktcode)

- **Dateien (Kern-Testbaum):** `name/negativkorpus.txt`, `name/holdout.txt`, `name/ticketkorpus.txt`,
  `name/wortliste.txt`, `NamePruefstand.java`, `NamePositivKorpus.java`, `NameNegativGenerator.java`,
  `NamePositivGenerator.java`, `NameGrenzlastEingaben.java`, `NameFehlalarmTest.java`, `NamePositivKorpusTest.java`,
  `NameGeneratorTest.java`, `NameTicketKorpusTest.java`, `NameHoldoutTest.java`, `NameQuellenWaechterTest.java`;
  Ergänzung `NamenWaechterTest` (Wortliste).
- **Inhalt:** 7.3. Tests gegen den echten Scanner sind vorbereitet und über `QUELLEN_STATUS` (alle `AUS`) und die
  Hold-out-Sperre abgeschaltet; die Gegenproben laufen.
- **AK:** AK-19 bis AK-24 (Aufbau), AK-30 (Eingaben und Formeln), AK-32.
- **Tests:** Gegenproben je Prüfstandtest; Mindestzahlen (400 / 25 je Kategorie / 100 Hold-out / 300 Tickets / 80
  Positivfälle / 300 Wörter / je 100 000); Generatornamen nur aus Bausteinen; Siegel.
- **Abnahme:** jede Kategorie und jedes Negativbeispiel der AKs belegt; Formeln nachvollziehbar (qa); Wächter grün; Kern-
  Build nach 6.1.

### T-3: Einordnung im Scan, Namensfolge, Ausnahmeliste, Quelle `name-anrede`, Beschriftung

- **Dateien:** `core/…/recognizer/name/{package-info, NameTypen, NameZeichen, Ausnahmen, Namensfolge, Ausloeser,
  NameRecognizer}.java` (nur `ANREDE`, `KOLLEGE`, `TITEL`), `TextScanner.java` (1.1, Index 13, Javadoc mit (a)–(e) der
  NAME-Stufe), `ProfilScanner.java` (1.1, Javadoc), `ui/…/logik/Beschriftungen.java`; `NameStand.standardOhneName()`.
  Tests: `NameZeichenTest`, `NamensfolgeTest` (D-8 vollständig, auch direkt aufgerufen: Initiale, Partikel,
  Bindestrich-Teile, Apostroph, Genitiv, Längen 2/30/31, Surrogate, zerlegte Umlaute, Rechtsformen),
  `AusnahmenTest` (AK-35-Teil, 1.5), `NameAnredeTest` (AK-1 bis AK-3, AK-13, AK-17-Teil), `NameGrenzenTest` (G-1, G-3
  ohne Rollenwort, G-4, G-6, G-8, G-10, G-11, G-13-Teil, neue G-14 bis G-16), `TextScannerNameStufeTest` (künstliche
  Erkenner: NAME über EMAIL/PFAD/URL/KV/TELEFON/PASSWORT/HOST → Bestand feldgleich, Rest mit Buchstaben ungekürzt, Rest
  ohne Buchstaben entfällt; ohne Kandidaten objektgleiche Liste; Reihenfolge gleichgültig; kein `zusammengelegt`;
  `stufen().bisher()` = alte `scan`-Liste), `ProfilScannerNameStufeTest` (Profil- und Begriffs-Fund über einem
  NAME-Kandidaten bleibt, NAME wird zugeschnitten; ohne NAME-Kandidaten objektgleich; Fehlerindex 13/14/15),
  `NameProfilTest` (AK-15 mit Anrede: `Beispielmann` als `PROGRAMM`, `[NAME]`-Abschnitt gültig, `ausser` ohne Wirkung,
  Profil B gleiche Prüfsumme, ohne Datei/„ohne Profil fortgefahren“ = ohne Profil), `NameGrenzlastTest` (Eingaben ohne
  Rollen-, von- und Gruß-Auslöser), `NameDifferenzTest` (Regeln 1–5), Ausloeser-Abgleich mit dem Wächter,
  Freischaltung `name-anrede`, Ergänzung `KlartextFreiheitTest`, `BeschriftungenTest`; Umstellungen 8.1 Zeilen 1–4.
- **D-19:** Messung für `name-anrede` nach 6.6; Ergänzungen der Ausnahmeliste und engere Formen einzeln berichtet.
- **AK:** AK-1 bis AK-3, AK-12 (Anrede-/Freitext-Fälle), AK-13, AK-14 (Stand T-3), AK-15, AK-16 (Anrede-Fälle), AK-17
  (Anrede-Fälle), AK-19/AK-21/AK-22/AK-23/AK-24 (Anrede-Teil), AK-26, AK-27, AK-28 (Beschriftung), AK-29 (Zeichen),
  AK-30 (Teil), AK-31, AK-35 (Ausnahmeliste).
- **Build:** 6.1 T-3.
- **Abnahme:** Differenztest ohne Verstoß, Zusatzfunde nur `name-anrede`, jeder einzeln im Bericht und eingeordnet;
  Negativkorpus und Negativ-Generator 0 (Zahlen je Kategorie); Ticket-Korpus `name-anrede` ohne Fehlalarm; App-Tests
  aus 6.1 unverändert grün. reviewer: Diff von `TextScanner.scan`/`ProfilScanner.scan` zeigt nur die neue Stufe und die
  mechanische `Rest`-Umbenennung. security: Paket offline, Siegel-Nachtrag genau eine Datei plus Ausnahme.

### T-4: Quelle `name-rolle` mit Komma-Form, Referenz-Ticket, Platzhalter

- **Dateien:** `Ausloeser` (`ROLLE`), `Namensfolge` (Komma-Form), `NameRecognizer`; Tests `NameRolleTest` (AK-4 bis
  AK-7), `NameReferenzTicketTest` (7.5), `NamePlatzhalterTest` (AK-18), `NameProfilTest` (Rollen-Fälle: `Nagios` im
  Profil, `KVBSP\abeispiel` mit Domäne), `NameGrenzenTest` (G-2, G-3 mit Rollenwort, G-7, G-9), `NameGrenzlastTest`
  (Rollen-Eingaben), Freischaltung `name-rolle`; Umstellungen 8.1 Zeilen 5–10 einschließlich ui und app (Freigabepunkt 2).
- **D-19:** Messung für `name-rolle` nach 6.6.
- **AK:** AK-4 bis AK-7, AK-12 (Komma-Form), AK-14, AK-16 (Rollen-Fälle), AK-17 (Passwort-Fall), AK-18, AK-19/AK-21 bis
  AK-24 (Rollen-Teil), AK-30 (Teil), AK-34.
- **Build:** voller Lauf nach 6.1.
- **Abnahme:** Referenz-Ticket genau ein neuer Fund ohne Profil, mit A, B und `ArvisPro`; jede Umstellung einzeln mit
  alter und neuer Erwartung und Regel; Negativkorpus 0; Positivkorpus 100 % für aktive Quellen; im vollen Lauf nur der
  erlaubte Fehlschlag. security: Profil-, Begriffs-, KV-, PASSWORT-, TELEFON-Funde feldgleich; `ReferenzTicketStand` nur
  in den freigegebenen Punkten geändert.

### T-5: Quellen `name-von`, `name-signatur`, `name-gruss`; Hold-out; Mehrzeit

- **Dateien:** `Ausloeser` (`VON`, `SIGNATUR`, `GRUSS`), `NameRecognizer` (1.6 vollständig); Tests `NameVonTest` (AK-8),
  `NameGrussTest` (AK-9 bis AK-11: Signatur und Begrüßung, CRLF/CR, Leerzeile, führender Leerraum), `NameGrenzenTest`
  (G-5, G-12, G-13 vollständig), `NameGrenzlastTest` (alle 14 Eingaben), `NameDifferenzTest` (alle Quellen),
  Freischaltung der drei Quellen, danach **Hold-out freischalten**; `NameMehrzeitMessungTest` auswerten.
- **D-19:** Messung für die drei Quellen und Hold-out über alle Quellen nach 6.6; Reihenfolge der Entscheidung bei
  Fehlalarmen: zuerst `name-gruss`.
- **AK:** AK-8 bis AK-11, AK-12 (Rest), AK-14, AK-19 bis AK-24 (vollständig, AK-20 hier), AK-30 (Grenzlast vollständig,
  Mehrzeit).
- **Build:** voller Lauf nach 6.1; dazu qa einzeln: `NameMehrzeitMessungTest` mit `-Dskillshield.mehrzeit=pruefen` auf
  entlastetem Rechner.
- **Abnahme:** Negativkorpus, Hold-out und Negativ-Generator 0; Positivkorpus und Positiv-Generator 100 % für aktive
  Quellen; Ticket-Korpus ohne Fehlalarm je aktiver Quelle; Mehrzeit ≤ 10 % (Ziel ≤ 5 %) mit beiden Zeiten, Erkenner
  allein und Prozent im Bericht; jede entfallene Quelle mit Entscheidung der Hauptsitzung belegt.

### T-6: Hinweistexte, Dokumente, Gesamtnachweis, feste Siegel

- **Dateien:** `ui/…/logik/Texte.java` (`HINWEIS_VOR_KOPIEREN`, `HINWEIS_ERKENNUNG` nach D-16, `LEER_NACH_SCAN` nach
  P-11), `docs/betrieb/erste-schritte.md` (AK-33.2, höchstens 900 Wörter, Kürzungen nach Kap. 11 OF-A7), `README.md`,
  `Plan.md` (neuer Nachtrag, Kap. 14 nachgeführt), `NameRecognizer`/`package-info` (Javadoc vollständig, keine
  Codezeile); Tests: Umstellungen 8.1 letzte Zeile, `NameDokumenteTest` (AK-33.5 im Stil von
  `DokumenteWiderspruchsfreiTest`: kein ausgelieferter Text sagt „Namen werden nicht erkannt“ ohne Einschränkung oder
  „alle Namen“; alle nennen „nach Anrede oder Stichwort“; liegt in app, weil `Texte` dort sichtbar ist),
  `NameGesamtTest` (AK-25, AK-27 Text mit je einem Fund jeder Art, AK-29 Determinismus/leer/`null`/Surrogat/`İ`,
  Grenze→Test-Prüfung, Abgleich `NameStand.QUELLEN` und `QUELLEN_STATUS` mit den Produktkonstanten, Javadoc nennt D-3 bis
  D-12, die Gruppen der Ausnahmeliste und jede G-n), `NameDifferenzTest` (Endzahlen, alle Generatoren vollständig mit
  100 000), `KernQuellenSiegelTest` (feste Werte für `name/`), `KlartextFreiheitTest`, Wächter über die Dokumente.
- **AK:** AK-14 (Endbericht), AK-25 bis AK-33, AK-34 (Endstand), AK-35.
- **Build:** voller Lauf nach 6.1; qa einzeln `NameMehrzeitMessungTest` (pruefen) und `LaufzeitUnterLastTest` (einzeln).
- **Abnahme:** Wortlaut D-16 zeichengleich (oder von der Hauptsitzung nach 6.6 angepasst); Zeichenzahl ≤ 169 und
  gemessene Breite ≤ heute; Messtest höchstens drei Zeilen (Bildschirm: nicht geprüft); jede Dokumentaussage durch
  einen Scan belegt (`ErsteSchritteBeispielTest`); Anleitung ≤ 900 Wörter; Siegel fest, Ausnahme `name/` entfernt;
  im vollen Lauf nur der erlaubte Fehlschlag.

### Zuordnung AK → Task

| AK | Task | AK | Task | AK | Task |
|----|------|----|------|----|------|
| 1–3 | T-3 | 16 | T-1, T-3, T-4 | 26 | T-3, T-6 |
| 4–7 | T-4 | 17 | T-1, T-3, T-4 | 27 | T-3, T-6 |
| 8–11 | T-5 | 18 | T-4 | 28 | T-3, T-6 |
| 12 | T-3, T-4, T-5 | 19, 21–24 | T-2 bis T-5 | 29 | T-3, T-6 |
| 13 | T-3 | 20 | T-2, T-5 | 30 | T-1 bis T-6 |
| 14 | T-1, T-3 bis T-6 | 25 | T-6 | 31 | T-3, T-6 |
| 15 | T-1, T-3, T-4 | | | 32 | T-1, T-2, T-6 |
| | | | | 33 | T-6 |
| | | | | 34 | T-1, T-4, T-6 |
| | | | | 35 | T-3, T-6 |

## 10. Grenze → Test

| Grenze | Test (`bekannteGrenze…`) | Task |
|--------|--------------------------|------|
| G-1 freistehende Namen | `NameGrenzenTest` | T-3 |
| G-2 verschiedene Schreibweisen, verschiedene Platzhalter | `NamePlatzhalterTest` | T-4 |
| G-3 `Nachname, Vorname` ohne Rollenwort, Listen | `NameGrenzenTest` | T-3 (frei), T-4 (Rolle) |
| G-4 Namen in E-Mail/Konto | `NameGrenzenTest` | T-3 |
| G-5 Possessiva, Namenszeile mit Zusatz | `NameGrenzenTest` | T-5 |
| G-6 Schreibweisen | `NameGrenzenTest` | T-3 |
| G-7 Werkzeug-/Firmenname hinter Auslöser | `NameGrenzenTest` | T-4 |
| G-8 Namen auf der Ausnahmeliste | `NameGrenzenTest` | T-3 |
| G-9 Tabellen, Markdown, Folgezeilen | `NameGrenzenTest` | T-4 |
| G-10 mehr als zwei Namenswörter | `NameGrenzenTest` | T-3 |
| G-11 Ärzte und Patienten | `NameGrenzenTest` | T-3 |
| G-12 Sprache | `NameGrenzenTest` | T-5 |
| G-13 andere Auslöserformen | `NameGrenzenTest` | T-3, T-5 |
| G-14 (neu) weitere Titel (`Dipl.-Ing.`, `h.c.`) unterbrechen die Erkennung | `NameGrenzenTest` | T-3 |
| G-15 (neu) geschütztes Leerzeichen oder Tab **innerhalb** des Namens beendet die Folge | `NameGrenzenTest` | T-3 |
| G-16 (neu) Initiale ohne folgendes Namenswort (`Herr B.`) ist kein Fund | `NameGrenzenTest` | T-3 |
| G-17 (neu) Rest eines Pfads mit Leerzeichen bleibt Klartext (V-3) | `NameGrenzenTest` | T-3 |
| weitere G-n aus 6.6 (engere Formen, entfallene Quellen) | `NameGrenzenTest` | im Task der Entscheidung |

## 11. Antworten auf die Hinweise OF-A1 bis OF-A9

- **OF-A1 Vorabmessung:** T-1 (7.1, `NameVorabMessungTest`, Vorhersage der Zusatzfunde). Fundzahlen am Ticket nach
  Lesen: ohne Profil 10 → 11, Profil A 11 → 12, Profil B 20 → 21, mit `ArvisPro` 11 → 12 (V). Durch Lesen gefunden,
  dass heutige Bestandstests „kein Fund“ für `Frau Beispiel` und `Herrn Mueller` festhalten (8.1, Regel 2) – das sind
  gewollte Namen, kein Nicht-Name.
- **OF-A2 Einordnung:** Ohne Änderung an `TextScanner` **und** `ProfilScanner` nicht erreichbar (1.1). Umfang:
  `TextScanner` (Einordnung, `stufen`, `lueckenMitBuchstaben`, private `Rest`, Index 13), `ProfilScanner` (drei Zeilen in
  `scan`). `Sitzung` und alle anderen Aufrufer bleiben unverändert. **Rückmeldung an den product-owner: Freigabepunkt 1.**
- **OF-A3 Teilüberlappung:** Lückenregel, Reststücke mit Buchstaben ungekürzt, ohne Buchstaben verworfen; Fälle in T-1
  gemessen (V-3 bis V-5, V-8) und je Task im Differenztest gezählt und einzeln berichtet.
- **OF-A4 Linearität:** 1.7; Belege im Javadoc, 14 Grenzlast-Eingaben, Mehrzeit-Messung 7.4.
- **OF-A5 Ausnahmeliste:** 1.5; eine Klasse, geschlossene Menge, Faltung statt `toLowerCase`, ≤ 200, nicht aus Korpora
  abgeleitet, Ergänzungen einzeln berichtet.
- **OF-A6 Zeichen:** 1.8; geschütztes Leerzeichen zählt **zwischen Auslöser und Name**, aber **nicht innerhalb** des
  Namens (G-15); Tab nur hinter Rollenwort; CR, LF, CR LF, U+0085, U+2028, U+2029 sind Zeilenumbrüche; Codepoints;
  zerlegte Umlaute und `İ` ergeben keinen Treffer.
- **OF-A7 Hinweise und Anleitung:** betroffene Tests in 8.1 (letzte Zeile). `HauptPanelAufbauTest`,
  `StatuszeileBreiteTest`, `Szenarien` vergleichen mit der Konstante und bleiben unverändert. Für 900 Wörter: Zuwachs nach
  Lesen rund 25 Wörter (Satz in „Die fünf Schritte“ etwa +7, neues Beispiel +7, Punkt 1 +5, Prüfliste Frage 2 +6).
  Kürzungskandidaten ohne Pflichtaussage (gegen `ErsteSchritteTest` geprüft, gelesen): „Die schwarze
  Eingabeaufforderung schließt sich sofort wieder.“ (6), „Die Antwort übersetzt es zurück.“ (5), „Danach ist die
  Zuordnung der Platzhalter weg.“ (7), „Das klappt nur zum zuletzt kopierten Text.“ (7). Vorsicht: `ErsteSchritteTest`
  verlangt mindestens 40 Sätze; der engineer zählt vorher und nennt jede Kürzung. Reicht das nicht ohne Pflichtaussage:
  anhalten und melden. Die Darstellung bei 900 px ist ohne Bildschirm „nicht geprüft“.
- **OF-A8 Wächter:** 6.2; eigener `NamenWaechterTest` neben den unveränderten Wächtern; feste Siegel für neue
  Produktdateien in T-6; `Thomas Krüger` braucht keine Ausnahme, weil keine neue Datei ihn als Literal enthält.
- **OF-A9 Erfahrungen:** (a) Zusatzfunde je Task einzeln, Einordnung gewollt/Fehlalarm, Bestätigung durch die
  Hauptsitzung; (b) 6.3 und 6.6; (c) Beispiele in Anleitung und README laufen über `ErsteSchritteBeispielTest` bzw.
  `NameDokumenteTest` durch den Scan.

## 12. Abweichungen von der Anforderung und Rückmeldungen

- **P-1 Platzhalternummer (AK-4, AK-34.1):** Der Zähler gilt über alle Typen. Richtig ist
  `Melder: [[NAME_1]] ([[EMAIL_2]]), Tel. [[TELEFON_3]]` im Ticket und `Melder: [[NAME_1]], Tel. [[TELEFON_2]]` in AK-4.
  Heutiges Verhalten, wird nicht geändert.
- **P-2 Leerzeichen (OF-A6):** U+00A0/U+202F zählen zwischen Auslöser und Name, nicht im Namen (G-15). Tab nur hinter
  Rollenwort (AK-5).
- **P-3 Vergleich:** zeichenweise Faltung (A–Z, Ä, Ö, Ü) statt `toLowerCase(Locale.ROOT)`; für die Listen gleichwertig,
  ohne Längenänderung; `İ`/`ẞ` passen nie.
- **P-4 Bindestrich-Teile:** jeder Teil eines Namensworts wird gegen Form und Ausnahmeliste geprüft. Nötig für AK-7
  (`Support-Team`) und AK-10 (`IT-Betrieb`); fehlalarmärmer.
- **P-5 Ausnahmeliste über die Beispiele hinaus:** alle einwortigen Auslöser (sonst `Melder: Melder:` als Fund), Titel-
  und Firmenkürzel ohne Punkt, Mehrzahlformen, Tageszeiten, `Web` (AK-3 `Dr. Web`). Alles in den Gruppen (a)–(e).
- **P-6 Initiale** ohne folgendes Namenswort: kein Fund (G-16).
- **P-7 Titel** werden auch hinter `Dr.`/`Prof.` übersprungen (`Prof. Dr. Testmann` → `Testmann`, 0,90).
- **P-8 Weiterlesen** nach gescheitertem Auslöser am Wort hinter der Lücke (nötig für AK-11 `Hallo Herr Beispielmann,`).
- **P-9 Referenz-Name:** `Thomas Krüger` steht in keiner neuen Datei als Literal; strenger als D-18.
- **P-10 Zeitnachweis Grenzlast:** wie Telefon-Plan P-8 (Wachstum und Vergleich mit `ALT` statt fester 2 s; absolute Zeit
  berichtet). Mehrzeit-Prüfung hart nur auf Anforderung (7.4), weil sie unter Last schwankt.
- **P-11 `Texte.LEER_NACH_SCAN`:** sagt heute „Namen und Adressen werden noch nicht erkannt“. AK-28 erlaubt nur
  `HINWEIS_VOR_KOPIEREN` und `HINWEIS_ERKENNUNG`, AK-33.5 verlangt aber, dass kein ausgelieferter Text das ohne
  Einschränkung sagt. Vorschlag: „… enthält: Namen werden nur nach Anrede oder Stichwort erkannt, Adressen noch nicht.
  Bitte …“ (Freigabepunkt 4). Vergleichende Tests (`HauptPanelAufbauTest`, `Szenarien`) nutzen die Konstante.
- **P-12 Telefon-Satz im Hinweis:** Der D-16-Wortlaut („Telefonnummern nur nach Stichwort (Tel.) …“) erfüllt die
  bestehende Prüfung „Telefonnummern nur mit Stichwort davor“ in `DokumenteWiderspruchsfreiTest` nicht. Empfehlung: den
  Wortlaut D-16 behalten und die Prüfung auf „Telefonnummern nur nach Stichwort“ umstellen (gleiche Aussage, Bericht).
  Alternative ohne Teständerung: „… erkannt (Herr, Melder:), Telefonnummern nur mit Stichwort davor oder mit
  +49/0049.“ (kürzer, aber Abweichung vom verbindlichen Wortlaut).
- **P-13 Hold-out** wird nach Fertigstellung **aller** Regeln in T-5 gerechnet; die Trennung von Regelarbeit und
  Hold-out ist organisatorisch (7.3).
- **P-14 Abweichung von AK-28/AK-31 („in ui und app ändert sich außer … nichts“):** zusätzlich die Testdateien zum
  Referenz-Ticket (ui `ProfilGesamtnachweisTest`, `BegriffeReferenzTicketTest`; app `ReferenzTicketStand`,
  `ReferenzTicketStandTest`, `Szenarien.zweitesVorkommen`, ggf. `KorpusZahlenTest`), dazu `LEER_NACH_SCAN` (P-11). Kein
  Produktcode in app. Grund: AK-34 verlangt den neuen Fund im Ticket.
- **P-15 Abweichung von AK-31 („ohne Profil-Paket … Zusammenbau nur nach OF-A2“):** `ProfilScanner.java` ändert sich
  (nicht im Paket `profil`), siehe OF-A2.
- **P-16 6 Tasks statt 5:** Anrede, Rolle und die drei schwächeren Quellen werden getrennt gebaut und gemessen. So liegt
  die D-19-Entscheidung je Quelle in einem kleinen Task, und das Referenz-Ticket (viele eingefrorene Stellen) hängt nur
  an T-4.
- **Neue Grenzen:** G-14 bis G-17 (Kap. 10).

## 13. Risiken

- **R-1 Hauptwort hinter einem einzelnen Nachnamen** (`Herrn Beispielmann Bescheid geben`, `Frau Musterfrau Rechte
  erteilen`): Die Zwei-Wort-Regel aus D-8 nimmt das Hauptwort mit – ein Fehlalarm nach 6.6. Gegenmittel in dieser
  Reihenfolge: Ausnahmeliste (häufige Ticketwörter), engere Form E-2 (Hauptwort-Endungen), erst dann D-19. Das ist das
  größte fachliche Risiko; der Ticket-Korpus misst es ausdrücklich.
- **R-2 Werkzeug-, Team- und Firmennamen hinter Rollenwörtern** (`Bearbeiter: Netzwerkteam`, `Melder: Beispielsoft`):
  G-7, gemessen; Gegenmittel E-1.
- **R-3 Umfang der Umstellungen am Referenz-Ticket (T-4):** in Kern, ui und app eingefroren; Teil in app braucht
  Freigabepunkt 2.
- **R-4 Laufzeit:** Der volle Build ist bereits rot durch `LaufzeitUnterLastTest`. Der Erkenner ist sparsam angelegt
  (1.7); trotzdem kann die Mehrzeit die 10 % reißen. Folge: Mangel in T-5, nicht Änderung von Test oder Grenzwert.
- **R-5 Hold-out-Trennung** ist nur organisatorisch (P-13).
- **R-6 Anleitung bei 900 Wörtern und mindestens 40 Sätzen** (T-6): Kürzungen müssen ohne Pflichtaussage gelingen.
- **R-7 Zusatzfunde in Generatoren der Vorgänger** (`Frau Beispiel`, `Herr Beispiel,` in Fuzz-Bausteinen): mehr
  Filter nach Regel 1; die Zahl steht je Task im Bericht.

## 14. Abweichungen von Plan.md

Keine im Sinne der Architektur. Plan.md Kap. 4 und die Übersicht sehen `[[NAME_n]]` vor; die Modulrichtung (Kap. 5)
bleibt. Die Nachträge vom 07.12.2026 und 09.12.2026 („Namen werden nicht erkannt“) werden in T-6 durch einen neuen
Nachtrag eingeschränkt (AK-33.4).

## 15. Freigabepunkte für die Hauptsitzung

1. **Zusammenbau der Stufen (OF-A2):** kleine Änderung an `TextScanner` (NAME-Stufe, `stufen()`, Index 13, ein
   Siegel-Nachtrag) **und** an `ProfilScanner` (NAME-Stufe hinter Profil und eigenen Begriffen). Ohne beides ist D-11
   (gepflegte Namen bleiben Profil-Funde) zusammen mit AK-27 (NAME im Standard-Scan) nicht erfüllbar. Logik der
   bisherigen Stufen und `Sitzung` bleiben unverändert. **Empfehlung: ja.**
2. **Eingefrorene Ticket-Testdaten in der App ändern** (`ReferenzTicketStand` u. a., nur Testcode): NAME-Eintrag in drei
   Listen, Name aus den Handarbeitslisten, `Szenarien.zweitesVorkommen` nimmt den Namen aus der Pflichtliste.
   **Empfehlung: ja.**
3. **Platzhalternummern im Ticket** `[[NAME_1]] ([[EMAIL_2]]), Tel. [[TELEFON_3]]` statt der Angabe in AK-34.1/AK-4
   (Zählung über alle Typen, wie heute). **Empfehlung: so lassen.**
4. **`Texte.LEER_NACH_SCAN` mit anpassen** (P-11), sonst widerspricht AK-28 der AK-33.5. **Empfehlung: ja.**
5. **Telefon-Prüfung in `DokumenteWiderspruchsfreiTest` umstellen** statt den Wortlaut D-16 zu ändern (P-12).
   **Empfehlung: ja.**
6. **D-19 nach 6.6:** Der engineer darf Ausnahmeliste ergänzen und die engeren Formen E-1 bis E-3 anwenden (mit
   Bericht); das Abschalten einer Quelle entscheidet die Hauptsitzung. **Empfehlung: ja.**
7. **Ohne Rückfrage entschieden (fehlalarmärmer oder mehr Schutz):** P-2 bis P-10, P-13, P-16; neue Grenzen G-14 bis
   G-17.
8. Keine neue Bibliothek, kein Build-Plugin, keine POM-Änderung, kein Netzwerkzugriff – keine Freigabe dafür nötig.
   Bildschirmtests (Darstellung des Hinweises bei 900 px, 125/150 %) bleiben „nicht geprüft“, freiwillig für die
   Hauptsitzung nach T-6.

## Nachtrag zu T-0 (09.12.2026, Hauptsitzung): Freigabe und Entscheidungen

Der Nutzer hat am 09.12.2026 beauftragt, alle Features ohne weiteren Freigabe-Stopp durchzuarbeiten, und
will keine Detailfragen zu Erkennungsregeln. Die Hauptsitzung entscheidet die Freigabepunkte aus Kap. 15
deshalb selbst (Leitlinie: möglichst viel schützen; bei Zielkonflikt fehlalarmärmer, kleiner, einfacher):

1. Freigabepunkt 1 (Änderung an `TextScanner` und `ProfilScanner`, OF-A2): ja, so klein wie geplant.
2. Freigabepunkt 2 (eingefrorene Ticket-Testdaten der App): ja, genau der eine NAME-Fund.
3. Freigabepunkt 3 (Platzhalternummern über alle Typen, P-1): so lassen; die Beispiele in AK-4 und AK-34
   gelten als entsprechend berichtigt.
4. Freigabepunkt 4 (`Texte.LEER_NACH_SCAN` mit anpassen, P-11): ja.
5. Freigabepunkt 5 (Prüfung in `DokumenteWiderspruchsfreiTest` auf den neuen Wortlaut umstellen, P-12): ja.
6. Freigabepunkt 6 (Vorgehen nach D-19, Kap. 6.6): ja. Eine Quelle schaltet nur die Hauptsitzung ab.
7. Option O-1 (Schnellprüfung im Telefon-Erkenner) ist nicht beauftragt und wird nicht umgesetzt.
8. Wo Plan und Anforderung sich widersprechen, gilt der Plan; Nachträge gehen beiden vor.

## Nachtrag zu T-1 (09.12.2026, Hauptsitzung): Messergebnis, Verlauf, Folgen für T-2 bis T-5

1. Verlauf: ein Engineer-Durchlauf. reviewer PASS (keine Mängel), security PASS (höchste Schwere niedrig),
   qa PASS. Kern-Lauf der qa: 7751 Tests, 1 Fehlschlag (`LaufzeitUnterLastTest`, angenommene Grenze),
   0 Fehler, 1 übersprungen (harte Mehrzeitprüfung, läuft nur mit `-Dskillshield.mehrzeit=pruefen`).
   Nicht geprüft: io, vault, ui, app (in T-1 nicht verlangt), Einzellauf `LaufzeitUnterLastTest` durch qa.
2. Messbericht: `messung-t1.txt`. Vorhersage (Obergrenze, kein Messwert): 959 Stellen mit Auslöser vor
   großem Wort in den Bestandsmengen, 620 mit Namenswort-Form, davon 954 Anrede, 3 Rollenwort,
   2 Begrüßung. Betroffen vor allem KV-Fuzz-Mengen 1c bis 1h und „Generatoren“. Risiko R-7 ist größer
   als angenommen; T-3 muss die Zusatzfunde je Menge messen und nach Regel 1 behandeln.
3. Berichtigung V-9 (Umstellliste für T-3): `ProfilScannerStufenTest` braucht keine Umstellung. Zusätzlich
   betroffen (Literal 13 oder Erkennerliste): `TelefonDifferenzTest.alt_hatDieErkennerlisteVonStandard…`,
   in skillshield-ui `BegriffeStandSiegelTest.c_erkennerliste_istDieVonHeute` und
   `TresorStandSiegelTest.erkennerliste_standard…`. T-3 baut deshalb Kern und UI.
4. Berichtigung V-6: Die Liste der Bestandstests mit Auslöser-Stellen ist länger als im Plan
   (`messung-t1.txt`, Abschnitt 3 und 4).
5. AK-16/V-5 „Konto mit Profil-Domäne“: mit dem heutigen Profil-Format nicht abbildbar (Art `domaene`
   reserviert). Gemessen mit Ersatz `[KONTO] wort = …`; die Domänen-Variante entfällt, solange das Profil
   die Art nicht liest.
6. Wächter-Auslegung des engineer bleibt: Vorsilbe allein nur im Bindestrich- oder Apostrophnamen,
   Großschreibung strenger als D-8, eine gemeinsame Auslöser-Kopie in `NamenWaechterTest`.
   Folge für alle Korpora: kein `Herr Beispiel`, sondern `Herr Beispielmann`.
7. Offen, Schwere niedrig (security), nicht von selbst nachgebessert:
   a) Der Namen-Wächter erkennt zusammengesetzte Namen nicht (`"Herr " + "<Name>"`, Konstante hinter
      Auslöser, drittes Namenswort, Name hinter `/` oder `.`, U+200B, kleingeschrieben) und prüft
      `messung-t1.txt` nicht. Von security von Hand geprüft: keine solche Stelle in T-1.
   b) Bestandstestdaten `RoundtripKorpusTest:1370` und `KvnrKontextTest:386-387` enthalten einen
      allgemeinen Nachnamen außerhalb der Bausteine. Vorgabe für T-3/T-4: Wird ein solcher Fall
      umgestellt, nach Möglichkeit durch einen Baustein-Namen ersetzen.
   c) reviewer-Anmerkungen: fehlendes Leerzeichen `NameVorabMessungTest:942`; schwache Zusicherungen
      `NameVorabMessungTest:472`, `NameMehrzeitMessungTest:161`.

## Nachtrag zu T-2 (10.12.2026, Hauptsitzung): Prüfstand, Verlauf, Vorgaben für T-3

1. Verlauf: zwei Engineer-Durchläufe. Durchlauf 1: reviewer FAIL (drei Zeilen über 120 Zeichen, eine davon
   schon aus T-1), security PASS (niedrig). Durchlauf 2: reviewer PASS, security PASS (niedrig), qa PASS.
   Der in Durchlauf 2 zunächst fehlende Selbsttest zu den Formelwörtern wurde vor der Prüfung nachgeliefert
   und nicht als eigener Durchlauf gezählt. Kern-Lauf der qa: 7842 Tests, 1 Fehlschlag
   (`LaufzeitUnterLastTest`, angenommene Grenze), 0 Fehler, 2 übersprungen (harte Mehrzeitprüfung;
   Hold-out gegen `standard()`, bis T-5 abgeschaltet). Nicht geprüft: io, vault, ui, app.
2. Istwerte: Negativkorpus 531 Sätze plus 35 Grenzfälle, Hold-out 149, Ticket-Korpus 302 Tickets,
   Positivkorpus 176 Fälle mit 185 Funden, Wortliste 371 Wörter, drei Generatorläufe je 100 000,
   14 Grenzlast-Eingaben. Alle fünf Quellen stehen auf `AUS`.
3. Über den Plan hinaus und so angenommen: Referenzlesung `NamePruefstand.referenz` (Attrappe eines
   richtigen Erkenners) mit eigener Ausnahmeliste (164 Einträge, nur Testcode).
4. Plan-Lücke, von der Referenz geschlossen und für den Erkenner verbindlich: Hinter einem Rollenwort
   wird eine Rechtsform wie `Co.` schon nach dem ersten Namenswort geprüft.
5. Vorgabe für T-3 (Entscheidung der Hauptsitzung): Die engere Form E-2 aus Kap. 6.6 gilt von Anfang an.
   Ein zweites Wort mit Endung `ung`, `heit`, `keit`, `schaft`, `tion`, `tät`, `nis` gehört nicht zum
   Namen. Grund: ohne E-2 nimmt die Basisregel im Ticket-Korpus an 35 Stellen ein Hauptwort hinter dem
   Nachnamen mit, mit E-2 an keiner.
6. Hold-out bleibt wie abgenommen. Anmerkung des reviewers: Kategorie Auslöser plus Fachwort besteht
   überwiegend aus Wörtern der Ausnahmeliste. Ein Fachwort außerhalb der Liste direkt hinter einer Anrede
   ist ohne Wörterbuch nicht von einem Namen zu unterscheiden; das wird in T-6 als Grenze dokumentiert.
7. Namen-Wächter verschärft: Inhalt jeder Ticket-Markierung wird gegen die Bausteine geprüft; Teile
   mehrwortiger Auslöser sind nur als erstes Wort der Folgezeile hinter einer Signatur erlaubt.
8. Offen, Schwere niedrig (security), nicht von selbst nachgebessert:
   a) Einwortige Auslöser und Wörter der Ausnahmeliste (`Liebe`, `Hallo`, `Mai`, `Chef` …) sind im
      Wächter weiter überall erlaubt.
   b) Produktnamen der Wortliste hinter einer Anrede (`Jenkins`, `Word`, `Edge`) meldet der Wächter nicht.
   c) Zusammengesetzte Namen im Quelltext (`"Herr " + "<Name>"`) sieht der Wächter weiter nicht (aus T-1).
9. Vorfall: security hat bei einem Vergleich versehentlich eine Hilfsdatei im Testordner angelegt und im
   selben Befehl gelöscht (selbst gemeldet). `git status` von der Hauptsitzung geprüft: unauffällig.

## Nachtrag zu T-3 (10.12.2026, Hauptsitzung): Einbau, Verlauf, Vorgaben für T-4

1. Verlauf: ein Engineer-Durchlauf. reviewer PASS (keine Mängel), security PASS (niedrig), qa PASS.
   Voller Lauf der qa über alle Module: core 7990 Tests, 1 Fehlschlag (`LaufzeitUnterLastTest`,
   angenommene Grenze, einzeln grün), 2 übersprungen (Hold-out bis T-5, harte Mehrzeitprüfung);
   io 186 (10 übersprungen), vault 360, ui 1023 (6 übersprungen), app 303, Integrationstests 63
   (17 übersprungen). Nicht geprüft: die übersprungenen Bildschirm- und Umgebungstests, Sichtprüfung
   der Oberfläche.
2. Umgesetzt: Paket `recognizer/name` mit Quelle `name-anrede`, NAME als letzte Stufe in `TextScanner`
   und `ProfilScanner` (14 Erkenner), Beschriftung „Personenname“. Die anderen vier Quellen stehen
   weiter auf `AUS`.
3. Messwerte: Zusatzfunde im Bestand 355, alle NAME mit `name-anrede` (257 über erfundene
   Namensbausteine, 6 über Baustein plus Fachwort, 92 sonstige nur in „Generatoren“, Grenze G-19).
   0 Fehlalarme in Negativkorpus, Negativ-Generator und Ticket-Korpus. Differenztest ohne Verstoß.
   Mehrzeit 1,5 % (qa, Median von 7 Läufen; Grenze 10 %, Ziel 5 %; der engineer hatte unter 1 % genannt).
4. Entscheidung der Hauptsitzung vor der Prüfung: Ausnahmeliste um 16 KV-Fachwörter ergänzt
   (Zusatzfunde 548 -> 355), Liste jetzt 172 Einträge (Grenze 200).
5. Vorgaben für T-4 (Entscheidungen der Hauptsitzung zu den niedrigen security-Punkten):
   a) E-2 gilt nur für ein zweites Wort ab sechs Buchstaben. `Herr Carl Jung` wird damit ganz erfasst.
      Ein Nachname wie `Hornung` hinter einem Vornamen bleibt stehen; das wird als Grenze dokumentiert
      und getestet.
   b) Ein Partikel direkt hinter der Anrede zählt zum Namen (`Herr von Beispielmann`).
   c) Fehlt der Abstand hinter einem Punkt (`Frau Dr.Beispielfrau`, `Hr.Beispielmann`,
      `Herr T.Beispielmann`), gibt es keinen Fund. Das wird als bekannte Grenze dokumentiert und getestet.
   d) Kommentar zur Komma-Form in `Namensfolge.java` nachführen.
   e) `messung-t3-zusatzfunde.txt`, Zeile 91: Fund im Telefon-Negativkorpus genauer einordnen.
6. Offen bis T-6: Paket `recognizer/name` ist noch nicht versiegelt (Ausnahme `NAME_ORDNER` in
   `KernQuellenSiegelTest`). Javadoc zu D- und G-Nummern auf Vollständigkeit prüfen.
7. Offen, Schwere niedrig, nicht von selbst nachgebessert: Reflexion in `WaechterKopie` ist fragil
   (reviewer). Die qa hat die 172 Ausnahmen nicht einzeln gezählt und die umgestellten Bestandstests
   nicht vollständig einzeln verglichen.

## Nachtrag zu T-4 (10.12.2026, Hauptsitzung): Rollenwort, Verlauf, Vorgaben für T-5

1. Verlauf: ein Engineer-Durchlauf. reviewer PASS (keine Mängel; nicht alle Testrümpfe einzeln gelesen),
   security PASS (niedrig), qa PASS. Voller Lauf der qa: core 8079 Tests, 1 Fehlschlag
   (`LaufzeitUnterLastTest`, angenommene Grenze, einzeln grün), 2 übersprungen; io 186 (10 übersprungen),
   vault 360, ui 1023 (6 übersprungen), app 303, Integrationstests 63 (17 übersprungen). Nicht geprüft:
   die übersprungenen Bildschirm- und Umgebungstests, Sichtprüfung der Oberfläche.
2. Umgesetzt: Quelle `name-rolle` (20 Rollenwörter, Komma-Form), Referenz-Ticket mit genau einem neuen
   Fund NAME[62,75) (Zahlen 11/21/12). `name-von`, `name-signatur`, `name-gruss` stehen weiter auf `AUS`.
3. Messwerte: Zusatzfunde im Bestand 358 = 355 `name-anrede` + 3 `name-rolle`. 0 Fehlalarme in
   Negativkorpus, Negativ-Generator und Ticket-Korpus (`name-anrede` 95/0/0/0, `name-rolle` 97/0/0/0).
   Mehrzeit: qa -0,1 %, engineer 1,2 % (Grenze 10 %).
4. Entscheidung der Hauptsitzung, Abweichung von Nachtrag T-3 Nr. 5 b angenommen: Hinter der Anrede
   zählen nur `von, van, de, ten, ter` zum Namen, nicht `der, den, vom, zur, zu`, und nicht hinter
   Kollege/Kollegin (Grenze G-22). Grund: AK-3 (`Herr der Ringe`) und Negativkorpus. Die Regel ist nur
   durch Einzeltests belegt (`NameGrenzenTest`, `NamensfolgeTest`); diese Tests bleiben dauerhaft.
5. Neue Grenzen: G-20 (E-2 ab sechs Zeichen, `Hornung` hinter Vorname bleibt stehen), G-21 (kein Abstand
   hinter Punkt), G-22 (Partikel). In der Komma-Form gilt E-2 für das Wort hinter dem Komma nicht.
6. Vorgaben für T-5 (niedrige security-Punkte; jede Regel nur, wenn Negativkorpus, Negativ-Generator und
   Ticket-Korpus dabei ohne Fehlalarm bleiben, sonst als Grenze dokumentieren und testen):
   a) Gegenderte Rollenwörter: `/in`, `*in`, `:in`, `(in)`, `_in` direkt hinter einem Rollenwort und vor
      `:` oder `=` zulassen (`Melder/in: …`).
   b) Komma-Form auch ohne Leerzeichen hinter dem Komma (`Melder: Beispielmann,Anna`).
   c) Doppelpartikel `van der`, `van den`, `von der`, `von dem`, `van de` direkt hinter der Anrede und
      zwischen zwei Namenswörtern, wenn ein Namenswort folgt (`Herr von der IT` bleibt ohne Fund).
7. Offen bis T-6: Siegel für `recognizer/name`; G-20 bis G-22 in die Dokumente; Javadoc D/G vollständig.

## Nachtrag zu T-5 (10.12.2026, Hauptsitzung): von, Signatur, Gruß, Hold-out, Vorgaben für T-6

1. Verlauf: ein Engineer-Durchlauf. reviewer PASS (keine Mängel; nicht alle Testrümpfe gelesen),
   security PASS (niedrig), qa PASS. Voller Lauf der qa über den Endstand: core 8149 Tests, 0 Fehlschläge,
   1 übersprungen (harte Mehrzeitprüfung, einzeln grün); io 186 (10 übersprungen), vault 360, ui 1023
   (6 übersprungen), app 303, Integrationstests 63 (17 übersprungen). `LaufzeitUnterLastTest` war in
   diesem Lauf grün. Nicht geprüft: übersprungene Bildschirm- und Umgebungstests, Sichtprüfung.
2. Umgesetzt: Quellen `name-von`, `name-signatur`, `name-gruss`; alle fünf Quellen `AKTIV`; keine Quelle
   nach D-19 abgeschaltet. Signatur-Tests stehen in `NameGrussTest`.
3. Messwerte: 0 Fehlalarme in Negativkorpus, Negativ-Generatoren und Ticket-Korpus (anrede 95, rolle 97,
   von 52, signatur 152, gruss 59 richtige Funde; 127 freistehende Namen nicht erkannt, G-1).
   Positivkorpus 185 von 185. Hold-out einmal gemessen: 149 Sätze, 0 Fehlalarme, keine Regel
   nachgestellt. Zusatzfunde im Bestand unverändert 358. Mehrzeit: engineer 0,9 %, qa 3,0 %.
4. Nachtrag T-4 Nr. 6: a (gegenderte Rollenwörter, G-24) und b (Komma ohne Leerzeichen, G-25) eingebaut.
   c: Doppelpartikel nur direkt hinter der Anrede. Zwischen zwei Namenswörtern nicht (G-23); von der
   Hauptsitzung angenommen, weil `Herr <Nachname> von der Hotline` sonst über den Namen hinaus liefe.
5. Vorgaben für T-6 (niedrige security-Punkte; jede Regel nur, wenn Negativkorpus, Hold-out,
   Negativ-Generatoren und Ticket-Korpus ohne Fehlalarm bleiben, sonst als Grenze dokumentieren und testen):
   a) `:` hinter den VON-Auslösern zulassen (`Gemeldet von: …`), wie bei Rollenwörtern.
   b) Umschrift ohne Umlaut in der Signaturliste (`Gruesse`, `Gruessen` in den vorhandenen Formeln).
   c) Drei Namenswörter in der Namenszeile unter einer Signatur: die ersten zwei ersetzen (wie G-10).
   d) Zitatzeichen `>` (auch mehrfach, mit Leerzeichen) und NBSP am Zeilenanfang zählen für Signatur und
      Gruß nicht gegen den Zeilenanfang.
6. Offen, niedrig, nicht nachgebessert: `NameT5RegelnMessungTest` hat einen doppelten Block und keine
   Zusicherung `stellen > 0` (reviewer); Regel b hat in den Korpora 0 Stellen und ist nur durch
   Einzeltests belegt.
7. Vorfall: Ein Hilfsprozess der security (`python.exe`) blieb hängen; das Beenden wurde ihr vom
   Berechtigungssystem verweigert und von der Hauptsitzung nicht stellvertretend ausgeführt. Dem Nutzer
   gemeldet.

## Nachtrag zu T-6 (10.12.2026, Hauptsitzung): Abschluss, Texte, Dokumente, Siegel, offene Punkte

1. Verlauf: ein Engineer-Durchlauf. reviewer PASS (keine Mängel, Anmerkungen siehe Nr. 7), security PASS
   (höchste Schwere niedrig, siehe Nr. 5 und 6), qa PASS. Voller Lauf der qa über den Endstand: core 8179
   Tests, 1 Fehlschlag (`LaufzeitUnterLastTest` unter Volllast, angenommene Grenze; einzeln grün),
   1 übersprungen (harte Mehrzeitprüfung, einzeln grün); io 186 (10 übersprungen), vault 360, ui 1025
   (6 übersprungen), app 311, Integrationstests 63 (17 übersprungen). Nicht geprüft: übersprungene
   Bildschirm- und Umgebungstests, Darstellung des Hinweises bei 900 px am echten Fenster.
2. Umgesetzt: Hinweistext D-16 in `Texte` (166 Zeichen), README-Absatz „Namen: bekannte Grenzen“,
   Nachtrag in `Plan.md`, Kurzanleitung (895 Wörter, drittes Beispiel mit Name), Siegel für die sieben
   Dateien des Pakets `recognizer/name` (Ausnahme `NAME_ORDNER` entfernt), Javadoc D-1, D-3 bis D-12 und
   G-1 bis G-27, `NameGesamtTest`, `NameDokumenteTest`.
3. Nachtrag T-5 Nr. 5: a (`:` hinter den von-Formeln), b (neun Umschriften ohne Umlaut, Signaturliste 26,
   Ausnahmeliste 173) und d (`>` und NBSP am Zeilenanfang der Formelzeile) eingebaut. c nicht eingebaut,
   Grenze G-27. Neue Grenze G-26: Die Namenszeile unter einer zitierten Formel (`> Name`) ist kein Fund.
4. Messwerte: 0 Fehlalarme in Negativkorpus, Grenzfällen, Hold-out, Negativ-Generatoren und Ticket-Korpus
   (455 richtige Funde). Positivkorpus 185 von 185. Mehrzeit: engineer 3,9 %, qa 2,2 %. Zusatzfunde im
   Bestand 361 = 358 wie bisher + 3 in `server-gen-verbindung`. Die drei sind neu sichtbar, weil die
   Generatoren jetzt mit 100 000 Texten laufen; die Regel dahinter gibt es seit T-3. Es sind
   Zufallstreffer (Kennung endet auf `dr`/`hr` hinter `$`, `#` oder `:`, dann `. Danach`), in der Art
   von G-19. Entscheidung der Hauptsitzung: festgehalten und berichtet, Regel nicht angepasst.
5. Richtigstellung zu G-27 (security): Die „396 Fehlalarme“ der Messung zu Regel c sind synthetische
   Namen, die der eingefrorene Negativ-Generator selbst unter eine Signatur setzt
   (`NameNegativGenerator.signaturZeile`, Fall 3). Regel c scheitert also an einer eingefrorenen
   Erwartung, nicht an echten Fehlalarmen. Die Begründung in `Plan.md`, `NameRecognizer` und
   `messung-t6-zusatzfunde.txt` ist insoweit ungenau. Nicht nachgebessert; dem Nutzer vorgelegt.
6. Weitere niedrige security-Punkte, nicht nachgebessert, dem Nutzer vorgelegt: G-26 lässt zitierte
   Signaturen ungeschützt und ist nicht durch eine Fehlalarm-Messung begründet; in der Kurzanleitung
   entfiel der Satz „Ein Punkt oder Zeilenumbruch in der Nummer beendet sie.“; optionale Härtung gegen
   die drei Zufallstreffer aus Nr. 4 (`$ # :` nicht als Wortanfang vor der Anrede).
7. Offen, niedrig (reviewer): Javadoc „Stand T-5“ in `Ausloeser`; Kleinigkeiten in `NameGesamtTest`
   (Leerzeichen, ein Testname) und `NameDokumenteTest`; `NameT6RegelnMessungTest` ohne `stellen > 0`.
8. Vorfälle: Die Hauptsitzung hatte in den Nachträgen T-4 und T-5 das Datum 11.12.2026 geschrieben; der
   engineer übernahm es. Vor der Prüfung in `Plan.md`, diesem Dokument und `NameDokumenteTest` auf
   10.12.2026 berichtigt. Die security aus T-1 bis T-5 war durch ihren hängenden Hilfsprozess blockiert;
   T-6 prüfte eine neu gestartete security. Der Prozess wurde nicht von der Hauptsitzung beendet.
