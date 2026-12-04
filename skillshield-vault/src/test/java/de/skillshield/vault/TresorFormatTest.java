package de.skillshield.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.vault.TresorFormat.Ausgang;
import de.skillshield.vault.TresorFormat.Entschluesselt;
import de.skillshield.vault.TresorStrukturFaelle.Erwartung;
import de.skillshield.vault.TresorStrukturFaelle.Fall;
import de.skillshield.vault.TresorStrukturFaelle.KlartextFall;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestReporter;

/**
 * Kopf bauen und pruefen, ver- und entschluesseln (tresor-grundlage T-3; AK-9, AK-15, AK-17, AK-18, AK-19, AK-38).
 * Die Pruefungen laufen gegen die eingefrorenen Vektoren und den Katalog der Strukturfaelle. Meldungen nennen nur
 * Fall-IDs, nie Bytes, Passwoerter oder Inhalt.
 */
class TresorFormatTest {

    private static final long GRENZE_NICHT_LESBAR_NANOS = 500L * 1_000_000L;

    private static SortedMap<String, byte[]> probe() {
        SortedMap<String, byte[]> m = new TreeMap<>();
        m.put("probe", TresorTestdaten.formatDaten());
        return m;
    }

    private static byte[] schluesselDesFormatvektors() {
        return Schluesselableitung.ableiten(TresorTestdaten.passwortA(), TresorTestdaten.formatSalt(),
                TresorTestdaten.TEST_ITERATIONEN);
    }

    // ---------------------------------------------------------------------------------- Struktur (AK-9)

    @Test
    void katalog_jederStrukturfall_wirdOhneAbleitungInUnter500msBeurteilt() {
        int geprueft = 0;
        for (Fall fall : TresorStrukturFaelle.alle()) {
            boolean erwartetLesbar = fall.erwartung() == Erwartung.STRUKTUR_LESBAR;
            assertEquals(erwartetLesbar, TresorFormat.pruefeStruktur(fall.datei()).isPresent(), fall.id());
            if (!erwartetLesbar) {
                int vorher = Schluesselableitung.ableitungen();
                long start = System.nanoTime();
                Entschluesselt e = TresorFormat.entschluesseln(fall.datei(), TresorTestdaten.passwortA());
                long dauer = System.nanoTime() - start;
                assertEquals(Ausgang.NICHT_LESBAR, e.ausgang(), fall.id());
                assertTrue(e.eintraege().isEmpty(), fall.id());
                assertEquals(vorher, Schluesselableitung.ableitungen(), fall.id());
                assertTrue(dauer < GRENZE_NICHT_LESBAR_NANOS, fall.id());
            }
            geprueft++;
        }
        assertEquals(TresorPruefstandTest.ANZAHL_STRUKTURFAELLE, geprueft);
    }

    @Test
    void struktur_nullUndLeereDatei_sindNichtLesbar() {
        assertTrue(TresorFormat.pruefeStruktur(null).isEmpty());
        assertTrue(TresorFormat.pruefeStruktur(new byte[0]).isEmpty());
        assertEquals(Ausgang.NICHT_LESBAR,
                TresorFormat.entschluesseln(new byte[0], TresorTestdaten.passwortA()).ausgang());
    }

    @Test
    void struktur_formatvektor_liefertDieKopfwerte() {
        Optional<Kopf> kopf = TresorFormat.pruefeStruktur(TresorTestdaten.formatvektor100k());

        assertTrue(kopf.isPresent());
        assertEquals(100_000, kopf.get().iterationen());
        assertEquals(30, kopf.get().chiffratLaenge());
        assertTrue(Arrays.equals(TresorTestdaten.formatSalt(), kopf.get().salt()), "salt");
        assertTrue(Arrays.equals(TresorTestdaten.formatNonce(), kopf.get().nonce()), "nonce");
    }

    @Test
    void struktur_grenzen_stimmenMitDemPlan() {
        assertEquals(47, TresorFormat.KOPF_BYTES);
        assertEquals(63, TresorFormat.MIN_DATEI);
        assertEquals(1_049_600, TresorFormat.MAX_DATEI);
        assertEquals(16, TresorFormat.MIN_CHIFFRAT);
        assertEquals(1_049_185, TresorFormat.MAX_CHIFFRAT);
        assertEquals(1_049_169, Eintraege.MAX_KLARTEXT);
        assertEquals(100_000, TresorFormat.MIN_ITERATIONEN);
        assertEquals(1_000_000, TresorFormat.MAX_ITERATIONEN);
        assertEquals(1_000_000, TresorFormat.STANDARD_ITERATIONEN);
    }

    // ---------------------------------------------------------------------------------- Kopf

    @Test
    void kopfBauen_istByteGleichMitDemKopfDesFormatvektors() {
        byte[] kopf = TresorFormat.kopfBauen(100_000, TresorTestdaten.formatSalt(), TresorTestdaten.formatNonce(),
                30);

        assertEquals(47, kopf.length);
        assertTrue(Arrays.equals(Arrays.copyOf(TresorTestdaten.formatvektor100k(), 47), kopf), "kopf-100k");
        byte[] kopfEineMillion = TresorFormat.kopfBauen(1_000_000, TresorTestdaten.formatSalt(),
                TresorTestdaten.formatNonce(), 30);
        assertTrue(Arrays.equals(Arrays.copyOf(TresorTestdaten.formatvektor1M(), 47), kopfEineMillion), "kopf-1M");
    }

    @Test
    void kopfBauen_ungueltigeAngaben_werfenMitFestemText() {
        byte[] salt = TresorTestdaten.formatSalt();
        byte[] nonce = TresorTestdaten.formatNonce();

        assertEquals("iterationen", assertThrows(IllegalArgumentException.class,
                () -> TresorFormat.kopfBauen(99_999, salt, nonce, 30)).getMessage());
        assertEquals("iterationen", assertThrows(IllegalArgumentException.class,
                () -> TresorFormat.kopfBauen(1_000_001, salt, nonce, 30)).getMessage());
        assertEquals("salt", assertThrows(IllegalArgumentException.class,
                () -> TresorFormat.kopfBauen(100_000, new byte[15], nonce, 30)).getMessage());
        assertEquals("nonce", assertThrows(IllegalArgumentException.class,
                () -> TresorFormat.kopfBauen(100_000, salt, new byte[11], 30)).getMessage());
        assertEquals("laenge", assertThrows(IllegalArgumentException.class,
                () -> TresorFormat.kopfBauen(100_000, salt, nonce, 15)).getMessage());
        assertEquals("laenge", assertThrows(IllegalArgumentException.class,
                () -> TresorFormat.kopfBauen(100_000, salt, nonce, 1_049_186)).getMessage());
    }

    @Test
    void kopf_nenntKeinenWert_undGibtNurKopienHeraus() {
        Kopf kopf = TresorFormat.pruefeStruktur(TresorTestdaten.formatvektor100k()).orElseThrow();

        assertEquals("Kopf", kopf.toString());
        kopf.salt()[0] = 99;
        kopf.nonce()[0] = 99;
        assertEquals(0, kopf.salt()[0]);
        assertEquals(0x10, kopf.nonce()[0]);
        Kopf eineMillion = TresorFormat.pruefeStruktur(TresorTestdaten.formatvektor1M()).orElseThrow();
        assertEquals(1_000_000, eineMillion.iterationen());
        assertNotEquals(kopf.iterationen(), eineMillion.iterationen());
    }

    // ---------------------------------------------------------------------------------- Ver- und Entschluesseln

    @Test
    void formatvektor_wirdMitDemRichtigenPasswortEntschluesselt() {
        Entschluesselt e = TresorFormat.entschluesseln(TresorTestdaten.formatvektor100k(),
                TresorTestdaten.passwortA());

        assertEquals(Ausgang.OK, e.ausgang());
        assertEquals(Set.of("probe"), e.eintraege().keySet());
        assertTrue(Arrays.equals(TresorTestdaten.formatDaten(), e.eintraege().get("probe")), "probe");
    }

    @Test
    void ableitungAusDemKopf_andereIterationszahlImKopf_ergibtAnderenSchluessel_undScheitertAnGcm() {
        // Kopf des 1 000 000er Vektors mit dem Chiffrat des 100 000er Vektors: anderer Schluessel (und andere AAD)
        byte[] vermischt = TresorTestdaten.formatvektor100k();
        System.arraycopy(TresorTestdaten.formatvektor1M(), 0, vermischt, 0, 47);

        assertEquals(Ausgang.PASSWORT_FALSCH_ODER_VERAENDERT,
                TresorFormat.entschluesseln(vermischt, TresorTestdaten.passwortA()).ausgang());
    }

    @Test
    void falschesPasswort_liefertNurDenAusgang_keinenTeilklartext() {
        int vorher = Schluesselableitung.ableitungen();
        Entschluesselt e = TresorFormat.entschluesseln(TresorTestdaten.formatvektor100k(),
                TresorTestdaten.passwortB());

        assertEquals(Ausgang.PASSWORT_FALSCH_ODER_VERAENDERT, e.ausgang());
        assertTrue(e.eintraege().isEmpty());
        assertEquals(vorher + 1, Schluesselableitung.ableitungen());
        assertEquals("Entschluesselt[PASSWORT_FALSCH_ODER_VERAENDERT]", e.toString());
    }

    @Test
    void entschluesseln_veraendertDasPasswortfeldNicht() {
        char[] passwort = TresorTestdaten.passwortA();
        char[] kopie = passwort.clone();

        TresorFormat.entschluesseln(TresorTestdaten.formatvektor100k(), passwort);

        assertTrue(Arrays.equals(kopie, passwort), "passwort-unveraendert");
    }

    @Test
    void klartextVerstoss_nachGueltigerEntschluesselung_istNichtLesbar_mitGenauEinerAbleitung() {
        for (KlartextFall fall : TresorStrukturFaelle.klartextFaelle()) {
            int vorher = Schluesselableitung.ableitungen();
            Entschluesselt e = TresorFormat.entschluesseln(fall.datei(), TresorTestdaten.passwortA());

            assertEquals(Ausgang.NICHT_LESBAR, e.ausgang(), fall.id());
            assertTrue(e.eintraege().isEmpty(), fall.id());
            assertEquals(vorher + 1, Schluesselableitung.ableitungen(), fall.id());
        }
    }

    @Test
    void verschluesseln_roundtrip_mitSchluesselOhneNeueAbleitung() {
        byte[] schluessel = schluesselDesFormatvektors();
        byte[] klartext = Eintraege.bauen(probe());
        int vorher = Schluesselableitung.ableitungen();

        byte[] datei = TresorFormat.verschluesseln(schluessel, TresorTestdaten.formatSalt(), 100_000, klartext);
        Entschluesselt e = TresorFormat.entschluesselnMitSchluessel(datei, schluessel);

        assertEquals(vorher, Schluesselableitung.ableitungen());
        assertEquals(Ausgang.OK, e.ausgang());
        assertTrue(Arrays.equals(TresorTestdaten.formatDaten(), e.eintraege().get("probe")), "probe");
        assertEquals(47 + klartext.length + 16, datei.length);
        assertTrue(TresorFormat.pruefeStruktur(datei).isPresent());
    }

    @Test
    void verschluesseln_tausendSchreibvorgaenge_tausendNoncesUndEinSalt() {
        byte[] schluessel = schluesselDesFormatvektors();
        byte[] klartext = Eintraege.bauen(probe());
        Set<String> nonces = new HashSet<>();
        Set<String> salts = new HashSet<>();
        for (int i = 0; i < 1000; i++) {
            byte[] datei = TresorFormat.verschluesseln(schluessel, TresorTestdaten.formatSalt(), 100_000, klartext);
            nonces.add(TresorTestdaten.hexVon(Arrays.copyOfRange(datei, 31, 43)));
            salts.add(TresorTestdaten.hexVon(Arrays.copyOfRange(datei, 15, 31)));
            assertEquals(Ausgang.OK, TresorFormat.entschluesselnMitSchluessel(datei, schluessel).ausgang());
        }

        assertEquals(1000, nonces.size());
        assertEquals(1, salts.size());
    }

    @Test
    void nonceStatistik_ueber1003Schreibvorgaenge_bitbalanceUndEindeutigkeitDerHaelften(TestReporter bericht) {
        byte[] schluessel = schluesselDesFormatvektors();
        byte[] klartext = Eintraege.bauen(probe());
        int n = 1003;
        int[] einsen = new int[96];
        Set<String> anfaenge = new HashSet<>();
        Set<String> enden = new HashSet<>();
        for (int i = 0; i < n; i++) {
            byte[] datei = TresorFormat.verschluesseln(schluessel, TresorTestdaten.formatSalt(), 100_000, klartext);
            byte[] nonce = Arrays.copyOfRange(datei, 31, 43);
            anfaenge.add(TresorTestdaten.hexVon(Arrays.copyOfRange(nonce, 0, 8)));
            enden.add(TresorTestdaten.hexVon(Arrays.copyOfRange(nonce, 4, 12)));
            for (int bit = 0; bit < 96; bit++) {
                if ((nonce[bit / 8] >> (7 - bit % 8) & 1) != 0) {
                    einsen[bit]++;
                }
            }
        }
        int min = Integer.MAX_VALUE;
        int max = 0;
        for (int zahl : einsen) {
            min = Math.min(min, zahl);
            max = Math.max(max, zahl);
        }

        bericht.publishEntry("nonce-einsen-je-bit-min-max", min + " bis " + max + " bei N=" + n);
        assertEquals(n, anfaenge.size());
        assertEquals(n, enden.size());
        assertTrue(min >= n / 2.0 - n / 10.0 && max <= n / 2.0 + n / 10.0, "bitbalance");
    }

    /** G-1: PBKDF2 statt Argon2id; festgehalten werden Verfahren, Standard und Schluessellaenge. */
    @Test
    void bekannteGrenze_g1_pbkdf2StattArgon2id_verfahrenStandardUndSchluessellaengeSindFestgehalten() {
        byte[] schluessel = Schluesselableitung.ableiten(TresorTestdaten.passwortA(), TresorTestdaten.formatSalt(),
                TresorTestdaten.TEST_ITERATIONEN);
        byte[] datei = TresorFormat.verschluesseln(schluessel, TresorTestdaten.formatSalt(),
                TresorTestdaten.TEST_ITERATIONEN, Eintraege.bauen(probe()));

        assertEquals(1, TresorFormat.VERFAHREN);
        assertEquals(1, datei[10]);
        assertEquals(1_000_000, TresorFormat.STANDARD_ITERATIONEN);
        assertEquals(32, Schluesselableitung.SCHLUESSEL_BYTES);
        assertEquals(32, schluessel.length);
        // das Verfahren ist PBKDF2-HMAC-SHA-256: dieselbe Rechnung der Referenz ergibt denselben Schluessel
        assertTrue(Arrays.equals(ReferenzTresor.schluessel(TresorTestdaten.passwortA(), TresorTestdaten.formatSalt(),
                100_000L), schluessel), "pbkdf2-referenz");
        // Argon2id und jede Speicherhaerte gibt es nicht: nur die Iterationszahl bestimmt den Aufwand (G-1)
        assertEquals(1_000_000, TresorFormat.MAX_ITERATIONEN);
    }

    /** G-5: Die Datei ist als Tresor erkennbar: Kennung, Parameter und ungefaehre Groesse stehen im Klartext. */
    @Test
    void bekannteGrenze_g5_dieDateiIstAlsTresorErkennbar_kennungUndGroesse() {
        byte[] schluessel = Schluesselableitung.ableiten(TresorTestdaten.passwortA(), TresorTestdaten.formatSalt(),
                TresorTestdaten.TEST_ITERATIONEN);
        byte[] kennung = {0x53, 0x4B, 0x53, 0x48, 0x54, 0x52, 0x45, 0x53};
        SortedMap<String, byte[]> eintraege = probe();
        byte[] klartext = Eintraege.bauen(eintraege);
        byte[] leer = TresorFormat.verschluesseln(schluessel, TresorTestdaten.formatSalt(),
                TresorTestdaten.TEST_ITERATIONEN, Eintraege.bauen(new TreeMap<>()));
        byte[] mitEintrag = TresorFormat.verschluesseln(schluessel, TresorTestdaten.formatSalt(),
                TresorTestdaten.TEST_ITERATIONEN, klartext);

        assertTrue(Arrays.equals(kennung, Arrays.copyOf(leer, 8)), "kennung-leer");
        assertTrue(Arrays.equals(kennung, Arrays.copyOf(mitEintrag, 8)), "kennung-eintrag");
        assertEquals(64, leer.length);
        assertEquals(klartext.length + 63, mitEintrag.length);
    }

    @Test
    void neuerSalt_ist16Byte_undJederAufrufIstAnders() {
        Set<String> salts = new HashSet<>();
        for (int i = 0; i < 1000; i++) {
            byte[] salt = TresorFormat.neuerSalt();
            assertEquals(16, salt.length);
            salts.add(TresorTestdaten.hexVon(salt));
        }

        assertEquals(1000, salts.size());
    }

    @Test
    void verschluesseln_ungueltigeEingaben_werfenMitFestemText() {
        byte[] schluessel = schluesselDesFormatvektors();
        byte[] salt = TresorTestdaten.formatSalt();

        assertEquals("schluessel", assertThrows(IllegalArgumentException.class,
                () -> TresorFormat.verschluesseln(new byte[31], salt, 100_000, new byte[1])).getMessage());
        assertEquals("klartext", assertThrows(IllegalArgumentException.class,
                () -> TresorFormat.verschluesseln(schluessel, salt, 100_000, new byte[1_049_170])).getMessage());
        assertEquals("iterationen", assertThrows(IllegalArgumentException.class,
                () -> TresorFormat.verschluesseln(schluessel, salt, 99_999, new byte[1])).getMessage());
        assertEquals("salt", assertThrows(IllegalArgumentException.class,
                () -> TresorFormat.verschluesseln(schluessel, new byte[15], 100_000, new byte[1])).getMessage());
    }

    @Test
    void entschluesselnMitSchluessel_ungueltigerSchluessel_wirftMitFestemText() {
        assertEquals("schluessel", assertThrows(IllegalArgumentException.class, () -> TresorFormat
                .entschluesselnMitSchluessel(TresorTestdaten.formatvektor100k(), new byte[16])).getMessage());
    }

    @Test
    void formatvektor_ueberDenEinstiegMitVorgaben_istByteGleich() {
        byte[] klartext = Eintraege.bauen(probe());
        byte[] schluessel = schluesselDesFormatvektors();

        byte[] datei100k = TresorFormat.verschluesselnMitVorgaben(schluessel, TresorTestdaten.formatSalt(),
                100_000, TresorTestdaten.formatNonce(), klartext);

        assertTrue(Arrays.equals(TresorTestdaten.formatvektor100k(), datei100k), "formatvektor-100k");
        assertFalse(Arrays.equals(TresorTestdaten.formatvektor1M(), datei100k));
    }

    @Test
    void format_verschluesseltEinenKlartextMaximalerLaenge_dieZerlegungPruftErstDenInhalt() {
        byte[] schluessel = schluesselDesFormatvektors();
        byte[] klartext = new byte[Eintraege.MAX_KLARTEXT];
        klartext[0] = 0;

        // ein Klartext dieser Laenge mit Nullen ist als Eintragsliste ungueltig (Nachlauf nach dem letzten Eintrag),
        // das Format selbst verschluesselt ihn trotzdem; die groesste Datei hat 1 049 232 Byte
        byte[] datei = TresorFormat.verschluesseln(schluessel, TresorTestdaten.formatSalt(), 100_000, klartext);

        assertEquals(1_049_232, datei.length);
        assertTrue(TresorFormat.pruefeStruktur(datei).isPresent());
        assertEquals(Ausgang.NICHT_LESBAR, TresorFormat.entschluesselnMitSchluessel(datei, schluessel).ausgang());
    }
}
