package de.skillshield.ui.logik;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.SynthetischeGeheimnisse;
import de.skillshield.core.model.Finding;
import de.skillshield.ui.logik.Attrappen.TestZwischenablage;
import de.skillshield.ui.logik.DateiAttrappen.DateiDialoge;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * datei-import-stufe1 T-3, AK-78 (Fundgleichheit Textdatei gegen eingefügten Text) und AK-62 (Roundtrip byte-gleich
 * für Textformate): Das Referenz-Ticket und alle zwölf Korpora des Kerns, als Datei in verschiedenen Zeichensätzen,
 * mit und ohne Kennung und mit LF und CRLF, liefern über den Dateiweg dieselben Funde (Typ, Bereich, Konfidenz,
 * Quelle) wie derselbe Text eingefügt, bei Negativkorpora also auch dieselben Fehlalarme. Die Matrix aus Zeichensatz,
 * Zeilenende und letztem Umbruch und 100 zufällige synthetische Dateien (fester Startwert) laufen als Roundtrip
 * (laden, scannen, speichern, zurückübersetzen, speichern) und sind danach byte-gleich zum Original. Alle Werte sind
 * erfunden; geschrieben wird nur in {@code @TempDir}.
 */
class DateiFundgleichheitTest {

    private static final Charset WINDOWS_1252 = Charset.forName("windows-1252");
    private static final byte[] KENNUNG = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
    private static final String KORPUS_WURZEL = "/de/skillshield/core/";

    /** Das Referenz-Ticket und die zwölf Korpora des Kerns (Pfad unter dem Wurzelpaket). */
    private static final List<String> KORPORA = List.of("geheimnis/referenz-ticket.txt",
            "begriffe/begriffe-negativkorpus.txt", "geheimnis/negativkorpus.txt",
            "geheimnis/verbindung-stichprobe.txt", "geheimnis/wortliste.txt", "name/holdout.txt",
            "name/negativkorpus.txt", "name/ticketkorpus.txt", "name/wortliste.txt", "oracle/negativkorpus.txt",
            "profil/negativkorpus.txt", "server/negativkorpus.txt", "telefon/negativkorpus.txt");

    @TempDir
    Path ordner;

    private static String korpus(String name) throws IOException {
        try (InputStream in = SynthetischeGeheimnisse.class.getResourceAsStream(KORPUS_WURZEL + name)) {
            assertTrue(in != null, "Korpusdatei fehlt: " + name);
            return SynthetischeGeheimnisse.dekodiere(in.readAllBytes(), name);
        }
    }

    private static String beschreibe(Finding f) {
        return f.type().name() + "[" + f.start() + "," + f.end() + ")" + f.confidence() + ":" + f.source();
    }

    private static List<String> beschreibe(Sitzung s) {
        List<String> liste = new ArrayList<>();
        s.zeilen().forEach(z -> liste.add(beschreibe(z.fund())));
        return liste;
    }

    /** Die Bytes einer Datei: optional mit Kennung, im gewünschten Zeichensatz. */
    private static byte[] bytes(String text, Charset zeichensatz, boolean kennung) {
        byte[] roh = text.getBytes(zeichensatz);
        if (!kennung) {
            return roh;
        }
        byte[] mit = new byte[roh.length + KENNUNG.length];
        System.arraycopy(KENNUNG, 0, mit, 0, KENNUNG.length);
        System.arraycopy(roh, 0, mit, KENNUNG.length, roh.length);
        return mit;
    }

    private Sitzung neueSitzung(DateiDialoge dialoge) {
        return Sitzung.standard(new TestZwischenablage(), dialoge);
    }

    /** Lädt die Datei und scannt sie im Dateimodus; liefert den dekodierten Text. */
    private String dateiScannen(Sitzung s, DateiDialoge d, Path datei) {
        d.oeffnenPfade.add(datei.toString());
        DateiAttrappen.ausfuehren(s, s.dateiOeffnenAnfordern(""));
        String text = s.geladeneDatei().orElseThrow().text();
        ScanAuftrag auftrag = s.scanAnfordern("egal").orElseThrow();
        s.scanAbgeschlossen(auftrag, auftrag.ausfuehren());
        return text;
    }

    private void vergleiche(String name, String text, String endung, Charset zeichensatz, boolean kennung,
            String dateiname) throws IOException {
        Path datei = Files.write(ordner.resolve(dateiname + "." + endung), bytes(text, zeichensatz, kennung));
        DateiDialoge dialoge = new DateiDialoge();
        Sitzung ueberDatei = neueSitzung(dialoge);
        String geladen = dateiScannen(ueberDatei, dialoge, datei);
        assertEquals(text, geladen, name + ": der Text der Datei ist der Text");
        Sitzung eingefuegt = neueSitzung(new DateiDialoge());
        Attrappen.scannen(eingefuegt, geladen);
        assertEquals(beschreibe(eingefuegt), beschreibe(ueberDatei), name + " als ." + endung);
        assertEquals(eingefuegt.textFuerKi(), ueberDatei.textFuerKi(), name + ": Bereich 3 gleich");
    }

    // ------------------------------------------------------------------ AK-78

    @Test
    void alleKorporaLiefernAusDerDateiDieFundeDesEingefuegtenTextes() throws IOException {
        Charset ascii = StandardCharsets.UTF_8;
        for (String name : KORPORA) {
            String lf = korpus(name);
            String crlf = lf.replace("\n", "\r\n");
            vergleiche(name, lf, "txt", ascii, false, "a");
            vergleiche(name + " (mit Kennung, CRLF)", crlf, "log", ascii, true, "b");
            if (WINDOWS_1252.newEncoder().canEncode(lf)) {
                vergleiche(name + " (Windows-1252)", lf, "md", WINDOWS_1252, false, "c");
            }
            vergleiche(name + " (CSV)", lf, "csv", ascii, false, "d");
        }
    }

    @Test
    void dasReferenzTicketLiefertAusDerDateiDieElfBekanntenFunde() throws IOException {
        String text = korpus(KORPORA.get(0));
        for (String endung : List.of("txt", "md", "log", "csv")) {
            Path datei = Files.write(ordner.resolve("ticket." + endung), text.getBytes(StandardCharsets.UTF_8));
            DateiDialoge dialoge = new DateiDialoge();
            Sitzung s = neueSitzung(dialoge);

            dateiScannen(s, dialoge, datei);

            assertEquals(11, s.zeilen().size(), "Stand ohne Profil (Siegel T-1): elf Funde in ." + endung);
        }
    }

    @Test
    void dieKorporaDecktenDieErwartetenZeichensaetzeAb() throws IOException {
        int in1252 = 0;
        for (String name : KORPORA) {
            if (WINDOWS_1252.newEncoder().canEncode(korpus(name))) {
                in1252++;
            }
        }
        assertTrue(in1252 > 0, "mindestens ein Korpus ist in Windows-1252 darstellbar");
    }

    // ------------------------------------------------------------------ AK-62 Roundtrip

    /** Laden, scannen, speichern, die Ausgabe zurückübersetzen und speichern; liefert die Bytes der Rückfassung. */
    private byte[] rundreise(String endung, byte[] original, String nummer) throws IOException {
        Path quelle = Files.write(ordner.resolve("q" + nummer + "." + endung), original);
        DateiDialoge dialoge = new DateiDialoge();
        Sitzung s = neueSitzung(dialoge);
        dateiScannen(s, dialoge, quelle);
        Path ausgabe = ordner.resolve("a" + nummer + "." + endung);
        dialoge.speichernPfade.add(ausgabe.toString());
        DateiAttrappen.ausfuehren(s, s.dateiSpeichernAnfordern());
        assertTrue(Files.exists(ausgabe), "die Ausgabe wurde gespeichert");
        int stellen = s.zeilen().size();
        if (stellen > 0) {
            assertFalse(java.util.Arrays.equals(original, Files.readAllBytes(ausgabe)), "es wurde ersetzt");
        }
        Path rueck = ordner.resolve("r" + nummer + "." + endung);
        dialoge.oeffnenPfade.add(ausgabe.toString());
        dialoge.speichernPfade.add(rueck.toString());
        if (stellen > 0) {
            DateiAttrappen.ausfuehren(s, s.dateiZurueckuebersetzenAnfordern());
            return Files.readAllBytes(rueck);
        }
        return original;
    }

    private static String matrixText(String ende) {
        return "Ticket 1: Mail anna.beispiel@example.org gemeldet" + ende + "Server 192.0.2.10 antwortet nicht,"
                + " Preis 5 €, Grüße aus München" + ende + "\tEingerückt mit Tab, Mail bernd.beispiel@example.org"
                + ende + ende + "Ende ohne Fund";
    }

    @Test
    void matrixAusZeichensatzZeilenendeUndLetztemUmbruchIstNachDerRundreiseByteGleich() throws IOException {
        String[] enden = {"\n", "\r\n", "\r", null};
        int nummer = 0;
        for (Charset zeichensatz : List.of(StandardCharsets.UTF_8, WINDOWS_1252)) {
            for (boolean kennung : zeichensatz == StandardCharsets.UTF_8 ? new boolean[] {false, true}
                    : new boolean[] {false}) {
                for (String ende : enden) {
                    for (boolean letzterUmbruch : new boolean[] {false, true}) {
                        String umbruch = ende == null ? "\n" : ende;
                        String text = ende == null ? matrixText("\n").replaceFirst("\n\n", "\r\n\r")
                                : matrixText(ende);
                        if (letzterUmbruch) {
                            text += umbruch;
                        }
                        byte[] original = bytes(text, zeichensatz, kennung);
                        byte[] zurueck = rundreise("txt", original, String.valueOf(nummer++));
                        assertArrayEquals(original, zurueck, zeichensatz + " Kennung " + kennung + " Ende "
                                + (ende == null ? "gemischt" : ende.length()) + " Umbruch " + letzterUmbruch);
                    }
                }
            }
        }
        assertTrue(nummer >= 24);
    }

    @Test
    void hundertZufallsdateienJeFormatSindNachDerRundreiseByteGleich() throws IOException {
        Random zufall = new Random(20261211L);
        String[] endungen = {"txt", "md", "log", "csv"};
        String[] enden = {"\n", "\r\n", "\r"};
        String[] woerter = {"Dienst", "neu", "gestartet", "Berechtigungsfehler", "Ticket", "Export", "Server",
                "Müller", "Grüße", "Abrechnungsexport", "Version", "Melder"};
        int mitFunden = 0;
        for (int i = 0; i < 100; i++) {
            String ende = enden[zufall.nextInt(enden.length)];
            StringBuilder text = new StringBuilder();
            int zeilen = 1 + zufall.nextInt(8);
            for (int z = 0; z < zeilen; z++) {
                int teile = 2 + zufall.nextInt(6);
                for (int t = 0; t < teile; t++) {
                    switch (zufall.nextInt(5)) {
                        case 0 -> text.append("kollege").append(zufall.nextInt(90)).append("@example.org");
                        case 1 -> text.append("192.0.2.").append(zufall.nextInt(250));
                        default -> text.append(woerter[zufall.nextInt(woerter.length)]);
                    }
                    text.append(zufall.nextInt(7) == 0 ? ";" : " ");
                }
                text.append(ende);
            }
            if (zufall.nextBoolean() && text.length() > ende.length()) {
                text.setLength(text.length() - ende.length());
            }
            boolean kennung = zufall.nextBoolean();
            Charset zeichensatz = zufall.nextInt(3) == 0 ? WINDOWS_1252 : StandardCharsets.UTF_8;
            byte[] original = bytes(text.toString(), zeichensatz, zeichensatz == StandardCharsets.UTF_8 && kennung);
            String endung = endungen[i % endungen.length];
            byte[] zurueck = rundreise(endung, original, "z" + i);
            assertArrayEquals(original, zurueck, "Zufallsdatei " + i + " ." + endung);
            if (text.toString().contains("@") || text.toString().contains("192.0.2.")) {
                mitFunden++;
            }
        }
        assertTrue(mitFunden > 50, "die meisten Zufallsdateien enthalten Funde: " + mitFunden);
    }
}
