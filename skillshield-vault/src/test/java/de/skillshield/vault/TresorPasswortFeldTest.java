package de.skillshield.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.vault.TresorTestdaten.SpeicherAblage;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

/**
 * Passwort und Schluessel im Speicher (tresor-grundlage T-4; AK-13, AK-30, D-11): Jedes {@code char[]}, das eine
 * Methode des Tresors annimmt, ist nach dem Aufruf ueberschrieben, auf jedem Weg: Erfolg, Regelverstoss, falsches
 * Passwort, veraenderte Datei, Schreibfehler, Lesefehler, Programmfehler (Ausnahme). Die Schluesselbytes sind nach dem
 * Sperren, nach dem Passwortwechsel (der alte Schluessel), nach dem Zuruecksetzen und nach einer veraenderten Datei
 * ueberschrieben. Meldungen nennen nur Fall-IDs, nie ein Passwort.
 */
class TresorPasswortFeldTest {

    private static char[] pwA() {
        return TresorTestdaten.passwortA();
    }

    private static char[] pwB() {
        return TresorTestdaten.passwortB();
    }

    /** Ein Feld wird von der Methode uebergeben und danach auf Nullen geprueft; {@code feld} ist die Fall-ID. */
    private static void pruefeNull(char[] feld, String id) {
        assertTrue(TresorTestAufbau.istNull(feld), id + ": Feld nicht ueberschrieben");
    }

    // ---------------------------------------------------------------------------------- einrichten

    @Test
    void einrichten_ueberschreibtBeideFelder_aufJedemWeg() {
        // Erfolg
        char[] pw = pwA();
        char[] wdh = pwA();
        assertEquals(TresorErgebnis.OK, TresorTestAufbau.offen(new SpeicherAblage()).einrichten(pw, wdh));
        pruefeNull(pw, "ok-pw");
        pruefeNull(wdh, "ok-wdh");

        // Regelverstoss, Wiederholung abweichend
        for (char[][] paar : new char[][][] {{TresorTestdaten.passwortZuKurz(), TresorTestdaten.passwortZuKurz()},
            {TresorTestdaten.passwortZuLang(), TresorTestdaten.passwortZuLang()}, {new char[0], new char[0]},
            {pwA(), pwB()}}) {
            TresorTestAufbau.offen(new SpeicherAblage()).einrichten(paar[0], paar[1]);
            pruefeNull(paar[0], "regel-pw");
            pruefeNull(paar[1], "regel-wdh");
        }

        // Schreibfehler
        SpeicherAblage voll = new SpeicherAblage();
        voll.schreibfehlerSetzen(true);
        pw = pwA();
        wdh = pwA();
        assertEquals(TresorErgebnis.NICHT_GESPEICHERT, TresorTestAufbau.offen(voll).einrichten(pw, wdh));
        pruefeNull(pw, "schreibfehler-pw");
        pruefeNull(wdh, "schreibfehler-wdh");

        // Datei existiert inzwischen
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor erster = TresorTestAufbau.offen(ablage);
        TresorTestAufbau.eingerichtet(ablage).sperren();
        pw = pwB();
        wdh = pwB();
        assertEquals(TresorErgebnis.VERAENDERT, erster.einrichten(pw, wdh));
        pruefeNull(pw, "veraendert-pw");
        pruefeNull(wdh, "veraendert-wdh");

        // schon entsperrt
        Tresor offen = TresorTestAufbau.eingerichtet(new SpeicherAblage());
        pw = pwB();
        wdh = pwB();
        assertEquals(TresorErgebnis.VERAENDERT, offen.einrichten(pw, wdh));
        pruefeNull(pw, "entsperrt-pw");
        pruefeNull(wdh, "entsperrt-wdh");
    }

    @Test
    void einrichten_ausnahme_ueberschreibtTrotzdemDasAndereFeld() {
        Tresor tresor = TresorTestAufbau.offen(new SpeicherAblage());
        char[] pw = pwA();
        NullPointerException e = assertThrows(NullPointerException.class, () -> tresor.einrichten(pw, null));
        pruefeNull(pw, "ausnahme-pw");
        assertEquals("wiederholung", e.getMessage());
        char[] wdh = pwA();
        e = assertThrows(NullPointerException.class, () -> tresor.einrichten(null, wdh));
        pruefeNull(wdh, "ausnahme-wdh");
        assertEquals("passwort", e.getMessage());
        assertEquals(TresorZustand.KEIN_TRESOR, tresor.zustand());
    }

    // ---------------------------------------------------------------------------------- entsperren

    @Test
    void entsperren_ueberschreibtDasFeld_aufJedemWeg() {
        SpeicherAblage ablage = TresorTestAufbau.ablageMitTresor();
        char[] pw = pwA();
        assertEquals(TresorErgebnis.OK, TresorTestAufbau.offen(ablage).entsperren(pw));
        pruefeNull(pw, "ok");

        for (char[] falsch : new char[][] {pwB(), TresorTestdaten.passwortZuKurz(), TresorTestdaten.passwortZuLang(),
            new char[0], new char[] {' ', ' ', ' ', ' ', ' ', ' ', ' ', ' ', ' ', ' ', ' ', ' ', ' '}}) {
            TresorTestAufbau.offen(ablage).entsperren(falsch);
            pruefeNull(falsch, "falsch-" + falsch.length);
        }

        pw = pwA();
        assertEquals(TresorErgebnis.NICHT_LESBAR, TresorTestAufbau.offen(new SpeicherAblage(new byte[20]))
                .entsperren(pw));
        pruefeNull(pw, "nicht-lesbar");

        SpeicherAblage kaputt = TresorTestAufbau.ablageMitTresor();
        Tresor tresor = TresorTestAufbau.offen(kaputt);
        kaputt.lesefehlerSetzen(true);
        pw = pwA();
        assertEquals(TresorErgebnis.NICHT_LESBAR, tresor.entsperren(pw));
        pruefeNull(pw, "lesefehler");

        pw = pwA();
        assertEquals(TresorErgebnis.VERAENDERT, TresorTestAufbau.offen(new SpeicherAblage()).entsperren(pw));
        pruefeNull(pw, "keine-datei");

        // schon entsperrt: richtig und falsch
        Tresor offen = TresorTestAufbau.eingerichtet(new SpeicherAblage());
        pw = pwA();
        assertEquals(TresorErgebnis.OK, offen.entsperren(pw));
        pruefeNull(pw, "entsperrt-ok");
        pw = pwB();
        assertEquals(TresorErgebnis.PASSWORT_FALSCH_ODER_VERAENDERT, offen.entsperren(pw));
        pruefeNull(pw, "entsperrt-falsch");

        // Ausnahme
        char[] nichts = null;
        assertThrows(NullPointerException.class, () -> TresorTestAufbau.offen(ablage).entsperren(nichts));
    }

    // ---------------------------------------------------------------------------------- passwortAendern

    @Test
    void passwortAendern_ueberschreibtAlleDreiFelder_aufJedemWeg() {
        // Erfolg
        Tresor tresor = TresorTestAufbau.eingerichtet(new SpeicherAblage());
        char[] alt = pwA();
        char[] neu = pwB();
        char[] wdh = pwB();
        assertEquals(TresorErgebnis.OK, tresor.passwortAendern(alt, neu, wdh));
        pruefeDrei(alt, neu, wdh, "ok");

        // falsches altes Passwort, Regelverstoss, Wiederholung abweichend
        Tresor zweiter = TresorTestAufbau.eingerichtet(new SpeicherAblage());
        for (char[][] f : new char[][][] {{pwB(), pwB(), pwB()},
            {pwA(), TresorTestdaten.passwortZuKurz(), TresorTestdaten.passwortZuKurz()},
            {pwA(), TresorTestdaten.passwortZuLang(), TresorTestdaten.passwortZuLang()},
            {pwA(), new char[0], new char[0]}, {pwA(), pwB(), TresorTestdaten.passwortC()}, {new char[0], pwB(), pwB()}}) {
            zweiter.passwortAendern(f[0], f[1], f[2]);
            pruefeDrei(f[0], f[1], f[2], "fehlerweg");
        }

        // Schreibfehler
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor dritter = TresorTestAufbau.eingerichtet(ablage);
        ablage.schreibfehlerSetzen(true);
        alt = pwA();
        neu = pwB();
        wdh = pwB();
        assertEquals(TresorErgebnis.NICHT_GESPEICHERT, dritter.passwortAendern(alt, neu, wdh));
        pruefeDrei(alt, neu, wdh, "schreibfehler");

        // gesperrt
        Tresor gesperrt = TresorTestAufbau.eingerichtet(new SpeicherAblage());
        gesperrt.sperren();
        alt = pwA();
        neu = pwB();
        wdh = pwB();
        assertEquals(TresorErgebnis.GESPERRT, gesperrt.passwortAendern(alt, neu, wdh));
        pruefeDrei(alt, neu, wdh, "gesperrt");

        // Datei veraendert
        SpeicherAblage geteilt = new SpeicherAblage();
        Tresor a = TresorTestAufbau.eingerichtet(geteilt);
        Tresor b = TresorTestAufbau.offen(geteilt);
        assertEquals(TresorErgebnis.OK, b.entsperren(pwA()));
        assertEquals(TresorErgebnis.OK, b.passwortAendern(pwA(), TresorTestdaten.passwortC(),
                TresorTestdaten.passwortC()));
        alt = pwA();
        neu = pwB();
        wdh = pwB();
        assertEquals(TresorErgebnis.VERAENDERT, a.passwortAendern(alt, neu, wdh));
        pruefeDrei(alt, neu, wdh, "veraendert");
    }

    private static void pruefeDrei(char[] alt, char[] neu, char[] wdh, String id) {
        pruefeNull(alt, id + "-alt");
        pruefeNull(neu, id + "-neu");
        pruefeNull(wdh, id + "-wdh");
    }

    @Test
    void passwortAendern_ausnahme_ueberschreibtDieUebrigenFelder() {
        Tresor tresor = TresorTestAufbau.eingerichtet(new SpeicherAblage());
        char[] alt = pwA();
        char[] neu = pwB();

        assertThrows(NullPointerException.class, () -> tresor.passwortAendern(alt, neu, null));

        pruefeNull(alt, "ausnahme-alt");
        pruefeNull(neu, "ausnahme-neu");
        assertEquals(TresorZustand.ENTSPERRT, tresor.zustand());
    }

    // ---------------------------------------------------------------------------------- zuruecksetzen

    @Test
    void zuruecksetzen_ueberschreibtBeideFelder_aufJedemWeg() {
        SpeicherAblage ablage = TresorTestAufbau.ablageMitTresor();
        char[] neu = pwB();
        char[] wdh = pwB();
        assertEquals(TresorErgebnis.OK, TresorTestAufbau.offen(ablage).zuruecksetzen(neu, wdh));
        pruefeNull(neu, "ok-neu");
        pruefeNull(wdh, "ok-wdh");

        for (char[][] f : new char[][][] {{TresorTestdaten.passwortZuKurz(), TresorTestdaten.passwortZuKurz()},
            {pwA(), pwB()}, {new char[0], new char[0]}}) {
            TresorTestAufbau.offen(ablage).zuruecksetzen(f[0], f[1]);
            pruefeNull(f[0], "regel-neu");
            pruefeNull(f[1], "regel-wdh");
        }

        SpeicherAblage voll = TresorTestAufbau.ablageMitTresor();
        Tresor tresor = TresorTestAufbau.offen(voll);
        voll.schreibfehlerSetzen(true);
        neu = pwB();
        wdh = pwB();
        assertEquals(TresorErgebnis.NICHT_GESPEICHERT, tresor.zuruecksetzen(neu, wdh));
        pruefeNull(neu, "schreibfehler-neu");
        pruefeNull(wdh, "schreibfehler-wdh");

        neu = pwB();
        wdh = pwB();
        assertEquals(TresorErgebnis.VERAENDERT, TresorTestAufbau.offen(new SpeicherAblage()).zuruecksetzen(neu, wdh));
        pruefeNull(neu, "keine-datei-neu");
        pruefeNull(wdh, "keine-datei-wdh");

        char[] a = pwA();
        Tresor offen = TresorTestAufbau.offen(ablage);
        assertThrows(NullPointerException.class, () -> offen.zuruecksetzen(a, null));
        pruefeNull(a, "ausnahme-neu");
    }

    // ---------------------------------------------------------------------------------- Schluesselbytes

    @Test
    void schluessel_nachSperren_nachWechsel_nachZuruecksetzen_nachVeraenderterDatei_ueberschrieben() {
        // sperren
        Tresor tresor = TresorTestAufbau.eingerichtet(new SpeicherAblage());
        byte[] schluessel = tresor.schluesselFeldFuerTests();
        assertFalse(TresorTestAufbau.istNull(schluessel), "vorher gefuellt");
        tresor.sperren();
        assertTrue(TresorTestAufbau.istNull(schluessel), "nach sperren");

        // Passwortwechsel: der alte Schluessel wird ueberschrieben, der neue ist ein anderes Feld
        Tresor wechsel = TresorTestAufbau.eingerichtet(new SpeicherAblage());
        byte[] alterSchluessel = wechsel.schluesselFeldFuerTests();
        byte[] alteKopie = alterSchluessel.clone();
        assertEquals(TresorErgebnis.OK, wechsel.passwortAendern(pwA(), pwB(), pwB()));
        assertTrue(TresorTestAufbau.istNull(alterSchluessel), "alter Schluessel nach Wechsel");
        byte[] neuerSchluessel = wechsel.schluesselFeldFuerTests();
        assertFalse(TresorTestAufbau.istNull(neuerSchluessel), "neuer Schluessel gefuellt");
        assertFalse(Arrays.equals(alteKopie, neuerSchluessel), "neuer Schluessel ist anders");

        // Zuruecksetzen aus entsperrt
        byte[] vorReset = wechsel.schluesselFeldFuerTests();
        assertEquals(TresorErgebnis.OK, wechsel.zuruecksetzen(pwA(), pwA()));
        assertTrue(TresorTestAufbau.istNull(vorReset), "alter Schluessel nach Zuruecksetzen");

        // Datei von einem zweiten Programm veraendert
        SpeicherAblage geteilt = new SpeicherAblage();
        Tresor a = TresorTestAufbau.eingerichtet(geteilt);
        Tresor b = TresorTestAufbau.offen(geteilt);
        assertEquals(TresorErgebnis.OK, b.entsperren(pwA()));
        assertEquals(TresorErgebnis.OK, b.passwortAendern(pwA(), pwB(), pwB()));
        byte[] veraltet = a.schluesselFeldFuerTests();
        assertEquals(TresorErgebnis.VERAENDERT, a.eintragSchreiben("probe", new byte[1]));
        assertTrue(TresorTestAufbau.istNull(veraltet), "Schluessel nach veraenderter Datei");
        assertEquals(null, a.schluesselFeldFuerTests());
    }

    @Test
    void schluessel_beiFehlgeschlagenemWechsel_bleibtDerAlteGueltig() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = TresorTestAufbau.eingerichtet(ablage);
        byte[] schluessel = tresor.schluesselFeldFuerTests();
        byte[] kopie = schluessel.clone();
        ablage.schreibfehlerSetzen(true);

        assertEquals(TresorErgebnis.NICHT_GESPEICHERT, tresor.passwortAendern(pwA(), pwB(), pwB()));

        assertFalse(TresorTestAufbau.istNull(schluessel), "alter Schluessel nicht geloescht");
        assertTrue(Arrays.equals(kopie, tresor.schluesselFeldFuerTests()), "alter Schluessel gilt weiter");
        ablage.schreibfehlerSetzen(false);
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("probe", new byte[1]));
        assertEquals(TresorErgebnis.OK, TresorTestAufbau.offen(ablage).entsperren(pwA()));
    }
}
