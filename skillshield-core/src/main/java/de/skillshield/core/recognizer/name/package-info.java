/**
 * Erkennung von Personennamen hinter eindeutigen Ausloesern (Feature personennamen-erkennung, Stand nach T-6).
 *
 * <p>Das Paket enthaelt {@link de.skillshield.core.recognizer.name.NameTypen} (Typ {@code NAME},
 * Einordnungspruefung) und den {@link de.skillshield.core.recognizer.name.NameRecognizer}; dazu paketintern die
 * Ausloeserlisten ({@code Ausloeser}), das Lesen einer Namensfolge nach D-8 ({@code Namensfolge}), die geschlossene
 * Ausnahmeliste D-9 ({@code Ausnahmen}) und die Zeichenklassen ({@code NameZeichen}). Alle Regeln lesen den Text
 * linear von Hand, ohne regulaeren Ausdruck, ohne Netzwerk- und Dateizugriff, ohne Woerterbuch und ohne Namenslisten
 * (D-2). Ein Name wird nur erkannt, wenn der Text selbst sagt, dass dort ein Name steht (Anrede, Titel, Rollenwort mit
 * Doppelpunkt, "gemeldet von", Grussformel); freistehende Namen bleiben stehen (G-1). Fehlalarme sind fast so
 * schaedlich wie fehlende Funde: Was die Regeln nicht besteht, ist kein Fund.
 *
 * <p><b>D-1 Typ und Ersetzung.</b> Ein Fund je Namensfolge (Vorname, Partikel und Nachname sind <em>ein</em> Fund mit
 * <em>einem</em> Platzhalter {@code [[NAME_n]]}). Ersetzt wird nur der Name; Ausloeser, Titel, Anrede, Doppelpunkt,
 * Satzzeichen und Klammern bleiben byte-gleich stehen.
 *
 * <p><b>D-3 Die fuenf Quellen (geschlossen) mit Konfidenz.</b> Die Konfidenz zeigt, wie eindeutig der Ausloeser ist;
 * es gibt keine Stufe "fraglich".
 * <table>
 * <caption>Quellen und Konfidenzen</caption>
 * <tr><th>Ausloeser</th><th>Konfidenz</th><th>Stufe</th><th>Quelle</th></tr>
 * <tr><td>{@code Herr}, {@code Herrn}, {@code Hr.}, {@code Frau}, {@code Fr.}, {@code Dr.}, {@code Prof.}</td>
 * <td>0,90</td><td>sicher</td><td>{@code name-anrede}</td></tr>
 * <tr><td>{@code Kollege}, {@code Kollegin}</td><td>0,85</td><td>wahrscheinlich</td>
 * <td>{@code name-anrede}</td></tr>
 * <tr><td>Rollenwort mit {@code :} oder {@code =} ({@code Melder:})</td><td>0,85</td><td>wahrscheinlich</td>
 * <td>{@code name-rolle}</td></tr>
 * <tr><td>{@code gemeldet von}, {@code erstellt von}, {@code i. A.} u. a.</td><td>0,80</td>
 * <td>wahrscheinlich</td><td>{@code name-von}</td></tr>
 * <tr><td>Grussformel am Ende ({@code Viele Gruesse})</td><td>0,80</td><td>wahrscheinlich</td>
 * <td>{@code name-signatur}</td></tr>
 * <tr><td>Begruessung am Zeilenanfang ({@code Hallo Anna,})</td><td>0,75</td><td>wahrscheinlich</td>
 * <td>{@code name-gruss}</td></tr>
 * </table>
 *
 * <p><b>D-4 Anrede und Titel ({@code name-anrede}).</b> Ganzes Wort, Gross-/Kleinschreibung gleichgueltig; die Liste
 * ist geschlossen: {@code Herr}, {@code Herrn}, {@code Hr.}, {@code Frau}, {@code Fr.}, {@code Dr.}, {@code Prof.},
 * {@code Kollege}, {@code Kollegin} ({@code Kollegen} bewusst nicht). Hinter den Anreden duerfen Titel stehen
 * ({@code Dr.}, {@code Prof.}, {@code med.}, mehrere); sie gehoeren nicht zum Fund. Davor kein Wortzeichen und keines
 * von {@code _ - . @ \ /}; {@code Herrmann}, {@code Herrschaft} und {@code Frauenhofer} sind keine Ausloeser.
 *
 * <p><b>D-5 Rollenwort mit Doppelpunkt ({@code name-rolle}).</b> Ein Rollenwort der geschlossenen Liste
 * ({@code Melder}, {@code Melderin}, {@code Ansprechpartner}, {@code Bearbeiter}, {@code Anrufer}, {@code Ersteller},
 * {@code Antragsteller}, {@code Auftraggeber}, {@code Kontaktperson}, {@code Reporter}, {@code Requester},
 * {@code Caller}, {@code Assignee}, {@code Assigned to} und die weiblichen Formen), unmittelbar gefolgt von {@code :}
 * oder {@code =} (ein U+0020 davor ist erlaubt), dahinter Leerzeichen oder Tabulatoren, dann eine Namensfolge. Ohne
 * Doppelpunkt kein Fund. Hinter dem Rollenwort darf eine gegenderte Endung stehen ({@code /in}, {@code *in},
 * {@code :in}, {@code _in}, {@code (in)}; G-24).
 *
 * <p><b>D-6 "von" und "im Auftrag" ({@code name-von}).</b> {@code gemeldet von}, {@code gemeldet durch},
 * {@code erstellt von}, {@code angelegt von}, {@code bearbeitet von}, {@code i. A.}, {@code i.A.}, {@code i. V.},
 * {@code i.V.}, {@code im Auftrag}, {@code im Auftrag von}, danach Leerzeichen und eine Namensfolge. Seit T-6 darf
 * hinter der Formel auch ein Doppelpunkt stehen ({@code Gemeldet von: ...}, wie beim Rollenwort).
 *
 * <p><b>D-7 Grussformeln.</b> (1) Verabschiedung ({@code name-signatur}): am Zeilenanfang eine Formel der geschlossenen
 * Liste ({@code Viele Gruesse}, {@code Mit freundlichen Gruessen}, {@code Gruss}, {@code LG}, {@code MfG},
 * {@code Best regards} u. a., seit T-6 auch die Schreibweise ohne Umlaut); der Name steht auf derselben Zeile oder in
 * der naechsten (auch hinter einer Leerzeile), und die Namenszeile besteht nur aus der Folge und hoechstens einem
 * {@code ,} oder {@code .}. (2) Begruessung ({@code name-gruss}): am Zeilenanfang {@code Hallo}, {@code Hi},
 * {@code Hey}, {@code Moin}, {@code Liebe}, {@code Lieber}, {@code Guten Morgen}, {@code Guten Tag},
 * {@code Guten Abend}, danach eine Folge, direkt gefolgt von {@code ,} oder {@code !}. Ein Zitatzeichen {@code >} und
 * ein geschuetztes Leerzeichen am Zeilenanfang zaehlen nicht gegen den Zeilenanfang.
 *
 * <p><b>D-8 Namensfolge.</b> Optional eine Initiale, ein Namenswort, optional ein zweites Namenswort (auf Wunsch mit
 * einem Partikel dazwischen). Ein Namenswort hat 2 bis 30 Buchstaben, beginnt gross, hat innen hoechstens einen
 * {@code -} oder Apostroph zwischen Buchstaben und keinen weiteren Grossbuchstaben; kein Namenswort ist ein Wort mit
 * Ziffer oder {@code _}, nur aus Grossbuchstaben, mit innerem Grossbuchstaben oder als Teil einer Adresse, eines
 * Pfads, eines Kontos oder einer Kennung. Mehr als zwei Namenswoerter gehoeren nicht dazu (G-10). Das Genitiv-s
 * bleibt im Fund; Satzzeichen dahinter gehoeren nicht dazu. Eine Namensfolge steht in einer Zeile.
 *
 * <p><b>D-9 Was nie ein Fund ist.</b> (1) Ein Wort der geschlossenen Ausnahmeliste ({@code Ausnahmen}, hoechstens
 * 200 Eintraege, kein Personenname, nicht aus einem Korpus abgeleitet; Gruppen: (a) Anreden, Titel, Rollen und
 * Personengruppen, (b) Teams, Stellen, Firma und Grussworte, (c) Systeme, Werkzeuge, Automatismen, (d) Stichwoerter
 * anderer Erkenner und haeufige Ticketwoerter, (e) Wochentage und Monatsnamen, (f) jedes einwortige Ausloeserwort,
 * (g) Titel- und Firmenkuerzel, Mehrzahlformen, Tageszeiten, {@code Web}, (h) KV-Fachwoerter hinter einer Anrede);
 * (2) eine Rechtsform ({@code GmbH}, {@code AG}, ...) hinter der Folge oder {@code Firma} davor; (3) Kennungen und
 * Zahlen; (4) kleingeschriebene Woerter; (5) schon ersetzter Text. Die engere Form E-2 (Entscheidung der
 * Hauptsitzung): ein zweites Namenswort ab sechs Zeichen auf {@code ung}, {@code heit}, {@code keit},
 * {@code schaft}, {@code tion}, {@code taet} (mit Umlaut) oder {@code nis} gehoert nicht zum Namen.
 *
 * <p><b>D-10 {@code Nachname, Vorname}</b> nur hinter einem Rollenwort ({@code Ansprechpartner: Beispielfrau,
 * Anna}), mit und ohne Leerzeichen hinter dem Komma; frei im Text ist die Form nicht erkennbar (G-3, G-25).
 *
 * <p><b>D-11 Lueckenregel, Vorrang des Bestands.</b> Funde dieses Pakets veraendern nie einen Fund der uebrigen
 * Erkenner. Der {@code TextScanner} schneidet sie in einer eigenen <em>letzten</em> Stufe auf die Teile ausserhalb
 * aller Funde des bisherigen Scans zu, auch ausserhalb von Profil und eigenen Begriffen (Reststuecke mit Buchstaben
 * ungekuerzt, Reststuecke ohne Buchstaben entfallen, jede Position mit Buchstaben bleibt geschuetzt). Ein Name in einer
 * E-Mail-Adresse, einem Konto, einem Pfad oder einer Webadresse ist kein NAME-Fund (G-4, G-17).
 *
 * <p><b>D-12 Gleicher Wert, gleicher Platzhalter.</b> Gleiche Zeichenfolge erhaelt denselben {@code [[NAME_n]]};
 * {@code Herr Beispielmann} und {@code Melder: Beispielmann} haben denselben Platzhalter, {@code Beispielmanns},
 * {@code Anna Beispielmann} und {@code Beispielmann, Anna} je einen anderen (G-2); ein freistehendes
 * {@code Beispielmann} bleibt stehen (G-1), bis das Feature "mitziehen-gleicher-werte" geliefert ist.
 *
 * <p><b>Bekannte Grenzen (Absicht, je als Test {@code bekannteGrenze...} festgehalten).</b>
 * <ul>
 * <li>G-1 Freistehende Namen im Fliesstext bleiben stehen (ohne Woerterbuch nicht von einem Hauptwort zu
 * unterscheiden, D-2).</li>
 * <li>G-2 Dieselbe Person in verschiedenen Schreibweisen hat verschiedene Platzhalter.</li>
 * <li>G-3 {@code Nachname, Vorname} ohne Rollenwort und Namenslisten ohne Ausloeser sind kein Fund.</li>
 * <li>G-4 Namen in E-Mail-Adressen und Konten bleiben im EMAIL- bzw. Konto-Fund; ein daraus abgeleiteter Name bleibt
 * ohne Ausloeser stehen (D-13).</li>
 * <li>G-5 Possessiva in Gruessen ({@code Dein ...}, {@code Ihr ...}) und Namenszeilen mit Zusatz sind kein Fund.</li>
 * <li>G-6 Namen nur aus Grossbuchstaben, mit innerem Grossbuchstaben, mit Ziffer oder in zerlegter Unicode-Schreibweise
 * sind kein Namenswort.</li>
 * <li>G-7 Ein Werkzeug-, Produkt-, Firmen- oder Teamname hinter einem Ausloeser, der nicht auf der Ausnahmeliste
 * steht, wird als Name ersetzt (der Anwender waehlt ihn ab).</li>
 * <li>G-8 Namen, die zugleich Woerter der Ausnahmeliste sind, bleiben stehen.</li>
 * <li>G-9 Namen in Tabellen, Markdown und in der Folgezeile unter einem Rollenwort sind kein Fund (Ausnahme: die
 * Namenszeile unter einer Grussformel).</li>
 * <li>G-10 Von mehr als zwei Namenswoertern werden nur die ersten zwei erkannt.</li>
 * <li>G-11 Aerzte und Patienten haben keinen eigenen Schutz.</li>
 * <li>G-12 Nur deutsche Ausloeser und wenige englische Rollenwoerter und Formeln; {@code Mr.}, {@code Mrs.} und
 * andere Sprachen nicht.</li>
 * <li>G-13 Ausloeser in anderer Form ({@code Herr/Frau ...}, {@code Familie ...}, {@code Melder war ...},
 * {@code von Anna ...}) sind kein Fund.</li>
 * <li>G-14 Weitere Titel ({@code Dipl.-Ing.}, {@code h.c.}) unterbrechen die Erkennung.</li>
 * <li>G-15 Ein geschuetztes Leerzeichen, ein Tabulator oder mehrere Leerzeichen innerhalb des Namens beenden die
 * Folge.</li>
 * <li>G-16 Eine Initiale ohne folgendes Namenswort ({@code Herr B.}) ist kein Fund.</li>
 * <li>G-17 Der Rest eines Pfads mit Leerzeichen hinter dem Pfad-Fund bleibt Klartext.</li>
 * <li>G-18 Ein zweites Wort ab sechs Zeichen auf {@code ung}, {@code heit}, {@code keit}, {@code schaft},
 * {@code tion}, {@code taet} oder {@code nis} gehoert nicht zum Namen (E-2).</li>
 * <li>G-19 Ein Fachwort ausserhalb der Ausnahmeliste direkt hinter einer Anrede wird als Name gelesen; im Bestand
 * betrifft das 92 Funde, alle nur in den Generatoren der Vorgaenger (Ortsname, Farbwort, kyrillisches Wort, zwei
 * Kuerzel).</li>
 * <li>G-20 Ein Nachname ab sechs Zeichen auf {@code ung}, {@code heit} usw. hinter einem Vornamen bleibt stehen (E-2
 * gilt erst ab sechs Zeichen).</li>
 * <li>G-21 Fehlt der Abstand hinter einem Punkt ({@code Frau Dr.Beispielfrau}, {@code Hr.Beispielmann},
 * {@code Herr T.Beispielmann}), gibt es keinen Fund.</li>
 * <li>G-22 Hinter der Anrede gehoeren nur {@code von}, {@code van}, {@code de}, {@code ten}, {@code ter} zum Namen,
 * nicht {@code der}, {@code den}, {@code vom}, {@code zur}, {@code zu}, und nicht hinter {@code Kollege}.</li>
 * <li>G-23 Doppelpartikel ({@code van der}, {@code von der} ...) gehoeren nur direkt hinter der Anrede zum Namen,
 * nicht zwischen zwei Namenswoertern.</li>
 * <li>G-24 Gegenderte Rollenwoerter nur mit den fuenf Endungen und nur vor {@code :} oder {@code =}.</li>
 * <li>G-25 Die Komma-Form ohne Leerzeichen ({@code Melder: Beispielmann,Anna}) gilt nur hinter einem Rollenwort.</li>
 * <li>G-26 In einem zitierten Brief zaehlt die Formel hinter {@code >}, die Namenszeile darunter mit {@code >} davor
 * ist kein Fund.</li>
 * <li>G-27 Drei Namenswoerter in der Namenszeile unter einer Grussformel sind kein Fund (die Zeile enthaelt mehr als
 * die Folge); die Regel "die ersten zwei ersetzen" erzeugt Fehlalarme in den Negativ-Generatoren.</li>
 * </ul>
 *
 * <p><b>Aufwand.</b> Linear in der Textlaenge, feste Schranken (hoechstens rund 80 Zeichen je Namensfolge), kein
 * regulaerer Ausdruck, keine Rekursion; die Pruefung beginnt nur an Ausloeserwoertern.
 */
package de.skillshield.core.recognizer.name;
