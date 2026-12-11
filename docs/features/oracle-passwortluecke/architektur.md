# Architektur: Oracle-Passwort bei vielen Optionen und in Anführungszeichen (`oracle-passwortluecke`)

Status: Entwurf zur Freigabe, 10.12.2026. Grundlage: `anforderung.md` (AK-1 bis AK-33, D-1 bis D-6). Bezugsstand:
Commit `dd41432`, Tag `name-t6-abschluss`. Die Entscheidungen hier zählen ab D-7 weiter. **(V)** = Vermutung aus dem
Lesen des Codes; T-1 misst sie nach, bevor Regellogik entsteht.

## 1. Lösungsansatz

Zwei Stellen bekommen dieselbe kleine Änderung: die Oracle-Form der Geheimnis-Erkennung
(`geheimnis/Verbindungsregel`, `nachAnkerWort`, `benutzerUndPasswort`) und die Oracle-Regel der Server-Erkennung
(`server/OracleRegel`, `zielStart`, `benutzerTeil`). (1) `MAX_OPTIONEN` steigt von 2 auf 8. (2) Unmittelbar vor dem
Benutzernamen darf genau ein `"` oder `'` stehen; es wird übersprungen und bleibt im Text. Typen, Quellen, Konfidenz,
Platzhalter, `ConflictResolver`, `TextScanner`, Profil und KV-Erkenner bleiben unverändert. Der alte Stand wird vorher
als wörtliche Testkopie eingefroren; Differenz-, Fehlalarm- und Mehrzeitmessung laufen gegen diese Kopie.

## 2. Ist-Stand (gelesen)

- `Verbindungsregel`: `MAX_OPTIONEN = 2` (Z. 157), Optionsschleife Z. 649–660, Benutzer muss mit ASCII-Buchstabe
  beginnen (Z. 688); ein `"` dort beendet die Suche. Passwort in `"…"` hinter `/` liest `oracleMitAnfuehrung` (G-18).
  `connect`/`conn` nur am Befehlsanfang (`amBefehlsanfang`).
- `OracleRegel`: eigene Ankerliste, `MAX_OPTIONEN = 2` (Z. 86), gleiche Optionsschleife (Z. 203–214), `connect`/`conn`
  als ganzes Wort überall, `Benutzer@` ohne Passwort zählt (P-4), Port ist Pflicht. Passwort in `"…"` wird nicht
  gelesen (G-18: Host und Dienst bleiben stehen).
- Belegt durch Tests: `sqlplus -S -L -M scott/…@dbx:1521/ABRX` bleibt mit `standard()` ganz unverändert
  (`ErsteSchritteBeispielTest`); `sqlplus "scott/P3@ORCL"` ist kein Passwortfund (`VerbindungTest` Z. 565,
  `PasswortGrenzenTest` Z. 592).
- (V-1) Mit Port und Anführung (`sqlplus "scott/P3@dbx:1521/ABRX"`) entsteht heute gar kein Fund.
- (V-2) Bei Punkt im Ziel deckt der E-Mail-Erkenner die Zeichenfolge wie bei G-6 ab, auch bei drei Optionen; ob sein
  Fund ein führendes `"` einschließt, ist offen (OF-5).

## 3. Entscheidungen

- **D-7 (OF-2): Zwei Ankerlisten bleiben, Gleichheit über Verhalten.** Die Verbindungsregel ist paketintern und
  versiegelt; ein gemeinsamer Anker wäre eine neue Abhängigkeit zwischen `server` und `geheimnis` (Vorratsabstraktion).
  Beide Regeln bekommen dieselben Zahlen und dieselbe Anführungsregel. `OracleAnkerAbgleichTest` prüft künftig 0 bis 9
  Optionen × ohne/`"`/`'` × sechs Anker × drei Schreibweisen; `OracleAbgleichKorpusTest` prüft AK-5 über Positivkorpus
  und Generator. Die bekannte Abweichung (`connect`/`conn` mitten im Satz nur in der Server-Regel) bleibt.
- **D-8 (OF-3): Grenze 8 bleibt.** Je Anker liest jede Regel höchstens 8 Optionen zu je 66 Zeichen, ein
  Anführungszeichen, Benutzer (30), Passwort (129) und Ziel (feste Schranken). Leerraum zwischen den Optionen gehört
  zur Kette genau eines Ankers; in der Server-Regel kann ein Anker in einer Option stecken (`-x/sqlplus`), dann liest
  höchstens ein zweiter Anker denselben Leerraum-Lauf. Jede Stelle wird also höchstens konstant oft gelesen; kein
  Zurücksetzen über eine feste Schranke. AK-3 bleibt unverändert.
- **D-9 (OF-4): Anführung um die ganze Angabe.** Die Lage entscheidet, nicht das Zeichen:
  a) Nur ein `"` oder `'` **unmittelbar vor** dem ersten Buchstaben des Benutzers ist eine Anführung der Angabe
     (`sqlplus "scott/…`). Ein `"` **hinter** dem `/` ist wie heute ein Passwort in Anführung (G-18).
  b) In einer angeführten Angabe gehört das öffnende Zeichen nie zum Passwort ohne Anführung: Das Passwort endet an
     `/`, `@`, Leerraum oder diesem Zeichen; dahinter muss `@` stehen (`sqlplus "scott/pw"@x` ist kein Fund).
  c) Hinter `@` muss mindestens ein Zeichen stehen, das kein Leerraum und nicht das öffnende Zeichen ist.
  d) Ein schließendes Zeichen ist nicht nötig (D-2). Die Server-Regel endet ohnehin am Anführungszeichen, weil es
     weder Host-, Port- noch Dienstzeichen ist.
  e) `"scott/"a@b"@x"`: äußeres `"` übersprungen, dann G-18 wie heute (Passwort `a@b`, Host/Dienst bleiben stehen).
  f) `\"scott`, `" scott`, zwei Anführungszeichen (`""scott`): kein Fund (B-4).
  Gleichheitsregel für die Tests: Für jede Angabe X ohne Anführungszeichen hat `anker "X"` dieselben Funde wie
  `anker X`, nur um 1 verschoben (Typ, Wert, Quelle, Konfidenz).
- **D-10: Server-Seite folgt (D-5).** `OracleRegel.benutzerTeil` bekommt Regel b) ebenfalls, damit beide Regeln an
  denselben Zeilen arbeiten. Folge: Auch `sqlplus -S -L -M scott@dbx:1521/ABRX` (P-4, ohne Passwort) liefert HOST und
  DBDIENST. Das ist gewollt; solche Zeilen gehören in den Positivkorpus (Kategorie „nur Ziel“), nicht in den
  Negativkorpus. Negativzeilen der Gruppe (a) haben deshalb kein Ziel mit Port.
- **D-11: Eingefrorener Stand als Paketkopie.** T-1 kopiert die Pakete `recognizer/geheimnis` und `recognizer/server`
  wörtlich in den Testbaum (`…geheimnis.standoracle`, `…server.standoracle`; geändert nur die `package`-Zeile und
  nötige Importe; `GeheimnisTypen`/`ServerTypen` werden nicht kopiert, die Kopien nutzen die Originale).
  `OracleStand.ALT` ist ein echter `TextScanner` mit den 14 Erkennern von `standard()` in derselben Reihenfolge, an
  Stelle von `PasswortRecognizer` und `ServerRecognizer` die Kopien. Damit geht auch `new ProfilScanner(ALT, P)`.
  Ein Wächter (`OracleKopieTest`) vergleicht jede Kopie zeilenweise mit dem Original: in T-1 alle gleich, ab T-2 nur
  `Verbindungsregel.java`, `OracleRegel.java` und die Javadoc-Dateien aus D-13 verschieden. Das ersetzt für `server/`
  (Ausnahme in `KernQuellenSiegelTest`) den Siegelnachweis.
- **D-12: Prüfstand vor der Logik.** Korpora, Generator und Prüflogik entstehen in T-1 und sind danach eingefroren.
  Die einzige Stelle, die T-2 ändert, ist die Konstante `ERWARTET_VERPASST` je Menge (T-1: gemessene Zahl, genau
  die Fälle mit 3–8 Optionen oder Anführung; T-2: 0). **Ein Treffer im Korpus ändert die Regel, nie den Korpus.**
- **D-13: Javadoc und Siegel.** Angepasst werden Javadoc von `Verbindungsregel` (Oracle-Abschnitt, Linearität),
  `OracleRegel` (Form, Laufzeit, G-18), `PasswortRecognizer` (G-5-Liste nennt heute „die ganze Oracle-Zeichenfolge in
  Anfuehrungszeichen“, Z. 145) und, falls dort Optionen genannt sind, `server/package-info.java`. Neue Siegelwerte in
  `KernQuellenSiegelTest` nur für `Verbindungsregel.java` und `PasswortRecognizer.java`, Kommentar
  `Siegel-Nachtrag oracle-passwortluecke T-2: Optionen bis 8, Anfuehrung vor dem Benutzer`.
- **D-14: Dokumente.** Das Beispiel in `erste-schritte.md` Z. 55 wird schon in T-1 getauscht (sonst wird
  `ErsteSchritteBeispielTest` in T-2 rot): neu `Für den Dienst gilt jetzt Kaffeetasse47.` →
  unverändert (Passwort ohne Stichwort; Ausweichbeispiel, falls der Test es nicht unverändert belegt:
  `Neu ab Montag: Kaffeetasse47`). Den Satzteil zum Oracle-Passwort streicht T-3. B-1 bis B-6 stehen in
  `profil-anleitung.md` Abschnitt 13 als ein Punkt **„Oracle-Aufrufe“** hinter G-18; Z. 448 nennt „bis zu acht
  Optionen, auch in Anführungszeichen“. README Z. 25: Satzteil entfällt. `Plan.md` bleibt (keine Aussage, AK-30).
- **D-15 (OF-5): Bestand geht vor.** Schließt der EMAIL-Fund bei Anführung und Punkt im Ziel das `"` ein, bleibt er
  so; AK-5 gilt dann für die Abdeckung des Passworts (jedes Passwortzeichen liegt in einem Fund), nicht für die
  Feldgleichheit mit der Zeile ohne Anführung. Der Fall wird als Grenze B-6 präzisiert.

## 4. Antworten auf die offenen Fragen

- **OF-1:** T-1 misst mit `ALT` (= heute) alle Beispielzeilen aus AK-1 bis AK-10, AK-21 und B-1 bis B-6, je mit und
  ohne Punkt im Ziel, und schreibt die Fundlisten (Typ, Bereich, Quelle; nie Wert) in `messung-t1.txt`. Abhängige
  Entscheidung: Liegt in einer AK-Zeile heute schon ein Fund über dem Passwort, gilt „Bestand unverändert“ und das AK
  wird über die Abdeckung geprüft (Voreinstellung: kein solcher Fund, V-1).
- **OF-2:** D-7. **OF-3:** D-8. **OF-4:** D-9, Fälle e) und f) stehen im Positiv- bzw. Grenzentest.
- **OF-5:** D-15; gemessen in T-1. Voreinstellung: Der EMAIL-Fund beginnt hinter dem `"` (V-2).
- **OF-6:** Durch Lesen gefunden (Kap. 6). T-1 zählt zusätzlich mit einem einfachen, unabhängigen Prädikat
  `OracleStand.betroffen(zeile)` (Anker + mindestens 3 Optionen oder Anführung vor einem Buchstaben) je Bestandsmenge,
  Korpus, Generator (alle Texte) und Testklasse (Quelltext-Suche nach Literalen) die betroffenen Zeilen. Jede Menge mit
  Zahl > 0 kommt in die Liste aus Kap. 6; Voreinstellung: nur die dort genannten.
- **OF-7:** T-1 zählt die Wörter mit dem Zähler aus `ErsteSchritteTest` (vorher, nach Beispieltausch) und trägt beide
  Zahlen in `messung-t1.txt` ein. Das neue Beispiel steht in D-14; Punkt 4 wird in T-3 kürzer, die Zahl sinkt.

## 5. Betroffene Dateien

Produktcode (nur T-2): `skillshield-core/…/recognizer/geheimnis/Verbindungsregel.java`,
`…/recognizer/server/OracleRegel.java`; nur Javadoc: `…/geheimnis/PasswortRecognizer.java`, ggf.
`…/server/package-info.java`. Keine neuen Produktklassen, keine Signaturänderung, keine Änderung an `ui`, `io`,
`vault`, `app` (Produktcode), Maven-Dateien.

Neue Testdateien (Kern, Paket `de.skillshield.core`, sofern nicht anders genannt):

- `recognizer/geheimnis/standoracle/*`, `recognizer/server/standoracle/*` (D-11), `recognizer/OracleStand.java`:
  `static final TextScanner ALT`; `static boolean betroffen(String zeile)`; `static Function<String, List<Finding>>
  altMitProfil(Recognizer p)`.
- `OracleKopieTest` (D-11), `OracleVorabMessungTest` (T-1, Ist-Werte fest), `OracleDifferenzTest`,
  `OracleMehrzeitMessungTest`, `OracleGrenzlastTest`, `OraclePruefstandTest`, `OraclePositivKorpus` (Java, Fall-ID,
  Text, erwarteter Passwortwert oder „nur Ziel“), `OracleGenerator` (feste Startzahl `20261210L`),
  Ressource `src/test/resources/de/skillshield/core/oracle/negativkorpus.txt` (UTF-8, LF, `# Gruppe: a` … `h`).
- `OraclePasswortGrenzenTest` (T-2: B-1 bis B-6 als `bekannteGrenze_b1…` bis `…_b6…`), `OracleAbgleichKorpusTest`.
- App-Modul (T-3): `skillshield-app/…/paket/OracleDokumenteTest` (AK-29 bis AK-32).
- Neue Konstante `SynthetischeGeheimnisse.P_ORACLE = "Kaffeetasse47"` (AK-28); alle übrigen Werte aus
  `SynthetischeGeheimnisse`/`SynthetischeServer`. Berichte: `messung-t1.txt`, `messung-t2-zusatzfunde.txt`.

## 6. Bestandstests, die sich zwangsläufig ändern (AK-12)

Kein Test entfällt, keiner wird schwächer; jede alte Erwartung bleibt an anderer Stelle oder wird verschärft.

1. `OracleAnkerAbgleichTest.dreiOptionen_keineRegelFindet` (T-2): umbenannt in
   `dreiBisAchtOptionen_beideRegelnFinden` (3 bis 8 Optionen, `pruefeZeile`); die Erwartung „keine Regel findet“
   wandert nach `neunOptionen_keineRegelFindet`.
2. `OracleRegelTest.ak14_hoechstensZweiOptionen_dreiOptionenSindKeinZiel`, Z. 247 (T-2): umbenannt in
   `ak14_bisAchtOptionen_neunOptionenSindKeinZiel`; 3 und 8 Optionen → Host und Dienst, 9 → leer.
3. `VerbindungTest` Z. 310, `keinFund("drei Optionen", …)` (T-2): → `passwort(…, P3)`; neu
   `keinFund("neun Optionen", …)`.
4. `VerbindungTest` Z. 565, `keinFund("Anfuehrung", …)` (T-2): → `passwort(…, P3)`; neu `keinFund` für
   `\"scott/…` und `" scott/…` (B-4).
5. `PasswortGrenzenTest.bekannteGrenze_g5_…`, Z. 592 (T-2): die Zeile wird zu
   `keinFund("maskierte Anfuehrung", "sqlplus \\\"scott/…")`; der Positivfall steht in `VerbindungTest` (Nr. 4).
6. `VerbindungVergleichT7Test` (V; Baustein `sqlplus -a -b -c `, Ist-Zahlen Z. 597, 722, `ERWARTET_*`) (T-2): nur
   die Zahlen, und nur wenn die Differenz ganz aus `betroffen`-Zeilen stammt; Verstöße bleiben 0.
7. `KernQuellenSiegelTest` (T-2): D-13.
8. `ErsteSchritteBeispielTest` (T-1): nur die Datei ändert sich (Beispiel Z. 55, D-14), der Test bleibt.
9. `ErsteSchritteTest.GRENZEN`, Punkt 4 (T-3): ohne `sqlplus`, `drei oder mehr Optionen`, `Anfuehrungszeichen`.

**Regel für unerwartete Fälle:** Schlägt ein anderer Bestandstest an, prüft der engineer mit `OracleDifferenzTest`, ob
der einzige Unterschied Zusatzfunde nach AK-17 sind (Typ PASSWORT/HOST/DBDIENST, Quelle `passwort-verbindung`,
`jdbc-host`, `jdbc-dienst`, Zeile mit `betroffen`). Ja: Erwartung umstellen, alte und neue Erwartung im Kommentar
`Umgestellt durch oracle-passwortluecke T-n`, einzeln im Bericht. Nein (veränderter oder entfallener Bestandsfund,
Zusatzfund anderer Art oder in einer nicht betroffenen Zeile): **anhalten** und der Hauptsitzung melden.
`LaufzeitUnterLastTest` und `Laufzeitvergleich.K_PFAD_SCANNER` werden nie geändert.

## 7. Sicherheit und Datenschutz

- Das Feature schließt eine Passwortlücke; neue Funde sind normale PASSWORT-Funde (abwählbar, AK-23).
- Kein Netzwerk-, Datei- oder Prozesszugriff im Produktcode; keine neue Bibliothek, kein Plugin.
- Meldungen, Ausnahmen, `toString()` und Testmeldungen nennen nie Text oder Wert (nur Typ, Bereich, Fall-ID);
  `KlartextFreiheitTest` bekommt die neuen Formen (AK-24).
- Fehlalarmrisiko: Fließtext mit `sqlplus "Wort/Wort@Wort"` würde ein „Passwort“ liefern. Gruppe (h) des
  Negativkorpus misst das; ein Treffer ist FAIL und ändert die Regel, nicht den Korpus.
- Testdaten nur synthetisch, Wächter bleiben; Tests schreiben nur in `@TempDir` oder `target`.

## 8. Neue Abhängigkeiten

Keine.

## 9. Tasks

### T-1: Stand einfrieren, vorab messen, Prüfstand bauen (kein Produktcode)

- **Dateien:** Paketkopien und `OracleStand` (D-11), `OracleKopieTest`, `OracleVorabMessungTest`,
  `OracleDifferenzTest` (Gerüst), `OracleMehrzeitMessungTest`, `OracleGrenzlastTest` (Eingaben, nur `ALT`-Basis),
  `OraclePruefstandTest`, `OraclePositivKorpus`, `OracleGenerator`, `oracle/negativkorpus.txt`,
  `SynthetischeGeheimnisse` (`P_ORACLE`), `docs/betrieb/erste-schritte.md` (nur Beispiel Z. 55), `messung-t1.txt`.
- **Inhalt:**
  1. Messen (OF-1, OF-5, OF-6, OF-7, Kap. 4) mit festen Ist-Werten in `OracleVorabMessungTest`.
  2. `ALT` ≡ `standard()`: auf allen Mengen aus `NameDifferenzTest` (dessen Liste aufrufen oder kopieren,
     `NameDifferenzTest` bleibt unverändert), den Name-Korpora samt Hold-out, den neuen Oracle-Korpora und den ersten
     20 000 Texten jedes Generators feldgleich, ebenso mit Profil A und B.
  3. Negativkorpus ≥ 160 Zeilen, Gruppen (a) bis (h) je ≥ 20, je mindestens die Hälfte mit 3–8 Optionen oder Anführung
     (AK-13). Positivkorpus ≥ 70 Fälle (AK-14, alle Beispiele aus AK-1 bis AK-10, D-9 a–e, Kategorie „nur Ziel“).
     Generator 100 000 Zeilen, k = 0 bis 9, ohne/`"`/`'`, Anker in drei Schreibweisen, Ziel mit/ohne Port und Punkt,
     Negativbausteine der Gruppen; Sollwert aus der Bauweise; „verpasst“ = ein Passwortzeichen liegt in keinem Fund.
     Siegel (SHA-256) über Korpusdatei und Generatorausgabe; Gegenproben (Scanner ohne Funde, Scanner mit Fund über
     jeder Zeile, falsche Quelle) lassen jeden Prüfstandtest anschlagen.
  4. Grenzlast-Eingaben je ≥ 1 Mio. Zeichen, je wiederholt: `sqlplus -S -S -S …`, `sqlplus "`,
     `sqlplus -a -b -c -d -e -f -g -h `, `sqlplus -x/sqlplus `, `sqlplus -S -L -M scott/P3@dbx:1521/ABRX ` und
     `sqlplus "scott/P3@dbx:1521/ABRX" ` (Fundzahlformeln im Javadoc; in T-1 gegen `ALT`).
  5. Beispieltausch nach D-14; Wortzahl vorher/nachher; Zustand von `LaufzeitUnterLastTest` einzeln und im vollen Lauf.
- **Abnahme:** `mvn verify` grün (außer angenommenem `LaufzeitUnterLastTest`); `git diff` ohne `src/main`;
  `OracleKopieTest` grün, 0 Abweichungen; `ALT` ≡ `standard()` überall (0 Unterschiede); Prüfstand: 0 Fehlalarme
  mit `ALT` und `standard()`, `ERWARTET_VERPASST` = gemessene Zahl und gleich der Zahl der Fälle mit 3–8 Optionen
  oder Anführung (jeder Fall mit 0–2 Optionen ohne Anführung ist heute gefunden); `messung-t1.txt` beantwortet OF-1,
  OF-5, OF-6, OF-7 und bestätigt oder ergänzt Kap. 6. Weicht V-1 oder V-2 ab: Bericht an die Hauptsitzung vor T-2.
- **AK:** 12 (Liste), 13, 14, 15 (Prüfstand), 16 (Gerüst), 18 (Messung alt), 19, 25 (Eingaben), 26 (Gerüst), 28, 29
  (Beispiel).

### T-2: Regeländerung mit Differenz-, Fehlalarm- und Mehrzeitmessung

- **Dateien:** `Verbindungsregel.java`, `OracleRegel.java`, Javadoc nach D-13, `KernQuellenSiegelTest`, die
  Bestandstests aus Kap. 6 (T-2), `OraclePasswortGrenzenTest`, `OracleAbgleichKorpusTest`, `OracleAnkerAbgleichTest`
  (erweitert nach D-7), `KlartextFreiheitTest` (neue Formen), `OraclePruefstandTest` (nur `ERWARTET_VERPASST` → 0),
  `OracleDifferenzTest` (Zahlen), `messung-t2-zusatzfunde.txt`.
- **Inhalt:** D-8 bis D-10 in beiden Regeln; Tests zu AK-1 bis AK-11, AK-21 bis AK-23 (Pseudonymisieren mit und ohne
  abgewählten Fund, Rückübersetzung byte-gleich über den Positivkorpus).
- **Abnahme:** `mvn verify` grün (außer `LaufzeitUnterLastTest`), Testzahlen je Modul im Bericht. `OracleKopieTest`:
  nur die Dateien aus D-11/D-13 verschieden. Prüfstand: 0 Fehlalarme (Negativkorpus, Generator), 0 verpasst bis k = 8,
  k = 9 kein Passwortfund. `OracleDifferenzTest`: jeder `ALT`-Fund feldgleich (auch KV, Profil A/B); jeder Zusatzfund
  nach AK-17, Zahl je Menge fest, jeder einzeln in `messung-t2-zusatzfunde.txt` (Menge, Index, Bereich, Quelle, gewollt/
  Fehlalarm; synthetische Zeile ohne Passwortwert); Aussage zu G-18 (AK-18; Voreinstellung: keine Änderung, weil
  `benutzerTeil` das Passwort in Anführung weiter nicht liest). Referenz-Ticket unverändert. Grenzlast: linear, nicht
  langsamer als `ALT` (`Laufzeitvergleich`), exakte Fundzahl, Zeit im Bericht. qa einzeln:
  `OracleMehrzeitMessungTest` mit `-Dskillshield.mehrzeit=pruefen`, Mehrzeit ≤ 10 % (Ziel 5 %), Zahl im Bericht.
  Jede Bestandstest-Umstellung einzeln mit Grund im Bericht.
- **AK:** 1–11, 12, 13–15 (Abnahme), 16, 17, 18, 19, 20, 21–25, 26, 27, 28.

### T-3: Dokumente, Abschluss

- **Dateien:** `docs/betrieb/erste-schritte.md` (Punkt 4), `README.md` (Z. 25), `docs/betrieb/profil-anleitung.md`
  (Z. 448, G-18, neuer Punkt „Oracle-Aufrufe“ mit B-1 bis B-6), `ErsteSchritteTest.GRENZEN`, `OracleDokumenteTest`
  (App), `OraclePasswortGrenzenTest` (Belege für jede Dokumentaussage), `OracleDifferenzTest` (alle Generatoren
  vollständig).
- **Abnahme:** `erste-schritte.md` ≤ 900 Wörter (Zahl im Bericht), `ErsteSchritteTest`, `ErsteSchritteBeispielTest`,
  `DokumenteWiderspruchsfreiTest`, `ServerGesamtTest`, `ServerAnleitungRatTest` grün; `OracleDokumenteTest`: kein
  „drei oder mehr Optionen“ im Sinn der Lücke in README, `docs/betrieb/`, `Plan.md` und den `Texte`-Konstanten; jedes
  Beispiel des neuen Punkts verhält sich wie beschrieben (Scan mit `standard()`). `OracleDifferenzTest` mit allen
  Generatoren vollständig, Zahlen unverändert gegenüber T-2. Voller Lauf `mvn verify`: Testzahlen je Modul,
  `LaufzeitUnterLastTest` einzeln und im vollen Lauf (nicht häufiger oder deutlicher rot als in T-1). Abschlussbericht
  mit offenen Grenzen B-1 bis B-6.
- **AK:** 16, 17 (Endzahlen), 26 (Endwert), 27, 29–33.

## 10. Zuordnung der Akzeptanzkriterien

| AK | Task | AK | Task | AK | Task |
|---|---|---|---|---|---|
| 1–4 | T-2 | 13–15 | T-1, T-2 | 25 | T-1, T-2 |
| 5 | T-2 | 16, 17 | T-1 bis T-3 | 26 | T-1 bis T-3 |
| 6–10 | T-2 | 18, 19 | T-1, T-2 | 27 | T-2, T-3 |
| 11 | T-2 | 20 | T-2 | 28 | T-1, T-2 |
| 12 | T-1, T-2 | 21–24 | T-2 | 29 | T-1, T-3 |
| | | | | 30–33 | T-3 |

## 11. Abweichungen von Plan.md

Keine. `Plan.md` nennt die Oracle-Form nicht; es wird nicht geändert.

## 12. Risiken

- R-1: Die Paketkopie übersetzt nicht wörtlich (Verweise über Paketgrenzen). Abhilfe in T-1: Importe auf die Originale
  der unveränderten Klassen lenken; Nachweis bleibt `ALT` ≡ `standard()`.
- R-2: Feste Ist-Zahlen älterer Vergleichstests ändern sich (V, `VerbindungVergleichT7Test`). Regel Kap. 6.
- R-3: Neue HOST/DBDIENST-Funde bei `connect "…@host:port"` mitten im Satz (Server-Regel wertet `connect` überall).
  Gewollt (Port Pflicht), aber einzeln berichtet.
- R-4: Mehrzeitmessung schwankt unter Last; qa misst einzeln auf entlastetem Rechner.

## Nachtrag zu T-0 und T-1 (10.12.2026, Hauptsitzung): Freigabe, Messergebnis, Vorgaben für T-2

1. Freigabe: Der Nutzer hat am 09.12.2026 verlangt, ohne Rückfrage durchzuarbeiten, bis alle Features
   abgeschlossen sind. Der Plan gilt damit als freigegeben; angehalten wird nur bei einem Security-Fund
   „hoch“, nach drei Durchläufen ohne PASS und vor jedem Lauf mit Bildschirm.
2. Verlauf T-1: ein Engineer-Durchlauf. reviewer PASS (keine Mängel; Generator, Korpora und
   Grenzlast-Tests nicht gelesen), security PASS (niedrig), qa PASS. Voller Lauf der qa: core 8276 Tests,
   1 Fehlschlag (`LaufzeitUnterLastTest` unter Volllast, angenommene Grenze; einzeln grün),
   2 übersprungen; io 186 (10), vault 360, ui 1025 (6), app 311, Integrationstests 63 (17). Kein
   Produktcode geändert. Nicht geprüft: Bildschirm, harte Mehrzeitprüfung (gehört zu T-2).
3. Messwerte: ALT feldgleich mit `standard()` auf 49 Mengen in drei Varianten. V-1 und V-2 bestätigt:
   bei drei bis neun Optionen und bei Anführung kein Fund, wenn das Ziel keinen Punkt hat. OF-5: Der
   EMAIL-Fund schließt das Anführungszeichen nicht ein. Negativkorpus 192 Zeilen, Positivkorpus 103
   Fälle, Generator 100 000 Zeilen: 0 Fehlalarme. Betroffene Bestandstests: genau die sechs Stellen aus
   Kap. 6; in den Bestandsmengen 0 betroffene Zeilen. Anleitung 897 Wörter.
4. Abweichung, angenommen: `ERWARTET_VERPASST` ist 79 (Positivkorpus) und 26 579 (Generator), nicht die
   Zahl aller betroffenen Fälle. 12 von 91 Fällen sind schon heute gedeckt (10 durch EMAIL bei Punkt im
   Ziel, 2 durch PFAD bei `$` im Benutzernamen). In T-2 gilt weiter: verpasst = 0.
5. Abweichung, angenommen: Die Kopie des alten Stands ist nicht ganz wörtlich. Sieben Zeilen sind
   neutralisiert (sechs Kommentarzeilen, ein geteiltes, wertgleiches Literal), damit die Wächter für
   Testdaten grün bleiben. `OracleKopieTest` führt sie als feste Tabelle. Die Wächter sind unverändert.
6. Entscheidung für T-2 (neue Grenze): Bei `$` im Benutzernamen bleibt der bestehende PFAD-Fund; es
   entsteht kein PASSWORT-Fund. Das Passwort ist vollständig abgedeckt, Bestand geht vor. Als Grenze B-7
   in Javadoc und Profil-Anleitung festhalten und mit einem Test belegen.
7. Vorgabe für T-2 (security, niedrig): `OraclePruefstandTest.messung_bestandOhnePunkt_…` schreibt
   Falltexte mit dem Beispielpasswort nach `target/oracle-bestand.txt`. Künftig nur Fall-ID, Typ,
   Bereich und Quelle schreiben, wie die anderen Berichte; `messung-t1.txt` Zeile 8 stimmt dann.
8. Hinweis: AK-19 nennt 9 Funde im Referenz-Ticket; heute sind es 11 (seit Telefon und Name). Maßgeblich
   ist die Gleichheit zwischen ALT und neu, nicht die Zahl.

## Nachtrag zu T-2 (10.12.2026, Hauptsitzung): Aufwertung unter Profil B, Abweichungen

1. Aufwertung, Entscheidung der Hauptsitzung (angenommen, Abweichung vom Wortlaut AK-16): Hat ein Profil
   ein Host-Präfix (`[HOST] praefix`, Profil B), fand im alten Stand in betroffenen Zeilen (Anker mit
   drei bis acht Optionen oder Anführung) nur die Profil-Regel den Host: HOST, Quelle `profil-praefix`,
   Konfidenz 0,8. Jetzt findet ihn auch die Oracle-Regel; bei gleichem Bereich gewinnt der stärkere
   Kandidat: HOST, Quelle `jdbc-host`, Konfidenz 0,95. Typ, Bereich, Wert und Platzhalter bleiben
   gleich, kein Zeichen wird frei. Bei null bis zwei Optionen verhält sich der Stand schon bisher so.
   Regel und `ConflictResolver` bleiben unverändert.
2. Form der Ausnahme in `OracleDifferenzTest` (Regel 1 und 2): Typ HOST, ALT-Quelle genau
   `profil-praefix`, neue Quelle genau `jdbc-host`, gleicher Bereich, gleicher Wert, höhere Konfidenz,
   Zeile betroffen. Feste Zahl: 1315 im Generator (erste 20 000 Texte) unter Profil B; ohne Profil,
   unter Profil A und in allen anderen Mengen 0. Jede andere Abweichung bleibt ein Verstoß.
3. Abweichung von D-8, angenommen: Steckt in einer Option wieder ein Anker (`-x/sqlplus`), wird
   derselbe Leerraum-Lauf bis zu achtmal gelesen, nicht nur ein zweites Mal. Die Zahl ist fest, die
   Laufzeit bleibt linear (gemessen in `OracleGrenzlastTest`).
4. Zusätzlich umgestellt, nicht in Kap. 6 genannt: `OracleDifferenzTest.alt_istGleichStandard…` und
   `OracleVorabMessungTest.istWerte…` (ALT gleich `standard()` gilt nach T-2 nur noch für nicht
   betroffene Texte), `OracleBetroffenZaehlungTest` (Dateizahlen), `GeheimnisJavadocTest` (Eintrag für
   einen umbenannten Test), `OraclePruefstandTest` (Konstanten `ALT_VERPASST_*` für den alten Stand).
5. Durchlauf 2 (11.12.2026), Anlass: security fand zwei Verluste mittlerer Schwere. Die Regel übersprang
   nach einem Oracle-Treffer alles zwischen Anker und Benutzername; ein Geheimnis in einer Option
   (`sqlplus -a -b -c --pwd=… scott/…`) und Host/Dienst einer URL-Option gingen bei drei bis acht
   Optionen verloren. Kein Korpus und kein Generator enthielt solche Zeilen.
6. Entscheidung der Hauptsitzung, Weitersuche hinter dem Anker: Bei drei bis acht Optionen oder
   Anführung sucht `Verbindungsregel` nach einem Oracle-Treffer hinter dem Anker weiter, nicht hinter
   dem Passwort; die Kandidaten werden am Ende nach `start` geordnet. `OracleRegel.finde` ordnet ihre
   Kandidaten ebenfalls nach `start`, damit der Filter im `ServerRecognizer` innere Ziele behält.
   `ServerRecognizer` bleibt unverändert. Die Laufzeit bleibt linear (jedes Wort einmal, Ketten fest
   begrenzt). Das ergänzt D-8.
7. Neue Grenze B-8 (Altbestand, angenommen): Bei null bis zwei Optionen ohne Anführung sucht die Regel
   wie im alten Stand hinter dem Passwort weiter. Ein Geheimnis in einer Option davor
   (`sqlplus --pwd=… scott/…`) bleibt dort ungeschützt, wie bisher. Grund: Null bis zwei
   Optionen suchen einheitlich wie im alten Stand. Eine Behebung würde bei `--password=` und `--passwd=`
   einen bestehenden Fund verändern (Quelle `passwort-kontext` wird `passwort-verbindung`); bei `--pwd=`,
   `--pass=` und der JDBC-Option gäbe es keinen alten Fund, dort käme nur Schutz hinzu. Offene
   Schutzlücke, Schließen ist ein Folgeschritt; dem Nutzer im Abschlussbericht genannt.
8. Dritte Art Zusatzfund, Entscheidung der Hauptsitzung (angenommen, Abweichung vom Wortlaut AK-17):
   Zusatzfunde sind auch außerhalb betroffener Zeilen zulässig, wenn sie in einer Option hinter einem
   Anker liegen (Geheimnis, Host oder Dienst; gemessen: Ziele einer URL-Option, die der Filter früher
   verwarf). Kein ALT-Fund ändert sich dadurch. Feste Zahl in `OracleDifferenzTest.OPTIONSFUNDE`: 72 in
   der Menge „Optionen mit Geheimnis oder Ziel“, 0 in allen 49 anderen Mengen.
9. Neue feste Menge `OracleOptionenMengeTest`: 2160 Texte (6 Anker, null bis neun Optionen, sieben
   Optionsarten an erster und letzter Stelle, ohne Anführung, mit `"`, mit `'`). Alt gegen neu:
   0 Verstöße, auch unter Profil B; 5400 Zusatzfunde, davon 72 der dritten Art; 0 Aufwertungen.
10. Neue Grenzen B-9 und B-10, angenommen: B-9 ist ein bekannter Fehlalarm. Fließtext in Anführung mit
    `/` und `@` hinter einem Anker (`sqlplus "Wort/Wort@Wort"`) liefert einen PASSWORT-Fund, wie im
    alten Stand ohne Anführung (Gleichheitsregel D-9). Der eingefrorene Negativkorpus enthält die Form
    nicht und wird nicht geändert. B-10: `sqlplus "scott/…@"` und `sqlplus "scott/…"` bleiben ohne Fund.
11. Durchlauf 3 (11.12.2026), bekannte Auswirkung, angenommen (Abweichung vom Wortlaut AK-16 und AK-17):
    Überlappt das neue Oracle-Passwort einen alten Fund, legt die Vereinigung beide zu einem größeren
    Fund zusammen (Quelle `zusammengelegt`; in konstruierten Fällen wechselt der Typ von TOKEN zu
    PASSWORT). Das ist eine Erweiterung, keine Feldgleichheit; kein Zeichen wird frei. Die Mengen des
    Differenztests enthalten solche Zeilen nicht; sechs feste Fälle stehen in
    `OracleOptionenMengeTest.s5_…` (Abdeckung neu enthält die von alt, überlappungsfrei, umkehrbar).
12. Offen, niedrig, nicht nachgebessert: Instanzfeld `optionenGelesen` statt Parameter und der
    dreifach wiederholte Ausdruck in `Verbindungsregel` (reviewer). B-8 schließen ist ein Folgeschritt.

## Nachtrag zu T-3 (11.12.2026)

Entscheidungen der Hauptsitzung zu T-3. Sie gehen dem älteren Wortlaut von Kap. 9 (T-3) vor.

1. Grenzen: Kap. 9 nennt „B-1 bis B-6“. Gültig sind B-1 bis B-10 (Nachtrag zu T-2). Der neue Punkt
   „Oracle-Aufrufe“ in `profil-anleitung.md` nennt alle zehn; B-8 als offene Schutzlücke mit dem Rat, die
   Zeile selbst zu prüfen, B-9 als bekannten Fehlalarm.
2. README, Abweichung vom Wortlaut AK-30, angenommen: Die alte Lücke („drei oder mehr Optionen“,
   Anführungszeichen) steht nicht mehr im README. Dafür nennt das README unter „Was noch nicht erkannt
   wird“ die offene Lücke B-8. Ein Dokument, das eine bekannte Schutzlücke verschweigt, wäre schlechter.
3. Differenztest, alle Generatoren vollständig: Die Zahlen aus T-2 (234, 11 990, 1315) gelten für die
   ersten 20 000 Texte des Generators und bleiben dort fest geprüft (Konstante `ERSTE`). Neu fest für
   den ganzen Generator (100 000 Texte): 59 994 Zusatzfunde ohne Profil und mit Profil A; mit Profil B
   53 378 Zusatzfunde und 6616 Aufwertungen. 0 Verstöße in 49 Mengen und drei Varianten; alle
   Bestandsmengen 0 Zusatzfunde.
4. `conn` und `connect` mitten im Satz (`Bitte conn scott/…`): Das Passwort bleibt im Klartext, Host und
   Dienst werden ersetzt. Das ist Altbestand (Anker nur am Zeilenanfang oder hinter einer
   Eingabeaufforderung), keine neue Grenze mit eigener Nummer; es steht jetzt in der Anleitung und ist
   durch `OraclePasswortGrenzenTest#dokument_connUndConnect_…` belegt.
5. Vorgabe aus der Prüfung von T-2 (security, qa), in T-3 umgesetzt: `OracleOptionenMengeTest.s5_…`
   prüft je Fall, ob ein Fund mit Quelle `zusammengelegt` entsteht und ob der Typ wechselt. Acht Fälle:
   vier mit zusammengelegtem Fund, zwei mit Typwechsel TOKEN zu PASSWORT (Fälle 7 und 8, neu). Nachtrag
   zu T-2 Nr. 11 nennt noch „sechs feste Fälle“; maßgeblich ist dieser Punkt.
6. Messbericht für T-3: `messung-t3.txt`. Wortzahl `erste-schritte.md` 880 (Grenze 900).
7. Kein Produktcode geändert; Siegel unverändert. `Plan.md` unverändert, weil es keine Aussage zur
   Oracle-Lücke enthält.
8. Offen bleibt nach dem Feature: B-8 schließen (Folgeschritt), die niedrigen Punkte aus Nachtrag zu
   T-2 Nr. 12, Bildschirmtests nicht geprüft.
9. Durchlauf 2 (11.12.2026), nach FAIL von reviewer und security (höchste Schwere mittel). Entscheidungen:
   - Neue Grenzen B-11 bis B-16, alle Altbestand (gleich `OracleStand.ALT`), nur dokumentiert und durch
     Tests belegt, kein Produktcode: B-11 `userid=` bei `sqlldr`, `expdp`, `impdp`; B-12 `sqlplus.exe`
     (auch mit Pfad davor); B-13 ohne `@ziel` und ohne Anführung; B-14 `conn` und `connect` hinter
     einem Aufzählungszeichen; B-15 Option mit Wert hinter Leerzeichen (`--pwd Wert`); B-16 `/` oder `@`
     im Passwort ohne Anführung. Die Regel für diese Formen zu erweitern ist ein Folgeschritt und
     braucht den Auftrag des Nutzers.
   - Die Anleitung verspricht keinen pauschalen Schutz mehr: ersetzt wird in den gezeigten
     Schreibweisen; die Grenzliste nennt die bekannten Grenzen und muss nicht vollständig sein.
   - `erste-schritte.md` bekommt außerhalb von Punkt 4 einen Hinweis auf Oracle-Zeilen (898 Wörter,
     Grenze 900; Nr. 6 nennt noch 880). AK-29 bleibt erfüllt.
   - B-9 berichtigt: Der Fehlalarm ohne Anführung bestand vorher nur bis zu zwei Optionen; ab drei
     Optionen ist er neu. Angenommen als bekannte Auswirkung der Erweiterung (Gleichheitsregel D-9).
   - Der Javadoc von `Verbindungsregel` nennt weiter B-1 bis B-10. Er wird in T-3 nicht geändert
     (kein Produktcode, Siegel bleibt); Nachziehen ist ein Folgeschritt.
   - `OracleDifferenzTest` läuft durch „alle Generatoren vollständig“ rund 360 s statt 190 s.
10. Durchlauf 3 (11.12.2026) und Abnahme: `messung-t3.txt` auf einen Endstand gebracht; Vergleiche in
    den in T-3 neuen Tests ohne Textausgabe; genaue Zahl der Beispiele (24). reviewer PASS, security
    PASS (kein offener Mangel), qa PASS. Voller Lauf der qa: core 8339 (1 Fehlschlag
    `LaufzeitUnterLastTest`, angenommene Grenze, einzeln grün), io 186, vault 360, ui 1025, app 332,
    IT 63. Mehrzeit einzeln -1,2 %. Bildschirmtests nicht geprüft.
