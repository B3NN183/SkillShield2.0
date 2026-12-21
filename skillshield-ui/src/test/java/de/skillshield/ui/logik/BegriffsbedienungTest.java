package de.skillshield.ui.logik;

import static de.skillshield.ui.logik.BegriffeTestAufbau.NAME;
import static de.skillshield.ui.logik.BegriffeTestAufbau.ablageMit;
import static de.skillshield.ui.logik.BegriffeTestAufbau.entsperrt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.profil.EigeneBegriffe;
import de.skillshield.core.profil.EigeneBegriffeTestdaten;
import de.skillshield.ui.TresorTestAufbau;
import de.skillshield.ui.TresorTestAufbau.Aussenwelt;
import de.skillshield.vault.Lesung;
import de.skillshield.vault.Tresor;
import de.skillshield.vault.TresorErgebnis;
import de.skillshield.vault.TresorTestdaten.SpeicherAblage;
import de.skillshield.vault.TresorZustand;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Die Bedienung der eigenen Begriffe (eigene-begriffe T-4, Plan 1.6 bis 1.8): alle sechs Zustaende mit Texten und
 * Sperrgruenden (AK-2, AK-4, AK-6), die Lesezeitpunkte (nie beim Scan, nur ueber den Tresor), kein Schreiben ohne
 * Merken und Entfernen, ein nicht lesbarer Eintrag bleibt byte-gleich (AK-5, G-7), die Folgezustaende nach
 * "veraendert" (Begriffe und Erkenner in jedem verworfen), die Behandlung eines Eintrags, der den Begriff nicht mehr
 * aufnimmt, und das Ueberschreiben der Bytes nach Gebrauch. Alles in der In-Speicher-Ablage aus
 * {@code TresorTestdaten}; alle Begriffe sind erfunden, Vergleiche von Inhalten laufen ueber
 * {@code assertTrue(...equals..., "Fall")}.
 */
class BegriffsbedienungTest {

    private static final Begriffsart PROGRAMM = new Begriffsart("PROGRAMM", "Programm");
    private static final Begriffsart HOST = new Begriffsart("HOST", "Server");
    private static final String WORT = "NeuWortQ7";

    private static byte[] datei(SpeicherAblage ablage) {
        return ablage.inhaltKopie().orElseThrow();
    }

    private static boolean gleich(byte[] a, byte[] b) {
        return Arrays.equals(a, b);
    }

    private static byte[] mitMarke() {
        return EigeneBegriffe.leer().mitBegriff(EigeneBegriffeTestdaten.MARKE, "PROGRAMM", "Programm").inhalt();
    }

    // ------------------------------------------------------------------ Zustaende und Texte

    @Test
    void zustaende_alleSechsWerte_mitFestenTexten() {
        Begriffsbedienung kein = new Begriffsbedienung(TresorTestAufbau.keinTresor());
        Begriffsbedienung gesperrt = new Begriffsbedienung(TresorTestAufbau.gesperrt());
        Begriffsbedienung ohne = new Begriffsbedienung(TresorTestAufbau.ohneTresorFortgefahren());
        Begriffsbedienung nichtLesbar = new Begriffsbedienung(TresorTestAufbau.nichtLesbar());
        Begriffsbedienung angewendet = new Begriffsbedienung(entsperrt(ablageMit(EigeneBegriffeTestdaten.e1())));
        Begriffsbedienung unlesbar = new Begriffsbedienung(entsperrt(ablageMit(
                EigeneBegriffeTestdaten.utf8("kein Eintrag " + EigeneBegriffeTestdaten.MARKE))));

        assertEquals(Begriffszustand.TRESOR_NICHT_EINGERICHTET, kein.zustand());
        assertEquals(Begriffszustand.TRESOR_GESPERRT, gesperrt.zustand());
        assertEquals(Begriffszustand.OHNE_TRESOR_FORTGEFAHREN, ohne.zustand());
        assertEquals(Begriffszustand.TRESORDATEI_NICHT_LESBAR, nichtLesbar.zustand());
        assertEquals(Begriffszustand.ANGEWENDET, angewendet.zustand());
        assertEquals(Begriffszustand.BEGRIFFE_NICHT_LESBAR, unlesbar.zustand());

        assertEquals("Keine eigenen Begriffe angewendet (optional)", kein.statustext());
        assertEquals("Eigene Begriffe werden nicht angewendet: Tresor gesperrt", gesperrt.statustext());
        assertEquals("Eigene Begriffe werden nicht angewendet: ohne Tresor fortgefahren", ohne.statustext());
        assertEquals("Eigene Begriffe werden nicht angewendet: Tresordatei nicht lesbar", nichtLesbar.statustext());
        assertEquals("Eigene Begriffe: 2", angewendet.statustext());
        assertEquals("Eigene Begriffe werden nicht angewendet: Begriffe nicht lesbar", unlesbar.statustext());
    }

    @Test
    void sperrgruende_nurAusserAngewendet_festUndVerschieden() {
        List<Begriffsbedienung> nichtAngewendet = List.of(new Begriffsbedienung(TresorTestAufbau.keinTresor()),
                new Begriffsbedienung(TresorTestAufbau.gesperrt()),
                new Begriffsbedienung(TresorTestAufbau.ohneTresorFortgefahren()),
                new Begriffsbedienung(TresorTestAufbau.nichtLesbar()),
                new Begriffsbedienung(entsperrt(ablageMit(EigeneBegriffeTestdaten.utf8("kein Eintrag")))));
        Set<String> gruende = new HashSet<>();
        for (Begriffsbedienung b : nichtAngewendet) {
            String grund = b.sperrgrund().orElseThrow();
            assertFalse(grund.isBlank());
            gruende.add(grund);
            assertEquals(0, b.anzahl());
            assertTrue(b.erkenner().isEmpty());
            assertTrue(b.begriffe().isEmpty());
            assertTrue(b.anzeigenamen().isEmpty());
        }
        assertEquals(5, gruende.size(), "je Zustand ein eigener Sperrgrund");
        assertEquals(Texte.BEGRIFFE_SPERRE_KEIN_TRESOR, nichtAngewendet.get(0).sperrgrund().orElseThrow());
        assertEquals(Texte.BEGRIFFE_SPERRE_NICHT_LESBAR, nichtAngewendet.get(4).sperrgrund().orElseThrow());
        assertTrue(new Begriffsbedienung(entsperrt(ablageMit(null))).sperrgrund().isEmpty(), "angewendet: kein Grund");
    }

    @Test
    void ak2_keinEintragUndNurKopf_nullBegriffe_nichtsGeschrieben_erkennerLeer() {
        for (byte[] inhalt : new byte[][] {null, EigeneBegriffeTestdaten.nurKopf()}) {
            SpeicherAblage ablage = ablageMit(inhalt);
            int schreibungen = ablage.schreibungen();
            byte[] vorher = datei(ablage);
            Begriffsbedienung b = new Begriffsbedienung(entsperrt(ablage));
            b.neuLesen();
            assertEquals("Eigene Begriffe: 0", b.statustext());
            assertEquals(Begriffszustand.ANGEWENDET, b.zustand());
            assertTrue(b.erkenner().isEmpty(), "kein Erkenner ohne Begriffe");
            assertEquals(schreibungen, ablage.schreibungen(), "nichts geschrieben");
            assertTrue(gleich(vorher, datei(ablage)), "Datei byte-gleich");
        }
    }

    @Test
    void ak2_e1_zweiBegriffe_erkennerLiefertDieFunde() {
        Begriffsbedienung b = new Begriffsbedienung(entsperrt(ablageMit(EigeneBegriffeTestdaten.e1())));
        assertEquals(2, b.anzahl());
        var funde = b.erkenner().orElseThrow().detect(BegriffeTestAufbau.SATZ);
        assertEquals(2, funde.size());
        assertEquals("PROGRAMM", funde.get(0).type().name());
        assertEquals("HOST", funde.get(1).type().name());
        assertEquals(EigeneBegriffe.QUELLE, funde.get(0).source());
        assertEquals(2, b.begriffe().size());
        assertEquals(2, b.anzeigenamen().size());
    }

    // ------------------------------------------------------------------ Lesezeitpunkte, kein Schreiben

    @Test
    void lesezeitpunkte_nurNeuLesenLiest_ZustandUndAbfragenNie() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Begriffsbedienung b = new Begriffsbedienung(entsperrt(ablage));
        int lesungen = ablage.lesungen();
        for (int i = 0; i < 20; i++) {
            b.zustand();
            b.statustext();
            b.sperrgrund();
            b.anzahl();
            b.erkenner();
            b.anzeigenamen();
            b.begriffe();
            b.pruefeNeu("Irgendwort");
            assertNotNull(b.toString());
        }
        assertEquals(lesungen, ablage.lesungen(), "Abfragen lesen den Tresor nie");
        b.neuLesen();
        assertEquals(lesungen + 1, ablage.lesungen(), "neuLesen liest genau einmal");
    }

    @Test
    void beimAnlegenMitEntsperrtemTresor_wirdEinmalGelesen_sonstNie() {
        SpeicherAblage entsperrtAblage = ablageMit(EigeneBegriffeTestdaten.e1());
        Tresor entsperrt = entsperrt(entsperrtAblage);
        int lesungen = entsperrtAblage.lesungen();
        new Begriffsbedienung(entsperrt);
        assertEquals(lesungen + 1, entsperrtAblage.lesungen());

        SpeicherAblage gesperrtAblage = ablageMit(EigeneBegriffeTestdaten.e1());
        Tresor gesperrt = TresorTestAufbau.oeffnen(gesperrtAblage);
        int gesperrtLesungen = gesperrtAblage.lesungen();
        new Begriffsbedienung(gesperrt);
        assertEquals(gesperrtLesungen, gesperrtAblage.lesungen(), "gesperrt: kein Lesen");
    }

    @Test
    void keinSchreibenOhneMerkenOderEntfernen() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Begriffsbedienung b = new Begriffsbedienung(entsperrt(ablage));
        int schreibungen = ablage.schreibungen();
        byte[] vorher = datei(ablage);
        b.neuLesen();
        b.neuLesen();
        b.verwerfen();
        b.neuLesen();
        b.erkenner();
        assertEquals(schreibungen, ablage.schreibungen());
        assertTrue(gleich(vorher, datei(ablage)), "Datei byte-gleich");
    }

    @Test
    void neuLesen_siehtDieAenderungEinesZweitenProgramms_erstDann_g5() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Begriffsbedienung b = new Begriffsbedienung(entsperrt(ablage));
        Tresor zweites = entsperrt(ablage);
        byte[] drei = EigeneBegriffe.lesen(EigeneBegriffeTestdaten.e1()).orElseThrow()
                .mitBegriff("ZweitesProgramm9", "KONTO", "Konto").inhalt();
        assertEquals(TresorErgebnis.OK, zweites.eintragSchreiben(NAME, drei));

        assertEquals(2, b.anzahl(), "bis zum Neu-Lesen gilt der alte Stand");
        assertTrue(b.erkenner().orElseThrow().detect("ZweitesProgramm9").isEmpty());
        b.neuLesen();
        assertEquals(3, b.anzahl());
        assertEquals(1, b.erkenner().orElseThrow().detect("ZweitesProgramm9").size());
    }

    // ------------------------------------------------------------------ Eintrag nicht lesbar (AK-5, G-7)

    private static List<byte[]> unlesbareInhalte() {
        String e1 = new String(EigeneBegriffeTestdaten.e1(), StandardCharsets.UTF_8);
        List<byte[]> liste = new ArrayList<>();
        liste.add(EigeneBegriffeTestdaten.utf8("# Kommentar " + EigeneBegriffeTestdaten.MARKE + "\n" + e1));
        liste.add(withBom(EigeneBegriffeTestdaten.e1()));
        liste.add(EigeneBegriffeTestdaten.utf8(e1.replace("\n", "\r\n")));
        liste.add(EigeneBegriffeTestdaten.utf8(e1 + "wort = " + EigeneBegriffeTestdaten.MARKE + " x\n"));
        liste.add(EigeneBegriffeTestdaten.utf8("zufaelliger Text " + EigeneBegriffeTestdaten.MARKE));
        return liste;
    }

    private static byte[] withBom(byte[] inhalt) {
        byte[] mit = new byte[inhalt.length + 3];
        mit[0] = (byte) 0xEF;
        mit[1] = (byte) 0xBB;
        mit[2] = (byte) 0xBF;
        System.arraycopy(inhalt, 0, mit, 3, inhalt.length);
        return mit;
    }

    @Test
    void bekannteGrenze_g7_nichtLesbarerEintragBleibtByteGleich_keinSchreiben_keinRepair() {
        int fall = 0;
        for (byte[] inhalt : unlesbareInhalte()) {
            fall++;
            SpeicherAblage ablage = ablageMit(inhalt);
            Begriffsbedienung b = new Begriffsbedienung(entsperrt(ablage));
            byte[] vorher = datei(ablage);
            int schreibungen = ablage.schreibungen();
            String id = "Fall " + fall;

            assertEquals(Begriffszustand.BEGRIFFE_NICHT_LESBAR, b.zustand(), id);
            assertTrue(b.erkenner().isEmpty(), id);
            assertEquals(0, b.anzahl(), id);
            Tresorbedienung.Antwort merken = b.merken(WORT, PROGRAMM);
            Tresorbedienung.Antwort entfernen = b.entfernen(WORT);
            assertFalse(merken.erfolg(), id);
            assertFalse(entfernen.erfolg(), id);
            assertEquals(Texte.BEGRIFFE_SPERRE_NICHT_LESBAR + Texte.NICHTS_GEMERKT, merken.meldung(), id);
            assertEquals(Texte.BEGRIFFE_SPERRE_NICHT_LESBAR + Texte.NICHTS_ENTFERNT, entfernen.meldung(), id);
            b.neuLesen();
            assertEquals(Begriffszustand.BEGRIFFE_NICHT_LESBAR, b.zustand(), id);

            assertEquals(schreibungen, ablage.schreibungen(), id + ": kein eintragSchreiben");
            assertTrue(gleich(vorher, datei(ablage)), id + ": Datei byte-gleich");
        }
    }

    @Test
    void nichtLesbarerEintragMitMarke_keineMarkeInTextenUndToString() {
        Begriffsbedienung b = new Begriffsbedienung(entsperrt(ablageMit(
                EigeneBegriffeTestdaten.utf8("# " + EigeneBegriffeTestdaten.MARKE))));
        StringBuilder gesehen = new StringBuilder();
        gesehen.append(b.statustext()).append(b.sperrgrund().orElse("")).append(b);
        gesehen.append(b.merken(WORT, HOST).meldung()).append(b.entfernen(WORT).meldung()).append(b.zustand());
        assertFalse(gesehen.toString().contains(EigeneBegriffeTestdaten.MARKE));
    }

    // ------------------------------------------------------------------ Merken und Entfernen

    @Test
    void merken_schreibtKanonischeBytes_uebernimmtNachOk_ak22() {
        SpeicherAblage ablage = ablageMit(null);
        Tresor tresor = entsperrt(ablage);
        Begriffsbedienung b = new Begriffsbedienung(tresor);

        assertTrue(b.merken("ArvisPro", PROGRAMM).erfolg());
        assertTrue(b.merken("SRV-APP07", HOST).erfolg());

        assertEquals(2, b.anzahl());
        byte[] imTresor = tresor.eintragLesen(NAME).inhalt().orElseThrow();
        assertTrue(gleich(EigeneBegriffeTestdaten.e1(), imTresor), "AK-22: Bytes im Tresor sind Inhalt E1");
    }

    @Test
    void merken_gleichesWortZweimal_zweiterVersuchSchreibtNichts() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Begriffsbedienung b = new Begriffsbedienung(entsperrt(ablage));
        assertTrue(b.pruefeNeu("arvispro").isPresent(), "AK-19: gefaltet schon gemerkt");
        assertEquals(EigeneBegriffe.Ablehnung.BEREITS_GEMERKT, b.pruefeNeu("ARVISPRO").orElseThrow());
        assertEquals(EigeneBegriffe.Ablehnung.BEREITS_GEMERKT, b.pruefeNeu("SRV-APP07").orElseThrow());
        assertTrue(b.pruefeNeu("GanzNeuesWort").isEmpty());
    }

    @Test
    void entfernen_letzterBegriffLaesstDenEintragMitKopfBestehen_ak40() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Tresor tresor = entsperrt(ablage);
        Begriffsbedienung b = new Begriffsbedienung(tresor);

        assertTrue(b.entfernen("ArvisPro").erfolg());
        assertEquals(1, b.anzahl());
        assertTrue(b.entfernen("SRV-APP07").erfolg());
        assertEquals(0, b.anzahl());
        assertEquals("Eigene Begriffe: 0", b.statustext());
        Lesung lesung = tresor.eintragLesen(NAME);
        assertTrue(lesung.inhalt().isPresent(), "der Eintrag bleibt bestehen");
        assertTrue(gleich(EigeneBegriffeTestdaten.nurKopf(), lesung.inhalt().orElseThrow()), "genau der Kopf");
        lesung.ueberschreiben();
    }

    @Test
    void entfernen_nichtMehrVorhanden_schreibtNichts_ak41() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Begriffsbedienung b = new Begriffsbedienung(entsperrt(ablage));
        int schreibungen = ablage.schreibungen();
        Tresorbedienung.Antwort antwort = b.entfernen("arvispro");
        assertFalse(antwort.erfolg());
        assertEquals(Texte.BEGRIFF_SCHON_ENTFERNT, antwort.meldung());
        assertEquals(schreibungen, ablage.schreibungen(), "zeichengleich: nichts geschrieben");
        assertEquals(2, b.anzahl());
    }

    // ------------------------------------------------------------------ Speicherfehler (AK-21)

    @Test
    void nichtGespeichert_alterStandBleibt_neuerBegriffGiltNicht_dateiByteGleich() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Tresor tresor = entsperrt(ablage);
        Begriffsbedienung b = new Begriffsbedienung(tresor);
        byte[] vorher = datei(ablage);
        ablage.schreibfehlerSetzen(true);

        Tresorbedienung.Antwort antwort = b.merken(WORT, PROGRAMM);

        assertFalse(antwort.erfolg());
        assertEquals(Texte.TRESOR_NICHT_GESPEICHERT + Texte.NICHTS_GEMERKT, antwort.meldung());
        assertEquals(Optional.of(TresorErgebnis.NICHT_GESPEICHERT), b.letztesErgebnis());
        assertEquals(Begriffszustand.ANGEWENDET, b.zustand());
        assertEquals(2, b.anzahl());
        assertTrue(b.erkenner().orElseThrow().detect(WORT).isEmpty(), "der neue Begriff gilt im Erkenner nicht");
        assertTrue(b.begriffe().stream().noneMatch(x -> x.wort().equals(WORT)), "nicht im Stand");
        assertTrue(gleich(vorher, datei(ablage)), "Tresor byte-gleich");
        ablage.schreibfehlerSetzen(false);
        assertTrue(b.merken(WORT, PROGRAMM).erfolg(), "danach bedienbar");
        assertEquals(3, b.anzahl());
    }

    @Test
    void nichtGespeichert_beimEntfernen_begriffBleibtImStand() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Begriffsbedienung b = new Begriffsbedienung(entsperrt(ablage));
        ablage.schreibfehlerSetzen(true);
        Tresorbedienung.Antwort antwort = b.entfernen("ArvisPro");
        assertFalse(antwort.erfolg());
        assertEquals(Texte.TRESOR_NICHT_GESPEICHERT + Texte.NICHTS_ENTFERNT, antwort.meldung());
        assertEquals(2, b.anzahl());
        assertEquals(1, b.erkenner().orElseThrow().detect("ArvisPro").size(), "der Schutz bleibt");
    }

    @Test
    void grenzeUeberschritten_alterStandBleibt_dateiByteGleich() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.nurKopf());
        Tresor tresor = entsperrt(ablage);
        Begriffsbedienung b = new Begriffsbedienung(tresor);
        int kopf = EigeneBegriffeTestdaten.nurKopf().length;
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("fuell", new byte[Tresor.MAX_INHALT - kopf]));
        byte[] vorher = datei(ablage);

        Tresorbedienung.Antwort antwort = b.merken(WORT, PROGRAMM);

        assertFalse(antwort.erfolg());
        assertEquals(Optional.of(TresorErgebnis.GRENZE_UEBERSCHRITTEN), b.letztesErgebnis());
        assertEquals(Texte.TRESOR_NICHT_GESPEICHERT + Texte.NICHTS_GEMERKT, antwort.meldung());
        assertEquals(0, b.anzahl());
        assertEquals(Begriffszustand.ANGEWENDET, b.zustand());
        assertTrue(gleich(vorher, datei(ablage)));
    }

    // ------------------------------------------------------------------ Folgezustaende nach "veraendert"

    private static byte[] eintragMitMarke() {
        return mitMarke();
    }

    @Test
    void nachVeraendert_gesperrt_begriffeUndErkennerVerworfen_beimMerken() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Begriffsbedienung b = new Begriffsbedienung(entsperrt(ablage));
        Tresor zweites = entsperrt(ablage);
        assertEquals(TresorErgebnis.OK, zweites.passwortAendern(TresorTestAufbau.passwortA(),
                TresorTestAufbau.passwortB(), TresorTestAufbau.passwortB()));
        int schreibungen = ablage.schreibungen();

        Tresorbedienung.Antwort antwort = b.merken(WORT, PROGRAMM);

        assertFalse(antwort.erfolg());
        assertEquals(Texte.TRESOR_VERAENDERT + Texte.NICHTS_GEMERKT, antwort.meldung());
        assertEquals(Optional.of(TresorErgebnis.VERAENDERT), b.letztesErgebnis());
        assertEquals(Begriffszustand.TRESOR_GESPERRT, b.zustand());
        assertFalse(b.haeltBegriffe(), "Begriffe und Erkenner verworfen");
        assertEquals(0, b.anzahl());
        assertEquals(schreibungen, ablage.schreibungen(), "nichts geschrieben");
    }

    @Test
    void nachVeraendert_keinTresor_begriffeUndErkennerVerworfen_beimMerken() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Aussenwelt welt = new Aussenwelt(ablage);
        Tresor tresor = welt.tresor();
        assertEquals(TresorErgebnis.OK, tresor.entsperren(TresorTestAufbau.passwortA()));
        Begriffsbedienung b = new Begriffsbedienung(tresor);
        welt.loeschen();

        Tresorbedienung.Antwort antwort = b.merken(WORT, PROGRAMM);

        assertFalse(antwort.erfolg());
        assertEquals(TresorZustand.KEIN_TRESOR, tresor.zustand());
        assertEquals(Texte.TRESOR_NICHT_MEHR_VORHANDEN + Texte.NICHTS_GEMERKT, antwort.meldung());
        assertEquals(Begriffszustand.TRESOR_NICHT_EINGERICHTET, b.zustand());
        assertFalse(b.haeltBegriffe(), "Begriffe und Erkenner verworfen");
        assertEquals(0, welt.schreibungen(), "nichts geschrieben");
    }

    @Test
    void nachVeraendert_tresordateiNichtLesbar_begriffeUndErkennerVerworfen_beimMerken() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Begriffsbedienung b = new Begriffsbedienung(entsperrt(ablage));
        try {
            ablage.ersetzen(new byte[] {1, 2, 3});
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Ablage");
        }
        int schreibungen = ablage.schreibungen();

        Tresorbedienung.Antwort antwort = b.merken(WORT, PROGRAMM);

        assertFalse(antwort.erfolg());
        assertEquals(Texte.TRESOR_NICHT_LESBAR + Texte.NICHTS_GEMERKT, antwort.meldung());
        assertEquals(Begriffszustand.TRESORDATEI_NICHT_LESBAR, b.zustand());
        assertFalse(b.haeltBegriffe(), "Begriffe und Erkenner verworfen");
        assertEquals(schreibungen, ablage.schreibungen(), "nichts geschrieben");
    }

    @Test
    void nachVeraendert_beimEntfernen_gesperrtUndVerworfen() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Begriffsbedienung b = new Begriffsbedienung(entsperrt(ablage));
        Tresor zweites = entsperrt(ablage);
        assertEquals(TresorErgebnis.OK, zweites.passwortAendern(TresorTestAufbau.passwortA(),
                TresorTestAufbau.passwortB(), TresorTestAufbau.passwortB()));

        Tresorbedienung.Antwort antwort = b.entfernen("ArvisPro");

        assertEquals(Texte.TRESOR_VERAENDERT + Texte.NICHTS_ENTFERNT, antwort.meldung());
        assertEquals(Begriffszustand.TRESOR_GESPERRT, b.zustand());
        assertFalse(b.haeltBegriffe());
    }

    @Test
    void nachVeraendert_beimNeuLesen_alleDreiFolgezustaende_verworfenUndTresortextVerfuegbar() {
        // gesperrt (Passwort geaendert)
        SpeicherAblage a1 = ablageMit(EigeneBegriffeTestdaten.e1());
        Begriffsbedienung b1 = new Begriffsbedienung(entsperrt(a1));
        assertEquals(TresorErgebnis.OK, entsperrt(a1).passwortAendern(TresorTestAufbau.passwortA(),
                TresorTestAufbau.passwortB(), TresorTestAufbau.passwortB()));
        b1.neuLesen();
        assertEquals(Begriffszustand.TRESOR_GESPERRT, b1.zustand());
        assertFalse(b1.haeltBegriffe());
        assertEquals(Texte.TRESOR_VERAENDERT + "!", b1.leseVeraendert("!").orElseThrow().meldung());

        // kein Tresor (Datei geloescht)
        SpeicherAblage a2 = ablageMit(EigeneBegriffeTestdaten.e1());
        Aussenwelt welt = new Aussenwelt(a2);
        Tresor t2 = welt.tresor();
        assertEquals(TresorErgebnis.OK, t2.entsperren(TresorTestAufbau.passwortA()));
        Begriffsbedienung b2 = new Begriffsbedienung(t2);
        welt.loeschen();
        b2.neuLesen();
        assertEquals(Begriffszustand.TRESOR_NICHT_EINGERICHTET, b2.zustand());
        assertFalse(b2.haeltBegriffe());

        // Tresordatei nicht lesbar (Lesefehler)
        SpeicherAblage a3 = ablageMit(EigeneBegriffeTestdaten.e1());
        Begriffsbedienung b3 = new Begriffsbedienung(entsperrt(a3));
        a3.lesefehlerSetzen(true);
        b3.neuLesen();
        assertEquals(Begriffszustand.TRESORDATEI_NICHT_LESBAR, b3.zustand());
        assertFalse(b3.haeltBegriffe());
    }

    @Test
    void verwerfen_beiJedemNichtEntsperrt_auchOhneEreignis() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Tresor tresor = entsperrt(ablage);
        Begriffsbedienung b = new Begriffsbedienung(tresor);
        assertTrue(b.haeltBegriffe());

        tresor.sperren();

        assertEquals(Begriffszustand.TRESOR_GESPERRT, b.zustand());
        assertFalse(b.haeltBegriffe(), "der gelesene Stand gilt nie ohne entsperrten Tresor");
        assertTrue(b.erkenner().isEmpty());
        // wieder entsperrt, aber nicht neu gelesen: vorsichtig "nicht lesbar", nichts angewendet, nichts geschrieben
        assertEquals(TresorErgebnis.OK, tresor.entsperren(TresorTestAufbau.passwortA()));
        assertEquals(Begriffszustand.BEGRIFFE_NICHT_LESBAR, b.zustand());
        assertTrue(b.erkenner().isEmpty());
        b.neuLesen();
        assertEquals(Begriffszustand.ANGEWENDET, b.zustand());
        assertEquals(2, b.anzahl());
    }

    @Test
    void verwerfen_ohneTresorFortgefahren() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Tresor tresor = entsperrt(ablage);
        Begriffsbedienung b = new Begriffsbedienung(tresor);
        tresor.sperren();
        tresor.ohneTresorFortfahren();
        assertEquals(Begriffszustand.OHNE_TRESOR_FORTGEFAHREN, b.zustand());
        assertFalse(b.haeltBegriffe());
    }

    // ------------------------------------------------------------------ Eintrag zu gross (Nachtrag zu T-3, Punkt 2)

    @Test
    void eintragKannBegriffNichtAufnehmen_festeMeldungOhneInhalt_standUnveraendert_nichtsGeschrieben() {
        EigeneBegriffe stand = EigeneBegriffe.leer();
        String letzterTyp = null;
        for (int i = 0; i < 500; i++) {
            String wort = Character.toString(0x4E00 + i) + Character.toString(0x4E01).repeat(127);
            String typ = "T" + "A".repeat(20) + (1000 + i);
            try {
                stand = stand.mitBegriff(wort, typ, Character.toString(0x4E02).repeat(40));
            } catch (IllegalArgumentException e) {
                letzterTyp = typ;
                break;
            }
        }
        assertNotNull(letzterTyp, "Vorbedingung: die Grenze wird erreicht");
        SpeicherAblage ablage = ablageMit(stand.inhalt());
        Begriffsbedienung b = new Begriffsbedienung(entsperrt(ablage));
        int anzahl = b.anzahl();
        int schreibungen = ablage.schreibungen();
        byte[] vorher = datei(ablage);

        Tresorbedienung.Antwort antwort = b.merken(Character.toString(0x4F00) + Character.toString(0x4E01).repeat(127),
                new Begriffsart(letzterTyp, Character.toString(0x4E02).repeat(40)));

        assertFalse(antwort.erfolg());
        assertEquals(Texte.BEGRIFF_NICHT_AUFGENOMMEN, antwort.meldung());
        assertEquals(Optional.empty(), b.letztesErgebnis(), "nichts geschrieben");
        assertEquals(anzahl, b.anzahl(), "Stand unveraendert");
        assertEquals(Begriffszustand.ANGEWENDET, b.zustand());
        assertEquals(schreibungen, ablage.schreibungen());
        assertTrue(gleich(vorher, datei(ablage)));
    }

    // ------------------------------------------------------------------ Bytes nach Gebrauch ueberschrieben (S-1)

    /** Beobachter, der jede Lesung und jeden Puffer nach dem Gebrauch merkt. */
    private static final class Beobachter implements Begriffsbedienung.Nachweis {
        final List<Lesung> lesungen = new ArrayList<>();
        final List<byte[]> kopien = new ArrayList<>();
        final List<byte[]> puffer = new ArrayList<>();

        @Override
        public void lesungNachGebrauch(Lesung lesung, byte[] kopie) {
            lesungen.add(lesung);
            kopien.add(kopie);
        }

        @Override
        public void schreibpufferNachGebrauch(byte[] datenpuffer) {
            puffer.add(datenpuffer);
        }
    }

    private static boolean nurNullen(byte[] feld) {
        for (byte b : feld) {
            if (b != 0) {
                return false;
            }
        }
        return true;
    }

    @Test
    void lesung_wirdSofortUeberschrieben_kopieAufNullen() {
        Beobachter beobachter = new Beobachter();
        Begriffsbedienung b = new Begriffsbedienung(entsperrt(ablageMit(EigeneBegriffeTestdaten.e1())), beobachter);
        b.neuLesen();

        assertEquals(2, beobachter.lesungen.size(), "Anlegen und neuLesen");
        for (int i = 0; i < beobachter.lesungen.size(); i++) {
            Lesung lesung = beobachter.lesungen.get(i);
            assertEquals(TresorErgebnis.OK, lesung.ergebnis());
            assertTrue(lesung.inhalt().isEmpty(), "Lesung ueberschrieben");
            byte[] kopie = beobachter.kopien.get(i);
            assertNotNull(kopie);
            assertEquals(EigeneBegriffeTestdaten.e1().length, kopie.length, "die Kopie hatte den Inhalt");
            assertTrue(nurNullen(kopie), "Kopie ueberschrieben");
        }
        assertFalse(beobachter.lesungen.get(0).toString().contains("ArvisPro"));
    }

    @Test
    void lesung_ohneEintragUndNichtLesbar_wirdAuchUeberschrieben() {
        Beobachter ohne = new Beobachter();
        new Begriffsbedienung(entsperrt(ablageMit(null)), ohne);
        assertEquals(1, ohne.lesungen.size());
        assertTrue(ohne.lesungen.get(0).inhalt().isEmpty());
        assertNull(ohne.kopien.get(0), "kein Inhalt, keine Kopie");

        Beobachter unlesbar = new Beobachter();
        new Begriffsbedienung(entsperrt(ablageMit(EigeneBegriffeTestdaten.utf8("# " + EigeneBegriffeTestdaten.MARKE))),
                unlesbar);
        assertTrue(unlesbar.lesungen.get(0).inhalt().isEmpty());
        assertTrue(nurNullen(unlesbar.kopien.get(0)), "auch eine nicht lesbare Kopie wird ueberschrieben");
    }

    @Test
    void lesung_beiVeraendert_wirdUeberschrieben() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Beobachter beobachter = new Beobachter();
        Begriffsbedienung b = new Begriffsbedienung(entsperrt(ablage), beobachter);
        assertEquals(TresorErgebnis.OK, entsperrt(ablage).passwortAendern(TresorTestAufbau.passwortA(),
                TresorTestAufbau.passwortB(), TresorTestAufbau.passwortB()));
        b.neuLesen();
        Lesung letzte = beobachter.lesungen.get(beobachter.lesungen.size() - 1);
        assertEquals(TresorErgebnis.VERAENDERT, letzte.ergebnis());
        assertTrue(letzte.inhalt().isEmpty());
    }

    @Test
    void schreibpuffer_wirdNachDemSchreibenUeberschrieben_beiOkUndBeiFehler() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Beobachter beobachter = new Beobachter();
        Begriffsbedienung b = new Begriffsbedienung(entsperrt(ablage), beobachter);
        byte[] erwartet = EigeneBegriffe.lesen(EigeneBegriffeTestdaten.e1()).orElseThrow()
                .mitBegriff(WORT, "PROGRAMM", "Programm").inhalt();

        assertTrue(b.merken(WORT, PROGRAMM).erfolg());
        ablage.schreibfehlerSetzen(true);
        assertFalse(b.entfernen(WORT).erfolg());
        ablage.schreibfehlerSetzen(false);
        assertTrue(b.entfernen(WORT).erfolg());

        assertEquals(3, beobachter.puffer.size());
        assertEquals(erwartet.length, beobachter.puffer.get(0).length, "der Puffer hatte den neuen Inhalt");
        for (byte[] puffer : beobachter.puffer) {
            assertTrue(puffer.length > 0 && nurNullen(puffer), "Schreibpuffer ueberschrieben");
        }
    }

    @Test
    void sichtenAufDenStand_sindUnveraenderlich_einVersuchAendertDenStandNicht() {
        Begriffsbedienung b = new Begriffsbedienung(entsperrt(ablageMit(EigeneBegriffeTestdaten.e1())));
        List<EigeneBegriffe.Begriff> begriffe = b.begriffe();
        assertThrows(UnsupportedOperationException.class, () -> begriffe.remove(0));
        assertThrows(UnsupportedOperationException.class, () -> b.anzeigenamen().put("X", "Y"));
        assertThrows(UnsupportedOperationException.class, () -> b.anzeigenamen().clear());
        assertEquals(2, b.anzahl());
        assertEquals(1, b.erkenner().orElseThrow().detect("ArvisPro").size());
    }


    // ------------------------------------------------------------------ Klartextfreiheit

    @Test
    void keineMarkeInToStringTextenUndMeldungen() {
        SpeicherAblage ablage = ablageMit(eintragMitMarke());
        Begriffsbedienung b = new Begriffsbedienung(entsperrt(ablage));
        assertEquals(1, b.anzahl());
        List<String> texte = new ArrayList<>();
        texte.add(b.toString());
        texte.add(b.statustext());
        texte.add(b.sperrgrund().orElse(""));
        texte.add(b.anzeigenamen().toString());
        texte.add(b.merken(EigeneBegriffeTestdaten.MARKE, PROGRAMM).meldung());
        ablage.schreibfehlerSetzen(true);
        texte.add(b.merken("WeiteresWort8", PROGRAMM).meldung());
        texte.add(b.entfernen(EigeneBegriffeTestdaten.MARKE).meldung());
        ablage.schreibfehlerSetzen(false);
        texte.add(b.entfernen("GibtEsNicht1").meldung());
        for (String text : texte) {
            assertFalse(text.contains(EigeneBegriffeTestdaten.MARKE), "Marke in einem Text");
            // der feste Satz "Das Programm bleibt benutzbar ..." ist kein Hinweis auf die Art des Begriffs
            String ohneFestenSatz = text.replace(Texte.TRESOR_NICHT_GESPEICHERT, "");
            assertFalse(ohneFestenSatz.contains("PROGRAMM") || ohneFestenSatz.contains("Programm"),
                    "Art in einem Text");
        }
    }
}
