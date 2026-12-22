# Plan: Blueprint „SkillShield“ auf Java umschreiben (KV-Version)

## Context
Der Nutzer will den bisherigen Blueprint (Python/PySide6) als **Java-Version** für den Einsatz bei einer
**Kassenärztlichen Vereinigung (KV)**. Das Dokument soll so aufgebaut sein, dass es Entwicklung UND
Datenschutzbeauftragtem (DSB) / Informationssicherheitsbeauftragtem (ISB) vorgelegt werden kann.
Es gibt keinen bestehenden Code im Arbeitsverzeichnis (`/home/user` ist leer) – reine Dokumentarbeit,
keine Exploration nötig. Offene Fragen aus dem Chat (Java-Version, Clients, UI-Framework, KI-Anbieter)
werden im Dokument als **Annahmen mit Default** + Entscheidungsliste geführt, nicht blockierend.

## Ergebnis
Eine Markdown-Datei `/home/user/BLUEPRINT_SkillShield_Java.md` (vom Nutzer bestätigt).
UI-Standard: **Swing + FlatLaf** (vom Nutzer bestätigt); JavaFX nur als verworfene Alternative erwähnt.

## Gliederung des Dokuments
1. **Zweck & Geltungsbereich** – Problem, Ziel, Abgrenzung (Pseudonymisierung ≠ Anonymisierung, Art. 4 Nr. 5 DSGVO).
2. **Grundprinzipien** – offline, keine KI, Mensch entscheidet, umkehrbar, strukturerhaltend.
3. **Ablauf** – 5 Schritte (Eingabe → Scan → Prüfen → Export → Rückübersetzung) + ASCII-Diagramm.
4. **Technologie-Stack Java** – Temurin 21 LTS, Swing + FlatLaf (Default wegen Barrierefreiheit; JavaFX als Alternative),
   java.util.regex, Tess4J, Apache POI, PDFBox, sqlite-jdbc, JCA AES-256-GCM + Bouncy Castle Argon2id,
   SnakeYAML, Maven, jpackage (App-Image ohne Admin-Rechte), JUnit 5. Tabelle mit Lizenzen.
5. **Architektur** – Maven-Module (`skillshield-core`, `-io`, `-vault`, `-ui`, `-app`), Paketstruktur,
   zentrale Interfaces als Java-Skizzen: `Recognizer`, `Finding` (record), `Pseudonymizer`, `Reidentifier`, `Vault`.
6. **Erkennungs-Engine** – allgemeine Erkenner (Pfade Win/UNC/Unix, Benutzer, Server/FQDN, IP, URL, E-Mail,
   Secrets/Entropie, IDs, Custom) + **KV-Erkenner** mit Prüfziffernvalidierung:
   LANR, BSNR (KV-Regionalcode), KVNR, IK-Nummer, ICD-10-Codes, Arzt-/Patienten-/Praxisnamen, Geburtsdaten.
   Hinweis: Prüfziffernalgorithmen gegen offizielle KBV-/GKV-Spezifikation verifizieren.
   Konfliktauflösung, Konfidenzstufen, Profile (YAML-Beispiel mit KV-Begriffen).
7. **Pseudonymisierung** – Platzhalter `[[TYP_n]]`, Konsistenz, strukturerhaltende Pfade, Leak-Check.
8. **Prompt-Hülle & Rückübersetzung** – tolerante Platzhaltersuche, Escaping, Bericht, Skill-Ordner/ZIP.
9. **Bilder/Screenshots** – Tess4J-Boxen, Schwärzen, EXIF entfernen; Hinweis Tesseract = lokales neuronales Netz.
10. **Oberfläche** – überarbeitetes Layout inkl. Feedback zum Screenshot: Spaltenköpfe, Checkbox-/Platzhalter-Spalte,
    Primärbutton, „Für KI kopieren“ erst nach Scan aktiv, Empty States, Statusleiste (Tresor/Leak-Check), Tastaturbedienung.
11. **Sicherheit (technisch)** – kein Netzwerk-Code, Tresor, Auto-Lock, Clipboard-Clear, Logs ohne Klartext.
12. **Compliance-Kapitel KV** – DSGVO/Art. 9, DSB/DSFA/VVT, Freigabe der Ziel-KI (AVV, Drittland, KI-Richtlinie, EU AI Act Art. 4),
    BSI IT-Grundschutz (CON.8), Software-Freigabe (SBOM CycloneDX, OWASP Dependency-Check, Lizenzliste, Code-Signing),
    Personalrat (keine nutzerbezogenen Logs), BITV 2.0, Beschaffung bei externer Entwicklung.
    Klarer Hinweis: keine Rechtsberatung.
13. **Qualitätssicherung** – Roundtrip-Tests, Testkorpus mit synthetischen KV-Daten (keine Echtdaten!), Recall/Precision je Typ,
    Fuzzing der Rückübersetzung.
14. **Roadmap** – MVP → v0.2 Tresor/Profile/Leak-Check → v0.3 Dateien → v0.4 Screenshots → v1.0 Paket + Freigabeunterlagen.
15. **Annahmen & offene Entscheidungen** – Java-Version, Client-Umgebung, UI-Framework, KI-Anbieter, interne vs. externe Entwicklung.

## Nachtrag vom 24.11.2026: Prioritätswechsel und Abweichungen vom ursprünglichen Plan

Dieser Abschnitt geht dem Text darüber vor, wo beide sich widersprechen.

- **Einsatzzweck (zu Kap. 1 und 6):** Wichtigster Einsatzzweck ist vorerst die Pseudonymisierung interner
  IT-Tickets und Betriebsdokumentation, nicht die Abrechnung. Die KV-Erkenner LANR, IK, KVNR und BSNR sind
  umgesetzt und bleiben bestehen; ICD-10-Codes, Arzt-/Patienten-/Praxisnamen und Geburtsdaten als eigener
  Typ ruhen.
- **Reihenfolge der Erkenner (zu Kap. 6 und 14):** 1. Passwörter und Geheimnisse, 2. Server, Hosts,
  Datenbank-Verbindungszeichenfolgen, IPv6, 3. Konten, Rollen und Gruppen, 4. Datenbankobjekte,
  5. Telefonnummern und Personennamen, 6. interne Programmnamen. Der genaue Schnitt in Features mit
  Abhängigkeiten steht in `docs/features/uebersicht-it-infrastruktur.md`.
- **Leitlinien (zu Kap. 2 und 7):** Strukturerhaltung hat Gewicht, weil die KI an realistischen Texten lernen
  soll. Fehlalarme sind fast so schädlich wie fehlende Funde: Fachbegriffe, Versionsnummern, Datumsangaben,
  Ticket- und Change-Nummern bleiben stehen. Für IT-Texte ersetzt das die frühere Linie „im Zweifel
  ersetzen“.
- **Profile (zu Kap. 4 und 6):** Die Namenskonventionen für Konten, Rollen, Gruppen, Server und
  Datenbankobjekte sind organisationsabhängig und müssen konfigurierbar sein. SnakeYAML ist eine
  Fremdbibliothek und nicht freigegeben. Beschlossen (Freigabe des Nutzers am 29.11.2026 mit dem Plan
  `docs/features/profil-grundlage/architektur.md`) ist eine einfache Textdatei `skillshield-profil.txt`,
  die mit Bordmitteln des JDK gelesen wird, ohne reguläre Ausdrücke (Übersicht, Abschnitt 5).
- **Stand der Umsetzung (zu Kap. 14):** Erkennungskern für Pfade, URLs, E-Mail, IPv4 und die vier
  KV-Nummern; Pseudonymisierung und Rückübersetzung; Oberfläche (Swing + FlatLaf) mit Scan, Prüfen,
  Markieren von Hand, Kopieren und Rückübersetzen; startbare JAR mit Startskript. Noch nicht umgesetzt:
  Tresor, Profile, Leak-Check, Datei-Import/-Export, Screenshots/OCR, Installationspaket.
- **Fremdbibliotheken (zu Kap. 4):** Bisher ist nur FlatLaf im Produkt. Jede weitere Bibliothek braucht
  die ausdrückliche Freigabe des Nutzers.

## Nachtrag vom 04.12.2026: Tresor (Feature `tresor-grundlage`)

Dieser Abschnitt geht dem Text darüber vor, wo beide sich widersprechen (insbesondere Kap. 4, 5 und 11). Fachliche
Grundlage sind `docs/features/tresor-grundlage/anforderung.md` und `architektur.md`, die Anleitung für Anwender und
Administratoren ist `docs/betrieb/tresor-anleitung.md`.

- **Verfahren (zu Kap. 4 und 11):** Der Tresor verwendet **PBKDF2 mit HMAC-SHA-256** (`PBKDF2WithHmacSHA256`, 256 Bit
  Schlüssellänge) zur Schlüsselableitung und **AES-256-GCM** (128-Bit-Tag) zur Verschlüsselung, beides ausschließlich
  mit Bordmitteln des JDK. **Argon2id und Bouncy Castle entfallen.** Begründung: Argon2id gibt es im JDK nicht; es
  bräuchte eine neue Fremdbibliothek (Bouncy Castle), und jede Fremdbibliothek braucht die ausdrückliche Freigabe des
  Nutzers (Nachtrag vom 24.11.2026), die nicht erteilt ist. Die Iterationszahl steht in der Datei (gelesen werden nur
  Werte von 100 000 bis 1 000 000) und beträgt beim Einrichten, Passwortändern und Zurücksetzen 1 000 000. Die
  Mindestlänge des Passworts (12 Zeichen) gleicht die fehlende Speicherhärte nur teilweise aus. Das ist als bekannte
  Grenze G-1 festgehalten.
- **Benannte Ausnahme vom Grundsatz „das Programm schreibt nie eine Datei“ (zu Kap. 11):** Das Programm schreibt genau
  **eine** Datei, die Tresordatei `skillshield-tresor.bin` im lokalen Benutzerbereich (Windows:
  `%LOCALAPPDATA%\SkillShield`, nie im Roaming-Bereich), dazu kurz eine eigene Zwischendatei im selben Ordner und
  einmalig den Ordner selbst. Es geschieht nur auf ausdrückliche Handlung der Anwenderin (Einrichten, Passwort ändern,
  Zurücksetzen); beim Start, mit „Ohne Tresor fortfahren“ und beim Beenden wird nichts geschrieben. Es gibt genau eine
  Schreibstelle und genau eine Lesestelle im Produkt, beide per Wächtertest bewacht, und die Ablage am Benutzerort wird
  im Produkt genau einmal geholt (Startklasse). Das Admin-Profil `skillshield-profil.txt` bleibt eine Klartextdatei
  und nicht Teil des Tresors.
- **Weiterhin nicht umgesetzt (zu Kap. 11):** Sperre nach Zeit (Auto-Lock), manuelles Sperren während der Sitzung,
  Löschen der Zwischenablage zeitgesteuert (Clipboard-Clear), Passwort-Wiederherstellung jeder Art.
- **Stand der Umsetzung (zu Kap. 14):** Der Tresor ist als Grundlage umgesetzt (Einrichten, Entsperren, Passwort ändern,
  Zurücksetzen, Statuszeile und Dialoge, Sperren beim Beenden). Er speichert noch keine Inhalte; sie folgen mit dem
  Feature `eigene-begriffe`. Die Zuordnungstabellen der Pseudonymisierungen (Kap. 7 und 11) werden nicht im Tresor
  gespeichert.

## Nachtrag vom 07.12.2026: Stand der Umsetzung (Feature `einsatzreife`)

Dieser Abschnitt geht dem Text darüber vor, wo beide sich widersprechen (insbesondere die Zeilen „Stand der
Umsetzung“ der Nachträge vom 24.11.2026 und 04.12.2026). Grundlage sind `docs/features/einsatzreife/anforderung.md`,
`architektur.md` und der Prüfbericht `docs/features/einsatzreife/pruefbericht.md`.

- **Umgesetzt (zu Kap. 14):** Tresor (Feature `tresor-grundlage`), Profile als Textdatei `skillshield-profil.txt`
  (Feature `profil-grundlage` und Folgefeatures) und eigene Begriffe, die im Tresor gespeichert werden (Feature
  `eigene-begriffe`). Dazu wie bisher: Erkennungskern, Pseudonymisierung und Rückübersetzung, Oberfläche, startbare
  JAR mit Startskript.
- **Auslieferung (ersetzt am 21.12.2026, siehe den Nachtrag vom 21.12.2026 unten):** Der Build erzeugt den
  Auslieferungsordner `skillshield-app/target/SkillShield` aus dem geprüften Stand. Java 21 wird auf dem Zielrechner
  vorausgesetzt; ein Installationspaket gibt es nicht.
- **Weiterhin nicht umgesetzt:** Leak-Check, Datei-Import und -Export, Screenshots/OCR, Installationspaket, Sperre
  nach Zeit, Erkennung von Personennamen (seit dem Nachtrag vom 10.12.2026 hinter Anrede oder Stichwort umgesetzt,
  siehe dort). Telefonnummern werden seit dem Nachtrag vom 09.12.2026 nur mit
  Stichwort oder `+49`/`0049` erkannt (siehe dort). Der Hinweis im Bereich „Text für die KI“ lautete am 07.12.2026,
  dass Namen und Telefonnummern nicht automatisch erkannt werden; das ist **nicht mehr der Ist-Zustand**, der neue
  Wortlaut steht im Nachtrag vom 10.12.2026.
- **Offene und nicht geprüfte Punkte** stehen mit je einem Zustand im Prüfbericht von `einsatzreife`.

## Nachtrag vom 09.12.2026: Telefonnummern (Feature `telefonnummern-erkennung`)

Dieser Abschnitt geht dem Nachtrag vom 07.12.2026 und dem Text darüber vor, wo sie sich widersprechen (insbesondere die
Aussage „Telefonnummern werden nicht erkannt“ und Kap. 14). Grundlage sind `docs/features/telefonnummern-erkennung/
anforderung.md` und `architektur.md` (mit den Nachträgen zu T-1 bis T-5).

- **Typ und Erkenner (zu Kap. 4 und 6):** Neuer Typ `TELEFON` (Platzhalter `[[TELEFON_n]]`, Beschriftung
  „Telefonnummer“) und ein 13. Erkenner im Standard-Scan, als eigene Lückenstufe hinter den bisherigen Erkennern:
  Bestehende Funde bleiben in jedem Feld unverändert, ein Telefon-Kandidat wird auf die Teile außerhalb aller
  bisherigen Funde zugeschnitten. Kein regulärer Ausdruck, keine Bibliothek, kein Netz- und Dateizugriff.
- **Erkannt werden (D-4 bis D-7, D-9):** Telefon-, Fax- und Mobilnummern mit einem Stichwort aus einer festen Liste
  unmittelbar davor (`Tel.`, `Tel.-Nr.`, `Telefon`, `Telefonnummer`, `Rufnummer`, `Fax`, `Telefax`, `Faxnummer`,
  `Fax-Nr.`, `Mobil`, `Mobilnummer`, `Mobil-Nr.`, `Handy`, `Handynummer`, `Rückruf`, `Rückruf unter`, `erreichbar
  unter`, `Phone`, `Mobile` und einige Schreibvarianten): 6 bis 17 Ziffern, Trenner Leerzeichen, `-`, `/` und die
  Klammerform `(0)`; Konfidenz 0,90, Quelle `telefon-kontext`. Nummern mit `+49` oder `0049` auch ohne Stichwort
  (5 bis 13 Ziffern nach der Landesvorwahl, 0,90, `telefon-landesvorwahl`). Hinter `Durchwahl` und `Nebenstelle` auch
  3 bis 17 Ziffern (0,85, `telefon-durchwahl`). Mit Stichwort sind auch andere Landesvorwahlen ein Fund.
- **Nicht erkannt, Fehlalarmschutz (D-8):** Datum und Uhrzeit hinter einem Stichwort, Ticket-, Incident- und
  Change-Nummern, Versionen, IP-Adressen, Ports, Fehlercodes, Größen, Beträge, Postleitzahlen und IBAN werden nicht
  angefasst. Fehlalarme sind fast so schädlich wie fehlende Funde (Nachtrag vom 24.11.2026); Messung an einem
  Negativkorpus und an 100 000 zufälligen Sätzen je Generator mit 0 Funden.
- **Bekannte Grenzen (Absicht, je als Test `bekannteGrenze…` festgehalten):**
  nationale Nummern ohne Stichwort (G-1); ein Wort zwischen Stichwort und Nummer (G-2); Durchwahlen und Kurznummern
  ohne Stichwort, `110`, `112` (G-3); andere Landesvorwahlen ohne Stichwort (G-4); Nummern in URL, Pfad und
  E-Mail-Adresse gehen im jeweiligen Fund auf (G-5); Spaltenkopf in einer anderen Zeile (G-6); verschiedene
  Schreibweisen derselben Nummer haben verschiedene Platzhalter (G-7); nur die erste Nummer hinter einem Stichwort
  (G-8); Punkt, Komma und Doppelpunkt als Trenner innerhalb der Nummer (G-9); Datum mit Leerzeichen hinter einem
  Stichwort ist ein Fund (G-10); Ziffern hinter dem Fund (G-11); nur Deutsch und Englisch (G-12); eine Zahl hinter
  einem Stichwort, die kein Telefon ist, wird ersetzt (G-13); Stichwort in zerlegter Unicode-Schreibweise (G-14);
  Tabulator oder Zeilenumbruch beendet die Nummer (G-15); Nummer, die mit einer Datumsform beginnt, ist ganz kein Fund
  (G-16); Stichwort mit anderem Bindestrich-Zusatz als `Fax-Nr.` und `Mobil-Nr.` (G-17). Dazu aus der Umsetzung:
  `0049` ohne Trennzeichen und ohne Stichwort wird nicht erkannt (Nachtrag T-3 Nr. 1); `+49` direkt hinter einer
  Ziffer oder einem Buchstaben wird nicht erkannt; bei einem Pfad mit Leerzeichen bleibt der Rest einer Nummer stehen,
  weil der Pfad-Fund am Leerzeichen endet (Nachtrag T-3 Nr. 3); `Tel. <Nummer>, BSNR <Wert>` wird vom BSNR-Erkenner
  geschützt und ist kein Fund vom Typ `TELEFON` (Nachtrag T-4 Nr. 4).
- **Hinweistext (D-13):** `Texte.HINWEIS_VOR_KOPIEREN` lautet: „Prüfen Sie den Text vor dem Kopieren. Namen werden
  nicht automatisch erkannt, Telefonnummern nur mit Stichwort davor (zum Beispiel Tel.) oder mit +49 beziehungsweise
  0049.“ Anleitung (`docs/betrieb/erste-schritte.md`) und `README.md` sagen dasselbe. (Der Satz über Namen darin gilt
  seit dem Nachtrag vom 10.12.2026 nicht mehr; der neue Wortlaut steht dort.)
- **Stand der Umsetzung (zu Kap. 14):** Telefonnummern mit Stichwort oder `+49`/`0049` sind umgesetzt. Weiterhin nicht
  umgesetzt: Personennamen (seit dem Nachtrag vom 10.12.2026 hinter Anrede oder Stichwort umgesetzt), Leak-Check, Datei-Import und -Export, Screenshots/OCR, Installationspaket, Sperre nach
  Zeit. Bekannte Grenze des Builds: Der volle Build ohne Bildschirm ist wegen `LaufzeitUnterLastTest` unter Volllast
  rot (Nachtrag zu T-4 in der Architektur, Nr. 6).

## Nachtrag vom 10.12.2026: Personennamen (Feature `personennamen-erkennung`)

Dieser Abschnitt geht dem Nachtrag vom 09.12.2026, dem Nachtrag vom 07.12.2026 und dem Text darüber vor, wo sie sich
widersprechen (insbesondere die Aussage „Namen werden nicht erkannt“, der Hinweistext `Texte.HINWEIS_VOR_KOPIEREN`
und Kap. 14). Grundlage sind `docs/features/personennamen-erkennung/anforderung.md` und `architektur.md` (mit den
Nachträgen zu T-1 bis T-5) sowie die Messberichte `messung-t1.txt` bis `messung-t6-zusatzfunde.txt` im selben Ordner.

- **Typ und Erkenner (zu Kap. 4 und 6):** Neuer Typ `NAME` (Platzhalter `[[NAME_n]]`, Beschriftung „Personenname“) und
  ein 14. Erkenner im Standard-Scan, als **letzte** Lückenstufe, auch hinter Profil und eigenen Begriffen: Bestehende
  Funde bleiben in jedem Feld unverändert, ein Namens-Kandidat wird auf die Teile außerhalb aller bisherigen Funde
  zugeschnitten (`TextScanner` und `ProfilScanner` ordnen die Stufe ein, die Logik der bisherigen Stufen blieb
  unverändert). Ein Fund je Namensfolge; ersetzt wird nur der Name, Anrede, Doppelpunkt und Satzzeichen bleiben stehen.
  Kein regulärer Ausdruck, keine Bibliothek, kein Netz- und Dateizugriff.
- **Keine Namenslisten (D-2) und kein Mitziehen aus Adressen (D-13):** Weder Vornamen- noch Nachnamenlisten, weder im
  Repository noch im Profil; ohne Wörterbuch ist ein Name im Fließtext nicht von einem anderen großgeschriebenen
  Hauptwort zu unterscheiden. Ein Name in einer E-Mail-Adresse oder einem Konto bleibt im jeweiligen Fund und wird
  nicht an anderer Stelle mitgezogen (das wäre Feature 8, `mitziehen-gleicher-werte`).
- **Erkannt werden (D-3 bis D-10), fünf Quellen:** `name-anrede` hinter `Herr`, `Herrn`, `Hr.`, `Frau`, `Fr.`, `Dr.`,
  `Prof.` (Konfidenz 0,90; Titel dazwischen bleiben stehen) und hinter `Kollege`, `Kollegin` (0,85); `name-rolle`
  hinter 20 Rollenwörtern mit Doppelpunkt oder Gleichheitszeichen (`Melder:`, `Bearbeiter:`, `Ansprechpartner:` u. a.,
  auch gegendert und mit `Nachname, Vorname`; 0,85); `name-von` hinter `gemeldet von`, `erstellt von`, `i. A.`,
  `im Auftrag von` u. a. (auch mit Doppelpunkt; 0,80); `name-signatur` für die Namenszeile unter einer Grußformel wie
  `Viele Grüße` (auch ohne Umlaut geschrieben; 0,80); `name-gruss` für `Hallo Anna,` am Zeilenanfang (0,75). Eine
  Namensfolge hat höchstens zwei Namenswörter (mit Initiale und Partikel). Es gibt keine Stufe „fraglich“.
- **Nicht erkannt, Fehlalarmschutz (D-9):** Kennungen, Zahlen, Datumsangaben, Versionen, Rechtsformen (`GmbH`), kleine
  Wörter und eine feste Ausnahmeliste von 173 Wörtern (Rollen, Teams, Systeme, Ticketwörter, Wochentage, KV-Fachwörter)
  sind kein Name. Gemessen an einem Negativkorpus (531 Sätze und 35 Grenzfälle), einem getrennt geführten Hold-out
  (149 Sätze, einmal gerechnet, nie zum Nachstellen von Regeln benutzt), zwei Generatoren mit je 100 000 Sätzen und
  302 Tickets (455 richtige Funde, 127 freistehende Namen bewusst nicht erkannt): 0 Fehlalarme. Im Bestand der
  Testdaten entstehen 358 Zusatzfunde (355 `name-anrede`, 3 `name-rolle`), dazu drei Zufallstreffer in den
  vollständig gerechneten Generatoren (G-19), alle einzeln geprüft; kein bisheriger Fund änderte sich. Mehrzeit des
  Standard-Scans an der Eingabe von `LaufzeitUnterLastTest` 3,9 % (Median von 7 Läufen je Seite; Grenze 10 %, Ziel
  5 %).
- **Bekannte Grenzen (Absicht, je als Test `bekannteGrenze…` festgehalten):** G-1 freistehende Namen ohne Auslöser;
  G-2 dieselbe Person in verschiedenen Schreibweisen hat verschiedene Platzhalter; G-3 `Nachname, Vorname` ohne
  Rollenwort; G-4 Namen in E-Mail-Adressen und Konten; G-5 `Dein …`, `Ihr …` und Namenszeilen mit Zusatz; G-6
  Schreibweisen (nur Großbuchstaben, innerer Großbuchstabe, Ziffer, zerlegte Umlaute); G-7 Werkzeug-, Produkt-,
  Firmen- und Teamnamen hinter einem Auslöser, die nicht auf der Ausnahmeliste stehen, werden als Name ersetzt; G-8
  Namen auf der Ausnahmeliste bleiben stehen; G-9 Tabellen, Markdown und Folgezeilen; G-10 nur die ersten zwei
  Namenswörter; G-11 kein eigener Schutz für Ärzte und Patienten; G-12 nur deutsche Auslöser und wenige englische; G-13
  andere Auslöserformen (`Herr/Frau …`, `Melder war …`); G-14 weitere Titel; G-15 Leerzeichen, Tabulator oder
  geschütztes Leerzeichen im Namen; G-16 Initiale ohne Namen; G-17 Rest eines Pfads mit Leerzeichen; G-18 zweites
  Wort ab sechs Buchstaben auf `ung`, `heit`, `keit`, `schaft`, `tion`, `tät`, `nis` gehört nicht zum Namen; G-19 ein
  Fachwort außerhalb der Ausnahmeliste hinter einer Anrede wird als Name gelesen (im Bestand 92 Stellen, alle nur in
  den Generatoren der Vorgänger, dazu drei Zufallstreffer in deren vollständigen Läufen mit 100 000 Texten, bei denen
  eine zufällige Kennung auf `dr` oder `hr` endet und ein neuer Satz folgt; dazu die Anmerkung aus dem Nachtrag zu T-2: im Hold-out besteht die Kategorie
  „Auslöser plus Fachwort“ überwiegend aus Wörtern der Ausnahmeliste, ein anderes Fachwort direkt hinter einer Anrede
  ist nicht von einem Namen zu unterscheiden); G-20 ein Nachname ab sechs Buchstaben auf `ung`, `nis` usw. hinter einem
  Vornamen bleibt stehen; G-21 kein Abstand hinter einem Punkt (`Frau Dr.Beispielfrau`); G-22 hinter der Anrede nur
  `von`, `van`, `de`, `ten`, `ter` als Partikel; G-23 Doppelpartikel nur direkt hinter der Anrede; G-24 gegenderte
  Rollenwörter nur mit fünf Endungen; G-25 Komma ohne Leerzeichen nur hinter einem Rollenwort; G-26 zitierter Brief:
  die Namenszeile mit `>` davor ist kein Fund; G-27 drei Namenswörter in der Namenszeile unter einer Grußformel sind kein
  Fund (die Regel „die ersten zwei ersetzen“ erzeugte 396 Fehlalarme im Negativ-Generator und wurde nicht eingebaut).
- **Hinweistexte (D-16):** `Texte.HINWEIS_VOR_KOPIEREN` lautet: „Prüfen Sie den Text vor dem Kopieren. Namen werden nur
  nach Anrede oder Stichwort erkannt (Herr, Melder:), Telefonnummern nur nach Stichwort (Tel.) oder mit +49/0049.“
  `Texte.HINWEIS_ERKENNUNG` und `Texte.LEER_NACH_SCAN` nennen dieselbe Einschränkung für Namen. Anleitung
  (`docs/betrieb/erste-schritte.md`) und `README.md` sagen dasselbe; die Anleitung blieb bei höchstens 900 Wörtern. Die
  Darstellung des Hinweises bei 900 Pixeln Fensterbreite ist ohne Bildschirm gemessen (Umbruch an Leerzeichen), nicht am
  Bildschirm geprüft.
- **Stand der Umsetzung (zu Kap. 14):** Personennamen hinter Anrede oder Stichwort sind umgesetzt. Weiterhin nicht
  umgesetzt: freistehende Namen (bewusst, G-1), Leak-Check, Datei-Import und -Export, Screenshots/OCR,
  Installationspaket, Sperre nach Zeit. Bekannte Grenze des Builds: Der volle Build ohne Bildschirm kann wegen
  `LaufzeitUnterLastTest` unter Volllast rot sein (Nachtrag zu T-4 von `telefonnummern-erkennung`, Nr. 6); der
  Zustand des jeweils letzten Laufs steht im Bericht des Tasks.

## Nachtrag vom 13.12.2026: Datei-Import und -Export, Stufe 1 (Feature `datei-import-stufe1`)

Dieser Abschnitt geht dem Text darüber vor, wo sie sich widersprechen (insbesondere Kap. 3 „Export“, Kap. 4 „Apache
POI“, Kap. 11 „Schreibstellen“ und Kap. 14 „v0.3 Dateien“).

- **Umgesetzt:** Das Programm liest eine vom Anwender gewählte Datei (`.txt`, `.md`, `.log`, `.csv`, `.docx`, `.xlsx`), prüft
  sie mit den vorhandenen Erkennern, speichert sie pseudonymisiert im selben Format und übersetzt eine Datei mit der
  Zuordnung der laufenden Sitzung zurück. Anleitung: `docs/betrieb/dateien-anleitung.md`; Plan und Grenzen G-1 bis G-51:
  `docs/features/datei-import-stufe1/`.
- **Abweichung von Kap. 4:** Apache POI wird in Stufe 1 nicht verwendet. Word und Excel werden mit JDK-Bordmitteln
  gelesen und geschrieben (selbst geprüftes ZIP, `javax.xml.stream`, Positivliste der Dateiteile, Suche im übrigen Text).
  PDF (PDFBox) und Screenshots (Tess4J) folgen als eigene Features (vom Nutzer am 11.12.2026 genehmigt).
- **Zweite Schreibstelle (Kap. 11):** Neben der Tresordatei schreibt das Programm die vom Anwender gewählte Ausgabedatei;
  eine zweite Lesestelle liest die vom Anwender gewählte Datei. Die Regel heißt „genau eine Schreibstelle je Zweck“. Die
  Zuordnung bleibt nur im Arbeitsspeicher (keine Änderung zum Nachtrag vom 04.12.2026).
- **Stand der Umsetzung (zu Kap. 14):** Datei-Import und -Export für Text, Word und Excel sind umgesetzt. Weiterhin nicht
  umgesetzt: PDF, Screenshots/OCR, Leak-Check, Installationspaket, Sperre nach Zeit. Nicht geprüft (ohne Bildschirm und
  ohne Office): das Öffnen der Ausgabe in Word und Excel ohne Reparaturmeldung und die Bedienung am Bildschirm.

## Nachtrag vom 21.12.2026: Installationspaket, Stufe 1 (Feature `installationspaket`)

Dieser Abschnitt geht dem Text darüber vor, wo sie sich widersprechen. Er **ersetzt** die Zeile „Auslieferung“ des
Nachtrags vom 07.12.2026 („Java 21 wird auf dem Zielrechner vorausgesetzt; ein Installationspaket gibt es nicht“; der
alte Satz bleibt dort als ersetzt gekennzeichnet stehen) und die Vereinbarung vom 15.12.2026, dass Tesseract nicht im
Paket liegt, sondern am festen Ort `C:\Program Files\Tesseract-OCR` von der IT installiert wird. Das ist der
ausdrückliche Auftrag des Nutzers vom 21.12.2026. Grundlage sind `docs/features/installationspaket/anforderung.md`,
`architektur.md` und der Prüfbericht `docs/features/installationspaket/pruefbericht.md`.

- **Umgesetzt:** Der Build erzeugt eine ZIP `SkillShield-<Version>.zip` mit einer Prüfsummendatei. Entpackt entsteht
  ein Ordner mit der Java-Laufzeit (`laufzeit`, mit `jlink` aus dem JDK 21), der Texterkennung (`texterkennung`:
  Tesseract 5.4.0 mit `deu` und `eng`, die DLLs und `jnidispatch.dll`), den Lizenztexten, der Lizenzübersicht
  `Lizenzen.txt` und einer `Liesmich.txt` für Anwender. Der Anwender entpackt und doppelklickt `SkillShield.cmd`. Es
  ist weder Java noch eine Installation noch ein Administratorrecht nötig. `SkillShield.cmd` startet nur die Laufzeit
  im Paket und sucht kein anderes Java. Das Programm sucht die Texterkennung nur im Ordner `texterkennung` neben
  `skillshield.jar`.
- **Geändert gegenüber den früheren Nachträgen:** Die Besitzer- und Rechteprüfung der Texterkennung entfällt; geprüft
  werden nur Vorhandensein und Größe der benannten Dateien (G-120). G-124 entfällt. Die Tesseract-Dateien kommen
  nicht ins Git-Repository; nur ein Rechner mit der vorhandenen Installation baut die ZIP.
- **Kein Installer:** Ein echtes Setup (`.exe` oder `.msi`, Startmenü, Deinstallation) mit WiX („Stufe 2“) ist **nicht
  freigegeben** und nicht umgesetzt. Entfernen heißt: den Ordner löschen.
- **Nicht geprüft:** der echte Doppelklick auf einem Rechner ohne Java und ohne Tesseract, die Darstellung am echten
  Bildschirm, die Schwachstellenprüfung der nativen Teile und der Laufzeit und die rechtliche Bewertung der
  Copyleft-Teile im Paket (`libjbig-0.dll`, `libiconv-2.dll`, GCC-Laufzeit, Teile der mingw-w64-Laufzeit). Die
  Weitergabe setzt die Entscheidung des Betreibers dazu voraus. Der Prüfbericht nennt jeden Punkt.

## Verifikation
- Dokument einmal komplett gegenlesen: alle 15 Kapitel vorhanden, keine Python-Reste.
- Java-Codeskizzen syntaktisch plausibel (records, Interfaces).
- Datei dem Nutzer per SendUserFile zustellen.