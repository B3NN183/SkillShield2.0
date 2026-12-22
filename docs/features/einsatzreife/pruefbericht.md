# Prüfbericht `einsatzreife`

Stand: 08.12.2026, nach T-7 (Anleitung, Dokumente, Bericht). Das Ergebnis des vollen Bildschirmlaufs hat die
Hauptsitzung in Kap. 1 und Kap. 4 (m) eingetragen. Geschrieben vom engineer
in T-7 (Durchlauf 3, der letzte; Stand nach den Mängeln aus Durchlauf 1 und 2; in Durchlauf 3 wurde nur dieser Bericht
geändert, deshalb gibt es dazu keinen eigenen Vollbuild des engineers; qa hat die Zahlen am 08.12.2026 mit einem eigenen
Build ohne Bildschirm bestätigt: 9147 Tests, 0 Fehler, 33 übersprungen). Die Hauptsitzung hat am 08.12.2026 nach der
Abnahme durch qa die Zeilen berichtigt, die durch den vollen Bildschirmlauf überholt waren. Grundlage: `anforderung.md` (AK-1 bis AK-55), `architektur.md` mit den Nachträgen der Hauptsitzung
zu T-2 bis T-6, `messung-t1.md`, die Belege der Bildschirmläufe unter `laeufe/` (`t2-lauf1`, `t5-lauf1`, `t6-lauf1`) und
ein eigener Build ohne Bildschirm am Ende von T-7. Alle Beispiele und Namen sind erfunden.

> **Vermerk vom 22.12.2026 (Feature `installationspaket`):** Dieser Bericht beschreibt den Stand vom 08.12.2026. Seitdem
> gibt es die Klasse `StartskriptOhneJavaIT` nicht mehr; ihr Nachfolger ist `StartskriptUnvollstaendigIT`. Die Aussagen
> hier zu „Java 21 im Suchpfad“, zum Installationsbefehl und zur Auslieferung mit zehn Dateien gelten nicht mehr. Der
> aktuelle Stand steht in `docs/features/installationspaket/pruefbericht.md`.

## 0. Wie dieser Bericht zu lesen ist

Jeder Punkt hat **genau einen** von drei Zuständen (AK-53):

- **automatisiert geprüft (Test X)**: ein Testlauf prüft es ohne Mitwirkung eines Menschen. Läuft der Test nur mit
  Bildschirm, steht der Beleg dabei (Lauf, Datum).
- **von einem Menschen geprüft (wer, wann)**: Das hat **niemand** getan. Kein Punkt dieses Berichts steht in diesem
  Zustand.
- **nicht geprüft (Grund)**: nicht ausgeführt, nicht ausführbar oder nur an einer Attrappe geprüft. „Nicht geprüft“ ist
  nie „bestanden“.

Zeilen, die als „Entscheidung, kein Prüfpunkt“ oder „kein Prüfpunkt“ gekennzeichnet sind (Vorentscheidungen,
Bericht über sich selbst), sind keine Prüfpunkte und tragen deshalb keinen der drei Zustände. Die übrigen Tabellen
(Zahlen in Kap. 1, Einordnung der Grenzen in Kap. 7, Korpuszahlen in Kap. 8, Umstellungen in Kap. 9) sind Angaben zu den
Punkten und keine eigenen Prüfpunkte.

Ein Punkt, dessen Test auf diesem Rechner scheitert oder übersprungen wird, steht als „nicht geprüft“, nicht als
bestanden. Prüfer sind in diesem Feature Agenten (reviewer, security, qa); ihre Prüfung ersetzt keinen Menschen und wird
hier nicht als „von einem Menschen geprüft“ gezählt.

### Gesamtbild in wenigen Sätzen

Der Auslieferungsordner entsteht mit einem Befehl, enthält genau neun Dateien und ist gegen Positivliste, Quellen und
Prüfsumme geprüft. Die Hauptprobe am Paket (Start über `SkillShield.cmd`, Referenz-Ticket, Tresor, Fehlerfälle,
Ersatzprüfungen) ist in den gezielten Bildschirmläufen von T-5 und T-6 gelaufen und bis auf die unten genannten Punkte
grün. **Nicht erfüllt ist AK-31** („nach dem Gesamtlauf ist nur die Tresordatei neu“): Auf diesem Rechner legt der
Grafiktreiber Dateien im Wegwerf-Heim an, der Gesamttest der Hauptprobe scheitert deshalb in jedem Lauf mit Bildschirm;
der Nutzer hat das am 07.12.2026 als Grenze angenommen (Kap. 4, Punkt d). Die Zeitprüfung unter Last (AK-5) ist auf diesem
Rechner **nicht stabil**: Im ersten Vollauf von T-7 scheiterte sie einmal knapp (Kap. 1, Kap. 4 b1). Nicht geprüft sind
außerdem unter anderem die Netzfreigabe, die gesperrte Zwischenablage, „Datenträger voll“, symbolische Links, die Verständlichkeit der
Anleitung für Menschen und die Schwachstellenprüfung der Fremdbibliothek. Das Programm erkennt weiterhin **keine
Personennamen und keine Telefonnummern**; das steht in der Anleitung, in der Prüfliste und im Hinweis im Programm.

## 1. Zahlen: Tests je Modul (AK-21, AK-51)

**Vorher** (Ausgangsbuild vom 06.12.2026, `messung-t1.md` Kap. 1): core 7208, io 186 (10 übersprungen), vault 360,
ui 980 (6 übersprungen), app 175 (160 + 15); zusammen **8909 Tests, 0 Fehler, 16 übersprungen**.

**Stand vor T-7** (Auftrag der Hauptsitzung): 9115 Tests, 0 Fehler, 33 übersprungen.

**Nach T-7, eigener Build ohne Bildschirm** (`mvn -B clean verify`, `ui.headless=true`):

**Maßgeblich ist der letzte Lauf** (Durchlauf 2 von T-7): 07.12.2026, Ende 20:00, Dauer 43:19 min (Angabe des engineers aus seinem Log; das Log liegt nicht im Repository,
die Beginnzeit ist nicht belegt), Aufruf
`mvn -B clean verify` **ohne** `-Dmaven.test.failure.ignore`, `BUILD SUCCESS`. Wörtliche Surefire-Zeilen:

| Modul | Ausführung | Zeile |
|-------|------------|-------|
| core | default-test | `Tests run: 7223, Failures: 0, Errors: 0, Skipped: 0` |
| io | default-test | `Tests run: 186, Failures: 0, Errors: 0, Skipped: 10` |
| vault | default-test | `Tests run: 360, Failures: 0, Errors: 0, Skipped: 0` |
| ui | default-test | `Tests run: 1017, Failures: 0, Errors: 0, Skipped: 6` |
| app | default-test | `Tests run: 297, Failures: 0, Errors: 0, Skipped: 0` |
| app | paket-bauen | `Tests run: 1, Failures: 0, Errors: 0, Skipped: 0` |
| app | jar-tests | `Tests run: 63, Failures: 0, Errors: 0, Skipped: 17` |
| **Summe** | | **9147 Tests, 0 Fehler, 0 Failures, 33 übersprungen (io 10, ui 6, app 17)** |

Differenz zum Stand vor T-7: **+32 neue Tests**, keine Umstellung der Zahl, keine Löschung: `ErsteSchritteTest` 16,
`ErsteSchritteBeispielTest` 9, `ErsteSchritteWaechterTest` 2, `DokumenteWiderspruchsfreiTest` 5. Gegenüber dem Ausgang
(8909, 16 übersprungen): +238 Tests aus T-1 bis T-7, die Zahl der Übersprungenen steigt um 17, weil die Szenarien mit
Fenster (`ErsatzpruefungenIT` 5, `FehlerfaelleIT` 5, `HauptprobeIT` 7) ohne Bildschirm übersprungen sind.

**Wichtig, ehrlich: Es gab in T-7 drei Vollläufe des engineers ohne Bildschirm**, dazu den vollen Bildschirmlauf der
Hauptsitzung (unten) und den Abnahmelauf von qa ohne Bildschirm, zusammen fünf. (1) Durchlauf 1, erster Lauf, ohne Option: `BUILD FAILURE`
(unten). (2) Durchlauf 1, zweiter Lauf, mit `-Dmaven.test.failure.ignore=true` (18:27 bis 19:10, 43:19 min laut Log; die gleiche Dauer wie in Lauf 3 ist Zufall, beide Logs nennen 43:19): Zeilen wie in der
Tabelle, aber `app default-test` 296 statt 297; **„BUILD SUCCESS“ belegt dort allein nichts**, weil die Option Fehler
nicht abbrechen lässt; maßgeblich waren die Zeilen mit `Failures: 0`. (3) Durchlauf 2, ohne Option, `BUILD SUCCESS`
(Tabelle oben). Der **erste** Lauf von T-7 (`mvn -B clean verify` ohne die Option, Dauer 35:43 min) endete mit
`BUILD FAILURE` im Modul core, danach liefen io, vault, ui und app nicht. Gescheitert war
`LaufzeitUnterLastTest.stellvertreter_bestehenDreimalHintereinanderBeiVollerLastAllerKerne` mit der Meldung „Pfad eine
Million, Scanner: langsamer als die Kalibrierung in allen 3 Versuchen, bester Lauf=905 ms, Kalibrierung=13 ms,
Faktor=63.8, Zuschlag=50 ms“ (Grenze 63,8 × 13 + 50 = 879 ms, gemessen 905 ms). Core-Zeile dieses Laufs:
`Tests run: 7223, Failures: 1, Errors: 0, Skipped: 0`. In den beiden späteren Läufen (2 und 3) bestand derselbe
Test; im Lauf von Durchlauf 2 trat kein Ausreißer auf (core-Zeile oben). Das ist die
bekannte Randlage der Zeitprüfung (Kap. 4, Punkt b); ob ein kurzer weiterer Java-Prozess des engineers (eine
Messung von etwa einer Sekunde) im ersten Lauf mitgespielt hat, ist **nicht belegt**. Der Fund ist also **nicht
erledigt, sondern ein Hinweis, dass der Nachweis aus AK-5 auf diesem Rechner nicht in jedem Vollauf besteht**. Der
zweite Lauf lief mit `-Dmaven.test.failure.ignore=true`, damit auch bei einem erneuten Ausreißer alle Module Zahlen
liefern; es trat kein Testfehler auf (`Failures: 0` in jeder Zeile).

Übersprungen sind ohne Bildschirm: io 10 (symbolische Links, Kap. 4, e), ui 6 (die Tests mit Fenster, V-12) und
app 17 (`HauptprobeIT` 7, `FehlerfaelleIT` 5, `ErsatzpruefungenIT` 5). **Ein übersprungener Test ist nicht
bestanden** (AK-21).

### Voller Bildschirmlauf: Zahlen je Modul, trägt die Hauptsitzung ein

**Eingetragen von der Hauptsitzung am 08.12.2026.** Lauf `mvn -B clean verify -Dui.headless=false` am 07.12.2026 mit
Ja des Nutzers, Dauer 46:20 min, Ausgang **`BUILD FAILURE`** im Modul `skillshield-app`. Belege:
`laeufe/t7-voll/`. Wörtliche Surefire-Zeilen:

| Modul | Ausführung | Zeile | übersprungen (Zahl) |
|-------|------------|-------|---------------------|
| core | default-test | `Tests run: 7223, Failures: 0, Errors: 0, Skipped: 0` | 0 |
| io | default-test | `Tests run: 186, Failures: 0, Errors: 0, Skipped: 10` | 10 |
| vault | default-test | `Tests run: 360, Failures: 0, Errors: 0, Skipped: 0` | 0 |
| ui | default-test | `Tests run: 1017, Failures: 0, Errors: 0, Skipped: 4` | 4 |
| app | default-test | `Tests run: 297, Failures: 0, Errors: 0, Skipped: 2` | 2 |
| app | paket-bauen | `Tests run: 1, Failures: 0, Errors: 0, Skipped: 0` | 0 |
| app | jar-tests | `Tests run: 63, Failures: 2, Errors: 0, Skipped: 3` | 3 |
| **Summe** | | **9147 Tests, 2 Failures, 0 Errors, 19 übersprungen** | 19 |

**Gescheitert sind zwei Tests, beide im Lauf `jar-tests`:**

1. `HauptprobeIT.nachAllenSzenarien_keinKlartextAusserhalb_nurDieTresordateiNeu_paketUndEchterBereichUnveraendert`
   (`HauptprobeIT.java:332`): Dateien des Grafiktreibers unter `AppData/Local/AMD/DX9Cache` im Wegwerf-Heim. Das ist
   der erwartete Punkt aus Kap. 4 (d); AK-31 bleibt nicht erfüllt.
2. **Neu, nicht erwartet:** `StartbareJarIT.auslieferungsordnerEnthaeltKeineTresordateiUndKeineZwischendatei`
   (`StartbareJarIT.java:117`). Der Test durchsucht den ganzen Ordner `target` nach Tresordateien und findet die
   Tresordateien der Probeläufe in ihren Wegwerf-Heimen unter `target/hauptprobe/<szenario>/heim/AppData/Local/SkillShield`.
   Diese Dateien entstehen dort planmäßig. Der Fehlschlag tritt nur auf, wenn die Szenarien mit Fenster im selben Lauf
   vor diesem Test laufen, also nur im vollen Lauf mit Bildschirm; ohne Bildschirm besteht der Test. Die Ursache liegt
   nach Einschätzung der Hauptsitzung im Test (Suchbereich zu weit), nicht im Programm; das ist **nicht** durch einen
   geänderten Test belegt. Die drei Durchläufe von T-7 waren verbraucht; der Nutzer hat am 07.12.2026 entschieden:
   „So abnehmen, als Grenze“. Der Punkt steht in Kap. 4 als Punkt m.

Alle übrigen Tests mit Fenster haben bestanden, darunter die sechs anderen Tests von `HauptprobeIT`, `FehlerfaelleIT`
(4) und `ErsatzpruefungenIT` (4 Tests bestanden, darunter die 3 Szenarien; 2 übersprungen). Die Ergebnisdateien der Szenarien enthalten keine Zeile
„nicht-geprueft“.

**Übersprungen (19), keiner davon ist bestanden:** io 10 (symbolische Links, Kap. 4 e); ui 4 und app `default-test` 2
(sechs Tests, die nur ohne Bildschirm laufen: „nur ohne Bildschirm“); app `jar-tests` 3 (`FehlerfaelleIT` gesperrte
Zwischenablage AK-32 j, `ErsatzpruefungenIT` Datenträger voll AK-37 und symbolische Links AK-38).

Der Zeittest unter Last (`LaufzeitUnterLastTest`, Kap. 4 b1) hat in diesem Lauf bestanden.

## 2. Die Mängelliste (AK-53): Punkte 1 bis 7

Die Mängelliste des Nutzers liegt nicht als Datei vor. Die Anforderung nummeriert nur Punkt 6 (Ersatzprüfungen) und
Punkt 7 (übrige bekannte Punkte) ausdrücklich. Die Zuordnung der Punkte 1 bis 5 folgt dem Aufbau der Anforderung und ist
eine **Annahme des engineers**.

| Punkt | Inhalt (nach der Anforderung) | Zustand |
|-------|-------------------------------|---------|
| 1 a | Bekannte Mängel aus den Reviews: AK-1 bis AK-4, AK-6, AK-7, AK-8 b, c | automatisiert geprüft (Tests je Zeile in Kap. 3); AK-5 und die Lücke in AK-6 stehen in Zeile 1 b und 1 c |
| 1 b | AK-5 (Zeitprüfung unter Last) | nicht geprüft (Grund: `LaufzeitUnterLastTest` scheiterte im ersten von fünf Vollläufen, Ursache ungeklärt; Kap. 3, Kap. 4 b1) |
| 1 c | AK-6, kurze Suchwörter an zwei von drei Stellen der Tresordatei | nicht geprüft (Grund: Kap. 4, Punkt a) |
| 1 d | AK-8 a und d (Import, ungenutzte Methode) | nicht geprüft (Grund: kein Test, nur Quelltextsicht; Kap. 3) |
| 2 a | Restpunkte, bewusst nicht behoben (AK-9) | nicht geprüft (Grund: bewusst nicht umgesetzt, Kap. 6) |
| 2 b | die zugehörigen Bestandstests (Tresor-Ablauf) | automatisiert geprüft (laufen unverändert grün im Build, Kap. 1) |
| 3 a | Auslieferung: AK-10 bis AK-16, AK-17 a, AK-18 a | automatisiert geprüft (`PaketBauSchritt`, `PaketInhaltIT`, `StartskriptOhneJavaIT`, `PomPluginlisteTest`, `HauptprobeIT`; Kap. 3) |
| 3 b | AK-17 b („Java zu alt“) | automatisiert geprüft (`StartskriptOhneJavaIT.javaZuAlt_…`, nur wenn ein altes Java im Suchpfad liegt; auf diesem Rechner liegt eins, Kap. 4 c) |
| 3 c | AK-18 b (Start von einer Netzfreigabe) | nicht geprüft (Grund: nicht automatisierbar) |
| 4 a | Nachweis am Paket: AK-19 bis AK-30, AK-32 a bis i | automatisiert geprüft (Bildschirmläufe von T-5 und T-6, Kap. 3) |
| 4 b | AK-31 | nicht geprüft (Grund: Grafiktreiber-Dateien im Wegwerf-Heim, Kap. 4 d; nicht erfüllt) |
| 4 c | AK-32 j | nicht geprüft (Grund: nur Attrappe) |
| 5 a | Anleitung, Einsatzgrenzen, Dokumente (AK-39 bis AK-47) | automatisiert geprüft (`ErsteSchritteTest`, `ErsteSchritteBeispielTest`, `ErsteSchritteWaechterTest`, `DokumenteWiderspruchsfreiTest`, `PaketInhaltIT`) |
| 5 b | AK-40 „Verständlichkeit für Menschen“; AK-46 b (`Plan.md`, von der Hauptsitzung) | nicht geprüft (Grund: Urteil eines Menschen bzw. nicht von T-7 geschrieben; Kap. 3) |
| 6 a | Ersatzprüfungen: AK-33, AK-34, AK-35 a (Bildunterschied), AK-36 a (Struktur), AK-44 | automatisiert geprüft (Kap. 3) |
| 6 b | AK-35 b Deutlichkeit, AK-36 b Anzeige, AK-37, AK-38 | nicht geprüft (Gründe: Kap. 3 und 4) |
| 7 a | Übrige bekannte Punkte (Oracle-Passwortlücke, zweite Stelle, Passwörter ohne Kontext, Benutzerkennungen, Grenzenlisten): ihre Aussage in der Anleitung | automatisiert geprüft (`ErsteSchritteTest`, `ErsteSchritteBeispielTest`; Kap. 7) |
| 7 b | dieselben Punkte als Schutz im Programm | nicht geprüft (Grund: nicht umgesetzt, bewusste Grenzen oder eigene Features) |

## 3. Alle Akzeptanzkriterien

Der Beleg „Lauf T-5/T-6“ meint die gezielten Bildschirmläufe der Hauptsitzung vom 07.12.2026 (`laeufe/t5-lauf1/`,
`laeufe/t6-lauf1/`; der Lauf von T-2 unter `laeufe/t2-lauf1/`). Der volle Bildschirmlauf (Kap. 1) hat diese Belege
wiederholt, mit zwei Fehlschlägen: `HauptprobeIT.nachAllenSzenarien_…` (AK-31) und `StartbareJarIT` (Kap. 4 m).

| AK | Zustand | Beleg und Einschränkung |
|----|---------|-------------------------|
| 1 | automatisiert geprüft | `ZeilenlaengeTest`: `Sitzung.java` 0 Zeilen über 120; **Ausnahmeliste A-1** (eingefroren, darf nur kleiner werden): 11 Zeilen in `Ipv4Recognizer` (1), `UrlRecognizer` (6), `KvNumberScanner` (3), `OdbcRegel` (1), weil dieses Feature keinen Erkenner ändert (AK-49, E-4) |
| 2 | automatisiert geprüft | `BegriffDialogLeerenTest` |
| 3 | automatisiert geprüft | `SwingDialogeFadenTest` |
| 4 | automatisiert geprüft | `BildschirmfristTest` (der Sonderfall „Dialog wird nie sichtbar“ scheitert nach der Frist), `BildschirmZeitgrenzeTest` (jede Testklasse mit Fenster trägt `@Timeout`); Lauf T-2 |
| 5 a | automatisiert geprüft | `LaufzeitvergleichTest`, `PathRecognizerUnixTest`, `BegriffeGrenzlastTest` (Vergleich statt fester Grenze, Gegenproben); Grenze der Prüfung: Kap. 4, Punkt b |
| 5 b | nicht geprüft (Grund: `LaufzeitUnterLastTest` scheiterte im ersten von fünf Vollläufen, Ursache ungeklärt) | der Nachweis „dreimal unter Last“ (`LaufzeitUnterLastTest`, 905 ms gegen 879 ms, Kap. 1, Kap. 4 b1) |
| 6 a | automatisiert geprüft | `BegriffeDateiTest` (`KLARTEXTE`, jeder Suchtext ab 8 Zeichen; Tests 6 → 8: zwei Gegenproben) |
| 6 b | nicht geprüft | kurze Wörter in der Tresordatei an zwei von drei Stellen, Gegenprobe am selben Tresor (Kap. 4, Punkt a) |
| 7 | automatisiert geprüft | gemeinsame Hilfsmethode in `BegriffeTestAufbau`, `SitzungBegriffeTest` (52 → 52 Tests), `BegriffeDateiTest`; Importe statt voll qualifizierter Namen |
| 8 a, d | nicht geprüft (kein Test) | Import in `BegriffeReferenzTicketTest` entfernt (8 → 8 Tests), ungenutzte Methode `kopf` in `PathRecognizerRelativEigenschaftTest` entfernt (14 → 14); nur Quelltextsicht, keine automatische Prüfung |
| 8 b | automatisiert geprüft | `TastaturTest` (`ALT_DOWN_MASK`, 34 → 34 Tests, Verhalten gleich) |
| 8 c | automatisiert geprüft | `KvFensterTest` (15 → 16 Tests): die Zusicherung vergleicht gegen den aus der Kontextwortliste berechneten Wert, Gegenprobe scheitert bei absichtlicher Änderung. Die 2-s-Grenze dort bleibt (Kap. 4, Punkt b) |
| 9 | nicht geprüft (Grund: bewusst nicht umgesetzt) | nicht umgesetzt; Begründung Kap. 6 |
| 10 | automatisiert geprüft | `PaketBauSchritt` (Ausführung `paket-bauen`), `PaketBauTest` |
| 11 | automatisiert geprüft | `PaketInhaltIT.ordnerEnthaeltGenauDiePositivliste_…` (neun Dateien: `skillshield.jar`, `SkillShield.cmd`, `Erste-Schritte.txt`, `Beispiel-Profil.txt`, drei Anleitungen, `Lizenz-FlatLaf.txt`, `Stand.txt`) |
| 12 | automatisiert geprüft | `PaketInhaltIT.nichtsGefaehrlichesImPaket_…`, `PaketInhaltIT.ausserDenDreiLangenAnleitungen_…` (jetzt auch für `Erste-Schritte.txt`) |
| 13 | automatisiert geprüft | `PaketInhaltIT.beispielprofil_…`, `BeispielprofilWaechterTest`; Fundliste `BEISPIELPROFIL` am Referenz-Ticket; Lauf T-5 (`HauptprobeIT.beispielprofil_…`) |
| 14 | automatisiert geprüft | `PaketInhaltIT.standDatei_…` |
| 15 | automatisiert geprüft | `PomPluginlisteTest`; Positivliste (Enforcer) unverändert; die Hauptsitzung hat die pom-Ergänzung eingetragen (Nachtrag T-4), kein neues Plugin |
| 16 | automatisiert geprüft | `ErsteSchritteTest.voraussetzungen_…` (Windows, Linux nicht unterstützt, Java 21, JRE, Installationsbefehl, Bildschirm, Netz, lokaler Ordner, `%LOCALAPPDATA%\SkillShield`) |
| 17 a | automatisiert geprüft | `StartskriptOhneJavaIT.keinJavaImSuchpfad_…` (Rückgabewert 1, „Java 21“, Installationsbefehl, keine JVM-Meldung) |
| 17 b | automatisiert geprüft | `StartskriptOhneJavaIT.javaZuAlt_…` (in beiden Vollläufen von T-7 ausgeführt, nicht übersprungen: auf diesem Rechner liegt JDK 17 im Suchpfad). Auf einem Rechner ohne altes Java wäre der Test übersprungen und der Punkt nicht geprüft (Kap. 4, Punkt c) |
| 18 a | automatisiert geprüft | `HauptprobeIT.hauptweg_…` aus `Test Ordner äöü`; Lauf T-5 |
| 18 b | nicht geprüft | Start von einer Netzfreigabe ist nicht automatisierbar; die Anleitung rät ab |
| 19 a | automatisiert geprüft | `HauptprobeIT.kontrollschritt_…` und Vergleich des echten Bereichs in `@AfterAll`; Lauf T-5 |
| 19 b | nicht geprüft | Verknüpfungen in `Probestart.echterPfad` werden aufgelöst (Kap. 4, Punkt d1) |
| 20 | automatisiert geprüft | Wächter unverändert grün (`QuelltextWaechterTest` in ui und app, `TestdatenWaechterTest`, Positivliste); `git diff er-t1-ausgang -- skillshield-core/src/main skillshield-io/src/main skillshield-vault/src/main skillshield-app/src/main` ist leer; `skillshield-ui/src/main` ändert sich nur durch T-2 und T-6 (Dialog, Hinweis, Statusleiste). Prüfung durch security-Agent: Nachtrag zu T-5, Punkt 5 (PASS Durchlauf 3) |
| 21 a | automatisiert geprüft | ohne Bildschirm „übersprungen“, nie bestanden (Kap. 1); gezielte Läufe mit Bildschirm in `laeufe/` |
| 21 b | nicht geprüft (Grund: der volle Lauf mit Bildschirm ist gelaufen und gezählt, aber nicht grün) | Lauf vom 07.12.2026: 9147 Tests, 2 Failures, 19 übersprungen, `BUILD FAILURE` (Kap. 1); gescheitert sind `HauptprobeIT.nachAllenSzenarien_…` (Kap. 4 d) und `StartbareJarIT` (Kap. 4 m) |
| 22 bis 28 | automatisiert geprüft | `HauptprobeIT.hauptweg_…` (Schritte u. a. `fenster-titel`, `fokus-eingabefeld`, `einfuegen-zeichengleich`, `scan-fundliste`, `handarbeit`, `kopieren-nur-text`, `rueckuebersetzung-zeichengleich`); Lauf T-5 `laeufe/t5-lauf1/` (6 von 7 Tests bestanden, Kap. 4 d) |
| 29, 30 | automatisiert geprüft | `HauptprobeIT.neustart_…`, `ohneTresorFortfahren_perKnopf_…`, `ohneTresorFortfahren_mitEsc_…`; Lauf T-5. Der Rückgabewert 0 ist im direkten Start belegt; über das Skript ist er nicht sichtbar (A-4) |
| 31 | nicht geprüft (Grund: Grafiktreiber-Dateien im Wegwerf-Heim) | **AK-31 ist nicht erfüllt.** `HauptprobeIT.nachAllenSzenarien_…` scheitert auf diesem Rechner in jedem Lauf mit Bildschirm (Kap. 4, Punkt d). Vom Nutzer am 07.12.2026 als Grenze angenommen; kein vierter Durchlauf |
| 32 a bis i | automatisiert geprüft | `FehlerfaelleIT` (leer, Leerraum, zu lang, ohne Fund, Beenden und Zurücksetzen mit Abbrechen und Esc, Profil mit Fehler, Tresordatei beschädigt, Tresordatei fehlt); Lauf T-6 |
| 32 j | nicht geprüft | gesperrte Zwischenablage: nur Attrappe (`FehlerfaelleIT.zwischenablageGesperrt_nichtGeprueft`, übersprungen) |
| 33 | automatisiert geprüft | `ErsatzpruefungenIT` (Schritte `rueckfrage-lage-standard`, `rueckfrage-lage-mindestgroesse`), nach der Auslegung A-2 (Rückfrage sichtbar, im Bildschirm, Dialog bleibt dahinter); Lauf T-6 |
| 34 | automatisiert geprüft | `StatuszeileBreiteTest` (ohne Fenster), `ErsatzpruefungenIT` bei 100, 125 und 150 Prozent; Lauf T-6 |
| 35 a | automatisiert geprüft | Bildunterschied mit und ohne Fokus je Element der Tab-Folge (`ErsatzpruefungenIT`, Schritt `fokusrahmen`) |
| 35 b | nicht geprüft | ob der Rahmen für einen Menschen deutlich genug ist: Urteil eines Menschen |
| 36 a | automatisiert geprüft | Kürzelbuchstabe in der Beschriftung, Unterstreichungsindex, Alt+Kürzel löst aus (`alt-kuerzel-struktur`, `alt-kuerzel-ausloesen`) |
| 36 b | nicht geprüft | ob Windows die Unterstreichung erst nach Alt zeigt: Sache des Betriebssystems, nicht beurteilt |
| 37 | nicht geprüft | „Datenträger voll“ nur an der Attrappe (`TresorSchreibstelleTest`, `ErsatzpruefungenIT.datentraegerVoll_…`); ein echtes volles Ziel braucht Administratorrechte |
| 38 | nicht geprüft | 10 Tests zu symbolischen Links in `skillshield-io` übersprungen (Entwicklermodus aus); `ErsatzpruefungenIT.symbolischeLinks_weistNurAus_…` weist nur aus, ob sie anlegbar sind |
| 39 | automatisiert geprüft | `ErsteSchritteTest.gliederung_…` (acht Überschriften in der Reihenfolge von AK-39), `hoechstens900Woerter` (885 Wörter gezählt wie `wc -w`) |
| 40 a | automatisiert geprüft | `ErsteSchritteTest.keinFachwort_…` (Fachwortliste, Durchschnitt 8,2 Wörter je Satz bei 102 Sätzen, längster Satz 30 Wörter), `jedeAbkuerzungIstBeimErstenAuftretenErklaert` |
| 40 b | nicht geprüft | die Verständlichkeit selbst: Urteil eines Menschen. Niemand außer dem engineer hat die Anleitung gelesen |
| 41 | automatisiert geprüft | `ErsteSchritteBeispielTest.jedesBeispielDerAnleitung_…` (8 Beispiele, zeichengleich), Gegenproben für falsche Beispiele |
| 42 | automatisiert geprüft | Stichworte (1) bis (9): `ErsteSchritteTest.einsatzgrenzen_…`; Beispiele zu (1) bis (6): `ErsteSchritteBeispielTest.grenzen1Bis4_…`, `grenze5_…`, `grenze6_…`; (7) bis (9) ohne Scan-Beispiel. G-Listen-Abgleich: Kap. 7 |
| 43 | automatisiert geprüft | `ErsteSchritteTest.pruefliste_…` (7 Fragen, höchstens 8, alle Stichworte aus AK-43) |
| 44 | automatisiert geprüft | `Texte.HINWEIS_VOR_KOPIEREN` im Programm; `ErsatzpruefungenIT` (Schritte `hinweis-bereich-3`, `hinweis-nach-scan`), `StatuszeileBreiteTest`; `FokusreihenfolgeTest`, `TastaturTest` unverändert in der Aussage; Lauf T-6 |
| 45 | automatisiert geprüft | `ErsteSchritteTest.jedesZitatDerAnleitungStehtWortgleichInTexte_…` (alle Zitate in „…“, sieben Pflichtmeldungen); „Eingabe zu lang“ gibt es im Programm nicht, zitiert ist der wörtliche Text (P-1) |
| 46 a | automatisiert geprüft | `DokumenteWiderspruchsfreiTest` (README: eine Schreibstelle, neun Dateien, aktuelle Erkennungsliste) |
| 46 b | nicht geprüft (nicht Teil von T-7) | `Plan.md`, Nachtrag vom 07.12.2026: von der Hauptsitzung geschrieben; der engineer hat es nur gelesen. `DokumenteWiderspruchsfreiTest` prüft, dass der Nachtrag Tresor, Profile und eigene Begriffe als umgesetzt nennt |
| 46 c | automatisiert geprüft | `DokumenteWiderspruchsfreiTest` (`sichtpruefung.md`: Kopfvermerk „Überholt“, S-14 nennt die Tresordatei) |
| 46 d | automatisiert geprüft | `DokumenteWiderspruchsfreiTest` (`profil-anleitung.md`, Abschnitt 12: `::1` und „Benutzerkennungen in Verbindungen bleiben stehen“); `ProfilAnleitungTest`, `ServerGesamtTest` unverändert grün |
| 47 | automatisiert geprüft | `PaketInhaltIT.anleitungenUndBeispielprofil_…` (fünf Quellen byte-gleich), `PaketBauTest` |
| 48 | automatisiert geprüft | `ReferenzTicketStandTest` (drei Fundlisten unverändert), `HauptprobeIT` am Paket (Fundliste im Fenster); `git diff er-t1-ausgang` auf `src/main` von core, io, vault, app leer |
| 49 | automatisiert geprüft | `KorpusZahlenTest` und die eingefrorenen Korpustests; Zahlen: Kap. 8 |
| 50 | automatisiert geprüft | Roundtrip-Fuzz-Test und Referenz-Ticket (`HauptprobeIT`: `rueckuebersetzung-zeichengleich`); Lauf T-5 |
| 51 | automatisiert geprüft | Zahlen Kap. 1; Umstellungen Kap. 9 |
| 52 a | automatisiert geprüft | Wächter unverändert grün; kein Netzwerk-Code (`QuelltextWaechterTest`); Prüfung durch security-Agenten in jedem Task (Nachträge T-5 und T-6) |
| 52 b | nicht geprüft | die bekannten Lücken aus Kap. 4 (d, e) |
| 53 | kein Prüfpunkt | dieser Bericht selbst, Kap. 2 bis 4 |
| 54 | kein Prüfpunkt | dieser Bericht selbst, Kap. 5 |
| 55 | nicht geprüft | `dependency-check`: vom Berechtigungssystem gesperrt. Es wurde nicht versucht, die Sperre zu umgehen (E-2). Der letzte dokumentierte Lauf (README, Stand 24.11.2026: 0 Befunde) gilt nicht für FlatLaf 3.6.1 im heutigen Paket als Nachweis dieses Features |

## 4. Nicht geprüft und bekannte Grenzen (je Punkt ein Zustand)

Jeder Punkt steht hier mit seinem einen Zustand. „Niedrig“ ist die Schwere, die der security-Prüfer genannt hat.

| Nr | Punkt | Zustand |
|----|-------|---------|
| a | **T-2, security niedrig:** Die Suche nach kurzen Wörtern in der Tresordatei ist nur an einer von drei Stellen vollständig; die Gegenprobe nutzt denselben Tresor. Ein kurzes Wort könnte an den anderen zwei Stellen einen Klartext in der Datei verdecken oder zufällig treffen. | nicht geprüft (Grund: an zwei von drei Stellen fehlt die vollständige Suche, die Gegenprobe prüft nicht gegen einen zweiten Tresor) |
| b | **T-3, Grenze der Zeitprüfung:** Eine **gleichmäßige** Verlangsamung wird erst ab etwa Faktor 2 bis 4 erkannt (beim Scanner später, gemessen bis 51,7 bei K = 63,8; bei Pseudonymisierung und Rückübersetzung bestimmt der Zuschlag von 50 ms die Grenze). Gemeint ist der volle Build; **in einem Einzellauf ist die Prüfung etwa halb so empfindlich** (frische JVM). Entartetes Wachstum (quadratisch) wird dagegen strenger geprüft als vorher. Die Liste der **lastempfindlichen, nicht umgestellten Zeittests** steht in Kap. 10. | nicht geprüft (Grund: eine geringe gleichmäßige Verlangsamung wird nicht erkannt; angenommen von der Hauptsitzung, Nachtrag zu T-3) |
| b1 | **T-7, neu:** `LaufzeitUnterLastTest.stellvertreter_bestehenDreimalHintereinanderBeiVollerLastAllerKerne` scheiterte im ersten Vollauf von T-7 (Scanner, Pfad mit einer Million Zeichen: bester von drei Versuchen 905 ms, Grenze 879 ms) und bestand in den beiden folgenden Vollläufen des engineers, im vollen Bildschirmlauf und im Abnahmelauf von qa (insgesamt 1 von 5 gescheitert). Die Ursache ist nicht geklärt (Lastspitze, eine Randlage der Faktoren oder ein weiterer Prozess auf dem Rechner). Gemeldet an die Hauptsitzung; der Test ist **nicht** angepasst (Kern und T-3 sind nicht Umfang von T-7). | nicht geprüft für die Stabilität (Grund: `LaufzeitUnterLastTest` scheiterte im ersten von fünf Vollläufen, Ursache ungeklärt; die vier folgenden bestanden) |
| c | **T-4:** „Java zu alt“ (AK-17 b) ist nur geprüft, wenn ein Java vor 21 im PATH liegt; sonst übersprungen. | automatisiert geprüft (auf dem Entwicklungsrechner liegt JDK 17 im Suchpfad; auf einem Rechner ohne altes Java wäre der Test übersprungen) |
| d | **T-5, AK-31: nicht erfüllt, nicht geprüft; vom Nutzer am 07.12.2026 als Grenze angenommen.** Auf diesem Rechner legt der Grafiktreiber Dateien im Wegwerf-Heim an (`AppData/Local/AMD/DX9Cache`); `HauptprobeIT.nachAllenSzenarien_…` scheitert deshalb in jedem Lauf mit Bildschirm (`HauptprobeIT.java:332`). Dadurch in der Hauptprobe **nicht gelaufen**: (1) die Fallenordner sind leer, (2) kein `hs_err`-Absturzprotokoll, (3) Klartextsuche (Pflichtwerte und gemerkte Begriffe, UTF-8 und UTF-16) in Probeordner, Temp, Ausgaben und Heim, (4) die gesamte Umgebungsprüfung für `BEISPIELPROFIL`. In den T-6-Szenarien liefen diese Prüfungen über `Laufpruefung.umgebung` und waren grün; das ersetzt die Hauptprobe nicht. Vor dem Abbruch liefen und bestanden: Paketdateien byte-gleich, Dateiliste des Probeordners, `tresordatei-ohne-klartext`, Vergleich des echten Bereichs. Der Test wird nicht abgeschwächt und nicht abgeschaltet. | nicht geprüft (Grund: Grafiktreiber-Dateien im Wegwerf-Heim, Test scheitert) |
| d1 | **security niedrig:** `toRealPath()` folgt Verknüpfungen in `Probestart.echterPfad`. | nicht geprüft (Grund: bekannte Grenze, nicht behoben) |
| d2 | **security niedrig:** Der Zwischenablageverlauf von Windows (Win+V) kann erfundene Testtexte der Bildschirmläufe behalten. | nicht geprüft (Grund: nicht automatisierbar; der Verlauf ist vom Programm nicht leerbar, S-17) |
| d3 | **AK-18 Netzfreigabe:** Start von einer Netzfreigabe. | nicht geprüft (Grund: nicht automatisierbar) |
| e1 | **AK-32 j:** gesperrte Zwischenablage beim Beenden. | nicht geprüft (Grund: nur Attrappe; der Test ist übersprungen) |
| e2 | **AK-37:** „Datenträger voll“. | nicht geprüft (Grund: nur Attrappe; echtes volles Ziel braucht Administratorrechte) |
| e3 | **AK-38:** symbolische Links, 10 Tests in `skillshield-io` übersprungen. | nicht geprüft (Grund: Entwicklermodus aus, Einschalten braucht Administratorrechte) |
| e4 | **AK-35 „Deutlichkeit für Menschen“** und **AK-36 „Anzeige der Unterstreichung“**. | nicht geprüft (Grund: Urteil eines Menschen bzw. Sache des Betriebssystems) |
| e5 | **T-6, security niedrig:** Der eine Titelleisten-Klick (`Bedienung.fensterAktivieren`) kann ein fremdes Fenster treffen, das selbst „immer oben“ steht. Beschlossen: Klick nur mit „immer oben“, sonst „nicht geprüft“. | nicht geprüft (Grund: bekannte Grenze der Fensteraktivierung) |
| f | **AK-55:** `dependency-check` (OWASP, CVSS ab 7). | nicht geprüft (Grund: vom Berechtigungssystem gesperrt; nicht umgangen) |
| g1 | **Vorentscheidung E-1:** Java 21 wird vorausgesetzt; es gibt keine eigene Laufzeit im Paket. | Entscheidung, kein Prüfpunkt; wirkt auf AK-16 und AK-17 |
| g2 | **Vorentscheidung E-3:** Telefonnummern und Personennamen werden **nicht** erkannt (folgt nach dem Pilot). | Entscheidung, kein Prüfpunkt; steht in Anleitung, Prüfliste und im Hinweis im Programm |
| g3 | **Vorentscheidung E-4:** Die Oracle-Passwortlücke (`sqlplus` mit drei oder mehr Optionen, ganz in Anführungszeichen gesetzte Verbindungsangabe) ist ein eigenes Feature danach. | nicht geprüft (Grund: nicht behoben, der Erkenner wird in diesem Feature nicht geändert); steht in der Anleitung mit einem belegten Beispiel |
| h1 | **Merkposten:** `Szenarien.java` (ca. 1600 Zeilen) aufteilen. | nicht geprüft (Grund: nicht umgesetzt, Merkposten für später) |
| h2 | **Merkposten:** `Laufpruefung` und `HauptprobeIT.pruefeUmgebung` zusammenführen. | nicht geprüft (Grund: nicht umgesetzt, Merkposten für später; `pruefeUmgebung` ist wegen d nicht angefasst) |
| i | **AK-40 Verständlichkeit** der Erste-Schritte-Anleitung für Kolleginnen und Kollegen, die keine Entwickler sind. | nicht geprüft (Grund: Urteil eines Menschen; kein Pilot hat sie gelesen) |
| j | **S-9, S-12, S-13, S-17** und **Aussehen und Lesbarkeit** der Oberfläche (Kap. 5). | nicht geprüft (Grund: Wahrnehmung eines Menschen, echte Tastatur oder Screenreader) |
| k | **Platzhalter für den Ansprechpartner** in `Erste-Schritte.txt` („Name oder Postfach des Ansprechpartners hier eintragen“). | nicht geprüft (Grund: offen, der Platzhalter ist noch nicht ausgefüllt; das muss vor der Weitergabe geschehen, Entscheidung OF-2 des Nutzers) |
| l | **Freigaben in der KV** (Ziel-KI, DSB, ISB, Mitbestimmung, SmartScreen und AppLocker für das unsignierte Skript und die JAR). | nicht geprüft (Grund: nicht Teil dieses Features, Anforderung OF-3) |
| m | **Voller Bildschirmlauf, zweiter Fehlschlag:** `StartbareJarIT.auslieferungsordnerEnthaeltKeineTresordateiUndKeineZwischendatei` findet im vollen Lauf mit Bildschirm die Tresordateien der Probeläufe unter `target/hauptprobe` (Kap. 1). | nicht geprüft (Grund: Test scheitert im vollen Lauf mit Bildschirm; nicht behoben, vom Nutzer am 07.12.2026 als Grenze angenommen; ohne Bildschirm besteht er) |

## 5. Die 18 Punkte der Sichtprüfung (AK-54)

`docs/features/oberflaeche-mvp/sichtpruefung.md` ist durch diesen Bericht ersetzt (Kopfvermerk). Der Nutzer muss die
Liste nicht abarbeiten. Je Punkt ein Zustand; wo ein Punkt aus mehreren Teilen besteht, hat jeder Teil seine Zeile.

| Punkt | Inhalt | Zustand |
|-------|--------|---------|
| S-1 a | Start, Titel genau „SkillShield“, Cursor im Eingabefeld | automatisiert geprüft (`HauptprobeIT.hauptweg_…`: `fenster-titel`, `fokus-eingabefeld`, `launcher-java`; Lauf T-5) |
| S-1 b | Eingabeaufforderung schließt sich sofort | automatisiert geprüft (`StartketteIT.ueberSkript_…`: Prozessende des Skripts beobachtet; Aussehen nicht beurteilt) |
| S-1 c | ohne Java 21 ein Textfenster mit Installationsbefehl | automatisiert geprüft (`StartskriptOhneJavaIT.keinJavaImSuchpfad_…`; Textfenster selbst nicht gesehen, geprüft ist die Ausgabe) |
| S-2 a | Rückfrage mit „Ja“ und „Abbrechen“, Vorgabe „Abbrechen“, Esc | automatisiert geprüft (`FehlerfaelleIT.eingaben_…`: `zuruecksetzen-abbrechen`, `zuruecksetzen-esc`) |
| S-2 b | alle sichtbaren Beschriftungen auf Deutsch lesen | nicht geprüft (Urteil eines Menschen) |
| S-3 a | Größe, Layout, nichts verdeckt, bei 125 und 150 Prozent: Lage und Breite | automatisiert geprüft (`HauptPanelAufbauTest` 1024 × 738 und Mindestgröße ohne Überlappung, `StatuszeileBreiteTest`, `ErsatzpruefungenIT`) |
| S-3 b | Aussehen des Layouts | nicht geprüft (Aussehen und Lesbarkeit) |
| S-4 | Startzustand, Text ohne Fundstelle | automatisiert geprüft (`FehlerfaelleIT.eingaben_…`: `text-ohne-fund`; Startzustand in `HauptPanelAufbauTest`) |
| S-5 a | langer Text: „Scan läuft …“, Scannen gesperrt | automatisiert geprüft (ui-Tests `SitzungScanTest.waehrendDesScans…`, `ScanStarterTest`; `FehlerfaelleIT.eingaben_…`: `zu-lang`, `scan-nach-zu-lang`) |
| S-5 b | Fenster friert nie ein, kein „Keine Rückmeldung“ | nicht geprüft (Wahrnehmung am Bildschirm; geprüft ist nur, dass der Scan nicht auf dem Ereignis-Thread läuft) |
| S-6 a | Sicherheit als Wort, Buchstabentaste, Zellbearbeitung endet bei Fokuswechsel | automatisiert geprüft (`BeschriftungenTest`, `HauptPanelAblaufTest`, `TastaturTest`) |
| S-6 b | Kontrollkästchen ohne Farbe erkennbar | nicht geprüft (Aussehen und Lesbarkeit) |
| S-7 a | Fundstelle zeigen: Markierung ohne Fokus und ohne Textänderung | automatisiert geprüft (`HauptPanelAblaufTest.zeilenwahlMarkiertDieFundstelleOhneFokusUndOhneTextaenderung`) |
| S-7 b | Fundstelle ins Bild gescrollt (langer Text) | nicht geprüft (kein Test benannt) |
| S-8 a | nur mit der Tastatur bedienen, Tab-Folge, Kürzel | automatisiert geprüft (`FokusreihenfolgeTest`, `TastaturTest`, `ErsatzpruefungenIT`: `alt-kuerzel-ausloesen`) |
| S-8 b | Fokus an jedem Element: Bildunterschied mit und ohne Fokus | automatisiert geprüft (`ErsatzpruefungenIT`, Schritt `fokusrahmen`) |
| S-8 c | Fokus an jedem Element deutlich sichtbar | nicht geprüft (Urteil eines Menschen, Kap. 3, AK-35 b) |
| S-9 | Screenreader (NVDA, JAWS) | nicht geprüft (kein Screenreader; `ZugaenglichkeitTest` prüft nur die zugänglichen Namen) |
| S-10 | Beenden auf drei Wegen, Zwischenablage leer | automatisiert geprüft (`HauptFensterTest.schliessenKreuzUndAltF4…` mit Bildschirm, `FehlerfaelleIT.eingaben_…`: `beenden-abbrechen`, `HauptprobeIT.neustart_…`: Ja, Zwischenablage leer, Prozessende, Rückgabewert 0) |
| S-11 a | Strg+C in den Textfeldern, kopierter Ausschnitt wird beim Beenden geleert | automatisiert geprüft (`TextaktionenTest`, `ZwischenablageRegelTest.auchEinPerStrgCKopierterAusschnittWirdGeleert`) |
| S-11 b | Rechtsklick und Kontextmenü; Strg+C in der Tabelle kopiert nichts | nicht geprüft (kein Test benannt) |
| S-12 | AltGr-Eingaben auf deutscher Tastatur (auch über Remote-Desktop) | nicht geprüft (echte Tastatur nötig) |
| S-13 | gesperrte Zwischenablage, Dialog | nicht geprüft (nur Attrappe, Kap. 4, e1) |
| S-14 | Spuren auf der Platte | nicht geprüft (Grund: Gesamtprüfung `HauptprobeIT.nachAllenSzenarien_…` scheitert, Kap. 4 d; belegt sind nur die Spurenprüfungen der T-6-Szenarien über `Laufpruefung.umgebung`). Neu: S-14 nennt die Tresordatei als einzige erlaubte Spur |
| S-15 | Registry unverändert | nicht geprüft (`reg query` vor und nach wird nicht verglichen; `QuelltextWaechterTest` verbietet `java.util.prefs` im Produkt) |
| S-16 | Neustart merkt sich nichts | nicht geprüft (Fensterlage und -größe nach Neustart werden nicht verglichen; das Produkt speichert laut Quelltext-Wächter keine Einstellungen) |
| S-17 | Zwischenablageverlauf (Win+V) | nicht geprüft (bekannte Grenze, nicht automatisierbar) |
| S-18 a | Start aus einem Ordner mit Leerzeichen und Umlauten | automatisiert geprüft (`HauptprobeIT.hauptweg_…` aus `Test Ordner äöü`) |
| S-18 b | Start von einem Netzlaufwerk | nicht geprüft (nicht automatisierbar) |

## 6. AK-9: Restpunkte, bewusst nicht behoben

Zwei Anmerkungen des reviewers werden in diesem Feature **nicht** umgesetzt:

1. das **doppelte Lesen** nach Tresor-Handlungen,
2. die **doppelte Fehlerdialog-Logik** in `Begriffsliste` und `Sitzung`.

**Begründung:** Beides ist Produktcode im Tresor-Ablauf („Lesen vor Schreiben“). Das Verhalten ist heute richtig; eine
Umstellung hat ein Risiko und für die Anwender keinen Nutzen. Die vorhandenen Tests dazu bleiben grün und unverändert
(automatisiert geprüft: Build ohne Bildschirm, Kap. 1). Zustand: **nicht geprüft (Grund: bewusst nicht umgesetzt)**.

## 7. Einsatzgrenzen: Abgleich mit den G-Listen (AK-42)

Jede für Anwender relevante Grenze steht in `Erste-Schritte.txt` (Abschnitt „Was das Programm nicht für Sie erledigt“,
Punkt in Klammern) oder ist hier mit Grund als „nur Administratoren“ eingeordnet.

| Quelle | Grenze | Einordnung |
|--------|--------|------------|
| `geheimnisse-erkennung` G-1, G-2 | Passwörter ohne Kontextwort, nur Buchstaben, nur Ziffern | Anleitung, Punkt 4 (Beispiel belegt) |
| `geheimnisse-erkennung` G-3 | derselbe Wert an zweiter Stelle | Anleitung, Punkt 5 (Beispiel belegt) |
| `geheimnisse-erkennung` G-4, G-6 | URL mit Zugangsdaten, Oracle-Form mit Punkt: Struktur geht verloren, Passwort geschützt | nur Administratoren (Passwort ist geschützt; nur die Form der Platzhalter ändert sich) |
| `geheimnisse-erkennung` G-5, G-7, G-8, G-9, G-13, G-16 | nicht erfasste Aufrufformen, Satzzeichen am Wertende, Kontextwörter außerhalb der Liste, Werte mit `$`/`%`/`{`, Werte mit Leerzeichen, Hersteller-Tokens | Anleitung, Punkt 4 (Passwörter ohne Stichwort) deckt sie sinngemäß ab; die Prüfliste (Frage 4) fängt sie ab |
| `geheimnisse-erkennung` G-10 | Hashes bleiben | nur Administratoren (kein Geheimnis im Sinn der Regel; Fachbegriff) |
| `geheimnisse-erkennung` G-11, G-12 | Wert steht in der Fundtabelle im Klartext; Rückübersetzung schreibt Geheimnisse zurück | nur Administratoren (die Tabelle zeigt lokal, was ersetzt wird; kein Netz); G-12 ist die gewollte Umkehrbarkeit |
| `geheimnisse-erkennung` G-14, G-15, G-17 | mögliche Fehlalarme bei `ist`/`lautet`; Tresor speichert keine Geheimnisse; mehrzeilige Funde | nur Administratoren (Schutz geht vor; keine Wirkung auf die Bedienung) |
| `server-hosts-erkennung` G-1, G-5, G-10 | Server in URL, UNC-Pfad, Pfad, E-Mail ohne eigenen Platzhalter; Kurzname und FQDN verschiedene Platzhalter | nur Administratoren (Profil-Anleitung, Abschnitt 13; keine Lücke im Schutz) |
| `server-hosts-erkennung` G-2, G-3, G-4, G-12 | Zwei-Label-Namen, weitere Suffixe, Namen ohne Suffix, Nicht-ASCII-Namen | Anleitung, Punkt 6 (Servernamen ohne internes Suffix: nur mit Profil) |
| `server-hosts-erkennung` G-6, G-7, G-14, G-16, G-16a, G-16b, G-17, G-18 | Oracle ohne Port, Instanznamen, Standardnamen, ODBC-Besonderheiten, TNS, Passwort in Anführungszeichen mit `@` oder `/` | Anleitung, Punkt 4 (Oracle-Passwort bei `sqlplus` und in Anführungszeichen) und Punkt 6; Einzelheiten nur Administratoren (Profil-Anleitung, Abschnitt 13) |
| `server-hosts-erkennung` G-8, G-9, G-15 | kurze IPv6-Formen (`::1`), Zone, eingebettete IPv4 | nur Administratoren (neu in der Profil-Anleitung, Abschnitt 12, AK-46 d; eine Rufnummer eines Rechners, kein Personenbezug) |
| `server-hosts-erkennung` G-13 | ein Wert an zweiter Stelle ohne Kontext | Anleitung, Punkt 5 |
| `server-hosts-erkennung` (Nachtrag) | Benutzerkennungen in Verbindungen (`User Id=`) bleiben | Anleitung, Punkt 6 (Beispiel belegt); Profil-Anleitung, Abschnitt 12 |
| `eigene-begriffe` G-1 bis G-4, G-6 | nur ganze Einzelwörter, bis zum ersten Nicht-Wortzeichen, Begriff im früheren Fund, kein Wörterbuch, Schreibweisen | nur Administratoren und Fortgeschrittene (`Anleitung-Eigene-Begriffe.txt`); die Meldung „Nichts gemerkt.“ steht in der Anleitung |
| `eigene-begriffe` G-5, G-7, G-9 | gleichzeitige Programme, Eintrag gehört dem Programm, Wirkung ab dem nächsten Scan | nur Administratoren (`Anleitung-Eigene-Begriffe.txt`) |
| `eigene-begriffe` G-8 | ohne Tresor keine eigenen Begriffe, bei vergessenem Passwort Verlust | Anleitung, Abschnitt „Tresor beim Start“ und Meldung „Scan ohne eigene Begriffe.“ |
| `eigene-begriffe` G-10 | nur Text | Anleitung, Punkt 7 |
| `tresor-grundlage` G-4 | vergessenes Passwort heißt Inhalt verloren | Anleitung, Abschnitt „Tresor beim Start“ |
| `tresor-grundlage` G-10 | kein Sperren während der Sitzung | Anleitung, Punkt 8 („Der Tresor sperrt nicht von selbst“) |
| `tresor-grundlage` G-12 | je Benutzer und je Rechner, Passwort bei jedem Start | Anleitung, Abschnitt „Tresor beim Start“ („Bei jedem Start geben Sie es ein“) |
| `tresor-grundlage` G-1 bis G-3, G-5 bis G-9, G-11, G-14 | PBKDF2, Speicher, schwaches Passwort, erkennbare Datei, Raten außerhalb, Fehlversuche, Zurückspielen, gleichzeitige Programme, Iterationszahl, Normalform | nur Administratoren (`Anleitung-Tresor.txt`); für die tägliche Bedienung ohne Folge |
| Plan.md Kap. 7, 11 | kein Auto-Lock, kein zeitgesteuertes Leeren, kein Leak-Check | Anleitung, Punkte 5 und 8 |
| Plan.md Kap. 6, ruhende KV-Themen | Arzt-, Patienten-, Praxisnamen, ICD-10, Geburtsdaten, Postanschriften | Anleitung, Punkt 3 |
| Übersicht, Feature 6 und 7 | Telefon-, Fax-, Mobilnummern; Personennamen | Anleitung, Punkte 1 und 2; Prüfliste; Hinweis im Programm |
| Plan.md Kap. 9 | Dateien und Screenshots | Anleitung, Punkt 7 |
| `kvnr-bsnr-erkennung` u. a. (KV-Features) | Grenzen der KV-Nummern (Trenner, Kontextwörter, Datum mit Zahl) | nicht für diesen Einsatzzweck weiterentwickelt (Schwerpunkt IT-Tickets); in `README.md` zusammengefasst; die Anforderung nennt diese G-Listen als nicht vollständig gelesen |
| Plattform | nur Windows | Anleitung, Abschnitt „Voraussetzungen“ und Punkt 9 |

## 8. Funde und Fehlalarme: vorher und nachher (AK-48, AK-49, AK-50)

**Funde (AK-48):** `ReferenzTicketStandTest` prüft die drei Fassungen des Referenz-Tickets gegen die eingefrorenen Listen:
ohne Profil **9** Funde, mit Beispielprofil (Profil B) **19**, ohne Profil mit gemerktem `ArvisPro` **10**. Die Listen sind
unverändert; `skillshield-core/src/main`, `skillshield-io/src/main`, `skillshield-vault/src/main` und
`skillshield-app/src/main` sind gegenüber dem Tag `er-t1-ausgang` unverändert (`git diff` leer), ebenso
`skillshield-core/src/test/resources` und die Siegel des Kerns (`KernQuellenSiegelTest` ohne Nachtrag).

**Fehlalarme (AK-49):** `KorpusZahlenTest` hält je Korpus die Zahl der Sätze und der Funde fest (Verfahren in
`messung-t1.md` Kap. 7). Die Tests sind im Build ohne Bildschirm grün; die Zahlen nachher sind gleich den Zahlen vorher:

| Korpus | Sätze | Funde `standard()` | mit Profil A | mit Profil B | vorher gleich nachher |
|--------|------:|--------------------|-------------:|-------------:|-----------------------|
| `geheimnis/negativkorpus.txt` | 372 | 26 (PFAD 19, URL 7) | 26 | 36 | ja |
| `profil/negativkorpus.txt` | 380 | 0 | 0 | 0 | ja |
| `server/negativkorpus.txt` | 386 | 7 (EMAIL 3, IP 1, PFAD 1, URL 2) | 7 | 16 | ja |
| `begriffe/begriffe-negativkorpus.txt` | 323 | 0 | 0 | 16 | ja |
| `geheimnis/verbindung-stichprobe.txt` | 195 | 87 | 88 | 119 | ja |
| `geheimnis/wortliste.txt` | 267 | 0 | 0 | 0 | ja |
| KV-Erkenner (feste Seeds) | erzeugt | 0 zusätzliche Funde | – | – | ja (Tests grün, Quelltext unverändert) |

Alle Zeilen sind der Bestand aus `messung-t1.md` Kap. 7; „vorher gleich nachher“ folgt daraus, dass `KorpusZahlenTest`
und die Korpus-Tests unverändert grün sind und die Korpora nach `git diff er-t1-ausgang` unverändert sind.

**Rückübersetzung (AK-50):** Roundtrip-Fuzz-Test und `ReferenzTicketStandTest` im Build grün; am Paket zeichengleich
(`HauptprobeIT`, Schritt `rueckuebersetzung-zeichengleich`, Lauf T-5).

## 9. Bestandstests, die sich geändert haben (AK-51)

Jede Änderung trägt im Quelltext den Marker „Umgestellt durch einsatzreife T-n“. Kein Test wurde gelockert, keine
Mindestzahl gesenkt, keine Zeitgrenze ohne den Mechanismus aus Kap. 1.5 des Plans verändert.

| Task | Test | Änderung | Tests vorher → nachher |
|------|------|----------|------------------------|
| T-2 | `HauptFensterTest`, `TresorDialogTest`, `BegriffDialogTest` | `@Timeout(60 s, SEPARATE_THREAD)`; in `BegriffDialogTest` die Frist über `Bildschirmfrist` | 3 → 3 (`BegriffDialogTest`), weitere unverändert |
| T-2 | `BegriffeDateiTest` | `KLARTEXTE`: Suchtexte ab 8 Zeichen, Importe; zwei Gegenproben neu | 6 → 8 |
| T-2 | `SitzungBegriffeTest`, `BegriffeTestAufbau` | gemeinsame Hilfsmethode „genau ein manueller Fund“ | 52 → 52 |
| T-2 | `BegriffeReferenzTicketTest` | ungenutzter Import entfernt | 8 → 8 |
| T-2 | `TastaturTest` | `ALT_MASK` entfernt | 34 → 34 |
| T-2 | `ProbenumgebungTest`, `StartketteIT`, `Laufzeitbild`, `messung-t1.md` (zwei Textstellen) | Korrekturen aus der Abnahme von T-1 (Nachtrag der Hauptsitzung) | unverändert |
| T-3 | `PathRecognizerUnixTest` | feste 2-s-Grenzen → `Laufzeitvergleich`; Gegenproben | 104 → 107 |
| T-3 | `BegriffeGrenzlastTest` | feste Grenzen → Referenzlauf | 4 → 4 |
| T-3 | `KvFensterTest` | Zusicherung gegen berechneten Wert; Gegenprobe | 15 → 16 |
| T-3 | `PathRecognizerRelativEigenschaftTest` | ungenutzte Methode `kopf` entfernt | 14 → 14 |
| T-4 | `Probenumgebung.loeschen`, `StartketteIT.Lauf`/`starte` | von `private` auf paketintern; Kindprozesse beenden | unverändert |
| T-5 | `StartketteIT`, `ProbeAgent`, `AgentJar`, `Probenumgebung`, `ReferenzTicketStand` (nur zusätzliche Lesemöglichkeit) | siehe Nachtrag zu T-5; Listen unverändert | unverändert |
| T-6 | `FokusreihenfolgeTest`, `ZugaenglichkeitTest`, `HauptPanelAufbauTest`, `HauptPanelProfilTest` | 5 → 7 Hinweistexte, `JLabel` → `Hinweistext` (gleiche Aussage) | unverändert |
| T-6 | `StatuszeileBreiteMessungTest`, `ProbeHilfenTest` | „60 breite Zeichen passen nicht“ → „alle Zustände passen“ (strenger); fünf → elf Szenarien mit Fenster | unverändert |
| T-7 | `PaketBauTest`, `PaketInhaltIT`, `PaketBauSchritt` | acht → neun Dateien (`Erste-Schritte.txt`), Quellenzuordnung 4 → 5, strenge Pflichtwertprüfung auch für `Erste-Schritte.txt` | `PaketBauTest` 9 → 9, `PaketInhaltIT` 11 → 11 (Zahl der Testmethoden gleich; Prüfumfang größer) |

## 10. Lastempfindliche, nicht umgestellte Zeittests

Aus dem Code neu ermittelt (Suche nach `assertTimeout`, `assertTimeoutPreemptively`, `@Timeout`, `Duration`, `nanoTime`
und Zeitkonstanten; Stand 07.12.2026). **Umgestellt** (Vergleich statt fester Grenze): `PathRecognizerUnixTest`,
`BegriffeGrenzlastTest`; die Zusicherung (nicht die Grenze) von `KvFensterTest` wurde berichtigt. **Nicht umgestellt und
lastempfindlich** (feste Grenze in Sekunden, scheitert bei stark ausgelastetem Rechner womöglich ohne Fehler im Produkt):

- **Kern, 2 s je Aufruf (`assertTimeoutPreemptively` oder Konstante `LIMIT`/`GRENZE`):** `KvFensterTest` (Grenze bleibt),
  `DatumGrenzlastTest` (zusätzlich 10 s Aufwärmen), `GeheimnisGrenzlastTest` (Wachstum, dazu 2 s je Aufruf),
  `GrenzlastTest` (2 s und 10 s), `ProfilGrenzlastTest` (2 s und 1 s), `ServerGrenzlastTest`, `ServerVorabMessungTest`,
  `ConflictResolverTest`, `FindingTest`, `EscapingRoundtripTest`, `PlaceholderSyntaxTest`, `PseudonymizerTest`,
  `PseudonymizerValidierungTest`, `ReidentifierTest`, `TextScannerKvnrRaenderTest`, `PathRecognizerAnfuehrungTest`,
  `PathRecognizerFileUriTest`, `PathRecognizerHostTest`, `PathRecognizerLaufwerkTest`, `PathRecognizerRelativTest`,
  `PathRecognizerUmgebungTest`, `PathRecognizerUncTest`, `IkRecognizerTest`, `KvSperrschriftTest`, `KvnrKontextTest`,
  `KvnrOhneKontextTest`, `KvnrRecognizerTest`, `LanrRecognizerTest`.
- **Kern, 1 s bis 2 s in Millisekunden oder Nanosekunden:** `BegriffeLaufzeitTest` (1 s Aufbau, 2 s Scan),
  `EigeneBegriffeFuzzTest`, `ProfilFuzzTest`, `ProfilLeserPruefstandTest` (je 1 s).
- **Vault:** `TresorAblaufTest` (5 s). **UI:** `GrosseMengenTest` (180 s).
- **Mit Bildschirm** tragen alle Tests mit Fenster `@Timeout` (60 s je Test, 5 Minuten je Szenario, höchstens 15 Minuten
  je Testmethode); sie sind gegen Hängen geschützt, nicht gegen Langsamkeit.

Vor T-3 war nur `PathRecognizerUnixTest` über 50 Prozent seiner Grenze (94 Prozent, `messung-t1.md` Kap. 5); alle
anderen lagen bei höchstens 34 Prozent. Die Grenze der neuen Prüfung steht in Kap. 4, Punkt b.

## 11. Zur Anleitung, zu Beispielen und zum Hinweis im Programm

- `docs/betrieb/erste-schritte.md`: acht Abschnitte in der Reihenfolge von AK-39, 885 Wörter, 102 Sätze, Durchschnitt 8,2
  Wörter je Satz, längster Satz 30 Wörter, 8 belegte Beispiele, 7 Prüffragen, 16 Zitate in „…“ (Namen von
  Schaltflächen und Dialogen, darunter die sieben Pflichtmeldungen aus AK-45); jedes Zitat steht wortgleich in `Texte`.
- Im Paket heißt sie `Erste-Schritte.txt` (byte-gleich zur Quelle, AK-47). Die Beispiele nutzen **keinen** Wert aus AK-26
  (strenge Prüfung nach AK-12, P-2); statt `Sommer2026!` steht ein anderes erfundenes Passwort.
- **Telefonbeispiel (Durchlauf 2):** Es nutzt `23125 123`, die letzten acht Ziffern eines Rufnummernblocks, den die
  Bundesnetzagentur für Film und Fernsehen vorgesehen hat. Die volle Nummer mit Vorwahl hat elf Ziffern und würde den
  Testdaten-Wächter (Ziffernkette ab neun Ziffern) auslösen. Deshalb steht die kürzere erfundene Form ohne Vorwahl da; der
  Wächter meldet sie nicht (`ErsteSchritteWaechterTest` grün), das Programm lässt sie unverändert (Beispiel zeichengleich).
- **Benutzerkennung in Verbindungen:** Die Anleitung sagt „ohne Profil nie ersetzt“. `ErsteSchritteBeispielTest.
  benutzerkennungInVerbindung_…` belegt beides: ohne Profil bleibt `User Id=svc_demo` stehen, mit dem Beispielprofil
  (`praefix = svc_` im Abschnitt `[KONTO]`) wird sie ersetzt; der Test prüft auch, dass Abschnitt 12 der Profil-Anleitung
  genau diesen Fall nennt.
- Der Hinweis im Programm ist `Texte.HINWEIS_VOR_KOPIEREN` („Prüfen Sie den Text vor dem Kopieren. Namen und
  Telefonnummern werden nicht automatisch erkannt.“) mit dem zugänglichen Namen „Hinweis vor dem Kopieren“ (Abweichung
  von Kap. 1.9 des Plans, angenommen laut Nachtrag zu T-6).
- Die Anleitung nennt ehrlich, dass in einer Oracle-Verbindung mit `sqlplus` und drei Optionen das Passwort im Klartext
  bleiben kann; das Beispiel ist belegt (`ErsteSchritteBeispielTest`).

## 12. Handarbeit aus AK-26 (a) und Pflichtliste (AK-26, AK-27)

Ohne Profil muss der Agent im Referenz-Ticket von Hand markieren oder merken (`ReferenzTicketStand.HANDARBEIT_OHNE_PROFIL`):
den Namen, die Rufnummer, das Domänenkonto mit Rückstrich, die Rolle, zwei AD-Gruppen, das Dienstkonto
`svc_abr_export`, den Servernamen `SRV-APP07`, `dbsrv-ora01`, das Schema `ABR_STAGE`, die Tabelle `T_EXPORT_QUEUE`; dazu
wird `ArvisPro` gemerkt. Mit dem Beispielprofil bleiben nur **drei** Werte von Hand: der Name, die Rufnummer und das
Domänenkonto mit Rückstrich (`HANDARBEIT_MIT_PROFIL`). Das ist der Beleg für die Einsatzgrenzen in der Anleitung (Punkte
1, 2 und 6). Die Fachbegriffe aus AK-27 (19 Werte) bleiben in beiden Varianten stehen (Lauf T-5).

## 13. Offene Punkte für die Weitergabe

1. Den Platzhalter für den Ansprechpartner in `Erste-Schritte.txt` ausfüllen (Kap. 4, k).
2. Erledigt am 07.12.2026: voller Bildschirmlauf durch die Hauptsitzung, Ergebnis in Kap. 1 (nicht grün, Kap. 4 d und m).
3. AK-55 (`dependency-check`) vom Nutzer ausführen lassen, wenn er das will (E-2).
4. Pilot mit kleinem Kreis, danach Telefonnummern, Oracle-Passwortlücke und Mitziehen gleicher Werte (Empfehlung der
   Anforderung).
5. Merkposten h1 und h2 (Kap. 4).
