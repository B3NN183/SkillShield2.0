package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.ui.logik.Texte;
import java.awt.Font;
import java.awt.FontMetrics;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JLabel;
import org.junit.jupiter.api.Test;

/**
 * Die Dokumente und Hinweistexte sagen ehrlich, was bei Namen erkannt wird (Feature personennamen-erkennung, T-6;
 * Anforderung D-16, AK-33 Nr. 1 bis 5), im Stil von {@link DokumenteWiderspruchsfreiTest}: Kein ausgelieferter Text
 * (Hinweise, Anleitung, README, Paketdokumente) sagt noch, dass Namen ohne Einschraenkung nicht erkannt werden oder
 * dass alle Namen erkannt werden; alle nennen die Einschraenkung "nach Anrede oder Stichwort" oder gleichwertig.
 * Der Test liest nur Dateien und Konstanten. Jede Aussage der Dokumente ueber Namen ist durch einen Scan belegt:
 * erkannt hinter Anrede, Rollenwort, "gemeldet von" und in Grussformeln; nicht erkannt ohne Ausloeser, in Tabellen, in
 * der Folgezeile und in den Faellen der Grenzen. Die Namen sind erfunden (Bausteine aus {@code SynthetischeNamen} des
 * Kerns). Die Stichworte stehen ohne Umlaute da ({@link ErsteSchritteTest#fehlende} faltet den Text). Gegenproben
 * zeigen, dass die Pruefung an einem Text mit der alten Aussage anschlaegt. Die Darstellung des Hinweises am
 * Bildschirm ist hier nicht geprueft; gemessen wird nur die Textbreite (Zeichen und Pixel) im Vergleich zum Wortlaut
 * davor.
 */
class NameDokumenteTest {

    private static final Path README = Path.of("..", "README.md");
    private static final Path PLAN = Path.of("..", "Plan.md");
    private static final Path ANLEITUNG = Path.of("..", "docs", "betrieb", "erste-schritte.md");
    private static final Path BETRIEB = Path.of("..", "docs", "betrieb");

    private static final String B = "Beispielmann";
    private static final String F = "Beispielfrau";
    private static final String ANNA_F = "Anna " + F;
    private static final String UE = String.valueOf((char) 0xFC);
    private static final String SS = String.valueOf((char) 0xDF);

    private static String lesen(Path datei) throws IOException {
        assertTrue(Files.isRegularFile(datei), "Datei fehlt: " + datei.getFileName());
        return Files.readString(datei, StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    // ------------------------------------------------------------------ keine alte Aussage mehr

    /**
     * Alte Aussagen ueber Namen (Leerraum gleich, Gross-/Kleinschreibung beachtet wie im Text), die nach dem Feature
     * nicht mehr ohne Einschraenkung dastehen duerfen (AK-33 Nr. 5): Namen werden nicht erkannt, Namen und Adressen
     * werden noch nicht erkannt, alle Namen werden erkannt. Leer, wenn keine vorkommt.
     */
    static List<String> alteNamenAussagen(String text) {
        List<String> treffer = new ArrayList<>();
        String t = text.replaceAll("\\s+", " ");
        for (String alt : List.of("Namen werden nicht automatisch erkannt", "Namen werden nicht erkannt",
                "Namen werden noch nicht erkannt", "Namen und Adressen werden noch nicht erkannt",
                "Namen und Telefonnummern werden nicht", "Namen von Personen werden nicht erkannt",
                "Personennamen werden nicht erkannt", "alle Namen werden erkannt", "Alle Namen werden erkannt",
                "alle Namen erkannt", "Namen werden automatisch erkannt")) {
            if (t.contains(alt)) {
                treffer.add(alt);
            }
        }
        return treffer;
    }

    @Test
    void keinAusgelieferterText_sagtNochDasAlteOhneEinschraenkung() throws IOException {
        List<Path> dateien = new ArrayList<>(List.of(README, ANLEITUNG));
        try (var s = Files.list(BETRIEB)) {
            s.filter(p -> p.toString().endsWith(".md") || p.toString().endsWith(".txt")).sorted()
                    .forEach(dateien::add);
        }
        assertTrue(dateien.size() >= 6, "Zahl der gelesenen Dokumente: " + dateien.size());
        for (Path datei : dateien) {
            assertEquals(List.of(), alteNamenAussagen(lesen(datei)), datei.getFileName().toString());
        }
        assertEquals(List.of(), alteNamenAussagen(Texte.HINWEIS_VOR_KOPIEREN), "Hinweis vor dem Kopieren");
        assertEquals(List.of(), alteNamenAussagen(Texte.HINWEIS_ERKENNUNG), "Hinweis zur Erkennung");
        assertEquals(List.of(), alteNamenAussagen(Texte.LEER_NACH_SCAN), "Text nach einem Scan ohne Fund");
    }

    @Test
    void gegenprobe_dieAlteAussageSchlaegtAn() {
        assertEquals(List.of("Namen werden nicht automatisch erkannt"), alteNamenAussagen(
                "Pruefen Sie den Text. Namen werden nicht\nautomatisch erkannt, Telefonnummern nur nach Stichwort."));
        assertEquals(List.of("Namen und Adressen werden noch nicht erkannt"), alteNamenAussagen(
                "Das heisst nicht, dass der Text keine Daten enthaelt: Namen und Adressen werden noch nicht erkannt."));
        assertEquals(List.of("Namen werden nicht erkannt"), alteNamenAussagen("Namen werden nicht erkannt."));
        assertEquals(List.of("alle Namen werden erkannt"), alteNamenAussagen("Es gilt: alle Namen werden erkannt."));
        assertEquals(List.of(), alteNamenAussagen("Namen werden nur nach Anrede oder Stichwort erkannt."));
        assertEquals(List.of(), alteNamenAussagen(Texte.HINWEIS_VOR_KOPIEREN));
    }

    // ------------------------------------------------------------------ alle nennen die Einschraenkung

    @Test
    void hinweisAnleitungUndReadme_nennenDieEinschraenkung_nachAnredeOderStichwort() throws IOException {
        String hinweis = ErsteSchritteTest.ascii(Texte.HINWEIS_VOR_KOPIEREN);
        // Umgestellt durch bedienung-aufraeumen T-1 (AK-3): Die Hinweise nennen die Pruefaufgabe; die Einschraenkung
        // (nur nach Anrede oder Stichwort, Beispiele Herr, Melder:) steht in der Anleitung und im Leer-Text (unten).
        assertEquals(List.of(), ErsteSchritteTest.fehlende(hinweis, List.of("Pruefen Sie vor dem Kopieren", "Namen",
                "Telefonnummern")), "Hinweis vor dem Kopieren");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(Texte.HINWEIS_ERKENNUNG,
                List.of("nicht vollständig", "markieren Sie fehlende Stellen von Hand")), "Hinweis 2");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(Texte.LEER_NACH_SCAN,
                List.of("Namen werden nur nach Anrede oder Stichwort erkannt, Adressen noch nicht")), "Leer-Text");

        String anleitung = lesen(ANLEITUNG);
        String schritte = ErsteSchritteTest.abschnitt(ErsteSchritteTest.ascii(anleitung), "Die fuenf Schritte");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(schritte, List.of("Namen nach Anrede oder Stichwort",
                "Herr, Melder:")), "Was ersetzt wird");
        String punkt1 = ErsteSchritteTest.punkte(ErsteSchritteTest.abschnitt(anleitung,
                "Was das Programm nicht fuer Sie erledigt")).get(1);
        assertEquals(List.of(), ErsteSchritteTest.fehlende(punkt1, List.of("Namen von Personen ohne Anrede oder "
                + "Stichwort davor", "Fliesstext")), "Einsatzgrenze 1");
        String pruefliste = ErsteSchritteTest.abschnitt(anleitung, "Pruefliste vor dem Weitergeben");
        assertTrue(ErsteSchritteTest.fragen(pruefliste).contains("2. Stehen noch Namen von Personen darin, auch ohne "
                + "Anrede oder Stichwort davor?"), "Frage 2 der Pruefliste");

        String readme = lesen(README);
        String erkannt = DokumenteWiderspruchsfreiTest.ab(readme, "- **Was heute erkannt wird", "- **");
        String nicht = DokumenteWiderspruchsfreiTest.ab(readme, "- **Was noch nicht erkannt wird", "- **");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(erkannt, List.of("Namen von Personen hinter Anrede oder "
                + "Titel", "Rollenwort mit Doppelpunkt", "gemeldet von", "Grussformeln")), "README: erkannt");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(nicht, List.of("Personennamen ohne Anrede oder Stichwort "
                + "davor")), "README: nicht erkannt");
        String grenzen = DokumenteWiderspruchsfreiTest.ab(readme, "**Was geschuetzt wird und was nicht".replace(
                "geschuetzt", "gesch" + UE + "tzt"), "**Z");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(grenzen, List.of("Namen ohne Anrede oder Stichwort davor",
                "Namen: bekannte Grenzen")), "README: Grenzenliste");
    }

    // ------------------------------------------------------------------ Grenzen in README und Plan.md

    private static List<String> fehlendeGrenzen(String text) {
        List<String> fehlend = new ArrayList<>();
        for (int n = 1; n <= 27; n++) {
            if (!nenntMarke(text, "G-" + n)) {
                fehlend.add("G-" + n);
            }
        }
        return fehlend;
    }

    /** {@code true}, wenn {@code marke} im Text steht und keine Ziffer folgt ({@code G-1} steht nicht in G-10). */
    private static boolean nenntMarke(String text, String marke) {
        for (int p = text.indexOf(marke); p >= 0; p = text.indexOf(marke, p + 1)) {
            int ende = p + marke.length();
            if (ende >= text.length() || !Character.isDigit(text.charAt(ende))) {
                return true;
            }
        }
        return false;
    }

    @Test
    void readme_nenntAlleGrenzenG1BisG27_undDieEntscheidungGegenNamenslisten() throws IOException {
        String absatz = DokumenteWiderspruchsfreiTest.ab(lesen(README), "- **Namen: bekannte Grenzen", "- **");
        assertFalse(absatz.isEmpty(), "der Absatz steht in der README");
        assertEquals(List.of(), fehlendeGrenzen(absatz), "README: Grenzen");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(absatz, List.of("freistehende Namen", "G-18 und G-20",
                "G-19", "Hold-out", "92 Stellen", "G-21", "kein Abstand hinter dem Punkt", "G-22 und G-23", "Partikel",
                "Namenslisten", "Woerterbuch", "Fliesstext", "von Hand")), "README: Stichworte");
        assertTrue(absatz.contains("Negativkorpus (531 S" + (char) 0xE4 + "tze)"), "Zahl aus der Messung");
    }

    @Test
    void plan_derNachtragNenntTypQuellenGrenzenHinweistextUndDenVorrang() throws IOException {
        String plan = lesen(PLAN);
        String abschnitt = DokumenteWiderspruchsfreiTest.ab(plan, "## Nachtrag vom 10.12.2026: Personennamen", "## ");
        assertFalse(abschnitt.isEmpty(), "der Nachtrag steht in Plan.md");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(abschnitt, List.of("NAME", "name-anrede", "name-rolle",
                "name-von", "name-signatur", "name-gruss", "geht dem Nachtrag vom 09.12.2026", "Hinweistext",
                "nach Anrede oder Stichwort", "Kap. 14", "letzte", "D-2", "D-13", "keine Namenslisten",
                "Nicht erkannt", "Hold-out", "92 Stellen", "Ausloeser plus Fachwort")), "Plan.md");
        assertEquals(List.of(), fehlendeGrenzen(abschnitt), "Plan.md: Grenzen");
        for (String nachtrag : List.of("## Nachtrag vom 07.12.2026: Stand der Umsetzung",
                "## Nachtrag vom 09.12.2026: Telefonnummern")) {
            String alt = DokumenteWiderspruchsfreiTest.ab(plan, nachtrag, "## ");
            assertEquals(List.of(), ErsteSchritteTest.fehlende(alt, List.of("10.12.2026")),
                    "der fruehere Nachtrag verweist auf den neuen: " + nachtrag.substring(3, 24));
        }
    }

    // ------------------------------------------------------------------ jede Aussage durch einen Scan belegt

    private static List<Finding> namenFunde(String text) {
        List<Finding> liste = new ArrayList<>();
        for (Finding f : TextScanner.standard().scan(text)) {
            if (f.source().startsWith("name-")) {
                liste.add(f);
            }
        }
        return liste;
    }

    private static List<String> werte(String text) {
        return namenFunde(text).stream().map(Finding::originalValue).toList();
    }

    @Test
    void dieBeispieleDerAnleitung_sindDurchEinenScanBelegt() throws IOException {
        List<ErsteSchritteBeispielTest.Beispiel> liste = ErsteSchritteBeispielTest.beispiele(
                ErsteSchritteTest.abschnitt(lesen(ANLEITUNG), "Die fuenf Schritte"));
        assertEquals(3, liste.size(), "drei Beispiele: IP, Telefon, Name");
        ErsteSchritteBeispielTest.Beispiel name = liste.get(2);
        assertEquals("Melder: " + ANNA_F, name.eingabe());
        assertEquals("Melder: [[NAME_1]]", name.erwartet());
        assertEquals("Melder: [[NAME_1]]", ErsteSchritteBeispielTest.ergebnis(name.eingabe()));
        assertEquals("name-rolle", namenFunde(name.eingabe()).get(0).source());
        // die Grenze: ein freistehender Name bleibt unveraendert
        String frei = ANNA_F + " hat sich ausgesperrt.";
        assertEquals(frei, ErsteSchritteBeispielTest.ergebnis(frei));
        assertEquals(List.of(), namenFunde(frei));
    }

    @Test
    void dieAussagenDerReadmeUeberNamen_sindDurchEinenScanBelegt() {
        // erkannt: hinter Anrede, Titel, Rollenwort, "gemeldet von" und in Grussformeln
        assertEquals(List.of(B), werte("Herr " + B + " ruft an"));
        assertEquals(List.of(F), werte("Frau Dr. " + F + " ruft an"));
        assertEquals(List.of(ANNA_F), werte("Melder: " + ANNA_F));
        assertEquals(List.of(ANNA_F), werte("gemeldet von: " + ANNA_F));
        assertEquals(List.of(ANNA_F), werte("erstellt von " + ANNA_F));
        assertEquals(List.of("Anna"), werte("Hallo Anna,"));
        assertEquals(List.of(ANNA_F), werte("Viele Gr" + UE + SS + "e\n" + ANNA_F));
        assertEquals(List.of(ANNA_F), werte("Viele Gruesse\n" + ANNA_F), "auch ohne Umlaut geschrieben");
        // G-1 bis G-3, G-5, G-9, G-10, G-13, G-19, G-21, G-27: nicht erkannt oder nur teilweise
        assertEquals(List.of(), werte(ANNA_F + " hat sich ausgesperrt."));
        assertEquals(List.of(), werte(F + ", Anna"));
        assertEquals(List.of(), werte("Dein " + B));
        assertEquals(List.of(), werte("Viele Gr" + UE + SS + "e\n" + ANNA_F + ", IT-Betrieb"));
        assertEquals(List.of(), werte("**Melder:** " + ANNA_F));
        assertEquals(List.of(), werte("| Melder | " + ANNA_F + " |"));
        assertEquals(List.of(), werte("Melder:\n" + ANNA_F));
        assertEquals(List.of("Carl Maria"), werte("Herr Carl Maria " + B));
        assertEquals(List.of(), werte("Herr/Frau " + B));
        assertEquals(List.of(), werte("Melder war " + ANNA_F));
        assertEquals(List.of("Netzwerk"), werte("Frau Netzwerk"));
        assertEquals(List.of(), werte("Frau Dr." + F));
        assertEquals(List.of(), werte("Viele Gr" + UE + SS + "e\n" + ANNA_F + " " + B));
        // G-26: die Formel gilt hinter >, die Namenszeile mit > davor nicht
        assertEquals(List.of(), werte("> Viele Gr" + UE + SS + "e\n> " + ANNA_F));
        assertEquals(List.of(ANNA_F), werte("> Viele Gr" + UE + SS + "e " + ANNA_F));
    }

    // ------------------------------------------------------------------ Breite des Hinweises

    private static final String ALTER_WORTLAUT = "Pr" + UE + "fen Sie den Text vor dem Kopieren. Namen werden nicht "
            + "automatisch erkannt, Telefonnummern nur mit Stichwort davor (zum Beispiel Tel.) oder mit +49 "
            + "beziehungsweise 0049.";

    @Test
    void hinweisVorKopieren_istNichtLaengerUndNichtBreiterAlsDerWortlautDavor() {
        String neu = Texte.HINWEIS_VOR_KOPIEREN;
        assertTrue(neu.length() <= 169, "Zeichen: " + neu.length());
        assertTrue(neu.length() <= ALTER_WORTLAUT.length());
        FontMetrics metrik = new JLabel().getFontMetrics(new Font(Font.DIALOG, Font.PLAIN, 12));
        int breiteNeu = metrik.stringWidth(neu);
        int breiteAlt = metrik.stringWidth(ALTER_WORTLAUT);
        assertTrue(breiteNeu <= breiteAlt, "gemessene Breite " + breiteNeu + " gegen " + breiteAlt + " Pixel");
    }
}
