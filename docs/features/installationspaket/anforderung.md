# Anforderung: Installationspaket, Stufe 1 (`installationspaket`)

Stand: 21.12.2026. Geschrieben vom product-owner. Alle Beispiele sind erfunden. Dieses Feature baut **keinen neuen
Erkenner** und ändert **keine Erkennungsregel**. Es ändert, wie das Programm zum Endnutzer kommt und wie es startet.

Anlass: Der Nutzer hat am 21.12.2026 gesagt: „Für Endnutzer wäre ein komplettes Installationspaket auch sinnvoll.“
Er hat **Stufe 1** in Auftrag gegeben und freigegeben, dass **Tesseract mit ins Paket** darf. Vorgabe des Nutzers seit
21.12.2026: **intuitive Bedienung zuerst, Umfang klein halten, keine weitere Härtung gegen lokale Angreifer.** Der
Schutz gegen versehentliches Durchsickern von Daten bleibt Kernzweck und wird nicht schwächer.

Grundlagen: `Plan.md` (Kap. 2, Nachtrag vom 07.12.2026 „Auslieferung“), `README.md` (Abschnitte „Auslieferung“,
„Programm starten“, „Bilder“), `docs/betrieb/erste-schritte.md`, `docs/betrieb/texterkennung-it-anleitung.md`,
`docs/features/einsatzreife/` (Paketbau), `docs/features/datei-import-screenshots/` (Ort der Texterkennung),
`docs/features/uebersicht-it-infrastruktur.md`, `docs/features/bedienung-aufraeumen/anforderung.md`.

## Heutiger Stand (damit klar ist, was sich ändert)

- **Auslieferung:** `mvn clean verify` baut den Ordner `skillshield-app/target/SkillShield` mit genau **zehn Dateien**:
  `skillshield.jar`, `SkillShield.cmd`, `Beispiel-Profil.txt`, `Erste-Schritte.txt`, vier weitere Anleitungen,
  `Lizenz-FlatLaf.txt` und `Stand.txt`. Gebaut wird er vom Test `PaketBauSchritt` im vorhandenen Surefire-Plugin, ohne
  eigenes Plugin. `PaketInhaltIT` prüft den Inhalt. **Eine ZIP-Datei erzeugt der Build nicht**, man macht sie von Hand.
- **Java:** Das Paket enthält **kein Java**. `SkillShield.cmd` sucht im Suchpfad (PATH) die erste `javaw.exe` mit
  Java 21 oder neuer. Fehlt sie, zeigt ein Textfenster den Befehl `winget install EclipseAdoptium.Temurin.21.JRE`
  (`StartskriptOhneJavaIT`, einsatzreife AK-17). Gestartet wird mit den Optionen `-XX:-UsePerfData`,
  `-XX:+DisableAttachMechanism`, `-XX:ErrorFile=NUL`, `-XX:-CreateCoredumpOnCrash`; die Umgebungsvariablen
  `_JAVA_OPTIONS`, `JAVA_TOOL_OPTIONS` und `JDK_JAVA_OPTIONS` werden vorher geleert.
- **Texterkennung (Bilder):** Tesseract 5.4.0 mit den Sprachmodellen `deu` und `eng` und die Datei `jnidispatch.dll`
  (JNA 5.19.1) liegen **nicht im Paket**. Die IT installiert sie am **festen Ort** `C:\Program Files\Tesseract-OCR\`
  (Vereinbarung vom 15.12.2026; `datei-import-screenshots` D-14, F-4, F-5). Der Ort ist im Programm fest eingebaut und
  kommt nie aus Eingabe, Bild, Umgebungsvariable oder Einstellung (AK-34 dort). Das Programm prüft vor jedem Laden
  Rechte und Besitzer der Dateien (`OrtPruefung`, G-120, G-124): Der Anwender darf dort nicht schreiben dürfen. Fehlt
  etwas, lehnt es jedes Bild mit der festen Meldung zur Texterkennung ab (M-24, M-25). Die Bibliothek wird erst beim
  ersten Bild geladen.
- **Spurenfreiheit:** Das Programm schreibt nur nach ausdrücklicher Handlung: den Tresor unter
  `%LOCALAPPDATA%\SkillShield` und vom Anwender gewählte Ausgabedateien. `SpurenfreiheitIT` und die Wächtertests
  sichern das.

## User Story

Als Mitarbeiterin oder Mitarbeiter der KV ohne Administratorrechte und ohne installiertes Java möchte ich eine
ZIP-Datei entpacken und das Programm per Doppelklick starten, auch für Bilder und Screenshots, damit ich es ohne
Anleitung, ohne Installation und ohne Hilfe der IT benutzen kann.

Als IT-Betreuung möchte ich genau eine ZIP-Datei weitergeben, in der alles liegt, damit ich weder Java noch Tesseract
auf den Arbeitsplätzen einrichten muss.

## Begriffe

- **Paket:** die ZIP-Datei, die der Build erzeugt.
- **Programmordner:** der Ordner, der beim Entpacken der ZIP entsteht.
- **Laufzeit:** die Java-Laufzeit (Java 21, Temurin) im Programmordner.
- **Texterkennung im Paket:** Tesseract (Programmbibliothek und die DLLs, von denen sie abhängt), die Sprachmodelle
  `deu` und `eng` und `jnidispatch.dll`, alles im Programmordner.
- **[L]** = ohne Bildschirm prüfbar (läuft in `mvn verify`, auch headless). **[S]** = nur am Bildschirm prüfbar,
  „Sichtprüfung durch den Nutzer“. **[Prüfer]** = wird von reviewer, security oder qa am Bau und am Ergebnis
  geprüft, nicht durch einen Test.

## Akzeptanzkriterien

### A. Paket und Bau

- **AK-1 (eine ZIP, ein Ordner) [L].** Nach dem Bau liegt unter `skillshield-app/target/` genau eine ZIP-Datei, deren
  Name den Programmnamen und die Version enthält. Alle Einträge der ZIP liegen unter **einem** obersten Ordner
  `SkillShield`. Entpackt entsteht ein Ordner, keine Streudateien.
- **AK-2 (Inhalt, Positivliste) [L].** Der Programmordner enthält nur: `skillshield.jar`, die Startdatei
  `SkillShield.cmd`, den Ordner der Laufzeit, den Ordner der Texterkennung, eine Datei `Liesmich.txt` (AK-30), die
  Lizenzübersicht und die Lizenztexte (AK-27, AK-28), `Stand.txt`, `Beispiel-Profil.txt` und die bisherigen Anleitungen
  (`Erste-Schritte.txt`, `Anleitung-Tresor.txt`, `Anleitung-Eigene-Begriffe.txt`,
  `Anleitung-Profil-fuer-Administratoren.txt`, `Anleitung-Dateien.txt`). Ein Test mit eigener Positivliste (unabhängig
  vom Bauschritt) prüft die obere Ebene und beide Unterordner. Die genauen Namen der Ordner und Dateien legt der
  architect fest.
- **AK-3 (nichts Gefährliches) [L].** Der Programmordner enthält keine Tresordatei, kein aktives Profil
  (`skillshield-profil.txt`), keinen Quelltext, keine Testdaten, keine Zeile des Referenz-Tickets (ab 20 Zeichen) und
  keinen Verweis (Symlink). Das Paket enthält kein Programm zum Nachladen, Aktualisieren oder Installieren.
- **AK-4 (Pfadlänge) [L].** Der längste Pfad im Programmordner (relativ zum Ordner `SkillShield`) hat höchstens 150
  Zeichen (Vorgabe des product-owner, siehe OF-8), damit das Entpacken in einen üblichen Benutzerordner nicht an der
  Windows-Pfadgrenze von 260 Zeichen scheitert.
- **AK-5 (Prüfsummen) [L].** `Stand.txt` nennt Version, Datum des Baus, die SHA-256-Prüfsumme der `skillshield.jar`
  (wie heute) und die Version der Laufzeit, von Tesseract und der Sprachmodelle. Neben der ZIP liegt eine Textdatei mit
  der SHA-256-Prüfsumme der ZIP. Beide Werte stimmen mit den Dateien überein.
- **AK-6 (Paket nur aus geprüftem Build) [L].** Mit `-DskipTests` entsteht keine ZIP (wie heute beim Ordner).
- **AK-7 (Bau lädt nichts, schreibt nur nach `target`) [L/Prüfer].** Der Bau läuft im Offline-Modus von Maven
  (`mvn -o clean verify`, soweit die Maven-Artefakte im lokalen Speicher liegen) und erzeugt dieselbe ZIP. Der Bau
  schreibt nur unter `skillshield-app/target`. Die Quelle der Tesseract-Dateien (OF-2) ist nach dem Bau byte-gleich
  zu vorher; es wird nichts nach `C:\Program Files` und nichts in den Benutzerordner geschrieben (Vorher-nachher-
  Vergleich der Dateiliste mit Größe und Prüfsumme).
- **AK-8 (fehlende Quelle) [L].** Fehlt für den Bau ein benötigter Teil (Laufzeit, ein Teil der Texterkennung), entsteht
  **keine** ZIP, und die Meldung nennt den fehlenden Teil in einem Satz. Eine ZIP ohne Texterkennung entsteht nie
  stillschweigend. Ob der Build dabei abbricht oder nur meldet, steht in OF-3.
- **AK-9 (keine neue Bibliothek, kein neues Plugin) [L].** Die Positivliste der Abhängigkeiten (Enforcer) und
  `PomPluginlisteTest` bleiben ohne neuen Eintrag grün; es kommt keine Java-Bibliothek und kein Maven-Plugin hinzu.
  Kann der Paketbau ohne neues Plugin nicht gelingen, hält der architect an und fragt den Nutzer (OF-1); das Kriterium
  wird nicht gelockert.

### B. Start

- **AK-10 (Start ohne installiertes Java) [L].** Startet man `SkillShield.cmd` aus dem entpackten Programmordner mit
  einem Suchpfad, der nur `System32` enthält (kein Java), startet das Programm mit der Laufzeit aus dem Programmordner
  (geprüft am Pfad der laufenden `javaw.exe`). Es erscheint kein Textfenster mit der Anleitung zur Java-Installation.
  Ohne Bildschirm gestartet (die Laufzeit aus dem Paket mit der JAR) endet das Programm mit Exit-Code 2 und der einen
  Zeile „SkillShield benötigt eine grafische Oberfläche.“ (wie heute, README „Programm starten“).
- **AK-11 (Laufzeit im Paket hat Vorrang) [L].** Ist zusätzlich ein anderes Java installiert (zum Beispiel Java 17 oder
  Java 25 im Suchpfad, oder `JAVA_HOME` gesetzt), startet das Programm trotzdem mit der Laufzeit aus dem
  Programmordner. Fehlt die Laufzeit im Programmordner, startet das Programm **nicht** mit einem anderen Java, sondern
  meldet im Textfenster, dass das Paket unvollständig ist (siehe OF-7).
- **AK-12 (Startoptionen unverändert) [L].** Der Start setzt weiter genau die vier Optionen `-XX:-UsePerfData`,
  `-XX:+DisableAttachMechanism`, `-XX:ErrorFile=NUL`, `-XX:-CreateCoredumpOnCrash`, leert weiter die drei
  Umgebungsvariablen `_JAVA_OPTIONS`, `JAVA_TOOL_OPTIONS`, `JDK_JAVA_OPTIONS` und setzt weiter kein `-Xmx` unter 1 GiB.
  Die Prüfungen dazu bleiben grün.
- **AK-13 (Ordner mit Leerzeichen und Umlauten) [L].** Der Start und die Texterkennung funktionieren, wenn der
  Programmordner in einem Ordner mit Leerzeichen, Umlauten und Klammern liegt (zum Beispiel
  `Test Ordner (aeoeue)`), und wenn die Startdatei von einem anderen aktuellen Ordner aus aufgerufen wird.
- **AK-14 (direkt aus der ZIP gestartet) [L].** Fehlt neben `SkillShield.cmd` die `skillshield.jar` oder die Laufzeit
  (zum Beispiel, weil man die Datei im Explorer direkt aus der ZIP doppelklickt), zeigt ein Textfenster in einfachen
  Sätzen, dass die ZIP zuerst entpackt werden muss. Es erscheint keine JVM-Meldung („Exception“, „Error:“), nichts
  wird geschrieben, der Rückgabewert ist 1. Ein Test stellt das mit einer Kopie nur der Startdatei nach.
- **AK-15 (keine Administratorrechte) [L/S].** [L] Der Programmordner enthält keine Datei, die erhöhte Rechte
  anfordert (kein `runas`, keine `.exe` mit Manifest „requireAdministrator“, kein Dienst, keine geplante Aufgabe).
  [S] Entpacken in einen Ordner des eigenen Benutzers und Start mit einem Standardbenutzer-Konto lösen keine
  Rückfrage zu Administratorrechten aus.
- **AK-16 (keine Installation, keine Registry) [L/Prüfer].** Das Paket legt keine Verknüpfung (Startmenü, Desktop,
  Autostart) an und enthält kein Installationsprogramm. [Prüfer] Ein Vorher-nachher-Vergleich der Schlüssel unter
  `HKCU\Software` und `HKLM\Software` (nur lesend) um einen Probestart mit Text, Datei und Bild zeigt keinen neuen
  Eintrag, der vom Programm, der Startdatei oder der Laufzeit stammt.
- **AK-17 (kein Netz) [L].** Das Paket lädt beim Start und im Betrieb nichts nach, und die Startdatei ruft kein
  Netzprogramm auf. Die Wächter gegen Netz- und Prozess-APIs im Produktcode bleiben ohne neue Ausnahme grün.

### C. Texterkennung im Paket

- **AK-18 (Bilder ohne getrennte Installation) [L].** Auf einem Prüfablauf ohne Tesseract im Suchpfad und mit einem
  Suchpfad nur aus `System32` liest das Programm ein erfundenes Prüfbild (PNG und JPEG, großer Text, der Satz
  `Der Server srv-test01.kvbsp.local antwortet nicht.`) und liefert den Text; die Statuszeile zeigt „Datei geladen:
  Bild (PNG)“ beziehungsweise „(JPEG)“. Der Test weist nach, dass die geladenen Dateien der Texterkennung (Bibliothek
  und ihre DLLs) aus dem Programmordner stammen und nicht aus `C:\Program Files\Tesseract-OCR\` oder einem anderen
  Ort außerhalb des Programmordners und von Windows.
- **AK-19 (Ort fest, relativ zum Programm) [L].** Das Programm sucht die Texterkennung nur im Ordner der Texterkennung
  im Programmordner und nicht mehr unter `C:\Program Files\Tesseract-OCR\`. Weder ein Pfad im Text oder Bild, noch ein
  Wert im Dateinamen, noch eine Umgebungsvariable (zum Beispiel `TESSDATA_PREFIX`, `PATH`), noch eine Systemeigenschaft
  (zum Beispiel `jna.library.path`), noch eine Einstellung ändert diesen Ort (Test in zweiter JVM: sie zeigen auf einen
  Testordner mit einer Marke als Sprachmodell; die Marke wird nicht gelesen). Es gibt keine Bedienung für den Ort.
  Das ersetzt `datei-import-screenshots` AK-34 nur im Ort, nicht im Sinn.
- **AK-20 (nur bei Bedarf) [L].** Programmstart und alle Aktionen ohne Bild laden weder die Programmbibliothek noch ein
  Sprachmodell noch `jnidispatch.dll` (Zähler am Laden bleibt 0; `datei-import-screenshots` AK-33 gilt unverändert).
- **AK-21 (Teil fehlt, Programm läuft weiter) [L].** Fehlt im Programmordner ein Teil der Texterkennung (die
  Programmbibliothek, `jnidispatch.dll` oder ein Sprachmodell), startet das Programm trotzdem, alle Formate außer Bild
  arbeiten wie bisher, und jedes Bild ergibt die bisherige feste Meldung zur Texterkennung (M-24, M-25) ohne Pfad und
  ohne Ausnahmetext. Wird der Teil wieder eingelegt, wird das nächste Bild wieder gelesen.
- **AK-22 (Ort wird ohne Administratorrechte akzeptiert) [L].** Liegt die Texterkennung im Programmordner, den der
  Anwender selbst angelegt hat und besitzt, lehnt das Programm ein Bild **nicht** wegen Besitzer oder Schreibrechten
  des Ordners ab. Welche Prüfung stattdessen gilt, steht in OF-4. Bis zur Antwort darf der architect die Prüfung auf
  „Datei vorhanden und nicht leer“ beschränken.
- **AK-23 (Versionen und Ergebnisgleichheit) [L/T].** Das Paket enthält Tesseract in der Version 5.4.0 mit den
  Sprachmodellen `deu` und `eng` (Fassung „Standard“), die in `messung-t2.txt` gemessen sind, und `jnidispatch.dll` aus
  JNA 5.19.1. Die Prüfsummen im Paket stimmen mit denen in `docs/features/datei-import-screenshots/messung-t2.txt`
  überein. Wird eine andere Version aufgenommen, steht das einzeln mit Begründung im Prüfbericht und die Gütemessung
  nach `texterkennung-it-anleitung.md` („Version wechseln“, G-114) wird wiederholt. Mit der Texterkennung aus dem Paket
  entstehen für die vorhandenen erfundenen Prüfbilder dieselben Texte wie mit der bisherigen Installation (Vergleich
  alt gegen neu; die Messwerte 73,5 %, 65,5 % und 24,0 % aus README „Bilder“ ändern sich nicht).
- **AK-24 (Bild nur mit Rückfrage, wie bisher) [L].** Die Rückfrage vor dem Speichern und vor „Für KI kopieren“, ob der
  Text mit dem Bild verglichen wurde, bleibt unverändert.

### D. Spurenfreiheit und Offline

- **AK-25 (Programmordner bleibt unverändert) [L].** Nach einem Probelauf mit Start, Text einfügen, Scan, Kopieren,
  Datei laden (Text, Word, Excel, PDF) und Bild laden ist der Programmordner **byte-gleich** zu vorher (gleiche
  Dateiliste, Größen und Prüfsummen). Die Laufzeit und die Texterkennung legen darin keine Datei an (kein Klassen-
  Archiv, keine Protokolle, keine entpackte native Datei).
- **AK-26 (außerhalb nichts Neues) [L].** Derselbe Probelauf, ohne ausdrückliche Handlung (Tresor einrichten, Datei
  speichern), lässt Temp-Ordner, Benutzerordner (`user.home`), `%LOCALAPPDATA%` und den Quellordner der Datei **ohne
  neue Datei** (`SpurenfreiheitIT`-Maßstab, auch für die Texterkennung `datei-import-screenshots` AK-54 und AK-55).
  Mit ausdrücklicher Handlung entstehen nur die Tresordatei am bisherigen Ort und die gewählte Ausgabedatei. Das
  Programm schreibt keine Protokolldatei und nichts auf die Konsole, auch nicht mit der Laufzeit aus dem Paket.

### E. Lizenzen

- **AK-27 (Lizenzübersicht) [L].** Eine Datei im Programmordner nennt jede mitgelieferte Komponente mit Version und
  Lizenz: die Java-Laufzeit, FlatLaf, PDFBox, FontBox, pdfbox-io, commons-logging, JNA, Tesseract, **jede weitere DLL
  der Texterkennung** (zum Beispiel Leptonica) und die Sprachmodelle. Ein Test ordnet jede DLL und jede Bibliothek im
  Programmordner einem Eintrag der Übersicht zu; eine Datei ohne Eintrag lässt den Test scheitern.
- **AK-28 (Lizenztexte im Paket) [L/Prüfer].** Für jede Komponente aus AK-27 liegt der Lizenztext (und, wo die Lizenz
  es verlangt, der NOTICE-Text) im Programmordner. Der Lizenzordner der Laufzeit (`legal`) bleibt in der Laufzeit
  erhalten. Kann für eine Komponente der Lizenztext nicht beschafft oder die Lizenz nicht bestimmt werden, wird sie
  **nicht** aufgenommen, und der architect fragt den Nutzer (OF-5). Die bestehenden Lizenzdateien (`Lizenz-FlatLaf.txt`
  und die Texte in `META-INF/lizenzen/` der JAR) bleiben unverändert.
- **AK-29 (README nennt die neue Lage) [L].** `README.md` führt in der Lizenztabelle Tesseract mit `deu` und `eng` und
  die Java-Laufzeit als **im Paket** (nicht mehr „nicht im Paket“) und nennt Herkunft und Version.

### F. Dokumente und Liesmich

- **AK-30 (Liesmich für Endnutzer) [L/S].** `Liesmich.txt` liegt auf der obersten Ebene des Programmordners, hat
  höchstens 200 Wörter (Vorgabe des product-owner, OF-8) und sagt in einfachen Sätzen: (a) dass die ZIP **zuerst
  entpackt** werden muss, in einen Ordner auf dem eigenen Rechner (nicht in einen synchronisierten Ordner, möglichst
  nicht auf eine Netzfreigabe), (b) dass man `SkillShield.cmd` doppelklickt, (c) dass kein Java und keine Installation
  nötig sind, (d) dass nur Windows 64 Bit unterstützt wird, (e) was bei einer Windows-Sicherheitswarnung zu tun ist
  (Ansprechpartner fragen), (f) wo die Tresordatei liegt (allgemein: Ordner für Anwendungsdaten des Benutzerkontos,
  ohne Laufwerk und Namen) und dass die Profildatei **neben** `skillshield.jar` liegt und beim Ersetzen des Ordners
  mitzunehmen ist, (g) dass man das Programm entfernt, indem man den Ordner löscht, (h) dass `Erste-Schritte.txt` die
  Anleitung ist. [L] Die Stichworte stehen im Test. [S] Der Nutzer liest die Datei und bestätigt, dass er das Programm
  danach ohne weitere Hilfe starten konnte.
- **AK-31 (Anwenderdokumente stimmen) [L].** Die Dokumente `README.md`, `docs/betrieb/erste-schritte.md`,
  `dateien-anleitung.md` (Abschnitt Bilder), `texterkennung-it-anleitung.md` und der Nachtrag in `Plan.md` sagen
  nichts mehr, was dem Paket widerspricht. Insbesondere stehen dort nicht mehr: „Java 21 wird vorausgesetzt“ und der
  Installationsbefehl `winget install EclipseAdoptium.Temurin.21.JRE` als Voraussetzung für das Paket, „ein
  Installationspaket gibt es nicht“, „Tesseract liegt nicht im Paket“, „die IT installiert Tesseract am festen Ort
  `C:\Program Files\Tesseract-OCR\`“, „der Auslieferungsordner hat genau zehn Dateien“ und „eine ZIP-Datei erzeugt der
  Build nicht“. Prüfung: ein Test sucht diese Sätze in den genannten Dokumenten (Erweiterung von
  `DokumenteWiderspruchsfreiTest`), und der Prüfbericht listet jede geänderte Stelle mit Fundstelle.
- **AK-32 (Wortgrenze bleibt) [L].** `erste-schritte.md` bleibt bei höchstens 900 Wörtern
  (`datei-import-screenshots` AK-81). Die Anleitungen im Paket sind weiter byte-gleich zu ihren Quellen unter
  `docs/betrieb/`.
- **AK-33 (IT-Anleitung für den Ersatzfall) [L].** `texterkennung-it-anleitung.md` beschreibt neu: dass die
  Texterkennung im Paket liegt, den Ort im Programmordner, die Versionen mit Prüfsummen, wie ein Teil getauscht wird
  (Version wechseln, G-114) und dass sie nicht mehr in den Programmordner des Anwenders installiert werden muss. Sie
  bleibt **nicht** im Paket (wie heute), solange der architect nichts anderes begründet.

### G. Übergreifend und Abnahme

- **AK-34 (Erkennung unverändert) [L].** Am Referenz-Ticket aus der Übersicht und am Beispieltext der Sichtprüfung ist
  die Fundliste eines Scans mit dem Programm aus dem Paket (Laufzeit aus dem Paket) gleich der des Stands vor diesem
  Feature (Typ, Bereich, Konfidenz, Quelle; Vergleich alt gegen neu; `ReferenzTicketStand`). Das Feature ändert keinen
  Erkenner; darum gibt es keine Fehlalarm-Messung am Ticket-Korpus.
- **AK-35 (bestehende Läufe gegen das Paket) [L].** Die bestehenden Probeläufe (`HauptprobeIT`, `ProbestartIT`,
  `StartketteIT`, `SpurenfreiheitIT`) laufen zusätzlich gegen das **entpackte** Paket (ZIP in einen Testordner mit
  Leerzeichen entpackt) mit der Laufzeit aus dem Paket und sind grün, einschließlich Tresor einrichten, Begriff
  merken und Datei speichern. Wo ein Lauf Tesseract braucht und der Prüfrechner es nicht hat, steht er als
  „übersprungen“ im Bericht, nie als bestanden.
- **AK-36 (kein Klartext in neuen Texten) [L].** Alle neuen und geänderten Texte (Startmeldungen, Liesmich, Meldungen
  zur unvollständigen Installation) nennen nie Pfad, Dateinamen einer Anwenderdatei, Eingabetext oder Fundtext. Das
  Paket legt keine Protokolldatei an.
- **AK-37 (Größe wird berichtet) [Prüfer].** Der Prüfbericht nennt die Größe der ZIP und des entpackten Ordners und die
  Dauer des Entpackens auf dem Prüfrechner. Eine Grenze gibt es nicht (OF-8).
- **AK-38 (Abnahme am sauberen Rechner) [S].** Der Nutzer (oder der Prüfer mit dem Nutzer) nimmt das Paket auf einem
  Rechner ab, auf dem **weder Java noch Tesseract** installiert sind (oder, wenn es keinen gibt, mit dem Hinweis
  „nicht geprüft“ im Bericht, OF-6): (1) ZIP in einen Ordner des eigenen Benutzers entpacken; (2) `SkillShield.cmd`
  doppelklicken, das Fenster „SkillShield“ öffnet sich, die Eingabeaufforderung schließt sich sofort; (3) einen
  erfundenen Text einfügen, scannen, für die KI kopieren; (4) ein erfundenes PNG-Bild mit dem Satz aus AK-18 laden:
  der Text erscheint, die Rückfrage zum Vergleich mit dem Bild erscheint; (5) es gab keine Rückfrage zu
  Administratorrechten, keinen Installer, keine Meldung zu Java und keine Meldung zur Texterkennung. Dazu die
  Sichtprüfung `oberflaeche-mvp/sichtpruefung.md`.

## Alt-Kriterien und Vereinbarungen, die dieses Feature bewusst ändert

Der architect passt dazu die zugehörigen Tests und Dokumente an. Ein Alt-Kriterium, das hier nicht steht, gilt
unverändert.

| Alt-Kriterium oder Vereinbarung | Änderung durch |
|---------------------------------|----------------|
| **Vereinbarung vom 15.12.2026** („Tesseract unter `C:\Program Files\Tesseract-OCR`, nicht im Paket“), `datei-import-screenshots` D-14 (fester Ort), F-4, F-5, Freigabe 11.12.2026 („Tesseract lokal installiert“) | AK-18, AK-19, AK-23: Tesseract, Sprachmodelle und `jnidispatch.dll` liegen im Paket (Freigabe des Nutzers vom 21.12.2026). Ein fester Ort bleibt, aber im Programmordner. |
| `datei-import-screenshots` AK-34 (fester Ort) | AK-19: Sinn bleibt (kein Einfluss von Eingabe, Umgebung, Einstellung), der Ort ist neu. |
| `datei-import-screenshots` Besitzer- und Rechteprüfung (`OrtPruefung`, G-120, G-124), Teile von AK-80 | AK-22, OF-4: Die Prüfung „Anwender darf nicht schreiben, Besitzer ist ein Systemkonto“ kann im Programmordner des Anwenders nie erfüllt sein. |
| `datei-import-screenshots` AK-80 und AK-81 („Auslieferungsordner bleibt bei zehn Dateien“, IT-Anleitung nicht im Paket) | AK-2, AK-31, AK-33 |
| `einsatzreife` AK-11 und AK-47 (Positivliste von zehn Dateien, Byte-Gleichheit mit den Quellen), `PaketInhaltIT.POSITIVLISTE` | AK-2, AK-32 |
| `einsatzreife` AK-12 (verbotene Endungen im Paket, zum Beispiel `.xml`, `.class`) | AK-3: Die Verbote „keine Tresordatei, kein Quelltext, kein aktives Profil, kein Referenz-Ticket“ gelten weiter für den ganzen Ordner. Die Liste der verbotenen Endungen gilt für alle Dateien **außerhalb** der Ordner der Laufzeit und der Texterkennung; für diese zwei Ordner legt der architect eine eigene, begründete Liste fest. |
| `einsatzreife` AK-17 (`StartskriptOhneJavaIT`: ohne Java 21 meldet das Textfenster den Installationsbefehl, Rückgabewert 1) | AK-10, AK-11, AK-14: Ohne Java startet das Programm. Der Test wird zu „Start ohne installiertes Java gelingt“ und „Paket unvollständig“. |
| `einsatzreife` AK-1 und AK-44 (Start mit Java des Suchpfads) und README „Programm starten“ („Voraussetzung: Java 21 oder neuer“, Suche der ersten `javaw.exe` im PATH) | AK-10, AK-11, AK-31 |
| README „Auslieferung“ („genau diese zehn Dateien“, „Eine ZIP-Datei erzeugt der Build nicht“), Plan.md Nachtrag 07.12.2026 („Java 21 wird auf dem Zielrechner vorausgesetzt; ein Installationspaket gibt es nicht“), `erste-schritte.md` Abschnitte „Voraussetzungen“ und „Start“ | AK-1, AK-2, AK-31 |
| README „Bilder“ und Lizenztabelle („Tesseract … nicht im Paket, von der IT am festen Ort installiert“), `dateien-anleitung.md` Abschnitt Bilder (soweit er die IT-Installation nennt) | AK-29, AK-31 |

## Abgrenzung (nicht Teil dieses Features)

- Ein echtes Setup (`.exe` oder `.msi`) mit Startmenü-Eintrag, Deinstallation und Eintrag in der Registry. Dafür wäre
  WiX als neues Build-Werkzeug nötig; es ist **nicht freigegeben**. Das wäre eine spätere Stufe.
- Signierung der Dateien oder des Pakets; Update-Funktion; automatische Suche nach neuen Versionen.
- Weitere Härtung gegen lokale Angreifer (zum Beispiel Prüfsummenprüfung der Texterkennung beim Laden, Rechteprüfung
  der Ordner) über das hinaus, was heute schon besteht und in OF-4 entschieden wird.
- Neue Erkenner, geänderte Regeln, geänderte Oberfläche oder geänderte Bedienung des Hauptfensters.
- Neue Sprachmodelle außer `deu` und `eng`; andere Betriebssysteme als Windows 64 Bit; ein Paket ohne Texterkennung.
- Apache POI und jede weitere Fremdbibliothek.
- Verteilung (Ablage der ZIP auf einem Server, Mail, Software-Verteilung der IT).
- Ein Windows-Dienst, eine Datei-Zuordnung oder eine Erweiterung des Explorer-Menüs.

## Bezug zu Plan.md

- Kap. 2 (Grundprinzipien): offline (Paket lädt nichts nach, Bau lädt nichts), keine KI im Produkt (Auslegung von
  Tesseract als lokales, nicht lernendes Erkennungsmodell bleibt nach Kap. 9 und `datei-import-screenshots` D-8),
  der Mensch entscheidet, umkehrbar, strukturerhaltend (unverändert, AK-34).
- Kap. 4 (Technologie): Java 21 und Maven; keine neue Fremdbibliothek, kein neues Plugin (AK-9).
- Kap. 9 (Bilder/Screenshots): die Texterkennung liegt jetzt im Paket (AK-18 bis AK-24).
- Kap. 14 (Roadmap, v1.0 „Paket + Freigabeunterlagen“) und Nachtrag vom 07.12.2026 „Auslieferung“: Stufe 1 des
  Pakets (AK-1 bis AK-9). Der Nachtrag wird geändert (AK-31).

## Offene Fragen

- **OF-1 (Paketbau ohne neues Plugin).** `jlink` und `jpackage` gehören zum JDK 21. Geht der Bau von Laufzeit und ZIP
  mit dem vorhandenen Surefire-Schritt (`PaketBauSchritt`) und den Werkzeugen des JDK, ohne neues Maven-Plugin und
  ohne neue Bibliothek? Das klärt der architect. Wenn nicht, ist das **eine Frage an den Nutzer** zur Freigabe; sie
  wird nicht stillschweigend vorausgesetzt (AK-9).
- **OF-2 (Quelle der Tesseract-Dateien beim Bau).** Heute liegt Tesseract installiert unter
  `C:\Program Files\Tesseract-OCR\` auf dem Baurechner. Woher nimmt der Bau die Dateien, ohne etwas aus dem Netz zu
  laden und ohne nach `C:\Program Files` zu schreiben? Zu klären durch den architect: ein Ordner außerhalb von
  `C:\Program Files` (zum Beispiel im Projekt, aber außerhalb von Git, oder ein vom Nutzer genannter Ort), ob die
  Dateien ins Git-Repository gehören (Größe, Lizenz), welche DLLs die Programmbibliothek wirklich braucht, welcher
  Installer (Herausgeber, Version) die Quelle ist (im Projekt nicht festgehalten, siehe IT-Anleitung) und wie der Bau
  die Prüfsummen gegen `messung-t2.txt` prüft.
- **OF-3 (Wann entsteht das Paket).** Soll die ZIP bei **jedem** `mvn clean verify` entstehen (dann braucht jeder
  Baurechner die Quelle aus OF-2) oder nur, wenn die Quelle vorhanden ist? Vorschlag: Der normale Build bleibt ohne
  Quelle grün und meldet in einem Satz, dass keine ZIP entstand; mit Quelle entsteht die ZIP. Eine ZIP ohne
  Texterkennung gibt es nie (AK-8). Der Nutzer entscheidet.
- **OF-4 (Besitzer- und Rechteprüfung im Paket).** Die heutige Prüfung (Anwender darf nicht schreiben, Besitzer ist ein
  Systemkonto) kann im Programmordner des Anwenders nicht gelten. Soll sie für das Paket entfallen und nur „Datei
  vorhanden und nicht leer“ bleiben, oder soll eine feste Prüfsumme der Dateien vor dem Laden geprüft werden
  (`datei-import-screenshots` F-6, damals „zunächst nein“)? Vorschlag des product-owner im Sinn der Vorgabe „keine
  weitere Härtung gegen lokale Angreifer“: Die Rechteprüfung entfällt für das Paket; die Prüfsummen stehen in
  `Stand.txt` zum manuellen Vergleich durch die IT. Der Nutzer entscheidet, weil das eine bestehende
  Sicherheitsfunktion ändert.
- **OF-5 (Lizenzen und Systembibliotheken der Texterkennung).** Die IT-Anleitung und das README halten fest, dass die
  Lizenzen der weiteren DLLs des Tesseract-Installers (zum Beispiel Leptonica) **nicht geprüft** sind. Für die
  Weitergabe müssen sie bekannt sein (AK-27, AK-28). Offen ist auch, ob Tesseract auf dem Zielrechner die
  Laufzeitbibliothek von Visual C++ braucht und ob sie mitgeliefert werden darf oder als Voraussetzung in der
  Liesmich-Datei steht. Der architect stellt fest, welche DLLs gebraucht werden; die Lizenzprüfung braucht den
  Nutzer oder die KV.
- **OF-6 (Prüfrechner).** Gibt es einen Rechner (oder eine virtuelle Maschine) ohne Java und ohne Tesseract für die
  Abnahme AK-38? Ohne ihn sind nur die simulierten Prüfungen in `mvn verify` (Suchpfad nur `System32`) möglich, und
  AK-38 steht im Bericht als „nicht geprüft“.
- **OF-7 (Rückfall auf installiertes Java).** AK-11 legt fest: Die Laufzeit im Paket hat Vorrang, und ohne sie startet
  nichts mit einem anderen Java. Das macht den Start eindeutig, beendet aber den bisherigen Weg „nur JAR plus
  `SkillShield.cmd` mit Java im Suchpfad“. Soll dieser Weg als Rückfall bleiben? Vorschlag: nein; Entwickler starten
  mit `java -jar`, Anwender mit dem Paket.
- **OF-8 (Vorgaben des product-owner).** Die Grenzen 150 Zeichen Pfadlänge (AK-4), 200 Wörter für die Liesmich-Datei
  (AK-30) und „keine Größengrenze“ (AK-37) sind Vorgaben des product-owner, damit die Kriterien prüfbar sind. Der Nutzer
  kann andere nennen; Vorschlag: so lassen.
- **OF-9 (Windows-Sicherheitswarnung und Virenschutz).** Eine ZIP aus dem Netz oder von einer Freigabe trägt in Windows
  eine Herkunftsmarkierung; unsignierte `.cmd`- und `.dll`-Dateien können SmartScreen oder den Virenschutz auslösen.
  Das Feature signiert nicht (Abgrenzung). Soll die Liesmich-Datei einen Weg nennen (zum Beispiel „Eigenschaften der
  ZIP, Zulassen“), oder verweist sie nur an den Ansprechpartner (AK-30 e)? Vorschlag: nur an den Ansprechpartner; die
  IT kann das Paket im Virenschutz freigeben.
