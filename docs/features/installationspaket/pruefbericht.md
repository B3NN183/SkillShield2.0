# Prüfbericht `installationspaket`

Stand: 22.12.2026, nach T-5 (Dokumente abgleichen). Vom engineer vorbereitet, von qa zu vervollständigen. Grundlage:
`anforderung.md` (AK-1 bis AK-38), `architektur.md` (mit Abschnitt 12, Nachträge aus der Umsetzung), `messung-t1.txt`,
`texterkennung-soll.txt`, `skillshield-app/src/main/lizenzen/Lizenzen.txt` und `.../texterkennung/QUELLEN.txt`. Alle
Beispiele und Namen sind erfunden. Dieser Bericht gibt keine Rechtsauskunft.

## 0. Wie dieser Bericht zu lesen ist

- **Stand** heißt: durch einen Test belegt, nur am Code oder an den Dokumenten gelesen, von einem Menschen zu prüfen
  oder nicht geprüft.
- **Herkunft der Zahlen.** Zahlen mit dem Vermerk „T-4“ stammen aus dem vollen Lauf und der Abnahme von T-4. Zahlen mit
  dem Vermerk „T-5, gezielt“ stammen aus dem gezielten Lauf des engineers am 22.12.2026. **qa hat den vollen Lauf für T-5 am 22.12.2026
  ausgeführt (Abschnitt 2).** Für Tests, die der gezielte Lauf nicht enthält, gilt der volle Lauf.
- Alle Läufe waren ohne Bildschirm (`ui.headless=true`) und offline (`mvn -o`).

## 1. Ergebnis je Akzeptanzkriterium

| AK | Stand | Beleg |
|----|-------|-------|
| AK-1 eine ZIP, ein Ordner | durch Test belegt | `PaketInhaltIT` (genau eine `SkillShield-*.zip`, Name mit Version, alle Einträge unter `SkillShield/`), `PaketZipIT`. T-5, gezielt: grün. ZIP `SkillShield-0.1.0-SNAPSHOT.zip`, 267 Einträge |
| AK-2 Inhalt, Positivliste | durch Test belegt | `PaketInhaltIT` (12 Dateien und die Ordner `laufzeit`, `texterkennung`, `lizenzen`; `lib/jrt-fs.jar` als einzige JAR in `laufzeit`, siehe `architektur.md` Abschnitt 12), `PaketBauTest`. T-5, gezielt: grün |
| AK-3 nichts Gefährliches | durch Test belegt | `PaketInhaltIT` (keine Tresordatei, kein aktives Profil, kein Quelltext, keine Ticketzeile, kein Verweis). T-5, gezielt: grün |
| AK-4 Pfadlänge | durch Test belegt | `PaketInhaltIT` (höchstens 150 Zeichen). Messwert T-4: 64 Zeichen. T-5, gezielt: ZIP-Eintrag mit „SkillShield/“ davor 76 Zeichen, also 64 Zeichen darunter |
| AK-5 Prüfsummen | durch Test belegt | `PaketInhaltIT` (`Stand.txt` mit Version, Datum, SHA-256 der JAR, Java-Fassung 21.0.13, Tesseract 5.4.0, 29 Prüfsummen; `SkillShield-<Version>.zip.sha256.txt` stimmt mit der ZIP). T-5, gezielt: grün |
| AK-6 Paket nur aus geprüftem Build | nur am Code abgeleitet | Der Bau läuft nur im Test `PaketBauSchritt`; mit `-DskipTests` läuft kein Test, also entsteht keine ZIP. Ein Bau mit `-DskipTests` wurde **nicht** ausgeführt |
| AK-7 Bau lädt nichts, schreibt nur nach `target` | [L] durch Test belegt, [Prüfer] offen | [L] `PaketBauTest` (nur unter dem Ziel geschrieben, Quelle danach byte-gleich, synthetische Quellen). Der gezielte Lauf und der erste volle Lauf von T-5 liefen offline (`mvn -o`). [Prüfer] Dateiliste von `C:\Program Files\Tesseract-OCR` (Name, Größe, Zeit) vor und nach dem vollen Lauf am 22.12.2026 gleich. Bau offline (`mvn -o`). Den Benutzerordner hat qa nicht untersucht; Tests lesen und schreiben ihn nicht (Probeordner und Test-Heim). Ein SHA-256-Vergleich der echten Quelle wurde **nicht** ausgeführt |
| AK-8 fehlende Quelle | durch Test belegt | `PaketBauTest` (keine ZIP, Zeile „fehlt“, Abbruchsatz, falsche Prüfsumme scheitert und nennt den Teil, alter Ordner bleibt). Abweichung A-3 (Plan Abschnitt 8) |
| AK-9 keine neue Bibliothek, kein neues Plugin | durch Befehl und Test belegt | `git diff --stat 15fe84a` auf alle `pom.xml` und auf `skillshield-core/src/main`, `skillshield-vault/src/main`, `skillshield-ui/src/main`: leer. `PomPluginlisteTest` und die Enforcer-Positivliste: T-5, erster voller Lauf: `PomPluginlisteTest` 4 Tests, 0 Fehler (im Log des Laufs stehen die Enforcer-Regeln einschließlich `BannedDependencies` als „passed“) |
| AK-10 Start ohne installiertes Java | durch Test belegt | `PaketLaufzeitIT`, `StartketteIT`, `StartskriptUnvollstaendigIT`; Ausgabe „SkillShield benötigt eine grafische Oberfläche.“ mit Rückgabewert 2. T-5, erster voller Lauf: `PaketLaufzeitIT` 4, `StartketteIT` 6, `StartskriptUnvollstaendigIT` 6 Tests, 0 Fehler |
| AK-11 Laufzeit im Paket hat Vorrang | durch Test belegt | `StartketteIT`, `StartskriptUnvollstaendigIT` (kein Rückfall auf ein anderes Java). T-5, erster voller Lauf: `StartketteIT` 6, `StartskriptUnvollstaendigIT` 6 Tests, 0 Fehler |
| AK-12 Startoptionen unverändert | durch Test belegt | `StartketteIT.optionenAusStartskript` und das Skript-Test: genau vier Optionen, kein `-Xmx`, drei Variablen geleert. T-5, erster voller Lauf: `StartketteIT` 6 Tests, 0 Fehler |
| AK-13 Leerzeichen, Umlaute, Klammern | durch Test belegt | `PaketLaufzeitIT` und `PaketZipIT` (Probeordner `Test Ordner (äöü)`). T-5, erster voller Lauf: `PaketLaufzeitIT` 4, `PaketZipIT` 1 Test, 0 Fehler |
| AK-14 direkt aus der ZIP gestartet | durch Test belegt | `StartskriptUnvollstaendigIT` (Kopie nur der Startdatei: Textfenster, Rückgabewert 1, keine JVM-Meldung). T-5, erster voller Lauf: 6 Tests, 0 Fehler |
| AK-15 keine Administratorrechte | [L] durch Test belegt, [S] offen | [L] `PaketInhaltIT` (keine `.exe` und keine `.dll` mit dem Text „requireAdministrator“; die einzigen `.exe` liegen in `laufzeit/bin`, `keytool.exe` fehlt). Dienste und geplante Aufgaben sind nur durch die Positivliste ausgeschlossen, nicht eigens geprüft. [S] Entpacken und Start als Standardbenutzer: Sichtprüfung durch den Nutzer, nicht geprüft |
| AK-16 keine Installation, keine Registry | [L] durch Test belegt, [Prüfer] nicht geprüft | [L] `PaketInhaltIT` (kein Installationsprogramm, keine Verknüpfung). Am Code gelesen: kein Treffer für `java.util.prefs`. [Prüfer] Registry-Vergleich vorher und nachher: **nicht ausgeführt** (optional, Plan 11.5) |
| AK-17 kein Netz | durch Test belegt | Wächter `QuelltextWaechterTest` (ui 70, app 72) ohne neue Ausnahme; `SkillShield.cmd` ohne `where`, `winget`, `curl`, `powershell`, `http` (Skripttest). T-5, gezielt und im ersten vollen Lauf: Wächter grün (`LeseStellenTest` 42, `QuelltextWaechterTest` ui 70 und app 72, jeweils 0 Fehler) |
| AK-18 Bilder ohne getrennte Installation | durch Test belegt | `PaketLaufzeitIT` (PNG und JPEG mit dem Satz, Statuszeile „Datei geladen: Bild (PNG)“, Modulliste nur aus dem Programmordner), `PaketZipIT` (Probe in der entpackten ZIP). T-5, erster voller Lauf: `PaketLaufzeitIT` 4, `PaketZipIT` 1 Test, 0 Fehler |
| AK-19 Ort fest, relativ zum Programm | durch Test belegt | `BildLadeortIT` (Fallen in Umgebung, Eigenschaften, Arbeitsordner; `TESSDATA_PREFIX`), `OrtPruefungTest` im Modul io. T-5, erster voller Lauf: `BildLadeortIT` 3, `OrtPruefungTest` 23 Tests, 0 Fehler |
| AK-20 nur bei Bedarf | durch Test belegt | `BildNurBeiBedarfIT` (Zähler 0 ohne Bild). T-5, erster voller Lauf: 2 Tests, 0 Fehler |
| AK-21 Teil fehlt, Programm läuft weiter | durch Test belegt | `PaketLaufzeitIT` (Teil fehlt: M-24 oder M-25 ohne Pfad; zurücklegen: nächstes Bild wird gelesen). T-5, erster voller Lauf: 4 Tests, 0 Fehler |
| AK-22 Ort ohne Administratorrechte | durch Test belegt | `OrtPruefungTest`, `PaketLaufzeitIT` (Probeordner des angemeldeten Benutzers, schreibbar). Abweichung A-2 (Plan Abschnitt 8): Geprüft wird „normale Datei, nicht leer“. T-5, erster voller Lauf: `OrtPruefungTest` 23, `PaketLaufzeitIT` 4 Tests, 0 Fehler |
| AK-23 Versionen und Ergebnisgleichheit | durch Test belegt | `PaketInhaltIT` (die fünf Prüfsummen aus `messung-t2.txt`, alle 29 Prüfsummen in `Stand.txt`), `PaketLaufzeitIT` (Texte der Prüfbilder gleich `texterkennung-alt.txt`). Fassung der Modelle „Standard“ ist nicht belegt (A-4). T-5, erster voller Lauf: `PaketInhaltIT` 30 (1 übersprungen), `PaketLaufzeitIT` 4 Tests, 0 Fehler |
| AK-24 Rückfrage bleibt | durch Test belegt | `PaketLaufzeitIT` (Attrappe der Dialoge, Rückfrage vor „Für KI kopieren“), bestehende Tests der Rückfrage unverändert. T-5, erster voller Lauf: `PaketLaufzeitIT` 4 Tests, 0 Fehler |
| AK-25 Programmordner bleibt unverändert | durch Test belegt | `PaketLaufzeitIT`, `PaketZipIT` (Namen, Größen, SHA-256 vorher und nachher gleich). T-5, erster voller Lauf: `PaketLaufzeitIT` 4, `PaketZipIT` 1 Test, 0 Fehler |
| AK-26 außerhalb nichts Neues | durch Test belegt | `PaketLaufzeitIT` (Fallen, Heim, Temp leer; Standard- und Fehlerausgabe leer), `SpurenfreiheitIT`. T-5, erster voller Lauf: `PaketLaufzeitIT` 4, `SpurenfreiheitIT` 12 Tests, 0 Fehler |
| AK-27 Lizenzübersicht | durch Test belegt | `PaketInhaltIT` (jede DLL, jede Bibliothek der Shade-Liste, die Laufzeit und die Modelle haben einen Eintrag in `Lizenzen.txt`). T-5, gezielt: grün |
| AK-28 Lizenztexte im Paket | durch Test belegt; Wortgleichheit nicht geprüft | `PaketInhaltIT` (jeder genannte Lizenztext liegt in `lizenzen/` oder `laufzeit/legal/`; `Lizenz-FlatLaf.txt` unverändert). Ob die Texte wortgleich mit den Projektseiten sind, ist **nicht geprüft** (Abschnitt 3) |
| AK-29 README nennt die neue Lage | durch Test belegt | `DokumenteWiderspruchsfreiTest.paket_readmeLizenztabelle…` (Tesseract mit `deu` und `eng` und die Java-Laufzeit „im Paket“, Version, Herkunft, Verweis auf `Lizenzen.txt`). T-5, gezielt: grün |
| AK-30 Liesmich | [L] durch Test belegt, [S] offen | [L] `PaketInhaltIT.liesmich_…` (höchstens 200 Wörter, Stichworte a bis h, Pfadsatz, Profildatei-Satz, Tresor bleibt erhalten). Liesmich: **168 Wörter** (T-5, nach der Änderung; T-4: 148). [S] Der Nutzer liest die Datei und startet danach ohne Hilfe: nicht geprüft |
| AK-31 Anwenderdokumente stimmen | durch Test belegt | `DokumenteWiderspruchsfreiTest.paket_keinDokumentNenntNochEinenVerbotenenSatz_AK31` (README, `docs/betrieb/*.md`, Plan.md mit Ausnahme der als „ersetzt“ gekennzeichneten Stelle). Fundstellen: Abschnitt 4. T-5, gezielt: grün |
| AK-32 Wortgrenze bleibt | durch Test belegt | `ErsteSchritteTest.hoechstens900Woerter`: `erste-schritte.md` hat **897 Wörter**; Byte-Gleichheit der Anleitungen im Paket mit den Quellen in `PaketInhaltIT` (auch `Liesmich.txt`). T-5, gezielt: grün |
| AK-33 IT-Anleitung für den Ersatzfall | durch Test belegt | `TexterkennungAnleitungTest` (Paket, Ort `texterkennung`, Versionen, `Stand.txt`, Pflege der Prüfsummen an zwei Stellen, Teil tauschen, Gütemessung, keine Installation mehr, Absturzberichte bleiben). Die Anleitung liegt nicht im Paket. T-5, gezielt: grün |
| AK-34 Erkennung unverändert | durch Test belegt | `PaketLaufzeitIT` (Referenz-Ticket und Beispieltext, Fundliste gleich `ReferenzTicketStand`), `ReferenzTicketStandTest`. Kein Erkenner geändert (`git diff` auf core leer). T-5, erster voller Lauf: `PaketLaufzeitIT` 4, `ReferenzTicketStandTest` 9 Tests, 0 Fehler |
| AK-35 bestehende Läufe gegen das Paket | Ersatz nach A-1, teilweise offen | `PaketLaufzeitIT` (Programmordner) und `PaketZipIT` (entpackte ZIP, byte-gleich zum Ordner). `ProbestartIT`, `StartketteIT`, `SpurenfreiheitIT` laufen gegen den Programmordner (T-5, erster voller Lauf: `ProbestartIT` 7, `StartketteIT` 6, `SpurenfreiheitIT` 12 Tests, 0 Fehler; `PaketLaufzeitIT` 4, `PaketZipIT` 1). `HauptprobeIT` und die Bildschirm-Szenarien: **übersprungen**, nicht gelaufen (Abschnitt 3) |
| AK-36 keine Pfade und Namen in Texten | durch Test belegt | `PaketInhaltIT.neueTexte_nennenKeinenPfadMitLaufwerk…` (Liesmich, Lizenzen, Stand, Skript, Lizenztexte), `DokumenteWiderspruchsfreiTest`. Die Dokumente nennen den Ort der Quelle des Baus („C:\Program Files\Tesseract-OCR\“) nur als Quelle des Baus, nicht als Ort der Anwender |
| AK-37 Größen und Dauer | gemessen | Abschnitt 5 |
| AK-38 Abnahme am sauberen Rechner | Ersatzbeleg; Sichtprüfung **nicht geprüft** | Ersatz: `PaketZipIT` (entpackte ZIP, Suchpfad nur `System32`, Laufzeit und DLLs aus dem Paket, Bild gelesen). Die Abnahme durch den Nutzer auf einem Rechner ohne Java und ohne Tesseract steht aus |

## 2. Ausgeführte Läufe

**T-5, gezielt (engineer, 22.12.2026, offline, ohne Bildschirm).** `mvn -B -o -pl skillshield-app clean`, dann
`mvn -B -o -pl skillshield-app -am verify -Dtest=<Liste> -Dsurefire.failIfNoSpecifiedTests=false` mit den Klassen
`DokumenteWiderspruchsfreiTest`, `ErsteSchritte*`, `DateiAnleitungTest`, `BildGrenzenDokumenteTest`,
`TexterkennungAnleitungTest`, `NameDokumenteTest`, `PdfDokumenteTest`, `OracleDokumenteTest`,
`DateiGrenzenVollstaendigTest`, `TresorAnleitungTest`, `BegriffeAnleitungTexteTest`, `BeispielprofilWaechterTest`,
`QuelltextWaechterTest`, `TestdatenWaechterTest`, `ZeilenlaengeTest`, `PaketBauSchritt`, `PaketBauTest`,
`PaketInhaltIT` und `PaketZipIT`. Ergebnis: BUILD SUCCESS. Im Modul ui liefen 73 Tests (Wächter), im Modul app im
ersten Durchgang 278 Tests (0 Fehler, 25 übersprungen, weil das Paket erst danach entsteht), in den zwei
Durchgängen danach je 278 (0 Fehler, 2 übersprungen). Davon: `DokumenteWiderspruchsfreiTest` 18, `ErsteSchritteTest` 16,
`ErsteSchritteBeispielTest` 10, `TexterkennungAnleitungTest` 10, `DateiAnleitungTest` 15,
`PaketInhaltIT` 30 (1 übersprungen: der Fall „Paket ohne Texterkennung“), `PaketZipIT` 1, `PaketBauSchritt` 1 (baute
das Paket in 18,4 s), `PaketBauTest` 28. Zwei Fehlschläge des ersten Versuchs (`bilder_keinDokument…` wegen der
Wendung „keine Bilder“ in `dateien-anleitung.md`, und die gebundene Schreibweise „Tesseract 5.4.0“ in der README) und
ein Fehlschlag von `PaketInhaltIT` (der Pfadsatz der Liesmich braucht „ganze Pfad“) sind im Text behoben, nicht in den
Tests.

**T-4 (Abnahme, voller Lauf; Zahlen aus T-4, nicht neu gemessen).** core 8339 (1 erlaubter Fehler
`LaufzeitUnterLastTest`, einzeln grün), io 2623 (20 übersprungen), vault 360, ui 1404 (6 übersprungen), app 438 + 1,
Integrationstests 140 (25 übersprungen), `SpurenfreiheitIT` 12.

**T-5 (Abnahme, erster voller Lauf, 22.12.2026, offline, ohne Bildschirm):** core 8339 (2 Fehler:
`LaufzeitUnterLastTest` (erlaubt) und `PathRecognizerUnixTest.ak49DreizehnAnfuehrungszeichenArtenMitUnixKoepfen`
(Zeitmessung bei Last, 3 ms Kalibrierung); beide einzeln grün, `PathRecognizerUnixTest` 206 Tests), io 2623
(20 übersprungen), vault 360, ui 1404 (6 übersprungen), app 445 + 1 (`paket-bauen`), Integrationstests 140
(25 übersprungen, keine zusätzliche), `SpurenfreiheitIT` 12, `ReferenzTicketStandTest` 9, `PaketZipIT` 1,
`PaketLaufzeitIT` 4. Bauzeit app 3:52. Die Abnahme hat diesen Lauf wegen des zweiten Fehlschlags mit FAIL bewertet.

**T-5 (Abnahme, zweiter voller Lauf, 22.12.2026, offline, ohne Bildschirm):** core 8339 (1 Fehler:
`LaufzeitUnterLastTest`, erlaubt, einzeln grün; `PathRecognizerUnixTest` 206 Tests grün, 77,6 s), Dauer core
1:09 h, io 2623 (20 übersprungen), vault 360, ui 1404 (6 übersprungen), app 445 + 1 (`paket-bauen`),
Integrationstests 140 (25 übersprungen, keine zusätzliche), `SpurenfreiheitIT` 12, `ReferenzTicketStandTest` 9,
`PaketZipIT` 1, `PaketLaufzeitIT` 4. Bauzeit app 3:49. Die Abnahme hat diesen Lauf mit PASS bewertet.
(Von der Hauptsitzung nach dem Bericht der Abnahme eingetragen.)

**Nicht ausgeführt:** `HauptprobeIT` und die Bildschirm-Szenarien. `PomPluginlisteTest` (4) und `LeseStellenTest` (42)
liefen im vollen Lauf grün.

## 3. Nicht geprüft

- **dependency-check** wurde nicht ausgeführt (Netz nötig, nicht Teil von `mvn verify`). Die nativen Teile (DLLs der
  Texterkennung, Java-Laufzeit) lassen sich damit ohnehin nicht auf bekannte Sicherheitslücken prüfen.
- **Darstellung am echten Bildschirm**, auch bei 125 % und 150 % Skalierung.
- **`HauptprobeIT` und die Bildschirm-Szenarien** sind übersprungen. Sie sind kompiliert, aber nicht gelaufen.
- **Echter Doppelklick auf einem frischen Windows ohne Java und ohne Tesseract** (AK-38, Sichtprüfung durch den
  Nutzer). Ersatz ist nur `PaketZipIT` mit Suchpfad `System32`. Auf dem Prüfrechner liegt Tesseract trotzdem unter
  `C:\Program Files`; belegt ist nur, dass es nicht geladen wird.
- **Andere ANSI-Zeichentabellen als Windows-1252.** Das Programm gibt den Modellpfad fest in Windows-1252 an Tesseract
  (`TesseractAnbindung`). Auf einem Rechner mit anderer Zeichentabelle kann schon ein Umlaut im Pfad scheitern. Ebenso
  ist nicht geprüft, wie `SkillShield.cmd` mit Zeichen außerhalb der Konsolen-Zeichentabelle im Pfad umgeht.
- **Entpacken mit dem Windows-Explorer.** `PaketZipIT` entpackt mit `java.util.zip`. Das Verhalten des Explorers
  (auch mit der Herkunftsmarkierung einer ZIP aus dem Netz, SmartScreen, Virenschutz) ist nicht geprüft.
- **Bau mit `-DskipTests`** wurde nicht ausgeführt (AK-6 ist nur am Code abgeleitet).
- **Wortgleichheit der Lizenztexte mit den Projektseiten.** Der Nutzer hat den Abruf erlaubt; die Hauptsitzung hat die
  Lizenztexte am 22.12.2026 von den Projektseiten geladen (Herkunft je Datei in `QUELLEN.txt`). Ein Vergleich mit den Projektseiten wurde nicht gemacht.
- **Rechtliche Bewertung** der Lizenzen und der Weitergabe. Das Projekt gibt keine Rechtsauskunft.
- Ob die Texte in `laufzeit/legal` die Microsoft-Dateien der Java-Laufzeit abdecken (`Lizenzen.txt`, Hinweis 7).
- **Netzverkehr** der nativen Teile, WER-Absturzberichte außerhalb der geprüften Ordner und ob `javaw.exe` aus dem
  `jlink`-Bild seine Signatur behält (wichtig für SmartScreen).
- AK-15 [S], AK-16 [Prüfer], AK-30 [S] und AK-7 [Prüfer] (siehe Tabelle).
- **Zeitmessende Tests** (`LaufzeitUnterLastTest`, `PathRecognizerUnixTest`) sind im vollen Lauf unter Last
  unzuverlässig, einzeln grün.
- **AK-7:** SHA-256-Vergleich der echten Quelle nicht ausgeführt.

## 4. Geänderte Dokumentstellen (AK-31)

| Datei | Stelle | Änderung |
|-------|--------|----------|
| `README.md` | „Stand und Schwerpunkt“, Punkt „Prüfbericht“ | Verweis auf diesen Bericht |
| `README.md` | „Auslieferung“ | ZIP, Prüfsummendatei, Aufbau (12 Dateien und 3 Ordner), Bau nur mit Quelle, `mvn -o clean verify`, „Weitergeben“ mit Hinweis auf die offene Entscheidung zu Copyleft-Teilen |
| `README.md` | „Programm starten“ | kein Java nötig; Entwickler mit `target\SkillShield\SkillShield.cmd` oder `java -jar`; `SkillShield.cmd` allein meldet „unvollständig“. Voraussetzung „Java 21 oder neuer“ und `winget` für die JRE entfallen |
| `README.md` | „Bilder“, Fremdkomponenten | Tesseract 5.4.0 und `jnidispatch.dll` im Paket (Ordner `texterkennung`), keine Rechte- und Besitzerprüfung, G-120 |
| `README.md` | „Bilder“, „Nicht geprüft“ | Doppelklick ohne Java und Tesseract, andere Zeichentabellen |
| `README.md` | „Barrierefreiheit“ | `jabswitch` liegt in `laufzeit\bin` |
| `README.md` | „Lizenzen von Fremdbibliotheken“ | Tesseract „im Paket“ mit Version und Herkunft, neue Zeile Java-Laufzeit, Zeile weitere DLLs, Verweis auf `Lizenzen.txt` und `QUELLEN.txt` (AK-29) |
| `README.md` | „Build-Plugins“ | Paketbau mit `jlink` und `java.util.zip` im vorhandenen Surefire-Schritt, ohne neues Plugin |
| `Plan.md` | Nachtrag 07.12.2026, Zeile „Auslieferung“ | als „ersetzt am 21.12.2026“ gekennzeichnet, nicht gelöscht |
| `Plan.md` | neuer Nachtrag 21.12.2026 | ZIP mit Laufzeit und Texterkennung, kein Installer, WiX nicht freigegeben, geänderte Prüfung (G-120, G-124), nicht geprüfte Punkte |
| `docs/betrieb/erste-schritte.md` | „Voraussetzungen“, „Start“ | Windows 64 Bit, kein Java, keine Installation; erst entpacken, dann doppelklicken. 897 Wörter |
| `docs/betrieb/dateien-anleitung.md` | „Bilder und Screenshots“ | Texterkennung gehört zum Programmordner, keine Installation, Pfadregel |
| `docs/betrieb/texterkennung-it-anleitung.md` | Einleitung, „Was am festen Ort liegen muss“, „Herkunft und Prüfsummen“, „Version wechseln oder Modelle tauschen“, „Läuft die Texterkennung?“, „Wenn etwas fehlt“, „Was nicht geprüft ist“ | im Paket, Ort `texterkennung`, `C:\Program Files\Tesseract-OCR\` nur noch als Quelle des Baus, Prüfsummen in `Stand.txt`, Teil tauschen in fünf Schritten, Pfadregel |
| `docs/betrieb/profil-anleitung.md` | Abschnitt 2, Ort | Profil liegt neben `skillshield.jar` im Programmordner `SkillShield` (Paket aus der ZIP); „App-Image“ und „Unterordner app“ entfallen und sind in `DokumenteWiderspruchsfreiTest` verboten |
| `docs/betrieb/liesmich.md` | ganze Datei (Quelle von `Liesmich.txt`) | Pfadsatz, Profildatei-Satz, Tresor bleibt beim Entfernen erhalten; 168 Wörter |
| `docs/features/oberflaeche-mvp/sichtpruefung.md` | „Vorbereitung“, S-1, S-18 | Start aus der entpackten ZIP, kein Java, Hinweis auf „direkt aus der ZIP“, ganzer Ordner statt zwei Dateien |
| `docs/features/einsatzreife/pruefbericht.md` | Kopf | Vermerk: `StartskriptOhneJavaIT` heißt jetzt `StartskriptUnvollstaendigIT`, Aussagen zu Java im Suchpfad gelten nicht mehr |
| `docs/features/installationspaket/architektur.md` | neuer Abschnitt 12 | `lib/jrt-fs.jar` als einzige JAR in `laufzeit`; 12 Dateien (nicht 13) im Programmordner |

Die Verweise auf die gelöschte Klasse `StartskriptOhneJavaIT` stehen sonst nur noch in abgeschlossenen
Feature-Unterlagen (`einsatzreife/architektur.md`, `messung-t1.md`, `laeufe/…`) und im Plan und in der Anforderung
dieses Features, wo sie die Umbenennung beschreiben.

## 5. Größen und Dauern (AK-37)

| Messwert | Wert | Herkunft |
|----------|------|----------|
| ZIP `SkillShield-0.1.0-SNAPSHOT.zip` | 77 819 350 Bytes (74,2 MiB) | T-4 (Abnahme) |
| ZIP, erster voller Lauf T-5 | 77 819 408 Bytes (74,2 MiB), SHA-256 `f4b97d06d65e9ac8d9bc1572fa7b71fe6e2718c1f88b20e3f136c004913ff7b0` (ändert sich bei jedem Bau) | T-5, erster voller Lauf (Abnahme) |
| ZIP, zweiter voller Lauf T-5 | 77 819 509 Bytes (74,2 MiB), SHA-256 `3f6f9d5e4fb040f40a4c7352ea4f38675fdd2a9451f14c35cab4f8061851bdbe` (ändert sich bei jedem Bau) | T-5, zweiter voller Lauf (Abnahme) |
| ZIP, Bau am 22.12.2026 nach den Änderungen von T-5 | 77 819 560 Bytes (74,2 MiB) | T-5, gezielt (die Dokumente sind länger) |
| Einträge der ZIP | 267 | T-4; T-5 gezielt: 267 |
| längster Pfad | 64 Zeichen unter `SkillShield/` | T-4; T-5 gezielt: 76 Zeichen mit „SkillShield/“ |
| `texterkennung` | 29 Dateien | T-4; T-5 gezielt: 26 DLLs, `jnidispatch.dll`, 2 Modelle |
| entpackter Ordner | 220 716 KiB nach `du` (rund 215,5 MiB) | T-5, erster voller Lauf; gezielt dieselbe Zahl |
| Bau von Laufzeit, Texterkennung und ZIP (`PaketBauSchritt`) | 13,9 s | T-5, erster voller Lauf (gezielt: 18,4 s) |
| `PaketZipIT` (Entpacken, Probe, Vergleich) | 5,6 s insgesamt | T-5, erster voller Lauf (gezielt: 7,6 s); die Dauer des Entpackens allein ist nicht einzeln gemessen |

## 6. Offene Entscheidung des Nutzers vor Weitergabe

Im Paket liegen Teile mit Copyleft-Lizenzen, weil die Texterkennung sie zum Laden braucht (`Lizenzen.txt`, Hinweis 6):

- `libjbig-0.dll` (JBIG-KIT, laut Projektangabe GPL; abgelegt ist der Text der GPL Fassung 2). `libtiff-6.dll` braucht sie
  zum Laden. SkillShield liest nur PNG und JPEG und verarbeitet keine JBIG-Daten.
- `libiconv-2.dll` (GNU libiconv 1.17, laut Projektangabe LGPL 2.1 oder neuer; am Quelltext nicht nachgeprüft).
- die GCC-Laufzeit `libgcc_s_seh-1.dll` und `libstdc++-6.dll` (GPL-3.0 mit GCC Runtime Library Exception 3.1).
- Teile der mingw-w64-Laufzeit in `libwinpthread-1.dll` (laut Text zum Teil LGPL 2.1 oder neuer).

Welche Pflichten daraus bei der Weitergabe folgen (zum Beispiel zum Quelltext), ist **nicht geprüft**. Das Projekt
gibt keine Rechtsauskunft. Der Nutzer entscheidet vor der Weitergabe des Pakets, ob diese Teile für die Weitergabe
innerhalb der KV annehmbar sind und wer das bestätigt. Die Belege stehen in
`skillshield-app/src/main/lizenzen/Lizenzen.txt` und `skillshield-app/src/main/lizenzen/texterkennung/QUELLEN.txt`.
Die Java-Laufzeit steht laut Projektangabe unter der GPL-2.0 mit Classpath Exception.

## 7. Nachprüfung am 27.12.2026 (Hauptsitzung, auf Auftrag des Nutzers)

Diese Prüfungen hat die Hauptsitzung selbst ausgeführt, nicht die Abnahme. Stand des Codes: unverändert seit T-5.

| Punkt | Ergebnis |
|---|---|
| AK-7: SHA-256 der Quelle `C:\Program Files\Tesseract-OCR` gegen `texterkennung-soll.txt` | 28 von 28 Dateien gleich (Größe und SHA-256). `jnidispatch.dll` stammt aus JNA, nicht aus der Quelle. |
| AK-6: Bau mit `mvn -o clean verify -DskipTests` | BUILD SUCCESS in 57 s; unter `skillshield-app/target` entsteht kein ZIP und kein Ordner `SkillShield`. |
| Entpacken mit dem Entpacker des Windows-Explorers (über `Shell.Application`) | 239 Dateien, byte-gleich zum Programmordner, 6,2 s. Kein Klick im Explorer-Fenster. |
| ZIP mit Internet-Markierung (Zone 3) | Die Markierung geht beim Entpacken auf alle Dateien über, auch auf `SkillShield.cmd`, `skillshield.jar`, `javaw.exe` und die DLLs. Eine Sicherheitswarnung beim Doppelklick ist damit zu erwarten; der Doppelklick selbst ist nicht ausgeführt. |
| AK-16: Registry vorher und nachher (Schlüssel unter `HKCU\Software`, Inhalt von `HKCU\Software\JavaSoft`) | gleich, über den ganzen Lauf mit Bildschirm hinweg. |
| Voller Lauf mit Bildschirm (`-Dui.headless=false`, 2:13 h) | core 8339 (1 Fehler: `LaufzeitUnterLastTest`, erlaubt), io 2623 (20 übersprungen), vault 360, ui 1404 (4 übersprungen), app 445 (2 übersprungen) + 1, Integrationstests 140 (2 Fehler, 11 übersprungen). |
| Bildschirm-Szenarien | `HauptprobeIT` 7 Tests gelaufen, 6 grün; `ErsatzpruefungenIT` 6 (2 übersprungen), darin 125 % und 150 % grün; `FehlerfaelleIT` 5 (1 übersprungen); `ProbestartIT` 7, `StartketteIT` 6, `PaketLaufzeitIT` 4, `PaketZipIT` 1, `SpurenfreiheitIT` 12 grün. |
| Die 2 Fehler im Lauf mit Bildschirm | Beide sind die am 07.12.2026 angenommenen Grenzen (einsatzreife, Prüfbericht Kap. 4 d und 4 m): `HauptprobeIT.nachAllenSzenarien_…` (der Grafiktreiber legt `AppData/Local/AMD/DX9Cache` im Wegwerf-Heim an) und `StartbareJarIT.auslieferungsordnerEnthaelt…` (findet die Tresordateien der Probeläufe unter `target/hauptprobe`). Kein neuer Fehlschlag. |

Weiter nicht geprüft: Wortgleichheit der Lizenztexte und dependency-check (Netzzugriff gesperrt), Start auf einem
Windows ohne Java und ohne Tesseract (AK-38), echter Doppelklick mit Sicherheitswarnung, andere Zeichentabellen als
Windows-1252, rechtliche Bewertung. Die Abschlussprüfung der Hauptprobe (Klartextsuche im Wegwerf-Heim) bricht wegen
der Treiberdateien weiter ab.
