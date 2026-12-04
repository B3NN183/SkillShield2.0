# Architektur: Tresor-Grundlage (verschlüsselte Ablage je Benutzer, Master-Passwort)

Feature-Kurzname: `tresor-grundlage` (wird vor `eigene-begriffe` gebaut).
Grundlage: `anforderung.md` (D-1 bis D-14, AK-1 bis AK-40, G-1 bis G-12, OF-1 bis OF-9, S-1 bis S-6),
`docs/features/eigene-begriffe/anforderung.md` (Nutzer der Schnittstelle), `Plan.md` (Nachtrag 24.11.2026), Vorbilder
`docs/features/profil-grundlage/architektur.md` (eine Lesestelle, Wächter, Start, Statuszeile, Dialoge) und
`docs/features/server-hosts-erkennung/architektur.md` (Siegel, Umstellregeln, Arbeitsregeln).

**Voraussetzung:** `server-hosts-erkennung` ist vollständig abgenommen (T-7). Der Arbeitsbaum enthält heute noch
nicht übernommene Änderungen dieses Features; T-1 misst erst den Stand nach dessen Abschluss.

Ich kann keinen Code ausführen. Mit **(V)** markierte Aussagen über das Verhalten von JDK, Dateisystem oder
Bestandscode sind Vermutungen aus dem Lesen; T-1 misst sie nach, bevor Produktcode entsteht.

## 0. Zusammenfassung in normaler Sprache

- **Drei Schichten, klar getrennt.** `skillshield-vault` rechnet nur: Dateiformat, Schlüsselableitung (PBKDF2),
  Verschlüsselung (AES-256-GCM), Einträge, Passwortregeln, Zustände. Es öffnet keine Datei. `skillshield-io` enthält
  genau eine Klasse, die die Tresordatei liest, und genau eine, die sie schreibt (atomar), dazu die Ortsbestimmung.
  `skillshield-ui` zeigt Statuszeile und Dialoge, `skillshield-app` verdrahtet beim Start.
- **Nur JDK.** `javax.crypto` (`PBKDF2WithHmacSHA256`, `AES/GCM/NoPadding`), `java.security.SecureRandom`,
  `java.text.Normalizer`, `java.nio.file`. Keine Bibliothek, kein Build-Plugin, keine Netzwerk-API.
- **Ort:** `%USERPROFILE%\AppData\Local\SkillShield\skillshield-tresor.bin`, ermittelt aus der JDK-Angabe `user.home`,
  nicht aus `LOCALAPPDATA` und nicht aus einer eigenen Einstellung. Tests geben einen `@TempDir` vor.
- **Ohne Tresor ändert sich nichts am Scan.** Der Tresor ist in diesem Feature nicht mit dem Scan verbunden. Das
  wird mit eingefrorenen Siegeln über alle Bestandsmengen für jeden der fünf Zustände nachgewiesen; der Kern bleibt
  byte-gleich (Kernsiegel unverändert).
- **Reihenfolge:** erst messen und einfrieren (T-1), dann den Prüfstand mit unabhängiger Referenz bauen (T-2), dann
  Format und Kryptografie (T-3), dann die Zustandsmaschine (T-4), dann Datei-Ein-/Ausgabe mit Wächtern (T-5), dann
  Oberfläche (T-6), zuletzt Start, Spurenfreiheit, Anleitung und Gesamtnachweis (T-7).

## 1. Lösungsansatz

### 1.1 Datenfluss

```
Start (app)                                                    Statuszeile (ui, jederzeit)
-----------                                                    ---------------------------
SkillShieldApp.fensterErzeugen                                 Knopf "Tresor …" (Alt+O) → Menü der erlaubten
  ├─ ProfilDatei.ladenAmAnwendungsort(...)        (unverändert)    Handlungen (Tresor.handlungen())
  ├─ TresorAblage ablage = TresorAblage.amBenutzerort()  (io)      └─ Dialoge.tresorDialog(art) → TresorDialog
  ├─ Tresor tresor = Tresor.oeffnen(ablage::lesen,                      └─ SwingWorker: Tresorbedienung.xyz(char[])
  │                                  ablage::ersetzen)  (vault)              └─ Tresor (vault, synchronized)
  │     └─ liest die Datei einmal, prüft nur die Struktur                        ├─ ablage.lesen()   (io, Lesestelle)
  │        → KEIN_TRESOR | GESPERRT | NICHT_LESBAR                               └─ ablage.ersetzen() (io, Schreibstelle)
  ├─ bauen(..., profil, tresor) → Sitzung, HauptPanel
  ├─ Fenster anzeigen
  └─ invokeLater: panel.tresorStart() → Startdialog (einrichten / entsperren / nicht lesbar)
Beenden: Sitzung.beendenAnfordern() → true → tresor.sperren() (Schlüssel überschrieben) → Felder verwerfen → Ende
```

Der Scan (`Sitzung.scanAnfordern`) liest den Tresor in diesem Feature nicht. Erst `eigene-begriffe` verbindet beides.

### 1.2 Dateiformat Version 1 (OF-2, D-3, AK-15, AK-38)

Alle Zahlen vorzeichenlos, höchstwertiges Byte zuerst (Big Endian).

| Offset | Länge | Feld | Wert und Regel |
|-------:|------:|------|----------------|
| 0 | 8 | Kennung | ASCII `SKSHTRES` = `53 4B 53 48 54 52 45 53` |
| 8 | 2 | Formatversion | `00 01`; jeder andere Wert (auch `00 02`) → „nicht lesbar“ |
| 10 | 1 | Verfahrenskennung | `01` = PBKDF2-HMAC-SHA-256, Schlüssel 32 Byte, AES-256-GCM, Tag 128 Bit; sonst „nicht lesbar“ |
| 11 | 4 | Iterationszahl | 100 000 bis 1 000 000 (beide einschließlich); Standard beim Anlegen 600 000 |
| 15 | 16 | Salt | aus `SecureRandom`; neu bei Einrichten, Passwort ändern, Zurücksetzen; sonst unverändert übernommen |
| 31 | 12 | Nonce | aus `SecureRandom`, bei **jedem** Schreiben neu |
| 43 | 4 | Chiffratlänge L | muss gleich Dateigröße − 47 sein; 16 ≤ L ≤ 1 049 185 |
| 47 | L | Chiffretext ‖ Tag | Ausgabe von `AES/GCM/NoPadding`; die letzten 16 Byte sind der Tag |

- **Kopf = Bytes 0 bis 46 (47 Byte). AAD = der ganze Kopf**, also Kennung, Version, Verfahren, Iterationszahl, Salt,
  Nonce und Länge. Jede Änderung eines Kopfbytes, das die Strukturprüfung besteht, lässt die GCM-Prüfung scheitern
  (AK-18, auch „Iterationszahl auf anderen zulässigen Wert“).
- **Schlüssel:** `PBKDF2WithHmacSHA256`, Passwort in NFC als `char[]`, Salt, Iterationszahl aus dem Kopf,
  Schlüssellänge 256 Bit. **Verschlüsselung:** `AES/GCM/NoPadding`, `GCMParameterSpec(128, nonce)`, `updateAAD(kopf)`.
- **Klartext (Version 1):** Byte 0 = Zahl der Einträge n (0 bis 16); dann je Eintrag: 1 Byte Namenslänge k (1 bis
  32), k Byte Name (ASCII, erstes Zeichen `a`–`z`, weitere `a`–`z`, `0`–`9`, `-`), 4 Byte Datenlänge d, d Byte Daten.
  Einträge nach Name aufsteigend (Bytevergleich), keine doppelten Namen, Summe aller d ≤ 1 048 576, nach dem letzten
  Eintrag kein weiteres Byte. Ein leerer Tresor ist der Klartext `00` (Datei 64 Byte).
- **Grenzen (D-7):** größter Klartext 1 + 16·37 + 1 048 576 = 1 049 169 Byte; größtes Chiffrat 1 049 185; größte
  gültige Datei 1 049 232. Die Lesegrenze ist **1 049 600 Byte (1 MiB + 1 KiB)**; gelesen werden höchstens 1 049 601.
- Die Namen der Einträge stehen nur im Klartext (G-5: die Datei verrät nur Kennung, Parameter und ungefähre Größe).

### 1.3 Prüfreihenfolge beim Lesen (D-4, AK-9, AK-19, AK-21)

1. Ablage: Datei fehlt → `KEIN_TRESOR`. Link, Ordner, Gerät, Lesefehler, Größe > 1 049 600 → `NICHT_LESBAR`.
2. Struktur **ohne Ableitung**: Länge ≥ 63; Kennung; Version = 1; Verfahren = 1; Iterationszahl im Bereich; L =
   Größe − 47; 16 ≤ L ≤ 1 049 185. Jeder Verstoß → `NICHT_LESBAR` („Tresordatei nicht lesbar“).
3. Nur beim Entsperren: Passwort nach NFC kürzer als 12 oder länger als 128 Zeichen → sofort
   `PASSWORT_FALSCH_ODER_VERAENDERT` ohne Ableitung (solch ein Passwort kann nach D-5 nie gesetzt worden sein; die
   Regel ist öffentlich, die Zeitdifferenz verrät nichts).
4. Ableitung mit Salt und Iterationszahl **aus der Datei** (AK-19), dann GCM-Entschlüsselung mit AAD. `AEADBadTagException`
   → `PASSWORT_FALSCH_ODER_VERAENDERT`.
5. Klartext zerlegen; Verstoß (nur bei einer mit gültigem Schlüssel geschriebenen, aber fehlerhaften Datei möglich)
   → `NICHT_LESBAR`.

Nach jedem Fehlschlag wird **nichts geschrieben** (AK-18). Es gibt außer diesen beiden Fehlerergebnissen keine
weitere Unterscheidung nach außen (S-3).

### 1.4 Zustände, Handlungen, Lesen vor Schreiben (D-8, D-10, D-12, OF-9)

Der `Tresor` führt einen **Grundzustand** aus der Datei (`KEIN_TRESOR`, `GESPERRT`, `NICHT_LESBAR`, `ENTSPERRT`) und
den Merker „ohne Tresor fortgefahren“. `zustand()` liefert `ENTSPERRT`, sonst bei gesetztem Merker
`OHNE_TRESOR_FORTGEFAHREN`, sonst den Grundzustand. Im entsperrten Zustand hält er nur: 32 Schlüsselbytes, Salt und
Iterationszahl der Datei. **Er hält keinen entschlüsselten Inhalt**; jedes Lesen eines Eintrags liest und
entschlüsselt die Datei neu (wenige Millisekunden, ohne Ableitung). Das erfüllt D-10 und hält Klartext kurz im
Speicher.

| Grundzustand | `handlungen()` (Statuszeile, AK-8) |
|--------------|------------------------------------|
| KEIN_TRESOR | EINRICHTEN |
| GESPERRT | ENTSPERREN, ZURUECKSETZEN |
| NICHT_LESBAR | ZURUECKSETZEN |
| ENTSPERRT | PASSWORT_AENDERN, ZURUECKSETZEN |

„Ohne Tresor fortgefahren“ ändert die Handlungen nicht (es gilt der Grundzustand). Beim Öffnen des Menüs prüft
`aktualisieren()` die Datei erneut nur strukturell (ohne Ableitung), damit das Menü stimmt, wenn ein zweites
Programm inzwischen eingerichtet oder zurückgesetzt hat.

**Abläufe** (alle unter einer Sperre des Objekts; der Zustand wird zusätzlich in einem `volatile`-Feld
veröffentlicht, damit die Oberfläche `zustand()` ohne Warten lesen kann):

- **Einrichten** (Grundzustand KEIN_TRESOR): Passwortregeln (1.5) → Datei neu lesen; existiert sie inzwischen →
  nichts schreiben, `VERAENDERT`, Grundzustand neu bestimmen → neuer Salt, Ableitung mit der eingestellten
  Iterationszahl → leerer Klartext, neue Nonce → `ersetzen` → `ENTSPERRT`. Scheitert das Schreiben: `NICHT_GESPEICHERT`,
  Zustand unverändert, Schlüssel überschrieben.
- **Entsperren** (GESPERRT oder fortgefahren): 1.3. Erfolg → `ENTSPERRT`, Merker gelöscht. Die Datei wird nie
  geschrieben.
- **Eintrag schreiben / entfernen** (ENTSPERRT): Name und Größe prüfen (vor jeder Ein-/Ausgabe) → Datei neu lesen →
  Struktur gültig, Salt gleich dem gemerkten Salt und GCM mit dem gemerkten Schlüssel erfolgreich? Sonst: nichts
  schreiben, Schlüssel überschreiben, Grundzustand aus der frischen Struktur (meist GESPERRT), Ergebnis `VERAENDERT`
  („Tresor wurde verändert, bitte neu entsperren“, AK-29) → Änderung auf dem frischen Stand → Grenzen (16 Einträge,
  1 MiB) prüfen, sonst `GRENZE_UEBERSCHRITTEN` ohne Schreiben → neue Nonce, gleicher Salt, gleiche Iterationszahl
  (G-11) → `ersetzen`. Das Zeitfenster zwischen Lesen und Ersetzen enthält keine Ableitung (OF-9).
- **Passwort ändern** (ENTSPERRT): neue Passwortregeln → altes Passwort ableiten (Salt und Iterationszahl gemerkt)
  und mit `MessageDigest.isEqual` gegen den gemerkten Schlüssel vergleichen; falsch → `PASSWORT_FALSCH_ODER_VERAENDERT`,
  nichts geschrieben, bleibt entsperrt → neuer Salt, neuer Schlüssel mit der eingestellten Iterationszahl (≈ 1 s) →
  **danach** Datei neu lesen und mit dem alten Schlüssel entschlüsseln (wie bei Eintrag schreiben, sonst `VERAENDERT`)
  → mit neuem Schlüssel und neuer Nonce verschlüsseln → `ersetzen`. Erst nach Erfolg ersetzt der neue Schlüssel den
  alten (alter überschrieben). Bei Fehlschlag gilt das alte Passwort weiter (AK-12, AK-26).
- **Zurücksetzen** (jeder Grundzustand außer KEIN_TRESOR; die Bestätigung holt die Oberfläche): neue Passwortregeln →
  neuer Salt, Ableitung → leerer Klartext → `ersetzen` (ohne den alten Inhalt zu lesen) → `ENTSPERRT`. Ohne Erfolg
  bleibt alles wie vorher.
- **Ohne Tresor fortfahren:** setzt nur den Merker; nichts wird gelesen oder geschrieben.
- **Sperren** (Beenden): Schlüssel, Salt-Kopie überschrieben, Verweise gelöscht, Zustand GESPERRT; danach liefert
  jede Eintragsoperation `GESPERRT` (AK-13).

**Gleichzeitige Programme (G-9):** Zwei Programme können sich bei gleichzeitigem Schreiben eine Änderung
überschreiben; die Datei ist dabei immer ein vollständiger Stand (Zwischendatei mit eigenem Zufallsnamen, 1.7).

### 1.5 Passwort und Schlüssel im Speicher (OF-4, D-5, D-11, AK-4, AK-30)

- Passwörter sind immer `char[]`. Jede öffentliche Methode des `Tresor`, die ein Passwort annimmt, **überschreibt die
  übergebenen Felder auf jedem Weg** (erste Anweisung `try`, Überschreiben im `finally`), auch bei Regelverstoß,
  falschem Passwort, Schreibfehler und Ausnahme.
- **Regeln** (`Passwortregel.pruefen(char[] pw, char[] wdh)`, überschreibt nicht, für die Live-Prüfung der Oberfläche):
  NFC bilden (Kopie) → leer oder nur Leerraum (`Character.isWhitespace` oder `isSpaceChar` je Codepoint) →
  `PASSWORT_LEER`; Codepoints < 12 → `PASSWORT_ZU_KURZ`; > 128 → `PASSWORT_ZU_LANG`; Wiederholung (ebenfalls in NFC)
  nicht zeichengleich → `WIEDERHOLUNG_ABWEICHEND`. Interne Kopien werden überschrieben.
- **NFC:** zuerst `Normalizer.isNormalized(CharBuffer.wrap(pw), NFC)`; dann ist keine Kopie als `String` nötig (die
  üblichen Eingaben mit deutscher Tastatur sind NFC). Nur wenn das Passwort **nicht** in NFC vorliegt, erzeugt
  `Normalizer.normalize` zwangsläufig einen `String` (das JDK bietet keinen anderen Weg); er wird sofort in ein
  `char[]` übernommen und nicht gehalten. Das ist eine Präzisierung von AK-30 (neue Grenze **G-14**, Freigabepunkt 2).
- **Ableitung:** `PBEKeySpec(nfc, salt, iter, 256)` → `generateSecret(spec).getEncoded()` → 32 Byte; danach
  `spec.clearPassword()`, NFC-Kopie überschreiben, `destroy()` am erzeugten Schlüsselobjekt versuchen
  (`DestroyFailedException` wird ignoriert; ob das JDK 21 es unterstützt, misst T-1 (V)).
- **Schlüssel:** genau ein Feld `byte[] schluessel` im `Tresor`; je Ver- und Entschlüsselung ein kurzlebiges
  `SecretKeySpec` (JDK-interne Kopie, G-2). Beim Sperren `Arrays.fill(schluessel, 0)`. Prüfbar über eine
  paketinterne Testmethode, die genau dieses Feld liefert (AK-13).
- **Klartextpuffer** (entschlüsselter Inhalt, serialisierter Inhalt) werden nach Gebrauch überschrieben; gelieferte
  Eintragsdaten sind Kopien.
- **Swing:** nur `JPasswordField.getPassword()`, nie `getText()`; Feld nach jedem Absenden und beim Schließen leeren;
  Kopieren und Ziehen sind bei `JPasswordField` ohne `JPasswordField.cutCopyAllowed = TRUE` gesperrt (V); FlatLaf-
  Anzeigeknopf `JPasswordField.showRevealButton` ausdrücklich `false`. Einfügen bleibt erlaubt (Passwortmanager).
- **Keine Ausgaben:** keine `toString()`-Ausgabe mit Passwort, Schlüssel, Salt, Nonce, Iterationszahl, Namen oder
  Inhalt; Ausnahmen mit festen Texten (`passwort`, `wiederholung`, `name`, `daten`), keine Ursache weitergereicht.

### 1.6 Ort der Datei (OF-1, D-1, AK-2)

- `TresorAblage.amBenutzerort()` (io) liest **genau einmal** `System.getProperty("user.home")`. Ist der Wert leer oder
  kein absoluter Pfad: Ablage ohne Ort (Lesen → nicht lesbar, Schreiben → nicht gespeichert).
- Unterscheidung Windows/andere ohne weitere Systemeigenschaft: Trenner des Dateisystems des Heimpfads
  (`heim.getFileSystem().getSeparator()` ist `\`).
  - Windows: `<user.home>\AppData\Local\SkillShield\skillshield-tresor.bin` (lokal, **nicht** `AppData\Roaming`).
  - andere: `<user.home>/.local/share/skillshield/skillshield-tresor.bin`.
- **Nicht verwendet:** Arbeitsverzeichnis, `LOCALAPPDATA`, `APPDATA`, `USERPROFILE`, eigene Systemeigenschaften,
  Argumente, Eingaben, Einstellungen. Es gibt keinen Weg im Produkt, den Ort über eine SkillShield-eigene Angabe zu
  ändern.
- **Warum `user.home`:** Das JDK bietet keinen anderen Zugang zum Benutzerprofil ohne native Bibliothek. Unter Windows
  ermittelt die JVM `user.home` aus der Windows-Profilangabe und nicht aus der Umgebungsvariablen `USERPROFILE` (V,
  T-1 misst es in einer zweiten JVM). Umlenkbar ist `user.home` nur über die Startbefehlszeile (`-Duser.home=…`) oder
  über die Umgebungsvariablen `JAVA_TOOL_OPTIONS`/`JDK_JAVA_OPTIONS` (V, T-1 misst es). **Ehrliche Grenze G-13:** Wer
  Startbefehl oder Umgebung des Benutzers ändern kann, handelt bereits als dieser Benutzer und kann ebenso einen
  `-javaagent` einschleusen, Tastatureingaben mitschneiden oder die echte Tresordatei kopieren (G-2, G-6). Was er mit
  einem umgelenkten Ort zusätzlich erreicht: (a) der Anwender sieht „Kein Tresor eingerichtet“ und richtet an einem
  fremden Ort einen neuen Tresor ein – die Datei dort ist verschlüsselt, der Angreifer kann offline raten (wie G-6);
  (b) ein untergeschobener Tresor mit bekanntem Passwort lässt sich mit dem echten Passwort nicht entsperren
  („Passwort falsch …“), fällt also auf. Ein Klartextabfluss entsteht dadurch nicht.
- **Roaming-Nachweis:** reiner Pfadtest (Bestandteile `AppData`, `Local`, `SkillShield`; kein `Roaming`), Messung in
  T-1 (berechneter Ordner liegt unter `LOCALAPPDATA` und nicht unter `APPDATA` des Entwicklungsrechners), Nachweis in
  der zweiten JVM (T-7: die Datei entsteht unter `heim/AppData/Local/SkillShield`, nirgends sonst; `LOCALAPPDATA`
  zeigt dort absichtlich auf einen anderen Ordner, der leer bleibt).
- **Im Test ersetzbar:** `TresorAblage.imOrdner(Path ordner)`. Wächter (T-5): Im Produktivcode ruft nur
  `SkillShieldApp` `TresorAblage.amBenutzerort(` auf, genau einmal; `imOrdner(` ruft kein Produktivcode auf; im
  Testcode ruft nur `TresorAblageOrtTest` (reine Pfadberechnung, keine Ein-/Ausgabe) und die zweite JVM von
  `SpurenfreiheitIT` (umgelenktes `user.home`) den Produktort auf.

### 1.7 Lesen und atomares Schreiben (OF-6, D-9, AK-10, AK-23, AK-25 bis AK-28)

`TresorAblage` (io) hält den Ordner und reicht an die zwei Stellen weiter; sie selbst öffnet nichts.

**Lesestelle `TresorLesestelle.lesen(Path ordner)` → `Optional<byte[]>`, wirft `IOException("Tresordatei")`:**
1. Ordner mit `Files.readAttributes(…, NOFOLLOW_LINKS)`: fehlt → leer (kein Tresor); kein normaler Ordner (Link,
   Verbindungspunkt, `isOther`) → Ausnahme.
2. Datei ebenso: fehlt → leer; nicht `isRegularFile` oder `isSymbolicLink` oder `isOther` oder `isDirectory` →
   Ausnahme; Größe > 1 049 600 → Ausnahme **ohne Öffnen**.
3. `Files.newInputStream(datei, READ, NOFOLLOW_LINKS)`, `readNBytes(1 049 601)`; mehr als 1 049 600 gelesen →
   Ausnahme. Paketinterner Einstieg `lesen(InputStream)` für den 1-GiB-Strom (AK-23).
4. Jede `IOException`, `SecurityException`, `RuntimeException` wird zu `IOException("Tresordatei")` ohne Ursache.

**Schreibstelle `TresorSchreibstelle.ersetzen(Path ordner, byte[] inhalt)`, wirft `IOException("Tresordatei")`:**
1. Elternordner des Tresorordners (Windows: `AppData\Local`): muss als normaler Ordner bestehen (NOFOLLOW); er wird
   **nie** angelegt.
2. Tresorordner (NOFOLLOW): fehlt → `Files.createDirectory` (einmalig; unter POSIX mit `rwx------`); vorhanden, aber
   kein normaler Ordner → Ausnahme, nichts verändert (AK-27).
3. Zieldatei (NOFOLLOW): vorhanden, aber keine normale Datei → Ausnahme, nichts verändert.
4. **Reste früherer Abstürze:** Einträge des Tresorordners, deren Name genau `skillshield-tresor.bin.` + 16 Zeichen
   `0`–`9a`–`f` + `.neu` lautet (Prüfung mit Zeichenvergleichen, kein regulärer Ausdruck) und die normale Dateien
   sind (NOFOLLOW), werden gelöscht; höchstens 16 je Aufruf; andere Dateien und Links bleiben unberührt.
5. Zwischendatei `skillshield-tresor.bin.<16 hex aus SecureRandom>.neu` im **selben Ordner**:
   `FileChannel.open(zwischen, CREATE_NEW, WRITE, NOFOLLOW_LINKS)` (POSIX zusätzlich `rw-------`; Windows erbt die
   Rechte des Ordners, G-17). `CREATE_NEW` scheitert, wenn der Name schon existiert (auch als Link). Inhalt in zwei
   Hälften schreiben, `force(true)`, schließen.
6. `Files.move(zwischen, ziel, ATOMIC_MOVE)`. `AtomicMoveNotSupportedException` oder jede andere Ausnahme → Speichern
   gescheitert; **kein Ausweichweg** ohne `ATOMIC_MOVE` (AK-26). Unter Windows ersetzt `ATOMIC_MOVE` ein vorhandenes
   Ziel (V, T-1 misst).
7. `finally`: wurde nicht verschoben, `Files.deleteIfExists(zwischen)` – nur der eigene Name dieses Aufrufs.

Warum Zufallsname statt festem Namen: Bei einem festen Namen könnte ein zweites Programm die gerade geschriebene
Zwischendatei des ersten verschieben, bevor sie vollständig ist (halber Stand). Mit eigenem Zufallsnamen verschiebt
jeder Aufruf nur seine eigene, vollständig geschriebene und gesicherte Datei; das Löschen fremder Reste (Schritt 4)
kann einen gleichzeitigen Schreibvorgang des anderen Programms nur scheitern lassen (Meldung dort), nie halbieren.

**Fehler an jeder Stelle (AK-26, AK-28):** paketinterner Haken `Stoerung` (`void vor(Schritt s) throws IOException`)
mit den Schritten `ORDNER_ANLEGEN`, `ZWISCHENDATEI_ANLEGEN`, `ERSTE_HAELFTE`, `ZWEITE_HAELFTE`, `SICHERN`, `ERSETZEN`;
im Produkt ein leerer Haken. Tests werfen an jedem Schritt (auch `AtomicMoveNotSupportedException` bei `ERSETZEN`,
„Datenträger voll“ als `FileSystemException` beim Schreiben, „kein Schreibrecht“ als `AccessDeniedException`).
Ordner nicht anlegbar: echter Test mit fehlendem Elternordner.

### 1.8 Oberfläche (OF-5, AK-1, AK-3, AK-8, AK-20, AK-34 bis AK-36)

- **Statuszeile:** Die Statusleiste bekommt links ein Teilfeld `statusLinks` mit `statusProfil` (unverändert),
  `statusTresor` (Etikett, `html.disable`) und dem Knopf `tresor` („Tresor …“, Alt+O, zugänglicher Name
  „Tresor-Handlungen“). Texte des Etiketts: „Kein Tresor eingerichtet“, „Tresor gesperrt“, „Tresor entsperrt“,
  „Tresordatei nicht lesbar“, „Ohne Tresor fortgefahren“ (nie Pfad, Name, Zahl, Inhalt).
- **Menü:** Der Knopf öffnet ein `JPopupMenu` mit den Einträgen aus `handlungen()` in fester Reihenfolge:
  „Tresor einrichten …“, „Tresor entsperren …“, „Passwort ändern …“, „Tresor zurücksetzen …“ (Pfeiltasten, Enter,
  Esc). Der Knopf steht in der Tab-Reihenfolge **nach** „Beenden“.
- **Startdialog** (nach dem Anzeigen des Hauptfensters, über `invokeLater`, modal über dem Fenster):
  KEIN_TRESOR → Formular „Tresor einrichten“ mit „Tresor einrichten“ und „Ohne Tresor fortfahren“; GESPERRT →
  „Entsperren“ und „Ohne Tresor fortfahren“; NICHT_LESBAR → Meldung „Tresordatei nicht lesbar.“ mit „Ohne Tresor
  fortfahren“ (Vorgabe) und „Tresor zurücksetzen“. **Esc und Schließen = „Ohne Tresor fortfahren“.** Aus der
  Statuszeile geöffnet heißen die Gegenknöpfe „Abbrechen“; Esc und Schließen = „Abbrechen“ (Zustand unverändert).
- **Formular `TresorFormular`** (JPanel, ohne Fenster testbar) in den Arten EINRICHTEN (Passwort, Wiederholung),
  ENTSPERREN (Passwort), AENDERN (bisheriges, neues, Wiederholung), ZURUECKSETZEN (neues, Wiederholung). Fokus
  beginnt im ersten Passwortfeld. Bei EINRICHTEN/AENDERN/ZURUECKSETZEN zeigt ein Hinweisetikett live den Regeltext
  aus `Passwortregel` und der Hauptknopf ist erst bei gültigen, gleichen Passwörtern bedienbar (AK-3). ENTSPERREN ist
  immer bedienbar (ein leeres Passwort ergibt „Passwort falsch …“, AK-6).
- **Ohne Einfrieren, ohne Wettläufe:** Beim Absenden holt das Formular die `char[]` auf dem Ereignis-Thread, leert
  die Felder, sperrt alle Bedienelemente einschließlich Esc und Schließen, zeigt „Bitte warten …“ und lässt die
  Handlung über eine `Ausfuehrung` laufen (Produkt: `SwingWorker`; Test: steuerbar). Das Ergebnis wird auf dem
  Ereignis-Thread angewendet: Erfolg → Dialog schließen, `sitzung.tresorGeaendert()`; sonst Meldung als Text im
  Formular, Felder leer, Fokus ins erste Feld. Der Dialog ist modal, also sind Statuszeile und Beenden während der
  Ableitung nicht erreichbar; der `Tresor` serialisiert zusätzlich alle Handlungen.
- **Zurücksetzen:** zuerst `Dialoge.tresorZuruecksetzenBestaetigt()` mit „Tresor zurücksetzen“ und „Abbrechen“
  (Vorgabe „Abbrechen“; Esc und Schließen = Abbrechen), dann das Formular.
- **Feste Meldungen** (`Texte`, AK-36):
  - „Das Passwort ist zu kurz (mindestens 12 Zeichen).“
  - „Das Passwort ist zu lang (höchstens 128 Zeichen).“
  - „Bitte ein Passwort eingeben (nicht nur Leerzeichen).“
  - „Die Wiederholung stimmt nicht mit dem Passwort überein.“
  - „Passwort falsch oder Tresordatei verändert.“
  - „Tresordatei nicht lesbar.“
  - „Tresor wurde verändert, bitte neu entsperren.“
  - „Tresor nicht gespeichert (skillshield-tresor.bin).“ (auch für `GRENZE_UEBERSCHRITTEN`, das in diesem Feature
    nicht über die Oberfläche erreichbar ist)
  - Bestätigung: „Tresor zurücksetzen? Der gesamte bisherige Inhalt des Tresors geht unwiederbringlich verloren. Es
    gibt keine Wiederherstellung.“
  - Wartehinweis „Bitte warten …“.

## 2. Betroffene Module, Pakete, Typen

### 2.1 Dateien

| Datei | Task | Änderung |
|-------|------|----------|
| `vault/…/vault/package-info.java` | T-3 | Javadoc: Tresor statt „Zuordnung“; D-1 bis D-12, Format 1.2, Grenzen |
| `vault/…/vault/TresorFormat.java` (neu, paketintern) | T-3 | Konstanten, Kopf bauen/prüfen, ver-/entschlüsseln |
| `vault/…/vault/Kopf.java` (neu, paketintern, `record`) | T-3 | Iterationszahl, Salt, Nonce, Länge; `toString()` ohne Werte |
| `vault/…/vault/Schluesselableitung.java` (neu, paketintern) | T-3 | NFC, PBKDF2, Überschreiben |
| `vault/…/vault/Eintraege.java` (neu, paketintern) | T-3 | Klartext zerlegen/bauen, Namensregel, Grenzen |
| `vault/…/vault/Passwortregel.java` (neu, `public final`) | T-4 | Regeln D-5 ohne Ableitung |
| `vault/…/vault/Tresor.java` (neu, `public final`) | T-4 | Zustandsmaschine, Einträge, Lesen vor Schreiben, Sperren |
| `vault/…/vault/TresorZustand.java`, `TresorHandlung.java`, `TresorErgebnis.java` (neu, `public enum`) | T-4 | |
| `vault/…/vault/Lesung.java`, `Namensliste.java` (neu, `public record`) | T-4 | Ergebnis + Kopie der Daten; `toString()` ohne Inhalt |
| `io/…/io/TresorAblage.java` (neu, `public final`) | T-5 | Ort (1.6), Weitergabe an die zwei Stellen |
| `io/…/io/TresorLesestelle.java` (neu, paketintern) | T-5 | einzige Lesestelle der Tresordatei |
| `io/…/io/TresorSchreibstelle.java` (neu, paketintern) | T-5 | einzige Schreibstelle des Produkts |
| `ui/…/logik/Tresorbedienung.java` (neu, `public final`) | T-6 | Texte je Zustand und Ergebnis, Startart, Handlungen |
| `ui/…/logik/Sitzung.java` | T-6 | `mitProfilUndTresor`, `tresorbedienung()`, `tresorGeaendert()`, Sperren in `beendenAnfordern` |
| `ui/…/logik/Texte.java` | T-6 | feste Texte 1.8 |
| `ui/…/logik/Dialoge.java` | T-6 | drei `default`-Methoden (2.2) |
| `ui/…/swing/TresorFormular.java`, `TresorDialog.java` (neu) | T-6 | Formular (ohne Fenster testbar), modaler Rahmen |
| `ui/…/swing/SwingDialoge.java`, `HauptPanel.java` | T-6 | Dialoge, Statuszeile, Knopf, Menü, `tresorStart()` |
| `app/…/SkillShieldApp.java` | T-7 | Tresor beim Start öffnen, Startdialog, Javadoc (erste Schreibstelle) |
| `vault/pom.xml` | T-2 | Test-JAR (`maven-jar-plugin`, Ziel `test-jar`, wie im Kern) |
| `ui/pom.xml`, `app/pom.xml` | T-6, T-7 | Test-Abhängigkeit auf das Test-JAR von `skillshield-vault` |
| `docs/betrieb/tresor-anleitung.md` (neu) | T-7 | Anleitung (AK-37, AK-38) |

Unverändert: alle Dateien unter `skillshield-core` (Kernsiegel), `ProfilDatei.java`, `Statusleiste`, `Funktion`,
`Bedienzustand`, `Rueckfrage`, Erkenner, `TextScanner`, `ConflictResolver`.

### 2.2 Signaturskizzen

```java
package de.skillshield.vault;

public enum TresorZustand { KEIN_TRESOR, GESPERRT, OHNE_TRESOR_FORTGEFAHREN, NICHT_LESBAR, ENTSPERRT }
public enum TresorHandlung { EINRICHTEN, ENTSPERREN, PASSWORT_AENDERN, ZURUECKSETZEN }
public enum TresorErgebnis {
    OK, PASSWORT_LEER, PASSWORT_ZU_KURZ, PASSWORT_ZU_LANG, WIEDERHOLUNG_ABWEICHEND,
    PASSWORT_FALSCH_ODER_VERAENDERT, NICHT_LESBAR, VERAENDERT, NICHT_GESPEICHERT, GRENZE_UEBERSCHRITTEN, GESPERRT
}

/** inhalt ist eine Kopie; leer, wenn der Eintrag fehlt oder ergebnis != OK. toString ohne Inhalt. */
public record Lesung(TresorErgebnis ergebnis, Optional<byte[]> inhalt) { }
public record Namensliste(TresorErgebnis ergebnis, List<String> namen) { }

public final class Passwortregel {
    public static final int MIN = 12, MAX = 128;
    /** NFC-Vergleich; ueberschreibt die Felder NICHT (Aufrufer). wdh == null: nur das Passwort pruefen. */
    public static TresorErgebnis pruefen(char[] passwort, char[] wiederholung) { ... }
}

public final class Tresor {
    public static final int STANDARD_ITERATIONEN = 600_000, MIN_ITERATIONEN = 100_000, MAX_ITERATIONEN = 1_000_000;
    public static final int MAX_EINTRAEGE = 16, MAX_INHALT = 1_048_576, MAX_NAME = 32, MAX_DATEI = 1_049_600;

    @FunctionalInterface public interface Leser { Optional<byte[]> lesen() throws IOException; }
    @FunctionalInterface public interface Schreiber { void ersetzen(byte[] inhalt) throws IOException; }

    public static Tresor oeffnen(Leser leser, Schreiber schreiber)                 // Produkt: 600 000
    public static Tresor oeffnenMitIterationen(Leser l, Schreiber s, int iter)    // nur Tests (Waechter), 100k..1M
    public static Tresor ohneDatei()          // fuer die bestehenden Fabriken ohne Tresor: KEIN_TRESOR, Schreiben scheitert

    public TresorZustand zustand()                       // volatile, blockiert nie
    public Set<TresorHandlung> handlungen()
    public void aktualisieren()                          // nur Struktur, nur wenn nicht ENTSPERRT
    public TresorErgebnis einrichten(char[] passwort, char[] wiederholung)       // ueberschreibt beide immer
    public TresorErgebnis entsperren(char[] passwort)
    public TresorErgebnis passwortAendern(char[] alt, char[] neu, char[] wiederholung)
    public TresorErgebnis zuruecksetzen(char[] neu, char[] wiederholung)
    public void ohneTresorFortfahren()
    public void sperren()

    public Lesung eintragLesen(String name)                    // liest die Datei neu (D-10)
    public Namensliste namen()                                  // liest die Datei neu
    public TresorErgebnis eintragSchreiben(String name, byte[] daten)   // anlegen oder ersetzen
    public TresorErgebnis eintragEntfernen(String name)                  // fehlt der Eintrag: OK, nichts geschrieben

    byte[] schluesselFeldFuerTests()                      // paketintern, AK-13
    @Override public String toString()                    // "Tresor[<Zustand>]"
}
```

Ungültiger Name → `IllegalArgumentException("name")` (Programmierfehler, kein Inhalt). `null` →
`NullPointerException` mit dem Parameternamen.

```java
package de.skillshield.io;

public final class TresorAblage {
    public static final String DATEINAME = "skillshield-tresor.bin";
    public static TresorAblage amBenutzerort()            // nur SkillShieldApp (Waechter)
    public static TresorAblage imOrdner(Path ordner)      // nur Tests (Waechter)
    static Optional<Path> ordnerUnter(String heim)        // reine Pfadrechnung (1.6)
    public Optional<byte[]> lesen() throws IOException     // TresorLesestelle
    public void ersetzen(byte[] inhalt) throws IOException // TresorSchreibstelle
    @Override public String toString()                    // "TresorAblage", nie der Pfad
}
```

```java
package de.skillshield.ui.logik;

public final class Tresorbedienung {
    public record Antwort(boolean erfolg, String meldung) { @Override public String toString() { ... } }
    public enum Startart { EINRICHTEN, ENTSPERREN, NICHT_LESBAR }
    public Tresor tresor()                                 // fuer eigene-begriffe
    public String statustext()
    public List<TresorHandlung> handlungen()
    public Startart startart()
    public Optional<String> regelhinweis(char[] pw, char[] wdh)   // Live-Hinweis, ueberschreibt nicht
    public Antwort einrichten(char[] pw, char[] wdh)               // nicht auf dem Ereignis-Thread rufen
    public Antwort entsperren(char[] pw)
    public Antwort passwortAendern(char[] alt, char[] neu, char[] wdh)
    public Antwort zuruecksetzen(char[] neu, char[] wdh)
    public void ohneTresorFortfahren()
}

// Dialoge (default-Methoden, bestehende Attrappen kompilieren unveraendert):
default void tresorStart(Tresorbedienung b) { b.ohneTresorFortfahren(); }   // Startdialog; ohne Bildschirm = fortfahren
default void tresorDialog(Tresorbedienung b, TresorHandlung h) { }          // Statuszeilen-Handlung
default boolean tresorZuruecksetzenBestaetigt() { return false; }           // Vorgabe "Abbrechen"

// Sitzung:
public static Sitzung mitProfilUndTresor(ProfilZustand p, Tresor t, Zwischenablage z, Dialoge d)
// mitProfil(...) und standard(...) bleiben und benutzen Tresor.ohneDatei()
public Tresorbedienung tresorbedienung()
public void tresorGeaendert()                           // benachrichtigt die Beobachter (Statuszeile)
```

```java
// SkillShieldApp (Produkt): bauen(Clipboard, Dialoge, Runnable, ProfilZustand, Tresor) als neue Ueberladung;
// die bestehenden Ueberladungen bleiben und benutzen Tresor.ohneDatei().
```

## 3. Wiederverwendung

- Produkt: `ProfilDatei.istNormaleDatei`-Muster (Regel „normale Datei“, NOFOLLOW, Größe vor dem Lesen, Lesen mit
  Grenze + 1) als Vorlage, nicht als Aufruf (die Profil-Lesestelle bleibt unberührt); `Bausteine.etikett`/`knopf`
  (HTML aus), `Tastatur.alt`, `Fokusreihenfolge`, `SwingDialoge.Anzeige`, `Kontext.sicher`, Beobachter der `Sitzung`,
  `Fehlerbehandlung`.
- Tests: `LeseStellenTest` (Suche, Normalisierung, Selbsttests), `QuelltextWaechterTest` (ui, app) unverändert,
  `SpurenfreiheitIT` und `ZweiteJvm`, `SitzungsProbe` (Vorlage für die Tresor-Probe), `ProfilDateiTest`
  (Junction-Anlage mit `mklink /J`, Zählstrom), `DatumMengen`, `DatumFuzzMengen`, Geheimnis- und Server-Prüfstände,
  `referenz-ticket.txt`, Profil A/B (Kern-Test-JAR), `KlartextFreiheitOberflaecheTest`, `RecordToStringTest`,
  `HtmlAbschaltungTest`, `ZugaenglichkeitTest`, `TastaturTest`, `SwingAttrappen`, `Attrappen`.

## 4. Neue Abhängigkeiten

**Keine Fremdbibliothek, kein neues Build-Plugin.** `skillshield-vault` nutzt nur `java.lang`, `java.util`, `java.io`
(nur `IOException`), `java.nio` (`CharBuffer`, `ByteBuffer`), `java.text.Normalizer`, `java.security`
(`SecureRandom`, `MessageDigest.isEqual`, `GeneralSecurityException`), `javax.crypto`, `javax.security.auth`
(`DestroyFailedException`). Die bestehende POM-Abhängigkeit `vault → core` bleibt (sie wird von `VaultModulTest`
geprüft), der Produktivcode von `vault` importiert aber nichts aus `core` (Wächter T-3).

Interne Testabhängigkeit: `skillshield-vault` erzeugt wie der Kern ein Test-JAR (vorhandenes `maven-jar-plugin`,
Version aus dem Parent); `ui` und `app` binden es mit `scope test` ein, damit Testpasswörter und die
Speicher-Attrappe zentral in `TresorTestdaten` stehen (D-14). Die Positivlisten des Enforcers erlauben
`de.skillshield:skillshield-vault` bereits (V, T-2 prüft es im Build).

## 5. Sicherheits- und Datenschutzaspekte (S-1 bis S-6)

- **S-1 Zufall:** Salt, Nonce und Zwischendateiname aus `new SecureRandom()` (Standardquelle des Systems; nicht
  `getInstanceStrong()`, das unter Linux blockieren kann). Nonce 96 Bit zufällig bei jedem Schreiben. Bei n
  Schreibvorgängen mit demselben Schlüssel ist die Kollisionswahrscheinlichkeit etwa n²/2⁹⁷; selbst 10 Millionen
  Schreibvorgänge (weit über jeder Nutzung) ergeben etwa 10⁻¹⁵. NIST SP 800-38D begrenzt zufällige 96-Bit-IVs auf 2³²
  Aufrufe je Schlüssel; das wird nie erreicht. **Keine Obergrenze nötig**; jede Passwortänderung und jedes
  Zurücksetzen erzeugt ohnehin einen neuen Schlüssel.
- **S-2 Kopfschutz und Herabstufung:** Der ganze Kopf (47 Byte) ist AAD. Die Iterationszahl wird vor jeder Ableitung
  auf 100 000 bis 1 000 000 geprüft: Untergrenze verhindert Herabstufung auf eine billige Ableitung, Obergrenze
  begrenzt die Rechenzeit einer veränderten Datei auf etwa 2 Sekunden (V, T-1 misst). Eine veränderte, aber im Bereich
  liegende Iterationszahl ergibt einen anderen Schlüssel und scheitert zusätzlich an der AAD. Unbekannte (auch höhere)
  Formatversion und Verfahrenskennung → „nicht lesbar“, nie ein Versuch.
- **S-3 Orakel:** Nach außen gibt es nur „nicht lesbar“ (Struktur) und „Passwort falsch oder Tresordatei verändert“
  (GCM). Das Zeitverhalten unterscheidet beide zwangsläufig (Struktur vor Ableitung); daraus lernt ein Angreifer nur,
  ob seine Veränderung die Struktur verletzt – das kann er am Format ohnehin ablesen. Das Kürzen der Ableitung bei
  Passwörtern unter 12 Zeichen verrät nichts Geheimes. Keine Meldung nennt Pfad, Iterationszahl, Namen oder Inhalt.
- **S-4 Rechte und Ort:** `AppData\Local` wird nicht synchronisiert und nicht über Roaming-Profile verteilt; Rechte
  erbt die Datei vom Benutzerprofil (Benutzer, SYSTEM, Administratoren), es werden keine ACLs gesetzt (G-17). Unter
  POSIX Ordner `700`, Dateien `600`. Ordner, Elternordner und Datei werden ohne Linkverfolgung geprüft; Links,
  Verbindungspunkte (Windows meldet sie als `isOther`, V) und Sonderdateien führen zu „nicht lesbar“ bzw. „nicht
  gespeichert“. Restrisiko (G-16): Zwischen Prüfung und Öffnen/Verschieben kann jemand mit Schreibrecht im
  Benutzerprofil einen Ordner austauschen; der höher liegende Pfad bis `user.home` wird nicht geprüft. Wer das kann,
  handelt als der Benutzer.
- **S-5 Zwischendatei:** zufälliger Name (nicht vorhersagbar), `CREATE_NEW` (kein Unterschieben eines Links oder
  einer vorhandenen Datei), gleiche Rechte wie die Tresordatei, enthält nur Chiffrat. Nach einem harten Absturz
  (Prozess getötet, Strom weg) kann genau im Schreibfenster eine Zwischendatei liegen bleiben; sie wird beim nächsten
  erfolgreichen Speicheraufruf entfernt (1.7 Schritt 4). Bis dahin lässt sie sich mit dem damals gültigen Passwort
  öffnen, auch wenn das Passwort inzwischen geändert wurde (G-15).
- **S-6 Speicher:** 1.5. Grenzen G-2 und G-14. Rückspielen eines älteren Stands bleibt unerkannt (G-8). Keine
  Ausgabe auf Konsole oder Log, kein `toString()` mit Inhalt, Fenstertitel fest.
- **Erste Schreibstelle des Produkts:** genau eine Klasse (`TresorSchreibstelle`), genau eine Datei samt eigener
  Zwischendatei und dem eigenen Unterordner; das Admin-Profil wird nie geschrieben; kein Löschen außer eigener
  Zwischendateien; kein Netzwerk.
- **Kryptografie nur aus `javax.crypto`:** kein eigener Baustein im Produkt. Die unabhängige PBKDF2-Nachrechnung mit
  `Mac("HmacSHA256")` steht nur im Testbaum (T-2).

## 6. Verbindliche Regeln für engineer und Prüfer

Die Regeln aus Kap. 6 der Pläne `geheimnisse-erkennung`, `profil-grundlage` und `server-hosts-erkennung` gelten
weiter: kein regulärer Ausdruck im Produkt, Zeilen höchstens 120 Zeichen, keine `\uXXXX`-Escapes in neuen Zeilen,
kein `System.out`/`System.err`, keine Mindestzahl gesenkt, kein Seed geändert, Testmeldungen ohne Inhalt
(`assertTrue(a.equals(b), "<Fall-ID>")` statt `assertEquals` auf Texten oder Bytefolgen; `assertEquals` auf Zahlen,
Enums, Wahrheitswerten erlaubt; **nie** `assertArrayEquals` auf Passwörtern, Schlüsseln oder Inhalt).

### 6.1 Arbeitsregeln

- Dateien nur mit den Werkzeugen **Edit/Write** anlegen und ändern; kein `sed`, kein `Set-Content`, keine Skripte,
  keine Shell-Umleitung, keine `.tmp`- oder sonstigen Hilfsdateien im Repository.
- **Kein `mvn install`.** Während der Arbeit gezielte Läufe, z. B. `mvn -pl skillshield-vault -am test
  -Dtest=<Klasse> -Dsurefire.failIfNoSpecifiedTests=false`. Am Ende jedes Tasks einmal `mvn clean verify` im
  Wurzelverzeichnis. **Ein vollständiger Build dauert 20–35 Minuten**; Zeitlimit entsprechend wählen oder im
  Hintergrund laufen lassen und auf das Ende warten. Ein abgebrochener Build ist „nicht ausgeführt“, nicht grün.
  Der Bericht nennt die Zahl der Tests je Modul, übersprungene Tests mit Grund und die Laufzeit.
- **Widerspricht der Plan dem eingefrorenen Prüfstand (T-1, T-2):** anhalten und melden; weder Plan noch Prüfstand
  eigenmächtig ändern.
- **Tests schreiben nie in den echten Benutzerbereich:** Dateien nur in `@TempDir`; `TresorAblage.amBenutzerort()`
  wird in Tests nur nach 1.6 benutzt; die zweite JVM bekommt ein umgelenktes `user.home`.
- **Nur synthetische Passwörter und Inhalte** aus `de.skillshield.vault.TresorTestdaten` (Test-JAR); keine echten
  oder üblichen Passwörter (`Sommer2026!` nur dort, wo der Bestand es schon nutzt); Marke `TresorMarke7Q`.
- Im Repository entsteht nie eine Datei `skillshield-tresor.bin` (Wächter T-5).

### 6.2 Eingefroren

- **Ab Abnahme T-1:** `TresorStandSiegelTest` (Siegelwerte), die gemessenen Ist-Werte in
  `TresorPlattformMessungTest` und `TresorKryptoMessungTest`.
- **Ab Abnahme T-2:** `ReferenzTresor`, `TresorBekannteAntwortTest` samt Vektoren, der eingefrorene Formatvektor,
  `TresorMutationen` samt Seed und Mutationsarten, der Fallkatalog `TresorStrukturFaelle`, die Prüflogik der
  Prüfstandtests, alle `SIEGEL_*`. Danach erlaubt: Prüfstandtests gegen das Produkt freischalten (`AKTIV`-Schalter),
  Ist-Zahlen eintragen.
- Immer: alle Siegel, Korpora, Generatoren und Seeds der Vorgänger; **das Kernsiegel (`KernQuellenSiegelTest`) bleibt
  ohne Nachtrag** – dieses Feature ändert keine Datei unter `skillshield-core`.

### 6.3 Umstellregel für Bestandstests (AK-40)

Nur die in Kap. 8.1 genannten Tests werden umgestellt, und nur so: Einfügen von `tresor` (Tab-Reihenfolge) bzw.
`statusLinks` (Kinder der Statusleiste) und die daraus folgenden Zahlen; Erweiterung von `LeseStellenTest` nach 7.4.
Jede Umstellung trägt den Kommentar `Umgestellt durch tresor-grundlage T-n: <alt> → <neu>` und steht einzeln im
Bericht. Schlägt ein anderer Bestandstest an, oder ändert sich eine Fundliste, ein Siegel, ein Profiltext oder eine
Meldung des Bestands: anhalten, melden.

## 7. Messplan, Prüfstand, Abnahme

### 7.1 Vermutungen, die T-1 misst

| Nr. | Vermutung | Folge bei Abweichung |
|-----|-----------|----------------------|
| V-1 | `<user.home>\AppData\Local` ist auf dem Entwicklungsrechner gleich `LOCALAPPDATA` und liegt nicht unter `APPDATA` | anhalten, Ort neu planen |
| V-2 | `user.home` hängt in einer zweiten JVM nicht von `USERPROFILE`/`HOMEDRIVE`/`HOMEPATH` ab; `JAVA_TOOL_OPTIONS=-Duser.home=X` lenkt um | nur Bericht und Wortlaut G-13 |
| V-3 | `Files.move(a, b, ATOMIC_MOVE)` ersetzt eine vorhandene normale Datei unter Windows/NTFS ohne Ausnahme; bei Ordner als Ziel Ausnahme | anhalten (sonst kein atomares Ersetzen) |
| V-4 | `FileChannel.open(p, CREATE_NEW, WRITE, NOFOLLOW_LINKS)` scheitert bei vorhandener Datei und bei Link (Link nur, wenn anlegbar) | anhalten |
| V-5 | Ein Verbindungspunkt (`mklink /J`) meldet mit NOFOLLOW `isOther()` oder `isSymbolicLink()`, nie nur `isDirectory()` | Regel „normaler Ordner“ anpassen, melden |
| V-6 | `PBKDF2WithHmacSHA256` mit 600 000 Iterationen ≤ 2 s, mit 1 000 000 ≤ 3,5 s, mit 100 000 ≤ 0,4 s | AK-20 melden |
| V-7 | Welche Schlüsselobjekte (`generateSecret`-Ergebnis, `SecretKeySpec`) unterstützen `destroy()` in JDK 21 | Bericht, Wortlaut G-2 |
| V-8 | `JPasswordField`: `TransferHandler.getSourceActions` ist `NONE`, FlatLaf zeigt ohne Eigenschaft keinen Anzeigeknopf | Formular ergänzt die Abschaltung ausdrücklich |
| V-9 | Siegel der Fundlisten über die `Sitzung` (7.2) | – (Messung) |
| V-10 | Bestandstests, die Statusleiste, Tab-Reihenfolge, Kürzel, `Dialoge`-Methoden oder Schreib-APIs aufzählen (durch Lesen) | Kap. 8 ergänzen, vor T-6 melden |

### 7.2 Einfrieren des heutigen Stands (T-1, AK-14)

`TresorStandSiegelTest` (ui-Testbaum, nutzt das Kern-Test-JAR): je Menge (die 22 Mengen aus
`ProfilStandSiegelTest`/`ServerDifferenzTest`: 14 Bestandsmengen, Teil 1i, Geheimnis-Negativ/-Positivkorpus, drei
Geheimnis-Generatoren, Mischmenge, Referenz-Ticket; dazu Server-Negativ/-Positivkorpus) Zahl der Texte, Zahl der
Funde und SHA-256 über `typ|start|end|konfidenz|quelle` aller Funde **über den öffentlichen Weg der Sitzung**
(`Sitzung.mitProfil(keinProfil)` → `scanAnfordern` → `ausfuehren` → `scanAbgeschlossen`); dazu das Referenz-Ticket mit
Profil A und B und die Erkennerliste (`TextScanner.standard().recognizers()` als Klassennamen). Werte in T-1 gemessen
und als Konstanten eingetragen. In T-6 läuft derselbe Test zusätzlich für jeden Tresorzustand (kein Tresor,
`ohneDatei`, gesperrt, nicht lesbar, ohne Tresor fortgefahren, entsperrt ohne Einträge, entsperrt mit Eintrag
`probe`) und muss jeweils **dieselben** Siegel liefern. Dauert der Test länger als 15 Minuten: anhalten, melden (keine
Menge wird gekürzt).

### 7.3 Prüfstand (T-2, vor jeder Produktlogik)

- **`ReferenzTresor`** (vault-Testbaum): unabhängig nach 1.2 geschrieben, **ohne Import aus dem Produktpaket**
  (Wächter), mit eigenen Literal-Konstanten. Kann (a) eine Datei aus Passwort, Salt, Nonce, Iterationszahl und
  Einträgen **bauen** und (b) eine Datei **prüfen und entschlüsseln** (direkte JDK-Aufrufe `PBKDF2WithHmacSHA256`,
  `AES/GCM/NoPadding`, Kopf als AAD). Dazu eine zweite, langsame PBKDF2-Nachrechnung über `Mac("HmacSHA256")` nach
  RFC 8018 (Passwort als UTF-8 der NFC-Form).
- **`TresorBekannteAntwortTest`:** (1) die PBKDF2-HMAC-SHA-256-Vektoren aus RFC 7914 Kap. 11 (zwei Fälle) gegen
  JDK-Aufruf und Nachrechnung; (2) ein AES-256-GCM-Vektor mit AAD aus der GCM-Spezifikation (McGrew/Viega, Testfall
  16) bzw. NIST CAVP `gcmEncryptExtIV256`; (3) Nachrechnung = JDK für ein nicht-ASCII-Passwort (Umlaute, ein Zeichen
  außerhalb der Grundebene) bei 100 000 Iterationen; (4) **eingefrorener Formatvektor**: feste Eingaben (Testpasswort,
  Salt `00..0f`, Nonce `10..1b`, 100 000 Iterationen, Eintrag `probe` = `abc`) → die erwartete Datei als Hex-Konstante,
  erzeugt von `ReferenzTresor`, mit Siegel. **Die Werte zu (1) und (2) stammen wörtlich aus der veröffentlichten
  Quelle; hat der engineer keinen Zugang zur Quelle, hält er an und meldet – keine Werte aus dem Gedächtnis.**
  reviewer und security gleichen sie mit der Quelle ab.
- **`TresorStrukturFaelle`:** je AK-9-Fall eine Datei, gebaut aus dem Formatvektor: falsche Kennung (jede Position),
  Version 0/2/65535, Verfahren 0/2, Iterationszahl 99 999/1 000 001/0/2³²−1, Länge zu groß/zu klein/0/15, Datei
  abgeschnitten (jede Länge 0 bis Ende−1), ein bis 1 000 Byte angehängt, 62-Byte-Datei mit Iterationszahl 1 000 000,
  Datei mit 1 049 601 Byte; jeweils Erwartung „nicht lesbar“ ohne Ableitung.
- **`TresorMutationen`:** fester Seed, 10 000 Mutationen des Formatvektors (Byte ändern, einfügen, löschen,
  abschneiden, Kopffelder gezielt setzen); dazu die vollständige Liste „jedes Byte, je drei Änderungen (XOR 01, 80,
  FF)“ für AK-18. Siegel über die erzeugten Dateien.
- **Gegenproben:** Die Prüfstandtests laufen gegen eine Schnittstelle `Pruefling` (Struktur prüfen; entsperren).
  In T-2 belegen künstliche Prüflinge (alles „lesbar“, alles „nicht lesbar“, liefert Inhalt trotz Veränderung,
  rechnet vor der Strukturprüfung), dass jeder Test anschlägt. Ab T-3/T-4 ist der Prüfling das Produkt; die
  Referenz bleibt zweite Meinung.
- **`TresorTestdaten`** (zentral, Test-JAR): Testpasswörter (`Beispiel-Tresor-Passwort-7` und weitere erfundene),
  Marke `TresorMarke7Q`, Testiterationen 100 000, In-Speicher-Ablage (`Leser`/`Schreiber` über ein Byte-Feld, mit
  Zähler und einstellbarem Fehler) für vault- und ui-Tests.

### 7.4 Wächter (OF-7, AK-24, AK-32, AK-33)

- **`LeseStellenTest` (io), erweitert, nicht gelockert:** Die bestehenden Regeln für `ProfilDatei.java` bleiben
  wörtlich. Neu benannte Ausnahmen, jede mit eigener, engerer Regel und Selbsttests:
  - `TresorLesestelle.java`: erlaubt `Files.readAttributes` und `Files.newInputStream` (nur `READ`,
    `NOFOLLOW_LINKS`), `readNBytes(MAX_LESEN)`; alle Schreib-APIs verboten (wie `NUR_LESEN_VERBOTEN`).
  - `TresorSchreibstelle.java`: erlaubt genau `Files.readAttributes`, `Files.createDirectory`, `Files.move` (nur mit
    `StandardCopyOption.ATOMIC_MOVE`, kein `REPLACE_EXISTING`), `Files.deleteIfExists`, `Files.newDirectoryStream`,
    `FileChannel.open` (nur `CREATE_NEW`, `WRITE`, `NOFOLLOW_LINKS`); als einzige Ausnahme von `IO_VERBOTEN` der
    Import `java.nio.channels.FileChannel` (jedes andere `java.nio.channels.` bleibt verboten); verboten:
    `newInputStream`, `readAllBytes`, `TRUNCATE_EXISTING`, `APPEND`, `REPLACE_EXISTING`, `Files.write`, `Files.copy`,
    `Files.delete(`, `toFile`, `java.io.File`.
  - `TresorAblage.java`: erlaubt `Path`, `java.nio.file.Path` und genau ein `System.getProperty("user.home")` (als
    einzige Ausnahme von `getProperty`/`System.` in io); keine `Files.`-Aufrufe, kein `getenv`.
  - Neu: In allen fünf Modulen enthält kein anderer Produktivcode Schreib-, Lösch-, Umbenenn- oder Anlege-APIs
    (`Files.write`, `newOutputStream`, `Files.move`, `Files.copy`, `Files.delete`, `createDirector`, `createFile`,
    `FileChannel`, `FileOutputStream`, `RandomAccessFile`, `renameTo`, `mkdir`); nur `TresorLesestelle` und
    `ProfilDatei` öffnen Dateien zum Lesen.
  - Aufrufer: `TresorAblage.amBenutzerort(` nur in `app/SkillShieldApp.java`, genau einmal; `TresorAblage.imOrdner(`
    in keinem Produktivcode; `TresorLesestelle`/`TresorSchreibstelle` nur aus `TresorAblage`;
    `oeffnenMitIterationen(` in keinem Produktivcode außer seiner Definition.
- **Neu `TresorSpurenWaechterTest` (io):** (a) Testquellen aller Module rufen `amBenutzerort(` nur in
  `TresorAblageOrtTest` (ohne Ein-/Ausgabe) und in der Tresor-Probe der zweiten JVM; (b) im Repository (ohne `target`
  und `.git`) gibt es keine Datei `skillshield-tresor.bin`.
- **Neu `VaultQuellenWaechterTest` (vault):** Produktivcode importiert nur die Pakete aus Kap. 4; keine `java.nio.file`,
  `java.io.File*`, keine Netz-, Prozess-, Konsolen-, Reflexions-APIs; kein `new String(`, `String.valueOf(`,
  `Arrays.toString(`, `getText(` und genau ein `Normalizer.normalize(` (in `Schluesselableitung`); keine Imports aus
  `de.skillshield.core`; `ReferenzTresor` importiert nichts aus dem Produktpaket.
- **`QuelltextWaechterTest` (ui, app) und `ArchitekturRegelnTest` (core):** unverändert. ui und app enthalten keine
  Schreib-API; im Formular zusätzlich kein `getText(` auf Passwortfeldern und kein `new String(` (Test im Formulartest).
- **`SpurenfreiheitIT`:** nur ergänzt (T-7), bestehende Tests unverändert.

## 8. Bestandstests, die sich ändern

### 8.1 Zwangsläufig

| Test | Task | Grund und Änderung |
|------|------|--------------------|
| `LeseStellenTest` (io) | T-5 | benannte Ausnahmen und neue Regeln nach 7.4; alle bestehenden Prüfungen bleiben wörtlich |
| `FokusreihenfolgeTest` (ui) | T-6 | `tresor` am Ende jeder Liste (`VOLLSTAENDIG` und Zustandslisten), Indexprüfung um Position 14 ergänzt |
| `HauptPanelProfilTest` (ui) | T-6 | Kinder der Statusleiste `statusLinks, statusMeldung, statusZuordnung` statt `statusProfil, …`; `statusProfil` liegt in `statusLinks`; Tab-Zahlen 15/16 statt 14/15 |

### 8.2 Möglich (V, T-1 prüft durch Lesen, endgültig in T-6)

`HauptPanelAufbauTest`, `ZugaenglichkeitTest`, `TastaturTest` (neuer Knopf mit Kürzel O muss die Eindeutigkeit
erfüllen; Erwartung: keine Umstellung, weil die Tests über alle Knöpfe laufen), `HtmlAbschaltungTest` (nur ergänzt),
`KlartextFreiheitOberflaecheTest` (nur ergänzt), `SkillShieldAppTest` (Erwartung: keine Umstellung, bestehende
`bauen`-Überladungen bleiben), `SwingDialogeTest` (nur ergänzt), `VaultModulTest` (unverändert grün).

## 9. Tasks

Nach jedem Task ist `mvn clean verify` im Wurzelverzeichnis grün. Jeder Task durchläuft engineer → reviewer +
security → qa. Bis T-4 gibt es keinen Datei- und keinen Oberflächencode; das Produkt schreibt erst ab T-7 wirklich.

### T-1: Messung und Einfrieren des heutigen Stands (keine Produktänderung)

- **Dateien (nur Testbäume):** `ui/…/logik/TresorStandSiegelTest.java`; `io/…/io/TresorPlattformMessungTest.java`,
  `io/…/io/HeimProbe.java` (Hauptklasse für die zweite JVM: gibt nur `user.home` aus);
  `vault/…/vault/TresorKryptoMessungTest.java`.
- **Inhalt:** 7.1 (V-1 bis V-10) und 7.2. Messungen, die eine Vorbedingung sind (V-1, V-3, V-4), sind harte
  Prüfungen; die anderen halten Ist-Werte fest. Symbolische Links nur mit `Assumptions` (Übersprungenes heißt „nicht
  geprüft“ und steht im Bericht). Liste der Bestandstests aus V-10 im Bericht.
- **AK:** AK-14 (Grundlage), AK-2 (Messung Ort/Roaming), AK-20 (Messung), AK-40 (Grundlage).
- **Prüfhinweise:** qa: alle Siegel eingetragen, Laufzeit des Siegeltests, jede Vermutung mit Ist-Wert bestätigt oder
  als Abweichung gemeldet (bei Abweichung anhalten, bevor T-2 beginnt). security: `HeimProbe` und die zweite JVM
  schreiben nichts außerhalb von `@TempDir`; keine echten Pfade im Bericht außer der Bestätigung V-1.

### T-2: Prüfstand Format und Kryptografie, eingefroren (keine Produktänderung)

- **Dateien:** `vault/pom.xml` (Test-JAR); vault-Testbaum: `TresorTestdaten.java`, `ReferenzTresor.java`,
  `TresorBekannteAntwortTest.java`, `TresorStrukturFaelle.java`, `TresorMutationen.java`, `Pruefling.java`,
  `TresorPruefstandTest.java` (Gegenproben, Mindestzahlen, Siegel; Tests gegen das Produkt über `AKTIV = false`
  vorbereitet), `ReferenzUnabhaengigkeitTest.java` (Referenz importiert nichts aus dem Produkt).
- **Inhalt:** 7.3.
- **AK:** AK-9 (Fallkatalog), AK-16 (Referenz), AK-18 und AK-21 (Generatoren), AK-38 (Format als Prüfstand), AK-40
  (Testdaten).
- **Prüfhinweise:** reviewer/security: Referenz gegen 1.2 Byte für Byte; RFC-/NIST-Werte gegen die Quelle; Referenz
  baut AAD aus den Bytes 0–46; Gegenproben schlagen an. qa: 10 000 Mutationen, Anzahl je Art, Siegel, Laufzeit.

### T-3: Format, Schlüsselableitung, Verschlüsselung, Einträge (vault, ohne Datei, ohne Oberfläche)

- **Dateien:** `vault/…/{package-info, TresorFormat, Kopf, Schluesselableitung, Eintraege}.java`; Tests
  `TresorFormatTest` (Kopf bauen/prüfen, alle AK-9-Fälle aus dem Katalog unter 0,5 s ohne Ableitung – Nachweis über
  einen Zähler der Ableitungen), `TresorReferenzGegenprobeTest` (Produkt schreibt → Referenz entschlüsselt;
  Referenz schreibt → Produkt entschlüsselt; Formatvektor byte-gleich über einen paketinternen deterministischen
  Einstieg mit festem Salt/Nonce), `EintraegeTest` (Roundtrip 1 000 zufällige Einträge, leer, alle Bytewerte; Namen
  gültig/ungültig nach AK-23; 16/17 Einträge; 1 MiB/1 MiB+1), `SchluesselableitungTest` (NFC/NFD gleicher Schlüssel,
  Feld überschrieben, Grenzfälle), `TresorIntegritaetTest` (jede Byteänderung aus T-2 → nie Inhalt),
  `VaultQuellenWaechterTest`, `TresorKlartextFreiheitTest` (Teil Format), Freischaltung Prüfstand Teil Struktur und
  Referenz.
- **AK:** AK-9 (Struktur), AK-15, AK-16, AK-17 (Nonce je Schreiben, Teil Format), AK-18, AK-19 (Parameter aus dem
  Kopf), AK-21 (Strukturteil), AK-22 (Format), AK-23 (Format), AK-31 (Teil), AK-33 (vault nur JDK), AK-38 (Javadoc),
  AK-39 (G-1, G-5).
- **Prüfhinweise:** security: AAD = ganzer Kopf; Prüfreihenfolge 1.3; keine Ableitung vor bestandener Struktur;
  `SecureRandom`; keine eigene Kryptografie. qa: Gegenprobe beide Richtungen grün, Formatvektor byte-gleich, Zahlen
  und Laufzeiten im Bericht.

### T-4: Tresor-Zustandsmaschine, Passwortregeln, Lesen vor Schreiben, Sperren (vault)

- **Dateien:** `vault/…/{Tresor, Passwortregel, TresorZustand, TresorHandlung, TresorErgebnis, Lesung,
  Namensliste}.java`; Tests mit der In-Speicher-Ablage aus `TresorTestdaten`: `TresorAblaufTest` (Zustände,
  Handlungen, Einrichten, Entsperren, falsches Passwort 20× dann richtig, Ändern, Zurücksetzen, ohne Tresor,
  Sperren), `PasswortregelTest` (AK-4 vollständig), `TresorPasswortFeldTest` (jedes `char[]` nach jedem Aufruf auf
  jedem Weg überschrieben; Schlüsselfeld nach `sperren` null-Bytes), `TresorEintraegeTest` (AK-22, AK-23 über die
  API, byte-gleiche Ablage bei Ablehnung), `TresorZweiProgrammeTest` (zwei `Tresor` auf derselben Ablage: Y bleibt
  erhalten; Passwort geändert → `VERAENDERT`, nichts geschrieben, gesperrt), `TresorAbbruchTest` (Schreiber wirft bei
  Einrichten, Eintrag, Ändern, Zurücksetzen → Ablage byte-gleich, Zustand nach AK-28, altes Passwort gilt),
  `TresorFuzzTest` (AK-21 vollständig: 10 000 Mutationen, 300 vollständige Entsperrversuche, je < 5 s),
  `TresorNonceSaltTest` (1 000 Schreibvorgänge, neue Salts), `TresorGrenzenTest` (`bekannteGrenze_g2…` bis `g11`,
  `g14`), `TresorDauerTest` (Entsperren mit 600 000 Iterationen ≤ 2 s, Zahl im Bericht), Ergänzung
  `TresorKlartextFreiheitTest` (Marke als Passwort und Inhalt in allen Ergebnissen, `toString`, Ausnahmen).
- **AK:** AK-1, AK-3 bis AK-7 und AK-11 bis AK-13 (Logik), AK-17, AK-18 (kein Schreiben nach Fehlschlag), AK-19,
  AK-20 (Messung), AK-21, AK-22, AK-23, AK-26 (Logikebene), AK-28 (Zustände), AK-29 (Logikebene), AK-30
  (vault), AK-31, AK-39 (G-2, G-3, G-4, G-6 bis G-11, G-14).
- **Prüfhinweise:** security: `char[]`-Überschreiben auf allen Wegen (auch Ausnahme), Vergleich mit
  `MessageDigest.isEqual`, kein Inhalt im Speicher nach Lesen, Zeitfenster Lesen→Schreiben ohne Ableitung, keine
  Schreiboperation nach GCM-Fehler. reviewer: `zustand()` blockiert nie; alle Handlungen unter einer Sperre. qa:
  Fuzz-Laufzeit, Dauer Standardableitung im Bericht.

### T-5: Ort, Lesestelle, atomare Schreibstelle, Wächter (io)

- **Dateien:** `io/…/{TresorAblage, TresorLesestelle, TresorSchreibstelle}.java`; Tests `TresorAblageOrtTest`
  (Pfadrechnung Windows/andere, kein `Roaming`, relatives oder leeres `user.home` → ohne Ort; kein Ein-/Ausgang),
  `TresorLesestelleTest` (fehlt, Ordner, Link/Junction – Windows mit `mklink /J` wie `ProfilDateiTest`, symbolischer
  Link mit `Assumptions` –, Gerät über die Attributregel, zu groß ohne Öffnen, 1-GiB-Strom mit Zähler ≤ 1 049 601,
  Ausnahmen ohne Pfad), `TresorSchreibstelleTest` (Neuanlage des Ordners, Ersetzen, Zwischendatei weg,
  Fehler an jedem `Schritt` für Einrichten-, Eintrags-, Änderungs- und Rücksetz-Inhalte → Ziel byte-gleich oder
  vollständig neu, keine Zwischendatei; `AtomicMoveNotSupportedException` → kein Ausweichen; Ziel/Ordner als Link,
  Ordner, Gerät → nichts verändert; Elternordner fehlt → nicht angelegt; Reste nach Muster werden gelöscht, ähnlich
  benannte Dateien und Links nicht; `skillshield-profil.txt` im selben Ordner byte- und zeitgleich),
  `TresorDateiGesamtTest` (echter `Tresor` über `TresorAblage.imOrdner(@TempDir)`: Einrichten, Eintrag, Ändern,
  Zurücksetzen → genau eine Datei; zwei Programme; Kopie der Datei mit gleichem Passwort entsperrbar (G-6); Grenzen
  G-12, G-13, G-15 bis G-18 als `bekannteGrenze…`), `LeseStellenTest` erweitert (7.4), `TresorSpurenWaechterTest`.
- **AK:** AK-2, AK-9 (Größe), AK-10, AK-23 (Strom), AK-24, AK-25, AK-26, AK-27, AK-28 (io), AK-29 (Datei), AK-31 (io),
  AK-32 (Testquellen-Wächter), AK-39 (G-6, G-12, G-13, G-15 bis G-18).
- **Prüfhinweise:** security: NOFOLLOW überall, `CREATE_NEW`, kein Ausweichen, Löschen nur nach exaktem Muster,
  Ausnahmen ohne Pfad, eine `getProperty`-Stelle; Wächter nicht gelockert (Diff von `LeseStellenTest` zeigt nur
  Ergänzungen). qa: übersprungene Link-Tests als „nicht geprüft“ im Bericht; Testordner nach jedem Test genau wie
  erwartet.

### T-6: Oberfläche – Statuszeile, Menü, Dialoge, Sitzung, Differenz alt gegen neu (ui)

- **Dateien:** `ui/pom.xml` (Test-JAR vault); `ui/…/logik/{Tresorbedienung, Sitzung, Texte, Dialoge}.java`;
  `ui/…/swing/{TresorFormular, TresorDialog, SwingDialoge, HauptPanel}.java`; Tests `TresorbedienungTest` (Texte je
  Zustand und Ergebnis, Startart, Handlungen, Marke nie im Text), `SitzungTresorTest` (Beobachter, Sperren in
  `beendenAnfordern`, bestehende Fabriken mit `ohneDatei`), `TresorFormularTest` (Arten, Fokus, Knopf erst bei
  gültigen Passwörtern, Live-Hinweis, Felder leer nach Absenden und Schließen, Esc-Semantik Start/Statuszeile,
  „Bitte warten …“ mit angehaltener `Ausfuehrung`, Bedienelemente gesperrt, Ergebnis auf dem Ereignis-Thread, kein
  Kopieren, kein Anzeigeknopf, zugängliche Namen), `HauptPanelTresorTest` (Etikett, Knopf, Kürzel Alt+O, Menü je
  Zustand, Tab-Reihenfolge), `SwingDialogeTest` ergänzt (Bestätigung mit Vorgabe „Abbrechen“; Nicht-lesbar-Wahl mit
  Vorgabe „Ohne Tresor fortfahren“), `TresorDialogTest` (nur mit Bildschirm, sonst `Assumptions` → „nicht geprüft“),
  Ergänzungen `HtmlAbschaltungTest`, `ZugaenglichkeitTest`, `KlartextFreiheitOberflaecheTest`, `RecordToStringTest`;
  `TresorStandSiegelTest` für alle Tresorzustände freigeschaltet (7.2); Umstellungen nach 8.1.
- **AK:** AK-1, AK-3 bis AK-8, AK-9 (Angebot), AK-11, AK-12, AK-14, AK-20 (kein Einfrieren), AK-28 (Meldung), AK-30
  (Oberfläche), AK-31 (ui), AK-34, AK-35, AK-36, AK-39 (G-10), AK-40.
- **Prüfhinweise:** reviewer: keine Tresorlogik in Swing-Klassen; Ergebnisse nur auf dem Ereignis-Thread; Umstellungen
  nur nach 6.3. security: kein `getText()` auf Passwortfeldern, kein `String` aus Passwörtern, Felder geleert, keine
  Marke in Statuszeile, Titel, Menü, Meldung. qa: Siegel für alle Zustände identisch mit T-1; Bedienung ohne Maus
  (Alt+O, Pfeiltasten, Enter, Esc); Bestandstests grün bis auf die drei benannten Umstellungen.

### T-7: Start, Beenden, Spurenfreiheit, Anleitung, Gesamtnachweis (app, docs)

- **Dateien:** `app/pom.xml` (Test-JAR vault); `app/…/SkillShieldApp.java` (Ablage am Benutzerort, `Tresor.oeffnen`,
  neue `bauen`-Überladung, Startdialog per `invokeLater` nach dem Anzeigen, Javadoc „einzige Schreibstelle:
  Tresor“); `docs/betrieb/tresor-anleitung.md`; Tests `SkillShieldAppTest` ergänzt (Bausatz mit Tresor; bestehende
  Überladungen unverändert; Beenden sperrt), `TresorProbe.java` (zweite JVM: Produktverdrahtung mit umgelenktem
  `user.home`; Modus „ohne“: nicht einrichten, Scan, Beenden; Modus „einrichten“: Einrichten mit Testpasswort,
  Eintrag schreiben, Beenden, neuer Tresor auf derselben Ablage verlangt Passwort), `SpurenfreiheitIT` ergänzt
  (Modus „ohne“ → keine Spur außer den vorab angelegten Ordnern; Modus „einrichten“ → genau
  `heim/AppData/Local/SkillShield/skillshield-tresor.bin` bzw. `heim/.local/share/skillshield/…`; `LOCALAPPDATA` der
  zweiten JVM zeigt auf einen leeren Fallenordner, der leer bleibt; anderes Arbeitsverzeichnis; der echte Tresorort
  des Testrechners ist vor und nach dem Lauf in Existenz, Größe und Änderungszeit gleich; Klassenpfad der zweiten JVM
  um die vault-Testklassen ergänzt), `StartbareJarIT` ergänzt (keine `skillshield-tresor.bin` in JAR und
  Auslieferungsordner), `TresorAnleitungTest` (Formattabelle der Anleitung stimmt mit den Produkt- und
  Referenzkonstanten überein; alle Meldungen aus `Texte` stehen in der Anleitung; G-1 bis G-18 genannt),
  `TresorGrenzenVollstaendigTest` (jede G-n hat einen Test `bekannteGrenze_gN_…`).
- **Inhalt der Anleitung (AK-37, AK-38):** Was der Tresor ist; Ort und Name; Entsperren bei jedem Start;
  Passwortregeln; vergessenes Passwort = Inhalt verloren, kein Hintertürchen, Zurücksetzen; Passwort ändern; „Ohne
  Tresor fortfahren“; Sicherung durch Kopieren der Datei (Kopie mit demselben Passwort entsperrbar; ältere Kopie
  zurückgespielt wird nicht erkannt, G-8); Meldungen; Format 1.2 (Tabelle) samt Anleitung zur unabhängigen
  Gegenprobe; liegengebliebene `*.neu`-Dateien; Grenzen G-1 bis G-18; Hinweis für Administratoren (keine zentrale
  Wiederherstellung, Datei nicht in Roaming/Cloud verschieben).
- **AK:** AK-1, AK-2, AK-7, AK-13, AK-14 (Programmlauf), AK-24 (Bericht), AK-25, AK-32, AK-33, AK-37, AK-38, AK-39
  (Vollständigkeit), AK-40 (Abschlussbericht).
- **Prüfhinweise:** security: Produktstart liest den Ort nur über `amBenutzerort()`; ohne Handlung keine Spur;
  Anleitung nennt G-13 ehrlich. qa: Gesamtbericht mit allen Grenzen, gemessenen Zeiten, übersprungenen Tests,
  Bestandsumstellungen; `mvn clean verify` grün.

### Zuordnung AK → Task

| AK | Task | AK | Task | AK | Task |
|----|------|----|------|----|------|
| 1 | T-4, T-6, T-7 | 15 | T-3 | 29 | T-4, T-5 |
| 2 | T-1, T-5, T-7 | 16 | T-2, T-3 | 30 | T-4, T-6 |
| 3 | T-4, T-6 | 17 | T-3, T-4 | 31 | T-3 bis T-6 |
| 4 | T-4, T-6 | 18 | T-2, T-3, T-4 | 32 | T-5, T-7 |
| 5 | T-4, T-6 | 19 | T-3, T-4 | 33 | T-3, T-7 |
| 6 | T-4, T-6 | 20 | T-1, T-4, T-6 | 34 | T-6 |
| 7 | T-4, T-6, T-7 | 21 | T-2, T-3, T-4 | 35 | T-6 |
| 8 | T-6 | 22 | T-3, T-4 | 36 | T-6 |
| 9 | T-2 bis T-6 | 23 | T-3, T-4, T-5 | 37 | T-7 |
| 10 | T-5 | 24 | T-3, T-5, T-7 | 38 | T-2, T-3, T-7 |
| 11 | T-4, T-6 | 25 | T-5, T-7 | 39 | T-3 bis T-7 |
| 12 | T-4, T-6 | 26 | T-4, T-5 | 40 | T-1, T-2, T-6, T-7 |
| 13 | T-4, T-7 | 27 | T-5 | | |
| 14 | T-1, T-6, T-7 | 28 | T-4, T-5, T-6 | | |

## 10. Grenze → Test

| Grenze | Test (`bekannteGrenze_gN_…`) | Task |
|--------|------------------------------|------|
| G-1 PBKDF2 nicht speicherhart | `TresorFormatTest` (Verfahren und 600 000 festgehalten) | T-3 |
| G-2 Speicher, JDK-Kopien | `TresorGrenzenTest` (Schlüsselfeld genullt, Kopien nicht prüfbar, Ergebnis V-7) | T-4 |
| G-3 schwaches langes Passwort | `TresorGrenzenTest` | T-4 |
| G-4 vergessenes Passwort | `TresorGrenzenTest` (Zurücksetzen leer, alter Inhalt unlesbar) | T-4 |
| G-5 Datei erkennbar | `TresorFormatTest` (Kennung, Größe ≈ Inhalt + 64) | T-3 |
| G-6 Kopie und Raten außerhalb | `TresorDateiGesamtTest` | T-5 |
| G-7 keine Fehlversuchsgrenze | `TresorGrenzenTest` | T-4 |
| G-8 Rückspielen | `TresorGrenzenTest` | T-4 |
| G-9 gleichzeitige Programme | `TresorGrenzenTest` (verschränkte Abfolge, Datei gültig) | T-4 |
| G-10 kein Sperren in der Sitzung | `TresorGrenzenTest`, `SitzungTresorTest` | T-4, T-6 |
| G-11 Iterationszahl bleibt | `TresorGrenzenTest` | T-4 |
| G-12 je Benutzer und Rechner | `TresorAblageOrtTest` | T-5 |
| **G-13 (neu)** Ort über `user.home` (Startbefehl, `JAVA_TOOL_OPTIONS`) umlenkbar | `TresorAblageOrtTest` | T-5 |
| **G-14 (neu)** nicht-NFC-Passwort erzeugt kurzlebigen `String` im JDK | `TresorGrenzenTest` (NFC/NFD gleicher Schlüssel) | T-4 |
| **G-15 (neu)** Zwischendatei nach hartem Absturz bis zum nächsten Speichern | `TresorSchreibstelleTest` | T-5 |
| **G-16 (neu)** Pfad oberhalb des Elternordners ungeprüft; Rennen Prüfen/Öffnen | `TresorSchreibstelleTest` | T-5 |
| **G-17 (neu)** Windows: Rechte geerbt, nicht gesetzt | `TresorSchreibstelleTest` | T-5 |
| **G-18 (neu)** Ordner wird nach dem Ersetzen nicht gesichert (Stromausfall: alter oder neuer Stand) | `TresorSchreibstelleTest` | T-5 |

## 11. Antworten auf die offenen Punkte

### An den architect (OF-1 bis OF-9, entschieden)

- **OF-1 Ort:** 1.6. Windows `<user.home>\AppData\Local\SkillShield\skillshield-tresor.bin`, sonst
  `<user.home>/.local/share/skillshield/…`; nur `user.home`, keine Umgebungsvariable, keine eigene Einstellung;
  Test über `TresorAblage.imOrdner(Path)` (Wächter). Roaming-Nachweis: Pfadtest, Messung V-1, zweite JVM.
- **OF-2 Format:** 1.2 und 1.3. Ganzer Kopf ist AAD; Längenfeld erlaubt die Erkennung abgeschnittener und verlängerter
  Dateien vor der Ableitung. Untergrenze für Tests: `Tresor.oeffnenMitIterationen` prüft 100 000 bis 1 000 000; der
  Produktstart nutzt `oeffnen` (600 000); Wächter verbietet den Testeinstieg im Produktivcode. Obergrenze gilt beim
  Lesen und Schreiben.
- **OF-3 Schnittstelle und Module:** konkrete Klasse `Tresor` mit Einträgen (2.2), keine Schnittstelle auf Vorrat.
  vault rechnet, io liest und schreibt, ui bedient, app verdrahtet. Keine neue Modulabhängigkeit; vault bekommt die
  Datei über zwei funktionale Schnittstellen (`Leser`, `Schreiber`), die app mit `ablage::lesen`, `ablage::ersetzen`
  füllt. Interne Test-JAR-Abhängigkeit (Kap. 4).
- **OF-4 Passwort im Speicher:** 1.5.
- **OF-5 Ablauf und Oberfläche:** 1.8. Hauptfenster zuerst, dann modaler Startdialog; Ableitung im `SwingWorker`;
  Zustand `volatile` veröffentlicht, Handlungen unter einer Sperre.
- **OF-6 Atomares Schreiben:** 1.7.
- **OF-7 Wächter:** 7.4.
- **OF-8 Anleitung und Gegenprobe:** `docs/betrieb/tresor-anleitung.md` (neben der Profil-Anleitung, nicht
  ausgeliefert). AK-16 über `ReferenzTresor` und die Gegenprobe in beide Richtungen; AK-38 über
  `TresorAnleitungTest` (Tabelle der Anleitung = Konstanten von Produkt und Referenz).
- **OF-9 Zeitfenster Lesen vor Schreiben:** keine Ableitung im Fenster, nur Lesen (≤ 1 MiB), AES-GCM mit gemerktem
  Schlüssel, Schreiben; beim Passwortwechsel wird der neue Schlüssel **vor** dem Lesen abgeleitet.

### Für `eigene-begriffe` (dessen OF-1, OF-6, OF-7, OF-9)

- Zugriff nur über `Sitzung.tresorbedienung().tresor()`: `zustand()`, `eintragLesen("begriffe")`,
  `eintragSchreiben("begriffe", bytes)`, `eintragEntfernen`, `namen()`. Diese Methoden lesen die Datei selbst neu;
  `eigene-begriffe` braucht keine eigene Lese- oder Schreibstelle und keine neue Wächter-Ausnahme.
- Zustandswechsel meldet `Sitzung.tresorGeaendert()` an die Beobachter; dort kann `eigene-begriffe` den Eintrag nach
  dem Entsperren lesen.
- Ergebnisse `VERAENDERT` (Zustand danach gesperrt), `NICHT_GESPEICHERT`, `GRENZE_UEBERSCHRITTEN`, `GESPERRT` sind
  fest; die Texte stehen in `Texte`.
- Für Generatoren und Fuzz: `Tresor.oeffnenMitIterationen(…, 100_000)` mit der In-Speicher-Ablage aus
  `TresorTestdaten` (keine Datei, kein `fsync`); einmal einrichten (≈ 0,2 s), danach kostet jedes Schreiben nur
  AES-GCM. Schreibvorgänge über die echte Datei kosten zusätzlich `fsync` (V: Millisekunden bis zweistellige
  Millisekunden) und sind für 100 000 Fälle ungeeignet.

## 12. Abweichungen von der Anforderung, Präzisierungen, neue Grenzen

- **Modulschnitt:** Zusätzlich betroffen ist `skillshield-io` (Ort, Lese- und Schreibstelle), wie bei
  `profil-grundlage`: Dort steht schon der Lesestellen-Wächter, und vault bleibt ohne Dateizugriff prüfbar.
- **AK-30 (Präzisierung, G-14):** Liegt ein Passwort nicht in NFC vor, erzeugt `java.text.Normalizer` zwangsläufig
  einen kurzlebigen `String`. Ohne NFC würde D-5 verletzt (gleiches Passwort, anderer Schlüssel).
- **AK-31:** `KlartextFreiheitTest` des Kerns sieht den Tresor nicht (Kern hängt von nichts ab); geprüft wird in
  `TresorKlartextFreiheitTest` (vault) und im erweiterten `KlartextFreiheitOberflaecheTest` (ui).
- **AK-36:** `GRENZE_UEBERSCHRITTEN` ist in diesem Feature nicht über die Oberfläche erreichbar und erscheint, falls
  doch, als „Tresor nicht gespeichert …“; damit bleibt es bei genau den genannten Meldungen.
- **AK-6:** Ein Passwort unter 12 oder über 128 Zeichen wird beim Entsperren ohne Ableitung als „Passwort falsch …“
  gemeldet (gleiche Meldung, keine Sperre, Datei byte-gleich).
- **AK-10/AK-27 „Gerät“:** unter Windows nicht als Datei anlegbar; geprüft über die Attributregel (`isOther`) mit
  nachgestellten Attributen, Verbindungspunkt und Ordner echt, symbolischer Link mit `Assumptions`.
- **AK-13 „Test am Schlüsselfeld“:** über eine paketinterne Testmethode, die das Feld liefert.
- **AK-29 „zweites Programm“:** zwei `Tresor`-Objekte auf derselben Ablage (vault: In-Speicher, io: echte Datei).
- **AK-25:** „löscht nie eine Datei außer seiner eigenen Zwischendatei“ – präzisiert: auch Reste früherer Abstürze
  mit exakt dem eigenen Namensmuster im eigenen Ordner (1.7 Schritt 4).
- **D-8 Startdialog:** erscheint nach dem Hauptfenster (modal darüber), nicht davor.
- **Neue Grenzen:** G-13 bis G-18 (Kap. 10); sie werden in die G-Liste der Anforderung nachgetragen (Hauptsitzung).

## 13. Risiken

- **R-1 Windows-Verhalten** (V-3 bis V-5): `ATOMIC_MOVE` über ein vorhandenes Ziel, `CREATE_NEW` mit NOFOLLOW,
  Junction-Erkennung. T-1 misst; bei Abweichung wird angehalten, bevor Produktcode entsteht.
- **R-2 Laufzeit:** Siegeltest über die Sitzung (7.2, siebenfach in T-6), Fuzz mit 300 Ableitungen, Integritätstest
  mit etwa 200 Ableitungen. Zeiten im Bericht; keine Menge gekürzt; über 15 Minuten je Test: melden.
- **R-3 Testvektoren:** Ohne Zugang zur Quelle keine KAT-Werte (anhalten statt erfinden).
- **R-4 Oberflächentests ohne Bildschirm:** Der modale `JDialog` ist nur mit Bildschirm prüfbar; die Logik liegt
  deshalb im `TresorFormular`. Übersprungene Dialogtests gelten als „nicht geprüft“.
- **R-5 Bestandstests:** Umstellungen nur nach 6.3; weitere Anschläge werden gemeldet.

## 14. Abweichungen von Plan.md

- **Kap. 4 (JCA AES-256-GCM + Bouncy Castle Argon2id):** Argon2id und Bouncy Castle entfallen; Schlüsselableitung
  mit PBKDF2-HMAC-SHA-256 (600 000 Iterationen) aus dem JDK. Grund: Fremdbibliotheks-Regel (Nachtrag 24.11.2026).
  Vorschlag für den Nachtrag der Hauptsitzung: „**Tresor (zu Kap. 4 und 11):** Beschlossen ist ein Tresor je Benutzer
  in `AppData\Local\SkillShield\skillshield-tresor.bin` mit AES-256-GCM und PBKDF2-HMAC-SHA-256 aus dem JDK, ohne
  Bouncy Castle und ohne Argon2id. Der Tresor ist die einzige benannte Ausnahme vom Grundsatz, dass das Produkt keine
  Datei schreibt.“
- **Kap. 5 (`Vault` als Schnittstelle):** umgesetzt als konkrete Klasse `Tresor` (deutscher Name wie im übrigen
  Code, keine Schnittstelle ohne zweite Umsetzung).
- **Kap. 7/11 (Tresor für Zuordnungstabellen, Auto-Lock, Clipboard-Clear):** nicht Teil dieses Features (Abgrenzung
  der Anforderung); der Tresor speichert benannte Einträge.
- Modulrichtung (Kap. 5) unverändert; keine neue Abhängigkeit zwischen Produktmodulen.

## 15. Zur Freigabe durch den Nutzer

1. **Ort der Datei:** `C:\Users\<Name>\AppData\Local\SkillShield\skillshield-tresor.bin`, bestimmt über die
   Java-Angabe des Benutzerordners. Wer den Startbefehl oder die Java-Startoptionen des Benutzers ändern kann, kann den
   Ort umlenken (G-13); das setzt Zugriff als dieser Benutzer voraus und gibt keinen Klartext preis.
   **Empfehlung: ja.**
2. **Unicode-Angleichung des Passworts:** Damit dasselbe Passwort von jeder Tastatur gleich wirkt, wird es
   angeglichen. In dem seltenen Fall, dass die Eingabe nicht schon angeglichen ist, legt Java dabei kurz eine nicht
   löschbare Textkopie im Speicher an (G-14). Alternative: keine Angleichung, dann kann man sich mit ungewöhnlichen
   Eingaben aussperren. **Empfehlung: Angleichung, Grenze hinnehmen.**
3. **Lesen und Schreiben der Datei im Modul `skillshield-io`** statt in `skillshield-vault` (der Tresor-Kern bleibt
   ohne Dateizugriff prüfbar). **Empfehlung: ja.**
4. **Sicheres Schreiben mit Festschreiben auf die Platte (`fsync`)**, wofür genau die Schreibstelle eine sonst
   verbotene Java-Schnittstelle (`FileChannel`) benutzen darf. Ohne das könnte ein Stromausfall direkt nach dem
   Speichern den Tresor unbrauchbar machen. **Empfehlung: ja.**
5. **Aufräumen:** Nach einem Absturz liegengebliebene Zwischendateien mit exakt dem eigenen Namensmuster werden beim
   nächsten Speichern im eigenen Ordner gelöscht; sonst nichts. **Empfehlung: ja.**
6. **Bedienung:** Hauptfenster erscheint zuerst, darüber sofort der Tresor-Dialog; in der Statuszeile ein Knopf
   „Tresor …“ (Alt+O) mit einem Menü der möglichen Handlungen. Dadurch ändern sich drei bestehende Tests der
   Oberfläche und des Lese-Wächters (nur Ergänzungen, Kap. 8.1). **Empfehlung: ja.**
7. **Interne Test-Bibliothek des Tresor-Moduls** (zentrale Testpasswörter für alle Module; drei POM-Einträge, kein
   neues Plugin, keine Fremdbibliothek). **Empfehlung: ja.**
8. Keine neue Fremdbibliothek, kein neues Build-Plugin, kein Netzwerkzugriff – dafür ist keine Freigabe nötig.

## Freigabe durch den Nutzer (03.12.2026)

Anforderung und Plan sind „wie empfohlen“ freigegeben. Damit gelten alle Empfehlungen aus diesem Plan: Ort über
`user.home` (G-13 angenommen), NFC-Angleichung des Passworts (G-14 angenommen), Lesen und Schreiben in
`skillshield-io`, `fsync` über `FileChannel` als benannte Ausnahme, Aufräumen eigener Zwischendatei-Reste, Knopf
„Tresor …“ in der Statuszeile samt Umstellung der drei genannten Bestandstests, Test-JAR für `vault` (drei
POM-Einträge, kein neues Plugin, keine Fremdbibliothek), „Tresor zurücksetzen“. Vorgabe des Nutzers („Weg 1“): nur
Bordmittel des JDK (AES-256-GCM, PBKDF2), Master-Passwort bei jedem Start. Zusätzlich entschieden: Ohne entsperrten
Tresor läuft der Scan weiter, mit dauerhaftem Hinweis (umgesetzt im Feature `eigene-begriffe`).
Start des ersten Tasks erst nach Abnahme von `server-hosts-erkennung` T-7.

## Nachtrag der Hauptsitzung zu T-1 (03.12.2026) – ERSETZT, nicht anwenden

> **Dieser Abschnitt ist überholt.** Es gilt allein die „berichtigte Fassung“ direkt darunter. Er bleibt nur zur
> Nachvollziehbarkeit stehen; seine Aussagen zu Iterationszahl (600 000), Wiederholversuch und Ursachen gelten nicht.

Die Messung (Windows 11, Temurin 21.0.13, NTFS, ohne Adminrechte) bestätigt V-1, V-2, V-4 bis V-7 und V-9/V-10.
Zwei Punkte präzisieren den Plan; beide sind von der Hauptsitzung entschieden:

1. **Zu Kap. 1.7 Schritt 6 und G-9 (für T-5):** `ATOMIC_MOVE` ersetzt eine vorhandene Datei, scheitert aber mit
   `AccessDeniedException`, solange ein anderer Strom das Ziel zum Lesen offen hat (zweites SkillShield,
   Virenscanner) oder das Ziel schreibgeschützt ist. Das Ziel bleibt dann unverändert. Festlegung: Die Lesestelle
   schließt ihren Strom vor jedem Ersetzen (try-with-resources); der Fall „Ziel gerade geöffnet“ ergibt
   `NICHT_GESPEICHERT`, die alte Datei bleibt gültig, es gibt keinen Wiederholversuch im Hintergrund und kein
   Ausweichen auf nicht-atomares Schreiben. T-5 testet den Fall (Ziel mit offenem Lesestrom → `NICHT_GESPEICHERT`,
   Zieldatei byte-gleich). G-9 wird um diesen Windows-Fall ergänzt.
2. **Zu Kap. 1.7 (Ordnerregel, für T-5):** Ein Verbindungspunkt (Junction) meldet mit `NOFOLLOW_LINKS`
   `isDirectory() == true` **und** `isOther() == true`. Ein „normaler Ordner“ ist daher nur
   `isDirectory() && !isOther() && !isSymbolicLink()`.
3. **Zu Kap. 1.5 (für T-6):** Die Client-Eigenschaft `JPasswordField.showRevealButton` gibt es in FlatLaf 3.6.1
   nicht. Der Anzeigeknopf wird ausdrücklich über `putClientProperty("FlatLaf.style", "showRevealButton: false")`
   abgeschaltet (gemessen). Kopieren/Ausschneiden sind ohne `JPasswordField.cutCopyAllowed` bereits gesperrt; die
   Eigenschaft wird nicht gesetzt.
4. **Messwerte Schlüsselableitung:** PBKDF2-HMAC-SHA-256 braucht auf diesem Rechner etwa 25 ms (100 000),
   110–123 ms (600 000) und 190–207 ms (1 000 000 Iterationen). Entsperren dauert also etwa 0,12 s statt etwa 1 s.
   Der Standard bleibt bei 600 000 (OWASP-Richtwert); die Iterationszahl steht in der Datei und kann später erhöht
   werden. `destroy()` wird von den Schlüsselobjekten des JDK nicht unterstützt (G-2 gilt unverändert).
5. **Nicht geprüft:** symbolische Links (ohne Sonderrecht unter Windows nicht anlegbar); Junctions sind geprüft.
6. **Zusätzliche Testdatei:** `TresorPasswortFeldMessungTest` liegt im Modul `app`, weil FlatLaf nur dort auf dem
   Klassenpfad ist.

## Nachtrag der Hauptsitzung zu T-1, berichtigte Fassung (03.12.2026) – gilt vorrangig

Diese Fassung ersetzt den Nachtrag direkt darüber und geht dem **gesamten** Plantext und der Anforderung vor, wo sie
abweicht – nicht nur in Kap. 1.5, 1.6 und 1.7 (siehe besonders Punkt 4 zur Iterationszahl, die an vielen Stellen
steht). Messung: Windows 11, Temurin 21.0.13, NTFS, ohne Adminrechte, ein Rechner.

**Ergebnis je Vermutung:** V-1, V-2, V-4, V-5, V-6, V-7, V-9 bestätigt; V-3 und V-8 mit Abweichung bestätigt
(Punkte 1 und 3); V-10 ist die Liste der betroffenen Bestandstests im Bericht des engineers (durch Lesen ermittelt,
keine Messung). Symbolische Links: nicht geprüft (ohne Sonderrecht nicht anlegbar); Junctions geprüft.

1. **V-3, zu Kap. 1.7 Schritt 6 und G-9 (für T-5):** Gemessen ist: `ATOMIC_MOVE` ersetzt eine vorhandene Datei;
   es scheitert mit `AccessDeniedException`, solange ein Lesestrom **desselben Prozesses** das Ziel offen hat oder
   das Ziel schreibgeschützt ist; das Ziel bleibt dann unverändert. Nicht gemessen, aber als Ursache anzunehmen: ein
   zweites SkillShield oder ein Virenscanner mit offenem Handle. Festlegung:
   - Die Lesestelle schließt ihren Strom vor jedem Ersetzen (try-with-resources).
   - Wiederholregel, genau: Wiederholt wird **nur** bei `AccessDeniedException` (dem gemessenen Fall) und nur
     **derselbe** `ATOMIC_MOVE` mit denselben Pfaden. Ablauf: Versuch 1; bei `AccessDeniedException` 100 ms warten,
     Versuch 2; bei `AccessDeniedException` 100 ms warten, Versuch 3; danach kein weiterer Versuch. Also höchstens
     3 Versuche und höchstens 200 ms Wartezeit, synchron im aufrufenden Faden. Jede andere Ausnahme – ausdrücklich
     auch `AtomicMoveNotSupportedException` (AK-26) und jede sonstige `IOException` – beendet das Speichern sofort
     ohne Wiederholung. Kein Ausweichen auf nicht-atomares Schreiben, kein Hintergrund-Wiederholen.
   - Die Wartezeit läuft über einen ersetzbaren Haken der Schreibstelle (paketintern, im Produkt `Thread.sleep(100)`,
     nur im Test ersetzbar; per Wächter wie die übrigen Testeinstiege geschützt). Tests hängen damit nicht von der
     Uhr ab: Der Haken zählt die Aufrufe und löst im Test die Störung auf.
   - Danach `NICHT_GESPEICHERT`; die alte Datei bleibt byte-gleich; die Zwischendatei wird entfernt.
   - Scheitert ein Passwortwechsel so, bleibt der Zustand im Speicher beim alten Schlüssel und Salt; die Oberfläche
     sagt eindeutig, dass das Passwort **nicht** geändert wurde (für T-4/T-6).
   - T-5 testet ohne Zeitabhängigkeit: (i) Ziel mit dauerhaft offenem Lesestrom → genau 3 Versuche, 2 Aufrufe des
     Warte-Hakens, `NICHT_GESPEICHERT`, Zieldatei byte-gleich, keine Zwischendatei übrig; (ii) der Warte-Haken
     schließt beim ersten Aufruf den störenden Lesestrom → Versuch 2 gelingt, Ergebnis `OK`, neuer Inhalt lesbar;
     (iii) eine nachgestellte `AtomicMoveNotSupportedException` → genau 1 Versuch, kein Aufruf des Warte-Hakens,
     `NICHT_GESPEICHERT`.
2. **V-5, zu Kap. 1.7 (Ordnerregel, für T-5):** Ein Verbindungspunkt meldet mit `NOFOLLOW_LINKS`
   `isDirectory() == true` und `isOther() == true`. „Normaler Ordner“ heißt `isDirectory() && !isOther() &&
   !isSymbolicLink()`. Folge für die Anleitung: Ist `AppData\Local` in einer verwalteten Umgebung selbst ein
   Verbindungspunkt, ist der Tresor dort nicht benutzbar (sichere Richtung).
3. **V-8, zu Kap. 1.5 (für T-6):** Die Client-Eigenschaft `JPasswordField.showRevealButton` gibt es in FlatLaf 3.6.1
   nicht. Der Anzeigeknopf wird über `putClientProperty("FlatLaf.style", "showRevealButton: false")` abgeschaltet.
   Der Schlüssel lässt sich im Modul `ui` als Zeichenkette setzen (dort gibt es kein FlatLaf); die **Wirkung** wird
   im Modul `app` geprüft, wie in der Messung. `JPasswordField.cutCopyAllowed` wird nie gesetzt; gelesen wird nur
   über `getPassword()`. Gemessen ist `getSourceActions() == NONE`; T-6 prüft zusätzlich, dass `copy()` und `cut()`
   (Strg+C, Strg+X) die Zwischenablage nicht füllen.
4. **V-6, Iterationszahl – Änderung von D-2 der Anforderung (betrifft auch AK-16, G-1, OF-F3):** Überall, wo in
   Anforderung oder Plan „600 000“ als Standard steht, gilt ab jetzt **1 000 000**. Das sind im Plan: Kap. 0
   (Zusammenfassung), Kap. 1.2 (Feld 11, Standard beim Anlegen), Kap. 2.2 (`STANDARD_ITERATIONEN = 1_000_000` und
   der Kommentar bei `oeffnen`), die Tabelle der Vermutungen (V-6 bleibt als Messung dreier Stufen bestehen), T-4
   `TresorDauerTest` (Entsperren mit **1 000 000** Iterationen ≤ 3,5 s, die Grenze aus V-6; Zahl im Bericht), Kap. 10
   (G-1-Test hält Verfahren und **1 000 000** fest), die Stelle zum Produktstart über `oeffnen`, und Kap. 14 (Text
   für den Plan.md-Nachtrag: PBKDF2-HMAC-SHA-256 mit 1 000 000 Iterationen). In der Anforderung: D-2, AK-16, G-1,
   OF-F3. T-2 (Referenz, Formatvektor), T-3 und T-4 bauen mit 1 000 000. Begründung: PBKDF2-HMAC-SHA-256 braucht auf diesem Rechner etwa
   25 ms (100 000), 110–123 ms (600 000) und 190–207 ms (1 000 000). Auf Empfehlung von security wird der
   **Standard auf 1 000 000 Iterationen** gesetzt (bisher 600 000): etwa 0,2 s Entsperrzeit hier, rund 1 s auf einem
   fünfmal langsameren Rechner, Angriffsaufwand ×1,67. Die Lesegrenzen 100 000 bis 1 000 000 bleiben. Richtigstellung:
   Die Zahl einer **bestehenden** Datei ändert sich nur beim Passwortwechsel oder Zurücksetzen (G-11); eine spätere
   Erhöhung über 1 000 000 bräuchte eine neue Formatversion. qa misst die Dauer im Abnahmebericht.
5. **V-7, zu G-2:** `destroy()` wird von `PBKDF2KeyImpl` und `SecretKeySpec` nicht unterstützt. Zusätzlich hält das
   Ergebnis von `generateSecret` intern eine Kopie des Passworts und einen mit dem Passwort geschlüsselten Mac (laut
   Klassenstruktur des JDK, von security mit `javap` gelesen – nicht durch einen Test gemessen); beides
   wird erst durch die Speicherbereinigung freigegeben und ist nicht von außen löschbar. G-2 nennt das ausdrücklich.
   Für T-4: das Schlüsselobjekt der Ableitung nur lokal halten und sofort verwerfen; `clearPassword()`, eigenes
   `char[]` und eigenes `byte[]` überschreiben.
6. **V-2, zu Kap. 1.6 und G-13:** `user.home` kommt unter Windows aus dem Benutzerprofil; `USERPROFILE`, `HOMEDRIVE`
   und `HOMEPATH` lenken nicht um. Umlenkbar ist es über `-Duser.home`, `JAVA_TOOL_OPTIONS`, `JDK_JAVA_OPTIONS` und
   (von security nachgemessen) `_JAVA_OPTIONS`, bei einem Installationspaket auch über dessen Java-Optionen. Alle
   Wege setzen voraus, dass jemand bereits als dieser Benutzer handelt. Ein Benutzerordner auf einem Netzlaufwerk
   (UNC) bleibt erlaubt: Dort liegt nur das Chiffrat, und ein Verbot würde den Tresor in Umgebungen mit umgeleiteten
   Profilen unbenutzbar machen; die Anleitung nennt es.
7. **Zusätzliche Testdatei:** `TresorPasswortFeldMessungTest` liegt im Modul `app`, weil FlatLaf nur dort auf dem
   Klassenpfad ist.
8. **Hinweise von security für T-2 bis T-7 (verbindlich):** Testvektoren nur wörtlich aus der Quelle (RFC 7914
   Kap. 11; GCM-Testfall), Passwörter der Vektoren als Hex oder aus Teilen; Nonce bei jedem Verschlüsseln 12 frische
   Byte aus `SecureRandom` und neue `Cipher`-Instanz, nie aus einem Zähler; ganzer 47-Byte-Kopf als AAD; erst
   Struktur prüfen, dann ableiten; Iterationszahl vorzeichenlos lesen; bei `AEADBadTagException` keinen Teilklartext
   verwenden; Reihenfolge `force(true)`, schließen, `ATOMIC_MOVE`; nur das eigene Namensmuster aufräumen (NOFOLLOW,
   nur normale Dateien, höchstens 16); Meldungen und `toString()` mit festen Texten ohne Pfad, Iterationszahl, Salt,
   Nonce und ohne weitergereichte Ursache; Anleitung nennt Volumenschattenkopien; `SpurenfreiheitIT` lenkt in der
   zweiten JVM `user.home` und `LOCALAPPDATA` um und entfernt alle drei Optionsvariablen.
9. **Ergänzungen nach Durchlauf 2 (security, verbindlich):** (a) Jeder Wiederholversuch nach Punkt 1 verwendet
   dieselbe, vollständig geschriebene und mit `force(true)` gesicherte Zwischendatei; es wird nichts neu geschrieben
   und keine neue Nonce erzeugt. (b) T-5 hat einen eigenen Testfall: Nach einem erfolgreichen Passwortwechsel liegen
   keine Zwischendateien mit dem eigenen Namensmuster mehr im Ordner (G-15). (c) Die Anleitung sagt ehrlich: Liegt
   das Benutzerprofil auf einem Netzlaufwerk, können Server-Administratoren und Datensicherungen die verschlüsselte
   Tresordatei lesen und Passwörter ohne Zeitgrenze durchprobieren (G-6); dort kommt es besonders auf ein starkes
   Passwort an. Dasselbe gilt für Sicherungen und Volumenschattenkopien.
10. **Klarstellungen nach Durchlauf 3 (reviewer und security PASS):**
    - **AK-20 (Dauer):** Mit dem Standard 1 000 000 gilt für das Entsperren die Grenze **3,5 s** (statt 2 s); gemessen
      sind hier etwa 0,2 s. Die Erläuterungen „≈ 1 s“ (Kap. 1.x) und „etwa 2 Sekunden“ (S-2) sind durch die Messung
      überholt. „Kap. 0“ in Punkt 4 enthält keine Zahl und ist gegenstandslos.
    - **Warte-Haken (für T-5), Bedingungen von security:** (1) kein veränderbares statisches Feld – der Haken kommt
      über einen paketinternen Konstruktor oder eine Fabrikmethode in ein `final`-Feld; der öffentliche Weg setzt fest
      `Thread.sleep(100)`; ein Wächter prüft, dass kein Produktivcode den Testeinstieg aufruft. (2) Der Haken bekommt
      weder Pfad noch Inhalt, nur die Nummer des Versuchs. (3) Bei `InterruptedException` wird das Unterbrechungs-Flag
      wiederhergestellt und das Speichern sofort beendet (`NICHT_GESPEICHERT`, kein weiterer Versuch); wirft der Haken,
      löscht das `finally` trotzdem die eigene Zwischendatei; je ein Testfall. Die Positivliste der erlaubten APIs für
      `TresorSchreibstelle` (Kap. 7.4, `LeseStellenTest`) wird um genau `Thread.sleep` an dieser einen Stelle erweitert.
    - **Erwartung zur Wiederholregel:** Hält ein fremdes Programm das Ziel ohne Lösch-Freigabe offen, meldet das JDK
      möglicherweise eine allgemeine `FileSystemException` statt `AccessDeniedException`; dann wird nicht wiederholt
      und sofort `NICHT_GESPEICHERT` gemeldet (sichere Richtung). Die Regel bleibt; der Bericht zu T-5 nennt das.
    - **Für T-2 (security):** Der eingefrorene Formatvektor darf aus Zeitgründen mit 100 000 Iterationen gebaut sein;
      zusätzlich wird ein Fall mit 1 000 000 im Kopf geprüft, damit Standard und Obergrenze im Prüfstand liegen.
11. **Abgenommen im 3. Durchlauf** (reviewer, security, qa PASS; 03.12.2026). Vollständiger Build grün (core 6982,
    io 70 mit 4 übersprungen, vault 14, ui 639 mit 2 übersprungen, app 107). Nicht geprüft: zwei Symlink-Fälle zu
    `CREATE_NEW` (ohne Sonderrecht nicht anlegbar); fremder Prozess mit offenem Handle. Im echten Benutzerordner und
    im Temp-Ordner haben die Tests nichts hinterlassen (qa hat nachgesehen).

## Nachtrag der Hauptsitzung zu T-2 (03.12.2026) – gilt vorrangig vor Kap. 7.3

reviewer und security haben T-2 im 1. Durchlauf mit FAIL zurückgegeben (security: mittel). Die Testvektoren stimmen
(von security mit OpenSSL unabhängig vom JDK nachgerechnet, auch beide Formatvektoren). Die Lücken liegen im Zuschnitt
des Prüfstands nach Kap. 7.3; die Hauptsitzung legt fest:

1. **Schreibseite in den eingefrorenen Prüfstand (security, mittel).** `Pruefling` bekommt eine Schreibmethode,
   z. B. `byte[] verschluesseln(char[] passwort, SortedMap<String, byte[]> eintraege)` (Iterationen nach
   Produktstandard 1 000 000). Eingefroren geprüft wird an Dateien, die der Prüfling selbst geschrieben hat:
   (a) die Referenz entschlüsselt jede zu genau dem Inhalt; (b) Kopffelder: Kennung, Version 1, Verfahren 1,
   Iterationszahl 1 000 000, L = Größe − 47; (c) bei mindestens 1 000 Schreibvorgängen mit gleichem Passwort und
   gleichem Inhalt sind alle Nonces verschieden und alle Salts wie vom Plan verlangt; (d) ein geändertes Kopfbyte
   einer Prüfling-Datei lässt die Referenz scheitern (AAD wirklich gebunden); (e) Gegenproben-Attrappen „feste
   Nonce“, „ohne AAD verschlüsselt“ und „AES/CTR statt GCM“ fallen auf. Salt-Wechsel beim Passwortwechsel und Lesen
   vor Schreiben bleiben in T-4 (brauchen den Zustand des Tresors).
2. **Zwei Schalter statt einem (reviewer).** Der Prüfstand wird in zwei Teilen gegen das Produkt geschaltet:
   Teil „Format“ (Struktur, Entschlüsseln, Verschlüsseln nach Punkt 1) mit T-3, Teil „Entsperren“ (Passwortlänge vor
   der Ableitung, NFC, Zustandsregeln) mit T-4; je ein Produkttest. Als erlaubte Änderungen nach dem Einfrieren gelten
   **nur**: die beiden Schalter, die Verdrahtung des Produkts (`produkt()`-Methoden) und das Eintragen von Ist-Zahlen;
   das Klassen-Javadoc nennt das wörtlich.
3. **Ableitungszähler (beide Prüfer).** Der Nachweis „keine Ableitung vor bestandener Struktur“ stützt sich auf den
   Zähler des Prüflings. Für T-3 verbindlich: Das Produkt zählt in seiner einzigen Ableitungsstelle
   (`Schluesselableitung`), und ein Wächter belegt, dass es keine zweite Stelle mit `PBKDF2`/`SecretKeyFactory` gibt.
4. **Abhängigkeitsprüfung:** security konnte `dependency-check` nicht ausführen (vom Berechtigungssystem abgelehnt).
   Das gilt als „nicht ausgeführt“ und wird dem Nutzer gemeldet. Die pom-Änderung in T-2 fügt keine Abhängigkeit
   hinzu (nur die Ausführung `test-jar` des schon verwalteten `maven-jar-plugin`).
5. **Nonce-Zufälligkeit im eingefrorenen Prüfstand (security, Durchlauf 2, mittel).** „Alle Nonces verschieden“
   genügt nicht: Ein Zähler, ein Zufallsanfang plus Zähler oder eine Zeit-Nonce besteht das, wäre aber wegen G-11
   (gleicher Schlüssel über Programmstarts) gefährlich. Zusätzlich eingefroren, über alle Nonces der Schreibprüfung
   (N ≥ 1 003): (i) Bitbalance – je Bitposition (96) liegt die Zahl der Einsen in N/2 ± N/10; (ii) die ersten 8 Byte
   aller Nonces sind paarweise verschieden, ebenso die letzten 8 Byte; (iii) Gegenproben-Attrappen „Zähler-Nonce“,
   „Zufallsanfang plus Zähler“ und „Zeit-Nonce“ schlagen mit eigener Verstoß-Art an.
   **Für T-3 verbindlich (Wächter):** In der einzigen Verschlüsselungsstelle des Produkts kommt die Nonce je Aufruf
   frisch aus `SecureRandom.nextBytes(new byte[12])`; verboten sind dort `java.util.Random`, `System.nanoTime`,
   `System.currentTimeMillis`, Zählerfelder und eine als Feld gehaltene Nonce; je Verschlüsselung eine neue
   `Cipher`-Instanz.
6. **Bedingungen für T-3 aus dem Zuschnitt des Prüfstands (reviewer, Durchlauf 2):** (a) `TresorFormat` nimmt zum
   Verschlüsseln einen schon abgeleiteten Schlüssel samt Salt und Iterationszahl entgegen (das Produkt braucht das
   ohnehin für „Eintrag schreiben“ mit gemerktem Schlüssel, G-11); die Prüfstand-Hülle nutzt nur diese üblichen
   Einstiege. (b) T-3 ändert am Prüfstand nur `AKTIV_FORMAT` und die Verdrahtung `produktFormat()`; die Hülle steht
   in einer neuen Testdatei. (c) Der Ableitungszähler in `Schluesselableitung` ist ein bewusst vorgesehener
   Produkt-Haken (paketintern, nur lesbar), ebenso der Einstieg mit vorgegebenem Salt und vorgegebener Nonce für den
   Formatvektor; beide sind per Wächter vor Aufruf aus dem Produktivcode geschützt.
7. **Ergänzung der Wächter-Vorgabe für T-3 (security, Durchlauf 3, niedrig):** Ein Zufallsgenerator mit festem Seed
   besteht jede Prüfung von außen, wiederholt aber seine Nonces in jeder Sitzung. Deshalb gilt in der
   Verschlüsselungsstelle des Produkts zusätzlich zu Punkt 5: Erlaubt ist nur `new SecureRandom()` ohne Argumente,
   als einziges Feld oder lokal erzeugt. Verboten sind `setSeed`, `SecureRandom.getInstance`, `new SecureRandom(`
   mit Argument sowie `MessageDigest` und `Mac` in `TresorFormat`. Die Zufallsquelle ist nicht von außen
   austauschbar. Der Einstieg mit vorgegebener Nonce für den Formatvektor (Punkt 6c) bleibt die einzige Ausnahme
   und ist per Wächter vor Aufrufen aus dem Produktivcode geschützt.
8. **Stand:** reviewer und security PASS im 3. Durchlauf. Die statistische Nonce-Prüfung belegt Zufälligkeit nur von
   außen; die Bauart sichert allein der Wächter nach Punkt 5 und 7.
9. **Abgenommen im 3. Durchlauf** (reviewer, security, qa PASS; 04.12.2026). Vollständiger Build grün (core 6982,
   io 70, vault 99 mit 2 bewusst übersprungenen Produkttests, ui 639, app 107). `TresorPruefstandTest` lief zusätzlich
   fünfmal einzeln fehlerfrei (je etwa 78 s). Das Test-JAR des vault-Moduls entsteht; weder das normale vault-JAR
   noch die startbare JAR enthalten Testklassen. **Der Prüfstand ist ab jetzt eingefroren**; erlaubt bleiben nur die
   beiden Schalter, die `produkt…()`-Verdrahtung und Ist-Zahlen. Nicht ausgeführt: die Abhängigkeitsprüfung
   (`dependency-check`, vom Berechtigungssystem abgelehnt; keine neue Abhängigkeit in T-2).

## Nachtrag der Hauptsitzung zu T-3 (04.12.2026) – gilt vorrangig

reviewer und security haben T-3 im 1. Durchlauf mit FAIL zurückgegeben (security: mittel). Die Kryptografie ist
korrekt (von security mit OpenSSL nachgerechnet; Katalog, 231 Byte-Änderungen, 10 000 Mutationen und 20 009
authentifizierte bösartige Klartexte ohne Befund). Der Prüfstand ist nachweislich nur an Schalter und Verdrahtung
geändert. Festlegungen:

1. **Passwort und NFC (security, mittel) – Berichtigung von Kap. 1.x (Plan Z. 158), D-11, AK-30 und G-14.**
   Gemessen am Bytecode des JDK: `Normalizer.isNormalized` und `Normalizer.normalize` rufen beide zuerst
   `toString()` auf. `CharBuffer.wrap(passwort)` erzeugt also bei jedem Aufruf einen nicht löschbaren `String` mit dem
   ganzen Passwort, auch wenn es schon in NFC vorliegt. Regel ab jetzt:
   - Vorprüfung ohne Normalizer: Sind alle Zeichen des Passworts kleiner als U+0300, liegt es sicher in NFC vor;
     dann wird nur das Feld kopiert (`Arrays.copyOf`), es entsteht kein `String`.
   - Nur sonst wird der Normalizer benutzt. `Normalizer.isNormalized(` ist im Produkt verboten (Wächter).
   - **G-14, berichtigter Wortlaut:** Enthält das Passwort mindestens ein Zeichen ab U+0300 (kombinierende Zeichen,
     aber auch z. B. `€`, griechische oder kyrillische Buchstaben, Emoji), entstehen beim Angleichen bis zu zwei
     nicht löschbare `String`-Kopien des Passworts, die bis zur Speicherbereinigung im Speicher bleiben. Passwörter
     nur aus Zeichen unter U+0300 (ASCII, deutsche Umlaute und `ß` als Einzelzeichen, übliche westeuropäische
     Buchstaben) sind nicht betroffen. Das ist weiter als die bei der Freigabe genannte Fassung („in seltenen
     Fällen“) und wird dem Nutzer gemeldet; die Anleitung nennt es.
2. **Wächter für Nonce und Einstiege härten (beide Prüfer, mittel).** Der `VaultQuellenWaechterTest` wird so gefasst,
   dass die von security gemessenen Umgehungen (a)–(g) und die vom reviewer genannten anschlagen:
   - Zählung über Token statt über `name(`: `verschluesselnMitVorgaben` genau 1 Vorkommen im Produkt (die
     Definition; auch keine Methodenreferenz); `verschluesselnMitNonce` genau 3 (Definition plus je ein Aufruf in
     `verschluesseln` und `verschluesselnMitVorgaben`); `ableitungen` außerhalb von `Schluesselableitung` 0.
   - In der Verschlüsselungsstelle steht wörtlich `new GCMParameterSpec(TAG_BYTES * 8, nonce)`.
   - Die Rümpfe von `verschluesseln` und `neuerSalt` sind auf ihren leerzeichen-geglätteten Text festgelegt; zwischen
     `nextBytes` und dem Aufruf steht keine weitere Anweisung.
   - FELD als Positivliste und für **alle** Klassen des Moduls: nur `static final`-Konstanten einfacher Typen mit
     Initialisierer, `KENNUNG` und das eine Zufallsfeld; kein `byte[]`-, Feld- oder Pufferfeld, kein nicht-finales
     statisches Feld (Ausnahme: der Ableitungszähler in `Schluesselableitung`, ausdrücklich benannt).
   - Quellen rekursiv lesen (`Files.walk` über `src/main/java`); jedes `java.`/`javax.`-Vorkommen außerhalb von
     Importzeilen gegen die Positivliste aus Kap. 4 prüfen; Leerraum glätten, bevor nach `throw` gesucht wird;
     `throw` nur mit `new` und Literal oder ohne Argument (kein `throw e;`, keine Fabrikmethode mit Ursache).
   - Je Umgehung ein Selbsttest, der genau diese Umgehung nachstellt.
3. **Hülle des Prüfstands (reviewer):** `TresorProduktPruefling` reicht die Einträge des Produkts unverändert durch,
   auch bei Ausgang ungleich OK, damit die Teilklartext-Prüfung des Prüfstands das Produkt wirklich trifft.
4. **Tests zu G-1 und G-5 (reviewer):** `bekannteGrenze_g1_…` und `bekannteGrenze_g5_…` in `TresorFormatTest`, wie in
   Kap. 10 vorgesehen; Javadoc verweist darauf (nicht auf T-4).
5. **Zerleger räumt auf (security, niedrig):** Lehnt `Eintraege.zerlegen` einen authentifizierten Klartext ab, werden
   die schon kopierten Datenfelder überschrieben.
6. **Für T-4 vorgemerkt:** `TresorFormat.verschluesseln` prüft nicht, dass Salt und Iterationszahl zum übergebenen
   Schlüssel gehören; der `Tresor` stellt das beim gemerkten Schlüssel sicher und testet es. Kein `module-info`
   (Reflexion im selben Prozess liegt außerhalb des Bedrohungsmodells; als Grenze genannt).
7. **Stand nach Durchlauf 2:** security PASS (niedrig), reviewer FAIL wegen zweier weiterer Lücken im
   `VaultQuellenWaechterTest`. Für Durchlauf 3 festgelegt: (a) im Produktivcode des Moduls ist jedes `\u`
   (Unicode-Escape in jeder Schreibweise, auch mit mehreren `u`) und jedes einzelne `\r` ein Verstoß; (b) der Rumpf
   von `verschluesselnMitNonce` ist wie die anderen Rümpfe auf seinen geglätteten Text festgelegt; (c) Records des
   Moduls stehen auf einer Positivliste (`Kopf`, `Entschluesselt`), Typdeklarationen innerhalb von Methodenrümpfen und
   Enum-Konstanten mit Rumpf sind verboten, statische Initialisierer ebenso; (d) voll qualifizierte Namen mit `sun.`,
   `jdk.` oder `com.` sind verboten; (e) Fehlermeldungen des Wächters nennen Regel, Datei und den betroffenen
   Quelltextausschnitt (kein Geheimnis), bei festgelegten Rümpfen den geglätteten Ist-Text.
8. **Für T-4 festgelegt (reviewer):** Die FELD-Positivliste erlaubt bisher nur statische Konstanten. `Tresor` braucht
   nach Kap. 1.5 Instanzfelder (Schlüssel, Salt, Iterationszahl, Zustand, Leser/Schreiber, Sperre). T-4 erweitert die
   Positivliste um eine **benannte Ausnahme für `Tresor.java`** mit genau aufgezählten Feldern (Name und Typ), so wie
   der Zähler in `Schluesselableitung` benannt ist; keine pauschale Freigabe. Ein gehaltenes Nonce-Feld bleibt auch
   dort verboten.
9. **Stand nach Durchlauf 3:** reviewer und security PASS. Der Wächter erkennt alle 17 in drei Durchläufen
   gefundenen Umgehungen; die Absicherung der Nonce-Bauart (Prüfstand von außen, Wächter am Quelltext, Review je
   Änderung) gilt als angemessen. Der Produktcode ist seit Durchlauf 2 byte-gleich.
10. **Für T-4 mitzuerledigen (Anmerkungen, kein Mangel):** (a) Regel „kein Textblock (`"""`) im Produktivcode von
    vault“ mit Selbsttest (security: ein Textblock mit einzelnem Anführungszeichen kann Code vor dem Wächter
    verbergen – nur mit Täuschungsabsicht). (b) `scan` erkennt anonyme Klassen und lokale Typen grob (jede
    Kopfzeile mit `new … )` bzw. mit dem Token `class`); schlägt das in T-4/T-5 bei legitimem Code an
    (`try (… = new …()) {`, `Foo.class`), wird die Erkennung verfeinert, nicht der Code verbogen – im Bericht nennen.
    (c) `geaendert` vereinheitlicht die Zeilenenden vor dem Suchen (Selbsttest (e) hängt sonst an LF). (d) Der
    Schreibweg des `Tresor` läuft ausschließlich über `TresorFormat.verschluesseln`; die benannte FELD-Ausnahme für
    `Tresor.java` schließt ein Nonce-Feld und Nonce-Aliase aus.
11. **Abgenommen im 3. Durchlauf** (reviewer, security, qa PASS; 04.12.2026). Vollständiger Build grün (core 6982,
    io 70, vault 207 mit 1 bewusst übersprungenem Produkttest „Entsperren“, ui 639, app 107). Prüfstand-Teil „Format“
    läuft gegen das Produkt; sein Diff gegen `tg-t2-pruefstand` zeigt nur Schalter und Verdrahtung.
    `TresorPruefstandTest` und `TresorFormatTest` liefen zusätzlich dreimal einzeln fehlerfrei. Die startbare JAR
    enthält die neuen vault-Produktklassen (noch ungenutzt) und keine Testklassen.

## Nachtrag der Hauptsitzung zu T-4 (04.12.2026) – gilt vorrangig

reviewer FAIL, security PASS (niedrig) im 1. Durchlauf. security hat die Zustandslogik selbst gemessen (kein Entsperren
ohne richtiges Passwort, kein stilles Überschreiben, nach `sperren()` nur `GESPERRT`, 2 000 Schreibvorgänge mit 2 000
verschiedenen Nonces, Produktdatei mit OpenSSL entschlüsselt, Entsperren 201–208 ms). Festlegungen:

1. **Festlegungen des engineers, von reviewer und security bestätigt (ergänzen Kap. 1.4 und 2.2):**
   - Reihenfolge beim Einrichten und Passwortwechsel: Regeln → Ableitung → Datei neu lesen → Schreiben. Zwischen dem
     letzten Lesen und dem Ersetzen findet **keine** Ableitung statt (OF-9); das ist durch Tests zu belegen (Punkt 2).
   - `VERAENDERT` bedeutet: Der gemerkte Schlüssel ist verworfen, der Zustand folgt der frischen Datei (meist
     `GESPERRT`, auch `KEIN_TRESOR` oder `NICHT_LESBAR`). Aufrufer bilden ihre Anzeige nach `zustand()`, nicht allein
     nach dem Ergebnis. Eine zum Zustand unpassende Handlung liefert `VERAENDERT` bzw. `GESPERRT`.
   - `ohneTresorFortfahren()` ist im entsperrten Zustand wirkungslos; `entsperren()` im entsperrten Zustand prüft nur
     das Passwort.
2. **Für Durchlauf 2 (reviewer):** (a) `anonymerKopf` erkennt auch anonyme Klassen mit verschachteltem `new` im
   Konstruktorargument; (b) Tests belegen für `einrichten`, `passwortAendern`, `eintragSchreiben` und
   `eintragEntfernen`, dass der Ableitungszähler zwischen dem letzten Lesen und dem Ersetzen gleich bleibt, und für
   `einrichten`/`passwortAendern`, dass die Ableitung vor dem Lesen lag; (c) Tests für: authentifizierter, aber nicht
   zerlegbarer Klartext beim Entsperren (`NICHT_LESBAR`, kein Schlüssel übernommen, nichts geschrieben) und in der
   Live-Datei; Live-Datei mit gleichem Salt und gleicher Iterationszahl, aber verändertem Chiffrat oder Tag
   (`VERAENDERT`, Schlüssel überschrieben, nichts geschrieben).
3. **Klartext-Kopien in `Lesung` (security, niedrig):** `Lesung` hält genau eine Kopie des Inhalts; `inhalt()` gibt
   dem Aufrufer eine eigene Kopie, die er überschreiben kann; `Lesung` bekommt eine Methode, die die interne Kopie
   überschreibt (danach liefert `inhalt()` nichts mehr). G-2 nennt, dass bis dahin Klartext-Kopien im Speicher liegen.
4. **G-14, erneut berichtigt (security, niedrig):** Je Angleichen eines Passworts mit Zeichen ab U+0300 entstehen bis
   zu zwei nicht löschbare `String`-Kopien. Kommt die Wiederholung in anderer Normalform, wird auch sie angeglichen
   (dann bis zu vier). Der Wortlaut in Anforderung, `package-info` und Javadoc lautet „je Angleichen bis zu zwei,
   insgesamt gegebenenfalls mehr“. **Für T-6:** Die Live-Prüfung der Passwortlänge im Dialog läuft ohne Normalizer
   (nur wenn alle Zeichen unter U+0300 liegen; sonst wird die Länge erst beim Absenden geprüft), damit nicht bei
   jedem Tastendruck neue Kopien entstehen.
5. **Wächter PASSWORT/SCHREIBWEG (security, niedrig):** Der Rumpf von `ueberschreiben(char[])` und
   `ueberschreiben(byte[])` ist auf seinen geglätteten Text festgelegt; `ueberschreiben(feld)` zählt nur als
   unbedingte Anweisung direkt im `finally` (kein `if`, keine Schleife davor); eine Neuzuweisung eines
   Passwort-Parameters ist verboten. Selbsttests für `if (false) …`, `passwort = passwort.clone();` und einen
   geänderten Rumpf von `ueberschreiben`.
6. **Für T-5 festgelegt (security):** `Schreiber.ersetzen` wirft nach einem gelungenen `ATOMIC_MOVE` nie; Fehler beim
   anschließenden Aufräumen werden verschluckt. Sonst würde `passwortAendern` „nicht gespeichert, altes Passwort
   gilt“ melden, obwohl die Datei schon das neue Passwort trägt. T-5 testet das.
7. **Für T-6 festgelegt:** `aktualisieren()` und `sperren()` blockieren, solange eine Handlung läuft, und werden nie
   auf dem Ereignis-Thread aufgerufen, während eine Handlung läuft. Vor „Zurücksetzen“ ruft die Oberfläche
   `aktualisieren()` auf und warnt deutlich (ein vorübergehender Lesefehler führt zu `NICHT_LESBAR`, wo nur
   Zurücksetzen angeboten wird). Texte richten sich nach `zustand()`.
8. **Stand nach Durchlauf 2:** reviewer und security PASS (security: niedrig). Der Prüfstand ist weiter nur an den zwei
   Schaltern und zwei Verdrahtungen geändert; `TresorFormat`, `Eintraege`, `Kopf` sind byte-gleich zu `tg-t3-format`.
9. **Für T-5 mitzuerledigen (niedrig, kein Mangel der Abnahme):** (a) Nachweis, dass `Lesung.ueberschreiben()` die
   interne Kopie mit Nullen füllt (Rumpf im Wächter festlegen oder Test über eine Kopie des internen Felds);
   (b) Wächter: innere Typen in `Tresor.java` nur auf der Positivliste (`Leser`, `Schreiber`), jeder Kopf der
   Passwort-Methoden genau einmal im Modul, kein Typ im Modul trägt den Namen eines importierten JDK-Typs
   (`Arrays`, `Objects` …); (c) Regel LIVE prüft auch den Helfer `laengeNfc` und verbietet `pruefen(` und
   `pruefenMitNfc(` im Live-Weg; (d) gegenstandslosen Record-Eintrag für `Lesung` aus der Wächter-Tabelle streichen.
   **Für eigene-begriffe:** Der Abschnitt „Bytes nicht überschreiben“ (G-12 dort) ist überholt; das Feature ruft nach
   dem Auswerten `lesung.ueberschreiben()` auf und benutzt eine `Lesung` nur in einem Faden.
10. **Abgenommen im 2. Durchlauf** (reviewer, security, qa PASS; 04.12.2026). Vollständiger Build grün (core 6982,
    io 70, vault 354 ohne übersprungene Tests, ui 639, app 107). Beide Produkttests des eingefrorenen Prüfstands laufen
    gegen das Produkt. Die Tresor-Tests liefen zusätzlich dreimal einzeln fehlerfrei (je 258 Tests, etwa 2:30 min).
    Entsperren mit 1 000 000 Iterationen: von security und engineer gemessen etwa 0,2 s (Grenze 3,5 s im Test).

## Nachtrag der Hauptsitzung zu T-5 (04.12.2026) – gilt vorrangig

reviewer FAIL, security PASS (niedrig, aber ohne eigene Messung – Schwerpunkt „selbst nachmessen“ gilt als nicht
geprüft und wird im nächsten Durchlauf nachgeholt). Der Schreibablauf entspricht Kap. 1.7 und den Nachträgen.
Festlegungen:

1. **Testprobe darf nie den echten Benutzerort treffen (reviewer, wichtigster Punkt).** Jede zweite JVM, die
   `TresorAblage.amBenutzerort()` aufruft (`AblageProbe`, später die Probe in `SpurenfreiheitIT`), bekommt den
   erwarteten Heimpfad als Argument und bricht **vor jedem Zugriff** mit einem festen Wort ab, wenn `user.home` nicht
   genau dieser Pfad ist. Das gilt auch für die Fälle „relativ“ und „leer“. Zusätzlich prüft die Probe, dass der
   erwartete Pfad nicht das echte Benutzerprofil ist (Vergleich mit `USERPROFILE`/dem von der Eltern-JVM übergebenen
   echten Heimpfad).
2. **Abweichungen des engineers, angenommen:** siebter Stör-Schritt `AUFRAEUMEN` und zweiter Aufräumdurchgang nach dem
   Verschieben (beide teilen das Limit 16); Fehler beim Aufräumen **vor** dem Schreiben werden verschluckt, damit ein
   nicht löschbarer Rest das Speichern nicht dauerhaft blockiert; `Thread.currentThread().interrupt()` genau einmal.
   „Elternkomponente ist eine Datei“ ergibt unter Windows „kein Tresor“ (das Speichern scheitert dort sicher an der
   Elternprüfung).
3. **G-9, erweitert (security, niedrig):** `einrichten` liest die Datei neu und ersetzt dann per `ATOMIC_MOVE`.
   Entsteht eine Tresordatei genau zwischen diesem Lesen und dem Verschieben (zweites Programm richtet im selben
   Augenblick ein, oder ein Netzlaufwerk meldet kurz „Datei nicht vorhanden“), wird ein **ganzer vorhandener Tresor**
   durch den neuen leeren ersetzt. Betroffen ist die Verfügbarkeit (gemerkte Inhalte gehen verloren), nie die
   Vertraulichkeit. Entscheidung: als Grenze hinnehmen und ehrlich benennen (Anforderung, Javadoc, Anleitung in T-7).
   Ein nicht ersetzendes Anlegen (z. B. über einen harten Link) wäre ein eigener Ausbau mit Änderung der
   Schreiber-Schnittstelle und nur auf Wunsch des Nutzers.
4. **Für die Anleitung in T-7 (security, niedrig):** (a) G-16 genau: Wird der Tresorordner nach der Prüfung gegen einen
   Verbindungspunkt getauscht, entsteht die Zwischendatei am Ziel des Punkts, eine dort liegende
   `skillshield-tresor.bin` wird ersetzt und Reste mit dem Muster werden dort gelöscht; das setzt Schreibrecht im
   Benutzerprofil voraus und betrifft nur Chiffrat. (b) Netzlaufwerk: Eine Umbenennung kann beim Server gelingen,
   während der Rechner einen Fehler meldet; dann heißt es „nicht gespeichert, altes Passwort gilt“, obwohl schon das
   neue gilt. Bei „Passwort falsch“ nach einer solchen Meldung das neue Passwort versuchen.
5. **Wächter `LeseStellenTest` (security, niedrig; reviewer):** auch Methodenreferenzen (`Files::…`) prüfen;
   `provider(` und `toFile` im ganzen Modul io verbieten; `java.util.prefs` in `IO_VERBOTEN`; die neuen Regeln
   „Lese-/Schreibstelle nur aus der Ablage“ und „Benutzerort nur in der App, höchstens einmal“ als Methoden mit
   Selbsttests für Treffer und Nichttreffer; `Oeffner`, `lesen(Path, Oeffner)` und `lesen(InputStream)` in keinem
   Produktivcode außer `TresorLesestelle` selbst.

## Nachtrag der Hauptsitzung zu T-5, Durchlauf 2 (04.12.2026) – gilt vorrangig

reviewer FAIL (ein neuer Mangel), security PASS (drei Hinweise „niedrig“, diesmal mit eigenen Messungen). Die fünf
Mängel aus Durchlauf 1 sind behoben. Festlegungen für Durchlauf 3:

1. **Probe-Sicherung, zweite Sperre neu (ersetzt in Punkt 1 des vorigen Nachtrags das „darin“).** Der Temp-Ordner
   liegt unter Windows üblicherweise **im** Benutzerprofil; „erwarteter Pfad liegt im echten Heim“ ist deshalb kein
   Abbruchgrund. Die Probe bricht ab, wenn (a) `user.home` nicht genau das erwartete Argument ist (unverändert) oder
   (b) der erwartete Heimordner **derselbe Ordner** wie das echte Heim ist oder das echte Heim **enthält**. Verglichen
   wird nicht die Schreibweise, sondern der wirkliche Ort: `toRealPath()` beider Pfade (und zusätzlich
   `Files.isSameFile`), damit Kurznamen (`BENJAM~1`), ein angehängter Punkt und `\localhost\C$\…` erkannt werden.
   Lässt sich der wirkliche Ort nicht bestimmen (Pfad fehlt, Fehler): Abbruch. Die Tests dürfen nicht von der
   Schreibweise von `java.io.tmpdir` abhängen (Kurz- und Langform müssen beide laufen).
2. **Wächter:** In `TresorSchreibstelle` ist `Files::` ganz verboten (nur direkte Aufrufe, damit die Option
   `ATOMIC_MOVE` prüfbar bleibt). `::provider` gehört zu `IO_VERBOTEN`. Jeweils mit Selbsttest.

## Nachtrag der Hauptsitzung zu T-5, Durchlauf 3 (04.12.2026)

reviewer PASS, security PASS (höchste Schwere niedrig, mit eigenen Messungen). Offen, niedrig, **für T-7**:
`AblageProbe.darfLaufen` vergleicht den Heimordner, nicht den daraus berechneten Tresorordner. Ein Wegwerf-Heim, in dem
`AppData` ein Verbindungspunkt auf das echte `AppData` ist, würde nicht erkannt. Kein heutiger Test baut so etwas.
Die Probe für `SpurenfreiheitIT` (T-7) und `AblageProbe` vergleichen deshalb zusätzlich den wirklichen Ort von
`<erwartetes Heim>\AppData\Local` mit dem von `<echtes Heim>\AppData\Local` (`toRealPath`/`Files.isSameFile`) und
brechen bei Gleichheit ab. Weiter nicht geprüft: symbolische Links (ohne Sonderrecht nicht anlegbar), Netzlaufwerke,
POSIX-Rechte, Abhängigkeitsprüfung (`dependency-check` nicht freigegeben).

## Nachtrag der Hauptsitzung zu T-6 (04.12.2026)

Der Eintrag in `skillshield-ui/pom.xml` (Test-Abhängigkeit auf das Test-JAR von `skillshield-vault`, `scope test`) wurde
dem engineer vom Berechtigungssystem verweigert. Der Nutzer hat ihn am 04.12.2026 ausdrücklich freigegeben; die
Hauptsitzung hat ihn eingetragen. Keine neue Bibliothek, kein neues Plugin. Weitere pom-Änderungen bleiben gesperrt.

## Nachtrag der Hauptsitzung zu T-6, Durchlauf 1 (04.12.2026) – gilt vorrangig

reviewer FAIL (drei Testlücken), security PASS (vier Hinweise „niedrig“). Festlegungen für Durchlauf 2:

1. **Meldung, wenn die Tresordatei inzwischen fehlt (Ergänzung zu AK-36).** Liefert eine Handlung `VERAENDERT` oder
   `GESPERRT` und ist `zustand()` danach `KEIN_TRESOR`, zeigt die Oberfläche die zusätzliche feste Meldung
   „Tresordatei nicht mehr vorhanden. Bitte den Dialog schließen und den Tresor neu einrichten.“ statt „bitte neu
   entsperren“. AK-36 in der Anforderung wird um genau diese eine Meldung ergänzt. Sonst bleibt AK-36 unverändert.
2. **Angenommene Abweichungen:** `Tresorbedienung.startart()` liefert `Optional<Startart>`; Zusatzsatz bei
   `NICHT_GESPEICHERT` im Passwortwechsel; die Sitzung aktualisiert die Anzeige nach jedem Dialog;
   `beendenAnfordern` gibt `false` zurück, solange eine Handlung läuft; `antwortFuer` paketintern; Umstellungen über
   Plan 8.2 hinaus in `ZugaenglichkeitTest`, `TastaturTest`, `HauptPanelAufbauTest`, `SitzungLebenszyklusTest` (nur
   Zähler/Listen erweitert); benannte Ausnahme `ERLAUBTE_TRESOR_TYPEN` (genau fünf vault-Typen) in
   `LogikArchitekturTest`.
3. **Tests vergleichen Passwörter nie mit `assertArrayEquals`/`assertEquals`** (Plan Kap. 6), sondern mit
   `assertTrue(Arrays.equals(…), "<Fall>")`; kein `String` aus Testpasswörtern.
4. **HTML-Härtung:** `Bausteine.knopf` und der Tresor-Menüeintrag legen das Element leer an, schalten HTML ab und
   setzen erst dann den Text (wie `Bausteine.etikett`).
5. **Für T-7 (app, mit FlatLaf):** Wirkung der Kopiersperre und von `showRevealButton: false` unter FlatLaf messen
   (Aktionen für Strg+C/Strg+X gegen ein Feld mit eigener `Clipboard`, `copy()` ohne Wirkung).

## Nachtrag der Hauptsitzung zu T-7 (04.12.2026)

T-6 ist abgenommen (reviewer, security, qa PASS; Tag `tg-t6-oberflaeche`). Der im freigegebenen Plan genannte Eintrag
in `skillshield-app/pom.xml` (Test-Abhängigkeit auf das Test-JAR von `skillshield-vault`, `scope test`, Kap. „Dateien“
zu T-7) ist von der Hauptsitzung eingetragen, weil Subagenten keine pom ändern dürfen. Keine weitere pom-Änderung.
Für T-7 gelten zusätzlich: Nachtrag zu T-5 (Punkte 3 und 4: G-9, G-16, Netzlaufwerk in der Anleitung), Nachtrag zu
T-5 Durchlauf 3 (Probe vergleicht zusätzlich `<Heim>\AppData\Local`), Nachtrag zu T-6 Durchlauf 1 Punkt 5 (Messung der
Kopiersperre und von `showRevealButton: false` unter FlatLaf).
