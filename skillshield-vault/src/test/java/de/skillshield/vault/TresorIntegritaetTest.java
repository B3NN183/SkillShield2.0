package de.skillshield.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.vault.TresorFormat.Ausgang;
import de.skillshield.vault.TresorFormat.Entschluesselt;
import java.util.Arrays;
import java.util.List;
import java.util.SortedMap;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/**
 * Integritaet des Formats (tresor-grundlage T-3; AK-18, AK-19, S-2): Jede Aenderung eines Bytes, jedes Abschneiden und
 * Anhaengen fuehrt nie zu Inhalt; der ganze Kopf ist durch die GCM-Pruefung gebunden, auch Salt und Iterationszahl.
 * Meldungen nennen nur Fall-IDs, nie Bytes oder Inhalt.
 */
class TresorIntegritaetTest {

    private static Ausgang erwartet(byte[] datei) {
        return ReferenzTresor.pruefeStruktur(datei).isPresent() ? Ausgang.PASSWORT_FALSCH_ODER_VERAENDERT
                : Ausgang.NICHT_LESBAR;
    }

    private static byte[] mitIterationszahl(byte[] vorlage, long iterationen) {
        byte[] b = vorlage.clone();
        b[11] = (byte) (iterationen >>> 24);
        b[12] = (byte) (iterationen >>> 16);
        b[13] = (byte) (iterationen >>> 8);
        b[14] = (byte) iterationen;
        return b;
    }

    private static void pruefeNieInhalt(byte[] datei, String id) {
        Entschluesselt e = TresorFormat.entschluesseln(datei, TresorTestdaten.passwortA());

        assertTrue(e.ausgang() != Ausgang.OK, id + ": Inhalt trotz Veraenderung");
        assertEquals(erwartet(datei), e.ausgang(), id);
        assertTrue(e.eintraege().isEmpty(), id + ": Teilklartext");
    }

    @Test
    void jedesByteDreiAenderungen_ergebenNieInhalt_undGenauDenVorhergesagtenAusgang() {
        List<byte[]> dateien = TresorMutationen.jedesByteDreiAenderungen(TresorTestdaten.formatvektor100k());

        assertEquals(TresorPruefstandTest.ANZAHL_BYTELISTE, dateien.size());
        for (int i = 0; i < dateien.size(); i++) {
            pruefeNieInhalt(dateien.get(i), "byte-" + (i / 3) + "-aenderung-" + (i % 3));
        }
    }

    @Test
    void andereZulaessigeIterationszahlImKopf_ergibtNieInhalt() {
        byte[] v100k = TresorTestdaten.formatvektor100k();
        for (long iterationen : new long[] {100_001L, 550_000L, 999_999L, 1_000_000L}) {
            pruefeNieInhalt(mitIterationszahl(v100k, iterationen), "iterationszahl-" + iterationen);
        }
        // Herabstufung des 1 000 000er Vektors
        for (long iterationen : new long[] {100_000L, 999_999L}) {
            pruefeNieInhalt(mitIterationszahl(TresorTestdaten.formatvektor1M(), iterationen),
                    "herabstufung-" + iterationen);
        }
    }

    @Test
    void abschneidenUndAnhaengen_ergebenNieInhalt_undNichtLesbar() {
        byte[] v = TresorTestdaten.formatvektor100k();
        for (int n = 0; n < v.length; n++) {
            pruefeNieInhalt(Arrays.copyOf(v, n), "abgeschnitten-" + n);
        }
        for (int n = 1; n <= 40; n++) {
            pruefeNieInhalt(Arrays.copyOf(v, v.length + n), "angehaengt-" + n);
        }
    }

    // ---------------------------------------------------------------------------------- AAD: ganzer Kopf

    private static SortedMap<String, byte[]> inhalt() {
        SortedMap<String, byte[]> m = new TreeMap<>();
        m.put("probe", TresorTestdaten.formatDaten());
        m.put("zweiter", new byte[100]);
        return m;
    }

    @Test
    void jedesKopfbyteEinerProduktdatei_istMitDemRichtigenSchluesselGebunden() {
        byte[] salt = TresorFormat.neuerSalt();
        byte[] schluessel = Schluesselableitung.ableiten(TresorTestdaten.passwortA(), salt, 100_000);
        byte[] datei = TresorFormat.verschluesseln(schluessel, salt, 100_000, Eintraege.bauen(inhalt()));
        assertEquals(Ausgang.OK, TresorFormat.entschluesselnMitSchluessel(datei, schluessel).ausgang());

        for (int i = 0; i < TresorFormat.KOPF_BYTES; i++) {
            for (int xor : new int[] {0x01, 0x80, 0xFF}) {
                byte[] b = datei.clone();
                b[i] ^= (byte) xor;
                Entschluesselt e = TresorFormat.entschluesselnMitSchluessel(b, schluessel);

                assertTrue(e.ausgang() != Ausgang.OK, "kopfbyte-" + i + "-xor-" + xor);
                assertEquals(erwartet(b), e.ausgang(), "kopfbyte-" + i + "-xor-" + xor);
                assertTrue(e.eintraege().isEmpty(), "kopfbyte-" + i + "-xor-" + xor);
            }
        }
    }

    @Test
    void aadBindetSaltNonceUndIterationszahl_auchWennDieStrukturGueltigBleibt() {
        byte[] salt = TresorFormat.neuerSalt();
        byte[] schluessel = Schluesselableitung.ableiten(TresorTestdaten.passwortA(), salt, 100_000);
        byte[] datei = TresorFormat.verschluesseln(schluessel, salt, 100_000, Eintraege.bauen(inhalt()));

        // Iterationszahl (11 bis 14), Salt (15 bis 30) und Nonce (31 bis 42): Der Schluessel wird hier mitgegeben,
        // also kann bei gueltiger Struktur nur die AAD die Veraenderung bemerken. Zwei hohe Bytes der
        // Iterationszahl fuehren mit einem gedrehten Bit aus dem Bereich (Struktur "nicht lesbar").
        int ausserhalb = 0;
        for (int i = 11; i < 43; i++) {
            byte[] b = datei.clone();
            b[i] ^= 0x01;
            if (TresorFormat.pruefeStruktur(b).isEmpty()) {
                ausserhalb++;
                continue;
            }
            assertEquals(Ausgang.PASSWORT_FALSCH_ODER_VERAENDERT,
                    TresorFormat.entschluesselnMitSchluessel(b, schluessel).ausgang(), "byte-" + i);
        }
        assertEquals(2, ausserhalb);
        // Iterationszahl auf einen anderen zulaessigen Wert: nur die AAD bemerkt es (Schluessel ist gegeben)
        byte[] andere = mitIterationszahl(datei, 100_001L);
        assertEquals(Ausgang.PASSWORT_FALSCH_ODER_VERAENDERT,
                TresorFormat.entschluesselnMitSchluessel(andere, schluessel).ausgang(), "iterationszahl-aad");
    }

    @Test
    void jedesByteDesChiffratsUndTags_ergibtNieInhalt() {
        byte[] salt = TresorFormat.neuerSalt();
        byte[] schluessel = Schluesselableitung.ableiten(TresorTestdaten.passwortA(), salt, 100_000);
        SortedMap<String, byte[]> klein = new TreeMap<>();
        klein.put("probe", TresorTestdaten.formatDaten());
        byte[] datei = TresorFormat.verschluesseln(schluessel, salt, 100_000, Eintraege.bauen(klein));

        for (int i = TresorFormat.KOPF_BYTES; i < datei.length; i++) {
            for (int xor : new int[] {0x01, 0x80, 0xFF}) {
                byte[] b = datei.clone();
                b[i] ^= (byte) xor;
                Entschluesselt e = TresorFormat.entschluesselnMitSchluessel(b, schluessel);

                assertEquals(Ausgang.PASSWORT_FALSCH_ODER_VERAENDERT, e.ausgang(), "byte-" + i + "-xor-" + xor);
                assertTrue(e.eintraege().isEmpty(), "byte-" + i + "-xor-" + xor);
            }
        }
    }

    @Test
    void zweiDateienMitDemselbenInhalt_habenVerschiedeneNoncesUndChiffrate() {
        byte[] salt = TresorFormat.neuerSalt();
        byte[] schluessel = Schluesselableitung.ableiten(TresorTestdaten.passwortA(), salt, 100_000);
        byte[] klartext = Eintraege.bauen(inhalt());

        byte[] eins = TresorFormat.verschluesseln(schluessel, salt, 100_000, klartext);
        byte[] zwei = TresorFormat.verschluesseln(schluessel, salt, 100_000, klartext);

        assertTrue(!Arrays.equals(Arrays.copyOfRange(eins, 31, 43), Arrays.copyOfRange(zwei, 31, 43)), "nonce");
        assertTrue(!Arrays.equals(Arrays.copyOfRange(eins, 47, eins.length),
                Arrays.copyOfRange(zwei, 47, zwei.length)), "chiffrat");
    }
}
