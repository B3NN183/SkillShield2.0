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
import de.skillshield.core.recognizer.TelefonStand;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.telefon.TelefonRecognizer;
import de.skillshield.core.reidentify.Reidentifier;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Abnahme am Referenz-Ticket (Plan telefonnummern-erkennung, Kapitel 7.4, T-4; Anforderung AK-37, AK-28): Ohne Profil
 * sind die neun Funde von heute feldgleich und genau einer neu ({@code TELEFON[114,127)}, 0,90, Quelle
 * {@code telefon-kontext}); die Zeile lautet pseudonymisiert {@code Melder: Thomas Krueger ([[EMAIL_1]]), Tel.
 * [[TELEFON_2]]} (P-1, V-11: der Zaehler gilt ueber alle Typen); mit Profil A kommen zehn Funde plus einer, mit
 * Profil B 19 plus einer, mit gemerktem {@code ArvisPro} zehn plus einer. Das Ticket ist erfunden; Meldungen nennen
 * keinen Text.
 */
class TelefonReferenzTicketTest {

    private static final List<String> NEUN_VON_HEUTE = List.of("EMAIL[77,106)0.95:email",
            "PFAD[291,334)0.95:pfad-unc", "IP[419,429)0.85:ipv4", "PFAD[443,475)0.95:pfad-laufwerk",
            "PFAD[480,504)0.9:pfad-unix", "HOST[553,576)0.95:jdbc-host", "DBDIENST[582,589)0.95:jdbc-dienst",
            "PASSWORT[673,684)0.95:passwort-kontext", "URL[691,744)0.95:url");

    private static final String NEUER_FUND = "TELEFON[114,127)0.9:telefon-kontext";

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

    // Umgestellt durch personennamen-erkennung T-4 (Regel 1, Plan 6.4): Menge Referenz-Ticket, 1 NAME-Fund (der Name
    // hinter Melder:, Quelle name-rolle). Ohne Filter ist der Test rot (fuenf Tests; der Fund zaehlt in den
    // Fundzahlen mit und schiebt die Platzhalternummern); die Scanner dieses Tests laufen deshalb ohne den
    // Namen-Erkenner (Stand vor dem Feature). Zahlen und Erwartungen bleiben; die Abnahme mit dem Namen steht in
    // NameReferenzTicketTest.
    private static TextScanner standard() {
        return NameStand.standardOhneName();
    }

    private static ProfilScanner scanner(byte[] profil) {
        return new ProfilScanner(standard(), ProfilLeser.lesen(profil, "ab".repeat(32)).erkenner());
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
    void ohneProfil_dieNeunFundeVonHeuteFeldgleich_plusGenauDieRufnummer() {
        String text = ticket();
        List<Finding> alt = TelefonStand.ohneTelefonFunde(standard().scan(text));
        List<Finding> neu = standard().scan(text);
        assertEquals(NEUN_VON_HEUTE, beschreibe(alt), "die neun Funde von heute");
        assertEquals(10, neu.size(), "zehn Funde");
        for (Finding f : alt) {
            assertTrue(neu.contains(f), "Fund von heute feldgleich");
        }
        List<Finding> telefon = neu.stream().filter(TelefonStand::istTelefonFund).toList();
        assertEquals(List.of(NEUER_FUND), beschreibe(telefon), "genau ein neuer Fund");
        Finding f = telefon.get(0);
        assertTrue(SynthetischeTelefon.REFERENZ.equals(f.originalValue()), "Wert der Rufnummer");
        assertTrue(text.substring(f.start(), f.end()).equals(f.originalValue()), "Teilstring-Invariante");
        assertEquals("SICHER", f.level().name());
        assertEquals(TelefonRecognizer.QUELLE_KONTEXT, f.source());
    }

    @Test
    void ohneProfil_pseudonymisiert_dieMeldezeileHatTelefon2_alleFolgenden_platzhalterVerschiebenSichUmEins() {
        String text = ticket();
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, standard().scan(text));
        String ersetzt = p.text();
        assertTrue(ersetzt.contains("Melder: Thomas Kr" + (char) 0xFC + "ger ([[EMAIL_1]]), Tel. [[TELEFON_2]]"),
                "Meldezeile (P-1: der Zaehler gilt ueber alle Typen; der Name bleibt bis Feature 7 stehen)");
        for (String platzhalter : List.of("[[EMAIL_1]]", "[[TELEFON_2]]", "[[PFAD_3]]", "[[IP_4]]", "[[PFAD_5]]",
                "[[PFAD_6]]", "[[HOST_7]]", "[[DBDIENST_8]]", "[[PASSWORT_9]]", "[[URL_10]]")) {
            assertTrue(ersetzt.contains(platzhalter), "Platzhalter fehlt: " + platzhalter);
        }
        assertFalse(ersetzt.contains(SynthetischeTelefon.REFERENZ), "Rufnummer im Klartext");
        assertTrue(text.equals(new Reidentifier().restore(ersetzt, p.mapping()).text()), "Roundtrip");
    }

    @Test
    void ohneProfil_dieFachbegriffeAusAk37Punkt3_stehenUnveraendert() {
        String text = ticket();
        List<Finding> neu = standard().scan(text);
        String ae = String.valueOf((char) 0xE4);
        String oe = String.valueOf((char) 0xF6);
        String ue = String.valueOf((char) 0xFC);
        List<String> woerter = List.of("Ticket #48213", "Version 4.2", "CHG0012345", "Export", "Abrechnungsexport",
                "Dienst neu gestartet", "Berechtigungsfehler", "Benutzer", "Rolle", "AD-Gruppe", "Schema", "Tabelle",
                "Verbindung", "Doku", "L" + oe + "sung", "Update", "Tempor" + ae + "res Passwort f" + ue + "r",
                "jdbc:oracle:thin:@", ":1521");
        for (int i = 0; i < woerter.size(); i++) {
            assertTrue(frei(text, woerter.get(i), neu), "Wort " + i + " ist ein Fund");
        }
        // export.log und batch.log liegen im Pfad-Fund (Server-Plan Nachtrag T-5 Punkt 4)
        for (String name : List.of("export.log", "batch.log")) {
            int von = text.indexOf(name);
            assertTrue(neu.stream().anyMatch(f -> f.type().name().equals("PFAD") && f.start() <= von
                    && von + name.length() <= f.end()), name + " liegt im Pfad-Fund");
        }
    }

    // ------------------------------------------------------------------ 2. Profil A

    @Test
    void profilA_zehnFundePlusDieRufnummer() {
        String text = ticket();
        List<Finding> funde = scanner(ProfilPruefstand.bytes("profil-a.txt")).scan(text);
        assertEquals(11, funde.size());
        List<String> beschrieben = beschreibe(funde);
        assertTrue(beschrieben.containsAll(NEUN_VON_HEUTE));
        assertTrue(beschrieben.contains("PROGRAMM[261,269)0.95:profil-wort"));
        assertEquals(1, beschrieben.stream().filter(NEUER_FUND::equals).count(), "genau ein TELEFON-Fund");
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        assertTrue(text.equals(new Reidentifier().restore(p.text(), p.mapping()).text()), "Roundtrip");
    }

    // ------------------------------------------------------------------ 3. Profil B

    @Test
    void profilB_neunzehnFundePlusDieRufnummer_keinProfilFundVeraendert() {
        String text = ticket();
        List<Finding> funde = scanner(ProfilPruefstand.profilB()).scan(text);
        assertEquals(20, funde.size());
        List<String> beschrieben = beschreibe(funde);
        assertTrue(beschrieben.containsAll(NEUN_VON_HEUTE));
        assertEquals(1, beschrieben.stream().filter(NEUER_FUND::equals).count(), "genau ein TELEFON-Fund");
        assertEquals(10, funde.stream().filter(f -> f.source().startsWith("profil-")).count(), "zehn Profil-Funde");
        assertEquals(19, TelefonStand.ohneTelefonFunde(funde).size(), "die 19 Funde von vorher");
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        assertTrue(text.equals(new Reidentifier().restore(p.text(), p.mapping()).text()), "Roundtrip");
    }

    // ------------------------------------------------------------------ 4. Gemerktes ArvisPro

    @Test
    void mitGemerktemArvisPro_zehnFundePlusDieRufnummer() {
        String text = ticket();
        EigeneBegriffe begriffe = EigeneBegriffe.leer().mitBegriff("ArvisPro", "PROGRAMM", "Programm");
        List<Finding> funde = new ProfilScanner(standard(), t -> List.of(),
                begriffe.erkenner().orElseThrow()).scan(text);
        assertEquals(11, funde.size());
        List<String> beschrieben = beschreibe(funde);
        assertTrue(beschrieben.containsAll(NEUN_VON_HEUTE));
        assertTrue(beschrieben.contains("PROGRAMM[261,269)0.95:eigener-begriff"));
        assertEquals(1, beschrieben.stream().filter(NEUER_FUND::equals).count(), "genau ein TELEFON-Fund");
    }
}
