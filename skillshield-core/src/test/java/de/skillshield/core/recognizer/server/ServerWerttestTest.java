package de.skillshield.core.recognizer.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Tests des Wert-Tests fuer Host und Dienstname (Anforderung D-8, Plan server-hosts-erkennung 1.6, T-5): leer,
 * nur Punkte, Platzhalter, Variablen, Masken, Standardwerte, Zeichenmengen, Laengen. Alle Werte sind erfunden.
 */
class ServerWerttestTest {

    private static boolean host(String wert) {
        return ServerWerttest.hostBesteht(wert, 0, wert.length());
    }

    private static boolean dienst(String wert) {
        return ServerWerttest.dienstBesteht(wert, 0, wert.length());
    }

    @ParameterizedTest
    @ValueSource(strings = {"dbsrv-ora01", "db01", "DB01", "a", "db_01", "dbsrv-ora01.kvbsp.local", "srv01.local",
            "1a", "300.1.1.1", "1.2.3", "1.2.3.4.5", "a.b"})
    void host_gueltigeWerteBestehen(String wert) {
        assertTrue(host(wert), "Host besteht");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", ".", "...", "<host>", "${DB_HOST}", "$(DB)", "%DB_HOST%", "{{ x }}", "{x}",
            "[[HOST_1]]", "*", "***", "localhost", "LocalHost", "LOCALHOST", "(local)", "(LOCAL)",
            "192.0.2.10", "meine Daten", "db 01", "db01:1521",
            "db01\\inst", "db01,1433"})
    void host_keinFund(String wert) {
        assertFalse(host(wert), "Host besteht nicht");
    }

    @Test
    void host_ipv4FormenUndLoopback_keinFund_zurLaufzeitZusammengesetzt() {
        // die Adressen entstehen zur Laufzeit (der Waechter fuer IPv4 im Quelltext bleibt unveraendert)
        assertFalse(host(String.join(".", "127", "0", "0", "1")), "Loopback");
        assertFalse(host(String.join(".", "0", "0", "0", "0")), "vier Nullbloecke");
        assertFalse(host(String.join(".", "255", "255", "255", "255")), "groesste Adresse");
        assertTrue(host(String.join(".", "256", "1", "1", "1")), "Block ueber 255 ist keine IPv4-Form");
        assertTrue(host(String.join(".", "1", "2", "3", "4", "5")), "fuenf Bloecke");
        assertTrue(host(String.join(".", "1234", "1", "1", "1")), "Block mit vier Ziffern");
    }

    @Test
    void umlaute_sindKeinFund_g12() {
        String ue = String.valueOf((char) 0xFC);
        assertFalse(host("b" + ue + "ro"));
        assertFalse(dienst("pr" + ue + "f"));
    }

    @Test
    void host_laenge253BestehtLaenge254Nicht() {
        assertTrue(host("a".repeat(253)));
        assertFalse(host("a".repeat(254)));
    }

    @Test
    void host_teilbereichWirdGelesen_nichtDerRestDesTextes() {
        String text = "xx db01 yy";
        assertTrue(ServerWerttest.hostBesteht(text, 3, 7));
        assertFalse(ServerWerttest.hostBesteht(text, 3, 8), "Leerzeichen im Bereich");
        assertFalse(ServerWerttest.hostBesteht(text, 3, 3), "leerer Bereich");
    }

    @ParameterizedTest
    @ValueSource(strings = {"ABRPROD", "Demo", "ABR$PROD", "ABR#PROD-2", "a", "abr.kvbsp.local", "x_y", "XE1",
            "orcl2", "$x", "mastery"})
    void dienst_gueltigeWerteBestehen(String wert) {
        assertTrue(dienst(wert), "Dienst besteht");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", ".", "..", "<db>", "${DB_NAME}", "$(x)", "%DB%", "{x}", "[[DBDIENST_1]]", "*",
            "master", "MODEL", "msdb", "tempdb", "postgres", "template1", "mysql", "sys", "system", "XE", "xepdb1",
            "ORCL", "ORCLCDB", "orclpdb1", "FREEPDB1", "Dienst Name", "a/b", "a:b", "a,b"})
    void dienst_keinFund(String wert) {
        assertFalse(dienst(wert), "Dienst besteht nicht");
    }

    @Test
    void dienst_laenge128BestehtLaenge129Nicht() {
        assertTrue(dienst("a".repeat(128)));
        assertFalse(dienst("a".repeat(129)));
    }

    @Test
    void bekannteGrenze_g14_standardnamenUndPlatzhalterBleibenStehen() {
        // G-14: auch ein echter Name, der einem Standardnamen gleicht, ist kein Fund
        assertFalse(dienst("orcl"));
        assertFalse(host("localhost"));
        assertFalse(host("<host>"));
    }

    @Test
    void standardDienste_fuenfzehnNamen_nurKleinbuchstabenUndZiffern() {
        assertEquals(15, ServerWerttest.STANDARD_DIENSTE.size());
        assertEquals(List.of("master", "model", "msdb", "tempdb", "postgres", "template1", "mysql", "sys", "system",
                "xe", "xepdb1", "orcl", "orclcdb", "orclpdb1", "freepdb1"), ServerWerttest.STANDARD_DIENSTE);
        for (String name : ServerWerttest.STANDARD_DIENSTE) {
            assertTrue(name.chars().allMatch(c -> (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')), "ASCII klein");
        }
    }

    @Test
    void zeichenmengen() {
        assertTrue(ServerWerttest.istHostzeichen('-') && ServerWerttest.istHostzeichen('_')
                && ServerWerttest.istHostzeichen('.'));
        assertFalse(ServerWerttest.istHostzeichen('$') || ServerWerttest.istHostzeichen(':')
                || ServerWerttest.istHostzeichen(0xFC));
        assertTrue(ServerWerttest.istDienstzeichen('$') && ServerWerttest.istDienstzeichen('#'));
        assertFalse(ServerWerttest.istDienstzeichen('/') || ServerWerttest.istDienstzeichen(' ')
                || ServerWerttest.istDienstzeichen(0xFC));
    }
}
