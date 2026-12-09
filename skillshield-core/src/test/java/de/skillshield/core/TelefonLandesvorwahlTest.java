package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.ConfidenceLevel;
import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.telefon.TelefonRecognizer;
import de.skillshield.core.recognizer.telefon.TelefonTypen;
import de.skillshield.core.reidentify.Reidentifier;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Landesvorwahl ohne Kontextwort (Anforderung D-6; AK-10 bis AK-14, die Teile von AK-15 bis AK-17 ohne Kontextwort,
 * AK-22 und AK-33), geprueft ueber {@code TextScanner.standard()} und den {@link TelefonRecognizer}. Genau ein Fund
 * heisst: Typ TELEFON, Originalwert, Bereich, Konfidenz 0,90, Stufe sicher, Quelle {@code telefon-landesvorwahl}.
 * Alle Nummern sind erfunden (Bereiche {@code 0123}, {@code 030 23125}); Ziffernfolgen ab neun Stellen entstehen
 * zur Laufzeit ({@link SynthetischeTelefon}). Meldungen nennen nur Fall-Indizes und Zahlen, nie eine Nummer.
 *
 * <p>Stand T-4: Ein Fall mit Kontextwort davor ({@code Tel:+49 ...}) liefert die Quelle {@code telefon-kontext}
 * (D-9); in T-3, vor den Kontextwoertern, war es {@code telefon-landesvorwahl}, und der Fall ist umgestellt.
 */
class TelefonLandesvorwahlTest {

    private static final String N2 = SynthetischeTelefon.N2;
    private static final String N3 = SynthetischeTelefon.N3;
    private static final String UE = String.valueOf((char) 0xFC);
    private static final String EMOJI = new String(Character.toChars(0x1F600));
    private static final TextScanner SCANNER = TextScanner.standard();

    private static List<Finding> telefonFunde(String text) {
        List<Finding> liste = new ArrayList<>();
        for (Finding f : SCANNER.scan(text)) {
            if (TelefonTypen.istTelefontyp(f.type())) {
                liste.add(f);
            }
        }
        return liste;
    }

    /** Genau ein Fund des Features ueber {@code nummer} (erstes Vorkommen), mit allen Feldern nach D-9. */
    private static void genauEinFund(String fall, String text, String nummer) {
        genauEinFund(fall, text, nummer, TelefonRecognizer.QUELLE_LANDESVORWAHL);
    }

    /** Wie {@link #genauEinFund(String, String, String)}, mit der erwarteten Quelle (D-9). */
    private static void genauEinFund(String fall, String text, String nummer, String quelle) {
        List<Finding> funde = telefonFunde(text);
        assertEquals(1, funde.size(), fall + ": Zahl der Funde");
        Finding f = funde.get(0);
        int start = text.indexOf(nummer);
        assertTrue(start >= 0, fall + ": Testtext passt nicht zur Nummer");
        assertEquals(start, f.start(), fall + ": Start");
        assertEquals(start + nummer.length(), f.end(), fall + ": Ende");
        assertTrue(nummer.equals(f.originalValue()), fall + ": Originalwert");
        assertTrue(f.originalValue().equals(text.substring(f.start(), f.end())), fall + ": Teilstring-Invariante");
        assertEquals(TelefonTypen.TELEFON, f.type(), fall + ": Typ");
        assertEquals(0.90, f.confidence(), fall + ": Konfidenz");
        assertEquals(ConfidenceLevel.SICHER, ConfidenceLevel.of(f.confidence()), fall + ": Stufe");
        assertEquals(quelle, f.source(), fall + ": Quelle");
    }

    private static void keinFund(String fall, String text) {
        assertEquals(0, telefonFunde(text).size(), fall + ": Zahl der Funde des Features");
    }

    // ------------------------------------------------------------------ AK-10

    @Test
    void ak10_referenz_einFundUndPlatzhalter() {
        String text = "Bitte unter " + N3 + " zur" + UE + "ckrufen.";
        genauEinFund("ak10-referenz", text, N3);
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, SCANNER.scan(text));
        assertTrue(("Bitte unter [[TELEFON_1]] zur" + UE + "ckrufen.").equals(p.text()), "pseudonymisierter Text");
        assertTrue(text.equals(new Reidentifier().restore(p.text(), p.mapping()).text()), "Roundtrip");
    }

    @Test
    void ak10_weitereFormen_jeEinFund() {
        List<String> nummern = List.of(SynthetischeTelefon.NULL49 + " 30 " + SynthetischeTelefon.B_23125 + " 123",
                "+49 (0) 30 23125-123", "+49-30-23125123", SynthetischeTelefon.landesvorwahl123(), "+49 30 231",
                "+49 (0) 30 23125123", "+49(0)30-23125-123", SynthetischeTelefon.landesvorwahlOhneTrenner(),
                SynthetischeTelefon.referenzMitLandesvorwahl(), "+49 30 23125123".replace(' ', (char) 0xA0));
        for (int i = 0; i < nummern.size(); i++) {
            String n = nummern.get(i);
            genauEinFund("ak10-mitte-" + i, "Bitte " + n + " pruefen.", n);
            genauEinFund("ak10-anfang-" + i, n + " ist die Nummer", n);
            genauEinFund("ak10-ende-" + i, "Die Nummer ist " + n, n);
            genauEinFund("ak10-allein-" + i, n, n);
        }
    }

    @Test
    void ak10_anzahlDerZiffernNachDerLandesvorwahl_fuenfBisDreizehn() {
        for (int n = 5; n <= 13; n++) {
            genauEinFund("plus-" + n, "Ruf +49 " + SynthetischeTelefon.ziffern(n) + " an", "+49 "
                    + SynthetischeTelefon.ziffern(n));
            genauEinFund("null-" + n, "Ruf 0049 " + SynthetischeTelefon.ziffern(n) + " an", "0049 "
                    + SynthetischeTelefon.ziffern(n));
        }
    }

    // ------------------------------------------------------------------ Aenderung von D-6: 0049 braucht einen Trenner

    @Test
    void aenderungD6_nullNull49OhneTrenner_keinFund_auchHinterKvWort() {
        for (int n : new int[] {5, 9, 10}) {
            String folge = SynthetischeTelefon.NULL49 + SynthetischeTelefon.ziffern(n);
            keinFund("ohne-trenner-" + n, folge);
            keinFund("im-satz-" + n, "Die Kennung " + folge + " steht im Log.");
            for (String kv : List.of("LANR", "IK", "BSNR", "KVNR")) {
                keinFund("kv-" + kv + "-" + n, kv + " " + folge + " ist gesetzt");
            }
        }
        keinFund("langer-rest", SynthetischeTelefon.NULL49 + SynthetischeTelefon.B_030 + SynthetischeTelefon.B_23125
                + "123");
    }

    @Test
    void aenderungD6_nullNull49MitTrennerOderNullInKlammern_einFund_plus49BleibtOhneTrenner() {
        String rest = SynthetischeTelefon.B_030.substring(1) + " " + SynthetischeTelefon.B_23125 + "123";
        genauEinFund("leerzeichen", "Ruf 0049 " + rest + " an", "0049 " + rest);
        genauEinFund("geschuetzt", "Ruf 0049" + (char) 0xA0 + rest + " an", "0049" + (char) 0xA0 + rest);
        genauEinFund("strich", "Ruf 0049-" + rest + " an", "0049-" + rest);
        genauEinFund("schraeg", "Ruf 0049/" + rest + " an", "0049/" + rest);
        genauEinFund("null-in-klammern", "Ruf 0049(0)" + rest + " an", "0049(0)" + rest);
        genauEinFund("null-in-klammern-leer", "Ruf 0049 (0) " + rest + " an", "0049 (0) " + rest);
        genauEinFund("plus-ohne-trenner", "Ruf " + SynthetischeTelefon.landesvorwahlOhneTrenner() + " an",
                SynthetischeTelefon.landesvorwahlOhneTrenner());
    }

    // ------------------------------------------------------------------ AK-11

    @Test
    void ak11_zuWenigeUndZuVieleZiffern_keinFund_keinTeilfund() {
        List<String> texte = new ArrayList<>(List.of("+49", "+49 30", "+49 30 23", "0049", "0049 30 23",
                "Nur +49 allein", "Nur 0049 allein", "+49 30 23 Tage", "0049 30 23 ok"));
        for (int n : List.of(14, 15, 17, 18, 40)) {
            texte.add("Ruf +49 " + SynthetischeTelefon.ziffern(n) + " an");
            texte.add("Ruf 0049 " + SynthetischeTelefon.ziffern(n) + " an");
            texte.add("Ruf +49 " + SynthetischeTelefon.gruppiert(n, 3) + " an");
        }
        for (int i = 0; i < texte.size(); i++) {
            keinFund("ak11-" + i, texte.get(i));
        }
    }

    @Test
    void ak11_vierZiffernSindZuWenig_fuenfSindGenug() {
        keinFund("vier", "+49 " + SynthetischeTelefon.ziffern(4));
        genauEinFund("fuenf", "+49 " + SynthetischeTelefon.ziffern(5), "+49 " + SynthetischeTelefon.ziffern(5));
    }

    // ------------------------------------------------------------------ AK-12

    @Test
    void ak12_andereLaenderOhneKontextwort_keinFund_g4() {
        List<String> nummern = SynthetischeTelefon.fremdeLaender();
        assertEquals(5, nummern.size());
        for (int i = 0; i < nummern.size(); i++) {
            keinFund("ak12-" + i, nummern.get(i));
            keinFund("ak12-satz-" + i, "Die Nummer " + nummern.get(i) + " wurde notiert.");
        }
    }

    // ------------------------------------------------------------------ AK-13

    @Test
    void ak13_grenzeDavor_keinFund() {
        String d = "\\";
        List<String> texte = List.of("x" + N3, "A" + SynthetischeTelefon.NULL49 + " 30 23125 123", "1" + N3,
                "ID-" + N3, "/" + N3, d + SynthetischeTelefon.NULL49 + " 30 23125 123", "a@" + N3, "#" + N3,
                "ID." + N3, "ID_" + N3, "ID" + N3);
        for (int i = 0; i < texte.size(); i++) {
            keinFund("ak13-davor-" + i, texte.get(i));
        }
    }

    @Test
    void ak13_grenzeDahinter_keinFund() {
        List<String> texte = List.of("0049abc", N3 + "abc", N3 + "_x", N3 + "x", N3 + UE, "0049 30 23125 123abc",
                N3 + "9x", N3 + (char) 0x660);
        for (int i = 0; i < texte.size(); i++) {
            keinFund("ak13-dahinter-" + i, texte.get(i));
        }
    }

    @Test
    void ak13_umgebendeZeichen_einFundOhneDieZeichen() {
        genauEinFund("klammer", "(" + N3 + ")", N3);
        genauEinFund("anfuehrung", "\"" + N3 + "\"", N3);
        // Umgestellt durch telefonnummern-erkennung T-4: alte Erwartung (Stand T-3) Quelle telefon-landesvorwahl; neue
        // Erwartung telefon-kontext, weil Tel: ein Kontextwort ist (D-9: Kontextwort und +49 gilt telefon-kontext).
        // Bereich und Konfidenz bleiben gleich.
        genauEinFund("doppelpunkt", "Tel:" + N3, N3, TelefonRecognizer.QUELLE_KONTEXT);
        genauEinFund("komma", N3 + ",", N3);
        genauEinFund("punkt", "Ruf " + N3 + ".", N3);
        genauEinFund("semikolon", N3 + "; danach", N3);
        genauEinFund("zeilenanfang", "Zeile eins\n" + N3 + "\nZeile drei", N3);
        genauEinFund("tab", "Ruf\t" + N3, N3);
    }

    // ------------------------------------------------------------------ AK-14

    @Test
    void ak14_zahlenMitPlus_keinFund() {
        List<String> texte = List.of("+49 Tage", "+49%", "Preis +49,90 EUR", "Diff +49 / -12", "+4,9", "+49.123.456",
                "+30 Tage", "Wert +12345", "Wert +49", "+49x", "+49-", "+49 -", "+49 / -12 Tage", "a +49. b");
        for (int i = 0; i < texte.size(); i++) {
            keinFund("ak14-" + i, texte.get(i));
        }
    }

    // ------------------------------------------------------------------ AK-15 bis AK-17 (ohne Kontextwort)

    @Test
    void ak15_ohneKontextwortUndOhnePlus49_keinFund_g1() {
        List<String> texte = List.of("Wert " + SynthetischeTelefon.N1 + " Ende", "Wert " + N2 + " Ende",
                "Wert 0123/" + "456789 Ende", "Wert (0123) " + "456789 Ende", "Wert 01234 " + "567890 Ende",
                "Wert " + SynthetischeTelefon.ohneTrenner() + " Ende", "Wert " + SynthetischeTelefon.REFERENZ,
                "Den Kollegen erreichen Sie " + SynthetischeTelefon.N1 + ".");
        for (int i = 0; i < texte.size(); i++) {
            keinFund("ak15-" + i, texte.get(i));
        }
    }

    @Test
    void ak16_datumUndUhrzeitOhneKontextwort_keinFund() {
        List<String> texte = List.of("Stand 2026-02-12 10:30", "Am 12-02-2026 war es", "Am 12/02/2026 war es",
                "Am 2026/02/12 war es", "Am 12.02.2026 war es", "Um 10:30:45 Uhr", "Datum 2026-13-45");
        for (int i = 0; i < texte.size(); i++) {
            keinFund("ak16-" + i, texte.get(i));
        }
    }

    @Test
    void ak16_datumsformAmAnfangDerKette_istKeinFund_p4_g16() {
        // Mit 0049 als Jahr bilden die ersten drei Gruppen eine plausible Datumsform: Die ganze Kette ist kein Fund,
        // obwohl sie neun Ziffern nach der Landesvorwahl hat (P-4). Mit Tag 32 ist es kein Datum mehr, dann gilt D-6.
        keinFund("p4-datum", "Ruf 0049-12-30 " + SynthetischeTelefon.B_23125 + " an");
        genauEinFund("p4-kein-datum", "Ruf 0049-12-32 " + SynthetischeTelefon.B_23125 + " an",
                "0049-12-32 " + SynthetischeTelefon.B_23125);
        keinFund("p4-nur-vorwahl", "Ruf " + SynthetischeTelefon.NULL49);
    }

    @Test
    void ak17_kennungenVersionenCodes_keinFund() {
        List<String> texte = List.of("Ticket #48213", "#48213", "CHG0012345", "INC0004711", "Version 4.2", "4.2.1",
                "v4.2.1-rc1", "1.2.3.4.5", "2001:db8::1", "Port 1521", ":1521", "0x80070005", "Fehler 80070005",
                "HTTP 404", "SHA-256", "UTF-8", "TLS-1.2", "COVID-19", "512 MB", "1.024,50 EUR", "PLZ 39104",
                "00494f2a-1b2c-4d3e-8f4a-5b6c7d8e9f00", "Windows-10", "[[TELEFON_1]]", "[[TELEFON_12]]");
        for (int i = 0; i < texte.size(); i++) {
            keinFund("ak17-" + i, texte.get(i));
        }
    }

    // ------------------------------------------------------------------ AK-22

    @Test
    void ak22_bestandsfundeBleibenUnveraendert_undDerFundDesFeaturesKommtDazu() {
        List<String> basen = List.of("Passwort: Sommer2026!", "Server=db01;Database=Demo;",
                "Mail an anna@kv-beispiel.example", "Adresse 192.0.2.10", "Seite https://wiki.kv-beispiel.example/x");
        for (int i = 0; i < basen.size(); i++) {
            String basis = basen.get(i);
            String text = basis + " " + N3;
            List<Finding> ohne = SCANNER.scan(basis);
            List<Finding> mit = SCANNER.scan(text);
            assertFalse(ohne.isEmpty(), "ak22-" + i + ": Basis hat einen Fund");
            for (Finding f : ohne) {
                assertTrue(mit.contains(f), "ak22-" + i + ": Bestandsfund feldgleich");
            }
            assertEquals(ohne.size() + 1, mit.size(), "ak22-" + i + ": genau ein Fund mehr");
            genauEinFund("ak22-" + i, text, N3);
        }
    }

    @Test
    void ak22_nummerInUrl_nurDerUrlFund_g5() {
        String text = "Mehr unter https://wiki.kv-beispiel.example/tel/+49-30-23125123 und gut";
        List<Finding> funde = SCANNER.scan(text);
        assertEquals(1, funde.size());
        assertEquals(FindingType.URL, funde.get(0).type());
        keinFund("ak22-url", text);
    }

    // ------------------------------------------------------------------ AK-33

    @Test
    void ak33_leerNullLeerraum() {
        assertEquals(List.of(), new TelefonRecognizer().detect(""));
        assertEquals(List.of(), new TelefonRecognizer().detect("   \n\t  "));
        NullPointerException e = assertThrows(NullPointerException.class, () -> new TelefonRecognizer().detect(null));
        assertEquals("text", e.getMessage());
    }

    @Test
    void ak33_emojiDirektVorUndHinterDerNummer_keinFundBeginntOderEndetImSurrogatpaar() {
        String text = EMOJI + N3 + EMOJI;
        genauEinFund("emoji", text, N3);
        Finding f = telefonFunde(text).get(0);
        assertFalse(Character.isLowSurrogate(text.charAt(f.start())), "Anfang im Surrogatpaar");
        assertFalse(Character.isLowSurrogate(text.charAt(f.end())), "Ende im Surrogatpaar");
        keinFund("emoji-im-wort", "a" + EMOJI + "b");
    }

    @Test
    void ak33_nichtAsciiZiffern_keinFundKeinTeilfund() {
        String arabisch = "" + (char) 0x660 + (char) 0x661 + (char) 0x662 + (char) 0x663 + (char) 0x664;
        String breit = "" + (char) 0xFF10 + (char) 0xFF11 + (char) 0xFF12 + (char) 0xFF13 + (char) 0xFF14;
        keinFund("arabisch", "+49 " + arabisch);
        keinFund("breit", "+49 " + breit + breit);
        keinFund("ascii-dann-arabisch", "+49 30 " + SynthetischeTelefon.B_23125 + arabisch);
        keinFund("ascii-dann-breit", SynthetischeTelefon.NULL49 + " 30 23125" + breit);
        keinFund("arabisch-davor", arabisch + N3);
    }

    @Test
    void ak33_deterministisch_sortiert_ueberlappungsfrei() {
        String text = "A " + N3 + " B " + SynthetischeTelefon.NULL49 + " 30 23125 123 C +49 30 231 D";
        List<Finding> erste = new TelefonRecognizer().detect(text);
        assertEquals(erste, new TelefonRecognizer().detect(text));
        assertEquals(3, erste.size());
        for (int i = 1; i < erste.size(); i++) {
            assertTrue(erste.get(i - 1).end() <= erste.get(i).start(), "ueberlappungsfrei");
        }
        for (Finding f : erste) {
            assertTrue(text.substring(f.start(), f.end()).equals(f.originalValue()), "Teilstring-Invariante");
        }
        assertThrows(UnsupportedOperationException.class, () -> erste.add(erste.get(0)), "unveraenderlich");
    }

    /**
     * Eigenschaftstest (Plan 1.7, Voraussetzung der Eigenschaft (e) des Scanners): Die Kandidaten des Erkenners sind
     * ueber alle Korpora und Generatoren sortiert und ueberlappungsfrei, erfuellen die Teilstring-Invariante und haben
     * Typ, Konfidenz und Quelle nach D-9.
     */
    @Test
    void eigenschaft_kandidatenSortiertUeberlappungsfrei_ueberKorporaUndGeneratoren() {
        final int probe = 4000;
        List<String> texte = new ArrayList<>(TelefonPruefstand.negativSaetze());
        texte.addAll(TelefonPruefstand.grenzfaelle());
        TelefonPositivKorpus.faelle().forEach(f -> texte.add(f.text()));
        TelefonNegativGenerator.wortlauf(TelefonNegativGenerator.SEED_WORT, probe).texte().forEach(texte::add);
        TelefonNegativGenerator.kontextlauf(TelefonNegativGenerator.SEED_KONTEXT, probe).texte()
                .forEach(texte::add);
        List<TelefonPositivGenerator.Lauf> laeufe = List.of(
                TelefonPositivGenerator.kontext(TelefonPositivGenerator.SEED_KONTEXT, probe),
                TelefonPositivGenerator.landesvorwahl(TelefonPositivGenerator.SEED_LANDESVORWAHL, probe),
                TelefonPositivGenerator.durchwahl(TelefonPositivGenerator.SEED_DURCHWAHL, probe));
        for (TelefonPositivGenerator.Lauf lauf : laeufe) {
            lauf.texte().forEach(t -> texte.add(t.text()));
        }
        TelefonRecognizer erkenner = new TelefonRecognizer();
        int funde = 0;
        for (int i = 0; i < texte.size(); i++) {
            String text = texte.get(i);
            List<Finding> liste = erkenner.detect(text);
            funde += liste.size();
            for (int k = 0; k < liste.size(); k++) {
                Finding f = liste.get(k);
                assertTrue(k == 0 || liste.get(k - 1).end() <= f.start(), "Text " + i + ": nicht sortiert/frei");
                assertTrue(text.substring(f.start(), f.end()).equals(f.originalValue()), "Text " + i + ": Invariante");
                assertEquals(TelefonTypen.TELEFON, f.type());
                // Umgestellt durch telefonnummern-erkennung T-4: alte Erwartung (Stand T-3) Quelle
                // telefon-landesvorwahl, Konfidenz 0,90; neue Erwartung eine der drei Quellen, Konfidenz nach D-9
                boolean durchwahl = TelefonRecognizer.QUELLE_DURCHWAHL.equals(f.source());
                assertEquals(durchwahl ? 0.85 : 0.90, f.confidence());
                assertTrue(durchwahl || TelefonRecognizer.QUELLE_KONTEXT.equals(f.source())
                        || TelefonRecognizer.QUELLE_LANDESVORWAHL.equals(f.source()), "Text " + i + ": Quelle");
            }
        }
        assertTrue(funde > 4000, "die Menge enthaelt Landesvorwahl-Nummern, Zahl " + funde);
    }

    /**
     * Vergleich mit der Referenzlesung des Pruefstands ({@link TelefonPruefstand#referenz(String)}), dem Massstab des
     * Erkenners (Plan 7.3): Auf zufaelligen kurzen Texten aus einem kleinen Alphabet ohne Kontextwoerter (Ziffern,
     * Plus, Trenner, Klammern, Punkt, Tabulator, Zeilenumbruch, Buchstaben ohne Wortbildung, geschuetztes Leerzeichen,
     * Nicht-ASCII-Ziffer, Emoji) liefern beide genau dieselben Funde. Fester Seed; Meldungen nennen nur den Index.
     */
    @Test
    void referenzvergleich_zufallstexteOhneKontextwort_gleicheFundeWieDieReferenzlesung() {
        String[] alphabet = {"+", "+", "4", "9", "4", "9", "0", "0", "0", "1", "2", "3", "5", "7", " ", " ", " ", "-",
            "/", "(", ")", ".", ",", ":", "\t", "\n", "x", "_", String.valueOf((char) 0xA0), "(0)",
            String.valueOf((char) 0x660), EMOJI, "+49", "0049", "+49 ", " 30 "};
        java.util.Random zufall = new java.util.Random(20261209L);
        TelefonRecognizer erkenner = new TelefonRecognizer();
        int mitFund = 0;
        for (int i = 0; i < 100_000; i++) {
            StringBuilder sb = new StringBuilder();
            int laenge = 1 + zufall.nextInt(14);
            for (int k = 0; k < laenge; k++) {
                sb.append(alphabet[zufall.nextInt(alphabet.length)]);
            }
            String text = sb.toString();
            List<Finding> erwartet = TelefonPruefstand.referenz(text);
            List<Finding> ist = erkenner.detect(text);
            assertTrue(erwartet.equals(ist), "Text " + i + ": weicht von der Referenzlesung ab");
            mitFund += ist.isEmpty() ? 0 : 1;
        }
        assertTrue(mitFund > 300, "der Vergleich sieht genug Funde, Zahl " + mitFund);
    }

    // ------------------------------------------------------------------ Zwei Funde in einem Text, Platzhalter

    @Test
    void zweiNummernEinText_zweiPlatzhalter_gleicheNummerGleicherPlatzhalter() {
        String text = "A " + N3 + ", B " + SynthetischeTelefon.NULL49 + " 30 23125 123, C " + N3 + ".";
        List<Finding> funde = SCANNER.scan(text);
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        assertTrue("A [[TELEFON_1]], B [[TELEFON_2]], C [[TELEFON_1]].".equals(p.text()), "Platzhalter");
        assertTrue(text.equals(new Reidentifier().restore(p.text(), p.mapping()).text()), "Roundtrip");
    }
}
