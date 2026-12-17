package de.skillshield.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.bild.BildProbeQuellen;
import de.skillshield.io.bild.BildProbeQuellen.Pruefdatei;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * [L] Festigkeit des Ladens von Bildern in einer zweiten JVM mit fester Ausgabe der Texterkennung
 * (datei-import-screenshots T-12a; AK-40 [L], AK-58; N-125 Nr. 1). Es wird <b>nie echt erkannt</b>: Der Teil [T] von
 * AK-40 mit der echten Erkennung gehört zu T-12b. Der eingefrorene Prüfstand ({@code BoeseBilder}, 157 Dateien, mit der
 * benannten Ausnahme {@code jpeg-exif-drehung-90} nach N-64) und die 200 Zufallsbilder werden nacheinander über die
 * Sitzung geladen: jede Datei ist geladen oder mit genau einer Meldung abgelehnt, der Zustand nach jeder Ablehnung ist
 * unverändert, es gibt keine ungefangene Ausnahme und keinen Absturz der JVM. Die Probe läuft ohne Bildschirm; der
 * Test belegt aus dem Klassenprotokoll, dass dabei weder Fenster noch Systemschriften gebraucht wurden (AK-58).
 * Gegenprobe: Ein falscher Sollwert lässt die Probe mit Code 4 enden. Bericht:
 * {@code target/datei-messung/bild-t12a-festigkeit.txt}.
 */
class BildFestigkeitIT {

    private static final String BASIS = "basis.png";
    private static final String GRUPPE_PRUEFSTAND = "pruefstand";
    private static final String GRUPPE_ZUFALL = "zufall";
    private static final String GRUPPE_KONTROLLE = "kontrolle";
    private static final List<String> FENSTER_UND_SCHRIFT = List.of("sun.awt.windows.", "sun.font.", "java.awt.Frame",
            "javax.swing.");

    @TempDir
    Path wurzel;

    private record Lauf(ZweiteJvm jvm, ZweiteJvm.Ergebnis ergebnis, Path ordner, List<String> klassen) { }

    private Lauf lauf(List<String> listeZeilen, List<List<Pruefdatei>> dateien) throws Exception {
        ZweiteJvm jvm = new ZweiteJvm(Files.createDirectory(wurzel.resolve("jvm")));
        Path ordner = Files.createDirectory(wurzel.resolve("quellen"));
        Files.write(ordner.resolve(BASIS), BildProbeQuellen.pngEinfach());
        for (List<Pruefdatei> gruppe : dateien) {
            for (Pruefdatei d : gruppe) {
                Files.write(ordner.resolve(d.name()), d.bytes());
            }
        }
        Path liste = Files.write(wurzel.resolve("liste.txt"), listeZeilen);
        Path klassenLog = wurzel.resolve("klassen.log");
        ZweiteJvm.Ergebnis e = BildItHilfe.startProbe(jvm, BildItHilfe.klassenpfad(),
                List.of(BildItHilfe.klassenProtokoll(klassenLog)), BildProbe.MODUS_FESTIGKEIT, ordner.toString(),
                liste.toString());
        return new Lauf(jvm, e, ordner, BildItHilfe.klassenZeilen(klassenLog));
    }

    private static List<String> listeZeilen(List<Pruefdatei> pruefstand, List<Pruefdatei> zufall) {
        List<String> zeilen = new ArrayList<>();
        pruefstand.forEach(d -> zeilen.add(GRUPPE_PRUEFSTAND + "|" + d.name() + "|" + d.zulaessig()));
        zufall.forEach(d -> zeilen.add(GRUPPE_ZUFALL + "|" + d.name() + "|" + d.zulaessig()));
        return zeilen;
    }

    private static Map<String, Integer> zahlen(String text) {
        Map<String, Integer> m = new TreeMap<>();
        for (String teil : text.replace("{", "").replace("}", "").split(", ")) {
            String[] kv = teil.split("=");
            m.put(kv[0], Integer.parseInt(kv[1]));
        }
        return m;
    }

    /** Die Zeile {@code Gruppe {…}} der Ausgabe als Zahlen je Ausgang. */
    private static Map<String, Integer> gruppe(String ausgabe, String gruppe) {
        for (String zeile : ausgabe.split("\\R")) {
            if (zeile.startsWith(gruppe + " {")) {
                return zahlen(zeile.substring(gruppe.length() + 1));
            }
        }
        throw new AssertionError("Gruppe fehlt in der Ausgabe: " + gruppe);
    }

    @Test
    void pruefstandUndZweihundertZufallsbilder_laufenOhneAbsturzMitGenauEinerMeldung_beiFesterErkennung()
            throws Exception {
        List<Pruefdatei> pruefstand = BildProbeQuellen.pruefstand();
        List<Pruefdatei> zufall = BildProbeQuellen.zufallsbilder();
        Lauf l = lauf(listeZeilen(pruefstand, zufall), List.of(pruefstand, zufall));
        List<String> vorher = BildItHilfe.stand(l.ordner());

        assertEquals(0, l.ergebnis().code(), l.ergebnis().fehlerausgabe());
        assertEquals("", l.ergebnis().fehlerausgabe(), "AK-55: der Fehlerstrom bleibt leer");
        Map<String, Integer> p = gruppe(l.ergebnis().standardausgabe(), GRUPPE_PRUEFSTAND);
        Map<String, Integer> z = gruppe(l.ergebnis().standardausgabe(), GRUPPE_ZUFALL);
        assertEquals(BildProbeQuellen.ANZAHL_PRUEFSTAND, p.values().stream().mapToInt(Integer::intValue).sum());
        assertEquals(BildProbeQuellen.ANZAHL_ZUFALL, z.values().stream().mapToInt(Integer::intValue).sum());
        assertTrue(p.getOrDefault("GELADEN", 0) > 0 && p.size() > 1, "der Pruefstand hat Gueltige und Ablehnungen");
        assertTrue(z.containsKey("GELADEN") && z.size() > 1, "die Zufallsbilder haben beides: " + z);
        assertEquals(List.of(), l.jvm().spuren(), "nichts in Arbeits-, Temp- und Heimordner der zweiten JVM");
        assertEquals(vorher, BildItHilfe.stand(l.ordner()), "die Quellen bleiben byte-gleich");
        Map<String, String> w = BildItHilfe.werte(l.ergebnis().standardausgabe());
        assertEquals("true", w.get("headless"), "AK-58: die zweite JVM ist ohne Bildschirm");
        assertEquals("0", w.get("fenster"), "AK-58: es ist kein Fenster entstanden");
        List<String> nutzung = l.klassen().stream()
                .filter(z1 -> FENSTER_UND_SCHRIFT.stream().anyMatch(z1::contains)).toList();
        assertEquals(List.of(), nutzung, "AK-58: weder Fenster noch Systemschrift noch Swing wurden geladen");
        BildItHilfe.bericht("bild-t12a-festigkeit.txt", List.of(
                "T-12a BildFestigkeitIT [L] mit FesteTexterkennung, nicht die echte Erkennung",
                "Pruefstand: " + p, "Zufallsbilder: " + z, "erkennungen=" + w.get("erkennungen"),
                "geladene Klassen insgesamt: " + l.klassen().size(), "headless=" + w.get("headless"),
                "fenster=" + w.get("fenster")));
    }

    @Test
    void einFalscherSollwertLaesstDieProbeMitCode4EndenUndNenntNurDenSchritt() throws Exception {
        Pruefdatei abgeschnitten = new Pruefdatei("kontrolle.png", "GELADEN", BildProbeQuellen.pngAbgeschnitten());
        List<String> zeilen = List.of(GRUPPE_KONTROLLE + "|kontrolle.png|GELADEN");

        Lauf l = lauf(zeilen, List.of(List.of(abgeschnitten)));

        assertEquals(BildProbe.CODE_PRUEFUNG, l.ergebnis().code());
        assertEquals("PROBE-FEHLER im Schritt kontrolle-1-sollwert" + System.lineSeparator(),
                l.ergebnis().fehlerausgabe());
        assertFalse(l.ergebnis().standardausgabe().contains("kontrolle.png"));
    }

    @Test
    void dieZahlenDerGruppeWerdenAusDerAusgabeGelesen() {
        assertEquals(Map.of("GELADEN", 3, "M-7", 2), gruppe("pruefstand {GELADEN=3, M-7=2}\nzufall {M-7=1}\n",
                GRUPPE_PRUEFSTAND));
        assertEquals(Map.of("M-7", 1), gruppe("pruefstand {GELADEN=3, M-7=2}\nzufall {M-7=1}\n", GRUPPE_ZUFALL));
    }
}
