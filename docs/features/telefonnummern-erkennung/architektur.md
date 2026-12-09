# Architektur: Erkennung von Telefon-, Fax- und Mobilnummern

Feature-Kurzname: `telefonnummern-erkennung` (Feature 6 der Übersicht `docs/features/uebersicht-it-infrastruktur.md`).
Grundlage: `anforderung.md` (D-1 bis D-16, AK-1 bis AK-38, G-1 bis G-13, OF-A1 bis OF-A8), `Plan.md` (Nachträge vom
24.11.2026 und 07.12.2026), Code-Stand nach `einsatzreife` T-7 (Commit `d3c4d6b`). Vorbild für Aufbau, Prüfstand und
Vergleich alt gegen neu: `docs/features/server-hosts-erkennung/architektur.md` (im Folgenden „Server-Plan“).

Alle Aussagen über das heutige Verhalten stammen aus dem Lesen des Quelltexts und der vorhandenen Tests. Ich kann
keinen Code ausführen. Mit **(V)** markierte Angaben sind Vermutungen; T-1 misst sie nach, bevor Logik entsteht.

## 0. Zusammenfassung in normaler Sprache

- **Ein neuer Erkenner** `TelefonRecognizer` im neuen Paket `de.skillshield.core.recognizer.telefon`, Typ `TELEFON`,
  drei Quellen (`telefon-kontext`, `telefon-durchwahl`, `telefon-landesvorwahl`). Er liest den Text einmal von links
  nach rechts, von Hand, ohne regulären Ausdruck.
- **Bestand bleibt unverändert, beweisbar.** Der `TextScanner` rechnet zuerst genau wie heute (Bestand, Geheimnisse,
  IPv6, Server). Danach füllen TELEFON-Funde nur noch die Lücken, mit der schon bewiesenen Lückenregel. Weil der
  `ProfilScanner` auf `TextScanner.standard()` aufsetzt, haben die neuen Funde automatisch Vorrang vor Profil-Funden.
- **Einzige Änderungen an bestehendem Produktcode:** `TextScanner` (eine weitere Lückenstufe, ein Eintrag in
  `standard()`), `Beschriftungen` und `Texte.HINWEIS_VOR_KOPIEREN` in der Oberfläche.
- **Prüfstand vor der Logik.** T-1 friert den heutigen Scanner ein und misst die Vermutungen. T-2 baut Negativkorpus,
  Positivkorpus, Generatoren und Grenzlast-Eingaben und versiegelt sie, bevor eine Zeile Erkennerlogik existiert.
- **5 Tasks:** Messung, Prüfstand, Einordnung + Landesvorwahl, Kontextwort + Durchwahl + Referenz-Ticket,
  Hinweistext + Dokumente + Gesamtnachweis. Nur T-4 und T-5 brauchen den vollen Build.

## 1. Lösungsansatz

### 1.1 Einordnung in den Scan: eine weitere Lückenstufe (OF-A2, D-10)

Ablauf von `TextScanner.scan` (neu nur die mit **neu** markierten Schritte):

1. Einsammeln wie heute. Prüfreihenfolge der Einordnung je Kandidat: Geheimnistyp → `geheimnisse`; IPv6-Fund →
   `ipv6`; Servertyp → `server`; **neu:** Typ `TELEFON` (`TelefonTypen.istTelefontyp`) → `telefon`; nachrangig →
   `nachrangig`; sonst `candidates`.
2. `alt`, `e1 = luecken(geheimnisse, alt)`, `e2 = luecken(ipv6, e1)` – unverändert.
3. `e3 = luecken(text, server, e2)` (bisher die Rückgabe).
4. **neu:** `return luecken(text, telefon, e3)`.

Ohne TELEFON-Kandidaten liefert `luecken` die Liste `e3` selbst: Der Scan ist dann Schritt für Schritt und
objektgleich der heutige. Die Eigenschaften (a) bis (e) aus dem Javadoc von `TextScanner` gelten für die neue Stufe:
(a) jeder Fund von `e3` steht feldgleich im Ergebnis (D-10, AK-19); (b) jeder weitere Fund hat den Typ `TELEFON`;
(c) Abdeckung = Abdeckung(`e3`) ∪ TELEFON-Kandidaten (Schutzgarantie, Reststücke ungekürzt, OF-A3); (d) unabhängig von
der Reihenfolge der Erkenner; (e) kein Fund dieser Stufe hat die Quelle `zusammengelegt`, weil der Erkenner
überlappungsfreie Kandidaten liefert (1.7). Daraus folgt die exakte Aussage „`standard()` ohne die Funde mit den drei
TELEFON-Quellen = Stand vor dem Feature“, die Grundlage aller Umstellungen in Kap. 6.4.

**Warum als letzte Stufe:** D-10 verlangt, dass TELEFON-Kandidaten auf die Teile außerhalb **aller** Funde des
bisherigen Standard-Scans zugeschnitten werden, also auch außerhalb von PASSWORT, TOKEN, IPv6, HOST und DBDIENST.

**Vorrang vor dem Profil (D-10, AK-20, AK-21) ohne Profil-Code:** `ProfilScanner.scan` ruft `basis.scan(text)` und legt
Profil-Kandidaten in dessen Lücken. Ein Profil-Kandidat, der ganz in einem TELEFON-Fund liegt, entfällt; ein teilweise
überlappter bleibt als Teilstück (Profil-Grenze G-15); ohne Überlappung bleibt er unverändert. Ein `ausser`-Eintrag im
Profil wirkt nur auf Profil-Kandidaten und kann keinen TELEFON-Fund ändern (AK-21).

**Einordnung nach Typ, nicht nach Quelle:** Profil-Funde vom Typ `TELEFON` (Abschnitt `[TELEFON]`, D-3) laufen nie durch
den `TextScanner`, sondern nur durch die Profil-Stufe des `ProfilScanner`. Die Filter in den Tests (Kap. 6.4) arbeiten
dagegen nach **Quelle**, damit Profil-Funde vom Typ `TELEFON` nicht mit herausfallen.

**OF-A2, Rückmeldung:** Ohne Änderung am `TextScanner` geht es nicht: `standard()` muss den neuen Erkenner enthalten
(AK-31), und ohne eigene Stufe käme der Kandidat in die normale Konfliktauflösung, wo er KV-, IPv4- oder PFAD-Funde
umtypen oder verschlucken könnte (Verstoß gegen D-10). Der Ablauf für alle bestehenden Typen bleibt wörtlich gleich
(D-10 erfüllt); geändert wird `TextScanner.java` genau einmal (T-3), mit Siegel-Nachtrag. Das ist dasselbe Vorgehen,
das der Nutzer für `server-hosts-erkennung` freigegeben hat. Ich lege es nicht stillschweigend fest, sondern als
**Freigabepunkt 1** (Kap. 15) vor. `ProfilScanner`, `ConflictResolver` und das Profil-Paket bleiben byte-gleich.

Verworfen: (1) Kandidaten in die normale Konfliktauflösung geben (siehe oben). (2) Den Erkenner als `nachrangig()`
kennzeichnen: Das schneidet nur gegen E-Mail/IP/URL/Pfad, kürzt Reststücke und senkt die Konfidenz auf 0,80 – falsche
Regel. (3) Ein eigener Scanner-Wrapper: Oberfläche und App rufen `standard()` auf.

### 1.2 Aufbau

| Klasse | Sichtbarkeit | Inhalt |
|--------|--------------|--------|
| `package-info` | – | Paketbeschreibung, Konfidenztabelle D-9, Grenzenübersicht |
| `TelefonTypen` | `public final` | `TELEFON`, `istTelefontyp(FindingType)` |
| `TelefonRecognizer` | `public final`, `Recognizer` | Hauptschleife (1.7), Quellen- und Konfidenzkonstanten, Javadoc D-4 bis D-10, G-n |
| `Kontextwoerter` | paketintern | die zwei geschlossenen Listen (D-4, D-5), Abgleich an einer Position (1.3) |
| `Rufnummer` | paketintern | liest eine Nummer nach D-7 ab einer Position, Datumsprüfung D-8 (1.4, 1.6) |
| `TelefonZeichen` | paketintern | Zeichenklassen, Grenzprüfung, Vergleich ohne `Locale` (1.8) |

Ein Erkenner für alle drei Regeln, weil Kontext-, Durchwahl- und Landesvorwahl-Regel dieselbe Nummer treffen können und
der Vorrang (Kontext vor Landesvorwahl, D-9) im Erkenner entschieden werden muss.

### 1.3 Kontextwörter (D-4, D-5)

- **Listen** als `private static final List<String>` in `Kontextwoerter`, je mit Javadoc „geschlossene, pflegbare Liste
  (D-n)“, in Kleinschreibung: D-4 die 27 Einträge der Anforderung, D-5 `durchwahl`, `durchwahl-nr.`, `nebenstelle`.
- **Wortanfang:** Geprüft wird nur an Positionen, vor denen kein Wortzeichen steht (1.8; `xTel.` ist kein Treffer). An
  einer solchen Position werden alle Einträge verglichen (feste Zahl, jeder höchstens 16 Zeichen): **der längste
  Eintrag, der passt und dessen Wortende stimmt, gewinnt** (`Tel.-Nr.` vor `Tel.` vor `Tel`, `Rückruf unter` vor
  `Rückruf`, `Mobile` vor `Mobil`).
- **Wortende:** Hinter dem Eintrag steht kein Wortzeichen (Codepoint) und kein `_`. Damit sind `Telefonanlage`,
  `Faxgerät`, `Mobilität`, `Handyvertrag`, `Telefonie`, `Nebenstellenanlage` keine Treffer (AK-7, AK-9).
- **Mehrwort-Einträge** (`Rückruf unter`, `erreichbar unter`): zwischen den Wörtern ein oder mehr Leerzeichen oder
  Tabulatoren derselben Zeile (P-5).
- **Lücke bis zur Nummer:** nur Leerzeichen (1.8) und Tabulatoren, höchstens ein `:` oder `=` an beliebiger Stelle der
  Lücke, kein Zeilenumbruch (AK-2, AK-6). Bei D-5 darf direkt vor der ersten Ziffer ein einzelnes `-` stehen; es gehört
  nicht zum Fund (AK-9). Steht nach der Lücke etwas anderes als der Beginn einer Nummer (1.4 Nr. 1), gibt es keinen
  Fund (G-2: `Tel. privat: …`).
- **Ziffernzahl:** D-4 6 bis 17, D-5 3 bis 17, gezählt über alle Ziffern der Nummer einschließlich einer Landesvorwahl,
  ohne die `0` in `(0)`.
- Hat eine Nummer hinter einem D-4-Wort die Form `+49`/`0049`, gilt `telefon-kontext` (D-9). Hinter einem D-5-Wort gilt
  immer `telefon-durchwahl` (P-6).

### 1.4 Aufbau der Nummer (D-7)

`Rufnummer.lese(text, start)` liest die längste Kette ab `start` und liefert einen Wert-Record (nur Zahlen, kein Text):
Beginn, Ende, Zahl der Ziffern, Zahl der Ziffern nach der Landesvorwahl, Ergebnis der Grenz- und Datumsprüfung und die
Position, an der die Hauptschleife weiterliest (stets > `start`).

1. **Beginn:** ASCII-Ziffer; oder `+` mit ASCII-Ziffer direkt dahinter; oder `(` + 1 bis 6 ASCII-Ziffern + `)` (Vorwahl
   in Klammern, P-9). Sonst keine Nummer.
2. **Gruppen** sind Läufe aus ASCII-Ziffern. **Trenner** zwischen Gruppen: eine Folge aus Leerzeichen (1.8), `-` und
   `/` mit 1 bis 3 Zeichen; nach einer schließenden Klammer 0 bis 3 Zeichen. Ist die Trennerfolge länger als 3 oder
   folgt auf sie keine Ziffer, endet die Nummer **vor** der Trennerfolge (`Diff +49 / -12`: Trenner ` / -` hat vier
   Zeichen). Punkt, Komma, Doppelpunkt, Tabulator und Zeilenumbruch sind nie Trenner.
3. **`(0)`:** Nur direkt hinter einer Landesvorwahl (`+` mit Ziffern oder `00` mit Ziffern als erste Gruppe), mit 0 bis
   3 Leerzeichen davor und dahinter. Die `0` zählt nicht.
4. **Gruppe aus einer Ziffer (P-2):** gehört nur dazu, wenn die Trennerfolge davor mindestens ein `-` oder `/` enthält
   (`030 23125-0`, `030 23125-123 / 4`). Besteht die Trennerfolge nur aus Leerzeichen, endet die Nummer vor ihr
   (`Tel. <N2> 2 Stück`, AK-4).
5. **Ende:** Hinter der letzten Ziffer (oder der schließenden Klammer) steht kein Wortzeichen und kein `_`. Sonst ist
   die **ganze** Kette kein Fund (`0123 456789abc`, `+49 30 23125123_x`, AK-13). `.`, `,`, `;`, `)`, Anführungszeichen
   dahinter sind erlaubt und gehören nicht zum Fund (AK-4). G-9 bleibt wie in der Anforderung: `0391.123.4567` liest
   nur `0391`.
6. **Obergrenze:** Die Kette wird bis zu ihrem Ende gelesen und dabei gezählt. Hat sie mehr Ziffern als erlaubt, ist
   die ganze Kette kein Fund; die Hauptschleife liest **hinter** der Kette weiter (kein Teilfund, AK-5, AK-11).
7. **Datum (D-8 Nr. 2, P-4):** Bilden die **ersten drei Gruppen** die Form `TT?MM?JJJJ` oder `JJJJ?MM?TT` (2-2-4 bzw.
   4-2-2 Ziffern, `?` jeweils genau ein `-` oder genau ein `/`, Tag 01 bis 31, Monat 01 bis 12), ist die ganze Kette
   kein Fund. Das deckt „als Ganzes“ aus D-8 ab und zusätzlich eine Uhrzeit dahinter (`Rückruf 2026-02-12 10:30` würde
   sonst `2026-02-12 10` mit zehn Ziffern liefern). `2026-13-45` ist kein plausibles Datum und bleibt Fund (AK-16).

Die Prüfungen sind Teil des einen Durchlaufs über die Kette; zurückgelesen wird höchstens die letzte Trennerfolge
(≤ 3 Zeichen).

### 1.5 Landesvorwahl ohne Kontextwort (D-6)

Auslöser an Position `i`, wenn `text` dort mit `+49` oder `0049` beginnt und das Zeichen davor (Codepoint) kein
Wortzeichen und keins aus `_ . - / \ @ #` ist (D-6, AK-13). Dann `Rufnummer.lese(text, i)`; Fund, wenn 5 bis 13
Ziffern **nach** `49` bzw. `0049` stehen (ohne `(0)`) und 1.4 Nr. 5 bis 7 bestehen. Quelle `telefon-landesvorwahl`,
0,90. `+49 Tage`, `+49%`, `+49,90`, `+49.123.456`, `0049abc` und `00494f2a-…` (Buchstabe hinter Ziffer) sind kein
Fund (AK-11, AK-13, AK-14, AK-17). Andere Landesvorwahlen lösen ohne Kontextwort nichts aus (G-4, AK-12).

### 1.6 Was nie ein Fund ist (D-8)

Ergibt sich aus 1.3 bis 1.5 ohne eigene Liste: ohne Kontextwort und ohne `+49`/`0049` wird keine Ziffernfolge gelesen
(G-1); Punkt und Doppelpunkt sind keine Trenner (Uhrzeit, Version, IP, Port bleiben unter der Mindestzahl oder enden
vor dem Zeichen); `#48213`, `CHG0012345`, `0x80070005` beginnen nicht an einer Nummernposition; `[[TELEFON_1]]`
hat kein Kontextwort davor und die Ziffer steht hinter `_` (Wortzeichen-Grenze, D-8 Nr. 6). KV-, IPv4-, URL-, PFAD- und
E-Mail-Funde behalten durch 1.1 Vorrang (D-8 Nr. 7, G-5).

### 1.7 Hauptschleife, überlappungsfreie Ausgabe, Linearität (OF-A4)

```
i = 0
solange i < n:
  wenn Wortanfang(i) und Kontextwoerter.laengster(text, i) = k:
      j = Ende der Lücke hinter k (1.3)          // nur Leerzeichen, Tab, ≤ 1 ':'/'=', bei D-5 ≤ 1 '-'
      wenn an j eine Nummer beginnt: r = Rufnummer.lese(text, j); ggf. Fund; i = r.weiter; weiter
      sonst i = j; weiter                        // Lückenzeichen können kein Kontextwort/keinen Auslöser beginnen
  wenn Landesvorwahl-Auslöser(i): r = Rufnummer.lese(text, i); ggf. Fund; i = r.weiter; weiter
  i = i + Länge des Codepoints
```

- Jede Position wird von der Hauptschleife höchstens einmal betreten; eine gelesene Kette wird übersprungen. Scheitert
  eine Kette hinter einem Kontextwort, scheitert sie auch nach D-6 (D-6 ist in beiden Grenzen strenger), ein zweiter
  Versuch ist also unnötig. Kontextwort-Abgleich: feste Schranke je Position (≤ 30 Einträge × ≤ 16 Zeichen).
  Zurückgelesen wird höchstens ein Codepoint (Grenze davor) und eine Trennerfolge (≤ 3 Zeichen).
- Ausgabe nach `start` sortiert und überlappungsfrei, weil jeder Fund hinter dem vorigen beginnt. Ein
  Eigenschaftstest prüft das über alle Korpora und Generatoren (Voraussetzung für Eigenschaft (e)).
- Folgen für AK-34: `Tel.` + eine Million Ziffern = eine Kette, über 17 Ziffern, kein Fund, ein Durchlauf;
  `0 `/`0-`/`(`/`(0) ` wiederholt = kein Auslöser; `+49 ` wiederholt = je ein Auslöser mit null Ziffern danach;
  `Tel. ` + `1 ` wiederholt = Kette `1`, die nächste Einzelziffer hat nur Leerzeichen davor (1.4 Nr. 4), kein Fund.
  Zusätzlicher Speicher: konstant plus Funde. Kein regulärer Ausdruck, keine Rekursion.

### 1.8 Zeichenklassen (OF-A5)

Gelesen wird nach Codepoints (`codePointAt`, `codePointBefore`, `Character.charCount`), wie in `ServerZeichen`.

- **Wortzeichen** (Grenzen): `Character.isLetterOrDigit(cp)` oder kombinierendes Zeichen (Mn, Mc, Me), dazu `_`.
- **Ziffern** in der Nummer: nur ASCII `0`–`9`. Arabisch-indische oder volle Breite sind Wortzeichen und keine Ziffern:
  Eine solche Ziffer direkt hinter einer ASCII-Ziffer lässt die ganze Kette scheitern (1.4 Nr. 5), eine Nummer aus
  ihnen beginnt nie (AK-33: kein Fund, kein Teilfund).
- **Leerzeichen** (P-7): U+0020, U+00A0, U+2007, U+202F (geschützte Leerzeichen kommen in Signaturen aus Outlook häufig
  vor). Tabulator nur in der Lücke zwischen Kontextwort und Nummer, nicht in der Nummer (neue Grenze G-15).
- **Zeilenumbruch:** LF, CR, U+0085, U+2028, U+2029 – nirgends erlaubt (Lücke, Mehrwort-Eintrag, Nummer).
- **Vergleich der Kontextwörter (P-5):** zeichenweise; ASCII `A`–`Z` → `a`–`z`, `Ü` → `ü`; jedes andere Nicht-ASCII-
  Zeichen nur exakt. Kein `toLowerCase` auf Text, keine `Locale`, damit kein `İ`- oder `ẞ`-Fall eine Länge ändert oder
  einen Treffer erzeugt (`MOBİL` ist kein Treffer). `Rückruf` in zerlegter Schreibweise (`u` + U+0308) ist kein Treffer
  (neue Grenze G-14).
- Alle Fundgrenzen liegen an ASCII-Zeichen; kein Fund beginnt oder endet in einem Surrogatpaar, auch nicht mit Emoji
  zwischen Kontextwort und Nummer (Emoji ist kein Lückenzeichen, also kein Fund).

### 1.9 Platzhalter, Profil, Oberfläche (OF-A6)

- `Pseudonymizer` nummeriert über **alle** Typen fortlaufend (globaler Zähler, Server-Plan P-1). Im Referenz-Ticket
  steht die Rufnummer hinter der E-Mail-Adresse, also `[[TELEFON_2]]`, nicht `[[TELEFON_1]]` (P-1); alle späteren
  Nummern verschieben sich um eins. AK-1 und AK-10 (ein Fund im Text) bleiben `[[TELEFON_1]]`.
- `Beschriftungen` bekommt den Eintrag `TelefonTypen.TELEFON.name()` → „Telefonnummer“ in der bestehenden
  `Map.ofEntries`; die Regel „eingebaute Beschriftung vor Profil-Anzeigename“ gilt unverändert (ein Profil-Abschnitt
  `[TELEFON]` mit eigenem Anzeigenamen zeigt „Telefonnummer“, wie G-11 im Server-Plan). `HtmlAbschaltungTest`,
  `FundTabellenModell` und der Renderer bleiben unberührt (OF-A6 bestätigt durch Lesen; T-3 führt die Tests aus).
- `Texte.HINWEIS_VOR_KOPIEREN` bekommt den Wortlaut aus D-13 (T-5).
- Profil: Die Profil-Prüfung sperrt `TELEFON` nicht (`ProfilLeser` kennt eine feste Liste ohne `TELEFON`, gelesen);
  `EigeneBegriffe` ebenso. Nichts zu ändern (D-3).

## 2. Betroffene Module, Pakete, Typen

### 2.1 Produktivdateien

| Datei | Task | Änderung |
|-------|------|----------|
| `core/…/recognizer/telefon/package-info.java` (neu) | T-3, T-5 | Paketbeschreibung, D-9-Tabelle, Grenzen |
| `core/…/recognizer/telefon/TelefonTypen.java` (neu) | T-3 | Typ, Einordnungsprüfung |
| `core/…/recognizer/telefon/TelefonZeichen.java` (neu) | T-3 | 1.8 |
| `core/…/recognizer/telefon/Rufnummer.java` (neu) | T-3 | 1.4 |
| `core/…/recognizer/telefon/TelefonRecognizer.java` (neu) | T-3, T-4 | 1.5 (T-3), 1.3 und 1.7 vollständig (T-4) |
| `core/…/recognizer/telefon/Kontextwoerter.java` (neu) | T-4 | 1.3 |
| `core/…/recognizer/TextScanner.java` | T-3 | Lückenstufe, `standard()` Index 12, Javadoc (nur in T-3) |
| `ui/…/logik/Beschriftungen.java` | T-3 | ein Eintrag |
| `ui/…/logik/Texte.java` | T-5 | `HINWEIS_VOR_KOPIEREN` (Wortlaut D-13) |
| `docs/betrieb/erste-schritte.md` | T-4, T-5 | Beispiel Punkt 2 (T-4), Wortlaut AK-36.2 (T-5) |
| `README.md`, `Plan.md` | T-5 | AK-36.3, AK-36.4 |

Unverändert (belegt durch `KernQuellenSiegelTest`): `ProfilScanner`, das ganze Profil-Paket, `ConflictResolver`,
`Recognizer`, `Finding`, `FindingType`, `ConfidenceLevel`, `Pseudonymizer`, `Reidentifier`, `PlaceholderSyntax`, alle
bisherigen Erkenner, alles in `io`, `vault`, der Produktcode von `app`, alle POMs.

### 2.2 Signaturskizzen

```java
package de.skillshield.core.recognizer.telefon;

/** Typ dieses Features (D-1). Einzige Stelle, an der TextScanner und Oberflaeche ihn kennen. */
public final class TelefonTypen {
    public static final FindingType TELEFON = new FindingType("TELEFON");
    private TelefonTypen() { }
    /** true fuer TELEFON; NullPointerException "type". */
    public static boolean istTelefontyp(FindingType type) { ... }
}

/** Telefon-, Fax- und Mobilnummern (D-4 bis D-8). Ausgabe sortiert und ueberlappungsfrei. */
public final class TelefonRecognizer implements Recognizer {
    public static final String QUELLE_KONTEXT = "telefon-kontext";
    public static final String QUELLE_DURCHWAHL = "telefon-durchwahl";
    public static final String QUELLE_LANDESVORWAHL = "telefon-landesvorwahl";
    public static final double KONFIDENZ_SICHER = 0.90;
    public static final double KONFIDENZ_DURCHWAHL = 0.85;
    @Override public List<Finding> detect(String text) { ... }   // NullPointerException "text"
}

// paketintern
final class Kontextwoerter {
    enum Art { TELEFON, DURCHWAHL }
    /** Laengster passender Eintrag ab pos (Wortanfang vorausgesetzt) oder null. */
    record Treffer(int ende, Art art) { }
    static Treffer laengster(String text, int pos) { ... }
}
final class Rufnummer {
    /** Ergebnis ohne Textinhalt; weiter > start. */
    record Kette(int start, int ende, int ziffern, int ziffernNachLandesvorwahl, boolean landesvorwahl49,
                 boolean grenzeGut, boolean datum, int weiter) { }
    static boolean beginntNummer(String text, int pos) { ... }
    static Kette lese(String text, int start) { ... }
}
final class TelefonZeichen {
    static boolean istWortzeichen(int cp) { ... }
    static boolean istLeerzeichen(int cp) { ... }
    static boolean istZeilenumbruch(int cp) { ... }
    static boolean gleichOhneGross(char textZeichen, char listenZeichen) { ... }   // nur A-Z und Ue (P-5)
}
```

```java
// TextScanner.scan, Skizze der Aenderung
} else if (ServerTypen.istServertyp(f.type())) { server.add(f); }
  else if (TelefonTypen.istTelefontyp(f.type())) { telefon.add(f); }      // neu
...
List<Finding> e3 = luecken(text, server, e2);                              // bisher: return
return luecken(text, telefon, e3);                                          // neu
// standard(): ..., new Ipv6Recognizer(), new ServerRecognizer(), new TelefonRecognizer()   (Index 12)
```

## 3. Wiederverwendung

- **Produkt:** `TextScanner.luecken` (Lückenregel samt Beweis), `ConflictResolver`, `Recognizer`, `Finding`,
  `FindingType`, `ConfidenceLevel`, `Pseudonymizer`/`Reidentifier`, `ProfilScanner` (unverändert, Vorrang aus 1.1),
  `Beschriftungen.typ(Finding, Map)`. Muster der handgeschriebenen Erkenner: `ServerZeichen` als Vorlage für
  `TelefonZeichen`, `FqdnRegel`/`Ipv6Recognizer` als Vorlage für Lauf-Lesen ohne Rückwärtssuche.
- **Tests:** `TextScannerStandServer` (Vorlage der Kopie), `ServerStand` (Vorlage `TelefonStand`), `ServerDifferenzTest`
  (Vorlage Differenztest, mit Profil A/B), `ServerPruefstand`/`ServerFehlalarmTest`/`ServerPositivKorpus(Test)`/
  `ServerNegativGenerator`/`ServerPositivGenerator`/`ServerGrenzlastEingaben`/`ServerGeneratorTest` (Vorlage Prüfstand
  mit Siegel, `AKTIVE_KATEGORIEN`, Gegenproben), `ServerGesamtTest` (Grenze→Test-Prüfung), `ServerReferenzTicketTest`,
  `ProfilStandSiegelTest.NAMEN` (die 22 Bestandsmengen), `SynthetischeKvNummern` (KV-Werte, `TELEFON_PROBE`),
  `SynthetischeGeheimnisse` (Beispielpasswort, Korpusleser), `profil-a.txt`, `profil-b.txt`, `Laufzeitvergleich`
  (Zeitprüfung aus `einsatzreife` 1.5), `TestdatenSynthetischTest` (Ziffernketten, unverändert), `KlartextFreiheitTest`,
  `ArchitekturRegelnTest`, `BeschriftungenTest`, die Wortliste `geheimnis/wortliste.txt` (nur lesend, ≥ 200 Wörter).

## 4. Neue Abhängigkeiten

Keine. Kein Build-Plugin, keine POM-Änderung, keine Bibliothek zur Rufnummernanalyse. Produkt nur `java.lang` und
`java.util` (Positivliste von `ArchitekturRegelnTest`).

## 5. Sicherheits- und Datenschutzaspekte

- **Offline:** kein Netzwerk-, DNS-, Datei- oder Prozesszugriff, keine Nummernliste (AK-35; `ArchitekturRegelnTest`;
  security sucht zusätzlich im Paket `telefon` nach `java.net`, `java.io`, `java.nio`, `InetAddress`, `Files`).
- **Schutz geht nie zurück:** Lückenstufe (1.1) – Abdeckung neu = Abdeckung alt ∪ TELEFON-Kandidaten; kein bestehender
  Fund ändert sich (Differenztest über alle Mengen, mit und ohne Profil).
- **Kein Klartext:** Neue Klassen werfen nur `NullPointerException("text"/"type")`, haben keinen Zustand und kein
  `toString()` mit Inhalt; die Records `Treffer` und `Kette` enthalten nur Zahlen. Eine RuntimeException kapselt der
  `TextScanner` wie bisher (AK-30). Testmeldungen nennen Fall-IDs und Zahlen, nie Rufnummern.
- **DoS:** linear, feste Schranken, kein regulärer Ausdruck (1.7); 14 Grenzlast-Eingaben (AK-34).
- **Restrisiko, bewusst:** Nummern ohne Stichwort und ohne `+49` bleiben stehen (G-1). Der Hinweis vor dem Kopieren
  und die Anleitung sagen das ab T-5 ausdrücklich; der Mensch markiert sie von Hand.
- **Fehlalarme** ersetzen zu viel, geben aber nichts preis; sie werden im Negativkorpus und in den Generatoren gemessen.

## 6. Verbindliche Regeln für engineer und Prüfer

Die Regeln aus Kap. 6 des Server-Plans gelten weiter: kein regulärer Ausdruck im Produkt, Zeilen höchstens 120
Zeichen, keine `\uXXXX`-Escapes in neuen oder geänderten Zeilen des Produkts (Sonderzeichen als `(char) 0x…`), kein
`System.out`/`System.err`, keine Mindestzahl gesenkt, kein Seed geändert, Testmeldungen ohne Textinhalt.

### 6.1 Arbeitsregeln und Builds

- Dateien nur mit Edit/Write ändern (keine Shell-Umleitung, kein `sed`, kein `Set-Content`). **Kein `mvn install`.**
- Tests schreiben und lesen nie im Benutzerordner (`%LOCALAPPDATA%\SkillShield`), nur `@TempDir` oder `target`.
- Kein Task verlangt einen Lauf mit Bildschirm (`-Dui.headless=false`). Was nur dort prüfbar ist, steht in Kap. 15
  Punkt 6 als freiwilliger Punkt der Hauptsitzung.
- **Builds je Task (der volle Build dauert etwa 45 Minuten):**
  - T-1, T-2: `mvn -pl skillshield-core clean verify` (nur Kern-Testcode ändert sich).
  - T-3: `mvn -pl skillshield-core,skillshield-ui clean verify` und gezielt
    `mvn -pl skillshield-app -am test -Dtest=ReferenzTicketStandTest,BedienungTest,ErsteSchritteBeispielTest
    -Dsurefire.failIfNoSpecifiedTests=false` (T-3 ändert keine Fundliste mit Kontextwort; die App-Tests bestätigen das).
  - T-4, T-5: `mvn clean verify` im Wurzelverzeichnis.
  - Während der Arbeit gezielte Läufe (`mvn -pl skillshield-core test -Dtest=<Klasse>`).
- Ein abgebrochener Build ist „nicht ausgeführt“, nicht grün. Der Bericht nennt Tests je Modul und Laufzeit.
- **Zeitprüfungen:** Neue Zeitprüfungen nutzen `Laufzeitvergleich` (Kap. 7.3, P-8). Schlägt eine bestehende
  Zeitprüfung (bekannt: `LaufzeitUnterLastTest`, `PathRecognizerUnixTest.ak49…`) unter Rechnerlast an, wird sie einmal
  auf entlastetem Rechner wiederholt und beide Läufe werden berichtet; gelockert wird nichts.

### 6.2 Testdaten und Wächter (D-16, OF-A7)

- **Zentrale Testklasse `de.skillshield.core.SynthetischeTelefon`:** `N1` (`0123 456 789`, gleich `TELEFON_PROBE`),
  `N2` (`030 23125-123`), `N3` (`+49 30 23125123`) und Bausteine (`0123`, `030`, `23125`, `+49`, `0049`). Jede Nummer,
  deren Ziffernblöcke nach den Regeln des bestehenden Wächters eine Neunerfolge bilden, wird **zur Laufzeit** aus Teilen
  zusammengesetzt. Durch Lesen betroffen (Auswahl): `030 23125-0` (3+5+1), `+41 44 1234567` und `0041 44 1234567`
  (2+7), ungetrennte Folgen (AK-3, AK-5, AK-15), 17 und 18 Ziffern, 14 Ziffern nach `+49`.
- **Bestehende Wächter bleiben unverändert** (`TestdatenSynthetischTest`, `ErsteSchritteWaechterTest`/
  `TestdatenWaechterTest` in app). Durch Lesen: Sie zählen Blöcke über Leerzeichen, `-`, `.`, `/`, `_`; `+` ist kein
  Trenner. `+49 30 23125123`, `030 23125-123`, `0123 456 789` und `0391 123-4567` erzeugen keine Neunerfolge (V-13).
- **Neuer Wächter `TelefonKorpusWaechterTest`** (kein Eingriff in bestehende): prüft `src/test/resources/de/skillshield/
  core/telefon/` und alle Testklassen dieses Features (Namen beginnen mit `Telefon`, dazu `SynthetischeTelefon`). Verstoß:
  eine Zeichenfolge, die mit `+49`/`0049` beginnt oder hinter einem Kontextwort steht und als Nummer nach 1.4 gelesen
  wird (unabhängige, einfache Referenzlesung im Test), deren Ziffern nach Landesvorwahl bzw. führender `0` nicht mit
  `123`, `0123`, `30 23125`, `030 23125` oder `0391 123` beginnen; Nummern anderer Länder nur aus einer geschlossenen
  Liste (die Fälle aus AK-3 und AK-12). Meldung: Datei, Zeile, Art – nie der Wert. Selbsttests je Art. Zur Laufzeit
  zusammengesetzte Werte prüfen reviewer und security von Hand.
- Korpusdateien: UTF-8 ohne BOM, LF, `# Kategorie: …`, `\n`/`\t` als Zeichenpaare (Leser wie im Server-Prüfstand).
- Das Referenz-Ticket bleibt byte-gleich (`ReferenzTicketTest`, `ReferenzTicketStandTest` prüfen es weiter).

### 6.3 Eingefroren

- Ab Abnahme T-1: `TextScannerStandTelefon` (Kopie), `TelefonStand`, `SynthetischeTelefon` (nur Ergänzungen),
  `TelefonKorpusWaechterTest`, die Ist-Werte in `TelefonVorabMessungTest`.
- Ab Abnahme T-2: `telefon/negativkorpus.txt`, `TelefonPositivKorpus`, beide Generatoren samt Seeds,
  `TelefonGrenzlastEingaben` samt Formeln, die Prüflogik der Prüfstandtests, alle `SIEGEL_*`. Danach erlaubt:
  Kategorien in `AKTIVE_KATEGORIEN` freischalten, Ist-Zahlen eintragen. **Ein Treffer im Negativkorpus ändert die
  Regel, nie den Korpus;** ist das nicht vertretbar: anhalten, melden.
- Immer: alle eingefrorenen Kopien, Siegel, Generatoren und Seeds der Vorgänger – Ausnahmen nur nach 6.4 und 6.5.

### 6.4 Umstellregel für Bestandstests (AK-19)

Nur die in Kap. 8 genannten Umstellungen sind vorgesehen. Schlägt ein anderer bestehender Test an, prüft der engineer
mit `TelefonDifferenzTest`, ob der einzige Unterschied **zusätzliche** Funde mit einer der drei Quellen aus D-9 sind.

1. **Ja, und der Test vergleicht Fundlisten oder Siegel von `standard()` mit einem Stand vor diesem Feature:** Die
   Scanfunktion wird mit `TelefonStand.ohneTelefonFunde(…)` umhüllt (bei schon umhüllten Tests zusätzlich zu
   `ServerStand.ohneServerFunde`); **Erwartungswerte und Siegel bleiben unverändert**. Kommentar
   `Umgestellt durch telefonnummern-erkennung T-n: <Grund>`; der Bericht nennt den Test einzeln. Das ist keine
   Lockerung (Eigenschaften (a), (b), (e) in 1.1).
2. **Ja, und der Test hält eine fachliche Aussage „kein Fund“ für einen Text fest, den dieses Feature jetzt ausdrücklich
   als Telefonnummer erkennt** (`ak10-telefon` u. a., Kap. 8.1): Die Erwartung wird auf den TELEFON-Fund umgestellt
   (alte und neue Erwartung im Kommentar) und einzeln berichtet.
3. **Ja, aber ein Profil-Fund ist entfallen, weil er ganz in einem TELEFON-Fund liegt:** gezielt geändert, alte und
   neue Erwartung im Kommentar, einzeln berichtet.
4. **Jede andere Abweichung ist ein Befund:** anhalten, der Hauptsitzung melden. Insbesondere: ein neuer Fund in einer
   Zeile ohne Kontextwort und ohne `+49`/`0049` (Fehler der Regel, AK-19), ein veränderter Bestandsfund, eine Änderung an
   einer Fundliste, die nicht in Kap. 8 steht und sich nicht nach 1. bis 3. erklärt.

`TelefonStand.ohneTelefonFunde` entfernt genau die Funde mit den Quellen `telefon-kontext`, `telefon-durchwahl`,
`telefon-landesvorwahl` (nicht nach Typ). T-5 gleicht die Literalliste mit den Produktkonstanten ab.

### 6.5 Siegel-Nachtrag `KernQuellenSiegelTest` (einzige Änderung eines Siegelwerts)

- T-3: neue Ausnahme `de/skillshield/core/recognizer/telefon/` (wie `server/`), mit Selbsttest; neuer SHA-256 für
  `TextScanner.java`. Kommentar `Siegel-Nachtrag telefonnummern-erkennung T-3: TextScanner – Lueckenstufe TELEFON,
  TelefonRecognizer an Index 12`. Kein anderer Siegelwert ändert sich; ab T-4 wird `TextScanner.java` nicht mehr
  angefasst.

## 7. Messplan: alt gegen neu, Prüfstand, Abnahme

### 7.1 Vermutungen, die T-1 bestätigen muss (OF-A1, OF-A3)

| Nr. | Vermutung (durch Lesen) | Folge bei Abweichung |
|-----|--------------------------|----------------------|
| V-1 | Referenz-Ticket mit `ALT`: die neun Funde aus `ReferenzTicketStand.OHNE_PROFIL`; `[114,127)` (`0391 123-4567`) ist frei | Rufnummer abgedeckt → **anhalten**, AK-37 nicht wie gefordert erreichbar |
| V-2 | Profil B: die 19 Funde aus `BEISPIELPROFIL`, keiner berührt `[106,127)`; Profil A: zehn Funde ohne Berührung | Plan für AK-37.2 anpassen, melden |
| V-3 | `Tel. 0123 456 789` im Satz: kein Fund | melden (Bestand hätte eine Telefonnummer schon erfasst) |
| V-4 | `BSNR <B> Tel. <N2>`: genau der BSNR-Fund, `N2` frei | wie V-3 |
| V-5 | `Tel. <9-stellige KV-Nummer>` mit KV-Kontext davor (`LANR Tel. <L>`, `BSNR: Tel. <B>`, `IK Tel. <I>`): KV-Fund über die Nummer oder kein Fund, je Fall gemessen | Ist-Wert festhalten; Erwartung AK-18 = „KV-Fund bleibt, TELEFON-Rest nach Lückenregel“ |
| V-6 | `+49 30 23125123` in URL (`https://wiki.kv-beispiel.example/tel/+49-30-23125123`) und in Pfad (`D:\Tel\+49 30 23125123.txt`, `/tel/+49-30-23125123`): je ein URL- bzw. PFAD-Fund über alles | Erwartung = gemessener Fund (Bestand geht vor), melden |
| V-7 | `Tel. 192.0.2.47`: genau der IPv4-Fund | wie V-6 |
| V-8 | Negativbeispiele AK-12 bis AK-17 mit Bestandsfunden: `1.2.3.4.5` IP (Bestandsbefund aus Server-Plan), `192.0.2.47` IP, `2001:db8::1` IP (ipv6), `IBAN …` kein KV-Fund, GUID evtl. TOKEN; alle übrigen frei | Ist-Liste festhalten, Bestand bleibt |
| V-9 | Bestandstexte mit Kontextwort + Ziffern (durch Lesen): `RoundtripKorpusTest` `ak10-telefon`, `ak10-rueckruf`, `bn-ak26-fremdwort-*` mit `Tel.`; `RoundtripFuzzTest` (`FREMDWOERTER_H` mit `Tel.`); `profil/negativkorpus.txt` Z. 235 (`Durchwahl 4711`); Generatoren mit `geheimnis/wortliste.txt` (`Telefon`, `phone`); Referenz-Ticket; app: `ReferenzTicketStand`, `Szenarien`; ui: `ProfilGesamtnachweisTest`, `BegriffeReferenzTicketTest`; Anleitung Punkt 2 (`Rückruf unter 23125 123`) | Liste ergänzen, je Eintrag Regel aus 6.4 nennen |
| V-10 | Kein Bestandstext enthält `+49` oder `0049` als Literal (Suche: nur Treffer in einem Kommentar) | Liste für T-3 ergänzen |
| V-11 | Platzhalter im Ticket nach dem Feature: `EMAIL_1`, `TELEFON_2`, `PFAD_3`, `IP_4`, `PFAD_5`, `PFAD_6`, `HOST_7`, `DBDIENST_8`, `PASSWORT_9`, `URL_10` | Erwartung in T-4 nach Messung |
| V-12 | Die 14 Grenzlast-Eingaben laufen mit `ALT`; Laufzeiten als Basiswert im Bericht | Basiswert im Bericht |
| V-13 | Der Ziffernketten-Wächter lässt `N1`, `N2`, `N3`, `0391 123-4567`, `+49 123 4567890`, `+43 1 5231234` als Literale zu und meldet `030 23125-0`, `+41 44 1234567` | Liste der Laufzeit-Zusammensetzungen anpassen |

Allgemeine Regel (wie im Server-Plan): Liegt bei einem Positivbeispiel heute ein Fund auf der Nummer, wird seine
Erwartung „Bestandsfund unverändert, Reststücke nach Lückenregel“ und einzeln berichtet; trifft das ein ganzes AK,
meldet die Hauptsitzung das vor dem betreffenden Task. Liegt bei einem Negativbeispiel heute ein Fund, bleibt er.

### 7.2 Einfrieren und Differenztest (AK-19, AK-20)

- **`TextScannerStandTelefon`** (T-1, Testbaum, Paket `de.skillshield.core.recognizer`): wörtliche Kopie von
  `TextScanner` (Stand T-1) ohne `standard()`, statt dessen `ALT` mit den zwölf heutigen Erkennern in derselben
  Reihenfolge.
- **`TelefonStand`** (T-1, gleiches Paket): `QUELLEN`, `istTelefonFund`, `ohneTelefonFunde(List)`,
  `ohneTelefonFunde(Function)`, `altMitProfil(Recognizer)` = `ALT.luecken(text, profil.detect(text), ALT.scan(text))`.
- **`TelefonDifferenzTest`** (T-1, fortgeschrieben bis T-5) über die 22 Mengen aus `ProfilStandSiegelTest.NAMEN`, die
  Server-Korpora, den Telefon-Negativ- und -Positivkorpus und die ersten 20 000 Texte jedes Telefon-Generators (ab T-3;
  vollständig in T-5): (1) jeder Fund von `ALT` steht feldgleich in `standard()`; (2) jeder weitere Fund hat Typ
  `TELEFON` mit einer der drei Quellen und überlappt keinen Fund von `ALT`; (3) Abdeckung neu = alt ∪ Kandidaten des
  `TelefonRecognizer`; (4) kein weiterer Fund hat die Quelle `zusammengelegt`; (5) **jeder weitere Fund liegt in einer
  Zeile mit Kontextwort aus D-4/D-5 oder beginnt mit `+49`/`0049`** (unabhängige Prüfung im Test, AK-19 letzter Satz).
  **Mit Profil A und B:** `ProfilScanner(standard(), P)` gegen `TelefonStand.altMitProfil(P)`: jeder alte Profil-Fund
  ohne Überlappung mit einem TELEFON-Fund bleibt feldgleich; jeder, der ganz in einem TELEFON-Fund liegt, entfällt;
  jede Teilüberlappung wird einzeln gemeldet; jede alte Position bleibt geschützt. Zahl der zusätzlichen Funde und der
  entfallenen Profil-Funde je Menge exakt festgehalten (T-1: alle 0); jeder einzeln im Bericht (Menge, Index, Bereich,
  Quelle).

### 7.3 Prüfstand (T-2, vor jeder Erkennerlogik)

- **Negativkorpus (AK-23):** `telefon/negativkorpus.txt`, mindestens 300 Sätze, Kategorien (a) bis (i) je mindestens
  20, darunter alle Negativbeispiele aus AK-5 bis AK-9 und AK-11 bis AK-17 und die Fast-Treffer (zu wenige Ziffern,
  Wortteil, Wort dazwischen, Zeilenumbruch, 18 Ziffern; lange Folgen zur Laufzeit, siehe 6.2). Erwartung: 0 TELEFON-Funde.
- **Negativ-Generator (AK-24):** `TelefonNegativGenerator`, fester Seed, zwei Läufe zu je 100 000 Sätzen: (1) Wortliste
  (≥ 200 Wörter, `geheimnis/wortliste.txt` ohne die Einträge, die Kontextwörter sind – `Telefon`, `phone` –, sonst
  eigene `telefon/wortliste.txt`) mit Versionen, Daten, Uhrzeiten, Ticket-/Incident-/Change-Nummern, IP mit Port,
  Beträgen, Größen, Hex, GUID und nationalen Nummern ohne Kontextwort; (2) Kontextwort aus D-4/D-5 vor einer Zahl, die
  D-4/D-5/D-8 verletzt (zu wenige/zu viele Ziffern, Datumsform auch mit Uhrzeit dahinter, `.`/`:` als Trenner,
  angehängter Buchstabe, Wort dazwischen, Zeilenumbruch). Anzahlen je Kategorie im Bericht. Erwartung: 0.
- **Positivkorpus (AK-25):** `TelefonPositivKorpus` (Java-Klasse), mindestens 60 Fälle mit Fall-ID, Kategorie
  (`KONTEXT`, `DURCHWAHL`, `LANDESVORWAHL`), Text mit Markierung der erwarteten Bereiche, Konfidenz, Quelle; enthält
  alle Positivbeispiele aus AK-1 bis AK-4, AK-9, AK-10, AK-13, AK-16 (`2026-13-45`), Satzzeichen-Grenzen, Groß-/
  Kleinschreibung, mehrere Funde je Zeile, Anführungszeichen, Zeilenumbruch zwischen zwei Zeilen.
- **Positiv-Generator (AK-26):** `TelefonPositivGenerator`, fester Seed, 100 000 gültige Nummern je Regel (Kontext 6 bis
  17 Ziffern; `+49`/`0049` mit 5 bis 13; Durchwahl 3 bis 17) in zufälligen Sätzen, mit erwartetem Bereich. Erwartung:
  100 % genau ein Fund über die ganze Nummer. Ein Generatorfall darf nie zufällig eine Datumsform (P-4) oder eine
  Einzelziffer mit Leerzeichen davor am Ende bilden; der Generator schließt das bei der Erzeugung aus (im Test belegt).
- **Grenzlast (AK-34):** `TelefonGrenzlastEingaben` mit den 14 Eingaben aus AK-34 zu je mindestens 1 000 000 Zeichen und
  je einer **Formel** für die erwartete TELEFON-Fundzahl (Herleitung im Javadoc; qa prüft sie).
- **Gegenproben:** Die Prüfstandtests laufen gegen eine Scanfunktion `Function<String, List<Finding>>`; in T-2 belegen
  künstliche Funktionen (alles ist Fund; nichts ist Fund; falscher Bereich/Quelle/Konfidenz), dass jeder Test anschlägt.
  Ab T-3 ist die Funktion `TextScanner.standard()::scan`; Kategorien werden je Task in `AKTIVE_KATEGORIEN` freigeschaltet
  (T-3 `LANDESVORWAHL`, T-4 `KONTEXT`, `DURCHWAHL`).
- **Siegel** über Korpusinhalt und Generatorausgaben (`SIEGEL_*`).
- **Zeit (P-8):** `TelefonGrenzlastTest` prüft je Eingabe Scan, Pseudonymisierung und Rückübersetzung mit
  `Laufzeitvergleich.linear` (Wachstum n/8 → n) und den Scan zusätzlich mit `Laufzeitvergleich.nichtLangsamerAls`
  gegen `TextScannerStandTelefon.ALT` (Faktor und Zuschlag in T-3 gemessen und im Javadoc begründet), dazu 60 s gegen
  Hängen und die exakte Fundzahl. Die absolute Zeit je Eingabe steht im Testbericht (Ziel < 2 s auf entlastetem Rechner).

### 7.4 Abnahme am Referenz-Ticket (AK-37, T-4)

`TelefonReferenzTicketTest`: (1) ohne Profil: die neun Funde von heute feldgleich plus genau `TELEFON[114,127)`,
0,90, `telefon-kontext` (V-1); die Zeile lautet pseudonymisiert `Melder: Thomas Krüger ([[EMAIL_1]]), Tel.
[[TELEFON_2]]` (P-1, V-11); Fachbegriffe aus AK-37.3 stehen unverändert (`export.log`/`batch.log` liegen wie im
Server-Plan Nachtrag T-5 Punkt 4 im PFAD-Fund); Rückübersetzung zeichengleich. (2) Profil A: zehn Funde + TELEFON = 11.
(3) Profil B: die 19 Funde feldgleich + TELEFON = 20. (4) Mit gemerktem `ArvisPro`: 10 + TELEFON = 11.

## 8. Bestandstests, die sich ändern

### 8.1 Zwangsläufig (durch Lesen; T-1 bestätigt die Liste)

| Test | Task | Änderung | Regel |
|------|------|----------|-------|
| `TextScannerTest.ak22_…`, `TextScannerKvnrTest.ak21_…`, `BsnrKlartextFreiheitTest.abgleich_…`, `BsnrScannerKollisionenTest.ak33_…`, `TokenKontextTest.ak43_…`, `KvStandDatumTest.altDatum_aufbauWieStandard`, `ProfilScannerTest` (drei Tests) | T-3 | Erkennerliste + `TelefonRecognizer` an Index 12, Zahl 12 → 13 | Liste (wie Server-Plan Nachtrag T-3 Punkt 2) |
| `KernQuellenSiegelTest` | T-3 | Siegel-Nachtrag 6.5 | 6.5 |
| `RoundtripKorpusTest` Fälle `ak10-telefon`, `ak10-rueckruf`, `bn-ak26-fremdwort-*` mit `Tel.` | T-4 | „kein Fund“ → ein TELEFON-Fund (`[[TELEFON_1]]`) | 6.4 Nr. 2 |
| `ReferenzTicketTest` (Rufnummer „frei“ Z. 198–200, 321–323, Fundlisten) | T-4 | Scanfunktion zusätzlich mit `ohneTelefonFunde` | 6.4 Nr. 1 |
| `ServerReferenzTicketTest`, `ProfilReferenzTicketTest`, `ProfilStandSiegelTest`, `ProfilDifferenzTest`, `ServerDifferenzTest`, `ServerGesamtTest`, `GeheimnisDifferenzTest`, `ProfilVorabMessungTest`, `ServerVorabMessungTest`, `BegriffeVorabMessungTest`, `BegriffePruefstandTest`, `ProfilScannerDifferenzTest` – soweit sie das Ticket oder betroffene Mengen vergleichen | T-4 | wie oben | 6.4 Nr. 1 |
| ui `ProfilGesamtnachweisTest`, ui `BegriffeReferenzTicketTest` | T-4 | `HEUTE` + `TELEFON[114,127)0.9:telefon-kontext`, Zahlen + 1 | 6.4 Nr. 2 (Ticket-Stand, laufen über die `Sitzung`, kein Filter möglich) |
| app `ReferenzTicketStand` (**eingefroren seit einsatzreife T-1, Freigabepunkt 2**) | T-4 | `OHNE_PROFIL`, `BEISPIELPROFIL`, `MIT_ARVISPRO` + TELEFON-Eintrag (10/20/11); Rufnummer aus `HANDARBEIT_OHNE_PROFIL` und `HANDARBEIT_MIT_PROFIL` entfernt; Javadoc | Freigabe |
| app `ReferenzTicketStandTest` | T-4 | Zahlen 9 → 10, 19 → 20; Prüfung „Rufnummer in Handarbeit“ (Z. 160) → „Rufnummer ist TELEFON-Fund“ | Freigabe |
| app `Szenarien.zweitesVorkommen` | T-4 | Rufnummer aus `PFLICHT_SCHUTZ.get(2)` statt `HANDARBEIT_MIT_PROFIL.get(1)` (Ablauf und Aussage gleich: zweites Vorkommen ohne Stichwort wird durch Markieren mitgeschützt) | Freigabe |
| `docs/betrieb/erste-schritte.md` Punkt 2 Beispiel | T-4 | `Bitte um Rückruf unter 23125 123.` (wird jetzt erkannt, `ErsteSchritteBeispielTest` schlüge an) → `Den Kollegen erreichen Sie über 0123 456 789.` | AK-36.2 |
| ui `HauptPanelAufbauTest`, app `StatuszeileBreiteTest` | T-5 | keine Änderung erwartet (vergleichen mit der Konstante, prüfen „Namen“ und „Telefon“) | – |
| app `ErsteSchritteTest` (`GRENZEN` 2, `PRUEFLISTE`), `DokumenteWiderspruchsfreiTest` | T-5 | an neuen Wortlaut angepasst, nicht gelockert (Stichwörter kommen hinzu) | AK-36.5 |

Nur ergänzt: `BeschriftungenTest` (eine Zeile), `KlartextFreiheitTest`. Unverändert grün, ausdrücklich zu bestätigen:
`IkRecognizerTest`, `LanrRecognizerTest`, `BsnrRecognizerTest`, `KvNumberScannerKettenTest`, `BsnrGrenzenTest`,
`KvKontextTest`, `KvKommaTest`, `KvSperrschriftTest`, `BsnrEigenschaftTest` (prüfen einzelne KV-Erkenner, nicht den
Scan (V)).

### 8.2 Möglich, gemessen ab T-3 (V)

`RoundtripFuzzTest` (`Tel.` + BSNR-artige Zufallszahlen; vermutlich nur Eigenschaften wie Roundtrip und Schutz, dann
unverändert), Generatoren der Vorgänger mit `Telefon`/`phone` aus der Wortliste vor Zahlen, `GrenzlastTest`,
`GeheimnisRoundtripTest`, `GeheimnisPositivKorpusTest`, `VerbindungVergleichT7Test`, `ScannerVergleichT5Test`,
`TokenFormenVergleichT6Test`, `PasswortGrenzenTest`, `VerbindungTest`, app `KorpusZahlenTest`, `PaketInhaltIT` (liest
`BEISPIELPROFIL`, folgt der Liste). Jede tatsächliche Umstellung nennt der Bericht des Tasks einzeln mit Regel aus 6.4.

**Regel für unerwartete Fälle:** 6.4 Nr. 4 – anhalten und melden, nicht anpassen.

## 9. Tasks

Jeder Task durchläuft engineer → reviewer + security → qa. Allgemeine Prüfhinweise: kein regulärer Ausdruck im
Produkt, keine Zeile über 120 Zeichen, kein Klartext in Meldungen, Umstellungen nur nach 6.4/6.5, eingefrorene Dateien
per `git diff` unverändert, Build nach 6.1.

### T-1: Messung des heutigen Stands, Einfrieren (keine Produktänderung)

- **Ziel:** Vergleich alt gegen neu möglich machen; V-1 bis V-13 durch Messung ersetzen; Testdaten-Regeln durchsetzen.
- **Dateien (Kern-Testbaum):** `recognizer/TextScannerStandTelefon.java`, `recognizer/TelefonStand.java`,
  `SynthetischeTelefon.java`, `TelefonKorpusWaechterTest.java`, `TelefonVorabMessungTest.java`,
  `TelefonDifferenzTest.java`.
- **Inhalt:** 7.1, 7.2 (T-1-Stand: volle Gleichheit `standard()` = `ALT`, mit Profil A/B gleich „alt mit Profil“).
  `TelefonVorabMessungTest` misst mit `ALT` und mit `ProfilScanner` (A, B) und hält als Ist-Tabelle fest (Typ,
  Bereich, Konfidenz, Quelle): Referenz-Ticket (Fundzahlen ohne Profil, mit A, mit B, mit `ArvisPro`); alle Beispiele aus
  AK-1 bis AK-22 und AK-37; OF-A1-Fälle; die Teilüberlappungsfälle für AK-18/AK-20 (OF-A3); die 14 Grenzlast-Eingaben
  (Laufzeit, nur Bericht). Durch Lesen: vollständige Liste nach 8.1/8.2 im Bericht.
- **AK:** AK-19 (Grundlage), AK-20 (Grundlage), AK-37 (Messung), Vorbereitung AK-18, AK-21, AK-22, AK-34.
- **Tests:** die neuen Tests; Selbsttests des Wächters je Art; Gegenprobe des Differenztests (künstlicher Erkenner mit
  TELEFON-Fund außerhalb → gezählt; im Bestand → Verstoß; Fund ohne Kontextwort/`+49` → Verstoß nach Regel 5); alle
  bestehenden Tests unverändert grün.
- **Build:** `mvn -pl skillshield-core clean verify`.
- **Prüfhinweise:** reviewer: Kopie zeichengleich mit `TextScanner` außer `standard()`/`ALT`. security: keine
  Produktdatei geändert; Wächter meldet keinen Wert. qa: jede Vermutung mit Ist-Wert bestätigt oder als Abweichung mit
  Regel aus 7.1 gemeldet; bei V-1-Abweichung anhalten.

### T-2: Prüfstand Fehlalarm und Treffer, eingefroren (keine Produktänderung)

- **Dateien (Kern-Testbaum):** `telefon/negativkorpus.txt`, ggf. `telefon/wortliste.txt`, `TelefonPruefstand.java`
  (Korpusleser, Scanfunktion, `AKTIVE_KATEGORIEN`, unabhängige Referenzlesung für Generatorerwartungen),
  `TelefonPositivKorpus.java`, `TelefonNegativGenerator.java`, `TelefonPositivGenerator.java`,
  `TelefonGrenzlastEingaben.java`, `TelefonFehlalarmTest.java`, `TelefonPositivKorpusTest.java`,
  `TelefonGeneratorTest.java`.
- **Inhalt:** 7.3. Tests gegen den echten Scanner sind vorbereitet und über leere `AKTIVE_KATEGORIEN` abgeschaltet.
- **AK:** AK-23, AK-24, AK-25, AK-26 (Aufbau), AK-34 (Eingaben und Formeln).
- **Tests:** Gegenproben je Prüfstandtest; Mindestzahlen (300 / 20 je Kategorie / 60 / je 100 000); Siegel.
- **Build:** `mvn -pl skillshield-core clean verify`.
- **Prüfhinweise:** qa: Zahlen je Kategorie, Siegel, Formeln nachvollziehbar; security: Wächter grün, nur erlaubte
  Nummernbereiche, Namen nur erfunden; reviewer: jede Kategorie (a) bis (i) belegt, alle Negativbeispiele der AKs im
  Korpus.

### T-3: Einordnung im Scan, Nummernaufbau, Landesvorwahl, Beschriftung

- **Dateien:** `core/…/recognizer/telefon/{package-info, TelefonTypen, TelefonZeichen, Rufnummer,
  TelefonRecognizer}.java` (Hauptschleife zunächst nur mit dem D-6-Auslöser), `core/…/recognizer/TextScanner.java`
  (1.1, Index 12, Javadoc mit Eigenschaften (a)–(e) der neuen Stufe), `ui/…/logik/Beschriftungen.java`; Tests
  `RufnummerTest` (1.4 vollständig, auch für Kontextfälle direkt aufgerufen: Formen aus AK-3, Enden aus AK-4, P-2,
  P-4, Obergrenze, Surrogate, Nicht-ASCII-Ziffern), `TelefonLandesvorwahlTest` (AK-10 bis AK-14), `TelefonGrenzenTest`
  (G-1, G-4, G-5), `TextScannerTelefonStufeTest` (künstliche Erkenner: TELEFON über KV-/IPv4-/PFAD-/PASSWORT-/HOST-Fund
  → Bestand feldgleich, Rest ungekürzt; ohne Kandidaten objektgleiche Liste; Reihenfolge gleichgültig; kein
  `zusammengelegt`), `TelefonGrenzlastTest` (Eingaben der Kategorie `LANDESVORWAHL` und alle ohne Kontextwort),
  `TelefonDifferenzTest` (Regel 1–5, Korpora, erste 20 000 je Generator), Freischaltung `LANDESVORWAHL`, Ergänzung
  `KlartextFreiheitTest`, `BeschriftungenTest`; Umstellungen 8.1 Zeilen 1–2.
- **AK:** AK-10 bis AK-14, AK-15, AK-16/AK-17 (ohne Kontextwort), AK-19 (Stand T-3), AK-22 (URL-Fall, G-5), AK-23 bis
  AK-26 (Landesvorwahl-Teil), AK-30, AK-31, AK-32 (Beschriftung), AK-33 (Grundlage), AK-34 (Teil), AK-35, AK-38 (Teil).
- **Build:** `mvn -pl skillshield-core,skillshield-ui clean verify` plus die drei App-Tests aus 6.1.
- **Prüfhinweise:** reviewer: Diff von `scan` zeigt nur den neuen Zweig und die neue Stufe; `Rufnummer` liest nie
  mehr als 3 Zeichen zurück. security: kein `java.net`/`java.io` im Paket, Siegel-Nachtrag genau eine Datei plus
  Ausnahme, Beschriftung über vorhandenen Renderer. qa: Differenztest ohne Verstoß, zusätzliche Funde nur Quelle
  `telefon-landesvorwahl`, jeder einzeln im Bericht; Negativkorpus und Negativ-Generator 0 mit Zahlen je Kategorie.

### T-4: Kontextwort und Durchwahl, Referenz-Ticket, Profil

- **Dateien:** `core/…/telefon/Kontextwoerter.java`, `TelefonRecognizer` (Hauptschleife vollständig nach 1.7, Javadoc
  D-4 bis D-10); Tests `KontextwoerterTest` (jedes Wort, Groß-/Kleinschreibung, Wortgrenzen, längster Eintrag, P-5),
  `TelefonKontextTest` (AK-1 bis AK-9, AK-15 bis AK-17 mit Kontextwort, AK-18), `TelefonGrenzenTest` (G-2, G-3, G-6,
  G-8 bis G-16), `TelefonReferenzTicketTest` (7.4), `TelefonProfilTest` (AK-20, AK-21: `[TELEFON]`-Abschnitt gültig,
  `ausser` ohne Wirkung, ohne Datei/„ohne Profil fortgefahren“ gleich ohne Profil), `TelefonGrenzlastTest` (alle 14
  Eingaben), `TelefonDifferenzTest` (mit Profil A/B), Freischaltung `KONTEXT`, `DURCHWAHL`; Umstellungen 8.1 ab Zeile 3
  einschließlich ui und app (Freigabepunkt 2) und das Beispiel in `erste-schritte.md`.
- **AK:** AK-1 bis AK-9, AK-15 bis AK-17 (mit Kontextwort), AK-18 bis AK-22, AK-23 bis AK-26 (vollständig), AK-27
  (Teil), AK-28 (Ticket), AK-34, AK-36.2 (Beispiel), AK-37, AK-38 (Teil).
- **Build:** `mvn clean verify`.
- **Prüfhinweise:** qa: Referenz-Ticket genau ein neuer Fund, Profil B 20 Funde, jede Umstellung einzeln mit alter und
  neuer Erwartung und Regel aus 6.4; Negativkorpus 0, Positivkorpus 100 %. security: KV-, PASSWORT- und Profil-Funde
  feldgleich, keine Rufnummer in Meldungen, `ReferenzTicketStand` nur in den freigegebenen Punkten geändert.
  reviewer: Liste der Kontextwörter genau D-4/D-5, keine weitere Änderung in ui/app als in 8.1 genannt.

### T-5: Hinweistext, Dokumente, Gesamtnachweis

- **Dateien:** `ui/…/logik/Texte.java` (`HINWEIS_VOR_KOPIEREN`), `docs/betrieb/erste-schritte.md` (AK-36.2 vollständig,
  höchstens 900 Wörter), `README.md`, `Plan.md` (neuer Nachtrag, Kap. 14 nachgeführt); Tests: ui `TexteTest` oder
  `HauptPanelAufbauTest` (Wortlaut D-13, `HINWEIS_ERKENNUNG` unverändert), app `ErsteSchritteTest`,
  `DokumenteWiderspruchsfreiTest` (AK-36.5: Anleitung, README, Hinweise, Paketdokumente nennen die Einschränkung),
  app `ErsteSchritteBeispielTest` (neue Beispiele laufen mit), `TelefonGesamtTest` (AK-27 Konsistenz und
  Strukturerhaltung, AK-28 Roundtrip Positivkorpus, AK-29 abgewählte Funde bleiben Klartext, AK-31 Text mit je einem
  Fund jeder Art, AK-33 Determinismus/leer/`null`/Emoji/`İ`, Grenze→Test-Prüfung wie `ServerGesamtTest`, Abgleich
  `TelefonStand.QUELLEN` mit Produktkonstanten, Javadoc nennt D-4 bis D-10 und jede G-n), `TelefonDifferenzTest`
  (Endzahlen, Generatoren vollständig), `KlartextFreiheitTest`.
- **AK:** AK-27 bis AK-33, AK-35, AK-36, AK-38, AK-19 (Endbericht).
- **Build:** `mvn clean verify`.
- **Prüfhinweise:** qa: `StatuszeileBreiteTest` grün (der Hinweis ist länger), jede G-n mit Test `bekannteGrenze…`,
  Laufzeiten im Bericht, jede Dokumentaussage durch einen Scan belegt. security: offline-Suche im Paket `telefon` leer;
  Anleitung verspricht nicht mehr, als erkannt wird. reviewer: Wortlaut D-13 zeichengleich, Javadoc vollständig.

### Zuordnung AK → Task

| AK | Task | AK | Task | AK | Task |
|----|------|----|------|----|------|
| 1–9 | T-4 | 20, 21 | T-1, T-4 | 30 | T-3, T-5 |
| 10–14 | T-3 | 22 | T-1, T-3, T-4 | 31 | T-3, T-5 |
| 15–17 | T-3, T-4 | 23–26 | T-2, T-3, T-4 | 32 | T-3, T-5 |
| 18 | T-1, T-4 | 27 | T-4, T-5 | 33 | T-3, T-5 |
| 19 | T-1, T-3, T-4, T-5 | 28 | T-4, T-5 | 34 | T-1 bis T-4 |
| | | 29 | T-5 | 35 | T-3, T-5 |
| | | | | 36 | T-4, T-5 |
| | | | | 37 | T-1, T-4 |
| | | | | 38 | T-3, T-4, T-5 |

## 10. Grenze → Test

| Grenze | Test (`bekannteGrenze…`) | Task |
|--------|--------------------------|------|
| G-1 nationale Nummer ohne Kontextwort | `TelefonGrenzenTest` | T-3 |
| G-2 Wort zwischen Kontextwort und Nummer | `TelefonGrenzenTest` | T-4 |
| G-3 Durchwahl/Kurznummer ohne Stichwort, `110`, `112` | `TelefonGrenzenTest` | T-4 |
| G-4 andere Landesvorwahl ohne Kontextwort | `TelefonGrenzenTest` | T-3 |
| G-5 Nummer in URL/Pfad/E-Mail | `TelefonGrenzenTest` | T-3 |
| G-6 Tabellenkopf, Zeilenumbruch | `TelefonGrenzenTest` | T-4 |
| G-7 verschiedene Schreibweisen, verschiedene Platzhalter | `TelefonGesamtTest` | T-5 |
| G-8 zweite Nummer hinter einem Kontextwort | `TelefonGrenzenTest` | T-4 |
| G-9 Punkt/Komma/Doppelpunkt als Trenner | `TelefonGrenzenTest` | T-4 |
| G-10 Datum mit Leerzeichen | `TelefonGrenzenTest` | T-4 |
| G-11 Ziffern hinter dem Fund | `TelefonGrenzenTest` | T-4 |
| G-12 nur Deutsch und Englisch | `TelefonGrenzenTest` | T-4 |
| G-13 Zahl hinter Kontextwort, die kein Telefon ist | `TelefonGrenzenTest` | T-4 |
| G-14 (neu) Kontextwort in zerlegter Unicode-Schreibweise oder mit `İ`/`ẞ` | `TelefonGrenzenTest` | T-4 |
| G-15 (neu) Tabulator oder Zeilenumbruch in der Nummer beendet sie | `TelefonGrenzenTest` | T-4 |
| G-16 (neu) Nummer, die mit einer Datumsform beginnt, ist ganz kein Fund (P-4) | `TelefonGrenzenTest` | T-4 |
| G-17 (neu) Kontextwort mit Bindestrich-Zusatz (`Fax-Nr.`, `Mobil-Nr.`) ist nicht in der Liste | `TelefonGrenzenTest` | T-4 |

## 11. Antworten auf die offenen Punkte

- **OF-A1 Vorabmessung:** T-1, V-1 bis V-13 mit Regeln bei Abweichung (7.1). Die Fundzahlen am Referenz-Ticket nach
  Lesen: ohne Profil 9 → 10, Profil A 10 → 11, Profil B 19 → 20, mit `ArvisPro` 10 → 11 (V).
- **OF-A2 Einordnung:** eine weitere Lückenstufe im `TextScanner` hinter Server (1.1). Nur mit Änderung an
  `TextScanner` erreichbar; nicht stillschweigend, sondern als Freigabepunkt 1. `ProfilScanner`, `ConflictResolver`,
  Profil-Code unverändert.
- **OF-A3 Teilüberlappung:** Lückenregel, Reststücke ungekürzt (auch einzelne Ziffern); Fälle in
  `TelefonVorabMessungTest` (T-1) und je Task im Differenztest gezählt und einzeln berichtet.
- **OF-A4 Linearität:** 1.7; Belege im Javadoc, 14 Grenzlast-Eingaben mit Wachstumsprüfung.
- **OF-A5 Zeichenklassen:** 1.8 (ASCII-Ziffern, Unicode-Wortzeichen an Grenzen, Vergleich ohne `Locale`, Codepoints).
- **OF-A6 Beschriftungen:** bestätigt, ein Eintrag; `HtmlAbschaltungTest` und Fundtabelle unberührt (1.9).
- **OF-A7 Wächter:** unverändert; Literale nur, wo keine Neunerfolge entsteht, sonst Zusammensetzung zur Laufzeit
  (6.2, V-13). Zusätzlicher `TelefonKorpusWaechterTest` für erlaubte Nummernbereiche.
- **OF-A8 Dokumenten- und Hinweistests:** `ErsteSchritteTest` (`GRENZEN` Punkt 2 „Telefon-“, „Fax-“, „Mobilnummern“;
  `PRUEFLISTE` „Telefonnummern“), `ErsteSchritteBeispielTest` (jedes Beispiel durch den Scan), `ErsteSchritteWaechterTest`
  (Ziffernketten), `DokumenteWiderspruchsfreiTest` (README „Telefon-“ unter „nicht erkannt“, Plan-Nachtrag
  „Telefonnummern“), `HauptPanelAufbauTest` und `StatuszeileBreiteTest` (Konstante, „Namen“ und „Telefon“, Breite).
  Die Stichwörter bleiben im neuen Wortlaut enthalten („Telefon-, Fax- und Mobilnummern ohne Stichwort davor …“), es
  kommen Prüfungen auf die Einschränkung dazu. Paket: `erste-schritte.md` wird beim Bau als `Erste-Schritte.txt` kopiert,
  `Stand.txt` und Prüfsummen entstehen im Build aus dem geprüften Stand (`PaketBauSchritt`); keine eingefrorene
  Prüfsumme der Anleitung gefunden (V). Der Prüfbericht von `einsatzreife` bleibt als historisches Dokument unverändert.

## 12. Abweichungen von der Anforderung, Präzisierungen, neue Grenzen

- **P-1 Platzhalternummer (AK-37.1):** Der Zähler gilt über alle Typen. Richtig ist `Tel. [[TELEFON_2]]`; die späteren
  Platzhalter im Ticket verschieben sich um eins (V-11). Heutiges Verhalten, wird nicht geändert.
- **P-2 Einzelziffer-Gruppe (D-7 Nr. 3 gegen AK-3):** D-7 Nr. 3 verlangt „direkt davor `-` oder `/` ohne
  Leerzeichen“, AK-3 erwartet `030 23125-123 / 4` als einen Fund (vor der `4` steht ein Leerzeichen). Umgesetzt: Die
  Einzelziffer gehört dazu, wenn die Trennerfolge davor mindestens ein `-` oder `/` enthält. Beide Beispiele und
  `Tel. <N2> 2 Stück` verhalten sich wie gefordert.
- **P-3 entfällt** (bewusst keine Änderung an G-9).
- **P-4 Datumsform am Anfang (D-8 Nr. 2 erweitert):** nicht nur die ganze Kette, sondern auch eine Kette, die mit einer
  plausiblen Datumsform beginnt, ist kein Fund (`Rückruf 2026-02-12 10:30`). Fehlalarmärmer; neue Grenze G-16.
- **P-5 Vergleich und Mehrwort-Einträge:** nur `A`–`Z` und `Ü` ohne Groß/klein; zwischen `Rückruf`/`erreichbar` und
  `unter` ein oder mehr Leerzeichen oder Tabulatoren; neue Grenze G-14.
- **P-6 Durchwahl mit Landesvorwahl:** hinter `Durchwahl`/`Nebenstelle` gilt immer `telefon-durchwahl` (0,85), auch
  bei `+49`. Einfacher; die Position ist in jedem Fall geschützt.
- **P-7 Leerzeichen:** auch geschützte Leerzeichen (U+00A0, U+2007, U+202F) gelten als Leerzeichen, in Lücke und
  Nummer; Tabulator nur in der Lücke (G-15). Mehr Schutz bei Nummern aus E-Mail-Signaturen, kein erkennbares
  Fehlalarmrisiko.
- **P-8 Zeitnachweis (AK-34):** statt einer festen Grenze von 2 s mit `assertTimeoutPreemptively` gelten Wachstum und
  Vergleich mit dem Scanner vor dem Feature (`Laufzeitvergleich`, eingeführt in `einsatzreife` 1.5, weil feste 2 s
  unter Rechnerlast scheitern). Die absolute Zeit wird gemessen und berichtet. Fundzahlen bleiben hart geprüft.
- **P-9 Vorwahl in Klammern:** 1 bis 6 Ziffern zwischen `(` und `)`, nur am Anfang der Nummer; `(0)` nur hinter einer
  Landesvorwahl.
- **Abweichung von AK-32/AK-35 („in ui und app ändert sich außer `Beschriftungen`, `Texte` und zugehörigen Tests
  nichts“):** Zusätzlich ändern sich Testdateien, die die Fundliste des Referenz-Tickets festhalten: ui
  `ProfilGesamtnachweisTest`, `BegriffeReferenzTicketTest`; app `ReferenzTicketStand`, `ReferenzTicketStandTest`,
  `Szenarien` (nur `zweitesVorkommen`). Kein Produktcode in app. Grund: AK-37 verlangt den neuen Fund im Ticket.
- **Abweichung von AK-19 (Liste der erwarteten Umstellungen):** Außer `ak10-telefon` stellen nach Lesen auch
  `ak10-rueckruf` (`Rückruf unter` + LANR-Wert) und die `bn-ak26-fremdwort`-Fälle mit `Tel.` um, dazu die Ticket-Tests
  aus 8.1. Die Anleitung enthält ein Beispiel, das nach dem Feature erkannt wird (wie in AK-36.2 schon vermerkt).
- **Hinweis zu den Testdaten (D-16):** `+43 1 5231234`, `+41 44 1234567`, `+1 555 0123456` stammen aus der Anforderung;
  ob die Anschlüsse in Österreich und der Schweiz vergeben sind, lässt sich offline nicht prüfen. Es gibt keinen
  Wählvorgang und keinen Netzzugriff; die Werte stehen nur in einer geschlossenen Liste des Wächters.
- **Neue Grenzen:** G-14 bis G-17 (Kap. 10). G-17 (`Fax-Nr.`, `Mobil-Nr.`) ist eine Lücke der geschlossenen Liste aus
  D-4; ich ergänze die Liste nicht eigenmächtig, sondern nenne sie als möglichen späteren Ausbau.

## 13. Risiken

- **R-1 Umfang der Umstellungen am Referenz-Ticket (T-4):** Das Ticket ist in Kern, ui und app an vielen Stellen
  eingefroren. 6.4 hält die Umstellungen mechanisch und ohne Lockerung; der Teil in app braucht Freigabepunkt 2.
- **R-2 Zufallstexte der Vorgänger** (Wortliste mit `Telefon`/`phone`, `Tel.` in Fuzz-Tests) können TELEFON-Funde
  erzeugen. Folge: mehr Filter-Umstellungen nach 6.4 Nr. 1; die Zahl steht je Task im Bericht.
- **R-3 Laufzeit:** Eine weitere Stufe kostet eine binäre Suche je Kandidat und eine Auflösung. Bestehende feste
  Zeitgrenzen sind auf diesem Rechner knapp (`PathRecognizerUnixTest`, `LaufzeitUnterLastTest` wackelig). Der Erkenner
  ist linear; T-1 misst den Basiswert, T-3 und T-4 berichten den Zuwachs.
- **R-4 Breite des Hinweises (T-5):** Der neue Hinweis ist etwa doppelt so lang. Er steht in einem umbrechenden
  Textbereich (V); `StatuszeileBreiteTest` prüft ihn bei 100 % ohne Fenster. Scheitert die Prüfung, wird nicht
  gekürzt (Wortlaut verbindlich), sondern angehalten und gemeldet. 125 % und 150 % misst nur der Bildschirmlauf.
- **R-5 Anleitung mit höchstens 900 Wörtern (T-5):** Der neue Wortlaut muss knapp sein; `ErsteSchritteTest` prüft das.
- **R-6 Fehlalarme hinter Kontextwörtern** (G-13: `Mobil 123456 Geräte`): bewusst in Kauf genommen; Negativkorpus und
  Generator messen es.

## 14. Abweichungen von Plan.md

Keine im Sinne der Architektur. Plan.md Kap. 4 und die Übersicht sehen `[[TELEFON_n]]` vor; die Modulrichtung (Kap. 5)
bleibt. Der Nachtrag vom 07.12.2026 („Telefonnummern werden nicht erkannt“) wird in T-5 durch einen neuen Nachtrag
eingeschränkt, wie AK-36.4 es verlangt.

## 15. Zur Freigabe durch den Nutzer

1. **Kleine Änderung am Herzstück `TextScanner`** (eine weitere Lückenstufe, der neue Erkenner an Index 12) mit
   dokumentiertem Siegel-Nachtrag für genau diese Datei – wie bei `server-hosts-erkennung`. Ohne diese Änderung ist die
   Anforderung nicht erfüllbar (OF-A2). **Empfehlung: ja.**
2. **Eingefrorene Testdaten des Referenz-Tickets in der App ändern** (`ReferenzTicketStand` aus `einsatzreife`, laut
   Javadoc nur mit ausdrücklicher Freigabe): die drei Fundlisten um den TELEFON-Fund ergänzen, die Rufnummer aus den
   Listen „von Hand zu markieren“ nehmen, im Ablauf `zweitesVorkommen` die Rufnummer aus der Pflichtliste nehmen. Dazu
   zwei Testdateien der Oberfläche. Nur Testcode. **Empfehlung: ja.**
3. **Platzhalternummer:** Im Ticket heißt es `Tel. [[TELEFON_2]]`, nicht `[[TELEFON_1]]` (Zählung über alle Typen,
   wie heute). **Empfehlung: so lassen.**
4. **Zeitnachweis wie seit `einsatzreife`:** Wachstum und Vergleich mit dem alten Scanner statt fester 2 s.
   **Empfehlung: ja.**
5. **Ohne Rückfrage entschieden (fehlalarmärmer oder mehr Schutz):** P-2, P-4, P-5, P-6, P-7, P-9; neue Grenzen G-14
   bis G-17.
6. **Freiwillig für die Hauptsitzung (kein Task-Bestandteil):** ein Bildschirmlauf (`-Dui.headless=false`) von
   `HauptprobeIT` und `StatuszeileBreiteTest` bei 125/150 % nach T-5. Ohne Bildschirm decken `BedienungTest`
   (Scan-Fundliste, Handarbeit, zweites Vorkommen) und `StatuszeileBreiteTest` bei 100 % dieselben Aussagen ab.
7. Keine neue Bibliothek, kein Build-Plugin, kein Netzwerkzugriff – keine Freigabe dafür nötig.

## Nachtrag zu T-1 (09.12.2026, Hauptsitzung)

1. **Verlauf.** Zwei Engineer-Durchläufe. Durchlauf 1: reviewer FAIL (Schlupfloch im Wächter für `+`-Nummern
   mit Ziffernbeginn 123; doppelte Methode `altMitBegriffen`), security PASS (niedrig). Durchlauf 2: reviewer
   PASS, security PASS (zwei Hinweise niedrig bleiben: Verstoß-Beispiele der Selbsttests unter echten
   Ortsvorwahlen, öffentliche Beispiel-IBAN). qa PASS: Kern-Build 7313 Tests, 0 Fehler, 0 übersprungen.
   Nur `skillshield-core` gebaut.
2. **Beispielnummern Österreich und Schweiz.** Abweichend von der Anforderung haben die Testwerte eine
   Teilnehmernummer mit führender 0 (nach bestem Wissen nicht vergeben, offline nicht prüfbar). Alle
   späteren Tasks nehmen die Konstanten aus `SynthetischeTelefon`, nicht die Werte der Anforderung.
3. **V-4 (Entscheidung).** Hinter `BSNR/LANR/IK/KVNR <Wert> Tel. <Nummer>` deckt ein bestehender KV-Fund
   (Konfidenz 0,4, Quelle `*-laenge-abweichend` bzw. `kvnr-form-abweichend`) die Nummer ganz ab. AK-18
   Satz 2 („zusätzlich genau ein TELEFON-Fund“) ist für diese Fälle nicht erreichbar. Es gilt Satz 3: Der
   KV-Fund bleibt, der TELEFON-Fund entfällt, die Stelle ist geschützt. Bestand geht vor.
4. **V-6 (Entscheidung).** Bei einem Windows-Pfad mit Leerzeichen endet der Pfad-Fund am ersten Leerzeichen.
   Steht dahinter der Rest einer `+49`-Nummer, darf daraus nach der Lückenregel ein TELEFON-Restfund
   entstehen. Das schützt eher mehr und ändert keinen Bestandsfund. G-5 gilt für diesen Fall nicht; die
   Grenze wird in T-5 in den Dokumenten so beschrieben.
5. **V-9 (Entscheidung).** Der Satz mit `Durchwahl 4711` im Profil-Negativkorpus wird künftig zu Recht als
   TELEFON gefunden. Die Profil-Prüfungen zählen dort weiter nur Profil-Funde; wo sie alle Funde zählen,
   wird über `TelefonStand.ohneTelefonFunde` gefiltert. Der Korpus selbst bleibt unverändert.
6. **Stichwortliste (Entscheidung, G-17).** `Fax-Nr.` und `Mobil-Nr.` (auch `Faxnummer`, `Mobilnummer`,
   `Handynummer`, `Telefonnummer`, soweit nicht schon enthalten) kommen in die geschlossene Liste der
   Kontextwörter. Korpora in T-2 und Erkenner in T-4 berücksichtigen das.
7. **Server-Generatoren im Differenztest.** Bis T-4 mit 20 000 Texten je Generator; der vollständige Lauf
   mit 100 000 ist Pflichtteil des Gesamtnachweises in T-5.
8. **Vorschlag des reviewers für T-3.** Im Differenztest Regel 5 zählt `+49`/`0049` nur an oder vor dem
   Fundbeginn (umgesetzt in Durchlauf 2).

## Nachtrag zu T-2 (09.12.2026, Hauptsitzung): Entscheidungen vor der Prüfung

1. **Änderung von P-2 (Plan 1.4 Nr. 4): Einzelziffer nach der Landesvorwahl.** Beginnt die Nummer mit `+`
   oder `00` und einer Landesvorwahl, zählt die erste Gruppe direkt dahinter auch dann mit, wenn sie nur aus
   einer Ziffer besteht und nur durch Leerzeichen getrennt ist (`Tel. +43 1 …`, `Tel. 0043 1 …`). Die
   Landesvorwahl selbst darf einstellig sein (`Tel. +1 555 …`). Weiter hinten gilt unverändert: Einzelziffer
   nur hinter `-` oder `/`. Grund: übliche Formen (Wien, Nordamerika); der Fall verlangt Kontextwort und
   Plus bzw. `00`, das Fehlalarm-Risiko ist gering. Gegenbeispiele stehen im Negativkorpus.
2. **Zeilenumbruch in der Nummer.** Es gilt G-15 (Nummer endet am Umbruch; der erste Teil ist ein Fund, wenn
   er genug Ziffern hat), nicht AK-6 Satz 3 der Anforderung.
3. **Ersatzformen wegen der strengeren Wächter** (`Wert +12345`, zur Laufzeit zusammengesetzte Datumsfälle,
   `192.0.2.0/24`, `#+49` im Satz): angenommen.
4. **Positiv-Generator ohne Leerzeichen vor `/`.** Angenommen; die Wechselwirkung mit `pfad-unix` wird in
   T-3 und T-4 gemessen.
5. **15. Grenzlast-Eingabe** `Tel. ` plus eine Million Ziffern (erwartet 0 Funde). G01 bis G14 unverändert.
6. **Auflage zur Freischaltung (nach reviewer, Durchlauf 1).** T-3 schaltet in `AKTIVE_KATEGORIEN` genau
   `LANDESVORWAHL` frei, T-4 alle drei Kategorien. qa prüft das je Task ausdrücklich. Der Wächter der
   Freischaltung in `TelefonPositivKorpusTest` hilft nur gegen „Erkenner da, Kategorie nicht freigeschaltet“.
7. **Beispiel-IBAN.** Im Negativkorpus steht eine IBAN mit ungültiger Prüfziffer (`DE00 …`) statt des
   Beispielwerts der Anforderung (security, niedrig). In `TelefonVorabMessungTest` (T-1, eingefroren) bleibt
   der alte Wert.
8. **Verlauf T-2.** Zwei Engineer-Durchläufe. Durchlauf 1: reviewer FAIL (kein Wächter der Freischaltung,
   fehlender AK-13-Fall, drei Zeilen über 120 Zeichen, tote Methode), security PASS (niedrig: IBAN).
   Durchlauf 2: reviewer PASS, security PASS. qa PASS: Kern-Build 7377 Tests, 0 Fehler, 0 übersprungen.
   Nur `skillshield-core` gebaut.

## Nachtrag zu T-3 (09.12.2026, Hauptsitzung): Entscheidungen vor der Prüfung

1. **Änderung von D-6: `0049` ohne Kontextwort braucht ein Trennzeichen.** Direkt hinter `0049` muss ein
   Trenner (Leerzeichen, auch geschütztes, `-`, `/`) oder die Klammerform `(0)` stehen. `004930…` oder
   `004912345` sind ohne Kontextwort kein Fund. `+49` bleibt unverändert, auch ohne Trenner. Mit Kontextwort
   (T-4) bleibt `Tel. 004930…` ein Fund. Grund: Die Messung in T-3 ergab 81 Zusatzfunde an reinen
   Ziffernfolgen der Bestandsmengen, die zufällig mit `0049` beginnen (KV-artige Nummern, Kennungen).
   Leitlinie: bei Zielkonflikt fehlalarmärmer. Die Referenzlesung aus T-2 wird dafür mit Zustimmung der
   Hauptsitzung an genau dieser Stelle geändert. Neue bekannte Grenze: `0049` ohne Trenner und ohne
   Kontextwort bleibt stehen (in T-5 dokumentieren).
2. **Reststücke ohne Ziffer entfallen.** Schneidet die Lückenstufe einen TELEFON-Kandidaten an Bestandsfunden
   zu und enthält ein Reststück keine Ziffer (nur `+`, Leerzeichen, `-`, `/`, Klammern), wird es verworfen.
   Reststücke mit Ziffer bleiben ungekürzt. Grund: Ein Platzhalter für ein einzelnes Trennzeichen schützt
   nichts und stört die Strukturerhaltung. Betroffen ist nur die Telefon-Stufe.
3. **Pfad mit Leerzeichen (Berichtigung von Nachtrag T-1 Nr. 4).** Gemessen: Bei `D:\Tel\+49 30 …` endet der
   Pfad-Fund am ersten Leerzeichen; vor dem `+` steht `\`, deshalb entsteht kein TELEFON-Fund, der Rest
   bleibt im Klartext. Das ist eine Lücke des Bestands (Pfade enden am Leerzeichen), kein Eingriff in diesem
   Feature. In T-5 als Grenze dokumentieren.
4. **Mehr Umstellungen an Bestandstests als in Kap. 8.1 vorgesehen** (Regel „Liste“ und Regel 1 über
   `TelefonStand.standardOhneTelefon()` bzw. `ohneTelefonFunde`); Erwartungswerte und Siegel der Bestandstests
   bleiben unverändert. Die vollständige Liste steht im Bericht des engineers und wird von reviewer und qa
   geprüft.
5. **Verlauf T-3.** Durchlauf 1: reviewer FAIL (unnötige Telefon-Filter und überholte Kommentare in
   umgestellten Bestandstests, eine Zeile über 120 Zeichen), security PASS (niedrig: Siegel-Ausnahme
   `recognizer/telefon/`, Wächter erfasst drei neue Testdateien nicht). Durchlauf 2: Filter je Stelle gemessen
   und in sechs Tests zurückgebaut; wo er bleibt, steht der Grund im Kommentar (Menge „Generatoren“,
   Text 3911, ein Fund `0049` mit Trenner). Neuer Positivfall `Tel. 0049…` ohne Trenner (KONTEXT, ab T-4
   aktiv; 154 Fälle, 164 Funde). reviewer PASS, security PASS (niedrig). qa: erster Bericht formal FAIL, weil
   der Build noch lief (kein inhaltlicher Mangel, kein Engineer-Durchlauf); nach Build-Ende PASS: Kern 7547,
   IO 186 (10 übersprungen), Vault 360, UI 1018 (6 übersprungen), drei App-Tests 32, je 0 Fehler.
   Freischaltung genau `LANDESVORWAHL`. Genau ein Zusatzfund in den 22 Bestandsmengen.
6. **Offen für T-4/T-5 (aus den Prüfungen, Schwere niedrig bzw. Anmerkung):**
   `messung-t3-zusatzfunde.txt` nennt 153 statt 154 Fälle (T-4); geteilte Literale in `RufnummerTest`
   (Z. 210–211) bekommen einen Kommentar, warum die Werte synthetisch sind (T-4); die Siegel-Ausnahme
   `recognizer/telefon/` im `KernQuellenSiegelTest` wird in T-5 durch feste Siegelwerte ersetzt.

## Nachtrag zu T-4 (09.12.2026, Hauptsitzung): Entscheidungen vor der Prüfung

1. **Zusatzfunde in den Bestandsmengen sind gewollt.** Gemessen (siehe `messung-t4-zusatzfunde.txt`): 13
   Zusatzfunde in den 22 Bestandsmengen, davon 12 neu in T-4, alle mit Quelle `telefon-kontext` hinter einem
   Kontextwort aus D-4 mit mindestens 6 Ziffern (Teil 1h: 8 Texte `Tel.`/`Tel.:` plus Ziffern; Korpus:
   `ak10-rueckruf`, `ak10-telefon`; BSNR-Korpus: `bn-ak26-fremdwort`; Referenz-Ticket: die Rufnummer). Das ist
   genau das Ziel des Features, kein Fehlalarm.
2. **Beispiel in `erste-schritte.md` geändert.** Das Plan-Beispiel mit N1 (10 Ziffern) verletzt den
   bestehenden Ziffernketten-Wächter der Anleitung. Der Wächter wird nicht gelockert; das Beispiel für „nicht
   erkannt“ lautet `Den Kollegen erreichen Sie über 23125 123.` (8 Ziffern, ohne Stichwort, bleibt
   unverändert). Plan und Anforderung gelten an dieser Stelle als entsprechend geändert.
3. **`KorpusZahlenTest` (Modul app) filtert lokal nach den drei Telefon-Quellen,** weil `TelefonStand` dort
   nicht sichtbar ist und keine POM geändert wird.
4. **`Tel. <Nummer>, BSNR <Wert>`:** Der BSNR-Erkenner des Bestands liest sein Kontextwort auch rückwärts und
   deckt die Nummer mit 0,4 ab; es entsteht kein TELEFON-Fund. Bestand geht vor (wie V-4); die Nummer ist
   geschützt.
5. **Verlauf T-4.** Durchlauf 1: reviewer FAIL (Wächter der Testdaten kannte `fax-nr.` und `mobil-nr.`
   nicht), security PASS (niedrig). Durchlauf 2: Wächter ergänzt, Selbsttest; reviewer FAIL (eine
   Kommentarzeile über 120 Zeichen), security PASS. Durchlauf 3: Zeile umgebrochen; reviewer PASS, security
   PASS (niedrig). **qa FAIL:** Der volle Build ist im Kern rot, zweimal reproduziert, nur
   `LaufzeitUnterLastTest.stellvertreter_…` (Pfad dreizehn Arten: bester Lauf rund 4,9 s gegen Grenze
   63,8 × Kalibrierung + 50 ms); einzeln ist der Test grün. Alle übrigen 7633 Kerntests grün. IO, Vault, UI
   und App hat qa deshalb nicht ausgeführt (nicht geprüft); beim engineer liefen sie im Durchlauf 1 grün
   (IO 186, Vault 360, UI 1018, App 297 plus Integrationstests). Messung security: voller Scan am
   Eingabetext des Tests rund 10 % langsamer als ohne Telefon-Erkenner (Erkenner allein 132–149 ms von rund
   1,4 s bei 4,16 Mio. Zeichen), Verhalten linear.
6. **Entscheidung des Nutzers (09.12.2026): „So abnehmen, als Grenze“.** T-4 wird mit dem qa-FAIL
   committet. Bekannte Grenze: Der volle Build ohne Bildschirm ist wegen `LaufzeitUnterLastTest` unter
   Volllast rot, bis `Laufzeitvergleich.K_PFAD_SCANNER` neu kalibriert oder der Erkenner beschleunigt wird.
   Beides ist nicht beauftragt; der Test und der Grenzwert bleiben unverändert. Folge für T-5: Der
   Gesamtlauf wird so gefahren, dass die übrigen Module trotzdem laufen, und darf genau diesen einen
   Fehlschlag haben; jeder andere Fehlschlag ist ein Mangel.

## Nachtrag zu T-5 (09.12.2026, Hauptsitzung): Entscheidungen vor der Prüfung

1. **Javadoc des Erkenners berichtigt (einzige Produktänderung neben `Texte.java`).** Das Javadoc von
   `TelefonRecognizer` nannte G-7 nicht und enthielt zu V-6 einen überholten Satz. Berichtigt nach Nachtrag
   T-3 Nr. 3; keine Codezeile geändert, Siegelwert dieser Datei nachgezogen.
2. **Hinweis vor dem Kopieren braucht drei statt zwei Zeilen** bei 900 px und 884 px Fensterbreite (Messung:
   Text 946 px, innen 430 bzw. 422 px). Der Wortlaut bleibt wie in D-13/AK-36, der Hinweis wird vollständig
   angezeigt, `StatuszeileBreiteTest` ist unverändert grün. Die Erwartung im Messtest
   `StatuszeileBreiteMessungTest.messungHinweisBereich3_V7` ist von 2 auf 3 umgestellt. Am Bildschirm nicht
   geprüft.
3. **Beispiel für eine erkannte Nummer in `erste-schritte.md`:** `Tel.: 23125 123` (8 Ziffern) statt einer
   Nummer mit Vorwahl, weil der Ziffernketten-Wächter der Anleitung ab 9 Ziffern anschlägt (wie Nachtrag
   T-4 Nr. 2).
4. **Abschlusslauf mit `-Dmaven.test.failure.ignore=true`** (Folge von Nachtrag T-4 Nr. 6): erlaubt ist
   höchstens der Fehlschlag in `LaufzeitUnterLastTest`; jeder andere ist ein Mangel.
5. **Verlauf T-5.** Durchlauf 1 (ein Engineer-Durchlauf; die Befunde aus dem ersten vollen Lauf – Javadoc
   G-7, Messtest 2/3 Zeilen – wurden vor der Prüfung nach Nr. 1 und 2 entschieden und eingearbeitet):
   reviewer PASS, security PASS (niedrig). qa PASS: voller Lauf ohne Bildschirm mit
   `-Dmaven.test.failure.ignore=true`: Core 7657 (1 Fehlschlag: nur `LaufzeitUnterLastTest`, angenommene
   Grenze), IO 186 (10 übersprungen), Vault 360, UI 1022 (6 übersprungen), App 303, Integrationstests 63
   (17 übersprungen). AK-1 bis AK-38 erfüllt, soweit ohne Bildschirm prüfbar.
6. **Offen nach Abschluss des Features (liegt beim Nutzer, nicht von selbst angestoßen):**
   - `LaufzeitUnterLastTest` unter Volllast rot; Neukalibrierung von `K_PFAD_SCANNER` oder Beschleunigung.
   - Darstellung des dreizeiligen Hinweises und alle Bildschirmtests (6 UI, 15 App) nicht geprüft.
   - security niedrig: Kurzanleitung und Hinweis nennen `0049` ohne Trenner und `+49` hinter Wortzeichen
     nicht eigens; Prüfliste Frage 3 ist enger als früher (Wortlaut AK-36); gekürzt wurden der Satz
     „Das Programm arbeitet ohne Netz.“ und ein Passwort-Beispiel.
   - reviewer: `README.md` Überschrift „Stand 07.12.2026“.
   - security niedrig aus T-1 bis T-4: AT/CH-Beispielnummern offline nicht prüfbar; Selbsttest-Nummern unter
     echten Vorwahlen; Beispiel-IBAN mit gültiger Prüfsumme in `TelefonVorabMessungTest` (eingefroren);
     geteilte Literale in `RufnummerTest`; naive Regex-Gegenprobe nur im Testcode.
   - Gründe der 10 übersprungenen IO-Tests nicht je Test geklärt.
