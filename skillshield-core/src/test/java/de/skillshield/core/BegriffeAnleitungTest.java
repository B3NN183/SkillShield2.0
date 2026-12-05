package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.profil.EigeneBegriffe;
import de.skillshield.core.profil.EigeneBegriffe.Ablehnung;
import de.skillshield.core.profil.EigeneBegriffeTestdaten;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.reidentify.Reidentifier;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Prueft die Anleitung {@code docs/betrieb/eigene-begriffe-anleitung.md} (eigene-begriffe T-6; AK-54, AK-56): Der
 * Block {@code begriffe} besteht die Pruefung des Eintrags und ist Inhalt E1; jedes Fehlerbeispiel (Block
 * {@code begriff-fehler}) liefert die genannte Ablehnung; das Beispiel mit den Platzhaltern, die Schreibweisen und der
 * Fall der Grenze G-11 verhalten sich im Produkt wie beschrieben; die Anleitung nennt die Grenzen G-1 bis G-12 je
 * einmal als Ueberschrift, die Zahlen aus dem Produkt und die vom Plan verlangten Aussagen. Die festen Texte der
 * Oberflaeche prueft {@code BegriffeAnleitungTexteTest} im Modul app. Die Datei wird ueber {@code ../docs/betrieb/}
 * gelesen (Arbeitsverzeichnis ist das Modulverzeichnis). Alle Namen sind erfunden.
 */
class BegriffeAnleitungTest {

    private static final Path ANLEITUNG = Path.of("..", "docs", "betrieb", "eigene-begriffe-anleitung.md");

    private record Block(String art, String inhalt) {
    }

    private static String roh() throws IOException {
        assertTrue(Files.isRegularFile(ANLEITUNG), "Anleitung fehlt");
        return StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(Files.readAllBytes(ANLEITUNG)))
                .toString().replace("\r\n", "\n");
    }

    /** Alle Bloecke mit den Zaeunen {@code begriffe} und {@code begriff-fehler}; Zeilenenden als LF. */
    private static List<Block> bloecke(String text) {
        List<Block> liste = new ArrayList<>();
        String art = null;
        StringBuilder inhalt = null;
        boolean fremd = false;
        for (String zeile : text.split("\n", -1)) {
            if (art == null && !fremd) {
                if (zeile.equals("```begriffe") || zeile.equals("```begriff-fehler")) {
                    art = zeile.substring(3);
                    inhalt = new StringBuilder();
                } else if (zeile.startsWith("```")) {
                    fremd = true;
                }
            } else if (zeile.equals("```")) {
                if (art != null) {
                    liste.add(new Block(art, inhalt.toString()));
                }
                art = null;
                inhalt = null;
                fremd = false;
            } else if (art != null) {
                inhalt.append(zeile).append('\n');
            }
        }
        return liste;
    }

    private static String normal(String text) {
        return text.replaceAll("\\s+", " ").trim();
    }

    /** Der Scan des Produkts (Standard-Scan und eigene Begriffe aus dem Inhalt, ohne Admin-Profil). */
    private static final class ProduktScan {
        static List<Finding> scan(byte[] inhalt, String text) {
            return BegriffePruefstand.ECHT.bauen(null, inhalt).apply(text);
        }
    }

    // ------------------------------------------------------------------ Beispiele

    @Test
    void derBegriffeBlockBestehtDiePruefungDesEintrags_unterAnderemIstErInhaltE1() throws IOException {
        List<Block> bloecke = bloecke(roh()).stream().filter(b -> b.art().equals("begriffe")).toList();
        assertEquals(1, bloecke.size(), "ein Beispiel des Eintrags");
        byte[] inhalt = bloecke.get(0).inhalt().getBytes(StandardCharsets.UTF_8);

        EigeneBegriffe e = EigeneBegriffe.lesen(inhalt).orElse(null);

        assertTrue(e != null, "der Block besteht die Pruefung des Eintrags (AK-7)");
        assertEquals(2, e.anzahl());
        assertTrue(Arrays.equals(EigeneBegriffeTestdaten.e1(), inhalt), "der Block ist Inhalt E1");
    }

    @Test
    void jedesMerkFehlerbeispielLiefertDieGenannteAblehnung() throws IOException {
        List<Block> bloecke = bloecke(roh()).stream().filter(b -> b.art().equals("begriff-fehler")).toList();
        assertTrue(bloecke.size() >= 8, "Fehlerbeispiele: " + bloecke.size());
        Set<Ablehnung> gezeigt = EnumSet.noneOf(Ablehnung.class);
        for (int i = 0; i < bloecke.size(); i++) {
            String id = "Fehlerbeispiel " + i;
            String erwartet = null;
            String markiert = null;
            String gemerkt = null;
            StringBuilder text = new StringBuilder();
            for (String zeile : bloecke.get(i).inhalt().split("\n")) {
                if (zeile.startsWith("# erwartet: ")) {
                    erwartet = zeile.substring("# erwartet: ".length());
                } else if (zeile.startsWith("# markiert: ")) {
                    markiert = zeile.substring("# markiert: ".length());
                } else if (zeile.startsWith("# gemerkt: ")) {
                    gemerkt = zeile.substring("# gemerkt: ".length());
                } else {
                    text.append(zeile);
                }
            }
            assertTrue(erwartet != null && markiert != null, id + ": erwartet und markiert fehlen");
            String satz = text.toString();
            int start = satz.indexOf(markiert);
            assertTrue(start >= 0, id + ": die markierte Stelle steht nicht im Text");
            EigeneBegriffe.Markierung m = EigeneBegriffe.pruefeMarkierung(satz, start, start + markiert.length());
            Ablehnung ist = m.ablehnung().orElse(null);
            if (ist == null) {
                EigeneBegriffe stand = EigeneBegriffe.leer();
                if (gemerkt != null) {
                    stand = stand.mitBegriff(gemerkt, "PROGRAMM", "Programm");
                }
                ist = stand.pruefeNeu(satz.substring(m.start(), m.ende())).orElse(null);
            }
            assertTrue(ist != null, id + ": keine Ablehnung");
            assertEquals(erwartet, ist.name(), id);
            gezeigt.add(ist);
        }
        assertTrue(gezeigt.containsAll(EnumSet.of(Ablehnung.MEHRERE_WOERTER, Ablehnung.UNZULAESSIGES_ZEICHEN,
                Ablehnung.ZU_KURZ, Ablehnung.KEIN_BUCHSTABE, Ablehnung.BINDESTRICH_AM_RAND, Ablehnung.WORTTEIL,
                Ablehnung.BEREITS_GEMERKT)), "gezeigte Ablehnungen: " + gezeigt);
    }

    @Test
    void dasBeispielMitDenPlatzhaltern_stimmtMitDemProduktUeberein() throws IOException {
        List<String> zitate = new ArrayList<>();
        for (String zeile : roh().split("\n")) {
            if (zeile.startsWith("> ")) {
                zitate.add(zeile.substring(2));
            }
        }
        assertEquals(2, zitate.size(), "Text und Ergebnis des Beispiels");
        String text = zitate.get(0);
        List<Finding> funde = ProduktScan.scan(EigeneBegriffeTestdaten.e1(), text);
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);

        assertTrue(zitate.get(1).equals(p.text()), "das Ergebnis im Beispiel ist das des Produkts");
        assertTrue(text.equals(new Reidentifier().restore(p.text(), p.mapping()).text()), "Roundtrip");
    }

    @Test
    void dieSchreibweisenUndG11VerhaltenSichImProduktWieBeschrieben() {
        List<Finding> funde = ProduktScan.scan(EigeneBegriffeTestdaten.e1(),
                "ArvisPro und ARVISPRO und ArvisPro");
        PseudonymizationResult p = new Pseudonymizer().pseudonymize("ArvisPro und ARVISPRO und ArvisPro", funde);
        assertTrue(p.text().equals("[[PROGRAMM_1]] und [[PROGRAMM_2]] und [[PROGRAMM_1]]"),
                "zwei Schreibweisen, zwei Platzhalter; gleiche Schreibweise, gleicher Platzhalter");

        byte[] inhalt = EigeneBegriffe.leer().mitBegriff("ArvisPro-192", "PROGRAMM", "Programm").inhalt();
        String g11 = "Der ArvisPro-192.0.2.47 laeuft";
        List<Finding> f = ProduktScan.scan(inhalt, g11);
        assertEquals(List.of("IP", "PROGRAMM"), f.stream().map(x -> x.type().name()).sorted().toList(),
                "die IP bleibt, der Rest ist ein Programm");
        assertTrue(f.stream().anyMatch(x -> x.type().name().equals("PROGRAMM")
                && x.originalValue().equals("ArvisPro-")), "ersetzt wird ArvisPro- mit dem Bindestrich");
    }

    // ------------------------------------------------------------------ Inhalt der Anleitung

    @Test
    void dieGrenzenG1BisG12StehenJeEinmalAlsUeberschrift() throws IOException {
        String text = roh();
        for (int n = 1; n <= 12; n++) {
            String kopf = "\n### G-" + n + " ";
            int erste = text.indexOf(kopf);
            assertTrue(erste >= 0, "Ueberschrift G-" + n + " fehlt");
            assertEquals(-1, text.indexOf(kopf, erste + 1), "G-" + n + " mehrfach");
        }
        assertEquals(-1, text.indexOf("\n### G-13 "), "es gibt keine Grenze G-13");
    }

    @Test
    void dieAnleitungNenntDieVomPlanVerlangtenAussagenUndDieZahlenDesProdukts() throws IOException {
        String a = normal(roh());
        List<String> fehlt = new ArrayList<>();
        List<String> verlangt = List.of(
                "Alt+B", "Alt+G", "Alt+O", "„Begriff merken …“", "„Eigene Begriffe …“",
                "Eigene Begriffe: n",
                "zweiten Zeile der Statuszeile", "Eigene Begriffe werden nicht angewendet:",
                "Scan ohne eigene Begriffe.", "ab dem nächsten Scan",
                "Die Vorgabe ist **„Abbrechen“**", "**keine Art vorgewählt**",
                EigeneBegriffe.MIN_ZEICHEN + " bis " + EigeneBegriffe.MAX_ZEICHEN + " Zeichen",
                "höchstens " + EigeneBegriffe.MAX_BEGRIFFE + " Begriffe", "mindestens ein Buchstabe",
                "keine Wortgruppen", "Ein Begriff je Wort, die Schreibweise ist egal",
                "verschlüsselt im Tresor", "Master-Passwort", "bei jedem Start",
                "Ein vergessenes Passwort bedeutet: Die gemerkten Begriffe sind verloren",
                "neu gemerkt", "Scan wie bisher", "Admin-Profil hat Vorrang",
                "ArvisPro-192.0.2.47", "mit dem Bindestrich", "Programm, Server, Konto, Projekt",
                "Sonstiger Begriff", "keine Datei mit Begriffen im Klartext");
        for (String s : verlangt) {
            if (!a.contains(s)) {
                fehlt.add("Aussage Nr. " + verlangt.indexOf(s) + " (Laenge " + s.length() + ")");
            }
        }
        assertEquals(List.of(), fehlt, "diese Aussagen fehlen in der Anleitung");
    }
}
