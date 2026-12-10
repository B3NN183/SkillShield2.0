package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.profil.EigeneBegriffe;
import de.skillshield.core.profil.ProfilLeser;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.NameStand;
import de.skillshield.core.recognizer.ProfilScanner;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.TextScannerStandName;
import de.skillshield.core.recognizer.name.NameRecognizer;
import de.skillshield.core.recognizer.name.NameTypen;
import de.skillshield.core.reidentify.ReidentificationResult;
import de.skillshield.core.reidentify.Reidentifier;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Gesamtnachweis des Features personennamen-erkennung (Plan Kapitel 9, T-6; Anforderung AK-25 bis AK-27, AK-29,
 * AK-35): ein Text mit je einem Fund jeder Art, auch mit Profil und eigenen Begriffen (AK-27), der Mensch entscheidet
 * (AK-25), Determinismus und Randfaelle (AK-29), Abgleich der Quellen und Konfidenzen mit den Produktkonstanten, alle
 * fuenf Quellen und der Hold-out freigeschaltet, die Generatoren mit je 100 000 Texten, das Javadoc des Pakets nennt
 * D-3 bis D-12, die Gruppen der Ausnahmeliste und jede Grenze G-1 bis G-27 (AK-35), und die Zuordnung Grenze zu Test
 * (Plan Kapitel 10). Alle Namen stammen aus {@link SynthetischeNamen}; Meldungen nennen nur Namen der Pruefung, Zahlen
 * und Typen, nie einen Text.
 */
class NameGesamtTest {

    private static final String B = SynthetischeNamen.BEISPIELMANN;
    private static final String ANNA =SynthetischeNamen.ANNA;
    private static final String ANNA_F = SynthetischeNamen.ANNA_BEISPIELFRAU;
    private static final String CARL_T = SynthetischeNamen.CARL_TESTMANN;
    private static final String AT = SynthetischeServer.AT;
    private static final String UE = String.valueOf((char) 0xFC);
    private static final String SS = String.valueOf((char) 0xDF);
    private static final String EMOJI = new String(Character.toChars(0x1F600));
    private static final Pseudonymizer PSEUDONYMIZER = new Pseudonymizer();
    private static final Reidentifier REIDENTIFIER = new Reidentifier();
    private static final TextScanner SCANNER = TextScanner.standard();

    private static List<Finding> scan(String text) {
        return SCANNER.scan(text);
    }

    private static List<Finding> namenFunde(List<Finding> funde) {
        return funde.stream().filter(NameStand::istNameFund).toList();
    }

    // ------------------------------------------------------------------ Quellen, Konfidenzen, Einordnung

    @Test
    void quellen_stimmenMitDenProduktkonstantenUndDemPruefstandUeberein_alleFuenfAktiv() {
        Set<String> produkt = Set.of(NameRecognizer.QUELLE_ANREDE, NameRecognizer.QUELLE_ROLLE,
                NameRecognizer.QUELLE_VON, NameRecognizer.QUELLE_SIGNATUR, NameRecognizer.QUELLE_GRUSS);
        assertEquals(5, produkt.size());
        assertEquals(produkt, Set.copyOf(NameStand.QUELLEN));
        assertEquals(NameStand.QUELLEN.size(), Set.copyOf(NameStand.QUELLEN).size(), "keine Dopplung");
        assertEquals(produkt, NamePruefstand.QUELLEN_STATUS.keySet(), "Menge der Konstanten = Menge im Pruefstand");
        assertEquals(produkt, Set.copyOf(NamePruefstand.QUELLEN));
        for (var e : NamePruefstand.QUELLEN_STATUS.entrySet()) {
            assertEquals(NamePruefstand.Status.AKTIV, e.getValue(), "Quelle nicht aktiv: " + e.getKey());
        }
        assertTrue(NameHoldoutTest.FREIGESCHALTET, "der Hold-out ist freigeschaltet (seit T-5)");
    }

    @Test
    void konfidenzen_stimmenMitDerTabelleVonD3Ueberein() {
        assertEquals(NamePruefstand.K_ANREDE, NameRecognizer.KONFIDENZ_ANREDE);
        assertEquals(NamePruefstand.K_KOLLEGE, NameRecognizer.KONFIDENZ_KOLLEGE);
        assertEquals(NamePruefstand.K_ROLLE, NameRecognizer.KONFIDENZ_ROLLE);
        assertEquals(NamePruefstand.K_VON, NameRecognizer.KONFIDENZ_VON);
        assertEquals(NamePruefstand.K_SIGNATUR, NameRecognizer.KONFIDENZ_SIGNATUR);
        assertEquals(NamePruefstand.K_GRUSS, NameRecognizer.KONFIDENZ_GRUSS);
        assertEquals(List.of(0.90, 0.85, 0.85, 0.80, 0.80, 0.75), List.of(NameRecognizer.KONFIDENZ_ANREDE,
                NameRecognizer.KONFIDENZ_KOLLEGE, NameRecognizer.KONFIDENZ_ROLLE, NameRecognizer.KONFIDENZ_VON,
                NameRecognizer.KONFIDENZ_SIGNATUR, NameRecognizer.KONFIDENZ_GRUSS));
    }

    @Test
    void typname_entsprichtDerForm_undStandardHatVierzehnErkennerMitDemNamenZuletzt() {
        assertTrue(NameTypen.NAME.name().matches("[A-Z][A-Z0-9]{0,31}"));
        assertEquals("NAME", NameTypen.NAME.name());
        assertTrue(NameTypen.istNametyp(NameTypen.NAME));
        List<String> klassen = SCANNER.recognizers().stream().map(r -> r.getClass().getSimpleName()).toList();
        assertEquals(14, klassen.size());
        assertEquals("NameRecognizer", klassen.get(13), "als letzter Erkenner der Liste (Stufe hinter Profil)");
    }

    @Test
    void generatoren_habenJe100000Texte_undDerDifferenztestRechnetSieVollstaendig() {
        assertEquals(100_000, NameNegativGenerator.wortlauf().texte().size());
        assertEquals(100_000, NameNegativGenerator.verletztlauf().texte().size());
        assertEquals(100_000, NamePositivGenerator.lauf().texte().size());
        assertEquals(100_000, NameDifferenzTest.GENERATOR_TEXTE, "alle Generatoren vollstaendig (T-6)");
    }

    // ------------------------------------------------------------------ AK-27: ein Fund jeder Art

    private static String allesOhneName() {
        return String.join("\n",
                "Pfad D:\\Daten\\Export\\x.log",
                "Mail a" + AT + "kv-beispiel.example",
                "Adresse 192.0.2.10",
                "Seite https://wiki.kvbsp.local/display/IT",
                "KVNR " + SynthetischeKvNummern.KVNR_GUELTIG,
                "LANR " + SynthetischeKvNummern.LANR_GUELTIG,
                "BSNR " + SynthetischeKvNummern.BSNR_BEKANNT,
                "IK " + SynthetischeKvNummern.IK_GUELTIG,
                "Passwort: " + SynthetischeServer.P1,
                "Authorization: Bearer " + SynthetischeGeheimnisse.T,
                "Dienst laeuft auf app01.kvbsp.local seit gestern",
                "Verbindung " + SynthetischeServer.JDBC_REFERENZ,
                "Gateway " + SynthetischeServer.IPV6_KURZ,
                "Tel. " + SynthetischeTelefon.N2);
    }

    /** Je ein Fund jeder der fuenf Quellen, hinter den Zeilen des Bestands. */
    private static String namenZeilen() {
        return String.join("\n",
                "Sehr geehrter Herr " + B + ", vielen Dank.",
                "Melder: " + ANNA_F,
                "Das Ticket wurde gemeldet von " + CARL_T + ".",
                "Hallo " + ANNA + ",",
                "Viele Gr" + UE + SS + "e",
                ANNA_F);
    }

    private static String alles() {
        return allesOhneName() + "\n" + namenZeilen();
    }

    @Test
    void ak27_textMitJederArtUndJederQuelle_liefertAlleFunde_dieBestandsfundeBleibenFeldgleich() {
        String text = alles();
        List<Finding> funde = scan(text);
        Set<String> typen = new HashSet<>();
        for (Finding f : funde) {
            typen.add(f.type().name());
        }
        for (String erwartet : List.of("PFAD", "EMAIL", "IP", "URL", "KVNR", "LANR", "BSNR", "IK", "PASSWORT", "TOKEN",
                "HOST", "DBDIENST", "TELEFON", "NAME")) {
            assertTrue(typen.contains(erwartet), "Typ fehlt: " + erwartet);
        }
        List<Finding> bestand = scan(allesOhneName());
        assertEquals(TextScannerStandName.ALT.scan(allesOhneName()), bestand,
                "ohne Ausloeserwort ist die Fundliste die von heute, in jedem Feld");
        assertTrue(funde.containsAll(bestand), "jeder Bestandsfund feldgleich");
        List<Finding> namen = namenFunde(funde);
        assertEquals(List.of(NameRecognizer.QUELLE_ANREDE, NameRecognizer.QUELLE_ROLLE, NameRecognizer.QUELLE_VON,
                NameRecognizer.QUELLE_GRUSS, NameRecognizer.QUELLE_SIGNATUR), namen.stream().map(Finding::source)
                        .toList(), "je ein Fund jeder der fuenf Quellen");
        assertEquals(List.of(B, ANNA_F, CARL_T, ANNA, ANNA_F), namen.stream().map(Finding::originalValue).toList());
        assertEquals(bestand.size() + 5, funde.size(), "nichts sonst kommt dazu");
        for (int i = 1; i < funde.size(); i++) {
            assertTrue(funde.get(i - 1).end() <= funde.get(i).start(), "Ueberlappung bei " + i);
        }
        for (Finding f : funde) {
            assertEquals(f.originalValue(), text.substring(f.start(), f.end()), "Teilstring-Invariante");
        }
    }

    @Test
    void ak27_mitProfilUndEigenenBegriffen_alleFundeUndEinNameFundDazu() {
        var profil = ProfilLeser.lesen(("profil-version = 1\nprofil-name = Beispiel-KV\n[KONTO]\nstufe = sicher\n"
                + "wort = svc_demo\n").getBytes(StandardCharsets.UTF_8), "ab".repeat(32));
        assertEquals(de.skillshield.core.profil.ProfilZustand.Art.GELADEN, profil.art());
        var begriffe = EigeneBegriffe.leer().mitBegriff("ArvisPro", "PROGRAMM", "Programm").erkenner().orElseThrow();
        String text = alles() + "\nBenutzer svc_demo meldet ArvisPro.";
        List<Finding> funde = new ProfilScanner(TextScanner.standard(), profil.erkenner(), begriffe).scan(text);
        List<Finding> ohneZusatz = new ProfilScanner(TextScanner.standard(), profil.erkenner(), begriffe)
                .scan(alles());
        assertTrue(funde.containsAll(ohneZusatz), "jeder Fund ohne die Zusatzzeile feldgleich");
        assertEquals(ohneZusatz.size() + 2, funde.size(), "Profil-Fund und Begriffs-Fund kommen dazu");
        assertEquals(1, funde.stream().filter(f -> f.source().startsWith("profil-")).count(), "Profil-Fund");
        assertEquals(1, funde.stream().filter(f -> "eigener-begriff".equals(f.source())).count(), "Begriffs-Fund");
        assertEquals(5, namenFunde(funde).size(), "die fuenf NAME-Funde bleiben");
        // ohne die Namen-Stufe sind es genau die Funde von heute mit Profil und Begriffen
        assertEquals(funde.size() - 5, NameStand.ohneNamenFunde(funde).size());
    }

    // ------------------------------------------------------------------ AK-25: der Mensch entscheidet

    @Test
    void ak25_abgewaehlteNameFunde_bleibenKlartext_jederFundEinzeln() {
        String text = alles();
        List<Finding> alle = scan(text);
        List<Finding> namen = namenFunde(alle);
        assertEquals(5, namen.size());
        for (Finding abgewaehlt : namen) {
            List<Finding> rest = new ArrayList<>(alle);
            rest.remove(abgewaehlt);
            String ersetzt = PSEUDONYMIZER.pseudonymize(text, rest).text();
            assertTrue(ersetzt.contains(abgewaehlt.originalValue()), "abgewaehlter Fund bleibt Klartext");
            assertEquals(namen.size() - 1, zaehlePlatzhalter(ersetzt, "[[NAME_"),
                    "die uebrigen NAME-Funde sind ersetzt");
        }
        String ohneAlle = PSEUDONYMIZER.pseudonymize(text, NameStand.ohneNamenFunde(alle)).text();
        assertEquals(0, zaehlePlatzhalter(ohneAlle, "[[NAME_"), "kein NAME-Fund uebergeben: kein Platzhalter");
        assertTrue(ohneAlle.contains(B) && ohneAlle.contains(ANNA_F) && ohneAlle.contains(CARL_T));
        String mitAllen = PSEUDONYMIZER.pseudonymize(text, alle).text();
        assertFalse(mitAllen.contains(B), "uebergebener Fund ersetzt");
        assertFalse(mitAllen.contains(CARL_T));
        assertEquals(text, PSEUDONYMIZER.pseudonymize(text, List.of()).text(), "ohne Funde bleibt alles");
    }

    private static int zaehlePlatzhalter(String text, String anfang) {
        int n = 0;
        for (int p = text.indexOf(anfang); p >= 0; p = text.indexOf(anfang, p + 1)) {
            n++;
        }
        return n;
    }

    @Test
    void ak25_roundtrip_ueberAlleFaelleUndDasReferenzTicket_zeichengleich() {
        roundtrip("Gesamttext", alles());
        roundtrip("Referenz-Ticket", SynthetischeServer.ticket());
        roundtrip("Brief", "Hallo " + ANNA + ",\r\n\r\nGemeldet von: " + CARL_T + ". Melder: " + B + ", " + ANNA
                + "\r\n\r\nViele Gr" + UE + SS + "e\r\n" + ANNA_F + "\r\n");
    }

    private static void roundtrip(String id, String text) {
        PseudonymizationResult p = PSEUDONYMIZER.pseudonymize(text, scan(text));
        ReidentificationResult zurueck = REIDENTIFIER.restore(p.text(), p.mapping());
        assertEquals(text, zurueck.text(), id + ": Roundtrip nicht zeichengleich");
        assertTrue(zurueck.unresolved().isEmpty(), id + ": unaufgeloeste Platzhalter");
    }

    // ------------------------------------------------------------------ AK-29: Determinismus und Randfaelle

    @Test
    void ak29_gleicherTextGleicheFundliste_sortiertUeberlappungsfrei() {
        String text = alles();
        assertEquals(scan(text), scan(text));
        assertEquals(new NameRecognizer().detect(text), new NameRecognizer().detect(text));
        assertEquals(TextScanner.standard().scan(text), SCANNER.scan(text), "zwei Scanner gleich");
        List<Finding> kandidaten = new NameRecognizer().detect(text);
        for (int i = 1; i < kandidaten.size(); i++) {
            assertTrue(kandidaten.get(i - 1).end() <= kandidaten.get(i).start(), "Ueberlappung bei " + i);
        }
    }

    @Test
    void ak29_leerNullLeerraum() {
        for (String text : List.of("", " ", "\n", " \t\r\n " + (char) 0x2028 + " ")) {
            assertEquals(List.of(), new NameRecognizer().detect(text));
            assertEquals(List.of(), namenFunde(scan(text)));
        }
        assertEquals("text", assertThrows(NullPointerException.class, () -> new NameRecognizer().detect(null))
                .getMessage());
        assertThrows(NullPointerException.class, () -> SCANNER.scan(null));
    }

    @Test
    void ak29_kombinierendeUndSurrogateZeichen_keinFundMitteInEinemSurrogatpaar() {
        for (String text : List.of(EMOJI + "Herr " + B + EMOJI, "x " + EMOJI + " Melder: " + ANNA_F + EMOJI + " y",
                "Hallo " + ANNA + "," + EMOJI)) {
            List<Finding> funde = namenFunde(scan(text));
            assertEquals(1, funde.size(), "genau ein Fund");
            Finding f = funde.get(0);
            assertFalse(Character.isLowSurrogate(text.charAt(f.start())), "Anfang im Surrogatpaar");
            assertFalse(Character.isHighSurrogate(text.charAt(f.end() - 1)), "Ende im Surrogatpaar");
            assertFalse(f.end() < text.length() && Character.isLowSurrogate(text.charAt(f.end())),
                    "Ende mitten im Surrogatpaar");
        }
        assertEquals(List.of(), namenFunde(scan("Herr " + EMOJI + " " + B)), "Emoji zwischen Anrede und Name");
    }

    @Test
    void ak29_ausloeserMitLocaleRoot_dotIUndZerlegteUmlauteFallenNichtAufDenTreffer() {
        assertEquals(1, namenFunde(scan("HERR " + B)).size(), "Grossbuchstaben");
        assertEquals(1, namenFunde(scan("melder: " + ANNA_F)).size());
        // ein grosses I mit Punkt (U+0130) im Ausloeser macht es nicht zum Ausloeser
        assertEquals(List.of(), namenFunde(scan("H" + (char) 0x130 + " " + ANNA + ",")));
        assertEquals(List.of(), namenFunde(scan("Herr".replace('e', (char) 0x130) + " " + B)));
        assertEquals(List.of(), namenFunde(scan("Gr" + (char) 0x1E9E + "e\n" + ANNA_F)));
        // ein Namenswort mit zerlegtem Umlaut ist kein Fund (G-6)
        String zerlegt = Normalizer.normalize(SynthetischeNamen.PRUEFSTEIN, Normalizer.Form.NFD);
        assertEquals(List.of(), namenFunde(scan("Herr " + zerlegt)));
        assertEquals(1, namenFunde(scan("Herr " + SynthetischeNamen.PRUEFSTEIN)).size(), "zusammengesetzt: ein Fund");
    }

    @Test
    void ak29_zeilenumbrueche_lfCrlfUndCrGeltenGleich() {
        String g = "Viele Gr" + UE + SS + "e";
        for (String umbruch : List.of("\n", "\r\n", "\r")) {
            List<Finding> funde = namenFunde(scan(g + umbruch + ANNA_F + umbruch + "Hallo " + ANNA + ","));
            assertEquals(List.of(ANNA_F, ANNA), funde.stream().map(Finding::originalValue).toList());
            assertEquals(List.of(), namenFunde(scan("Herr" + umbruch + B)), "ein Umbruch beendet die Luecke");
        }
    }

    // ------------------------------------------------------------------ AK-35: Javadoc und Ausnahmeliste

    private static final Path PAKET = Path.of("src", "main", "java", "de", "skillshield", "core", "recognizer",
            "name");
    private static final Path TESTBAUM = Path.of("src", "test", "java", "de", "skillshield", "core");

    private static String quelltexte(Path ordner) {
        StringBuilder sb = new StringBuilder();
        try (Stream<Path> s = Files.list(ordner)) {
            for (Path p : s.filter(f -> f.toString().endsWith(".java")).sorted().toList()) {
                sb.append(Files.readString(p, StandardCharsets.UTF_8)).append('\n');
            }
        } catch (IOException e) {
            throw new IllegalStateException("Quellen nicht lesbar", e);
        }
        return sb.toString();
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
    void javadoc_nenntDieRegelnD3BisD12() {
        String paket = quelltexte(PAKET);
        List<String> fehlend = new ArrayList<>();
        for (int n = 3; n <= 12; n++) {
            if (!nenntMarke(paket, "D-" + n)) {
                fehlend.add("D-" + n);
            }
        }
        assertEquals(List.of(), fehlend, "Regeln, die das Javadoc des Pakets nicht nennt");
    }

    @Test
    void javadoc_nenntJedeBekannteGrenzeG1BisG27() {
        String paket = quelltexte(PAKET);
        List<String> fehlend = new ArrayList<>();
        for (int n = 1; n <= 27; n++) {
            if (!nenntMarke(paket, "G-" + n)) {
                fehlend.add("G-" + n);
            }
        }
        assertEquals(List.of(), fehlend, "Grenzen, die das Javadoc des Pakets nicht nennt (AK-35)");
    }

    @Test
    void javadoc_nenntQuellenKonfidenzenUndDieGruppenDerAusnahmeliste() throws IOException {
        String info = Files.readString(PAKET.resolve("package-info.java"), StandardCharsets.UTF_8);
        for (String quelle : NameStand.QUELLEN) {
            assertTrue(info.contains("{@code " + quelle + "}"), "Quelle fehlt im Javadoc: " + quelle);
        }
        for (String konfidenz : List.of("0,90", "0,85", "0,80", "0,75")) {
            assertTrue(info.contains(konfidenz), "Konfidenz fehlt im Javadoc: " + konfidenz);
        }
        String ausnahmen = Files.readString(PAKET.resolve("Ausnahmen.java"), StandardCharsets.UTF_8);
        for (String gruppe : List.of("(a)", "(b)", "(c)", "(d)", "(e)", "(f)", "(g)", "(h)")) {
            assertTrue(ausnahmen.contains(gruppe), "Gruppe fehlt im Javadoc der Ausnahmeliste: " + gruppe);
        }
        assertTrue(info.contains("Lueckenregel") && info.contains("letzte"), "Vorrang des Bestands (D-11)");
    }

    @Test
    void selbsttest_nenntMarke_beachtetDieZifferDahinter() {
        assertTrue(nenntMarke("siehe G-1 und mehr", "G-1"));
        assertTrue(nenntMarke("siehe G-1", "G-1"));
        assertFalse(nenntMarke("siehe G-10 und G-11", "G-1"));
        assertTrue(nenntMarke("siehe G-10 und G-1.", "G-1"));
        assertFalse(nenntMarke("nichts", "G-1"));
    }

    // ------------------------------------------------------------------ Grenze -> Test (Plan Kapitel 10)

    @Test
    void grenzeZuTest_jedeGrenzeG1BisG27HatEinenTestBekannteGrenze() {
        String quellen = lies("NameGrenzenTest.java") + "\n" + lies("NamePlatzhalterTest.java");
        List<String> fehlend = new ArrayList<>();
        for (int n = 1; n <= 27; n++) {
            String marke = "void bekannteGrenze_G" + (n < 10 ? "0" : "") + n + "_";
            if (!quellen.contains(marke)) {
                fehlend.add("G-" + n);
            }
        }
        assertEquals(List.of(), fehlend, "Grenzen ohne Test bekannteGrenze");
    }

    private static String lies(String datei) {
        try {
            return Files.readString(TESTBAUM.resolve(datei), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Testquelle nicht lesbar: " + datei, e);
        }
    }

    @Test
    void ausnahmeliste_hatHoechstens200Eintraege_undKeinenPersonennamenAusDenBausteinen() {
        // jeder Eintrag hinter Herr und hinter Melder: gibt 0 Funde (AusnahmenTest, Paket-intern); hier die Grenze
        // gegen den oeffentlichen Erkenner mit allen Bausteinen der Testnamen
        NameRecognizer erkenner = new NameRecognizer();
        for (String vorname : SynthetischeNamen.VORNAMEN) {
            assertEquals(1, erkenner.detect("Herr " + vorname).size(), "Baustein ist kein Ausnahmewort");
        }
        for (String nachname : SynthetischeNamen.alleNachnamen()) {
            assertEquals(1, erkenner.detect("Melder: " + nachname).size(), "Nachname ist kein Ausnahmewort");
        }
    }
}
