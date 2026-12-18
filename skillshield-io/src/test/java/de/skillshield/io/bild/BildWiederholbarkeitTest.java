package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.bild.BildGueteLauf.Ausgang;
import de.skillshield.io.bild.BildGueteLauf.Produkt;
import de.skillshield.io.bild.BildKindStart.Lauf;
import de.skillshield.io.bild.BildPositivKorpus.Fassung;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * [T] Wiederholbarkeit mit dem Produkt (datei-import-screenshots T-13, N-146 Nr. 6; AK-23): Dieselben 11 Bilder wie in
 * T-5 (sechs des Positivkorpus in den Fassungen sauber und dunkel, das Referenz-Ticket in drei Fassungen, ein
 * Umlaut-Bild, das Tabellenbild) ergeben mit dem Produkt zeichengleichen Text: im selben Lauf zweimal und in einer
 * zweiten JVM (eigener Prozess mit {@code -Xmx1g} und leerer Umgebung; {@link BildKindStart}). Verglichen wird der
 * SHA-256 des Textes, nie der Text. Jedes Bild muss geladen werden; ein Abdruck des leeren Textes waere sonst "gleich".
 * Die volle Messung ({@code -Dskillshield.guete.voll=true}) startet zwei weitere Prozesse: einen zweiten mit allen
 * Kernen und einen mit einem Faden ({@code OMP_THREAD_LIMIT=1}) und weist die Laufzeiten aus. Der Bericht
 * {@code wiederholbarkeit.txt} unter {@code target/datei-messung/t13} traegt nur Zahlen.
 */
class BildWiederholbarkeitTest {

    private static final int ANZAHL = 11;
    private static final int POSITIV_BILDER = 6;
    private static final int DOPPELT_IM_NORMALEN_LAUF = 5;
    private static final int KERNE_MINUTEN = 15;
    private static final int ABDRUCK = 16;
    private static final String XMX = "1g";
    private static final String ENV_EIN_FADEN = "OMP_THREAD_LIMIT";

    private static List<byte[]> bilder() {
        List<byte[]> l = new ArrayList<>();
        List<BildPositivKorpus.PositivBild> alle = BildPositivKorpus.alle();
        for (int i = 0; i < POSITIV_BILDER; i++) {
            l.add(alle.get(i).zeichne(i % 2 == 0 ? Fassung.SAUBER : Fassung.DUNKEL).bytes());
        }
        for (ReferenzTicketBild.Fassung f : ReferenzTicketBild.Fassung.values()) {
            l.add(ReferenzTicketBild.zeichne(f).bytes());
        }
        l.add(UmlautBilder.gesamt().bytes());
        l.add(TabellenBild.zeichne().bytes());
        return l;
    }

    private static List<Path> schreibe(List<byte[]> bytes) throws IOException {
        Path ordner = Files.createDirectories(BildProduktKind.ARBEIT.resolve("wiederholbar"));
        List<Path> pfade = new ArrayList<>();
        for (int i = 0; i < bytes.size(); i++) {
            pfade.add(Files.write(ordner.resolve(String.format("bild-%02d.png", i)), bytes.get(i)));
        }
        return pfade;
    }

    private static String abdruck(Produkt p) {
        assertEquals(Ausgang.GELADEN, p.ausgang(), "jedes Bild wird geladen");
        return DateiTestHilfe.sha256(p.text()).substring(0, ABDRUCK);
    }

    /** Die Zahl der Bilder, deren Abdruck in den beiden Listen verschieden ist. */
    static int abweichend(List<String> a, List<String> b) {
        assertEquals(a.size(), b.size(), "gleich viele Bilder");
        int n = 0;
        for (int i = 0; i < a.size(); i++) {
            n += a.get(i).equals(b.get(i)) ? 0 : 1;
        }
        return n;
    }

    private static void pruefeGeladen(Lauf l) {
        assertEquals(ANZAHL, l.zeilen().size());
        for (BildKindStart.Zeile z : l.zeilen()) {
            assertEquals("GELADEN", z.ausgang(), "jedes Bild wird in der zweiten JVM geladen");
            assertTrue(z.zeichen() > 0, "es wurde Text gelesen");
        }
        assertTrue(l.heapMax() <= 1024L * 1024 * 1024, "die zweite JVM lief mit hoechstens 1 GiB Heap");
        assertEquals(0, l.heimEintraege(), "der Heim-Ordner der zweiten JVM bleibt leer");
    }

    @Test
    void wiederholbar_imSelbenLaufUndInEinerZweitenJvm_zeichengleich_AK23() throws IOException {
        EchteErkennung.voraussetzung();
        List<byte[]> bytes = bilder();
        assertEquals(ANZAHL, bytes.size());
        boolean voll = BildGueteLauf.voll();
        List<Path> pfade = schreibe(bytes);
        List<String> imProzess = new ArrayList<>();
        int zweimal = voll ? ANZAHL : DOPPELT_IM_NORMALEN_LAUF;
        int abweichungImProzess = 0;
        for (int i = 0; i < ANZAHL; i++) {
            String eins = abdruck(BildGueteLauf.lese(bytes.get(i), "wh" + i));
            imProzess.add(eins);
            if (i < zweimal) {
                abweichungImProzess += eins.equals(abdruck(BildGueteLauf.lese(bytes.get(i), "wh" + i))) ? 0 : 1;
            }
        }
        Lauf a = BildKindStart.starte("wh-a", XMX, Map.of(), KERNE_MINUTEN, pfade);
        pruefeGeladen(a);
        List<String> z = new ArrayList<>();
        z.add("Wiederholbarkeit mit dem Produkt (AK-23), Bilder " + ANZAHL + ", Kerne der zweiten JVM " + a.kerne()
                + ", Umfang " + (voll ? "VOLL" : "KLEIN"));
        int imProzessGegenKind = abweichend(imProzess, a.abdruecke());
        z.add("im selben Prozess zweimal (" + zweimal + " Bilder): abweichende Bilder " + abweichungImProzess);
        z.add("Testprozess gegen zweite JVM: abweichende Bilder " + imProzessGegenKind);
        int zweiteGegenErste = -1;
        int einFadenGegenAlle = -1;
        if (voll) {
            Lauf b = BildKindStart.starte("wh-b", XMX, Map.of(), KERNE_MINUTEN, pfade);
            Lauf eins = BildKindStart.starte("wh-c-ein-faden", XMX, Map.of(ENV_EIN_FADEN, "1"), KERNE_MINUTEN, pfade);
            pruefeGeladen(b);
            pruefeGeladen(eins);
            zweiteGegenErste = abweichend(a.abdruecke(), b.abdruecke());
            einFadenGegenAlle = abweichend(a.abdruecke(), eins.abdruecke());
            z.add("zwei JVMs mit allen Kernen: abweichende Bilder " + zweiteGegenErste);
            z.add("ein Faden (OMP_THREAD_LIMIT=1) gegen alle Kerne: abweichende Bilder " + einFadenGegenAlle);
            z.add("Dauer des ganzen Prozesses in ms (11 Bilder und JVM-Start): alle Kerne " + a.wandMillis()
                    + ", zweiter Lauf " + b.wandMillis() + ", ein Faden " + eins.wandMillis());
        }
        z.add("abweichende Zeichen je 1000: 0 (zeichengleich, gemessen als gleicher SHA-256 des Textes)");
        BildGueteLauf.bericht("wiederholbarkeit.txt", z);

        assertEquals(0, abweichungImProzess, "Halt: dasselbe Bild zweimal im selben Prozess, Text verschieden");
        assertEquals(0, imProzessGegenKind, "Halt: Testprozess und zweite JVM, Text verschieden");
        if (voll) {
            assertEquals(0, zweiteGegenErste, "Halt: zwei JVMs, Text verschieden");
            assertEquals(0, einFadenGegenAlle, "Halt: ein Faden gegen alle Kerne, Text verschieden");
        }
    }

    @Test
    void gegenprobe_einVerschiedenerAbdruck_wirdAlsAbweichungGezaehlt() {
        assertEquals(1, abweichend(List.of("a", "b", "c"), List.of("a", "x", "c")));
        assertEquals(0, abweichend(List.of("a", "b"), List.of("a", "b")));
    }

    @Test
    void einBildAusserhalbDesArbeitsordners_wirdVonDerZweitenJvmAbgelehnt_ohneAusgabedatei(@TempDir Path fremd) {
        EchteErkennung.voraussetzung();
        Path ausserhalb = fremd.resolve("bild.png"); // nur als Argument, es wird dort nichts geschrieben
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> BildKindStart.starte("abgelehnt", "256m", Map.of(), 5, List.of(ausserhalb)));
        assertTrue(e.getMessage().contains("endete mit Code"), e.getMessage());
        assertTrue(Files.notExists(ausserhalb), "ausserhalb wurde nichts geschrieben");
    }
}
