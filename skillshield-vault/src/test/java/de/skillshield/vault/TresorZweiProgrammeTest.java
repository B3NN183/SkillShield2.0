package de.skillshield.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.vault.TresorTestdaten.SpeicherAblage;
import java.io.IOException;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;

/**
 * Lesen vor Schreiben, zwei Programme auf derselben Ablage (tresor-grundlage T-4; AK-29, D-10, G-8, G-9): Eine
 * Aenderung des zweiten Programms an einem anderen Eintrag geht nicht verloren; hat das zweite Programm das Passwort
 * geaendert, den Tresor zurueckgesetzt, die Datei ersetzt oder entfernt, wird nichts geschrieben, der Schluessel
 * verworfen und der Zustand folgt der Datei. Zwei {@code Tresor}-Objekte auf derselben {@code SpeicherAblage} stehen
 * fuer zwei Programme. Meldungen nennen nur Fall-IDs.
 */
class TresorZweiProgrammeTest {

    private static final class Paar {
        final SpeicherAblage ablage = new SpeicherAblage();
        final Tresor a = TresorTestAufbau.eingerichtet(ablage);
        final Tresor b = TresorTestAufbau.offen(ablage);

        Paar() {
            assertEquals(TresorErgebnis.OK, b.entsperren(TresorTestdaten.passwortA()));
        }
    }

    private static byte[] inhalt(Tresor tresor, String name) {
        return tresor.eintragLesen(name).inhalt().orElseThrow();
    }

    @Test
    void ergaenztDasZweiteProgrammEinenEintragY_enthaeltDieDateiNachX_beideX_undY() {
        Paar p = new Paar();
        assertEquals(TresorErgebnis.OK, p.a.eintragSchreiben("anfang", new byte[] {1}));

        assertEquals(TresorErgebnis.OK, p.b.eintragSchreiben("y", new byte[] {2, 2}));
        assertEquals(TresorErgebnis.OK, p.a.eintragSchreiben("x", new byte[] {3, 3, 3}));

        Tresor pruefer = TresorTestAufbau.offen(p.ablage);
        assertEquals(TresorErgebnis.OK, pruefer.entsperren(TresorTestdaten.passwortA()));
        assertEquals(List.of("anfang", "x", "y"), pruefer.namen().namen());
        assertTrue(Arrays.equals(new byte[] {2, 2}, inhalt(pruefer, "y")), "y");
        assertTrue(Arrays.equals(new byte[] {3, 3, 3}, inhalt(pruefer, "x")), "x");
        assertEquals(TresorZustand.ENTSPERRT, p.a.zustand());
        assertEquals(TresorZustand.ENTSPERRT, p.b.zustand());
    }

    @Test
    void entferntDasZweiteProgrammEinenEintrag_bleibtDerEntfernteWeg_undAnderesErhalten() {
        Paar p = new Paar();
        assertEquals(TresorErgebnis.OK, p.a.eintragSchreiben("eins", new byte[] {1}));
        assertEquals(TresorErgebnis.OK, p.a.eintragSchreiben("zwei", new byte[] {2}));

        assertEquals(TresorErgebnis.OK, p.b.eintragEntfernen("eins"));
        assertEquals(TresorErgebnis.OK, p.a.eintragSchreiben("drei", new byte[] {3}));

        assertEquals(List.of("drei", "zwei"), p.a.namen().namen());
    }

    @Test
    void hatDasZweiteProgrammDasPasswortGeaendert_wirdNichtsGeschrieben_gesperrt_veraendert() {
        Paar p = new Paar();
        assertEquals(TresorErgebnis.OK, p.a.eintragSchreiben("probe", TresorTestdaten.formatDaten()));
        assertEquals(TresorErgebnis.OK, p.b.passwortAendern(TresorTestdaten.passwortA(), TresorTestdaten.passwortB(),
                TresorTestdaten.passwortB()));
        byte[] datei = TresorTestAufbau.datei(p.ablage);
        int schreibungen = p.ablage.schreibungen();
        byte[] schluessel = p.a.schluesselFeldFuerTests();

        assertEquals(TresorErgebnis.VERAENDERT, p.a.eintragSchreiben("x", new byte[] {1}));

        assertEquals(schreibungen, p.ablage.schreibungen(), "nichts geschrieben");
        assertTrue(Arrays.equals(datei, TresorTestAufbau.datei(p.ablage)), "byte-gleich");
        assertEquals(TresorZustand.GESPERRT, p.a.zustand());
        assertEquals(EnumSet.of(TresorHandlung.ENTSPERREN, TresorHandlung.ZURUECKSETZEN), p.a.handlungen());
        assertTrue(TresorTestAufbau.istNull(schluessel), "Schluessel ueberschrieben");
        assertEquals(TresorErgebnis.GESPERRT, p.a.eintragLesen("probe").ergebnis());
        assertEquals(TresorErgebnis.PASSWORT_FALSCH_ODER_VERAENDERT, p.a.entsperren(TresorTestdaten.passwortA()));
        assertEquals(TresorErgebnis.OK, p.a.entsperren(TresorTestdaten.passwortB()));
        assertTrue(Arrays.equals(TresorTestdaten.formatDaten(), inhalt(p.a, "probe")), "Inhalt blieb erhalten");
    }

    @Test
    void jedeEintragsoperation_nachPasswortwechselDesZweitenProgramms_istVeraendert_nichtsGeschrieben() {
        for (int op = 0; op < 5; op++) {
            Paar p = new Paar();
            assertEquals(TresorErgebnis.OK, p.b.passwortAendern(TresorTestdaten.passwortA(),
                    TresorTestdaten.passwortB(), TresorTestdaten.passwortB()));
            int schreibungen = p.ablage.schreibungen();
            TresorErgebnis ergebnis;
            switch (op) {
                case 0:
                    ergebnis = p.a.eintragSchreiben("x", new byte[1]);
                    break;
                case 1:
                    ergebnis = p.a.eintragEntfernen("x");
                    break;
                case 2:
                    ergebnis = p.a.eintragLesen("x").ergebnis();
                    break;
                case 3:
                    ergebnis = p.a.namen().ergebnis();
                    break;
                default:
                    ergebnis = p.a.passwortAendern(TresorTestdaten.passwortA(), TresorTestdaten.passwortC(),
                            TresorTestdaten.passwortC());
                    break;
            }

            assertEquals(TresorErgebnis.VERAENDERT, ergebnis, "operation-" + op);
            assertEquals(schreibungen, p.ablage.schreibungen(), "operation-" + op);
            assertEquals(TresorZustand.GESPERRT, p.a.zustand(), "operation-" + op);
        }
    }

    @Test
    void passwortwechselImZeitfensterNachDerAbleitung_istVeraendert_dasAlteWirdNichtUeberschrieben() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor b = TresorTestAufbau.eingerichtet(ablage);
        AtomicBoolean ausloeser = new AtomicBoolean(false);
        Tresor a = Tresor.oeffnenMitIterationen(() -> {
            if (ausloeser.compareAndSet(true, false)) {
                // das zweite Programm aendert das Passwort genau vor dem Lesen von A
                assertEquals(TresorErgebnis.OK, b.passwortAendern(TresorTestdaten.passwortA(),
                        TresorTestdaten.passwortC(), TresorTestdaten.passwortC()));
            }
            return ablage.lesen();
        }, ablage::ersetzen, 100_000);
        assertEquals(TresorErgebnis.OK, a.entsperren(TresorTestdaten.passwortA()));
        ausloeser.set(true);
        int schreibungenVorA = ablage.schreibungen();

        assertEquals(TresorErgebnis.VERAENDERT, a.passwortAendern(TresorTestdaten.passwortA(),
                TresorTestdaten.passwortB(), TresorTestdaten.passwortB()));

        assertEquals(schreibungenVorA + 1, ablage.schreibungen(), "nur das Schreiben von B, nichts von A");
        assertEquals(TresorZustand.GESPERRT, a.zustand());
        Tresor pruefer = TresorTestAufbau.offen(ablage);
        assertEquals(TresorErgebnis.OK, pruefer.entsperren(TresorTestdaten.passwortC()));
        assertEquals(TresorErgebnis.PASSWORT_FALSCH_ODER_VERAENDERT, TresorTestAufbau.offen(ablage).entsperren(
                TresorTestdaten.passwortB()));
    }

    @Test
    void hatDasZweiteProgrammZurueckgesetzt_istVeraendert_derAlteInhaltIstWeg() {
        Paar p = new Paar();
        assertEquals(TresorErgebnis.OK, p.a.eintragSchreiben("probe", TresorTestdaten.formatDaten()));
        assertEquals(TresorErgebnis.OK, p.b.zuruecksetzen(TresorTestdaten.passwortB(), TresorTestdaten.passwortB()));
        int schreibungen = p.ablage.schreibungen();

        assertEquals(TresorErgebnis.VERAENDERT, p.a.eintragSchreiben("x", new byte[1]));

        assertEquals(schreibungen, p.ablage.schreibungen());
        assertEquals(TresorErgebnis.OK, p.a.entsperren(TresorTestdaten.passwortB()));
        assertEquals(List.of(), p.a.namen().namen());
    }

    @Test
    void wurdeDieDateiDurchMuellErsetzt_istVeraendert_undNichtLesbar_nichtsGeschrieben() throws IOException {
        Paar p = new Paar();
        byte[] muell = new byte[100];
        p.ablage.ersetzen(muell);
        int schreibungen = p.ablage.schreibungen();

        assertEquals(TresorErgebnis.VERAENDERT, p.a.eintragSchreiben("x", new byte[1]));

        assertEquals(schreibungen, p.ablage.schreibungen());
        assertTrue(Arrays.equals(muell, TresorTestAufbau.datei(p.ablage)), "Muell wird nie ueberschrieben");
        assertEquals(TresorZustand.NICHT_LESBAR, p.a.zustand());
        assertEquals(EnumSet.of(TresorHandlung.ZURUECKSETZEN), p.a.handlungen());
        assertTrue(p.a.schluesselFeldFuerTests() == null, "Schluessel verworfen");
    }

    @Test
    void istDieDateiVerschwunden_istVeraendert_keinTresor() {
        SpeicherAblage ablage = new SpeicherAblage();
        AtomicBoolean weg = new AtomicBoolean(false);
        Tresor tresor = Tresor.oeffnenMitIterationen(() -> weg.get() ? Optional.empty() : ablage.lesen(),
                ablage::ersetzen, 100_000);
        assertEquals(TresorErgebnis.OK, tresor.einrichten(TresorTestdaten.passwortA(), TresorTestdaten.passwortA()));
        int schreibungen = ablage.schreibungen();
        weg.set(true);

        assertEquals(TresorErgebnis.VERAENDERT, tresor.eintragSchreiben("x", new byte[1]));

        assertEquals(schreibungen, ablage.schreibungen());
        assertEquals(TresorZustand.KEIN_TRESOR, tresor.zustand());
        assertEquals(EnumSet.of(TresorHandlung.EINRICHTEN), tresor.handlungen());
    }

    @Test
    void gleicherSaltAndereIterationszahlMitDemSchluesselDesTresors_istVeraendert_derSatzGehoertZusammen() {
        Paar p = new Paar();
        Kopf kopf = TresorTestAufbau.kopf(p.ablage);
        byte[] schluessel = p.a.schluesselFeldFuerTests().clone();
        SortedMap<String, byte[]> leer = new TreeMap<>();
        // eine gueltige Datei mit demselben Schluessel und Salt, aber einer anderen Iterationszahl im Kopf
        byte[] fremd = TresorFormat.verschluesseln(schluessel, kopf.salt(), kopf.iterationen() + 1,
                Eintraege.bauen(leer));
        try {
            p.ablage.ersetzen(fremd);
        } catch (IOException e) {
            throw new IllegalStateException("ablage");
        }
        int schreibungen = p.ablage.schreibungen();

        assertEquals(TresorErgebnis.VERAENDERT, p.a.eintragSchreiben("x", new byte[1]));

        assertEquals(schreibungen, p.ablage.schreibungen());
        assertEquals(TresorZustand.GESPERRT, p.a.zustand());
    }
}
