# Eigene Begriffe: Anleitung für Anwenderinnen und Anwender

Stand: Feature `eigene-begriffe`. Alle Namen und Beispiele in diesem Dokument sind erfunden (`ArvisPro`, `SRV-APP07`,
`svc_abr_export` und andere). Diese Anleitung gehört zum Quelltext und wird nicht mit dem Programm ausgeliefert.

## 1. Was „Begriff merken“ tut

Manche Wörter erkennt SkillShield nicht von selbst: der Name eines Programms, eines Servers, eines Dienstkontos oder
eines Projekts. Bisher mussten Sie solche Wörter in jedem Text von Hand markieren. Mit **„Begriff merken …“** sagen Sie
SkillShield **einmal**: Dieses Wort ist ein Name. Danach wird es **in jedem weiteren Text** automatisch als Vorschlag
ersetzt, zum Beispiel durch `[[PROGRAMM_1]]` oder `[[HOST_2]]`.

- Sie wählen beim Merken die **Art** des Wortes (Programm, Server, Konto, Projekt, Sonstiger Begriff). Der Platzhalter
  zeigt die Art, der Satz bleibt lesbar: `Der Server SRV-APP07 antwortet nicht` wird zu
  `Der Server [[HOST_1]] antwortet nicht`.
- Die Rückübersetzung funktioniert wie bei allen anderen Funden. Aus `[[HOST_1]]` wird in der Antwort der KI wieder das
  ursprüngliche Wort.
- Wie bei jedem Fund entscheiden Sie: In der Fundtabelle können Sie jeden Vorschlag an- oder abwählen. Ersetzt wird nur,
  was Sie übergeben. Ein abgewählter Fund entfernt den Begriff **nicht** aus dem Tresor.

## 2. Merken, ansehen, entfernen

### Merken

1. Text einfügen und **Scannen**. „Begriff merken“ ist erst nach einem Scan möglich.
2. Im Eingabefeld das Wort **markieren**, so wie bei „Markierung als Fund hinzufügen“.
3. Den Knopf **„Begriff merken …“** drücken, oder das Tastenkürzel **Alt+B**.
4. Im Dialog **„Begriff merken“** steht das Wort als Text, dazu der Hinweis: „Dieser Begriff wird ab dem nächsten Scan in
   jedem Text ersetzt. Bitte die Art wählen.“ Wählen Sie die Art in der Liste. Es ist **keine Art vorgewählt**; der Knopf
   **„Merken“** wird erst nach der Wahl bedienbar.
5. **„Merken“** schützt die markierte Stelle sofort im aktuellen Text (wie eine Markierung von Hand) und speichert das Wort
   im Tresor. **„Abbrechen“** und **Esc** ändern nichts.

Zur Wahl stehen immer: Programm, Server, Konto, Projekt und Sonstiger Begriff. Ist ein Admin-Profil geladen, kommen die
Typen des Profils dazu (mit den Namen aus dem Profil, ohne Doppelte). Neue Arten gibt es nur durch eine Änderung des
Programms, nicht durch Eingabe.

Bei leerer Markierung öffnet sich kein Dialog, nichts wird gespeichert, und SkillShield meldet: „Bitte zuerst im Text
eine Stelle markieren.“ Ein Wort, das schon gemerkt ist (auch in anderer Schreibweise), wird abgelehnt
und nicht doppelt gespeichert; die Art ändert sich dadurch nicht. Wer die Art ändern will, entfernt den Begriff und merkt
ihn neu.

### Ansehen

Der Knopf **„Eigene Begriffe …“** in der zweiten Zeile der Statuszeile, oder das Tastenkürzel **Alt+G**, öffnet die
Liste. Sie zeigt jeden gemerkten Begriff mit seiner Art als reinen Text und darüber die Zahl, zum Beispiel
„Gemerkte Begriffe: 2“. Ohne Begriffe steht dort „Keine eigenen Begriffe gemerkt“. Das Öffnen und Schließen der Liste
schreibt nichts. Beim Öffnen liest SkillShield den Tresor neu; Änderungen eines zweiten Programms sind dann sichtbar.

### Entfernen

In der Liste den Begriff auswählen und **„Entfernen …“** drücken. Es erscheint eine Rückfrage: „Den gewählten Begriff
entfernen? Er wird ab dem nächsten Scan nicht mehr ersetzt.“ Die Vorgabe ist **„Abbrechen“**; erst „Entfernen“ entfernt
den Begriff. Ist der letzte Begriff entfernt, bleibt der Eintrag im Tresor bestehen, nur ohne Begriffe. Ein falsch
gemerkter Begriff lässt sich auf diesem Weg zurücknehmen.

Alles geht auch **ohne Maus**: Tab, Pfeiltasten, Enter, Esc, Alt+B und Alt+G.

## 3. Wirkung: ab dem nächsten Scan

- Der Begriff wirkt **ab dem nächsten Scan**. Der aktuelle Scan ändert sich beim Merken und beim Entfernen nicht (nur die
  markierte Stelle wird beim Merken sofort wie von Hand geschützt). Nach dem Merken meldet SkillShield: „Begriff gemerkt;
  er gilt ab dem nächsten Scan.“ Nach dem Entfernen: „Begriff entfernt; der Schutz endet ab dem nächsten Scan.“
- Ein **Neustart** ist nicht nötig. Nach einem Programmstart gelten die Begriffe wieder, sobald Sie den Tresor
  **entsperrt** haben, und zwar ab dem nächsten Scan danach.
- **Ein Begriff je Wort, die Schreibweise ist egal.** `ArvisPro`, `arvispro` und `ARVISPRO` sind für die Erkennung
  dasselbe Wort; es gibt nur einen Eintrag. Im Text bekommt aber jede Schreibweise ihren eigenen Platzhalter
  (`[[PROGRAMM_1]]` und `[[PROGRAMM_2]]`), und die Rückübersetzung stellt jede Schreibweise genau wieder her.
- Gleiche Schreibweise an zwei Stellen ergibt zwei Funde mit **demselben** Platzhalter.
- Die Platzhalternummern zählen über alle Arten hinweg in der Reihenfolge der Stellen im Text. Welche Nummer ein Wort
  bekommt, hängt also vom Text ab (im ersten Beispiel unten ist es `[[PROGRAMM_1]]`, in einem Text mit anderen Funden
  davor eine höhere Nummer).
- Es wird **nur das ganze Wort** ersetzt. Alles andere im Satz bleibt unverändert. Versionsnummern, Datumsangaben,
  Ticketnummern und Fachbegriffe werden von Ihren Begriffen nicht getroffen, solange Sie sie nicht selbst als Begriff
  gemerkt haben.

## 4. Welche Begriffe möglich sind

Ein Begriff ist **ein einzelnes ganzes Wort**:

- **3 bis 128 Zeichen** lang;
- **mindestens ein Buchstabe** (reine Zahlen wie `48213` oder `2026` sind kein Begriff, weil sie Ticketnummern und
  Jahreszahlen träfen);
- erlaubte Zeichen sind Buchstaben (auch Umlaute und `ß`), Ziffern, der Unterstrich `_` und der Bindestrich `-`;
- **kein Bindestrich am Anfang oder Ende**;
- **keine Wortgruppen**: Leerzeichen im Begriff sind nicht möglich (siehe G-1);
- die Markierung muss im Text ein **ganzes Wort** sein. Ein Wortteil wird abgelehnt (`Arvis` in `ArvisPro`).

Leerraum vor oder hinter der Markierung (auch ein Zeilenumbruch) wird abgeschnitten, gespeichert wird das Wort. Es dürfen
**höchstens 500 Begriffe** gemerkt sein.

Gültige Beispiele: `ArvisPro`, `SRV-APP07`, `svc_abr_export`, `Abc`, `Größenordnung`.

Bei einer Ablehnung der Markierung, **bevor** der Dialog erscheint, zeigt SkillShield einen Hinweis in Worten. Der
Hinweis nennt den Begriff nie; es wird nichts gespeichert und nichts markiert. (Anders ist es, wenn Sie im Dialog schon
eine Art gewählt haben; siehe Abschnitt 9.) Die Beispiele unten sind so geschrieben, dass der Test des Projekts sie prüft: Jedes
Beispiel nennt oben die Ablehnung (`erwartet`), die markierte Stelle (`markiert`) und darunter den Text.

Zwei Zeichen (`Ab`) sind zu kurz:

```begriff-fehler
# erwartet: ZU_KURZ
# markiert: Ab
Das Kürzel Ab steht in diesem Satz.
```

Mehr als ein Wort (`Arvis Pro`, `Version 4`) geht nicht:

```begriff-fehler
# erwartet: MEHRERE_WOERTER
# markiert: Arvis Pro
Das Programm Arvis Pro startet nicht.
```

```begriff-fehler
# erwartet: MEHRERE_WOERTER
# markiert: Version 4
Seit Version 4 startet der Dienst nicht.
```

Ein Punkt, ein Schrägstrich oder ein anderes Zeichen, das nicht zu einem Wort gehört (`ArvisPro.exe`):

```begriff-fehler
# erwartet: UNZULAESSIGES_ZEICHEN
# markiert: ArvisPro.exe
Die Datei ArvisPro.exe startet nicht.
```

Nur Ziffern (`48213`) oder nur `-` und `_` ohne Buchstaben:

```begriff-fehler
# erwartet: KEIN_BUCHSTABE
# markiert: 48213
Zum Ticket 48213 gibt es eine Rückfrage.
```

Ein Bindestrich am Rand (`-ArvisPro`):

```begriff-fehler
# erwartet: BINDESTRICH_AM_RAND
# markiert: -ArvisPro
Das Programm -ArvisPro startet nicht.
```

Ein Wortteil (`Arvis` in `ArvisPro`):

```begriff-fehler
# erwartet: WORTTEIL
# markiert: Arvis
Das Programm ArvisPro startet nicht.
```

Ein schon gemerktes Wort (hier ist `ArvisPro` bereits gemerkt, die Schreibweise ist egal):

```begriff-fehler
# erwartet: BEREITS_GEMERKT
# gemerkt: ArvisPro
# markiert: arvispro
Das Programm arvispro startet nicht.
```

Ein Wort mit mehr als 128 Zeichen ist zu lang, und bei 500 gemerkten Begriffen wird der 501. abgelehnt; diese beiden
Ablehnungen sind in den Tests des Projekts geprüft und hier nicht ausgeschrieben.

## 5. Beispiel mit erfundenen Namen

Sie haben `ArvisPro` als Programm und `SRV-APP07` als Server gemerkt, in dieser Reihenfolge. Im Tresor liegt dann ein
Eintrag mit diesem Inhalt (Sie sehen und bearbeiten ihn nie von Hand; er steht hier nur zur Erklärung):

```begriffe
profil-version = 1
profil-name = Eigene Begriffe
[HOST]
anzeige = Server
stufe = sicher
schreibweise = egal
wort = SRV-APP07
[PROGRAMM]
anzeige = Programm
stufe = sicher
schreibweise = egal
wort = ArvisPro
```

Alle Funde aus gemerkten Begriffen sind **sicher** (die Schreibweise ist egal). Ein späterer Text:

> Seit dem Update auf Version 4.2 von ArvisPro kann der Dienst auf SRV-APP07 nicht starten.

wird für die KI zu:

> Seit dem Update auf Version 4.2 von [[PROGRAMM_1]] kann der Dienst auf [[HOST_2]] nicht starten.

`Version 4.2` bleibt stehen, es ist kein Begriff. Die Antwort der KI übersetzen Sie wie immer zurück.

## 6. Der Tresor: Passwort, Speicherort, vergessenes Passwort

- Die gemerkten Begriffe liegen **verschlüsselt im Tresor** (Anleitung `tresor-anleitung.md`) und nirgends sonst. Es gibt
  keine Datei mit Begriffen im Klartext, keinen Export und keine Sicherung der Begriffe.
- Sie stehen **nur mit dem Master-Passwort** zur Verfügung. Das Passwort ist **bei jedem Start** einzugeben.
- **Ein vergessenes Passwort bedeutet: Die gemerkten Begriffe sind verloren.** Sie müssen neu gemerkt werden. Es gibt
  keine Wiederherstellung, auch nicht durch die IT-Administration. Setzen Sie den Tresor zurück und merken Sie die
  Begriffe neu.
- Solange der Tresor entsperrt ist, stehen die Begriffe im Arbeitsspeicher (Grenzen G-8 und G-12). Beim Beenden verwirft
  SkillShield sie, soweit Java das erlaubt.
- Die Begriffe gelten nur für Ihr Benutzerkonto auf diesem Rechner. Sie werden nicht geteilt.
- Das **Admin-Profil** `skillshield-profil.txt` bleibt unberührt. Merken und Entfernen ändern es nie, und es ist nie die
  Quelle Ihrer Begriffe.

## 7. Ohne Tresor: der Scan läuft weiter, aber ohne eigene Begriffe

Ist der Tresor gesperrt oder wurde „Ohne Tresor fortfahren“ gewählt, läuft der **Scan wie bisher**.
Er wird nicht gesperrt. Es werden aber **keine eigenen Begriffe angewendet**; Spezialwörter bleiben dann ungeschützt,
bis Sie sie von Hand markieren. Sie erkennen das an zwei Stellen:

1. In der **zweiten Zeile der Statuszeile** steht dauernd der Text „Eigene Begriffe werden nicht angewendet:“ mit dem
   Grund, ohne Tresordatei „Keine eigenen Begriffe angewendet (optional)“. Bei angewendeten Begriffen steht dort
   „Eigene Begriffe: n“ mit der Zahl n (auch 0).
2. Die **Meldung nach jedem Scan** endet dann mit „Scan ohne eigene Begriffe.“ (nicht, solange es keine Tresordatei
   gibt: dann kann auch kein gemerkter Begriff ungeschützt bleiben).

| Anzeige in der zweiten Zeile der Statuszeile | Bedeutung |
|----------------------------------------------|-----------|
| Eigene Begriffe: 2 | Der Tresor ist entsperrt; zwei Begriffe gelten ab dem nächsten Scan. |
| Keine eigenen Begriffe angewendet (optional) | Es gibt keine Tresordatei. Der Scan hat keinen Anhang; „Begriff merken …“ und „Eigene Begriffe …“ führen zum Einrichten. |
| Eigene Begriffe werden nicht angewendet: Tresor gesperrt | Der Tresor ist nicht entsperrt. |
| Eigene Begriffe werden nicht angewendet: ohne Tresor fortgefahren | Sie haben in dieser Sitzung ohne Tresor weitergearbeitet. |
| Eigene Begriffe werden nicht angewendet: Tresordatei nicht lesbar | Die Tresordatei ist beschädigt. |
| Eigene Begriffe werden nicht angewendet: Begriffe nicht lesbar | Der Tresor ist entsperrt, aber sein Eintrag der Begriffe ist beschädigt. |

Ohne Tresordatei öffnen „Begriff merken …“ und „Eigene Begriffe …“ das Formular „Tresor einrichten“. Nach dem Einrichten
geht es mit der Wahl der Art des Begriffs weiter (nie ohne Ihre Wahl) beziehungsweise mit der leeren Liste. Bricht
man das Einrichten ab, meldet das Programm „Der Tresor wurde nicht eingerichtet.“ und merkt nichts.

In den übrigen Fällen sind „Begriff merken …“ und „Eigene Begriffe …“ **nicht bedienbar**; der Hinweis nennt den Grund und den
Weg, zum Beispiel „Tresor entsperren“ über den Knopf „Tresor …“ (Alt+O). Nach dem Entsperren erscheint „Eigene Begriffe: n“,
und die Begriffe gelten ab dem nächsten Scan. Ein beschädigter Eintrag wird nie automatisch repariert, überschrieben oder
gelöscht.

## 8. Der Unterschied zum Admin-Profil

Das Admin-Profil (`profil-anleitung.md`) pflegt die IT von Hand in einer Datei; es gilt für alle, die diese Datei
bekommen. Eigene Begriffe pflegen Sie selbst, nur für Ihr Konto, im Tresor.

- **Das Admin-Profil hat Vorrang.** Steht dasselbe Wort im Profil und unter Ihren Begriffen, gilt der Fund des Profils
  (Art, Quelle, Anzeigename); es entsteht genau ein Fund. Steht es mit verschiedenen Arten in beiden, gilt die Art des
  Profils.
- Eigene Begriffe wirken **nur in Lücken**: Sie ändern nie einen Fund, den SkillShield oder das Profil schon gemacht
  haben, und sie schalten keine Erkennung ab. Sie erweitern den Schutz, sie verringern ihn nie.
- Das Admin-Profil kann Muster und Präfixe. Eigene Begriffe sind nur einzelne ganze Wörter.

## 9. Alle Meldungen

Es gibt genau diese festen Texte. Keiner nennt einen Begriff oder eine Art.

| Text | Wann |
|------|------|
| Begriff merken … | Knopf in der Eingabe (Alt+B). |
| Eigene Begriffe … | Knopf in der zweiten Zeile der Statuszeile (Alt+G). |
| Begriff merken | Titel des Dialogs; der Hauptknopf heißt Merken. |
| Merken | Hauptknopf des Dialogs. |
| Eigene Begriffe | Titel der Liste. |
| Entfernen … | Knopf in der Liste. |
| Schließen | Knopf in der Liste. |
| Begriff entfernen | Titel der Rückfrage vor dem Entfernen. |
| Den gewählten Begriff entfernen? Er wird ab dem nächsten Scan nicht mehr ersetzt. | Die Rückfrage; die Antworten heißen Entfernen und Abbrechen, die Vorgabe ist Abbrechen. |
| Entfernen | Antwort der Rückfrage. |
| Gemerkte Begriffe: 2 | Zahl über der Liste. |
| Keine eigenen Begriffe gemerkt | Die Liste ist leer. |
| Begriff gemerkt; er gilt ab dem nächsten Scan. | Nach dem Merken. |
| Begriff entfernt; der Schutz endet ab dem nächsten Scan. | Nach dem Entfernen. |
| Der Begriff war bereits entfernt. | Ein zweites Programm hat den Begriff schon entfernt. |
| Bitte zuerst im Text eine Stelle markieren. | Es ist nichts markiert. |
| Kein Begriff gemerkt: | Anfang jeder Ablehnung, dahinter der Grund (Tabelle unten). |
| Kein Begriff gemerkt: Der Begriff konnte nicht aufgenommen werden. | Der Eintrag konnte den Begriff nicht aufnehmen (zum Beispiel zu groß). |
| Nichts gemerkt. | Zusatz, wenn das Speichern gescheitert ist. |
| Nichts entfernt. | Zusatz, wenn das Entfernen gescheitert ist. |
| Scan ohne eigene Begriffe. | Ende der Meldung nach einem Scan ohne Begriffe. |
| Eine Tresor-Handlung läuft. | Merken und Entfernen warten auf eine laufende Tresor-Handlung. |
| Eigene Begriffe brauchen einen Tresor: „Tresor …“ (Alt+O), Tresor einrichten. | Grund, wenn es keinen Tresor gibt. |
| Eigene Begriffe brauchen einen Tresor: „Tresor …“ (Alt+O), Tresor entsperren. | Grund, wenn der Tresor gesperrt ist. |
| Eigene Begriffe brauchen einen Tresor: „Tresor …“ (Alt+O), Tresor einrichten oder entsperren. | Grund nach „Ohne Tresor fortfahren“. |
| Tresordatei nicht lesbar: „Tresor …“ (Alt+O). | Grund, wenn die Datei beschädigt ist. |
| Eigene Begriffe nicht lesbar; sie werden nicht verändert. | Grund, wenn der Eintrag der Begriffe beschädigt ist. |

Die Gründe einer Ablehnung (jeweils hinter „Kein Begriff gemerkt: “):

| Grund | Fall |
|-------|------|
| Es ist nur ein einzelnes Wort möglich. | Mehrere Wörter markiert. |
| Das Wort enthält ein Zeichen, das nicht zu einem Wort gehört. | Punkt, Schrägstrich, Leerzeichen und Ähnliches. |
| Das Wort ist zu kurz (mindestens 3 Zeichen). | Weniger als 3 Zeichen. |
| Das Wort ist zu lang (höchstens 128 Zeichen). | Mehr als 128 Zeichen. |
| Das Wort braucht mindestens einen Buchstaben. | Nur Ziffern oder nur `-` und `_`. |
| Das Wort darf nicht mit einem Bindestrich beginnen oder enden. | Bindestrich am Rand. |
| Es muss ein ganzes Wort markiert sein, kein Wortteil. | Markierung mitten in einem Wort. |
| Das Wort ist schon gemerkt. | Doppelter Begriff. |
| Es sind schon 500 Begriffe gemerkt. | Grenze erreicht. |

Scheitert das Speichern im Tresor, zeigt SkillShield die Meldung des Tresors unverändert (zum Beispiel „Der Tresor wurde
nicht gespeichert, es wurde nichts verändert. …“ oder „Tresor wurde verändert, bitte neu entsperren.“, siehe
`tresor-anleitung.md`) und dahinter „Nichts gemerkt.“ oder „Nichts entfernt.“. Der Tresor bleibt dann unverändert, und
das Programm bleibt bedienbar. Wurde der Tresor von einem zweiten Programm verändert (zum Beispiel das Passwort
gewechselt), wird nichts geschrieben, und der Tresor ist danach gesperrt.

**Stelle bleibt geschützt, Begriff nicht gemerkt.** Haben Sie im Dialog eine Art gewählt und wird danach trotzdem nichts
gespeichert, bleibt die Stelle im aktuellen Ergebnis geschützt (Schutz geht vor), der Begriff ist aber nicht gemerkt und
gilt im nächsten Scan nicht. Das gilt bei einem Speicherfehler des Tresors, wenn die Tresordatei verändert, nicht lesbar
oder gelöscht ist, wenn gerade eine Tresor-Handlung läuft, bei „Kein Begriff gemerkt: Der Begriff konnte nicht
aufgenommen werden.“ und wenn ein zweites Programm das Wort inzwischen gemerkt hat („Das Wort ist schon gemerkt.“).
Die Meldung sagt in diesen Fällen, warum nichts gemerkt wurde.

## 10. Bekannte Grenzen

Die Funktion ist kein Rundumschutz. Diese Grenzen sind Absicht oder unvermeidlich und je durch einen Test festgehalten
(`bekannteGrenze_gN_…`).

### G-1 Nur ganze Einzelwörter

Wortgruppen mit Leerzeichen (`Projekt Merkur`, `Arvis Pro`) lassen sich nicht merken. Wer eine Wortgruppe schützen will,
merkt die Einzelwörter, die selbst Namen sind (`Merkur`), oder markiert von Hand.

### G-2 Nur Wörter bis zum ersten Nicht-Wortzeichen

In `ArvisPro.exe` wird nur `ArvisPro` ersetzt. `ArvisPro-Server` wird vom Begriff `ArvisPro` nicht erfasst, weil der
Bindestrich zum Wort gehört; dafür lässt sich `ArvisPro-Server` als eigener Begriff merken.

### G-3 Ein Begriff in einem früheren Fund

Steht `ArvisPro` in einem Pfad, einer Adresse oder einer E-Mail-Adresse, geht das Wort im Fund des Pfad-, Adress- oder
E-Mail-Erkenners auf (`D:\Apps\ArvisPro\logs\export.log` bleibt ein Pfad-Fund). Das Wort hat dort keinen eigenen
Platzhalter.

### G-4 Kein Wörterbuch

SkillShield prüft nicht, ob ein gemerktes Wort ein Alltags- oder Fachbegriff ist. Ein gemerktes `Export` wird überall
ersetzt, ohne Warnung. Schutz davor sind nur: ganzes Wort, mindestens 3 Zeichen, ein Buchstabe, die Wahl der Art und
Ihre bewusste Entscheidung. Ein falsch gemerkter Begriff wird über die Liste entfernt.

### G-5 Gleichzeitige Programme

Es gelten die Grenzen des Tresors. Ändert ein zweites Programm Ihre Begriffe, wirkt das hier erst, wenn der Eintrag neu
gelesen wird (Liste öffnen, Merken, Entfernen) oder nach einem Neustart.

### G-6 `egal` ist einfache Kleinschreibung

`ß` ist nicht `SS`. Verschiedene Schreibweisen im Text bekommen verschiedene Platzhalter (Abschnitt 3).

### G-7 Der Eintrag gehört dem Programm

Der Inhalt ist nur über das Programm veränderbar. Ein Inhalt, der die feste Form verletzt (zum Beispiel mit
Kommentar, Zeilenende CR LF oder Byte-Order-Mark), gilt als „nicht lesbar“ und wird nie repariert.

### G-8 Ohne Tresor keine eigenen Begriffe, bei vergessenem Passwort Verlust

Ist der Tresor nicht entsperrt, wendet SkillShield keine eigenen Begriffe an; der Scan läuft trotzdem und kann
Spezialwörter ungeschützt lassen, bis Sie sie von Hand markieren. Die Statuszeile sagt es dauernd (Abschnitt 7). Ein
vergessenes Passwort heißt: Die gemerkten Begriffe sind verloren (Abschnitt 6).

### G-9 Je Benutzer und je Rechner, Wirkung erst ab dem nächsten Scan

Die Begriffe gelten nur für das Konto und den Rechner, auf dem sie gemerkt wurden. Nach dem Merken gilt ein Begriff erst
ab dem nächsten Scan, nicht im aktuellen Ergebnis.

### G-10 Nur Text

Eigene Begriffe wirken nur auf Text im Scan. Dateien und Screenshots gibt es in diesem Stand nicht.

### G-11 Teilüberlappung mit einem früheren Fund

Überlappt ein Begriff einen früheren Fund nur zum Teil, bleibt der frühere Fund unverändert, und es wird **nur das Stück
außerhalb** ersetzt, mit der Art des Begriffs. Beispiel: Der Begriff `ArvisPro-192` ist gemerkt, und der Text enthält
`ArvisPro-192.0.2.47`. Die Adresse `192.0.2.47` bleibt eine IP-Adresse; ersetzt wird zusätzlich `ArvisPro-` (**mit dem
Bindestrich**) als Programm. Das Stück `ArvisPro-` ist kürzer als der gemerkte Begriff, weil `192` schon zur Adresse
gehört. Jede Stelle, die SkillShield heute schützt, bleibt geschützt; nur der Rest hat die Art des Begriffs. Dasselbe gilt
umgekehrt (`192.0.2.47-ArvisPro`: dann bleibt `-ArvisPro` mit dem Bindestrich als Rest).

### G-12 Begriffe als Text im Speicher

Solange der Tresor entsperrt ist, stehen die Begriffe im Arbeitsspeicher. Beim Sperren und Beenden verwirft SkillShield
sie, kann aber Kopien im Zwischenspeicher der Laufzeit, in der Auslagerungsdatei oder in einem Speicherabbild nicht
garantiert löschen (wie G-2 der `tresor-anleitung.md`). Gegen jemanden mit Zugriff auf den laufenden Rechner schützt das
nicht.
