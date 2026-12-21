package de.skillshield.ui.logik;

import static de.skillshield.ui.logik.BegriffeTestAufbau.KONTO;
import static de.skillshield.ui.logik.BegriffeTestAufbau.PROGRAMM;
import static de.skillshield.ui.logik.BegriffeTestAufbau.SERVER;
import static de.skillshield.ui.logik.BegriffeTestAufbau.ablageMit;
import static de.skillshield.ui.logik.BegriffeTestAufbau.entsperrt;
import static de.skillshield.ui.logik.BegriffeTestAufbau.gleicheFunde;
import static de.skillshield.ui.logik.BegriffeTestAufbau.sitzung;
import static de.skillshield.ui.logik.BegriffeTestAufbau.stelle;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.SynthetischeGeheimnisse;
import de.skillshield.core.model.Finding;
import de.skillshield.core.profil.EigeneBegriffe;
import de.skillshield.core.profil.EigeneBegriffeTestdaten;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.ui.ProfilTestdaten;
import de.skillshield.ui.TresorTestAufbau;
import de.skillshield.ui.logik.BegriffeTestAufbau.BegriffeDialoge;
import de.skillshield.vault.Tresor;
import de.skillshield.vault.TresorErgebnis;
import de.skillshield.vault.TresorZustand;
import de.skillshield.vault.TresorTestdaten.SpeicherAblage;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Umgestellt durch einsatzreife T-2: ungenutzter Import {@code Attrappen.TestZwischenablage} entfernt (AK-8 a).
 *
 * <p>Abnahme am Referenz-Ticket (eigene-begriffe T-6, Plan 7.4; AK-25, AK-29, AK-32 (Endstand), AK-55): Die Sitzung des
 * Produktwegs ({@code mitProfilUndTresor}) mit In-Speicher-Tresor scannt, pseudonymisiert und uebersetzt zurueck.
 * Geprueft werden (1) der gesperrte Tresor (Funde gleich dem Stand ohne Begriffe, Hinweis in Statuszeile und
 * Meldung), (2) Merken von {@code ArvisPro}, {@code SRV-APP07} und {@code svc_abr_export} und der zweite Scan mit
 * genau vier neuen Funden, auch nach einer neuen Sitzung auf derselben Ablage mit Entsperren, (3) ein zweites Ticket,
 * (4) die Woerter, die Klartext bleiben, und (5) die Admin-Profile A und B. Fundlisten werden als Beschreibung aus
 * Typ, Bereich, Konfidenz und Quelle verglichen (nie ein Fundwert); Texte mit Begriffen laufen als
 * {@code assertTrue(...equals..., "Fall")}. Die Platzhalternummern sind global (ein Zaehler ueber alle Typen in der
 * Reihenfolge der Stellen) und hier gemessen, nicht angenommen. Alle Namen sind erfunden.
 */
class BegriffeReferenzTicketTest {

    /**
     * Die zehn Funde ohne eigene Begriffe (Siegel in {@code ProfilStandSiegelTest}, Messung V-1 in T-1). Umgestellt
     * durch telefonnummern-erkennung T-4 (Regel 2, Plan 6.4: Ticket-Stand, laeuft ueber die Sitzung, kein Filter
     * moeglich): alt neun Funde; neu zehn, dazu {@code TELEFON[114,127)0.9:telefon-kontext} (die Rufnummer nach
     * {@code Tel.}); die neun anderen sind unveraendert. Die Platzhalter nach dem Fund verschieben sich um eins.
     * Umgestellt durch personennamen-erkennung T-4 (Regel 3, Plan 6.4): alt zehn Funde; neu elf, dazu
     * {@code NAME[62,75)0.85:name-rolle} (der Name hinter {@code Melder:}); die zehn anderen sind unveraendert, die
     * Platzhalter hinter dem Namen verschieben sich um eins.
     */
    private static final List<String> HEUTE = List.of("NAME[62,75)0.85:name-rolle", "EMAIL[77,106)0.95:email",
            "TELEFON[114,127)0.9:telefon-kontext", "PFAD[291,334)0.95:pfad-unc",
            "IP[419,429)0.85:ipv4", "PFAD[443,475)0.95:pfad-laufwerk", "PFAD[480,504)0.9:pfad-unix",
            "HOST[553,576)0.95:jdbc-host", "DBDIENST[582,589)0.95:jdbc-dienst",
            "PASSWORT[673,684)0.95:passwort-kontext", "URL[691,744)0.95:url");

    /** Die vier neuen Funde (Messung V-2 in T-1), ohne Admin-Profil. */
    private static final List<String> NEU = List.of("PROGRAMM[261,269)0.95:eigener-begriff",
            "KONTO[389,403)0.95:eigener-begriff", "HOST[408,417)0.95:eigener-begriff",
            "KONTO[657,671)0.95:eigener-begriff");

    /**
     * Die zugehoerigen Platzhalter (global gezaehlt, Messung V-2 und hier in der Sitzung bestaetigt). Umgestellt durch
     * telefonnummern-erkennung T-4: alt {@code PROGRAMM_2}, {@code KONTO_4}, {@code HOST_5}; der Fund der Rufnummer
     * ({@code TELEFON_2}) liegt vor ihnen und schiebt jede Nummer um eins. Umgestellt durch personennamen-erkennung
     * T-4: alt {@code PROGRAMM_3}, {@code KONTO_5}, {@code HOST_6}; der Fund des Namens ({@code NAME_1}) liegt vor
     * ihnen und schiebt jede Nummer um eins.
     */
    private static final List<String> NEU_PLATZHALTER = List.of("[[PROGRAMM_4]]", "[[KONTO_6]]", "[[HOST_7]]",
            "[[KONTO_6]]");

    /** Die zehn Funde des Admin-Profils B (AK-55 Punkt 5; Umstellung wie in {@code ProfilGesamtnachweisTest}). */
    private static final List<String> PROFIL_FUNDE_B = List.of("ROLLE[170,192)0.8:profil-muster",
            "GRUPPE[204,223)0.95:profil-praefix", "PROGRAMM[261,269)0.95:profil-wort",
            "KONTO[389,403)0.95:profil-praefix", "HOST[408,417)0.8:profil-praefix",
            "HOST[509,520)0.8:profil-praefix", "SCHEMA[598,607)0.8:profil-wort",
            "TABELLE[617,631)0.8:profil-muster", "KONTO[657,671)0.95:profil-praefix",
            "GRUPPE[761,784)0.95:profil-praefix");

    private static final String OE = Character.toString(0xF6);
    private static final String AE = Character.toString(0xE4);

    /** Zweites erfundenes Ticket (AK-55 Punkt 3). */
    private static final String TICKET2 = "ArvisPro startet nach dem Update nicht, der Dienst auf SRV-APP07 l" + AE
            + "uft nicht";

    /** Die Woerter, die im Klartext stehen bleiben (AK-55 Punkt 4). */
    private static final List<String> KLARTEXT = List.of("Ticket #48213", "Version 4.2", "CHG0012345", "Export",
            "Abrechnungsexport", "Dienst neu gestartet", "Berechtigungsfehler", "Benutzer", "Rolle", "AD-Gruppe",
            "Schema", "Tabelle", "Verbindung", "Doku", "L" + OE + "sung", "Update",
            "Tempor" + AE + "res Passwort f" + Character.toString(0xFC) + "r");

    private final BegriffeDialoge dialoge = new BegriffeDialoge();

    private static String ticket() {
        return SynthetischeGeheimnisse.korpusText("referenz-ticket.txt");
    }

    private static String beschreibe(Finding f) {
        return f.type().name() + "[" + f.start() + "," + f.end() + ")" + f.confidence() + ":" + f.source();
    }

    private static List<String> beschreibe(Sitzung s) {
        List<String> liste = new ArrayList<>();
        s.zeilen().forEach(z -> liste.add(beschreibe(z.fund())));
        return liste;
    }

    private static List<String> eigene(List<String> beschrieben) {
        return beschrieben.stream().filter(b -> b.endsWith(":" + EigeneBegriffe.QUELLE)).toList();
    }

    private static void scannen(Sitzung s, String text) {
        Attrappen.scannen(s, text);
    }

    private void merken(Sitzung s, String text, String wort, int art) {
        int[] st = stelle(text, wort);
        dialoge.artIndex = art;
        s.begriffMerken(st[0], st[1]);
    }

    /** Merkt die drei Woerter des Referenz-Tickets im Text des Tickets. */
    private void dreiMerken(Sitzung s, String ticket) {
        merken(s, ticket, "ArvisPro", PROGRAMM);
        merken(s, ticket, "SRV-APP07", SERVER);
        merken(s, ticket, "svc_abr_export", KONTO);
    }

    /** Pseudonymisieren (alle Funde angewaehlt), kopieren und die Antwort zurueckuebersetzen; liefert den KI-Text. */
    private static String roundtrip(Sitzung s, String text, String id) {
        s.fuerKiKopieren();
        String fuerKi = s.textFuerKi();
        s.zurueckuebersetzen(fuerKi);
        Rueckuebersetzung r = s.rueckuebersetzung().orElseThrow();
        assertTrue(r.offen().isEmpty(), id + ": offene Platzhalter");
        assertTrue(text.equals(r.text()), id + ": Rueckuebersetzung nicht zeichengleich");
        assertFalse(fuerKi.equals(text), id + ": Text mit Funden blieb unveraendert");
        return fuerKi;
    }

    private static List<String> platzhalterDerEigenenFunde(Sitzung s) {
        return s.zeilen().stream().filter(z -> EigeneBegriffe.QUELLE.equals(z.fund().source()))
                .map(FundZeile::platzhalter).toList();
    }

    // ------------------------------------------------------------------ (1) ohne entsperrten Tresor

    @Test
    void ak55_1_ohneEntsperrtenTresor_fundeWieHeute_hinweisInStatuszeileUndMeldung_dreiWoerterBleibenKlartext() {
        String ticket = ticket();
        List<Finding> alt = TextScanner.standard().scan(ticket);
        assertEquals(HEUTE, alt.stream().map(BegriffeReferenzTicketTest::beschreibe).toList(), "Stand von heute");
        for (Tresor tresor : List.of(TresorTestAufbau.gesperrt(), TresorTestAufbau.keinTresor(),
                TresorTestAufbau.ohneTresorFortgefahren())) {
            Sitzung s = sitzung(tresor, dialoge);

            scannen(s, ticket);

            assertEquals(HEUTE, beschreibe(s), "AK-33: Fundliste gleich der von heute");
            assertTrue(gleicheFunde(alt, BegriffeTestAufbau.funde(s)), "AK-33: feldgleich");
            assertTrue(s.begriffeanzeige().startsWith("Eigene Begriffe werden nicht angewendet: ")
                    || s.begriffeanzeige().equals(Texte.BEGRIFFE_KEIN_TRESOR_STATUS), "Statuszeile");
            if (tresor.zustand() == TresorZustand.KEIN_TRESOR) {
                // A-1: ohne Tresordatei kein Anhang; mit Datei bleibt er
                assertFalse(s.statusleiste().meldung().contains(Texte.SCAN_OHNE_BEGRIFFE), "kein Anhang ohne Datei");
            } else {
                assertTrue(s.statusleiste().meldung().endsWith(Texte.SCAN_OHNE_BEGRIFFE), "Meldung nach dem Scan");
                assertTrue(s.statusleiste().meldung().contains("Scan ohne eigene Begriffe"), "Wortlaut der Meldung");
            }
            String fuerKi = roundtrip(s, ticket, "ohne Tresor");
            assertTrue(fuerKi.contains("SRV-APP07 (") && fuerKi.contains("Dienst l" + AE + "uft unter svc_abr_export"),
                    "SRV-APP07 und svc_abr_export bleiben Klartext");
            assertTrue(fuerKi.contains("Version 4.2 von ArvisPro kann"), "ArvisPro im Satz bleibt Klartext");
        }
    }

    // ------------------------------------------------------------------ (2) merken und wiedererkennen

    @Test
    void ak55_2_ak29_merkenDerDreiWoerter_ersterScanNurManuelleFundeDazu_zweiterScanGenauVierNeue_roundtrip() {
        String ticket = ticket();
        Sitzung s = sitzung(entsperrt(ablageMit(null)), dialoge);
        scannen(s, ticket);
        assertEquals("Eigene Begriffe: 0", s.begriffeanzeige());
        assertEquals(HEUTE, beschreibe(s));

        dreiMerken(s, ticket);

        List<String> nachMerken = beschreibe(s);
        assertTrue(nachMerken.containsAll(HEUTE), "alle elf Funde bleiben unveraendert");
        assertEquals(0, eigene(nachMerken).size(), "kein eigener Fund im aktuellen Scan (D-9)");
        long manuell = nachMerken.stream().filter(b -> b.startsWith("TEXT[")).count();
        assertEquals(nachMerken.size() - HEUTE.size(), manuell, "nur manuelle TEXT-Funde kommen hinzu (P-3)");
        // gemessen: vier manuelle Funde an genau den Stellen der spaeteren eigenen Funde (ArvisPro im Pfad bleibt PFAD)
        assertEquals(4, manuell, "vier manuelle Funde");
        assertEquals(List.of("TEXT[261,269)1.0:manuell", "TEXT[389,403)1.0:manuell", "TEXT[408,417)1.0:manuell",
                "TEXT[657,671)1.0:manuell"), nachMerken.stream().filter(b -> b.startsWith("TEXT[")).toList());
        assertEquals("Eigene Begriffe: 3", s.begriffeanzeige());

        scannen(s, ticket);

        List<String> zweiter = beschreibe(s);
        // Umgestellt durch personennamen-erkennung T-4: alt 14 Funde (zehn plus vier); neu 15 (elf plus vier)
        assertEquals(15, zweiter.size(), "elf von heute und genau vier neue (T-4: alt 13, personennamen T-4: alt 14)");
        assertTrue(zweiter.containsAll(HEUTE), "alle elf Funde von heute feldgleich");
        assertEquals(NEU, eigene(zweiter), "genau die vier neuen Funde (Typ, Bereich, Konfidenz, Quelle)");
        assertEquals(NEU_PLATZHALTER, platzhalterDerEigenenFunde(s), "Platzhalter (global gezaehlt)");
        assertTrue(zweiter.contains("PFAD[443,475)0.95:pfad-laufwerk"), "D:\\Apps\\...\\export.log bleibt PFAD");
        String fuerKi = roundtrip(s, ticket, "zweiter Scan");
        assertFalse(fuerKi.contains("svc_abr_export") && fuerKi.contains("von ArvisPro kann"),
                "die gemerkten Woerter sind ersetzt");
    }

    @Test
    void ak25_ak55_2_neueSitzungAufDerselbenAblage_ohneEntsperrenKeinFund_mitEntsperrenGenauDieVierNeuen() {
        String ticket = ticket();
        SpeicherAblage ablage = ablageMit(null);
        Sitzung erste = sitzung(entsperrt(ablage), dialoge);
        scannen(erste, ticket);
        dreiMerken(erste, ticket);

        // Neustart: neue Sitzung, neuer Tresor auf derselben Ablage, noch gesperrt
        Tresor tresor = TresorTestAufbau.oeffnen(ablage);
        Sitzung neu = sitzung(tresor, dialoge);
        scannen(neu, ticket);
        assertEquals(HEUTE, beschreibe(neu), "ohne Entsperren wie heute (AK-3)");
        assertTrue(neu.statusleiste().meldung().endsWith(Texte.SCAN_OHNE_BEGRIFFE));

        assertEquals(TresorErgebnis.OK, tresor.entsperren(TresorTestAufbau.passwortA()));
        neu.tresorGeaendert();
        assertEquals("Eigene Begriffe: 3", neu.begriffeanzeige());
        assertEquals(HEUTE, beschreibe(neu), "die aktuelle Fundliste bleibt beim Entsperren unveraendert (D-9)");
        scannen(neu, ticket);

        List<String> funde = beschreibe(neu);
        assertEquals(15, funde.size()); // T-4: alt 13; personennamen-erkennung T-4: alt 14
        assertTrue(funde.containsAll(HEUTE), "alle elf von heute unveraendert");
        assertEquals(NEU, eigene(funde), "genau die vier neuen Funde nach Neustart und Entsperren");
        assertEquals(NEU_PLATZHALTER, platzhalterDerEigenenFunde(neu), "gleiche Platzhalter wie vor dem Neustart");
        roundtrip(neu, ticket, "nach Neustart");
    }

    // ------------------------------------------------------------------ (3) zweites Ticket

    @Test
    void ak55_3_zweitesTicket_ohneWeitereMarkierung_programmUndHost_satzbauByteGleich_roundtrip() {
        Sitzung s = sitzung(entsperrt(ablageMit(EigeneBegriffeTestdaten.e1())), dialoge);

        scannen(s, TICKET2);

        assertEquals(List.of("PROGRAMM[0,8)0.95:eigener-begriff", "HOST[55,64)0.95:eigener-begriff"),
                beschreibe(s));
        String fuerKi = roundtrip(s, TICKET2, "zweites Ticket");
        String soll = "[[PROGRAMM_1]] startet nach dem Update nicht, der Dienst auf [[HOST_2]] l" + AE + "uft nicht";
        assertTrue(soll.equals(fuerKi), "Satzbau und Fachbegriffe stehen byte-gleich, Platzhalter gemessen");
    }

    // ------------------------------------------------------------------ (4) Woerter, die Klartext bleiben

    @Test
    void ak55_4_dieWoerterAusDerListeStehenUnveraendert_mitDreiBegriffenUndMitFuenfhundert_roundtrip() {
        String ticket = ticket();
        List<byte[]> inhalte = List.of(EigeneBegriffeTestdaten.inhalt(List.of(
                new EigeneBegriffeTestdaten.Eintrag("ArvisPro", EigeneBegriffeTestdaten.PROGRAMM),
                new EigeneBegriffeTestdaten.Eintrag("SRV-APP07", EigeneBegriffeTestdaten.HOST),
                new EigeneBegriffeTestdaten.Eintrag("svc_abr_export", EigeneBegriffeTestdaten.KONTO))),
                EigeneBegriffeTestdaten.inhalt500());
        for (int i = 0; i < inhalte.size(); i++) {
            String id = "Inhalt " + i;
            Sitzung s = sitzung(entsperrt(ablageMit(inhalte.get(i))), dialoge);
            scannen(s, ticket);
            assertEquals(15, s.zeilen().size(), id + ": vier neue Funde (alt 13; personennamen T-4: alt 14)");
            String fuerKi = roundtrip(s, ticket, id);
            for (String wort : KLARTEXT) {
                assertTrue(ticket.contains(wort), id + ": das Wort steht im Ticket (Wortlaut " + wort.length() + ")");
                assertTrue(fuerKi.contains(wort), id + ": bleibt unveraendert (Wortlaut " + wort.length() + ")");
            }
        }
    }

    // ------------------------------------------------------------------ AK-32 Endstand: Obermenge

    @Test
    void ak32_endstand_mitDemFuenfhunderterSatz_alleFundeVonHeuteUnveraendert_plusGenauDieVierNeuen() {
        String ticket = ticket();
        Sitzung s = sitzung(entsperrt(ablageMit(EigeneBegriffeTestdaten.inhalt500())), dialoge);
        assertEquals("Eigene Begriffe: 500", s.begriffeanzeige());

        scannen(s, ticket);

        List<String> funde = beschreibe(s);
        assertTrue(funde.containsAll(HEUTE), "Obermenge des Stands von heute");
        assertEquals(NEU, eigene(funde), "genau die vier Funde der drei Ticket-Woerter, kein Fund eines anderen");
        assertEquals(15, funde.size()); // T-4: alt 13; personennamen-erkennung T-4: alt 14
    }

    // ------------------------------------------------------------------ (5) Admin-Profile

    @Test
    void ak55_5_mitProfilB_alleProfilFundeUnveraendert_keinEigenerFund_roundtrip() {
        String ticket = ticket();
        Sitzung s = sitzung(ProfilTestdaten.profilB(), entsperrt(ablageMit(null)), dialoge);
        scannen(s, ticket);
        dreiMerken(s, ticket);

        scannen(s, ticket);

        List<String> funde = beschreibe(s);
        assertTrue(funde.containsAll(PROFIL_FUNDE_B), "alle zehn Profil-Funde unveraendert");
        assertTrue(funde.containsAll(HEUTE.stream().filter(h -> !h.startsWith("HOST[553")).toList()),
                "die Funde von heute bleiben");
        assertEquals(0, eigene(funde).size(), "alle drei Woerter sind Profil-B-Funde (Vorrang, V-2)");
        assertEquals(21, funde.size(), "Gesamtzahl wie gemessen (V-2; T-4: alt 19; personennamen T-4: alt 20)");
        roundtrip(s, ticket, "Profil B");
    }

    @Test
    void ak36_ak55_5_mitProfilA_derFundDesProfilsHatVorrang_dreiEigeneFunde_platzhalterBleibtProgramm() {
        String ticket = ticket();
        ProfilZustand a = ProfilTestdaten.profilA();
        Sitzung s = sitzung(a, entsperrt(ablageMit(null)), dialoge);
        scannen(s, ticket);
        dreiMerken(s, ticket);

        scannen(s, ticket);

        List<String> funde = beschreibe(s);
        assertTrue(funde.contains("PROGRAMM[261,269)0.95:profil-wort"), "ArvisPro: Fund des Admin-Profils");
        assertEquals(3, eigene(funde).size(), "drei eigene Funde (V-2)");
        assertFalse(funde.contains("PROGRAMM[261,269)0.95:eigener-begriff"), "kein zweiter Fund");
        assertEquals(15, funde.size()); // T-4: alt 13; personennamen-erkennung T-4: alt 14
        String fuerKi = roundtrip(s, ticket, "Profil A");
        assertTrue(fuerKi.contains("[[PROGRAMM_4]]"),
                "Platzhalter des Profil-Fundes (T-4: alt PROGRAMM_2; personennamen T-4: alt PROGRAMM_3)");
    }
}
