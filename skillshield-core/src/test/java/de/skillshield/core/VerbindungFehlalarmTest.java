package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.recognizer.Recognizer;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.geheimnis.GeheimnisTypen;
import de.skillshield.core.recognizer.geheimnis.PasswortRecognizer;
import de.skillshield.core.recognizer.geheimnis.TokenRecognizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Fehlalarm-Stichprobe der Verbindungsregel (Plan geheimnisse-erkennung, T-8): {@code verbindung-stichprobe.txt}
 * enthaelt mindestens 150 Zeilen ohne Geheimnis aus sieben Klassen (Platzhalter in Verbindungszeichenfolgen, Azure,
 * Kommandozeilen mit {@code -p} und anderen Bedeutungen, Optionen mit aehnlichem Namen, Oracle-Aufrufe ohne Passwort,
 * Konfigurationen ohne Wert, Tabellen und Dokumentation). Der Scan ({@code standard()}) und beide Erkenner liefern in
 * keiner Zeile einen PASSWORT- oder TOKEN-Fund. Die Datei ist seit T-8 eingefroren (kein Treffer aendert sie, sondern
 * die Regel). Vermerk: Beim ersten Lauf (193 Zeilen) traf eine Zeile ({@code Pwd=@@DB_PWD@@;}); sie gehoert zur
 * bekannten Klasse G-20 (platzhalterartiger Wert mit Sonderzeichen, Schutz geht vor) und wurde vor dem Einfrieren als
 * {@code bekannteGrenze_g20_odbcPlatzhalterMitSonderzeichen_istEinFund} festgehalten statt in der Stichprobe zu
 * stehen (jetzt 192 Zeilen). Meldungen nennen nur Klasse, Index und Zahlen, nie eine Zeile.
 */
class VerbindungFehlalarmTest {

    private static final String DATEI = "verbindung-stichprobe.txt";
    private static final String KATEGORIE = "# Kategorie: ";

    /** Die Zeilen je Klasse in Dateireihenfolge. */
    private static Map<String, List<String>> stichprobe() {
        Map<String, List<String>> klassen = new LinkedHashMap<>();
        String aktuell = null;
        for (String zeile : SynthetischeGeheimnisse.korpusText(DATEI).split("\n", -1)) {
            if (zeile.startsWith(KATEGORIE)) {
                aktuell = zeile.substring(KATEGORIE.length());
                klassen.put(aktuell, new ArrayList<>());
            } else if (!zeile.isEmpty() && zeile.charAt(0) != '#') {
                assertTrue(aktuell != null, "Zeile vor der ersten Kategorie");
                klassen.get(aktuell).add(zeile.replace("\\n", "\n"));
            }
        }
        return klassen;
    }

    @Test
    void umfang_mindestens150ZeilenInSiebenKlassen() {
        Map<String, List<String>> klassen = stichprobe();
        int summe = 0;
        for (Map.Entry<String, List<String>> e : klassen.entrySet()) {
            assertTrue(e.getValue().size() >= 5, "zu wenige Zeilen in Klasse " + e.getKey());
            summe += e.getValue().size();
        }
        assertEquals(7, klassen.size(), "Zahl der Klassen");
        assertTrue(summe >= 150, "zu wenige Zeilen: " + summe);
        assertEquals(List.of("ODBC_PLATZHALTER", "AZURE_PLATZHALTER", "KOMMANDOZEILE_ANDERE_BEDEUTUNG",
                "KOMMANDOZEILE_OPTIONEN", "ORACLE_ANDERE", "KONFIGURATION_OHNE_WERT", "TABELLE_UND_DOKU"),
                List.copyOf(klassen.keySet()), "Klassen");
    }

    @Test
    void keineZeileLiefertEinenGeheimnisFund_standardUndBeideErkenner() {
        TextScanner scanner = TextScanner.standard();
        Recognizer passwort = new PasswortRecognizer();
        Recognizer token = new TokenRecognizer();
        int zeilen = 0;
        Map<String, Integer> treffer = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> e : stichprobe().entrySet()) {
            for (int i = 0; i < e.getValue().size(); i++) {
                String text = e.getValue().get(i);
                zeilen++;
                int funde = (int) scanner.scan(text).stream().filter(f -> GeheimnisTypen.istGeheimnistyp(f.type()))
                        .count();
                funde += passwort.detect(text).size() + token.detect(text).size();
                if (funde > 0) {
                    treffer.merge(e.getKey() + "#" + i, funde, Integer::sum);
                }
            }
        }
        assertEquals(Map.of(), treffer, "Fehlalarme (Klasse#Index) in " + zeilen + " Zeilen");
        assertTrue(zeilen >= 150, "zu wenige Zeilen");
    }

    /**
     * Gegenprobe: Ein einfacher Erkenner, der jeden Wert hinter einem Schluessel oder einer Option ohne Wert-Test
     * meldet, trifft viele Zeilen der Stichprobe; sie prueft also wirklich.
     */
    @Test
    void gegenprobe_einErkennerOhneWerttestTrifftVieleZeilen() {
        List<String> schluessel = List.of("pwd=", "password=", "--password ", "--password=", "--token ", "--token=",
                "--api-key ", "--secret=", "accountkey=", "sharedaccesskey=", "connect ", "sqlplus ");
        int getroffen = 0;
        int zeilen = 0;
        for (List<String> klasse : stichprobe().values()) {
            for (String text : klasse) {
                zeilen++;
                String klein = text.toLowerCase(Locale.ROOT);
                if (schluessel.stream().anyMatch(klein::contains)) {
                    getroffen++;
                }
            }
        }
        assertTrue(getroffen >= zeilen / 3, "die Stichprobe prueft zu wenig: " + getroffen + " von " + zeilen);
    }

    @Test
    void gegenprobe_einEchtesGeheimnisInDerStichprobeWuerdeAuffallen() {
        String text = "Server=db01;Database=Demo;Uid=svc_x;Pwd=" + SynthetischeGeheimnisse.P1 + ";";
        List<Finding> funde = TextScanner.standard().scan(text);
        assertEquals(1, funde.stream().filter(f -> GeheimnisTypen.istGeheimnistyp(f.type())).count(), "Fund");
    }
}
