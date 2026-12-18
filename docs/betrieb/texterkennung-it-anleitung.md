# Texterkennung für Bilder: Anleitung für die IT

Diese Anleitung ist für die IT. Sie beschreibt, was auf dem Rechner liegen muss, damit SkillShield Text aus Bildern lesen kann. Sie liegt im Projekt unter `docs/betrieb/` und gehört **nicht** zum Auslieferungsordner der Anwender. Der Auslieferungsordner bleibt bei zehn Dateien. Alle Beispiele sind erfunden.

Die Anwender-Anleitung für Bilder steht in `docs/betrieb/dateien-anleitung.md` (im Paket `Anleitung-Dateien.txt`), Abschnitt „Bilder und Screenshots“.

## Wofür diese Anleitung ist

SkillShield liest Text aus Bildern mit Tesseract. Tesseract ist eine Texterkennung, die lokal auf dem Rechner läuft. Das Programm hat keinen Netzcode. Es lädt Tesseract erst, wenn ein Bild gelesen wird. Start, Text, Word, Excel und PDF laden nichts davon.

Die Texterkennung ist ein lokales Erkennungsmodell (Tesseract ist ein lokales neuronales Netz). Es lernt nicht und erfindet keinen Text. Sie macht Fehler und übersieht Text. Die Anwender wissen das aus ihrer Anleitung und bestätigen es vor dem Speichern.

## Was am festen Ort liegen muss

Der feste Ort ist `C:\Program Files\Tesseract-OCR\`. Das Programm liest ihn nicht aus einer Einstellung, einer Umgebungsvariable oder einer Datei. Der Ort ist im Programm fest eingebaut. Dort müssen liegen:

- Tesseract **v5.4.0** für Windows (64 Bit) mit der Programmbibliothek `libtesseract-5.dll` und den DLLs, von denen sie abhängt.
- Der Ordner `tessdata` mit den Sprachmodellen `deu.traineddata` und `eng.traineddata` (Fassung „Standard“, rund 15,4 und 4,1 Megabyte).
- Die Datei `jnidispatch.dll` aus der Bibliothek JNA.

Fehlt etwas, lehnt das Programm jedes lesbare Bild mit der Meldung zur Texterkennung ab (siehe „Wenn etwas fehlt“).

## Herkunft und Prüfsummen

**Tesseract.** Das Tesseract-Projekt liefert keinen eigenen Windows-Installer. Der Plan empfiehlt den Windows-Installer der UB Mannheim. Welcher Installer auf dem Prüfrechner benutzt wurde, ist im Projekt nicht festgehalten. Gemessen sind die Version (v5.4.0), die Dateinamen, die Größen und die Prüfsummen der Programmbibliothek, der Leptonica-Bibliothek und der beiden Modelle. Sie stehen in `docs/features/datei-import-screenshots/messung-t2.txt`, Abschnitt 2. Die Modelle `deu` und `eng` stammen aus dem Tesseract-Projekt. Ihre Lizenz ist Apache-2.0.

**jnidispatch.dll.** Die Datei kommt aus dem JAR `jna-5.19.1.jar` (JNA 5.19.1, Lizenz Apache-2.0). Im JAR liegt sie unter `com/sun/jna/win32-x86-64/jnidispatch.dll`. Sie ist 273 408 Byte groß. Die Prüfsumme (SHA-256) steht in `docs/features/datei-import-screenshots/messung-t2.txt`, Abschnitt 6a. Hier steht sie mit Absicht nicht: Es gibt nur eine Stelle, an der sie gepflegt wird.

Prüfen Sie die Datei nach dem Ablegen mit der Prüfsumme aus dieser Messung:

```
Get-FileHash -Algorithm SHA256 "C:\Program Files\Tesseract-OCR\jnidispatch.dll"
```

Vergleichen Sie das Ergebnis mit dem Wert in Abschnitt 6a. Dasselbe gilt für die Programmbibliothek und die Modelle (Abschnitt 2). Bei einer neuen JNA-Version muss die IT die Datei tauschen und die Prüfsumme neu ablegen.

## Besitzer und Rechte

Das Programm prüft **vor jedem Laden**, ob der feste Ort geschützt ist. Es prüft den Ordner, `libtesseract-5.dll`, `jnidispatch.dll`, den Ordner `tessdata` und beide Modelle. Eine Datei oder ein Ordner ist geschützt, wenn beides stimmt:

- Der angemeldete Benutzer darf nicht schreiben.
- Der Besitzer ist SYSTEM, TrustedInstaller oder die Gruppe der Administratoren.

Benutzer dürfen nur lesen und ausführen. Kann das Programm Rechte oder Besitzer nicht feststellen, lehnt es ab. Es schlägt immer zur sicheren Seite hin fehl.

**Achtung beim Ablegen.** Wer eine Datei anlegt, wird zunächst ihr Besitzer. Der Besitzer bekommt über den geerbten Eintrag ERSTELLER-BESITZER Vollzugriff und darf die Rechte ändern. Legt ein Benutzerkonto die Datei an, wird dieses Konto Besitzer und die Datei wird abgelehnt (so auf dem Prüfrechner). Wie es bei einem Administrator mit erhöhten Rechten ist, wurde nicht geprüft. Prüfen Sie den Besitzer immer. Dazu dienen nach dem Ablegen für jede Datei diese Befehle:

```
icacls "C:\Program Files\Tesseract-OCR"
icacls "C:\Program Files\Tesseract-OCR\jnidispatch.dll"
(Get-Acl "C:\Program Files\Tesseract-OCR\jnidispatch.dll").Owner
```

Der Besitzer darf auf einem Rechner mit Rechtepflege nicht der angemeldete Benutzer sein. Wie Sie den Besitzer setzen, hängt von Ihrer Rechteverwaltung ab. Diese Befehle wurden im Projekt nicht ausgeführt, und es wurde nichts nach `C:\Program Files` geschrieben.

**Grenzen der Prüfung (G-120).** Das Programm prüft Rechte und Besitzer nur für die genannten Dateien. Die rund 25 weiteren DLLs im Ordner prüft es nicht. Ihr Schutz ist Sache der IT. Legen Sie sie mit denselben Rechten ab.

**Erkennen der Administratoren-Gruppe (G-124).** Der Name dieser Gruppe hängt von der Sprache von Windows ab. Das Programm erkennt sie darum über ein Verhalten von Java, das nicht zugesichert ist. Ändert eine neue Java-Fassung dieses Verhalten, lehnt das Programm Bilder ab, bis es angepasst ist. Ein Leck entsteht dadurch nicht.

## Java-Fassung wechseln

Das Programm läuft mit Java 21. Die Tests sind an Temurin 21.0.13 gebunden. Das gilt auch für die Liste der Bildleser des JDK im Test `BildLeserIT`. Lassen Sie **bei jedem Wechsel der Java-Fassung vor dem Ausrollen die Tests laufen** (`mvn verify`, nur mit dem erlaubten Fehlschlag `LaufzeitUnterLastTest`). Besonders wichtig sind die Stolperdrähte zur Besitzer-Prüfung (G-124) und zu den Bildlesern. Schlägt einer an, rollen Sie die Fassung nicht aus.

## Läuft die Texterkennung?

So prüfen Sie die Texterkennung ohne echte Daten:

1. Legen Sie mit einem Zeichenprogramm ein Bild an. Schreiben Sie nur einen erfundenen Satz hinein, zum Beispiel: `Der Server srv-test01.kvbsp.local antwortet nicht.` Wählen Sie eine große Schrift (mindestens Größe 20) und speichern Sie das Bild als PNG.
2. Starten Sie SkillShield mit `SkillShield.cmd` und wählen Sie „Datei öffnen …“.
3. Wählen Sie das Bild. Die Statuszeile zeigt zuerst „Texterkennung läuft …“.
4. Läuft die Texterkennung, steht danach „Datei geladen: Bild (PNG)“ mit Größe und Zahl der Wörter in der Statuszeile. Das Eingabefeld zeigt den gelesenen Satz.
5. Nehmen Sie niemals ein echtes Bild für diesen Test.

Für Entwickler: Die Tests mit der echten Texterkennung (zum Beispiel `TesseractAnbindungEchtTest`) werden übersprungen, wenn Tesseract fehlt. Mit der Systemeigenschaft `skillshield.texterkennung.pflicht=true` schlagen sie dann fehl. So fällt auf, dass die Installation unvollständig ist.

## Wenn etwas fehlt

Das Programm meldet fehlende Teile immer mit festen Texten und nennt nie einen Pfad.

- „Die Texterkennung ist nicht verfügbar“: Die Programmbibliothek oder `jnidispatch.dll` fehlt, der Ort ist nicht geschützt, oder der Besitzer stimmt nicht. Das Programm meldet das bei **jedem lesbaren Bild**. Ein Bild, das sich schon vorher nicht lesen lässt, lehnt es als kein gültiges Dokument ab.
- „Das Sprachmodell deu“, „Das Sprachmodell eng“ oder „Die Sprachmodelle deu und eng“: Ein Modell fehlt, ist leer, ist beschädigt oder nicht geschützt. Die Meldung nennt, welches.
- „Die Texterkennung ist fehlgeschlagen“: Der Fehler lag in der Erkennung selbst. Wiederholt er sich, prüfen Sie die Installation und die Java-Fassung.

Die Anwender werden in allen diesen Fällen an die IT verwiesen. Das Programm prüft den festen Ort bei jedem Bild neu. Behebt die IT den Fehler, wird das nächste Bild wieder angenommen; das ist im Test mit einem nachgestellten Ort belegt. Ob nach jedem möglichen Fehler ein Neustart nötig ist, wurde nicht für jede Lage geprüft. Im Zweifel starten Sie das Programm neu. Bei hängender Erkennung gilt G-116.

## Version wechseln oder Modelle tauschen (G-114)

Ein anderes Tesseract, andere Sprachmodelle (zum Beispiel „schnell“ statt „Standard“), eine andere Auflösung oder eine andere Zahl von Rechenkernen kann den gelesenen Text ändern. Die Zahlen in der Anleitung der Anwender gelten nur für die gemessene Auswahl. Wiederholen Sie nach jedem Wechsel die Gütemessung (Test `BildGueteTest` im Modul `skillshield-io`, volle Messung mit `-Dskillshield.guete.voll=true`). Vergleichen Sie sie mit `docs/features/datei-import-screenshots/messung-t13.txt`. Sind die Zahlen schlechter, müssen die Anleitung der Anwender und die bekannten Grenzen G-121 bis G-123 angepasst werden.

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
- Die Prüfung der Abhängigkeiten auf bekannte Sicherheitslücken (dependency-check) wurde nicht ausgeführt.
