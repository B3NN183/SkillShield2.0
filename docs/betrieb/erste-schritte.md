# Erste Schritte mit SkillShield

SkillShield ersetzt vertrauliche Angaben in einem Text durch Platzhalter, bevor Sie ihn an eine KI (künstliche Intelligenz) geben. Alle Beispiele sind erfunden.

## Voraussetzungen

- Windows. Linux wird nicht unterstützt.
- Java 21 oder neuer. Die JRE (die Laufzeit ohne Entwicklerwerkzeuge) genügt. Installieren Sie sie mit: `winget install EclipseAdoptium.Temurin.21.JRE`
- Ein Bildschirm. Eine Netzverbindung brauchen Sie nicht.
- Der Programmordner liegt auf Ihrem Rechner, nicht in einem synchronisierten Ordner, möglichst nicht auf einer Netzfreigabe.
- Das Programm schreibt nur den Tresor (`%LOCALAPPDATA%\SkillShield`) und Dateien, die Sie wählen. Beim Speichern liegt kurz eine Zwischendatei daneben.

## Start

Doppelklicken Sie `SkillShield.cmd`. Dann öffnet sich das Fenster „SkillShield“. Fehlt Java 21, erklärt ein Textfenster, wie Sie es installieren. Zeigt Windows eine Sicherheitswarnung, fragen Sie Ihren Ansprechpartner.

## Tresor beim Start

Beim Start fragt ein Fenster nach dem Tresor. Der Tresor merkt sich Ihre eigenen Begriffe. Ihre Texte speichert er nie.

- „Tresor einrichten“: Sie wählen ein Passwort mit mindestens 12 Zeichen. Bei jedem Start geben Sie es ein.
- „Ohne Tresor fortfahren“ (oder Esc): Das Programm läuft ohne eigene Begriffe und schreibt nichts.

Vergessen Sie das Passwort, sind die gemerkten Begriffe verloren. Es gibt keine Wiederherstellung. Der Tresor sperrt sich nicht von selbst.

## Die fünf Schritte

Das Programm ersetzt zum Beispiel E-Mail-Adressen, IP-Adressen (Nummern von Rechnern im Netz), Servernamen, Pfade, Webadressen, Passwörter mit Stichwort davor und Telefonnummern mit Stichwort (zum Beispiel Tel.) oder mit +49 oder 0049. Dazu kommen Namen nach Anrede oder Stichwort (zum Beispiel Herr, Melder:).

1. Text einfügen: Fügen Sie den Text mit Strg+V in das große Feld ein.
2. Scannen: Wählen Sie „Scannen“ (Strg+Enter).
3. Funde prüfen: Ein angewählter Fund wird ersetzt. Fehlt eine Stelle, markieren Sie sie und wählen „Markierung als Fund hinzufügen“ (Strg+M).
4. Für KI kopieren: Lesen Sie zuerst den Text für die KI und gehen Sie die Prüfliste durch. Dann wählen Sie „Für KI kopieren“.
5. Antwort zurückübersetzen: Fügen Sie die Antwort der KI unten ein und wählen Sie „Zurückübersetzen“.

Beispiel: `Server 192.0.2.58 antwortet nicht.` → `Server [[IP_1]] antwortet nicht.`

Beispiel: `Tel.: 23125 123` → `Tel.: [[TELEFON_1]]`

Beispiel: `Melder: Anna Beispielfrau` → `Melder: [[NAME_1]]`

Beim Beenden leert das Programm die Zwischenablage.

## Was das Programm nicht für Sie erledigt

Bei Oracle-Aufrufen (etwa `sqlplus`) bleibt das Passwort teils stehen. Prüfen Sie solche Zeilen selbst. Liste: Profil-Anleitung, Punkt Oracle-Aufrufe.

Das Programm erkennt nicht alles. Diese Dinge bleiben stehen, wenn Sie sie nicht von Hand markieren:

1. **Namen von Personen ohne Anrede oder Stichwort davor** (zum Beispiel im Fließtext).
   Beispiel: `Anna Beispielfrau hat sich ausgesperrt.` → `Anna Beispielfrau hat sich ausgesperrt.`
2. **Telefon-, Fax- und Mobilnummern ohne Stichwort davor** und ohne +49 oder 0049, auch mit einem Wort zwischen Stichwort und Nummer.
   Beispiel: `Den Kollegen erreichen Sie über 23125 123.` → `Den Kollegen erreichen Sie über 23125 123.`
3. **Postanschriften, Geburtsdaten, Arzt-, Patienten- und Praxisnamen, ICD-10-Codes (Diagnoseschlüssel).**
   Beispiel: `Berta Muster, geboren am 14.03.1958, Diagnose J45.0.` → `Berta Muster, geboren am 14.03.1958, Diagnose J45.0.`
4. **Passwörter ohne Stichwort davor** und solche nur aus Buchstaben oder nur aus Ziffern.
   Beispiel: `Für den Dienst gilt jetzt Kaffeetasse47.` → `Für den Dienst gilt jetzt Kaffeetasse47.`
5. **Derselbe Wert an einer zweiten Stelle** ohne Stichwort. Von Hand markiert wird dagegen jedes Vorkommen.
   Beispiel: `Passwort: Kaffeetasse47! Später wieder Kaffeetasse47! eingegeben.` → `Passwort: [[PASSWORT_1]] Später wieder Kaffeetasse47! eingegeben.`
6. **Konten, Rollen, Gruppen, Datenbankobjekte und Servernamen** ohne internes Suffix: nur mit Profil oder gemerkten Begriffen. Ein Profil ist eine Textdatei Ihres Administrators. Benutzerkennungen in Verbindungen (`User Id=`) werden ohne Profil nie ersetzt.
   Beispiel: `Verbindung: Server=db01.kvbsp.local;Database=Demo;User Id=svc_demo` → `Verbindung: Server=[[HOST_1]];Database=[[DBDIENST_2]];User Id=svc_demo`
7. **PDF-Dateien und Screenshots** werden nicht bearbeitet. Word-, Excel- und Textdateien: siehe `Anleitung-Dateien.txt`.
8. **Der Zwischenablageverlauf von Windows (Win+V)** wird nicht geleert. Der Tresor sperrt nicht von selbst.
9. **Nur Windows.**

## Prüfliste vor dem Weitergeben

Beantworten Sie diese Fragen, bevor Sie „Für KI kopieren“ wählen:

1. Habe ich den ganzen Text für die KI gelesen?
2. Stehen noch Namen von Personen darin, auch ohne Anrede oder Stichwort davor?
3. Stehen noch Telefonnummern darin, die ohne Stichwort davor stehen?
4. Stehen Passwörter, Zugangsdaten oder Schlüssel darin, auch ohne Stichwort davor?
5. Kommt ein ersetzter Wert an anderer Stelle noch einmal im Klartext vor?
6. Ist eine Rufnummer, Anschrift oder Kennung dabei, die nur ich kenne?
7. Darf dieser Text überhaupt an die KI gegeben werden?

## Häufige Meldungen

- „Passwort falsch oder Tresordatei verändert.“ Das Passwort stimmt nicht, oder die Datei wurde verändert. Tippen Sie das Passwort neu.
- „Tresordatei nicht lesbar.“ Die Datei ist beschädigt. Das Programm läuft ohne Tresor weiter. Fragen Sie Ihren Ansprechpartner.
- „Profil fehlerhaft, Scan gesperrt“: Die Profildatei hat einen Fehler. Wählen Sie „Profilfehler …“ und geben Sie die Meldung weiter. Mit „Ohne Profil fortfahren“ scannen Sie trotzdem.
- „Scan ohne eigene Begriffe.“ Der Tresor ist nicht entsperrt. Entsperren Sie ihn und scannen Sie neu.
- „Nichts gemerkt.“ Der Begriff wurde nicht im Tresor gespeichert. Der Grund steht davor in der Meldung.
- „Nicht zurückübersetzt“: Die Antwort der KI enthält Platzhalter, die das Programm nicht kennt. Prüfen Sie den Text selbst.
- „Der Text ist zu lang (höchstens 1.000.000 Zeichen). Es wurde nicht gescannt.“ Der Text hat zu viele Zeichen. Teilen Sie ihn in kleinere Stücke.

## Fragen

Bei Fragen oder wenn etwas nicht erkannt wurde, wenden Sie sich an: [Name oder Postfach des Ansprechpartners hier eintragen]. Schicken Sie nie den Originaltext mit.

Weitere Anleitungen liegen im Ordner: `Anleitung-Tresor.txt`, `Anleitung-Eigene-Begriffe.txt`, `Anleitung-Dateien.txt` und `Anleitung-Profil-fuer-Administratoren.txt` (für Administratoren).
