package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.export.Restsuche;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Vergleich alt gegen neu der woertlichen Restsuche (datei-import-stufe1 T-7, AK-71, AK-77, G-37): Die Entscheidung,
 * ob ein angewaehlter Wert gesucht wird, hat sich geaendert (Mindestlaenge und Leer-Pruefung gelten fuer die gesuchte
 * Form); alles andere ist unveraendert. Der Test gibt die Entscheidung des Standes von T-6 als Rechenvorschrift wieder
 * und prueft ueber alle Werte der Siegel-Korpora, des Referenz-Tickets und der Korpora des Office-Prueffstands:
 * Fuer die Werte der Korpora und des Tickets entscheiden beide Staende gleich; in den Randfaellen sucht der neue Stand
 * einen Wert nicht mehr, wenn seine Form unter der Mindestlaenge liegt oder weder Buchstabe noch Ziffer enthaelt, und
 * sucht zusaetzlich einen Wert wie "aeb" aus {@code äb}, dessen Original zu kurz, dessen Form aber lang genug
 * ist. Die Messdatei nennt nur Zahlen. Alle Daten sind erfunden.
 */
class RestsucheAltNeuTest {

    /** Die Entscheidung des Standes von T-6 (ba149a2): Mindestlaenge fuer die Form ohne Bindestrich-Trennung. */
    private static boolean altSucht(String wert) {
        String normal = Restsuche.normalform(wert).strip();
        String mitBindestrich = Restsuche.normalform(wert.replace('-', 'x')).strip();
        return !(normal.length() < Restsuche.MIN_LAENGE && mitBindestrich.length() < Restsuche.MIN_LAENGE
                || wert.strip().length() < Restsuche.MIN_LAENGE);
    }

    private static boolean neuSucht(String wert) {
        String normal = Restsuche.normalform(wert).strip();
        return normal.length() >= Restsuche.MIN_LAENGE && normal.chars().anyMatch(Character::isLetterOrDigit);
    }

    /** Ob der neue Stand den Wert im Rest findet (ein Resttext, ohne Scanner). */
    private static boolean findet(String rest, String wert) {
        return Restsuche.pruefen(List.of(rest), Set.of(), t -> List.of(), Set.of(), Set.of(wert)).sperrend() > 0;
    }

    /** Die Werte der Korpora und des Tickets, einmal berechnet. */
    private static final Set<String> WERTE = werte();

    private static Set<String> werte() {
        Set<String> werte = new LinkedHashSet<>();
        List<Function<String, List<Finding>>> scanner = List.of(DateiTestHilfe.standard(),
                DateiTestHilfe.mitProfil("profil/profil-a.txt"), DateiTestHilfe.mitProfil("profil/profil-b.txt"),
                DateiTestHilfe.mitArvisPro());
        List<String> korpora = List.of("begriffe/begriffe-negativkorpus.txt", "geheimnis/negativkorpus.txt",
                "geheimnis/verbindung-stichprobe.txt", "geheimnis/wortliste.txt", "name/holdout.txt",
                "name/negativkorpus.txt", "name/ticketkorpus.txt", "name/wortliste.txt", "oracle/negativkorpus.txt",
                "profil/negativkorpus.txt", "server/negativkorpus.txt", "telefon/negativkorpus.txt");
        for (String korpus : korpora) {
            for (String satz : DateiTestHilfe.saetze(korpus)) {
                for (Function<String, List<Finding>> s : scanner) {
                    s.apply(satz).forEach(f -> werte.add(f.originalValue()));
                }
            }
        }
        String ticket = DateiTestHilfe.kernText("geheimnis/referenz-ticket.txt");
        for (Function<String, List<Finding>> s : scanner) {
            s.apply(ticket).forEach(f -> werte.add(f.originalValue()));
        }
        return werte;
    }

    @Test
    void derNeueStandSuchtNieEinenWertDenDerAlteNichtSuchteUndDieAenderungIstDieBenannte() {
        // Fuer die Werte der Korpora und des Tickets gilt: der neue Stand sucht nie mehr und nie weniger als der alte
        int ausKorporaUnterschiede = 0;
        for (String w : WERTE) {
            if (altSucht(w) != neuSucht(w)) {
                ausKorporaUnterschiede++;
            }
        }
        // Randfaelle (nur Laengen in der Messdatei): der neue Stand sucht auch Werte wie "ab" mit Umlaut ("aeb"),
        // die der alte wegen der Laenge des Originals nicht suchte, und sucht Werte ohne Buchstabe und Ziffer nicht
        List<String> rand = List.of("---", "- -", "- - -", "-a-", "a--", "-ab", "eN-", "-abc", "ab-c", "--abc--",
                "a-b", "a b", "ab", "abc", "...", "+++", "123", "-12", "12-", "x-y-z", "äb");
        int beide = 0;
        int nurAlt = 0;
        int nurNeu = 0;
        List<Integer> nurAltLaengen = new ArrayList<>();
        for (String w : rand) {
            boolean alt = altSucht(w);
            boolean neu = neuSucht(w);
            beide += alt && neu ? 1 : 0;
            nurNeu += neu && !alt ? 1 : 0;
            if (alt && !neu) {
                nurAlt++;
                String form = Restsuche.normalform(w).strip();
                nurAltLaengen.add(form.length());
                assertTrue(form.length() < Restsuche.MIN_LAENGE || form.chars().noneMatch(Character::isLetterOrDigit),
                        "nur der alte Stand suchte: nur Formen unter der Mindestlaenge oder ohne Buchstaben");
            }
        }
        assertTrue(neuSucht("äb") && !altSucht("äb"), "ein Wert mit Umlaut, dessen Form drei Zeichen hat");
        DateiTestHilfe.schreibeMessung("t7-restsuche-alt-neu.txt", List.of("werteAusKorporaUndTicket="
                + WERTE.size() + " davonMitUnterschied=" + ausKorporaUnterschiede + " randfaelle=" + rand.size()
                + " beide=" + beide + " nurAlt=" + nurAlt + " nurNeu=" + nurNeu + " formLaengenNurAlt="
                + nurAltLaengen));
        assertEquals(0, ausKorporaUnterschiede, "kein Wert der Korpora wird anders entschieden");
        assertTrue(nurAlt >= 6, "die Randfaelle sind betroffen: " + nurAlt);
        assertEquals(1, nurNeu);
    }

    @Test
    void werteOhneSucheWerfenNieUndFindenNichts_alleRandfaelleDerAenderung() {
        String rest = "a ab abc --- - - x - y a-- ab- -a- 12";
        for (String w : List.of("---", "- -", "- - -", "-a-", "a--", "-ab", "eN-", "--", "...", "+++", " - ", "")) {
            assertDoesNotThrow(() -> findet(rest, w), "kein Absturz bei [" + w.length() + "]");
            assertFalse(findet(rest, w), "keine Suche bei [" + w.length() + "]");
        }
        assertTrue(findet(rest, "abc"));
        assertTrue(findet(rest, "-abc-"), "die gesuchte Form hat drei Zeichen");
        assertFalse(findet(rest, "12 "), "zu kurz nach dem Beschneiden");
    }

    @Test
    void jedeSuchbareFormDesAltenUndNeuenStandesFindetDasselbeInDenKorpusTexten() throws Exception {
        // Wo beide Staende suchen, ist der Weg derselbe (Formen und Randpruefung unveraendert): Ein Wert, der im
        // eigenen Satz gefunden wird, wird auch im Rest-Text der Office-Korpusdateien gleich gefunden.
        Set<String> werte = WERTE;
        List<String> rest = new ArrayList<>();
        for (OfficeFehlalarmKorpus.Datei d : OfficeFehlalarmKorpus.alle()) {
            rest.addAll(d.docx() ? WordTestHilfe.auszug(d.bytes()).resttexte()
                    : ExcelTestHilfe.auszug(d.bytes()).resttexte());
        }
        int geprueft = 0;
        int treffer = 0;
        for (String w : werte) {
            if (!neuSucht(w)) {
                continue;
            }
            geprueft++;
            // der Wert im eigenen Satz wird immer gefunden (die Suche ist gleich dem alten Stand)
            assertTrue(findet("zu " + w + " ok", w) || findet(w, w) || !altSucht(w), "Wert wird gefunden");
            if (Restsuche.pruefen(rest, Set.of(), t -> List.of(), Set.of(), Set.of(w)).sperrend() > 0) {
                treffer++;
            }
        }
        assertTrue(geprueft > 100, "gepruefte Werte: " + geprueft);
        assertEquals(0, treffer, "kein Wert der Korpora sperrt eine Datei des Fehlalarm-Korpus");
    }
}
