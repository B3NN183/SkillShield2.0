# SkillShield 2.0 – Build und Voraussetzungen

Offline-Werkzeug zur umkehrbaren Pseudonymisierung (Fachliches und Architektur: [Plan.md](Plan.md),
Agentensteuerung: [CLAUDE.md](CLAUDE.md)). Diese Datei beschreibt, was zum Bauen und Prüfen nötig ist.

## Stand und Schwerpunkt (24.11.2026)

- **Einsatzzweck:** Der Schwerpunkt liegt auf internen IT-Tickets und Betriebsdokumentation. Sie werden
  pseudonymisiert, damit eine KI an Beispielen lernt, wie Tickets und Dokumentation geschrieben werden.
  Abrechnungsfälle sind vorerst nachrangig.
- **Was heute erkannt wird (Stand 11.12.2026):** Pfade, Webadressen, E-Mail-Adressen, IPv4- und IPv6-Adressen,
  Passwörter, Tokens und Schlüssel mit Kontextwort davor (und wenige eindeutige Formen ohne Kontext), Servernamen
  mit internem Suffix (`.local`, `.intern`, `.lan`, `.corp`, `.internal`), Host und Dienstname in Datenbank-
  Verbindungen (Oracle, ODBC), das Passwort in Oracle-Aufrufen wie `sqlplus benutzer/passwort@host:1521/dienst`
  (nur in den Schreibweisen der Profil-Anleitung, Punkt „Oracle-Aufrufe“, Grenzen B-1 bis B-16; bis zu acht Optionen
  davor, auch in Anführungszeichen), Telefon-, Fax- und Mobilnummern mit Stichwort davor (zum Beispiel `Tel.`) oder mit
  `+49` beziehungsweise `0049`, Namen von Personen hinter Anrede oder Titel (`Herr`, `Frau`, `Dr.`), hinter einem
  Rollenwort mit Doppelpunkt (`Melder:`), nach `gemeldet von`, `erstellt von`, `i. A.` und in Grußformeln sowie die
  KV-Nummern LANR, IK, KVNR und BSNR. Mit einer **Profildatei** dazu Programme,
  Konten, Rollen, Gruppen, kurze Servernamen, Schemas und Tabellen nach der Namenskonvention der Einrichtung; mit
  **eigenen Begriffen** (im Tresor gemerkt) einzelne Wörter, die der Anwender selbst bestimmt. Alles andere markiert
  der Anwender von Hand.
- **Was noch nicht erkannt wird:** Personennamen ohne Anrede oder Stichwort davor (zum Beispiel im Fließtext, in
  Tabellen oder in der Zeile unter dem Rollenwort), Telefon-, Fax- und Mobilnummern ohne Stichwort davor und ohne
  `+49`/`0049` (auch Durchwahlen und Kurznummern ohne Stichwort), Postanschriften,
  Geburtsdaten, Arzt-, Patienten- und Praxisnamen, ICD-10-Codes, Passwörter ohne Kontextwort, derselbe erkannte Wert
  an einer zweiten Stelle ohne Kontext, ein Geheimnis in einer Option vor dem Anmeldenamen bei `sqlplus` ohne
  Anführung und mit höchstens zwei Optionen (zum Beispiel `sqlplus --pwd=… scott/…`, offene Lücke B-8; die Zeile vor
  dem Weitergeben selbst prüfen), Benutzerkennungen in Verbindungen, Konten, Rollen, Gruppen und
  Datenbankobjekte ohne Profil, Screenshots nur teilweise (Bilder gehen seit dem 18.12.2026 per Texterkennung, die Text
  übersieht und falsch liest; siehe den Absatz „Bilder“ weiter unten) und Text in Bildern innerhalb von Word-, Excel- und
  PDF-Dateien (Word, Excel und Textdateien gehen seit dem 13.12.2026, PDF-Dateien als reiner Text seit dem 15.12.2026,
  siehe den Absatz „Dateien“ weiter unten). Die Liste für Anwender
  steht in `docs/betrieb/erste-schritte.md` (Abschnitt „Was das Programm nicht für Sie erledigt“), die für
  Administratoren in `docs/betrieb/profil-anleitung.md`. Die Grenzen bei Oracle-Aufrufen (`sqlplus` und ähnliche)
  stehen nur in der Profil-Anleitung, Punkt „Oracle-Aufrufe“; auch diese Liste nennt nur die bekannten Grenzen und muss
  nicht vollständig sein.
- **Prüfbericht:** Was am ausgelieferten Paket geprüft ist und was nicht, steht in
  [docs/features/einsatzreife/pruefbericht.md](docs/features/einsatzreife/pruefbericht.md). Für das Installationspaket
  (ZIP mit Java-Laufzeit und Texterkennung, seit 21.12.2026) steht es in
  [docs/features/installationspaket/pruefbericht.md](docs/features/installationspaket/pruefbericht.md).
- **Geplante Reihenfolge und Zielbild:** siehe
  [docs/features/uebersicht-it-infrastruktur.md](docs/features/uebersicht-it-infrastruktur.md).
  Die KV-Erkenner bleiben bestehen und werden vorerst nicht weiterentwickelt.
- **Datumsangaben (behoben für eindeutig geschriebene, gültige Daten):** Daten wie `12.02.2026`,
  `5.3.2026`, `14/03/1958`, `2026-03-01` und Zeiträume wie `01.03.2026-31.03.2026` werden auch hinter einem
  KV-Kontextwort nicht mehr als BSNR oder KVNR ersetzt. Verbleibende Grenzen: Ein Datum mit angehängter Zahl
  oder Uhrzeit (`14.03.1958 1234`) bleibt ein Fund, bei einem Zeitraum mit einstelligem Tag oder Monat hinter
  einem KV-Kontextwort (erfundenes Beispiel `1.3.2026-15.3.2026`) wird weiterhin teilweise ein neunstelliger
  Teil ersetzt, eine Nummer in Datumsschreibweise (sechs bis acht Ziffern)
  bleibt lesbar, und Geburtsdaten werden nicht geschützt (kein eigener Typ); sie bei Bedarf von Hand markieren.

## Voraussetzungen

| Werkzeug | Version | Hinweis |
|----------|---------|---------|
| JDK | **21** (Eclipse Temurin), genau Major 21 | Der Build prüft `[21,22)` per Maven Enforcer. |
| Maven | **>= 3.9.0** (getestet mit 3.9.16) | Es gibt bewusst **keinen Maven Wrapper**; Maven wird lokal installiert. |

Prüfen: `java -version` zeigt 21, `mvn -version` zeigt Maven 3.9.x und Java 21.

### Installation unter Windows

- JDK: `winget install --id EclipseAdoptium.Temurin.21.JDK`
- Maven ist nicht bei winget verfügbar: Binary-ZIP von <https://maven.apache.org/download.cgi> laden, die SHA-512-Prüfsumme
  mit der dort veröffentlichten vergleichen, entpacken und das Verzeichnis `bin` in den `PATH` aufnehmen.
- `JAVA_HOME` (Benutzervariable) auf das JDK-21-Verzeichnis setzen und `%JAVA_HOME%\bin` vorne in den `PATH`.
  Danach ein neues Terminal öffnen.

### Falsches JDK

Bricht der Build in `validate` mit „SkillShield benötigt ein JDK 21 (Temurin) … JAVA_HOME auf ein JDK 21 setzen“ ab,
läuft Maven mit einem anderen JDK. Abhilfe: `JAVA_HOME` auf ein JDK 21 setzen (`mvn -version` zeigt, welches Java Maven
nutzt). Entsprechend meldet der Build bei Maven < 3.9.0 „SkillShield benötigt Maven 3.9 oder neuer“.

## Build und Tests

```
mvn verify
mvn clean verify
```

Baut alle Module und führt die JUnit-5-Tests aus (jedes Modul bringt eigene Tests mit).
Der OWASP-Dependency-Check läuft dabei **bewusst nicht** mit (kein Netzzugriff nötig).

Die Tests der Module `skillshield-ui` und `skillshield-app` laufen standardmäßig **ohne Bildschirm** (headless,
`ui.headless=true`); Tests mit echtem Fenster werden dabei als übersprungen gemeldet. Mit Bildschirm:
`mvn verify -Dui.headless=false`.

Aus `mvn verify` entsteht außerdem die startbare Datei `skillshield-app\target\skillshield.jar` (siehe
„Programm starten“). Die Tests, die diese JAR in einer zweiten JVM prüfen (Klassen `*IT`), laufen in einem zweiten
Surefire-Lauf (`jar-tests`, Phase `integration-test`) nach dem Packen; dafür gibt es kein zusätzliches Plugin.

## Auslieferung

Das Paket zum Weitergeben entsteht mit **einem** Befehl im Wurzelverzeichnis des Projekts:

```
mvn clean verify
```

Ohne Netz: `mvn -o clean verify`, wenn alle Maven-Artefakte im lokalen Speicher liegen. Der Bau lädt nichts und
schreibt nur unter `skillshield-app\target`.

Danach liegen unter `skillshield-app\target\`:

- `SkillShield-<Version>.zip`: die Datei zum Weitergeben. Alle Einträge liegen unter dem einen Ordner `SkillShield`.
- `SkillShield-<Version>.zip.sha256.txt`: die SHA-256-Prüfsumme der ZIP (eine Zeile).
- `SkillShield\`: derselbe Ordner, aus dem die ZIP gepackt wird.

Das Paket ist eine ZIP mit allem, was zum Start nötig ist: **Java ist nicht nötig, und es wird nichts installiert.**
Die Java-Laufzeit und die Texterkennung liegen im Programmordner. Der Ordner enthält genau diese zwölf Dateien und
die drei Ordner `laufzeit`, `texterkennung` und `lizenzen`, sonst nichts:

| Datei oder Ordner | Inhalt |
|-------|--------|
| `skillshield.jar` | das Programm (byte-gleich zu `skillshield-app\target\skillshield.jar`) |
| `SkillShield.cmd` | Startdatei, Doppelklick (unverändert aus `skillshield-app\src\main\start`); startet immer `laufzeit\bin\javaw.exe` neben sich |
| `Liesmich.txt` | die erste Anleitung für Anwender in höchstens 200 Wörtern, byte-gleich zu `docs\betrieb\liesmich.md` |
| `laufzeit\` | die Java-Laufzeit (Eclipse Temurin 21, mit `jlink` verkleinert, mit ihrem Ordner `legal`) |
| `texterkennung\` | Tesseract 5.4.0 mit 26 DLLs, `jnidispatch.dll` und `tessdata\deu.traineddata` und `eng.traineddata` (29 Teile, jeder mit Prüfsumme in `Stand.txt`) |
| `lizenzen\` | die Lizenz- und NOTICE-Texte der Bibliotheken und der Texterkennung |
| `Lizenzen.txt` | die Lizenzübersicht: je Komponente Version, Lizenz, Datei im Paket und Ort des Lizenztexts (keine Rechtsauskunft) |
| `Stand.txt` | Version, Datum des Baus, die SHA-256-Prüfsumme der `skillshield.jar` (Kleinbuchstaben), die Java-Version der Laufzeit und die Prüfsumme jedes der 29 Teile der Texterkennung |
| `Beispiel-Profil.txt` | Vorlage für ein Profil (alle Namen erfunden); wirkt erst nach Kopieren und Umbenennen in `skillshield-profil.txt` neben `skillshield.jar` |
| `Erste-Schritte.txt` | die kurze Anleitung für Anwender (Einstieg, Einsatzgrenzen, Prüfliste), byte-gleich zu `docs\betrieb\erste-schritte.md` |
| `Anleitung-Tresor.txt`, `Anleitung-Eigene-Begriffe.txt`, `Anleitung-Profil-fuer-Administratoren.txt` | die langen Anleitungen zum Nachschlagen, byte-gleich zu `docs\betrieb\tresor-anleitung.md`, `eigene-begriffe-anleitung.md` und `profil-anleitung.md` (die Endung `.txt` öffnet überall den Editor) |
| `Anleitung-Dateien.txt` | die Anleitung für Word-, Excel-, PDF-, Text- und Bilddateien (Ablauf, Ablehnungen mit Weg, Grenzen), byte-gleich zu `docs\betrieb\dateien-anleitung.md` |
| `Lizenz-FlatLaf.txt` | Lizenz von FlatLaf, byte-gleich aus `META-INF/LICENSE` der JAR |

Gebaut wird das Paket von dem Test `PaketBauSchritt`, der in einer eigenen Ausführung des vorhandenen
Surefire-Plugins (`paket-bauen`, nach dem Packen) läuft; es gibt dafür kein zusätzliches Plugin. Die Laufzeit baut
`jlink` aus dem JDK 21 des Baurechners (über `java.util.spi.ToolProvider`), die ZIP packt `java.util.zip`. Der Schritt
löscht und schreibt nur unter `skillshield-app\target`. Daraus folgt: **Ein Paket gibt es nur aus einem geprüften
Build.** Mit `-DskipTests` entsteht keine ZIP.

**Bau nur mit Quelle.** Die Texterkennung kommt aus der vorhandenen Installation unter `C:\Program Files\Tesseract-OCR\`
auf dem Baurechner (nur gelesen) und `jnidispatch.dll` aus dem JNA-JAR im lokalen Maven-Speicher. Jede Datei wird vor
dem Kopieren gegen die feste Soll-Liste (Name, Größe, SHA-256; `docs\features\installationspaket\texterkennung-soll.txt`)
geprüft. Fehlt die Installation ganz, meldet der Bau „übersprungen“, bleibt grün und baut **keine ZIP**; der Ordner
`target\SkillShield` entsteht dann ohne Texterkennung, und `Stand.txt` nennt ihn „nicht weitergeben“. Ist die Quelle
da, aber falsch (Teil fehlt, andere Größe oder Prüfsumme), **scheitert** der Bau. Ohne die Lizenztexte der
Texterkennung unter `skillshield-app\src\main\lizenzen\texterkennung\` kommt ebenfalls keine Texterkennung ins Paket.
Die Tesseract-Dateien liegen nicht im Git-Repository (rund 140 MB).

Der Test `PaketInhaltIT` prüft den fertigen Ordner gegen die Liste oben (auch die zwei Unterordner), auf nichts
Gefährliches (kein aktives Profil, keine Tresordatei, kein Quelltext, kein Referenz-Ticket, kein Verweis), auf die
Pfadlänge (höchstens 150 Zeichen), die Prüfsummen, die Lizenzübersicht und die Gleichheit mit den Quellen.
`PaketZipIT` entpackt die ZIP in einen Ordner mit Leerzeichen, Umlauten und Klammern und startet daraus die Probe.
`StartskriptUnvollstaendigIT` prüft `SkillShield.cmd` ohne Laufzeit.

Weitergeben: die ZIP und, wer will, die Prüfsummendatei. Wer die ZIP erhält, entpackt sie zuerst (rechte Maustaste,
„Alle extrahieren“) in einen lokalen Ordner (nicht in einen synchronisierten Ordner und möglichst nicht auf eine
Netzfreigabe) und doppelklickt `SkillShield.cmd`. Die Prüfsumme der ZIP lässt sich mit
`certutil -hashfile SkillShield-<Version>.zip SHA256` mit der Datei `.zip.sha256.txt` vergleichen, die der
`skillshield.jar` mit `Stand.txt`. Das Paket ist nicht signiert. Zeigt Windows eine Sicherheitswarnung, verweist die
`Liesmich.txt` an den Ansprechpartner. **Vor der Weitergabe muss der Betreiber über die Copyleft-Teile der
Texterkennung entscheiden** (siehe `Lizenzen.txt`, Hinweis 6); das Projekt gibt dazu keine Rechtsauskunft.

## Programm starten

**Anwender:** ZIP entpacken, im Ordner `SkillShield` die Datei `SkillShield.cmd` doppelklicken. **Es ist kein Java
nötig** und keine Installation. `SkillShield.cmd` startet immer die Java-Laufzeit im Ordner `laufzeit` und sucht
kein anderes Java.

**Entwickler:** Nach `mvn clean verify` mit `skillshield-app\target\SkillShield\SkillShield.cmd` oder mit `java -jar`
(JDK 21, siehe unten). `SkillShield.cmd` in `skillshield-app\target` allein (neben der JAR, ohne `laufzeit`) meldet
„unvollständig“ und startet nichts; das gilt auch für einen Doppelklick direkt in der ZIP.

**Start per Doppelklick:** `SkillShield.cmd` doppelklicken. Das Fenster „SkillShield“ öffnet sich; die
Eingabeaufforderung soll sich dabei sofort wieder schließen (erwartetes Verhalten, siehe Sichtprüfung). Das Skript
nimmt keine Argumente an und setzt die Optionen `-XX:-UsePerfData -XX:+DisableAttachMechanism -XX:ErrorFile=NUL
-XX:-CreateCoredumpOnCrash` (siehe unten); die Umgebungsvariablen `_JAVA_OPTIONS`, `JAVA_TOOL_OPTIONS` und
`JDK_JAVA_OPTIONS` leert es vorher, weil sie diese Optionen aufheben oder ergänzen könnten. Die Datei funktioniert auch
ohne Dateizuordnung für `.jar` und findet JAR und Laufzeit relativ zu sich selbst. Fehlt `skillshield.jar` oder
`laufzeit\bin\javaw.exe`, erklärt ein Textfenster in einfachen Sätzen, dass die ZIP zuerst entpackt werden muss
(Rückgabewert 1, keine Meldung der Java-Laufzeit).

**Tresor beim Start:** Gibt es keine Tresordatei, erscheint beim Start kein Dialog; das Programm ist sofort bedienbar,
und der Tresor wird erst bei Bedarf eingerichtet („Tresor …“, „Begriff merken …“ oder „Eigene Begriffe …“). Nur bei
vorhandener Datei fragt ein Dialog nach dem Passwort (oder meldet, dass die Datei nicht lesbar ist).

**Start von der Eingabeaufforderung (ein Befehl):** Empfohlen ist `SkillShield.cmd`. Wer die JAR selbst startet, nimmt
dieselben Optionen:

```
java -XX:-UsePerfData -XX:+DisableAttachMechanism -XX:ErrorFile=NUL -XX:-CreateCoredumpOnCrash -jar skillshield-app\target\skillshield.jar
```

Ist das Java des Entwicklers älter als 21, meldet die JVM selbst einen Fehler (englisch, vor dem Start des Programms;
das kann SkillShield nicht abfangen). Ohne Bildschirm (z. B. auf einem Server oder in einem Prüfprozess) beendet sich das
Programm mit Exit-Code 2 und der einzigen Zeile „SkillShield benötigt eine grafische Oberfläche.“.

Das Programm hat **zwei Schreibstellen** (je Zweck genau eine Klasse). Die erste ist die Tresordatei
`skillshield-tresor.bin` im Ordner `%LOCALAPPDATA%\SkillShield` (Windows); es schreibt sie nur nach einer ausdrücklichen
Handlung (Tresor einrichten, Begriff merken oder entfernen, Passwort ändern, Tresor zurücksetzen); beim Speichern liegt
kurz eine Zwischendatei im selben Ordner. Die zweite ist die **vom Anwender gewählte Ausgabedatei** (siehe „Dateien“):
Sie entsteht nur nach „Datei speichern …“ beziehungsweise „Datei zurückübersetzen …“ am gewählten Ort, nie am
Benutzerort, und beim Ersetzen einer vorhandenen Datei liegt kurz eine Zwischendatei im Zielordner. Gelesen werden
Anwenderdateien nur von einer eigenen Lesestelle. Ohne diese Handlungen schreibt das Programm nichts. Es speichert keine Einstellungen (auch nicht die Fenstergröße), führt kein
Protokoll und entpackt keine Bibliotheken; auf die Konsole schreibt es nichts. Der Text, die Funde und die Zuordnung
liegen nur im Arbeitsspeicher (Näheres zum Tresor: `docs\betrieb\tresor-anleitung.md`). Unabhängig davon können Java und Windows Spuren hinterlassen: Die JVM legt beim Start sonst einen
Ordner `hsperfdata_<Benutzer>` im Temp-Ordner an (die Option `-XX:-UsePerfData` verhindert das), und Windows kann
Teile des Arbeitsspeichers in Auslagerungs- und Ruhezustandsdatei schreiben (siehe Grenzen).
Plattform ist Windows. Unter Linux/X11 schreibt Swing jede Markierung eines Textfeldes in die Systemauswahl (PRIMARY);
das lässt sich in der Oberfläche nicht abfangen, deshalb ist Linux nicht unterstützt.

### Dateien (Stand 13.12.2026, Feature `datei-import-stufe1`)

Das Programm liest eine vom Anwender gewählte Datei, prüft sie mit denselben Erkennern wie eingefügten Text, speichert sie
pseudonymisiert im selben Format und übersetzt eine Datei mit der Zuordnung der laufenden Sitzung zurück. **Formate:**
`.txt`, `.md`, `.log`, `.csv` (UTF-8 mit und ohne Kennung, Windows-1252), `.docx` und `.xlsx` (nur mit JDK-Bordmitteln für
ZIP und XML, ohne Apache POI; Abweichung von Plan Kap. 4), `.pdf` (siehe den Absatz „PDF-Dateien“ unten) und `.png`, `.jpg`,
`.jpeg` (siehe den Absatz „Bilder“ unten). Abgelehnt
werden unter anderem andere Bildformate, `.doc`, `.xls` und alle makrofähigen Endungen. Für Word und Excel gilt eine Positivliste: Alles, was nicht geprüft werden kann (Bilder in der Datei,
Kommentare, Änderungsverfolgung, Diagramme und Objekte, Formeln, externe Verweise, unbekannte Teile), lehnt die Datei ab;
Eigenschaften (Autor, Titel, Firma) werden entfernt; der übrige Text der Datei wird mit demselben Scanner durchsucht, ein
Fund dort sperrt das Speichern. Ein Fund über zwei Absätze oder Zellen ist nicht ersetzbar.

**Dateien lesen und schreiben** genau zwei bewachte Klassen in `skillshield-io` (`AnwenderdateiLesestelle`,
`AnwenderdateiSchreibstelle`); die Wächter in `LeseStellenTest` und `DateiWaechterTest` sichern das. Das Original wird nie
verändert; geschrieben wird nur die gewählte Ausgabedatei (eine vorhandene nur nach Rückfrage, atomar ersetzt). Dateinamen
stehen nie in Meldungen.

**Bekannte Grenzen** (G-1 bis G-51; je ein Test `bekannteGrenze…` oder ein benannter gleichwertiger Test, Zuordnung in
`DateiGrenzenVollstaendigTest`): Zahlen und Datumswerte in Excel-Zellen werden nicht geprüft; Dateinamen werden nicht
geprüft (Windows kann sie in „Zuletzt verwendet“ merken); die Zuordnung gilt nur, solange das Programm läuft; jede Excel-
Formel lehnt die Datei ab; höchstens 1.000.000 Zeichen, 4 MiB (Text) beziehungsweise 10 MiB (Office); Bilder nur per
Texterkennung (siehe unten), kein Ziehen und Ablegen; Netzlaufwerke bedient das Betriebssystem. Die vollständige Liste mit dem Weg zu jeder
Ablehnung steht in `docs/betrieb/dateien-anleitung.md` (im Paket `Anleitung-Dateien.txt`) und in
`docs/features/datei-import-stufe1/anforderung.md` und `architektur.md`.

**Nicht geprüft** (nur mit Bildschirm beziehungsweise mit Word und Excel möglich): das Öffnen der gespeicherten Dateien in
Word und Excel ohne Reparaturmeldung (AK-58), die Bedienung am Bildschirm einschließlich des Auswahldialogs und echte,
mit Office erzeugte Dateien.

### PDF-Dateien (Stand 15.12.2026, Feature `datei-import-pdf`)

PDF ist das siebte Format. Das Programm liest **nur den Seitentext** und speichert eine **Textdatei (`.txt`)**, nie eine
PDF; Layout, Bilder und Tabellenform gehen verloren. Kommentare, Formularwerte, Anhänge, Links, Lesezeichen und Metadaten
werden gezählt (Bericht, Rückfrage vor dem Speichern) und nicht übernommen; gescannte Seiten und Text in Bildern werden
nicht geprüft. Die Rückübersetzung läuft über die gespeicherte Textdatei. Gelesen wird in zwei Stufen: erst eine eigene
strenge Vorprüfung ohne Bibliothek (alles, was sie anders läse als die Bibliothek, wird abgelehnt), dann die Bibliothek
**Apache PDFBox 3.0.5** (nur in der Klasse `PdfLeser`, nur mit Bytes, nie mit einem Pfad). PDFBox ist die einzige
Fremdbibliothek der Dateien; mit ihr kommen `fontbox` und `pdfbox-io` (alle Apache-2.0) und `commons-logging` 1.3.5
(Apache-2.0). Die Lizenztexte liegen in der startbaren JAR; Version und Lizenzen stehen in
`docs/features/datei-import-pdf/architektur.md`, Kap. 12.

**Mindest-Heap:** Das Programm setzt **mindestens 1 GiB Arbeitsspeicher für Java (Heap)** voraus. `SkillShield.cmd`
setzt kein `-Xmx` unter 1 GiB (ein Test prüft das); ohne Angabe wählt Java die Größe selbst, in der Regel ein Viertel
des Arbeitsspeichers des Rechners (nicht im Projekt gemessen). Mit weniger als 1 GiB kann eine Glyphenflut einen
Speicherfehler auslösen, der auch andere Teile des Programms trifft (G-90; Messung von security, nicht durch einen
Test belegt). Bei G-94 gilt das auch mit 1 GiB. In beiden Fällen muss das Programm neu gestartet werden. Ein Datenleck
entsteht dadurch nicht.

**Bekannte Grenzen G-52 bis G-98** (je ein Test `bekannteGrenze…`, Zuordnung in `DateiGrenzenVollstaendigTest`; Beschreibung
in `docs/features/datei-import-pdf/anforderung.md` und `architektur.md`, Kap. 16, und in `docs/betrieb/dateien-anleitung.md`).
Wichtig: Werte über ein Zeilenende werden nicht erkannt (G-55); die Leserichtung mehrspaltiger Seiten kann abweichen
(G-56); strenge Ablehnungen können gültige Dateien treffen (G-71 bis G-73, G-79 bis G-82, G-86 bis G-93, G-98);
**die Zählung der Operanden ist umgehbar (G-94): eine gezielt gebaute PDF aus unbekannter Quelle kann das Programm zum
Absturz bringen; dann neu starten.** Öffnen Sie nur PDF-Dateien, denen Sie vertrauen.

**Nicht geprüft:** echte PDF-Dateien (Ticketsystem, Wiki, Word, Drucker; alle Tests nutzen erfundene Dateien), die
Stichprobe in einem echten PDF-Betrachter (AK-65), die Sichtprüfung am Fenster (AK-53, AK-56), die
Schwachstellenprüfung von PDFBox gegen eine aktuelle Datenbank (AK-46, braucht Netzzugriff) und ein Lauf mit zweiter JVM
und kleinem Heap.

### Bilder (Stand 18.12.2026, Feature `datei-import-screenshots`)

Bilder (PNG und JPEG, Endungen `.png`, `.jpg`, `.jpeg`) gehen per **Texterkennung**. Das Programm liest den Text im Bild
und speichert eine **Textdatei (`.txt`)**, nie ein Bild; Farben, Layout und Grafiken gehen verloren, die Rückübersetzung
läuft über die gespeicherte Textdatei. Vor dem Speichern und vor „Für KI kopieren“ fragt das Programm, ob der Anwender
den Text mit dem Bild verglichen hat. Metadaten des Bildes werden weder geprüft noch ausgegeben, das Original wird nie
verändert, und das Programm schwärzt nichts im Bild.

**Die Texterkennung ist ein lokales Erkennungsmodell** (Tesseract ist ein lokales neuronales Netz). Das Programm
hat keinen Netzcode. Ob der native Teil der Texterkennung Verbindungen aufbaut, ist nicht geprüft. Sie macht Fehler: Sie übersieht Text und liest Zeichen falsch. Der
Anwender muss den Text vor der Weitergabe mit dem Bild vergleichen.

**Fremdkomponenten.**

- **JNA 5.19.1** (Apache-2.0) ruft die Texterkennung aus Java auf. JNA wird nur in der Klasse `TesseractAnbindung`
  benutzt. In der startbaren JAR liegen nur die Klassen und die Lizenztexte (`META-INF/lizenzen/jna/`), keine native
  Datei. Die native Datei `jnidispatch.dll` liegt im Paket im Ordner `texterkennung`. **Tess4J wird nicht benutzt** (Abweichung
  von der Anforderung AK-82, die es nannte): Seine Lader-Klasse entpackt native Dateien und verlangt weitere
  Bibliotheken, darum steht es nicht im Produkt (Weg B, `docs/features/datei-import-screenshots/architektur.md`).
- **Tesseract 5.4.0** (Apache-2.0) mit den Sprachmodellen **`deu` und `eng`** (Apache-2.0) liegt **im Paket**, im
  Ordner `texterkennung` neben `skillshield.jar`, mit 26 DLLs aus der Installation des Baurechners (Fassung
  v5.4.0.20240606; Herkunft und Versionen: `Lizenzen.txt`, `Stand.txt` und
  `docs/features/installationspaket/texterkennung-version.txt`). Das ist der feste Ort: Das Programm sucht die
  Texterkennung nur dort, nicht mehr unter `C:\Program Files`, und ein Pfad, eine Umgebungsvariable oder eine
  Einstellung ändert ihn nicht. Das Programm prüft vor dem Laden nur Vorhandensein und Größe der benannten Dateien
  (G-120), keine Rechte und keinen Besitzer; der Programmordner ist für den Anwender schreibbar. Die Lizenzen der
  weiteren DLLs (zum Beispiel Leptonica) stehen in `Lizenzen.txt`, die Texte im Ordner `lizenzen`; einige Teile
  stehen unter Copyleft-Lizenzen (siehe `Lizenzen.txt`, Hinweis 6). Einzelheiten für die IT stehen in
  `docs/betrieb/texterkennung-it-anleitung.md` (nicht im Programmordner).

**Mindest-Heap:** Wie bei PDF-Dateien gilt mindestens 1 GiB Arbeitsspeicher für Java (`SkillShield.cmd` setzt kein
`-Xmx` darunter).

**Bekannte Grenzen G-99 bis G-125** (je ein Test `bekannteGrenze…`, Zuordnung in `DateiGrenzenVollstaendigTest`;
Beschreibung in `docs/features/datei-import-screenshots/anforderung.md` und `architektur.md` und in
`docs/betrieb/dateien-anleitung.md`). Gemessen mit erfundenen, vom Programm gezeichneten Bildern auf einem Rechner: Bei
sauberen Bildschirmbildern wurden 73,5 % der erfundenen Werte vollständig erkannt (Vorgabe 90 %), bei hellem Text auf
dunklem Grund 65,5 % (Vorgabe 80 %), bei kleiner Schrift 24,0 % (Vorgabe 70 %; 13 von 44 kleinen Bildern lehnt das
Programm ab). Pfade, Servernamen, Webadressen, Namen von Datenbankdiensten und Tokens werden am schlechtesten erkannt
(G-121, G-122). Sehr große, dicht beschriebene Bilder werden nach 60 Sekunden abgelehnt (G-123). Ein Absturz des nativen
Teils beendet das Programm (G-113); Windows kann dabei einen Absturzbericht mit Klartext anlegen, den die IT abschalten
sollte. Strg+C auf einem markierten Ausschnitt kopiert ohne Rückfrage (G-125).

**Nicht geprüft:** echte Bildschirmfotos (alle Messbilder sind gezeichnet), Windows-Absturzberichte, ein Link auf eine
Bilddatei, eine echt hängende native Erkennung, der Start mit erhöhten Rechten, Netzverbindungen des nativen Teils, die
Schwachstellenprüfung der Abhängigkeiten (dependency-check wurde nicht ausgeführt) und die Darstellung am Bildschirm.
Zum Paket kommt hinzu: der echte Doppelklick auf einem frischen Windows ohne Java und ohne Tesseract (Sichtprüfung
durch den Nutzer, Ersatz: `PaketZipIT` mit Suchpfad nur `System32`) und Pfade mit Zeichen außerhalb der
Windows-1252-Zeichen (Bilder gehen dann nicht, siehe `Liesmich.txt`).

### Anleitung für Anwender

SkillShield ersetzt vertrauliche Angaben in einem Text (zum Beispiel E-Mail-Adressen, IP-Adressen, Pfade,
Versichertennummern) durch Platzhalter wie `[[EMAIL_1]]`, **bevor** Sie den Text an eine KI geben. Die Antwort der KI
übersetzt das Programm danach zurück. Das Programm arbeitet ohne Netzzugriff.

**Ablauf in fünf Schritten**

1. **Text eingeben:** Text in Bereich 1 einfügen oder tippen, dann „Scannen“ (Strg+Enter).
2. **Funde prüfen:** Bereich 2 listet, was das Programm erkannt hat, mit Typ und Sicherheit (sicher, wahrscheinlich,
   fraglich). Jeder Fund ist ein Kontrollkästchen: Angewählte Funde werden ersetzt. Fehlt eine Stelle, markieren Sie
   sie in Bereich 1 und wählen „Markierung als Fund hinzufügen“ (Strg+M).
3. **Für KI kopieren:** Bereich 3 zeigt den Text mit Platzhaltern. „Für KI kopieren“ (Strg+Umschalt+C) legt genau diesen
   Text in die Zwischenablage. **Lesen Sie ihn vorher.**
4. **KI fragen:** Den kopierten Text in die KI einfügen und deren Antwort kopieren.
5. **Zurückübersetzen:** Die Antwort in Bereich 4 einfügen, „Zurückübersetzen“ (Strg+Umschalt+R). Das Ergebnis darunter
   enthält wieder die Originalwerte; „Rückübersetzten Text kopieren“ legt es in die Zwischenablage. Das geht erst nach
   „Für KI kopieren“.

**Tastatur**

| Taste | Wirkung |
|-------|---------|
| Strg+Enter | Scannen |
| Strg+Umschalt+C | Für KI kopieren (immer der ganze Text aus Bereich 3) |
| Strg+Umschalt+R | Zurückübersetzen |
| Strg+M | Markierung als Fund hinzufügen |
| Alt+S, A, M, K, R, T, Z, E | Scannen, Alle anwählen, Markierung als Fund hinzufügen, Für KI kopieren, Zurückübersetzen, Rückübersetzten Text kopieren, Zurücksetzen, Beenden (der Buchstabe ist in der Beschriftung unterstrichen; Windows zeigt die Unterstriche erst, wenn Sie Alt drücken) |
| Alt+1 bis Alt+4 | Springt in Bereich 1 bis 4 |
| Tab / Umschalt+Tab | Nächstes / voriges Element |
| Leertaste in der Tabelle | Ist **eine** Zeile gewählt, schaltet sie das Kontrollkästchen um. Sind **mehrere** Zeilen gewählt, wählt sie alle gewählten Zeilen **an**, nie ab (Abwählen nur einzeln). |

Gesperrte Schaltflächen nennen den Grund als Hinweis, wenn Sie mit der Maus darauf zeigen.

**Was geschützt wird und was nicht**

- Das Programm erkennt, was seine Regeln kennen: E-Mail-Adressen, IP-Adressen, Pfade, Servernamen, Passwörter mit
  Stichwort, Telefonnummern mit Stichwort (zum Beispiel `Tel.`) oder mit `+49`/`0049`, Versicherten-, Betriebsstätten-
  und Arztnummern und Ähnliches, dazu Namen von Personen hinter Anrede oder Stichwort (`Herr`, `Melder:`).
  **Es erkennt nicht alles.** Namen ohne Anrede oder Stichwort davor, Postanschriften, Geburtsdaten und ICD-10-Codes
  werden nicht erkannt (die Einzelheiten zu Namen stehen im Absatz „Namen: bekannte Grenzen“ unten).
  Telefonnummern ohne Stichwort davor und ohne `+49`/`0049` bleiben stehen (die Einzelheiten
  stehen im Absatz „Telefonnummern: bekannte Grenzen“ unten). Nummern mit ungewöhnlichen Trennzeichen oder
  Zeilenumbrüchen mittendrin und Nummern ohne passendes
  Kontextwort können unerkannt bleiben. Ein Wert, der an einer nicht erkannten Stelle steht, bleibt im Klartext, auch wenn
  derselbe Wert an anderer Stelle ersetzt wird. **Lesen Sie deshalb vor dem Kopieren immer den Text für die KI (Bereich 3)
  und markieren Sie fehlende Stellen von Hand.**
- **Telefonnummern: bekannte Grenzen.** Erkannt wird eine Nummer nur, wenn unmittelbar davor ein Stichwort aus einer
  festen Liste steht (`Tel.`, `Telefon`, `Fax`, `Mobil`, `Handy`, `Rückruf unter`, `Durchwahl` und ähnliche, deutsch
  und englisch) oder wenn sie mit `+49` oder `0049` beginnt. Nicht erkannt werden: eine nationale Nummer ohne
  Stichwort (`Der Kollege erreicht Sie über 0123 456 789.`); eine andere Landesvorwahl (`+43`, `+41`, `+1`) ohne
  Stichwort; `0049` ohne Trennzeichen dahinter und ohne Stichwort; `+49` direkt hinter einer Ziffer oder einem
  Buchstaben; eine Nummer, wenn zwischen Stichwort und Nummer ein anderes Wort steht (`Tel. privat: …`);
  Durchwahlen und Kurznummern ohne Stichwort sowie `110` und `112`. Ein Punkt, Komma oder Doppelpunkt in der Nummer
  beendet sie (nur der Teil davor kann ein Fund sein), ebenso ein Zeilenumbruch oder Tabulator; ein Spaltenkopf in
  einer anderen Zeile zählt nicht als Stichwort. Eine Nummer in einer Webadresse, einem Pfad oder einer
  E-Mail-Adresse geht in dem jeweiligen Fund auf und bekommt keinen eigenen Platzhalter. Steht der Rest einer
  `+49`-Nummer hinter einem Pfad mit Leerzeichen, bleibt dieser Rest stehen. Bei `Tel. <Nummer>, BSNR <Wert>` schützt
  der BSNR-Erkenner die Nummer (kein Fund vom Typ `TELEFON`, aber geschützt). Dieselbe Rufnummer in zwei
  Schreibweisen bekommt zwei Platzhalter. Umgekehrt wird eine Zahl hinter einem Stichwort mit mindestens sechs Ziffern
  ersetzt, auch wenn sie kein Telefon ist (`Mobil 123456`).
- **Namen: bekannte Grenzen.** Erkannt wird ein Name nur, wenn der Text selbst sagt, dass dort ein Name steht: hinter
  einer Anrede oder einem Titel (`Herr`, `Herrn`, `Frau`, `Hr.`, `Fr.`, `Dr.`, `Prof.`, `Kollege`, `Kollegin`), hinter
  einem von 20 Rollenwörtern mit Doppelpunkt (`Melder:`, `Bearbeiter:`, `Ansprechpartner:` und ähnliche), nach
  `gemeldet von`, `erstellt von`, `i. A.` und ähnlichen Formeln (auch mit Doppelpunkt) und in Grußformeln (die
  Namenszeile unter `Viele Grüße`, auch ohne Umlaut geschrieben; `Hallo Anna,` am Zeilenanfang). Ersetzt wird nur der
  Name; Anrede, Doppelpunkt und Satzzeichen bleiben stehen. Es gibt weder Namenslisten noch ein Wörterbuch: Jede Liste
  würde Fachbegriffe als Namen verwechseln, und Fehlalarme sind fast so schädlich wie fehlende Funde. Gemessen ist das
  an einem Negativkorpus (531 Sätze), einem zweiten, getrennt geführten Korpus (Hold-out, 149 Sätze), zwei Generatoren
  mit je 100 000 Sätzen und 302 Tickets: 0 Fehlalarme. Schreiben Sie keine Personennamen in die Profildatei (sie liegt
  im Klartext vor); einzelne Namen merken Sie sich als eigene Begriffe im Tresor. Das sind die Grenzen, ohne
  Ausnahme:
  - **G-1, freistehende Namen:** Ein Name im Fließtext ohne Anrede oder Stichwort davor (`Anna Beispielfrau hat sich
    ausgesperrt.`) bleibt stehen. Ohne Wörterbuch ist er nicht von einem anderen großgeschriebenen Hauptwort zu
    unterscheiden. Markieren Sie ihn von Hand oder merken Sie ihn sich als eigenen Begriff.
  - **G-2, mehrere Platzhalter:** `Beispielmann`, `Beispielmanns`, `Anna Beispielmann` und `Beispielmann, Anna` sind
    verschiedene Zeichenfolgen und bekommen verschiedene Platzhalter; ein späteres freistehendes `Beispielmann` bleibt
    stehen.
  - **G-3, Nachname vor Vorname:** `Beispielfrau, Anna` ohne Rollenwort davor und Namenslisten ohne Auslöser sind kein
    Fund.
  - **G-4, Namen in Adressen und Konten:** Sie bleiben im E-Mail- beziehungsweise Konto-Fund geschützt, werden aber
    an anderer Stelle des Textes nicht mitgezogen.
  - **G-5, Grußzeilen mit Zusatz:** `Dein Beispielmann`, `Ihr Helpdesk` und eine Namenszeile mit Zusatz (`Anna
    Beispielfrau, IT-Betrieb`) bleiben ganz stehen.
  - **G-6, Schreibweisen:** Namen nur aus Großbuchstaben, mit einem Großbuchstaben mitten im Wort, mit Ziffer oder in
    zerlegter Unicode-Schreibweise sind kein Name.
  - **G-7, falsche Treffer:** Ein Werkzeug-, Produkt-, Firmen- oder Teamname hinter einem Auslöser, der nicht auf der
    festen Ausnahmeliste steht (173 Einträge), wird als Name ersetzt. Wählen Sie den Fund ab.
  - **G-8, Namen auf der Ausnahmeliste:** Ein Name, der zugleich ein Wort der Ausnahmeliste ist, bleibt stehen.
  - **G-9, Tabellen und Folgezeilen:** `**Melder:** Anna Beispielfrau`, `| Melder | Anna Beispielfrau |` und ein Name
    in der Zeile unter dem Rollenwort sind kein Fund (Ausnahme: die Namenszeile unter einer Grußformel).
  - **G-10, mehr als zwei Wörter:** Von `Herr Carl Maria Beispielmann` werden `Carl Maria` erkannt, `Beispielmann`
    bleibt stehen.
  - **G-11, Ärzte und Patienten:** Dafür gibt es keinen eigenen Schutz.
  - **G-12, Sprache:** Erkannt werden deutsche Auslöser und wenige englische Rollenwörter und Grußformeln; `Mr.`,
    `Mrs.` und andere Sprachen nicht.
  - **G-13, andere Auslöser:** `Herr/Frau Beispielmann`, `Familie Beispielmann`, `Melder war …`, `von Anna
    Beispielfrau` und ähnliche Formen sind kein Fund.
  - **G-14, G-15 und G-16, Titel und Abstände:** Weitere Titel (`Dipl.-Ing.`, `h.c.`) unterbrechen die Erkennung; ein
    geschütztes Leerzeichen, ein Tabulator oder mehrere Leerzeichen mitten im Namen beenden ihn; eine Initiale ohne
    folgenden Namen (`Herr B.`) ist kein Fund.
  - **G-17, Pfad mit Leerzeichen:** Der Rest hinter dem Pfad-Fund bleibt Klartext (`D:\Daten\Herr Beispielmann\…`).
  - **G-18 und G-20, Nachname auf `-ung`, `-nis` und ähnlich:** Ein zweites Wort ab sechs Buchstaben auf `ung`, `heit`,
    `keit`, `schaft`, `tion`, `tät` oder `nis` gilt als Hauptwort und gehört nicht zum Namen. Ein Nachname mit einer
    dieser Endungen hinter einem Vornamen bleibt deshalb stehen.
  - **G-19, Fachwort hinter einer Anrede:** Ein Fachwort außerhalb der Ausnahmeliste direkt hinter einer Anrede wird
    als Name gelesen (`Frau Netzwerk`). Im Bestand der Testdaten trifft das 92 Stellen, alle nur in den Generatoren
    der Vorgänger-Features (Ortsname, Farbwort, kyrillisches Wort, zwei Kürzel). Dazu kommen drei Zufallstreffer in
    den vollständigen Generatoren (100 000 Texte): Eine zufällig erzeugte Kennung endet auf `dr` oder `hr`, und
    dahinter beginnt ein neuer Satz. Fachwörter Ihrer Einrichtung gehören ins Profil. Eine Anmerkung aus der
    Prüfung: Auch im getrennt geführten Hold-out besteht die Kategorie „Auslöser plus Fachwort“ überwiegend aus
    Wörtern der Ausnahmeliste; ein anderes Fachwort direkt hinter einer Anrede ist nicht von einem Namen zu
    unterscheiden.
  - **G-21, kein Abstand hinter dem Punkt:** `Frau Dr.Beispielfrau`, `Hr.Beispielmann`, `Herr T.Beispielmann` sind
    kein Fund.
  - **G-22 und G-23, Partikel:** Hinter der Anrede gehören nur `von`, `van`, `de`, `ten`, `ter` zum Namen (nicht
    `der`, `den`, `vom`, `zur`, `zu`; nicht hinter `Kollege`); `van der`, `von der`, `van den`, `von dem`, `van de` nur
    direkt hinter der Anrede, nicht zwischen zwei Namenswörtern.
  - **G-24 und G-25, Schreibweisen von Rollenwörtern:** Gegenderte Rollenwörter (`Melder/in:`) nur mit den
    Endungen `/in`, `*in`, `:in`, `_in`, `(in)`; `Melder: Beispielmann,Anna` (ohne Leerzeichen) nur hinter einem
    Rollenwort.
  - **G-26, zitierte Briefe:** Hinter `>` am Zeilenanfang gilt die Grußformel, aber die Namenszeile darunter, die
    selbst mit `>` beginnt, ist kein Fund.
  - **G-27, drei Wörter in der Namenszeile:** Besteht die Zeile unter einer Grußformel aus drei Namenswörtern, bleibt
    sie stehen.
- **Markieren von Hand:** Jedes Vorkommen der markierten Zeichenfolge im Text wird geschützt (auch „Meyer“ in
  „Meyerhof“). Schreibvarianten (Groß-/Kleinschreibung, andere Trennzeichen, andere Unicode-Normalform) sind eine eigene
  Zeichenfolge und müssen einzeln markiert werden. Das Hinzufügen kann bereits abgewählte Funde zu einem Fund vom Typ
  „Manuell“ zusammenfassen; wer diesen Fund wieder abwählt, gibt auch den darin enthaltenen markierten Namen frei.
- **Die Zuordnung** (welcher Platzhalter für welchen Originalwert steht) liegt nur im Arbeitsspeicher. Sie endet beim
  Beenden, bei einem neuen Scan und bei „Zurücksetzen“ (jeweils mit Rückfrage, wenn sie noch gebraucht würde).
  **Übersetzen Sie Antworten immer nur zum zuletzt kopierten Text zurück.** Haben Sie nach dem Kopieren die Auswahl
  geändert, kopieren Sie erneut. Platzhalter in der Antwort, die das Programm nicht kennt, erscheinen in der Liste
  „Nicht zurückübersetzt“ (höchstens 500 Zeilen werden gezeigt, der Rest wird nur gezählt).
- **Grenzen der Größe:** Eingabe und KI-Antwort dürfen höchstens 1.000.000 Zeichen lang sein. Zeilen mit mehr als 50.000
  Zeichen werden nicht umbrochen (waagerechter Rollbalken); ein mehrzeiliger Text, der nur insgesamt darüber liegt,
  bleibt nach dem ersten Überschreiten ohne Umbruch.

**Zwischenablage**

- „Für KI kopieren“ legt genau den Text aus Bereich 3 als reinen Text ab, sonst nichts. Eine Teilmarkierung in Bereich
  3 mit Strg+C kopiert trotzdem den **ganzen** Text für die KI (jedes Kopieren dort ist „Für KI kopieren“). Aus der
  Tabelle kann nichts kopiert werden. Jedes Kopieren aus einem Feld über die Tastatur läuft über die Programmlogik; ob
  ein Rechtsklick in einem Feld an SkillShield vorbei kopieren lässt, wird in der Sichtprüfung (Punkt S-11) geprüft.
- Beim **Beenden** und beim **Zurücksetzen** leert das Programm die Zwischenablage, wenn noch Text aus SkillShield
  darin liegt. Beim Beenden wird auch ein nicht lesbarer Inhalt (z. B. ein kopiertes Bild) mitgeleert; er geht dann
  verloren. Lässt sich die Zwischenablage nicht leeren (z. B. weil ein anderes Programm sie sperrt), fragt ein Dialog
  „konnte nicht geleert werden“ nach: „Erneut versuchen“ oder „Trotzdem beenden“. Beim Zurücksetzen kann diese Meldung
  auch erscheinen, wenn Sie die Zwischenablage selbst geleert haben oder ein Bild darin liegt.
- **Grenzen:** Den Zwischenablageverlauf von Windows (Win+V) und die Cloud-Zwischenablage kann das Programm nicht
  leeren. Abmelden, Herunterfahren und Beenden über den Task-Manager umgehen das Leeren und verwerfen die Zuordnung ohne
  Rückfrage. Klartext liegt im Arbeitsspeicher. Stürzt die JVM ab, schreibt sie normalerweise ein Absturzprotokoll
  `hs_err_pid*.log` und unter Windows Server (z. B. Terminalserver-Sitzungen) auch ein Speicherabbild
  `hs_err_pid*.mdmp` in den Startordner; beides kann Klartext enthalten. `-XX:ErrorFile=NUL` unterdrückt das Protokoll,
  `-XX:-CreateCoredumpOnCrash` das Speicherabbild; beides gilt nur beim Start über `SkillShield.cmd` oder mit allen
  oben genannten Optionen. Außerhalb des Programms bleiben: eine vom Administrator eingerichtete
  Windows-Fehlerberichterstattung (WER-LocalDumps), die Auslagerungsdatei, die Ruhezustandsdatei (`hiberfil.sys`) und
  Starts ohne das Skript bzw. ohne diese Optionen.

**Beenden** läuft immer auf demselben Weg (Schaltfläche „Beenden“, Schließen-Kreuz, Alt+F4): Rückfrage, wenn noch eine
Zuordnung besteht, Zwischenablage leeren, alle Felder verwerfen, Prozess beenden.

**Barrierefreiheit (Screenreader):** Alle Bedienelemente haben zugängliche Namen. Windows reicht sie nur über die
Java Access Bridge an NVDA oder JAWS weiter, und die ist standardmäßig aus. Einschalten einmalig je Benutzer mit
`jabswitch -enable` (liegt im Paket im Ordner `laufzeit\bin`), danach Screenreader und SkillShield neu starten.
**Wichtig:** Danach kann jede Software, die auf die Java Access Bridge zugreift, den Inhalt der Felder und der Tabelle
lesen, also auch den Klartext. Schalten Sie sie nur ein, wenn Sie das brauchen und dem Rechner vertrauen
(`jabswitch -disable` schaltet sie wieder aus).

## Lizenzen von Fremdbibliotheken

| Bibliothek | Version | Lizenz | Verwendung |
|------------|---------|--------|------------|
| FlatLaf (`com.formdev:flatlaf`) | 3.6.1 | Apache License 2.0 | Look-and-Feel der Oberfläche, nur Laufzeit von `skillshield-app` |
| JUnit 5 | 5.14.4 | Eclipse Public License 2.0 | nur Tests |
| JNA (`net.java.dev.jna:jna`) | 5.19.1 | Apache License 2.0 (wahlweise LGPL 2.1; gewählt ist Apache) | Aufruf der Texterkennung, nur Klassen in der JAR |
| Tesseract mit `deu` und `eng` | 5.4.0 (v5.4.0.20240606) | Apache License 2.0 | Texterkennung, **im Paket** (Ordner `texterkennung`); Herkunft: Installation auf dem Baurechner |
| Java-Laufzeit (Eclipse Temurin 21, mit `jlink` verkleinert) | 21 (genaue Fassung in `Stand.txt`) | GPL 2.0 mit Classpath Exception (laut Projektangabe) | **im Paket** (Ordner `laufzeit`, Lizenztexte in `laufzeit/legal`) |
| 25 weitere DLLs der Texterkennung | siehe `Lizenzen.txt` | überwiegend freizügig (BSD, MIT, zlib, Apache); Copyleft: `libjbig-0.dll` (GPL), `libiconv-2.dll` (LGPL), GCC-Laufzeit (GPL-3 mit Runtime Exception), Teile der mingw-w64-Laufzeit (LGPL) | **im Paket**, Ordner `texterkennung`; Texte im Ordner `lizenzen`; keine Rechtsauskunft, die Entscheidung zur Weitergabe liegt beim Betreiber |

Jede Komponente im Paket mit Version, Lizenz, Datei und Ort des Lizenztexts steht in der Datei `Lizenzen.txt` im
Programmordner (Quelle: `skillshield-app/src/main/lizenzen/Lizenzen.txt`; die Herkunft der Texte der Texterkennung:
`skillshield-app/src/main/lizenzen/texterkennung/QUELLEN.txt`).

Apache 2.0 verlangt bei Weitergabe die Lizenz- und NOTICE-Datei: Die startbare JAR enthält `META-INF/LICENSE` (Lizenztext
von FlatLaf). FlatLaf 3.6.1 liefert keine NOTICE-Datei, also gibt es auch keine zusammenzuführen. FlatLaf wird ohne seine nativen
Bibliotheken eingepackt und ohne native Bibliothek betrieben (`flatlaf.useNativeLibrary=false`), damit nichts auf die
Platte entpackt wird; der Fensterrahmen kommt vom Betriebssystem.

## Build-Plugins

Alle Plugin-Versionen stehen in der Wurzel-`pom.xml` und sind fest gepinnt. Für die startbare JAR kam das
**maven-shade-plugin 3.6.0** (Apache License 2.0) hinzu; es läuft nur im Build und ist nicht Teil des Produkts. Für die
`*IT`-Tests wird das bereits vorhandene maven-surefire-plugin ein zweites Mal ausgeführt (und ein weiteres Mal, vorher,
für das Paket, siehe „Auslieferung“: Der Test `PaketBauSchritt` baut dort mit `jlink` aus dem JDK 21 die Java-Laufzeit
und mit `java.util.zip` die ZIP; beides sind Bordmittel des JDK, es kommt kein Plugin und keine Bibliothek hinzu),
`SkillShield.cmd` kopiert das maven-resources-plugin neben die JAR. Neben `skillshield.jar` legt Shade die unveränderte Fassung als
`original-skillshield.jar` ab; weitergegeben wird nur `skillshield.jar`. Für die Weitergabe bauen Sie mit
`mvn clean verify`: Nur nach `clean` ist sicher, dass keine Reste eines früheren Builds im Ordner `target` liegen.

## Module und Abhängigkeitsrichtung

| Modul | darf abhängen von | verboten (Enforcer-Regel `modulrichtung`) |
|-------|-------------------|--------------------------------------------|
| `skillshield-core` | nichts | alle anderen SkillShield-Module |
| `skillshield-io` | core | vault, ui, app |
| `skillshield-vault` | core | io, ui, app |
| `skillshield-ui` | core, io, vault | app |
| `skillshield-app` | core, io, vault, ui | – |

Ein Verstoß ohne Zyklus (z. B. io -> vault) scheitert in `validate` am Enforcer mit „Modulrichtung verletzt …“.
Ein Verstoß mit Zyklus (z. B. core -> io) scheitert bereits am Reactor („cyclic reference“). Zusätzlich prüfen die
Klassenpfad-Tests je Modul die Richtung.

## OWASP Dependency-Check (Version 13.0.0)

Aufruf (Wurzelverzeichnis):

```
mvn clean package -DskipTests org.owasp:dependency-check-maven:check
```

Die Phase `package` ist nötig: Ohne sie scheitert der Lauf im Multi-Modul-Projekt mit
`Could not find artifact de.skillshield:skillshield-core:jar` bzw. (seit der Oberfläche, Test-JAR des Kerns)
`Could not find artifact de.skillshield:skillshield-core:jar:tests`. `-DskipTests` baut die JAR-Dateien, führt aber
keine Tests aus. Der frühere Aufruf mit `compile` genügt nicht mehr (A-6).

Der Check ist nicht Teil von `mvn verify`. Er bricht ab bei Befunden ab CVSS 7 (`failBuildOnCVSS`) und bei Fehlern beim
Aktualisieren der Datenbank (`failOnError`).

### Was der Standardlauf prüft (und was nicht)

Standardmäßig werden nur Compile-/Runtime-Abhängigkeiten geprüft. Seit der Oberfläche ist das FlatLaf 3.6.1
(nur in `skillshield-app`), alle übrigen Module haben keine Fremdbibliothek. Die Test-Bibliotheken (JUnit) werden mit
zusätzlichem Parameter geprüft. Build-Plugins (Maven-Plugins) prüft der Check nicht (bekannte Grenze):

```
mvn clean package -DskipTests org.owasp:dependency-check-maven:check -Dodc.skipTestScope=false
```

Stand 24.11.2026 (Lauf mit `mvn -B clean package -DskipTests org.owasp:dependency-check-maven:check
-Dodc.skipTestScope=false`): 0 Befunde. Geprüfte Artefakte je Bericht: Wurzel 7, core 7, io 8, vault 8, ui 11,
app 12 (darunter FlatLaf 3.6.1). Das NVD-Update wurde in diesem Lauf übersprungen, weil die Datenbank vom selben
Tag war (jünger als 4 Stunden); geprüft wurde also gegen den lokalen Stand dieser Datenbank.

### Grenzen der automatischen Wächter (ui und app)

- **Abhängigkeits-Positivliste** (Enforcer, Phase `validate`): erfasst nur Abhängigkeiten, keine Build-Plugins und
  keine Maven-Extensions. SkillShield-Module sind einzeln aufgezählt, JUnit nur mit Scope `test`, FlatLaf nur in
  der festen Version 3.6.1.
- **Quelltext-Wächter**: sucht verbotene Zeichenfolgen als Teilstring (auch in Kommentaren) und löst
  Unicode-Escapes vor dem Abgleich auf. Leerraum und Kommentar-Einschübe um Punkt und `::` sowie vor `(` werden
  normalisiert (`Files::write`, `System .out`, `System/**/.err` schlagen an); geprüft wird der Quelltext roh
  (konservativ) und ohne Kommentare. Die Kommentare entfernt ein kleiner Zustandsautomat, der Zeichenketten,
  Zeichen und Textblöcke (mit Escapes) kennt; ein `//` in einer Zeichenkette verdeckt also keine Stelle mehr.
  Statische Sternchen-Importe aus `java.lang.System`, `java.nio.file.Files` und `java.lang.Runtime` sind verboten,
  ebenso `System.console`, `getMethod(`, `loadClass(`, `System.load`, `createImageOutputStream`, `PrinterJob`,
  `PrintWriter(`, `PrintStream(`, `newOutputStream`, `getField(`, `getDeclaredField`, `Formatter(` und
  `createNewFile`; Drucken ist im Produkt nicht vorgesehen und deshalb mit `.print(` und `getPrintJob` verboten
  (`println` und `printf` sind davon nicht betroffen). **Der Wächter ist ein Sicherheitsnetz gegen Versehen, kein Beweis.** Nicht erkannt werden alles,
  was nicht auf der Liste steht, Reflection mit zusammengesetzten Zeichenketten und Aufrufe über Hilfsklassen
  fremder Bibliotheken; dafür gilt die Prüfung durch reviewer und security.
- **Testdaten-Wächter**: prüft `src/test/java` und `src/test/resources` auf Ziffernketten ab neun Ziffern (auch mit
  Leerzeichen, Punkt, Bindestrich, Schrägstrich, Unterstrich gruppiert), fremde E-Mail-Domains und IPv4-Adressen.
  Nicht erkannt werden zusammengesetzte Zeichenketten, andere Trenner, IPv6-Adressen sowie Namen, Geburtsdaten und
  Adressen.

### NVD-API-Key

1. Kostenlos beantragen: <https://nvd.nist.gov/developers/request-an-api-key>. Ein neuer Key wird von der NVD erst nach
   einigen Minuten akzeptiert (bis dahin „Invalid API Key“).
2. Als Benutzer-Umgebungsvariable `NVD_API_KEY` setzen (Windows: `setx NVD_API_KEY "<key>"`), danach ein neues Terminal
   öffnen.
3. Der Key steht **nie** im Repository, nie in einer `.env`-Datei und nie als `-D`-Argument. Maven mit Key nicht mit `-X`
   starten bzw. Debug-Logs vor dem Teilen prüfen.

### Erstbefüllung der Datenbank

Einmalig, dauert mehrere Minuten und lädt mehrere hundert MB nach `~/.m2/repository/org/owasp/dependency-check-data`:

```
mvn org.owasp:dependency-check-maven:update-only -N
```

### Berichte

`target/dependency-check-report.html` und `target/dependency-check-report.json` im Wurzelverzeichnis und in jedem Modul.
Von Git ignoriert.

### Verhalten, das man kennen muss

- Ist die lokale Datenbank jünger als 4 Stunden, überspringt das Plugin das Update und läuft auch ohne Key und ohne Netz
  grün (mit den lokalen Daten). Ist sie älter, wird ein Update versucht; schlägt es fehl, bricht der Lauf ab.

### Typische Fehlermeldungen

| Meldung | Ursache und Abhilfe |
|---------|---------------------|
| `Invalid API Key, length of 0 …` | `NVD_API_KEY` nicht gesetzt oder Terminal nach `setx` nicht neu geöffnet. |
| `Invalid API Key: xxxxx-*****-xxxxx` | Key falsch oder noch nicht aktiv (nach Beantragung einige Minuten warten). |
| `NVD Update Failed: attempted to retrieve data from the NVD unsuccessfully five times` | NVD nicht erreichbar: Netz oder Proxy prüfen. |
| `Could not find artifact de.skillshield:skillshield-core:jar` | Phase `package` fehlt im Aufruf (siehe oben). |
| `Could not find artifact de.skillshield:skillshield-core:jar:tests` | Phase `package` fehlt im Aufruf: das Test-JAR des Kerns entsteht erst dort (siehe oben). |

### Netzziele des Checks (für Proxy-/Firewall-Freigaben)

- NVD-API: `services.nvd.nist.gov`
- CISA-KEV-Katalog: `www.cisa.gov`
- Hosted Suppressions und Versionsprüfung: `dependency-check.github.io`
- Maven Central für Plugin-Downloads

Abgeschaltet sind OSS Index, Central-Analyzer (`search.maven.org`), Node Audit, RetireJS und Assembly; es gehen keine
Koordinaten oder Hashes des Projekts an Dritte. Das betrifft nur das Build-Werkzeug; das Produkt selbst enthält keinen
Netzwerk-Code.

### Proxy oder Repository-Spiegel

Wird im Netz ein Proxy oder Spiegel gebraucht, gehört die Konfiguration in `~/.m2/settings.xml` (Windows:
`%USERPROFILE%\.m2\settings.xml`), nie ins Repository.

## Hinweis für die Agenten (qa, security)

- qa: `mvn verify` im Wurzelverzeichnis (bei Bedarf `mvn clean verify`).
- security: `mvn clean package -DskipTests org.owasp:dependency-check-maven:check`, für die Test-Bibliotheken mit
  `-Dodc.skipTestScope=false`. Der Key kommt aus der Umgebung (`NVD_API_KEY`) und wird nicht ausgegeben.
- Die Erstbefüllung der Datenbank macht der Nutzer (sie überschreitet das Zeitlimit eines Agenten-Aufrufs).
- Ein Lauf ohne Key oder Netz ist nur dann ein gültiger Nachweis, wenn das Update nicht übersprungen wurde; bei
  jüngerer Datenbank (< 4 Stunden) wird es übersprungen (siehe oben).
- Eine Shell muss `JAVA_HOME` (JDK 21) und Maven im `PATH` kennen; sonst bricht der Build mit der Enforcer-Meldung
  ab oder `mvn` wird nicht gefunden.
