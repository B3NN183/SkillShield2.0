package de.skillshield.core;

import de.skillshield.core.model.ConfidenceLevel;
import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import java.util.ArrayList;
import java.util.List;

/**
 * Positivkorpus (Plan server-hosts-erkennung, Kapitel 7.3, T-2; Anforderung AK-40): synthetische Faelle mit den
 * erwarteten Funden dieses Features (Typ, Bereich, Konfidenz, Stufe, Quelle). Jeder Fall nennt Fall-ID, Kategorie
 * ({@code IPV6}, {@code FQDN}, {@code ORACLE}, {@code ODBC}), den Text und die erwarteten Bereiche. Die Bereiche
 * entstehen beim Zusammensetzen aus {@link Bau}: Text und markierter Fund werden nacheinander angehaengt, die
 * Positionen sind damit nie von Hand gezaehlt.
 *
 * <p>Alle Namen und Adressen sind erfunden (Anforderung D-16): Hostnamen nur mit {@code kvbsp}, {@code .local},
 * {@code .intern}, {@code .lan}, {@code .corp}, {@code .internal}; IPv6 nur aus {@code 2001:db8::/32} und
 * {@code fe80::}. Das {@code @}-Zeichen steht getrennt ({@link SynthetischeServer#AT}); Beispielpasswoerter stammen
 * aus {@link SynthetischeGeheimnisse}. Lange Ketten (AK-7) entstehen zur Laufzeit.
 *
 * <p><b>Erwartung je Fall.</b> Der Scanner liefert dieselben Funde wie {@code ALT} und dazu genau die hier genannten
 * Funde dieses Features. Kein Fall liegt auf einer Position, die {@code ALT} schon abdeckt; das haelt
 * {@code ServerPositivKorpusTest} fest (sonst gaelte die Lueckenregel und die Erwartung waere eine andere).
 *
 * <p>Eingefroren ab Abnahme T-2 (Plan Kapitel 6.3).
 */
final class ServerPositivKorpus {

    static final String IPV6 = "IPV6";
    static final String FQDN = "FQDN";
    static final String ORACLE = "ORACLE";
    static final String ODBC = "ODBC";

    static final FindingType HOST = new FindingType("HOST");
    static final FindingType DBDIENST = new FindingType("DBDIENST");

    static final String Q_FQDN = "fqdn";
    static final String Q_JDBC_HOST = "jdbc-host";
    static final String Q_JDBC_DIENST = "jdbc-dienst";
    static final String Q_ODBC_HOST = "odbc-host";
    static final String Q_ODBC_DIENST = "odbc-dienst";
    static final String Q_IPV6 = "ipv6";

    private static final String AT = SynthetischeServer.AT;
    private static final String AE = String.valueOf((char) 0xE4);
    private static final String UE = String.valueOf((char) 0xFC);
    private static final String EMOJI = new String(Character.toChars(0x1F600));
    private static final String QUOTE_UNTEN = String.valueOf((char) 0x201E);
    private static final String QUOTE_OBEN = String.valueOf((char) 0x201C);

    /** Ein erwarteter Fund dieses Features. */
    record Erwartung(FindingType typ, int start, int end, double konfidenz, String quelle) {

        Finding finding(String text) {
            return new Finding(typ, text.substring(start, end), start, end, konfidenz, quelle);
        }

        ConfidenceLevel stufe() {
            return ConfidenceLevel.of(konfidenz);
        }
    }

    /**
     * Ein Fall des Positivkorpus.
     *
     * @param id        Fall-ID (Kategorie und laufende Nummer), die einzige Angabe in Testmeldungen
     * @param kategorie eine der {@link ServerPruefstand#KATEGORIEN}
     * @param text      der Text (steht nie in einer Meldung)
     * @param funde     die erwarteten Funde, aufsteigend, ueberlappungsfrei
     */
    record Fall(String id, String kategorie, String text, List<Erwartung> funde) {

        /** Nur die ID, nie Text oder Werte. */
        @Override
        public String toString() {
            return "Fall[" + id + "]";
        }

        /** Die Erwartung als {@link Finding}-Liste. */
        List<Finding> erwarteteFunde() {
            List<Finding> liste = new ArrayList<>();
            for (Erwartung e : funde) {
                liste.add(e.finding(text));
            }
            return liste;
        }
    }

    /** Ein markierter Wert mit Typ, Konfidenz und Quelle. */
    record Treffer(String wert, FindingType typ, double konfidenz, String quelle) {

        /** Nur Quelle und Laenge, nie der Wert. */
        @Override
        public String toString() {
            return "Treffer[" + quelle + ", laenge=" + wert.length() + "]";
        }
    }

    /** Baut Text und erwartete Funde nacheinander auf. */
    static final class Bau {
        private final StringBuilder text = new StringBuilder();
        private final List<Erwartung> funde = new ArrayList<>();

        Bau text(String s) {
            text.append(s);
            return this;
        }

        Bau fund(Treffer t) {
            int start = text.length();
            text.append(t.wert());
            funde.add(new Erwartung(t.typ(), start, text.length(), t.konfidenz(), t.quelle()));
            return this;
        }

        /** Haengt Strings und {@link Treffer} in der gegebenen Reihenfolge an. */
        Bau teile(Object... teile) {
            for (Object t : teile) {
                if (t instanceof Treffer treffer) {
                    fund(treffer);
                } else {
                    text((String) t);
                }
            }
            return this;
        }

        String text() {
            return text.toString();
        }

        List<Erwartung> funde() {
            return List.copyOf(funde);
        }
    }

    // ------------------------------------------------------------------ markierte Werte

    /** FQDN im freien Text (D-4, D-10): HOST, 0,90, {@code fqdn}. */
    static Treffer host(String wert) {
        return new Treffer(wert, HOST, 0.90, Q_FQDN);
    }

    /** Host im Oracle-Ziel: HOST, 0,95, {@code jdbc-host}. */
    static Treffer jh(String wert) {
        return new Treffer(wert, HOST, 0.95, Q_JDBC_HOST);
    }

    /** Dienst im Oracle-Ziel: DBDIENST, 0,95, {@code jdbc-dienst}. */
    static Treffer jd(String wert) {
        return new Treffer(wert, DBDIENST, 0.95, Q_JDBC_DIENST);
    }

    /** Host in der ODBC/ADO-Zeichenfolge: HOST, 0,90, {@code odbc-host}. */
    static Treffer oh(String wert) {
        return new Treffer(wert, HOST, 0.90, Q_ODBC_HOST);
    }

    /** Dienst in der ODBC/ADO-Zeichenfolge: DBDIENST, 0,90, {@code odbc-dienst}. */
    static Treffer od(String wert) {
        return new Treffer(wert, DBDIENST, 0.90, Q_ODBC_DIENST);
    }

    /** IPv6: IP, volle Form 0,90, verkuerzte Form (mit {@code ::}) 0,85, {@code ipv6}. */
    static Treffer ip(String wert) {
        return new Treffer(wert, FindingType.IP, wert.contains("::") ? 0.85 : 0.90, Q_IPV6);
    }

    // ------------------------------------------------------------------ die Faelle

    private static List<Fall> faelle;

    /** Alle Faelle in fester Reihenfolge (Kategorien nacheinander: FQDN, ORACLE, ODBC, IPV6). */
    static synchronized List<Fall> faelle() {
        if (faelle == null) {
            List<Fall> liste = new ArrayList<>();
            fqdn(liste);
            oracle(liste);
            odbc(liste);
            ipv6(liste);
            faelle = List.copyOf(liste);
        }
        return faelle;
    }

    private static void add(List<Fall> liste, String kategorie, Object... teile) {
        long nummer = liste.stream().filter(f -> f.kategorie().equals(kategorie)).count() + 1;
        Bau bau = new Bau().teile(teile);
        String id = kategorie + "-" + (nummer < 10 ? "0" : "") + nummer;
        liste.add(new Fall(id, kategorie, bau.text(), bau.funde()));
    }

    private static void fqdn(List<Fall> l) {
        String f = SynthetischeServer.FQDN;
        // AK-1, AK-2: Referenz und alle Suffixe, Gross-/Kleinschreibung, mehrere Labels
        add(l, FQDN, "Dienst l" + AE + "uft auf ", host(f), " seit gestern.");
        for (String suffix : SynthetischeServer.SUFFIXE) {
            add(l, FQDN, "Der Dienst l" + AE + "uft auf ", host(SynthetischeServer.host("app01", suffix)),
                    " seit gestern.");
        }
        add(l, FQDN, "Der Dienst l" + AE + "uft auf ", host("APP01.KVBSP.LOCAL"), " seit gestern.");
        add(l, FQDN, "Der Dienst l" + AE + "uft auf ", host("App01.Kvbsp.Local"), " seit gestern.");
        add(l, FQDN, "Der Dienst l" + AE + "uft auf ", host("a.b.c.kvbsp.local"), " seit gestern.");
        add(l, FQDN, "Der Dienst l" + AE + "uft auf ", host("my-server-01.kvbsp.lan"), " seit gestern.");
        // AK-6, AK-8: ganze Kette, erstes Label mit Ziffer am Anfang
        add(l, FQDN, "Der Server ", host("x.a.b.local"), " antwortet.");
        add(l, FQDN, "Der Server ", host("4a.kvbsp.local"), " antwortet.");
        add(l, FQDN, "Der Server ", host("123abc.kvbsp.local"), " antwortet.");
        add(l, FQDN, "Der Server ", host("a-b.c-d.kvbsp.internal"), " antwortet.");
        // AK-3: Ende des Funds, Satzzeichen-Grenzen
        add(l, FQDN, "Dienst l" + AE + "uft auf ", host(f), ".");
        add(l, FQDN, "Dienst (", host(f), ") l" + AE + "uft.");
        add(l, FQDN, "Dienst \"", host(f), "\" l" + AE + "uft.");
        add(l, FQDN, "Dienste ", host(f), ", danach weitere.");
        add(l, FQDN, "Die Verbindung zu ", host(f), ":1521 steht.");
        add(l, FQDN, "Die Freigabe ", host(f), "/share ist leer.");
        add(l, FQDN, "Ziel ", host(f), "; n" + AE + "chster Schritt.");
        add(l, FQDN, host(f), " l" + AE + "uft wieder.");
        add(l, FQDN, "Neustart von ", host(f));
        add(l, FQDN, host(f));
        add(l, FQDN, "Name '", host(f), "' ist bekannt.");
        add(l, FQDN, "Ist das ", host(f), "?");
        add(l, FQDN, "Das ist ", host(f), "!");
        add(l, FQDN, "Name [", host(f), "] ist bekannt.");
        add(l, FQDN, "Name `", host(f), "` ist bekannt.");
        add(l, FQDN, "Name " + QUOTE_UNTEN, host(f), QUOTE_OBEN + " ist bekannt.");
        // AK-9: Kontextwort vor einem FQDN, Fund wegen D-4
        add(l, FQDN, "Host: ", host("wiki.kvbsp.local"));
        add(l, FQDN, "Server ", host("wiki.kvbsp.local"), " ist erreichbar.");
        // Auszeichnung, Tabelle, Tabulator
        add(l, FQDN, "| ", host(f), " | aktiv |");
        add(l, FQDN, "**", host(f), "** ist aktiv.");
        add(l, FQDN, "Name:\t", host(f), "\tStatus");
        // mehrere Funde in einer Zeile, Zeilenumbruch zwischen zwei Zeilen
        add(l, FQDN, "Zwischen ", host("app01.kvbsp.local"), " und ", host("app02.kvbsp.lan"),
                " besteht eine Verbindung.");
        add(l, FQDN, host("a1.kvbsp.local"), ", ", host("a2.kvbsp.intern"), " und ", host("a3.kvbsp.corp"), ".");
        add(l, FQDN, host("app01.kvbsp.local"), "\n", host("app02.kvbsp.local"));
        add(l, FQDN, "Erste Zeile ", host("app01.kvbsp.local"), "\r\nzweite Zeile ", host("app02.kvbsp.local"));
        // AK-48: Emoji direkt vor und hinter dem Fund (nie mitten im Surrogatpaar)
        add(l, FQDN, EMOJI, host(f), EMOJI);
        // AK-7: Labellaenge 63 und Kettenlaenge 253 sind Funde
        add(l, FQDN, "Der Name ", host("a".repeat(63) + ".kvbsp.local"), " ist lang.");
        add(l, FQDN, "Der Name ", host(ServerPruefstand.kette(253)), " ist lang.");
        add(l, FQDN, "Ein ", host("a.b.c.d.e.kvbsp.local"), " mit sieben Labels.");
    }

    private static void oracle(List<Fall> l) {
        String thin = "jdbc:oracle:thin:" + AT;
        String f = SynthetischeServer.FQDN;
        String d = SynthetischeServer.DIENST;
        String p3 = SynthetischeServer.P3;
        // AK-11: Referenz (Verbindungszeile des Referenz-Tickets)
        add(l, ORACLE, "Verbindung: " + thin, jh(f), ":1521/", jd(d), ", Schema ABR_STAGE, Tabelle T_EXPORT_QUEUE.");
        add(l, ORACLE, thin, jh(f), ":1521/", jd(d));
        // AK-12: Formvarianten
        add(l, ORACLE, thin + "//", jh("dbsrv-ora01"), ":1521/", jd(d));
        add(l, ORACLE, thin, jh("dbsrv-ora01"), ":1521:", jd(d));
        add(l, ORACLE, "JDBC:ORACLE:THIN:" + AT, jh("dbsrv-ora01"), ":1521/", jd(d));
        add(l, ORACLE, "jdbc:oracle:oci:" + AT, jh("dbsrv-ora01"), ":1521/", jd(d));
        add(l, ORACLE, thin, jh("dbsrv-ora01"), ":1521/", jd(d + ".kvbsp.local"));
        add(l, ORACLE, thin, jh("dbsrv-ora01"), ":1521");
        add(l, ORACLE, "Ziel " + thin, jh("dbsrv-ora01"), ":1521 ist erreichbar.");
        add(l, ORACLE, thin, jh("dbsrv-ora01"), ":1521/", jd(d), ", Schema X");
        add(l, ORACLE, thin, jh("dbsrv-ora01"), ":1521/", jd(d), ". Danach Neustart.");
        add(l, ORACLE, "(" + thin, jh("dbsrv-ora01"), ":1521/", jd(d), ")");
        add(l, ORACLE, "url=\"" + thin, jh("dbsrv-ora01"), ":1521/", jd(d), "\"");
        // AK-13, AK-14: mit Benutzer und Passwort, Kommandozeilen (das Passwort bleibt ein Fund des Bestands)
        add(l, ORACLE, "jdbc:oracle:thin:scott/" + p3 + AT, jh("dbsrv-ora01"), ":1521/", jd(d));
        for (String anker : List.of("sqlplus", "sqlplus -S", "CONNECT", "expdp", "sqlldr", "impdp", "conn")) {
            add(l, ORACLE, anker + " scott/" + p3 + AT, jh("dbsrv-ora01"), ":1521/", jd(d));
        }
        add(l, ORACLE, "sqlplus scott" + AT, jh("dbsrv-ora01"), ":1521/", jd(d));
        // D-8: Standardname als Dienst und localhost als Host sind einzeln kein Fund
        add(l, ORACLE, thin, jh("dbsrv-ora01"), ":1521/orcl");
        add(l, ORACLE, thin, jh("dbsrv-ora01"), ":1521/XE");
        add(l, ORACLE, thin + "localhost:1521/", jd(d));
        // Port, Zeichen in Host und Dienst
        add(l, ORACLE, thin, jh("dbsrv-ora01"), ":1/", jd(d));
        add(l, ORACLE, thin, jh("dbsrv-ora01"), ":65535/", jd(d));
        add(l, ORACLE, thin, jh("db_ora-01.kvbsp.lan"), ":1521/", jd("ABR$PROD"));
        add(l, ORACLE, thin, jh("dbsrv-ora01"), ":1521/", jd("ABR#PROD-2"));
        // mehrere Funde in einer Zeile, Zeilenumbruch
        add(l, ORACLE, "Quelle " + thin, jh("db01"), ":1521/", jd("QUELLE"), " und Ziel " + thin, jh("db02"),
                ":1521/", jd("ZIEL"), ".");
        add(l, ORACLE, thin, jh("db01"), ":1521/", jd("QUELLE"), "\n" + thin, jh("db02"), ":1521/", jd("ZIEL"));
    }

    private static void odbc(List<Fall> l) {
        String p1 = SynthetischeServer.P1;
        // AK-17: Referenz und Schluesselvarianten
        add(l, ODBC, "Driver={X};Server=", oh("db01"), ";Database=", od("Demo"), ";Uid=u;Pwd=" + p1 + ";");
        add(l, ODBC, "Data Source=", oh("db01"), ";Initial Catalog=", od("Demo"), ";User Id=u");
        add(l, ODBC, "Host=", oh("db01.kvbsp.local"), ";Database=", od("Demo"));
        // AK-18: Anhaenge bleiben stehen
        add(l, ODBC, "Server=tcp:", oh("db01"), ",1433;Database=", od("Demo"), ";");
        add(l, ODBC, "Server=", oh("db01"), ":1433;Database=", od("Demo"), ";");
        add(l, ODBC, "Server=", oh("db01"), "\\SQLEXPRESS;Database=", od("Demo"), ";");
        add(l, ODBC, "Data Source=", oh("dbsrv-ora01"), ":1521/", od("ABRPROD"), ";Application Name=x");
        add(l, ODBC, "Server=np:", oh("db01"), ";Database=", od("Demo"), ";");
        add(l, ODBC, "Server=lpc:", oh("db01"), ";Database=", od("Demo"), ";");
        // Gross-/Kleinschreibung der Schluessel, Leerraum um das Gleichheitszeichen
        add(l, ODBC, "SERVER=", oh("db01"), ";DATABASE=", od("Demo"), ";");
        add(l, ODBC, "server=", oh("db01"), ";database=", od("Demo"), ";");
        add(l, ODBC, "Data source=", oh("db01"), ";initial catalog=", od("Demo"), ";");
        add(l, ODBC, "Server = ", oh("db01"), ";Database = ", od("Demo"), ";");
        // nur ein Wert, aber zweites Paar vorhanden
        add(l, ODBC, "Server=", oh("db01"), ";Encrypt=yes");
        add(l, ODBC, "Database=", od("Demo"), ";Encrypt=yes");
        add(l, ODBC, "Server=", oh("db01"), ";Database=master;");
        add(l, ODBC, "Server=localhost;Database=", od("Demo"));
        add(l, ODBC, "Server=(local);Database=", od("Demo"));
        // eingebettet in Text, Anfuehrungszeichen, Zeilenumbruch
        add(l, ODBC, "Verbindung: Server=", oh("db01"), ";Database=", od("Demo"));
        add(l, ODBC, "cs: \"Server=", oh("db01"), ";Database=", od("Demo"), ";\"");
        add(l, ODBC, "Server=", oh("db01"), ";Database=", od("Demo"), ";\nServer=", oh("db02"), ";Database=",
                od("Test"), ";");
        add(l, ODBC, "Server=", oh("db01"), ";Database=", od("Demo"), ";Server=", oh("db02"));
        add(l, ODBC, "Server=", oh("db_01-a"), ";Database=", od("Demo_2-x"), ";");
    }

    private static void ipv6(List<Fall> l) {
        // AK-23: Formen
        for (String adresse : List.of(SynthetischeServer.IPV6_VOLL, SynthetischeServer.IPV6_KURZ,
                "2001:DB8::8a2e:370:7334", SynthetischeServer.IPV6_LINK_LOCAL, "2001:db8::")) {
            add(l, IPV6, "Adresse ", ip(adresse), " ist belegt.");
        }
        add(l, IPV6, ip(SynthetischeServer.IPV6_KURZ));
        // AK-24: Umgebung
        add(l, IPV6, "Dienst auf [", ip("2001:db8::1"), "]:8443 erreichbar.");
        add(l, IPV6, "Netz ", ip("2001:db8::"), "/32 ist belegt.");
        add(l, IPV6, "Gateway ", ip("2001:db8::1"), ".");
        add(l, IPV6, "Adressen ", ip("2001:db8::1"), ", ", ip("2001:db8::2"), " sind frei.");
        add(l, IPV6, "Schnittstelle ", ip("fe80::1"), "%eth0 ist aktiv.");
        // weitere Grenzen: Klammern, Anfuehrungszeichen, Semikolon, Zeilenumbruch, Tabulator, Emoji
        add(l, IPV6, "Gateway (", ip("2001:db8::1"), ") ist aktiv.");
        add(l, IPV6, "Gateway \"", ip("2001:db8::1"), "\" ist aktiv.");
        add(l, IPV6, "Gateway ", ip("2001:db8::1"), "; n" + AE + "chster Schritt.");
        add(l, IPV6, "ping ", ip("2001:db8::1"), "\nping ", ip("2001:db8::2"));
        add(l, IPV6, "ping\t", ip("2001:db8::1"), "\tOK");
        add(l, IPV6, EMOJI, ip("2001:db8::1"), EMOJI);
        add(l, IPV6, "Netz ", ip("2001:db8:1::"), "/48 und ", ip("fe80::a:b:c:d"), "/64.");
        // weitere Schreibweisen
        add(l, IPV6, "Adresse ", ip("2001:0db8:0000:0000:0000:0000:0000:0001"), " ist belegt.");
        add(l, IPV6, "Adresse ", ip("2001:db8:0:0:0:0:0:1"), " ist belegt.");
        add(l, IPV6, "Adresse ", ip("2001:DB8:0:0:0:0:0:1"), " ist belegt.");
        add(l, IPV6, "Adresse ", ip("fe80:0:0:0:a:b:c:d"), " ist belegt.");
        add(l, IPV6, "Adresse ", ip("2001:db8::a1"), " ist belegt.");
        add(l, IPV6, "Adresse ", ip("fe80::a:b:c:d:e"), " ist belegt.");
        add(l, IPV6, "Die Verbindung zu ", ip("2001:db8::1"), " ist gest" + UE + "rt.");
    }
}
