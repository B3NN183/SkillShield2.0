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
import de.skillshield.core.recognizer.TextScannerStandServer;
import de.skillshield.core.recognizer.server.Ipv6Recognizer;
import de.skillshield.core.recognizer.server.ServerTypen;
import de.skillshield.core.reidentify.ReidentificationResult;
import de.skillshield.core.reidentify.Reidentifier;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Tests des {@link Ipv6Recognizer} (Plan server-hosts-erkennung, T-3; Anforderung AK-23 bis AK-27, AK-44, AK-45,
 * AK-48): Formen, Umgebung, Nicht-Funde, eingebettete IPv4, Pseudonymisierung, Mensch-entscheidet, Randfaelle.
 * Adressen nur aus {@code 2001:db8::/32} und {@code fe80::/10}; Meldungen nennen nie einen Text.
 */
class Ipv6RecognizerTest {

    private static final Ipv6Recognizer ERKENNER = new Ipv6Recognizer();

    private static List<String> werte(String text) {
        List<String> liste = new ArrayList<>();
        for (Finding f : ERKENNER.detect(text)) {
            liste.add(f.originalValue());
        }
        return liste;
    }

    // ------------------------------------------------------------------ AK-23: Formen

    static Stream<Arguments> formen() {
        return Stream.of(
                Arguments.of(SynthetischeServer.IPV6_VOLL, 0.90, ConfidenceLevel.SICHER),
                Arguments.of("2001:db8::1", 0.85, ConfidenceLevel.WAHRSCHEINLICH),
                Arguments.of("2001:DB8::8a2e:370:7334", 0.85, ConfidenceLevel.WAHRSCHEINLICH),
                Arguments.of("fe80::1", 0.85, ConfidenceLevel.WAHRSCHEINLICH),
                Arguments.of("2001:db8::", 0.85, ConfidenceLevel.WAHRSCHEINLICH),
                Arguments.of("2001:db8:1:2:3:4:5::", 0.85, ConfidenceLevel.WAHRSCHEINLICH),
                Arguments.of("::" + "2001:db8:1:2:3:4:5", 0.85, ConfidenceLevel.WAHRSCHEINLICH),
                Arguments.of("2001:DB8:85A3:0:0:8A2E:370:7334", 0.90, ConfidenceLevel.SICHER));
    }

    @ParameterizedTest
    @MethodSource("formen")
    void ak23_formen_genauEinFundMitTypBereichKonfidenzStufeUndQuelle(String adresse, double konfidenz,
            ConfidenceLevel stufe) {
        String text = "Adresse " + adresse + " im Netz";
        List<Finding> funde = ERKENNER.detect(text);
        assertEquals(1, funde.size());
        Finding f = funde.get(0);
        assertEquals(FindingType.IP, f.type());
        assertEquals(8, f.start());
        assertEquals(8 + adresse.length(), f.end());
        assertTrue(adresse.equals(f.originalValue()), "Originalwert");
        assertTrue(adresse.equals(text.substring(f.start(), f.end())), "Teilstring-Invariante");
        assertEquals(konfidenz, f.confidence());
        assertEquals(stufe, f.level());
        assertEquals("ipv6", f.source());
        assertEquals(Ipv6Recognizer.QUELLE, f.source());
        assertTrue(ServerTypen.istIpv6Fund(f));
    }

    @Test
    void ak23_amTextanfangUndTextende() {
        assertEquals(List.of("2001:db8::1"), werte("2001:db8::1"));
        assertEquals(List.of("2001:db8::1"), werte("a 2001:db8::1"));
        assertEquals(List.of("fe80::1"), werte("fe80::1 b"));
    }

    // ------------------------------------------------------------------ AK-24: Umgebung

    @Test
    void ak24_klammernPortPraefixZoneSatzende_gehoerenNichtZumFund() {
        assertEquals(List.of("2001:db8::1"), werte("[2001:db8::1]:8443"));
        assertEquals(List.of("2001:db8::"), werte("2001:db8::/32"));
        assertEquals(List.of("2001:db8::1"), werte("Gateway 2001:db8::1."));
        assertEquals(List.of("2001:db8::1", "2001:db8::2"), werte("2001:db8::1, 2001:db8::2"));
        assertEquals(List.of("fe80::1"), werte("fe80::1%eth0"));
        assertEquals(List.of("2001:db8::1"), werte("(2001:db8::1)"));
        assertEquals(List.of("2001:db8::1"), werte("\"2001:db8::1\""));
        assertEquals(List.of("2001:db8::1", "2001:db8::2"), werte("2001:db8::1;2001:db8::2"));
        assertEquals(List.of("2001:db8::1"), werte("2001:db8::1\n"));
    }

    @Test
    void ak24_dieKlammernUndDerPortBleibenStehen_nachDerPseudonymisierung() {
        String text = "[2001:db8::1]:8443 und fe80::1%eth0 und 2001:db8::/32";
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, TextScanner.standard().scan(text));
        assertTrue("[[[IP_1]]]:8443 und [[IP_2]]%eth0 und [[IP_3]]/32".equals(p.text()), "Struktur bleibt");
    }

    @Test
    void ak24_urlMitIpv6Literal_bleibtEinUrlFundDesBestands() {
        String text = "http://[2001:db8::1]/x";
        List<Finding> funde = TextScanner.standard().scan(text);
        assertEquals(1, funde.size());
        assertEquals(FindingType.URL, funde.get(0).type());
        assertEquals(0, funde.get(0).start());
        assertEquals(text.length(), funde.get(0).end());
        assertEquals(TextScannerStandServer.ALT.scan(text), funde);
    }

    // ------------------------------------------------------------------ AK-25: kein Fund

    static Stream<String> keinFund() {
        return Stream.of("::1", "::", "1::", "a::b", "dead::beef", "Add::Bad", "std::string", "Namespace::Klasse",
                "Foo::bar()", "12:30:45", "3:1", "Port:8080", "ab:cd", "00:1A:2B:3C:4D:5E", "00-1A-2B-3C-4D-5E",
                "2001:db8:85a3:0:0:8a2e:370", "2001:db8:85a3:0:0:8a2e:370:7334:1", "20010:db8::1",
                "2001::db8::1", "2026-02-12T10:30:45", "x2001:db8::1", "2001:db8::1x", ":2001:db8::1",
                "2001:db8::1:x", "Port:8080", "Zeit:12:30", "a:b:c", "MAC:00:1A:2B:3C:4D:5E", "Wert:12:30:45",
                "std::string:", "Foo::bar", "2001:db8:::1", "2001:db8:1:2:3:4:5:6::", "2001:db8::1:2:3:4:5:6:7",
                "2001:db8:1:2:3:4:5:6:7", "2001:db8:1:2:3:4:5", "-2001:db8::1", "2001:db8::1-", "_2001:db8::1",
                "2001:db8::1_", "2001:db8::1" + (char) 0xE4, (char) 0xE4 + "2001:db8::1");
    }

    @ParameterizedTest
    @MethodSource("keinFund")
    void ak25_keinFund(String text) {
        assertEquals(0, ERKENNER.detect(text).size(), "Treffer");
    }

    // ------------------------------------------------------------------ Nachtrag zu T-3: einzelner Doppelpunkt

    private static void pruefeFund(String text, String erwartet, int start) {
        List<Finding> funde = ERKENNER.detect(text);
        assertEquals(1, funde.size(), "Zahl der Funde");
        Finding f = funde.get(0);
        assertEquals(start, f.start(), "Anfang");
        assertEquals(start + erwartet.length(), f.end(), "Ende");
        assertTrue(erwartet.equals(f.originalValue()), "Originalwert");
        assertTrue(erwartet.equals(text.substring(f.start(), f.end())), "Teilstring-Invariante");
        assertEquals("ipv6", f.source());
    }

    @Test
    void nachtragT3_einzelnerDoppelpunktAmEnde_wirdAbgeschnitten_fundOhneDoppelpunkt() {
        pruefeFund("Antwort von 2001:db8::1: Zeit<1ms", "2001:db8::1", 12);
        pruefeFund("64 bytes from 2001:db8::1: icmp_seq=1", "2001:db8::1", 14);
        pruefeFund("ping 2001:db8::1:", "2001:db8::1", 5);
        pruefeFund("fe80::1:", "fe80::1", 0);
        pruefeFund("fe80::1:\n", "fe80::1", 0);
        pruefeFund("x 2001:db8::1:, y", "2001:db8::1", 2);
        pruefeFund("2001:db8:85a3:0:0:8a2e:370:7334: ok", SynthetischeServer.IPV6_VOLL, 0);
    }

    @Test
    void nachtragT3_wortMitEinzelnemDoppelpunktDavor_fundHinterDemDoppelpunkt() {
        pruefeFund("Adresse:2001:db8::1", "2001:db8::1", 8);
        pruefeFund("IP:2001:db8::1", "2001:db8::1", 3);
        pruefeFund("IPv6:fe80::1", "fe80::1", 5);
        pruefeFund("IPv6:fe80::1 ok", "fe80::1", 5);
        pruefeFund("Gateway:2001:db8::1: ok", "2001:db8::1", 8);
        pruefeFund("Adresse:2001:db8:85a3:0:0:8a2e:370:7334", SynthetischeServer.IPV6_VOLL, 8);
    }

    @Test
    void nachtragT3_diesechsBeispieleDerSicherheitspruefung_sindFunde() {
        pruefeFund("Antwort von 2001:db8::1: Zeit<1ms", "2001:db8::1", 12);
        pruefeFund("64 bytes from 2001:db8::1: icmp_seq=1", "2001:db8::1", 14);
        pruefeFund("ping 2001:db8::1:", "2001:db8::1", 5);
        pruefeFund("Adresse:2001:db8::1", "2001:db8::1", 8);
        pruefeFund("IP:2001:db8::1", "2001:db8::1", 3);
        pruefeFund("IPv6:fe80::1", "fe80::1", 5);
    }

    @Test
    void nachtragT3_gegenbeispiele_bleibenKeinFund() {
        for (String text : List.of("Port:8080", "12:30:45", "std::string", "00:1A:2B:3C:4D:5E", "a:b:c", "Zeit:12:30",
                "::1", "1::", "20010:db8::1", "fe80::1:x", "g2001:db8:ab:cd::1", "x1:db8::1", "v6:fe80::1", "MAC:00:1A:2B:3C:4D:5E", "Server:80",
                "Wert:1:2:3", "Uhrzeit:10:30:", "3:1:", "ab:cd:", "Foo::bar:", "Name::2001", "x2001:db8::1",
                "Adresse:fe8::1", "Adresse::1")) {
            assertEquals(0, ERKENNER.detect(text).size(), "Treffer, Text: " + text.length() + " Zeichen");
        }
    }

    @Test
    void nachtragT3_ak25_einzelnerDoppelpunktDavorOhneWort_bleibtKeinFund() {
        assertEquals(List.of(), werte(":2001:db8::1"), "AK-25: :2001:db8::1 bleibt kein Fund");
        assertEquals(List.of(), werte(" :2001:db8::1"));
        assertEquals(List.of(), werte("(:2001:db8::1)"));
        assertEquals(List.of(), werte(":2001:db8::1:"));
    }

    @Test
    void nachtragT3_doppelterDoppelpunktAmEnde_wirdNichtAbgeschnitten() {
        assertEquals(List.of(), werte("2001:db8:1:2:3:4:5:6::"));
        assertEquals(List.of("2001:db8::"), werte("2001:db8::"));
        assertEquals(List.of(), werte("2001:db8::1::"));
        assertEquals(List.of(), werte("2001:db8::1:::"));
    }

    @Test
    void nachtragT3_pseudonymisierung_doppelpunktUndWortBleibenStehen() {
        String text = "Antwort von 2001:db8::1: Zeit und IPv6:fe80::1";
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, TextScanner.standard().scan(text));
        assertTrue("Antwort von [[IP_1]]: Zeit und IPv6:[[IP_2]]".equals(p.text()), "Struktur bleibt");
    }

    @Test
    void ak25_laufMitGruppeVonFuenfZiffern_oderOhneDezimaleZiffer_oderZuWenigHexziffern() {
        assertEquals(0, ERKENNER.detect("2001:db8::12345").size());
        assertEquals(0, ERKENNER.detect("abcd::ef").size());
        assertEquals(0, ERKENNER.detect("fe8::1").size(), "vier Hexziffern");
        assertEquals(1, ERKENNER.detect("fe80::1").size(), "fuenf Hexziffern mit dezimaler Ziffer");
    }

    @Test
    void p2_hoechstSiebenGruppenInDerKurzform_achtGruppenMitDoppelpunktSindKeinFund() {
        assertEquals(1, ERKENNER.detect("2001:db8:1:2:3:4:5::").size());
        assertEquals(0, ERKENNER.detect("2001:db8:1:2:3:4:5:6::").size());
        assertEquals(0, ERKENNER.detect("2001:db8::1:2:3:4:5:6").size());
    }

    // ------------------------------------------------------------------ AK-26, AK-27

    @Test
    void ak26_eingebetteteIpv4_keinIpv6Fund_derIpv4TeilBleibtEinIpv4Fund() {
        String text = "::ffff:192.0.2.1";
        assertEquals(List.of(), ERKENNER.detect(text));
        assertEquals(List.of(), ERKENNER.detect("2001:db8::192.0.2.1"));
        List<Finding> funde = TextScanner.standard().scan(text);
        assertEquals(TextScannerStandServer.ALT.scan(text), funde);
        assertEquals(1, funde.size());
        assertEquals("ipv4", funde.get(0).source());
        assertTrue("192.0.2.1".equals(funde.get(0).originalValue()), "IPv4-Teil");
    }

    @Test
    void ak27_ipv4UndVersionsnummern_liefernDieselbenFundeWieDerBestand() {
        for (String text : List.of("Server 192.0.2.10 antwortet", "Version 1.2.3.4.5 ist da", "192.0.2.10.52344",
                "a 192.0.2.1, b 192.0.2.2.", "IP:......192.0.2.1")) {
            List<Finding> neu = TextScanner.standard().scan(text);
            assertEquals(TextScannerStandServer.ALT.scan(text), neu, "IPv4 unveraendert");
            assertTrue(neu.stream().noneMatch(ServerTypen::istIpv6Fund), "kein IPv6-Fund");
            for (Finding f : neu) {
                assertEquals("ipv4", f.source());
                assertEquals(0.85, f.confidence());
            }
        }
    }

    // ------------------------------------------------------------------ AK-44: Mensch entscheidet, Pseudonymisierung

    @Test
    void ak23_pseudonymisiert_gleicheAdresseGleicherPlatzhalter_verschiedeneVerschieden() {
        String text = "2001:db8::1 und 2001:db8::2 und 2001:db8::1";
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, TextScanner.standard().scan(text));
        assertTrue("[[IP_1]] und [[IP_2]] und [[IP_1]]".equals(p.text()), "Platzhalter");
        ReidentificationResult zurueck = new Reidentifier().restore(p.text(), p.mapping());
        assertTrue(text.equals(zurueck.text()), "Roundtrip");
    }

    @Test
    void ak44_abgewaehlterIpv6Fund_bleibtKlartext() {
        String text = "Gateway 2001:db8::1 und Rechner 2001:db8::2";
        List<Finding> funde = TextScanner.standard().scan(text);
        assertEquals(2, funde.size());
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, List.of(funde.get(1)));
        assertTrue("Gateway 2001:db8::1 und Rechner [[IP_1]]".equals(p.text()), "nur der uebergebene Fund");
        PseudonymizationResult keiner = new Pseudonymizer().pseudonymize(text, List.of());
        assertTrue(text.equals(keiner.text()), "ohne Funde unveraendert");
    }

    // ------------------------------------------------------------------ AK-48: Determinismus, Randfaelle

    @Test
    void ak48_leerUndLeerraum_leereListe_nullWirftNpeMitMeldungText() {
        assertEquals(List.of(), ERKENNER.detect(""));
        assertEquals(List.of(), ERKENNER.detect("   \n\t "));
        NullPointerException npe = assertThrows(NullPointerException.class, () -> ERKENNER.detect(null));
        assertEquals("text", npe.getMessage());
    }

    @Test
    void ak48_gleicherTextGleicheFundliste_sortiertUeberlappungsfreiTeilstring() {
        String text = "a 2001:db8::1 b fe80::2 c 2001:db8:85a3:0:0:8a2e:370:7334 d [2001:db8::3]:1";
        List<Finding> eins = ERKENNER.detect(text);
        assertEquals(eins, ERKENNER.detect(text));
        assertEquals(4, eins.size());
        int ende = 0;
        for (Finding f : eins) {
            assertTrue(f.start() >= ende, "sortiert und ueberlappungsfrei");
            ende = f.end();
            assertTrue(text.substring(f.start(), f.end()).equals(f.originalValue()), "Teilstring");
        }
    }

    @Test
    void ak48_emojiDirektVorUndHinterDerAdresse_keinFundMitteInEinemSurrogatpaar() {
        String emoji = new String(Character.toChars(0x1F600));
        String text = emoji + "2001:db8::1" + emoji;
        List<Finding> funde = ERKENNER.detect(text);
        assertEquals(1, funde.size());
        assertEquals(2, funde.get(0).start());
        assertEquals(2 + "2001:db8::1".length(), funde.get(0).end());
        assertFalse(Character.isLowSurrogate(text.charAt(funde.get(0).start())));
        assertFalse(Character.isHighSurrogate(text.charAt(funde.get(0).end() - 1)));
    }

    @Test
    void ak48_kombinierendesZeichenDavorUndDahinter_gilltAlsWortzeichen() {
        String akzent = String.valueOf((char) 0x301);
        assertEquals(0, ERKENNER.detect("x" + akzent + "2001:db8::1").size());
        assertEquals(0, ERKENNER.detect("2001:db8::1" + akzent).size());
    }

    @Test
    void ak23_grossUndKleinschreibungDerHexziffern_gleichBehandelt() {
        assertEquals(List.of("2001:DB8::A1"), werte("x 2001:DB8::A1 y"));
        assertEquals(List.of("2001:db8::a1"), werte("x 2001:db8::a1 y"));
    }

    @Test
    void ak44_zweiAdressenOhneAbstand_durchKommaGetrennt() {
        assertEquals(List.of("2001:db8::1", "fe80::2"), werte("2001:db8::1,fe80::2"));
    }
}
