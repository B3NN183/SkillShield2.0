package de.skillshield.io;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import de.skillshield.core.pseudonymize.PlaceholderMapping;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Die Meldungsgruende M-1 bis M-27 (datei-import-stufe1 T-2; AK-68 im io-Teil, D-13, D-27; seit datei-import-pdf T-4
 * mit M-19 bis M-22, seit datei-import-screenshots T-6 mit M-23 bis M-27): genau siebenundzwanzig Werte, die 18 der
 * Stufe 1 zuerst, in der Reihenfolge des Plans; die Ausnahme traegt nur Wert, Teilart und Zahlen, nie Text. Jeder
 * Grund, den die Textformate
 * ausloesen koennen (M-1 bis M-6, M-16 bis M-18), wird hier an einer echten Datei ausgeloest; M-7 bis M-15 folgen mit
 * den Office-Formaten (T-4 bis T-6).
 */
class AblehnungTest {

    @TempDir
    Path wurzel;

    @FunctionalInterface
    private interface Aufruf {
        void ausfuehren() throws Exception;
    }

    private static Ablehnung grund(Aufruf aufruf) {
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, aufruf::ausfuehren);
        return e.grund();
    }

    private String pfad(String name) {
        return wurzel.resolve(name).toString();
    }

    // Erweitert durch datei-import-pdf T-4 (Kap. 11 Nr. 1): die 18 Werte der Stufe 1 bleiben in ihrer Reihenfolge,
    // M-19 bis M-22 und die Teilart FORMULARE_XFA kommen am Ende dazu (22 Werte, 8 Teilarten).
    // Erweitert durch datei-import-screenshots T-6 (Kap. 11 Nr. 1, N-4): M-23 bis M-27 kommen am Ende dazu (27 Werte)
    @Test
    void esGibtGenauSiebenundzwanzigGruendeInDerReihenfolgeDesPlans() {
        assertEquals(List.of("FORMAT", "NICHT_LESBAR", "KEIN_TEXT", "ZU_GROSS", "ZU_LANG", "ZEICHENSATZ", "UNGUELTIG",
                "GESCHUETZT", "MAKROS", "ARCHIVGRENZEN", "ARCHIVAUFBAU", "XML", "NICHT_GEPRUEFT", "RESTFUND",
                "NICHT_ERSETZBAR", "ZIEL", "NICHT_GESPEICHERT", "NICHT_DARSTELLBAR", "SEITEN_OHNE_TEXT",
                "TEXT_UNLESBAR", "ZU_AUFWENDIG", "PDF_NICHT_ZURUECK", "BILDMASSE", "TEXTERKENNUNG_FEHLT",
                "SPRACHMODELL_FEHLT", "NICHT_SICHER_LESBAR", "TEXTERKENNUNG_FEHLER"),
                Arrays.stream(Ablehnung.values()).map(Enum::name).toList());
        for (int i = 0; i < Ablehnung.values().length; i++) {
            assertEquals(i + 1, Ablehnung.values()[i].nummer());
        }
        assertEquals(22, Ablehnung.PDF_NICHT_ZURUECK.nummer());
        assertEquals(23, Ablehnung.BILDMASSE.nummer());
        assertEquals(24, Ablehnung.TEXTERKENNUNG_FEHLT.nummer());
        assertEquals(25, Ablehnung.SPRACHMODELL_FEHLT.nummer());
        assertEquals(26, Ablehnung.NICHT_SICHER_LESBAR.nummer());
        assertEquals(27, Ablehnung.TEXTERKENNUNG_FEHLER.nummer());
        assertEquals(8, Teilart.values().length);
        assertEquals(Teilart.FORMULARE_XFA, Teilart.values()[7], "die sieben Teilarten der Stufe 1 bleiben vorn");
    }

    @Test
    void dieAusnahmeTraegtNurWertTeilartUndZahl() {
        DateiAbgelehnt einfach = new DateiAbgelehnt(Ablehnung.ZIEL);
        assertEquals(Ablehnung.ZIEL, einfach.grund());
        assertEquals(Optional.empty(), einfach.teilart());
        assertEquals(0, einfach.zahl());
        assertEquals("ZIEL", einfach.getMessage());
        assertEquals("de.skillshield.io.DateiAbgelehnt: ZIEL", einfach.toString());
        assertNull(einfach.getCause());
        assertEquals(0, einfach.getSuppressed().length);

        DateiAbgelehnt teil = new DateiAbgelehnt(Ablehnung.NICHT_GEPRUEFT, Teilart.BILDER);
        assertEquals(Optional.of(Teilart.BILDER), teil.teilart());
        assertEquals("NICHT_GEPRUEFT", teil.getMessage());

        DateiAbgelehnt zahl = new DateiAbgelehnt(Ablehnung.RESTFUND, 3);
        assertEquals(3, zahl.zahl());
        assertEquals("RESTFUND", zahl.getMessage());

        DateiAbgelehnt beides = new DateiAbgelehnt(Ablehnung.NICHT_GEPRUEFT, Teilart.FORMELN, 12);
        assertEquals(12, beides.zahl());
        assertEquals(Optional.of(Teilart.FORMELN), beides.teilart());
        assertEquals(0, beides.gesamt(), "die zweite Zahl ist ausser bei M-26 immer 0");
    }

    // Erweitert durch datei-import-screenshots T-6 (D-26): die zweite Zahl "gesamt", nur bei M-26
    @Test
    void dieAusnahmeKannZweiZahlenTragen_M26UnsichereUndAlleWoerter_nurWertnamenImText() {
        DateiAbgelehnt m26 = new DateiAbgelehnt(Ablehnung.NICHT_SICHER_LESBAR, 6, 10);
        assertEquals(Ablehnung.NICHT_SICHER_LESBAR, m26.grund());
        assertEquals(6, m26.zahl());
        assertEquals(10, m26.gesamt());
        assertEquals(Optional.empty(), m26.teilart());
        assertEquals("NICHT_SICHER_LESBAR", m26.getMessage(), "nur der Wertname");
        assertNull(m26.getCause());

        DateiAbgelehnt m25 = new DateiAbgelehnt(Ablehnung.SPRACHMODELL_FEHLT, 3);
        assertEquals(3, m25.zahl(), "beide Sprachmodelle");
        assertEquals(0, m25.gesamt());
        assertEquals(0, new DateiAbgelehnt(Ablehnung.BILDMASSE).gesamt());
        assertEquals(0, new DateiAbgelehnt(Ablehnung.RESTFUND, 5).gesamt());
        // die alten Aufrufe mit Teilart und null bleiben eindeutig
        assertEquals(3, new DateiAbgelehnt(Ablehnung.SEITEN_OHNE_TEXT, null, 3).zahl());
    }

    @Test
    void jederGrundDerTextformateWirdAnEinerEchtenDateiAusgeloest() throws Exception {
        Set<Ablehnung> ausgeloest = EnumSet.noneOf(Ablehnung.class);
        // Erweitert durch datei-import-screenshots T-6 (Kap. 11 Nr. 1): ein anderes nicht unterstuetztes Format (.gif)
        // uebernimmt die Rolle von .png, das mit T-10 ein Format wird
        ausgeloest.add(grund(() -> Dateiquelle.aus(pfad("a.gif"))));                                         // M-1
        ausgeloest.add(grund(() -> Dateien.laden(Dateiquelle.aus(pfad("fehlt.txt")))));                      // M-2
        Files.write(wurzel.resolve("leer.txt"), new byte[0]);
        ausgeloest.add(grund(() -> Dateien.laden(Dateiquelle.aus(pfad("leer.txt")))));                       // M-3
        Files.write(wurzel.resolve("gross.txt"), new byte[Dateien.MAX_TEXTDATEI + 1]);
        ausgeloest.add(grund(() -> Dateien.laden(Dateiquelle.aus(pfad("gross.txt")))));                      // M-4
        byte[] lang = new byte[Dateien.MAX_ZEICHEN + 1];
        Arrays.fill(lang, (byte) 'a');
        Files.write(wurzel.resolve("lang.txt"), lang);
        ausgeloest.add(grund(() -> Dateien.laden(Dateiquelle.aus(pfad("lang.txt")))));                       // M-5
        Files.write(wurzel.resolve("mit-nul-byte.txt"), new byte[] {'a', 0});
        ausgeloest.add(grund(() -> Dateien.laden(Dateiquelle.aus(pfad("mit-nul-byte.txt")))));               // M-6
        ausgeloest.add(grund(() -> Dateien.zielPruefen(pfad("x.md"), Dateiformat.TXT, List.of())));         // M-16
        ausgeloest.add(grund(() -> Dateien.schreiben(Dateien.zielPruefen(wurzel.resolve("fehlt").resolve("y.txt")
                .toString(), Dateiformat.TXT, List.of()), new byte[1], false)));                             // M-17
        // Windows-1252-Datei (das Byte 0xE4 ist kein gueltiges UTF-8) mit einem Platzhalter, dessen Wert nicht passt
        Files.write(wurzel.resolve("wert.txt"), "Wert [[TEXT_1]] ä".getBytes(StandardCharsets.ISO_8859_1));
        GeladeneDatei d = Dateien.laden(Dateiquelle.aus(pfad("wert.txt")));
        PlaceholderMapping fremd = PlaceholderMapping.of(Map.of("[[TEXT_1]]", "ł"));
        ausgeloest.add(grund(() -> Dateien.zurueckuebersetzt(d, fremd)));                                    // M-18

        assertEquals(EnumSet.of(Ablehnung.FORMAT, Ablehnung.NICHT_LESBAR, Ablehnung.KEIN_TEXT, Ablehnung.ZU_GROSS,
                Ablehnung.ZU_LANG, Ablehnung.ZEICHENSATZ, Ablehnung.ZIEL, Ablehnung.NICHT_GESPEICHERT,
                Ablehnung.NICHT_DARSTELLBAR), ausgeloest);
        assertFalse(ausgeloest.contains(Ablehnung.UNGUELTIG), "M-7 gibt es erst mit den Office-Formaten");
    }
}
