package de.skillshield.core.recognizer.geheimnis;

import de.skillshield.core.model.Finding;
import de.skillshield.core.recognizer.geheimnis.KontextRegel.Klasse;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Verbindungsregel der Geheimnis-Erkenner (Anforderung D-12 Fall 1 bis 3, D-13; Plan Kapitel 1.6, T-8): ODBC/ADO-
 * Zeichenfolgen, die Oracle-Form {@code Benutzer/Passwort@Ziel} und die Kommandozeile. Es wird nur das <b>Geheimnis</b>
 * ersetzt; Host, Port, Dienstname gehoeren zu Feature 3, der Benutzername zu Feature 4. Die Regel liest den Text
 * einmal vorwaerts (kein regulaerer Ausdruck, kein Zugriff auf Netz oder Dateien) und liefert die Kandidaten sowie
 * die ODBC-Schluessel, die sie ausgewertet hat, mit dem Ende ihres Werts ({@link Ergebnis#ausgenommen()}); die
 * {@link KontextRegel} kuerzt ihren eigenen Kandidaten fuer diese Schluessel auf den Teil vor dem ersten {@code ;}
 * hinter dem Wert (bei leerem oder maskiertem Wert entfaellt er) und liest den Rest dahinter neu, damit ein zweites
 * Geheimnis dort nicht uebersprungen wird.
 *
 * <p><b>ODBC/ADO (D-12 Fall 1).</b> Ein Schluessel ({@code Password}, {@code Pwd}, {@code Passwd} fuer
 * {@link Art#PASSWORT}; {@code AccountKey}, {@code SharedAccessKey} fuer {@link Art#TOKEN}, Azure-Verbindungs-
 * zeichenfolgen; ganzes Wort, Gross/klein gleichgueltig; am Anfang eines Paars, also unmittelbar hinter einem
 * geraden Anfuehrungszeichen oder, optional mit Leerraum dazwischen, hinter Textanfang, Zeilenanfang oder {@code ;};
 * dahinter {@code =}) zaehlt nur,
 * wenn die Zeile mindestens ein zweites Paar {@code Name=} enthaelt (Paare durch {@code ;} getrennt; Name: Buchstabe,
 * dann bis 31 Buchstaben, Ziffern, Leerzeichen, {@code _}, {@code -}; ein Name, der selbst ein Schluessel oder
 * {@code pw} ist, zaehlt nicht: {@code pw=Wert; pwd=Wert} ist keine Zeichenfolge, beide sind Kontextwoerter). Das
 * Ergebnis wird je Zeile einmal ermittelt und zwischengespeichert. Der Wert endet am naechsten
 * {@code ;}, am Zeilenende oder am schliessenden Zeichen eines in der Zeile offenen Anfuehrungszeichens
 * ({@code connectionString="Server=a;Pwd=x" />}) und darf Leerzeichen enthalten (Leerraum am Rand gehoert nicht
 * dazu, ebenso nicht ein einzelnes schliessendes Anfuehrungszeichen ohne gleiches im Wert); in {@code '...'},
 * {@code "..."} oder
 * {@code {...}} (hoechstens 256 Zeichen, verdoppeltes schliessendes Zeichen gehoert zum Inhalt) endet er am
 * schliessenden Zeichen, der Inhalt ist der Wert. Es gilt nur der halbe Wert-Test ({@link Werttest#halbBesteht}: nicht
 * leer, keine Maske, Variable oder Vorlage), weil die Schreibweise eindeutig ist: {@code Pwd=geheim;} ist ein Fund.
 * Ein ausgewerteter Schluessel wird nur nach dieser Regel behandelt, auch wenn der Wert verworfen wird (sonst laese
 * die Kontextregel {@code Pwd=x;Database=y} als ein Wort). Ist ein Wert ohne Anfuehrung laenger als 256 Zeichen oder
 * steht der Wert erst auf der naechsten Zeile ({@code Pwd=} am Zeilenende), liest die Regel ihn nicht und nimmt den
 * Schluessel nicht aus (die Kontextregel gilt wie bisher, mit Zeilenumbruch nach K1). Konfidenz 0,95,
 * Quelle {@code passwort-verbindung} (Token: {@code token-kontext}). Ohne zweites Paar gilt die allgemeine Regel mit
 * vollem Wert-Test ({@code Password=geheim} ist kein Fund).
 *
 * <p><b>Oracle-Form (D-12 Fall 2, nur {@link Art#PASSWORT}).</b> Nur mit Anker unmittelbar davor:
 * {@code jdbc:oracle:thin:} oder {@code jdbc:oracle:oci:} (Benutzername folgt sofort) oder eines der ganzen Woerter
 * {@code sqlplus}, {@code sqlldr}, {@code expdp}, {@code impdp}, {@code connect}, {@code conn} (die letzten beiden nur
 * am Zeilenanfang oder hinter einem Prompt {@code SQL>}, {@code RMAN>}, {@code >}, {@code $ }, {@code # }), dann
 * Leerraum und
 * bis zu acht Optionen (ein {@code -} und hoechstens 64 Zeichen). Unmittelbar vor dem Benutzernamen darf genau ein
 * {@code "} oder {@code '} stehen (die Angabe in Anfuehrungszeichen, {@code sqlplus "scott/Wert@dbx:1521/ABRX"}); es
 * wird uebersprungen und bleibt im Text. Benutzername: Buchstabe, dann bis 29 Buchstaben,
 * Ziffern, {@code _}, {@code $}, {@code #}; dann {@code /}, das Passwort (ein bis 128 Zeichen ohne Leerraum, {@code /}
 * und {@code @}, in einer angefuehrten Angabe auch ohne das oeffnende Zeichen; keine Maske) oder in doppelten
 * Anfuehrungszeichen (Inhalt ein bis 128 Zeichen, auch mit {@code /}, {@code @}, Leerraum), {@code @} und mindestens
 * ein Zeichen Ziel (in einer angefuehrten Angabe weder Leerraum noch das oeffnende Zeichen). Ein schliessendes Zeichen
 * ist nicht noetig. Fund ist nur das Passwort (0,95, Quelle
 * {@code passwort-verbindung}); Benutzername, {@code @}, Ziel und Anfuehrungszeichen bleiben. Ohne Anker kein Fund
 * ({@code pfad/name@host}), ohne Benutzer ({@code jdbc:oracle:thin:@host:1521/dienst}) auch nicht. Steht ein Punkt im
 * Ziel, erfasst der bestehende E-Mail-Erkenner die ganze Zeichenfolge (G-6); der Fund bleibt EMAIL, das Passwort
 * ist darin geschuetzt (bei Anfuehrung beginnt der EMAIL-Fund hinter dem oeffnenden Zeichen).
 *
 * <p><b>Grenzen der Oracle-Form (oracle-passwortluecke, Tests {@code bekannteGrenze_b1...} bis {@code ..._b7...} in
 * {@code OraclePasswortGrenzenTest}).</b> B-1: Mehr als acht Optionen: kein Fund. B-2: Eine Option mit eigenem Wert
 * ({@code sqlplus -c wert scott/...}) beendet die Suche. B-3: Anfuehrung nur vor dem Benutzernamen;
 * {@code "scott/pw"@x} (das Passwort endet am oeffnenden Zeichen, dahinter fehlt das {@code @}) ist kein Fund.
 * B-4: Ein maskiertes ({@code \"scott}), von Leerraum gefolgtes ({@code " scott}) oder doppeltes
 * ({@code ""scott}) Zeichen vor dem Benutzernamen ist kein Fund. B-5: Ein Passwort mit Leerraum ohne Anfuehrung
 * ist kein Fund. B-6: Mit Punkt im Ziel bleibt es beim EMAIL-Fund (G-6). B-7: Steht {@code $} im Benutzernamen
 * ({@code app$x/pw@dbx:1521/ABRX}), bleibt der
 * bestehende PFAD-Fund ueber die Zeichenfolge (Umgebungsvariable {@code $x/...}); das Passwort ist darin vollstaendig
 * geschuetzt, ein PASSWORT-Fund entsteht nicht. B-8 (Altbestand): Bei null bis zwei Optionen ohne Anfuehrung geht
 * die Suche nach einem Oracle-Treffer wie vor dem Feature hinter dem Passwort weiter; ein Geheimnis in einer Option
 * davor ({@code sqlplus -a --pwd=Wert scott/pw@dbx:1521/ABRX}) wird dann nicht gelesen. Bei drei bis acht Optionen
 * und bei Anfuehrung geht die Suche hinter dem Anker weiter, die Optionen werden wie im alten Stand ausgewertet
 * (gleiche Funde, auch die Quelle bei {@code --password=}). B-9 (bekannter Fehlalarm): Fliesstext in Anfuehrung mit
 * {@code /} und {@code @} hinter einem Anker ({@code Bitte sqlplus "Wort/Wort@Wort" eingeben}) ist ein Fund, wie
 * schon ohne Anfuehrung. B-10: {@code sqlplus "scott/pw@"} und {@code sqlplus "scott/pw"} sind kein Fund.
 *
 * <p><b>Kommandozeile (D-12 Fall 3).</b> {@code --password}, {@code --passwd}, {@code --pwd}, {@code --pass}
 * ({@link Art#PASSWORT}) und {@code --secret}, {@code --client-secret}, {@code --token}, {@code --access-token},
 * {@code --api-key}, {@code --apikey} ({@link Art#TOKEN}): davor Textanfang, Leerraum oder ein Anfuehrungszeichen;
 * der Optionsname muss genau stimmen ({@code --password-file} ist kein Fund); dahinter {@code =} oder genau ein
 * Leerzeichen und unmittelbar der Wert. Wertgrenzen und voller Wert-Test wie bei der Kontextregel mit K1 (D-7, D-8);
 * Konfidenz 0,95, Quelle {@code passwort-verbindung} bzw. {@code token-kontext}. Die Kurzform {@code -p} ist nicht
 * erfasst (G-5). Bei {@code --password=Wert} liefert auch die Kontextregel einen Kandidaten; bei gleichem Bereich
 * bleibt der der Verbindungsregel (Plan Kapitel 11 Punkt 8, {@link Vereinigung}).
 *
 * <p><b>Attributpaar (siehe architektur.md, Nachtrag zu T-8: Attributpaare; Abweichung vom Plan-Abschnitt T-8;
 * .config, Spring-XML).</b> {@code key="DbPassword"
 * value="Wert"} und {@code name="password" value="Wert"} (Quelle wie die Verbindungsregel, Konfidenz 0,95 ab 8
 * Zeichen, sonst 0,80): Der Name in Anfuehrungszeichen endet auf ein Kontextwort der Art (D-4, D-5, bei PASSWORT auch
 * {@code pw}, {@code pwd}), dahinter folgt nach Leerraum {@code value=} und der Wert in Anfuehrungszeichen
 * (hoechstens 256 Zeichen, eine Zeile) mit vollem Wert-Test wie hinter K1. {@code key="DbPassword" value=""} und
 * Werte wie {@code ${DB_PASS}} sind kein Fund; ein Name, der nicht auf ein Kontextwort endet
 * ({@code PasswordPolicy}), auch nicht. Andere Anordnungen ({@code value} vor {@code key}, andere Attribute dazwischen)
 * sind nicht erfasst.
 *
 * <p><b>Linearitaet (AK-46).</b> Der Haupt-Durchlauf besucht jedes Zeichen einmal und liest je Wortkoerper hoechstens
 * den Anker (bei {@code sqlplus} usw. bis zu acht Optionen zu je 66 Zeichen; steckt in einer Option wieder ein Anker,
 * liest dessen Kette denselben Leerraum-Lauf noch einmal, hoechstens achtmal), ein Anfuehrungszeichen, den
 * Benutzernamen (30 Zeichen), das Passwort (129 Zeichen), den Wert einer ODBC-Zeichenfolge (257
 * Zeichen, danach geht es hinter dem gelesenen Bereich weiter) oder den Wert der Kommandozeile (wie die
 * Kontextregel). Die Paar-Zaehlung je Zeile laeuft einmal je Zeile (Zwischenspeicher); dazu sucht die Regel den
 * Zeilenanfang einmal je Zeile rueckwaerts und liest vor einem Schluessel den Leerraum unmittelbar davor
 * rueckwaerts (jeder Leerraum-Lauf gehoert zu hoechstens einem Schluessel), beides so, dass kein Zeichen dadurch
 * mehr als zweimal rueckwaerts gelesen wird. Sonst kein Zuruecksetzen ueber eine feste Schranke hinaus, keine
 * Rekursion; zusaetzlicher Speicher konstant plus Kandidaten. Keine Meldung und keine Ausnahme nennt Text oder Wert.
 *
 * <p><b>Bekannte Grenzen (vom Nutzer angenommen, siehe architektur.md, Abnahme von T-8; Tests und Einzelheiten bei
 * {@link PasswortRecognizer}).</b> (1) Hinter einem ODBC-Wert, der mit einem Platzhalter- oder Maskenzeichen beginnt
 * ({@code ${...}}, {@code <...>}, {@code %...%}, {@code [...]}, {@code {...}}), wird der Rest nicht neu gelesen; ein
 * zweites Geheimnis dort bleibt lesbar (Behebung nicht umgesetzt: bei einem ausgenommenen Schluessel ab
 * {@code behaltBis} bzw. Wertende auch ohne Kandidaten weitersuchen). (2) Das Neulesen des Rests ist bei
 * Extremeingaben (Woerter von etwa 4 000 Zeichen, {@code Server=a;} gefolgt von {@code Pwd=;} wiederholt) O(n mal
 * Wortlaenge) und braucht bei 1 Mio. Zeichen etwa 3 bis ueber 6 s je Scan, je nach Geraet und Last (AK-46: 2 s;
 * architektur.md, "Nachtrag zu T-9: Laufzeit-Grenze aus T-8 neu gemessen"). (3) Die Kommandozeile trennt Option und
 * Wert nur durch ein Leerzeichen (nicht NBSP, U+2009, U+202F, U+2007, U+3000, zwei Leerzeichen); Optionen ausserhalb
 * der Liste ({@code --db-password}) sind kein Fund; die Anker ({@code --password}, {@code sqlplus}, {@code conn})
 * brauchen Leerraum oder den Zeilenanfang davor. (4) T-9: AccountKey hinter Text in derselben Zeile: Die Paare werden
 * ab dem Zeilenanfang gelesen, ein Paarname besteht nur aus Buchstaben, Ziffern, Leerzeichen, {@code _} und
 * {@code -}; steht vor {@code Server=a;AccountKey=Wert;} ein Wort mit Satzzeichen ({@code Hinweis: }, {@code a.cfg },
 * URL, IP, E-Mail), fehlt das zweite Paar und der Schluessel bleibt lesbar (Test
 * {@code bekannteGrenze_accountKeyMitTextVorDerZeichenfolge_keinFund}). Behebung (Paarnamen ab dem letzten Leerraum
 * oder Satzzeichen lesen) waere Produktcode und ist ein Folgethema.</p>
 */
final class Verbindungsregel {

    /**
     * Kandidaten (aufsteigend, ueberlappungsfrei) und die ausgewerteten ODBC-Schluessel als aufsteigend sortierte
     * Paare (Anfang des Schluessels, Ende des Werts).
     */
    record Ergebnis(List<Finding> kandidaten, int[] ausgenommen) {
    }

    /** Schluessel der ODBC-Regel fuer PASSWORT (geschlossene, pflegbare Liste, D-12 Fall 1); Kleinbuchstaben. */
    private static final List<String> ODBC_PASSWORT = List.of("password", "pwd", "passwd");

    /** Schluessel der ODBC-Regel fuer TOKEN (Azure, geschlossene, pflegbare Liste); Kleinbuchstaben. */
    private static final List<String> ODBC_TOKEN = List.of("accountkey", "sharedaccesskey");

    /** Woerter, die die Oracle-Form verankern (geschlossene, pflegbare Liste, D-12 Fall 2); Kleinbuchstaben. */
    private static final List<String> ORACLE_WOERTER = List.of("sqlplus", "sqlldr", "expdp", "impdp", "connect",
            "conn");

    /** Anker, die nur als Befehl am Zeilenanfang oder hinter einem Prompt gelten (T-8, Durchlauf 3). */
    private static final List<String> ORACLE_NUR_BEFEHL = List.of("connect", "conn");

    /** Anker hinter {@code jdbc} (geschlossene, pflegbare Liste, D-12 Fall 2); Kleinbuchstaben. */
    private static final List<String> ORACLE_JDBC = List.of(":oracle:thin:", ":oracle:oci:");

    /** Optionen der Kommandozeile fuer PASSWORT, ohne die zwei Striche (geschlossene Liste, D-12 Fall 3). */
    private static final List<String> OPTIONEN_PASSWORT = List.of("password", "passwd", "pwd", "pass");

    /** Optionen der Kommandozeile fuer TOKEN, ohne die zwei Striche (geschlossene Liste, D-12 Fall 3). */
    private static final List<String> OPTIONEN_TOKEN = List.of("secret", "client-secret", "token", "access-token",
            "api-key", "apikey");

    /** Attribute, deren Wert ein Attributpaar einleitet (geschlossene, pflegbare Liste); Kleinbuchstaben. */
    private static final List<String> ATTRIBUTE = List.of("key", "name");

    /** Zeichen, hinter denen ein Wert in einem Anfuehrungszeichen enden darf (Attribut, JSON, Aufruf). */
    private static final String ENDE_ZEICHEN = ">/,})";
    /** {@code behaltBis}: Der Kandidat der Kontextregel bleibt unveraendert (kein Semikolon hinter dem Wert). */
    static final int OHNE = Integer.MAX_VALUE;
    /** {@code behaltBis}: Der Kandidat der Kontextregel entfaellt (leerer oder maskierter Wert). */
    static final int VERWERFEN = -1;
    /** Die Zeichenfolge, mit der eine Option der Kommandozeile beginnt. */
    private static final String OPTIONS_PRAEFIX = "--";
    /** Das Attribut, das den Wert eines Attributpaars einleitet. */
    private static final String ATTRIBUT_WERT = "value";

    private static final double KONFIDENZ = 0.95;
    /** Konfidenz eines Attributpaars mit 6 oder 7 Zeichen im Wert (wie K1, D-9). */
    private static final double KONFIDENZ_WAHRSCHEINLICH = 0.80;
    /** Hoechstlaenge des Namens im Attributpaar. */
    private static final int MAX_ATTRIBUTNAME = 64;
    /** Hoechstlaenge eines Namens im Paar einer ODBC-Zeichenfolge. */
    private static final int MAX_NAME = 32;
    /** Hoechstlaenge einer Option des Oracle-Ankers: ein {@code -} und 64 Zeichen. */
    private static final int MAX_OPTION = 65;
    /** Hoechstzahl der Optionen des Oracle-Ankers. */
    private static final int MAX_OPTIONEN = 8;
    /** Hoechstlaenge des Benutzernamens der Oracle-Form. */
    private static final int MAX_BENUTZER = 30;
    /** Hoechstlaenge des Passworts der Oracle-Form. */
    private static final int MAX_PASSWORT = 128;

    private Verbindungsregel() {
    }

    /**
     * Durchsucht den Text nach Verbindungszeichenfolgen und Kommandozeilen der Art.
     *
     * @param text der Text, nicht {@code null}
     * @param art  die Art (Typ und Quelle der Funde; PASSWORT: ODBC-Passwort, Oracle, Kommandozeile; TOKEN:
     *             Azure-Schluessel, Kommandozeile)
     * @return die Kandidaten und die ausgewerteten ODBC-Schluessel
     */
    static Ergebnis finde(String text, Art art) {
        return new Lauf(text, art).lauf();
    }

    /** Ein Durchlauf; haelt Text, Art, Kandidaten und den Zwischenspeicher der Zeile. */
    private static final class Lauf {
        private final String text;
        private final int n;
        private final Art art;
        private final List<Finding> kandidaten = new ArrayList<>();
        private int[] ausgenommen = new int[8];
        private int anzahlAusgenommen;
        private int zeileVon = -1;
        private int zeileBis = -1;
        private boolean zeileMitZweitemPaar;
        private int semiVon = -1;
        private int semiBis = -1;
        private int semiTreffer = -1;
        private boolean semiZeilenEnde;
        private int gezaehltBis;
        private int anzahlDoppelt;
        private int anzahlEinfach;
        /** Zahl der Optionen, die der letzte Oracle-Anker gelesen hat (0 bis {@link #MAX_OPTIONEN}). */
        private int optionenGelesen;

        Lauf(String text, Art art) {
            this.text = text;
            this.n = text.length();
            this.art = art;
        }

        Ergebnis lauf() {
            int i = 0;
            while (i < n) {
                int cp = text.codePointAt(i);
                if (!GeheimnisZeichen.istWortkoerperZeichen(cp)) {
                    i += Character.charCount(cp);
                    continue;
                }
                int ende = i;
                while (ende < n) {
                    int c = text.codePointAt(ende);
                    if (!GeheimnisZeichen.istWortkoerperZeichen(c)) {
                        break;
                    }
                    ende += Character.charCount(c);
                }
                i = Math.max(ende, auswerten(i, ende));
            }
            // Die Suche geht nach einem Oracle-Treffer hinter dem Anker weiter; Kandidaten aus den Optionen davor
            // (Kommandozeile, innerer Anker) kommen deshalb nach dem Passwort an und werden hier eingeordnet
            // (fast sortierte Liste: linear).
            kandidaten.sort(Comparator.comparingInt(Finding::start));
            return new Ergebnis(List.copyOf(kandidaten), Arrays.copyOf(ausgenommen, anzahlAusgenommen));
        }

        /** Wertet den Wortkoerper {@code text[von, ende)} aus; liefert die Position, ab der weitergesucht wird. */
        private int auswerten(int von, int ende) {
            if (text.charAt(von) == '-') {
                return istOption(von, ende) ? kommandozeile(von, ende) : ende;
            }
            int weiter = ende;
            if (art == Art.PASSWORT) {
                weiter = oracle(von, ende);
            }
            if (weiter == ende && gleichEiner(von, ende, art == Art.PASSWORT ? ODBC_PASSWORT : ODBC_TOKEN)) {
                weiter = odbc(von, ende);
            }
            if (weiter == ende && gleichEiner(von, ende, ATTRIBUTE)) {
                weiter = attributpaar(von, ende);
            }
            return weiter;
        }

        // -------------------------------------------------------------- Attributpaar (XML, .config)

        /**
         * Attributpaar {@code key="...Password" value="Wert"} ({@code name} wie {@code key}; .config, Spring-XML):
         * Der Name endet auf ein Kontextwort der Art (D-4, D-5; bei PASSWORT auch {@code pw}, {@code pwd}); der Wert
         * steht in Anfuehrungszeichen (hoechstens 256 Zeichen, eine Zeile) und besteht den vollen Wert-Test wie hinter
         * K1 (W1 bis W5, Konfidenz 0,95 ab 8 Zeichen, sonst 0,80). Liefert die Position, ab der weitergesucht wird.
         */
        private int attributpaar(int von, int ende) {
            if (ende + 1 >= n || text.charAt(ende) != '=' || !istAnfuehrung(text.charAt(ende + 1))) {
                return ende;
            }
            char zu = text.charAt(ende + 1);
            int nameVon = ende + 2;
            int nameBis = schliessendesZeichenEinfach(nameVon, zu, MAX_ATTRIBUTNAME);
            if (nameBis < 0 || nameBis == nameVon || !endetAufKontextwort(nameVon, nameBis)) {
                return ende;
            }
            int p = KontextRegel.ueberspringeLeerraum(text, nameBis + 1);
            int gleich = p + ATTRIBUT_WERT.length();
            int wertVon = gleich + 2;
            if (p == nameBis + 1 || wertVon >= n || !GeheimnisZeichen.gleichKlein(text, p, gleich, ATTRIBUT_WERT)
                    || text.charAt(gleich) != '=' || !istAnfuehrung(text.charAt(gleich + 1))) {
                return nameBis + 1;
            }
            char wertZu = text.charAt(gleich + 1);
            int wertBis = schliessendesZeichenEinfach(wertVon, wertZu, Werttest.MAX_LAENGE_ANFUEHRUNG);
            if (wertBis > wertVon && Werttest.besteht(text, wertVon, wertBis, Werttest.Verbinder.STARK, true)) {
                double konfidenz = text.codePointCount(wertVon, wertBis) >= Werttest.MIN_LAENGE_SICHER ? KONFIDENZ
                        : KONFIDENZ_WAHRSCHEINLICH;
                kandidaten.add(new Finding(art.typ(), text.substring(wertVon, wertBis), wertVon, wertBis, konfidenz,
                        art.quelleVerbindung()));
            }
            return wertBis < 0 ? nameBis + 1 : wertBis + 1;
        }

        private static boolean istAnfuehrung(char c) {
            return c == '"' || c == '\'';
        }

        /** Position des naechsten {@code zu} ab {@code von} in derselben Zeile (bis {@code max} weit), sonst -1. */
        private int schliessendesZeichenEinfach(int von, char zu, int max) {
            int j = von;
            while (j < n && j - von <= max) {
                char c = text.charAt(j);
                if (c == zu) {
                    return j;
                }
                if (GeheimnisZeichen.istZeilenumbruch(c)) {
                    return -1;
                }
                j++;
            }
            return -1;
        }

        /** Ob der Name {@code text[von, bis)} (sein letzter Wortkoerper) auf ein Kontextwort der Art endet. */
        private boolean endetAufKontextwort(int von, int bis) {
            int s = bis;
            while (s > von && GeheimnisZeichen.istWortkoerperZeichen(text.charAt(s - 1))) {
                s--;
            }
            return s < bis && KontextRegel.istKontextwort(text, s, bis, art == Art.PASSWORT, art);
        }

        /** Ob der Wortkoerper {@code text[von, ende)} mit {@code --} beginnt und danach noch Zeichen hat. */
        private boolean istOption(int von, int ende) {
            return ende - von > OPTIONS_PRAEFIX.length() && text.startsWith(OPTIONS_PRAEFIX, von);
        }

        private boolean gleichEiner(int von, int bis, List<String> liste) {
            for (String eintrag : liste) {
                if (GeheimnisZeichen.gleichKlein(text, von, bis, eintrag)) {
                    return true;
                }
            }
            return false;
        }

        // -------------------------------------------------------------- ODBC/ADO (D-12 Fall 1)

        private int odbc(int von, int ende) {
            int q = KontextRegel.ueberspringeLeerraum(text, ende);
            if (q >= n || text.charAt(q) != '=' || !amPaarAnfang(von) || !zeileHatZweitesPaar(von)) {
                return ende;
            }
            int w = KontextRegel.ueberspringeLeerraum(text, q + 1);
            if (w >= n || GeheimnisZeichen.istZeilenumbruch(text.charAt(w))) {
                return ende;
            }
            char c = text.charAt(w);
            if (c == '\'' || c == '"' || c == '{') {
                int schluss = schliessendes(w, c == '{' ? '}' : c);
                // Ein leerer Inhalt oder Text unmittelbar hinter dem Schlusszeichen ({@code Pwd=''Wert;}) ist keine
                // Anfuehrung: Der Wert wird dann ohne Anfuehrung bis zum Semikolon gelesen.
                if (schluss > w + 1 && endetWertHier(schluss + 1)) {
                    boolean fund = melde(w + 1, schluss);
                    nimmAus(von, schluss + 1, fund ? erstesSemikolonAb(schluss + 1) : VERWERFEN);
                    return schluss + 1;
                }
            }
            return ohneAnfuehrung(von, ende, w);
        }

        /** Ob an {@code p} ein Wert enden darf: Textende, {@code ;}, Leerraum, Zeilenende oder ein Schlusszeichen. */
        private boolean endetWertHier(int p) {
            if (p >= n) {
                return true;
            }
            char c = text.charAt(p);
            return c == ';' || GeheimnisZeichen.istLeerraum(c) || GeheimnisZeichen.istZeilenumbruch(c)
                    || ENDE_ZEICHEN.indexOf(c) >= 0;
        }

        /**
         * Position des ersten {@code ;} ab {@code p} in derselben Zeile (4 097 Zeichen weit), sonst {@link #OHNE}.
         * Der gelesene Bereich ({@code semiVon} bis {@code semiBis}) wird zwischengespeichert und nur nach hinten
         * erweitert, damit jedes Zeichen nur konstant oft gelesen wird: Ein Treffer gilt fuer jedes {@code p} bis zu
         * ihm, ein Zeilenende (oder die Grenze von 4 097 Zeichen) fuer jedes {@code p} im gelesenen Bereich.
         */
        private int erstesSemikolonAb(int p) {
            if (p < semiVon || p > semiBis || (semiTreffer >= 0 && semiTreffer < p)) {
                semiVon = p;
                semiBis = p;
                semiTreffer = -1;
                semiZeilenEnde = false;
            }
            if (semiTreffer >= p) {
                return semiTreffer;
            }
            if (semiZeilenEnde) {
                return OHNE;
            }
            int grenze = Math.min(n, p + Werttest.MAX_LAENGE + 1);
            while (semiBis < grenze) {
                char c = text.charAt(semiBis);
                if (c == ';') {
                    semiTreffer = semiBis;
                    return semiTreffer;
                }
                if (GeheimnisZeichen.istZeilenumbruch(c)) {
                    semiZeilenEnde = true;
                    return OHNE;
                }
                semiBis++;
            }
            return OHNE;
        }

        /**
         * Wert ohne Anfuehrung ab {@code w}: bis {@code ;}, Zeilenende oder dem schliessenden Zeichen eines offenen
         * Anfuehrungszeichens der Zeile, hoechstens 256 Zeichen. Ein verdoppeltes ({@code ''}) oder mit Rueckstrich
         * maskiertes ({@code \"}) Zeichen und ein Anfuehrungszeichen, hinter dem der Wert nicht enden darf, gehoeren
         * zum Wert.
         */
        private int ohneAnfuehrung(int von, int ende, int w) {
            char offen = offenesAnfuehrungszeichen(w);
            int e = w;
            while (e < n && e - w <= Werttest.MAX_LAENGE_ANFUEHRUNG && text.charAt(e) != ';'
                    && !GeheimnisZeichen.istZeilenumbruch(text.charAt(e))) {
                if (offen != 0 && text.charAt(e) == offen) {
                    if (e + 1 < n && text.charAt(e + 1) == offen) {
                        e += 2;
                        continue;
                    }
                    if ((e == w || text.charAt(e - 1) != '\\') && endetWertHier(e + 1)) {
                        break;
                    }
                }
                e++;
            }
            if (e - w > Werttest.MAX_LAENGE_ANFUEHRUNG) {
                return Math.max(ende, e);
            }
            int bis = e;
            while (bis > w && GeheimnisZeichen.istLeerraum(text.charAt(bis - 1))) {
                bis--;
            }
            if (bis > w && einzelnesSchliessendesAnfuehrungszeichen(w, bis)) {
                bis--;
            }
            boolean fund = melde(w, bis);
            nimmAus(von, e, fund ? erstesSemikolonAb(bis) : VERWERFEN);
            return e;
        }

        /** Ob {@code text[w, bis)} auf ein gerades Anfuehrungszeichen endet, das sonst nicht im Wert steht. */
        private boolean einzelnesSchliessendesAnfuehrungszeichen(int w, int bis) {
            char c = text.charAt(bis - 1);
            if (c != '"' && c != '\'') {
                return false;
            }
            for (int i = w; i < bis - 1; i++) {
                if (text.charAt(i) == c) {
                    return false;
                }
            }
            return true;
        }

        /**
         * Position des schliessenden Zeichens zum oeffnenden bei {@code w} in derselben Zeile, Inhalt von null bis
         * 256 Zeichen; ein verdoppeltes schliessendes Zeichen gehoert zum Inhalt. Sonst -1.
         */
        private int schliessendes(int w, char zu) {
            int grenze = Math.min(n, w + 1 + Werttest.MAX_LAENGE_ANFUEHRUNG + 1);
            int j = w + 1;
            while (j < grenze) {
                char d = text.charAt(j);
                if (GeheimnisZeichen.istZeilenumbruch(d)) {
                    return -1;
                }
                if (d == zu) {
                    if (j + 1 < n && text.charAt(j + 1) == zu) {
                        j += 2;
                        continue;
                    }
                    return j;
                }
                j++;
            }
            return -1;
        }

        /** Meldet den Wert, wenn er den halben Wert-Test besteht; liefert, ob ein Kandidat entstanden ist. */
        private boolean melde(int von, int bis) {
            if (Werttest.halbBesteht(text, von, bis)) {
                kandidaten.add(new Finding(art.typ(), text.substring(von, bis), von, bis, KONFIDENZ,
                        art.quelleVerbindung()));
                return true;
            }
            return false;
        }

        /**
         * Merkt den ausgewerteten Schluessel (Anfang), das Ende seines Werts und die Stelle {@code behaltBis}, bis zu
         * der ein Kandidat der Kontextregel erhalten bleibt (das erste {@code ;} hinter dem Wert, sonst
         * {@link #OHNE}; bei einem leeren oder maskierten Wert {@link #VERWERFEN}).
         */
        private void nimmAus(int schluessel, int wertEnde, int behaltBis) {
            if (anzahlAusgenommen + 3 > ausgenommen.length) {
                ausgenommen = Arrays.copyOf(ausgenommen, ausgenommen.length * 2);
            }
            ausgenommen[anzahlAusgenommen++] = schluessel;
            ausgenommen[anzahlAusgenommen++] = wertEnde;
            ausgenommen[anzahlAusgenommen++] = behaltBis;
        }

        /**
         * Ob der Schluessel bei {@code von} am Anfang eines Paars steht: unmittelbar hinter einem geraden
         * Anfuehrungszeichen ({@code connectionString="Pwd=..."}) oder, mit Leerraum dazwischen, hinter Textanfang,
         * Zeilenanfang oder {@code ;}. Hinter Leerraum nach einem Anfuehrungszeichen ({@code "Wert" Pwd=...}) ist es
         * kein Paaranfang. Der Rueckwaertslauf liest nur den Leerraum unmittelbar vor dem Schluessel; jeder
         * Leerraum-Lauf gehoert zu hoechstens einem Schluessel.
         */
        private boolean amPaarAnfang(int von) {
            if (von == 0) {
                return true;
            }
            char davor = text.charAt(von - 1);
            if (davor == '"' || davor == '\'') {
                return true;
            }
            int p = von - 1;
            while (p >= 0 && GeheimnisZeichen.istLeerraum(text.charAt(p))) {
                p--;
            }
            return p < 0 || text.charAt(p) == ';' || GeheimnisZeichen.istZeilenumbruch(text.charAt(p));
        }

        /** Ob {@code text[von, bis)} ein Name ist, der selbst ein Schluessel der Regel oder {@code pw} ist. */
        private boolean istSchluesselName(int von, int bis) {
            return gleichEiner(von, bis, ODBC_PASSWORT) || gleichEiner(von, bis, ODBC_TOKEN)
                    || GeheimnisZeichen.gleichKlein(text, von, bis, "pw");
        }

        /**
         * Ob die Zeile mit der Position {@code pos} ein Paar {@code Name=} enthaelt, dessen Name kein Schluessel der
         * Regel ist (das zweite Paar neben dem Schluessel; je Zeile einmal ermittelt).
         */
        private boolean zeileHatZweitesPaar(int pos) {
            if (pos < zeileVon || pos >= zeileBis) {
                int von = pos;
                while (von > 0 && !GeheimnisZeichen.istZeilenumbruch(text.charAt(von - 1))) {
                    von--;
                }
                int bis = pos;
                while (bis < n && !GeheimnisZeichen.istZeilenumbruch(text.charAt(bis))) {
                    bis++;
                }
                zeileVon = von;
                zeileBis = bis;
                zeileMitZweitemPaar = hatAnderesPaar(von, bis);
                gezaehltBis = von;
                anzahlDoppelt = 0;
                anzahlEinfach = 0;
            }
            return zeileMitZweitemPaar;
        }

        /**
         * Das Anfuehrungszeichen, das in der Zeile vor {@code pos} noch offen ist (ungerade Zahl davor), sonst 0:
         * Steht die Zeichenfolge in einem Attribut ({@code connectionString="Server=a;Pwd=x" />}), endet ein Wert ohne
         * Anfuehrung vor dem schliessenden Zeichen. Gezaehlt wird je Zeile einmal, aufsteigend (nach
         * {@link #zeileHatZweitesPaar}, {@code pos} liegt in der Zeile und nie vor der zuletzt gezaehlten Stelle).
         */
        private char offenesAnfuehrungszeichen(int pos) {
            for (; gezaehltBis < pos; gezaehltBis++) {
                char c = text.charAt(gezaehltBis);
                if (c == '"') {
                    anzahlDoppelt++;
                } else if (c == '\'') {
                    anzahlEinfach++;
                }
            }
            return anzahlDoppelt % 2 == 1 ? '"' : (anzahlEinfach % 2 == 1 ? '\'' : 0);
        }

        /**
         * Ob {@code text[von, bis)} ein Paar {@code Name=} mit einem Namen enthaelt, der kein Schluessel ist. Paare
         * trennt nur das {@code ;}: Ein Gleichheitszeichen im Wert in Anfuehrungszeichen ({@code Pwd = "a=b"}) macht
         * die Zeile nicht zur Zeichenfolge.
         */
        private boolean hatAnderesPaar(int von, int bis) {
            int s = von;
            while (s < bis) {
                int e = s;
                while (e < bis && text.charAt(e) != ';') {
                    e++;
                }
                if (istAnderesPaar(s, e)) {
                    return true;
                }
                s = e + 1;
            }
            return false;
        }

        /**
         * Ob {@code text[s, e)} mit einem Namen (Buchstabe, dann bis 31 Buchstaben, Ziffern, Leerzeichen, {@code _},
         * {@code -}) und {@code =} beginnt und der Name kein Schluessel der Regel ist.
         */
        private boolean istAnderesPaar(int s, int e) {
            int p = s;
            while (p < e && GeheimnisZeichen.istLeerraum(text.charAt(p))) {
                p++;
            }
            if (p >= e || !Character.isLetter(text.charAt(p))) {
                return false;
            }
            int start = p;
            while (p < e && text.charAt(p) != '=') {
                char c = text.charAt(p);
                if (!(Character.isLetterOrDigit(c) || c == ' ' || c == '_' || c == '-')) {
                    return false;
                }
                p++;
                if (p - start > MAX_NAME) {
                    return false;
                }
            }
            int bis = p;
            while (bis > start && text.charAt(bis - 1) == ' ') {
                bis--;
            }
            return p < e && !istSchluesselName(start, bis);
        }

        // -------------------------------------------------------------- Oracle-Form (D-12 Fall 2)

        private int oracle(int von, int ende) {
            int p;
            if (gleichEiner(von, ende, ORACLE_WOERTER)) {
                boolean allgemein = !gleichEiner(von, ende, ORACLE_NUR_BEFEHL);
                p = allgemein || amBefehlsanfang(von) ? nachAnkerWort(ende) : -1;
            } else if (GeheimnisZeichen.gleichKlein(text, von, ende, "jdbc")) {
                p = nachJdbcAnker(ende);
            } else {
                return ende;
            }
            return p < 0 ? ende : benutzerUndPasswort(p, ende);
        }

        /**
         * Ob das Wort bei {@code von} ein Befehl am Zeilenanfang ist (nach optionalem Leerraum) oder direkt hinter
         * einem Prompt: {@code >} ({@code SQL>}, {@code RMAN>}), {@code $} oder {@code #} mit Leerraum dazwischen.
         * {@code connect} und {@code conn} sind sonst gewoehnliche Woerter ({@code Bitte connect mit/"Admin"@Team}).
         * Der Rueckwaertslauf liest nur den Leerraum unmittelbar davor.
         */
        private boolean amBefehlsanfang(int von) {
            int p = von - 1;
            while (p >= 0 && GeheimnisZeichen.istLeerraum(text.charAt(p))) {
                p--;
            }
            if (p < 0 || GeheimnisZeichen.istZeilenumbruch(text.charAt(p))) {
                return true;
            }
            char c = text.charAt(p);
            return c == '>' || ((c == '$' || c == '#') && p < von - 1);
        }

        /** Position des Benutzernamens (oder des Anfuehrungszeichens davor) hinter Leerraum und bis zu 8 Optionen. */
        private int nachAnkerWort(int ende) {
            int p = KontextRegel.ueberspringeLeerraum(text, ende);
            if (p == ende) {
                return -1;
            }
            optionenGelesen = 0;
            for (int o = 0; o < MAX_OPTIONEN && p < n && text.charAt(p) == '-'; o++) {
                optionenGelesen = o + 1;
                int w = p;
                while (w < n && w - p <= MAX_OPTION && !GeheimnisZeichen.istLeerraum(text.charAt(w))
                        && !GeheimnisZeichen.istZeilenumbruch(text.charAt(w))) {
                    w++;
                }
                int q = KontextRegel.ueberspringeLeerraum(text, w);
                if (w - p > MAX_OPTION || q == w) {
                    return -1;
                }
                p = q;
            }
            return p;
        }

        /** Position unmittelbar hinter {@code jdbc:oracle:thin:} oder {@code jdbc:oracle:oci:}, sonst -1. */
        private int nachJdbcAnker(int ende) {
            optionenGelesen = 0;
            for (String anker : ORACLE_JDBC) {
                if (beginntMit(ende, anker)) {
                    return ende + anker.length();
                }
            }
            return -1;
        }

        private boolean beginntMit(int pos, String klein) {
            if (pos + klein.length() > n) {
                return false;
            }
            for (int i = 0; i < klein.length(); i++) {
                if (GeheimnisZeichen.asciiKlein(text.charAt(pos + i)) != klein.charAt(i)) {
                    return false;
                }
            }
            return true;
        }

        /**
         * Liest {@code Benutzer/Passwort@Ziel} ab {@code p}; meldet nur das Passwort. Liefert die Weitersuche (siehe
         * die Begruendung beim Rueckgabewert: hinter dem Passwort oder hinter dem Anker).
         */
        private int benutzerUndPasswort(int start, int ende) {
            int p = start;
            int zeichen = -1; // das oeffnende Anfuehrungszeichen der Angabe, sonst -1 (kein Zeichen ist -1)
            if (p + 1 < n && (text.charAt(p) == '"' || text.charAt(p) == '\'')
                    && istAsciiBuchstabe(text.charAt(p + 1))) {
                zeichen = text.charAt(p);
                p++;
            }
            if (p >= n || !istAsciiBuchstabe(text.charAt(p))) {
                return ende;
            }
            int u = p + 1;
            while (u < n && u - p < MAX_BENUTZER && istBenutzerZeichen(text.charAt(u))) {
                u++;
            }
            if (u >= n || text.charAt(u) != '/') {
                return ende;
            }
            int pw = u + 1;
            if (pw < n && text.charAt(pw) == '"') {
                return oracleMitAnfuehrung(pw, ende, zeichen < 0 && optionenGelesen <= 2);
            }
            int e = pw;
            while (e < n && e - pw <= MAX_PASSWORT && istPasswortZeichen(text.charAt(e))
                    && text.charAt(e) != zeichen) {
                e++;
            }
            if (e == pw || e - pw > MAX_PASSWORT || e + 1 >= n || text.charAt(e) != '@'
                    || GeheimnisZeichen.istLeerraum(text.charAt(e + 1))
                    || GeheimnisZeichen.istZeilenumbruch(text.charAt(e + 1))
                    || text.charAt(e + 1) == zeichen) {
                return ende;
            }
            melde(pw, e);
            // Bei null bis zwei Optionen ohne Anfuehrung geht die Suche wie im Stand vor dem Feature hinter dem
            // Passwort weiter (Grenze B-8: ein Geheimnis in einer Option davor wird dann nicht gelesen). Sonst
            // (drei bis acht Optionen oder Anfuehrung: dort las der alte Stand nichts) geht sie hinter dem Anker
            // weiter, damit Optionen, Benutzer und Passwort noch ausgewertet werden (S-1).
            return zeichen < 0 && optionenGelesen <= 2 ? e : ende;
        }

        /**
         * Passwort in doppelten Anfuehrungszeichen (Oracle-Schreibweise fuer Sonderzeichen,
         * {@code scott/"a@b/c"@ORCL}):
         * Der Inhalt (ein bis 128 Zeichen in einer Zeile, auch mit {@code /}, {@code @} und Leerraum) ist der Wert,
         * dahinter folgen {@code @} und mindestens ein Zeichen Ziel. {@code oeffnend} ist die Stelle des ersten
         * Anfuehrungszeichens.
         */
        private int oracleMitAnfuehrung(int oeffnend, int ende, boolean wieAlt) {
            int j = oeffnend + 1;
            while (j < n && j - oeffnend <= MAX_PASSWORT + 1 && text.charAt(j) != '"'
                    && !GeheimnisZeichen.istZeilenumbruch(text.charAt(j))) {
                j++;
            }
            if (j >= n || text.charAt(j) != '"' || j == oeffnend + 1 || j - oeffnend > MAX_PASSWORT + 1
                    || j + 2 >= n || text.charAt(j + 1) != '@' || GeheimnisZeichen.istLeerraum(text.charAt(j + 2))
                    || GeheimnisZeichen.istZeilenumbruch(text.charAt(j + 2))) {
                return ende;
            }
            melde(oeffnend + 1, j);
            return wieAlt ? j + 1 : ende;
        }

        private static boolean istAsciiBuchstabe(char c) {
            return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
        }

        private static boolean istBenutzerZeichen(char c) {
            return istAsciiBuchstabe(c) || (c >= '0' && c <= '9') || c == '_' || c == '$' || c == '#';
        }

        private static boolean istPasswortZeichen(char c) {
            return c != '/' && c != '@' && !GeheimnisZeichen.istLeerraum(c) && !GeheimnisZeichen.istZeilenumbruch(c);
        }

        // -------------------------------------------------------------- Kommandozeile (D-12 Fall 3)

        private int kommandozeile(int von, int ende) {
            if (von > 0 && !istOptionsGrenze(text.charAt(von - 1))) {
                return ende;
            }
            List<String> optionen = art == Art.PASSWORT ? OPTIONEN_PASSWORT : OPTIONEN_TOKEN;
            if (!gleichEiner(von + OPTIONS_PRAEFIX.length(), ende, optionen)
                    || ende >= n || (text.charAt(ende) != '=' && text.charAt(ende) != ' ')) {
                return ende;
            }
            int wert = ende + 1;
            if (wert >= n || GeheimnisZeichen.istLeerraum(text.charAt(wert))
                    || GeheimnisZeichen.istZeilenumbruch(text.charAt(wert))) {
                return ende;
            }
            List<Finding> einzel = new ArrayList<>(1);
            int weiter = KontextRegel.wert(text, wert, art, einzel, Klasse.K1);
            for (Finding f : einzel) {
                kandidaten.add(new Finding(f.type(), f.originalValue(), f.start(), f.end(), KONFIDENZ,
                        art.quelleVerbindung()));
            }
            return Math.max(ende, weiter);
        }

        private static boolean istOptionsGrenze(char c) {
            return c == '"' || c == '\'' || c == '`' || c == ';' || GeheimnisZeichen.istLeerraum(c)
                    || GeheimnisZeichen.istZeilenumbruch(c);
        }
    }
}
