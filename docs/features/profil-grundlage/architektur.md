# Architektur: Profil-Grundlage (Profildatei, konfigurierbare Muster, Programmnamen)

Feature-Kurzname: `profil-grundlage` (Feature 2 der Übersicht `docs/features/uebersicht-it-infrastruktur.md`).
Grundlage: `anforderung.md` (D-1 bis D-16, AK-1 bis AK-61, G-1 bis G-14, OF-F1 bis OF-F6, OF-1 bis OF-8),
`Plan.md` (Nachtrag vom 24.11.2026), Übersicht Abschnitte 2, 4, 5, Code-Stand nach `geheimnisse-erkennung` T-9
(Commit `16741d5`). Vorbild für Prüfstand und Vergleich alt gegen neu: `docs/features/geheimnisse-erkennung/architektur.md`.

Alle Aussagen über das heutige Verhalten stammen aus dem Lesen des Quelltexts. Ich kann keinen Code ausführen; mit
**(V)** markierte Angaben sind Vermutungen, die T-1 nachmisst, bevor Logik entsteht.

## 0. Zusammenfassung in normaler Sprache

- **Nichts Bestehendes wird angefasst.** `TextScanner`, `ConflictResolver`, `Recognizer`, `Finding`, `FindingType`,
  `Pseudonymizer`, `Reidentifier` und alle eingebauten Erkenner bleiben byte-gleich. Ohne Profil (und nach „Ohne
  Profil fortfahren“) ruft die Oberfläche denselben `TextScanner.standard()` auf wie heute.
- **Profil-Funde füllen nur Lücken.** Ein neuer `ProfilScanner` ruft erst den unveränderten Standard-Scanner auf und
  legt die Profil-Funde danach nur in die Stellen, die kein eingebauter Fund belegt. Dafür nutzt er die schon
  vorhandene und bewiesene Lückenregel der Geheimnis-Erkennung (`TextScanner.luecken`). Ein eingebauter Fund
  (auch PASSWORT/TOKEN) kann sich dadurch nie ändern; `ArvisPro` im Laufwerkspfad bleibt Teil des PFAD-Funds.
- **Drei Schichten, genau eine Lesestelle.** Kern: Datei-Inhalt (Bytes) prüfen und daraus einen Erkenner bauen
  (nur `java.util`, kein Dateizugriff). `skillshield-io`: genau eine Klasse `ProfilDatei` liest die eine Datei am
  festen Ort, höchstens 256 KiB + 1 Byte, und bildet die SHA-256-Prüfsumme. Oberfläche: Statuszeile, Scan-Sperre,
  ein Knopf „Profilfehler …“ mit Fehlerliste und der Wahl „Ohne Profil fortfahren“. `skillshield-app` verdrahtet.
- **Prüfstand vor der Logik.** T-1 versiegelt die Fundlisten von heute über alle Bestandsmengen und die Quelltexte,
  die sich nicht ändern dürfen. T-2 baut und friert Negativkorpus, Positivkorpus, Negativ-Generator und die
  Grenzlast-Eingaben ein, bevor eine Zeile Erkennerlogik existiert.
- **7 Tasks.** Das Produkt liest die Datei erst im letzten Task; bis dahin ist alles nur im Kern und in Tests
  sichtbar.

## 1. Lösungsansatz

### 1.1 Datenfluss

```
Start (app, einmal)                                       Scan (ui, je Klick)
-------------------                                       -------------------
SkillShieldApp.fensterErzeugen                            Sitzung.scanAnfordern
  └─ ProfilDatei.ladenAmAnwendungsort(SkillShieldApp.class)   ├─ gesperrt (FEHLERHAFT, nicht fortgefahren): kein Scan
       (io, einzige Lesestelle)                               └─ Scanfunktion, beim Bau der Sitzung fest gewählt:
       ├─ Ordner der JAR bestimmen (OF-1)                         KEIN_PROFIL / FEHLERHAFT: TextScanner.standard()::scan
       ├─ Attribute ohne Linkverfolgung: fehlt → KEIN_PROFIL      GELADEN: new ProfilScanner(standard(), erkenner)::scan
       ├─ Link/Ordner/Gerät/zu groß → FEHLERHAFT                         ├─ alt = standard().scan(text)   (unverändert)
       ├─ höchstens 262 145 Byte lesen, SHA-256                          ├─ k = ProfilErkenner.detect(text)
       └─ ProfilLeser.lesen(bytes, pruefsumme)  (Kern)                   └─ TextScanner.luecken(text, k, alt)
            → ProfilZustand: KEIN_PROFIL | GELADEN | FEHLERHAFT
  └─ Sitzung.mitProfil(zustand, …) → HauptPanel (Statuszeile, ggf. Knopf „Profilfehler …“)
```

### 1.2 Einordnung in den Scan: Lückenregel wiederverwenden (OF-2)

`ProfilScanner.scan(text)`:

1. `alt = basis.scan(text)` mit `basis = TextScanner.standard()` – Schritt für Schritt der heutige Scan.
2. `k = profil.detect(text)`, gekapselt wie in `TextScanner.detect` (RuntimeException → `IllegalStateException` mit
   Index und Klassenname, ohne Ursache, ohne Meldung des Erkenners; `null`-Prüfung; `regionMatches`-Prüfung).
3. `return TextScanner.luecken(text, k, alt)` (paketintern, deshalb liegt `ProfilScanner` im Paket
   `de.skillshield.core.recognizer`). Ohne Kandidaten liefert `luecken` die Liste `alt` selbst.

Die Eigenschaften (a) bis (d) aus dem Javadoc von `TextScanner` gelten wörtlich, mit „Profiltyp“ statt
„PASSWORT/TOKEN“: (a) `alt` liegt feldgleich im Ergebnis; (b) jeder weitere Fund hat einen Profiltyp; (c)
Abdeckung neu = Abdeckung alt ∪ Profil-Kandidaten; (d) unabhängig von der Reihenfolge. Folgen:

| Fall | Ergebnis |
|------|----------|
| Wort ganz in einem eingebauten Fund (`ArvisPro` in PFAD, URL, E-Mail; AK-36) | eingebauter Fund unverändert, kein Profil-Fund (G-6) |
| Wort überlappt einen eingebauten Fund teilweise (AK-37) | eingebauter Fund unverändert; der Teil außerhalb bleibt als Teilstück mit Profiltyp, Profilquelle und Stufe (neue Grenze G-15, Kap. 11) |
| zwei Abschnitte treffen dasselbe Wort (AK-31) | gleicher Bereich: `ConflictResolver` wählt höhere Konfidenz, dann Typname; genau ein Fund |
| Profil-Fund neben PASSWORT/TOKEN/KV-Fund | Geheimnis- und KV-Fund unverändert (sie sind Teil von `alt`) |

**Der `ConflictResolver` und der `TextScanner` bleiben unverändert** (auch ihr Javadoc). Eine Rückmeldung an den
product-owner nach OF-2 ist nicht nötig.

Verworfen: (1) Profil-Erkenner einfach in die Liste von `TextScanner` aufnehmen – dann entschiede der
`ConflictResolver` und ein Profil-Fund könnte einen eingebauten Fund verschlucken oder umtypen (Verstoß gegen D-11).
(2) Neuer Konstruktor oder neue Methode in `TextScanner` – wäre eine Änderung der bestehenden Schnittstelle (D-15)
und würde den Weg „ohne Profil“ berühren. (3) Eigene Lückenlogik – doppelter Code neben einer bewiesenen Lösung.

### 1.3 Konfidenz je Stufe (OF-2)

`sicher` 0,95; `wahrscheinlich` 0,80; `fraglich` 0,50. Die Werte liegen jeweils deutlich in der Spanne der Stufe.
Weil Profil-Funde nur Lücken füllen, konkurrieren sie nie mit eingebauten Funden; die Werte entscheiden nur zwischen
Profil-Abschnitten untereinander.

### 1.4 Wortregel und Zeichenklassen (OF-3)

Gelesen wird nach Codepoints (`codePointAt`, `Character.charCount`); dadurch beginnt und endet ein Fund nie in einem
Ersatzzeichenpaar (AK-24).

- **Wortzeichen:** `Character.isLetter(cp)`, `Character.isDigit(cp)`, `_`, `-`, dazu kombinierende Zeichen
  (Typen Mn, Mc, Me), damit ein Fund nie zwischen Grundzeichen und Akzent endet (Präzisierung P-4).
- **Wort im Text:** maximaler Lauf aus Wortzeichen, danach Bindestriche am Anfang und Ende abgeschnitten. Leer
  (nur Bindestriche) → kein Wort. Länge (UTF-16) über 256 → nie ein Fund (G-3). Für Wörter über 256 wird kein
  Teilstring gebildet (Speicher unabhängig von der Textlänge).
- **`#` im Muster:** nur ASCII `0` bis `9` (P-5). `?` und `*`: Wortzeichen wie oben.
- **`egal`:** Vergleich je Codepoint über `Character.toLowerCase(int)` (ortsunabhängig, eine Zuordnung je Codepoint,
  keine Längenänderung). Damit gilt G-11: `ß` bleibt `ß`, `GRÖSSENORDNUNG` trifft `Größenordnung` nicht. `İ`
  (U+0130) wird zu `i`; es gibt keine Sonderfälle und keine `Locale`.
- **`gross`:** jedes Zeichen des Worts ist `Character.isUpperCase`, `Character.isDigit`, `_` oder `-`; feste Zeichen
  wie bei `genau`.
- **Leerraum in der Profildatei:** nur Leerzeichen und TAB (P-7); alle anderen Steuerzeichen sind ohnehin Fehler.

### 1.5 Auswertung linear (OF-4)

Ein Durchlauf über den Text zerlegt ihn in Wörter; je Wort mit Länge ≤ 256 und mindestens einem Treffer-Kandidaten:

| Art | Datenstruktur | Aufwand je Wort |
|-----|---------------|-----------------|
| `wort` | zwei `HashMap<String, Abschnittsindex>`: genau (für `genau` und `gross`) und gefaltet (für `egal`) | ein Teilstring, ein Nachschlagen |
| `praefix` | wie `wort`, dazu die Menge der vorkommenden Präfixlängen | je vorkommende Länge < Wortlänge ein Nachschlagen (≤ 127) |
| `muster` | übersetzt in Segmente (Folgen aus festem Zeichen, `?`, `#`) zwischen höchstens drei `*`; Fächer nach erstem festen Zeichen (gefaltet bei `egal`), eigener Fächer für Muster, die mit `?`, `#` oder `*` beginnen; je Muster Mindest-/Höchstlänge und 64-Bit-Maske seiner festen Zeichen | Vorfilter Länge und Maske in O(1); dann Segmentvergleich: erstes Segment am Anfang, letztes am Ende verankert, mittlere Segmente jeweils an der frühesten passenden Stelle mit mindestens einem Zeichen Abstand (gierig ist hier korrekt, weil `*` jede Folge von Wortzeichen erlaubt) |

Dann je Treffer: Schreibweise `gross` prüfen, `ausser` (gefaltete Menge je Abschnitt), `kontext` (O(1), siehe unten).
Je Abschnitt und Wort höchstens ein Kandidat; Quelle nach Vorrang `wort` > `praefix` > `muster`.

**Kontext (D-6):** Der Zerleger merkt sich Anfang und Ende des vorigen Worts. Kontext erfüllt, wenn zwischen dessen
Ende und dem Wortanfang 1 bis 8 Zeichen aus Leerzeichen, TAB, `:`, `=` stehen (kein Zeilenumbruch, nichts anderes)
und das vorige Wort gefaltet in der Kontextmenge des Abschnitts steht. Gelesen werden höchstens 8 Zeichen.

**Beleg (Javadoc von `ProfilErkenner`):** Jedes Zeichen wird vom Zerleger einmal gelesen. Je Wort ist der Aufwand
durch Konstanten begrenzt (Wortlänge ≤ 256, ≤ 127 Präfixlängen, ≤ 2 000 Muster mit ≤ 128 Zeichen und ≤ 3 `*`), also
linear in der Textlänge; keine Rekursion, kein Zurücksetzen über die Wortgrenze, kein regulärer Ausdruck.
Zusätzlicher Speicher: Profiltabellen plus Kandidatenliste. **Ehrliche Grenze G-16:** Die Konstante je Wort ist im
schlimmsten Fall groß (ein absichtlich gebautes Profil aus 2 000 langen, sich wiederholenden Mustern gegen passende
Wörter). Die Eingaben aus AK-55 halten 2 Sekunden nach Rechnung mit großem Abstand; T-5 misst zusätzlich einen
Gegner-Fall und nennt die Zahl. Wer die Profildatei schreiben kann, kann ohnehin Funde hinzufügen (G-10).

### 1.6 Prüfung der Datei (OF-7)

`ProfilLeser.lesen(byte[] daten, String pruefsumme)` im Kern, in dieser festen Reihenfolge:

1. Länge > 262 144 → genau ein Fehler „Datei zu groß“ (ohne Zeile), Ende.
2. BOM `EF BB BF` am Anfang überspringen.
3. Zerlegen am Byte `0x0A` (LF kommt in UTF-8 nie innerhalb einer Mehrbytefolge vor; deshalb ist die Zeilennummer
   eines ungültigen Bytes die Zeile, in der es steht). Je Zeile, Nummer ab 1:
   a. Ein `0x0D` direkt vor dem LF (bzw. am Dateiende vor nichts) wird entfernt; jedes andere `0x0D` → „ungültiges
      UTF-8 oder unzulässiges Zeichen“.
   b. Strenge UTF-8-Dekodierung von Hand (kein `java.nio`, im Kern verboten): ungültige Startbytes, fehlende oder
      überzählige Folgebytes, überlange Formen (`C0 80`, `E0 80 xx`, `F0 80 xx xx`), Ersatzzeichen-Hälften
      (`ED A0..BF`), Werte über U+10FFFF, Steuerzeichen (`Character.getType == CONTROL`, also auch NUL, U+0007,
      U+007F bis U+009F) außer TAB → dieselbe Fehlerart. Erster Fehler der Zeile beendet die Zeile.
   c. Mehr als 512 Codepoints (P-8) → „Zeile zu lang“, Zeile beendet.
   d. Einordnen: leer/Leerraum; Kommentar (erstes Nicht-Leerraum-Zeichen `#`); Abschnittskopf (getrimmt `[`…`]`);
      Eintrag (enthält `=`); sonst „Zeile weder Kommentar, Abschnittskopf noch Eintrag“.
   e. Inhaltliche Prüfung (Kopf, Typname, Schlüssel, Optionen, Werte, Dubletten, Zähler) mit höchstens einem
      Fehler je Zeile.
4. Dateiende: fehlender Kopf → Zeile 1; Abschnitt ohne Art → Zeile seines Kopfs (wird beim nächsten Kopf bzw. am
   Ende festgestellt).
5. Alle Fehler stabil nach Zeile sortieren (bei gleicher Zeile Reihenfolge des Feststellens), die ersten 10 melden,
   `weitere = Gesamtzahl > 10`. „zu viele Einträge“ einmal, an der Zeile des 2 001. Eintrags; weitere Einträge
   werden noch geprüft, aber nicht mehr gezählt.

Ein Fehler irgendwo → `ProfilZustand.fehlerhaft(...)`, kein Erkenner (ganz oder gar nicht, AK-18). Präzisierungen:
Kopfschlüssel in einem Abschnitt → „Kopfangabe fehlt, doppelt oder ungültig“ (P-12); Art oder Option vor dem ersten
Abschnitt → „Eintrag vor dem ersten Abschnitt“; ein Eintrag, der nie treffen kann (`wort`, `praefix`, `muster`
beginnt mit `-`; `wort` oder `muster` endet mit `-`), → „ungültiger Eintrag“ (P-6).

Laufzeit: ein Durchlauf über die Bytes, Dublettenprüfung über `HashSet` (Art + gefalteter Wert), Sortierung der
Fehler O(f log f). Die Maximaldatei lädt in Millisekunden (AK-55 verlangt < 1 s).

### 1.7 Lesen der Datei (Sicherheitsentwurf, OF-1, OF-8)

`ProfilDatei` in `skillshield-io` ist die **einzige** Klasse des Produkts, die eine Datei öffnet.

- **Ort (OF-1):** `ladenAmAnwendungsort(Class<?> anker)` nimmt `anker.getProtectionDomain().getCodeSource()
  .getLocation().toURI()`. `anwendungsordner(URI)`: nur Schema `file`; endet der Pfad auf `.jar`, ist der Ordner
  der Elternordner, sonst der Ordner selbst (Start aus `target/classes` in der Entwicklungsumgebung). Keine
  Dateisystemabfrage, kein Arbeitsverzeichnis, keine Umgebungsvariable, keine Systemeigenschaft, kein Argument.
  Datei = `ordner.resolve("skillshield-profil.txt")` (Konstante). Im jpackage-App-Image liegt die JAR im Unterordner
  `app`; dort gehört die Datei hin (P-9, Entscheidung E-3). Ist der Ort nicht bestimmbar (kein Code-Ort, anderes
  Schema, Ausnahme) → FEHLERHAFT „keine normale Datei oder nicht lesbar“ (P-10; Schutz geht vor).
- **Prüfen vor dem Lesen:** `Files.readAttributes(datei, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS)`.
  `NoSuchFileException` → KEIN_PROFIL. Symbolischer Link, Ordner, „anderes“ (Gerät, Pipe, Windows-Abzweigung als
  Reparse-Punkt (V)) → FEHLERHAFT „keine normale Datei oder nicht lesbar“. Größe > 262 144 → FEHLERHAFT „Datei zu
  groß“, ohne zu lesen.
- **Lesen:** `Files.newInputStream(datei, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)` und
  `readNBytes(262 145)`; wächst die Datei zwischen Prüfung und Lesen, wird trotzdem nie mehr gelesen. Danach
  SHA-256 (`MessageDigest`) über genau diese Bytes, kleingeschriebenes Hex.
- **Fehlerbehandlung:** `IOException`, `SecurityException`, `UncheckedIOException`, `InvalidPathException`,
  `UnsupportedOperationException` → FEHLERHAFT „keine normale Datei oder nicht lesbar“. Keine Meldung und kein Pfad
  einer Ausnahme wird weitergegeben, nichts wird protokolliert. `ladenAmAnwendungsort` wirft nie.
- **Nur lesen:** kein Schreiben, Anlegen, Löschen, Umbenennen, kein Netzwerk. Test-Einstieg
  `lesen(InputStream)` (paketintern) für den 1-GiB-Strom (AK-19).

### 1.8 Oberfläche (OF-5)

Klein und ohne Änderung der Bedienung, solange kein Profilfehler vorliegt:

- **Statuszeile:** ein drittes Etikett `statusProfil` links in der bestehenden Statusleiste (über
  `Bausteine.etikett`, also `html.disable`). Texte (fest in `Texte`, Zahlen und Name eingesetzt):
  `Kein Profil geladen` · `Profil „<Name>“: <n> Einträge, Prüfsumme <12 Zeichen>` ·
  `Profil fehlerhaft, Scan gesperrt (<k> Fehler)` bzw. `(10 Fehler, weitere nicht aufgeführt)` ·
  `Ohne Profil fortgefahren`. Im Zustand „geladen“ Kurzinfo und zugängliche Beschreibung
  `Prüfsumme (SHA-256) der Profildatei: <64 Zeichen>`; zugänglicher Name `Profilstatus`.
  Die bestehende Klasse `Statusleiste` bleibt unverändert (viele Bestandstests nutzen sie); neu ist der Record
  `Profilanzeige(text, kurzinfo)` mit eigenem `toString()` ohne Text (Pflicht wegen `RecordToStringTest`).
- **Sperre:** `Sitzung.bedienzustand()` sperrt `SCANNEN` mit dem Sperrgrund `Profil fehlerhaft: siehe
  „Profilfehler …“`; `scanAnfordern` lehnt im gesperrten Zustand zusätzlich ab (auch Strg+Enter). Der Text im
  Eingabefeld bleibt unberührt.
- **Fehlerliste und „Ohne Profil fortfahren“:** Nur im Zustand FEHLERHAFT legt `HauptPanel` in der Fußleiste links
  von „Zurücksetzen“ den Knopf `Profilfehler …` an (Alt+P, in der Tab-Reihenfolge vor „Zurücksetzen“). Er öffnet einen
  Dialog: Kopfsatz, die Liste `Zeile 12: unbekannter Schlüssel` bzw. `Datei: Datei zu groß`, ggf. `weitere Fehler
  nicht aufgeführt`, Hinweis „Namen aus dem Profil werden dann nicht geschützt“; Optionen `Ohne Profil fortfahren`
  und `Abbrechen` (Standard „Abbrechen“). Nach „Ohne Profil fortfahren“ wird der Knopf ausgeblendet, der Scan ist frei.
  Ohne Profilfehler gibt es den Knopf nicht: Komponentenbaum, Tab-Reihenfolge und Tastenkürzel sind wie heute.
  Technisch: neue Methode `Dialoge.ohneProfilFortfahren(String fehlerliste)` als `default`-Methode mit Ergebnis
  `false` (bestehende Attrappen kompilieren unverändert), umgesetzt in `SwingDialoge` über die vorhandene
  `Anzeige`-Schnittstelle (testbar ohne Bildschirm).
- **Anzeigename (D-13):** `Beschriftungen.typ(Finding, Map<String, String> profilNamen)` als neue Überladung:
  eingebaute Beschriftung, sonst Profilname, sonst Rohname. `Beschriftungen.typ(Finding)` bleibt unverändert
  (`BeschriftungenTest` unverändert). `FundTabellenModell` fragt `sitzung.typBeschriftung(fund)`. Darstellung über den
  vorhandenen `TabellenText`-Renderer (HTML aus). Keine Erweiterung der `Map` in `Beschriftungen`.

## 2. Betroffene Module, Pakete, Typen

### 2.1 Produktivdateien

| Datei | Task | Änderung |
|-------|------|----------|
| `core/…/profil/package-info.java` (neu) | T-3 | Format D-3 bis D-9, Grenzen-Übersicht |
| `core/…/profil/Fehlerart.java` (neu, `public enum`) | T-3 | 18 Fehlerarten aus D-9 mit festem Text |
| `core/…/profil/ProfilFehler.java` (neu, `public record`) | T-3 | Zeile (0 = Dateifehler) und Fehlerart |
| `core/…/profil/ProfilZustand.java` (neu, `public final`) | T-3, T-4 | Zustände, Name, Zahl, Prüfsumme, Fehler, Erkenner, Anzeigenamen |
| `core/…/profil/ProfilLeser.java` (neu, `public final`) | T-3, T-4 | UTF-8, Zeilen, Prüfung, Aufbau der Abschnitte; ab T-4 Bau des Erkenners |
| `core/…/profil/Abschnitt.java` (neu, paketintern, `record`) | T-3 | Typ, Konfidenz, Schreibweise, Kontext, Ausnahmen, Anzeige, Einträge |
| `core/…/profil/ProfilZeichen.java` (neu, paketintern) | T-3 | Wortzeichen, Faltung, Großschreibung (1.4); gemeinsam für Prüfung und Erkenner |
| `core/…/profil/ProfilErkenner.java` (neu, `public final`, `Recognizer`) | T-4, T-5 | Zerleger, Wort/Präfix (T-4), Muster (T-5), Optionen |
| `core/…/profil/Muster.java` (neu, paketintern) | T-5 | Übersetzung und Abgleich eines Musters |
| `core/…/recognizer/ProfilScanner.java` (neu, `public final`) | T-4 | Standard-Scan + Lückenregel (1.2) |
| `ui/…/logik/Sitzung.java` | T-6 | `mitProfil`, Sperre, `profilanzeige`, `ohneProfilFortfahren`, `typBeschriftung` |
| `ui/…/logik/Profilanzeige.java` (neu, `record`) | T-6 | Text und Kurzinfo der Statuszeile |
| `ui/…/logik/Texte.java` | T-6 | feste Texte, `profilFehlerliste(...)` |
| `ui/…/logik/Beschriftungen.java` | T-6 | Überladung `typ(Finding, Map)` |
| `ui/…/logik/Dialoge.java` | T-6 | `default boolean ohneProfilFortfahren(String)` |
| `ui/…/swing/SwingDialoge.java` | T-6 | Umsetzung des Dialogs |
| `ui/…/swing/HauptPanel.java` | T-6 | Etikett `statusProfil`; Knopf nur bei FEHLERHAFT |
| `ui/…/swing/FundTabellenModell.java` | T-6 | Typspalte über `sitzung.typBeschriftung` |
| `io/…/ProfilDatei.java` (neu, `public final`) | T-7 | einzige Lesestelle (1.7) |
| `app/…/SkillShieldApp.java` | T-7 | Laden beim Start, `bauen(..., ProfilZustand)` als Überladung |
| `docs/betrieb/profil-anleitung.md` (neu) | T-3 | Administrationsanleitung (AK-59, OF-6) |

Unverändert: `TextScanner`, `ConflictResolver`, `Recognizer`, `Finding`, `FindingType`, `ConfidenceLevel`,
`Pseudonymizer`, `Reidentifier`, `PlaceholderSyntax`, alle Erkenner, `Statusleiste`, `Funktion`, alle POMs.

### 2.2 Signaturskizzen

```java
package de.skillshield.core.profil;

/** Fehlerarten der Profilpruefung (D-9). text() ist fest, enthaelt nie Dateiinhalt. */
public enum Fehlerart {
    DATEI_ZU_GROSS, KEINE_NORMALE_DATEI, UNGUELTIGES_ZEICHEN, ZEILE_ZU_LANG, ZEILE_UNVERSTAENDLICH,
    UNBEKANNTER_SCHLUESSEL, ART_NICHT_UNTERSTUETZT, OPTION_DOPPELT, UNGUELTIGER_OPTIONSWERT, KOPFANGABE,
    UNGUELTIGER_TYPNAME, EINGEBAUTER_TYPNAME, ABSCHNITT_DOPPELT, ABSCHNITT_OHNE_EINTRAG, EINTRAG_VOR_ABSCHNITT,
    UNGUELTIGER_EINTRAG, DOPPELTER_EINTRAG, ZU_VIELE_EINTRAEGE;
    public String text() { ... }
}

/** zeile 0: Dateifehler ohne Zeilennummer. Standard-toString (nur Zahl und Konstante). */
public record ProfilFehler(int zeile, Fehlerart art) { }

public final class ProfilZustand {
    public enum Art { KEIN_PROFIL, GELADEN, FEHLERHAFT }
    public static ProfilZustand keinProfil() { ... }
    public static ProfilZustand fehlerhaft(List<ProfilFehler> fehler, boolean weitere) { ... } // 1..10 Fehler
    // geladen(...) ist paketintern; nur ProfilLeser erzeugt den Zustand GELADEN
    public Art art();
    public String name();                       // nur GELADEN; nie in Logs
    public int eintraege();                     // Zahl der Art-Zeilen
    public String pruefsumme();                 // 64 Zeichen, nur GELADEN
    public List<ProfilFehler> fehler();         // sortiert, hoechstens 10
    public boolean weitereFehler();
    public Recognizer erkenner();               // nur GELADEN (ab T-4)
    public Map<String, String> anzeigenamen();  // Typname -> anzeige
    @Override public String toString();         // nur Art, Zahl der Eintraege und Fehler
}

public final class ProfilLeser {
    public static final int MAX_BYTES = 262_144, MAX_ZEILE = 512, MAX_EINTRAEGE = 2_000, MAX_GEMELDET = 10;
    /** Wirft nur NullPointerException und IllegalArgumentException (Pruefsumme nicht 64 Hex-Zeichen). */
    public static ProfilZustand lesen(byte[] daten, String pruefsumme) { ... }
}

public final class ProfilErkenner implements Recognizer {
    public static final String QUELLE_WORT = "profil-wort";
    public static final String QUELLE_PRAEFIX = "profil-praefix";
    public static final String QUELLE_MUSTER = "profil-muster";
    public static final double SICHER = 0.95, WAHRSCHEINLICH = 0.80, FRAGLICH = 0.50;
    ProfilErkenner(List<Abschnitt> abschnitte) { ... }                       // paketintern
    @Override public List<Finding> detect(String text) { ... }             // NPE "text"
    @Override public String toString() { return "ProfilErkenner[abschnitte=" + n + "]"; }
}
```

```java
package de.skillshield.core.recognizer;

/** Standard-Scan plus Profil-Funde in den Luecken (Plan profil-grundlage, 1.2). */
public final class ProfilScanner {
    public ProfilScanner(TextScanner basis, Recognizer profil) { ... }
    public List<Finding> scan(String text) { ... }
    /** basis.recognizers() in unveraenderter Reihenfolge, dahinter der Profil-Erkenner (AK-57). */
    public List<Recognizer> recognizers() { ... }
}
```

```java
package de.skillshield.io;

/** Einzige Lesestelle des Produkts (1.7). */
public final class ProfilDatei {
    public static final String DATEINAME = "skillshield-profil.txt";
    public static ProfilZustand ladenAmAnwendungsort(Class<?> anker) { ... }  // wirft nie
    static Path anwendungsordner(URI ort) { ... }                             // null, wenn nicht bestimmbar
    static ProfilZustand laden(Path ordner) { ... }
    static byte[] lesen(InputStream ein) throws IOException { ... }          // hoechstens MAX_BYTES + 1
}
```

```java
package de.skillshield.ui.logik;

public record Profilanzeige(String text, String kurzinfo) {
    @Override public String toString() { return "Profilanzeige"; }
}
// Sitzung:
public static Sitzung mitProfil(ProfilZustand profil, Zwischenablage z, Dialoge d) { ... }
public static Sitzung standard(Zwischenablage z, Dialoge d) { return mitProfil(ProfilZustand.keinProfil(), z, d); }
public Profilanzeige profilanzeige() { ... }
public boolean profilFehlerhaft() { ... }      // FEHLERHAFT und noch nicht fortgefahren
public void ohneProfilFortfahren() { ... }     // fragt dialoge.ohneProfilFortfahren(Texte.profilFehlerliste(...))
public String typBeschriftung(Finding fund) { ... }
```

## 3. Wiederverwendung

- Produkt: `TextScanner.standard()`, `TextScanner.luecken` (Lückenregel samt Beweis), `ConflictResolver`
  (Gleichstand zwischen Profil-Abschnitten), `Recognizer`, `Finding`, `FindingType.isValidName` (Typnamen D-7),
  `ConfidenceLevel` (Stufen), `Pseudonymizer`/`Reidentifier` (Platzhalter, Rückübersetzung), `Bausteine.etikett`/
  `knopf` (HTML aus), `Bausteine.TabellenText`, `SwingDialoge.Anzeige`, `Fokusreihenfolge`, `Tastatur.alt`.
- Tests: `DatumMengen` und `DatumFuzzMengen.erzeugeKvI` (alle Bestandsmengen), Geheimnis-Prüfstand
  (`negativkorpus.txt`, `GeheimnisPositivKorpus`, Generatoren, `GeheimnisMischGenerator`), `referenz-ticket.txt`
  samt `SynthetischeGeheimnisse.korpusText`, `GeheimnisDifferenzTest` (Vorlage Differenztest), `GrenzlastTest`
  (Vorlage), `GeheimnisFehlalarmTest`/`GeheimnisPositivKorpusTest` (Vorlage eingefrorener Prüfstand mit Siegel und
  Gegenproben), `GeheimnisKorpusWaechterTest`, `TestdatenSynthetischTest`, `KlartextFreiheitTest`,
  `ArchitekturRegelnTest`, `QuelltextWaechterTest` (ui, app), `RecordToStringTest`, `HtmlAbschaltungTest`,
  `ZugaenglichkeitTest`, `FokusreihenfolgeTest`, `SwingAttrappen`, `Attrappen`.

## 4. Neue Abhängigkeiten

Keine. Kein Build-Plugin, keine POM-Änderung. Kern nur `java.lang`/`java.util` (Positivliste von
`ArchitekturRegelnTest` bleibt unverändert). `skillshield-io` nutzt JDK `java.nio.file`, `java.io`,
`java.security.MessageDigest`, `java.net.URI` (nur als Datentyp für den Code-Ort, kein Netzwerkzugriff).

## 5. Sicherheits- und Datenschutzaspekte

- **Erste Lesestelle, eng gefasst (D-2, D-14, AK-53):** genau eine Klasse, fester Name, Ort nur aus dem Code-Ort;
  keine Linkverfolgung beim Prüfen und beim Öffnen; Größe vor dem Lesen; nie mehr als Grenze + 1 Byte; strenges
  UTF-8; nur lesen. Restrisiko (Grenze G-17): Wer im Anwendungsordner schreiben darf, kann die Datei zwischen Prüfen
  und Öffnen gegen eine Pipe tauschen (unter Linux blockiert dann der Start); unter Windows hat der Anwendungsordner
  Admin-Rechte. Harte Links sind nicht erkennbar (sie sind eine normale Datei).
- **Kein Inhalt in Ausgaben (D-9, D-14, AK-21, AK-50, AK-54):** Fehlermeldungen bestehen nur aus Zeilennummer und
  `Fehlerart.text()`. Kein `toString()` der neuen Typen enthält Name, Typnamen, Einträge oder Kontextwörter; der
  Profilname steht nur in der Statuszeile. Ausnahmen der neuen Klassen haben feste Meldungen (`text`, `daten`,
  `pruefsumme`), Ausnahmen des Dateisystems werden nie weitergereicht. Kein Logging, keine Konsole.
- **Profil kann Schutz nur erweitern (D-11):** Lückenregel (1.2); eingebaute Typnamen und `TEXT` abgelehnt; keine
  Option wirkt auf fremde Abschnitte oder Erkenner. Ohne Profil derselbe Scanner wie heute.
- **Kein regulärer Ausdruck, keine Ausführung (AK-56):** Muster nur aus Wortzeichen und `* ? #`; `(a+)+b` ist
  „ungültiger Eintrag“. DoS-Grenze G-16 (1.5).
- **HTML (AK-50, AK-51):** Name und Anzeigename sind durch die Prüfung auf Buchstaben, Ziffern, Leerzeichen, `-`
  begrenzt und werden zusätzlich nur in Komponenten mit `html.disable` gezeigt. Die Kurzinfo enthält nur feste Texte
  und Hex-Zeichen.
- **Vertraulichkeit des Profils:** Einträge liegen nur im Arbeitsspeicher; Profilfunde werden wie jeder Fund
  behandelt (Klartext in der Fundtabelle, abwählbar).
- **Testdaten (D-16, AK-61):** Profile nur als Testressourcen mit anderen Namen (`profil-a.txt`, `profil-b.txt`);
  Dateien mit dem Namen `skillshield-profil.txt` entstehen nur zur Laufzeit in `@TempDir`.

## 6. Verbindliche Regeln für engineer und Prüfer

Die Regeln aus Kap. 6 des Plans `geheimnisse-erkennung` gelten weiter (kein regulärer Ausdruck im Produkt, Zeilen
höchstens 120 Zeichen, keine `\uXXXX`-Escapes in neuen Zeilen, kein `System.out`/`System.err`, keine Mindestzahl
gesenkt, kein Seed geändert, Testmeldungen ohne Textinhalt: `assertTrue(a.equals(b), "<Fall-ID>")` statt
`assertEquals` auf Texten). Ergänzungen:

- **6.1 Marke:** Die Marke `ProfilMarke7Q` steht nur in Testcode; ein Test je Task prüft, dass sie in keiner
  Meldung, keinem `toString()` und keiner Ausnahme auftaucht.
- **6.2 Eingefroren ab Abnahme T-1:** `ProfilStandSiegelTest` (Siegel der Fundlisten von heute) und
  `KernQuellenSiegelTest` (Prüfsummen der unveränderlichen Kerndateien). Kein Siegel wird später geändert.
- **6.3 Eingefroren ab Abnahme T-2:** `profil-a.txt`, `profil-b.txt`, `profil-max.txt` (Erzeugungsvorschrift),
  `negativkorpus.txt`, `ProfilPositivKorpus`, `ProfilNegativGenerator` samt Seed, Grenzlast-Eingaben und erwartete
  Zahlen, Prüflogik der Prüfstandtests, alle `SIEGEL_*`. Erlaubt danach nur: Kategorien in `AKTIVE_KATEGORIEN`
  freischalten, Ist-Zahlen eintragen. Ein Treffer im Negativkorpus ändert die Regel, nie den Korpus; ist die Regel
  nicht vertretbar änderbar: anhalten, melden.
- **6.4 Umstellregel für Bestandstests (AK-40):** Erwartet sind **null** zwangsläufige Umstellungen (Kap. 8). Schlägt
  ein bestehender Test an: Ist der einzige Unterschied eine zusätzliche Komponente (`statusProfil`) in einer
  ausdrücklich aufgezählten Komponentenliste eines ui-Tests, wird die Liste ergänzt (Kommentar `Umgestellt durch
  profil-grundlage T-n:` mit alter und neuer Erwartung) und im Bericht einzeln genannt. Jeder andere Unterschied,
  insbesondere jede geänderte Fundliste, ist ein Befund: anhalten, melden.

## 7. Messplan: alt gegen neu, Prüfstand, Abnahme

### 7.1 Einfrieren des heutigen Stands (T-1)

- **`ProfilStandSiegelTest`:** je Menge (alle 14 Mengen aus `DatumMengen.NAMEN`, Menge 1i, Geheimnis-Negativkorpus,
  -Positivkorpus, die drei Geheimnis-Generatoren, Mischmenge, Referenz-Ticket) Zahl der Texte, Zahl der Funde und
  ein SHA-256-Siegel über die Folge `typ|start|end|konfidenz|quelle` aller Funde von `TextScanner.standard()`. Die
  Werte werden in T-1 gemessen und als Konstanten eingetragen. Ab T-4 prüft derselbe Test zusätzlich, dass der Weg
  „ohne Profil“ (T-6: `Sitzung.standard`, `Sitzung.mitProfil(keinProfil)`, `mitProfil(fehlerhaft)` nach
  „Ohne Profil fortfahren“) dieselben Siegel ergibt (AK-1, AK-8, AK-35).
- **`KernQuellenSiegelTest`:** SHA-256 jeder Datei unter `skillshield-core/src/main/java` außer `…/profil/**` und
  `…/recognizer/ProfilScanner.java`, nach Umwandlung von CR LF in LF. Jede Änderung einer bestehenden Kerndatei
  schlägt an (Beleg für „ConflictResolver, TextScanner und alle Erkenner unverändert“). Selbsttest: eine geänderte
  Kopie schlägt an.
- **`ProfilVorabMessungTest`:** misst mit `standard()` und hält fest (Ist-Werte ersetzen die Vermutungen in Kap. 7.4):
  Funde der drei AK-36-Texte; Funde jedes Beispiels aus AK-24 bis AK-30 (welche Beispiele liegen in einem
  eingebauten Fund, z. B. `ArvisPro.exe`, `ArvisPro/logs`); zwei Teilüberlappungs-Beispiele für AK-37 (eingebauter
  Fund endet bzw. beginnt mitten in einem Wortlauf); im Referenz-Ticket Lage der Wörter `ArvisPro` (Satz und Pfad)
  und der elf Profil-B-Stellen samt Prüfung, dass keine davon heute abgedeckt ist, außer `ArvisPro` im Pfad und
  `srv-fs02` im UNC-Pfad.

### 7.2 Prüfstand (T-2, vor jeder Erkennerlogik)

- **Profile:** `profil-a.txt`, `profil-b.txt` (Testressourcen), `profil-max.txt` nur als Erzeugungsvorschrift im
  Test (2 000 Einträge, davon 1 000 Muster mit je drei `*`; feste Zeichen so gewählt, dass die AK-55-Eingaben die
  erwartete Fundzahl ergeben).
- **Negativkorpus (AK-41):** `de/skillshield/core/profil/negativkorpus.txt`, mindestens 300 Ticketsätze, je Kategorie
  (a) bis (f) mindestens 20, Format wie der Geheimnis-Korpus (`# Kategorie:`, `\n`/`\t` als Zeichenpaare). Erwartung
  mit Profil B: 0 Profil-Funde.
- **Negativ-Generator (AK-42):** `ProfilNegativGenerator`, fester Seed, 100 000 Wörter und Sätze aus (a) bis (d), (f)
  und maschinellen Fast-Treffern zu jedem Eintrag von Profil B (Zeichen davor/dahinter, andere Schreibweise bei
  `genau`/`gross`, Kontextwort verschoben, durch Komma/Umbruch getrennt oder fehlend, Buchstabe statt Ziffer bei `#`,
  Wort aus `ausser`). Anzahlen je Kategorie im Bericht. Erwartung: 0 Profil-Funde.
- **Positivkorpus (AK-43):** `ProfilPositivKorpus` (Java-Klasse wie `GeheimnisPositivKorpus`), mindestens 60 Fälle
  mit Fall-ID, Profilausschnitt, Text mit Markierung des erwarteten Bereichs, Typ, Quelle, Stufe; deckt jede Art,
  jede Option und Kombination und alle Randfälle aus AK-23 bis AK-33. Kategorien `WORT`, `PRAEFIX`, `OPTION`,
  `MUSTER`; `MUSTER` wird erst in T-5 freigeschaltet.
- **Positiv-Generator (AK-44):** nur, wenn der Nutzer E-1 ablehnt (Kap. 12); dann wie im Geheimnis-Prüfstand,
  100 000 Fälle, Roundtrip.
- **Grenzlast (AK-55):** Eingaben mit je 1 000 000 Zeichen und erwarteter Fundzahl: kurze Wörter ohne Fund; kurze
  Wörter mit einem Fund je 100 Zeichen; ein Wort aus einer Million Buchstaben (0); `AB` wiederholt ohne Leerzeichen
  (0); Wörter aus 256 `a`, durch Leerzeichen getrennt, gegen `*a*a*a*b` (0); `Schema ` wiederholt hinter einem
  Kontext-Eintrag (0); ein Wort aus Bindestrichen (0); dazu der Gegner-Fall aus 1.5 (nur gemessen, keine Schranke).
- **Gegenproben:** Die Prüfstandtests laufen gegen eine Scanfunktion `Function<String, List<Finding>>`. In T-2
  belegen künstliche Funktionen (alles ist Fund; nichts ist Fund; falscher Bereich), dass jeder Test anschlägt.
  Ab T-4/T-5 ist die Funktion `new ProfilScanner(TextScanner.standard(), erkenner(profil-b))::scan`.

### 7.3 Vergleich alt gegen neu mit Profil (T-4, T-5)

`ProfilDifferenzTest` (Vorlage `GeheimnisDifferenzTest`) über alle Mengen aus 7.1, Negativ- und Positivkorpus und
die ersten 20 000 Texte des Negativ-Generators, mit Profil A (T-4) und Profil B (T-5): (1) jeder Fund von
`standard()` steht feldgleich im Ergebnis; (2) jeder weitere Fund hat einen Profiltyp und überlappt keinen Fund von
`standard()`; (3) Abdeckung neu = alt ∪ Profil-Kandidaten. Zahl der zusätzlichen Funde je Menge exakt festgehalten;
jeder zusätzliche Fund in einer Bestandsmenge steht einzeln im Bericht (Menge, Index, Bereich, Typ, Quelle).
Zulässige Ausnahmen: keine.

### 7.4 Erwartungen aus dem Lesen des Codes (V), nachgemessen in T-1

- Referenz-Ticket: `ArvisPro` im Satz liegt bei [261, 269), frei; `ArvisPro` im Pfad bei [451, 459), ganz im
  PFAD-Fund [443, 475) (Quelle `pfad-laufwerk`, 0,95). `ABR_Sachbearbeitung_RW` [170, 192),
  `GG-ABR-Export-Lesen` [204, 223).
- **Profil A:** genau ein neuer Fund `PROGRAMM` [261, 269), 0,95, `profil-wort`. Weil der `Pseudonymizer` über alle
  Typen fortlaufend nummeriert und die E-Mail-Adresse vorher steht, heißt der Platzhalter im Ticket
  **`[[PROGRAMM_2]]`**, nicht `[[PROGRAMM_1]]` wie in AK-58 Punkt 2 (Präzisierung P-1). Im Einzelsatz aus AK-23 ist es
  `[[PROGRAMM_1]]`.
- **Profil B:** genau die elf Profil-Funde aus AK-58 Punkt 3; nach Lesen jedes Worts des Tickets trifft kein
  weiteres Wort einen Eintrag (`srv-fs02` liegt im UNC-Pfad, `KVBSP\tkrueger` zerfällt in `KVBSP` und `tkrueger`,
  `ABR_STAGE` trifft `ABR_*_RW` nicht, `dbsrv-ora01` in der Verbindungszeichenfolge ist heute von keinem Fund
  bedeckt). Stufen: PROGRAMM, KONTO, GRUPPE sicher; ROLLE, HOST, SCHEMA, TABELLE wahrscheinlich.
- **AK-36:** `D:\Apps\ArvisPro\logs\export.log` ein PFAD-Fund über alles; `https://wiki.kvbsp.local/ArvisPro` ein
  URL-Fund über alles; `arvis@ArvisPro.example` ein E-Mail-Fund über alles. In der E-Mail-Adresse steht `ArvisPro`
  im **Domänenteil**, nicht im lokalen Teil (Präzisierung P-2); das Ergebnis ist dasselbe: kein Profil-Fund.
- **AK-37:** Der eingebaute Fund bleibt; das Stück des Profilworts außerhalb wird ein Teilstück mit Profiltyp.

### 7.5 Abnahme am Referenz-Ticket (AK-58)

`ProfilReferenzTicketTest`: (1) ohne Profil gleich dem Siegel aus T-1; (2) Profil A (T-4): sieben Funde von heute
feldgleich plus `PROGRAMM` [261, 269); Pseudonymisierung enthält `von [[PROGRAMM_2]] kann`; alle Wörter der Liste
„Muss stehen bleiben“ stehen; Rückübersetzung zeichengleich; (3) Profil B (T-5): sieben Funde von heute plus genau
die elf Profil-Funde mit Typ, Bereich, Stufe, Quelle; gleiche Zeichenfolgen haben denselben Platzhalter
(`svc_abr_export`, `dbsrv-ora01`); `Thomas Krüger`, Rufnummer, `KVBSP\tkrueger`, `ABRPROD`, `1521` und die Liste aus
(2) bleiben frei; hinter `dbsrv-ora01` steht `.kvbsp.local` (G-4).

## 8. Bestandstests, die sich ändern

**Zwangsläufig: keine.** Begründung: `TextScanner.standard()` und seine Erkennerliste bleiben gleich (die Tests
`TextScannerTest.ak22_…`, `TextScannerKvnrTest.ak21_…`, `BsnrKlartextFreiheitTest.abgleich_…`, `GrenzlastTest`,
`RoundtripFuzzTest` sehen keinen Unterschied); `Beschriftungen.typ(Finding)`, `Statusleiste`, `Funktion`,
`Sitzung.standard` und `SkillShieldApp.bauen(Clipboard, Dialoge, Runnable)` behalten Signatur und Verhalten; der Knopf
„Profilfehler …“ existiert ohne Profilfehler nicht, also bleiben `FokusreihenfolgeTest` (Liste `VOLLSTAENDIG`),
`TastaturTest` und `HtmlAbschaltungTest` unverändert.

**Möglich (gemessen in T-1 durch Lesen, endgültig in T-6):** ui-Tests, die Komponenten der Statusleiste oder benannte
Komponenten aufzählen: `HauptPanelAufbauTest` (Namensliste), `ZugaenglichkeitTest` (Liste der Bedienelemente mit
Namen). Für sie gilt die Umstellregel 6.4 (nur `statusProfil` ergänzen). Erwartung: 0 Umstellungen, weil beide
Tests nach Lesen nur Mindestmengen prüfen (V).

**Nur ergänzt (keine geänderte Erwartung):** `KlartextFreiheitTest` (Kern), `KlartextFreiheitOberflaecheTest`,
`HtmlAbschaltungTest` (neuer Fall mit Anzeigenamen), `ZugaenglichkeitTest` (neuer Fall Zustand FEHLERHAFT).

## 9. Tasks

Nach jedem Task ist `mvn clean verify` im Wurzelverzeichnis grün. Jeder Task durchläuft engineer → reviewer +
security → qa.

### T-1: Messung und Einfrieren des heutigen Stands (keine Produktänderung)

- **Ziel:** Verhalten vor dem Feature versiegeln; Vermutungen aus 7.4 durch Messung ersetzen.
- **Dateien (nur Testbaum Kern):** `ProfilStandSiegelTest.java`, `KernQuellenSiegelTest.java`,
  `ProfilVorabMessungTest.java`.
- **Inhalt:** 7.1. Dazu durch Lesen: Liste der ui-/app-Tests, die Komponenten aufzählen (Kap. 8), mit dem Ergebnis
  im Bericht.
- **AK:** AK-35 (Grundlage), AK-36, AK-37, AK-58 Punkt 1 (Messung), AK-40 (Grundlage).
- **Tests:** die drei neuen Tests; Selbsttests (geändertes Siegel bzw. geänderte Datei schlagen an).
- **qa:** Siegel über alle 21 Mengen eingetragen, Laufzeit des Siegeltests im Bericht; jede Vermutung aus 7.4 mit
  Ist-Wert bestätigt oder als Abweichung gemeldet (bei Abweichung: anhalten, Plan anpassen, bevor T-2 beginnt).

### T-2: Prüfstand Fehlalarm und Treffer, eingefroren (keine Produktänderung)

- **Dateien (Testbaum Kern):** `profil/profil-a.txt`, `profil/profil-b.txt`, `profil/negativkorpus.txt`,
  `ProfilPruefstand.java` (Profile laden als Bytes, Korpusleser, Scanfunktion), `ProfilPositivKorpus.java`,
  `ProfilNegativGenerator.java`, `ProfilFehlalarmTest.java`, `ProfilPositivKorpusTest.java`,
  `ProfilGrenzlastEingaben.java`, `ProfilKorpusWaechterTest.java` (E-Mail/IPv4-Regeln wie
  `GeheimnisKorpusWaechterTest`, kein Dateiname `skillshield-profil.txt` im Repository außerhalb von `target`).
- **Inhalt:** 7.2. Prüfstandtests laufen in T-2 nur mit den Gegenproben; die Tests gegen den echten Erkenner sind
  vorbereitet und mit `AKTIVE_KATEGORIEN` leer abgeschaltet.
- **AK:** AK-41, AK-42, AK-43, AK-55 (Eingaben), AK-61, (AK-44 nur bei Ablehnung von E-1).
- **Tests:** Gegenproben je Prüfstandtest; Mindestzahlen (300/20 je Kategorie, 60 Fälle, 100 000 Generatorfälle);
  Siegel über Korpus, Generator-Ausgabe und Profile.
- **qa:** Zahlen je Kategorie, Siegel, keine Echtdaten (Wächter grün, unverändert).

### T-3: Profilprüfung im Kern und Administrationsanleitung

- **Dateien:** `core/…/profil/{package-info, Fehlerart, ProfilFehler, ProfilZustand, ProfilLeser, Abschnitt,
  ProfilZeichen}.java`; `docs/betrieb/profil-anleitung.md`; Tests `ProfilLeserFormatTest`, `ProfilLeserGrenzenTest`,
  `ProfilFehlerartenTest` (je Fehlerart ein Byte-Inhalt mit `<Marke>` in der fehlerhaften Zeile),
  `ProfilFuzzTest` (10 000 Mutationen, fester Seed, je Datei < 1 s), `ProfilAnleitungTest` (lädt die Blöcke
  ```` ```profil ```` der Anleitung fehlerfrei und je Block ```` ```profil-fehler ```` die in seiner ersten Zeile
  `# erwartet: <FEHLERART> Zeile <n>` genannte Fehlerart), Ergänzung `KlartextFreiheitTest`.
- **Inhalt:** 1.4 (Zeichenklassen), 1.6; `ProfilZustand.geladen` noch ohne Erkenner (`erkenner()` wirft bis T-4
  `IllegalStateException("kein Erkenner")`; kein Produktcode ruft es). Anleitung nach AK-59 inkl. Gegenmittel gegen
  `T_Shirt` (AK-45), Ort (`app`-Unterordner im App-Image), Zustände, Prüfsumme mit `Get-FileHash`/`sha256sum`.
- **AK:** AK-5 (Zahl), AK-10 bis AK-22, AK-19 (Byte-Grenze im Kern), AK-38 (eingebaute Typnamen), AK-45 (Doku),
  AK-54 (Kern), AK-55 (Ladezeit), AK-56, AK-59, AK-60 (Javadoc, `bekannteGrenze…` für G-1, G-2, G-13, G-14).
- **qa:** jede Fehlerart mit richtiger Zeile; genau 10 Fehler aufsteigend plus `weitere`; keine Marke in Meldung,
  `toString`, Ausnahme; Fuzz ohne fremde Ausnahme; 262 144/262 145 Byte, 512/513 Zeichen, 2 000/2 001 Einträge.

### T-4: Erkenner für Wort und Präfix mit allen Optionen, `ProfilScanner`, Referenz-Ticket mit Profil A

- **Dateien:** `core/…/profil/ProfilErkenner.java`, `ProfilLeser`/`ProfilZustand` (Erkenner bauen),
  `core/…/recognizer/ProfilScanner.java`; Tests `ProfilErkennerWortTest`, `ProfilErkennerOptionenTest`,
  `ProfilScannerTest` (Lückenregel, Kapselung, `recognizers()`, Schutzgarantie über alle Kandidaten wie
  `RoundtripFuzzTest`), `ProfilDifferenzTest` (Profil A), `ProfilReferenzTicketTest` (Teil A), Freischaltung
  `WORT`, `PRAEFIX`, `OPTION` im Positivkorpus und Negativprüfstand.
- **Inhalt:** 1.2 bis 1.5 ohne Muster. Muster-Einträge eines gültigen Profils werden in T-4 noch nicht ausgewertet
  (das Produkt liest bis T-7 keine Datei; im Javadoc vermerkt, mit T-5 entfernt).
- **AK:** AK-23, AK-24, AK-25, AK-27, AK-28, AK-29 (ohne Muster), AK-30, AK-31, AK-32, AK-33 (ohne Muster),
  AK-34 (Profil A), AK-35, AK-36, AK-37 (gemessen und im Bericht), AK-38 (PASSWORT unverändert), AK-46, AK-47,
  AK-54, AK-57 (Kern), AK-58 Punkt 2, AK-60 (G-3, G-4, G-5, G-6, G-11, G-15).
- **qa:** Positivkorpus WORT/PRAEFIX/OPTION 100 %; Negativkorpus und Generator mit Profil B (Muster noch inaktiv) 0
  Profil-Funde; Differenztest ohne Verstoß; Siegel aus T-1 unverändert.

### T-5: Muster, Profil B vollständig, Generatoren und Grenzlast

- **Dateien:** `core/…/profil/Muster.java`, `ProfilErkenner` (Muster-Fächer, Vorfilter); Tests
  `ProfilErkennerMusterTest`, `ProfilGrenzlastTest` (AK-55-Eingaben, Gegner-Fall gemessen, Schutzgarantie und
  Abdeckung wie `GrenzlastTest`), `ProfilDifferenzTest` (Profil B), `ProfilReferenzTicketTest` (Teil B), Freischaltung
  `MUSTER`.
- **AK:** AK-26, AK-29 und AK-33 (Musterteile), AK-34 (Profil B), AK-39, AK-41, AK-42, AK-43 (vollständig), AK-45
  (`bekannteGrenze` G-8), AK-55, AK-57 (Grenzlast), AK-58 Punkt 3, AK-60 (G-8, G-16), (AK-44 bei Ablehnung E-1).
- **qa:** elf Profil-Funde im Ticket; Negativkorpus und Generator 0 Profil-Funde mit Zahlen je Kategorie; jede
  Grenzlast-Eingabe < 2 s mit exakter Fundzahl, Laufzeiten und Gegner-Fall im Bericht.

### T-6: Oberfläche – Statuszeile, Sperre, Fehlerliste, „Ohne Profil fortfahren“, Anzeigename

- **Dateien:** ui-Dateien aus 2.1; Tests `SitzungProfilTest` (vier Zustände, Sperre auch über `scanAnfordern`,
  Fortfahren, Fundlisten gleich `TextScanner.standard()` bzw. Siegel, Profil-Funde abwählbar), `ProfilAnzeigeTest`
  (Texte, 12/64 Zeichen, kein Inhalt), `HauptPanelProfilTest` (Etikett, Knopf nur bei FEHLERHAFT, Tab-Reihenfolge,
  Alt+P, Knopf nach Fortfahren ausgeblendet, Text im Eingabefeld unverändert), `SwingDialogeTest` ergänzt
  (Optionen, Standard „Abbrechen“), Ergänzungen in `HtmlAbschaltungTest` (Anzeigename mit `<html>` über
  `Beschriftungen.typ(Finding, Map)` als Text), `ZugaenglichkeitTest`, `KlartextFreiheitOberflaecheTest`.
  `ProfilZustand` mit Profil A/B entsteht im Test aus den Testressourcen über `ProfilLeser.lesen` (ui hat das
  Test-JAR des Kerns, `KernTestJarTest`).
- **AK:** AK-1 (Statuszeile, Fundlisten), AK-5, AK-6 (Anzeige), AK-7, AK-8, AK-9, AK-18 (nach Fortfahren keine
  Profil-Funde), AK-21 (Meldungen der Oberfläche), AK-48, AK-49, AK-50, AK-51, AK-52, AK-54 (ui), AK-60 (G-14).
- **qa:** Bedienung ohne Profil unverändert (alle ui-Bestandstests unverändert grün, sonst Umstellregel 6.4);
  Tastaturweg zum Fortfahren; keine Marke in Statuszeile, Dialogtext, `toString`.

### T-7: Lesestelle, Start, Gesamtnachweis

- **Dateien:** `io/…/ProfilDatei.java`; `app/…/SkillShieldApp.java` (`fensterErzeugen` lädt über
  `ProfilDatei.ladenAmAnwendungsort(SkillShieldApp.class)`, `bauen(…, ProfilZustand)`); Tests `ProfilDateiTest` (io:
  ohne Datei, Profil A in `@TempDir`, Ordner, Link – mit `Assumptions`, falls das System keine Links anlegen darf –,
  zu groß ohne Lesen, 1-GiB-Strom über `lesen(InputStream)` mit Zähler ≤ 262 145 Byte, Prüfsumme gegen
  `MessageDigest` des Tests, Änderung nach dem Laden ändert nichts, `anwendungsordner` für `.jar`, Ordner, fremdes
  Schema, `null`), `LeseStellenTest` (io: durchsucht `src/main/java` aller fünf Module nach Lese- und Datei-APIs –
  `Files.`, `FileInputStream`, `FileReader`, `RandomAccessFile`, `newByteChannel`, `FileChannel`, `Scanner(`,
  `getResource`, `ImageIO.read`, `ZipFile`, `JarFile` – erlaubt nur in `ProfilDatei.java`; dort zusätzlich verboten:
  Schreib-APIs, `java.net` außer `java.net.URI`, `user.dir`, `getenv`, `getProperty`, `System.`; Selbsttests),
  `SkillShieldAppTest` ergänzt (Bausatz mit FEHLERHAFT sperrt den Scan; Standard-`bauen` unverändert),
  `ProfilGesamtnachweisTest` (Ende-zu-Ende: Datei in `@TempDir` → `ProfilDatei.laden` → `Sitzung` → Scan des
  Referenz-Tickets mit Profil A und B, Roundtrip).
- **AK:** AK-1 bis AK-4, AK-6 (Prüfsumme), AK-19 (Strom), AK-21 (io), AK-40 (Abschlussbericht), AK-53, AK-54 (io),
  AK-57 (Einbindung), AK-60 (G-7, G-9, G-10 als Javadoc; G-12 Doku), AK-61.
- **qa:** `ArchitekturRegelnTest` des Kerns unverändert grün (Kern ohne Dateizugriff); ui- und app-Wächter
  unverändert; Siegel aus T-1 unverändert; Bericht mit allen Präzisierungen und Grenzen.

### Zuordnung AK → Task

| AK | Task | AK | Task | AK | Task |
|----|------|----|------|----|------|
| 1 | T-1, T-6, T-7 | 22 | T-3 | 43 | T-2, T-4, T-5 |
| 2 | T-7 | 23 | T-4 | 44 | zurückgestellt (E-1), sonst T-2, T-5 |
| 3 | T-7 | 24 | T-4 | 45 | T-3, T-5 |
| 4 | T-7 | 25 | T-4 | 46 | T-4 |
| 5 | T-3, T-6, T-7 | 26 | T-5 | 47 | T-4, T-5 |
| 6 | T-6, T-7 | 27 | T-4 | 48 | T-6 |
| 7 | T-6 | 28 | T-4 | 49 | T-6 |
| 8 | T-6 | 29 | T-4, T-5 | 50 | T-6 |
| 9 | T-3, T-6 | 30 | T-4 | 51 | T-6 |
| 10–18 | T-3 (18 auch T-6) | 31 | T-4 | 52 | T-6 |
| 19 | T-3, T-7 | 32 | T-4 | 53 | T-7 |
| 20 | T-3 | 33 | T-4, T-5 | 54 | T-3, T-4, T-6, T-7 |
| 21 | T-3, T-6, T-7 | 34 | T-4, T-5 | 55 | T-2, T-3, T-5 |
| | | 35 | T-1, T-4, T-6 | 56 | T-3 |
| | | 36 | T-1, T-4 | 57 | T-4, T-5, T-7 |
| | | 37 | T-1, T-4 | 58 | T-1, T-4, T-5 |
| | | 38 | T-3, T-4 | 59 | T-3 |
| | | 39 | T-5 | 60 | T-3 bis T-7 |
| | | 40 | T-1, T-7 | 61 | T-2, T-7 |
| | | 41, 42 | T-2, T-5 | | |

## 10. Antworten auf OF-1 bis OF-8

- **OF-1 Anwendungsordner:** Code-Ort der Klasse `SkillShieldApp` (1.7). JAR → Elternordner; Klassenordner (IDE) →
  der Ordner selbst; App-Image → Unterordner `app`. Unabhängig vom Arbeitsverzeichnis. Im Test: `laden(Path)` und
  `lesen(InputStream)` paketintern; der Produktstart kennt nur `ladenAmAnwendungsort`.
- **OF-2 Konfidenz und Konflikte:** 0,95/0,80/0,50 (1.3). Schutz des Bestands über die vorhandene Lückenregel in
  einem neuen `ProfilScanner`; **keine Änderung am `ConflictResolver` und am `TextScanner`**. Gleichstand und
  Teilüberlappung: 1.2; gemessen in T-1/T-4.
- **OF-3 Zeichenklassen:** 1.4.
- **OF-4 Linearität:** 1.5 (Tabellen für Wort und Präfix, Muster nach erstem festen Zeichen gefächert, Vorfilter,
  Segmentvergleich). Beleg im Javadoc von `ProfilErkenner` und `Muster`; ehrliche Grenze G-16.
- **OF-5 Oberfläche:** 1.8.
- **OF-6 Anleitung:** `docs/betrieb/profil-anleitung.md`; `docs` wird nicht ausgeliefert (die startbare JAR enthält
  nur Klassen der Module, das Startskript kommt aus `skillshield-app/src/main/start`). `ProfilAnleitungTest` liest die
  Datei über `../docs/betrieb/profil-anleitung.md` (wie `ArchitekturRegelnTest` das Parent-POM) und prüft die
  Beispiele.
- **OF-7 Zählung und Prüfreihenfolge:** 1.6; Lesen mit Grenze + 1 Byte: 1.7.
- **OF-8 Eine Lesestelle:** `LeseStellenTest` in `skillshield-io` prüft die Quellen aller Module (T-7);
  `ArchitekturRegelnTest` (Kern) und die `QuelltextWaechterTest` von ui und app bleiben unverändert.

## 11. Abweichungen von der Anforderung, Präzisierungen und neue Grenzen

- **Modulschnitt:** Die Anforderung nennt `core`, `app`, `ui`. Die Lesestelle liegt in **`skillshield-io`**, weil der
  Kern per Architekturtest weder `java.nio` noch `java.io` noch `java.security` nutzen darf und `io` laut Plan.md
  Kap. 5 genau dafür da ist. Prüfung und Erkenner bleiben im Kern (E-4).
- **P-1** Platzhalter im Ticket `[[PROGRAMM_2]]` statt `[[PROGRAMM_1]]` (7.4).
- **P-2** AK-36: `ArvisPro` steht im Domänenteil der E-Mail-Adresse; Ergebnis unverändert.
- **P-3** AK-51 „`a & b` wird als `a & b` angezeigt“ ist über ein Profil nicht erreichbar, weil AK-16 `&` im
  Anzeigenamen ablehnt. Die Darstellung als reiner Text wird mit einem direkt übergebenen Anzeigenamen geprüft
  (`Beschriftungen.typ(Finding, Map)`, `HtmlAbschaltungTest`).
- **P-4** Kombinierende Zeichen sind Wortzeichen. **P-5** `#` nur ASCII-Ziffern. **P-6** Einträge, die nie treffen
  können, sind „ungültiger Eintrag“. **P-7** Leerraum der Datei: Leerzeichen und TAB. **P-8** Zeilenlänge in
  Codepoints. **P-9** Ort im App-Image: `app`. **P-10** Ort nicht bestimmbar → FEHLERHAFT. **P-11** Statuszeile nennt
  die gemeldeten Fehler (≤ 10) und ggf. „weitere nicht aufgeführt“. **P-12** Kopfschlüssel im Abschnitt →
  „Kopfangabe …“.
- **AK-34 „alle bestehenden Tests“** wird wie in `geheimnisse-erkennung` über die Bestandsmengen (7.1) gemessen,
  nicht über jeden einzelnen Testtext.
- **Neue Grenzen:** **G-15** Ein Profilwort, das einen eingebauten Fund nur teilweise überlappt, wird nur außerhalb
  ersetzt; das Stück trägt den Profiltyp. **G-16** Laufzeit mit einem absichtlich bösartigen Profil ist nur durch eine
  große Konstante begrenzt (1.5). **G-17** Austausch der Datei gegen eine Pipe zwischen Prüfen und Öffnen (Linux)
  kann den Start blockieren; harte Links sind nicht erkennbar. **G-18** In der Entwicklungsumgebung gilt der
  Klassenordner als Anwendungsordner.

## 12. Vorschläge zur Verkleinerung (an den Nutzer)

Geprüft wurde, welche AK zusammengelegt oder zurückgestellt werden können, ohne Sicherheit (AK-53 ff.) oder den
Vergleich alt gegen neu (AK-34, AK-35) zu schwächen:

- **Zurückstellen: AK-44 (Positiv-Generator, 100 000 Fälle).** Der Hauptrisiko des Features sind Fehlalarme; dafür
  bleiben Negativkorpus und Negativ-Generator vollständig. Treffer sind deterministisch (ganzes Wort gegen Tabelle);
  der Positivkorpus (≥ 60 Fälle) mit Roundtrip und der Grenzlasttest mit exakter Fundzahl decken jede Art, Option und
  Grenze ab. Ersparnis: ein Generator mit Siegel und Pflege. Folge: kein statistischer Nachweis „100 % von 100 000“.
- **Zusammengelegt (ohne Verlust):** AK-6 mit AK-49 (Prüfsumme in der Anzeige), AK-8 mit AK-9 (ein Knopf, ein Dialog),
  AK-10 bis AK-17 in einen Formattest, AK-27 bis AK-30 in einen Optionentest, AK-36/AK-37 mit der Vorabmessung,
  AK-59 mit der Prüfung (die Anleitung entsteht mit dem Parser), AK-60 verteilt auf die Tasks statt eigener Task.
- **Nicht gekürzt:** Fuzz der Datei (AK-22), 1-GiB-Strom (AK-19), Marke in allen Meldungen (AK-21, AK-54),
  Lesestellen-Test (AK-53), Siegel und Differenztests (AK-34, AK-35), Negativprüfstand (AK-41, AK-42).

## 13. Risiken

- **R-1 Laufzeit der Muster** (G-16): durch Messung in T-5 abgesichert; reicht sie für AK-55 nicht, wird angehalten
  und gemeldet (keine stille Verschärfung der Formatregeln).
- **R-2 Windows-Besonderheiten beim Lesen** (Reparse-Punkte, `NOFOLLOW_LINKS` beim Öffnen) (V): T-7 testet Ordner und
  Link auf dem Entwicklungsrechner; ist ein Link nicht anlegbar, wird der Test mit `Assumptions` übersprungen und der
  Bericht nennt das ausdrücklich (nicht als PASS gewertet, sondern als „nicht geprüft“).
- **R-3 Laufzeit der Siegeltests** über 21 Mengen (der Geheimnis-Differenztest läuft schon über dieselben Mengen).
  Die Zeit steht im Bericht von T-1; keine Menge wird stillschweigend gekürzt.
- **R-4 ui-Bestandstests mit Komponentenlisten** (Kap. 8): Umstellregel 6.4.

## 14. Abweichungen von Plan.md

- **Kap. 4 und 6 (SnakeYAML, YAML-Profil mit regulären Ausdrücken):** ersetzt durch die Textdatei mit `wort`,
  `praefix`, `muster` und Bordmitteln des JDK (D-1, Nachtrag vom 24.11.2026). Die Änderung des Nachtrags von
  „vorgeschlagen“ auf „beschlossen“ ist Aufgabe der Hauptsitzung nach der Freigabe.
- **Kap. 14 (Roadmap: Profile in v0.2 mit Tresor):** Das Profil kommt jetzt ohne Tresor (Abgrenzung der Anforderung).
- Sonst keine. Die Modulrichtung (Kap. 5) bleibt: `io` hängt nur von `core` ab, `app` verdrahtet.

## 15. Zur Freigabe durch den Nutzer

1. **Positiv-Generator weglassen (AK-44)?** Es gäbe dann keinen Zufallstest mit 100 000 passenden Wörtern, aber
   weiterhin alle Tests gegen Fehlalarme und einen Satz von mindestens 60 Trefferbeispielen. **Empfehlung: ja,
   weglassen** (kleiner, das Risiko liegt bei Fehlalarmen).
2. **Bedienung bei fehlerhaftem Profil:** Die Statuszeile meldet den Fehler, der Scan ist gesperrt, und ein Knopf
   „Profilfehler …“ zeigt die Fehlerliste mit der Wahl „Ohne Profil fortfahren“. Beim Start springt kein Fenster auf.
   **Empfehlung: so umsetzen** (kein zusätzlicher Dialog, ohne Profilfehler sieht alles aus wie heute).
3. **Wo liegt die Datei?** Im Ordner der Programmdatei `skillshield.jar`; im späteren Installationspaket im
   Unterordner `app`. Ist dieser Ort nicht bestimmbar, wird der Scan wie bei einer fehlerhaften Datei gesperrt.
   **Empfehlung: ja.**
4. **Das Lesen der Datei kommt in das Modul `skillshield-io`**, nicht in den Kern (der Kern bleibt nachweislich ohne
   Dateizugriff). Das weicht von der Aufzählung der betroffenen Module in der Anforderung ab. **Empfehlung: ja.**
5. **Restrisiko Laufzeit:** Ein absichtlich bösartig geschriebenes Profil kann einen Scan deutlich verlangsamen. Wir
   messen das, bauen aber keinen zusätzlichen Abbruchzähler ein; wer die Datei ändern kann, braucht ohnehin
   Schreibrechte im Programmordner. **Empfehlung: hinnehmen und als Grenze dokumentieren.**

## Freigabe durch den Nutzer (29.11.2026)

Der Nutzer hat Anforderung und Plan freigegeben und alle fünf Empfehlungen aus Kap. 15 übernommen: Positiv-Generator
(AK-44) entfällt; bei fehlerhaftem Profil kein Fenster beim Start, Statuszeile mit Knopf „Profilfehler …“ und Scan-Sperre
bis „Ohne Profil fortfahren“; Datei im Ordner von `skillshield.jar` (Scan gesperrt, wenn nicht bestimmbar); Lesen in
`skillshield-io`; Restrisiko Laufzeit bei bösartigem Profil hingenommen (G-16). Die offenen Fragen OF-F1 bis OF-F6 der
Anforderung gelten mit der Freigabe als bestätigt. Plan.md ist angepasst (Profile: beschlossen).

## Nachtrag der Hauptsitzung nach T-1 (29.11.2026)

1. **22 statt 21 Mengen:** Kap. 7.1 zählt 22 Mengen auf (14 Bestandsmengen, Teil 1i, Negativ-/Positivkorpus, drei
   Generatoren, Mischmenge, Referenz-Ticket); „21“ ist ein Zählfehler. Es gelten die 22 Mengen.
2. **7.1, Beispiele aus AK-24 bis AK-30:** Die Vermutung, `ArvisPro.exe` und `ArvisPro/logs` lägen heute in einem
   eingebauten Fund, trifft nicht zu (gemessen: kein Fund, frei). In T-4 werden sie Profil-Funde über `ArvisPro`.
3. Die Aussage „kein weiteres Wort des Tickets trifft einen Eintrag von Profil B“ wird erst in T-5 gemessen.
4. **Für spätere Tasks vorgemerkt (security T-1, niedrig):** (a) Unverändertheit von `skillshield-core/pom.xml` und
   `src/main/resources` in jeder Abnahme per git diff belegen (oder ins Kern-Siegel aufnehmen); (b) ab T-3 prüfen, dass
   jede Datei unter `core/profil/` das Paket `de.skillshield.core.profil` deklariert; (c) Meldungen zu Profil-Funden
   nennen nur Positionen und Fall-IDs, keine Profilwörter.

## Nachtrag der Hauptsitzung nach T-2 (30.11.2026)

1. **Muster `*a*a*a*b` (Kap. 7.2, AK-55) hat vier `*`** und wäre nach D-5 (höchstens drei) ungültig. Es gelten
   stattdessen die gültigen Muster `a*a*a*b` und `*a*a*b`; Eingabe (Wörter aus 256 `a`) und Erwartung (0 Funde)
   bleiben. AK-55 ist in diesem Sinne zu lesen.
2. **Referenz-Auswerter im Testbaum** (`ProfilPruefstand.Referenz`): unabhängige, langsame Auswertung der Regeln
   D-3 bis D-6 nur für Tests; belegt schon in T-2, dass Prüfstand und Regeln zueinander passen. Ab T-4 laufen die
   Prüfstandtests zusätzlich gegen den echten Erkenner; der Referenz-Auswerter bleibt als zweite Meinung.
3. **Grenzlast-Eingaben nach T-2 (ersetzt die Liste in Kap. 7.2):** `ProfilGrenzlastEingaben.eingaben()` enthält 11
   Eingaben mit AK-55-Schranke (< 2 s je Schritt) gegen das Maximalprofil, darunter die Sicherheits-Eingaben „volles
   Fach, Maske passt“, „127 Präfixlängen“, „viele kurze Wörter“ und „Faltung mit `ausser`“. `gegnerEingaben()`
   enthält 4 Gegner-Fälle zu G-16 (bösartiges Profil, Restrisiko vom Nutzer hingenommen) **ohne Schranke**: alter
   Gegner-Fall, „Mittelsegment scheitert spät“, „Faltung bei Mustern“, „Sonderfach `*`/`?`/`#`“. T-5 misst sie nur
   und nennt die Zahlen im Bericht.
4. **Hinweise für T-5 (security T-2, Durchlauf 3):** (a) Gegner-Fall 1 misst nur den Masken-Vorfilter (alle Muster
   verworfen); teuer sind die Fälle 2 bis 4 – beim Nennen der Zahl vermerken. (b) Modellrechnung security für die
   Fälle 2 bis 4: 70 bis 280 s je Scan bei 1 Mio. Zeichen (G-16, ohne Schranke); die Zahl ist im T-5-Bericht und im
   Abschlussbericht ausdrücklich zu nennen. (c) Die Eingabe „volles Fach, Maske passt“ ist mit etwa 0,8 s im Modell
   die knappste mit Schranke – in T-5 zuerst messen (R-1).

## Nachtrag der Hauptsitzung zu T-3 (30.11.2026)

1. **CR am Dateiende (Widerspruch AK-20 / Plan 1.6 3a):** Es gilt Plan 1.6 3a. Ein CR unmittelbar am Dateiende ohne
   LF gilt als Zeilenende; jedes andere einzelne CR ohne LF ist abgelehnt. AK-20 ist in diesem Sinne zu lesen.
   Entscheidung der Hauptsitzung (fehlalarm- und bedienfreundlicher, kein Schutzverlust).
2. **Fehlende Kopfangabe:** Sie wird als ein Fehler `KOPFANGABE` an Zeile 1 gemeldet und entfällt, wenn vor dem ersten
   Abschnitt eine Zeile unlesbar war (kein Folgefehler). Verfeinerung von Plan 1.6 Punkt 4.
3. **Höchstens ein Fehler je Zeile:** `KOPFANGABE` entfällt auch, wenn Zeile 1 schon einen Fehler hat (ergänzt Plan 1.6
   Punkt 4 und Punkt 2 dieses Nachtrags).

## Nachtrag der Hauptsitzung zu T-4 (01.12.2026)

1. **Erkenner wird in `ProfilZustand` gebaut**, nicht in `ProfilLeser` (kleine Abweichung von Kap. 2.x, ohne Folgen).
2. **AK-37 gemessen** mit eigenem Profil `praefix = ArvisPro-` bzw. `praefix = 47-`: IP-Fund bleibt feldgleich,
   das Teilstück außerhalb trägt den Profiltyp ungekürzt (G-15). Mit Profil A entsteht dort kein Profil-Fund,
   weil `ArvisPro-192` ein Wort ist.
3. **Für T-5 vorgemerkt (security/reviewer T-4, niedrig):** (a) `ProfilReferenzTicketTest` :70, :87, :108 auf
   `assertTrue(a.equals(b), "<Fall-ID>")` umstellen (Passwort/Profilwort nicht in Meldungen); (b) G-11 im Javadoc um
   die gemessenen Unicode-Fälle ergänzen: treffen bei `egal`: Kelvin K→k, İ→i, ẞ→ß; treffen nicht: ı/i, ſ/s, ς/σ,
   NFC/NFD (auch bei `genau`), Vollbreitenzeichen – eine Normalisierung wäre ein späteres Thema; (c) Javadoc
   `ProfilErkenner` „Den Erkenner baut ProfilLeser“ berichtigen, `gefaltetesWort()`-Seiteneffekt entwirren,
   unerreichbaren Quellen-Tiebreak kommentieren, Kontextwort-Limit-Test ehrlich benennen.

## Nachtrag der Hauptsitzung zu T-5 (01.12.2026)

1. **Gegner-Fälle G-16 gemessen** (volle Eingabe, 1 Mio. Zeichen, nur einmalig gemessen, im Build nur an der
   Stichprobe): Fall 1 0,03–0,4 s (nur Masken-Vorfilter), Fall 2 ≈ 50–53 s, Fall 3 ≈ 51–53 s, Fall 4 ≈ 21–22 s;
   eigener schärferer Fall von security 73 s. Obergrenze nach security: ≈ 1,3·10^11 Vergleiche, höchstens etwa
   3 Minuten je Scan bei 1 Mio. Zeichen; Stunden ausgeschlossen.
2. **Grenze (security T-5, niedrig): großes Infix-Profil gegen lange, zeichenreiche Wörter.** Ein gültiges, nicht
   gezielt bösartiges Profil mit bis zu 2 000 Mustern der Form `*xxxx*` gegen Base64-artige Wörter (Anhänge, lange
   Tokens im Log) braucht 1,7–3,7 s je Scan bei 1 Mio. Zeichen (über AK-55, aber keine der elf AK-55-Eingaben).
   Kein Schutzverlust. Wird G-16 zugeschlagen und im Abschlussbericht genannt; möglicher stärkerer Vorfilter
   (Zeichenpaare, seltenstes festes Zeichen) ist ein späteres Thema.
3. Javadoc ProfilErkenner zu G-16 („ohne Schranke gemessen“) und toter Code `Muster.gefaltet` werden in T-6/T-7
   nebenbei bereinigt (reviewer-Anmerkungen T-5).

## Nachtrag der Hauptsitzung zu T-6 (01.12.2026)

1. **Statuszeile:** „1 Eintrag“ (Einzahl), sonst „<n> Einträge“ – sprachliche Präzisierung von Kap. 1.8.
2. **„Zurücksetzen“ hebt „Ohne Profil fortfahren“ nicht auf;** die Entscheidung gilt bis zum Programmende (AK-8).
3. **Für T-7 vorgemerkt (security T-6, niedrig, Härtung):** (a) Etiketten mit Tooltip (`statusProfil`) bekommen wie
   `Bausteine.Knopf` ein `createToolTip()` mit `html.disable`; (b) `Bausteine.etikett` legt das JLabel leer an, setzt
   `html.disable` und erst dann den Text (Bestandsschwäche, heute ohne Auswirkung). Dazu reviewer-Anmerkungen:
   Klassen-Javadoc `Sitzung` zum Profilzustand, Konstante für die 12 Prüfsummen-Zeichen, Test-Helfer
   `assertNotEquals` → `assertNotSame`, gemeinsame Dialog-Attrappe.

## Nachtrag der Hauptsitzung zu T-7 (02.12.2026)

1. **Offene Kleinpunkte (security T-7 Durchlauf 2, niedrig, nur Tests/Doku, nach Abschluss nachzuziehen):**
   (a) `LeseStellenTest`: Muster mit führendem `.` (z. B. `.exec(`) greifen wegen der Wortgrenzen-Prüfung nicht;
   (b) `IO_VERBOTEN` um `javax.net.`, `java.nio.channels`, `java.rmi` ergänzen; (c) `ProfilDateiTest` Junction-Fall:
   erst `waitFor` mit Zeitgrenze, dann Ausgabe lesen, `destroyForcibly()`; TempDir-Pfad auf cmd-Metazeichen prüfen;
   (d) Anleitung Z. 424: „symbolischer Link oder Junction“ statt „Verknüpfung“ (eine `.lnk`-Datei wird als
   fehlerhaftes Profil gelesen, Scan gesperrt).
2. **Build:** Im zweiten Durchlauf scheiterte der unveränderte Core-Test
   `PathRecognizerUnixTest.ak49DreizehnAnfuehrungszeichenArtenMitUnixKoepfen` an seiner 2-s-Grenze bei starker
   Rechnerlast (Spiel/Docker); in Durchlauf 1 grün. qa läuft auf entlastetem Rechner.
3. **Nachgang erledigt (01.12.2026):** Punkte (a) bis (d) umgesetzt (nur Tests und Anleitung). reviewer, security
   und qa PASS; vollständiger Build grün (io jetzt 51 Tests, 2 übersprungen: symbolische Links unter Windows).
