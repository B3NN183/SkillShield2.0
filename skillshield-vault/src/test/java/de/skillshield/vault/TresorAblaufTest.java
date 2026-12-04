package de.skillshield.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.vault.TresorTestdaten.SpeicherAblage;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/**
 * Zustaende, Handlungen und Abfolgen des Tresors (tresor-grundlage T-4; AK-1, AK-3, AK-5 bis AK-8, AK-11 bis AK-13,
 * AK-19, AK-20): Einrichten, Entsperren, falsches Passwort (auch 20 Mal, dann das richtige), Aendern, Zuruecksetzen,
 * "ohne Tresor fortgefahren", Sperren, Aktualisieren, Nebenlaeufigkeit. Alle Tests nutzen die In-Speicher-Ablage aus
 * {@code TresorTestdaten} und die Test-Iterationszahl 100 000. Meldungen nennen nur Fall-IDs.
 */
class TresorAblaufTest {

    private static final Set<TresorHandlung> NUR_EINRICHTEN = EnumSet.of(TresorHandlung.EINRICHTEN);
    private static final Set<TresorHandlung> GESPERRT = EnumSet.of(TresorHandlung.ENTSPERREN,
            TresorHandlung.ZURUECKSETZEN);
    private static final Set<TresorHandlung> NUR_ZURUECKSETZEN = EnumSet.of(TresorHandlung.ZURUECKSETZEN);
    private static final Set<TresorHandlung> ENTSPERRT = EnumSet.of(TresorHandlung.PASSWORT_AENDERN,
            TresorHandlung.ZURUECKSETZEN);

    private static byte[] muell() {
        byte[] b = new byte[200];
        Arrays.fill(b, (byte) 0x41);
        return b;
    }

    // ---------------------------------------------------------------------------------- Zustaende und Handlungen

    @Test
    void ohneDatei_istKeinTresor_dasSchreibenScheitert_nichtsAendertSich() {
        Tresor tresor = Tresor.ohneDatei();

        assertEquals(TresorZustand.KEIN_TRESOR, tresor.zustand());
        assertEquals(NUR_EINRICHTEN, tresor.handlungen());
        assertEquals(TresorErgebnis.NICHT_GESPEICHERT,
                tresor.einrichten(TresorTestdaten.passwortA(), TresorTestdaten.passwortA()));
        assertEquals(TresorZustand.KEIN_TRESOR, tresor.zustand());
        assertEquals(TresorErgebnis.GESPERRT, tresor.eintragSchreiben("probe", new byte[1]));
        assertEquals(TresorErgebnis.VERAENDERT, tresor.zuruecksetzen(TresorTestdaten.passwortA(),
                TresorTestdaten.passwortA()));
    }

    @Test
    void oeffnen_ohneDatei_liestEinmal_schreibtNichts_zeigtKeinTresor() {
        SpeicherAblage ablage = new SpeicherAblage();
        int ableitungen = Schluesselableitung.ableitungen();

        Tresor tresor = TresorTestAufbau.offen(ablage);

        assertEquals(TresorZustand.KEIN_TRESOR, tresor.zustand());
        assertEquals(NUR_EINRICHTEN, tresor.handlungen());
        assertEquals(1, ablage.lesungen());
        assertEquals(0, ablage.schreibungen());
        assertEquals(ableitungen, Schluesselableitung.ableitungen());
        assertEquals("Tresor[KEIN_TRESOR]", tresor.toString());
    }

    @Test
    void einrichten_ergibtEntsperrtenLeerenTresor_unddieDateiIstEinGueltigerTresor() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = TresorTestAufbau.offen(ablage);

        assertEquals(TresorErgebnis.OK, tresor.einrichten(TresorTestdaten.passwortA(), TresorTestdaten.passwortA()));

        assertEquals(TresorZustand.ENTSPERRT, tresor.zustand());
        assertEquals(ENTSPERRT, tresor.handlungen());
        assertEquals(1, ablage.schreibungen());
        Namensliste namen = tresor.namen();
        assertEquals(TresorErgebnis.OK, namen.ergebnis());
        assertEquals(List.of(), namen.namen());
        Kopf kopf = TresorTestAufbau.kopf(ablage);
        assertEquals(TresorTestdaten.TEST_ITERATIONEN, kopf.iterationen());
        ReferenzTresor.Ergebnis referenz = new ReferenzTresor().entschluesseln(TresorTestAufbau.datei(ablage),
                TresorTestdaten.passwortA());
        assertEquals(ReferenzTresor.Ausgang.OK, referenz.ausgang());
        assertTrue(referenz.eintraege().isEmpty(), "leer");
    }

    @Test
    void standardOeffnen_schreibtMitEinerMillionIterationen() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = Tresor.oeffnen(ablage::lesen, ablage::ersetzen);

        assertEquals(TresorErgebnis.OK, tresor.einrichten(TresorTestdaten.passwortA(), TresorTestdaten.passwortA()));

        assertEquals(1_000_000, TresorTestAufbau.kopf(ablage).iterationen());
        assertEquals(1_000_000, Tresor.STANDARD_ITERATIONEN);
    }

    @Test
    void oeffnenMitIterationen_nurImBereich100000Bis1000000() {
        SpeicherAblage ablage = new SpeicherAblage();

        for (int zuKlein : new int[] {0, 1, 99_999, -1, Integer.MIN_VALUE}) {
            assertThrows(IllegalArgumentException.class, () -> TresorTestAufbau.offen(ablage, zuKlein));
        }
        for (int zuGross : new int[] {1_000_001, Integer.MAX_VALUE}) {
            assertThrows(IllegalArgumentException.class, () -> TresorTestAufbau.offen(ablage, zuGross));
        }
        assertEquals(TresorZustand.KEIN_TRESOR, TresorTestAufbau.offen(ablage, 100_000).zustand());
        assertEquals(TresorZustand.KEIN_TRESOR, TresorTestAufbau.offen(ablage, 1_000_000).zustand());
        assertThrows(NullPointerException.class, () -> Tresor.oeffnen(null, ablage::ersetzen));
        assertThrows(NullPointerException.class, () -> Tresor.oeffnen(ablage::lesen, null));
    }

    @Test
    void zweiterTresor_aufDerselbenAblage_istGesperrt_undEntsperrtMitDemRichtigenPasswort() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor erster = TresorTestAufbau.eingerichtet(ablage);
        assertEquals(TresorErgebnis.OK, erster.eintragSchreiben("probe", TresorTestdaten.formatDaten()));
        assertEquals(TresorErgebnis.OK, erster.eintragSchreiben("zweiter", new byte[0]));
        erster.sperren();

        Tresor zweiter = TresorTestAufbau.offen(ablage);

        assertEquals(TresorZustand.GESPERRT, zweiter.zustand());
        assertEquals(GESPERRT, zweiter.handlungen());
        assertEquals(TresorErgebnis.GESPERRT, zweiter.eintragLesen("probe").ergebnis());
        int schreibungen = ablage.schreibungen();
        assertEquals(TresorErgebnis.OK, zweiter.entsperren(TresorTestdaten.passwortA()));
        assertEquals(TresorZustand.ENTSPERRT, zweiter.zustand());
        assertEquals(ENTSPERRT, zweiter.handlungen());
        assertEquals(schreibungen, ablage.schreibungen(), "Entsperren schreibt nie");
        assertEquals(List.of("probe", "zweiter"), zweiter.namen().namen());
        assertTrue(Arrays.equals(zweiter.eintragLesen("probe").inhalt().orElseThrow(), TresorTestdaten.formatDaten()),
                "probe byte-gleich");
        assertEquals(0, zweiter.eintragLesen("zweiter").inhalt().orElseThrow().length);
    }

    @Test
    void falschesPasswort_zwanzigMal_dannDasRichtige_dateiByteGleich_keineSperre() {
        SpeicherAblage ablage = TresorTestAufbau.ablageMitTresor();
        byte[] vorher = TresorTestAufbau.datei(ablage);
        int schreibungen = ablage.schreibungen();
        Tresor tresor = TresorTestAufbau.offen(ablage);
        char[] gross = TresorTestdaten.passwortA();
        gross[0] = Character.toLowerCase(gross[0]);
        char[] leerzeichenAmEnde = Arrays.copyOf(TresorTestdaten.passwortA(), TresorTestdaten.passwortA().length + 1);
        leerzeichenAmEnde[leerzeichenAmEnde.length - 1] = ' ';

        for (int i = 0; i < 20; i++) {
            char[] falsch;
            switch (i % 5) {
                case 0:
                    falsch = TresorTestdaten.passwortB();
                    break;
                case 1:
                    falsch = gross.clone();
                    break;
                case 2:
                    falsch = leerzeichenAmEnde.clone();
                    break;
                case 3:
                    falsch = new char[0];
                    break;
                default:
                    falsch = TresorTestdaten.passwortC();
                    break;
            }
            assertEquals(TresorErgebnis.PASSWORT_FALSCH_ODER_VERAENDERT, tresor.entsperren(falsch), "versuch-" + i);
            assertEquals(TresorZustand.GESPERRT, tresor.zustand(), "versuch-" + i);
        }

        assertTrue(Arrays.equals(vorher, TresorTestAufbau.datei(ablage)), "datei byte-gleich");
        assertEquals(schreibungen, ablage.schreibungen());
        assertEquals(TresorErgebnis.OK, tresor.entsperren(TresorTestdaten.passwortA()));
        assertEquals(TresorZustand.ENTSPERRT, tresor.zustand());
    }

    @Test
    void passwortAusserhalbDerLaenge_beimEntsperren_istSofortFalsch_ohneAbleitung() {
        SpeicherAblage ablage = TresorTestAufbau.ablageMitTresor();
        Tresor tresor = TresorTestAufbau.offen(ablage);
        int ableitungen = Schluesselableitung.ableitungen();

        assertEquals(TresorErgebnis.PASSWORT_FALSCH_ODER_VERAENDERT, tresor.entsperren(TresorTestdaten.passwortZuKurz()));
        assertEquals(TresorErgebnis.PASSWORT_FALSCH_ODER_VERAENDERT, tresor.entsperren(TresorTestdaten.passwortZuLang()));
        assertEquals(TresorErgebnis.PASSWORT_FALSCH_ODER_VERAENDERT, tresor.entsperren(new char[0]));
        assertEquals(TresorErgebnis.PASSWORT_FALSCH_ODER_VERAENDERT, tresor.entsperren(new char[] {' ', ' '}));

        assertEquals(ableitungen, Schluesselableitung.ableitungen(), "keine Ableitung");
        assertEquals(TresorZustand.GESPERRT, tresor.zustand());
    }

    @Test
    void nichtLesbareDatei_istNichtLesbar_keineAbleitung_keinSchreiben_nurZuruecksetzen() {
        SpeicherAblage ablage = new SpeicherAblage(muell());
        int ableitungen = Schluesselableitung.ableitungen();

        Tresor tresor = TresorTestAufbau.offen(ablage);

        assertEquals(TresorZustand.NICHT_LESBAR, tresor.zustand());
        assertEquals(NUR_ZURUECKSETZEN, tresor.handlungen());
        assertEquals(TresorErgebnis.NICHT_LESBAR, tresor.entsperren(TresorTestdaten.passwortA()));
        assertEquals(TresorZustand.NICHT_LESBAR, tresor.zustand());
        assertEquals(ableitungen, Schluesselableitung.ableitungen());
        assertEquals(0, ablage.schreibungen());
        assertTrue(Arrays.equals(muell(), TresorTestAufbau.datei(ablage)), "byte-gleich");
        assertEquals(TresorErgebnis.GESPERRT, tresor.eintragLesen("probe").ergebnis());
    }

    @Test
    void lesefehler_istNichtLesbar_nichtKeinTresor_unddannWiederGesperrt() {
        SpeicherAblage ablage = TresorTestAufbau.ablageMitTresor();
        ablage.lesefehlerSetzen(true);

        Tresor tresor = TresorTestAufbau.offen(ablage);

        assertEquals(TresorZustand.NICHT_LESBAR, tresor.zustand());
        assertEquals(TresorErgebnis.NICHT_LESBAR, tresor.entsperren(TresorTestdaten.passwortA()));
        ablage.lesefehlerSetzen(false);
        tresor.aktualisieren();
        assertEquals(TresorZustand.GESPERRT, tresor.zustand());
        assertEquals(TresorErgebnis.OK, tresor.entsperren(TresorTestdaten.passwortA()));
    }

    @Test
    void leserDerNullLiefertOderRuntimeExceptionWirft_istNichtLesbar() {
        Tresor nullLeser = Tresor.oeffnenMitIterationen(() -> null, inhalt -> { }, 100_000);
        Tresor wirft = Tresor.oeffnenMitIterationen(() -> {
            throw new IllegalStateException("x");
        }, inhalt -> { }, 100_000);

        assertEquals(TresorZustand.NICHT_LESBAR, nullLeser.zustand());
        assertEquals(TresorZustand.NICHT_LESBAR, wirft.zustand());
        assertEquals(TresorErgebnis.NICHT_LESBAR, wirft.entsperren(TresorTestdaten.passwortA()));
    }

    @Test
    void entsperren_ohneDateiInzwischen_istVeraendert_unddasMenueFolgt() {
        SpeicherAblage ablage = TresorTestAufbau.ablageMitTresor();
        // die Datei verschwindet, nachdem der Tresor sie als gesperrt erkannt hat
        AtomicBoolean weg = new AtomicBoolean(false);
        Tresor verschwindend = Tresor.oeffnenMitIterationen(
                () -> weg.get() ? Optional.empty() : ablage.lesen(), ablage::ersetzen, 100_000);
        assertEquals(TresorZustand.GESPERRT, verschwindend.zustand());
        weg.set(true);

        assertEquals(TresorErgebnis.VERAENDERT, verschwindend.entsperren(TresorTestdaten.passwortA()));
        assertEquals(TresorZustand.KEIN_TRESOR, verschwindend.zustand());
        assertEquals(NUR_EINRICHTEN, verschwindend.handlungen());
    }

    // ---------------------------------------------------------------------------------- Zuruecksetzen

    @Test
    void zuruecksetzen_ausGesperrt_ersetztDurchLeerenTresor_neuerSalt_altesPasswortGiltNicht() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor erster = TresorTestAufbau.eingerichtet(ablage);
        assertEquals(TresorErgebnis.OK, erster.eintragSchreiben("probe", TresorTestdaten.formatDaten()));
        erster.sperren();
        byte[] altesSalt = TresorTestAufbau.kopf(ablage).salt();
        Tresor tresor = TresorTestAufbau.offen(ablage);

        assertEquals(TresorErgebnis.OK, tresor.zuruecksetzen(TresorTestdaten.passwortB(), TresorTestdaten.passwortB()));

        assertEquals(TresorZustand.ENTSPERRT, tresor.zustand());
        assertEquals(List.of(), tresor.namen().namen());
        assertFalse(Arrays.equals(altesSalt, TresorTestAufbau.kopf(ablage).salt()), "neuer Salt");
        Tresor pruefer = TresorTestAufbau.offen(ablage);
        assertEquals(TresorErgebnis.PASSWORT_FALSCH_ODER_VERAENDERT, pruefer.entsperren(TresorTestdaten.passwortA()));
        assertEquals(TresorErgebnis.OK, pruefer.entsperren(TresorTestdaten.passwortB()));
        assertEquals(List.of(), pruefer.namen().namen());
    }

    @Test
    void zuruecksetzen_ausNichtLesbar_undMitUngueltigemNeuenPasswort_nichtsGeschrieben() {
        SpeicherAblage ablage = new SpeicherAblage(muell());
        Tresor tresor = TresorTestAufbau.offen(ablage);

        assertEquals(TresorErgebnis.PASSWORT_ZU_KURZ,
                tresor.zuruecksetzen(TresorTestdaten.passwortZuKurz(), TresorTestdaten.passwortZuKurz()));
        assertEquals(TresorErgebnis.WIEDERHOLUNG_ABWEICHEND,
                tresor.zuruecksetzen(TresorTestdaten.passwortA(), TresorTestdaten.passwortB()));
        assertEquals(0, ablage.schreibungen());
        assertTrue(Arrays.equals(muell(), TresorTestAufbau.datei(ablage)), "byte-gleich");
        assertEquals(TresorZustand.NICHT_LESBAR, tresor.zustand());

        assertEquals(TresorErgebnis.OK, tresor.zuruecksetzen(TresorTestdaten.passwortA(), TresorTestdaten.passwortA()));
        assertEquals(TresorZustand.ENTSPERRT, tresor.zustand());
        assertEquals(1, ablage.schreibungen());
        assertEquals(TresorErgebnis.OK, TresorTestAufbau.offen(ablage).entsperren(TresorTestdaten.passwortA()));
    }

    @Test
    void zuruecksetzen_ausEntsperrt_leertDenInhalt() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = TresorTestAufbau.eingerichtet(ablage);
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("probe", TresorTestdaten.formatDaten()));

        assertEquals(TresorErgebnis.OK, tresor.zuruecksetzen(TresorTestdaten.passwortB(), TresorTestdaten.passwortB()));

        assertEquals(TresorZustand.ENTSPERRT, tresor.zustand());
        assertEquals(List.of(), tresor.namen().namen());
        assertTrue(tresor.eintragLesen("probe").inhalt().isEmpty(), "alter Inhalt ist weg");
    }

    // ---------------------------------------------------------------------------------- Passwort aendern

    @Test
    void passwortAendern_neuesPasswortGilt_altesNicht_eintraegeByteGleich_neuerSaltUndNonce() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = TresorTestAufbau.eingerichtet(ablage);
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("probe", TresorTestdaten.formatDaten()));
        byte[] datei = TresorTestAufbau.datei(ablage);
        Kopf vorher = TresorTestAufbau.kopf(ablage);

        assertEquals(TresorErgebnis.OK, tresor.passwortAendern(TresorTestdaten.passwortA(),
                TresorTestdaten.passwortB(), TresorTestdaten.passwortB()));

        assertFalse(Arrays.equals(datei, TresorTestAufbau.datei(ablage)), "Datei neu");
        Kopf nachher = TresorTestAufbau.kopf(ablage);
        assertFalse(Arrays.equals(vorher.salt(), nachher.salt()), "neuer Salt");
        assertFalse(Arrays.equals(vorher.nonce(), nachher.nonce()), "neue Nonce");
        assertEquals(TresorZustand.ENTSPERRT, tresor.zustand());
        assertTrue(Arrays.equals(tresor.eintragLesen("probe").inhalt().orElseThrow(), TresorTestdaten.formatDaten()),
                "gleiche Sitzung liest weiter");
        Tresor pruefer = TresorTestAufbau.offen(ablage);
        assertEquals(TresorErgebnis.PASSWORT_FALSCH_ODER_VERAENDERT, pruefer.entsperren(TresorTestdaten.passwortA()));
        assertEquals(TresorErgebnis.OK, pruefer.entsperren(TresorTestdaten.passwortB()));
        assertTrue(Arrays.equals(pruefer.eintragLesen("probe").inhalt().orElseThrow(), TresorTestdaten.formatDaten()),
                "probe byte-gleich");
    }

    @Test
    void passwortAendern_falschesAltesPasswort_odersRegelverstoss_nichtsGeschrieben_bleibtEntsperrt() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = TresorTestAufbau.eingerichtet(ablage);
        byte[] datei = TresorTestAufbau.datei(ablage);
        int schreibungen = ablage.schreibungen();
        byte[] schluessel = tresor.schluesselFeldFuerTests().clone();

        assertEquals(TresorErgebnis.PASSWORT_FALSCH_ODER_VERAENDERT, tresor.passwortAendern(
                TresorTestdaten.passwortC(), TresorTestdaten.passwortB(), TresorTestdaten.passwortB()));
        assertEquals(TresorErgebnis.PASSWORT_FALSCH_ODER_VERAENDERT, tresor.passwortAendern(new char[0],
                TresorTestdaten.passwortB(), TresorTestdaten.passwortB()));
        assertEquals(TresorErgebnis.PASSWORT_ZU_KURZ, tresor.passwortAendern(TresorTestdaten.passwortA(),
                TresorTestdaten.passwortZuKurz(), TresorTestdaten.passwortZuKurz()));
        assertEquals(TresorErgebnis.PASSWORT_ZU_LANG, tresor.passwortAendern(TresorTestdaten.passwortA(),
                TresorTestdaten.passwortZuLang(), TresorTestdaten.passwortZuLang()));
        assertEquals(TresorErgebnis.PASSWORT_LEER, tresor.passwortAendern(TresorTestdaten.passwortA(), new char[0],
                new char[0]));
        assertEquals(TresorErgebnis.WIEDERHOLUNG_ABWEICHEND, tresor.passwortAendern(TresorTestdaten.passwortA(),
                TresorTestdaten.passwortB(), TresorTestdaten.passwortC()));

        assertEquals(schreibungen, ablage.schreibungen());
        assertTrue(Arrays.equals(datei, TresorTestAufbau.datei(ablage)), "byte-gleich");
        assertEquals(TresorZustand.ENTSPERRT, tresor.zustand());
        assertTrue(Arrays.equals(schluessel, tresor.schluesselFeldFuerTests()), "Schluessel unveraendert");
        assertEquals(TresorErgebnis.OK, TresorTestAufbau.offen(ablage).entsperren(TresorTestdaten.passwortA()));
    }

    @Test
    void passwortAendern_nichtEntsperrt_istGesperrt() {
        SpeicherAblage ablage = TresorTestAufbau.ablageMitTresor();
        Tresor tresor = TresorTestAufbau.offen(ablage);
        int schreibungen = ablage.schreibungen();

        assertEquals(TresorErgebnis.GESPERRT, tresor.passwortAendern(TresorTestdaten.passwortA(),
                TresorTestdaten.passwortB(), TresorTestdaten.passwortB()));
        assertEquals(schreibungen, ablage.schreibungen());
    }

    @Test
    void entsperren_wennSchonEntsperrt_pruefetNurDasPasswort() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = TresorTestAufbau.eingerichtet(ablage);
        int schreibungen = ablage.schreibungen();

        assertEquals(TresorErgebnis.OK, tresor.entsperren(TresorTestdaten.passwortA()));
        assertEquals(TresorErgebnis.PASSWORT_FALSCH_ODER_VERAENDERT, tresor.entsperren(TresorTestdaten.passwortB()));
        assertEquals(TresorZustand.ENTSPERRT, tresor.zustand());
        assertEquals(schreibungen, ablage.schreibungen());
    }

    // ---------------------------------------------------------------------------------- ohne Tresor fortfahren

    @Test
    void ohneTresorFortfahren_inJedemZustand_nurDerMerker_nichtsGelesenOderGeschrieben() {
        SpeicherAblage keine = new SpeicherAblage();
        SpeicherAblage vorhanden = TresorTestAufbau.ablageMitTresor();
        SpeicherAblage kaputt = new SpeicherAblage(muell());
        Object[][] faelle = {{keine, NUR_EINRICHTEN}, {vorhanden, GESPERRT}, {kaputt, NUR_ZURUECKSETZEN}};
        for (int i = 0; i < faelle.length; i++) {
            SpeicherAblage ablage = (SpeicherAblage) faelle[i][0];
            Tresor tresor = TresorTestAufbau.offen(ablage);
            int lesungen = ablage.lesungen();
            int schreibungen = ablage.schreibungen();
            byte[] vorher = ablage.inhaltKopie().orElse(null);

            tresor.ohneTresorFortfahren();

            assertEquals(TresorZustand.OHNE_TRESOR_FORTGEFAHREN, tresor.zustand(), "fall-" + i);
            assertEquals(faelle[i][1], tresor.handlungen(), "fall-" + i);
            assertEquals(lesungen, ablage.lesungen(), "fall-" + i);
            assertEquals(schreibungen, ablage.schreibungen(), "fall-" + i);
            assertTrue(Arrays.equals(vorher, ablage.inhaltKopie().orElse(null)), "fall-" + i);
            assertEquals(TresorErgebnis.GESPERRT, tresor.eintragSchreiben("probe", new byte[1]), "fall-" + i);
        }
    }

    @Test
    void ohneTresorFortfahren_dannEntsperren_loeschtDenMerker() {
        SpeicherAblage ablage = TresorTestAufbau.ablageMitTresor();
        Tresor tresor = TresorTestAufbau.offen(ablage);
        tresor.ohneTresorFortfahren();

        assertEquals(TresorErgebnis.OK, tresor.entsperren(TresorTestdaten.passwortA()));
        assertEquals(TresorZustand.ENTSPERRT, tresor.zustand());
        tresor.sperren();
        assertEquals(TresorZustand.GESPERRT, tresor.zustand(), "Merker ist weg");
    }

    @Test
    void ohneTresorFortfahren_dannEinrichtenOderZuruecksetzen_loeschtDenMerker() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = TresorTestAufbau.offen(ablage);
        tresor.ohneTresorFortfahren();
        assertEquals(TresorErgebnis.OK, tresor.einrichten(TresorTestdaten.passwortA(), TresorTestdaten.passwortA()));
        assertEquals(TresorZustand.ENTSPERRT, tresor.zustand());
        tresor.sperren();
        assertEquals(TresorZustand.GESPERRT, tresor.zustand());

        SpeicherAblage kaputt = new SpeicherAblage(muell());
        Tresor t2 = TresorTestAufbau.offen(kaputt);
        t2.ohneTresorFortfahren();
        assertEquals(TresorErgebnis.OK, t2.zuruecksetzen(TresorTestdaten.passwortA(), TresorTestdaten.passwortA()));
        t2.sperren();
        assertEquals(TresorZustand.GESPERRT, t2.zustand());
    }

    @Test
    void ohneTresorFortfahren_wennEntsperrt_aendertNichts() {
        Tresor tresor = TresorTestAufbau.eingerichtet(new SpeicherAblage());

        tresor.ohneTresorFortfahren();

        assertEquals(TresorZustand.ENTSPERRT, tresor.zustand());
        tresor.sperren();
        assertEquals(TresorZustand.GESPERRT, tresor.zustand());
    }

    // ---------------------------------------------------------------------------------- Sperren

    @Test
    void sperren_ueberschreibtDenSchluessel_undJedeEintragsoperationIstGesperrt() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = TresorTestAufbau.eingerichtet(ablage);
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("probe", TresorTestdaten.formatDaten()));
        byte[] feld = tresor.schluesselFeldFuerTests();
        assertNotNull(feld);
        assertFalse(TresorTestAufbau.istNull(feld), "vorher gefuellt");
        int schreibungen = ablage.schreibungen();
        int lesungen = ablage.lesungen();

        tresor.sperren();

        assertTrue(TresorTestAufbau.istNull(feld), "Schluesselbytes ueberschrieben");
        assertEquals(null, tresor.schluesselFeldFuerTests());
        assertEquals(TresorZustand.GESPERRT, tresor.zustand());
        assertEquals(GESPERRT, tresor.handlungen());
        assertEquals(TresorErgebnis.GESPERRT, tresor.eintragLesen("probe").ergebnis());
        assertTrue(tresor.eintragLesen("probe").inhalt().isEmpty(), "kein Inhalt");
        assertEquals(TresorErgebnis.GESPERRT, tresor.namen().ergebnis());
        assertEquals(TresorErgebnis.GESPERRT, tresor.eintragSchreiben("probe", new byte[1]));
        assertEquals(TresorErgebnis.GESPERRT, tresor.eintragEntfernen("probe"));
        assertEquals(TresorErgebnis.GESPERRT, tresor.passwortAendern(TresorTestdaten.passwortA(),
                TresorTestdaten.passwortB(), TresorTestdaten.passwortB()));
        assertEquals(schreibungen, ablage.schreibungen());
        assertEquals(lesungen, ablage.lesungen(), "gesperrt liest nichts");
    }

    @Test
    void nachDemSperren_verlangtEinNeuerStartWiederDasPasswort() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = TresorTestAufbau.eingerichtet(ablage);
        tresor.sperren();

        Tresor neuerStart = TresorTestAufbau.offen(ablage);

        assertEquals(TresorZustand.GESPERRT, neuerStart.zustand());
        assertEquals(TresorErgebnis.GESPERRT, neuerStart.eintragLesen("probe").ergebnis());
        assertEquals(TresorErgebnis.PASSWORT_FALSCH_ODER_VERAENDERT, neuerStart.entsperren(
                TresorTestdaten.passwortB()));
        assertEquals(TresorErgebnis.OK, neuerStart.entsperren(TresorTestdaten.passwortA()));
    }

    @Test
    void sperren_ohneSchluessel_aendertDenZustandNicht() {
        Tresor keiner = TresorTestAufbau.offen(new SpeicherAblage());
        Tresor kaputt = TresorTestAufbau.offen(new SpeicherAblage(muell()));

        keiner.sperren();
        kaputt.sperren();

        assertEquals(TresorZustand.KEIN_TRESOR, keiner.zustand());
        assertEquals(TresorZustand.NICHT_LESBAR, kaputt.zustand());
    }

    // ---------------------------------------------------------------------------------- aktualisieren

    @Test
    void aktualisieren_folgtEinemZweitenProgramm_nurStruktur_keineAbleitung() throws IOException {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor erster = TresorTestAufbau.offen(ablage);
        assertEquals(TresorZustand.KEIN_TRESOR, erster.zustand());
        TresorTestAufbau.eingerichtet(ablage).sperren();
        byte[] gueltig = TresorTestAufbau.datei(ablage);
        int ableitungen = Schluesselableitung.ableitungen();

        erster.aktualisieren();

        assertEquals(TresorZustand.GESPERRT, erster.zustand());
        assertEquals(GESPERRT, erster.handlungen());
        // ein zweites Programm macht die Datei kaputt, danach stellt es sie wieder her
        ablage.ersetzen(muell());
        erster.aktualisieren();
        assertEquals(TresorZustand.NICHT_LESBAR, erster.zustand());
        assertEquals(NUR_ZURUECKSETZEN, erster.handlungen());
        ablage.ersetzen(gueltig);
        erster.aktualisieren();
        assertEquals(TresorZustand.GESPERRT, erster.zustand());
        assertEquals(ableitungen, Schluesselableitung.ableitungen(), "aktualisieren leitet nie ab");
    }

    @Test
    void aktualisieren_wennEntsperrt_liestNichts() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = TresorTestAufbau.eingerichtet(ablage);
        int lesungen = ablage.lesungen();

        tresor.aktualisieren();

        assertEquals(lesungen, ablage.lesungen());
        assertEquals(TresorZustand.ENTSPERRT, tresor.zustand());
    }

    @Test
    void einrichten_wennDieDateiInzwischenExistiert_istVeraendert_nichtsGeschrieben() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor erster = TresorTestAufbau.offen(ablage);
        TresorTestAufbau.eingerichtet(ablage).sperren();
        byte[] datei = TresorTestAufbau.datei(ablage);
        int schreibungen = ablage.schreibungen();
        assertEquals(TresorZustand.KEIN_TRESOR, erster.zustand());

        assertEquals(TresorErgebnis.VERAENDERT,
                erster.einrichten(TresorTestdaten.passwortB(), TresorTestdaten.passwortB()));

        assertEquals(schreibungen, ablage.schreibungen());
        assertTrue(Arrays.equals(datei, TresorTestAufbau.datei(ablage)), "byte-gleich");
        assertEquals(TresorZustand.GESPERRT, erster.zustand());
        assertEquals(TresorErgebnis.OK, erster.entsperren(TresorTestdaten.passwortA()));
    }

    @Test
    void einrichten_wennSchonEntsperrt_istVeraendert_undBleibtEntsperrt() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = TresorTestAufbau.eingerichtet(ablage);
        int schreibungen = ablage.schreibungen();

        assertEquals(TresorErgebnis.VERAENDERT,
                tresor.einrichten(TresorTestdaten.passwortB(), TresorTestdaten.passwortB()));

        assertEquals(schreibungen, ablage.schreibungen());
        assertEquals(TresorZustand.ENTSPERRT, tresor.zustand());
    }

    // ---------------------------------------------------------------------------------- Nebenlaeufigkeit

    @Test
    void zustandUndHandlungen_sindOhneWartenLesbar_auchWaehrendEineHandlungDieSperreHaelt() throws Exception {
        SpeicherAblage ablage = new SpeicherAblage();
        CountDownLatch imLeser = new CountDownLatch(1);
        CountDownLatch weiter = new CountDownLatch(1);
        AtomicBoolean blockieren = new AtomicBoolean(false);
        Tresor tresor = Tresor.oeffnenMitIterationen(() -> {
            if (blockieren.get()) {
                imLeser.countDown();
                try {
                    weiter.await(30, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            return ablage.lesen();
        }, ablage::ersetzen, 100_000);
        assertEquals(TresorErgebnis.OK, tresor.einrichten(TresorTestdaten.passwortA(), TresorTestdaten.passwortA()));
        AtomicReference<Lesung> ergebnis = new AtomicReference<>();
        blockieren.set(true);
        Thread haelt = new Thread(() -> ergebnis.set(tresor.eintragLesen("probe")));
        haelt.start();
        assertTrue(imLeser.await(30, TimeUnit.SECONDS), "die Handlung haelt die Sperre");

        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
            assertEquals(TresorZustand.ENTSPERRT, tresor.zustand());
            assertEquals(ENTSPERRT, tresor.handlungen());
            assertEquals("Tresor[ENTSPERRT]", tresor.toString());
        });

        weiter.countDown();
        haelt.join(30_000);
        assertEquals(TresorErgebnis.OK, ergebnis.get().ergebnis());
    }

    @Test
    void handlungenAusVielenFaeden_laufenNacheinander_keinEintragGehtVerloren_dieDateiIstGueltig()
            throws Exception {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = TresorTestAufbau.eingerichtet(ablage);
        int faeden = 4;
        int proFaden = 10;
        List<Thread> alle = new ArrayList<>();
        List<Throwable> fehler = new ArrayList<>();
        for (int f = 0; f < faeden; f++) {
            String name = "faden" + f;
            Thread t = new Thread(() -> {
                try {
                    for (int i = 0; i < proFaden; i++) {
                        TresorErgebnis e = tresor.eintragSchreiben(name, new byte[] {(byte) i});
                        if (e != TresorErgebnis.OK || tresor.zustand() != TresorZustand.ENTSPERRT) {
                            throw new IllegalStateException("ergebnis");
                        }
                        tresor.namen();
                    }
                } catch (RuntimeException e) {
                    synchronized (fehler) {
                        fehler.add(e);
                    }
                }
            });
            alle.add(t);
            t.start();
        }
        for (Thread t : alle) {
            t.join(60_000);
        }

        assertTrue(fehler.isEmpty(), "keine Fehler in den Faeden");
        assertEquals(List.of("faden0", "faden1", "faden2", "faden3"), tresor.namen().namen());
        for (int f = 0; f < faeden; f++) {
            byte[] daten = tresor.eintragLesen("faden" + f).inhalt().orElseThrow();
            assertEquals(1, daten.length);
            assertEquals(proFaden - 1, daten[0]);
        }
        assertEquals(ReferenzTresor.Ausgang.OK, new ReferenzTresor().entschluesseln(TresorTestAufbau.datei(ablage),
                TresorTestdaten.passwortA()).ausgang());
    }

    @Test
    void erlaubteHandlungen_sindUnveraenderlich() {
        Tresor tresor = TresorTestAufbau.offen(new SpeicherAblage());

        assertThrows(UnsupportedOperationException.class, () -> tresor.handlungen().add(TresorHandlung.ENTSPERREN));
        assertThrows(UnsupportedOperationException.class, () -> tresor.handlungen().clear());
    }

    @Test
    void leserUndSchreiber_sindFunktionaleSchnittstellen_dieFehlerOhneUrsacheMelden() {
        Tresor.Leser leser = () -> {
            throw new IOException("Tresordatei");
        };
        Tresor.Schreiber schreiber = inhalt -> {
            throw new IOException("Tresordatei");
        };

        assertEquals(TresorZustand.NICHT_LESBAR, Tresor.oeffnenMitIterationen(leser, schreiber, 100_000).zustand());
    }
}
