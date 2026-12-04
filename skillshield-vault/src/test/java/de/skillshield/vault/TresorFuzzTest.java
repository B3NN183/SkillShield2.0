package de.skillshield.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.vault.TresorTestdaten.SpeicherAblage;
import de.skillshield.vault.TresorMutationen.Mutation;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestReporter;

/**
 * Fuzz ueber den ganzen Tresor (tresor-grundlage T-4; AK-18, AK-21, D-4): 10 000 zufaellig veraenderte Dateien (fester
 * Seed, Ausgangspunkt der eingefrorene Formatvektor) gehen durch das Oeffnen des Tresors, also durch die
 * Strukturpruefung ohne Ableitung, und enden entweder als "nicht lesbar" oder als gesperrt; fuer 300 davon, die die
 * Strukturpruefung bestehen, folgt der vollstaendige Entsperrversuch. Dazu die 231 Dateien mit je einem geaenderten
 * Byte. Es gibt nie eine Ausnahme, nie "entsperrt", nie Inhalt, nie ein Schreiben, nie mehr als 5 Sekunden je Datei.
 * Die Strukturentscheidung des Tresors stimmt mit der unabhaengigen Referenz ueberein. Meldungen nennen nur Nummern.
 */
class TresorFuzzTest {

    private static final long GRENZE_NANOS = 5000L * 1_000_000L;
    private static final int VOLLE_VERSUCHE = 300;

    private static void pruefeStrukturEntscheidung(byte[] datei, String id, List<byte[]> lesbare) {
        SpeicherAblage ablage = new SpeicherAblage(datei);
        int ableitungen = Schluesselableitung.ableitungen();

        Tresor tresor = TresorTestAufbau.offen(ablage);

        boolean lesbar = ReferenzTresor.pruefeStruktur(datei).isPresent();
        assertEquals(lesbar ? TresorZustand.GESPERRT : TresorZustand.NICHT_LESBAR, tresor.zustand(), id);
        assertEquals(ableitungen, Schluesselableitung.ableitungen(), id + ": Ableitung beim Oeffnen");
        assertEquals(0, ablage.schreibungen(), id + ": Schreiben beim Oeffnen");
        if (!lesbar) {
            long start = System.nanoTime();
            assertEquals(TresorErgebnis.NICHT_LESBAR, tresor.entsperren(TresorTestdaten.passwortA()), id);
            assertTrue(System.nanoTime() - start < GRENZE_NANOS, id + ": nicht lesbar dauert zu lange");
            assertEquals(ableitungen, Schluesselableitung.ableitungen(), id + ": Ableitung bei nicht lesbar");
            assertTrue(Arrays.equals(datei, TresorTestAufbau.datei(ablage)), id + ": byte-gleich");
        } else if (lesbare != null) {
            lesbare.add(datei);
        }
    }

    private static void entsperrversuch(byte[] datei, String id) {
        SpeicherAblage ablage = new SpeicherAblage(datei);
        Tresor tresor = TresorTestAufbau.offen(ablage);
        long start = System.nanoTime();

        TresorErgebnis ergebnis = tresor.entsperren(TresorTestdaten.passwortA());

        long dauer = System.nanoTime() - start;
        assertEquals(TresorErgebnis.PASSWORT_FALSCH_ODER_VERAENDERT, ergebnis, id);
        assertTrue(dauer < GRENZE_NANOS, id + ": ueber 5 Sekunden");
        assertEquals(TresorZustand.GESPERRT, tresor.zustand(), id);
        assertEquals(TresorErgebnis.GESPERRT, tresor.namen().ergebnis(), id + ": Inhalt trotz Veraenderung");
        assertTrue(tresor.eintragLesen("probe").inhalt().isEmpty(), id + ": Inhalt trotz Veraenderung");
        assertEquals(0, ablage.schreibungen(), id + ": Schreiben nach Fehlschlag");
        assertTrue(Arrays.equals(datei, TresorTestAufbau.datei(ablage)), id + ": byte-gleich");
    }

    @Test
    void zehntausendMutationen_durchDieStrukturpruefung_dreihundertVolleEntsperrversuche(TestReporter bericht) {
        List<Mutation> mutationen = TresorMutationen.zufaellig(TresorTestdaten.formatvektor100k());
        assertEquals(TresorMutationen.ANZAHL, mutationen.size());
        List<byte[]> lesbare = new ArrayList<>();
        int nichtLesbar = 0;

        for (Mutation m : mutationen) {
            int vorher = lesbare.size();
            pruefeStrukturEntscheidung(m.datei(), "mutation-" + m.nummer(), lesbare);
            if (lesbare.size() == vorher) {
                nichtLesbar++;
            }
        }

        assertTrue(lesbare.size() >= VOLLE_VERSUCHE, "mindestens 300 Dateien bestehen die Strukturpruefung");
        long groesste = 0;
        for (int i = 0; i < VOLLE_VERSUCHE; i++) {
            long start = System.nanoTime();
            entsperrversuch(lesbare.get(i), "entsperrversuch-" + i);
            groesste = Math.max(groesste, System.nanoTime() - start);
        }
        bericht.publishEntry("mutationen", mutationen.size() + " davon nicht lesbar " + nichtLesbar + ", gesperrt "
                + lesbare.size() + ", volle Entsperrversuche " + VOLLE_VERSUCHE + ", laengster in ms "
                + groesste / 1_000_000L);
    }

    @Test
    void jedesByteDreiAenderungen_ergebenNieInhalt_ueberDenTresor() {
        List<byte[]> dateien = TresorMutationen.jedesByteDreiAenderungen(TresorTestdaten.formatvektor100k());
        int volle = 0;

        for (int i = 0; i < dateien.size(); i++) {
            List<byte[]> lesbare = new ArrayList<>();
            pruefeStrukturEntscheidung(dateien.get(i), "byte-" + (i / 3) + "-aenderung-" + (i % 3), lesbare);
            if (!lesbare.isEmpty()) {
                entsperrversuch(dateien.get(i), "byte-" + (i / 3) + "-aenderung-" + (i % 3));
                volle++;
            }
        }

        assertEquals(3 * 77, dateien.size());
        assertTrue(volle > 150, "die meisten Aenderungen bestehen die Struktur und scheitern an GCM");
    }

    @Test
    void abschneidenUndAnhaengen_jedeLaenge_istNichtLesbarOderFalsch_nieInhalt() {
        byte[] v = TresorTestdaten.formatvektor100k();
        for (int n = 0; n < v.length; n++) {
            pruefeStrukturEntscheidung(Arrays.copyOf(v, n), "abgeschnitten-" + n, null);
        }
        for (int n = 1; n <= 40; n++) {
            pruefeStrukturEntscheidung(Arrays.copyOf(v, v.length + n), "angehaengt-" + n, null);
        }
    }

    @Test
    void keineMeldungDerErgebnisseEnthaeltPasswortOderInhalt() {
        byte[] datei = TresorTestdaten.formatvektor100k();
        datei[60] ^= 0x10;
        Tresor tresor = TresorTestAufbau.offen(new SpeicherAblage(datei));

        TresorErgebnis ergebnis = tresor.entsperren(TresorTestdaten.MARKE.toCharArray());

        assertEquals(TresorErgebnis.PASSWORT_FALSCH_ODER_VERAENDERT, ergebnis);
        assertTrue(!ergebnis.toString().contains(TresorTestdaten.MARKE), "ergebnis");
        assertTrue(!tresor.toString().contains(TresorTestdaten.MARKE), "tresor");
        assertTrue(!tresor.namen().toString().contains("probe"), "namen");
    }
}
