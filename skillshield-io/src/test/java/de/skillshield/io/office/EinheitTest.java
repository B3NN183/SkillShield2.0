package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.export.Ersetzung;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * Tests von {@link Einheit} (datei-import-stufe1 T-4; D-20, D-21; AK-38, AK-39): die Verteilregel einer Ersetzung auf
 * die Segmente einer Einheit und die Trennstellen. Alle Daten sind erfunden.
 */
class EinheitTest {

    private static Einheit.Stueck seg(int ordinal, String text) {
        return Einheit.Stueck.ausSegment(new Segment(0, ordinal, false), text);
    }

    private static Einheit.Stueck trenn(String zeichen) {
        return Einheit.Stueck.ausTrennstelle(zeichen);
    }

    /** "Mail: ma" | "x@exa" | "mple.org ok" */
    private static Einheit dreiLaeufe() {
        return new Einheit(List.of(seg(0, "Mail: ma"), seg(1, "x@exa"), seg(2, "mple.org ok")));
    }

    private static Map<Integer, String> texte(Map<Segment, String> m) {
        Map<Integer, String> r = new LinkedHashMap<>();
        m.forEach((k, v) -> r.put(k.ordinal(), v));
        return r;
    }

    @Test
    void einSegmentKennteKeineNegativenWerte() {
        assertThrows(IllegalArgumentException.class, () -> new Segment(-1, 0, false));
        assertThrows(IllegalArgumentException.class, () -> new Segment(0, -1, true));
        assertEquals(new Segment(0, 0, true), new Segment(0, 0, true));
        assertFalse(new Segment(1, 2, false).equals(new Segment(1, 2, true)));
    }

    @Test
    void derTextIstDieVerkettungUndKennteineZeilenumbrueche() {
        assertEquals("Mail: max@example.org ok", dreiLaeufe().text());
        assertEquals(3, dreiLaeufe().segmente().size());
        assertThrows(IllegalArgumentException.class, () -> seg(0, "a\nb"));
        assertFalse(dreiLaeufe().toString().contains("Mail"));
        assertFalse(seg(0, "geheim").toString().contains("geheim"));
    }

    @Test
    void eineErsetzungInEinemSegmentAendertNurDiesesSegment() throws DateiAbgelehnt {
        Map<Segment, String> m = dreiLaeufe().verteilen(List.of(new Ersetzung(0, 4, "[W]")));
        assertEquals(Map.of(0, "[W]: ma"), texte(m));
    }

    @Test
    void einFundUeberDreiLaeufeStehtImLaufMitDemAnfangDieAnderenVerlierenNurIhreZeichen() throws DateiAbgelehnt {
        // "max@example.org" liegt in den Zeichen 6 bis 21 und reicht ueber alle drei Laeufe
        Einheit e = dreiLaeufe();
        int start = e.text().indexOf("max@");
        int ende = start + "max@example.org".length();
        Map<Segment, String> m = e.verteilen(List.of(new Ersetzung(start, ende, "[EMAIL_1]")));
        assertEquals(Map.of(0, "Mail: [EMAIL_1]", 1, "", 2, " ok"), texte(m));
        // jedes Segment bleibt erhalten, auch das leere
        assertEquals(3, m.size());
    }

    @Test
    void beginntDerFundAmAnfangEinesLaufsGehoertErDiesemLauf() throws DateiAbgelehnt {
        Einheit e = dreiLaeufe();
        int start = "Mail: ma".length();
        Map<Segment, String> m = e.verteilen(List.of(new Ersetzung(start, start + 5, "[X]")));
        assertEquals(Map.of(1, "[X]"), texte(m));
        // Ende genau an der Grenze
        Map<Segment, String> n = e.verteilen(List.of(new Ersetzung(0, "Mail: ma".length(), "[Y]")));
        assertEquals(Map.of(0, "[Y]"), texte(n));
    }

    @Test
    void zweiErsetzungenInVerschiedenenUndInDemselbenLauf() throws DateiAbgelehnt {
        Einheit e = dreiLaeufe();
        Map<Segment, String> m = e.verteilen(List.of(new Ersetzung(0, 4, "[A]"), new Ersetzung(11, 18, "[B]")));
        assertEquals(Map.of(0, "[A]: ma", 1, "x@e[B]", 2, "org ok"), texte(m));
        Map<Segment, String> n = e.verteilen(List.of(new Ersetzung(0, 4, "[A]"), new Ersetzung(6, 8, "[C]")));
        assertEquals(Map.of(0, "[A]: [C]"), texte(n));
    }

    @Test
    void ersetzungenAnEinheitenAnfangUndEnde() throws DateiAbgelehnt {
        Einheit e = dreiLaeufe();
        int n = e.text().length();
        assertEquals(Map.of(2, "mple.org [Z]"), texte(e.verteilen(List.of(new Ersetzung(n - 2, n, "[Z]")))));
        assertEquals(Map.of(), texte(e.verteilen(List.of())));
    }

    @Test
    void trennstellenSindNichtErsetzbar_M15MitZahl() {
        Einheit e = new Einheit(List.of(seg(0, "ab"), trenn("\u000B"), seg(1, "cd"), trenn("\t"), seg(2, "ef")));
        assertEquals("ab\u000Bcd\tef", e.text());
        assertEquals(3, e.segmente().size());
        assertTrue(e.ersetzbar(0, 2));
        assertTrue(e.ersetzbar(3, 5));
        assertTrue(e.ersetzbar(6, 8));
        assertFalse(e.ersetzbar(1, 3), "reicht an die Trennstelle");
        assertFalse(e.ersetzbar(2, 3), "ist die Trennstelle");
        assertFalse(e.ersetzbar(0, 8), "enthaelt Trennstellen");
        assertFalse(e.ersetzbar(5, 7));
        DateiAbgelehnt a = OfficeTestHilfe.abgelehnt(() -> e.verteilen(List.of(new Ersetzung(1, 4, "x"))));
        assertEquals(Ablehnung.NICHT_ERSETZBAR, a.grund());
        assertEquals(1, a.zahl());
        OfficeTestHilfe.ohneSpur(a);
    }

    @Test
    void ersetzbarPrueftAuchDieGrenzenDerEinheit() {
        Einheit e = dreiLaeufe();
        assertFalse(e.ersetzbar(-1, 3));
        assertFalse(e.ersetzbar(3, 3));
        assertFalse(e.ersetzbar(4, 3));
        assertFalse(e.ersetzbar(0, e.text().length() + 1));
        assertTrue(e.ersetzbar(0, e.text().length()));
    }

    @Test
    void ungueltigeBereicheSindM17() {
        Einheit e = dreiLaeufe();
        for (List<Ersetzung> falsch : List.of(List.of(new Ersetzung(5, 9, "x"), new Ersetzung(7, 12, "y")),
                List.of(new Ersetzung(5, 9, "x"), new Ersetzung(3, 4, "y")), List.of(new Ersetzung(2, 2, "x")),
                List.of(new Ersetzung(20, 99, "x")))) {
            assertEquals(Ablehnung.NICHT_GESPEICHERT, OfficeTestHilfe.abgelehnt(() -> e.verteilen(falsch)).grund());
        }
    }

    @Test
    void eineLeereEinheitOhneStueckeUndEineMitLeeremSegmentSindErlaubt() throws DateiAbgelehnt {
        assertEquals("", new Einheit(List.of()).text());
        Einheit e = new Einheit(List.of(seg(0, ""), seg(1, "abc"), seg(2, "")));
        assertEquals(Map.of(1, "X"), texte(e.verteilen(List.of(new Ersetzung(0, 3, "X")))));
    }

    @Test
    void zufallsprobe_dasErgebnisAufEinenTextAngewandtGleichtDemTextDerErsetztenSegmente() throws DateiAbgelehnt {
        Random zufall = new Random(20261212L);
        for (int lauf = 0; lauf < 3000; lauf++) {
            List<Einheit.Stueck> stuecke = new ArrayList<>();
            int n = 1 + zufall.nextInt(7);
            for (int i = 0; i < n; i++) {
                if (i > 0 && zufall.nextInt(5) == 0) {
                    stuecke.add(trenn("\t"));
                }
                StringBuilder sb = new StringBuilder();
                int len = zufall.nextInt(7);
                for (int k = 0; k < len; k++) {
                    sb.append((char) ('a' + zufall.nextInt(26)));
                }
                stuecke.add(seg(i, sb.toString()));
            }
            Einheit e = new Einheit(stuecke);
            String text = e.text();
            List<Ersetzung> liste = new ArrayList<>();
            int pos = 0;
            while (pos < text.length() && liste.size() < 4) {
                int start = pos + zufall.nextInt(4);
                int ende = start + 1 + zufall.nextInt(5);
                if (ende > text.length()) {
                    break;
                }
                if (e.ersetzbar(start, ende)) {
                    liste.add(new Ersetzung(start, ende, "[" + (char) ('A' + liste.size()) + "]"));
                    pos = ende;
                } else {
                    pos = start + 1;
                }
            }
            StringBuilder erwartet = new StringBuilder();
            int cursor = 0;
            for (Ersetzung r : liste) {
                erwartet.append(text, cursor, r.start()).append(r.neu());
                cursor = r.ende();
            }
            erwartet.append(text.substring(cursor));
            Map<Segment, String> neu = e.verteilen(liste);
            StringBuilder zusammen = new StringBuilder();
            for (Einheit.Stueck s : stuecke) {
                if (s.trennstelle()) {
                    zusammen.append(s.text());
                } else {
                    zusammen.append(neu.getOrDefault(s.segment(), s.text()));
                }
            }
            assertEquals(erwartet.toString(), zusammen.toString(), "Lauf " + lauf);
        }
    }

    // ------------------------------------------------------------------ Erweitert durch datei-import-stufe1 T-6

    @Test
    void einUmbruchImSegmentTextErscheintAlsU000BUndIstEineTrennstelle() {
        Einheit.Stueck s = Einheit.Stueck.ausSegmentMitUmbruechen(new Segment(0, 0, false), "eins\nzwei drei");
        Einheit e = new Einheit(List.of(s));

        assertEquals("eins\u000Bzwei drei", e.text());
        assertTrue(s.umbruch());
        assertTrue(e.ersetzbar(0, 4));
        assertTrue(e.ersetzbar(5, 14));
        assertFalse(e.ersetzbar(3, 6), "ueber den Umbruch");
        assertFalse(e.ersetzbar(4, 5), "der Umbruch selbst");
    }

    @Test
    void beimVerteilenWirdDerUmbruchWiederZumZeilenumbruch() throws Exception {
        Einheit e = new Einheit(List.of(Einheit.Stueck.ausSegmentMitUmbruechen(new Segment(0, 7, false),
                "Mail a@example.org\nStatus offen")));

        Map<Segment, String> neu = e.verteilen(List.of(new Ersetzung(5, 18, "[[EMAIL_1]]")));

        assertEquals("Mail [[EMAIL_1]]\nStatus offen", neu.get(new Segment(0, 7, false)));
        assertFalse(neu.get(new Segment(0, 7, false)).contains("\u000B"));
    }

    @Test
    void einSegmentOhneUmbruchKennzeichenBehaeltDieAltenEigenschaften() {
        // Erweitert durch datei-import-stufe1 T-7: der Zwei-Parameter-Konstruktor entfaellt, die Pruefungen bleiben
        Einheit.Stueck alt = Einheit.Stueck.ausSegment(new Segment(0, 0, false), "text");
        assertFalse(alt.umbruch());
        assertEquals(alt, new Einheit.Stueck(new Segment(0, 0, false), "text", false));
        assertThrows(IllegalArgumentException.class, () -> Einheit.Stueck.ausSegment(new Segment(0, 0, false), "a\nb"));
    }
}
