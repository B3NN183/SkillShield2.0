# Anforderung: Einsatzreife (`einsatzreife`)

Stand: 06.12.2026. Geschrieben vom product-owner. Alle Beispiele sind erfunden. Dieses Feature baut **keinen neuen
Erkenner**. Es macht aus dem vorhandenen Programm etwas, das man einer Kollegin oder einem Kollegen in der KV geben
kann, und sagt ehrlich, was das Programm kann und was nicht.

Grundlagen: `Plan.md` (Kap. 2, 10, 11, 12, 13, 14 und die Nachträge vom 24.11. und 04.12.2026),
`docs/features/uebersicht-it-infrastruktur.md`, die Anforderungen und Architektur-Nachträge von `eigene-begriffe`,
`tresor-grundlage`, `server-hosts-erkennung`, `geheimnisse-erkennung` und `oberflaeche-mvp` (dort `sichtpruefung.md`),
die Anleitungen unter `docs/betrieb/` und `README.md`.

## Was ich nachgeprüft habe (Lesebefund, kein Build gelaufen)

Ich habe nur gelesen, nichts gebaut und nichts ausgeführt. Was hier "nicht geprüft" heißt, hat niemand ausgeführt.

- **Es gibt kein Paket zum Weitergeben.** Heute entstehen aus `mvn verify` nur `skillshield.jar` und `SkillShield.cmd`
  im Ordner `skillshield-app\target`. Eine Beispiel-Profildatei liegt nur als Testdatei (`profil-a.txt`, `profil-b.txt`
  unter `skillshield-core/src/test/resources`), nicht als Beigabe. Eine Erste-Schritte-Anleitung gibt es nicht; die
  vorhandenen Anleitungen (`profil-anleitung.md`, `tresor-anleitung.md`, `eigene-begriffe-anleitung.md`) sind für
  Administratoren und Fortgeschrittene geschrieben und lang.
- **Die Dokumente widersprechen dem Programm.** `README.md` sagt "noch nicht erkannt: Passwörter und Tokens,
  Servernamen ohne Pfad, Datenbank-Verbindungen, IPv6, Programmnamen"; das stimmt seit den Features
  `geheimnisse-erkennung`, `server-hosts-erkennung`, `profil-grundlage` und `eigene-begriffe` nicht mehr. `README.md`
  sagt auch "Das Programm selbst legt keine Dateien an"; seit dem Tresor stimmt das nicht mehr (eine Datei
  `skillshield-tresor.bin`). Der Nachtrag "Stand der Umsetzung" in `Plan.md` vom 24.11.2026 nennt Tresor und Profile als
  "noch nicht umgesetzt". Die `sichtpruefung.md` (Punkt S-14: "nichts Neues auf der Platte") kennt den Tresor nicht.
- **Die 18 Punkte der Sichtprüfung** (`oberflaeche-mvp/sichtpruefung.md`, "etwa 45 Minuten") hat nach meinem Wissen noch
  niemand abgearbeitet. Das Programm wurde noch nie von einem Menschen benutzt.
- **Das Startskript** `SkillShield.cmd` prüft Java 21 und erklärt, wie man es installiert. Ein Java auf dem Zielrechner
  ist heute Voraussetzung; eine eigene Laufzeit wird nicht mitgeliefert.
- **Das Referenz-Ticket** zeigt die Lage: Ohne Profil bleiben `Thomas Krüger`, die Rufnummer, `KVBSP\tkrueger`, die
  Rolle, die beiden Gruppen und `SRV-APP07` im Klartext. Konto, Rolle, Gruppen, Server, Schema und Tabelle kann ein
  Profil schützen; **Name und Rufnummer nur von Hand**. (Das ist die Kernaussage für die Einsatzgrenzen, siehe
  "Bewertung".)

## User Story

Als Kollegin oder Kollege in der KV, die oder der interne IT-Tickets und Betriebsdokumentation für eine KI aufbereitet,
möchte ich das Programm aus einem fertigen Ordner starten, damit in wenigen Minuten durcharbeiten und genau wissen,
was es schützt und was ich selbst prüfen muss, damit ich Texte weitergeben kann, ohne dass vertrauliche Angaben das
Haus verlassen.

Als IT-Verantwortlicher möchte ich einen Ordner, den ich verteilen kann, und einen ehrlichen Prüfbericht darüber, was am
ausgelieferten Paket geprüft ist und was nicht, damit ich das Programm freigeben kann, ohne die Entwicklungsumgebung zu
brauchen.

## Akzeptanzkriterien

Jedes Kriterium ist mit Ja oder Nein zu beantworten. "Automatisiert" heißt: ein Testlauf prüft es ohne Mitwirkung eines
Menschen. Was nicht automatisierbar ist, steht dabei und kommt als "nicht geprüft" in den Bericht (AK-53).

### A. Bekannte Mängel schließen

Die Zeilennummern stammen aus dem Bericht und können sich verschoben haben; maßgeblich sind die Namen.

- **AK-1 (Zeilenlänge).** In `Sitzung.java` gibt es keine Zeile mit mehr als 120 Zeichen. Ein automatisierter Test
  zählt Zeilen über 120 Zeichen im Quelltext (`src/main`) aller Module und meldet 0. Findet er weitere Zeilen, behebt der
  engineer sie alle (die Zahl heute ist nicht gemessen, siehe Offene Fragen). Der reviewer meldet für diesen Punkt PASS.
- **AK-2 (`BegriffDialog.leeren()`).** Wirft die Handlung nach dem Dialog (Merken oder Entfernen) eine Ausnahme, sind die
  Eingabefelder des Dialogs danach trotzdem geleert. Ein Test löst den Fehlerfall aus und prüft das Leeren.
- **AK-3 (Ereignis-Thread in `SwingDialoge`).** Die drei Methoden, die mit `eigene-begriffe` neu kamen, reagieren bei einem
  Aufruf aus einem anderen Thread als dem Ereignis-Thread genauso wie die übrigen Dialog-Methoden derselben Klasse. Ein
  Test je Methode ruft sie aus dem Test-Thread auf und vergleicht die Reaktion mit der einer vorhandenen Methode.
- **AK-4 (hängender Bildschirm-Test).** Im Sonderfall aus `BegriffDialogTest` (der Dialog wird nie sichtbar) hängt der Test
  nicht mehr: Er endet nach höchstens 60 Sekunden mit einem Fehlschlag, nie mit "bestanden". Ein Test stellt den
  Sonderfall nach. Jeder Bildschirm-Test der Module `ui` und `app`, der auf ein Fenster oder einen Dialog wartet, hat
  eine Zeitgrenze (automatisiert, etwa durch eine Quelltextsuche nach der Zeitgrenze an jeder solchen Klasse oder
  Methode).
- **AK-5 (Zeitgrenzen unter Last).** Die rechnerabhängigen Zeitprüfungen (Grenzlast-Test und die 2-Sekunden-Grenze der
  Pfaderkennung, `PathRecognizerUnixTest.ak49…`) scheitern nicht mehr nur deshalb, weil der Rechner ausgelastet ist.
  Nachweis: Der Lauf besteht dreimal hintereinander, während ein Hilfsprozess alle Prozessorkerne auslastet. Die Prüfung
  wird dabei **nicht gelockert**: Sie bleibt eine Prüfung auf Wachstum (Verhältnis zu einem Referenzlauf desselben Tests
  auf demselben Rechner), nicht auf absolute Sekunden, und ein absichtlich verlangsamter Erkenner (Test mit künstlicher
  Verzögerung) lässt sie weiterhin scheitern.
- **AK-6 (kurze Suchtexte).** In den Prüfungen "kein Klartext in der Tresordatei" (`KLARTEXTE`) hat jeder Suchtext
  mindestens 8 Zeichen, oder er wird zusätzlich gegen eine Datei ohne den Klartext geprüft und kommt dort nachweislich
  nicht vor. Ein Zufallstreffer kann den Test dann weder fälschlich scheitern lassen noch eine Lücke verdecken.
- **AK-7 (kopierte Prüfungen, voll qualifizierte Namen).** Die mehrfach kopierte Prüfung "genau ein manueller Fund" steht in
  einer gemeinsamen Hilfsmethode; in `BegriffeDateiTest` und den weiteren vom reviewer genannten Tests stehen keine voll
  qualifizierten Klassennamen im Code (Importe stattdessen). Die Zahl der ausgeführten Tests ist danach gleich; jede
  Abweichung steht im Bericht mit Begründung.
- **AK-8 (IDE-Warnungen).** Die vier genannten Stellen sind behoben (gesucht nach Namen):
  (a) der ungenutzte Import in `BegriffeReferenzTicketTest`; (b) `InputEvent.ALT_MASK` in `TastaturTest` ist durch
  `ALT_DOWN_MASK` ersetzt, das Verhalten ist gleich; (c) in `KvFensterTest` vergleicht die Zusicherung nicht mehr einen
  Ausdruck mit sich selbst; der Test scheitert nachweislich, wenn das geprüfte Verhalten absichtlich verändert wird
  (Gegenprobe im Bericht); (d) die ungenutzte Methode `kopf` in `PathRecognizerRelativEigenschaftTest` ist entfernt.
- **AK-9 (Restpunkte, bewusst nicht behoben).** Zwei Anmerkungen des reviewers werden in diesem Feature **nicht**
  umgesetzt und stehen mit Begründung im Prüfbericht: das doppelte Lesen nach Tresor-Handlungen und die doppelte
  Fehlerdialog-Logik in `Begriffsliste` und `Sitzung`. Begründung: Es ist Produktcode im Tresor-Ablauf ("Lesen vor
  Schreiben"); das Verhalten ist heute richtig, eine Umstellung hat Risiko und für die Anwender keinen Nutzen. Die
  vorhandenen Tests dazu bleiben grün und unverändert.

### B. Auslieferung: ein Ordner für die Kollegen

- **AK-10 (ein Befehl).** Ein dokumentierter Aufruf im Wurzelverzeichnis erzeugt den **Auslieferungsordner** ohne
  Handkopieren, aus einem sauberen Build (nach `clean`).
- **AK-11 (Inhalt, Positivliste).** Der Ordner enthält genau diese Dinge und nichts anderes: `skillshield.jar`,
  `SkillShield.cmd`, die Beispiel-Profildatei (AK-13), die Anleitungen (AK-39 bis AK-47), die Lizenz von FlatLaf und die
  Stand-Datei (AK-14). Ein automatisierter Test vergleicht den Ordnerinhalt mit dieser Liste.
- **AK-12 (nichts Gefährliches im Paket).** Im Ordner liegt weder eine Datei mit dem Namen `skillshield-profil.txt`
  (kein aktives Profil), noch eine Tresordatei, noch Quelltext, Testklassen, Testdaten (auch nicht das Referenz-Ticket)
  oder Berichte. Ein automatisierter Test prüft das.
- **AK-13 (Beispielprofil).** Die Beispiel-Profildatei hat einen anderen Namen als `skillshield-profil.txt` (damit sie
  nicht versehentlich wirkt) und beginnt mit Kommentarzeilen, die sagen, wie man sie aktiviert (kopieren und umbenennen)
  und dass alle Namen darin erfunden sind. Sie besteht die Profilprüfung ohne Fehler (automatisiert: der Test legt sie
  unter dem festen Namen in einen Probeordner und lädt sie mit dem Produkt-Leser). Alle Namen darin sind erfunden (der
  Testdaten-Wächter bleibt unverändert grün). Mit ihr erkennt das Programm am Referenz-Ticket die Profil-Funde für
  Programm, Konto, Rolle, Gruppe, Server, Schema und Tabelle (die genaue Fundliste misst der architect an den
  vorhandenen Profil-Tests und trägt sie in den Test ein).
- **AK-14 (Stand und Prüfsumme).** Eine Textdatei im Paket nennt das Datum des Stands und die SHA-256-Prüfsumme der
  `skillshield.jar` (Kleinbuchstaben). Ein automatisierter Test berechnet die Prüfsumme der JAR im Paket und vergleicht
  sie.
- **AK-15 (keine neue Fremdbibliothek, kein neues Build-Plugin).** Die Änderungen an den `pom.xml` fügen keine Abhängigkeit
  und kein Plugin hinzu; die Positivliste (Enforcer) bleibt unverändert und grün. Reicht das für den Auslieferungsordner
  nicht aus, **hält der architect an und fragt den Nutzer**; er setzt nichts voraus.
- **AK-16 (Voraussetzungen).** Die erste Seite der Erste-Schritte-Anleitung nennt die Voraussetzungen vollständig: Windows
  (Linux wird nicht unterstützt), Java 21 oder neuer (die JRE genügt) mit dem Installationsbefehl, ein Bildschirm, kein
  Netz nötig, der Ordner liegt lokal (nicht in einem synchronisierten Ordner und möglichst nicht auf einer Netzfreigabe),
  und wohin der Tresor geschrieben wird (`%LOCALAPPDATA%\SkillShield`). Entscheidung E-1 bestimmt, ob "Java 21
  voraussetzen" so bleibt.
- **AK-17 (kein Java).** Auf einem Rechner ohne Java 21 (automatisiert nachgestellt: Java liegt nicht im Suchpfad) endet
  `SkillShield.cmd` mit einem Rückgabewert ungleich 0 und nennt im Text "Java 21" und den Installationsbefehl; es gibt
  keinen Absturz und keine englische JVM-Meldung. Ist Java zu alt, nennt es die gefundene Version.
- **AK-18 (Ordner mit Leerzeichen und Umlauten).** Eine Kopie des Auslieferungsordners in einen Ordner mit Leerzeichen und
  Umlauten im Namen (erfundenes Beispiel `Test Ordner äöü`) startet das Programm; das Fenster erscheint mit dem Titel
  genau "SkillShield". Automatisiert. Der Start von einer Netzfreigabe ist **nicht automatisierbar** und kommt als
  "nicht geprüft" in den Bericht; die Anleitung rät davon ab (Profil-Anleitung, Abschnitt 12).

### C. Nachweis am ausgelieferten Paket

Alles in diesem Abschnitt läuft **automatisiert gegen die Dateien im Auslieferungsordner** (Kopie in einen Probeordner),
in einer zweiten JVM, mit echtem Fenster. Das Beispiel ist das Referenz-Ticket (Testfassung).

- **AK-19 (nie im echten Benutzerbereich).** Kein Testlauf liest, schreibt oder löscht etwas im echten Benutzerbereich
  (`%LOCALAPPDATA%\SkillShield`, Temp-Ordner außerhalb des Probeordners, Ordner des Entwicklers). Nachweis: Vor und nach dem
  Gesamtlauf ist der Inhalt des echten Ordners nach Namen, Größe und Änderungszeit gleich (oder er fehlt beide Male). Der
  Lauf bricht vor dem ersten Schritt ab, wenn nicht belegt ist, dass der Tresor im Probeordner landet (Kontrollschritt:
  das Programm schreibt die Tresordatei nachweislich dorthin).
- **AK-20 (keine Hintertür im Produkt).** Die Steuerung der zweiten JVM fügt dem Produkt keinen Weg hinzu, der von außen
  Text, Klartext oder Befehle annimmt oder ausgibt (kein Netzwerk, kein Dateikanal, kein Schalter, der Klartext
  protokolliert). Die Wächter (Quelltext, Testdaten, Positivliste) bleiben **unverändert** grün; für den Nachweis wird
  keine Ausnahme eingetragen. Der security-Prüfer bestätigt das ausdrücklich.
- **AK-21 (kein Bildschirm heißt nicht bestanden).** Läuft der Gesamtnachweis ohne Bildschirm, ist sein Ergebnis
  "übersprungen" und im Bericht gezählt, nie "bestanden". Der Abnahmelauf der qa ist ein Lauf **mit** Bildschirm
  (`-Dui.headless=false`); der Bericht nennt die Zahl der ausgeführten und übersprungenen Tests je Modul.

**Der Weg am Referenz-Ticket (Hauptprobe), in dieser Reihenfolge, jeder Schritt mit Erwartung:**

- **AK-22 (Start und Einfügen).** Das Programm startet über `SkillShield.cmd` aus dem Probeordner. Der Cursor steht im
  Eingabefeld. Das Referenz-Ticket wird eingefügt; der Text im Feld ist zeichengleich zum Ticket.
- **AK-23 (Scan, ohne Tresor, ohne Profil).** Nach "Scannen" ist die Fundliste (Typ, Bereich, Konfidenz, Quelle) gleich der
  eingefrorenen Fundliste des Referenz-Tickets ohne Profil (Stand `server-hosts-erkennung` T-5 und `eigene-begriffe`
  T-6; der Nachtrag nennt 9 Funde). Die Statuszeile nennt "Kein Profil geladen" und den Tresorzustand.
- **AK-24 (Funde prüfen).** Abwählen eines Fundes lässt im Text für die KI genau dessen Originalwert stehen und nichts
  anderes; Anwählen setzt wieder den Platzhalter. "Alle anwählen" wählt alle an. Die Tabelle zeigt die Sicherheit als
  Wort.
- **AK-25 (von Hand markieren).** `Thomas Krüger` und die Rufnummer `0391 123-4567` werden als Fund hinzugefügt (Typ
  "Manuell"). Im Text für die KI sind beide überall ersetzt, auch an einer zweiten Stelle (Testtext mit eingefügtem zweiten
  Vorkommen). Ändert der Test den Text nach dem Scan, lehnt das Programm die Markierung ab und meldet es.
- **AK-26 (Pflichtliste: Schutz).** Nach AK-25 und nach dem Merken in AK-30 enthält der **Text für die KI keinen** der
  folgenden Werte: `t.krueger@kv-beispiel.example`, `Thomas Krüger`, `0391 123-4567`, `KVBSP\tkrueger`,
  `ABR_Sachbearbeitung_RW`, `GG-ABR-Export-Lesen`, `GG-ABR-Export-Schreiben`, `ArvisPro`, `\\srv-fs02.kvbsp.local`,
  `svc_abr_export`, `SRV-APP07`, `dbsrv-ora01`, `192.0.2.47`, `D:\Apps\ArvisPro\logs\export.log`,
  `/var/log/arvis/batch.log`, `ABRPROD`, `ABR_STAGE`, `T_EXPORT_QUEUE`, `Sommer2026!`, `wiki.kvbsp.local`. Der Test läuft in
  **zwei Varianten**: (a) ohne Profil; was dann nicht erkannt wird, markiert oder merkt der Test von Hand. Die Liste
  dieser Handarbeit steht im Bericht; sie ist zugleich der Beleg für die Einsatzgrenzen (AK-42). (b) Mit der
  Beispiel-Profildatei aus dem Paket; erwartet (der architect misst): Von Hand bleiben nur Name, Rufnummer und
  `KVBSP\tkrueger`.
- **AK-27 (Fachbegriffe bleiben).** In beiden Varianten bleiben unverändert stehen: `Ticket #48213`, `Version 4.2`,
  `CHG0012345`, `Export` (frei im Satz), `Abrechnungsexport`, `Dienst neu gestartet`, `Berechtigungsfehler`, `Benutzer`,
  `Rolle`, `AD-Gruppe`, `Schema`, `Tabelle`, `Verbindung`, `Doku`, `Lösung`, `Update`, `Temporäres Passwort für`,
  `jdbc:oracle:thin:@` und `:1521`. (Fehlalarm-Nachweis am Paket.)
- **AK-28 (Kopieren und Rückübersetzen).** "Für KI kopieren" legt genau den Text für die KI als reinen Text in die
  Zwischenablage (Gegenprobe: gleicher Text, keine zweite Datenart). Wird dieser Text als KI-Antwort eingefügt und
  zurückübersetzt, ist das Ergebnis **zeichengleich** zum Original-Ticket. Eine Antwort mit einem unbekannten Platzhalter
  (`[[HOST_99]]`) erscheint in der Liste "Nicht zurückübersetzt"; der übrige Text bleibt gleich.
- **AK-29 (Tresor, Beenden, Neustart).** In dieser Reihenfolge: (1) Erster Start ohne Tresordatei: der Startdialog bietet
  "Tresor einrichten" und "Ohne Tresor fortfahren". (2) Einrichten mit einem erfundenen Passwort von 12 Zeichen; ein
  Passwort mit 11 Zeichen wird abgelehnt, mit Meldung. (3) Die Tresordatei liegt im Probeordner (AK-19); ihr Inhalt enthält
  keinen der Werte aus AK-26 und keinen gemerkten Begriff (Suche in UTF-8 und UTF-16). (4) Beenden mit "Ja": die
  Zwischenablage ist danach leer, der Prozess endet mit Rückgabewert 0. (5) Neustart, Entsperren mit falschem Passwort:
  Meldung "Passwort falsch oder Tresordatei verändert.", Datei byte-gleich, Programm bedienbar. (6) Entsperren mit richtigem
  Passwort: Statuszeile "Tresor entsperrt". (7) Bei einem weiteren Start "Ohne Tresor fortfahren" (und mit Esc): der
  Scan läuft und die Meldung nennt "Scan ohne eigene Begriffe"; die Tresordatei bleibt byte-gleich.
- **AK-30 (Begriff merken, Wirkung nach Neustart).** Im entsperrten Tresor wird `ArvisPro` im Referenz-Ticket gemerkt (Art
  "Programm"); die aktuelle Fundliste bleibt unverändert. Der nächste Scan liefert `[[PROGRAMM_n]]` für `ArvisPro` im
  Satz; im Pfad bleibt es Teil des Pfad-Funds. Nach Beenden, Neustart und Entsperren liefert der Scan denselben Fund
  wieder. Wird der Begriff über "Eigene Begriffe …" entfernt (Rückfrage, Vorgabe "Abbrechen"), fehlt er im nächsten Scan.
- **AK-31 (kein Klartext außerhalb).** Nach dem Gesamtlauf enthalten weder Standardausgabe noch Fehlerausgabe der zweiten
  JVM, noch irgendeine neue Datei im Probeordner und im Temp-Ordner, noch ein Absturzprotokoll einen der Werte aus AK-26
  (Suche in UTF-8 und UTF-16). Das Programm hat **nur** die Tresordatei und deren Ordner angelegt (die kurze Zwischendatei
  liegt am Ende nicht mehr). Dasselbe gilt für jeden Fehlerfall in AK-32.
- **AK-32 (Fehler- und Randfälle am Paket).** Jeweils mit der erwarteten Meldung, ohne Absturz und ohne Klartext in der
  Meldung:
  (a) **Leere Eingabe**: "Scannen" liefert den Hinweis, dass nichts zu scannen ist; keine Zuordnung entsteht.
  (b) **Nur Leerraum**: wie (a).
  (c) **Eingabe über 1.000.000 Zeichen**: wird mit Meldung abgelehnt; das Programm bleibt bedienbar.
  (d) **Text ohne Fund** (`Guten Tag, das Wetter ist schön.`): Hinweis, dass keine Fundstelle erkannt wurde und das nicht
  "unbedenklich" heißt.
  (e) **Beenden mit "Abbrechen"**: Fenster, Zuordnung und Zwischenablage bleiben unverändert.
  (f) **Zurücksetzen** mit "Abbrechen" und mit Esc: nichts wird gelöscht.
  (g) **Profil mit Fehler** (Profildatei mit erfundenem Tippfehler im Probeordner): Scan gesperrt; "Profilfehler …" nennt
  Zeilennummer und Fehlerart, nie den Zeileninhalt; "Ohne Profil fortfahren" erlaubt den Scan mit Hinweis.
  (h) **Tresordatei beschädigt** (Datei auf die Hälfte gekürzt): Meldung "nicht lesbar", die Datei bleibt byte-gleich, das
  Programm läuft ohne Tresor weiter.
  (i) **Tresordatei fehlt** (im laufenden Programm gelöscht), danach "Begriff merken": Die markierte Stelle ist trotzdem
  geschützt (Schutz geht vor), das Programm meldet "nichts gemerkt" und schreibt nichts.
  (j) **Zwischenablage gesperrt** beim Beenden: Rückfrage "Erneut versuchen" oder "Trotzdem beenden" (soweit
  automatisierbar; sonst "nicht geprüft").

**Ersatzprüfungen für das, was bisher nur ein Mensch ansehen konnte** (Punkt 6 der Mängelliste):

- **AK-33 (Lage der Rückfrage über der Liste).** In "Eigene Begriffe …" liegt die Rückfrage zum Entfernen im sichtbaren
  Bereich des Dialogs und überlappt die Liste der Begriffe nicht. Automatisiert über die Bildschirmkoordinaten der
  Bestandteile, bei Standardgröße und bei Mindestgröße des Dialogs.
- **AK-34 (Breite der zweizeiligen Statuszeile).** Für **jeden** Zustand der Statuszeile (alle Zustände von Tresor, Profil
  und eigenen Begriffen, jeweils in der längsten Form, die das Programm erzeugen kann) ist die Textbreite, mit der
  tatsächlich verwendeten Schrift gemessen, höchstens so groß wie die Breite der Zeile; bei der Mindestbreite des
  Fensters (900 px) und bei Bildschirmskalierung 125 % und 150 %. Es wird nichts abgeschnitten (kein "…").
- **AK-35 (Fokusrahmen).** Für jedes bedienbare Element in der Tabulatorreihenfolge unterscheidet sich das gezeichnete Bild
  mit Fokus vom Bild ohne Fokus am Rand des Elements (mindestens ein Bildpunkt). Ob der Rahmen für einen Menschen
  deutlich genug zu sehen ist, ist **nicht automatisierbar**: "nicht geprüft (Urteil eines Menschen)" im Bericht.
- **AK-36 (Alt-Kürzel).** Jede Schaltfläche mit Alt-Kürzel hat den Kürzelbuchstaben in ihrer Beschriftung und einen
  gesetzten Unterstreichungsindex; Alt+Kürzel löst sie aus. Dass Windows die Unterstreichung erst nach Alt zeigt, ist
  Sache des Betriebssystems und wird nicht geprüft (im Bericht vermerkt).
- **AK-37 (Datenträger voll).** Der Fehlerweg "Datenträger voll" beim Schreiben des Tresors ist an einem **echten** vollen
  Ziel geprüft, **wenn** das ohne Administratorrechte und ohne manuelle Arbeit möglich ist (der architect prüft die
  Machbarkeit). Sonst steht im Bericht und in der Anleitung "nicht geprüft: nur mit Attrappe". Beides ist erlaubt,
  Schweigen nicht.
- **AK-38 (symbolische Links).** Die 10 io-Tests zu symbolischen Links laufen entweder auf dem Abnahmerechner (der
  architect prüft, ob eine Verzeichnisverknüpfung oder der Entwicklermodus genügt), oder der Bericht nennt sie mit ihrer
  Zahl als "nicht geprüft".

### D. Anleitung und Einsatzgrenzen

Die Anleitungen im Paket sind für Kolleginnen und Kollegen geschrieben, die keine Entwickler sind. Die bestehenden langen
Anleitungen (Profil, Tresor, Eigene Begriffe) bleiben als Nachschlagewerke im Paket; die neue Anleitung ist der Einstieg.

- **AK-39 (Erste Schritte, Inhalt und Länge).** Eine Datei "Erste Schritte" im Paket hat höchstens 900 Wörter (maschinell
  gezählt) und nennt in dieser Reihenfolge: Voraussetzungen (AK-16), Start, den Tresor-Dialog beim Start (einrichten,
  "Ohne Tresor fortfahren", vergessenes Passwort heißt: gemerkte Begriffe sind verloren), die fünf Schritte (Text einfügen,
  Scannen, Funde prüfen und von Hand markieren, Für KI kopieren, Antwort zurückübersetzen), die Einsatzgrenzen (AK-42), die
  Prüfliste vor dem Weitergeben (AK-43), die häufigsten Meldungen (AK-45) und wohin man sich bei Fragen wendet (Platzhalter
  für den internen Ansprechpartner, siehe Offene Fragen). Ein Test prüft die Gliederung (Überschriften) und die Wortzahl.
- **AK-40 (einfache Sprache).** Die Erste-Schritte-Anleitung enthält keines der folgenden Fachwörter: PBKDF2, AES, GCM,
  JVM, Regex, FQDN, Heap, Salt, Hash, Reflection, Thread (die Liste steht im Test und kann erweitert werden). Der
  Durchschnitt liegt bei höchstens 20 Wörtern je Satz, kein Satz hat mehr als 35 Wörter. Jede Abkürzung (KI, KV, IP, URL,
  UNC) ist beim ersten Auftreten erklärt oder durch ein deutsches Wort ersetzt. Ein automatisierter Test prüft die
  Wortliste und die Satzlängen; die Verständlichkeit selbst beurteilt der Test nicht ("nicht geprüft: Urteil eines
  Menschen", im Bericht).
- **AK-41 (Beispiele sind belegt).** Jedes Beispiel in der Erste-Schritte-Anleitung (erfundener Text mit der behaupteten
  Wirkung, etwa "aus `192.0.2.47` wird `[[IP_1]]`") wird von einem Test durch den Scanner geschickt, und das behauptete
  Ergebnis stimmt. Ein Beispiel, das nicht stimmt, lässt den Test scheitern (wie `TresorAnleitungTest` und
  `ServerAnleitungRatTest`).
- **AK-42 (Einsatzgrenzen: was nicht automatisch erkannt wird).** Ein eigener Abschnitt "Was das Programm nicht für Sie
  erledigt" nennt, jeweils mit einem erfundenen Beispiel, mindestens: (1) **Namen von Personen** (Melder, Bearbeiter,
  Ansprechpartner); (2) **Telefon-, Fax- und Mobilnummern**; (3) Postanschriften, Geburtsdaten, Arzt-, Patienten- und
  Praxisnamen, ICD-10-Codes; (4) **Passwörter ohne Kontextwort** (`Anmeldung mit svc_x und Sommer2026!`), solche nur aus
  Buchstaben oder nur aus Ziffern, und das Oracle-Passwort bei `sqlplus` mit drei oder mehr Optionen und bei einer ganz in
  Anführungszeichen gesetzten Verbindungsangabe; (5) **derselbe erkannte Wert an einer zweiten Stelle** ohne Kontext (wird
  nicht mitgezogen; von Hand markiert wird dagegen jedes Vorkommen); (6) Konten, Rollen, Gruppen, Datenbankobjekte und
  Servernamen ohne internes Suffix: nur mit Profil oder gemerkten Begriffen; Benutzerkennungen in Verbindungen
  (`User Id=…`) werden nie ersetzt; (7) **Dateien (Word, Excel, PDF) und Screenshots**: nur Text, den man einfügt;
  (8) Zwischenablageverlauf von Windows (Win+V) wird nicht geleert, und der Tresor sperrt nicht von selbst; (9) nur Windows.
  Ein Test prüft, dass jedes dieser Stichworte in der Datei steht und dass jedes Beispiel das behauptete Verhalten
  tatsächlich zeigt (AK-41). Die Grundlage der Liste sind die Grenzen G-… der Anforderungen (`geheimnisse-erkennung`,
  `server-hosts-erkennung`, `eigene-begriffe`, `tresor-grundlage`) und die Nachträge; jede dort als "für Anwender
  relevant" geführte Grenze ist entweder hier genannt oder im Bericht mit Grund als "nur Administratoren" eingeordnet.
- **AK-43 (Prüfliste vor dem Weitergeben).** Die Anleitung enthält eine Liste von höchstens 8 Fragen, die jede Anwenderin und
  jeder Anwender **vor "Für KI kopieren"** beantwortet; mindestens: Habe ich den ganzen Text für die KI gelesen? Stehen
  noch Namen von Personen darin? Stehen Telefonnummern darin? Stehen Passwörter, Zugangsdaten oder Schlüssel darin, auch
  ohne Stichwort davor? Kommt ein ersetzter Wert an anderer Stelle noch einmal im Klartext vor? Ist eine Rufnummer,
  Anschrift oder Kennung dabei, die nur ich kenne? Ein Test prüft, dass die Liste höchstens 8 Fragen hat und die
  genannten Stichworte enthält.
- **AK-44 (Hinweis im Programm).** Im Programm steht dauerhaft sichtbar (nicht nur nach einer Handlung) im Bereich 3
  ("Text für die KI") ein fester, kurzer Hinweis des Sinns "Prüfen Sie den Text vor dem Kopieren. Namen und
  Telefonnummern werden nicht automatisch erkannt." Er hat einen zugänglichen Namen für Screenreader, ist bei der
  Mindestbreite (900 px) und bei Skalierung 125 % und 150 % nicht abgeschnitten (Messung wie AK-34) und verändert weder
  Tabulatorreihenfolge noch Alt-Kürzel. Der genaue Wortlaut ist Sache des engineers; der Satz mit "Namen" und "Telefon"
  steht im Test. (Annahme des product-owner, siehe Offene Fragen: Wer die Anleitung nicht liest, soll die Grenze trotzdem
  sehen.)
- **AK-45 (Meldungen verständlich).** Die Erste-Schritte-Anleitung erklärt jede Meldung, die einer Anwenderin im
  Normalbetrieb begegnen kann, in einem Satz mit "Was ist passiert?" und "Was tue ich?": mindestens "Passwort falsch oder
  Tresordatei verändert.", "Tresordatei nicht lesbar", "Profil fehlerhaft, Scan gesperrt", "Scan ohne eigene Begriffe",
  "Nichts gemerkt.", "Nicht zurückübersetzt", "Eingabe zu lang". Ein Test vergleicht die Liste mit den festen Texten des
  Programms (`logik/Texte.java`): Ein Text, der in der Anleitung steht und im Programm anders lautet, lässt ihn scheitern.
- **AK-46 (Dokumente widerspruchsfrei).** Folgende Aussagen sind berichtigt, jede mit einem Test oder einer Kontrolle durch
  den reviewer: (a) `README.md`: "Was heute erkannt wird / noch nicht erkannt wird" und "legt keine Dateien an" stimmen
  mit dem Programm überein (der Tresor ist als einzige Schreibstelle genannt); (b) `Plan.md`, Nachtrag "Stand der
  Umsetzung" (24.11.2026): Tresor, Profile und eigene Begriffe sind als umgesetzt vermerkt (Aufgabe der Hauptsitzung, da
  nur sie `Plan.md` ändert); (c) `sichtpruefung.md`, Punkt S-14: kennt die Tresordatei (oder ist durch AK-31 ersetzt, siehe
  AK-54); (d) die Grenzenliste in `profil-anleitung.md` enthält die kurzen IPv6-Formen (`::1`), die sie heute nicht
  nennt, und den Hinweis, dass Benutzerkennungen in Verbindungen stehen bleiben (offene Punkte der security aus
  `server-hosts-erkennung` T-7). Die Aussage "geprüft von X" steht nie in einem Dokument, ohne dass sie belegt ist.
- **AK-47 (Quelle gleich Paket).** Jede Anleitung im Paket ist byte-gleich zu ihrer Quelle unter `docs/` bzw. wird beim
  Bauen aus ihr erzeugt; es gibt keine zweite, von Hand gepflegte Fassung. Ein Test vergleicht beide.

### E. Bestehendes bleibt unverändert, keine Fehlalarme

Dieses Feature ändert keinen Erkenner. Die folgenden Kriterien weisen das nach (Vergleich alt gegen neu).

- **AK-48 (Funde unverändert).** Für das Referenz-Ticket in drei Fassungen (ohne Profil, mit Beispielprofil, mit
  gemerktem `ArvisPro`) ist die Fundliste (Typ, Bereich, Konfidenz, Quelle) nach dem Feature **gleich** der vor dem
  Feature (aus den eingefrorenen Ständen der Vorgänger-Features). Unterschiede stehen im Bericht einzeln und lassen die
  Abnahme scheitern, solange sie niemand ausdrücklich freigibt.
- **AK-49 (Fehlalarme unverändert).** Alle bestehenden Negativkorpora (`geheimnis`, `profil`, `server`, `begriffe` sowie die
  der KV-Erkenner) liefern nach dem Feature dieselben Fundzahlen wie davor; der Bericht nennt je Korpus die Zahl vorher
  und nachher. Das **Erkenner-Quelltext-Siegel** (`KernQuellenSiegelTest` und die weiteren eingefrorenen Vergleiche) bleibt
  ohne Nachtrag grün: Der Quelltext der Erkenner ist unverändert.
- **AK-50 (Rückübersetzung).** Der Roundtrip (Scan, Kopieren, Rückübersetzen) liefert für das Referenz-Ticket und für den
  vorhandenen Roundtrip-Fuzz-Test zeichengleiche Ergebnisse wie vor dem Feature.
- **AK-51 (Bestandstests).** Alle bisherigen Tests laufen unverändert grün (Ausgangswert: 8909 Tests, 0 Fehler, 16
  übersprungen im Lauf vom 06.12.2026). Muss ein Bestandstest geändert werden (AK-2 bis AK-8), nennt der Bericht ihn mit
  Begründung; kein Test wird gelockert, nur um grün zu werden.
- **AK-52 (Grundprinzipien und Sicherheit).** Das Produkt enthält nach dem Feature weiterhin keinen Netzwerk-Code, keine
  KI, keine neue Schreibstelle (genau eine: die Tresordatei) und keinen Klartext in Logs, Ausnahmetexten, Fenstertiteln
  oder Dateinamen. Die Wächter laufen unverändert. security prüft ausdrücklich: das Bauen des Pakets (keine Geheimnisse
  oder Testdaten im Paket), das Startskript (keine Änderung ohne Prüfung) und die Steuerung der zweiten JVM (AK-20).

### F. Prüfbericht und Sichtprüfung

- **AK-53 (ehrlicher Bericht).** Der Abnahmebericht enthält eine Tabelle mit **jedem** Punkt der Mängelliste
  (Punkte 1 bis 7) und jedem "nicht geprüft" aus diesem Dokument, mit genau einem von drei Zuständen: "automatisiert
  geprüft (Test X)", "von einem Menschen geprüft (wer, wann)" oder "nicht geprüft (Grund)". Kein Punkt steht als bestanden,
  der nicht ausgeführt wurde. Ein Ergebnis "nicht ausführbar" ist kein PASS und geht an den Nutzer.
- **AK-54 (die 18 Punkte der Sichtprüfung).** Der Bericht ordnet **jeden** der Punkte S-1 bis S-18 der
  `sichtpruefung.md` einem Zustand aus AK-53 zu und nennt bei "automatisiert" den Test: S-1, S-3, S-8, S-10, S-14, S-15,
  S-16 und S-18 sind durch den Nachweis in Abschnitt C zu großen Teilen automatisierbar (Start, Titel, Layout nach
  Koordinaten, Tastatur, Beenden und leere Zwischenablage, Spuren auf der Platte, Registry, Neustart ohne gemerkte
  Fensterlage, Ordner mit Leerzeichen). Punkte, die Wahrnehmung eines Menschen verlangen (S-9 Screenreader mit NVDA oder
  JAWS, S-12 AltGr auf einer echten deutschen Tastatur über Remote-Desktop, S-13 echte Sperre der Zwischenablage,
  S-17 Zwischenablageverlauf, Aussehen und Lesbarkeit der Oberfläche) bleiben **"nicht geprüft"** und werden dem Nutzer
  genannt; sie werden nicht stillschweigend gestrichen. Die `sichtpruefung.md` wird um den Tresor und die neuen Knöpfe
  ergänzt oder ausdrücklich als überholt gekennzeichnet (der Nutzer muss sie nicht abarbeiten).
- **AK-55 (Schwachstellenprüfung der Fremdbibliothek).** Vor der Weitergabe ist der OWASP-Dependency-Check gelaufen, mit
  dem Ergebnis "keine Befunde ab CVSS 7", **oder** der Bericht sagt "nicht geprüft: vom Berechtigungssystem gesperrt".
  Die Sperre wird nicht umgangen; Entscheidung E-2.

## Einordnung der übrigen bekannten Punkte (Punkt 7 der Mängelliste)

Gesichtet habe ich die Nachträge der `architektur.md` von `eigene-begriffe`, `tresor-grundlage` und
`server-hosts-erkennung`, die G-Listen von `geheimnisse-erkennung`, `server-hosts-erkennung` und `eigene-begriffe`, die G-Liste
und Anleitung des Tresors, die Profil-Anleitung und `README.md`. Nicht vollständig gelesen habe ich die G-Listen der
KV-Features und von `datum-und-kontextvorrang`; sie sind in `README.md` zusammengefasst.

| Punkt | Herkunft | Einordnung | Wo es in diesem Feature steht |
|-------|----------|------------|-------------------------------|
| Oracle-Passwort bleibt im Klartext bei `sqlplus` mit drei oder mehr Optionen und bei ganz in Anführungszeichen gesetzter Verbindungsangabe | `server-hosts-erkennung` T-5, Punkt 5 | **echte Lücke im Schutz**, Fehler in einem bestehenden Erkenner, gehört nicht in dieses Feature | AK-42 (muss in der Anleitung stehen); Empfehlung E-4 |
| Derselbe erkannte Wert an zweiter Stelle wird nicht mitgezogen (G-13, G-3 und Leak-Check aus Plan.md Kap. 7) | `server-hosts-erkennung`, `geheimnisse-erkennung` | echte Lücke, Feature 8 der Übersicht | AK-42 (5), Empfehlung zur Reihenfolge |
| Passwörter ohne Kontextwort, nur Buchstaben, nur Ziffern (G-1, G-2) | `geheimnisse-erkennung` | bewusste Grenze (sonst viele Fehlalarme) | AK-42 (4) |
| Benutzerkennungen in Verbindungen bleiben (`User Id=`, `scott/`) | `server-hosts-erkennung` T-7 | gehört zu Feature 4 | AK-42 (6), AK-46 (d) |
| Server-Grenzen G-2 bis G-4, G-6, G-7, G-12, G-16 bis G-18 | `server-hosts-erkennung` | bewusste Grenzen, mit Profil abfangbar | In der Profil-Anleitung beschrieben; Erste Schritte verweist (AK-39) |
| Kurze IPv6-Formen (G-8) fehlen in der Grenzenliste | `server-hosts-erkennung` T-7 | Dokumentationslücke | AK-46 (d) |
| Eigene Begriffe G-1 bis G-12 | `eigene-begriffe` | bekannt, in der Anleitung beschrieben | AK-42 und Verweis |
| Tresor G-1 bis G-18 (vergessenes Passwort, kein Sperren während der Sitzung, je Rechner ein Tresor, PBKDF2) | `tresor-grundlage` | bewusste Grenzen, für Anwender relevant: G-4, G-10, G-12 | AK-39, AK-42 (8) |
| Auto-Lock, zeitgesteuertes Leeren der Zwischenablage, Leak-Check | Plan.md Kap. 7, 11 | nicht umgesetzt | AK-42 (5), (8) |
| Dateien und Screenshots | Plan.md Kap. 9 | nicht umgesetzt | AK-42 (7), Abgrenzung |
| Arzt-/Patientennamen, ICD-10, Geburtsdaten | Plan.md Kap. 6, ruhende KV-Themen | ruhen | AK-42 (3) |
| Kontextvorrang (Teil B von `datum-und-kontextvorrang`) | Übersicht, Abschnitt 3 | zurückgestellt | Abgrenzung |
| doppeltes Lesen, doppelte Fehlerdialog-Logik | reviewer | bewusst nicht behoben | AK-9 |

## Bewertung: Ist der Einsatz ohne automatische Namen- und Telefonerkennung vertretbar?

**Ehrliche Antwort: Ja für einen Pilot mit klaren Regeln, nein für eine breite Einführung ohne Hinweis.**

- **Tatsachen.** Namen von Meldern und Bearbeitern und Rufnummern stehen in fast jedem Ticket. Es sind personenbezogene
  Daten, und Namen sind in der Praxis die häufigste Lücke. Das Programm schützt sie heute nur, wenn die Anwenderin sie
  selbst markiert. Das Markieren ist einfach (Wort markieren, Strg+M) und schützt **jedes** Vorkommen derselben
  Zeichenfolge. Die Rufnummer lässt sich als eine Zeichenfolge markieren. Konten, Rollen, Gruppen, Server, Datenbankobjekte
  und Programmnamen sind dagegen schon mit dem Profil (organisationsweit) oder gemerkten Begriffen (persönlich)
  abdeckbar. Was das Profil **nicht** kann, sind genau die Namen und die Telefonnummern.
- **Warum vertretbar.** Plan.md Kap. 2 sagt "der Mensch entscheidet". Das Programm ist dafür gebaut: Es zeigt den
  Text für die KI vor dem Kopieren, listet Funde, und manuelles Markieren ist Teil des Ablaufs. Ein Programm, das
  Namen **nicht** rät, hat keine Fehlalarme dort (die Leitlinie sagt: Fehlalarme sind fast so schädlich wie Lücken).
- **Warum nicht ohne Bedingungen.** Der Mensch vergisst. Kein Werkzeug fängt eine übersehene Stelle auf. Deshalb gelten
  drei Bedingungen: (1) die Prüfliste (AK-43) und der Hinweis im Programm (AK-44), (2) ein kleiner Kreis (Pilot) mit
  Kolleginnen und Kollegen, die die Grenzen kennen, (3) eine freigegebene Ziel-KI (organisatorisch, nicht Teil dieses
  Features).
- **Empfehlung, was wann kommt.** *Vor dem Pilot:* nichts Neues am Erkenner, nur dieses Feature. *Direkt nach dem Pilot
  (oder schon währenddessen):* (1) **Telefonnummern** (Feature 6): klein, organisationsunabhängig, wenig Fehlalarme, schließt
  eine der zwei größten Lücken. (2) **Die Oracle-Passwortlücke** (E-4): klein, aber Passwörter sind das Gefährlichste im
  Klartext. (3) **Mitziehen gleicher Werte** (Feature 8): macht aus "ein Fund" "alle Vorkommen" und beseitigt die Lücke "derselbe
  Wert an zweiter Stelle". *Später und nur nach den Rückmeldungen des Pilots:* (4) Personennamen (Feature 7: größte Lücke,
  aber höchstes Fehlalarm-Risiko; zuletzt und mit engster Regel), (5) Konten, Rollen, Gruppen (Feature 4) und
  Datenbankobjekte (Feature 5): das Profil kann sie heute schon abdecken, ein eigenes Feature bringt wenig. Diese
  Reihenfolge ändert die der Übersicht (4, 5, 6, 7, 8) und begründet sich mit dem Nutzen für den Pilot; sie gilt erst, wenn
  der Nutzer zustimmt.

## Abgrenzung

Nicht Teil dieses Features:

- **Neue Erkenner und Änderungen an bestehenden Erkennern** (Features 4 bis 8 der Übersicht, Behebung der Oracle-
  Passwortlücke, Telefonnummern, Personennamen, Mitziehen). Auch keine neue Regel im Profilformat.
- **Verarbeitung von Dateien (Word, Excel, PDF) und Screenshots** (Plan.md Kap. 9, Roadmap v0.3 und v0.4).
- **Ein Installationspaket mit eigener Java-Laufzeit** oder ein Installer (Plan.md Kap. 4, jpackage). Offen nur als
  Entscheidung E-1.
- **Code-Signatur, SBOM, Freigabeunterlagen für DSB, ISB, Personalrat, Beschaffung und die Freigabe der Ziel-KI**
  (Plan.md Kap. 12). Das Feature macht das Programm technisch einsetzbar; die organisatorische Freigabe in der KV ist
  Sache der KV und nicht von diesem Feature erledigt (Offene Fragen).
- **Auto-Lock, zeitgesteuertes Leeren der Zwischenablage, Leak-Check, Passwort-Wiederherstellung** (nicht umgesetzt, bleibt
  nicht umgesetzt; steht in AK-42).
- **Änderungen an `ConflictResolver`, `Pseudonymizer`, `Reidentifier`, `Finding`, `FindingType`, Platzhalter-Syntax,
  Konfidenzwerten, KV-Erkennern.**
- **Teil B von `datum-und-kontextvorrang`** (Kontextvorrang).
- Eine Verteilung über Software-Verteilung, ein Update-Verfahren, Telemetrie oder eine Rückmeldefunktion im Programm
  (Netz verboten; Rückmeldungen laufen außerhalb, ohne Klartext).
- Linux und macOS.

Die Umsetzung der Doppel-Logik (AK-9) ist ausdrücklich ausgenommen.

## Bezug zu Plan.md

- Kap. 2: Grundprinzipien (offline, keine KI, der Mensch entscheidet, umkehrbar, strukturerhaltend). Der Hinweis im Programm
  (AK-44), die Prüfliste (AK-43) und die Einsatzgrenzen (AK-42) setzen "der Mensch entscheidet" um.
- Kap. 3 und 10: Ablauf und Oberfläche (Hauptprobe, Statuszeile, Fokus, Tastatur).
- Kap. 4 und 14: Technologie und Roadmap (jpackage nur als Entscheidung E-1; Fremdbibliotheken nach Nachtrag vom
  24.11.2026).
- Kap. 11: Sicherheit (kein Netzwerk-Code, kein Klartext in Logs, Tresor als einzige Schreibstelle, nicht umgesetzte Punkte).
- Kap. 12: Compliance (nur als Abgrenzung und Offene Frage).
- Kap. 13: Qualitätssicherung (Negativ-/Positivkorpus, Roundtrip, synthetische Testdaten).
- Nachträge vom 24.11. und 04.12.2026 (Schwerpunkt IT-Tickets, Fehlalarm-Leitlinie, Tresor), Übersicht (Referenz-Ticket,
  Reihenfolge der Features).

## Umfangsrahmen

Das Feature ist als **höchstens 6 Tasks** gedacht: (1) Mängel aus Abschnitt A; (2) Auslieferungsordner (Abschnitt B);
(3) Steuerung und Gesamtnachweis der zweiten JVM (Abschnitt C, Hauptprobe); (4) Fehlerfälle und Ersatzprüfungen
(Abschnitt C, Rest); (5) Erste-Schritte-Anleitung, Einsatzgrenzen, Hinweis im Programm, Dokumente (Abschnitt D); (6)
Vergleich alt gegen neu, Prüfbericht (Abschnitte E, F). Die Aufteilung bestimmt der architect.

## Entscheidungen, die der Nutzer treffen muss

Nur diese vier; alles andere ist von mir entschieden (siehe unten) und wird mit der Freigabe bestätigt.

- **E-1 Java 21 auf dem Zielrechner voraussetzen, oder eine eigene Laufzeit mitliefern?** Empfehlung: **voraussetzen**
  (heutiger Stand; `SkillShield.cmd` erklärt es und nennt den Befehl; keine neue Bibliothek, kein neues Plugin). Eine
  eigene Laufzeit mitzuliefern bräuchte `jpackage` oder ein weiteres Werkzeug im Build und ist ein eigenes Feature mit
  eigener Freigabe. Offen ist nur, ob die Kollegen Java 21 selbst installieren dürfen (Administratorrechte); das weiß ich nicht.
- **E-2 OWASP-Dependency-Check:** Das Berechtigungssystem sperrt ihn; ich umgehe das nicht. Empfehlung: Sie führen den einen
  Befehl aus README.md einmal selbst aus oder geben ihn frei; sonst steht im Bericht "nicht geprüft" (AK-55).
- **E-3 Pilot vor den Features Telefonnummern und Personennamen?** Empfehlung: **Ja**, mit den drei Bedingungen aus der
  Bewertung (Prüfliste, Hinweis im Programm, kleiner Kreis). Nein hieße: erst Features 6 und 7, dann Einsatz; das
  verschiebt den Einsatz um Wochen und bringt kein Wissen über echte Tickets.
- **E-4 Die Oracle-Passwortlücke** (`sqlplus` mit drei oder mehr Optionen, ganz in Anführungszeichen gesetzte
  Verbindungsangabe) ist seit der Abnahme von `server-hosts-erkennung` bekannt; Behebung "nur auf Wunsch". Empfehlung: als
  kleines eigenes Feature **direkt nach diesem**, nicht davor. Bis dahin steht sie in der Anleitung (AK-42).

## Offene Fragen

### An den Nutzer (nicht blockierend, Annahme steht dabei)

- **OF-1 Zielrechner.** Sind die Kollegen auf normalen Windows-Arbeitsplatzrechnern (Annahme: Windows 10 oder 11, lokaler
  Benutzerordner) oder auf Terminalservern/Citrix? Auf Terminalservern kann der Tresor in einem Profil liegen, das auf
  mehrere Rechner wandert; das ist in der Tresor-Anleitung beschrieben, aber nicht getestet. Wirkt auf AK-16 und die Anleitung.
- **OF-2 Interner Ansprechpartner.** An wen wenden sich Kollegen bei Fragen oder wenn etwas nicht erkannt wurde? Die
  Anleitung braucht einen Namen oder ein Postfach (Platzhalter in der Anleitung, bis es feststeht).
- **OF-3 Freigaben in der KV.** Ist die Ziel-KI freigegeben, sind DSB und ISB einbezogen, ist eine Dienstvereinbarung oder
  Mitbestimmung nötig? Das ist **kein Teil dieses Features** (Plan.md Kap. 12), kann den Einsatz aber verzögern. Kann die KV
  unsignierte Skripte (`SkillShield.cmd`) und JAR-Dateien ausführen (SmartScreen, AppLocker)? Das weiß ich nicht.
- **OF-4 Hinweis im Programm (AK-44).** Das ist eine Annahme von mir aus dem Auftrag "Einsatzgrenzen": Wer die Anleitung nicht
  liest, soll die Grenze sehen. Es ändert die Oberfläche (ein Text). Wenn Sie das nicht wollen, entfällt AK-44; dann
  hängt die Sicherheit allein an der Anleitung.

### An den architect (technisch, keine Fachfrage an den Nutzer)

- **OF-5** Wie wird die echte Oberfläche in der zweiten JVM gesteuert, **ohne** dem Produkt eine Hintertür zu geben (AK-20)?
  Wie wird der Benutzerbereich für den Tresor auf den Probeordner umgelenkt, wenn der Start über `SkillShield.cmd` ohne
  Argumente geschieht (die Tresor-Anleitung nennt die Systemeigenschaft `user.home`, G-13)? Reicht ein Weg ohne Änderung
  des Startskripts?
- **OF-6** Wie entsteht der Auslieferungsordner (und eine ZIP-Datei, falls gewünscht) **ohne** neues Plugin (AK-15)? Wenn
  es nicht geht: Frage an den Nutzer, kein stilles Voraussetzen.
- **OF-7** Wie viele Zeilen über 120 Zeichen gibt es heute in `src/main` (AK-1)? Sind es sehr viele, schlägt der
  architect vor, die Prüfung auf `Sitzung.java` und neue Dateien zu begrenzen und die Zahl im Bericht zu nennen; das
  entscheidet dann der Nutzer.
- **OF-8** Lassen sich "Datenträger voll" (AK-37) und die Links-Tests (AK-38) ohne Administratorrechte an einem echten Fall
  prüfen (virtuelles Laufwerk, Verzeichnisverknüpfung)? Sonst bleibt es "nicht geprüft".
- **OF-9** Welche Zustände der Statuszeile gibt es genau (AK-34)? Der architect leitet die Liste aus dem Code ab und prüft
  an ihr die Breite.
- **OF-10** Ist die Zeitgrenze von 60 Sekunden (AK-4) für die Bildschirm-Tests tragfähig, oder braucht es einen anderen Wert?
  (Annahme von mir.)

### An security (für die Prüfung vorbereitet)

- Das Paket darf keine Geheimnisse, Tresordatei, Testdaten, Berichte oder Quelltext enthalten (AK-12). Das Skript wird
  nicht verändert, außer es ist nötig und geprüft. Die Steuerung der zweiten JVM darf kein Eingangstor schaffen (AK-20).
  Das Referenz-Ticket enthält erfundene, aber passwortähnliche Werte (`Sommer2026!`); sie dürfen nur in Testressourcen
  liegen, nicht im Paket.

## Was ich selbst entschieden habe (Mensch entscheidet die Details nicht)

- Zwei reviewer-Anmerkungen (doppeltes Lesen, doppelte Fehlerdialog-Logik) werden nicht behoben (AK-9), alle anderen
  Mängel schon.
- Das Beispielprofil bekommt nicht den aktiven Namen, damit es nicht ungewollt wirkt (AK-13).
- Die neue Erste-Schritte-Anleitung ist kurz (900 Wörter) und ersetzt die langen Anleitungen nicht (AK-39).
- Die Pflichtliste für das Referenz-Ticket (AK-26) ist die Liste aus der Übersicht, Abschnitt 6, erweitert um die
  Werte, die dort als "heute bleibt stehen" geführt werden.
- Einsatzgrenzen werden an Beispielen belegt, nicht nur behauptet (AK-41, AK-42).
