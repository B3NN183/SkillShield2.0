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
import de.skillshield.core.reidentify.Reidentifier;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Abnahme am Referenz-Ticket, Teil A und B (Plan profil-grundlage, Kapitel 7.5, T-4 und T-5; Anforderung AK-58 Punkt
 * 1 bis 3, AK-36, AK-38, AK-46, AK-47): Ohne Profil ist die Fundliste die versiegelte von heute; mit Profil A kommen
 * zu den sieben Funden von heute genau ein Fund {@code PROGRAMM} ueber {@code ArvisPro} im Satz hinzu, alle sieben
 * bleiben feldgleich. Der Platzhalter heisst im Ticket {@code [[PROGRAMM_2]]} (Praezisierung P-1: der Pseudonymizer
 * nummeriert ueber alle Typen fortlaufend, die E-Mail-Adresse steht vorher). Die Namen des Tickets sind erfunden;
 * Meldungen nennen nur Fall-IDs und Positionen. Teil B (Profil B, Abschnitt "3. Mit Profil B"): zu den sieben Funden
 * von heute kommen genau elf Profil-Funde mit Typ, Bereich, Stufe und Quelle; gleiche Zeichenfolgen haben denselben
 * Platzhalter.
 */
class ProfilReferenzTicketTest {

    private static String ticket() {
        return SynthetischeGeheimnisse.korpusText("referenz-ticket.txt");
    }

    // Umgestellt durch telefonnummern-erkennung T-4 (Regel 1, Plan 6.4): Die Profil-Scanner dieses Tests (A und B)
    // und die Vergleichslisten "alt" laufen mit dem Standard-Scanner ohne den Telefon-Erkenner. Mit ihm hat das
    // Ticket (Menge Referenz-Ticket) einen Fund mehr: die Rufnummer, Quelle telefon-kontext; er schiebt die
    // Platzhalternummern und zaehlt in sechs Tests mit. Erwartungen, Zahlen und Siegel bleiben unveraendert; die
    // Abnahme mit dem Fund steht in TelefonReferenzTicketTest.
    // Umgestellt durch personennamen-erkennung T-4 (Regel 1, Plan 6.4): Menge Referenz-Ticket, 1 NAME-Fund
    // (NAME[62,75)0.85:name-rolle, der Name hinter Melder:). Der Test wird ohne Filter nachweislich rot (fuenf Tests);
    // die Basis ist deshalb der Standard-Scanner ohne Telefon- und ohne Namen-Erkenner (Stand vor beiden Features).
    // Erwartungen, Zahlen und Siegel bleiben unveraendert; die Abnahme mit dem Fund steht in NameReferenzTicketTest.
    private static TextScanner basis() {
        return NameStand.ohneNamenErkenner(TelefonStand.standardOhneTelefon());
    }

    private static ProfilScanner scannerA() {
        return new ProfilScanner(basis(),
                ProfilLeser.lesen(ProfilPruefstand.bytes("profil-a.txt"), "ab".repeat(32)).erkenner());
    }

    private static String beschreibe(Finding f) {
        return f.type().name() + "[" + f.start() + "," + f.end() + ")" + f.confidence() + ":" + f.source();
    }

    private static List<String> beschreibe(List<Finding> funde) {
        List<String> liste = new ArrayList<>();
        funde.forEach(f -> liste.add(beschreibe(f)));
        return liste;
    }

    private static boolean frei(int start, int ende, List<Finding> funde) {
        for (Finding f : funde) {
            if (f.start() < ende && start < f.end()) {
                return false;
            }
        }
        return true;
    }

    /** Die sieben Funde von heute (versiegelt in {@link ProfilStandSiegelTest}, beschrieben in T-1). */
    private static final List<String> HEUTE = List.of("EMAIL[77,106)0.95:email", "PFAD[291,334)0.95:pfad-unc",
            "IP[419,429)0.85:ipv4", "PFAD[443,475)0.95:pfad-laufwerk", "PFAD[480,504)0.9:pfad-unix",
            "PASSWORT[673,684)0.95:passwort-kontext", "URL[691,744)0.95:url");

    // ------------------------------------------------------------------ 1. Ohne Profil

    @Test
    void ohneProfil_fundlisteIstDieVersiegelte_arvisProImSatzBleibtKlartext() {
        // Umgestellt durch server-hosts-erkennung T-5: alt: Siegel und Fundliste von TextScanner.standard() (sieben
        // Funde von heute); neu: dieselbe Funktion ohne die Funde der sechs Quellen des Features (Plan 6.6), Siegel
        // und Erwartung HEUTE unveraendert. standard() liefert im Ticket jetzt neun Funde (dazu HOST und DBDIENST
        // der Verbindungszeile, Abnahme in ServerReferenzTicketTest).
        assertEquals(List.of(), ProfilStandSiegelTest.abweichungen(List.of(ProfilStandSiegelTest.REFERENZ_TICKET),
                ServerStand.ohneServerFunde(basis()::scan)));
        List<Finding> funde = ServerStand.ohneServerFunde(basis().scan(ticket()));
        assertEquals(HEUTE, beschreibe(funde), "sieben Funde von heute");
        assertTrue(frei(261, 269, funde), "ArvisPro im Satz bleibt Klartext");
        assertTrue("ArvisPro".equals(ticket().substring(261, 269)), "Wortlaut an der Stelle des Satzes");
    }

    // ------------------------------------------------------------------ 2. Mit Profil A

    @Test
    void mitProfilA_siebenFundeFeldgleichPlusGenauEinProgrammFund() {
        String text = ticket();
        List<Finding> alt = basis().scan(text);
        List<Finding> neu = scannerA().scan(text);
        // Umgestellt durch server-hosts-erkennung T-5: alt: acht Funde (sieben von heute und PROGRAMM); neu: zehn
        // Funde (dazu HOST und DBDIENST der Verbindungszeile aus standard()); alt = standard() enthaelt sie schon,
        // der einzige zusaetzliche Fund des Profils bleibt PROGRAMM.
        assertEquals(10, neu.size(), "zehn Funde");
        for (Finding f : alt) {
            assertTrue(neu.contains(f), "Fund von heute feldgleich: " + beschreibe(f));
        }
        List<Finding> zusaetzlich = new ArrayList<>(neu);
        zusaetzlich.removeAll(alt);
        assertEquals(List.of("PROGRAMM[261,269)0.95:profil-wort"), beschreibe(zusaetzlich), "genau ein neuer Fund");
        assertTrue("ArvisPro".equals(zusaetzlich.get(0).originalValue()), "Originalwert des neuen Fundes");
        assertEquals("SICHER", zusaetzlich.get(0).level().name());
        List<String> reihenfolge = beschreibe(neu);
        assertEquals("PROGRAMM[261,269)0.95:profil-wort", reihenfolge.get(1), "zwischen E-Mail und UNC-Pfad");
    }

    @Test
    void mitProfilA_laufwerkspfadBleibtPfadFund_keinProfilFundImPfad() {
        String text = ticket();
        List<Finding> neu = scannerA().scan(text);
        int von = text.indexOf("D:\\Apps\\ArvisPro\\logs\\export.log");
        assertEquals("PFAD[443,475)0.95:pfad-laufwerk", beschreibe(neu.stream().filter(f -> f.start() == von)
                .toList().get(0)), "AK-36 im Ticket");
        assertTrue(neu.stream().noneMatch(f -> f.source().startsWith("profil-") && f.start() > 270),
                "kein weiterer Profil-Fund");
    }

    @Test
    void mitProfilA_passwortFundUnveraendert_ak38() {
        List<Finding> neu = scannerA().scan(ticket());
        assertTrue(beschreibe(neu).contains("PASSWORT[673,684)0.95:passwort-kontext"), "PASSWORT-Fund wie ohne Profil");
        assertTrue("Sommer2026!".equals(ticket().substring(673, 684)), "Wortlaut des Passworts");
    }

    @Test
    void mitProfilA_pseudonymisierung_platzhalterProgramm2_strukturUnveraendert() {
        String text = ticket();
        List<Finding> neu = scannerA().scan(text);
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, neu);
        assertTrue(p.text().contains("von [[PROGRAMM_2]] kann"), "Platzhalter im Ticket (P-1)");
        assertFalse(p.text().contains("[[PROGRAMM_1]]"), "kein PROGRAMM_1 im Ticket");
        assertFalse(p.text().contains("ArvisPro"), "ArvisPro steht nirgends mehr im Klartext");
        assertTrue(p.text().contains("Seit dem Update auf Version 4.2 von "), "Satzanfang unveraendert");
        assertTrue(p.text().contains(" kann der Export nach "), "Satzfortsetzung unveraendert");
    }

    @Test
    void mitProfilA_listeMussStehenBleiben_istKlartextUndFrei() {
        String text = ticket();
        List<Finding> neu = scannerA().scan(text);
        String ae = "" + (char) 0xE4;
        String oe = "" + (char) 0xF6;
        String ue = "" + (char) 0xFC;
        List<String> woerter = List.of("Ticket #48213", "Version 4.2", "CHG0012345", "Export", "Abrechnungsexport",
                "Dienst neu gestartet", "Berechtigungsfehler", "Benutzer", "Rolle", "AD-Gruppe", "Schema", "Tabelle",
                "Verbindung", "Doku", "L" + oe + "sung", "Update", "Tempor" + ae + "res Passwort f" + ue + "r");
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, neu);
        for (int i = 0; i < woerter.size(); i++) {
            int von = text.indexOf(woerter.get(i));
            assertTrue(von >= 0, "Wort " + i + " fehlt im Ticket");
            assertTrue(frei(von, von + woerter.get(i).length(), neu), "Wort " + i + " ist ein Fund");
            assertTrue(p.text().contains(woerter.get(i)), "Wort " + i + " steht nicht im Ergebnis");
        }
    }

    @Test
    void mitProfilA_rueckuebersetzungIstZeichengleich_ak47() {
        String text = ticket();
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, scannerA().scan(text));
        assertTrue(text.equals(new Reidentifier().restore(p.text(), p.mapping()).text()), "Roundtrip");
    }

    @Test
    void profilScannerOhneKandidaten_liefertImTicketDieFundeVonHeute() {
        String text = ticket();
        ProfilScanner leer = new ProfilScanner(TextScanner.standard(), t -> List.of());
        assertEquals(TextScanner.standard().scan(text), leer.scan(text), "Scanner ohne Kandidaten");
    }

    // ------------------------------------------------------------------ 3. Mit Profil B (T-5, AK-58 Punkt 3)

    private static ProfilScanner scannerB() {
        return new ProfilScanner(basis(), ProfilLeser.lesen(ProfilPruefstand.profilB(),
                "ab".repeat(32)).erkenner());
    }

    /**
     * Die zehn Profil-Funde mit Typ, Bereich, Konfidenz und Quelle (gemessen, AK-58 Punkt 3). Umgestellt durch
     * server-hosts-erkennung T-5: alt: elf Profil-Funde, darunter {@code HOST[553,564)} ({@code dbsrv-ora01} in der
     * Verbindungszeichenfolge); neu: zehn, dieser Fund entfaellt, weil er ganz im Fund {@code HOST[553,576)} des
     * Oracle-Ziels (Quelle {@code jdbc-host}) liegt (Vorrang vor dem Profil, AK-32).
     */
    private static final List<String> PROFIL_FUNDE_B = List.of("ROLLE[170,192)0.8:profil-muster",
            "GRUPPE[204,223)0.95:profil-praefix", "PROGRAMM[261,269)0.95:profil-wort",
            "KONTO[389,403)0.95:profil-praefix", "HOST[408,417)0.8:profil-praefix",
            "HOST[509,520)0.8:profil-praefix", "SCHEMA[598,607)0.8:profil-wort",
            "TABELLE[617,631)0.8:profil-muster", "KONTO[657,671)0.95:profil-praefix",
            "GRUPPE[761,784)0.95:profil-praefix");

    private static List<Finding> profilFunde(List<Finding> funde) {
        return funde.stream().filter(f -> f.source().startsWith("profil-")).toList();
    }

    @Test
    void mitProfilB_standardFundeFeldgleichPlusGenauZehnProfilFunde() {
        String text = ticket();
        List<Finding> alt = basis().scan(text);
        List<Finding> neu = scannerB().scan(text);
        // Umgestellt durch server-hosts-erkennung T-5: alt: achtzehn Funde (sieben von heute und elf Profil-Funde);
        // neu: neunzehn Funde (neun aus standard(), darunter HOST und DBDIENST der Verbindungszeile, und zehn
        // Profil-Funde; der Profil-Fund dbsrv-ora01 in der Verbindungszeile entfaellt, AK-32, AK-51).
        assertEquals(19, neu.size(), "neunzehn Funde");
        assertEquals(9, alt.size(), "neun Funde aus standard()");
        for (Finding f : alt) {
            assertTrue(neu.contains(f), "Fund von standard() feldgleich: " + beschreibe(f));
        }
        assertEquals(PROFIL_FUNDE_B, beschreibe(profilFunde(neu)), "genau die zehn Profil-Funde");
        List<Finding> rest = new ArrayList<>(neu);
        rest.removeAll(profilFunde(neu));
        assertEquals(alt, rest, "ohne die Profil-Funde die Liste von heute");
    }

    @Test
    void mitProfilB_woerterInEingebautenFundenBleibenDort_keinWeiteresWortTrifft() {
        String text = ticket();
        List<Finding> neu = scannerB().scan(text);
        // ArvisPro im Laufwerkspfad und srv-fs02 im UNC-Pfad gehen in den eingebauten Funden auf (G-6)
        assertTrue(beschreibe(neu).contains("PFAD[443,475)0.95:pfad-laufwerk"), "Laufwerkspfad");
        assertTrue(beschreibe(neu).contains("PFAD[291,334)0.95:pfad-unc"), "UNC-Pfad");
        assertTrue(profilFunde(neu).stream().noneMatch(f -> f.start() >= 291 && f.end() <= 334),
                "kein Profil-Fund im UNC-Pfad");
        assertTrue(profilFunde(neu).stream().noneMatch(f -> f.start() >= 443 && f.end() <= 475),
                "kein Profil-Fund im Laufwerkspfad");
        // Alle Woerter des Tickets einzeln: ausserhalb der zehn Stellen und der eingebauten Funde bleibt jedes frei
        // Umgestellt durch server-hosts-erkennung T-5: alt: auch "ABRPROD" steht in dieser Liste (frei); neu: der
        // Dienstname ist jetzt ein Fund DBDIENST[582,589) mit der Quelle jdbc-dienst (AK-51) und steht unten.
        String[] frei = {"Thomas Kr" + (char) 0xFC + "ger", "0391 123-4567", "KVBSP\\tkrueger", "1521",
            "Ticket #48213", "Version 4.2", "CHG0012345", "Abrechnungsexport", "Dienst neu gestartet",
            "Berechtigungsfehler", "Benutzer", "Rolle", "AD-Gruppe", "Verbindung", "Doku", "Update"};
        assertTrue(beschreibe(neu).contains("DBDIENST[582,589)0.95:jdbc-dienst"), "ABRPROD ist der Dienst-Fund");
        assertTrue(beschreibe(neu).contains("HOST[553,576)0.95:jdbc-host"), "FQDN ist der Host-Fund");
        for (int i = 0; i < frei.length; i++) {
            int von = text.indexOf(frei[i]);
            assertTrue(von >= 0, "Wort " + i + " fehlt im Ticket");
            int bis = von + frei[i].length();
            assertTrue(frei(von, bis, neu), "Wort " + i + " ist ein Fund");
        }
    }

    private static List<String> platzhalter(String text, String typ) {
        List<String> liste = new ArrayList<>();
        String anfang = "[[" + typ + "_";
        for (int p = text.indexOf(anfang); p >= 0; p = text.indexOf(anfang, p + 1)) {
            liste.add(text.substring(p, text.indexOf("]]", p) + 2));
        }
        return liste;
    }

    @Test
    void mitProfilB_pseudonymisierung_gleicheZeichenfolgeGleicherPlatzhalter_grenzeG4() {
        String text = ticket();
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, scannerB().scan(text));
        List<String> konto = platzhalter(p.text(), "KONTO");
        assertEquals(2, konto.size(), "zwei Konto-Stellen");
        assertEquals(konto.get(0), konto.get(1), "svc_abr_export: derselbe Platzhalter");
        List<String> host = platzhalter(p.text(), "HOST");
        assertEquals(3, host.size(), "drei Host-Stellen");
        // Umgestellt durch server-hosts-erkennung T-5: alt: die dritte Host-Stelle ist der Profil-Fund dbsrv-ora01 in
        // der Verbindungszeile und hat denselben Platzhalter wie die zweite (gleiche Zeichenfolge); neu: die dritte
        // Stelle ist der Fund jdbc-host ueber den ganzen FQDN (Vorrang vor dem Profil); FQDN und Kurzname sind
        // verschiedene Zeichenfolgen und haben verschiedene Platzhalter (Grenze G-5).
        assertFalse(host.get(1).equals(host.get(2)), "dbsrv-ora01 und der FQDN: verschiedene Platzhalter (G-5)");
        assertFalse(host.get(0).equals(host.get(1)), "SRV-APP07 hat einen eigenen Platzhalter");
        assertFalse(host.get(0).equals(host.get(2)), "der FQDN hat einen eigenen Platzhalter");
        List<String> gruppe = platzhalter(p.text(), "GRUPPE");
        assertEquals(2, gruppe.size(), "zwei Gruppen");
        assertFalse(gruppe.get(0).equals(gruppe.get(1)), "Lesen und Schreiben sind verschiedene Gruppen");
        // Umgestellt durch server-hosts-erkennung T-5: alt (G-4): hinter dbsrv-ora01 steht der Rest .kvbsp.local
        // unveraendert; neu: der ganze FQDN und der Dienstname sind ersetzt, Schema und Port bleiben (AK-51).
        assertTrue(p.text().contains("jdbc:oracle:thin:@[[HOST_"), "Schema der Verbindung bleibt");
        assertTrue(p.text().contains("]]:1521/[[DBDIENST_"), "Port bleibt, Dienst ersetzt");
        assertFalse(p.text().contains(".kvbsp.local:1521/ABRPROD"), "kein Rest des FQDN und kein Dienstname");
        assertTrue(p.text().contains("Schema [[SCHEMA_"), "Kontextwort Schema bleibt");
        assertTrue(p.text().contains("Tabelle [[TABELLE_"), "Kontextwort Tabelle bleibt");
        assertFalse(p.text().contains("svc_abr_export"), "kein Klartext des Kontos");
    }

    @Test
    void mitProfilB_rueckuebersetzungIstZeichengleich() {
        String text = ticket();
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, scannerB().scan(text));
        assertTrue(text.equals(new Reidentifier().restore(p.text(), p.mapping()).text()), "Roundtrip");
    }

    @Test
    void mitProfilB_passwortFundUnveraendert() {
        assertTrue(beschreibe(scannerB().scan(ticket())).contains("PASSWORT[673,684)0.95:passwort-kontext"),
                "PASSWORT-Fund wie ohne Profil");
    }
}
