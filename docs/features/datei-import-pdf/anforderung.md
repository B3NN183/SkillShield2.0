# Anforderung: Datei-Import, Stufe 2: PDF-Dateien (`datei-import-pdf`)

Stand: 13.12.2026. Geschrieben vom product-owner. Alle Beispiele sind erfunden. Dieses Feature baut **keinen neuen
Erkenner** und ändert keinen bestehenden. Es lässt das Programm den **Text einer PDF-Datei** lesen, mit den vorhandenen
Erkennern prüfen und als **Textdatei** pseudonymisiert speichern. Die PDF-Datei selbst wird nie verändert und nie
wieder als PDF ausgegeben.

Grundlagen: `Plan.md` (Kap. 2, 3, 4, 5, 10, 11, 13, 14 und die Nachträge vom 24.11. bis 13.12.2026),
`docs/features/uebersicht-it-infrastruktur.md` (Abschnitt 1, 6, 7), `docs/features/datei-import-stufe1/anforderung.md`
(im Folgenden „Stufe 1“; dort die Entscheidungen D-1 bis D-15, die Kriterien AK-1 bis AK-85, die Meldungen M-1 bis M-18
und die Grenzen G-1 bis G-51), `docs/features/datei-import-stufe1/architektur.md` (Kap. 6, 13, 14 und 17),
`docs/betrieb/dateien-anleitung.md`, `docs/betrieb/erste-schritte.md` und `README.md`.

Reihenfolge der Datei-Features (vom Nutzer am 11.12.2026 genehmigt): (1) Stufe 1, fertig seit 13.12.2026; (2) **dieses
Feature, PDF mit Apache PDFBox** (die Bibliothek ist genehmigt, Apache POI nicht); (3) später Screenshots und OCR mit
Tess4J. **OCR gehört nicht zu diesem Feature.**

## Was ich nachgeprüft habe (Lesebefund, nichts gebaut, nichts ausgeführt)

- **Stufe 1 hat Anhängepunkte für PDF vorbereitet** (Architektur Kap. 14): neuer Wert im Dateiformat, ein Zweig beim
  Laden und Speichern, dieselbe Lese- und Schreibstelle, derselbe Dateimodus. Die Textformate sind dort „die ganze
  Datei ist eine Einheit“ (Stufe 1 D-4). PDF folgt diesem Muster, weil das Ergebnis eine Textdatei ist.
- **`.pdf` ist heute überall als „nicht unterstützt“ festgehalten:** Stufe 1 AK-1 (Liste der abgelehnten Endungen),
  `docs/betrieb/dateien-anleitung.md` (Zeile 49 und G-14), `docs/betrieb/erste-schritte.md` (Punkt 7: „PDF-Dateien und
  Screenshots werden nicht bearbeitet“), `README.md` (Zeilen 30, 173, 187) und die Tests dazu (`ErsteSchritteTest`,
  `DokumenteWiderspruchsfreiTest`, `DateiGrenzenVollstaendigTest`, `DateiAnleitungTest`). Das sind zwangsläufige
  Änderungen (AK-70).
- **„Erste Schritte“ hat laut letztem Commit 900 Wörter, das ist die Obergrenze.** Eine Änderung an Punkt 7 darf
  die Wortzahl nicht erhöhen (AK-67).
- **Die Auslieferung hat zehn Dateien.** Die PDF-Hinweise kommen in die vorhandene Anleitung
  (`Anleitung-Dateien.txt`), nicht in eine neue Datei (AK-66, AK-67).
- **Plan.md Kap. 4 nennt PDFBox bereits** (Zeile 20); es gibt keine Abweichung bei der Bibliothek. Abweichung ist die
  Ausgabe: Plan Kap. 3 „Export“ meint Dateien im selben Format; hier ist die Ausgabe Text (D-1).
- **Nicht gelesen:** die Quelltexte, die PDFBox-Schnittstelle und das Verhalten der Bibliothek im Einzelnen
  (Schriftenspeicher, Protokollausgabe, Umgang mit verborgenen Ebenen, Reparaturmodus). Wo ein Kriterium davon abhängt,
  steht es als Frage an den architect (Abschnitt „Offene Fragen“) und als Streichregel D-12. Ich habe nichts davon
  vorausgesetzt.

## Kennzeichnung der Kriterien

- **[L]** = ohne Bildschirm prüfbar (läuft in `mvn verify`, auch headless). **[U]** = nur am Bildschirm prüfbar; ein
  Prüfer ohne Bildschirm meldet [U]-Kriterien als „nicht geprüft“, nicht als bestanden. **[Betrachter]** = nur mit einem
  echten PDF-Betrachter prüfbar (Stichprobe von Hand); sonst „nicht geprüft“.
- „Text der Datei“ = der aus der PDF gelesene und nach D-4 bereinigte Text; er steht im Eingabefeld und ist die einzige
  Einheit (D-2). „Fund“ wie im Kern (`Finding`).
- „Marke“ = eine eindeutige erfundene Zeichenfolge, die ein Test an einer Stelle der Eingabedatei einbaut (zum Beispiel
  `lecktest-07@kv-beispiel.example`; sie ist eine E-Mail-Adresse, damit der Scanner sie sicher findet). Die Marke wird
  in jedem Fall entweder als Fund ersetzt oder steht nirgends in der Ausgabe.

## Entscheidungen (ohne Rückfrage getroffen: möglichst viel schützen, im Zweifel kleiner und einfacher)

- **D-1: Die Ausgabe ist eine Textdatei (`.txt`), nie wieder eine PDF.** Abgewogen wurde gegen „Schwärzen in der PDF“:

  | | Text lesen und als Textdatei ausgeben | Schwärzen in der PDF |
  |---|---|---|
  | Was im Ergebnis steht | nur der Text, den das Programm gelesen und geprüft hat | die ganze PDF mit allem, was darin steckt |
  | Verborgenes (Metadaten, Anhänge, Lesezeichen, Anmerkungen, ältere Fassungen, Text unter Bildern, JavaScript) | gelangt nie ins Ergebnis, weil es nicht ausgegeben wird | müsste einzeln gefunden, geprüft und entfernt werden; jede übersehene Stelle leckt |
  | Nachweis „nichts durchgelassen“ | einfach: Ausgabe gleich dem geprüften Text (wie Stufe 1 AK-49) | sehr schwer: Text steht verstreut in Strömen, Schriften und Zeichenfolgen; Ersetzen verändert Zeilenbreiten und Schriftzuordnung |
  | Rückübersetzung | die vorhandene für Textdateien | eigene Umkehrung im PDF-Aufbau |
  | Nutzen für den Zweck (KI lernt, wie Tickets und Dokumentation geschrieben werden) | voll: Satzbau und Fachbegriffe bleiben | Layout wäre gut, ist aber für den Zweck unnötig |
  | Aufwand und Risiko | klein | groß |

  Entscheidung: **Text.** Das Original bleibt unberührt. Layout, Schriften, Bilder und Tabellenform gehen bewusst
  verloren (G-52). Ein Schwärzen in der PDF ist nicht Teil dieses Features und wird nicht nachgereicht, solange
  der Zweck mit Text erreicht ist.
- **D-2: Der Text der Datei ist eine Einheit, wie bei den Textformaten.** Der Scanner sieht den ganzen Text wie
  eingefügten Text. Folge: Die Funde sind für denselben Text gleich denen beim Einfügen (AK-59), Kontextwörter und Werte
  auf derselben Textzeile werden zusammen gesehen, und es gibt keine Einheitengrenzen, keine Restsuche und keine
  Meldungen M-14 und M-15 (nichts in der Ausgabe liegt außerhalb des geprüften Textes).
- **D-3: Leitregel „Was ausgegeben wird, wird geprüft; was nicht ausgegeben wird, wird gezählt und genannt.“** Es gibt
  keine dritte Art. Ein Inhalt der PDF ist entweder Teil des Textes der Datei (und damit im Eingabefeld sichtbar,
  geprüft, ersetzbar), oder er wird nicht ausgegeben (dann kann er nicht lecken; der Dateibericht nennt ihn mit Zahl),
  oder er lässt die Datei scheitern. Die Tabelle legt je Inhaltsart die Regel fest:

  | Inhalt der PDF | Regel | Grund |
  |---|---|---|
  | Seitentext in der Reihenfolge der Seiten | **gelesen und geprüft** | Kern der Aufgabe |
  | Kopf- und Fußzeilen, Tabellentext, Text in Kästen | **gelesen und geprüft** (als Seitentext; sie stehen je Seite im Text) | Servernamen und Namen stehen oft dort |
  | unsichtbarer, weißer, verdeckter, winziger oder außerhalb des Seitenrands liegender Text | **gelesen und geprüft**, soweit die Bibliothek ihn liefert (AK-12) | Ausblenden schützt nicht (wie Stufe 1 D-7); im Eingabefeld sieht der Anwender, was drinsteht |
  | Text in ausgeschalteten Ebenen | **gelesen und geprüft** oder nicht ausgegeben (AK-12; Grenze, wenn die Bibliothek ihn nicht liefert) | gleiche Begründung |
  | Seiten ohne Text mit Bild oder Zeichnung (Scan) | **Datei abgelehnt** (M-19) | gehört zur OCR; nie leer oder halb durchlassen |
  | Seite ganz ohne Inhalt | zulässig, gezählt | nichts geht verloren |
  | Seite mit Text und seitenfüllendem Bild | gelesen; Bildinhalt nicht ausgegeben; **Hinweis und Rückfrage vor dem Speichern** | der Text-Teil ist geprüft, der Bild-Teil fehlt; der Mensch entscheidet |
  | Bilder auf Seiten mit Text (Logo, Schaubild, Bildschirmfoto) | **nicht ausgegeben**, gezählt; Text in Bildern wird nicht geprüft und nicht ausgegeben | anders als bei Word und Excel gelangt das Bild nicht in die Ausgabe; die Ablehnung wie in Stufe 1 D-7 wäre hier ein reiner Fehlalarm |
  | Text, der nicht lesbar zugeordnet ist (Schrift ohne Unicode-Zuordnung) | **Datei abgelehnt**, wenn mehr als 10 % einer Seite betroffen sind (M-20); darunter entfernt und gezählt | sonst Zeichensalat, in dem kein Erkenner arbeitet |
  | verschlüsselte oder kennwortgeschützte Datei (jede Art, auch nur Berechtigungsschutz) | **Datei abgelehnt** (M-8), es wird kein Kennwort versucht | nicht lesbar; ein Berechtigungsschutz „kein Kopieren“ wird nicht umgangen |
  | dynamische Formulare (XFA) | **Datei abgelehnt** (M-13, „Formulare (XFA)“) | die Seite zeigt nur einen Platzhaltertext, der eigentliche Inhalt steht in XML |
  | ausgefüllte Formularfelder (AcroForm) | **nicht ausgegeben**, gezählt; Rückfrage vor dem Speichern | Feldwerte sind kein Seitentext; sie fehlen in der Ausgabe (G-57) |
  | Kommentare, Textanmerkungen, Freitext-Anmerkungen, Stempel | **nicht ausgegeben**, gezählt; Rückfrage vor dem Speichern | Autorennamen und Text; fehlt in der Ausgabe (G-57) |
  | Links (Ziele) | **nicht ausgegeben**, gezählt | sichtbarer Linktext ist Seitentext; das Ziel fehlt (G-57) |
  | eingebettete Dateien (Anhänge, Portfolio) | **nicht geöffnet, nicht gelesen, nicht ausgegeben**, gezählt; Rückfrage vor dem Speichern | Inhalt wäre ungeprüft |
  | JavaScript, Aktionen (Öffnen, Starten, Absenden, externe Ziele) | **nie ausgeführt**, nicht ausgegeben; im Bericht als „vorhanden“ | AK-30 |
  | Metadaten (Autor, Titel, Thema, Schlagwörter, Ersteller, Erzeuger, XMP), Lesezeichen, Seitenbezeichnungen, benannte Ziele, Alt-Texte des Strukturbaums, Namen der Ebenen, Schriftnamen | **nicht ausgegeben**; im Bericht ein fester Satz | klassische Leckstellen; nicht umkehrbar (G-57) |
  | ältere Fassungen (spätere Änderungen an der Datei) | nur die aktuelle Fassung wird gelesen; die älteren nicht | gelöschter Text älterer Fassungen gelangt nicht in die Ausgabe (G-58) |
  | digitale Signaturen | nicht geprüft, nicht ausgegeben | die Ausgabe ist keine signierte Datei (G-67) |
  | beschädigte Datei, die nur durch Reparatur lesbar wäre | **Datei abgelehnt** (M-7), es wird nicht repariert | Reparatur rät und kann Inhalt aus alten oder verwaisten Teilen lesen (G-59) |

- **D-4: Textbereinigung, fest und vollständig.** Der gelesene Text wird vor dem Scan nur in diesen Punkten verändert:
  (1) Ligaturen (U+FB00 bis U+FB06) werden in ihre Buchstaben aufgelöst („ﬁ“ wird „fi“); (2) geschützte Leerzeichen
  (U+00A0, U+202F) werden normale Leerzeichen; (3) weiche Trennstriche (U+00AD) und Zeichen ohne Breite (U+200B bis
  U+200D, U+2060, U+FEFF) werden entfernt; (4) Steuerzeichen außer Zeilenumbruch und Tabulator, unpaarige Ersatzzeichen
  und die Zeichen U+FFFD, U+FFFE und U+FFFF werden entfernt; (5) Zeilenenden sind einheitlich `\n`. Begründung:
  Die Zeichen unter (1) bis (4) sind in einer PDF Folge des Satzes, nicht Teil des Werts; ein Wert wie
  `fileserver01` oder `Tel.` + Nummer würde sonst nicht erkannt. Alles andere (Umlaute, `ß`, `€`, Anführungszeichen,
  Bindestriche, Tabulatoren) bleibt unverändert. Die Zahl entfernter und aufgelöster Zeichen steht im Dateibericht.
- **D-5: Zeilen bleiben, wie die Bibliothek sie liefert; keine Silbentrennung wird aufgelöst.** Das Programm rät nicht,
  ob ein Bindestrich am Zeilenende zu einem Wort gehört (`Pass-` / `wort` oder `dbsrv-` / `ora01`). Folge: Ein Wert, der
  über ein Zeilenende getrennt ist, wird nicht erkannt (G-55). Gegenmittel: Der Dateibericht nennt die Zahl der Zeilen,
  die auf einen Bindestrich enden, damit der Anwender diese Stellen von Hand prüft und markiert (AK-15, AK-16).
  Begründung: Raten würde den Text verändern (Strukturerhaltung) und Fehlalarme erzeugen.
- **D-6: Größen- und Mengengrenzen (fest, je ein Test an der Grenze).** Die Zahlen sind eine Festlegung des product-owner;
  der architect darf sie nur mit gemessener Begründung ändern, und der Nutzer sieht es beim Freigabe-Stopp.

  | Grenze | Wert | Meldung |
  |---|---|---|
  | PDF-Datei (Bytes) | höchstens 10 MiB (wie Office) | M-4 |
  | Seiten | höchstens 200 | M-10 |
  | Text der Datei (Zeichen, nach der Bereinigung) | höchstens 1.000.000 (wie bei eingefügtem Text) | M-5 |
  | entpackte Größe je gelesenem Inhaltsstrom | höchstens 16 MiB | M-10 |
  | entpackte Größe aller gelesenen Ströme | höchstens 32 MiB | M-10 |
  | Gesamtdauer des Lesens | höchstens 60 Sekunden | M-21 |

  Es wird nie mehr als Grenze plus ein Byte beziehungsweise Zeichen gelesen oder entpackt. Gezählt wird, was tatsächlich
  gelesen wird, nie, was die Datei im Kopf angibt. Bilddaten werden weder entpackt noch decodiert (sie werden nur
  gezählt).
- **D-7: Strenges Lesen, kein Reparieren, kein Ausführen.** Die Datei beginnt an Byte 0 mit `%PDF-` und einer Version
  1.0 bis 1.7 oder 2.0 (sonst M-7; schützt vor Dateien, die zugleich etwas anderes sind). Eine Datei mit beschädigter
  Verweistabelle, fehlendem Ende oder falschen Längenangaben wird abgelehnt (M-7), nicht rekonstruiert. Aktionen,
  JavaScript, Starten von Programmen, Absenden von Formularen und externe Verweise werden nie ausgeführt, nie verfolgt und
  nie geöffnet.
- **D-8: Keine Spuren, keine Protokollausgabe der Bibliothek, kein Netz.** Die Bibliothek bekommt nur die Bytes, die
  die vorhandene Lesestelle geliefert hat (kein Dateipfad: Stufe 1 AK-65). Sie legt nichts an (kein Schriftenspeicher
  im Benutzerordner oder Temp-Ordner, keine Auslagerungsdatei), schreibt nichts auf Konsole oder in ein Protokoll und
  öffnet keine Verbindung. Wäre dafür eine Einstellung nötig, ist sie Teil dieses Features (AK-48, AK-49).
- **D-9: Rückübersetzung ist die vorhandene für Textdateien.** Die Ausgabe ist eine `.txt`; sie ist die einzige
  Datei, die zurückübersetzt werden kann, und nur mit der Zuordnung der laufenden Sitzung (Stufe 1 D-12, G-6). Eine
  PDF als Quelle der Rückübersetzung wird abgelehnt (M-22). Ein „PDF zurück“ gibt es nicht.
- **D-10: Speichern.** Wie Stufe 1 D-10 (Original nie verändert, Ziel wählt der Anwender, Ersetzen nur nach Rückfrage,
  kein Zwischenspeichern von Klartext, atomares Ersetzen). Abweichungen: Die Endung des Ziels ist **`.txt`** (nicht die der
  Quelle); der Vorschlag ist `pseudonymisiert.txt`; Zeichensatz UTF-8 ohne Kennung, Zeilenende `\n`. Alle anderen Endungen,
  auch `.pdf`, ergeben M-16.
- **D-11: Rückfrage vor dem Speichern, wenn Inhalt nicht übernommen wird.** Gibt es nicht ausgegebenen **Inhalt**
  (Kommentare und Anmerkungen, ausgefüllte Formularfelder, Anhänge, Seiten mit seitenfüllendem Bild), fragt das Programm
  vor dem Speichern mit den Zahlen nach (Vorgabe „Abbrechen“; AK-28). Links, Lesezeichen, Metadaten, Ebenen und
  JavaScript lösen keine Rückfrage aus, weil dort kein Seiteninhalt fehlt; sie stehen nur im Bericht. Begründung: Der Mensch
  entscheidet; eine Ausgabe, in der der Hauptinhalt fehlt (ein ausgefülltes Formular), soll nicht unbemerkt entstehen.
  „Seitenfüllend“ heißt: das Bild bedeckt mindestens die Hälfte der Seitenfläche (Festlegung, G-65).
- **D-12: Bibliothek und Streichregel.** Einzige neue Laufzeitabhängigkeit ist Apache PDFBox mit ihren **zwingenden**
  Abhängigkeiten (Namen, Versionen und Lizenzen nennt der architect); optionale Teile (Entschlüsselung, Bildformate,
  JBIG2) und jede weitere Bibliothek und jedes Build-Plugin sind ausgeschlossen. Wäre doch mehr nötig, **hält der architect
  an und fragt den Nutzer**. Kann der architect für ein Kriterium nicht nachweisen, dass PDFBox es erfüllt, gilt: Ein
  Kriterium, das Ungeprüftes verhindern soll, wird **nicht gestrichen, sondern durch eine strengere Ablehnung ersetzt**
  (zum Beispiel: kann die „leere Seite“ nicht erkannt werden, ist jede Seite ohne Text eine Ablehnung). Kriterien, die
  nur Vollständigkeit der Ausgabe betreffen (AK-12, AK-16 Teile), dürfen als Grenze entfallen, wenn das Fehlende
  dann nachweislich nirgends in der Ausgabe steht. Die Entscheidung steht in `architektur.md` und wird beim
  Freigabe-Stopp sichtbar.
- **D-13: Meldungen.** Wie Stufe 1 D-13: fester deutscher Text, Grund und Weg, nie Dateiname, Ordnername, Inhalt,
  Metadaten, Schriftname, Ausnahmetext oder Text der Bibliothek. Neu und geändert siehe Abschnitt „Meldungen“.

## User Story

Als Kollegin oder Kollege der KV-IT, die oder der interne Tickets und Betriebsdokumentation für eine KI aufbereitet,
möchte ich eine PDF-Datei (zum Beispiel einen Ticket-Export oder ein Betriebshandbuch) auswählen, ihren Text wie
eingefügten Text prüfen und als pseudonymisierte Textdatei speichern, damit auch Unterlagen, die nur als PDF vorliegen,
einer KI als Lernbeispiel dienen können, ohne dass Namen, Server, Konten oder Passwörter oder versteckte Inhalte der
PDF (Metadaten, Anhänge, Kommentare) mitgehen, und damit die Antwort der KI als Text wieder mit den Originalwerten lesbar
wird.

Als IT-Verantwortlicher möchte ich, dass das Programm PDF-Dateien, die es nicht vollständig lesen kann (gescannte
Seiten, Verschlüsselung, beschädigter Aufbau, böswillig gebaute Dateien), mit einer klaren Meldung ablehnt, statt sie halb
gelesen durchzulassen, und dass die neue Bibliothek nichts schreibt, nichts protokolliert und nichts ausführt, damit
ich das Programm freigeben kann.

## Akzeptanzkriterien

Je Beispiel Ja/Nein. Alle Beispiele und Testdaten sind erfunden. Prüf-PDFs werden zur Laufzeit im Test aus Bytes erzeugt
oder liegen als Ressourcen mit synthetischem Inhalt (keine mit einem echten Werkzeug erzeugten Dateien, weil sie
Eigenschaften der Entwickler enthalten könnten). Mindestens 15 Prüf-PDFs sind **ohne PDFBox** aus Bytes gebaut (AK-65), damit
Erzeuger und Leser nicht dieselbe Bibliothek sind.

### A. Datei wählen und Ablauf

- **AK-1 (Endung) [L].** `.pdf` (beliebige Groß-/Kleinschreibung) wird angenommen. Abgelehnt mit M-1, ohne etwas zu
  laden: `.pdf.exe`, `.pdf.` (Punkt am Ende), `.pdfx`, `.fdf`, `.xfdf`, `.ps`, `.eps`, `.ai`, `.xps`, `.oxps`. Alle
  bisher abgelehnten Endungen aus Stufe 1 AK-1 außer `.pdf` bleiben abgelehnt; die Endungsliste in M-1 nennt `.pdf`.
- **AK-2 (Dateikopf) [L].** Eine `.pdf`-Datei, die nicht an Byte 0 mit `%PDF-1.0` bis `%PDF-1.7` oder `%PDF-2.0` beginnt,
  ergibt M-7: Textdatei, Word-, Excel- oder ZIP-Datei mit Endung `.pdf`, eine Datei mit Bytes vor `%PDF-` (auch nur
  einem), eine Datei mit Version `%PDF-3.0`. Eine Datei `.txt` mit PDF-Inhalt ergibt weiter M-6 (Stufe 1 AK-13).
- **AK-3 (nur lesen, begrenzt, eine normale Datei) [L].** Stufe 1 AK-2 und AK-3 gelten unverändert auch für `.pdf`
  (Ordner, Gerät, fehlende Datei, kein Recht, Link: M-2; höchstens Grenze plus ein Byte gelesen; Quelle sofort geschlossen,
  danach löschbar und verschiebbar). Je Ablehnungsfall gibt es mindestens einen Test mit einer PDF-Datei.
- **AK-4 (Dateimodus) [L].** Nach erfolgreichem Laden zeigt das Eingabefeld den Text der Datei, ist schreibgeschützt, und
  die bisherige Fundliste ist geleert; die Zuordnung bleibt bis zum nächsten Scan. Stand vorher nicht leerer Text im
  Eingabefeld, fragt das Programm wie in Stufe 1 AK-4 vor dem Laden (Vorgabe „Abbrechen“). Während eines laufenden Scans ist
  „Datei öffnen“ gesperrt.
- **AK-5 (nur der Text wird gehalten) [L].** Nach dem Laden hält der Zustand des Programms den Text der Datei und die
  Zahlen des Berichts, **nicht** die Bytes der PDF und keine Objekte der Bibliothek (Test: kein Verweis darauf). Nach
  Zurücksetzen, nach dem Laden einer anderen Datei und beim Beenden hält er auch den Text nicht mehr.
- **AK-6 (Scan und Bedienung wie bei Text) [L].** Scannen, Fundtabelle, Abwählen, „Alle anwählen“ (weiter kein „Alle
  abwählen“), Markieren von Hand, Bereich 3, die Rückfrage vor einem Scan, der eine Zuordnung ersetzt, Profil, eigene
  Begriffe und die Rückfragen vor Beenden und Zurücksetzen verhalten sich wie bei Textdateien (Stufe 1 AK-5, AK-6, AK-75).
  Die Dateifunktionen berühren die Zwischenablage nicht.
- **AK-7 (Dateibericht) [L].** Nach dem Laden zeigt das Programm einen Bericht aus festen Texten und Zahlen, ohne Inhalt,
  Namen und Pfade: Seiten; Zeichen; Seiten ohne Inhalt; Seiten mit seitenfüllendem Bild; Bilder insgesamt; Links;
  Kommentare und Anmerkungen; Formularfelder (davon ausgefüllt); Anhänge; Ebenen; „JavaScript vorhanden“ (ja/nein);
  Lesezeichen; Zahl aufgelöster und entfernter Zeichen (D-4); Zahl der Zeilen mit Bindestrich am Ende (D-5); ein fester
  Satz: „Metadaten, Lesezeichen und Link-Ziele werden nicht übernommen; Text in Bildern wird nicht geprüft.“ Der Bericht
  bleibt sichtbar, bis die Datei verworfen wird.

### B. Text lesen

- **AK-8 (Vollständigkeit und Reihenfolge) [L].** Eine einspaltige Prüf-PDF mit 5 Seiten und je einer Marke und einem
  Kennwort je Seite liefert den Text der Seiten in Seitenreihenfolge (nicht in der Reihenfolge der Dateiteile; Test mit
  vertauschter Ablage); innerhalb einer Seite stehen die Zeilen von oben nach unten; jede Marke steht genau einmal im
  Text und wird als Fund gezeigt.
- **AK-9 (Seitentrenner) [L].** Zwischen der letzten Zeile einer Seite und der ersten der nächsten steht genau eine
  Leerzeile; es werden keine Seitenmarken oder sonstigen Zeichen eingefügt.
- **AK-10 (Tabellenzeile) [L].** In einer Prüf-PDF mit Tabelle (linke Spalte Beschriftung, rechte Spalte Wert, einzeilige
  Zellen; der Aufbau des Referenz-Tickets als Tabelle) steht jede Beschriftung mit ihrem Wert in **derselben Textzeile**,
  die Beschriftung zuerst. Die Funde (Typ, Fundtext, Konfidenz, Quelle) sind gleich denen der einzeiligen Fassung
  (`Melder: …`). Mehrzeilige Zellen und mehrspaltiger Satz: G-56.
- **AK-11 (Kopf- und Fußzeilen) [L].** Text in Kopf- und Fußzeilen steht im Text (einmal je Seite, an der Stelle der Seite,
  an der er gezeichnet ist) und wird geprüft; ein erkannter Wert dort erhält auf allen Seiten denselben Platzhalter.
- **AK-12 (unsichtbarer und verdeckter Text) [L].** Eine Prüf-PDF hat je eine Marke in: weißer Schrift auf weißem Grund;
  Textdarstellung „unsichtbar“ (wie bei OCR-Ebenen); Schriftgröße 1; außerhalb des Seitenrands; hinter einem Bild; in einer
  ausgeschalteten Ebene; auf einer um 90 Grad gedrehten Seite. Die ersten fünf Marken stehen im Text und sind Funde. Für die
  Ebene und die gedrehte Seite gilt: im Text und Fund, **oder** nicht im Text und als Grenze mit Test festgehalten; in
  keinem Fall steht eine Marke roh in der Ausgabe.
- **AK-13 (Textbereinigung) [L].** Ein Test je Punkt von D-4: Ligatur „ﬁ“ wird „fi“; geschütztes Leerzeichen wird
  Leerzeichen; weicher Trennstrich und Zeichen ohne Breite werden entfernt (auch mitten in einer Marke: sie wird danach als
  Fund erkannt); ein Steuerzeichen (zum Beispiel U+0007), ein unpaariges Ersatzzeichen und U+FFFD werden entfernt;
  Umlaute, `ß`, `€`, typografische Anführungszeichen, Bindestriche und Tabulatoren bleiben unverändert; die Zahl im
  Bericht stimmt.
- **AK-14 (Bereinigung ohne Fehlalarm) [L].** Die Bereinigung erzeugt keinen Fund: Jeder Satz der vorhandenen
  Negativkorpora, mit eingestreuten Ligaturen, geschützten Leerzeichen und weichen Trennstrichen in PDF-Form, liefert
  dieselbe Fundzahl wie der eingefügte Satz (0, wo es beim Einfügen 0 sind).
- **AK-15 (Silbentrennung, kein Raten) [L].** Eine Prüf-PDF mit drei Zeilen, die auf einen Bindestrich nach Buchstabe oder
  Ziffer enden (zum Beispiel `…dbsrv-` mit `ora01` in der nächsten Zeile), erscheint im Text mit unveränderten Zeilen; der Bericht
  nennt „3“. Kein Zeilenumbruch wird entfernt oder eingefügt.
- **AK-16 (Wert über Zeilenende von Hand markieren) [L].** Ein Wert, der über ein Zeilenende getrennt ist, wird vom
  Scanner nicht erkannt (G-55, Test `bekannteGrenze…`); eine von Hand gesetzte Markierung über beide Zeilen wird wie
  bei eingefügtem Text ersetzt, und die Ausgabe enthält den Wert nicht mehr.
- **AK-17 (Lesbarkeit) [L].** Eine Prüf-PDF mit einer Schrift ohne Unicode-Zuordnung, bei der mehr als 10 % der
  Nicht-Leerraum-Zeichen einer Seite keinen gültigen Text ergeben, wird mit M-20 (mit Zahl der Seiten) abgelehnt; bei
  genau 10 % und weniger wird sie geladen (Test an der Grenze und bei Grenze plus ein Zeichen), die Zeichen werden
  entfernt und im Bericht gezählt.

### C. Ablehnungen

- **AK-18 (verschlüsselt) [L].** Jede Datei mit Verschlüsselungseintrag ergibt M-8, ohne dass Text gelesen oder ein
  Kennwort versucht wird (Marke im Seitentext: nicht im Zustand, nicht in der Meldung): Kennwort zum Öffnen, nur
  Berechtigungsschutz (leeres Öffnen-Kennwort), RC4, AES-128, AES-256, Zertifikatsschutz.
- **AK-19 (ganz ohne Textebene) [L].** Eine Datei, bei der **jede** Seite ohne Text ist und mindestens eine Seite ein Bild
  oder eine Zeichnung enthält (gescannte PDF), ergibt M-19 mit der Zahl der Seiten ohne Text; nichts wird geladen.
- **AK-20 (gemischte Datei) [L].** Eine Datei mit 9 Textseiten und einer Seite ohne Text, die ein Bild oder eine Zeichnung
  enthält, ergibt M-19 (Zahl 1); die Textseiten werden **nicht** halb geladen. Das gilt für jede Lage der Bildseite (erste,
  mittlere, letzte).
- **AK-21 (leere Seite) [L].** Eine Seite ohne Text, ohne Bild, ohne Zeichnung, ohne Anmerkung und ohne Zeichenvorgänge
  zählt als leer; die Datei wird geladen, der Bericht nennt die Zahl. Im Zweifel gilt eine Seite als nicht leer: Eine Seite
  ohne Text mit auch nur einem sichtbaren oder unsichtbaren Zeichenvorgang (Rahmen, Linie, Bild) ergibt M-19.
- **AK-22 (nichts zu lesen) [L].** Eine Datei ohne Seiten und eine Datei, deren Seiten alle leer sind, ergibt M-3.
- **AK-23 (Seite mit Text und seitenfüllendem Bild) [L].** Eine Seite mit Text und einem Bild, das mindestens die Hälfte der
  Seitenfläche bedeckt, wird geladen (der Text-Teil ist geprüft); der Bericht nennt die Zahl solcher Seiten; vor dem Speichern
  gilt AK-28. Ein Bild unter der Hälfte (Logo) löst nur die Zählung der Bilder aus. Test an der Grenze (genau die Hälfte,
  knapp darunter).
- **AK-24 (dynamische Formulare) [L].** Eine Datei mit XFA-Formular ergibt M-13 mit der Teilart „Formulare (XFA)“; nichts
  wird geladen. Eine Datei mit gewöhnlichen Formularfeldern (AcroForm ohne XFA) wird geladen (AK-27).
- **AK-25 (beschädigt, nicht reparieren) [L].** Je eine Datei mit abgeschnittenem Ende, fehlendem `%%EOF`, falschen
  Verweistabelle-Einträgen, falschen Längenangaben der Ströme und fehlendem Seitenbaum ergibt M-7. Für die Datei, deren
  Inhalt sich durch Reparatur lesen ließe (Verweistabelle zerstört, Seitentext mit Marke vorhanden), steht die Marke weder in
  der Ausgabe noch in einer Meldung noch im Zustand.
- **AK-26 (aktuelle Fassung) [L].** Eine Datei mit zwei Fassungen (ursprünglicher Text mit Marke A, per späterer
  Änderung ersetzt durch Marke B) liefert nur den Text der aktuellen Fassung; Marke A steht nirgends (G-58).

### D. Nicht übernommene Inhalte

- **AK-27 (Zählung nicht übernommener Inhalte) [L].** Eine Prüf-PDF mit 2 Links, 3 Kommentaren (Textanmerkung,
  Freitext, Stempel), 4 Formularfeldern (davon 2 ausgefüllt), 1 Anhang, 2 Ebenen, JavaScript, 5 Lesezeichen und 6 Bildern
  liefert die Zahlen genau so im Bericht (AK-7); keiner dieser Inhalte steht im Text.
- **AK-28 (Rückfrage vor dem Speichern) [L].** Ist die Zahl der Kommentare und Anmerkungen, der ausgefüllten Formularfelder,
  der Anhänge oder der Seiten mit seitenfüllendem Bild größer als 0, fragt das Programm vor dem Speichern: „Aus dieser
  PDF-Datei wird nur der Seitentext übernommen. Nicht übernommen: …“ mit diesen Zahlen und „Fortfahren?“, Vorgabe
  „Abbrechen“ (Esc ebenso); bei „Abbrechen“ wird nichts geschrieben. Sind alle diese Zahlen 0 (auch bei Links, Lesezeichen,
  Metadaten, Ebenen, JavaScript), gibt es diese Rückfrage nicht.
- **AK-29 (Lecktest über alle Stellen) [L].** Das ist das zentrale Sicherheitskriterium. Für jede der folgenden Stellen
  baut ein Test eine Marke ein (und prüft zuerst, dass sie dort in der Eingabe steht); das Ergebnis ist in jedem Fall
  entweder „Datei abgelehnt“ oder „die Marke steht nirgends roh in der Ausgabe“ (Suche in den rohen Bytes, UTF-8 und
  UTF-16, und im Text; zusätzlich nicht in Bericht, Statuszeile, Fenstertitel, Meldungen und Dialogtexten). Stellen: Seitentext
  (sichtbar; Kopfzeile; Fußzeile; Tabellenzelle; Text in einem Kasten), Dokumentinfo (Autor, Titel, Thema, Schlagwörter, Ersteller,
  Erzeuger), XMP-Metadaten, Lesezeichentitel, Link-Ziel, Text und Autor eines Kommentars, Text einer Freitext-Anmerkung,
  Name und Wert eines Formularfelds, Name und Inhalt eines Anhangs, Text eines JavaScripts, Name einer Schrift, Seitenbezeichnung,
  benanntes Ziel, Alt-Text im Strukturbaum, Name einer Ebene, Text in einer älteren Fassung, Text in einem Bild (Dateiname
  und Metadaten des Bildes), Beschriftung einer Signatur, Name des Erzeugerprogramms. Mindestens 30 Stellen
  insgesamt. Wo die Marke Seitentext ist, wird sie als Fund ersetzt und steht in der Ausgabe als Platzhalter.
- **AK-30 (Aktionen und Verweise werden nie ausgeführt) [L].** Eine Prüf-PDF mit Aktionen beim Öffnen, JavaScript, Starten
  eines Programms, Absenden eines Formulars, Verweis auf eine andere Datei, Verweis auf eine Webadresse und einem
  Strom, der auf eine **externe Datei** im Testordner zeigt (mit Marke darin), ergibt eine normale Ausgabe oder eine
  Ablehnung; es startet kein Prozess, es entsteht keine Netzverbindung, die externe Datei wird nicht gelesen (ihre Marke steht
  nirgends), und die Quelle ist byte-gleich. Die Wächter gegen Netz- und Prozess-APIen bleiben unverändert grün
  (AK-47).
- **AK-31 (Anhänge) [L].** Ein eingebetteter Anhang (auch eine PDF in der PDF, auch mit Kennwort) wird nicht geöffnet und nicht
  gelesen; seine Marke steht nirgends; der Bericht nennt die Zahl; AK-28 gilt.

### E. Grenzen und böswillig gebaute Dateien

- **AK-32 (Grenzen) [L].** Jede Grenze aus D-6 hat zwei Tests: genau an der Grenze wird die Datei verarbeitet, bei Grenze plus
  eins abgelehnt (M-4: 10 MiB; M-10: 201 Seiten, Strom 16 MiB + 1, alle Ströme 32 MiB + 1; M-5: 1.000.001 Zeichen; M-21:
  Zeit, siehe AK-35). Eine Datei über 10 MiB wird abgelehnt, **bevor** sie gelesen wird.
- **AK-33 (Dekompressionsbombe) [L].** Ein Inhaltsstrom, der klein ist und entpackt viel größer (mehr als 16 MiB; auch mit
  einer im Kopf als klein angegebenen Länge; mehrere Filter hintereinander; viele Ströme, die zusammen 32 MiB überschreiten)
  wird mit M-10 abgelehnt. Es wird nie mehr als Grenze plus ein Byte entpackt (Zähler am Entpacken), und der Abbruch geschieht
  in höchstens 10 Sekunden.
- **AK-34 (böswillig gebaute Dateien) [L].** Je eine Datei mit: Schleife im Seitenbaum; Objekt, das auf sich selbst verweist;
  Verschachtelung mit 10.000 Ebenen; Seitenzahl-Angabe 2.147.483.647; Verweistabelle mit einer Million Einträgen; Strom mit
  falscher oder negativer Längenangabe; zyklische Verweise zwischen Schriften und Mustern; Seite mit sehr großer Seitengröße.
  Jede endet in höchstens 30 Sekunden mit M-7, M-10 oder M-21; es gibt keinen Absturz, kein Hängen, keinen ungefangenen
  `OutOfMemoryError`, das Programm bleibt bedienbar, der Zustand ist unverändert, und die Meldung enthält nur den festen Text.
- **AK-35 (Zeitgrenze) [L].** Die Zeitgrenze 60 Sekunden ist eine benannte Konstante (Test: Wert). Der Abbruchweg wird mit einer
  im Test verkürzten Grenze und einem absichtlich verlangsamten Lesevorgang geprüft: M-21, kein Zustand, keine
  halbe Ausgabe, das Programm bleibt bedienbar. Es gibt keine Abbruchtaste (G-63).
- **AK-36 (Bilder werden nicht entpackt) [L].** Eine Prüf-PDF mit einem Bild, das Maße von 100.000 mal 100.000 Pixeln angibt
  (oder dessen Strom eine Bombe ist), wird in höchstens 5 Sekunden geladen, ohne dass das Bild entpackt oder decodiert
  wird (Test: Zähler am Entpacken zählt keine Bildbytes), und zählt nur im Bericht.
- **AK-37 (Meldungen ohne Inhalt) [L].** Für jeden Ablehnungsgrund prüft ein Test mit Marken in Dateiname, Ordnername,
  Metadaten, Schriftnamen und Seitentext, dass die Meldung keine dieser Marken, keinen Pfad, keinen Ausnahmetext, keinen Text der
  Bibliothek und keine Objektnummer enthält.

### F. Speichern

- **AK-38 (Ausgabe) [L].** Die Ausgabe ist eine `.txt`-Datei in UTF-8 ohne Kennung mit `\n` als Zeilenende. Ihr Text ist
  **genau der Text aus Bereich 3** (zeichengleich). Ein vom Produkt unabhängiger Test liest die Bytes streng als UTF-8 und
  vergleicht (wie Stufe 1 AK-57). Die Ausgabe enthält keinen anderen Text als den geprüften.
- **AK-39 (Endung und Namen) [L].** Die Endung des Ziels ist `.txt`; fehlt sie, wird sie angehängt; jede andere Endung, auch
  `.pdf`, ergibt M-16. Stufe 1 AK-50 (Doppelpunkt, Gerätenamen, Punkt oder Leerzeichen am Ende, Steuerzeichen, `<>"|?*`,
  leerer Name) gilt unverändert.
- **AK-40 (Vorschlag) [L].** Der vorgeschlagene Name ist `pseudonymisiert.txt` und enthält nichts vom Namen der Quelle (Test
  mit einer Marke im Quellnamen).
- **AK-41 (Voraussetzungen und Schreiben) [L].** Stufe 1 AK-48 (Original unverändert), AK-49 (nur nach gültigem Scan; Rückfrage
  ohne angewählten Fund), AK-52 bis AK-55 (Ziel gleich Quelle, Ersetzen nur nach Rückfrage und atomar, neu anlegen, Schreibfehler)
  und AK-59 (Statuszeile „Datei gespeichert (n Stellen ersetzt). Die Originaldatei ist unverändert.“) gelten unverändert; je ein Test
  mit einer PDF-Quelle.

### G. Rückübersetzung

- **AK-42 (Roundtrip) [L].** PDF laden, scannen (alle Funde angewählt), als `.txt` speichern, diese `.txt` mit „Datei
  zurückübersetzen…“ lesen und speichern: Das Ergebnis ist **byte-gleich** zum Text der Datei vor dem Ersetzen (UTF-8 ohne Kennung,
  `\n`). Der Test läuft für das Referenz-Ticket (AK-62) und für 100 zufällige synthetische PDFs (fester Seed).
- **AK-43 (PDF ist keine Quelle der Rückübersetzung) [L].** Wird eine `.pdf` als Quelle der Rückübersetzung gewählt, ergibt
  das M-22; nichts wird geladen, der Zustand bleibt.
- **AK-44 (ohne Zuordnung, Klartext-Hinweis) [L].** Nach „Beenden“, nach einem neuen Scan (nach Rückfrage) und nach
  „Zurücksetzen“ kann die pseudonymisierte Textdatei nicht mehr zurückübersetzt werden (G-6 gilt unverändert). Der feste
  Hinweis vor dem Speichern einer zurückübersetzten Datei (Stufe 1 AK-63) ist unverändert.

### H. Sicherheit

- **AK-45 (nur PDFBox) [L].** Die einzige neue Laufzeitabhängigkeit ist Apache PDFBox mit ihren zwingenden Abhängigkeiten;
  die Positivliste (Enforcer) ist **genau um diese Einträge** erweitert und um nichts sonst; kein neues Build-Plugin; keine
  optionale Abhängigkeit (Entschlüsselung, Bildformate); `mvn clean verify` ist grün. Namen, Versionen und Lizenzen stehen im
  Bericht.
- **AK-46 (Version und Schwachstellen) [L].** Der Bericht nennt die gewählte Version und die zum Prüfzeitpunkt bekannten
  Sicherheitslücken dieser Version samt Behandlung (security prüft). Eine Version mit bekannter, nicht behandelter Lücke
  zu Speicher, Endlosschleife oder externen Ressourcen ist nicht zulässig.
- **AK-47 (Wächter) [L].** Klassen der Bibliothek werden nur im Paket `de.skillshield.io.pdf` benutzt (Test über die
  Importe aller fünf Module); die Bibliothek erhält nur Bytes, nie einen Dateipfad (kein Laden über Pfad oder Datei); die
  bestehenden Wächter (`LeseStellenTest`, `QuelltextWaechterTest`, `SpurenfreiheitIT`, `ArchitekturRegelnTest`, die Wächter gegen
  Netzwerk und Prozessstart) sind **nicht gelockert**; jede Erweiterung steht einzeln mit Begründung im Bericht. Es gibt weiter genau
  eine Lese- und eine Schreibstelle für Anwenderdateien.
- **AK-48 (Spuren) [L].** Nach Laden, Scan, Speichern, Abbruch und Fehler mit PDF-Dateien (auch solchen mit nicht eingebetteten
  Schriften, die eine Bibliothek sonst zum Anlegen eines Schriftenspeichers veranlassen kann) enthalten Quellordner, Zielordner,
  Temp-Ordner und der Benutzerordner (`user.home`) der zweiten JVM nichts Neues außer der Zieldatei (wie `SpurenfreiheitIT`).
- **AK-49 (keine Protokollausgabe der Bibliothek) [L].** Bei einem vollständigen Durchlauf über alle Prüf-PDFs und alle
  Fehlerfälle mit umgeleiteten Standardströmen und einem Handler am Protokollsystem (alle Wege, über die die Bibliothek
  schreiben kann) kommt **keine Ausgabe der Bibliothek** an; insbesondere keine Marke aus Schriftnamen, Metadaten oder Text.
- **AK-50 (ohne Bildschirm) [L].** Laden und Lesen laufen mit `java.awt.headless=true` im Maven-Lauf; es öffnet sich kein
  Fenster, es wird keine Systemschrift benötigt.
- **AK-51 (Meldungen vollständig) [L].** Es gibt die Meldungen M-1 bis M-22 (M-14 und M-15 nur für Office); jede neue (M-19 bis
  M-22) und jede für PDF neu belegte (M-1, M-3, M-4, M-5, M-7, M-8, M-10, M-13, M-16) ist durch einen Test belegt (Ablehnung
  ausgelöst, Stichwort in der Meldung).
- **AK-52 (kein Klartext in Strömen und Textdarstellungen) [L].** Ein vollständiger Durchlauf über alle Prüf-PDFs mit
  umgeleiteten Standardströmen erzeugt keine Marke dort. `toString()` der neuen Zustandsobjekte enthält weder Inhalte noch
  Pfade noch Namen (wie Stufe 1 AK-69).

### I. Oberfläche

- **AK-53 (Auswahldialog) [U].** Der Öffnen-Dialog zeigt `.pdf` zusätzlich in der Liste der Dateitypen; der Speichern-Dialog bei einer
  PDF-Quelle bietet `.txt` mit dem Namen `pseudonymisiert.txt`; „Abbrechen“ und Esc ändern nichts.
- **AK-54 (Hinweistext) [L].** Der dauerhafte Hinweistext (Stufe 1 AK-74) enthält zusätzlich die Aussagen: PDF wird nur als Text
  gelesen und als Textdatei gespeichert; gescannte Seiten und Text in Bildern werden nicht geprüft. Die Stichworte stehen im
  Test; der Text ist bei 900 Pixeln Fensterbreite nicht abgeschnitten ([U] für die Darstellung; Breitenmessung ohne Bildschirm
  wie in Stufe 1).
- **AK-55 (Statuszeile) [L].** Die Statuszeile zeigt nach dem Laden „Datei geladen: PDF-Dokument, 12 Seiten“ (Zahl je nach
  Datei), ohne Namen und Pfad; nach dem Speichern die Meldung aus Stufe 1 AK-59.
- **AK-56 (Fenster friert nicht ein) [U].** Laden und Lesen laufen im Hintergrund; die Statusleiste zeigt „Datei wird gelesen“; das
  Fenster zeichnet sich neu.
- **AK-57 (Bedienelemente unverändert) [L].** Es gibt keine neue Funktion in der Oberfläche; Beschriftungen, Alt-Kürzel
  (S, A, M, K, R, T, Z, E und die der Dateifunktionen), Tastenkürzel und Tabulatorreihenfolge sind unverändert (der Test auf
  Kollisionsfreiheit läuft ohne Bildschirm).

### J. Bestehendes bleibt, Fehlalarme, Referenz-Ticket

- **AK-58 (Bestehendes unverändert, alt gegen neu) [L].** Der Quelltext der Erkenner, `ConflictResolver`, `Pseudonymizer`,
  `Reidentifier`, `Finding`, die Platzhaltersyntax und die Konfidenzwerte sind unverändert (`KernQuellenSiegelTest` und die
  weiteren eingefrorenen Vergleiche grün ohne Nachtrag). Für das Referenz-Ticket in drei Fassungen (ohne Profil, mit
  Beispielprofil, mit gemerktem `ArvisPro`) und alle vorhandenen Positiv- und Negativkorpora sind Fundlisten und Fundzahlen **gleich**
  denen vor dem Feature (Bericht nennt je Korpus Zahl vorher und nachher; keine Abweichung zulässig). Für Text, Markdown, Log, CSV, Word
  und Excel sind die gespeicherten Ausgaben der Stufe-1-Prüfdateien **byte-gleich** zu denen vor dem Feature (Prüfsummen, eingefroren
  vor dem ersten Produktcode) und alle Stufe-1-Meldungen M-1 bis M-18 sind außer der Endungsliste in M-1 wortgleich.
- **AK-59 (Fundgleichheit PDF gegen eingefügten Text) [L].** Für das Referenz-Ticket und alle vorhandenen Positiv- und
  Negativkorpora, **je Satz auf einer eigenen Zeile** einer Prüf-PDF (Seitenbreite und Schriftgröße so gewählt, dass kein Umbruch
  entsteht), sind die Funde je Satz (Typ, Fundtext, Konfidenz, Quelle, Lage relativ zum Satzanfang) **identisch** mit denen des
  eingefügten Satzes. Das schließt Fehlalarme ein: Wo ein Satz beim Einfügen 0 Funde liefert, liefert er es auch aus der PDF.
- **AK-60 (Fehlalarm-Messung am PDF-Korpus) [L].** An einem synthetischen Korpus von mindestens 30 Prüf-PDFs (zusammen mindestens
  100 Seiten: Ticket-Exporte, Betriebsdokumentation, Tabellen, Kopf- und Fußzeilen „Seite 3 von 12“, Datumsangaben,
  Versionsnummern, Ticket- und Change-Nummern, Fachbegriffe, Ligaturen, Umlaute, geschützte Leerzeichen, mehrere Schriften), die
  **keinen** schützenswerten Wert enthalten, gibt es 0 Funde und 0 Ablehnungen. Der Bericht nennt Zahl der Dateien, Seiten und
  Zeichen. Ein Fehlalarm in diesem Korpus ist ein Fehler dieses Features, wenn er beim Einfügen desselben Textes nicht auftritt
  (AK-59); tritt er auch beim Einfügen auf, gehört er zum Erkenner und wird dort behandelt, nicht hier.
- **AK-61 (Muss stehen bleiben) [L].** Die Liste der Übersicht (Abschnitt 6: `Ticket #48213`, `Version 4.2`, `CHG0012345`, `Export`,
  `Abrechnungsexport`, `Dienst neu gestartet`, `Berechtigungsfehler`, `jdbc:oracle:thin:@`, `:1521` und die übrigen) steht in
  der Ausgabe der Prüf-PDF mit dem Referenz-Ticket (beide Fassungen aus AK-62) unverändert da.
- **AK-62 (Abnahme am Referenz-Ticket) [L].** Das Referenz-Ticket (Testfassung der Übersicht, Abschnitt 7) liegt als Prüf-PDF in
  zwei Fassungen vor: **Fließtext** (eine Zeile je Zeile des Tickets) und **Tabelle** (Beschriftung und Wert in einer Zeile,
  wo das Ticket das so zeigt). Für jede Fassung, ohne Profil und mit Beispielprofil, gilt: Alles, was der Scan beim **eingefügten** Ticket
  ersetzt, steht in der Ausgabe nicht mehr (Pflichtliste wie Stufe 1 AK-80, auch von Hand markierte Werte); alles, was beim
  eingefügten Ticket stehen bleibt, bleibt stehen. Die Rückübersetzung der Ausgabe ergibt den Text der Datei zeichengleich
  (AK-42).
- **AK-63 (Referenz-Ticket mit Umbruch) [L].** Eine dritte Fassung des Referenz-Tickets bricht die Zeilen nach 60 Zeichen
  um (auch mitten in einem Pfad, einer E-Mail-Adresse und nach einem Bindestrich). Der Test hält fest, welche Funde dadurch
  verloren gehen (Zahl und Typen, G-55), und prüft, dass der Bericht die Zahl der Zeilen mit Bindestrich am Ende nennt.
  Kein Anspruch auf Erkennung; der Test belegt die Grenze.
- **AK-64 (Laufzeit) [L].** Laden, Lesen und Bereinigen einer Prüf-PDF mit 200 Seiten und 1.000.000 Zeichen dauert höchstens das
  **Zehnfache** des Scans desselben eingefügten Textes (Verhältnis auf demselben Rechner, nicht absolute Sekunden; ein absichtlich
  verlangsamter Leser lässt die Prüfung scheitern); die absoluten Zeiten stehen im Bericht. Der architect misst den Faktor vor dem
  ersten Produktcode und darf ihn mit Messung ändern (Freigabe-Stopp), die Obergrenze 60 Sekunden (D-6) bleibt.
- **AK-65 (Prüfdateien) [L] [Betrachter].** Alle Prüf-PDFs sind synthetisch (Testdaten-Wächter grün; keine Metadaten
  eines Entwicklers). Mindestens 15 sind aus Bytes ohne PDFBox gebaut. [L]: Die Dateien sind für einen unabhängigen
  Lesetest wohlgeformt. [Betrachter]: Eine Stichprobe von 5 gültigen Prüf-PDFs öffnet in einem echten PDF-Betrachter ohne
  Fehlermeldung (ohne Betrachter: „nicht geprüft“).

### K. Dokumentation und Bestand

- **AK-66 (Anleitung) [L].** `docs/betrieb/dateien-anleitung.md` bekommt einen Abschnitt zu PDF (keine neue Datei; einfache
  Sprache, keine Fachwörter der Verbotsliste): Ablauf in den fünf Schritten; **die Ausgabe ist eine Textdatei, nie eine PDF**;
  was gelesen und was nicht übernommen wird (Tabelle D-3 in einfachen Worten, mit Zahlen im Bericht und der Rückfrage); was
  abgelehnt wird mit dem Weg (Kennwortschutz entfernen, gescannte Seiten: Texterkennung folgt später, Datei beschädigt: neu
  erzeugen oder drucken als PDF); dass ein Wert über ein Zeilenende nicht erkannt wird und von Hand markiert werden muss; dass
  Text in Bildern nicht geprüft wird; dass das Original ältere Fassungen enthalten kann und nicht weitergegeben wird; die Grenzen
  G-52 bis G-70. Jedes Beispiel wird von einem Test belegt (wie Stufe 1 AK-82). Die Anleitung wird weiter als
  `Anleitung-Dateien.txt` ausgeliefert, byte-gleich zur Quelle.
- **AK-67 (Erste Schritte, Paket) [L].** `docs/betrieb/erste-schritte.md` bleibt bei höchstens 900 Wörtern; Punkt 7 nennt PDF
  als „nur Text, siehe Anleitung“ und Screenshots weiter als nicht unterstützt, mit **nicht mehr Wörtern als bisher**. Der
  Auslieferungsordner enthält weiter genau zehn Dateien (keine neue Datei); die Positivliste und der Test des Pakets
  bleiben unverändert, **ausgenommen** die Bibliothek im Programm (AK-45).
- **AK-68 (README) [L].** `README.md` nennt PDF als unterstütztes Format (nur Text, Ausgabe `.txt`), die Bibliothek PDFBox
  als einzige Fremdbibliothek der Dateien und die Grenzen; die Zeilen 30, 173 und 187 sind nicht mehr widersprüchlich
  (`DokumenteWiderspruchsfreiTest` grün).
- **AK-69 (Grenzen und Javadoc) [L].** Zu jeder bekannten Grenze G-52 bis G-70 gibt es einen Test `bekannteGrenze…`;
  `DateiGrenzenVollstaendigTest` ist auf G-52 bis G-70 erweitert (Abgleich mit Anforderung, Architektur, Anleitung und README);
  das Javadoc der neuen Klassen nennt die Entscheidungen D-n dieses Features und die Grenzen G-n.
- **AK-70 (Bestandstests) [L].** Alle bisherigen Tests laufen unverändert grün (Ausgangswert ist der Stand des letzten
  Laufs einschließlich der bekannten Ausnahme `LaufzeitUnterLastTest`). Geändert werden dürfen nur Tests, die `.pdf` als „abgelehnt“
  oder „nicht unterstützt“ festhielten (Stufe 1 AK-1-Test, `ErsteSchritteTest` Punkt 7, `DokumenteWiderspruchsfreiTest`,
  `DateiAnleitungTest`, `DateiGrenzenVollstaendigTest` für G-14), die Enforcer-Positivliste (AK-45) und die Wächter nach AK-47;
  jede Änderung steht einzeln mit Begründung im Bericht, kein Test wird nur gelockert, um grün zu werden. Läuft ein Test ohne
  Bildschirm oder ohne PDF-Betrachter nicht, steht er als „übersprungen“ im Bericht, nie als bestanden.

## Meldungen

Neu und geändert; die übrigen aus Stufe 1 bleiben wortgleich. Wortlaut ist Sache des engineers; die Stichworte stehen im Test
(AK-51). Jede Meldung nennt den Grund und, wo es einen gibt, den Weg; nie Dateiname, Ordner, Inhalt, Metadaten, Schriftname,
Objektnummer oder Text der Bibliothek.

| Nr | Grund | Stichworte | Status |
|---|---|---|---|
| M-1 | Format nicht unterstützt | „Format“, die erlaubten Endungen (jetzt mit `.pdf`) | geändert (Endungsliste) |
| M-3 | PDF ohne Seiten oder nur leere Seiten | „kein Text“ | gilt auch für PDF |
| M-4 | PDF über 10 MiB | „zu groß“, „10“ | gilt auch für PDF |
| M-5 | Text über 1.000.000 Zeichen | „zu lang“, 1.000.000 | gilt auch für PDF |
| M-7 | kein gültiges PDF (Kopf, abgeschnitten, beschädigt, nur durch Reparatur lesbar) | „gültig“ | gilt auch für PDF |
| M-8 | verschlüsselt oder kennwortgeschützt | „Passwort“, „verschlüsselt“ | gilt auch für PDF |
| M-10 | zu viele Seiten oder zu große Ströme | „zu viele Seiten“ beziehungsweise „zu groß“, 200 | gilt auch für PDF |
| M-13 | Teilart „Formulare (XFA)“ | „nicht geprüft“, „Formulare“ | gilt auch für PDF |
| M-16 | Ziel nicht zulässig (auch: Endung nicht `.txt`) | „Ziel“, „.txt“ | gilt auch für PDF |
| **M-19** | **Seiten ohne Text (gescannt oder nur Bild); Zahl der Seiten; Texterkennung folgt später** | „ohne Text“, „gescannt“, Zahl | **neu** |
| **M-20** | **Text nicht lesbar (Schrift ohne Zuordnung, mehr als 10 % einer Seite); Zahl der Seiten** | „nicht lesbar“, Zahl | **neu** |
| **M-21** | **Bearbeitung zu aufwendig (Zeit oder Speicher überschritten)** | „zu aufwendig“ | **neu** |
| **M-22** | **PDF kann nicht zurückübersetzt werden; die pseudonymisierte Textdatei wählen** | „Textdatei“, „zurück“ | **neu** |

Nicht belegt für PDF: M-2 (gilt unverändert), M-6 (gilt nur für die Prüfung der Textformate), M-9, M-11, M-12 (ZIP und XML), M-14 und
M-15 (Restsuche und Einheiten; es gibt sie bei PDF nicht, D-2), M-17 und M-18 (gelten unverändert; M-18 tritt bei UTF-8 nicht auf).

## Bekannte Grenzen (Absicht, je als Test `bekannteGrenze…` festgehalten)

Nummern setzen die von Stufe 1 fort (G-1 bis G-51).

- **G-52 Nur Text, nie wieder PDF.** Layout, Schriften, Bilder und Tabellenform gehen verloren. Die Rückübersetzung liefert eine
  Textdatei, keine PDF.
- **G-53 Kein OCR.** Gescannte und nur aus Bildern bestehende Seiten werden abgelehnt (M-19). Eine Seite mit einer kurzen
  Textebene (zum Beispiel nur eine Seitenzahl über einem Scan) zählt als Seite mit Text; ihr Bildinhalt fehlt in der Ausgabe
  (Rückfrage nach D-11 nur bei seitenfüllendem Bild). Die Texterkennung folgt mit Stufe 3.
- **G-54 Text in Bildern wird weder geprüft noch ausgegeben** (Bildschirmfotos, Logos, Schaubilder in der PDF). Der Bericht
  nennt die Zahl der Bilder.
- **G-55 Zeilenumbruch und Silbentrennung.** Ein Wert (Pfad, E-Mail-Adresse, Servername, Konto), der im PDF über ein
  Zeilenende reicht, wird nicht erkannt; das Programm löst keine Trennung auf (D-5). Der Bericht nennt die Zahl der Zeilen mit
  Bindestrich am Ende; Gegenmittel: von Hand markieren.
- **G-56 Leserichtung.** Mehrspaltiger Satz, mehrzeilige Tabellenzellen, gedrehter Text und Text auf gedrehten Seiten können in
  einer anderen Reihenfolge ausgegeben werden; ein Kontextwort kann dann von seinem Wert getrennt sein. Zugesichert sind nur die
  Seitenreihenfolge und die Zeilen einspaltiger Seiten (AK-8, AK-10).
- **G-57 Nicht übernommen:** Formularfeldwerte, Kommentare und Anmerkungen, Link-Ziele, Anhänge, Metadaten, Lesezeichen,
  Seitenbezeichnungen, Alt-Texte, Namen von Ebenen und Schriften. Sie fehlen in der Ausgabe, auch wenn sie für das Verständnis
  wichtig wären (zum Beispiel ein ausgefülltes Formular). Das Programm nennt sie im Bericht und fragt bei Inhalt vor dem Speichern.
- **G-58 Ältere Fassungen.** Gelesen wird nur die aktuelle Fassung. Das Original enthält ältere Fassungen (zum Beispiel
  gelöschten Text) unverändert weiter; es darf deshalb nicht weitergegeben werden. Die Ausgabe enthält sie nicht.
- **G-59 Strenges Lesen.** Beschädigte Dateien und solche, die nur durch Reparatur lesbar wären (häufig bei Dateien älterer
  Werkzeuge), werden abgelehnt (M-7). Weg: die Datei am Ursprung neu erzeugen („Als PDF speichern“ oder „Drucken als PDF“).
- **G-60 Text als Zeichnung.** Text, der als Kurven oder Bild gezeichnet ist, wird nicht als Text gelesen. Eine Seite, die nur
  daraus besteht, wird abgelehnt (M-19); steht er auf einer Seite mit anderem Text, fehlt er in der Ausgabe.
- **G-61 Schriften ohne Zuordnung.** Bis zu 10 % unlesbarer Zeichen je Seite werden entfernt und gezählt; der Text ist dann
  lückenhaft, und ein Wert mit solchen Zeichen wird nicht erkannt.
- **G-62 Gesperrter Satz.** Text mit Abstand zwischen den Buchstaben (`S R V`) kann als einzelne Zeichen mit Leerzeichen
  ausgegeben werden; Werte darin werden nicht erkannt.
- **G-63 Keine Abbruchtaste.** Das Lesen hat keine Abbruchfunktion; die Grenzen aus D-6 (höchstens 60 Sekunden) begrenzen die
  Dauer (wie G-15).
- **G-64 Bereinigung verändert den Text** in den Punkten von D-4; die Rückübersetzung stellt aufgelöste Ligaturen, geschützte
  Leerzeichen und entfernte Zeichen nicht wieder her.
- **G-65 Schwelle „seitenfüllend“.** Die Hälfte der Seitenfläche ist eine Festlegung; ein Scan, der weniger als die Hälfte
  deckt und eine kurze Textebene hat, löst die Rückfrage nicht aus.
- **G-66 Leere Seite im Zweifel nicht leer.** Eine Seite mit einem unsichtbaren Rahmen oder einer unsichtbaren Linie ohne Text wird
  abgelehnt (Fehlalarm der Ablehnung; sicher).
- **G-67 Signaturen** werden weder geprüft noch ausgegeben; die Ausgabe ist keine signierte Datei.
- **G-68 Portfolio und Sammlungen.** Von einer PDF-Sammlung wird nur der Text des Deckblatts gelesen; die Anhänge werden
  nicht geöffnet (Rückfrage nach AK-28).
- **G-69 Größen.** Dateien über 10 MiB oder 200 Seiten werden abgelehnt (M-4, M-10); längere Handbücher muss der Anwender
  vorher teilen.
- **G-70 Schreibweisen im Text.** Die Erkennung nutzt den gelesenen Text, nicht die Optik: Zeichen, die nur ähnlich
  aussehen (zum Beispiel ein anderes Bindestrich- oder Anführungszeichen) und Text mit eigener Zeichenzuordnung in der Schrift,
  können vom Aussehen abweichen.

### Nachtrag vom 15.12.2026 (T-7): G-71 bis G-98

Während der Umsetzung (T-2 bis T-5) kamen die folgenden Grenzen dazu; sie stehen mit allen Einzelheiten in
`architektur.md`, Kap. 16 (Begründungen: Kap. 21, N-2 bis N-47). Je Grenze gibt es einen Test `bekannteGrenze…`
(`DateiGrenzenVollstaendigTest` ordnet sie zu). Der Richtung nach gilt überall: im Zweifel ablehnen, mit dem Weg
„Datei neu erzeugen“.

- **G-71 Nur `FlateDecode` für Inhalte.** Andere Kompressionsarten außerhalb von Bildern und Anhängen lehnen die Datei ab (M-7).
- **G-72 Strenger Aufbau.** Bytes vor dem Kopf oder nach dem Ende, unbekannte Wörter zwischen Objekten, Tiefe über 100,
  über 100.000 Objekte, falsche Querverweise und Längen, Formulare tiefer als 20 lehnen ab (M-7, M-10).
- **G-73 Externe Stromdaten.** Ein Strom mit Daten in einer externen Datei lehnt die Datei ab (M-13).
- **G-74 Text mit PDF-Kopf.** Beginnt der gelesene Text mit `%PDF-`, lässt sich die Textdatei nicht wieder laden (M-6).
- **G-75 Hängende Bibliothek.** Nach 60 Sekunden (plus 2 s) M-21; der Faden läuft weiter, weitere PDFs werden bis dahin
  mit M-21 abgelehnt.
- **G-76 Bildflächen.** Die Flächen aller Bilder einer Seite werden aufsummiert; ab der halben Seite gilt sie als Seite
  mit großem Bild (ersetzt die Fassung „ein einzelner Bildaufruf“, N-43).
- **G-77 Private Zeichen.** Zeichen aus dem privaten Bereich von Unicode gelten als unlesbar, werden entfernt und gezählt.
- **G-78 Leere Zeilen** am Anfang und Ende einer Seite entfallen; Seiten ohne Text erscheinen nicht im Text.
- **G-79 Sehr große Seiten.** Seiten über 14.400 Einheiten (200 Zoll) lehnen ab (M-10).
- **G-80 Falsche Seitenzahl.** Stimmt `/Count` nicht oder ist keine Ganzzahl, wird abgelehnt (M-7).
- **G-81 Selbstverweis.** Ein Objekt, das auf sich selbst verweist, lehnt ab, auch an nie gelesener Stelle (M-7).
- **G-82 Kreise.** Ein Kreis über Type3-Schriften und Muster lehnt ab, auch wenn er nie gezeichnet würde (M-7).
- **G-83 Formularaufrufe.** Mehr als 10.000 Formularaufrufe in einem Durchgang lehnen ab (M-10).
- **G-84 Ersatztext.** Trägt Text einen `/ActualText`, steht der Ersatztext in der Datei und wird geprüft; der sichtbare Text fehlt.
- **G-85 Umgeformte Zeichen.** Die Bibliothek formt Präsentationsformen und Richtungszeichen selbst um.
- **G-86 Als Bild beschrifteter Inhalt.** Ein als Bild oder Anhang beschrifteter Strom, der anders benutzt wird, lehnt ab
  (M-7), auch eine ältere Fassung mit ersetztem Bild.
- **G-87 Strenge Schreibweisen.** Namen mit `#`, lange Zahlen, falsche Querverweis-Einträge u. a. lehnen ab (M-7).
- **G-88 Strenger Seitenbaum.** Wörterbuch, `/Kids`, Seitenbox und `/Parent` müssen stimmen (M-7); über 200 Seiten gewinnt M-10.
- **G-89 Strenge Ressourcen.** Knoten ohne `/Type /Pages`, `/Resources` kein Wörterbuch, `/ToUnicode` kein Strom, Type3 mit
  eigenen Ressourcen lehnen ab (M-7).
- **G-90 Glyphengrenze und Mindest-Heap.** Mehr als 2.000.000 Glyphen lehnen ab (M-5); das Programm setzt mindestens 1 GiB
  Arbeitsspeicher für Java voraus.
- **G-91 Type0 ohne ToUnicode** gilt als unlesbar (M-20 über 10 % einer Seite).
- **G-92 Offene Zustände.** Mehr als 1.000 offene Grafikzustände oder markierte Inhalte lehnen ab (M-10).
- **G-93 Operandenfolgen.** Mehr als 10.000 Token zwischen zwei Operatoren lehnen ab (M-10), Verschachtelung über 100 (M-7).
- **G-94 Die Operanden-Zählung ist umgehbar** (vom Nutzer am 14.12.2026 als Grenze angenommen). Eine gezielt gebaute,
  kleine PDF kann beim Lesen viel Arbeitsspeicher belegen und das Programm zum Absturz bringen; dann neu starten. Kein
  Datenleck, nur Verfügbarkeit.
- **G-95 Bilder in Mustern,** Type3-Glyphen und Anmerkungs-Erscheinungen zählen nicht als Bild.
- **G-96 Ein lesbares Zeichen auf einer Bildseite** verhindert M-19; dann bleibt nur die Rückfrage über die Bildfläche.
- **G-97 Die 10-%-Schwelle** unlesbarer Zeichen ist mit lesbaren Füllzeichen verdünnbar (kein Leck).
- **G-98 Feldbaum und Anmerkungen.** Ein Feld, das zweimal im Feldbaum steht, und ein `/Annots`, das kein Feld und nicht
  `null` ist, lehnen ab (M-7).

## Abgrenzung

Nicht Teil dieses Features:

- **OCR, Screenshots und Bilddateien** (Stufe 3, mit Tess4J, genehmigt; eigenes Feature danach). Gescannte PDFs werden hier nur erkannt
  und abgelehnt (M-19).
- **Schwärzen oder Ersetzen in der PDF** und jede Ausgabe als PDF; Ändern, Zusammenführen, Teilen, Entschlüsseln, Reparieren.
- **Übernehmen** von Formularfeldwerten, Kommentaren, Link-Zielen, Anhängen, Metadaten oder Lesezeichen in die Ausgabe (eigene Features,
  falls gewünscht), **Prüfen von Anhängen** (auch PDF in PDF).
- **Wiederherstellen von Layout, Tabellenform oder Leserichtung**, Spaltenerkennung, Auflösen von Silbentrennung.
- **Eingabe eines Kennworts** zum Öffnen geschützter PDFs; Umgehen von Berechtigungsschutz.
- **Mehrere Dateien oder Ordner**, Ziehen und Ablegen (bleibt Grenze G-23), Vorschau der PDF, Bearbeiten im Programm.
- **Lesen älterer Fassungen**, Prüfen von Signaturen, Ausführen von JavaScript oder Aktionen.
- **Speichern der Zuordnung** (auch im Tresor).
- **Neue Erkenner und Änderungen an Erkennern** (auch an `ConflictResolver`, `Pseudonymizer`, `Reidentifier`); jede weitere
  Bibliothek und jedes neue Build-Plugin; Apache POI.
- Änderungen am Verhalten von Text, Markdown, Log, CSV, Word und Excel (AK-58).
- Die Anpassung von `Plan.md` (Aufgabe der Hauptsitzung nach der Freigabe).

## Bezug zu Plan.md

- Kap. 2: offline, keine KI, der Mensch entscheidet (Rückfragen, Abwählen, kein Überschreiben ohne Rückfrage, AK-28), umkehrbar (D-9,
  AK-42), strukturerhaltend (D-4 und D-5: nur die festgelegten Zeichen werden verändert, Zeilen bleiben).
- Kap. 3: Ablauf (Eingabe, Scan, Prüfen, Export, Rückübersetzung). **Abweichung:** Der „Export“ ist bei PDF eine Textdatei, nicht
  eine PDF (D-1).
- Kap. 4: Technologie. PDFBox ist dort vorgesehen und vom Nutzer genehmigt; **nicht** genehmigt sind Apache POI und jede weitere
  Bibliothek (D-12).
- Kap. 5: Architektur (Modul `skillshield-io`; das Unterverzeichnis `pdf` ist vorgesehen).
- Kap. 10: Oberfläche (Statuszeile, Hinweistexte, Tastatur).
- Kap. 11: Sicherheit (kein Netzwerk-Code, kein Klartext in Logs, Schreibstellen unverändert zwei, keine Spuren, AK-47 bis AK-49).
- Kap. 13: Qualitätssicherung (Roundtrip, Negativkorpus, Fehlalarm-Messung, synthetische Testdaten, Zufallsdateien).
- Kap. 14: Roadmap v0.3 „Dateien“ (hier Stufe 2; Bilder und OCR folgen).
- Nachträge vom 24.11.2026 (Schwerpunkt, Fehlalarme, Fremdbibliotheken) und 13.12.2026 (Stufe 1, zweite Schreibstelle, PDFBox als
  Folgefeature).
- `uebersicht-it-infrastruktur.md`: Abschnitt 1 (Leitlinien), 6 (Referenz-Ticket), 7 (Testdaten wächterkonform).

## Umfangsrahmen

Gedacht als **höchstens 7 Tasks** (die Aufteilung bestimmt der architect): (1) Stand einfrieren (Prüfsummen alt), Messung, Prüf-PDF-Bau
ohne Bibliothek, Bibliothek einbinden mit Enforcer, Wächter, Spuren und Protokoll (AK-45 bis AK-50); (2) Lesen von Text mit
Bereinigung, Grenzen und Zeitgrenze, Bericht (AK-5 bis AK-17, AK-32 bis AK-37); (3) Ablehnungen und nicht übernommene Inhalte
(AK-18 bis AK-31); (4) Oberfläche und Speichern als Textdatei, Rückübersetzung (AK-1 bis AK-4, AK-38 bis AK-44, AK-53 bis AK-57);
(5) Gesamtprüfung: Lecktest, Fehlalarm-Korpus, Referenz-Ticket, Roundtrip, Laufzeit (AK-29, AK-42, AK-58 bis AK-65); (6) Anleitung,
README, Erste Schritte (AK-66 bis AK-69); (7) Abschluss und Bericht.

## Offene Fragen

### An den Nutzer (nicht blockierend, Empfehlung steht dabei)

1. **Probelauf mit echten, unkritischen PDFs nach der Fertigstellung?** Das Feature wird nur an erfundenen PDFs getestet; echte PDFs
   (Ticket-Exporte, Wiki-Ausdrucke, Betriebshandbücher) enthalten Eigenheiten, die kein Test zeigt (Reparaturbedarf, Bilder,
   Schriften ohne Zuordnung, Zeilenumbrüche mitten in Pfaden). Empfehlung: **Ja**, mit 3 bis 5 eigenen Dateien ohne schützenswerte
   Inhalte, und die Antwort, **aus welchem Werkzeug** sie stammen (Ticketsystem, Wiki, Word, Drucker). Nur so lässt sich sagen, ob
   Grenzen wie G-55 (Zeilenumbruch) und G-59 (strenges Lesen) im Alltag stören. Ohne Probelauf bleibt AK-65 [Betrachter] und die
   Praxistauglichkeit „nicht geprüft“.
2. **Wie viele eurer PDFs sind gescannt (nur Bild)?** Diese werden hier abgelehnt (M-19) und gehen erst mit Stufe 3 (OCR). Empfehlung:
   nach dem Probelauf zählen und dann die Reihenfolge bestätigen; bis dahin bleibt OCR als nächstes Feature wie genehmigt.
3. **Reicht „Text, ohne Formularfelder und Kommentare“ für eure PDFs?** Entschieden ist: Diese Inhalte werden gezählt und nicht
   übernommen (D-3, G-57). Sind eure PDFs überwiegend ausgefüllte Formulare oder Ausdrucke mit Kommentaren, wäre ein späteres
   Feature „Formularfelder und Kommentare mitlesen“ sinnvoll (sie würden dann wie Text geprüft). Empfehlung: **jetzt nicht**, erst der
   Probelauf zeigt, ob es nötig ist.

Zur Kenntnis (kein Beschluss nötig): Anders als Word und Excel werden PDFs mit Bildern **nicht** abgelehnt, weil die Ausgabe nur
Text enthält und kein Bild in sie gelangt; der Preis ist, dass Text in Bildern fehlt (G-54). Ein Rechner mit einem PDF-Betrachter wird
nur für die Stichprobe AK-65 gebraucht.

### An den architect (technisch, keine Fachfrage an den Nutzer)

- **OF-1 Machbarkeit mit PDFBox je Kriterium (D-12).** Welche der folgenden Eigenschaften liefert die Bibliothek, und was ist die
  Ersatzregel nach D-12, wenn nicht: strenges Lesen ohne Reparatur (AK-25); nur Bytes statt Pfad (AK-47); Zählen von Bildern ohne
  Entpacken (AK-36); Erkennen einer „leeren Seite“ und einer „Seite mit Bild oder Zeichnung ohne Text“ (AK-19 bis AK-21); Fläche
  eines Bildes auf der Seite (AK-23); Text aus unsichtbaren, weißen, verdeckten Stellen und aus ausgeschalteten Ebenen (AK-12);
  Zählen von Kommentaren, Formularfeldern, Anhängen, Ebenen, Lesezeichen (AK-27); Erkennen von Verschlüsselung jeder Art ohne
  Entschlüsselungsteil (AK-18); Erkennen von XFA (AK-24).
- **OF-2 Spuren und Protokoll (D-8, AK-48, AK-49).** Legt die Bibliothek bei Schriften ohne Einbettung einen Schriftenspeicher an
  (Benutzerordner, Temp-Ordner)? Wie wird das verhindert, ohne eine weitere Bibliothek? Über welche Wege schreibt sie in ein
  Protokoll (Standardströme, Protokollsystem), und wie wird das lückenlos abgeschaltet?
- **OF-3 Zeit und Speicher (D-6, AK-33 bis AK-36).** Wie werden Zeitgrenze, Zähler am Entpacken und Speicherschutz erzwungen, wenn die
  Bibliothek selbst keine Grenzen kennt? Muss das Lesen in einem getrennten Arbeitsfaden mit Abbruch laufen? Wie werden Grenzen für
  Objekte, Verschachtelung und Seitenbaum gesetzt?
- **OF-4 Bytes statt Pfad und Wächter (AK-47).** Wie bleibt die Lesestelle die einzige Leserin, und wie prüft der Wächter,
  dass nur ein Byte-Lader der Bibliothek benutzt wird?
- **OF-5 Bereinigung und Zeilenbildung (D-4, D-5).** Wie liefert die Bibliothek Zeilen und Leerzeichen (Zeilenhöhe, Wortabstand,
  Tabellenspalten)? Stimmt AK-10 (Beschriftung und Wert in einer Zeile) mit ihren Standardeinstellungen? Gibt es eine Einstellung,
  die Überlappendes unterdrückt und damit Text auslässt (Wirkung auf AK-12)?
- **OF-6 Zahlen aus D-6.** Tragen 10 MiB, 200 Seiten, 60 Sekunden und der Faktor 10 (AK-64) für typische Ticket-Exporte und Handbücher?
  Messung an synthetischen PDFs in realistischer Größe.
- **OF-7 Version und Abhängigkeiten (D-12, AK-45, AK-46).** Welche Version, welche zwingenden Abhängigkeiten, welche Lizenzen, welche
  bekannten Lücken? Braucht die Bibliothek eine weitere Bibliothek, die nicht „zwingend“ ist (dann Rückfrage an den Nutzer)?
- **OF-8 Prüf-PDFs ohne Bibliothek (AK-65).** Wie werden mindestens 15 Dateien (unter anderem Schleife im Seitenbaum, Bombe,
  beschädigte Verweistabelle, unsichtbarer Text, Anhang, XFA) aus Bytes gebaut, ohne das Format selbst zu erfinden?

### An security (für die Prüfung vorbereitet)

- **S-1 Parser-Angriffsfläche:** Bombe, Seitenbaum- und Objektschleifen, Verschachtelung, riesige Zählangaben, Strom mit externer Datei,
  Filterketten; Wirkung auf Speicher, Zeit und Meldungstext (kann Text der Bibliothek Inhalt oder Objektnamen enthalten?).
- **S-2 Spuren und Protokoll:** Schriftenspeicher, Temp-Ordner, Auslagerung, Protokollausgabe der Bibliothek; Klartext in Fehlertexten.
- **S-3 Vollständigkeit „was ausgegeben wird, wird geprüft“ (D-3):** Gibt es eine Stelle, an der Text in die Ausgabe gelangt, ohne durch den
  Scanner zu gehen (zum Beispiel Bereinigung, Seitentrenner, Bibliotheksmeldung)? Der Lecktest AK-29 ist die Gegenprobe; die Liste der Stellen ist
  zu prüfen.
- **S-4 Ausführen und Verfolgen:** JavaScript, Aktionen, Starten, Absenden, externe Ströme und Schriften, Verweise auf Webadressen und Netzfreigaben;
  Netzzugriff beim Lesen (zum Beispiel Namensauflösung).
- **S-5 Ältere Fassungen und Reparatur:** Kann bei strengem Lesen Text aus älteren Fassungen oder verwaisten Objekten in die Ausgabe
  gelangen (zum Beispiel über Ersatzstrukturen)?
- **S-6 Speicher:** Der Text der Datei lebt bis zum Verwerfen im Arbeitsspeicher (AK-5); die PDF-Bytes werden nach dem Lesen nicht gehalten.
