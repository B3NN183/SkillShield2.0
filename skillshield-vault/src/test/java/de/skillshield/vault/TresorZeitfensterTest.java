package de.skillshield.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.vault.TresorTestdaten.SpeicherAblage;
import org.junit.jupiter.api.Test;

/**
 * Zeitfenster zwischen dem letzten Lesen und dem Ersetzen (tresor-grundlage T-4; OF-9, Nachtrag zu T-4, Punkt 1 und
 * 2b): Zwischen dem letzten Lesen der Datei und dem Ersetzen findet keine Ableitung statt. Leser und Schreiber
 * halten den Stand des Ableitungszaehlers {@code Schluesselableitung.ableitungen()} fest; er muss beim letzten Lesen
 * und beim Ersetzen gleich sein. Bei Einrichten und Passwortwechsel lag die Ableitung vor dem letzten Lesen (eine
 * beim Einrichten; beim Passwortwechsel zwei: das alte Passwort wird gegen den Schluessel geprueft, das neue
 * abgeleitet); Zuruecksetzen liest nie. Meldungen nennen nur Fall-IDs.
 */
class TresorZeitfensterTest {

    private static final class Messpunkte {
        final SpeicherAblage ablage = new SpeicherAblage();
        final Tresor tresor;
        int letzteLesung = -1;
        int beimErsetzen = -1;
        int lesungen;

        Messpunkte() {
            tresor = Tresor.oeffnenMitIterationen(() -> {
                letzteLesung = Schluesselableitung.ableitungen();
                lesungen++;
                return ablage.lesen();
            }, inhalt -> {
                beimErsetzen = Schluesselableitung.ableitungen();
                ablage.ersetzen(inhalt);
            }, 100_000);
        }

        void zuruecksetzenDerMarken() {
            letzteLesung = -1;
            beimErsetzen = -1;
        }
    }

    private static Messpunkte eingerichtet() {
        Messpunkte m = new Messpunkte();
        assertEquals(TresorErgebnis.OK, m.tresor.einrichten(TresorTestdaten.passwortA(), TresorTestdaten.passwortA()));
        return m;
    }

    @Test
    void einrichten_dieAbleitungLagVorDemLetztenLesen_undKeineZwischenLesenUndErsetzen() {
        Messpunkte m = new Messpunkte();
        int vorher = Schluesselableitung.ableitungen();
        int lesungen = m.lesungen;

        assertEquals(TresorErgebnis.OK, m.tresor.einrichten(TresorTestdaten.passwortA(),
                TresorTestdaten.passwortA()));

        assertEquals(lesungen + 1, m.lesungen, "genau ein Lesen");
        assertEquals(vorher + 1, m.letzteLesung, "die Ableitung lag vor dem letzten Lesen");
        assertEquals(m.letzteLesung, m.beimErsetzen, "keine Ableitung zwischen Lesen und Ersetzen");
        assertEquals(vorher + 1, Schluesselableitung.ableitungen(), "genau eine Ableitung");
    }

    @Test
    void passwortAendern_dieAbleitungenLagenVorDemLetztenLesen_undKeineZwischenLesenUndErsetzen() {
        Messpunkte m = eingerichtet();
        m.zuruecksetzenDerMarken();
        int vorher = Schluesselableitung.ableitungen();
        int lesungen = m.lesungen;

        assertEquals(TresorErgebnis.OK, m.tresor.passwortAendern(TresorTestdaten.passwortA(),
                TresorTestdaten.passwortB(), TresorTestdaten.passwortB()));

        assertEquals(lesungen + 1, m.lesungen, "genau ein Lesen");
        assertEquals(vorher + 2, m.letzteLesung, "altes Passwort pruefen und neuen Schluessel ableiten, dann lesen");
        assertEquals(m.letzteLesung, m.beimErsetzen, "keine Ableitung zwischen Lesen und Ersetzen");
        assertEquals(vorher + 2, Schluesselableitung.ableitungen(), "nicht mehr Ableitungen");
    }

    @Test
    void zuruecksetzen_liestNie_dieAbleitungLagVorDemErsetzen() {
        Messpunkte m = eingerichtet();
        m.zuruecksetzenDerMarken();
        int vorher = Schluesselableitung.ableitungen();
        int lesungen = m.lesungen;

        assertEquals(TresorErgebnis.OK, m.tresor.zuruecksetzen(TresorTestdaten.passwortB(),
                TresorTestdaten.passwortB()));

        assertEquals(lesungen, m.lesungen, "kein Lesen");
        assertEquals(vorher + 1, m.beimErsetzen, "die Ableitung lag vor dem Ersetzen");
        assertEquals(vorher + 1, Schluesselableitung.ableitungen(), "genau eine Ableitung");
    }

    @Test
    void eintragSchreiben_keineAbleitungImGanzenAblauf_alsoAuchNichtZwischenLesenUndErsetzen() {
        Messpunkte m = eingerichtet();
        m.zuruecksetzenDerMarken();
        int vorher = Schluesselableitung.ableitungen();
        int lesungen = m.lesungen;

        assertEquals(TresorErgebnis.OK, m.tresor.eintragSchreiben("probe", TresorTestdaten.formatDaten()));

        assertEquals(lesungen + 1, m.lesungen, "genau ein Lesen");
        assertEquals(vorher, m.letzteLesung, "beim Lesen");
        assertEquals(vorher, m.beimErsetzen, "beim Ersetzen");
        assertEquals(vorher, Schluesselableitung.ableitungen(), "keine Ableitung");
    }

    @Test
    void eintragEntfernen_keineAbleitungImGanzenAblauf_alsoAuchNichtZwischenLesenUndErsetzen() {
        Messpunkte m = eingerichtet();
        assertEquals(TresorErgebnis.OK, m.tresor.eintragSchreiben("probe", TresorTestdaten.formatDaten()));
        m.zuruecksetzenDerMarken();
        int vorher = Schluesselableitung.ableitungen();
        int lesungen = m.lesungen;

        assertEquals(TresorErgebnis.OK, m.tresor.eintragEntfernen("probe"));

        assertEquals(lesungen + 1, m.lesungen, "genau ein Lesen");
        assertEquals(vorher, m.letzteLesung, "beim Lesen");
        assertEquals(vorher, m.beimErsetzen, "beim Ersetzen");
        assertEquals(vorher, Schluesselableitung.ableitungen(), "keine Ableitung");
    }

    @Test
    void jedeHandlungMitSchreiben_belegtDieMarken_dieTestsSindNichtLeer() {
        Messpunkte m = eingerichtet();

        assertTrue(m.letzteLesung >= 0, "der Leser wurde aufgerufen");
        assertTrue(m.beimErsetzen >= 0, "der Schreiber wurde aufgerufen");
        assertTrue(m.beimErsetzen >= m.letzteLesung, "Ersetzen kommt nach dem Lesen");
    }
}
