package de.skillshield.ui.logik;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.ui.TresorTestAufbau;
import de.skillshield.ui.logik.Attrappen.TestZwischenablage;
import de.skillshield.vault.Tresor;
import de.skillshield.vault.TresorHandlung;
import de.skillshield.vault.TresorTestdaten.SpeicherAblage;
import de.skillshield.vault.TresorZustand;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Die Sitzung und der Tresor (tresor-grundlage T-6; AK-1, AK-11, AK-12, AK-20, AK-34, AK-39 G-10): Beobachter,
 * Sperren in {@code beendenAnfordern}, bestehende Fabriken mit {@code Tresor.ohneDatei()}, Startdialog und Handlungen
 * ueber die {@link Dialoge}. Alles im Arbeitsspeicher, nur synthetische Testdaten.
 */
class SitzungTresorTest {

    /** Dialoge, die jeden Aufruf merken; die Bestaetigung beim Beenden ist "Ja". */
    private static final class MerkDialoge implements Dialoge {
        final List<String> aufrufe = new ArrayList<>();
        final List<TresorHandlung> handlungen = new ArrayList<>();
        boolean startFortfahren = true;

        @Override
        public boolean bestaetigt(Rueckfrage frage) {
            aufrufe.add("bestaetigt " + frage);
            return true;
        }

        @Override
        public boolean erneutVersuchen(Rueckfrage frage) {
            aufrufe.add("erneut " + frage);
            return false;
        }

        @Override
        public void fehler(String text) {
            aufrufe.add("fehler");
        }

        @Override
        public void tresorStart(Tresorbedienung bedienung) {
            aufrufe.add("tresorStart");
            if (startFortfahren) {
                bedienung.ohneTresorFortfahren();
            }
        }

        @Override
        public void tresorDialog(Tresorbedienung bedienung, TresorHandlung handlung) {
            aufrufe.add("tresorDialog");
            handlungen.add(handlung);
        }
    }

    private final MerkDialoge dialoge = new MerkDialoge();

    private Sitzung sitzung(Tresor tresor) {
        return Sitzung.mitProfilUndTresor(ProfilZustand.keinProfil(), tresor, new TestZwischenablage(), dialoge);
    }

    // ------------------------------------------------------------------------------------ Fabriken

    @Test
    void bestehendeFabriken_habenEinenTresorOhneDatei() {
        Sitzung standard = Sitzung.standard(new TestZwischenablage(), dialoge);
        Sitzung profil = Sitzung.mitProfil(ProfilZustand.keinProfil(), new TestZwischenablage(), dialoge);
        for (Sitzung s : List.of(standard, profil)) {
            assertNotNull(s.tresorbedienung());
            assertEquals(TresorZustand.KEIN_TRESOR, s.tresorbedienung().tresor().zustand());
            assertEquals(Texte.TRESOR_KEIN, s.tresorbedienung().statustext());
            assertEquals(List.of(TresorHandlung.EINRICHTEN), s.tresorbedienung().handlungen());
        }
    }

    @Test
    void bestehendeFabriken_schreibenNie() {
        Sitzung s = Sitzung.standard(new TestZwischenablage(), dialoge);
        char[] pw = TresorTestAufbau.passwortA();
        char[] wdh = TresorTestAufbau.passwortA();
        assertFalse(s.tresorbedienung().einrichten(pw, wdh).erfolg(), "Tresor.ohneDatei hat keine Schreibstelle");
        assertEquals(TresorZustand.KEIN_TRESOR, s.tresorbedienung().tresor().zustand());
    }

    @Test
    void sitzungMitTresor_gibtDenTresorNurUeberDieBedienungHeraus() {
        Tresor tresor = TresorTestAufbau.gesperrt();
        Sitzung s = sitzung(tresor);
        assertSame(tresor, s.tresorbedienung().tresor());
    }

    // ------------------------------------------------------------------------------------ Beobachter

    @Test
    void tresorGeaendert_benachrichtigtDieBeobachter() {
        Sitzung s = sitzung(TresorTestAufbau.keinTresor());
        int[] zaehler = {0};
        s.beobachten(() -> zaehler[0]++);
        s.tresorGeaendert();
        assertEquals(1, zaehler[0]);
    }

    @Test
    void tresorStart_ruftDenStartdialogUndBenachrichtigt() {
        Sitzung s = sitzung(TresorTestAufbau.keinTresor());
        int[] zaehler = {0};
        s.beobachten(() -> zaehler[0]++);
        s.tresorStart();
        assertEquals(List.of("tresorStart"), dialoge.aufrufe);
        assertEquals(1, zaehler[0]);
        assertEquals(TresorZustand.OHNE_TRESOR_FORTGEFAHREN, s.tresorbedienung().tresor().zustand());
    }

    @Test
    void tresorStart_mitStandardDialoge_faehrtOhneTresorFort() {
        Dialoge ohneBildschirm = new Dialoge() {
            @Override
            public boolean bestaetigt(Rueckfrage frage) {
                return false;
            }

            @Override
            public boolean erneutVersuchen(Rueckfrage frage) {
                return false;
            }

            @Override
            public void fehler(String text) {
            }
        };
        Sitzung s = Sitzung.mitProfilUndTresor(ProfilZustand.keinProfil(), TresorTestAufbau.gesperrt(),
                new TestZwischenablage(), ohneBildschirm);
        s.tresorStart();
        assertEquals(TresorZustand.OHNE_TRESOR_FORTGEFAHREN, s.tresorbedienung().tresor().zustand());
        assertFalse(ohneBildschirm.tresorZuruecksetzenBestaetigt(), "Vorgabe: nie ohne ausdrueckliche Antwort");
    }

    @Test
    void tresorHandlungAnfordern_oeffnetDenDialogNurFuerAngeboteneHandlungen() {
        Sitzung s = sitzung(TresorTestAufbau.gesperrt());
        s.tresorHandlungAnfordern(TresorHandlung.PASSWORT_AENDERN);
        assertEquals(List.of(), dialoge.handlungen, "gesperrt: Passwort aendern wird nicht angeboten");
        s.tresorHandlungAnfordern(TresorHandlung.ENTSPERREN);
        assertEquals(List.of(TresorHandlung.ENTSPERREN), dialoge.handlungen);
    }

    @Test
    void tresorHandlungAnfordern_pruftDieDateiErneut_undBenachrichtigt() {
        SpeicherAblage ablage = new SpeicherAblage();
        Sitzung s = sitzung(TresorTestAufbau.oeffnen(ablage));
        int[] zaehler = {0};
        s.beobachten(() -> zaehler[0]++);
        int lesungen = ablage.lesungen();
        s.tresorHandlungAnfordern(TresorHandlung.EINRICHTEN);
        assertEquals(lesungen + 1, ablage.lesungen());
        assertEquals(1, zaehler[0]);
        assertEquals(List.of(TresorHandlung.EINRICHTEN), dialoge.handlungen);
    }

    @Test
    void tresorHandlungAnfordern_waehrendEinerHandlung_liestNichts() {
        SpeicherAblage ablage = new SpeicherAblage();
        Sitzung s = sitzung(TresorTestAufbau.oeffnen(ablage));
        int lesungen = ablage.lesungen();
        s.tresorbedienung().handlungBeginnt();
        s.tresorHandlungAnfordern(TresorHandlung.EINRICHTEN);
        assertEquals(lesungen, ablage.lesungen());
        s.tresorbedienung().handlungEndet();
    }

    // ------------------------------------------------------------------------------------ Beenden

    @Test
    void beendenAnfordern_sperrtDenTresor() {
        Sitzung s = sitzung(TresorTestAufbau.entsperrtMitEintrag());
        assertEquals(TresorZustand.ENTSPERRT, s.tresorbedienung().tresor().zustand());
        assertTrue(s.beendenAnfordern());
        assertEquals(TresorZustand.GESPERRT, s.tresorbedienung().tresor().zustand());
    }

    @Test
    void beendenAnfordern_abbrechen_laesstDenTresorEntsperrt() {
        Dialoge nein = new Dialoge() {
            @Override
            public boolean bestaetigt(Rueckfrage frage) {
                return false;
            }

            @Override
            public boolean erneutVersuchen(Rueckfrage frage) {
                return false;
            }

            @Override
            public void fehler(String text) {
            }
        };
        Sitzung s = Sitzung.mitProfilUndTresor(ProfilZustand.keinProfil(), TresorTestAufbau.entsperrtLeer(),
                new TestZwischenablage(), nein);
        Attrappen.scannen(s, Attrappen.DREI_MAILS);
        assertFalse(s.beendenAnfordern(), "Rueckfrage wird abgelehnt");
        assertEquals(TresorZustand.ENTSPERRT, s.tresorbedienung().tresor().zustand());
    }

    @Test
    void beendenAnfordern_waehrendEinerHandlung_beendetNichtUndSperrtNicht() {
        Sitzung s = sitzung(TresorTestAufbau.entsperrtLeer());
        s.tresorbedienung().handlungBeginnt();
        assertFalse(s.beendenAnfordern());
        assertEquals(TresorZustand.ENTSPERRT, s.tresorbedienung().tresor().zustand());
        assertEquals(List.of(), dialoge.aufrufe, "keine Rueckfrage und kein Eingriff waehrend der Handlung");
        s.tresorbedienung().handlungEndet();
        assertTrue(s.beendenAnfordern());
        assertEquals(TresorZustand.GESPERRT, s.tresorbedienung().tresor().zustand());
    }

    @Test
    void beendenAnfordern_ohneTresorOderGesperrt_bleibtUnveraendertMoeglich() {
        for (Tresor tresor : List.of(Tresor.ohneDatei(), TresorTestAufbau.gesperrt(), TresorTestAufbau.nichtLesbar(),
                TresorTestAufbau.ohneTresorFortgefahren())) {
            TresorZustand vorher = tresor.zustand();
            Sitzung s = sitzung(tresor);
            assertTrue(s.beendenAnfordern());
            assertEquals(vorher, tresor.zustand());
        }
    }

    // ------------------------------------------------------------------------------------ G-10

    @Test
    void bekannteGrenze_g10_keinSperrenWaehrendDerSitzung_nurBeimBeenden() {
        Sitzung s = sitzung(TresorTestAufbau.entsperrtLeer());
        Attrappen.scannen(s, Attrappen.DREI_MAILS);
        assertTrue(s.zuruecksetzenAnfordern());
        s.tresorGeaendert();
        s.tresorStart();
        assertEquals(TresorZustand.ENTSPERRT, s.tresorbedienung().tresor().zustand(),
                "Scannen, Zuruecksetzen und Startdialog sperren den Tresor nicht");
        assertTrue(s.beendenAnfordern());
        assertEquals(TresorZustand.GESPERRT, s.tresorbedienung().tresor().zustand());
    }

    @Test
    void derScanLiestDenTresorNie() {
        SpeicherAblage ablage = TresorTestAufbau.ablageMitTresor();
        Sitzung s = sitzung(TresorTestAufbau.oeffnen(ablage));
        int lesungen = ablage.lesungen();
        int schreibungen = ablage.schreibungen();
        Attrappen.scannen(s, Attrappen.ALLE_STUFEN);
        assertEquals(lesungen, ablage.lesungen());
        assertEquals(schreibungen, ablage.schreibungen());
    }
}
