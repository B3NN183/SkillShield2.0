package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.profil.EigeneBegriffe;
import de.skillshield.core.profil.ProfilLeser;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.NameStand;
import de.skillshield.core.recognizer.ProfilScanner;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.TextScannerStandName;
import de.skillshield.core.reidentify.Reidentifier;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Abnahme am Referenz-Ticket (Plan personennamen-erkennung, Kapitel 7.5, T-4; Anforderung AK-34): Ohne Profil sind
 * die zehn Funde von heute feldgleich und genau einer neu ({@code NAME[62,75)}, 0,85, Quelle {@code name-rolle}); die
 * Meldezeile lautet pseudonymisiert {@code Melder: [[NAME_1]] ([[EMAIL_2]]), Tel. [[TELEFON_3]]} (P-1: der Zaehler
 * gilt ueber alle Typen, alle spaeteren Platzhalter verschieben sich um eins). Mit Profil A kommen zehn Funde plus
 * einer, mit Profil B zwanzig plus einer, mit gemerktem {@code ArvisPro} zehn plus einer (V-1). Der Name wird zur
 * Laufzeit aus dem Ticket gelesen, nicht als Literal geschrieben (P-9). Das Ticket ist erfunden; Meldungen nennen
 * keinen Text.
 */
class NameReferenzTicketTest {

    private static final List<String> ZEHN_VON_HEUTE = List.of("EMAIL[77,106)0.95:email",
            "TELEFON[114,127)0.9:telefon-kontext", "PFAD[291,334)0.95:pfad-unc", "IP[419,429)0.85:ipv4",
            "PFAD[443,475)0.95:pfad-laufwerk", "PFAD[480,504)0.9:pfad-unix", "HOST[553,576)0.95:jdbc-host",
            "DBDIENST[582,589)0.95:jdbc-dienst", "PASSWORT[673,684)0.95:passwort-kontext", "URL[691,744)0.95:url");

    private static final String NEUER_FUND = "NAME[62,75)0.85:name-rolle";

    private static String ticket() {
        return SynthetischeServer.ticket();
    }

    /** Der Name in der Meldezeile: gelesen hinter {@code Melder: } bis vor die Klammer. */
    private static String name(String ticket) {
        int von = ticket.indexOf("Melder: ") + "Melder: ".length();
        return ticket.substring(von, ticket.indexOf(" (", von));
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
        return new ProfilScanner(TextScanner.standard(), ProfilLeser.lesen(profil, "ab".repeat(32)).erkenner());
    }

    private static List<Finding> mitArvisPro(String text) {
        EigeneBegriffe begriffe = EigeneBegriffe.leer().mitBegriff("ArvisPro", "PROGRAMM", "Programm");
        return new ProfilScanner(TextScanner.standard(), t -> List.of(), begriffe.erkenner().orElseThrow()).scan(text);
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
    void ohneProfil_dieZehnFundeVonHeuteFeldgleich_plusGenauDerName() {
        String text = ticket();
        List<Finding> alt = TextScannerStandName.ALT.scan(text);
        List<Finding> neu = TextScanner.standard().scan(text);
        assertEquals(ZEHN_VON_HEUTE, beschreibe(alt), "die zehn Funde von heute");
        assertEquals(11, neu.size(), "elf Funde");
        for (Finding f : alt) {
            assertTrue(neu.contains(f), "Fund von heute feldgleich");
        }
        List<Finding> namen = neu.stream().filter(NameStand::istNameFund).toList();
        assertEquals(List.of(NEUER_FUND), beschreibe(namen), "genau ein neuer Fund");
        Finding f = namen.get(0);
        assertEquals(name(text), f.originalValue(), "Wert des Namens");
        assertEquals(text.substring(f.start(), f.end()), f.originalValue(), "Teilstring-Invariante");
        assertEquals("WAHRSCHEINLICH", f.level().name());
        assertEquals("name-rolle", f.source());
        assertEquals(NameStand.ohneNamenFunde(neu), alt, "ohne den Fund ist die Liste gleich der von heute");
    }

    @Test
    void ohneProfil_pseudonymisiert_dieMeldezeileHatName1Email2Telefon3_alleFolgendenVerschiebenSichUmEins() {
        String text = ticket();
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, TextScanner.standard().scan(text));
        String ersetzt = p.text();
        assertTrue(ersetzt.contains("Melder: [[NAME_1]] ([[EMAIL_2]]), Tel. [[TELEFON_3]]"), "Meldezeile");
        for (String platzhalter : List.of("[[NAME_1]]", "[[EMAIL_2]]", "[[TELEFON_3]]", "[[PFAD_4]]", "[[IP_5]]",
                "[[PFAD_6]]", "[[PFAD_7]]", "[[HOST_8]]", "[[DBDIENST_9]]", "[[PASSWORT_10]]", "[[URL_11]]")) {
            assertTrue(ersetzt.contains(platzhalter), "Platzhalter fehlt: " + platzhalter);
        }
        assertFalse(ersetzt.contains(name(text)), "Name im Klartext");
        assertFalse(ersetzt.contains(SynthetischeTelefon.REFERENZ), "Rufnummer im Klartext");
        assertTrue(ersetzt.contains("Melder:"), "der Ausloeser bleibt stehen");
        assertTrue(text.equals(new Reidentifier().restore(ersetzt, p.mapping()).text()), "Roundtrip");
    }

    @Test
    void ohneProfil_dieFachbegriffeAusAk34Punkt3_stehenUnveraendert() {
        String text = ticket();
        List<Finding> neu = TextScanner.standard().scan(text);
        String ae = String.valueOf((char) 0xE4);
        String oe = String.valueOf((char) 0xF6);
        String ue = String.valueOf((char) 0xFC);
        List<String> woerter = List.of("Ticket #48213", "Version 4.2", "CHG0012345", "Export", "Abrechnungsexport",
                "Dienst neu gestartet", "Berechtigungsfehler", "Benutzer", "Rolle", "AD-Gruppe", "Schema", "Tabelle",
                "Verbindung", "Doku", "L" + oe + "sung", "Update", "Tempor" + ae + "res Passwort f" + ue + "r",
                "jdbc:oracle:thin:@", ":1521", "Betroffen", "Melder:");
        for (int i = 0; i < woerter.size(); i++) {
            assertTrue(frei(text, woerter.get(i), neu), "Wort " + i + " ist ein Fund");
        }
        for (String name : List.of("export.log", "batch.log")) {
            int von = text.indexOf(name);
            assertTrue(neu.stream().anyMatch(f -> f.type().name().equals("PFAD") && f.start() <= von
                    && von + name.length() <= f.end()), name + " liegt im Pfad-Fund");
        }
    }

    // ------------------------------------------------------------------ 2. Profil A

    @Test
    void profilA_zehnFundePlusElfter_plusGenauDerName() {
        String text = ticket();
        List<Finding> funde = scanner(ProfilPruefstand.bytes("profil-a.txt")).scan(text);
        assertEquals(12, funde.size());
        List<String> beschrieben = beschreibe(funde);
        assertTrue(beschrieben.containsAll(ZEHN_VON_HEUTE));
        assertTrue(beschrieben.contains("PROGRAMM[261,269)0.95:profil-wort"));
        assertEquals(1, beschrieben.stream().filter(NEUER_FUND::equals).count(), "genau ein NAME-Fund");
        assertEquals(11, NameStand.ohneNamenFunde(funde).size(), "die elf Funde von vorher");
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        assertTrue(text.equals(new Reidentifier().restore(p.text(), p.mapping()).text()), "Roundtrip");
    }

    // ------------------------------------------------------------------ 3. Profil B

    @Test
    void profilB_zwanzigFundePlusGenauDerName_keinProfilFundVeraendert() {
        String text = ticket();
        List<Finding> funde = scanner(ProfilPruefstand.profilB()).scan(text);
        assertEquals(21, funde.size());
        List<String> beschrieben = beschreibe(funde);
        assertTrue(beschrieben.containsAll(ZEHN_VON_HEUTE));
        assertEquals(1, beschrieben.stream().filter(NEUER_FUND::equals).count(), "genau ein NAME-Fund");
        assertEquals(10, funde.stream().filter(f -> f.source().startsWith("profil-")).count(), "zehn Profil-Funde");
        List<Finding> ohneName = NameStand.ohneNamenFunde(funde);
        assertEquals(20, ohneName.size(), "die 20 Funde von vorher");
        assertEquals(NameStand.altMitProfil(ProfilLeser.lesen(ProfilPruefstand.profilB(), "ab".repeat(32))
                .erkenner()).apply(text), ohneName, "feldgleich zu 'alt mit Profil B'");
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        assertTrue(text.equals(new Reidentifier().restore(p.text(), p.mapping()).text()), "Roundtrip");
    }

    // ------------------------------------------------------------------ 4. Gemerktes ArvisPro

    @Test
    void mitGemerktemArvisPro_elfFundePlusGenauDerName() {
        String text = ticket();
        List<Finding> funde = mitArvisPro(text);
        assertEquals(12, funde.size());
        List<String> beschrieben = beschreibe(funde);
        assertTrue(beschrieben.containsAll(ZEHN_VON_HEUTE));
        assertTrue(beschrieben.contains("PROGRAMM[261,269)0.95:eigener-begriff"));
        assertEquals(1, beschrieben.stream().filter(NEUER_FUND::equals).count(), "genau ein NAME-Fund");
        assertEquals(11, NameStand.ohneNamenFunde(funde).size(), "die elf Funde von vorher");
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        assertFalse(p.text().contains("ArvisPro"), "das gemerkte Wort ist ersetzt");
        assertFalse(p.text().contains(name(text)), "der Name ist ersetzt");
        assertTrue(text.equals(new Reidentifier().restore(p.text(), p.mapping()).text()), "Roundtrip");
    }

    // ------------------------------------------------------------------ Die Quelle und der Wert

    @Test
    void derNameImTicket_istOhneRollenwortKeinFund_G01() {
        String text = ticket();
        String name = name(text);
        // ohne das Rollenwort kein Fund (G-1): der Name steht frei
        String freiText = text.replace("Melder: " + name, name);
        assertEquals(0, TextScanner.standard().scan(freiText).stream().filter(NameStand::istNameFund).count(),
                "der freistehende Name bleibt stehen");
        assertEquals(1, TextScanner.standard().scan(text).stream().filter(NameStand::istNameFund).count());
    }
}
