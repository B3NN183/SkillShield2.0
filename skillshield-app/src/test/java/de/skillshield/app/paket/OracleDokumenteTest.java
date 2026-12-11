package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.ui.logik.Texte;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Die Dokumente zum Feature oracle-passwortluecke (Plan T-3; AK-29 bis AK-32): {@code erste-schritte.md} Punkt 4
 * nennt das Oracle-Passwort nicht mehr als Luecke; README, {@code docs/betrieb/}, {@code Plan.md} und die Konstanten
 * von {@link Texte} enthalten nicht mehr "drei oder mehr Optionen" im Sinn der alten Luecke; der Punkt "Oracle-Aufrufe"
 * der Profil-Anleitung nennt die Grenzen B-1 bis B-16 (B-8 als offene Schutzluecke, B-9 als Fehlalarm; B-11 bis B-16
 * aus dem Durchlauf 2), sagt, dass die Liste nicht vollstaendig sein muss, und jedes
 * Beispiel dieses Punktes verhaelt sich beim Scan mit {@code TextScanner.standard()} wie beschrieben (Pruefung mit
 * {@link ErsteSchritteBeispielTest}: zeichengleich, dazu je Grenze die Aussage). Die Belege fuer die uebrigen Aussagen
 * (Verhalten der Regel) stehen in {@code OraclePasswortGrenzenTest} im Core-Modul. Alle Werte sind erfunden; Meldungen
 * nennen nur Zeilennummern und Kennungen, nie einen Text.
 */
class OracleDokumenteTest {

    private static final Path README = Path.of("..", "README.md");
    private static final Path PLAN = Path.of("..", "Plan.md");
    private static final Path BETRIEB = Path.of("..", "docs", "betrieb");
    private static final Path PROFIL = BETRIEB.resolve("profil-anleitung.md");

    /** Aussagen der alten Luecke (klein geschrieben, Leerraum gleich), die nirgends mehr stehen duerfen (AK-31). */
    static final List<String> ALTE_LUECKE = List.of("drei oder mehr optionen", "3 oder mehr optionen",
            "mindestens drei optionen");

    private static String lesen(Path datei) throws IOException {
        assertTrue(Files.isRegularFile(datei), "Datei fehlt: " + datei.getFileName());
        return Files.readString(datei, StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    /** Die gefundenen Aussagen der alten Luecke im Text (leer, wenn keine vorkommt). */
    static List<String> alteLuecke(String text) {
        String t = ErsteSchritteTest.ascii(text).replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
        List<String> treffer = new ArrayList<>();
        for (String alt : ALTE_LUECKE) {
            if (t.contains(alt)) {
                treffer.add(alt);
            }
        }
        return treffer;
    }

    /** Der Punkt "Oracle-Aufrufe" der Profil-Anleitung bis zum Beispielprofil dahinter. */
    static String oraclePunkt(String profil) {
        String ende = "Beispielprofil f" + (char) 0xFC + "r die Ratschl" + (char) 0xE4 + "ge";
        return DokumenteWiderspruchsfreiTest.ab(profil, "- **Oracle-Aufrufe", ende);
    }

    /** Teilt den Punkt in die Einleitung (Schluessel 0) und je Grenze (Schluessel n fuer B-n). */
    static Map<Integer, String> grenzen(String punkt) {
        Map<Integer, String> aus = new TreeMap<>();
        Matcher m = Pattern.compile("(?m)^ {2}- \\*\\*B-(\\d+)\\b").matcher(punkt);
        int vorher = -1;
        int nummer = 0;
        while (m.find()) {
            aus.put(nummer, punkt.substring(Math.max(vorher, 0), m.start()));
            vorher = m.start();
            nummer = Integer.parseInt(m.group(1));
        }
        if (vorher >= 0) {
            aus.put(nummer, punkt.substring(vorher));
        }
        return aus;
    }

    private static List<ErsteSchritteBeispielTest.Beispiel> beispiele(String text) {
        return ErsteSchritteBeispielTest.beispiele(text);
    }

    // ------------------------------------------------------------------ AK-31: keine alte Luecke mehr

    @Test
    void keineDateiNenntDieAlteLuecke_readmeBetriebPlanUndTexte() throws IOException {
        List<Path> dateien = new ArrayList<>(List.of(README, PLAN));
        try (Stream<Path> baum = Files.walk(BETRIEB)) {
            baum.filter(Files::isRegularFile).forEach(dateien::add);
        }
        assertTrue(dateien.size() >= 7, "Zahl der gelesenen Dateien: " + dateien.size());
        for (Path datei : dateien) {
            assertEquals(List.of(), alteLuecke(lesen(datei)), "alte Aussage in " + datei.getFileName());
        }
        int konstanten = 0;
        for (Field feld : Texte.class.getDeclaredFields()) {
            if (Modifier.isStatic(feld.getModifiers()) && Modifier.isPublic(feld.getModifiers())
                    && feld.getType() == String.class) {
                assertEquals(List.of(), alteLuecke((String) feldWert(feld)), "alte Aussage in Texte." + feld.getName());
                konstanten++;
            }
        }
        assertTrue(konstanten >= 50, "Zahl der Konstanten von Texte: " + konstanten);
    }

    private static Object feldWert(Field feld) {
        try {
            return feld.get(null);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(feld.getName());
        }
    }

    @Test
    void gegenprobe_dieAlteAussageFaelltAuf_dieNeueNicht() {
        String alt = "das Oracle-Passwort bei `sqlplus` mit drei oder mehr Optionen oder in Anf" + (char) 0xFC
                + "hrung";
        assertEquals(List.of("drei oder mehr optionen"), alteLuecke(alt));
        assertEquals(List.of("drei oder mehr optionen"), alteLuecke("mit Drei\n  oder   MEHR Optionen"),
                "Leerraum und Gross-/Kleinschreibung egal");
        assertEquals(List.of("mindestens drei optionen"), alteLuecke("mindestens drei Optionen"));
        assertEquals(List.of(), alteLuecke("Ab drei Optionen oder mit Anf" + (char) 0xFC + "hrungszeichen wird es "
                + "gesch" + (char) 0xFC + "tzt."), "die Neufassung von B-8 ist keine Luecke");
    }

    // ------------------------------------------------------------------ AK-29: erste-schritte.md

    @Test
    void ersteSchritte_punkt4_nenntDasOraclePasswortNichtMehr_beispielOhneStichwort_hoechstens900Woerter()
            throws IOException {
        String text = ErsteSchritteTest.quelle();
        assertTrue(ErsteSchritteTest.woerter(text) <= ErsteSchritteTest.MAX_WOERTER,
                "Woerter: " + ErsteSchritteTest.woerter(text));
        String punkt = ErsteSchritteTest.punkte(
                ErsteSchritteTest.abschnitt(text, "Was das Programm nicht fuer Sie erledigt")).get(4);
        assertTrue(punkt != null && punkt.contains("ohne Stichwort"), "Punkt 4 steht da");
        String gefaltet = ErsteSchritteTest.ascii(punkt).toLowerCase(Locale.ROOT);
        for (String verboten : List.of("sqlplus", "oracle", "optionen", "anfuehrung")) {
            assertFalse(gefaltet.contains(verboten), "Punkt 4 nennt " + verboten);
        }
        List<ErsteSchritteBeispielTest.Beispiel> liste = beispiele(punkt);
        assertEquals(1, liste.size(), "ein Beispiel in Punkt 4");
        ErsteSchritteBeispielTest.Beispiel b = liste.get(0);
        String eingabe = ErsteSchritteTest.ascii(b.eingabe()).toLowerCase(Locale.ROOT);
        for (String stichwort : List.of("passwort", "kennwort", "pwd", "sqlplus", "@")) {
            assertFalse(eingabe.contains(stichwort), "das Beispiel enthaelt ein Stichwort: " + stichwort);
        }
        assertTrue(b.eingabe().equals(b.erwartet()), "ein Passwort ohne Stichwort bleibt stehen");
        assertTrue(b.eingabe().equals(ErsteSchritteBeispielTest.ergebnis(b.eingabe())), "das Programm ersetzt nichts");
    }

    // ------------------------------------------------------------------ AK-30: README, Profil-Anleitung, Plan

    @Test
    void readme_nenntDieAlteLueckeNicht_aberDieOffeneLueckeB8_undDasErkannteOraclePasswort() throws IOException {
        String readme = lesen(README);
        String normal = readme.replaceAll("\\s+", " ");
        assertEquals(List.of(), alteLuecke(readme));
        assertTrue(normal.contains("das Passwort in Oracle-Aufrufen wie `sqlplus benutzer/passwort@host:1521/dienst`"),
                "README nennt das erkannte Oracle-Passwort");
        assertTrue(normal.contains("offene L" + (char) 0xFC + "cke B-8"), "README nennt B-8 als offene Luecke");
        assertTrue(normal.contains("`sqlplus --pwd=" + (char) 0x2026 + " scott/" + (char) 0x2026 + "`"),
                "README nennt das Beispiel von B-8");
    }

    @Test
    void planMd_enthaeltKeineAussageZumOraclePasswort() throws IOException {
        String plan = ErsteSchritteTest.ascii(lesen(PLAN)).toLowerCase(Locale.ROOT);
        assertFalse(plan.contains("sqlplus"), "Plan.md nennt sqlplus");
        assertEquals(List.of(), alteLuecke(plan));
    }

    @Test
    void profilAnleitung_zeile448UndG18_stimmenMitDemVerhaltenUeberein() throws IOException {
        String text = lesen(PROFIL).replaceAll("\\s+", " ");
        assertTrue(text.contains("bis zu acht Optionen vor dem Benutzernamen und Anf" + (char) 0xFC
                + "hrungszeichen davor sind erfasst, Grenzen B-1 bis B-16"), "Verbindungsziele nennen den neuen Stand");
        assertTrue(text.contains("**G-18, Passwort in Anf" + (char) 0xFC + "hrungszeichen mit `@` oder `/`:**"));
        assertTrue(text.contains("auch wenn die ganze Angabe in Anf" + (char) 0xFC + "hrungszeichen steht"),
                "G-18 nennt die aeussere Anfuehrung");
        assertTrue(text.contains("Das Feature `oracle-passwortluecke` hat daran nichts ge" + (char) 0xE4 + "ndert"),
                "G-18 unveraendert");
    }

    @Test
    void profilAnleitung_punktOracleAufrufe_nenntB1BisB16_b8AlsOffeneLuecke_b9AlsFehlalarm() throws IOException {
        Map<Integer, String> grenzen = grenzen(oraclePunkt(lesen(PROFIL)));
        assertEquals(Set.of(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16), grenzen.keySet(),
                "Einleitung und B-1 bis B-16");
        List<Integer> reihenfolge = new ArrayList<>();
        Matcher m = Pattern.compile("(?m)^ {2}- \\*\\*B-(\\d+)\\b").matcher(oraclePunkt(lesen(PROFIL)));
        while (m.find()) {
            reihenfolge.add(Integer.parseInt(m.group(1)));
        }
        assertEquals(List.of(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16), reihenfolge, "Nummernreihenfolge");
        for (String s : List.of("sqlplus", "sqlldr", "expdp", "impdp", "connect", "conn", "bis zu acht Optionen",
                "genau ein Anf" + (char) 0xFC + "hrungszeichen", "Host und Dienst", "Grenzen B-1 bis B-16",
                "nur in den hier gezeigten Schreibweisen", "muss nicht vollst" + (char) 0xE4 + "ndig sein",
                "Pr" + (char) 0xFC + "fen Sie jede Zeile mit einem Oracle-Aufruf selbst",
                "Leerraum, `@` oder `/` muss in doppelten Anf" + (char) 0xFC + "hrungszeichen stehen")) {
            assertTrue(ErsteSchritteTest.fehlende(grenzen.get(0), List.of(s)).isEmpty(), "Einleitung nennt " + s);
        }
        assertEquals(List.of(), ErsteSchritteTest.fehlende(grenzen.get(8), List.of("offene Schutzluecke",
                "im Klartext", "--pwd=", "--pass=", "JDBC-Adresse", "schon vor diesem Feature",
                "Pr" + (char) 0xFC + "fen Sie solche Zeilen vor dem Weitergeben selbst", "von Hand",
                "Bei der Form `--pwd=" + (char) 0x2026 + "` wird das Passwort der Verbindung", "siehe B-15")), "B-8");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(grenzen.get(9), List.of("bekannter Fehlalarm",
                "sqlplus", "Fundtabelle ab")), "B-9");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(grenzen.get(0),
                List.of("au" + (char) 0xDF + "er B-6, B-7 und B-9", "im Klartext", "von Hand")),
                "Einleitung: Klartext ausser bei B-6, B-7 und B-9");
    }

    // ------------------------------------------------------------------ AK-32: jedes Beispiel stimmt

    private static String ergebnis(ErsteSchritteBeispielTest.Beispiel b) {
        return ErsteSchritteBeispielTest.ergebnis(b.eingabe());
    }

    @Test
    void jedesBeispielDesPunktes_liefertZeichengleichDasBehauptete() throws IOException {
        List<ErsteSchritteBeispielTest.Beispiel> alle = beispiele(oraclePunkt(lesen(PROFIL)));
        assertEquals(24, alle.size(), "Zahl der Beispiele: " + alle.size());
        assertEquals(List.of(), ErsteSchritteBeispielTest.abweichungen(alle), "Beispiele, die nicht stimmen (Index)");
    }

    @Test
    void einleitung_dieErkanntenFormenErsetzenPasswortHostUndDienst_connMitten_imSatzBleibtStehen()
            throws IOException {
        List<ErsteSchritteBeispielTest.Beispiel> liste = beispiele(grenzen(oraclePunkt(lesen(PROFIL))).get(0));
        assertEquals(5, liste.size(), "fuenf Beispiele der Einleitung");
        for (int i = 0; i < 4; i++) {
            String r = ergebnis(liste.get(i));
            assertTrue(r.contains("[[PASSWORT_1]]") && r.contains("[[HOST_2]]") && r.contains("[[DBDIENST_3]]"),
                    "Beispiel " + i + ": Passwort, Host und Dienst ersetzt");
            assertTrue(r.contains("scott/[[PASSWORT_1]]@[[HOST_2]]:1521/[[DBDIENST_3]]"),
                    "Beispiel " + i + ": Benutzername, @ und Port bleiben");
            assertFalse(r.contains("Kaffeetasse47"), "Beispiel " + i + ": Passwort im Klartext");
        }
        String mitten = ergebnis(liste.get(4));
        assertTrue(mitten.contains("Kaffeetasse47") && !mitten.contains("[[PASSWORT_"),
                "conn mitten im Satz: das Passwort bleibt stehen");
        assertTrue(mitten.contains("[[HOST_1]]") && mitten.contains("[[DBDIENST_2]]"),
                "Host und Dienst werden ersetzt");
    }

    @Test
    void grenzenB1BisB5B10B11UndB13_dasPasswortBleibtImKlartext_nichtsWirdErsetzt() throws IOException {
        Map<Integer, String> grenzen = grenzen(oraclePunkt(lesen(PROFIL)));
        for (int n : List.of(1, 2, 3, 4, 5, 10, 11, 13)) {
            List<ErsteSchritteBeispielTest.Beispiel> liste = beispiele(grenzen.get(n));
            assertFalse(liste.isEmpty(), "B-" + n + " hat ein Beispiel");
            for (ErsteSchritteBeispielTest.Beispiel b : liste) {
                assertTrue(b.eingabe().equals(ergebnis(b)), "B-" + n + ": das Programm ersetzt nichts");
            }
        }
    }

    @Test
    void grenzeB12_sqlplusExe_keinPasswortFund_beiPfadNurDerPfad() throws IOException {
        List<ErsteSchritteBeispielTest.Beispiel> liste = beispiele(grenzen(oraclePunkt(lesen(PROFIL))).get(12));
        assertEquals(2, liste.size());
        assertTrue(liste.get(0).eingabe().equals(ergebnis(liste.get(0))), "ohne Pfad: nichts ersetzt");
        String r = ergebnis(liste.get(1));
        assertTrue(r.contains("[[PFAD_1]]") && !r.contains("[[PASSWORT_") && r.contains("Kaffeetasse47"),
                "mit Pfad: nur der Pfad, das Passwort bleibt");
    }

    @Test
    void grenzeB14_connInDerAufzaehlung_passwortBleibt_hostUndDienstErsetzt() throws IOException {
        List<ErsteSchritteBeispielTest.Beispiel> liste = beispiele(grenzen(oraclePunkt(lesen(PROFIL))).get(14));
        assertEquals(1, liste.size());
        String r = ergebnis(liste.get(0));
        assertTrue(r.contains("Kaffeetasse47") && !r.contains("[[PASSWORT_") && r.contains("[[HOST_1]]")
                && r.contains("[[DBDIENST_2]]"), "B-14: Passwort bleibt, Host und Dienst ersetzt");
    }

    @Test
    void grenzeB15_optionMitLeerzeichen_wertErsetzt_verbindungspasswortBleibt() throws IOException {
        List<ErsteSchritteBeispielTest.Beispiel> liste = beispiele(grenzen(oraclePunkt(lesen(PROFIL))).get(15));
        assertEquals(1, liste.size());
        String r = ergebnis(liste.get(0));
        assertTrue(r.contains("--pwd [[PASSWORT_1]] ") && r.contains("Kaffeetasse47") && !r.contains("Laterne5821")
                && !r.contains("[[HOST_"), "B-15: Optionswert ersetzt, Verbindungspasswort und Ziel bleiben");
    }

    @Test
    void grenzeB16_schraegstrichKeinFund_atNurDerTeilVorDemErstenAt() throws IOException {
        List<ErsteSchritteBeispielTest.Beispiel> liste = beispiele(grenzen(oraclePunkt(lesen(PROFIL))).get(16));
        assertEquals(2, liste.size());
        assertTrue(liste.get(0).eingabe().equals(ergebnis(liste.get(0))), "Schraegstrich: nichts ersetzt");
        String r = ergebnis(liste.get(1));
        assertTrue(r.contains("scott/[[PASSWORT_1]]@ee47@") && !r.contains("[[HOST_"),
                "At: nur der Teil vor dem ersten @, der Rest und das Ziel bleiben");
    }

    // ------------------------------------------------------------------ Hinweis in erste-schritte.md (S-1), README

    @Test
    void ersteSchritte_hinweisAusserhalbVonPunkt4_verweistAufDieOracleAufrufeDerProfilAnleitung() throws IOException {
        String text = ErsteSchritteTest.quelle();
        String abschnitt = ErsteSchritteTest.abschnitt(text, "Was das Programm nicht fuer Sie erledigt");
        String punkt4 = ErsteSchritteTest.punkte(abschnitt).get(4);
        String hinweis = "Bei Oracle-Aufrufen (etwa `sqlplus`) bleibt das Passwort teils stehen. "
                + "Pr" + (char) 0xFC + "fen Sie solche Zeilen selbst. Liste: Profil-Anleitung, Punkt Oracle-Aufrufe.";
        assertTrue(abschnitt.contains(hinweis), "der Hinweis steht im Abschnitt");
        assertFalse(punkt4.contains("Oracle"), "aber nicht in Punkt 4");
        assertTrue(abschnitt.indexOf(hinweis) < abschnitt.indexOf("1. **"), "er steht vor der Liste der neun Punkte");
        assertTrue(lesen(PROFIL).contains("Oracle-Aufrufe (`sqlplus`"), "die Profil-Anleitung hat den Punkt");
    }

    @Test
    void readme_vollstaendigeListeNurFuerDieErsteSchritte_oracleGrenzenInDerProfilAnleitung() throws IOException {
        String readme = lesen(README).replaceAll("\\s+", " ");
        assertFalse(readme.contains("Die vollst" + (char) 0xE4 + "ndige Liste f" + (char) 0xFC + "r Anwender"),
                "keine Zusage einer vollstaendigen Liste");
        for (String s : List.of("Die Grenzen bei Oracle-Aufrufen (`sqlplus` und " + (char) 0xE4
                + "hnliche) stehen nur in der Profil-Anleitung, Punkt "
                + (char) 0x201E + "Oracle-Aufrufe" + (char) 0x201C,
                "nennt nur die bekannten Grenzen und muss nicht vollst" + (char) 0xE4 + "ndig sein",
                "Grenzen B-1 bis B-16")) {
            assertTrue(readme.contains(s), "README nennt: " + s);
        }
    }

    @Test
    void grenzeB6_dieEmailAdresseUmfasstDasPasswort_derDienstWirdErsetzt() throws IOException {
        List<ErsteSchritteBeispielTest.Beispiel> liste = beispiele(grenzen(oraclePunkt(lesen(PROFIL))).get(6));
        assertEquals(1, liste.size());
        String r = ergebnis(liste.get(0));
        assertTrue(r.contains("[[EMAIL_1]]") && r.contains("[[DBDIENST_") && !r.contains("[[PASSWORT_")
                && !r.contains("Kaffeetasse47"), "B-6: EMAIL-Fund, Passwort geschuetzt, kein PASSWORT-Fund");
    }

    @Test
    void grenzeB7_derPfadFundUmfasstDasPasswort_keinPasswortFund() throws IOException {
        List<ErsteSchritteBeispielTest.Beispiel> liste = beispiele(grenzen(oraclePunkt(lesen(PROFIL))).get(7));
        assertEquals(1, liste.size());
        String r = ergebnis(liste.get(0));
        assertTrue(r.contains("[[PFAD_1]]") && !r.contains("[[PASSWORT_") && !r.contains("Kaffeetasse47"),
                "B-7: PFAD-Fund, Passwort geschuetzt, kein PASSWORT-Fund");
    }

    @Test
    void grenzeB8_dasGeheimnisInDerOptionBleibtStehen_dasPasswortDerVerbindungIstErsetzt() throws IOException {
        List<ErsteSchritteBeispielTest.Beispiel> liste = beispiele(grenzen(oraclePunkt(lesen(PROFIL))).get(8));
        assertEquals(1, liste.size());
        ErsteSchritteBeispielTest.Beispiel b = liste.get(0);
        Matcher m = Pattern.compile("--pwd=(\\S+) ").matcher(b.eingabe());
        assertTrue(m.find(), "das Beispiel hat eine --pwd=-Option");
        String r = ergebnis(b);
        assertTrue(r.contains("--pwd=" + m.group(1)), "B-8: das Geheimnis in der Option bleibt im Klartext");
        assertTrue(r.contains("scott/[[PASSWORT_1]]@"), "B-8: das Passwort der Verbindung ist ersetzt");
        assertFalse(r.contains("Kaffeetasse47"), "B-8: das Passwort der Verbindung steht nicht mehr da");
    }

    @Test
    void grenzeB9_derFliesstextInAnfuehrungWirdAlsPasswortGelesen_bekannterFehlalarm() throws IOException {
        List<ErsteSchritteBeispielTest.Beispiel> liste = beispiele(grenzen(oraclePunkt(lesen(PROFIL))).get(9));
        assertEquals(1, liste.size());
        assertTrue(ergebnis(liste.get(0)).contains("[[PASSWORT_1]]"), "B-9: Fehlalarm, das Mittelstueck wird ersetzt");
    }

    // ------------------------------------------------------------------ Gegenproben der Hilfen

    @Test
    void gegenprobe_dieZerlegungUndEinFalschesBeispiel() {
        String punkt = "- **Oracle-Aufrufe x**\n  Einleitung\n  - **B-1, a**\n    Beispiel: `a b` " + (char) 0x2192
                + " `a b`\n  - **B-10, b**\n    text\n";
        Map<Integer, String> g = grenzen(punkt);
        assertEquals(Set.of(0, 1, 10), g.keySet());
        assertTrue(g.get(0).contains("Einleitung") && g.get(1).contains("a b") && g.get(10).contains("text"));
        assertEquals(List.of(), ErsteSchritteBeispielTest.abweichungen(beispiele(g.get(1))));
        String falsch = "Beispiel: `sqlplus scott/Kaffeetasse47@dbx:1521/ABRX` " + (char) 0x2192
                + " `sqlplus scott/Kaffeetasse47@dbx:1521/ABRX`";
        assertEquals(List.of(1), ErsteSchritteBeispielTest.abweichungen(beispiele(falsch)),
                "ein Beispiel, das Klartext behauptet, obwohl ersetzt wird, faellt auf");
        assertEquals("", oraclePunkt("nichts davon"), "ohne den Punkt ist der Abschnitt leer");
    }
}
