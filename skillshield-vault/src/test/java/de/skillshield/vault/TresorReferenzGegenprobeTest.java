package de.skillshield.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.vault.TresorFormat.Ausgang;
import de.skillshield.vault.TresorFormat.Entschluesselt;
import de.skillshield.vault.TresorStrukturFaelle.GueltigerFall;
import java.util.Arrays;
import java.util.Map;
import java.util.Random;
import java.util.SortedMap;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/**
 * Gegenprobe Produkt gegen unabhaengige Referenz in beide Richtungen (tresor-grundlage T-3; AK-16, AK-38): Was das
 * Produkt schreibt, entschluesselt die Referenz ({@link ReferenzTresor}, direkte JDK-Aufrufe); was die Referenz
 * schreibt, entschluesselt das Produkt; der eingefrorene Formatvektor entsteht ueber den Einstieg mit vorgegebenem
 * Salt und vorgegebener Nonce byte-gleich. Meldungen nennen nur Fall-IDs.
 */
class TresorReferenzGegenprobeTest {

    private static boolean inhaltGleich(Map<String, byte[]> a, Map<String, byte[]> b) {
        if (a == null || b == null || !a.keySet().equals(b.keySet())) {
            return false;
        }
        for (Map.Entry<String, byte[]> e : a.entrySet()) {
            if (!Arrays.equals(e.getValue(), b.get(e.getKey()))) {
                return false;
            }
        }
        return true;
    }

    private static SortedMap<String, byte[]> inhalt() {
        byte[] zufall = new byte[500];
        new Random(11L).nextBytes(zufall);
        byte[] alle = new byte[256];
        for (int i = 0; i < alle.length; i++) {
            alle[i] = (byte) i;
        }
        SortedMap<String, byte[]> m = new TreeMap<>();
        m.put("probe", TresorTestdaten.formatDaten());
        m.put("leer", new byte[0]);
        m.put("zufall", zufall);
        m.put("alle-bytewerte", alle);
        return m;
    }

    // ---------------------------------------------------------------------------------- Produkt schreibt

    @Test
    void produktSchreibt_referenzEntschluesselt_mitStandardIterationen() {
        TresorProduktPruefling produkt = new TresorProduktPruefling();
        char[][] passwoerter = {TresorTestdaten.passwortA(), TresorTestdaten.passwortUmlaute(),
            TresorTestdaten.passwortMinimum(), TresorTestdaten.passwortMaximum()};
        for (int i = 0; i < passwoerter.length; i++) {
            byte[] datei = produkt.verschluesseln(passwoerter[i], inhalt());

            ReferenzTresor.Kopfwerte kopf = ReferenzTresor.pruefeStruktur(datei).orElseThrow();
            assertEquals(1_000_000L, kopf.iterationen(), "passwort-" + i);
            ReferenzTresor.Ergebnis e = new ReferenzTresor().entschluesseln(datei, passwoerter[i]);
            assertEquals(ReferenzTresor.Ausgang.OK, e.ausgang(), "passwort-" + i);
            assertTrue(inhaltGleich(inhalt(), e.eintraege()), "inhalt-passwort-" + i);
        }
    }

    @Test
    void produktSchreibt_referenzEntschluesselt_leerenTresorUndGroessteDatei() {
        TresorProduktPruefling produkt = new TresorProduktPruefling();
        byte[] leer = produkt.verschluesseln(TresorTestdaten.passwortA(), new TreeMap<>());
        assertEquals(64, leer.length);
        ReferenzTresor.Ergebnis e = new ReferenzTresor().entschluesseln(leer, TresorTestdaten.passwortA());
        assertEquals(ReferenzTresor.Ausgang.OK, e.ausgang());
        assertTrue(e.eintraege().isEmpty());

        GueltigerFall groesste = TresorStrukturFaelle.gueltigeFaelle().get(4);
        byte[] datei = produkt.verschluesseln(TresorTestdaten.passwortA(), groesste.eintraege());
        assertEquals(1_049_232, datei.length);
        ReferenzTresor.Ergebnis r = new ReferenzTresor().entschluesseln(datei, TresorTestdaten.passwortA());
        assertEquals(ReferenzTresor.Ausgang.OK, r.ausgang());
        assertTrue(inhaltGleich(groesste.eintraege(), r.eintraege()), "groesste-datei");
    }

    @Test
    void produktSchreibt_referenzMitFalschemPasswort_scheitertAnGcm() {
        byte[] datei = new TresorProduktPruefling().verschluesseln(TresorTestdaten.passwortA(), inhalt());

        ReferenzTresor.Ergebnis e = new ReferenzTresor().entschluesseln(datei, TresorTestdaten.passwortB());

        assertEquals(ReferenzTresor.Ausgang.PASSWORT_FALSCH_ODER_VERAENDERT, e.ausgang());
        assertTrue(e.eintraege().isEmpty());
    }

    // ---------------------------------------------------------------------------------- Referenz schreibt

    @Test
    void referenzSchreibt_produktEntschluesselt() {
        byte[][] dateien = {
            ReferenzTresor.bauen(TresorTestdaten.passwortA(), TresorTestdaten.formatSalt(),
                    TresorTestdaten.formatNonce(), 100_000, inhalt()),
            ReferenzTresor.bauenMitZufall(TresorTestdaten.passwortA(), 1_000_000L, inhalt()),
            ReferenzTresor.bauenMitZufall(TresorTestdaten.passwortUmlaute(), 150_000L, inhalt()),
            new ReferenzTresor().schreiben(TresorTestdaten.passwortC(), inhalt())};
        char[][] passwoerter = {TresorTestdaten.passwortA(), TresorTestdaten.passwortA(),
            TresorTestdaten.passwortUmlaute(), TresorTestdaten.passwortC()};
        for (int i = 0; i < dateien.length; i++) {
            Entschluesselt e = TresorFormat.entschluesseln(dateien[i], passwoerter[i]);

            assertEquals(Ausgang.OK, e.ausgang(), "datei-" + i);
            assertTrue(inhaltGleich(inhalt(), e.eintraege()), "inhalt-datei-" + i);
        }
    }

    @Test
    void referenzSchreibt_gueltigeGrenzfaelle_produktLiestSie() {
        for (GueltigerFall fall : TresorStrukturFaelle.gueltigeFaelle()) {
            Entschluesselt e = TresorFormat.entschluesseln(fall.datei(), TresorTestdaten.passwortA());

            assertEquals(Ausgang.OK, e.ausgang(), fall.id());
            assertTrue(inhaltGleich(fall.eintraege(), e.eintraege()), fall.id());
        }
    }

    @Test
    void referenzSchreibtMitNfc_produktEntsperrtMitDerZerlegtenForm() {
        SortedMap<String, byte[]> eintraege = new TreeMap<>();
        eintraege.put("umlaut", TresorTestdaten.hex("c3a4c3b6"));
        byte[] datei = ReferenzTresor.bauen(TresorTestdaten.passwortUmlaute(), TresorTestdaten.formatSalt(),
                TresorTestdaten.formatNonce(), 100_000, eintraege);

        Entschluesselt e = TresorFormat.entschluesseln(datei, TresorTestdaten.passwortUmlauteZerlegt());

        assertEquals(Ausgang.OK, e.ausgang());
        assertTrue(inhaltGleich(eintraege, e.eintraege()), "umlaut");
    }

    // ---------------------------------------------------------------------------------- Formatvektor

    @Test
    void formatvektor_dasProduktSchreibtIhnByteGleich_mit100000UndMitEinerMillion() {
        byte[] klartext = Eintraege.bauen(inhaltProbe());
        for (int iterationen : new int[] {100_000, 1_000_000}) {
            byte[] schluessel = Schluesselableitung.ableiten(TresorTestdaten.passwortA(),
                    TresorTestdaten.formatSalt(), iterationen);

            byte[] datei = TresorFormat.verschluesselnMitVorgaben(schluessel, TresorTestdaten.formatSalt(),
                    iterationen, TresorTestdaten.formatNonce(), klartext);

            byte[] erwartet = iterationen == 100_000 ? TresorTestdaten.formatvektor100k()
                    : TresorTestdaten.formatvektor1M();
            assertTrue(Arrays.equals(erwartet, datei), "formatvektor-" + iterationen);
        }
    }

    @Test
    void formatvektor_dieReferenzBautIhnEbenfallsByteGleich() {
        byte[] datei = ReferenzTresor.bauen(TresorTestdaten.passwortA(), TresorTestdaten.formatSalt(),
                TresorTestdaten.formatNonce(), 100_000, inhaltProbe());

        assertTrue(Arrays.equals(TresorTestdaten.formatvektor100k(), datei), "referenz-formatvektor");
    }

    private static SortedMap<String, byte[]> inhaltProbe() {
        SortedMap<String, byte[]> m = new TreeMap<>();
        m.put("probe", TresorTestdaten.formatDaten());
        return m;
    }
}
