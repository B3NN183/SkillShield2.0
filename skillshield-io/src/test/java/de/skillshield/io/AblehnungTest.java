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
 * Die Meldungsgruende M-1 bis M-22 (datei-import-stufe1 T-2; AK-68 im io-Teil, D-13, D-27; seit datei-import-pdf T-4
 * mit M-19 bis M-22): genau zweiundzwanzig Werte, die 18 der Stufe 1 zuerst, in der Reihenfolge des Plans; die
 * Ausnahme traegt nur Wert, Teilart und Zahl, nie Text. Jeder Grund, den die Textformate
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
    // M-19 bis M-22 und die Teilart FORMULARE_XFA kommen am Ende dazu (22 Werte, 8 Teilarten)
    @Test
    void esGibtGenauZweiundzwanzigGruendeInDerReihenfolgeDesPlans() {
        assertEquals(List.of("FORMAT", "NICHT_LESBAR", "KEIN_TEXT", "ZU_GROSS", "ZU_LANG", "ZEICHENSATZ", "UNGUELTIG",
                "GESCHUETZT", "MAKROS", "ARCHIVGRENZEN", "ARCHIVAUFBAU", "XML", "NICHT_GEPRUEFT", "RESTFUND",
                "NICHT_ERSETZBAR", "ZIEL", "NICHT_GESPEICHERT", "NICHT_DARSTELLBAR", "SEITEN_OHNE_TEXT",
                "TEXT_UNLESBAR", "ZU_AUFWENDIG", "PDF_NICHT_ZURUECK"),
                Arrays.stream(Ablehnung.values()).map(Enum::name).toList());
        for (int i = 0; i < Ablehnung.values().length; i++) {
            assertEquals(i + 1, Ablehnung.values()[i].nummer());
        }
        assertEquals(22, Ablehnung.PDF_NICHT_ZURUECK.nummer());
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
    }

    @Test
    void jederGrundDerTextformateWirdAnEinerEchtenDateiAusgeloest() throws Exception {
        Set<Ablehnung> ausgeloest = EnumSet.noneOf(Ablehnung.class);
        ausgeloest.add(grund(() -> Dateiquelle.aus(pfad("a.png"))));                                         // M-1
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
