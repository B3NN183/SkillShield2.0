# Messung T-1: Ausgangsstand und Vermutungen (`einsatzreife`)

Stand: 06.12.2026. Geschrieben vom engineer in T-1 (Durchlauf 1). Gemessen am Stand `037d46d` (Tag `er-t0-plan`; der
Produktcode ist der von `bcb57f7`, Tag `eb-t5-fokustest`). Ab der Abnahme von T-1 eingefroren (Plan Kap. 6.2). Alle
Daten sind erfunden; hier steht kein Wert aus dem Referenz-Ticket.

## 1. Ausgangsbuild (AK-51, AK-21)

`mvn -B clean verify` im Wurzelverzeichnis, ohne Bildschirm (`ui.headless=true`), vor jeder Änderung von T-1:
Beginn 13:48:34, Ende 14:26:31, **37:55 min**, `BUILD SUCCESS`. Reaktor: Core 30:18 min, IO 9 s, Vault 2:46 min, UI
4:32 min, App 9 s.

Wörtliche Surefire-Zusammenfassungen (Zeilen des Logs):

| Modul | Ausführung | Zeile |
|-------|------------|-------|
| core | default-test | `Tests run: 7208, Failures: 0, Errors: 0, Skipped: 0` |
| io | default-test | `Tests run: 186, Failures: 0, Errors: 0, Skipped: 10` |
| vault | default-test | `Tests run: 360, Failures: 0, Errors: 0, Skipped: 0` |
| ui | default-test | `Tests run: 980, Failures: 0, Errors: 0, Skipped: 6` |
| app | default-test | `Tests run: 160, Failures: 0, Errors: 0, Skipped: 0` |
| app | jar-tests | `Tests run: 15, Failures: 0, Errors: 0, Skipped: 0` |
| **Summe** | | **8909 Tests, 0 Fehler, 0 Failures, 16 übersprungen (io 10, ui 6, app 0)** |

Übersprungen (16), aus den Berichten `TEST-*.xml`:

- io (10, symbolische Links, V-5): `ProfilDateiTest` 2 (`symbolischerLink_insLeere_…`, `symbolischerLink_aufEineGueltigeDatei_…`),
  `TresorLesestelleTest` 2 (`symbolischerLinkAlsDatei_…`, `symbolischerLinkAlsOrdner_…`), `TresorPlattformMessungTest` 2
  (`v4_createNew_aufSymbolischenLink_…`), `TresorSchreibstelleTest` 4 (`tresorordnerIstEinSymbolischerLink_…`,
  `zielIstEinSymbolischerLink_…`, `reste_symbolischerLinkMitMusterBleibtUnberuehrt_…`,
  `elternordnerIstEinSymbolischerLink_…`).
- ui (6, Tests mit Fenster, V-12): `BegriffDialogTest` 2 (`mitBildschirm_merkenSchliessenIstAbbrechen_…`,
  `mitBildschirm_listeSchliessenSchreibtNichts_…`), `HauptFensterTest` 2 (`titelGroesseUndSchliessverhalten`,
  `schliessenKreuzUndAltF4RufenDenBeendenAblaufUndSchliessenNichts…`), `TresorDialogTest` 2
  (`mitBildschirm_startdialogSchliessenIstOhneTresorFortfahren`, `mitBildschirm_statuszeileSchliessenIstAbbrechen_…`).

Zahl je Modul vor T-1 (Bezug für AK-51 in T-7): core 7208, io 186, vault 360, ui 980, app 175 (160 + 15), zusammen 8909.

Stand nach T-1 (Durchlauf 2, `mvn -B clean verify`, 15:34 bis 16:13, 38:27 min, `BUILD SUCCESS`): core 7208 (0 übersprungen),
io 186 (10), vault 360 (0), ui 980 (6), app 204 = 183 `default-test` + 21 `jar-tests` (0), zusammen **8938**, 0 Fehler,
**16 übersprungen**. Differenz zum Ausgang: **+29 neue Tests**, keine Umstellung, keine Löschung
(`ReferenzTicketStandTest` 9, `KorpusZahlenTest` 6, `ProbenumgebungTest` 5, `StatuszeileBreiteMessungTest` 3,
`StartketteIT` 6). Im Lauf `jar-tests` gemessen (Durchlauf 1): `MESSUNG jlink-dauer-ms=2196`,
`skript-dauer-bis-ende-ms=440`, `direkterStart-dauer-ms=188 code=2`, `jdeps-module=java.base,java.desktop`,
`echterBereich vorhanden=false eintraege=0`.

## 2. Vermutungen V-1 bis V-12

| V | Ergebnis | Messung |
|---|----------|---------|
| V-1 | **bestätigt** | Das JDK 21.0.13 (Temurin) hat `jmods` und `jlink`; `jlink` baut das Laufzeitbild (Module `java.base`, `java.desktop`, `java.instrument`, `java.logging`) in **2,2 s** (Grenze 60 s). `--add-options` wirkt: `bild\bin\java.exe -XshowSettings:properties -version` zeigt `java.awt.headless = true` und `user.home = <Wegwerf-Heim>`. Das unveränderte `SkillShield.cmd` aus `Test Ordner äöü` (mit Leerzeichen und Umlauten) findet bei `PATH=<bild>\bin;System32` die `javaw.exe` des Bildes, startet sie (Rückgabewert des Skripts 0), der Agent meldet `ok heim`, `ok geladen`, `ok bild` (`java.home` ist das Bild), `ok launcher-javaw` (der Prozess ist `javaw.exe`), `ok kein-tresor`, `ok ende`; der Prozess endet. Dauer vom Skriptstart bis `ok ende`: **465 ms**. Direkter Start mit dem JDK: Rückgabewert **2**, 174 bis 206 ms. Der Rückfall aus 1.3 **gilt nicht**. Siehe Kap. 3 zu zwei Abweichungen im Agenten. |
| V-2 | **bestätigt, enger** | `jdeps --multi-release 21 --print-module-deps --ignore-missing-deps skillshield.jar` liefert `java.base,java.desktop` (`--list-deps` zusätzlich `java.datatransfer`, das `java.desktop` ohnehin verlangt). `jdk.unsupported` ist nicht nötig. Das Bild bekommt `java.base`, `java.desktop`, `java.instrument` (nötig für `-javaagent`) und `java.logging` (ausdrücklich genannt; die erste Fassung behauptete, es komme über `java.prefs` ohnehin mit, das ist **falsch**: `java --describe-module java.desktop` und `java.prefs` verlangen es nicht, belegt am 06.12.2026; in T-2 berichtigt, siehe „Nachtrag der Hauptsitzung zu T-2“, Punkt 1, in `architektur.md`); `StartketteIT` prüft, dass `jdeps` nichts außerhalb dieser Liste verlangt. |
| V-3 | **bestätigt** | Ohne Java im Suchpfad (`PATH=System32`, Eingabe aus leerer Datei, aus `Test Ordner äöü`): Rückgabewert **1**, Dauer **84 ms**, Text enthält „Java 21“ und `winget install EclipseAdoptium.Temurin.21.JRE`, kein „Exception“, kein „Error:“. `pause` hängt nicht (gibt die Zeile „Drücken Sie eine beliebige Taste“ aus und kehrt sofort zurück). In `System32` liegt weder `java.exe` noch `javaw.exe`. |
| V-4 | **widerlegt** | Es ist Java vor 21 installiert: `C:\Program Files\Microsoft\jdk-17.0.16.8-hotspot` (im `PATH` hinter dem JDK 21), `C:\Program Files\PDF24\jre` (17.0.17), `C:\Program Files (x86)\Android\openjdk\jdk-17.0.14`. Mit `PATH=<JDK 17>\bin;System32`: Rückgabewert **1**, 178 ms, Text „Die gefundene Java-Version ist zu alt. Gefunden wurde Java 17.0.16, gebraucht wird Java 21 oder neuer“ plus der winget-Befehl. AK-17 „zu alt“ ist auf diesem Rechner **automatisierbar**; der Test in T-4 muss `assumeTrue` auf ein vorhandenes Java vor 21 stellen (sonst „nicht geprüft“). |
| V-5 | **bestätigt** | `Files.createSymbolicLink` (Ordner und Datei) scheitert mit `FileSystemException … Dem Client fehlt ein erforderliches Recht` (Entwicklermodus aus). Im Ausgangsbuild: 10 übersprungene io-Tests. AK-38: „nicht geprüft (10 Tests)“. |
| V-6 | **bestätigt, mit Verschärfung** | Siehe Kap. 4. Erlaubte Zeichen im Profilnamen: Buchstaben (`Character.isLetter`, alle Schriften), Ziffern, Leerzeichen, Bindestrich; 1 bis 60 Codepoints. Breitestes Zeichen in der Schrift der Oberfläche (Segoe UI 12): U+102A mit 27 px (zum Vergleich `W` 11 px); ein Name aus 60 solchen Zeichen ist 1620 px breit und ein gültiger Profilname. Zeile 1 passt bei 900 px in allen Zuständen außer bei Profilnamen ab etwa 45 Zeichen `W` (60 × `W` ergibt allein für das Profil-Etikett 920 px, Zeile 1 insgesamt 1144 px bei verfügbaren 876 px). **Die „eigene Zeile“ aus 1.7 reicht für lange Namen nicht** (in eigener Zeile höchstens 45 × `W` bzw. 18 × das breiteste Zeichen). Zeile 2 (eigene Begriffe) passt in allen sechs Zuständen (frei für die Meldung mindestens 171 px). |
| V-7 | **bestätigt** | Der Hinweis „Prüfen Sie den Text vor dem Kopieren. Namen und Telefonnummern werden nicht automatisch erkannt.“ ist 550 px breit; bei 900 px Fensterbreite hat Bereich 3 innen 430 px (bei 884 px: 422 px) und der Text umbricht in **2 Zeilen** (auch mit 16 px zusätzlichem Rand), Zeilenhöhe 16 px. |
| V-8 | **bestätigt** | `ReferenzTicketStandTest`: ohne Profil **9** Funde; mit Profil B **19** (9 + 10 Profil-Funde, der Profil-Fund `dbsrv-ora01` in der Verbindungszeile entfällt); ohne Profil mit gemerktem `ArvisPro` **10** (9 + 1 `PROGRAMM`). Alle feldgleich zu den Listen der Vorgänger. |
| V-9 | siehe Kap. 5 | Inventar und Messung je Aufruf ohne Last. Nur `PathRecognizerUnixTest` liegt über 50 % seiner Grenze (94 %). |
| V-10 | **bestätigt** | `^.{121,}$` in `src/main/**/*.java`: **12** Zeilen (`Ipv4Recognizer` 1, `UrlRecognizer` 6, `KvNumberScanner` 3, `OdbcRegel` 1, `Sitzung` 1); `SkillShield.cmd` 2; `src/test/**/*.java` 124 Zeilen in 39 Dateien. |
| V-11 | **bestätigt** (Lesebefund) | In `SwingDialoge` rufen `begriffMerken`, `begriffeVerwalten` und `begriffEntfernenBestaetigt` ihre Anzeige direkt auf dem aufrufenden Faden (`merkenAnzeige.zeige`, `verwaltenAnzeige.zeige`, `anzeige.zeige`), wie `bestaetigt`; nur `fehler` verlagert auf den Ereignis-Thread (`invokeLater`). |
| V-12 | **bestätigt** | Mit Bildschirm laufen **6** Tests mit Fenster; ohne Bildschirm sind genau diese 6 übersprungen (Verteilung **2 / 2 / 2**: `BegriffDialogTest`, `HauptFensterTest`, `TresorDialogTest`; der Plan nannte 2 / 1 / 2 = 5 gefunden). Ausgangsstand 8909 Tests, 16 übersprungen (io 10, ui 6). |

## 3. Abweichungen und Befunde zur Startkette (an die Hauptsitzung)

1. **Der Agent prüft ohne Programm nur das Heim.** `SkillShield.cmd` ruft zur Versionsprüfung `java.exe -version` aus dem
   Ordner der gefundenen `javaw.exe` auf, also mit den Optionen des Laufzeitbildes und damit mit dem Agenten, aber ohne
   `-jar`. Dort fehlen die Programmklassen auf dem Klassenpfad (`NoClassDefFoundError` in `TresorProbe`); der Agent
   hätte den Prozess beendet, das Skript hätte „Java 21 wurde nicht gefunden“ gemeldet (Rückgabewert 1). Lösung: Fehlt
   `sun.java.command` (kein Programm), vergleicht `premain` nur `user.home` mit dem erwarteten Heim des Auftrags (und
   gegen das echte Heim; ohne Produktklassen) und endet bei Abweichung oder unlesbarem Auftrag mit `Runtime.halt(3)`,
   ohne etwas zu schreiben; sonst kehrt es zurück (belegt in `StartketteIT`: richtiges Heim Code 0, falsches Code 3).
   Wo ein Programm startet, gilt die volle Sicherung
   (Abbruch mit `Runtime.halt(3)` vor dem Produkt, belegt in `StartketteIT`). security bitte in T-5 ausdrücklich
   prüfen.
2. **Brücke `HeimSicherung`.** `TresorProbe.darfLaufen` ist paketintern (`de.skillshield.app`); der Agent steht im Paket
   `de.skillshield.app.paket`. Neue Testklasse `de.skillshield.app.HeimSicherung` (zwei Konstanten, `CODE_ABBRUCH` und `CODE_FEHLER`, und eine
   Methode `darfLaufen`, die nur an `TresorProbe` weitergibt; in T-2 berichtigt, siehe „Nachtrag der Hauptsitzung zu
   T-2“, Punkt 1, in `architektur.md`), keine
   Änderung an `TresorProbe` (Bestandstest-Hilfe, `TresorProbeSicherungTest`).
3. `AgentJar` enthält in T-1 `ProbeAgent`, `Probenumgebung`, `HeimSicherung`, `TresorProbe` (samt innerer Klassen); die
   Tresor-Testdaten und das Referenz-Ticket kommen erst mit T-5 hinein.
4. Der Start des Skripts mit `cmd.exe /d /s /c ""<Pfad>""` (statt `/c "<Pfad>"`) ist für Pfade mit Leerzeichen und
   Umlauten verlässlich; `/d` schaltet die AutoRun-Befehle der Registry ab.
5. Der Kontrollschritt aus 1.3 Punkt 4 (`TresorProbe einrichten` mit Bild und direktem Start) und `Probestart` / `Szenario`
   sind T-5; in T-1 gibt es den Metadaten-Schnappschuss des echten Bereichs und den Test „falsches Heim → Code 3“.
6. **Schnappschuss des echten Bereichs:** `Probenumgebung.echterBereich()` liest nur Namen, Größen und Änderungszeiten
   von `<user.home>\AppData\Local\SkillShield` (nie einen Inhalt, nichts angelegt). Befund auf diesem Rechner:
   siehe Kap. 7.

## 4. Statuszeile bei 900 px (V-6, V-7), Rohwerte

Gemessen mit `StatuszeileBreiteMessungTest` (echtes `HauptPanel` mit FlatLaf, ohne Fenster, `doLayout` rekursiv, Texte aus
`Texte`). Breiten in Pixeln, Schrift Segoe UI 12; „innen“ ist die Breite der Statusleiste ohne Rand (876 bei 900,
860 bei 884 als Inhaltsbreite eines Fensters mit Rahmen). Rechts steht fest die Zuordnungsanzeige (92 px) mit je 8 px
Abstand.

| Teil | Breite |
|------|-------:|
| Profil „Kein Profil geladen“ | 99 |
| „Ohne Profil fortgefahren“ | 129 |
| `profilGeladen("Beispiel-KV", 19, …)` | 307 |
| `profilFehlerhaft(10, true)` | 350 |
| `profilGeladen` mit 60 × `W` und 2000 Einträgen | 920 |
| `profilGeladen` mit 60 × U+102A und 2000 Einträgen | 1880 |
| Tresor „Kein Tresor eingerichtet“ / „Tresor gesperrt“ / „Tresor entsperrt“ / „Tresordatei nicht lesbar“ / „Ohne Tresor fortgefahren“ | 125 / 79 / 83 / 123 / 134 |
| Knopf „Tresor …“ | 75 |
| Zeile 2: `begriffeAngewendet(500)` / Knopf „Eigene Begriffe …“ | 103 / 121 |
| Zeile 2: „Eigene Begriffe werden nicht angewendet: <Grund>“ (fünf Gründe) | 304 bis 357 |

Ergebnis je Zeile bei 900 px (frei = verfügbar minus Zeile minus Zuordnung minus 16):

- Zeile 1, alle Zustände außer den beiden Namen mit 60 Zeichen: frei **181 bis 194** (in der echten Aufteilung mit den
  Spalten der zweiten Zeile; Zeile 1 für sich allein: Profil „geladenKurz“ mit Tresor „Ohne Tresor fortgefahren“ frei
  228). Passt.
- Zeile 1 mit `profilGeladen(60 × W)`: Zeile 1 allein 1144 bis 1153 px bei 876 px verfügbar: **passt nicht**,
  das Profil-Etikett überlappt die Zuordnungsanzeige.
- Zeile 2: in allen sechs Zuständen passt sie; frei für die Meldung 187 bis 441 (bei 884 px 171 bis 425).
- Höchste Namenslänge, damit das Profil-Etikett allein in einer Zeile passt (neben der Zuordnungsanzeige): bei 900 px
  **45** × `W` bzw. **18** × U+102A; bei 884 px 44 bzw. 17.

Folge für T-6: Der Plan (1.7) sieht bei Befund V-6 eine eigene Zeile für das Profil vor, „kein Kürzen, kein …“. Das
löst Namen bis etwa 45 Zeichen `W`, aber nicht Namen bis 60 Zeichen (der Profilleser erlaubt 60 Zeichen aus jeder
Schrift). Die Hauptsitzung muss in T-6 entscheiden (siehe Kap. 8).

## 5. Zeitprüfungen mit fester Grenze (V-9)

Inventar (Suche nach `assertTimeout`, `@Timeout`, `Duration`, `nanoTime`): 55 Testdateien mit Zeitbezug, davon 30
Testklassen im Kern mit einer festen Grenze von **2 s** je Aufruf (`assertTimeoutPreemptively`), `GrosseMengenTest` 180 s
(ui, `assertTimeout`), `TresorAblaufTest` 5 s (vault), `ProfilGrenzlastTest` zusätzlich 1 s (ein Aufruf). Mit Vergleich
statt fester Grenze: `BegriffeGrenzlastTest` (Median ≤ 1,25 × fester V-9-Wert + 50 ms, zusätzlich 2 s je Aufruf) und
`GeheimnisGrenzlastTest` (Wachstum, zusätzlich 2 s je Aufruf).

Messung je Aufruf ohne Last (die Test-Quelle wurde für die Messung im Scratchpad kopiert, jeder Aufruf von
`assertTimeoutPreemptively` mit einer zeitnehmenden Hülle versehen, Rechner sonst ruhig, alle zehn Klassen in einer
JVM; die Projektquellen sind unverändert). Grenze jeweils 2000 ms:

| Klasse | Aufrufe | größter Einzelaufruf | Anteil der Grenze |
|--------|--------:|---------------------:|------------------:|
| `PathRecognizerUnixTest` | 148 | **1882 ms** | **94 %** |
| `GeheimnisGrenzlastTest` | 414 | 684 ms | 34 % |
| `BegriffeGrenzlastTest` | 39 | 682 ms | 34 % |
| `PathRecognizerUmgebungTest` | 303 | 655 ms | 33 % |
| `ProfilGrenzlastTest` | 34 | 652 ms | 33 % |
| `PathRecognizerUncTest` | 60 | 633 ms | 32 % |
| `PathRecognizerRelativTest` | 180 | 583 ms | 29 % |
| `PathRecognizerHostTest` | 74 | 539 ms | 27 % |
| `PathRecognizerAnfuehrungTest` | 60 | 538 ms | 27 % |
| `PathRecognizerFileUriTest` | 67 | 392 ms | 20 % |

Die übrigen Klassen mit fester Grenze liegen schon als Summe einer ganzen Testmethode unter 50 % (Methodenzeiten aus den
Berichten: `ServerGrenzlastTest` 0,93 s, `DatumGrenzlastTest` 0,93 s, `GrenzlastTest` 0,74 s,
`PathRecognizerLaufwerkTest` 0,51 s, alle anderen unter 0,5 s; `GrosseMengenTest` 1,0 s von 180 s, `TresorAblaufTest`
0,4 s von 5 s), also je Aufruf erst recht.

Folge für T-3 (Plan 1.5, Punkt c): **keine weitere Klasse** über 50 % außer den beiden schon vorgesehenen
(`PathRecognizerUnixTest`, `BegriffeGrenzlastTest`); die Grenze „mehr als fünf Klassen: anhalten“ wird nicht erreicht.
Alle übrigen Zeittests bleiben und stehen im Bericht als „lastempfindlich, nicht umgestellt“ (alle Klassen der Liste
oben außer den beiden, dazu die Klassen mit 2-s-Grenze in `pseudonymize`, `recognizer/kv`, `conflict`, `model`).

## 6. Kopierte Prüfung „genau ein manueller Fund“ (für T-2, AK-7)

Sechs Kopien in zwei Klassen (Suche nach `genau ein manueller Fund`), alle von der Form
`assertEquals(1, … filter(… type().name().equals("TEXT") && start()==stelle[0] && end()==stelle[1]).count(), "…")`:

- `de.skillshield.ui.logik.BegriffeDateiTest`: 2 Kopien (Zeilen 307 und 327; Methoden
  `ak21_dateiVeraendert_meldungDesTresorsUnveraendert_dateiByteGleich_markierungBleibt_gesperrt` und
  `ak21_dateiNachDemEntsperrenGeloescht_nichtsWirdAngelegt_markierungBleibt`), in Form
  `z.fund().type().name().equals("TEXT")` über `s.zeilen()`.
- `de.skillshield.ui.logik.SitzungBegriffeTest`: 4 Kopien (Zeilen 790, 818, 869, 1009), in Form
  `f.type().name().equals("TEXT")` über `funde(s)`.

Voll qualifizierte Namen im Code von `BegriffeDateiTest`: `java.nio.charset.Charset` (Zeile 113) und
`java.util.ArrayList` (Zeile 216). Weitere Testdateien in `skillshield-ui` mit voll qualifizierten Namen im Code (Zahl
der Stellen, per Suche): `KlartextFreiheitOberflaecheTest` 37, `HtmlAbschaltungTest` 11, `SwingDialogeTest` 9,
`TresorTestAufbau` 8, `SitzungProfilTest` 7, `SwingAttrappen` 7, `SitzungBegriffeTest` 5, `BegriffeSwingAufbau` 5,
`HauptPanelProfilTest` 5, `LogikArchitekturTest` 5, `QuelltextWaechterTest` 5, `ZugaenglichkeitTest` 4; die Liste
„vom reviewer genannten“ Tests liegt dem engineer nicht vor.

Suchtexte in `BegriffeDateiTest.KLARTEXTE` unter 8 Zeichen (Kandidaten für AK-6): `HOST`, `KONTO`, `PROJEKT`, `BEGRIFF`,
`[HOST]`, `[KONTO]`, `Server`, `Konto`, `Projekt`, `wort =`, `anzeige`, `stufe`, `sicher`, `egal` (und `MARKE`, Länge
je nach Konstante).

## 7. Negativkorpora und Fehlalarme, Ausgangszahlen (AK-49)

Die Korpora sind durch eingefrorene Tests belegt. Ausgangswerte (Sätze/Fälle aus den `…_IST`-Konstanten der Tests,
Funde mit `TextScanner.standard()` und mit Profil A / B, gemessen von T-1; Zahl der Zeilen ohne Kommentarzeilen):

| Korpus | Sätze | Funde `standard()` (nach Typ) | mit Profil A | mit Profil B | Soll der eingefrorenen Tests |
|--------|------:|--------------------------------|-------------:|-------------:|------------------------------|
| `geheimnis/negativkorpus.txt` | 372 | 26 (PFAD 19, URL 7) | 26 | 36 | 0 PASSWORT- und TOKEN-Funde (`GeheimnisFehlalarmTest`); Grenzfälle 66; Generator 100 000 Sätze, 0 Funde |
| `profil/negativkorpus.txt` | 380 | 0 | 0 | 0 | 0 Profil-Funde (`ProfilFehlalarmTest`) |
| `server/negativkorpus.txt` | 386 | 7 (EMAIL 3, IP 1, PFAD 1, URL 2) | 7 | 16 | 0 Funde dieses Features; alt 7 (Korpus, gleich dem Standardwert), 10 (Grenzfälle 17); Generator 100 000 Texte (`ServerFehlalarmTest`, `ServerGeneratorTest`) |
| `begriffe/begriffe-negativkorpus.txt` | 323 | 0 | 0 | 16 | 0 eigene Funde; Positivkorpus 71 Fälle, Roundtrip-Generator 20 000 (`BegriffePruefstandTest`) |
| `geheimnis/verbindung-stichprobe.txt` | 195 | 87 (DBDIENST 33, EMAIL 3, HOST 31, IP 1, PFAD 11, URL 8) | 88 | 119 | Stichprobe der Verbindungsregel (`FqdnRegelTest`) |
| `geheimnis/wortliste.txt` | 267 | 0 | 0 | 0 | Siegel (`GeheimnisFehlalarmTest`) |
| KV-Erkenner (`KvTrennerFehlalarmTest`, `KvnrOhneKontextFehlalarmTest`, `VerbindungFehlalarmTest`, …) | erzeugt, feste Seeds | – | – | – | 0 zusätzliche Funde (AK-15/AK-16 der KV-Features) |

Die „Funde“-Spalten sind der Ausgangswert zum Vergleich in T-7. Der Zähler ist als Testklasse eingecheckt:
`skillshield-app/src/test/java/de/skillshield/app/paket/KorpusZahlenTest.java` (je Korpus eine Zusicherung der Form
`Sätze|Funde standard()|nach Typ|Profil A|Profil B`). Verfahren: Datei strikt als UTF-8 lesen, Zeilenenden auf LF,
Zeilen ohne führendes `#` und nicht leer sind Sätze, `\n` und `\t` im Text stehen für Zeilenumbruch und Tabulator
(wie `ProfilPruefstand.negativkorpus()`), jeder Satz einzeln mit `TextScanner.standard()` bzw. mit `ProfilScanner`
(Profil A / B aus `profil/profil-a.txt` und `profil-b.txt`) scannen und die Funde zählen. **Berichtigung gegenüber der
ersten Fassung dieser Tabelle:** Eine Hilfsmessung im Scratchpad hatte `\n` und `\t` nicht aufgelöst; die Zahlen für
`geheimnis` (vorher 30/40), `profil` (vorher 1) und `server` (vorher 10/19) waren deshalb falsch. Die jetzigen Werte
stimmen mit den Konstanten der Vorgängertests überein (`server`: alt 7; `profil`: 0 Funde). Die Korpora und Generatoren
sind eingefroren und bleiben unverändert.

Schnappschuss des echten Tresorordners (nur Metadaten, AK-19): siehe `MESSUNG echterBereich …` im Lauf von
`StartketteIT` (in der Messung: der Ordner `AppData\Local\SkillShield` des Benutzers **fehlt**; vor und nach dem Lauf
gleich).

## 8. Folgen für T-2 bis T-7

- **T-2:** AK-1 (Zeilenlänge) mit Ausnahmeliste wie A-1 (12 Zeilen, 11 in Erkennerdateien, 1 in `Sitzung.java`
  bestätigt). V-11 bestätigt: `SwingDialoge` braucht keine Codeänderung, nur Javadoc und den Test `SwingDialogeFadenTest`.
  Die sechs Fenster-Tests (2 / 2 / 2) bekommen `@Timeout`. Kopien der Prüfung „genau ein manueller Fund“: Kap. 6.
- **T-3:** Nur `PathRecognizerUnixTest` und `BegriffeGrenzlastTest` werden umgestellt; keine zusätzliche Klasse nach
  V-9. Messwerte ohne Last zur Bestimmung von K: größter Einzelaufruf 1882 ms in `PathRecognizerUnixTest` (Grenze
  2000 ms), alle anderen höchstens 684 ms.
- **T-4:** Das Paket entsteht ohne Fenster. `PomPluginlisteTest` und die pom-Änderung 1.2 wie geplant. AK-17 „zu alt“ ist
  automatisierbar (V-4): `StartskriptOhneJavaIT` stellt `PATH=<JDK 17>\bin;System32` (Suche im `PATH` nach `java.exe`
  mit Hauptversion kleiner als 21, sonst `assumeTrue`); gemessene Werte V-3/V-4 als Anhalt (84 und 178 ms).
- **T-5:** Der Rückfall aus 1.3 gilt **nicht**: `HAUPTWEG` läuft über `SkillShield.cmd` und das Laufzeitbild (jlink 2,2 s,
  Kette 465 ms ohne Fenster). Beachten: Der Agent prüft ohne Programm nur das Heim (Kap. 3, Punkt 1), `HeimSicherung` als
  Brücke, `cmd.exe /d /s /c ""<Pfad>""`, `AgentJar` um Tresor-Testdaten und Ticket erweitern, `Probestart`/`Szenario`
  aus `StartketteIT` herauslösen. Rückgabewert 2 ohne Bildschirm ist im direkten Start belegt.
- **T-6:** Die Statuszeile braucht bei langen Profilnamen mehr als die „eigene Zeile“ (Kap. 4): Entscheidung der
  Hauptsitzung nötig (zum Beispiel Name und Rest der Profilangabe auf zwei Etiketten oder zwei Zeilen verteilen, das
  Etikett mehrzeilig ohne HTML, oder eine Obergrenze der angezeigten Namenslänge, die den Profilleser betrifft und damit
  den Kern). Bei Namen bis 45 × `W` genügt die eigene Zeile. Zeile 2 und der Hinweis (2 Zeilen) brauchen bei 100 %
  keine Änderung am Layout. AK-38 „nicht geprüft (10 Tests)“.
- **T-7:** Zahlen je Modul vorher: Kap. 1; Korpuszahlen: Kap. 7; lastempfindliche, nicht umgestellte Zeittests: alle
  Klassen aus Kap. 5 außer den beiden umgestellten.
