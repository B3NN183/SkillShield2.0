package de.skillshield.ui.logik;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.io.bild.BildPruefbilder;
import de.skillshield.io.bild.BildPruefbilder.LeckStelle;
import de.skillshield.ui.logik.Attrappen.TestZwischenablage;
import de.skillshield.ui.logik.DateiAttrappen.DateiDialoge;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * [T] Der Lecktest ueber alle Stellen mit der echten Texterkennung (datei-import-screenshots T-13, N-146 Nr. 10; AK-61,
 * das zentrale Sicherheitskriterium): Alle 43 Stellen (Metadaten 1 bis 33, Pixeltext und Namen 101 bis 110) laufen als
 * echte Dateien durch die {@link Sitzung} mit der Texterkennung des Produkts: Laden, Scannen, Speichern als
 * {@code .txt}, "Fuer KI kopieren". Das Ergebnis jeder Stelle ist "Datei abgelehnt" oder "der Kern der Marke steht
 * nirgends": nicht in Bericht, Statuszeile, Fenstertitel, Fehlertexten, Rueckfragetexten, Namensvorschlag und den
 * Textdarstellungen der Sitzung, nicht in der Zwischenablage (eine Attrappe im Speicher) und nicht in den Bytes der
 * gespeicherten Datei (UTF-8, UTF-16 in beiden Reihenfolgen, Latin-1). Gesucht wird die Marke und ihr Kern (der Teil
 * vor dem {@code @}). Bei Pixeltext, der falsch gelesen wird, ist ein entstellter Rest ({@code lecktest} oder die
 * Domain ohne den Kern) kein Fehler; die Reste werden gezaehlt und im Bericht genannt. Einzige Ausnahme ist das
 * Anzeigefeld mit dem Namen der Quelle (G-4). Die Metadaten-Stellen sind winzige leere Bilder: Die echte Erkennung
 * findet dort keinen Text, und die Datei wird mit M-3 abgelehnt; das ist ein erlaubter Ausgang, belegt aber nur, dass
 * nichts aus den Metadaten in einen Text oder eine Meldung gelangt. Teil von AK-61: Standardstroeme und Protokoll
 * pruefen {@code BildProtokollIT} und {@code BildStandardwegIT} in app; der Fenstertitel ist der feste Text der
 * Oberflaeche.
 * Alle Daten sind erfunden; alle Dateien liegen in {@code @TempDir}; der Bericht unter {@code target/datei-messung}
 * traegt nur Zahlen.
 */
class BildLecktestGesamtTest {

    private static final int STELLEN = 43;
    private static final List<Charset> KODIERUNGEN = List.of(StandardCharsets.UTF_8, StandardCharsets.UTF_16LE,
            StandardCharsets.UTF_16BE, StandardCharsets.ISO_8859_1);
    private static final String GEMEINSAMER_ANFANG = "lecktest";
    private static final String DOMAIN = "example.org";
    private static final String BERICHT = "t13-lecktest-gesamt.txt";

    @TempDir
    Path wurzel;

    private static String kern(String marke) {
        int at = marke.indexOf('@');
        return at < 0 ? marke : marke.substring(0, at);
    }

    /** Die Verstoesse eines Textes: Marke oder Kern kommen darin vor. */
    static List<String> verstoesse(String text, String marke, String wo) {
        List<String> v = new ArrayList<>();
        if (text.contains(marke)) {
            v.add(wo + ": Marke");
        } else if (text.contains(kern(marke))) {
            v.add(wo + ": Kern der Marke");
        }
        return v;
    }

    private static boolean roh(byte[] bytes, String text) {
        for (Charset c : KODIERUNGEN) {
            byte[] nadel = text.getBytes(c);
            for (int i = 0; i + nadel.length <= bytes.length; i++) {
                int j = 0;
                while (j < nadel.length && bytes[i + j] == nadel[j]) {
                    j++;
                }
                if (j == nadel.length) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Alle Texte, die die Oberflaeche zu Dateien zeigt, ausser dem Anzeigefeld mit dem Namen der Quelle. */
    private static String sichtbar(Sitzung sitzung, DateiDialoge dialoge, TestZwischenablage ablage) {
        StringBuilder b = new StringBuilder();
        b.append(sitzung.statusleiste().meldung()).append('|').append(sitzung.statusleiste().zuordnung());
        b.append('|').append(sitzung.dateibericht().orElse(""));
        b.append('|').append(sitzung).append('|').append(sitzung.dateibedienung());
        sitzung.geladeneDatei().ifPresent(d -> b.append('|').append(d).append('|').append(d.bericht()));
        b.append('|').append(Texte.FENSTERTITEL);
        b.append('|').append(dialoge.fehler).append('|').append(dialoge.fragetexte).append('|')
                .append(dialoge.vorschlaege).append('|').append(dialoge.fragen);
        b.append('|').append(sitzung.bedienzustand().sperrgrund().values());
        b.append('|').append(ablage.gesetzt).append('|').append(ablage.inhalt);
        return b.toString();
    }

    private Path quelle(LeckStelle s) throws IOException {
        Path ordner = Files.createDirectory(wurzel.resolve("o" + s.nr()));
        if ("ordner".equals(s.namensart())) {
            ordner = Files.createDirectory(ordner.resolve(s.marke()));
        }
        String name = "datei".equals(s.namensart()) ? s.marke() + "." + s.endung() : "bild." + s.endung();
        return Files.write(ordner.resolve(name), s.bytes());
    }

    private Path ziel(LeckStelle s) throws IOException {
        if ("ziel".equals(s.namensart())) {
            return Files.createDirectory(wurzel.resolve("z" + s.nr())).resolve(s.marke() + ".txt");
        }
        return wurzel.resolve("aus-" + s.nr() + ".txt");
    }

    @Test
    void jedeStelle_istAbgelehntOderDerKernDerMarkeStehtNirgends_mitEchterErkennung_AK61() throws IOException {
        BildPruefbilder.voraussetzung();
        List<LeckStelle> stellen = BildPruefbilder.leckstellen();
        assertEquals(STELLEN, stellen.size(), "43 Stellen");
        List<String> verstoesse = new ArrayList<>();
        int geladen = 0;
        int abgelehnt = 0;
        int pixelGelesen = 0;
        int pixelErsetzt = 0;
        int reste = 0;
        for (LeckStelle s : stellen) {
            DateiDialoge dialoge = new DateiDialoge();
            TestZwischenablage ablage = new TestZwischenablage();
            // dieselbe Sitzung wie Sitzung.standard, nur mit der echten Erkennung an der vorhandenen Installation
            Sitzung sitzung = new Sitzung(TextScanner.standard()::scan, ablage, dialoge,
                    BildPruefbilder.echteErkennung());
            dialoge.oeffnenPfade.add(quelle(s).toString());
            DateiAttrappen.ausfuehren(sitzung, sitzung.dateiOeffnenAnfordern(""));
            String wo = "Stelle " + s.nr();
            if (sitzung.geladeneDatei().isEmpty()) {
                abgelehnt++;
                if (s.namensart() != null) {
                    verstoesse.add(wo + ": die Stelle mit der Marke im Namen wurde abgelehnt, sie soll geladen werden");
                }
                verstoesse.addAll(verstoesse(sichtbar(sitzung, dialoge, ablage), s.marke(), wo + " abgelehnt"));
                if (dialoge.fehler.size() != 1 || !dialoge.fehler.get(0).equals(sitzung.statusleiste().meldung())) {
                    verstoesse.add(wo + ": genau eine Meldung, in Dialog und Statuszeile gleich");
                }
                continue;
            }
            geladen++;
            if (s.abgelehnt()) {
                verstoesse.add(wo + ": haette abgelehnt werden muessen");
            }
            String text = sitzung.geladeneDatei().orElseThrow().text();
            boolean gelesen = text.contains(s.marke());
            if (!s.pixeltext()) {
                verstoesse.addAll(verstoesse(text, s.marke(), wo + " Text"));
            }
            verstoesse.addAll(verstoesse(sichtbar(sitzung, dialoge, ablage), s.marke(), wo + " nach dem Laden"));
            Attrappen.scannen(sitzung, "ignoriert im Dateimodus");
            Path ziel = ziel(s);
            dialoge.speichernPfade.add(ziel.toString());
            DateiAttrappen.ausfuehren(sitzung, sitzung.dateiSpeichernAnfordern());
            sitzung.fuerKiKopieren();
            if (!dialoge.fehler.isEmpty() || !Files.isRegularFile(ziel)) {
                verstoesse.add(wo + ": nicht gespeichert oder Fehlermeldung");
                continue;
            }
            byte[] ausgabe = Files.readAllBytes(ziel);
            String fuerKi = sitzung.textFuerKi();
            verstoesse.addAll(verstoesse(fuerKi, s.marke(), wo + " Text fuer die KI"));
            verstoesse.addAll(verstoesse(sichtbar(sitzung, dialoge, ablage), s.marke(), wo + " nach dem Speichern"));
            if (roh(ausgabe, s.marke()) || roh(ausgabe, kern(s.marke()))) {
                verstoesse.add(wo + ": Marke oder Kern roh in der gespeicherten Datei");
            }
            if (s.pixeltext()) {
                pixelGelesen += gelesen ? 1 : 0;
                pixelErsetzt += gelesen && !fuerKi.contains(s.marke()) ? 1 : 0;
                String klein = fuerKi.toLowerCase(Locale.ROOT);
                reste += klein.contains(GEMEINSAMER_ANFANG) || klein.contains(DOMAIN) ? 1 : 0;
            }
        }
        Files.createDirectories(Path.of("target", "datei-messung"));
        Files.write(Path.of("target", "datei-messung", BERICHT), List.of(
                "Lecktest gesamt mit echter Erkennung (AK-61): Stellen " + stellen.size() + ", geladen " + geladen
                        + ", abgelehnt " + abgelehnt + ", Pixeltext-Stellen mit richtig gelesener Marke "
                        + pixelGelesen + ", davon ersetzt " + pixelErsetzt + ", entstellte Reste im Text fuer die KI "
                        + reste + ", Verstoesse " + verstoesse.size()));
        assertEquals(List.of(), verstoesse, "Halt: Marke oder Kern ausserhalb der Eingabe");
        assertTrue(geladen >= 1, "mindestens eine Stelle wurde geladen und lief durch Scan und Ausgabe");
        assertEquals(pixelGelesen, pixelErsetzt, "jede richtig gelesene Marke im Pixeltext wurde ersetzt");
    }

    @Test
    void esGibt43StellenOhneLuecke_unddieMarkenSindVerschieden() {
        List<LeckStelle> stellen = BildPruefbilder.leckstellen();
        assertEquals(STELLEN, stellen.size());
        Set<String> marken = new HashSet<>();
        for (LeckStelle s : stellen) {
            assertTrue(marken.add(s.marke()), "Marke doppelt: Stelle " + s.nr());
        }
    }

    @Test
    void gegenprobe_dieSucheSchlaegtAnEinerMarkeUndAnIhremKernAn_undNichtAnSauberemText() {
        String marke = "lecktest-12@example.org";
        assertEquals(List.of("x: Marke"), verstoesse("Text " + marke + " Ende", marke, "x"));
        assertEquals(List.of("x: Kern der Marke"), verstoesse("Text lecktest-12 @example.org", marke, "x"));
        assertEquals(List.of(), verstoesse("Text lecktest-13 und anderes", marke, "x"));
        assertTrue(roh("abc lecktest-12 def".getBytes(StandardCharsets.UTF_8), "lecktest-12"));
        assertTrue(roh("abc lecktest-12".getBytes(StandardCharsets.UTF_16LE), "lecktest-12"), "auch UTF-16 klein");
        assertTrue(roh("abc lecktest-12".getBytes(StandardCharsets.UTF_16BE), "lecktest-12"), "auch UTF-16 gross");
        assertFalse(roh("abc".getBytes(StandardCharsets.UTF_8), "lecktest-12"));
        assertEquals("LECK-23", kern("LECK-23"), "eine Marke ohne @ ist ihr eigener Kern");
    }
}
