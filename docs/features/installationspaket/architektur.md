# Architektur: Installationspaket, Stufe 1 (`installationspaket`)

Stand: 21.12.2026. Geschrieben vom architect. Grundlage: `anforderung.md` (AK-1 bis AK-38, OF-1 bis OF-9), der Auftrag
des Nutzers vom 21.12.2026 (ZIP-Ordner mit eigener Java-Laufzeit und Tesseract 5 mit `deu`/`eng`, keine Adminrechte,
kein Installer, kein WiX) und die Vorentscheidungen der Hauptsitzung zu OF-3, OF-4, OF-6 bis OF-9. Kein neuer
Erkenner, keine geänderte Erkennungsregel, keine neue Bibliothek, kein neues Build-Plugin, keine Änderung an einer
`pom.xml`.

## 1. Lösungsansatz

Der vorhandene Bauschritt `PaketBauSchritt` (Surefire-Ausführung `paket-bauen`, kein eigenes Plugin) baut den
Programmordner `skillshield-app/target/SkillShield` wie heute und legt zusätzlich hinein:

1. **Laufzeit:** Ein mit `jlink` gebautes Java-21-Laufzeitbild im Unterordner `laufzeit`. `jlink` wird wie schon in
   `Laufzeitbild` (Testcode seit einsatzreife T-1) über `java.util.spi.ToolProvider` aufgerufen.
2. **Texterkennung:** Die 26 DLLs von Tesseract 5.4.0, `jnidispatch.dll` und die Modelle `deu`/`eng` im Unterordner
   `texterkennung`. Quelle: die vorhandene Installation unter `C:\Program Files\Tesseract-OCR\` (nur gelesen) und
   `jnidispatch.dll` aus dem JNA-JAR im lokalen Maven-Speicher (nur gelesen). Jede Datei wird vor dem Kopieren gegen
   eine feste Soll-Liste (Name, Größe, SHA-256) geprüft.
3. **ZIP:** Ist der Ordner vollständig, packt `java.util.zip` ihn zu `target/SkillShield-<Version>.zip` mit dem einen
   obersten Ordner `SkillShield`. Daneben liegt eine Textdatei mit der SHA-256-Prüfsumme. Fehlt die Tesseract-Quelle,
   entsteht keine ZIP. Der Bauschritt meldet dann „übersprungen“ mit einem Satz, und der Build bleibt grün (OF-3).

Im Produkt ändern sich nur zwei Stellen. `SkillShield.cmd` startet immer `laufzeit\bin\javaw.exe` neben sich und sucht
kein Java mehr im Suchpfad. In `skillshield-io` sucht `OrtPruefung` die Texterkennung im Ordner `texterkennung` neben
`skillshield.jar`, nicht mehr unter `C:\Program Files`. Der Ort ergibt sich aus dem Code-Ort des Programms, wie heute
beim Profil. Die Besitzer- und Rechteprüfung entfällt (OF-4, **Freigabepunkt**). Es bleibt „Datei vorhanden, normale
Datei, nicht leer“ und der bestehende Abgleich der geladenen Sprachen.

**Antwort auf OF-1:** Der Bau gelingt ohne neues Plugin und ohne neue Bibliothek. `jlink` (JDK 21, `ToolProvider`),
`java.util.zip` und `MessageDigest` reichen, alles im vorhandenen Test `PaketBauSchritt`. `jpackage` wird nicht
gebraucht. Erwogen und verworfen: `jpackage --type app-image`. Es liefert zwar eine `.exe` statt der `.cmd`, aber sein
Starter leert `JAVA_TOOL_OPTIONS` und `_JAVA_OPTIONS` nicht (AK-12). Außerdem müssten alle Starttests neu geschrieben
werden.

## 2. Betroffene Module und Pakete

Produktcode: nur `skillshield-io` (zwei Klassen, eine Methode) und `skillshield-app/src/main/start/SkillShield.cmd`.
Dazu kommen Lizenztexte unter `skillshield-app/src/main/lizenzen/`, Testcode in io, ui und app sowie Dokumente. Die
Abhängigkeitsrichtung ändert sich nicht.

### 2.1 Programmordner (Soll-Aufbau, legt AK-2 fest)

```
SkillShield/
  skillshield.jar  SkillShield.cmd  Liesmich.txt  Lizenzen.txt  Lizenz-FlatLaf.txt  Stand.txt
  Beispiel-Profil.txt  Erste-Schritte.txt  Anleitung-Tresor.txt  Anleitung-Eigene-Begriffe.txt
  Anleitung-Profil-fuer-Administratoren.txt  Anleitung-Dateien.txt
  laufzeit/        bin/ conf/ legal/ lib/ release        (jlink-Bild, legal/ bleibt erhalten, AK-28)
  texterkennung/   libtesseract-5.dll, libleptonica-6.dll und 24 weitere DLLs, jnidispatch.dll
    tessdata/      deu.traineddata  eng.traineddata
  lizenzen/        pdfbox/ fontbox/ pdfbox-io/ commons-logging/ jna/ texterkennung/   (Lizenz- und NOTICE-Texte)
```

Alle Namen bestehen nur aus ASCII-Zeichen. `Lizenz-FlatLaf.txt` bleibt unverändert oben (AK-28). Der Ordner
`lizenzen/` ist eine byte-gleiche Kopie von `skillshield-app/src/main/lizenzen/` ohne `Lizenzen.txt`. Diese Datei
kommt als Übersicht nach oben.

### 2.2 `skillshield-app/src/main/start/SkillShield.cmd` (neu gefasst)

- Bleibt: `setlocal DisableDelayedExpansion`, `NoDefaultCurrentDirectoryInExePath=1`, das Leeren von `_JAVA_OPTIONS`,
  `JAVA_TOOL_OPTIONS` und `JDK_JAVA_OPTIONS` und die Startzeile mit genau den vier `-XX`-Optionen, ohne `-Xmx` (AK-12).
- Neu:
  `if not exist "%~dp0skillshield.jar" goto unvollstaendig` und
  `if not exist "%~dp0laufzeit\bin\javaw.exe" goto unvollstaendig`. Danach
  `start "" "%~dp0laufzeit\bin\javaw.exe" -XX:-UsePerfData -XX:+DisableAttachMechanism -XX:ErrorFile=NUL
  -XX:-CreateCoredumpOnCrash -jar "%~dp0skillshield.jar"` (eine Zeile, beginnt wie heute mit `start "" `, damit
  `StartketteIT.optionenAusStartskript` gilt).
- Es entfallen die Suche mit `where.exe`, die Versionsprüfung, die Sprungmarken `:zualt`, `:keinjava` und
  `:installieren` und der `winget`-Befehl (AK-10, AK-11, OF-7). `JAVA_HOME` und `PATH` werden nicht gelesen.
- Eine Meldung für beide Fehlerfälle (AK-11, AK-14), ohne Pfad und ohne `%`-Ausdruck in einer `echo`-Zeile (AK-36).
  Vorschlag für den Wortlaut:
  „SkillShield kann nicht gestartet werden: Der Programmordner ist nicht vollständig.“ /
  „Haben Sie die Datei direkt in der ZIP-Datei geöffnet? Dann entpacken Sie die ZIP-Datei zuerst: rechte Maustaste,
  „Alle extrahieren“.“ / „Starten Sie danach SkillShield.cmd im entpackten Ordner.“ /
  „Hilft das nicht, fragen Sie Ihren Ansprechpartner für SkillShield.“ Danach `pause` und `exit /b 1`.

### 2.3 `de.skillshield.io` und `de.skillshield.io.bild`

**`ProfilDatei`** (geändert, kleine Erweiterung): Die vorhandene Ermittlung des Anwendungsordners wird als eigene
öffentliche Methode herausgezogen. `ladenAmAnwendungsort` nutzt sie. Das Verhalten bleibt gleich.

```java
/** Der Anwendungsordner aus dem Code-Ort der Klasse (Ordner der JAR, sonst der Klassenordner); leer, wenn unbestimmbar. */
public static Optional<Path> anwendungsordner(Class<?> anker)
```

So bleibt `getProtectionDomain()` an genau einer Stelle. Kein Wächter bekommt eine neue Ausnahme.

**`OrtPruefung`** (geändert)

- `ORT = "C:\\Program Files\\Tesseract-OCR"` entfällt. Neu ist `ORDNER_IM_PROGRAMM = "texterkennung"`.
- `festerOrt()`: Der Ort ist `ProfilDatei.anwendungsordner(OrtPruefung.class)` + `texterkennung`, und `jnaOrdner`
  ist derselbe Ordner. Ist der Anwendungsordner nicht bestimmbar, entsteht eine Prüfung, die immer M-24 liefert (sicher
  zur Seite „ablehnen“). Kein Teil des Ortes kommt aus Umgebung, Systemeigenschaft, Datei, Bild oder Einstellung
  (AK-19).
- `pruefen()`: Bibliothek und `jnidispatch.dll` müssen normale Dateien sein (ohne Linkverfolgung), nicht leer, in
  einem vorhandenen Ordner. Sonst gilt M-24. Für `tessdata`, `deu` und `eng` gilt dasselbe, sonst M-25 mit der
  bisherigen Zahl. Die Reihenfolge und die Meldungen bleiben (AK-21).
- Es entfallen: `geschuetzt`, `istSystemkonto`, `gleichKonto`, die Konten- und SID-Konstanten und in `Abfrage` die
  Methoden `schreibbar`, `besitzer` und `konto` (OF-4, AK-22). Es bleiben `istDatei`, `istOrdner` und `groesse`.

**`TesseractAnbindung`**: nur Javadoc (Ort im Programmordner, ohne Rechteprüfung). Die JNA-Eigenschaften, das Laden
beim ersten Bild (AK-20), die Sprachen, `debug_file = NUL` und die Freigabe bleiben unverändert.

**`Dateien.standardTexterkennung()`**: unverändert.

### 2.4 Testcode (app, `de.skillshield.app.paket` und `de.skillshield.app`)

**`PaketBauSchritt`** (geändert, Bauschritt)

```java
record Teil(String pfad, long groesse, String sha256) { }        // pfad relativ zu texterkennung/, mit "/"
static final List<Teil> TEXTERKENNUNG = List.of(/* 29 Einträge, eingefroren in T-1 */);
static final List<String> LAUFZEIT_MODULE =
        List.of("java.base", "java.desktop", "java.logging", "jdk.localedata", "jdk.accessibility");
static final Path TESSERACT_QUELLE = TesseractOrt.ORDNER;      // io-Test-JAR, nur gelesen
static final String NAME_LAUFZEIT = "laufzeit", NAME_TEXTERKENNUNG = "texterkennung", NAME_LIZENZEN = "lizenzen";

/** Baut den Ordner; liefert, ob er vollständig ist (mit Texterkennung). */
static boolean bauen(Quellen q, Path paketOrdner, Path erwartet, String version, LocalDate datum,
                     Laufzeitbauer laufzeit) throws IOException
@FunctionalInterface interface Laufzeitbauer { void bauen(Path ziel) throws IOException; }   // Naht für PaketBauTest
static void zipBauen(Path paket, Path zip) throws IOException        // ein oberster Ordner "SkillShield/"
```

- `jlink`-Aufruf: `--add-modules` = `LAUFZEIT_MODULE`, `--include-locales=de,en`, `--strip-debug`,
  `--no-header-files`, `--no-man-pages`, `--exclude-files=**keytool.exe`. Kein `--add-options`: alle Startoptionen
  stehen im Skript. Begründung der Module: `jdeps` meldet `java.base` und `java.desktop` (einsatzreife V-2).
  `java.logging` braucht commons-logging. `jdk.localedata` braucht `String.format(Locale.GERMANY, "%,d", …)` in `Texte`
  (ohne das Modul fehlt der Tausenderpunkt). `jdk.accessibility` braucht die Java Access Bridge für Bildschirmleser
  (README, `jabswitch`). `java.instrument` kommt **nicht** hinein. `keytool.exe` fällt weg, weil es Netzverbindungen
  aufbauen kann und nicht gebraucht wird.
- Ablauf: Zuerst alle Quellen prüfen, vor jedem Löschen (JAR, Skript, Dokumente, Lizenzordner, `jlink` und `jmods`).
  Fehlt `jlink` oder `jmods`, bricht der Bau mit einem Satz ab: Das JDK 21 (Temurin) ist für den Bau vorausgesetzt.
  Dann wird die Tesseract-Quelle geprüft. Fehlt `libtesseract-5.dll` in der Quelle, gilt „Quelle fehlt“: Der Ordner
  wird ohne `texterkennung` gebaut, `Stand.txt` bekommt die Zeile „Texterkennung: fehlt. Paket unvollständig, nicht
  weitergeben.“, eine ZIP entsteht nicht, und am Ende steht
  `Assumptions.abort("Keine ZIP gebaut: Die Texterkennung fehlt (Quelle nicht vorhanden).")`. Surefire zählt das als
  übersprungen, der Build bleibt grün. Ist die Quelle da, aber ein Teil fehlt oder hat eine andere Größe oder
  Prüfsumme, scheitert der Bau. Die Meldung nennt genau diesen Teil in einem Satz (AK-8). Danach wird gelöscht und
  gebaut: Kopien, `jlink`, Kopie der Texterkennung, Prüfsummen der Kopien gegen die Soll-Liste, `Stand.txt`, ZIP und
  Prüfsummendatei.
- Geschrieben wird nur unter `target/SkillShield`, in `target/SkillShield-*.zip` und in
  `target/SkillShield-*.zip.sha256.txt`. Die Zielpfade werden wie heute in `pruefeZiel` geprüft. Alte
  `SkillShield-*.zip` direkt in `target` werden vorher gelöscht (AK-1 „genau eine“). Die Quelle wird nur zum Lesen
  geöffnet (AK-7).
- `Stand.txt`: Die vier heutigen Zeilen bleiben unverändert vorn. Danach folgen `Java-Laufzeit: <JAVA_RUNTIME_VERSION
  aus laufzeit/release>`, `Tesseract: 5.4.0 (v5.4.0.20240606)`, `Sprachmodelle: deu, eng` und je Datei der
  Texterkennung `SHA-256 texterkennung/<pfad>: <hex>` (AK-5). Die IT kann so von Hand vergleichen (Vorschlag aus OF-4).
- Prüfsummendatei neben der ZIP: eine Zeile `SHA-256 SkillShield-<Version>.zip: <hex>`.

**Weitere Testklassen**

- `Laufzeitbild.MODULE` = `PaketBauSchritt.LAUFZEIT_MODULE` + `java.instrument`. Das Probebild ist damit gleich dem
  Produktbild plus dem Agenten.
- `Probestart.bildBauen` und `StartketteIT`: Das Probebild entsteht in `<Probeordner>/laufzeit`, nicht mehr in
  `<Umgebung>/bild`. Gestartet wird mit dem Suchpfad nur `System32` (V-8).
- `Probenumgebung.PROBEORDNER_NAME` = `Test Ordner (äöü)` (Klammern neu, AK-13). `anlegen` kopiert weiter nur die
  Dateien der obersten Ebene. Neu ist `kopiereOrdner(Path)` für `texterkennung` und `laufzeit`, nur dort, wo ein Test
  sie braucht.
- `BildEchtHilfe`: `FESTER_ORT` = `<skillshield.paket>/texterkennung`. Die JAR des Standardwegs ist
  `<skillshield.paket>/skillshield.jar`. Fehlt der Ordner, gilt „übersprungen, nicht geprüft“ (D-30 bleibt).
- Neu: `PaketLaufzeitProbe` (Hauptklasse ohne JUnit) und `PaketLaufzeitIT`. Die Probe läuft ohne Bildschirm mit
  `<Probeordner>/laufzeit/bin/java.exe -cp skillshield.jar;<Testklassen>`, Suchpfad nur `System32`, Heim, Temp,
  `LOCALAPPDATA` und `APPDATA` auf Fallenordnern. Abschnitt 7, T-3 nennt die Schritte.
- Neu: `PaketZipIT` (T-4).

**io-Test-JAR:** `BildPruefbilder` bekommt die öffentliche Naht `texterkennungAm(Path ort)`. Sie baut
`new TesseractAnbindung(new OrtPruefung(ort, ort, OrtPruefung.echteAbfrage()))` und ist nur Testcode im selben Paket.
`EchteErkennung` und `TesseractOrt` bleiben die Quelle (`C:\Program Files\Tesseract-OCR`, nur lesend) für die io- und
ui-Tests mit echter Erkennung.

## 3. Wiederverwendung

`Laufzeitbild` (`jlink` über `ToolProvider`, `moeglich()`), `PaketBauSchritt.pruefeZiel`, `kopiere`, `sha256`,
`lizenzAusJar`, `Probenumgebung` (Wegwerf-Heim, Fallenordner, `loeschen` ohne Linkverfolgung, `echterBereich`),
`StartketteIT.starte` (Prozess mit Frist und festem Suchpfad), `ProbeAgent` und `Probestart` (Beleg „javaw stammt aus
dem Bild“), `TesseractOrt.jnidispatchKopie` (`jnidispatch.dll` aus dem JNA-JAR), `BildEchtHilfe` (zweite JVM,
Modulliste, `assertModuleNurAmFestenOrt`, `fremdeModule`, Fallen), `BildLadeortIT` (AK-19), `BildNurBeiBedarfIT`
(AK-20), `SpurenfreiheitIT` (AK-26), `ReferenzTicketStand` (eingefrorene Fundliste, AK-34), `BildPruefbilder`,
`PdfBaukasten` und `Minidokument` (synthetische Prüfdateien), `ProfilDatei.anwendungsordner` (Code-Ort),
`DokumenteWiderspruchsfreiTest` (AK-31), die Lizenztexte unter `src/main/lizenzen/`, `messung-t2.txt` (Soll-Werte der
vier Haupt-Dateien und von `jnidispatch.dll`).

## 4. Neue Abhängigkeiten

**Keine Java-Bibliothek, kein Maven-Plugin, keine Änderung an einer `pom.xml`** (AK-9). `PomPluginlisteTest` und die
Positivliste des Enforcer bleiben ohne neuen Eintrag. `jlink` gehört zum JDK 21.

Neu im **ausgelieferten Paket** (keine Build-Abhängigkeit, aber weitergegebene Fremdteile):

| Teil | Version | Lizenz | Stand |
|------|---------|--------|-------|
| Java-Laufzeit (jlink-Bild aus Eclipse Temurin 21) | Build-JDK (T-1 misst) | GPL-2.0 mit Classpath Exception; Texte in `laufzeit/legal/` | Lizenztexte liegen im Bild |
| Tesseract (`libtesseract-5.dll`) | 5.4.0.20240606 | Apache-2.0 | Text: Apache-2.0 vorhanden (`lizenzen/jna/AL2.0`) |
| Sprachmodelle `deu`, `eng` | siehe Prüfsummen | Apache-2.0 | wie Tesseract |
| `jnidispatch.dll` (JNA) | 5.19.1 | Apache-2.0 (gewählt, F-10) | Texte vorhanden (`lizenzen/jna/`) |
| 25 weitere DLLs der Texterkennung | T-1 misst (`tesseract --version`) | **offen, siehe 11.2** | Texte im Projekt **nicht** vorhanden |

## 5. Sicherheits- und Datenschutzaspekte

- **Kein Netz:** Das Produkt bekommt keinen Netzcode. Die Startdatei ruft kein Netzprogramm auf. `where.exe` und der
  `winget`-Hinweis entfallen. `keytool.exe` ist nicht im Paket. Der Bau lädt nichts und läuft mit `mvn -o` (AK-7,
  AK-17). Der bekannte Befund aus `messung-t2.txt` gilt weiter: `libtesseract-5.dll` nennt `ws2_32`, und native
  Verbindungen sind „nicht geprüft“.
- **Kein Klartext:** Die neuen Texte (Startmeldung, Liesmich, Bau-Meldungen) nennen nie einen Pfad, eine Anwenderdatei
  oder einen Eingabetext. Bau-Meldungen nennen nur Namen von Paketteilen (AK-36). Die Laufzeit und die Texterkennung
  schreiben keine Datei in den Programmordner und nichts auf die Konsole. Belegt wird das durch
  `PaketLaufzeitIT` (Ordner byte-gleich, Ströme leer, Fallenordner leer; AK-25, AK-26).
- **Fester Ort bleibt fest:** Der Ort der Texterkennung kommt nur aus dem Code-Ort der laufenden JAR. Umgebung,
  Systemeigenschaften (`jna.library.path`, `jna.boot.library.path`, `java.library.path`), `TESSDATA_PREFIX`, `PATH`,
  der Arbeitsordner und Einstellungen ändern ihn nicht. Belegt wird das durch das umgestellte `BildLadeortIT`. JNA lädt
  weiter ohne Systempfad, ohne Klassenpfad und ohne Entpacken.
- **Änderung einer Sicherheitsfunktion (OF-4, Freigabepunkt 11.1):** Die Besitzer- und Rechteprüfung entfällt, weil
  sie im Programmordner des Anwenders nie erfüllt ist. Auswirkung in einem Satz: *Wer unter dem Konto des Anwenders in
  den Programmordner schreiben kann (der Anwender selbst oder ein Programm unter seinem Konto), kann eine DLL oder ein
  Modell der Texterkennung austauschen, das dann beim nächsten Bild im Programm läuft. Das Programm merkt das nicht,
  genau wie heute schon bei `skillshield.jar` und künftig bei der Java-Laufzeit im selben Ordner.* Der Befund
  „manipuliertes Modell führt zu Heap-Korruption“ (`messung-t2.txt` Abschnitt 9) wird damit für Anwenderkonten
  erreichbar. Grenze G-124 entfällt, G-120 wird neu gefasst (Abschnitt 7, T-3). Die Prüfsummen stehen in `Stand.txt`
  für den Vergleich durch die IT.
- **Laufzeit hat Vorrang:** Es gibt keinen Rückfall auf ein installiertes Java (OF-7, AK-11). Ein fremdes Java im
  Suchpfad oder in `JAVA_HOME` wird nie gestartet.
- **Spurenfreiheit:** Der Tresor bleibt unter `%LOCALAPPDATA%\SkillShield`, das Profil neben `skillshield.jar`. Kein
  Startmenü, keine Registry, keine Verknüpfung. Der Produktcode nutzt kein `java.util.prefs` (aus dem Code geprüft),
  also schreibt die Laufzeit nichts unter `HKCU\Software\JavaSoft`.
- **Keine Rechte:** Im Paket liegt nichts, was erhöhte Rechte anfordert (AK-15). Der Test durchsucht jede `.exe` und
  `.dll` nach `requireAdministrator` und `highestAvailable` und prüft, dass keine `.msi`, `.ps1`, `.vbs` und kein
  `runas` vorkommen.
- **Fehlalarm-Prüfstand:** Er entfällt, weil das Feature keinen Erkenner ändert (AK-34). Ersatz ist der Vergleich alt
  gegen neu der Fundliste am Referenz-Ticket (`ReferenzTicketStand`) mit der Laufzeit aus dem Paket.

## 6. Regeln für alle Tasks

**Gezielte Läufe (engineer).** Einmal je Sitzung `mvn -B -o -q install -DskipTests`. Danach nur die im Task genannten
Läufe. Für Paket-Tests gilt das Muster aus einsatzreife 1.4:
`mvn -B -o -pl skillshield-app verify -Dtest=PaketBauSchritt,<Klassen> -Dsurefire.failIfNoSpecifiedTests=false`.
`-Dtest` gilt in jeder Surefire-Ausführung. Darum prüft jede neue IT-Klasse zu Beginn `skillshield.testclasses`
(gibt es nur in `jar-tests`) und meldet sonst „übersprungen“. Den vollen `mvn verify` (rund 95 Minuten) macht nur
qa, einmal mit `-o`.

**Regel für unerwartete Fälle.** Fällt ein Bestandstest rot, der im Task nicht genannt ist:

- Ist es ein reiner Vergleich mit einem in diesem Task geänderten Wortlaut, Dateinamen oder Pfad (Skriptzeile,
  Positivliste, `Stand.txt`-Zeile, Ort der Texterkennung), zieht der engineer ihn mit. Danach muss der Test dieselbe
  Schutzaussage prüfen, und der Fall steht im Bericht.
- Alles andere wird **nicht** angepasst: eine andere Fundliste, ein anderer erkannter Text, ein Schreibzugriff, ein
  geladenes Modul von außerhalb, eine neue Ausnahme in einem Wächter. Der engineer hält an und meldet.

**Kein Lauf mit Bildschirm.** `HauptprobeIT` und `Szenarien` werden nur so angepasst, dass sie kompilieren. Ohne
Bildschirm melden sie „übersprungen“. Kein Test startet `SkillShield.cmd` mit der echten Laufzeit aus dem Paket, weil
das ein Fenster öffnen würde. Die Startkette läuft nur mit dem Probebild (Headless-Option und Agent im Bild).

**Kein Herunterladen, kein Schreiben außerhalb von `target`.** Die Tesseract-Quelle und das JNA-JAR werden nur
gelesen. Messungen schreiben nach `target/` und in Dateien unter `docs/features/installationspaket/`.

**Zeilenlänge** höchstens 120 Zeichen (`ZeilenlaengeTest`), auch in `SkillShield.cmd`. Die Startzeile darf wie heute
länger sein, nur wenn der Test sie schon heute ausnimmt. Sonst wird sie mit `^` umbrochen und
`optionenAusStartskript` wird mitgezogen.

## 7. Tasks

### T-1: Messen und Einfrieren (keine Produktänderung)

- **Neu (nur Testcode und Messdatei):** `skillshield-app/src/test/java/de/skillshield/app/paket/PaketVorabMessungIT.java`.
  Es läuft nur mit `-Dskillshield.messung=installationspaket`, sonst „übersprungen“. So bleibt der Normalbuild gleich
  lang. Dazu Hilfen im io-Testbaum (`de.skillshield.io.bild`), wo Paket-Zugriff nötig ist. Ergebnis:
  `docs/features/installationspaket/messung-t1.txt` (nur Zahlen, Namen, Prüfsummen, Versionen; kein Satz aus einer
  Prüfdatei außer dem festen Probetext).
- **Messen:**
  1. **Inventar der Quelle (V-1):** Name, Größe und SHA-256 der 26 geladenen DLLs aus `messung-t2.txt` Abschnitt 2,
     dazu der Modelle und von `jnidispatch.dll` aus dem JNA-JAR. Abgleich mit den fünf Werten aus `messung-t2.txt`.
     Dazu die Namen (nur Namen) aller Nicht-DLL-Dateien und Ordner der Quelle, die nach Lizenz oder Dokumentation
     aussehen (`*.txt`, `*.html`, `*.md`, `LICENSE*`, `COPYING*`, `doc*/`). Dazu die Ausgabe von
     `tesseract.exe --version` (Versionen der Bestandteile, nur lesend gestartet).
  2. **Reichen die 26 DLLs (V-1, V-5, V-11)?** Kopie der 26 DLLs, von `jnidispatch.dll` und der Modelle nach
     `target/messung/Test Ordner (äöü)/texterkennung`. Erkennung des Probetexts in einer zweiten JVM, Suchpfad nur
     `System32`. Je Ort eine eigene JVM, weil gleichnamige DLLs sonst vom zuerst geladenen Ort kämen. Modulliste:
     jedes Modul liegt in der Kopie, im JDK oder unter `%SystemRoot%`. Kein `vcruntime*`, `msvcp*` oder `concrt*` aus
     `System32`. Kein Modul aus `C:\Program Files\Tesseract-OCR`.
  3. **Umlaute und Klammern im Pfad (V-2):** derselbe Lauf. Liefert er M-25 oder M-24, wird die Übergabe des
     Modellordners in der Kodierung `native.encoding` (ANSI-Codepage) gemessen. Entscheidungsregel: Geht UTF-8,
     bleibt alles. Geht nur ANSI, setzt T-3 den Modellpfad so um. Ist ein Zeichen dort nicht darstellbar, gilt M-25,
     und die Liesmich-Datei nennt das. Geht beides nicht: **anhalten und melden.**
  4. **Laufzeit (V-3, V-4, V-5):** `jlink` mit den Optionen aus 2.4 nach `target/messung/laufzeit`. Gemessen werden
     Größe, Dateizahl, die `.exe`-Liste in `bin`, ob `keytool.exe` fehlt, ob `vcruntime140*.dll` und `msvcp140*.dll` im
     Bild liegen, die Namen unter `legal/` und `JAVA_RUNTIME_VERSION`. Eine kleine Probe mit diesem Bild ohne
     Bildschirm prüft: `Charset.isSupported("windows-1252")`, `String.format(Locale.GERMANY, "%,d", 1234)` ergibt
     „1.234“, FlatLaf-Einrichtung und Aufbau von `HauptPanel` ohne Fenster, Laden eines `Minidokument`-PDFs, einer
     DOCX- und einer XLSX-Prüfdatei. `jdeps --print-module-deps` auf `skillshield.jar`. Fehlt ein Modul: Es kommt in
     `LAUFZEIT_MODULE`, mit Begründung im Bericht.
  5. **Größe und Dauer (V-6):** Größe des Ordners, Größe der ZIP aus der Kopie, Dauer von ZIP-Bau und Entpacken.
  6. **Wiederholbarkeit (V-10):** zwei Läufe je Ort mit denselben Texten.
- **Einfrieren:**
  - Die Soll-Liste der 29 Teile als Datei
    `skillshield-app/src/test/resources/de/skillshield/app/paket/texterkennung-soll.txt` (`pfad;groesse;sha256`).
    T-3 übernimmt sie in `PaketBauSchritt.TEXTERKENNUNG`.
  - Für jedes vorhandene synthetische Prüfbild (`BildPruefbilder`, die Bilder der Gütemessung): SHA-256 und Länge des
    erkannten Texts am alten Ort, ermittelt über den heutigen Standardweg in einer zweiten JVM (`BildEchtHilfe`). Datei:
    `.../paket/texterkennung-alt.txt` (`bild;laenge;sha256`, kein Text). Das ist der Vergleich alt gegen neu für AK-23.
  - AK-34: `ReferenzTicketStand` ist schon eingefroren. T-1 bestätigt nur, dass `ReferenzTicketStandTest` auf dem
    alten Stand grün ist.
- **Halt-Regeln:** Reichen die 26 DLLs nicht (ein Modul außerhalb von Kopie, JDK und Windows): Die fehlende DLL kommt
  in die Liste, wenn sie in der Quelle liegt. Sonst anhalten. Bei V-2 siehe Regel oben. Findet sich in der Quelle kein
  Lizenztext: kein Halt in T-1, aber Eintrag im Bericht (Freigabepunkt 11.2).
- **Bestandstests, die sich ändern:** keine.
- **AK:** AK-23 (Einfrieren), AK-34 (Bestätigung), AK-37 (Vorabwerte). Dazu Belege für die Entscheidungen in T-2 bis T-4.
- **Gezielter Lauf:** `mvn -B -o -pl skillshield-app verify -Dtest=PaketBauSchritt,PaketVorabMessungIT,
  ReferenzTicketStandTest -Dskillshield.messung=installationspaket -Dsurefire.failIfNoSpecifiedTests=false`.

### T-2: Laufzeit im Programmordner, neue Startdatei

- **Änderung:** `SkillShield.cmd` (2.2), `PaketBauSchritt` (Laufzeit per `jlink`, `LAUFZEIT_MODULE`, Naht
  `Laufzeitbauer`), `Laufzeitbild.MODULE`, `Probestart.bildBauen`, `StartketteIT` (Bild in `<Probeordner>/laufzeit`,
  Suchpfad nur `System32`), `Probenumgebung` (Name mit Klammern, `kopiereOrdner`).
- **Bestandstests, die sich zwangsläufig ändern:**
  - `StartskriptOhneJavaIT` wird zu `StartskriptUnvollstaendigIT`. Die Fälle „kein Java“ und „Java zu alt“ und ihre
    Selbsttests (`hauptversion`, `meldungGefunden`, `aeltereJavaBin`, `versionAusRelease`) entfallen, weil das Skript
    keine Version mehr prüft.
  - `StartketteIT`: Der Kettentest belegt nun „ohne installiertes Java“ (Suchpfad nur `System32`, `ok bild`). Neu ist
    ein zweiter Fall mit Suchpfad = `<Test-JDK>\bin;System32` und gesetztem `JAVA_HOME`. Auch dann gilt `ok bild`.
  - `Probestart` und `ProbestartIT`, `ProbenumgebungTest` und `ProbeHilfenTest` (Name des Probeordners),
    `PaketInhaltIT` (Positivliste: oben 10 Dateien plus der Ordner `laufzeit`; Aufbau von `laufzeit`; `Stand.txt` hat
    mindestens fünf Zeilen, die ersten vier wie bisher), `PaketBauTest` (neue Signatur, Attrappe statt `jlink`).
  - Nur kompilieren: `HauptprobeIT`, `Szenarien`. `SpurenfreiheitIT` und `FehlerfaelleIT` werden mitgezogen, wenn sie
    `Probestart` nutzen. Sie laufen bei qa.
- **Neue Tests:**
  - `StartskriptUnvollstaendigIT`: (a) Nur `SkillShield.cmd` liegt in einem leeren `Test Ordner (äöü)`. Erwartet sind
    Rückgabewert 1, der Satz zum Entpacken, keine JVM-Meldung („Exception“, „Error:“, „java.lang“), kein Pfad in der
    Ausgabe, und Ordner und Fallen bleiben unverändert (AK-14). (b) JAR ohne `laufzeit`, Suchpfad mit dem Test-JDK und
    `JAVA_HOME` gesetzt. Erwartet sind dieselbe Meldung, Rückgabewert 1 und kein `java`-Prozess (AK-11). (c) Aufruf aus
    einem anderen aktuellen Ordner (AK-13).
  - `PaketInhaltIT`: Die Laufzeit enthält `bin/java.exe` und `bin/javaw.exe`. Die `.exe`-Liste ist gleich der in T-1
    gemessenen. `legal/` und `release` sind vorhanden. Kein `keytool.exe`. Verbotene Endungen in `laufzeit`: `.class`,
    `.java`, `.jar`, `.jmod`, `.log`, `.bin`, `.pdb`, `.map`, `.h` (keine Klassen, Archive, Quellen, Protokolle,
    Tresordateien, Debug-Symbole oder Header). Die bisherige Liste gilt außerhalb von `laufzeit` und `texterkennung`
    weiter (AK-3). AK-15 [L]: keine Datei mit `requireAdministrator` oder `highestAvailable`, keine `.msi`, `.ps1`,
    `.vbs`. AK-16 [L]: keine `.lnk` und kein `.url`.
  - `PaketLaufzeitIT` (erste Stufe, ohne Bild): Mit `<paket>\laufzeit\bin\java.exe -Djava.awt.headless=true -jar
    <paket>\skillshield.jar` sind der Rückgabewert 2 und genau die Zeile „SkillShield benötigt eine grafische
    Oberfläche.“ zu erwarten (AK-10).
  - Skripttest: Die Startzeile hat genau die vier Optionen und kein `-Xmx` (vorhandene Prüfungen). Keine `echo`-Zeile
    enthält `%`. Das Skript enthält weder `where`, `winget`, `curl`, `bitsadmin`, `powershell`, `certutil`, `http`
    noch `JAVA_HOME` (AK-12, AK-17, AK-36).
- **AK:** AK-2 (Teil Laufzeit), AK-3 (Teil), AK-8 (Teil Laufzeit), AK-10, AK-11, AK-12, AK-13 (Start), AK-14,
  AK-15 [L], AK-16 [L], AK-17 (Skript), AK-36 (Startmeldung).
- **Gezielter Lauf:** `mvn -B -o -pl skillshield-app test -Dtest=PaketBauTest,ProbenumgebungTest,ProbeHilfenTest
  -Dsurefire.failIfNoSpecifiedTests=false`. Danach `mvn -B -o -pl skillshield-app verify
  -Dtest=PaketBauSchritt,PaketInhaltIT,StartketteIT,StartskriptUnvollstaendigIT,ProbestartIT,PaketLaufzeitIT
  -Dsurefire.failIfNoSpecifiedTests=false`.

### T-3: Texterkennung im Programmordner

- **Änderung Produkt:** `ProfilDatei.anwendungsordner(Class<?>)`, `OrtPruefung` (2.3), Javadoc von
  `TesseractAnbindung`. Falls T-1 es verlangt: Modellpfad in ANSI-Kodierung (V-2).
- **Änderung Bau:** `PaketBauSchritt` kopiert die Texterkennung (Soll-Liste aus T-1, Prüfung vor dem Löschen und nach
  dem Kopieren). Fehlt die Quelle, gilt `Assumptions.abort`. `Stand.txt` bekommt die Zeilen aus 2.4.
- **Dokumente mitziehen (nur, was Tests zu G-120 und G-124 verlangen):** `docs/betrieb/dateien-anleitung.md`
  (G-120 neu: „Geprüft werden nur Vorhandensein und Größe der benannten Dateien der Texterkennung, nicht Inhalt,
  Rechte oder Besitzer. Der Programmordner ist für den Anwender schreibbar.“ G-124 entfällt).
  `docs/betrieb/texterkennung-it-anleitung.md`: Der Abschnitt „Besitzer und Rechte“ entfällt. Alles andere kommt in T-5.
- **Bestandstests, die sich zwangsläufig ändern:**
  - io: `OrtPruefungTest` und `OrtTestHilfe` (keine Rechte- und Kontenfälle mehr; neu: leere DLL gibt M-24, Ort
    unbestimmbar gibt M-24). `BildOrtGrenzenTest` und `BildBekannteGrenzenTest` (G-120 neu, G-124 entfällt).
    `TesseractAnbindungTest`. `TesseractWaechterTest` (erwartete Aufrufe von `festerOrt()` und `new OrtPruefung`).
    `LeseStellenTest`: `ERLAUBTE_FILES_ORT_PRUEFUNG` ohne `isWritable` und `getOwner`, Zählung jeweils 0. Die Regel
    wird enger, nicht weiter. `ProfilDateiTest` (neue Methode, gleiches Verhalten). Die Tests mit echter Erkennung, die
    `new TesseractAnbindung()` oder `Dateien.laden(q)` mit echtem Bild nutzen, gehen auf
    `BildPruefbilder.texterkennungAm(TesseractOrt.ORDNER)`. Betroffen sind voraussichtlich `BildGrundfaelleTest`,
    `BildGueteTest`, `BildFehlalarmTest`, `BildLaufzeitTest`, `BildWiederholbarkeitTest`, `BilderOhneTextTest`,
    `BildLageKvTest`, `BildBekannteGrenzenEchtTest`, `ReferenzTicketBildTest`, `GuetemessungTest` und
    `TesseractAnbindungEchtTest`. Die Erwartungen, also Texte und Messwerte, bleiben unverändert.
  - ui: `BildRoundtripEchtTest` und `BildLecktestGesamtTest` erhalten die Naht über den vorhandenen
    `Sitzung`-Konstruktor mit `Texterkennung`.
  - app: `BildEchtHilfe` und `BildEchtProbe` (Ort und JAR aus dem Paket), `BildStandardwegIT`, `BildLadeortIT`,
    `BildNurBeiBedarfIT`, `BildFestigkeitIT`, `BildProtokollIT`, `BildLeserIT`, `TexterkennungSpurenMessungIT`,
    `SpurenfreiheitIT` (nur über `BildEchtHilfe`), `DateiGrenzenVollstaendigTest`, `TexterkennungAnleitungTest`
    (Abschnitt „Besitzer und Rechte“), `PaketInhaltIT` (Ordner `texterkennung`), `PaketBauTest`.
- **Neue Tests:**
  - `PaketInhaltIT`: `texterkennung` enthält genau die 29 Teile, nach einer eigenen Namensliste. Die fünf Prüfsummen
    aus `messung-t2.txt` stimmen (AK-23). Alle 29 Prüfsummen stehen gleich in `Stand.txt` (AK-5). Fehlt
    `texterkennung`, steht in `Stand.txt` die Zeile „Texterkennung: fehlt …“, und die Texterkennungs-Prüfungen melden
    „übersprungen“.
  - `PaketLaufzeitIT` mit `PaketLaufzeitProbe` (zweite Stufe). Probeordner `Test Ordner (äöü)` mit Kopie von JAR,
    `laufzeit` und `texterkennung`, einmal je Klasse. Laufzeit aus dem Paket, Suchpfad nur `System32`, Heim, Temp,
    `LOCALAPPDATA` und `APPDATA` auf Fallenordnern, Arbeitsordner woanders. Die Probe prüft:
    (1) Referenz-Ticket und Beispieltext der Sichtprüfung scannen; die Fundliste ist gleich `ReferenzTicketStand`
    (AK-34). (2) Je eine synthetische `.txt`, `.docx`, `.xlsx` und `.pdf` laden. (3) Ein PNG und ein JPEG mit dem Satz
    `Der Server srv-test01.kvbsp.local antwortet nicht.` über eine `Sitzung` laden. Der Satz wird erkannt, die
    Statuszeile lautet „Datei geladen: Bild (PNG)“ bzw. „(JPEG)“, und die Rückfrage vor „Für KI kopieren“ wird
    angefragt (Attrappe der Dialoge; AK-18, AK-24). (4) Die Modulliste: Jede Tesseract-DLL und `jnidispatch.dll` kommt
    aus `<Probeordner>\texterkennung`, kein Modul aus `C:\Program Files\Tesseract-OCR` (AK-18).
    Nach dem Lauf: Der Probeordner ist byte-gleich zu vorher (Namen, Größen, SHA-256; AK-25). Fallen, Heim und Temp
    sind leer, Standard- und Fehlerausgabe sind leer (AK-26). Die Texte der Prüfbilder stimmen per Hash mit
    `texterkennung-alt.txt` überein (AK-23).
  - `PaketLaufzeitIT`, Teil fehlt (AK-21): `tessdata/deu.traineddata` im Probeordner umbenennen. Das Programm startet,
    `.txt` wird geladen, ein Bild ergibt M-25 mit dem bisherigen Text ohne Pfad. Zurück umbenennen: Das nächste Bild
    wird gelesen. Dasselbe mit `libtesseract-5.dll` (M-24) und `jnidispatch.dll` (M-24).
  - AK-22: Der Probeordner gehört dem angemeldeten Benutzer und ist schreibbar. Das Bild wird trotzdem gelesen
    (Schritt 3).
  - AK-19: Das umgestellte `BildLadeortIT` (Fallen in Umgebung, Eigenschaften und Arbeitsordner, Marke als
    `deu.traineddata`). Zusätzlich `TESSDATA_PREFIX` auf einen Ordner mit Marke. Die Marke wird nicht gelesen, die
    Fallen bleiben byte-gleich. AK-20: das umgestellte `BildNurBeiBedarfIT` (Zähler 0 ohne Bild).
- **AK:** AK-2 (Teil Texterkennung), AK-5 (Stand), AK-8 (Teil Texterkennung), AK-13 (Texterkennung), AK-18, AK-19,
  AK-20, AK-21, AK-22, AK-23, AK-24, AK-25 (Ordner), AK-26, AK-34.
- **Gezielter Lauf:** `mvn -B -o -pl skillshield-io test`. `mvn -B -o -pl skillshield-ui test
  -Dtest=BildRoundtripEchtTest,BildLecktestGesamtTest,Sitzung*Bild* -Dsurefire.failIfNoSpecifiedTests=false`.
  `mvn -B -o -pl skillshield-app verify -Dtest=PaketBauSchritt,PaketBauTest,PaketInhaltIT,PaketLaufzeitIT,
  BildStandardwegIT,BildLadeortIT,BildNurBeiBedarfIT,DateiGrenzenVollstaendigTest,TexterkennungAnleitungTest
  -Dsurefire.failIfNoSpecifiedTests=false`. Vermutung V-14: Der io-Testlauf dauert mit echter Erkennung länger als
  15 Minuten. Dann genügen die oben genannten Klassen und `OrtPruefungTest`, `LeseStellenTest` und
  `TesseractWaechterTest`.

### T-4: ZIP, Prüfsumme, Lizenzen und Liesmich

- **Voraussetzung:** Freigabepunkt 11.2 ist entschieden, und die Lizenztexte der weiteren DLLs liegen unter
  `skillshield-app/src/main/lizenzen/texterkennung/`, vom Nutzer abgelegt. Fehlen sie: anhalten. Nach AK-28 kommt
  eine Komponente ohne Lizenztext nicht ins Paket. Dann gibt es keine Texterkennung und damit keine ZIP.
- **Änderung:** `PaketBauSchritt` (`zipBauen`, Prüfsummendatei, Kopie von `src/main/lizenzen` nach `lizenzen/`,
  `Lizenzen.txt` und `Liesmich.txt` in die Liste der Kopien). Neu: `docs/betrieb/liesmich.md` (Quelle von
  `Liesmich.txt`, byte-gleich) und `skillshield-app/src/main/lizenzen/Lizenzen.txt`. Die Übersicht nennt je Zeile
  Komponente, Version, Lizenz, die Datei oder Dateien im Paket und den Ort des Lizenztexts. Sie umfasst die
  Java-Laufzeit (Verweis auf `laufzeit/legal/`), FlatLaf, PDFBox, FontBox, pdfbox-io, commons-logging, JNA, Tesseract,
  jede weitere DLL einzeln und die Modelle.
- **Liesmich (Entwurf in T-4, höchstens 200 Wörter, AK-30 a bis h):** ZIP zuerst entpacken, in einen Ordner auf dem
  eigenen Rechner (nicht synchronisiert, möglichst keine Netzfreigabe). Dann `SkillShield.cmd` doppelklicken. Kein
  Java und keine Installation nötig. Nur Windows 64 Bit. Bei einer Windows-Sicherheitswarnung den Ansprechpartner
  fragen (OF-9). Der Tresor liegt im Ordner für Anwendungsdaten des Benutzerkontos. Die Profildatei liegt neben
  `skillshield.jar` und muss beim Ersetzen des Ordners mitgenommen werden. Entfernen heißt: Ordner löschen.
  `Erste-Schritte.txt` ist die Anleitung. Je nach T-1 kommt hinzu: „Der Ordnername darf nur Buchstaben aus dem
  deutschen Alphabet enthalten“ (nur wenn V-2 die ANSI-Lösung ergab).
- **Bestandstests, die sich zwangsläufig ändern:** `PaketInhaltIT` (Positivliste oben: 13 Dateien und die Ordner
  `laufzeit`, `texterkennung`, `lizenzen`. `QUELLEN` bekommt `Liesmich.txt`. Die strenge Pflichtwert-Prüfung gilt
  auch für `Liesmich.txt` und `Lizenzen.txt`), `PaketBauTest`, `JarLizenzenIT` (nur, falls es den Ordner
  `src/main/lizenzen` vollständig gegen die JAR vergleicht: Die Unterordner `texterkennung` und `Lizenzen.txt` sind
  nicht in der JAR).
- **Neue Tests:**
  - `PaketBauTest` (ohne `jlink`, mit synthetischen Quellen in `@TempDir`): Mit vollständiger Quelle entstehen genau
    eine ZIP und eine Prüfsummendatei. Fehlt die Quelle, entstehen keine ZIP, `Stand.txt` hat die Zeile „fehlt“, und
    der Schritt bricht mit dem Satz ab. Bei einer falschen Prüfsumme scheitert der Bau, die Meldung nennt den Teil, und
    der alte Ordner bleibt (AK-8). Geschrieben wird nur unter dem Ziel. Die Quelle ist danach byte-gleich (AK-7 [L]).
  - `PaketInhaltIT`: Unter `target` liegt genau eine `SkillShield-*.zip`, und ihr Name enthält die Version. Die
    Prüfsummendatei stimmt (AK-1, AK-5). Der längste Pfad unter `SkillShield/` hat höchstens 150 Zeichen (AK-4).
    `Lizenzen.txt`: Jede DLL in `texterkennung`, jede Bibliothek der Shade-Liste, die Laufzeit und die Modelle haben
    einen Eintrag. Eine Datei ohne Eintrag lässt den Test scheitern. Jeder genannte Lizenztext liegt in `lizenzen/`
    oder `laufzeit/legal/` (AK-27, AK-28). `Liesmich.txt` hat höchstens 200 Wörter und alle Stichworte a bis h (AK-30
    [L]). Kein Text nennt einen Pfad mit Laufwerk oder Benutzernamen (AK-36). Kein Referenz-Ticket, kein aktives Profil,
    keine Tresordatei und kein Verweis im ganzen Ordner (AK-3).
  - `PaketZipIT`: ZIP nach `target/hauptprobe/zip/Test Ordner (äöü)/` entpacken. Alle Einträge liegen unter
    `SkillShield/`, Namen nur ASCII, keine Verweise, keine absoluten Pfade, kein `..`. Der entpackte Ordner ist
    byte-gleich zu `target/SkillShield` (Namen, Größen, SHA-256). `PaketLaufzeitProbe` läuft einmal aus dem entpackten
    Ordner mit der Laufzeit aus dem Paket (Ersatz für AK-35, A-1). Danach ist der Ordner byte-gleich zu vorher (AK-25).
    Die Dauer des Entpackens kommt in den Bericht (AK-37).
- **AK:** AK-1, AK-2 (vollständig), AK-3, AK-4, AK-5 (ZIP), AK-6, AK-7 [L], AK-8 (ZIP), AK-27, AK-28, AK-30 [L],
  AK-32 (Byte-Gleichheit Liesmich), AK-35 (mit A-1), AK-36.
- **Gezielter Lauf:** `mvn -B -o -pl skillshield-app test -Dtest=PaketBauTest -Dsurefire.failIfNoSpecifiedTests=false`.
  `mvn -B -o -pl skillshield-app verify -Dtest=PaketBauSchritt,PaketInhaltIT,PaketZipIT,JarLizenzenIT
  -Dsurefire.failIfNoSpecifiedTests=false`.

### T-5: Dokumente abgleichen, Abnahme ohne Bildschirm

- **Änderung (nur Dokumente und Dokumenttests):**
  - `README.md`: „Auslieferung“ (ZIP, Aufbau aus 2.1, Prüfsummendatei, Bau nur mit Quelle, `mvn -o clean verify`).
    „Programm starten“: kein Java nötig; Entwickler starten mit `target\SkillShield\SkillShield.cmd` oder
    `java -jar`; `SkillShield.cmd` in `target` allein meldet „unvollständig“. „Bilder“: Texterkennung im Paket,
    Ort, keine Rechteprüfung, G-120. Die Lizenztabelle bekommt die Java-Laufzeit und Tesseract mit `deu`/`eng` „im
    Paket“, mit Herkunft und Version, und einen Verweis auf `Lizenzen.txt` (AK-29). „Build-Plugins“: Paketbau mit
    `jlink` und `java.util.zip` im vorhandenen Surefire-Schritt. Der Hinweis zu `jabswitch` nennt den Ordner
    `laufzeit\bin`.
  - `Plan.md`: Der Nachtrag vom 07.12.2026 „Auslieferung“ wird durch einen Nachtrag vom 21.12.2026 ergänzt (ZIP mit
    Laufzeit und Texterkennung, kein Installer, Stufe 2 mit WiX nicht freigegeben). Der alte Satz wird als „ersetzt“
    gekennzeichnet, nicht gelöscht.
  - `docs/betrieb/erste-schritte.md`: Abschnitte „Voraussetzungen“ und „Start“ (entpacken, doppelklicken; kein Java).
    Höchstens 900 Wörter (AK-32).
  - `docs/betrieb/dateien-anleitung.md` (Abschnitt Bilder): keine IT-Installation mehr.
  - `docs/betrieb/texterkennung-it-anleitung.md` (AK-33): im Paket, Ort `texterkennung` im Programmordner, Versionen,
    Prüfsummen in `Stand.txt` (Pflege nur in der Soll-Liste und in `messung-t1.txt`), Tausch eines Teils (Version
    wechseln, G-114, Gütemessung wiederholen), keine Installation unter `C:\Program Files` mehr nötig, Absturzberichte
    (G-113) bleiben. Die Anleitung bleibt außerhalb des Pakets.
  - `docs/features/oberflaeche-mvp/sichtpruefung.md`: Start aus der entpackten ZIP.
  - `docs/features/installationspaket/pruefbericht.md` (vom engineer vorbereitet, von qa vervollständigt): jede
    geänderte Dokumentstelle mit Fundstelle (AK-31), Größen und Dauern (AK-37), Ersatzbeleg AK-38 und die Liste
    „nicht geprüft“.
- **Bestandstests, die sich zwangsläufig ändern:** `DokumenteWiderspruchsfreiTest`: Er wird erweitert um die verbotenen
  Sätze aus AK-31: „Java 21 wird vorausgesetzt“, `winget install EclipseAdoptium.Temurin.21.JRE` als Voraussetzung,
  „ein Installationspaket gibt es nicht“, „Tesseract liegt nicht im Paket“, „die IT installiert Tesseract am festen
  Ort“, „genau zehn Dateien“, „Eine ZIP-Datei erzeugt der Build nicht“. Dazu `ErsteSchritteTest`,
  `ErsteSchritteBeispielTest`, `DateiAnleitungTest`, `BildGrenzenDokumenteTest`, `TexterkennungAnleitungTest`,
  `NameDokumenteTest`, `PdfDokumenteTest` (nur Wortlaute). Der `winget`-Befehl für das **JDK** in README „Bauen“ bleibt
  (Entwickler).
- **Abnahme ohne Bildschirm (für qa):** voller Lauf `mvn -B -o clean verify`. Belegt werden: alle Wächter ohne neue
  Ausnahme (`QuelltextWaechterTest`, `LeseStellenTest` nur enger, `PomPluginlisteTest`, Bibliothekswächter,
  `ZeilenlaengeTest`); `git diff --stat` ohne Änderung an einer `pom.xml` und unter `skillshield-core/src/main`,
  `skillshield-vault/src/main` und `skillshield-ui/src/main` (AK-9, AK-17). AK-7 [Prüfer]: Liste der Quelle (Namen,
  Größen, SHA-256) vor und nach dem Lauf gleich; nichts Neues unter `C:\Program Files` und im Benutzerordner außer
  dem Maven-Speicher. AK-16 [Prüfer]: optional, siehe 11.5. AK-38 Ersatzbeleg: `PaketZipIT` (entpackte ZIP, Suchpfad
  nur `System32`, Laufzeit und DLLs aus dem Paket, Bild gelesen).
- **AK:** AK-9, AK-17 (Wächter), AK-29, AK-31, AK-32, AK-33, AK-36 (Gesamtabgleich), AK-37, AK-38 (Ersatzbeleg; die
  Sichtprüfung bleibt offen).
- **Gezielter Lauf:** `mvn -B -o -pl skillshield-app test -Dtest=DokumenteWiderspruchsfreiTest,ErsteSchritte*,
  DateiAnleitungTest,BildGrenzenDokumenteTest,TexterkennungAnleitungTest,NameDokumenteTest,PdfDokumenteTest
  -Dsurefire.failIfNoSpecifiedTests=false`. Danach qa: voller Lauf.

### Zuordnung AK zu Tasks

| AK | Task | AK | Task | AK | Task |
|----|------|----|------|----|------|
| AK-1 | T-4 | AK-14 | T-2 | AK-27 | T-4 |
| AK-2 | T-2, T-3, T-4 | AK-15 | T-2 [L], Sichtprüfung [S] | AK-28 | T-4 |
| AK-3 | T-2, T-4 | AK-16 | T-2 [L], T-5 [Prüfer, optional] | AK-29 | T-5 |
| AK-4 | T-4 | AK-17 | T-2, T-5 | AK-30 | T-4 [L], Sichtprüfung [S] |
| AK-5 | T-3, T-4 | AK-18 | T-3 | AK-31 | T-5 |
| AK-6 | T-4 | AK-19 | T-3 | AK-32 | T-4, T-5 |
| AK-7 | T-4 [L], T-5 [Prüfer] | AK-20 | T-3 | AK-33 | T-5 |
| AK-8 | T-2, T-3, T-4 | AK-21 | T-3 | AK-34 | T-1 (Einfrieren), T-3 |
| AK-9 | alle, Beleg T-5 | AK-22 | T-3 | AK-35 | T-4 (mit A-1) |
| AK-10 | T-2 | AK-23 | T-1 (Einfrieren), T-3 | AK-36 | T-2, T-4, T-5 |
| AK-11 | T-2 | AK-24 | T-3 | AK-37 | T-1 (vorab), T-4, T-5 |
| AK-12 | T-2 | AK-25 | T-3, T-4 | AK-38 | T-5 (Ersatz), Sichtprüfung |
| AK-13 | T-2, T-3 | AK-26 | T-3 | | |

## 8. Abweichungen

**Von Plan.md:** Der Nachtrag vom 07.12.2026 („Java 21 wird auf dem Zielrechner vorausgesetzt; ein Installationspaket
gibt es nicht“) und die Vereinbarung vom 15.12.2026 (Tesseract unter `C:\Program Files\Tesseract-OCR`, nicht im Paket)
werden ersetzt. Das ist der ausdrückliche Auftrag des Nutzers vom 21.12.2026. Plan.md wird in T-5 nachgezogen. Sonst
keine.

**Von der Anforderung:**

- **A-1 (AK-35):** Die vier Probeläufe (`HauptprobeIT`, `ProbestartIT`, `StartketteIT`, `SpurenfreiheitIT`) laufen
  nicht zusätzlich gegen die entpackte ZIP mit der Laufzeit aus dem Paket. Sie laufen gegen den Programmordner. Ihr
  Probebild liegt dort, wo das Skript die Laufzeit erwartet (`laufzeit`), und hat dieselben Module plus
  `java.instrument` für den Agenten. Die echte Laufzeit belegen `PaketLaufzeitIT` (Programmordner) und `PaketZipIT`
  (entpackte ZIP, byte-gleich zum Ordner). Begründung: `java.instrument` soll nicht nur für Tests ins Produkt. Vier
  weitere volle Probeläufe würden den vollen Lauf um geschätzt 10 bis 15 Minuten verlängern.
- **A-2 (AK-22, OF-4):** Die Prüfung ist „normale Datei, nicht leer“. Das gilt auch für die DLLs, nicht nur für die
  Modelle. Rechte und Besitzer entfallen ganz, auch für `C:\Program Files`, weil dieser Ort nicht mehr gesucht wird
  (AK-19). Freigabepunkt 11.1.
- **A-3 (AK-8, OF-3):** Fehlt die Tesseract-Quelle ganz, meldet der Bau „übersprungen“, und der Build bleibt grün. Ist
  sie da, aber falsch (Teil fehlt, andere Größe oder Prüfsumme), **scheitert** der Bau. Begründung: Wer eine Quelle
  hat, will ein Paket. Eine falsche Version soll nicht still ohne ZIP durchgehen. Der Ordner `target/SkillShield`
  entsteht auch ohne Quelle, damit die übrigen Tests laufen. `Stand.txt` kennzeichnet ihn dann als „nicht
  weitergeben“.
- **A-4 (AK-23 „Fassung Standard“):** Die Fassung der Modelle ist im Projekt nur durch Größe und Prüfsumme belegt,
  nicht durch einen Namen. `Stand.txt` nennt darum nur `deu, eng` mit Prüfsummen. Freigabepunkt 11.4.
- **A-5 (AK-2):** `Lizenz-FlatLaf.txt` bleibt oben (AK-28). Die übrigen Lizenztexte liegen in `lizenzen/`. Die
  Übersicht heißt `Lizenzen.txt`.

## 9. Was ohne Bildschirm offen bleibt („nicht geprüft, Sichtprüfung durch den Nutzer“)

- AK-38 vollständig (OF-6). Es gibt keinen festen Rechner ohne Java und ohne Tesseract. Der Ersatzbeleg ist
  `PaketZipIT` (Suchpfad nur `System32`, Module aus dem Paket). Auf dem Prüfrechner liegt Tesseract trotzdem unter
  `C:\Program Files`. Belegt ist nur, dass er nicht geladen wird.
- AK-15 [S] (keine Rückfrage nach Administratorrechten), AK-30 [S] (Liesmich verständlich), das echte Doppelklicken
  (Fenster öffnet sich, Eingabeaufforderung schließt sich), Verhalten von SmartScreen und Virenschutz bei einer ZIP mit
  Herkunftsmarkierung, „Doppelklick direkt in der ZIP“ im Explorer (nachgestellt durch die Kopie nur der Startdatei).
- Die angepassten Bildschirm-Szenarien (`HauptprobeIT`, `Szenarien`) sind kompiliert, aber nicht gelaufen.
- Netzverkehr nativer Teile, Sicherheitslücken der DLLs und der Laufzeit (offline, kein dependency-check für native
  Teile) und WER-Absturzberichte außerhalb der geprüften Ordner: weiter „nicht geprüft“.
- Ob `javaw.exe` aus dem `jlink`-Bild seine Signatur behält (wichtig für SmartScreen): nicht geprüft.

## 10. Vermutungen (aus Code und Messungen abgeleitet, Nachmessung geplant)

- **V-1:** Die 26 DLLs aus `messung-t2.txt` Abschnitt 2 reichen für die Erkennung. Nachmessung in T-1 Nr. 1 und 2.
- **V-2:** Tesseract öffnet den Modellordner mit einem 8-Bit-Pfad. Mit UTF-8 kann ein Ordner mit Umlauten scheitern.
  Nachmessung mit Entscheidungsregel in T-1 Nr. 3.
- **V-3:** `java.base`, `java.desktop`, `java.logging`, `jdk.localedata` (de, en) und `jdk.accessibility` reichen.
  `windows-1252` liegt in `java.base`. FlatLaf braucht `jdk.unsupported` nicht. Nachmessung in T-1 Nr. 4.
- **V-4:** `--exclude-files=**keytool.exe` entfernt nur `keytool.exe`. Nachmessung in T-1 Nr. 4.
- **V-5:** Tesseract ist ein MinGW-Bau (`libgcc_s_seh-1`, `libstdc++-6`, `libwinpthread-1`) und braucht keine
  Visual-C++-Laufzeit. Die Java-Laufzeit bringt ihre `vcruntime140.dll` selbst mit. Nachmessung in T-1 Nr. 2 und 4.
- **V-6:** Größen: Texterkennung etwa 140 MB (26 DLLs rund 120 MB, davon `libtesseract-5.dll` 101,5 MB; Modelle
  19,6 MB), Laufzeit etwa 50 bis 70 MB, entpackt zusammen etwa 200 MB, ZIP etwa 80 bis 130 MB. Der Bau dauert etwa
  20 bis 60 Sekunden länger (`jlink`, Kopie, ZIP), das Entpacken im Test unter 15 Sekunden. Nachmessung in T-1 Nr. 5.
- **V-7:** Die Laufzeit und Tesseract legen im Programmordner nichts an. Nachmessung in T-3 (`PaketLaufzeitIT`).
- **V-8:** Das Probebild mit Agent läuft aus `<Probeordner>/laufzeit`, obwohl der Probeordner Leerzeichen und Klammern
  enthält. Nur die Optionswerte müssen ohne Leerzeichen sein, und sie zeigen nach `<Umgebung>`. Nachmessung in T-2.
- **V-9:** Der Code-Ort von `OrtPruefung` in der Shade-JAR ist `skillshield.jar`. Nachmessung in T-3
  (`PaketLaufzeitIT`, Modulliste).
- **V-10:** Die Erkennung liefert je Ort bei Wiederholung denselben Text. Nachmessung in T-1 Nr. 6.
- **V-11:** JNA lädt die abhängigen DLLs aus dem Ordner der Programmbibliothek, auch bei einem Unicode-Pfad
  (gemessen in `messung-t2.txt` V-4 nur für einen ASCII-Pfad). Nachmessung in T-1 Nr. 2.
- **V-12:** Das Temurin-JDK 21 des Baurechners hat `jmods` (`Laufzeitbild.moeglich()` ist dort heute wahr).
  Festgehalten in T-1.
- **V-13:** Der Produktcode nutzt kein `java.util.prefs` (Suche im Code: kein Treffer), also schreibt die Laufzeit
  nichts in die Registry. Belegt nur am Code; der Registry-Vergleich ist optional (11.5).
- **V-14:** Dauer des io-Testlaufs, siehe T-3.

## 11. Offene Punkte für die Freigabe

**Kein neues Plugin, keine neue Bibliothek nötig.** Es gibt dazu keine Freigabefrage (OF-1, Abschnitt 1).

### 11.1 Besitzer- und Rechteprüfung der Texterkennung entfällt (OF-4, ändert eine Sicherheitsfunktion)

Vorschlag: Im Paket gilt der feste Ort `texterkennung` neben `skillshield.jar`. Er ergibt sich nur aus dem Code-Ort des
Programms und nicht aus Umgebung, Eigenschaften, Eingaben oder Einstellungen. Geprüft wird nur „normale Datei, nicht
leer“, dazu wie bisher der Abgleich der geladenen Sprachen. **Auswirkung:** Wer unter dem Konto des Anwenders in den
Programmordner schreiben kann, kann eine DLL oder ein Modell der Texterkennung austauschen, das dann beim nächsten Bild
im Programm läuft. Das Programm merkt das nicht, genau wie heute schon bei `skillshield.jar`. Alternative, nicht
empfohlen (weitere Härtung): Prüfsummen aller 29 Teile vor dem ersten Laden prüfen. Das bedeutet rund 140 MB lesen,
geschätzt 0,3 bis 1 Sekunde beim ersten Bild, eine neue Lesestelle in io und mehr Testaufwand. **Bitte entscheiden.**

### 11.2 Lizenzen der Texterkennung (OF-5, blockiert T-4)

Im Projekt liegt nur der Apache-2.0-Text, der für Tesseract, die Modelle und JNA reicht. Für die weiteren 25 DLLs gibt
es keine Lizenztexte, und ohne Netz lassen sie sich nicht beschaffen. T-1 prüft, ob der Installer-Ordner Lizenztexte
enthält. **Erwartung aus allgemeinem Wissen, nicht geprüft und keine Rechtsauskunft:** Die meisten Teile stehen unter
freizügigen Lizenzen (BSD, MIT, zlib, libpng, libtiff, Apache-2.0; zum Beispiel Leptonica, libarchive, libcrypto,
libjpeg, libpng, libwebp, zstd, zlib). Einige stehen vermutlich unter Copyleft-Lizenzen:

- `libjbig-0.dll` (JBIG-KIT, vermutlich GPL-2.0 oder neuer),
- `libiconv-2.dll` (vermutlich LGPL-2.1 oder neuer),
- `libgcc_s_seh-1.dll` und `libstdc++-6.dll` (vermutlich GPL-3.0 mit GCC-Laufzeitausnahme),
- `libwinpthread-1.dll` (Lizenz unklar).

Bei GPL oder LGPL können Pflichten zur Weitergabe des Quelltexts gelten. Zu entscheiden sind drei Fragen:

- (a) Wer bestätigt die Lizenzen (Nutzer oder KV)?
- (b) Wer legt die Lizenztexte unter `skillshield-app/src/main/lizenzen/texterkennung/` ab? Der engineer lädt nichts
  herunter.
- (c) Sind Copyleft-Teile für die Weitergabe innerhalb der KV annehmbar?

Ohne Texte kommt nach AK-28 keine Texterkennung ins Paket, also entsteht keine ZIP. Dazu kommt: Falls T-1 die
Visual-C++-Laufzeit im `jlink`-Bild findet, gilt deren Lizenz. Temurin liefert sie selbst mit. Der Lizenzstand ist zu
bestätigen.

### 11.3 Quelle der Tesseract-Dateien und Git (OF-2)

Empfehlung: Die Quelle bleibt die vorhandene Installation unter `C:\Program Files\Tesseract-OCR\` und wird nur
gelesen. `jnidispatch.dll` kommt aus dem JNA-JAR. Der Bau prüft jede Datei gegen die Soll-Liste. Die Dateien kommen
**nicht** ins Git-Repository. Gründe: Sie sind etwa 140 MB groß (V-6, genaue Zahl in T-1), und
`libtesseract-5.dll` allein hat 101,5 MB (96,8 MiB). Das liegt knapp unter der Sperrgrenze üblicher Git-Hoster von
100 MiB je Datei. Jeder Push nach einem Feature würde das Repository dauerhaft vergrößern. Folge: Nur ein Rechner mit
dieser Installation baut die ZIP. Herkunft des Installers: Herausgeber und Installer-Version sind im Projekt nicht
festgehalten. T-1 hält die Ausgabe von `tesseract --version` fest. **Bitte bestätigen Sie die Quelle** und nennen Sie,
falls bekannt, den Installer (zum Beispiel UB Mannheim).

### 11.4 Fassung der Modelle (AK-23)

„Standard“ ist nicht belegt, belegt sind Größe und Prüfsumme. Die beiden Modelle haben sehr verschiedene Größen
(`deu` 15,4 MB, `eng` 4,1 MB). Vielleicht stammen sie aus verschiedenen Fassungen. Vorschlag: so lassen, weil die
Gütemessung genau mit diesen Dateien gemacht wurde. `Stand.txt` nennt keine Fassung (A-4).

### 11.5 Verzichtbare oder verschiebbare Kriterien für Stufe 1 (Vorschlag zur Verkleinerung)

| Kriterium | Vorschlag | Ersparnis |
|-----------|-----------|-----------|
| AK-35 in voller Form | ersetzen durch A-1 | kein `java.instrument` im Produkt, etwa 10 bis 15 Minuten im vollen Lauf, kein Umbau der vier Probeläufe auf die ZIP |
| AK-16 [Prüfer] Registry-Vergleich | verschieben oder streichen; der Produktcode nutzt kein `java.util.prefs`, und AK-16 [L] bleibt | ein manueller Prüfschritt bei qa mit Probestart von Text, Datei und Bild |
| AK-7 [Prüfer] Vorher-nachher der Quelle | auf den Test mit synthetischer Quelle (T-4) und Nur-Lesen im Code beschränken | ein manueller Prüfschritt mit rund 140 MB Prüfsummen |
| AK-37 Dauer des Entpackens | streichen (keine Grenze); Größen bleiben im Bericht | wenig, nur Bericht |
| AK-13 Klammern im Ordnernamen | behalten, aber nur über den gemeinsamen Probeordnernamen | schon minimal |
| AK-33 IT-Anleitung neu | kurz fassen: Ort, Tausch, Prüfsummen in `Stand.txt` | etwa die Hälfte der Dokumentarbeit dort |
| AK-30 [S], AK-15 [S], AK-38 | Sichtprüfung durch den Nutzer, ohne Test | keine Arbeit im Plan |
| AK-27, AK-28 | **nicht verzichtbar** (Weitergabe), aber durch 11.2 blockiert | – |

Ohne AK-35 (volle Form), AK-16 [Prüfer], AK-7 [Prüfer] und AK-37 (Dauer) bleibt es bei 5 Tasks. T-4 und T-5 werden
etwas kleiner, und der volle Lauf bleibt etwa so lang wie heute plus rund eine Minute.

### 11.6 Entscheidungen des architect (zur Kenntnis, bei Widerspruch bitte melden)

- `jdk.accessibility` kommt in die Laufzeit (Bildschirmleser über die Access Bridge, README). `keytool.exe` kommt nicht
  hinein. `jdk.localedata` nur mit `de` und `en`.
- Kein Rückfall auf ein installiertes Java (OF-7). Entwickler starten mit `java -jar` oder aus `target\SkillShield`.
- Eine Meldung für „Datei aus der ZIP geöffnet“ und „Laufzeit fehlt“ (Wortlaut in 2.2, glättbar).
- A-3: Bei falscher Quelle scheitert der Bau. Ohne Quelle meldet er „übersprungen“.
- Probeordner `Test Ordner (äöü)` für alle Proben.
- Liesmich verweist bei Sicherheitswarnungen nur an den Ansprechpartner (OF-9). Grenzwerte 150 Zeichen und 200 Wörter
  (OF-8).

### 11.7 Sichtprüfung durch den Nutzer

Die Punkte aus Abschnitt 9, vor allem AK-38 auf einem Rechner ohne Java und Tesseract, falls einer verfügbar wird.
Optional: ein gezielter Bildschirmlauf der angepassten Szenarien nach T-5, nur mit Ja des Nutzers.

## 12. Nachträge aus der Umsetzung

Zwei Stellen dieses Plans haben sich in der Umsetzung geändert. Der Wortlaut oben bleibt unverändert; es gilt dieser
Abschnitt.

- **Eine JAR im Ordner `laufzeit` ist erlaubt (zu 2.1 und T-2).** Das `jlink`-Bild enthält `lib/jrt-fs.jar`. Das ist
  die einzige JAR im Ordner `laufzeit`. Alle anderen JARs sind dort verboten (Test `PaketInhaltIT`). Die Datei gehört
  zum Bild und ist kein Teil des Programms.
- **Im Programmordner liegen oben 12 Dateien, nicht 13 (zu T-4, „Bestandstests“).** Die Positivliste von
  `PaketInhaltIT` hat 12 Einträge: `skillshield.jar`, `SkillShield.cmd`, `Liesmich.txt`, `Lizenzen.txt`,
  `Lizenz-FlatLaf.txt`, `Stand.txt`, `Beispiel-Profil.txt`, `Erste-Schritte.txt`, `Anleitung-Tresor.txt`,
  `Anleitung-Eigene-Begriffe.txt`, `Anleitung-Profil-fuer-Administratoren.txt` und `Anleitung-Dateien.txt`. Dazu kommen
  die drei Ordner `laufzeit`, `texterkennung` und `lizenzen`.
