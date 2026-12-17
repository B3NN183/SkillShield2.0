package de.skillshield.ui.logik;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Architektur-Plan Kap. 1 und 2.1: Der Quelltext der Fachlogik ({@code ui/main/logik}) importiert nur {@code java.*}
 * ausser {@code java.awt} und {@code java.net} sowie {@code de.skillshield.core.*}; Swing, AWT und Netzwerk kommen
 * auch nicht ueber voll qualifizierte Namen vor.
 */
class LogikArchitekturTest {

    private static final Path LOGIK = Path.of("src", "main", "java", "de", "skillshield", "ui", "logik");
    private static final List<String> VERBOTENE_PRAEFIXE = List.of("javax.", "java.awt", "java.net", "java.beans");
    private static final List<String> ERLAUBTE_PRAEFIXE = List.of("java.", "de.skillshield.core.");
    /**
     * Umgestellt durch tresor-grundlage T-6: Importe nur aus dem Kern → Importe aus dem Kern und genau diese fuenf
     * Typen des Tresors (Plan 2.1: {@code Tresorbedienung}, {@code Sitzung} und {@code Dialoge} liegen in der
     * Fachlogik und kennen den Tresor). Kein Stern-Import, kein weiterer Typ, kein anderes Modul (das Modul
     * {@code io} nur mit den zwoelf Typen aus {@link #ERLAUBTE_IO_TYPEN}, seit datei-import-stufe1 T-3).
     *
     * <p>Umgestellt durch eigene-begriffe T-4: fuenf erlaubte Tresor-Typen → sechs (zusaetzlich
     * {@code de.skillshield.vault.Lesung}; der Plan sieht sie in {@code ui.logik} vor, Nachtrag zu T-4, Punkt 1).
     */
    static final List<String> ERLAUBTE_TRESOR_TYPEN = List.of("de.skillshield.vault.Tresor",
            "de.skillshield.vault.TresorZustand", "de.skillshield.vault.TresorHandlung",
            "de.skillshield.vault.TresorErgebnis", "de.skillshield.vault.Passwortregel",
            "de.skillshield.vault.Lesung");

    /**
     * Erweitert durch datei-import-stufe1 T-3 (Plan 5.5): Die Fachlogik der Dateien ({@code Sitzung},
     * {@code Dateibedienung}, {@code DateiAuftrag}, {@code Texte}, {@code Dialoge}) benutzt genau diese zwoelf
     * oeffentlichen Typen der Fassade im Modul {@code io}. Erlaubt ist nur diese benannte Liste, nach dem Muster der
     * Tresor-Typen: kein Stern-Import, kein anderer Typ des Moduls (nicht {@code TresorAblage}, nicht
     * {@code ProfilDatei}, keines der Pakete {@code text}, {@code office}, {@code export}).
     */
    static final List<String> ERLAUBTE_IO_TYPEN = List.of("de.skillshield.io.Ablehnung",
            "de.skillshield.io.Ausgabe", "de.skillshield.io.DateiAbgelehnt", "de.skillshield.io.Dateibericht",
            "de.skillshield.io.Dateien", "de.skillshield.io.Dateiformat", "de.skillshield.io.Dateiquelle",
            "de.skillshield.io.GeladeneDatei", "de.skillshield.io.Rueckgabe", "de.skillshield.io.Teilart",
            "de.skillshield.io.Zeichensatz", "de.skillshield.io.Ziel",
            // Erweitert durch datei-import-screenshots T-11 (N-113 Nr. 8): die Schnittstelle der Texterkennung
            "de.skillshield.io.Texterkennung");

    private static final String IO_PRAEFIX = "de.skillshield.io.";

    static List<String> verstoesse(String datei, String quelltext) {
        List<String> liste = new ArrayList<>();
        for (String zeile : quelltext.split("\\R")) {
            String bereinigt = zeile.strip();
            if (bereinigt.startsWith("import ")) {
                String ziel = bereinigt.substring("import ".length()).replaceFirst("^static\\s+", "");
                boolean erlaubt = (ERLAUBTE_PRAEFIXE.stream().anyMatch(ziel::startsWith)
                        && VERBOTENE_PRAEFIXE.stream().noneMatch(ziel::startsWith))
                        || ERLAUBTE_TRESOR_TYPEN.contains(ziel.replaceFirst(";\\s*$", "").strip())
                        || ERLAUBTE_IO_TYPEN.contains(ziel.replaceFirst(";\\s*$", "").strip());
                if (!erlaubt) {
                    liste.add(datei + ": Import " + ziel);
                }
            } else {
                // Erweitert durch datei-import-stufe1 T-3 (Nachbesserung): auch ein voll qualifizierter Name des
                // Moduls io ohne Import muss ein erlaubter Typ sein.
                int stelle = bereinigt.indexOf(IO_PRAEFIX);
                while (stelle >= 0) {
                    int anfang = stelle + IO_PRAEFIX.length();
                    int ende = anfang;
                    while (ende < bereinigt.length() && Character.isJavaIdentifierPart(bereinigt.charAt(ende))) {
                        ende++;
                    }
                    String name = IO_PRAEFIX + bereinigt.substring(anfang, ende);
                    if (!ERLAUBTE_IO_TYPEN.contains(name)) {
                        liste.add(datei + ": qualifizierter Name " + name);
                    }
                    stelle = bereinigt.indexOf(IO_PRAEFIX, ende);
                }
            }
        }
        for (String verboten : List.of("javax.swing", "java.awt", "java.net")) {
            if (quelltext.contains(verboten)) {
                liste.add(datei + ": " + verboten);
            }
        }
        return liste;
    }

    @Test
    void fachlogikImportiertNurJavaOhneAwtNetUndDenKern() throws IOException {
        List<Path> dateien;
        try (Stream<Path> s = Files.list(LOGIK)) {
            dateien = s.filter(p -> p.toString().endsWith(".java")).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        assertTrue(dateien.size() >= 10, "Quelltext der Fachlogik nicht gefunden: Test laeuft am falschen Ort");

        List<String> alle = new ArrayList<>();
        for (Path datei : dateien) {
            alle.addAll(verstoesse(datei.getFileName().toString(),
                    Files.readString(datei, StandardCharsets.UTF_8)));
        }
        assertEquals(List.of(), alle);
    }

    @Test
    void selbsttest_verbotenesWirdErkannt() {
        assertFalse(verstoesse("A.java", "import javax.swing.JPanel;").isEmpty());
        assertFalse(verstoesse("A.java", "import java.awt.Color;").isEmpty());
        assertFalse(verstoesse("A.java", "import java.net.URI;").isEmpty());
        assertFalse(verstoesse("A.java", "import static javax.swing.SwingUtilities.invokeLater;").isEmpty());
        assertFalse(verstoesse("A.java", "import de.skillshield.io.Etwas;").isEmpty());
        assertFalse(verstoesse("A.java", "import org.junit.Assert;").isEmpty());
        assertFalse(verstoesse("A.java", "class A { javax.swing.JLabel l; }").isEmpty());
    }

    @Test
    void selbsttest_vomTresorSindNurDieSechsBenanntenTypenErlaubt() {
        for (String typ : ERLAUBTE_TRESOR_TYPEN) {
            assertTrue(verstoesse("A.java", "import " + typ + ";\nclass A { }").isEmpty(), typ);
        }
        assertEquals(6, ERLAUBTE_TRESOR_TYPEN.size());
        for (String verboten : List.of("de.skillshield.vault.*",
                "de.skillshield.vault.Namensliste", "de.skillshield.vault.TresorFormat",
                "de.skillshield.vault.Tresor.Leser", "de.skillshield.vault.TresorX", "de.skillshield.vault.crypto.X",
                "de.skillshield.io.TresorAblage")) {
            assertFalse(verstoesse("A.java", "import " + verboten + ";\nclass A { }").isEmpty(), verboten);
        }
        assertFalse(verstoesse("A.java", "import static de.skillshield.vault.Tresor.ohneDatei;").isEmpty());
    }

    /** datei-import-stufe1 T-3: genau die zwoelf benannten io-Typen sind erlaubt, sonst nichts aus dem Modul. */
    @Test
    void selbsttest_vomModulIoSindNurDieZwoelfBenanntenTypenErlaubt() {
        for (String typ : ERLAUBTE_IO_TYPEN) {
            assertTrue(verstoesse("A.java", "import " + typ + ";\nclass A { }").isEmpty(), typ);
        }
        assertEquals(13, ERLAUBTE_IO_TYPEN.size()); // zwölf, seit datei-import-screenshots T-11 plus Texterkennung
        for (String verboten : List.of("de.skillshield.io.*", "de.skillshield.io.TresorAblage",
                "de.skillshield.io.ProfilDatei", "de.skillshield.io.TresorLesestelle",
                "de.skillshield.io.Dateiname", "de.skillshield.io.text.Textdatei",
                "de.skillshield.io.office.Officepaket", "de.skillshield.io.export.Ersetzungsplan",
                "de.skillshield.io.DateienX")) {
            assertFalse(verstoesse("A.java", "import " + verboten + ";\nclass A { }").isEmpty(), verboten);
        }
        assertFalse(verstoesse("A.java", "import static de.skillshield.io.Dateien.laden;").isEmpty());
    }

    /** Nachbesserung T-3: Ein voll qualifizierter io-Name ohne Import wird ebenso geprüft. */
    @Test
    void selbsttest_qualifizierteIoNamenOhneImportWerdenGeprueft() {
        assertFalse(verstoesse("A.java", "class A { de.skillshield.io.TresorAblage a; }").isEmpty());
        assertFalse(verstoesse("A.java", "class A { Object o = de.skillshield.io.text.Textdatei.class; }").isEmpty());
        assertFalse(verstoesse("A.java", "class A { de.skillshield.io.Dateien d; de.skillshield.io.Dateiname n; }")
                .isEmpty());
        assertFalse(verstoesse("A.java", "// siehe de.skillshield.io.ProfilDatei\nclass A { }").isEmpty());
        assertTrue(verstoesse("A.java", "class A { de.skillshield.io.Dateien d; "
                + "Object o = de.skillshield.io.Dateien.MAX_ZEICHEN; }").isEmpty());
    }

    @Test
    void selbsttest_erlaubtesWirdNichtBeanstandet() {
        assertTrue(verstoesse("A.java", "import java.util.List;\nimport de.skillshield.core.model.Finding;\n"
                + "import static java.util.Objects.requireNonNull;\nclass A { }").isEmpty());
    }
}
