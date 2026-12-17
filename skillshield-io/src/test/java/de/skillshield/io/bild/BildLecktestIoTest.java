package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.io.Ablehnung;
import de.skillshield.io.Ausgabe;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.Dateien;
import de.skillshield.io.Dateiformat;
import de.skillshield.io.Dateiquelle;
import de.skillshield.io.FesteTexterkennung;
import de.skillshield.io.GeladeneDatei;
import de.skillshield.io.bild.BildLeckStellen.Erwartung;
import de.skillshield.io.bild.BildLeckStellen.PixelStelle;
import de.skillshield.io.bild.BildLeckStellen.Stelle;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Lecktest ueber die Fassade {@link Dateien}, Teil Metadaten, Pixel und Namen (datei-import-screenshots AK-61 [L],
 * AK-41, AK-5 io, Plan Kap. 10): Fuer jede Stelle der Pruefdateien ({@link BildLeckStellen#gesamt()}) wird die Datei
 * als echte Datei in einem {@code @TempDir} geladen; die Marke steht in den Metadaten, im Pixeltext, im Namen der
 * Datei oder des Ordners. Das Ergebnis ist entweder "abgelehnt" (nur der Wertname, kein Name, keine Marke) oder "die
 * Marke steht nirgends roh in der Ausgabe": nicht in den Bytes der Ausgabe (UTF-8, UTF-16 in beiden Reihenfolgen),
 * nicht im Text, im Bericht und in den Textdarstellungen. Bei den Stellen mit Pixeltext liefert die feste Ausgabe
 * der Texterkennung zusaetzlich den Text, den ein richtiges Lesen ergaebe (mit Marke): Dann wird die Marke ersetzt.
 * Der Name der Zieldatei ist M-16 ohne den Namen. Die Texte der Oberflaeche (Status, Dialoge, Fenstertitel) prueft
 * T-13.
 */
class BildLecktestIoTest {

    private static final String OHNE_MARKE = "Beispieltext ohne Marke";
    private static final String GEMEINSAMER_ANFANG = "lecktest-";
    private static final int MINDEST_GELADEN = 25;
    private static final int MINDEST_STELLEN = 40;
    private static final int MINDEST_PIXELTEXT = 6;
    private static final List<Charset> KODIERUNGEN = List.of(StandardCharsets.UTF_8, StandardCharsets.UTF_16LE,
            StandardCharsets.UTF_16BE);

    @TempDir
    Path wurzel;

    private static boolean roh(byte[] bytes, String marke) {
        for (Charset c : KODIERUNGEN) {
            if (indexOf(bytes, marke.getBytes(c)) >= 0) {
                return true;
            }
        }
        return false;
    }

    private static int indexOf(byte[] heuhaufen, byte[] nadel) {
        for (int i = 0; i + nadel.length <= heuhaufen.length; i++) {
            int j = 0;
            while (j < nadel.length && heuhaufen[i + j] == nadel[j]) {
                j++;
            }
            if (j == nadel.length) {
                return i;
            }
        }
        return -1;
    }

    private static String sichtbar(Throwable t) {
        StringWriter w = new StringWriter();
        t.printStackTrace(new PrintWriter(w));
        return t.getMessage() + "|" + t + "|" + t.getCause() + "|" + w;
    }

    /** Legt die Pruefdatei an; bei den Namen steht die Marke im Namen der Datei oder des Ordners. */
    private Path anlegen(Stelle s, byte[] bytes) throws IOException {
        String art = BildLeckStellen.namensart(s);
        Path ordner = wurzel.resolve("o" + s.nr());
        Files.createDirectory(ordner);
        if ("ordner".equals(art)) {
            ordner = Files.createDirectory(ordner.resolve(s.marke()));
        }
        String name = "datei".equals(art) ? s.marke() + "." + s.endung() : "bild." + s.endung();
        return Files.write(ordner.resolve(name), bytes);
    }

    /** Alles, was der Anwender sehen koennte, ausser der Ausgabe: Text, Bericht, Textdarstellungen. */
    private static String sichtbar(GeladeneDatei d, Dateiquelle q) {
        return d.text() + "|" + d + "|" + d.bericht() + "|" + q + "|" + d.bericht().bild().orElseThrow();
    }

    /** Pseudonymisiert den geladenen Text und gibt die Bytes der Ausgabe zurueck. */
    private static Ausgabe ausgabe(GeladeneDatei d) throws DateiAbgelehnt {
        var scanner = DateiTestHilfe.standard();
        var funde = scanner.apply(d.text());
        var r = new Pseudonymizer().pseudonymize(d.text(), funde);
        return Dateien.pseudonymisiert(d, r.text(), funde, r.mapping(), scanner, Set.of());
    }

    // ------------------------------------------------------------------------------------------------ alle Stellen

    @Test
    void jedeStelle_istNurMitDemWertnamenAbgelehnt_oderDieMarkeStehtNirgendsRohInDerAusgabe() throws Exception {
        int geladen = 0;
        int abgelehnt = 0;
        List<String> verstoesse = new ArrayList<>();
        List<Stelle> stellen = BildLeckStellen.gesamt();
        assertTrue(stellen.size() >= MINDEST_STELLEN, "Stellen: " + stellen.size());
        for (Stelle s : stellen) {
            Path datei = anlegen(s, s.datei().get());
            Dateiquelle q = Dateiquelle.aus(datei.toString());
            try {
                GeladeneDatei d = Dateien.laden(q, FesteTexterkennung.fest(OHNE_MARKE));
                geladen++;
                if (s.erwartung() == Erwartung.ABGELEHNT) {
                    verstoesse.add(s.name() + ": haette abgelehnt werden muessen");
                }
                pruefeAusgabe(s, d, q, verstoesse);
            } catch (DateiAbgelehnt e) {
                abgelehnt++;
                if (s.erwartung() != Erwartung.ABGELEHNT) {
                    verstoesse.add(s.name() + ": unerwartet abgelehnt, M-" + e.grund().nummer());
                }
                String alles = sichtbar(e);
                if (alles.contains(s.marke()) || alles.contains(GEMEINSAMER_ANFANG)
                        || alles.contains(datei.toString())) {
                    verstoesse.add(s.name() + ": Marke oder Pfad in der Ablehnung");
                }
                assertEquals(e.grund().name(), e.getMessage(), s.name());
                assertNull(e.getCause(), s.name());
            }
        }
        assertEquals(List.of(), verstoesse);
        assertTrue(geladen >= MINDEST_GELADEN, "mindestens 25 Stellen geladen: " + geladen);
        assertEquals(1, abgelehnt, "genau die eine ungueltig gebaute Stelle");
    }

    private static void pruefeAusgabe(Stelle s, GeladeneDatei d, Dateiquelle q, List<String> verstoesse)
            throws DateiAbgelehnt {
        String alles = sichtbar(d, q);
        if (alles.contains(s.marke()) || alles.contains(GEMEINSAMER_ANFANG)) {
            verstoesse.add(s.name() + ": Marke in Text, Bericht oder Textdarstellung");
        }
        if (roh(ausgabe(d).bytes(), s.marke())) {
            verstoesse.add(s.name() + ": Marke in den Bytes der Ausgabe");
        }
    }

    // ------------------------------------------------------------------------------------------------ Pixeltext

    @Test
    void liestDieErkennungDenPixeltextRichtig_wirdDieMarkeErsetzt_nieRohAusgegeben() throws Exception {
        int geprueft = 0;
        for (PixelStelle p : BildLeckStellen.pixelStellen()) {
            Stelle s = p.stelle();
            if (s.erwartung() != Erwartung.ERSETZT_ODER_NICHT_GELESEN) {
                continue;
            }
            Path datei = anlegen(s, s.datei().get());
            Dateiquelle q = Dateiquelle.aus(datei.toString());
            GeladeneDatei d = Dateien.laden(q, FesteTexterkennung.fest(String.join("\n", p.sollZeilen())));
            assertTrue(d.text().contains(s.marke()), s.name() + ": die Erkennung hat die Marke gelesen");
            Ausgabe a = ausgabe(d);
            assertFalse(roh(a.bytes(), s.marke()), s.name() + ": Marke roh in der Ausgabe");
            assertTrue(a.ersetzt() >= 1, s.name() + ": die Marke wurde ersetzt");
            geprueft++;
        }
        assertTrue(geprueft >= MINDEST_PIXELTEXT, "Stellen mit Pixeltext: " + geprueft);
    }

    // ------------------------------------------------------------------------------------------------ Namen

    @Test
    void derNameDerZieldatei_istM16_ohneDenNamen_undGeladenWirdNurDerNameDerQuelleNieAusgegeben() throws Exception {
        Stelle ziel = BildLeckStellen.pixel().stream().filter(s -> "ziel".equals(BildLeckStellen.namensart(s)))
                .findFirst().orElseThrow();
        Path quelle = anlegen(ziel, ziel.datei().get());
        Dateiquelle q = Dateiquelle.aus(quelle.toString());
        for (Dateiformat f : List.of(Dateiformat.PNG, Dateiformat.JPEG)) {
            DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> Dateien
                    .zielPruefen(wurzel.resolve(ziel.marke() + ".png").toString(), f, List.of(q)));
            assertEquals(Ablehnung.ZIEL, e.grund());
            assertFalse(sichtbar(e).contains(GEMEINSAMER_ANFANG), "der Name steht nicht in der Ablehnung");
        }
        var geprueft = Dateien.zielPruefen(wurzel.resolve(ziel.marke() + ".txt").toString(), Dateiformat.PNG,
                List.of(q));
        assertFalse(geprueft.toString().contains(GEMEINSAMER_ANFANG), "toString nennt den Namen nicht");
    }
}
