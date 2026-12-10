package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.profil.ProfilLeser;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.ProfilScanner;
import de.skillshield.core.recognizer.TextScanner;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Belegt jedes Beispiel der Anleitung {@code docs/betrieb/erste-schritte.md} (einsatzreife T-7; AK-41, AK-42):
 * Jedes Beispiel steht in genau einer Zeile der Form {@code Beispiel: `Eingabe` -> `Text fuer die KI`} (der Pfeil ist
 * U+2192). Der Test sucht diese Zeilen mit einfachen Zeichenkettenoperationen, schickt die Eingabe ohne Profil durch
 * {@link TextScanner#standard()} und {@link Pseudonymizer} und vergleicht zeichengleich mit der behaupteten Ausgabe.
 * Eine Grenze ist so belegt, dass der nicht geschuetzte Teil im Ergebnis stehen bleibt. Fuer Dateien und Screenshots
 * (7), Zwischenablageverlauf und Tresorsperre (8) und nur Windows (9) gibt es kein Scan-Beispiel; dort prueft
 * {@link ErsteSchritteTest} das Stichwort. Gegenproben zeigen, dass ein falsches Beispiel den Test scheitern laesst.
 * Alle Beispiele sind erfunden und benutzen keinen Wert aus AK-26 ({@code ErsteSchritteTest} prueft das).
 */
class ErsteSchritteBeispielTest {

    /** Eine Beispielzeile: die Eingabe und der behauptete Text fuer die KI. */
    record Beispiel(int zeile, String eingabe, String erwartet) { }

    private static final String ANFANG = "Beispiel: `";
    private static final String TRENNER = "` " + (char) 0x2192 + " `";

    /**
     * Die Beispiele des Textes mit ihrer Zeilennummer (ab 1). Eine Zeile, die mit {@code Beispiel:} beginnt, aber
     * nicht die Form hat, wirft {@link IllegalArgumentException} (ein Beispiel darf nicht unbemerkt ausfallen).
     */
    static List<Beispiel> beispiele(String text) {
        List<Beispiel> liste = new ArrayList<>();
        String[] zeilen = text.split("\n", -1);
        for (int i = 0; i < zeilen.length; i++) {
            String zeile = zeilen[i].strip();
            if (!zeile.startsWith("Beispiel:")) {
                continue;
            }
            int trenner = zeile.indexOf(TRENNER);
            if (!zeile.startsWith(ANFANG) || trenner < 0 || !zeile.endsWith("`") || zeile.indexOf(TRENNER,
                    trenner + 1) >= 0) {
                throw new IllegalArgumentException("Zeile " + (i + 1) + ": kein Beispiel der Form `Eingabe` -> `Text`");
            }
            liste.add(new Beispiel(i + 1, zeile.substring(ANFANG.length(), trenner),
                    zeile.substring(trenner + TRENNER.length(), zeile.length() - 1)));
        }
        return liste;
    }

    /** Der Text fuer die KI, den das Programm ohne Profil aus der Eingabe macht (alle Funde angewaehlt). */
    static String ergebnis(String eingabe) {
        List<Finding> funde = TextScanner.standard().scan(eingabe);
        return new Pseudonymizer().pseudonymize(eingabe, funde).text();
    }

    /** Die Zeilennummern der Beispiele, deren behauptetes Ergebnis nicht stimmt (ohne Inhalt in der Meldung). */
    static List<Integer> abweichungen(List<Beispiel> beispiele) {
        List<Integer> falsch = new ArrayList<>();
        for (Beispiel b : beispiele) {
            if (!ergebnis(b.eingabe()).equals(b.erwartet())) {
                falsch.add(b.zeile());
            }
        }
        return falsch;
    }

    // ------------------------------------------------------------------ AK-41: jedes Beispiel stimmt

    @Test
    void jedesBeispielDerAnleitung_liefertZeichengleichDasBehauptete() throws IOException {
        List<Beispiel> beispiele = beispiele(ErsteSchritteTest.quelle());
        assertTrue(beispiele.size() >= 8, "Zahl der Beispiele: " + beispiele.size());
        assertEquals(List.of(), abweichungen(beispiele), "Zeilen mit einem Beispiel, das nicht stimmt");
    }

    // ------------------------------------------------------------------ AK-42: Beispiele je Grenze

    private static List<Beispiel> inPunkt(int nummer) throws IOException {
        Map<Integer, String> punkte = ErsteSchritteTest.punkte(
                ErsteSchritteTest.abschnitt(ErsteSchritteTest.quelle(), "Was das Programm nicht fuer Sie erledigt"));
        return beispiele(punkte.get(nummer));
    }

    @Test
    void grenzen1Bis4_jeMindestensEinBeispiel_derGeschuetzteTeilBleibtStehen() throws IOException {
        for (int nummer = 1; nummer <= 4; nummer++) {
            List<Beispiel> liste = inPunkt(nummer);
            assertFalse(liste.isEmpty(), "Grenze " + nummer + " hat ein Beispiel");
            for (Beispiel b : liste) {
                assertEquals(b.eingabe(), b.erwartet(), "Grenze " + nummer + ": der Text bleibt unveraendert");
                assertEquals(b.eingabe(), ergebnis(b.eingabe()), "Grenze " + nummer + ": das Programm ersetzt nichts");
            }
        }
    }

    @Test
    void grenze5_dasZweiteVorkommenBleibtStehen_dasErsteIstErsetzt() throws IOException {
        List<Beispiel> liste = inPunkt(5);
        assertEquals(1, liste.size());
        Beispiel b = liste.get(0);
        String wert = "Kaffeetasse47!";
        assertEquals(2, b.eingabe().split(Pattern.quote(wert), -1).length - 1, "zwei Vorkommen");
        assertEquals(1, b.erwartet().split(Pattern.quote(wert), -1).length - 1,
                "ein Vorkommen bleibt im Text fuer die KI");
        assertTrue(b.erwartet().contains("[[PASSWORT_1]]"), "das erste wurde ersetzt");
        assertEquals(b.erwartet(), ergebnis(b.eingabe()));
    }

    @Test
    void grenze6_dieBenutzerkennungInDerVerbindungBleibtStehen_derRestIstErsetzt() throws IOException {
        List<Beispiel> liste = inPunkt(6);
        assertEquals(1, liste.size());
        Beispiel b = liste.get(0);
        assertTrue(b.eingabe().contains("User Id=svc_demo") && b.erwartet().contains("User Id=svc_demo"),
                "die Kennung bleibt");
        assertTrue(b.erwartet().contains("[[HOST_1]]") && b.erwartet().contains("[[DBDIENST_2]]"), "Host und Dienst");
        assertEquals(b.erwartet(), ergebnis(b.eingabe()));
    }

    /**
     * Beleg fuer Abschnitt 12 der Profil-Anleitung: Mit dem Beispielprofil (Praefix svc_ im Abschnitt KONTO) wird die
     * Benutzerkennung hinter User Id= ersetzt; ohne Profil bleibt sie stehen (so sagt es die Erste-Schritte-Anleitung).
     */
    @Test
    void benutzerkennungInVerbindung_ohneProfilBleibtStehen_mitBeispielprofilWirdSieErsetzt() throws IOException {
        String text = "Server=db01.kvbsp.local;Database=Demo;User Id=svc_demo";
        assertTrue(ergebnis(text).contains("User Id=svc_demo"), "ohne Profil bleibt die Kennung");

        byte[] profil = Files.readAllBytes(Path.of("..", "docs", "betrieb", "beispiel-profil.txt"));
        ProfilZustand zustand = ProfilLeser.lesen(profil, "ab".repeat(32));
        assertEquals(ProfilZustand.Art.GELADEN, zustand.art(), "das Beispielprofil laedt");
        List<Finding> funde = new ProfilScanner(TextScanner.standard(), zustand.erkenner()).scan(text);
        String mit = new Pseudonymizer().pseudonymize(text, funde).text();
        assertFalse(mit.contains("svc_demo"), "mit Profil wird die Kennung ersetzt");
        assertTrue(mit.contains("User Id=[[KONTO_"), "als Konto");

        String anleitung = Files.readString(Path.of("..", "docs", "betrieb", "profil-anleitung.md"),
                StandardCharsets.UTF_8).replace("\r\n", "\n");
        String abschnitt12 = DokumenteWiderspruchsfreiTest.ab(anleitung, "## 12. Bekannte Grenzen", "## ");
        assertTrue(abschnitt12.contains("praefix = svc_") && abschnitt12.contains("[KONTO]"),
                "Abschnitt 12 nennt genau diesen Fall");
        assertTrue(new String(profil, StandardCharsets.UTF_8).contains("praefix = svc_"),
                "das Beispielprofil hat diesen Eintrag");
    }

    @Test
    void grenzen7Bis9_habenKeinScanBeispiel_nurDasStichwort() throws IOException {
        for (int nummer = 7; nummer <= 9; nummer++) {
            assertEquals(List.of(), inPunkt(nummer), "Grenze " + nummer + " hat kein Scan-Beispiel");
        }
    }

    @Test
    void positivBeispiel_ausDenFuenfSchritten_zeigtDenPlatzhalter() throws IOException {
        List<Beispiel> liste = beispiele(ErsteSchritteTest.abschnitt(ErsteSchritteTest.quelle(), "Die fuenf Schritte"));
        // Umgestellt durch telefonnummern-erkennung T-5 (AK-36.2): ein zweites Beispiel zeigt die Telefonnummer
        // Umgestellt durch personennamen-erkennung T-6 (AK-33 Nr. 2): ein drittes Beispiel zeigt den Namen
        assertEquals(3, liste.size());
        assertEquals("Server [[IP_1]] antwortet nicht.", ergebnis("Server 192.0.2.58 antwortet nicht."));
        assertTrue(liste.get(0).erwartet().contains("[[IP_1]]") && !liste.get(0).eingabe().contains("[["));
    }

    @Test
    void telefonBeispiel_ausDenFuenfSchritten_ersetztNurDieNummer_dasStichwortBleibt() throws IOException {
        List<Beispiel> liste = beispiele(ErsteSchritteTest.abschnitt(ErsteSchritteTest.quelle(), "Die fuenf Schritte"));
        Beispiel b = liste.get(1);
        assertTrue(b.eingabe().startsWith("Tel.:"), "das Stichwort steht davor");
        List<Finding> funde = TextScanner.standard().scan(b.eingabe());
        assertEquals(1, funde.size(), "genau ein Fund");
        assertEquals("TELEFON", funde.get(0).type().name());
        assertEquals("telefon-kontext", funde.get(0).source());
        assertEquals("Tel.: [[TELEFON_1]]", b.erwartet());
        assertEquals(b.erwartet(), ergebnis(b.eingabe()));
    }

    // ------------------------------------------------------------------ Gegenproben

    @Test
    void gegenprobe_einFalschesBeispielLaesstDenTestScheitern() {
        List<Beispiel> richtig = beispiele("Beispiel: `Server 192.0.2.58 antwortet nicht.` " + (char) 0x2192
                + " `Server [[IP_1]] antwortet nicht.`");
        assertEquals(List.of(), abweichungen(richtig), "ein richtiges Beispiel besteht");

        // falsche Platzhalternummer
        String text = "Zeile\nBeispiel: `Server 192.0.2.58 antwortet nicht.` " + (char) 0x2192
                + " `Server [[IP_2]] antwortet nicht.`\n";
        assertEquals(List.of(2), abweichungen(beispiele(text)), "falsche Nummer");

        // behauptet bleibt stehen, aber das Programm ersetzt die E-Mail-Adresse
        String bleibt = "Beispiel: `Bitte an max.mustermann@example.org.` " + (char) 0x2192
                + " `Bitte an max.mustermann@example.org.`";
        assertEquals(List.of(1), abweichungen(beispiele(bleibt)), "falsche Behauptung 'bleibt'");

        // behauptet wird ersetzt, aber ein Name wird nicht erkannt
        String ersetzt = "Beispiel: `Anna Beispielfrau ruft an.` " + (char) 0x2192 + " `[[NAME_1]] ruft an.`";
        assertEquals(List.of(1), abweichungen(beispiele(ersetzt)), "falsche Behauptung 'ersetzt'");
    }

    @Test
    void gegenprobe_einBeispielOhneRichtigeForm_wirdNichtUeberhoert() {
        for (String zeile : List.of("Beispiel: ohne Backticks", "Beispiel: `nur Eingabe`",
                "Beispiel: `a` " + (char) 0x2192 + " b",
                "Beispiel: `a` " + (char) 0x2192 + " `b` " + (char) 0x2192 + " `c`",
                "Beispiel:`a` " + (char) 0x2192 + " `b`")) {
            assertThrows(IllegalArgumentException.class, () -> beispiele(zeile), zeile);
        }
        assertEquals(List.of(), beispiele("Kein Beispiel hier.\nAuch nicht: `a` " + (char) 0x2192 + " `b`"));
        assertEquals(1, beispiele("  Beispiel: `a` " + (char) 0x2192 + " `b`  ").size(), "eingerueckt erlaubt");
        String drittezeile = "x\ny\nBeispiel: `a b` " + (char) 0x2192 + " `c d`";
        assertEquals(new Beispiel(3, "a b", "c d"), beispiele(drittezeile).get(0));
    }
}
