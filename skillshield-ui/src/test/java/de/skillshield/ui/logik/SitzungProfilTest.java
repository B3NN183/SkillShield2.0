package de.skillshield.ui.logik;

import static de.skillshield.ui.ProfilTestdaten.MARKE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.core.recognizer.ProfilScanner;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.ui.ProfilTestdaten;
import de.skillshield.ui.logik.Attrappen.TestZwischenablage;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Profilzustand in der Sitzung (profil-grundlage T-6; AK-1, AK-5 bis AK-9, AK-18, AK-48 bis AK-51): vier Anzeigen,
 * Sperre auch ueber {@code scanAnfordern}, Fortfahren, Fundlisten gleich {@code TextScanner.standard()}, Profil-Funde
 * abwaehlbar, kein Profilinhalt in Anzeige und {@code toString()}.
 */
class SitzungProfilTest {

    private static final String SERVER_TEXT = "Mail mustermann@example.org, Server 192.0.2.10 meldet Fehler.";
    private static final String PROGRAMM_TEXT = "Das Programm ArvisPro stuerzt auf Server 192.0.2.10 ab.";

    /** Dialoge, die die Fehlerliste merken und mit der vorgegebenen Antwort antworten; Rueckfragen: "Ja". */
    private static final class ProfilDialoge implements Dialoge {
        final List<String> listen = new ArrayList<>();
        final List<Rueckfrage> fragen = new ArrayList<>();
        boolean fortfahren;

        @Override
        public boolean bestaetigt(Rueckfrage frage) {
            fragen.add(frage);
            return true;
        }

        @Override
        public boolean erneutVersuchen(Rueckfrage frage) {
            fragen.add(frage);
            return true;
        }

        @Override
        public boolean ohneProfilFortfahren(String fehlerliste) {
            listen.add(fehlerliste);
            return fortfahren;
        }

        @Override
        public void fehler(String text) {
            // nicht erwartet
        }
    }

    private final ProfilDialoge dialoge = new ProfilDialoge();
    private final TestZwischenablage zwischenablage = new TestZwischenablage();

    private Sitzung sitzung(ProfilZustand profil) {
        return Sitzung.mitProfil(profil, zwischenablage, dialoge);
    }

    private static List<Finding> scan(Sitzung s, String text) {
        Attrappen.scannen(s, text);
        return s.zeilen().stream().map(FundZeile::fund).toList();
    }

    // ---------------------------------------------------------------- kein Profil (AK-1)

    @Test
    void keinProfilZeigtKeinProfilGeladenUndScanntWieBisher() {
        Sitzung s = sitzung(ProfilZustand.keinProfil());

        assertEquals(new Profilanzeige("Kein Profil geladen", ""), s.profilanzeige());
        assertFalse(s.profilFehlerhaft());
        assertTrue(s.bedienzustand().istAktiv(Funktion.SCANNEN));
        for (String text : List.of(SERVER_TEXT, PROGRAMM_TEXT, Attrappen.ALLE_STUFEN)) {
            assertTrue(TextScanner.standard().scan(text).equals(scan(s, text)), "kein Profil: Fundliste");
        }
    }

    @Test
    void standardIstGleichMitProfilKeinProfil() {
        Sitzung standard = Sitzung.standard(zwischenablage, dialoge);

        assertEquals(sitzung(ProfilZustand.keinProfil()).profilanzeige(), standard.profilanzeige());
        assertTrue(scan(standard, Attrappen.ALLE_STUFEN).equals(TextScanner.standard().scan(Attrappen.ALLE_STUFEN)),
                "standard: Fundliste");
    }

    @Test
    void keinProfilBeschriftetNurMitDenEingebautenNamen() {
        Sitzung s = sitzung(ProfilZustand.keinProfil());
        for (Finding f : scan(s, Attrappen.ALLE_STUFEN)) {
            assertEquals(Beschriftungen.typ(f), s.typBeschriftung(f));
        }
    }

    // ---------------------------------------------------------------- geladen (AK-5, AK-6, AK-49)

    @Test
    void geladenesProfilAZeigtNameZahlUndZwoelfZeichenDerPruefsumme() {
        ProfilZustand a = ProfilTestdaten.profilA();
        String summe = ProfilTestdaten.sha256(ProfilTestdaten.bytesA());

        Profilanzeige anzeige = sitzung(a).profilanzeige();

        assertEquals(ProfilZustand.Art.GELADEN, a.art());
        assertEquals(summe, a.pruefsumme());
        assertEquals("Profil „Beispiel-KV“: 1 Eintrag, Prüfsumme " + summe.substring(0, 12), anzeige.text());
        assertEquals("Prüfsumme (SHA-256) der Profildatei: " + summe, anzeige.kurzinfo());
        assertFalse(anzeige.text().contains(summe));
        assertTrue(anzeige.kurzinfo().endsWith(summe));
        assertEquals(64, summe.length());
    }

    @Test
    void geladenesProfilBZeigtDieZahlDerEintraege() {
        ProfilZustand b = ProfilTestdaten.profilB();

        Profilanzeige anzeige = sitzung(b).profilanzeige();

        assertTrue(b.eintraege() > 1, "Profil B hat mehrere Eintraege");
        assertTrue(anzeige.text().contains(": " + b.eintraege() + " Einträge, Prüfsumme "), "Zahl der Eintraege");
    }

    @Test
    void geladenesProfilFindetDasProgrammUndBeschriftetEsMitDemAnzeigenamen() {
        Sitzung s = sitzung(ProfilTestdaten.profilA());

        List<Finding> funde = scan(s, PROGRAMM_TEXT);

        Finding programm = funde.stream().filter(f -> f.type().name().equals("PROGRAMM")).findFirst().orElseThrow();
        assertEquals("ArvisPro", programm.originalValue());
        assertEquals("Programm", s.typBeschriftung(programm));
        assertTrue(new ProfilScanner(TextScanner.standard(), ProfilTestdaten.profilA().erkenner())
                .scan(PROGRAMM_TEXT).equals(funde), "Fundliste gleich ProfilScanner");
    }

    @Test
    void eingebauteTypenBehaltenMitProfilIhreBeschriftung() {
        Sitzung s = sitzung(ProfilTestdaten.profilA());
        for (Finding f : scan(s, Attrappen.ALLE_STUFEN)) {
            assertEquals(Beschriftungen.typ(f), s.typBeschriftung(f));
        }
    }

    @Test
    void textOhneProfilWortHatMitProfilDieselbeFundlisteWieOhne() {
        Sitzung s = sitzung(ProfilTestdaten.profilA());

        assertTrue(TextScanner.standard().scan(SERVER_TEXT).equals(scan(s, SERVER_TEXT)), "ohne Profilwort");
    }

    @Test
    void profilFundIstAbwaehlbarUndDerTextBleibtDannUnveraendert() {
        Sitzung s = sitzung(ProfilTestdaten.profilA());
        scan(s, PROGRAMM_TEXT);
        int zeile = -1;
        for (int i = 0; i < s.zeilen().size(); i++) {
            if (s.zeilen().get(i).fund().type().name().equals("PROGRAMM")) {
                zeile = i;
            }
        }
        assertTrue(zeile >= 0, "PROGRAMM-Fund vorhanden");
        assertTrue(s.zeilen().get(zeile).angewaehlt());
        assertFalse(s.textFuerKi().contains("ArvisPro"));

        s.anwaehlen(zeile, false);

        assertFalse(s.zeilen().get(zeile).angewaehlt());
        assertNull(s.zeilen().get(zeile).platzhalter());
        assertTrue(s.textFuerKi().contains("ArvisPro"));
    }

    // ---------------------------------------------------------------- fehlerhaft (AK-7, AK-9, AK-18)

    @Test
    void fehlerhaftesProfilZeigtDieZahlDerFehlerUndSperrtDenScan() {
        ProfilZustand fehlerhaft = ProfilTestdaten.fehlerhaft(2);
        Sitzung s = sitzung(fehlerhaft);

        assertEquals(new Profilanzeige("Profil fehlerhaft, Scan gesperrt (" + fehlerhaft.fehler().size()
                + " Fehler)", ""), s.profilanzeige());
        assertTrue(s.profilFehlerhaft());
        Bedienzustand b = s.bedienzustand();
        assertFalse(b.istAktiv(Funktion.SCANNEN));
        assertEquals(Texte.PROFIL_GESPERRT, b.sperrgrund().get(Funktion.SCANNEN));
        assertTrue(b.istAktiv(Funktion.EINGABE_BEARBEITEN));
        assertTrue(b.istAktiv(Funktion.ZURUECKSETZEN));
        assertTrue(b.istAktiv(Funktion.BEENDEN));
    }

    @Test
    void einFehlerWirdInDerEinzahlGeschrieben() {
        assertEquals("Profil fehlerhaft, Scan gesperrt (1 Fehler)",
                sitzung(ProfilTestdaten.fehlerhaft(1)).profilanzeige().text());
    }

    @Test
    void zehnFehlerPlusWeitereWerdenAlsNichtAufgefuehrtGemeldet() {
        ProfilZustand viele = ProfilTestdaten.fehlerhaft(15);

        assertEquals(10, viele.fehler().size());
        assertTrue(viele.weitereFehler());
        assertEquals("Profil fehlerhaft, Scan gesperrt (10 Fehler, weitere nicht aufgeführt)",
                sitzung(viele).profilanzeige().text());
    }

    @Test
    void scanAnfordernLehntBeiFehlerhaftemProfilAbOhneDenTextZuVeraendern() {
        Sitzung s = sitzung(ProfilTestdaten.fehlerhaft(1));
        List<Integer> beobachtet = new ArrayList<>();
        s.beobachten(() -> beobachtet.add(1));

        assertTrue(s.scanAnfordern(PROGRAMM_TEXT).isEmpty());
        assertTrue(s.scanAnfordern(" ").isEmpty());

        assertEquals(ScanZustand.KEIN_SCAN, s.scanZustand());
        assertEquals(Texte.PROFIL_GESPERRT, s.statusleiste().meldung());
        assertEquals(List.of(), s.zeilen());
        assertEquals(List.of(), dialoge.fragen);
        assertEquals(2, beobachtet.size());
    }

    @Test
    void keinScanOhneDieHandlungAuchNachMehrerenVersuchen() {
        Sitzung s = sitzung(ProfilTestdaten.fehlerhaft(3));
        for (int i = 0; i < 5; i++) {
            assertTrue(s.scanAnfordern(SERVER_TEXT).isEmpty());
        }
        assertEquals(ScanZustand.KEIN_SCAN, s.scanZustand());
        assertTrue(s.profilFehlerhaft());
    }

    // ---------------------------------------------------------------- Ohne Profil fortfahren (AK-8, AK-9)

    @Test
    void abbrechenLaesstDieSperreBestehenUndZeigtDieFehlerliste() {
        ProfilZustand fehlerhaft = ProfilTestdaten.fehlerhaft(2);
        Sitzung s = sitzung(fehlerhaft);
        dialoge.fortfahren = false;

        s.ohneProfilFortfahren();

        assertTrue(s.profilFehlerhaft());
        assertFalse(s.bedienzustand().istAktiv(Funktion.SCANNEN));
        assertEquals(1, dialoge.listen.size());
        assertEquals(Texte.profilFehlerliste(fehlerhaft.fehler(), false), dialoge.listen.get(0));
    }

    @Test
    void fehlerlisteNenntZeilennummerUndFesteFehlerartOhneInhalt() {
        ProfilZustand fehlerhaft = ProfilTestdaten.fehlerhaft(2);
        Sitzung s = sitzung(fehlerhaft);

        s.ohneProfilFortfahren();

        String liste = dialoge.listen.get(0);
        for (var f : fehlerhaft.fehler()) {
            assertTrue(liste.contains("Zeile " + f.zeile() + ": " + f.art().text()), "Zeile " + f.zeile());
        }
        assertTrue(liste.contains("Namen aus dem Profil werden dann nicht geschützt"));
        assertFalse(liste.contains(MARKE), "Marke in der Fehlerliste");
        assertFalse(liste.contains("weitere Fehler nicht aufgeführt"));
    }

    @Test
    void fehlerlisteMitMehrAlsZehnFehlernNenntDenHinweis() {
        ProfilZustand viele = ProfilTestdaten.fehlerhaft(12);
        Sitzung s = sitzung(viele);

        s.ohneProfilFortfahren();

        String liste = dialoge.listen.get(0);
        assertTrue(liste.contains("weitere Fehler nicht aufgeführt"));
        assertEquals(10, liste.lines().filter(z -> z.startsWith("Zeile ")).count());
        assertFalse(liste.contains(MARKE), "Marke in der Fehlerliste");
    }

    @Test
    void dateiFehlerStehenOhneZeilennummer() {
        ProfilZustand zuGross = de.skillshield.core.profil.ProfilLeser.lesen(
                new byte[de.skillshield.core.profil.ProfilLeser.MAX_BYTES + 1], "ab".repeat(32));
        assertEquals(ProfilZustand.Art.FEHLERHAFT, zuGross.art());

        String liste = Texte.profilFehlerliste(zuGross.fehler(), zuGross.weitereFehler());

        assertTrue(liste.contains("Datei: Datei zu groß"), "Dateifehler ohne Zeilennummer");
        assertFalse(liste.contains("Zeile 0"));
    }

    @Test
    void fortfahrenGibtDenScanFreiMitDenFundenVonTextScannerStandard() {
        Sitzung s = sitzung(ProfilTestdaten.fehlerhaft(2));
        dialoge.fortfahren = true;

        s.ohneProfilFortfahren();

        assertFalse(s.profilFehlerhaft());
        assertEquals(new Profilanzeige("Ohne Profil fortgefahren", ""), s.profilanzeige());
        assertTrue(s.bedienzustand().istAktiv(Funktion.SCANNEN));
        for (String text : List.of(SERVER_TEXT, PROGRAMM_TEXT, Attrappen.ALLE_STUFEN)) {
            assertTrue(TextScanner.standard().scan(text).equals(scan(s, text)), "fortgefahren: Fundliste");
        }
    }

    @Test
    void nachFortfahrenGibtEsKeineProfilFunde() {
        Sitzung s = sitzung(ProfilTestdaten.fehlerhaft(1));
        dialoge.fortfahren = true;
        s.ohneProfilFortfahren();

        List<Finding> funde = scan(s, PROGRAMM_TEXT);

        assertTrue(funde.stream().noneMatch(f -> f.type().name().equals("PROGRAMM")));
        assertTrue(funde.stream().noneMatch(f -> f.originalValue().equals("ArvisPro")));
    }

    @Test
    void fortfahrenIstEinmaligUndFragtNichtNoch() {
        Sitzung s = sitzung(ProfilTestdaten.fehlerhaft(1));
        dialoge.fortfahren = true;

        s.ohneProfilFortfahren();
        s.ohneProfilFortfahren();

        assertEquals(1, dialoge.listen.size());
    }

    @Test
    void fortfahrenOhneProfilfehlerTutNichts() {
        for (ProfilZustand z : List.of(ProfilZustand.keinProfil(), ProfilTestdaten.profilA())) {
            ProfilDialoge d = new ProfilDialoge();
            d.fortfahren = true;
            Sitzung s = Sitzung.mitProfil(z, zwischenablage, d);
            Profilanzeige vorher = s.profilanzeige();

            s.ohneProfilFortfahren();

            assertEquals(List.of(), d.listen);
            assertEquals(vorher, s.profilanzeige());
        }
    }

    @Test
    void zuruecksetzenHebtDieEntscheidungNichtAuf() {
        Sitzung s = sitzung(ProfilTestdaten.fehlerhaft(1));
        dialoge.fortfahren = true;
        s.ohneProfilFortfahren();
        scan(s, SERVER_TEXT);

        assertTrue(s.zuruecksetzenAnfordern());

        assertEquals("Ohne Profil fortgefahren", s.profilanzeige().text());
        assertFalse(s.profilFehlerhaft());
    }

    @Test
    void fortfahrenMeldetAnDieBeobachterUndSetztDieMeldungZurueck() {
        Sitzung s = sitzung(ProfilTestdaten.fehlerhaft(1));
        dialoge.fortfahren = true;
        s.scanAnfordern(SERVER_TEXT);
        assertEquals(Texte.PROFIL_GESPERRT, s.statusleiste().meldung());
        List<Integer> beobachtet = new ArrayList<>();
        s.beobachten(() -> beobachtet.add(1));

        s.ohneProfilFortfahren();

        assertEquals(1, beobachtet.size());
        assertEquals(Texte.BEREIT, s.statusleiste().meldung());
    }

    // ---------------------------------------------------------------- kein Inhalt (AK-50, AK-54)

    @Test
    void keineMarkeInAnzeigeUndToString() {
        for (ProfilZustand z : List.of(ProfilTestdaten.fehlerhaft(3), ProfilTestdaten.fehlerhaft(12),
                ProfilTestdaten.profilA(), ProfilTestdaten.profilB(), ProfilZustand.keinProfil())) {
            Sitzung s = sitzung(z);
            Profilanzeige a = s.profilanzeige();
            assertFalse(a.text().contains(MARKE), "Marke in der Anzeige");
            assertFalse(a.kurzinfo().contains(MARKE), "Marke in der Kurzinfo");
            assertFalse(s.toString().contains(MARKE), "Marke im toString der Sitzung");
            assertFalse(s.toString().contains("Beispiel-KV"), "Profilname im toString der Sitzung");
            assertFalse(s.toString().contains("ArvisPro"), "Profilwort im toString der Sitzung");
            assertEquals("Profilanzeige", a.toString());
        }
    }

    @Test
    void profilanzeigeToStringNenntNieDenText() {
        Profilanzeige a = new Profilanzeige("Profil „X“: 1 Eintrag", MARKE);

        assertEquals("Profilanzeige", a.toString());
    }

    @Test
    void mitProfilVerlangtAlleArgumente() {
        assertThrows(NullPointerException.class, () -> Sitzung.mitProfil(null, zwischenablage, dialoge));
        assertThrows(NullPointerException.class,
                () -> Sitzung.mitProfil(ProfilZustand.keinProfil(), null, dialoge));
        assertThrows(NullPointerException.class,
                () -> Sitzung.mitProfil(ProfilZustand.keinProfil(), zwischenablage, null));
    }

    @Test
    void dasProfilAnzeigenameWirdOhneInterpretationDurchgereicht() {
        Finding fremd = Finding.manual(de.skillshield.core.model.FindingType.TEXT, "x", 0, 1);
        Finding programm = scan(sitzung(ProfilTestdaten.profilA()), PROGRAMM_TEXT).stream()
                .filter(f -> f.type().name().equals("PROGRAMM")).findFirst().orElseThrow();

        assertEquals("<html><b>x</b>", Beschriftungen.typ(programm, java.util.Map.of("PROGRAMM", "<html><b>x</b>")));
        assertEquals("Manuell", Beschriftungen.typ(fremd, java.util.Map.of("TEXT", "Geaendert")));
        assertEquals("PROGRAMM", Beschriftungen.typ(programm, java.util.Map.of()));
        assertNotEquals("PROGRAMM", Beschriftungen.typ(programm, java.util.Map.of("PROGRAMM", "Programm")));
    }
}
