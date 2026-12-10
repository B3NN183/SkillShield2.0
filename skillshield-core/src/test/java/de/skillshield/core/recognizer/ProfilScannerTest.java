package de.skillshield.core.recognizer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.profil.ProfilLeser;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.reidentify.Reidentifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * {@link ProfilScanner} (profil-grundlage T-4; Plan 1.2; AK-34 bis AK-38, AK-57 (Kern), AK-54 Kapselung): Lueckenregel,
 * Kapselung, {@code recognizers()}, Schutzgarantie ueber alle Kandidaten und die bekannten Grenzen G-6 und G-15 als
 * Tests {@code bekannteGrenze...}. Die Lueckenfaelle laufen mit kuenstlichen Erkennern auf einem Text ohne Ziffern;
 * die Faelle mit echten Erkennern nutzen erfundene Namen. Meldungen nennen nur Fall-IDs und Zahlen, nie Text oder
 * Profilinhalt. Die Marke {@code ProfilMarke7Q} steht nur im Testcode (Plan 6.1).
 */
class ProfilScannerTest {

    private static final String MARKE = "ProfilMarke7Q";
    private static final String KOPF = "profil-version = 1\nprofil-name = Beispiel-KV\n";
    private static final Set<String> EINGEBAUT = Set.of("PFAD", "EMAIL", "IP", "URL", "IK", "LANR", "KVNR", "BSNR",
            "PASSWORT", "TOKEN", "TEXT");

    /** Text ohne Ziffern fuer die kuenstlichen Faelle; es zaehlen nur die Positionen. */
    private static final String T = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";

    private static final FindingType HOST = new FindingType("HOST");
    private static final String Q_BESTAND = "kuenstlich-bestand";
    private static final String Q_PROFIL = "profil-wort";

    // ------------------------------------------------------------------ Hilfen

    private static ProfilZustand zustand(String... zeilen) {
        ProfilZustand z = ProfilLeser.lesen((KOPF + String.join("\n", zeilen) + "\n")
                .getBytes(StandardCharsets.UTF_8), "ab".repeat(32));
        assertEquals(ProfilZustand.Art.GELADEN, z.art(), "Testprofil laedt nicht");
        return z;
    }

    private static ProfilScanner scanner(String... zeilen) {
        return new ProfilScanner(TextScanner.standard(), zustand(zeilen).erkenner());
    }

    private static ProfilScanner scannerA() {
        return scanner("[PROGRAMM]", "anzeige = Programm", "stufe = sicher", "wort = ArvisPro");
    }

    private static Finding f(FindingType typ, int von, int bis, double konfidenz, String quelle) {
        return new Finding(typ, T.substring(von, bis), von, bis, konfidenz, quelle);
    }

    private static Finding bestand(int von, int bis) {
        return f(FindingType.EMAIL, von, bis, 0.95, Q_BESTAND);
    }

    private static Finding profil(int von, int bis) {
        return f(HOST, von, bis, 0.80, Q_PROFIL);
    }

    private static Recognizer fest(Finding... funde) {
        List<Finding> liste = List.of(funde);
        return text -> liste;
    }

    private static ProfilScanner kuenstlich(Finding bestand, Finding... kandidaten) {
        return new ProfilScanner(new TextScanner(List.of(fest(bestand))), fest(kandidaten));
    }

    private static String beschreibe(Finding f) {
        return f.type().name() + "[" + f.start() + "," + f.end() + ")" + f.confidence() + ":" + f.source();
    }

    private static List<String> beschreibe(List<Finding> funde) {
        List<String> liste = new ArrayList<>();
        funde.forEach(f -> liste.add(beschreibe(f)));
        return liste;
    }

    private static BitSet abdeckung(List<Finding> funde) {
        BitSet bits = new BitSet();
        funde.forEach(f -> bits.set(f.start(), f.end()));
        return bits;
    }

    // ------------------------------------------------------------------ Lueckenregel (Plan 1.2)

    @Test
    void lueckenregel_kandidatTeilweiseImBestand_nurDerTeilAusserhalbBleibtMitProfilfeldern() {
        List<Finding> ergebnis = kuenstlich(bestand(5, 10), profil(8, 14)).scan(T);
        assertEquals(List.of(bestand(5, 10), f(HOST, 10, 14, 0.80, Q_PROFIL)), ergebnis, "Teilueberlappung hinten");
        List<Finding> vorn = kuenstlich(bestand(5, 10), profil(2, 7)).scan(T);
        assertEquals(List.of(f(HOST, 2, 5, 0.80, Q_PROFIL), bestand(5, 10)), vorn, "Teilueberlappung vorn");
    }

    @Test
    void lueckenregel_kandidatGanzImBestand_entfaellt_bestandBleibtGleich() {
        assertEquals(List.of(bestand(5, 10)), kuenstlich(bestand(5, 10), profil(6, 9)).scan(T), "ganz innen");
        assertEquals(List.of(bestand(5, 10)), kuenstlich(bestand(5, 10), profil(5, 10)).scan(T), "gleicher Bereich");
    }

    @Test
    void lueckenregel_kandidatUmschliesstBestand_zweiStuecke() {
        List<Finding> ergebnis = kuenstlich(bestand(5, 10), profil(2, 14)).scan(T);
        assertEquals(List.of(f(HOST, 2, 5, 0.80, Q_PROFIL), bestand(5, 10), f(HOST, 10, 14, 0.80, Q_PROFIL)),
                ergebnis, "zwei Stuecke");
    }

    @Test
    void lueckenregel_kandidatAusserhalb_bleibtUnveraendert_reihenfolgeEgal() {
        Finding a = profil(20, 25);
        Finding b = profil(30, 34);
        List<Finding> erwartet = List.of(bestand(5, 10), a, b);
        assertEquals(erwartet, kuenstlich(bestand(5, 10), a, b).scan(T), "Reihenfolge 1");
        assertEquals(erwartet, kuenstlich(bestand(5, 10), b, a).scan(T), "Reihenfolge 2");
    }

    @Test
    void lueckenregel_ohneKandidaten_ergebnisIstDerStandardScan() {
        TextScanner basis = new TextScanner(List.of(fest(bestand(5, 10))));
        ProfilScanner s = new ProfilScanner(basis, fest());
        assertEquals(basis.scan(T), s.scan(T));
        assertEquals(List.of(bestand(5, 10)), s.scan(T));
    }

    @Test
    void lueckenregel_gleicherBereichMitBestand_profilTypWirdNieZumBestandstyp() {
        // gleicher Bereich, hoehere Konfidenz des Profils: der Bestand bleibt, der Kandidat entfaellt
        Finding stark = f(HOST, 5, 10, 0.99, Q_PROFIL);
        assertEquals(List.of(bestand(5, 10)), kuenstlich(bestand(5, 10), stark).scan(T), "Bestand bleibt");
    }

    // ------------------------------------------------------------------ recognizers() (AK-57)

    @Test
    void recognizers_basisListeUnveraendertDahinterDerProfilErkenner() {
        TextScanner basis = TextScanner.standard();
        Recognizer profil = zustand("[A]", "wort = Beispielwort").erkenner();
        ProfilScanner s = new ProfilScanner(basis, profil);
        List<Recognizer> liste = s.recognizers();
        assertEquals(basis.recognizers().size() + 1, liste.size(), "Zahl");
        for (int i = 0; i < basis.recognizers().size(); i++) {
            assertTrue(basis.recognizers().get(i) == liste.get(i), "Index " + i + " unveraendert");
        }
        assertTrue(liste.get(liste.size() - 1) == profil, "Profil-Erkenner zuletzt");
        assertThrows(UnsupportedOperationException.class, () -> liste.add(profil));
        // Umgestellt durch server-hosts-erkennung T-3: alte Erwartung: Standard hat zehn Erkenner; neue Erwartung:
        // elf (dahinter der Ipv6Recognizer)
        // Umgestellt durch server-hosts-erkennung T-4: alte Erwartung: Standard hat elf Erkenner; neue Erwartung:
        // zwoelf (dahinter der ServerRecognizer)
        // Umgestellt durch telefonnummern-erkennung T-3: alte Erwartung: Standard hat zwoelf Erkenner; neue
        // Erwartung: dreizehn (dahinter der TelefonRecognizer)
        // Umgestellt durch personennamen-erkennung T-3: alte Erwartung: Standard hat dreizehn Erkenner; neue
        // Erwartung: vierzehn (dahinter der NameRecognizer, Index 13)
        assertEquals(14, basis.recognizers().size(), "Standard hat vierzehn Erkenner");
    }

    // ------------------------------------------------------------------ ohne Profil

    @Test
    void ohneKandidaten_gleichTextScannerStandard_auchBeiBestandstexten() {
        TextScanner standard = TextScanner.standard();
        ProfilScanner leer = new ProfilScanner(standard, text -> List.of());
        String[] texte = {"", "Kein Fund hier.", "Mail a@kv-beispiel.example und 192.0.2.47",
            "Pfad C:\\Temp\\x.log und /var/log/a.log", "Passwort: Sommer2026! ok", "https://wiki.kvbsp.local/x"};
        for (int i = 0; i < texte.length; i++) {
            assertEquals(standard.scan(texte[i]), leer.scan(texte[i]), "Text " + i);
        }
    }

    // ------------------------------------------------------------------ Kapselung (AK-54)

    @Test
    void kapselung_runtimeExceptionWirdOhneInhaltGekapselt() {
        ProfilScanner s = new ProfilScanner(TextScanner.standard(), text -> {
            throw new IllegalArgumentException(MARKE + " " + text);
        });
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> s.scan("Text " + MARKE));
        // Umgestellt durch server-hosts-erkennung T-3: alter Index 10, neu 11 (der Profil-Erkenner steht hinter den
        // jetzt elf Standard-Erkennern)
        // Umgestellt durch server-hosts-erkennung T-4: alter Index 11, neu 12 (der Profil-Erkenner steht hinter den
        // jetzt zwoelf Standard-Erkennern)
        // Umgestellt durch telefonnummern-erkennung T-3: alter Index 12, neu 13 (der Profil-Erkenner steht hinter den
        // jetzt dreizehn Standard-Erkennern)
        // Umgestellt durch personennamen-erkennung T-3: alter Index 13, neu 14 (der Profil-Erkenner steht hinter den
        // jetzt vierzehn Standard-Erkennern)
        assertEquals("Erkenner an Index 14 fehlgeschlagen: java.lang.IllegalArgumentException", e.getMessage());
        assertEquals(null, e.getCause(), "keine Ursache");
        assertEquals(0, e.getSuppressed().length, "keine unterdrueckten Ausnahmen");
        assertFalse(e.toString().contains(MARKE), "Marke in toString");
    }

    @Test
    void kapselung_errorWirdNichtGekapselt() {
        ProfilScanner s = new ProfilScanner(TextScanner.standard(), text -> {
            throw new AssertionError("Zustand der JVM");
        });
        assertThrows(AssertionError.class, () -> s.scan("x"));
    }

    @Test
    void kapselung_nullUndFalscheFundeWerdenAbgelehnt_ohneFundwertInDerMeldung() {
        TextScanner basis = TextScanner.standard();
        NullPointerException n1 = assertThrows(NullPointerException.class,
                () -> new ProfilScanner(basis, text -> null).scan("abc"));
        assertEquals("Erkenner lieferte null", n1.getMessage());
        NullPointerException n2 = assertThrows(NullPointerException.class,
                () -> new ProfilScanner(basis, text -> Collections.singletonList(null)).scan("abc"));
        assertEquals("Erkenner lieferte null-Element", n2.getMessage());
        Finding falsch = new Finding(HOST, MARKE, 0, MARKE.length(), 0.8, Q_PROFIL);
        IllegalStateException i1 = assertThrows(IllegalStateException.class,
                () -> new ProfilScanner(basis, text -> List.of(falsch)).scan("abc def ghi jkl mno"));
        assertEquals("Erkenner lieferte einen Fund, der nicht zum Text passt", i1.getMessage());
        Finding ueberEnde = new Finding(HOST, "bc", 2, 4, 0.8, Q_PROFIL);
        assertThrows(IllegalStateException.class,
                () -> new ProfilScanner(basis, text -> List.of(ueberEnde)).scan("abc"));
    }

    @Test
    void nullArgumenteMitFesterMeldung() {
        TextScanner basis = TextScanner.standard();
        assertEquals("basis", assertThrows(NullPointerException.class,
                () -> new ProfilScanner(null, text -> List.of())).getMessage());
        assertEquals("profil", assertThrows(NullPointerException.class,
                () -> new ProfilScanner(basis, null)).getMessage());
        assertEquals("text", assertThrows(NullPointerException.class, () -> scannerA().scan(null)).getMessage());
    }

    @Test
    void marke_inKeinerAusgabeDesScanners() {
        ProfilScanner s = scanner("[MARKE]", "wort = " + MARKE);
        String text = "x " + MARKE + " y";
        List<Finding> funde = s.scan(text);
        assertEquals(1, funde.size(), "Fund");
        assertFalse(s.toString().contains(MARKE), "ProfilScanner.toString");
        assertFalse(funde.get(0).toString().contains(MARKE), "Finding.toString");
        // Umgestellt durch server-hosts-erkennung T-3: alter Wert 11, neu 12 (elf Standard-Erkenner plus Profil)
        // Umgestellt durch server-hosts-erkennung T-4: alter Wert 12, neu 13 (zwoelf Standard-Erkenner plus Profil)
        // Umgestellt durch telefonnummern-erkennung T-3: alter Wert 13, neu 14 (dreizehn Standard-Erkenner plus Profil)
        // Umgestellt durch personennamen-erkennung T-3: alter Wert 14, neu 15 (vierzehn Standard-Erkenner plus Profil)
        assertEquals("ProfilScanner[erkenner=15]", s.toString());
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        assertFalse(p.text().contains(MARKE), "pseudonymisierter Text");
    }

    // ------------------------------------------------------------------ AK-36: Wort in einem eingebauten Fund

    @Test
    void ak36_wortInEingebautemFund_eingebauterFundUnveraendert_keinProfilFund() {
        ProfilScanner s = scannerA();
        String[] texte = {"D:\\Apps\\ArvisPro\\logs\\export.log", "https://wiki.kvbsp.local/ArvisPro",
            "arvis@ArvisPro.example"};
        for (int i = 0; i < texte.length; i++) {
            List<Finding> alt = TextScanner.standard().scan(texte[i]);
            List<Finding> neu = s.scan(texte[i]);
            assertEquals(1, alt.size(), "AK-36 ein Fund ohne Profil " + i);
            assertEquals(texte[i].length(), alt.get(0).end() - alt.get(0).start(), "ganzer Text " + i);
            assertEquals(alt, neu, "AK-36 Fundliste gleich " + i);
        }
    }

    // ------------------------------------------------------------------ AK-37: Teilueberlappung (gemessen)

    /**
     * AK-37: Der eingebaute Fund bleibt feldgleich, jede heute geschuetzte Position bleibt geschuetzt; der Teil des
     * Profilworts ausserhalb bleibt als Stueck mit Profiltyp, Profilquelle und Stufe. Gemessene Ergebnisse stehen im
     * Abnahmebericht.
     */
    @Test
    void ak37_teilueberlappung_eingebautBleibt_teilAusserhalbMitProfilfeldern() {
        ProfilScanner s = scanner("[PROGRAMM]", "stufe = sicher", "praefix = ArvisPro-", "praefix = 47-");
        // Fall a: Das Profilwort ArvisPro-192 endet in der IP-Adresse, die IP beginnt mitten im Wortlauf
        String a = "Host ArvisPro-192.0.2.47 erreichbar";
        List<Finding> altA = TextScanner.standard().scan(a);
        List<Finding> neuA = s.scan(a);
        assertEquals(List.of("IP[14,24)0.85:ipv4"), beschreibe(altA), "Fall a ohne Profil");
        assertEquals(List.of("PROGRAMM[5,14)0.95:profil-praefix", "IP[14,24)0.85:ipv4"), beschreibe(neuA),
                "Fall a mit Profil");
        assertTrue(neuA.contains(altA.get(0)), "Fall a: IP-Fund feldgleich");
        // Fall b: Das Profilwort 47-ArvisPro beginnt am Ende der IP-Adresse
        String b = "Host 192.0.2.47-ArvisPro erreichbar";
        List<Finding> altB = TextScanner.standard().scan(b);
        List<Finding> neuB = s.scan(b);
        assertEquals(List.of("IP[5,15)0.85:ipv4"), beschreibe(altB), "Fall b ohne Profil");
        assertEquals(List.of("IP[5,15)0.85:ipv4", "PROGRAMM[15,24)0.95:profil-praefix"), beschreibe(neuB),
                "Fall b mit Profil");
        assertTrue(neuB.contains(altB.get(0)), "Fall b: IP-Fund feldgleich");
        for (String text : List.of(a, b)) {
            BitSet alt = abdeckung(TextScanner.standard().scan(text));
            BitSet neu = abdeckung(s.scan(text));
            BitSet ohneAlt = (BitSet) alt.clone();
            ohneAlt.andNot(neu);
            assertTrue(ohneAlt.isEmpty(), "heute geschuetzte Positionen bleiben geschuetzt");
        }
    }

    // ------------------------------------------------------------------ AK-38: Profil kann nicht senken

    @Test
    void ak38_passwortFundMitUndOhneProfilUnveraendert() {
        String text = "Passwort: Sommer2026! wurde gesetzt";
        List<Finding> alt = TextScanner.standard().scan(text);
        assertEquals(List.of("PASSWORT[10,21)0.95:passwort-kontext"), beschreibe(alt), "ohne Profil");
        assertEquals(alt, scannerA().scan(text), "mit Profil A");
        // auch wenn ein Profilwort im Passwort steht: der PASSWORT-Fund bleibt, der Kandidat entfaellt
        assertEquals(alt, scanner("[WORT]", "wort = Sommer2026").scan(text), "Profilwort im Passwort");
    }

    @Test
    void ak38_profilFundNebenGeheimnisOderKvFund_dieAndernBleibenGleich() {
        ProfilScanner s = scanner("[PROGRAMM]", "stufe = sicher", "wort = ArvisPro");
        String text = "ArvisPro meldet Passwort: Sommer2026! an 192.0.2.47";
        List<Finding> alt = TextScanner.standard().scan(text);
        List<Finding> neu = s.scan(text);
        assertEquals(alt.size() + 1, neu.size(), "genau ein zusaetzlicher Fund");
        for (Finding g : alt) {
            assertTrue(neu.contains(g), "bisheriger Fund feldgleich " + g.source());
        }
    }

    // ------------------------------------------------------------------ bekannte Grenzen G-6 und G-15

    /** G-6: Ein Wort innerhalb eines eingebauten Fundes geht darin auf; es hat dort keinen eigenen Platzhalter. */
    @Test
    void bekannteGrenze_G6_wortImEingebautenFundHatKeinenEigenenPlatzhalter() {
        String text = "Logs unter D:\\Apps\\ArvisPro\\logs\\export.log gelesen";
        List<Finding> funde = scannerA().scan(text);
        assertEquals(1, funde.size(), "nur der Pfad-Fund");
        assertEquals("PFAD", funde.get(0).type().name());
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        assertEquals("Logs unter [[PFAD_1]] gelesen", p.text());
        assertFalse(p.text().contains("PROGRAMM"), "kein eigener Platzhalter");
        // ein freies Vorkommen daneben wird ersetzt
        String zwei = "ArvisPro schreibt nach D:\\Apps\\ArvisPro\\logs\\export.log";
        PseudonymizationResult q = new Pseudonymizer().pseudonymize(zwei, scannerA().scan(zwei));
        assertEquals("[[PROGRAMM_1]] schreibt nach [[PFAD_2]]", q.text());
    }

    /** G-15: Ein Profilwort, das einen eingebauten Fund nur teilweise ueberlappt, wird nur ausserhalb ersetzt. */
    @Test
    void bekannteGrenze_G15_teilueberlappungErsetztNurDenTeilAusserhalb() {
        ProfilScanner s = scanner("[PROGRAMM]", "stufe = sicher", "praefix = ArvisPro-");
        String text = "Host ArvisPro-192.0.2.47 erreichbar";
        List<Finding> funde = s.scan(text);
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        assertEquals("Host [[PROGRAMM_1]][[IP_2]] erreichbar", p.text());
        assertEquals(text, new Reidentifier().restore(p.text(), p.mapping()).text(), "Roundtrip");
        assertEquals("ArvisPro-", funde.get(0).originalValue(), "Teilstueck ungekuerzt");
    }

    // ------------------------------------------------------------------ Schutzgarantie ueber alle Kandidaten

    private static final String[] BLOECKE = {"ArvisPro", "svc_abr", "GG-ABR-Lesen", "srv-app07", "SRV-X",
        "ABR_STAGE", "Schema", "Tabelle", "T_EXPORT", "dbsrv-ora01.kvbsp.local", "D:\\Apps\\ArvisPro\\logs\\x.log",
        "\\\\srv-fs02.kvbsp.local\\Abrechnung\\Q3", "/var/log/arvis/batch.log", "https://wiki.kvbsp.local/ArvisPro",
        "arvis@ArvisPro.example", "svc_abr@kv-beispiel.example", "192.0.2.47", "Passwort: Sommer2026!", "Passwort",
        "ArvisPro-192.0.2.47", "47-ArvisPro", "Sommer2026", "arvis", "Version 4.2", "Ticket #48213", "CHG0012345",
        "ArvisPro-Server", "x", "und", "Dienst", "Benutzer", "-", "--", "_", "svc_", "GG-", "kvbsp"};
    private static final String[] TRENNER = {" ", " ", " ", ", ", "; ", ": ", "\n", "\r\n", "\t", ".", "", "(", ")",
        "\"", "'", " - ", "/", "\\", ":", "="};

    private static String zufallsText(Random r) {
        StringBuilder b = new StringBuilder();
        int n = 1 + r.nextInt(12);
        for (int i = 0; i < n; i++) {
            b.append(BLOECKE[r.nextInt(BLOECKE.length)]);
            b.append(TRENNER[r.nextInt(TRENNER.length)]);
            if (r.nextInt(25) == 0) {
                b.appendCodePoint(0x1F600);
            }
        }
        return b.toString();
    }

    @Test
    void schutzgarantie_ueberAlleKandidaten_eigenschaftenAbDBeiZufallstexten() {
        ProfilScanner s = scanner("[PROGRAMM]", "stufe = sicher", "wort = ArvisPro", "[KONTO]", "praefix = svc_",
                "[GRUPPE]", "stufe = sicher", "praefix = GG-", "[HOST]", "schreibweise = egal", "praefix = srv-",
                "praefix = dbsrv-", "[SCHEMA]", "kontext = Schema", "schreibweise = gross", "wort = ABR_STAGE",
                "[TABELLE]", "kontext = Tabelle, View", "schreibweise = gross", "praefix = T_", "[SONST]",
                "stufe = fraglich", "praefix = ArvisPro-", "praefix = 47-", "wort = Sommer2026", "wort = arvis");
        TextScanner standard = TextScanner.standard();
        Random zufall = new Random(20261201L);
        int zusatz = 0;
        for (int i = 0; i < 3000; i++) {
            String text = zufallsText(zufall);
            List<Finding> alt = standard.scan(text);
            List<Finding> neu = s.scan(text);
            String id = "Text " + i;
            // gut geformt: aufsteigend, ueberlappungsfrei, Teilstring-Invariante
            int ende = 0;
            for (Finding g : neu) {
                assertTrue(g.start() >= ende && text.substring(g.start(), g.end()).equals(g.originalValue()), id);
                ende = g.end();
            }
            // (a) jeder Fund von alt steht feldgleich im Ergebnis
            for (Finding g : alt) {
                assertTrue(neu.contains(g), id + " (a)");
            }
            // (b) jeder weitere Fund hat einen Profiltyp und ueberlappt keinen Fund von alt
            BitSet belegt = abdeckung(alt);
            for (Finding g : neu) {
                if (!alt.contains(g)) {
                    zusatz++;
                    assertFalse(EINGEBAUT.contains(g.type().name()), id + " (b) Typ");
                    assertTrue(g.source().startsWith("profil-"), id + " (b) Quelle");
                    assertFalse(belegt.intersects(abdeckung(List.of(g))), id + " (b) Ueberlappung");
                }
            }
            // (c) Abdeckung neu = Abdeckung alt + Positionen der Profil-Kandidaten
            BitSet soll = abdeckung(alt);
            soll.or(abdeckung(s.recognizers().get(s.recognizers().size() - 1).detect(text)));
            assertEquals(soll, abdeckung(neu), id + " (c)");
            // Schutzgarantie: jede Position jedes Kandidaten eines nicht nachrangigen Erkenners ist abgedeckt
            BitSet geschuetzt = abdeckung(neu);
            for (Recognizer r : s.recognizers()) {
                if (r.nachrangig()) {
                    continue;
                }
                BitSet kandidat = abdeckung(r.detect(text));
                kandidat.andNot(geschuetzt);
                assertTrue(kandidat.isEmpty(), id + " Schutzgarantie");
            }
            // Roundtrip
            PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, neu);
            assertEquals(text, new Reidentifier().restore(p.text(), p.mapping()).text(), id + " Roundtrip");
        }
        assertTrue(zusatz > 500, "zu wenige Profil-Funde im Lauf: " + zusatz);
    }

    @Test
    void ergebnisUnabhaengigVonDerReihenfolgeDerKandidaten() {
        ProfilZustand z = zustand("[PROGRAMM]", "wort = ArvisPro", "[KONTO]", "praefix = svc_");
        Recognizer erk = z.erkenner();
        Recognizer umgekehrt = text -> {
            List<Finding> liste = new ArrayList<>(erk.detect(text));
            Collections.reverse(liste);
            return liste;
        };
        ProfilScanner vor = new ProfilScanner(TextScanner.standard(), erk);
        ProfilScanner zurueck = new ProfilScanner(TextScanner.standard(), umgekehrt);
        Random zufall = new Random(20261202L);
        for (int i = 0; i < 500; i++) {
            String text = zufallsText(zufall);
            assertEquals(vor.scan(text), zurueck.scan(text), "Text " + i);
        }
    }
}
