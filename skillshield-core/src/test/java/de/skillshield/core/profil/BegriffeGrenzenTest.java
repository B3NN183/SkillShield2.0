package de.skillshield.core.profil;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.BegriffePruefstand;
import de.skillshield.core.model.Finding;
import de.skillshield.core.profil.EigeneBegriffe.Ablehnung;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.ProfilScanner;
import de.skillshield.core.recognizer.TextScanner;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Bekannte Grenzen des Kerns von eigene-begriffe (Plan Kapitel 10; Anforderung AK-56): je ein Test
 * {@code bekannteGrenze_gN_...} fuer G-1, G-2, G-3, G-4, G-6, G-7, G-10 und G-11. G-5, G-8, G-9 und G-12 betreffen
 * Tresor und Oberflaeche und stehen in {@code ui}. Die Tests halten das heutige Verhalten fest; wer es aendert, aendert
 * die Grenze. Vergleiche von Texten und Werten laufen als {@code assertTrue(equals, Fall-ID)}.
 */
class BegriffeGrenzenTest {

    private static final String SZ = Character.toString(0xDF);

    private static Function<String, List<Finding>> scan(byte[] inhalt) {
        return BegriffePruefstand.ECHT.bauen(null, inhalt);
    }

    private static List<Finding> eigene(List<Finding> funde) {
        return BegriffePruefstand.eigene(funde);
    }

    @Test
    void bekannteGrenze_g1_nurGanzeEinzelwoerter_wortgruppenLassenSichNichtMerken() {
        for (String gruppe : new String[] {"Projekt Merkur", "Arvis Pro", "Version 4"}) {
            String text = "Das " + gruppe + " startet.";
            EigeneBegriffe.Markierung m = EigeneBegriffe.pruefeMarkierung(text, 4, 4 + gruppe.length());
            assertEquals(Optional.of(Ablehnung.MEHRERE_WOERTER), m.ablehnung());
        }
        assertTrue(scan(EigeneBegriffeTestdaten.e1()).apply("Arvis Pro startet").isEmpty(), "Arvis Pro ohne Fund");
    }

    @Test
    void bekannteGrenze_g2_nurBisZumErstenNichtWortzeichen_arvisProServerWirdNichtErfasst() {
        Function<String, List<Finding>> f = scan(EigeneBegriffeTestdaten.e1());
        List<Finding> exe = f.apply("Start von ArvisPro.exe heute");
        assertEquals(1, eigene(exe).size());
        assertTrue(eigene(exe).get(0).originalValue().equals("ArvisPro"), "nur das Wort vor dem Punkt");
        assertTrue(eigene(f.apply("Der ArvisPro-Server startet")).isEmpty(), "ArvisPro-Server nicht erfasst");
        // dafuer laesst sich ArvisPro-Server als eigener Begriff merken
        byte[] inhalt = EigeneBegriffe.leer().mitBegriff("ArvisPro-Server", "HOST", "Server").inhalt();
        assertEquals(1, eigene(scan(inhalt).apply("Der ArvisPro-Server startet")).size());
    }

    @Test
    void bekannteGrenze_g3_begriffInEinemFruehrenFund_hatKeinenEigenenPlatzhalter() {
        String[] texte = {"D:\\Apps\\ArvisPro\\logs\\export.log", "https://wiki.kvbsp.local/ArvisPro",
            "arvis@ArvisPro.example", "SRV-APP07.kvbsp.local"};
        Function<String, List<Finding>> f = scan(EigeneBegriffeTestdaten.e1());
        for (int i = 0; i < texte.length; i++) {
            List<Finding> ohne = TextScanner.standard().scan(texte[i]);
            assertTrue(!ohne.isEmpty(), "Bestand findet etwas in Text " + i);
            assertTrue(f.apply(texte[i]).equals(ohne), "Fundliste unveraendert in Text " + i);
            assertTrue(new Pseudonymizer().pseudonymize(texte[i], f.apply(texte[i])).text()
                    .equals(new Pseudonymizer().pseudonymize(texte[i], ohne).text()), "Platzhalter in Text " + i);
        }
    }

    @Test
    void bekannteGrenze_g4_keinWoerterbuch_einGemerktesAlltagswortWirdUeberallErsetzt() {
        byte[] inhalt = EigeneBegriffe.leer().mitBegriff("Export", "BEGRIFF", "Sonstiger Begriff").inhalt();
        String text = "Der Export lief, der Abrechnungsexport nicht, der export auch.";
        List<Finding> funde = scan(inhalt).apply(text);
        assertEquals(2, eigene(funde).size());
        assertTrue(new Pseudonymizer().pseudonymize(text, funde).text()
                .equals("Der [[BEGRIFF_1]] lief, der Abrechnungsexport nicht, der [[BEGRIFF_2]] auch."), "ersetzt");
    }

    @Test
    void bekannteGrenze_g6_egalIstEinfacheKleinschreibung_verschiedeneSchreibweisenVerschiedenePlatzhalter() {
        byte[] inhalt = EigeneBegriffe.leer().mitBegriff("Stra" + SZ + "e", "BEGRIFF", "Sonstiger Begriff").inhalt();
        Function<String, List<Finding>> f = scan(inhalt);
        assertEquals(1, eigene(f.apply("Die STRA" + SZ + "E ist lang")).size());
        assertTrue(eigene(f.apply("Die STRASSE ist lang")).isEmpty(), "SS ist nicht das scharfe S");
        String text = "ArvisPro und ARVISPRO";
        List<Finding> zwei = scan(EigeneBegriffeTestdaten.e1()).apply(text);
        assertTrue(new Pseudonymizer().pseudonymize(text, zwei).text().equals("[[PROGRAMM_1]] und [[PROGRAMM_2]]"),
                "zwei Platzhalter");
    }

    @Test
    void bekannteGrenze_g7_eintragGehoertDemProgramm_kommentarBomUndCrlfMachenIhnNichtLesbar() {
        String e1 = new String(EigeneBegriffeTestdaten.e1(), StandardCharsets.UTF_8);
        byte[] kommentar = ("# Hinweis\n" + e1).getBytes(StandardCharsets.UTF_8);
        byte[] crlf = e1.replace("\n", "\r\n").getBytes(StandardCharsets.UTF_8);
        byte[] bom = new byte[EigeneBegriffeTestdaten.e1().length + 3];
        bom[0] = (byte) 0xEF;
        bom[1] = (byte) 0xBB;
        bom[2] = (byte) 0xBF;
        System.arraycopy(EigeneBegriffeTestdaten.e1(), 0, bom, 3, EigeneBegriffeTestdaten.e1().length);
        byte[] leerzeile = e1.replace("[HOST]", "\n[HOST]").getBytes(StandardCharsets.UTF_8);
        byte[] ohneEnde = e1.substring(0, e1.length() - 1).getBytes(StandardCharsets.UTF_8);
        List<byte[]> faelle = List.of(kommentar, crlf, bom, leerzeile, ohneEnde);
        for (int i = 0; i < faelle.size(); i++) {
            assertTrue(EigeneBegriffe.lesen(faelle.get(i)).isEmpty(), "Fall " + i + " nicht abgelehnt");
            assertEquals(EigeneBegriffe.Grund.KANONIK, EigeneBegriffe.pruefen(faelle.get(i)));
        }
        assertTrue(EigeneBegriffe.lesen(EigeneBegriffeTestdaten.e1()).isPresent(), "E1 selbst ist lesbar");
    }

    @Test
    void bekannteGrenze_g10_nurText_nurScanStringKenntDieBegriffe() {
        Set<String> namen = new TreeSet<>();
        for (Method m : ProfilScanner.class.getDeclaredMethods()) {
            if (Modifier.isPublic(m.getModifiers())) {
                namen.add(m.getName() + "(" + (m.getParameterCount() == 1 ? m.getParameterTypes()[0].getSimpleName()
                        : "") + ")");
            }
        }
        // nur scan(String) bekommt Text; es gibt keinen Weg fuer Dateien oder Bytes
        assertEquals(new TreeSet<>(List.of("scan(String)", "recognizers()", "toString()")), namen);
    }

    @Test
    void bekannteGrenze_g11_teilueberlappung_derFruehereFundBleibt_dasStueckAusserhalbBleibt() {
        byte[] inhalt = EigeneBegriffe.leer().mitBegriff("ArvisPro-192", "PROGRAMM", "Programm").inhalt();
        String text = "Der ArvisPro-192.0.2.47 laeuft";
        List<Finding> alt = TextScanner.standard().scan(text);
        List<Finding> neu = scan(inhalt).apply(text);
        assertTrue(!alt.isEmpty(), "Bestand findet die IP");
        assertTrue(neu.containsAll(alt), "frueherer Fund unveraendert");
        List<Finding> eigene = eigene(neu);
        assertEquals(1, eigene.size());
        assertEquals("PROGRAMM", eigene.get(0).type().name());
        assertTrue(eigene.get(0).originalValue().equals("ArvisPro-"), "Rest-Fund mit Bindestrich");
        assertEquals(4, eigene.get(0).start());
    }
}
