package de.skillshield.core.profil;

import static de.skillshield.core.profil.ProfilLeserHilfen.KOPF;
import static de.skillshield.core.profil.ProfilLeserHilfen.MARKE;
import static de.skillshield.core.profil.ProfilLeserHilfen.PRUEFSUMME;
import static de.skillshield.core.profil.ProfilLeserHilfen.enthaeltMarke;
import static de.skillshield.core.profil.ProfilLeserHilfen.ressource;
import static de.skillshield.core.profil.ProfilLeserHilfen.utf8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * Fuzz der Profilpruefung (AK-22): 10 000 zufaellig veraenderte Dateien (Byteaenderung, -einfuegung, -loeschung,
 * Abschneiden, Zeilenvertauschung; fester Seed; Ausgangspunkte Profil A und Profil B, auch mit Marke) werden entweder
 * fehlerfrei geladen oder mit Meldungen nach AK-21 abgelehnt. Es gibt nie eine andere Ausnahme, nie mehr als eine
 * Sekunde je Datei und nie einen Inhalt in den Meldungen. Dazu Dateien aus reinen Zufallsbytes und Grenzformen.
 */
class ProfilFuzzTest {

    private static final long SEED = 20_261_130L;
    private static final int LAEUFE = 10_000;
    private static final long GRENZE_NANOS = 1_000_000_000L;

    private static final String[] BRUCHSTUECKE = {"\n", "\r\n", "\r", "[X]\n", "[]\n", "wort = ", "praefix = ",
        "muster = ", "stufe = sicher\n", "kontext = a,b\n", "ausser = ", "anzeige = ", "domaene = ", "#", "=", "*",
        "?", "profil-version = 1\n", "profil-name = ", "\t", " ", ",", "[PFAD]\n", MARKE};

    private static final int[] BYTES = {0x0A, 0x0D, 0x00, 0xFF, 0x80, 0xC3, 0xE2, 0xF0, 0xED, '[', ']', '=', '#', ',',
        '*', '?', ' ', '\t', 'a', 'Z', '-', '_', '1'};

    private static byte[] mutiere(byte[] basis, Random zufall) {
        byte[] d = basis.clone();
        int n = 1 + zufall.nextInt(3);
        for (int k = 0; k < n; k++) {
            int art = zufall.nextInt(6);
            switch (art) {
                case 0 -> {
                    if (d.length > 0) {
                        d[zufall.nextInt(d.length)] = (byte) BYTES[zufall.nextInt(BYTES.length)];
                    }
                }
                case 1 -> {
                    byte[] neu = zufall.nextBoolean() ? new byte[] {(byte) BYTES[zufall.nextInt(BYTES.length)]}
                            : utf8(BRUCHSTUECKE[zufall.nextInt(BRUCHSTUECKE.length)]);
                    int pos = zufall.nextInt(d.length + 1);
                    byte[] r = new byte[d.length + neu.length];
                    System.arraycopy(d, 0, r, 0, pos);
                    System.arraycopy(neu, 0, r, pos, neu.length);
                    System.arraycopy(d, pos, r, pos + neu.length, d.length - pos);
                    d = r;
                }
                case 2 -> {
                    if (d.length > 0) {
                        int pos = zufall.nextInt(d.length);
                        int len = Math.min(1 + zufall.nextInt(5), d.length - pos);
                        byte[] r = new byte[d.length - len];
                        System.arraycopy(d, 0, r, 0, pos);
                        System.arraycopy(d, pos + len, r, pos, d.length - pos - len);
                        d = r;
                    }
                }
                case 3 -> d = Arrays.copyOf(d, zufall.nextInt(d.length + 1));
                case 4 -> d = zeilenTauschen(d, zufall);
                default -> {
                    int pos = zufall.nextInt(d.length + 1);
                    byte[] r = new byte[d.length * 2 > 600_000 ? d.length : d.length + (d.length - pos)];
                    if (r.length != d.length) {
                        System.arraycopy(d, 0, r, 0, d.length);
                        System.arraycopy(d, pos, r, d.length, d.length - pos);
                        d = r;
                    }
                }
            }
        }
        return d;
    }

    private static byte[] zeilenTauschen(byte[] d, Random zufall) {
        List<byte[]> zeilen = new ArrayList<>();
        int start = 0;
        for (int i = 0; i < d.length; i++) {
            if (d[i] == 0x0A) {
                zeilen.add(Arrays.copyOfRange(d, start, i + 1));
                start = i + 1;
            }
        }
        zeilen.add(Arrays.copyOfRange(d, start, d.length));
        if (zeilen.size() < 2) {
            return d;
        }
        int a = zufall.nextInt(zeilen.size());
        int b = zufall.nextInt(zeilen.size());
        byte[] tmp = zeilen.get(a);
        zeilen.set(a, zeilen.get(b));
        zeilen.set(b, tmp);
        int summe = 0;
        for (byte[] z : zeilen) {
            summe += z.length;
        }
        byte[] r = new byte[summe];
        int pos = 0;
        for (byte[] z : zeilen) {
            System.arraycopy(z, 0, r, pos, z.length);
            pos += z.length;
        }
        return r;
    }

    /**
     * Prueft ein Ergebnis nach AK-21 und zaehlt es: {@code zaehler[0]} geladene, {@code zaehler[1]} abgelehnte
     * Dateien; {@code arten} zaehlt die gemeldeten Fehlerarten.
     */
    private static void pruefeErgebnis(String id, byte[] daten, ProfilZustand z, int[] zaehler,
            Map<Fehlerart, Integer> arten) {
        assertFalse(enthaeltMarke(z.toString()), id);
        if (z.art() == ProfilZustand.Art.GELADEN) {
            zaehler[0]++;
            assertTrue(z.fehler().isEmpty(), id);
            assertEquals(PRUEFSUMME, z.pruefsumme(), id);
            return;
        }
        assertEquals(ProfilZustand.Art.FEHLERHAFT, z.art(), id);
        zaehler[1]++;
        List<ProfilFehler> f = z.fehler();
        assertTrue(f.size() >= 1 && f.size() <= ProfilLeser.MAX_GEMELDET, id);
        int zeilen = 1;
        for (byte b : daten) {
            if (b == 0x0A) {
                zeilen++;
            }
        }
        int vorher = 0;
        for (ProfilFehler pf : f) {
            assertTrue(pf.zeile() >= vorher, id + ": aufsteigend");
            vorher = pf.zeile();
            assertTrue(pf.zeile() <= zeilen, id + ": Zeile im Bereich");
            assertFalse(enthaeltMarke(pf.toString()) || enthaeltMarke(pf.art().text()), id);
            arten.merge(pf.art(), 1, Integer::sum);
        }
    }

    @Test
    void zehntausendMutationen_keineFremdeAusnahme_jeDateiUnterEinerSekunde_keinInhaltInMeldungen() {
        byte[] a = ressource("profil-a.txt");
        byte[] b = ressource("profil-b.txt");
        byte[] aMarke = utf8(new String(a, java.nio.charset.StandardCharsets.UTF_8) + "# " + MARKE + "\nwort = "
                + MARKE + "x\n");
        byte[] bMarke = utf8(new String(b, java.nio.charset.StandardCharsets.UTF_8).replace("ArvisPro", MARKE));
        byte[][] basen = {a, b, aMarke, bMarke};
        Random zufall = new Random(SEED);
        int[] zaehler = new int[2];
        Map<Fehlerart, Integer> arten = new EnumMap<>(Fehlerart.class);
        long laengste = 0;
        for (int i = 0; i < LAEUFE; i++) {
            byte[] daten = mutiere(basen[zufall.nextInt(basen.length)], zufall);
            String id = "Lauf " + i;
            long t0 = System.nanoTime();
            ProfilZustand z;
            try {
                z = ProfilLeser.lesen(daten, PRUEFSUMME);
            } catch (Throwable e) {
                throw new AssertionError(id + ": unerwartete Ausnahme " + e.getClass().getSimpleName());
            }
            long dauer = System.nanoTime() - t0;
            laengste = Math.max(laengste, dauer);
            assertTrue(dauer < GRENZE_NANOS, id + ": Laufzeit");
            pruefeErgebnis(id, daten, z, zaehler, arten);
            if (i % 250 == 0) {
                ProfilZustand z2 = ProfilLeser.lesen(daten, PRUEFSUMME);
                assertEquals(z.toString(), z2.toString(), id + ": deterministisch");
                assertEquals(z.fehler(), z2.fehler(), id + ": deterministisch");
            }
        }
        assertTrue(zaehler[0] > 100, "Es gibt geladene Dateien: " + zaehler[0]);
        assertTrue(zaehler[1] > 1_000, "Es gibt abgelehnte Dateien: " + zaehler[1]);
        assertTrue(arten.size() >= 8, "Viele Fehlerarten kommen vor: " + arten.size());
        assertTrue(laengste < GRENZE_NANOS);
    }

    @Test
    void zufallsbytes_keineFremdeAusnahme_hoechstensZehnFehler() {
        Random zufall = new Random(SEED + 1);
        int[] zaehler = new int[2];
        Map<Fehlerart, Integer> arten = new EnumMap<>(Fehlerart.class);
        for (int i = 0; i < 2_000; i++) {
            byte[] daten = new byte[zufall.nextInt(3_000)];
            zufall.nextBytes(daten);
            if (i % 3 == 0) {
                for (int k = 0; k < daten.length; k++) {
                    daten[k] = (byte) (0x20 + (daten[k] & 0x3F));
                    if (daten[k] == 0x40 && k % 7 == 0) {
                        daten[k] = 0x0A;
                    }
                }
            }
            pruefeErgebnis("Zufall " + i, daten, ProfilLeser.lesen(daten, PRUEFSUMME), zaehler, arten);
        }
        assertEquals(0, zaehler[0]);
    }

    @Test
    void grenzformen_jeDateiUnterEinerSekunde() {
        List<byte[]> dateien = new ArrayList<>();
        byte[] eins = new byte[ProfilLeser.MAX_BYTES];
        Arrays.fill(eins, (byte) 'a');
        dateien.add(eins);
        byte[] umbrueche = new byte[ProfilLeser.MAX_BYTES];
        Arrays.fill(umbrueche, (byte) 0x0A);
        dateien.add(umbrueche);
        byte[] klammern = new byte[ProfilLeser.MAX_BYTES];
        Arrays.fill(klammern, (byte) '[');
        dateien.add(klammern);
        byte[] fehlerzeilen = new byte[ProfilLeser.MAX_BYTES];
        for (int i = 0; i < fehlerzeilen.length; i++) {
            fehlerzeilen[i] = i % 2 == 0 ? (byte) 'x' : 0x0A;
        }
        dateien.add(fehlerzeilen);
        StringBuilder dubletten = new StringBuilder(KOPF).append("[A]\n");
        while (dubletten.length() < ProfilLeser.MAX_BYTES - 20) {
            dubletten.append("wort = Abcde\n");
        }
        dateien.add(utf8(dubletten.toString()));
        StringBuilder abschnitte = new StringBuilder(KOPF);
        for (int i = 0; abschnitte.length() < ProfilLeser.MAX_BYTES - 20; i++) {
            abschnitte.append("[A").append(i).append("]\n");
        }
        dateien.add(utf8(abschnitte.toString()));
        StringBuilder lang = new StringBuilder(KOPF).append("[A]\n");
        while (lang.length() < ProfilLeser.MAX_BYTES - 700) {
            lang.append("kontext = ").append("a,".repeat(250)).append("a\n");
        }
        dateien.add(utf8(lang.toString()));
        for (int i = 0; i < dateien.size(); i++) {
            long t0 = System.nanoTime();
            ProfilZustand z = ProfilLeser.lesen(dateien.get(i), PRUEFSUMME);
            long dauer = System.nanoTime() - t0;
            assertTrue(dauer < GRENZE_NANOS, "Grenzform " + i);
            assertTrue(z.fehler().size() <= ProfilLeser.MAX_GEMELDET, "Grenzform " + i);
        }
    }
}
