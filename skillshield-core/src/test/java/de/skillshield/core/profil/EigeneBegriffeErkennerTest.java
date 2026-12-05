package de.skillshield.core.profil;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.BegriffePruefstand;
import de.skillshield.core.model.ConfidenceLevel;
import de.skillshield.core.model.Finding;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.Recognizer;
import de.skillshield.core.reidentify.Reidentifier;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Der Erkenner der eigenen Begriffe (Plan eigene-begriffe T-3; Anforderung AK-23, AK-26 bis AK-28, AK-31, AK-48):
 * Fundformen, ganze Woerter, Schreibweise egal, Quelle, Konfidenz, Stufe, Typ und Platzhalter, Strukturerhalt,
 * Randfaelle und der leere Erkenner bei 0 Begriffen. Der Weg mit {@code ProfilScanner} laeuft ueber die Scanfabrik der
 * Bruecke. Vergleiche von Texten und Werten laufen als {@code assertTrue(equals, Fall-ID)}.
 */
class EigeneBegriffeErkennerTest {

    private static final String LDQUO = Character.toString(0x201E);
    private static final String RDQUO = Character.toString(0x201C);
    private static final String EMOJI = Character.toString(0x1F600);

    private static Recognizer erkennerE1() {
        return EigeneBegriffe.lesen(EigeneBegriffeTestdaten.e1()).orElseThrow().erkenner().orElseThrow();
    }

    private static Function<String, List<Finding>> scan() {
        return BegriffePruefstand.ECHT.bauen(null, EigeneBegriffeTestdaten.e1());
    }

    private static List<String> werte(List<Finding> funde) {
        List<String> w = new ArrayList<>();
        for (Finding f : funde) {
            w.add(f.originalValue());
        }
        return w;
    }

    // ------------------------------------------------------------------ AK-23

    @Test
    void ak23_programmImSatz_einFundMitQuelleKonfidenzUndStufe_pseudonymisiert() {
        String text = "Seit dem Update auf Version 4.2 von ArvisPro kann man nicht mehr drucken.";
        List<Finding> funde = scan().apply(text);
        assertEquals(1, funde.size());
        Finding f = funde.get(0);
        assertEquals("PROGRAMM", f.type().name());
        assertEquals("eigener-begriff", f.source());
        assertEquals(0.95, f.confidence());
        assertEquals(ConfidenceLevel.SICHER, f.level());
        assertTrue(text.substring(f.start(), f.end()).equals(f.originalValue()), "Bereich");
        assertTrue(f.originalValue().equals("ArvisPro"), "Wert");
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        assertTrue(p.text().equals("Seit dem Update auf Version 4.2 von [[PROGRAMM_1]] kann man nicht mehr drucken."),
                "AK-23 Platzhalter");
    }

    @Test
    void ak23_serverImSatz_undGleicheSchreibweiseZweimalGleicherPlatzhalter() {
        String text = "Der Server SRV-APP07 antwortet nicht";
        List<Finding> funde = scan().apply(text);
        assertEquals(1, funde.size());
        assertEquals("HOST", funde.get(0).type().name());
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        assertTrue(p.text().equals("Der Server [[HOST_1]] antwortet nicht"), "AK-23 Server");
        String zwei = "ArvisPro startet, ArvisPro stoppt";
        PseudonymizationResult p2 = new Pseudonymizer().pseudonymize(zwei, scan().apply(zwei));
        assertTrue(p2.text().equals("[[PROGRAMM_1]] startet, [[PROGRAMM_1]] stoppt"), "zwei Funde, ein Platzhalter");
    }

    @Test
    void ak27_zweiSchreibweisen_zweiPlatzhalter_rueckuebersetzungZeichengleich() {
        String text = "ArvisPro und ARVISPRO und arvispro.";
        List<Finding> funde = scan().apply(text);
        assertEquals(3, funde.size());
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        assertTrue(p.text().equals("[[PROGRAMM_1]] und [[PROGRAMM_2]] und [[PROGRAMM_3]]."), "drei Platzhalter");
        assertTrue(text.equals(new Reidentifier().restore(p.text(), p.mapping()).text()), "Roundtrip");
    }

    @Test
    void ak27_typUndPlatzhalterTragenDenTypnamenNieDenAnzeigenamen() {
        String text = "ArvisPro und SRV-APP07";
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, scan().apply(text));
        // der Zaehler der Platzhalternummern ist global (Plan P-9): der zweite Fund heisst _2
        assertTrue(p.text().equals("[[PROGRAMM_1]] und [[HOST_2]]"), "Typnamen im Platzhalter");
        assertTrue(!p.text().contains("Programm") && !p.text().contains("Server"), "kein Anzeigename");
    }

    // ------------------------------------------------------------------ AK-26

    @Test
    void ak26_ganzeWoerter_schreibweiseEgal_amTextrand() {
        String[] texte = {"ArvisPro", "(ArvisPro)", LDQUO + "ArvisPro" + RDQUO, "ArvisPro.", "ArvisPro,",
            "ArvisPro.exe", "ArvisPro/logs", "arvispro", "ARVISPRO", "x ArvisPro", "ArvisPro x", "-ArvisPro",
            "ArvisPro-", EMOJI + "ArvisPro", "ArvisPro" + EMOJI, EMOJI + "ArvisPro" + EMOJI};
        for (int i = 0; i < texte.length; i++) {
            List<Finding> funde = erkennerE1().detect(texte[i]);
            assertEquals(1, funde.size(), "Zahl der Funde in Text " + i);
            Finding f = funde.get(0);
            assertTrue(f.originalValue().equalsIgnoreCase("ArvisPro"), "Fundwert in Text " + i);
            assertTrue(texte[i].substring(f.start(), f.end()).equals(f.originalValue()), "Bereich in Text " + i);
            assertTrue(f.start() == 0 || !Character.isLowSurrogate(texte[i].charAt(f.start())), "Paar am Anfang " + i);
            assertTrue(f.end() == texte[i].length() || !Character.isLowSurrogate(texte[i].charAt(f.end())),
                    "Paar am Ende " + i);
        }
    }

    @Test
    void ak26_fastTreffer_ergebenKeinenFund() {
        String[] texte = {"ArvisPros", "MyArvisPro", "ArvisPro2", "ArvisPro_x", "ArvisPro-Server", "Arvis Pro",
            "ArvisPr", "Arvis", "Pro", "SRV-APP07x", "SRV-APP", "xSRV-APP07", "SRV-APP07_1"};
        for (int i = 0; i < texte.length; i++) {
            assertTrue(erkennerE1().detect(texte[i]).isEmpty(), "Fund in Fast-Treffer " + i);
        }
    }

    @Test
    void ak26_arvisProUndGrossgeschriebenImSelbenText_zweiFunde_zweiPlatzhalter() {
        String text = "ArvisPro und ARVISPRO";
        List<Finding> funde = scan().apply(text);
        assertEquals(2, funde.size());
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        assertTrue(p.text().equals("[[PROGRAMM_1]] und [[PROGRAMM_2]]"), "AK-26 zwei Platzhalter");
    }

    // ------------------------------------------------------------------ AK-28

    @Test
    void ak28_strukturBleibt_nurDasWortWirdErsetzt() {
        String text = "Zeile eins: ArvisPro (Version 4.2)\n\tZeile zwei, SRV-APP07; Ende.";
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, scan().apply(text));
        assertTrue(p.text().equals("Zeile eins: [[PROGRAMM_1]] (Version 4.2)\n\tZeile zwei, [[HOST_2]]; Ende."),
                "Struktur");
    }

    // ------------------------------------------------------------------ AK-31

    @Test
    void ak31_leerUndLeerraum_keinFund_nullWirftNullPointerMitText() {
        Recognizer e = erkennerE1();
        assertTrue(e.detect("").isEmpty(), "leer");
        assertTrue(e.detect(" \t\n  ").isEmpty(), "Leerraum");
        NullPointerException npe = assertThrows(NullPointerException.class, () -> e.detect(null));
        assertEquals("text", npe.getMessage());
        assertEquals(List.of(), BegriffePruefstand.nullAbweichungen(BegriffePruefstand.ECHT));
    }

    @Test
    void ak31_gleicherTextGleicheFundlisteInGleicherReihenfolge_sortiertUeberlappungsfrei() {
        String text = "ArvisPro SRV-APP07 arvispro srv-app07 ARVISPRO";
        List<Finding> a = erkennerE1().detect(text);
        List<Finding> b = erkennerE1().detect(text);
        assertEquals(5, a.size());
        assertTrue(a.equals(b), "gleiche Liste");
        for (int i = 0; i < a.size(); i++) {
            assertTrue(text.substring(a.get(i).start(), a.get(i).end()).equals(a.get(i).originalValue()),
                    "Teilstring-Invariante " + i);
            if (i > 0) {
                assertTrue(a.get(i - 1).end() <= a.get(i).start(), "sortiert und ueberlappungsfrei " + i);
            }
        }
    }

    @Test
    void ak31_wortUeber256ZeichenMitBegriffAlsAnfang_ergibtKeinenFund() {
        String text = "ArvisPro" + "x".repeat(300) + " ArvisPro" + "-y".repeat(150);
        assertTrue(erkennerE1().detect(text).isEmpty(), "langes Wort");
        // ein Begriff mit 128 Zeichen wird gefunden; zwei davon ohne Trenner sind ein anderes Wort
        String begriff = "a" + "b".repeat(127);
        Recognizer e = EigeneBegriffe.leer().mitBegriff(begriff, "PROGRAMM", "Programm").erkenner().orElseThrow();
        assertEquals(1, e.detect("x " + begriff + " y").size());
        assertTrue(e.detect(begriff + begriff).isEmpty(), "zwei Begriffe ohne Trenner sind ein Wort");
    }

    @Test
    void ohneBegriffe_keinErkenner() {
        assertTrue(EigeneBegriffe.leer().erkenner().isEmpty(), "leer");
        assertTrue(EigeneBegriffe.lesen(EigeneBegriffeTestdaten.nurKopf()).orElseThrow().erkenner().isEmpty(),
                "nur Kopf");
    }

    @Test
    void erkenner_istZustandslosUndLiefertImmerDieQuelleEigenerBegriff() {
        Recognizer e = erkennerE1();
        String text = "ArvisPro SRV-APP07";
        for (int i = 0; i < 3; i++) {
            for (Finding f : e.detect(text)) {
                assertEquals(EigeneBegriffe.QUELLE, f.source());
                assertEquals(ConfidenceLevel.SICHER, f.level());
            }
        }
    }

    @Test
    void gemerkterBegriffWieEinPlatzhalterteil_roundtripZeichengleich_keinBegriffAusserhalbEinesPlatzhalters() {
        // Nachtrag zu T-2 (security, niedrig): der Begriff HOST_1 in einem Text, der [[HOST_1]] schon enthaelt
        byte[] inhalt = EigeneBegriffe.leer().mitBegriff("HOST_1", "BEGRIFF", "Sonstiger Begriff").inhalt();
        Function<String, List<Finding>> f = BegriffePruefstand.ECHT.bauen(null, inhalt);
        String text = "Der Eintrag [[HOST_1]] steht neben HOST_1 und host_1 im Ticket.";
        List<Finding> funde = f.apply(text);
        assertEquals(3, funde.size());
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        assertTrue(text.equals(new Reidentifier().restore(p.text(), p.mapping()).text()), "Roundtrip zeichengleich");
        assertTrue(!p.text().toLowerCase(java.util.Locale.ROOT).contains("host_1"), "Begriff im Klartext");
        assertTrue(p.text().contains("[[[[BEGRIFF_1]]]]"), "Platzhalter in Platzhalter");
        assertTrue(List.of("HOST_1", "HOST_1", "host_1").equals(werte(funde)), "Fundwerte in Textreihenfolge");
    }
}
