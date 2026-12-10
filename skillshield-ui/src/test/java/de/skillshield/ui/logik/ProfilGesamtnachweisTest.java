package de.skillshield.ui.logik;

import static de.skillshield.ui.ProfilTestdaten.MARKE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.SynthetischeGeheimnisse;
import de.skillshield.core.model.Finding;
import de.skillshield.core.profil.Fehlerart;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.core.recognizer.ProfilScanner;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.io.ProfilDatei;
import de.skillshield.ui.ProfilDialoge;
import de.skillshield.ui.ProfilTestdaten;
import de.skillshield.ui.logik.Attrappen.TestZwischenablage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Gesamtnachweis von Ende zu Ende (profil-grundlage T-7; AK-1 bis AK-4, AK-6, AK-8, AK-21, AK-47, AK-53, AK-58,
 * AK-61): Eine Datei {@code skillshield-profil.txt} entsteht nur in {@code @TempDir}, wird von {@link ProfilDatei}
 * gelesen, geht als Zustand in die {@link Sitzung}, die das Referenz-Ticket scannt, pseudonymisiert und zurueck
 * uebersetzt. Profil A und B stammen aus den Testressourcen des Kerns; alle Namen und Werte sind erfunden. Meldungen
 * nennen nur Fall-IDs, Positionen und Zahlen, nie Texte.
 */
class ProfilGesamtnachweisTest {

    /**
     * Die Funde ohne Profil im Referenz-Ticket (Siegel der sieben Bestandsfunde in {@code ProfilStandSiegelTest}).
     * Umgestellt durch server-hosts-erkennung T-5: alt: sieben Funde (ohne HOST[553,576) und DBDIENST[582,589)); neu:
     * neun Funde, dazu HOST und DBDIENST der Verbindungszeile (Quellen jdbc-host und jdbc-dienst, AK-51); die sieben
     * Bestandsfunde sind unveraendert.
     */
    // Umgestellt durch telefonnummern-erkennung T-4 (Regel 2, Plan 6.4: Ticket-Stand, laeuft ueber die Sitzung, kein
    // Filter moeglich): alt neun Funde; neu zehn, dazu TELEFON[114,127)0.9:telefon-kontext (die Rufnummer nach Tel.).
    // Umgestellt durch personennamen-erkennung T-4 (Regel 3, Plan 6.4: Ticket-Stand ueber die Sitzung, kein Filter
    // moeglich): alt zehn Funde; neu elf, dazu NAME[62,75)0.85:name-rolle (der Name hinter Melder:).
    private static final List<String> HEUTE = List.of("NAME[62,75)0.85:name-rolle", "EMAIL[77,106)0.95:email",
            "TELEFON[114,127)0.9:telefon-kontext", "PFAD[291,334)0.95:pfad-unc",
            "IP[419,429)0.85:ipv4", "PFAD[443,475)0.95:pfad-laufwerk", "PFAD[480,504)0.9:pfad-unix",
            "HOST[553,576)0.95:jdbc-host", "DBDIENST[582,589)0.95:jdbc-dienst",
            "PASSWORT[673,684)0.95:passwort-kontext", "URL[691,744)0.95:url");

    /**
     * Die zehn Profil-Funde mit Profil B (AK-58 Punkt 3). Umgestellt durch server-hosts-erkennung T-5: alt: elf,
     * darunter HOST[553,564); neu: zehn, dieser Fund entfaellt (liegt ganz im Fund jdbc-host, AK-32).
     */
    private static final List<String> PROFIL_FUNDE_B = List.of("ROLLE[170,192)0.8:profil-muster",
            "GRUPPE[204,223)0.95:profil-praefix", "PROGRAMM[261,269)0.95:profil-wort",
            "KONTO[389,403)0.95:profil-praefix", "HOST[408,417)0.8:profil-praefix",
            "HOST[509,520)0.8:profil-praefix", "SCHEMA[598,607)0.8:profil-wort",
            "TABELLE[617,631)0.8:profil-muster", "KONTO[657,671)0.95:profil-praefix",
            "GRUPPE[761,784)0.95:profil-praefix");

    @TempDir
    Path ordner;

    private final ProfilDialoge dialoge = new ProfilDialoge();
    private final TestZwischenablage zwischenablage = new TestZwischenablage();

    private static String ticket() {
        return SynthetischeGeheimnisse.korpusText("referenz-ticket.txt");
    }

    private static String beschreibe(Finding f) {
        return f.type().name() + "[" + f.start() + "," + f.end() + ")" + f.confidence() + ":" + f.source();
    }

    private static List<String> beschreibe(List<Finding> funde) {
        List<String> liste = new ArrayList<>();
        funde.forEach(f -> liste.add(beschreibe(f)));
        return liste;
    }

    private static List<String> profilFunde(List<String> beschrieben) {
        return beschrieben.stream().filter(b -> b.contains(":profil-")).toList();
    }

    private ProfilZustand laden(byte[] bytes) throws IOException {
        Files.write(ordner.resolve(ProfilDatei.DATEINAME), bytes);
        return ProfilDatei.laden(ordner);
    }

    private Sitzung sitzung(ProfilZustand profil) {
        return Sitzung.mitProfil(profil, zwischenablage, dialoge);
    }

    private static List<String> scan(Sitzung s, String text) {
        Attrappen.scannen(s, text);
        return beschreibe(s.zeilen().stream().map(FundZeile::fund).toList());
    }

    /** Pseudonymisieren (alle Funde angewaehlt), kopieren und die Antwort zurueckuebersetzen. */
    private boolean roundtripGleich(Sitzung s, String text) {
        s.fuerKiKopieren();
        String fuerKi = s.textFuerKi();
        s.zurueckuebersetzen(fuerKi);
        return s.rueckuebersetzung().orElseThrow().offen().isEmpty()
                && text.equals(s.rueckuebersetzung().orElseThrow().text()) && !fuerKi.equals(text);
    }

    // ------------------------------------------------------------------ ohne Datei (AK-1)

    @Test
    void ohneDatei_keinProfil_fundlisteWieHeute_roundtrip() {
        ProfilZustand profil = ProfilDatei.laden(ordner);
        Sitzung s = sitzung(profil);

        assertEquals(ProfilZustand.Art.KEIN_PROFIL, profil.art());
        assertEquals(Texte.PROFIL_KEIN, s.profilanzeige().text());
        assertEquals(HEUTE, scan(s, ticket()), "Fundliste ohne Datei wie heute");
        assertTrue(roundtripGleich(s, ticket()), "Roundtrip ohne Profil");
        assertEquals(0, dialoge.fragen.size());
    }

    // ------------------------------------------------------------------ Profil A (AK-2, AK-3, AK-6, AK-58)

    @Test
    void profilA_ausDatei_geladenPruefsummeStimmt_einProfilFundRoundtrip() throws IOException {
        byte[] bytes = ProfilTestdaten.bytesA();
        ProfilZustand profil = laden(bytes);
        Sitzung s = sitzung(profil);

        assertEquals(ProfilZustand.Art.GELADEN, profil.art());
        assertEquals(1, profil.eintraege());
        assertTrue(ProfilTestdaten.sha256(bytes).equals(profil.pruefsumme()), "Pruefsumme gegen MessageDigest");
        Profilanzeige anzeige = s.profilanzeige();
        assertTrue(anzeige.text().endsWith(profil.pruefsumme().substring(0, Texte.PRUEFSUMME_KURZ)), "12 Zeichen");
        assertTrue(anzeige.kurzinfo().endsWith(profil.pruefsumme()), "64 Zeichen in der Kurzinfo");
        assertFalse(s.profilFehlerhaft());

        List<String> funde = scan(s, ticket());

        // Umgestellt durch server-hosts-erkennung T-5: alt: 8 Funde (sieben plus PROGRAMM); neu: 10 (neun ohne Profil
        // plus PROGRAMM).
        // Umgestellt durch telefonnummern-erkennung T-4: alt 10 Funde (neun plus PROGRAMM); neu 11 (zehn plus
        // PROGRAMM); der Fund der Rufnummer (TELEFON_2) schiebt den Platzhalter: alt PROGRAMM_2, neu PROGRAMM_3.
        // Umgestellt durch personennamen-erkennung T-4: alt 11 Funde (zehn plus PROGRAMM); neu 12 (elf plus
        // PROGRAMM); der Fund des Namens (NAME_1) schiebt den Platzhalter: alt PROGRAMM_3, neu PROGRAMM_4.
        assertEquals(12, funde.size(), "elf Funde ohne Profil plus einer");
        assertTrue(funde.containsAll(HEUTE), "alle elf Funde ohne Profil unveraendert");
        assertEquals(List.of("PROGRAMM[261,269)0.95:profil-wort"), profilFunde(funde));
        assertTrue(s.textFuerKi().contains("von [[PROGRAMM_4]] kann"), "Platzhalter im Ticket");
        assertFalse(s.textFuerKi().contains("ArvisPro"), "kein Klartext des Programmnamens");
        assertTrue(roundtripGleich(s, ticket()), "Roundtrip mit Profil A");
    }

    @Test
    void profilA_sitzungScanGleichProfilScannerOhneSitzung() throws IOException {
        ProfilZustand profil = laden(ProfilTestdaten.bytesA());
        List<String> direkt = beschreibe(new ProfilScanner(TextScanner.standard(), profil.erkenner())
                .scan(ticket()));

        assertEquals(direkt, scan(sitzung(profil), ticket()));
    }

    // ------------------------------------------------------------------ Profil B (AK-58 Punkt 3)

    @Test
    void profilB_ausDatei_elfProfilFundeSiebenFundeVonHeuteRoundtrip() throws IOException {
        byte[] bytes = ProfilTestdaten.bytesB();
        ProfilZustand profil = laden(bytes);
        Sitzung s = sitzung(profil);

        assertEquals(ProfilZustand.Art.GELADEN, profil.art());
        assertTrue(ProfilTestdaten.sha256(bytes).equals(profil.pruefsumme()), "Pruefsumme gegen MessageDigest");

        List<String> funde = scan(s, ticket());

        // Umgestellt durch server-hosts-erkennung T-5: alt: 18 Funde (sieben plus elf Profil-Funde); neu: 19 (neun
        // ohne Profil plus zehn Profil-Funde).
        // Umgestellt durch telefonnummern-erkennung T-4: alt 19 Funde; neu 20 (dazu die Rufnummer)
        // Umgestellt durch personennamen-erkennung T-4: alt 20 Funde; neu 21 (dazu der Name)
        assertEquals(21, funde.size(), "einundzwanzig Funde");
        assertTrue(funde.containsAll(HEUTE), "alle elf Funde ohne Profil unveraendert");
        assertEquals(PROFIL_FUNDE_B, profilFunde(funde), "genau die zehn Profil-Funde");
        assertTrue(roundtripGleich(s, ticket()), "Roundtrip mit Profil B");
    }

    // ------------------------------------------------------------------ fehlerhafte Datei (AK-5, AK-8, AK-21)

    @Test
    void fehlerhafteDatei_sperrtDenScan_fortfahrenGibtFrei_ohneProfilFunde_keineMarkeInAnzeigen() throws IOException {
        String inhalt = "profil-version = 1\nprofil-name = Beispiel-KV\n[PROGRAMM]\nwort = ArvisPro\n" + MARKE
                + " = x\n";
        ProfilZustand profil = laden(inhalt.getBytes(StandardCharsets.UTF_8));
        Sitzung s = sitzung(profil);

        assertEquals(ProfilZustand.Art.FEHLERHAFT, profil.art());
        assertEquals(Fehlerart.UNBEKANNTER_SCHLUESSEL, profil.fehler().get(0).art());
        assertEquals(5, profil.fehler().get(0).zeile());
        assertTrue(s.profilFehlerhaft());
        assertFalse(s.bedienzustand().istAktiv(Funktion.SCANNEN));
        assertTrue(s.scanAnfordern(ticket()).isEmpty(), "gesperrt: kein Scan");

        dialoge.fortfahren = true;
        s.ohneProfilFortfahren();

        assertEquals(1, dialoge.listen.size());
        assertFalse(dialoge.gesehen().contains(MARKE), "Fehlerliste ohne Dateiinhalt");
        assertFalse(s.profilanzeige().text().contains(MARKE));
        assertFalse(s.toString().contains(MARKE));
        assertEquals(HEUTE, scan(s, ticket()), "nach Fortfahren die Funde ohne Profil");
        assertTrue(roundtripGleich(s, ticket()), "Roundtrip nach Fortfahren");
    }

    @Test
    void ordnerStattDatei_sperrtDenScanMitDateiFehler() throws IOException {
        Files.createDirectory(ordner.resolve(ProfilDatei.DATEINAME));
        ProfilZustand profil = ProfilDatei.laden(ordner);

        assertEquals(ProfilZustand.Art.FEHLERHAFT, profil.art());
        assertEquals(Fehlerart.KEINE_NORMALE_DATEI, profil.fehler().get(0).art());
        assertEquals(0, profil.fehler().get(0).zeile());
        assertTrue(sitzung(profil).scanAnfordern(ticket()).isEmpty());
    }

    @Test
    void zuGrosseDatei_sperrtDenScanMitDateiFehler() throws IOException {
        Files.write(ordner.resolve(ProfilDatei.DATEINAME), new byte[262_145]);
        ProfilZustand profil = ProfilDatei.laden(ordner);

        assertEquals(Fehlerart.DATEI_ZU_GROSS, profil.fehler().get(0).art());
        assertTrue(sitzung(profil).scanAnfordern(ticket()).isEmpty());
    }

    // ------------------------------------------------------------------ kein Nachladen (G-7)

    @Test
    void aenderungNachDemLaden_wirktNichtBisZumNeustart_g7() throws IOException {
        ProfilZustand profil = laden(ProfilTestdaten.bytesA());
        Sitzung s = sitzung(profil);
        Files.delete(ordner.resolve(ProfilDatei.DATEINAME));

        // Umgestellt durch server-hosts-erkennung T-5: alt: 8 Funde; neu: 10 (dazu HOST und DBDIENST).
        // Umgestellt durch telefonnummern-erkennung T-4: alt 10 Funde; neu 11 (dazu die Rufnummer)
        // Umgestellt durch personennamen-erkennung T-4: alt 11 Funde; neu 12 (dazu der Name)
        assertEquals(12, scan(s, ticket()).size(), "die Sitzung behaelt das beim Start geladene Profil");
        assertEquals(ProfilZustand.Art.KEIN_PROFIL, ProfilDatei.laden(ordner).art(), "ein Neustart sieht es");
    }

    @Test
    void imRepositoryLiegtKeineProfilDatei_ak61() throws IOException {
        List<Path> funde = new ArrayList<>();
        for (String modul : List.of("core", "io", "vault", "ui", "app")) {
            Path wurzel = Path.of("..", "skillshield-" + modul);
            if (Files.isDirectory(wurzel)) {
                try (var s = Files.walk(wurzel)) {
                    s.filter(p -> p.getFileName().toString().equals(ProfilDatei.DATEINAME)
                            && !p.toString().contains("target")).forEach(funde::add);
                }
            }
        }
        assertEquals(0, funde.size(), "keine skillshield-profil.txt im Quellbaum");
    }
}
