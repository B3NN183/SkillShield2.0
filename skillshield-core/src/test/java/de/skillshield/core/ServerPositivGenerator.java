package de.skillshield.core;

import static de.skillshield.core.ServerPositivKorpus.host;
import static de.skillshield.core.ServerPositivKorpus.ip;
import static de.skillshield.core.ServerPositivKorpus.jd;
import static de.skillshield.core.ServerPositivKorpus.jh;
import static de.skillshield.core.ServerPositivKorpus.od;
import static de.skillshield.core.ServerPositivKorpus.oh;

import de.skillshield.core.ServerPositivKorpus.Bau;
import de.skillshield.core.ServerPositivKorpus.Erwartung;
import de.skillshield.core.ServerPositivKorpus.Treffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

/**
 * Positiv-Generator (Plan server-hosts-erkennung, Kapitel 7.3, T-2; Anforderung AK-41): drei Laeufe zu je 100 000
 * Texten mit den erwarteten Funden, dazu 100 000 Texte, die D-9 verletzen (Erwartung: 0 Funde).
 * <ol>
 * <li>{@link #fqdn()}: Namensketten aus drei bis sechs Labels (1 bis 20 Zeichen aus Buchstaben, Ziffern und
 * {@code -}, nie am Rand; das erste Label enthaelt einen Buchstaben; kein Label besteht neben einem reinen
 * Ziffern-Label nur aus Ziffern), das letzte Label ist ein internes Suffix (zufaellige Gross-/Kleinschreibung),
 * in 18 Rahmensaetzen mit Satzzeichen. Erwartung: genau ein Fund {@code HOST} ueber die Kette (zwei bei den
 * Rahmen mit zwei Ketten), 0,90, {@code fqdn}.</li>
 * <li>{@link #oracleOdbc()}: je etwa zur Haelfte Oracle-Ziele (fuenfzehn Anker, drei Formen, Host und Dienst zulaessig,
 * dazu einzelne ausgeschlossene Werte: {@code localhost}, Standard-Dienstnamen) und ODBC/ADO-Zeichenfolgen
 * (Host- und Dienst-Schluessel in zufaelliger Schreibweise, Anhaenge {@code tcp:}, {@code ,port}, {@code \INSTANZ}).
 * Erwartung: genau die Funde {@code jdbc-host}, {@code jdbc-dienst} (je 0,95) und {@code odbc-host},
 * {@code odbc-dienst} (je 0,90), die die Regeln D-6 bis D-8 ergeben.</li>
 * <li>{@link #ipv6()}: gueltige Adressen nach D-9 aus {@code 2001:db8::/32} und {@code fe80::} (volle und verkuerzte
 * Form, Gross-/Kleinschreibung, 13 Rahmen mit Klammern, Praefix, Zone). Erwartung: genau ein Fund {@code IP} je
 * Adresse, 0,90 (volle Form) oder 0,85 (verkuerzt), {@code ipv6}.</li>
 * <li>{@link #verletzend()}: Folgen, die D-9 verletzen: sieben oder neun Gruppen ohne {@code ::}, zwei {@code ::},
 * eine Gruppe mit fuenf Ziffern, eine gueltige Adresse mit Buchstabe, Unterstrich oder Bindestrich direkt davor
 * oder dahinter. Erwartung: 0 Funde.</li>
 * </ol>
 * Alle Adressen liegen in {@code 2001:db8::/32} oder beginnen mit {@code fe80}; alle Namen entstehen aus Zufall und
 * enden auf eines der fuenf internen Suffixe oder gehoeren zu Oracle- und ODBC-Zeichenfolgen. Die Texte enthalten
 * keine Beispielpasswoerter ausser {@link SynthetischeServer#P1} und {@link SynthetischeServer#P3}.
 *
 * <p>Jeder Lauf ist deterministisch (fester Seed); ein kurzer Lauf ist Praefix des laengeren. Eingefroren ab
 * Abnahme T-2 samt Seeds, Listen und Reihenfolge der Zufallsaufrufe (die Siegel in {@code ServerGeneratorTest}
 * sichern das).
 */
final class ServerPositivGenerator {

    static final long SEED_FQDN = 20261203L;
    static final long SEED_VERBINDUNG = 20261204L;
    static final long SEED_IPV6 = 20261205L;
    static final long SEED_VERLETZEND = 20261206L;

    /** Zahl der Texte je Lauf (AK-41). */
    static final int ANZAHL = 100_000;

    /** Zahl der ersten Texte, ueber die das kurze Siegel gebildet wird. */
    static final int SIEGEL_ANZAHL = 1000;

    /** Verletzungsarten von {@link #verletzend()}. */
    static final int SIEBEN_GRUPPEN = 0;
    static final int NEUN_GRUPPEN = 1;
    static final int ZWEI_DOPPELPUNKTE = 2;
    static final int FUENFERGRUPPE = 3;
    static final int GRENZE = 4;

    /** Ein erzeugter Text mit der Erwartung, dem Kern (bei {@link #verletzend()} die Folge) und der Art. */
    record Text(String text, List<Erwartung> funde, String kern, int art) {

        /** Nur Art, Zahl der Funde und Laenge, nie der Text (Plan Kapitel 6). */
        @Override
        public String toString() {
            return "Text[art=" + art + ", funde=" + funde.size() + ", laenge=" + text.length() + "]";
        }
    }

    /** Ein Lauf mit der Zahl der Texte je Art. */
    record Lauf(List<Text> texte, int[] jeArt) {

        /** Nur Zahlen, nie ein Text. */
        @Override
        public String toString() {
            return "Lauf[texte=" + texte.size() + "]";
        }
    }

    private static final String AE = String.valueOf((char) 0xE4);
    private static final String UE = String.valueOf((char) 0xFC);
    private static final String HEX = "0123456789abcdef";
    private static final String ALNUM = "abcdefghijklmnopqrstuvwxyz0123456789";
    private static final String BUCHSTABEN = "abcdefghijklmnopqrstuvwxyz";

    private static final Set<String> STANDARD_DIENSTE = ServerPruefstand.STANDARD_DIENSTE;

    private static final List<String> STANDARD_DIENSTE_SCHREIBUNG = List.of("master", "tempdb", "XE", "ORCL",
            "Postgres", "SYSTEM", "FREEPDB1", "orclpdb1");

    private ServerPositivGenerator() {
    }

    // ------------------------------------------------------------------ Hilfen

    private static Text bauen(String vorlage, Treffer c, Treffer d) {
        Bau bau = new Bau();
        int i = 0;
        while (true) {
            int pc = vorlage.indexOf("{C}", i);
            int pd = vorlage.indexOf("{D}", i);
            int p = pc < 0 ? pd : (pd < 0 ? pc : Math.min(pc, pd));
            if (p < 0) {
                bau.text(vorlage.substring(i));
                break;
            }
            bau.text(vorlage.substring(i, p));
            bau.fund(vorlage.startsWith("{C}", p) ? c : d);
            i = p + 3;
        }
        return new Text(bau.text(), bau.funde(), "", 0);
    }

    /**
     * Haelt Ziffernfolgen in Namen unter fuenf Stellen: Die fuenfte aufeinanderfolgende Ziffer wird zu {@code x}.
     * Sonst koennten Zufallsnamen Nummernerkenner des Bestands ausloesen (IK, LANR, BSNR), und die Erwartung gaelte
     * nach der Lueckenregel anders; der Pruefstand will diesen Fall nicht zufaellig, sondern gezielt.
     */
    private static String begrenzeZiffern(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        int lauf = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '0' && c <= '9') {
                lauf++;
                sb.append(lauf > 4 ? 'x' : c);
                if (lauf > 4) {
                    lauf = 0;
                }
            } else {
                lauf = 0;
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static boolean ohneBuchstabe(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) {
                return false;
            }
        }
        return true;
    }

    private static boolean nurZiffern(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) < '0' || s.charAt(i) > '9') {
                return false;
            }
        }
        return true;
    }

    /** Ein Label: 1 bis 20 Zeichen aus a-z, 0-9, -; Rand alphanumerisch. */
    private static String label(Random r, boolean ersteMitBuchstabe, boolean vorigesNurZiffern) {
        int laenge = 1 + r.nextInt(20);
        StringBuilder sb = new StringBuilder(laenge);
        for (int i = 0; i < laenge; i++) {
            boolean innen = i > 0 && i < laenge - 1;
            if (innen && r.nextInt(7) == 0) {
                sb.append('-');
            } else {
                sb.append(ALNUM.charAt(r.nextInt(ALNUM.length())));
            }
        }
        String s = begrenzeZiffern(sb.toString());
        if ((ersteMitBuchstabe && ohneBuchstabe(s)) || (vorigesNurZiffern && nurZiffern(s))) {
            s = BUCHSTABEN.charAt(r.nextInt(BUCHSTABEN.length())) + s.substring(1);
        }
        return s;
    }

    private static String grossgeschrieben(String wert) {
        StringBuilder sb = new StringBuilder(wert.length());
        boolean anfang = true;
        for (int i = 0; i < wert.length(); i++) {
            char c = wert.charAt(i);
            sb.append(anfang ? Character.toUpperCase(c) : c);
            anfang = c == '.';
        }
        return sb.toString();
    }

    private static String kette(Random r) {
        int labels = 3 + r.nextInt(4);
        List<String> teile = new ArrayList<>();
        boolean voriges = false;
        for (int i = 0; i < labels - 1; i++) {
            String l = label(r, i == 0, voriges);
            voriges = nurZiffern(l);
            teile.add(l);
        }
        teile.add(SynthetischeServer.SUFFIXE.get(r.nextInt(SynthetischeServer.SUFFIXE.size())));
        String kette = String.join(".", teile);
        switch (r.nextInt(10)) {
            case 0:
            case 1:
                return kette.toUpperCase(Locale.ROOT);
            case 2:
                return grossgeschrieben(kette);
            default:
                return kette;
        }
    }

    // ------------------------------------------------------------------ Lauf 1: FQDN

    private static final List<String> FQDN_RAHMEN = List.of(
            "Dienst l" + AE + "uft auf {C} seit gestern.", "{C}", "{C}.", "Server {C}, Port 1521", "({C})",
            "\"{C}\" ist nicht erreichbar.", "Host: {C}", "Verbindung zu {C}:1521 fehlgeschlagen.",
            "Freigabe auf {C}/share gepr" + UE + "ft.", "Siehe {C};", "[{C}]", "'{C}'",
            "Neustart von {C}. Danach Test.", "{C} und {D}", "\t{C}\t", "{C}\nzweite Zeile {D}",
            "Von {C} nach {D}: ok", "| {C} | {D} |");

    /** Der FQDN-Lauf (100 000 Texte, {@link #SEED_FQDN}). */
    static Lauf fqdn() {
        return fqdn(SEED_FQDN, ANZAHL);
    }

    /** Der FQDN-Lauf mit {@code anzahl} Texten; {@code jeArt[0]} zaehlt alle, {@code jeArt[1]} die mit zwei Ketten. */
    static Lauf fqdn(long seed, int anzahl) {
        Random r = new Random(seed);
        List<Text> texte = new ArrayList<>(anzahl);
        int[] jeArt = new int[2];
        for (int i = 0; i < anzahl; i++) {
            String c = kette(r);
            String d = kette(r);
            String rahmen = FQDN_RAHMEN.get(r.nextInt(FQDN_RAHMEN.size()));
            Text t = bauen(rahmen, host(c), host(d));
            texte.add(new Text(t.text(), t.funde(), c, 0));
            jeArt[0]++;
            if (rahmen.contains("{D}")) {
                jeArt[1]++;
            }
        }
        return new Lauf(texte, jeArt);
    }

    // ------------------------------------------------------------------ Lauf 2: Oracle und ODBC

    private static final String AT = SynthetischeServer.AT;
    private static final String P3 = SynthetischeServer.P3;

    /** Anker der Oracle-Form, {@code true}: mit Benutzer (dann nur Hosts ohne Punkt, sonst EMAIL im Bestand). */
    private static final List<String> JDBC_ANKER = List.of("jdbc:oracle:thin:" + AT, "jdbc:oracle:thin:" + AT + "//",
            "JDBC:ORACLE:THIN:" + AT, "jdbc:oracle:oci:" + AT, "Jdbc:Oracle:Oci:" + AT + "//");
    private static final List<String> BENUTZER_ANKER = List.of("jdbc:oracle:thin:scott/" + P3 + AT,
            "sqlplus scott/" + P3 + AT, "sqlplus -S scott/" + P3 + AT, "sqlplus -S -L scott/" + P3 + AT,
            "CONNECT scott/" + P3 + AT, "expdp scott/" + P3 + AT, "sqlldr scott/" + P3 + AT,
            "impdp scott/" + P3 + AT, "conn scott/" + P3 + AT, "sqlplus scott" + AT);

    /** Rahmen {vor, nach, mitte}: {@code mitte != null} heisst zwei Ziele. */
    private static final List<String[]> ORACLE_RAHMEN = List.of(new String[] {"", "", null},
            new String[] {"Verbindung: ", "", null}, new String[] {"url=\"", "\"", null},
            new String[] {"(", ")", null}, new String[] {"Ziel ", " ist erreichbar.", null},
            new String[] {"", ", Schema X", null}, new String[] {"", ". Danach Neustart.", null},
            new String[] {"Quelle ", ".", " und Ziel "}, new String[] {"", "", "\n"});

    private static final List<String[]> ODBC_RAHMEN = List.of(new String[] {"", "", ""},
            new String[] {"Verbindung: ", "", ""}, new String[] {"Connection string: ", "", ""},
            new String[] {"cs: \"", "\"", ";"}, new String[] {"Zeile 1\n", "", ""},
            new String[] {"", "\nZeile 2", ""});

    private static final List<String> FUELL_PAARE = List.of("Uid=u", "User Id=u", "Encrypt=yes",
            "Trusted_Connection=yes", "Application Name=x", "Connection Timeout=30", "Driver={SQL Server}",
            "Integrated Security=SSPI");

    private static String hostName(Random r, boolean mitPunkten) {
        int labels = mitPunkten ? 2 + r.nextInt(3) : 1;
        StringBuilder sb = new StringBuilder();
        for (int l = 0; l < labels; l++) {
            if (l > 0) {
                sb.append('.');
            }
            // mindestens vier Zeichen: kurze Namen wie pw oder pwd waeren vor einem Doppelpunkt Kontextwoerter
            int laenge = 4 + r.nextInt(7);
            sb.append(BUCHSTABEN.charAt(r.nextInt(BUCHSTABEN.length())));
            for (int i = 1; i < laenge; i++) {
                boolean innen = i < laenge - 1;
                if (innen && r.nextInt(8) == 0) {
                    sb.append(r.nextBoolean() ? '-' : '_');
                } else {
                    sb.append(ALNUM.charAt(r.nextInt(ALNUM.length())));
                }
            }
        }
        String name = begrenzeZiffern(sb.toString());
        return name.equals("localhost") || hatSuffixLabel(name) ? name + "x" : name;
    }

    /** {@code true}, wenn ein durch Punkt getrenntes Teilstueck eines der fuenf internen Suffixe ist. */
    private static boolean hatSuffixLabel(String name) {
        for (String teil : name.toLowerCase(Locale.ROOT).split("\\.", -1)) {
            if (SynthetischeServer.SUFFIXE.contains(teil)) {
                return true;
            }
        }
        return false;
    }

    /** Ein Dienstname: erstes Zeichen Buchstabe, Rest aus a-zA-Z0-9_-, optional . $ # innen; kein Standardname. */
    private static String dienstName(Random r, boolean sonderzeichen) {
        String alle = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789_-";
        String sonder = ".$#";
        String s;
        do {
            int laenge = 1 + r.nextInt(14);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < laenge; i++) {
                if (i == 0) {
                    sb.append(alle.charAt(r.nextInt(52)));
                } else if (sonderzeichen && i < laenge - 1 && r.nextInt(8) == 0) {
                    sb.append(sonder.charAt(r.nextInt(sonder.length())));
                } else if (i == laenge - 1) {
                    sb.append(alle.charAt(r.nextInt(62)));
                } else {
                    sb.append(alle.charAt(r.nextInt(alle.length())));
                }
            }
            s = begrenzeZiffern(sb.toString());
        } while (STANDARD_DIENSTE.contains(s.toLowerCase(Locale.ROOT)) || hatSuffixLabel(s));
        return s;
    }

    private static void oracleZiel(Random r, Bau bau) {
        boolean benutzer = r.nextInt(2) == 0;
        String anker = benutzer ? BENUTZER_ANKER.get(r.nextInt(BENUTZER_ANKER.size()))
                : JDBC_ANKER.get(r.nextInt(JDBC_ANKER.size()));
        boolean localhost = r.nextInt(30) == 0;
        String host = localhost ? (r.nextBoolean() ? "localhost" : "LocalHost")
                : hostName(r, !benutzer && r.nextBoolean());
        String port = String.valueOf(1 + r.nextInt(65535));
        int form = r.nextInt(10) < 2 ? 0 : (r.nextInt(10) < 6 ? 1 : 2);
        boolean standard = r.nextInt(25) == 0;
        String dienst = standard ? STANDARD_DIENSTE_SCHREIBUNG.get(r.nextInt(STANDARD_DIENSTE_SCHREIBUNG.size()))
                : dienstName(r, true);
        if (localhost && form == 0) {
            form = 1;
        }
        if (localhost && standard) {
            dienst = dienstName(r, true);
            standard = false;
        }
        bau.text(anker);
        if (localhost) {
            bau.text(host);
        } else {
            bau.fund(jh(host));
        }
        bau.text(":" + port);
        if (form == 0) {
            return;
        }
        bau.text(form == 1 ? "/" : ":");
        if (standard) {
            bau.text(dienst);
        } else {
            bau.fund(jd(dienst));
        }
    }

    private static Text oracle(Random r) {
        String[] rahmen = ORACLE_RAHMEN.get(r.nextInt(ORACLE_RAHMEN.size()));
        Bau bau = new Bau().text(rahmen[0]);
        oracleZiel(r, bau);
        if (rahmen[2] != null) {
            bau.text(rahmen[2]);
            oracleZiel(r, bau);
        }
        bau.text(rahmen[1]);
        return new Text(bau.text(), bau.funde(), "", 0);
    }

    private static String schluessel(Random r, String name) {
        switch (r.nextInt(4)) {
            case 0:
                return name.toUpperCase(Locale.ROOT);
            case 1:
                return name.toLowerCase(Locale.ROOT);
            default:
                return name;
        }
    }

    /** Die Zufallsentscheidungen fuer eine ODBC-Zeichenfolge (Abgleich: {@link #abgleichen}). */
    private static final class OdbcPlan {
        String[] rahmen;
        boolean mitHost;
        boolean mitDienst;
        boolean hostAus;
        boolean dienstAus;
        String hostKey;
        String dienstKey;
        String hostName;
        String praefix;
        String anhang = "";
        String dienst;
        String hostAusWert;
        boolean leerzeichen;
        int fueller;
        boolean abschluss;
        List<String> paarOrdnung;
    }

    /** Zieht alle Zufallswerte einer ODBC-Zeichenfolge (feste Reihenfolge der Aufrufe). */
    private static OdbcPlan odbcPlanen(Random r) {
        OdbcPlan p = new OdbcPlan();
        p.rahmen = ODBC_RAHMEN.get(r.nextInt(ODBC_RAHMEN.size()));
        p.mitHost = r.nextInt(10) < 7;
        p.mitDienst = r.nextInt(10) < 7;
        p.hostAus = r.nextInt(25) == 0;
        p.dienstAus = r.nextInt(25) == 0;
        p.hostKey = schluessel(r, List.of("Server", "Data Source", "Host").get(r.nextInt(3)));
        p.dienstKey = schluessel(r, List.of("Database", "Initial Catalog").get(r.nextInt(2)));
        p.hostName = hostName(r, r.nextBoolean());
        p.praefix = r.nextInt(7) == 0 ? List.of("tcp:", "np:", "lpc:").get(r.nextInt(3)) : "";
        if (r.nextInt(10) < 3) {
            switch (r.nextInt(3)) {
                case 0:
                    p.anhang = "," + (1 + r.nextInt(65535));
                    break;
                case 1:
                    p.anhang = ":" + (1 + r.nextInt(65535));
                    break;
                default:
                    p.anhang = "\\" + dienstName(r, false).toUpperCase(Locale.ROOT);
                    break;
            }
        }
        p.dienst = p.dienstAus
                ? STANDARD_DIENSTE_SCHREIBUNG.get(r.nextInt(STANDARD_DIENSTE_SCHREIBUNG.size()))
                : dienstName(r, false);
        p.hostAusWert = List.of("localhost", "(local)", ".", "LOCALHOST", "(LOCAL)").get(r.nextInt(5));
        p.leerzeichen = r.nextInt(7) == 0;
        p.fueller = r.nextInt(3);
        p.abschluss = r.nextBoolean() || !p.rahmen[2].isEmpty();
        p.paarOrdnung = new ArrayList<>(List.of("h", "d", "f1", "f2"));
        Collections.shuffle(p.paarOrdnung, r);
        return p;
    }

    /** Stellt sicher: mindestens ein Fund und mindestens zwei Paare in der Zeile (D-7). */
    private static void abgleichen(Random r, OdbcPlan p) {
        if (!p.mitHost && !p.mitDienst) {
            p.mitHost = true;
        }
        if (p.mitHost && p.hostAus && (!p.mitDienst || p.dienstAus)) {
            p.mitDienst = true;
            if (p.dienstAus) {
                p.dienst = dienstName(r, false);
            }
            p.dienstAus = false;
        }
        if (p.mitDienst && p.dienstAus && (!p.mitHost || p.hostAus)) {
            p.mitHost = true;
            p.hostAus = false;
        }
        if (!p.mitHost || !p.mitDienst) {
            p.fueller = Math.max(p.fueller, 1);
        }
    }

    private static void odbcHostPaar(OdbcPlan p, Bau bau) {
        bau.text(p.hostKey + (p.leerzeichen ? " = " : "="));
        if (p.hostAus) {
            bau.text(p.hostAusWert);
        } else {
            bau.text(p.praefix).fund(oh(p.hostName)).text(p.anhang);
        }
    }

    private static void odbcDienstPaar(OdbcPlan p, Bau bau) {
        bau.text(p.dienstKey + (p.leerzeichen ? " = " : "="));
        if (p.dienstAus) {
            bau.text(p.dienst);
        } else {
            bau.fund(od(p.dienst));
        }
    }

    private static Text odbc(Random r) {
        OdbcPlan p = odbcPlanen(r);
        abgleichen(r, p);
        Bau bau = new Bau().text(p.rahmen[0]);
        boolean erstes = true;
        int fuellerIndex = 0;
        for (String art : p.paarOrdnung) {
            boolean paar = art.equals("h") ? p.mitHost : (art.equals("d") ? p.mitDienst : fuellerIndex < p.fueller);
            if (!paar) {
                continue;
            }
            if (!erstes) {
                bau.text(";");
            }
            erstes = false;
            if (art.equals("h")) {
                odbcHostPaar(p, bau);
            } else if (art.equals("d")) {
                odbcDienstPaar(p, bau);
            } else {
                bau.text(FUELL_PAARE.get(r.nextInt(FUELL_PAARE.size())));
                fuellerIndex++;
            }
        }
        if (p.abschluss) {
            bau.text(";");
        }
        bau.text(p.rahmen[1]);
        return new Text(bau.text(), bau.funde(), "", 1);
    }

    /** Der Oracle-und-ODBC-Lauf (100 000 Texte, {@link #SEED_VERBINDUNG}); {@code jeArt}: Oracle, ODBC. */
    static Lauf oracleOdbc() {
        return oracleOdbc(SEED_VERBINDUNG, ANZAHL);
    }

    /** Der Oracle-und-ODBC-Lauf mit {@code anzahl} Texten. */
    static Lauf oracleOdbc(long seed, int anzahl) {
        Random r = new Random(seed);
        List<Text> texte = new ArrayList<>(anzahl);
        int[] jeArt = new int[2];
        for (int i = 0; i < anzahl; i++) {
            Text t = r.nextBoolean() ? oracle(r) : odbc(r);
            texte.add(t);
            jeArt[t.art()]++;
        }
        return new Lauf(texte, jeArt);
    }

    // ------------------------------------------------------------------ Lauf 3: IPv6

    private static final List<String> IPV6_RAHMEN = List.of("{C}", "Adresse {C} ist belegt.", "Gateway {C}.",
            "[{C}]:8443", "{C}/64", "{C}%eth0", "{C}, {D}", "({C})", "\"{C}\"", "Gateway {C}; weiter",
            "ping {C}\nping {D}", "\t{C}\t", "Netz {C}/32 und {D}/48");

    private static String gruppe(Random r) {
        int laenge = 1 + r.nextInt(4);
        StringBuilder sb = new StringBuilder(laenge);
        for (int i = 0; i < laenge; i++) {
            sb.append(HEX.charAt(r.nextInt(HEX.length())));
        }
        return sb.toString();
    }

    private static List<String> praefix(Random r) {
        if (r.nextBoolean()) {
            return List.of("2001", r.nextInt(4) == 0 ? "0db8" : "db8");
        }
        return List.of("fe80");
    }

    private static String grossOderKlein(Random r, String s) {
        return r.nextInt(10) < 3 ? s.toUpperCase(Locale.ROOT) : s;
    }

    /** Eine gueltige Adresse nach D-9 aus {@code 2001:db8::/32} oder mit Praefix {@code fe80}. */
    private static String adresse(Random r) {
        List<String> gruppen = new ArrayList<>(praefix(r));
        int praefixGruppen = gruppen.size();
        boolean voll = r.nextInt(3) == 0;
        String s;
        if (voll) {
            while (gruppen.size() < 8) {
                gruppen.add(gruppe(r));
            }
            s = String.join(":", gruppen);
        } else {
            int g = 2 + r.nextInt(6);
            while (gruppen.size() < g) {
                gruppen.add(gruppe(r));
            }
            int von = praefixGruppen;
            int luecke = von + r.nextInt(g - von + 1);
            s = String.join(":", gruppen.subList(0, luecke)) + "::" + String.join(":", gruppen.subList(luecke, g));
        }
        return grossOderKlein(r, s);
    }

    /** Der IPv6-Lauf (100 000 Texte, {@link #SEED_IPV6}); {@code jeArt}: volle Form, verkuerzte Form (Adressen). */
    static Lauf ipv6() {
        return ipv6(SEED_IPV6, ANZAHL);
    }

    /** Der IPv6-Lauf mit {@code anzahl} Texten. */
    static Lauf ipv6(long seed, int anzahl) {
        Random r = new Random(seed);
        List<Text> texte = new ArrayList<>(anzahl);
        int[] jeArt = new int[2];
        for (int i = 0; i < anzahl; i++) {
            String c = adresse(r);
            String d = adresse(r);
            String rahmen = IPV6_RAHMEN.get(r.nextInt(IPV6_RAHMEN.size()));
            Text t = bauen(rahmen, ip(c), ip(d));
            texte.add(new Text(t.text(), t.funde(), c, 0));
            for (Erwartung e : t.funde()) {
                jeArt[e.konfidenz() == 0.90 ? 0 : 1]++;
            }
        }
        return new Lauf(texte, jeArt);
    }

    // ------------------------------------------------------------------ Lauf 4: verletzend

    private static final List<String> VERLETZEND_RAHMEN = List.of("{C}", "Adresse {C} ist belegt.", "Gateway {C}.",
            "[{C}]:8443", "{C}/64", "{C}%eth0", "({C})", "\"{C}\"", "Gateway {C}; weiter", "\t{C}\t");

    private static String zufallsGruppen(Random r, List<String> praefix, int anzahl) {
        List<String> gruppen = new ArrayList<>(praefix);
        while (gruppen.size() < anzahl) {
            gruppen.add(gruppe(r));
        }
        return String.join(":", gruppen);
    }

    private static String fuenfer(Random r) {
        StringBuilder sb = new StringBuilder(5);
        for (int i = 0; i < 5; i++) {
            sb.append(HEX.charAt(r.nextInt(HEX.length())));
        }
        return sb.toString();
    }

    private static String verletzung(Random r, int art, String[] umgebung) {
        List<String> praefix = praefix(r);
        switch (art) {
            case SIEBEN_GRUPPEN:
                return zufallsGruppen(r, praefix, 7);
            case NEUN_GRUPPEN:
                return zufallsGruppen(r, praefix, 9);
            case ZWEI_DOPPELPUNKTE: {
                int g = 3 + r.nextInt(4);
                List<String> gruppen = new ArrayList<>(praefix);
                while (gruppen.size() < g) {
                    gruppen.add(gruppe(r));
                }
                int min = praefix.size();
                int a = min + r.nextInt(g - min + 1);
                int b;
                do {
                    b = min + r.nextInt(g - min + 1);
                } while (b == a);
                StringBuilder sb = new StringBuilder();
                for (int k = 1; k <= g; k++) {
                    sb.append(gruppen.get(k - 1));
                    if (k == a || k == b) {
                        sb.append("::");
                    } else if (k < g) {
                        sb.append(':');
                    }
                }
                return sb.toString();
            }
            case FUENFERGRUPPE:
                if (r.nextBoolean()) {
                    List<String> gruppen = new ArrayList<>(praefix);
                    while (gruppen.size() < 8) {
                        gruppen.add(gruppe(r));
                    }
                    gruppen.set(praefix.size() + r.nextInt(8 - praefix.size()), fuenfer(r));
                    return String.join(":", gruppen);
                }
                return String.join(":", praefix) + ":" + fuenfer(r) + "::" + gruppe(r);
            default: {
                String adresse = adresse(r);
                String vor = List.of("x", "_", "-", "g").get(r.nextInt(4));
                String nach = List.of("x", "_", "-", "z").get(r.nextInt(4));
                if (r.nextBoolean()) {
                    umgebung[0] = vor;
                } else {
                    umgebung[1] = nach;
                }
                return adresse;
            }
        }
    }

    /** Der Lauf mit den Verletzungen (100 000 Texte, {@link #SEED_VERLETZEND}); {@code jeArt} nach den Arten. */
    static Lauf verletzend() {
        return verletzend(SEED_VERLETZEND, ANZAHL);
    }

    /** Der Lauf mit {@code anzahl} Texten; {@link Text#kern()} ist die Folge, {@link Text#art()} die Verletzung. */
    static Lauf verletzend(long seed, int anzahl) {
        Random r = new Random(seed);
        List<Text> texte = new ArrayList<>(anzahl);
        int[] jeArt = new int[5];
        for (int i = 0; i < anzahl; i++) {
            int art = r.nextInt(5);
            String[] umgebung = {"", ""};
            String kern = verletzung(r, art, umgebung);
            String rahmen = VERLETZEND_RAHMEN.get(r.nextInt(VERLETZEND_RAHMEN.size()));
            texte.add(new Text(rahmen.replace("{C}", umgebung[0] + kern + umgebung[1]), List.of(), kern, art));
            jeArt[art]++;
        }
        return new Lauf(texte, jeArt);
    }
}
