package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.recognizer.TextScannerStandServer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Fehlalarm-Pruefstand fuer die Erkennung von Servern, Hosts, Verbindungszielen und IPv6 (Plan
 * server-hosts-erkennung, Kapitel 7.3, T-2; Anforderung AK-37 bis AK-39). Er steht vor der Erkennerlogik und ist ab
 * Abnahme von T-2 eingefroren (Plan Kapitel 6.3): Ein Treffer aendert die Regel, nie den Korpus.
 *
 * <ul>
 * <li>Der Negativkorpus ({@code server/negativkorpus.txt}): mindestens 300 Saetze in neun Kategorien (a) bis (i) der
 * Anforderung (je mindestens 20 Saetze); er enthaelt alle Faelle aus AK-4 bis AK-9, AK-15, AK-16, AK-19, AK-20,
 * AK-25 und AK-37, die nach der Anforderung kein Fund sind. {@code standard()} liefert darauf 0 Funde dieses
 * Features (HOST, DBDIENST, Quelle {@code ipv6}).</li>
 * <li>Die Laufzeit-Grenzfaelle ({@link ServerPruefstand#grenzfaelle()}): Saetze mit Beispielpasswoertern und
 * Laengen aus AK-7, AK-14, AK-15, AK-20, AK-35, die nur zur Laufzeit entstehen.</li>
 * <li>Zusaetzlich eine unabhaengige Referenz der FQDN-Regel und der IPv6-Form ({@link ServerPruefstand} und
 * {@code ServerKorpusWaechterTest}): Sie findet im Korpus nichts; das prueft den Korpus gegen den Plan, ohne dass
 * ein Erkenner existiert.</li>
 * <li>Gegenproben: Kuenstliche Funktionen (alles ist Fund, falscher Typ, falsche Quelle, naive Regeln) belegen, dass
 * der Pruefstand wirklich anschlaegt; die naiven Regeln liefern auf dem Korpus Treffer (Istwerte).</li>
 * <li>{@code SIEGEL_*}: die ersten acht Hexziffern des SHA-256 ueber Korpus und Grenzfaelle; eine Aenderung faellt
 * auf.</li>
 * </ul>
 * Meldungen nennen nur Kategorie, Index und Zahlen, nie einen Satz.
 */
class ServerFehlalarmTest {

    // ------------------------------------------------------------------ Siegel und Istwerte (eingefroren)

    /** Siegel der Datei {@code negativkorpus.txt} (LF-normalisiert, UTF-8). */
    static final String SIEGEL_NEGATIVKORPUS = "732829ab";
    /** Siegel der Laufzeit-Grenzfaelle (SHA-256 ueber alle Saetze, getrennt durch das Zeichen 1). */
    static final String SIEGEL_GRENZFAELLE = "3d99fd00";

    /** Zahl der Saetze des Negativkorpus (Istwert). */
    static final int KORPUS_SAETZE_IST = 386;
    /** Zahl der Laufzeit-Grenzfaelle (Istwert). */
    static final int GRENZFAELLE_IST = 17;
    /** Saetze je Kategorie (Istwerte, in der Reihenfolge von {@link ServerPruefstand#NEGATIV_KATEGORIEN}). */
    static final List<Integer> KATEGORIE_SAETZE_IST = List.of(43, 44, 39, 40, 35, 47, 44, 46, 48);

    /** Funde von {@code ALT} (alle Typen) auf Korpus und Grenzfaellen (Istwerte, Stand vor dem Feature). */
    static final int ALT_FUNDE_KORPUS_IST = 7;
    static final int ALT_FUNDE_GRENZFAELLE_IST = 10;

    /** Treffer der naiven Gegenproben auf dem Korpus (Istwerte, Zahl der Saetze). */
    static final int GEGENPROBE_NAIV_HOST_IST = 192;
    static final int GEGENPROBE_NAIV_IPV6_IST = 35;
    static final int GEGENPROBE_NAIV_VERBINDUNG_IST = 34;

    private static final FindingType HOST = new FindingType("HOST");
    private static final FindingType DBDIENST = new FindingType("DBDIENST");

    // ------------------------------------------------------------------ Hilfen

    /** Ersetzt {ue}, {ae}, {oe} durch die Umlaute (kein rohes Nicht-ASCII im Quelltext). */
    private static String u(String s) {
        return s.replace("{ue}", String.valueOf((char) 0xFC)).replace("{ae}", String.valueOf((char) 0xE4))
                .replace("{oe}", String.valueOf((char) 0xF6));
    }

    private static List<String> alleNegativTexte() {
        List<String> alle = new ArrayList<>(ServerPruefstand.negativSaetze());
        alle.addAll(ServerPruefstand.grenzfaelle());
        return alle;
    }

    private static Function<String, List<Finding>> immer(FindingType typ, String quelle) {
        return text -> List.of(new Finding(typ, text, 0, text.length(), 0.9, quelle));
    }

    // ------------------------------------------------------------------ Aufbau des Negativkorpus

    @Test
    void korpus_aufbau_mindestzahlenUndKategorien() {
        Map<String, List<String>> korpus = ServerPruefstand.negativkorpus();
        List<String> alle = ServerPruefstand.negativSaetze();
        assertTrue(alle.size() >= 300, "weniger als 300 Saetze: " + alle.size());
        assertEquals(KORPUS_SAETZE_IST, alle.size(), "Istwert der Satzzahl");
        assertEquals(ServerPruefstand.NEGATIV_KATEGORIEN, List.copyOf(korpus.keySet()), "Kategorien in Reihenfolge");
        List<Integer> jeKategorie = new ArrayList<>();
        for (String kategorie : ServerPruefstand.NEGATIV_KATEGORIEN) {
            int n = korpus.get(kategorie).size();
            assertTrue(n >= 20, "weniger als 20 Saetze in " + kategorie + ": " + n);
            jeKategorie.add(n);
        }
        assertEquals(KATEGORIE_SAETZE_IST, jeKategorie, "Istwerte je Kategorie");
    }

    @Test
    void korpus_saetzeSindEinmalig_nichtLeer_ohneFuehrendenOderNachgestelltenLeerraum() {
        List<String> alle = ServerPruefstand.negativSaetze();
        Set<String> einmalig = new LinkedHashSet<>(alle);
        assertEquals(alle.size(), einmalig.size(), "doppelte Saetze im Korpus");
        for (int i = 0; i < alle.size(); i++) {
            String satz = alle.get(i);
            assertFalse(satz.isBlank(), "leerer Satz, Index " + i);
            assertEquals(satz.stripLeading().length(), satz.length(), "fuehrender Leerraum, Index " + i);
            assertEquals(satz.stripTrailing().length(), satz.length(), "nachgestellter Leerraum, Index " + i);
        }
    }

    // ------------------------------------------------------------------ Die Faelle der Anforderung

    private static final Map<String, List<String>> AK_FAELLE = new LinkedHashMap<>();

    /** Loopback-Adresse, zur Laufzeit zusammengesetzt (der Bestandswaechter fuer IPv4 laesst sie nicht zu). */
    private static final String LOOPBACK = ServerPruefstand.LOOPBACK;

    static {
        AK_FAELLE.put("AK-4", List.of("fileserver.local", "appsettings.local", "srv01.lan", "config.local"));
        AK_FAELLE.put("AK-38f", List.of("srv01.local", "fileserver.lan"));
        AK_FAELLE.put("AK-5", List.of("wiki.kvbsp.de", "www.example.com", "mail.kv-beispiel.example",
                "a.b.localhost", "a.b.locale", "a.b.internals", "a.b.local.json", "host.kvbsp.local.bak"));
        AK_FAELLE.put("AK-6", List.of(".config.dev.local", "x_a.b.local", "a-.b.local", "-a.b.local", "a..b.local",
                "a.b.local_x"));
        AK_FAELLE.put("AK-7", List.of("_ldap._tcp.kvbsp.local", "b{ue}ro.kvbsp.local"));
        AK_FAELLE.put("AK-8", List.of("4.2.local", "10.20.local", "1.2.3.local"));
        AK_FAELLE.put("AK-9", List.of("Server: SRV-APP07", "Host: dbsrv-ora01", "Server: Windows-10",
                "Host: SQL2019", "Rechner: l{ae}uft", "Server SRV-APP07"));
        AK_FAELLE.put("AK-15", List.of("jdbc:oracle:thin:@dbsrv-ora01", "jdbc:oracle:oci:@dbsrv-ora01",
                "sqlplus scott@ORCL", "sqlplus scott/" + SynthetischeServer.P3 + SynthetischeServer.AT + "ORCL"));
        AK_FAELLE.put("AK-16", List.of("jdbc:oracle:thin:@<host>:1521/<dienst>",
                "jdbc:oracle:thin:@${DB_HOST}:1521/${DB_SERVICE}", "jdbc:oracle:thin:@%DB_HOST%:1521/x",
                "jdbc:oracle:thin:@localhost:1521/XE", "jdbc:oracle:thin:@" + LOOPBACK + ":1521/ORCL",
                "jdbc:oracle:thin:@[[HOST_1]]:1521/[[DBDIENST_1]]"));
        AK_FAELLE.put("AK-19", List.of("Server=db01", "Server=db01;", "Setzen Sie Server=db01 in der "
                + "Verbindungszeichenfolge", "Database=Demo", "Server=db01;\nDatabase=Demo"));
        AK_FAELLE.put("AK-20", List.of("Server=localhost;Database=master;", "Server=.;Database=tempdb",
                "Server=<host>;Database=<db>", "Server=${DB_HOST};Database=${DB_NAME}",
                "Server=%DB_HOST%;Encrypt=yes", "Server=;Database=;", "Server=*;Encrypt=yes",
                "Server=meine Daten;Encrypt=yes", "Server=" + LOOPBACK + ";Encrypt=yes"));
        AK_FAELLE.put("AK-25", List.of("::1", "::", "1::", "a::b", "dead::beef", "Add::Bad", "std::string",
                "Namespace::Klasse", "Foo::bar()", "12:30:45", "3:1", "Port:8080", "ab:cd", "00:1A:2B:3C:4D:5E",
                "00-1A-2B-3C-4D-5E", "2001:db8:85a3:0:0:8a2e:370", "2001:db8:85a3:0:0:8a2e:370:7334:1",
                "20010:db8::1", "2001::db8::1", "2026-02-12T10:30:45", "x2001:db8::1", "2001:db8::1x",
                ":2001:db8::1"));
        AK_FAELLE.put("AK-37", List.of("export.log", "batch.log", "/var/log/arvis/batch.log", "Node.js", "Vue.js",
                "ASP.NET", "System.Net.Http", "java.util.List", "z.B.", "d.h.", "u.a.", "bzw.", "Version 4.2",
                "4.2.1", "v4.2.1-rc1", "12.02.2026", "2026-02-12", "Ticket #48213", "CHG0012345", "INC0004711",
                "UTF-8", "SHA-256", "COVID-19", "Windows-10", "TLS-1.2", "10:30", "12:30:45", "1521", "Port 1521"));
    }

    /**
     * Faelle der Anforderung, die dort selbst einen Fund haben und deshalb nicht im Negativkorpus stehen
     * (stehen im Positivkorpus): {@code Host: wiki.kvbsp.local} (AK-9), {@code @dbsrv-ora01:1521/orcl} mit Host-Fund
     * (AK-16), {@code Server=(local);Database=Demo} mit Dienst-Fund (AK-20).
     */
    private static final List<String> AUSGENOMMEN = List.of("Host: wiki.kvbsp.local",
            "jdbc:oracle:thin:@dbsrv-ora01:1521/orcl", "Server=(local);Database=Demo");

    @Test
    void korpus_enthaeltAlleFaelleDerAnforderung_dieKeinFundSind() {
        String alles = String.join(String.valueOf((char) 1), alleNegativTexte());
        int geprueft = 0;
        for (Map.Entry<String, List<String>> e : AK_FAELLE.entrySet()) {
            for (String fall : e.getValue()) {
                assertTrue(alles.contains(u(fall)), "Fall fehlt: " + e.getKey() + ", Index "
                        + e.getValue().indexOf(fall));
                geprueft++;
            }
        }
        assertEquals(107, geprueft, "Zahl der geprueften Faelle");
        assertEquals(3, AUSGENOMMEN.size());
        for (String ausnahme : AUSGENOMMEN) {
            assertFalse(alles.contains(ausnahme), "Ausgenommener Fall steht im Negativkorpus");
        }
    }

    // ------------------------------------------------------------------ Kein Fund: echter Scanner und ALT

    @Test
    void korpus_standard_keinFundDiesesFeatures() {
        assertEquals(List.of(), ServerPruefstand.treffer(ServerPruefstand.standard(),
                ServerPruefstand.negativSaetze()), "Treffer im Negativkorpus (Indizes)");
    }

    @Test
    void grenzfaelle_standard_keinFundDiesesFeatures() {
        assertEquals(GRENZFAELLE_IST, ServerPruefstand.grenzfaelle().size());
        assertEquals(List.of(), ServerPruefstand.treffer(ServerPruefstand.standard(),
                ServerPruefstand.grenzfaelle()), "Treffer in den Grenzfaellen (Indizes)");
    }

    @Test
    void alt_korpusUndGrenzfaelle_keinFundDiesesFeatures_istwerte() {
        Function<String, List<Finding>> alt = TextScannerStandServer.ALT::scan;
        assertEquals(List.of(), ServerPruefstand.treffer(alt, alleNegativTexte()));
        int korpus = 0;
        for (String satz : ServerPruefstand.negativSaetze()) {
            korpus += alt.apply(satz).size();
        }
        int grenzfaelle = 0;
        for (String satz : ServerPruefstand.grenzfaelle()) {
            grenzfaelle += alt.apply(satz).size();
        }
        assertEquals(ALT_FUNDE_KORPUS_IST, korpus, "Funde von ALT im Negativkorpus (alle Typen)");
        assertEquals(ALT_FUNDE_GRENZFAELLE_IST, grenzfaelle, "Funde von ALT in den Grenzfaellen (alle Typen)");
    }

    // ------------------------------------------------------------------ Referenz: der Korpus gegen den Plan

    @Test
    void referenz_fqdnUndIpv6_findenImNegativkorpusNichts() {
        List<String> alle = alleNegativTexte();
        for (int i = 0; i < alle.size(); i++) {
            assertEquals(0, ServerPruefstand.referenzFqdn(alle.get(i)).size(), "FQDN-Referenz trifft, Index " + i);
            assertEquals(0, ServerKorpusWaechterTest.ipv6Formen(alle.get(i)).size(),
                    "IPv6-Referenz trifft, Index " + i);
        }
    }

    @Test
    void referenz_findetEinenFqdnUndEineIpv6_wennSieVorkommen() {
        String text = "Dienst auf " + SynthetischeServer.FQDN + " und " + SynthetischeServer.IPV6_KURZ + ".";
        assertEquals(1, ServerPruefstand.referenzFqdn(text).size());
        ServerPruefstand.gleich(List.of(SynthetischeServer.IPV6_KURZ), ServerKorpusWaechterTest.ipv6Formen(text),
                "IPv6-Referenz");
        int[] bereich = ServerPruefstand.referenzFqdn(text).get(0);
        ServerPruefstand.gleich(SynthetischeServer.FQDN, text.substring(bereich[0], bereich[1]), "FQDN-Referenz");
    }

    // ------------------------------------------------------------------ Gegenproben

    @Test
    void gegenprobe_alleSindFund_trifftJedenSatz() {
        List<String> saetze = ServerPruefstand.negativSaetze();
        for (FindingType typ : List.of(HOST, DBDIENST)) {
            assertEquals(saetze.size(), ServerPruefstand.treffer(immer(typ, "fqdn"), saetze).size(), typ.name());
        }
        assertEquals(saetze.size(), ServerPruefstand.treffer(immer(FindingType.IP, "ipv6"), saetze).size());
    }

    @Test
    void gegenprobe_ohneFund_undFundOhneDieseMerkmale_trifftKeinenSatz() {
        List<String> saetze = ServerPruefstand.negativSaetze();
        assertEquals(0, ServerPruefstand.treffer(text -> List.of(), saetze).size());
        assertEquals(0, ServerPruefstand.treffer(immer(FindingType.IP, "ipv4"), saetze).size(),
                "ein IPv4-Fund ist kein Fund dieses Features");
        assertEquals(0, ServerPruefstand.treffer(immer(FindingType.URL, "url"), saetze).size());
    }

    @Test
    void gegenprobe_naiveRegeln_treffenDenKorpus_istwerte() {
        List<String> saetze = ServerPruefstand.negativSaetze();
        assertEquals(GEGENPROBE_NAIV_HOST_IST,
                ServerPruefstand.treffer(ServerPruefstand::naivHost, saetze).size(),
                "Saetze mit Treffer der naiven Hostregel");
        assertEquals(GEGENPROBE_NAIV_IPV6_IST,
                ServerPruefstand.treffer(ServerPruefstand::naivIpv6, saetze).size(),
                "Saetze mit Treffer der naiven IPv6-Regel");
        assertEquals(GEGENPROBE_NAIV_VERBINDUNG_IST,
                ServerPruefstand.treffer(ServerPruefstand::naivVerbindung, saetze).size(),
                "Saetze mit Treffer der naiven Verbindungsregel");
        assertTrue(GEGENPROBE_NAIV_HOST_IST >= 100, "die naive Hostregel muss den Korpus deutlich treffen");
        assertTrue(GEGENPROBE_NAIV_IPV6_IST >= 20, "die naive IPv6-Regel muss den Korpus deutlich treffen");
        assertTrue(GEGENPROBE_NAIV_VERBINDUNG_IST >= 20, "die naive Verbindungsregel muss den Korpus treffen");
    }

    @Test
    void gegenprobe_naiveRegeln_findenEchteFunde_alsoPruefenSieWirklich() {
        String text = "Dienst auf " + SynthetischeServer.FQDN + " mit " + SynthetischeServer.IPV6_KURZ
                + " und Server=db01;Database=Demo";
        assertEquals(1, ServerPruefstand.naivHost(text).size());
        assertEquals(1, ServerPruefstand.naivIpv6(text).size());
        assertEquals(2, ServerPruefstand.naivVerbindung(text).size());
    }

    // ------------------------------------------------------------------ Siegel

    @Test
    void siegel_negativkorpusUndGrenzfaelle() {
        assertEquals(SIEGEL_NEGATIVKORPUS, ServerPruefstand.siegel(ServerPruefstand.korpusText("negativkorpus.txt")),
                "Siegel des Negativkorpus");
        List<String> grenzfaelle = ServerPruefstand.grenzfaelle();
        assertEquals(SIEGEL_GRENZFAELLE, ServerPruefstand.siegelUeberTexte(grenzfaelle, grenzfaelle.size()),
                "Siegel der Grenzfaelle");
    }
}
