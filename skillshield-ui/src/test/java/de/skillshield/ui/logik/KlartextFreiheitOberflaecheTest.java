package de.skillshield.ui.logik;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.SynthetischeKvNummern;
import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.ui.ProfilDialoge;
import de.skillshield.ui.logik.Attrappen.TestDialoge;
import de.skillshield.ui.logik.Attrappen.TestZwischenablage;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Kein Klartext in Meldungen (AK-19, AK-49, AK-50, AK-51): Ein scripted Durchlauf aller Zustaende mit eindeutigen
 * Markern in Eingabe, Fundwerten, manuell markiertem Namen und KI-Antwort, auch mit erzwungenen Fehlern. In
 * Statusleiste, Rueckfragen, Fehlertexten, Sperrgruenden, Listenzeilen, {@code toString()} der Zustandsobjekte und
 * Ausnahmetexten darf kein Marker vorkommen; die Standardstroeme bleiben leer. Platzhalter sind erlaubt.
 */
class KlartextFreiheitOberflaecheTest {

    private static final String MAIL = "quarzmarker@example.org";
    private static final String NAME = "Quarzfalke";
    private static final String IP = "192.0.2.10";
    private static final String KVNR = SynthetischeKvNummern.KVNR_GUELTIG;
    private static final String ANTWORT_MARKER = "Antwortmarker";
    private static final String FEHLER_MARKER = "Fehlermarker";
    private static final List<String> MARKER = List.of("quarzmarker", NAME, IP, KVNR, ANTWORT_MARKER, FEHLER_MARKER);

    private static final String EINGABE = "Kontakt: " + MAIL + ", Name " + NAME + ", Server " + IP + ", KVNR " + KVNR
            + ". " + NAME + " ruft an.";
    private static final String ANTWORT =
            ANTWORT_MARKER + " [[EMAIL_1]] [[TEXT_1]] [[EMAIL_9]] [[Name_1]] [[FreiGewaehlt_7]] "
                    + "[[Frei_Gewaehlt_7]] [[EMAIL_ "
                    + ANTWORT_MARKER;

    private final TestDialoge dialoge = new TestDialoge();
    private final TestZwischenablage zwischenablage = new TestZwischenablage();
    private final StringBuilder gesehen = new StringBuilder();

    /** Sammelt alles, was die Oberflaeche ausser dem Eingabe- und Ergebnistext selbst anzeigen oder ausgeben kann. */
    private void sammeln(Sitzung s) {
        Statusleiste status = s.statusleiste();
        gesehen.append(status.meldung()).append('|').append(status.zuordnung()).append('|').append(status).append('\n');
        Bedienzustand bedienzustand = s.bedienzustand();
        gesehen.append(bedienzustand).append(bedienzustand.sperrgrund().values()).append('\n');
        gesehen.append(s).append('\n');
        s.dateihinweis().ifPresent(h -> gesehen.append(h).append('\n'));
        for (FundZeile zeile : s.zeilen()) {
            gesehen.append(zeile).append(zeile.platzhalter()).append('\n');
        }
        s.rueckuebersetzung().ifPresent(r -> gesehen.append(r).append(r.listenzeilen()).append('\n'));
        gesehen.append(dialoge.fehler).append('\n');
        dialoge.fragen.forEach(f -> gesehen.append(f).append(f.text()).append('\n'));
        dialoge.erneutFragen.forEach(f -> gesehen.append(f).append(f.text()).append('\n'));
    }

    private void ausnahmeSammeln(Runnable aufruf) {
        try {
            aufruf.run();
        } catch (RuntimeException e) {
            gesehen.append(e.getClass().getName()).append(e.getMessage()).append(e)
                    .append(Fehlerbehandlung.meldung(e)).append('\n');
        }
    }

    private static String ausgabeVon(Runnable aktion) {
        PrintStream out = System.out;
        PrintStream err = System.err;
        ByteArrayOutputStream puffer = new ByteArrayOutputStream();
        PrintStream umleitung = new PrintStream(puffer, true, StandardCharsets.UTF_8);
        System.setOut(umleitung);
        System.setErr(umleitung);
        try {
            aktion.run();
        } finally {
            System.setOut(out);
            System.setErr(err);
        }
        return puffer.toString(StandardCharsets.UTF_8);
    }

    private void keinMarkerSichtbar(String konsole) {
        String alles = gesehen.toString();
        assertFalse(alles.isBlank(), "es wurde etwas gesammelt");
        for (String marker : MARKER) {
            assertFalse(alles.contains(marker), "Marker in Meldungen oder toString: " + marker);
            assertFalse(konsole.contains(marker), "Marker auf der Konsole: " + marker);
        }
        assertEquals("", konsole, "die Standardstroeme bleiben leer");
    }

    /** Der Durchlauf aller Zustaende mit dem Standard-Scanner. */
    private void durchlauf(Sitzung s) {
        sammeln(s);
        s.kiAntwortGeaendert(false);
        s.zurueckuebersetzen(ANTWORT);
        s.ergebnisKopieren();
        sammeln(s);
        s.kiAntwortGeaendert(true);
        s.scanAnfordern("   ");
        sammeln(s);
        s.scanAnfordern("x".repeat(Sitzung.MAX_ZEICHEN + 1));
        sammeln(s);

        ScanAuftrag auftrag = s.scanAnfordern(EINGABE).orElseThrow();
        sammeln(s);
        gesehen.append(auftrag).append('\n');
        ausnahmeSammeln(() -> s.scanAbgeschlossen(auftrag, auftrag.ausfuehren()));
        sammeln(s);

        // Auswahl, Hinzufuegen (auch ueberschneidend, leer, ungueltig), Kopieren.
        s.anwaehlen(0, false);
        sammeln(s);
        s.alleAnwaehlen();
        int start = EINGABE.indexOf(NAME);
        s.markierungHinzufuegen(start, start + NAME.length());
        sammeln(s);
        s.markierungHinzufuegen(EINGABE.indexOf("quarz"), EINGABE.indexOf("quarz") + 5);
        sammeln(s);
        s.markierungHinzufuegen(3, 3);
        sammeln(s);
        ausnahmeSammeln(() -> s.markierungHinzufuegen(-1, 5));
        ausnahmeSammeln(() -> s.markierungHinzufuegen(0, EINGABE.length() + 10));
        ausnahmeSammeln(() -> s.anwaehlen(999, true));
        for (int i = 0; i < s.zeilen().size(); i++) {
            s.anwaehlen(i, false);
        }
        sammeln(s);
        dialoge.antwort = false;
        s.fuerKiKopieren();
        sammeln(s);
        dialoge.antwort = true;
        s.fuerKiKopieren();
        sammeln(s);
        s.alleAnwaehlen();
        s.fuerKiKopieren();
        sammeln(s);

        // Rueckuebersetzung in allen Varianten.
        s.zurueckuebersetzen("");
        sammeln(s);
        s.zurueckuebersetzen("y".repeat(Sitzung.MAX_ZEICHEN + 1));
        sammeln(s);
        ausnahmeSammeln(() -> s.zurueckuebersetzen(ANTWORT));
        sammeln(s);
        s.zurueckuebersetzen(ANTWORT_MARKER + " ganz ohne Platzhalter");
        sammeln(s);
        ausnahmeSammeln(s::ergebnisKopieren);
        sammeln(s);

        // Eingabe geaendert, Kopieren bei gesperrter Zwischenablage, neuer Scan mit Rueckfrage und Abbruch.
        s.eingabeGeaendert();
        sammeln(s);
        zwischenablage.gesperrt = true;
        s.textKopieren(NAME);
        s.ergebnisKopieren();
        sammeln(s);
        zwischenablage.gesperrt = false;
        dialoge.antwort = false;
        s.scanAnfordern(EINGABE);
        sammeln(s);
        dialoge.antwort = true;
        ScanAuftrag zweiter = s.scanAnfordern(EINGABE + " Nachtrag " + FEHLER_MARKER).orElseThrow();
        s.scanFehlgeschlagen(zweiter, new IllegalStateException(FEHLER_MARKER));
        sammeln(s);

        // Zuruecksetzen mit nicht leerbarer Zwischenablage, danach Beenden mit Rueckfrage "erneut versuchen".
        zwischenablage.nurLeerenGesperrt = true;
        ausnahmeSammeln(s::zuruecksetzenAnfordern);
        sammeln(s);
        scannen(s, EINGABE);
        s.fuerKiKopieren();
        dialoge.erneutAntworten.add(true);
        dialoge.beiErneutFrage = () -> zwischenablage.nurLeerenGesperrt = false;
        ausnahmeSammeln(s::beendenAnfordern);
        sammeln(s);
    }

    private static void scannen(Sitzung s, String eingabe) {
        Attrappen.scannen(s, eingabe);
    }

    @Test
    void keinMarkerInMeldungenRueckfragenFehlertextenToStringUndKonsole() {
        Sitzung s = Sitzung.standard(zwischenablage, dialoge);
        // Hinweis zur Erwartung: ein Scan ist vor dem Durchlauf noetig, damit "Kopieren" etwas bewirkt.
        dialoge.antwort = true;

        String konsole = ausgabeVon(() -> {
            scannen(s, EINGABE);
            s.fuerKiKopieren();
            durchlauf(s);
        });

        assertTrue(zwischenablage.gesetzt.size() >= 1);
        keinMarkerSichtbar(konsole);
    }

    @Test
    void keinMarkerBeiTrotzdemBeendenMitNichtLeerbarerZwischenablage() {
        Sitzung s = Sitzung.standard(zwischenablage, dialoge);
        dialoge.antwort = true;

        String konsole = ausgabeVon(() -> {
            scannen(s, EINGABE);
            s.fuerKiKopieren();
            s.zurueckuebersetzen(ANTWORT);
            s.ergebnisKopieren();
            s.textKopieren(NAME);
            zwischenablage.nurLeerenGesperrt = true;
            ausnahmeSammeln(s::beendenAnfordern);
            sammeln(s);
            ausnahmeSammeln(s::beendenAnfordern);
            sammeln(s);
        });

        assertEquals(1, dialoge.erneutFragen.size(), "einmal gefragt, dann 'Trotzdem beenden'");
        assertTrue(s.zeilen().isEmpty());
        keinMarkerSichtbar(konsole);
    }

    @Test
    void einPlatzhalterMitFreiGewaehltemTypnamenBringtKeinenMarkerInDieListenzeilen() {
        Sitzung s = Sitzung.standard(zwischenablage, dialoge);

        ausgabeVon(() -> {
            scannen(s, EINGABE);
            s.fuerKiKopieren();
            s.zurueckuebersetzen(ANTWORT);
        });

        List<String> zeilen = s.rueckuebersetzung().orElseThrow().listenzeilen();
        assertFalse(zeilen.isEmpty());
        // Beide Token sind gueltig, im Mapping unbekannt und tragen einen frei gewaehlten Typnamen ohne Marker.
        for (String token : List.of("[[Name_1]]", "[[FreiGewaehlt_7]]")) {
            assertEquals(1, zeilen.stream().filter(z -> z.contains(token) && z.contains("unbekannt")).count(),
                    "genau eine Zeile 'unbekannt' zu " + token);
        }
        // Unterstrich im Typnamen: kein Token, nie gelistet.
        assertFalse(zeilen.stream().anyMatch(z -> z.contains("Frei_Gewaehlt")));
        for (String zeile : zeilen) {
            for (String marker : MARKER) {
                assertFalse(zeile.contains(marker), "Marker in Listenzeile: " + marker);
            }
        }
    }

    @Test
    void keinMarkerBeiGescheitertemScanMitAusnahmeMeldungMarker() {
        Function<String, List<Finding>> scanner = text -> {
            throw new IllegalStateException(FEHLER_MARKER + " " + text);
        };
        Sitzung s = new Sitzung(scanner, zwischenablage, dialoge);

        String konsole = ausgabeVon(() -> {
            ScanAuftrag auftrag = s.scanAnfordern(EINGABE).orElseThrow();
            try {
                s.scanAbgeschlossen(auftrag, auftrag.ausfuehren());
            } catch (IllegalStateException e) {
                s.scanFehlgeschlagen(auftrag, e);
            }
            sammeln(s);
        });

        assertEquals(List.of(Texte.FEHLER + " (java.lang.IllegalStateException)"), dialoge.fehler);
        keinMarkerSichtbar(konsole);
    }

    @Test
    void keinMarkerBeiUeberlappendenFundenDesScanners() {
        Sitzung s = new Sitzung(text -> List.of(Finding.manual(FindingType.TEXT, text.substring(0, 12), 0, 12),
                Finding.manual(FindingType.TEXT, text.substring(6, 20), 6, 20)), zwischenablage, dialoge);

        String konsole = ausgabeVon(() -> {
            ScanAuftrag auftrag = s.scanAnfordern(EINGABE).orElseThrow();
            s.scanAbgeschlossen(auftrag, auftrag.ausfuehren());
            sammeln(s);
        });

        assertEquals(List.of(Texte.FEHLER + " (de.skillshield.core.pseudonymize.InvalidFindingException)"),
                dialoge.fehler);
        keinMarkerSichtbar(konsole);
    }

    @Test
    void keinMarkerWennDieRueckuebersetzungMitMarkerAusnahmeScheitert() {
        Sitzung s = new Sitzung(TextScanner.standard()::scan, zwischenablage, dialoge, (antwort, zuordnung) -> {
            throw new IllegalStateException(FEHLER_MARKER + " " + antwort);
        });

        String konsole = ausgabeVon(() -> {
            scannen(s, EINGABE);
            s.fuerKiKopieren();
            s.zurueckuebersetzen(ANTWORT);
            sammeln(s);
        });

        assertEquals(List.of(Texte.RUECKUEBERSETZEN_FEHLGESCHLAGEN + " (java.lang.IllegalStateException)"),
                dialoge.fehler);
        keinMarkerSichtbar(konsole);
    }

    @Test
    void keinMarkerWennDieZwischenablageMitMarkerAusnahmeWirft() {
        Zwischenablage kaputt = new Zwischenablage() {
            @Override
            public boolean setzeText(String text) {
                throw new IllegalStateException(FEHLER_MARKER + " " + text);
            }

            @Override
            public java.util.Optional<String> leseText() {
                throw new IllegalStateException(FEHLER_MARKER);
            }

            @Override
            public boolean leeren() {
                throw new IllegalStateException(FEHLER_MARKER);
            }
        };
        Sitzung s = Sitzung.standard(kaputt, dialoge);

        String konsole = ausgabeVon(() -> {
            scannen(s, EINGABE);
            s.fuerKiKopieren();
            s.textKopieren(NAME);
            sammeln(s);
            dialoge.antwort = true;
            s.zuruecksetzenAnfordern();
            sammeln(s);
            s.beendenAnfordern();
            sammeln(s);
        });

        keinMarkerSichtbar(konsole);
    }

    // ---- profil-grundlage T-6 (AK-21, AK-50, AK-54): kein Profilinhalt in der Oberflaeche

    private static final String PROFIL_MARKE = de.skillshield.ui.ProfilTestdaten.MARKE;

    private static void profilSammeln(StringBuilder gesehen, Sitzung s) {
        Profilanzeige a = s.profilanzeige();
        gesehen.append(a.text()).append('|').append(a.kurzinfo()).append('|').append(a).append('\n');
        gesehen.append(s).append(s.statusleiste()).append(s.bedienzustand()).append('\n');
        gesehen.append(s.bedienzustand().sperrgrund().values()).append('\n');
    }

    @Test
    void keinProfilinhaltInAnzeigeFehlerlisteToStringUndKonsoleBeiFehlerhaftemProfil() {
        ProfilDialoge d = new ProfilDialoge();
        Sitzung s = Sitzung.mitProfil(de.skillshield.ui.ProfilTestdaten.fehlerhaft(15), zwischenablage, d);
        StringBuilder gesehenProfil = new StringBuilder();

        String konsole = ausgabeVon(() -> {
            profilSammeln(gesehenProfil, s);
            s.scanAnfordern(EINGABE);
            profilSammeln(gesehenProfil, s);
            s.ohneProfilFortfahren();
            profilSammeln(gesehenProfil, s);
            d.fortfahren = true;
            s.ohneProfilFortfahren();
            profilSammeln(gesehenProfil, s);
            scannen(s, EINGABE);
            profilSammeln(gesehenProfil, s);
        });

        assertFalse(gesehenProfil.toString().isBlank());
        assertTrue(d.gesehen().contains("Zeile "), "Fehlerliste mit Zeilennummern");
        for (String alles : List.of(gesehenProfil.toString(), d.gesehen(), konsole)) {
            assertFalse(alles.contains(PROFIL_MARKE), "Profilmarke in Anzeige, Dialog oder Konsole");
        }
        assertEquals("", konsole, "die Standardstroeme bleiben leer");
    }

    @Test
    void keinProfilinhaltBeiGeladenemProfilAusserDemNamenInDerStatuszeile() {
        ProfilDialoge d = new ProfilDialoge();
        Sitzung s = Sitzung.mitProfil(de.skillshield.ui.ProfilTestdaten.profilB(), zwischenablage, d);
        StringBuilder gesehenProfil = new StringBuilder();

        String konsole = ausgabeVon(() -> {
            scannen(s, "Das Programm ArvisPro auf srv-001 und Konto svc_betrieb in " + EINGABE);
            profilSammeln(gesehenProfil, s);
            s.fuerKiKopieren();
            s.zurueckuebersetzen("[[PROGRAMM_1]] [[KONTO_9]]");
            profilSammeln(gesehenProfil, s);
        });

        String alles = gesehenProfil.toString() + s.rueckuebersetzung().orElseThrow().listenzeilen();
        for (String inhalt : List.of("ArvisPro", "svc_", "srv-", "ABR_", "GG-")) {
            assertFalse(alles.contains(inhalt), "Profilinhalt in Anzeige oder toString: " + inhalt);
        }
        assertEquals("", konsole, "die Standardstroeme bleiben leer");
    }

    @Test
    void dieFestenProfilTexteEnthaltenKeinenProfilinhalt() {
        StringBuilder alle = new StringBuilder();
        alle.append(Texte.PROFIL_KEIN).append(Texte.PROFIL_OHNE_FORTGEFAHREN).append(Texte.PROFIL_GESPERRT)
                .append(Texte.PROFILFEHLER).append(Texte.OHNE_PROFIL_FORTFAHREN).append(Texte.TITEL_PROFILFEHLER)
                .append(Texte.NAME_PROFILSTATUS).append(Texte.NAME_PROFILFEHLER);

        assertFalse(alle.toString().contains(PROFIL_MARKE));
        for (String marker : MARKER) {
            assertFalse(alle.toString().contains(marker));
        }
    }

    @Test
    void dieFestenTexteDerRueckfragenUndMeldungenEnthaltenKeineMarker() {
        StringBuilder alle = new StringBuilder();
        for (Rueckfrage frage : Rueckfrage.values()) {
            alle.append(frage.text());
        }
        alle.append(Texte.ZWISCHENABLAGE_NICHT_GELEERT).append(Texte.ERNEUT_VERSUCHEN).append(Texte.TROTZDEM_BEENDEN);

        for (String marker : MARKER) {
            assertFalse(alle.toString().contains(marker));
        }
    }

    // ---- tresor-grundlage T-6 (AK-30, AK-36): kein Passwort, kein Eintragsinhalt, kein Pfad

    @Test
    void keinTresorinhaltKeinPasswortInAnzeigeMeldungenToStringUndKonsole() {
        StringBuilder tresorGesehen = new StringBuilder();
        String konsole = ausgabeVon(() -> {
            de.skillshield.vault.Tresor tresor = de.skillshield.ui.TresorTestAufbau.entsperrtMitEintrag();
            Sitzung s = Sitzung.mitProfilUndTresor(de.skillshield.core.profil.ProfilZustand.keinProfil(), tresor,
                    zwischenablage, dialoge);
            Tresorbedienung b = s.tresorbedienung();
            sammeln(s);
            tresorGesehen.append(s).append(b).append(b.statustext()).append(b.handlungen()).append(b.startart());
            // Falsches Passwort, zu kurz, abweichende Wiederholung, Speichern scheitert: nur feste Texte
            tresorGesehen.append(b.entsperren(de.skillshield.ui.TresorTestAufbau.passwortB()));
            tresorGesehen.append(b.einrichten(de.skillshield.ui.TresorTestAufbau.passwortZuKurz(),
                    de.skillshield.ui.TresorTestAufbau.passwortZuKurz()));
            Tresorbedienung.Antwort falsch = b.passwortAendern(de.skillshield.ui.TresorTestAufbau.passwortC(),
                    de.skillshield.ui.TresorTestAufbau.passwortB(), de.skillshield.ui.TresorTestAufbau.passwortA());
            tresorGesehen.append(falsch).append(falsch.meldung());
            tresorGesehen.append(b.regelhinweis(de.skillshield.ui.TresorTestAufbau.passwortA(),
                    de.skillshield.ui.TresorTestAufbau.passwortB()));
            for (de.skillshield.vault.TresorErgebnis e : de.skillshield.vault.TresorErgebnis.values()) {
                tresorGesehen.append(b.antwortFuer(e, true).meldung()).append(b.antwortFuer(e, false));
            }
            Tresorbedienung ohneDatei = new Tresorbedienung(de.skillshield.ui.TresorTestAufbau.keinTresor());
            for (de.skillshield.vault.TresorErgebnis e : de.skillshield.vault.TresorErgebnis.values()) {
                tresorGesehen.append(ohneDatei.antwortFuer(e, true).meldung());
            }
            ausnahmeSammeln(() -> b.tresor().eintragLesen(de.skillshield.ui.TresorTestAufbau.EINTRAG));
            b.sperren();
            tresorGesehen.append(b.statustext());
            s.beendenAnfordern();
        });
        String alles = tresorGesehen + gesehen.toString();
        assertFalse(alles.isBlank());
        for (String geheim : List.of(de.skillshield.ui.TresorTestAufbau.marke(), "AppData", "LOCALAPPDATA")) {
            assertFalse(alles.contains(geheim), "Geheimnis oder Pfad in Meldungen oder toString: " + geheim);
            assertFalse(konsole.contains(geheim), "Geheimnis oder Pfad auf der Konsole: " + geheim);
        }
        // Passwoerter werden ohne String verglichen (nie ein String aus einem Testpasswort)
        List<char[]> passwoerter = List.of(de.skillshield.ui.TresorTestAufbau.passwortA(),
                de.skillshield.ui.TresorTestAufbau.passwortB(), de.skillshield.ui.TresorTestAufbau.passwortC(),
                de.skillshield.ui.TresorTestAufbau.passwortUmlaute());
        for (int i = 0; i < passwoerter.size(); i++) {
            assertFalse(de.skillshield.ui.TresorTestAufbau.enthaelt(alles, passwoerter.get(i)), "Passwort " + i);
            assertFalse(de.skillshield.ui.TresorTestAufbau.enthaelt(konsole, passwoerter.get(i)), "Konsole " + i);
        }
        assertEquals("", konsole, "die Standardstroeme bleiben leer");
    }

    // ---- eigene-begriffe T-4 (AK-8 ui, AK-48 ui): kein Begriff, keine Marke, keine Art in Meldungen und toString

    @Test
    void keineMarkeKeinBegriffInMeldungenSperrgruendenFehlerdialogenToStringUndKonsole_eigeneBegriffe() {
        String begriffMarke = de.skillshield.core.profil.EigeneBegriffeTestdaten.MARKE;
        byte[] inhalt = de.skillshield.core.profil.EigeneBegriffe.leer().mitBegriff(begriffMarke, "PROGRAMM",
                "Programm").inhalt();
        StringBuilder alles = new StringBuilder();
        String konsole = ausgabeVon(() -> {
            de.skillshield.vault.TresorTestdaten.SpeicherAblage ablage = BegriffeTestAufbau.ablageMit(inhalt);
            for (de.skillshield.vault.Tresor tresor : List.of(BegriffeTestAufbau.entsperrt(ablage),
                    de.skillshield.ui.TresorTestAufbau.gesperrt(), de.skillshield.ui.TresorTestAufbau.keinTresor(),
                    de.skillshield.ui.TresorTestAufbau.nichtLesbar(),
                    de.skillshield.ui.TresorTestAufbau.ohneTresorFortgefahren())) {
                Sitzung s = BegriffeTestAufbau.sitzung(tresor, dialoge);
                String text = "Der Dienst " + begriffMarke + " startet nicht";
                scannen(s, text);
                int[] stelle = BegriffeTestAufbau.stelle(text, begriffMarke);
                s.begriffMerken(stelle[0], stelle[1]);
                s.begriffeVerwalten();
                sammeln(s);
                alles.append(s.begriffeanzeige()).append(s.begriffsbedienung()).append(s.statusleiste())
                        .append(s.bedienzustand().sperrgrund().values());
                for (Funktion f : Funktion.values()) {
                    alles.append(s.bedienzustand().sperrgrund().get(f));
                }
            }
            for (de.skillshield.core.profil.EigeneBegriffe.Ablehnung a
                    : de.skillshield.core.profil.EigeneBegriffe.Ablehnung.values()) {
                alles.append(Texte.begriffAblehnung(a));
            }
            alles.append(Begriffsart.zurWahl(de.skillshield.core.profil.ProfilZustand.keinProfil()));
            // Speicherfehler, Merken und Entfernen mit einem Dialog, der antwortet
            BegriffeTestAufbau.BegriffeDialoge d2 = new BegriffeTestAufbau.BegriffeDialoge();
            de.skillshield.vault.TresorTestdaten.SpeicherAblage ablage2 = BegriffeTestAufbau.ablageMit(null);
            Sitzung s2 = BegriffeTestAufbau.sitzung(BegriffeTestAufbau.entsperrt(ablage2), d2);
            String text2 = "Das Vorhaben " + begriffMarke + " startet";
            scannen(s2, text2);
            int[] stelle2 = BegriffeTestAufbau.stelle(text2, begriffMarke);
            ablage2.schreibfehlerSetzen(true);
            s2.begriffMerken(stelle2[0], stelle2[1]);
            alles.append(s2.statusleiste());
            ablage2.schreibfehlerSetzen(false);
            s2.begriffMerken(stelle2[0], stelle2[1]);
            alles.append(s2.statusleiste());
            d2.entfernenBestaetigt = true;
            d2.beiVerwalten = liste -> alles.append(liste).append(liste.entfernen(0)).append(liste.leertext());
            s2.begriffeVerwalten();
            alles.append(s2.statusleiste()).append(d2.fehler).append(s2).append(s2.begriffsbedienung());
        });
        String gesehenGesamt = alles + gesehen.toString();
        assertFalse(gesehenGesamt.isBlank());
        for (String geheim : List.of(begriffMarke, "ArvisPro", "SRV-APP07")) {
            assertFalse(gesehenGesamt.contains(geheim), "Begriff oder Marke in Meldungen oder toString: " + geheim);
            assertFalse(konsole.contains(geheim), "Begriff oder Marke auf der Konsole: " + geheim);
        }
        assertEquals("", konsole, "die Standardstroeme bleiben leer");
    }

    @Test
    void dieFestenTexteDerEigenenBegriffeEnthaltenKeinenBegriffUndKeineArt() {
        List<String> texte = List.of(Texte.BEGRIFFE_NICHT_ANGEWENDET, Texte.BEGRIFFE_KEIN_TRESOR_STATUS,
                Texte.BEGRIFFE_GRUND_GESPERRT, Texte.BEGRIFFE_GRUND_OHNE_TRESOR, Texte.BEGRIFFE_GRUND_TRESORDATEI,
                Texte.BEGRIFFE_GRUND_NICHT_LESBAR, Texte.SCAN_OHNE_BEGRIFFE, Texte.BEGRIFFE_SPERRE_KEIN_TRESOR,
                Texte.BEGRIFFE_SPERRE_GESPERRT, Texte.BEGRIFFE_SPERRE_OHNE_TRESOR, Texte.BEGRIFFE_SPERRE_TRESORDATEI,
                Texte.BEGRIFFE_SPERRE_NICHT_LESBAR, Texte.BEGRIFFE_SPERRE_HANDLUNG, Texte.BEGRIFF_ABGELEHNT,
                Texte.NICHTS_GEMERKT, Texte.NICHTS_ENTFERNT, Texte.BEGRIFF_NICHT_AUFGENOMMEN, Texte.BEGRIFF_GEMERKT,
                Texte.BEGRIFF_ENTFERNT, Texte.BEGRIFF_SCHON_ENTFERNT, Texte.KEINE_EIGENEN_BEGRIFFE,
                Texte.begriffeAngewendet(3));
        for (String text : texte) {
            assertFalse(text.contains(de.skillshield.core.profil.EigeneBegriffeTestdaten.MARKE), text);
            assertFalse(text.contains("Programm") || text.contains("PROGRAMM") || text.contains("ArvisPro"), text);
            assertFalse(text.contains("\\") || text.contains(":/"), "kein Pfad: " + text);
        }
    }

    @Test
    void dieFestenTresortexteEnthaltenKeinGeheimnis() {
        List<String> texte = List.of(Texte.TRESOR_KEIN, Texte.TRESOR_GESPERRT, Texte.TRESOR_ENTSPERRT,
                Texte.TRESOR_NICHT_LESBAR_STATUS, Texte.TRESOR_OHNE_FORTGEFAHREN, Texte.PASSWORT_ZU_KURZ,
                Texte.PASSWORT_ZU_LANG, Texte.PASSWORT_LEER, Texte.WIEDERHOLUNG_ABWEICHEND, Texte.PASSWORT_FALSCH,
                Texte.TRESOR_NICHT_LESBAR, Texte.TRESOR_VERAENDERT, Texte.TRESOR_NICHT_MEHR_VORHANDEN,
                Texte.TRESOR_NICHT_GESPEICHERT, Texte.TRESOR_NICHT_EINGERICHTET_MELDUNG, Texte.TRESOR_ZWECK,
                Texte.NAME_TRESOR_ZWECK, Texte.KENNZEICHEN_FEHLER,
                Texte.PASSWORT_NICHT_GEAENDERT, Texte.TRESOR_ZURUECKSETZEN_FRAGE);
        for (String text : texte) {
            assertFalse(text.contains(de.skillshield.ui.TresorTestAufbau.marke()), text);
            assertFalse(text.contains("\\") || text.contains(":/"), "kein Pfad: " + text);
        }
    }

    /** AK-22: Dateihinweise je Format und neue Statustexte enthalten keinen Klartext und keinen Pfad. */
    @Test
    void dieFestenDateihinweiseUndDieNeuenStatustexteEnthaltenKeinenKlartext() {
        List<String> texte = new java.util.ArrayList<>(List.of(Texte.BEGRIFFE_KEIN_TRESOR_STATUS, Texte.PROFIL_KEIN,
                Texte.TRESOR_KEIN));
        for (de.skillshield.io.Dateiformat format : de.skillshield.io.Dateiformat.values()) {
            texte.add(Texte.dateihinweis(format));
        }
        for (String text : texte) {
            assertFalse(text.isBlank());
            for (String marker : MARKER) {
                assertFalse(text.contains(marker), text);
            }
            assertFalse(text.contains("\\") || text.contains(":/"), "kein Pfad: " + text);
        }
    }
}
