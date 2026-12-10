package de.skillshield.core.recognizer.name;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Die Ausloeser dieses Standes (Plan personennamen-erkennung, Kapitel 1.3, 6.2; T-3): Anrede, Kollege und Titel. Jede
 * Produktliste ist Teilmenge der unabhaengigen Kopie im {@code NamenWaechterTest} (Plan 6.2), und der Abgleich am
 * Wortanfang folgt dem laengsten Eintrag und dem ganzen Wort. Der Test nennt nie einen Namen.
 */
class AusloeserTest {

    // ------------------------------------------------------------------ Abgleich mit der Kopie des Waechters

    @Test
    void produktlisten_sindTeilmengeDerKopieImWaechter_unveraendertInHaltUndReihenfolge() {
        Map<String, List<String>> kopie = WaechterKopie.ausloeser();
        assertEquals(kopie.get("ANREDE"), Ausloeser.ANREDE, "Anrede gleich der Kopie");
        assertEquals(kopie.get("KOLLEGE"), Ausloeser.KOLLEGE, "Kollege gleich der Kopie");
        assertEquals(kopie.get("ROLLE"), Ausloeser.ROLLE, "Rollenwoerter gleich der Kopie (T-4)");
        assertTrue(kopie.get("ANREDE").containsAll(Ausloeser.ANREDE));
        assertTrue(kopie.get("KOLLEGE").containsAll(Ausloeser.KOLLEGE));
        assertTrue(kopie.get("ROLLE").containsAll(Ausloeser.ROLLE));
        assertEquals(WaechterKopie.titel(), Ausloeser.TITEL, "Titel gleich der Kopie");
        assertEquals(kopie.get("VON"), Ausloeser.VON, "von-Formeln gleich der Kopie (T-5)");
        assertEquals(kopie.get("SIGNATUR"), Ausloeser.SIGNATUR, "Verabschiedungen gleich der Kopie (T-5)");
        assertEquals(kopie.get("GRUSS"), Ausloeser.GRUSS, "Begruessungen gleich der Kopie (T-5)");
        assertTrue(kopie.get("VON").containsAll(Ausloeser.VON));
        assertTrue(kopie.get("SIGNATUR").containsAll(Ausloeser.SIGNATUR));
        assertTrue(kopie.get("GRUSS").containsAll(Ausloeser.GRUSS));
    }

    @Test
    void listenT5_zahlenKleinschreibungEindeutig() {
        assertEquals(11, Ausloeser.VON.size());
        // Umgestellt durch personennamen-erkennung T-6: 17 -> 26 (neun Umschriften ohne Umlaut, Nachtrag T-5 Nr. 5 b)
        assertEquals(26, Ausloeser.SIGNATUR.size());
        assertEquals(9, Ausloeser.GRUSS.size());
        for (List<String> liste : List.of(Ausloeser.VON, Ausloeser.SIGNATUR, Ausloeser.GRUSS)) {
            assertEquals(liste.size(), new HashSet<>(liste).size(), "Doppelte in einer Liste");
            for (String s : liste) {
                assertEquals(s, s.toLowerCase(java.util.Locale.ROOT), "Eintrag nicht klein geschrieben");
            }
        }
        Set<String> alle = new HashSet<>(Ausloeser.VON);
        alle.addAll(Ausloeser.SIGNATUR);
        alle.addAll(Ausloeser.GRUSS);
        assertEquals(46, alle.size(), "keine Formel steht in zwei Listen (T-6: 37 -> 46 wegen der Umschriften)");
    }

    @Test
    void listen_sindKleingeschriebenUndEindeutig() {
        Set<String> alle = new HashSet<>();
        for (List<String> liste : List.of(Ausloeser.ANREDE, Ausloeser.KOLLEGE, Ausloeser.TITEL, Ausloeser.ROLLE)) {
            for (String s : liste) {
                assertEquals(s, s.toLowerCase(java.util.Locale.ROOT), "Eintrag nicht klein geschrieben");
            }
        }
        alle.addAll(Ausloeser.ANREDE);
        alle.addAll(Ausloeser.KOLLEGE);
        assertEquals(9, alle.size(), "sieben Anreden und zwei Kollegen, ohne Doppelte");
        assertEquals(7, Ausloeser.ANREDE.size());
        assertEquals(2, Ausloeser.KOLLEGE.size());
        assertEquals(3, Ausloeser.TITEL.size());
        assertEquals(20, Ausloeser.ROLLE.size());
        assertEquals(20, new HashSet<>(Ausloeser.ROLLE).size(), "zwanzig Rollenwoerter ohne Doppelte");
        assertFalse(alle.removeAll(Ausloeser.ROLLE), "kein Rollenwort ist zugleich Anrede oder Kollege");
    }

    // ------------------------------------------------------------------ Schnellfilter

    @Test
    void kannBeginnen_nurDieAnfangsbuchstabenDerListen_grossUndKlein() {
        // Anrede: h f d p k; Rollenwoerter (T-4): m a b e k r c; von-Formeln, Gruesse (T-5): g i v l s
        for (char c : "hHfFdDpPkKmMaAbBeErRcCgGiIvVlLsS".toCharArray()) {
            assertTrue(Ausloeser.kannBeginnen(c), "Anfang " + (int) c);
        }
        for (char c : "zZ0 .:xXyYqQ".toCharArray()) {
            assertFalse(Ausloeser.kannBeginnen(c), "kein Anfang " + (int) c);
        }
        assertFalse(Ausloeser.kannBeginnen((char) 0xE4), "kein ASCII");
        assertFalse(Ausloeser.kannBeginnen((char) 0x212A), "Kelvin-Zeichen faltet nicht auf k");
    }

    // ------------------------------------------------------------------ Abgleich

    private static Ausloeser.Treffer treffer(String text, int pos) {
        return Ausloeser.laengster(text, pos);
    }

    @Test
    void laengsterEintrag_gewinnt_herrnVorHerr() {
        Ausloeser.Treffer t = treffer("Herrn Muster", 0);
        assertNotNull(t);
        assertEquals(5, t.ende());
        assertEquals(Ausloeser.Art.ANREDE, t.art());
        assertEquals(4, treffer("Herr Muster", 0).ende());
        assertEquals(7, treffer("Kollege x", 0).ende());
        assertEquals(8, treffer("Kollegin x", 0).ende());
        assertEquals(Ausloeser.Art.KOLLEGE, treffer("Kollegin x", 0).art());
    }

    @Test
    void grossUndKleinschreibung_gleichgueltig() {
        for (String s : new String[] {"HERR x", "herr x", "hErR x", "FRAU x", "PROF. x", "Dr. x", "dR. x"}) {
            assertNotNull(treffer(s, 0), s);
        }
    }

    @Test
    void ganzesWort_herrmannHerrschaftFrauenhoferKollegen_sindKeineAusloeser() {
        for (String s : new String[] {"Herrmann x", "Herrschaft x", "Frauenhofer x", "Kollegen x", "Herr_x",
                "Herr2", "Herr" + (char) 0x308 + " x", "Frauen x", "Kollegex"}) {
            assertNull(treffer(s, 0), s);
        }
    }

    @Test
    void kuerzel_mitPunkt_brauchenKeinWortendeAberDannEineLuecke() {
        Ausloeser.Treffer t = treffer("Hr.x", 0);
        assertNotNull(t, "das Kuerzel ist ein Ausloeser; die Luecke prueft der Erkenner");
        assertEquals(3, t.ende());
        assertNull(treffer("Hr x", 0), "ohne Punkt kein Kuerzel");
        assertNull(treffer("Pro. x", 0));
    }

    @Test
    void amTextende_undAnPosition_ohneAusloeser() {
        assertNotNull(treffer("Herr", 0));
        assertEquals(4, treffer("Herr", 0).ende());
        assertNull(treffer("Her", 0));
        assertNull(treffer("a Herr", 0));
        assertEquals(6, treffer("a Herr", 2).ende());
        assertNull(treffer((char) 0xC4 + "hr", 0), "kein Treffer fuer ein Nicht-ASCII-Zeichen");
    }

    @Test
    void rollenwoerter_ganzesWort_laengsterGewinnt_mehrwortMitMehrerenLeerzeichen() {
        Ausloeser.Treffer t = treffer("Melderin: x", 0);
        assertNotNull(t);
        assertEquals(8, t.ende());
        assertEquals(Ausloeser.Art.ROLLE, t.art());
        assertEquals(6, treffer("Melder: x", 0).ende());
        assertEquals(11, treffer("Assigned to: x", 0).ende());
        assertEquals(13, treffer("Assigned   to: x", 0).ende(), "mehrere U+0020 zwischen den Woertern");
        assertEquals(8, treffer("ASSIGNEE: x", 0).ende(), "Grossschreibung gleichgueltig");
        assertNull(treffer("Assigned: x", 0), "assigned allein ist kein Rollenwort");
        assertNull(treffer("Assigned\tto: x", 0), "ein Tabulator ersetzt das Leerzeichen nicht");
        for (String s : new String[] {"Melderliste: x", "Melder_x: y", "Melder2: y", "Reporters: x",
            "Callers: x"}) {
            assertNull(treffer(s, 0), s);
        }
    }

    @Test
    void signaturUndGruss_nurAmZeilenanfang_derLaengsteGewinnt() {
        assertNull(Ausloeser.laengster("Viele " + gruesse(), 0), "ohne Zeilenanfang kein Treffer");
        assertNull(Ausloeser.laengster("Hallo x", 0, false));
        Ausloeser.Treffer t = Ausloeser.laengster("Liebe " + gruesse() + " x", 0, true);
        assertEquals(Ausloeser.Art.SIGNATUR, t.art(), "liebe gruesse vor liebe");
        assertEquals(11, t.ende());
        assertEquals(Ausloeser.Art.GRUSS, Ausloeser.laengster("Liebe Anna,", 0, true).art());
        assertEquals(Ausloeser.Art.GRUSS, Ausloeser.laengster("Guten   Morgen Anna!", 0, true).art());
        assertEquals(Ausloeser.Art.SIGNATUR, Ausloeser.laengster("MfG x", 0, true).art());
        assertNull(Ausloeser.laengster("Hallox y", 0, true), "ganzes Wort");
        assertNull(Ausloeser.laengster("Hi_x y", 0, true), "Unterstrich ist ein Wortzeichen");
        assertNull(Ausloeser.laengster("Mit freundlichen Gr" + (char) 0xFC + (char) 0xDF + "e x", 0, true),
                "freundlichen Gruesse ist nicht die Formel (Grüßen)");
    }

    @Test
    void vonFormeln_ueberallImZeilenwort_iAMitUndOhneLeerzeichen() {
        assertEquals(Ausloeser.Art.VON, Ausloeser.laengster("gemeldet von x", 0).art());
        assertEquals(14, Ausloeser.laengster("im Auftrag von x", 0).ende(), "im auftrag von vor im auftrag");
        assertEquals(10, Ausloeser.laengster("im Auftrag x", 0).ende());
        assertEquals(5, Ausloeser.laengster("i. A. x", 0).ende());
        assertEquals(7, Ausloeser.laengster("i.   A. x", 0).ende(), "ein oder mehr Leerzeichen");
        assertEquals(4, Ausloeser.laengster("i.A. x", 0).ende());
        assertNull(Ausloeser.laengster("gemeldet vonAnna", 0), "vonAnna ist ein Wort");
        assertNull(Ausloeser.laengster("gemeldet\tvon x", 0), "Tabulator ersetzt das Leerzeichen nicht");
    }

    @Test
    void gegenderteRollenwoerter_nurVorDoppelpunktOderGleichheitszeichen() {
        for (String s : new String[] {"Melder/in: x", "Melder*in: x", "Melder:in: x", "Melder_in: x",
            "Melder(in): x", "Melder/in = x", "Ansprechpartner*in= x"}) {
            Ausloeser.Treffer t = Ausloeser.laengster(s, 0);
            assertNotNull(t, s);
            assertEquals(Ausloeser.Art.ROLLE, t.art());
            assertTrue(s.charAt(t.ende()) == ':' || s.charAt(t.ende()) == '=' || s.charAt(t.ende()) == ' ', s);
        }
        assertNull(Ausloeser.laengster("Melder_in x", 0), "ohne Doppelpunkt kein gegendertes Rollenwort");
        assertNull(Ausloeser.laengster("Melder_innen: x", 0), "nur die fuenf Endungen");
        assertEquals(6, Ausloeser.laengster("Melder*innen: x", 0).ende(), "das Wort allein; der Erkenner prueft");
    }

    private static String gruesse() {
        return "Gr" + (char) 0xFC + (char) 0xDF + "e";
    }

    @Test
    void iMitPunktUndScharfesSGross_passenNie() {
        assertNull(treffer("H" + (char) 0x130 + "rr", 0));
        assertNull(treffer("FRAU".replace('A', (char) 0x1E9E), 0));
    }
}
