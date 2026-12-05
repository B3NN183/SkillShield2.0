package de.skillshield.core.profil;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.BegriffeInhaltFaelle;
import de.skillshield.core.BegriffeInhaltMutationen;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Fuzz gegen die oeffentliche Schnittstelle von {@link EigeneBegriffe} (Plan eigene-begriffe T-3; Anforderung AK-8,
 * AK-9; Nachtrag zu T-2 Punkt 10): die Faelle mit Marke und die 10 000 Veraenderungen des Prueflaufs. Es gibt nie eine
 * Ausnahme, keine Pruefung dauert laenger als eine Sekunde, weder Ergebnis noch {@code toString()} noch Meldung
 * enthaelt die Marke oder einen Teil einer Zeile, und ein gueltiger Inhalt ergibt nie einen Erkenner mit Praefix,
 * Muster, Kontext oder Ausnahmewoertern (geprueft am Abschnitt, den der Profil-Pruefer aus denselben Bytes baut).
 */
class EigeneBegriffeFuzzTest {

    private static final long GRENZE_NANOS = 1_000_000_000L;
    private static final byte[] MARKE = EigeneBegriffeTestdaten.MARKE.getBytes(StandardCharsets.UTF_8);

    private static boolean enthaelt(String text, String teil) {
        return text.contains(teil);
    }

    /** Prueft einen Inhalt gegen alle Eigenschaften und liefert die Meldung des ersten Verstosses oder {@code null}. */
    private static String pruefe(byte[] inhalt) {
        long t0 = System.nanoTime();
        Optional<EigeneBegriffe> r;
        EigeneBegriffe.Grund g;
        try {
            r = EigeneBegriffe.lesen(inhalt);
            g = EigeneBegriffe.pruefen(inhalt);
        } catch (RuntimeException e) {
            return "Ausnahme " + e.getClass().getSimpleName();
        }
        if (System.nanoTime() - t0 > GRENZE_NANOS) {
            return "laenger als eine Sekunde";
        }
        if (r.isPresent() != (g == EigeneBegriffe.Grund.GUELTIG)) {
            return "lesen und pruefen widersprechen sich";
        }
        String marke = EigeneBegriffeTestdaten.MARKE;
        if (enthaelt(r.toString(), marke) || enthaelt(g.name(), marke)) {
            return "Marke in Ergebnis oder Grund";
        }
        if (r.isEmpty()) {
            return null;
        }
        EigeneBegriffe e = r.get();
        if (enthaelt(e.toString(), marke) || enthaelt(e.anzeigenamen().toString(), marke)) {
            return "Marke in toString";
        }
        if (!Arrays.equals(inhalt, e.inhalt())) {
            return "gueltig, aber nicht kanonisch";
        }
        // Einzige zulaessige Abweichung zum Profil-Pruefer: ein Wort mit weniger als drei Codepoints (aber drei
        // Einheiten). Jedes solche Wort wird durch ein Wort mit drei Codepoints ersetzt; dann muss der Profil-Pruefer
        // den Inhalt annehmen, und alle Pruefungen unten gelten auch fuer Inhalte mit kurzen Woertern.
        byte[] vergleich = inhalt;
        boolean kurz = false;
        for (EigeneBegriffe.Begriff b : e.begriffe()) {
            kurz |= b.wort().codePointCount(0, b.wort().length()) < 3;
        }
        if (kurz) {
            EigeneBegriffe stand = EigeneBegriffe.leer();
            try {
                for (EigeneBegriffe.Begriff b : e.begriffe()) {
                    String w = b.wort();
                    if (w.codePointCount(0, w.length()) < 3) {
                        w = w + "x";
                    }
                    stand = stand.mitBegriff(w, b.typ(), b.anzeige());
                }
            } catch (RuntimeException ex) {
                return "Ersatz des kurzen Wortes nicht moeglich";
            }
            vergleich = stand.inhalt();
        }
        ProfilZustand z = ProfilLeser.lesen(vergleich, "ab".repeat(32));
        if (z.art() != ProfilZustand.Art.GELADEN) {
            return "gueltig, Profil-Pruefer lehnt ab";
        }
        for (Abschnitt a : z.abschnitte()) {
            if (!a.praefixe().isEmpty() || !a.muster().isEmpty() || !a.kontext().isEmpty() || !a.ausser().isEmpty()
                    || a.konfidenz() != Abschnitt.SICHER || a.schreibweise() != Abschnitt.Schreibweise.EGAL) {
                return "Erkenner mit Praefix, Muster, Kontext oder anderer Stufe";
            }
        }
        if (e.begriffe().size() != z.eintraege() || e.erkenner().isPresent() != (z.eintraege() > 0)) {
            return "Zahl der Begriffe";
        }
        return null;
    }

    @Test
    void ak8_faelleMitMarke_keineMarkeKeinZeilenteilKeineAusnahme() {
        int mitMarke = 0;
        for (BegriffeInhaltFaelle.Fall f : BegriffeInhaltFaelle.faelle()) {
            String problem = pruefe(f.inhalt());
            assertTrue(problem == null, "Fall " + f.id() + ": " + problem);
            if (f.mitMarke()) {
                mitMarke++;
                assertTrue(EigeneBegriffe.lesen(f.inhalt()).isEmpty() == !f.gueltig(), "Gueltigkeit von " + f.id());
            }
        }
        assertTrue(mitMarke >= 20, "Faelle mit Marke: " + mitMarke);
    }

    @Test
    void ak9_zehntausendVeraenderungen_nieEineAusnahme_nieLaengerAlsEineSekunde_gueltigeSindKanonisch() {
        BegriffeInhaltMutationen.Lauf lauf = BegriffeInhaltMutationen.lauf();
        assertEquals(10_000, lauf.inhalte().size());
        List<String> probleme = new ArrayList<>();
        int gueltig = 0;
        for (int i = 0; i < lauf.inhalte().size(); i++) {
            byte[] inhalt = lauf.inhalte().get(i);
            String p = pruefe(inhalt);
            if (p != null) {
                probleme.add("Index " + i + ": " + p);
            }
            if (EigeneBegriffe.lesen(inhalt).isPresent()) {
                gueltig++;
            }
        }
        assertTrue(probleme.isEmpty(), "Probleme: " + probleme.size() + ", erste: "
                + probleme.subList(0, Math.min(10, probleme.size())));
        assertTrue(gueltig >= 1000 && gueltig <= 9000, "Zahl gueltiger Veraenderungen: " + gueltig);
    }

    @Test
    void ak9_mutationenMitMarkeImInhalt_keineMarkeInDenSichten() {
        // Ein Inhalt, der die Marke wirklich enthaelt (eine gueltige Zeile mit Marke im Wort) ist gueltig; keine Sicht
        // ausser den Begriffen selbst nennt sie.
        EigeneBegriffe e = EigeneBegriffe.leer().mitBegriff(EigeneBegriffeTestdaten.MARKE, "PROGRAMM", "Programm");
        byte[] inhalt = e.inhalt();
        assertTrue(Arrays.toString(inhalt).length() > 0 && enthaeltBytes(inhalt, MARKE), "Inhalt enthaelt Marke");
        assertTrue(pruefe(inhalt) == null, "gueltiger Inhalt mit Marke");
        // jedes abgeschnittene Praefix des Inhalts: keine Ausnahme, keine Marke in der Sicht
        for (int n = 0; n < inhalt.length; n++) {
            assertTrue(pruefe(Arrays.copyOf(inhalt, n)) == null, "Abschneiden bei " + n);
        }
    }

    @Test
    void kurzesWortMitWenigerAlsDreiCodepoints_wirdGeprueftUndErsetztVomProfilPrueferAngenommen() {
        String deseret = Character.toString(0x10428);
        EigeneBegriffe e = EigeneBegriffe.leer().mitBegriff(deseret + deseret, "PROGRAMM", "Programm")
                .mitBegriff("a" + deseret, "HOST", "Server").mitBegriff("Normalwort", "HOST", "Server");
        byte[] inhalt = e.inhalt();
        assertTrue(EigeneBegriffe.lesen(inhalt).isPresent(), "eigene Pruefung nimmt an");
        assertTrue(ProfilLeser.lesen(inhalt, "ab".repeat(32)).art() != ProfilZustand.Art.GELADEN,
                "Profil-Pruefer lehnt das kurze Wort ab");
        assertTrue(pruefe(inhalt) == null, "alle Eigenschaften gelten auch mit kurzen Woertern");
    }

    @Test
    void einzelnesErsatzzeichenOderNul_ergibtKlartextfreieAblehnung() {
        String marke = EigeneBegriffeTestdaten.MARKE;
        EigeneBegriffe stand = EigeneBegriffe.leer();
        for (int cp : new int[] {0xD800, 0xDBFF, 0xDC00, 0xDFFF, 0}) {
            String wort = marke + Character.toString((char) cp) + "x";
            IllegalArgumentException e = null;
            try {
                stand.mitBegriff(wort, "PROGRAMM", "Programm");
            } catch (IllegalArgumentException ex) {
                e = ex;
            }
            assertTrue(e != null, "nicht abgelehnt: " + cp);
            assertEquals("begriff", e.getMessage());
            assertFalse(e.toString().contains(marke), "Marke in der Ausnahme");
            String text = "Der " + wort + " startet.";
            EigeneBegriffe.Markierung m = EigeneBegriffe.pruefeMarkierung(text, 4, 4 + wort.length());
            assertEquals(Optional.of(EigeneBegriffe.Ablehnung.UNZULAESSIGES_ZEICHEN), m.ablehnung());
            assertFalse(m.toString().contains(marke), "Marke im toString der Markierung");
        }
    }

    private static boolean enthaeltBytes(byte[] heu, byte[] nadel) {
        outer:
        for (int i = 0; i + nadel.length <= heu.length; i++) {
            for (int j = 0; j < nadel.length; j++) {
                if (heu[i + j] != nadel[j]) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }
}
