package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Vollstaendigkeit der bekannten Grenzen (Plan geheimnisse-erkennung, T-9; Anforderung AK-52): Das {@code package-info}
 * des Pakets {@code de.skillshield.core.recognizer.geheimnis} enthaelt die Tabelle "Grenze, Test". Dieser Test liest
 * sie aus dem Quelltext und prueft:
 * <ul>
 * <li>G-1 bis G-20 stehen alle in der Tabelle, jede Grenze einmal;</li>
 * <li>jede Zeile nennt einen Test {@code Klasse#methode}, dessen Name mit {@code bekannteGrenze} beginnt, der als
 * Testmethode annotiert ist und dessen Klasse im Testbaum genau einmal vorkommt; kein Test steht in zwei Zeilen;</li>
 * <li>in der Zeile G-n enthaelt der Methodenname {@code _g<n>_};</li>
 * <li>jede Methode {@code bekannteGrenze...} der Geheimnis-Testklassen (alle Klassen unter
 * {@code recognizer/geheimnis} und alle Klassen, deren Name mit {@code Geheimnis} beginnt) steht in der Tabelle oder
 * in {@link #AUSNAHMEN}: dort ist sie einer Tabellenzeile zugeordnet (weiterer Test derselben Grenze oder Gegenstueck
 * fuer Token); die Ausnahmeliste enthaelt keine nicht vorhandene und keine in der Tabelle genannte Methode.</li>
 * </ul>
 * Der Test liest nur Quelltexte unter {@code src}; Meldungen nennen Grenze und Testname, nie einen Wert.
 */
class GeheimnisJavadocTest {

    private static final Path PACKAGE_INFO = Path.of("src", "main", "java", "de", "skillshield", "core", "recognizer",
            "geheimnis", "package-info.java");
    private static final Path TESTBAUM = Path.of("src", "test", "java");

    /** Mindestzahl der Zeilen ohne G-Nummer (Stand T-9: 46 Zeilen, 46 Ausnahmen, 112 Grenzentests). */
    private static final int MIN_ZEILEN_OHNE_NUMMER = 40;

    /**
     * Ausnahmeliste: Methoden {@code Klasse#methode}, die nicht selbst in der Tabelle stehen, auf die Tabellenzeile
     * (erste Zelle), zu deren Grenze sie gehoeren. Begruendung je Eintrag: weiterer Test derselben Grenze (Variante,
     * Teilfall oder Gegenstueck fuer Token), den die Zeile nicht ein zweites Mal nennt; die Zeile nennt den
     * Haupttest.
     */
    static final Map<String, String> AUSNAHMEN = ausnahmen();

    private static Map<String, String> ausnahmen() {
        Map<String, String> m = new LinkedHashMap<>();
        String pg = "PasswortGrenzenTest#bekannteGrenze_";
        String tg = "TokenGrenzenTest#bekannteGrenze_";
        String ts = "TokenSchemaStrengeTest#bekannteGrenze_";
        String vt = "VerbindungTest#bekannteGrenze_";
        // Varianten von G-n im Passwort-Erkenner (weitere Faelle derselben Grenze)
        m.put(pg + "g13_auchInAuszeichnungGiltNurDasErsteWort", "G-13");
        m.put(pg + "g14_auchHinterK2_produktUndBetriebssystemnamenSindFunde", "G-14");
        m.put(pg + "k3k4_fachbegriffMitBindestrichUndBegriffeMitZiffer_sindFunde", "G-14");
        m.put(pg + "k2bisK4_dasKontextwortAlsWertVerbrauchtDenKontext", "G-19");
        m.put(pg + "g8_pwUndPwdAnEinVorwortGeklebt_keinFund", "G-8");
        m.put(pg + "g5_oracleUndKommandozeile_passwortMitSchraegstrichOderAtUndZweiLeerzeichen", "G-5");
        m.put(pg + "odbcWertAusEinemWiederholtenZeichen_gilltAlsMaske", "G-9");
        m.put(pg + "g20_odbcPlatzhalterMitSonderzeichen_istEinFund", "G-20");
        m.put(vt + "g20_odbcPlatzhalterMitSonderzeichen_istEinFund", "G-20");
        // Umgestellt durch oracle-passwortluecke T-2: VerbindungTest#bekannteGrenze_oracleMitAnfuehrungszeichenUmDie-
        // Zeichenfolge_keinFund (G-5) ist kein Grenzentest mehr (die Anfuehrung ist Fund, Positivfall); die Grenzen
        // stehen als B-1 bis B-7 in OraclePasswortGrenzenTest und im Javadoc der Verbindungsregel.
        // Teilfaelle der Grenzen aus den Abnahmen von T-4 bis T-8
        m.put(pg + "auszeichnung_folgeOhneGegenstueckBleibtTeilDesWerts", "Auszeichnung mit einem Zeichen");
        m.put(pg + "anfuehrung_rueckstricheImWertKoennenMitEinemPfadFundZerfallen",
                "T-5 Rueckstrich vor dem Begrenzer");
        m.put(pg + "k2bisK4_wertMitInnerenKontextwortUndK1_vordererTeilBleibtLesbarWieInT4",
                "T-4 Verbinderzeichen im Wert hinter dem Zwischenteil");
        m.put(pg + "s2_wertMitStrichDarin_bestehtDerErsteTeilNicht_bleibtDerWertLesbar",
                "T-5 kompakte Tabelle: Wert mit Strich darin");
        m.put(pg + "odbc_wertUeber256ZeichenOhneAnfuehrung_dieKontextregelGiltWieBisher",
                "T-8 ODBC-Wert ohne Semikolon, ueber 256 Zeichen, naechste Zeile");
        m.put(pg + "odbc_wertAufDerNaechstenZeile_nurDieKontextregelMitUmbruch",
                "T-8 ODBC-Wert ohne Semikolon, ueber 256 Zeichen, naechste Zeile");
        m.put(vt + "odbcWertMitWortenIstEinFund_auchSiehe",
                "T-8 ODBC-Wert ohne Semikolon, ueber 256 Zeichen, naechste Zeile");
        // Token-Gegenstuecke zu G-n und weitere Faelle des Token-Erkenners
        m.put(tg + "g1_tokenOhneKontextwortOderVorDemKontextwort_keinFund", "G-1");
        m.put(tg + "g2_wertNurBuchstabenOderZiffern_keinFund", "G-2");
        m.put(tg + "g7_satzzeichenAmEndeDesWerts_bleibenSichtbar", "G-7");
        m.put(tg + "g9_wertMitVariablenzeichenAmAnfang_keinFund", "G-9");
        m.put(tg + "g13_wertMitLeerzeichen_nurDasErsteWort", "G-13");
        m.put(tg + "g14_bezeichnerHinterIst_gilltAlsToken", "G-14");
        m.put(tg + "g16_kontextwortOhneVerbinderUndWertDirektDahinter_keinFund", "G-16");
        m.put(tg + "g16_praefixAusserhalbDerListe_keinFund_mitKontextwortEinFund", "G-16");
        m.put(tg + "g18_bestehenderFundImWert_dasGeheimnisZerfaelltInStuecke", "G-18");
        m.put(tg + "g18_pemKoerperMitSchraegstrichZeile_zerfaelltInStuecke_keinZeichenFrei", "G-18");
        m.put(tg + "g19_kontextwortInVerworfenemWert_keinFund", "G-19");
        m.put(tg + "g20_platzhalterartigeWerteMitZiffernOderSonderzeichen_sindFunde", "G-20");
        m.put(tg + "zeitstempelAlsWert_keinFund", "ISO-Zeitstempel als Wert");
        m.put(tg + "einzelnerStern_gehoertZumFund", "Auszeichnung mit einem Zeichen");
        m.put(ts + "langerBezeichnerMitZifferDirektHinterDemKontextwort_keinFund", "G-14");
        m.put(ts + "referenzwerteTresorPfadUndRessourcenkennung_sindFunde", "G-14");
        m.put(ts + "itBegriffeMitZifferHinterTokenDoppelpunkt_sindFunde", "G-14");
        // Schema-Formen (T-6)
        String schema = "T-6 Schema-Formen: Bearer und Authorization";
        m.put(tg + "bearerOhneDoppelpunkt_nurWahrscheinlich", schema);
        m.put(tg + "basicUndTokenOhneAuthorization_keineSchemaForm", schema);
        m.put(tg + "wertInDerNaechstenZeileHinterAuthorization_keinFund", schema);
        m.put(tg + "bearerUndAuthorizationNieMitIstTabelleOderElement_keinFund", schema);
        m.put(tg + "langesJwtImElement_nurDieFormSchuetzt_dieElementregelBleibtBeiDer256Grenze",
                "T-6 K4-Wert ueber 256 Zeichen");
        // Formen (T-7)
        m.put(tg + "praefixTokenUnter20ZeichenOderOhneZiffer_keinFund_mitKontextwortEinFund",
                "T-7 Praefix-Token ohne Ziffer");
        m.put(tg + "praefixBezeichnerMitUnterstrich_klassischeGithubPraefixeKeinFund_andereSindFunde",
                "T-7 Bezeichner mit Hersteller-Praefix und Ziffer");
        m.put(tg + "pemInEinerZeileMitMaskiertenZeilenumbruechenOhneEnd_keinFund", "T-7 PEM ohne END-Markierung");
        m.put(tg + "beginZeileMitTextDavorOhneEnd_keinFund", "T-7 PEM ohne END-Markierung");
        m.put(tg + "pemBeginUndEndUeber16KibAuseinander_formZwischenMarkierungenKeinFund",
                "T-7 PEM zwischen Markierungen unter der Schwelle");
        m.put(tg + "pemKoerperOhneSchluesselinhalt_keinFund", "T-7 PEM zwischen Markierungen unter der Schwelle");
        m.put(tg + "jwtMitVierTeilenOderAuslassungszeichen_keinFund", "T-7 JWE und umgebrochenes JWT");
        return m;
    }

    private static String lies(Path pfad) {
        try {
            return Files.readString(pfad, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Die Zeilen der Tabelle: Grenze (erste Zelle) auf Test (zweite Zelle); Zellen duerfen umbrechen. */
    static Map<String, String> tabelle(String quelltext) {
        List<String> zellen = new ArrayList<>();
        StringBuilder zelle = null;
        for (String roh : quelltext.split("\n", -1)) {
            String zeile = roh.trim();
            if (zeile.startsWith("*")) {
                zeile = zeile.substring(1).trim();
            }
            if (zelle == null && zeile.startsWith("<td>")) {
                zelle = new StringBuilder();
                zeile = zeile.substring("<td>".length());
            }
            if (zelle != null) {
                int ende = zeile.indexOf("</td>");
                if (ende >= 0) {
                    zelle.append(zeile, 0, ende);
                    zellen.add(zelle.toString());
                    zelle = null;
                } else {
                    zelle.append(zeile);
                }
            }
        }
        assertEquals(0, zellen.size() % 2, "Zellenzahl der Tabelle ist ungerade");
        Map<String, String> zeilen = new LinkedHashMap<>();
        for (int i = 0; i < zellen.size(); i += 2) {
            assertTrue(zeilen.put(zellen.get(i), zellen.get(i + 1)) == null, "Grenze doppelt: " + zellen.get(i));
        }
        return zeilen;
    }

    /**
     * Die Testmethoden {@code bekannteGrenze...} eines Quelltexts: Eine Methode zaehlt, wenn in den Zeilen direkt
     * davor (nur Annotationen, Kommentare und Leerzeilen) {@code @Test} oder {@code @ParameterizedTest} steht.
     */
    static List<String> testmethoden(String quelle) {
        List<String> namen = new ArrayList<>();
        boolean annotiert = false;
        for (String roh : quelle.split("\n", -1)) {
            String zeile = roh.trim();
            if (zeile.startsWith("@Test") || zeile.startsWith("@ParameterizedTest")) {
                annotiert = true;
                continue;
            }
            if (zeile.isEmpty() || zeile.startsWith("@") || zeile.startsWith("//") || zeile.startsWith("/*")
                    || zeile.startsWith("*")) {
                continue;
            }
            int v = zeile.indexOf("void bekannteGrenze");
            if (annotiert && v >= 0) {
                int ab = v + "void ".length();
                int ende = ab;
                while (ende < zeile.length() && Character.isJavaIdentifierPart(zeile.charAt(ende))) {
                    ende++;
                }
                if (ende < zeile.length() && zeile.charAt(ende) == '(') {
                    namen.add(zeile.substring(ab, ende));
                }
            }
            annotiert = false;
        }
        return namen;
    }

    private static List<Path> testdateien(String klasse) {
        try (Stream<Path> s = Files.walk(TESTBAUM)) {
            return s.filter(p -> p.getFileName().toString().equals(klasse + ".java")).toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Alle Geheimnis-Testklassen: unter {@code recognizer/geheimnis} und mit dem Namensanfang {@code Geheimnis}. */
    private static Map<String, List<String>> geheimnisKlassen() {
        Map<String, List<String>> klassen = new LinkedHashMap<>();
        try (Stream<Path> s = Files.walk(TESTBAUM)) {
            for (Path p : s.filter(Files::isRegularFile).sorted().toList()) {
                String name = p.getFileName().toString();
                boolean imPaket = p.toString().replace('\\', '/').contains("/recognizer/geheimnis/");
                if (name.endsWith(".java") && (imPaket || name.startsWith("Geheimnis"))) {
                    klassen.put(name.substring(0, name.length() - ".java".length()), testmethoden(lies(p)));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return klassen;
    }

    /** Fehlermeldungen der Zuordnung (leer, wenn alles stimmt); keine Meldung nennt einen Wert. */
    static List<String> zuordnungsfehler(Map<String, String> tabelle, Map<String, String> ausnahmen,
            Set<String> vorhanden) {
        List<String> fehler = new ArrayList<>();
        Set<String> inTabelle = new HashSet<>(tabelle.values());
        for (Map.Entry<String, String> e : tabelle.entrySet()) {
            String grenze = e.getKey();
            if (grenze.matches("G-\\d+") && !e.getValue().contains("_g" + grenze.substring(2) + "_")) {
                fehler.add(grenze + ": der Testname enthaelt nicht _g" + grenze.substring(2) + "_");
            }
        }
        for (String methode : vorhanden) {
            if (!inTabelle.contains(methode) && !ausnahmen.containsKey(methode)) {
                fehler.add("weder in der Tabelle noch in der Ausnahmeliste: " + methode);
            }
        }
        for (Map.Entry<String, String> e : ausnahmen.entrySet()) {
            if (!vorhanden.contains(e.getKey())) {
                fehler.add("Ausnahme ohne vorhandenen Test: " + e.getKey());
            }
            if (inTabelle.contains(e.getKey())) {
                fehler.add("Ausnahme steht auch in der Tabelle: " + e.getKey());
            }
            if (!tabelle.containsKey(e.getValue())) {
                fehler.add("Ausnahme zeigt auf eine unbekannte Tabellenzeile: " + e.getValue());
            }
        }
        return fehler;
    }

    @Test
    void tabelle_nenntG1BisG20_jedeGrenzeEinmal() {
        Map<String, String> zeilen = tabelle(lies(PACKAGE_INFO));
        for (int n = 1; n <= 20; n++) {
            assertTrue(zeilen.containsKey("G-" + n), "G-" + n + " fehlt in der Tabelle");
        }
        long ohneNummer = zeilen.keySet().stream().filter(k -> !k.startsWith("G-")).count();
        assertTrue(ohneNummer >= MIN_ZEILEN_OHNE_NUMMER, "zu wenige Zeilen ohne G-Nummer: " + ohneNummer);
    }

    @Test
    void jedeZeile_nenntEinenVorhandenenTestMitNamenBekannteGrenze() {
        Map<String, String> zeilen = tabelle(lies(PACKAGE_INFO));
        Set<String> genannt = new HashSet<>();
        for (Map.Entry<String, String> e : zeilen.entrySet()) {
            String grenze = e.getKey();
            String ref = e.getValue();
            int raute = ref.indexOf('#');
            assertTrue(raute > 0, grenze + ": Verweis ohne Klasse#methode");
            String klasse = ref.substring(0, raute);
            String methode = ref.substring(raute + 1);
            assertTrue(methode.startsWith("bekannteGrenze"), grenze + ": Testname beginnt nicht mit bekannteGrenze");
            assertTrue(genannt.add(ref), grenze + ": derselbe Test steht in zwei Zeilen");
            List<Path> dateien = testdateien(klasse);
            assertEquals(1, dateien.size(), grenze + ": Testklasse " + klasse + " nicht eindeutig gefunden");
            assertTrue(testmethoden(lies(dateien.get(0))).contains(methode),
                    grenze + ": " + ref + " ist keine vorhandene Testmethode");
        }
    }

    @Test
    void jederGrenzenTestDerGeheimnisKlassen_stehtInDerTabelle_oderInDerAusnahmeliste() {
        Map<String, String> tabelle = tabelle(lies(PACKAGE_INFO));
        Set<String> vorhanden = new LinkedHashSet<>();
        for (Map.Entry<String, List<String>> e : geheimnisKlassen().entrySet()) {
            for (String methode : e.getValue()) {
                assertTrue(vorhanden.add(e.getKey() + "#" + methode), "Methodenname doppelt: " + methode);
            }
        }
        assertTrue(vorhanden.size() >= 100, "zu wenige Grenzentests gefunden: " + vorhanden.size());
        assertEquals(List.of(), zuordnungsfehler(tabelle, AUSNAHMEN, vorhanden));
        assertEquals(vorhanden.size(), new HashSet<>(tabelle.values()).size() + AUSNAHMEN.size(),
                "Tabelle und Ausnahmeliste decken genau die vorhandenen Grenzentests");
    }

    // ------------------------------------------------------------------ Gegenproben

    @Test
    void gegenprobe_einUnzugeordneterGrenzentest_wirdGemeldet() {
        Map<String, String> tabelle = Map.of("G-1", "A#bekannteGrenze_g1_x");
        Set<String> vorhanden = Set.of("A#bekannteGrenze_g1_x", "A#bekannteGrenze_g1_y");
        assertEquals(1, zuordnungsfehler(tabelle, Map.of(), vorhanden).size());
        assertEquals(List.of(), zuordnungsfehler(tabelle, Map.of("A#bekannteGrenze_g1_y", "G-1"), vorhanden));
    }

    @Test
    void gegenprobe_falscheGNummerImTestnamen_wirdGemeldet() {
        Map<String, String> tabelle = Map.of("G-2", "A#bekannteGrenze_g3_x");
        List<String> fehler = zuordnungsfehler(tabelle, Map.of(), Set.of("A#bekannteGrenze_g3_x"));
        assertEquals(1, fehler.size());
        assertTrue(fehler.get(0).contains("_g2_"));
        // g1 ist nicht g10
        assertEquals(1, zuordnungsfehler(Map.of("G-1", "A#bekannteGrenze_g10_x"), Map.of(),
                Set.of("A#bekannteGrenze_g10_x")).size());
    }

    @Test
    void gegenprobe_unbrauchbareAusnahmen_werdenGemeldet() {
        Map<String, String> tabelle = Map.of("G-1", "A#bekannteGrenze_g1_x");
        Set<String> vorhanden = Set.of("A#bekannteGrenze_g1_x");
        // Ausnahme ohne vorhandenen Test, in der Tabelle genannt, mit unbekannter Zeile
        assertEquals(1, zuordnungsfehler(tabelle, Map.of("A#bekannteGrenze_weg", "G-1"), vorhanden).size());
        assertEquals(1, zuordnungsfehler(tabelle, Map.of("A#bekannteGrenze_g1_x", "G-1"), vorhanden).size());
        Set<String> mehr = Set.of("A#bekannteGrenze_g1_x", "A#bekannteGrenze_z");
        assertEquals(1, zuordnungsfehler(tabelle, Map.of("A#bekannteGrenze_z", "G-9"), mehr).size());
    }

    @Test
    void parser_liestUmbrocheneZellenUndLehnetUngeradeZellenAb() {
        String quelle = " * <td>G-1</td>\n * <td>A#bekannteGrenze_\n * x</td>\n";
        assertEquals(Map.of("G-1", "A#bekannteGrenze_x"), tabelle(quelle));
        assertThrows(AssertionError.class, () -> tabelle(" * <td>G-1</td>\n"));
    }

    @Test
    void testmethoden_erkenntAnnotationDirektDavor_auchMitKommentarUndWeitererAnnotation() {
        String quelle = String.join("\n",
                "    @Test",
                "    void bekannteGrenze_a() {",
                "    }",
                "    /** Kommentar */",
                "    @ParameterizedTest(name = \"x\")",
                "    @MethodSource(\"y\")",
                "    void bekannteGrenze_b(String s) {",
                "    }",
                "    void bekannteGrenze_ohneAnnotation() {",
                "    }",
                "    @Test",
                "    void anderer() {",
                "    }",
                "    void bekannteGrenze_nachAnderer() {",
                "    }");
        assertEquals(List.of("bekannteGrenze_a", "bekannteGrenze_b"), testmethoden(quelle));
    }
}
