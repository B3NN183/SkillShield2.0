package de.skillshield.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.vault.TresorTestdaten.SpeicherAblage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/**
 * Eintraege ueber die API des Tresors (tresor-grundlage T-4; AK-22, AK-23, D-6, D-7, D-10): schreiben, lesen,
 * ersetzen, entfernen, Namenliste, Roundtrip mit 1 000 Eintraegen, Grenzen (1 MiB, 16 Eintraege, Namensregel) mit
 * byte-gleicher Ablage bei Ablehnung. Die Namen und Inhalte sind erfunden; Meldungen nennen nur Fall-IDs.
 */
class TresorEintraegeTest {

    private static final long SEED = 20_261_204L;

    private static String name(int i) {
        return "eintrag" + (char) ('a' + i);
    }

    private static boolean gleich(byte[] erwartet, Lesung lesung, String id) {
        assertEquals(TresorErgebnis.OK, lesung.ergebnis(), id);
        return lesung.inhalt().isPresent() && Arrays.equals(erwartet, lesung.inhalt().get());
    }

    // ---------------------------------------------------------------------------------- Grundverhalten (AK-22)

    @Test
    void schreibenLesenErsetzenEntfernen_unddieNamenlisteFolgt() {
        Tresor tresor = TresorTestAufbau.eingerichtet(new SpeicherAblage());

        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("probe", TresorTestdaten.formatDaten()));
        assertEquals(List.of("probe"), tresor.namen().namen());
        assertTrue(gleich(TresorTestdaten.formatDaten(), tresor.eintragLesen("probe"), "lesen"), "lesen");

        byte[] neu = {1, 2, 3, 4};
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("probe", neu));
        assertTrue(gleich(neu, tresor.eintragLesen("probe"), "ersetzt"), "ersetzt");
        assertEquals(List.of("probe"), tresor.namen().namen());

        assertEquals(TresorErgebnis.OK, tresor.eintragEntfernen("probe"));
        assertEquals(List.of(), tresor.namen().namen());
        Lesung weg = tresor.eintragLesen("probe");
        assertEquals(TresorErgebnis.OK, weg.ergebnis());
        assertTrue(weg.inhalt().isEmpty(), "entfernt");
    }

    @Test
    void jedeAenderung_laesstAlleAnderenEintraegeByteGleich() {
        Tresor tresor = TresorTestAufbau.eingerichtet(new SpeicherAblage());
        byte[] a = {10, 20};
        byte[] b = new byte[0];
        byte[] c = new byte[300];
        new Random(SEED).nextBytes(c);
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("a", a));
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("b", b));
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("c", c));

        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("b", new byte[] {9}));
        assertTrue(gleich(a, tresor.eintragLesen("a"), "a"), "a nach Ersetzen von b");
        assertTrue(gleich(c, tresor.eintragLesen("c"), "c"), "c nach Ersetzen von b");
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("d", new byte[] {7}));
        assertTrue(gleich(a, tresor.eintragLesen("a"), "a"), "a nach Anlegen von d");
        assertTrue(gleich(c, tresor.eintragLesen("c"), "c"), "c nach Anlegen von d");
        assertEquals(TresorErgebnis.OK, tresor.eintragEntfernen("a"));
        assertTrue(gleich(c, tresor.eintragLesen("c"), "c"), "c nach Entfernen von a");
        assertTrue(gleich(new byte[] {9}, tresor.eintragLesen("b"), "b"), "b nach Entfernen von a");
        assertEquals(List.of("b", "c", "d"), tresor.namen().namen());
    }

    @Test
    void entfernenEinesFehlendenEintrags_istOk_undSchreibtNichts() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = TresorTestAufbau.eingerichtet(ablage);
        byte[] datei = TresorTestAufbau.datei(ablage);
        int schreibungen = ablage.schreibungen();

        assertEquals(TresorErgebnis.OK, tresor.eintragEntfernen("fehlt"));

        assertEquals(schreibungen, ablage.schreibungen());
        assertTrue(Arrays.equals(datei, TresorTestAufbau.datei(ablage)), "byte-gleich");
    }

    @Test
    void lesen_liefertEineKopie_unddasEigeneFeldDesAufrufersBleibtUnbeteiligt() {
        Tresor tresor = TresorTestAufbau.eingerichtet(new SpeicherAblage());
        byte[] eingabe = {1, 2, 3};
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("probe", eingabe));
        eingabe[0] = 99;

        byte[] erstes = tresor.eintragLesen("probe").inhalt().orElseThrow();
        assertEquals(1, erstes[0], "die Eingabe wurde kopiert");
        erstes[0] = 55;

        assertEquals(1, tresor.eintragLesen("probe").inhalt().orElseThrow()[0], "die Lesung war eine Kopie");
        Lesung lesung = tresor.eintragLesen("probe");
        lesung.inhalt().orElseThrow()[1] = 66;
        assertEquals(2, lesung.inhalt().orElseThrow()[1], "auch der Zugriff auf die Lesung kopiert");
    }

    @Test
    void lesung_ueberschreibenLoeschtDieInterneKopie_danachLiefertInhaltNichts_dieKopieDesAufrufersBleibt() {
        Tresor tresor = TresorTestAufbau.eingerichtet(new SpeicherAblage());
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("probe", new byte[] {7, 8, 9}));
        Lesung lesung = tresor.eintragLesen("probe");
        byte[] kopieDesAufrufers = lesung.inhalt().orElseThrow();
        assertTrue(Arrays.equals(new byte[] {7, 8, 9}, kopieDesAufrufers), "vorher da");

        lesung.ueberschreiben();

        assertTrue(lesung.inhalt().isEmpty(), "danach liefert inhalt() nichts mehr");
        assertEquals(TresorErgebnis.OK, lesung.ergebnis(), "das Ergebnis bleibt");
        assertTrue(Arrays.equals(new byte[] {7, 8, 9}, kopieDesAufrufers), "die eigene Kopie des Aufrufers bleibt");
        lesung.ueberschreiben();
        assertTrue(lesung.inhalt().isEmpty(), "zweimal ueberschreiben ist harmlos");
        assertEquals("Lesung[OK]", lesung.toString());
        // der Tresor selbst haelt nichts: eine neue Lesung liefert den Inhalt wieder
        assertTrue(Arrays.equals(new byte[] {7, 8, 9}, tresor.eintragLesen("probe").inhalt().orElseThrow()),
                "neue Lesung");
    }

    @Test
    void lesung_haeltGenauEineKopie_dieEingabeUndDieAusgabenSindUnabhaengig() {
        byte[] eingabe = {1, 2, 3};
        Lesung lesung = new Lesung(TresorErgebnis.OK, java.util.Optional.of(eingabe));
        eingabe[0] = 99;

        byte[] erste = lesung.inhalt().orElseThrow();
        erste[1] = 98;

        assertTrue(Arrays.equals(new byte[] {1, 2, 3}, lesung.inhalt().orElseThrow()), "interne Kopie unveraendert");
        assertTrue(new Lesung(TresorErgebnis.GESPERRT, java.util.Optional.empty()).inhalt().isEmpty(), "leer");
        new Lesung(TresorErgebnis.OK, java.util.Optional.empty()).ueberschreiben();
    }

    @Test
    void jedesLesenUndSchreiben_liestDieDateiNeu_derTresorHaeltKeinenInhalt() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = TresorTestAufbau.eingerichtet(ablage);
        int vorher = ablage.lesungen();

        tresor.eintragLesen("probe");
        tresor.namen();
        assertEquals(vorher + 2, ablage.lesungen(), "Lesen liest die Datei");
        tresor.eintragSchreiben("probe", new byte[1]);
        assertEquals(vorher + 3, ablage.lesungen(), "Schreiben liest vor dem Schreiben genau einmal");
        tresor.eintragEntfernen("probe");
        assertEquals(vorher + 4, ablage.lesungen());
    }

    // ---------------------------------------------------------------------------------- Roundtrip (AK-22)

    @Test
    void roundtrip_tausendEintraege_zufaelligeBytefolgen_auchLeereUndAlleBytewerte() {
        Tresor tresor = TresorTestAufbau.eingerichtet(new SpeicherAblage());
        Random zufall = new Random(SEED);
        Map<String, byte[]> modell = new TreeMap<>();
        byte[] alleBytes = new byte[256];
        for (int i = 0; i < 256; i++) {
            alleBytes[i] = (byte) i;
        }
        for (int runde = 0; runde < 1000; runde++) {
            String name = name(zufall.nextInt(16));
            byte[] daten;
            if (runde % 100 == 0) {
                daten = new byte[0];
            } else if (runde % 100 == 1) {
                daten = alleBytes.clone();
            } else {
                daten = new byte[zufall.nextInt(400)];
                zufall.nextBytes(daten);
            }
            assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben(name, daten), "runde-" + runde);
            modell.put(name, daten);
            assertTrue(gleich(daten, tresor.eintragLesen(name), "runde-" + runde), "runde-" + runde);
        }

        assertEquals(new ArrayList<>(modell.keySet()), tresor.namen().namen());
        for (Map.Entry<String, byte[]> e : modell.entrySet()) {
            assertTrue(gleich(e.getValue(), tresor.eintragLesen(e.getKey()), e.getKey()), e.getKey());
        }
    }

    @Test
    void roundtrip_ueberEinenNeuenStart_derEntsperrtenTresorLiestAlles() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = TresorTestAufbau.eingerichtet(ablage);
        Random zufall = new Random(SEED + 1);
        Map<String, byte[]> modell = new TreeMap<>();
        for (int i = 0; i < 16; i++) {
            byte[] daten = new byte[zufall.nextInt(2000)];
            zufall.nextBytes(daten);
            assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben(name(i), daten));
            modell.put(name(i), daten);
        }
        tresor.sperren();

        Tresor neu = TresorTestAufbau.offen(ablage);
        assertEquals(TresorErgebnis.OK, neu.entsperren(TresorTestdaten.passwortA()));

        assertEquals(new ArrayList<>(modell.keySet()), neu.namen().namen());
        for (Map.Entry<String, byte[]> e : modell.entrySet()) {
            assertTrue(gleich(e.getValue(), neu.eintragLesen(e.getKey()), e.getKey()), e.getKey());
        }
    }

    // ---------------------------------------------------------------------------------- Grenzen (AK-23)

    @Test
    void gueltigeNamen_einBuchstabeUndZweiunddreissigZeichen() {
        Tresor tresor = TresorTestAufbau.eingerichtet(new SpeicherAblage());
        String lang = "a" + "bcdefghijklmnopqrstuvwxyz0123456789-".substring(0, 31);

        assertEquals(32, lang.length());
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("a", new byte[] {1}));
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben(lang, new byte[] {2}));
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("a-1-b", new byte[] {3}));
        assertEquals(3, tresor.namen().namen().size());
        assertTrue(gleich(new byte[] {2}, tresor.eintragLesen(lang), "lang"), "langer Name");
    }

    @Test
    void ungueltigeNamen_sindProgrammfehler_ohneEinOderAusgabe_ablageByteGleich() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = TresorTestAufbau.eingerichtet(ablage);
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("probe", TresorTestdaten.formatDaten()));
        byte[] datei = TresorTestAufbau.datei(ablage);
        int schreibungen = ablage.schreibungen();
        int lesungen = ablage.lesungen();

        for (String ungueltig : new String[] {"A", "1a", "a_b", "", "a".repeat(33), "-a", "a b",
            "ab" + (char) 0x00E4, "Probe", TresorTestdaten.MARKE}) {
            assertThrows(IllegalArgumentException.class, () -> tresor.eintragSchreiben(ungueltig, new byte[1]));
            assertThrows(IllegalArgumentException.class, () -> tresor.eintragLesen(ungueltig));
            assertThrows(IllegalArgumentException.class, () -> tresor.eintragEntfernen(ungueltig));
        }

        assertEquals(schreibungen, ablage.schreibungen());
        assertEquals(lesungen, ablage.lesungen(), "der Name wird vor jeder Ein- und Ausgabe geprueft");
        assertTrue(Arrays.equals(datei, TresorTestAufbau.datei(ablage)), "byte-gleich");
        assertEquals(TresorZustand.ENTSPERRT, tresor.zustand());
    }

    @Test
    void ungueltigerNameHatVorrangVorGesperrt_nullIstEinProgrammfehler() {
        Tresor gesperrt = TresorTestAufbau.offen(new SpeicherAblage());

        assertThrows(IllegalArgumentException.class, () -> gesperrt.eintragSchreiben("A", new byte[1]));
        assertThrows(NullPointerException.class, () -> gesperrt.eintragSchreiben(null, new byte[1]));
        assertThrows(NullPointerException.class, () -> gesperrt.eintragSchreiben("probe", null));
        assertThrows(NullPointerException.class, () -> gesperrt.eintragLesen(null));
        assertThrows(NullPointerException.class, () -> gesperrt.eintragEntfernen(null));
        assertEquals(TresorErgebnis.GESPERRT, gesperrt.eintragSchreiben("probe", new byte[1]));
    }

    @Test
    void einMebibyte_istGueltig_einByteMehr_wirdAbgelehnt_ablageByteGleich() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = TresorTestAufbau.eingerichtet(ablage);
        byte[] genau = new byte[Tresor.MAX_INHALT];
        new Random(SEED).nextBytes(genau);
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("gross", genau));
        assertTrue(gleich(genau, tresor.eintragLesen("gross"), "gross"), "1 MiB byte-gleich");
        byte[] datei = TresorTestAufbau.datei(ablage);
        int schreibungen = ablage.schreibungen();
        int lesungen = ablage.lesungen();

        assertEquals(TresorErgebnis.GRENZE_UEBERSCHRITTEN, tresor.eintragSchreiben("zweiter", new byte[1]));
        assertEquals(TresorErgebnis.GRENZE_UEBERSCHRITTEN, tresor.eintragSchreiben("gross", new byte[Tresor.MAX_INHALT
                + 1]));
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("gross", new byte[Tresor.MAX_INHALT]));

        assertEquals(schreibungen + 1, ablage.schreibungen(), "nur das gueltige Ersetzen schreibt");
        assertEquals(1_048_576, Tresor.MAX_INHALT);
        assertTrue(lesungen > 0);
        assertTrue(datei.length <= Tresor.MAX_DATEI, "Datei innerhalb der Lesegrenze");
    }

    @Test
    void abgelehnteGroesse_liestUndSchreibtNichts_dasPruefenGeschiehtVorDerEinAusgabe() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = TresorTestAufbau.eingerichtet(ablage);
        byte[] datei = TresorTestAufbau.datei(ablage);
        int schreibungen = ablage.schreibungen();
        int lesungen = ablage.lesungen();

        assertEquals(TresorErgebnis.GRENZE_UEBERSCHRITTEN, tresor.eintragSchreiben("probe",
                new byte[Tresor.MAX_INHALT + 1]));

        assertEquals(schreibungen, ablage.schreibungen());
        assertEquals(lesungen, ablage.lesungen());
        assertTrue(Arrays.equals(datei, TresorTestAufbau.datei(ablage)), "byte-gleich");
    }

    @Test
    void gesamtgroesseUeberMehrereEintraege_einByteZuViel_wirdAbgelehnt() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = TresorTestAufbau.eingerichtet(ablage);
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("eins", new byte[500_000]));
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("zwei", new byte[548_576]));
        byte[] datei = TresorTestAufbau.datei(ablage);
        int schreibungen = ablage.schreibungen();

        assertEquals(TresorErgebnis.GRENZE_UEBERSCHRITTEN, tresor.eintragSchreiben("drei", new byte[1]));
        assertEquals(TresorErgebnis.GRENZE_UEBERSCHRITTEN, tresor.eintragSchreiben("zwei", new byte[548_577]));

        assertEquals(schreibungen, ablage.schreibungen());
        assertTrue(Arrays.equals(datei, TresorTestAufbau.datei(ablage)), "byte-gleich");
        assertEquals(TresorErgebnis.OK, tresor.eintragEntfernen("zwei"));
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("drei", new byte[548_576]));
    }

    @Test
    void sechzehnEintraege_gueltig_derSiebzehnte_abgelehnt_ablageByteGleich() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = TresorTestAufbau.eingerichtet(ablage);
        for (int i = 0; i < 16; i++) {
            assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben(name(i), new byte[] {(byte) i}), "eintrag-" + i);
        }
        byte[] datei = TresorTestAufbau.datei(ablage);
        int schreibungen = ablage.schreibungen();

        assertEquals(TresorErgebnis.GRENZE_UEBERSCHRITTEN, tresor.eintragSchreiben("siebzehn", new byte[] {1}));

        assertEquals(schreibungen, ablage.schreibungen());
        assertTrue(Arrays.equals(datei, TresorTestAufbau.datei(ablage)), "byte-gleich");
        assertEquals(16, tresor.namen().namen().size());
        // ein vorhandener Name darf weiter ersetzt werden, ein Eintrag entfernt und ein neuer angelegt werden
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben(name(3), new byte[] {42}));
        assertEquals(TresorErgebnis.OK, tresor.eintragEntfernen(name(0)));
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("siebzehn", new byte[] {1}));
    }

    @Test
    void groessteGueltigeDatei_sechzehnLangeNamenUndEinMebibyte_hat1049232Byte_undEntsperrt() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = TresorTestAufbau.eingerichtet(ablage);
        String basis = "a" + "b".repeat(31);
        int rest = Tresor.MAX_INHALT;
        for (int i = 0; i < 16; i++) {
            String name = basis.substring(0, 30) + (char) ('a' + i / 10) + (char) ('a' + i % 10);
            int laenge = i == 15 ? rest : 65_536;
            rest -= laenge;
            assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben(name, new byte[laenge]), "eintrag-" + i);
        }

        assertEquals(0, rest);
        assertEquals(1_049_232, TresorTestAufbau.datei(ablage).length);
        Tresor neu = TresorTestAufbau.offen(ablage);
        assertEquals(TresorZustand.GESPERRT, neu.zustand());
        assertEquals(TresorErgebnis.OK, neu.entsperren(TresorTestdaten.passwortA()));
        assertEquals(16, neu.namen().namen().size());
    }

    @Test
    void konstantenDerSchnittstelle_stimmenMitDemFormatUeberein() {
        assertEquals(16, Tresor.MAX_EINTRAEGE);
        assertEquals(32, Tresor.MAX_NAME);
        assertEquals(1_049_600, Tresor.MAX_DATEI);
        assertEquals(100_000, Tresor.MIN_ITERATIONEN);
        assertEquals(1_000_000, Tresor.MAX_ITERATIONEN);
        assertEquals(1_000_000, Tresor.STANDARD_ITERATIONEN);
    }
}
