package de.skillshield.core.recognizer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.SynthetischeServer;
import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.recognizer.geheimnis.GeheimnisTypen;
import de.skillshield.core.recognizer.server.ServerTypen;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Die zwei weiteren Lueckenstufen des {@link TextScanner} (Plan server-hosts-erkennung, Kapitel 1.1, T-3), mit
 * kuenstlichen Erkennern, die genau die genannten Kandidaten liefern: Server-Kandidaten und IPv6-Kandidaten
 * veraendern keinen bestehenden Fund, werden an ihm zugeschnitten, und IPv6 steht vor Server (G-15). Alle Texte sind
 * erfunden; Meldungen nennen nie einen Text.
 */
class TextScannerServerStufenTest {

    private static final FindingType HOST = ServerTypen.HOST;
    private static final FindingType DBDIENST = ServerTypen.DBDIENST;
    private static final FindingType LANR = new FindingType("LANR");
    private static final String P3 = SynthetischeServer.P3;

    /** Ein Erkenner, der unabhaengig vom Text feste Kandidaten liefert. */
    private static Recognizer fest(Finding... funde) {
        List<Finding> liste = List.of(funde);
        return text -> liste;
    }

    /** Ein Fund ueber den Bereich vom Anfang von {@code von} bis zum Ende von {@code bis} (erste Vorkommen). */
    private static Finding fund(String text, FindingType typ, String von, String bis, double konfidenz,
            String quelle) {
        int start = text.indexOf(von);
        int ende = text.indexOf(bis, start) + bis.length();
        assertTrue(start >= 0 && ende > start, "Testtext passt nicht zum Fund");
        return new Finding(typ, text.substring(start, ende), start, ende, konfidenz, quelle);
    }

    private static Finding fund(String text, FindingType typ, String teil, double konfidenz, String quelle) {
        return fund(text, typ, teil, teil, konfidenz, quelle);
    }

    private static BitSet abdeckung(List<Finding> funde) {
        BitSet bits = new BitSet();
        for (Finding f : funde) {
            bits.set(f.start(), f.end());
        }
        return bits;
    }

    private static void pruefeUeberlappungsfrei(List<Finding> funde) {
        for (int i = 1; i < funde.size(); i++) {
            assertTrue(funde.get(i - 1).end() <= funde.get(i).start(), "ueberlappungsfrei, Index " + i);
        }
        for (Finding f : funde) {
            assertFalse(Finding.SOURCE_MERGED.equals(f.source()), "kein zusammengelegter Fund");
        }
    }

    // ------------------------------------------------------------------ Server-Stufe

    @Test
    void hostKandidatUeberPasswort_passwortBleibtFeldgleich_hostNurAusserhalb() {
        String text = "Der Rechner Passwort: " + P3 + " am Server";
        Finding pw = fund(text, GeheimnisTypen.PASSWORT, P3, 0.9, "passwort-kontext");
        Finding host = fund(text, HOST, "Rechner", "am Server", 0.9, "fqdn");
        List<Finding> ergebnis = new TextScanner(List.of(fest(pw), fest(host))).scan(text);
        assertTrue(ergebnis.contains(pw), "PASSWORT feldgleich");
        assertEquals(3, ergebnis.size());
        assertEquals(HOST, ergebnis.get(0).type());
        assertEquals(host.start(), ergebnis.get(0).start());
        assertEquals(pw.start(), ergebnis.get(0).end());
        assertEquals(HOST, ergebnis.get(2).type());
        assertEquals(pw.end(), ergebnis.get(2).start());
        assertEquals(host.end(), ergebnis.get(2).end());
        assertEquals("fqdn", ergebnis.get(0).source());
        assertEquals(0.9, ergebnis.get(2).confidence());
        pruefeUeberlappungsfrei(ergebnis);
        assertEquals(abdeckung(List.of(pw, host)), abdeckung(ergebnis), "Abdeckung");
    }

    @Test
    void hostKandidatGanzImBestandsfund_entfaelltBestandBleibtFeldgleich() {
        String text = "Seite http://wiki.kvbsp.local/x hier";
        Finding url = fund(text, FindingType.URL, "http://", "/x", 0.9, "url");
        Finding host = fund(text, HOST, "wiki.kvbsp.local", 0.9, "fqdn");
        List<Finding> ergebnis = new TextScanner(List.of(fest(url), fest(host))).scan(text);
        assertEquals(List.of(url), ergebnis);
    }

    @Test
    void serverKandidat_dbDienstTeilweiseUeberBestandsfund_nurDerTeilAusserhalbBleibt() {
        String text = "Ziel abc.def.example:1521/DIENST ok";
        Finding pfad = fund(text, FindingType.PFAD, "abc", "1521/", 0.95, "pfad-host");
        Finding dienst = fund(text, DBDIENST, "1521/DIENST", "DIENST", 0.95, "jdbc-dienst");
        List<Finding> ergebnis = new TextScanner(List.of(fest(pfad), fest(dienst))).scan(text);
        assertEquals(2, ergebnis.size());
        assertEquals(pfad, ergebnis.get(0));
        assertEquals(DBDIENST, ergebnis.get(1).type());
        assertEquals(pfad.end(), ergebnis.get(1).start());
        assertEquals(dienst.end(), ergebnis.get(1).end());
        assertTrue("DIENST".equals(ergebnis.get(1).originalValue()), "Originalwert des Reststuecks");
        assertEquals("jdbc-dienst", ergebnis.get(1).source());
        assertEquals(0.95, ergebnis.get(1).confidence());
    }

    @Test
    void einordnungFolgtDemTyp_nichtDerStelleInDerListe_undNichtDerReihenfolge() {
        String text = "Der Rechner Passwort: " + P3 + " am Server fe80::1 abc";
        Finding pw = fund(text, GeheimnisTypen.PASSWORT, P3, 0.9, "passwort-kontext");
        Finding host = fund(text, HOST, "Rechner", "am Server", 0.9, "fqdn");
        Finding ip = fund(text, FindingType.IP, "fe80::1", 0.85, "ipv6");
        List<Recognizer> basis = List.of(fest(pw), fest(host), fest(ip));
        List<Finding> erste = new TextScanner(basis).scan(text);
        List<Recognizer> umgekehrt = new ArrayList<>(basis);
        Collections.reverse(umgekehrt);
        assertEquals(erste, new TextScanner(umgekehrt).scan(text));
        assertEquals(erste, new TextScanner(List.of(fest(host), fest(ip), fest(pw))).scan(text));
        assertTrue(erste.contains(pw) && erste.contains(ip), "PASSWORT und IPv6 stehen im Ergebnis");
    }

    // ------------------------------------------------------------------ IPv6-Stufe

    @Test
    void ipv6KandidatInUrl_urlBleibtFeldgleich_ipv6Entfaellt() {
        String text = "Seite http://[2001:db8::1]/x hier";
        Finding url = fund(text, FindingType.URL, "http://", "/x", 0.9, "url");
        Finding ip = fund(text, FindingType.IP, "2001:db8::1", 0.85, "ipv6");
        List<Finding> ergebnis = new TextScanner(List.of(fest(url), fest(ip))).scan(text);
        assertEquals(List.of(url), ergebnis);
    }

    @Test
    void ipv6KandidatNebenIpv4_ipv4BleibtFeldgleich_nurDerRestBleibt() {
        String text = "Adresse 192.0.2.10:2001:db8::1 Ende";
        Finding v4 = fund(text, FindingType.IP, "192.0.2.10", 0.85, "ipv4");
        Finding v6 = fund(text, FindingType.IP, "10:2001:db8::1", 0.85, "ipv6");
        List<Finding> ergebnis = new TextScanner(List.of(fest(v4), fest(v6))).scan(text);
        assertEquals(2, ergebnis.size());
        assertEquals(v4, ergebnis.get(0));
        assertEquals(v4.end(), ergebnis.get(1).start());
        assertEquals(v6.end(), ergebnis.get(1).end());
        assertEquals("ipv6", ergebnis.get(1).source());
        pruefeUeberlappungsfrei(ergebnis);
    }

    @Test
    void ipv6KandidatNebenKvFund_kvFundBleibtFeldgleich() {
        String text = "Wert 12345 und fe80::1 ende";
        Finding kv = fund(text, LANR, "12345", 0.9, "lanr");
        Finding v6 = fund(text, FindingType.IP, "fe80::1", 0.85, "ipv6");
        List<Finding> ergebnis = new TextScanner(List.of(fest(kv), fest(v6))).scan(text);
        assertEquals(List.of(kv, v6), ergebnis);
    }

    @Test
    void ipv6KandidatUeberPasswort_passwortBleibtFeldgleich() {
        String text = "Passwort: " + P3 + " und mehr";
        Finding pw = fund(text, GeheimnisTypen.PASSWORT, P3, 0.9, "passwort-kontext");
        Finding v6 = new Finding(FindingType.IP, text.substring(pw.start(), pw.start() + 4), pw.start(),
                pw.start() + 4, 0.85, "ipv6");
        List<Finding> ergebnis = new TextScanner(List.of(fest(pw), fest(v6))).scan(text);
        assertEquals(List.of(pw), ergebnis);
    }

    @Test
    void ipv4FundMitAndererQuelle_geht_dieNormaleKonfliktaufloesung_nichtDieIpv6Stufe() {
        String text = "Adresse 192.0.2.10 Ende";
        Finding v4 = fund(text, FindingType.IP, "192.0.2.10", 0.85, "ipv4");
        assertFalse(ServerTypen.istIpv6Fund(v4));
        assertEquals(List.of(v4), new TextScanner(List.of(fest(v4))).scan(text));
    }

    // ------------------------------------------------------------------ G-15

    @Test
    void bekannteGrenze_g15_ipv6UndHostUeberlappen_ipv6BleibtHostNurAusserhalb() {
        String text = "Name fe80::a1.kvbsp.local ende";
        Finding v6 = fund(text, FindingType.IP, "fe80::a1", 0.85, "ipv6");
        Finding host = fund(text, HOST, "fe80::a1.kvbsp.local", 0.9, "fqdn");
        List<Finding> ergebnis = new TextScanner(List.of(fest(host), fest(v6))).scan(text);
        assertEquals(2, ergebnis.size());
        assertEquals(v6, ergebnis.get(0), "IPv6 bleibt feldgleich");
        assertEquals(HOST, ergebnis.get(1).type());
        assertEquals(v6.end(), ergebnis.get(1).start());
        assertEquals(host.end(), ergebnis.get(1).end());
        assertEquals("fqdn", ergebnis.get(1).source());
        assertEquals(0.9, ergebnis.get(1).confidence());
        pruefeUeberlappungsfrei(ergebnis);
        assertEquals(abdeckung(List.of(v6, host)), abdeckung(ergebnis), "Abdeckung");
    }

    @Test
    void bekannteGrenze_g15_hostGanzImIpv6Fund_entfaelltUndErgebnisIstOhneZusammenlegung() {
        String text = "Name 2001:db8::1 ende";
        Finding v6 = fund(text, FindingType.IP, "2001:db8::1", 0.85, "ipv6");
        Finding host = fund(text, HOST, "2001:db8::1", 0.9, "fqdn");
        List<Finding> ergebnis = new TextScanner(List.of(fest(v6), fest(host))).scan(text);
        assertEquals(List.of(v6), ergebnis);
    }

    // ------------------------------------------------------------------ ohne neue Kandidaten

    @Test
    void ohneIpv6UndServerKandidaten_dieselbeListeWieDerScanVorDemFeature() {
        String text = "Mail a" + SynthetischeServer.AT + "kv-beispiel.example und http://x.example/a und 192.0.2.10";
        List<Finding> alt = TextScannerStandServer.ALT.scan(text);
        List<Finding> neu = TextScanner.standard().scan(text);
        assertEquals(alt, neu);
        for (int i = 0; i < alt.size(); i++) {
            assertTrue(alt.get(i).equals(neu.get(i)), "feldgleich, Index " + i);
        }
        List<Recognizer> bestand = TextScanner.standard().recognizers().subList(0, 10);
        assertEquals(alt, new TextScanner(bestand).scan(text));
    }

    @Test
    void ohneAlleKandidaten_leereListeBleibtLeer() {
        assertEquals(List.of(), new TextScanner(List.of(fest())).scan("nichts"));
    }

    @Test
    void mehrereStufenZusammen_bestandGeheimnisIpv6Server_jedeAbdeckungBleibt() {
        String text = "x 192.0.2.10 Passwort: " + P3 + " fe80::1 srv.kvbsp.local y";
        Finding v4 = fund(text, FindingType.IP, "192.0.2.10", 0.85, "ipv4");
        Finding pw = fund(text, GeheimnisTypen.PASSWORT, P3, 0.9, "passwort-kontext");
        Finding v6 = fund(text, FindingType.IP, "fe80::1", 0.85, "ipv6");
        Finding host = fund(text, HOST, "srv.kvbsp.local", 0.9, "fqdn");
        List<Finding> ergebnis = new TextScanner(List.of(fest(host), fest(v6), fest(pw), fest(v4))).scan(text);
        assertEquals(List.of(v4, pw, v6, host), ergebnis);
    }
}
