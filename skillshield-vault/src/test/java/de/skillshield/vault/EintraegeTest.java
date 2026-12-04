package de.skillshield.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.vault.Eintraege.Pruefung;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.SortedMap;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/**
 * Klartext des Tresors: Eintraege bauen und zerlegen, Namensregel, Grenzen (tresor-grundlage T-3; AK-22, AK-23, D-6,
 * D-7). Die Referenz ({@link ReferenzTresor#klartext}) dient als zweite Meinung zum Aufbau. Meldungen nennen nur
 * Fall-IDs.
 */
class EintraegeTest {

    private static final String NAME_ZEICHEN = "abcdefghijklmnopqrstuvwxyz0123456789-";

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

    private static String zufallsName(Random zufall) {
        int laenge = 1 + zufall.nextInt(Eintraege.MAX_NAME);
        StringBuilder name = new StringBuilder();
        name.append((char) ('a' + zufall.nextInt(26)));
        for (int i = 1; i < laenge; i++) {
            name.append(NAME_ZEICHEN.charAt(zufall.nextInt(NAME_ZEICHEN.length())));
        }
        return name.toString();
    }

    // ---------------------------------------------------------------------------------- Roundtrip

    @Test
    void roundtrip_tausendZufaelligeTresore_sindByteGleich_undStimmenMitDerReferenzUeberein() {
        Random zufall = new Random(20_261_204L);
        for (int lauf = 0; lauf < 1000; lauf++) {
            SortedMap<String, byte[]> eintraege = new TreeMap<>();
            int anzahl = zufall.nextInt(Eintraege.MAX_EINTRAEGE + 1);
            while (eintraege.size() < anzahl) {
                int laenge = zufall.nextInt(4) == 0 ? 0 : zufall.nextInt(2000);
                byte[] daten = new byte[laenge];
                zufall.nextBytes(daten);
                eintraege.put(zufallsName(zufall), daten);
            }

            byte[] klartext = Eintraege.bauen(eintraege);
            Optional<SortedMap<String, byte[]>> zerlegt = Eintraege.zerlegen(klartext);

            assertTrue(zerlegt.isPresent(), "lauf-" + lauf);
            assertTrue(inhaltGleich(eintraege, zerlegt.get()), "inhalt-lauf-" + lauf);
            assertTrue(Arrays.equals(ReferenzTresor.klartext(eintraege), klartext), "referenz-lauf-" + lauf);
            assertTrue(ReferenzTresor.zerlegeKlartext(klartext).isPresent(), "referenz-zerlegt-lauf-" + lauf);
        }
    }

    @Test
    void roundtrip_alleBytewerte_leereDaten_undLeererTresor() {
        byte[] alle = new byte[256 * 4];
        for (int i = 0; i < alle.length; i++) {
            alle[i] = (byte) i;
        }
        SortedMap<String, byte[]> eintraege = new TreeMap<>();
        eintraege.put("alle", alle);
        eintraege.put("leer", new byte[0]);

        Optional<SortedMap<String, byte[]>> zerlegt = Eintraege.zerlegen(Eintraege.bauen(eintraege));

        assertTrue(zerlegt.isPresent());
        assertTrue(inhaltGleich(eintraege, zerlegt.get()), "alle-bytewerte");
        assertTrue(Arrays.equals(new byte[] {0}, Eintraege.bauen(new TreeMap<>())), "leerer-tresor");
        assertTrue(Eintraege.zerlegen(new byte[] {0}).orElseThrow().isEmpty(), "leerer-tresor-zerlegt");
    }

    @Test
    void bauen_sortiertAufsteigendNachName_auchBeiUnsortierterEingabe() {
        Map<String, byte[]> eingabe = new HashMap<>();
        eingabe.put("b", new byte[] {2});
        eingabe.put("a0", new byte[] {3});
        eingabe.put("a-", new byte[] {4});
        eingabe.put("a", new byte[] {1});

        byte[] klartext = Eintraege.bauen(eingabe);

        assertTrue(Arrays.equals(ReferenzTresor.klartext(eingabe), klartext), "referenz");
        SortedMap<String, byte[]> zerlegt = Eintraege.zerlegen(klartext).orElseThrow();
        assertEquals(List.of("a", "a-", "a0", "b"), List.copyOf(zerlegt.keySet()));
    }

    @Test
    void ergebnisse_sindKopien() {
        byte[] daten = {1, 2, 3};
        SortedMap<String, byte[]> eintraege = new TreeMap<>();
        eintraege.put("probe", daten);
        byte[] klartext = Eintraege.bauen(eintraege);
        daten[0] = 9;
        SortedMap<String, byte[]> zerlegt = Eintraege.zerlegen(klartext).orElseThrow();
        zerlegt.get("probe")[1] = 9;

        assertEquals(1, Eintraege.zerlegen(klartext).orElseThrow().get("probe")[0]);
        assertEquals(2, Eintraege.zerlegen(klartext).orElseThrow().get("probe")[1]);
    }

    // ---------------------------------------------------------------------------------- Namen (AK-23)

    @Test
    void namen_gueltige_werdenAkzeptiert() {
        String name32 = "a" + "0123456789abcdefghijklmnopqrstu".substring(0, 31);
        String[] gueltig = {"a", "z", "probe", "a-", "a0", "a-b-c", name32, "begriffe"};
        for (String name : gueltig) {
            assertTrue(Eintraege.gueltigerName(name), "gueltig-" + name.length() + "-" + name.charAt(0));
        }
        assertEquals(32, name32.length());
    }

    @Test
    void namen_ungueltige_werdenAbgelehnt() {
        String[] ungueltig = {"A", "1a", "a_b", "", "a".repeat(33), "-a", "a b", "a.b", "ab\n",
            Character.toString(0xE4), "aB", "a/b", "a\\b"};
        for (int i = 0; i < ungueltig.length; i++) {
            assertFalse(Eintraege.gueltigerName(ungueltig[i]), "ungueltig-" + i);
        }
        assertFalse(Eintraege.gueltigerName(null));
    }

    @Test
    void bauen_ungueltigerName_wirftMitFestemText_ohneDenNamenZuNennen() {
        Map<String, byte[]> eintraege = new TreeMap<>();
        eintraege.put("TresorMarke7Q", new byte[0]);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> Eintraege.bauen(eintraege));

        assertEquals("name", e.getMessage());
        assertEquals(Pruefung.NAME_UNGUELTIG, Eintraege.pruefen(eintraege));
    }

    // ---------------------------------------------------------------------------------- Grenzen (AK-23)

    private static Map<String, byte[]> eintraegeAnzahl(int anzahl) {
        Map<String, byte[]> m = new TreeMap<>();
        for (int i = 0; i < anzahl; i++) {
            m.put("e" + (char) ('a' + i), new byte[0]);
        }
        return m;
    }

    @Test
    void grenze_sechzehnEintraege_gueltig_siebzehn_abgelehnt() {
        assertEquals(Pruefung.OK, Eintraege.pruefen(eintraegeAnzahl(16)));
        assertEquals(Pruefung.ZU_VIELE_EINTRAEGE, Eintraege.pruefen(eintraegeAnzahl(17)));
        assertTrue(Eintraege.zerlegen(Eintraege.bauen(eintraegeAnzahl(16))).isPresent());
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> Eintraege.bauen(eintraegeAnzahl(17)));
        assertEquals("eintraege", e.getMessage());
    }

    @Test
    void grenze_einMebibyteGueltig_einByteMehrAbgelehnt_ueberAlleEintraegeSummiert() {
        Map<String, byte[]> genau = new TreeMap<>();
        genau.put("a", new byte[Eintraege.MAX_INHALT]);
        Map<String, byte[]> eins = new TreeMap<>();
        eins.put("a", new byte[Eintraege.MAX_INHALT + 1]);
        Map<String, byte[]> verteilt = new TreeMap<>();
        verteilt.put("a", new byte[Eintraege.MAX_INHALT / 2]);
        verteilt.put("b", new byte[Eintraege.MAX_INHALT / 2 + 1]);
        Map<String, byte[]> verteiltGenau = new TreeMap<>();
        verteiltGenau.put("a", new byte[Eintraege.MAX_INHALT / 2]);
        verteiltGenau.put("b", new byte[Eintraege.MAX_INHALT / 2]);

        assertEquals(Pruefung.OK, Eintraege.pruefen(genau));
        assertEquals(Pruefung.ZU_GROSS, Eintraege.pruefen(eins));
        assertEquals(Pruefung.ZU_GROSS, Eintraege.pruefen(verteilt));
        assertEquals(Pruefung.OK, Eintraege.pruefen(verteiltGenau));
        assertEquals(Eintraege.MAX_INHALT + 7, Eintraege.bauen(genau).length);
        assertEquals("daten", assertThrows(IllegalArgumentException.class,
                () -> Eintraege.bauen(eins)).getMessage());
    }

    @Test
    void grenze_groessterKlartext_hat1049169Byte() {
        SortedMap<String, byte[]> eintraege = new TreeMap<>();
        for (int i = 0; i < 16; i++) {
            String name = (char) ('a' + i) + "-09-az-0123456789abcdefghijklmnopqrstuvwxyz";
            eintraege.put(name.substring(0, 32), new byte[65_536]);
        }

        byte[] klartext = Eintraege.bauen(eintraege);

        assertEquals(1_049_169, klartext.length);
        assertEquals(Eintraege.MAX_KLARTEXT, klartext.length);
        assertTrue(Eintraege.zerlegen(klartext).isPresent());
    }

    @Test
    void nullWerte_sindProgrammfehler() {
        assertEquals("eintraege", assertThrows(NullPointerException.class,
                () -> Eintraege.bauen(null)).getMessage());
        Map<String, byte[]> mitNull = new HashMap<>();
        mitNull.put("a", null);
        assertEquals("daten", assertThrows(NullPointerException.class,
                () -> Eintraege.bauen(mitNull)).getMessage());
    }

    // ---------------------------------------------------------------------------------- Zerlegen: Verstoesse

    private static byte[] bytes(int... werte) {
        byte[] b = new byte[werte.length];
        for (int i = 0; i < werte.length; i++) {
            b[i] = (byte) werte[i];
        }
        return b;
    }

    @Test
    void zerlegen_jederVerstoss_ergibtLeer_nieEinTeilergebnis() {
        byte[][] faelle = {
            new byte[0],
            bytes(1),
            bytes(0, 0),
            bytes(255),
            bytes(17),
            // ein Eintrag "a" mit Daten abc, danach ein Nachlauf-Byte
            bytes(1, 1, 'a', 0, 0, 0, 3, 'a', 'b', 'c', 0),
            // Datenlaenge groesser als der Rest
            bytes(1, 1, 'a', 0, 0, 0, 5, 1, 2),
            // Datenlaenge 4294967295
            bytes(1, 1, 'a', 255, 255, 255, 255, 1, 2, 3),
            // Namenslaenge 0
            bytes(1, 0, 0, 0, 0, 0),
            // Name A (Grossbuchstabe)
            bytes(1, 1, 'A', 0, 0, 0, 0),
            // Name 1a (Ziffer vorn)
            bytes(1, 2, '1', 'a', 0, 0, 0, 0),
            // Name a_b
            bytes(1, 3, 'a', '_', 'b', 0, 0, 0, 0),
            // Name nicht ASCII
            bytes(1, 2, 0xC3, 0xA4, 0, 0, 0, 0),
            // Name 33 Zeichen
            namensLaenge33(),
            // doppelter Name
            bytes(2, 1, 'a', 0, 0, 0, 0, 1, 'a', 0, 0, 0, 0),
            // absteigende Namen
            bytes(2, 1, 'b', 0, 0, 0, 0, 1, 'a', 0, 0, 0, 0),
            // absteigend nach Bytevergleich: a0 vor a-
            bytes(2, 2, 'a', '0', 0, 0, 0, 0, 2, 'a', '-', 0, 0, 0, 0),
            // abgeschnitten mitten in der Datenlaenge
            bytes(1, 1, 'a', 0, 0),
            // Eintrag angekuendigt, Rest fehlt
            bytes(2, 1, 'a', 0, 0, 0, 0)};
        for (int i = 0; i < faelle.length; i++) {
            assertTrue(Eintraege.zerlegen(faelle[i]).isEmpty(), "verstoss-" + i);
        }
        assertTrue(Eintraege.zerlegen(null).isEmpty());
    }

    private static byte[] namensLaenge33() {
        byte[] b = new byte[1 + 1 + 33 + 4];
        b[0] = 1;
        b[1] = 33;
        Arrays.fill(b, 2, 35, (byte) 'a');
        return b;
    }

    @Test
    void zerlegen_summeUeberEinMebibyte_istNichtLesbar() {
        // zwei Eintraege mit je 524 289 Byte Daten: die Summe uebersteigt 1 MiB um 2 Byte
        byte[] klartext = new byte[1 + 2 * (1 + 1 + 4 + 524_289)];
        klartext[0] = 2;
        int pos = 1;
        for (char name : new char[] {'a', 'b'}) {
            klartext[pos++] = 1;
            klartext[pos++] = (byte) name;
            klartext[pos++] = 0;
            klartext[pos++] = 8;
            klartext[pos++] = 0;
            klartext[pos++] = 1;
            pos += 524_289;
        }

        assertTrue(Eintraege.zerlegen(klartext).isEmpty());
    }

    @Test
    void zerlegen_klartextUeberDemGroessten_istNichtLesbar() {
        assertTrue(Eintraege.zerlegen(new byte[Eintraege.MAX_KLARTEXT + 1]).isEmpty());
    }
}
