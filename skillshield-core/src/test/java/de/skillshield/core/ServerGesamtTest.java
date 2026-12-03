package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.ServerStand;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.server.Ipv6Recognizer;
import de.skillshield.core.recognizer.server.ServerRecognizer;
import de.skillshield.core.recognizer.server.ServerTypen;
import de.skillshield.core.reidentify.ReidentificationResult;
import de.skillshield.core.reidentify.Reidentifier;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Gesamtnachweis des Features server-hosts-erkennung (Plan Kapitel 9, T-7; Anforderung AK-42 bis AK-46, AK-48): ein
 * Text mit je einem Fund jeder Art, Roundtrip ueber Positivkorpus und Referenz-Ticket, abgewaehlte Funde bleiben
 * Klartext, Determinismus und Randfaelle, Konsistenz und Strukturerhaltung der Platzhalter, Abgleich der Quellen mit
 * den Produktkonstanten und alle vier Kategorien des Pruefstands freigeschaltet. Alle Werte sind erfunden; Meldungen
 * nennen nur Namen, Zahlen und Typen, nie einen Text.
 */
class ServerGesamtTest {

    private static final String AT = SynthetischeServer.AT;
    private static final Pseudonymizer PSEUDONYMIZER = new Pseudonymizer();
    private static final Reidentifier REIDENTIFIER = new Reidentifier();
    private static final String EMOJI = new String(Character.toChars(0x1F600));

    private static List<Finding> scan(String text) {
        return TextScanner.standard().scan(text);
    }

    private static String pseudonym(String text) {
        return PSEUDONYMIZER.pseudonymize(text, scan(text)).text();
    }

    // ------------------------------------------------------------------ Pruefstand vollstaendig freigeschaltet

    @Test
    void aktiveKategorien_enthaltenAmEndeAlleVierKategorien() {
        assertEquals(Set.of("IPV6", "FQDN", "ORACLE", "ODBC"), Set.copyOf(ServerPruefstand.KATEGORIEN));
        assertEquals(Set.copyOf(ServerPruefstand.KATEGORIEN), ServerPruefstand.AKTIVE_KATEGORIEN);
        assertEquals(4, ServerPruefstand.AKTIVE_KATEGORIEN.size());
    }

    // ------------------------------------------------------------------ Quellen gegen Produktkonstanten

    @Test
    void serverStand_quellen_stimmenMitDenProduktkonstantenUeberein() {
        Set<String> produkt = Set.of(ServerRecognizer.QUELLE_FQDN, ServerRecognizer.QUELLE_JDBC_HOST,
                ServerRecognizer.QUELLE_JDBC_DIENST, ServerRecognizer.QUELLE_ODBC_HOST,
                ServerRecognizer.QUELLE_ODBC_DIENST, Ipv6Recognizer.QUELLE);
        assertEquals(6, produkt.size());
        assertEquals(produkt, Set.copyOf(ServerStand.QUELLEN));
        assertEquals(ServerStand.QUELLEN.size(), Set.copyOf(ServerStand.QUELLEN).size(), "keine Dopplung");
    }

    // ------------------------------------------------------------------ AK-46: ein Fund jeder Art

    private static String allesText() {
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

    @Test
    void ak46_textMitJederArt_liefertAlleFunde() {
        String text = allesText();
        List<Finding> funde = scan(text);
        Set<String> typen = new HashSet<>();
        for (Finding f : funde) {
            typen.add(f.type().name());
        }
        for (String erwartet : List.of("PFAD", "EMAIL", "IP", "URL", "KVNR", "LANR", "BSNR", "IK", "PASSWORT",
                "TOKEN", "HOST", "DBDIENST")) {
            assertTrue(typen.contains(erwartet), "Typ fehlt: " + erwartet);
        }
        long ipv6 = funde.stream().filter(f -> Ipv6Recognizer.QUELLE.equals(f.source())).count();
        assertEquals(1, ipv6, "ein IPv6-Fund");
        long ipv4 = funde.stream().filter(f -> "ipv4".equals(f.source())).count();
        assertEquals(1, ipv4, "ein IPv4-Fund");
        for (int i = 1; i < funde.size(); i++) {
            assertTrue(funde.get(i - 1).end() <= funde.get(i).start(), "Ueberlappung bei " + i);
        }
        for (Finding f : funde) {
            assertTrue(text.substring(f.start(), f.end()).equals(f.originalValue()), "Teilstring-Invariante");
        }
    }

    // ------------------------------------------------------------------ AK-43: Roundtrip

    private static void roundtrip(String id, String text) {
        PseudonymizationResult p = PSEUDONYMIZER.pseudonymize(text, scan(text));
        ReidentificationResult zurueck = REIDENTIFIER.restore(p.text(), p.mapping());
        assertTrue(text.equals(zurueck.text()), id + ": Roundtrip nicht zeichengleich");
        assertTrue(zurueck.unresolved().isEmpty(), id + ": unaufgeloeste Platzhalter");
    }

    @Test
    void ak43_roundtrip_ueberPositivkorpusUndReferenzTicket_zeichengleich() {
        roundtrip("Referenz-Ticket", SynthetischeServer.ticket());
        roundtrip("Gesamttext", allesText());
        for (ServerPositivKorpus.Fall fall : ServerPositivKorpus.faelle()) {
            roundtrip(fall.id(), fall.text());
        }
    }

    // ------------------------------------------------------------------ AK-44: Mensch entscheidet

    @Test
    void ak44_abgewaehlteFunde_bleibenKlartext_jederServerFundEinzeln() {
        String text = allesText();
        List<Finding> alle = scan(text);
        List<Finding> serverFunde = alle.stream().filter(ServerStand::istServerFund).toList();
        assertFalse(serverFunde.isEmpty(), "Server-Funde vorhanden");
        for (Finding abgewaehlt : serverFunde) {
            List<Finding> rest = new ArrayList<>(alle);
            rest.remove(abgewaehlt);
            String ersetzt = PSEUDONYMIZER.pseudonymize(text, rest).text();
            assertTrue(ersetzt.contains(abgewaehlt.originalValue()), "abgewaehlter Fund bleibt Klartext");
        }
        String ohneAlle = PSEUDONYMIZER.pseudonymize(text, ServerStand.ohneServerFunde(alle)).text();
        for (Finding f : serverFunde) {
            assertTrue(ohneAlle.contains(f.originalValue()), "kein Server-Fund uebergeben: Klartext");
        }
        String mitAllen = PSEUDONYMIZER.pseudonymize(text, alle).text();
        assertFalse(mitAllen.contains("app01.kvbsp.local"), "uebergebener FQDN ersetzt");
        assertFalse(mitAllen.contains("ABRPROD"), "uebergebener Dienst ersetzt");
    }

    // ------------------------------------------------------------------ AK-48: Determinismus und Randfaelle

    @Test
    void ak48_gleicherTextGleicheFundliste() {
        String text = allesText();
        assertEquals(scan(text), scan(text));
        assertEquals(new ServerRecognizer().detect(text), new ServerRecognizer().detect(text));
        assertEquals(new Ipv6Recognizer().detect(text), new Ipv6Recognizer().detect(text));
    }

    @Test
    void ak48_leererTextUndLeerraum_leereListe_nullIstNullPointerExceptionMitText() {
        for (String text : List.of("", " ", "\n", " \t\r\n " + (char) 0x2028 + " ")) {
            assertEquals(List.of(), new ServerRecognizer().detect(text));
            assertEquals(List.of(), new Ipv6Recognizer().detect(text));
            assertEquals(List.of(), ServerStand.ohneServerFunde(scan(text)));
        }
        assertEquals("text", assertThrows(NullPointerException.class, () -> new ServerRecognizer().detect(null))
                .getMessage());
        assertEquals("text", assertThrows(NullPointerException.class, () -> new Ipv6Recognizer().detect(null))
                .getMessage());
    }

    private static void pruefeEmoji(String id, String wert, String quelle) {
        for (String text : List.of(EMOJI + wert + EMOJI, "x " + EMOJI + wert + EMOJI + " y")) {
            List<Finding> funde = scan(text).stream().filter(f -> quelle.equals(f.source())).toList();
            assertEquals(1, funde.size(), id + ": genau ein Fund");
            Finding f = funde.get(0);
            assertTrue(f.originalValue().equals(wert), id + ": Wert");
            assertFalse(Character.isLowSurrogate(text.charAt(f.start())), id + ": Anfang im Surrogatpaar");
            assertFalse(Character.isHighSurrogate(text.charAt(f.end() - 1)), id + ": Ende im Surrogatpaar");
            assertFalse(f.end() < text.length() && Character.isLowSurrogate(text.charAt(f.end())),
                    id + ": Ende mitten im Surrogatpaar");
        }
    }

    @Test
    void ak48_emojiDirektVorUndHinterFqdnIpv6UndDienstname_keinFundMitteInEinemSurrogatpaar() {
        // Ein Emoji ist kein Wortzeichen; der Fund ist genau der Wert.
        pruefeEmoji("FQDN", "app01.kvbsp.local", "fqdn");
        pruefeEmoji("IPv6", SynthetischeServer.IPV6_KURZ, "ipv6");
        String dienstText = "Server=db01;Database=" + "Demo" + ";";
        List<Finding> funde = scan(EMOJI + dienstText + EMOJI);
        Finding dienst = funde.stream().filter(f -> "odbc-dienst".equals(f.source())).findFirst().orElseThrow();
        assertTrue(dienst.originalValue().equals("Demo"), "Dienstname");
        String jdbc = "jdbc:oracle:thin:" + AT + "db01:1521/ABRPROD";
        String text = EMOJI + jdbc + EMOJI;
        Finding jd = scan(text).stream().filter(f -> "jdbc-dienst".equals(f.source())).findFirst().orElseThrow();
        assertTrue(jd.originalValue().equals("ABRPROD"), "Dienstname hinter Emoji");
        assertFalse(Character.isHighSurrogate(text.charAt(jd.end() - 1)));
    }

    // ------------------------------------------------------------------ AK-42: Konsistenz und Struktur

    @Test
    void ak42_strukturBleibt_gleicheZeichenfolgeGleicherPlatzhalter_zaehlerUeberAlleTypen() {
        assertEquals("jdbc:oracle:thin:" + AT + "[[HOST_1]]:1521/[[DBDIENST_2]]",
                pseudonym(SynthetischeServer.JDBC_REFERENZ));
        assertEquals("Server=[[HOST_1]];Database=[[DBDIENST_2]];", pseudonym("Server=db01;Database=Demo;"));
        assertEquals("Server=tcp:[[HOST_1]],1433;Database=[[DBDIENST_2]];",
                pseudonym("Server=tcp:db01,1433;Database=Demo;"));
        assertEquals("Server=[[HOST_1]]\\SQLEXPRESS;Database=[[DBDIENST_2]];",
                pseudonym("Server=db01\\SQLEXPRESS;Database=Demo;"));
        assertEquals("jdbc:oracle:thin:" + AT + "//[[HOST_1]]:1521/[[DBDIENST_2]]",
                pseudonym("jdbc:oracle:thin:" + AT + "//db01:1521/ABRPROD"));
        assertEquals("Auf [[HOST_1]] und [[HOST_1]] sowie [[HOST_2]].",
                pseudonym("Auf app01.kvbsp.local und app01.kvbsp.local sowie app02.kvbsp.local."));
        assertEquals("Gateway [[IP_1]]/32 und [[IP_2]], [[IP_1]]/32",
                pseudonym("Gateway 2001:db8::/32 und " + SynthetischeServer.IPV6_KURZ + ", 2001:db8::/32"));
    }

    @Test
    void ak42_dieselbeZeichenfolgeAlsHostUndDienst_zweiNummern() {
        String ersetzt = pseudonym("Server=abc;Database=abc;");
        assertEquals("Server=[[HOST_1]];Database=[[DBDIENST_2]];", ersetzt);
    }

    @Test
    void ak42_kurznameUndFqdn_habenVerschiedenePlatzhalter_G5_ohneProfilIstNurDerFqdnFund() {
        String ersetzt = pseudonym("Auf dbsrv-ora01.kvbsp.local, nicht auf dbsrv-ora01.");
        assertEquals("Auf [[HOST_1]], nicht auf dbsrv-ora01.", ersetzt);
    }

    // ------------------------------------------------------------------ Grenze -> Test (Plan Kapitel 10, AK-53)

    private static final Path TESTBAUM = Path.of("src", "test", "java", "de", "skillshield", "core");
    private static final Path UI_TEST = Path.of("..", "skillshield-ui", "src", "test", "java", "de", "skillshield",
            "ui", "logik", "BeschriftungenTest.java");

    private static String quelltext(Path datei) {
        try {
            return Files.readString(datei, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Testquelle nicht lesbar", e);
        }
    }

    @Test
    void grenzeZuTest_jedeGrenzeG1BisG18HatEinenTestBekannteGrenze() {
        List<String> dateien = List.of("FqdnGrenzenTest.java", "OracleGrenzenTest.java", "OdbcGrenzenTest.java",
                "Ipv6GrenzenTest.java", "ServerProfilTest.java", "recognizer/TextScannerServerStufenTest.java",
                "recognizer/server/ServerWerttestTest.java");
        StringBuilder alle = new StringBuilder();
        for (String d : dateien) {
            alle.append(quelltext(TESTBAUM.resolve(d))).append('\n');
        }
        alle.append(quelltext(UI_TEST));
        String quellen = alle.toString();
        List<String> grenzen = new ArrayList<>();
        for (int n = 1; n <= 18; n++) {
            grenzen.add("g" + n);
        }
        grenzen.addAll(List.of("g13a", "g16a", "g16b"));
        List<String> fehlend = new ArrayList<>();
        for (String g : grenzen) {
            if (!quellen.contains("void bekannteGrenze_" + g + "_")) {
                fehlend.add(g);
            }
        }
        assertEquals(List.of(), fehlend, "Grenzen ohne Test bekannteGrenze");
        assertEquals(21, grenzen.size());
    }

    @Test
    void ak54_anleitungNenntFestEingebautesProfilUndAlleGrenzenMitRat() {
        String t = quelltext(Path.of("..", "docs", "betrieb", "profil-anleitung.md"));
        for (String p : List.of("Fest eingebaut und Profil", "`local`, `intern`, `lan`, `corp`", "IPv6",
                "Verbindungsziele", "praefix = srv-", "kontext = Server, Host", "**G-2,", "**G-3,", "**G-4,",
                "**G-6,", "**G-7,", "**G-9,", "**G-12,", "**G-13,", "**G-14 und G-16,",
                "**G-1,", "**G-13a,", "**G-16a,", "**G-16b,", "**G-17,", "**G-18,")) {
            assertTrue(t.contains(p), "Anleitung nennt: " + p);
        }
    }

    @Test
    void typnamenEntsprechenDerForm() {
        for (FindingType t : List.of(ServerTypen.HOST, ServerTypen.DBDIENST)) {
            assertTrue(t.name().matches("[A-Z][A-Z0-9]{0,31}"));
        }
    }
}
