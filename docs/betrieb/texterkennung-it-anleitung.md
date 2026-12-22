# Texterkennung für Bilder: Anleitung für die IT

Diese Anleitung ist für die IT. Sie beschreibt, wo die Texterkennung im Paket liegt und was Sie tun, wenn ein Teil ersetzt werden muss. Sie liegt im Projekt unter `docs/betrieb/` und gehört **nicht** zum Programmordner der Anwender. Alle Beispiele sind erfunden.

Die Anwender-Anleitung für Bilder steht in `docs/betrieb/dateien-anleitung.md` (im Paket `Anleitung-Dateien.txt`), Abschnitt „Bilder und Screenshots“.

## Wofür diese Anleitung ist

SkillShield liest Text aus Bildern mit Tesseract. Tesseract ist eine Texterkennung, die lokal auf dem Rechner läuft. Das Programm hat keinen Netzcode. Es lädt Tesseract erst, wenn ein Bild gelesen wird. Start, Text, Word, Excel und PDF laden nichts davon.

**Seit dem 21.12.2026 liegt die Texterkennung im Paket (in der ZIP).** Die IT muss sie nicht mehr installieren. Eine Installation unter `C:\Program Files` ist nicht mehr nötig, und das Programm sucht dort nicht mehr.

Die Texterkennung ist ein lokales Erkennungsmodell (Tesseract ist ein lokales neuronales Netz). Es lernt nicht und erfindet keinen Text. Sie macht Fehler und übersieht Text. Die Anwender wissen das aus ihrer Anleitung und bestätigen es vor dem Speichern.

## Was am festen Ort liegen muss

Der feste Ort ist der Ordner `texterkennung` neben `skillshield.jar` im Programmordner. Das Programm findet ihn über den Ort seiner eigenen JAR. Es liest ihn nicht aus einer Einstellung, einer Umgebungsvariable oder einer Datei. Der Ort ist im Programm fest eingebaut. Dort liegen (29 Dateien):

- Tesseract **v5.4.0** für Windows (64 Bit) mit der Programmbibliothek `libtesseract-5.dll` und den 25 DLLs, von denen sie abhängt.
- Der Ordner `tessdata` mit den Sprachmodellen `deu.traineddata` und `eng.traineddata` (rund 15,4 und 4,1 Megabyte). Die Fassung „Standard“ ist angenommen. Belegt sind nur Größe und Prüfsumme.
- Die Datei `jnidispatch.dll` aus der Bibliothek JNA.

Fehlt etwas, lehnt das Programm jedes lesbare Bild mit der Meldung zur Texterkennung ab (siehe „Wenn etwas fehlt“). Alles andere läuft weiter.

Im ganzen Pfad des Programmordners (auch im Benutzernamen) sollten nur Buchstaben von a bis z mit ä, ö, ü und ß, Ziffern und Leerzeichen stehen. Das Programm gibt den Pfad der Modelle in der Windows-Zeichentabelle 1252 an Tesseract. Ein Zeichen außerhalb davon ergibt die Meldung zum Sprachmodell. Auf einem Rechner mit anderer Zeichentabelle kann schon ein Umlaut im Pfad scheitern. Das wurde nur mit Windows-1252 geprüft.

## Herkunft und Prüfsummen

**Tesseract.** Das Tesseract-Projekt liefert keinen eigenen Windows-Installer. Der Plan empfiehlt den Windows-Installer der UB Mannheim. Welcher Installer auf dem Baurechner benutzt wurde, ist im Projekt nicht festgehalten. Der Bau kopiert die Dateien aus dieser Installation (nur lesend) in das Paket und prüft jede Datei vorher gegen die Soll-Liste `docs/features/installationspaket/texterkennung-soll.txt` (Name, Größe, Prüfsumme). Weicht ein Teil ab, scheitert der Bau. Gemessen sind die Version (v5.4.0), die Dateinamen, die Größen und die Prüfsummen der Programmbibliothek, der Leptonica-Bibliothek und der beiden Modelle. Sie stehen in `docs/features/datei-import-screenshots/messung-t2.txt`, Abschnitt 2. Die Modelle `deu` und `eng` stammen aus dem Tesseract-Projekt. Ihre Lizenz ist Apache-2.0. Die Lizenzen der übrigen DLLs stehen in `Lizenzen.txt` im Programmordner.

**jnidispatch.dll.** Die Datei kommt aus dem JAR `jna-5.19.1.jar` (JNA 5.19.1, Lizenz Apache-2.0). Im JAR liegt sie unter `com/sun/jna/win32-x86-64/jnidispatch.dll`. Sie ist 273 408 Byte groß. Die Prüfsumme (SHA-256) steht in `docs/features/datei-import-screenshots/messung-t2.txt`, Abschnitt 6a. Hier steht sie mit Absicht nicht: Es gibt nur eine Stelle, an der sie gepflegt wird.

Prüfen Sie die Datei im entpackten Paket mit der Prüfsumme aus dieser Messung (im Programmordner):

```
Get-FileHash -Algorithm SHA256 ".\texterkennung\jnidispatch.dll"
```

Vergleichen Sie das Ergebnis mit dem Wert in Abschnitt 6a. Dasselbe gilt für die Programmbibliothek und die Modelle (Abschnitt 2). Bei einer neuen JNA-Version muss die Datei getauscht und die Prüfsumme neu abgelegt werden (siehe den Abschnitt Version wechseln oder Modelle tauschen).

**Prüfsummen im Paket.** Die Prüfsummen aller 29 Teile stehen in `Stand.txt` im Programmordner. Gepflegt werden sie nur an zwei Stellen: in der Soll-Liste `docs/features/installationspaket/texterkennung-soll.txt` und in `docs/features/installationspaket/messung-t1.txt`. `Stand.txt` wird beim Bau aus der Soll-Liste erzeugt.

**Grenzen der Prüfung (G-120).** Geprüft werden nur Vorhandensein und Größe der benannten Dateien der Texterkennung, nicht Inhalt, Rechte oder Besitzer. Der Programmordner ist für den Anwender schreibbar. Die IT kann die Prüfsummen aus `Stand.txt` von Hand vergleichen.

## Java-Fassung wechseln

Das Programm läuft mit der Java-21-Laufzeit im Ordner `laufzeit` des Pakets (sie stammt aus dem JDK des Baurechners). Die Tests sind an Temurin 21.0.13 gebunden. Das gilt auch für die Liste der Bildleser des JDK im Test `BildLeserIT`. Lassen Sie **bei jedem Wechsel der Java-Fassung vor dem Ausrollen die Tests laufen** (`mvn verify`, nur mit dem erlaubten Fehlschlag `LaufzeitUnterLastTest`). Besonders wichtig ist der Stolperdraht zu den Bildlesern. Schlägt er an, rollen Sie die Fassung nicht aus.

## Läuft die Texterkennung?

So prüfen Sie die Texterkennung ohne echte Daten:

1. Legen Sie mit einem Zeichenprogramm ein Bild an. Schreiben Sie nur einen erfundenen Satz hinein, zum Beispiel: `Der Server srv-test01.kvbsp.local antwortet nicht.` Wählen Sie eine große Schrift (mindestens Größe 20) und speichern Sie das Bild als PNG.
2. Starten Sie SkillShield mit `SkillShield.cmd` und wählen Sie „Datei öffnen …“.
3. Wählen Sie das Bild. Die Statuszeile zeigt zuerst „Texterkennung läuft …“.
4. Läuft die Texterkennung, steht danach „Datei geladen: Bild (PNG)“ mit Größe und Zahl der Wörter in der Statuszeile. Das Eingabefeld zeigt den gelesenen Satz.
5. Nehmen Sie niemals ein echtes Bild für diesen Test.

Für Entwickler: Die Tests mit der echten Texterkennung (zum Beispiel `TesseractAnbindungEchtTest`) werden übersprungen, wenn Tesseract fehlt. Mit der Systemeigenschaft `skillshield.texterkennung.pflicht=true` schlagen sie dann fehl. So fällt auf, dass die Installation unvollständig ist. Diese Tests und der Bau des Pakets lesen die Installation unter `C:\Program Files\Tesseract-OCR\` auf dem Baurechner (nur lesend). Auf dem Rechner der Anwender wird sie nicht gebraucht.

## Wenn etwas fehlt

Das Programm meldet fehlende Teile immer mit festen Texten und nennt nie einen Pfad.

- „Die Texterkennung ist nicht verfügbar“: Die Programmbibliothek oder `jnidispatch.dll` fehlt oder ist leer. Das Programm meldet das bei **jedem lesbaren Bild**. Ein Bild, das sich schon vorher nicht lesen lässt, lehnt es als kein gültiges Dokument ab.
- „Das Sprachmodell deu“, „Das Sprachmodell eng“ oder „Die Sprachmodelle deu und eng“: Ein Modell fehlt, ist leer oder ist beschädigt. Die Meldung nennt, welches.
- „Die Texterkennung ist fehlgeschlagen“: Der Fehler lag in der Erkennung selbst. Wiederholt er sich, prüfen Sie den Ordner `texterkennung` im Programmordner und die Java-Fassung.

Die Anwender werden in allen diesen Fällen an die IT verwiesen. Das Programm prüft den festen Ort bei jedem Bild neu. Behebt die IT den Fehler, wird das nächste Bild wieder angenommen; das ist im Test mit einem nachgestellten Ort belegt. Ob nach jedem möglichen Fehler ein Neustart nötig ist, wurde nicht für jede Lage geprüft. Im Zweifel starten Sie das Programm neu. Bei hängender Erkennung gilt G-116.

## Version wechseln oder Modelle tauschen (G-114)

Ein anderes Tesseract, andere Sprachmodelle (zum Beispiel „schnell“ statt „Standard“), eine andere Auflösung oder eine andere Zahl von Rechenkernen kann den gelesenen Text ändern. Die Zahlen in der Anleitung der Anwender gelten nur für die gemessene Auswahl. Wiederholen Sie nach jedem Wechsel die Gütemessung (Test `BildGueteTest` im Modul `skillshield-io`, volle Messung mit `-Dskillshield.guete.voll=true`). Vergleichen Sie sie mit `docs/features/datei-import-screenshots/messung-t13.txt`. Sind die Zahlen schlechter, müssen die Anleitung der Anwender und die bekannten Grenzen G-121 bis G-123 angepasst werden.

**Einen Teil tauschen.** Ein Teil der Texterkennung wird im Bau getauscht, nicht von Hand im fertigen Programmordner:

1. Legen Sie die neue Datei auf dem Baurechner in die Installation unter `C:\Program Files\Tesseract-OCR\` (bei `jnidispatch.dll`: in das JNA-JAR im lokalen Maven-Speicher).
2. Tragen Sie Größe und Prüfsumme der neuen Datei in die Soll-Liste und in `messung-t1.txt` ein.
3. Prüfen Sie die Lizenz. Eine neue DLL braucht einen Eintrag in `Lizenzen.txt` und ihren Lizenztext im Ordner `lizenzen`. Sonst kommt sie nicht ins Paket.
4. Bauen Sie das Paket neu mit `mvn clean verify`. Der Bau prüft jede Datei gegen die Soll-Liste.
5. Wiederholen Sie die Gütemessung (siehe oben) und tragen Sie die neue Version in die Dokumente ein.

Tauschen Sie eine Datei dagegen nur in einem entpackten Ordner aus, ändert das Paket sich ohne Prüfung. Das Programm prüft dann nur, ob die Datei vorhanden und nicht leer ist (G-120).

## Abstürze und Absturzberichte (G-113)

Ein Fehler im nativen Teil der Texterkennung kann sich in Java nicht abfangen lassen. Das Programm endet dann, und die Zuordnung der Sitzung geht verloren. Der Start in `SkillShield.cmd` schaltet die Fehlerdatei der Java-Laufzeit (`-XX:ErrorFile=NUL`) und das Speicherabbild der Java-Laufzeit (`-XX:-CreateCoredumpOnCrash`) ab.

**Windows kann trotzdem einen Absturzbericht mit Speicherinhalt anlegen.** Er kann Klartext enthalten, zum Beispiel erkannten Text oder Grauwerte des Bildes. Die Windows-Fehlerberichterstattung legt Berichte mit Speicherabbild in Warteschlangen- und Archivordnern ab, im Benutzerprofil und unter ProgramData. Das ist eine Einschätzung der Sicherheitsprüfung. Es wurde im Projekt nicht gemessen. Ein fehlender Eintrag für lokale Abbilder genügt nicht: Er ist nur die Voreinstellung von Windows und schaltet die eigene Ablage der Fehlerberichterstattung nicht ab. Legen Sie darum per Richtlinie fest:

- **Lokale Speicherabbilder für `javaw.exe`:** Nehmen Sie `javaw.exe` von der Windows-Fehlerberichterstattung aus. Oder schalten Sie die Fehlerberichterstattung auf diesen Rechnern ab.
- **Das Hochladen von Berichten** der Windows-Fehlerberichterstattung: Schalten Sie es ab.
- Behandeln Sie die Berichtsordner im Benutzerprofil und unter ProgramData wie Originaldaten.

Absturzberichte können Klartext enthalten. Wo genau Ihre Windows-Fassung diese Richtlinien führt, hängt von der Fassung ab. Es sind nur Richtlinien gemeint, keine Befehle, die Rechte lockern. Diese Einstellungen wurden im Projekt nicht geprüft.

## Was nicht geprüft ist

- Windows-Absturzberichte nach einem Absturz der Erkennung.
- Ob die native Texterkennung Netzverbindungen aufbaut (nur auf der Java-Seite gemessen: keine Namensauflösung, keine Verbindung).
- Eine echt hängende native Erkennung.
- Der Ersatzweg von JNA, wenn das Laden scheitert (Entpacken in einen Ordner): Geprüft ist nur der Erfolgsweg.
- Der Start mit erhöhten Rechten.
- Echte Bildschirmfotos.
- Rechner mit einer anderen Zeichentabelle als Windows-1252 (Pfade mit Umlauten).
- Der echte Doppelklick auf einem frischen Windows ohne Java und ohne Tesseract.
- Die Prüfung der Abhängigkeiten auf bekannte Sicherheitslücken (dependency-check) wurde nicht ausgeführt.
