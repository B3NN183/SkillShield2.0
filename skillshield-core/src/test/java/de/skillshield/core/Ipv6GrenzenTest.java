package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.TextScannerStandServer;
import de.skillshield.core.recognizer.server.Ipv6Recognizer;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Bekannte Grenzen der IPv6-Erkennung (Plan server-hosts-erkennung, Kapitel 10; Anforderung G-8, G-9; Javadoc von
 * {@link Ipv6Recognizer}). Jeder Test haelt eine Absicht fest: Was hier kein Fund ist, bleibt es; was ein Fund
 * (oder nur ein Teilfund) ist, bleibt es. Adressen nur aus {@code 2001:db8::/32} und {@code fe80::/10}.
 */
class Ipv6GrenzenTest {

    private static final Ipv6Recognizer ERKENNER = new Ipv6Recognizer();

    private static List<String> werte(String text) {
        List<String> liste = new ArrayList<>();
        for (Finding f : ERKENNER.detect(text)) {
            liste.add(f.originalValue());
        }
        return liste;
    }

    @Test
    void bekannteGrenze_g8_loopbackUnspezifiziertUndKurzeFormenSindKeinFund() {
        assertEquals(List.of(), werte("::1"));
        assertEquals(List.of(), werte("::"));
        assertEquals(List.of(), werte("1::"));
        assertEquals(List.of(), werte("a::b"));
        assertEquals(List.of(), werte("dead::beef"));
        assertEquals(List.of(), werte("Add::Bad"));
        assertEquals(List.of(), werte("fe8::1"), "nur vier Hexziffern");
    }

    @Test
    void bekannteGrenze_g8_einzelnerDoppelpunkt_seitNachtragT3_fundOhneDoppelpunkt_restBleibtKeinFund() {
        // jetzt Funde (Nachtrag zu T-3)
        assertEquals(List.of("2001:db8::1"), werte("2001:db8::1: nicht erreichbar"));
        assertEquals(List.of("2001:db8::1"), werte("Adresse:2001:db8::1"));
        assertEquals(List.of("2001:db8::1"), werte("Adresse: 2001:db8::1"));
        // weiter kein Fund
        assertEquals(List.of(), werte(":2001:db8::1"), "AK-25: einzelner Doppelpunkt davor ohne Wort");
        assertEquals(List.of(), werte("fe80::1:x"), "Doppelpunkt am Ende vor einem Buchstaben");
        assertEquals(List.of(), werte("2001:db8::1:::"));
        assertEquals(List.of(), werte("Port:8080"));
        assertEquals(List.of(), werte("Zeit:12:30"));
        assertEquals(List.of(), werte("std::string"));
        assertEquals(List.of(), werte("x2001:db8::1"), "Buchstabe davor ohne Doppelpunkt");
        assertEquals(List.of(), werte("g1:db8::1"), "ein einzelner Buchstabe davor ist kein Wort mit Doppelpunkt");
        assertEquals(List.of(), werte("v6:fe80::1"), "Wort mit nur einem Zeichen vor dem Lauf");
        assertEquals(List.of("fe80::1"), werte("IPv6:fe80::1"), "Wort mit drei Zeichen");
    }

    @Test
    void bekannteGrenze_g8_teilHinterWortMitDoppelpunkt_kannFehlalarmSein() {
        String folge = "Wert:" + "ab1" + "::" + "cd2";
        assertEquals(List.of("ab1" + "::" + "cd2"), werte(folge));
    }

    @Test
    void bekannteGrenze_g8_bezeichnerFolgeMitDezimalerZifferIstEinFund_fehlalarmInKaufGenommen() {
        String folge = "ab1" + "::" + "cd2";
        assertEquals(List.of(folge), werte(folge));
        assertEquals(0.85, ERKENNER.detect(folge).get(0).confidence());
    }

    @Test
    void bekannteGrenze_g9_zonePraefixlaengeUndPortGehoerenNichtZumFund() {
        assertEquals(List.of("fe80::1"), werte("fe80::1%eth0"));
        assertEquals(List.of("2001:db8::"), werte("2001:db8::/32"));
        assertEquals(List.of("2001:db8::1"), werte("[2001:db8::1]:8443"));
    }

    @Test
    void bekannteGrenze_g9_eingebetteteIpv4IstKeinIpv6Fund_derIpv4TeilBleibtImBestand() {
        String text = "::ffff:192.0.2.1";
        assertEquals(List.of(), werte(text));
        List<Finding> funde = TextScanner.standard().scan(text);
        assertEquals(TextScannerStandServer.ALT.scan(text), funde);
        assertEquals(1, funde.size());
        assertEquals("ipv4", funde.get(0).source());
    }

    @Test
    void bekannteGrenze_g9_urlLiteralBleibtEinUrlFund_undIp6ArpaWirdNichtErkannt() {
        String url = "http://[2001:db8::1]/x";
        List<Finding> funde = TextScanner.standard().scan(url);
        assertEquals(1, funde.size());
        assertEquals(FindingType.URL, funde.get(0).type());
        assertEquals(List.of(), werte("1.0.0.0.8.b.d.0.1.0.0.2.ip6.arpa"));
        assertTrue(TextScanner.standard().scan("1.0.0.0.8.b.d.0.1.0.0.2.ip6.arpa").stream()
                .noneMatch(f -> "ipv6".equals(f.source())), "kein IPv6-Fund");
    }
}
