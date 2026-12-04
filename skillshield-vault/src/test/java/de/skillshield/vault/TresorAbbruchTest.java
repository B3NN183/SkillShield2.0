package de.skillshield.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.vault.TresorTestdaten.SpeicherAblage;
import java.io.IOException;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * Abbrueche und Fehler von Schreiber und Leser an jeder Stelle (tresor-grundlage T-4; AK-12, AK-26 Logikebene,
 * AK-28, D-9, D-12): Scheitert das Schreiben bei Einrichten, Eintrag schreiben und entfernen, Passwort aendern oder
 * Zuruecksetzen, ist die Ablage byte-gleich dem alten Stand, der Zustand im Speicher bleibt unveraendert, das alte
 * Passwort gilt weiter, und der Tresor bleibt bedienbar. Ein Fehler des Lesers ist eine nicht lesbare Datei. Der
 * Schreiber wirft sowohl {@link IOException} als auch {@link RuntimeException}. Meldungen nennen nur Fall-IDs.
 */
class TresorAbbruchTest {

    /** Ein Tresor auf der Ablage, dessen Schreiber auf Wunsch eine {@code IOException} oder eine Laufzeitausnahme wirft. */
    private static final class Probe {
        final SpeicherAblage ablage = new SpeicherAblage();
        final AtomicInteger art = new AtomicInteger(0);
        final AtomicInteger versuche = new AtomicInteger(0);
        final Tresor tresor;

        Probe(boolean einrichten) {
            tresor = Tresor.oeffnenMitIterationen(ablage::lesen, inhalt -> {
                versuche.incrementAndGet();
                if (art.get() == 1) {
                    throw new IOException("Tresordatei");
                }
                if (art.get() == 2) {
                    throw new IllegalStateException("Tresordatei");
                }
                ablage.ersetzen(inhalt);
            }, 100_000);
            if (einrichten) {
                assertEquals(TresorErgebnis.OK, tresor.einrichten(TresorTestdaten.passwortA(),
                        TresorTestdaten.passwortA()));
                assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("probe", TresorTestdaten.formatDaten()));
            }
        }

        void scheitern(int welche) {
            art.set(welche);
        }
    }

    // ---------------------------------------------------------------------------------- Einrichten

    @Test
    void einrichten_schreiberScheitert_nichtsAngelegt_zustandUnveraendert_dannGelingtEs() {
        for (int art = 1; art <= 2; art++) {
            Probe p = new Probe(false);
            p.scheitern(art);

            assertEquals(TresorErgebnis.NICHT_GESPEICHERT,
                    p.tresor.einrichten(TresorTestdaten.passwortA(), TresorTestdaten.passwortA()), "art-" + art);

            assertTrue(p.ablage.inhaltKopie().isEmpty(), "keine Datei, art-" + art);
            assertEquals(TresorZustand.KEIN_TRESOR, p.tresor.zustand(), "art-" + art);
            assertEquals(EnumSet.of(TresorHandlung.EINRICHTEN), p.tresor.handlungen(), "art-" + art);
            assertEquals(TresorErgebnis.GESPERRT, p.tresor.eintragSchreiben("probe", new byte[1]), "art-" + art);

            p.scheitern(0);
            assertEquals(TresorErgebnis.OK, p.tresor.einrichten(TresorTestdaten.passwortA(),
                    TresorTestdaten.passwortA()), "art-" + art);
            assertEquals(TresorZustand.ENTSPERRT, p.tresor.zustand(), "art-" + art);
        }
    }

    // ---------------------------------------------------------------------------------- Eintrag schreiben, entfernen

    @Test
    void eintragSchreibenUndEntfernen_schreiberScheitert_ablageByteGleich_bleibtEntsperrt_dannGelingtEs() {
        for (int art = 1; art <= 2; art++) {
            Probe p = new Probe(true);
            byte[] datei = TresorTestAufbau.datei(p.ablage);
            p.scheitern(art);

            assertEquals(TresorErgebnis.NICHT_GESPEICHERT, p.tresor.eintragSchreiben("neu", new byte[] {1}),
                    "schreiben-" + art);
            assertEquals(TresorErgebnis.NICHT_GESPEICHERT, p.tresor.eintragSchreiben("probe", new byte[] {2}),
                    "ersetzen-" + art);
            assertEquals(TresorErgebnis.NICHT_GESPEICHERT, p.tresor.eintragEntfernen("probe"), "entfernen-" + art);

            assertTrue(Arrays.equals(datei, TresorTestAufbau.datei(p.ablage)), "byte-gleich, art-" + art);
            assertEquals(TresorZustand.ENTSPERRT, p.tresor.zustand(), "art-" + art);
            assertEquals(List.of("probe"), p.tresor.namen().namen(), "art-" + art);
            assertTrue(Arrays.equals(TresorTestdaten.formatDaten(),
                    p.tresor.eintragLesen("probe").inhalt().orElseThrow()), "probe unveraendert, art-" + art);

            p.scheitern(0);
            assertEquals(TresorErgebnis.OK, p.tresor.eintragSchreiben("neu", new byte[] {1}), "art-" + art);
            assertEquals(List.of("neu", "probe"), p.tresor.namen().namen(), "art-" + art);
        }
    }

    // ---------------------------------------------------------------------------------- Passwort aendern

    @Test
    void passwortAendern_schreiberScheitert_dasPasswortWurdeNichtGeaendert_dasAlteGiltWeiter() {
        for (int art = 1; art <= 2; art++) {
            Probe p = new Probe(true);
            byte[] datei = TresorTestAufbau.datei(p.ablage);
            Kopf kopf = TresorTestAufbau.kopf(p.ablage);
            byte[] schluessel = p.tresor.schluesselFeldFuerTests().clone();
            p.scheitern(art);

            assertEquals(TresorErgebnis.NICHT_GESPEICHERT, p.tresor.passwortAendern(TresorTestdaten.passwortA(),
                    TresorTestdaten.passwortB(), TresorTestdaten.passwortB()), "art-" + art);

            assertTrue(Arrays.equals(datei, TresorTestAufbau.datei(p.ablage)), "byte-gleich, art-" + art);
            assertEquals(TresorZustand.ENTSPERRT, p.tresor.zustand(), "art-" + art);
            assertTrue(Arrays.equals(schluessel, p.tresor.schluesselFeldFuerTests()), "alter Schluessel, art-" + art);
            // der Speicherzustand bleibt beim alten Salt: schreiben mit dem alten Schluessel gelingt und passt
            p.scheitern(0);
            assertEquals(TresorErgebnis.OK, p.tresor.eintragSchreiben("zweiter", new byte[] {5}), "art-" + art);
            assertTrue(Arrays.equals(kopf.salt(), TresorTestAufbau.kopf(p.ablage).salt()), "alter Salt, art-" + art);
            Tresor pruefer = TresorTestAufbau.offen(p.ablage);
            assertEquals(TresorErgebnis.PASSWORT_FALSCH_ODER_VERAENDERT, pruefer.entsperren(
                    TresorTestdaten.passwortB()), "neues Passwort gilt nicht, art-" + art);
            assertEquals(TresorErgebnis.OK, pruefer.entsperren(TresorTestdaten.passwortA()), "art-" + art);
            // und ein zweiter Versuch gelingt
            assertEquals(TresorErgebnis.OK, p.tresor.passwortAendern(TresorTestdaten.passwortA(),
                    TresorTestdaten.passwortB(), TresorTestdaten.passwortB()), "art-" + art);
            assertEquals(TresorErgebnis.OK, TresorTestAufbau.offen(p.ablage).entsperren(TresorTestdaten.passwortB()),
                    "art-" + art);
        }
    }

    // ---------------------------------------------------------------------------------- Zuruecksetzen

    @Test
    void zuruecksetzen_schreiberScheitert_ausEntsperrt_ablageByteGleich_altesPasswortGilt() {
        for (int art = 1; art <= 2; art++) {
            Probe p = new Probe(true);
            byte[] datei = TresorTestAufbau.datei(p.ablage);
            p.scheitern(art);

            assertEquals(TresorErgebnis.NICHT_GESPEICHERT, p.tresor.zuruecksetzen(TresorTestdaten.passwortB(),
                    TresorTestdaten.passwortB()), "art-" + art);

            assertTrue(Arrays.equals(datei, TresorTestAufbau.datei(p.ablage)), "byte-gleich, art-" + art);
            assertEquals(TresorZustand.ENTSPERRT, p.tresor.zustand(), "art-" + art);
            assertEquals(List.of("probe"), p.tresor.namen().namen(), "Inhalt unveraendert, art-" + art);
            assertEquals(TresorErgebnis.OK, TresorTestAufbau.offen(p.ablage).entsperren(
                    TresorTestdaten.passwortA()), "art-" + art);
        }
    }

    @Test
    void zuruecksetzen_schreiberScheitert_ausGesperrtUndNichtLesbar_zustandUnveraendert() {
        for (int art = 1; art <= 2; art++) {
            Probe gesperrt = new Probe(true);
            gesperrt.tresor.sperren();
            byte[] datei = TresorTestAufbau.datei(gesperrt.ablage);
            gesperrt.scheitern(art);

            assertEquals(TresorErgebnis.NICHT_GESPEICHERT, gesperrt.tresor.zuruecksetzen(TresorTestdaten.passwortB(),
                    TresorTestdaten.passwortB()), "gesperrt-" + art);
            assertEquals(TresorZustand.GESPERRT, gesperrt.tresor.zustand(), "gesperrt-" + art);
            assertTrue(Arrays.equals(datei, TresorTestAufbau.datei(gesperrt.ablage)), "gesperrt-" + art);

            SpeicherAblage kaputt = new SpeicherAblage(new byte[30]);
            kaputt.schreibfehlerSetzen(true);
            Tresor nichtLesbar = TresorTestAufbau.offen(kaputt);
            assertEquals(TresorErgebnis.NICHT_GESPEICHERT, nichtLesbar.zuruecksetzen(TresorTestdaten.passwortB(),
                    TresorTestdaten.passwortB()), "nicht-lesbar-" + art);
            assertEquals(TresorZustand.NICHT_LESBAR, nichtLesbar.zustand(), "nicht-lesbar-" + art);
            assertTrue(Arrays.equals(new byte[30], TresorTestAufbau.datei(kaputt)), "nicht-lesbar-" + art);
        }
    }

    // ---------------------------------------------------------------------------------- Leser

    @Test
    void leserScheitert_beiEntsperren_istNichtLesbar_keinSchreiben() {
        SpeicherAblage ablage = TresorTestAufbau.ablageMitTresor();
        Tresor tresor = TresorTestAufbau.offen(ablage);
        int schreibungen = ablage.schreibungen();
        ablage.lesefehlerSetzen(true);

        assertEquals(TresorErgebnis.NICHT_LESBAR, tresor.entsperren(TresorTestdaten.passwortA()));

        assertEquals(TresorZustand.NICHT_LESBAR, tresor.zustand());
        assertEquals(schreibungen, ablage.schreibungen());
    }

    @Test
    void leserScheitert_beiJederEintragsoperationUndBeimPasswortwechsel_istVeraendert_nichtsGeschrieben() {
        for (int op = 0; op < 5; op++) {
            SpeicherAblage ablage = new SpeicherAblage();
            Tresor tresor = TresorTestAufbau.eingerichtet(ablage);
            byte[] datei = TresorTestAufbau.datei(ablage);
            byte[] schluessel = tresor.schluesselFeldFuerTests();
            int schreibungen = ablage.schreibungen();
            ablage.lesefehlerSetzen(true);
            TresorErgebnis ergebnis;
            switch (op) {
                case 0:
                    ergebnis = tresor.eintragSchreiben("probe", new byte[1]);
                    break;
                case 1:
                    ergebnis = tresor.eintragEntfernen("probe");
                    break;
                case 2:
                    ergebnis = tresor.eintragLesen("probe").ergebnis();
                    break;
                case 3:
                    ergebnis = tresor.namen().ergebnis();
                    break;
                default:
                    ergebnis = tresor.passwortAendern(TresorTestdaten.passwortA(), TresorTestdaten.passwortB(),
                            TresorTestdaten.passwortB());
                    break;
            }

            assertEquals(TresorErgebnis.VERAENDERT, ergebnis, "operation-" + op);
            assertEquals(schreibungen, ablage.schreibungen(), "operation-" + op);
            assertEquals(TresorZustand.NICHT_LESBAR, tresor.zustand(), "operation-" + op);
            assertTrue(TresorTestAufbau.istNull(schluessel), "Schluessel verworfen, operation-" + op);
            assertTrue(Arrays.equals(datei, TresorTestAufbau.datei(ablage)), "byte-gleich, operation-" + op);
            ablage.lesefehlerSetzen(false);
            assertEquals(TresorErgebnis.OK, tresor.entsperren(TresorTestdaten.passwortA()), "operation-" + op);
        }
    }

    @Test
    void leserScheitert_beimEinrichten_istVeraendert_nichtsGeschrieben_undBeimZuruecksetzenLiestNiemand() {
        SpeicherAblage leer = new SpeicherAblage();
        Tresor tresor = TresorTestAufbau.offen(leer);
        leer.lesefehlerSetzen(true);

        assertEquals(TresorErgebnis.VERAENDERT, tresor.einrichten(TresorTestdaten.passwortA(),
                TresorTestdaten.passwortA()));
        assertEquals(0, leer.schreibungen());
        assertEquals(TresorZustand.NICHT_LESBAR, tresor.zustand());

        // Zuruecksetzen liest den alten Inhalt nie: es gelingt trotz Lesefehler
        int lesungen = leer.lesungen();
        assertEquals(TresorErgebnis.OK, tresor.zuruecksetzen(TresorTestdaten.passwortA(), TresorTestdaten.passwortA()));
        assertEquals(lesungen, leer.lesungen(), "Zuruecksetzen liest nicht");
        leer.lesefehlerSetzen(false);
        assertEquals(TresorErgebnis.OK, TresorTestAufbau.offen(leer).entsperren(TresorTestdaten.passwortA()));
    }

    @Test
    void zustandNachSchreibfehlerBeiEinrichtenAusNichtLesbarerDatei_bleibtNichtLesbar() {
        SpeicherAblage kaputt = new SpeicherAblage(new byte[10]);
        Tresor tresor = TresorTestAufbau.offen(kaputt);

        assertEquals(TresorErgebnis.VERAENDERT, tresor.einrichten(TresorTestdaten.passwortA(),
                TresorTestdaten.passwortA()));

        assertEquals(TresorZustand.NICHT_LESBAR, tresor.zustand());
        assertEquals(0, kaputt.schreibungen());
        assertTrue(Arrays.equals(new byte[10], TresorTestAufbau.datei(kaputt)), "wird nie ueberschrieben");
    }
}
