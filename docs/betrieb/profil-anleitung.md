# Profildatei: Anleitung für die IT-Administration

Stand: Feature `profil-grundlage`. Alle Namen in diesem Dokument (`ArvisPro`, `KVBSP`, `Beispiel-KV` usw.) sind
erfunden. Eine echte Profildatei enthält interne Namen Ihrer Organisation und ist vertraulich zu behandeln; sie
gehört nicht in ein Repository und nicht in Tickets.

## 1. Wozu die Profildatei dient

SkillShield ersetzt vor der Weitergabe an eine KI schützenswerte Angaben durch Platzhalter. Eingebaute Erkenner
finden Pfade, E-Mail-Adressen, IP-Adressen, URLs, Passwörter, Tokens und KV-Nummern. Namen, die nur Ihre Organisation
kennt (Programme, Konten, Gruppen, Server, Datenbankobjekte), kann das Programm nicht raten. Dafür gibt es die
Profildatei: eine einfache Textdatei, in der Sie diese Namen als Wörter, Anfänge (Präfixe) oder Muster eintragen.

Ein Profil **erweitert** den Schutz, es verringert ihn nie: Es kann keinen eingebauten Erkenner abschalten, keinen
eingebauten Typ belegen und keinen Fund eines eingebauten Erkenners verändern. Ein Profil-Fund entsteht nur dort, wo
kein eingebauter Fund liegt.

## 2. Ort und Name der Datei

- Name: genau `skillshield-profil.txt` (alles klein geschrieben).
- Ort: im **Ordner der Programmdatei `skillshield.jar`**. Im späteren Installationspaket (App-Image) liegt die JAR im
  Unterordner `app`; dort gehört die Datei hin, also neben `skillshield.jar` im Ordner `app`.
- In der Entwicklungsumgebung gilt der Ordner der übersetzten Klassen als Anwendungsordner.
- Der Ort hängt **nicht** vom Arbeitsverzeichnis ab, auch nicht von Umgebungsvariablen, Einstellungen oder
  Argumenten. Es gibt keinen Auswahldialog. Eine Datei gleichen Namens an anderer Stelle wird nie gelesen.
- Die Datei muss eine normale Datei sein: kein Ordner, kein symbolischer Link, kein Gerät. Sonst gilt sie als
  fehlerhaft (Fehlerart „keine normale Datei oder nicht lesbar“).
- Geladen wird **einmal beim Start**. Nach jeder Änderung muss SkillShield neu gestartet werden.
- Fehlt die Datei, arbeitet SkillShield genau wie ohne Profil. Das ist nur an der Statuszeile („Kein Profil
  geladen“) erkennbar. Wird die Datei gelöscht oder umbenannt, geht der zusätzliche Schutz still verloren.

## 3. Aufbau der Datei

- Kodierung UTF-8 (streng geprüft). Ein Byte-Order-Mark am Dateianfang ist erlaubt. Zeilenende LF oder CR LF; ein
  CR unmittelbar am Dateiende ohne LF gilt als Zeilenende, jedes andere einzelne CR ist ein Fehler. Steuerzeichen außer dem Tabulator sind Fehler.
- Jede Zeile ist leer, ein **Kommentar** (erstes Zeichen nach dem Leerraum ist `#`), ein **Abschnittskopf**
  `[TYPNAME]` oder ein **Eintrag** `schlüssel = wert`. Leerraum (Leerzeichen und Tabulator) um Schlüssel, `=` und Wert
  wird ignoriert; der Wert beginnt hinter dem ersten `=`.
- **Kommentare am Zeilenende gibt es nicht.** `wort = ArvisPro # Programm` ist ein Fehler. Im Muster ist `#` eine
  Ziffer.
- **Kopf** vor dem ersten Abschnitt, beides Pflicht und je genau einmal: `profil-version = 1` und
  `profil-name = Name` (1 bis 60 Zeichen aus Buchstaben, Ziffern, Leerzeichen und Bindestrich). Der Name erscheint in
  der Statuszeile.
- Danach folgen die **Abschnitte**. Jeder Abschnitt gehört zu einem Typ (`[PROGRAMM]`) und enthält Einträge und
  Optionen. Eine Datei darf auch nur aus dem Kopf bestehen.

Ein vollständiges, gültiges Beispiel (erfundene Namen):

```profil
# Beispielprofil mit erfundenen Namen
profil-version = 1
profil-name = Beispiel-KV

[PROGRAMM]
anzeige = Programm
stufe = sicher
wort = ArvisPro

[KONTO]
anzeige = Konto
stufe = sicher
praefix = svc_
ausser = svc_test

[ROLLE]
anzeige = Rolle
muster = ABR_*_RW
muster = ABR_*_RO

[GRUPPE]
anzeige = Gruppe
stufe = sicher
praefix = GG-

[HOST]
anzeige = Server
schreibweise = egal
praefix = srv-
praefix = dbsrv-

[SCHEMA]
anzeige = Datenbankschema
kontext = Schema
schreibweise = gross
wort = ABR_STAGE

[TABELLE]
anzeige = Datenbanktabelle
kontext = Tabelle, View
schreibweise = gross
muster = T_*
```

## 4. Typnamen (Abschnitte)

- Form: ein Großbuchstabe, danach bis zu 31 Großbuchstaben oder Ziffern (`A-Z`, `0-9`, insgesamt höchstens 32
  Zeichen). Kein Unterstrich, keine Kleinbuchstaben: `[ArvisPro]` und `[PROGRAMM_1]` sind Fehler.
- Nicht erlaubt sind die eingebauten Typen `PFAD`, `EMAIL`, `IP`, `URL`, `IK`, `LANR`, `KVNR`, `BSNR`, `PASSWORT`,
  `TOKEN` und `TEXT`.
- Jeder Typname steht höchstens einmal als Abschnitt, und jeder Abschnitt braucht mindestens einen Eintrag mit einer Art.
- Der Typname steht im Platzhalter im Text, zum Beispiel `[[PROGRAMM_1]]`.

## 5. Arten: was erkannt wird

Ein **Wort** im Text ist eine maximale Folge von Wortzeichen. Wortzeichen sind Buchstaben (auch Umlaute und `ß`),
Ziffern, `_` und `-` sowie kombinierende Zeichen. Bindestriche am Anfang und am Ende eines Worts gehören nicht dazu.
Alles andere (Leerzeichen, `. , ; : / \ ( ) " '` usw.) trennt Wörter. Ein Eintrag trifft **immer nur ein ganzes Wort**;
der Fund umfasst genau dieses Wort. Wörter über 256 Zeichen sind nie ein Fund.

| Art | Bedeutung | Länge | Beispiel |
|-----|-----------|-------|----------|
| `wort = X` | das Wort ist gleich X | 3 bis 128 Zeichen | `wort = ArvisPro` |
| `praefix = X` | das Wort beginnt mit X, und mindestens ein weiteres Zeichen folgt | 2 bis 128 Zeichen | `praefix = svc_` |
| `muster = X` | das ganze Wort passt auf X | höchstens 128 Zeichen | `muster = ABR_*_RW` |

Im Muster steht `*` für ein oder mehr Wortzeichen, `?` für genau ein Wortzeichen und `#` für genau eine Ziffer (`0`
bis `9`). Alle anderen Zeichen stehen für sich. Ein Muster braucht **mindestens zwei feste Zeichen** (Zeichen außer `*`,
`?`, `#`) und darf höchstens drei `*` enthalten. `muster = *` oder `muster = a*` werden abgelehnt.

Ein Eintrag, der nie treffen kann, ist ungültig: Anfang mit `-` (bei allen Arten) und Ende mit `-` (bei `wort` und
`muster`). Einträge dürfen keine Leerzeichen enthalten (keine Mehrwort-Einträge). Reguläre Ausdrücke gibt es nicht;
`muster = (a+)+b` ist ein Fehler. Die Art `domaene` ist in dieser Version reserviert und ein Fehler. Doppelte Einträge
(gleiche Art, gleicher Wert, Groß-/Kleinschreibung gleichgültig) sind ein Fehler, auch über Abschnitte hinweg.

## 6. Optionen: wie streng erkannt wird

Jede Option steht je Abschnitt höchstens einmal.

| Option | Werte | Vorgabe |
|--------|-------|---------|
| `stufe` | `sicher`, `wahrscheinlich`, `fraglich` | `wahrscheinlich` |
| `kontext` | Liste von Wörtern, getrennt durch Komma (je 1 bis 64 Wortzeichen) | keine Bedingung |
| `schreibweise` | `genau`, `egal`, `gross` | `genau` |
| `ausser` | Liste von Wörtern, getrennt durch Komma (je 1 bis 128 Wortzeichen) | leer |
| `anzeige` | Name für die Fundtabelle, 1 bis 40 Zeichen aus Buchstaben, Ziffern, Leerzeichen, Bindestrich | der Typname |

- `stufe`: Die Stufe bestimmt die Sicherheit des Funds in der Oberfläche (sicher, wahrscheinlich, fraglich).
- `kontext`: Der Fund gilt nur, wenn unmittelbar davor eines der Kontextwörter steht (Groß-/Kleinschreibung
  gleichgültig) und dazwischen nur Leerzeichen, Tabulator, `:` oder `=` stehen (mindestens eines, höchstens acht, kein
  Zeilenumbruch). Das Kontextwort selbst bleibt Klartext.
- `schreibweise`: `genau` vergleicht die festen Zeichen wie angegeben; `egal` ignoriert Groß-/Kleinschreibung (einfache
  Kleinschreibung je Zeichen, `ß` bleibt `ß`); `gross` wie `genau`, und das Wort besteht außerdem nur aus
  Großbuchstaben, Ziffern, `_` und `-`.
- `ausser`: Wörter, die in **diesem Abschnitt** nie ein Fund sind. Die Liste wirkt nie auf andere Abschnitte oder auf
  eingebaute Erkenner.
- `anzeige`: Nur die Anzeige in der Tabelle; der Platzhalter im Text trägt immer den Typnamen.

## 7. Obergrenzen

Die Grenzen sind fest und nicht einstellbar.

| Grenze | Wert |
|--------|------|
| Dateigröße | höchstens 262 144 Byte (256 KiB) |
| Zeilenlänge | höchstens 512 Zeichen (ohne Zeilenende, Leerraum zählt mit) |
| Einträge | höchstens 2 000 (Zeilen mit `wort`, `praefix` oder `muster`) |
| Wortlänge im Text | höchstens 256 Zeichen |
| gemeldete Fehler | höchstens 10 |

## 8. Fehler und Fehlerarten

Ein Fehler irgendwo lehnt **die ganze Datei** ab; es gibt kein halb geladenes Profil. Auch ein einzelner Tippfehler in
einem unwichtigen Abschnitt sperrt den Scan. Gemeldet werden höchstens 10 Fehler, aufsteigend nach Zeilennummer,
jeder als Zeilennummer und Fehlerart; gibt es mehr, steht der Hinweis „weitere Fehler nicht aufgeführt“. Eine Meldung
enthält nie Zeileninhalt, Typnamen, Wörter oder Muster der Datei. Je Zeile wird höchstens ein Fehler gemeldet.

Ist die Zeile 1 schon fehlerhaft, wird zusätzlich keine fehlende Kopfangabe gemeldet; sie erscheint erst nach der
Korrektur. Die Konstante in der ersten Spalte steht in den Fehlerbeispielen unten (`# erwartet: ...`).

| Konstante | Fehlerart (Text der Meldung) | Typische Ursache |
|-----------|------------------------------|------------------|
| `DATEI_ZU_GROSS` | Datei zu groß | mehr als 262 144 Byte (ohne Zeilennummer) |
| `KEINE_NORMALE_DATEI` | keine normale Datei oder nicht lesbar | Ordner, Link, Gerät, fehlende Leseberechtigung (ohne Zeilennummer) |
| `UNGUELTIGES_ZEICHEN` | ungültiges UTF-8 oder unzulässiges Zeichen | falsche Kodierung, Steuerzeichen, ein CR, das nicht zum Zeilenende gehört |
| `ZEILE_ZU_LANG` | Zeile zu lang | mehr als 512 Zeichen |
| `ZEILE_UNVERSTAENDLICH` | Zeile weder Kommentar, Abschnittskopf noch Eintrag | Zeile ohne `=` |
| `UNBEKANNTER_SCHLUESSEL` | unbekannter Schlüssel | Tippfehler im Schlüssel |
| `ART_NICHT_UNTERSTUETZT` | Art in dieser Version nicht unterstützt | `domaene` |
| `OPTION_DOPPELT` | Option doppelt | dieselbe Option zweimal im Abschnitt |
| `UNGUELTIGER_OPTIONSWERT` | ungültiger Optionswert | Wert einer Option nicht erlaubt |
| `KOPFANGABE` | Kopfangabe fehlt, doppelt oder ungültig | `profil-version` oder `profil-name` |
| `UNGUELTIGER_TYPNAME` | ungültiger Typname | Form `[A-Z][A-Z0-9]{0,31}` verletzt |
| `EINGEBAUTER_TYPNAME` | eingebauter Typname | `[PFAD]`, `[TOKEN]` usw. |
| `ABSCHNITT_DOPPELT` | Abschnitt doppelt | derselbe Typname zweimal |
| `ABSCHNITT_OHNE_EINTRAG` | Abschnitt ohne Eintrag | kein `wort`, `praefix` oder `muster` |
| `EINTRAG_VOR_ABSCHNITT` | Eintrag vor dem ersten Abschnitt | Art oder Option vor dem ersten `[TYP]` |
| `UNGUELTIGER_EINTRAG` | ungültiger Eintrag | Zeichen, Länge, zu wenige feste Zeichen, zu viele `*` |
| `DOPPELTER_EINTRAG` | doppelter Eintrag | gleiche Art und gleicher Wert schon vorhanden |
| `ZU_VIELE_EINTRAEGE` | zu viele Einträge | mehr als 2 000; gemeldet an der Zeile des 2 001. Eintrags |

Beispiele für Fehler. Die erste Zeile jedes Blocks nennt die erwartete Meldung; sie ist selbst Zeile 1 des Blocks.

```profil-fehler
# erwartet: UNGUELTIGER_TYPNAME Zeile 6
profil-version = 1
profil-name = Beispiel-KV
[PROGRAMM]
wort = ArvisPro
[arvispro]
wort = ArvisPro2
```

```profil-fehler
# erwartet: EINGEBAUTER_TYPNAME Zeile 6
profil-version = 1
profil-name = Beispiel-KV
[PROGRAMM]
wort = ArvisPro
[PFAD]
wort = ArvisPro2
```

```profil-fehler
# erwartet: ABSCHNITT_DOPPELT Zeile 6
profil-version = 1
profil-name = Beispiel-KV
[PROGRAMM]
wort = ArvisPro
[PROGRAMM]
wort = ArvisPro2
```

```profil-fehler
# erwartet: ABSCHNITT_OHNE_EINTRAG Zeile 6
profil-version = 1
profil-name = Beispiel-KV
[PROGRAMM]
wort = ArvisPro
[SERVER]
stufe = sicher
```

```profil-fehler
# erwartet: UNGUELTIGER_EINTRAG Zeile 6
profil-version = 1
profil-name = Beispiel-KV
[PROGRAMM]
wort = ArvisPro
wort = Arvis Pro
```

```profil-fehler
# erwartet: UNGUELTIGER_EINTRAG Zeile 6
profil-version = 1
profil-name = Beispiel-KV
[PROGRAMM]
wort = ArvisPro
wort = ArvisPro2 # Programm
```

```profil-fehler
# erwartet: DOPPELTER_EINTRAG Zeile 6
profil-version = 1
profil-name = Beispiel-KV
[PROGRAMM]
wort = ArvisPro
wort = arvispro
```

```profil-fehler
# erwartet: UNBEKANNTER_SCHLUESSEL Zeile 6
profil-version = 1
profil-name = Beispiel-KV
[PROGRAMM]
wort = ArvisPro
stuffe = sicher
```

```profil-fehler
# erwartet: ART_NICHT_UNTERSTUETZT Zeile 6
profil-version = 1
profil-name = Beispiel-KV
[PROGRAMM]
wort = ArvisPro
domaene = KVBSP
```

```profil-fehler
# erwartet: OPTION_DOPPELT Zeile 7
profil-version = 1
profil-name = Beispiel-KV
[PROGRAMM]
wort = ArvisPro
stufe = sicher
stufe = fraglich
```

```profil-fehler
# erwartet: UNGUELTIGER_OPTIONSWERT Zeile 6
profil-version = 1
profil-name = Beispiel-KV
[PROGRAMM]
wort = ArvisPro
stufe = hoch
```

```profil-fehler
# erwartet: KOPFANGABE Zeile 2
profil-version = 2
profil-name = Beispiel-KV
[PROGRAMM]
wort = ArvisPro
```

```profil-fehler
# erwartet: EINTRAG_VOR_ABSCHNITT Zeile 4
profil-version = 1
profil-name = Beispiel-KV
wort = ArvisPro
[PROGRAMM]
wort = ArvisPro2
```

```profil-fehler
# erwartet: ZEILE_UNVERSTAENDLICH Zeile 6
profil-version = 1
profil-name = Beispiel-KV
[PROGRAMM]
wort = ArvisPro
ArvisPro2
```

## 9. Zustände und „Ohne Profil fortfahren“

Die Statuszeile zeigt dauernd einen von vier Zuständen:

1. **Kein Profil geladen**: die Datei existiert nicht. SkillShield arbeitet wie ohne Profil.
2. **Profil geladen**: mit Profilname, Zahl der Einträge und den ersten 12 Zeichen der Prüfsumme (die vollständigen
   64 Zeichen stehen als Kurzinfo).
3. **Profil fehlerhaft, Scan gesperrt**: die Datei existiert, ist aber abgelehnt (mit Zahl der gemeldeten Fehler). Der
   Scan ist gesperrt, damit Namen nicht unbemerkt ungeschützt bleiben. Der Knopf „Profilfehler …“ zeigt die Fehlerliste
   (Zeilennummer und Fehlerart).
4. **Ohne Profil fortgefahren**: im Dialog der Fehlerliste wurde ausdrücklich „Ohne Profil fortfahren“ gewählt. Der
   Scan läuft dann ohne Profil, **Namen aus dem Profil werden nicht geschützt**. Die Wahl gilt nur für diese Sitzung;
   beim nächsten Start wird die Datei erneut geprüft.

Der Inhalt des Profils wird nie angezeigt, nur Name, Zahl der Einträge, Prüfsumme und Fehlerzeilen.

## 10. Prüfsumme

Die Prüfsumme ist SHA-256 über die Bytes der Datei, in Kleinbuchstaben. Sie ändert sich bei jeder Änderung eines Bytes.
Zum Gegenprüfen (Windows PowerShell, im Ordner der Datei):

```
Get-FileHash -Algorithm SHA256 skillshield-profil.txt
```

Unter Linux:

```
sha256sum skillshield-profil.txt
```

Das Ergebnis muss mit der Kurzinfo der Statuszeile übereinstimmen. Die Groß-/Kleinschreibung ist beim Vergleich zu
ignorieren: `Get-FileHash` liefert Großbuchstaben, die Statuszeile und `sha256sum` Kleinbuchstaben. Die Prüfsumme belegt
die Version der Datei, nicht ihre Herkunft; es gibt keine Signatur.

## 11. Gegenmittel gegen zu weite Muster

Ein weites, aber gültiges Muster ist kein Fehler des Programms und wird nicht gewarnt. Mit `muster = T_*` für
Tabellennamen würde auch das Wort `T_Shirt` ersetzt. Vier Mittel, jeweils mit demselben Beispiel:

**a) Stufe senken:** Funde mit `stufe = fraglich` sind in der Fundtabelle als unsicher gekennzeichnet; Sie wählen sie
bewusst ab oder an.

```profil
profil-version = 1
profil-name = Beispiel-KV
[TABELLE]
stufe = fraglich
muster = T_*
```

**b) Kontext verlangen:** Der Fund gilt nur hinter `Tabelle` oder `View`; `T_Shirt` im Satz bleibt stehen.

```profil
profil-version = 1
profil-name = Beispiel-KV
[TABELLE]
kontext = Tabelle, View
muster = T_*
```

**c) Schreibweise einschränken:** Mit `schreibweise = gross` trifft `T_*` nur Wörter aus Großbuchstaben, Ziffern, `_` und
`-` (`T_EXPORT_QUEUE`, nicht `T_Shirt`).

```profil
profil-version = 1
profil-name = Beispiel-KV
[TABELLE]
schreibweise = gross
muster = T_*
```

**d) Ausnahmeliste:** Bekannte Fehltreffer eintragen; `ausser` wirkt nur in diesem Abschnitt und vergleicht ohne
Beachtung der Schreibweise.

```profil
profil-version = 1
profil-name = Beispiel-KV
[TABELLE]
muster = T_*
ausser = T_Shirt, T_Online
```

Die Mittel lassen sich kombinieren. Je enger das Muster, desto weniger Fehlalarme.

## 12. Bekannte Grenzen

- Nur die Arten Wort, Präfix und Muster; keine regulären Ausdrücke, keine `domaene`.
- Nur ganze Einzelwörter; Satzbau und Mehrwort-Namen werden nie erkannt.
- Ein Fund endet am ersten Nicht-Wortzeichen: in `dbsrv-ora01.kvbsp.local` wird nur `dbsrv-ora01` ersetzt.
- Steht ein Wort in einem eingebauten Fund (`ArvisPro` im Pfad `D:\Apps\ArvisPro\logs`), geht es im eingebauten Fund auf.
- Kein Nachladen: Änderungen wirken erst nach einem Neustart.
- Jeder Fehler sperrt den Scan.
- Das Profil wirkt nur auf Text, nicht auf Dateien oder Bilder.
- Eine absichtlich bösartig gebaute Profildatei kann einen Scan stark verlangsamen; wer die Datei schreiben kann, kann
  auch zusätzliche Funde erzeugen. Schützen Sie den Anwendungsordner vor Schreibzugriff.
- Die Prüfsumme belegt die Version der Datei, nicht ihre Herkunft; es gibt keine Signatur.
- Wer im Anwendungsordner schreiben darf, kann die Datei zwischen Prüfung und Öffnen austauschen (unter Linux kann
  eine untergeschobene Pipe den Start blockieren). Harte Links erkennt SkillShield nicht; sie sind normale Dateien.
  Auch hier gilt: Schützen Sie den Anwendungsordner vor Schreibzugriff.
- In der Entwicklungsumgebung gilt der Ordner der übersetzten Klassen als Anwendungsordner.
- Eine Profildatei, die als symbolischer Link oder Junction oder als Cloud-Platzhalter (Reparse-Punkt unter Windows)
  angelegt ist, wird in der Regel als „keine normale Datei“ abgelehnt. Eine Windows-Verknüpfung (.lnk-Datei) unter dem
  Namen der Profildatei wird als fehlerhaftes Profil gelesen und sperrt den Scan. Legen Sie die Datei als gewöhnliche, lokal gespeicherte Datei ab und legen
  Sie den Anwendungsordner nicht in einen synchronisierten Ordner (OneDrive o. Ä.).
- Wird SkillShield von einer Netzfreigabe (UNC-Pfad) gestartet, liegt der Anwendungsordner im Netz, und die
  Profildatei wird ebenfalls über das Netz gelesen; wer die Freigabe beschreiben kann, kann die Datei austauschen.
  Empfohlen ist ein lokaler Anwendungsordner, der vor Schreibzugriff geschützt ist.
