# Architektur: Erkennung von Servern, Hosts, Verbindungszielen und IPv6

Feature-Kurzname: `server-hosts-erkennung` (Feature 3 der Übersicht `docs/features/uebersicht-it-infrastruktur.md`).
Grundlage: `anforderung.md` (D-1 bis D-16, AK-1 bis AK-54, G-1 bis G-14, OF-F1 bis OF-F4, OF-1 bis OF-10), `Plan.md`
(Nachtrag vom 24.11.2026), Code-Stand nach `profil-grundlage` T-7 (Commit `9723c0c`). Vorbilder für Prüfstand und
Vergleich alt gegen neu: `docs/features/geheimnisse-erkennung/architektur.md`,
`docs/features/profil-grundlage/architektur.md`.

Alle Aussagen über das heutige Verhalten stammen aus dem Lesen des Quelltexts und der vorhandenen Messtests. Ich kann
keinen Code ausführen. Mit **(V)** markierte Angaben sind Vermutungen; T-1 misst sie nach, bevor Logik entsteht.

## 0. Zusammenfassung in normaler Sprache

- **Zwei neue Erkenner** im neuen Paket `de.skillshield.core.recognizer.server`: `Ipv6Recognizer` (Typ `IP`, Quelle
  `ipv6`) und `ServerRecognizer` (Typen `HOST` und `DBDIENST`: freie FQDN mit internem Suffix, Oracle-Ziel,
  ODBC/ADO-Zeichenfolge). Beide lesen den Text von Hand, ohne regulären Ausdruck, linear.
- **Bestand bleibt unverändert, beweisbar.** Der `TextScanner` rechnet zuerst genau wie heute (Bestand, dann
  Geheimnisse in die Lücken). Danach füllen IPv6-Funde und dann Server-Funde nur noch die Lücken, je mit der schon
  bewiesenen Lückenregel. Kein bestehender Fund (auch kein PASSWORT/TOKEN) ändert sich. Der `ProfilScanner` bleibt
  byte-gleich; weil er auf `TextScanner.standard()` aufsetzt, haben die neuen Funde automatisch Vorrang vor
  Profil-Funden (Reihenfolge Standard → Geheimnisse → IPv6 → Server → Profil).
- **Einzige Änderung an bestehendem Produktcode:** `TextScanner` (zwei Lückenstufen, zwei Einträge in `standard()`)
  und `Beschriftungen` in der Oberfläche. Das Kern-Siegel bekommt dafür einen dokumentierten Nachtrag.
- **Prüfstand vor der Logik.** T-1 friert den Scanner von heute als Testkopie ein und misst alle Vermutungen. T-2
  baut Negativkorpus, Positivkorpus, Generatoren und Grenzlast-Eingaben und versiegelt sie, bevor eine Zeile
  Erkennerlogik existiert.
- **7 Tasks:** Messung, Prüfstand, Einordnung + IPv6, FQDN + Beschriftung, Oracle-Ziel + Referenz-Ticket, ODBC,
  Gesamtnachweis + Anleitung.

## 1. Lösungsansatz

### 1.1 Einordnung in den Scan: zwei weitere Lückenstufen (OF-2, D-11)

**Entscheidung:** Änderung am `TextScanner`, keine Änderung am `ProfilScanner`, am `ConflictResolver` oder an einem
bestehenden Erkenner. Eine Rückmeldung an den product-owner ist nicht nötig: Die Hauptsitzung hat die Änderung am
`TextScanner` unter der Bedingung Differenztest + dokumentierter Siegel-Nachtrag zugelassen; D-11 („TextScanner-Ablauf
für bestehende Typen unverändert“) bleibt wörtlich erfüllt, weil der Ablauf für alle bisherigen Kandidaten Schritt
für Schritt gleich bleibt.

Ablauf von `TextScanner.scan` (neu nur die mit **neu** markierten Schritte):

1. Einsammeln wie heute. Jeder Kandidat wird nach seinen **Daten** (nicht nach der Stelle in der Liste) einsortiert,
   in dieser Prüfreihenfolge:
   a. Typ PASSWORT oder TOKEN → `geheimnisse` (wie heute);
   b. **neu:** Typ `IP` **und** Quelle `ipv6` (`ServerTypen.istIpv6Fund`) → `ipv6`;
   c. **neu:** Typ `HOST` oder `DBDIENST` (`ServerTypen.istServertyp`) → `server`;
   d. nachrangiger Erkenner → `nachrangig` (wie heute); sonst `candidates` (wie heute).
2. `alt` = bisheriger Ablauf (Zuschneiden nachrangiger Erkenner, Auflösung) – unverändert.
3. `e1 = luecken(text, geheimnisse, alt)` – unverändert (liefert `alt` selbst, wenn leer).
4. **neu:** `e2 = luecken(text, ipv6, e1)`.
5. **neu:** `return luecken(text, server, e2)`.

`luecken` ist die vorhandene, bewiesene Lückenregel. Ohne IPv6- und Server-Kandidaten liefern Schritt 4 und 5 die
Liste `e1` selbst: Der Scan ist dann Schritt für Schritt und objektgleich der heutige. Die Eigenschaften (a) bis (d)
aus dem Javadoc von `TextScanner` gelten je Stufe, weil jede Stufe als `alt` eine überlappungsfreie, aufgelöste Liste
bekommt:

- (a) Jeder Fund von `alt` und jeder Geheimnis-Fund steht feldgleich im Ergebnis (AK-28, AK-35).
- (b) Jeder weitere Fund hat Typ `IP` mit Quelle `ipv6` oder Typ `HOST`/`DBDIENST`.
- (c) Abdeckung = Abdeckung(`e1`) ∪ IPv6-Kandidaten ∪ Server-Kandidaten (Schutzgarantie; `RoundtripFuzzTest` und
  `GrenzlastTest` bleiben gültig, weil Reststücke ungekürzt bleiben).
- (d) Unabhängig von der Reihenfolge der Erkenner (Einordnung nur nach Typ und Quelle).
- **(e) neu:** Kein Fund dieses Features hat die Quelle `zusammengelegt` (`Finding.SOURCE_MERGED`). Grund: Beide
  Erkenner liefern untereinander überlappungsfreie Kandidaten (1.8), Reststücke überlappungsfreier Kandidaten sind
  wieder überlappungsfrei, und IPv6 und Server liegen in getrennten Stufen. Damit ist „Fund dieses Features“ allein an
  der Quelle erkennbar – Grundlage des Filters in 6.6.

Warum **IPv6 vor Server**: Ein IPv6-Kandidat und ein Server-Kandidat können sich in Randfällen überlappen
(`fe80::a1.kvbsp.local`, `Server=2001:db8::1;Database=x`). In einer gemeinsamen Stufe würde der `ConflictResolver`
sie zu einem Fund mit Quelle `zusammengelegt` verbinden (Typ je nach Konfidenz). Getrennte Stufen vermeiden das
deterministisch: IP ist der bestehende, grundlegendere Typ; der Server-Kandidat wird am IPv6-Fund zugeschnitten
(neue Grenze G-15). Warum **Geheimnisse vor beiden**: PASSWORT/TOKEN sind Bestand (AK-35); ein Server-Kandidat darf
sie nicht umtypen (`Passwort: app01.kvbsp.local` bleibt PASSWORT).

**Vorrang vor dem Profil (AK-29, AK-32) ohne Profil-Code:** `ProfilScanner.scan` ruft `basis.scan(text)` mit
`basis = TextScanner.standard()` und legt Profil-Kandidaten in dessen Lücken. Da `standard()` die neuen Funde schon
enthält, entfällt ein Profil-Kandidat, der ganz in einem neuen Fund liegt (`dbsrv-ora01` im Oracle-Ziel), und ein
teilweise überlappter bleibt als Teilstück (Profil-Grenze G-15). Ohne Überlappung bleibt er unverändert.

Verworfen: (1) Neue Kandidaten in die normale Konfliktauflösung geben – ein FQDN in URL/UNC-Pfad oder ein IPv6-Kandidat
neben einem KV-Fund würde bestehende Funde verschlucken oder umtypen. (2) Eine gemeinsame Stufe für IPv6 und Server –
siehe oben, zusammengelegte Funde. (3) Einordnung über eine neue Methode in `Recognizer` – Schnittstellenänderung
(D-15). (4) Ein eigener Wrapper-Scanner statt `TextScanner` – `standard()` muss die neuen Erkenner enthalten (AK-46),
und die Oberfläche ruft `standard()` bzw. `ProfilScanner(standard(), …)` auf. (5) Einordnung von IPv6 nur über den
Typ – IP ist Bestandstyp; die Quelle trennt sauber (OF-2).

### 1.2 Aufbau der Erkenner

| Klasse | Sichtbarkeit | Inhalt |
|--------|--------------|--------|
| `ServerTypen` | `public final` | `HOST`, `DBDIENST`, `istServertyp(FindingType)`, `istIpv6Fund(Finding)` |
| `Ipv6Recognizer` | `public final`, `Recognizer` | D-9 (1.7) |
| `ServerRecognizer` | `public final`, `Recognizer` | ruft Oracle-, ODBC-, FQDN-Regel, setzt den Vorrang im Erkenner (1.8) durch |
| `ServerZeichen` | paketintern | Zeichenklassen, Grenzprüfung, ASCII-Vergleich, Zeilenumbrüche (1.9) |
| `FqdnRegel` | paketintern | D-4 (1.3) |
| `OracleRegel` | paketintern | D-6 (1.4), Anker als eigene Konstanten (OF-6) |
| `OdbcRegel` | paketintern | D-7 (1.5) |
| `ServerWerttest` | paketintern | D-8 (1.6), Liste der Standard-Dienstnamen |

Zwei Erkenner, weil IPv6 einen bestehenden Typ trägt und in einer eigenen Stufe laufen muss (1.1), und weil AK-46 „die
neuen Erkenner“ einzeln in `standard()` erwartet. HOST und DBDIENST liegen in **einem** Erkenner, weil Oracle-, ODBC-
und FQDN-Regel denselben Text treffen können und der Vorrang zwischen ihnen im Erkenner entschieden werden muss (1.8).

**Pflegbare Konstanten** (je genau einmal, `private static final List<String>`, Javadoc „geschlossene, pflegbare
Liste (D-n)“, nur ASCII-Kleinbuchstaben): interne Suffixe (D-4: `local`, `intern`, `lan`, `corp`, `internal`),
Oracle-Anker (`jdbc:oracle:thin:`, `jdbc:oracle:oci:`; Wörter `sqlplus`, `sqlldr`, `expdp`, `impdp`, `connect`,
`conn`), Host-Schlüssel (`server`, `data source`, `host`), Dienst-Schlüssel (`database`, `initial catalog`),
Protokollpräfixe (`tcp:`, `np:`, `lpc:`), ausgeschlossene Hosts (`localhost`, `(local)`), Standard-Dienstnamen (D-8
Nr. 3, 15 Namen).

### 1.3 FQDN im freien Text (D-4)

Ein Durchlauf über den Text. **Lauf** = maximale Folge aus ASCII-Buchstaben, ASCII-Ziffern, `-` und `.`. Je Lauf:

1. Grenze davor: Das Zeichen (Codepoint) vor dem Lauf ist kein Wortzeichen (1.9), nicht `_`, nicht `@`. (`.` und `-`
   können nicht davor stehen, sie gehören zum Lauf.)
2. Ein einzelner `.` am Laufende wird abgezogen (Satzende). Was übrig bleibt, ist die **Kette**.
3. Grenze dahinter: Das Zeichen hinter der Kette (bzw. hinter dem abgezogenen Punkt) ist kein Wortzeichen und nicht
   `_`. Port, `/`, Anführungszeichen, Klammern, `,`, `;`, `:` und Leerraum sind erlaubt.
4. Die ganze Kette wird geprüft (kein Teilstück, keine Suche nach einer kürzeren Kette im Lauf): Länge ≤ 253; Zerlegung
   an `.` in Labels; jedes Label 1 bis 63 Zeichen, beginnt und endet mit Buchstabe oder Ziffer; mindestens drei
   Labels; erstes Label enthält einen ASCII-Buchstaben; letztes Label (ASCII ohne Groß/klein) in der Suffixliste.
5. Besteht die Kette, ein Kandidat `HOST`, 0,90, Quelle `fqdn`. Weiter hinter dem Lauf.

Folgen (je Beispiel ein Test): `.config.dev.local` beginnt mit `.` (leeres erstes Label) → kein Fund; `a..b.local`
leeres Label → kein Fund (auch kein `b.local`); `x.a.b.local` → ganze Kette; `a.b.local.json` → letztes Label `json`;
`a.b.local_x` → `_` dahinter; `büro.kvbsp.local` → `ü` ist Wortzeichen vor dem Lauf `ro.kvbsp.local` → kein Fund, kein
Teilfund (AK-7, AK-48); `_ldap._tcp.kvbsp.local` → `_` vor jedem Lauf; `t.krueger@srv.kvbsp.local` → `@` davor (und
ohnehin EMAIL-Bestand); `jdbc:oracle:thin:@host.kvbsp.local` → `@` davor (die Oracle-Regel findet ihn).

### 1.4 Oracle-Verbindungsziel (D-6)

Suche der Anker in einem Durchlauf; Vergleich ASCII ohne Groß/klein (AK-12 `JDBC:ORACLE:THIN:`).

- **JDBC-Anker** `jdbc:oracle:thin:` / `jdbc:oracle:oci:`; Grenze davor: kein Wortzeichen. Unmittelbar danach
  entweder `@` oder `Benutzer[/Passwort]@`.
- **Wort-Anker** `sqlplus`, `sqlldr`, `expdp`, `impdp`, `connect`, `conn` als ganzes Wort (davor und dahinter kein
  Wortzeichen, kein `_`, `-`). Danach Leerraum derselben Zeile, höchstens zwei Optionen (`-` + 1 bis 64 Zeichen ohne
  Leerraum, je gefolgt von Leerraum), dann `Benutzer[/Passwort]@` (Pflicht; `sqlplus @skript.sql` ist ein Skriptaufruf,
  kein Ziel).
- **Benutzer** ASCII-Buchstabe + bis 29 aus `A-Z a-z 0-9 _ $ #`; **Passwort** 1 bis 128 Zeichen ohne Leerraum, `/`, `@`
  (dieselbe Form wie in `Verbindungsregel`; P-4: `Benutzer@` ohne Passwort ist ebenfalls zulässig).
- **Ziel:** optional `//`, dann **Host** (1 bis 253 aus `A-Z a-z 0-9 - _ .`), `:`, **Port** (1 bis 5 ASCII-Ziffern,
  Pflicht). Danach: `/` oder `:` + **Dienst** (1 bis 128 aus `A-Z a-z 0-9 _ - . $ #`; ein `.` oder `,` am Ende wird
  abgezogen) – oder kein Dienst; dann darf hinter dem Port kein ASCII-Buchstabe, keine Ziffer und kein `_` stehen.
- Host und Dienst gehen durch den Wert-Test (1.6). Kandidaten: `HOST` 0,95 `jdbc-host`, `DBDIENST` 0,95 `jdbc-dienst`.
  Ein verworfener Host verwirft den Dienst nicht und umgekehrt (AK-16 `@dbsrv-ora01:1521/orcl`: Host ja, Dienst nein).
- Weitersuche hinter dem Anker. Jeder Anker liest höchstens 2·65 + 30 + 129 + 2 + 253 + 6 + 129 Zeichen plus Leerraum
  (feste Schranke).

`jdbc:postgresql://…`, `jdbc:sqlserver://…` haben keinen Anker dieser Liste; der URL-Bestand bleibt (AK-21).
`scott/<P3>@dbsrv-ora01.kvbsp.local:1521/ABRPROD` hinter `sqlplus` liefert Host und Dienst als Kandidaten; der Host liegt
im heutigen EMAIL-Fund (V-9) und entfällt nach der Lückenregel, `ABRPROD` bleibt als DBDIENST (AK-22, gemessen in T-5).

### 1.5 ODBC/ADO-Zeichenfolge (D-7)

Je Zeile (Zeilenumbrüche nach 1.9) ein Durchlauf; die Zeile wird an `;` in **Abschnitte** geteilt.

- **Paar:** Ein Abschnitt enthält ein Paar, wenn vor seinem ersten `=` (Leerraum davor übersprungen) mindestens ein
  Namenszeichen steht. **Name** = der Lauf aus ASCII-Buchstaben, Ziffern, Leerzeichen, `_`, `-` direkt vor dem `=`,
  rückwärts höchstens 32 Zeichen gelesen (feste Schranke), außen von Leerzeichen befreit.
- **Schlüssel:** Der Name **endet** (ASCII ohne Groß/klein) auf einen Host- oder Dienst-Schlüssel, und davor steht
  Namensanfang oder ein Leerzeichen (P-3: damit gilt `Verbindung: Server=db01;Database=Demo`, aber nicht
  `Fileserver=x`).
- **Zweites Paar:** Nur wenn die Zeile mindestens zwei Abschnitte mit Paar hat, werden ihre Schlüssel ausgewertet
  (AK-19). Die Kandidaten einer Zeile werden bis zum Zeilenende gesammelt und erst dann übernommen oder verworfen.
- **Wert:** ab dem ersten `=` bis zum Abschnittsende (`;` oder Zeilenende), außen von Leerraum befreit. Beginnt er mit
  `jdbc:` oder enthält er `://`, wertet die ODBC-Regel ihn nicht aus (P-3; Oracle-Regel bzw. URL-Bestand).
- **Host-Wert:** Protokollpräfix `tcp:`/`np:`/`lpc:` überspringen; hat der Rest die Form `[//]host:port/dienst` oder
  `host:port:sid` (1.4), gelten Host und Dienst wie dort, aber mit ODBC-Quellen und 0,90 (P-5). Sonst endet der Host am
  ersten `,`, `:` oder `\` (Port, Instanz bleiben stehen, G-7). Host-Zeichen wie 1.4; ein Zeichen außerhalb (Leerzeichen,
  Umlaut) im Host-Teil → kein Fund.
- **Dienst-Wert:** ganzer Wert, Zeichen wie 1.4.
- Kandidaten: `HOST` 0,90 `odbc-host`, `DBDIENST` 0,90 `odbc-dienst`.

Linear: jede Zeile wird einmal gelesen, je `=` höchstens 32 Zeichen rückwärts. `Server=` wiederholt ist ein Abschnitt
mit einem Paar (kein Fund), `Server=a;` wiederholt ergibt je einen HOST-Fund `a`.

### 1.6 Wert-Test (D-8)

Ein Wert ist **kein** Fund, wenn: leer; nur aus `.`; beginnt mit `<`, `${`, `$(`, `%`, `{`, `[`, `*`; (Host)
`localhost`, `(local)`, `127.0.0.1` (ASCII ohne Groß/klein) oder eine IPv4-Form (vier Blöcke aus 1 bis 3 Ziffern,
je ≤ 255, getrennt durch `.`); (Dienst) Standardname der Liste; ein Zeichen außerhalb der Zeichenmenge. Sonst Fund –
auch `Database=Demo`. Der Wert-Test liest nur den Wert (≤ 253 bzw. 128 Zeichen).

### 1.7 IPv6 (D-9)

**Lauf** = maximale Folge aus ASCII-Hexziffern und `:`. Je Lauf:

1. Grenze davor: kein Wortzeichen (1.9), kein `_`, kein `-` (`:` und Hexziffern gehören zum Lauf).
2. Grenze dahinter: kein Wortzeichen, kein `_`, kein `-`; **und nicht `.` gefolgt von einer ASCII-Ziffer** (P-2:
   eingebettete IPv4 wie `::ffff:192.0.2.1` ist kein IPv6-Fund, AK-26). `.` am Satzende, `/`, `]`, `%`, `,`, Leerraum
   sind erlaubt.
3. Der ganze Lauf wird geprüft (keine Teilsuche): Gruppen aus 1 bis 4 Hexziffern, getrennt durch genau ein `:`,
   höchstens einmal `::` (auch am Anfang oder Ende); kein einzelnes `:` am Anfang oder Ende, kein `:::`.
   - volle Form: genau acht Gruppen, kein `::` → `IP` 0,90;
   - verkürzte Form: genau ein `::`, 2 bis 7 Gruppen (P-2: höchstens sieben), mindestens fünf Hexziffern insgesamt,
     mindestens eine ASCII-Ziffer `0`–`9` → `IP` 0,85.
4. Quelle `ipv6`. Weiter hinter dem Lauf.

Folgen: `::1`, `::`, `1::`, `a::b`, `dead::beef`, `Add::Bad` kein Fund; `std::string` (Lauf `d` hinter `s`) kein Fund;
`12:30:45`, `00:1A:2B:3C:4D:5E` falsche Gruppenzahl; `x2001:db8::1` Buchstabe davor; `:2001:db8::1` einzelnes `:` am
Anfang; `[2001:db8::1]:8443` → `2001:db8::1`; `fe80::1%eth0` → `fe80::1`. Kein `InetAddress`, keine JDK-Netzklasse.

### 1.8 Vorrang im Erkenner, überlappungsfreie Ausgabe

`ServerRecognizer.detect` sammelt zuerst Oracle-, dann ODBC-, dann FQDN-Kandidaten. Ein ODBC-Kandidat, der einen
Oracle-Kandidaten überlappt, entfällt; ein FQDN-Kandidat, der einen Oracle- oder ODBC-Kandidaten überlappt, entfällt
(P-7). Nach Konstruktion liegt ein solcher FQDN-Kandidat ganz in dem anderen (gleicher Bereich wie
`Host=db01.kvbsp.local`, oder Teil eines Dienstnamens mit `$`/`#`); es geht keine Position verloren. Die Ausgabe ist
nach `start` sortiert und paarweise überlappungsfrei; ein Eigenschaftstest prüft das über alle Korpora und
Generatoren (Voraussetzung für Eigenschaft (e) in 1.1). `Ipv6Recognizer` ist überlappungsfrei, weil Läufe disjunkt
sind. AK-11: derselbe Bereich `dbsrv-ora01.kvbsp.local` kommt nur aus der Oracle-Regel (`jdbc-host`), die FQDN-Regel
sieht ihn wegen `@` davor nicht.

### 1.9 Zeichenklassen (OF-5)

Gelesen wird nach Codepoints (`codePointAt`, `codePointBefore`, `Character.charCount`). **Wortzeichen** für
Grenzprüfungen: `Character.isLetterOrDigit(cp)` oder kombinierendes Zeichen (Typen Mn, Mc, Me) – damit beginnt kein Fund
hinter einem Umlaut oder Akzent (P-6). Innerhalb eines Funds nur ASCII (Labels, Hexziffern, Host- und Dienstzeichen).
Vergleich mit Suffixen, Ankern, Schlüsseln, Listen: zeichenweise, `A-Z` → `a-z`, jedes Nicht-ASCII-Zeichen passt nie
(kein `toLowerCase`, keine `Locale`, kein `İ`-Fall). Zeilenumbruch: LF, CR, CR LF, U+0085, U+2028, U+2029. Leerraum:
`Character.isWhitespace` oder `Character.isSpaceChar` ohne Zeilenumbrüche. Weil alle Fundgrenzen an ASCII-Zeichen oder
nach einem ganzen Codepoint liegen, beginnt und endet kein Fund in einem Surrogatpaar (AK-48).

### 1.10 Linearität (OF-4, AK-49)

Beleg im Javadoc jeder Regel: FQDN und IPv6 lesen jedes Zeichen einmal als Teil genau eines Laufs, die Prüfung eines
Laufs ist linear in seiner Länge und bricht bei Länge > 253 bzw. bei der neunten Gruppe oder dem zweiten `::` ab
(ein Label aus einer Million Buchstaben, `a.` wiederholt, `:`/`::` wiederholt: je ein Lauf, linear). Oracle: feste
Schranke je Anker (1.4), Weitersuche hinter dem Anker. ODBC: eine Zeile einmal, je `=` höchstens 32 Zeichen rückwärts.
Zusätzlicher Speicher: konstant plus Kandidaten. Keine Rekursion, kein regulärer Ausdruck, kein Zurücksetzen der
Leseposition über diese Schranken hinaus. Die zwei weiteren Lückenstufen kosten je eine binäre Suche pro Kandidat und
eine Auflösung (Javadoc `TextScanner`).

### 1.11 Platzhalter, Profil, Oberfläche (OF-7, OF-8)

- **OF-7:** `Pseudonymizer` zählt je Typname und Wert (Map `typ → wert → nummer`), nicht nach Quelle. Gleiche
  Zeichenfolge und Typ `HOST` aus Profil und Feature erhalten denselben Platzhalter (AK-31). **Aber:** Die Nummer ist
  ein **globaler** Zähler über alle Typen (`counter[0]`). Deshalb heißt es in einer Zeile mit Host und Dienst
  `[[HOST_1]]` und `[[DBDIENST_2]]`, nicht `[[DBDIENST_1]]` (P-1).
- **OF-8:** `Beschriftungen.typ(Finding, Map)` prüft zuerst die eingebaute Tabelle, dann den Profil-Anzeigenamen; mit
  dem neuen Eintrag gilt für `HOST` „Server“ ohne weitere Codeänderung (G-11). Profil B setzt für `[HOST]` ohnehin
  `anzeige = Server`; sichtbar ändert sich damit nichts. `HtmlAbschaltungTest` und `FundTabellenModell` bleiben
  unberührt (Darstellung über den vorhandenen Renderer).

## 2. Betroffene Module, Pakete, Typen

### 2.1 Produktivdateien

| Datei | Task | Änderung |
|-------|------|----------|
| `core/…/recognizer/server/package-info.java` (neu) | T-3 | Paketbeschreibung, Konfidenztabelle D-10, Grenzen-Übersicht |
| `core/…/recognizer/server/ServerTypen.java` (neu) | T-3 | Typen, Einordnungsprüfungen |
| `core/…/recognizer/server/ServerZeichen.java` (neu) | T-3 | 1.9 |
| `core/…/recognizer/server/Ipv6Recognizer.java` (neu) | T-3 | 1.7 |
| `core/…/recognizer/TextScanner.java` | T-3, T-4 | Lückenstufen (T-3), `standard()` Index 10 (T-3) und 11 (T-4), Javadoc |
| `core/…/recognizer/server/ServerRecognizer.java` (neu) | T-4, T-5, T-6 | 1.8 |
| `core/…/recognizer/server/FqdnRegel.java` (neu) | T-4 | 1.3 |
| `core/…/recognizer/server/OracleRegel.java` (neu) | T-5 | 1.4 |
| `core/…/recognizer/server/ServerWerttest.java` (neu) | T-5, T-6 | 1.6 |
| `core/…/recognizer/server/OdbcRegel.java` (neu) | T-6 | 1.5 |
| `ui/…/logik/Beschriftungen.java` | T-4 | zwei Einträge |
| `docs/betrieb/profil-anleitung.md` | T-7 | AK-54 |

Unverändert (belegt durch `KernQuellenSiegelTest`): `ProfilScanner`, das ganze Profil-Paket, `ConflictResolver`,
`Recognizer`, `Finding`, `FindingType`, `ConfidenceLevel`, `Pseudonymizer`, `Reidentifier`, `PlaceholderSyntax`, alle
bisherigen Erkenner einschließlich `Ipv4Recognizer` und `Verbindungsregel`, alles in `io`, `vault`, `app`, alle POMs.

### 2.2 Signaturskizzen

```java
package de.skillshield.core.recognizer.server;

/** Typen dieses Features (D-1). Einzige Stelle, an der TextScanner und Oberflaeche sie kennen. */
public final class ServerTypen {
    public static final FindingType HOST = new FindingType("HOST");
    public static final FindingType DBDIENST = new FindingType("DBDIENST");
    private ServerTypen() { }
    /** true fuer HOST und DBDIENST; NullPointerException "type". */
    public static boolean istServertyp(FindingType type) { ... }
    /** true fuer Typ IP mit Quelle Ipv6Recognizer.QUELLE; NullPointerException "finding". */
    public static boolean istIpv6Fund(Finding finding) { ... }
}

/** IPv6-Adressen (D-9), Typ IP. Ausgabe sortiert und ueberlappungsfrei. */
public final class Ipv6Recognizer implements Recognizer {
    public static final String QUELLE = "ipv6";
    public static final double KONFIDENZ_VOLL = 0.90;
    public static final double KONFIDENZ_KURZ = 0.85;
    @Override public List<Finding> detect(String text) { ... }   // NullPointerException "text"
}

/** FQDN mit internem Suffix (D-4), Oracle-Ziel (D-6), ODBC/ADO (D-7). Ausgabe sortiert, ueberlappungsfrei (1.8). */
public final class ServerRecognizer implements Recognizer {
    public static final String QUELLE_FQDN = "fqdn";
    public static final String QUELLE_JDBC_HOST = "jdbc-host";
    public static final String QUELLE_JDBC_DIENST = "jdbc-dienst";
    public static final String QUELLE_ODBC_HOST = "odbc-host";
    public static final String QUELLE_ODBC_DIENST = "odbc-dienst";
    @Override public List<Finding> detect(String text) { ... }   // NullPointerException "text"
}

// paketintern
final class FqdnRegel   { static void finde(String text, List<Finding> ziel) { ... } }
final class OracleRegel { static void finde(String text, List<Finding> ziel) { ... } }
final class OdbcRegel   { static void finde(String text, List<Finding> ziel) { ... } }
final class ServerWerttest {
    static boolean hostBesteht(String text, int start, int end) { ... }
    static boolean dienstBesteht(String text, int start, int end) { ... }
}
```

```java
// TextScanner.scan, Skizze der Aenderung
} else if (ServerTypen.istIpv6Fund(f)) { ipv6.add(f); }
  else if (ServerTypen.istServertyp(f.type())) { server.add(f); }
...
List<Finding> ergebnis = luecken(text, geheimnisse, alt);   // wie bisher
ergebnis = luecken(text, ipv6, ergebnis);                    // neu
return luecken(text, server, ergebnis);                      // neu
// standard(): ..., new PasswortRecognizer(), new TokenRecognizer(), new Ipv6Recognizer(), new ServerRecognizer()
```

## 3. Wiederverwendung

- **Produkt:** `TextScanner.luecken` (Lückenregel samt Beweis), `ConflictResolver`, `Recognizer`, `Finding`,
  `FindingType`, `FindingType.IP`, `ConfidenceLevel`, `Pseudonymizer`/`Reidentifier` (Platzhalter, Rückübersetzung),
  `ProfilScanner` (unverändert, Vorrang ergibt sich aus 1.1), `Beschriftungen.typ(Finding, Map)`. Muster der
  handgeschriebenen Erkenner (`Ipv4Recognizer`, `UrlRecognizer`, `GeheimnisZeichen` als Vorlage für `ServerZeichen`).
  `Verbindungsregel` wird **nicht** aufgerufen (paketintern und versiegelt, OF-6).
- **Tests:** `TextScannerStandGeheimnis` (Vorlage der Kopie), `GeheimnisDifferenzTest`/`ProfilDifferenzTest` (Vorlage
  Differenztest), `ProfilStandSiegelTest.texte/NAMEN` (die 22 Mengen), `GeheimnisFehlalarmTest`/
  `GeheimnisPositivKorpusTest`/`ProfilFehlalarmTest` (Vorlage eingefrorener Prüfstand mit Siegel, `AKTIVE_KATEGORIEN`,
  Gegenproben), `GeheimnisGrenzlastTest` (Vorlage Grenzlast mit Formel), `SynthetischeGeheimnisse` (`P1`, `P3`,
  `korpusText`, Korpusleser), `GeheimnisKorpusWaechterTest.pruefeText` (E-Mail-Endungen, IPv4-Netze),
  `TestdatenSynthetischTest` (Ziffernketten; `:` ist dort kein Trenner, IPv6-Gruppen bilden keine Kette),
  `profil-a.txt`, `profil-b.txt`, `ProfilTestdaten`, `ProfilAnleitungTest` (lädt jeden ```` ```profil ````-Block der
  Anleitung), `KlartextFreiheitTest`, `ArchitekturRegelnTest`, `BeschriftungenTest`, wenn ausreichend groß (≥ 200
  Wörter, kein Wort mit internem Suffix) die `wortliste.txt` des Geheimnis-Prüfstands (nur lesend).

## 4. Neue Abhängigkeiten

Keine. Kein Build-Plugin, keine POM-Änderung. Produkt nur `java.lang` und `java.util` (Positivliste von
`ArchitekturRegelnTest`, die u. a. `java.net` ausschließt). Tests nutzen JDK-Klassen wie der Bestand.

## 5. Sicherheits- und Datenschutzaspekte

- **Offline:** kein `InetAddress`, kein `URI`/`URL`, keine Namensauflösung, kein Netzwerk-, Datei- oder Prozesszugriff
  (AK-50; `ArchitekturRegelnTest` unverändert grün; security prüft zusätzlich per Suche im Paket `server`).
- **Schutz geht nie zurück:** Lückenstufen (1.1) – Abdeckung neu = Abdeckung alt ∪ neue Kandidaten; kein bestehender
  Fund ändert sich (Differenztest über 22 Mengen, mit und ohne Profil).
- **Kein Klartext in Ausgaben:** Neue Klassen werfen nur `NullPointerException("text"/"type"/"finding")`, haben kein
  `toString()` mit Inhalt und keinen Zustand. `Finding.toString()` ist schon klartextfrei. Eine RuntimeException in
  einem Erkenner kapselt der `TextScanner` wie bisher klartextfrei (AK-45). Kein Logging, keine Konsole.
- **DoS:** linear, feste Schranken, kein regulärer Ausdruck im Produkt; Grenzlast mit 15 Eingaben (AK-49).
- **Fehlalarme sind ein Datenqualitätsrisiko**, kein Schutzrisiko: Ein Fehlalarm ersetzt zu viel, gibt aber nichts
  preis. Ein fehlender Fund gibt einen Namen preis; dafür gilt „Mensch entscheidet“ (Fundtabelle, manuelles Markieren).
  Bekannte Lücken stehen als G-1 bis G-17 im Javadoc und im Abschlussbericht.
- **Testdaten (D-16, OF-10):** 6.3.

## 6. Verbindliche Regeln für engineer und Prüfer

Die Regeln aus Kap. 6 der Pläne `geheimnisse-erkennung` und `profil-grundlage` gelten weiter: kein regulärer Ausdruck
im Produkt, Zeilen höchstens 120 Zeichen, keine `\uXXXX`-Escapes in neuen oder geänderten Zeilen (Sonderzeichen als
`(char) 0x…`), kein `System.out`/`System.err`, keine Mindestzahl gesenkt, kein Seed geändert, Testmeldungen ohne
Textinhalt (`assertTrue(a.equals(b), "<Fall-ID>")` statt `assertEquals` auf Texten; `assertEquals` auf Zahlen, Typen,
Quellen, `Finding`-Listen erlaubt). Ergänzungen:

### 6.1 Arbeitsregeln

- Dateien nur mit den Werkzeugen **Edit/Write** anlegen und ändern (keine Shell-Umleitung, kein `sed`, kein
  `Set-Content`).
- **Kein `mvn install`.** Während der Arbeit gezielte Läufe, z. B. `mvn -pl skillshield-core test -Dtest=<Klasse>`
  (der Kern hängt von keinem Modul ab); für ui-Tests `mvn -pl skillshield-ui -am test -Dtest=<Klasse>
  -Dsurefire.failIfNoSpecifiedTests=false`.
- Am Ende jedes Tasks einmal `mvn clean verify` im Wurzelverzeichnis. **Ein vollständiger Build dauert 15–30 Minuten**;
  Zeitlimit des Aufrufs entsprechend wählen (oder im Hintergrund laufen lassen und auf das Ende warten). Ein
  abgebrochener Build ist „nicht ausgeführt“, nicht grün.
- Der Bericht nennt die Zahl der Tests je Modul und die Laufzeit des Builds.

### 6.2 Testdaten und Wächter (D-16, AK-52, OF-10)

- Zentrale Testklasse `de.skillshield.core.SynthetischeServer` (Kern-Testbaum): FQDN-Bausteine (`kvbsp.local`,
  `dbsrv-ora01.kvbsp.local` usw.), IPv6-Bausteine nur aus `2001:db8::/32` und `fe80::/10`, Verweis auf `P1`/`P3` aus
  `SynthetischeGeheimnisse`. Keine Ziffernfolge ab neun Stellen (bestehender Wächter, unverändert).
- **Neuer Wächter `ServerKorpusWaechterTest`** (kein Eingriff in bestehende Wächter): prüft alle Dateien unter
  `src/test/resources/de/skillshield/core/server/` und alle Testklassen dieses Features (Namen beginnen mit `Server`,
  `Ipv6`, `Fqdn`, `Oracle`, `Odbc`, dazu `SynthetischeServer`). Verstoß: (a) eine IPv6-Form nach 1.7 außerhalb von
  `2001:db8::/32` und `fe80::/10` (erlaubt sind zusätzlich `::1` und `::`); (b) eine Namenskette, deren letztes Label
  ein internes Suffix ist und deren vorletztes Label weder `kvbsp`, `kv-beispiel`, `beispiel`, `example` noch höchstens
  drei Zeichen lang ist; (c) eine Namenskette mit letztem Label `de`, `com`, `org`, `net`, `eu`, `io`, `info`, deren
  vorletztes Label nicht `example` oder `kvbsp` ist; (d) die Regeln von `GeheimnisKorpusWaechterTest.pruefeText`
  (E-Mail-Endungen, IPv4-Netze). Meldung: Datei, Zeile, Art – nie der Wert. Selbsttests je Art. Lange Ketten (AK-7)
  und Generatordaten entstehen zur Laufzeit.
- **`kvbsp.de`** (AK-5 `wiki.kvbsp.de`) widerspricht wörtlich D-16; es bleibt als einziger Fall einer öffentlichen
  Endung mit erfundenem Namen erlaubt (P-8), weil der Fehlalarm-Prüfstand eine `.de`-Domäne braucht und `kvbsp` überall
  im Projekt der erfundene Kurzname ist. Es gibt keine Namensauflösung.
- Korpusdateien: UTF-8 ohne BOM, LF, `# Kategorie: …`, `\n`/`\t` als Zeichenpaare, Leser wie im Geheimnis-Prüfstand.
- Das Referenz-Ticket bleibt byte-gleich (AK-52, `ReferenzTicketTest` prüft es weiter).

### 6.3 Eingefroren

- Ab Abnahme T-1: `TextScannerStandServer` (Kopie), `ServerStand` (Quellenliste, Filter), `SynthetischeServer` (nur
  Ergänzungen), `ServerKorpusWaechterTest`, die gemessenen Ist-Werte in `ServerVorabMessungTest`.
- Ab Abnahme T-2: `server/negativkorpus.txt`, `ServerPositivKorpus`, beide Generatoren samt Seeds,
  `ServerGrenzlastEingaben` samt Formeln, die Prüflogik der Prüfstandtests, alle `SIEGEL_*`. Danach erlaubt: Kategorien
  in `AKTIVE_KATEGORIEN` freischalten, Ist-Zahlen eintragen. Ein Treffer im Negativkorpus ändert die Regel, nie den
  Korpus; ist das nicht vertretbar: anhalten, melden.
- Immer: alle eingefrorenen Kopien, Siegel, Generatoren und Seeds der Vorgänger – Ausnahmen nur nach 6.5 und 6.6.

### 6.4 Umstellregel für Bestandstests (AK-36)

Nur die in Kap. 8 genannten Umstellungen sind vorgesehen. Schlägt ein anderer bestehender Test an, prüft der engineer
mit `ServerDifferenzTest`, ob der einzige Unterschied **zusätzliche** Funde mit einer der sechs Quellen aus D-10 sind.

- Ja, und der Test vergleicht Fundlisten oder Siegel von `standard()` mit einem Stand vor diesem Feature: Die
  Scanfunktion des Tests wird mit `ServerStand.ohneServerFunde(…)` umhüllt; **Erwartungswerte und Siegel bleiben
  unverändert**. Kommentar `Umgestellt durch server-hosts-erkennung T-n: <Grund>`; der Bericht nennt den Test einzeln.
  Das ist keine Lockerung: Der Test prüft weiter exakt den alten Teil, die neuen Funde prüfen die neuen Tests
  (Eigenschaften (a), (b), (e) in 1.1 machen „standard() ohne neue Funde = alter Stand“ zur exakten Aussage).
- Ja, aber ein Profil-Fund ist entfallen, weil er ganz in einem neuen Fund liegt (AK-32): Die Erwartung wird gezielt
  geändert (alte und neue Erwartung im Kommentar) und einzeln berichtet.
- Jeder andere Unterschied ist ein Befund: anhalten, melden.

### 6.5 Siegel-Nachtrag `KernQuellenSiegelTest` (einzige Änderung eines Siegelwerts)

- T-3: neue Ausnahme `de/skillshield/core/recognizer/server/` (wie `profil/`), mit Selbsttest; neuer SHA-256 für
  `TextScanner.java`. T-4: erneut neuer SHA-256 für `TextScanner.java` (zweiter Eintrag in `standard()`, Javadoc).
- Jede Änderung trägt den Kommentar `Siegel-Nachtrag server-hosts-erkennung T-n: TextScanner – <Grund>` und steht im
  Abschnitt „Nachtrag“ dieses Plans. Kein anderer Siegelwert ändert sich; jede andere Abweichung ist ein Befund.
- Ab T-5 wird `TextScanner.java` nicht mehr angefasst.

### 6.6 `ProfilStandSiegelTest` und weitere eingefrorene Vergleiche

Die **Siegelwerte bleiben unverändert**. Die Tests, die `standard()` gegen das Siegel prüfen
(`bestandsmengen_…`, `pruefstandMengen_…`, `generatoren_…`, `mischmenge_…`, dazu `ProfilDifferenzTest` Zeile mit
`abweichungen(TextScanner.standard()::scan)` und `ProfilReferenzTicketTest` mit dem Siegel des Tickets), bekommen die
Scanfunktion `ServerStand.ohneServerFunde(TextScanner.standard()::scan)` – sobald sie anschlagen, sonst nicht. Damit
beweist das alte Siegel weiter, dass der Bestand bitgleich ist. Gleiches gilt für `GeheimnisDifferenzTest` (Regel 2
„jeder weitere Fund ist PASSWORT/TOKEN“): `neu` wird dort gefiltert verglichen.

`ServerStand.ohneServerFunde` entfernt genau die Funde mit Quelle `fqdn`, `jdbc-host`, `jdbc-dienst`, `odbc-host`,
`odbc-dienst`, `ipv6` (nicht nach Typ, sonst fielen Profil-Funde vom Typ `HOST` mit heraus). T-7 gleicht die
Literalliste mit den Produktkonstanten ab.

## 7. Messplan: alt gegen neu, Prüfstand, Abnahme

### 7.1 Vermutungen, die T-1 bestätigen muss

| Nr. | Vermutung (durch Lesen) | Folge bei Abweichung |
|-----|--------------------------|----------------------|
| V-1 | Referenz-Ticket mit `ALT`: genau die sieben Funde aus `ProfilGesamtnachweisTest.HEUTE`; die Verbindungszeile und `auf dbsrv-ora01.` sind frei (so schon in `ReferenzTicketTest` gemessen) | Verbindungszeile abgedeckt → **anhalten**, AK-51 ohne Bestandsänderung unerreichbar |
| V-2 | Profil B: elf Profil-Funde, darunter `HOST[553,564)` = `dbsrv-ora01` in der Verbindungszeile | Plan für AK-51.2 anpassen, melden |
| V-3 | `jdbc:oracle:thin:@//dbsrv-ora01:1521/ABRPROD` ist heute **kein** PFAD-Fund (`//host…` könnte als Pfad gelten) | AK-12-Fall mit `//` wird „Bestandsfund bleibt, Reststücke nach Lückenregel“; Hauptsitzung meldet vor T-5 |
| V-4 | `jdbc:oracle:thin:scott/<P3>@dbsrv-ora01:1521/ABRPROD` und die vier Kommandozeilen aus AK-14 liefern heute nur PASSWORT (kein PFAD über `scott/…`) | wie V-3 für AK-13/AK-14 |
| V-5 | ODBC-Zeilen aus AK-17/18/20 liefern heute nur PASSWORT; `db01\SQLEXPRESS` ist **kein** PFAD | wie V-3 für AK-18 |
| V-6 | Alle IPv6-Beispiele aus AK-23 bis AK-25 sind heute frei (auch `2001:db8::/32`, `fe80::1%eth0`); `::ffff:192.0.2.1` hat den IPv4-Fund über `192.0.2.1`; `http://[2001:db8::1]/x` ist ein URL-Fund | wie V-3 für AK-23/24; AK-26 anders → melden |
| V-7 | AK-10: URL, PFAD, PFAD, EMAIL, PFAD je über die ganze Zeichenfolge; AK-21: je ein URL-Fund | Erwartung = gemessener Fund (Bestand geht vor), melden |
| V-8 | AK-22/G-10: `sqlplus scott/<P3>@dbsrv-ora01.kvbsp.local:1521/ABRPROD` → EMAIL über `scott/<P3>@dbsrv-ora01.kvbsp.local`; `sqlplus scott/<P3>@orcl.kvbsp.local` → EMAIL über alles (gemessen in `GeheimnisVorabMessungTest`, G-6b) | gemessener Fund gilt, Test `bekannteGrenze…` |
| V-9 | AK-37: alle Fälle frei außer dem PFAD-Fund `/var/log/arvis/batch.log` | vorhandener Fund bleibt; melden |
| V-10 | OF-3: `x@dbsrv-ora01.kvbsp.local:1521/ABRPROD` → EMAIL bis `.local`; `\\srv.kvbsp.local\x` neben einem Profil-B-Wort → PFAD | Ist-Wert festhalten |
| V-11 | Platzhalternummern im Ticket nach dem Feature: `[[EMAIL_1]]`, `[[PFAD_2]]`, `[[IP_3]]`, `[[PFAD_4]]`, `[[PFAD_5]]`, `[[HOST_6]]`, `[[DBDIENST_7]]`, `[[PASSWORT_8]]`, `[[URL_9]]` (P-1) | Erwartung in T-5 nach Messung |
| V-12 | Die 15 Grenzlast-Eingaben (AK-49) laufen mit `ALT` jeweils unter 2 s | Basiswert im Bericht |

Allgemeine Regel (wie in den Vorgängern): Liegt bei einem Positivbeispiel heute ein Fund auf der Wertposition, wird
seine Erwartung „bestehender Fund unverändert, Reststücke nach Lückenregel“ und einzeln berichtet; trifft das alle
Beispiele eines AK, meldet die Hauptsitzung das dem Nutzer vor dem betreffenden Task. Liegt bei einem Negativbeispiel
heute ein Fund, bleibt er (Bestand geht vor).

### 7.2 Einfrieren und Differenztest

- **`TextScannerStandServer`** (T-1, Testbaum, Paket `de.skillshield.core.recognizer`): wörtliche Kopie von
  `TextScanner` (Stand T-1) ohne `standard()`, statt dessen `ALT` mit den zehn heutigen Erkennern in derselben
  Reihenfolge. Die zehn Erkenner ändern sich nicht (Kern-Siegel).
- **`ServerDifferenzTest`** (T-1, fortgeschrieben bis T-7) über die 22 Mengen aus `ProfilStandSiegelTest.NAMEN`, den
  Server-Negativ- und -Positivkorpus und die ersten 20 000 Texte jedes Server-Generators (ab T-2; vollständig in T-7):
  (1) jeder Fund von `ALT` steht feldgleich in `standard()`; (2) jeder weitere Fund hat eine der sechs Quellen mit dem
  passenden Typ und überlappt keinen Fund von `ALT`; (3) Abdeckung neu = alt ∪ Kandidaten der neuen Erkenner;
  (4) kein weiterer Fund hat die Quelle `zusammengelegt`. **Mit Profil A und B:** `ProfilScanner(standard(), P)` gegen
  „alt mit Profil“ = `ALT.luecken(text, P.detect(text), ALT.scan(text))`: jeder alte Profil-Fund ohne Überlappung mit
  einem neuen Fund bleibt feldgleich; jeder, der ganz in einem neuen Fund liegt, entfällt; jede Teilüberlappung wird
  einzeln gemeldet; jede alte Position bleibt geschützt (AK-29). Zahl der zusätzlichen Funde und der entfallenen
  Profil-Funde je Menge exakt festgehalten (T-1: alle 0); der Bericht nennt jeden einzeln (Menge, Index, Bereich, Typ,
  Quelle).

### 7.3 Prüfstand (T-2, vor jeder Erkennerlogik)

- **Negativkorpus (AK-37, AK-38):** `server/negativkorpus.txt`, mindestens 300 Ticket-Sätze, Kategorien (a) bis (i) je
  mindestens 20; enthält alle Fälle aus AK-4 bis AK-9, AK-15, AK-16, AK-19, AK-20, AK-25 (als Negativsätze, je mit
  Kategorie). Erwartung: 0 Funde mit einer der sechs Quellen.
- **Negativ-Generator (AK-39):** `ServerNegativGenerator`, fester Seed, 100 000 Sätze aus Wortliste, Dateinamen,
  `Wort.Wort`, Ketten mit 3 bis 6 Labels ohne internes Suffix, Versionen, Daten, Ticket-/Änderungsnummern, Uhrzeiten,
  Doppelpunktfolgen mit höchstens sieben Gruppen ohne `::`. Anzahlen je Kategorie im Bericht. Erwartung: 0.
- **Positivkorpus (AK-40):** `ServerPositivKorpus` (Java-Klasse wie `GeheimnisPositivKorpus`), mindestens 60 Fälle mit
  Fall-ID, Kategorie (`IPV6`, `FQDN`, `ORACLE`, `ODBC`), Text mit Markierung der erwarteten Bereiche, Typ, Konfidenz,
  Quelle. Enthält alle Positivbeispiele aus AK-1 bis AK-3, AK-6, AK-8, AK-11 bis AK-14, AK-17, AK-18, AK-23, AK-24,
  Satzzeichen-Grenzen, Groß-/Kleinschreibung, mehrere Funde je Zeile, Anführungszeichen, Zeilenumbruch.
- **Positiv-Generator (AK-41):** `ServerPositivGenerator`, fester Seed, drei Läufe zu je 100 000 (FQDN in Sätzen;
  Oracle-Ziele und ODBC-Paare mit zulässigen Werten; gültige IPv6) mit erwarteten Funden, dazu 100 000 D-9-verletzende
  IPv6-Folgen (Erwartung 0).
- **Grenzlast (AK-49):** `ServerGrenzlastEingaben` mit den 15 Eingaben aus AK-49 zu je 1 000 000 Zeichen und je einer
  aus den Regeln hergeleiteten **Formel** für die erwartete Fundzahl (Herleitung im Javadoc, qa prüft sie).
- **Gegenproben:** Die Prüfstandtests laufen gegen eine Scanfunktion `Function<String, List<Finding>>`; in T-2 belegen
  künstliche Funktionen (alles ist Fund; nichts ist Fund; falscher Bereich/Typ/Quelle), dass jeder Test anschlägt. Ab
  T-3 ist die Funktion `TextScanner.standard()::scan`; Kategorien werden je Task in `AKTIVE_KATEGORIEN` freigeschaltet.
- **Siegel** über Korpusinhalt und Generatorausgaben (`SIEGEL_*`).

### 7.4 Abnahme am Referenz-Ticket (AK-51, T-5)

`ServerReferenzTicketTest`: (1) ohne Profil: die sieben Funde von heute feldgleich plus genau `HOST` über
`dbsrv-ora01.kvbsp.local` (0,95, `jdbc-host`) und `DBDIENST` über `ABRPROD` (0,95, `jdbc-dienst`); die Zeile lautet
pseudonymisiert `Verbindung: jdbc:oracle:thin:@[[HOST_n]]:1521/[[DBDIENST_m]], Schema ABR_STAGE, Tabelle
T_EXPORT_QUEUE.` (Nummern nach Messung, V-11); `srv-fs02.kvbsp.local` und `wiki.kvbsp.local` ohne eigenen Platzhalter;
`SRV-APP07`, `dbsrv-ora01` im Satz, `svc_abr_export`, `KVBSP\tkrueger` frei; alle Wörter aus AK-51 Punkt 3 stehen;
Rückübersetzung zeichengleich. (2) Profil A: zehn Funde (sieben + zwei + `PROGRAMM`). (3) Profil B: die Funde aus (1)
plus zehn Profil-Funde (`HOST[553,564)` entfällt), zusammen 19; `SRV-APP07` und `dbsrv-ora01` im Satz behalten ihre
Profil-Funde mit anderen Platzhaltern als der FQDN (G-5).

## 8. Bestandstests, die sich ändern

### 8.1 Zwangsläufig

| Test | Task | Änderung |
|------|------|----------|
| `TextScannerTest.ak22_abgleichErkennerliste…` | T-3, T-4 | Liste + `Ipv6Recognizer` (Index 10), + `ServerRecognizer` (11) |
| `TextScannerKvnrTest.ak21_…` | T-3, T-4 | Zahl 10 → 11 → 12, Liste |
| `BsnrKlartextFreiheitTest.abgleich_…` | T-3, T-4 | Zahl 10 → 11 → 12 |
| `KernQuellenSiegelTest` | T-3, T-4 | Siegel-Nachtrag 6.5 |
| `ReferenzTicketTest` (`neu_genauEinNeuer…`, `neu_pseudonymisiert…`, `neu_alleFundeDesAltStands…`) | T-5 | Filter nach 6.4 (die Verbindungszeile wird jetzt Fund; Platzhalter `[[PASSWORT_6]]`/`[[URL_7]]` bleiben im gefilterten Stand gültig) |
| `ProfilStandSiegelTest` (vier Siegelvergleiche, sobald sie anschlagen; spätestens T-5 wegen Ticket) | T-3 bis T-5 | Filter nach 6.6, Siegelwerte unverändert |
| `ProfilReferenzTicketTest` | T-5 | Siegelvergleich gefiltert; Profil B: elf → zehn Profil-Funde (AK-32), Gesamtzahl nach Messung |
| `ProfilDifferenzTest` | T-5 (ggf. T-4) | Siegelzeile gefiltert; `ZUSAETZLICH_B` Referenz-Ticket 11 → 10, weitere Mengen nach Messung |
| `ProfilGesamtnachweisTest` (**ui**) | T-5 | `HEUTE` + zwei neue Funde; Profil A 8 → 10; Profil B 18 → 19, `PROFIL_FUNDE_B` ohne `HOST[553,564)` |

Nur ergänzt (keine geänderte Erwartung): `BeschriftungenTest` (zwei Zeilen), `KlartextFreiheitTest`.

### 8.2 Möglich, gemessen ab T-3 (V)

Durch Lesen enthalten `Server=`, `Database=`, `jdbc:oracle`, `sqlplus` oder `Initial Catalog`: `GeheimnisPositivKorpus`
(13 Stellen), `verbindung-stichprobe.txt` (52), `VerbindungTest`, `VerbindungVergleichT7Test`,
`VerbindungFehlalarmTest`, `GeheimnisRoundtripTest`, `GeheimnisMischGenerator`, `GeheimnisFehlalarmTest`,
`PasswortGrenzenTest`, `RoundtripKorpusTest`, `KlartextFreiheitTest`, `GeheimnisGrenzlastTest`. Davon vergleichen nach
Lesen nur Tests mit `standard()` und voller Fundliste/Siegel anschlagbar; `GeheimnisGrenzlastTest` zählt nach Typ
(PASSWORT/TOKEN) und bleibt (V), Erkennertests ohne Scanner bleiben. Kandidaten für die Umstellregel 6.4:
`GeheimnisDifferenzTest`, `GeheimnisPositivKorpusTest`, `GeheimnisRoundtripTest`, `VerbindungVergleichT7Test`,
`RoundtripKorpusTest`, `GrenzlastTest`, die KV-Differenztests (nur falls Zufallstexte treffen). Erwartet bleiben
unverändert: `RoundtripFuzzTest` (Indizes 4 bis 7, Schutzgarantie über `recognizers()`), `ProfilScannerTest`
(Erkennerliste dynamisch aus `standard()` (V)), alle Tests in `io` und `app`. T-1 liefert die vollständige Liste durch
Lesen; jede tatsächliche Umstellung nennt der Bericht des jeweiligen Tasks.

## 9. Tasks

Nach jedem Task ist `mvn clean verify` im Wurzelverzeichnis grün (6.1). Jeder Task durchläuft engineer → reviewer +
security → qa. Allgemeine Prüfhinweise für alle Tasks: kein regulärer Ausdruck im Produkt, keine Zeile über 120
Zeichen, kein Klartext in Meldungen, Umstellungen nur nach 6.4 bis 6.6, eingefrorene Dateien per git diff unverändert.

### T-1: Messung des heutigen Stands, Einfrieren (keine Produktänderung)

- **Ziel:** Stand vor dem Feature messbar machen; V-1 bis V-12 durch Messung ersetzen; Testdaten-Regeln durchsetzen.
- **Dateien (Kern-Testbaum):** `recognizer/TextScannerStandServer.java`, `ServerStand.java`, `SynthetischeServer.java`,
  `ServerKorpusWaechterTest.java`, `ServerVorabMessungTest.java`, `ServerDifferenzTest.java`.
- **Inhalt:** 7.1, 7.2 (T-1-Stand: volle Gleichheit `standard()` = `ALT`, mit Profil A/B gleich „alt mit Profil“).
  `ServerVorabMessungTest` misst mit `ALT` und mit `ProfilScanner` (A, B) und hält als Ist-Tabelle fest (Typ, Bereich,
  Konfidenz, Quelle): Referenz-Ticket; `<FQDN>` im Satz; alle Beispiele aus AK-10 bis AK-26 und AK-37; OF-3-Fälle;
  die 15 Grenzlast-Eingaben (Laufzeit). Durch Lesen: Liste der Bestandstests nach 8.2 (OF-9) im Bericht.
- **AK:** AK-28/AK-29 (Grundlage), AK-36 (Liste), AK-51 (Messung), AK-52; Vorbereitung AK-10, AK-21, AK-22, AK-26,
  AK-27, AK-37.
- **Tests:** die neuen Tests; Selbsttests des Wächters je Art; Gegenprobe des Differenztests (künstlicher Erkenner mit
  Fund außerhalb → gezählt; mit Fund im Bestand → Verstoß); alle bestehenden Tests unverändert grün.
- **Prüfhinweise:** reviewer: Kopie zeichengleich mit `TextScanner` außer `standard()`/`ALT` (Diff). security: keine
  Produktdatei geändert; Wächter meldet keinen Wert. qa: jede Vermutung V-1 bis V-12 mit Ist-Wert bestätigt oder als
  Abweichung gemeldet und die gegriffene Regel aus 7.1 genannt; bei V-1-Abweichung anhalten.

### T-2: Prüfstand Fehlalarm und Treffer, eingefroren (keine Produktänderung)

- **Dateien (Kern-Testbaum):** `server/negativkorpus.txt`, `ServerPruefstand.java` (Korpusleser, Scanfunktion,
  `AKTIVE_KATEGORIEN`), `ServerPositivKorpus.java`, `ServerNegativGenerator.java`, `ServerPositivGenerator.java`,
  `ServerGrenzlastEingaben.java`, `ServerFehlalarmTest.java`, `ServerPositivKorpusTest.java`,
  `ServerGeneratorTest.java`; ggf. `server/wortliste.txt` (nur wenn die Geheimnis-Wortliste nicht passt).
- **Inhalt:** 7.3. Tests gegen den echten Scanner sind vorbereitet und über leere `AKTIVE_KATEGORIEN` abgeschaltet.
- **AK:** AK-37 (Fälle im Korpus), AK-38, AK-39, AK-40, AK-41, AK-49 (Eingaben und Formeln), AK-52.
- **Tests:** Gegenproben je Prüfstandtest; Mindestzahlen (300 / 20 je Kategorie / 60 / 100 000); Siegel.
- **Prüfhinweise:** qa: Zahlen je Kategorie, Siegel, Formeln nachvollziehbar; security: Wächter grün, keine Echtnamen,
  IPv6 nur aus den Dokumentationsnetzen; reviewer: jede Kategorie aus AK-38 (a) bis (i) belegt.

### T-3: Einordnung im Scan (Lückenstufen) und IPv6

- **Dateien:** `core/…/recognizer/server/{package-info, ServerTypen, ServerZeichen, Ipv6Recognizer}.java`,
  `core/…/recognizer/TextScanner.java` (1.1, `standard()` Index 10, Javadoc mit Beweis (a)–(e)); Tests
  `Ipv6RecognizerTest`, `Ipv6GrenzenTest`, `TextScannerServerStufenTest` (mit künstlichen Erkennern: HOST-Kandidat über
  PASSWORT → PASSWORT feldgleich; IPv6-Kandidat in URL/neben IPv4/KV-Fund → Bestand feldgleich; IPv6 und HOST
  überlappend → IPv6 bleibt, HOST zugeschnitten (G-15); ohne neue Kandidaten objektgleiche Liste; Reihenfolge der
  Erkenner gleichgültig), `ServerGrenzlastTest` (IPv6-Eingaben), Ergänzung `KlartextFreiheitTest`,
  `ServerDifferenzTest` (IPv6-Zahlen), Freischaltung `IPV6`; Umstellungen 8.1 (Erkennerliste, Siegel-Nachtrag 6.5) und
  nach Bedarf 6.6.
- **AK:** AK-23 bis AK-27, AK-28 (IPv6-Teil), AK-38 bis AK-41 (IPv6), AK-44 (IPv6), AK-45, AK-46 (IPv6), AK-48 (IPv6),
  AK-49 (IPv6-Eingaben), AK-50, AK-53 (G-8, G-9, G-15).
- **Prüfhinweise:** reviewer: Ablauf für bisherige Kandidaten unverändert (Diff von `scan` zeigt nur die neuen Zweige
  und Stufen); security: kein `java.net`, Siegel-Nachtrag genau eine Datei plus Ausnahme; qa: Differenztest ohne
  Verstoß, zusätzliche Funde nur Quelle `ipv6`, jeder einzeln im Bericht.

### T-4: FQDN im freien Text und Beschriftungen

- **Dateien:** `core/…/server/{ServerRecognizer, FqdnRegel}.java` (zunächst nur FQDN), `TextScanner.standard()` Index 11
  und Javadoc (Siegel-Nachtrag 6.5), `ui/…/logik/Beschriftungen.java`; Tests `FqdnRegelTest`, `FqdnGrenzenTest`,
  `ServerProfilTest` (AK-30, AK-31 FQDN-Teil, AK-33 FQDN-Teil, AK-34, G-5), `BeschriftungenTest` (zwei Einträge,
  `bekannteGrenze_g11…`), `ServerGrenzlastTest` (FQDN-Eingaben), `ServerDifferenzTest` (mit Profil A/B), Freischaltung
  `FQDN`, Erkennerlisten-Umstellungen.
- **AK:** AK-1 bis AK-10, AK-28, AK-29 (FQDN), AK-30, AK-31 (Teil), AK-33 (Teil), AK-34, AK-37, AK-38 bis AK-41 (FQDN),
  AK-42 (FQDN), AK-46, AK-47, AK-48 (FQDN), AK-49 (FQDN), AK-53 (G-1, G-2, G-3, G-4 FQDN-Teil, G-5, G-11, G-12).
- **Prüfhinweise:** qa: Negativkorpus und -Generator 0 FQDN-Funde mit Zahlen je Kategorie; Positivkorpus FQDN 100 %;
  alle ui-Tests grün; security: Beschriftung über vorhandenen Renderer (HTML aus); reviewer: keine weitere ui-Änderung.

### T-5: Oracle-Verbindungsziel, Wert-Test, Referenz-Ticket, Vorrang vor Profil

- **Dateien:** `core/…/server/{OracleRegel, ServerWerttest}.java`, `ServerRecognizer` (Vorrang Oracle > FQDN); Tests
  `OracleRegelTest`, `OracleGrenzenTest` (G-6, G-10, G-17), `ServerWerttestTest`, `OracleAnkerAbgleichTest` (OF-6: für
  jeden Anker, mit und ohne Optionen, groß und klein, findet `PasswortRecognizer` das Passwort und `ServerRecognizer`
  Host und Dienst in derselben Zeile), `ServerReferenzTicketTest` (7.4), `ServerProfilTest` (AK-31 jdbc, AK-32, AK-33),
  `ServerGrenzlastTest` (Oracle-Eingaben), `ServerDifferenzTest`, Freischaltung `ORACLE`; Umstellungen 8.1
  (`ReferenzTicketTest`, `ProfilStandSiegelTest`, `ProfilReferenzTicketTest`, `ProfilDifferenzTest`,
  `ProfilGesamtnachweisTest`).
- **AK:** AK-11 bis AK-16, AK-21, AK-22, AK-28, AK-29, AK-31, AK-32, AK-33, AK-35 (Oracle-Teil), AK-36, AK-38 bis AK-41
  (Oracle), AK-42, AK-49 (Oracle), AK-51, AK-53 (G-6, G-10, G-14 Dienst, G-17).
- **Prüfhinweise:** qa: Referenz-Ticket genau zwei neue Funde, Profil B genau ein Profil-Fund weniger; jede
  Umstellung einzeln mit alter/neuer Erwartung; security: Passwort steht in keiner Meldung, PASSWORT-Funde feldgleich;
  reviewer: `Verbindungsregel` byte-gleich (Kern-Siegel).

### T-6: ODBC/ADO-Zeichenfolge

- **Dateien:** `core/…/server/OdbcRegel.java`, `ServerWerttest` (Dienst-Standardnamen vollständig), `ServerRecognizer`
  (Vorrang Oracle > ODBC > FQDN, Eigenschaftstest „überlappungsfrei“); Tests `OdbcRegelTest`, `OdbcGrenzenTest` (G-4,
  G-7, G-13, G-14, G-16), `ServerGrenzlastTest` (ODBC-Eingaben), `ServerDifferenzTest`, Freischaltung `ODBC`.
- **AK:** AK-17 bis AK-20, AK-28, AK-35, AK-38 bis AK-41 (ODBC), AK-42, AK-49 (ODBC), AK-53 (G-4, G-7, G-13, G-14, G-16).
- **Prüfhinweise:** qa: AK-19 Zeilenumbruch-Fall, AK-20 vollständig; security: Werte nur bis `;`/Zeilenende, keine
  Meldung mit Wert; reviewer: Rückwärtslesen höchstens 32 Zeichen.

### T-7: Gesamtnachweis, Grenzlast vollständig, Anleitung

- **Dateien:** Tests `ServerGrenzlastTest` (alle 15 Eingaben: Scan, Pseudonymisierung, Rückübersetzung je < 2 s,
  exakte Fundzahl, Schutzgarantie), `ServerGesamtTest` (AK-46 Text mit je einem Fund jeder Art; AK-43 Roundtrip über
  Positivkorpus und Ticket; AK-44 abgewählte Funde bleiben Klartext; AK-48 Determinismus, leerer Text, Leerraum,
  `null`, Emoji vor/hinter FQDN, IPv6, Dienstname; AK-42 Konsistenz und Strukturerhaltung), `ServerDifferenzTest`
  (Endzahlen, Generatoren vollständig, Mischmenge), `ServerStand`-Abgleich der Quellen mit den Produktkonstanten,
  `KlartextFreiheitTest`; `docs/betrieb/profil-anleitung.md` (Abschnitt „Fest eingebaut und Profil“ mit erfundenem
  ```` ```profil ````-Beispiel, Verweis auf G-2, G-3; `ProfilAnleitungTest` lädt es unverändert mit).
- **AK:** AK-28, AK-29 (Endstand), AK-36 (Bericht), AK-42 bis AK-46, AK-48 bis AK-50, AK-53 (Vollständigkeit), AK-54.
- **Prüfhinweise:** qa: Grenze→Test-Tabelle (Kap. 10) vollständig, jede G-n mit Test `bekannteGrenze…`; Laufzeiten
  im Bericht; jeder zusätzliche Fund in Bestandsmengen einzeln; security: offline-Suche (`InetAddress`, `java.net`,
  `URI`, `Files`) im Paket `server` leer; reviewer: Javadoc nennt D-4 bis D-12 und jede Grenze.

### Zuordnung AK → Task

| AK | Task | AK | Task | AK | Task |
|----|------|----|------|----|------|
| 1–9 | T-4 | 23–25 | T-3 | 41 | T-2, T-3–T-6 |
| 10 | T-1, T-4 | 26, 27 | T-1, T-3 | 42 | T-4–T-7 |
| 11–16 | T-5 | 28 | T-1, T-3–T-7 | 43, 44 | T-7 (IPv6-Teil von 44 in T-3) |
| 17–20 | T-6 | 29 | T-1, T-4, T-5, T-7 | 45 | T-3–T-7 |
| 21, 22 | T-1, T-5 | 30 | T-4 | 46 | T-3, T-4, T-7 |
| | | 31 | T-4, T-5 | 47 | T-4 |
| | | 32 | T-5 | 48 | T-3, T-4, T-7 |
| | | 33 | T-4, T-5 | 49 | T-1, T-2, T-3–T-7 |
| | | 34 | T-4 | 50 | T-3, T-7 |
| | | 35 | T-5, T-6 | 51 | T-1, T-5 |
| | | 36 | T-1, T-3–T-7 | 52 | T-1, T-2 |
| | | 37 | T-1, T-2, T-4 | 53 | T-3–T-7 |
| | | 38–40 | T-2, T-3–T-6 | 54 | T-7 |

## 10. Grenze → Test

| Grenze | Test (`bekannteGrenze…`) | Task |
|--------|--------------------------|------|
| G-1 Server in URL/UNC/Pfad/E-Mail, `jdbc:postgresql://` | `FqdnGrenzenTest`, `OracleGrenzenTest` | T-4, T-5 |
| G-2 Zwei-Label-Namen frei nicht; in Verbindung schon | `FqdnGrenzenTest`, `OdbcGrenzenTest` | T-4, T-6 |
| G-3 weitere Suffixe, `srv-app07.kvbsp.de` mit Profil B | `FqdnGrenzenTest` | T-4 |
| G-4 ohne zweites Paar, Kurzname ohne Suffix | `OdbcGrenzenTest`, `FqdnGrenzenTest` | T-4, T-6 |
| G-5 Kurzname und FQDN verschiedene Platzhalter | `ServerProfilTest` | T-4 |
| G-6 Oracle ohne Port, TNS-Alias | `OracleGrenzenTest` | T-5 |
| G-7 Instanz, Port, andere Schlüssel | `OdbcGrenzenTest` | T-6 |
| G-8 IPv6-Lücken und `ab1::cd2` | `Ipv6GrenzenTest` | T-3 |
| G-9 Zone, eingebettete IPv4, Literal, `ip6.arpa` | `Ipv6GrenzenTest` | T-3 |
| G-10 Oracle-Form mit Punkt bleibt EMAIL | `OracleGrenzenTest` | T-5 |
| G-11 Anzeigename `HOST` ohne Wirkung | `BeschriftungenTest` (ui) | T-4 |
| G-12 nur ASCII | `FqdnGrenzenTest`, `OracleGrenzenTest`, `OdbcGrenzenTest` | T-4–T-6 |
| G-13 Wert an zweiter Stelle bleibt | `OdbcGrenzenTest` | T-6 |
| G-14 Standardnamen, Platzhalter | `ServerWerttestTest`, `OdbcGrenzenTest` | T-5, T-6 |
| G-15 (neu) IPv6 und Hostname überlappen: HOST nur außerhalb | `TextScannerServerStufenTest` | T-3 |
| G-16 (neu) ODBC-Wert in `{…}` mit `;` darin wird am `;` geteilt | `OdbcGrenzenTest` | T-6 |
| G-17 (neu) Oracle-TNS-Deskriptor `@(DESCRIPTION=…)` nicht erfasst | `OracleGrenzenTest` | T-5 |

**Endstand (T-7):** Die Tabelle ist vollständig; jede Grenze hat mindestens einen Test `bekannteGrenze_gN_…`.
Ergänzungen und Präzisierungen gegenüber der Tabelle oben (Zuordnung nach dem tatsächlichen Stand; der Test
`ServerGesamtTest.grenzeZuTest_jedeGrenzeG1BisG18HatEinenTestBekannteGrenze` prüft das mechanisch):

| Grenze | Test (`bekannteGrenze…`) | Task |
|--------|--------------------------|------|
| G-3 weitere Suffixe, `srv-app07.kvbsp.de` mit Profil B | `FqdnGrenzenTest`, `ServerProfilTest` | T-4 |
| G-13a Bindestrich direkt hinter dem Suffix, `…local...x` | `FqdnGrenzenTest` | T-4, T-7 |
| G-14 Standardnamen, Platzhalter | `ServerWerttestTest`, `OdbcGrenzenTest`, `OracleGrenzenTest` | T-5, T-6 |
| G-16a Dienst/Host am Zeilenende vor `"` oder `,`, Werte in Anführungszeichen, Leerzeichen vor dem Port | `OdbcGrenzenTest` | T-6, T-7 |
| G-16b `Data Source=host/dienst` ohne Port | `OdbcGrenzenTest` | T-6, T-7 |
| G-18 Passwort in Anführungszeichen mit `@` oder `/` | `OracleGrenzenTest` | T-5 |

## 11. Antworten auf die offenen Punkte

### An den architect

- **OF-1 Vorabmessung:** T-1, Liste V-1 bis V-12 mit Regeln bei Abweichung (7.1).
- **OF-2 Einordnung:** Zwei weitere Lückenstufen im `TextScanner` (1.1): Standard → Geheimnisse → IPv6 → Server, und
  durch den unveränderten `ProfilScanner` danach Profil. IPv6 wird über **Typ `IP` und Quelle `ipv6`** eingeordnet,
  HOST/DBDIENST über den Typ. `ProfilScanner`, `ConflictResolver`, Profil-Paket bleiben unverändert. Nachweis:
  Differenztest gegen eingefrorene Kopie, alte Siegelwerte bleiben (gefiltert) gültig, Kern-Siegel mit Nachtrag nur für
  `TextScanner.java`.
- **OF-3 Teilüberlappung:** Lückenregel, Reststücke ungekürzt; Fälle in `ServerVorabMessungTest` (T-1) und je Task im
  Differenztest gezählt und berichtet.
- **OF-4 Linearität:** 1.10; Belege im Javadoc, 15 Grenzlast-Eingaben.
- **OF-5 Zeichenklassen:** 1.9 (ASCII im Fund, Unicode-Wortzeichen samt kombinierender Zeichen an den Grenzen, ASCII-
  Vergleich ohne `Locale`, Codepoints).
- **OF-6 Verbindungsregel:** nicht wiederverwendet (paketintern, versiegelt). Eigene Ankerliste in `OracleRegel` mit
  Verweis im Javadoc; `OracleAnkerAbgleichTest` belegt das gleiche Verhalten beider Regeln an denselben Zeilen.
- **OF-7 Platzhalter über Herkunft:** bestätigt (Typ + Wert), mit globalem Zähler (P-1).
- **OF-8 Oberfläche:** bestätigt, nur zwei Einträge in `Beschriftungen` (1.11).
- **OF-9 Bestandstests:** Kap. 8; vollständige Liste durch Lesen in T-1, tatsächliche Umstellungen je Task berichtet.
- **OF-10 Wächter:** Der Ziffernketten-Wächter prüft keine IPv6 (`:` ist kein Trenner) und wird nicht geändert. Neuer
  `ServerKorpusWaechterTest` (6.2) für IPv6-Netze und Hostnamen-Endungen.

### An den Nutzer (Bestätigung mit der Freigabe)

- **OF-F1 Hostnamen nach Kontextwort:** bei der Entscheidung bleiben (ohne Profil nicht). Der Plan baut nichts dafür.
- **OF-F2 Oracle-Form mit Punkt und URLs nicht zerlegen:** bestätigt; Schutz bleibt, Struktur geht dort verloren
  (G-1, G-10). Der Dienstname hinter dem E-Mail-Fund wird zusätzlich ersetzt, wenn er außerhalb liegt (AK-22, gemessen).
- **OF-F3 Suffixliste fest:** bestätigt; Konstante im Code.
- **OF-F4 IPv6 als Typ `IP`:** bestätigt; technisch über die Quelle `ipv6` vom IPv4-Bestand getrennt (1.1).

## 12. Abweichungen von der Anforderung, Präzisierungen, neue Grenzen

- **Abweichung von AK-50 („Änderungen nur in core und in `Beschriftungen` samt Test“):** Zusätzlich ändern sich
  Bestandstests – im Kern die in Kap. 8 genannten und in der Oberfläche **`ProfilGesamtnachweisTest`** (Testcode, kein
  Produktcode). Grund: Diese Tests halten die Fundliste des Referenz-Tickets fest, die sich laut AK-51 ändern muss. Im
  Produktcode von `ui` ändert sich nur `Beschriftungen`, in `app` nichts.
- **Abweichung von D-11/D-15 im Wortlaut „TextScanner-Ablauf unverändert“:** Der Ablauf für alle bisherigen Kandidaten
  ist unverändert; neu sind zwei Stufen dahinter (1.1). Dafür Siegel-Nachtrag 6.5.
- **P-1 Platzhalternummern:** Der Zähler gilt über alle Typen. AK-11, AK-17, AK-42, AK-51 schreiben `[[DBDIENST_1]]`
  neben `[[HOST_1]]`; richtig ist z. B. `jdbc:oracle:thin:@[[HOST_1]]:1521/[[DBDIENST_2]]` bzw. im Ticket
  `[[HOST_6]]`/`[[DBDIENST_7]]` (V-11). AK-42 „dieselbe Zeichenfolge als HOST und DBDIENST“: zwei verschiedene Nummern.
- **P-2 IPv6:** verkürzte Form höchstens sieben Gruppen; ein Lauf, dem `.` + Ziffer folgt, ist kein Fund (setzt
  AK-26 um).
- **P-3 ODBC:** Schlüssel ist das Ende des Namenslaufs vor `=` (Text davor wie `Verbindung: ` stört nicht); Werte mit
  `jdbc:` oder `://` wertet die ODBC-Regel nicht aus.
- **P-4 Oracle:** `Benutzer@` ohne Passwort zählt wie `Benutzer/Passwort@` (mehr Schutz, Port bleibt Pflicht); nach
  einem Wort-Anker ist ein `@` ohne Benutzer ein Skriptaufruf und kein Ziel.
- **P-5** `Data Source=host:port/dienst` (AK-18) liefert Quellen `odbc-host`/`odbc-dienst`, 0,90.
- **P-6** Kombinierende Zeichen zählen an den Grenzen als Buchstaben.
- **P-7** Vorrang im Erkenner Oracle > ODBC > FQDN; der schwächere, überlappende Kandidat entfällt.
- **P-8** `kvbsp.de` als einzige öffentliche Endung mit erfundenem Namen in Testdaten (AK-5 gegen D-16).
- **Neue Grenzen:** G-15, G-16, G-17 (Kap. 10).

## 13. Risiken

- **R-1 Bestand überdeckt Positivbeispiele** (`@//host…` als Pfad, `db01\SQLEXPRESS` als Pfad; V-3 bis V-5): wird in
  T-1 gemessen; Folge ist dann ein schwächeres Ergebnis an dieser Stelle (Schutz bleibt), gemeldet vor dem Task.
- **R-2 Umfang der Umstellungen** (Kap. 8.2): Zufallstexte der Bestandsmengen können FQDN- oder IPv6-Formen enthalten.
  Die Umstellregel 6.4 hält das mechanisch und ohne Lockerung; die Zahl steht je Task im Bericht.
- **R-3 Laufzeit der Differenz- und Siegeltests** über 22 Mengen mit Profil A/B: wie bei `ProfilDifferenzTest`; die
  Zeit steht im Bericht, keine Menge wird gekürzt.
- **R-4 Fehlalarme der ODBC-Regel in Code-Zeilen** (`a=1; b=2;` mit Namen `host`): durch Schlüsselliste und Wert-Test
  eng; der Negativkorpus (Kategorie h) misst es.

## 14. Abweichungen von Plan.md

Keine. Plan.md Kap. 6 nennt „Server/FQDN“ als allgemeinen Erkenner; der Nachtrag vom 24.11.2026 legt fest, dass
Namenskonventionen konfigurierbar sind. Beides ist umgesetzt: FQDN mit internem Suffix fest, Kurznamen über das Profil.
Modulrichtung (Kap. 5) unverändert.

## 15. Zur Freigabe durch den Nutzer

1. **Kleine Änderung am Herzstück `TextScanner`** (zwei zusätzliche Lückenstufen, zwei neue Erkenner in der
   Standardliste) mit dokumentiertem Nachtrag im Kern-Siegel für genau diese Datei. Alle anderen Kerndateien bleiben
   nachweislich byte-gleich. **Empfehlung: ja.**
2. **Alte Siegel bleiben gültig, alte Tests werden gefiltert:** Eingefrorene Vergleiche prüfen künftig „Standard-Scan
   ohne die neuen Funde“ gegen die alten, unveränderten Siegelwerte. Wo das Feature einen Profil-Fund ersetzt
   (`dbsrv-ora01` in der Verbindungszeile), wird die Erwartung ausdrücklich geändert. Betroffen ist auch ein Test der
   Oberfläche (`ProfilGesamtnachweisTest`, nur Testcode). **Empfehlung: ja.**
3. **Platzhalternummern:** In der Anforderung steht mehrfach `[[DBDIENST_1]]` neben `[[HOST_1]]`; das Programm zählt
   über alle Typen, also `[[HOST_1]]` und `[[DBDIENST_2]]`. Das ist heutiges Verhalten und wird nicht geändert.
   **Empfehlung: so lassen.**
4. **Zusätzlicher Schutz ohne Rückfrage entschieden:** Oracle-Ziel auch bei `Benutzer@host:port/dienst` ohne Passwort
   (P-4). Fehlalarmärmer entschieden: eingebettete IPv4 in IPv6 und höchstens sieben Gruppen in der Kurzform (P-2).
5. **Testdaten:** `wiki.kvbsp.de` aus AK-5 wird als einzige `.de`-Domäne zugelassen (P-8). **Empfehlung: ja.**
6. Keine neue Bibliothek, kein Build-Plugin, kein Netzwerkzugriff – keine Freigabe dafür nötig.

## Freigabe durch den Nutzer (01.12.2026)

Anforderung und Plan sind „wie empfohlen“ freigegeben. Damit gelten alle Empfehlungen aus diesem Plan: die Änderung an
`TextScanner` mit Siegel-Nachtrag, die Filterung der alten Siegel-Tests, die Platzhalternummern wie heute (P-1),
das Oracle-Ziel ohne Passwort (P-4) und `wiki.kvbsp.de` als einzige `.de`-Domäne in den Testdaten (P-8).

## Nachtrag der Hauptsitzung zu T-1 (02.12.2026)

1. **Abgenommen im 2. Durchlauf** (reviewer, security, qa PASS). V-1 bis V-12 sind durch Messung bestätigt, keine
   Umplanung. Die Verbindungszeile des Referenz-Tickets ist heute frei. Mit Profil A gibt es in keinem Fall einen
   Profil-Fund; mit Profil B ist `dbsrv-ora01` HOST (profil-praefix), `.kvbsp.local` bleibt frei.
2. **Wächter `ServerKorpusWaechterTest`:** Er prüft Namensketten erst ab drei Labels und nur innerhalb einer Zeile
   (sonst wären Pflicht-Negativbeispiele wie `appsettings.local` nicht anlegbar). Von der Hauptsitzung angenommen.
   Neue Korpus- und Testdateien ab T-2 werden deshalb bei reviewer/security zusätzlich von Hand auf Namen mit zwei
   Labels und zur Laufzeit zusammengesetzte Werte geprüft.
3. **Für T-2 mitzuerledigen (security, niedrig):** in `ServerKorpusWaechterTest` Z. 379 die zusammengesetzte
   Domäne „praxis“ + „.de“ durch einen eindeutig erfundenen Namen ersetzen; Z. 414 die Mailadresse mit
   `praxis-beispiel.de` auf eine reservierte Endung (`.example`) umstellen. Die Selbsttests müssen weiter anschlagen.
4. **Bestandsbefund (kein Teil dieses Features):** `1.2.3.4.5` ist heute ein IP-Fund (ipv4, 0,85) über alle neun
   Zeichen, also ein Fehlalarm auf Versionsnummern. Wird nur auf Wunsch des Nutzers als eigener Fix angegangen.

## Nachtrag der Hauptsitzung zu T-2 (02.12.2026)

1. **Abgenommen im 3. Durchlauf** (reviewer, security, qa PASS). Negativkorpus 386 Sätze (Siegel 732829ab),
   Positivkorpus 122 Fälle mit 181 Funden (Siegel 1d0c42e1), Generatoren je 100 000, 15 Grenzlast-Eingaben.
   Die Prüfung gegen `standard()` ist über `AKTIVE_KATEGORIEN` (leer) abgeschaltet und wird je Task freigeschaltet.
2. **Für T-3 verbindlich:** die Erweiterung von `ServerDifferenzTest` nach Kap. 7.2 (Negativkorpus, Positivkorpus,
   Grenzfälle, die ersten 20 000 Texte jedes Generators). In T-2 bewusst verschoben.
3. **Für T-7:** ein Test, dass `AKTIVE_KATEGORIEN` am Ende alle vier Kategorien enthält.
4. **Formeln:** G14 (2n − 1) setzt die Weitersuche hinter dem Anker voraus (Kap. 1.4); T-5 muss das so umsetzen.
5. **Testdaten:** ODBC-Rahmen `cs: "` statt `cs = "` (Plan 1.5 bleibt). Einzige `.de`-Domäne in den Korpora ist
   `wiki.kvbsp.de`. Ausnahme: `musterfirma-xyz` + `.de`, zur Laufzeit zusammengesetzt, im Selbsttest von
   `ServerKorpusWaechterTest` (zeigt, dass Namen mit zwei Labels nicht geprüft werden); von der Hauptsitzung
   angenommen und dem Nutzer gemeldet.
6. **Regelverstoß:** Der engineer hat in Durchlauf 2 einmal `sed -i` auf zwei Testdateien benutzt (selbst gemeldet).
   reviewer und security haben beide Dateien vollständig gelesen und keine unbeabsichtigte Ersetzung gefunden.

## Nachtrag der Hauptsitzung zu T-3 (03.12.2026)

1. **Präzisierung von D-9 Nr. 3 und Kap. 1.7 (IPv6 und einzelner Doppelpunkt).** security meldete in T-3 (mittel),
   dass eine IPv6 mit einem einzelnen `:` direkt dahinter oder davor nicht erkannt wird, z. B. in Ping-Ausgaben
   (`Antwort von 2001:db8::1: Zeit<1ms`, `64 bytes from 2001:db8::1: icmp_seq=1`) und in `Schlüssel:Wert`-Zeilen
   (`IPv6:fe80::1`, `Adresse:2001:db8::1`). Entscheidung der Hauptsitzung (Leitlinie „möglichst viel schützen“, solange
   die Fehlalarm-Bedingungen von D-9 unverändert bleiben):
   - (a) Endet ein Hex/Doppelpunkt-Lauf auf genau ein `:` (nicht `::`) und folgt danach Leerraum, ein Satzzeichen
     oder das Textende, wird dieses eine `:` abgeschnitten und der Rest nach D-9 geprüft. Der Fund endet vor dem `:`.
   - (b) Beginnt ein Lauf im Wort, weil davor ein Wort steht, das unmittelbar mit einem einzelnen `:` endet
     (`IPv6:fe80::1`, `Adresse:2001:db8::1`), wird der Teil hinter diesem `:` als eigener Lauf nach D-9 geprüft.
     Der Fund beginnt hinter dem `:`; das Wort davor bleibt stehen.
   - Unverändert gelten: `::` oder acht Gruppen, Mindestzahl Hexziffern, Pflicht-Dezimalziffer in der Kurzform, keine
     Ziffer/kein Buchstabe direkt an der Fundgrenze außer dem abgeschnittenen `:`. `:2001:db8::1` ohne Wort davor
     (AK-25) bleibt beim bisherigen Ergebnis, sofern (a)/(b) es nicht ausdrücklich erfassen; der engineer weist das
     Ergebnis im Test aus.
   - Nachweis: neue Positivfälle für beide Formen in eigenen Tests (eingefrorener Positivkorpus bleibt unverändert);
     Negativkorpus und Negativ-Generator weiter 0 Funde (u. a. `Port:8080`, `12:30:45`, `std::string`, MAC-Adressen,
     Uhrzeiten), Differenztest weiter 0 entfallene Funde. Anforderung G-8 wird entsprechend nachgezogen.
2. **Plan 8.1 ergänzt:** Außer den genannten Tests stellen auch `BsnrScannerKollisionenTest.ak33_…`,
   `TokenKontextTest.ak43_…`, `KvStandDatumTest.altDatum_aufbauWieStandard`, `ProfilScannerTest` (drei Tests) und
   `TextScannerLueckenTest` (künstlicher Bestandstyp `HOST` → `HOSTX`) bei jeder Änderung der Erkennerliste um.
   In T-4 (ServerRecognizer an Index 11) sind sie ebenso nachzuziehen.
3. **Ergänzung zu Punkt 1 (b) nach Durchlauf 2:** Regel (b) greift nur, wenn mindestens zwei Wortzeichen direkt vor
   dem `:` stehen (`MIN_WORTZEICHEN = 2`). Sonst würden eingefrorene Nicht-Fund-Fälle des verletzend-Generators
   (`x2001:db8…`, `g1:db8::1`) zum Fund. Folge: `v6:fe80::1` und `x:2001:db8::1` bleiben kein Fund (G-8, von der
   Hauptsitzung angenommen; security: niedrig, in Tickets selten). Möglicher späterer Ausbau: (b) auch bei genau
   einem Buchstaben vor einem echten `:`, ohne `x2001:db8::1` zum Fund zu machen – nur auf Wunsch des Nutzers.
4. **Abgenommen im 2. Durchlauf** (reviewer, security, qa PASS; 03.12.2026). Offen für T-4 (reviewer, niedrig): Javadoc
   von `Ipv6Recognizer` Z. 37 („liest nie zurück“ → „liest höchstens zwei Zeichen vor den Lauf zurück“) und fehlendes
   `<p>` in Z. 39 bei Gelegenheit nachziehen.

## Nachtrag der Hauptsitzung zu T-4 (03.12.2026)

1. **Präzisierung von Kap. 1.3 Schritt 2 (Punkte und Bindestriche am Laufende).** security meldete in T-4 (mittel),
   dass ein gültiger FQDN ganz verworfen wird, wenn direkt dahinter mehr als ein Punkt oder ein Bindestrich steht
   (`Ping auf app01.kvbsp.local... keine Antwort`, `app01.kvbsp.local.. weiter`, `app01.kvbsp.local-`). D-4 verlangt
   dort einen Fund. Entscheidung: Am Ende eines Laufs werden **alle** abschließenden `.` und `-` abgezogen (nicht nur
   ein einzelner Punkt); der Fund endet vor dem ersten abgezogenen Zeichen. Danach gelten Kettenprüfung und Grenze
   dahinter unverändert (das Zeichen hinter dem abgezogenen Rest darf kein Buchstabe, keine Ziffer, kein `_` sein).
   Alle übrigen Bedingungen von D-4 (≥ 3 Labels, internes Suffix, Buchstabe im ersten Label, Grenze davor) bleiben.
2. **Referenz anpassen:** Die unabhängige Referenz `ServerPruefstand.referenzFqdn` folgt derselben Präzisierung
   (ausdrücklich erlaubte Änderung an der eingefrorenen Prüflogik, nur diese Methode). Korpora, Generatoren, Seeds
   und Siegelwerte bleiben unverändert; ändern sich dadurch Istzahlen, werden sie im Bericht genannt.
3. **Neue bekannte Grenze G-13a (Bindestrich-Wort):** `der app01.kvbsp.local-Dienst` ist kein Fund, weil das letzte
   Label dann `local-Dienst` ist und kein internes Suffix. Bewusst so (fehlalarmarm, kleiner Schritt); dokumentiert
   im Javadoc von `FqdnRegel`, in der Anforderung (G-Liste) und als Test `bekannteGrenze_…`.
4. Nachweis: die drei Beispiele aus Punkt 1 als Fund mit exaktem Bereich; Negativkorpus, Grenzfälle,
   Negativ-Generator weiter 0; Differenztest weiter 0 entfallen; Tests `FqdnRegelTest` Z. 134 und 147–149 umkehren.
5. **Korrektur zu Punkt 1 (03.12.2026, nach Meldung des engineers):** Das Abziehen von `-` am Laufende trifft den
   eingefrorenen Negativsatz `Der Name a.kvbsp.local- endet mit einem Bindestrich.` (FAST_TREFFER). Nach Kap. 6.3
   ändert ein Treffer im Negativkorpus die Regel, nie den Korpus. Entscheidung: Am Laufende werden **nur
   abschließende Punkte** abgezogen (beliebig viele), **kein** `-`. Damit sind `Ping auf app01.kvbsp.local... keine
   Antwort` und `app01.kvbsp.local.. weiter` Funde; `app01.kvbsp.local-` bleibt kein Fund und gehört zur Grenze
   G-13a (Bindestrich direkt hinter dem Suffix, auch `…local-Dienst`). Negativkorpus, Siegel und Tabellen bleiben
   unverändert (Negativkorpus 0).
6. **Abgenommen im 2. Durchlauf** (reviewer, security, qa PASS; 03.12.2026). Offen (niedrig, bei Gelegenheit):
   Klassen-Javadoc von `FqdnGrenzenTest` um G-13a ergänzen; G-13a um `app01.kvbsp.local...x` (Auslassung direkt vor
   Buchstabe, kein Fund) erweitern. Möglicher späterer Ausbau nur auf Wunsch des Nutzers: `…local-Wort` mit
   abgetrenntem Suffix als Fund (mit dem eingefrorenen Negativsatz verträglich, Fehlalarmquote vorher messen).

## Nachtrag der Hauptsitzung zu T-5 (04.12.2026)

1. **[Überholt durch Punkt 6 – gilt nur noch für die IPv6-Klammerform]** **Host nicht lesbar, Dienst trotzdem
   lesen (Plan 1.4 bestätigt):** Ist der Host ein Platzhalter (`<host>`,
   `${DB_HOST}`, `%DB_HOST%` o. ä.) oder eine IPv6 in eckigen Klammern (`[2001:db8::12]`), wird nur der Host verworfen;
   der Dienst hinter `:Port/` bzw. `:Port:` wird weiter nach D-8 gelesen. Der eckige Klammerausdruck wird mit fester
   Höchstlänge (≤ 47 Zeichen bis `]`) übersprungen; die IPv6 darin bleibt Sache des `Ipv6Recognizer`. Ein Platzhalter
   wird als „kein Hostzeichen bis zum `:` des Ports“ übersprungen, ebenfalls mit fester Höchstlänge (≤ 64 Zeichen).
   AK-16 bleibt: Sind Host **und** Dienst Platzhalter, gibt es keinen Fund. Die bisherige Grenze in G-14 (Platzhalter
   als Host verhindert den Dienst-Fund) entfällt; Test entsprechend umkehren.
2. **Neue bekannte Grenze G-18 (Passwort in Anführungszeichen mit `@` oder `/`):** `scott/"a@b"@host:1521/x` – die
   Oracle-Regel liest das Ziel nicht; Host und Dienst bleiben im Klartext, das Passwort schützt die Geheimnis-
   Erkennung. Dokumentiert in Anforderung (G-Liste), Javadoc `OracleRegel` und als `bekannteGrenze_g18_…`.
3. **Abschließende Punkte hinter dem Dienst:** Wie bei FQDN (Nachtrag zu T-4) werden alle abschließenden Punkte
   abgezogen, nicht nur einer. Angenommen.
4. **AK-51 Punkt 3:** `export.log`/`batch.log` stehen im Referenz-Ticket nur innerhalb von Pfaden (Bestandsfund
   PFAD). Der Test weist das aus; der Wortlaut von AK-51 Punkt 3 gilt damit als erfüllt durch „liegt im Bestandsfund“.
5. **Bestehende Lücke aus `geheimnisse-erkennung` (kein Teil dieses Features, von security gemeldet):** Das
   Oracle-Passwort bleibt im Klartext bei `sqlplus` mit drei oder mehr Optionen und bei einer ganz in Anführungszeichen
   gesetzten Verbindungsangabe (`expdp -x "system/<pw>@…"`). Gleich im alten und neuen Stand. Wird dem Nutzer gemeldet;
   Behebung nur auf seinen Wunsch.
6. **Korrektur zu Punkt 1 (04.12.2026, nach Meldung des engineers):** Das Lesen des Dienstes hinter einem
   Platzhalter-Host trifft den eingefrorenen Negativsatz `Die Vorlage jdbc:oracle:thin:@%DB_HOST%:1521/x ist ein
   Platzhalter.` (VERBINDUNG, AK-16) und würde bei `${DB_SERVICE}` Fehlalarme erzeugen. Nach Kap. 6.3 ändert sich die
   Regel, nicht der Korpus. Entscheidung (kleiner, fehlalarmärmer): **Platzhalter-Host bleibt wie bisher** – kein
   Fund für Host und Dienst (G-14 unverändert; Vorlagen enthalten meist keine echten Daten). **Nur die IPv6 in eckigen
   Klammern** (`@[2001:db8::12]:1521/DIENST`, auch nach `Benutzer/Passwort@`) wird als Host-Form übersprungen
   (≤ 47 Zeichen bis `]`), und der Dienst wird nach D-8 gelesen. Die IPv6 selbst bleibt Fund des `Ipv6Recognizer`.
7. **Abgenommen im 2. Durchlauf** (reviewer, security, qa PASS; 04.12.2026). Referenz-Ticket ohne Profil: 9 Funde,
   Zeile `jdbc:oracle:thin:@[[HOST_6]]:1521/[[DBDIENST_7]]`. Für T-6 mitzuerledigen (security, niedrig): Assertions,
   die ganze Fundlisten vergleichen und bei Fehlschlag Passwortwerte zeigen würden – `OracleGrenzenTest.java:90`,
   `OracleRegelTest.java:302, 472, 481` – auf Typ/Bereich/Quelle umstellen. Javadoc `OracleRegel` (Z. 67–68, 92, 272):
   „höchstens 46 Zeichen zwischen den Klammern“ statt „47 Zeichen bis `]`“.

## Nachtrag der Hauptsitzung zu T-6 (04.12.2026)

1. **Mischmenge (11 929 neue ODBC-Funde):** Einzelnachweis über `mischmenge_odbcFunde_einzelnFestgeschrieben` (jeder
   Fund einzeln auf Typ, Wert, Kontext, Quelle, Konfidenz geprüft, dazu Zähler und Siegel `a1b65e1c`) gilt als
   ausreichend; keine Einzelliste als Ressource.
2. **G-16a (neu, in der Anforderung eingetragen):** Dienstwert am Zeilenende mit `"` oder `,` dahinter ist kein Fund
   (Plan 1.5 wörtlich). Dem Nutzer gemeldet; Ausbau nur auf Wunsch.
3. **G-15, G-16, G-17** standen bisher nur im Plan; in die G-Liste der Anforderung nachgetragen.
4. **Abgenommen bis zur qa-Prüfung** (reviewer, security PASS im 1. Durchlauf). security (niedrig): G-16a in der
   Anforderung um Host als letztes Paar, Werte in Anführungszeichen und Leerzeichen vor dem Port erweitert; neue
   Grenze G-16b (EZConnect `Data Source=host/dienst` ohne Port). **Für T-7:** Tests `bekannteGrenze_g16a_…` für die
   neuen Host-/Anführungszeichen-Fälle und `bekannteGrenze_g16b_…` in `OdbcGrenzenTest` ergänzen. Anmerkungen reviewer
   (bei Gelegenheit): doppelte Host:Port/Dienst-Leselogik und `MAX_PORT` in Oracle- und ODBC-Regel; „254 Zeichen“ im
   Javadoc von `OdbcRegel` aus `ServerWerttest.MAX_HOST` ableiten.

## Nachtrag der Hauptsitzung zu T-7 (03.12.2026)

1. **Stand:** reviewer und security PASS im 3. Durchlauf (Durchläufe 1 und 2 FAIL nur wegen der Anleitung, kein
   Mangel am Produktcode). qa steht aus: Der vollständige Build des engineers scheiterte an genau einem Bestandstest,
   `PathRecognizerUnixTest.ak49DreizehnAnfuehrungszeichenArtenMitUnixKoepfen` (2-s-Grenze), bei starker Rechnerlast
   (Spiel AION2 mit rund 30 % aller Kerne). Gemessen: Der Scanner vor dem Feature braucht für den Text 1,7 bis 2,3 s,
   die neuen Erkenner kosten dort 0,1 bis 0,15 s. qa läuft erst auf entlastetem Rechner.
2. **Anleitung:** Die Zusage „jeder Host in einer Verbindungszeichenfolge ist ein Fund“ ist entfallen; alle Grenzen
   stehen mit Beispiel und Rat im Abschnitt 13, jeder Rat ist durch `ServerAnleitungRatTest` belegt. Erkenntnis:
   Keine Profil-Art (`wort`, `praefix`, `muster`) kann einen Namen mit Punkt fassen; ein solcher Eintrag lehnt das
   ganze Profil ab.
3. **Offen (security, niedrig, nach der Abnahme bei Gelegenheit):** In der Anleitung fehlt der Hinweis, dass
   Benutzerkennungen in Verbindungen (`User Id=`, `Uid=`, `scott/`) stehen bleiben (gehört zu Feature 4,
   `konten-rollen-gruppen`); G-8 (kurze IPv6-Formen wie `::1`) fehlt in der Grenzen-Liste. reviewer: Grenzen-Liste
   nach Nummer oder Thema ordnen.
4. **Wichtigste Restlücke laut security:** derselbe Name an einer weiteren Stelle des Textes wird nicht mitgezogen
   (G-13). Abhilfe heute nur über das Profil; vorgesehen als Feature 8 (`mitziehen-gleicher-werte`, nicht beauftragt).
5. **Abgenommen (03.12.2026):** qa PASS auf entlastetem Rechner; vollständiger Build grün (core 6982, io 51,
   vault 5, ui 625, app 101; 4 übersprungen wie zuvor), kein Zeittest gefallen. Damit ist das Feature
   `server-hosts-erkennung` abgeschlossen (T-1 bis T-7).
