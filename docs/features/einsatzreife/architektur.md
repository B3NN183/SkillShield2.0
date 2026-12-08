# Architektur: Einsatzreife (`einsatzreife`)

Stand: 06.12.2026. Geschrieben vom architect auf Grundlage von `anforderung.md` (AK-1 bis AK-55), `Plan.md` mit den
Nachträgen vom 24.11. und 04.12.2026, `README.md`, `docs/betrieb/`, `skillshield-app/pom.xml` samt
`src/main/start/SkillShield.cmd`, der Wurzel-`pom.xml` und den Nachträgen der Pläne `eigene-begriffe`,
`tresor-grundlage`, `server-hosts-erkennung` und `oberflaeche-mvp` (`sichtpruefung.md`). Kein Code ausgeführt; was
hier über das heutige Verhalten steht und nicht ausdrücklich als gezählt gekennzeichnet ist, ist **Vermutung (V-n)**
und wird in T-1 gemessen.

Vorentscheidungen der Hauptsitzung, mit der Freigabe zu bestätigen: **E-1** Java 21 wird vorausgesetzt (keine eigene
Laufzeit im Paket). **E-2** `dependency-check` bleibt gesperrt, im Bericht „nicht geprüft“. **E-3** Pilot ohne
automatische Erkennung von Personennamen und Telefonnummern, mit Hinweis im Programm, Prüfliste und Einsatzgrenzen.
**E-4** Die Oracle-Passwortlücke wird nur in den Einsatzgrenzen benannt; **dieses Feature ändert keinen Erkenner.**

## 0. Zusammenfassung in normaler Sprache

- Aus `mvn clean verify` entsteht künftig zusätzlich ein fertiger Ordner `skillshield-app\target\SkillShield\` mit
  genau neun Dateien: Programm, Startdatei, Beispielprofil, vier Anleitungen, Lizenz von FlatLaf und eine Stand-Datei
  mit Prüfsumme. Dafür kommt **kein neues Plugin** hinzu: Ein kleiner Java-Schritt im Testcode baut den Ordner, das
  vorhandene Surefire-Plugin führt ihn nach dem Packen aus (eine zusätzliche Ausführung in `skillshield-app/pom.xml`).
- Das ausgelieferte Paket wird **echt** geprüft: in einer zweiten JVM, mit echtem Fenster, am Referenz-Ticket. Gesteuert
  wird es von einem **Java-Agenten aus dem Testcode**, der beim Start mitgeladen wird. Das Produkt bekommt keinen
  Schalter, keinen Kanal und keine Zeile Code dafür. Für den Start über `SkillShield.cmd` (das Skript leert alle
  Java-Optionsvariablen) baut der Test mit dem JDK-Werkzeug `jlink` eine kleine Java-Laufzeit, in die der Wegwerf-
  Benutzerordner und der Agent fest eingetragen sind, und legt sie für diesen einen Start in den Suchpfad. So landet der
  Tresor nachweislich im Probeordner, nie in `%LOCALAPPDATA%\SkillShield`.
- Diese Prüfungen brauchen einen Bildschirm. Die Agenten dürfen keine Fenster öffnen; deshalb startet die Hauptsitzung
  sie mit dem Ja des Nutzers: **gezielte kurze Läufe** (etwa 8 bis 12 Minuten) in T-5 und T-6 und **ein voller Lauf**
  (etwa 45 Minuten) am Ende.
- Die bekannten Mängel werden geschlossen; die zwei lastempfindlichen Zeitprüfungen werden auf „Wachstum und Vergleich
  mit einem Referenzlauf auf demselben Rechner“ umgestellt, ohne die Aussage abzuschwächen.
- Eine kurze Anleitung „Erste Schritte“ (höchstens 900 Wörter, einfache Sprache), ein dauerhafter Hinweis in Bereich 3
  („Namen und Telefonnummern werden nicht automatisch erkannt“), berichtigte Dokumente und ein ehrlicher Prüfbericht
  schließen das Feature ab.
- Gemessen (Lesebefund mit Suche, nicht gebaut): Es gibt **12 Zeilen über 120 Zeichen** in `src/main/**/*.java`, davon
  **11 in Erkenner-Quelltexten**, die dieses Feature nicht ändern darf (E-4, AK-49), und 1 in `Sitzung.java`. Die
  Prüfung gilt deshalb mit einer eingefrorenen Ausnahmeliste für genau diese 11 Zeilen (Kap. 11, A-1).

## 1. Lösungsansatz

### 1.1 Überblick

| Baustein | Inhalt | Task |
|----------|--------|------|
| Messen und Einfrieren | Ausgangsstand, Fundlisten des Referenz-Tickets in drei Fassungen, Machbarkeit der Startkette | T-1 |
| Mängel Oberfläche/App | AK-1 bis AK-4, AK-6, AK-7, AK-8 (a, b) | T-2 |
| Zeitprüfungen im Kern | AK-5, AK-8 (c, d) | T-3 |
| Auslieferungsordner | Teil B ohne Fenster (AK-10 bis AK-15, AK-17), Beispielprofil | T-4 |
| Hauptprobe am Paket | Steuerung der zweiten JVM, Teil C Hauptweg (AK-18 bis AK-31) | T-5 |
| Fehlerfälle, Ersatzprüfungen, Hinweis | AK-32 bis AK-38, AK-44 | T-6 |
| Anleitung, Dokumente, Bericht | Teil D (ohne AK-44), Teil E/F, voller Bildschirmlauf | T-7 |

Produktcode ändert sich nur in `skillshield-ui`: eine Zeile Javadoc in `Sitzung.java`, ein `finally` in
`BegriffDialog`, ein Hinweistext in `KiTextBereich` (zwei neue Konstanten in `Texte`), Javadoc in `SwingDialoge` und
**nur falls T-1 es misst** eine dritte Zeile der Statusleiste in `HauptPanel` (1.7). `skillshield-core`, `-io`,
`-vault` und `SkillShield.cmd` bleiben byte-gleich.

### 1.2 Auslieferungsordner ohne neues Plugin (OF-6)

Vorhanden sind resources-, shade-, surefire-, jar-, enforcer- und clean-Plugin. Keines berechnet eine SHA-256-Prüfsumme;
Code führt im Build nur Surefire aus. Lösung:

- **`PaketBauSchritt`** (Testquelle in `skillshield-app/src/test/java/de/skillshield/app/paket/`) ist eine JUnit-Klasse
  mit genau einem Test. Sie läuft **nur** in einer neuen Surefire-Ausführung `paket-bauen` in der Phase
  `pre-integration-test`, also nach `package` (Shade und Startskript-Kopie) und vor `jar-tests`. Sie
  1. löscht `target/SkillShield/` (nur diesen Ordner, nur unter `target`) und legt ihn neu an,
  2. kopiert byte-gleich: `target/skillshield.jar`, `target/SkillShield.cmd`, aus `../docs/betrieb/` die vier
     Anleitungen und das Beispielprofil (Zielnamen siehe unten),
  3. schreibt `Lizenz-FlatLaf.txt` byte-gleich aus dem Eintrag `META-INF/LICENSE` der fertigen `skillshield.jar`
     (keine zweite Kopie der Lizenz im Repository),
  4. schreibt `Stand.txt`: Version (aus `project.version`), Datum des Baus (`LocalDate.now()`, ISO), Zeile
     `SHA-256 skillshield.jar: <64 Kleinbuchstaben>`; UTF-8, LF.
  Ohne die Systemeigenschaft `skillshield.paketbau=ja` (nur in `paket-bauen` gesetzt) bricht der Test mit Assumption
  ab (übersprungen), damit gezielte Läufe mit `-Dtest=…` (1.4) ihn nicht an falscher Stelle ausführen.
- **Zielnamen im Paket** (Positivliste, AK-11): `skillshield.jar`, `SkillShield.cmd`, `Beispiel-Profil.txt`,
  `Erste-Schritte.txt`, `Anleitung-Tresor.txt`, `Anleitung-Eigene-Begriffe.txt`,
  `Anleitung-Profil-fuer-Administratoren.txt`, `Lizenz-FlatLaf.txt`, `Stand.txt`. Die Quellen heißen
  `docs/betrieb/erste-schritte.md` (neu, T-7), `tresor-anleitung.md`, `eigene-begriffe-anleitung.md`,
  `profil-anleitung.md`, `beispiel-profil.txt` (neu, T-4). Endung `.txt` im Paket, damit ein Doppelklick überall den
  Editor öffnet; der Inhalt ist byte-gleich zur Quelle (AK-47). Bis T-7 enthält das Paket acht Dateien (ohne
  `Erste-Schritte.txt`); T-7 ergänzt die neunte.
- **Ein Befehl (AK-10):** `mvn clean verify` im Wurzelverzeichnis. Mit `-DskipTests` entsteht **kein** Paket (der
  Bauschritt ist ein Test); das ist gewollt: Ein Paket gibt es nur aus einem geprüften Build. README nennt das.
- **ZIP:** nicht vorgesehen (nicht verlangt). Wer eines braucht: Explorer, „Senden an, ZIP-komprimierter Ordner“.

**pom-Änderung (einzige im Feature; trägt die Hauptsitzung vor dem engineer-Lauf von T-4 ein, weil Subagenten keine
pom ändern dürfen).** In `skillshield-app/pom.xml`, Plugin `maven-surefire-plugin`, `<executions>`:

```xml
          <!-- Paketbau nach "package": baut target/SkillShield (einsatzreife T-4); kein eigenes Plugin. -->
          <execution>
            <id>paket-bauen</id>
            <phase>pre-integration-test</phase>
            <goals>
              <goal>test</goal>
            </goals>
            <configuration>
              <includes>
                <include>**/PaketBauSchritt.java</include>
              </includes>
              <systemPropertyVariables>
                <java.awt.headless>true</java.awt.headless>
                <skillshield.paketbau>ja</skillshield.paketbau>
                <skillshield.jar>${project.build.directory}/skillshield.jar</skillshield.jar>
                <skillshield.cmd>${project.build.directory}/SkillShield.cmd</skillshield.cmd>
                <skillshield.paket>${project.build.directory}/SkillShield</skillshield.paket>
                <skillshield.version>${project.version}</skillshield.version>
              </systemPropertyVariables>
            </configuration>
          </execution>
```

und in der vorhandenen Ausführung `jar-tests` unter `systemPropertyVariables` eine Zeile
`<skillshield.paket>${project.build.directory}/SkillShield</skillshield.paket>`. Keine Abhängigkeit, kein Plugin, keine
Änderung an Enforcer, Shade, Resources oder der Wurzel-pom (AK-15). Ein Test `PomPluginlisteTest` (T-4) hält die
Menge der Plugins aller poms fest (clean, resources, compiler, surefire, jar, enforcer, shade, dependency-check).

### 1.3 Steuerung der zweiten JVM ohne Hintertür (OF-5)

**Was es schon gibt:** `TresorAblage.amBenutzerort()` liest genau einmal `user.home` (G-13 des Tresors: über
`-Duser.home` und die Optionsvariablen der JVM umlenkbar; wer das kann, handelt bereits als dieser Benutzer).
`ZweiteJvm` startet Proben mit `-Duser.home=<Wegwerf-Heim>`, `TEMP`/`TMP` im Probeordner und Zeitgrenze;
`TresorProbe.darfLaufen` bricht ab, wenn das Heim nicht genau das erwartete ist oder auf das echte Heim bzw. dessen
`AppData\Local` zeigt (Verbindungspunkte eingeschlossen). Das wird wiederverwendet.

**Problem:** `SkillShield.cmd` nimmt keine Argumente und leert `_JAVA_OPTIONS`, `JAVA_TOOL_OPTIONS`,
`JDK_JAVA_OPTIONS`. Über das Skript gestartet, gäbe es keinen Weg, `user.home` umzulenken, und keinen Weg, die
Oberfläche zu bedienen. Das Skript wird nicht geändert (AK-52).

**Lösung: Probe-Agent und Laufzeitbild (nur Testcode, JDK-Bordmittel).**

1. **Probe-Agent** (`ProbeAgent`, Testquelle): eine Klasse mit `premain(String auftragsdatei)`. Der Test baut daraus
   mit `java.util.jar` eine kleine `agent.jar` (Manifest `Premain-Class`; Inhalt: die Probe-Klassen aus
   `target/test-classes`, `TresorTestdaten` aus dem Test-JAR des Tresors, das Referenz-Ticket als Ressource).
   `premain` läuft **vor** `SkillShieldApp.main` und
   - liest die Auftragsdatei (Szenario, erwartetes Heim, echtes Heim, Ergebnisdatei),
   - prüft `TresorProbe.darfLaufen(user.home, erwartet, echt)`; ist das falsch, endet der Prozess sofort mit
     `Runtime.halt(3)`, **bevor das Produkt irgendetwas liest** (Abbruch vor dem ersten Schritt, AK-19),
   - startet einen Daemon-Faden, der auf das Hauptfenster wartet (Frist) und das Szenario abspielt: Komponenten über
     `Window.getWindows()` und ihre festen Namen (`setName`, z. B. `fuerKiKopieren`, `statusTresor`), Knöpfe mit
     `doClick` auf dem Ereignis-Thread, Tastenkürzel als `KeyEvent` über die Ereigniswarteschlange, Einfügen über die
     Systemzwischenablage und ein Strg+V-Ereignis, Dialoge über Titel und Knopfbeschriftung. **Kein `Robot` für
     Tastatureingaben** (sie könnten in ein fremdes Fenster gehen); höchstens ein Mausklick auf die Titelleiste des
     eigenen Fensters, um es zu aktivieren, wenn Windows es nicht von selbst tut (1.7, AK-35).
   - Alle Prüfungen laufen im zweiten Prozess. In die Ergebnisdatei (außerhalb des Probeordners) schreibt der Agent nur
     Schrittnamen, `ok`, `fehler <Schritt>` oder `nicht-geprueft <Schritt>: <fester Grund>`, **nie einen Wert**.
2. **Direkte Starts** (alle Szenarien außer dem ersten): `<java> <die vier Optionen aus SkillShield.cmd>
   -Duser.home=<heim> -javaagent:<agent.jar>=<auftrag> -jar "<Probeordner>\skillshield.jar"`. Die Optionen liest
   `Probestart.optionenAusStartskript` aus der `start`-Zeile der ausgelieferten `SkillShield.cmd` (ein Test hält fest,
   dass es genau `-XX:-UsePerfData -XX:+DisableAttachMechanism -XX:ErrorFile=NUL -XX:-CreateCoredumpOnCrash` sind).
   Der Test ist Elternprozess und sieht den Rückgabewert (AK-29 (4)).
3. **Start über `SkillShield.cmd`** (Szenario `HAUPTWEG`, AK-18, AK-22): Der Test baut mit `jlink` (über
   `java.util.spi.ToolProvider`, im JDK enthalten) ein Laufzeitbild mit den Modulen, die T-1 misst (V-2), und der
   Option `--add-options="-Duser.home=<heim> -javaagent:<agent.jar>=<auftrag>"`. Die JVM liest diese Optionen aus dem
   Bild selbst; das Leeren der Optionsvariablen im Skript berührt sie nicht. Der Test ruft
   `cmd.exe /c "<Kopie in 'Test Ordner äöü'>\SkillShield.cmd"` mit `PATH=<bild>\bin;%SystemRoot%\System32`,
   `TEMP`/`TMP` im Probeordner und Fallenordnern für `LOCALAPPDATA`/`APPDATA`. Das unveränderte Skript findet die
   `javaw.exe` des Bilds (Java 21), startet sie mit seinen vier Optionen, und der Agent übernimmt. `--add-options`
   trennt an Leerzeichen; deshalb liegen Heim, `agent.jar` und Auftragsdatei unter
   `skillshield-app/target/hauptprobe/…` (Pfad ohne Leerzeichen, sonst Abbruch „nicht ausführbar“). Den Rückgabewert der
   über `start` abgelösten `javaw` kann kein Elternprozess sehen; hier wird nur das Prozessende geprüft
   (`ProcessHandle` mit dem Programmpfad des Bilds). Der Rückgabewert 0 wird in Szenario `NEUSTART` (direkt) belegt.
4. **Kontrollschritt (AK-19):** Vor dem ersten Szenario (a) Schnappschuss des echten Bereichs
   `<echtes user.home>\AppData\Local\SkillShield` (Namen, Größen, Änderungszeiten, oder „fehlt“), (b) mit dem
   Laufzeitbild und mit den Optionen der direkten Starts je einmal `TresorProbe einrichten …` (vorhanden): Die
   Tresordatei muss danach im Wegwerf-Heim liegen, der echte Bereich unverändert sein; sonst **scheitert** der Lauf
   (nicht übersprungen) vor dem ersten Szenario. Danach wird das Heim geleert. (c) Nach dem letzten Szenario derselbe
   Vergleich des echten Bereichs.

**Warum das keine Hintertür ist (AK-20):** Im Produkt ändert sich nichts; `skillshield.jar` im Paket ist byte-gleich
zur gebauten JAR (Prüfsumme) und enthält keine Testklasse (`StartbareJarIT`, unverändert). Der Agent wirkt nur, wenn
der Startende selbst eine andere Java-Laufzeit oder `-javaagent` angibt; das kann er heute schon (G-13, README „Starts
ohne das Skript“). Wächter (Quelltext, Testdaten, Positivliste, `LeseStellenTest`) bleiben unverändert, keine
Ausnahme. security bestätigt das ausdrücklich in T-5.

**Rückfall, falls V-1 scheitert** (keine `jmods` im JDK, `--add-options` wirkt nicht, Skript findet die `javaw` des
Bilds nicht): Szenario `HAUPTWEG` läuft als direkter Start. Dann sind „Start über `SkillShield.cmd` mit Fenster“
(AK-18 Fensterteil, AK-22 erster Satz) **nicht geprüft** mit Grund im Bericht; AK-17 und der Teil von AK-18 ohne Fenster
(Skript aus dem Ordner mit Umlauten bis zur Java-Suche) bleiben automatisiert.

### 1.4 Bildschirmläufe: wer, wann, wie viele

- Normaler Build (`ui.headless=true`): Alle Szenarien mit Fenster melden „übersprungen“ (Assumption auf
  `GraphicsEnvironment.isHeadless()` im Test-Prozess), nie „bestanden“ (AK-21). Ohne Fenster laufen: Paketbau und
  Paketprüfungen (T-4), AK-17, die Startkette ohne Fenster (`StartketteIT`, `-Djava.awt.headless=true` im Bild: das
  Programm endet mit Code 2, der Agent belegt `user.home` und sein Laden), alle Dokumenttests, AK-34/AK-44 bei
  Skalierung 100 % (Layout ohne Fenster, 1.7).
- **Gezielter Bildschirmlauf** (Hauptsitzung, mit Ja des Nutzers; etwa 8 bis 12 Minuten, weil der Kern 0 Tests ausführt):
  `mvn -B verify -Dui.headless=false -Dtest=PaketBauSchritt,<Klassen> -Dsurefire.failIfNoSpecifiedTests=false`.
  `-Dtest` gilt in jeder Surefire-Ausführung; deshalb prüft jede neue Klasse zu Beginn ihre Eigenschaft
  (`skillshield.paketbau`, `skillshield.paket`) und meldet sonst „übersprungen“. So baut nur `paket-bauen` das Paket,
  und nur `jar-tests` spielt die Szenarien.
- **Voller Bildschirmlauf** am Ende (T-7): `mvn -B clean verify -Dui.headless=false`, etwa 45 Minuten.
- **Ablauf je Task mit Bildschirm:** engineer → reviewer + security (parallel; security prüft den Agenten, **bevor** er
  auf dem Rechner des Nutzers Fenster öffnet) → Hauptsitzung: Bildschirmlauf mit Ja des Nutzers, legt die
  Surefire-Berichte (`TEST-*.xml` der Szenario-Klassen, enthalten nur Test- und Schrittnamen) unter
  `docs/features/einsatzreife/laeufe/` ab → qa (eigener Build ohne Bildschirm, wertet die abgelegten Berichte als
  Beleg). Scheitert der Bildschirmlauf, ist das ein FAIL und geht mit dem Bericht zurück an den engineer.
- Während eines Bildschirmlaufs darf der Rechner nicht bedient werden. Die Windows-Zwischenablage wird überschrieben;
  ist der Verlauf (Win+V) an, enthält er danach das erfundene Referenz-Ticket (nur synthetische Daten).

### 1.5 Zeitprüfungen unter Last (AK-5)

Heute: `PathRecognizerUnixTest` prüft jede `ak49…`-Eingabe mit `assertTimeoutPreemptively(2 s)`; gemessen wurden dort
1,7 bis 2,3 s für den Scanner ohne Last (Nachtrag T-7 `server-hosts-erkennung`). `BegriffeGrenzlastTest` prüft
`< 2 s` je Eingabe und „Median ≤ 1,25 × V-9 + 50 ms“ gegen feste, auf diesem Rechner gemessene Millisekunden.

Neu, gemeinsame Testhilfe `Laufzeitvergleich` im Kern (Testquelle):

1. **Wachstum:** Für eine Eingabe der Größe n und dieselbe Bauart mit n/8 laufen beide Größen **abwechselnd**
   (2 Aufwärmläufe, dann 5 Paare); verglichen werden die Mediane: `t(n) ≤ 8 × 2 × max(t(n/8), 20 ms)`. Lineares
   Verhalten liegt bei etwa 8, quadratisches bei 64. Last trifft beide Größen gleich.
2. **Referenzlauf auf demselben Rechner:** abwechselnd mit einem festen Kalibrierschritt (lineare Zeichenschleife über
   dieselbe Eingabe) bzw., wo vorhanden, der eingefrorenen Vorgängerfassung; Grenze `t ≤ K × t(Referenz)` mit K = 2 ×
   Median des in T-3 ohne Last gemessenen Verhältnisses (Wert und Messung im Javadoc). Das ersetzt die absoluten 2 s
   in `PathRecognizerUnixTest` und die festen V-9-Werte in `BegriffeGrenzlastTest` („nicht langsamer als heute“ wird
   „höchstens 1,25 × Referenzlauf + 50 ms“, Referenz = Weg ohne Begriffsstufe, gemessen im selben Test).
3. **Schutz gegen Hängen:** jeder Einzellauf weiter mit `assertTimeoutPreemptively`, aber 60 s (nur gegen
   Endlosschleifen, nicht die Aussage).
4. **Fundzahlen** der Grenzlast-Eingaben bleiben unverändert hart geprüft.
5. **Gegenproben** (`LaufzeitvergleichTest`): ein künstlich quadratischer Schritt scheitert an (1); ein künstlich um
   Faktor 3 linear verlangsamter Schritt scheitert an (2); ohne Verlangsamung bestehen beide.
6. **Nachweis unter Last** (`LaufzeitUnterLastTest`, läuft in jedem Build): startet einen Hilfsprozess
   (`Lastgenerator`, Testquelle, so viele Rechenfäden wie Kerne, eigene Zeitgrenze, wird am Ende beendet) und lässt die
   umgestellten Prüfungen an drei Stellvertretern (`ak49DreizehnAnfuehrungszeichenArtenMitUnixKoepfen`, der längste
   `BegriffeGrenzlastTest`-Fall, ein `ak49`-Fall mit einer Million Zeichen) **dreimal hintereinander** bestehen.

Umgestellt werden (a) alle Nutzungen von `LIMIT` in `PathRecognizerUnixTest`, (b) `BegriffeGrenzlastTest`, (c)
weitere Tests mit fester Zeitgrenze nur, wenn T-1 (V-9) ohne Last mehr als 50 % ihrer Grenze misst. Ergibt (c) mehr
als fünf Klassen: anhalten, Hauptsitzung entscheidet. Alle übrigen Zeittests bleiben und stehen im Bericht als
„lastempfindlich, nicht umgestellt“.

### 1.6 Zeilenlänge (OF-7)

Gezählt mit der Suche `^.{121,}` (Zeichen, nicht Bytes) am 06.12.2026:

| Bereich | Zeilen > 120 | Dateien |
|---------|-------------:|---------|
| `src/main/**/*.java` alle Module | **12** | `Ipv4Recognizer` 1, `UrlRecognizer` 6, `KvNumberScanner` 3, `OdbcRegel` 1, `Sitzung` 1 |
| `src/main/start/SkillShield.cmd` | 2 | (kein Java; Skript bleibt unverändert) |
| `src/test/**/*.java` alle Module | 124 | 39 Dateien, viele davon eingefrorene Prüfstände |

Maßstab: **Java-Quelltext unter `src/main` aller Module**, nicht Tests (dort lägen eingefrorene Prüfstände) und nicht
das Startskript. `Ipv4Recognizer`, `UrlRecognizer` und `KvNumberScanner` stehen im Kern-Siegel; `OdbcRegel` ist
Erkennercode. Eine Änderung dort widerspräche AK-49 und E-4. Deshalb (A-1): `ZeilenlaengeTest` (app) zählt alle
Zeilen über 120 Zeichen in `../skillshield-*/src/main/java/**/*.java` und verlangt **0 außerhalb einer eingefrorenen
Ausnahmeliste** mit genau diesen vier Erkennerdateien und ihren Höchstzahlen (1, 6, 3, 1). `Sitzung.java` wird
behoben. Selbsttests: eine Zeile mit 121 Zeichen schlägt an, eine mit 120 nicht; Umlaute zählen als ein Zeichen.

### 1.7 Ersatzprüfungen, Statusleiste und Fokus (OF-9)

**Zustände der Statusleiste (aus dem Code, `HauptPanel` + `Texte`).** Zeile 1: Profil + Tresor + Knopf „Tresor …“;
Zeile 2: eigene Begriffe + Knopf „Eigene Begriffe …“.

| Teil | Zustände (längste Form) |
|------|--------------------------|
| Profil | „Kein Profil geladen“, „Ohne Profil fortgefahren“, `profilGeladen(<60 Zeichen Name aus den breitesten erlaubten Zeichen>, 9999, <12 Zeichen>)`, `profilFehlerhaft(10, true)` |
| Tresor | „Kein Tresor eingerichtet“, „Tresor gesperrt“, „Tresor entsperrt“, „Tresordatei nicht lesbar“, „Ohne Tresor fortgefahren“ |
| Begriffe | `begriffeAngewendet(500)`, `BEGRIFFE_NICHT_ANGEWENDET` + je einer der fünf Gründe |

Geprüft wird jede Kombination von Profil × Tresor in Zeile 1 und jeder Begriffszustand in Zeile 2: Die mit der
tatsächlichen Schrift gemessene Textbreite jedes Etiketts ist höchstens seine zugeteilte Breite, und der von Swing
gezeigte Text (`SwingUtilities.layoutCompoundLabel`) ist gleich dem vollen Text (kein „…“). Die Texte werden über die
`Texte`-Funktionen erzeugt und in die echten Etiketten gesetzt; der Name-Platzhalter besteht aus dem breitesten Zeichen,
das `ProfilLeser` im Namen zulässt, die Zahl der Einträge aus der Obergrenze des Profils (T-1 bestimmt beides, V-6).

- **100 %:** ohne Fenster im normalen Build (`HauptPanel` mit FlatLaf in 900 × Mindesthöhe gelegt, `doLayout` rekursiv),
  `StatuszeileBreiteTest` (app).
- **125 % und 150 %:** im Bildschirmlauf, direkte Starts mit `-Dsun.java2d.uiScale=1.25` bzw. `1.5`
  (Szenario `ERSATZ_SKALIERT`), Fenster auf Mindestgröße.
- **Vermutung V-6:** Mit einem Profilnamen von 60 breiten Zeichen passt Zeile 1 bei 900 px **nicht** (etwa 650 px Name
  plus Tresorzustand und Knopf). Misst T-1 das, bekommt der Profilstatus in T-6 eine **eigene Zeile** (Statusleiste
  dreizeilig, Reihenfolge der Kinder und Tab-Folge unverändert). Kein Kürzen, kein „…“.

**AK-33 (Rückfrage beim Entfernen).** `SwingDialoge.begriffEntfernenBestaetigt` hängt die Rückfrage an das gerade aktive
Fenster, also die Liste der Begriffe; `JOptionPane` erscheint mittig über diesem Dialog und **überdeckt damit
zwangsläufig die Liste**. Die Sichtprüfung meinte „über“ im Sinn von „vor dem Dialog, nicht dahinter verborgen“
(Nachtrag T-5 `eigene-begriffe`; Javadoc der Methode). Geprüft wird deshalb (A-2): Die Rückfrage gehört dem Dialog
„Eigene Begriffe“, ist sichtbar und modal, liegt vollständig im sichtbaren Bildschirmbereich und überlappt den Dialog,
der Dialog bleibt dahinter sichtbar; bei Standard- und bei Mindestgröße des Dialogs. Eine geometrisch neben der Liste
platzierte Rückfrage wäre eine Produktänderung ohne Nutzen und wird nicht gebaut.

**AK-35 (Fokusrahmen).** Für jedes Element der Tab-Folge wird es zweimal in ein Bild gezeichnet (mit dauerhaftem Fokus,
dann mit Fokus auf einem anderen Element); verglichen werden die Randpixel (Rahmenbreite laut FlatLaf). FlatLaf zeichnet
den Rahmen nur für den echten Fokusbesitzer; das braucht ein **aktives** Fenster. Wird das Fenster nach 3 s und einem
Klick auf die eigene Titelleiste nicht aktiv, meldet der Agent `nicht-geprueft fokusrahmen`, und der Test endet als
„übersprungen“ (wie `BegriffDialogTest`).

**AK-36 (Alt-Kürzel).** Für jede Schaltfläche mit Kürzel im Hauptfenster: Buchstabe in der Beschriftung, gesetzter
`displayedMnemonicIndex`, Alt+Buchstabe als Ereignis löst sie aus (Zähler über einen zusätzlichen `ActionListener`).
Reihenfolge so, dass Handlungen mit Rückfrage mit „Abbrechen“ beantwortet werden; Alt+E („Beenden“) zuletzt, ohne
Zuordnung, als Ende des Szenarios.

### 1.8 Anleitung, Beispiele, Einsatzgrenzen (AK-39 bis AK-47)

- `docs/betrieb/erste-schritte.md`, Gliederung genau in der Reihenfolge von AK-39 als Überschriften zweiter Ebene:
  Voraussetzungen, Start, Tresor beim Start, Die fünf Schritte, Was das Programm nicht für Sie erledigt, Prüfliste vor
  dem Weitergeben, Häufige Meldungen, Fragen. Höchstens 900 Wörter, einfache Sprache.
- **Belegte Beispiele (AK-41, AK-42):** Jedes Beispiel steht in genau einer Zeile der Form
  ``Beispiel: `<Eingabe>` → `<Text für die KI>` `` (ohne Profil). `ErsteSchritteBeispielTest` sucht diese Zeilen mit
  einfachen Zeichenkettenoperationen (kein regulärer Ausdruck mit verschachtelten Wiederholungen), schickt die Eingabe
  durch `TextScanner.standard()` und `Pseudonymizer` und vergleicht zeichengleich. Eine Grenze wird so belegt, dass der
  geschützte Teil im Ergebnis **stehen bleibt** (z. B. Name, Rufnummer, Passwort ohne Stichwort, zweites Vorkommen).
  Für (7) Dateien/Screenshots, (8) Win+V/kein Sperren und (9) nur Windows gibt es kein Scan-Beispiel; dort prüft der
  Test nur das Stichwort.
- Beispiele verwenden **keinen** Wert aus AK-26 (also auch nicht `Sommer2026!` aus dem Wortlaut von AK-42 (4), sondern
  ein anderes erfundenes Passwort); so kann AK-12 streng prüfen (S-1).
- **Meldungen (AK-45):** Die Anleitung zitiert die Meldungen des Programms wörtlich in „…“. Der Test verlangt für jedes
  Zitat einen gleichen Text in `Texte` (Konstante) oder einen gleichen festen Anfang einer `Texte`-Funktion. Achtung:
  „Eingabe zu lang“ gibt es im Programm nicht; zitiert wird „Der Text ist zu lang (höchstens 1.000.000 Zeichen). Es
  wurde nicht gescannt.“ (Präzisierung P-1).
- `profil-anleitung.md`, Abschnitt 12: kurze IPv6-Formen (`::1`) und „Benutzerkennungen in Verbindungen bleiben stehen“
  ergänzen (AK-46 d). Die vorhandenen Anleitungstests müssen unverändert grün bleiben.

### 1.9 Hinweis im Programm (AK-44)

`KiTextBereich` bekommt unter dem Text einen `Hinweistext` (nicht fokussierbar, umbrechend, nicht kopierbar,
zugänglicher Name „Hinweis zum Text für die KI“), immer sichtbar, auch solange Bereich 3 leer ist. Text (Vorschlag,
Wortlaut beim engineer): „Prüfen Sie den Text vor dem Kopieren. Namen und Telefonnummern werden nicht automatisch
erkannt.“ Neue Konstanten `Texte.HINWEIS_VOR_KOPIEREN`, `Texte.NAME_HINWEIS_VOR_KOPIEREN`. Gemessen wie 1.7 (die
bevorzugte Höhe des umbrochenen Textes ist höchstens seine zugeteilte Höhe). Tab-Folge und Kürzel bleiben gleich
(`FokusreihenfolgeTest`, `TastaturTest` unverändert grün).

## 2. Betroffene Module, Pakete, Dateien

### 2.1 Produktivcode (nur `skillshield-ui`)

| Datei | Änderung | Task |
|-------|----------|------|
| `ui/logik/Sitzung.java` | Javadoc-Zeile (heute Z. 915) umbrechen | T-2 |
| `ui/swing/BegriffDialog.java` | `setVisible` in `try`, `dispose()` und `leeren()` im `finally`; paketinterne Überladung mit austauschbarem Anzeigeschritt für den Test (wie `SkillShieldApp.fensterGeschuetztOeffnen`) | T-2 |
| `ui/swing/SwingDialoge.java` | Javadoc: alle Rückfrage-Methoden außer `fehler` laufen auf dem aufrufenden Faden (Aufrufer ist der Ereignis-Thread); Codeänderung nur, wenn T-2 eine abweichende Reaktion der drei neuen Methoden misst (V-11) | T-2 |
| `ui/swing/KiTextBereich.java`, `ui/logik/Texte.java` | Hinweis (1.9) | T-6 |
| `ui/swing/HauptPanel.java` | nur bei Befund V-6: Profilstatus in eigener Zeile | T-6 |

### 2.2 Testcode und Dokumente (neu, Signaturskizzen)

**Kern (`skillshield-core/src/test/java/de/skillshield/core/`), T-3:**

```java
/** Zeitprüfung auf Wachstum und gegen einen Referenzlauf auf demselben Rechner (1.5). */
public final class Laufzeitvergleich {
    /** t(n) <= 8 * 2 * max(t(n/8), 20 ms), Mediane aus abwechselnden Läufen; scheitert mit Fall-ID. */
    public static void linear(String fall, IntFunction<String> eingabe, int n, Function<String, ?> schritt);
    /** t(kandidat) <= faktor * t(referenz) + zuschlagMs, abwechselnd gemessen. */
    public static void nichtLangsamerAls(String fall, String text, Function<String, ?> referenz,
                                         Function<String, ?> kandidat, double faktor, long zuschlagMs);
}
public final class Lastgenerator { public static void main(String[] args); } // Kerne, Sekunden; nur Rechnen
class LaufzeitvergleichTest { }      // Gegenproben quadratisch / linear x3 / unverändert
class LaufzeitUnterLastTest { }      // drei Stellvertreter, dreimal, mit Hilfsprozess
```

**App (`skillshield-app/src/test/java/de/skillshield/app/paket/`), T-1, T-4 bis T-7:**

```java
final class PaketBauSchritt { @Test void paketBauen(); }               // T-4, nur in paket-bauen
class PaketInhaltIT { }       // T-4: AK-11, AK-12, AK-13 (Datei), AK-14, AK-47; eigene, unabhängige Positivliste
class StartskriptOhneJavaIT { } // T-4: AK-17 (cmd.exe /c, PATH nur System32, Eingabe aus leerer Datei, Frist 30 s)
class PomPluginlisteTest { }    // T-4: Plugin-Menge aller poms (AK-15)
class ZeilenlaengeTest { }      // T-2: AK-1 (1.6)

final class ReferenzTicketStand {           // T-1, eingefroren
    static final List<String> OHNE_PROFIL;    // "TYP[start,end)konfidenz:quelle", 9 Einträge
    static final List<String> BEISPIELPROFIL; // 19 Einträge (V-8)
    static final List<String> MIT_ARVISPRO;   // ohne Profil, ArvisPro gemerkt
    static final List<String> PFLICHT_SCHUTZ;  // die 20 Werte aus AK-26
    static final List<String> FACHBEGRIFFE;    // die 19 Werte aus AK-27
    static final List<String> HANDARBEIT_OHNE_PROFIL, HANDARBEIT_MIT_PROFIL;
    static String ticket();                    // liest ../skillshield-core/src/test/resources/…/referenz-ticket.txt, LF
}
class ReferenzTicketStandTest { }           // T-1: die drei Listen gegen das heutige Produkt (ohne Fenster)

final class Probenumgebung implements AutoCloseable {   // T-1 (Gerüst), T-5
    static Probenumgebung anlegen(Path paket, String name); // target/hauptprobe/<name>/{Test Ordner äöü,heim,temp,…}
    Path probeordner(); Path heim(); Path temp(); Path tresordatei();
    Schnappschuss echterBereich();                       // AK-19
    void kontrollschritt(Path javaProgramm, List<String> optionen); // 1.3 Punkt 4
}
final class Laufzeitbild { static Path bauen(Path ziel, List<String> module, String optionen); } // jlink
final class AgentJar { static Path bauen(Path ziel); }
final class Probestart {
    record Ergebnis(int code, List<String> schritte, Path standardausgabe, Path fehlerausgabe) { }
    static List<String> optionenAusStartskript(Path cmd);
    static Ergebnis direkt(Probenumgebung u, Szenario s, List<String> zusatz, Duration frist);
    static Ergebnis ueberStartskript(Probenumgebung u, Path bild, Szenario s, Duration frist);
}
enum Szenario { START_OHNE_FENSTER, HAUPTWEG, NEUSTART, OHNE_TRESOR_KNOPF, OHNE_TRESOR_ESC, BEISPIELPROFIL,
                FEHLER_EINGABEN, PROFIL_FEHLER, TRESOR_BESCHAEDIGT, TRESOR_FEHLT, ERSATZ, ERSATZ_SKALIERT }
public final class ProbeAgent { public static void premain(String auftragsdatei); }   // im zweiten Prozess
final class Bedienung { /* finde(name, typ, frist), klick, taste, einfuegen, dialog(titel, frist), antworte */ }
class StartketteIT { }       // T-1 Messung, ab T-5 Regressionstest: cmd -> Bild -> Agent, ohne Fenster
class HauptprobeIT { }       // T-5: AK-18, AK-22 bis AK-31, AK-48, AK-50 (mit Bildschirm)
class FehlerfaelleIT { }     // T-6: AK-32 (mit Bildschirm)
class ErsatzpruefungenIT { } // T-6: AK-33 bis AK-36, AK-44 (mit Bildschirm)
class StatuszeileBreiteTest { } // T-6: AK-34, AK-44 bei 100 % ohne Fenster
class ErsteSchritteTest { }  // T-7: AK-16, AK-39, AK-40, AK-42 (Stichworte), AK-43, AK-45
class ErsteSchritteBeispielTest { } // T-7: AK-41, AK-42 (Beispiele)
```

**Oberfläche (`skillshield-ui/src/test/java/de/skillshield/ui/swing/`), T-2:** `Bildschirmfrist`
(`warteBis(BooleanSupplier, Duration, String schritt)`, scheitert nach Ablauf), `BildschirmfristTest` (Nachstellung
„Dialog wird nie sichtbar“: scheitert nach der Frist, nie bestanden), `BildschirmZeitgrenzeTest` (Quelltextsuche in
`ui` und `app`: jede Testklasse mit `assumeFalse(GraphicsEnvironment.isHeadless()` oder einem Szenario mit Fenster
trägt `@Timeout` an Klasse oder Methode), `BegriffDialogLeerenTest` (AK-2), `SwingDialogeFadenTest` (AK-3).

**Dokumente:** `docs/betrieb/beispiel-profil.txt` (T-4), `docs/betrieb/erste-schritte.md` (T-7),
`docs/features/einsatzreife/messung-t1.md` (T-1), `…/laeufe/` (Hauptsitzung), `…/pruefbericht.md` (T-7); Änderungen an
`README.md` (T-4, T-7), `docs/betrieb/profil-anleitung.md` (T-7), `docs/features/oberflaeche-mvp/sichtpruefung.md` (T-7);
`Plan.md` nur durch die Hauptsitzung (T-7).

## 3. Wiederverwendung

- `ZweiteJvm` (Muster für Prozessstart, Ausgaben in Dateien, Zeitgrenze, `spuren()`), `TresorProbe` (`darfLaufen`,
  `elternordnerIdentisch`, Modus `einrichten` als Kontrollschritt), `SpurenfreiheitIT` (Spurenvergleich).
- `TresorTestdaten` (Testpasswörter, aus dem vorhandenen Test-JAR des Tresors), `ProfilDatei.laden(Path)` (AK-13),
  `ProfilLeser`, `ProfilScanner`, `TextScanner.standard()`, `Pseudonymizer`, `Reidentifier` (Dokumenttests, Fundlisten).
- `TestdatenWaechterTest.verstoesse(...)` als Aufruf auf das Beispielprofil und die Erste-Schritte-Datei (der Wächter
  selbst bleibt unverändert, AK-13).
- Eingefrorene Fundlisten: `ServerReferenzTicketTest` (ohne Profil 9; Profil B 19), `BegriffeReferenzTicketTest`
  (ArvisPro gemerkt), `ProfilPruefstand.profilB()`.
- `Hinweistext`, `Bausteine`, feste Komponentennamen der Oberfläche; `TresorSchreibstelleTest` (Attrappe
  „Datenträger voll“) als Verweis für AK-37.

## 4. Neue Abhängigkeiten

**Keine** Bibliothek, **kein** Plugin. Genutzt werden nur JDK-Werkzeuge über `java.util.spi.ToolProvider` (`jlink`,
in T-1 zur Messung auch `jdeps`) und `java.util.jar`. Einzige pom-Änderung: eine weitere **Ausführung** des
vorhandenen Surefire-Plugins plus eine Systemeigenschaft (1.2), eingetragen von der Hauptsitzung.

## 5. Sicherheits- und Datenschutzaspekte

- **S-1 Paketinhalt:** Positivliste mit genau neun Namen; zusätzlich (AK-12) keine Datei `skillshield-profil.txt`, keine
  Datei mit Endung `.bin`, `.class`, `.java`, `.xml`, `.log`, keine Unterordner, `skillshield.jar` ohne Testklassen
  (vorhandener `StartbareJarIT`), keine Datei enthält eine Zeile des Referenz-Tickets (Zeilen ab 20 Zeichen) oder einen
  der Werte `t.krueger@kv-beispiel.example`, `Thomas Krüger`, `0391 123-4567`, `Sommer2026!`. Das Beispielprofil
  enthält nur erfundene Namen (Wächterregeln als Aufruf).
- **S-2 Startskript:** unverändert (Prüfsumme gegen `src/main/start/SkillShield.cmd`).
- **S-3 Probe-Agent:** nur Testcode; Abbruch in `premain` vor dem Produkt, wenn das Heim nicht stimmt; kein Netz, keine
  Ausgabe von Werten, Ergebnisdatei nur mit Schrittnamen; kein `Robot` für Tastatur; Laufzeitbild und `agent.jar` nur
  unter `skillshield-app/target/hauptprobe/`; nichts davon im Paket. security prüft vor dem ersten Bildschirmlauf.
- **S-4 Echter Benutzerbereich:** nie gelesen oder beschrieben (Kontrollschritt, Schnappschuss vorher/nachher). Tests
  schreiben nur unter `@TempDir` oder `target/`.
- **S-5 Zwischenablage:** Bildschirmläufe überschreiben die Windows-Zwischenablage mit erfundenem Text; das Programm
  leert sie beim Beenden (geprüft). Der Verlauf (Win+V) ist nicht leerbar (bekannte Grenze, Bericht).
- **S-6 Kein Klartext:** Szenario-Ausgaben, Ergebnisdateien, Surefire-Berichte und `docs/features/einsatzreife/laeufe/`
  enthalten keine Werte aus AK-26 (AK-31 prüft Standard- und Fehlerausgabe und alle neuen Dateien in UTF-8 und UTF-16).
  Testmeldungen nach Regel 6.1.
- **S-7 Dokumente:** Keine Aussage „geprüft von …“ ohne Beleg (AK-46); der Prüfbericht nennt bei jedem Punkt genau einen
  der drei Zustände aus AK-53.
- **S-8 `dependency-check`:** nicht ausgeführt (E-2); im Bericht „nicht geprüft: vom Berechtigungssystem gesperrt“.

## 6. Verbindliche Regeln für engineer und Prüfer

### 6.1 Arbeitsregeln

- Die Regeln aus Kap. 6.1 von `eigene-begriffe` gelten weiter (Edit/Write statt Ersetzungsbefehlen, **kein
  `mvn install`**, Zeilen höchstens 120 Zeichen, keine `\uXXXX`-Escapes in neuen Zeilen, Testmeldungen ohne Klartext:
  `assertTrue(a.equals(b), "<Fall-ID>")` statt `assertEquals` auf Texten mit Ticketwerten).
- Der engineer öffnet kein Fenster und fasst die Zwischenablage nicht an. Er führt Szenarien mit Fenster **nicht** aus;
  er baut sie so, dass sie ohne Bildschirm sauber „übersprungen“ melden, und alles, was ohne Fenster prüfbar ist (Bauen
  von Bild und Agent, Startkette ohne Fenster, Layout bei 100 %), läuft im normalen Build.
- Gezielte Läufe während der Arbeit, z. B. `mvn -pl skillshield-app -am verify -Dtest=<Klasse>
  -Dsurefire.failIfNoSpecifiedTests=false`. Am Ende jedes Tasks einmal `mvn clean verify` (etwa 38 Minuten; Kern
  etwa 31). Ein abgebrochener Build ist „nicht ausgeführt“, nicht grün.
- Keine pom ändern (macht die Hauptsitzung, 1.2). `Plan.md` nicht ändern.

### 6.2 Eingefroren

- **Immer (aus den Vorgängern):** alle Siegel, Korpora, Generatoren, Seeds, Referenzen und Kopien; `KernQuellenSiegelTest`
  ohne Nachtrag; die Wächter `QuelltextWaechterTest`, `TestdatenWaechterTest`, `LeseStellenTest`, die
  Enforcer-Positivliste.
- **Ab Abnahme T-1:** `ReferenzTicketStand`, `messung-t1.md`. Die Hauptsitzung setzt den Tag `er-t1-ausgang`. qa prüft in
  jedem Task mit `git diff er-t1-ausgang -- skillshield-core/src/main skillshield-io/src/main skillshield-vault/src/main
  skillshield-app/src/main` **leere Ausgabe** und dass Wächter, Korpora und Prüfstände unverändert sind.

### 6.3 Umstellregel für Bestandstests (AK-51)

Nur die in Kap. 8 genannten Tests werden geändert, und nur in der dort genannten Art. Jede Änderung trägt den Kommentar
`Umgestellt durch einsatzreife T-n: <alt> → <neu>` und steht einzeln im Bericht. **Schlägt ein anderer Bestandstest an,
ändert sich eine Fundliste, ein Siegel oder eine Meldung: anhalten und melden.** Kein Test wird gelockert, keine
Mindestzahl gesenkt, keine Zeitgrenze ohne den Mechanismus aus 1.5 verändert. Zeigt eine berichtigte Zusicherung
(AK-8 c) einen echten Fehler im Erkenner: **nicht** den Erkenner ändern (E-4), anhalten und melden.

## 7. Messplan: Vermutungen, Einfrieren, alt gegen neu

### 7.1 Vermutungen, die T-1 misst

| V | Vermutung | Messung |
|---|-----------|---------|
| V-1 | Das JDK 21 enthält `jmods`; `jlink` baut ein Bild in unter 60 s; `--add-options` mit `-Duser.home` und `-javaagent` wirkt; `SkillShield.cmd` aus `Test Ordner äöü` findet die `javaw` des Bilds und startet sie; der Agent sieht das richtige `user.home` | `StartketteIT` ohne Fenster (`-Djava.awt.headless=true` im Bild, Programm endet mit 2), Zeiten im Bericht |
| V-2 | Nötige Module: `java.base`, `java.desktop`, `java.logging`, `java.instrument`, evtl. `jdk.unsupported`, `java.datatransfer` | `jdeps --print-module-deps --ignore-missing-deps` auf `skillshield.jar` |
| V-3 | `SkillShield.cmd` ohne Java im Suchpfad endet mit Code 1, nennt „Java 21“ und den Befehl; `pause` hängt bei Eingabe aus leerer Datei nicht; in `System32` liegt keine `java.exe` | ein Lauf, Code, Text, Dauer |
| V-4 | Auf dem Rechner ist kein Java älter als 21 installiert (AK-17 „zu alt“ dann nicht automatisierbar) | Suche im PATH und in den üblichen Installationsordnern, nur lesen |
| V-5 | Symbolische Links sind ohne Sonderrecht nicht anlegbar (Entwicklermodus aus) | ein Versuch in `@TempDir`; Zahl der übersprungenen io-Tests (10) |
| V-6 | Längste Profilzeile passt bei 900 px nicht; welche Zeichen ein Profilname haben darf und welches das breiteste ist | `StatuszeileBreiteMessungTest` ohne Fenster, Breiten je Zustand |
| V-7 | Der Hinweis in Bereich 3 passt bei 900 px in zwei Zeilen | Messung wie V-6 |
| V-8 | Profil B auf dem Ticket ergibt die 19 Funde aus `ServerReferenzTicketTest` (7 + 2 + 10 Profil-Funde); ohne Profil 9; mit gemerktem `ArvisPro` die Liste aus `BegriffeReferenzTicketTest` | `ReferenzTicketStandTest` (friert die drei Listen ein) |
| V-9 | Welche Tests eine feste Zeitgrenze haben und wie nah sie ohne Last daran liegen | Inventar per Suche (`assertTimeoutPreemptively`, `Duration.of…`, `nanoTime`) und Laufzeiten aus `target/surefire-reports/*.xml` des Ausgangsbuilds |
| V-10 | 12 Zeilen über 120 Zeichen in `src/main` (1.6) | Bestätigung mit eigener Zählung |
| V-11 | Die drei neuen Methoden in `SwingDialoge` reagieren außerhalb des Ereignis-Threads wie `bestaetigt` (sie rufen ihre Anzeige direkt auf dem aufrufenden Faden; nur `fehler` verlagert) | Lesebefund, in T-2 als Test |
| V-12 | Mit Bildschirm laufen 6 Tests mit Fenster (5 gefunden: `BegriffDialogTest` 2, `TresorDialogTest` 2, `HauptFensterTest` 1); Ausgangsstand 8909 Tests, 16 übersprungen | Inventar je Modul aus dem Ausgangsbuild |

### 7.2 Einfrieren und Vergleich alt gegen neu (AK-48 bis AK-51)

- **Fundlisten (AK-48):** `ReferenzTicketStand` hält die drei Listen in T-1 fest, abgeleitet aus den eingefrorenen
  Tests der Vorgänger und gegen das heutige Produkt gemessen. Dieselben Listen erwartet der Agent im Fenster (T-5) und
  `ReferenzTicketStandTest` am Ende (T-7). Abweichung = FAIL, nur durch ausdrückliche Freigabe lösbar.
- **Fehlalarme (AK-49):** Die Negativkorpora sind bereits durch eingefrorene Tests mit festen Zahlen belegt; T-1
  schreibt die Zahlen je Korpus aus den Tests in `messung-t1.md`, T-7 dieselben nach dem Feature in den Bericht. Beweis
  der Gleichheit: Tests grün **und** `git diff er-t1-ausgang` auf Korpora, Prüfstände und Erkennerquellen leer.
- **Rückübersetzung (AK-50):** Roundtrip-Fuzz-Test und Referenz-Ticket-Roundtrip unverändert grün; dazu am Paket
  zeichengleich (AK-28).
- **Bestandstests (AK-51):** Zahl je Modul vor (T-1) und nach (T-7); jede Differenz erklärt (neue Tests, Umstellungen
  aus Kap. 8, keine Löschung).

### 7.3 Abnahme am Referenz-Ticket

Das Ticket ist die Testfassung aus `skillshield-core/src/test/resources/de/skillshield/core/geheimnis/`, beim Lesen auf
LF gebracht. Es kommt **nie** ins Paket; der Agent bekommt es als Ressource in `agent.jar`. Hauptprobe Kap. 9, T-5.

## 8. Bestandstests, die sich ändern

| Task | Test | Art der Änderung |
|------|------|------------------|
| T-2 | `HauptFensterTest`, `TresorDialogTest`, `BegriffDialogTest` (ui) und jeder weitere Test mit Fenster aus V-12 | `@Timeout(value = 60, threadMode = SEPARATE_THREAD)`; in `BegriffDialogTest` die Frist ab dem ersten sichtbaren Dialog über `Bildschirmfrist` |
| T-2 | `BegriffeDateiTest` (ui) | `KLARTEXTE`: jeder Suchtext ≥ 8 Zeichen (kurze Wörter durch die vollständige kanonische Zeile ersetzt, in der sie stehen, z. B. `anzeige = Server`), Importe statt voll qualifizierter Namen |
| T-2 | Tests mit der kopierten Prüfung „genau ein manueller Fund“ (Liste aus T-1 per Suche) | gemeinsame Hilfsmethode, Testzahl gleich |
| T-2 | `BegriffeReferenzTicketTest` (ui) | ungenutzter Import entfernt |
| T-2 | `TastaturTest` (ui) | `ALT_MASK` entfernt, `ALT_DOWN_MASK` bleibt; Verhalten gleich |
| T-3 | `PathRecognizerUnixTest` (Kern) | `LIMIT`-Prüfungen auf `Laufzeitvergleich`; Fundzahlen unverändert |
| T-3 | `BegriffeGrenzlastTest` (Kern) | V-9-Konstanten durch Referenzlauf; 2 s je Eingabe durch `Laufzeitvergleich`; Fundzahlen unverändert |
| T-3 | `KvFensterTest` (Kern) | Zusicherung Z. 262 gegen den aus der Kontextwortliste berechneten Wert; Gegenprobe |
| T-3 | `PathRecognizerRelativEigenschaftTest` (Kern) | ungenutzte Überladung von `kopf` entfernt |
| T-3 | weitere Zeittests nur nach V-9 (1.5) | wie oben |
| T-6 | `HauptPanelAufbauTest`, `ZugaenglichkeitTest`, ggf. `HtmlAbschaltungTest`, `KlartextFreiheitOberflaecheTest` (ui) | um genau den neuen Hinweis erweitert (Liste/Zahl +1) |
| T-6 | nur bei Befund V-6: `HauptPanelAufbauTest`, `HauptPanelProfilTest`, `HauptPanelTresorTest` | Statusleiste dreizeilig (Lage, nicht Inhalt) |

`FokusreihenfolgeTest` und `TastaturTest` (außer der Maske) müssen nach T-6 **unverändert** grün sein (AK-44).

## 9. Tasks

### T-1: Messen und Einfrieren (keine Produktänderung)

- **Dateien:** `skillshield-app/src/test/java/de/skillshield/app/paket/ReferenzTicketStand.java`,
  `ReferenzTicketStandTest.java`, `Probenumgebung.java` (Gerüst: Ordner, Schnappschuss), `Laufzeitbild.java`,
  `AgentJar.java`, `ProbeAgent.java` (nur Szenario `START_OHNE_FENSTER`: Heim prüfen, Ergebnis schreiben),
  `StartketteIT.java`, `StatuszeileBreiteMessungTest.java`; `docs/features/einsatzreife/messung-t1.md`.
- **Inhalt:** Ausgangsbuild (`mvn clean verify`) mit Zahlen je Modul und Liste der übersprungenen Tests; V-1 bis V-12;
  Liste der Tests mit kopierter Prüfung „genau ein manueller Fund“ und voll qualifizierten Namen (für T-2); Zahlen der
  Negativkorpora je Korpus; Laufzeiten der Zeittests.
- **AK:** AK-19, AK-20 (Machbarkeit, ohne Fenster), AK-38 (Messung), AK-48, AK-49, AK-51 (Ausgangswerte).
- **Tests:** `ReferenzTicketStandTest` (drei Listen feldgleich zum Produkt, ohne Fenster), `StartketteIT` (Code 2, Agent
  geladen, `user.home` = Heim, echter Bereich unverändert, kein Tresor angelegt).
- **Prüfhinweise:** security: Agent und Bild; reviewer: Listen stimmen mit den Vorgänger-Tests überein. Nach Abnahme Tag
  `er-t1-ausgang`. **Fällt V-1 negativ aus: Rückfall aus 1.3 gilt, Hauptsitzung trägt das als Nachtrag ein.**

### T-2: Mängel in Oberfläche und App (AK-1 bis AK-4, AK-6 bis AK-8 a/b)

- **Dateien:** Produkt: `Sitzung.java`, `BegriffDialog.java`, `SwingDialoge.java` (2.1). Tests: `ZeilenlaengeTest`
  (app), `Bildschirmfrist`, `BildschirmfristTest`, `BildschirmZeitgrenzeTest`, `BegriffDialogLeerenTest`,
  `SwingDialogeFadenTest` (ui); Umstellungen aus Kap. 8 (T-2).
- **AK:** AK-1, AK-2, AK-3, AK-4, AK-6, AK-7, AK-8 (a, b); AK-9 (die beiden Punkte bleiben unangetastet).
- **Tests:** AK-1 nach 1.6; AK-2: Anzeigeschritt wirft, Formular bzw. Liste sind danach geleert (für Merken und
  Verwalten); AK-3: je Methode Aufruf aus dem Test-Faden mit Attrappen-Anzeigen, Vergleich mit `bestaetigt`
  (gleiche Reaktion: Anzeige auf dem aufrufenden Faden, Ergebnis durchgereicht, Ausnahme weitergegeben); AK-4:
  `BildschirmfristTest` (Frist 2 s, scheitert zwischen 2 und 60 s, nie bestanden), `BildschirmZeitgrenzeTest`
  (Selbsttest: Klasse ohne `@Timeout` schlägt an); AK-6: jeder Suchtext ≥ 8 Zeichen (Selbsttest); AK-7: Testzahl vorher
  = nachher.
- **Bildschirm:** empfohlen **ein gezielter Lauf** der Fenster-Tests der Oberfläche (etwa 5 Minuten):
  `mvn -B verify -Dui.headless=false -pl skillshield-ui -am -Dtest=HauptFensterTest,TresorDialogTest,BegriffDialogTest
  -Dsurefire.failIfNoSpecifiedTests=false`. Ohne ihn gilt die geänderte Zeitgrenze erst im Endlauf als geprüft.

### T-3: Zeitprüfungen im Kern (AK-5, AK-8 c/d)

- **Dateien:** `Laufzeitvergleich`, `Lastgenerator`, `LaufzeitvergleichTest`, `LaufzeitUnterLastTest` (Kern-Tests);
  Umstellungen aus Kap. 8 (T-3).
- **AK:** AK-5, AK-8 (c, d).
- **Tests:** Gegenproben (quadratisch scheitert, linear ×3 scheitert, unverändert besteht); Nachweis unter Last dreimal;
  alle Fundzahlen der umgestellten Tests unverändert; `KvFensterTest`-Gegenprobe (veränderte Wortliste lässt die
  berichtigte Zusicherung scheitern).
- **Prüfhinweise:** reviewer: Aussage nicht abgeschwächt (Grenzen, Faktoren, K mit Messung belegt); qa: Testzahl im
  Kern = vorher + neue Tests.

### T-4: Auslieferungsordner (AK-10 bis AK-15, AK-17; AK-13 ohne Fenster; AK-47 für die vorhandenen Anleitungen)

- **Voraussetzung:** Die Hauptsitzung trägt die pom-Änderung aus 1.2 ein.
- **Dateien:** `PaketBauSchritt`, `PaketInhaltIT`, `StartskriptOhneJavaIT`, `PomPluginlisteTest` (app);
  `docs/betrieb/beispiel-profil.txt` (Regeln wie Profil B, vorne Kommentarzeilen: kopieren, in
  `skillshield-profil.txt` umbenennen, neben `skillshield.jar` legen, alle Namen erfunden, an die eigene Organisation
  anpassen); `README.md` (Abschnitt „Auslieferung“: Befehl, Ordner, Inhalt, nur aus geprüftem Build).
- **AK:** AK-10, AK-11, AK-12, AK-13 (Datei, Prüfung, Fundliste ohne Fenster), AK-14, AK-15, AK-17 (ohne „zu alt“,
  falls V-4 kein altes Java findet), AK-47 (drei vorhandene Anleitungen, Beispielprofil).
- **Tests:** Positivliste exakt (8 Dateien bis T-7); AK-12 nach S-1; AK-13: Beispielprofil unter festem Namen in einen
  Probeordner, `ProfilDatei.laden` ohne Fehler, Fundliste am Ticket = `ReferenzTicketStand.BEISPIELPROFIL`, erste Zeilen
  sind Kommentare mit „umbenennen“ und „erfunden“, Wächterregeln ohne Verstoß; AK-14: Prüfsumme neu berechnet = Zeile in
  `Stand.txt`, Kleinbuchstaben, Datum ISO; AK-17: Code 1, Text enthält „Java 21“ und
  `winget install EclipseAdoptium.Temurin.21.JRE`, kein „Exception“, kein „Error:“, Ende in unter 30 s; AK-47: byte-gleich.
- **Prüfhinweise:** security: Paketinhalt, Bauschritt löscht nur `target/SkillShield`; qa: `git diff` der poms zeigt
  nur 1.2.

### T-5: Steuerung der zweiten JVM und Hauptprobe am Paket (AK-18 bis AK-31, AK-48/AK-50 am Paket, AK-26/AK-27)

- **Dateien:** `Probenumgebung` (vollständig), `Probestart`, `Szenario`, `ProbeAgent` (Szenarien unten), `Bedienung`,
  `HauptprobeIT` (app, Testcode).
- **Szenarien (je ein Prozess, Probeordner `Test Ordner äöü`, Frist je Schritt 30 s, je Szenario 5 min):**

| Szenario | Start | Inhalt | AK |
|----------|-------|--------|----|
| `HAUPTWEG` | über `SkillShield.cmd` mit Bild | Titel genau „SkillShield“, Fokus im Eingabefeld (`getMostRecentFocusOwner`); Startdialog zeigt „Tresor einrichten“ und „Ohne Tresor fortfahren“, Wahl „Ohne Tresor fortfahren“; Ticket einfügen (zeichengleich); Scan: Fundliste = `OHNE_PROFIL`, Statuszeile „Kein Profil geladen“ und Tresorzustand; Ab-/Anwählen ändert genau den einen Wert, „Alle anwählen“, Sicherheit als Wort; Name und Rufnummer von Hand (Typ „Manuell“, auch zweites Vorkommen in Testtext); Markierung nach Textänderung abgelehnt mit Meldung; Fachbegriffe stehen; „Für KI kopieren“: Zwischenablage = Text für die KI, nur Textarten; als Antwort einfügen, zurückübersetzen = Ticket zeichengleich; Antwort mit `[[HOST_99]]` in „Nicht zurückübersetzt“; „Tresor …“: einrichten mit 11 Zeichen abgelehnt (Meldung), mit 12 angenommen; `ArvisPro` merken (Art „Programm“, Fundliste unverändert); neuer Scan: `[[PROGRAMM_n]]` im Satz, im Pfad Teil des Pfad-Funds, Liste = `MIT_ARVISPRO`; übrige Handarbeit nach `HANDARBEIT_OHNE_PROFIL`; Text für die KI enthält keinen Wert aus AK-26; Beenden „Ja“ | 18, 22–28, 29 (1)–(4), 30 (Teil 1), 26 a, 27 a, 48 |
| `NEUSTART` | direkt | Tresordatei im Heim (AK-19), Inhalt ohne Werte aus AK-26 und ohne Begriff (UTF-8, UTF-16); falsches Passwort: Meldung, Datei byte-gleich, bedienbar; richtiges: „Tresor entsperrt“; Scan liefert PROGRAMM wieder; „Eigene Begriffe …“ → Entfernen, Rückfrage mit Vorgabe „Abbrechen“, dann „Entfernen“; nächster Scan ohne PROGRAMM; Kopieren, Beenden „Ja“: Zwischenablage leer, **Rückgabewert 0** | 29 (3)–(6), 30 |
| `OHNE_TRESOR_KNOPF`, `OHNE_TRESOR_ESC` | direkt | „Ohne Tresor fortfahren“ per Knopf bzw. Esc; Scan, Meldung enthält „Scan ohne eigene Begriffe“; Datei byte-gleich | 29 (7) |
| `BEISPIELPROFIL` | direkt, `Beispiel-Profil.txt` als `skillshield-profil.txt` in der Probekopie | Fundliste = `BEISPIELPROFIL`; Handarbeit nur `HANDARBEIT_MIT_PROFIL` (Name, Rufnummer, `KVBSP\tkrueger`); kein Wert aus AK-26 im Text für die KI; Fachbegriffe stehen; Roundtrip zeichengleich | 26 b, 27 b, 13, 48, 50 |

- **Nach allen Szenarien (AK-31):** Standard- und Fehlerausgabe aller direkten Starts, jede neue Datei in Probeordner und
  Temp: keine Werte aus AK-26 (UTF-8 und UTF-16); neu entstanden ist nur `heim\AppData\Local\SkillShield\` mit
  `skillshield-tresor.bin`, keine Zwischendatei, kein `hs_err*`; Paketdateien in der Probekopie byte-gleich; echter
  Bereich unverändert (AK-19).
- **AK:** AK-13 (im Fenster), AK-18 bis AK-31, AK-48, AK-50.
- **Tests:** `HauptprobeIT` (ohne Bildschirm übersprungen, AK-21); `StartketteIT` bleibt grün; Selbsttests von
  `optionenAusStartskript` und des Abbruchs in `premain` (falsches Heim → Code 3, ohne Fenster prüfbar).
- **Bildschirm:** 1 bis 3 gezielte Läufe: `-Dtest=PaketBauSchritt,HauptprobeIT,StartketteIT`.
- **Prüfhinweise:** security bestätigt AK-20 ausdrücklich und prüft den Agenten **vor** dem ersten Bildschirmlauf.

### T-6: Fehlerfälle, Ersatzprüfungen, Hinweis im Programm (AK-32 bis AK-38, AK-44)

- **Dateien:** Produkt: `KiTextBereich`, `Texte`, ggf. `HauptPanel` (2.1). Tests: `FehlerfaelleIT`,
  `ErsatzpruefungenIT`, `StatuszeileBreiteTest` (app), Szenarien `FEHLER_EINGABEN`, `PROFIL_FEHLER`,
  `TRESOR_BESCHAEDIGT`, `TRESOR_FEHLT`, `ERSATZ`, `ERSATZ_SKALIERT` (×2: 1.25 und 1.5); Umstellungen aus Kap. 8 (T-6).
- **Fehlerfälle (AK-32):** (a) leer, (b) nur Leerraum: Hinweis, keine Zuordnung; (c) 1 000 001 Zeichen: Meldung,
  danach ein kleiner Scan gelingt; (d) `Guten Tag, das Wetter ist schön.`: Leer-Hinweis mit „heißt nicht“; (e) Beenden
  „Abbrechen“: Fenster, Zuordnung, Zwischenablage gleich; (f) Zurücksetzen „Abbrechen“ und Esc: nichts gelöscht;
  (g) Profil mit erfundenem Tippfehler: Scan gesperrt, „Profilfehler …“ nennt Zeilennummer und Fehlerart, nicht den
  Zeileninhalt, „Ohne Profil fortfahren“ erlaubt den Scan mit Hinweis; (h) Tresordatei auf die Hälfte gekürzt (aus
  `NEUSTART`): Meldung „nicht lesbar“, Datei byte-gleich, Programm läuft ohne Tresor; (i) Tresordatei im laufenden
  Programm gelöscht (vom Agenten), dann „Begriff merken“: Stelle geschützt, Meldung mit „Nichts gemerkt.“, keine Datei
  entsteht; (j) gesperrte Zwischenablage: **nicht geprüft** (Java kann die Sperre eines anderen Programms nicht
  herstellen; die Logik ist mit Attrappe getestet), im Bericht. Jede Meldung: keine Werte aus AK-26, Fenster bedienbar.
- **Ersatzprüfungen:** AK-33 nach A-2 (1.7); AK-34 nach 1.7 (100 % ohne Fenster, 125/150 % im Bildschirmlauf); AK-35,
  AK-36 nach 1.7; AK-37 **nicht geprüft: nur mit Attrappe** (`TresorSchreibstelleTest`, Fall „Datentraeger voll“): ein
  echtes volles Ziel braucht ein virtuelles Laufwerk oder ein Kontingent, beides nur mit Administratorrechten; AK-38
  nach V-5 (bei ausgeschaltetem Entwicklermodus „nicht geprüft (10 Tests)“).
- **AK:** AK-32 bis AK-38, AK-44.
- **Tests:** wie oben; `FokusreihenfolgeTest` und `TastaturTest` unverändert grün (AK-44).
- **Bildschirm:** 1 bis 3 gezielte Läufe: `-Dtest=PaketBauSchritt,FehlerfaelleIT,ErsatzpruefungenIT`.

### T-7: Anleitung, Dokumente, Bericht, voller Bildschirmlauf (AK-9, AK-16, AK-21, AK-39 bis AK-43, AK-45 bis AK-55)

- **Dateien:** `docs/betrieb/erste-schritte.md` (neu); `PaketBauSchritt` und `PaketInhaltIT` um `Erste-Schritte.txt`
  (9 Dateien); `ErsteSchritteTest`, `ErsteSchritteBeispielTest` (app); `README.md` („Was heute erkannt wird / noch nicht
  erkannt wird“ nach heutigem Stand, „legt keine Dateien an“ → einzige Schreibstelle Tresordatei);
  `docs/betrieb/profil-anleitung.md` (Abschnitt 12); `docs/features/oberflaeche-mvp/sichtpruefung.md` (Kopfvermerk
  „ersetzt durch den Prüfbericht von einsatzreife; offene Punkte dort“, S-14 nennt die Tresordatei als einzige erlaubte
  Spur); `docs/features/einsatzreife/pruefbericht.md`.
- **Hauptsitzung in T-7:** `Plan.md`, Nachtrag „Stand der Umsetzung“: Tresor, Profile, eigene Begriffe umgesetzt
  (AK-46 b), vor dem Prüferlauf. Nach reviewer + security: **voller Bildschirmlauf** `mvn -B clean verify
  -Dui.headless=false` mit Ja des Nutzers; Zahlen je Modul (ausgeführt, übersprungen) trägt sie in den Bericht ein.
- **Prüfbericht (AK-53, AK-54, AK-9, AK-55):** Tabelle mit den Mängelpunkten 1 bis 7 und jedem „nicht geprüft“ dieses
  Plans (Kap. 12) mit genau einem Zustand; S-1 bis S-18 je einem Zustand (automatisiert mit Testname: S-1, S-3, S-8,
  S-10, S-14, S-15, S-16, S-18 soweit abgedeckt; nicht geprüft: S-9, S-12, S-13, S-17, Aussehen und Lesbarkeit);
  AK-9 mit Begründung; AK-55 „nicht geprüft: vom Berechtigungssystem gesperrt“; Handarbeit aus AK-26 (a);
  G-Listen-Abgleich (AK-42: jede für Anwender relevante Grenze in der Anleitung oder „nur Administratoren“ mit Grund);
  Bestandstest-Umstellungen; Zahlen vorher/nachher (AK-49, AK-51); Liste der lastempfindlichen, nicht umgestellten
  Zeittests.
- **AK:** AK-9, AK-11 (vollständig), AK-16, AK-21, AK-39 bis AK-43, AK-45, AK-46, AK-47 (vollständig), AK-48 bis AK-55.
- **Tests:** `ErsteSchritteTest` (Überschriften in Reihenfolge, ≤ 900 Wörter, Fachwortliste aus AK-40 erweiterbar,
  Satzlängen Ø ≤ 20 und max ≤ 35, Abkürzungen KI, KV, IP, URL, UNC beim ersten Auftreten erklärt, Stichworte AK-16,
  AK-42 (1)–(9), Prüfliste ≤ 8 Fragen mit Stichworten aus AK-43, Meldungen gegen `Texte`), `ErsteSchritteBeispielTest`
  (jedes Beispiel zeichengleich; Gegenprobe: ein falsches Beispiel lässt den Test scheitern).

### Zuordnung AK → Task

| AK | Task | AK | Task | AK | Task |
|----|------|----|------|----|------|
| 1 | T-2 | 20 | T-1, T-5 | 39 | T-7 |
| 2 | T-2 | 21 | T-5, T-7 | 40 | T-7 |
| 3 | T-2 | 22 | T-5 | 41 | T-7 |
| 4 | T-2 | 23 | T-5 | 42 | T-7 |
| 5 | T-3 | 24 | T-5 | 43 | T-7 |
| 6 | T-2 | 25 | T-5 | 44 | T-6 |
| 7 | T-2 | 26 | T-5 | 45 | T-7 |
| 8 | T-2 (a, b), T-3 (c, d) | 27 | T-5 | 46 | T-7 (b: Hauptsitzung) |
| 9 | T-2, T-7 | 28 | T-5 | 47 | T-4, T-7 |
| 10 | T-4 | 29 | T-5 | 48 | T-1, T-5, T-7 |
| 11 | T-4, T-7 | 30 | T-5 | 49 | T-1, T-7 |
| 12 | T-4 | 31 | T-5 | 50 | T-5, T-7 |
| 13 | T-4, T-5 | 32 | T-6 | 51 | T-1 bis T-7 |
| 14 | T-4 | 33 | T-6 | 52 | T-1 bis T-7 |
| 15 | T-4 | 34 | T-6 | 53 | T-7 |
| 16 | T-7 | 35 | T-6 | 54 | T-7 |
| 17 | T-4 | 36 | T-6 | 55 | T-7 |
| 18 | T-5 | 37 | T-6, T-7 | | |
| 19 | T-1, T-5 | 38 | T-1, T-6, T-7 | | |

## 10. Antworten auf die offenen Fragen an den architect

- **OF-5 (Steuerung, Umlenkung):** 1.3. Kein Produktweg; Probe-Agent aus Testcode, `-Duser.home` direkt bzw. fest im
  `jlink`-Bild für den Start über das unveränderte Skript; Abbruch im Agenten vor dem Produkt; Kontrollschritt mit
  `TresorProbe`. Das Startskript wird nicht geändert.
- **OF-6 (Ordner ohne Plugin):** 1.2. Ja, mit einer weiteren Surefire-Ausführung und einem Java-Bauschritt im Testcode;
  keine Frage an den Nutzer nötig (kein neues Plugin). ZIP nicht vorgesehen.
- **OF-7 (Zeilen über 120):** gemessen, 1.6: 12 in `src/main` (11 in Erkennerdateien, 1 in `Sitzung.java`), 124 in
  Tests. Maßstab: Java unter `src/main`. Lösung A-1.
- **OF-8 (Datenträger voll, symbolische Links):** Ein echtes volles Ziel braucht ein virtuelles Laufwerk (`diskpart`,
  VHD), ein Kontingent oder ein RAM-Laufwerk, alles nur mit Administratorrechten; ein USB-Stick wäre Handarbeit. →
  „nicht geprüft: nur mit Attrappe“. Symbolische Links: Eine Verzeichnisverknüpfung (`mklink /J`, ohne Sonderrecht,
  schon in Tests genutzt) ist eine andere Art Verweis und ersetzt die 10 Tests nicht. Der Entwicklermodus von Windows
  genügt vermutlich (Java legt Links dann ohne Sonderrecht an), sein Einschalten braucht aber Administratorrechte. T-1
  misst, ob er an ist; sonst „nicht geprüft (10 Tests)“.
- **OF-9 (Zustände der Statusleiste):** 1.7, Tabelle.
- **OF-10 (60 Sekunden):** Tragfähig für die einzelnen Fenster-Tests (sie brauchen ohne Last unter 2 s, unter starker
  Last erfahrungsgemäß unter 15 s). Wichtig ist `threadMode = SEPARATE_THREAD`: Hängt der Ereignis-Thread in einem
  modalen Dialog, reagiert der Test-Faden womöglich nicht auf eine Unterbrechung; der getrennte Faden lässt den Test
  trotzdem nach 60 s scheitern. Die Szenario-Klassen am Paket haben je Schritt 30 s und je Szenario 5 Minuten, je
  Testmethode höchstens 15 Minuten.

## 11. Abweichungen von der Anforderung, Präzisierungen, Gegenvorschläge

- **A-1 (AK-1):** „meldet 0“ gilt außerhalb einer eingefrorenen Ausnahmeliste der 11 Zeilen in vier Erkennerdateien.
  Grund: AK-49 und E-4 verbieten Änderungen am Erkenner-Quelltext; drei der Dateien stehen im Kern-Siegel. Die Liste
  darf nur kleiner werden; der Bericht nennt sie.
- **A-2 (AK-33):** geprüft wird „Rückfrage vor dem Dialog, sichtbar, im Bildschirm, Dialog bleibt dahinter“, nicht
  „überdeckt die Liste nicht“ (1.7). Grund: Ein Dialog mittig über einem kleinen Dialog überdeckt dessen Liste immer;
  „über der Liste“ meinte in der Sichtprüfung die Lage vor dem Fenster.
- **A-3 (AK-21):** Den Lauf mit Bildschirm führt die **Hauptsitzung** aus (qa und engineer dürfen kein Fenster öffnen);
  qa wertet die abgelegten Berichte. Ablauf 1.4.
- **A-4 (AK-22, AK-29 (4)):** Über `SkillShield.cmd` gestartet, ist der Rückgabewert der `javaw` für keinen Prozess
  sichtbar (`start` löst sie ab); geprüft wird dort das Prozessende. Der Rückgabewert 0 wird im direkten Start
  `NEUSTART` belegt, nach Scan, Kopieren und Beenden „Ja“.
- **A-5 (AK-17):** „Java zu alt“ ist nur automatisierbar, wenn auf dem Rechner ein Java vor 21 installiert ist (V-4);
  sonst „nicht geprüft“, der Text dazu ist durch die vorhandene Textprüfung des Skripts belegt.
- **A-6 (AK-32 j, AK-37, AK-38):** nicht geprüft mit Grund (T-6), erlaubt laut Anforderung.
- **P-1 (AK-45):** „Eingabe zu lang“ wird als wörtlicher Programmtext zitiert (1.8).
- **P-2 (AK-42 (4)):** Das Beispiel verwendet ein anderes erfundenes Passwort als `Sommer2026!` (strengere AK-12-Prüfung).
- **P-3 (AK-14):** „Datum des Stands“ = Datum des Baus.
- **P-4 (AK-11):** Anleitungen im Paket mit Endung `.txt`, Inhalt byte-gleich zur `.md`-Quelle.
- **P-5 (AK-5):** Neben Wachstum und Referenzlauf bleibt eine 60-s-Grenze je Einzellauf nur gegen Hängen.
- **P-6 (AK-26 a):** Was ohne Profil nicht erkannt wird, markiert der Agent von Hand bzw. merkt `ArvisPro`; die Liste
  `HANDARBEIT_OHNE_PROFIL` (Name, Rufnummer, `KVBSP\tkrueger`, Rolle, zwei Gruppen, `svc_abr_export`, `SRV-APP07`,
  `dbsrv-ora01`, `ABR_STAGE`, `T_EXPORT_QUEUE`; `ArvisPro` gemerkt) wird in T-1 gegen die Fundliste bestätigt.

Für zu teuer oder riskant halte ich kein Kriterium, mit diesen Präzisierungen. Am riskantesten sind AK-5 (Zeitverhalten)
und AK-35 (Fokus braucht ein aktives Fenster); für beide gibt es einen ehrlichen Ausweg ohne Abschwächung.

## 12. Erwartete „nicht geprüft“-Punkte (für den Bericht)

AK-18 Netzfreigabe; AK-17 „zu alt“ (falls V-4); AK-32 (j); AK-35 Deutlichkeit für Menschen (und der Bildvergleich, falls
das Fenster nicht aktiv wird); AK-36 Anzeige der Unterstriche erst nach Alt; AK-37; AK-38 (falls V-5); AK-40
Verständlichkeit; AK-55; S-9, S-12, S-13, S-17, Aussehen und Lesbarkeit; Rückfall aus 1.3, falls V-1 scheitert.

## 13. Aufwand: Builds und Bildschirmläufe

| Task | volle Builds ohne Bildschirm (engineer + qa) | Bildschirmläufe |
|------|----------------------------------------------|-----------------|
| T-1 | 2 | – |
| T-2 | 1 bis 2 | 1 gezielt (etwa 5 min), empfohlen |
| T-3 | 2 (Kern-lastig) | – |
| T-4 | 1 bis 2 | – |
| T-5 | 1 bis 2 | 1 bis 3 gezielt (je etwa 8 bis 12 min) |
| T-6 | 1 bis 2 | 1 bis 3 gezielt (je etwa 8 bis 12 min) |
| T-7 | 1 bis 2 | 1 voll (etwa 45 min) |

Summe: etwa **9 bis 13 volle Builds** (je etwa 38 Minuten, also 6 bis 8 Stunden Rechenzeit) und **1 voller plus 3 bis
7 gezielte Bildschirmläufe**. Jeder zusätzliche Engineer-Durchlauf kostet etwa einen weiteren vollen Build, in T-5 und
T-6 zusätzlich einen gezielten Bildschirmlauf.

## 14. Risiken

- **R-1 `jlink`/`jmods` fehlen oder `--add-options` wirkt nicht** (V-1): Rückfall 1.3; in T-1 entschieden.
- **R-2 Fenster wird nicht aktiv** (Windows verhindert Fokusübernahme): Fokusprüfungen über
  `getMostRecentFocusOwner`; Bildvergleich AK-35 sonst „nicht geprüft“.
- **R-3 Szenarien werden blind gebaut** (engineer ohne Bildschirm): mehr Durchläufe in T-5/T-6; Gegenmittel: alles
  ohne Fenster Prüfbare läuft im normalen Build, Schrittnamen in der Ergebnisdatei machen Fehlschläge genau
  lokalisierbar.
- **R-4 Zeitprüfungen** (AK-5): Faktoren aus Messung; scheitert der Lastnachweis, wird nicht gelockert, sondern gemeldet.
- **R-5 Statusleiste zu schmal** (V-6): dreizeilige Statusleiste in T-6, Umstellung benannter Tests.
- **R-6 Nutzer bedient den Rechner während eines Bildschirmlaufs** oder ein anderes Programm greift auf die
  Zwischenablage zu: Lauf scheitert mit Schrittname, wird wiederholt; kein Tastendruck geht an fremde Fenster.
- **R-7 Virenscanner oder SmartScreen** verzögern den ersten Start der `javaw` aus dem Bild: großzügige Frist beim Start
  (60 s), danach je Schritt 30 s.
- **R-8 Berichtigte Zusicherung in `KvFensterTest` scheitert echt:** anhalten, Nutzer entscheidet (kein Erkenner-Eingriff).
- **R-9 900 Wörter sind knapp** für alle Pflichtteile: Einsatzgrenzen als kurze Liste, Details per Verweis auf die
  langen Anleitungen im Paket.

## 15. Abweichungen von Plan.md

- **Kap. 4 und 14 (jpackage, App-Image, v1.0 Paket):** kein Installationspaket und keine eigene Laufzeit (E-1); das
  Paket ist ein Ordner mit JAR und Startskript, Java 21 ist Voraussetzung.
- **Kap. 12 (Code-Signing, SBOM):** nicht Teil dieses Features (Abgrenzung der Anforderung).
- **Nachtrag 24.11.2026 „Stand der Umsetzung“:** wird von der Hauptsitzung berichtigt (AK-46 b).
- Modulrichtung (Kap. 5) unverändert, keine neue Abhängigkeit, kein Netzwerk-Code, keine neue Schreibstelle.

## 16. Zur Freigabe durch den Nutzer

Wirklich zu entscheiden sind nur zwei Punkte; alles andere ist entschieden und wird mit der Freigabe bestätigt.

1. **Sammel-Ja für die gezielten Bildschirmläufe** in T-2, T-5 und T-6 (je etwa 5 bis 12 Minuten, zusammen höchstens
   sieben; Fenster erscheinen auf Ihrem Bildschirm, die Zwischenablage wird überschrieben, Rechner währenddessen nicht
   bedienen). Der volle Lauf am Ende (etwa 45 Minuten) wird gesondert gefragt.
   **Empfehlung: ja.** Ohne Sammel-Ja fragt die Hauptsitzung vor jedem einzelnen Lauf.
2. **Eine Ergänzung in `skillshield-app/pom.xml`** (eine weitere Ausführung des vorhandenen Surefire-Plugins, die den
   Auslieferungsordner baut, und eine Systemeigenschaft; kein neues Plugin, keine Bibliothek), eingetragen von der
   Hauptsitzung vor T-4. **Empfehlung: ja.**

Zur Kenntnis (entschieden): Steuerung über einen Java-Agenten im Testcode und ein mit `jlink` gebautes Wegwerf-Java für
den Start über das Skript (1.3); Ausnahmeliste der 11 Erkennerzeilen (A-1); Auslegung von AK-33 (A-2); Bildschirmläufe
durch die Hauptsitzung (A-3); „nicht geprüft“ für Datenträger voll, gesperrte Zwischenablage und, ohne Entwicklermodus,
die 10 Tests zu symbolischen Links. Den Entwicklermodus einzuschalten braucht Administratorrechte und ist nicht nötig.

## Nachtrag der Hauptsitzung: Freigabe (06.12.2026)

Der Nutzer hat Anforderung und Plan am 06.12.2026 freigegeben („go“). Damit gelten als entschieden:

1. Sammel-Ja für höchstens 7 gezielte Bildschirmläufe (je 5 bis 12 Minuten) in T-2, T-5 und T-6; die Hauptsitzung
   kündigt jeden Lauf vorher an. Der volle Bildschirmlauf am Ende wird gesondert gefragt.
2. Die Ergänzung in `skillshield-app/pom.xml` (weitere Ausführung des vorhandenen Surefire-Plugins plus eine
   Systemeigenschaft); kein neues Plugin, keine neue Bibliothek. Die Hauptsitzung trägt sie vor T-4 ein.
3. E-1 Java 21 wird vorausgesetzt. E-2 `dependency-check` bleibt gesperrt, im Bericht „nicht geprüft“. E-3 erst
   Pilot, danach Telefonnummern und Personennamen. E-4 die Oracle-Passwortlücke wird ein eigenes Feature danach.

## Nachtrag der Hauptsitzung zu T-2 (06.12.2026)

1. **Ausdrücklich bestätigte Änderungen an T-1-Dateien in T-2.** Die Hauptsitzung hat dem engineer für T-2 kleine
   Korrekturen aus der Abnahme von T-1 aufgetragen; sie sind keine Abweichung von 6.2/6.3:
   - `ProbenumgebungTest`: `cmd.exe` mit vollem Pfad aus `SystemRoot` und `/d` (Fund von security, niedrig).
   - `StartketteIT`: ein veralteter Kommentar (der Agent prüft bei `java -version` das Heim, schreibt aber nichts).
   - `Laufzeitbild` (Javadoc) und `messung-t1.md` (nur Kap. 3 Punkt 2 und V-2): zwei Textstellen berichtigt. Die
     Aussage „`java.logging` kommt über `java.prefs` ohnehin mit“ war falsch und ist gestrichen. Messwerte,
     Fundlisten und `ReferenzTicketStand` sind unverändert und bleiben eingefroren.
   Die geänderten Stellen tragen den Marker „Umgestellt durch einsatzreife T-2“.
2. **Angenommene Abweichungen in T-2:** eigenes paketinternes Interface `Anzeigeschritt` in `BegriffDialog` statt
   `Consumer<JDialog>` (ohne Bildschirm wirft schon `new JDialog` eine `HeadlessException`); zusätzlich zu
   `BegriffeDateiTest` wurden `SitzungBegriffeTest` und `BegriffeTestAufbau` umgestellt (dort stehen vier der sechs
   Kopien der Prüfung).

## Nachtrag der Hauptsitzung zu T-3 (06.12.2026)

Der reviewer hat in Durchlauf 1 von T-3 drei Abweichungen von Kap. 1.5 gemeldet. Die Hauptsitzung
entscheidet dazu:

1. **1 Aufwärmlauf und 3 Paare statt 2 und 5** an den Aufrufstellen in `PathRecognizerUnixTest`,
   `BegriffeGrenzlastTest` und `LaufzeitUnterLastTest`: **angenommen.** Grund: Die Laufzeit des Kerns steigt
   sonst weiter (schon jetzt etwa 5 Minuten mehr je Build). Die Standardwerte der Hilfe bleiben 2 und 5.
2. **`gegenKalibrierung` gilt als bestanden, wenn einer von 3 Versuchen in der Grenze liegt**, und nimmt als
   Referenz den größeren Wert der Kalibrierung vor und nach dem Versuch: **angenommen.** Grund: Der Anlass
   von T-3 war ein Fehlalarm unter Last. Eine echte Verlangsamung trifft jeden Versuch; nur Lastspitzen
   gehen durch. Die Gegenproben (4-fach langsamer scheitert, quadratischer Schritt scheitert) bleiben
   Pflicht.
3. **Bekannte Grenze der neuen Prüfung** (für den Bericht in T-7): Die Faktoren sind 2 × Median der
   Messung. Eine gleichmäßige Verlangsamung fällt daher erst ab etwa Faktor 2 sicher auf (beim Scanner
   später, gemessene Spanne bis 51,7 bei K = 63,8). Bei Pseudonymisierung und Rückübersetzung bestimmt der
   Zuschlag von 50 ms die Grenze. Entartetes Wachstum (quadratisch) wird dagegen strenger geprüft als
   vorher. Das wird so hingenommen: Die alte feste Grenze lag bei 94 % der Messung und schlug ohne
   Verschlechterung an.
4. **Ergänzung nach Durchlauf 2:** Die Gegenprobe in `PathRecognizerUnixTest` nimmt jetzt einen 8-fach
   statt 4-fach langsameren Erkenner. Grund laut engineer: In einer frischen JVM (gezielter Lauf einer
   Klasse) sind die Verhältnisse etwa halb so groß wie im vollen Modullauf; dort schlug die 4-fach-Probe
   nicht an. Punkt 2 gilt damit in der Fassung „8-fach langsamer scheitert, quadratischer Schritt
   scheitert“. Für den Bericht in T-7: Die Schwellen aus Punkt 3 gelten für den vollen Build
   (`mvn verify`); in einem Einzellauf ist die Prüfung etwa halb so empfindlich. **Angenommen**, weil der
   volle Build die maßgebliche Prüfung ist.

## Nachtrag der Hauptsitzung zu T-4 (07.12.2026)

1. **pom-Änderung eingetragen:** Die Hauptsitzung hat die Ergänzung aus Kap. 1.2 unverändert in
   `skillshield-app/pom.xml` eingetragen (Ausführung `paket-bauen`, eine Zeile in `jar-tests`).
2. **Änderungen an T-1-Dateien, ausdrücklich bestätigt:** `Probenumgebung.loeschen` sowie
   `StartketteIT.Lauf` und `StartketteIT.starte` sind jetzt paketintern statt privat (nur Sichtbarkeit),
   damit Löschlogik und Prozessstart wiederverwendet statt kopiert werden. Härtungen an diesen beiden
   Stellen, die security verlangt (z. B. Kindprozesse bei Zeitüberschreitung beenden), sind ebenfalls
   erlaubt.
3. **Angenommene Abweichungen:** zusätzliche Testklasse `PaketBauTest`; Wächter-Aufruf in
   `BeispielprofilWaechterTest` statt in `PaketInhaltIT`; `Stand.txt` mit vier Zeilen (`SkillShield`,
   `Version:`, `Stand:`, `SHA-256 skillshield.jar:`); Pflichtwert-Prüfung nicht für die drei Anleitungen
   (dort gilt S-1).

## Nachtrag der Hauptsitzung zu T-5 (07.12.2026)

1. **Kein Bildschirmlauf vor PASS von security.** In Durchlauf 1 hat security den Lauf nicht freigegeben
   (Kontrollschritt mit dem Laufzeitbild belegte das Wegwerf-Heim nicht). Die Hauptsitzung startet den
   Lauf erst nach ausdrücklicher Freigabe durch security.
2. **Referenz-Ticket in der `agent.jar`:** bleibt wie in Kap. 1.3 geplant (Ressource in der `agent.jar`,
   Arbeitsordner der zweiten JVM ist der Probeordner, nicht der Entwicklerordner). `ReferenzTicketStand`
   darf dafür eine zusätzliche Lesemöglichkeit bekommen; seine eingefrorenen Listen ändern sich nicht.
3. **Angenommene Präzisierungen:** AK-30 „Fundliste unverändert“ nach „Begriff merken“ heißt: alle
   bisherigen Funde unverändert, genau ein manueller `TEXT`-Fund kommt dazu (Produktverhalten seit
   eigene-begriffe P-3). AK-24: abgewählt wird der letzte Fund, weil Platzhalter nach Position
   durchnummeriert sind. Die Szenarien lesen das private Feld `sitzung` des `HauptPanel` per Reflexion,
   nur im Testcode, ohne Öffnung im Produkt.
4. **Zeitgrenze:** `HauptprobeIT` und `ProbestartIT` tragen die 60 s an der Klasse und überschreiben sie
   je Methode mit höchstens 15 min (OF-10).
5. **Bildschirmlauf 1 von T-5 (07.12.2026), nach PASS von reviewer und security in Durchlauf 3:**
   `HauptprobeIT` 7 Tests, 6 bestanden, 1 gescheitert; `StartketteIT` 6 bestanden. Berichte unter
   `laeufe/t5-lauf1/`. Gescheitert ist
   `nachAllenSzenarien_keinKlartextAusserhalb_nurDieTresordateiNeu_paketUndEchterBereichUnveraendert`:
   Im Wegwerf-Heim lagen neben der Tresordatei zwei Dateien `AppData/Local/AMD/DX9Cache/*.parc`
   (Zwischenspeicher des Grafiktreibers, entsteht beim Öffnen eines Fensters, nicht vom Produkt). Die
   Prüfung brach dort ab; die nachfolgenden Teilprüfungen dieses Tests (u. a. Klartextsuche im Heim) sind
   in diesem Lauf nicht gelaufen.
6. **Entscheidung des Nutzers (07.12.2026): „So abnehmen, als Grenze“.** Die drei Durchläufe waren
   verbraucht. T-5 gilt mit diesem offenen Punkt als fertig; es gibt keinen vierten Durchlauf. Für den
   Bericht in T-7: AK-31 „neu entstanden ist nur die Tresordatei“ ist auf diesem Rechner **nicht belegt**
   (Grafiktreiber legt eigene Dateien im umgelenkten `LOCALAPPDATA` an); der Test bleibt unverändert und
   scheitert in jedem Lauf mit Bildschirm auf diesem Rechner an derselben Stelle, auch im vollen
   Bildschirmlauf am Ende. Der Test wird nicht abgeschwächt und nicht abgeschaltet.
7. **Abnahme durch qa (07.12.2026): Gesamtergebnis FAIL, zweigeteilt.** Teil 1 (alles außer dem
   angenommenen Punkt): PASS, Build ohne Bildschirm grün (9077 Tests, 0 Fehler, 23 übersprungen), alle
   übrigen AK von T-5 erfüllt. Teil 2 (AK-31): nicht erfüllt, Teile nicht geprüft. Das FAIL wird nicht
   umgedeutet; T-5 ist nur wegen der Entscheidung des Nutzers (Punkt 6) abgeschlossen.
   Wegen des Abbruchs in `pruefeUmgebung` **nicht gelaufen und damit nicht geprüft** (für T-7):
   (a) Fallenordner leer, (b) kein `hs_err`-Absturzprotokoll, (c) Klartextsuche (Pflichtwerte und
   gemerkte Begriffe, UTF-8 und UTF-16) in Probeordner, Temp, Ausgaben (Standard- und Fehlerausgabe,
   Ergebnisdateien) und Heim, (d) die gesamte Umgebungsprüfung für das Szenario `BEISPIELPROFIL`.
   Vor dem Abbruch gelaufen und bestanden: Paketdateien byte-gleich, Dateiliste des Probeordners, Schritt
   `tresordatei-ohne-klartext`, Vergleich des echten Bereichs (`@AfterAll`).

### Nachtrag der Hauptsitzung zu T-6 (07.12.2026)

1. **Statusleiste (Kap. 1.7):** Der Profilstatus steht in einer eigenen Zeile und ist ein umbrechender Text
   (Baustein `Hinweistext`), ohne HTML, ohne Kürzen, ohne Längenobergrenze. Name `statusProfil` und Tab-Folge
   bleiben. `PROFIL_HOECHSTBREITE = 480` ist ein fester Pixelwert; bei 125 und 150 Prozent bricht der Text nur
   früher um.
2. **Name des Hinweises (Kap. 1.9), Abweichung angenommen:** Der zugängliche Name ist „Hinweis vor dem
   Kopieren“, weil „Hinweis zum Text für die KI“ schon dem Leer-Hinweis derselben Karte gehört und
   `ZugaenglichkeitTest` eindeutige Namen verlangt.
3. **Geänderte Bestandstests (Kap. 8), Ergänzung:** `FokusreihenfolgeTest.keinHinweistextIstEinTabHalt` zählt
   7 statt 5 Hinweistexte (Aussage „kein Tab-Halt“ unverändert). `StatuszeileBreiteMessungTest`: „60 breite
   Zeichen passen nicht“ ersetzt durch „alle Zustände passen“ (strenger).
4. **„Bereiche behalten nutzbare Größe“:** Breite mindestens 400 und Höhe mindestens 80 Prozent des
   Ausgangszustands, keine Überlappung. Die Schwellen sind von der Hauptsitzung bestätigt; `getMinimumSize`
   taugt bei umbrechenden Texten nicht.
5. **Durchlauf 1:** reviewer FAIL (Gegenprobe für die Messung umbrechender Texte fehlt), security PASS mit
   zwei niedrigen Funden (Titelleisten-Klick kann ein fremdes Fenster treffen; Symlink-Versuch im echten
   Temp-Ordner). Entscheidung: Klick nur mit „immer oben“, sonst „nicht geprüft“; Symlink-Ordner unter
   `target/`. Alles geht in Durchlauf 2.
6. **Merkposten für später:** `Szenarien.java` (ca. 1600 Zeilen) aufteilen; `Laufpruefung` und
   `HauptprobeIT.pruefeUmgebung` zusammenführen.

### Nachtrag der Hauptsitzung zu T-7 (08.12.2026)

1. **Plan.md:** Nachtrag „Stand der Umsetzung“ vom 07.12.2026 von der Hauptsitzung vor dem Prüferlauf ergänzt.
2. **Zusätzlich zum Plan angenommen:** `DokumenteWiderspruchsfreiTest` (Beleg zu AK-46) und
   `ErsteSchritteWaechterTest` im Paket `de.skillshield.app` (Wächter-Methode ist paketintern).
3. **Durchläufe:** D1 reviewer FAIL (gemischte Zustände im Prüfbericht, Liste der Übersprungenen, Widerspruch
   `User Id=` zwischen den Anleitungen), security PASS (niedrig: Telefonbeispiel, Zwischendatei, Oracle-Lücke im
   README, Hilfsdatei im Temp-Ordner). D2 reviewer FAIL (veraltete Zahlen, Zeilen ohne gültigen Zustand), security
   PASS. D3 reviewer PASS, security PASS. Entscheidungen: Aussage zu `User Id=` mit Test belegt; Vorentscheidungen und
   AK-53/54 als „kein Prüfpunkt“ gekennzeichnet.
4. **Zeittest:** `LaufzeitUnterLastTest` scheiterte in einem von vier Vollläufen von T-7 (905 ms gegen 879 ms),
   Ursache ungeklärt, Test unverändert; im Prüfbericht „nicht geprüft“.
5. **Voller Bildschirmlauf (07.12.2026, mit Ja des Nutzers):** 9147 Tests, 2 Failures, 19 übersprungen,
   `BUILD FAILURE` in app. Erwartet: `HauptprobeIT.nachAllenSzenarien_…` (AK-31). **Neu:**
   `StartbareJarIT.auslieferungsordnerEnthaeltKeineTresordateiUndKeineZwischendatei` findet die Tresordateien der
   Probeläufe unter `target/hauptprobe`. Die drei Durchläufe waren verbraucht; **Nutzerentscheidung: „So abnehmen, als
   Grenze“.** Die Hauptsitzung hat Zahlen und den neuen Punkt (Kap. 4 m) in den Prüfbericht eingetragen. Belege:
   `laeufe/t7-voll/`.
6. **qa (08.12.2026): PASS, zweigeteilt.** Teil 1 (alles übrige) PASS, eigener Build ohne Bildschirm 9147 Tests,
   0 Fehler, 33 übersprungen. Teil 2 bleibt nicht erfüllt bzw. nicht geprüft: AK-31, der Lauf mit Bildschirm
   (AK-21 b, AK-51 mit Bildschirm) wegen der beiden angenommenen Fehlschläge. qa nannte acht Unstimmigkeiten im
   Prüfbericht, die durch den Eintrag des Bildschirmlaufs entstanden oder Zeitangaben betrafen; die Hauptsitzung hat
   sie berichtigt (nur Prüfbericht). Der Zeittest scheiterte damit in einem von fünf Vollläufen (Punkt 4 nannte vier,
   vor dem Lauf von qa).
