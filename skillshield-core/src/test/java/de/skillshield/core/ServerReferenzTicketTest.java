package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.profil.ProfilLeser;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.NameStand;
import de.skillshield.core.recognizer.ProfilScanner;
import de.skillshield.core.recognizer.ServerStand;
import de.skillshield.core.recognizer.TelefonStand;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.TextScannerStandServer;
import de.skillshield.core.reidentify.Reidentifier;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Abnahme am Referenz-Ticket (Plan server-hosts-erkennung, Kapitel 7.4, T-5; Anforderung AK-51, AK-32, AK-42,
 * AK-43): Ohne Profil sind die sieben Funde von heute feldgleich und genau zwei neue dazugekommen (HOST und
 * DBDIENST der Verbindungszeile, Quellen {@code jdbc-host} und {@code jdbc-dienst}); mit Profil A kommt
 * {@code PROGRAMM} dazu; mit Profil B kommen zehn Profil-Funde dazu, der Profil-Fund {@code dbsrv-ora01} in der
 * Verbindungszeile entfaellt (Vorrang vor dem Profil). Die Platzhalternummern zaehlen ueber alle Typen (P-1, V-11).
 * Das Ticket ist erfunden; Meldungen nennen keinen Text.
 */
class ServerReferenzTicketTest {

    private static final List<String> SIEBEN_VON_HEUTE = List.of("EMAIL[77,106)0.95:email",
            "PFAD[291,334)0.95:pfad-unc", "IP[419,429)0.85:ipv4", "PFAD[443,475)0.95:pfad-laufwerk",
            "PFAD[480,504)0.9:pfad-unix", "PASSWORT[673,684)0.95:passwort-kontext", "URL[691,744)0.95:url");

    private static final List<String> NEUE_FUNDE = List.of("HOST[553,576)0.95:jdbc-host",
            "DBDIENST[582,589)0.95:jdbc-dienst");

    private static String ticket() {
        return SynthetischeServer.ticket();
    }

    private static String beschreibe(Finding f) {
        return f.type().name() + "[" + f.start() + "," + f.end() + ")" + f.confidence() + ":" + f.source();
    }

    private static List<String> beschreibe(List<Finding> funde) {
        List<String> liste = new ArrayList<>();
        funde.forEach(f -> liste.add(beschreibe(f)));
        return liste;
    }

    private static ProfilScanner scanner(byte[] profil) {
        // Umgestellt durch telefonnummern-erkennung T-4 (Regel 1, Plan 6.4): ohne den Telefon-Erkenner (Menge
        // Referenz-Ticket, 1 Fund: die Rufnummer, Quelle telefon-kontext); Zahlen und Erwartungen unveraendert.
        return new ProfilScanner(basis(), ProfilLeser.lesen(profil, "ab".repeat(32)).erkenner());
    }

    // Umgestellt durch personennamen-erkennung T-4 (Regel 1, Plan 6.4): ohne den Namen-Erkenner (Menge
    // Referenz-Ticket, 1 Fund: der Name hinter Melder:, Quelle name-rolle; er schiebt die Platzhalternummern und
    // zaehlt in vier Tests mit); Zahlen und Erwartungen unveraendert. Die Basis ist der Standard-Scanner ohne
    // Telefon- und ohne Namen-Erkenner.
    private static TextScanner basis() {
        return NameStand.ohneNamenErkenner(TelefonStand.standardOhneTelefon());
    }

    private static boolean frei(String text, String wort, List<Finding> funde) {
        int von = text.indexOf(wort);
        if (von < 0) {
            return false;
        }
        for (Finding f : funde) {
            if (f.start() < von + wort.length() && von < f.end()) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ 1. Ohne Profil

    @Test
    void ohneProfil_dieSiebenFundeVonHeuteFeldgleich_undGenauZweiNeue() {
        String text = ticket();
        List<Finding> alt = TextScannerStandServer.ALT.scan(text);
        List<Finding> neu = basis().scan(text); // Umgestellt durch T-4 (Regel 1) und personennamen T-4 (Regel 1)
        assertEquals(9, neu.size());
        // alt ist die Kopie des Scanners von vor dem Feature (ohne Passwort-Erkenner); das Passwort bleibt Fund
        for (Finding f : alt) {
            assertTrue(neu.contains(f), "Fund von alt feldgleich");
        }
        List<Finding> ohneServer = ServerStand.ohneServerFunde(neu);
        assertEquals(SIEBEN_VON_HEUTE, beschreibe(ohneServer), "die sieben Funde von heute");
        assertEquals(NEUE_FUNDE, beschreibe(ServerPruefstand.serverFunde(neu)), "genau die zwei neuen Funde");
        Finding host = ServerPruefstand.serverFunde(neu).get(0);
        Finding dienst = ServerPruefstand.serverFunde(neu).get(1);
        assertTrue(SynthetischeServer.FQDN.equals(host.originalValue()), "Wert des Hosts");
        assertTrue(SynthetischeServer.DIENST.equals(dienst.originalValue()), "Wert des Dienstes");
        assertTrue(text.substring(host.start(), host.end()).equals(host.originalValue()), "Teilstring Host");
        assertEquals("SICHER", host.level().name());
        assertEquals("SICHER", dienst.level().name());
    }

    @Test
    void ohneProfil_pseudonymisiert_verbindungszeileMitHost6UndDienst7_portUndSchemaBleiben() {
        String text = ticket();
        List<Finding> funde = basis().scan(text); // Umgestellt durch T-4 (Regel 1) und personennamen T-4 (Regel 1)
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        String ersetzt = p.text();
        // P-1: der Zaehler gilt ueber alle Typen; V-11 gemessen: HOST ist der sechste, DBDIENST der siebte Fund
        assertTrue(ersetzt.contains("Verbindung: jdbc:oracle:thin:@[[HOST_6]]:1521/[[DBDIENST_7]], Schema ABR_STAGE, "
                + "Tabelle T_EXPORT_QUEUE."), "Verbindungszeile");
        for (String platzhalter : List.of("[[EMAIL_1]]", "[[PFAD_2]]", "[[IP_3]]", "[[PFAD_4]]", "[[PFAD_5]]",
                "[[HOST_6]]", "[[DBDIENST_7]]", "[[PASSWORT_8]]", "[[URL_9]]")) {
            assertTrue(ersetzt.contains(platzhalter), "Platzhalter fehlt: " + platzhalter);
        }
        assertFalse(ersetzt.contains(SynthetischeServer.FQDN), "FQDN im Klartext");
        assertFalse(ersetzt.contains(SynthetischeServer.DIENST), "Dienstname im Klartext");
        assertFalse(ersetzt.contains(SynthetischeServer.P1), "Passwort im Klartext");
        assertTrue(ersetzt.contains("[[PASSWORT_8]]"), "Passwort-Platzhalter");
    }

    @Test
    void ohneProfil_serverInUncUndUrlGehenInIhrenBestandsfundenAuf_keinEigenerPlatzhalter() {
        String text = ticket();
        List<Finding> neu = TextScanner.standard().scan(text);
        for (String name : List.of("srv-fs02.kvbsp.local", "wiki.kvbsp.local")) {
            int von = text.indexOf(name);
            assertTrue(von >= 0, "Name im Ticket");
            List<Finding> deckend = neu.stream().filter(f -> f.start() <= von && von + name.length() <= f.end())
                    .toList();
            assertEquals(1, deckend.size());
            assertFalse(ServerStand.istServerFund(deckend.get(0)), "der Bestandsfund deckt den Namen");
        }
    }

    @Test
    void ohneProfil_dieNichtFundeStehenFrei_woerterAusAk51Punkt3() {
        String text = ticket();
        List<Finding> neu = TextScanner.standard().scan(text);
        String ae = String.valueOf((char) 0xE4);
        String oe = String.valueOf((char) 0xF6);
        String ue = String.valueOf((char) 0xFC);
        List<String> woerter = List.of("Ticket #48213", "Version 4.2", "CHG0012345", "Export", "Abrechnungsexport",
                "Dienst neu gestartet", "Berechtigungsfehler", "Benutzer", "Rolle", "AD-Gruppe", "Schema ABR_STAGE",
                "Tabelle T_EXPORT_QUEUE", "Verbindung", "Doku", "L" + oe + "sung", "Update",
                "Tempor" + ae + "res Passwort f" + ue + "r", "jdbc:oracle:thin:@", ":1521", "SRV-APP07",
                "auf dbsrv-ora01.", "svc_abr_export auf", "KVBSP\\tkrueger");
        // export.log und batch.log stehen im Ticket nur in den Pfaden (Laufwerks- und Unix-Pfad, Bestandsfunde)
        for (int i = 0; i < woerter.size(); i++) {
            assertTrue(frei(text, woerter.get(i), neu), "Wort " + i + " ist ein Fund");
        }
    }

    @Test
    void ohneProfil_rueckuebersetzungIstZeichengleich() {
        String text = ticket();
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, TextScanner.standard().scan(text));
        assertTrue(text.equals(new Reidentifier().restore(p.text(), p.mapping()).text()), "Roundtrip");
    }

    // ------------------------------------------------------------------ 2. Profil A

    @Test
    void profilA_zehnFunde_siebenUndZweiUndProgramm() {
        String text = ticket();
        List<Finding> funde = scanner(ProfilPruefstand.bytes("profil-a.txt")).scan(text);
        assertEquals(10, funde.size());
        List<String> beschrieben = beschreibe(funde);
        assertTrue(beschrieben.containsAll(SIEBEN_VON_HEUTE));
        assertTrue(beschrieben.containsAll(NEUE_FUNDE));
        assertTrue(beschrieben.contains("PROGRAMM[261,269)0.95:profil-wort"));
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        assertTrue(p.text().contains("jdbc:oracle:thin:@[[HOST_"), "Schema bleibt, Host ersetzt");
        assertTrue(text.equals(new Reidentifier().restore(p.text(), p.mapping()).text()), "Roundtrip");
    }

    // ------------------------------------------------------------------ 3. Profil B

    @Test
    void profilB_neunzehnFunde_diePositionDbsrvOra01InDerVerbindungszeileEntfaellt() {
        String text = ticket();
        List<Finding> funde = scanner(ProfilPruefstand.profilB()).scan(text);
        assertEquals(19, funde.size());
        List<String> beschrieben = beschreibe(funde);
        assertTrue(beschrieben.containsAll(SIEBEN_VON_HEUTE));
        assertTrue(beschrieben.containsAll(NEUE_FUNDE));
        assertFalse(beschrieben.contains("HOST[553,564)0.8:profil-praefix"), "entfallener Profil-Fund");
        assertEquals(10, funde.stream().filter(f -> f.source().startsWith("profil-")).count(), "zehn Profil-Funde");
    }

    @Test
    void profilB_kurznamenImSatzBehaltenProfilFunde_mitAnderemPlatzhalterAlsDerFqdn_g5() {
        String text = ticket();
        List<Finding> funde = scanner(ProfilPruefstand.profilB()).scan(text);
        assertEquals("HOST", funde.stream().filter(f -> f.start() == 408).findFirst().orElseThrow().type().name());
        assertEquals("profil-praefix", funde.stream().filter(f -> f.start() == 408).findFirst().orElseThrow()
                .source());
        assertEquals("profil-praefix", funde.stream().filter(f -> f.start() == 509).findFirst().orElseThrow()
                .source());
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        List<String> hosts = new ArrayList<>();
        for (int s = p.text().indexOf("[[HOST_"); s >= 0; s = p.text().indexOf("[[HOST_", s + 1)) {
            hosts.add(p.text().substring(s, p.text().indexOf("]]", s) + 2));
        }
        assertEquals(3, hosts.size());
        assertEquals(3, hosts.stream().distinct().count(), "drei verschiedene Platzhalter (G-5)");
        assertTrue(p.text().contains("jdbc:oracle:thin:@" + hosts.get(2) + ":1521/[[DBDIENST_"), "FQDN im Ziel");
        assertFalse(p.text().contains(".kvbsp.local:1521"), "kein Rest des FQDN");
        assertTrue(text.equals(new Reidentifier().restore(p.text(), p.mapping()).text()), "Roundtrip");
    }
}
