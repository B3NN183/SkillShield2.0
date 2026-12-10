package de.skillshield.core.recognizer.server.standoracle;

import de.skillshield.core.model.Finding;
import de.skillshield.core.recognizer.server.ServerTypen;
import java.util.ArrayList;
import java.util.List;

/**
 * Die ODBC/ADO-Regel (Anforderung D-7 und D-8, Plan server-hosts-erkennung, Kapitel 1.5): Host und Datenbankname in
 * einer Verbindungszeichenfolge der Form {@code Name=Wert;Name=Wert}. Paketintern; der {@link ServerRecognizer} ruft
 * sie auf. Die Regel liest den Text von Hand, ohne regulaeren Ausdruck und ohne Netzwerkklassen; es gibt keine
 * Namensaufloesung.
 *
 * <p><b>Ablauf:</b> Der Text wird zeilenweise gelesen (Zeilenumbruch: LF, CR, CR LF, U+0085, U+2028, U+2029; ein Paar
 * ueber einen Zeilenumbruch hinweg gibt es nicht). Jede Zeile wird an {@code ;} in <b>Abschnitte</b> geteilt. Ein
 * Abschnitt enthaelt ein <b>Paar</b>, wenn vor seinem ersten {@code =} (Leerraum davor uebersprungen) mindestens ein
 * Namenszeichen steht. Der <b>Name</b> ist der Lauf aus ASCII-Buchstaben, Ziffern, Leerzeichen, {@code _} und
 * {@code -} unmittelbar vor dem {@code =}, rueckwaerts hoechstens {@value #MAX_NAME} Zeichen gelesen (feste
 * Schranke), aussen von Leerzeichen befreit. Der Name <b>endet</b> (ASCII ohne Gross-/Kleinschreibung) auf einen
 * Schluessel der Listen {@link #HOST_SCHLUESSEL} oder {@link #DIENST_SCHLUESSEL}, und davor steht der Namensanfang
 * oder ein Zeichen, das weder Buchstabe, Ziffer, {@code _} noch {@code -} ist (P-3: {@code Verbindung: Server=db01}
 * zaehlt, {@code Fileserver=x} nicht). Die Schluesselliste ist eine geschlossene, pflegbare Liste (D-7).
 *
 * <p><b>Zweites Paar (D-7, G-4):</b> Nur wenn die Zeile mindestens zwei Abschnitte mit Paar hat, werden ihre
 * Schluessel ausgewertet. Die Kandidaten einer Zeile werden bis zum Zeilenende gesammelt und erst dann uebernommen
 * oder verworfen. {@code Server=db01}, {@code Server=db01;} und {@code Setzen Sie Server=db01 in der ...} sind kein
 * Fund.
 *
 * <p><b>Wert:</b> ab dem ersten {@code =} bis zum Abschnittsende ({@code ;} oder Zeilenende), aussen von Leerraum
 * befreit. Beginnt er mit {@code jdbc:} (ASCII ohne Gross-/Kleinschreibung) oder enthaelt er {@code ://}, wertet
 * diese Regel ihn nicht aus (Oracle-Regel bzw. URL-Bestand, P-3). Host-Wert: Ein Protokollpraefix aus
 * {@link #PROTOKOLLE} ({@code tcp:}, {@code np:}, {@code lpc:}) wird uebersprungen. Hat der Rest die Form
 * {@code [//]host:port/dienst} oder {@code host:port:sid} (wie im Oracle-Ziel, Plan 1.4; der ganze Wert gehoert dazu),
 * gelten Host und Dienst wie dort, aber mit den Quellen {@link ServerRecognizer#QUELLE_ODBC_HOST} und
 * {@link ServerRecognizer#QUELLE_ODBC_DIENST} und der Konfidenz {@value #KONFIDENZ} (P-5). Sonst endet der Host am
 * ersten {@code ,}, {@code :} oder {@code \}; Port ({@code ,1433}, {@code :1433}) und Instanz
 * ({@code \SQLEXPRESS}) bleiben stehen (G-7). Ein Zeichen ausserhalb von {@code A-Z a-z 0-9 - _ .} im Host-Teil
 * (Leerzeichen, Umlaut) ist kein Fund und kein Teilfund. Dienst-Wert: der ganze Wert, Zeichen wie beim Oracle-Dienst.
 * Host und Dienst gehen durch den Wert-Test ({@link ServerWerttest}): {@code localhost}, {@code (local)},
 * IPv4-Formen, Platzhalter ({@code <host>}, {@code ${DB_HOST}}, {@code %DB_HOST%}), leere und maskierte Werte und
 * Standard-Dienstnamen ({@code master}, {@code tempdb}, ...) sind kein Fund; ein Fund ist es sonst auch dann, wenn
 * der Wert nicht wie ein Name aussieht ({@code Database=Demo}).
 *
 * <p><b>Kandidaten:</b> {@code HOST} 0,90 Quelle {@link ServerRecognizer#QUELLE_ODBC_HOST}; {@code DBDIENST} 0,90
 * Quelle {@link ServerRecognizer#QUELLE_ODBC_DIENST}. Schluessel, {@code =}, Leerraum, Protokollpraefix, Port,
 * Instanz und {@code ;} sind nie Teil eines Funds (D-3, Strukturerhaltung). Ein Abschnitt hat hoechstens einen
 * Schluessel, die Kandidaten sind sortiert und ueberlappungsfrei.
 *
 * <p><b>Laufzeit:</b> Jede Zeile wird einmal gelesen; jeder Abschnitt wird einmal bis zum ersten {@code =}
 * durchsucht, der Name hoechstens {@value #MAX_NAME} Zeichen rueckwaerts (zuzueglich des Leerraums vor dem
 * {@code =}, der zu genau einem Abschnitt gehoert) und der Wert hoechstens einmal auf {@code ://} geprueft; der
 * Host-Teil wird hoechstens 254 Zeichen weit gelesen. Keine Rekursion, kein Zuruecksetzen der Leseposition ueber
 * diese Schranken hinaus, zusaetzlicher Speicher: die Kandidaten einer Zeile. {@code Server=a;} wiederholt liefert
 * einen Fund je Wiederholung, {@code Server=} wiederholt (ein Abschnitt, ein Paar) keinen.
 *
 * <p><b>Bekannte Grenzen</b> (Tests {@code bekannteGrenze...} in {@code OdbcGrenzenTest}):
 * <ul>
 * <li>G-2: In einer Verbindungszeichenfolge ist jeder Host ein Fund, auch mit zwei Labels oder ohne Suffix
 * ({@code Server=db01;Database=Demo}); im freien Text gilt das nicht.</li>
 * <li>G-4: Ohne zweites Paar in derselben Zeile und ohne Zeilenumbruch zwischen den Paaren kein Fund.</li>
 * <li>G-7: Instanzname, Port und andere Schluessel ({@code Addr}, {@code Address}, {@code Network Address},
 * {@code Service Name}, {@code SID}, {@code Dbq}) sind nicht erfasst; {@code \SQLEXPRESS}, {@code ,1433} und
 * {@code :1433} bleiben stehen.</li>
 * <li>G-12: Nur ASCII-Namen; ein Name mit Umlaut ist kein Fund und kein Teilfund.</li>
 * <li>G-13: Ein Wert an einer zweiten Stelle ohne Schluessel bleibt dort stehen.</li>
 * <li>G-14: Standardnamen ({@code master}, {@code tempdb}) und Platzhalter bleiben stehen.</li>
 * <li>G-16: Ein Wert in geschweiften Klammern mit {@code ;} darin ({@code Pwd={a;b}}) wird am {@code ;} geteilt: Die
 * Regel kennt die Klammern nicht. Ein Schluessel-Paar hinter dem {@code ;} im Klammerwert wird ausgewertet
 * ({@code Pwd={x;Server=db01;y}} liefert einen Host), ein Klammerwert hinter einem Schluessel ist ein Platzhalter
 * ({@code Server={db;01}}: kein Host). Ein Wert am Zeilenende mit Anfuehrungszeichen oder Satzzeichen
 * ({@code Database=Demo"}, {@code Database=Demo,}) hat ein Zeichen ausserhalb der Menge und ist kein Fund.</li>
 * <li>G-16a: Dasselbe gilt fuer den Host, wenn er das letzte Paar der Zeile ist ({@code cs: "Database=Demo;
 * Server=db01"}: nur der Dienst ist Fund), fuer Werte in Anfuehrungszeichen ({@code Server="db01"},
 * {@code Server='db01';Database='Demo'}) und fuer ein Leerzeichen vor dem Port ({@code Server = tcp:db01 , 1433}).
 * Mit abschliessendem {@code ;} ({@code ...;Database=Demo;"}) ist der Dienst Fund. Ein moeglicher Ausbau (abschliessende
 * Zeichen vor dem Wert-Test abziehen) nur auf Wunsch des Nutzers.</li>
 * <li>G-16b: Die Kurzform {@code host/dienst} ohne Port im ODBC-Wert ({@code Data Source=db01/ABRPROD;User Id=u})
 * liefert weder Host noch Dienst: {@code host:port/dienst} wird nur mit Port gelesen, und der einfache Host darf kein
 * {@code /} enthalten.</li>
 * </ul>
 */
final class OdbcRegel {

    /** Host-Schluessel (D-7): geschlossene, pflegbare Liste, nur ASCII-Kleinbuchstaben und Leerzeichen. */
    static final List<String> HOST_SCHLUESSEL = List.of("server", "data source", "host");

    /** Dienst-Schluessel (D-7): geschlossene, pflegbare Liste, nur ASCII-Kleinbuchstaben und Leerzeichen. */
    static final List<String> DIENST_SCHLUESSEL = List.of("database", "initial catalog");

    /** Protokollpraefixe eines Host-Werts (D-7), die stehen bleiben: geschlossene, pflegbare Liste. */
    static final List<String> PROTOKOLLE = List.of("tcp:", "np:", "lpc:");

    /** Konfidenz der Funde dieser Regel (D-10), Stufe sicher. */
    static final double KONFIDENZ = 0.90;

    /** Hoechstzahl der Zeichen, die vor dem {@code =} rueckwaerts als Name gelesen werden. */
    static final int MAX_NAME = 32;

    private static final int MAX_PORT = 5;

    private OdbcRegel() {
    }

    /**
     * Fuegt alle ODBC-Kandidaten des Textes hinzu (aufsteigend nach {@code start}, ueberlappungsfrei).
     *
     * @param text der Text, nicht {@code null}
     * @param ziel die Liste, an die die Kandidaten angehaengt werden
     */
    static void finde(String text, List<Finding> ziel) {
        int n = text.length();
        List<Finding> zeile = new ArrayList<>();
        int von = 0;
        while (true) {
            int bis = von;
            while (bis < n && !ServerZeichen.istZeilenumbruch(text.charAt(bis))) {
                bis++;
            }
            lieseZeile(text, von, bis, zeile, ziel);
            if (bis >= n) {
                return;
            }
            von = bis + (text.charAt(bis) == '\r' && bis + 1 < n && text.charAt(bis + 1) == '\n' ? 2 : 1);
        }
    }

    /** Liest eine Zeile {@code [von, bis)}; die Kandidaten kommen nur in {@code ziel}, wenn zwei Paare da sind. */
    private static void lieseZeile(String text, int von, int bis, List<Finding> puffer, List<Finding> ziel) {
        puffer.clear();
        int paare = 0;
        int abschnitt = von;
        while (abschnitt <= bis) {
            int ende = abschnitt;
            while (ende < bis && text.charAt(ende) != ';') {
                ende++;
            }
            if (lieseAbschnitt(text, abschnitt, ende, puffer)) {
                paare++;
            }
            abschnitt = ende + 1;
        }
        if (paare >= 2) {
            ziel.addAll(puffer);
        }
    }

    /**
     * Liest einen Abschnitt {@code [von, bis)}; liefert {@code true}, wenn er ein Paar enthaelt. Ein Fund kommt in
     * {@code puffer}, wenn der Name auf einen Schluessel endet und der Wert den Wert-Test besteht.
     */
    private static boolean lieseAbschnitt(String text, int von, int bis, List<Finding> puffer) {
        int gleich = von;
        while (gleich < bis && text.charAt(gleich) != '=') {
            gleich++;
        }
        if (gleich >= bis) {
            return false;
        }
        int nameEnde = gleich;
        while (nameEnde > von && ServerZeichen.istLeerraum(text.charAt(nameEnde - 1))) {
            nameEnde--;
        }
        int lauf = nameEnde;
        while (lauf > von && nameEnde - lauf < MAX_NAME && istNamenszeichen(text.charAt(lauf - 1))) {
            lauf--;
        }
        int nameStart = lauf;
        while (nameStart < nameEnde && text.charAt(nameStart) == ' ') {
            nameStart++;
        }
        if (nameStart == nameEnde) {
            return false;
        }
        boolean host = endetAuf(text, von, nameStart, nameEnde, HOST_SCHLUESSEL);
        if (!host && !endetAuf(text, von, nameStart, nameEnde, DIENST_SCHLUESSEL)) {
            return true;
        }
        int wertStart = gleich + 1;
        while (wertStart < bis && ServerZeichen.istLeerraum(text.charAt(wertStart))) {
            wertStart++;
        }
        int wertEnde = bis;
        while (wertEnde > wertStart && ServerZeichen.istLeerraum(text.charAt(wertEnde - 1))) {
            wertEnde--;
        }
        if (!auswertbar(text, wertStart, wertEnde)) {
            return true;
        }
        if (host) {
            lieseHost(text, wertStart, wertEnde, puffer);
        } else if (ServerWerttest.dienstBesteht(text, wertStart, wertEnde)) {
            puffer.add(new Finding(ServerTypen.DBDIENST, text.substring(wertStart, wertEnde), wertStart, wertEnde,
                    KONFIDENZ, ServerRecognizer.QUELLE_ODBC_DIENST));
        }
        return true;
    }

    private static boolean istNamenszeichen(char c) {
        return ServerZeichen.istAsciiBuchstabeOderZiffer(c) || c == ' ' || c == '_' || c == '-';
    }

    /**
     * Ob {@code text[nameStart, nameEnde)} auf einen Schluessel der Liste endet und davor der Namensanfang oder ein
     * Zeichen steht, das weder Buchstabe, Ziffer, {@code _} noch {@code -} ist.
     */
    private static boolean endetAuf(String text, int abschnittStart, int nameStart, int nameEnde,
            List<String> schluessel) {
        for (String s : schluessel) {
            int ks = nameEnde - s.length();
            if (ks < nameStart || !gleichKlein(text, ks, s)) {
                continue;
            }
            if (ks == abschnittStart || !istSchluesselNachbar(text.charAt(ks - 1))) {
                return true;
            }
        }
        return false;
    }

    private static boolean istSchluesselNachbar(char c) {
        return ServerZeichen.istAsciiBuchstabeOderZiffer(c) || c == '_' || c == '-';
    }

    /** Ob {@code text} ab {@code pos} ASCII-gleich (ohne Gross-/Kleinschreibung) dem Kleinbuchstaben-Wort ist. */
    private static boolean gleichKlein(String text, int pos, String klein) {
        if (pos < 0 || pos + klein.length() > text.length()) {
            return false;
        }
        for (int k = 0; k < klein.length(); k++) {
            if (ServerZeichen.asciiKlein(text.charAt(pos + k)) != klein.charAt(k)) {
                return false;
            }
        }
        return true;
    }

    /** P-3: Ein Wert mit {@code jdbc:} am Anfang oder {@code ://} darin wertet diese Regel nicht aus. */
    private static boolean auswertbar(String text, int start, int ende) {
        if (ende - start >= 5 && gleichKlein(text, start, "jdbc:")) {
            return false;
        }
        for (int p = start; p + 2 < ende; p++) {
            if (text.charAt(p) == ':' && text.charAt(p + 1) == '/' && text.charAt(p + 2) == '/') {
                return false;
            }
        }
        return true;
    }

    /** Liest den Host-Wert {@code [start, ende)}: Protokollpraefix, Oracle-Form oder Host bis {@code , : \}. */
    private static void lieseHost(String text, int start, int ende, List<Finding> puffer) {
        int p = start;
        for (String protokoll : PROTOKOLLE) {
            if (p + protokoll.length() <= ende && gleichKlein(text, p, protokoll)) {
                p += protokoll.length();
                break;
            }
        }
        if (lieseForm(text, p, ende, puffer)) {
            return;
        }
        int hostEnde = p;
        while (hostEnde < ende && hostEnde - p <= ServerWerttest.MAX_HOST && text.charAt(hostEnde) != ','
                && text.charAt(hostEnde) != ':' && text.charAt(hostEnde) != '\\') {
            hostEnde++;
        }
        fuegeHostHinzu(text, p, hostEnde, puffer);
    }

    /**
     * Die Form {@code [//]host:port/dienst} oder {@code [//]host:port:sid}, die den ganzen Wert bis {@code ende}
     * belegt (P-5). Liefert {@code false}, wenn der Wert nicht diese Form hat (dann gilt die einfache Regel).
     */
    private static boolean lieseForm(String text, int start, int ende, List<Finding> puffer) {
        int p = start;
        if (p + 1 < ende && text.charAt(p) == '/' && text.charAt(p + 1) == '/') {
            p += 2;
        }
        int hostStart = p;
        while (p < ende && p - hostStart <= ServerWerttest.MAX_HOST && ServerWerttest.istHostzeichen(text.charAt(p))) {
            p++;
        }
        int hostEnde = p;
        if (hostEnde == hostStart || hostEnde - hostStart > ServerWerttest.MAX_HOST || p >= ende
                || text.charAt(p) != ':') {
            return false;
        }
        int portStart = p + 1;
        int q = portStart;
        while (q < ende && q - portStart <= MAX_PORT && ServerZeichen.istAsciiZiffer(text.charAt(q))) {
            q++;
        }
        if (q == portStart || q - portStart > MAX_PORT || q >= ende) {
            return false;
        }
        if (text.charAt(q) != '/' && text.charAt(q) != ':') {
            return false;
        }
        int dienstStart = q + 1;
        int r = dienstStart;
        while (r < ende && r - dienstStart <= ServerWerttest.MAX_DIENST
                && ServerWerttest.istDienstzeichen(text.charAt(r))) {
            r++;
        }
        if (r != ende) {
            return false;
        }
        fuegeHostHinzu(text, hostStart, hostEnde, puffer);
        if (ServerWerttest.dienstBesteht(text, dienstStart, ende)) {
            puffer.add(new Finding(ServerTypen.DBDIENST, text.substring(dienstStart, ende), dienstStart, ende,
                    KONFIDENZ, ServerRecognizer.QUELLE_ODBC_DIENST));
        }
        return true;
    }

    private static void fuegeHostHinzu(String text, int start, int ende, List<Finding> puffer) {
        if (ServerWerttest.hostBesteht(text, start, ende)) {
            puffer.add(new Finding(ServerTypen.HOST, text.substring(start, ende), start, ende, KONFIDENZ,
                    ServerRecognizer.QUELLE_ODBC_HOST));
        }
    }
}
