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
- Ort: im **Ordner der Programmdatei `skillshield.jar`**. Im Paket (aus der ZIP) liegt die JAR direkt im
  Programmordner `SkillShield`; dort gehört die Datei hin, also neben `skillshield.jar` im Programmordner `SkillShield`.
- In der Entwicklungsumgebung gilt der Ordner der übersetzten Klassen als Anwendungsordner.
- Der Ort hängt **nicht** vom Arbeitsverzeichnis ab, auch nicht von Umgebungsvariablen, Einstellungen oder
  Argumenten. Es gibt keinen Auswahldialog. Eine Datei gleichen Namens an anderer Stelle wird nie gelesen.
- Die Datei muss eine normale Datei sein: kein Ordner, kein symbolischer Link, kein Gerät. Sonst gilt sie als
  fehlerhaft (Fehlerart „keine normale Datei oder nicht lesbar“).
- Geladen wird **einmal beim Start**. Nach jeder Änderung muss SkillShield neu gestartet werden.
- Fehlt die Datei, arbeitet SkillShield genau wie ohne Profil. Das ist nur an der Statuszeile („Kein Profil
  geladen (optional)“) erkennbar. Wird die Datei gelöscht oder umbenannt, geht der zusätzliche Schutz still verloren.
  „(optional)“ steht auch dann in der Statuszeile, wenn ein verteiltes Profil fehlt; dann wirkt sein zusätzlicher Schutz nicht.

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

1. **Kein Profil geladen (optional)**: die Datei existiert nicht. SkillShield arbeitet wie ohne Profil.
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
- Kurze IPv6-Formen sind kein Fund: `::1`, `::`, `1::`, `a::b` und `dead::beef` bleiben stehen (Näheres zu IPv6 in
  Abschnitt 13, Grenze G-8).
- Benutzerkennungen in Verbindungen bleiben stehen: In `Server=…;User Id=svc_demo` (und mit `Uid=`) wird nur der Host
  ersetzt, nie die Kennung hinter `User Id=` oder `Uid=`. Ein Profil kann sie schützen, wenn sie dort als Konto
  eingetragen ist (zum Beispiel mit `praefix = svc_` im Abschnitt `[KONTO]`).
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

## 13. Fest eingebaut und Profil: Server, Hosts, Verbindungsziele, IPv6

Stand: Feature `server-hosts-erkennung`. Alle Namen in diesem Abschnitt sind erfunden. Die Typnamen `HOST` und
`DBDIENST` sind **nicht** gesperrt: Ein Profil darf Abschnitte `[HOST]` und `[DBDIENST]` enthalten. Ein Profil kann
die eingebauten Regeln dieses Abschnitts aber weder abschalten noch ändern.

**Fest eingebaut (ohne Profil wirksam, unabhängig von Ihrer Organisation):**

- **Vollständige Servernamen im Text** mit einem der fünf internen Suffixe `local`, `intern`, `lan`, `corp`,
  `internal`, mindestens drei Teilen (`rechner.domäne.suffix`) und einem Buchstaben im ersten Teil, zum Beispiel
  `app01.kvbsp.local`. Typ `HOST`, Platzhalter `[[HOST_n]]`. Ein abschließender Punkt am Satzende gehört nicht dazu.
- **Verbindungsziele:** Oracle (`jdbc:oracle:thin:@host:1521/dienst`, `sqlplus benutzer/passwort@host:1521/dienst`
  und die Wörter `sqlldr`, `expdp`, `impdp`, `connect`, `conn`; der Port ist Pflicht; bis zu acht Optionen vor dem
  Benutzernamen und Anführungszeichen davor sind erfasst, Grenzen B-1 bis B-16 unten unter „Oracle-Aufrufe“) und
  ODBC/ADO-Zeichenfolgen
  (`Server=…;Database=…`, `Data Source=…`, `Initial Catalog=…`, `Host=…`; mindestens zwei Paare in einer Zeile).
  Verlassen Sie sich nicht darauf, dass jeder Name einer Verbindung ersetzt wird: Die Regeln greifen nur in den
  genannten Formen und mit den Ausnahmen unter „Grenzen“ weiter unten. **Prüfen Sie die Fundtabelle immer.**
  Ersetzt werden nur der Host (`HOST`) und der Dienstname (`DBDIENST`); Schema, Schlüsselwort, Port, `tcp:` und
  `\Instanz` bleiben stehen. Standardnamen (`master`, `ORCL`, `XE` …), `localhost`, Platzhalter und Variablen
  (`<host>`, `${DB_HOST}`) sind kein Fund.
- **IPv6-Adressen** (`2001:db8::1`), Typ `IP`, Platzhalter `[[IP_n]]`. Ersetzt wird nur die Adresse selbst: eckige
  Klammern, Port (`[2001:db8::1]:8443`), Präfixlänge (`2001:db8::/32`) und Zone (`fe80::1%eth0`) bleiben stehen.

**Ins Profil gehört (organisationsabhängig):**

- **Kurze Hostnamen nach Ihrer Namenskonvention**, also jeder Servername ohne internes Suffix, zum Beispiel
  `srv-app07` oder `dbsrv-ora01`: als `praefix` (`srv-`, `dbsrv-`) oder als `muster`.
- **Kontextwörter** wie `Server` oder `Host` vor Namen ohne Präfix: mit der Option `kontext` im Abschnitt.

Ohne Profil ist `Der Dienst läuft auf SRV-APP07.` kein Fund, weil ohne Namenskonvention nicht von Wörtern wie
`Windows-10` zu trennen. Ein Fund aus dem Profil endet am ersten Nicht-Wortzeichen: Bei `srv-app07.kvbsp.local` ist der
eingebaute Fund der ganze Name (Vorrang vor dem Profil); bei `srv-app07.kvbsp.de` wird nur `srv-app07` ersetzt.

Beispiel (erfundene Namen), das Kurznamen über Präfixe und Namen ohne Präfix über Kontextwort und Muster erfasst:

```profil
# Beispielprofil für Server mit erfundenen Namen
profil-version = 1
profil-name = Beispiel-KV-Server

[HOST]
anzeige = Server
schreibweise = egal
praefix = srv-
praefix = dbsrv-

[RECHNER]
anzeige = Rechner
kontext = Server, Host
schreibweise = egal
muster = app##
muster = sql##
```

**Grenzen, die Sie kennen sollten.** Die eingebauten Regeln sind bewusst vorsichtig, damit keine Dateinamen,
Versionsnummern oder Fachbegriffe ersetzt werden. In den folgenden Fällen bleibt ein Name deshalb **im Klartext
stehen**. Prüfen Sie solche Stellen in der Fundtabelle und markieren Sie den Namen bei Bedarf von Hand.

*Was das Profil kann und was nicht.* Ein Profil-Eintrag (`wort`, `praefix`, `muster`) besteht nur aus Wortzeichen
(Buchstaben, Ziffern, `_`, `-`). **Ein Punkt ist in keinem Eintrag erlaubt**; ein Eintrag mit Punkt (zum Beispiel
`wort = srv01.local`) lehnt die ganze Datei ab und sperrt den Scan (Fehlerart „ungültiger Eintrag“). Das Profil kann
deshalb nie einen ganzen Namen mit Punkt fassen, sondern nur die Teile dazwischen. Bei `srv01.local` ersetzt
`wort = srv01` nur `srv01`, der Rest `.local` bleibt sichtbar. Alle Ratschläge unten gelten in diesem Sinn („soweit das
Profil den Namen fassen kann“).

- **G-2, Namen mit nur zwei Teilen** (`srv01.local`, `fileserver.lan`) im freien Text werden nicht erkannt, weil
  Dateinamen wie `appsettings.local` zu häufig sind. *Rat:* den ersten Teil als `wort` eintragen (`wort = srv01`); dann
  wird `srv01` ersetzt, `.local` bleibt stehen. In einer erkannten Verbindungszeichenfolge ist dagegen auch ein Host
  mit zwei Teilen oder ohne Suffix ein Fund (`Server=srv01.local;Database=Demo`).
- **G-3, weitere Endungen:** Die Liste der internen Suffixe ist fest im Programm und im Profil **nicht erweiterbar**.
  Namen mit anderer Endung (`srv01.kvbsp.de`, `srv01.kvbsp.home`) werden nicht erkannt. *Rat:* Kurznamen mit Präfix im
  Profil erfassen; dabei wird nur der Teil bis zum ersten Punkt ersetzt, der Rest bleibt sichtbar.
- **G-4, nur ein Paar in der Zeile:** `Server=db01` allein (ohne zweites `Name=Wert`, etwa
  `Setzen Sie Server=db01 in der Verbindungszeichenfolge`) und ein Servername ohne Suffix im Text
  (`Server: SRV-APP07`) sind kein Fund. *Rat:* `wort = db01` oder ein Präfix im Profil.
- **G-6, Oracle-Ziel ohne Port:** `jdbc:oracle:thin:@dbsrv-ora01` und TNS-Aliasse (`@ORCL`) werden nicht erkannt, weil
  ein Alias nicht von einem Host zu unterscheiden ist. *Rat:* Präfix oder `wort` im Profil.
- **G-7, andere Schlüssel und Formate:** Erkannt werden nur die Schlüssel `Server`, `Data Source`, `Host` (Host) und
  `Database`, `Initial Catalog` (Dienst). Bei `Address=dbx02;Database=Abrx;User Id=u` wird nur `Abrx` ersetzt, der Host
  hinter `Address=` bleibt stehen; ebenso bei `Network Address=`, `SID=ABRX`, `Service Name=ABRX` und `Dbq=ABRX`. Die
  PostgreSQL-Schlüsselform `host=dbx02 port=5432 dbname=abrx` bleibt ganz stehen. Instanzname und Port
  (`db01\SQLEXPRESS`, `,1433`) bleiben gewollt stehen. *Rat:* die Namen als `wort` ins Profil aufnehmen (für
  Dienstnamen mit `schreibweise = egal`, wenn die Schreibweise wechselt).
- **G-13, derselbe Name an zweiter Stelle (wichtig):** Ersetzt werden nur die Vorkommen **in der Verbindung**. Der Name
  wird **nicht mitgezogen**: In `Server=dbx02;Database=Abrx; Danach wurde dbx02 neu gestartet und Abrx geprueft.`
  stehen `dbx02` und `Abrx` im Satz danach weiter im Klartext, auch bei Oracle-Zielen. *Rat:* **Nehmen Sie jeden Namen,
  der in einer Verbindung gefunden wird, zusätzlich als `wort` ins Profil auf**, und prüfen Sie die Fundtabelle auf
  weitere Vorkommen; markieren Sie übrig gebliebene von Hand.
- **G-12, Umlaute:** Host- und Dienstnamen mit Umlauten oder anderen Nicht-ASCII-Zeichen werden nicht erkannt (kein
  Fund, auch kein Teilfund). Prüfen Sie solche Stellen in der Fundtabelle und markieren Sie sie von Hand.
- **G-14 und G-16, Platzhalter und Klammern:** Standardnamen (`master`, `ORCL`), `localhost`, `<host>`, `${DB_HOST}` und
  ein Wert in geschweiften Klammern (`Server={db;01}`, das `;` darin trennt den Wert) sind kein Fund. Prüfen Sie
  Verbindungen mit solchen Werten von Hand.
- **G-9, IPv6-Schreibweisen:** Zone (`%eth0`), eingebettete IPv4 (`::ffff:192.0.2.1`), Windows-Literale
  (`2001-db8--1.ipv6-literal.net`) und `ip6.arpa`-Namen sind nicht erfasst. Von einer Adresse mit Zone wird nur die
  reine Adresse ersetzt, die Zone bleibt sichtbar. Eine eingebettete IPv4 bleibt Fund des IPv4-Erkenners. Das Profil
  kann IPv6 nicht erfassen.
- **G-13a, Bindestrich hinter dem Suffix:** `app01.kvbsp.local-Dienst` und `app01.kvbsp.local-` sind kein Fund, weil
  der Name mit dem Bindestrich weitergeht. *Rat:* Präfix oder `wort = app01` im Profil; dann wird nur `app01`
  ersetzt, `.kvbsp.local-Dienst` bleibt sichtbar.
- **G-16a, Anführungszeichen:** In ODBC-Zeichenfolgen sind Host oder Dienst kein Fund, wenn sie das letzte Paar
  der Zeile vor einem `"` sind (`cs: "Database=Demo;Server=db01"`), wenn der Wert selbst in Anführungszeichen steht
  (`Server="db01"`, `Database='Demo'`) oder wenn vor dem Port ein Leerzeichen steht
  (`Server = tcp:db01 , 1433`). *Rat:* Host und Dienst als `wort` im Profil.
- **G-16b, Kurzform ohne Port:** `Data Source=db01/ABRPROD;User Id=u` liefert weder Host noch Dienst. *Rat:* beide als
  `wort` im Profil.
- **G-17, TNS-Deskriptor:** In `@(DESCRIPTION=(ADDRESS=(HOST=db01)(PORT=1521)))` bleiben Host und Dienst stehen.
  *Rat:* `wort` oder Präfix im Profil (ein Name mit Suffix im freien Text ist ein Fund, siehe oben).
- **G-18, Passwort in Anführungszeichen mit `@` oder `/`:** In `sqlplus scott/"a@b"@db01:1521/ABRPROD` bleiben Host
  und Dienst stehen; das Passwort wird trotzdem als Passwort ersetzt, auch wenn die ganze Angabe in Anführungszeichen
  steht (`sqlplus "scott/"a@b"@db01:1521/ABRPROD"`). Das Feature `oracle-passwortluecke` hat daran nichts geändert.
  *Rat:* Host und Dienst als `wort` im Profil.
- **G-1, URLs, UNC-Pfade, E-Mail-Adressen:** Server darin gehen im jeweiligen Fund (`[[URL_n]]`, `[[PFAD_n]]`,
  `[[EMAIL_n]]`) auf und haben keinen eigenen Platzhalter; geschützt sind sie trotzdem. Ein Kurzname und derselbe Name
  mit Domäne erhalten verschiedene Platzhalter (G-5).
- **Oracle-Aufrufe (`sqlplus`, `sqlldr`, `expdp`, `impdp`, `connect`, `conn`), Grenzen B-1 bis B-16:** Stand Feature
  `oracle-passwortluecke`. Hinter einem dieser Wörter ersetzt SkillShield das Passwort in `benutzer/passwort@ziel`,
  aber nur in den hier gezeigten Schreibweisen. **Die Liste nennt die bekannten Grenzen; sie muss nicht vollständig
  sein. Prüfen Sie jede Zeile mit einem Oracle-Aufruf selbst, bevor Sie sie weitergeben.**
  `connect` und `conn` zählen nur am Zeilenanfang oder hinter einer Eingabeaufforderung wie `SQL>`; mitten im Satz
  (`Bitte conn scott/…`) bleibt das Passwort stehen. Vor dem Benutzernamen dürfen bis zu acht Optionen
  stehen (`-S`, `-L`, `-M`) und genau ein Anführungszeichen (`"` oder `'`). Mit Port im Ziel werden auch Host und
  Dienst ersetzt. Benutzername, `@`, Port und Anführungszeichen bleiben stehen. Ein Passwort mit Leerraum,
  `@` oder `/` muss in doppelten Anführungszeichen stehen (`scott/"a b"@ziel`; dann bleiben Host und Dienst stehen,
  siehe G-18).
  Beispiel: `sqlplus scott/Kaffeetasse47@dbx:1521/ABRX` → `sqlplus scott/[[PASSWORT_1]]@[[HOST_2]]:1521/[[DBDIENST_3]]`
  Beispiel: `sqlplus -S -L -M scott/Kaffeetasse47@dbx:1521/ABRX` → `sqlplus -S -L -M scott/[[PASSWORT_1]]@[[HOST_2]]:1521/[[DBDIENST_3]]`
  Beispiel: `sqlplus -S "scott/Kaffeetasse47@dbx:1521/ABRX" as sysdba` → `sqlplus -S "scott/[[PASSWORT_1]]@[[HOST_2]]:1521/[[DBDIENST_3]]" as sysdba`
  Beispiel: `SQL> conn scott/Kaffeetasse47@dbx:1521/ABRX` → `SQL> conn scott/[[PASSWORT_1]]@[[HOST_2]]:1521/[[DBDIENST_3]]`
  Beispiel: `Bitte conn scott/Kaffeetasse47@dbx:1521/ABRX eingeben` → `Bitte conn scott/Kaffeetasse47@[[HOST_1]]:1521/[[DBDIENST_2]] eingeben`
  Was nicht oder nicht vollständig geschützt wird. **In allen Fällen außer B-6, B-7 und B-9 bleibt ein Geheimnis im
  Klartext stehen: Markieren Sie es von Hand.**
  - **B-1, mehr als acht Optionen:** kein Fund.
    Beispiel: `sqlplus -a -b -c -d -e -f -g -h -i scott/Kaffeetasse47@dbx:1521/ABRX` → `sqlplus -a -b -c -d -e -f -g -h -i scott/Kaffeetasse47@dbx:1521/ABRX`
  - **B-2, Option mit eigenem Wert** (`-c wert`): Sie beendet die Suche, kein Fund.
    Beispiel: `sqlplus -c wert scott/Kaffeetasse47@dbx:1521/ABRX` → `sqlplus -c wert scott/Kaffeetasse47@dbx:1521/ABRX`
  - **B-3, Anführungszeichen hinter dem Passwort** statt hinter dem Ziel: kein Fund.
    Beispiel: `sqlplus "scott/Kaffeetasse47"@dbx:1521/ABRX` → `sqlplus "scott/Kaffeetasse47"@dbx:1521/ABRX`
  - **B-4, maskiertes (`\"`), von Leerraum gefolgtes oder doppeltes Anführungszeichen** vor dem Benutzernamen: kein Fund.
    Beispiel: `sqlplus ""scott/Kaffeetasse47@dbx:1521/ABRX` → `sqlplus ""scott/Kaffeetasse47@dbx:1521/ABRX`
  - **B-5, Passwort mit Leerraum ohne doppelte Anführungszeichen:** kein Fund.
    Beispiel: `sqlplus scott/Wolke Fuchs7@dbx:1521/ABRX` → `sqlplus scott/Wolke Fuchs7@dbx:1521/ABRX`
  - **B-6, Punkt im Ziel:** Es bleibt beim Fund der E-Mail-Adresse (G-6): Sie umfasst Benutzername, Passwort und Host.
    Das Passwort ist geschützt, der Host hat keinen eigenen Platzhalter, der Dienst wird ersetzt.
    Beispiel: `sqlplus scott/Kaffeetasse47@dbsrv-ora01.kvbsp.local:1521/ABRPROD` → `sqlplus [[EMAIL_1]]:1521/[[DBDIENST_2]]`
  - **B-7, `$` im Benutzernamen:** Es bleibt beim Fund des Pfad-Erkenners (er liest `$x/…` als Umgebungsvariable). Das
    Passwort ist geschützt, es gibt keinen eigenen Passwort-Fund, Host und Dienst werden nicht einzeln ersetzt.
    Beispiel: `sqlplus app$x/Kaffeetasse47@dbx:1521/ABRX` → `sqlplus app[[PFAD_1]]`
  - **B-8, offene Schutzlücke:** Bei null bis zwei Optionen ohne Anführungszeichen bleibt ein Geheimnis in einer
    Option vor dem Benutzernamen im Klartext, zum Beispiel `--pwd=…`, `--pass=…` oder eine JDBC-Adresse mit Passwort.
    So war es schon vor diesem Feature. Ab drei Optionen oder mit Anführungszeichen wird es geschützt. Bei der Form
    `--pwd=…` wird das Passwort der Verbindung selbst auch hier ersetzt (bei `--pwd …` mit Leerzeichen nicht, siehe B-15). *Rat:* **Prüfen Sie solche Zeilen vor dem Weitergeben selbst** und
    markieren Sie das Geheimnis von Hand.
    Beispiel: `sqlplus --pwd=Laterne5821 scott/Kaffeetasse47@dbx:1521/ABRX` → `sqlplus --pwd=Laterne5821 scott/[[PASSWORT_1]]@[[HOST_2]]:1521/[[DBDIENST_3]]`
  - **B-9, bekannter Fehlalarm:** Fließtext in Anführungszeichen mit `/` und `@` hinter einem dieser Wörter wird
    wie Zugangsdaten gelesen; das Mittelstück wird ersetzt (ohne Anführungszeichen und mit höchstens zwei Optionen war das
    schon vorher so; ab drei Optionen ist es neu).
    *Rat:* Wählen Sie den Fund in der Fundtabelle ab, wenn es kein Passwort ist.
    Beispiel: `Bitte sqlplus "Wort/Wort@Wort" eingeben` → `Bitte sqlplus "Wort/[[PASSWORT_1]]@Wort" eingeben`
  - **B-10, Anführung ohne Ziel oder ohne `@`:** kein Fund.
    Beispiel: `sqlplus "scott/Kaffeetasse47"` → `sqlplus "scott/Kaffeetasse47"`
  - **B-11, `userid=` bei `sqlldr`, `expdp` und `impdp`** (auch `USERID="…"`): kein Fund.
    Beispiel: `expdp userid=scott/Kaffeetasse47@dbx:1521/ABRX` → `expdp userid=scott/Kaffeetasse47@dbx:1521/ABRX`
  - **B-12, `sqlplus.exe` statt `sqlplus`:** kein Passwort-Fund. Steht ein Pfad davor (`C:\oracle\bin\sqlplus.exe`),
    wird nur der Pfad ersetzt.
    Beispiel: `sqlplus.exe scott/Kaffeetasse47@dbx:1521/ABRX` → `sqlplus.exe scott/Kaffeetasse47@dbx:1521/ABRX`
    Beispiel: `C:\oracle\bin\sqlplus.exe scott/Kaffeetasse47@dbx:1521/ABRX` → `[[PFAD_1]] scott/Kaffeetasse47@dbx:1521/ABRX`
  - **B-13, ohne `@ziel` und ohne Anführungszeichen:** kein Fund.
    Beispiel: `sqlplus scott/Kaffeetasse47` → `sqlplus scott/Kaffeetasse47`
    Beispiel: `SQL> conn scott/Kaffeetasse47` → `SQL> conn scott/Kaffeetasse47`
  - **B-14, `conn` oder `connect` in einer Aufzählung** (`1. conn …`, `- conn …`): Das Passwort bleibt im
    Klartext, Host und Dienst werden ersetzt.
    Beispiel: `1. conn scott/Kaffeetasse47@dbx:1521/ABRX` → `1. conn scott/Kaffeetasse47@[[HOST_1]]:1521/[[DBDIENST_2]]`
  - **B-15, Option mit Leerzeichen vor dem Wert** (`--pwd Wert` statt `--pwd=Wert`): Der Optionswert wird ersetzt, das
    Passwort der Verbindung bleibt im Klartext, Host und Dienst bleiben stehen (technisch ein Fall von B-2).
    Beispiel: `sqlplus --pwd Laterne5821 scott/Kaffeetasse47@dbx:1521/ABRX` → `sqlplus --pwd [[PASSWORT_1]] scott/Kaffeetasse47@dbx:1521/ABRX`
  - **B-16, `/` oder `@` im Passwort ohne doppelte Anführungszeichen:** Bei `/` kein Fund. Bei `@` wird nur der Teil vor
    dem ersten `@` ersetzt; der Rest, Host und Dienst bleiben im Klartext. Setzen Sie solche Passwörter in doppelte
    Anführungszeichen (`scott/"Kaff@ee47"@ziel`).
    Beispiel: `sqlplus scott/Kaff/ee47@dbx:1521/ABRX` → `sqlplus scott/Kaff/ee47@dbx:1521/ABRX`
    Beispiel: `sqlplus scott/Kaff@ee47@dbx:1521/ABRX` → `sqlplus scott/[[PASSWORT_1]]@ee47@dbx:1521/ABRX`

Beispielprofil für die Ratschläge oben (erfundene Namen). Die Beispiele wurden mit den Texten der Grenzen getestet
(`ServerAnleitungRatTest`):

```profil
# Beispielprofil für die Grenzen mit erfundenen Namen
profil-version = 1
profil-name = Beispiel-Hosts-Grenzen

[HOST]
anzeige = Server
schreibweise = egal
praefix = dbsrv-
wort = srv01
wort = db01
wort = app01
wort = dbx02

[DBDIENST]
anzeige = Datenbankdienst
schreibweise = egal
wort = Abrx
wort = ABRPROD
wort = Demo
```

Die vollständige Liste der Grenzen steht im Javadoc des Pakets `de.skillshield.core.recognizer.server`.
