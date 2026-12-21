# Prüfbericht: Bedienung aufräumen (`bedienung-aufraeumen`)

Stand: 21.12.2026, T-4 (Durchlauf 1). Vorbereitet vom engineer, von qa zu prüfen. Alle Beispiele sind erfunden.

## 1. Abgleich der Zitate (AK-23)

Geprüft wurden alle Oberflächentexte, die `docs/betrieb/*.md` und `README.md` in „…“ zitieren, gegen
`skillshield-ui/src/main/java/de/skillshield/ui/logik/Texte.java` (und `Rueckfrage.java` für die Rückfragen).
Dokumentierte Zahlen in Beispielen (zum Beispiel „212 Einheiten“) stehen für die Formatierer; geprüft wurde der feste
Wortlaut. Vollständigkeit: Die Tabellen nennen alle Zitate der geänderten Texte dieses Features einzeln. Die
unveränderten Zitate in `dateien-anleitung.md` (Ablehnungen, Rückfragen) sind in einer Zeile je Gruppe aufgeführt; sie
decken auch die bestehenden Dokumenttests (`DateiAnleitungTest`, `PdfDokumenteTest`, `BildGrenzenDokumenteTest`,
`TexterkennungAnleitungTest`).

### 1.1 Texte, die dieses Feature geändert oder neu eingeführt hat

| Zitat | Datei:Zeile | Konstante |
|-------|-------------|-----------|
| Kein Profil geladen (optional) | `profil-anleitung.md:29-30`, `:328` | `PROFIL_KEIN` |
| Kein Tresor eingerichtet (optional) | `tresor-anleitung.md:121`, `:152`, `:301` | `TRESOR_KEIN` |
| Keine eigenen Begriffe angewendet (optional) | `eigene-begriffe-anleitung.md:216`, `:224` | `BEGRIFFE_KEIN_TRESOR_STATUS` |
| Der Tresor bewahrt Ihre gemerkten eigenen Begriffe verschlüsselt auf diesem Rechner auf. | `tresor-anleitung.md:180-181` | `TRESOR_ZWECK` |
| Fehler:  (Kennzeichen vor der Meldung im Formular) | `tresor-anleitung.md:180` | `KENNZEICHEN_FEHLER` |
| Der Tresor wurde nicht gespeichert, es wurde nichts verändert. Prüfen Sie Schreibrechte und freien Speicherplatz im Ordner für Anwendungsdaten Ihres Benutzerkontos oder fragen Sie die IT-Betreuung. Das Programm bleibt benutzbar, auch ohne Tresor. | `tresor-anleitung.md:176` | `TRESOR_NICHT_GESPEICHERT` |
| Der Tresor wurde nicht gespeichert, es wurde nichts verändert. … | `eigene-begriffe-anleitung.md:300` | `TRESOR_NICHT_GESPEICHERT` (Anfang) |
| Der Tresor wurde nicht gespeichert | `tresor-anleitung.md:207` | `TRESOR_NICHT_GESPEICHERT` (Anfang) |
| Das Passwort wurde nicht geändert, das bisherige gilt weiter | `tresor-anleitung.md:177`, `:207-208` | `PASSWORT_NICHT_GEAENDERT` |
| Der Tresor wurde nicht eingerichtet. | `tresor-anleitung.md:175`, `eigene-begriffe-anleitung.md:232` | `TRESOR_NICHT_EINGERICHTET_MELDUNG` |
| Nichts gemerkt. | `tresor-anleitung.md:175`, `eigene-begriffe-anleitung.md:275`, `:301`, `erste-schritte.md:84` | `NICHTS_GEMERKT` |
| Scan ohne eigene Begriffe. | `eigene-begriffe-anleitung.md:218`, `:277`, `erste-schritte.md:83` | `SCAN_OHNE_BEGRIFFE` (unverändert) |
| Zweck der Hinweise der Bereiche 2 bis 4 und Dateihinweis je Format (sinngemäß, nicht wörtlich zitiert) | `erste-schritte.md:28-40`, `:62`, `dateien-anleitung.md:16` | `HINWEIS_ERKENNUNG`, `HINWEIS_VOR_KOPIEREN`, `HINWEIS_ZUORDNUNG`, `HINWEIS_DATEI_TEXT`, `HINWEIS_DATEI_PDF`, `HINWEIS_DATEI_BILD` |
| Eigene Begriffe werden nicht angewendet: (mit Grund) | `eigene-begriffe-anleitung.md:215-216`, `:225-228` | `BEGRIFFE_NICHT_ANGEWENDET` mit `BEGRIFFE_GRUND_*` (unverändert) |
| Eigene Begriffe: n | `eigene-begriffe-anleitung.md:217`, `:223` | `begriffeAngewendet(int)` |

### 1.2 Übrige Zitate in den Anleitungen (unverändert, gegen `Texte` abgeglichen)

| Zitat | Datei:Zeile | Konstante |
|-------|-------------|-----------|
| Tresor … | `erste-schritte.md:19`, `tresor-anleitung.md:63`, `:115`, `:184` | `TRESOR_KNOPF` |
| Begriff merken … / Eigene Begriffe … | `tresor-anleitung.md:63-64`, `eigene-begriffe-anleitung.md:9`, `:27`, `:45`, `:257-258` | `BEGRIFF_MERKEN_KNOPF`, `BEGRIFFE_KNOPF` |
| Entsperren | `erste-schritte.md:21`, `tresor-anleitung.md:49` | `TRESOR_ENTSPERREN_KNOPF` |
| Ohne Tresor fortfahren | `erste-schritte.md:22`, `tresor-anleitung.md:49-52`, `:108` | `OHNE_TRESOR_FORTFAHREN` |
| Tresor einrichten / Tresor entsperren / Passwort ändern / Tresor zurücksetzen | `tresor-anleitung.md:63`, `:184-186` | `TRESOR_EINRICHTEN`, `TRESOR_ENTSPERREN_TITEL`, `TRESOR_PASSWORT_AENDERN`, `TRESOR_ZURUECKSETZEN` |
| Tresor einrichten … / Tresor entsperren … / Passwort ändern … / Tresor zurücksetzen … | `tresor-anleitung.md:121-125`, `:187-188` | `MENUE_EINRICHTEN`, `MENUE_ENTSPERREN`, `MENUE_PASSWORT_AENDERN`, `MENUE_ZURUECKSETZEN` |
| Tresor gesperrt / Tresor entsperrt / Tresordatei nicht lesbar / Ohne Tresor fortgefahren | `tresor-anleitung.md:69`, `:109`, `:122-125`, `:153-156` | `TRESOR_GESPERRT`, `TRESOR_ENTSPERRT`, `TRESOR_NICHT_LESBAR_STATUS`, `TRESOR_OHNE_FORTGEFAHREN` |
| Tresor (Titel bei nicht lesbarer Datei) | `tresor-anleitung.md:186` | `TRESOR_TITEL` |
| Passwort / Passwort wiederholen / Bisheriges Passwort / Neues Passwort / Neues Passwort wiederholen | `tresor-anleitung.md:186-187` | `FELD_PASSWORT`, `FELD_WIEDERHOLUNG`, `FELD_BISHERIGES`, `FELD_NEUES`, `FELD_NEUES_WIEDERHOLUNG` |
| Bitte warten … | `tresor-anleitung.md:58` | `BITTE_WARTEN` |
| Das Passwort ist zu kurz / zu lang, Bitte ein Passwort eingeben, Die Wiederholung stimmt nicht … | `tresor-anleitung.md:167-170` | `PASSWORT_ZU_KURZ`, `PASSWORT_ZU_LANG`, `PASSWORT_LEER`, `WIEDERHOLUNG_ABWEICHEND` |
| Passwort falsch oder Tresordatei verändert. | `tresor-anleitung.md:93`, `:171`, `:208`, `erste-schritte.md:80` | `PASSWORT_FALSCH` |
| Tresordatei nicht lesbar. | `tresor-anleitung.md:172`, `erste-schritte.md:81` | `TRESOR_NICHT_LESBAR` |
| Tresor wurde verändert, bitte neu entsperren. | `tresor-anleitung.md:173`, `eigene-begriffe-anleitung.md:300` | `TRESOR_VERAENDERT` |
| Tresordatei nicht mehr vorhanden. Bitte den Dialog schließen und den Tresor neu einrichten. | `tresor-anleitung.md:174` | `TRESOR_NICHT_MEHR_VORHANDEN` |
| Tresor zurücksetzen? Der gesamte bisherige Inhalt … | `tresor-anleitung.md:178` | `TRESOR_ZURUECKSETZEN_FRAGE` |
| Dieser Begriff wird ab dem nächsten Scan in jedem Text ersetzt. Bitte die Art wählen. | `eigene-begriffe-anleitung.md:28` | `HINWEIS_BEGRIFF_MERKEN` |
| Begriff merken / Merken / Eigene Begriffe / Entfernen … / Schließen / Begriff entfernen / Entfernen | `eigene-begriffe-anleitung.md:28-30`, `:259-266` | `TITEL_BEGRIFF_MERKEN`, `MERKEN`, `TITEL_BEGRIFFE`, `ENTFERNEN_KNOPF`, `SCHLIESSEN`, `TITEL_BEGRIFF_ENTFERNEN`, `ENTFERNEN` |
| Den gewählten Begriff entfernen? Er wird ab dem nächsten Scan nicht mehr ersetzt. | `eigene-begriffe-anleitung.md:52-53`, `:265` | `FRAGE_BEGRIFF_ENTFERNEN` |
| Gemerkte Begriffe: 2 / Keine eigenen Begriffe gemerkt | `eigene-begriffe-anleitung.md:46-47`, `:267-268` | `begriffeZahl(int)`, `KEINE_EIGENEN_BEGRIFFE` |
| Begriff gemerkt; er gilt ab dem nächsten Scan. / Begriff entfernt; der Schutz endet ab dem nächsten Scan. | `eigene-begriffe-anleitung.md:62-63`, `:269-270` | `BEGRIFF_GEMERKT`, `BEGRIFF_ENTFERNT` |
| Der Begriff war bereits entfernt. | `eigene-begriffe-anleitung.md:271` | `BEGRIFF_SCHON_ENTFERNT` |
| Bitte zuerst im Text eine Stelle markieren. | `eigene-begriffe-anleitung.md:38`, `:272` | `MARKIERUNG_FEHLT` |
| Kein Begriff gemerkt: (und Gründe) | `eigene-begriffe-anleitung.md:273-274`, `:289-297`, `:308` | `BEGRIFF_ABGELEHNT`, `BEGRIFF_NICHT_AUFGENOMMEN`, `begriffAblehnung(..)` |
| Nichts entfernt. | `eigene-begriffe-anleitung.md:276`, `:301` | `NICHTS_ENTFERNT` |
| Eine Tresor-Handlung läuft. | `eigene-begriffe-anleitung.md:278` | `BEGRIFFE_SPERRE_HANDLUNG` |
| Eigene Begriffe brauchen einen Tresor: … (vier Gründe) und Tresordatei nicht lesbar: … | `eigene-begriffe-anleitung.md:279-283` | `BEGRIFFE_SPERRE_KEIN_TRESOR`, `_GESPERRT`, `_OHNE_TRESOR`, `_TRESORDATEI` |
| Eigene Begriffe nicht lesbar; sie werden nicht verändert. | `eigene-begriffe-anleitung.md:283` | `BEGRIFFE_SPERRE_NICHT_LESBAR` |
| Profil fehlerhaft, Scan gesperrt | `erste-schritte.md:82`, `profil-anleitung.md:331` | `profilFehlerhaft(int, boolean)` (Anfang, unverändert) |
| Profilfehler … / Ohne Profil fortfahren | `erste-schritte.md:82`, `profil-anleitung.md:324`, `:332-334` | `PROFILFEHLER`, `OHNE_PROFIL_FORTFAHREN` |
| weitere Fehler nicht aufgeführt | `profil-anleitung.md:165` | `profilFehlerliste(..)` |
| Scannen / Markierung als Fund hinzufügen / Für KI kopieren / Zurückübersetzen | `erste-schritte.md:31-34`, `README.md:284-293`, `dateien-anleitung.md:17`, `:103`, `:105` | `SCANNEN`, `MARKIERUNG_HINZUFUEGEN`, `FUER_KI_KOPIEREN`, `ZURUECKUEBERSETZEN` |
| Rückübersetzten Text kopieren | `README.md:292` | `ERGEBNIS_KOPIEREN_SCHALTFLAECHE` |
| Nicht zurückübersetzt | `erste-schritte.md:85`, `dateien-anleitung.md:208`, `README.md:409` | `NICHT_ZURUECKUEBERSETZT` |
| Der Text ist zu lang (höchstens 1.000.000 Zeichen). Es wurde nicht gescannt. | `erste-schritte.md:86` | `zuLang(int)` |
| Erneut versuchen / Trotzdem beenden / konnte nicht geleert werden | `README.md:423` | `ERNEUT_VERSUCHEN`, `TROTZDEM_BEENDEN`, `ZWISCHENABLAGE_NICHT_GELEERT` (Teilsatz) |
| SkillShield (Fenstertitel) | `README.md:136` | `FENSTERTITEL` |
| Datei öffnen … / Datei speichern … / Datei zurückübersetzen … | `dateien-anleitung.md:15`, `:18`, `:100`, `:103`, `:206-207`, `:272` | `DATEI_OEFFNEN`, `DATEI_SPEICHERN`, `DATEI_ZURUECKUEBERSETZEN` |
| Datei geladen: Word-Dokument, 212 Einheiten / Datei geladen: PDF-Dokument, 12 Seiten | `dateien-anleitung.md:16`, `:61` | `dateiGeladen(..)` |
| Datei gespeichert (3 Stellen ersetzt). Die Originaldatei ist unverändert. | `dateien-anleitung.md:18` | `dateiGespeichert(int)` |
| Texterkennung läuft … | `dateien-anleitung.md:100` | `TEXTERKENNUNG_LAEUFT` |
| Rückfragen (Eingabefeld ersetzen, ohne Fund speichern, Datei existiert, PDF nicht übernommen, Texterkennung, Klartext speichern) | `dateien-anleitung.md:23`, `:25`, `:27`, `:67`, `:103`, `:209` | `Rueckfrage.EINGABE_ERSETZEN`, `OHNE_ERSETZUNG_SPEICHERN`, `ZIEL_ERSETZEN`, `PDF_NICHT_UEBERNOMMEN` (über `pdfNichtUebernommenFrage`), `TEXTERKENNUNG`, `KLARTEXT_SPEICHERN` |
| Ablehnungen und Wege (Format, Größe, Zeichensatz, Passwortschutz, Makros, Kommentare, Änderungen, Bilder, Formeln, nicht ersetzbar, Ziel, Schreibfehler, PDF, Bild, Texterkennung) | `dateien-anleitung.md:71-73`, `:134-170`, `:304`, `:440`, `:460`, `:474`, `:478` | `ablehnung(..)`, `bildAblehnung(..)` (unverändert) |

### 1.3 Ergebnis des Abgleichs

Zeilenzahlen geprüft am Stand dieses Berichts. Gefundene Abweichungen und ihre Berichtigung:

| Nr. | Fundstelle | Befund | Berichtigung |
|-----|------------|--------|--------------|
| Z-1 | `tresor-anleitung.md:207-208` (Abschnitt 13, Netzlaufwerk) | Das Zitat „das bisherige Passwort gilt weiter“ gibt es als Text der Oberfläche nicht; der Zusatz heißt „Das Passwort wurde nicht geändert, das bisherige gilt weiter.“ (`PASSWORT_NICHT_GEAENDERT`). | Berichtigt auf „Das Passwort wurde nicht geändert, das bisherige gilt weiter“. |

Keine weitere Abweichung. Zur Einordnung:

- `erste-schritte.md` hat nach T-3 und diesem Abgleich die Grenze von 900 Wörtern eingehalten (geprüft von
  `ErsteSchritteTest`).
- `eigene-begriffe-anleitung.md:279` zitiert `BEGRIFFE_SPERRE_KEIN_TRESOR`: Der Text wird im Programm noch gebraucht
  (`Begriffsbedienung.sperrgrund`, `Sitzung`), auch wenn ohne Tresordatei die Funktionen bedienbar sind. Kein toter Text.
- `README.md:158` („SkillShield benötigt eine grafische Oberfläche.“) und die Meldungen des Builds (`README.md:70-72`)
  stehen nicht in `Texte`, sondern in `SkillShieldApp` und in den Build-Regeln. Sie gehören nicht zur Oberfläche und
  sind nicht Teil dieses Features.
- `sichtpruefung.md` (oberflaeche-mvp) wurde in T-4 angepasst: kein Startdialog ohne Tresordatei, die drei
  Startzeilen und die Dauerhinweise in S-4, Dateihinweis in S-4, S-14 ohne „Ohne Tresor fortfahren“ als Pflichtweg und
  neuer Punkt S-19 „Begriff merken ohne Tresor“. Der Kopf („Überholt“, `pruefbericht.md`) und S-14 bleiben für
  `DokumenteWiderspruchsfreiTest` unverändert.

## 2. Abnahme am Fehlerbild (AK-25, ohne Bildschirm)

Test: `skillshield-app/src/test/java/de/skillshield/app/BedienungAufraeumenAbnahmeTest.java`. Der Benutzerordner ist ein
`@TempDir` ohne `AppData`, die Ablage `TresorAblage.imOrdner(<heim>/AppData/Local/SkillShield)`, der Zusammenbau läuft
über `SkillShieldApp.bauen`, die Dialoge sind eine Attrappe, die Zwischenablage ist lokal.

| Schritt (AK-25) | Beleg im Test |
|-----------------|---------------|
| (1) kein Dialog beim Start, Statuszeilen nach AK-20 | `panel.tresorStart()`: kein `tresorDialog`, keine Startart, Zustand `KEIN_TRESOR`, drei Statuszeilen wortgleich zu `PROFIL_KEIN`, `TRESOR_KEIN`, `BEGRIFFE_KEIN_TRESOR_STATUS` mit „optional“ |
| (2) Text scannen, kopieren, Hinweise | Referenz-Ticket gescannt (Fundliste gleich `TextScanner.standard()`, kein Anhang „Scan ohne eigene Begriffe.“), „Für KI kopieren“ in eine Test-Zwischenablage, Hinweise der Bereiche 2 bis 4 sichtbar und wortgleich, Dateihinweis unsichtbar |
| (3) „Begriff merken …“ öffnet „Tresor einrichten“ | `tresorDialog(EINRICHTEN)` wird angefragt |
| (4) Speichern schlägt fehl | `einrichten` liefert `TRESOR_NICHT_GESPEICHERT` (kein `AppData\Local`) |
| (5) Abbrechen | Zustand `KEIN_TRESOR`, Meldung `TRESOR_NICHT_EINGERICHTET_MELDUNG + NICHTS_GEMERKT`, kein Dialog „Begriff merken“, Fundliste unverändert, unter `<heim>` weder Datei noch Ordner; dasselbe für „Eigene Begriffe …“ (keine Liste) |
| (6) Datei laden | `.txt`: Hinweis `HINWEIS_DATEI_TEXT` sichtbar, nach „Zurücksetzen“ unsichtbar; Prüf-PDF (Baukasten `PdfBaukasten` aus dem Testbaum von io): `HINWEIS_DATEI_PDF` sichtbar. Bild: Beleg durch den Sitzungstest mit Bild-Attrappe aus T-1 (`SitzungBildTest`), kein Tess4J in diesem Test |

Abweichung vom Plan: Der Plan nennt für die Prüf-PDF `Minidokument`. Die Klasse `Minidokument` in app baut nur Word- und
Excel-Dateien; die Prüf-PDF kommt wie in `SitzungPdfTest` aus `PdfBaukasten` (Testbaum von io). Es wird keine
Standard-Schriftzuordnung von PDFBox in der Test-JVM ausgelöst, die Lesestelle ist die des Produkts.

## 3. Nicht geprüft, Sichtprüfung durch den Nutzer

Ohne Bildschirm bleibt offen (Plan Abschnitt 9, A-3):

- **AK-8 und AK-19 d bei 125 % und 150 % Skalierung:** nicht geprüft, Sichtprüfung durch den Nutzer. Gemessen ist nur
  100 % (Layout mit FlatLaf ohne Fenster). Weg: `SkillShield.cmd` mit Windows-Skalierung 125 % und 150 %, Fenster auf
  Mindestbreite, je ein Beispiel für Text/Office, PDF und Bild laden; „Begriff merken …“ ohne Tresor auf einem Rechner,
  auf dem das Speichern scheitert (oder mit schreibgeschütztem Ordner), dann die Meldung ansehen.
- **AK-25 Punkt 4 („ohne Suchen als Ursache erkennbar“):** nicht geprüft, Sichtprüfung durch den Nutzer. Der Test belegt
  den Wortlaut und das Verhalten, nicht, wie die Meldung auf dem Bildschirm wirkt.
- **Sichtprüfung `oberflaeche-mvp/sichtpruefung.md`** mit den geänderten Texten (S-1, S-4, S-14, neu S-19): nicht
  geprüft, Sichtprüfung durch den Nutzer.
- **Bildschirm-Szenarien** (`Szenarien`, `HauptprobeIT`): kompiliert, nicht gelaufen. Kein PASS für AK-10 und AK-25 am
  Bildschirm.
- **Bild als Quelle** in der Abnahme: nur über den Sitzungstest mit der Attrappe (T-1), nicht mit echter Texterkennung.
- **Voller Lauf** (`mvn verify`, Wächtertests, `git diff --stat` für AK-24): macht qa.
