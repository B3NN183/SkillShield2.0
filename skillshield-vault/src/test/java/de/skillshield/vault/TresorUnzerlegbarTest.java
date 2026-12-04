package de.skillshield.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.vault.TresorTestdaten.SpeicherAblage;
import java.io.IOException;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Authentifizierte, aber nicht zerlegbare Klartexte und veraenderte Live-Dateien (tresor-grundlage T-4; Nachtrag zu
 * T-4, Punkt 2c): Beim Entsperren ergibt ein Klartext, der die GCM-Pruefung besteht, aber nicht zerlegbar ist,
 * {@code NICHT_LESBAR} (kein Schluessel uebernommen, nichts geschrieben). In der Live-Datei eines entsperrten Tresors
 * ergibt eine Datei mit gleichem Salt und gleicher Iterationszahl, aber veraendertem Chiffrat oder Tag, {@code VERAENDERT}
 * mit Zustand {@code GESPERRT}, und ein authentifizierter, unzerlegbarer Klartext {@code VERAENDERT} mit Zustand
 * {@code NICHT_LESBAR}; der Schluessel ist ueberschrieben, nichts wird geschrieben. Die Dateien entstehen mit
 * {@code TresorFormat.verschluesseln}. Meldungen nennen nur Fall-IDs.
 */
class TresorUnzerlegbarTest {

    /** Klartexte, die nach dem Aufbau aus Plan 1.2 nicht zerlegbar sind (je mit einer Fall-ID). */
    private static List<byte[]> schlechteKlartexte() {
        return List.of(new byte[] {5}, new byte[] {0, 9}, new byte[] {1}, new byte[] {1, 1, 'A', 0, 0, 0, 0},
                new byte[] {17}, new byte[] {2, 1, 'b', 0, 0, 0, 0, 1, 'a', 0, 0, 0, 0},
                new byte[] {1, 1, 'a', 0, 0, 0, 5, 1});
    }

    private static byte[] dateiMit(char[] passwort, byte[] salt, int iterationen, byte[] klartext) {
        byte[] schluessel = Schluesselableitung.ableiten(passwort, salt, iterationen);
        return TresorFormat.verschluesseln(schluessel, salt, iterationen, klartext);
    }

    // ---------------------------------------------------------------------------------- beim Entsperren

    @Test
    void entsperren_authentifiziertAberUnzerlegbar_istNichtLesbar_keinSchluessel_nichtsGeschrieben() {
        List<byte[]> faelle = schlechteKlartexte();
        for (int i = 0; i < faelle.size(); i++) {
            byte[] datei = dateiMit(TresorTestdaten.passwortA(), TresorTestdaten.formatSalt(), 100_000, faelle.get(i));
            assertTrue(TresorFormat.pruefeStruktur(datei).isPresent(), "struktur gueltig, fall-" + i);
            SpeicherAblage ablage = new SpeicherAblage(datei);
            Tresor tresor = TresorTestAufbau.offen(ablage);
            assertEquals(TresorZustand.GESPERRT, tresor.zustand(), "vor dem Entsperren, fall-" + i);

            assertEquals(TresorErgebnis.NICHT_LESBAR, tresor.entsperren(TresorTestdaten.passwortA()), "fall-" + i);

            assertEquals(TresorZustand.NICHT_LESBAR, tresor.zustand(), "fall-" + i);
            assertEquals(EnumSet.of(TresorHandlung.ZURUECKSETZEN), tresor.handlungen(), "fall-" + i);
            assertNull(tresor.schluesselFeldFuerTests(), "kein Schluessel uebernommen, fall-" + i);
            assertEquals(0, ablage.schreibungen(), "nichts geschrieben, fall-" + i);
            assertTrue(Arrays.equals(datei, TresorTestAufbau.datei(ablage)), "byte-gleich, fall-" + i);
            assertEquals(TresorErgebnis.GESPERRT, tresor.eintragSchreiben("probe", new byte[1]), "fall-" + i);
        }
    }

    // ---------------------------------------------------------------------------------- in der Live-Datei

    @Test
    void liveDatei_gleicherSaltGleicheIterationen_chiffratOderTagVeraendert_istVeraendertUndGesperrt()
            throws IOException {
        for (int op = 0; op < 4; op++) {
            for (int stelle : new int[] {TresorFormat.KOPF_BYTES, 60, -1}) {
                SpeicherAblage ablage = new SpeicherAblage();
                Tresor tresor = TresorTestAufbau.eingerichtet(ablage);
                byte[] datei = TresorTestAufbau.datei(ablage);
                int ziel = stelle < 0 ? datei.length - 1 : stelle;
                byte[] veraendert = datei.clone();
                veraendert[ziel] ^= 0x01;
                ablage.ersetzen(veraendert);
                Kopf alt = TresorFormat.pruefeStruktur(datei).orElseThrow();
                Kopf neu = TresorFormat.pruefeStruktur(veraendert).orElseThrow();
                assertTrue(Arrays.equals(alt.salt(), neu.salt()) && alt.iterationen() == neu.iterationen(),
                        "Salt und Iterationszahl gleich");
                byte[] schluessel = tresor.schluesselFeldFuerTests();
                int schreibungen = ablage.schreibungen();
                String id = "op-" + op + "-stelle-" + stelle;

                assertEquals(TresorErgebnis.VERAENDERT, aenderung(tresor, op), id);

                assertEquals(TresorZustand.GESPERRT, tresor.zustand(), id);
                assertTrue(TresorTestAufbau.istNull(schluessel), "Schluessel ueberschrieben, " + id);
                assertNull(tresor.schluesselFeldFuerTests(), id);
                assertEquals(schreibungen, ablage.schreibungen(), "nichts geschrieben, " + id);
                assertTrue(Arrays.equals(veraendert, TresorTestAufbau.datei(ablage)), "byte-gleich, " + id);
            }
        }
    }

    @Test
    void liveDatei_authentifiziertAberUnzerlegbar_istVeraendert_zustandNichtLesbar_schluesselUeberschrieben()
            throws IOException {
        List<byte[]> faelle = schlechteKlartexte();
        for (int op = 0; op < 4; op++) {
            for (int i = 0; i < faelle.size(); i++) {
                SpeicherAblage ablage = new SpeicherAblage();
                Tresor tresor = TresorTestAufbau.eingerichtet(ablage);
                Kopf kopf = TresorTestAufbau.kopf(ablage);
                byte[] schluessel = tresor.schluesselFeldFuerTests();
                byte[] schlecht = TresorFormat.verschluesseln(schluessel.clone(), kopf.salt(), kopf.iterationen(),
                        faelle.get(i));
                ablage.ersetzen(schlecht);
                int schreibungen = ablage.schreibungen();
                String id = "op-" + op + "-fall-" + i;

                assertEquals(TresorErgebnis.VERAENDERT, aenderung(tresor, op), id);

                assertEquals(TresorZustand.NICHT_LESBAR, tresor.zustand(), id);
                assertEquals(EnumSet.of(TresorHandlung.ZURUECKSETZEN), tresor.handlungen(), id);
                assertTrue(TresorTestAufbau.istNull(schluessel), "Schluessel ueberschrieben, " + id);
                assertEquals(schreibungen, ablage.schreibungen(), "nichts geschrieben, " + id);
                assertTrue(Arrays.equals(schlecht, TresorTestAufbau.datei(ablage)), "byte-gleich, " + id);
            }
        }
    }

    /** Je eine Handlung, die die Datei frisch liest: schreiben, entfernen, Passwort aendern, lesen. */
    private static TresorErgebnis aenderung(Tresor tresor, int op) {
        switch (op) {
            case 0:
                return tresor.eintragSchreiben("probe", new byte[] {1});
            case 1:
                return tresor.eintragEntfernen("probe");
            case 2:
                return tresor.passwortAendern(TresorTestdaten.passwortA(), TresorTestdaten.passwortB(),
                        TresorTestdaten.passwortB());
            default:
                return tresor.eintragLesen("probe").ergebnis();
        }
    }
}
