package de.skillshield.io.export;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Die Restsuche als Rechenschritt (datei-import-stufe1 T-5, D-8, D-24; AK-34): jeder Resttext wird einmal als Ganzes
 * durchsucht; ein Fund, dessen Wert abgewaehlt ist, bleibt stehen und zaehlt nur; jeder andere sperrt. Alle Daten sind
 * erfunden.
 */
class RestsucheTest {

    private static final Function<String, List<Finding>> ALLE_MIT_AT = text -> {
        List<Finding> funde = new ArrayList<>();
        int i = text.indexOf('@');
        while (i >= 0) {
            int start = text.lastIndexOf(' ', i) + 1;
            int ende = text.indexOf(' ', i);
            ende = ende < 0 ? text.length() : ende;
            funde.add(Finding.manual(FindingType.EMAIL, text.substring(start, ende), start, ende));
            i = text.indexOf('@', ende);
        }
        return funde;
    };

    @Test
    void ohneResttexteGibtEsNichtsZuSperren() {
        // Erweitert durch datei-import-stufe1 T-7: die eine Fassung von pruefen (mit nurGanz und angewaehlten Werten)
        assertEquals(new Restsuche.Ergebnis(0, 0),
                Restsuche.pruefen(List.of(), Set.of(), ALLE_MIT_AT, Set.of(), Set.of()));
    }

    @Test
    void jederFundSperrt_esSeiDennDerWertIstAbgewaehlt() {
        List<String> rest = List.of("x a@example.org y", "kein Fund", "b@example.org c@example.org");

        assertEquals(3, Restsuche.pruefen(rest, Set.of(), ALLE_MIT_AT, Set.of(), Set.of()).sperrend());
        assertEquals(new Restsuche.Ergebnis(2, 1),
                Restsuche.pruefen(rest, Set.of(), ALLE_MIT_AT, Set.of("a@example.org"), Set.of()));
        assertEquals(new Restsuche.Ergebnis(0, 3), Restsuche.pruefen(rest, Set.of(), ALLE_MIT_AT,
                Set.of("a@example.org", "b@example.org", "c@example.org"), Set.of()));
    }

    @Test
    void angewaehlteWerteWerdenWoertlichGesucht_ganzesWortUndMindestlaenge_s3() {
        List<String> rest = List.of("Name Mustermann", "xMustermannx", "ab", "Mustermann");

        assertEquals(2, sperrend(rest, "Mustermann"));
        assertEquals(0, sperrend(rest, "ab"), "zu kurz");
        assertEquals(1, sperrend(List.of("ein abc da"), "abc"));
        assertEquals(0, sperrend(List.of("ein abcd da"), "abc"));
    }

    private static int sperrend(String rest, String wert) {
        return sperrend(List.of(rest), wert);
    }

    private static int sperrend(List<String> rest, String wert) {
        return Restsuche.pruefen(rest, Set.of(), text -> List.of(), Set.of(), Set.of(wert)).sperrend();
    }

    @Test
    void einWertOhneBuchstabeOderZifferOderUnterDerMindestlaengeDerGesuchtenFormWirdNieGesucht_g37() {
        // Erweitert durch datei-import-stufe1 T-7: "---" warf frueher eine Ausnahme, "-a-" und "-ab" sperrten jedes
        // gleichlautende Wort im Rest
        List<String> rest = List.of("a", "ab", "- a -", "---", "x - y", "a--", "ab-");
        for (String wert : List.of("---", "- -", "- - -", "-a-", "a--", "-ab", "eN-", "--", "...", "+++", " - ")) {
            assertEquals(0, sperrend(rest, wert), "Wert [" + wert.length() + "]");
        }
        assertEquals(1, sperrend(List.of("xx abc yy"), "-abc-"), "die gesuchte Form hat drei Zeichen");
        assertEquals(1, sperrend(List.of("x 123 y"), "123"));
    }

    @Test
    void derNachnameImLesezeichenFindetDenVollenNamen_r1() {
        assertEquals(1, sperrend("Mustermann", "Anna Mustermann"));
        assertEquals(1, sperrend("Anna", "Anna Mustermann"));
    }

    @Test
    void unterstrichStattLeerzeichenWirdGefunden_r3() {
        assertEquals(1, sperrend("Anna_Mustermann", "Anna Mustermann"));
        assertEquals(1, sperrend("Kunde_Anna_Mustermann_neu", "Anna Mustermann"));
    }

    @Test
    void dieSchreibweiseDerGrossUndKleinbuchstabenSpieltKeineRolle_r4() {
        assertEquals(1, sperrend("anna mustermann", "Anna Mustermann"));
        assertEquals(1, sperrend("ANNA MUSTERMANN", "Anna Mustermann"));
    }

    @Test
    void einKommentarMitDemNachnamenWirdGefunden_r12() {
        assertEquals(1, sperrend("Bitte bei Mustermann nachfragen", "Anna Mustermann"));
    }

    @Test
    void mehrfachesUndGeschuetztesLeerzeichenIstEinTrenner_r13_r14() {
        assertEquals(1, sperrend("Anna  Mustermann", "Anna Mustermann"));
        assertEquals(1, sperrend("Anna" + (char) 0x00A0 + "Mustermann", "Anna Mustermann"));
        assertEquals(1, sperrend("Anna Mustermann", "Anna" + (char) 0x00A0 + (char) 0x00A0 + "Mustermann"));
        assertEquals(1, sperrend("Anna\tMustermann", "Anna Mustermann"));
    }

    @Test
    void vornameUndNachnameAufZweiAttributeVerteiltWerdenGefunden_r8() {
        assertEquals(1, sperrend(List.of("fett", "Anna", "kursiv"), "Anna Mustermann"));
        assertEquals(1, sperrend(List.of("fett", "Mustermann"), "Anna Mustermann"));
        assertEquals(0, sperrend(List.of("fett", "Anne", "kursiv"), "Anna Mustermann"));
    }

    @Test
    void einWertMitRandleerraumWirdOhneDenRandGesucht_r9() {
        assertEquals(1, sperrend("x Mustermann y", " Mustermann "));
        assertEquals(1, sperrend("x Mustermann y", "Mustermann "));
        assertEquals(1, sperrend("Mustermann", " Mustermann"));
        assertEquals(0, sperrend("xMustermanny", " Mustermann "), "Wortteil bleibt die benannte Grenze");
    }

    @Test
    void einWertMitSonderzeichenAmRandBrauchtDortKeineWortgrenze() {
        assertEquals(1, sperrend("pfad=C:\\Daten\\x", "C:\\Daten\\"));
        assertEquals(1, sperrend("zur Adresse a@b.example", "a@b.example"));
    }

    @Test
    void einWertGleichEinemElementnamenSperrtDasSpeichern_m3() {
        assertEquals(1, sperrend("body", "body"), "sichere Richtung: ein Name wie body sperrt");
    }

    @Test
    void einWertDerAngewaehltUndAbgewaehltIstGiltAlsAngewaehlt_unddoppeltGezaehltWirdNichts_s5() {
        List<String> rest = List.of("x a@example.org y");

        assertEquals(new Restsuche.Ergebnis(1, 0), Restsuche.pruefen(rest, Set.of(), ALLE_MIT_AT,
                Set.of("a@example.org"), Set.of("a@example.org")), "ein Fund des Scanners und woertlich: einmal");
        assertEquals(new Restsuche.Ergebnis(0, 1), Restsuche.pruefen(rest, Set.of(), ALLE_MIT_AT,
                Set.of("a@example.org"), Set.of()));
    }

    @Test
    void jederTextWirdEinmalAlsGanzesDurchsucht() {
        List<String> gesehen = new ArrayList<>();
        Function<String, List<Finding>> beobachter = text -> {
            gesehen.add(text);
            return List.of();
        };

        Restsuche.pruefen(List.of("eins\nzwei", "drei"), Set.of(), beobachter, Set.of(), Set.of());

        assertEquals(List.of("eins\nzwei", "drei"), gesehen);
    }

    @Test
    void einFehlerDesScannersGehtDurchUndWirdVonDerFassadeAbgebildet() {
        assertThrows(IllegalStateException.class, () -> Restsuche.pruefen(List.of("x"), Set.of(), t -> {
            throw new IllegalStateException();
        }, Set.of(), Set.of()));
    }
}
