# Architektur: Eigene Begriffe (gemerkte Begriffe im Tresor, nach Art ersetzt)

Feature-Kurzname: `eigene-begriffe` (Ergänzung zu `profil-grundlage`, Wunsch des Nutzers vom 03.12.2026).
Grundlage: `anforderung.md` (überarbeitete Fassung: D-1 bis D-15, AK-1 bis AK-57, G-1 bis G-10, OF-F1 bis OF-F6,
OF-1 bis OF-9, S-1 bis S-4), `docs/features/tresor-grundlage/anforderung.md` und `architektur.md` (Kap. 2.2, Kap. 11
„Für eigene-begriffe“), Vorbilder `docs/features/profil-grundlage/architektur.md` und
`docs/features/server-hosts-erkennung/architektur.md` samt Nachträgen, `Plan.md` (Nachtrag 24.11.2026).

**Voraussetzung:** `tresor-grundlage` ist vollständig abgenommen (T-7). Dieser Plan beschreibt den Stand **danach**.
Der Arbeitsbaum enthält heute weder `Tresor` noch `Tresorbedienung`; alle Aussagen über deren Verhalten stammen aus
dem Plan von `tresor-grundlage` und sind bis zur Messung in T-1 Vermutungen.

Ich kann keinen Code ausführen. Mit **(V)** markierte Aussagen über das Verhalten von Bestandscode oder Tresor sind
Vermutungen aus dem Lesen; T-1 misst sie nach, bevor Produktcode entsteht.

## 0. Zusammenfassung in normaler Sprache

- **Kein neuer Erkenner-Code.** Die eigenen Begriffe sind ein kleines Profil in fester Form. Geprüft werden sie mit
  dem vorhandenen Profil-Prüfer (`ProfilLeser`), gesucht mit dem vorhandenen Profil-Erkenner (`ProfilErkenner`,
  Wortregel, Schreibweise `egal`, Stufe `sicher` = 0,95). Neu ist nur, dass jeder Fund die Quelle `eigener-begriff`
  trägt.
- **Letzte Lückenstufe.** Der Scan läuft wie heute (Standard → Geheimnisse → IPv6 → Server → Admin-Profil); danach
  füllen die eigenen Begriffe nur noch die Lücken, mit derselben bewiesenen Lückenregel. Kein früherer Fund kann sich
  dadurch ändern. Dafür bekommt `ProfilScanner` einen zweiten Konstruktor mit mehreren Stufen; der bisherige Weg
  bleibt Zeile für Zeile gleich. `TextScanner`, `ConflictResolver` und alle versiegelten Kerndateien bleiben
  byte-gleich; das Kern-Siegel braucht **keinen** Nachtrag.
- **Ohne entsperrten Tresor, ohne Begriffe: derselbe Scanner wie heute.** Die Sitzung gibt dem Scan dann dasselbe
  Funktionsobjekt wie vor dem Feature. Das wird mit Siegeln und mit einer Identitätsprüfung nachgewiesen.
- **Keine eigene Datei.** Lesen und Schreiben nur über `Tresor.eintragLesen("begriffe")`,
  `eintragSchreiben`, die Datei gehört allein dem Tresor.
- **Bedienung:** Knopf „Begriff merken …“ neben „Markierung als Fund hinzufügen“ (nach einem Scan), Knopf „Eigene
  Begriffe …“ in der Statuszeile neben „Tresor …“, ein Etikett mit „Eigene Begriffe: n“ oder „Eigene Begriffe werden
  nicht angewendet: <Grund>“.
- **6 Tasks:** Messung, Prüfstand, Kern, Oberflächenlogik, Swing, Gesamtnachweis.

## 1. Lösungsansatz

### 1.1 Datenfluss

```
Tresor-Handlung (Entsperren, Einrichten, Passwort ändern, Zurücksetzen) ──► Sitzung.tresorGeaendert()
                                                                             └─ Begriffsbedienung.neuLesen()
Liste öffnen, Merken, Entfernen ─────────────────────────────────────────────► Begriffsbedienung.neuLesen()
   neuLesen(): tresor.zustand() == ENTSPERRT ?
      Lesung l = tresor.eintragLesen("begriffe")      (vault; liest die Datei selbst neu, D-10 tresor)
        OK, kein Inhalt  → EigeneBegriffe.leer()
        OK, Inhalt       → EigeneBegriffe.lesen(bytes)  (core, profil) → gültig | "Begriffe nicht lesbar"
        sonst            → Zustand folgt tresor.zustand()
   sonst: Begriffe verwerfen

Scan (Sitzung.scanAnfordern):
   Erkenner e = begriffsbedienung.erkenner()   (nur ENTSPERRT, gültig, mindestens 1 Begriff)
   e fehlt  → bisherige Scanfunktion, objektgleich (standard() oder ProfilScanner(standard(), profil))
   e da     → new ProfilScanner(standard(), [profil.erkenner(),] e)::scan     (letzte Lückenstufe)
```

### 1.2 Einordnung in den Scan (OF-3, D-12, D-13)

**Entscheidung:** neuer Konstruktor in `ProfilScanner` (Paket `de.skillshield.core.recognizer`):

```java
public ProfilScanner(TextScanner basis, Recognizer profil)               // unverändert: this(basis, List.of(profil))
public ProfilScanner(TextScanner basis, List<? extends Recognizer> stufen) // neu, 1 bis 2 Stufen, in dieser Reihenfolge
```

`scan(text)`: `e = basis.scan(text)`; für jede Stufe i: `e = TextScanner.luecken(text, detect(stufe_i, index), e)`;
Ergebnis `e`. `detect` kapselt wie heute (RuntimeException → `IllegalStateException` mit Index
`basis.recognizers().size() + i` und Klassenname, ohne Ursache; `null`- und `regionMatches`-Prüfung).
`recognizers()` = `basis.recognizers()` + Stufen. Der Zwei-Argument-Konstruktor prüft `profil` weiter mit
`Objects.requireNonNull(profil, "profil")` **vor** `List.of` (gleiche Meldung wie heute).

Die Eigenschaften (a) bis (d) der Lückenregel gelten je Stufe, weil jede Stufe als `alt` eine überlappungsfreie,
aufgelöste Liste bekommt:

| Fall | Ergebnis |
|------|----------|
| Begriff ganz in einem früheren Fund (`ArvisPro` im Pfad, in URL, E-Mail; `SRV-APP07` in `SRV-APP07.kvbsp.local`) | früherer Fund feldgleich, kein eigener Fund (G-3, AK-34) |
| dasselbe Wort im Admin-Profil und unter den eigenen Begriffen | Profil-Stufe zuerst; der eigene Kandidat liegt ganz im Profil-Fund und entfällt: genau ein Fund, Quelle `profil-wort`, Typ des Profils (AK-36) |
| Begriff überlappt einen früheren Fund teilweise | früherer Fund unverändert; das Stück außerhalb bleibt mit eigenem Typ, Quelle `eigener-begriff`, ungekürzt (neue Grenze **G-11**, wie Profil G-15; gemessen in T-1, AK-35) |
| Begriff neben PASSWORT/TOKEN/KV/Server-Fund | unverändert (Teil von `alt`, AK-37) |

Warum `ProfilScanner` und nicht anders:

- `ProfilScanner.java` steht **nicht** im Kern-Siegel (Ausnahme seit `profil-grundlage` T-1, `KernQuellenSiegelTest`
  Z. 49, 163). D-15 und die Abgrenzung der Anforderung schließen `ProfilScanner` nicht aus. Trotzdem wird er wie eine
  versiegelte Datei behandelt: eingefrorene Kopie `ProfilScannerStand` (T-1) und Differenztest für den
  Zwei-Argument-Weg über alle Mengen mit Profil A und B (T-3).
- Verworfen: (1) Änderung an `TextScanner` (versiegelt, Siegel-Nachtrag nötig, berührt den Weg ohne Profil).
  (2) Neue Klasse im Paket `recognizer` (dort neue Datei = Kern-Siegel-Nachtrag). (3) Eigene Lückenlogik (doppelter
  Code neben bewiesener Lösung). (4) Profil- und Begriffskandidaten in **einer** Stufe: Bei gleichem Bereich
  entschiede der `ConflictResolver` nach Konfidenz und Typname; ein Profilwort mit Stufe `wahrscheinlich` (0,80)
  verlöre gegen den eigenen Begriff (0,95) – Verstoß gegen AK-36. (5) Ein zusammengesetzter Erkenner, der eigene
  Kandidaten an Profil-Kandidaten filtert: wäre ohne Änderung von `ProfilScanner` möglich, ist aber nur über ein
  Gleichheitsargument der Wortzerlegung korrekt, nicht über die bewiesene Lückenregel.
- **Keine Änderung am `ConflictResolver`; keine Rückmeldung an den product-owner nötig (OF-3).**

### 1.3 Der Inhalt des Eintrags `begriffe` (OF-2, D-2, D-11)

Neue Klasse `EigeneBegriffe` im Paket `de.skillshield.core.profil` (nicht versiegelt; dort sind `Abschnitt`,
`ProfilZeichen` und der Konstruktor von `ProfilErkenner` paketintern erreichbar, ohne sie zu ändern).

**Kanonische Form** (genau so schreibt das Programm; UTF-8 ohne BOM, jede Zeile mit LF abgeschlossen, keine
Leerzeilen, keine Kommentare):

```
profil-version = 1
profil-name = Eigene Begriffe
[<TYP>]                      je Typ ein Abschnitt, Abschnitte nach Typname aufsteigend (String.compareTo)
anzeige = <Anzeigename>
stufe = sicher
schreibweise = egal
wort = <Begriff>             je Begriff eine Zeile, in Merkreihenfolge
```

Ohne Begriffe besteht der Inhalt nur aus den zwei Kopfzeilen.

**Prüfung `EigeneBegriffe.lesen(byte[])`** – ganz oder gar nicht; Ergebnis „gültig“ oder „nicht lesbar“:

1. `ProfilLeser.lesen(daten, PRUEFSUMME_OHNE_BEDEUTUNG)` muss `GELADEN` liefern. Alle Fehlerarten und Grenzen des
   Profils gelten unverändert (256 KiB, strenges UTF-8, Steuerzeichen, Zeilenlänge, eingebaute Typnamen, Dubletten,
   2 000 Einträge). Die Prüfsumme ist eine Konstante aus 64 Zeichen `0`: Der Prüfer verlangt sie, für den Eintrag hat
   sie keine Bedeutung und wird nie angezeigt. Ausnahme (nur falls T-1 V-4 zeigt, dass der Prüfer einen Inhalt ohne
   Abschnitt ablehnt): Ein Inhalt, der byte-gleich der kanonischen leeren Form ist, gilt als „gültig, 0 Begriffe“.
2. Engere Form auf den geprüften Abschnitten: Profilname genau `Eigene Begriffe`; je Abschnitt Konfidenz
   `Abschnitt.SICHER`, Schreibweise `EGAL`, keine Kontext- und Ausnahmewörter, keine Präfixe, keine Muster; Typ nicht
   `DBDIENST` (der Profil-Prüfer erlaubt ihn, D-5 schließt ihn aus); jeder Begriff erfüllt die Begriffsregel 1.4;
   höchstens 500 Begriffe; kein Begriff (gefaltet, `ProfilZeichen`) in zwei Abschnitten (ein Begriff hat genau eine
   Art, D-5).
3. **Kanonik:** Die Bytes sind gleich der kanonischen Form, die aus den geprüften Abschnitten neu gebaut wird. Das
   erzwingt mit einem Vergleich: Kopfreihenfolge, `stufe`/`schreibweise` ausdrücklich geschrieben, Sortierung der
   Abschnitte, keine Kommentare, kein BOM, kein CR, keine Leerzeilen. Damit versteht das Programm jeden gültigen
   Inhalt vollständig und schreibt ihn ohne Verlust neu (Präzisierung P-5).

Paketintern liefert `pruefen(byte[])` den Grund der Ablehnung (`PROFILPRUEFUNG`, `FORM`, `BEGRIFF`, `ANZAHL`,
`DOPPELT`, `KANONIK`) nur für Tests (AK-7: jeder Katalogfall scheitert aus dem gemeinten Grund). Nach außen gibt es
nur „nicht lesbar“, ohne Zeile und ohne Inhalt (AK-5, AK-8).

**Bauen:** `mitBegriff(wort, typ, anzeige)` hängt den Begriff an (neuer Abschnitt mit `anzeige`, falls der Typ fehlt;
sonst bleibt die vorhandene Anzeige), baut die kanonischen Bytes und prüft sie mit `lesen`. Scheitert das (darf nach
den Vorprüfungen nie geschehen), `IllegalArgumentException("begriff")`. Damit gilt AK-22 („ein vom Programm
geschriebener Eintrag besteht immer die Prüfung“) durch Bauart. `ohneBegriff(wort)` entfernt zeichengleich; ein dadurch
leerer Abschnitt entfällt.

**UTF-8 von Hand:** Der Kern darf weder `java.nio` noch `java.io` benutzen (`ArchitekturRegelnTest`). Die Kodierung der
kanonischen Bytes ist ein kleiner Codepoint-Kodierer in `EigeneBegriffe` (Gegenstück zum handgeschriebenen Dekodierer
in `ProfilLeser`); Test: Roundtrip über alle Ebenen, Ersatzzeichenpaare.

**Größe:** Ein Begriff hat höchstens 128 UTF-16-Einheiten, also höchstens 384 Byte UTF-8; 500 Zeilen à
`wort = ` + 384 + LF = 196 000 Byte; Abschnittsköpfe je etwa 100 Byte. Auch mit allen Typen eines großen
Admin-Profils bleibt der Inhalt unter 256 KiB und weit unter der Tresorgrenze von 1 MiB (AK-11 der Anforderung,
D-11). T-3 prüft den ungünstigsten Fall.

### 1.4 Begriffsregel und Markierung (D-3, AK-17, AK-18)

`EigeneBegriffe.pruefeMarkierung(text, start, ende)` → `Markierung(start, ende, Optional<Ablehnung>)`, rein, ohne
Zustand, Aufwand O(Markierung + 257):

1. Leerraum (`Character.isWhitespace` oder `isSpaceChar` je Codepoint) an beiden Rändern abschneiden; leer →
   `LEER` (die Oberfläche tut dann nichts außer der Statusmeldung wie bei der manuellen Markierung).
2. Enthält Leerraum → `MEHRERE_WOERTER` (`Arvis Pro`, `Version 4`, G-1).
3. Enthält ein Nicht-Wortzeichen (`ProfilZeichen`: Buchstabe, Ziffer, `_`, `-`, kombinierendes Zeichen; eine getrennte
   Ersatzzeichenhälfte ist keines) → `UNZULAESSIGES_ZEICHEN` (`.`, `/`, `\`, `:`, `"`, `,`, `(`, Steuerzeichen).
4. Länge `String.length()` < 3 → `ZU_KURZ`; > 128 → `ZU_LANG` (P-7: „Zeichen“ = UTF-16-Einheiten wie beim Profil).
5. Kein Buchstabe (`Character.isLetter` je Codepoint) → `KEIN_BUCHSTABE` (`48213`, `2026`, `---`).
6. `-` am Anfang oder Ende → `BINDESTRICH_AM_RAND`.
7. **Ganzes Wort im Sinn des Erkenners** (P-6): Der maximale Lauf aus Wortzeichen um die Markierung, mit
   abgeschnittenen Bindestrichen an seinen Rändern, muss genau die Markierung sein und höchstens 256 Einheiten lang
   sein (gelesen werden höchstens 257 Zeichen vor und hinter der Markierung) → sonst `WORTTEIL` (`Arvis` in
   `ArvisPro`, `ArvisPro` in `ArvisPro-Server`, `Pro` in `MyPro`). Folge: Was gemerkt werden kann, findet der
   Erkenner an derselben Stelle wieder (außer in einem früheren Fund); `-ArvisPro` im Text erlaubt die Markierung
   `ArvisPro`, weil der Erkenner dort ebenfalls `ArvisPro` liest.

Zusätzlich gegen den aktuellen Stand (`pruefeNeu(wort)`): gefaltet schon gemerkt (jede Art) → `BEREITS_GEMERKT`;
500 erreicht → `GRENZE_ERREICHT`.

Es gibt keine Wörterbuchprüfung (G-4, AK-47).

### 1.5 Erkenner, Quelle, Konfidenz (D-4, AK-27)

`erkenner()` liefert `Optional.empty()` bei 0 Begriffen, sonst einen paketinternen `Recognizer`, der einen
`ProfilErkenner` (aus den geprüften Abschnitten, Konstruktor paketintern) aufruft und jeden Fund als neuen `Finding`
mit gleichem Typ, Bereich, Originalwert und Konfidenz, aber Quelle `eigener-begriff` zurückgibt. Reihenfolge und
Überlappungsfreiheit bleiben (1:1-Abbildung). `null` → `NullPointerException("text")` aus dem `ProfilErkenner`
(AK-31). Konfidenz `ProfilErkenner.SICHER` = 0,95 → `ConfidenceLevel.SICHER` (V-3). Platzhalter `[[TYPNAME_n]]` mit
globalem Zähler des `Pseudonymizer` (P-9: im Ticket hängt n von den Funden davor ab). Kein regulärer Ausdruck, kein
neuer Zerleger.

### 1.6 Zustände und Sitzung (OF-6, D-6, D-7, D-9)

Neue Klasse `Begriffsbedienung` (ui, Paket `logik`; Gegenstück zu `Tresorbedienung`). Sie hält den `Tresor`, den
zuletzt gelesenen Stand (`EigeneBegriffe` oder „nicht lesbar“) und leitet den Zustand **bei jedem Aufruf** aus
`tresor.zustand()` (volatile, blockiert nie) ab:

| `tresor.zustand()` | gelesener Stand | `Begriffszustand` | Statuszeile |
|--------------------|-----------------|-------------------|-------------|
| ENTSPERRT | gültig (auch 0, auch kein Eintrag) | `ANGEWENDET` | `Eigene Begriffe: n` |
| ENTSPERRT | nicht lesbar | `BEGRIFFE_NICHT_LESBAR` | `Eigene Begriffe werden nicht angewendet: Begriffe nicht lesbar` |
| KEIN_TRESOR | – | `TRESOR_NICHT_EINGERICHTET` | `… nicht angewendet: Tresor nicht eingerichtet` |
| GESPERRT | – | `TRESOR_GESPERRT` | `… nicht angewendet: Tresor gesperrt` |
| OHNE_TRESOR_FORTGEFAHREN | – | `OHNE_TRESOR_FORTGEFAHREN` | `… nicht angewendet: ohne Tresor fortgefahren` |
| NICHT_LESBAR | – | `TRESORDATEI_NICHT_LESBAR` | `… nicht angewendet: Tresordatei nicht lesbar` |

- Ist der Tresor nicht ENTSPERRT, gilt der gelesene Stand nie, auch wenn er noch nicht verworfen ist (Schutz gegen
  ein verpasstes Ereignis). `verwerfen()` löscht die Verweise auf Begriffe und Erkenner (S-1).
- **Lesezeitpunkte (D-9, AK-12, OF-7):** `Sitzung.tresorGeaendert()` (nach jeder Tresor-Handlung, also auch Einrichten,
  Passwort ändern, Zurücksetzen – P-4), Öffnen der Liste, vor Merken und vor Entfernen. Gelesen wird nur über
  `tresor.eintragLesen("begriffe")`, das selbst die Datei neu liest und entschlüsselt; keine eigene Lesestelle,
  kein Zwischenspeicher der Bytes (die gelieferte Kopie wird nach dem Prüfen mit `Arrays.fill` überschrieben). Ein
  Scan liest nie.
- **Kein Reparieren (D-7, AK-5):** Im Zustand `BEGRIFFE_NICHT_LESBAR` gibt es keinen Aufruf von
  `eintragSchreiben`/`eintragEntfernen`; Merken, Liste und Entfernen sind gesperrt.

**Sitzung** (bestehende Klasse, Erweiterungen):

- `mitProfilUndTresor(...)` (aus `tresor-grundlage`) legt die `Begriffsbedienung` an und setzt den Merker
  `begriffeAngebunden`. Die älteren Fabriken (`standard`, `mitProfil`, öffentlicher Testkonstruktor) bekommen eine
  Bedienung über `Tresor.ohneDatei()` (Zustand „Tresor nicht eingerichtet“) **ohne** Merker: Ihr Scan, ihre Meldungen
  und ihr Bedienzustand bleiben wörtlich wie heute (die zwei neuen Funktionen sind gesperrt). Grund: Etwa 165 Stellen
  in 14 Bestandstests prüfen die Statusmeldung nach dem Scan wörtlich (P-14).
- `scanAnfordern`: wählt die Scanfunktion (1.1). Ohne anwendbaren Erkenner wird das beim Bau gewählte
  Funktionsobjekt `scanner` übergeben (objektgleich wie heute, AK-33, D-15). Merkt sich, ob mit eigenen Begriffen
  gescannt wird.
- `scanAbgeschlossen`: bei `begriffeAngebunden` und Scan ohne eigene Begriffe hängt die Meldung
  ` Scan ohne eigene Begriffe.` an die Zählung an (AK-4), auch bei der Wiederherstellung in
  `zurueckZumVorherigenZustand`.
- `begriffeanzeige()` → `String` (Text der Tabelle oben), nie ein Begriff.
- `begriffMerken(int start, int ende)` (1.7), `begriffeVerwalten()` (1.8), `tresorGeaendert()` ruft zusätzlich
  `neuLesen()`; `beendenAnfordern()` ruft vor dem Sperren `verwerfen()`.
- `bedienzustand()`: neue Werte `Funktion.BEGRIFF_MERKEN` (aktiv: gültiger Scan, Zustand `ANGEWENDET`, kein Scan
  läuft) und `Funktion.BEGRIFFE_VERWALTEN` (aktiv: `ANGEWENDET`, kein Scan läuft); Sperrgründe 1.9.
- `typBeschriftung(fund)`: `Beschriftungen.typ(fund, namen)` mit `namen` = feste Arten (1.7) überschrieben von den
  Anzeigenamen der eigenen Begriffe, überschrieben von denen des Admin-Profils. Eingebaute Beschriftungen gehen in
  `Beschriftungen` ohnehin vor (`HOST` = „Server“). `Beschriftungen` bleibt unverändert (AK-52).

### 1.7 Merken (OF-4, D-5, D-8, AK-13 bis AK-22)

Arten: `Begriffsart(typ, anzeige)` mit `zurWahl(ProfilZustand)`: fest `PROGRAMM` „Programm“, `HOST` „Server“,
`KONTO` „Konto“, `PROJEKT` „Projekt“, `BEGRIFF` „Sonstiger Begriff“; dahinter, nur bei Admin-Profil `GELADEN`, jeder
Typ aus `profil.anzeigenamen()` in Profilreihenfolge, der nicht fest ist und nicht `DBDIENST` (eingebaute Typen kann
das Profil nicht haben). Ohne Admin-Profil genau fünf (AK-15). Die festen Beschriftungen stehen nur hier, nicht in
`Beschriftungen` (OF-4).

`Sitzung.begriffMerken(start, ende)` (Ereignis-Thread; nur wenn `BEGRIFF_MERKEN` aktiv und das Eingabefeld den
gescannten Text zeigt, wie bei `markieren()`):

1. `pruefeMarkierung` → `LEER`: Meldung `MARKIERUNG_FEHLT`, sonst nichts; andere Ablehnung: Meldung
   „Kein Begriff gemerkt: <Grund>“, keine Markierung, nichts im Tresor (AK-18).
2. `pruefeNeu` gegen den zuletzt gelesenen Stand (schnelle Rückmeldung vor dem Dialog; AK-19, AK-20).
3. `dialoge.begriffMerken(wort, arten)` → leer bei „Abbrechen“, Esc, Schließen: nichts geschieht, keine Meldung
   (AK-14).
4. `neuLesen()`; nicht mehr `ANGEWENDET` → Meldung des Zustands, nichts gemerkt, keine Markierung. `pruefeNeu`
   erneut (ein zweites Programm kann inzwischen gemerkt haben); Ablehnung → Meldung, keine Markierung.
5. **Schutz zuerst:** `markierungHinzufuegen(m.start, m.ende)` (bestehende Regeln, Typ `TEXT`, alle zeichengleichen
   Vorkommen, AK-16, AK-38).
6. `tresor.eintragSchreiben("begriffe", stand.mitBegriff(...).inhalt())`; die übergebene Kopie wird danach
   überschrieben. Ergebnis:
   - `OK` → neuer Stand gilt für den nächsten Scan; Meldung „<Markierungsmeldung> Begriff gemerkt; er gilt ab dem
     nächsten Scan.“ (nennt weder Begriff noch Art, P-12).
   - `VERAENDERT` → Tresor ist jetzt gesperrt; `verwerfen()`; Meldung „Tresor wurde verändert, bitte neu entsperren.
     Nichts gemerkt.“ plus `dialoge.fehler(...)` mit dem Tresortext.
   - `NICHT_GESPEICHERT`, `GRENZE_UEBERSCHRITTEN` → „Tresor nicht gespeichert (skillshield-tresor.bin). Nichts
     gemerkt.“ plus Fehlerdialog; Stand unverändert (AK-21).
   - `GESPERRT` → wie `VERAENDERT` ohne Fehlerdialog.
   Die Markierung aus Schritt 5 bleibt in jedem Fall (D-8). Die Fundliste des Scans ändert sich nur um die
   manuellen Funde aus Schritt 5 (P-3).

**Synchron auf dem Ereignis-Thread:** Eintrag schreiben enthält keine Schlüsselableitung (nur Lesen ≤ 1 MiB,
AES-GCM, atomares Schreiben). T-1 misst die Dauer (V-8). Liegt der Median über 150 ms, hält T-1 an und die
Hauptsitzung plant das Schreiben über die `Ausfuehrung` aus `tresor-grundlage` um (Nachtrag, kein neuer Task).

### 1.8 Liste und Entfernen (D-10, AK-39 bis AK-42)

`Sitzung.begriffeVerwalten()`: `neuLesen()`; nicht `ANGEWENDET` → Meldung, Ende. Sonst
`dialoge.begriffeVerwalten(liste)` mit einem `Begriffsliste`-Objekt (ui.logik):

- `zeilen()` → je Begriff `Zeile(wort, anzeige)` in Eintragsreihenfolge (Abschnitte nach Typ, darin Merkreihenfolge);
  `anzahl()`; leer → Text „Keine eigenen Begriffe gemerkt“.
- `entfernen(index)`: `dialoge.begriffEntfernenBestaetigt()` (Vorgabe „Abbrechen“; Esc = Abbrechen) → `neuLesen()` →
  Begriff zeichengleich nicht mehr da → Meldung „Der Begriff war bereits entfernt.“, nichts geschrieben, Liste neu
  (AK-41) → sonst `ohneBegriff` → `eintragSchreiben` (letzter Begriff: nur der Kopf, Eintrag bleibt) → Ergebnis wie
  in 1.7 Schritt 6; Liste aus dem neuen Stand. Ein Entfernen ruft nie `eintragEntfernen` (der Eintrag bleibt
  bestehen, AK-40).
- Öffnen und Schließen schreiben nichts (AK-42).

### 1.9 Oberfläche (OF-4, OF-5, AK-52, AK-53)

- **Statuszeile:** In `statusLinks` (aus `tresor-grundlage`) hinter dem Knopf „Tresor …“ das Etikett
  `statusBegriffe` (`Bausteine.etikett`, `html.disable`, zugänglicher Name „Status eigene Begriffe“) mit
  `sitzung.begriffeanzeige()` und der Knopf `begriffe` „Eigene Begriffe …“ (Alt+G, zugänglicher Name „Eigene
  Begriffe verwalten“). Der Hinweis „werden nicht angewendet“ ist Text, nie nur Farbe (AK-4).
- **Merken:** Knopf `begriffMerken` „Begriff merken …“ (Alt+B) in `FundeBereich` hinter „Markierung als Fund
  hinzufügen“; gesperrt mit Sperrgrund über `Bausteine.sperrgrund`.
- **Sperrgründe (AK-6):** ohne gültigen Scan wie `MARKIERUNG_HINZUFUEGEN` (nur `BEGRIFF_MERKEN`); sonst je Zustand
  „Eigene Begriffe brauchen einen Tresor: „Tresor …“ (Alt+O), Tresor einrichten.“ / „… entsperren.“ /
  „Tresordatei nicht lesbar: „Tresor …“ (Alt+O).“ / „Eigene Begriffe nicht lesbar; sie werden nicht verändert.“
  Der Weg ist der Tresor-Knopf (per Tastatur, Alt+O).
- **Merken-Dialog** (`BegriffMerkenFormular`, JPanel ohne Fenster testbar, im modalen `JDialog` aus `SwingDialoge`):
  Begriff als nicht editierbares Etikett (HTML aus), Hinweis „Dieser Begriff wird ab dem nächsten Scan in jedem Text
  ersetzt. Bitte die Art wählen.“, `JList` der Arten ohne Vorauswahl (HTML aus), „Merken“ erst nach Wahl bedienbar,
  „Abbrechen“; Esc und Schließen = Abbrechen; Fokus beginnt in der Liste; fester Titel „Begriff merken“.
- **Liste** (`BegriffeListePanel`): `JList` mit Renderer ohne HTML, `setTransferHandler(null)` und kein Ziehen (kein
  Kopieren eines Begriffs in die Zwischenablage, S-2), Zahl, „Entfernen …“ (nur mit Auswahl), „Schließen“; fester
  Titel „Eigene Begriffe“.
- **Tab-Reihenfolge:** `begriffMerken` direkt nach `markieren`; `begriffe` direkt nach `tresor`.
- Neue Methoden in `Dialoge` als `default` (bestehende Attrappen kompilieren unverändert):
  `Optional<Begriffsart> begriffMerken(String begriff, List<Begriffsart> arten)` → leer;
  `void begriffeVerwalten(Begriffsliste liste)` → nichts; `boolean begriffEntfernenBestaetigt()` → `false`.

### 1.10 Laufzeit (AK-51)

Prüfung linear in der Inhaltsgröße (ProfilLeser + ein Vergleich); Aufbau des Erkenners aus 500 Begriffen: zwei
Hash-Tabellen (Millisekunden). Scan: Bestand wie heute + ein Durchlauf des `ProfilErkenner` + eine Lückenstufe
(O((k + m + s) log …), Javadoc `TextScanner`). Markierungsprüfung O(Markierung + 514). Kein regulärer Ausdruck.

## 2. Betroffene Module, Pakete, Typen

### 2.1 Produktivdateien

| Datei | Task | Änderung |
|-------|------|----------|
| `core/…/profil/EigeneBegriffe.java` (neu, `public final`) | T-3 | 1.3 bis 1.5 |
| `core/…/profil/package-info.java` | T-3 | Abschnitt „Eigene Begriffe“ (D-1 bis D-14, G-1 bis G-12) |
| `core/…/recognizer/ProfilScanner.java` | T-3 | Konstruktor mit Stufen (1.2), Javadoc; Zwei-Argument-Weg unverändert |
| `ui/…/logik/Begriffsbedienung.java`, `Begriffszustand.java`, `Begriffsart.java`, `Begriffsliste.java` (neu) | T-4 | 1.6 bis 1.8 |
| `ui/…/logik/Sitzung.java`, `Funktion.java`, `Texte.java`, `Dialoge.java` | T-4 | 1.6 bis 1.9 |
| `ui/…/swing/BegriffMerkenFormular.java`, `BegriffeListePanel.java` (neu) | T-5 | 1.9 |
| `ui/…/swing/SwingDialoge.java`, `HauptPanel.java`, `FundeBereich.java` | T-5 | 1.9 |
| `docs/betrieb/eigene-begriffe-anleitung.md` (neu) | T-6 | AK-54 |

Unverändert (belegt): alle Dateien im Kern-Siegel (`TextScanner`, `ConflictResolver`, `Recognizer`, `Finding`,
`FindingType`, `ConfidenceLevel`, `Pseudonymizer`, `Reidentifier`, alle Erkenner), `ProfilLeser`, `ProfilErkenner`,
`ProfilZustand`, `Abschnitt`, `ProfilZeichen`, `Muster`, `Beschriftungen`, `Statusleiste`, `Bedienzustand`,
`ManuellerFund`, alles in `skillshield-vault`, `skillshield-io`, `skillshield-app` (V: die Verdrahtung über
`SkillShieldApp.bauen(…, ProfilZustand, Tresor)` → `Sitzung.mitProfilUndTresor` aus `tresor-grundlage` genügt; T-6
belegt es), alle POMs.

### 2.2 Signaturskizzen

```java
package de.skillshield.core.profil;

/** Eigene Begriffe: Inhalt des Tresor-Eintrags "begriffe", Pruefung, Aufbau, Erkenner (eigene-begriffe D-1 bis D-14). */
public final class EigeneBegriffe {
    public static final String QUELLE = "eigener-begriff";
    public static final String PROFILNAME = "Eigene Begriffe";
    public static final int MAX_BEGRIFFE = 500, MIN_ZEICHEN = 3, MAX_ZEICHEN = 128;

    /** toString ohne Inhalt: "Begriff". */
    public record Begriff(String wort, String typ, String anzeige) { }
    public enum Ablehnung { LEER, MEHRERE_WOERTER, UNZULAESSIGES_ZEICHEN, ZU_KURZ, ZU_LANG, KEIN_BUCHSTABE,
                            BINDESTRICH_AM_RAND, WORTTEIL, BEREITS_GEMERKT, GRENZE_ERREICHT }
    /** Bereich nach Abschneiden des Leerraums; toString nur Zahlen und Konstante. */
    public record Markierung(int start, int ende, Optional<Ablehnung> ablehnung) { }

    public static EigeneBegriffe leer()
    public static Optional<EigeneBegriffe> lesen(byte[] inhalt)              // leer = "nicht lesbar"; nur NPE "inhalt"
    public static Markierung pruefeMarkierung(String text, int start, int ende) // NPE "text", IOOBE nur mit Zahlen
    public Optional<Ablehnung> pruefeNeu(String wort)
    public EigeneBegriffe mitBegriff(String wort, String typ, String anzeige)   // IAE "begriff"
    public Optional<EigeneBegriffe> ohneBegriff(String wort)                    // leer: nicht vorhanden
    public byte[] inhalt()                                                       // kanonische Bytes, neue Kopie
    public List<Begriff> begriffe()                                              // Eintragsreihenfolge
    public int anzahl()
    public Optional<Recognizer> erkenner()                                       // leer bei 0 Begriffen
    public Map<String, String> anzeigenamen()                                    // toString inhaltsfrei
    @Override public String toString()                                           // "EigeneBegriffe[anzahl=n]"

    enum Grund { GUELTIG, PROFILPRUEFUNG, FORM, BEGRIFF, ANZAHL, DOPPELT, KANONIK }  // paketintern, nur Tests
    static Grund pruefen(byte[] inhalt)
}
```

```java
package de.skillshield.ui.logik;

public enum Begriffszustand { ANGEWENDET, TRESOR_NICHT_EINGERICHTET, TRESOR_GESPERRT, OHNE_TRESOR_FORTGEFAHREN,
                              TRESORDATEI_NICHT_LESBAR, BEGRIFFE_NICHT_LESBAR }
public record Begriffsart(String typ, String anzeige) {            // toString "Begriffsart"
    public static List<Begriffsart> zurWahl(ProfilZustand profil)
    static Map<String, String> festeAnzeigenamen()
}
public final class Begriffsbedienung {
    public Begriffsbedienung(Tresor tresor)
    public Begriffszustand zustand()
    public String statustext()
    public Optional<String> sperrgrund()                            // leer bei ANGEWENDET
    public int anzahl()
    public Optional<Recognizer> erkenner()                          // nur ANGEWENDET
    public Map<String, String> anzeigenamen()
    void neuLesen()
    void verwerfen()
    Optional<EigeneBegriffe.Ablehnung> pruefeNeu(String wort)
    Tresorbedienung.Antwort merken(String wort, Begriffsart art)    // schreibt; Text ohne Begriff
    Tresorbedienung.Antwort entfernen(String wort)
    List<EigeneBegriffe.Begriff> begriffe()
    @Override public String toString()                              // "Begriffsbedienung[<Zustand>, anzahl=n]"
}
public final class Begriffsliste {                                  // Sicht fuer den Dialog
    public record Zeile(String begriff, String art) { }             // toString "Zeile"
    public List<Zeile> zeilen()
    public int anzahl()
    public String leertext()
    public String entfernen(int index)                              // fragt, liest neu, schreibt; liefert Meldung
}
// Sitzung: begriffeanzeige(), begriffMerken(int, int), begriffeVerwalten(), begriffsbedienung() (Tests)
// Funktion: + BEGRIFF_MERKEN, BEGRIFFE_VERWALTEN
// Dialoge (default): begriffMerken(String, List<Begriffsart>), begriffeVerwalten(Begriffsliste),
//                    begriffEntfernenBestaetigt()
```

## 3. Wiederverwendung

- **Produkt:** `ProfilLeser` (Prüfung, unverändert), `ProfilZustand.abschnitte()`/`anzeigenamen()`, `Abschnitt`,
  `ProfilZeichen` (Wortzeichen, Faltung), `ProfilErkenner` (Wortregel, `egal`, Codepoints, Wortlänge ≤ 256),
  `ProfilScanner` + `TextScanner.luecken` (Lückenregel samt Beweis), `ConflictResolver`, `Finding`, `FindingType`,
  `ConfidenceLevel`, `Pseudonymizer`/`Reidentifier`, `ServerTypen.DBDIENST`; aus `tresor-grundlage`: `Tresor`
  (`zustand`, `eintragLesen`, `eintragSchreiben`), `Lesung`, `TresorErgebnis`, `TresorZustand`,
  `Tresorbedienung.Antwort`, feste Tresor-Texte in `Texte`, `Sitzung.tresorGeaendert`; Oberfläche:
  `Sitzung.markierungHinzufuegen`/`ManuellerFund`, `Beschriftungen.typ(Finding, Map)`, `Bausteine.etikett`/`knopf`/
  `sperrgrund`, `Tastatur.alt`, `Fokusreihenfolge`, `SwingDialoge.Anzeige`, `Kontext.sicher`.
- **Tests:** `ProfilStandSiegelTest.texte/NAMEN` (22 Mengen), `TresorStandSiegelTest` (Siegelwerte über die Sitzung),
  `ServerDifferenzTest`/`ProfilDifferenzTest` (Vorlage Differenztest), `ProfilPruefstand.Referenz` (Vorlage für die
  unabhängige Referenz), `ProfilFehlalarmTest`/`ProfilPositivKorpus` (Vorlage eingefrorener Prüfstand mit
  `AKTIVE_KATEGORIEN`, Siegel, Gegenproben), `ProfilGrenzlastEingaben` (11 Eingaben, Maximalprofil),
  `ProfilTestdaten`, `profil-a.txt`, `profil-b.txt`, `referenz-ticket.txt`, `ProfilAnleitungTest` (Vorlage
  Anleitungstest), `TresorTestdaten` (Testpasswort, In-Speicher-Ablage mit Fehlerhaken, Testiterationen),
  `Tresor.oeffnenMitIterationen`, `TresorAblage.imOrdner`, `KlartextFreiheitTest`,
  `KlartextFreiheitOberflaecheTest`, `RecordToStringTest`, `HtmlAbschaltungTest`, `ZugaenglichkeitTest`,
  `TastaturTest`, `FokusreihenfolgeTest`, `SwingAttrappen`, `Attrappen`, `TestdatenSynthetischTest`,
  `LeseStellenTest`, `ArchitekturRegelnTest`, `QuelltextWaechterTest`, `SpurenfreiheitIT`.

## 4. Neue Abhängigkeiten

**Keine.** Keine Bibliothek, kein Build-Plugin, keine POM-Änderung. Kern nur `java.lang`/`java.util`. `ui` hat seit
`tresor-grundlage` die Produktabhängigkeit auf `skillshield-vault` (V: Plan.md Kap. 5: ui hängt von core, io, vault ab)
und das Test-JAR von `skillshield-vault`.

## 5. Sicherheits- und Datenschutzaspekte (S-1 bis S-4)

- **Keine Datei, kein Netz (D-1, D-14, AK-1, AK-49):** Das Feature enthält keinen Datei-, Netzwerk-, DNS- oder
  Prozesszugriff. Lese- und Schreibwächter (`LeseStellenTest`, Wächter aus `tresor-grundlage`,
  `ArchitekturRegelnTest`, `QuelltextWaechterTest`) bleiben ohne neue Ausnahme grün.
- **S-1 Speicher:** Begriffe stehen als `String` in `EigeneBegriffe`, im `ProfilErkenner` (Hash-Tabellen), in der
  Liste und im Merken-Dialog, solange der Tresor entsperrt ist. Die vom Tresor gelieferten und die geschriebenen Bytes
  werden nach Gebrauch überschrieben. Beim Sperren (Beenden, `VERAENDERT`) und bei jedem Zustand außer ENTSPERRT
  werden die Verweise verworfen; Dialoge sind modal und werden nach dem Schließen verworfen. `String`s lassen sich
  nicht überschreiben; sie bleiben bis zur Speicherbereinigung (neue Grenze **G-12**, wie Tresor G-2). Scans laufen mit
  einem unveränderlichen Erkenner; ein Scan, der während des Sperrens läuft, endet mit dem alten Erkenner.
- **S-2 Anzeige:** Begriffe nur im Merken-Dialog (Etikett, nicht editierbar, kein Kopieren) und in der Liste (HTML
  aus, `TransferHandler` null, kein Ziehen). Titel fest. Statuszeile, Meldungen, Sperrgründe, Ausnahmen,
  `toString()` nennen nur feste Texte und Zahlen, auch keinen Typ- oder Anzeigenamen (AK-48). Die Fundtabelle zeigt
  Funde wie bisher (Klartext, abwählbar).
- **S-3 Veränderter, aber gültig verschlüsselter Inhalt:** Er kann nur zusätzliche Funde erzeugen: letzte Lückenstufe
  (kein früherer Fund ändert sich), keine eingebauten Typnamen und kein `DBDIENST`, nur `wort`, nur `sicher`/`egal`,
  ≤ 500 Begriffe, ≤ 256 KiB, kanonische Form. Ein Anzeigename kann einen Typ nur anders beschriften (wie beim
  Admin-Profil), nie den Platzhalter (der trägt den Typnamen). Bestätigt D-13.
- **S-4 Hinweis:** Dauernd in der Statuszeile als Text plus Anhang „Scan ohne eigene Begriffe.“ an jede Scanmeldung.
  Eine stärkere Warnung (Dialog, Scan-Sperre) widerspräche OF-F2 der Anforderung; sie ist nicht geplant.
- **Kein regulärer Ausdruck** (D-14), kein Logging, keine Konsole.
- **Testdaten:** nur erfundene Begriffe, Marke `BegriffMarke7Q`; keine Tresordatei im Repository; Tests schreiben nur
  in die In-Speicher-Ablage oder in `@TempDir`.

## 6. Verbindliche Regeln für engineer und Prüfer

Die Regeln aus Kap. 6 der Pläne `geheimnisse-erkennung`, `profil-grundlage`, `server-hosts-erkennung` und
`tresor-grundlage` gelten weiter: kein regulärer Ausdruck im Produkt, Zeilen höchstens 120 Zeichen, keine
`\uXXXX`-Escapes in neuen oder geänderten Zeilen (Sonderzeichen als `(char) 0x…` oder `Character.toString(0x…)`),
kein `System.out`/`System.err`, keine Mindestzahl gesenkt, kein Seed geändert.

### 6.1 Arbeitsregeln

- Dateien nur mit den Werkzeugen **Edit/Write** anlegen und ändern; kein `sed`, kein `Set-Content`, keine Skripte,
  keine Shell-Umleitung, keine `.tmp`- oder sonstigen Hilfsdateien im Repository.
- **Kein `mvn install`.** Während der Arbeit gezielte Läufe, z. B. `mvn -pl skillshield-core test -Dtest=<Klasse>`
  oder `mvn -pl skillshield-ui -am test -Dtest=<Klasse> -Dsurefire.failIfNoSpecifiedTests=false`.
- Am Ende jedes Tasks einmal `mvn clean verify` im Wurzelverzeichnis. **Ein vollständiger Build dauert 20–35
  Minuten**; Zeitlimit entsprechend wählen oder im Hintergrund laufen lassen und auf das Ende warten. Ein
  abgebrochener Build ist „nicht ausgeführt“, nicht grün. Der Bericht nennt die Zahl der Tests je Modul,
  übersprungene Tests mit Grund und die Laufzeit.
- **Widerspricht der Plan dem eingefrorenen Prüfstand (T-1, T-2) oder einem eingefrorenen Stand der Vorgänger:
  anhalten und melden;** weder Plan noch Prüfstand eigenmächtig ändern. Ein Treffer im Negativkorpus ändert die
  Regel, nie den Korpus.
- **Testmeldungen ohne Klartext:** keine `assertEquals` auf Fundlisten, Texten oder Bytefolgen, die Begriffe,
  Passwörter oder Inhalte enthalten; stattdessen `assertTrue(a.equals(b), "<Fall-ID>")` bzw. Vergleich von Typ,
  Bereich, Konfidenz, Quelle. `assertEquals` auf Zahlen, Enums, Wahrheitswerten, Quellen und Typnamen erlaubt; nie
  `assertArrayEquals` auf Inhalten.
- Tests schreiben nie in den echten Benutzerbereich: In-Speicher-Ablage aus `TresorTestdaten` oder
  `TresorAblage.imOrdner(@TempDir)`; Tresore in Tests mit `Tresor.oeffnenMitIterationen(…, 100_000)`.
- Nur erfundene Begriffe, Inhalte und Passwörter (zentral in `EigeneBegriffeTestdaten` und `TresorTestdaten`).

### 6.2 Eingefroren

- **Ab Abnahme T-1:** `ProfilScannerStand` (wörtliche Kopie), die Ist-Werte in `BegriffeVorabMessungTest` und
  `BegriffeTresorMessungTest`.
- **Ab Abnahme T-2:** `begriffe-negativkorpus.txt`, `BegriffePositivKorpus`, beide Generatoren samt Seeds,
  `BegriffeInhaltFaelle`, `BegriffeInhaltMutationen` samt Seed, `BegriffeMarkierungFaelle`,
  `BegriffeGrenzlastEingaben` samt Formeln, `EigeneBegriffeTestdaten` (Inhalt E1 als Bytes, 10er- und 500er-Satz),
  `BegriffePruefstand` (Referenz, Prüflogik), alle `SIEGEL_*`. Danach erlaubt: `AKTIVE_KATEGORIEN` freischalten,
  Ist-Zahlen eintragen.
- **Immer:** alle Siegel, Korpora, Generatoren, Seeds und Kopien der Vorgänger. **`KernQuellenSiegelTest` bleibt
  ohne Nachtrag** (die neuen Kerndateien liegen in der Ausnahme `profil/`, `ProfilScanner.java` ist Ausnahme).

### 6.3 Umstellregel für Bestandstests (AK-57)

Nur die in Kap. 8.1 genannten Tests werden umgestellt, und nur so: (a) Einfügen der neuen Komponenten
`begriffMerken`, `begriffe`, `statusBegriffe` in ausdrücklich aufgezählte Komponenten- oder Tab-Listen und die daraus
folgenden Zahlen; (b) in Tests, die eine Sitzung über `mitProfilUndTresor` bauen und den Tresor nicht entsperren,
der Anhang ` Scan ohne eigene Begriffe.` an der erwarteten Scanmeldung. Jede Umstellung trägt den Kommentar
`Umgestellt durch eigene-begriffe T-n: <alt> → <neu>` und steht einzeln im Bericht. **Schlägt ein anderer
Bestandstest an, ändert sich eine Fundliste, ein Siegel, ein Profil- oder Tresortext oder eine Meldung des Bestands
ohne Tresor-Anbindung: anhalten, melden.** Kein Test wird gelockert.

## 7. Messplan, Prüfstand, Abnahme

### 7.1 Vermutungen, die T-1 misst

| Nr. | Vermutung (durch Lesen) | Folge bei Abweichung |
|-----|--------------------------|----------------------|
| V-1 | Referenz-Ticket heute (9 Funde, Nachtrag server-hosts T-5): `ArvisPro` im Satz [261, 269) frei, im Pfad im PFAD-Fund; `SRV-APP07` frei; `svc_abr_export` an beiden Stellen (Z. 5 und Z. 8) frei, der PASSWORT-Fund liegt nur über `Sommer2026!` | eine Stelle belegt → Erwartung „bestehender Fund bleibt“, AK-55.2 „vier neue Funde“ wird angepasst und dem Nutzer vor T-3 gemeldet |
| V-2 | Mit dem Prototyp (Profilinhalt E1 + `[KONTO] svc_abr_export`, `ProfilLeser` + `ProfilErkenner`, Quelle im Test umgeschrieben, `TextScanner.luecken` aus einem Test im Paket `recognizer`) genau **vier** neue Funde: PROGRAMM [261, 269), HOST über `SRV-APP07`, KONTO zweimal mit demselben Platzhalter; Platzhalternummern gemessen (P-9); mit Profil B **kein** eigener Fund (alle drei Wörter sind Profil-B-Funde), mit Profil A drei (ohne `ArvisPro`) | Zahl im Bericht; Erwartungen von T-6 nach der Messung |
| V-3 | `ConfidenceLevel.of(0.95) == SICHER` | anhalten |
| V-4 | `ProfilLeser` lädt E1; lädt einen Inhalt nur mit Kopf (ohne Abschnitt) – oder lehnt ihn ab; akzeptiert `profil-name = Eigene Begriffe`, `[HOST]`, `[DBDIENST]`, `wort = Ab`, `wort = 48213`, ein Wort mit 128 Einheiten (und lehnt 129 ab; zählt er Codepoints oder UTF-16?); lehnt `---`, `-ArvisPro` ab (P-6); dasselbe Wort in zwei Abschnitten: abgelehnt oder geladen? je AK-7-Fall: Ablehnung schon durch den Profil-Prüfer oder erst durch die engere Form | Liste im Bericht; Inhalt nur mit Kopf abgelehnt → Sonderfall 1.3 Schritt 1; sonst nur Zuordnung der Gründe |
| V-5 | `ProfilErkenner` mit E1 auf den AK-26-Beispielen: Funde über `ArvisPro` bei `ArvisPro.exe`, `(ArvisPro)`, `„ArvisPro“`, `-ArvisPro`, Emoji davor/dahinter; keine bei `ArvisPros`, `ArvisPro2`, `ArvisPro_x`, `ArvisPro-Server`, `Arvis Pro` | anhalten (Regel 1.4 Schritt 7 neu planen) |
| V-6 | Heute (ohne Begriffe) ist jeder AK-26-Text frei; AK-34-Texte je ein PFAD/URL/EMAIL/HOST-Fund über das Ganze; AK-37 `Passwort: Sommer2026!` genau ein PASSWORT-Fund | gemessener Fund gilt (Bestand geht vor), einzeln berichtet |
| V-7 | Teilüberlappung (AK-35): Über die 22 Mengen mit dem 500er-Satz und an gebauten Fällen (z. B. Begriff `ArvisPro-192` in `ArvisPro-192.0.2.1`) Zahl der Kandidaten, die einen früheren Fund nur teilweise überlappen, mit Typ und Bereich | nur Bericht (G-11) |
| V-8 | Tresor-Schnittstelle wie in `tresor-grundlage` Kap. 2.2 (Abgleichtest kompiliert und läuft: `zustand`, `eintragLesen` liefert `Lesung` mit Kopie, `eintragSchreiben`/`eintragEntfernen`, Ergebnisse, `VERAENDERT` sperrt, `Sitzung.tresorGeaendert`, `TresorTestdaten` mit Fehlerhaken, `oeffnenMitIterationen`); Dauer von `eintragSchreiben` mit 200 000 Byte, Median aus 20, In-Speicher und echte Datei in `@TempDir`, ≤ 150 ms | Abweichung der Schnittstelle → Regel 7.5; Dauer > 150 ms → 1.7 letzter Absatz |
| V-9 | Laufzeit heute: die 11 Eingaben aus `ProfilGrenzlastEingaben` mit dem Maximalprofil (Median aus 5) als Vergleichswert für AK-51 | nur Bericht |
| V-10 | Bestandstests, die Komponenten, Tab-Reihenfolge, Kürzel, `Funktion`-Werte oder Scanmeldungen mit Tresor-Anbindung aufzählen (durch Lesen, nach `tresor-grundlage`) | Kap. 8 ergänzen, vor T-4 melden |

### 7.2 Einfrieren und Differenztest

- **`ProfilScannerStand`** (T-1, Kern-Testbaum, Paket `recognizer`): wörtliche Kopie von `ProfilScanner` (Stand
  T-1). **`ProfilScannerDifferenzTest`** (T-1 angelegt, in T-3 weiter grün): über die 22 Mengen, Server- und
  Profil-Korpora mit Profil A und B ist `new ProfilScanner(standard(), P).scan(t)` gleich
  `new ProfilScannerStand(standard(), P).scan(t)` (Listen gleich, Meldung nur Menge und Index); dazu gleiche
  Ausnahmen (Klasse, Meldung) bei `null`-Argumenten und bei einem werfenden Erkenner.
- **`BegriffeDifferenzTest`** (T-3, Kern, Paket `recognizer`) über die 22 Mengen, Server-, Profil- und
  Begriffe-Korpora und die ersten 20 000 Texte jedes Begriffe-Generators, mit E1 und dem 500er-Satz, ohne Profil, mit
  Profil A und mit Profil B: (1) jeder Fund des Scans ohne eigene Begriffe steht feldgleich im Ergebnis; (2) jeder
  weitere Fund hat die Quelle `eigener-begriff`, einen Typ des Eintrags und überlappt keinen alten Fund; (3) Abdeckung
  neu = alt ∪ eigene Kandidaten; (4) kein weiterer Fund hat die Quelle `zusammengelegt`. Zahl der zusätzlichen Funde
  je Menge exakt festgehalten; jeder zusätzliche Fund in einer Bestandsmenge einzeln im Bericht (Menge, Index,
  Bereich, Typ). Zulässige Ausnahmen: keine.
- **`BegriffeStandSiegelTest`** (T-4, ui): über die Sitzung (`mitProfilUndTresor` → `scanAnfordern` → `ausfuehren`
  → `scanAbgeschlossen`), mit den Siegelwerten aus `TresorStandSiegelTest` (dort eingefroren, hier nur gelesen):
  (a) für **jeden** der acht Zustände (kein Tresor, `ohneDatei`, gesperrt mit vorher gemerkten Begriffen, Tresordatei
  nicht lesbar, ohne Tresor fortgefahren, entsperrt ohne Eintrag, entsperrt nur Kopf, entsperrt „Begriffe nicht
  lesbar“) ist die Scanfunktion des `ScanAuftrag` **dasselbe Objekt** wie die einer Sitzung vor dem Feature
  (`mitProfil`), mit und ohne Profil A/B; (b) für drei Zustände (gesperrt mit Begriffen, entsperrt nur Kopf, Begriffe
  nicht lesbar) zusätzlich alle Siegel über alle Mengen, ohne Profil und für das Referenz-Ticket mit A und B; (c) die
  Erkennerliste ist die von heute. Dauert (b) länger als 15 Minuten: anhalten, melden (keine Menge gekürzt).

### 7.3 Prüfstand (T-2, vor jeder Produktlogik)

- **`EigeneBegriffeTestdaten`** (Kern-Test-JAR): Inhalt E1 als Bytefolge (aus der Anforderung, LF, ohne BOM), der
  10er-Satz (darunter `ArvisPro`, `SRV-APP07`, `svc_abr_export`, `ProjektMerkur`), der 500er-Satz (darunter die drei
  Ticket-Wörter, sonst erfundene Wörter; kein Wort aus der Liste AK-55.4, keines, das ein Wort der Korpora trifft),
  Marke `BegriffMarke7Q`.
- **`begriffe-negativkorpus.txt`** (`src/test/resources/de/skillshield/core/profil/`): mindestens 300 Ticket-Sätze,
  Kategorien (a) bis (f) nach AK-43 je mindestens 20, Format wie die Vorgänger (`# Kategorie:`, `\n`/`\t` als
  Zeichenpaare). Erwartung mit dem 10er-Satz: 0 Funde mit Quelle `eigener-begriff`.
- **`BegriffeNegativGenerator`** (AK-44): fester Seed, 100 000 Wörter und Sätze aus (a) bis (d), (f) und maschinellen
  Fast-Treffern je gemerktem Begriff (Zeichen davor/dahinter, Fortsetzung hinter `-`, `_`, Ziffer, Zeichen gelöscht
  oder ersetzt, Leerzeichen eingefügt). Anzahlen je Kategorie im Bericht. Erwartung 0.
- **`BegriffePositivKorpus`** (AK-45): Java-Klasse, mindestens 40 Fälle mit Fall-ID, Begriffen samt Art, Text mit
  Markierung des erwarteten Bereichs, Typ, Quelle, Stufe; jede Art aus D-5, ein Typ eines Admin-Profils, Randfälle
  aus AK-17, AK-26, AK-28, AK-31, Umlaute, Ersatzzeichenpaare, Textrand, `-ArvisPro`. Kategorien `WORT`, `RAND`,
  `ZUSAMMENSPIEL`.
- **`BegriffePositivGenerator`** (AK-46, OF-9): fester Seed, 100 000 gültige Begriffe (Länge 3 bis 60, Buchstaben
  einschließlich Umlaute und eines Zeichens außerhalb der Grundebene, Ziffern, `_`, inneres `-`; alle fünf festen Arten
  und ein Profiltyp), in Gruppen zu 500 über `mitBegriff` → `inhalt()` → `lesen()` gemerkt und neu gelesen (die
  Prüfung des Inhalts statt 200 000 Tresor-Schreibvorgängen; der Tresor speichert Bytes unverändert, das belegt
  `tresor-grundlage` und hier T-4 mit dem 500er-Inhalt). Je Begriff ein zufälliger Satz aus Füllwörtern (nie gleich
  einem Begriff, gefaltet), Begriff in zufälliger Schreibweise (je Codepoint `Character.toUpperCase/toLowerCase`, nur
  wenn die Faltung gleich bleibt). Erwartung: genau ein Fund über das Wort mit Quelle `eigener-begriff`; Roundtrip
  zeichengleich. Liegt das Wort schon im Scan ohne Begriffe in einem Fund (etwa TOKEN), zählt der Fall als „vom
  Bestand gedeckt“ (Bestandsfund feldgleich, AK-32) und wird gezählt; erwartet sind dort 0 Fälle, jeder Fall steht im
  Bericht (Grenze, kein stilles Weglassen).
- **`BegriffeInhaltFaelle`** (AK-7, AK-8): je ein Inhalt für jeden Ablehnungsfall aus AK-7 und für jede Fehlerart des
  Profil-Prüfers, die fehlerhafte Zeile jeweils mit Marke; erwarteter `Grund`. Dazu gültige Fälle (E1, nur Kopf, 500
  Begriffe, Umlaute, 128 Einheiten).
- **`BegriffeInhaltMutationen`** (AK-9): fester Seed, 10 000 Veränderungen von E1 und dem 500er-Inhalt
  (Byteänderung, -einfügung, -löschung, Abschneiden, Zeilenvertauschung). Siegel über die Inhalte.
- **`BegriffeMarkierungFaelle`** (AK-17, AK-18): Text, Markierung, erwartete `Ablehnung` bzw. erwarteter Bereich.
- **`BegriffeGrenzlastEingaben`** (AK-51): die 11 Eingaben aus `ProfilGrenzlastEingaben` (unverändert, mit dem
  500er-Satz ohne Treffer, erwartete Zahl wie dort) und zwei neue: (1) Füllwörter mit einem Begriff je 100 Zeichen
  (Formel `⌊1 000 000 / 100⌋`); (2) nur Fast-Treffer (0). Je 1 000 000 Zeichen.
- **`BegriffePruefstand`**: unabhängige, langsame Referenz (eigene Wortzerlegung mit `Character.isLetter/isDigit`,
  `_`, `-`, kombinierenden Zeichen, Bindestrich-Rändern, Faltung je Codepoint; eigene Kanonik-Schreibweise als
  Textbaustein) ohne Import aus `EigeneBegriffe`; Gegenproben mit künstlichen Scanfunktionen (alles Fund, nichts Fund,
  falscher Bereich, falsche Quelle) und künstlichen Prüfern (alles gültig, alles abgelehnt) belegen, dass jeder Test
  anschlägt. Die Prüfstandtests laufen gegen `Function<String, List<Finding>>` bzw. `Predicate<byte[]>`;
  `AKTIVE_KATEGORIEN` leer bis T-3.
- **Siegel** über Korpusinhalt, Generatorausgaben, Fallkataloge, Mutationen (`SIEGEL_*`).
- Neue Korpus- und Testdateien bestehen `TestdatenSynthetischTest` und die Korpus-Wächter der Vorgänger unverändert.

### 7.4 Abnahme am Referenz-Ticket (AK-55, T-6)

`BegriffeReferenzTicketTest` (ui, über die Sitzung mit In-Speicher-Tresor): (1) Tresor gesperrt: Funde gleich dem
Siegel, Statuszeile mit Hinweis, Meldung mit „Scan ohne eigene Begriffe.“; (2) entsperrt, `ArvisPro` (Programm),
`SRV-APP07` (Server), `svc_abr_export` (Konto) über `begriffMerken` gemerkt: Fundliste des Scans nur um die
manuellen TEXT-Funde erweitert (P-3); zweiter Scan: die 9 Funde von heute feldgleich plus genau die vier aus V-2
(Typ, Bereich, Konfidenz 0,95, Quelle); `D:\Apps\ArvisPro\logs\export.log` bleibt PFAD; dasselbe nach neuer Sitzung
auf derselben Ablage und Entsperren (AK-25); (3) zweites Ticket aus AK-55.3; (4) alle Wörter aus AK-55.4 stehen
unverändert; (5) mit Profil B alle Profil-Funde unverändert, kein eigener Fund (V-2); Roundtrip jeweils
zeichengleich. Platzhalternummern nach Messung (P-9).

### 7.5 Wenn sich am Tresor etwas ändert

Dieses Feature setzt aus `tresor-grundlage` voraus: `Sitzung.mitProfilUndTresor`, `tresorbedienung().tresor()`,
`tresorGeaendert()`; `Tresor.zustand()` (fünf Werte, nicht blockierend), `eintragLesen(String)` → `Lesung(ergebnis,
Optional<byte[]> Kopie)`, das die Datei bei jedem Aufruf neu liest; `eintragSchreiben(String, byte[])` mit Lesen vor
Schreiben und den Ergebnissen `OK`, `VERAENDERT` (danach gesperrt), `NICHT_GESPEICHERT`, `GRENZE_UEBERSCHRITTEN`,
`GESPERRT`; `Tresor.ohneDatei()` für die älteren Fabriken; die festen Tresor-Texte in `Texte`; `TresorTestdaten`
(Testpasswort, In-Speicher-Ablage mit Fehlerhaken, Zähler) im Test-JAR; `oeffnenMitIterationen`;
`TresorAblage.imOrdner`; die Statuszeile mit `statusLinks`, `statusTresor`, Knopf `tresor` (Alt+O).

- **Nur Namen oder Signaturdetails anders** (z. B. andere Methodennamen, `Lesung` als Klasse statt Record): Der
  T-1-Abgleichtest zeigt es; die Hauptsitzung trägt die Zuordnung als Nachtrag in diesen Plan ein; keine neue
  Freigabe nötig.
- **Bedeutung anders** (z. B. `eintragLesen` liest nicht neu oder hält den Inhalt, kein Lesen vor Schreiben, kein
  Zustand „ohne Tresor fortgefahren“, kein In-Speicher-Testtresor, Schreiben auf dem Ereignis-Thread nicht möglich):
  **anhalten**; architect überarbeitet Kap. 1.6 bis 1.8; geht es um Verhalten, das der Nutzer sieht, legt die
  Hauptsitzung es ihm vor.

## 8. Bestandstests, die sich ändern

### 8.1 Zwangsläufig

| Test | Task | Grund und Änderung |
|------|------|--------------------|
| `FokusreihenfolgeTest` (ui) | T-5 | `begriffMerken` nach `markieren`, `begriffe` nach `tresor` in jeder aufgezählten Liste; Indizes und Zahlen |
| `HauptPanelTresorTest` (ui, aus `tresor-grundlage`) | T-5 | Kinder von `statusLinks` um `statusBegriffe`, `begriffe`; Tab-Zahlen |
| `HauptPanelProfilTest` (ui) | T-5 | Tab-Zahlen (falls dort gezählt; V-10) |

Im Kern: **keine**. `ProfilScannerTest`, `KernQuellenSiegelTest`, `ProfilStandSiegelTest`, alle Differenz- und
Siegeltests der Vorgänger bleiben unverändert grün (Zwei-Argument-Weg unverändert, keine neue Datei außerhalb der
Ausnahmen). `SitzungScanTest.jedeGesperrteFunktionHatEinenSperrgrund…` läuft über `Funktion.values()` und bleibt
gültig, weil die neuen Funktionen immer einen Sperrgrund haben, wenn sie gesperrt sind; die Erwartung
`aktiv == {SCANNEN, EINGABE_BEARBEITEN, ZURUECKSETZEN, BEENDEN}` bleibt, weil ohne Tresor-Anbindung beide neuen
Funktionen gesperrt sind.

### 8.2 Möglich (V, T-1 prüft durch Lesen, endgültig in T-4/T-5)

`SitzungTresorTest`, `TresorbedienungTest` (aus `tresor-grundlage`; Scanmeldung mit Tresor-Anbindung → Regel 6.3 b),
`TastaturTest` (neue Kürzel B und G müssen eindeutig sein; Erwartung: keine Umstellung), `HauptPanelAufbauTest`,
`ZugaenglichkeitTest`, `HtmlAbschaltungTest`, `KlartextFreiheitOberflaecheTest`, `RecordToStringTest`,
`SwingDialogeTest` (nur ergänzt), `SkillShieldAppTest` (Erwartung: unverändert).

## 9. Tasks

Nach jedem Task ist `mvn clean verify` im Wurzelverzeichnis grün. Jeder Task durchläuft engineer → reviewer +
security → qa. Allgemeine Prüfhinweise für alle Tasks: Regeln 6.1 eingehalten; kein regulärer Ausdruck; keine Marke,
kein Begriff, kein Typ- oder Anzeigename in Meldungen, `toString()`, Ausnahmen; `KernQuellenSiegelTest`,
`ArchitekturRegelnTest`, `LeseStellenTest`, Tresor-Wächter ohne Änderung grün; Diff der Bestandstests nur nach 6.3.

### T-1: Messung und Einfrieren (keine Produktänderung)

- **Dateien (nur Testbäume):** Kern (Paket `de.skillshield.core.recognizer`): `ProfilScannerStand.java`,
  `ProfilScannerDifferenzTest.java`, `BegriffeVorabMessungTest.java` (V-1 bis V-7, V-9; Prototyp nach V-2 nur im
  Test); ui: `BegriffeTresorMessungTest.java` (V-8: Schnittstellen-Abgleich und Dauer; echte Datei nur in `@TempDir`).
- **Inhalt:** 7.1, 7.2 erster Punkt. V-10 durch Lesen, Liste im Bericht. Vorbedingungen (V-3, V-5, V-8 Schnittstelle)
  sind harte Prüfungen; die anderen halten Ist-Werte fest.
- **AK:** AK-32 bis AK-35 (Grundlage), AK-51 (Vergleichswert), AK-55 (Messung der vier Funde), AK-57 (Liste der
  Bestandstests).
- **Prüfhinweise:** qa: jede Vermutung mit Ist-Wert bestätigt oder als Abweichung gemeldet (bei Abweichung anhalten,
  bevor T-2 beginnt); Platzhalternummern und Bereiche des Tickets im Bericht. reviewer: `ProfilScannerStand` ist eine
  wörtliche Kopie (Diff gegen das Original nur Klassenname). security: Prototyp und Messtests schreiben nur in
  `@TempDir`/In-Speicher-Ablage; Meldungen ohne Begriffe.

### T-2: Prüfstand Fehlalarm, Treffer, Inhalt, eingefroren (keine Produktänderung)

- **Dateien:** Kern-Testbaum: `EigeneBegriffeTestdaten.java`, `begriffe-negativkorpus.txt`,
  `BegriffePositivKorpus.java`, `BegriffeNegativGenerator.java`, `BegriffePositivGenerator.java`,
  `BegriffeInhaltFaelle.java`, `BegriffeInhaltMutationen.java`, `BegriffeMarkierungFaelle.java`,
  `BegriffeGrenzlastEingaben.java`, `BegriffePruefstand.java` (Referenz, Gegenproben), `BegriffePruefstandTest.java`
  (Mindestzahlen, Kategorien, Siegel, Gegenproben, Referenz gegen alle Kataloge; Tests gegen das Produkt über
  `AKTIVE_KATEGORIEN` leer vorbereitet), `BegriffeReferenzUnabhaengigkeitTest.java`.
- **Inhalt:** 7.3.
- **AK:** AK-7, AK-8, AK-9 (Kataloge), AK-17, AK-18 (Kataloge), AK-26 (Fälle), AK-43 bis AK-46 (Prüfstand), AK-51
  (Eingaben), AK-57 (Testdaten erfunden).
- **Prüfhinweise:** reviewer: Kategorien und Mindestzahlen, Referenz unabhängig vom Produkt, Gegenproben schlagen an,
  Formeln der Grenzlast hergeleitet. security: alle Wörter erfunden, keine echten Namen, Marke nur im Testcode. qa:
  Anzahlen je Kategorie, Siegel, Laufzeit der Generatoren.

### T-3: Kern – Eintrag, Begriffsregel, Erkenner, letzte Lückenstufe

- **Dateien:** `core/…/profil/EigeneBegriffe.java` (neu), `core/…/profil/package-info.java`,
  `core/…/recognizer/ProfilScanner.java`; Tests `EigeneBegriffeInhaltTest` (AK-7 Katalog mit `Grund`, AK-22
  kanonische Bytes = E1 nach Merken in dieser Reihenfolge, Schreiben → Lesen gleich bei 0, 2, 500 Begriffen und
  Umlauten, ungünstigste Größe < 256 KiB, UTF-8-Kodierer), `EigeneBegriffeFuzzTest` (AK-9: 10 000 Mutationen, nie eine
  Ausnahme, je < 1 s), `EigeneBegriffeMarkierungTest` (AK-17, AK-18, AK-19, AK-20, AK-47 auf Kernebene),
  `EigeneBegriffeErkennerTest` (AK-23, AK-26 bis AK-28, AK-31, Quelle, 0,95, leerer Erkenner bei 0 Begriffen),
  `ProfilScannerStufenTest` (Stufen, Index in Ausnahmemeldung, AK-34 bis AK-37, Vorrang Profil A/B),
  `BegriffeDifferenzTest` (7.2), `ProfilScannerDifferenzTest` weiter grün, Freischaltung aller Kategorien in
  `BegriffePruefstandTest` (AK-43 bis AK-46 gegen das Produkt), `BegriffeGrenzenTest` (`bekannteGrenze_g1_…`,
  `g2`, `g3`, `g4`, `g6`, `g7`, `g11`), Ergänzung `KlartextFreiheitTest` (Marke in Begriffen und Inhalten aller Fälle:
  `toString` von `EigeneBegriffe`, `Begriff`, `Markierung`, Erkenner; Ausnahmen; gekapselte RuntimeException).
- **AK:** AK-5 (Prüfung), AK-7, AK-8 (Kern), AK-9, AK-17 bis AK-20 (Kern), AK-22 (Bytes), AK-23, AK-26 bis AK-28,
  AK-29 (Positivkorpus), AK-31 bis AK-37, AK-43 bis AK-47, AK-48 (Kern), AK-49, AK-51 (Aufbau < 1 s), AK-56 (Javadoc
  Kern).
- **Prüfhinweise:** reviewer: Zwei-Argument-Konstruktor von `ProfilScanner` liefert nachweislich dasselbe wie die
  Kopie; Lückenregel je Stufe; keine Änderung an `ProfilLeser`, `ProfilErkenner`, `Abschnitt`, `ProfilZeichen`
  (Diff leer); Javadoc nennt D-1 bis D-14 und G-Liste. security: keine Ausgabe mit Inhalt; Kanonik verhindert
  unverstandene Inhalte; `DBDIENST` und eingebaute Typen abgelehnt; kein `java.nio`/`java.io` im Kern. qa:
  Differenztest 0 Abweichungen, Zahl der zusätzlichen Funde je Menge, Prüfstand vollständig aktiv, Laufzeiten.

### T-4: Oberflächenlogik – Zustände, Scan, Merken, Liste, Entfernen (ohne Swing)

- **Dateien:** `ui/…/logik/{Begriffsbedienung, Begriffszustand, Begriffsart, Begriffsliste}.java` (neu),
  `ui/…/logik/{Sitzung, Funktion, Texte, Dialoge}.java`; Tests mit In-Speicher-Tresor (`TresorTestdaten`,
  `oeffnenMitIterationen`): `BegriffsbedienungTest` (Zustände aller sechs Werte, Texte, Lesezeitpunkte, kein Lesen
  beim Scan – Zähler der Ablage, kein Schreiben ohne Merken/Entfernen, AK-2, AK-5 Eintrag byte-gleich),
  `SitzungBegriffeTest` (AK-3, AK-4 Meldung, AK-6, AK-11, AK-12 mit zwei `Tresor` auf derselben Ablage, AK-13,
  AK-14 mit Attrappe, AK-16, AK-18 keine Markierung, AK-19, AK-20, AK-21 mit Fehlerhaken „kein Schreibrecht“,
  „Datenträger voll“ und zweitem Programm mit geändertem Passwort, AK-24, AK-30, AK-36 Zustände unabhängig, AK-38,
  AK-52 `typBeschriftung`), `BegriffsartTest` (AK-15 mit/ohne Profil A, Profil mit `DBDIENST`),
  `BegriffslisteTest` (AK-39 Reihenfolge, Leertext; AK-40, AK-41, AK-42), `BegriffeTresorFormatTest` (AK-22 über den
  Tresor: E1-Bytes, 500er-Inhalt, Umlaute, neu entsperren), `BegriffeStandSiegelTest` (7.2), Ergänzungen
  `KlartextFreiheitOberflaecheTest` (Marke in Begriffen, Arten, Inhalten; alle Meldungen, Sperrgründe,
  `toString`), `RecordToStringTest`; Umstellungen nach 8.2 (b), falls sie anschlagen.
- **AK:** AK-2 bis AK-6, AK-8 (ui), AK-11 bis AK-16, AK-18 bis AK-22, AK-24, AK-30, AK-33, AK-36, AK-38 bis AK-42,
  AK-46 (Tresor-Roundtrip 500), AK-48 (ui), AK-50 (kein Schreiben ohne Handlung), AK-52 (Logik), G-5, G-7, G-8, G-9,
  G-12 (`bekannteGrenze…`).
- **Prüfhinweise:** reviewer: keine Swing-Klasse in `logik`; Scanfunktion ohne Begriffe objektgleich; Markierung vor
  dem Schreiben; kein `eintragSchreiben` im Zustand „Begriffe nicht lesbar“; ältere Fabriken unverändert (Bestandstests
  der Sitzung ohne Änderung grün). security: Bytes nach Gebrauch überschrieben, `verwerfen()` bei jedem Nicht-
  ENTSPERRT und beim Beenden, kein Begriff in Meldung/Sperrgrund/Fehlerdialog, Tresortexte unverändert übernommen.
  qa: Siegel aller geprüften Zustände gleich T-1 von `tresor-grundlage`; Laufzeit des Siegeltests im Bericht.

### T-5: Oberfläche – Statuszeile, Knöpfe, Merken-Dialog, Liste (Swing)

- **Dateien:** `ui/…/swing/{BegriffMerkenFormular, BegriffeListePanel}.java` (neu),
  `ui/…/swing/{SwingDialoge, HauptPanel, FundeBereich}.java`; Tests `BegriffMerkenFormularTest` (keine Vorauswahl,
  „Merken“ erst nach Wahl, Esc/Schließen = Abbrechen, Fokus, zugängliche Namen, HTML aus, kein Kopieren),
  `BegriffeListePanelTest` (reiner Text auch für `<b>x</b>` über ein direkt gebautes Modell – P-8, kein
  `TransferHandler`, „Entfernen …“ nur mit Auswahl, Bestätigung, Zahl), `HauptPanelBegriffeTest` (Etikett mit allen
  Zustandstexten, Knöpfe, Kürzel Alt+B und Alt+G, Sperrgründe, Tab-Reihenfolge, Anzeigenamen in der Fundtabelle),
  `SwingDialogeTest` ergänzt (Bestätigung mit Vorgabe „Abbrechen“), `BegriffDialogTest` (nur mit Bildschirm, sonst
  `Assumptions` → „nicht geprüft“), Ergänzungen `HtmlAbschaltungTest`, `ZugaenglichkeitTest`, `TastaturTest`
  (nur falls nötig); Umstellungen nach 8.1.
- **AK:** AK-2, AK-4 (Anzeige), AK-6, AK-11, AK-13, AK-14, AK-15, AK-27 (Anzeigename), AK-39 (Darstellung), AK-40,
  AK-48 (Titel, Statuszeile), AK-52, AK-53.
- **Prüfhinweise:** reviewer: keine Logik in Swing-Klassen; Ergebnisse nur auf dem Ereignis-Thread; Umstellungen nur
  nach 6.3 (a). security: HTML aus in Etikett, Liste, Renderer, Kurzinfo; keine Zwischenablage aus der Liste; feste
  Titel. qa: Bedienung ohne Maus (Alt+B, Alt+G, Pfeiltasten, Enter, Esc); Bestandstests grün bis auf die benannten
  Umstellungen; übersprungene Dialogtests als „nicht geprüft“ im Bericht.

### T-6: Gesamtnachweis – echte Datei, Neustart, Referenz-Ticket, Grenzlast, Anleitung

- **Dateien:** `docs/betrieb/eigene-begriffe-anleitung.md` (neu); Tests: `BegriffeDateiTest` (ui, echter `Tresor`
  über `TresorAblage.imOrdner(@TempDir)`: AK-1 – nach Merken und Entfernen genau die Tresordatei im Ordner, keine
  Begriffsdatei, die Datei enthält weder `ArvisPro`, `SRV-APP07`, `PROGRAMM`, `egal` noch die Marke als Bytefolge;
  AK-10 – `skillshield-profil.txt` im selben Testordner byte- und zeitgleich; AK-21 echte Fehler soweit anlegbar),
  `BegriffeNeustartTest` (AK-25: zweite Sitzung auf derselben Ablage, mit und ohne Entsperren),
  `BegriffeReferenzTicketTest` (7.4, AK-29, AK-55), `BegriffeGrenzlastTest` (Kern: alle 13 Eingaben aus
  `BegriffeGrenzlastEingaben`, Scan, Pseudonymisierung, Rückübersetzung je < 2 s, exakte Fundzahl; ohne Begriffe
  Median ≤ 1,25 × V-9 + 50 ms), `BegriffeAnleitungTest` (Kern, liest `../docs/betrieb/eigene-begriffe-anleitung.md`:
  der ```` ```begriffe ````-Block besteht `lesen`; jedes Merk-Fehlerbeispiel liefert die genannte `Ablehnung`),
  `BegriffeGrenzenVollstaendigTest` (jede G-1 bis G-12 hat einen Test `bekannteGrenze_gN_…`; G-10 in
  `BegriffeGrenzenTest` als Nachweis, dass nur `scan(String)` die Begriffe kennt), `BegriffeVerdrahtungTest` (app:
  der Produktweg baut die Sitzung mit Tresor-Anbindung; Erwartung ohne Produktänderung in `app`).
- **Inhalt der Anleitung (AK-54):** was „Begriff merken“ tut; Merken, Ansehen, Entfernen; Wirkung ab dem nächsten
  Scan; mögliche und unmögliche Begriffe (ganzes Wort, 3 bis 128 Zeichen, ein Buchstabe, keine Wortgruppen); ein
  Begriff je Wort, Schreibweise egal; verschlüsselt im Tresor, Passwort bei jedem Start, vergessenes Passwort =
  Begriffe verloren; ohne Tresor läuft der Scan wie bisher ohne eigene Begriffe, Erkennen an der Statuszeile;
  Unterschied zum Admin-Profil (Vorrang); Grenzen G-1 bis G-12; Beispiel mit erfundenen Namen; Merk-Fehlerbeispiele.
- **AK:** AK-1, AK-10, AK-21 (Datei), AK-22 (Datei), AK-25, AK-29, AK-32 (Endstand), AK-49, AK-50, AK-51, AK-54,
  AK-55, AK-56 (Vollständigkeit), AK-57 (Abschlussbericht).
- **Prüfhinweise:** security: Dateitests nur in `@TempDir`; Suche nach Klartext in der Tresordatei; `SpurenfreiheitIT`
  unverändert grün; keine Tresordatei im Repository. reviewer: Anleitung stimmt mit Texten und Regeln überein. qa:
  Gesamtbericht mit allen Präzisierungen, Grenzen, gemessenen Zeiten, übersprungenen Tests, Bestandsumstellungen,
  den vier neuen Ticket-Funden und den Platzhalternummern.

### Zuordnung AK → Task

| AK | Task | AK | Task | AK | Task |
|----|------|----|------|----|------|
| 1 | T-4, T-6 | 20 | T-2, T-3, T-4 | 39 | T-4, T-5 |
| 2 | T-4, T-5 | 21 | T-4, T-6 | 40 | T-4, T-5 |
| 3 | T-4 | 22 | T-3, T-4, T-6 | 41 | T-4 |
| 4 | T-4, T-5 | 23 | T-3 | 42 | T-4 |
| 5 | T-3, T-4 | 24 | T-4 | 43 | T-2, T-3 |
| 6 | T-4, T-5 | 25 | T-6 | 44 | T-2, T-3 |
| 7 | T-2, T-3 | 26 | T-2, T-3 | 45 | T-2, T-3 |
| 8 | T-2, T-3, T-4 | 27 | T-3, T-5 | 46 | T-2, T-3, T-4 |
| 9 | T-2, T-3 | 28 | T-3 | 47 | T-3 |
| 10 | T-6 | 29 | T-3, T-6 | 48 | T-3, T-4, T-5 |
| 11 | T-4, T-5 | 30 | T-4 | 49 | T-3 bis T-6 |
| 12 | T-4 | 31 | T-3 | 50 | T-4, T-6 |
| 13 | T-4, T-5 | 32 | T-1, T-3, T-6 | 51 | T-1, T-2, T-3, T-6 |
| 14 | T-4, T-5 | 33 | T-1, T-3, T-4 | 52 | T-4, T-5 |
| 15 | T-4, T-5 | 34 | T-1, T-3 | 53 | T-5 |
| 16 | T-4 | 35 | T-1, T-3 | 54 | T-6 |
| 17 | T-2, T-3 | 36 | T-3, T-4 | 55 | T-1, T-6 |
| 18 | T-2, T-3, T-4 | 37 | T-3 | 56 | T-3 bis T-6 |
| 19 | T-3, T-4 | 38 | T-4 | 57 | T-1 bis T-6 |

## 10. Grenze → Test

| Grenze | Test (`bekannteGrenze_gN_…`) | Task |
|--------|------------------------------|------|
| G-1 nur ganze Einzelwörter | `BegriffeGrenzenTest` (`Projekt Merkur`, `Arvis Pro` abgelehnt) | T-3 |
| G-2 nur bis zum ersten Nicht-Wortzeichen | `BegriffeGrenzenTest` (`ArvisPro.exe`, `ArvisPro-Server`) | T-3 |
| G-3 Begriff in einem früheren Fund | `BegriffeGrenzenTest` (Pfad, URL, E-Mail) | T-3 |
| G-4 kein Wörterbuch | `BegriffeGrenzenTest` (`Export`, AK-47) | T-3 |
| G-5 gleichzeitige Programme | `SitzungBegriffeTest` (zwei `Tresor`, Wirkung erst nach Neu-Lesen) | T-4 |
| G-6 `egal` = einfache Kleinschreibung | `BegriffeGrenzenTest` (`ß`/`SS`, zwei Platzhalter) | T-3 |
| G-7 Eintrag gehört dem Programm | `BegriffeGrenzenTest` (Kommentar, BOM, CRLF → nicht lesbar), `BegriffsbedienungTest` (byte-gleich) | T-3, T-4 |
| G-8 ohne Tresor keine Begriffe | `SitzungBegriffeTest` | T-4 |
| G-9 je Benutzer/Rechner, ab nächstem Scan | `SitzungBegriffeTest` (aktuelle Fundliste unverändert) | T-4 |
| G-10 nur Text | `BegriffeGrenzenTest` | T-6 |
| **G-11 (neu)** Teilüberlappung: nur das Stück außerhalb des früheren Fundes, mit eigenem Typ | `BegriffeGrenzenTest` (Fall aus V-7) | T-3 |
| **G-12 (neu)** Begriffe als `String` im Speicher bis zur Speicherbereinigung | `SitzungBegriffeTest` (Verweise nach Sperren verworfen; `String` nicht prüfbar) | T-4 |

## 11. Antworten auf die offenen Punkte

### An den architect (OF-1 bis OF-9, entschieden)

- **OF-1 Tresor-Schnittstelle:** nur `Tresor.zustand()`, `eintragLesen("begriffe")`, `eintragSchreiben("begriffe",
  …)` über die von `mitProfilUndTresor` übergebene Instanz; `eintragEntfernen` wird nicht gebraucht (der Eintrag bleibt
  mit Kopf bestehen). Keine eigene Lese- oder Schreibstelle, keine neue Wächter-Ausnahme (1.1, 1.6, 7.5).
- **OF-2 Prüfer:** `ProfilLeser.lesen(bytes, Konstante)` unverändert; die Profil-Lesestelle bleibt unberührt; engere
  Form und Kanonik in `EigeneBegriffe` (1.3).
- **OF-3 Erkenner und Zusammenspiel:** Stufen-Konstruktor in `ProfilScanner`, letzte Lückenstufe (1.2). Konfidenz
  0,95 (`sicher`). Erkenner wird bei jedem Neu-Lesen neu gebaut und ist unveränderlich; die Sitzung wählt die
  Scanfunktion bei jedem `scanAnfordern`, ihre Zustandsmaschine bleibt. Teilüberlappung: Lückenregel, gemessen in
  T-1 (V-7), G-11. **Keine Änderung am `ConflictResolver`.**
- **OF-4 Oberfläche:** 1.7 bis 1.9. „Begriff merken“ nur nach einem gültigen Scan (P-1), Bedienbarkeit über
  `Bedienzustand` mit neuen `Funktion`-Werten. Die fünf festen Beschriftungen stehen in `Begriffsart`, nicht in
  `Beschriftungen` (`BeschriftungenTest` unverändert).
- **OF-5 Anzeigenamen:** eingebaut > Admin-Profil > eigene Begriffe > feste Arten > Typname (1.6).
- **OF-6 Zustände:** Tabelle 1.6, abgeleitet bei jedem Aufruf aus `tresor.zustand()` und dem gelesenen Stand;
  Wechsel über `tresorGeaendert()`; `VERAENDERT` beim Schreiben → Zustand „Tresor gesperrt“, Begriffe verworfen.
- **OF-7 Neu lesen:** jede Lesung ist `eintragLesen`, das selbst neu liest (Regel D-10 des Tresors); dieses Feature
  hält keine Bytes, nur den geprüften Stand.
- **OF-8 Anleitung:** `docs/betrieb/eigene-begriffe-anleitung.md` (neben Profil- und Tresor-Anleitung, nicht
  ausgeliefert); Prüfung durch `BegriffeAnleitungTest` (T-6).
- **OF-9 Laufzeit der Prüfstände:** Fuzz und Positiv-Generator prüfen den Inhalt im Kern ohne Tresor
  (`lesen`/`inhalt`); der Tresor-Roundtrip wird mit E1, dem 500er-Inhalt und Umlauten über den In-Speicher-Tresor mit
  100 000 Iterationen belegt (T-4) und einmal über die echte Datei (T-6).

### An security (vorbereitet)

S-1 bis S-4: Kap. 5.

### Kritische Prüfung „nur ganze Einzelwörter“ (OF-F3, G-1)

Geplant ist die kleinere Variante. Falls Wortgruppen mit Leerzeichen (zum Beispiel `Projekt Merkur`) doch unterstützt
würden:

- **Aufwand:** etwa ein bis zwei zusätzliche Tasks. Der Profil-Erkenner kennt nur Einzelwörter (Profil G-2), und das
  Profilformat erlaubt in `wort` kein Leerzeichen; eine Änderung am Profilformat schließt die Anforderung aus. Nötig
  wären daher ein eigener Schlüssel nur für den Eintrag (zum Beispiel `gruppe = Projekt Merkur`) mit eigener Prüfung
  neben dem Profil-Prüfer, ein eigener Wortfolgen-Abgleich (erstes Wort nachschlagen, die nächsten höchstens drei
  Wörter vergleichen, linear), Regeln für Trenner (ein Leerzeichen, mehrere, Tabulator, Zeilenumbruch, geschütztes
  Leerzeichen, Bindestrich) und eigene Kategorien im Prüfstand. Damit wären es mehr als sechs Tasks.
- **Risiko:** Fehlalarme sinken eher (alle Wörter müssen passen). Neue Risiken: (1) Uneinheitliche Trenner im Text
  führen zu Lücken (`Projekt  Merkur` mit zwei Leerzeichen, Zeilenumbruch dazwischen). (2) Steht ein Teilwort im
  Admin-Profil oder in einem früheren Fund, schneidet die Lückenregel die Gruppe auf; übrig bliebe zum Beispiel
  `Projekt ` mit Leerzeichen als eigener Fund, und der Fachbegriff „Projekt“ würde ersetzt (verletzt die
  Strukturerhaltung). Das müsste eigens geregelt werden.
- **Empfehlung:** jetzt bei Einzelwörtern bleiben; bei Bedarf ein eigenes Folgefeature mit eigener Fehlalarmmessung.
  Bis dahin: den Namensteil merken, wenn er selbst ein Name ist (`Merkur`), oder von Hand markieren.

## 12. Abweichungen von der Anforderung, Präzisierungen, neue Grenzen

- **Module:** `skillshield-app` ändert sich voraussichtlich nicht (V); die Verdrahtung kommt aus `tresor-grundlage`.
  Zusätzlich betroffen ist `ProfilScanner` (Kern, nicht versiegelt), nicht nur die in der Anforderung genannten Teile.
- **P-1 Merken nur nach einem gültigen Scan:** Merken schützt die Stelle im aktuellen Text wie eine manuelle
  Markierung (D-8), und die manuelle Markierung braucht einen gültigen Scan. Vor dem ersten Scan ist „Begriff merken“
  gesperrt (Sperrgrund „Erst scannen“).
- **P-2 AK-13:** Bedienbar ist „Begriff merken“ nach Zustand, nicht nach der Auswahl (wie „Markierung als Fund
  hinzufügen“); bei leerer Auswahl erscheint nur die bekannte Statusmeldung, kein Dialog, nichts im Tresor.
- **P-3 „Fundliste unverändert“ (AK-16, AK-24, AK-55.2):** bis auf die manuellen TEXT-Funde, die D-8 verlangt.
- **P-4 Lesezeitpunkte:** zusätzlich nach jeder Tresor-Handlung (Einrichten, Passwort ändern, Zurücksetzen), damit
  nach einem Zurücksetzen keine alten Begriffe gelten.
- **P-5 Kanonische Form:** Der Eintrag muss byte-gleich der Programm-Form sein (strenger als D-2; Kommentare, BOM, CR,
  Leerzeilen, andere Reihenfolge → „Begriffe nicht lesbar“). Dasselbe Wort in zwei Abschnitten und `[DBDIENST]` →
  „nicht lesbar“.
- **P-6 Ganzes Wort** im Sinn des Erkenners (Bindestriche am Laufrand zählen nicht): `-ArvisPro` im Text erlaubt die
  Markierung `ArvisPro`.
- **P-7 Länge** in UTF-16-Einheiten (`String.length()`), wie beim Profil.
- **P-8 AK-39 `<b>x</b>`** kann kein gültiger Begriff sein (`<`, `>`, `/` sind keine Wortzeichen); die Darstellung als
  reiner Text wird mit einem direkt gebauten Listenmodell geprüft (wie Profil P-3).
- **P-9 Platzhalternummern:** globaler Zähler; `[[PROGRAMM_1]]` gilt im Einzelsatz, im Ticket nach Messung (V-2).
- **P-10 AK-21 „Tresordatei verändert“:** nachgestellt durch ein zweites `Tresor`-Objekt mit geändertem Passwort
  (Ergebnis `VERAENDERT`).
- **P-11 Hinweise:** Ablehnungen beim Merken als Statusmeldung (kein Dialog); Speicherfehler als Statusmeldung und
  Fehlerdialog (wie bei der Zwischenablage).
- **P-12** Die Meldung nach dem Merken nennt weder Begriff noch Art (AK-48: keine Typnamen in Meldungen).
- **P-13** Die Liste erlaubt kein Kopieren in die Zwischenablage (S-2).
- **P-14 Ältere Sitzungsfabriken** (`standard`, `mitProfil`, Testkonstruktor) zeigen den Zustand „Tresor nicht
  eingerichtet“, hängen aber keinen Hinweis an die Scanmeldung; nur der Produktweg (`mitProfilUndTresor`) tut es.
  Grund: wörtliche Scanmeldungen in rund 165 Prüfstellen der Bestandstests.
- **AK-46 (OF-9):** Merken und Neu-Lesen im Generator über die Inhaltsprüfung statt über den Tresor (vom
  product-owner ausdrücklich zur Entscheidung gestellt).
- **Neue Grenzen:** G-11, G-12 (Kap. 10); Nachtrag in die G-Liste der Anforderung durch die Hauptsitzung.

## 13. Risiken

- **R-1 Tresor-Schnittstelle weicht ab** (Plan statt Code): T-1 Abgleichtest, Regel 7.5.
- **R-2 Schreibdauer auf dem Ereignis-Thread** (V-8): Messung mit Schwelle; Umplanung ohne neuen Task.
- **R-3 Laufzeit der Siegel- und Differenztests** (22 Mengen × Profil ohne/A/B × zwei Begriffssätze; Sitzung in drei
  Zuständen): Zeiten im Bericht; über 15 Minuten je Test: melden, nichts kürzen.
- **R-4 Bestandstests der Oberfläche** (Tab-Listen, Statuszeile): Umstellregel 6.3; jede weitere Abweichung wird
  gemeldet.
- **R-5 Überraschungen des Profil-Prüfers** (V-4, z. B. Inhalt nur mit Kopf abgelehnt, andere Längenzählung):
  Sonderfall in `EigeneBegriffe`, nie Änderung an `ProfilLeser`.
- **R-6 Positiv-Generator trifft Bestandsformen** (ein zufälliges Wort sieht wie ein Token aus): gezählt und berichtet,
  Alphabet so gewählt, dass Erwartung 0 ist.

## 14. Abweichungen von Plan.md

Keine über `tresor-grundlage` und `profil-grundlage` hinaus. Plan.md Kap. 6 sieht Custom-Erkenner und Profile vor; die
eigenen Begriffe sind ein Profil in fester Form, gespeichert im Tresor (Kap. 11). Modulrichtung (Kap. 5) unverändert,
keine neue Abhängigkeit.

## 15. Zur Freigabe durch den Nutzer

1. **Nur ganze Einzelwörter (keine Wortgruppen wie „Projekt Merkur“).** Wortgruppen kosteten ein bis zwei Tasks mehr
   und brächten eigene Risiken (Trenner, aufgeschnittene Gruppen, Fachbegriff „Projekt“ würde ersetzt).
   **Empfehlung: Einzelwörter; Wortgruppen bei Bedarf als eigenes Folgefeature.**
2. **Kleine Änderung an `ProfilScanner`** (ein zusätzlicher Konstruktor für eine zweite Lückenstufe). Er ist nicht
   versiegelt; der bisherige Weg wird mit einer eingefrorenen Kopie als unverändert nachgewiesen; das Herzstück
   (`TextScanner`, `ConflictResolver`) bleibt byte-gleich, das Kern-Siegel ohne Nachtrag. **Empfehlung: ja.**
3. **„Begriff merken“ erst nach einem Scan**, weil Merken auch die Stelle im aktuellen Text sofort schützt (wie
   „Markierung als Fund hinzufügen“). **Empfehlung: ja.**
4. **Strenge Form des Tresor-Eintrags:** Nur was das Programm selbst so geschrieben hat, gilt als lesbar; alles andere
   ist „Begriffe nicht lesbar“ und wird nie verändert. Für den Anwender ohne Folgen. **Empfehlung: ja.**
5. Keine neue Bibliothek, kein Build-Plugin, kein Netzwerkzugriff, keine eigene Datei – dafür ist keine Freigabe
   nötig.

## Freigabe durch den Nutzer (03.12.2026)

Anforderung und Plan sind „wie empfohlen“ freigegeben. Ausdrücklich gewählt: **nur Einzelwörter** (Wortgruppen bei
Bedarf als eigenes Folgefeature) und **Scan läuft ohne entsperrten Tresor weiter, mit Hinweis** in der Statuszeile und
nach jedem Scan. Damit gelten auch: kleine Änderung an `ProfilScanner` (nicht versiegelt, alter Weg per eingefrorener
Kopie als unverändert nachgewiesen), „Begriff merken“ erst nach einem Scan, strenge Form des Tresor-Eintrags.
Vorgaben des Nutzers: Ersetzung nach Art, rückübersetzbar, Ablage verschlüsselt im Tresor.
Gebaut wird nach Abschluss von `tresor-grundlage`.

## Nachtrag der Hauptsitzung (04.12.2026): Abgleich mit tresor-grundlage T-4

Vorgriff auf den Abgleich in T-1 dieses Features: Nach dem Ergebnis `VERAENDERT` ist der Tresor nicht immer
„gesperrt“ (Kap. 1.6, Text bei der Zustandstabelle): Der gemerkte Schlüssel ist verworfen, der Zustand folgt der
frischen Datei und kann auch `KEIN_TRESOR` oder `NICHT_LESBAR` sein. Die Begriffsbedienung bildet Zustand und Text
immer aus `tresor.zustand()`, nie allein aus dem Ergebnis. `Lesung` bekommt eine Methode zum Überschreiben ihrer
internen Kopie; dieses Feature ruft sie nach dem Auswerten des Eintrags auf.

## Nachtrag der Hauptsitzung zu T-1 (04.12.2026) – gilt vorrangig

reviewer FAIL (zwei Mängel), security PASS (zwei Hinweise „niedrig“). Die Messungen V-1 bis V-9 bestätigen die
Vermutungen des Plans (am Referenz-Ticket genau vier neue Funde; alle bisherigen Funde feldgleich). Festlegungen:

1. **Konstruktor für die letzte Lückenstufe (ändert Kap. 1.2 für T-3).** Der Bestandstest
   `ProfilScannerTest` ruft `new ProfilScanner(basis, null)`. Ein zweiter Konstruktor mit zwei Parametern
   (`TextScanner, List<…>`) würde diesen Aufruf mehrdeutig machen und einen Bestandstest brechen. Deshalb bekommt der
   neue Konstruktor **drei** Parameter: `ProfilScanner(TextScanner basis, Recognizer profil, Recognizer begriffe)`
   (`begriffe` darf `null` sein = keine Stufe). Der bestehende Zwei-Parameter-Konstruktor bleibt unverändert. Kein
   Bestandstest im Kern wird umgestellt (Kap. 8.1 bleibt gültig).
2. **V-7, Rest-Fund mit Bindestrich neben einer IP** (`ArvisPro-192.0.2.47`, `…47-ArvisPro`): bleibt wie gemessen,
   das ist die schon geplante Grenze G-11. Kein Eingriff; im Abnahmebericht und in der Anleitung (T-6) nennen.
3. **Regel 6.1 gilt streng in allen Tasks:** keine `assertEquals`/`assertArrayEquals` auf Fundwerten, Begriffen oder
   Texten mit Begriffen; stattdessen `assertTrue(….equals(…), "<Fall-ID>")`. Eine Prüfung „toString ohne Inhalt“ muss
   einen Inhalt verwenden, der die gesuchte Marke wirklich enthält.
4. **Für T-2 und T-3 (security H-1, H-2, H-6; engineer-Befund):** Die engere Form für den Tresor-Eintrag `begriffe`
   prüft selbst und vor dem Profil-Prüfer, byte-genau gegen die Kanonik: nur `wort`-Einträge, nur die erlaubten Typen
   (kein `[DBDIENST]`, wie S-3 es festlegt), Wortlänge ≤ 128 **UTF-16-Einheiten** (der Profil-Prüfer zählt
   Codepoints), höchstens 500 Wörter, höchstens 256 KiB (der Tresor nimmt bis 1 MiB an), kein BOM, kein CRLF, keine
   Kommentare/Leerzeilen, feste Kopf- und Abschnittsreihenfolge, kein `praefix`/`muster`/`kontext`/`ausser`/
   `stufe wahrscheinlich`/`schreibweise genau`. T-2 friert jeden dieser Fälle als eigenen Inhaltsfall mit Ablehnung
   ein. Beim Merken gilt dieselbe Randbehandlung wie beim Finden (kein Begriff wird gespeichert, den der Erkenner nie
   findet). Das 500er-Wortset des Prüfstands enthält die drei Ticket-Wörter nur gezielt.
5. **Für T-3 und T-4 (security H-3, H-4):** Bytes aus `Lesung` sofort nach dem Auswerten mit
   `Lesung.ueberschreiben()` leeren, Schreibpuffer nach Gebrauch überschreiben (harte Prüfung im Test). Nach
   `VERAENDERT` Begriffe und Erkenner in jedem Folgezustand verwerfen, Anzeige aus `tresor.zustand()`; nach
   `NICHT_GESPEICHERT` den neuen Begriff nicht in den laufenden Erkenner übernehmen. Je Folgezustand ein Test.
6. **Angenommene Abweichungen in T-1:** Tests im Paket `de.skillshield.core` mit öffentlicher Testhilfe
   `BegriffeStufenHilfe` im Paket `recognizer`; Laufzeiten V-9 als Ist-Werte im Javadoc (Vergleichswert für T-6).

## Nachtrag der Hauptsitzung zu T-1, Abnahme (04.12.2026)

T-1 ist abgenommen (reviewer, security, qa PASS nach Durchlauf 2). qa konnte V-10/AK-57 nicht prüfen, weil die Liste
nur im Bericht des engineers stand. Sie wird hier festgehalten (Lesebefund des engineers, **nicht geprüft**; jeder
spätere Task nennt seine tatsächlichen Umstellungen einzeln):

- ui: `FokusreihenfolgeTest`, `HauptPanelTresorTest`, `HauptPanelProfilTest`, `TastaturTest` (Zahl der Schaltflächen
  und Mnemonics; frei sind B und G), `HtmlAbschaltungTest`, `ZugaenglichkeitTest`, `SitzungTresorTest`,
  `TresorbedienungTest`, `TresorZustandSiegelTest`, `TresorStandSiegelTest`, `RecordToStringTest`, `SwingDialogeTest`,
  `KlartextFreiheitOberflaecheTest`, `SitzungScanTest`, `ManuellerFundTest`.
- app: `SkillShieldAppTest`.
- Kern: keine Umstellung (Nachtrag zu T-1, Punkt 1).

Gemessene Vergleichswerte V-9 (Scan je Eingabe 0–10, Median aus 5, ms): 312, 306, 268, 250, 278, 301, 244, 583, 277,
307, 335; Pseudonymisieren und Rückübersetzen höchstens 8 ms.

## Nachtrag der Hauptsitzung zu T-2 (04.12.2026) – gilt vorrangig

reviewer FAIL (fünf Mängel), security FAIL (ein Mangel „mittel“, vier „niedrig“; nichts mit Schwere „hoch“). Der
Inhaltskatalog deckt die engere Form vollständig ab, die Referenz ist richtig, die Gegenproben schlagen an.
Festlegungen für Durchlauf 2:

1. **Ordner des Negativkorpus:** `src/test/resources/de/skillshield/core/begriffe/` mit eigenem
   `BegriffeKorpusWaechterTest` (statt `profil/`, dessen Wächter genau drei Dateien verlangt). Angenommen.
2. **Merken und Finden gehören zusammen (security, mittel).** Die Eigenschaft „angenommene Markierung → der Scan
   findet genau dort; Wortteil → kein Fund“ wird im Prüfstand auch gegen das Produkt vorbereitet (`ECHT_MARKIERUNG`
   zusammen mit `ECHT`), für alle Zufallsmarkierungen; für Markierungen, die ein Ersatzzeichenpaar trennen, wird die
   Ablehnung erwartet statt sie zu überspringen. Der Markierungskatalog bekommt Fälle mit `UNZULAESSIGES_ZEICHEN`:
   getrennte Ersatzzeichenhälfte vorn und hinten, einzelnes hohes und einzelnes tiefes Ersatzzeichen im Text, NUL,
   ZWSP, weiches Trennzeichen.
3. **Fehlendes Produkt muss sichtbar sein (reviewer).** Alles, was gegen das Produkt läuft, steht in eigenen
   `produkt_*`-Tests, die mit einer Assumption („ECHT… nicht belegt, ab T-3/T-4“) als **übersprungen** erscheinen,
   solange die Haken `null` sind bzw. die Kategorie nicht aktiv ist. Die Referenz-Tests bleiben getrennt und laufen
   immer. **Abnahmekriterium:** Nach T-3 sind alle Scan-, Inhalts- und Kategorie-Haken gesetzt; spätestens nach T-4
   auch die Markierungs- und Neu-Haken; in T-6 ist kein `produkt_*`-Test mehr übersprungen und jede Kategorie aktiv.
   qa prüft das in T-3, T-4 und T-6 ausdrücklich.
4. **Positiv-Generator** bekommt einen Profiltyp (z. B. ROLLE) als sechste Art (Plan 7.3, AK-46).
5. **Positivkorpus** wird um die Randfälle aus Plan 7.3 ergänzt: AK-26 (`ArvisPro.exe`, `ArvisPro/logs`,
   `(ArvisPro)`, Emoji direkt davor/dahinter), AK-31 (leerer Text, reiner Leerraum, Wort über 256 Zeichen mit einem
   Begriff als Anfang; `null` über die Scan-Fabrik → `NullPointerException` mit Meldung `text`), AK-36 (Typkonflikt:
   dasselbe Wort mit anderem Typ im Admin-Profil und unter den eigenen Begriffen → Profiltyp, Quelle `profil-wort`;
   mindestens ein Fall mit Profil A). Der wirkungslose Fall R-20 wird ersetzt.
6. **Roundtrip und Strukturerhalt (AK-28, AK-29) schon im Prüfstand:** Für den ganzen Positivkorpus und die ersten
   20 000 Fälle des Positiv-Generators wird mit Bestand (`Pseudonymizer`, `Reidentifier`) geprüft: Rückübersetzung
   zeichengleich, Platzhalter trägt den erwarteten Typ; vorbereitet für Referenz und Produkt.
7. **Inhaltskatalog, Ergänzungen:** BE-27 mit Rohbytes richtig bauen (einzelnes hohes und einzelnes tiefes
   Ersatzzeichen je eigener Fall); ein gültiger Fall mit zwei Zeichen außerhalb der Grundebene; je ein gültiger und
   ein abgelehnter Fall für Wörter, die Schlüsselwörter, Typnamen oder Platzhalterteile sind (`wort`, `PROGRAMM`,
   `profil-name`, `HOST_1`, `TEXT`, `DBDIENST` als Wort; `[[HOST_1]]`, `[abc`, `abc]`).
8. **Form:** keine `\uXXXX`-Escapes, keine Zeile über 120 Zeichen.
9. **Kein Siegel auf `BegriffePruefstand.java` und die Testklassen.** Dort liegen die erlaubten Änderungsstellen
   (Haken, aktive Kategorien, Ist-Zahlen). Stattdessen prüft qa in jedem späteren Task per `git diff` gegen den Tag
   `eb-t2-pruefstand`, dass nur diese Stellen geändert sind.
10. **Für T-3 vorgemerkt:** Brückenklasse im Test-Paket `de.skillshield.core.profil` für `ECHT_INHALT` (das
    Importverbot in `BegriffeReferenzUnabhaengigkeitTest` gilt weiter); eigener Test, dass das Produkt die engere
    Form selbst und vor dem Profil-Prüfer prüft (auch die 256-KiB-Grenze); mit den MA-Fällen und den 10 000
    Mutationen gegen die öffentliche Schnittstelle: keine Marke und kein Zeilenteil in Ergebnis, `toString()`,
    Ausnahmen; keine Ausnahme, höchstens 1 s je Inhalt; ein gültiger Inhalt ergibt nie einen Erkenner mit Präfix
    oder Muster; ein Begriff mit einzelnem Ersatzzeichen oder NUL ergibt eine klartextfreie Ablehnung.

## Nachtrag der Hauptsitzung zu T-2, Durchlauf 2 (05.12.2026)

reviewer PASS, security PASS (höchste Schwere „niedrig“). Für T-3 zusätzlich vorgemerkt (security, niedrig):
Roundtrip-Test gegen das Produkt für einen gemerkten Begriff, der wie ein Platzhalterteil aussieht (`HOST_1`), in
einem Text, der `[[HOST_1]]` schon enthält. Gemessen mit Referenz und Bestand: Rückübersetzung zeichengleich, kein
Klartext außerhalb eines Platzhalters; aus `[[HOST_1]]` wird `[[[[BEGRIFF_1]]]]`. Der eingefrorene Korpus wird dafür
nicht geändert. Anmerkungen des reviewers ohne Auftrag: doppelte Leerzeile in `BegriffePruefstandTest`, Reihenfolge
BE-28 bis BE-30 hinter BE-32 bis BE-34, keine eigene Gegenprobe für den Mutationen-Vergleich gegen das Produkt.

## Nachtrag der Hauptsitzung zu T-3 (05.12.2026) – gilt vorrangig

Durchlauf 1: security PASS (drei Hinweise „niedrig“), reviewer FAIL (fünf kleine Mängel). Festlegungen:

1. **Kein Aufruf des Profil-Prüfers (ändert Kap. 1.3 Schritt 1 und Nachtrag zu T-1 Punkt 4).** Der eingefrorene
   Katalogfall M-21 verlangt, dass ein Wort aus zwei Zeichen außerhalb der Grundebene angenommen wird; der
   Profil-Prüfer zählt Codepoints und lehnt es ab. `EigeneBegriffe` prüft deshalb allein: jedes Teil einzeln und am
   Ende byte-genau gegen die neu gebaute Kanonik. security hat gemessen (200 000 Veränderungen), dass die eigene
   Prüfung nur bei Wörtern mit weniger als 3 Codepoints mehr annimmt als der Profil-Prüfer. Angenommen. Der Eintrag
   `begriffe` muss nicht vom `ProfilLeser` ladbar sein; AK-7/AK-22 „besteht die Prüfung“ meint die eigene Prüfung.
   Das steht ausdrücklich im Javadoc von `EigeneBegriffe` (Klassenkopf und `lesen`).
2. **Größe (ändert Kap. 1.3 „Größe“).** Im ungünstigsten Fall kann der Inhalt 256 KiB überschreiten, bevor 500
   Begriffe erreicht sind. `mitBegriff` wirft dann `IllegalArgumentException("begriff")`, der Stand bleibt
   unverändert. **Für T-4:** `Sitzung`/`Begriffsbedienung` behandeln diese Ausnahme als „nichts gemerkt“ mit einer
   festen Meldung ohne Inhalt; eigener Test.
3. **Wortteil-Prüfung (ändert Kap. 1.4/1.10).** Sie läuft über einen unbegrenzten Bindestrich-Lauf neben der
   Markierung, linear und einmal je Markierung; nötig, damit Merken und Finden übereinstimmen. „Höchstens 257
   Zeichen“ gilt nur ohne solche Läufe.
4. **Anzeigename:** `mitBegriff` prüft den Anzeigenamen nach derselben Regel wie beim Lesen (security, niedrig).
5. **Für T-4 vorgemerkt:** der leere Profil-Erkenner für den Weg ohne Profil steht im Produkt an genau einer Stelle;
   `Lesung.ueberschreiben()` und das Leeren der Kopie aus `inhalt()` beim Aufrufer.

## Nachtrag der Hauptsitzung zu T-4 (05.12.2026) – gilt vorrangig

Durchlauf 1: security PASS (zwei Hinweise „niedrig“), reviewer FAIL (drei Mängel). Festlegungen für Durchlauf 2:

1. **Umstellung `LogikArchitekturTest` (ergänzt Kap. 8.1).** `de.skillshield.vault.Lesung` wird in die Liste der
   erlaubten Tresor-Typen aufgenommen (Zahl 5 → 6, aus der Verbotsliste gestrichen), mit Kommentar im Format aus 6.3.
   Grund: Der Plan sieht `Lesung` in `ui.logik` ausdrücklich vor (Kap. 1.1, Kap. 3, Nachträge); die Erlaubnisliste
   war veraltet. Die Umgehung über `var` und `Object` entfällt: normaler Import, `Nachweis` mit Typ `Lesung`.
   Kein weiterer Tresor-Typ wird erlaubt.
2. **Umstellung `SitzungLebenszyklusTest` (ergänzt Kap. 8.1).** Die neue Ausnahme `begriffe` in `AUSNAHMEN` ist
   angenommen (wie `tresorbedienung`); das Verwerfen beim Beenden belegt `bekannteGrenze_g12…`. Der Kommentar bekommt
   das Format aus 6.3.
3. **Zusätzliche Lesezeitpunkte angenommen:** beim Anlegen der `Begriffsbedienung` bei schon entsperrtem Tresor, in
   `Sitzung.tresorStart()` und `tresorHandlungAnfordern()`; je ein Test. Entsperrter Tresor ohne gelesenen Stand gilt
   als „Begriffe nicht lesbar“.
4. **Meldung bei `IllegalArgumentException` aus `mitBegriff` (security, niedrig):** neutraler fester Text statt
   „zu groß“, weil dieselbe Ausnahme auch bei ungültigem Typ oder Anzeigenamen kommt.
5. **Kein Schreiben mit altem Stand (security, niedrig):** Wurde das Neu-Lesen vor Merken oder Entfernen übersprungen
   (laufende Tresor-Handlung), wird nicht geschrieben; fester Sperrgrund plus „Nichts gemerkt.“ / „Nichts entfernt.“.

Durchlauf 2: reviewer PASS, security PASS (höchste Schwere „niedrig“), qa PASS. Offen ohne Auftrag (security,
niedrig): Im Fall von Punkt 5 wird beim Merken auch die Stelle nicht markiert; der Nutzer erhält die feste Meldung.
Praktisch kaum erreichbar (modaler Dialog). Anmerkungen des reviewers ohne Auftrag: doppelte Fehlerdialog-Logik in
`Begriffsliste` und `Sitzung`, doppelte Hilfsmethode `feld` in zwei Testklassen, `handlungEndet()` nicht in `finally`.
**Für T-5 vorgemerkt:** `HauptPanel` ruft nach jeder Tresor-Handlung `sitzung.tresorGeaendert()` auf.

## Nachtrag der Hauptsitzung zu T-5 (05.12.2026)

Durchlauf 1: reviewer PASS, security PASS (höchste Schwere „niedrig“), qa PASS. Angenommene Abweichungen: neue Datei
`BegriffDialog.java` (modaler Rahmen wie `TresorDialog`); zusätzliche feste Texte in `logik/Texte.java`; Statuszeile
und Kopf von Bereich 2 zweizeilig (Mindestbreite 900 px); „Eigene Begriffe …“ bei gesperrten Begriffen deaktiviert
mit Sperrgrund. Umgestellte Bestandstests (nur Zahlen und Listen um zwei Knöpfe und ein Etikett):
`FokusreihenfolgeTest`, `HauptPanelAufbauTest`, `HauptPanelProfilTest`, `HauptPanelTresorTest`, `TastaturTest`,
`ZugaenglichkeitTest`.

Offen ohne Auftrag: (security, niedrig) `leeren()` in `BegriffDialog` nicht in `finally`; die drei neuen Methoden in
`SwingDialoge` prüfen den Ereignis-Thread nicht selbst. (reviewer) doppeltes Lesen nach Tresor-Handlungen
(`HauptPanel` und `Sitzung`), unnötiges Array in `BegriffDialog`, breiter `catch` in `BegriffeListePanel`, zwei
Testnamen versprechen mehr als sie prüfen.

**Nicht geprüft (kein Bildschirm), gehört in den Abnahmebericht von T-6:** zwei Tests in `BegriffDialogTest`
(Fokus beginnt in der Liste, Schließen des Rahmens = Abbrechen, Modalität, feste Fenstertitel), Lage der Rückfrage
über der Liste, sichtbare Breite der zweizeiligen Statuszeile, Fokusrahmen, Unterstreichung der Kürzel.
**Für die Anleitung (T-6):** Alt+B (Begriff merken), Alt+G (Eigene Begriffe), Anzeige „Eigene Begriffe: n“ bzw.
„… nicht angewendet: Grund“ in der zweiten Statuszeile, „Entfernen …“ mit Rückfrage (Vorgabe „Abbrechen“).

## Nachtrag der Hauptsitzung zu T-6 (05.12.2026) – gilt vorrangig

Der engineer hat in Durchlauf 1 gemessen: Wird beim Merken schon beim Neu-Lesen vor dem Schreiben festgestellt, dass
nicht gespeichert werden kann (Tresordatei verändert oder gelöscht, laufende Tresor-Handlung), markiert das Produkt
die Stelle nicht. AK-21 und D-8 verlangen, dass die Markierung bestehen bleibt. Festlegung (**Schutz geht vor**,
ändert Kap. 1.7 Reihenfolge und Nachtrag zu T-4 Punkt 5 für das Merken):

1. Hat der Nutzer im Dialog eine Art bestätigt und ist die Markierung gültig (Text unverändert seit dem Scan), wird
   die Stelle im aktuellen Ergebnis **immer** geschützt (manueller Fund wie bisher), auch wenn danach nichts
   gespeichert wird: Tresor verändert/gesperrt/nicht lesbar beim Neu-Lesen, laufende Tresor-Handlung,
   `NICHT_GESPEICHERT`, Grenze, Begriff nicht aufgenommen. Nicht markiert wird nur, wenn der Nutzer abbricht oder
   die Markierung selbst abgelehnt wird (AK-18) oder der Begriff schon gemerkt ist (AK-19, unverändert).
2. Meldungen und Fehlerdialoge bleiben wie bisher (feste Texte, „Nichts gemerkt.“). Geschrieben wird in diesen
   Fällen weiterhin nichts.
3. Die Tests aus T-4 und T-6, die „keine Markierung“ festhalten (`ak12_zweitesProgrammHatDasPasswortGeaendert_…`,
   `beginntEineTresorHandlungVorDemSchreiben_…`, die AK-21-Dateifälle), werden auf „Markierung bleibt“ umgestellt;
   die Anleitung wird angepasst (kein „markieren Sie von Hand“).
4. Damit ist der security-Hinweis „niedrig“ aus T-4, Durchlauf 2, erledigt.
5. **Klarstellung zu AK-19 (nach Durchlauf 2):** „Bereits gemerkt“ ohne Markierung gilt für die Prüfung **vor** dem
   Dialog. Stellt erst das Neu-Lesen nach dem Dialog fest, dass ein zweites Programm das Wort inzwischen gemerkt
   hat, bleibt die Stelle markiert und die Ablehnung wird gemeldet (Schutz geht vor); eigener Test, Satz im Javadoc.

Durchlauf 2: security PASS (ein Hinweis „niedrig“), reviewer FAIL (drei Mängel: Test für Punkt 5, Markierung im
Folgezustand „Tresordatei nicht lesbar“ nicht geprüft, Widerspruch in der Anleitung). Durchlauf 3 behebt diese und
den security-Hinweis (Klartextsuche in der Tresordatei auch in UTF-16 und mit allen Arten und Anzeigenamen).

Durchlauf 3 (letzter): security PASS (keine Funde), **reviewer FAIL** mit einem Mangel: Javadoc-Zeile in
`Sitzung.java` Z. 915 über 120 Zeichen (etwa 160). Die drei früheren Mängel und der security-Hinweis sind behoben.
**Entscheidung des Nutzers (05.12.2026): „So abnehmen, als Grenze“.** Die zu lange Zeile bleibt als bekannter
offener Punkt; das Ergebnis des reviewers bleibt FAIL und wird nicht umgedeutet. qa nimmt auf dieser Grundlage ab.
Anmerkungen des reviewers ohne Auftrag: voll qualifizierte Namen in `BegriffeDateiTest` Z. 113/216, sehr kurze
Suchtexte in `KLARTEXTE` (Zufallstreffer unwahrscheinlich, nicht ausgeschlossen), mehrfach kopierte Prüfung „genau
ein manueller Fund“.

## Nachtrag der Hauptsitzung: Bildschirmlauf nach Abschluss (06.12.2026)

Auf ausdrücklichen Auftrag des Nutzers lief der Build mit echtem Bildschirm (`mvn -B clean verify -Dui.headless=false`).

Lauf 1: 5 der 6 Bildschirm-Tests bestanden, einer scheiterte:
`BegriffDialogTest.mitBildschirm_merkenSchliessenIstAbbrechen_derFokusBeginntInDerListe_festerTitel` mit einer
NullPointerException, weil `getFocusOwner()` 400 ms nach dem Öffnen null lieferte. Der Build brach im Modul ui ab.

Nachbesserung zu T-5 (Auftrag des Nutzers: „nachbessern“), nur `BegriffDialogTest`, kein Produktcode:
- Belegt (Messung des engineer): Bei aktivem Fenster liegt der Fokus in der Liste (`begriffMerkenArten`); das
  Produkt ist an dieser Stelle richtig. Der Fehlschlag selbst liess sich nicht nachstellen; warum Windows das
  Fenster im ersten Lauf nicht aktiv machte, ist nicht belegt.
- Der Test wartet jetzt bis zu 3000 ms auf die Aktivierung. Wird das Fenster nicht aktiv, endet der Fokus-Test als
  übersprungen („nicht geprüft“), nie als bestanden. Bei aktivem Fenster wird der Fokus unverändert hart geprüft.
- Mit Bildschirm darf `BegriffDialogTest` genau 1 übersprungenen Test zeigen (das Gegenstück „nur ohne
  Bildschirm“). Bei 2 wurde der Fokus nicht geprüft.

Verlauf: Durchlauf 1 reviewer FAIL (drei Zeilen über 120 Zeichen), security PASS (niedrig: Timer ohne Ende).
Durchlauf 2: reviewer PASS, security PASS, qa PASS (8909 Tests, 0 Fehler, 16 übersprungen).

Lauf 2 mit Bildschirm: BUILD SUCCESS, alle sechs Module. Alle 6 Bildschirm-Tests ausgeführt und bestanden
(`BegriffDialogTest`: 3 Tests, 1 übersprungen). Übersprungen nur die Gegenstücke „nur ohne Bildschirm“ (ui 4,
app 2) und die 10 io-Tests zu symbolischen Links.

Offen (security, niedrig, ohne Auftrag): Stockt der Test-Thread zwischen Timer-Start und Anzeige des Dialogs länger
als 3000 ms, stoppt der Timer vor dem Dialog und der Bildschirm-Test hängt. Empfehlung: Frist ab dem ersten
sichtbaren Dialog messen oder die Bildschirm-Tests mit `@Timeout` absichern. Weiter nicht geprüft: die Sichtprüfung
durch einen Menschen (Lage der Rückfrage, Breite der Statuszeile, Fokusrahmen, Kürzel-Unterstreichung).
