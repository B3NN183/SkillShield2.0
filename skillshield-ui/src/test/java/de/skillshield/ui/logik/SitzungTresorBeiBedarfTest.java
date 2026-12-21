package de.skillshield.ui.logik;

import static de.skillshield.ui.logik.Attrappen.scannen;
import static de.skillshield.ui.logik.BegriffeTestAufbau.SATZ;
import static de.skillshield.ui.logik.BegriffeTestAufbau.funde;
import static de.skillshield.ui.logik.BegriffeTestAufbau.gleicheFunde;
import static de.skillshield.ui.logik.BegriffeTestAufbau.sitzung;
import static de.skillshield.ui.logik.BegriffeTestAufbau.stelle;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.ui.TresorTestAufbau;
import de.skillshield.ui.logik.BegriffeTestAufbau.BegriffeDialoge;
import de.skillshield.vault.TresorHandlung;
import de.skillshield.vault.TresorTestdaten.SpeicherAblage;
import de.skillshield.vault.TresorZustand;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * bedienung-aufraeumen T-2 (AK-10, AK-12, AK-13, AK-15, AK-16): Ohne Tresordatei gibt es keinen Startdialog; "Begriff
 * merken" und "Eigene Begriffe" bieten das Einrichten an, ohne still etwas zu merken. Alles im Arbeitsspeicher, alle
 * Texte und Passwoerter sind erfunden.
 */
class SitzungTresorBeiBedarfTest {

    private final BegriffeDialoge dialoge = new BegriffeDialoge();
    private final SpeicherAblage ablage = new SpeicherAblage();

    private Sitzung ohneDatei() {
        return sitzung(TresorTestAufbau.oeffnen(ablage), dialoge);
    }

    private void einrichtenInDerAttrappe() {
        dialoge.beiTresorDialog = b -> assertTrue(b.einrichten(TresorTestAufbau.passwortA(),
                TresorTestAufbau.passwortA()).erfolg());
    }

    @Test
    void ak10_start_ohneTresordatei_keinFormular_zustandBleibt_nichtsGeschrieben() {
        Sitzung s = ohneDatei();
        s.tresorStart();
        assertEquals(TresorZustand.KEIN_TRESOR, s.tresorbedienung().tresor().zustand());
        assertEquals(List.of(), dialoge.tresorDialoge);
        assertEquals(0, ablage.schreibungen());
    }

    @Test
    void ak12_start_mitDatei_gesperrtUndNichtLesbar_bleibenWieBisher() {
        Sitzung gesperrt = sitzung(TresorTestAufbau.gesperrt(), dialoge);
        gesperrt.tresorStart();
        assertEquals(TresorZustand.OHNE_TRESOR_FORTGEFAHREN, gesperrt.tresorbedienung().tresor().zustand());
        Sitzung nichtLesbar = sitzung(TresorTestAufbau.nichtLesbar(), dialoge);
        assertTrue(nichtLesbar.tresorbedienung().startart().isPresent());
        nichtLesbar.tresorStart();
        assertEquals(TresorZustand.OHNE_TRESOR_FORTGEFAHREN, nichtLesbar.tresorbedienung().tresor().zustand());
    }

    @Test
    void ak13_bedienzustand_ohneTresordatei_verwaltenImmer_merkenNurNachGueltigemScan() {
        Sitzung s = ohneDatei();
        assertTrue(s.bedienzustand().istAktiv(Funktion.BEGRIFFE_VERWALTEN));
        assertFalse(s.bedienzustand().istAktiv(Funktion.BEGRIFF_MERKEN));
        scannen(s, SATZ);
        assertTrue(s.bedienzustand().istAktiv(Funktion.BEGRIFF_MERKEN));
    }

    @Test
    void ak15_merken_abbruch_nichtsGeschrieben_zustandBleibt_meldung_fundlisteUnveraendert() {
        Sitzung s = ohneDatei();
        scannen(s, SATZ);
        List<Finding> vorher = funde(s);
        int[] stelle = stelle(SATZ, "ArvisPro");

        s.begriffMerken(stelle[0], stelle[1]);

        assertEquals(List.of(TresorHandlung.EINRICHTEN), dialoge.tresorDialoge);
        assertEquals(0, dialoge.merkenAufrufe, "kein Begriff ohne Einrichten");
        assertEquals(0, ablage.schreibungen());
        assertEquals(TresorZustand.KEIN_TRESOR, s.tresorbedienung().tresor().zustand());
        assertEquals(Texte.TRESOR_NICHT_EINGERICHTET_MELDUNG + Texte.NICHTS_GEMERKT, s.statusleiste().meldung());
        assertTrue(gleicheFunde(vorher, funde(s)), "Fundliste unveraendert");
    }

    @Test
    void ak15_verwalten_abbruch_keineListe_nichtsGeschrieben_meldung() {
        Sitzung s = ohneDatei();

        s.begriffeVerwalten();

        assertEquals(List.of(TresorHandlung.EINRICHTEN), dialoge.tresorDialoge);
        assertEquals(0, dialoge.verwaltenAufrufe);
        assertEquals(0, ablage.schreibungen());
        assertEquals(TresorZustand.KEIN_TRESOR, s.tresorbedienung().tresor().zustand());
        assertEquals(Texte.TRESOR_NICHT_EINGERICHTET_MELDUNG + Texte.NICHTS_GEMERKT, s.statusleiste().meldung());
    }

    @Test
    void ak13_ak16_merken_nachEinrichten_dialogMitWahlDerArt_genauDieserBegriffGemerkt() {
        Sitzung s = ohneDatei();
        scannen(s, SATZ);
        einrichtenInDerAttrappe();
        dialoge.artIndex = BegriffeTestAufbau.PROGRAMM;
        int[] stelle = stelle(SATZ, "ArvisPro");

        s.begriffMerken(stelle[0], stelle[1]);

        assertEquals(List.of(TresorHandlung.EINRICHTEN), dialoge.tresorDialoge);
        assertEquals(1, dialoge.merkenAufrufe, "der Dialog mit der Wahl der Art kommt");
        assertEquals("ArvisPro", dialoge.letzterBegriff);
        assertEquals("Eigene Begriffe: 1", s.begriffeanzeige());
    }

    @Test
    void ak16_merken_nachEinrichten_wahlAbgebrochen_nichtsGemerkt_fundlisteUnveraendert() {
        Sitzung s = ohneDatei();
        scannen(s, SATZ);
        List<Finding> vorher = funde(s);
        einrichtenInDerAttrappe();
        dialoge.artIndex = -1;
        int[] stelle = stelle(SATZ, "ArvisPro");

        s.begriffMerken(stelle[0], stelle[1]);

        assertEquals(1, dialoge.merkenAufrufe);
        assertEquals("Eigene Begriffe: 0", s.begriffeanzeige());
        assertTrue(gleicheFunde(vorher, funde(s)), "Fundliste unveraendert");
    }

    @Test
    void ak13_verwalten_nachEinrichten_dieListeOeffnetSich() {
        Sitzung s = ohneDatei();
        einrichtenInDerAttrappe();

        s.begriffeVerwalten();

        assertEquals(List.of(TresorHandlung.EINRICHTEN), dialoge.tresorDialoge);
        assertEquals(1, dialoge.verwaltenAufrufe);
        assertEquals("Eigene Begriffe: 0", s.begriffeanzeige());
    }

    @Test
    void a1_anhangNachDemScan_nurOhneTresordatei_entfaellt_mitDatei_bleibt() {
        Sitzung ohne = ohneDatei();
        scannen(ohne, SATZ);
        assertFalse(ohne.statusleiste().meldung().contains(Texte.SCAN_OHNE_BEGRIFFE));
        List<Sitzung> mitDatei = List.of(sitzung(TresorTestAufbau.gesperrt(), dialoge),
                sitzung(TresorTestAufbau.ohneTresorFortgefahren(), dialoge),
                sitzung(TresorTestAufbau.nichtLesbar(), dialoge));
        for (Sitzung s : mitDatei) {
            scannen(s, SATZ);
            assertTrue(s.statusleiste().meldung().endsWith(Texte.SCAN_OHNE_BEGRIFFE));
        }
    }
}
