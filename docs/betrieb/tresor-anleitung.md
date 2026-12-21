# Tresor: Anleitung für Anwenderinnen, Anwender und die IT-Administration

Stand: Feature `tresor-grundlage`. Alle Namen und Beispiele in diesem Dokument sind erfunden. Diese Anleitung gehört
zum Quelltext und wird nicht mit dem Programm ausgeliefert.

## 1. Was der Tresor ist

SkillShield kann sich schützenswerte Inhalte (später zum Beispiel Ihre eigenen Begriffe) **verschlüsselt** auf Ihrem
Rechner merken. Dafür gibt es den Tresor: eine einzige verschlüsselte Datei, die Sie mit einem **Master-Passwort**
öffnen. Ohne das Passwort ist der Inhalt nicht lesbar.

- Der Tresor ist **freiwillig**. Ohne Tresor arbeitet SkillShield genau wie bisher; die Funde und die Ersetzungen sind
  in jedem Zustand des Tresors dieselben wie ohne Tresor.
- Zu Beginn speichert der Tresor noch nichts Eigenes. Dieses Feature liefert die Grundlage: Einrichten, Entsperren,
  Passwort ändern, Zurücksetzen und die verschlüsselte Datei.
- Das Passwort wird **nirgends gespeichert**, auch nicht verschlüsselt und auch nicht als Hinweis. Es gibt keinen
  Schlüssel neben der Datei.
- Am Benutzerort schreibt SkillShield nur diese eine Datei (und kurz eine Zwischendatei daneben). Außerdem schreibt es
  die Datei, die Sie beim Speichern einer bearbeiteten Datei selbst wählen (siehe `Anleitung-Dateien.txt`). Mehr
  schreibt das Programm nie. Das Admin-Profil `skillshield-profil.txt` bleibt eine
  Klartextdatei und ist nicht Teil des Tresors.

## 2. Wo die Datei liegt

- Name: genau `skillshield-tresor.bin`.
- Ort unter Windows: im **lokalen** Benutzerbereich, also `<Benutzerordner>\AppData\Local\SkillShield\skillshield-tresor.bin`
  (im Explorer erreichbar über `%LOCALAPPDATA%\SkillShield`). **Nicht** im Roaming-Bereich (`AppData\Roaming`); der
  Tresor wandert also nicht mit einem Roaming-Profil.
- Ort unter anderen Systemen: `<Benutzerordner>/.local/share/skillshield/skillshield-tresor.bin`.
- Den Ordner `SkillShield` legt das Programm beim ersten Einrichten selbst an. Der Ordner `AppData\Local` (unter anderen
  Systemen `.local/share`) muss schon bestehen; er wird nie angelegt.
- Der Ort hängt **nicht** vom Arbeitsverzeichnis ab, nicht vom Ordner der Programmdatei und nicht von Einstellungen,
  Argumenten oder Eingaben. Es gibt keinen Auswahldialog. Eine Datei gleichen Namens an anderer Stelle wird nie gelesen.
- Die Datei muss eine normale Datei sein, der Ordner ein normaler Ordner: kein symbolischer Link, kein Verbindungspunkt
  (Junction), kein Gerät. Sonst gilt der Tresor als nicht lesbar (Abschnitt 11). Ist `AppData\Local` in einer
  verwalteten Umgebung selbst ein Verbindungspunkt, lässt sich der Tresor dort nicht benutzen (die sichere Richtung).
- **Jeder Benutzer und jeder Rechner hat einen eigenen Tresor** (G-12). Er wird nicht geteilt, nicht abgeglichen und
  nicht synchronisiert. Auf einem anderen Rechner oder unter einem anderen Konto richten Sie einen neuen Tresor ein.

## 3. Was beim Start passiert

Gibt es **keine Tresordatei**, erscheint beim Start **kein Dialog**. Das Programm ist sofort bedienbar, und der Tresor
wird erst eingerichtet, wenn Sie ihn brauchen (Abschnitt 4). Gibt es eine Datei, erscheint nach dem Öffnen des
Hauptfensters ein Dialog über dem Fenster:

| Zustand der Datei | Der Dialog bietet |
|-------------------|-------------------|
| Es gibt keine Datei | kein Dialog |
| Es gibt eine Datei | Passwort eingeben und **Entsperren** oder **Ohne Tresor fortfahren** |
| Die Datei ist nicht lesbar | eine Meldung, dazu **Ohne Tresor fortfahren** oder **Tresor zurücksetzen** |

- **Esc** und das Schließen des Dialogs gelten als „Ohne Tresor fortfahren“. Das Programm bleibt in jedem Fall bedienbar
  und wird nie durch den Dialog blockiert.
- Ohne ausdrückliche Handlung wird **nichts geschrieben**: weder beim Start noch mit „Ohne Tresor fortfahren“, Esc oder
  Schließen. Die Datei, falls vorhanden, bleibt Byte für Byte unverändert.
- Das Passwort ist bei **jedem Start** neu einzugeben. Es gibt keine Einstellung „nicht mehr fragen“ und kein Merken des
  Passworts (G-12).
- Das Entsperren rechnet bewusst etwas länger (Abschnitt 15, G-1). Währenddessen zeigt der Dialog „Bitte warten …“ und das
  Programm friert nicht ein. Auf üblichen Büro-Rechnern dauert es wenige Sekunden oder weniger.

## 4. Tresor einrichten

1. Das Formular „Tresor einrichten“ öffnen: im Menü des Knopfes „Tresor …“ (Abschnitt 8) oder über „Begriff
   merken …“ beziehungsweise „Eigene Begriffe …“, solange es keine Tresordatei gibt. Mit **Abbrechen** oder **Esc**
   schließen Sie das Formular, ohne etwas zu schreiben; der Tresor bleibt „nicht eingerichtet“ und das Programm
   bleibt benutzbar.
2. Das Passwort eingeben und im zweiten Feld wiederholen. Der Knopf „Tresor einrichten“ wird erst frei, wenn beide Felder
   gleich und gültig sind.
3. Danach besteht die Datei, der Tresor ist **entsperrt** und leer, und die Statuszeile zeigt „Tresor entsperrt“.

Kam das Einrichten aus „Begriff merken …“, geht es danach mit der Wahl der Art des Begriffs weiter (nichts wird ohne
Ihre Wahl gemerkt). Kam es aus „Eigene Begriffe …“, öffnet sich danach die (leere) Liste.

Die Datei entsteht nur durch diese Handlung.

## 5. Passwortregeln

- Mindestens **12** und höchstens **128** Zeichen. Ein Zeichen außerhalb der Grundebene (zum Beispiel ein Emoji) zählt als
  ein Zeichen.
- Umlaute, `ß` und Leerzeichen im Inneren sind erlaubt. Ein leeres Passwort oder nur Leerraum wird abgelehnt.
- Es gibt **keine** Regeln zu Sonderzeichen oder Ziffern und **keine** Wörterbuchprüfung (G-3). Wählen Sie ein langes,
  nicht erratbares Passwort, am besten einen Satz, den sonst niemand kennt.
- Die Wiederholung muss zeichengleich sein, auch in der Großschreibung.
- Das Passwort wird vor der Verwendung in die Unicode-Normalform NFC gebracht. Dasselbe Passwort ergibt dadurch auf jeder
  Tastatur und jedem System denselben Schlüssel (zum Beispiel `ü` als ein Zeichen oder `u` plus Trema).
- Die Passwortfelder zeigen Punkte und erlauben **kein Kopieren und kein Ausschneiden**. Einfügen ist erlaubt
  (Passwortmanager). Ein Anzeigeknopf („Auge“) ist abgeschaltet.

## 6. Entsperren

- Mit dem richtigen Passwort ist der Tresor entsperrt und die Statuszeile zeigt „Tresor entsperrt“.
- Ein falsches Passwort (auch ein anderes Groß- und Kleinschreiben, ein Leerzeichen am Ende, ein leeres Feld) ergibt genau
  die Meldung „Passwort falsch oder Tresordatei verändert.“ Der Dialog bleibt offen, die Datei bleibt unverändert. Es gibt
  **beliebig viele Versuche** ohne Sperre (G-7).
- Ein falsches Passwort und eine veränderte Datei lassen sich technisch nicht unterscheiden; deshalb sagt die Meldung beides.

## 7. Passwort ändern, Zurücksetzen, „Ohne Tresor fortfahren“

**Passwort ändern** (nur bei entsperrtem Tresor): Das bisherige Passwort wird erneut abgefragt und geprüft, dann das neue
mit Wiederholung. Es entstehen ein neuer Salt und ein neuer Schlüssel. Bricht etwas ab, gilt das **bisherige** Passwort
weiter. Danach öffnet nur noch das neue Passwort die Datei; alle Einträge bleiben erhalten.

**Tresor zurücksetzen** (immer erreichbar, auch bei nicht lesbarer Datei oder vergessenem Passwort): Zuerst fragt
SkillShield, ob Sie wirklich zurücksetzen wollen; die Vorgabe ist „Abbrechen“. Erst nach Ihrer Bestätigung und einem neuen
Passwort mit Wiederholung wird die alte Datei durch einen **neuen, leeren Tresor** ersetzt. Der alte Inhalt ist danach
unwiederbringlich verloren. Ohne diese Handlung bleibt die Datei unverändert.

**Ohne Tresor fortfahren:** Sie arbeiten in dieser Sitzung ohne Tresor. Es wird nichts geschrieben, die Datei (falls
vorhanden) bleibt unverändert, und die Funde sind dieselben wie sonst. Die Statuszeile zeigt „Ohne Tresor fortgefahren“.
Die Wahl gilt nur für diese Sitzung; beim nächsten Start fragt der Dialog wieder. Für alle Folgen zählt der Zustand wie
„gesperrt“.

## 8. Später in der Sitzung

Die Statuszeile zeigt dauernd den Zustand des Tresors (Abschnitt 11). Daneben steht der Knopf **„Tresor …“** (Tastenkürzel
**Alt+O**). Er öffnet ein Menü mit den Handlungen, die im aktuellen Zustand erlaubt sind; alles ist mit Tastatur
bedienbar (Pfeiltasten, Enter, Esc):

| Zustand | Angebotene Handlungen |
|---------|-----------------------|
| Kein Tresor eingerichtet (optional) | Tresor einrichten … |
| Tresor gesperrt | Tresor entsperren …, Tresor zurücksetzen … |
| Ohne Tresor fortgefahren | Tresor entsperren …, Tresor zurücksetzen … |
| Tresor entsperrt | Passwort ändern …, Tresor zurücksetzen … |
| Tresordatei nicht lesbar | Tresor zurücksetzen … |

Vor dem Anzeigen des Menüs prüft SkillShield die Datei erneut (nur den Aufbau, ohne zu rechnen). Hat ein anderes Programm
sie inzwischen angelegt, gelöscht oder verändert, passt sich das Menü an.

## 9. Beenden und Sperren

- Beim Beenden (Schaltfläche, Schließen-Kreuz, Alt+F4) werden Schlüssel, Passwortreste und entschlüsselte Inhalte aus dem
  Arbeitsspeicher entfernt, soweit das Java erlaubt (G-2). Es bleibt keine Datei mit entschlüsseltem Inhalt zurück.
- Der nächste Start verlangt wieder das Passwort.
- **Während der Sitzung wird nie automatisch gesperrt**, und es gibt kein manuelles Sperren (G-10): Ein entsperrter Tresor
  bleibt bis zum Beenden entsperrt. Sperren Sie den Bildschirm, wenn Sie den Platz verlassen.

## 10. Vergessenes Passwort

**Ein vergessenes Passwort bedeutet: Der Inhalt des Tresors ist verloren.** Es gibt kein Hintertürchen, keine
Wiederherstellung, keinen Hinweis, keinen Notfallschlüssel und keinen Administrator-Schlüssel (G-4). Auch die IT-Administration
kann den Tresor nicht öffnen.

Was Sie tun können: den Tresor **zurücksetzen** (Abschnitt 7). Das ersetzt die Datei durch einen leeren Tresor mit einem
neuen Passwort. Der alte Inhalt bleibt unlesbar. Ohne Zurücksetzen bleibt die alte Datei einfach liegen; Sie können sie auch
von Hand löschen und dann neu einrichten.

## 11. Die Anzeigen der Statuszeile

| Anzeige | Bedeutung |
|---------|-----------|
| Kein Tresor eingerichtet (optional) | Es gibt keine Tresordatei. Das ist normal: Sie brauchen den Tresor nur für eigene Begriffe. |
| Tresor gesperrt | Die Datei ist vorhanden, aber nicht entsperrt. |
| Tresor entsperrt | Die Datei ist mit Ihrem Passwort geöffnet. |
| Tresordatei nicht lesbar | Die Datei ist beschädigt, hat ein unbekanntes Format, ist zu groß oder keine normale Datei. |
| Ohne Tresor fortgefahren | Sie haben in dieser Sitzung ausdrücklich ohne Tresor weitergearbeitet. |

Die Statuszeile zeigt nie einen Inhalt, ein Passwort, einen Namen oder einen Pfad.

## 12. Alle Meldungen

Es gibt genau diese Meldungen. Keine nennt ein Passwort, einen Inhalt, einen Namen, eine Zahl oder einen Pfad (der feste
Dateiname darf stehen).

| Meldung | Wann |
|---------|------|
| Das Passwort ist zu kurz (mindestens 12 Zeichen). | Das Passwort hat weniger als 12 Zeichen. |
| Das Passwort ist zu lang (höchstens 128 Zeichen). | Das Passwort hat mehr als 128 Zeichen. |
| Bitte ein Passwort eingeben (nicht nur Leerzeichen). | Das Feld ist leer oder enthält nur Leerraum. |
| Die Wiederholung stimmt nicht mit dem Passwort überein. | Passwort und Wiederholung sind nicht zeichengleich. |
| Passwort falsch oder Tresordatei verändert. | Das Passwort passt nicht zur Datei, oder die Datei wurde verändert. |
| Tresordatei nicht lesbar. | Der Aufbau der Datei ist ungültig (Kennung, Version, Länge, Größe, Link, Ordner). |
| Tresor wurde verändert, bitte neu entsperren. | Ein anderes Programm hat die Datei inzwischen so verändert (zum Beispiel das Passwort geändert), dass Ihr Schlüssel nicht mehr passt. Es wurde nichts geschrieben; der Zustand ist „gesperrt“. |
| Tresordatei nicht mehr vorhanden. Bitte den Dialog schließen und den Tresor neu einrichten. | Die Datei wurde nach dem Entsperren gelöscht oder verschoben. Schließen Sie den Dialog und richten Sie den Tresor neu ein. |
| Der Tresor wurde nicht eingerichtet. | Sie haben das Einrichten aus „Begriff merken …“ oder „Eigene Begriffe …“ abgebrochen. Es wurde nichts geschrieben und nichts gemerkt (die Meldung endet dann mit „Nichts gemerkt.“). |
| Der Tresor wurde nicht gespeichert, es wurde nichts verändert. Prüfen Sie Schreibrechte und freien Speicherplatz im Ordner für Anwendungsdaten Ihres Benutzerkontos oder fragen Sie die IT-Betreuung. Das Programm bleibt benutzbar, auch ohne Tresor. | Das Schreiben ist gescheitert (kein Schreibrecht, Datenträger voll, Ordner nicht anlegbar, Ersetzen nicht möglich). Die Datei ist unverändert, der Zustand bleibt. Der Ordner für die IT-Betreuung ist `%LOCALAPPDATA%\SkillShield`; dort liegt die Datei `skillshield-tresor.bin`. Die Meldung selbst nennt keinen Pfad. |
| Das Passwort wurde nicht geändert, das bisherige gilt weiter. | Zusatz zur Meldung „Der Tresor wurde nicht gespeichert“ beim Passwortwechsel. Siehe Abschnitt 13 zu Netzlaufwerken. |
| Tresor zurücksetzen? Der gesamte bisherige Inhalt des Tresors geht unwiederbringlich verloren. Es gibt keine Wiederherstellung. | Frage vor dem Zurücksetzen; die Vorgabe ist „Abbrechen“. |

Im Formular steht jede Fehlermeldung dieser Liste in fetter Schrift und beginnt mit „Fehler: “. Der Satz „Der Tresor bewahrt
Ihre gemerkten eigenen Begriffe verschlüsselt auf diesem Rechner auf.“ steht nur im Formular „Tresor einrichten“, über dem
ersten Feld.

Weitere Texte der Oberfläche: Der Knopf in der Statuszeile heißt „Tresor …“. Die Dialoge und Hauptknöpfe heißen „Tresor
einrichten“, „Tresor entsperren“ mit dem Knopf „Entsperren“, „Passwort ändern“ und „Tresor zurücksetzen“, im Startdialog
dazu „Ohne Tresor fortfahren“; der Titel bei nicht lesbarer Datei lautet „Tresor“. Die Felder heißen „Passwort“, „Passwort
wiederholen“, „Bisheriges Passwort“, „Neues Passwort“ und „Neues Passwort wiederholen“. Die Menüeinträge sind „Tresor
einrichten …“, „Tresor entsperren …“, „Passwort ändern …“ und „Tresor zurücksetzen …“.

## 13. Sicherung, Kopie, Netzlaufwerk

- **Sicherung durch Kopieren:** Sie dürfen die Datei kopieren und sichern. Die Kopie lässt sich mit demselben Passwort
  entsperren.
- **Ältere Stände:** Wird die Datei später durch eine **ältere Kopie** ersetzt, erkennt SkillShield das nicht (G-8): Der
  Tresor öffnet sich mit dem Passwort, das damals galt, und zeigt den damaligen Inhalt. Auch Datensicherungen und
  Volumenschattenkopien („Vorgängerversionen“) enthalten alte Stände der Datei. Ein **geändertes Passwort** schützt diese
  alten Stände nicht nachträglich: Wer eine alte Kopie hat, kann sie mit dem damals gültigen Passwort öffnen. Behandeln Sie
  Sicherungen so vertraulich wie die Datei selbst.
- **Liegengebliebene Zwischendateien:** Beim Speichern entsteht kurz eine Datei `skillshield-tresor.bin.<16 Zeichen aus
  0 bis 9 und a bis f>.neu` im selben Ordner. Nach einem harten Absturz (Prozess beendet, Stromausfall) kann sie liegen
  bleiben. Sie enthält nur Chiffrat und wird beim nächsten erfolgreichen Speichern vom Programm gelöscht. Bis dahin lässt
  sie sich mit dem damals gültigen Passwort öffnen, auch wenn das Passwort inzwischen geändert wurde (G-15). Sie dürfen sie
  von Hand löschen.
- **Benutzerprofil auf einem Netzlaufwerk:** Das ist erlaubt, weil dort nur das Chiffrat liegt. Dann können
  Server-Administratoren und Datensicherungen die Datei lesen und Passwörter **ohne Zeitgrenze** durchprobieren (G-6). Auf
  Netzlaufwerken kommt es deshalb besonders auf ein langes Passwort an. Außerdem gilt: Eine Umbenennung kann beim Server
  gelingen, während Ihr Rechner einen Fehler meldet. Dann steht „Der Tresor wurde nicht gespeichert“ und „Das Passwort
  wurde nicht geändert, das bisherige gilt weiter“, obwohl schon das **neue** Passwort gilt. Meldet der Tresor nach einer solchen Meldung „Passwort falsch oder
  Tresordatei verändert“, versuchen Sie das **neue** Passwort.

## 14. Das Dateiformat (Version 1) und die unabhängige Gegenprobe

Das Format ist so beschrieben, dass jeder es mit eigenen Mitteln prüfen kann. Alle Zahlen sind vorzeichenlos, das
höchstwertige Byte steht zuerst.

| Offset | Länge | Feld | Inhalt |
|--------|-------|------|--------|
| 0 | 8 | Kennung | die ASCII-Zeichen `SKSHTRES` (53 4B 53 48 54 52 45 53) |
| 8 | 2 | Formatversion | 00 01; jeder andere Wert ist „nicht lesbar“ |
| 10 | 1 | Verfahren | 01 = PBKDF2-HMAC-SHA-256, Schlüssel 32 Byte, AES-256-GCM, Tag 128 Bit |
| 11 | 4 | Iterationszahl | 100000 bis 1000000 (beide einschließlich); beim Einrichten 1000000 |
| 15 | 16 | Salt | zufällig; neu bei Einrichten, Passwort ändern und Zurücksetzen |
| 31 | 12 | Nonce | zufällig; bei jedem Schreiben neu |
| 43 | 4 | Chiffratlänge L | gleich Dateigröße minus 47; 16 bis 1049185 |
| 47 | L | Chiffretext und Tag | AES/GCM/NoPadding; die letzten 16 Byte sind der Tag |

Der **Kopf** sind die Bytes 0 bis 46 (47 Byte). Die kleinste gültige Datei hat 63 Byte, ein leerer Tresor 64 Byte, die
größte gültige Datei 1049232 Byte. Gelesen wird nie mehr als 1049600 Byte (1 MiB plus 1 KiB) plus ein Byte.

**Prüfreihenfolge beim Lesen:** zuerst nur der Aufbau, ohne zu rechnen (Größe, Kennung, Version, Verfahren, Iterationszahl
im Bereich, Chiffratlänge); jeder Verstoß ist „Tresordatei nicht lesbar.“ Erst danach wird der Schlüssel abgeleitet und mit
GCM geprüft; scheitert die Prüfung, ist es „Passwort falsch oder Tresordatei verändert.“ Eine veränderte Datei kann das
Programm deshalb nie minutenlang beschäftigen oder auf eine schwache Ableitung herabstufen.

**Gegenprobe mit eigenen Mitteln (JDK genügt):**

1. Passwort in Unicode-Normalform NFC bringen. Schlüssel ableiten mit `SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")`
   und `PBEKeySpec(passwort, salt, iterationen, 256)`: Salt und Iterationszahl stammen aus dem Kopf (Bytes 15 bis 30 und
   11 bis 14). Das JDK wandelt die Zeichen des Passworts dabei in UTF-8.
2. Mit `Cipher.getInstance("AES/GCM/NoPadding")` und `GCMParameterSpec(128, nonce)` (Nonce: Bytes 31 bis 42) im
   Entschlüsselungsmodus arbeiten. Als zugehörige Daten (`updateAAD`) den **ganzen Kopf** (Bytes 0 bis 46) angeben; die
   Eingabe sind die Bytes ab 47 bis zum Dateiende (Chiffretext und Tag).
3. Der Klartext besteht aus: einem Byte mit der Zahl n der Einträge (0 bis 16); danach je Eintrag ein Byte Namenslänge k
   (1 bis 32), k Byte Name (ASCII, `a` bis `z`, danach auch `0` bis `9` und `-`), vier Byte Datenlänge d und d Byte Daten.
   Die Einträge stehen nach Name aufsteigend, ohne doppelte Namen; die Summe aller d ist höchstens 1048576. Ein leerer
   Tresor ist der Klartext `00`.

Jede Änderung eines einzelnen Bytes der Datei (Kopf, Salt, Nonce, Chiffretext, Tag), jedes Abschneiden und jedes Anhängen
macht das Entschlüsseln unmöglich: Die Kopfangaben sind durch GCM mitgeschützt. Ein Test des Projekts entschlüsselt eine
vom Tresor geschriebene Datei mit einer unabhängig geschriebenen Referenz auf genau diesem Weg.

## 15. Bekannte Grenzen

Der Tresor ist kein Rundumschutz. Diese Grenzen sind Absicht oder unvermeidlich und je durch einen Test festgehalten.

**G-1 PBKDF2 statt Argon2id.** Das Verfahren ist PBKDF2 mit HMAC-SHA-256 und 1000000 Iterationen. Es kommt ohne neue
Bibliothek aus dem JDK. Es ist nicht speicherhart: Wer die Datei besitzt, kann mit Grafikkarten Passwörter schneller raten
als bei Argon2id. Dagegen helfen die hohe Iterationszahl und ein langes Passwort.

**G-2 Speicher.** Solange der Tresor entsperrt ist, stehen Schlüssel und Inhalt im Arbeitsspeicher. SkillShield
überschreibt Passwörter, Felder und Schlüssel, soweit Java das zulässt, kann aber Kopien im Zwischenspeicher der Laufzeit,
in der Auslagerungsdatei, in einem Speicherabbild oder im Ruhezustand nicht garantiert löschen. Gelesene Inhalte liegen als
Klartext im Speicher, bis sie überschrieben werden. Gegen jemanden mit Zugriff auf den laufenden Rechner (Schadsoftware,
Tastaturmitschnitt, Speicherauslesen) schützt der Tresor nicht.

**G-3 Schwaches Passwort.** Es gibt nur die Mindestlänge 12. Ein schwaches, aber langes Passwort wird angenommen.

**G-4 Vergessenes Passwort ist verloren.** Es gibt keine Wiederherstellung (Abschnitt 10).

**G-5 Die Datei ist als Tresor erkennbar.** Name, Kennung, ungefähre Größe und Änderungszeit sind sichtbar. Die Zahl und die
Namen der Einträge nicht; die Gesamtgröße nur ungefähr.

**G-6 Kopie und Raten außerhalb des Programms.** Wer die Datei kopiert, kann offline Passwörter raten, ohne Begrenzung der
Versuche. Das betrifft auch Sicherungen, Schattenkopien und Netzlaufwerke (Abschnitt 13).

**G-7 Keine Begrenzung der Fehlversuche im Programm.** Ein Fehlversuch kostet nur die Rechenzeit der Ableitung, es gibt keine
Sperre.

**G-8 Zurückspielen eines älteren Stands.** Eine ältere gültige Kopie derselben Datei mit demselben Passwort wird nicht als
ältere erkannt (Abschnitt 13).

**G-9 Gleichzeitige Programme.** Zwei Programme, die im selben Augenblick schreiben, können dazu führen, dass die Änderung
des einen verloren geht; es gibt keine Sperre zwischen Programmen. Die Datei bleibt dabei immer gültig. **Erweitert:**
„Einrichten“ liest die Datei neu und ersetzt sie dann. Entsteht eine Tresordatei genau zwischen diesem Lesen und dem
Ersetzen (ein zweites Programm richtet im selben Augenblick ein, oder ein Netzlaufwerk meldet kurz „Datei nicht
vorhanden“), wird ein **ganzer vorhandener Tresor** durch den neuen leeren ersetzt. Betroffen ist die Verfügbarkeit
(gemerkte Inhalte gehen verloren), nie die Vertraulichkeit.

**G-10 Kein Sperren während der Sitzung.** Der Tresor bleibt bis zum Beenden entsperrt (Abschnitt 9).

**G-11 Die Iterationszahl wird nicht automatisch erhöht.** Sie steht in der Datei. Eine bestehende Datei behält ihren Wert;
der Standard (1000000) gilt für neu geschriebene Schlüssel beim Einrichten, Passwort ändern und Zurücksetzen.

**G-12 Je Benutzer und je Rechner ein Tresor, Passwort bei jedem Start.** Der Tresor wird nicht geteilt oder
synchronisiert (Abschnitt 2 und 3).

**G-13 Der Ort lässt sich umlenken.** SkillShield liest den Benutzerordner aus der Java-Systemeigenschaft `user.home`. Wer
den Startbefehl oder die Umgebung des Benutzers ändern kann (`-Duser.home`, die Variablen `JAVA_TOOL_OPTIONS`,
`JDK_JAVA_OPTIONS` und `_JAVA_OPTIONS`, die Java-Optionen eines Installationspakets), lenkt den Ort der Datei um. Das setzt
voraus, dass er bereits als dieser Benutzer handelt; dann kann er ebenso Tastatureingaben mitschneiden oder die echte Datei
kopieren (G-2, G-6). Zusätzlich erreicht er damit: Sie sehen „Kein Tresor eingerichtet (optional)“ und richten an einem fremden Ort
einen neuen Tresor ein (die Datei dort ist verschlüsselt, er kann offline raten); oder ein untergeschobener Tresor lässt
sich mit Ihrem Passwort nicht entsperren („Passwort falsch …“) und fällt so auf. Ein Klartextabfluss entsteht dadurch nicht.
Die Umgebungsvariablen `USERPROFILE`, `HOMEDRIVE` und `HOMEPATH` lenken den Ort nicht um.

**G-14 Angleichen des Passworts (NFC).** Enthält das Passwort mindestens ein Zeichen ab U+0300 (kombinierende Zeichen, aber
auch zum Beispiel `€`, griechische oder kyrillische Buchstaben, Emoji), entstehen beim Angleichen bis zu zwei nicht
löschbare Textkopien des Passworts, die bis zur Speicherbereinigung im Speicher bleiben; insgesamt gegebenenfalls mehr
(zum Beispiel wenn die Wiederholung in anderer Normalform kommt und ebenfalls angeglichen wird). Passwörter nur aus
Zeichen unter U+0300 (ASCII, deutsche Umlaute und `ß` als Einzelzeichen, übliche westeuropäische Buchstaben) sind nicht
betroffen. Wählen Sie, wenn möglich, ein solches Passwort.

**G-15 Zwischendatei nach hartem Absturz.** Nach einem Absturz im ungünstigen Augenblick kann eine Zwischendatei liegen
bleiben, bis zum nächsten erfolgreichen Speichern (Abschnitt 13). Sie enthält nur Chiffrat.

**G-16 Pfad oberhalb des Elternordners und Rennen zwischen Prüfen und Öffnen.** Der Pfad oberhalb von `AppData\Local`
wird nicht geprüft. Wird der Tresorordner **nach der Prüfung** gegen einen Verbindungspunkt getauscht, entsteht die
Zwischendatei am Ziel des Punkts, eine dort liegende `skillshield-tresor.bin` wird ersetzt, und Reste mit dem Namensmuster
der Zwischendatei werden dort gelöscht. Das setzt Schreibrecht im Benutzerprofil voraus (also dass jemand bereits als dieser
Benutzer handelt) und betrifft nur Chiffrat.

**G-17 Windows: Rechte werden geerbt, nicht gesetzt.** Die Datei trägt die Rechte des Benutzerbereichs (Benutzer, SYSTEM,
Administratoren). SkillShield setzt keine eigenen Zugriffsrechte. Unter anderen Systemen sind Ordner `700` und Datei `600`.

**G-18 Der Ordner wird nach dem Ersetzen nicht gesichert.** Bei einem Stromausfall im ungünstigen Augenblick ist die Datei
entweder der alte oder der neue Stand, nie ein halber.

## 16. Hinweise für Administratoren

- **Keine zentrale Wiederherstellung.** Es gibt keine Möglichkeit, einen Tresor ohne das Passwort zu öffnen (G-4). Planen
  Sie keinen Notfallweg, den es nicht gibt.
- **Die Datei gehört nicht in Roaming oder Cloud.** Verschieben Sie `skillshield-tresor.bin` nicht in Roaming-Profile,
  Cloud-Ordner oder Synchronisationsdienste und leiten Sie `AppData\Local\SkillShield` nicht um. Sie behandeln sonst
  vertrauliches Chiffrat wie gewöhnliche Daten (G-6) und riskieren zwei Stände derselben Datei (G-8, G-9).
- **Sicherungen** der Benutzerprofile enthalten die Datei samt alter Stände (Abschnitt 13) und sind entsprechend zu
  behandeln.
- **Kein Zugriff nötig.** Die Datei wird nur vom Programm im Benutzerkontext gelesen und geschrieben. Programmdatei,
  Startskript und Auslieferungsordner enthalten nie eine Tresordatei.
- **Netzwerk:** Das Programm greift im Zusammenhang mit dem Tresor auf kein Netzwerk zu.
