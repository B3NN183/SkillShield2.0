package de.skillshield.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.text.Normalizer;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

/**
 * Die einzige Ableitungsstelle (tresor-grundlage T-3; D-2, D-5, D-11, AK-4 Teil NFC, AK-19). Pruefungen gegen die
 * Referenz (direkter JDK-Aufruf und langsame Nachrechnung ueber Mac), NFC, Grenzfaelle und den Zaehler. Meldungen
 * nennen nur Fall-IDs, nie Passwoerter oder Schluessel; Schluessel werden nicht mit assertArrayEquals verglichen.
 */
class SchluesselableitungTest {

    private static byte[] salt() {
        return TresorTestdaten.formatSalt();
    }

    @Test
    void nfcUndNfd_ergebenDenselbenSchluessel() {
        byte[] nfc = Schluesselableitung.ableiten(TresorTestdaten.passwortUmlaute(), salt(), 100_000);
        byte[] nfd = Schluesselableitung.ableiten(TresorTestdaten.passwortUmlauteZerlegt(), salt(), 100_000);

        assertEquals(32, nfc.length);
        assertTrue(Arrays.equals(nfc, nfd), "nfc-gleich-nfd");
        assertFalse(Arrays.equals(TresorTestdaten.passwortUmlaute(), TresorTestdaten.passwortUmlauteZerlegt()),
                "die Eingaben selbst sind verschieden");
    }

    private static char[] aus(int... codepoints) {
        StringBuilder b = new StringBuilder("Pass-Probe-");
        for (int cp : codepoints) {
            b.appendCodePoint(cp);
        }
        return b.toString().toCharArray();
    }

    @Test
    void passwortNurAusZeichenUnterU0300_ergibtDenSchluesselDerReferenz() {
        // ASCII, Umlaute und scharfes S als Einzelzeichen, andere westeuropaeische Buchstaben
        char[][] passwoerter = {TresorTestdaten.passwortA(), TresorTestdaten.passwortMinimum(),
            aus(0xFC, 0xF6, 0xE4, 0xDF, 0xC4, 0xD6, 0xDC, 0xE9, 0xE8, 0xF1, 0xE5, 0xF8, 0x2FF)};
        for (int i = 0; i < passwoerter.length; i++) {
            byte[] produkt = Schluesselableitung.ableiten(passwoerter[i], salt(), 100_000);

            assertTrue(Arrays.equals(ReferenzTresor.schluessel(passwoerter[i], salt(), 100_000L), produkt),
                    "unter-u0300-" + i);
        }
    }

    @Test
    void passwortMitZeichenAbU0300_ergibtInNfcUndNfdDenSchluesselDerReferenz() {
        char[][] nfc = {aus(0x20AC), aus(0x3B1, 0x3B2), aus(0x416, 0x44F), aus(0x1F512), aus(0xFC, 0x20AC)};
        for (int i = 0; i < nfc.length; i++) {
            String zerlegt = Normalizer.normalize(new String(nfc[i]), Normalizer.Form.NFD);
            byte[] erwartet = ReferenzTresor.schluessel(nfc[i], salt(), 100_000L);

            assertTrue(Arrays.equals(erwartet, Schluesselableitung.ableiten(nfc[i], salt(), 100_000)),
                    "nfc-" + i);
            assertTrue(Arrays.equals(erwartet, Schluesselableitung.ableiten(zerlegt.toCharArray(), salt(), 100_000)),
                    "nfd-" + i);
        }
        // ein einzelnes kombinierendes Zeichen (Trema) hinter einem Buchstaben
        char[] u = aus('u', 0x308);
        assertTrue(Arrays.equals(ReferenzTresor.schluessel(u, salt(), 100_000L),
                Schluesselableitung.ableiten(u, salt(), 100_000)), "u-trema");
    }

    @Test
    void jedesZeichenUnterU0300_istBereitsInNfc_dieVorpruefungIstDamitRichtig() {
        for (int c = 0; c < 0x300; c++) {
            String zeichen = Character.toString(c);

            assertTrue(Normalizer.isNormalized(zeichen, Normalizer.Form.NFC), "zeichen-" + c);
        }
        // ein NFC-Zeichen kann mit einem anderen Zeichen unter U+0300 nur zusammengesetzt werden, wenn das zweite
        // ein kombinierendes Zeichen ist; solche gibt es unter U+0300 nicht: alle Paare bleiben unveraendert
        for (int a = 0; a < 0x300; a++) {
            for (int b = 0; b < 0x300; b++) {
                String paar = Character.toString(a) + Character.toString(b);

                assertTrue(Normalizer.isNormalized(paar, Normalizer.Form.NFC), "paar-" + a + "-" + b);
            }
        }
    }

    @Test
    void schluessel_stimmtMitDerReferenzUeberein_direkterAufrufUndLangsameNachrechnung() {
        char[] passwort = TresorTestdaten.passwortUmlaute();

        byte[] produkt = Schluesselableitung.ableiten(passwort, salt(), 100_000);

        assertTrue(Arrays.equals(ReferenzTresor.schluessel(passwort, salt(), 100_000L), produkt), "jdk-referenz");
        assertTrue(Arrays.equals(ReferenzTresor.schluesselLangsam(passwort, salt(), 100_000L), produkt),
                "mac-nachrechnung");
    }

    @Test
    void schluessel_mitEinerMillionIterationen_stimmtMitDerReferenzUeberein() {
        byte[] produkt = Schluesselableitung.ableiten(TresorTestdaten.passwortA(), salt(), 1_000_000);

        assertTrue(Arrays.equals(ReferenzTresor.schluessel(TresorTestdaten.passwortA(), salt(), 1_000_000L),
                produkt), "eine-million");
    }

    @Test
    void andereEingaben_ergebenAndereSchluessel() {
        byte[] basis = Schluesselableitung.ableiten(TresorTestdaten.passwortA(), salt(), 100_000);
        byte[] anderesPasswort = Schluesselableitung.ableiten(TresorTestdaten.passwortB(), salt(), 100_000);
        byte[] andererSalt = Schluesselableitung.ableiten(TresorTestdaten.passwortA(), new byte[16], 100_000);
        byte[] andereIteration = Schluesselableitung.ableiten(TresorTestdaten.passwortA(), salt(), 100_001);

        assertFalse(Arrays.equals(basis, anderesPasswort), "passwort");
        assertFalse(Arrays.equals(basis, andererSalt), "salt");
        assertFalse(Arrays.equals(basis, andereIteration), "iterationen");
    }

    @Test
    void ableiten_veraendertDasPasswortfeldNicht_undGibtNeueSchluesselbytesHeraus() {
        char[] passwort = TresorTestdaten.passwortUmlauteZerlegt();
        char[] kopie = passwort.clone();

        byte[] eins = Schluesselableitung.ableiten(passwort, salt(), 100_000);
        eins[0] ^= 1;
        byte[] zwei = Schluesselableitung.ableiten(passwort, salt(), 100_000);

        assertTrue(Arrays.equals(kopie, passwort), "passwort-unveraendert");
        assertFalse(Arrays.equals(eins, zwei), "jeder Aufruf liefert ein eigenes Feld");
    }

    @Test
    void zaehler_zaehltJedeBegonneneAbleitung_undKeineAbgelehnte() {
        int start = Schluesselableitung.ableitungen();

        Schluesselableitung.ableiten(TresorTestdaten.passwortA(), salt(), 100_000);
        assertEquals(start + 1, Schluesselableitung.ableitungen());
        Schluesselableitung.ableiten(TresorTestdaten.passwortA(), salt(), 100_000);
        assertEquals(start + 2, Schluesselableitung.ableitungen());

        assertThrows(IllegalArgumentException.class,
                () -> Schluesselableitung.ableiten(TresorTestdaten.passwortA(), salt(), 99_999));
        assertThrows(IllegalArgumentException.class,
                () -> Schluesselableitung.ableiten(TresorTestdaten.passwortA(), new byte[15], 100_000));
        assertEquals(start + 2, Schluesselableitung.ableitungen());
    }

    @Test
    void grenzen_unterUndObergrenzeGueltig_darueberUndDarunterAbgelehnt() {
        assertEquals(32, Schluesselableitung.ableiten(TresorTestdaten.passwortA(), salt(), 100_000).length);
        assertEquals(32, Schluesselableitung.ableiten(TresorTestdaten.passwortA(), salt(), 1_000_000).length);
        for (int iterationen : new int[] {99_999, 1_000_001, 0, -1, Integer.MIN_VALUE, Integer.MAX_VALUE}) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> Schluesselableitung.ableiten(TresorTestdaten.passwortA(), salt(), iterationen));
            assertEquals("iterationen", e.getMessage());
        }
        for (int laenge : new int[] {0, 8, 15, 17, 32}) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> Schluesselableitung.ableiten(TresorTestdaten.passwortA(), new byte[laenge], 100_000));
            assertEquals("salt", e.getMessage());
        }
    }

    @Test
    void nullEingaben_sindProgrammfehler_mitParameternamen() {
        assertEquals("passwort", assertThrows(NullPointerException.class,
                () -> Schluesselableitung.ableiten(null, salt(), 100_000)).getMessage());
        assertEquals("salt", assertThrows(NullPointerException.class,
                () -> Schluesselableitung.ableiten(TresorTestdaten.passwortA(), null, 100_000)).getMessage());
    }

    @Test
    void ausnahmen_nennenWederPasswortNochSaltNochIterationszahl() {
        char[] marke = TresorTestdaten.MARKE.toCharArray();

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> Schluesselableitung.ableiten(marke, new byte[3], 123_456));

        assertFalse(e.getMessage().contains(TresorTestdaten.MARKE));
        assertFalse(e.getMessage().contains("123456"));
        assertNull(e.getCause());
    }

    @Test
    void kurzesUndLangesPasswort_werdenHierNichtGeprueft_dieRegelnGehoerenZumTresor() {
        // 11 und 129 Zeichen: die Ableitung rechnet, die Laengenregel (D-5) kommt mit dem Tresor in T-4
        assertEquals(32, Schluesselableitung.ableiten(TresorTestdaten.passwortZuKurz(), salt(), 100_000).length);
        assertEquals(32, Schluesselableitung.ableiten(TresorTestdaten.passwortZuLang(), salt(), 100_000).length);
    }
}
