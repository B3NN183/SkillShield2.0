package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.profil.EigeneBegriffe;
import de.skillshield.core.profil.ProfilLeser;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.ProfilScanner;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.reidentify.Reidentifier;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Friert die Fundlisten des Referenz-Tickets ein (einsatzreife T-1, AK-48): die drei Fassungen (ohne Profil, mit
 * Profil B als Stand des Beispielprofils, ohne Profil mit gemerktem {@code ArvisPro}) sind feldgleich zum heutigen
 * Produkt, stimmen mit den eingefrorenen Vorgaengern ueberein ({@code ServerReferenzTicketTest},
 * {@code BegriffeReferenzTicketTest}: sieben plus zwei plus zehn Funde), und die Pflichtliste, die Fachbegriffe und
 * die Handarbeit verhalten sich so, wie {@link ReferenzTicketStand} sie festhaelt. Fundlisten werden als Beschreibung
 * aus Typ, Bereich, Konfidenz und Quelle verglichen, nie als Fundwert; Meldungen nennen nur Fall-IDs. Alle Daten sind
 * erfunden; es laeuft ohne Fenster.
 */
class ReferenzTicketStandTest {

    private static final Path PROFIL_B = Path.of("..", "skillshield-core", "src", "test", "resources", "de",
            "skillshield", "core", "profil", "profil-b.txt");

    // ------------------------------------------------------------------ Hilfen

    private static String beschreibe(Finding f) {
        return f.type().name() + "[" + f.start() + "," + f.end() + ")" + f.confidence() + ":" + f.source();
    }

    private static List<String> beschreibe(List<Finding> funde) {
        List<String> liste = new ArrayList<>();
        funde.forEach(f -> liste.add(beschreibe(f)));
        return liste;
    }

    /** Profil B als Bytes, LF-normalisiert wie im Pruefstand der Vorgaenger ({@code ProfilPruefstand.profilB()}). */
    private static byte[] profilB() throws IOException {
        return ReferenzTicketStand.lfUtf8(Files.readAllBytes(PROFIL_B)).getBytes(StandardCharsets.UTF_8);
    }

    private static List<Finding> scanMitProfilB() throws IOException {
        ProfilZustand profil = ProfilLeser.lesen(profilB(), "ab".repeat(32));
        assertEquals(ProfilZustand.Art.GELADEN, profil.art(), "Profil B ist gueltig");
        return new ProfilScanner(TextScanner.standard(), profil.erkenner()).scan(ReferenzTicketStand.ticket());
    }

    private static List<Finding> scanMitArvisPro() {
        EigeneBegriffe begriffe = EigeneBegriffe.leer().mitBegriff(ReferenzTicketStand.GEMERKT.get(0), "PROGRAMM",
                "Programm");
        return new ProfilScanner(TextScanner.standard(), text -> List.of(), begriffe.erkenner().orElseThrow())
                .scan(ReferenzTicketStand.ticket());
    }

    private static String kiText(List<Finding> funde) {
        String ticket = ReferenzTicketStand.ticket();
        return new Pseudonymizer().pseudonymize(ticket, funde).text();
    }

    /** Wortzeichen im Sinn der Bezeichner des Tickets: Buchstabe, Ziffer, Unterstrich und Bindestrich. */
    private static boolean wortzeichen(char c) {
        return Character.isLetterOrDigit(c) || c == '_' || c == '-';
    }

    /**
     * Ob der Fachbegriff mindestens einmal als eigenes Wort steht (kein Teil eines Bezeichners wie
     * {@code GG-ABR-Export-Lesen}) und dort von keinem Fund beruehrt ist, wie {@code Export} frei im Satz in AK-27.
     * Vorkommen innerhalb eines Pfades oder Bezeichners zaehlen nicht.
     */
    private static boolean freiImSatz(String text, String wort, List<Finding> funde) {
        for (int von = text.indexOf(wort); von >= 0; von = text.indexOf(wort, von + 1)) {
            int bis = von + wort.length();
            boolean linksFrei = von == 0 || !wortzeichen(wort.charAt(0)) || !wortzeichen(text.charAt(von - 1));
            boolean rechtsFrei = bis == text.length() || !wortzeichen(wort.charAt(wort.length() - 1))
                    || !wortzeichen(text.charAt(bis));
            boolean beruehrt = false;
            for (Finding f : funde) {
                beruehrt |= f.start() < bis && von < f.end();
            }
            if (linksFrei && rechtsFrei && !beruehrt) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ das Ticket

    @Test
    void ticket_istDieEingefroreneTestfassung() throws Exception {
        String ticket = ReferenzTicketStand.ticket();
        byte[] bytes = ticket.getBytes(StandardCharsets.UTF_8);
        assertEquals(ReferenzTicketStand.TICKET_BYTES, bytes.length, "Zahl der Bytes");
        assertEquals(ReferenzTicketStand.TICKET_SHA256,
                HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)), "Pruefsumme");
        assertFalse(ticket.contains("\r"), "nur LF");
        assertTrue(ticket.startsWith("Ticket #48213"), "Anfang");
    }

    // ------------------------------------------------------------------ die drei Fassungen

    @Test
    void ohneProfil_elfFunde_feldgleichZumProdukt_neunVonHeutePlusRufnummerPlusName() {
        // Umgestellt durch telefonnummern-erkennung T-4 (Freigabe des Nutzers): alte Erwartung neun Funde; neue
        // Erwartung zehn Funde, die neun von heute unveraendert plus TELEFON[114,127) (Rufnummer nach Tel.).
        // Umgestellt durch personennamen-erkennung T-4 (Freigabepunkt 2): alte Erwartung zehn Funde; neue Erwartung
        // elf Funde, die zehn unveraendert plus NAME[62,75)0.85:name-rolle (Name hinter Melder:)
        List<String> ist = beschreibe(TextScanner.standard().scan(ReferenzTicketStand.ticket()));
        assertEquals(ReferenzTicketStand.OHNE_PROFIL, ist, "OHNE_PROFIL gegen Produkt");
        assertEquals(11, ReferenzTicketStand.OHNE_PROFIL.size(), "elf Funde");
        assertEquals(9, ReferenzTicketStand.OHNE_PROFIL.stream()
                .filter(b -> !b.startsWith("TELEFON[") && !b.startsWith("NAME[")).count(),
                "die neun Funde von heute");
        assertEquals(1, ReferenzTicketStand.OHNE_PROFIL.stream().filter(b -> b.startsWith("NAME[")).count(),
                "genau ein NAME-Fund");
    }

    @Test
    void beispielprofil_einundzwanzigFunde_feldgleichZumProdukt_elfOhneProfilPlusZehnProfilFunde()
            throws IOException {
        // Umgestellt durch telefonnummern-erkennung T-4 (Freigabe des Nutzers): alte Erwartung neunzehn Funde, neue
        // Erwartung zwanzig (die neunzehn unveraendert plus TELEFON[114,127)).
        // Umgestellt durch personennamen-erkennung T-4: alte Erwartung zwanzig, neue einundzwanzig (die zwanzig
        // unveraendert plus NAME[62,75)).
        List<String> ist = beschreibe(scanMitProfilB());
        assertEquals(ReferenzTicketStand.BEISPIELPROFIL, ist, "BEISPIELPROFIL gegen Produkt");
        assertEquals(21, ReferenzTicketStand.BEISPIELPROFIL.size(), "einundzwanzig Funde");
        long profilFunde = ReferenzTicketStand.BEISPIELPROFIL.stream().filter(b -> b.contains(":profil-")).count();
        assertEquals(10, profilFunde, "zehn Profil-Funde (ServerReferenzTicketTest, BegriffeReferenzTicketTest)");
        assertTrue(ReferenzTicketStand.BEISPIELPROFIL.containsAll(ReferenzTicketStand.OHNE_PROFIL),
                "die elf Funde ohne Profil bleiben unveraendert enthalten");
    }

    @Test
    void ohneProfilMitArvisPro_zwoelfFunde_dieElfUnveraendertPlusEinProgramm() {
        // Umgestellt durch telefonnummern-erkennung T-4: alte Erwartung zehn Funde (neun plus Programm), neue elf.
        // Umgestellt durch personennamen-erkennung T-4: alte Erwartung elf, neue zwoelf (plus NAME[62,75)).
        List<String> ist = beschreibe(scanMitArvisPro());
        assertEquals(ReferenzTicketStand.MIT_ARVISPRO, ist, "MIT_ARVISPRO gegen Produkt");
        assertEquals(12, ReferenzTicketStand.MIT_ARVISPRO.size(), "zwoelf Funde");
        assertTrue(ist.containsAll(ReferenzTicketStand.OHNE_PROFIL), "die elf Funde bleiben unveraendert");
        assertEquals(ReferenzTicketStand.OHNE_PROFIL.size() + 1, ist.size(), "genau ein Fund kommt dazu");
        assertEquals(1, ist.stream().filter(b -> b.startsWith("PROGRAMM[")).count(), "ein PROGRAMM-Fund");
    }

    // ------------------------------------------------------------------ Pflichtliste, Fachbegriffe, Handarbeit

    @Test
    void pflichtliste_zwanzigWerte_alleStehenImTicket() {
        String ticket = ReferenzTicketStand.ticket();
        assertEquals(20, ReferenzTicketStand.PFLICHT_SCHUTZ.size(), "zwanzig Werte");
        assertEquals(20, ReferenzTicketStand.PFLICHT_SCHUTZ.stream().distinct().count(), "keiner doppelt");
        // die beiden aus dem Ticket abgeleiteten Werte: Laenge und Form (E-Mail-Adresse, Rufnummer)
        String mail = ReferenzTicketStand.PFLICHT_SCHUTZ.get(0);
        String rufnummer = ReferenzTicketStand.PFLICHT_SCHUTZ.get(2);
        assertEquals(29, mail.length(), "Laenge der E-Mail-Adresse");
        assertTrue(mail.startsWith("t.krueger@") && mail.indexOf('@') == mail.lastIndexOf('@')
                && !mail.contains(" ") && !mail.contains("\n"), "Form der E-Mail-Adresse");
        assertEquals(13, rufnummer.length(), "Laenge der Rufnummer");
        assertTrue(rufnummer.startsWith("0391 ") && rufnummer.chars().allMatch(c -> Character.isDigit(c) || c == ' '
                || c == '-') && !rufnummer.contains("\n"), "Form der Rufnummer");
        // Umgestellt durch telefonnummern-erkennung T-4: alte Pruefung "Rufnummer steht in der Handarbeit"; neue
        // Pruefung "Rufnummer ist TELEFON-Fund" (genau der Bereich der Nummer, in keiner Handarbeitsliste)
        int von = ticket.indexOf(rufnummer);
        assertTrue(ReferenzTicketStand.OHNE_PROFIL.contains("TELEFON[" + von + "," + (von + rufnummer.length())
                + ")0.9:telefon-kontext"), "Rufnummer ist TELEFON-Fund");
        assertFalse(ReferenzTicketStand.HANDARBEIT_MIT_PROFIL.contains(rufnummer), "Rufnummer nicht in Handarbeit");
        assertFalse(ReferenzTicketStand.HANDARBEIT_OHNE_PROFIL.contains(rufnummer), "Rufnummer nicht in Handarbeit");
        // Umgestellt durch personennamen-erkennung T-4: alte Pruefung "Name steht in der Handarbeit"; neue Pruefung
        // "Name ist NAME-Fund, in keiner Handarbeitsliste" (der Name wird dem Ticket entnommen, nicht geschrieben)
        String name = ReferenzTicketStand.PFLICHT_SCHUTZ.get(1);
        int nameVon = ticket.indexOf(name);
        assertEquals(62, nameVon, "Beginn des Namens");
        assertTrue(ReferenzTicketStand.OHNE_PROFIL.contains("NAME[" + nameVon + "," + (nameVon + name.length())
                + ")0.85:name-rolle"), "Name ist NAME-Fund");
        assertFalse(ReferenzTicketStand.HANDARBEIT_MIT_PROFIL.contains(name), "Name nicht in Handarbeit");
        assertFalse(ReferenzTicketStand.HANDARBEIT_OHNE_PROFIL.contains(name), "Name nicht in Handarbeit");
        for (int i = 0; i < ReferenzTicketStand.PFLICHT_SCHUTZ.size(); i++) {
            assertTrue(ticket.contains(ReferenzTicketStand.PFLICHT_SCHUTZ.get(i)), "Pflichtwert " + i + " im Ticket");
        }
    }

    @Test
    void fachbegriffe_neunzehnWerte_bleibenStehen_inAllenFassungen() throws IOException {
        String ticket = ReferenzTicketStand.ticket();
        assertEquals(19, ReferenzTicketStand.FACHBEGRIFFE.size(), "neunzehn Werte");
        List<List<Finding>> fassungen = List.of(TextScanner.standard().scan(ticket), scanMitProfilB(),
                scanMitArvisPro());
        for (int f = 0; f < fassungen.size(); f++) {
            String ki = kiText(fassungen.get(f));
            for (int i = 0; i < ReferenzTicketStand.FACHBEGRIFFE.size(); i++) {
                String wert = ReferenzTicketStand.FACHBEGRIFFE.get(i);
                assertTrue(freiImSatz(ticket, wert, fassungen.get(f)), "Fachbegriff " + i
                        + " steht nicht frei oder ist ein Fund (Fassung " + f + ")");
                assertTrue(ki.contains(wert), "Fachbegriff " + i + " fehlt im Text fuer die KI (Fassung " + f + ")");
            }
        }
    }

    @Test
    void handarbeit_dasSindGenauDiePflichtwerte_dieImTextFuerDieKiStehenBleiben() throws IOException {
        String ohne = kiText(TextScanner.standard().scan(ReferenzTicketStand.ticket()));
        List<String> uebrigOhne = new ArrayList<>();
        ReferenzTicketStand.PFLICHT_SCHUTZ.stream().filter(ohne::contains).forEach(uebrigOhne::add);
        List<String> erwartetOhne = new ArrayList<>(ReferenzTicketStand.HANDARBEIT_OHNE_PROFIL);
        erwartetOhne.addAll(ReferenzTicketStand.GEMERKT);
        assertTrue(sortiert(erwartetOhne).equals(sortiert(uebrigOhne)), "Handarbeit ohne Profil (Zahl und Werte)");

        String mit = kiText(scanMitProfilB());
        List<String> uebrigMit = new ArrayList<>();
        ReferenzTicketStand.PFLICHT_SCHUTZ.stream().filter(mit::contains).forEach(uebrigMit::add);
        assertTrue(sortiert(ReferenzTicketStand.HANDARBEIT_MIT_PROFIL).equals(sortiert(uebrigMit)),
                "Handarbeit mit Profil (Zahl und Werte)");
        assertTrue(ReferenzTicketStand.PFLICHT_SCHUTZ.containsAll(ReferenzTicketStand.HANDARBEIT_OHNE_PROFIL));
        assertTrue(ReferenzTicketStand.PFLICHT_SCHUTZ.containsAll(ReferenzTicketStand.HANDARBEIT_MIT_PROFIL));
    }

    @Test
    void mitArvisProGemerkt_stehtArvisProNichtMehrImTextFuerDieKi() {
        String ki = kiText(scanMitArvisPro());
        assertFalse(ki.contains(ReferenzTicketStand.GEMERKT.get(0)),
                "das gemerkte Wort ist ersetzt (im Satz als Programm, im Pfad im Pfad-Fund)");
        assertTrue(ki.contains("[[PROGRAMM_"), "ein Platzhalter fuer das Programm");
    }

    // ------------------------------------------------------------------ Rueckuebersetzung

    @Test
    void roundtrip_inAllenDreiFassungen_zeichengleich() throws IOException {
        String ticket = ReferenzTicketStand.ticket();
        List<List<Finding>> fassungen = List.of(TextScanner.standard().scan(ticket), scanMitProfilB(),
                scanMitArvisPro());
        for (int f = 0; f < fassungen.size(); f++) {
            PseudonymizationResult p = new Pseudonymizer().pseudonymize(ticket, fassungen.get(f));
            String zurueck = new Reidentifier().restore(p.text(), p.mapping()).text();
            assertTrue(ticket.equals(zurueck), "Roundtrip zeichengleich (Fassung " + f + ")");
        }
    }

    private static List<String> sortiert(List<String> liste) {
        List<String> kopie = new ArrayList<>(liste);
        kopie.sort(String::compareTo);
        return kopie;
    }
}
