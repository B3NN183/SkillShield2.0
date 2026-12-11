package de.skillshield.core.recognizer.geheimnis;

import de.skillshield.core.model.Finding;
import de.skillshield.core.recognizer.Recognizer;
import java.util.List;
import java.util.Objects;

/**
 * Erkennt Passwoerter nach einem Kontextwort (Feature geheimnisse-erkennung, Anforderung D-4 bis D-9, D-13; Plan
 * Kapitel 1). Der Erkenner liest den Text von Hand (kein regulaerer Ausdruck, keine Netzwerk- oder Dateizugriffe) und
 * liefert nur den <b>Wert</b>: Kontextwort, Verbinder, Anfuehrungszeichen, Benutzername und der Rest der Zeile
 * bleiben unveraendert (D-3). Typ {@code PASSWORT}, Quelle {@value #QUELLE_KONTEXT}.
 *
 * <p>Stand T-5: Kontextwoerter, Zwischenteil, Verbinder K1 ({@code :} oder {@code =}) auch mit Zeilenumbruch,
 * Wertgrenzen und Wert-Test, dazu die schwaecheren Verbinder K2 ({@code ist}, {@code lautet}, {@code is}), K3
 * (senkrechter Strich, Tabulator) und K4 (XML-Element) mit Konfidenz 0,80.
 *
 * <p>Stand T-8: dazu die Verbindungsregel ({@code Verbindungsregel}, Quelle {@value #QUELLE_VERBINDUNG}, Konfidenz
 * 0,95; D-12 Fall 1 bis 3): ODBC/ADO-Zeichenfolgen ({@code Server=a;Pwd=Wert;Database=b}), die Oracle-Form
 * ({@code sqlplus scott/Wert@ORCL}, {@code jdbc:oracle:thin:scott/Wert@host:1521/dienst}), die Kommandozeile
 * ({@code --password=Wert}, {@code --password Wert}) und Attributpaare ({@code key="DbPassword" value="Wert"}). Die
 * Regeln im Einzelnen (Schluessel, Anker, Wertgrenzen, halber Wert-Test, Linearitaet) stehen im Javadoc von
 * {@code Verbindungsregel}. Bei gleichem Bereich bleibt der Kandidat der Verbindungsregel ({@code --password=Wert}
 * liefert die Quelle {@code passwort-verbindung} und die Konfidenz 0,95 statt {@code passwort-kontext}); ein
 * ausgewerteter ODBC-Schluessel behaelt den Kandidaten der Kontextregel nur bis zum ersten {@code ;} hinter dem Wert
 * (der planmaessige Rest {@code ;Database=b} wird frei, jede andere Position, die T-7 schuetzte, bleibt gedeckt);
 * bei leerem oder maskiertem Wert entfaellt er.
 *
 * <p><b>Zwei Durchgaenge.</b> Der erste Durchgang ({@code KontextRegel}: K1 und Zeilenumbruch) ist der Stand von T-4
 * und bleibt unveraendert; seine Kandidaten werden nie veraendert oder entfernt. Der zweite Durchgang
 * ({@code SchwacheVerbinder}) sucht nur K2 bis K4 und meldet einen Kandidaten nur, wenn er keinen Kandidaten des
 * ersten Durchgangs ueberlappt und kein Kontextwort mit K1-Verbinder ueberdeckt. Steht hinter dem Kontextwort (auch
 * im Zwischenteil nach {@code ist}) ein K1-Verbinder, gilt der erste Durchgang ({@code Passwort fuer svc_x ist jetzt:
 * Wert}). {@code pw} und {@code pwd} gelten nur mit K1 (D-4). Nach K2 bis K4 steht der Wert in derselben Zeile; ein
 * Zeilenumbruch danach ergibt keinen Fund.
 *
 * <p><b>Kontextwoerter (D-4).</b> Ein Wortkoerper (Folge aus Buchstaben, Ziffern, {@code _}, {@code -}; Gross/klein
 * gleichgueltig) zaehlt, wenn er auf {@code passwort}, {@code kennwort}, {@code password}, {@code passwd} oder
 * {@code passphrase} endet ({@code Initialpasswort}, {@code DB_PASSWORD}, {@code dbPassword}), nicht aber
 * {@code Passwortrichtlinie}, {@code Passwort-Reset}, {@code Passwoerter}. {@code pw} und {@code pwd} zaehlen nur als
 * ganzer Wortkoerper. Ausdruecklich keine Kontextwoerter: {@code pass}, {@code pin}, {@code code}, Schluessel,
 * Login, Kennung, Zugangsdaten, Credentials, Plural- und Genitivformen.
 *
 * <p><b>Verbinder, Zwischenteil, Zeilenumbruch (D-6).</b> Optional ein Zwischenteil ({@code fuer}, {@code for},
 * {@code von}, {@code vom}, {@code des}, {@code der}, {@code zu}, {@code zum}, {@code zur}, {@code of}, {@code to}
 * und ein bis drei Woerter), dann K1; danach darf ein Zeilenumbruch samt Einrueckung folgen, eine Leerzeile oder ein
 * Textende ergibt keinen Fund. Unicode-Leerraum (U+00A0, U+2009) gilt wie ein Leerzeichen.
 *
 * <p><b>Wert (D-7).</b> Der Wert beginnt hinter Verbinder und Leerraum und ist das erste Wort (hoechstens 4 096
 * Zeichen), oder bei oeffnendem Anfuehrungszeichen mit schliessendem Partner in derselben Zeile (hoechstens 256
 * Zeichen) der Inhalt; ein maskiertes ({@code \"}) oder verdoppeltes ({@code ""}) gerades Anfuehrungszeichen gehoert
 * zum Inhalt (JSON, YAML, SQL). Satzzeichen am Ende werden wiederholt abgetrennt; das {@code !} am Ende gehoert zum
 * Wert. Mehrere Werte in einer Zeile sind je ein Fund.
 *
 * <p><b>Auszeichnung (Entscheidung 6 vom 25.11.2026).</b> Zwischen Kontextwort, Verbinder und Wert werden die
 * Auszeichnungszeichen {@code *}, {@code _} und der Gravis (ein bis drei in Folge) uebersprungen
 * ({@code **Passwort:** Wert}, {@code **Kennwort**: Wert}, {@code __Passwort__: Wert}); beginnt der Wert mit einer
 * Folge von zwei oder drei gleichen Zeichen, die in derselben Zeile noch einmal steht ({@code **Wert**}), wird sie
 * uebersprungen, und der Fund endet vor der schliessenden Folge. Der Wert ist auch dann nur das erste Wort
 * ({@code **siehe Tresor**} ergibt keinen Fund).
 *
 * <p><b>Wert-Test (D-8).</b> W1 bis W6 stehen im Javadoc von {@code Werttest}; Pfad- und Adressformen (W4) gehoeren
 * den bestehenden Erkennern.
 *
 * <p><b>Konfidenz (D-9).</b> K1 in derselben Zeile mit mindestens 8 Zeichen 0,95 (sicher), mit 6 oder 7 Zeichen 0,80
 * (wahrscheinlich); K1 mit Zeilenumbruch 0,80. Es gibt keine Stufe fraglich: was den Wert-Test nicht besteht, ist
 * kein Fund.
 *
 * <p><b>Konflikte (D-13).</b> Der Erkenner liefert Kandidaten; der {@code TextScanner} ordnet sie nach der
 * Lueckenregel ein und aendert nie einen Fund der uebrigen Erkenner. Ein Wert in E-Mail-Form liegt im E-Mail-Fund,
 * ein Passwort in einer URL oder einem Pfad im URL- bzw. Pfad-Fund (kein zusaetzlicher PASSWORT-Fund). Reicht der
 * URL-Fund nicht ueber das ganze Passwort (der URL-Erkenner schneidet {@code . , ; : ! ? ' "} und unausgeglichene
 * {@code )} {@code ]} am Ende ab), steht der Rest als PASSWORT-Reststueck daneben (Nachtrag des Plans zu AK-28).
 *
 * <p><b>Kontextfreie Formen und Grenze zu Feature 3 (D-10 bis D-12).</b> Dieser Erkenner liefert nur Werte nach einem
 * Kontextwort. Hashes, Pruefsummen, UUIDs und lange Zufallsfolgen ohne Kontextwort sind kein Fund (D-10); Tokens
 * (D-5, D-11) liefert der {@link TokenRecognizer} (seit T-6, mit denselben zwei Durchgaengen; die Kandidaten dieses
 * Erkenners aendern sich dadurch nicht), JWT, PEM und Praefix-Token gehoeren dessen spaeterem Ausbau. Bei
 * Verbindungszeichenfolgen und URLs (D-12) wird nur das Geheimnis geschuetzt: Host, Port und Dienstname gehoeren
 * zu Feature 3, der Benutzername zu Feature 4. Eine URL mit Zugangsdaten ersetzt der bestehende URL-Fund als
 * Ganzes (Fall 4, G-4); die ODBC-Regel, die Oracle-Form und die Kommandozeile (Faelle 1 bis 3) gelten seit T-8.
 *
 * <p><b>Bekannte Grenzen</b> (je ein Test {@code bekannteGrenze...} in {@code PasswortGrenzenTest}):
 * <ul>
 * <li>G-1: Passwoerter ohne Kontextwort, Wert vor dem Kontextwort ({@code Sommer2026! (Passwort)}),
 * {@code Zugangsdaten: svc_x / Sommer2026!} und Kontext ueber mehrere Zeilen oder Tabellenkoepfe.</li>
 * <li>G-2: Passwoerter nur aus Buchstaben oder Ziffern und solche, deren einziges Sonderzeichen am Ende steht.</li>
 * <li>G-7: Ein Passwort, das auf {@code . , ; : ?} oder eine unausgeglichene Klammer endet, bleibt dort sichtbar.</li>
 * <li>G-8: Kontextwoerter ausserhalb der Liste (Plural, Genitiv, Tippfehler, unsichtbare Zeichen im Wort,
 * {@code Passwort aendern: ...}).</li>
 * <li>G-9: Passwoerter, die mit {@code $ % { < [} beginnen, bleiben (Variablen und Vorlagen gehen vor).</li>
 * <li>G-10: Hashes und Pruefsummen bleiben; Hashverfahren sind keine Geheimnisse.</li>
 * <li>G-13: Werte mit Leerzeichen werden nur in Anfuehrungszeichen erfasst, sonst nur das erste Wort.</li>
 * <li>G-18: Ein bestehender Fund, der ganz im Wert liegt, bleibt unveraendert; das Geheimnis zerfaellt in Stuecke
 * um ihn.</li>
 * <li>G-19: Ein Kontextwort innerhalb eines verworfenen Werts ohne Leerraum wird nicht mehr ausgewertet
 * ({@code Passwort:${PW},Kennwort:Sommer2026!} ergibt keinen Fund).</li>
 * <li>G-20: Platzhalterartige Werte mit Sonderzeichen oder Ziffern ({@code !vault |}, {@code @@DBPASS@@},
 * {@code REPLACE_ME_123}) bleiben Funde (Schutz geht vor; der Nutzer kann abwaehlen).</li>
 * <li>Auszeichnung: Eine einzelne {@code *} oder {@code _} um den Wert wird nicht uebersprungen und bleibt Teil
 * des Funds ({@code *Sommer2026!*}); der Wert ist so vollstaendig geschuetzt. Kursiver Text wie
 * {@code Passwort: *siehe Tresor*} ist deshalb ein Fund. Der Versuch, ein einzelnes Zeichen mit Gegenstueck in der
 * Zeile zu uebergehen (Entscheidung 2 vom 25.11.2026), brach den Positiv-Generator und wurde zurueckgenommen.</li>
 * <li>Zeitstempel: Ein Passwort in der Form eines ISO-Zeitstempels bleibt sichtbar (D-8 W3 (e)).</li>
 * <li>G-14: Ein Wort mit Grossbuchstabe, Kleinbuchstabe und Ziffer hinter {@code ist}, {@code lautet}, {@code is}
 * (K2), einem Tabulator, {@code |} oder in einem Element ({@code Passwort ist Q3Final2}) gilt als Passwort (W6 ist
 * die engste vertretbare Regel). Das gilt ausdruecklich auch hinter K2: {@code Passwort ist Exchange2019} und
 * {@code Passwort lautet Win11-24H2} sind Funde.</li>
 * <li>K2, Fachbegriffe: Ein Wort, das auf Bindestrich und ein reines Kleinbuchstabenwort endet
 * ({@code AES256-verschluesselt}), ist hinter {@code ist}, {@code lautet}, {@code is} kein Fund; ein Passwort dieser
 * Form ({@code Sommer2026-neu}) bleibt dort sichtbar. In Anfuehrungszeichen und hinter K1, K3, K4 gilt der
 * Ausschluss nicht.</li>
 * <li>K2 bis K4 erfassen nur die genannten Formen. Nicht erfasst und sichtbar wie in T-4 bleiben: ein Zusatz zwischen
 * Kontextwort und Verbinder ({@code Passwort (neu): ...}, {@code Passwort neu: ...}), mehr als drei Woerter nach
 * {@code fuer}, die Verbinder {@code =>}, {@code :=}, ein {@code :} in voller Breite, {@code ist:}, {@code lautet:},
 * {@code is:}, ein Verbinder ohne Kontextwort davor ({@code ist} direkt hinter einem Einzelwort), ein Strich oder
 * Pfeil ({@code ->}), ein Kontextwort mit Auszeichnung
 * oder Anfuehrungszeichen vor K2 bis K4 ({@code **Passwort** ist ...}) und ein Wert nach K2 bis K4 mit Leerraum
 * ausserhalb von Anfuehrungszeichen (nur das erste Wort zaehlt, im Element gar nichts).</li>
 * <li>Ein Wert hinter K2 bis K4, der ein Kontextwort mit K1 enthaelt ({@code Passwort ist x-Passwort: Wert}),
 * bleibt vorn lesbar wie in T-4; der Wert hinter dem inneren K1 wird vom ersten Durchgang gefunden.</li>
 * <li>S1: Hinter {@code Passwort fuer svc_x ist Wert}, {@code | Passwort fuer svc_x | Wert |} und
 * {@code Passwort fuer svc_x<TAB>Wert} gilt ein {@code :} oder {@code =} im Wert als K1 des Zwischenteils (auch
 * {@code Passwort fuer svc_x<TAB>Wert<TAB>Benutzer: abc}); der erste Durchgang wertet dann nur den Rest dahinter. Der
 * Wert bleibt ganz (Rest zu kurz) oder vorn lesbar, genau wie in T-4; die Regel aendert daran nichts.</li>
 * <li>K3 mit {@code |}, Wert unmittelbar dahinter ({@code |Passwort|Wert|}): Das Wort reicht bis zum Leerraum. Der
 * Schlussstrich gehoert zum Fund ({@code Wert|}), ebenso alles bis zum Wortende
 * ({@code |Passwort|Wert|https://...|}); der Wert-Test prueft nur den Teil bis zum naechsten {@code |}, fuehrende
 * {@code |} uebersprungen. Kopfzeilen und Statusspalten ohne Leerraum ({@code |Passwort|Benutzer|Rolle|},
 * {@code |Passwort|nein|12|}, {@code ||Passwort||Benutzer||}, {@code |Passwort||gesperrt|}) sind deshalb kein Fund,
 * wenn der erste Teil den Wert-Test nicht besteht; ein Wort nur aus {@code |} ist kein Fund. Steht Leerraum hinter
 * dem {@code |} ({@code | Passwort | Wert |}), gilt das ganze Wort; der Wert bleibt dort auch mit {@code |} darin
 * ganz gedeckt ({@code | Passwort | Ab3|Wolke#Fuchs7x |}), und kompakte Zellen mit Leerraum
 * ({@code |K| S| S|}) sind Fehlalarme, die hingenommen werden.</li>
 * <li>Grenzen von K3 ohne Leerraum: Ein Wert, der selbst ein {@code |} enthaelt und dessen erster Teil den
 * Wert-Test nicht besteht ({@code |Passwort|Ab3|Wolke#Fuchs7x|}, auch {@code |Passwort||Ab3|Wolke#Fuchs7x|}),
 * bleibt lesbar; besteht der erste Teil, ist der Wert ganz gedeckt. Nicht erfasst: {@code |Passwort fuer svc_x|Wert|}
 * (der Strich steht im Wort des Zwischenteils, kein Verbinder) und {@code || Passwort || Wert ||} (das Wort hinter
 * dem Kontextwort besteht nur aus {@code |}). Restfehlalarme kompakter Zellen:
 * {@code |K|*S*|S|}, {@code |K|S<br>S|S|}, wenn der erste Teil den Wert-Test besteht.</li>
 * <li>Ein Element mit Attribut ({@code <password type="x">Wert</password>}) ist kein Fund: Das Kontextwort steht
 * unmittelbar zwischen {@code <} und {@code >}.</li>
 * <li>G-5 (T-8): Nicht erfasste Aufrufformen bleiben sichtbar: {@code -p}, {@code sshpass -p}, {@code net use},
 * {@code curl -u}, {@code mysql -pWert}, {@code Benutzer:Passwort@Host} ohne Schema, positionelle Argumente,
 * die Oracle-Zeichenfolge mit maskiertem ({@code \"scott/...}) oder doppeltem Anfuehrungszeichen und
 * {@code sqlldr userid=...} (die Oracle-Zeichenfolge in einfachen oder doppelten Anfuehrungszeichen und mit bis zu
 * acht Optionen ist erfasst, siehe {@link Verbindungsregel}, Grenzen B-1 bis B-10). Test
 * {@code bekannteGrenze_g5_nichtErfassteAufrufformen_keinFund}. Dazu Oracle: Ein Passwort mit {@code /} ohne
 * Anfuehrungszeichen ist kein Fund, eines mit {@code @} nur bis zum ersten {@code @} geschuetzt (in doppelten
 * Anfuehrungszeichen, {@code scott/"a@b/c"@ORCL}, ist es erfasst); Kommandozeile: zwei Leerzeichen hinter der Option
 * ergeben keinen Fund. Test
 * {@code bekannteGrenze_g5_oracleUndKommandozeile_passwortMitSchraegstrichOderAtUndZweiLeerzeichen}.</li>
 * <li>G-6 (T-8, AK-26): Die Oracle-Form mit Punkt im Ziel ({@code scott/Wert@host.domaene}) erfasst der bestehende
 * E-Mail-Erkenner ganz (EMAIL, 0,95, Quelle email); der Fund bleibt unveraendert, das Passwort ist darin geschuetzt,
 * die Struktur geht verloren. Test {@code bekannteGrenze_g6_oracleFormMitPunktImZiel_...} (PasswortGrenzenTest; AK-26).
 * ODBC: Ein Wert aus einem wiederholten Zeichen ({@code Pwd=aaaaaa;}) gilt als Maske (W5), T-7 deckte ihn samt Rest;
 * Test {@code bekannteGrenze_odbcWertAusEinemWiederholtenZeichen_gilltAlsMaske}.</li>
 * <li>ODBC (T-8): Ein Wert ohne Anfuehrung reicht bis {@code ;}, bis zum schliessenden Zeichen eines offenen
 * Anfuehrungszeichens der Zeile oder bis zum Zeilenende (hoechstens 256 Zeichen); Text dahinter ohne {@code ;} wird
 * mit ersetzt. Ein laengerer Wert und ein Wert auf der naechsten Zeile bleiben bei der Kontextregel. Ein Wert wie
 * {@code siehe Tresor} oder {@code @@DB_PWD@@} ist ein Fund (halber Wert-Test, G-20). {@code AccountKey} ist nur in
 * einer Zeichenfolge mit zweitem Paar erfasst, kein Stamm der Kontextregel; mit dem Stamm verlor der Zufallslauf in 18
 * von 120 000 Texten eine von T-7 geschuetzte Position. Ein {@code Endpoint=sb://...} am Anfang uebernimmt der
 * URL-Fund (G-4). Tests in {@code PasswortGrenzenTest} und {@code VerbindungTest}.</li>
 * <li>Attributpaare (T-8): Nur {@code key=}/{@code name=} unmittelbar gefolgt von {@code value=} sind erfasst; andere
 * Anordnungen ({@code value} zuerst, ein Attribut dazwischen, JSON mit {@code name}/{@code value}) bleiben sichtbar.
 * Test {@code bekannteGrenze_attributpaar_andereAnordnungenSindNichtErfasst}.</li>
 * <li>ODBC, zweites Geheimnis hinter einem Platzhalter-Wert (T-8, security mittel; Grenze, vom Nutzer angenommen,
 * siehe architektur.md, Abnahme von T-8): Beginnt der Wert mit {@code ${...}}, {@code <...>}, {@code %...%},
 * {@code [...]} oder {@code {...}}, entsteht kein Kandidat und der Rest hinter dem {@code ;} wird nicht neu gelesen;
 * ein zweites Geheimnis ({@code Password=${DB_PW};CertificatePassword=Wert}) bleibt lesbar. Gegenueber T-7 ein
 * Schutzverlust in einem Teil der Faelle. Test
 * {@code bekannteGrenze_zweitesGeheimnisHinterPlatzhalterWert_bleibtLesbar} ({@code VerbindungTest}).</li>
 * <li>Laufzeit bei Extremeingaben (T-8, security niedrig, AK-46; Grenze, vom Nutzer angenommen): Das Neulesen des Rests
 * hinter dem {@code ;} ist O(n mal Wortlaenge) mit Woertern bis 4 096 Zeichen; bei 1 Mio. Zeichen aus {@code Server=a;}
 * gefolgt von {@code Pwd=;} (auch {@code Pwd=***;}, {@code Pwd=Ab9k;}) wiederholt, nach jeweils etwa 4 000 Zeichen ein
 * Leerzeichen, gemessen etwa 3 bis ueber 6 s je Scan (je nach Geraet und Last; ganzer Scanner, fast nur dieser
 * Erkenner; architektur.md, "Nachtrag zu T-9: Laufzeit-Grenze aus T-8 neu gemessen"). Bei kurzen Woertern (bis etwa
 * 250 Zeichen) unter 1 s. Gewoehnliche Tickets und die Grenzlast-Bausteine des Prufstands sind nicht betroffen.
 * Behebung (nicht umgesetzt): Neulesen auf den Abschnitt bis zum naechsten {@code ;} begrenzen oder den Wort-Scan
 * je Wort nur einmal ausfuehren. Test
 * {@code bekannteGrenze_laufzeitBeiLangenWoertern_...} ({@code GeheimnisGrenzlastTest}, nur die Form mit kurzen
 * Woertern).</li>
 * <li>Kommandozeile mit anderem Leerraum (T-9, AK-45): {@code --password Wert} und {@code --token Wert} sind nur mit
 * einem Leerzeichen (oder, wegen der Kontextregel, einem Tabulator) ein Fund; mit NBSP, U+2009, U+202F, U+2007,
 * U+3000, zwei Leerzeichen, Leerzeichen und NBSP oder zwei NBSP bleibt der Wert lesbar; {@code --pass} mit Tabulator
 * ebenfalls. {@code --db-password Wert} (Schluessel nicht in der Liste der Optionen) ist mit einem Leerzeichen kein
 * Fund, mit einem Tabulator ein Fund. Tests in {@code GeheimnisRoundtripTest}
 * ({@code bekannteGrenze_kommandozeile...}).</li>
 * <li>T-9: AccountKey hinter Text in derselben Zeile: {@code Hinweis: Server=a;AccountKey=Wert;} (auch hinter
 * {@code a.cfg }, {@code a, }, URL, IP, E-Mail, {@code Verbindung: AccountName=a;AccountKey=Wert;}) bleibt lesbar,
 * weil die Paare ab dem Zeilenanfang gelesen werden und der Paarname nur Buchstaben, Ziffern, Leerzeichen, {@code _}
 * und {@code -} enthalten darf; Details und Gegenproben im Javadoc von {@code Verbindungsregel}. Behebung (Paarnamen
 * ab dem letzten Leerraum oder Satzzeichen lesen) waere Produktcode und ist ein Folgethema. Test
 * {@code bekannteGrenze_accountKeyMitTextVorDerZeichenfolge_keinFund} ({@code VerbindungTest}).</li>
 * <li>T-9: Folge-Kontextwort an den Wert geklebt (Grenze, vom Nutzer angenommen, siehe architektur.md, Abnahme von
 * T-9): {@code Passwort: WertKennwort: Wert2}, {@code Token: WertToken: Wert2}, {@code privatekey: Wertapikey: Wert2}
 * und {@code Passwort fuer svc_x: Wertdb-passwort: Wert2} lassen den zweiten Wert lesbar, weil ein Kontextwort ohne
 * Leerraum hinter dem gelesenen Wert nicht ausgewertet wird (Verwandtschaft: G-19). Mit einem Leerzeichen sind beide
 * Werte geschuetzt. Test {@code bekannteGrenze_folgeKontextwortAnDenWertGeklebt_folgewertBleibtLesbar}
 * ({@code PasswortGrenzenTest}).</li>
 * <li>T-9: Werte mit sechs oder sieben Zeichen hinter K2 bis K4 und nach dem Zeilenumbruch sind kein Fund
 * (Mindestlaenge acht, AK-16); die Anker der Verbindungsregel brauchen Leerraum davor ({@code x.json--password Wert}
 * ist kein Fund); {@code pw}/{@code pwd} an ein Vorwort geklebt (G-8). Tests in {@code PasswortGrenzenTest} und
 * {@code VerbindungTest}.</li>
 * </ul>
 * Die uebrigen Grenzen (G-3, G-11, G-12, G-14 bis G-17) betreffen Folgetasks oder die Oberflaeche und sind im
 * Plan beschrieben.
 *
 * <p>Der Erkenner ist zustandslos und laeuft linear (Javadoc von {@code KontextRegel}). Die Kandidaten sind
 * ueberlappungsfrei und aufsteigend. Eine {@code NullPointerException} nennt nur {@code text}; es gibt keine Meldung
 * mit Text, Wert oder Position.
 */
public final class PasswortRecognizer implements Recognizer {

    /** Quelle der Funde nach Kontextwort (Konfidenz 0,95 oder 0,80). */
    public static final String QUELLE_KONTEXT = "passwort-kontext";

    /** Quelle der Funde in Verbindungszeichenfolgen und Kommandozeilen (D-12, Konfidenz 0,95). */
    public static final String QUELLE_VERBINDUNG = "passwort-verbindung";

    /**
     * Liefert die Kandidaten fuer Passwoerter nach einem Kontextwort.
     *
     * @param text der Text, nicht {@code null}
     * @return unveraenderliche, aufsteigend sortierte, ueberlappungsfreie Liste
     * @throws NullPointerException bei {@code null} (Meldung {@code text})
     */
    @Override
    public List<Finding> detect(String text) {
        Objects.requireNonNull(text, "text");
        return ZweiDurchgaenge.finde(text, Art.PASSWORT);
    }
}
