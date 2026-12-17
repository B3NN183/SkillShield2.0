package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.Dateibericht;
import de.skillshield.io.Dateien;
import de.skillshield.io.FesteTexterkennung;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Zaehlung und Einordnung des erkannten Textes (datei-import-screenshots D-10, D-25, N-87; AK-21, AK-22, AK-24 bis
 * AK-26, AK-28; Grenzen G-72, G-74, G-104): mit fester Ausgabe der Texterkennung samt Sicherheiten ueber die Fassade.
 * Die Zahlen stehen als benannte Konstanten; die Nummern der Meldungen kommen aus den Aufzaehlungswerten. Sonderzeichen
 * stehen als benannte Konstanten aus {@link Zeichen}; die Datei ist reines ASCII.
 */
class BildEinordnungTest {

    private static final int M3 = Ablehnung.KEIN_TEXT.nummer();
    private static final int M5 = Ablehnung.ZU_LANG.nummer();
    private static final int M26 = Ablehnung.NICHT_SICHER_LESBAR.nummer();
    private static final int SICHER_GRENZE = 60;
    private static final int UNSICHER_GRENZE = 59;
    private static final int HOECHSTENS = 1_000_000;

    private static BildDatei.Ergebnis lesen(FesteTexterkennung t) throws DateiAbgelehnt {
        return BildFassadeHilfe.lesen(t);
    }

    // ------------------------------------------------------------------------------ AK-21, G-104

    @Test
    void dreiZeilenMitBindestrich_bleibenUnveraendert_derBerichtNenntDrei() throws DateiAbgelehnt {
        String roh = "Verbindung zu dbsrv-\nora01 fehlgeschlagen,\nsiehe Log-\nDatei und Pfad ab2-\nxy";
        BildDatei.Ergebnis e = BildFassadeHilfe.lesen(roh);
        assertEquals(roh, e.text(), "kein Umbruch entfernt, keiner eingefuegt");
        assertEquals(3, e.bericht().zeilenMitTrennstrich());
        assertEquals(5, e.bericht().zeilen());
    }

    @Test
    void bekannteGrenzeG104_einWertUeberEinZeilenendeWirdNichtErkannt_eineMarkierungVonHandErsetztIhn()
            throws DateiAbgelehnt {
        String mail = BildTestwerte.email(5);
        int at = mail.indexOf('@') + 1;
        String ganz = "Kontakt: " + mail + " bitte";
        String geteilt = "Kontakt: " + mail.substring(0, at) + "\n" + mail.substring(at) + " bitte";
        var scanner = DateiTestHilfe.standard();
        assertTrue(scanner.apply(ganz).stream().anyMatch(f -> f.originalValue().equals(mail)), "Vorbedingung");
        BildDatei.Ergebnis e = BildFassadeHilfe.lesen(geteilt);
        assertEquals(geteilt, e.text());
        assertTrue(scanner.apply(e.text()).stream().noneMatch(f -> f.originalValue().equals(mail)),
                "G-104: der ueber das Zeilenende geteilte Wert wird nicht erkannt");
        // eine von Hand gesetzte Markierung ueber beide Zeilen wird wie bei eingefuegtem Text ersetzt
        int von = e.text().indexOf(mail.substring(0, at));
        int bis = von + mail.length() + 1;
        Finding hand = Finding.manual(FindingType.TEXT, e.text().substring(von, bis), von, bis);
        String ersetzt = new Pseudonymizer().pseudonymize(e.text(), List.of(hand)).text();
        assertFalse(ersetzt.contains(mail.substring(at)), "die Ausgabe enthaelt den Wert nicht mehr");
        assertFalse(ersetzt.contains(mail.substring(0, at)));
    }

    // ------------------------------------------------------------------------------ AK-22

    @Test
    void keineNachkorrektur_einEntstelltesPasswortUndRnStattM_stehenGenauSoImText() throws DateiAbgelehnt {
        String roh = "Passwort: Sommer2O26! und Hornepage Sornmer";
        BildDatei.Ergebnis e = BildFassadeHilfe.lesen(roh);
        assertEquals(roh, e.text());
        assertEquals(BildBereinigung.bereinigen(roh).text(), e.text(), "zeichengleich der bereinigten Ausgabe");
    }

    // ------------------------------------------------------------------------------ AK-24

    @Test
    void sicherheit60IstSicher_59IstUnsicher_dasWortBleibtUnveraendert() throws DateiAbgelehnt {
        BildDatei.Ergebnis sicher = lesen(FesteTexterkennung.mitSicherheiten("ein Wort", 100, SICHER_GRENZE));
        assertEquals(0, sicher.bericht().unsichereWoerter());
        BildDatei.Ergebnis unsicher = lesen(FesteTexterkennung.mitSicherheiten("ein Wort", 100, UNSICHER_GRENZE));
        assertEquals(1, unsicher.bericht().unsichereWoerter());
        assertEquals("ein Wort", unsicher.text(), "das unsichere Wort steht unveraendert im Text");
        assertEquals(1, unsicher.bericht().zeilenMitUnsicheren());
    }

    @Test
    void dieZahlenImBericht_woerterUnsichereZeilenUndZeilenMitUnsicheren_stimmen() throws DateiAbgelehnt {
        String roh = "alpha beta gamma\ndelta\n\nepsilon zeta eta";
        FesteTexterkennung t = FesteTexterkennung.mitSicherheiten(roh, 95, 60, 59, 10, 100, 0, 59);
        Dateibericht.Bild b = lesen(t).bericht();
        assertEquals(7, b.woerter());
        assertEquals(4, b.unsichereWoerter(), "59, 10, 0 und 59");
        assertEquals(3, b.zeilenMitUnsicheren(), "Zeile 0 (gamma), Zeile 1 (delta) und Zeile 3 (zeta, eta)");
        assertEquals(3, b.zeilen(), "die Leerzeile zaehlt nicht");
        assertEquals(0, b.zeilenMitTrennstrich());
        assertEquals(BildFassadeHilfe.BREITE, b.breite());
        assertEquals(BildFassadeHilfe.HOEHE, b.hoehe());
    }

    @Test
    void zweiUnsichereWoerterEinerZeile_zaehlenEineZeileMitUnsicheren() throws DateiAbgelehnt {
        FesteTexterkennung t = FesteTexterkennung.mitSicherheiten("a b c\nd", 10, 10, 90, 90);
        Dateibericht.Bild b = lesen(t).bericht();
        assertEquals(2, b.unsichereWoerter());
        assertEquals(1, b.zeilenMitUnsicheren());
    }

    @Test
    void eineAusgabeOhneWorteintraege_hatNullWoerter_undNullUnsichere() throws DateiAbgelehnt {
        FesteTexterkennung t = FesteTexterkennung.mitWoertern("Text ohne Eintraege", new int[0], new int[0]);
        Dateibericht.Bild b = lesen(t).bericht();
        assertEquals(0, b.woerter());
        assertEquals(0, b.unsichereWoerter());
        assertEquals(1, b.zeilen());
    }

    // ------------------------------------------------------------------------------ AK-25

    @Test
    void zehnWoerterDavonFuenfUnsicher_genau50Prozent_werdenGeladen() throws DateiAbgelehnt {
        Dateibericht.Bild b = lesen(FesteTexterkennung.mitAnteil(10, 5)).bericht();
        assertEquals(10, b.woerter());
        assertEquals(5, b.unsichereWoerter());
    }

    @Test
    void zehnWoerterDavonSechsUnsicher_werdenMitM26AbgelehntMitBeidenZahlen() {
        DateiAbgelehnt e = BildFassadeHilfe.abgelehnt(FesteTexterkennung.mitAnteil(10, 6));
        assertEquals(M26, e.grund().nummer());
        assertEquals(6, e.zahl(), "unsichere Woerter");
        assertEquals(10, e.gesamt(), "Woerter insgesamt");
    }

    @Test
    void hundertWoerterEinundfuenfzigUnsicher_werdenAbgelehnt_fuenfzig_werdenGeladen() throws DateiAbgelehnt {
        DateiAbgelehnt e = BildFassadeHilfe.abgelehnt(FesteTexterkennung.mitAnteil(100, 51));
        assertEquals(M26, e.grund().nummer());
        assertEquals(51, e.zahl());
        assertEquals(100, e.gesamt());
        assertEquals(50, lesen(FesteTexterkennung.mitAnteil(100, 50)).bericht().unsichereWoerter());
    }

    @Test
    void neunWoerterAlleUnsicher_werdenNachDemAnteilNichtAbgelehnt() throws DateiAbgelehnt {
        Dateibericht.Bild b = lesen(FesteTexterkennung.mitAnteil(9, 9)).bericht();
        assertEquals(9, b.woerter());
        assertEquals(9, b.unsichereWoerter());
    }

    // ------------------------------------------------------------------------------ AK-26 [L]

    @Test
    void nichtsNurLeerraumOderNurEntfernteZeichen_ergibtM3() {
        List<String> texte = List.of("", "   ", " \n\t \n",
                Zeichen.WEICH + Zeichen.OHNE_BREITE + Zeichen.FORMFEED,
                Zeichen.GESCHUETZT + Zeichen.SCHMAL_GESCHUETZT, "\u0001" + Zeichen.ERSATZ + "\uD800");
        for (String t : texte) {
            DateiAbgelehnt e = BildFassadeHilfe.abgelehnt(FesteTexterkennung.fest(t));
            assertEquals(M3, e.grund().nummer(), "Text mit " + t.length() + " Zeichen");
        }
        assertEquals(M3, BildFassadeHilfe.meldung(FesteTexterkennung.leer()));
    }

    @Test
    void einBuchstabeInLeerraum_istText_undWirdGeladen() throws DateiAbgelehnt {
        assertEquals("\n\n x \n", BildFassadeHilfe.lesen("\n\n x \n").text());
    }

    // ------------------------------------------------------------------------------ AK-28

    @Test
    void eineMillionZeichen_werdenGeladen_eineMillionUndEinesErgebenM5() throws DateiAbgelehnt {
        assertEquals(HOECHSTENS, Dateien.MAX_ZEICHEN);
        BildDatei.Ergebnis e = BildFassadeHilfe.lesen("a".repeat(HOECHSTENS));
        assertEquals(HOECHSTENS, e.text().length());
        assertEquals(M5, BildFassadeHilfe.meldung(FesteTexterkennung.fest("a".repeat(HOECHSTENS + 1))));
    }

    @Test
    void gezaehltWirdNachDerBereinigung_entfernteZeichenZaehlenNicht_aufgeloesteZaehlenMit() throws DateiAbgelehnt {
        String mitStrichen = "a".repeat(HOECHSTENS) + Zeichen.WEICH + Zeichen.OHNE_BREITE + Zeichen.FORMFEED;
        assertEquals(HOECHSTENS, BildFassadeHilfe.lesen(mitStrichen).text().length(), "entfernte zaehlen nicht");
        String mitUmbruch = "a".repeat(HOECHSTENS - 1) + "\r\n";
        assertEquals(HOECHSTENS, BildFassadeHilfe.lesen(mitUmbruch).text().length(), "\\r\\n ist ein Zeichen");
        String mitLigatur = "a".repeat(HOECHSTENS - 2) + Zeichen.LIGATUR_FI;
        assertEquals(HOECHSTENS, BildFassadeHilfe.lesen(mitLigatur).text().length(), "fi: zwei Zeichen");
        String zuLang = "a".repeat(HOECHSTENS - 1) + Zeichen.LIGATUR_FI;
        assertEquals(M5, BildFassadeHilfe.meldung(FesteTexterkennung.fest(zuLang)), "eine Ligatur macht es zu lang");
    }

    @Test
    void dieLaengeGehtVorDemLeerraum_einMillionUndEinesLeerzeichenErgebenM5_nichtM3() {
        assertEquals(M5, BildFassadeHilfe.meldung(FesteTexterkennung.fest(" ".repeat(HOECHSTENS + 1))));
    }
}
