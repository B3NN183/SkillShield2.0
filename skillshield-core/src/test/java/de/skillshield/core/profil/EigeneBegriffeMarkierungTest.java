package de.skillshield.core.profil;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.profil.EigeneBegriffe.Ablehnung;
import de.skillshield.core.profil.EigeneBegriffe.Markierung;
import de.skillshield.core.profil.EigeneBegriffeTestdaten.Eintrag;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Begriffsregel und Markierung (Plan eigene-begriffe T-3; Anforderung AK-17 bis AK-20, AK-47, Grenze G-4): gueltige
 * und abgelehnte Markierungen, Wortteile, neue Woerter gegen den Stand, Bereichsfehler. Die Faelle des eingefrorenen
 * Katalogs laufen im Pruefstand ({@code produkt_katalog_markierungUndBereichsfehler}); hier stehen die Faelle der
 * Anforderung als eigene, lesbare Tests. Vergleiche von Woertern laufen als {@code assertTrue(equals, Fall-ID)}.
 */
class EigeneBegriffeMarkierungTest {

    private static final String OE = Character.toString(0xF6);
    private static final String SZ = Character.toString(0xDF);
    private static final String DESERET = Character.toString(0x10428);

    /** Markiert {@code teil} (erstes Vorkommen) im Text {@code vorn + teil + hinten}. */
    private static Markierung markiere(String vorn, String teil, String hinten) {
        String text = vorn + teil + hinten;
        return EigeneBegriffe.pruefeMarkierung(text, vorn.length(), vorn.length() + teil.length());
    }

    private static void angenommen(String id, String vorn, String teil, String hinten, String erwartet) {
        String text = vorn + teil + hinten;
        Markierung m = EigeneBegriffe.pruefeMarkierung(text, vorn.length(), vorn.length() + teil.length());
        assertTrue(m.ablehnung().isEmpty(), "abgelehnt: " + id);
        assertTrue(text.substring(m.start(), m.ende()).equals(erwartet), "Bereich in " + id);
    }

    private static void abgelehnt(String id, String vorn, String teil, String hinten, Ablehnung soll) {
        Markierung m = markiere(vorn, teil, hinten);
        assertEquals(Optional.of(soll), m.ablehnung(), id);
    }

    // ------------------------------------------------------------------ AK-17 gueltig

    @Test
    void ak17_gueltigeBegriffe() {
        angenommen("A1", "Seit ", "ArvisPro", " kaputt", "ArvisPro");
        angenommen("A2", "Der ", "SRV-APP07", " antwortet nicht", "SRV-APP07");
        angenommen("A3", "Konto ", "svc_abr_export", ".", "svc_abr_export");
        angenommen("A4", "", "Abc", "", "Abc");
        angenommen("A5", "Die ", "Gr" + OE + SZ + "enordnung", " passt", "Gr" + OE + SZ + "enordnung");
        String lang = "a" + "b".repeat(127);
        angenommen("A6", "Wort ", lang, " Ende", lang);
        // Leerraum und Zeilenumbruch um die Markierung werden abgeschnitten
        angenommen("A7", "Der", " ArvisPro\n", "x?", "ArvisPro");
        angenommen("A8", "Der\n", "\tArvisPro \r\n", "x", "ArvisPro");
    }

    @Test
    void ak17_bindestrichAmTextrandImLaufStoertNicht() {
        // -ArvisPro im Text: der Erkenner liest dort ArvisPro, also ist die Markierung ein ganzes Wort
        angenommen("B1", "x -", "ArvisPro", " y", "ArvisPro");
        angenommen("B2", "x ", "ArvisPro", "- y", "ArvisPro");
        angenommen("B3", "x --", "ArvisPro", "-- y", "ArvisPro");
    }

    @Test
    void langeBindestrichLaeufeNebenDerMarkierung_gleicheEntscheidungWieDieReferenz() {
        String strich = "-".repeat(300);
        // nur Bindestriche neben der Markierung (mehr als 256): der Erkenner liest dort das Wort, also angenommen
        String nurStriche = "x " + strich + "ArvisPro" + strich + " y";
        String links = nurStriche.substring(0, 2 + 300 + 8);
        Markierung a = EigeneBegriffe.pruefeMarkierung(nurStriche, 2 + 300, 2 + 300 + 8);
        assertTrue(a.ablehnung().isEmpty(), "nur Bindestriche: angenommen");
        assertEquals(8, a.ende() - a.start());
        // Bindestriche und danach ein Buchstabe: Wortteil, links wie rechts
        String linksBuchstabe = "a" + strich + "ArvisPro";
        Markierung b = EigeneBegriffe.pruefeMarkierung(linksBuchstabe, 301, 309);
        assertEquals(Optional.of(Ablehnung.WORTTEIL), b.ablehnung());
        String rechtsBuchstabe = "ArvisPro" + strich + "b";
        Markierung c = EigeneBegriffe.pruefeMarkierung(rechtsBuchstabe, 0, 8);
        assertEquals(Optional.of(Ablehnung.WORTTEIL), c.ablehnung());
        // Produkt und Referenz entscheiden gleich
        Object[][] faelle = {{nurStriche, 302, 310}, {linksBuchstabe, 301, 309}, {rechtsBuchstabe, 0, 8},
            {links, 302, 310}};
        for (int i = 0; i < faelle.length; i++) {
            String text = (String) faelle[i][0];
            int s = (Integer) faelle[i][1];
            int e = (Integer) faelle[i][2];
            Markierung produkt = EigeneBegriffe.pruefeMarkierung(text, s, e);
            de.skillshield.core.BegriffePruefstand.Markierung referenz =
                    de.skillshield.core.BegriffePruefstand.REFERENZ_MARKIERUNG.pruefe(text, s, e);
            assertEquals(referenz.start(), produkt.start(), "Beginn in Fall " + i);
            assertEquals(referenz.ende(), produkt.ende(), "Ende in Fall " + i);
            assertEquals(referenz.ablehnung() == null ? "keine" : referenz.ablehnung().name(),
                    produkt.ablehnung().map(Enum::name).orElse("keine"), "Ablehnung in Fall " + i);
        }
    }

    // ------------------------------------------------------------------ AK-18 abgelehnt

    @Test
    void ak18_zuKurzUndZuLang() {
        abgelehnt("K1", "Der ", "Ab", " x", Ablehnung.ZU_KURZ);
        abgelehnt("K2", "Der ", "a", " x", Ablehnung.ZU_KURZ);
        abgelehnt("K3", "Der ", "a".repeat(129), " x", Ablehnung.ZU_LANG);
    }

    @Test
    void ak18_laengeZaehltUtf16Einheiten_zweiZeichenAusserhalbDerGrundebeneSindLangGenug() {
        // vier Einheiten (Fall M-21 des Pruefstands) und drei Einheiten mit nur zwei Codepoints: angenommen
        angenommen("L1", "Das ", DESERET + DESERET, " x", DESERET + DESERET);
        angenommen("L2", "Das ", "a" + DESERET, " x", "a" + DESERET);
        EigeneBegriffe stand = EigeneBegriffe.leer().mitBegriff("a" + DESERET, "BEGRIFF", "Sonstiger Begriff");
        assertEquals(1, stand.anzahl());
        assertEquals(1, EigeneBegriffe.lesen(stand.inhalt()).orElseThrow().anzahl());
        assertEquals(1, stand.erkenner().orElseThrow().detect("Das a" + DESERET + " x").size());
    }

    @Test
    void ak18_mehrereWoerterUndUnzulaessigeZeichen() {
        abgelehnt("W1", "Der ", "Arvis Pro", " x", Ablehnung.MEHRERE_WOERTER);
        abgelehnt("W2", "", "Version 4", "", Ablehnung.MEHRERE_WOERTER);
        abgelehnt("W3", "Der ", "Arvis\nPro", " x", Ablehnung.MEHRERE_WOERTER);
        for (String z : new String[] {".", "/", "\\", ":", "\"", ",", "(", Character.toString(1), "!"}) {
            abgelehnt("Z-" + z.codePointAt(0), "Der ", "Arvis" + z + "Pro", " x", Ablehnung.UNZULAESSIGES_ZEICHEN);
        }
        abgelehnt("Z-exe", "Der ", "ArvisPro.exe", " x", Ablehnung.UNZULAESSIGES_ZEICHEN);
    }

    @Test
    void ak18_keinBuchstabeUndBindestrichAmRand() {
        abgelehnt("N1", "Nr ", "48213", " x", Ablehnung.KEIN_BUCHSTABE);
        abgelehnt("N2", "Jahr ", "2026", " x", Ablehnung.KEIN_BUCHSTABE);
        abgelehnt("N3", "Trenner ", "---", " x", Ablehnung.KEIN_BUCHSTABE);
        abgelehnt("N4", "Trenner ", "___", " x", Ablehnung.KEIN_BUCHSTABE);
        abgelehnt("R1", "Der ", "-ArvisPro", " x", Ablehnung.BINDESTRICH_AM_RAND);
        abgelehnt("R2", "Der ", "ArvisPro-", " x", Ablehnung.BINDESTRICH_AM_RAND);
    }

    @Test
    void ak18_wortteile() {
        abgelehnt("T1", "Der ", "Arvis", "Pro x", Ablehnung.WORTTEIL);
        abgelehnt("T2", "Der ", "ArvisPro", "-Server x", Ablehnung.WORTTEIL);
        abgelehnt("T3", "Der My", "Pro", " x", Ablehnung.WORTTEIL);
        abgelehnt("T4", "", "ArvisPro", "2", Ablehnung.WORTTEIL);
        abgelehnt("T5", "", "ArvisPro", "_x", Ablehnung.WORTTEIL);
        abgelehnt("T6", "x_", "ArvisPro", "", Ablehnung.WORTTEIL);
        // Leerraum um einen Wortteil: der abgeschnittene Bereich zaehlt
        abgelehnt("T7", "Der ", " Arvis", "Pro", Ablehnung.WORTTEIL);
    }

    @Test
    void ak18_leereMarkierung_hatDenBereichNachDemAbschneiden() {
        Markierung leer = EigeneBegriffe.pruefeMarkierung("Der   x", 3, 5);
        assertEquals(Optional.of(Ablehnung.LEER), leer.ablehnung());
        Markierung nichts = EigeneBegriffe.pruefeMarkierung("Der x", 2, 2);
        assertEquals(Optional.of(Ablehnung.LEER), nichts.ablehnung());
        assertEquals(Optional.of(Ablehnung.LEER), EigeneBegriffe.pruefeMarkierung("", 0, 0).ablehnung());
    }

    @Test
    void markierungImWortEinesTextesMitAlterGrenze_abgeschnittenerBereichStehtImErgebnis() {
        Markierung m = EigeneBegriffe.pruefeMarkierung("Der  ArvisPro  x", 3, 14);
        assertEquals(5, m.start());
        assertEquals(13, m.ende());
        assertTrue(m.ablehnung().isEmpty(), "angenommen");
    }

    // ------------------------------------------------------------------ Bereichsfehler und toString

    @Test
    void bereichsfehler_nullUndAusserhalb_meldungOhneText() {
        NullPointerException npe = assertThrows(NullPointerException.class,
                () -> EigeneBegriffe.pruefeMarkierung(null, 0, 1));
        assertEquals("text", npe.getMessage());
        String text = EigeneBegriffeTestdaten.MARKE + " Text";
        int[][] bereiche = {{-1, 3}, {0, text.length() + 1}, {5, 3}, {text.length() + 1, text.length() + 2}};
        for (int[] b : bereiche) {
            IndexOutOfBoundsException e = assertThrows(IndexOutOfBoundsException.class,
                    () -> EigeneBegriffe.pruefeMarkierung(text, b[0], b[1]));
            assertFalse(e.getMessage().contains(EigeneBegriffeTestdaten.MARKE), "Marke in der Meldung");
        }
    }

    @Test
    void toStringDerMarkierung_nenntNurZahlenUndKonstante_auchBeiMarkeImText() {
        String text = "Der " + EigeneBegriffeTestdaten.MARKE + " startet.";
        Markierung m = EigeneBegriffe.pruefeMarkierung(text, 4, 4 + EigeneBegriffeTestdaten.MARKE.length());
        assertTrue(m.ablehnung().isEmpty(), "Marke ist ein gueltiger Begriff");
        assertFalse(m.toString().contains(EigeneBegriffeTestdaten.MARKE), "Marke im toString");
        assertEquals("Markierung[start=4, ende=18, ablehnung=keine]", m.toString());
        Markierung mehr = EigeneBegriffe.pruefeMarkierung(text, 0, text.length());
        assertEquals("Markierung[start=0, ende=" + text.length() + ", ablehnung=MEHRERE_WOERTER]", mehr.toString());
    }

    // ------------------------------------------------------------------ AK-19, AK-20

    @Test
    void ak19_bereitsGemerkt_gleichgueltigGrossKleinUndArt() {
        EigeneBegriffe stand = EigeneBegriffe.leer().mitBegriff("ArvisPro", "PROGRAMM", "Programm");
        for (String w : new String[] {"ArvisPro", "arvispro", "ARVISPRO", "aRVISpRO"}) {
            assertEquals(Optional.of(Ablehnung.BEREITS_GEMERKT), stand.pruefeNeu(w), "gemerkt: " + w.length());
            assertThrows(IllegalArgumentException.class, () -> stand.mitBegriff(w, "HOST", "Server"));
        }
        assertTrue(stand.pruefeNeu("ArvisPro2").isEmpty(), "anderes Wort");
        assertEquals(1, stand.anzahl());
    }

    @Test
    void ak20_grenze500_dieFuenfhundertersteWirdAbgelehnt_gemerktGehtVorGrenze() {
        List<Eintrag> alle = EigeneBegriffeTestdaten.satz500OhneTicketwoerter();
        EigeneBegriffe stand = EigeneBegriffe.leer();
        for (int i = 0; i < 499; i++) {
            stand = stand.mitBegriff(alle.get(i).wort(), alle.get(i).art().typ(), alle.get(i).art().anzeige());
        }
        assertTrue(stand.pruefeNeu("Tulpenfeld").isEmpty(), "bei 499 ist noch Platz");
        stand = stand.mitBegriff(alle.get(499).wort(), alle.get(499).art().typ(), alle.get(499).art().anzeige());
        assertEquals(500, stand.anzahl());
        assertEquals(Optional.of(Ablehnung.GRENZE_ERREICHT), stand.pruefeNeu("Tulpenfeld"));
        assertEquals(Optional.of(Ablehnung.BEREITS_GEMERKT), stand.pruefeNeu(alle.get(0).wort()));
        EigeneBegriffe voll = stand;
        assertThrows(IllegalArgumentException.class, () -> voll.mitBegriff("Tulpenfeld", "PROGRAMM", "Programm"));
        List<String> wort = new ArrayList<>();
        voll.begriffe().forEach(b -> wort.add(b.wort()));
        assertEquals(500, wort.size());
    }

    @Test
    void katalog_markierungenBereichsfehlerUndNeueWoerter_mitFallIds() {
        assertEquals(List.of(), de.skillshield.core.BegriffePruefstand.markierungAbweichungen(
                EigeneBegriffeBruecke.markierungsPruefer()));
        assertEquals(List.of(), de.skillshield.core.BegriffePruefstand.bereichsfehlerAbweichungen(
                EigeneBegriffeBruecke.markierungsPruefer()));
        assertEquals(List.of(), de.skillshield.core.BegriffePruefstand.neuAbweichungen(
                EigeneBegriffeBruecke.neuPruefer()));
    }

    // ------------------------------------------------------------------ AK-47, G-4

    @Test
    void ak47_einAlltagsbegriffWirdOhneRueckfrageAngenommen() {
        Markierung m = markiere("Der ", "Export", " lief");
        assertTrue(m.ablehnung().isEmpty(), "Export angenommen");
        EigeneBegriffe stand = EigeneBegriffe.leer().mitBegriff("Export", "BEGRIFF", "Sonstiger Begriff");
        assertEquals(1, stand.anzahl());
    }
}
