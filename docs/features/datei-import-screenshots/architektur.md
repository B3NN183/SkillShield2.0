# Architektur: Datei-Import, Stufe 3: Screenshots und Bilder per Texterkennung (`datei-import-screenshots`)

Status: Entwurf vom 15.12.2026, **nicht freigegeben**. Grundlage: `anforderung.md` (AK-1 bis AK-84, D-1 bis D-18,
M-23 bis M-27, G-71 bis G-86 der Anforderung, F-1 bis F-8, B-1 bis B-4, A-1 bis A-11, S-1 bis S-7), das abgeschlossene
PDF-Feature (`datei-import-pdf/architektur.md` bis N-55, Commit `1eb3e97`) und der Code im Stand von `1eb3e97`.
Entscheidungen dieses Plans zählen ab **D-19** weiter. **(V-n)** = Vermutung über Bibliothek, Tesseract oder JDK, die
ich ohne Netz und ohne Ausführen nicht belegen kann; jede wird in dem genannten Task gemessen, bevor Produktcode davon
abhängt (Kap. 13). Kein neues Build-Plugin. Neue Bibliotheken nur nach Freigabe (Kap. 12, Kap. 20).

**Nummern.** Ablehnungsgründe: M-23 bis M-27 wie in der Anforderung (PDF endet bei M-22). **Bekannte Grenzen:** Die
Anforderung nummeriert G-71 bis G-86; diese Nummern sind im PDF-Plan schon vergeben (G-71 bis G-98). Zuordnung für
Code, Tests, Anleitung und `DateiGrenzenVollstaendigTest`: **Anforderung G-n → Plan G-(n+28)**, also G-71 → G-99,
G-72 → G-100, …, G-86 → G-114. Neue Grenzen dieses Plans: G-115 bis G-119 (Kap. 16). T-14 trägt die Zuordnung als
Nachtrag in `anforderung.md` ein.

## 1. Lösungsansatz

Ein Bild geht denselben Weg wie eine PDF-Datei: Bytes aus der vorhandenen Lesestelle, ein eigener Leser davor, der Text
als **eine Einheit** in die `Sitzung`, Ausgabe genau Bereich 3 als `.txt` (UTF-8 ohne Kennung), Rückübersetzung wie
bei Textdateien. Der Leser hat vier Stufen, jede in eigener Klasse im neuen Paket `de.skillshield.io.bild`:

1. **Vorprüfung ohne Bibliothek** (`PngPruefung`, `PngEntpacker`, `JpegPruefung`): Kopf, Maße (vor jedem Pixel),
   Blöcke bzw. Abschnitte, Prüfsummen, Varianten, Zähler beim Entpacken. Sie baut **Kernbytes**: eine Kopie des Bildes
   nur mit den Teilen, die das Dekodieren braucht (PNG: `IHDR`, `PLTE`, `tRNS`, `IDAT`, `IEND`; JPEG: `SOI`, `DQT`,
   `DHT`, `DRI`, `SOF`, `SOS` mit Daten, `EOI`, dazu ein festes 12-Byte-`APP14`). Metadaten, Textblöcke, Vorschaubilder,
   Animationen und Bytes nach dem Bildende erreichen den Dekoder nie.
2. **Dekodieren mit dem JDK** (`BildDekodierer`, einzige Datei mit `javax.imageio`): ausdrücklich der PNG- bzw.
   JPEG-Leser des JDK, nur aus dem Arbeitsspeicher, jede Warnung ist M-7, Pixelzähler und Frist an der Dekodierung.
3. **Graustufen** (`Graustufen`, rein): Alpha auf Weiß, feste Helligkeitsformel, 8 Bit je Pixel, feste Vergrößerung
   nach Messung (T-5). Die Bildbytes und Pixel werden danach nicht gehalten.
4. **Texterkennung** über die Schnittstelle `de.skillshield.io.Texterkennung`; die einzige Umsetzung
   (`TesseractAnbindung`, einzige Datei mit Namen der Bibliothek) lädt Tesseract erst beim ersten Bild aus **einem
   festen Ort**, übergibt nur Grauwert-Bytes (nie einen Pfad), mit den festen Sprachen `deu+eng`, und liefert Text und
   je Wort die Sicherheit.

Danach bereinigt `BildBereinigung` den Text nach D-9 (ohne Kürzen), `BildEinordnung` zählt und entscheidet M-5, M-3,
M-26. `BildDatei` führt alles in einem eigenen Daemon-Faden mit Frist 60 s (Muster `PdfDatei`). Die Oberfläche fragt
vor **jedem** Speichern einer Datei aus einem Bild nach (D-11). Für Tests ohne Tesseract wird die Texterkennung über
den Konstruktor der `Sitzung` bzw. ein Argument der Fassade ersetzt (feste, verlangsamte, fehlende, fehlerhafte
Ausgabe); im Produkt gibt es nur die eine feste Umsetzung.

```
Oberfläche (ui)                         skillshield-io                                         Datei / Rechner
Datei öffnen --Pfad--> Dateien.laden(Dateiquelle .png/.jpg/.jpeg, Texterkennung)
                         -> AnwenderdateiLesestelle.lesen (<= 10 MiB + 1 Byte)      <-- Quelle (nur lesen)
                         -> bild.BildDatei.lesen(bytes, format, texterkennung)   [Faden, Frist 60 s]
                              1. PngPruefung/JpegPruefung (+PngEntpacker)  -> Kernbild(Maße, Kernbytes)
                              2. Verfügbarkeit (fester Ort, Dateien da)     -> M-24 / M-25
                              3. BildDekodierer (JDK-Leser, Speicher)       -> BufferedImage (nur im Faden)
                              4. Graustufen (Alpha auf Weiß, Faktor f)      -> byte[] grau
                              5. Texterkennung.erkennen(grau, b, h, frist)  -> Text + Sicherheit je Wort
                                   TesseractAnbindung: nativ, nur Bytes        <-- C:\…\Tesseract (fester Ort)
                              6. BildBereinigung (D-9), BildEinordnung (M-5, M-3, M-26, Bericht)
                       <- GeladeneDatei (Text, Dateibericht.Bild)  -- Bytes und Grauwerte überschrieben
Sitzung: Scan, Tabelle, Auswahl, Bereich 3 (unverändert wie bei .txt)
Datei speichern --> Rückfrage Texterkennung (D-11, immer, zuerst) --> übrige Rückfragen
                --> Dateien.pseudonymisiert -> UTF-8 (Bereich 3) -> AnwenderdateiSchreibstelle    --> Ziel .txt
Datei zurückübersetzen: .txt wie Stufe 1; .png/.jpg/.jpeg -> M-22 (vor jedem Auftrag)
```

## 2. Ist-Stand (gelesen im Stand `1eb3e97`)

- **PDF ist abgeschlossen** (T-7, Commit `1eb3e97`). Damit sind Rückfrage-Muster, Dateibericht mit eingebettetem
  Record, `Dateiformat.ausgabe()`, M-19 bis M-22, `DateiAuftrag.quellformat()`, `Texte.ablehnung(…, quelle)`,
  `PdfDatei`-Fadenmuster, Wächter-Muster (`PdfBibliothekWaechterTest`, `PdfWaechterTest`), `SpurenfreiheitIT`,
  `NetzHaken`, `ZweiteJvm`, `JarLizenzenIT` und das io-Test-JAR vorhanden (A-1 der Anforderung: erledigt).
- `Dateiformat` hat sieben Werte mit **genau einer** Endung je Wert; `ausDateiname` vergleicht nur diese. JPEG braucht
  zwei Endungen (`jpg`, `jpeg`).
- `Ablehnung` M-1 bis M-22, `nummer() = ordinal() + 1`. `DateiAbgelehnt` trägt Grund, Teilart, **eine** Zahl. M-26
  braucht zwei Zahlen (unsicher, gesamt), M-25 den Namen des Modells.
- `Dateibericht` hat `Optional<Pdf>`; zwei Konstruktoren. `GeladeneDatei.pdf(text, zahlen)`.
- `Dateien.laden` wählt die Grenze nach Format und verzweigt; `pseudonymisiert` lässt Text und PDF zu;
  `zurueckuebersetzt` lehnt PDF mit M-22 ab; `zielPruefen` nutzt `format.ausgabe()`.
- `PdfBereinigung` (paketintern) schneidet Leerzeilen am Anfang und Leerraum am Ende ab; D-9 verbietet das für Bilder.
  `Frist` ist paketintern in `pdf`.
- `Sitzung.dateiSpeichernAnfordern`: Reihenfolge `OHNE_ERSETZUNG_SPEICHERN`, `CSV_AUFBAU`, `PDF_NICHT_UEBERNOMMEN`,
  Ziel-Dialog, `ZIEL_ERSETZEN`. `dateiZurueckuebersetzenAnfordern` lehnt PDF vor dem Auftrag mit M-22 ab. `Sitzung.java`
  hat rund 1 590 Zeilen (PDF R-12).
- `MeldungenSiegelTest` (ui) siegelt M-1 bis M-18; M-1 nur mit Endungsliste als Platzhalter, und die Liste darf sich
  nur um `.pdf` ändern (`ohneNeueEndung`). M-19 bis M-22 sind **nicht** gesiegelt.
- `DateiWaechterTest` (io): `java.util.zip` nur in `office` und `pdf/PdfEntpacker.java` (dort nur `Inflater`), kein
  regulärer Ausdruck in neuen Klassen, feste Liste neuer Klassen. `QuelltextWaechterTest` (ui, app) verbietet u. a.
  `System.load`, `ProcessBuilder`, `java.net.`, `ImageIO.write`.
- Parent-POM: `maven.compiler.release` 21, Enforcer verlangt Java `[21,22)`.
- **Lokales Maven-Repository:** enthält weder Tess4J noch JNA noch Lept4J (geprüft per Dateisuche). Die Bibliotheken
  müssen also einmal mit Netz geholt werden (Kap. 12.3).
- Tests, die `.png` oder `.jpg` heute als „abgelehnt“ benutzen: Kap. 11.

## 3. Entscheidungen

- **D-19: Ein Paket, die Bibliothek in genau einer Datei.** Neues Paket `de.skillshield.io.bild`. Namen der
  Texterkennungs-Bibliothek (Tess4J, JNA, Lept4J bzw. `java.lang.foreign` bei Weg C) stehen im Produkt **nur** in
  `bild/TesseractAnbindung.java`; `javax.imageio` nur in `bild/BildDekodierer.java`; `java.util.zip.CRC32` nur in
  `bild/PngPruefung.java`; `java.util.zip.Inflater` nur in `bild/PngEntpacker.java`. Bibliotheksfreie Logik kommt nie
  in `TesseractAnbindung` (Lehre aus PDF N-37); Obergrenze 400 Zeilen für diese Datei (Wächter).
- **D-20: Vorprüfung ohne Bibliothek, Kernbytes (A-2, AK-2, AK-8, AK-11, AK-12, AK-14, AK-36, AK-38).**
  - *PNG:* 8-Byte-Kennung an Byte 0. Blockgang linear: Länge (höchstens 2^31−1 und innerhalb der Datei, sonst M-7),
    Typ (vier ASCII-Buchstaben), CRC-32 jedes Blocks wird geprüft (M-7). Genau ein `IHDR` als erster Block (Länge 13);
    Breite/Höhe 0 → M-7; unter 20, über 10 000 oder mehr als 25 000 000 Pixel → **M-23**, bevor irgendetwas entpackt
    wird. Farbtyp/Bittiefe nur in den zulässigen Paaren der PNG-Norm, Kompression/Filter 0, Zeilenverschränkung 0
    oder 1 (sonst M-7). `PLTE` höchstens einmal, vor `IDAT`, Länge Vielfaches von 3, höchstens 256 und höchstens
    2^Bittiefe Einträge, Pflicht bei Farbtyp 3 (M-7). `tRNS` passend zum Farbtyp und höchstens so viele Einträge wie
    `PLTE` (M-7). `IDAT`-Blöcke lückenlos hintereinander (M-7). Unbekannter **kritischer** Block (erster Buchstabe groß)
    → M-7; unbekannte Nebenblöcke und alle bekannten Nebenblöcke (`tEXt`, `zTXt`, `iTXt`, `eXIf`, `tIME`, `iCCP`,
    `sPLT`, `pHYs`, `gAMA`, `cHRM`, `sRGB`, `acTL`, `fcTL`, `fdAT` …) werden **nicht** in die Kernbytes übernommen. `IEND`
    mit Länge 0 beendet den Gang; was danach kommt, wird nicht gelesen. Höchstens `MAX_BLOECKE = 100 000` Blöcke (M-7).
    APNG: Das Standardbild sind die `IDAT`-Blöcke; `fdAT` wird verworfen (AK-14).
  - *PNG-Entpacken mit Zähler (`PngEntpacker`):* Die verbundenen `IDAT`-Daten werden als zlib-Strom (Kopf und Adler-32
    geprüft, Voreinstellungswörterbuch M-7) entpackt, **ohne** die Ausgabe zu behalten. Die Soll-Länge wird aus Maßen,
    Farbtyp, Bittiefe und Verschränkung (sieben Adam7-Durchgänge) berechnet; mehr als Soll (Abbruch bei Soll + 1 Byte)
    oder weniger als Soll → M-7; jedes Filterbyte muss 0 bis 4 sein (M-7). Komprimierte Nebenblöcke (`iCCP`, `zTXt`,
    komprimiertes `iTXt`) werden ebenso gezählt und verworfen, Grenze `MAX_NEBENBLOCK = 16 777 216` Byte je Block,
    darüber M-7 (AK-36). Gezählt wird immer die tatsächliche Ausgabe.
  - *JPEG:* `FF D8 FF` an Byte 0. Abschnittsgang linear: jeder Marker nach `FF` (Füllbytes `FF` erlaubt), Länge innerhalb
    der Datei (M-7). Genau ein `SOF`, vor dem ersten `SOS`. Zulässig nur `SOF0`, `SOF1`, `SOF2` mit Genauigkeit 8 Bit und
    1 oder 3 Komponenten; `SOF3`, `SOF5` bis `SOF15` (verlustfrei, hierarchisch, arithmetisch), 12 Bit, 4 Komponenten
    (CMYK, YCCK) → M-7. Höhe 0 (`DNL`) → M-7. Maße → M-23 wie bei PNG, vor jedem Dekodieren. Entropiedaten nach `SOS`
    werden bis zum nächsten echten Marker übersprungen (`FF 00` und `RST0`–`RST7` gehören zu den Daten). Höchstens
    `MAX_SCANS = 64` `SOS` (M-7, Fortschrittsstufen-Flut) und `MAX_ABSCHNITTE = 10 000` Abschnitte (M-7). `EOI` Pflicht
    (fehlt → M-7, AK-11); danach wird nichts gelesen. Kernbytes: `SOI`, `DQT`, `DHT`, `DRI`, `SOF`, `SOS` mit Daten,
    `EOI`; aus `APP14` („Adobe“, genau 12 Byte Nutzlast) wird nur das Transformations-Byte in ein festes, selbst gebautes
    `APP14` übernommen (sonst würden RGB-JPEGs als YCbCr gelesen); alle übrigen `APPn` (EXIF, XMP, IPTC, ICC, JFIF) und
    `COM` entfallen.
  - Ergebnis: `Kernbild(Dateiformat format, int breite, int hoehe, byte[] kernbytes)`; `toString` nur Zahlen.
  - Grundsatz wie PDF N-18: Wo die Vorprüfung ein Bild anders lesen könnte als der JDK-Leser, wird abgelehnt (M-7).
    Weil der Leser nur die Kernbytes sieht, liest er nichts, was die Vorprüfung nicht gesehen hat.
- **D-21: Dekodieren mit dem JDK, streng, im Speicher (A-2, AK-11 bis AK-13, AK-36, AK-39).** `BildDekodierer` wählt
  aus `ImageIO.getImageReadersByFormatName` genau den Leser, dessen Anbieterklasse
  `com.sun.imageio.plugins.png.PNGImageReaderSpi` bzw. `com.sun.imageio.plugins.jpeg.JPEGImageReaderSpi` heißt
  (Vergleich des Klassennamens; fehlt er, M-7). Fremde Leser, die ein Paket im Klassenpfad anmeldet, werden so nie
  benutzt; zusätzlich schließt der Bauplan Bild-Pakete aus (Kap. 12). Eingabe nur
  `new MemoryCacheImageInputStream(new ByteArrayInputStream(kernbytes))` (nie `ImageIO.read`, nie
  `createImageInputStream`: diese können Zwischenspeicher-Dateien anlegen, V-11). `ImageReadParam` ohne
  Quellbereich, Standardbild Index 0, `ignoreMetadata = true`. Ein `IIOReadWarningListener` macht jede Warnung zu M-7;
  ein `IIOReadUpdateListener` zählt die gemeldeten Pixel je Durchgang (höchstens Breite × Höhe je Durchgang, höchstens
  `MAX_SCANS` Durchgänge) und prüft die Frist; bei Überschreitung `reader.abort()` → M-7 bzw. M-21. Das Ergebnis muss
  genau die Maße der Vorprüfung haben (sonst M-7). Jede Ausnahme → M-7, `OutOfMemoryError` → M-21. Die EXIF-Drehung
  wird nie angewandt (sie erreicht den Leser gar nicht).
- **D-22: Graustufen und Vergrößerung (A-6, AK-13, D-6).** Je Pixel aus `getRGB` (sRGB, 8 Bit): Helligkeit
  `(299 R + 587 G + 114 B + 500) / 1000`, mit Alpha a auf Weiß gemischt: `(Y · a + 255 · (255 − a) + 127) / 255`.
  Ganzzahlig, damit wiederholbar. Danach eine feste Vergrößerung um den Faktor `f` (1, 2 oder 3; Wert aus der Messung in
  T-5) mit eigener bilinearer Interpolation in Ganzzahlen, nur wenn Breite × Höhe × f² ≤ `MAX_PIXEL`, sonst der größte
  passende Faktor ≥ 1 (G-118). Ob dunkle Bilder invertiert werden, entscheidet T-5 mit Messung (Regel fest, ohne
  Eingabe). Die Auflösung an Tesseract ist eine Konstante (`AUFLOESUNG_DPI`, aus T-5), nie aus Metadaten (AK-23).
  Farbinformation geht verloren (G-117).
- **D-23: Anbindung der Texterkennung (A-3, A-7, A-9, AK-16, AK-30 bis AK-34, AK-53, AK-56, AK-59).**
  - **Schnittstelle** `de.skillshield.io.Texterkennung` (öffentlich, im Paket `io`):
    `Ergebnis erkennen(byte[] grau, int breite, int hoehe, long fristNanos) throws DateiAbgelehnt` mit dem
    geschachtelten Record `Ergebnis(String text, int[] wortSicherheit, int[] wortZeile)`; `toString` nur Zahlen. Die
    Umsetzung darf nur M-21, M-24, M-25, M-27 werfen. Einzige Produktumsetzung: `bild/TesseractAnbindung`, erreichbar
    über `Dateien.standardTexterkennung()`. Tests geben eigene Umsetzungen (Klasse `FesteTexterkennung` im io-Test-JAR:
    feste Ausgabe, verlangsamt, „fehlt“, „Modell fehlt“, „defekt“). Kein Schalter, keine Einstellung, keine Datei wählt
    die Umsetzung (A-9).
  - **Laden bei Bedarf (AK-33):** `Dateien.standardTexterkennung()` liefert ein kleines Objekt ohne Bezug zu
    Bibliotheksklassen; erst `erkennen` greift auf eine geschachtelte Halteklasse in `TesseractAnbindung` zu, die die
    Bibliothek lädt. Kein Programmstart, kein anderes Format berührt Bibliotheksklassen (Nachweis T-12 mit
    `-verbose:class` in der zweiten JVM).
  - **Fester Ort (D-14, AK-34, F-5, F-11):** Konstanten im Code (Vorschlag: `C:\Program Files\Tesseract-OCR\` für die
    Programmbibliothek und `…\tessdata\` für `deu.traineddata` und `eng.traineddata`; Entscheidung des Nutzers). Kein
    `System.getenv`, kein `System.getProperty`, keine Einstellung, kein Teil des Bild- oder Dateinamens fließt in den Ort
    (Wächter). Tesseract bekommt den Modellordner ausdrücklich als Argument, damit `TESSDATA_PREFIX` nicht wirkt (V-7).
    Für Tests [L] hat die Klasse einen **paketinternen** Konstruktor mit einem Wurzelordner (nur `@TempDir`/`target`).
  - **Prüfreihenfolge der Verfügbarkeit:** (1) Ordner und Programmbibliothek vorhanden und normale Datei → sonst M-24;
    (2) `deu.traineddata` und `eng.traineddata` vorhanden, normale Datei, Größe > 0 (nur Dateiattribute, nie Inhalt;
    AK-53) → sonst M-25 mit `deu`, `eng` oder beiden; (3) Laden der Programmbibliothek (Fehler jeder Art:
    `UnsatisfiedLinkError`, `LinkageError`, Ausnahme der Bibliothek) → M-24; (4) Initialisieren mit `deu+eng` → bei
    Fehler einzeln `deu` und `eng` versuchen, um das Modell zu nennen → M-25; nie mit einer Sprache weiter (D-7). Ein
    Fehlschlag wird **nicht** gemerkt: Das nächste Bild versucht es erneut, ein Neustart ist nicht nötig (AK-31; falls
    T-2 zeigt, dass ein fehlgeschlagenes Laden den Prozess belastet, steht der Neustart im Wegsatz von M-24).
  - **Aufruf:** je Bild eine neue Tesseract-Instanz (wiederholbar, kein Zustand), Initialisierung mit festen
    Einstellungen (Seitenaufteilung, Wörterbücher, Engine-Art: aus T-5), `SetSourceResolution(AUFLOESUNG_DPI)`,
    `SetImage` mit den Grauwert-Bytes (1 Byte je Pixel, Zeilenlänge = Breite), Frist an die native Erkennung, soweit die
    Schnittstelle sie anbietet (V-5), Text über `GetUTF8Text`, je Wort Sicherheit und Zeile über die TSV-Ausgabe
    (`TsvLeser`, rein, ohne Bibliothek, linear, kein regulärer Ausdruck); alle nativen Puffer werden im `finally`
    freigegeben, die Instanz beendet. **Nie** aufgerufen: Laden eines Bildes über Pfad oder Adresse (`ProcessPages`,
    `SetInputName`, `pixRead*`), Ausgabedateien (`SetOutputName`, Renderer), die bequeme Klasse `Tesseract` von Tess4J
    und deren Lader (`LoadLibs`), die Dateien entpackt (V-2). Diagnose-Ausgabe wird über die Einstellung `debug_file`
    auf die Null-Ausgabe gelenkt, falls T-2 das als wirksam misst (V-6).
  - **Drei Wege, Entscheidung nach Messung in T-2 (F-9):** **Weg A** Tess4J + JNA (Tess4J liefert nur die
    Schnittstellen-Deklarationen, sein Lader wird nicht benutzt). **Weg B** nur JNA mit eigener kleiner Deklaration der
    rund 15 C-Funktionen von Tesseract (Tess4J ausgeschlossen). **Weg C** ohne Bibliothek über die Java-eigene
    Schnittstelle für Fremdfunktionen (FFM), die erst ab Java 22 fertig ist; braucht vorher den Wechsel auf Java 25
    (eigener Schritt, Enforcer `[21,22)`, Startweg, Paket). Regel: A, wenn T-2 belegt, dass Tess4J-Schnittstellen ohne
    seinen Lader und ohne Entpacken nutzbar sind; sonst B; erfüllt auch JNA AK-54 nicht (es entpackt seine eigene
    native Datei, V-3, und das lässt sich nicht verhindern), **Halt und Frage an den Nutzer** (C oder Abweichung). Nur
    `TesseractAnbindung.java`, die Abhängigkeiten im Bauplan und die Wächter-Namenliste hängen vom Weg ab.
  - **JNA ohne Entpacken (nur Weg A und B, V-3):** Bevor die erste JNA-Klasse geladen wird, setzt die Halteklasse genau
    die festen JNA-Eigenschaften, die das Entpacken verbieten und die eigene native Datei von JNA aus dem festen Ort
    laden (Schlüssel und Werte als Konstanten, Wächter; die genauen Schlüssel misst T-2). Dazu muss die IT die native
    Datei von JNA (`jnidispatch.dll`, aus dem freigegebenen JNA-Paket, Prüfsumme in der IT-Anleitung) in den festen Ort
    legen (F-11). Das ist eine Abweichung vom PDF-Grundsatz „keine Systemeigenschaft wird gesetzt“ (Kap. 18, A-6).
- **D-24: Zeit, Faden, hängende Erkennung (A-4, AK-37, G-77).** `BildDatei` wie `PdfDatei`: eigener Daemon-Faden,
  Warten bis Frist (60 s ab Beginn) plus 2 s, `Frist.Abgelaufen` ungeprüft (eigene paketinterne `Frist` in `bild`, 30
  Zeilen, gleiche Form wie in `pdf`), im Faden wird jedes `Throwable` gefangen und vorab angelegte Ablehnungen geworfen
  (PDF S-5). Die Frist wird geprüft: im Block-/Abschnittsgang, beim Entpacken je 64 KiB, im Pixelzähler, je Zeile der
  Graustufen, vor und nach der nativen Erkennung und, falls möglich, in ihr (V-5). **Abweichung zu PDF G-75:** Es darf
  **ein** hängender Erkennungsfaden leben, ohne dass das nächste Bild blockiert wird (AK-37: „zweites Bild nach M-21
  wird verarbeitet“); erst wenn zwei hängen, wird jedes weitere Bild sofort mit M-21 abgelehnt (`MAX_HAENGENDE = 1`,
  G-116). Das verspätete Ergebnis eines hängenden Fadens wird verworfen (die Fassade wartet nicht mehr; die `Sitzung`
  ignoriert Rückrufe fremder Aufträge, vorhandenes Verhalten).
- **D-25: Text, Bereinigung, Zählen, Einordnung (D-9, D-10, AK-19 bis AK-28).**
  - `BildBereinigung` (rein, zeichenweise, linear): PDF D-4 (1) bis (5), **ohne** Kürzen am Anfang und Ende; U+000C
    wird als Steuerzeichen entfernt. Zählt aufgelöste und entfernte Zeichen. Eigene Klasse statt Änderung der
    PDF-Klasse, damit die PDF-Ausgaben byte-gleich bleiben (AK-68); die Regeln sind in Javadoc und Tests gegenseitig
    verwiesen.
  - Zeilen mit Bindestrich: Zeilen, die **vor** der Bereinigung auf `-`, U+2010, U+2011 oder U+00AD nach Buchstabe oder
    Ziffer enden (wie PDF D-20). Zeilen: nicht leere Zeilen des bereinigten Textes. Wörter: Einträge der Wortebene aus
    der TSV-Ausgabe mit Sicherheit ≥ 0. Unsicher: Sicherheit < `SICHER_AB = 60` (bei Kommazahlen der Wert vor der
    Rundung; 59,9 ist unsicher). Zeilen mit unsicheren Wörtern: verschiedene Zeilenkennungen (Block, Absatz, Zeile) mit
    mindestens einem unsicheren Wort.
  - Reihenfolge der Einordnung: bereinigte Länge über 1 000 000 → M-5; nur Leerraum → M-3; mindestens 10 Wörter und
    unsicher × 2 > Wörter → M-26 (Zahl unsicher und gesamt in der Ablehnung). Kein Wort wird verändert oder entfernt.
- **D-26: Meldungen (D-16, AK-60).** `Ablehnung` bekommt am Ende `BILDMASSE` (M-23), `TEXTERKENNUNG_FEHLT` (M-24),
  `SPRACHMODELL_FEHLT` (M-25), `NICHT_SICHER_LESBAR` (M-26), `TEXTERKENNUNG_FEHLER` (M-27). `DateiAbgelehnt` bekommt
  ein zweites Zahlfeld `gesamt()` (neuer Konstruktor, alte bleiben; Vorgabe 0). M-25: `zahl` 1 = `deu`, 2 = `eng`, 3 =
  beide (Javadoc). M-26: `zahl` = unsichere Wörter, `gesamt` = Wörter; `Texte` rechnet den Anteil. Bild-Fassungen über
  `Texte.ablehnung(DateiAbgelehnt, Dateiformat quelle)`: **M-4** („Die Bilddatei ist zu groß (höchstens 10 MiB)…“),
  **M-7** (Stufe-1-Text plus Weg „das Bild neu als PNG speichern“), **M-16** (plus „Bei Bildern wird als Textdatei
  (.txt) gespeichert.“), **M-3** (bei Bildern „im Bild wurde kein Text erkannt“). Geändert für alle: M-1 (Endungsliste
  um `.png, .jpg, .jpeg`), M-19 (nur Wegsatz: Seite als PNG-Bild speichern und diese Datei öffnen), M-22 („Eine
  PDF-Datei oder ein Bild kann nicht zurückübersetzt werden …“). Wortlaut im Einzelnen: engineer; Stichworte:
  Anforderung „Meldungen“. Nie ein Text der Bibliothek, nie ein Pfad.
- **D-27: Ausgabe und Rückübersetzung (D-1, D-2, AK-42 bis AK-50).** `Dateiformat` bekommt `PNG` (Endung `png`) und
  `JPEG` (Endungen `jpg` und `jpeg`; `endung()` liefert `jpg`), `istBild()`, `ausgabe()` → `TXT`. `Dateien.pseudonymisiert`
  gibt für Bilder genau Bereich 3 in UTF-8 ohne Kennung aus (wie PDF). `zurueckuebersetzt` lehnt ein Bild mit M-22 ab
  (zweite Sicherung); die `Sitzung` lehnt es schon vor dem Auftrag ab. Der Vorschlag ist `pseudonymisiert.txt`.
- **D-28: Oberfläche (D-11, AK-46, AK-63 bis AK-67).** Neue `Rueckfrage.TEXTERKENNUNG` mit dem festen Text aus D-11,
  gestellt mit `bestaetigt` (Vorgabe „Abbrechen“, Esc), **als erste** Rückfrage in `dateiSpeichernAnfordern`, wenn die
  geladene Datei ein Bild ist, unabhängig vom Bericht; nicht abschaltbar. Status beim Laden eines Bildes
  `Texte.TEXTERKENNUNG_LAEUFT` („Texterkennung läuft …“). Statuszeile nach dem Laden „Datei geladen: Bild (PNG),
  1920 × 1080 Pixel, 143 Wörter“. Bericht nach AK-7. Dateiauswahl um `png`, `jpg`, `jpeg`. Keine neue Funktion, kein
  neues Kürzel, keine Vorschau, keine Zwischenablage.
- **D-29: Prüfbilder (D-18, AK-76 bis AK-78, A-10).** Zwei Baukästen im io-Testbaum:
  `BildBaukasten` baut PNG (Blöcke mit CRC-32, `Deflater` im Testcode) und JPEG (Abschnitte; Entropiedaten eines
  einfarbigen Baseline-Bildes mit den Standard-Huffman-Tabellen aus ITU-T T.81 Anhang K) **ohne** `javax.imageio`; alle
  beschädigten und böswilligen Dateien entstehen daraus durch genau einen Eingriff. `PruefbildMaler` zeichnet bekannten
  Text mit Java 2D (headless, logische Schriften „Dialog“ und „Monospaced“, Graustufen-Kantenglättung) und schreibt
  PNG/JPEG mit dem JDK-Schreiber ohne Metadaten außer den Pflichtfeldern. Weil gezeichnete Bilder von Schrift und
  Betriebssystem abhängen, siegelt der Prüfstand die **Soll-Texte, Parameter und Marken**, nicht die gezeichneten
  Bytes; die Prüfsumme der gezeichneten Bytes steht nur im Bericht zusammen mit Schrift, Betriebssystem und JDK.
- **D-30: Tests mit echtem Tesseract [T].** Sie prüfen per `Assumptions` die Verfügbarkeit am festen Ort und zählen
  sonst als „übersprungen“. Mit der Test-Systemeigenschaft `skillshield.texterkennung.pflicht=true` (nur im Testcode
  gelesen) wird Fehlen zum Fehlschlag; qa benutzt sie auf dem freigegebenen Prüfrechner, damit nichts still übersprungen
  wird. [T]-Tests lesen nur den festen Ort, schreiben nur in `@TempDir`/`target`.
- **D-31: Lizenztexte und native Dateien im Paket.** Lizenz- und NOTICE-Texte der aufgenommenen JARs unter
  `META-INF/lizenzen/<name>/…` (Muster PDF D-25, `JarLizenzenIT` byte-gleich). Der Shade-Filter des vorhandenen Plugins
  schließt aus der startbaren JAR alle nativen Dateien und Sprachmodelle aus, die Tess4J oder JNA mitbringen (V-2,
  V-3; Pfade misst T-2), damit das Programm keine native Datei mitliefert und nichts entpacken kann. Der
  Auslieferungsordner behält zehn Dateien.

## 4. Antworten auf die Fragen an den architect (A-1 bis A-11)

- **A-1 Stand PDF:** abgeschlossen (`1eb3e97`). Gemeinsam genutzt werden Muster und Fassade, keine PDF-Klasse:
  Bereinigung und Frist sind eigene paketinterne Klassen in `bild` (D-24, D-25), damit PDF byte-gleich bleibt.
- **A-2 Dekodieren:** JDK-Leser, ausdrücklich ausgewählt (D-21), nur Kernbytes (D-20); Maße vor dem Dekodieren aus der
  Vorprüfung, Pixelzähler im Update-Listener, strenges Dekodieren über Prüfsummen und Soll-Länge in der Vorprüfung
  (der JDK-PNG-Leser prüft CRC vermutlich nicht, V-11) und Warnung = M-7. Fremde Leser: ausgeschlossen im Bauplan
  **und** nie ausgewählt; ein Test listet die angemeldeten Leser in der zweiten JVM (T-12).
- **A-3 Absturz des nativen Teils:** Eine Entkopplung ohne Kindprozess gibt es in Java nicht; ein Kindprozess ist durch
  die Wächter ausgeschlossen. **G-113 (Anforderung G-85) bleibt**, die Anleitung nennt den Weg; AK-40 [T] misst die
  Häufigkeit an 200 verfälschten Dateien in der zweiten JVM. Die Kernbytes-Regel senkt das Risiko: Tesseract bekommt nur
  geprüfte Grauwerte, nie ein Dateiformat (Leptonicas Bildleser werden nie aufgerufen). Grenze vom Nutzer anzunehmen
  (F-16).
- **A-4 Zeit und Speicher:** D-24. Speicher: Ein 25-MP-Bild mit 16 Bit RGBA belegt im JDK rund 200 MB, als Grauwerte
  25 MB, bei Faktor f entsprechend mehr; Tesseract belegt nativen Speicher außerhalb des Heaps (V-12). T-3 misst das
  Dekodieren, T-5 die Erkennung. Voraussetzung bleibt mindestens 1 GiB Heap (PDF G-90). Reicht das nicht, wird nach
  Messung `MAX_PIXEL` gesenkt, nicht der Heap erhöht (F-13).
- **A-5 IT-Anleitung:** `docs/betrieb/texterkennung-it-anleitung.md`, nicht in der Auslieferung für Anwender (zehn
  Dateien bleiben).
- **A-6 Einstellungen:** Messung in T-5 an den Prüfbildern, je Einstellung AK-18, AK-26, AK-69, AK-71: Seitenaufteilung
  (automatisch, ein Block, eine Spalte mit verschiedenen Größen, Text verstreut), Vergrößerung (1, 2, 3), Invertieren
  dunkler Bilder (nie, nach mittlerer Helligkeit, Vorgabe der Engine), Wörterbücher an/aus, Auflösungsangabe. Bei
  Gleichstand gewinnt die Einstellung **ohne Wörterbuch** (Strukturerhaltung: es „verbessert“ keine Servernamen) und dann
  die einfachere. Gewählt wird einmal, fest im Code, mit Messwerten im Bericht.
- **A-7 Spuren und Protokoll:** V-2, V-3, V-6, V-10. T-2 misst in der zweiten JVM mit umgelenktem `user.home`,
  `java.io.tmpdir`, `TEMP`, `TMP`, `USERPROFILE`, `LOCALAPPDATA`, `APPDATA` (Erweiterung von `ZweiteJvm`, falls nötig;
  keine Lockerung) und Auffangen der Ströme auf Prozessebene. Abschalten nur über Einstellungen im Code (D-23), nie über
  Umgebungsvariablen. Ist AK-54 nicht erfüllbar: Halt (D-23 Weg-Regel).
- **A-8 Wiederholbarkeit:** neue Instanz je Bild, feste Einstellungen, ganzzahlige Graustufen. Ob mehrere Kerne den Text
  ändern (V-8), misst T-5 (zwei Läufe, zwei JVMs); sonst G-114 mit Zahl.
- **A-9 Tests ohne Tesseract:** Schnittstelle `Texterkennung` (D-23); „fehlt“ und „nicht ladbar“ über den
  paketinternen Konstruktor mit Wurzel in `@TempDir` (fehlende Datei, Datei mit Unsinn statt Programmbibliothek, leere
  Modelldatei). Die echte Installation wird nie verändert.
- **A-10 Prüfbilder:** D-29.
- **A-11 Versionsstand:** Kap. 12; nichts davon ist ohne Netz belegbar, alles „zu klären in T-2“.

## 5. Antworten an security (architektonischer Teil, S-1 bis S-7)

- **S-1 Native Angriffsfläche:** Bilddekoder: nur JDK (PNG in Java; JPEG nativ im JDK), nur auf Kernbytes nach strenger
  Vorprüfung. Tesseract/Leptonica bekommen nur rohe Grauwerte (keine Dateiformate). Sprachmodelle sind ein Eingabeweg in
  nativen Code: Schutz durch festen Ort mit Schreibrecht nur für die IT; Prüfsumme nur nach F-6. JNA lädt nur über
  absoluten Pfad; ob Abhängigkeiten der Programmbibliothek aus deren Ordner geladen werden (V-4), misst T-2; sonst lädt
  die Anbindung die abhängigen Dateien vorher einzeln mit absolutem Pfad in fester Reihenfolge.
- **S-2 Ladeort:** D-23; Wächter gegen `getenv`/`getProperty` im Paket `bild`; zweite JVM mit gesetzten
  Umgebungsvariablen und Eigenschaften (T-12, AK-34).
- **S-3 Spuren und Ausgabe:** D-23, D-31, T-2, T-12. Fehlertexte der Bibliothek erreichen nie eine Meldung (nur
  Aufzählungswerte). Schreibzugriffe nativer Teile außerhalb der umgelenkten Ordner kann ein Test nicht sehen; security
  prüft sie mit einem Werkzeug des Betriebssystems, sonst „nicht geprüft“ (Kap. 17).
- **S-4 „Was ausgegeben wird, wird geprüft“:** Text gelangt nur über `Texterkennung.Ergebnis.text` und
  `BildBereinigung` in den Text; die Versionskennung von Tesseract wird nirgends ausgegeben (nur im Prüfbericht von T-2).
  Gegenprobe: Lecktest mit mindestens 30 Stellen (Kap. 10).
- **S-5 Speicher und Zeit:** D-20, D-21, D-24, Kap. 8.
- **S-6 Arbeitsspeicher:** Dateibytes und Kernbytes werden nach dem Lesen mit 0 überschrieben, die Grauwerte nach der
  Erkennung ebenso; das `BufferedImage` lebt nur im Faden; native Puffer werden im `finally` freigegeben. Ausnahme: ein
  hängender Faden hält seine Grauwerte bis zum Ende (G-116).
- **S-7 Vertrauen:** Die Rückfrage hängt nur am Format der geladenen Datei, nicht am Bericht; es gibt genau einen
  Speicherweg (`dateiSpeichernAnfordern`); Test für jeden Pfad dorthin (T-11).

## 6. Module, Pakete, Klassen

`skillshield-core`, `skillshield-vault`: keine Änderung.

### 6.1 `skillshield-io`, Paket `de.skillshield.io` (geändert)

```java
public enum Dateiformat { TXT, MD, LOG, CSV, DOCX, XLSX, PDF, PNG, JPEG;   // JPEG: Endungen "jpg" und "jpeg"
    public boolean istBild();                                             // PNG, JPEG
    public Dateiformat ausgabe(); }                                       // PDF, PNG, JPEG -> TXT
public enum Ablehnung { /* M-1 .. M-22 unverändert */, BILDMASSE, TEXTERKENNUNG_FEHLT, SPRACHMODELL_FEHLT,
    NICHT_SICHER_LESBAR, TEXTERKENNUNG_FEHLER }                           // M-23 .. M-27
public final class DateiAbgelehnt { /* wie bisher */ public DateiAbgelehnt(Ablehnung g, int zahl, int gesamt);
    public int gesamt(); }                                                // nur M-26; sonst 0
public interface Texterkennung {                                          // D-23
    Ergebnis erkennen(byte[] grau, int breite, int hoehe, long fristNanos) throws DateiAbgelehnt;
    record Ergebnis(String text, int[] wortSicherheit, int[] wortZeile) { } }   // toString nur Zahlen
public record Dateibericht(/* wie bisher */, Optional<Pdf> pdf, Optional<Bild> bild) {   // alte Konstruktoren bleiben
    public record Bild(int breite, int hoehe, int zeilen, int woerter, int unsichereWoerter,
            int zeilenMitUnsicheren, int zeilenMitTrennstrich, int aufgeloesteZeichen, int entfernteZeichen) { } }
// GeladeneDatei: static GeladeneDatei bild(Dateiformat f, String text, Dateibericht.Bild b)  // Einheit, UTF8
// Dateien: MAX_BILDDATEI = 10_485_760; laden(q) = laden(q, standardTexterkennung());
//   public static GeladeneDatei laden(Dateiquelle q, Texterkennung t);  public static Texterkennung standardTexterkennung();
//   pseudonymisiert: Bild -> UTF-8 von bereich3; zurueckuebersetzt: Bild -> M-22
```

### 6.2 Paket `de.skillshield.io.bild` (neu, alles paketintern außer der Fassade)

```java
public final class BildDatei {                         // Fassade: Faden, Frist, Reihenfolge Kap. 8.2, G-116
    public static final int MIN_KANTE = 20, MAX_KANTE = 10_000, MAX_PIXEL = 25_000_000, MAX_DAUER_SEKUNDEN = 60;
    public record Ergebnis(String text, Dateibericht.Bild bericht) { }   // toString nur Zahlen
    public static Ergebnis lesen(byte[] bytes, Dateiformat f, Texterkennung t) throws DateiAbgelehnt;
    static Ergebnis lesen(byte[] bytes, Dateiformat f, Texterkennung t, Frist frist) throws DateiAbgelehnt; }
final class Frist { /* wie pdf.Frist: ab(nanos), pruefen(), restNanos(), Abgelaufen */ }
record Kernbild(Dateiformat format, int breite, int hoehe, byte[] kernbytes) { }
final class PngPruefung  { static final int MAX_BLOECKE = 100_000, MAX_NEBENBLOCK = 16_777_216;
    static Kernbild pruefen(byte[] b, Frist f) throws DateiAbgelehnt; }        // einzige Datei mit CRC32
final class PngEntpacker { static void zaehlen(byte[] a, int[][] teile, long soll, Frist f) throws DateiAbgelehnt; }
                                                                              // einzige Datei mit Inflater (zlib)
final class JpegPruefung { static final int MAX_SCANS = 64, MAX_ABSCHNITTE = 10_000;
    static Kernbild pruefen(byte[] b, Frist f) throws DateiAbgelehnt; }
final class BildDekodierer { static BufferedImage dekodieren(Kernbild k, Frist f) throws DateiAbgelehnt; }
                                                                              // einzige Datei mit javax.imageio
final class Graustufen { record Graubild(byte[] grau, int breite, int hoehe) { }
    static Graubild aus(BufferedImage b, int faktor, Frist f); static int faktor(int breite, int hoehe); }
final class TsvLeser { record Woerter(int[] sicherheit, int[] zeile) { } static Woerter lesen(String tsv); }
final class TesseractAnbindung implements Texterkennung {   // einzige Datei mit Bibliotheksnamen, <= 400 Zeilen
    TesseractAnbindung(); TesseractAnbindung(Path wurzelFuerTests); }
final class BildBereinigung { record Ergebnis(String text, int aufgeloest, int entfernt) { }
    static Ergebnis bereinigen(String roh); static int laenge(int codepoint); static int zeilenMitTrennstrich(String roh); }
final class BildEinordnung { static Ergebnis einordnen(Texterkennung.Ergebnis roh, Kernbild k) throws DateiAbgelehnt; }
```

Javadoc jeder Klasse nennt D-n und G-n (AK-83). Kein regulärer Ausdruck, kein `split` (Wächter).

### 6.3 `skillshield-ui`

- `logik/Texte`: `formatName(PNG)` „Bild (PNG)“, `formatName(JPEG)` „Bild (JPEG)“; `dateiGeladen` mit Maßen und Wörtern;
  `dateibericht` mit den Bild-Zeilen und festen Sätzen aus AK-7 (und „Sprachen: deu, eng“); `ERLAUBTE_ENDUNGEN` mit
  `.png, .jpg, .jpeg`; Fälle M-23 bis M-27; Bild-Fassungen nach D-26; M-19-Wegsatz, M-22; `TEXTERKENNUNG_LAEUFT`;
  `HINWEIS_DATEIEN` um die Aussagen aus AK-64.
- `logik/Rueckfrage`: `TEXTERKENNUNG` (D-11).
- `logik/Sitzung`: zusätzlicher Konstruktor mit `Texterkennung` (der bisherige nimmt `Dateien.standardTexterkennung()`);
  Status beim Laden; Rückfrage zuerst; M-22 für Bilder vor dem Auftrag. Höchstens rund 40 Zeilen Änderung (R-12).
- `logik/DateiAuftrag`: `laden(Dateiquelle, Texterkennung)`.
- `swing/DateiAuswahl`: `ENDUNGEN` um `png`, `jpg`, `jpeg`.

### 6.4 `skillshield-app` und Build

- Kein Produktcode. Pom-Änderungen Kap. 12; Shade-Filter und Lizenzkopien D-31; Tests Kap. 9, 10.

## 7. Wiederverwendung

`AnwenderdateiLesestelle`, `AnwenderdateiSchreibstelle`, `Dateiquelle`, `Dateiname`, `DateiAbgelehnt`,
`Textdatei.kodieren` (UTF-8), `GeladeneDatei` (Einheit), `Dateien`-Fassade, der ganze Dateimodus der `Sitzung`,
`DateiAuftrag`, `DateiStarter`, `Dialoge`, `Leerraum`, `Sitzung.MAX_ZEICHEN`, `Texte.ablehnung(…, quelle)`,
`Dateiformat.ausgabe()`. Muster (nicht Klassen): `PdfDatei` (Faden, Frist, vorab angelegte Ablehnungen), `PdfBereinigung`
(Regeln D-4), `PdfEntpacker` (Zähler). In Tests: `ZweiteJvm`, `DateiProbe`, `SpurenfreiheitIT`, `NetzHaken`,
`JarLizenzenIT`, `DateiAusgabeSiegelTest`, `MeldungenSiegelTest`, `PositivKorporaStandSiegelTest`, `ReferenzTicketStand`
(Pflichtliste), Korpora des Kerns, `DateiTestHilfe`, io-Test-JAR.

## 8. Sicherheitskonzept

### 8.1 Feste Grenzen (Konstanten; je ein Test an der Grenze und an Grenze + 1)

| Konstante | Wert | Ort | Meldung |
|---|---|---|---|
| `MAX_BILDDATEI` | 10 485 760 Byte | `Dateien` | M-4 (vor dem Öffnen; Lesestelle) |
| `MIN_KANTE`, `MAX_KANTE` | 20 bzw. 10 000 Pixel je Breite und Höhe | `BildDatei` | M-23 (vor dem Dekodieren) |
| `MAX_PIXEL` | 25 000 000 | `BildDatei` | M-23 (vor dem Dekodieren); auch Obergrenze nach Vergrößerung |
| `MAX_ZEICHEN` | 1 000 000 bereinigte Zeichen | `Dateien` (= `Sitzung.MAX_ZEICHEN`) | M-5 |
| `MAX_DAUER_SEKUNDEN` | 60 (plus 2 s Nachlauf) | `BildDatei` | M-21 |
| `MAX_HAENGENDE` | 1 hängender Erkennungsfaden | `BildDatei` | M-21 ab dem zweiten (G-116) |
| `MAX_BLOECKE` | 100 000 PNG-Blöcke | `PngPruefung` | M-7 |
| `MAX_NEBENBLOCK` | 16 777 216 Byte entpackt je `iCCP`/`zTXt`/`iTXt` | `PngPruefung` | M-7 |
| Soll-Länge `IDAT` | aus Maßen, Farbtyp, Bittiefe, Verschränkung; Abbruch bei Soll + 1 | `PngEntpacker` | M-7 |
| `MAX_SCANS` | 64 `SOS` je JPEG; ebenso Durchgänge im Pixelzähler | `JpegPruefung` | M-7 |
| `MAX_ABSCHNITTE` | 10 000 JPEG-Abschnitte | `JpegPruefung` | M-7 |
| `SICHER_AB` | 60 | `BildEinordnung` | – (Zählung) |
| Anteil unsicher | mehr als 50 % bei mindestens 10 Wörtern | `BildEinordnung` | M-26 |
| Faktor `f`, `AUFLOESUNG_DPI` | aus T-5 | `Graustufen`, `TesseractAnbindung` | – |
| Mindest-Heap | 1 GiB (Voraussetzung wie PDF G-90) | Anleitung | – |

### 8.2 Feste Prüfreihenfolge (der erste Fehler gewinnt)

(1) Endung M-1 (ohne Dateizugriff). (2) Lesestelle: M-2, M-4 vor dem Öffnen, begrenztes Lesen. (3) 0 Byte M-3.
(4) Kennung passend zur Endung M-7 (`.png` verlangt die PNG-Kennung, `.jpg`/`.jpeg` `FF D8 FF`). (5) Vorprüfung:
Kopfblock bzw. `SOF` lesbar M-7; Maße 0 M-7; Maße oder Pixelzahl außerhalb der Grenzen **M-23**; Variante M-7; Gang über
alle Blöcke bzw. Abschnitte (Prüfsumme, Reihenfolge, Anzahl, Längen, unbekannte kritische Blöcke, Scans, `EOI`) M-7;
Entpacken mit Zähler M-7. (6) Verfügbarkeit: Programmbibliothek M-24, Modelle M-25. (7) Dekodieren: Warnung,
Ausnahme, falsche Maße M-7; Pixelzähler M-7. (8) Graustufen und Vergrößerung. (9) Erkennung: Laden M-24,
Initialisieren M-25, Fehler M-27. (10) Bereinigen, dann M-5, M-3, M-26. Jederzeit: Frist M-21, `OutOfMemoryError`
M-21; jedes andere `Throwable` in (4) bis (8) M-7, in (9) M-27. Begründung für (6) vor (7): Ohne Tesseract erfährt der
Anwender es sofort, ohne dass ein großes Bild erst dekodiert wird; Formatfehler aus (5) gehen trotzdem vor.

### 8.3 Bedrohungen, Gegenmaßnahmen, Tests

| Bedrohung | Gegenmaßnahme | Test (Prüfstand `BoeseBilder`, Kap. 10) |
|---|---|---|
| Maße im Kopf riesig, Datenteil winzig (PNG 100 000², JPEG 65 535²) | Maße vor jedem Entpacken und Dekodieren (D-20) | `kopf-riesig-png`, `kopf-riesig-jpeg` → M-23 ≤ 5 s, Dekodier-Zähler 0 (AK-8) |
| `IDAT` entpackt viel mehr als die Maße (1 GiB Nullen) | Soll-Länge, Abbruch bei Soll + 1 | `bombe-idat` → M-7 ≤ 10 s, Zähler ≤ Soll + 1 (AK-36) |
| Farbprofil- oder Textblock-Bombe | Zähler je Nebenblock 16 MiB | `bombe-iccp`, `bombe-ztxt` → M-7 |
| Viele kleine Blöcke / Abschnitte | `MAX_BLOECKE`, `MAX_ABSCHNITTE` | `eine-million-bloecke`, `jpeg-100000-marker` → M-7 ≤ 30 s (AK-38) |
| Blocklänge 4 GiB, Abschnitt über das Dateiende | Längenprüfung | `blocklaenge-4gib`, `abschnitt-ueber-ende` → M-7 |
| Fortschrittsstufen-Flut | `MAX_SCANS` | `jpeg-viele-scans` → M-7 |
| Verschränkung bei größter Größe | Grenzen + Frist; Zähler je Durchgang | `adam7-5000x5000` → geladen oder M-21 in ≤ 30 s, kein OOM |
| Widersprüchliche Maße, zwei Kopfblöcke | genau ein `IHDR`/`SOF`; Maße nach Dekodieren = Vorprüfung | `zwei-ihdr`, `masse-widerspruch` → M-7 |
| Palette zu lang / `tRNS` zu lang | Regeln D-20 | `palette-zu-lang`, `trns-zu-lang` → M-7 |
| Falsche Prüfsumme, abgeschnitten, fehlendes Ende | CRC jedes Blocks, Soll-Länge, `IEND`/`EOI` Pflicht | `crc-falsch`, `abgeschnitten-png`, `abgeschnitten-jpeg`, `ohne-iend`, `ohne-eoi`, `idat-zu-kurz` → M-7; Marke der oberen Hälfte nirgends (AK-11) |
| Nicht unterstützte Varianten (CMYK, YCCK, 12 Bit, verlustfrei, arithmetisch, Farbtyp/Bittiefe unzulässig, unbekannter kritischer Block) | Positivliste der Varianten | je eine Datei → M-7 (AK-12) |
| Mischdatei (Text, PDF, ZIP, GIF, JPEG mit `.png`, Byte vor der Kennung) | Kennung an Byte 0 passend zur Endung | `kopf-*` → M-7 (AK-2) |
| Metadaten, Vorschaubild, Kommentar, angehängte Daten, Animation | erreichen die Kernbytes nie (D-20) | Lecktest-Stellen; `nach-iend`, `nach-eoi`, `apng` → geladen, Marke nirgends (AK-14) |
| Verweise in Metadaten (XMP-Adresse, ICC-Adresse, EXIF-Pfad) | nie gelesen, nie aufgelöst | `verweise-metadaten` → keine Verbindung, Quelle byte-gleich (AK-62) |
| Fremder Bildleser im Klassenpfad | Bauplan-Ausschluss + Auswahl nach Anbieterklasse | Klassenpfad-Test (T-2), Leserliste in zweiter JVM (T-12) |
| ImageIO-Zwischenspeicher auf der Platte | nur `MemoryCacheImageInputStream`; Wächter | Spuren in zweiter JVM |
| Hängen oder Langsamkeit der Erkennung | Frist, harte Wartegrenze, `MAX_HAENGENDE` | verlangsamte `FesteTexterkennung` (AK-37) |
| Ausgetauschte Programmbibliothek oder Modelle | fester Ort, Dateirechte (IT), F-6 | AK-34, AK-59 (Prüfer) |
| Absturz im nativen Teil | nur geprüfte Grauwerte; keine Entkopplung möglich | G-113; AK-40 [T] in zweiter JVM |
| Klartext in Meldungen, Strömen, Protokoll, `toString` | nur Aufzählungswerte; Ausgaben abgeschaltet | AK-41, AK-55, AK-57 |
| Netz oder Kindprozess aus nativem Code | Bytes statt Pfad/Adresse; Wächter | Kindprozesse über `ProcessHandle` in zweiter JVM; Verbindungen nativer Teile: Prüfer (Kap. 17) |

### 8.4 Weitere Punkte

- **Laufzeit:** Block-/Abschnittsgang vorwärts ohne Rücksprung, Entpacken begrenzt, Graustufen und Vergrößerung linear
  in den Pixeln, TSV und Bereinigung zeichenweise; kein regulärer Ausdruck (Wächter). Die Erkennung selbst ist durch die
  Frist begrenzt.
- **Original:** nur gelesen; nie als Pfad an eine Bibliothek gegeben.
- **Kein Klartext außerhalb des Arbeitsspeichers:** keine Temp-Datei, kein Zwischenspeicher, keine Protokollzeile.

## 9. Wächter (erweitert, nie gelockert)

- **Neu `BildBibliothekWaechterTest` (app, liest die Quellen aller fünf Module):** Namen der gewählten Bibliothek
  (`net.sourceforge.tess4j`, `com.sun.jna`, `net.sourceforge.lept4j`; bei Weg C `java.lang.foreign`) nur in
  `skillshield-io/…/bild/TesseractAnbindung.java`; in Testquellen nur in einer benannten Liste. `javax.imageio` in
  Hauptquellen nur in `bild/BildDekodierer.java`. `de.skillshield.io.bild` wird in ui und app nicht importiert.
- **Neu `TesseractWaechterTest` (io):** in `TesseractAnbindung.java` verboten: `File`, `Files.read`, `newInputStream`,
  `FileInputStream`, `getResource`, `System.getenv`, `System.getProperty`, `java.net`, `ProcessBuilder`, `Runtime`,
  `System.out`, `System.err`, `printStackTrace`, `ProcessPages`, `ProcessPage`, `SetInputName`, `SetOutputName`,
  `pixRead`, `LoadLibs`, `new Tesseract`, `doOCR`, `ImageIO`; Pflicht: Sprachkonstante genau `"deu+eng"`,
  `SetSourceResolution`, `SetImage` mit Byte-Puffer, Freigabe im `finally`. Erlaubt sind nur die festen
  JNA-Eigenschaften aus D-23 als `System.setProperty` mit Konstanten (Weg A/B). Höchstens 400 Zeilen. Selbsttests.
- **Neu `BildDekodiererWaechterTest` (io):** in `BildDekodierer.java` verboten `ImageIO.read`, `createImageInputStream`,
  `FileCacheImageInputStream`, `File`, `Path`, `scanForPlugins`, `setUseCache`; Pflicht `MemoryCacheImageInputStream`,
  Auswahl nach Anbieterklasse, Warnungs-Listener. In Testquellen: `BildBaukasten*` und die Dateien der bösen Bilder
  importieren `javax.imageio` nicht (AK-78).
- **`DateiWaechterTest` (io), Erweiterung mit Begründung:** Liste der neuen Klassen um die Klassen von `bild` und
  `Texterkennung`; `java.util.zip` zusätzlich genau in `bild/PngPruefung.java` (nur `CRC32`) und
  `bild/PngEntpacker.java` (nur `Inflater`, `DataFormatException`, genau einmal `new Inflater(`). Alle übrigen Regeln
  wortgleich.
- **`LeseStellenTest` (io):** unverändert; die Modellprüfung liest nur Attribute (`Files.isRegularFile`, `Files.size`)
  in `TesseractAnbindung` (falls `LeseStellenTest` dort anschlägt, eine eng benannte Ausnahme für genau diese zwei
  Aufrufe, Begründung im Bericht; kein Lesen von Inhalt).
- **`DateiauswahlWaechterTest` (ui/app):** verbietet zusätzlich `de.skillshield.io.bild` (Erweiterung).
- **`LogikArchitekturTest` (ui):** Positivliste der io-Typen um `Texterkennung` (Erweiterung um genau einen Typ).
- **Unverändert:** `QuelltextWaechterTest` (ui, app), `ArchitekturRegelnTest`, `KernQuellenSiegelTest`, Siegeltests,
  `PomPluginlisteTest`, `PdfBibliothekWaechterTest`, `PdfWaechterTest`, `TestdatenWaechterTest`.

## 10. Prüfstand und Testkonzept

Der Prüfstand entsteht in T-3 und T-4 **vor** jeder Bild-Logik und wird mit SHA-256 eingefroren
(`BildPruefstandSiegelTest`, D-29). **Ein Treffer im Prüfstand ändert das Produkt, nie den Prüfstand.** Spätere Tests
bauen eigene Dateien in ihrer Testklasse. Marken `lecktest-NN@example.org` (Test-Wächter). Alles synthetisch, keine
Angaben eines Rechners, keine echten Bildschirmfotos.

- **`BildBaukasten` (T-3):** PNG (alle Farbtypen und Bittiefen, Palette, Alpha, 16 Bit, Adam7, Nebenblöcke aller Arten,
  APNG, angehängte Bytes) und JPEG (Baseline grau und YCbCr, Abschnitte `APP0`/`APP1` EXIF mit GPS und Vorschaubild,
  XMP, IPTC, `APP2` ICC, `APP14`, `COM`, `SOF`-Varianten, viele Scans, angehängte Bytes) aus Bytes, ohne `javax.imageio`.
  Gültige Varianten, die sich ohne Encoder nicht bauen lassen (progressives JPEG mit Inhalt), schreibt der JDK-Schreiber;
  sie gehören nicht zu den böswilligen Dateien.
- **`BoeseBilder` (T-3, mindestens 40):** je Datei genau ein Sollwert (`M-n` oder `GELADEN`), eine Stufe
  (`LESESTELLE`, `VORPRUEFUNG`, `DEKODIERER`, `EINORDNUNG`, `KEINE`), eine Frist (5, 10 oder 30 s), Nachweis der
  Fehlerstelle. Gruppen: Kopf, Maße und Grenzpaare, Blöcke/Abschnitte, Prüfsummen, Abschneiden, Varianten, Bomben,
  Fluten, Metadaten, angehängte Daten, Animation.
- **`ZufallsBilder` (T-3):** 200 verfälschte gültige Dateien, Startzahl `20261215L` (AK-40).
- **`BildLeckStellen` (T-3 Metadaten, T-4 Pixeltext; zusammen mindestens 30, AK-61):** alle Stellen aus AK-61
  (EXIF-Felder einzeln, Vorschaubild mit Pixel-Marke, `COM`, IPTC, XMP, ICC-Name, `tEXt`/`zTXt`/`iTXt`, `eXIf`, `tIME`,
  `iCCP`-Name, `sPLT`, nach `IEND`, nach `EOI`, zweites Einzelbild, Datei- und Ordnername, Zielname, Pixeltext in zwei
  Größen, hell auf dunkel, auf Muster) mit Sollwert „nicht übernommen“, „ersetzt oder nicht gelesen“ oder „abgelehnt“.
- **`PruefbildMaler` und Korpora (T-4):** `BildPositivKorpus` (≥ 40 Bilder, ≥ 150 Marken, ≥ 10 je heute erkanntem Typ,
  in Fließtext, Tabelle, Konsole; Fassungen sauber, dunkel, klein, JPEG 75), `BildFehlalarmKorpus` (≥ 40 Bilder,
  ≥ 3 000 Wörter, Inhalte aus AK-69 und Übersicht Abschnitt 6), `BilderOhneText` (20), `ReferenzTicketBild` (A, B, C),
  `UmlautBilder` (10 Zeilen deutsch, 10 englisch), `TabellenBild` (20 Zeilen). T-4 prüft die Soll-Texte selbst mit dem
  Scanner: Fehlalarmkorpus 0 Funde, jede Marke im Positivkorpus vollständig gefunden (der Prüfstand ist richtig).
- **`BildKorpusSaetze` (T-4, [L]):** Referenz-Ticket und alle Positiv- und Negativkorpora als feste Ausgabe der
  Erkennung, dazu Fassungen mit Ligaturen, geschützten Leerzeichen, weichen Trennstrichen (AK-20, AK-29).
- **`FesteTexterkennung` (T-8, io-Test-JAR):** feste Ausgabe mit Sicherheiten, verlangsamt (mit Riegel), fehlt (M-24),
  Modell fehlt (M-25), defekt (M-27), Ergebnis nach der Meldung (AK-37).
- **Vergleich alt gegen neu (T-1):** vorhandene Siegel plus `MeldungenSiegelPdfTest` (M-19 bis M-22 samt PDF-Fassungen
  von M-4, M-7, M-10, M-16; Wegsatz von M-19 und Quellenangabe von M-22 als Platzhalter) und die Prüfung, dass
  `DateiAusgabeSiegelTest` alle sieben Formate deckt (sonst Gruppe PDF ergänzen).
- **Gütemessung (T-5, [T]):** Zeichenfehlerrate (Levenshtein je Zeile gegen den Soll-Text), Wiederfinden je Fassung und
  Typ mit Ursache, Fehlalarme je 1 000 Wörter mit Ursache, Zeit und Speicher. Wiederholt in T-13 mit dem Produktcode.
- **Alle Tests** schreiben nur in `@TempDir` oder `target`; [T]-Tests lesen zusätzlich nur den festen Ort.

## 11. Bestandstests, die sich zwangsläufig ändern

Kein Test entfällt, keiner wird schwächer; die alte Absicht bleibt (ein anderes nicht unterstütztes Format, meist `.gif`
oder `.bmp`, übernimmt die Rolle von `.png`).

1. `AblehnungTest` (io, T-6): Namensliste 22 → 27; Zeile 91 M-1 mit `a.gif` statt `a.png`.
2. `DateiformatTest` (io, T-10): `a.png`, `a.jpg` aus `ABGELEHNT` in die angenommenen Endungen (dazu `a.jpeg`, Groß-
   und Kleinschreibung); `ABGELEHNT` bekommt `a.gif`, `a.bmp`, `a.tif`, `a.webp`, `a.jpe`, `a.jfif`; Wertliste um `PNG`,
   `JPEG`; Pfad-Beispiele Zeilen 103–105 mit `.png` bekommen eine abgelehnte Endung (`.gif`).
3. `DateienTextTest:573` (io, T-10): `x.png` → `x.gif`.
4. `DateiBekannteGrenzenTest:188` (io, T-10): Schleife mit `a.png`, `a.jpg`, `a.jpeg`, `a.tif` → `a.gif`, `a.bmp`,
   `a.tif`, `a.webp`; Name `bekannteGrenzeG14_andereBildformateWerdenAbgelehnt`; Eintrag in `DateiGrenzenVollstaendigTest`.
5. `SitzungDateiTest:145–146`, `DateiMeldungenTest:207–208, 430`, `DateiAblaufTest:225` (ui, T-10): die Datei für
   „Format abgelehnt“ wird `.gif` (eine `.png` mit `%PDF` wäre jetzt M-7).
6. `MeldungenSiegelTest` (ui, T-10): `ohneNeueEndung` entfernt zusätzlich `, .png, .jpg, .jpeg`; Test- und Javadoc-Text
   „höchstens mit PDF“ wird „höchstens mit PDF und Bildern“. Die Siegelwerte M-1 bis M-18 bleiben.
7. `DateiMeldungenTest` (ui, T-6, T-11): Matrix um M-23 bis M-27 und die Bild-Fassungen; M-19 (Zeile 151 prüft
   „Texterkennung“ im Text von M-19: der neue Wegsatz nennt „PNG“; die Erwartung wird auf das neue Stichwort gesetzt,
   im Bericht begründet).
8. `DateiWaechterTest` (io, T-6, T-7, T-8), `DateiauswahlWaechterTest` (T-11), `LogikArchitekturTest` (T-11): Kap. 9.
9. Pom-Positivlisten ui und app (T-2): neue Einträge nach F-2/F-9 (AK-51).
10. `JarLizenzenIT` (app, T-2): neue Lizenzkopien.
11. `SpurenfreiheitIT:259–260`, `DateiProbe:38, 49, 80` (app, T-12): „abgelehntes Format“ wird `.gif`; Bild-Fälle neu.
12. Tests auf `HINWEIS_DATEIEN`, `ERLAUBTE_ENDUNGEN`, `DateiAuswahl.ENDUNGEN` (ui, T-11): Stichworte bzw. Liste ergänzt.
13. `ErsteSchritteTest` Punkt 7, `DokumenteWiderspruchsfreiTest` („Screenshots werden nicht bearbeitet“, „Keine
    Bilder“), `DateiAnleitungTest` (Stolperdraht `values().length == 7` → 9; Meldungen bis M-27), `PdfDokumenteTest`
    (Wegsatz M-19), `DateiGrenzenVollstaendigTest` (G-14 neu gefasst, G-53 neu gefasst, G-99 bis G-119) (app, T-14).
    **Zwischenstand (wie PDF N-30):** Ab T-10 dürfen `DateiAnleitungTest` und `DateiGrenzenVollstaendigTest` bis T-14
    auf den alten Umfang begrenzt bleiben, mit Stolperdraht, der anschlägt, sobald die Begrenzung nicht mehr nötig ist.

**Regel für unerwartete Fälle:** Schlägt ein anderer Bestandstest an, prüft der engineer, ob die Ursache allein ein
**hinzugefügtes** Element ist (neuer Aufzählungswert, neue Endung, neuer Text, neue Abhängigkeit in der JAR) und jede
alte Erwartung als Teil der neuen erhalten bleibt. Ja: Erwartung ergänzen, Kommentar `Erweitert durch
datei-import-screenshots T-n`, einzeln im Bericht. Nein (veränderter Fund, veränderte Ausgabe eines bisherigen Formats,
veränderter Meldungstext außer M-1-Liste, M-19-Wegsatz, M-22-Quelle, gelockerter Wächter, geänderte Reihenfolge):
**anhalten** und der Hauptsitzung melden. `LaufzeitUnterLastTest`, `Laufzeitvergleich.K_PFAD_SCANNER`,
`KernQuellenSiegelTest` und die Siegeltests werden nie geändert; der Prüfstand nach dem Einfrieren auch nicht.

## 12. Neue Abhängigkeiten (alles Freigabepunkte, nichts davon ist vorausgesetzt)

### 12.1 Bibliotheken (nur in `skillshield-io`, Scope `compile`; Versionen fest im Parent)

| Koordinate | Version | Lizenz | Zweck | Vorschlag |
|---|---|---|---|---|
| `net.sourceforge.tess4j:tess4j` | zu klären in T-2 (aktuelle 5.x zum Download-Zeitpunkt, passend zur Hauptversion von Tesseract) | Apache-2.0 (V-13, zu belegen) | Deklaration der C-Schnittstelle von Tesseract | genehmigt (11.12.2026); nur bei Weg A aufgenommen |
| `net.java.dev.jna:jna` | zu klären in T-2 (die von Tess4J verlangte) | LGPL-2.1-or-later **oder** Apache-2.0 nach Wahl (V-13, zu belegen) | Aufruf nativer Bibliotheken aus Java; zwingend für A und B | **Freigabe nötig (F-10)** |
| übrige Abhängigkeiten von Tess4J (V-1; erwartet unter anderem `jna-platform`?, `lept4j`, `jai-imageio-core`, `jboss-vfs`, `commons-io`, `commons-lang3`, `slf4j-api`, eine Logback- oder andere Protokollbindung, eigene `pdfbox`, `pdfbox-tools`, `fontbox`, `jbig2-imageio`) | – | je zu belegen | Bildformate, PDF, Protokoll, Dateihilfen: für unseren Weg nicht gebraucht | **ausschließen** (F-2, F-3); wird eines davon zwingend gebraucht: Halt und Einzelfrage |

- Bei Weg C: **keine** Bibliothek, aber Java 25 statt 21 (F-9).
- Die Positivlisten (Enforcer) in ui und app bekommen genau die aufgenommenen Einträge; PDFBox bleibt in 3.0.5 (eine
  zweite Fassung im Klassenpfad ist durch die Ausschlüsse verhindert und wird von einem Test geprüft, AK-51).
- **Kein neues Plugin.** Geändert wird die Konfiguration vorhandener Plugins: `maven-enforcer-plugin` (Positivlisten),
  `maven-shade-plugin` (Filter für native Dateien und Modelle aus Tess4J/JNA, Lizenzkopien, D-31).

### 12.2 Außerhalb des Programms (Installation, keine Maven-Abhängigkeit)

| Teil | Quelle | Lizenz | Ort | Wer |
|---|---|---|---|---|
| Tesseract 5.x für Windows 64 Bit mit Programmbibliothek und deren abhängigen DLLs | Vorschlag: Windows-Installer der UB Mannheim (das Tesseract-Projekt selbst liefert keinen Windows-Installer; V-9, zu belegen) | Tesseract Apache-2.0; Leptonica BSD-artig; weitere DLLs im Installer mit eigenen Lizenzen (V-9: vermutlich auch `libcurl` für das Lesen von Adressen, das wir nie aufrufen) | fester Ort (F-11) | die IT (F-4) |
| Sprachmodelle `deu.traineddata`, `eng.traineddata` | Tesseract-Projekt (Fassung „Standard“ oder „genau“ nach Messung in T-5) | Apache-2.0 (V-13, zu belegen) | `tessdata` im festen Ort | die IT (F-5) |
| `jnidispatch.dll` (nur Weg A/B) | aus dem freigegebenen JNA-Paket, gleiche Version | wie JNA | fester Ort | die IT (F-11) |

Größen der Modelle und des Installers: zu klären in T-2 (V-13). Nichts davon kommt in die Auslieferung des Programms
(Empfehlung zu F-4/F-5); der Auslieferungsordner bleibt bei zehn Dateien.

### 12.3 Wie die Bibliotheken ins lokale Repository kommen (F-8, F-12)

Der Build läuft nur offline (`mvn -o`). Vorschlag wie bei PDFBox: **einmalig der Nutzer selbst** (oder eine von ihm
benannte Person) auf dem Entwicklungsrechner mit Netz: `mvn dependency:get` für Tess4J und JNA in den freigegebenen
Versionen (holt auch die POM-Dateien, die Maven zum Auflösen braucht; ausgeschlossene JARs müssen nicht mit). Danach
vergleicht T-2 die SHA-256 der JARs mit den bei Maven Central veröffentlichten Werten (vom Nutzer mitgebracht) und
schreibt sie in `messung-t2.txt`. Kein engineer lädt etwas herunter; fehlt etwas im lokalen Repository, hält T-2 an.

## 13. Vermutungen (V-n), gemessen in dem genannten Task

| V | Vermutung | Gemessen in | Folge, wenn falsch |
|---|---|---|---|
| V-1 | Tess4J zieht viele Pakete nach (Liste Kap. 12.1) | T-2 (`dependency:tree` offline) | Liste im Bericht, Einzelfragen |
| V-2 | Tess4J enthält native Windows-Dateien und Modelle; seine Lader-Klasse entpackt sie beim ersten Zugriff in den Temp-Ordner und setzt Eigenschaften; auch die Schnittstellen-Konstante kann das auslösen | T-2 (zweite JVM) | Weg B statt A |
| V-3 | JNA entpackt seine eigene native Datei in den Temp-Ordner, außer man verbietet es per Eigenschaft und gibt einen festen Ladeort | T-2 | Halt, Weg C oder Abweichung (F-9) |
| V-4 | JNA lädt eine Bibliothek mit absolutem Pfad so, dass Windows ihre Abhängigkeiten zuerst in deren Ordner sucht | T-2 | vorheriges Laden der Abhängigkeiten mit absolutem Pfad |
| V-5 | Die C-Schnittstelle von Tesseract 5 bietet Init mit Einstellungen, `SetImage` mit Rohdaten, `SetSourceResolution`, `GetUTF8Text`, `GetTsvText`, Freigabe-Funktionen und einen Monitor mit Frist/Abbruch | T-2 | ohne nativen Abbruch nur Frist außen (G-116) |
| V-6 | Tesseract schreibt Hinweise ohne Inhalt auf den Fehlerstrom (Auflösung, Diakritika, leere Seite); `debug_file` lenkt sie um | T-2 | Zeilen im Bericht (AK-55 erlaubt inhaltsfreie, nicht abschaltbare Zeilen) |
| V-7 | `TESSDATA_PREFIX` wirkt nicht, wenn der Modellordner als Argument übergeben wird | T-2, T-12 | Halt (AK-34) |
| V-8 | Mehrere Kerne (OpenMP) können den Text ändern | T-5 | G-114 mit Zahl |
| V-9 | Der Windows-Build enthält weitere DLLs (Bildformate, `libcurl`, `libarchive`) | T-2 (Dateiliste des Ortes, nur Namen) | Bericht, security, F-17 |
| V-10 | Tess4J-Klassen nutzen SLF4J; ohne Anbieter schreibt SLF4J einen Hinweis auf den Fehlerstrom | T-2 | solche Klassen nicht berühren; sonst Halt |
| V-11 | JDK-PNG-Leser prüft keine CRC; abgeschnittenes JPEG gibt nur eine Warnung; `createImageInputStream` kann eine Temp-Datei anlegen | T-3 | Vorprüfung und Listener decken es ohnehin ab |
| V-12 | 25 MP dekodiert und erkannt passt in 1 GiB Heap plus nativen Speicher | T-3, T-5 | `MAX_PIXEL` senken (F-13) |
| V-13 | Lizenzen und Größen wie in Kap. 12 | T-2 (Lizenzdateien in den JARs, Installer-Unterlagen) | Einzelfrage |
| V-14 | Bildschirmtext wird mit Vergrößerung 2–3 deutlich besser erkannt; automatische Seitenaufteilung trennt Tabellenspalten | T-5 | Einstellungen nach Messung |
| V-15 | Die Java-Schnittstelle für Fremdfunktionen ist ab Java 22 fertig, in 21 nur Vorschau | – (Wissen, nur für Weg C) | – |

## 14. Tasks

Nach jedem Task: `mvn -o verify` grün (außer der angenommenen Ausnahme `LaufzeitUnterLastTest`), Testzahlen je Modul im
Bericht, [T]-Tests als „bestanden“ oder „übersprungen“ getrennt gezählt, jede Bestandstest-Änderung einzeln begründet,
`bekannteGrenze…`-Tests für die berührten Grenzen. Jeder Task ist für einen Engineer-Durchlauf geschnitten; was „nicht
dazu“ gehört, ist ausdrücklich genannt.

### T-1: Stand einfrieren (nur Tests, keine Abhängigkeit)

- **Ziel:** Vergleich alt gegen neu vor jedem Produktcode.
- **Dateien:** ui `MeldungenSiegelPdfTest` (neu: M-19 bis M-22 und PDF-Fassungen von M-4, M-7, M-10, M-16; Wegsatz von
  M-19 und Quellenangabe von M-22 als Platzhalter); io `DateiAusgabeSiegelTest` (nur prüfen, ob PDF gedeckt ist; falls
  nicht, Gruppe ergänzen); `messung-t1.txt` (Testzahlen je Modul, Stand der Siegel, Liste Kap. 11 bestätigt per Suche).
- **Tests:** die genannten Siegel grün am heutigen Stand.
- **AK:** 68 (Einfrieren), 84 (Ausgangswert), 60 (Siegel alter Texte).
- **Nicht dazu:** jede Bibliothek, jede Bild-Klasse, jeder Prüfstand.

### T-2: Bibliotheken einbinden und messen (Spuren, Ausgabe, Ladeort) – mit Halte-Regel

- **Voraussetzung:** Freigaben F-1 bis F-5, F-7 bis F-12; Bibliotheken im lokalen Repository (Kap. 12.3); Tesseract
  mit `deu` und `eng` am festen Ort des Prüfrechners. Fehlt etwas: Halt.
- **Ziel:** V-1 bis V-7, V-9, V-10, V-13 messen und den Weg (A/B, sonst Halt) nach der Regel D-23 festlegen.
- **Dateien:** Parent-, io-, ui-, app-`pom.xml` (Version, Ausschlüsse, Positivlisten, Shade-Filter);
  `skillshield-app/src/main/lizenzen/…`; `.gitattributes`; Tests io `bild/TesseractVorabMessungTest` [T] (Grundaufruf
  mit einem im Test gezeichneten Bild, TSV, Fehlerfälle mit Kopien in `target`), app `TexterkennungSpurenMessung` und
  `TexterkennungSpurenMessungIT` (zweite JVM mit umgelenkten Ordnern und Umgebung: neue Dateien, Ströme auf
  Prozessebene, Kindprozesse, geladene Klassen, Ladeort bei gesetzten Umgebungsvariablen und Eigenschaften),
  `JarLizenzenIT`, ein Klassenpfad-Test (keine zweite PDFBox, kein Bild-Paket); `messung-t2.txt` (Versionen, SHA-256,
  Lizenzen, Dateiliste des festen Ortes nur mit Namen, Größen, Ergebnis je V, gewählter Weg).
- **Abnahme:** Weg festgelegt **oder** Halt mit Bericht an den Nutzer; `mvn -o verify` grün; nichts außer Testcode nutzt
  die Bibliothek.
- **AK:** 51, 52 (Bericht), Messung zu 33, 34, 54, 55, 56.
- **Nicht dazu:** Produktcode, Prüfstand, Gütemessung.

### T-3: Prüfstand aus Bytes bauen und einfrieren (kein Produktcode)

- **Dateien (io-Testbaum `bild/`):** `BildBaukasten`, `BoeseBilder` (≥ 40), `ZufallsBilder` (200), `BildLeckStellen`
  (Metadaten-Teil), `BildBaukastenSelbstpruefungTest` (gültige Dateien liest der JDK-Leser, ungültige lehnt er ab oder
  liest anders; AK-77), `JdkLeserMessungTest` (V-11, V-12 Dekodier-Teil: CRC, Warnungen, Zwischenspeicher, Zeit und
  Speicher bei 25 MP), `BildPruefstandSiegelTest`; `messung-t3.txt`.
- **AK:** 76 (Teil Bytes), 77, 78; vorbereitet 2, 8–14, 36, 38, 40, 61.
- **Nicht dazu:** gezeichnete Bilder mit Text, Tesseract.

### T-4: Prüfstand gezeichneter Bilder und Korpora (kein Produktcode)

- **Dateien (io-Testbaum `bild/`):** `PruefbildMaler`, `BildPositivKorpus`, `BildFehlalarmKorpus`, `BilderOhneText`,
  `ReferenzTicketBild`, `UmlautBilder`, `TabellenBild`, `BildLeckStellen` (Pixel-Teil), `BildKorpusSaetze`,
  Selbstprüfung mit dem Scanner (0 Funde im Fehlalarmkorpus, jede Marke voll gefunden), Siegel über Soll-Texte,
  Parameter, Marken (D-29); Testdaten-Wächter grün.
- **AK:** 76 (Teil gezeichnet); vorbereitet 15, 17, 18, 20, 26, 29, 47, 61, 69–73.
- **Nicht dazu:** Tesseract-Aufruf, Messung.

### T-5: Gütemessung und Einstellungen vor dem Produktcode [T] – danach Zwischenhalt

- **Ziel:** D-17/AK-75: gemessene Werte zu AK-18, 23, 26, 69, 71–74 je Einstellung (A-6), Wahl der Einstellungen
  (Seitenaufteilung, Faktor `f`, Invertieren, Wörterbücher, `AUFLOESUNG_DPI`, Modellfassung nach F-5), Speicher bei
  25 MP (V-12), Wiederholbarkeit (V-8).
- **Dateien:** io-Test `bild/OcrMessHilfe` (Graustufen und Aufruf nur für die Messung), `bild/GuetemessungTest` [T];
  `messung-t5.txt`.
- **Abnahme:** Bericht mit gemessenen Zahlen und je Vorgabe „bleibt“ oder „ändern auf … weil …“. **Zwischenhalt:** Die
  Hauptsitzung legt geänderte Vorgaben dem Nutzer vor (D-17), bevor T-6 beginnt. Ohne Tesseract (F-7 nein) bleibt T-5
  „nicht geprüft“ und die Vorgaben bleiben ungemessen; auch das geht an den Nutzer.
- **AK:** 75; Messwerte zu 17, 18, 23, 26, 39, 69–74.
- **Nicht dazu:** Produktcode.

### T-6: io – Vorprüfung ohne Bibliothek und neue Meldungswerte (Fassade unverändert)

- **Dateien:** `bild/PngPruefung`, `bild/PngEntpacker`, `bild/JpegPruefung`, `bild/Kernbild`, `bild/Frist`,
  `bild/package-info`; `Ablehnung` (+ M-23 bis M-27), `DateiAbgelehnt` (+ `gesamt`); ui `Texte` (Fälle M-23 bis M-27,
  damit der `switch` vollständig ist); `DateiWaechterTest`.
- **Tests:** `PngPruefungTest`, `JpegPruefungTest`, `BildVorpruefungBoeseTest` (alle `BoeseBilder` der Stufe
  `VORPRUEFUNG` mit genau ihrem Sollwert in ihrer Frist; alle späteren Stufen bestehen die Vorprüfung), Grenzpaare
  Maße/Pixel (AK-9), Kernbytes ohne Metadaten und ohne Bytes nach dem Ende (Marke nicht in den Kernbytes), Linearität
  (doppelte Größe ≤ 2,5-fache Zeit), `AblehnungTest` (Kap. 11 Nr. 1), Texte M-23 bis M-27 ohne Marke.
- **AK:** 2 (io), 8, 9, 11 (Aufbau), 12 (Vorprüfung), 14 (Kernbytes), 35 (M-23), 36, 38, 41 (Teil), 60 (Teil).
- **Nicht dazu:** Dekodieren, Tesseract, `Dateiformat`.

### T-7: io – Dekodieren und Graustufen

- **Dateien:** `bild/BildDekodierer`, `bild/Graustufen` (Faktor aus T-5); Tests `BildDekodiererTest` (Varianten aus
  AK-12 geladen mit richtigen Maßen; abgeschnittene Dateien mit Marke oben → M-7, Marke nicht im Ergebnis; Warnung →
  M-7; Pixelzähler; Frist mit verkürzter Grenze), `GraustufenTest` (Alpha auf Weiß an Pixelwerten, Formel, Vergrößerung,
  Grenze nach Vergrößerung), `BildDekodiererWaechterTest`, Speicher-Test 25 MP (AK-39, Wert im Bericht), Test ohne
  Bildschirm (AK-58); `DateiWaechterTest` (Klassenliste).
- **AK:** 8 (Zähler), 11, 12, 13 [L], 14, 36, 38, 39, 58.
- **Nicht dazu:** Tesseract, Fassade.

### T-8: io – Anbindung der Texterkennung

- **Dateien:** `Texterkennung` (io), `bild/TesseractAnbindung` (Weg aus T-2, Einstellungen aus T-5), `bild/TsvLeser`,
  `Dateien.standardTexterkennung()`; io-Test-JAR `FesteTexterkennung`; Tests `TesseractAnbindungTest` [L] (Ort fehlt
  M-24, Unsinn statt Programmbibliothek M-24 ohne Absturz, Modell fehlt/leer M-25 mit `deu`/`eng`/beide, erneuter
  Versuch nach Behebung), [T] (Grundaufruf, Modell beschädigt M-25, Sprachen genau `deu+eng`), `TsvLeserTest` (Grenze
  60/59, Zeilen, Kommazahlen), `TesseractWaechterTest`, app `BildBibliothekWaechterTest`.
- **AK:** 16, 30, 31, 32, 33 (io), 34 (statisch), 53, 56 (Wächter), 59.
- **Nicht dazu:** Fassade `BildDatei`, Oberfläche.

### T-9: io – Fassade `BildDatei`: Faden, Frist, Bereinigung, Einordnung, Bericht (Fassade `Dateien` unverändert)

- **Dateien:** `bild/BildDatei`, `bild/BildBereinigung`, `bild/BildEinordnung`, `Dateibericht` (+ `Bild`).
- **Tests (mit `FesteTexterkennung`):** `BildBereinigungTest` (AK-19 je Punkt, Formfeed, keine Kürzung), Fehlalarmfreiheit
  der Bereinigung über die Korpussätze (AK-20), Zeilen und Bindestriche (AK-21, `bekannteGrenze…` G-104), keine
  Nachkorrektur (AK-22), Zählung und Grenzen 60/59 (AK-24), M-26 an 5/10, 6/10, 51/100, 9/9 (AK-25), M-3 (AK-26 [L]),
  M-5 an 1 000 000/1 000 001 (AK-28), Zeitgrenze mit verlangsamter Erkennung, verspätetes Ergebnis verworfen, zweites
  Bild läuft, drittes bei zwei hängenden M-21 (AK-37, G-116), alle `BoeseBilder` und `ZufallsBilder` über `BildDatei`
  mit fester Ausgabe (AK-40 [L]), Ergebnis hält weder Bytes noch Pixel (AK-6 io), Meldungen ohne Marke (AK-41).
- **AK:** 5 (io), 6 (io), 19–22, 24, 25, 26 [L], 28, 35 (M-5, M-21), 37, 40 [L], 41.
- **Nicht dazu:** `Dateiformat`, `Dateien.laden`, Oberfläche.

### T-10: io und ui (minimal) – Fassade frei für `.png`, `.jpg`, `.jpeg`

- **Dateien:** `Dateiformat` (+ `PNG`, `JPEG`, `istBild`, zweite Endung, `ausgabe`), `GeladeneDatei.bild`, `Dateien`
  (`MAX_BILDDATEI`, `laden(q, t)`, Ausgabe UTF-8, M-22, Bytes überschreiben, `Throwable` → fester Wert); ui `Texte`
  (`formatName`, `ERLAUBTE_ENDUNGEN`, `dateiGeladen`, Bild-Zeilen in `dateibericht`, Bild-Fassungen M-3, M-4, M-7,
  M-16). Bestandstests Kap. 11 Nr. 2–6.
- **Tests:** `DateienBildTest` (AK-1 io, AK-2, AK-3 je Ablehnungsfall mit Bilddatei, AK-10 Grenzpaar, AK-42/43/48 io),
  `BildFundgleichheitTest` (AK-29 über die Fassade mit fester Ausgabe), `BildLecktestIoTest` (Metadaten-Stellen über
  die Fassade).
- **Zwischenstand (wie PDF N-49):** Nach T-10 ist ein Bild über einen eingetippten Pfad ladbar, aber ohne die
  Rückfrage D-11; T-11 schließt das. Zwischen T-10 und T-11 wird nichts ausgeliefert.
- **AK:** 1 (io), 2, 3, 10, 29 (io), 35 (M-4), 42 (io), 43 (io), 48 (io), 60 (Teil).
- **Nicht dazu:** Rückfrage, Status, Dateiauswahl, Hinweistext.

### T-11: ui – Dateimodus für Bilder, Rückfrage, Rückübersetzung

- **Dateien:** ui `Sitzung` (Konstruktor mit `Texterkennung`, Status, Rückfrage zuerst, M-22 vor dem Auftrag),
  `DateiAuftrag`, `Rueckfrage`, `Texte` (Statuszeile, Bericht, Hinweis, M-19-Wegsatz, M-22, `TEXTERKENNUNG_LAEUFT`),
  `swing/DateiAuswahl`; `LogikArchitekturTest`, `DateiauswahlWaechterTest`; Bestandstests Kap. 11 Nr. 7, 12.
- **Tests:** `SitzungBildTest` (AK-4, AK-5 für jede Meldung dieses Features, AK-6, AK-7, AK-44, AK-45, AK-46 auch ohne
  unsichere Wörter und vor allen übrigen Rückfragen, Esc, kein Weg am Dialog vorbei, AK-49, AK-50), `DateiMeldungenTest`
  (M-23 bis M-27, Bild-Fassungen, M-19, M-22), `BildRoundtripTest` [L] (100 Zufallstexte, Seed, Referenz-Ticket; AK-47),
  `DateiAblaufTest`/`DateiTastaturTest` (AK-63, AK-66, AK-67 ohne Bildschirm).
- **AK:** 1 (ui), 4, 5, 6, 7, 42–50, 60, 63 [U]/Logik, 64 [L], 65, 66 [U]/Logik, 67.
- **Nicht dazu:** zweite JVM, Dokumente.

### T-12: app – Spuren, Ausgabe, Netz, Prozesse, Ladeort in der zweiten JVM

- **Dateien:** app `DateiProbe`, `SpurenfreiheitIT` (Bild-Fälle: Laden, Scan, Speichern, Abbruch, Zeitüberschreitung,
  M-24, M-25, M-27, Bestandstest Kap. 11 Nr. 11), `BildProtokollIT` (Ströme auf Prozessebene, Handler am Protokoll,
  über alle Prüfbilder und Fehlerfälle; [L] mit fester Ausgabe, [T] mit echter Erkennung), `BildLadeortIT` [T] (AK-34
  mit Umgebungsvariable und Eigenschaft auf Testordner mit Marke), `BildNurBeiBedarfIT` (`-verbose:class`: Start und
  andere Formate laden keine Bibliotheksklasse; Start ohne Tesseract ohne Meldung), `BildFestigkeitIT` [T] (AK-40,
  200 Dateien), Leserliste der JDK-Bildleser.
- **AK:** 33, 34, 40 [T], 54, 55, 56 [L], 57, 62.
- **Nicht dazu:** Gütemessung, Dokumente.

### T-13: Gesamtprüfung mit echter Erkennung [T] und Lecktest gesamt

- **Dateien:** io/ui Tests `BildLecktestGesamtTest` (alle ≥ 30 Stellen über die Sitzung, Bericht-, Status-, Dialog-,
  Meldungstexte; Kern der Marke; entstellte Reste gezählt), `BildFehlalarmTest` (AK-69, AK-70), `BildGueteTest`
  (AK-17, AK-18, AK-71, AK-72), `ReferenzTicketBildTest` (AK-73 mit Lückenliste), `BildRoundtripEchtTest` (AK-47 [T]),
  `BildWiederholbarkeitTest` (AK-23, zweite JVM), `BilderOhneTextTest` (AK-26 [T]), `BildLaufzeitTest` (AK-74),
  Grundfall und sehr kurzer Text (AK-15, AK-27), Transparenz [T] (AK-13), Vergleich der Siegel aus T-1 (AK-68).
- **Abnahme:** Werte gegen die Vorgaben nach T-5; jede verfehlte Vorgabe als Frage an den Nutzer und Grenze mit Zahl
  (D-15), nie gestrichen.
- **AK:** 13 [T], 15, 17, 18, 23, 26 [T], 27, 47 [T], 61, 68, 69, 70, 71, 72, 73, 74.
- **Nicht dazu:** Produktcode (ein Treffer geht zurück an den Task, der die Ursache trägt, nach Absprache mit der
  Hauptsitzung).

### T-14: Dokumente, Grenzen, Abschlussbericht

- **Dateien:** `docs/betrieb/dateien-anleitung.md` (Abschnitt „Bilder und Screenshots“, „Welche Dateien gehen“, G-14,
  G-53, M-19-Weg, M-23 bis M-27, G-99 bis G-119 in einfachen Worten, Mindest-Heap), `docs/betrieb/texterkennung-it-anleitung.md`
  (neu, AK-80), `docs/betrieb/erste-schritte.md`, `README.md`, `anforderung.md` (Nachtrag Nummernzuordnung G),
  Nachträge dieser Datei; Tests `DateiAnleitungTest`, `ErsteSchritteTest`, `DokumenteWiderspruchsfreiTest`,
  `PdfDokumenteTest`, `DateiGrenzenVollstaendigTest` (G-99 bis G-119), fehlende `bekannteGrenze…`-Tests, Javadoc-Prüfung;
  Bestandstests Kap. 11 Nr. 13.
- **AK:** 64 (Text), 79, 80, 81, 82, 83, 84; Bericht zu 51, 52.
- **Nicht dazu:** Produktcode.

## 15. Zuordnung AK → Task

| AK | Task | AK | Task | AK | Task | AK | Task |
|---|---|---|---|---|---|---|---|
| 1 | T-10, T-11 | 22 | T-9 | 43 | T-10, T-11 | 64 | T-11, T-14 |
| 2 | T-6, T-10 | 23 | T-5, T-13 | 44 | T-11 | 65 | T-11 |
| 3 | T-10 | 24 | T-9 | 45 | T-11 | 66 | T-11 [U] |
| 4 | T-11 | 25 | T-9 | 46 | T-11 | 67 | T-11 |
| 5 | T-9, T-11 | 26 | T-9, T-13 | 47 | T-11, T-13 | 68 | T-1, T-13 |
| 6 | T-9, T-11 | 27 | T-13 | 48 | T-10, T-11 | 69 | T-5, T-13 |
| 7 | T-11 | 28 | T-9 | 49 | T-11 | 70 | T-13 |
| 8 | T-6, T-7 | 29 | T-10 | 50 | T-11 | 71 | T-5, T-13 |
| 9 | T-6 | 30 | T-8 | 51 | T-2, T-14 | 72 | T-5, T-13 |
| 10 | T-10 | 31 | T-8 | 52 | T-2, T-14 [Prüfer] | 73 | T-5, T-13 |
| 11 | T-6, T-7 | 32 | T-8 | 53 | T-8 | 74 | T-5, T-13 |
| 12 | T-6, T-7 | 33 | T-2, T-8, T-12 | 54 | T-2, T-12 | 75 | T-5 [Prüfer] |
| 13 | T-7, T-13 | 34 | T-2, T-8, T-12 | 55 | T-2, T-12 | 76 | T-3, T-4 |
| 14 | T-6, T-7 | 35 | T-6, T-9, T-10 | 56 | T-2, T-8, T-12 [Prüfer] | 77 | T-3 |
| 15 | T-13 | 36 | T-6, T-7 | 57 | T-12 | 78 | T-3 |
| 16 | T-8 | 37 | T-9 | 58 | T-7 | 79 | T-14 |
| 17 | T-5, T-13 | 38 | T-6, T-7 | 59 | T-8 [Prüfer] | 80 | T-14 |
| 18 | T-5, T-13 | 39 | T-5, T-7 | 60 | T-1, T-6, T-10, T-11 | 81 | T-14 |
| 19 | T-9 | 40 | T-9, T-12 | 61 | T-10, T-13 | 82 | T-14 |
| 20 | T-9 | 41 | T-6, T-9 | 62 | T-12 | 83 | T-14 |
| 21 | T-9 | 42 | T-10, T-11 | 63 | T-11 [U] | 84 | T-1, T-14 |

## 16. Bekannte Grenzen (je ein Test `bekannteGrenze…`)

- **G-99 bis G-114:** die Grenzen G-71 bis G-86 der Anforderung in derselben Reihenfolge und mit demselben Inhalt
  (G-99 nur Text; G-100 Erkennung irrt; G-101 lässt aus; G-102 Schwellen; G-103 Leserichtung; G-104 Zeilenumbruch;
  G-105 keine Abbruchtaste; G-106 gedreht/Foto; G-107 nur lateinisch; G-108 Formate; G-109 Metadaten; G-110 kein
  Schwärzen; G-111 keine Zwischenablage; G-112 gescannte PDFs; G-113 Absturz des nativen Teils; G-114 Version und
  Modelle). G-113 bleibt (A-3); G-105 gilt mit der Ergänzung G-116.
- **G-115 Strenger Bildaufbau.** Falsche Prüfsumme eines Blocks, `IDAT` mit abweichender entpackter Länge, unbekannter
  kritischer Block, unterbrochene `IDAT`-Folge, mehr als 100 000 PNG-Blöcke, komprimierter Neben-Block über 16 MiB,
  JPEG mit mehr als 64 Scans oder 10 000 Abschnitten, fehlendes `IEND`/`EOI`, verlustfreies, hierarchisches oder
  arithmetisch kodiertes JPEG, 12 Bit, CMYK/YCCK: abgelehnt (M-7), auch wenn ein nachsichtiges Programm sie zeigt.
- **G-116 Hängende Erkennung.** Kehrt die Texterkennung nach der Frist nicht zurück, meldet das Programm M-21; sie läuft
  im Hintergrund weiter und hält die Grauwerte des Bildes im Arbeitsspeicher. Ein weiteres Bild geht; hängen zwei, wird
  jedes weitere Bild bis zu ihrem Ende mit M-21 abgelehnt.
- **G-117 Graustufen.** Farbiger Text, der so hell ist wie sein Hintergrund (zum Beispiel Rot auf Grün), wird nicht
  gelesen.
- **G-118 Vergrößerung nur bis zur Pixelgrenze.** Kleine Bilder werden vor der Erkennung um den Faktor f vergrößert, große
  nur so weit, dass 25 Millionen Pixel nicht überschritten werden; kleiner Text in sehr großen Bildern wird schlechter
  gelesen.
- **G-119 Farbprofile werden nicht angewandt.** Bilder mit eigenem Farbprofil werden als sRGB gelesen; Helligkeiten
  können leicht abweichen.

## 17. Nicht geprüft (ohne Bildschirm, ohne echte Bildschirmfotos, ohne Netz)

- [U]: AK-63, AK-66 und die Darstellung von AK-64 am echten Fenster.
- Verhalten an echten Bildschirmfotos (Skalierung 125/150 %, dunkle Darstellung, ClearType, Fensterschatten, Menüs):
  Probelauf B-2.
- AK-52 und AK-56 [Prüfer], soweit eine Schwachstellen-Datenbank Netz braucht oder native Teile betroffen sind
  (Verbindungen und Dateizugriffe nativer Teile sieht kein Java-Test; security prüft mit einem Werkzeug des
  Betriebssystems, sonst „nicht geprüft“).
- Alle [T]-Kriterien, falls F-7 nicht freigegeben wird.
- Lizenzprüfung aller DLLs des Tesseract-Installers (IT/security, V-9).

## 18. Abweichungen

Von `Plan.md`:

- **A-1 (Kap. 3):** „Export“ eines Bildes ist eine Textdatei (Anforderung D-1).
- **A-2 (Kap. 9):** keine Tess4J-Boxen, kein Schwärzen, kein EXIF-Entfernen (Anforderung D-1); übernommen: Hinweis
  „Tesseract = lokales neuronales Netz“.
- **A-3 (Kap. 4):** Tess4J wie vorgesehen nur bei Weg A; zusätzlich **JNA** (Freigabe F-10); bei Weg B kein Tess4J; bei
  Weg C keine Bibliothek, dafür Java 25.
- **A-4 (Kap. 5):** neues Paket `de.skillshield.io.bild`; neue öffentliche Schnittstelle `de.skillshield.io.Texterkennung`.
- **A-5 (Kap. 11):** Das Programm lädt nativen Code aus einem festen Ort außerhalb der JAR und läuft dort in einem
  eigenen Faden. Lese- und Schreibstellen für Anwenderdateien unverändert.
- **A-6 (Kap. 11, PDF D-23):** Bei Weg A/B setzt das Programm feste JNA-Eigenschaften (gegen Entpacken); bisher galt
  „keine Systemeigenschaft wird gesetzt“.

Von der Anforderung (beim Freigabe-Stopp sichtbar):

- **A-7 (Nummern):** Grenzen G-71 bis G-86 der Anforderung heißen im Code G-99 bis G-114.
- **A-8 (Umfangsrahmen „höchstens 7 Tasks“):** 14 Tasks; Grund: im PDF-Feature waren zu große Tasks der Hauptgrund für
  FAIL-Schleifen; dazu zwei Zwischenhalte (nach T-2 nur bei Halt-Regel, nach T-5 immer).
- **A-9 (AK-37, Anforderung G-77):** höchstens ein hängender Faden ohne Sperre, ab zwei M-21 (G-116).
- **A-10 (AK-36):** Komprimierte Neben-Blöcke werden gezählt, obwohl sie nie zum Dekoder gehen (Bomben-Ablehnung wie
  verlangt).
- **A-11 (Kap. 8.2):** Verfügbarkeit (M-24, M-25) wird nach der Vorprüfung, aber vor dem Dekodieren geprüft.
- **A-12 (D-6, A-6):** Graustufen und feste Vergrößerung vor der Erkennung (G-117, G-118).
- **A-13 (AK-53/F-6):** Sagt der Nutzer bei F-6 „ja“, muss Java-Code die Modelle zum Prüfen lesen; das widerspricht
  AK-53 und wäre dann eine benannte Ausnahme.
- Streichungen nach D-15: **keine**.

## 19. Risiken

- **R-1** Mein Wissen über Tess4J, JNA und die Windows-Builds von Tesseract ist unbelegt (Kap. 13); T-2 kann den Weg
  ändern oder einen Halt auslösen.
- **R-2** OCR-Fehler sind das Hauptrisiko für den Schutz: ein falsch gelesenes Zeichen lässt einen Fund verschwinden.
  Gegenmittel: Ausgabe nur Text (übersehener Text leckt nicht), Messung je Typ (T-5, T-13), immer die Rückfrage, ehrliche
  Lückenliste beim Referenz-Ticket, Hinweise in Bericht und Anleitung.
- **R-3** Absturz im nativen Teil beendet das Programm samt Zuordnung (G-113); ohne Kindprozess nicht zu verhindern.
- **R-4** Gütevorgaben (AK-71, AK-73) sind Schätzungen; Bildschirmtext in 9–12 pt ist für Tesseract klein (V-14).
  Mögliche Folge: Vorgaben müssen nach T-5 gesenkt werden (Zwischenhalt).
- **R-5** Weg C verlangt einen Java-Wechsel des ganzen Produkts; das wäre ein eigenes Feature vor diesem.
- **R-6** Der Windows-Build von Tesseract bringt viele DLLs mit, vermutlich auch eine Netzwerkbibliothek (V-9), die das
  Programm nie aufruft, die aber geladen wird.
- **R-7** Speicher: 25 MP mit 16 Bit plus Vergrößerung plus nativer Speicher kann 1 GiB Heap reißen (V-12, F-13).
- **R-8** `Sitzung.java` ist groß (PDF R-12); T-11 begrenzt die Änderung, eine Aufteilung ist nicht Teil dieses Features.
- **R-9** Gezeichnete Prüfbilder hängen von Schriften des Prüfrechners ab; die Messwerte gelten nur dort (D-29, G-114).

## 20. Fragen an den Nutzer vor der Freigabe

Jede Frage mit meiner Empfehlung in einem Satz. Fachliche Erkennungsregeln habe ich selbst entschieden (Kap. 3) und
berichte sie nur.

**Aus der Anforderung (F-1 bis F-8):**

- **F-1 Version von Tess4J:** Empfehlung: die aktuelle 5er-Version zum Zeitpunkt des Herunterladens; T-2 nennt Ihnen
  danach Nummer, Lizenz und Prüfsumme zur Bestätigung.
- **F-2 Zusatzpakete von Tess4J:** Empfehlung: nur JNA aufnehmen (siehe F-10) und alle anderen Pakete ausschließen
  (Bildformate, PDF-Kopie, Protokoll, Dateihilfen), weil das Programm sie nicht braucht.
- **F-3 Ausschließen erlaubt, sonst fragen:** Empfehlung: ja, ausschließen, und bei einem Paket, ohne das es nicht geht,
  anhalten und Sie einzeln fragen.
- **F-4 Tesseract selbst:** Empfehlung: Tesseract 5 für Windows 64 Bit (Installer der UB Mannheim), installiert von der
  IT auf Anwender- und Prüfrechnern, **nicht** mit unserem Programm ausgeliefert.
- **F-5 Sprachmodelle `deu` und `eng`:** Empfehlung: die IT installiert sie mit Tesseract in dessen Ordner `tessdata`;
  welche Fassung („Standard“ oder „genau“) entscheidet die Messung in T-5; nicht in unserem Paket.
- **F-6 Prüfsumme vor dem Laden:** Empfehlung: vorerst nein, der Ordner wird nur für die IT beschreibbar gemacht; sonst
  braucht jede neue Tesseract-Version eine neue Programmversion.
- **F-7 Tesseract auf dem Prüfrechner:** Empfehlung: ja, sonst bleiben Güte, Fehlalarme und Referenz-Ticket ungeprüft.
- **F-8 Herunterladen nur außerhalb des Programms:** Empfehlung: ja; das Programm lädt nie etwas, der Build läuft danach
  ohne Netz.

**Aus der Anforderung (B-1 bis B-4):**

- **B-1 Einfügen aus der Zwischenablage:** Empfehlung: jetzt nicht, erst nach dem Probelauf entscheiden.
- **B-2 Probelauf mit 5 bis 10 echten, unkritischen Bildschirmfotos:** Empfehlung: ja, nach Fertigstellung, mit Angabe,
  aus welchem Werkzeug sie stammen.
- **B-3 Anteil gescannter PDFs:** Empfehlung: nach dem Probelauf zählen; „gescannte PDFs“ wäre ein eigenes Feature.
- **B-4 Tesseract als lokales Erkennungsmodell ist mit „keine KI im Produkt“ vereinbar:** Empfehlung: bestätigen und den
  Hinweis in die Unterlagen für Datenschutz und Informationssicherheit übernehmen.

**Meine zusätzlichen Fragen:**

- **F-9 Wie das Programm Tesseract anspricht:** Es gibt drei Wege: (A) Tess4J mit JNA, (B) nur JNA, (C) ganz ohne
  Zusatzbibliothek, dafür Java 25 statt 21. Empfehlung: A oder B nach der Messung in T-2 nach der festen Regel in D-23
  entscheiden lassen; nur wenn beide Spuren auf der Platte hinterlassen, halte ich an und Sie wählen zwischen C und einer
  Ausnahme.
- **F-10 Freigabe von JNA:** Tess4J funktioniert nicht ohne JNA (JNA ist die Brücke von Java zu Tesseract; Lizenz nach
  meinem Wissen wahlweise LGPL oder Apache, T-2 belegt das). Empfehlung: freigeben, unter der Apache-Lizenz.
- **F-11 Fester Ort und ein Zusatzschritt für die IT:** Empfehlung: `C:\Program Files\Tesseract-OCR\` (der Standardort des
  Installers, nur mit Administratorrechten beschreibbar); bei Weg A/B legt die IT dort zusätzlich eine Datei aus dem
  JNA-Paket ab (`jnidispatch.dll`), damit JNA nichts in den Temp-Ordner entpackt.
- **F-12 Wer die Bibliotheken herunterlädt:** Empfehlung: Sie selbst einmal auf dem Entwicklungsrechner mit Netz (wie bei
  PDFBox, ein Befehl je Paket), dann prüft T-2 die Prüfsummen und alles läuft offline.
- **F-13 Speicher:** Wenn ein Bild mit 25 Millionen Pixeln mit 1 GiB Arbeitsspeicher nicht sicher geht, Empfehlung: die
  Pixelgrenze senken (zum Beispiel auf zwei Full-HD-Bildschirme), nicht den Speicherbedarf des Programms erhöhen.
- **F-14 Zwei Zwischenhalte:** nach T-2 (nur wenn die Messung den Weg nicht eindeutig macht) und nach T-5 (gemessene
  Erkennungsgüte und gegebenenfalls geänderte Zielwerte). Empfehlung: zustimmen.
- **F-15 14 kleine Tasks statt höchstens 7:** Empfehlung: zustimmen, weil zu große Tasks beim PDF-Feature die meisten
  Nacharbeiten verursacht haben.
- **F-16 Angenommene Grenze „Absturz der Texterkennung beendet das Programm“ (G-113):** Ohne einen zweiten Prozess, den
  wir aus Sicherheitsgründen verbieten, lässt sich das nicht abfangen. Empfehlung: als Grenze annehmen; die Anleitung sagt
  „pseudonymisierte Datei speichern, bevor Sie weitere Bilder laden“.
- **F-17 Zusatz-DLLs im Tesseract-Installer:** Der Installer bringt vermutlich auch eine Netzwerkbibliothek mit, die das
  Programm nie benutzt, die aber mitgeladen wird. Empfehlung: annehmen, wenn security bestätigt, dass nur Bildpunkte
  übergeben werden; sonst einen Tesseract-Build ohne diese Bibliothek suchen (mehr Aufwand für die IT).



## 21. Nachträge nach der Freigabe, T-1 und T-3 (15.12.2026)

Grundlage: Freigabe durch den Nutzer am 15.12.2026, `messung-t1.txt`, `messung-t3.txt` (Prüfstand `BoeseBilder`,
`ZufallsBilder`, `BildLeckStellen`, Abschnitte 5a, 5b und 7) und die Prüfung der Voraussetzungen für T-2 durch die
Hauptsitzung. Die Nachträge gehen dem Text davor vor, wo sich beide widersprechen. Entscheidungsregel des Nutzers: im
Zweifel mehr ablehnen und schützen; bei Zielkonflikt fehlalarmärmer, kleiner, einfacher.

- **N-1 Freigabe (Kap. 12, 18, 20).** Der Nutzer hat am 15.12.2026 freigegeben:
  1. **JNA** als einzige Zusatzbibliothek neben Tess4J (F-10). Alle anderen Zusatzpakete von Tess4J werden
     ausgeschlossen (F-2, F-3). Geht es ohne eines davon nicht: Halt und Einzelfrage an den Nutzer.
  2. **Tesseract 5** wird lokal installiert und **nicht** mit dem Programm ausgeliefert (F-4, F-5).
  3. **G-113** („Absturz der Texterkennung beendet das Programm“) ist als Grenze angenommen (F-16; R-3 bleibt).
  4. **Zwei Zwischenhalte** (F-14): nach T-2 nur bei Bedarf (Halte-Regel D-23 oder Einzelfrage), nach T-5 immer.
  5. Alle übrigen Fragen F-1 bis F-17 und B-1 bis B-4 sind wie in Kap. 20 empfohlen entschieden.
- **N-2 Stand der Voraussetzungen für T-2 (von der Hauptsitzung am 15.12.2026 geprüft; Kap. 12, 14 T-2).**
  1. Tesseract v5.4.0.20240606 (leptonica 1.84.1) liegt in `C:\Program Files\Tesseract-OCR\`. Darin enthält `tessdata`
     die Dateien `eng.traineddata` (ca. 4,1 MB, aus dem Installer), `deu.traineddata` (ca. 15,4 MB, Fassung „Standard“
     aus dem Tesseract-Projekt, vom Nutzer abgelegt) und `osd.traineddata`.
  2. Die Dateiliste des Ortes enthält unter anderem `libtesseract-5.dll`, `libleptonica-6.dll`, `libarchive-13.dll` und
     `libcrypto-3-x64.dll`. Eine `libcurl`-DLL steht nicht in der Liste. V-9 ist damit nicht abgeschlossen: T-2 belegt
     die vollständige Liste (nur Namen) in `messung-t2.txt`. Ob eine DLL des Ortes eine Netzwerkbibliothek nachlädt,
     ist nicht geprüft (F-17 bleibt bei security).
  3. Bibliotheken: Die Hauptsitzung hat mit Zustimmung des Nutzers einmalig mit Netz `net.sourceforge.tess4j:tess4j`
     5.22.0 und `net.java.dev.jna:jna` 5.19.1 (die Version, die Tess4J 5.22.0 verlangt) samt POMs ins lokale
     Maven-Repository geholt, ohne transitive Pakete. Damit weicht F-12 ab: Geholt hat die Hauptsitzung, nicht der
     Nutzer selbst; die Zustimmung des Nutzers lag vor. Die SHA-1 beider JARs stimmen mit den von Maven Central
     mitgelieferten `.sha1`-Dateien überein. Das ist ein Abgleich mit derselben Quelle, kein unabhängiger Beleg.
     SHA-256 (T-2 übernimmt sie in `messung-t2.txt` und vergleicht sie neu):
     - jna 5.19.1: `4fb141dd8ef6b0585ffceea4bc49602fbc6312fa977e2c488794ea3e6aafecae`
     - tess4j 5.22.0: `d0052f316d7f9f1b7fa64fdc660279f6a5c94634160c7f5c7c8d13d696d01c33`
  4. Die POM von Tess4J 5.22.0 nennt unter anderem `pdfbox` 3.0.8, `pdfbox-tools`, `jbig2-imageio`,
     `jai-imageio-core`, `commons-io`, `lept4j` 1.25.0, `jboss-vfs` und `slf4j-api`. Nach N-1 werden alle
     ausgeschlossen. Die Tabelle in Kap. 12.1 (V-1) ist damit teilweise belegt; T-2 belegt sie vollständig mit
     `dependency:tree` offline.
  5. **Nicht belegt** und in T-2 zu messen: ob Tess4J 5.22.0 zu Tesseract 5.4.0 und zu Java 21 passt; die Lizenzen
     beider JARs (V-13); ob `jnidispatch.dll` am festen Ort liegt (F-11).
- **N-3 Aufträge an T-2 aus N-1 und N-2 (D-23, Kap. 12, 14 T-2).**
  1. Ausschlüsse im Bauplan für jedes Paket aus N-2 Nr. 4 und für jedes weitere, das `dependency:tree` nennt. Die
     Positivlisten bekommen genau `tess4j` und `jna`. PDFBox bleibt in 3.0.5; eine zweite Fassung (3.0.8 aus Tess4J)
     darf nicht im Klassenpfad sein (Klassenpfad-Test, AK-51).
  2. **Wegwahl unter den Ausschlüssen:** Wenn Weg A ein ausgeschlossenes Paket braucht (zum Beispiel weil die
     Schnittstellen-Klassen von Tess4J ohne `lept4j` oder `slf4j-api` nicht laden), gilt Weg A als nicht nutzbar, und es
     geht nach D-23 mit Weg B weiter. Weg B braucht nur JNA. Die Einzelfrage nach N-1 Nr. 1 kommt erst, wenn auch Weg B
     ohne ein ausgeschlossenes Paket nicht geht. In dem Fall fragt die Hauptsitzung, nicht der engineer.
  3. Fehlt ein Teil im lokalen Repository, etwa eine Eltern-POM, die Maven offline braucht: Halt (Kap. 12.3). Kein
     engineer lädt etwas herunter.
  4. Fehlt `jnidispatch.dll` am festen Ort und braucht der gewählte Weg sie: Halt. Den Ort beschreibt nur der Nutzer bzw.
     die IT (Administratorrechte), mit der Datei aus dem freigegebenen JNA-JAR; die Prüfsumme steht in `messung-t2.txt`.
  5. Passung der Versionen messen (Grundaufruf in `TesseractVorabMessungTest` [T] unter Java 21). Lizenzen aus den
     Lizenzdateien in den JARs belegen; bei JNA wird die Apache-2.0-Wahl festgehalten (F-10). Passt die Version nicht
     oder ist eine Lizenz anders als in Kap. 12.1: Halt und Einzelfrage.
- **N-4 T-1 abgenommen, Abweichung, zusätzliche Stolperdrähte (Kap. 10, 11, 14 T-1).** Commit `f112bb7`,
  1 Engineer-Durchlauf, reviewer, security und qa PASS.
  1. **Abweichung:** Das PDF-Ausgabesiegel ist die eigene Klasse `PdfAusgabeSiegelTest` (io, Paket `pdf`) und keine
     Gruppe in `DateiAusgabeSiegelTest`. Grund: Der Test der Stufe 1 ist eingefroren, und die PDF-Hilfen sind
     paketintern (A-T1-1). Wo Kap. 10 und T-13 „Siegel aus T-1“ sagen, ist diese Klasse mitgemeint.
  2. **Kap. 11, Ergänzung:** Diese Aufzählungs-Stolperdrähte sind in Kap. 11 nicht einzeln genannt:
     - `DateiformatTest:32` (`values().length == 7`): ändert sich in T-10 auf 9.
     - `DateiMeldungenTest:73` (`Ablehnung.values().length == 22`): ändert sich in T-6 auf 27.
     - `DateiAnleitungTest:350` (`Ablehnung`, 22): steht in `messung-t1.txt`; Zwischenstand nach Kap. 11 Nr. 13 bis
       T-14.
     - `AblehnungTest:60` (`Teilart.values().length == 8`): Der Plan fügt keinen Wert zu `Teilart` hinzu, der Draht
       bleibt also unverändert. Schlägt er an, gilt die Regel für unerwartete Fälle.

     Jede Änderung wird im Bericht des Tasks einzeln begründet.
- **N-5 Stand von T-3 (Kap. 10, 14 T-3).** T-3 wurde mit Erlaubnis des Nutzers **vor** T-2 bearbeitet. T-3 ändert keine
  `pom.xml` und keinen Produktcode und hängt nicht von T-2 ab.
  1. **Verlauf (3 Engineer-Durchläufe):**
     - D1: reviewer FAIL; security FAIL (Schwere mittel) wegen der fehlenden Angriffsklasse „JPEG-Tabellen“.
     - D2: reviewer FAIL, security PASS.
     - D3: reviewer PASS, security PASS.
  2. **qa:** siehe den Eintrag der Hauptsitzung am Ende dieses Kapitels.
  3. **Prüfstand:**
     - 157 Dateien in 12 Gruppen: 112 böse, 45 gültig.
     - Sollwerte: GELADEN 45, M-7 96, M-23 13, M-3 2, M-4 1.
     - Stufen: LESESTELLE 3, VORPRUEFUNG 90, DEKODIERER 19, KEINE 45.
     - 33 Leckstellen (Metadaten-Teil), 200 Zufallsbilder mit der Startzahl `20261215L`.

     Die Mindestzahlen aus Kap. 10 (≥ 40 böse Dateien; ≥ 30 Leckstellen zusammen mit T-4) sind erreicht.
- **N-6 Verbindliche Ergänzung von D-20 für T-6 (Kap. 8.2, 8.3, 16 G-115; `messung-t3.txt` 3a, 5a, 5b).** Für die
  folgenden Fälle liest der JDK-Leser ohne Warnung, oder der eingefrorene Prüfstand verlangt die Ablehnung in der
  Vorprüfung. Die Vorprüfung muss sie darum selbst durchsetzen:
  1. **DQT-Genauigkeit nur 8 Bit:** An jedem Tabellenanfang eines DQT-Abschnitts (Byte 0, 65, 130, …) müssen die oberen
     vier Bit (Pq) 0 sein, sonst M-7 (`dqt-16-bit-genauigkeit`). Die unteren vier Bit (Tq) prüft die Vorprüfung
     **nicht**: `dqt-tabellennummer-4` (Pq 0, Tq 4) trägt die Stufe DEKODIERER und muss die Vorprüfung bestehen.
  2. **PNG-Blocktyp nur aus vier ASCII-Buchstaben** (`A`–`Z`, `a`–`z`), auch bei Nebenblöcken, die verworfen werden,
     sonst M-7 (`blocktyp-mit-ziffer`, Typ `tE1t`; der JDK-Leser liest die Datei ohne Warnung).
  3. **`tRNS` nur bei passendem Farbtyp:** bei Farbtyp 4 und 6 nie, sonst M-7 (`trns-farbtyp-4`, `trns-farbtyp-6`).
     Die übrigen `tRNS`-Regeln aus D-20 bleiben.
  4. **`IHDR`-Länge genau 13**, sonst M-7 (`ihdr-laenge-14`).
  5. **Breite oder Höhe ≥ 2^31 → M-23**, nicht M-7. Die Vorprüfung liest die Maße als vorzeichenlose 32-Bit-Zahl, nie
     als negative Zahl (`png-breite-2hoch31`, `png-hoehe-2hoch31`). Breite oder Höhe 0 bleibt M-7.
  6. **PNG-CRC-32 jedes Blocks selbst prüfen** (D-20 bleibt). Gemessen: Der JDK-Leser prüft keine CRC (4 von 4 Dateien
     mit falscher Prüfsumme gelesen, V-11 bestätigt).
  7. **`EOI` ist bei JPEG Pflicht** (D-20 bleibt). Gemessen: Ohne `EOI`, und auch nach Abschneiden bei 60 Prozent der
     Entropiedaten, liefert der JDK-Leser das ganze Bild und meldet nur Warnungen.
  8. **Keine weiteren Inhaltsprüfungen in der Vorprüfung:** DHT, DQT außer Pq, Abtastfaktoren, SOS-Köpfe,
     Ss/Se/Ah/Al und DRI prüft die Vorprüfung nicht. Die 19 Dateien der Stufe DEKODIERER müssen die Vorprüfung
     bestehen (Test von T-6, Kap. 14).

  Die Prüfreihenfolge in Kap. 8.2 bleibt. Wo sich ein Sollwert nur durch die Reihenfolge ergibt, entscheidet der
  eingefrorene Prüfstand. Ein Widerspruch zu ihm ändert das Produkt, nie den Prüfstand.
- **N-7 Verbindliche Ergänzung von D-21 und Kap. 9 für T-7.**
  1. **Jede Warnung des Lesers → M-7** (D-21 bleibt). Bei `dri-ohne-rst-marker`, `dri-falsche-rst-folge` und
     `progressiv-verfeinerung-ah-passt-nicht` ist der Warnungs-Listener die einzige Sperre: Der Leser liefert dort das
     ganze Bild mit genau einer Warnung. `BildDekodiererTest` prüft diese drei Dateien einzeln.
  2. **`ImageIO.setUseCache(false)`** wird vor dem ersten Strom gesetzt, zusätzlich zur Regel „nur
     `MemoryCacheImageInputStream`“. Gemessen: In der Voreinstellung des JDK (`useCache = true`, Temp-Ordner) legt
     `createImageInputStream` sofort eine Datei im Temp-Ordner an. Die Einstellung gilt für den ganzen Prozess und nur
     in die sichere Richtung (nur Speicher).
  3. **Kap. 9, `BildDekodiererWaechterTest`, geändert mit Begründung:** Statt „`setUseCache` verboten“ gilt:
     - In `BildDekodierer.java` steht genau einmal `ImageIO.setUseCache(false)`.
     - `setUseCache(true)`, `setCacheDirectory`, `FileCacheImageInputStream`, `createImageInputStream` und
       `ImageIO.read` bleiben verboten.
- **N-8 Entscheidung: `APP14` mit Nutzlast ungleich 12 Byte (D-20; `messung-t3.txt` 5b Nr. 6; T-6).**
  1. Nennt der `SOF` **3 Komponenten** und hat die Datei einen `APP14`-Abschnitt, dessen Nutzlast mit `Adobe` beginnt
     und nicht genau 12 Byte lang ist: **M-7**.
  2. Bei **1 Komponente** entfällt jedes `APP14` wie bisher. Das deckt das eingefrorene `jpeg-app14-nutzlast-14`
     (Graubild, GELADEN).
  3. Ein `APP14` ohne die Kennung `Adobe` entfällt wie jedes andere `APPn`.
  4. Weil die Komponentenzahl erst mit dem `SOF` bekannt ist, entscheidet die Vorprüfung nach dem Abschnittsgang.
  5. Der Prüfstand hat dafür keine Datei und bleibt unverändert. `JpegPruefungTest` baut eigene Dateien in der
     Testklasse: 3 Komponenten mit 14 Byte → M-7, mit 12 Byte → geladen, 1 Komponente mit 14 Byte → geladen.

  Begründung: Lässt man den Abschnitt fallen, kann ein RGB-Bild anders gelesen werden als die Originaldatei (Grundsatz
  D-20: anders gelesen → abgelehnt). Die Adobe-Form hat genau 12 Byte. Fehlalarme sind darum nach Vermutung des
  architect selten; gemessen wird das in T-13 und im Probelauf B-2.
- **N-9 Sollwert-Korrekturen (Kap. 8.3, AK-38).**
  1. Kap. 8.3, Zeile „Viele kleine Blöcke / Abschnitte“, neu:
     - `eine-million-bloecke` (12 MB) ist größer als 10 MiB → **M-4 (Stufe LESESTELLE)**, abgelehnt vor jedem Lesen.
     - Die Blockzahl-Grenze `MAX_BLOECKE` prüft **`bloecke-800000`** (9,6 MB) → M-7 ≤ 30 s.
     - `jpeg-100000-marker` bleibt unverändert.

     AK-38 ist mit `bloecke-800000` erfüllt (A-T3-1).
  2. `adam7-5000x5000`: Sollwert **GELADEN**, das Feld `auchErlaubt` = M-21 (nur bei dieser Datei, A-T3-2). Die Tests ab
     T-7 und T-9 werten M-21 hier nicht als Fehler. Ein Speicherfehler (`OutOfMemoryError`) bleibt ein Fehler.
- **N-10 Weitere Abweichungen aus T-3 (Kap. 9, 10).**
  1. Die Stufe EINORDNUNG kommt erst ab T-4 vor (A-T3-3).
  2. **Kap. 9, Ergänzung zu `BildDekodiererWaechterTest`:** Die einzigen Testquellen mit `javax.imageio` sind
     `JdkLeser` und `JdkLeserMessungTest`, dazu ab T-4 `PruefbildMaler` (JDK-Schreiber, D-29). `BildBaukasten*`,
     `BildBaukastenSelbstpruefungTest` und die Dateien der bösen Bilder importieren es nicht (A-T3-4).
  3. **Leckstellen:** Stelle 32 (Text zwischen zwei `IDAT`) hat den Sollwert ABGELEHNT (D-20: `IDAT` lückenlos). Die
     Pixel-Marke im Vorschaubild, der Pixeltext sowie Datei-, Ordner- und Zielname kommen mit T-4 bzw. dem Produkt
     (Marken ab 101) (A-T3-5).
  4. Der Lauf mit 1 GiB Heap übergibt `-DargLine=-Xmx1g` auf der Kommandozeile; die `pom.xml` bleibt ohne `argLine`
     (A-T3-6).
  5. Einmal wurde eine Messdatei mit `cp` innerhalb von `target/datei-messung` kopiert (A-T3-7). Ohne Folge.
- **N-11 Messwerte (V-11, V-12, F-13).** V-11 ist bestätigt (N-6 Nr. 6 und 7, N-7 Nr. 2).

  V-12, Dekodier-Teil: 25 MP dekodieren und in Graustufen wandeln passt in 1 GiB Heap.
  - Bei 16 Bit RGBA liegt die Spitze bei 579–604 MiB (die Messdatei mit 190 MiB liegt dabei selbst im Speicher).
  - Sonst liegt die Spitze bei höchstens 173 MiB.
  - Es gab keinen `OutOfMemoryError`.

  `MAX_PIXEL` bleibt 25 000 000; F-13 ist bisher nicht ausgelöst. **Nicht gemessen:** der native Speicher von Tesseract
  und die Vergrößerung um den Faktor `f`. Beides misst T-5 (V-12, Erkennungs-Teil); erst danach ist F-13 entschieden.
- **N-12 Nicht geprüft nach T-1 und T-3 (Kap. 17).**
  1. dependency-check (nicht ausgeführt).
  2. Lizenzen von Tess4J, JNA und den DLLs des festen Ortes.
  3. Passung von Tess4J 5.22.0 zu Tesseract 5.4.0 und Java 21.

  Alle drei gehören zu T-2 (AK-51, AK-52) bzw. zu Kap. 17. Dazu kommen aus `messung-t3.txt`: Läufe mit dem Produkt und
  Zeitverhalten der Vorprüfung.

### Eintrag der Hauptsitzung: Ergebnis der qa zu T-3 (15.12.2026)

- **qa: PASS**, keine Mängel. Voller sauberer Lauf, BUILD SUCCESS, 1:20 h.
- Testzahlen: core 8339 (1 Fehlschlag, 2 übersprungen), io 2067 (15 übersprungen; +18 gegenüber T-1), vault 360,
  ui 1317 (6), app 368, IT 76 (17). Der eine Fehlschlag ist der erlaubte `LaufzeitUnterLastTest`; einzeln
  nachgelaufen 2 Tests grün.
- Wächter in ui und app mit den neuen Testquellen grün (`PdfBibliothekWaechterTest` 6, `TestdatenWaechterTest` 3 + 3,
  `ZeilenlaengeTest` 6, `QuelltextWaechterTest` 72); core `TestdatenSynthetischTest` 51 grün.
- `JdkLeserMessungTest` im vollen Lauf 10,15 s; Spitzen-Heap höchstens 625 MiB (png-rgba-16, 25 MP).
- AK-76 (Teil Bytes), AK-77, AK-78 erfüllt. Der Importtest zu AK-78 steht in `BildBaukastenSelbstpruefungTest`
  (Liste `VERBOTEN`); die qa hatte ihn nicht zugeordnet, die Hauptsitzung hat die Stelle nachgelesen.
- Nach dem Lauf: `bild-zwischenspeicher` leer, kein `.pdfbox.cache`, kein Produktcode und keine pom geändert.
- Nicht geprüft von der qa: Rot-Proben am Siegel nicht wiederholt; Siegel nicht in getrennten JVMs neu gebildet;
  „keine Programmangabe, kein Zeitstempel, keine Auflösungsangabe“ nur über Wächter und Selbstprüfung gestützt.
- Commit `ce65d1a`, Tag `bild-t3-pruefstand`.

**Nach T-2 (15.12.2026).** Grundlage: `messung-t2.txt` (Abschnitte 0 bis 10) und die Testhilfen `TessCApi` und
`TesseractProbe` (io-Testbaum `bild/`). Es gilt dieselbe Entscheidungsregel wie oben. N-13 bis N-24 gehen dem Text
davor vor, wo beide sich widersprechen.

- **N-13 T-2 abgenommen (Kap. 14 T-2).** Commit `e9b2369`, Tag `bild-t2-bibliotheken`, 3 Engineer-Durchläufe.
  D3: reviewer PASS, security PASS (höchste Schwere niedrig). qa PASS mit vollem Lauf: core 8339 (mit dem einen
  erlaubten Fehlschlag), io 2081, vault 360, ui 1317, app 371, IT 89. Kein Tesseract-Test wurde übersprungen.
  Abweichungen A-T2-1 bis A-T2-6 laut `messung-t2.txt` Abschnitt 10. Die Folgen stehen in N-14 bis N-24.
  **qa-Hinweis, nicht nachgebessert:** `messung-t2.txt` nennt `TesseractWegAMessungTest` mit 4 Tests (zusammen 22).
  Tatsächlich sind es 5 Tests (zusammen 23). Maßgeblich ist der Lauf.
- **N-14 Weg B ist festgelegt (D-23, Kap. 12, 13, 18 A-3; `messung-t2.txt` 3).**
  1. **Ergebnis:** Weg A braucht `lept4j` (samt jnaerator-Laufzeit), `slf4j-api`, `commons-io` und `jboss-vfs`. Alle
     sind nach N-1 ausgeschlossen, Weg A ist also nicht nutzbar. Weg B braucht nur JNA. Die Einzelfrage nach N-1 Nr. 1
     entfällt, Weg C (Java 25) wird nicht gebraucht.
  2. **D-23:** Es gilt nur Weg B. Der Absatz „Drei Wege“ ist erledigt. `TesseractAnbindung.java` enthält eine eigene,
     paketinterne JNA-Deklaration der C-Funktionen, **nur** der Funktionen, die T-8 aufruft (N-15). Keine Funktion wird
     auf Vorrat deklariert; `TessCApi` bleibt Testcode und wird nicht ins Produkt kopiert. Die Obergrenze von 400 Zeilen
     gilt einschließlich der Deklaration.
  3. **Kap. 12.1:** `jna` 5.19.1, Lizenz „Apache-2.0 OR LGPL-2.1-or-later“, gewählt ist Apache-2.0. Es ist die einzige
     neue Laufzeitbibliothek, in `skillshield-io` mit Scope `compile`. `tess4j` 5.22.0 kommt **nicht** ins Produkt;
     bis zu F-20 steht es nur im Test-Scope von io (A-T2-1). Die übrigen acht Pakete aus der POM von Tess4J sind im
     Parent ausgeschlossen (V-1 belegt).
  4. **Positivlisten (Enforcer) in ui und app:** genau `net.java.dev.jna:jna` (A-T2-2). N-3 Nr. 1 („`tess4j` und `jna`“)
     ist damit ersetzt.
  5. **D-31, Lizenzen:** In der JAR liegen JNA-`LICENSE` und `AL2.0`, byte-gleich (`JarLizenzenIT`); `LGPL2.1` bleibt
     weg. Für Tess4J gibt es keine Lizenzkopie (A-T2-3; sein JAR enthält auch keine). Der Shade-Filter
     `com/sun/jna/*/*jnidispatch*` hält alle nativen Dateien aus der JAR (`TexterkennungJarIT`). **T-14:** Anleitung und
     README nennen JNA mit Apache-2.0 und den Ort der Lizenztexte in der JAR. Der Auslieferungsordner bekommt keine
     Lizenzdatei für JNA; Ausnahme: F-19 Weg (b), dann gilt N-19.
  6. **Kap. 9, Wächter:**
     - `BildBibliothekWaechterTest` (T-8): `com.sun.jna` steht in Hauptquellen nur in `bild/TesseractAnbindung.java`.
       `net.sourceforge.tess4j` und `net.sourceforge.lept4j` stehen in **keiner** Hauptquelle.
     - Testquellen mit diesen Namen stehen in einer benannten Liste. T-8 ermittelt die Liste per Suche; es sind die
       T-2-Hilfen, darunter `TessCApi`, `TesseractProbe` und `TesseractVorabMessungTest`, dazu `WegAProbe` und
       `TesseractWegAMessungTest` nur, solange F-20 nicht entschieden ist.
     - `TesseractWaechterTest`: Die Verbote bleiben (auch `new Tesseract`, `LoadLibs`, `doOCR`). Die Pflichten aus
       N-15 kommen hinzu.
  7. **Kap. 18 A-3** heißt jetzt: kein Tess4J im Produkt, zusätzlich JNA (F-10).
- **N-15 Pflichten für T-8 aus den Messungen (D-23, Kap. 9; `messung-t2.txt` 4 bis 6, 9; A-T2-6).**
  1. **Vier feste JNA-Eigenschaften** als Konstanten in der Halteklasse, gesetzt **bevor** die erste JNA-Klasse lädt:
     `jna.boot.library.path` = Ort von `jnidispatch.dll` (nach F-19), `jna.nosys=true`, `jna.noclasspath=true`,
     `jna.nounpack=true`. Gemessen: Ohne sie entpackt JNA in den Temp-Ordner; mit ihnen bleibt Temp leer, und eine
     Vorgabe von außen wird überschrieben. Fehlt die Datei, wirft JNA `UnsatisfiedLinkError`, im Produkt → M-24.
  2. **Laden:** `libtesseract-5.dll` mit absolutem Pfad. Windows findet die abhängigen DLLs in deren Ordner (V-4);
     ein Vorladen ist nicht nötig.
  3. **Reihenfolge je Bild:**
     1. `TessBaseAPICreate`
     2. `TessBaseAPISetVariable("debug_file", "NUL")`, **vor** dem Initialisieren
     3. `TessBaseAPIInit4` mit dem Modellordner als `datapath` und genau `deu+eng`
     4. Abgleich der geladenen Sprachen (Nr. 4)
     5. Seitenaufteilung (aus T-5)
     6. `TessBaseAPISetImage` (1 Byte je Pixel, Zeilenlänge = Breite)
     7. **danach** `TessBaseAPISetSourceResolution(AUFLOESUNG_DPI)`. Andersherum wirkt es nicht und schreibt auf den
        Fehlerstrom (V-6).
     8. Monitor mit `TessMonitorSetDeadlineMSecs` (Rest der Frist, mindestens 1 ms)
     9. `TessBaseAPIRecognize`
     10. `TessBaseAPIGetUTF8Text` und `TessBaseAPIGetTsvText(h, 0)`
  4. **Fehlendes Modell meldet 0:** Init mit nur `eng` und `deu+eng` liefert 0 und lädt nur `eng`. Pflicht sind darum
     **beide** Prüfungen:
     - die Dateiprüfung vorab (D-23 Nr. 2, M-25);
     - der Abgleich von `TessBaseAPIGetLoadedLanguagesAsVector` mit genau der Menge {`deu`, `eng`}. Bei einer
       Abweichung kommt M-25 mit der fehlenden Sprache in `zahl`; es wird nie mit einer Sprache weitergemacht (D-7).

     Der Abgleich ist bibliotheksfreie Logik und kommt darum nach D-19 nicht in `TesseractAnbindung`. Er steht als
     statische Methode in einer neuen kleinen paketinternen Klasse `bild/SprachPruefung`. `SprachPruefungTest` prüft
     {deu, eng}, {eng, deu}, {eng}, {deu}, leer, {deu, eng, osd} und doppelte Einträge. Init ≠ 0 (gemessen: leerer
     Ordner, Text statt Modell, 0 Byte, abgeschnittenes Modell; jeweils −1 ohne Ausnahme) → Einzelversuche nach D-23
     Nr. 4 → M-25.
  5. **Rückgabe ≠ 0 bei `Recognize` → M-21.** Text und TSV werden dann **nicht abgerufen**. Gemessen: Bei
     abgelaufener Frist liefert Tesseract −1 und trotzdem einen Teiltext; der Teiltext darf nie benutzt werden. Die
     äußere Frist des Fadens (D-24) bleibt zusätzlich bestehen.
  6. **TSV-Funktion** heißt `TessBaseAPIGetTsvText` (`GetTSVText` gibt es in 5.4 nicht). Die Ausgabe hat **keine
     Kopfzeile**; die erste Zeile ist die Seite (Stufe 1). Wortzeilen haben Stufe 5 und 12 Spalten: Spalte 11 ist die
     Sicherheit, Spalte 12 der Text, Spalte 5 die Zeile. `TsvLeser` erwartet keine Kopfzeile. Eine Zeile mit anderem
     Aufbau ergibt M-27.
  7. **Freigabe im `finally`:** `TessDeleteText` für beide Texte, `TessDeleteTextArray` für die Sprachliste,
     `TessMonitorDelete`, `TessBaseAPIEnd`, `TessBaseAPIDelete`. Der native Bildpuffer wird vor der Freigabe mit
     Nullen überschrieben (er enthält Grauwerte, also möglichen Klartext).
  8. **`TesseractWaechterTest`, Pflichten zusätzlich:**
     - die vier Eigenschaften als Konstanten (sonst bleibt `System.setProperty` verboten);
     - `debug_file`;
     - `TessBaseAPIGetTsvText`;
     - der Aufruf von `SprachPruefung`;
     - die Abfolge `SetImage` vor `SetSourceResolution` in der Quelle.
  9. **Tests:**
     - [L]: Ort fehlt, `jnidispatch.dll` fehlt → M-24, ohne Spur im Temp-Ordner.
     - [T]: Ordner nur mit `eng` → M-25 (`deu`); Frist 50 ms an einem großen Prüfbild → M-21, kein Text im Ergebnis;
       Grundaufruf ohne Zeile auf dem Fehlerstrom.
     - Bis F-19 entschieden ist, laden [T]-Tests `jnidispatch.dll` aus der Kopie unter `target` (N-19 Nr. 4).
- **N-16 Manipuliertes Sprachmodell: Befund, Verhältnis zu G-113 (S-1, AK-59, F-6; `messung-t2.txt` 9).**
  1. **Befund:** In je einer Kopie von `deu` und `eng` wurden 4 096 Byte mit `0xFF` überschrieben. Beide beendeten die
     JVM mit `0xC0000374` (Heap-Korruption), ohne Java-Ausnahme und ohne Spur. Abgeschnittene Modelle führen dagegen
     nur zu Init −1.
  2. **Verhältnis zu G-113:** G-113 nimmt an, dass ein Absturz des nativen Teils das Programm beendet, und bleibt
     angenommen. G-113 deckt aber **nicht** den Fall, dass ein Benutzerkonto oder ein Programm unter diesem Konto ein
     Modell oder eine DLL des festen Ortes verändern kann. Das ist ein Angriffsweg in den Prozess (Heap-Korruption ist
     die Vorstufe einer Ausnutzung; ob hier eine möglich ist, wurde nicht untersucht). Gegenmittel sind die Dateirechte
     (nur Administratoren und SYSTEM dürfen schreiben) und F-18. F-6 (Prüfsumme vor dem Laden) bleibt „nein“: Dafür
     müsste das Programm den Inhalt lesen (AK-53), und jede neue Tesseract-Version bräuchte eine neue Programmversion.
  3. **Prüf-PC:** `deu.traineddata` ist für das Benutzerkonto schreibbar (Vollzugriff über ERSTELLER-BESITZER, weil
     die Datei vom Nutzer selbst abgelegt wurde). Die übrigen gemessenen Dateien und die Ordner sind es nicht. Die
     übrigen DLLs wurden nicht einzeln geprüft. Die Rechte hat T-2 nicht geändert. **Die Rechte müssen spätestens vor
     T-13 korrigiert sein.** Wird F-18 mit „ja“ entschieden, schon vor den [T]-Läufen von T-8, sonst lehnt das Produkt
     dort zu Recht mit M-25 ab. Die Korrektur entscheidet und veranlasst der Nutzer.
- **N-17 F-18: Rechteprüfung im Produkt (Vorschlag der security; Entscheidung des Nutzers vor T-8).**
  1. **Vorschlag:** In der Verfügbarkeitsprüfung (D-23, Kap. 8.2 Schritt 6) wird nur über Dateiattribute geprüft, nie
     über den Inhalt (AK-53), und zwar **vor** jedem Laden nativer Dateien:
     - Ist der feste Ort, `libtesseract-5.dll` oder `jnidispatch.dll` (an ihrem Ort nach F-19) für den angemeldeten
       Benutzer schreibbar → **M-24**.
     - Ist `tessdata`, `deu.traineddata` oder `eng.traineddata` schreibbar → **M-25** mit der Sprache in `zahl`
       (bei `tessdata` 3).

     Mittel: `Files.isWritable`. `LeseStellenTest` und `TesseractWaechterTest` bekommen dafür eine eng benannte
     Ausnahme (nur dieser Aufruf, nur in `TesseractAnbindung`). Kein Schalter, keine Einstellung, kein Umgehungsweg
     (A-9).
  2. **Grenze:** Die 25 abhängigen DLLs (`libleptonica-6.dll` usw.) prüft das Produkt nicht einzeln; das ist eine
     feste Namensliste, die sich mit jeder Tesseract-Version ändert. Sie deckt die IT-Anleitung ab (N-21). Dafür gibt
     es eine neue bekannte Grenze, Nummer in T-14 (Vorschlag G-120).
  3. **Fehlalarm-Risiko:**
     - Auf Rechnern ohne Rechtepflege lehnt das Produkt jedes Bild mit M-24 oder M-25 ab. Text-, Office- und PDF-Dateien
       sind nicht betroffen.
     - Bei Konten, die immer schreiben dürfen (Programm mit erhöhten Rechten gestartet, Benutzerkontensteuerung
       abgeschaltet, Konto mit Vollzugriff auf den Ordner), lehnt es ebenfalls ab, obwohl die IT alles richtig
       eingerichtet hat.
     - Ob `Files.isWritable` unter Windows bei einem normalen, nicht erhöhten Administratorenkonto „nicht schreibbar“
       meldet, ist nicht gemessen (T-8 misst es).
  4. **Empfehlung: ja**, als Teil von T-8. Begründung: Ein schreibbares Modell ist ein belegter Weg zur Heap-Korruption
     im Programm, und die Prüfung kostet nur Attributabfragen. Eine Fehlablehnung ist sichtbar und von der IT behebbar;
     ein manipuliertes Modell ist es nicht. Die Meldung nennt keinen Pfad.
  5. **Auftrag an T-6, in jedem Fall:** Die Texte von M-24 und M-25 werden ursachenneutral geschrieben (sinngemäß
     „nicht vollständig oder nicht geschützt eingerichtet; bitte an die IT wenden“). Dann ändert F-18 keinen Text.
  6. **Tests bei „ja“ (T-8, [L]):**
     - Im `@TempDir` über den paketinternen Konstruktor: schreibbare Programmbibliothek → M-24, schreibbares Modell
       → M-25 mit der richtigen `zahl`, schreibgeschützt → weiter zur nächsten Prüfung.
     - Rechte werden über `DosFileAttributeView` bzw. `AclFileAttributeView` gesetzt. Ob das ohne Administratorrechte
       geht, misst T-8; sonst sind diese Fälle „nicht geprüft“ und gehen an die Hauptsitzung.
     - Dazu eine [T]-Prüfung am festen Ort, nachdem die Rechte korrigiert sind (N-16 Nr. 3).
  7. **Bei „nein“:** Der Schutz liegt allein bei den Rechten (IT-Anleitung, N-21), und die Grenze aus Nr. 2 umfasst
     dann alle Dateien des Ortes.
- **N-18 Wegfall der offenen Fragen zu Tess4J (Kap. 13, 17).** Die Passung von Tess4J 5.22.0 zu Tesseract 5.4.0 und zu
  Java 21 (N-2 Nr. 5, N-12 Nr. 3) **entfällt**, weil Tess4J nicht ins Produkt kommt. Gemessen ist die Passung von
  JNA 5.19.1 zu Tesseract v5.4.0.20240606 und Temurin 21.0.13.
  - V-2 ist am Bytecode belegt, aber nicht im Lauf gemessen; ohne Belang für Weg B.
  - V-3, V-4, V-5 (Namensabweichung, N-15 Nr. 6), V-6 und V-7 sind bestätigt.
  - V-10: Keine Klasse aus `net.sourceforge.*` wurde geladen.
  - V-13: Lizenzen belegt (N-14).
  - V-9: Es gibt keine `libcurl`-DLL und keine `jnidispatch.dll`. 26 DLLs des Ortes werden geladen, kein neues
    Netzwerkmodul.
- **N-19 F-19: Ort von `jnidispatch.dll` (Halt nach N-3 Nr. 4; Entscheidung des Nutzers vor T-8).** Die Datei fehlt am
  festen Ort. Benötigt wird `com/sun/jna/win32-x86-64/jnidispatch.dll` aus `jna-5.19.1.jar`, 273 408 Byte, SHA-256
  `5a7ff949f6d93d86491eb5b26b1cfc60051168a60622650224b89995ac420023`.
  1. **Weg (a): Die IT legt die Datei an den festen Ort** `C:\Program Files\Tesseract-OCR\`, im selben Schritt wie die
     Installation von Tesseract und die Rechteprüfung. Folgen:
     - `PaketInhaltIT` bleibt bei zehn Dateien.
     - T-8: `jna.boot.library.path` ist die vorhandene Ortskonstante.
     - T-12: `BildLadeortIT` [T] braucht die Datei am festen Ort.
     - T-14: Die IT-Anleitung nennt Herkunft, Größe, SHA-256 und einen Kopier- und Prüfbefehl.

     Ein Handgriff je Rechner bleibt. Er fällt aber in den Installationsschritt, den es nach F-4 ohnehin gibt. Bei einer
     neuen JNA-Version muss die IT die Datei tauschen.
  2. **Weg (b): Auslieferung neben der JAR als elfte Datei.** Folgen:
     - `PaketInhaltIT`: Positivliste 10 → 11 (`jnidispatch.dll`), Stolperdraht `assertEquals(10, …)` → 11, Prüfung der
       SHA-256 der Datei im Paket.
     - Bauplan: ein Schritt, der die Datei aus dem JNA-JAR ins Paket kopiert. Das ist nur Konfiguration vorhandener
       Plugins; ob es ohne neues Plugin geht, ist nicht geprüft. Sonst Halt.
     - T-8: Der Ort wird zur Laufzeit aus dem Ort der eigenen JAR abgeleitet. Das ist eine neue, eng benannte
       Ausnahme im Wächter („kein Teil des Ortes aus Umgebung, Eigenschaft oder Datei“ gilt weiter).
     - Pflicht ist dann die Rechteprüfung des Auslieferungsordners und der Datei (wie N-17, → M-24). **Ohne F-18 ist
       Weg (b) nicht zulässig:** Liegt der Ordner zum Beispiel auf dem Desktop oder im Profil, kann der Benutzer die
       native Datei austauschen.
     - T-12: Ladeort-Test mit einer Falle im Arbeitsordner; Start aus einem schreibbaren Ordner → M-24.
     - T-14: Anleitung „Auslieferungsordner nur lesbar ablegen“, Lizenzhinweis für die DLL (JNA, Apache-2.0).
  3. **Empfehlung: Weg (a).** Er ist kleiner, braucht keine neue Ausnahme im Wächter und keinen Bauschritt, und die
     Datei liegt im selben, ohnehin geschützten Ordner wie Tesseract. Weg (b) spart der IT einen Handgriff, verlagert
     den Schutz aber auf einen Ordner, den das Programm nicht kontrolliert, und macht F-18 zur Pflicht.
  4. **Bis zur Entscheidung (T-4 bis T-7)** laden Tests die byte-gleiche Kopie unter `target` bzw. im `@TempDir` wie in
     T-2. Nach `C:\Program Files` wird nichts geschrieben.
- **N-20 F-20: Tess4J aus dem Test-Scope entfernen (Entscheidung zusammen mit F-18 und F-19).** Empfehlung: **ja, in
  T-8.** Entfernt werden:
  - das Dependency `tess4j` im io-POM;
  - der Eintrag und die acht Ausschlüsse im Parent;
  - `TesseractWegAMessungTest` (5 Tests) und `WegAProbe`.

  Begründung: kleiner und einfacher. Es bleibt keine ungenutzte zweite Kopie von Tesseract (`libtesseract555.dll`,
  Modelle) im Testklassenpfad, und der Wächter in N-14 Nr. 6 braucht keine Ausnahme für `net.sourceforge`. Das
  Ergebnis „Weg A nicht nutzbar“ bleibt in `messung-t2.txt` belegt. `TexterkennungKlassenpfadTest` und
  `TexterkennungJarIT` bleiben unverändert. **Abweichung von Kap. 11** („Kein Test entfällt“): Es entfällt nur die
  Messung eines verworfenen Weges, kein Schutz- oder Bestandstest. Im Bericht von T-8 einzeln nennen. Bei „nein“
  bleibt A-T2-1 bestehen.
- **N-21 Aufträge an T-12 und T-14 (Kap. 14, 17; `messung-t2.txt` 2, 8).**
  1. **T-12:**
     - eine **echte OpenSSL-Falle**: `openssl.cnf` im Fallenordner, die ein Provider- oder Engine-Modul aus dem
       Fallenordner laden will, angesteuert über `OPENSSL_CONF`, `OPENSSL_MODULES`, `OPENSSL_ENGINES`. Gefordert: kein
       Modul aus dem Fallenordner geladen, keine Spur. Schlägt die Falle an: Halt und Meldung an die Hauptsitzung.
     - **alle Fallen aus T-2 mit dem Produkt** wiederholen, statt mit `TesseractProbe`: Umgebung, Eigenschaften,
       Arbeitsordner.
  2. **T-12 und T-14, Windows-Absturzberichte (WER):** `-XX:ErrorFile=NUL` und `-XX:-CreateCoredumpOnCrash` stehen
     schon in `SkillShield.cmd`. Ein Bericht von Windows nach Heap-Korruption läuft daran vorbei und kann
     Speicherinhalt, also Klartext, enthalten. T-12 sucht nach einem erzwungenen Absturz (Modell aus N-16) auch
     außerhalb von Heim, Temp und Fallenordner, zum Beispiel unter `ProgramData`. Findet T-12 nichts, steht dort „nicht
     gefunden“, nicht „ausgeschlossen“. T-14 schreibt eine IT-Vorgabe: WER-Berichte für `javaw.exe` abschalten oder
     bewusst zulassen.
  3. **T-14, IT-Anleitung:** Rechte des festen Ortes (Ordner, alle DLLs, `tessdata`, Modelle, `jnidispatch.dll`
     dürfen für Benutzerkonten nicht schreibbar sein; Prüfbefehl mit `icacls`), SHA-256 der Dateien aus
     `messung-t2.txt`, Schritt zu F-19, Hinweis zu G-113.
  4. **F-17 bleibt zur Hälfte bestätigt.** Auf Java-Ebene gemessen: keine Namensauflösung, keine Proxy-Auswahl, kein
     Kindprozess, kein neues Netzwerkmodul. `libtesseract-5.dll` nennt `ws2_32`. Nicht geprüft sind Importtabellen
     und Netzverkehr; das bleibt bei der security (AK-56 [Prüfer]).
- **N-22 Aufträge an T-4 und T-5 wegen Weg B (Kap. 10, 14).**
  1. **T-4:** Der Task ruft Tesseract nicht auf, und Kap. 10 und 14 nennen dort keine Tess4J-Klasse. **Keine Änderung
     am Inhalt.** Auftrag: Die neuen Testquellen importieren weder `com.sun.jna` noch `net.sourceforge`. Die Liste der
     Testquellen mit `javax.imageio` folgt N-10 Nr. 2.
  2. **T-5:** `bild/OcrMessHilfe` ruft Tesseract **nur** über `TessCApi` und `TesseractProbe` auf (Weg B), nie über
     Tess4J-Klassen. Pflichten:
     - die vier Eigenschaften über `TesseractProbe.jnaEinstellen` mit der Kopie unter `target`;
     - Aufrufreihenfolge und `debug_file` wie N-15 Nr. 3;
     - Init ≠ 0 und `Recognize` ≠ 0 gelten als Fehlschlag der Messung, ohne Teiltext;
     - Abgleich der geladenen Sprachen mit {deu, eng} vor jeder Messung.

     Werden für die Einstellungen (Wörterbücher, Engine-Art) weitere C-Funktionen oder Init-Variablen gebraucht,
     erweitert T-5 nur `TessCApi` (Testcode). Welche Einstellungen nur beim Initialisieren wirken, misst T-5. Der
     native Speicher bei 25 MP (V-12, Erkennungs-Teil) wird über die Prozessebene gemessen, nicht über den Heap.
- **N-23 Nicht geprüft nach T-2 (Kap. 17; `messung-t2.txt` 8).**
  - dependency-check (nicht ausgeführt). Sicherheitslücken von JNA 5.19.1, Tesseract 5.4.0, Leptonica 1.84.1 und den
    DLLs des Ortes (AK-52: „nicht geprüft“, nicht „unbedenklich“).
  - Prüfsummen unabhängig von Maven Central (offline nicht vergleichbar).
  - Importtabellen und Netzverkehr der DLLs; Dateizugriffe nativer Teile.
  - Rechte der übrigen DLLs einzeln; Mitgliedschaft des Kontos bei den Administratoren; andere Rechner.
  - WER außerhalb der gemessenen Ordner.
  - Ob OpenSSL über Umgebungsvariablen etwas nachlädt (nur leere Variablen gesetzt).
  - Viele Bilder, parallele Läufe, Mehrkern-Einfluss (V-8), Speicher von Tesseract (T-5).

  **Entfallen:** Passung Tess4J ↔ Tesseract ↔ Java 21 (N-18).
- **N-24 Entscheidungen des Nutzers vor T-8 (Kap. 20, Ergänzung).** F-18 Rechteprüfung (Empfehlung ja), F-19 Ort von
  `jnidispatch.dll` (Empfehlung Weg (a)), F-20 Tess4J entfernen (Empfehlung ja), dazu die Korrektur der Rechte von
  `deu.traineddata` auf dem Prüf-PC (N-16 Nr. 3). Die Hauptsitzung legt sie spätestens beim Zwischenhalt nach T-5 vor.
  T-4 bis T-7 hängen nicht davon ab.
- **N-25 Vermutungen statt Messung in N-13 bis N-24.**
  1. N-17 Nr. 3: `Files.isWritable` wertet unter Windows die wirksamen Rechte aus und meldet bei einem nicht erhöhten
     Administratorenkonto „nicht schreibbar“ (Messung in T-8).
  2. N-17 Nr. 6: Rechte im `@TempDir` lassen sich ohne Administratorrechte auf „nicht schreibbar“ setzen.
  3. N-15 Nr. 7: Der native Bildpuffer von JNA lässt sich vor der Freigabe überschreiben und ausdrücklich freigeben
     (gemessen ist nur, dass Tesseract das Bild kopiert).
  4. N-15 Nr. 5: `Recognize` ≠ 0 kommt nur bei Frist oder Abbruch vor; gemessen ist nur die Frist, andere Ursachen
     sind ohne Messung M-21 zugeordnet.
  5. N-15 Nr. 6: Eine TSV-Zeile mit anderem Aufbau ist ein echter Fehler (M-27); gemessen sind nur Stufe, Spaltenzahl
     und die Spalten 5, 11 und 12.
  6. N-16 Nr. 2: ob die Heap-Korruption ausnutzbar ist (nicht untersucht).
  7. N-19 Nr. 2: ob Weg (b) ohne neues Build-Plugin geht; ob Auslieferungsordner in der Praxis schreibbar liegen.
  8. N-20: „Entfernbar ohne Folgen“ stammt aus A-T2-1; ein Lauf ohne Tess4J fand nicht statt.
  9. N-22 Nr. 2: dass manche Einstellungen nur beim Initialisieren wirken (Messung in T-5).
  10. N-21 Nr. 4: `ws2_32` in `libtesseract-5.dll` dient dem Lesen von Adressen; belegt ist nur die Zeichenfolge.

**Nachtrag nach T-4 (15.12.2026).** Grundlage: die T-4-Dateien im io-Testbaum `bild/` (`PruefbildMaler`,
`BildTestwerte`, `BildPositivKorpus`, `BildFehlalarmKorpus`, `BilderOhneText`, `ReferenzTicketBild`, `UmlautBilder`,
`TabellenBild`, `BildKorpusSaetze`, `BildKorpusSelbstpruefungTest`, `BildKorpusSiegelTest`, ergänzt `BildLeckStellen`),
der Bericht des engineers, die Prüfungen von reviewer und security und die Abnahme durch qa. Es gilt dieselbe
Entscheidungsregel wie oben. N-26 bis N-34 gehen dem Text davor vor, wo beide sich widersprechen.

- **N-26 T-4 abgenommen (Kap. 10, 14 T-4).** Commit `629c716`, Tag `bild-t4-pruefbilder`, 2 Engineer-Durchläufe.
  D1: reviewer FAIL, security PASS (niedrig). D2: reviewer PASS, security PASS (niedrig), qa PASS.
  1. **Voller Lauf der qa:** `mvn -B -o clean verify`, 1:22 h, BUILD SUCCESS. Testzahlen, in Klammern übersprungen:
     - core 8339 (2): ein erlaubter Fehlschlag `LaufzeitUnterLastTest`, einzeln 2 grün;
     - io 2095 (15), vault 360, ui 1317 (6), app 371, IT 89 (17).
  2. **Mengen (alle Vorgaben aus Kap. 10 erreicht):**
     - Positivkorpus: 44 Bilder mit 200 Marken in vier Fassungen (sauber, dunkel, klein, JPEG 75), je 44 Dateien.
       Je Typ 13 bis 27 Marken: BSNR 13, DBDIENST 13, EMAIL 14, HOST 27, IK 13, IP 14, KVNR 13, LANR 13, NAME 13,
       PASSWORT 13, PFAD 14, TELEFON 13, TOKEN 13, URL 14.
     - Fehlalarmkorpus: 48 Bilder, 768 Zeilen, 4 361 Wörter, 34 220 Zeichen, 0 Funde.
     - 20 Bilder ohne Text; Referenz-Ticket in den Fassungen A, B, C; 3 Umlaut-Bilder (deutsch, englisch, beide
       zusammen); 1 Tabellenbild; 13 Korpus-Sätze.
     - Pixel-Leckstellen 101 bis 110; mit den 33 Stellen aus T-3 sind es 43 Leckstellen (AK-61 verlangt mindestens 30).
  3. **Nicht geprüft** steht in N-34.
- **N-27 Abweichungen A-T4-1 bis A-T4-6 und ihre Bewertung (Kap. 9, 10, 11, D-29).**
  1. **A-T4-1: eigenes Siegel `BildKorpusSiegelTest`**, statt das Siegel aus T-3 zu erweitern. Das T-3-Siegel
     (`BildPruefstandSiegelTest`, 33 `leck:`-Zeilen) bleibt unverändert. **Angenommen.** So bleibt das eingefrorene
     Siegel aus T-3 unberührt. Folge: Kap. 11 („werden nie geändert“) gilt auch für `BildKorpusSiegelTest`. Schlägt es
     an, ändert sich das Produkt, nie der Prüfstand; lösen lässt es sich nur mit ausdrücklicher Freigabe des Nutzers.
  2. **A-T4-2: zusätzliche Hilfsklasse `BildTestwerte`** mit allen erfundenen Werten an einer Stelle. KV-Nummern
     werden zur Laufzeit nach den Bildungsregeln des Kerns zusammengesetzt. Rufnummern gibt es nur in den Formen
     `030 23125-NNN` und `0123 456 NNN`. **Angenommen.** Das hält den Testdaten-Wächter ein (keine Ziffernkette ab neun
     Stellen im Quelltext) und bündelt die Beispielpasswörter. Folge: Spätere Tasks nehmen ihre Bildwerte aus
     `BildTestwerte` und erfinden keine eigenen Wertquellen.
  3. **A-T4-3: KV-Kontextwort über Zeilenumbruch.** Im Positivkorpus steht nach jeder Marke eine Zeile ohne Ziffer,
     weil die KV-Erkenner ihr Kontextwort über einen Zeilenumbruch hinweg lesen. **Angenommen** für den Prüfstand:
     Der Soll-Text soll den Kern prüfen, nicht diese Lage. Der Befund dazu steht in N-28.
  4. **A-T4-4: Die Bereinigung der Störfassungen gibt es nur als Umkehrung im Test** (`bereinigeProbe`), nicht als
     Produktlogik. **Angenommen**, so verlangt es D-25 (Bereinigung erst mit dem Produkt). Folge für T-9: Der Test zu
     AK-20 bereinigt jede Störfassung mit der Produktklasse `BildBereinigung` und vergleicht mit dem ursprünglichen
     Satz. `bereinigeProbe` bleibt Testcode und wird nicht ins Produkt übernommen.
  5. **A-T4-5: keine `messung-t4.txt`.** Der Bericht steht in
     `skillshield-io/target/datei-messung/bild-t4-pruefbilder-bericht.txt`. **Angenommen.** T-4 hatte keinen
     Messauftrag, und die Mengen stehen in N-26. Folge: Der Bericht unter `target` ist nicht versioniert und
     verschwindet mit `clean`; maßgeblich sind N-26 und das Siegel. T-5 schreibt wie geplant `messung-t5.txt`.
  6. **A-T4-6: Die Bytes der gezeichneten Bilder sind nicht gesiegelt**, weil die Schriftdarstellung von JDK und
     Betriebssystem abhängt. Gesiegelt sind Soll-Texte, Parameter und Marken. **Angenommen**, entspricht D-29.
     Folge für T-5 und T-13: Jeder Messbericht nennt Betriebssystem, JDK und den Schriftabdruck
     (`PruefbildMaler.schriftabdruck()`). Die Werte gelten nur für diesen Prüf-PC (R-9).
- **N-28 Befund: KV-Kontextwort am Zeilenende (A-T4-3; AK-69, AK-71; Messung der security).**
  1. **Befund:** Steht ein KV-Kontextwort (`IK:`, `LANR:`, `KVNR:`, `BSNR:`) am Ende einer Zeile, erkennt der Kern
     eine kurze Telefon- oder IP-Angabe in der Folgezeile als KV-Fund statt als TELEFON oder IP. Gemessen sind 38
     Abweichungen im Typ. Ersetzt wird der Wert trotzdem; außer dem Zeichen `+` bleibt kein Klartext stehen. In
     derselben Lage werden eine Change-Nummer der Form `CHG0012345` und ein Datum zu **Fehlalarmen**.
  2. **Einordnung:** Das ist Bestandsverhalten des Kerns und laut `KvUmbruchTest` gewollt; T-4 hat es nicht
     verursacht. Bei Bildern zählt es mehr: Die Texterkennung trennt Kontextwort und Wert häufiger auf zwei Zeilen als
     eine Textdatei (Tabellen, schmale Spalten, Umbruch im Fenster).
  3. **Entscheidung:** In diesem Feature gibt es **keine Änderung am Kern**. Projektvorgabe: Die KV-Erkenner ruhen und
     werden vorerst nicht weiterentwickelt; Fehlalarme sind fast so schädlich wie Lücken. Erst wird gemessen (T-5),
     dann bewertet (T-13). Über eine Kernänderung entscheidet der Nutzer, als eigener Auftrag.
  4. **Übergabe an T-5 und T-13:** N-31 Nr. 3 und N-32 Nr. 3.
- **N-29 Bauart des Fehlalarmkorpus (Kap. 10; AK-69, AK-70).** Die Zeilen entstehen aus Vorlagen mit festem
  Zufallsstart und werden beim Bauen mit dem Scanner geprüft; eine Zeile mit Fund wird aussortiert und gezählt.
  Abgesichert ist das doppelt: `BildKorpusSelbstpruefungTest.java:77` verlangt `verworfen == 0` je Bild, und das
  Siegel friert die Soll-Texte ein. Folge: Ändert sich ein Erkenner so, dass eine Zeile einen Fund ergibt, schlägt der
  Test an. Der Korpus tauscht dann nicht still Sätze aus, und kein neuer Fehlalarm wird versteckt. Die Liste „muss
  stehen bleiben“ (`MUSS_STEHEN_BLEIBEN`, AK-69/AK-70) steht vollständig und ohne Fund im Korpustext.
- **N-30 Offene Hinweise aus den Prüfungen von T-4 (niedrig; kein Auftrag).**
  1. **security:** In `BildKorpusSelbstpruefungTest.java:110-117`, `:385` und `:390` würde `assertEquals` auf Listen
     aus `typUndWert` bei einem Fehlschlag Fundwerte in die Testausgabe schreiben. Das sind nur erfundene Werte.
     Nicht nachgebessert. **Entscheidung:** offener Punkt, kein eigener Auftrag. Ändert ein späterer Task diese Datei
     ohnehin, gibt die Meldung dort nur Typen und Anzahlen aus. Neue Tests ab T-5 geben bei Fehlschlag keine Fundwerte
     aus, auch keine erfundenen.
  2. **reviewer (optional):** `assertNotEquals`, vollqualifizierte Namen, Art-Nummern ohne Namen. Offen, kein Auftrag.
- **N-31 Aufträge an T-5 aus T-4 (Kap. 10, 14 T-5; D-17; N-22 Nr. 2).**
  1. **Was die Gütemessung aus T-4 benutzt:**
     - den Positivkorpus in allen **vier Fassungen** (sauber, dunkel, klein, JPEG 75). Das Wiederfinden wird je Fassung
       und je Typ ausgewiesen, gemessen an den **Marken** (Typ, Zeile, Text), mit Ursache bei jedem Fehlen;
     - den Fehlalarmkorpus: Fehlalarme je 1 000 Wörter, mit Ursache; dazu getrennt, welche Begriffe der Liste „muss
       stehen bleiben“ nach der Erkennung noch wörtlich im Text stehen (AK-70);
     - Bilder ohne Text (AK-26), Referenz-Ticket A, B, C mit Lückenliste (AK-73), Umlaut-Bilder (Zeichenfehlerrate,
       AK-17, AK-72) und das Tabellenbild (mindestens 90 Prozent der Zeilen mit Beschriftung und Wert in einer
       Textzeile, AK-18).
  2. **Weiter gültig aus N-22 Nr. 2:**
     - `bild/OcrMessHilfe` ruft Tesseract nur über `TessCApi` und `TesseractProbe` auf, nie über Tess4J.
     - `jnidispatch.dll` wird als byte-gleiche Kopie unter `target` geladen; nach `C:\Program Files` wird nichts
       geschrieben.
     - Aufrufreihenfolge, `debug_file`, Abgleich der Sprachen und kein Teiltext, wie N-15.
  3. **Lage „KV-Kontextwort am Zeilenende“ (N-28) mitmessen:** In jedem erkannten Text zählt T-5, wie oft eine Zeile
     mit `IK:`, `LANR:`, `KVNR:` oder `BSNR:` endet und die Folgezeile einen Fund ergibt. Ausgewiesen wird getrennt
     nach Korpus und Fassung:
     - im Positivkorpus als „gefunden, anderer Typ“; das zählt nicht als Lücke, steht aber in einer eigenen Zeile;
     - im Fehlalarmkorpus und beim Referenz-Ticket als Fehlalarm mit der Ursache „KV-Kontext über Zeilenumbruch“.

     Dazu wird gezählt, wie oft die Texterkennung Kontextwort und Wert überhaupt auf zwei Zeilen trennt. T-5 ändert
     keinen Erkenner.
  4. **Bericht:** Betriebssystem, JDK, Schriftabdruck (N-27 Nr. 6); Messwerte nur als Zahlen, kein erkannter Text,
     keine Fundwerte (N-30 Nr. 1).
  5. **Zwischenhalt nach T-5 (immer):** Die Hauptsitzung legt dem Nutzer vor:
     - die geänderten Vorgaben (D-17);
     - F-18, F-19, F-20 (N-24);
     - die Rechte an `deu.traineddata` auf dem Prüf-PC (N-16 Nr. 3);
     - die Zahlen zur Lage aus Nr. 3, nur zur Kenntnis. Eine Kernänderung wäre ein eigener Auftrag (N-28 Nr. 3).
- **N-32 Folgen für spätere Tasks (Kap. 11, 14).**
  1. **T-9:** Der Test zu AK-20 arbeitet mit `BildBereinigung` und den Störfassungen aus `BildKorpusSaetze` (N-27
     Nr. 4).
  2. **Kap. 11:** `BildKorpusSiegelTest` kommt zu den Tests, die nie geändert werden (N-27 Nr. 1).
  3. **T-13:** `BildFehlalarmTest`, `BildGueteTest` und `ReferenzTicketBildTest` weisen die Lage aus N-28 mit
     derselben Zählung wie T-5 getrennt aus. Die Gesamtbewertung nennt sie als eigene Ursache, ohne Kernänderung.
     Neue Tests geben keine Fundwerte aus (N-30 Nr. 1).
  4. **Sonst keine Änderung** an den Aufträgen von T-6, T-7, T-8, T-10, T-11, T-12 und T-14 durch T-4.
- **N-33 Vermutungen statt Messung in N-26 bis N-32.**
  1. N-28 Nr. 2: dass die Texterkennung Kontextwort und Wert häufiger auf zwei Zeilen trennt als Textdateien. Das ist
     nicht gemessen; T-5 misst es (N-31 Nr. 3).
  2. N-27 Nr. 6: dass gezeichnete Bilder auf einem anderen Rechner anders aussehen und die Messwerte darum nur für
     den Prüf-PC gelten (R-9; nicht auf einem zweiten Rechner nachgemessen).
  3. N-29: dass jede Erkenneränderung, die einen Fehlalarm im Korpus erzeugen würde, über `verworfen == 0` auffällt.
     Das gilt für die Zeilen der Vorlagen; Fehlalarme, die erst durch Fehler der Texterkennung entstehen, deckt es
     nicht ab (die misst T-5).
- **N-34 Nicht geprüft nach T-4 (Kap. 17).**
  - alles mit echter Texterkennung (Güte, Fehlalarme nach der Erkennung, Referenz-Ticket, Bilder ohne Text): T-5, T-13;
  - eine Sichtprüfung der gezeichneten Bilder durch einen Menschen;
  - dependency-check (nicht ausgeführt);
  - gezeichnete Bilder auf einem anderen Rechner oder mit anderen Schriften;
  - die übrigen Punkte aus N-23 bleiben offen.

**Nachtrag nach T-5 und Zwischenhalt (16.12.2026).** Grundlage: `messung-t5.txt` (vor allem Abschnitte 4, 5, 5a, 5b,
6, 8 und 11 bis 13 mit A-T5-1 bis A-T5-14), die T-5-Klassen im io-Testbaum `bild/` (`OcrMessHilfe`,
`GuetemessungAuswertung`, `GuetemessungLauf`, `GuetemessungReihe`, `GuetemessungKind`, `OcrKindProzess`,
`GuetemessungGrossbild` und die Tests dazu) und die Entscheidungen des Nutzers am Zwischenhalt. Es gilt dieselbe
Entscheidungsregel wie oben. N-35 bis N-49 gehen dem Text davor vor, wo beide sich widersprechen.

- **N-35 T-5 abgenommen; gewählte Einstellung (D-17, D-22, D-23, Kap. 14 T-5).** Commit `ec746a4`, Tag
  `bild-t5-guetemessung`, 3 Engineer-Durchläufe.
  1. **Verlauf:**
     - D1: reviewer FAIL (8 Mängel), security PASS (niedrig).
     - D2: reviewer FAIL (1 fehlender Test), security PASS (niedrig).
     - D3: reviewer PASS, security PASS (niedrig), qa PASS.
  2. **Lauf der qa:** voller Lauf in 1:32 h, BUILD SUCCESS. Testzahlen, in Klammern übersprungen:
     - core 8339 (2), mit dem einen erlaubten Fehlschlag `LaufzeitUnterLastTest` (einzeln grün);
     - io 2142 (17), vault 360, ui 1317 (6), app 371, IT 89 (17).

     Den Messlauf der gewählten Einstellung hat die qa wiederholt; die Zahlen stimmen. Nicht geprüft hat die qa den
     Lauf mit 25 MP und die Reihen der nicht gewählten Einstellungen.
  3. **Gewählte Einstellung** (Kennung `psm4-f2-invengine-dawgaus-oem1-dpi150`). Sie gilt bis zum Ergebnis von T-5b
     (N-38):

     | Einstellung | Wert |
     |---|---|
     | Seitenaufteilung | 4 (eine Spalte) |
     | Vergrößerung | Faktor 2; überschreitet das Bild `MAX_PIXEL`, der größte passende Faktor (D-22) |
     | Invertieren | durch die Engine (`tessedit_do_invert` bleibt an), kein eigener Code |
     | Wörterbücher | aus (`load_system_dawg=0`, `load_freq_dawg=0`) |
     | Engine-Art | 1 (nur LSTM) |
     | `AUFLOESUNG_DPI` | 150 |

     D-22 ist damit entschieden: keine eigene Regel zum Invertieren. D-23: Seitenaufteilung, Wörterbücher und
     Engine-Art sind festgelegt.
  4. **Erreicht:**
     - Wiederfinden JPEG 75: 72,5 %.
     - Zeichenfehlerrate sauber: 0,5 %.
     - Fehlalarme: 0 Funde in 4 361 Wörtern, 0 Ablehnungen M-26 (AK-69).
     - Muss stehen bleiben: 0 erfasst (AK-70).
     - Bilder ohne Text: 20 von 20 (AK-26). Umlaute: 0,0 % (AK-17, AK-72). Tabelle: 20 von 20 (AK-18).
     - Wiederholbarkeit: 0 abweichende Bilder (AK-23).
     - Laufzeit Full HD 1,4 s und 25 MP dünn beschrieben 3,1 s (AK-74). Speicher bei 25 MP: Heap-Spitze 165 MiB
       (AK-39, V-12; F-13 nicht ausgelöst).
  5. **Verfehlt:**
     - Wiederfinden sauber 73,5 % (Vorgabe 90 %), dunkel 65,5 % (80 %), klein 29,0 % (70 %).
     - Je Typ unter 80 % (bei sauber): HOST 33,3 %, DBDIENST 30,8 %, PFAD 35,7 %, URL 35,7 %, TOKEN 69,2 %.
     - Referenz-Ticket A: 81,8 % ohne Profil, 80,0 % mit Profil (Vorgabe 90 %). Fassung C: 63,6 % bzw. 70,0 %
       (Vorgabe 80 %).
     - 25 MP dicht beschrieben: 284,7 s (Vorgabe 60 s).
- **N-36 Entscheidungen des Nutzers am Zwischenhalt (16.12.2026, „ok weiter“ auf die Vorlage der Hauptsitzung).**
  1. **Zusätzliche Messrunde T-5b vor T-6**: weitere Einstellungen und Vorverarbeitung, Schnitt in N-38.
  2. **Was nach T-5b verfehlt bleibt, wird eine bekannte Grenze mit der gemessenen Zahl** (N-39). Die Vorgaben werden
     nicht gestrichen. Die Rückfrage „Text vor Weitergabe prüfen“ (D-11, D-28) bleibt bei Bildern Pflicht. Die
     Anleitung nennt die schwachen Wertarten (N-46).
  3. **Angenommene Grenzen:** kleine Schrift (29,0 %) und große, dicht beschriebene Bilder (25 MP dicht: 284,7 s, mit
     Frist nach 60 s Abbruch mit M-21). AK-74 gilt für dünn beschriebene Bilder (N-39).
  4. **F-18 ja:** Rechteprüfung im Produkt (N-40).
  5. **F-19 Weg (a):** Die IT legt `jnidispatch.dll` an den festen Tesseract-Ort. Das Produkt lädt sie nur von dort
     (N-41).
  6. **F-20 ja:** Tess4J wird in T-8 aus dem Test-Scope entfernt (N-20, N-41).
  7. **Rechte an `deu.traineddata` auf dem Prüf-PC:** Der Nutzer hat dem Zurücksetzen zugestimmt; es ist noch offen
     (N-42).
- **N-37 Bewertung der Abweichungen A-T5-1 bis A-T5-14 (Kap. 10, 14 T-5).**
  1. **A-T5-1 (schrittweise Messreihen statt voller Kreuzmessung):** angenommen; eine volle Kreuzmessung kostet zu viel
     Laufzeit. Folge: T-5b misst die beste Kombination am Ende voll gegen die bisherige Wahl (N-38). Wechselwirkungen
     außerhalb der gemessenen Kombinationen bleiben „nicht geprüft“.
  2. **A-T5-2 (volle Reihe nur mit Systemeigenschaft; im normalen Lauf eine kleine Teilmenge von 54 Bildern):**
     angenommen. Gilt ebenso für T-5b.
  3. **A-T5-3 (Reihen als Programm statt über Maven; nur die gewählte Einstellung über Maven belegt):** angenommen.
     Gilt ebenso für T-5b; die neu gewählte Einstellung läuft zusätzlich einmal über Maven.
  4. **A-T5-4 (Engine-Art 0 mit den installierten Modellen nicht nutzbar):** angenommen. T-8 verwendet nur
     Engine-Art 1.
  5. **A-T5-5 (Modellfassung nicht gemessen):** angenommen. Für eine zweite Fassung müsste man sie herunterladen
     (F-8, Zustimmung des Nutzers). Offen, kein Auftrag; G-114 (Version und Modelle) deckt es ab.
  6. **A-T5-6 (mehr Testklassen):** angenommen. Folge für T-8: `OcrMessHilfe` und `GuetemessungKind` kommen in die
     benannte Liste der Testquellen mit `com.sun.jna`. `GuetemessungKind` braucht im Testcode eine benannte Ausnahme
     für `ProcessBuilder` (nur zweite JVM).
  7. **A-T5-7 (Bereinigung im Test statt im Produkt):** angenommen (D-25). In T-13 rechnet die Messung mit
     `BildBereinigung`; Unterschiede zu T-5 werden mit Ursache berichtet.
  8. **A-T5-8 (Zeiten der Reihen nicht vergleichbar):** angenommen. T-5b misst die Zeit des Endkandidaten allein auf
     dem leeren Prüf-PC.
  9. **A-T5-9 (eine Messdatei, nur Zahlen, versehentlich in den Temp-Ordner kopiert; von der Hauptsitzung entfernt):**
     angenommen als Vorfall ohne Klartext. Regel für T-5b: Geschrieben wird nur unter `target`, kein Kopierbefehl
     außerhalb davon.
  10. **A-T5-10 (erster 25-MP-Lauf ohne Obergrenze):** angenommen, behoben. Folge für T-7: Die Obergrenze wird vor der
      Rechnung geprüft (N-43).
  11. **A-T5-11 (geänderte Zählung der zusätzlichen Funde):** angenommen. T-13 zählt genauso (N-45).
  12. **A-T5-12 (optionale Hinweise des reviewers offen, ungetesteter Zweig „Datei weicht ab“ in `jnaOrdner`):**
      offen, kein Auftrag (N-47).
  13. **A-T5-13 (Arbeitsordner fest, erlaubte Bereiche der Kennung, Kind mit leerer Umgebung):** angenommen. T-5b
      erweitert die erlaubten Bereiche genau um die neuen Einstellungen.
  14. **A-T5-14 (Zählung bei Ticket C mit Profil nicht geklärt):** offen. Auftrag an T-13: Der Rohbericht nennt je
      Pflichtwert die Nummer des bedeckenden Fundes, nur als Zahl und Typ (N-45).
- **N-38 Neuer Task T-5b: zusätzliche Messrunde vor dem Produktcode [T] (Kap. 14, 15; zwischen T-5 und T-6).**
  1. **Ziel:** Das Wiederfinden bei HOST, PFAD, URL, DBDIENST und TOKEN und bei den Fassungen dunkel und klein heben,
     **ohne** einen erreichten Wert zu verschlechtern.
  2. **Dateien:** nur Testcode im io-Testbaum `bild/` und `messung-t5b.txt`.
     - `OcrMessHilfe`: neue Vorverarbeitung als Messhilfe, ganzzahlig und linear.
     - `GuetemessungLauf` und `GuetemessungReihe`: neue Teile der Kennung und neue benannte Reihen; die erlaubten
       Bereiche aus A-T5-13 werden erweitert.
     - `TessCApi`: nur erweitert, um `TessBaseAPIGetIntVariable` und `TessBaseAPIGetDoubleVariable` zur Kontrolle,
       dass eine Einstellung ankommt.
     - `GuetemessungLaufTest`, `GuetemessungTest` und ein [L]-Test der neuen Vorverarbeitung.
  3. **Nicht dazu:** Produktcode, `pom.xml`, Erkenner, Prüfbilder, Korpora und Siegel (`BildPruefstandSiegelTest` und
     `BildKorpusSiegelTest` bleiben grün und unverändert), neue Bibliothek, andere Modellfassung, Zeichenlisten
     (`tessedit_char_whitelist`/`_blacklist`; sie würden gewöhnlichen Text verfälschen).
  4. **Zu messende Einstellungen.** Bei jeder Tesseract-Variable prüft der engineer an der installierten Fassung
     5.4.0, ob es sie gibt (Variable vorhanden? Rückgabe von `Get…Variable`, Wert kommt nach dem Init an). Fehlt sie,
     steht im Bericht „nicht vorhanden“, und sie wird nicht gemessen.
     - **E-1 Binarisierung `thresholding_method`:** alle Werte, die 5.4.0 annimmt. Erwartet sind 0 (Otsu,
       Voreinstellung), 1 (lokales Otsu von Leptonica) und 2 (Sauvola); die Werte prüft der engineer an der
       installierten Fassung.
     - **E-2 Parameter der Binarisierung**, nur für das beste Verfahren aus E-1, das nicht die Voreinstellung ist:
       Fenstergröße und Faktor (erwartete Namen `thresholding_window_size`, `thresholding_kfactor`; dazu weitere
       `thresholding_*`-Variablen, die 5.4.0 nennt). Je Variable höchstens drei Werte um die Voreinstellung. Namen und
       Voreinstellungen prüft der engineer an der installierten Fassung.
     - **E-3 Weißer Rand** um das Graubild, im eigenen Code: 0 (bisher), 8 und 16 Pixel vor der Vergrößerung. Die
       Pixelgrenze (`MAX_PIXEL`) gilt einschließlich Rand.
     - **E-4 Kontrast strecken** im eigenen Code: aus (bisher) oder lineare Streckung des kleinsten und größten
       Grauwerts auf 0 bis 255, ganzzahlig, ohne Schwelle; dazu eine Fassung, die je 1 % der hellsten und dunkelsten
       Pixel ausnimmt (Histogramm, linear).
     - **E-5 Seitenaufteilung 6 nur zusammen mit dem besten Ergebnis aus E-1 bis E-4.** Damit lässt sich prüfen, ob sich
       die Bilder ohne Text (AK-26) mit der neuen Vorverarbeitung anders verhalten. psm 4 bleibt, solange psm 6 nicht in
       allen Punkten aus Nr. 6 gleich gut ist.

     Weitere Variablen misst T-5b nur, wenn der engineer sie an 5.4.0 als vorhanden belegt **und** im Bericht vorab
     begründet; das sind höchstens zwei.
  5. **Vorgehen in drei Stufen:**
     1. Jede Einstellung aus E-1 bis E-4 **einzeln** gegen die bisherige Wahl, mit allen 251 Bildern
        (`GuetemessungReihe`, Systemeigenschaft wie A-T5-2).
     2. Die Einstellungen, die Stufe 1 einzeln bestehen (Nr. 6), werden **kombiniert**, schrittweise nach ihrem Gewinn.
        Das Ergebnis wird zusammen mit E-5 gemessen.
     3. Die beste Kombination wird **voll** gegen die bisherige Wahl gemessen: alle 251 Bilder, dazu Wiederholbarkeit in
        der zweiten JVM (11 Bilder wie T-5, Abschnitt 8), Full HD und 25 MP dünn beschrieben (Zeit und Speicher, einzeln
        auf dem leeren Prüf-PC) und einmal der Lauf über Maven.
  6. **Abnahme eines Kandidaten.** Ein Kandidat zählt als besser, wenn **alle** folgenden Bedingungen gelten:
     - Fehlalarme 0 Funde und 0 Ablehnungen M-26 im Fehlalarmkorpus. AK-70: 0 erfasst.
     - Bilder ohne Text: 20 von 20 mit M-3 oder M-26, keines geladen.
     - Tabellenbild 20 von 20 genau.
     - Umlaut-Bilder und Zeichenfehlerrate sauber höchstens bei der Vorgabe (5 % bzw. 3 %) **und** höchstens
       0,5 Punkte über dem bisherigen Wert.
     - Wiederholbarkeit: 0 abweichende Bilder.
     - Full HD höchstens 15 s und höchstens das 1,5-Fache des bisherigen Werts. 25 MP dünn höchstens 60 s.
     - Wiederfinden in **jeder** der vier Fassungen und bei Referenz-Ticket A, B, C (ohne und mit Profil) mindestens so
       viele Marken bzw. Pflichtwerte wie bisher.
     - Zusammen über die vier Fassungen **mehr** wiedergefundene Marken als bisher.

     Unter mehreren Kandidaten, die alle Bedingungen erfüllen, gewinnt der mit den meisten wiedergefundenen Marken der
     fünf schwachen Typen und der Fassungen dunkel und klein.
  7. **Regel bei Zielkonflikt:** fehlalarmärmer vor mehr Wiederfinden. Bei Gleichstand gewinnt die einfachere
     Einstellung, also weniger Einstellungen und kein eigener Code vor eigenem Code.
  8. **Wird nichts besser, bleibt die bisherige Wahl** (N-35 Nr. 3). Der Bericht nennt die gemessenen Zahlen je
     Einstellung. Daraus folgen die Zahlen der Grenzen (N-39).
  9. **Laufzeit im normalen Build:**
     - Die Reihen laufen nur mit Systemeigenschaft.
     - Wechselt die Wahl, misst `GuetemessungTest` im normalen Lauf die neue Kennung mit derselben Teilmenge von 54
       Bildern. Die Zeit des ganzen Tests darf höchstens 150 s betragen (bisher rund 105 s).
     - Neue [L]-Tests ohne Tesseract laufen zusammen in höchstens 5 s.
  10. **Bericht `messung-t5b.txt`:** nur Zahlen und feste Ursachen, nie erkannter Text, nie ein Fundwert (N-30 Nr. 1).
      Inhalt: je Einstellung „vorhanden ja/nein“, die Tabellen wie in `messung-t5.txt` Abschnitt 3 und 5b, der volle
      Vergleich aus Stufe 3, Umgebung und Schriftabdruck, die Wahl mit Begründung und je verfehlter Vorgabe die Zahl
      für N-39.
  11. **Folgen für den Produktcode, nur wenn T-5b die Wahl ändert:**
      - Neue eigene Vorverarbeitung (E-3, E-4) wird Teil von D-22 und kommt in T-7 (`Graustufen`).
      - Neue Tesseract-Variablen (E-1, E-2) kommen in T-8 über die Variablen von `TessBaseAPIInit4`.

      Der Nachtrag nach T-5b hält das fest.
  12. **Halt-Regel:** Es gibt keinen weiteren Pflicht-Zwischenhalt. Die Hauptsitzung berichtet dem Nutzer das Ergebnis
      und fährt mit T-6 fort. Ausnahme: Die Messung zeigt, dass eine bisher erreichte Vorgabe nicht mehr erreicht wird
      und keine Alternative bleibt, zum Beispiel wenn die bisherige Wahl sich beim Nachmessen nicht bestätigt. Dann
      Halt und Frage an den Nutzer.
  13. **AK:** 75 (Nachmessung); Messwerte zu 17, 18, 23, 26, 39, 69 bis 74. Kap. 15: AK-75 → T-5, T-5b.
- **N-39 Bekannte Grenzen aus T-5 (Kap. 16; Anforderung G-72, G-73).** Nummern fortlaufend nach G-119. Die
  endgültigen Zahlen trägt der Nachtrag nach T-5b ein; bis dahin gelten die Zahlen aus T-5.
  - **G-120 Programmbibliothek, Modelle und abhängige DLLs** (aus N-17 Nr. 2, mit F-18 ja bestätigt): Das Produkt
    prüft Rechte und Besitzer nur für die Dateien aus N-40, nicht für die rund 25 abhängigen DLLs des Ortes. Deren
    Schutz ist Sache der IT (N-46).
  - **G-121 Wertarten, die oft nicht vollständig erkannt werden** (verfeinert G-100 und G-101, also Anforderung G-72
    und G-73). Gemessen bei sauberen Bildschirmbildern:
    - Hostnamen 33,3 %, Datenbankdienste 30,8 %, Pfade 35,7 %, Webadressen 35,7 %, Tokens 69,2 % wiedergefunden;
    - insgesamt sauber 73,5 % (Vorgabe 90 %), hell auf dunkel 65,5 % (Vorgabe 80 %);
    - Referenz-Ticket A 81,8 % bzw. 80,0 % (Vorgabe 90 %), C 63,6 % bzw. 70,0 % (Vorgabe 80 %).

    Ursache ist meist ein einzelnes falsch gelesenes Zeichen. Gegenmittel: Rückfrage und Vergleich mit dem Bild.
  - **G-122 Kleine Schrift** (Schriftgröße 8 bis 9): 29,0 % wiedergefunden (Vorgabe 70 %). Bei 8 von 200 Marken fehlt
    die ganze Zeile.
  - **G-123 Große, dicht beschriebene Bilder:** Eine volle Seite in 25 Megapixeln braucht zum Erkennen rund 285 s und
    wird nach 60 s mit M-21 abgelehnt. Die Zeitvorgabe von AK-74 gilt für dünn beschriebene Bilder (gemessen 3,1 s).

  Für jede Grenze gibt es einen `bekannteGrenze…`-Test: für G-120 in T-8, für G-121 bis G-123 in T-14. Die Zahl steht
  im Text der Anleitung, nicht im Testcode. `DateiGrenzenVollstaendigTest` umfasst G-99 bis G-123 (Kap. 11 Nr. 13).
- **N-40 F-18 ja: Rechte- und Besitzerprüfung im Produkt (D-23, Kap. 8.2 Schritt 6; T-8). Ersetzt den Vorschlag in
  N-17.**
  1. **Was geprüft wird, vor jedem Laden nativer Dateien:**
     - der feste Ort, `libtesseract-5.dll` und `jnidispatch.dll` → bei Befund **M-24**;
     - `tessdata`, `deu.traineddata` und `eng.traineddata` → bei Befund **M-25**, mit der Sprache in `zahl` (bei
       `tessdata` 3).
  2. **Befund ist jede der folgenden Lagen:**
     - die Datei oder der Ordner ist für den angemeldeten Benutzer nach den **wirksamen** Rechten schreibbar;
     - **oder der Besitzer** ist nicht eines der Systemkonten (SYSTEM, die Gruppe der Administratoren,
       TrustedInstaller);
     - **oder** der Besitzer oder die Rechte lassen sich nicht feststellen. Die Prüfung schlägt dann zur sicheren Seite
       hin fehl.
  3. **Begründung für die Besitzer-Regel:** Auf dem Prüf-PC bekommt der Besitzer über den geerbten Eintrag
     ERSTELLER-BESITZER Vollzugriff (N-42). Unter Windows darf ein Besitzer außerdem die Rechteliste selbst ändern.
     Eine Prüfung nur der Einträge der Liste genügt darum nicht.
  4. **Mittel:** nur Dateiattribute, nie Inhalt (AK-53): `Files.isWritable` und `Files.getOwner`, nur in
     `TesseractAnbindung`, mit eng benannter Ausnahme in `LeseStellenTest` und `TesseractWaechterTest`.
     **Vom engineer an der installierten Windows-Fassung zu prüfen:**
     - ob `Files.isWritable` die wirksamen Rechte des Prozesses zeigt (N-17 Nr. 3);
     - wie die Systemkonten im Namen des Besitzers erscheinen (Sprache des Betriebssystems, zum Beispiel
       „Administratoren“ oder „Administrators“).

     Lässt sich der Besitzer nicht sprachunabhängig erkennen: Halt und Frage an die Hauptsitzung, nicht raten.
  5. **Fehlalarm-Risiko** (angenommen mit F-18): Rechner ohne Rechtepflege, Start mit erhöhten Rechten und Konten mit
     Vollzugriff werden abgelehnt (N-17 Nr. 3). Die Meldung nennt keinen Pfad und keinen Kontonamen. Die Texte von
     M-24 und M-25 sind ursachenneutral (N-17 Nr. 5, T-6).
  6. **Tests (T-8):**
     - [L] im `@TempDir` (N-17 Nr. 6), dazu ein Fall „Besitzer nicht feststellbar“ mit einer Testumsetzung der Abfrage
       über den paketinternen Konstruktor;
     - [T] am festen Ort, erst nach N-42.
- **N-41 F-19 Weg (a) und F-20 ja (T-8, T-12, T-14).**
  1. **F-19:**
     - `jna.boot.library.path` ist die Ortskonstante des festen Ortes. Das Produkt lädt `jnidispatch.dll` **nur** von
       dort.
     - Kein „prüfen, dann laden“ an einem Ort, an dem Benutzer schreiben dürfen; die Prüfung aus N-40 gilt dem
       geschützten Ort, und ein Befund lehnt vor dem Laden ab.
     - `PaketInhaltIT` bleibt bei zehn Dateien.
     - T-12: `BildLadeortIT` [T] braucht die Datei am festen Ort. Bis dahin laden [T]-Tests die Kopie unter `target`.
     - T-14: IT-Anleitung mit Herkunft, Größe, SHA-256 (N-19).
  2. **F-20:** T-8 entfernt Tess4J aus io-POM und Parent samt den acht Ausschlüssen, dazu `TesseractWegAMessungTest`
     und `WegAProbe` (N-20; Abweichung von Kap. 11 im Bericht nennen). Weg B (N-14) bleibt.
- **N-42 Offener Punkt: Besitzer von `deu.traineddata` auf dem Prüf-PC (N-16 Nr. 3).**
  1. **Stand:** Der Nutzer hat dem Zurücksetzen zugestimmt. Die Hauptsitzung hat es versucht:
     - `icacls /reset` ändert nichts, weil das Benutzerkonto **Besitzer** der Datei ist und über ERSTELLER-BESITZER
       Vollzugriff erhält;
     - das Umsetzen des Besitzers auf die Gruppe der Administratoren wurde ohne erhöhte Rechte abgelehnt;
     - die Datei ist unverändert (Prüfsumme gleich).
  2. **Offen:** Der Nutzer setzt den Besitzer einmal in einer Eingabeaufforderung mit Administratorrechten um und
     setzt danach die Rechte zurück. Danach prüft die Hauptsitzung nur lesend mit `icacls` und mit der Prüfsumme.
  3. **Frist:** spätestens vor den [T]-Läufen von T-8, sonst lehnt das Produkt dort zu Recht mit M-25 ab. Ist es vor
     der Abnahme von T-8 nicht erledigt, wertet die security das dort als „mittel“. Die Hauptsitzung erinnert den Nutzer
     vor dem Start von T-8.
- **N-43 Folgen für T-7 (D-22; `messung-t5.txt` 9, 13).**
  1. **Graustufen** nach D-22. Der wirksame Faktor ist der größte Faktor `f` aus {2, 1} mit Breite × Höhe × f² ≤
     `MAX_PIXEL`. Geprüft wird **vor** der Rechnung, und die Rechnung läuft in `long` (sonst Überlauf bei sehr breiten
     Bildern; Lehre aus A-T5-10).
  2. **Vergrößerung:** bilinear, ganzzahlig, 8 Bit Nachkomma, Pixelmitte, wie `OcrMessHilfe.vergroessert` und
     `wirksamerFaktor`. Das Produkt schreibt die Rechnung neu und kopiert keinen Testcode. Ein Test verlangt für eine
     feste Menge von Prüfbildern **byte-gleiche** Grauwerte zwischen `Graustufen` und `OcrMessHilfe`, damit das
     Gemessene auch im Produkt gilt.
  3. **Kein eigenes Invertieren.** Ändert T-5b die Wahl, kommen Rand oder Kontrast (E-3, E-4) hinzu.
- **N-44 Folgen für T-8 (D-23; N-15).**
  1. **Einstellungen:** `TessBaseAPIInit4` mit Engine-Art 1, Variablen über `vars_vec`/`vars_values` beim
     Initialisieren: `load_system_dawg=0`, `load_freq_dawg=0` (gemessen: Die Wörterbuch-Variablen wirken nur beim
     Init). Seitenaufteilung 4, `AUFLOESUNG_DPI = 150`. `tessedit_do_invert` wird nicht angefasst. Ändert T-5b die Wahl,
     kommen deren Variablen hinzu.
  2. **Frist:** Monitor mit dem Rest der Frist (N-15 Nr. 3) und zusätzlich die Frist des Fadens (D-24). G-123 ist damit
     die gewollte Wirkung.
  3. **Tests [T]:** Ein Test liest die Variablen nach dem Init zurück (`Get…Variable`, nur im Testcode).
  4. **Wächter:** Die Liste der Testquellen mit `com.sun.jna` umfasst zusätzlich `OcrMessHilfe` und `GuetemessungKind`
     (N-37 Nr. 6).
  5. **Dazu:** N-40 (Rechte und Besitzer), N-41 (F-19, F-20) und die Pflicht aus N-47 Nr. 1.
- **N-45 Folgen für T-13 (Kap. 14 T-13; N-32 Nr. 3).**
  1. **Dieselben Zählregeln wie T-5:** T-13 nutzt `GuetemessungAuswertung` weiter und kopiert sie nicht. Die
     benannten Schwellen sind:
     - 0,5: Ähnlichkeit, ab der eine Soll-Zeile als vorhanden gilt;
     - 0,34: Anteil an der Länge, bis zu dem ein Wert als „falsch gelesen“ statt „nicht gelesen“ gilt;
     - 0,8: Ähnlichkeit für die tolerante Zählung der Tabellenzeilen;
     - 0,6: Ähnlichkeit, ab der ein zusätzlicher Fund als „einem Pflichtwert ähnlich“ gilt.

     Eine Änderung einer Schwelle braucht die Zustimmung der Hauptsitzung und steht im Bericht.
  2. **Vergleichswerte:** die Zahlen aus `messung-t5.txt` Abschnitt 5, nach T-5b aus `messung-t5b.txt`. Die Zählung
     der zusätzlichen Funde folgt A-T5-11, die Klärung von A-T5-14 steht in N-37 Nr. 14.
  3. **Lage „KV-Kontextwort am Zeilenende“:** Mit psm 4 kommt sie in den Prüfbildern 0-mal vor. Die schädliche Lage
     (kurze Telefon-, IP- oder Change-Angabe in der Folgezeile) gibt es in den Prüfbildern nicht; sie **bleibt für T-13
     offen**. T-13 baut dafür eigene Bilder in seiner Testklasse (Tabellenansicht, Kontextwort am Ende einer Zeile,
     kurze Angabe in der Folgezeile; der Prüfstand bleibt unverändert) und weist die Zahl getrennt aus. Eine
     Kernänderung bleibt ein eigener Auftrag (N-28 Nr. 3). Echte Bildschirmfotos prüft erst der Probelauf B-2.
- **N-46 Folgen für T-14 (Anleitung, IT-Anleitung).**
  1. **Anleitung „Bilder und Screenshots“:**
     - **schwache Wertarten** in einfachen Worten: Pfade, Hostnamen, Webadressen, Datenbank-Verbindungen und Tokens
       werden oft nicht vollständig erkannt; den Text vor der Weitergabe mit dem Bild vergleichen (G-121);
     - **kleine Schrift:** vor dem Bildschirmfoto die Ansicht vergrößern (G-122);
     - **große Bilder:** nur den nötigen Ausschnitt aufnehmen; volle, dicht beschriebene Seiten werden nach 60 s
       abgelehnt (G-123).
  2. **IT-Anleitung:**
     - Rechte **und Besitzer** des festen Ortes: Ordner, alle DLLs, `tessdata`, Modelle, `jnidispatch.dll`. Besitzer ist
       ein Systemkonto; Benutzer haben nur Lesen und Ausführen. Prüfbefehl mit `icacls`, Hinweis auf
       ERSTELLER-BESITZER beim Ablegen von Dateien (N-40, N-42).
     - `jnidispatch.dll` (N-41), WER-Vorgabe (N-21 Nr. 2), G-120.
- **N-47 Offene Hinweise aus den Prüfungen von T-5.**
  1. **security, niedrig:** Die Messhilfe prüft `jnidispatch.dll` unter `target` und lädt sie danach (`jna-ort`; ein
     Wettlauf zwischen Prüfen und Laden). Das ist nur Testcode, kein Auftrag dort. **Pflicht für T-8:** Dieses Muster
     wird nicht ins Produkt übernommen (N-41 Nr. 1).
  2. **reviewer, optional (A-T5-12):** Records statt Index-Felder in `GuetemessungLauf`, Unicode-Escapes,
     vollqualifizierte Namen, gemischte Namensstile, ungetesteter Zweig „Datei weicht ab“ in `jnaOrdner`. Offen, kein
     Auftrag. Fasst T-5b die Datei ohnehin an, darf es den Zweig mit einem Test abdecken.
- **N-48 Vermutungen statt Messung in N-35 bis N-47.**
  1. N-38 Nr. 4: Namen, Werte und Voreinstellungen von `thresholding_method` und den `thresholding_*`-Variablen in
     5.4.0. Der engineer prüft sie an der installierten Fassung.
  2. N-38 Nr. 4: dass ein weißer Rand oder eine Kontraststreckung das Wiederfinden hebt (darum wird es gemessen).
  3. N-40 Nr. 3: dass ein Besitzer die Rechteliste selbst ändern darf. Das ist Wissen über Windows, auf dem Prüf-PC
     nicht ausprobiert.
  4. N-40 Nr. 4: wie `Files.isWritable` und `Files.getOwner` unter Windows Rechte und Besitzer melden und wie die
     Namen der Systemkonten je Sprache lauten.
  5. N-38 Nr. 9: das Zeitbudget von 150 s und 5 s ist geschätzt.
  6. N-37 Nr. 1: Wechselwirkungen zwischen Einstellungen außerhalb der gemessenen Kombinationen.
  7. N-45 Nr. 3: dass eigene Bilder mit der schädlichen Lage die Wirkung bei echten Bildschirmfotos zeigen.
- **N-49 Nicht geprüft nach T-5 und dem Zwischenhalt (Kap. 17).**
  - Durch die qa: der Lauf mit 25 MP und die Reihen der nicht gewählten Einstellungen.
  - Modellfassung „genau“ gegen „Standard“, andere Tesseract-Version (A-T5-5).
  - Von Hand markierte Werte beim Referenz-Ticket (AK-73).
  - Echte Bildschirmfotos, andere Schriften, anderer Rechner (R-9, Probelauf B-2).
  - Wirkung der Lage „KV-Kontextwort am Zeilenende“ mit Ziffern in der Folgezeile (N-45 Nr. 3).
  - Einstellungen außerhalb von A-6 (Auftrag T-5b) und Wechselwirkungen (A-T5-1).
  - V-8 für viele Bilder, andere Kernzahlen, parallele Läufe.
  - Speicher nativer Puffer nach der Freigabe (N-15 Nr. 7).
  - Besitzer und Rechte des Prüf-PC nach der Korrektur (N-42).
  - dependency-check (nicht ausgeführt) und die übrigen Punkte aus N-23.


**Nachtrag nach T-5b (16.12.2026).** Grundlage: `messung-t5b.txt` (vor allem Abschnitte 0, 2 bis 4 und 6 bis 10 mit
A-T5b-1 bis A-T5b-9), die Prüfergebnisse von T-5b, die Entscheidung der Hauptsitzung zum eigenen Invertieren und die
Korrektur der Rechte auf dem Prüf-PC. Es gilt dieselbe Entscheidungsregel wie oben. N-50 bis N-59 gehen dem Text
davor vor, wo beide sich widersprechen.

- **N-50 T-5b abgenommen (N-38; Kap. 14).** Commit `1bfd2a6`, Tag `bild-t5b-messrunde`, 3 Engineer-Durchläufe.
  1. **Verlauf:**
     - D1: reviewer FAIL (3 Mängel). D2: reviewer FAIL (1 formaler Mangel). D3: reviewer PASS.
     - security in allen drei Durchläufen PASS, nur mit niedrigen Hinweisen.
     - qa PASS.
  2. **Lauf der qa:** voller Lauf, BUILD SUCCESS. Testzahlen, in Klammern übersprungen:
     - core 8339, mit dem einen erlaubten Fehlschlag;
     - io 2176 (17), vault 360, ui 1317, app 371, IT 89.

     Die qa hat die Wahl nachgemessen und als Stichprobe „weißer Rand 8 Pixel“ bestätigt: 148 / 133 / 55 / 145 Marken,
     Ticket B 8 von 11.
- **N-51 Ergebnis: Die bisherige Wahl bleibt (N-38 Nr. 8).**
  1. Gemessen wurden 24 Einstellungen mit je allen 251 Bildern. **Keine** erfüllt alle Bedingungen aus N-38 Nr. 6.
     Gültig bleibt `psm4-f2-invengine-dawgaus-oem1-dpi150` (N-35 Nr. 3).
  2. Die Nachmessung der bisherigen Wahl, auch über Maven, ergab dieselben Zahlen wie T-5: 147 / 131 / 58 / 145
     Marken, Ticket 9 / 9 / 7 von 11 und 16 / 16 / 14 von 20. Wiederholbarkeit 0 abweichende Bilder, Full HD 1,4 s.
     Die Halt-Bedingung aus N-38 Nr. 12 ist nicht eingetreten.
  3. **Folgen für den Produktcode (N-38 Nr. 11): keine.**
     - T-7 bekommt weder Rand noch Kontraststreckung.
     - T-8 setzt keine Variable der Binarisierung.
     - Keine Änderung an `pom.xml`, Siegeln, Korpora, Prüfbildern, Wächtern oder Zählregeln (`GuetemessungAuswertung`
       unverändert, A-T5b-9).
  4. **Befund:** Rand, Kontrast und Binarisierung heben die fünf schwachen Typen (HOST, DBDIENST, PFAD, URL, TOKEN)
     nicht. Ihre Summe über die vier Fassungen ist bei der bisherigen Wahl 102. Bei Rand in Randfarbe bleibt sie 102,
     bei Kontrast sinkt sie auf 94 bzw. 96, bei Binarisierung 1 auf 91. Die Ursache liegt in der Erkennung selbst
     (G-121).
- **N-52 Bewertung der Abweichungen A-T5b-1 bis A-T5b-9.**
  1. **A-T5b-1 (Zusatz „Rand in der Farbe des Bildrandes“):** angenommen. Die Zusatzmessung klärt den Einbruch des
     weißen Randes bei dunklen Bildern. Ohne Folge für das Produkt.
  2. **A-T5b-2 (Zusatz „eigenes Invertieren“, allein und kombiniert):** angenommen als Messung. Nicht übernommen; die
     Entscheidung steht in N-53.
  3. **A-T5b-3 (E-2 bei Binarisierung 1 über `thresholding_score_fraction` statt Fenstergröße und Faktor):** angenommen.
     Fenstergröße und Faktor wirken dort nach dem Abdruckvergleich nicht (3 von 3 Bildern gleich). Ihre Messung bei
     Binarisierung 2 ist eine Zusatzmessung. `thresholding_tile_size` und `thresholding_smooth_kernel_size` bleiben
     „nicht gemessen“ (N-53).
  4. **A-T5b-4 (Stufe 2 und 3 nicht im Sinn des Plans gelaufen):** angenommen. Es gab keinen Einzelsieger. Als Ersatz
     wurden Paarungen gemessen und die bisherige Wahl voll nachgemessen; das genügt N-38 Nr. 8.
  5. **A-T5b-5 (Reihen als Programm, bis zu 11 gleichzeitig; Zeiten nicht vergleichbar):** angenommen, wie A-T5-3 und
     A-T5-8. Die Kennzahlen hängen nicht von der Last ab (Programm und Maven gleich).
  6. **A-T5b-6 (`GuetemessungTest` im normalen Lauf 134,4 s statt rund 105 s):** angenommen, unter dem Höchstwert von
     150 s (N-38 Nr. 9). Die Laufzeit der neuen [L]-Tests (`OcrVorverarbeitungTest`, 30 Tests; Grenze 5 s) nennt der
     Bericht nicht; die qa hat sie im vollen Lauf gemessen: 0,032 s, Grenze eingehalten.
  7. **A-T5b-7 (`OcrMessHilfe.Einstellung` mit 13 Bestandteilen; der Konstruktor mit 6 Bestandteilen liefert die
     Einstellung von T-5; die Kennungen von T-5 bleiben gleich):** angenommen. N-38 Nr. 2 nannte `GuetemessungLauf` und
     `GuetemessungLaufTest` als Dateien; sie wurden **nicht angefasst**, weil die Kennung in `OcrMessHilfe.Einstellung`
     liegt. Das ist kleiner und ohne Folge. Folge für T-7: siehe N-56 Nr. 1.
  8. **A-T5b-8 (Kontrolle der Variablen über `SetVariable` nach dem Init und über `Init4`; bei `tile_size` und
     `smooth_kernel_size` nicht über `Init4` geprüft):** angenommen, ohne Belang, weil beide nicht gemessen und nicht
     gewählt sind.
  9. **A-T5b-9 (keine Änderung an Zählregeln, Prüfbildern, Korpora, Siegeln, Wächtern):** angenommen, so verlangt es
     N-38 Nr. 3.
- **N-53 Entscheidung der Hauptsitzung: eigenes Invertieren wird nicht übernommen (D-22, N-43 Nr. 3).**
  1. „Eigenes Invertieren nach mittlerer Helligkeit“ allein erfüllt alle **gemessenen** Bedingungen. Es bringt
     2 Marken mehr bei dunkel (133 gegen 131), über alle Fassungen 483 gegen 481. Wiederholbarkeit und Zeit wurden dafür
     nicht gemessen.
  2. **Entscheidung: nicht übernommen, D-22 bleibt.** Begründung:
     - Der Gewinn liegt nach Einschätzung der Hauptsitzung im Bereich des Rauschens zwischen Läufen mit anderer
       Vorverarbeitung (Vermutung, N-58 Nr. 1).
     - Es wäre mehr eigener Code.
     - Bei Zielkonflikt gilt: kleiner und einfacher.

     T-5 hatte denselben Unterschied schon als Gleichstand gewertet.
  3. `thresholding_tile_size` und `thresholding_smooth_kernel_size` sind in 5.4.0 vorhanden, bleiben aber „nicht
     gemessen“. Die Verfahren selbst sind in jeder Fassung schlechter als die bisherige Wahl (442 bzw. 355 gegen 481
     Marken).
- **N-54 Endgültige Zahlen der Grenzen G-120 bis G-123 (N-39; Nutzerentscheidung N-36 Nr. 2 und 3).** Die Zahlen sind
  gleich denen aus T-5 und durch die Nachmessung in T-5b bestätigt. Die Vorgaben bleiben bestehen. Die Grenzen werden
  mit der gemessenen Zahl geführt. Die Rückfrage „Text vor Weitergabe prüfen“ bleibt bei Bildern Pflicht. Die Anleitung
  (T-14) nennt die schwachen Wertarten.
  - **G-120 Programmbibliothek, Modelle, abhängige DLLs:** keine Messzahl. Inhalt unverändert nach N-39 und N-40: Das
    Produkt prüft Rechte und Besitzer der Dateien aus N-40, nicht die abhängigen DLLs.
  - **G-121 Wertarten, die oft nicht vollständig erkannt werden** (saubere Bildschirmbilder):
    - Wiederfinden je Typ: HOST 9 von 27 (33,3 %), DBDIENST 4 von 13 (30,8 %), PFAD 5 von 14 (35,7 %), URL 5 von 14
      (35,7 %), TOKEN 9 von 13 (69,2 %); Vorgabe je Typ 80 %.
    - Insgesamt sauber 147 von 200 (73,5 %; Vorgabe 90 %), dunkel 131 von 200 (65,5 %; Vorgabe 80 %).
    - Referenz-Ticket A: 9 von 11 (81,8 %) ohne Profil, 16 von 20 (80,0 %) mit Profil; Vorgabe 90 %.
    - Referenz-Ticket C: 7 von 11 (63,6 %) bzw. 14 von 20 (70,0 %); Vorgabe 80 %.

    Zur Einordnung, erreicht und keine Grenze: JPEG 75 145 von 200 (72,5 %; Vorgabe 70 %); Ticket B 9 von 11 und
    16 von 20 (Vorgabe 80 %).
  - **G-122 Kleine Schrift** (Größe 8 bis 9): 58 von 200 (29,0 %; Vorgabe 70 %). Bei 8 von 200 Marken fehlt die ganze
    Zeile.
  - **G-123 Große, dicht beschriebene Bilder:** 25 MP dicht 284,7 s (Vorgabe 60 s), Abbruch mit M-21 nach 60 s; dünn
    beschrieben 3,1 s. Beide Werte hat nur der engineer in T-5 gemessen; weder in T-5b nachgemessen noch von der qa
    geprüft.
- **N-55 N-42 erledigt: Besitzer und Rechte von `deu.traineddata` auf dem Prüf-PC.**
  1. Der Nutzer hat am 16.12.2026 selbst mit Administratorrechten den Besitzer auf die Gruppe der Administratoren
     gesetzt und die Rechte zurückgesetzt.
  2. Hauptsitzung und security haben mit `icacls` nachgemessen: SYSTEM (F), Administratoren (F), Benutzer (RX),
     Anwendungspakete (RX), **kein** Eintrag des Benutzerkontos. Die Prüfsumme der Datei ist unverändert (gemessen von
     der Hauptsitzung).
  3. **Auftrag an T-8:** Die security hat Besitzer und Prüfsumme nicht selbst abgefragt. In T-8 misst die security
     Besitzer, Rechte und Prüfsumme von `deu.traineddata` und `eng.traineddata` und die Rechte der übrigen Dateien aus
     N-40 selbst nach, nur lesend. Weicht etwas ab, gilt N-42 Nr. 3 („mittel“).
  4. Die [T]-Läufe von T-8 am festen Ort (N-40 Nr. 6) sind damit möglich, sofern T-8 bestätigt, dass `jnidispatch.dll`
     am festen Ort liegt (F-19, N-41).
- **N-56 Hinweise für spätere Tasks (`messung-t5b.txt` 9a, 7; N-43 bis N-46).**
  1. **T-7:**
     - N-43 gilt unverändert; kein Rand, keine Kontraststreckung, kein eigenes Invertieren.
     - Der Test auf byte-gleiche Grauwerte (N-43 Nr. 2) vergleicht mit `OcrMessHilfe` in der Einstellung von T-5, also
       mit dem Konstruktor mit 6 Bestandteilen (A-T5b-7). Die neuen Teile Rand und Kontrast stehen dort auf
       Voreinstellung.
  2. **T-8:**
     - N-44 gilt unverändert. Es gibt keine Variable der Binarisierung.
     - Tesseract 5.4.0 prüft den Wertebereich von `thresholding_method` nicht selbst: Der Wert 3 wird ohne Fehler
       angenommen und wirkt in der Stichprobe wie 1. Das Produkt verlässt sich darum nie auf Prüfungen der Bibliothek;
       es setzt nur eigene feste Konstanten (Namen und Werte).
     - `OcrMessHilfe.erkennenMitRohwert` und `OcrMessHilfe.variablenProbe` reichen Namen und Wert ungeprüft weiter. Sie
       gehören **nicht** ins Produkt; `TesseractAnbindung` bekommt keine solche Methode.
     - `TesseractWaechterTest`, Pflicht zusätzlich: `TessBaseAPISetVariable` und die Variablen von
       `TessBaseAPIInit4` werden nur mit Konstanten aufgerufen, nie mit einem Parameter oder einer Variablen aus dem
       Aufruf.
     - Die Liste der Testquellen mit `com.sun.jna` (N-44 Nr. 4) prüft T-8 per Suche auch für die Testquellen aus
       T-5b.
     - Dazu der Auftrag an die security aus N-55 Nr. 3.
  3. **T-13:**
     - Die Vergleichswerte sind die Zahlen aus `messung-t5.txt` Abschnitt 5; sie gelten nach T-5b unverändert
       (`messung-t5b.txt` Abschnitt 8).
     - Zählregeln und Schwellen bleiben wie in N-45 Nr. 1.
     - Die Lage „KV-Kontextwort am Zeilenende“ bleibt für T-13 offen (N-45 Nr. 3).
  4. **T-14:**
     - Die Anleitung nennt die Zahlen aus N-54 in einfachen Worten und die Ratschläge aus N-46 Nr. 1.
     - Ergänzung: Einstellungen und Bildbearbeitung im Programm verbessern die schwachen Wertarten nicht. Hilfreich
       sind eine größere Ansicht vor dem Bildschirmfoto und der Vergleich mit dem Bild.
     - IT-Anleitung wie N-46 Nr. 2. Am Beispiel des Prüf-PC (N-55) zeigt sie, wie ein abgelegtes Modell den Besitzer
       Benutzerkonto bekommt und wie man das prüft.
- **N-57 Nicht geprüft nach T-5b (Kap. 17).**
  - 25 MP dünn und dicht: in T-5b nicht neu gemessen; der Wert für dicht stammt nur vom engineer aus T-5.
  - Full HD und Wiederholbarkeit nur für die bisherige Wahl, nicht für die übrigen Einstellungen, und nicht von der qa
    wiederholt.
  - 22 der 24 Einstellungen sind nur vom engineer gemessen. Die qa hat die Wahl und die Stichprobe „weißer Rand
    8 Pixel“ nachgemessen.
  - `variablen-t5b.txt` ist nicht gegen den Bericht verglichen.
  - `thresholding_tile_size`, `thresholding_smooth_kernel_size`, weitere Werte und Kombinationen (`messung-t5b.txt`
    Abschnitt 10).
  - Die Ursache, warum Binarisierung 2 (Sauvola) hell auf dunkel mit dem Invertieren der Engine nicht liest.
  - dependency-check (nicht ausgeführt).
  - Echte Bildschirmfotos, andere Rechner und Schriften (R-9), eine Sichtprüfung durch einen Menschen; die übrigen
    Punkte aus N-23 und N-49.
- **N-58 Vermutungen statt Messung in N-50 bis N-57.**
  1. N-53 Nr. 2: dass 2 Marken Unterschied im Bereich des Rauschens liegen. Die Streuung bei wiederholten Läufen mit
     gleicher Einstellung ist 0 (gleiche Zahlen in Programm und Maven); die Streuung zwischen Vorverarbeitungen ist
     nicht als Zahl gemessen.
  2. N-52 Nr. 3: dass Fenstergröße und Faktor nur zu Sauvola gehören (Bericht: „vermutlich, nicht belegt“).
  3. N-56 Nr. 2: dass der Wert 3 von `thresholding_method` allgemein wie 1 wirkt; belegt an 2 Bildern (früher 4).
  4. N-51 Nr. 4: dass die schwachen Typen an der Erkennung selbst scheitern und nicht an anderer, ungemessener
     Vorverarbeitung.
- **N-59 Nächster Task: T-6** (Vorprüfung ohne Bibliothek und neue Meldungswerte), ohne weiteren Pflicht-Halt. Die
  Hauptsitzung berichtet dem Nutzer das Ergebnis von T-5b (N-38 Nr. 12). Für T-6 gelten zusätzlich N-6 und N-8 (Regeln
  der Vorprüfung) und N-17 Nr. 5 (Texte von M-24 und M-25 ursachenneutral).


**Nachtrag nach T-6 (16.12.2026).** Grundlage: der Code von T-6 (Commit `8a3ac23`, Tag `bild-t6-vorpruefung`) in
`skillshield-io/src/main/java/de/skillshield/io/bild/` (`Kernbild`, `PngPruefung`, `PngEntpacker`, `JpegPruefung`,
`Frist`), die Tests `BildVorpruefungBoeseTest` und `JpegPruefungTest`, der Bericht des engineers (A-T6-1 bis A-T6-7)
und die Prüfergebnisse. Es gilt dieselbe Entscheidungsregel wie oben. N-60 bis N-70 gehen dem Text davor vor, wo beide
sich widersprechen.

- **N-60 T-6 abgenommen (Kap. 14 T-6).** 2 Engineer-Durchläufe.
  1. **D1:**
     - reviewer FAIL: unbenannte Toleranz 14 in `BildVorpruefungBoeseTest`.
     - security FAIL, Schwere mittel: Ein JFIF-`APP0` wurde verworfen und änderte bei 3 Komponenten die Farbdeutung des
       JDK-Lesers. Das verstößt gegen D-20: Der Leser liest die Kernbytes anders als die Datei.
     - security, niedrig: Zwischenpuffer wurden nicht überschrieben.
  2. **D2:** reviewer PASS, security PASS (niedrig), qa PASS.
  3. **Voller Lauf der qa:** Testzahlen, in Klammern übersprungen:
     - core 8339, mit dem einen erlaubten Fehlschlag;
     - io 2268 (17), vault 360, ui 1320 (6), app 372, IT 89 (17).
- **N-61 A-T6-1: `Kernbild.Art` und Ort der Grenzkonstanten; Auflösung des Widerspruchs T-9/T-10 (Kap. 6.2, 8.1, 14).**
  1. **Stand:**
     - `Kernbild` trägt `Art {PNG, JPEG}` statt `Dateiformat`, weil `Dateiformat.PNG`/`JPEG` erst in T-10 entstehen.
     - `MIN_KANTE` (20), `MAX_KANTE` (10 000) und `MAX_PIXEL` (25 000 000, als `long`) stehen paketintern in `Kernbild`
       statt in `BildDatei`.

     Angenommen. Kap. 6.2 und die Spalte „Ort“ in Kap. 8.1 heißen für diese drei Konstanten jetzt `Kernbild`.
  2. **Widerspruch:** Kap. 6.2 gibt `BildDatei.lesen(byte[], Dateiformat, Texterkennung)` als öffentliche Methode vor.
     Sie entsteht in T-9, aber `Dateiformat.PNG`/`JPEG` gibt es erst in T-10, und T-9 nennt `Dateiformat` unter „Nicht
     dazu“.
  3. **Verbindliche Auflösung:**
     - **T-9** baut die Fassade nur mit einem **paketinternen** Einstieg
       `static Ergebnis lesen(byte[] bytes, Kernbild.Art art, Texterkennung t, Frist frist)`. Alle Tests von T-9
       liegen im Paket `bild` und rufen diesen Einstieg auf.
     - **T-9** macht außerdem die drei Grenzwerte öffentlich als `BildDatei.MIN_KANTE`, `MAX_KANTE`, `MAX_PIXEL`, mit
       den Werten aus `Kernbild`; es gibt keine zweite Zahl im Code.
     - **T-10** fügt den öffentlichen Einstieg `public static Ergebnis lesen(byte[] bytes, Dateiformat f,
       Texterkennung t)` hinzu. Er bildet `PNG` → `Art.PNG` und `JPEG` → `Art.JPEG` ab. Jedes andere Format ist ein
       Programmfehler (`IllegalArgumentException`, ohne Text aus der Datei).
     - **T-10** prüft am öffentlichen Einstieg zusätzlich die Länge ≤ `Dateien.MAX_BILDDATEI` (M-4) als zweite Sicherung
       (N-66 Nr. 1).

     `Kernbild.Art` bleibt paketintern; `Dateiformat` kommt nicht ins Paket `bild`, außer an diesem einen Einstieg.
- **N-62 A-T6-2 bis A-T6-6: weitere Abweichungen (D-20, Kap. 8.1, 16 G-115).** Alle angenommen.
  1. **A-T6-2:** `PngEntpacker.zaehlen(byte[], int[][], long[][], Frist)` und `nebenblock(...)` statt der Skizze. Beide
     lesen zlib-Kopf und Adler-32 wie D-20. Kap. 6.2 folgt dem Code.
  2. **A-T6-3:** Prüfstand-Datei `jpeg-exif-drehung-90` (N-64).
  3. **A-T6-4:** zusätzliche Summengrenze für komprimierte Nebenblöcke. **Kap. 8.1, neue Zeile:**
     `MAX_NEBENBLOECKE_GESAMT` | 64 MiB (4 × `MAX_NEBENBLOCK`) entpackt über alle `iCCP`/`zTXt`/`iTXt` | `PngPruefung` |
     M-7. Grenztest an der Grenze und an Grenze + 1 wie die übrigen Grenzen.
  4. **A-T6-5:** Ein komprimierter Nebenblock, der sich nicht entpacken lässt, wird verworfen; er erreicht den Dekoder
     nie. M-7 gibt es nur bei Überschreitung der Grenzen. Das ist fehlalarmärmer und ohne Leck, weil Nebenblöcke nie in
     die Kernbytes kommen.
  5. **A-T6-6, weitere Ablehnungen (M-7) nach dem Grundsatz von D-20:**
     - PNG: `PLTE` bei Farbtyp 0 oder 4, `PLTE` mit 0 Einträgen, die `tRNS`-Regeln, die `IEND`-Regeln, Bytes nach dem
       Ende des zlib-Stroms;
     - JPEG: reservierte Marker, `RSTn` außerhalb der Entropiedaten, zweites `SOI`, `JPG`/`DAC`/`DHP`/`EXP`, falsche
       `SOF`-Länge, Breite 0.

     Sie gehören zu G-115 (strenger Bildaufbau). T-14 nennt sie dort in einfachen Worten, ohne Einzelaufzählung.
- **N-63 A-T6-7: JFIF bei JPEG mit 3 Komponenten (verbindliche Ergänzung von D-20 und N-8).**
  1. **Regel (umgesetzt):** JFIF-`APP0` kommt **nie** in die Kernbytes. Bei 3 Komponenten wird die Datei mit **M-7**
     abgelehnt,
     - wenn JFIF zusammen mit einem Adobe-`APP14` vorkommt (jede Umwandlung), **oder**
     - wenn JFIF vorkommt und die Komponentenkennungen nicht 1, 2, 3 sind.

     Sonst ändert das Weglassen von JFIF die Farbdeutung des JDK-Lesers nicht. N-8 (Adobe-`APP14` mit Nutzlast ≠
     12 Byte) gilt weiter.
  2. **Messungen:**
     - engineer, Abtastung 1×1: Ohne JFIF werden alle Kennungen außer 1/2/3 als RGB gelesen.
     - security, Abtastung 4:2:0: Nur die Kennungen `R`, `G`, `B` werden als RGB gelesen.

     Beide Messungen stimmen; der Unterschied liegt an der Unterabtastung. Die security hat 144 Fälle gemessen: Keine
     angenommene Datei wird als Original und als Kernbytes verschieden gelesen.
  3. **Bekannte Folge, angenommen:** Ein JFIF **nach** dem Scan, zusammen mit Kennungen ≠ 1/2/3, wird abgelehnt, obwohl
     der Leser es ignoriert. Das ist eine Ablehnung zu viel, kein Leck. Sie gehört zu **G-115**; T-14 ergänzt dort:
     „JPEG mit ungewöhnlicher Farbkennzeichnung“.
  4. **Offener Punkt: Fehlalarm-Risiko an echten Dateien, nicht gemessen.**
     - **T-9:** Zählt beim Lauf aller gezeichneten JPEG-Prüfbilder aus T-4 über die Fassade, wie viele an dieser Regel
       scheitern. Soll ist 0, weil der JDK-Schreiber nach meiner Vermutung JFIF mit den Kennungen 1, 2, 3 schreibt.
       Jede Ablehnung ist ein Befund an die Hauptsitzung.
     - **T-13:** Weist die Zahl im Fehlalarm-Bericht getrennt aus.
     - **Probelauf B-2:** Zählt an echten Bildschirmfotos.
     - **T-14:** Führt den Punkt bei G-115.
- **N-64 A-T6-3: `jpeg-exif-drehung-90` ist kleiner als `MIN_KANTE` (Kap. 10, AK-13, AK-14).**
  1. **Befund:** Die eingefrorene gültige Datei ist 32 × 16 Pixel. Die Vorprüfung lehnt sie nach der Regel von Kap. 8.1
     mit M-23 ab. `BildVorpruefungBoeseTest` führt sie in `WIDERSPRUCH_ZUM_PLAN` mit genau dieser einen Datei.
  2. **Entscheidung:** Prüfstand und Regel bleiben unverändert. Ein Treffer im Prüfstand ändert nie den Prüfstand, und
     die Kantengrenze ist beschlossen.
  3. **Folgen:**
     - **T-7** und **T-9** bauen für die EXIF-Drehung (AK-13, AK-14: die Drehung wird nie angewandt) eine eigene Datei
       mit beiden Kanten ≥ 20 in ihrer Testklasse.
     - **T-9** (alle `BoeseBilder` über `BildDatei`) und **T-12** (`BildFestigkeitIT`) übernehmen dieselbe benannte
       Ausnahme mit genau dieser Datei und dem Sollwert M-23. Kommt eine weitere Datei hinzu, ist das ein Befund an
       die Hauptsitzung.
- **N-65 `DateiAbgelehnt.gesamt()` und Bestandstests außerhalb von Kap. 11 (D-26).**
  1. `DateiAbgelehnt` trägt die zweite Zahl `gesamt()` wie geplant.
  2. **Kap. 11, Ergänzung:** Wegen 27 Werten von `Ablehnung` wurden in T-6 auch `PdfLecktestGesamtTest` und
     `DateiAnleitungTest` angepasst; Kap. 11 nannte beide für T-6 nicht. Beide Änderungen erweitern nur, die alte
     Absicht bleibt (Regel für unerwartete Fälle).
  3. Der Zwischenstand in `DateiAnleitungTest` (Kap. 11 Nr. 13) beginnt damit schon mit T-6 statt mit T-10. Sein
     Stolperdraht endet mit T-14.
- **N-66 Offene niedrige Hinweise aus T-6 und ihre Zuordnung.**
  1. **`JpegPruefung`, `new byte[b.length + PUFFER_ZUSCHLAG]`:** Das läuft bei Dateien nahe `Integer.MAX_VALUE` über.
     Wegen der Grenze von 10 MiB (M-4) ist der Fall nicht erreichbar. **T-10** sichert das am öffentlichen Einstieg ab
     (N-61 Nr. 3), sonst keine Änderung.
  2. **Begründung in `jfifMehrdeutig()`:** Der Javadoc soll die Unterabtastung nennen (N-63 Nr. 2). Das wird erledigt,
     wenn ein Task `JpegPruefung` ohnehin ändert, spätestens bei der Javadoc-Prüfung in **T-14**.
  3. **Kein Test für eine Frist, die mitten im Entpacken oder im Abschnittsgang abläuft:** **T-9** prüft mit verkürzter
     Frist, dass `PngEntpacker` und der JPEG-Gang mitten im Lauf mit M-21 enden, jeweils mit einer Datei, die
     nachweislich länger braucht.
  4. **Die Grenzen von M-23 stehen doppelt** (`Kernbild` in io, Text in `Texte` in ui), ohne gemeinsamen Test.
     - **T-9:** öffentliche Konstanten in `BildDatei` (N-61 Nr. 3).
     - **T-10:** `Dateien` bekommt öffentliche Konstanten `BILD_MIN_KANTE`, `BILD_MAX_KANTE`, `BILD_MAX_PIXEL`, die auf
       `BildDatei` verweisen.
     - **T-11:** `Texte` bildet den Text von M-23 aus diesen Konstanten, nicht aus festen Zahlen. Ein ui-Test prüft den
       Text; ui importiert dabei nichts aus `bild`.
  5. **`Kernbild.ueberschreiben()` hat noch keinen Aufrufer:** **T-9** ruft es im `finally` der Fassade auf (S-6). Ein
     Test zeigt, dass die Kernbytes nach dem Lesen nur Nullen enthalten.
  6. **Stilhinweise in `JpegPruefungTest`:** offen, kein Auftrag.
- **N-67 Aufträge an T-7 aus T-6 (D-21, D-22, AK-8, AK-13; G-119).**
  1. **Farbangaben im PNG:** T-7 misst, ob das Weglassen von `sRGB`, `gAMA`, `iCCP` und `cHRM` die Deutung des
     JDK-Lesers ändert. Verglichen werden die Grauwerte nach D-22 aus der Originaldatei und aus den Kernbytes, an
     eigenen Dateien je Block und an den gültigen Dateien des Prüfstands mit diesen Blöcken.
     - Ergebnis „gleich“: nichts zu tun.
     - Ergebnis „verschieden“: Das ist der Fall der angenommenen Grenze G-119 (Farbprofile werden nicht angewandt).
       T-7 nennt die größte Abweichung der Grauwerte als Zahl für G-119, und die Hauptsitzung entscheidet.
     - Eine Ablehnung (M-7) wegen dieser Blöcke führt T-7 **nicht** ein: Solche Blöcke sind in Bildschirmfotos häufig
       (Vermutung), eine Ablehnung wäre ein Fehlalarm.
  2. **Kernbytes gleich Datei:** Für alle gültigen Dateien des Prüfstands und alle gezeichneten Prüfbilder aus T-4
     liest der JDK-Leser die Kernbytes pixelgleich wie die Originaldatei. Ausnahmen gibt es nur nach Nr. 1, als
     benannte Liste mit Begründung.
  3. **AK-8:** Der Dekodier-Zähler zeigt 0 bei `kopf-riesig-png` und `kopf-riesig-jpeg`. Das ist ein paketinterner
     Zähler in `BildDekodierer`, nur für Tests.
  4. **EXIF-Drehung:** eigene Datei mit Kanten ≥ 20 (N-64 Nr. 3).
- **N-68 Nicht geprüft nach T-6 (Kap. 17).**
  - JFIF-Messung nur bei Grundlinien-JPEG mit Abtastung 1×1 und 4:2:0; progressive JPEG und andere Unterabtastungen
    nicht.
  - Das Überschreiben der Zwischenpuffer hat keinen direkten Test.
  - Zeitgrenzen der Vorprüfung nur im vollen Lauf, nicht gezielt unter Last.
  - Fehlalarm-Risiko der JFIF-Regel an echten Dateien (N-63 Nr. 4).
  - dependency-check nicht ausgeführt; T-6 bringt keine neue Abhängigkeit.
  - Die übrigen Punkte aus N-23, N-49 und N-57.
- **N-69 Vermutungen statt Messung in N-60 bis N-68.**
  1. N-63 Nr. 4: dass der JDK-Schreiber JFIF mit den Komponentenkennungen 1, 2, 3 schreibt und die Prüfbilder aus T-4
     darum die JFIF-Regel bestehen.
  2. N-67 Nr. 1: dass `sRGB`, `gAMA` und `iCCP` in Bildschirmfotos häufig sind.
  3. N-63 Nr. 3: dass JFIF nach dem Scan in echten Dateien selten ist.
- **N-70 Nächster Task: T-7** (Dekodieren und Graustufen) mit N-43, N-56 Nr. 1, N-64 und N-67.


**Nachtrag nach T-7 (16.12.2026).** Grundlage: der Code von T-7 (Commit `f5025ad`, Tag `bild-t7-dekodieren`) in
`skillshield-io/src/main/java/de/skillshield/io/bild/` (`BildDekodierer`, `Graustufen`), die Tests im selben
Testpaket, der Bericht des engineers (A-T7-1 bis A-T7-3) und die Prüfergebnisse. Es gilt dieselbe Entscheidungsregel
wie oben. N-71 bis N-83 gehen dem Text davor vor, wo beide sich widersprechen.

- **N-71 T-7 abgenommen (Kap. 14 T-7).** 2 Engineer-Durchläufe. Ergebnis: reviewer PASS, security PASS (höchste Schwere
  niedrig), qa PASS.
- **N-72 A-T7-1: Wahl des Bildlesers (berichtigt D-21, Kap. 6.2, Kap. 9).** Angenommen.
  1. **Umsetzung:** `BildDekodierer.leser(Kernbild.Art)` holt die Anbieter über
     `IIORegistry.getDefaultInstance().getServiceProviders(ImageReaderSpi.class, true)`. Daraus nimmt es genau den
     Anbieter, der beide Bedingungen erfüllt:
     - sein Klassenname ist der feste Name (`com.sun.imageio.plugins.png.PNGImageReaderSpi` bzw.
       `com.sun.imageio.plugins.jpeg.JPEGImageReaderSpi`);
     - sein Modul ist das Modul des JDK (`getModule() == ImageIO.class.getModule()`).

     Den Leser erzeugt `createReaderInstance()`. Fehlt ein solcher Anbieter, ist das M-7.
  2. **Grund:** Der unveränderte `LeseStellenTest` meldet `ImageIO.getImageReadersByFormatName`, weil der Name den
     Teilstring `getImage` enthält. Die neue Wahl ist strenger als D-21: Ein fremdes Paket mit gleichem Klassennamen
     wird über den Modulvergleich ausgeschlossen.
  3. **D-21 heißt jetzt:** „`BildDekodierer` wählt aus den angemeldeten Anbietern des Standardregisters genau den
     Anbieter mit dem festen Klassennamen **und** dem Modul des JDK und erzeugt den Leser über diesen Anbieter.“
     `ImageIO.getImageReadersByFormatName` wird nicht verwendet. Kap. 6.2 folgt dem Code.
  4. **Kap. 9, `BildDekodiererWaechterTest`:** Pflicht sind der Modulvergleich und `createReaderInstance`. Verboten
     bleiben `ImageIO.read`, `createImageInputStream`, `FileCacheImageInputStream` und `scanForPlugins`. Erlaubt ist
     genau ein `ImageIO.setUseCache(false)` (N-7).
- **N-73 A-T7-2: Fristablauf beim Dekodieren und bei den Graustufen (D-24, Kap. 8.2).** Angenommen.
  1. **Stand:**
     - Läuft die Frist in `BildDekodierer.dekodieren` ab, wird sie dort direkt zu `DateiAbgelehnt(ZU_AUFWENDIG)` (M-21).
     - In `Graustufen.aus` fliegt `Frist.Abgelaufen` (ungeprüft) durch.
  2. **Auftrag an T-9:**
     - `BildDatei` bildet beides auf M-21 ab: `DateiAbgelehnt` mit M-21 unverändert weiter, `Frist.Abgelaufen` aus jedem
       Schritt zu M-21 (D-24).
     - Im `finally` der Fassade werden `Kernbild.ueberschreiben()` und `Graubild.ueberschreiben()` aufgerufen, auch bei
       Ablehnung und Fristablauf.
     - Je ein Test mit verkürzter Frist in Dekodieren und Graustufen.
- **N-74 A-T7-3: Schnittstelle der Graustufen und wem die Puffer gehören (D-22, S-6).** Angenommen.
  1. **Signaturen:** `Graustufen.faktor(int breite, int hoehe)` liefert den wirksamen Faktor nach N-43 Nr. 1.
     `Graustufen.aus(BufferedImage bild, int faktor, Frist frist)` liefert
     `Graubild(byte[] grau, int breite, int hoehe)`. Ein ungültiger Faktor ergibt `IllegalArgumentException` mit festem
     Text. Kap. 6.2 folgt dem Code.
  2. **Wem die Puffer gehören:**
     - Zwischenpuffer überschreibt `Graustufen` selbst im `finally`.
     - Das Ergebnis `Graubild` überschreibt der **Aufrufer**, also T-9 in der Fassade nach der Erkennung.
     - `TesseractAnbindung` (T-8) überschreibt ihren nativen Puffer selbst (N-15 Nr. 7) und gibt `grau` unverändert
       zurück; sie überschreibt das übergebene Feld nicht, weil es der Fassade gehört.
- **N-75 Paketinterne Test-Naht im Dekodierer (Kap. 9).** `BildDekodierer.dekodieren(Kernbild, Frist,
  Consumer<ImageReader> vorDemLesen)` ist eine Naht nur für Tests (Speichermangel → M-21). Der gewöhnliche Einstieg
  `dekodieren(Kernbild, Frist)` ruft sie mit einem leeren Lambda auf. **Auftrag an T-9** (niedriger Hinweis der
  security): Eine Wächterregel in `BildDekodiererWaechterTest` verlangt, dass die Naht in den Hauptquellen genau
  einmal aufgerufen wird, und zwar mit einem leeren Lambda. Jeder weitere Aufruf in Hauptquellen ist verboten.
- **N-76 G-119 neu gefasst: Farbangaben und Farbprofile (D-20, N-67 Nr. 1).**
  1. **Messung T-7:**
     - PNG mit `sRGB`, `gAMA`, `iCCP` oder `cHRM`: 40 Fälle, Abweichung der Grauwerte zwischen Original und Kernbytes 0.
     - JPEG mit 3 Komponenten und eingebettetem linearem ICC-Profil (`APP2`, entfällt in den Kernbytes): Die Grauwerte
       aus den Kernbytes weichen vom Lesen der Originaldatei um bis zu 56 von 255 ab, bei allen Pixeln (768 von 768
       im Messbild).
  2. **Entscheidung der Hauptsitzung: keine Ablehnung.** Begründung:
     - fehlalarmärmer;
     - es verlässt kein Klartext ungeprüft das Gerät, die Ausgabe ist nur der erkannte Text;
     - die Rückfrage „Text vor Weitergabe prüfen“ bleibt Pflicht.

     Das ist eine **benannte Ausnahme** vom Grundsatz in D-20 („wo der Leser anders lesen könnte, wird abgelehnt“). Sie
     gilt nur für Farbprofile in JPEG (`APP2` ICC) und die vier PNG-Farbangaben. Die Folge ist höchstens schlechter
     lesbarer Text, kein Leck.
  3. **G-119, neuer Wortlaut (für T-14):** „Farbprofile werden nicht angewandt. Bei PNG-Bildern ändert das in der
     Messung nichts. Bei JPEG-Bildern mit eingebettetem Farbprofil kann die Helligkeit deutlich abweichen (gemessen bis
     zu 56 von 255 Stufen); Text kann dann schlechter erkannt werden.“
  4. **Nicht geprüft:** andere Profile als das lineare Messprofil, progressive JPEG mit Profil, Wirkung auf die
     Erkennung (Wiederfinden) bei solchen Bildern.
- **N-77 Messwerte aus T-7 (AK-8, AK-13, AK-14, AK-39; N-63 Nr. 4, N-67 Nr. 2).**
  1. **Kernbytes gleich Datei:** 43 gültige Dateien des Prüfstands und 261 gezeichnete Prüfbilder (PNG 195, JPEG 66)
     ergeben aus den Kernbytes dieselben Grauwerte wie aus dem Original. Ausnahmen bestehen nur nach N-76.
  2. **JFIF-Regel (N-63):** 0 Ablehnungen unter den gezeichneten JPEG-Prüfbildern. Die Vermutung N-69 Nr. 1 ist damit
     für diese Bilder belegt. Der Teil von N-63 Nr. 4 für T-9 bleibt als Wiederholung über die Fassade bestehen.
  3. **25 Megapixel (AK-39):**
     - qa, großer Heap: Heap-Spitze 100 MiB (PNG grau) und 221 MiB (JPEG YCbCr);
     - engineer, mit `-Xmx1g`: 53 MiB und 165 MiB. Diese Werte hat nur der engineer gemessen.

     AK-39 ist erfüllt.
  4. **AK-8:** Der Dekodier-Zähler `BildDekodierer.dekodierungen()` zeigt 0 bei den Dateien mit riesigem Kopf.
- **N-78 AK-58 (ohne Bildschirm).** Bisher nur über Quelltext-Wächter belegt. Der echte Lauf ohne Bildschirm bleibt bei
  **T-12** (zweite JVM, `java.awt.headless=true`, ein Bild laden und erkennen). Kap. 15: AK-58 → T-7 (Wächter), T-12
  (Lauf).
- **N-79 Offene niedrige Hinweise (fortgeschrieben, wie N-66).**
  1. **Frist-Test mit 200 ms:** Er könnte unter extremer Last schon vor der Naht auslösen; dann schlägt die
     Zählerprüfung fehl. Im vollen Lauf ist das nicht aufgetreten. Offen, kein Auftrag. Schlägt der Test einmal an,
     prüft die qa zuerst die Last, bevor sie FAIL meldet.
  2. **Aus T-6 weiter offen:** Überlauf `b.length + PUFFER_ZUSCHLAG` nahe 2 GiB (nicht erreichbar; Absicherung in T-10,
     N-61 Nr. 3 und N-66 Nr. 1); Begründung in `jfifMehrdeutig()` (N-66 Nr. 2, spätestens T-14).
  3. **`getRGB` bei Graubildern** nutzt die Farbumrechnung des JDK. Der Test belegt die Gleichheit Byte für Byte mit
     der Messfassung (`OcrMessHilfe`); die Werte aus T-5 gelten darum auch für das Produkt. Kein Auftrag. Ändert ein
     späteres JDK die Umrechnung, schlägt dieser Test an.
- **N-80 Aufträge an T-8 bis T-14 aus T-7.**
  1. **T-8:** Puffer nach N-74 Nr. 2. Die Voraussetzungen vor dem Start stehen in N-83.
  2. **T-9:**
     - Fristabbildung und Überschreiben im `finally` (N-73);
     - Wächterregel für die Naht (N-75);
     - JFIF-Zählung über die Fassade (N-77 Nr. 2);
     - eigene EXIF-Datei mit Kanten ≥ 20 (N-64), falls T-7 sie nicht schon in einer wiederverwendbaren Testhilfe
       angelegt hat.
  3. **T-12:** AK-58 im echten Lauf ohne Bildschirm (N-78); das Ablehnen eines fremden Leser-Pakets praktisch zeigen
     (N-81).
  4. **T-13:** Bei den Prüfbildern ändert sich nichts. Gemessen wird mit `Graustufen` statt `OcrMessHilfe`; dass beide
     gleich rechnen, ist belegt (N-79 Nr. 3).
  5. **T-14:** G-119 im neuen Wortlaut (N-76 Nr. 3).
  6. **T-10 und T-11:** keine Änderung durch T-7.
- **N-81 Nicht geprüft nach T-7 (Kap. 17).**
  - Die Ablehnung eines fremden Leser-Pakets im Klassenpfad praktisch, mit einem echten fremden Anbieter (T-12).
  - Lange native JPEG-Schritte gegen die Frist (G-116, T-9).
  - Andere ICC-Profile und progressive JPEG mit Profil (N-76 Nr. 4).
  - Heap-Spitze bei 25 MP mit `-Xmx1g`: nur vom engineer gemessen.
  - AK-58 im echten Lauf (N-78).
  - dependency-check nicht ausgeführt.
  - Die übrigen Punkte aus N-23, N-49, N-57 und N-68.
- **N-82 Vermutungen statt Messung in N-71 bis N-81.**
  1. N-76 Nr. 2: dass eine Abweichung der Helligkeit nur die Lesbarkeit verschlechtert und nie zusätzlichen Text
     sichtbar macht, der im Original nicht zu lesen wäre.
  2. N-79 Nr. 1: dass der Frist-Test nur unter extremer Last vor der Naht auslöst.
- **N-83 Nächster Task: T-8** (Anbindung der Texterkennung) mit N-15, N-40, N-41, N-44, N-47 Nr. 1, N-55 Nr. 3, N-56 Nr.
  2 und N-74. **Vor dem Start prüft die Hauptsitzung:**
  - ob `jnidispatch.dll` am festen Ort liegt (F-19 Weg (a), N-41). Fehlt sie, gilt der Halt nach N-3 Nr. 4: Den Ort
    beschreibt nur der Nutzer bzw. die IT;
  - ob die Rechte und der Besitzer am festen Ort unverändert sind (N-55).


**Nachtrag nach T-8 (16.12.2026).** Grundlage: der Code von T-8 (Commit `e477148`, Tag `bild-t8-texterkennung`):
`Texterkennung`, `Dateien`, `bild/TesseractAnbindung`, `bild/OrtPruefung`, `bild/SprachPruefung`, `bild/TsvLeser`, die
Tests im Testpaket `io/bild` und `BildBibliothekWaechterTest` (app). Dazu der Bericht des engineers (A-T8-1 bis
A-T8-7), die Messung der security am festen Ort und die Prüfergebnisse. Es gilt dieselbe Entscheidungsregel wie oben.
N-84 bis N-97 gehen dem Text davor vor, wo beide sich widersprechen.

- **N-84 T-8 abgenommen (Kap. 14 T-8).** 3 Engineer-Durchläufe.
  1. **Verlauf:**
     - D1: reviewer FAIL (Zeilenlänge; der Test zu AK-33 fehlte).
     - D2: qa FAIL. `TestdatenSynthetischTest` in core war rot wegen Ziffernketten in neuen TSV-Testdaten (N-90).
     - D3: reviewer PASS, security PASS ohne Mangel, qa PASS.
  2. **Testzahlen nach T-8**, in Klammern übersprungen: core 8339, io 2442 (18), vault 360, ui 1320 (6), app 380,
     IT 89 (17).
  3. `TesseractAnbindung.java` hat 329 Zeilen (Grenze 400, D-19).
- **N-85 A-T8-1: Wer als Systemkonto gilt (Entscheidung der Hauptsitzung nach Halt des engineers, N-40 Nr. 4).**
  1. **Befund:** Der Name der Administratoren-Gruppe hängt von der Sprache des Betriebssystems ab.
     `lookupPrincipalByName` löst weder den SID-Text noch den englischen Namen auf.
  2. **Regel (umgesetzt in `OrtPruefung`).** Der Besitzer ist ein Systemkonto, wenn er
     - `equals` dem aufgelösten `NT AUTHORITY\SYSTEM` oder `NT SERVICE\TrustedInstaller` ist (beide Namen sind in jeder
       Sprache gleich), **oder**
     - ein `GroupPrincipal` ist, dessen `hashCode()` dem Hash des SID-Textes der Administratoren-Gruppe gleicht.

     Alles Unklare lehnt ab (M-24 bzw. M-25). Stolperdraht-Tests gegen das echte JDK schlagen an, wenn sich das
     Verhalten ändert.
  3. **Bewertung:** Die Regel beruht auf Verhalten des JDK (Temurin 21.0.13), das nicht zugesichert ist. Die security
     wertet sie als niedrig und vertretbar, weil sich eine Gleichheit des Hashs nur mit Administratorrechten
     herbeiführen lässt. Angenommen. N-40 Nr. 2 und 4 sind damit erfüllt.
  4. **Neue bekannte Grenze G-124: Erkennen der Administratoren-Gruppe.** „Das Programm erkennt die Gruppe der
     Administratoren als Besitzer über ein Verhalten von Java, das nicht zugesichert ist. Ändert eine neue Java-Fassung
     dieses Verhalten, lehnt das Programm Bilder mit M-24 oder M-25 ab, bis es angepasst ist; ein Leck entsteht dadurch
     nicht.“ Den `bekannteGrenze…`-Test schreibt T-14; `DateiGrenzenVollstaendigTest` umfasst dann G-99 bis G-124.
  5. **Folge für T-14 (IT-Anleitung):**
     - Besitzer des festen Ortes und aller geprüften Dateien muss SYSTEM, TrustedInstaller oder die Gruppe der
       Administratoren sein.
     - Bei jedem Wechsel der Java-Fassung laufen die Tests des Programms (die Stolperdrähte), bevor die Fassung
       ausgerollt wird.
- **N-86 A-T8-2: eigener Prüfer `bild/OrtPruefung` (berichtigt N-40 Nr. 4, Kap. 9).** Angenommen.
  1. Die Rechte- und Besitzerprüfung steht in `bild/OrtPruefung`, nicht in `TesseractAnbindung`. Das hält D-19 ein:
     keine bibliotheksfreie Logik in der Datei der Bibliothek.
  2. Die Ausnahme in `LeseStellenTest` gilt **nur** für `OrtPruefung.java` und nur für `Files.isRegularFile`,
     `Files.isDirectory`, `Files.size`, `Files.isWritable`, `Files.getOwner`, genau ein `Path.of` und genau ein
     `lookupPrincipalByName`. Inhalt wird nie gelesen (AK-53).
- **N-87 A-T8-3 bis A-T8-7 (D-23, D-25; Kap. 6.1, 6.2).** Alle angenommen; Kap. 6 folgt dem Code.
  1. **A-T8-3, `TsvLeser`:**
     - `wortZeile` trägt eine laufende Zeilennummer, aus Block, Absatz und Zeile gebildet.
     - Die Sicherheit wird abgerundet; ein negativer Wert wird 0; ein Wert über 100 ist M-27.
     - Folge für T-9 (D-25): Die Grenze 60/59 gilt auf dem abgerundeten Wert. Die Regel „bei Kommazahlen der Wert vor
       der Rundung“ aus D-25 ist damit ersetzt: 59,9 wird 59 und ist unsicher wie vorher.
  2. **A-T8-4, paketinterne Nähte für Tests** (`Nativ.erkennen(Supplier<Tess>, …)` und weitere):
     - `TesseractAnbindung` ist öffentlich und hat einen parameterlosen Konstruktor. `Dateien.standardTexterkennung()`
       liefert sie.
     - Auftrag an T-9: Der Wächter prüft, dass die Nähte in Hauptquellen nur am vorgesehenen Ort mit den festen
       Werten aufgerufen werden (wie N-75).
  3. **A-T8-5, `SprachPruefung.fehlende`:** liefert 3, also M-25 „beide“, auch bei zusätzlichen oder doppelten
     Einträgen. Das ist fehlalarmärmer als raten.
  4. **A-T8-6, `LogikArchitekturTest`:** erst in T-11, wie Kap. 14 T-11 es vorsieht; kein Widerspruch.
  5. **A-T8-7, Freigabe:** Native Puffer und Instanzen werden über `leise(Runnable)` freigegeben. Ein Fehler bei der
     Freigabe überdeckt nie die eigentliche Ablehnung.
- **N-88 Fünfte feste JNA-Eigenschaft (N-15 Nr. 1, N-14, Kap. 8.2).** Auf Hinweis der security setzt die Halteklasse
  zusätzlich `jna.boot.library.name = jnidispatch`. Damit sind es fünf feste Eigenschaften: `jna.boot.library.path`,
  `jna.boot.library.name`, `jna.nosys`, `jna.noclasspath`, `jna.nounpack`. Alle stehen als Konstanten in der
  Halteklasse; `TesseractWaechterTest` verlangt sie. N-15 Nr. 1 und Kap. 18 A-6 heißen jetzt „fünf“ statt „vier“.
- **N-89 F-20 umgesetzt (N-20, N-41 Nr. 2).**
  - Tess4J ist samt den acht Ausschlüssen aus io-POM und Parent entfernt.
  - `WegAProbe` und `TesseractWegAMessungTest` (5 Tests) sind gelöscht. Das ist eine benannte Abweichung von Kap. 11
    („Kein Test entfällt“), begründet in N-20.
- **N-90 Lehre: Wächter wirken über Modulgrenzen (Kap. 9, 11, 14).** `TestdatenSynthetischTest` in core prüft auch die
  Testquellen von io und zählt Ziffern über Tabulator, Punkt und Leerzeichen hinweg. **Auftrag an alle weiteren
  Tasks:**
  - Vor der Übergabe laufen die Wächter- und Siegeltests **aller** Module, nicht nur des eigenen (`*Waechter*Test`,
    `*Siegel*Test`, `TestdatenSynthetischTest`, `TestdatenWaechterTest`).
  - Testdaten mit Ziffern werden zur Laufzeit zusammengesetzt (wie `BildTestwerte`, A-T4-2).
- **N-91 Messung der security am festen Ort (N-55 Nr. 3 erledigt).**
  - Die Prüfsummen von `deu.traineddata`, `eng.traineddata` und `libtesseract-5.dll` stimmen mit `messung-t2.txt`
    überein.
  - Rechte: SYSTEM und Administratoren Vollzugriff, Benutzer nur Lesen und Ausführen.
  - Besitzer ist überall die Gruppe der Administratoren. `Files.isWritable` liefert überall false.
- **N-92 Offen: `jnidispatch.dll` fehlt am festen Ort (N-3 Nr. 4, N-41, N-83).**
  1. **Stand:** Die Datei liegt weiter nicht am festen Ort; der Nutzer ist gebeten, sie abzulegen.
     `TesseractAnbindungEchtTest.derStandardwegAmFestenOrt_erkenntDenProbetext` ist sichtbar übersprungen und damit
     **nicht geprüft**. Das Produkt meldet dort M-24 (gemessen); das ist richtig, solange die Datei fehlt.
  2. **Auftrag, sobald die Datei liegt:**
     - Die security misst nur lesend Besitzer, Rechte und SHA-256 der Datei. Soll: wie N-19, Besitzer nach N-85, nicht
       schreibbar.
     - Der genannte Test muss laufen und grün sein, und der Temp-Ordner bleibt leer.
  3. **Frist:** spätestens vor der Abnahme von T-12 (`BildLadeortIT`). Liegt die Datei bis dahin nicht am festen Ort,
     hält T-12 an.
- **N-93 `FesteTexterkennung` fehlt; Aufträge an T-9 (Kap. 10, 14 T-8, T-9).**
  1. **Befund:** Kap. 10 und Kap. 14 nennen die Klasse `FesteTexterkennung` (io-Test-JAR) bei T-8. Im Code gibt es
     sie **nicht**; T-8 testet über eigene Nähte und Attrappen in `TesseractAnbindungTest`. Das io-Modul baut bereits
     ein Test-JAR.
  2. **Entscheidung:** `FesteTexterkennung` wird **Teil von T-9**, als benannte Abweichung von Kap. 14. T-9 braucht
     sie für alle Fassadentests, T-11 für die Sitzung. Umfang wie Kap. 10:
     - feste Ausgabe mit Sicherheiten;
     - verlangsamt, mit Riegel;
     - „fehlt“ (M-24), „Modell fehlt“ (M-25), „defekt“ (M-27);
     - Ergebnis nach der Meldung (AK-37).

     Sie liegt im io-Testbaum so, dass das Test-JAR sie für ui enthält. Ihre Testdaten folgen N-90.
  3. **Weitere Aufträge an T-9:**
     - die Schnittstelle `Texterkennung` so benutzen, wie sie im Code steht (D-23);
     - N-61 (paketinterner Einstieg mit `Kernbild.Art`, öffentliche Grenzkonstanten in `BildDatei`);
     - N-64 (Ausnahme `jpeg-exif-drehung-90`, eigene EXIF-Datei);
     - N-73 (Frist → M-21, `ueberschreiben()` im `finally`);
     - N-74 (das `Graubild` gehört der Fassade);
     - N-75 und N-87 Nr. 2 (Wächter für die Nähte);
     - N-87 Nr. 1 (Grenze 60/59 auf dem abgerundeten Wert);
     - N-66 Nr. 3 (Frist mitten im Entpacken) und N-77 Nr. 2 (JFIF-Zählung über die Fassade).
- **N-94 Aufträge an T-10 bis T-14 aus T-8.**
  1. **T-10:** `Dateien.standardTexterkennung()` gibt es schon. `laden(q)` nutzt sie wie D-23, ohne eine zweite
     Erzeugung.
  2. **T-11:** `LogikArchitekturTest` erhält `Texterkennung` in der Positivliste (N-87 Nr. 4); die Sitzung bekommt die
     Umsetzung über den Konstruktor (Kap. 14 T-11).
  3. **T-12:**
     - AK-33 und AK-34 in der zweiten JVM;
     - der Ersatzweg von JNA (`extractFromResourcePath`), wenn das Laden über den absoluten Pfad scheitert, und ob
       `jna.nounpack` dort greift (Spuren im Temp-Ordner);
     - Start mit erhöhten Rechten: Erwartet ist M-24 (N-40 Nr. 5); gemessen wird es, wenn der Prüf-PC das ohne
       Änderung an der Umgebung zulässt, sonst „nicht geprüft“;
     - Wiederholung nach fehlgeschlagenem JNA-Start (AK-31) mit echtem JNA;
     - N-92 Nr. 3.
  4. **T-14:** G-124 und die IT-Anleitung nach N-85 Nr. 5. Der feste Ort mit fünf JNA-Eigenschaften ist ein Thema des
     Programms, nicht der IT. Rechte und Besitzer nach N-91 dienen als Beispiel für den Soll-Zustand.
- **N-95 Nicht geprüft nach T-8 (Kap. 17).**
  - Der Standardweg am festen Ort mit `jnidispatch.dll` (N-92).
  - Der Ersatzweg von JNA und `jna.nounpack` dort (T-12).
  - Native Ausgaben und Dateizugriffe von Tesseract (S-3).
  - Start mit erhöhten Rechten (erwartet M-24).
  - Wiederholung nach fehlgeschlagenem JNA-Start (AK-31), nur mit Attrappe belegt.
  - AK-33 und AK-34 in der zweiten JVM (T-12).
  - AK-59 (Prüfsumme, F-6 „nein“).
  - dependency-check nicht ausgeführt.
  - Die übrigen Punkte aus N-23, N-49, N-57, N-68 und N-81.
- **N-96 Vermutungen statt Messung in N-84 bis N-95.**
  1. N-85 Nr. 3: dass keine andere Gruppe ohne Administratorrechte einen SID-Text mit gleichem Hash bekommen kann. Das
     ist die Bewertung der security, nicht gemessen.
  2. N-85 Nr. 4: dass ein geändertes Verhalten des JDK nur zu Ablehnungen führt und nicht zu einer falschen Annahme.
     Für die Gruppenregel folgt das aus „alles Unklare lehnt ab“, belegt ist es nur für Temurin 21.0.13.
  3. N-94 Nr. 3: dass ein Start mit erhöhten Rechten M-24 ergibt (N-40 Nr. 5; `Files.isWritable` ist dann
     vermutlich true).
- **N-97 Nächster Task: T-9** (Fassade `BildDatei`) mit den Aufträgen aus N-93 Nr. 3. Offen bleibt daneben N-92
  (`jnidispatch.dll` am festen Ort, durch den Nutzer).


**Nachtrag nach T-9 (17.12.2026).** Grundlage: der Code von T-9 (`bild/BildDatei`, `bild/BildBereinigung`,
`bild/BildEinordnung`, `bild/Frist`, `Dateibericht`), der Test `FesteTexterkennung` (io-Testbaum, Paket `io`),
`DateiGrenzenVollstaendigTest` (app), der Bericht des engineers (A-T9-1 bis A-T9-7) und die Prüfergebnisse. Es gilt
dieselbe Entscheidungsregel wie oben. N-98 bis N-109 gehen dem Text davor vor, wo beide sich widersprechen.

- **N-98 T-9 abgenommen (Kap. 14 T-9).** reviewer PASS, security PASS, qa PASS im **vierten** Engineer-Durchlauf. Den
  vierten Durchlauf hat der Nutzer ausdrücklich genehmigt; das ist eine Ausnahme von der Höchstzahl von drei
  Durchläufen.
- **N-99 Abweichungen A-T9-1 bis A-T9-7.** Von der Hauptsitzung angenommen.
  1. **A-T9-1:** `FesteTexterkennung` ist in T-9 nachgeholt (N-93). Sie liegt im io-Testbaum im Paket `io` und kommt
     über das Test-JAR zu ui.
  2. **A-T9-2:** M-24 und M-25 kommen erst nach dem Dekodieren (N-100).
  3. **A-T9-3:** `laenge(int)` (Muster `PdfBereinigung`) entfällt in `BildBereinigung`. Kap. 6.2 folgt dem Code.
  4. **A-T9-4:** `MAX_PIXEL` ist `long` (wie `Kernbild`, N-61). Folge für T-10 und T-11 steht in N-105 Nr. 4.
  5. **A-T9-5, Zeilen im Bericht:**
     - Eine Zeile ist eine Zeile des bereinigten Textes mit mindestens einem Zeichen, das kein Leerraum ist.
     - „Zeilen mit unsicheren Wörtern“ sind die verschiedenen Zeilennummern aus `wortZeile` (N-87 Nr. 1) mit
       mindestens einem unsicheren Wort.

     D-25 ist damit präzisiert.
  6. **A-T9-6, `Frist`:** `bild/Frist` ist nicht `final`, damit Tests eine steuerbare Frist ableiten können; der
     Konstruktor ist paketintern. Eine Wächterregel verbietet `new Frist(` und `extends Frist` in Hauptquellen außerhalb
     von `Frist.java`.
  7. **A-T9-7:** Liefert die Erkennung eine nicht erlaubte Ablehnung oder `null`, wird das M-27. D-23 („die Umsetzung
     darf nur M-21, M-24, M-25, M-27 werfen“) ist damit in der Fassade durchgesetzt.
- **N-100 Neue Prüfreihenfolge (A-T9-2; berichtigt Kap. 8.2 und Kap. 18 A-11).**
  1. **Reihenfolge:** (1) bis (5) wie Kap. 8.2, dann (7) Dekodieren, (8) Graustufen und Vergrößerung, dann die
     Erkennung samt Verfügbarkeit: zuerst Rechte, Besitzer und Dateien (M-24, M-25), danach Laden, Initialisieren und
     Erkennen, zuletzt (10). Die Verfügbarkeit prüft die Umsetzung von `Texterkennung` selbst beim Aufruf (D-23).
  2. **Folge:** Fehlt Tesseract, gibt ein Bild, das sich nicht dekodieren lässt, M-7 und nicht M-24. Die Begründung von
     A-11 („ohne Tesseract erfährt der Anwender es sofort“) gilt nur noch für Bilder, die sich dekodieren lassen.
     Kap. 18 A-11 entfällt.
  3. **Auftrag an T-14:** Die Anleitung darf nicht behaupten, jedes Bild ergebe bei fehlender Texterkennung M-24. Sie
     sagt: „Fehlt die Texterkennung, meldet das Programm das bei jedem lesbaren Bild.“
  4. **Auftrag an T-11 und T-12:** Tests zu M-24 und M-25 über Sitzung und zweite JVM benutzen ein Bild, das sich
     dekodieren lässt.
- **N-101 Faden, Frist und hängende Erkennung, wie umgesetzt (D-24, G-116).**
  - Bei Zeitablauf (Frist plus 2 s Nachlauf) und bei Unterbrechung des Aufrufers bricht die Fassade den Auftrag mit
    `aufgabe.cancel(true)` ab und merkt den Faden als hängend. Ein spät zurückkehrender Faden legt kein Ergebnis mehr
    ab.
  - `Frist.Abgelaufen`, `OutOfMemoryError` und `CancellationException` werden M-21.
  - `MAX_HAENGENDE = 1`: Erst wenn zwei Fäden hängen, wird jedes weitere Bild sofort mit M-21 abgelehnt.
  - **Gleichzeitige Aufrufer werden nicht gezählt** und nicht begrenzt. Daraus folgt die Bedingung in N-102.
- **N-102 Bilder werden nacheinander gelesen; die Dateibytes werden überschrieben (Bedingung der security).**
  1. **T-10 (verbindlich):** Der öffentliche Einstieg `BildDatei.lesen(byte[], Dateiformat, Texterkennung)` (N-61)
     nimmt vor der Arbeit eine feste Sperre (`ReentrantLock`, fair). Er gibt sie erst frei, wenn die Fassade
     zurückkehrt, also mit Ergebnis, Ablehnung oder M-21 nach Fristablauf.
     - Die Frist von 60 s beginnt **nach** dem Erhalt der Sperre.
     - Ein hängender Faden hält die Sperre nicht; für ihn gilt weiter `MAX_HAENGENDE`.
     - Der paketinterne Einstieg bleibt nur für Tests im Paket `bild`. Ein Wächter verbietet seinen Aufruf aus
       Hauptquellen außerhalb von `BildDatei.java`.
  2. **T-10, Nachweis (Test `BildNacheinanderTest`, io):** Zwei Fäden rufen den öffentlichen Einstieg gleichzeitig auf.
     Die Erkennung ist eine verlangsamte `FesteTexterkennung` mit Riegel und zählt, wie viele Aufrufe gleichzeitig in
     `erkennen` sind. Soll: höchstens 1, beide Bilder geladen, das zweite erst nach dem ersten. Gegenprobe ohne Sperre
     über eine Testnaht: 2, damit der Test nachweislich anschlagen kann.
  3. **T-10, Dateibytes:** `Dateien.laden` überschreibt die gelesenen Bytes einer Bilddatei im `finally` mit 0, bei
     Ergebnis, Ablehnung und M-21. Test: Nach `laden` enthält das Feld nur Nullen (über eine paketinterne Naht in
     `Dateien`, nur für Tests). Ein hängender Faden liest die Dateibytes danach höchstens als Nullen; das ergibt M-7,
     kein Leck.
  4. **T-11:** Die Sitzung startet wie bisher nur einen Dateiauftrag zur Zeit (vorhandenes Verhalten). Ein Test in
     `SitzungBildTest` zeigt: Ein zweites Laden während eines laufenden Bildauftrags folgt dem vorhandenen Verhalten der
     Sitzung, und der Rückruf des ersten Auftrags wird nicht als Ergebnis des zweiten übernommen. Die Sperre aus Nr. 1
     bleibt die eigentliche Sicherung.
- **N-103 `DateiGrenzenVollstaendigTest` und eine Lehre (Kap. 11 Nr. 13, N-90).**
  1. Der Test kennt jetzt das Paket `bild` (G-99 bis G-124), und G-104 ist Pflicht. Der Zwischenstand nach Kap. 11
     Nr. 13 gilt damit ab T-9. Die Vollständigkeit aller Bild-Grenzen prüfen **T-13** (je Grenze ein
     `bekannteGrenze…`-Test, soweit messbar) und **T-14** (je Grenze ein Abschnitt der Anleitung).
  2. **Lehre für alle weiteren Tasks:** Vor der Abgabe lässt der engineer das **ganze Modul app** laufen, nicht nur
     Wächter mit Namensmuster. Zusammen mit N-90 gilt: alle Wächter- und Siegeltests aller Module **und** das ganze
     Modul app.
- **N-104 M-26 (D-10, D-25).** Bestätigt: M-26 greift erst ab mindestens 10 Wörtern, wenn mehr als die Hälfte unsicher
  ist. Unter 10 Wörtern gibt es kein M-26.
- **N-105 Präzisierung von T-10 (Kap. 14 T-10, N-61, N-65, N-66, N-90, N-102).** Zusätzlich zu Kap. 14 gilt:
  1. **Öffentlicher Einstieg:** `public static Ergebnis lesen(byte[] bytes, Dateiformat f, Texterkennung t)` in
     `BildDatei`.
     - Er bildet `PNG` → `Art.PNG` und `JPEG` → `Art.JPEG` ab; jedes andere Format ergibt `IllegalArgumentException`
       mit festem Text.
     - `bytes.length` > `Dateien.MAX_BILDDATEI` ergibt M-4.
     - Dazu die Sperre nach N-102 Nr. 1.
  2. **Bericht:** `Dateibericht.Bild` (9 Zahlen) und der Konstruktor mit `Optional<Bild>` bestehen seit T-9. T-10
     baut daraus `GeladeneDatei.bild(Dateiformat, String, Dateibericht.Bild)` mit dem Format `PNG` oder `JPEG`. Am
     Record selbst ändert sich nichts.
  3. **`Dateien`:** `MAX_BILDDATEI`, `laden(q, t)`, `laden(q)` mit `standardTexterkennung()` (N-94 Nr. 1), Überschreiben
     der Bytes (N-102 Nr. 3), Ausgabe UTF-8, M-22 beim Zurückübersetzen.
  4. **Konstanten für M-23 (N-66 Nr. 4):** `Dateien.BILD_MIN_KANTE` und `BILD_MAX_KANTE` (`int`) sowie `BILD_MAX_PIXEL`
     (**`long`**, A-T9-4) verweisen auf `BildDatei`. T-11 formatiert `BILD_MAX_PIXEL` als `long`.
  5. **Bestandstests:** Kap. 11 Nr. 2 bis 6. `DateiformatTest:32` wird von 7 auf 9 Werte geändert (N-4). Vor der Abgabe
     gilt N-103 Nr. 2.
  6. **Tests:** zusätzlich `BildNacheinanderTest` (N-102 Nr. 2). Der Test zu M-24 über die Fassade benutzt ein Bild,
     das sich dekodieren lässt (N-100 Nr. 4).
- **N-106 Kann-Liste aus den Prüfungen von T-9 (nicht verpflichtend).**
  - `assertNull` statt eines Umwegs.
  - Doppelte Assertions entfernen.
  - Einen Zeittest nicht an die Zahl der Frist-Abfragen koppeln.
  - Steuerzeichen innerhalb einer Zeile durch Leerzeichen ersetzen statt sie zu entfernen. Das darf nur geschehen,
    wenn die Korpus-Sätze danach fehlalarmfrei bleiben (AK-20); es ändert D-25 und braucht dann einen Nachtrag.

  Erledigt das ein späterer Task, der die Dateien ohnehin ändert, nennt er es im Bericht.
- **N-107 Offen und nicht geprüft nach T-9 (Kap. 17).**
  - Der Standardweg am festen Ort: `jnidispatch.dll` fehlt weiter. Die Frist aus N-92 bleibt: spätestens vor der
    Abnahme von T-12.
  - Echte und hängende native Erkennung über die Fassade; bisher nur mit `FesteTexterkennung` (T-12, T-13).
  - Gleichzeitige Aufrufe: bis T-10 nicht begrenzt (N-102).
  - Lange native JPEG-Schritte gegen die Frist (G-116).
  - dependency-check nicht ausgeführt.
  - Die übrigen Punkte aus N-95.
- **N-108 Vermutungen statt Messung in N-98 bis N-107.**
  1. N-102 Nr. 3: dass ein hängender Faden nach dem Überschreiben der Dateibytes höchstens M-7 erzeugt. Das folgt aus
     dem Ablauf (die Vorprüfung liest dann Nullen), ein Test dafür ist nicht vorgesehen.
  2. N-102 Nr. 4: dass die Sitzung heute schon nur einen Dateiauftrag zur Zeit startet. T-11 belegt es mit dem Test.
- **N-109 Nächster Task: T-10** mit Kap. 14 T-10 und N-105.


**Nachtrag nach T-10 (17.12.2026).** Grundlage: der Code von T-10 (`Dateien`, `Dateiformat`, `GeladeneDatei`,
`bild/BildDatei`, ui `Texte`), die Tests `BildEinstiegWaechterTest`, `BildNacheinanderTest`, `DateiAnleitungTest`,
`SpurenfreiheitIT`, `DateiProbe`, der Bericht des engineers (A-T10-1 bis A-T10-5) und die Prüfergebnisse. Es gilt
dieselbe Entscheidungsregel wie oben. N-110 bis N-118 gehen dem Text davor vor, wo beide sich widersprechen.

- **N-110 T-10 abgenommen (Kap. 14 T-10).** 2 Engineer-Durchläufe; reviewer PASS, security PASS ohne Mangel, qa PASS.
  Die Konstanten `Dateien.BILD_MIN_KANTE`, `BILD_MAX_KANTE` und `BILD_MAX_PIXEL` (`long`) verweisen auf `BildDatei`
  (N-105 Nr. 4). Der öffentliche Einstieg `BildDatei.lesen(byte[], Dateiformat, Texterkennung)` arbeitet mit fairer
  Sperre (N-102).
- **N-111 Abweichungen A-T10-1 bis A-T10-5.** Angenommen.
  1. **A-T10-1:** `Texte.dateiGeladen` und die Bild-Zeilen des Berichts entstanden schon in T-10. Laut reviewer ist
     das keine Abweichung, weil Kap. 14 T-10 sie nennt.
  2. **A-T10-2:** Naht `BildDatei.gesperrt(…, Supplier<Frist>)` für die Gegenprobe ohne Sperre.
     `BildEinstiegWaechterTest` verbietet ihren Aufruf aus Hauptquellen außerhalb von `BildDatei.java`, auch über
     statischen Import und Methodenverweis.
  3. **A-T10-3, weitere Bestandstests erweitert** (nur hinzugefügte Fälle, Regel für unerwartete Fälle):
     - G-15 mit beiden Formen von `laden`;
     - der Vorschlagsname `pseudonymisiert.txt`;
     - die Meldungsschleifen;
     - `DateiAnleitungTest` ist auf sieben Formate begrenzt, mit einem Stolperdraht für `.png/.jpg/.jpeg`, der bis
       T-14 läuft (Kap. 11 Nr. 13).
  4. **A-T10-4:** `laden(q)` erzeugt immer die Standard-Texterkennung. Dabei wird nichts geladen (Laden bei Bedarf,
     AK-33). Gemessen wird das in T-12 mit `BildNurBeiBedarfIT`.
  5. **A-T10-5:** Die Umstellung `.png` → `.gif` in `SpurenfreiheitIT` und `DateiProbe` ist aus T-12 vorgezogen
     (Kap. 11 Nr. 11). T-12 liefert dort nur noch die Bild-Fälle.
  6. **`Texte.MAL` ist öffentlich**, weil `ZugaenglichkeitTest` die Konstante braucht. Ohne weitere Folge.
- **N-112 Bedingung der security aus T-9 (N-102).** In T-10 erfüllt: Sperre, Gegenprobe, Überschreiben der
  Dateibytes. Offen ist nur noch der Teil für T-11 (N-113 Nr. 7).
- **N-113 Präzisierung von T-11 nach dem Stand des Codes (Kap. 14 T-11, Kap. 11 Nr. 7 und 12, D-26 bis D-28).**
  Zusätzlich zu Kap. 14 gilt verbindlich:
  1. **Sitzung und Erkennung:** Der vorhandene Konstruktor `Sitzung(scanner, zwischenablage, dialoge)` bleibt und
     ruft einen neuen Konstruktor mit `Texterkennung` auf, und zwar mit `Dateien.standardTexterkennung()`. Die Sitzung
     reicht die Erkennung an `Dateien.laden(q, t)` weiter. Tests übergeben `FesteTexterkennung`.
  2. **Rückübersetzung:** Die Prüfung vor dem Auftrag (heute `quelle.format() == Dateiformat.PDF`) wird zu
     `quelle.format() == Dateiformat.PDF || quelle.format().istBild()`. Ein Bild löst damit **keine** Erkennung mehr
     aus, es kommt sofort M-22, und der Zustand bleibt unverändert. Ein Test zeigt, dass die Erkennung dabei 0-mal
     aufgerufen wird. Die zweite Sicherung in `Dateien.zurueckuebersetzt` bleibt.
  3. **Text von M-22 (D-26):** wie geplant ein Text für alle Quellen: „Eine PDF-Datei oder ein Bild kann nicht
     zurückübersetzt werden. Bitte die pseudonymisierte Textdatei (.txt) wählen.“ Eine eigene Fassung je Quelle gibt
     es nicht. Der Platzhalter `<QUELLE>` in `MeldungenSiegelPdfTest` deckt die Änderung ab.
  4. **M-19, Wegsatz:** „Die Texterkennung folgt später.“ wird ersetzt durch „Bitte die Seite als PNG-Bild speichern
     und diese Datei öffnen.“ (Platzhalter `<WEGSATZ>`). `DateiMeldungenTest:151` prüft danach das Stichwort „PNG“
     statt „Texterkennung“ (Kap. 11 Nr. 7), mit Begründung im Bericht.
  5. **Grenzen von M-23 (N-66 Nr. 4):** `Texte` enthält heute eigene Zahlen (`BILD_MIN_KANTE`, `BILD_MAX_KANTE`,
     `BILD_MAX_PIXEL` als `int`). T-11 entfernt sie und benutzt `Dateien.BILD_MIN_KANTE`, `Dateien.BILD_MAX_KANTE` und
     `Dateien.BILD_MAX_PIXEL` (`long`). Der Text bleibt zeichengleich; ein Test belegt das.
  6. **Status, Rückfrage, Auswahl, Hinweis:**
     - Neuer Status `Texte.TEXTERKENNUNG_LAEUFT` („Texterkennung läuft …“) beim Laden eines Bildes; bei PDF bleibt
       `DATEI_WIRD_GELESEN`.
     - Neue `Rueckfrage.TEXTERKENNUNG` mit dem Text aus D-11, gestellt **als erste** Rückfrage in
       `dateiSpeichernAnfordern`, wenn die geladene Datei ein Bild ist (D-28). Vorgabe „Abbrechen“, Esc bricht ab.
     - `swing/DateiAuswahl.ENDUNGEN` bekommt `png`, `jpg`, `jpeg`. Der Filter für JPEG nennt **beide** Endungen,
       denn `format.endung()` liefert nur `jpg`.
     - `HINWEIS_DATEIEN` bekommt einen Satz zu Bilddateien („Bilder als PNG oder JPEG werden per Texterkennung
       gelesen; den Text vor der Weitergabe mit dem Bild vergleichen.“). Der Satz über Bilder in Office-Dateien und
       „Text in Bildern“ bei PDF bleibt.
  7. **Zweites Laden während eines Bildauftrags (Rest von N-102):** Test in `SitzungBildTest` mit verlangsamter
     `FesteTexterkennung`:
     - Solange der Bildauftrag läuft, startet `Datei laden` keinen zweiten Auftrag; die Funktion ist im Bedienzustand
       gesperrt, wie heute bei jeder Dateiarbeit.
     - Nach dem Ende ist sie wieder frei.
     - Ein später Rückruf eines abgelösten Auftrags wird nicht übernommen.
  8. **Bestandstests (Kap. 11 Nr. 7 und 12):**
     - `DateiMeldungenTest` (M-19 Zeile 151, M-22, M-23 bis M-27 mit Bild-Fassungen);
     - die Tests auf `HINWEIS_DATEIEN` (`DateiAblaufTest:437`, `:446`);
     - die Tests auf `DateiAuswahl.ENDUNGEN`;
     - `LogikArchitekturTest` (Positivliste um `Texterkennung`) und `DateiauswahlWaechterTest` (verbietet
       `de.skillshield.io.bild`).

     `ERLAUBTE_ENDUNGEN` und `MeldungenSiegelTest` (Kap. 11 Nr. 6) sind schon in T-10 umgestellt.
  9. **Vor der Abgabe (N-90, N-103, N-114):** die Wächter- und Siegeltests aller Module, das ganze Modul app und die
     ITs, weil T-11 Texte ändert, die ITs prüfen.
- **N-114 Lehren aus T-10 (für alle weiteren Tasks).**
  - Die ITs in app laufen über Surefire-Ausführungen (`paket-bauen`, `jar-tests`), nicht über failsafe.
  - Ein zweiter `verify` ohne `clean` scheitert in app im Shade-Schritt an einer doppelten Lizenzdatei. Das ist kein
    Codefehler; vor dem Lauf `clean`.
  - Die Zeilenlänge wird in Zeichen gezählt, nicht in Bytes.
  - Pflicht bleibt: das ganze Modul app vor der Abgabe (N-103). **Neu:** Ändert ein Task ein Verhalten, das ITs
    benutzen (Texte, Dateiwege, Formate, Start), laufen die ITs vor der Abgabe.
- **N-115 Kann-Liste aus den Prüfungen von T-10 (nicht verpflichtend).**
  - Eine gemeinsame Hilfe für `bildAbgesichert` und `pdfAusBytes`.
  - Die Anteilsrechnung von M-26 in `Texte` und in `BildEinordnung` über einen gemeinsamen Helfer.
- **N-116 Offen und nicht geprüft nach T-10 (Kap. 17).**
  - AK-3 mit einem Link auf eine Bilddatei: Auf dem Prüf-PC lassen sich keine Links anlegen.
  - Echte native Erkennung über `Dateien.laden(q)`: `jnidispatch.dll` fehlt. Die Frist aus N-92 bleibt: spätestens
    vor der Abnahme von T-12.
  - Hängende native Erkennung zusammen mit der Sperre (G-116).
  - dependency-check nicht ausgeführt.
  - Die übrigen Punkte aus N-107.
- **N-117 Vermutungen statt Messung in N-110 bis N-116.**
  1. N-113 Nr. 7: dass die Funktion „Datei laden“ während jeder Dateiarbeit gesperrt ist. Gelesen aus dem Sperrgrund
     in `Texte`, nicht für Bildaufträge gemessen; der Test in T-11 belegt es.
  2. N-113 Nr. 3: dass ein gemeinsamer Text für M-22 genügt, weil die Sitzung M-22 ohne Angabe der Quelle meldet.
- **N-118 Nächster Task: T-11** mit Kap. 14 T-11 und N-113.


**Nachtrag nach T-11 (17.12.2026).** Grundlage: der Code von T-11 (Commit `c01274a`, Tag `bild-t11-oberflaeche`),
der Bericht des engineers (A-T11-1 bis A-T11-4), die Prüfergebnisse der drei Durchläufe und die Prüfung des festen
Ortes durch die Hauptsitzung am 17.12.2026. Es gilt dieselbe Entscheidungsregel wie oben. N-119 bis N-130 gehen dem
Text davor vor, wo beide sich widersprechen.

- **N-119 T-11 abgenommen (Kap. 14 T-11).** 3 Engineer-Durchläufe.
  1. **Verlauf:**
     - D1: security FAIL (mittel): `Sitzung.fuerKiKopieren` legte Bildtext ohne `Rueckfrage.TEXTERKENNUNG` in die
       Zwischenablage. reviewer FAIL: AK-64 nicht erfüllt (der Hinweis enthielt nur einen Teil der fünf Aussagen).
     - D2: reviewer FAIL: Der neue Zweig „Zustand ändert sich während der Rückfrage → nicht kopieren“ hatte keinen Test.
     - D3: reviewer PASS, security PASS ohne Mangel, qa PASS.
  2. **Voller Lauf der qa**, in Klammern übersprungen:
     - core 8339, nur mit dem erlaubten Fehlschlag `LaufzeitUnterLastTest` (einzeln grün);
     - io 2564 (19), vault 360, ui 1361 (6), app 381 + 1, IT 89 (17).
- **N-120 Rückfrage auch vor „Für KI kopieren“ (ergänzt D-11, D-28, AK-46).**
  1. Ist ein Bild geladen, kommt `Rueckfrage.TEXTERKENNUNG` **vor jeder Ausgabe** des Textes, also vor dem Speichern
     und vor „Für KI kopieren“.
  2. Nach der Rückfrage wird erneut geprüft. Ist `(bild || unveraendert) && (zustand != GUELTIG ||
     !kopiertText.equals(textFuerKi()))`, wird **nicht** kopiert: Hat sich der Zustand während der Rückfrage geändert,
     geht nichts in die Zwischenablage.
  3. **Wächter:** `SitzungBildTest.jedeAusgabestelleDerHauptquellenIstBekanntUndBeiBildernHinterDerRueckfrage`
     (Konstante `AUFRUFE_ABLEGEN` = 3). **Regel für alle weiteren Tasks:** Jede neue Stelle, die Text ausgibt oder in
     die Zwischenablage legt, wird dort eingetragen und bei Bildern hinter die Rückfrage gelegt.
- **N-121 Strg+C auf markiertem Text bleibt ohne Rückfrage; neue bekannte Grenze G-125.**
  1. `textKopieren` (Strg+C auf einem markierten Ausschnitt der Eingabe) fragt bewusst nicht nach. Das ist das
     gewohnte Kopieren des Betriebssystems und gilt für alle Formate gleich; die security sieht darin keinen Mangel,
     weil es außerhalb von T-11 liegt.
  2. **G-125 Kopieren markierter Textteile:** „Wer im geladenen Text einen Ausschnitt markiert und mit Strg+C kopiert,
     bekommt den markierten Originaltext ohne Rückfrage, auch bei Bildern. Für die Weitergabe an eine KI ist ‚Für KI
     kopieren‘ zu benutzen.“
  3. Der `bekannteGrenze…`-Test und der Abschnitt in der Anleitung kommen in **T-14**. `DateiGrenzenVollstaendigTest`
     umfasst dann G-99 bis G-125.
- **N-122 Hinweistext (AK-64).** Entscheidung der Hauptsitzung: AK-64 geht dem Beispielsatz aus N-113 Nr. 6 vor; der
  Satz ist ersetzt. Der Wortlaut von `HINWEIS_DATEIEN` steht in
  `skillshield-ui/src/main/java/de/skillshield/ui/logik/Texte.java` und enthält alle fünf Aussagen von AK-64. A-T11-4
  entfällt damit.
- **N-123 Abweichungen und Umsetzung (Kap. 6.3, 9, 14 T-11; N-113).**
  1. **Abweichungen, alle angenommen:**
     - **A-T11-1:** Der Verbotseintrag in `DateiauswahlWaechterTest` wird als `Dateien.class.getPackageName() + ".bild"`
       gebildet. In `LogikArchitekturTest` entfällt eine Zusatzbehauptung; die Positivliste wächst von 12 auf 13
       Einträge (`Texterkennung`).
     - **A-T11-2:** Die Testhilfe `BildSitzungHilfe` benutzt `javax.imageio`, um Prüfbilder zu schreiben. Sie gehört
       in die Liste der Testquellen mit `javax.imageio` (N-10 Nr. 2).
     - **A-T11-3:** Ein abgelöster Auftrag lässt sich nur als später oder doppelter Rückruf prüfen. N-113 Nr. 7 ist so
       erfüllt.
  2. **Umgesetzt wie N-113:**
     - Konstruktor `Sitzung(scanner, zwischenablage, dialoge, Texterkennung)`; der alte nutzt
       `Dateien.standardTexterkennung()`.
     - `DateiAuftrag.laden(quelle, texterkennung)`.
     - Status `TEXTERKENNUNG_LAEUFT`.
     - `dateiZurueckuebersetzenAnfordern` lehnt PDF und Bild sofort mit M-22 ab.
     - `DateiAuswahl` mit `png`, `jpg`, `jpeg` (zehn Endungen).
     - Wegsatz von M-19, ein gemeinsamer Text M-22 für PDF und Bild, M-23 mit den Zahlen aus `Dateien.BILD_*`.
- **N-124 Aufträge aus T-11 an T-13 und T-14.**
  1. **T-14:** In `docs/betrieb/dateien-anleitung.md` sind die Zeilen 74 und 117 („Die Texterkennung folgt später.“)
     überholt. T-14 ersetzt sie nach dem neuen Wegsatz von M-19. Zeile 120 (Zitat von M-22) ist schon in T-11
     angepasst. Dazu kommen G-125 (N-121) und die Rückfrage vor „Für KI kopieren“ (N-120).
  2. **T-13 (Hinweis der qa):** Die Bildtests zu AK-5 starten mit leerem Zustand. Dass ein abgelehntes Bild einen
     **vorher geladenen** Stand unverändert lässt, ist für Bilder nur über den gemeinsamen Pfad belegt. T-13 ergänzt
     einen Test: erst eine Textdatei laden, dann ein Bild mit M-7, M-23, M-24 und M-26. Danach sind Text, Bericht,
     Funde und Zuordnung unverändert.
- **N-125 Was von T-12 ohne `jnidispatch.dll` geht (N-92; Kap. 14 T-12).** Stand 17.12.2026: Die Datei liegt
   weiterhin **nicht** im festen Ort. Ohne sie lädt das Produkt keine native Bibliothek und meldet M-24 nach der
   Prüfung durch `OrtPruefung`.
  1. **Ohne die Datei umsetzbar und prüfbar (T-12a):**
     - `SpurenfreiheitIT` und `DateiProbe` mit Bild-Fällen über `FesteTexterkennung`: Laden, Scan, Speichern, Abbruch,
       Zeitüberschreitung, M-25 und M-27 über die Testerkennung.
     - **M-24 auf dem echten Weg:** Standardweg ohne die Datei ergibt M-24. Dabei bleiben Temp-, Heim- und
       Arbeitsordner leer, und es entstehen kein Kindprozess und keine Verbindung.
     - `BildProtokollIT` [L] mit fester Ausgabe (AK-55, AK-57).
     - `BildNurBeiBedarfIT` (AK-33, Teil Klassen): Start und andere Formate laden keine Klasse aus `com.sun.jna`. Ob
       beim Laden eines Bildes bis zur Ablehnung M-24 eine JNA-Klasse geladen wird, wird gemessen und berichtet.
     - Die Liste der JDK-Bildleser und die Ablehnung eines fremden Leser-Pakets (N-72, N-80 Nr. 3).
     - AK-58: Lauf ohne Bildschirm mit `FesteTexterkennung`.
     - AK-62: Verweise in Metadaten, keine Verbindung.
     - `BildFestigkeitIT` als [L]-Teil: Prüfstand und 200 Zufallsbilder über das Produkt mit `FesteTexterkennung`,
       mit der Ausnahme aus N-64.
     - Fallen aus T-2 (Umgebung, Eigenschaften, Arbeitsordner) bis zur Ablehnung M-24: Aus keinem Fallenordner wird
       etwas geladen. Das ist ein Teilbeleg, weil nichts Natives geladen wird.
  2. **Nur mit der Datei am festen Ort (T-12b):**
     - `BildLadeortIT` [T] (AK-34 mit echtem Laden) und der Standardweg in `TesseractAnbindungEchtTest` (N-92 Nr. 2,
       samt Messung von Besitzer, Rechten und SHA-256 durch die security).
     - Die echte OpenSSL-Falle und alle Fallen mit nativem Laden (N-21 Nr. 1).
     - Der WER-Absturzbericht nach erzwungenem Absturz (N-21 Nr. 2).
     - Der Ersatzweg von JNA und `jna.nounpack` (N-94 Nr. 3).
     - Die Wiederholung nach fehlgeschlagenem JNA-Start mit echtem JNA (AK-31).
     - AK-33 vollständig (Laden erst beim ersten Bild), AK-40 [T], AK-54, AK-55 und AK-56 [T] mit echter Erkennung.
     - `BildProtokollIT` [T].
  3. **Nicht in dieser Umgebung prüfbar:** Start mit erhöhten Rechten (erwartet M-24, N-40 Nr. 5). Das bleibt „nicht
     geprüft“, außer der Nutzer startet einmal selbst mit erhöhten Rechten.
  4. **Empfehlung:**
     - T-12 wird geteilt. **T-12a** (Nr. 1) kann jetzt beginnen und durchläuft den vollen Ablauf (engineer,
       reviewer + security, qa).
     - **T-12b** (Nr. 2) ist ein eigener Task. Er beginnt erst, wenn der Nutzer `jnidispatch.dll` abgelegt hat und die
       Hauptsitzung den Ort nur lesend geprüft hat.
     - Die Frist aus N-92 gilt für T-12b. **T-13** braucht ebenfalls die echte Erkennung und folgt erst nach T-12b.
     - **T-14** braucht die Ergebnisse von T-13 und kommt danach.
     - Liegt die Datei nach T-12a nicht vor: Halt und Frage an den Nutzer.
- **N-126 Präzisierung von T-12 aus den Lehren (N-90, N-103, N-114).**
  - Die ITs in app laufen über die Surefire-Ausführungen `paket-bauen` und `jar-tests`, nicht über failsafe. Vor einem
    erneuten `verify` kommt `clean` (doppelte Lizenzdatei im Shade-Schritt).
  - Vor der Abgabe laufen das ganze Modul app, alle ITs und die Wächter- und Siegeltests aller Module.
  - In `SpurenfreiheitIT` und `DateiProbe` ist `.png` jetzt ein **angenommenes** Format. Abgelehnte Formate prüft
    `.gif` (A-T10-5). Neue Bild-Fälle benutzen `.png` und `.jpg`.
  - Tests zu M-24 und M-25 benutzen ein Bild, das sich dekodieren lässt (N-100 Nr. 4).
  - Jede neue Ausgabestelle kommt in den Wächter aus N-120 Nr. 3.
- **N-127 Offene niedrige Hinweise (nicht verpflichtend).**
  - Ein Leerzeichen vor `=` in `SitzungBildTest.java:49`.
  - Der Ausgabestellen-Wächter prüft den Quelltext und ist darum spröde (N-120 Nr. 3). Er bleibt; Änderungen an den
    Ausgabestellen erfordern seine Pflege.
  - Im Temp-Ordner des Nutzers liegt noch ein alter JNA-Ordner `jna--<Zahl>` aus der Messung ohne Einstellungen in
    T-2. Er gehört nicht zum Produkt. Löschen nur mit Zustimmung des Nutzers. Die Spurentests vergleichen umgelenkte,
    leere Ordner und sind davon nicht betroffen.
- **N-128 Nicht geprüft nach T-11 (Kap. 17).**
  - AK-63 und AK-66 sowie die Darstellung von AK-64 bei 900 px Breite (Bildschirm).
  - AK-47 [T] mit echter Erkennung.
  - AK-3 mit einem Link auf eine Bilddatei.
  - Der Standardweg der Texterkennung am festen Ort (Test übersprungen, N-92).
  - dependency-check nicht ausgeführt.
  - Die übrigen Punkte aus N-116.
- **N-129 Vermutungen statt Messung in N-119 bis N-128.**
  1. N-125 Nr. 1: dass das Produkt ohne `jnidispatch.dll` vor jedem nativen Laden mit M-24 abbricht. Gemessen ist M-24
     am Standardweg (N-92); ob dabei schon JNA-Klassen geladen werden, misst T-12a.
  2. N-125 Nr. 3: dass der Prüf-PC keinen Start mit erhöhten Rechten ohne Zutun des Nutzers zulässt.
- **N-130 Nächster Task: T-12a** nach N-125 Nr. 1 und N-126, sofern die Hauptsitzung der Teilung zustimmt. Sonst
  wartet T-12 als Ganzes auf `jnidispatch.dll` (N-92).


**Nachtrag nach T-12a (17.12.2026).** Grundlage: der Testcode von T-12a (Commit `c214379`, Tag
`bild-t12a-zweite-jvm`), der Bericht des engineers (A-T12a-1 bis A-T12a-3), die Prüfergebnisse und die lesende
Messung der security am festen Ort nach dem Ablegen von `jnidispatch.dll`. Es gilt dieselbe Entscheidungsregel wie
oben. N-131 bis N-140 gehen dem Text davor vor, wo beide sich widersprechen.

- **N-131 T-12a abgenommen (N-125 Nr. 1, N-130).** Die Hauptsitzung hat der Teilung in T-12a und T-12b zugestimmt.
  1. **Verlauf (2 Engineer-Durchläufe):**
     - D1: reviewer FAIL (eine Javadoc-Zeile über 120 Zeichen in `BildNurBeiBedarfIT`), security PASS.
     - D2: reviewer PASS, security PASS ohne Mangel, qa PASS.
  2. **Voller Lauf der qa**, in Klammern übersprungen:
     - core 8339, nur mit dem erlaubten Fehlschlag (einzeln grün);
     - io 2572 (19), vault 360, ui 1361 (6), app 386 + 1, IT 99 (17).
- **N-132 Neue Lage: `jnidispatch.dll` liegt am festen Ort (N-92 erfüllt).**
  1. Der Nutzer hat die Datei nach `C:\Program Files\Tesseract-OCR\` gelegt. Die security hat nur lesend gemessen:
     - 273 408 Byte, SHA-256 gleich dem Sollwert in `messung-t2.txt` (Abschnitt 6a);
     - Besitzer ist die Gruppe der Administratoren, Benutzer haben nur Lesen und Ausführen;
     - `OrtPruefung.festerOrt().pruefen()` meldet keinen Befund.
  2. `TesseractAnbindungEchtTest.derStandardwegAmFestenOrt_erkenntDenProbetext` läuft und ist grün (qa). Die Frist aus
     N-92 ist erfüllt.
  3. Übersprungen ist jetzt `derFesteOrtOhneJnidispatch_istM24_mitDenEchtenRechten`, weil seine Voraussetzung (Datei
     fehlt) nicht mehr gilt. Er zählt als „übersprungen (Umgebung)“, nie als bestanden. Die Systemeigenschaft
     `skillshield.texterkennung.pflicht` (D-30) darf ihn nicht zum Fehlschlag machen; das prüft T-12b (N-136 Nr. 12).
- **N-133 Umgesetzt in T-12a (nur Testcode; AK-33 Teil, AK-40 [L], AK-55, AK-57, AK-58, AK-62 Teil).**
  1. **io:** Testbrücke `bild/BildProbeQuellen` samt Test. Sie macht Prüfstand und Zufallsbilder für app erreichbar.
  2. **app, neue Hilfen:** `BildProbe`, `BildItHilfe`, `DateiProbeHilfeTest`.
  3. **app, neue Tests:**
     - `BildFestigkeitIT` [L]: Prüfstand mit 157 Dateien, 200 Zufallsbilder, AK-58, Gegenprobe Code 4; Ausnahme aus
       N-64.
     - `BildProtokollIT` [L]: AK-55, AK-57, AK-62 Teil, zwei Gegenproben.
     - `BildNurBeiBedarfIT`, Teil Klassen von AK-33: Start und alle Formate außer Bild laden 0 Klassen aus
       `com.sun.jna`.
     - `BildLeserIT`: sechs JDK-Bildleser. Ein fremder Anbieter wird im `@TempDir` per `javax.tools` und
       `--patch-module` übersetzt; er wird nie benutzt, und steht er allein da, ist das M-7.
  4. **app, erweiterte Tests:**
     - Bild-Fälle in `DateiProbe` und `SpurenfreiheitIT`: M-24 (nur über die Testerkennung), M-25 mit `zahl` 1 bis 3,
       M-27, M-21 und ein unvorgesehener Fehler, alles über `FesteTexterkennung`.
     - Die Listen in `BildBibliothekWaechterTest` sind erweitert.
- **N-134 Abweichungen A-T12a-1 bis A-T12a-3.** Angenommen.
  1. **A-T12a-1:** Folgendes ist nicht umgesetzt:
     - M-24 auf dem echten Standardweg;
     - die Fallen bis M-24;
     - die Messung der JNA-Klassen beim Laden eines Bildes.

     N-125 Nr. 1 ging vom Fehlen der Datei aus; mit der Datei am Ort darf kein Test vom Fehlen abhängen. M-24 ist nur
     über `FesteTexterkennung.fehlt()` belegt. Eigene leere Ordner bräuchten die paketinterne Naht von `OrtPruefung`,
     die aus app nicht erreichbar ist. **Bedingung der security:** für T-12a tragbar, in T-12b **zwingend** zu
     schließen (N-136 Nr. 1 bis 4).
  2. **A-T12a-2:** Die Brücke `BildProbeQuellen` im io-Testbaum ist nötig, weil Prüfstand und Zufallsbilder
     paketintern sind.
  3. **A-T12a-3:** `BildProbe` und `BildFestigkeitIT` laufen als [L]-Teil; der [T]-Teil folgt in T-12b.
- **N-135 M-24 am echten festen Ort ist nicht mehr herstellbar.**
  1. Auf dem Prüf-PC ist M-24 am echten festen Ort nur zu erzeugen, wenn man den Ort ändert. Das ist verboten.
     Einordnung: **„nicht geprüft am echten Ort“**, mit Ersatzbeleg:
     - `OrtPruefungTest` [L] mit allen Befunden in eigenen Ordnern;
     - die Messung der security in T-8 (N-91) und die Messung in T-2 (fehlende Datei ergibt `UnsatisfiedLinkError`);
     - der übersprungene Test aus N-132 Nr. 3, für Rechner ohne die Datei.

     Das ist keine bekannte Grenze für den Anwender, weil sich sein Verhalten nicht ändert. Es ist eine Lücke im
     Nachweis und steht in Kap. 17.
  2. **Die Fallen** prüft T-12b nicht mehr „bis M-24“, sondern **mit echtem Laden** (N-136 Nr. 5). Das ist der
     stärkere Beleg: Erkennung erfolgreich, kein Modul und kein Modell aus einem Fallenordner.
- **N-136 Aufgabe T-12b: zweite JVM mit echter Erkennung (Kap. 14 T-12; N-21, N-92, N-94, N-125 Nr. 2, N-134).**
  Voraussetzung: Die Hauptsitzung prüft vor dem Start nur lesend, dass Datei, Rechte und Besitzer wie in N-132 sind.
  Weicht etwas ab: Halt. Alle Tests sind [T]. Eine fehlende Voraussetzung führt zu „übersprungen“, mit
  `skillshield.texterkennung.pflicht=true` zum Fehlschlag (D-30).
  1. **Standardweg über die JAR (Pflicht aus N-134 Nr. 1; AK-33, AK-34, AK-54).** `BildStandardwegIT` (neu): zweite
     JVM mit `skillshield.jar`, Bild über `Dateien.laden(q)` **ohne** Attrappe.
     - Text erkannt;
     - JNA-Klassen erst beim ersten Bild geladen (`-Xlog:class+load`; Start und andere Formate 0);
     - `libtesseract-5.dll` und `jnidispatch.dll` nur aus dem festen Ort (Modulliste des Prozesses);
     - die fünf JNA-Eigenschaften im Kind gesetzt, mit festen Werten (N-88);
     - `jnidispatch.path` zeigt auf den festen Ort;
     - Temp-, Heim- und Arbeitsordner vor, während und nach dem Lauf leer (kein `jna--…`, keine `jna*.tmp`).
  2. **Kein Entpacken und kein Ersatzweg (N-94 Nr. 3).** Belegt für den Erfolgsweg aus Nr. 1: keine Datei im Temp und
     kein geladenes Modul außerhalb des festen Ortes und des Systems. Dass `extractFromResourcePath` beim **Scheitern**
     des Ladens über den absoluten Pfad nicht betreten wird, ist ohne Änderung des Ortes nicht herstellbar und bleibt
     „nicht geprüft“. Der Beleg dafür sind `jna.noclasspath=true` und die JAR ohne native Dateien
     (`TexterkennungJarIT`).
  3. **Erst beim ersten Bild (AK-33 vollständig).** `BildNurBeiBedarfIT` wird um den [T]-Teil erweitert: Beim Laden
     eines Bildes werden JNA-Klassen geladen, vorher keine. Ein zweites Bild lädt die Bibliothek nicht noch einmal neu
     (Zahl der geladenen Module gleich).
  4. **M-24 und M-25 auf dem echten Weg** sind auf dem Prüf-PC nicht herstellbar (N-135). Der Test aus N-132 Nr. 3
     bleibt für Rechner ohne die Datei.
  5. **Fallen mit echtem Laden (AK-34; N-21 Nr. 1).** `BildLadeortIT`:
     - Umgebungsvariablen `TESSDATA_PREFIX`, `TESSDATA`, `PATH`, `JNA_LIBRARY_PATH`, `OPENSSL_CONF`,
       `OPENSSL_MODULES` und `OPENSSL_ENGINES` zeigen auf Fallenordner.
     - Die Systemeigenschaften `jna.library.path`, `java.library.path`, `jna.boot.library.path`, `jna.tmpdir` und
       `jna.prefix` sind von außen auf Fallen gesetzt.
     - Im Arbeitsordner liegen Fallen-DLLs (`libtesseract-5.dll`, `libleptonica-6.dll`, `jnidispatch.dll`) und Fallen-
       Modelle; alle Fallen enthalten nur Text.

     Soll: Erkennung erfolgreich mit dem Probetext, kein Modul und kein Modell aus einem Fallenordner, Fallenordner
     unverändert.
  6. **Echte OpenSSL-Falle (N-21 Nr. 1).** Im `@TempDir` liegt eine `openssl.cnf`, die ein Provider- oder Engine-Modul
     aus dem Fallenordner laden will; `OPENSSL_CONF` zeigt darauf. Soll: kein Modul aus dem Fallenordner, Erkennung
     erfolgreich, keine Zeile auf den Fehlerströmen. Ob `libcrypto` die Datei **liest**, sieht kein Test; das bleibt
     „nicht geprüft“. Wird ein Fallenmodul geladen: Halt und Meldung an die Hauptsitzung.
  7. **Spuren, Ausgaben, Prozesse (AK-54, AK-55, AK-56).** `SpurenfreiheitIT` und `BildProtokollIT` bekommen je einen
     [T]-Teil mit echter Erkennung: Laden, Scan, Speichern als `.txt`, Abbruch.
     - Stdout und Stderr auf Prozessebene: 0 Zeilen außer den Marken des Tests; jede andere Zeile steht im Bericht
       (AK-55).
     - Kein neuer Kindprozess (`ProcessHandle`), keine Namensauflösung, kein neues Netzwerkmodul in der Modulliste
       (AK-56 auf Java- und Modulebene).
     - Native Verbindungen misst die security nur lesend mit einem Werkzeug des Betriebssystems während des Laufs,
       sonst „nicht geprüft“.
  8. **Festigkeit mit echter Erkennung (AK-40 [T]).** `BildFestigkeitIT`, [T]-Teil: Prüfstand und 200 Zufallsbilder
     über das Produkt mit echter Erkennung.
     - Kein Absturz und kein Hängen; jede Datei endet mit ihrem Sollwert oder „geladen“ (Ausnahme aus N-64).
     - Gesamtzeit im Bericht.
     - Eine Datei, die mit echter Erkennung anders endet als mit fester Ausgabe, ist ein Befund an die Hauptsitzung.
  9. **Wiederholung nach fehlgeschlagenem Start (AK-31).** Ohne Änderung des Ortes lässt sich ein fehlgeschlagener
     JNA-Start nicht erzeugen. Er bleibt mit der Attrappe aus T-8 belegt und mit echtem JNA „nicht geprüft“.
  10. **WER-Absturzbericht (N-21 Nr. 2), nur soweit ohne Eingriff ins System prüfbar.**
      - Ein erzwungener Absturz über die Testhilfe `TesseractProbe` mit einem manipulierten Modell als Kopie unter
        `target` (wie T-2; das Produkt liest Modelle nur am festen Ort, der nicht geändert werden darf).
      - Davor und danach werden nur **Namen und Anzahl** der Einträge gelesen, in den für das Konto lesbaren Ordnern
        der Absturzberichte (Berichtsordner von Windows unter ProgramData und unter LocalAppData, `CrashDumps`), nie
        der Inhalt.
      - Kein Ordner ist lesbar: „nicht geprüft“. Ein neuer Eintrag ist ein Befund für die IT-Vorgabe in T-14.
      - Keine Änderung an Einstellungen der Fehlerberichterstattung.
  11. **Start mit erhöhten Rechten:** „nicht geprüft“ (N-125 Nr. 3), außer der Nutzer startet einmal selbst.
  12. **Übersprungene Tests:** T-12b prüft, dass `derFesteOrtOhneJnidispatch_istM24_mitDenEchtenRechten` mit der
      Pflicht-Eigenschaft nicht fehlschlägt. Seine Voraussetzung ist „Datei fehlt“, nicht „Tesseract fehlt“. Die
      Zählung „übersprungen“ und „bestanden“ steht getrennt im Bericht.
  13. **Regeln für jede zweite JVM:**
      - eigener leerer Heim-, Temp- und Arbeitsordner unter `target` oder `@TempDir`; `USERPROFILE`, `LOCALAPPDATA`,
        `APPDATA`, `TEMP` und `TMP` umgelenkt;
      - Umgebung sonst leer außer `SystemRoot` und den gewollten Fallen;
      - `-XX:ErrorFile=NUL`, `-XX:-CreateCoredumpOnCrash`, `-XX:-UsePerfData`, `java.awt.headless=true`, `-Xmx1g`;
      - der Kindprozess wird im `finally` beendet;
      - **nichts** wird nach `C:\Program Files` geschrieben. Der feste Ort wird nur gelesen (Attribute, Modulliste,
        Prüfsumme durch die security);
      - kein Bildschirm, kein Netz, kein Download;
      - geschrieben wird nur unter `target` oder `@TempDir`.
  14. **Vor der Abgabe (N-90, N-103, N-114, N-126):** `clean`; das ganze Modul app samt aller ITs über die
      Surefire-Ausführungen; die Wächter- und Siegeltests aller Module. Neue Ausgabestellen gibt es nicht; falls doch,
      gilt N-120 Nr. 3.
  15. **AK:** 31 (Attrappe, N-136 Nr. 9), 33, 34, 40 [T], 54, 55 [T], 56 [T, Java- und Modulebene; nativ Prüfer],
      62 (Teil; lesender Zugriff auf Fallen „nicht geprüft“).
- **N-137 Hinweise aus den Prüfungen von T-12a (offen, kein Auftrag außer wo genannt).**
  - reviewer: Der Haken von `BildProbe` am Wurzel-Logger sieht nur das Java-Protokollsystem. Native Ausgaben prüft
    T-12b auf Prozessebene (N-136 Nr. 7).
  - reviewer: Die feste Liste der sechs Leser in `BildLeserIT` gehört zu Temurin 21.0.13. Bei einem JDK-Wechsel wird
    sie gepflegt; T-14 nennt das in der IT-Anleitung neben G-124.
  - qa: ui zählt 1361 Tests, der engineer nannte 1360. Die Ursache ist nicht ermittelt; ein fehlender Test ist nicht
    belegt. T-12b nennt die Zahlen je Modul aus dem Lauf, nicht aus dem Gedächtnis.
- **N-138 Nicht geprüft nach T-12a (Kap. 17).**
  - Alles mit echter Erkennung oder nativem Laden in der zweiten JVM (T-12b).
  - M-24 am echten festen Ort (N-135).
  - AK-62: ob auf eine Falle lesend zugegriffen wird.
  - Bildschirm (AK-63, AK-66, Darstellung AK-64).
  - Start mit erhöhten Rechten.
  - dependency-check nicht ausgeführt.
  - Die übrigen Punkte aus N-128.
- **N-139 Vermutungen statt Messung in N-131 bis N-138.**
  1. N-136 Nr. 10: dass die Berichtsordner von Windows für ein normales Konto lesbar sind und ein Bericht dort
     erscheinen würde.
  2. N-136 Nr. 6: dass `libcrypto` im Lauf überhaupt initialisiert wird. Lädt Tesseract es zwar (T-2), ruft es aber
     nicht auf, prüft die Falle nur das Laden.
- **N-140 Nächster Task: T-12b** nach N-136. Danach T-13, dann T-14.


**Nachtrag nach T-12b (17.12.2026).** Grundlage: der Testcode von T-12b (Commit `1da0ab6`, Tag
`bild-t12b-standardweg`), der Bericht des engineers (A-T12b-1 bis A-T12b-5), die Prüfergebnisse und die Entscheidung
der Hauptsitzung zu N-136 Nr. 10. Es gilt dieselbe Entscheidungsregel wie oben. N-141 bis N-150 gehen dem Text davor
vor, wo beide sich widersprechen.

- **N-141 T-12b abgenommen (N-136).** 2 Engineer-Durchläufe.
  1. **Verlauf:**
     - D1: reviewer FAIL (Toleranz in `BildFestigkeitIT` zu weit; N-136 Nr. 12 fehlte). security PASS mit zwei
       niedrigen Hinweisen: Die Fallen waren nur Textdateien, und `ImageIO.write` in `BildEchtHilfe` lief ohne
       `setUseCache(false)`.
     - D2: reviewer PASS, security PASS ohne Mangel, qa PASS.
  2. **Voller Lauf der qa**, in Klammern übersprungen:
     - core 8339, nur mit dem erlaubten Fehlschlag (einzeln grün);
     - io 2572 (19), vault 360, ui 1361 (6), app 390 + 1, IT 109 (17, kein Bild-IT übersprungen).
- **N-142 Umsetzung und Messwerte (AK-33, AK-34, AK-40 [T], AK-54, AK-55, AK-56 Java- und Modulebene).** Nur Testcode
  in app:
  - neu: `BildEchtProbe`, `BildEchtHilfe`, `BildStandardwegIT`, `BildLadeortIT`, `BildEchtVoraussetzungTest`,
    `ZweiteJvm.starteEcht`;
  - [T]-Teile in `BildNurBeiBedarfIT`, `BildProtokollIT`, `SpurenfreiheitIT`, `BildFestigkeitIT`.

  Die Messwerte stimmen bei engineer, security und qa überein:
  1. **Standardweg (N-134 Nr. 1, Bedingung der security erfüllt):**
     - der Probetext wird erkannt;
     - 79 Module, davon 27 am festen Ort, 0 außerhalb von festem Ort, Windows und JDK;
     - `jnidispatch.path` zeigt auf den festen Ort;
     - die fünf JNA-Eigenschaften sind vorher nicht gesetzt und nachher fest;
     - Temp-, Heim- und Arbeitsordner bleiben leer.
  2. **Laden bei Bedarf:** vor dem ersten Bild 0 JNA-Klassen, beim ersten Bild 61. Die Module sind nach Bild 1 und
     Bild 2 gleich. AK-33 ist vollständig belegt.
  3. **Fallen (AK-34, N-21 Nr. 1):**
     - acht Fallenordner und ein Arbeitsordner mit elf echten DLL-Kopien;
     - eine `openssl.cnf` mit Provider und Engine (Kopien von `libpng16-16.dll`);
     - `eng.traineddata` als `deu.traineddata` im Fallen-`TESSDATA_PREFIX`.

     Ergebnis: 0 Module aus Fallen, Fallen byte-gleich, ein von außen gesetztes `jna.boot.library.path` wird
     überschrieben, der Umlaut-Probetext wird erkannt. Das ist ein Teilbeleg ohne Gegenprobe für das Modell.
  4. **Festigkeit mit echter Erkennung (AK-40 [T]):**
     - Prüfstand: M-21 1, M-23 14, M-3 45, M-4 1, M-7 96;
     - Zufallsbilder: M-3 19, M-7 181;
     - rund 75 s, kein Absturz, kein Hängen.
- **N-143 Abweichungen A-T12b-1 bis A-T12b-5.** Angenommen.
  1. **A-T12b-1:** Der Kindprozess `conhost.exe` ist vorher und nachher derselbe; verglichen wird die Liste. Kein neuer
     Kindprozess.
  2. **A-T12b-2:** 0 Protokolleinträge ab INFO. Es gibt 8 FINE-Einträge von `com.sun.jna.*` mit Bibliothekspfaden,
     ohne erkannten Text und ohne Benutzerpfade. Laut security kein Verstoß. Regel: Ändert sich das, etwa durch Text
     oder Benutzerpfade in einem Eintrag, ist das ein Befund.
  3. **A-T12b-3:** 62 gültige Bilder ohne lesbaren Text enden mit echter Erkennung mit M-3 statt „geladen“. Das ist nur
     bei Sollwert `GELADEN` zulässig und durch einen Selbsttest abgesichert. Der Prüfstand bleibt unverändert.
  4. **A-T12b-4:** `BildProbe` ist innerhalb der Testquellen sichtbarer, ohne Folge für Hauptquellen.
  5. **A-T12b-5:** N-136 Nr. 12 ist als gemessener Lauf belegt, nicht als Testcode: 14 Tests, 13 bestanden, 1
     übersprungen, 0 Fehler mit `skillshield.texterkennung.pflicht=true`.
- **N-144 Windows-Absturzberichte (N-136 Nr. 10; G-113; Pflicht für T-14).**
  1. **Entscheidung der Hauptsitzung:** Der absichtliche Absturz mit Blick in die Berichtsordner wird **nicht**
     ausgeführt. Windows kann dabei Dateien außerhalb des Projekts anlegen, und die Prüfung müsste im Benutzerprofil
     lesen. Die Rückfrage an den Nutzer ist gestellt, aber noch unbeantwortet. Stand: „nicht geprüft“.
  2. **Einschätzung der security:**
     - Das Produkt startet mit `-XX:ErrorFile=NUL -XX:-CreateCoredumpOnCrash` (`SkillShield.cmd`).
     - Die Fehlerberichterstattung von Windows kann trotzdem einen Minidump im Benutzerprofil anlegen, mit Stapel und
       Speicherteilen. Im ungünstigen Fall enthält er Grauwerte oder erkannten Text.
     - Der Eintritt ist unwahrscheinlich; er setzt einen Absturz voraus (G-113).
  3. **G-113, Ergänzung (für T-14):** „Stürzt die Texterkennung ab, kann Windows einen Absturzbericht mit
     Speicherinhalt im Benutzerprofil ablegen. Die IT sollte das für das Programm abschalten.“
  4. **Pflicht für T-14 (IT-Anleitung):**
     - lokale Speicherabbilder für `javaw.exe` per Richtlinie abschalten;
     - das Hochladen von Berichten der Windows-Fehlerberichterstattung deaktivieren;
     - der Hinweis, dass Absturzberichte Klartext enthalten können.
  5. Antwortet der Nutzer mit „ja“ auf die Rückfrage, wird die Messung als eigener kleiner Auftrag nachgeholt. Sie
     ändert dann nur die Einordnung von „nicht geprüft“, nicht den Auftrag an T-14.
- **N-145 Offene Hinweise aus T-12b.**
  1. **reviewer, optional:**
     - `BildLadeortIT.java:104-105`: Die Meldung der Assertion behauptet „deutsches Modell benutzt“; belegt ist nur
       „Umlaute erkannt“.
     - `BildLadeortIT.java:106`: Nach einem Komma fehlt ein Leerzeichen.
     - `BildStandardwegIT.java:70`: Ein ausdrückliches `assertFalse(isEmpty())` wäre klarer.

     **Festlegung:** T-13 erledigt sie, falls der engineer diese Dateien ohnehin anfasst; sonst bleiben sie offen, ohne
     Auftrag.
  2. **Hinweise zum Beleg:**
     - `BildLadeortIT` kopiert je Lauf rund 1 GB DLLs in den `@TempDir` im Temp des Benutzers und löscht sie danach.
       Das ist hingenommen; bei Platzmangel ist das zuerst zu prüfen.
     - Benannte Grenze des Belegs: Eine Falle, die geladen und sofort wieder entladen würde, bliebe in der Modulliste
       unsichtbar.
  3. **Testzahl ui:** ui zählt 1361 Tests, von der qa zweimal bestätigt. Die Angabe 1360 des engineers war falsch; die
     Ursache ist nicht geklärt, und kein fehlender Test ist belegt.
- **N-146 Aufgabe T-13: Gesamtprüfung mit echter Erkennung (Kap. 14 T-13; N-27, N-30, N-32, N-37, N-45, N-54, N-63,
  N-80, N-103, N-124).**
  - **Rahmen:**
    - T-13 ändert **keinen Produktcode**. Erlaubt sind nur Tests, Testhilfen, Messberichte (`messung-t13.txt`) und
      die Pflege von Testlisten.
    - Ein Befund am Produkt führt zu Halt und Meldung an die Hauptsitzung. Sie entscheidet über einen
      Korrekturauftrag an den Task, der die Ursache trägt, oder an einen eigenen kleinen Task.
    - Alle Tests mit echter Erkennung sind [T]; mit `skillshield.texterkennung.pflicht=true` wird eine fehlende
      Voraussetzung zum Fehlschlag (D-30).
    - Die volle Messung läuft nur mit Systemeigenschaft (wie A-T5-2); im normalen Build läuft eine feste kleine
      Teilmenge. Die qa führt die volle Messung einmal aus.
    - Kein Testergebnis gibt Fundwerte oder erkannten Text aus (N-30 Nr. 1).
  - **Prüfungen:**
  1. **Gütemessung mit dem Produkt (AK-17, AK-18, AK-71, AK-72; `BildGueteTest`):** dieselben 251 Prüfbilder wie T-5,
     gelesen über `BildDatei`, also über `Graustufen` und `BildBereinigung` statt der Messhilfen.
     - Zählregeln und Schwellen bleiben unverändert über `GuetemessungAuswertung` (N-45 Nr. 1).
     - Vergleichswerte: `messung-t5.txt` Abschnitt 5, nach T-5b unverändert (N-54).
     - Jede Abweichung steht mit Ursache im Bericht (N-37 Nr. 7).
  2. **Fehlalarme (AK-69, AK-70; `BildFehlalarmTest`):** Funde je 1 000 Wörter und M-26 im Fehlalarmkorpus; die Liste
     „muss stehen bleiben“. Getrennt ausgewiesen werden:
     - die Lage „KV-Kontextwort am Zeilenende“ (N-32 Nr. 3, N-45 Nr. 3);
     - Ablehnungen durch die JFIF-Regel (N-63 Nr. 4).
  3. **KV-Lage mit eigenen Bildern (N-45 Nr. 3):** eigene Bilder in der Testklasse, nicht im Prüfstand: Tabellenansicht,
     Kontextwort am Zeilenende, kurze Telefon-, IP- oder Change-Angabe in der Folgezeile. Die Zahl der Fehlalarme und
     der Typabweichungen wird getrennt ausgewiesen. Keine Kernänderung (N-28 Nr. 3).
  4. **Referenz-Ticket (AK-73; `ReferenzTicketBildTest`):** Fassungen A, B, C ohne und mit Beispielprofil.
     - Lückenliste nach Typ und Ursache, nie nach Wert.
     - Der Rohbericht nennt je Pflichtwert die Nummer des bedeckenden Fundes, nur als Zahl und Typ (N-37 Nr. 14).

     Das ist die Abnahme am Referenz-Ticket.
  5. **Bilder ohne Text (AK-26 [T]; `BilderOhneTextTest`):** 20 von 20 mit M-3 oder M-26.
  6. **Wiederholbarkeit (AK-23; `BildWiederholbarkeitTest`):** zweite JVM, dieselben 11 Bilder wie T-5, zeichengleich.
  7. **Laufzeit (AK-74; `BildLaufzeitTest`):**
     - Full HD höchstens 15 s; 25 MP dünn beschrieben höchstens 60 s.
     - 25 MP dicht beschrieben über das Produkt: M-21 nach der Frist (60 s plus Nachlauf), kein Absturz, kein
       `OutOfMemoryError`. Das belegt G-123 und den nativen Abbruch über den Monitor.
     - Zeiten einzeln auf dem leeren Prüf-PC.
  8. **Grundfall, sehr kurzer Text, Transparenz (AK-15, AK-27, AK-13 [T]).**
  9. **Rückübersetzung mit echter Erkennung (AK-47 [T]; `BildRoundtripEchtTest`):** Bild laden, scannen, als `.txt`
     speichern, zurückübersetzen. Das Ergebnis gleicht dem **gelieferten** Text zeichengleich.
  10. **Lecktest gesamt (AK-61; `BildLecktestGesamtTest`):**
      - alle 43 Leckstellen (Metadaten 1 bis 33, Pixel 101 bis 110), dazu Datei-, Ordner- und Zielname mit Marke;
      - über die Sitzung mit echter Erkennung;
      - geprüft werden Bericht-, Status-, Dialog- und Meldungstexte, die Zwischenablage und die gespeicherte Datei;
      - gesucht wird der Kern der Marke; entstellte Reste werden gezählt.
  11. **Vorher geladener Stand (AK-5; N-124 Nr. 2, Pflicht):** erst eine Textdatei laden, dann ein Bild mit M-7, M-23,
      M-24 (über `FesteTexterkennung`) und M-26. Danach sind Text, Bericht, Funde und Zuordnung unverändert.
  12. **Vergleich alt gegen neu (AK-68):** Alle Siegel aus T-1 (`MeldungenSiegelPdfTest`, `PdfAusgabeSiegelTest`) und
      die übrigen Siegeltests sind unverändert grün; `ReferenzTicketStand` (app) ist unverändert.
  13. **Bekannte Grenzen (N-103 Nr. 1):** `DateiGrenzenVollstaendigTest` zeigt, welche von G-99 bis G-125 noch keinen
      `bekannteGrenze…`-Test haben.
      - T-13 schreibt die Tests, die eine echte Erkennung oder eine Messung brauchen. Darunter sind **G-121, G-122,
        G-123** mit der in T-13 gemessenen Zahl im Bericht; das ändert N-39, wo diese Tests bei T-14 standen.
      - Die übrigen Tests schreibt T-14 (unter anderem G-124, G-125), zusammen mit dem Abschnitt der Anleitung je
        Grenze.
  14. **Bewertung (Entscheidungen vom 16.12.2026, N-36):**
      - Verfehlte Gütevorgaben bleiben bestehen und werden als bekannte Grenze mit der in T-13 gemessenen Zahl geführt
        (G-121 bis G-123). Kleine Schrift und 25 MP dicht sind angenommene Grenzen.
      - **Halt** und Frage an die Hauptsitzung, wenn eine bisher **erreichte** Vorgabe verfehlt wird: Fehlalarme > 0,
        AK-70, Bilder ohne Text, Tabelle, Umlaute, Wiederholbarkeit, Full HD, Referenz-Ticket B.
      - Ebenso Halt, wenn eine Fassung oder ein Ticket mehr als 2 Marken bzw. Pflichtwerte unter dem Wert von T-5
        liegt.
  15. **Bericht `messung-t13.txt`:** nur Zahlen und feste Ursachen; Umgebung, JDK und Schriftabdruck (N-27 Nr. 6); die
      neuen Zahlen für G-121 bis G-123.
  16. **Vor der Abgabe (N-90, N-103, N-114, N-126):** `clean`; das ganze Modul app samt aller ITs; die Wächter- und
      Siegeltests aller Module. Neue Ausgabestellen gibt es nicht (N-120 Nr. 3).
  17. **Nicht prüfbar, bleibt „nicht geprüft“:** AK-3 mit einem Link auf eine Bilddatei (auf dem Prüf-PC lassen sich
      keine Links anlegen); eine echt hängende native Erkennung (G-116; die Frist bricht nativ ab).
  18. **AK:** 5 (Zusatz), 13 [T], 15, 17, 18, 23, 26 [T], 27, 47 [T], 61, 68, 69, 70, 71, 72, 73, 74.
- **N-147 Nicht geprüft nach T-12b (Kap. 17).**
  - N-136 Nr. 4 (M-24 und M-25 am echten Weg), Nr. 9 (AK-31 mit echtem JNA), Nr. 10 (WER, N-144), Nr. 11 (erhöhte
    Rechte).
  - Native Netzverbindungen (AK-56, nativer Teil).
  - Ob `libcrypto` die `openssl.cnf` liest.
  - Der Ersatzweg von JNA im Fehlerweg.
  - AK-62: ob auf eine Falle lesend zugegriffen wird.
  - Bildschirm (AK-63, AK-66, Darstellung AK-64).
  - dependency-check nicht ausgeführt.
- **N-148 Vermutungen statt Messung in N-141 bis N-147.**
  1. N-144 Nr. 2: dass ein Minidump von Windows Grauwerte oder erkannten Text enthalten kann. Das ist die Einschätzung
     der security, nicht gemessen.
  2. N-146 Nr. 7: dass 25 MP dicht über das Produkt nach der Frist mit M-21 endet. In T-5 ist nur die Erkennungszeit
     gemessen, nicht der Abbruch über das Produkt.
- **N-149 Rückfrage an den Nutzer offen:** Messung der Absturzberichte (N-144 Nr. 5). Sie hält T-13 nicht auf.
- **N-150 Nächster Task: T-13** nach N-146, danach T-14.


**Nachtrag nach T-13 (18.12.2026).** Grundlage: `messung-t13.txt` (Messwerte, A-T13-1 bis A-T13-11), der Testcode von
T-13 (Commit `b716d35`, Tag `bild-t13-guetemessung`), die Prüfergebnisse und die Entscheidung der Hauptsitzung zur
Halt-Regel. Es gilt dieselbe Entscheidungsregel wie oben. N-151 bis N-160 gehen dem Text davor vor, wo beide sich
widersprechen.

- **N-151 T-13 abgenommen (N-146).** 2 Engineer-Durchläufe; **kein Produktcode geändert**.
  1. **Verlauf:**
     - D1: reviewer FAIL (G-122 trug die gemessene Zahl nicht im Test). security PASS mit einem niedrigen Hinweis
       (`BildKindStart` ohne eigenes `user.home`).
     - D2: reviewer PASS, security PASS ohne Mangel, qa PASS.
  2. **Voller Lauf der qa**, in Klammern übersprungen:
     - core 8339, nur mit dem erlaubten Fehlschlag (einzeln grün);
     - io 2606 (21), vault 360, ui 1367 (6), app 390 + 1, IT 109 (17).
  3. **Voller Messlauf** (`-Dskillshield.guete.voll=true`): 56 Tests, 0 Fehler, 0 übersprungen. Im normalen Build läuft
     eine feste Teilmenge von 54 der 251 Bilder. Nur im vollen Lauf laufen die Zahlen zu G-122, die Halt-Regel gegen
     T-5, die JPEG-Vorgabe und 25 MP.
- **N-152 Halt-Regel bei „klein“ und Entscheidung (N-146 Nr. 14; ändert N-39, N-54).**
  1. **Befund:** Die Regel griff bei der Fassung „klein“: 48 von 200 Marken (24,0 %) statt 58 in T-5. Die Ursache ist
     das Produkt selbst: Es lehnt 13 der 44 kleinen Bilder mit M-26 ab (mehr als die Hälfte der Wörter unsicher). Die
     Messung in T-5 kannte die Einordnung des Produkts noch nicht.
  2. **Entscheidung der Hauptsitzung, von der security geteilt:** Das ist die sichere Richtung (ablehnen statt
     unsicheren Text ausgeben), kein Produktfehler, kein Halt.
  3. **Bewusste Abweichung von N-39 und N-54:**
     - G-122 wird mit der Zahl des Produkts geführt.
     - Die Zahl steht **im Test**: `G122_GEFUNDEN` = 48, `G122_ABGELEHNT_M26` = 13, `TOLERANZ_MARKEN` = 2, nur im vollen
       Messlauf.
     - Die Halt-Regel gegen T-5 gilt weiter für sauber, dunkel und JPEG (A-T13-3).
- **N-153 Endgültige Messwerte (von der qa nachgemessen, Abweichung zum Bericht 0).**
  1. **Wiederfinden:** sauber 147 von 200 (73,5 %), dunkel 131 (65,5 %), klein 48 (24,0 %), JPEG 145 (72,5 %).
  2. **Zeichenfehlerrate:** sauber 0,5 %; klein 37,6 %, auf den geladenen Bildern allein 5,1 %. Umlaute 0,0 %.
  3. **Tabelle und Fehlalarme:** Tabelle 20 von 20. Fehlalarme: 0 in 4 361 Wörtern. „Muss stehen bleiben“: 390
     Vorkommen, 0 erfasst.
  4. **Referenz-Ticket** (ohne bzw. mit Profil): A 9 von 11 und 16 von 20, B 9 von 11 und 16 von 20, C 7 von 11 und
     14 von 20.
  5. **Weitere Prüfungen:**
     - Bilder ohne Text: 20 von 20 mit M-3.
     - Wiederholbarkeit: 0 Abweichungen.
     - Laufzeit: Full HD 1,4 s; 25 MP dünn 3,4 s; 25 MP dicht M-21 nach 60,6 s.
     - Rundreise: 23 von 23.
  6. **Lecktest (AK-61):** 43 Stellen, 0 Verstöße; 9 geladen, 34 abgelehnt. Von 6 Marken im Pixeltext sind 5 richtig
     gelesen und ersetzt; 1 entstellter Rest blieb unersetzt, ohne Marke und ohne deren Kern (G-100, G-101, G-121).
  7. **Endgültige Zahlen der Grenzen:**
     - G-121: unverändert wie N-54.
     - G-122: 48 von 200 (24,0 %), dabei 13 von 44 kleinen Bildern mit M-26 abgelehnt.
     - G-123: Abbruch mit M-21 nach rund 61 s, gemessen über das Produkt.
- **N-154 Abweichungen A-T13-1 bis A-T13-11.** Alle angenommen.
  1. **A-T13-1:** öffentlicher Testzugang `BildPruefbilder` im io-Testbaum; er reicht nur Bytes und Kennungen weiter.
     Die Wächterlisten sind ergänzt.
  2. **A-T13-2:** Die ui-Tests mit echter Erkennung laufen im Prozess des Tests. Zweite JVMs gibt es nur für
     Wiederholbarkeit und 25 MP.
  3. **A-T13-3:** siehe N-152.
  4. **A-T13-4:** `GuetemessungLauf.Bild` trägt die Bytes der Datei, damit das Produkt selbst liest. Zählregeln,
     Schwellen und Prüfstand sind unverändert.
  5. **A-T13-5:** Neue Testhelfer schreiben PNG mit dem Schreiber des Malers; keine neue Testquelle mit
     `javax.imageio`.
  6. **A-T13-6:** `DateiGrenzenVollstaendigTest` reicht im Paket `bild` jetzt bis G-125. Er verlangt G-121 bis G-123
     und nennt die offene Liste für T-14.
  7. **A-T13-7:** Die Hinweise aus N-145 Nr. 1 bleiben offen; die Dateien wurden nicht angefasst.
  8. **A-T13-8:** Die zweite JVM in io startet über `BildKindStart` nach dem Muster von `GuetemessungKind`.
  9. **A-T13-9:** Im Lecktest sind die Dateien der Stellen 108 bis 110 ein lesbares Bild. Das gilt nur im Testzugang;
     der Prüfstand ist unverändert.
  10. **A-T13-10:** Ein versehentliches `sleep 1` in der Shell, ohne Wirkung.
  11. **A-T13-11:** Das Kind bekommt eigene Heim-, Temp- und Profilordner unter `target`; ErrorFile und Coredump sind
      abgeschaltet. Damit ist der Hinweis der security aus D1 erledigt.
- **N-155 Teilbelege (Kap. 15, 17).**
  - **AK-27:** Die Rückfrage ist nur [L] belegt.
  - **AK-61:** Die 33 Metadaten-Stellen sind nur mit fester Ausgabe belegt; die Pixel-Stellen mit echter Erkennung.
  - **AK-15:** Pfad und Servername werden nur bei großer Schrift vollständig erkannt (G-121).
- **N-156 Offene Hinweise (optional, kein Auftrag außer wo genannt).**
  - Aus N-145 Nr. 1: `BildLadeortIT.java:104-106` und `BildStandardwegIT.java:70`.
  - reviewer: eine sehr lange Zeile in `messung-t13.txt:280-281` und schwache Assertions in
    `BildGueteTest.java:105-106`.

  T-14 erledigt sie nur, wenn es die Dateien ohnehin anfasst. `messung-t13.txt` bleibt unverändert; es ist ein
  Messbericht.
- **N-157 Aufgabe T-14: Dokumente, restliche Grenztests, Abschluss (Kap. 14 T-14; AK-64 Text, AK-79 bis AK-84; Bericht
  zu AK-51, AK-52).**
  - **Rahmen:**
    - T-14 ändert **keinen Produktcode**. Erlaubt sind:
      - Dokumente unter `docs/` und `README.md`;
      - Tests;
      - Javadoc-Kommentare in Hauptquellen (AK-83, N-66 Nr. 2), ohne eine Zeile ausführbaren Codes.
    - Verlangt ein Dokumententest einen geänderten Text im Programm: Halt und Meldung an die Hauptsitzung.
    - `architektur.md` und `Plan.md` ändert T-14 nicht. Die Abweichungen von `Plan.md` stehen in Kap. 18; den
      Abschlussnachtrag schreibt der architect nach T-14.
  - **Aufgaben:**
  1. **Anwender-Anleitung `docs/betrieb/dateien-anleitung.md` (AK-79, AK-64 Text).** Abschnitt „Bilder und Screenshots“
     in einfacher Sprache, ohne Wörter der Verbotsliste:
     - die fünf Schritte; Bild als PNG speichern, nicht aus der Zwischenablage (G-111);
     - `.png`, `.jpg`, `.jpeg` werden angenommen; die Ausgabe ist **immer** eine Textdatei (`.txt`), nie ein Bild
       (G-99);
     - die Rückfrage kommt vor dem Speichern **und** vor „Für KI kopieren“ (N-120);
     - deutlich hervorgehoben: „Den Text vor der Weitergabe mit dem Bild vergleichen.“ Die Texterkennung macht Fehler
       und lässt aus (G-100, G-101);
     - schwache Wertarten mit den Zahlen aus N-153: Pfade, Hostnamen, Webadressen, Datenbank-Verbindungen, Tokens
       (G-121);
     - kleine Schrift: wird oft schlecht gelesen, ein Teil wird abgelehnt (M-26); vorher die Ansicht vergrößern
       (G-122);
     - große, dicht beschriebene Bilder werden nach 60 s abgelehnt; nur den Ausschnitt aufnehmen (G-123);
     - Strg+C auf einem markierten Ausschnitt kopiert ohne Rückfrage (G-125);
     - M-23 bis M-27 mit Weg. **Nicht** behaupten „jedes Bild ergibt M-24“, sondern: „Fehlt die Texterkennung, meldet
       das Programm das bei jedem lesbaren Bild.“ (N-100 Nr. 3);
     - die Zeilen 74 und 117 („Die Texterkennung folgt später.“) nach dem neuen Wegsatz von M-19 neu fassen
       (N-124 Nr. 1);
     - „Welche Dateien gehen“ um Bilder ergänzen; G-14 und G-53 neu gefasst;
     - G-99 bis G-125 in einfachen Worten, darunter G-115 mit JFIF und Farbkennzeichnung (N-62 Nr. 5, N-63 Nr. 3) und
       G-119 im Wortlaut von N-76 Nr. 3;
     - Mindest-Heap 1 GiB.
  2. **IT-Anleitung `docs/betrieb/texterkennung-it-anleitung.md` (neu; AK-80).** Sie bleibt im Repository; der
     Auslieferungsordner bleibt bei zehn Dateien (AK-81, `PaketInhaltIT` unverändert). Inhalt:
     - Tesseract v5.4.0 am festen Ort `C:\Program Files\Tesseract-OCR\`, Herkunft, Sprachmodelle `deu` und `eng`
       („Standard“);
     - `jnidispatch.dll`: Herkunft aus `jna-5.19.1.jar`, Größe 273 408 Byte, Prüfsummen mit Verweis auf
       `messung-t2.txt` (Abschnitte 2 und 6a; keine Prüfsumme im Text);
     - Besitzer und Rechte: Besitzer ist SYSTEM, TrustedInstaller oder die Gruppe der Administratoren; Benutzer nur
       Lesen und Ausführen; Prüfbefehl mit `icacls`; Hinweis auf ERSTELLER-BESITZER beim Ablegen (N-40, N-46, N-85,
       N-91; G-120, G-124);
     - bei jedem Wechsel der Java-Fassung vor dem Ausrollen die Tests laufen lassen (G-124; die Leserliste in
       `BildLeserIT` ist an Temurin 21.0.13 gebunden, N-137);
     - G-113 mit Ergänzung N-144 Nr. 3: lokale Speicherabbilder für `javaw.exe` und das Hochladen von
       Windows-Fehlerberichten per Richtlinie abschalten, weil sie Klartext enthalten können;
     - Ablauf „läuft die Texterkennung?“ ohne echte Daten; Verhalten bei fehlender Installation (M-24, M-25);
       Wirkung eines Versionswechsels (G-114).
  3. **`docs/betrieb/erste-schritte.md` (AK-81):** Punkt 7 nennt Bilder „per Texterkennung, siehe Anleitung“, mit nicht
     mehr Wörtern als bisher; höchstens 900 Wörter insgesamt.
  4. **`README.md` (AK-82):**
     - Bilder (PNG, JPEG) als Format mit Ausgabe `.txt`;
     - Fremdkomponenten: **JNA 5.19.1 (Apache-2.0)** und Tesseract 5.4.0 samt Sprachmodellen, mit Version und Lizenz;
     - die Texterkennung ist ein lokales Erkennungsmodell;
     - die Grenzen;
     - widersprüchliche Stellen („Screenshots werden nicht bearbeitet“) sind angepasst.

     **Abweichung von AK-82:** Tess4J wird nicht genannt, weil es nicht im Produkt ist (Weg B, N-14, N-89).
  5. **`anforderung.md`:** Nachtrag zur Zuordnung der Nummern G-71 bis G-86 → G-99 bis G-114 (Einleitung dieses Plans)
     und die neuen Grenzen G-115 bis G-125 mit einem Satz je Grenze.
  6. **Restliche Grenztests (AK-83).** Je ein `bekannteGrenze…`-Test für **G-99 bis G-103, G-105 bis G-120, G-124,
     G-125** (offene Liste aus `DateiGrenzenVollstaendigTest`):
     - [L], wo möglich; [T], wo die Grenze die Erkennung betrifft (zum Beispiel G-101, G-106, G-107, G-117).
     - Lässt sich eine Grenze nicht als Verhalten testen (G-113 Absturz), prüft der Test die dokumentierte
       Vorkehrung, etwa die Startoptionen in `SkillShield.cmd`, und den Abschnitt der Anleitung.
     - Danach verlangt `DateiGrenzenVollstaendigTest` G-99 bis G-125 vollständig im Abgleich mit Anforderung,
       Architektur, Anleitung und README; die offene Liste ist leer.
  7. **Javadoc (AK-83):** Die neuen Klassen in `bild` und `Texterkennung` nennen die Entscheidungen D-n und die
     Grenzen G-n. Dazu die Begründung in `JpegPruefung.jfifMehrdeutig()` mit der Unterabtastung (N-66 Nr. 2). Nur
     Kommentare.
  8. **Übersicht:** `docs/features/uebersicht-it-infrastruktur.md` führt den Stand des Features (Bilder per
     Texterkennung umgesetzt, Grenzen G-121 bis G-125 in einem Satz), soweit die Datei einen Stand führt. `Plan.md`
     wird nicht geändert.
  9. **Dokumententests:**
     - `DateiAnleitungTest`: Stolperdraht für `.png/.jpg/.jpeg` auflösen, alle neun Formate, Meldungen bis M-27
       (Kap. 11 Nr. 13, N-65, A-T10-3);
     - `ErsteSchritteTest` (Punkt 7, Wortzahl);
     - `DokumenteWiderspruchsfreiTest` („Screenshots werden nicht bearbeitet“, „Keine Bilder“);
     - `PdfDokumenteTest` (Wegsatz M-19, Mindest-Heap);
     - `DateiGrenzenVollstaendigTest`;
     - neu `TexterkennungAnleitungTest` (AK-80): Pflichtabschnitte der IT-Anleitung vorhanden, keine Prüfsumme im
       Text, Verweis auf `messung-t2.txt`, keine echten Daten.

     Bestandstests nur nach AK-84 und Kap. 11.
  10. **Abschlussbericht `messung-t14.txt`:** je AK 1 bis 84 der Stand als „erfüllt“, „Teil“, „Grenze G-n mit Zahl“ oder
      „nicht geprüft“, mit Verweis auf Test oder Nachtrag. Bericht zu AK-51 (Bibliotheken, Lizenzen) und AK-52
      (dependency-check: „nicht geprüft“).
  11. **Vor der Abgabe (N-90, N-103, N-114):** `clean`; das ganze Modul app samt aller ITs; die Wächter- und
      Siegeltests aller Module. Die Zeilenlänge wird in Zeichen gezählt.
- **N-158 Nicht geprüft nach T-13 (Kap. 17).**
  - AK-3 mit einem Link auf eine Bilddatei.
  - Eine echt hängende native Erkennung (G-116).
  - Windows-Absturzberichte (N-144; die Rückfrage an den Nutzer ist weiter offen).
  - Echte Bildschirmfotos (Probelauf B-2).
  - Von Hand markierte Werte beim Referenz-Ticket (AK-73).
  - Bildschirm (AK-63, AK-66, Darstellung AK-64).
  - Start mit erhöhten Rechten.
  - Native Netzverbindungen.
  - dependency-check nicht ausgeführt.
- **N-159 Vermutungen statt Messung in N-151 bis N-158.**
  1. N-152 Nr. 1: dass der Unterschied bei „klein“ allein aus den Ablehnungen mit M-26 kommt. Der Bericht belegt 13
     Ablehnungen; die Zuordnung jeder fehlenden Marke ist nicht einzeln gezeigt.
  2. N-157 Nr. 8: dass `uebersicht-it-infrastruktur.md` einen Stand je Feature führt. Der engineer prüft das vor der
     Änderung.
- **N-160 Nächster Task: T-14** nach N-157. Danach schreibt der architect den Abschlussnachtrag, und die Hauptsitzung
  berichtet dem Nutzer.


**Abschlussnachtrag nach T-14 (18.12.2026).** Grundlage: `messung-t14.txt` (Stand je AK, A-T14-1 bis A-T14-4), die
Prüfergebnisse von T-14 und der Verlauf aller Tasks. Es gilt dieselbe Entscheidungsregel wie oben. N-161 bis N-166
gehen dem Text davor vor, wo beide sich widersprechen.

- **N-161 T-14 abgenommen (N-157).** Commit `3de3a54`, Tag `bild-t14-dokumente`, 2 Engineer-Durchläufe. In
  Hauptquellen ist nur Javadoc geändert.
  1. **Verlauf:**
     - D1: reviewer FAIL. Der Test zu G-124 belegte die Gruppen-Erkennung nicht gegen das echte JDK, und in der
       IT-Anleitung stand ein unbelegter Satz zum Besitzer.
     - D1: security PASS mit drei niedrigen Hinweisen: der Rat zu G-113 war zu schwach; „ohne Übertragung“ in der README
       ist nicht gemessen; AK-34 stand ohne Einschränkung als „erfüllt“.
     - D2: reviewer PASS, security PASS ohne Mangel, qa PASS.
  2. **Voller Lauf der qa**, in Klammern übersprungen:
     - core 8339, nur mit dem erlaubten Fehlschlag (einzeln grün);
     - io 2627 (21), vault 360, ui 1368 (6), app 411 + 1, IT 109 (17).

     Bei ui stimmen Maven-Zusammenfassung und Berichte bei der qa überein. `messung-t14.txt` nennt noch 1367
     („ungeklärt“); der Bericht bleibt unverändert, maßgeblich ist der Lauf.
- **N-162 Geliefert in T-14 (AK-64 Text, AK-79 bis AK-84).**
  - **Dokumente:**
    - Anwender-Anleitung mit dem Abschnitt „Bilder und Screenshots“ und G-99 bis G-125;
    - die neue IT-Anleitung `docs/betrieb/texterkennung-it-anleitung.md`, nicht im Auslieferungsordner;
    - `erste-schritte.md` mit genau 900 Wörtern;
    - README, ein Nachtrag in `anforderung.md` und `messung-t14.txt`.
  - **Grenztests:** G-99 bis G-125 vollständig. Der neue Test zu G-124 liest nur lesend den echten Besitzer von
    `jnidispatch.dll` am festen Ort; er wird übersprungen, wenn die Datei fehlt oder der Besitzer keine Gruppe ist.
  - **Abweichungen, angenommen:**
    - A-T14-1: Die README nennt JNA und Tesseract statt Tess4J (N-157 Nr. 4).
    - A-T14-2: `uebersicht-it-infrastruktur.md` führt keinen Stand je Feature und bleibt unverändert; N-159 Nr. 2 ist
      damit widerlegt.
    - A-T14-3: Punkt 7 der ersten Schritte hat 13 Wörter wie vorher.
    - A-T14-4: Die Anleitung gibt keine ungemessenen Empfehlungen zu Anzeigegröße oder Zuschnitt.
- **N-163 Feature abgeschlossen.** T-1 bis T-14 sind alle PASS: T-5b eingeschoben, T-12 geteilt in T-12a und T-12b,
  T-9 mit einem vierten Durchlauf, den der Nutzer genehmigt hat. Den Stand je AK führt `messung-t14.txt`. Den Push mit
  Tags macht die Hauptsitzung.
- **N-164 Offen für später.**
  1. **Rückfrage an den Nutzer** zur Messung der Absturzberichte (N-144, N-149): unbeantwortet. Die
     Windows-Absturzberichte bleiben „nicht geprüft“; der Rat steht in der IT-Anleitung.
  2. **Produkttext, missverständlich:** Der Dauerhinweis in `Texte.java:456-457` („Bilder … führen zur Ablehnung“)
     meint Bilder in Word- und Excel-Dateien, liest sich aber wie Bilddateien. Die Korrektur braucht einen eigenen
     kleinen Auftrag, weil sie Produkttext und Siegel berührt.
  3. **Nicht geprüft:**
     - die Darstellung am Bildschirm (AK-63, AK-66, AK-64 [U]);
     - AK-3 mit einem Link auf eine Bilddatei;
     - eine echt hängende native Erkennung (G-116);
     - native Netzverbindungen;
     - der Ersatzweg von JNA im Fehlerweg;
     - der Start mit erhöhten Rechten;
     - echte Bildschirmfotos (Probelauf B-2);
     - von Hand markierte Werte beim Referenz-Ticket;
     - die Wirkung der Richtlinien und Befehle aus der IT-Anleitung;
     - dependency-check (nicht ausgeführt);
     - die Lizenzen der weiteren Tesseract-DLLs.
  4. **Bekannte Grenzen mit Zahl oder Vorkehrung:**
     - G-121: sauber 73,5 %, dunkel 65,5 %, Ticket A und C unter der Vorgabe;
     - G-122: klein 24,0 %, 13 von 44 Bildern abgelehnt;
     - G-123: 25 MP dicht, M-21 nach rund 60 s;
     - dazu G-113, G-116, G-120, G-124 und G-125.
  5. **Optionale Hinweise ohne Auftrag:**
     - N-145 (`BildLadeortIT.java:104-106`, `BildStandardwegIT.java:70`);
     - der Test zu G-114 ist schwach;
     - der Test zu G-124 könnte an `skillshield.texterkennung.pflicht` gekoppelt werden. Laut security würde er dann
       rot, wenn SYSTEM oder TrustedInstaller als Gruppe Besitzer wäre;
     - `BildLadeortIT` kopiert je Lauf rund 1 GB;
     - der alte Ordner `jna--<Zahl>` im Temp des Nutzers; löschen nur mit dessen Zustimmung;
     - der normale Build prüft nur 54 der 251 Prüfbilder.
- **N-165 Vermutungen.** Keine neuen. Offene Vermutungen aus früheren Nachträgen, die bis zum Abschluss nicht gemessen
  wurden, stehen unter „nicht geprüft“ in N-164 Nr. 3.
- **N-166 Kein weiterer Task.** Weitere Arbeit, zum Beispiel N-164 Nr. 2, der Probelauf B-2 oder eine Kernänderung zur
  KV-Lage (N-28), beginnt nur auf ausdrücklichen Auftrag des Nutzers.
