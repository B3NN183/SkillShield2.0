# Anforderung: Bedienung aufräumen (`bedienung-aufraeumen`)

Stand: 21.12.2026. Geschrieben vom product-owner. Alle Beispiele sind erfunden. Dieses Feature baut **keinen neuen
Erkenner** und ändert **keine Sicherheitsfunktion**. Es räumt Texte und den Startablauf auf, damit man das Programm
beim ersten Öffnen ohne Anleitung versteht.

Anlass: Der Nutzer hat das Programm am 21.12.2026 zum ersten Mal selbst geöffnet. Beim Start kam sofort der Dialog
„Tresor einrichten“. Das Speichern schlug fehl (in einem Test-Benutzerordner fehlte der Ordner `AppData\Local`). Die
Meldung „Tresor nicht gespeichert (skillshield-tresor.bin).“ stand klein unter den Feldern, das Fenster blieb offen,
und er erkannte die Meldung nicht als Ursache. Vorgabe seitdem: **intuitive Bedienung hat Vorrang; keine weitere
Härtung gegen lokale Angreifer.** Der Schutz gegen versehentliches Durchsickern von Daten bleibt Kernzweck und wird
nicht schwächer.

Grundlagen: `Plan.md` (Kap. 2, 10), `docs/features/uebersicht-it-infrastruktur.md`, die Anforderungen
`tresor-grundlage`, `eigene-begriffe`, `datei-import-stufe1`, `datei-import-pdf`, `datei-import-screenshots`,
`einsatzreife`, `oberflaeche-mvp`, `profil-grundlage`; Texte in `skillshield-ui` (`Texte`), Anleitungen unter
`docs/betrieb/`.

## User Story

Als Mitarbeiterin oder Mitarbeiter der KV, die das Programm zum ersten Mal öffnet, möchte ich sofort in das
Hauptfenster kommen, nur die Hinweise lesen, die zu dem gehören, was ich gerade tue, und bei einer Meldung erfahren,
was sie bedeutet und was ich tun kann, damit ich das Programm ohne Anleitung benutze und trotzdem keinen
wichtigen Hinweis zur Prüfung überlese.

## Begriffe

- **Normalzustand:** Es ist keine Datei geladen (leeres Eingabefeld oder eingefügter Text).
- **Dateimodus:** Eine Datei ist erfolgreich geladen (Anzeige der geladenen Datei ist sichtbar, `datei-import-stufe1`).
- **Dauerhinweise der Bereiche:** `HINWEIS_DATEIEN` (Bereich 1), `HINWEIS_ERKENNUNG` (Bereich 2),
  `HINWEIS_VOR_KOPIEREN` (Bereich 3), `HINWEIS_ZUORDNUNG` (Bereich 4).
- **Kurz** heißt hier: ein Satz, höchstens 140 Zeichen (Vorgabe des product-owner, siehe Offene Frage OF-1).

## Akzeptanzkriterien

### A. Hinweise im Hauptfenster

- **AK-1 (Normalzustand kurz).** Im Normalzustand zeigt jeder der Bereiche 2, 3 und 4 höchstens einen kurzen Satz
  als Dauerhinweis. Bereich 1 zeigt keinen der heutigen Dateihinweise (AK-2).
- **AK-2 (kein Dateihinweis ohne Datei).** Im Normalzustand ist der Hinweis zu Dateien weder sichtbar noch nimmt er
  Platz im Fenster ein. Er ist auch nicht in der Tabulatorreihenfolge.
- **AK-3 (Sicherheitsaussagen im Normalzustand bleiben).** Im Normalzustand sagt (a) Bereich 2: die Erkennung ist
  nicht vollständig und der Text ist zu prüfen; (b) Bereich 3: vor dem Kopieren prüfen, mit den Stichworten „Namen“
  und „Telefon“ (einsatzreife AK-44); (c) Bereich 4: die Rückübersetzung gilt nur, solange das Programm geöffnet ist,
  die Zuordnung wird nicht gespeichert. Die Stichworte stehen im Test. Beispiele und Aufzählungen (z. B. „Herr“,
  „Melder:“, „+49/0049“, „Adressen noch nicht“) dürfen aus den Hinweisen entfallen; sie stehen dann in der Anleitung.
- **AK-4 (Dateihinweis erscheint mit der Datei).** Sobald eine Datei erfolgreich geladen ist (Dateimodus), ist ein
  Hinweis zu Dateien sichtbar, und zwar nur der zum Format der geladenen Datei passende: Text- und Office-Dateien,
  PDF oder Bild (PNG, JPEG). Er verschwindet, sobald der Dateimodus endet. Während des Ladens und nach einer
  Ablehnung oder einem Ladefehler ist er nicht sichtbar (die Meldung zur Ablehnung bleibt wie bisher).
- **AK-5 (Hinweis Text- und Office-Dateien).** Er sagt: Die Datei wird nur als Text geprüft; Bilder, Kommentare,
  Änderungen und Formeln **in Word- und Excel-Dateien** führen zur Ablehnung; Eigenschaften wie der Autor werden
  entfernt; Zahlen in Excel-Zellen und Dateinamen werden nicht geprüft. Er enthält keine Aussage zu PDF und zur
  Texterkennung.
- **AK-6 (Hinweis PDF).** Er sagt: Die PDF-Datei wird nur als Text gelesen und als Textdatei gespeichert; gescannte
  Seiten und Text in Bildern werden nicht geprüft; Dateinamen werden nicht geprüft. Er enthält keine Aussage zu
  Excel, Formeln, Kommentaren und Texterkennung.
- **AK-7 (Hinweis Bild).** Er sagt: Das Bild wird per Texterkennung gelesen und als Textdatei gespeichert; die
  Texterkennung kann Text auslassen oder falsch lesen, der Text ist vor der Weitergabe **mit dem Bild zu
  vergleichen**; Grafiken und Metadaten werden nicht übernommen; Dateinamen werden nicht geprüft. Er enthält keine
  Aussage zu Excel, Formeln, Kommentaren und „Ablehnung“. Der Satz „Die Texterkennung läuft nur auf diesem Rechner“
  darf entfallen (Anleitung).
- **AK-8 (Länge und Darstellung der Dateihinweise).** Jeder Dateihinweis hat höchstens drei Sätze. Bei 900 Pixeln
  Fensterbreite und bei Skalierung 125 % und 150 % ist er nicht abgeschnitten (Messung wie einsatzreife AK-44). Er
  hat einen zugänglichen Namen. Tabulatorreihenfolge und Alt-Kürzel aller Bedienelemente bleiben unverändert.
- **AK-9 (Missverständlicher Satz).** Kein sichtbarer Text der Oberfläche enthält mehr den Satz „Bilder,
  Kommentare, Änderungen und Formeln führen zur Ablehnung“ ohne die Angabe, dass Word- und Excel-Dateien gemeint
  sind. Ein Satz über Bilder als PNG oder JPEG und ein Satz über Ablehnung stehen in keinem Hinweis gemeinsam.

### B. Start und Tresor

- **AK-10 (kein Dialog ohne Tresordatei).** Existiert beim Start keine Tresordatei, öffnet sich kein Tresor-Dialog;
  das Hauptfenster erscheint direkt und ist sofort bedienbar. Die Statuszeile zeigt den Zustand „kein Tresor
  eingerichtet“ (Wortlaut siehe AK-20).
- **AK-11 (beim Start wird nichts geschrieben).** Beim Start ohne Tresordatei wird keine Datei und kein Ordner
  angelegt. Der Scan ist frei, und die Fundliste jedes Textes ist gleich der des Stands vor diesem Feature (Typ,
  Bereich, Konfidenz, Quelle; Vergleich alt gegen neu am Referenz-Ticket und am Beispieltext der Sichtprüfung).
- **AK-12 (vorhandener Tresor bleibt unverändert).** Existiert beim Start eine Tresordatei, erscheint wie bisher der
  Dialog „Tresor entsperren“, bei nicht lesbarer Datei wie bisher der Dialog mit „Ohne Tresor fortfahren“ und „Tresor
  zurücksetzen“. Esc und Schließen gelten dort weiter als „Ohne Tresor fortfahren“. Zustände, Statuszeilen und Folgen
  für den Scan in „gesperrt“, „ohne Tresor fortgefahren“ und „Tresordatei nicht lesbar“ bleiben unverändert
  (eigene-begriffe AK-3, AK-4, AK-6).
- **AK-13 (Tresor wird angeboten, wenn man ihn braucht).** Ist der Zustand „kein Tresor eingerichtet“, sind
  „Begriff merken …“ und „Eigene Begriffe …“ bedienbar (heute gesperrt) und öffnen den Dialog „Tresor einrichten“,
  statt einen Sperrgrund zu zeigen. Dasselbe Formular öffnet sich über „Tresor …“ → „Tresor einrichten …“.
- **AK-14 (ein Satz zum Zweck).** Das Formular „Tresor einrichten“ erklärt in genau einem Satz, wozu der Tresor
  dient: gemerkte eigene Begriffe verschlüsselt aufbewahren. Der Satz ist ohne Scrollen sichtbar und steht in jedem
  Aufruf des Formulars (aus „Begriff merken“, „Eigene Begriffe“ und „Tresor …“).
- **AK-15 (Abbruch).** Abbrechen, Esc und Schließen im Formular „Tresor einrichten“ schreiben nichts; der Zustand
  bleibt „kein Tresor eingerichtet“ (nicht „ohne Tresor fortgefahren“); es wird kein Begriff gemerkt; die Meldung
  sagt, dass nichts gemerkt wurde; das Programm bleibt bedienbar.
- **AK-16 (kein stilles Merken nach dem Einrichten).** Nach erfolgreichem Einrichten über „Begriff merken …“ wird nie
  ein Begriff ohne die bisherige ausdrückliche Wahl der Art und die Bestätigung des Anwenders gemerkt (eigene-begriffe
  AK-18, D-8). Zustand danach: „entsperrt“, Statuszeile „Eigene Begriffe: 0“, und die Fundliste des aktuellen Scans
  bleibt unverändert (eigene-begriffe AK-11).

### C. Meldungen

- **AK-17 (Meldung „nicht gespeichert“).** Die Meldung, wenn der Tresor nicht geschrieben werden konnte, sagt in
  einfachen Worten (a) was passiert ist: der Tresor wurde nicht gespeichert, es wurde nichts verändert; (b) was man
  tun kann: Schreibrechte und freien Speicherplatz prüfen, bei der IT-Betreuung nachfragen, oder ohne Tresor
  weiterarbeiten; (c) dass das Programm weiter benutzbar ist. Sie nennt weiter keinen Pfad, keinen Ausnahmetext, kein
  Passwort und keinen Inhalt. Der feste Dateiname `skillshield-tresor.bin` darf stehen bleiben (tresor-grundlage
  AK-28), muss aber nicht.
- **AK-18 (die Meldung gilt überall).** Der neue Wortlaut aus AK-17 steht an allen Stellen, an denen die Meldung
  heute vorkommt: Einrichten, Passwort ändern, Zurücksetzen, Begriff merken, Begriff entfernen. Die Zusätze
  „Das Passwort wurde nicht geändert, das bisherige gilt weiter“, „Nichts gemerkt“ und „Nichts entfernt“ bleiben
  erhalten.
- **AK-19 (Fehler im Tresor-Dialog deutlich).** Meldet das Formular eine fehlgeschlagene Handlung (falsches
  Passwort, nicht gespeichert, verändert, nicht lesbar, nicht mehr vorhanden), ist die Meldung (a) mit einem festen
  Kennzeichen als Text eingeleitet (nicht nur Farbe), (b) von den Regelhinweisen zum Passwort deutlich
  unterscheidbar, (c) mindestens so groß wie die Feldbeschriftungen, (d) ohne Scrollen sichtbar, auch bei 125 % und
  150 % Skalierung, und (e) nach dem Auslösen für Screenreader erreichbar (zugänglicher Name bleibt). Der Fokus
  bleibt so, dass der Anwender sofort erneut versuchen oder abbrechen kann.
- **AK-20 (Startzustände ohne Fehlerwirkung).** Die drei Statuszeilen, die im Normalfall beim ersten Start stehen,
  wirken nicht wie Fehler: „Kein Profil geladen“, „Kein Tresor eingerichtet“ und der Hinweis „Eigene Begriffe werden
  nicht angewendet: Tresor nicht eingerichtet“. Jeder dieser Texte (a) bezeichnet den Zustand als normal oder
  optional oder nennt den Weg („Tresor …“, „Eigene Begriffe …“), (b) steht in derselben Darstellung wie „Tresor
  entsperrt“ (keine Fehlerfarbe, kein Warnsymbol) und (c) hat höchstens einen Satz. Die Aussage bleibt erhalten, dass
  im Zustand „kein Tresor eingerichtet“ keine eigenen Begriffe angewendet werden (eigene-begriffe AK-4).
- **AK-21 (echte Probleme bleiben auffällig).** „Profil fehlerhaft, Scan gesperrt“, „Tresordatei nicht lesbar“,
  „Tresor gesperrt“ und der Hinweis „Scan ohne eigene Begriffe“ nach einem Scan bleiben in Wortlaut und Darstellung
  unverändert. Der Hinweis nach dem Scan erscheint auch im Zustand „kein Tresor eingerichtet“.

### D. Übergreifend

- **AK-22 (kein Klartext in neuen Texten).** Alle neuen und geänderten Texte (Hinweise, Statuszeilen, Meldungen,
  Formulartexte) nennen nie Pfad, Dateiname der Quelle, Eingabetext, Fundtext, Begriff, Passwort oder Zahl aus dem
  Inhalt. Sie sind in der bestehenden Klartext-Freiheitsprüfung der Oberfläche enthalten; kein Text steht außerhalb
  der zentralen Textsammlung.
- **AK-23 (Anwenderdokumente stimmen mit der Oberfläche).** Die Dokumente unter `docs/betrieb/` (mindestens
  `erste-schritte.md`, `dateien-anleitung.md`, `tresor-anleitung.md`, `eigene-begriffe-anleitung.md`,
  `profil-anleitung.md`) und `README.md` zitieren keinen Oberflächentext mehr in alter Fassung. Die Beschreibung des
  Starts („der Tresor wird beim ersten Start eingerichtet“) ist angepasst. Die Aussagen, die aus den Hinweisen
  entfallen (AK-3, AK-7), stehen in der Anleitung. Prüfung: Liste aller zitierten Texte mit Fundstelle im
  Prüfbericht, jede Zeile gegen `Texte` abgeglichen.
- **AK-24 (nichts Neues technisch).** Das Feature fügt keine Bibliothek und kein Build-Plugin hinzu, keine neue
  Schreib- oder Lesestelle, keinen Netzwerkzugriff; Tresor-Kryptografie, Dateiformat und alle Erkenner bleiben
  unverändert (die bestehenden Wächtertests bleiben ohne neue Ausnahme grün).
- **AK-25 (Abnahme am Fehlerbild des Nutzers).** Der Prüfer stellt den Ablauf vom 21.12.2026 nach: Start mit einem
  Benutzerordner, in dem `AppData\Local` fehlt, und ohne Tresordatei. Erwartet: (1) kein Dialog beim Start; (2) Text
  einfügen, scannen, Ergebnis kopieren, ohne Tresor möglich; Hinweise nach AK-1 bis AK-3; (3) „Begriff merken …“
  öffnet „Tresor einrichten“ mit dem Satz aus AK-14; (4) das Speichern schlägt fehl; die Meldung nach AK-17 und AK-19
  ist ohne Suchen als Ursache erkennbar; (5) Abbrechen führt ins Hauptfenster zurück, nichts ist geschrieben;
  (6) Datei laden: je ein Beispiel für Text/Office, PDF und Bild zeigt den passenden Hinweis nach AK-5 bis AK-7.
  Zusätzlich die Sichtprüfung `oberflaeche-mvp/sichtpruefung.md` mit den geänderten Texten.

## Alt-Kriterien, die dieses Feature bewusst ändert

Der architect passt dazu die zugehörigen Tests und Dokumente an. Ein Alt-Kriterium, das hier nicht steht, gilt
unverändert.

| Alt-Kriterium | Änderung durch |
|---------------|----------------|
| `tresor-grundlage` D-8 (Startdialog bei fehlender Datei, „Tresor einrichten“ oder „Ohne Tresor fortfahren“), OF-F5 | AK-10, AK-12; der Startdialog bleibt nur bei vorhandener Datei |
| `tresor-grundlage` AK-34 (Wortlaut der Statuszeile „kein Tresor eingerichtet“) | AK-20 |
| `tresor-grundlage` AK-35 (Esc im Startdialog = „Ohne Tresor fortfahren“) | gilt nur noch für „entsperren“ und „nicht lesbar“ (AK-12); im Formular „Einrichten“ gilt Esc = Abbrechen (AK-15) |
| `tresor-grundlage` AK-28 und AK-36 (Wortlaut der Meldung „nicht gespeichert“ und die Textliste) | AK-17, AK-18 (Sinn bleibt, Wortlaut neu) |
| `eigene-begriffe` AK-4 (Wortlaut der Statuszeile im Zustand „kein Tresor eingerichtet“) | AK-20; die Zustände „gesperrt“, „ohne Tresor fortgefahren“, „nicht lesbar“, „Begriffe nicht lesbar“ unverändert (AK-12, AK-21) |
| `eigene-begriffe` AK-6 (Merken und Liste gesperrt) | AK-13 gilt nur für „kein Tresor eingerichtet“; sonst unverändert |
| `eigene-begriffe` AK-39 (Liste nur im Zustand „angewendet“ bedienbar) | AK-13: im Zustand „kein Tresor eingerichtet“ führt „Eigene Begriffe …“ zum Einrichten |
| `datei-import-stufe1` AK-74 (Dauerhinweis zu Dateien) | AK-1, AK-2, AK-4, AK-5, AK-8, AK-9: kein Dauerhinweis mehr, sondern formatbezogen nach dem Laden |
| `datei-import-pdf` AK-54 (Hinweistext PDF) | AK-4, AK-6 |
| `datei-import-screenshots` AK-64 (Hinweistext Bilder) | AK-4, AK-7 |
| `einsatzreife` AK-44 (Hinweis in Bereich 3) | AK-3: Sinn und Stichworte „Namen“ und „Telefon“ bleiben; Wortlaut kürzer |
| `oberflaeche-mvp` AK-21 (Hinweis Bereich 2), AK-40 (Hinweis Bereich 4) | AK-1, AK-3: Wortlaut kürzer, Aussage bleibt |
| `profil-grundlage` AK-1 (Statuszeile „kein Profil geladen“) | AK-20 (nur Wortlaut und Darstellung; Verhalten und Fundliste unverändert) |

## Abgrenzung (nicht Teil dieses Features)

- Umbau der Anordnung der vier Bereiche; geführter Ablauf oder Assistent.
- Erklärung von Fachwörtern im Fenster.
- Screenshot aus der Zwischenablage; Bild neben dem erkannten Text.
- Installationspaket.
- Änderungen an Erkennern, an der Tresor-Kryptografie oder am Dateiformat des Tresors; kein neuer Erkenner, daher
  keine Fehlalarm-Messung am Ticket-Korpus. Die Gleichheit der Fundlisten (AK-11) ersetzt die Differenzmessung alt
  gegen neu.
- Neue Sicherheitsanforderungen und weitere Härtung gegen lokale Angreifer. Bestehende Grundsätze gelten weiter
  (kein Klartext in Logs; Meldungen nennen nie Pfad, Dateiname der Quelle, Eingabe- oder Fundtext).
- Änderungen an den Meldungen zur Ablehnung einer Datei, an den Meldungen zu Profilfehlern und an den Regelhinweisen zum
  Passwort (ihr Wortlaut bleibt, soweit nicht oben genannt).
- Anlegen fehlender Elternordner für den Tresor (siehe OF-3).

## Bezug zu Plan.md

- Kap. 2 (Grundprinzipien: der Mensch entscheidet, offline, umkehrbar): die Hinweise zur Prüfung vor dem Kopieren
  bleiben erhalten, kommen aber zum passenden Zeitpunkt.
- Kap. 10 (Oberfläche: Statuszeile, Hinweistexte, Tastatur) und der Nachtrag zu „Einsatzgrenzen“: Wortlaut und
  Zeitpunkt der Hinweise.
- Kap. 1.8 (Tresor, Ablauf beim Start) und Kap. 1.6 bis 1.9 (eigene Begriffe): Startablauf, Zeitpunkt des Angebots.
- Kap. 14 (Grenzen): Hinweise zu Dateien, PDF und Texterkennung bleiben inhaltlich bestehen.

## Offene Fragen

- **OF-1 (Länge „kurz“).** 140 Zeichen und drei Sätze für Dateihinweise sind Vorgaben des product-owner, um Kürze
  prüfbar zu machen. Der Nutzer kann eine andere Grenze nennen; Vorschlag: so lassen.
- **OF-2 (Nach dem Einrichten weitermachen).** Soll sich nach erfolgreichem Einrichten aus „Begriff merken …“ der
  Dialog „Begriff merken“ von selbst öffnen (bequemer) oder soll der Anwender den Knopf noch einmal drücken
  (einfacher, AK-16 gilt in beiden Fällen)? Vorschlag: der Dialog „Begriff merken“ öffnet sich von selbst, die Art
  und die Bestätigung bleiben Sache des Anwenders. Bis zur Antwort ist beides zulässig.
- **OF-3 (Fehlender Elternordner).** Die Ursache des Fehlers vom 21.12.2026 war ein fehlender Ordner
  `AppData\Local`. Soll der Tresor einen fehlenden Elternordner anlegen können? Das wäre eine Änderung der
  Schreibstelle, nicht nur der Texte, und gehört nicht in dieses Feature. Vorschlag: nein; die Meldung nach AK-17
  genügt. Der Nutzer entscheidet, ob daraus ein eigener Auftrag wird.
- **OF-4 (Hinweis auf den Ordner).** Darf die Meldung „nicht gespeichert“ den Ort allgemein beschreiben („im Ordner
  für Anwendungsdaten Ihres Benutzerkontos“)? Das ist kein Pfad, hilft aber der IT-Betreuung. Vorschlag: ja, ohne
  Laufwerk und Namen; die genaue Stelle steht in `tresor-anleitung.md`.
- **OF-5 (Zustand „ohne Tresor fortgefahren“).** Nach „Ohne Tresor fortfahren“ im Entsperr-Dialog bleiben „Begriff
  merken“ und „Eigene Begriffe“ gesperrt mit Sperrgrund (AK-12). Das ist unverändert gelassen, weil dort eine Datei
  existiert. Der Nutzer kann entscheiden, ob dort ebenfalls direkt das Entsperren angeboten werden soll.
