package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assertions.assertEquals;

import de.skillshield.core.model.Finding;
import de.skillshield.core.profil.ProfilLeser;
import de.skillshield.core.recognizer.ProfilScanner;
import de.skillshield.core.recognizer.TextScanner;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/**
 * Friert die Fundzahlen der Negativkorpora des Kerns ein (einsatzreife T-1, AK-49; Vergleich alt gegen neu in T-7):
 * je Korpusdatei die Zahl der Saetze (ohne Kommentarzeilen und Leerzeilen), die Funde von
 * {@code TextScanner.standard()} (insgesamt und nach Typ) und die Funde mit Profil A und Profil B der Vorgaenger.
 * Das ist dasselbe Zaehlverfahren wie in {@code messung-t1.md} Kap. 7: Die Zeilen der Datei werden einzeln gescannt,
 * die Zeichenfolgen {@code \n} und {@code \t} stehen fuer Zeilenumbruch und Tabulator (wie in
 * {@code ProfilPruefstand.negativkorpus()}). Die Korpora sind eingefroren; weicht eine Zahl ab, hat sich ein Erkenner
 * oder ein Korpus geaendert. Meldungen nennen nur Zahlen. Alle Daten sind erfunden.
 */
class KorpusZahlenTest {

    private static final Path KERN = Path.of("..", "skillshield-core", "src", "test", "resources", "de",
            "skillshield", "core");

    /** Zaehlt einen Korpus; Ergebnis {@code saetze|standard|nachTyp|profilA|profilB}. */
    private static String zaehle(String datei) throws IOException {
        String text = ReferenzTicketStand.lfUtf8(Files.readAllBytes(KERN.resolve(datei)));
        List<String> saetze = new ArrayList<>();
        for (String zeile : text.split("\n", -1)) {
            if (!zeile.isEmpty() && zeile.charAt(0) != '#') {
                saetze.add(zeile.replace("\\n", "\n").replace("\\t", "\t"));
            }
        }
        // Umgestellt durch telefonnummern-erkennung T-4 (Regel 1, Plan 6.4; V-9): Gezaehlt wird ohne die Funde des
        // Telefon-Features (Quellen telefon-*; das Modul app sieht die Testhilfe TelefonStand des Kerns nicht).
        // Gemessen: ohne Filter schlaegt profilKorpus an, weil der Satz mit "Durchwahl 4711"
        // (profil/negativkorpus.txt) einen Fund des Features liefert (1 Fund, Quelle telefon-durchwahl; mit Profil A
        // und B je 1). Alle erwarteten Zahlen bleiben unveraendert.
        ProfilScanner a = scanner("profil/profil-a.txt");
        ProfilScanner b = scanner("profil/profil-b.txt");
        Map<String, Integer> typen = new TreeMap<>();
        int standard = 0;
        int mitA = 0;
        int mitB = 0;
        for (String satz : saetze) {
            for (Finding f : TextScanner.standard().scan(satz)) {
                if (!istTelefonFund(f)) {
                    typen.merge(f.type().name(), 1, Integer::sum);
                    standard++;
                }
            }
            mitA += (int) a.scan(satz).stream().filter(f -> !istTelefonFund(f)).count();
            mitB += (int) b.scan(satz).stream().filter(f -> !istTelefonFund(f)).count();
        }
        return saetze.size() + "|" + standard + "|" + typen + "|" + mitA + "|" + mitB;
    }

    /** Die drei Quellen der Funde des Features telefonnummern-erkennung (D-9). */
    private static boolean istTelefonFund(Finding f) {
        return f.source().equals("telefon-kontext") || f.source().equals("telefon-durchwahl")
                || f.source().equals("telefon-landesvorwahl");
    }

    private static ProfilScanner scanner(String profil) throws IOException {
        byte[] bytes = ReferenzTicketStand.lfUtf8(Files.readAllBytes(KERN.resolve(profil)))
                .getBytes(StandardCharsets.UTF_8);
        return new ProfilScanner(TextScanner.standard(), ProfilLeser.lesen(bytes, "ab".repeat(32)).erkenner());
    }

    @Test
    void geheimnisKorpus() throws IOException {
        assertEquals("372|26|{PFAD=19, URL=7}|26|36", zaehle("geheimnis/negativkorpus.txt"));
    }

    @Test
    void profilKorpus() throws IOException {
        assertEquals("380|0|{}|0|0", zaehle("profil/negativkorpus.txt"));
    }

    @Test
    void serverKorpus() throws IOException {
        assertEquals("386|7|{EMAIL=3, IP=1, PFAD=1, URL=2}|7|16",
                zaehle("server/negativkorpus.txt"));
    }

    @Test
    void begriffeKorpus() throws IOException {
        assertEquals("323|0|{}|0|16", zaehle("begriffe/begriffe-negativkorpus.txt"));
    }

    @Test
    void verbindungStichprobe() throws IOException {
        assertEquals("195|87|{DBDIENST=33, EMAIL=3, HOST=31, IP=1, PFAD=11, URL=8}|88|119",
                zaehle("geheimnis/verbindung-stichprobe.txt"));
    }

    @Test
    void wortliste() throws IOException {
        assertEquals("267|0|{}|0|0", zaehle("geheimnis/wortliste.txt"));
    }
}
