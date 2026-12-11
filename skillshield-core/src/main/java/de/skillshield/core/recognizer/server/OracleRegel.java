package de.skillshield.core.recognizer.server;

import de.skillshield.core.model.Finding;
import java.util.Comparator;
import java.util.List;

/**
 * Die Oracle-Regel (Anforderung D-6 bis D-8, Plan server-hosts-erkennung, Kapitel 1.4): Host und Dienstname im
 * Verbindungsziel einer Oracle-Verbindung (JDBC thin, Oracle-Form, Kommandozeile). Paketintern; der
 * {@link ServerRecognizer} ruft sie auf. Die Regel liest den Text von Hand, ohne regulaeren Ausdruck und ohne
 * Netzwerkklassen; es gibt keine Namensaufloesung.
 *
 * <p><b>Anker</b> (Vergleich ASCII ohne Gross-/Kleinschreibung): {@link #JDBC_ANKER} ({@code jdbc:oracle:thin:},
 * {@code jdbc:oracle:oci:}; Grenze davor: kein Wortzeichen) und {@link #WORT_ANKER} ({@code sqlplus}, {@code sqlldr},
 * {@code expdp}, {@code impdp}, {@code connect}, {@code conn}; ganzes Wort: davor und dahinter kein Wortzeichen,
 * kein {@code _}, kein {@code -}). Die Listen sind eigene Konstanten (OF-6): Die Verbindungsregel der
 * Geheimnis-Erkenner ist paketintern und versiegelt und wird nicht aufgerufen. {@code OracleAnkerAbgleichTest}
 * belegt, dass beide Regeln an denselben Zeilen arbeiten: Abweichung: Die Verbindungsregel wertet {@code connect}
 * und {@code conn} nur am Zeilenanfang oder hinter einem Prompt aus; diese Regel wertet sie als ganzes Wort in jeder
 * Stellung aus (mehr Schutz; der Port ist Pflicht und die Form {@code Benutzer@Host:Port} eng).
 *
 * <p><b>Form hinter dem Anker:</b> JDBC-Anker: unmittelbar danach {@code @} oder {@code Benutzer[/Passwort]@}.
 * Wort-Anker: Leerraum derselben Zeile, hoechstens acht Optionen ({@code -} und bis zu 64 Zeichen ohne Leerraum, je
 * gefolgt von Leerraum), dann {@code Benutzer[/Passwort]@} als Pflicht ({@code sqlplus @skript.sql} ist ein
 * Skriptaufruf, kein Ziel). Unmittelbar vor dem Benutzer darf genau ein {@code "} oder {@code '} stehen (die ganze
 * Angabe in Anfuehrungszeichen, {@code sqlplus "scott/pw@dbx:1521/ABRX"}); es wird uebersprungen, bleibt im Text und
 * ist dann das Ende des Passworts (D-9 b; {@code "scott/pw"@dbx} ist kein Ziel). Ein maskiertes ({@code \"scott}),
 * von Leerraum gefolgtes oder doppeltes Zeichen ist keine Anfuehrung. Benutzer: ASCII-Buchstabe und bis zu 29 aus
 * {@code A-Z a-z 0-9 _ $ #}; Passwort: 1 bis
 * 128 Zeichen ohne Leerraum, {@code /} und {@code @}; {@code Benutzer@} ohne Passwort zaehlt ebenfalls (P-4), auch
 * mit mehr als zwei Optionen und in Anfuehrung (D-10).
 *
 * <p><b>Ziel:</b> optional {@code //}, dann der Host (1 bis 253 Zeichen aus {@code A-Z a-z 0-9 - _ .}), {@code :} und
 * der Port (1 bis 5 ASCII-Ziffern; <b>Pflicht</b>, G-6). Danach {@code /} oder {@code :} und der Dienst (1 bis 128
 * Zeichen aus {@code A-Z a-z 0-9 _ - . $ #}; abschliessende Punkte gehoeren nicht dazu; ein Komma, Leerraum oder
 * Klammer beendet ihn) oder kein Dienst; dann darf hinter dem Port kein ASCII-Buchstabe, keine Ziffer und kein
 * {@code _} stehen. Host und Dienst gehen durch den Wert-Test ({@link ServerWerttest}); ein verworfener Host
 * verwirft den Dienst nicht und umgekehrt ({@code @localhost:1521/ABRPROD}: nur der Dienst;
 * {@code @dbsrv-ora01:1521/orcl}: nur der Host). Ein Dienst, hinter dem ein Wortzeichen ausserhalb von ASCII
 * (Umlaut) steht, ist kein Fund und kein Teilfund (G-12). Kandidaten: {@code HOST} 0,95 Quelle
 * {@link ServerRecognizer#QUELLE_JDBC_HOST}; {@code DBDIENST} 0,95 Quelle {@link ServerRecognizer#QUELLE_JDBC_DIENST}.
 * Schema, Anker, Benutzer, Passwort, {@code @}, {@code //}, Port und Trenner sind nie Teil eines Funds (D-3).
 *
 * <p><b>Weitersuche hinter dem Anker:</b> Nach jedem Anker, gleichgueltig ob ein Ziel gelesen wurde, geht die Suche
 * hinter dem Anker weiter, nicht hinter dem Ziel. Dadurch liegt ein Dienstname, der mit dem Anfang des naechsten
 * Ankers zusammenfaellt ({@code jdbc:oracle:thin:@a:1/jdbc:oracle:thin:@a:1/}), den naechsten Anker nicht
 * zu, und das naechste Ziel geht nicht verloren (Grenzlast G14: 2n - 1 Funde). Die Kandidaten verschiedener
 * Anker ueberlappen einander nicht: ein Ziel endet an Leerraum, Komma oder einem Zeichen ausserhalb der Mengen, ein
 * Anker beginnt mit einem Buchstaben und endet hinter dem Doppelpunkt (JDBC) oder an Leerraum (Wort).
 *
 * <p><b>Reihenfolge (Durchlauf 2, S-2):</b> Liest ein aeusserer Anker ueber eine Option mit innerem Anker hinweg
 * ({@code sqlplus -a -b -c -url=jdbc:oracle:thin:@h2:1521/XY scott/pw@h:1521/X}), kommt das hintere Ziel vor dem
 * inneren an; {@link #finde} ordnet die angehaengten Kandidaten am Ende nach {@code start} (fast sortiert, linear),
 * damit der {@code ServerRecognizer} beide behaelt.
 *
 * <p><b>Fehlalarmschutz:</b> {@code jdbc:postgresql://...} und {@code jdbc:sqlserver://...} haben keinen Anker dieser
 * Liste (URL-Bestand, D-12); ohne Anker kein Fund ({@code scott/pw@host:1521/x}, {@code pfad/name@host:1521/x});
 * Platzhalter, Variablen und Standardwerte nach D-8.
 *
 * <p><b>Laufzeit:</b> Jeder Anker liest hoechstens acht Optionen (je bis 66 Zeichen), ein Anfuehrungszeichen,
 * Benutzer (30), Passwort (129),
 * {@code //}, Host (254), Port (6), Dienst (129) und den Leerraum hinter dem Anker (ein Leerraum-Lauf gehoert zur
 * Kette eines Ankers; steckt in einer Option wieder ein Anker ({@code -x/sqlplus}), liest dessen Kette den Lauf
 * noch einmal, hoechstens achtmal), also eine feste Schranke je Anker. Die Suche selbst liest jede Stelle einmal als
 * moegliche Ankerstelle (feste Vorausschau von hoechstens 17 Zeichen). Keine Rekursion, kein Zuruecksetzen der
 * Leseposition ueber diese Schranken hinaus, zusaetzlicher Speicher konstant plus Kandidaten.
 *
 * <p><b>Bekannte Grenzen</b> (Tests {@code bekannteGrenze...} in {@code OracleGrenzenTest}):
 * <ul>
 * <li>G-1: {@code jdbc:postgresql://...} und {@code jdbc:sqlserver://...} bleiben URL-Funde des Bestands ohne HOST
 * und DBDIENST.</li>
 * <li>G-6: Ohne Port ({@code @ORCL}, {@code @dbsrv-ora01}) und bei TNS-Alias kein Fund; das Passwort davor bleibt
 * Fund der Geheimnis-Erkennung.</li>
 * <li>G-10: Die Oracle-Form mit Punkt im Ziel ({@code scott/pw@host.kvbsp.local:1521/ABRPROD}) bleibt im
 * bestehenden EMAIL-Fund; ein Host darin hat keinen eigenen Platzhalter, ein Dienst hinter dem EMAIL-Fund bleibt Fund
 * (Lueckenregel).</li>
 * <li>G-12: Nur ASCII-Namen; ein Name mit Umlaut ist kein Fund und kein Teilfund.</li>
 * <li>G-14: Standardnamen ({@code ORCL}, {@code XE}) und Platzhalter ({@code <host>}, {@code ${DB_HOST}}) bleiben
 * stehen; ein Platzhalter als Host verhindert das Lesen des Ziels, also auch den Dienst dahinter. Nicht darunter
 * faellt der Host als IPv6 in eckigen Klammern ({@code @[2001:db8::12]:1521/ABRPROD}): Er wird mit hoechstens 46
 * Zeichen zwischen den Klammern uebersprungen, es entsteht kein Host-Kandidat (die Adresse bleibt Fund des
 * {@code Ipv6Recognizer}), und der Dienst wird nach D-8 gelesen.</li>
 * <li>G-17: Ein TNS-Deskriptor ({@code @(DESCRIPTION=...)}) wird nicht erfasst.</li>
 * <li>G-18: Ein Passwort in Anfuehrungszeichen mit {@code @} oder {@code /} darin ({@code scott/"a@b"@host:1521/x})
 * wird nicht gelesen; Host und Dienst bleiben dann im Klartext, das Passwort schuetzt die Geheimnis-Erkennung.</li>
 * </ul>
 */
final class OracleRegel {

    /** Anker des JDBC-Treibers (D-6): geschlossene, pflegbare Liste, nur ASCII-Kleinbuchstaben. */
    static final List<String> JDBC_ANKER = List.of("jdbc:oracle:thin:", "jdbc:oracle:oci:");

    /** Woerter, die die Oracle-Form oder die Kommandozeile verankern (D-6): geschlossene, pflegbare Liste. */
    static final List<String> WORT_ANKER = List.of("sqlplus", "sqlldr", "expdp", "impdp", "connect", "conn");

    /** Konfidenz der Funde dieser Regel (D-10), Stufe sicher. */
    static final double KONFIDENZ = 0.95;

    private static final int MAX_OPTIONEN = 8;
    private static final int MAX_OPTION = 65;
    private static final int MAX_BENUTZER = 30;
    private static final int MAX_PASSWORT = 128;
    private static final int MAX_PORT = 5;
    /**
     * Abstand vom {@code [} bis zum {@code ]} bei einem IPv6-Host (Nachtrag zu T-5, Punkt 6): hoechstens 46 Zeichen
     * zwischen den Klammern.
     */
    private static final int MAX_KLAMMER = 47;

    private OracleRegel() {
    }

    /**
     * Fuegt alle Oracle-Kandidaten des Textes hinzu (je Anker erst der Host, dann der Dienst); aufsteigend nach
     * {@code start} und ueberlappungsfrei.
     *
     * @param text der Text, nicht {@code null}
     * @param ziel die Liste, an die die Kandidaten angehaengt werden
     */
    static void finde(String text, List<Finding> ziel) {
        int n = text.length();
        int vorher = ziel.size();
        int i = 0;
        while (i < n) {
            int ankerEnde = ankerEnde(text, i);
            if (ankerEnde < 0) {
                i++;
                continue;
            }
            int zielStart = zielStart(text, ankerEnde, istJdbcAnker(text, i));
            if (zielStart >= 0) {
                lieseZiel(text, zielStart, ziel);
            }
            i = ankerEnde;
        }
        // Liest ein aeusserer Anker ueber eine Option mit innerem Anker hinweg ({@code -url=jdbc:oracle:thin:@h:1/x}),
        // kommt das hintere Ziel vor dem inneren an; die Kandidaten werden nach start geordnet (S-2; fast sortiert).
        ziel.subList(vorher, ziel.size()).sort(Comparator.comparingInt(Finding::start));
    }

    /** Ob an {@code i} ein JDBC-Anker beginnt (die Grenze davor ist dann schon geprueft). */
    private static boolean istJdbcAnker(String text, int i) {
        return ServerZeichen.asciiKlein(text.charAt(i)) == 'j';
    }

    /** Das Ende des Ankers, der bei {@code i} beginnt (mit Grenzpruefung), sonst {@code -1}. */
    private static int ankerEnde(String text, int i) {
        char erstes = (char) ServerZeichen.asciiKlein(text.charAt(i));
        if (erstes < 'a' || erstes > 'z') {
            return -1;
        }
        List<String> liste = erstes == 'j' ? JDBC_ANKER : WORT_ANKER;
        for (String anker : liste) {
            if (!beginntMit(text, i, anker)) {
                continue;
            }
            int ende = i + anker.length();
            if (!grenzeDavor(text, i, erstes != 'j')) {
                return -1;
            }
            if (erstes != 'j' && !grenzeDahinterWort(text, ende)) {
                return -1;
            }
            return ende;
        }
        return -1;
    }

    private static boolean beginntMit(String text, int pos, String klein) {
        if (pos + klein.length() > text.length()) {
            return false;
        }
        for (int k = 0; k < klein.length(); k++) {
            if (ServerZeichen.asciiKlein(text.charAt(pos + k)) != klein.charAt(k)) {
                return false;
            }
        }
        return true;
    }

    /** Grenze davor: kein Wortzeichen; beim Wort-Anker zusaetzlich weder {@code _} noch {@code -}. */
    private static boolean grenzeDavor(String text, int pos, boolean wortAnker) {
        if (pos == 0) {
            return true;
        }
        int cp = text.codePointBefore(pos);
        if (ServerZeichen.istWortzeichen(cp)) {
            return false;
        }
        return !wortAnker || (cp != '_' && cp != '-');
    }

    /** Grenze hinter einem Wort-Anker: kein Wortzeichen, kein {@code _}, kein {@code -}. */
    private static boolean grenzeDahinterWort(String text, int ende) {
        if (ende >= text.length()) {
            return true;
        }
        int cp = text.codePointAt(ende);
        return !ServerZeichen.istWortzeichen(cp) && cp != '_' && cp != '-';
    }

    /**
     * Die Stelle hinter dem {@code @} (dort beginnt das Ziel), sonst {@code -1}. JDBC: sofort {@code @} oder
     * {@code Benutzer[/Passwort]@}; Wort-Anker: Leerraum, bis zu acht Optionen, dann {@code Benutzer[/Passwort]@}.
     */
    private static int zielStart(String text, int ankerEnde, boolean jdbc) {
        int n = text.length();
        int p = ankerEnde;
        if (jdbc) {
            if (p < n && text.charAt(p) == '@') {
                return p + 1;
            }
            return benutzerTeil(text, p);
        }
        int q = ueberspringeLeerraum(text, p);
        if (q == p) {
            return -1;
        }
        p = q;
        for (int o = 0; o < MAX_OPTIONEN && p < n && text.charAt(p) == '-'; o++) {
            int w = p;
            while (w < n && w - p <= MAX_OPTION && !ServerZeichen.istLeerraum(text.charAt(w))
                    && !ServerZeichen.istZeilenumbruch(text.charAt(w))) {
                w++;
            }
            q = ueberspringeLeerraum(text, w);
            if (w - p > MAX_OPTION || q == w) {
                return -1;
            }
            p = q;
        }
        return benutzerTeil(text, p);
    }

    private static int ueberspringeLeerraum(String text, int p) {
        int i = p;
        while (i < text.length() && ServerZeichen.istLeerraum(text.charAt(i))) {
            i++;
        }
        return i;
    }

    /** Liest {@code Benutzer[/Passwort]@} ab {@code p}; liefert die Stelle hinter dem {@code @}, sonst {@code -1}. */
    private static int benutzerTeil(String text, int start) {
        int n = text.length();
        int p = start;
        int zeichen = -1; // das oeffnende Anfuehrungszeichen der Angabe, sonst -1 (kein Zeichen ist -1)
        if (p + 1 < n && (text.charAt(p) == '"' || text.charAt(p) == '\'')
                && ServerZeichen.istAsciiBuchstabe(text.charAt(p + 1))) {
            zeichen = text.charAt(p);
            p++;
        }
        if (p >= n || !ServerZeichen.istAsciiBuchstabe(text.charAt(p))) {
            return -1;
        }
        int u = p + 1;
        while (u < n && u - p < MAX_BENUTZER && istBenutzerzeichen(text.charAt(u))) {
            u++;
        }
        if (u >= n) {
            return -1;
        }
        if (text.charAt(u) == '@') {
            return u + 1;
        }
        if (text.charAt(u) != '/') {
            return -1;
        }
        int pw = u + 1;
        int e = pw;
        while (e < n && e - pw <= MAX_PASSWORT && istPasswortzeichen(text.charAt(e)) && text.charAt(e) != zeichen) {
            e++;
        }
        if (e == pw || e - pw > MAX_PASSWORT || e >= n || text.charAt(e) != '@') {
            return -1;
        }
        return e + 1;
    }

    private static boolean istBenutzerzeichen(char c) {
        return ServerZeichen.istAsciiBuchstabeOderZiffer(c) || c == '_' || c == '$' || c == '#';
    }

    private static boolean istPasswortzeichen(char c) {
        return c != '/' && c != '@' && !ServerZeichen.istLeerraum(c) && !ServerZeichen.istZeilenumbruch(c);
    }

    /** Liest {@code [//]Host:Port[/Dienst]} ab {@code p} und fuegt Host und Dienst hinzu, soweit sie bestehen. */
    private static void lieseZiel(String text, int start, List<Finding> ziel) {
        int n = text.length();
        int p = start;
        if (p + 1 < n && text.charAt(p) == '/' && text.charAt(p + 1) == '/') {
            p += 2;
        }
        int hostStart = p;
        boolean klammer = p < n && text.charAt(p) == '[';
        int hostEnde;
        if (klammer) {
            // IPv6 in eckigen Klammern: hoechstens 46 Zeichen zwischen den Klammern, nur Hexziffern und : darin; die
            // Adresse bleibt Sache des Ipv6Recognizer, es entsteht kein Host-Kandidat, der Dienst wird gelesen
            int j = p + 1;
            while (j < n && j - p < MAX_KLAMMER && (ServerZeichen.istHexziffer(text.charAt(j))
                    || text.charAt(j) == ':')) {
                j++;
            }
            if (j == p + 1 || j >= n || text.charAt(j) != ']') {
                return;
            }
            p = j + 1;
            hostEnde = p;
        } else {
            while (p < n && p - hostStart <= ServerWerttest.MAX_HOST
                    && ServerWerttest.istHostzeichen(text.charAt(p))) {
                p++;
            }
            hostEnde = p;
            if (hostEnde == hostStart || hostEnde - hostStart > ServerWerttest.MAX_HOST) {
                return;
            }
        }
        if (p >= n || text.charAt(p) != ':') {
            return;
        }
        int portStart = p + 1;
        int q = portStart;
        while (q < n && q - portStart <= MAX_PORT && ServerZeichen.istAsciiZiffer(text.charAt(q))) {
            q++;
        }
        if (q == portStart || q - portStart > MAX_PORT) {
            return;
        }
        boolean dienstFolgt = q < n && (text.charAt(q) == '/' || text.charAt(q) == ':');
        if (!dienstFolgt && q < n && (ServerZeichen.istAsciiBuchstabe(text.charAt(q)) || text.charAt(q) == '_')) {
            return;
        }
        if (!klammer && ServerWerttest.hostBesteht(text, hostStart, hostEnde)) {
            ziel.add(new Finding(ServerTypen.HOST, text.substring(hostStart, hostEnde), hostStart, hostEnde,
                    KONFIDENZ, ServerRecognizer.QUELLE_JDBC_HOST));
        }
        if (dienstFolgt) {
            lieseDienst(text, q + 1, ziel);
        }
    }

    /** Liest den Dienstnamen ab {@code start}; ein Fund nur, wenn er die Laenge und den Wert-Test besteht. */
    private static void lieseDienst(String text, int start, List<Finding> ziel) {
        int n = text.length();
        int r = start;
        while (r < n && r - start <= ServerWerttest.MAX_DIENST && ServerWerttest.istDienstzeichen(text.charAt(r))) {
            r++;
        }
        if (r - start > ServerWerttest.MAX_DIENST) {
            return;
        }
        if (r < n && ServerZeichen.istWortzeichen(text.codePointAt(r))) {
            return;
        }
        int ende = r;
        while (ende > start && text.charAt(ende - 1) == '.') {
            ende--;
        }
        if (ServerWerttest.dienstBesteht(text, start, ende)) {
            ziel.add(new Finding(ServerTypen.DBDIENST, text.substring(start, ende), start, ende, KONFIDENZ,
                    ServerRecognizer.QUELLE_JDBC_DIENST));
        }
    }
}
