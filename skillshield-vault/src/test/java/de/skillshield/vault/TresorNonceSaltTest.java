package de.skillshield.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.vault.TresorTestdaten.SpeicherAblage;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Nonce, Salt und der zusammengehoerige Schluesselsatz (tresor-grundlage T-4; AK-17, AK-19, G-11, Nachtrag zu T-3,
 * Punkt 6): 1 000 Schreibvorgaenge ergeben 1 000 verschiedene Nonces und denselben Salt und dieselbe Iterationszahl;
 * Einrichten, Passwort aendern und Zuruecksetzen ergeben einen neuen Salt; zwei Tresore mit gleichem Passwort haben
 * verschiedene Salts und Dateien. Der Tresor kombiniert nie einen Schluessel mit einem fremden Salt oder einer
 * fremden Iterationszahl: nach jeder Handlung ist der gemerkte Schluessel genau der, den Passwort, Salt und
 * Iterationszahl aus dem Kopf der Datei ergeben. Meldungen nennen nur Fall-IDs.
 */
class TresorNonceSaltTest {

    private static String hex(byte[] b) {
        return TresorTestdaten.hexVon(b);
    }

    private static byte[] nonce(SpeicherAblage ablage) {
        return TresorTestAufbau.kopf(ablage).nonce();
    }

    /** Der gemerkte Schluessel muss der aus Passwort, Salt und Iterationszahl der Datei abgeleitete sein. */
    private static void pruefeSatz(Tresor tresor, SpeicherAblage ablage, char[] passwort, String id) {
        byte[] erwartet = TresorTestAufbau.schluesselAusDatei(ablage, passwort);
        byte[] gemerkt = tresor.schluesselFeldFuerTests();

        assertTrue(gemerkt != null && MessageDigest.isEqual(erwartet, gemerkt), id + ": Schluessel passt nicht zu Kopf");
        Arrays.fill(erwartet, (byte) 0);
    }

    @Test
    void tausendSchreibvorgaenge_tausendVerschiedeneNonces_gleicherSaltUndIterationszahl() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = TresorTestAufbau.eingerichtet(ablage);
        byte[] salt = TresorTestAufbau.kopf(ablage).salt();
        int iterationen = TresorTestAufbau.kopf(ablage).iterationen();
        Set<String> nonces = new HashSet<>();
        nonces.add(hex(nonce(ablage)));

        for (int i = 0; i < 1000; i++) {
            assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("probe", TresorTestdaten.formatDaten()), "i-" + i);
            Kopf kopf = TresorTestAufbau.kopf(ablage);
            assertTrue(nonces.add(hex(kopf.nonce())), "nonce wiederholt bei " + i);
            assertTrue(Arrays.equals(salt, kopf.salt()), "salt geaendert bei " + i);
            assertEquals(iterationen, kopf.iterationen(), "iterationen bei " + i);
        }

        assertEquals(1001, nonces.size());
    }

    @Test
    void auchEntfernenUndNichtsAendernde_ersetzen_nehmenImmerEineFrischeNonce() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = TresorTestAufbau.eingerichtet(ablage);
        Set<String> nonces = new HashSet<>();
        nonces.add(hex(nonce(ablage)));

        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("probe", new byte[] {1}));
        assertTrue(nonces.add(hex(nonce(ablage))), "anlegen");
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("probe", new byte[] {1}));
        assertTrue(nonces.add(hex(nonce(ablage))), "gleicher Inhalt");
        assertEquals(TresorErgebnis.OK, tresor.eintragEntfernen("probe"));
        assertTrue(nonces.add(hex(nonce(ablage))), "entfernen");
    }

    @Test
    void einrichtenPasswortAendernUndZuruecksetzen_ergebenJeEinenNeuenSalt() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = TresorTestAufbau.eingerichtet(ablage);
        Set<String> salts = new HashSet<>();
        salts.add(hex(TresorTestAufbau.kopf(ablage).salt()));

        assertEquals(TresorErgebnis.OK, tresor.passwortAendern(TresorTestdaten.passwortA(),
                TresorTestdaten.passwortB(), TresorTestdaten.passwortB()));
        assertTrue(salts.add(hex(TresorTestAufbau.kopf(ablage).salt())), "passwort aendern");
        assertEquals(TresorErgebnis.OK, tresor.passwortAendern(TresorTestdaten.passwortB(),
                TresorTestdaten.passwortB(), TresorTestdaten.passwortB()));
        assertTrue(salts.add(hex(TresorTestAufbau.kopf(ablage).salt())), "passwort aendern mit gleichem Passwort");
        assertEquals(TresorErgebnis.OK, tresor.zuruecksetzen(TresorTestdaten.passwortB(), TresorTestdaten.passwortB()));
        assertTrue(salts.add(hex(TresorTestAufbau.kopf(ablage).salt())), "zuruecksetzen");
        assertEquals(4, salts.size());
    }

    @Test
    void zweiTresoreMitGleichemPasswort_habenVerschiedeneSaltsUndDateien() {
        SpeicherAblage eins = new SpeicherAblage();
        SpeicherAblage zwei = new SpeicherAblage();
        TresorTestAufbau.eingerichtet(eins);
        TresorTestAufbau.eingerichtet(zwei);

        assertFalse(Arrays.equals(TresorTestAufbau.kopf(eins).salt(), TresorTestAufbau.kopf(zwei).salt()), "salt");
        assertFalse(Arrays.equals(TresorTestAufbau.datei(eins), TresorTestAufbau.datei(zwei)), "datei");
        assertFalse(Arrays.equals(nonce(eins), nonce(zwei)), "nonce");
    }

    @Test
    void schluesselSatz_passtNachJederHandlungZumKopfDerDatei() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = TresorTestAufbau.offen(ablage);
        assertEquals(TresorErgebnis.OK, tresor.einrichten(TresorTestdaten.passwortA(), TresorTestdaten.passwortA()));
        pruefeSatz(tresor, ablage, TresorTestdaten.passwortA(), "einrichten");

        for (int i = 0; i < 3; i++) {
            assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("probe", new byte[] {(byte) i}));
            pruefeSatz(tresor, ablage, TresorTestdaten.passwortA(), "schreiben-" + i);
        }
        assertEquals(TresorErgebnis.OK, tresor.eintragEntfernen("probe"));
        pruefeSatz(tresor, ablage, TresorTestdaten.passwortA(), "entfernen");

        assertEquals(TresorErgebnis.OK, tresor.passwortAendern(TresorTestdaten.passwortA(),
                TresorTestdaten.passwortB(), TresorTestdaten.passwortB()));
        pruefeSatz(tresor, ablage, TresorTestdaten.passwortB(), "passwort aendern");
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("probe", new byte[] {7}));
        pruefeSatz(tresor, ablage, TresorTestdaten.passwortB(), "schreiben nach Wechsel");

        assertEquals(TresorErgebnis.OK, tresor.zuruecksetzen(TresorTestdaten.passwortC(), TresorTestdaten.passwortC()));
        pruefeSatz(tresor, ablage, TresorTestdaten.passwortC(), "zuruecksetzen");

        Tresor neu = TresorTestAufbau.offen(ablage);
        assertEquals(TresorErgebnis.OK, neu.entsperren(TresorTestdaten.passwortC()));
        pruefeSatz(neu, ablage, TresorTestdaten.passwortC(), "entsperren");
    }

    @Test
    void iterationszahlDerDatei_giltFuerSchluesselUndSchreiben_nichtDieEingestellte_G11() {
        // Datei mit 100 000, Tresor auf 120 000 eingestellt: Entsperren und Schreiben bleiben bei 100 000
        SpeicherAblage ablage = TresorTestAufbau.ablageMitTresor();
        Tresor tresor = TresorTestAufbau.offen(ablage, 120_000);
        assertEquals(TresorErgebnis.OK, tresor.entsperren(TresorTestdaten.passwortA()));
        pruefeSatz(tresor, ablage, TresorTestdaten.passwortA(), "entsperren");

        for (int i = 0; i < 5; i++) {
            assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("probe", new byte[] {(byte) i}));
            assertEquals(100_000, TresorTestAufbau.kopf(ablage).iterationen(), "schreiben-" + i);
            pruefeSatz(tresor, ablage, TresorTestdaten.passwortA(), "schreiben-" + i);
        }

        // erst das Passwort aendern nimmt die eingestellte Zahl
        assertEquals(TresorErgebnis.OK, tresor.passwortAendern(TresorTestdaten.passwortA(),
                TresorTestdaten.passwortB(), TresorTestdaten.passwortB()));
        assertEquals(120_000, TresorTestAufbau.kopf(ablage).iterationen());
        pruefeSatz(tresor, ablage, TresorTestdaten.passwortB(), "nach Wechsel");
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("probe", new byte[] {9}));
        assertEquals(120_000, TresorTestAufbau.kopf(ablage).iterationen());
        assertEquals(TresorErgebnis.OK, tresor.zuruecksetzen(TresorTestdaten.passwortC(), TresorTestdaten.passwortC()));
        assertEquals(120_000, TresorTestAufbau.kopf(ablage).iterationen());
        pruefeSatz(tresor, ablage, TresorTestdaten.passwortC(), "nach Zuruecksetzen");
    }

    @Test
    void tresorMit100000Iterationen_laesstSichMitEinemAndersEingestelltenTresorEntsperren_AK19() {
        SpeicherAblage ablage = TresorTestAufbau.ablageMitTresor();

        Tresor anderer = TresorTestAufbau.offen(ablage, 1_000_000);

        assertEquals(TresorErgebnis.OK, anderer.entsperren(TresorTestdaten.passwortA()));
        assertEquals(100_000, TresorTestAufbau.kopf(ablage).iterationen());
    }

    @Test
    void salt_unterscheidetSichNachJederNeuenSchluesselableitung_nieDerAlteSaltMitNeuemSchluessel() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = TresorTestAufbau.eingerichtet(ablage);
        byte[] alterSalt = TresorTestAufbau.kopf(ablage).salt();
        byte[] alterSchluessel = tresor.schluesselFeldFuerTests().clone();

        assertEquals(TresorErgebnis.OK, tresor.passwortAendern(TresorTestdaten.passwortA(),
                TresorTestdaten.passwortA(), TresorTestdaten.passwortA()));

        // gleiches Passwort, aber neuer Salt, also ein anderer Schluessel: der Satz wurde als Ganzes ersetzt
        assertFalse(Arrays.equals(alterSalt, TresorTestAufbau.kopf(ablage).salt()), "neuer Salt");
        assertFalse(Arrays.equals(alterSchluessel, tresor.schluesselFeldFuerTests()), "neuer Schluessel");
        pruefeSatz(tresor, ablage, TresorTestdaten.passwortA(), "satz");
    }
}
