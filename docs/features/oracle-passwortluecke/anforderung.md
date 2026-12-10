# Anforderung: Oracle-Passwort bei vielen Optionen und in Anführungszeichen schützen

Feature-Kurzname: `oracle-passwortluecke` (Empfehlung E-4 aus `docs/features/einsatzreife/anforderung.md`, Abschnitt Empfehlungen)

Status: Entwurf zur Freigabe, 10.12.2026. Kleine Fehlerbehebung in einem bestehenden Erkenner (Oracle-Form `Benutzer/Passwort@Ziel` in `skillshield-core`, Paket `recognizer/geheimnis`, `Verbindungsregel`, und, soweit der gemeinsame Anker es verlangt, die Oracle-Regel der Server-Erkennung). Betroffen sind außerdem `docs/betrieb/erste-schritte.md`, `docs/betrieb/profil-anleitung.md`, `README.md` und, falls dort eine Aussage steht, `Plan.md`. KV-Erkenner, Profil, eigene Begriffe, `ConflictResolver`, `Pseudonymizer` und Platzhalter-Syntax bleiben unverändert.

Leitlinie des Nutzers: Fehlalarme sind fast so schädlich wie Lücken. Bei Zielkonflikt gilt die fehlalarmärmere, kleinere, einfachere Lösung; innerhalb dessen wird möglichst viel geschützt. Alle Beispiele sind erfunden (`scott`, `Kaffeetasse47`, `dbx`, `ABRX`).

## Ist-Stand (aus Quelltext und Tests gelesen; Messung durch den architect, siehe OF-1)

- Die Oracle-Regel (`Verbindungsregel.nachAnkerWort`) kennt nach dem Anker (`sqlplus`, `sqlldr`, `expdp`, `impdp`, `connect`, `conn`) **höchstens zwei** Optionen (`MAX_OPTIONEN = 2`) und verlangt, dass der Benutzername mit einem Buchstaben beginnt. Ein Anführungszeichen vor dem Benutzernamen beendet die Suche.
- Folge 1: `sqlplus -S -L -M scott/Kaffeetasse47@dbx:1521/ABRX` bleibt im Klartext (Test `OracleAnkerAbgleichTest.dreiOptionen_keineRegelFindet` hält den Mangel fest, ebenso `OracleRegelTest` mit `sqlplus -S -L -M`). Folge 2: `expdp "system/Kaffeetasse47@dbx:1521/ABRX" directory=dump_dir` bleibt im Klartext.
- Gefunden in `server-hosts-erkennung`, Nachtrag zu T-5, Punkt 5; seither in `docs/betrieb/erste-schritte.md` (Punkt 4 der Liste "Was das Programm nicht für Sie erledigt", mit belegtem Beispiel) und `README.md` genannt.
- **G-18 (Passwort in Anführungszeichen mit `@` oder `/`, `sqlplus scott/"a@b"@db01:1521/ABRPROD`) ist keine Passwortlücke.** Das Passwort wird heute als PASSWORT ersetzt (`bekannteGrenze_g18_…`, `oracleMitAnfuehrung`). Nicht ersetzt werden Host und Dienst. Die Profil-Anleitung sagt das schon richtig. G-18 bleibt deshalb eine Grenze der Server-Erkennung und ist hier nur einzuordnen (D-4).

## Entscheidungen (ohne Rückfrage getroffen)

- **D-1: Optionen.** Zwischen Anker und Benutzername sind **bis zu 8** Optionen erlaubt (heute 2). Eine Option ist wie heute ein `-` mit höchstens 64 weiteren Zeichen ohne Leerraum. Mehr als 8: kein Fund (Grenze B-1). Gleiche Regel für alle sechs Anker; `connect` und `conn` gelten weiter nur am Befehlsanfang.
- **D-2: Anführungszeichen um die ganze Angabe.** Steht unmittelbar vor dem Benutzernamen ein `"` oder `'`, wird es übersprungen. Ein schließendes Zeichen ist **nicht** nötig (das Passwort ist durch `/` und `@` eindeutig begrenzt; Schutz geht vor). Wo das schließende Zeichen steht, endet das Ziel. Die Zeichen bleiben im Text stehen.
- **D-3: Typ, Quelle, Platzhalter wie bisher.** PASSWORT, Quelle `passwort-verbindung`, Konfidenz 0,95, Platzhalter `[[PASSWORT_n]]`. Nur das Passwort ist der Fund; Anker, Optionen, Benutzername, `/`, `@`, Ziel, Port und Anführungszeichen bleiben byte-gleich.
- **D-4: G-18.** Host und Dienst werden hier **nicht** zusätzlich gelesen (kleiner, fehlalarmärmer; die Form ist selten). Die Grenze bleibt, der Wortlaut in der Profil-Anleitung wird nur präzisiert, falls nötig. Fällt das Lesen dort durch die Änderung ohne Zusatzaufwand ab, wird jeder Zusatzfund einzeln berichtet (AK-18) und G-18 angepasst.
- **D-5: Ein Anker für beide Regeln.** Die Oracle-Regel der Geheimnis-Erkennung (Passwort) und die der Server-Erkennung (Host, Dienst) verwenden denselben Anker (`OracleAnkerAbgleichTest`). Sie bleiben gleich: Bei 3 bis 8 Optionen und bei Anführung werden auch Host und Dienst ersetzt, wie bei 0 bis 2 Optionen ohne Anführung. Das ist Folge, kein Zusatzziel (AK-5).
- **D-6: Dokumente.** Die Lücke entfällt aus Kurzanleitung und README; was bleibt (B-1 bis B-6), steht als Grenze in der Profil-Anleitung. Die Kurzanleitung nennt nur noch, was Anwender selbst prüfen müssen; B-1 bis B-6 gehören nur in die Profil-Anleitung (Wortgrenze 900).

## User Story

Als Mitarbeiter der KV-IT, der Betriebsdokumentation und Tickets mit Datenbankaufrufen für eine KI aufbereitet, möchte ich, dass das Oracle-Passwort auch bei `sqlplus` mit mehreren Optionen und in einer in Anführungszeichen gesetzten Verbindungsangabe ersetzt wird und die Zeile erkennbar bleibt (Werkzeug, Optionen, Benutzer, Ziel), damit kein Datenbankpasswort die Maschine verlässt und die KI trotzdem sieht, wie ein solcher Aufruf geschrieben wird.

## Akzeptanzkriterien

Optionen
- AK-1: `sqlplus -S -L -M scott/Kaffeetasse47@dbx:1521/ABRX` liefert genau einen PASSWORT-Fund mit dem Wert `Kaffeetasse47`, Quelle `passwort-verbindung`, Konfidenz 0,95. Ja/Nein.
- AK-2: Das Ergebnis der Pseudonymisierung enthält `sqlplus -S -L -M scott/[[PASSWORT_` und `]]@`; Anker, Optionen, Benutzer, `/`, `@`, Port `:1521` stehen byte-gleich. Ja/Nein.
- AK-3: Mit 3, 4, 6 und 8 Optionen vor dem Benutzernamen wird das Passwort ersetzt; mit 9 Optionen nicht (B-1). Ja/Nein je Zahl.
- AK-4: Alle sechs Anker (`sqlplus`, `sqlldr`, `expdp`, `impdp`, `connect`, `conn`) verhalten sich bei 3 bis 8 Optionen wie bei 0 bis 2; `connect`/`conn` mitten im Satz bleiben kein Fund. Ja/Nein je Anker.
- AK-5: Für jede Zeile des Positivkorpus (AK-14) mit k Optionen (k = 3 bis 8) ist die Fundliste beider Regeln (Passwort und Host/Dienst) gleich der Fundliste derselben Zeile mit 0 Optionen (Typ, Wert, Quelle, Konfidenz; Bereiche nur um die Länge der Optionen verschoben). Das gilt auch bei Punkt im Ziel (EMAIL-Fund wie G-6). Ja/Nein.

Anführungszeichen
- AK-6: `sqlplus "scott/Kaffeetasse47@dbx:1521/ABRX"` und dieselbe Zeile mit `'` liefern einen PASSWORT-Fund `Kaffeetasse47`; beide Anführungszeichen stehen nach dem Ersetzen unverändert da. Ja/Nein je Zeichen.
- AK-7: `expdp "system/Kaffeetasse47@dbx:1521/ABRX" directory=dump_dir` liefert einen PASSWORT-Fund; das schließende Anführungszeichen gehört weder zu Passwort noch zu Dienst noch zu Host. Ja/Nein.
- AK-8: `sqlplus -S -L -M "scott/Kaffeetasse47@dbx:1521/ABRX"` (drei Optionen und Anführung) liefert einen PASSWORT-Fund. Ja/Nein.
- AK-9: `sqlplus "scott/Kaffeetasse47@dbx:1521/ABRX as sysdba"` liefert einen PASSWORT-Fund; `as sysdba` bleibt stehen. Ja/Nein.
- AK-10: `sqlplus "scott/Kaffeetasse47@dbx:1521/ABRX` (ohne schließendes Zeichen) liefert einen PASSWORT-Fund (D-2). Ja/Nein.

G-18 und Bestehendes
- AK-11: `sqlplus scott/"a@b"@db01:1521/ABRPROD` liefert wie heute einen PASSWORT-Fund, der `a@b` abdeckt; der Test `bekannteGrenze_g18_…` bleibt unverändert grün. Ja/Nein.
- AK-12: Alle bisherigen Tests der Oracle-Regel (`OracleRegelTest`, `OracleGrenzenTest`, `OracleAnkerAbgleichTest`, `VerbindungTest`) sind grün; geändert werden nur die Stellen, die den Mangel festhielten (`dreiOptionen_keineRegelFindet`, `kurz("sqlplus -S -L -M " + ziel)`), und der Bericht nennt jede geänderte Stelle mit Grund. Ja/Nein.

Fehlalarme (Negativfälle)
- AK-13: Es gibt einen neuen synthetischen Negativkorpus mit mindestens 150 Zeilen in diesen Gruppen, je mindestens 10 Zeilen, davon jeweils mindestens die Hälfte mit 3 bis 8 Optionen oder mit Anführung: (a) `sqlplus`-Aufrufe ohne Passwort (`scott@dbx`, `scott`); (b) `/nolog` und `/ as sysdba`; (c) Skriptaufrufe (`@skript.sql`, `@@x.sql`, `@C:\sql\a.sql`); (d) Pfade und Zeichenfolgen ohne Anker (`/opt/oracle/bin`, `a/b@c`); (e) Versionsangaben und Programmmeldungen (`sqlplus -V`, `SQL*Plus Release 19.0.0.0.0`); (f) Platzhalter und Masken (`scott/<passwort>@dbx`, `scott/***@dbx`, `scott/${DB_PASS}@dbx`); (g) Datumsangaben, Ticket- und Change-Nummern in derselben Zeile (`CHG0012345`, `12.02.2026`); (h) Fließtext mit Anführungszeichen und Wörtern wie `sqlplus`, `connect`. Für jede Zeile gilt: kein PASSWORT-Fund, und die Fundliste ist gleich der des alten Stands. **0 Fehlalarme.** Ja/Nein je Gruppe.
- AK-14: Es gibt einen Positivkorpus mit mindestens 60 Zeilen (Anker, 0 bis 8 Optionen, mit und ohne Anführung, Benutzer mit `_`, `$`, `#`, Passwörter mit Sonderzeichen, Ziel mit und ohne Punkt, Groß-/Kleinschreibung des Ankers). In **jeder** Zeile ist das Passwort ersetzt. Ja/Nein.
- AK-15: Ein Generator (feste Startzahl, mindestens 100 000 Zeilen aus Positiv- und Negativbausteinen, k = 0 bis 9 Optionen, mit und ohne Anführung) liefert 0 Fehlalarme und 0 verpasste Passwörter bis k = 8. Ja/Nein.

Vergleich alt gegen neu
- AK-16: Auf allen vorhandenen Korpora und Testtexten (Verbindungs-Stichprobe, Geheimnis- und Server-Korpora, Negativ- und Hold-out-Korpora, Ticket-Korpus, Positivkorpora, Generatoren) bleibt **jeder** Fund des Stands vor dem Feature (Commit `dd41432`) in jedem Feld unverändert (Typ, Bereich, Konfidenz, Quelle, Originalwert). Ja/Nein.
- AK-17: Zusatzfunde gegenüber dem alten Stand liegen ausschließlich in Zeilen mit Anker und mindestens drei Optionen oder mit Anführungszeichen vor dem Benutzernamen und sind PASSWORT, HOST oder DBDIENST. Jeder einzelne Zusatzfund ist im Prüfbericht mit Zeile (synthetisch) und Begründung aufgeführt und als gewollt oder als Fehlalarm eingestuft. Ja/Nein; ein Fehlalarm ist FAIL.
- AK-18: Im Prüfbericht steht, ob Host und Dienst bei G-18 durch die Änderung neu ersetzt werden (D-4); falls ja, einzeln wie AK-17. Ja/Nein.
- AK-19: Die Fundliste des Referenz-Tickets (Testfassung `referenz-ticket.txt`, 9 Funde ohne Profil) ist unverändert (es enthält keinen Aufruf mit Anker). Ja/Nein.
- AK-20: Die Funde der KV-Erkenner (KVNR, BSNR, LANR, IK) sind auf allen Korpora unverändert. Ja/Nein.

Randfälle, Robustheit, Umkehrbarkeit
- AK-21: Leere Eingabe, `sqlplus`, `sqlplus -S -L -M` am Zeilenende, `sqlplus -S -L -M scott/` am Zeilenende, `sqlplus "` und eine Zeile mit 10 000 Optionen liefern keinen Fund und keine Ausnahme. Ja/Nein je Eingabe.
- AK-22: Pseudonymisieren und Rückübersetzen ergibt für jede Zeile des Positivkorpus den Originaltext byte-gleich. Ja/Nein.
- AK-23: Die Funde erscheinen als normale PASSWORT-Funde in der Fundliste und sind wie jeder Fund abwählbar; ersetzt wird nur, was übergeben wird (Der Mensch entscheidet). Ja/Nein.
- AK-24: Keine Meldung, Ausnahme, `toString()` und kein Log enthält ein Passwort oder Teile der Zeile; `KlartextFreiheitTest` deckt die neuen Formen ab. Ja/Nein.
- AK-25: Die Regel liest linear: Grenzlast-Eingaben (1 Mio. Zeichen aus `sqlplus -S -S -S …` und aus `sqlplus "` wiederholt) bleiben unter der Zeitgrenze der bestehenden Grenzlast-Tests (AK-46 des Geheimnis-Features); kein Zurücklesen über eine feste Schranke hinaus. Ja/Nein.
- AK-26: Die Mehrzeit des gesamten Scans gegenüber dem Stand vor dem Feature beträgt höchstens 10 % (Ziel 5 %), gemessen wie bei `personennamen-erkennung` und im Bericht mit Zahl genannt. `LaufzeitUnterLastTest` ist die vom Nutzer angenommene Grenze und wird nicht verändert. Ja/Nein.
- AK-27: Keine neue Bibliothek, kein neues Build-Plugin (Maven-Dateien unverändert), kein Netzwerk- oder Dateizugriff, keine Änderung an KV-Erkennern. Ja/Nein.
- AK-28: Beispielpasswörter stehen zentral in der bestehenden Testklasse für erfundene Passwörter; alle neuen Testdaten bestehen die Wächter (synthetisch). Ja/Nein.

Dokumente
- AK-29: `erste-schritte.md` Punkt 4 nennt das Oracle-Passwort nicht mehr als Lücke, das Beispiel in Zeile 55 ist durch ein anderes ersetzt (Passwort ohne Stichwort, vom Test belegt), die Datei hat höchstens 900 Wörter, `ErsteSchritteTest` und `ErsteSchritteBeispielTest` sind grün. Ja/Nein.
- AK-30: `README.md` (Zeile 25) nennt die Lücke nicht mehr; `profil-anleitung.md` (Zeile 448 und G-18) stimmt mit dem Verhalten überein und nennt B-1 bis B-6 als Grenzen; `Plan.md` enthält keine widersprechende Aussage (heute keine gefunden). Ja/Nein je Datei.
- AK-31: Keine Datei unter README, `docs/betrieb/`, `Plan.md` und kein Hinweistext in `Texte` enthält noch "drei oder mehr Optionen" im Sinn der Lücke. Ja/Nein.
- AK-32: Jede neue oder geänderte Dokumentaussage zum Oracle-Passwort (auch B-1 bis B-6) ist durch einen Test belegt; `DokumenteWiderspruchsfreiTest` ist grün. Ja/Nein.
- AK-33: Voller Lauf `mvn verify`: alle Tests grün außer dem angenommenen `LaufzeitUnterLastTest`; Testzahlen je Modul stehen im Bericht. Ja/Nein.

## Abgrenzung

- Nicht Teil: Host und Dienst bei Passwort in Anführungszeichen (G-18, D-4); Optionen mit eigenem Wert (`-c wert`); `-p`; Passwörter ohne Anker; Mitziehen des Passworts an zweiter Stelle (Feature 8); Benutzernamen (Feature 4); TNS/EZConnect in Umgebungsvariablen; strukturerhaltende Zerlegung des EMAIL-Funds bei Punkt im Ziel (G-6); andere Werkzeuge als die sechs Anker; neue Typen; Profil-Änderungen; KV-Erkenner.
- Historische Feature-Dokumente (`einsatzreife`, `server-hosts-erkennung`) werden nicht umgeschrieben.

## Bekannte Grenzen (nach dem Feature, in die Profil-Anleitung)

- B-1: Mehr als 8 Optionen: Passwort bleibt stehen.
- B-2: Eine Option mit eigenem Wert (`sqlplus -c wert scott/…`) beendet die Suche; das Passwort bleibt stehen.
- B-3: G-18: Host und Dienst bei Passwort in Anführungszeichen bleiben stehen; das Passwort ist geschützt.
- B-4: Maskierte Anführungszeichen (`\"`) und Anführungszeichen, die nicht unmittelbar vor dem Benutzernamen stehen (`sqlplus -S " scott/…`), werden nicht gelesen.
- B-5: Passwort ohne Anführung mit Leerzeichen, länger als 128 Zeichen oder mit `@`/`/` ohne Anführung: wie heute.
- B-6: Bei Punkt im Ziel bleibt der Fund EMAIL über die ganze Zeichenfolge (G-6); das Passwort ist darin geschützt.

## Bezug zu Plan.md

Kap. 1.6 (Geheimnisse, Oracle-Form), Kap. 2 (Grundprinzipien), Kap. 6 (Erkenner), Kap. 14 (Nachtrag, nur falls dort eine Aussage steht), `docs/features/geheimnisse-erkennung` (D-12 Fall 2), `server-hosts-erkennung` (Nachtrag T-5 Punkt 5, G-18), `einsatzreife` (E-4, AK-42), `uebersicht-it-infrastruktur.md` (Feature 1, Abschnitt 6).

## Offene Fragen an den architect

- OF-1: Vorab messen: Verhalten alt für `sqlplus -S -L -M …` und für `"…"` bei Passwort-, Server- und E-Mail-Erkenner (auch Zeilen mit Punkt im Ziel); Ergebnis gegen den Ist-Stand oben prüfen.
- OF-2: Ein gemeinsamer Anker für beide Oracle-Regeln oder zwei? Wie bleibt `OracleAnkerAbgleichTest` die Gleichheitsprüfung (D-5)?
- OF-3: Trägt die Grenze 8 (D-1) die Linearität (AK-25)? Eine andere Zahl nur mit Begründung und Anpassung von AK-3.
- OF-4: Wie wird eine Anführung um die ganze Angabe (`"scott/pw@x"`) von einem Passwort in Anführung (`scott/"a@b"@x`) und von `"scott/"a@b"@x"` sicher getrennt? Fall in die Tests aufnehmen.
- OF-5: Verhalten des E-Mail-Erkenners bei Anführung und Punkt im Ziel: Schließt sein Fund das Anführungszeichen ein? Wenn ja, bleibt es (Bestand geht vor), AK-5 gilt dann für die Passwortdeckung.
- OF-6: Welche Bestandstests und Korpora erwarten heute "kein Fund" bei 3 Optionen oder Anführung (außer den zwei genannten)? Vorab auflisten (AK-12).
- OF-7: Wie viele Wörter hat `erste-schritte.md` heute, und welches Beispiel ersetzt Zeile 55 (AK-29)?
