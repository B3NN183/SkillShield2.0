package de.skillshield.ui.logik;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.ui.TresorTestAufbau;
import de.skillshield.ui.logik.Tresorbedienung.Antwort;
import de.skillshield.ui.logik.Tresorbedienung.Startart;
import de.skillshield.vault.Tresor;
import de.skillshield.vault.TresorErgebnis;
import de.skillshield.vault.TresorHandlung;
import de.skillshield.vault.TresorTestdaten.SpeicherAblage;
import de.skillshield.vault.TresorZustand;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Bedienlogik des Tresors (tresor-grundlage T-6; AK-3, AK-4, AK-6, AK-8, AK-9 Angebot, AK-34, AK-36): Texte je Zustand
 * und Ergebnis, Startart, Handlungen in fester Reihenfolge, Live-Pruefung, Ueberschreiben der Passwoerter und die
 * Sperre von {@code aktualisieren()} und {@code sperren()} waehrend einer Handlung. Die Marke darf nie in einem Text
 * erscheinen. Nur synthetische Testdaten aus {@code TresorTestdaten}, alles im Arbeitsspeicher.
 *
 * <p>Zur Meldung bei KEIN_TRESOR nach "veraendert": AK-36 nennt genau diese Meldungen und keine weitere
 * ("Tresor wurde veraendert, bitte neu entsperren"); sie bleibt deshalb auch dann der Text.
 */
class TresorbedienungTest {

    private static Tresorbedienung bedienung(Tresor tresor) {
        return new Tresorbedienung(tresor);
    }

    private static boolean nurNull(char[] feld) {
        for (char c : feld) {
            if (c != '\0') {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------------------------ Texte je Zustand

    @Test
    void statustext_folgtDemZustand() {
        assertEquals(Texte.TRESOR_KEIN, bedienung(TresorTestAufbau.keinTresor()).statustext());
        assertEquals(Texte.TRESOR_GESPERRT, bedienung(TresorTestAufbau.gesperrt()).statustext());
        assertEquals(Texte.TRESOR_ENTSPERRT, bedienung(TresorTestAufbau.entsperrtLeer()).statustext());
        assertEquals(Texte.TRESOR_NICHT_LESBAR_STATUS, bedienung(TresorTestAufbau.nichtLesbar()).statustext());
        assertEquals(Texte.TRESOR_OHNE_FORTGEFAHREN,
                bedienung(TresorTestAufbau.ohneTresorFortgefahren()).statustext());
    }

    @Test
    void statustexte_sindFestUndVerschieden() {
        List<String> texte = List.of(Texte.TRESOR_KEIN, Texte.TRESOR_GESPERRT, Texte.TRESOR_ENTSPERRT,
                Texte.TRESOR_NICHT_LESBAR_STATUS, Texte.TRESOR_OHNE_FORTGEFAHREN);
        assertEquals(5, texte.stream().distinct().count());
        assertEquals("Kein Tresor eingerichtet (optional)", Texte.TRESOR_KEIN);
        assertEquals("Tresor gesperrt", Texte.TRESOR_GESPERRT);
        assertEquals("Tresor entsperrt", Texte.TRESOR_ENTSPERRT);
        assertEquals("Tresordatei nicht lesbar", Texte.TRESOR_NICHT_LESBAR_STATUS);
        assertEquals("Ohne Tresor fortgefahren", Texte.TRESOR_OHNE_FORTGEFAHREN);
    }

    @Test
    void statustextWechseltMitDemZustandDesTresors() {
        Tresor tresor = TresorTestAufbau.entsperrtLeer();
        Tresorbedienung b = bedienung(tresor);
        assertEquals(Texte.TRESOR_ENTSPERRT, b.statustext());
        assertTrue(b.sperren());
        assertEquals(Texte.TRESOR_GESPERRT, b.statustext());
    }

    // ------------------------------------------------------------------------------------ Startart, Handlungen

    @Test
    void startart_jeZustand() {
        assertEquals(Optional.empty(), bedienung(TresorTestAufbau.keinTresor()).startart());
        assertEquals(Optional.of(Startart.ENTSPERREN), bedienung(TresorTestAufbau.gesperrt()).startart());
        assertEquals(Optional.of(Startart.NICHT_LESBAR), bedienung(TresorTestAufbau.nichtLesbar()).startart());
        assertEquals(Optional.empty(), bedienung(TresorTestAufbau.entsperrtLeer()).startart());
        assertEquals(Optional.empty(), bedienung(TresorTestAufbau.ohneTresorFortgefahren()).startart());
    }

    @Test
    void handlungen_jeZustandInFesterReihenfolge() {
        assertEquals(List.of(TresorHandlung.EINRICHTEN), bedienung(TresorTestAufbau.keinTresor()).handlungen());
        assertEquals(List.of(TresorHandlung.ENTSPERREN, TresorHandlung.ZURUECKSETZEN),
                bedienung(TresorTestAufbau.gesperrt()).handlungen());
        assertEquals(List.of(TresorHandlung.PASSWORT_AENDERN, TresorHandlung.ZURUECKSETZEN),
                bedienung(TresorTestAufbau.entsperrtLeer()).handlungen());
        assertEquals(List.of(TresorHandlung.ZURUECKSETZEN), bedienung(TresorTestAufbau.nichtLesbar()).handlungen());
    }

    @Test
    void handlungenOhneTresorFortgefahren_bietenEinrichtenAn() {
        Tresorbedienung b = bedienung(TresorTestAufbau.ohneTresorFortgefahren());
        assertEquals(List.of(TresorHandlung.EINRICHTEN), b.handlungen());
    }

    @Test
    void menuetexte_sindFestUndVerschieden() {
        List<String> texte = new ArrayList<>();
        for (TresorHandlung h : TresorHandlung.values()) {
            String text = Tresorbedienung.menuetext(h);
            assertNotNull(text);
            assertFalse(text.isBlank());
            texte.add(text);
        }
        assertEquals(TresorHandlung.values().length, texte.stream().distinct().count());
        assertEquals("Tresor einrichten …", Tresorbedienung.menuetext(TresorHandlung.EINRICHTEN));
        assertEquals("Passwort ändern …", Tresorbedienung.menuetext(TresorHandlung.PASSWORT_AENDERN));
    }

    // ------------------------------------------------------------------------------------ Meldungen (AK-36)

    @Test
    void jedesErgebnisHatEineFesteMeldung_nurOkIstErfolg() {
        Tresorbedienung b = bedienung(TresorTestAufbau.gesperrt());
        for (TresorErgebnis ergebnis : TresorErgebnis.values()) {
            Antwort antwort = b.antwortFuer(ergebnis, false);
            assertEquals(ergebnis == TresorErgebnis.OK, antwort.erfolg(), ergebnis.name());
            assertEquals(ergebnis == TresorErgebnis.OK, antwort.meldung().isEmpty(), ergebnis.name());
        }
    }

    @Test
    void meldungen_habenDenFestenWortlaut() {
        Tresorbedienung b = bedienung(TresorTestAufbau.gesperrt());
        assertEquals(Texte.PASSWORT_ZU_KURZ, b.antwortFuer(TresorErgebnis.PASSWORT_ZU_KURZ, false).meldung());
        assertEquals(Texte.PASSWORT_ZU_LANG, b.antwortFuer(TresorErgebnis.PASSWORT_ZU_LANG, false).meldung());
        assertEquals(Texte.PASSWORT_LEER, b.antwortFuer(TresorErgebnis.PASSWORT_LEER, false).meldung());
        assertEquals(Texte.WIEDERHOLUNG_ABWEICHEND,
                b.antwortFuer(TresorErgebnis.WIEDERHOLUNG_ABWEICHEND, false).meldung());
        assertEquals("Passwort falsch oder Tresordatei verändert.",
                b.antwortFuer(TresorErgebnis.PASSWORT_FALSCH_ODER_VERAENDERT, false).meldung());
        assertEquals("Tresordatei nicht lesbar.", b.antwortFuer(TresorErgebnis.NICHT_LESBAR, false).meldung());
        assertEquals("Tresor wurde verändert, bitte neu entsperren.",
                b.antwortFuer(TresorErgebnis.VERAENDERT, false).meldung());
        assertEquals(Texte.TRESOR_NICHT_GESPEICHERT,
                b.antwortFuer(TresorErgebnis.NICHT_GESPEICHERT, false).meldung());
        assertEquals("Das Passwort ist zu kurz (mindestens 12 Zeichen).", Texte.PASSWORT_ZU_KURZ);
        assertEquals("Tresordatei nicht mehr vorhanden. Bitte den Dialog schließen und den Tresor neu einrichten.",
                Texte.TRESOR_NICHT_MEHR_VORHANDEN);
    }

    @Test
    void veraendertUndGesperrt_folgenDemZustand() {
        Tresorbedienung gesperrt = bedienung(TresorTestAufbau.gesperrt());
        assertEquals(Texte.TRESOR_VERAENDERT, gesperrt.antwortFuer(TresorErgebnis.VERAENDERT, false).meldung());
        assertEquals(Texte.TRESOR_VERAENDERT, gesperrt.antwortFuer(TresorErgebnis.GESPERRT, false).meldung());
        Tresorbedienung unlesbar = bedienung(TresorTestAufbau.nichtLesbar());
        assertEquals(Texte.TRESOR_NICHT_LESBAR, unlesbar.antwortFuer(TresorErgebnis.VERAENDERT, false).meldung());
        assertEquals(Texte.TRESOR_NICHT_LESBAR, unlesbar.antwortFuer(TresorErgebnis.GESPERRT, false).meldung());
        // AK-36, Ergaenzt T-6: Datei inzwischen fort (KEIN_TRESOR), also nicht "bitte neu entsperren"
        Tresorbedienung fort = bedienung(TresorTestAufbau.keinTresor());
        assertEquals(Texte.TRESOR_NICHT_MEHR_VORHANDEN, fort.antwortFuer(TresorErgebnis.VERAENDERT, false).meldung());
        assertEquals(Texte.TRESOR_NICHT_MEHR_VORHANDEN, fort.antwortFuer(TresorErgebnis.GESPERRT, false).meldung());
    }

    @Test
    void dateiNachDemEntsperrenGeloescht_entsperrenMeldetNichtMehrVorhanden() {
        TresorTestAufbau.Aussenwelt welt = new TresorTestAufbau.Aussenwelt(TresorTestAufbau.ablageMitTresor());
        Tresorbedienung b = bedienung(welt.tresor());
        assertEquals(TresorZustand.GESPERRT, b.tresor().zustand());
        welt.loeschen();
        Antwort antwort = b.entsperren(TresorTestAufbau.passwortA());
        assertFalse(antwort.erfolg());
        assertEquals(TresorZustand.KEIN_TRESOR, b.tresor().zustand());
        assertEquals(Texte.TRESOR_NICHT_MEHR_VORHANDEN, antwort.meldung());
    }

    @Test
    void nichtGespeichert_beimPasswortWechselSagtDassDasPasswortNichtGeaendertWurde() {
        Tresorbedienung b = bedienung(TresorTestAufbau.entsperrtLeer());
        for (TresorErgebnis ergebnis : List.of(TresorErgebnis.NICHT_GESPEICHERT,
                TresorErgebnis.GRENZE_UEBERSCHRITTEN)) {
            String sonst = b.antwortFuer(ergebnis, false).meldung();
            String wechsel = b.antwortFuer(ergebnis, true).meldung();
            assertEquals(Texte.TRESOR_NICHT_GESPEICHERT, sonst);
            assertTrue(wechsel.startsWith(Texte.TRESOR_NICHT_GESPEICHERT), ergebnis.name());
            assertTrue(wechsel.contains(Texte.PASSWORT_NICHT_GEAENDERT), ergebnis.name());
        }
    }

    /** AK-17: was passiert ist, was man tun kann, benutzbar; nur allgemeiner Ort, nie ein Pfad. */
    @Test
    void ak17_nichtGespeichert_sagtWasUndWasTunUndNenntKeinenPfad() {
        String text = Texte.TRESOR_NICHT_GESPEICHERT;
        for (String stichwort : List.of("nicht gespeichert", "nichts verändert", "Schreibrechte", "Speicherplatz",
                "IT-Betreuung", "benutzbar", "ohne Tresor")) {
            assertTrue(text.contains(stichwort), stichwort);
        }
        assertFalse(text.contains("\\"), "kein Rückstrich");
        assertFalse(text.contains("/"), "kein Schrägstrich");
        assertFalse(java.util.regex.Pattern.compile("(^|\\s)[A-Za-z]:").matcher(text).find(), "kein Laufwerk");
        assertFalse(text.contains("AppData"));
        assertFalse(text.contains("user.home"));
        assertFalse(text.contains("skillshield-tresor.bin"));
    }

    /**
     * AK-18: eine Stelle liefert den Text für Einrichten, Passwort ändern und Zurücksetzen (Zusatz beim Wechsel);
     * Merken und Entfernen mit "Nichts gemerkt"/"Nichts entfernt" prüfen BegriffsbedienungTest und BegriffslisteTest.
     */
    @Test
    void ak18_nichtGespeichert_einText_zusatzNurBeimPasswortwechsel() {
        Tresorbedienung b = bedienung(TresorTestAufbau.entsperrtLeer());
        assertEquals(Texte.TRESOR_NICHT_GESPEICHERT, b.antwortFuer(TresorErgebnis.NICHT_GESPEICHERT, false).meldung());
        assertEquals(Texte.TRESOR_NICHT_GESPEICHERT + Texte.PASSWORT_NICHT_GEAENDERT,
                b.antwortFuer(TresorErgebnis.NICHT_GESPEICHERT, true).meldung());
    }

    @Test
    void keineMeldungUndKeinStatusNenntDieMarkeOderDenEintrag() {
        Tresor tresor = TresorTestAufbau.entsperrtMitEintrag();
        Tresorbedienung b = bedienung(tresor);
        List<String> alle = new ArrayList<>();
        for (TresorErgebnis ergebnis : TresorErgebnis.values()) {
            alle.add(b.antwortFuer(ergebnis, false).meldung());
            alle.add(b.antwortFuer(ergebnis, true).meldung());
            alle.add(b.antwortFuer(ergebnis, false).toString());
        }
        alle.add(b.statustext());
        alle.add(b.toString());
        for (TresorHandlung h : TresorHandlung.values()) {
            alle.add(Tresorbedienung.menuetext(h));
        }
        alle.add(b.regelhinweis(TresorTestAufbau.passwortZuKurz(), null).orElse(""));
        for (String text : alle) {
            assertFalse(text.contains(TresorTestAufbau.marke()), text);
            assertFalse(text.contains(TresorTestAufbau.EINTRAG), text);
        }
    }

    @Test
    void antwort_toStringNenntNurErfolg() {
        Antwort antwort = new Antwort(false, "GEHEIM-TESTWERT-4711");
        assertFalse(antwort.toString().contains("GEHEIM"));
        assertEquals("Antwort[erfolg=false]", antwort.toString());
    }

    // ------------------------------------------------------------------------------------ Live-Pruefung

    @Test
    void regelhinweis_ersteVerletzteRegel() {
        Tresorbedienung b = bedienung(TresorTestAufbau.keinTresor());
        assertEquals(Optional.of(Texte.PASSWORT_ZU_KURZ),
                b.regelhinweis(TresorTestAufbau.passwortZuKurz(), TresorTestAufbau.passwortZuKurz()));
        assertEquals(Optional.of(Texte.PASSWORT_ZU_LANG),
                b.regelhinweis(TresorTestAufbau.passwortZuLang(), TresorTestAufbau.passwortZuLang()));
        assertEquals(Optional.of(Texte.PASSWORT_LEER), b.regelhinweis(new char[0], new char[0]));
        assertEquals(Optional.of(Texte.WIEDERHOLUNG_ABWEICHEND),
                b.regelhinweis(TresorTestAufbau.passwortA(), TresorTestAufbau.passwortB()));
        assertEquals(Optional.empty(), b.regelhinweis(TresorTestAufbau.passwortA(), TresorTestAufbau.passwortA()));
    }

    @Test
    void regelhinweisUndAbsendbar_lassenDieFelderUnveraendert() {
        Tresorbedienung b = bedienung(TresorTestAufbau.keinTresor());
        char[] pw = TresorTestAufbau.passwortA();
        char[] wdh = TresorTestAufbau.passwortB();
        char[] pwKopie = pw.clone();
        char[] wdhKopie = wdh.clone();
        b.regelhinweis(pw, wdh);
        b.absendbar(pw, wdh);
        assertTrue(Arrays.equals(pwKopie, pw), "Passwort unveraendert");
        assertTrue(Arrays.equals(wdhKopie, wdh), "Wiederholung unveraendert");
    }

    // Zeichen ab U+0300: die Laenge ist erst beim Absenden pruefbar (Nachtrag zu T-4, Punkt 4)

    @Test
    void regelhinweis_beiZeichenAbU0300_istLeer_dieFelderBleibenUnveraendert() {
        Tresorbedienung b = bedienung(TresorTestAufbau.keinTresor());
        char[] pw = TresorTestAufbau.passwortUmlaute();
        char[] wdh = TresorTestAufbau.passwortA();
        char[] pwKopie = pw.clone();
        char[] wdhKopie = wdh.clone();
        assertTrue(pw.length >= 12);
        assertEquals(Optional.empty(), b.regelhinweis(pw, wdh), "keine Pruefung moeglich, also kein Hinweis");
        assertEquals(Optional.empty(), b.regelhinweis(pw, pw.clone()));
        assertEquals(Optional.empty(), b.regelhinweis(wdh, pw), "auch in der Wiederholung");
        assertEquals(Optional.empty(), b.regelhinweis(pw, null));
        assertTrue(Arrays.equals(pwKopie, pw), "Passwort unveraendert");
        assertTrue(Arrays.equals(wdhKopie, wdh), "Wiederholung unveraendert");
    }

    @Test
    void absendbar_beiZeichenAbU0300_nurBeiNichtLeeremPasswort() {
        Tresorbedienung b = bedienung(TresorTestAufbau.keinTresor());
        char[] pw = TresorTestAufbau.passwortUmlaute();
        char[] pwKopie = pw.clone();
        assertTrue(b.absendbar(pw, pw.clone()));
        assertTrue(b.absendbar(pw, TresorTestAufbau.passwortA()), "die Regeln prueft der Tresor beim Absenden");
        assertTrue(b.absendbar(pw, null));
        assertFalse(b.absendbar(new char[0], pw), "leeres Passwort mit Zeichen ab U+0300 in der Wiederholung");
        assertTrue(Arrays.equals(pwKopie, pw), "Passwort unveraendert");
    }

    @Test
    void einrichten_mitZeichenAbU0300_gelingtBeiGleicherWiederholung() {
        Tresorbedienung b = bedienung(TresorTestAufbau.keinTresor());
        Antwort antwort = b.einrichten(TresorTestAufbau.passwortUmlaute(), TresorTestAufbau.passwortUmlaute());
        assertTrue(antwort.erfolg());
        assertEquals(TresorZustand.ENTSPERRT, b.tresor().zustand());
    }

    @Test
    void einrichten_mitZeichenAbU0300_meldetWiederholungAbweichendErstBeimAbsenden() {
        Tresorbedienung b = bedienung(TresorTestAufbau.keinTresor());
        Antwort antwort = b.einrichten(TresorTestAufbau.passwortUmlaute(), TresorTestAufbau.passwortA());
        assertFalse(antwort.erfolg());
        assertEquals(Texte.WIEDERHOLUNG_ABWEICHEND, antwort.meldung());
        assertEquals(TresorZustand.KEIN_TRESOR, b.tresor().zustand());
    }

    @Test
    void absendbar_nurBeiGueltigemPasswortMitPassenderWiederholung() {
        Tresorbedienung b = bedienung(TresorTestAufbau.keinTresor());
        assertTrue(b.absendbar(TresorTestAufbau.passwortA(), TresorTestAufbau.passwortA()));
        assertFalse(b.absendbar(TresorTestAufbau.passwortA(), TresorTestAufbau.passwortB()));
        assertFalse(b.absendbar(TresorTestAufbau.passwortZuKurz(), TresorTestAufbau.passwortZuKurz()));
        assertFalse(b.absendbar(TresorTestAufbau.passwortZuLang(), TresorTestAufbau.passwortZuLang()));
        assertFalse(b.absendbar(new char[0], new char[0]));
    }

    // ------------------------------------------------------------------------------------ Handlungen

    @Test
    void einrichten_gelingt_undUeberschreibtBeideFelder() {
        Tresorbedienung b = bedienung(TresorTestAufbau.keinTresor());
        char[] pw = TresorTestAufbau.passwortA();
        char[] wdh = TresorTestAufbau.passwortA();
        Antwort antwort = b.einrichten(pw, wdh);
        assertTrue(antwort.erfolg());
        assertEquals(TresorZustand.ENTSPERRT, b.tresor().zustand());
        assertTrue(nurNull(pw));
        assertTrue(nurNull(wdh));
    }

    @Test
    void einrichten_zuKurz_meldetUndUeberschreibt() {
        Tresorbedienung b = bedienung(TresorTestAufbau.keinTresor());
        char[] pw = TresorTestAufbau.passwortZuKurz();
        char[] wdh = TresorTestAufbau.passwortZuKurz();
        Antwort antwort = b.einrichten(pw, wdh);
        assertFalse(antwort.erfolg());
        assertEquals(Texte.PASSWORT_ZU_KURZ, antwort.meldung());
        assertEquals(TresorZustand.KEIN_TRESOR, b.tresor().zustand());
        assertTrue(nurNull(pw));
        assertTrue(nurNull(wdh));
    }

    @Test
    void entsperren_falschesPasswort_meldetFalschUndUeberschreibt() {
        Tresorbedienung b = bedienung(TresorTestAufbau.gesperrt());
        char[] pw = TresorTestAufbau.passwortB();
        Antwort antwort = b.entsperren(pw);
        assertFalse(antwort.erfolg());
        assertEquals(Texte.PASSWORT_FALSCH, antwort.meldung());
        assertEquals(TresorZustand.GESPERRT, b.tresor().zustand());
        assertTrue(nurNull(pw));
    }

    @Test
    void entsperren_leeresPasswort_meldetFalsch() {
        Tresorbedienung b = bedienung(TresorTestAufbau.gesperrt());
        Antwort antwort = b.entsperren(new char[0]);
        assertFalse(antwort.erfolg());
        assertEquals(Texte.PASSWORT_FALSCH, antwort.meldung());
    }

    @Test
    void entsperren_richtigesPasswort_gelingt() {
        Tresorbedienung b = bedienung(TresorTestAufbau.gesperrt());
        char[] pw = TresorTestAufbau.passwortA();
        assertTrue(b.entsperren(pw).erfolg());
        assertEquals(TresorZustand.ENTSPERRT, b.tresor().zustand());
        assertTrue(nurNull(pw));
    }

    @Test
    void passwortAendern_gelingt_undUeberschreibtAlleDreiFelder() {
        Tresorbedienung b = bedienung(TresorTestAufbau.entsperrtLeer());
        char[] alt = TresorTestAufbau.passwortA();
        char[] neu = TresorTestAufbau.passwortB();
        char[] wdh = TresorTestAufbau.passwortB();
        assertTrue(b.passwortAendern(alt, neu, wdh).erfolg());
        assertTrue(nurNull(alt));
        assertTrue(nurNull(neu));
        assertTrue(nurNull(wdh));
        assertTrue(b.sperren());
        assertTrue(b.entsperren(TresorTestAufbau.passwortB()).erfolg());
    }

    @Test
    void passwortAendern_falschesBisherigesPasswort_meldetFalsch() {
        Tresorbedienung b = bedienung(TresorTestAufbau.entsperrtLeer());
        Antwort antwort = b.passwortAendern(TresorTestAufbau.passwortC(), TresorTestAufbau.passwortB(),
                TresorTestAufbau.passwortB());
        assertFalse(antwort.erfolg());
        assertEquals(Texte.PASSWORT_FALSCH, antwort.meldung());
    }

    @Test
    void passwortAendern_speichernScheitert_meldetNichtGeaendert() {
        SpeicherAblage ablage = TresorTestAufbau.ablageMitTresor();
        Tresorbedienung b = bedienung(TresorTestAufbau.oeffnen(ablage));
        assertTrue(b.entsperren(TresorTestAufbau.passwortA()).erfolg());
        ablage.schreibfehlerSetzen(true);
        Antwort antwort = b.passwortAendern(TresorTestAufbau.passwortA(), TresorTestAufbau.passwortB(),
                TresorTestAufbau.passwortB());
        assertFalse(antwort.erfolg());
        assertTrue(antwort.meldung().startsWith(Texte.TRESOR_NICHT_GESPEICHERT));
        assertTrue(antwort.meldung().contains(Texte.PASSWORT_NICHT_GEAENDERT));
    }

    @Test
    void zuruecksetzen_ersetztDenTresorDurchEinenNeuen() {
        Tresorbedienung b = bedienung(TresorTestAufbau.gesperrt());
        char[] neu = TresorTestAufbau.passwortB();
        char[] wdh = TresorTestAufbau.passwortB();
        assertTrue(b.zuruecksetzen(neu, wdh).erfolg());
        assertTrue(nurNull(neu));
        assertTrue(nurNull(wdh));
        assertEquals(TresorZustand.ENTSPERRT, b.tresor().zustand());
    }

    @Test
    void zuruecksetzen_wiederholungAbweichend_meldetUndUeberschreibt() {
        Tresorbedienung b = bedienung(TresorTestAufbau.nichtLesbar());
        char[] neu = TresorTestAufbau.passwortA();
        char[] wdh = TresorTestAufbau.passwortB();
        Antwort antwort = b.zuruecksetzen(neu, wdh);
        assertEquals(Texte.WIEDERHOLUNG_ABWEICHEND, antwort.meldung());
        assertTrue(nurNull(neu));
        assertTrue(nurNull(wdh));
    }

    @Test
    void einrichten_ohneSchreibmoeglichkeit_meldetNichtGespeichertUndUeberschreibtTrotzdem() {
        Tresorbedienung b = bedienung(Tresor.ohneDatei());
        char[] pw = TresorTestAufbau.passwortA();
        char[] wdh = TresorTestAufbau.passwortA();
        Antwort antwort = b.einrichten(pw, wdh);
        assertFalse(antwort.erfolg());
        assertEquals(Texte.TRESOR_NICHT_GESPEICHERT, antwort.meldung());
        assertTrue(nurNull(pw));
        assertTrue(nurNull(wdh));
    }

    @Test
    void ohneTresorFortfahren_merktNurDenZustand_ohneLesenOderSchreiben() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresorbedienung b = bedienung(TresorTestAufbau.oeffnen(ablage));
        int lesungen = ablage.lesungen();
        b.ohneTresorFortfahren();
        assertEquals(TresorZustand.OHNE_TRESOR_FORTGEFAHREN, b.tresor().zustand());
        assertEquals(lesungen, ablage.lesungen());
        assertEquals(0, ablage.schreibungen());
        assertEquals(Optional.empty(), b.startart());
    }

    // ------------------------------------------------------------------------------------ Lauf einer Handlung

    @Test
    void sperrenUndAktualisieren_tunNichts_solangeEineHandlungLaeuft() {
        SpeicherAblage ablage = TresorTestAufbau.ablageMitTresor();
        Tresorbedienung b = bedienung(TresorTestAufbau.oeffnen(ablage));
        assertTrue(b.entsperren(TresorTestAufbau.passwortA()).erfolg());
        int lesungen = ablage.lesungen();
        b.handlungBeginnt();
        assertTrue(b.handlungLaeuft());
        assertFalse(b.sperren());
        assertFalse(b.aktualisieren());
        assertEquals(TresorZustand.ENTSPERRT, b.tresor().zustand());
        assertEquals(lesungen, ablage.lesungen());
        b.handlungEndet();
        assertFalse(b.handlungLaeuft());
        assertTrue(b.aktualisieren());
        assertTrue(b.sperren());
        assertEquals(TresorZustand.GESPERRT, b.tresor().zustand());
    }

    @Test
    void handlungEndet_zaehltNieUnterNull() {
        Tresorbedienung b = bedienung(TresorTestAufbau.keinTresor());
        b.handlungEndet();
        b.handlungEndet();
        assertFalse(b.handlungLaeuft());
        b.handlungBeginnt();
        assertTrue(b.handlungLaeuft());
        b.handlungBeginnt();
        b.handlungEndet();
        assertTrue(b.handlungLaeuft());
        b.handlungEndet();
        assertFalse(b.handlungLaeuft());
    }

    @Test
    void zuruecksetzenVorbereiten_pruefungDerDateiVorDerBestaetigung() {
        SpeicherAblage ablage = TresorTestAufbau.ablageMitTresor();
        Tresorbedienung b = bedienung(TresorTestAufbau.oeffnen(ablage));
        assertTrue(b.zuruecksetzenVorbereiten());
        int lesungen = ablage.lesungen();
        assertTrue(b.zuruecksetzenVorbereiten());
        assertEquals(lesungen + 1, ablage.lesungen(), "die Datei wird bei jedem Aufruf erneut geprueft");
        ablage.lesefehlerSetzen(true);
        assertTrue(b.zuruecksetzenVorbereiten(), "nicht lesbar: nur Zuruecksetzen wird angeboten");
        assertEquals(TresorZustand.NICHT_LESBAR, b.tresor().zustand());
    }

    @Test
    void zuruecksetzenVorbereiten_ohneDatei_bietetNichtsAn() {
        Tresorbedienung b = bedienung(TresorTestAufbau.keinTresor());
        assertFalse(b.zuruecksetzenVorbereiten());
    }

    @Test
    void zuruecksetzenVorbereiten_waehrendEinerHandlung_liestNichts() {
        SpeicherAblage ablage = TresorTestAufbau.ablageMitTresor();
        Tresorbedienung b = bedienung(TresorTestAufbau.oeffnen(ablage));
        int lesungen = ablage.lesungen();
        b.handlungBeginnt();
        b.zuruecksetzenVorbereiten();
        assertEquals(lesungen, ablage.lesungen());
        b.handlungEndet();
    }

    // ------------------------------------------------------------------------------------ Sonstiges

    @Test
    void toString_nenntNurDenZustand() {
        Tresorbedienung b = bedienung(TresorTestAufbau.entsperrtMitEintrag());
        assertEquals("Tresorbedienung[ENTSPERRT]", b.toString());
    }

    @Test
    void konstruktor_verlangtEinenTresor() {
        assertThrows(NullPointerException.class, () -> new Tresorbedienung(null));
    }

    @Test
    void eintragsinhaltBleibtImTresor_nichtInDerBedienung() {
        Tresor tresor = TresorTestAufbau.entsperrtMitEintrag();
        Tresorbedienung b = bedienung(tresor);
        assertTrue(b.sperren());
        String alles = b.statustext() + b + b.handlungen() + b.startart();
        assertFalse(alles.contains(TresorTestAufbau.marke()));
    }
}
