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
- **Auslieferung:** Der Build erzeugt den Auslieferungsordner `skillshield-app/target/SkillShield` aus dem geprüften
  Stand. Java 21 wird auf dem Zielrechner vorausgesetzt; ein Installationspaket gibt es nicht.
- **Weiterhin nicht umgesetzt:** Leak-Check, Datei-Import und -Export, Screenshots/OCR, Installationspaket, Sperre
  nach Zeit, Erkennung von Personennamen und Telefonnummern. Das Programm weist im Bereich „Text für die KI“ darauf
  hin, dass Namen und Telefonnummern nicht automatisch erkannt werden.
- **Offene und nicht geprüfte Punkte** stehen mit je einem Zustand im Prüfbericht von `einsatzreife`.

## Verifikation
- Dokument einmal komplett gegenlesen: alle 15 Kapitel vorhanden, keine Python-Reste.
- Java-Codeskizzen syntaktisch plausibel (records, Interfaces).
- Datei dem Nutzer per SendUserFile zustellen.