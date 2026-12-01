package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.profil.ProfilLeser;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.ProfilScanner;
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

    private static ProfilScanner scannerA() {
        return new ProfilScanner(TextScanner.standard(), ProfilLeser.lesen(ProfilPruefstand.bytes("profil-a.txt"),
                "ab".repeat(32)).erkenner());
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
        assertEquals(List.of(), ProfilStandSiegelTest.abweichungen(List.of(ProfilStandSiegelTest.REFERENZ_TICKET),
                TextScanner.standard()::scan));
        List<Finding> funde = TextScanner.standard().scan(ticket());
        assertEquals(HEUTE, beschreibe(funde), "sieben Funde von heute");
        assertTrue(frei(261, 269, funde), "ArvisPro im Satz bleibt Klartext");
        assertTrue("ArvisPro".equals(ticket().substring(261, 269)), "Wortlaut an der Stelle des Satzes");
    }

    // ------------------------------------------------------------------ 2. Mit Profil A

    @Test
    void mitProfilA_siebenFundeFeldgleichPlusGenauEinProgrammFund() {
        String text = ticket();
        List<Finding> alt = TextScanner.standard().scan(text);
        List<Finding> neu = scannerA().scan(text);
        assertEquals(8, neu.size(), "acht Funde");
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
        return new ProfilScanner(TextScanner.standard(), ProfilLeser.lesen(ProfilPruefstand.profilB(),
                "ab".repeat(32)).erkenner());
    }

    /** Die elf Profil-Funde mit Typ, Bereich, Konfidenz und Quelle (gemessen, AK-58 Punkt 3). */
    private static final List<String> PROFIL_FUNDE_B = List.of("ROLLE[170,192)0.8:profil-muster",
            "GRUPPE[204,223)0.95:profil-praefix", "PROGRAMM[261,269)0.95:profil-wort",
            "KONTO[389,403)0.95:profil-praefix", "HOST[408,417)0.8:profil-praefix",
            "HOST[509,520)0.8:profil-praefix", "HOST[553,564)0.8:profil-praefix", "SCHEMA[598,607)0.8:profil-wort",
            "TABELLE[617,631)0.8:profil-muster", "KONTO[657,671)0.95:profil-praefix",
            "GRUPPE[761,784)0.95:profil-praefix");

    private static List<Finding> profilFunde(List<Finding> funde) {
        return funde.stream().filter(f -> f.source().startsWith("profil-")).toList();
    }

    @Test
    void mitProfilB_siebenFundeFeldgleichPlusGenauElfProfilFunde() {
        String text = ticket();
        List<Finding> alt = TextScanner.standard().scan(text);
        List<Finding> neu = scannerB().scan(text);
        assertEquals(18, neu.size(), "achtzehn Funde");
        for (Finding f : alt) {
            assertTrue(neu.contains(f), "Fund von heute feldgleich: " + beschreibe(f));
        }
        assertEquals(PROFIL_FUNDE_B, beschreibe(profilFunde(neu)), "genau die elf Profil-Funde");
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
        // Alle Woerter des Tickets einzeln: ausserhalb der elf Stellen und der eingebauten Funde bleibt jedes frei
        String[] frei = {"Thomas Kr" + (char) 0xFC + "ger", "0391 123-4567", "KVBSP\\tkrueger", "ABRPROD", "1521",
            "Ticket #48213", "Version 4.2", "CHG0012345", "Abrechnungsexport", "Dienst neu gestartet",
            "Berechtigungsfehler", "Benutzer", "Rolle", "AD-Gruppe", "Verbindung", "Doku", "Update"};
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
        assertEquals(host.get(1), host.get(2), "dbsrv-ora01: derselbe Platzhalter");
        assertFalse(host.get(0).equals(host.get(1)), "SRV-APP07 hat einen eigenen Platzhalter");
        List<String> gruppe = platzhalter(p.text(), "GRUPPE");
        assertEquals(2, gruppe.size(), "zwei Gruppen");
        assertFalse(gruppe.get(0).equals(gruppe.get(1)), "Lesen und Schreiben sind verschiedene Gruppen");
        // G-4: hinter dbsrv-ora01 steht der Rest .kvbsp.local unveraendert
        assertTrue(p.text().contains("]].kvbsp.local:1521/ABRPROD"), "Rest hinter dbsrv-ora01 (G-4)");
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
