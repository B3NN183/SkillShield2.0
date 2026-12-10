package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.TelefonStand;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.telefon.TelefonRecognizer;
import de.skillshield.core.recognizer.telefon.TelefonTypen;
import de.skillshield.core.reidentify.ReidentificationResult;
import de.skillshield.core.reidentify.Reidentifier;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Gesamtnachweis des Features telefonnummern-erkennung (Plan Kapitel 9, T-5; Anforderung AK-27 bis AK-29, AK-31,
 * AK-33, AK-38): ein Text mit je einem Fund jeder Art, Konsistenz und Strukturerhaltung der Platzhalter (AK-27, G-7),
 * Roundtrip ueber Positivkorpus und Referenz-Ticket (AK-28), abgewaehlte Funde bleiben Klartext (AK-29), Determinismus
 * und Randfaelle (AK-33), Abgleich der Quellen mit den Produktkonstanten, alle drei Kategorien des Pruefstands
 * freigeschaltet und die Zuordnung Grenze zu Test (Plan Kapitel 10). Die Grenze G-7 und die vier Grenzen, die aus den
 * Nachtraegen zu T-3 und T-4 stammen ({@code n1} bis {@code n4}), stehen als Tests {@code bekannteGrenze...} in dieser
 * Klasse, die Grenzen G-1 bis G-6 und G-8 bis G-17 in {@code TelefonGrenzenTest}. Alle Werte sind erfunden; Meldungen
 * nennen nur Namen, Zahlen und Typen, nie einen Text.
 */
class TelefonGesamtTest {

    private static final String N1 = SynthetischeTelefon.N1;
    private static final String N2 = SynthetischeTelefon.N2;
    private static final String N3 = SynthetischeTelefon.N3;
    private static final String AT = SynthetischeServer.AT;
    private static final String EMOJI = new String(Character.toChars(0x1F600));
    private static final String UE = String.valueOf((char) 0xFC);
    private static final Pseudonymizer PSEUDONYMIZER = new Pseudonymizer();
    private static final Reidentifier REIDENTIFIER = new Reidentifier();
    private static final TextScanner SCANNER = TextScanner.standard();

    private static List<Finding> scan(String text) {
        return SCANNER.scan(text);
    }

    private static List<Finding> telefonFunde(String text) {
        List<Finding> liste = new ArrayList<>();
        for (Finding f : scan(text)) {
            if (TelefonTypen.istTelefontyp(f.type())) {
                liste.add(f);
            }
        }
        return liste;
    }

    private static String pseudonym(String text) {
        return PSEUDONYMIZER.pseudonymize(text, scan(text)).text();
    }

    /** {@code 0049 30 23125 123}, zur Laufzeit zusammengesetzt (Neunerfolge der Ziffernbloecke im Quelltext). */
    private static String nullNull49Form() {
        return SynthetischeTelefon.NULL49 + " 30 " + SynthetischeTelefon.B_23125 + " 123";
    }

    private static BitSet abdeckung(List<Finding> funde) {
        BitSet bits = new BitSet();
        for (Finding f : funde) {
            bits.set(f.start(), f.end());
        }
        return bits;
    }

    // ------------------------------------------------------------------ Pruefstand und Quellen

    @Test
    void aktiveKategorien_enthaltenAmEndeAlleDreiKategorien() {
        assertEquals(Set.of("KONTEXT", "DURCHWAHL", "LANDESVORWAHL"), Set.copyOf(TelefonPruefstand.KATEGORIEN));
        assertEquals(Set.copyOf(TelefonPruefstand.KATEGORIEN), TelefonPruefstand.AKTIVE_KATEGORIEN);
        assertEquals(3, TelefonPruefstand.AKTIVE_KATEGORIEN.size());
    }

    @Test
    void telefonStand_quellen_stimmenMitDenProduktkonstantenUeberein() {
        Set<String> produkt = Set.of(TelefonRecognizer.QUELLE_KONTEXT, TelefonRecognizer.QUELLE_DURCHWAHL,
                TelefonRecognizer.QUELLE_LANDESVORWAHL);
        assertEquals(3, produkt.size());
        assertEquals(produkt, Set.copyOf(TelefonStand.QUELLEN));
        assertEquals(TelefonStand.QUELLEN.size(), Set.copyOf(TelefonStand.QUELLEN).size(), "keine Dopplung");
        assertEquals(Set.of("telefon-kontext", "telefon-durchwahl", "telefon-landesvorwahl"), produkt);
    }

    @Test
    void typname_entsprichtDerForm_undStandardHatDreizehnErkenner() {
        assertTrue(TelefonTypen.TELEFON.name().matches("[A-Z][A-Z0-9]{0,31}"));
        assertEquals("TELEFON", TelefonTypen.TELEFON.name());
        List<String> klassen = SCANNER.recognizers().stream().map(r -> r.getClass().getSimpleName()).toList();
        // Umgestellt durch personennamen-erkennung T-3 (Regel Liste, Plan 6.4): alte Erwartung: dreizehn Erkenner;
        // neue Erwartung: vierzehn, der TelefonRecognizer bleibt an Index 12, dahinter der NameRecognizer (Index 13).
        assertEquals(14, klassen.size());
        assertEquals("TelefonRecognizer", klassen.get(12));
        assertEquals("NameRecognizer", klassen.get(13));
    }

    // ------------------------------------------------------------------ AK-31: ein Fund jeder Art

    private static String allesOhneTelefon() {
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
                "Gateway " + SynthetischeServer.IPV6_KURZ);
    }

    private static String alles() {
        return allesOhneTelefon() + "\nTel. " + N2 + "\nDurchwahl 4567\nBitte " + N3 + " pruefen";
    }

    @Test
    void ak31_textMitJederArt_liefertAlleFundeUndDreiTelefonFunde() {
        String text = alles();
        List<Finding> funde = scan(text);
        Set<String> typen = new HashSet<>();
        for (Finding f : funde) {
            typen.add(f.type().name());
        }
        for (String erwartet : List.of("PFAD", "EMAIL", "IP", "URL", "KVNR", "LANR", "BSNR", "IK", "PASSWORT",
                "TOKEN", "HOST", "DBDIENST", "TELEFON")) {
            assertTrue(typen.contains(erwartet), "Typ fehlt: " + erwartet);
        }
        // die Bestandsfunde sind feldgleich die des Textes ohne die drei Telefon-Zeilen (sie stehen dahinter)
        List<Finding> bestand = scan(allesOhneTelefon());
        assertTrue(funde.containsAll(bestand), "jeder Bestandsfund feldgleich");
        List<Finding> tel = telefonFunde(text);
        assertEquals(3, tel.size(), "drei Telefon-Funde");
        assertEquals(List.of(TelefonRecognizer.QUELLE_KONTEXT, TelefonRecognizer.QUELLE_DURCHWAHL,
                TelefonRecognizer.QUELLE_LANDESVORWAHL), tel.stream().map(Finding::source).toList());
        assertEquals(bestand.size() + 3, funde.size(), "nichts sonst kommt dazu");
        for (int i = 1; i < funde.size(); i++) {
            assertTrue(funde.get(i - 1).end() <= funde.get(i).start(), "Ueberlappung bei " + i);
        }
        for (Finding f : funde) {
            assertTrue(text.substring(f.start(), f.end()).equals(f.originalValue()), "Teilstring-Invariante");
        }
    }

    // ------------------------------------------------------------------ AK-28: Roundtrip

    private static void roundtrip(String id, String text) {
        PseudonymizationResult p = PSEUDONYMIZER.pseudonymize(text, scan(text));
        ReidentificationResult zurueck = REIDENTIFIER.restore(p.text(), p.mapping());
        assertTrue(text.equals(zurueck.text()), id + ": Roundtrip nicht zeichengleich");
        assertTrue(zurueck.unresolved().isEmpty(), id + ": unaufgeloeste Platzhalter");
    }

    @Test
    void ak28_roundtrip_ueberPositivkorpusUndReferenzTicket_zeichengleich() {
        roundtrip("Referenz-Ticket", SynthetischeServer.ticket());
        roundtrip("Gesamttext", alles());
        int faelle = 0;
        for (TelefonPositivKorpus.Fall fall : TelefonPositivKorpus.faelle()) {
            roundtrip(fall.id(), fall.text());
            faelle++;
        }
        assertTrue(faelle >= 60, "Zahl der Faelle: " + faelle);
    }

    // ------------------------------------------------------------------ AK-29: der Mensch entscheidet

    @Test
    void ak29_abgewaehlteTelefonFunde_bleibenKlartext_jederFundEinzeln() {
        String text = alles();
        List<Finding> alle = scan(text);
        List<Finding> tel = alle.stream().filter(TelefonStand::istTelefonFund).toList();
        assertEquals(3, tel.size());
        for (Finding abgewaehlt : tel) {
            List<Finding> rest = new ArrayList<>(alle);
            rest.remove(abgewaehlt);
            String ersetzt = PSEUDONYMIZER.pseudonymize(text, rest).text();
            assertTrue(ersetzt.contains(abgewaehlt.originalValue()), "abgewaehlter Fund bleibt Klartext");
            for (Finding anderer : tel) {
                if (anderer != abgewaehlt) {
                    assertFalse(ersetzt.contains(anderer.originalValue()), "die uebrigen Telefon-Funde sind ersetzt");
                }
            }
        }
        String ohneAlle = PSEUDONYMIZER.pseudonymize(text, TelefonStand.ohneTelefonFunde(alle)).text();
        for (Finding f : tel) {
            assertTrue(ohneAlle.contains(f.originalValue()), "kein Telefon-Fund uebergeben: Klartext");
        }
        String mitAllen = PSEUDONYMIZER.pseudonymize(text, alle).text();
        for (Finding f : tel) {
            assertFalse(mitAllen.contains(f.originalValue()), "uebergebener Fund ersetzt");
        }
        assertTrue(PSEUDONYMIZER.pseudonymize(text, List.of()).text().equals(text), "ohne Funde bleibt alles");
    }

    @Test
    void ak29_abgewaehlteFundeImReferenzTicket_bleibenKlartext() {
        String text = SynthetischeServer.ticket();
        List<Finding> alle = scan(text);
        List<Finding> tel = alle.stream().filter(TelefonStand::istTelefonFund).toList();
        assertEquals(1, tel.size(), "die Rufnummer des Tickets");
        List<Finding> rest = new ArrayList<>(alle);
        rest.remove(tel.get(0));
        String ersetzt = PSEUDONYMIZER.pseudonymize(text, rest).text();
        assertTrue(ersetzt.contains(SynthetischeTelefon.REFERENZ), "abgewaehlt: die Rufnummer bleibt");
        assertFalse(PSEUDONYMIZER.pseudonymize(text, alle).text().contains(SynthetischeTelefon.REFERENZ));
    }

    // ------------------------------------------------------------------ AK-27: Konsistenz und Struktur

    @Test
    void ak27_strukturBleibt_kontextwortUndZeichenDazwischenStehenByteGleich() {
        // Umgestellt durch personennamen-erkennung T-4 (Regel 2, Plan 6.4): alt "Melder: Anna Beispielfrau, Tel.
        // [[TELEFON_1]]" (der Name blieb stehen); neu "Melder: [[NAME_1]], Tel. [[TELEFON_2]]" (der Name hinter dem
        // Rollenwort ist ein NAME-Fund, 1 Fund, Quelle name-rolle; der Zaehler gilt ueber alle Typen).
        assertEquals("Melder: [[NAME_1]], Tel. [[TELEFON_2]]",
                pseudonym("Melder: Anna Beispielfrau, Tel. " + N2));
        assertEquals("Telefon = [[TELEFON_1]]", pseudonym("Telefon = " + N1));
        assertEquals("Tel.: [[TELEFON_1]]", pseudonym("Tel.: " + N2));
        assertEquals("Fax [[TELEFON_1]]", pseudonym("Fax " + N1));
        assertEquals("(Tel. [[TELEFON_1]])", pseudonym("(Tel. " + N2 + ")"));
        assertEquals("\"Tel. [[TELEFON_1]]\"", pseudonym("\"Tel. " + N2 + "\""));
        assertEquals("Tel. [[TELEFON_1]].", pseudonym("Tel. " + N2 + "."));
        assertEquals("Telefon\t[[TELEFON_1]]", pseudonym("Telefon\t" + N1));
        assertEquals("Durchwahl: -[[TELEFON_1]]", pseudonym("Durchwahl: -4567"));
        assertEquals("Bitte unter [[TELEFON_1]] zur" + UE + "ckrufen.", pseudonym("Bitte unter " + N3 + " zur" + UE
                + "ckrufen."));
    }

    @Test
    void ak27_gleicheZeichenfolgeGleicherPlatzhalter_verschiedeneVerschiedene() {
        assertEquals("Tel. [[TELEFON_1]], Fax [[TELEFON_1]]", pseudonym("Tel. " + N2 + ", Fax " + N2));
        assertEquals("Tel. [[TELEFON_1]], Fax [[TELEFON_2]]", pseudonym("Tel. " + N1 + ", Fax " + N2));
        assertEquals("[[TELEFON_1]] und [[TELEFON_1]] und [[TELEFON_2]]",
                pseudonym(N3 + " und " + N3 + " und " + nullNull49Form()));
    }

    // ------------------------------------------------------------------ G-7 (Plan Kapitel 10)

    @Test
    void bekannteGrenze_g7_verschiedeneSchreibweisenDerselbenNummer_habenVerschiedenePlatzhalter() {
        String a = N2;
        String b = SynthetischeTelefon.B_030 + "/" + SynthetischeTelefon.B_23125 + "123";
        String c = N3;
        String text = "Tel. " + a + ", Tel. " + b + ", Tel. " + c + ", Tel. " + a;
        assertEquals("Tel. [[TELEFON_1]], Tel. [[TELEFON_2]], Tel. [[TELEFON_3]], Tel. [[TELEFON_1]]",
                pseudonym(text));
        // die Vorwahl- und Durchwahlstruktur geht im Platzhalter verloren, das Kontextwort zeigt nur die Art
        assertEquals("Fax [[TELEFON_1]]", pseudonym("Fax " + a));
        assertEquals("Mobil [[TELEFON_1]]", pseudonym("Mobil " + a));
    }

    // ------------------------------------------------------------------ Grenzen aus den Nachtraegen zu T-3 und T-4

    @Test
    void bekannteGrenze_n1_nullNull49OhneTrennerUndOhneKontextwort_bleibtStehen() {
        // Nachtrag zu T-3, Nr. 1: Ohne Trennzeichen hinter 0049 und ohne Kontextwort ist es eine Ziffernfolge
        String ohneTrenner = SynthetischeTelefon.NULL49 + SynthetischeTelefon.B_030 + SynthetischeTelefon.B_23125
                + "123";
        for (String text : List.of(ohneTrenner, "Nummer " + ohneTrenner + " im Satz", ohneTrenner + ".")) {
            assertEquals(0, telefonFunde(text).size(), "kein Fund des Features");
        }
        // mit Kontextwort bleibt es ein Fund; mit Trenner ist es auch ohne Kontextwort einer
        List<Finding> mitKontext = telefonFunde("Tel. " + ohneTrenner);
        assertEquals(1, mitKontext.size());
        assertEquals(ohneTrenner, mitKontext.get(0).originalValue());
        assertEquals(1, telefonFunde("Ruf " + nullNull49Form() + " an").size());
    }

    @Test
    void bekannteGrenze_n2_plus49DirektHintereinerZifferOderEinemBuchstaben_bleibtStehen() {
        List<String> texte = List.of("x" + N3, "A" + N3, "1" + N3, "ID-" + N3, "/" + N3, "\\" + N3, "a@" + N3,
                "#" + N3, "9" + nullNull49Form());
        for (int i = 0; i < texte.size(); i++) {
            assertEquals(0, telefonFunde(texte.get(i)).size(), "Fall " + i + ": kein Fund des Features");
        }
        assertEquals(1, telefonFunde("(" + N3 + ")").size(), "Klammer davor ist kein Wortzeichen");
        assertEquals(1, telefonFunde("Tel:" + N3).size(), "mit Kontextwort davor ein Fund");
    }

    @Test
    void bekannteGrenze_n3_restEinerNummerHinterPfadMitLeerzeichen_bleibtStehen() {
        // Nachtrag zu T-3, Nr. 3: Der Pfad-Fund endet am ersten Leerzeichen; der Rest steht im Klartext da
        String rest = N3.substring(3);
        String text = "Datei D:\\Tel\\" + N3 + ".txt ist da";
        List<Finding> alle = scan(text);
        assertEquals(1, alle.size(), "nur der Pfad-Fund");
        assertEquals(FindingType.PFAD, alle.get(0).type());
        assertEquals(0, telefonFunde(text).size(), "kein Fund des Features");
        assertTrue(pseudonym(text).contains(rest), "der Rest der Nummer bleibt im Klartext");
        String unix = "Pfad /tel/" + N3 + " ende";
        assertEquals(0, telefonFunde(unix).size());
        assertTrue(pseudonym(unix).contains(rest), "auch beim Unix-Pfad");
    }

    @Test
    void bekannteGrenze_n4_telefonnummerVorBsnr_derBestandsfundSchuetztDieNummer_keinFundDesTyps() {
        // Nachtrag zu T-4, Nr. 4: Der BSNR-Erkenner liest sein Kontextwort auch rueckwaerts und deckt die Nummer ab
        String basis = "BSNR " + SynthetischeKvNummern.BSNR_BEKANNT;
        String text = "Tel. " + N2 + ", " + basis;
        List<Finding> alle = scan(text);
        assertEquals(0, telefonFunde(text).size(), "kein Fund vom Typ TELEFON");
        BitSet abgedeckt = abdeckung(alle);
        int nummer = text.indexOf(N2);
        for (int p = nummer; p < nummer + N2.length(); p++) {
            assertTrue(abgedeckt.get(p), "Position " + (p - nummer) + " der Nummer geschuetzt");
        }
        assertFalse(pseudonym(text).contains(N2), "die Nummer steht nicht mehr im Klartext");
    }

    // ------------------------------------------------------------------ AK-33: Determinismus und Randfaelle

    @Test
    void ak33_gleicherTextGleicheFundliste_sortiertUeberlappungsfrei() {
        String text = alles();
        assertEquals(scan(text), scan(text));
        assertEquals(new TelefonRecognizer().detect(text), new TelefonRecognizer().detect(text));
        assertEquals(TextScanner.standard().scan(text), SCANNER.scan(text), "zwei Scanner gleich");
    }

    @Test
    void ak33_leerNullLeerraum() {
        for (String text : List.of("", " ", "\n", " \t\r\n " + (char) 0x2028 + " ")) {
            assertEquals(List.of(), new TelefonRecognizer().detect(text));
            assertEquals(List.of(), telefonFunde(text));
            assertEquals(List.of(), TelefonStand.ohneTelefonFunde(scan(text)));
        }
        assertEquals("text", assertThrows(NullPointerException.class, () -> new TelefonRecognizer().detect(null))
                .getMessage());
        assertThrows(NullPointerException.class, () -> SCANNER.scan(null));
    }

    @Test
    void ak33_emojiDirektVorUndHinterDerNummer_keinFundMitteInEinemSurrogatpaar_dazwischenKeinFund() {
        for (String text : List.of(EMOJI + "Tel. " + N2 + EMOJI, "x " + EMOJI + N3 + EMOJI + " y")) {
            List<Finding> funde = telefonFunde(text);
            assertEquals(1, funde.size(), "genau ein Fund");
            Finding f = funde.get(0);
            assertFalse(Character.isLowSurrogate(text.charAt(f.start())), "Anfang im Surrogatpaar");
            assertFalse(Character.isHighSurrogate(text.charAt(f.end() - 1)), "Ende im Surrogatpaar");
            assertFalse(f.end() < text.length() && Character.isLowSurrogate(text.charAt(f.end())),
                    "Ende mitten im Surrogatpaar");
        }
        assertEquals(0, telefonFunde("Tel. " + EMOJI + N2).size(), "Emoji zwischen Kontextwort und Nummer");
    }

    @Test
    void ak33_kontextwortMitLocaleRoot_grossschreibungGilt_dotIFaelltNichtAufDenTuerkischenFall() {
        assertEquals(1, telefonFunde("TELEFON " + N1).size(), "Grossbuchstaben");
        assertEquals(1, telefonFunde("R" + (char) 0xDC + "CKRUF " + N1).size(), "Umlaut gross");
        assertEquals(1, telefonFunde("r" + UE + "ckruf unter " + N1).size());
        // ein grosses I mit Punkt (U+0130) im Kontextwort macht es nicht zum Kontextwort (G-14)
        assertEquals(0, telefonFunde("Mob" + (char) 0x130 + "l " + N1).size());
        assertEquals(0, telefonFunde("TELEFON".replace('E', (char) 0x130) + " " + N1).size());
    }

    // ------------------------------------------------------------------ AK-38: Javadoc nennt D-4 bis D-10, jede G-n

    private static final Path PAKET = Path.of("src", "main", "java", "de", "skillshield", "core", "recognizer",
            "telefon");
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
    void javadoc_nenntDieRegelnD4BisD10() {
        String paket = quelltexte(PAKET);
        List<String> fehlend = new ArrayList<>();
        for (int n = 4; n <= 10; n++) {
            if (!nenntMarke(paket, "D-" + n)) {
                fehlend.add("D-" + n);
            }
        }
        assertEquals(List.of(), fehlend, "Regeln, die das Javadoc des Pakets nicht nennt");
    }

    @Test
    void javadoc_nenntJedeBekannteGrenzeG1BisG17() {
        String paket = quelltexte(PAKET);
        List<String> fehlend = new ArrayList<>();
        for (int n = 1; n <= 17; n++) {
            if (!nenntMarke(paket, "G-" + n)) {
                fehlend.add("G-" + n);
            }
        }
        assertEquals(List.of(), fehlend, "Grenzen, die das Javadoc des Pakets nicht nennt (AK-38)");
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
    void grenzeZuTest_jedeGrenzeG1BisG17UndDieVierNachtragsgrenzenHabenEinenTestBekannteGrenze() {
        String quellen = lies("TelefonGrenzenTest.java") + "\n" + lies("TelefonGesamtTest.java");
        List<String> grenzen = new ArrayList<>();
        for (int n = 1; n <= 17; n++) {
            grenzen.add("g" + n);
        }
        grenzen.addAll(List.of("n1", "n2", "n3", "n4"));
        List<String> fehlend = new ArrayList<>();
        for (String g : grenzen) {
            if (!quellen.contains("void bekannteGrenze_" + g + "_")) {
                fehlend.add(g);
            }
        }
        assertEquals(List.of(), fehlend, "Grenzen ohne Test bekannteGrenze");
        assertEquals(21, grenzen.size());
    }

    private static String lies(String datei) {
        try {
            return Files.readString(TESTBAUM.resolve(datei), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Testquelle nicht lesbar", e);
        }
    }
}
