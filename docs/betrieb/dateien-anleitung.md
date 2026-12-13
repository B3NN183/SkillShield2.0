# Dateien bearbeiten: Anleitung für Anwenderinnen und Anwender

Mit SkillShield können Sie nicht nur einen eingefügten Text, sondern auch eine ganze Datei prüfen und ersetzen lassen. Die Datei wird pseudonymisiert im selben Format gespeichert. Danach geben Sie sie an eine KI (künstliche Intelligenz). Die Antwort können Sie als Datei zurückübersetzen. Alle Beispiele sind erfunden.

Diese Anleitung ergänzt die Datei `Erste-Schritte.txt`. Dort stehen die Grundlagen: Erkennung, Scan, Prüfliste. Hier steht, was bei Dateien anders ist.

## Wofür die Dateifunktion da ist

Sie wählen eine Datei aus. Das Programm liest sie ein und zeigt den Text im Eingabefeld. Es prüft den Text mit denselben Regeln wie bei einem eingefügten Text. Sie entscheiden, was ersetzt wird. Dann speichert das Programm eine neue Datei. **Die Originaldatei bleibt immer unverändert.**

Das Programm arbeitet ohne Netzverbindung. Es schreibt nur an zwei Stellen: in den Tresor und in die Datei, die Sie selbst zum Speichern wählen.

## Die fünf Schritte

1. Datei öffnen: Wählen Sie „Datei öffnen …“ (Strg+O). Es öffnet sich ein Auswahlfenster. Wählen Sie genau eine Datei.
2. Bericht lesen: Das Eingabefeld zeigt den Text der Datei und ist jetzt schreibgeschützt. Ein kurzer Bericht nennt Format und Zahlen. Die Statuszeile meldet zum Beispiel „Datei geladen: Word-Dokument, 212 Einheiten“.
3. Scannen und prüfen: Wählen Sie „Scannen“ (Strg+Enter). Prüfen Sie die Funde wie bei einem eingefügten Text. Ein angewählter Fund wird ersetzt. Fehlt eine Stelle, markieren Sie sie von Hand.
4. Datei speichern: Wählen Sie „Datei speichern …“ (Strg+S). Das Programm schlägt den Namen „pseudonymisiert“ vor. Wählen Sie Ordner und Namen selbst. Die Statuszeile meldet danach „Datei gespeichert (3 Stellen ersetzt). Die Originaldatei ist unverändert.“
5. Weitergeben: Geben Sie die neue Datei an die KI. Die Antwort können Sie später zurückübersetzen (siehe unten).

Eine Einheit ist die kleinste Textmenge, die das Programm einzeln prüft. In Word ist das ein Absatz, in Excel eine Zelle. Bei Textdateien ist die ganze Datei eine Einheit. Bei Word und Excel steht im Eingabefeld eine Zeile je Einheit.

Steht schon Text im Eingabefeld, fragt das Programm vor dem Öffnen: „Der Text im Eingabefeld wird ersetzt. Fortfahren?“ Die Vorgabe ist „Abbrechen“.

Sind keine Funde angewählt, fragt es vor dem Speichern: „Es ist kein Fund zum Ersetzen angewählt. Die Datei wird ohne Ersetzungen gespeichert. Fortfahren?“

Gibt es die Zieldatei schon, fragt es: „Die Datei existiert schon. Ersetzen?“ Die Vorgabe ist auch hier „Abbrechen“.

Beispiel in einer Word-Datei, Absatz mit einem Servernamen:

Beispiel: `Server srv-app07.kvbsp.local antwortet nicht.` → `Server [[HOST_1]] antwortet nicht.`

Beispiel in einer Textdatei, Zeile mit einem Namen hinter einem Stichwort:

Beispiel: `Melder: Anna Beispielfrau` → `Melder: [[NAME_1]]`

Beispiel in einer Excel-Zelle, die Text enthält:

Beispiel: `Tel.: 23125 123` → `Tel.: [[TELEFON_1]]`

## Welche Dateien gehen

Das Programm liest diese Endungen, in jeder Schreibweise (groß oder klein):

- `.txt`, `.md`, `.log` und `.csv`: Textdateien. Eine CSV-Datei ist eine Tabelle als Text.
- `.docx`: Word-Dokumente.
- `.xlsx`: Excel-Tabellen.

Alles andere lehnt das Programm ab, zum Beispiel `.pdf`, Bilder, `.doc`, `.xls`, `.docm` und `.xlsm`. PDF-Dateien und Screenshots folgen später. Eine alte Word- oder Excel-Datei speichern Sie vorher als `.docx` oder `.xlsx`.

Grenzen für die Größe: Eine Textdatei darf höchstens 4 MiB groß sein (ungefähr 4 Megabyte). Eine Word- oder Excel-Datei darf höchstens 10 MiB groß sein. Der Text einer Datei darf höchstens 1.000.000 Zeichen haben. Das Programm schneidet nie etwas ab.

Bei Textdateien liest das Programm die Zeichensätze UTF-8 (mit und ohne Kennung am Dateianfang) und Windows-1252. Es speichert im selben Zeichensatz und mit denselben Zeilenenden. Den Zeichensatz können Sie nicht wählen.

## Was abgelehnt wird und was Sie dann tun

Was das Programm nicht prüfen kann, lehnt es meist ab. Die Ausnahmen stehen im Abschnitt über die bekannten Grenzen. Eine abgelehnte Datei wird nicht gespeichert. Die Meldung nennt den Grund, nie den Dateinamen. Hier steht der Weg zu jeder Meldung.

- „Dieses Format wird nicht unterstützt.“ Wählen Sie eine Datei mit einer erlaubten Endung. Speichern Sie die Datei bei Bedarf in Word oder Excel neu.
- „Die Datei wurde nicht gelesen“: Sie ist keine normale Datei, nicht vorhanden oder nicht lesbar. Prüfen Sie Ort und Rechte. Ordner und Verknüpfungen sind keine Dateien.
- „Die Datei ist leer oder enthält nur Leerraum“: Es gibt nichts zu prüfen. Wählen Sie die richtige Datei.
- „Die Datei ist zu groß“: Teilen Sie den Inhalt auf mehrere Dateien auf.
- „Der Text der Datei ist zu lang“: Kürzen Sie die Datei selbst. Das Programm schneidet nie ab.
- „Der Zeichensatz wird nicht unterstützt oder es ist keine Textdatei.“ Speichern Sie die Textdatei als UTF-8 oder ANSI (Windows-1252).
- „Das ist kein gültiges Dokument“: Aufbau oder Endung passen nicht, oder die Datei ist defekt. Öffnen Sie sie in Word oder Excel und speichern Sie sie neu.
- „Die Datei ist durch ein Passwort geschützt, verschlüsselt oder in einem alten Format.“ Entfernen Sie den Passwortschutz und speichern Sie die Datei neu.
- „Die Datei enthält Makros.“ Verwenden Sie eine Datei ohne Makros.
- „Die Datei überschreitet die Grenzen (zu groß oder zu viele Teile).“ Verkleinern Sie die Datei.
- „Der Aufbau der Datei ist unzulässig“: Speichern Sie die Datei in Word oder Excel neu.
- „Die Datei enthält unzulässiges XML“: Speichern Sie die Datei in Word oder Excel neu.
- „Die Datei enthält nicht geprüften Inhalt: Kommentare. Bitte entfernen und erneut laden.“ Löschen Sie alle Kommentare.
- „Die Datei enthält nicht geprüften Inhalt: Änderungen. Bitte entfernen und erneut laden.“ Nehmen Sie alle Änderungen an oder lehnen Sie sie ab. Schalten Sie die Änderungsverfolgung aus.
- „Die Datei enthält nicht geprüften Inhalt: Bilder. Bitte entfernen und erneut laden.“ Entfernen Sie alle Bilder, auch das Vorschaubild.
- „Die Datei enthält nicht geprüften Inhalt: Diagramme oder Objekte. Bitte entfernen und erneut laden.“ Entfernen Sie Diagramme, Textfelder, Formen und eingebettete Objekte.
- „Die Datei enthält nicht geprüften Inhalt: externe Verweise. Bitte entfernen und erneut laden.“ Entfernen Sie Verknüpfungen zu anderen Dateien. Gewöhnliche Links zu Webseiten sind erlaubt.
- „Die Datei enthält nicht geprüften Inhalt: sonstiges. Bitte entfernen und erneut laden.“ Die Datei hat einen Teil, den das Programm nicht kennt. Speichern Sie den Inhalt als neue, einfache Datei.
- „Die Datei enthält nicht geprüften Inhalt: Formeln (3 Stellen).“ Wandeln Sie in Excel alle Formeln in Werte um. Wählen Sie dazu „Als Werte einfügen“.
- „2 Stellen nicht ersetzbar“: An einer Stelle, die das Programm nicht ersetzen kann, steht ein Fund. Es wurde nicht gespeichert. Lesen Sie dazu den Absatz über den übrigen Text der Datei im nächsten Abschnitt.
- „1 Fund ist nicht ersetzbar“: Ein Fund reicht über mehrere Absätze oder Zellen oder über einen Tabulator oder Zeilenumbruch. Wählen Sie ihn ab, oder markieren Sie die Teile einzeln.
- „Dieses Ziel ist nicht zulässig“: Wählen Sie beim Speichern einen anderen Namen oder Ordner. Die Endung muss die der Quelle sein. Das Ziel darf nicht die Quelle sein.
- „Die Datei wurde nicht gespeichert (Schreibfehler).“ Prüfen Sie Platz und Rechte im Zielordner und speichern Sie erneut.
- „Ein Zeichen ist im Zielformat nicht darstellbar. Es wurde nichts gespeichert.“ Das betrifft nur das Zurückübersetzen. Ein Originalwert passt nicht in die Datei.

## Was das Programm entfernt und was es nicht prüft

**Eigenschaften werden entfernt.** In Word und Excel stehen Autor, zuletzt gespeichert von, Titel, Thema, Schlagwörter, Firma und eigene Eigenschaften. Beim Speichern werden sie geleert. Der Bericht nennt die Zahl. Sie werden auch beim Zurückübersetzen nicht wiederhergestellt.

**Zahlen und Datumswerte in Excel-Zellen werden nicht geprüft.** Eine Zelle, die nur aus Ziffern besteht, kann eine Nummer sein. Das Programm lässt sie unverändert. Prüfen Sie solche Spalten selbst. Der Bericht sagt das bei jeder Excel-Datei. Dasselbe gilt für Wahrheitswerte und Fehlerwerte.

**Dateinamen und Ordnernamen werden nicht geprüft.** Wählen Sie Namen, die nichts verraten. Das Programm zeigt den Namen nur im Anzeigefeld, nie in Meldungen.

**Ausgeblendetes wird mitgeprüft.** Ausgeblendete Blätter, Zeilen und Spalten sowie ausgeblendeter Text werden wie sichtbarer Text behandelt. Bei Excel-Dateien zählt der Bericht ausgeblendete Blätter, Zeilen und Spalten.

**Der übrige Text der Datei wird durchsucht.** Auch Stellen, die Sie nie sehen, werden geprüft: Blattnamen, Lesezeichen, Kopf- und Fußzeilen, definierte Namen und ähnliche Angaben. Steht dort ein Fund, speichert das Programm nicht. Es nennt die Zahl der Stellen. Ein solcher Fund lässt sich nicht ersetzen. Sie können das Speichern nur freigeben, indem Sie den Fund in der Fundtabelle bewusst abwählen. Tun Sie das nur, wenn der Wert wirklich nicht schützenswert ist.

**Ein Passwort nur aus Sonderzeichen** (zum Beispiel `#*#*#*`) sucht das Programm im übrigen Text nicht. Prüfen Sie solche Werte von Hand.

**Die Zeichengrenze je Excel-Zelle.** Eine Excel-Zelle fasst höchstens 32.767 Zeichen. Würde ein Platzhalter eine Zelle darüber heben, speichert das Programm nicht.

## Vor dem Export aus Word oder Excel

Bereinigen Sie die Datei in Word oder Excel, bevor Sie sie öffnen. Das erspart Ablehnungen und Fehlalarme.

- Löschen Sie Kommentare. Nehmen Sie Änderungen an oder lehnen Sie sie ab.
- Entfernen Sie Bilder, Diagramme, Textfelder und eingebettete Objekte.
- Wandeln Sie Formeln in Werte um.
- Entfernen Sie den Blattschutz, den Mappenschutz und den Dokumentschutz. Der Schutz speichert Prüfwerte des Kennworts in der Datei. Diese Prüfwerte würden stehen bleiben.
- Entfernen Sie in Excel alle benutzerdefinierten Ansichten. Persönliche Ansichten tragen Ihren Benutzernamen und lassen die Datei ablehnen. Der Name jeder anderen Ansicht bleibt in der Datei stehen.
- Entfernen Sie Dokumentvariablen in Word.
- Trennen Sie Serienbrief-Verbindungen in Word. Die Datei wird sonst abgelehnt.
- Entfernen Sie in Excel geschützte Bereiche mit Berechtigungen und die Dateifreigabe mit Benutzernamen. Die Datei wird sonst abgelehnt.
- Speichern Sie alte Dateien (`.doc`, `.xls`) als `.docx` oder `.xlsx`.

## Datei zurückübersetzen

Die KI gibt oft eine Datei zurück, in der die Platzhalter stehen. Das Programm kann sie zurückübersetzen:

1. Wählen Sie zuerst „Datei speichern …“ oder „Für KI kopieren“. Erst dann kennt das Programm die Zuordnung.
2. Wählen Sie „Datei zurückübersetzen …“ (Strg+Umschalt+D). Wählen Sie die Datei der KI als Quelle. Das darf auch ein anderes Format sein als die Datei, die Sie gescannt haben.
3. Das Programm setzt die Originalwerte wieder ein. Platzhalter, die es nicht kennt, bleiben stehen. Die Liste „Nicht zurückübersetzt“ zeigt sie.
4. Vor dem Speichern fragt es: „Die Datei enthält danach wieder die Originalwerte. Sie darf nicht an die KI weitergegeben werden. Fortfahren?“
5. Wählen Sie Ort und Namen. Der Vorschlag ist „rueckuebersetzt“.

Die Zuordnung gibt es nur, solange das Programm geöffnet ist. Nach dem Beenden, nach einem neuen Scan und nach „Zurücksetzen“ lässt sich eine gespeicherte Datei nicht mehr zurückübersetzen. Das Programm fragt vorher, wie bei Text. Bearbeiten Sie die Antwort der KI darum in derselben Sitzung.

Die zurückübersetzte Datei hat keinen Autor, keinen Titel und keine Firma mehr. Sie enthält wieder alle Originalwerte. Behandeln Sie sie wie das Original.

## Wohin mit den gespeicherten Dateien

Speichern Sie Dateien in einen lokalen Ordner auf Ihrem Rechner. Wählen Sie keinen synchronisierten Ordner und möglichst keine Netzfreigabe. Dort könnten andere die Datei sehen oder Kopien entstehen. Löschen Sie die zurückübersetzte Datei, sobald Sie sie nicht mehr brauchen.

Windows kann den Namen einer Datei in der Liste „Zuletzt verwendet“ und im Verlauf des Auswahlfensters merken. Das Programm kann das nicht verhindern. Wählen Sie darum Dateinamen, die nichts verraten.

Beim Ersetzen einer vorhandenen Datei liegt kurz eine Zwischendatei im Zielordner. Stürzt das Programm dabei ab, kann sie dort bleiben. Sie enthält nur das Ergebnis, das Sie ohnehin speichern wollten. Löschen Sie sie dann von Hand.

## Bekannte Grenzen

Das Programm ist kein Rundumschutz. Diese Grenzen sind Absicht oder unvermeidlich. Jede ist durch einen Test festgehalten. Prüfen Sie jede Datei vor dem Weitergeben selbst.

**G-1 Viele echte Dokumente werden abgelehnt.** Dateien mit Bildern, Kommentaren, Änderungen, Diagrammen, Formeln (Excel) oder eingebetteten Objekten gehen erst nach Ihrer Bereinigung. Das ist Absicht.

**G-2 Zahlen und Datumswerte in Excel-Zellen werden nicht geprüft.** Sie bleiben unverändert. Eine Zelle nur aus Ziffern kann eine Nummer sein. Prüfen Sie solche Spalten selbst.

**G-3 Der Zusammenhang endet an der Einheit.** Steht „Tel.“ in einer Zelle und die Nummer in der nächsten Zelle, sieht das Programm den Zusammenhang nicht. Das gilt auch für den Absatz davor. Markieren Sie die Nummer von Hand.

**G-4 Dateinamen und Ordnernamen werden nicht geprüft.** Was Sie selbst als Namen wählen, liegt bei Ihnen. Windows kann den Namen in „Zuletzt verwendet“ speichern.

**G-5 Eigenschaften werden entfernt und nicht wiederhergestellt.** Auch eine zurückübersetzte Datei hat keinen Autor und keine Firma.

**G-6 Die Zuordnung gilt nur im laufenden Programm.** Nach dem Beenden, einem neuen Scan oder „Zurücksetzen“ ist eine gespeicherte Datei nicht mehr zurückübersetzbar.

**G-7 Funde über mehrere Abschnitte.** Reicht ein Fund über mehrere Textabschnitte, steht der Platzhalter im ersten Abschnitt. Die Zurückübersetzung stellt die alten Abschnitte nicht her. Ein Zeichen, das das Programm für Leerzeichen am Rand ergänzt, bleibt auch nach dem Zurückübersetzen stehen.

**G-8 Zeichensatz.** Nur UTF-8 und Windows-1252. Die Erkennung kann sich irren, wenn eine Windows-1252-Datei zufällig wie UTF-8 aussieht. Sie können den Zeichensatz nicht wählen.

**G-9 Höchstens 1.000.000 Zeichen.** Größere Dateien müssen Sie vorher kürzen. Das Programm schneidet nie ab und teilt nie auf.

**G-10 Die Liste der zugelassenen Dateiteile kann zu eng sein.** Echte Dateien enthalten Teile, die abgelehnt werden, zum Beispiel Tabellenobjekte oder Druckeinstellungen, auch wenn sie harmlos sind.

**G-11 Netzlaufwerke.** Das Programm hat keinen Netzcode. Liegt die Datei auf einem Netzlaufwerk, liest und schreibt Windows. Eine zurückübersetzte Datei liegt dort im Klartext.

**G-12 Zwischendatei beim Ersetzen.** Stürzt das Programm beim Ersetzen ab, kann im Zielordner eine Zwischendatei bleiben. Bei der Rückübersetzung enthält sie Klartext.

**G-13 Dateisystemangaben.** Die neue Datei trägt den Zeitpunkt des Speicherns. Mehr Angaben der Quelldatei prüft und übernimmt das Programm nicht.

**G-14 Kein PDF, keine Bilder.** Beides folgt später.

**G-15 Kein Abbruch beim Laden.** Das Laden lässt sich nicht abbrechen. Die Größengrenzen halten die Dauer klein.

**G-16 Aufbau von CSV-Dateien.** Ein ersetzter Wert mit Trennzeichen, Anführungszeichen oder Zeilenumbruch kann die Spalten ändern. Das Programm warnt nur. Prüfen Sie die Spalten danach.

**G-17 Änderung zwischen Prüfen und Lesen.** Tauschen Sie die Datei nicht aus, während sie geöffnet wird. Es gilt, was beim Öffnen gelesen wurde.

**G-18 Reihenfolge.** Das Eingabefeld zeigt die Einheiten in der Reihenfolge der Datei. Es zeigt keine Formatierung, keine Tabellenform und keine Zellkoordinaten.

**G-19 Textfelder, Formen und SmartArt lehnen die Datei ab.** Auch Formen mit Alt-Text werden abgelehnt.

**G-20 Ein Zeilenumbruch im Absatz gilt als Leerraum.** Ein Fund über einen solchen Umbruch ist nicht ersetzbar.

**G-21 Weitere abgelehnte Dateien.** Abgelehnt werden Dateiteile, die nicht in der gängigen Schreibweise für Zeichen (UTF-8) gespeichert sind. Ebenso Dateiteile mit Sonderzeichen im Namen, ein seltenes Packformat für sehr große Dateien und Ordnereinträge in der gepackten Datei.

**G-22 Excel-Maskierungen.** Eine Maskierung wie `_x000D_` löst das Programm nicht auf. Es sieht sie als Text.

**G-23 Kein Ziehen und Ablegen.** Dateien ziehen Sie nicht in das Fenster. Wählen Sie „Datei öffnen …“.

**G-24 Nur bekannte Herstellerangaben.** Dateien mit Angaben fremder Hersteller werden als „sonstiges“ abgelehnt.

**G-25 Ersetzte Hyperlink-Ziele führen ins Leere.** Ein ersetztes Ziel ist danach keine gültige Adresse mehr. Der Link funktioniert erst nach dem Zurückübersetzen wieder.

**G-26 Textdatei nur mit Wagenrücklauf.** Eine Textdatei, deren Zeilen nur mit dem Zeichen „Wagenrücklauf“ enden, erscheint im Eingabefeld als eine Zeile. Das betrifft nur die Anzeige.

**G-27 Harte Verknüpfungen.** Eine harte Verknüpfung als Quelle liest das Programm wie eine normale Datei. Es kann sie nicht unterscheiden.

**G-28 Windows-1252-Datei mit den Zeichen „ÿþ“ am Anfang.** Diese Zeichen am Anfang sehen aus wie die Kennung einer anderen Schreibweise für Zeichen. Die Datei wird darum als nicht unterstützter Zeichensatz abgelehnt.

**G-29 Schreibschutz.** Das Programm erkennt ein schreibgeschütztes Ziel nur auf Windows-Laufwerken. Anderswo entscheidet das Betriebssystem beim Speichern.

**G-30 Unstimmige Angaben im Inhaltsverzeichnis der Datei.** Ein Eintrag für einen fehlenden Teil oder eine Endung, die kein Teil benutzt, macht die Datei „kein gültiges Dokument“.

**G-31 Kommentare und Fremdes in den Verzeichnisteilen.** Kommentare, Text oder unbekannte Angaben im Inhaltsverzeichnis oder in den Dateien mit den Verweisen zwischen den Teilen machen die Datei „kein gültiges Dokument“.

**G-32 Geänderte Teile werden neu geschrieben.** Der Inhalt bleibt gleich, die gespeicherten Daten sind aber nicht Zeichen für Zeichen dieselben. Auch der Anfang des Teils wird einheitlich neu geschrieben.

**G-33 Ungewöhnliche Namen und Kennungen.** Dateiteile mit ungewöhnlichen Namen, Verweis-Kennungen, Endungen oder Zielen werden abgelehnt. Ein kleines Restrisiko bleibt: Die Ziffern einer Verweis-Kennung (höchstens sechs) werden nicht durchsucht.

**G-34 Alternative Inhalte in Word.** Manche Word-Dateien halten für ältere Programme eine zweite Fassung eines Inhalts bereit. Solche Dateien werden wie Diagramme und Objekte abgelehnt, auch wenn keine Zeichnung darin steht.

**G-35 Felder mit externer Quelle.** Abgelehnt werden nur Felder mit diesen Namen: INCLUDETEXT, INCLUDEPICTURE, INCLUDE, LINK, DDE, DDEAUTO, IMPORT, EMBED, DATABASE, MACROBUTTON und RD. Ein anderes Feld wird verarbeitet.

**G-36 Namen und unbekannte Adressen in den Dateiangaben.** Die Namen der technischen Bestandteile einer Datei und unbekannte Adressen in den Dateiangaben werden wie Text durchsucht. Findet das Programm dort etwas, speichert es nicht. Das kann ein Fehlalarm sein.

**G-37 Was die Suche im übrigen Text nicht findet.** Nicht gefunden werden diese Fälle. Ein Wert, der nur als Wortteil in einem längeren Wort steht. Ein Wert unter 3 Zeichen. Ein Teilwort unter 4 Buchstaben. Ein Umlaut ohne Punkte (u statt ü). Kurzformen mit Bindestrich am Rand (zum Beispiel -ab). Werte ohne Buchstabe oder Ziffer. Ein Wert, der genau einem technischen Namen gleicht (zum Beispiel „body“), sperrt das Speichern. Prüfen Sie solche Fälle von Hand.

**G-38 Text außerhalb des gewöhnlichen Absatztextes.** Formeltext in Word und ein Text mit Zeilenumbruch innerhalb eines Absatzstücks sind übriger Text. Sie werden durchsucht, aber nie ersetzt. Ein Fund dort sperrt das Speichern.

**G-39 Originalwerte mit Tabulator oder Zeilenumbruch.** Ein Originalwert mit Tabulator oder Zeilenumbruch lässt sich in Word und Excel nicht zurücksetzen. Die Meldung lautet: „Ein Zeichen ist im Zielformat nicht darstellbar.“

**G-40 Eingebaute Office-Namen.** Namen wie „Office“, „Calibri“ oder „Table Grid“ werden nicht als Teilwort gesucht. Der ganze Wert wird dort gesucht.

**G-41 Druckzeilen in Excel.** In einer Kopf- oder Fußzeile der Druckansicht hängt dem Fund ein Formatcode an (zum Beispiel &L). Abwählen können Sie nur den Wert samt Code.

**G-42 Jede Formel lehnt die Datei ab.** Auch eine einfache Summe. Nicht abgelehnt werden reine Zellbezüge, Zahlen und eine Liste aus Wörtern in einer Auswahlliste.

**G-43 Zelltext mit Zeilenumbruch.** Ein Zelltext mit dem Zeichen „Wagenrücklauf“ ist übriger Text und nicht ersetzbar.

**G-44 Eine Excel-Zelle hat höchstens 32.767 Zeichen.** Ein Platzhalter darf eine Zelle nicht darüber heben. Sonst wird nicht gespeichert.

**G-45 Nur bekannte Bestandteile in Excel.** Für Mappe und Blatt gibt es eine Liste erlaubter Bestandteile. Alles andere wird abgelehnt, auch wenn es harmlos ist.

**G-46 Unbekannte Elemente von Herstellern.** Unbekannte Bestandteile, die Microsoft für eigene Erweiterungen vorsieht, werden geladen und nur durchsucht. Sie werden nicht abgelehnt.

**G-47 Unbekannte Inhalte in Alternativen.** Ein unbekannter Bestandteil in einer Alternative lehnt die Excel-Datei ab. Excel hält dort eine zweite Fassung für ältere Programme bereit. Dasselbe gilt für einen Bestandteil ohne Herkunftsangabe direkt oben in der Datei.

**G-48 Benutzerangaben in Excel.** Abgelehnt werden eine Sicherheitskennung eines geschützten Bereichs, ein Benutzername der Dateifreigabe und eine persönliche Ansicht. Nicht erkannt werden benutzerdefinierte Ansichten ohne die Kennzeichnung „persönlich“ (ihr Name bleibt in der Datei stehen) und Kennungen in den Erweiterungen von Microsoft.

**G-49 Serienbrief-Verbindungen.** Eine Datenverbindung für Serienbriefe in Word lehnt die Datei ab, auch wenn sie nichts nach außen tut.

**G-50 Die Liste der erlaubten Bestandteile gilt nur zwei Ebenen tief.** Das gilt auch nur für eine Ebene mit Alternativen. Tiefer gilt nur die Liste der verbotenen Bestandteile.

**G-51 Kennwort-Prüfwerte, Dokumentvariablen und Namen geschützter Bereiche.** Sie bleiben als durchsuchter übriger Text stehen. Das Programm ersetzt und entfernt sie nicht. Entfernen Sie den Schutz, die Dokumentvariablen und die Namen geschützter Bereiche vorher selbst.

## Fragen

Bei Fragen oder wenn etwas nicht erkannt wurde, wenden Sie sich an: [Name oder Postfach des Ansprechpartners hier eintragen]. Schicken Sie nie die Originaldatei mit.
