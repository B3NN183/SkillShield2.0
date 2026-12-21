package de.skillshield.ui.logik;

import static de.skillshield.ui.logik.BegriffeTestAufbau.gleicheFunde;
import static de.skillshield.ui.logik.BegriffeTestAufbau.sitzung;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.SynthetischeGeheimnisse;
import de.skillshield.core.model.Finding;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.ui.TresorTestAufbau;
import de.skillshield.ui.logik.BegriffeTestAufbau.BegriffeDialoge;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Eingefroren in bedienung-aufraeumen T-1 (AK-11, Vergleich alt gegen neu): Eine Sitzung des Produktwegs ohne Profil
 * und ohne Tresordatei liefert (a) ohne und (b) nach {@code tresorStart()} dieselben Fundlisten wie der Stand vor dem
 * Feature. Das Referenz-Ticket muss gleich der eingefrorenen Liste {@code BegriffeReferenzTicketTest.HEUTE} sein, der
 * Beispieltext A aus der Sichtpruefung gleich {@code TextScanner.standard()}. Der Test bleibt bis zum Ende des
 * Features unveraendert. Fundlisten werden als Beschreibung aus Typ, Bereich, Konfidenz und Quelle verglichen (nie ein
 * Fundwert). Alle Texte sind erfunden.
 */
class StartOhneTresorFundlistenTest {

    /** Kopie der eingefrorenen Liste aus {@code BegriffeReferenzTicketTest.HEUTE} (dort privat). */
    private static final List<String> REFERENZ_HEUTE = List.of("NAME[62,75)0.85:name-rolle",
            "EMAIL[77,106)0.95:email", "TELEFON[114,127)0.9:telefon-kontext", "PFAD[291,334)0.95:pfad-unc",
            "IP[419,429)0.85:ipv4", "PFAD[443,475)0.95:pfad-laufwerk", "PFAD[480,504)0.9:pfad-unix",
            "HOST[553,576)0.95:jdbc-host", "DBDIENST[582,589)0.95:jdbc-dienst",
            "PASSWORT[673,684)0.95:passwort-kontext", "URL[691,744)0.95:url");

    /** Beispieltext A aus {@code docs/features/oberflaeche-mvp/sichtpruefung.md}. */
    private static final String BEISPIEL_A = "Bitte antworten an max.mustermann@example.org. Der Server hat die "
            + "Adresse 192.0.2.10 und der Ordner hei\u00DFt C:\\Beispiel\\Ordner\\Bericht.txt.";

    private final BegriffeDialoge dialoge = new BegriffeDialoge();

    private static String beschreibe(Finding f) {
        return f.type().name() + "[" + f.start() + "," + f.end() + ")" + f.confidence() + ":" + f.source();
    }

    private static List<String> beschreibe(List<Finding> funde) {
        List<String> liste = new ArrayList<>();
        funde.forEach(f -> liste.add(beschreibe(f)));
        return liste;
    }

    private Sitzung sitzungOhneTresor(boolean mitStart) {
        Sitzung s = sitzung(TresorTestAufbau.keinTresor(), dialoge);
        if (mitStart) {
            s.tresorStart();
        }
        return s;
    }

    @Test
    void referenzTicket_ohneTresorStart_fundlisteGleichHeute() {
        pruefeReferenz(sitzungOhneTresor(false));
    }

    @Test
    void referenzTicket_nachTresorStart_fundlisteGleichHeute() {
        pruefeReferenz(sitzungOhneTresor(true));
    }

    @Test
    void beispieltextA_ohneTresorStart_fundlisteGleichStandardScanner() {
        pruefeBeispiel(sitzungOhneTresor(false));
    }

    @Test
    void beispieltextA_nachTresorStart_fundlisteGleichStandardScanner() {
        pruefeBeispiel(sitzungOhneTresor(true));
    }

    private static void pruefeReferenz(Sitzung s) {
        String ticket = SynthetischeGeheimnisse.korpusText("referenz-ticket.txt");
        Attrappen.scannen(s, ticket);
        assertEquals(REFERENZ_HEUTE, beschreibe(BegriffeTestAufbau.funde(s)), "Fundliste des Referenz-Tickets");
    }

    private static void pruefeBeispiel(Sitzung s) {
        List<Finding> soll = TextScanner.standard().scan(BEISPIEL_A);
        assertTrue(!soll.isEmpty(), "der Beispieltext hat Funde");
        Attrappen.scannen(s, BEISPIEL_A);
        assertTrue(gleicheFunde(soll, BegriffeTestAufbau.funde(s)), "Fundliste gleich TextScanner.standard()");
    }
}
