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
        // Anrede: h f d p k; Rollenwoerter (T-4): m a b e k r c
        for (char c : "hHfFdDpPkKmMaAbBeErRcC".toCharArray()) {
            assertTrue(Ausloeser.kannBeginnen(c), "Anfang " + (int) c);
        }
        for (char c : "zZ0 .:gGxX".toCharArray()) {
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
    void iMitPunktUndScharfesSGross_passenNie() {
        assertNull(treffer("H" + (char) 0x130 + "rr", 0));
        assertNull(treffer("FRAU".replace('A', (char) 0x1E9E), 0));
    }
}
