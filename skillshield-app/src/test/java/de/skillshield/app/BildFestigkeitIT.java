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
 * (datei-import-screenshots T-12a; AK-40 [L], AK-58; N-125 Nr. 1). Die Tests dieses Teils erkennen <b>nie echt</b>;
 * der [T]-Test von AK-40 steht am Ende der Klasse (T-12b). Der eingefrorene Prüfstand ({@code BoeseBilder}, 157
 * Dateien, mit der benannten Ausnahme {@code jpeg-exif-drehung-90} nach N-64) und die 200 Zufallsbilder werden
 * nacheinander über die Sitzung geladen: jede Datei ist geladen oder mit genau einer Meldung abgelehnt, der Zustand
 * nach jeder Ablehnung ist unverändert, es gibt keine ungefangene Ausnahme und keinen Absturz der JVM. Die Probe
 * läuft ohne Bildschirm; der Test belegt aus dem Klassenprotokoll, dass dabei weder Fenster noch Systemschriften
 * gebraucht wurden (AK-58). Gegenprobe: Ein falscher Sollwert lässt die Probe mit Code 4 enden. Bericht:
 * {@code target/datei-messung/bild-t12a-festigkeit.txt}.
 */
class BildFestigkeitIT {

    private static final String BASIS = "basis.png";
    private static final String TEXTBILD = "text-1.png";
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

    /**
     * [T] AK-40 mit der echten Erkennung (datei-import-screenshots T-12b, N-136 Nr. 8): Prüfstand (157 Dateien) und
     * 200 Zufallsbilder laufen nacheinander über die Sitzung mit der Voreinstellung des Produkts. Kein Absturz und
     * kein Hängen (Zeitgrenze des Laufs); jede Datei endet geladen oder mit genau einer Meldung und der Zustand nach
     * einer Ablehnung bleibt unverändert (die Probe prüft das hart). Eine Datei, die anders endet als mit fester
     * Ausgabe, ist ein Befund an die Hauptsitzung (N-136 Nr. 8): Gültige Bilder ohne lesbaren Text enden mit echter
     * Erkennung mit M-3 oder M-26 statt geladen; das ist die Folge der echten Erkennung und steht mit Zahl und Namen im
     * Bericht. Jedes andere abweichende Ende lässt den Test fehlschlagen. Ein Bild mit Text endet geladen (Kontrolle).
     * Bericht mit Gesamtzeit: {@code target/datei-messung/bild-t12b-festigkeit.txt}.
     */
    @Test
    void pruefstandUndZweihundertZufallsbilder_laufenMitEchterErkennungOhneAbsturzUndOhneAbweichung()
            throws Exception {
        BildEchtHilfe.voraussetzung();
        List<Pruefdatei> pruefstand = BildProbeQuellen.pruefstand();
        List<Pruefdatei> zufall = BildProbeQuellen.zufallsbilder();
        ZweiteJvm jvm = new ZweiteJvm(Files.createDirectory(wurzel.resolve("jvm")));
        Path ordner = Files.createDirectory(wurzel.resolve("quellen"));
        Files.write(ordner.resolve(BASIS), BildEchtHilfe.sitzungsbild());
        for (List<Pruefdatei> gruppe : List.of(pruefstand, zufall)) {
            for (Pruefdatei d : gruppe) {
                Files.write(ordner.resolve(d.name()), d.bytes());
            }
        }
        Files.write(ordner.resolve(TEXTBILD), BildEchtHilfe.sitzungsbild());
        List<String> zeilen = new ArrayList<>(listeZeilen(pruefstand, zufall));
        zeilen.add(GRUPPE_KONTROLLE + "|" + TEXTBILD + "|GELADEN");
        Path liste = Files.write(wurzel.resolve("liste.txt"), zeilen);
        Path bericht = wurzel.resolve("bericht.txt");
        List<String> vorher = BildItHilfe.stand(ordner);

        ZweiteJvm.Ergebnis e = BildEchtHilfe.starte(jvm, List.of(), Map.of(), BildEchtHilfe.klassenpfad(),
                BildEchtProbe.MODUS_FESTIGKEIT, ordner.toString(), liste.toString(), bericht.toString());

        assertEquals(0, e.code(), e.fehlerausgabe());
        assertEquals("", e.standardausgabe(), "AK-55: die Standardausgabe bleibt leer");
        assertEquals("", e.fehlerausgabe(), "AK-55: der Fehlerstrom bleibt leer");
        Map<String, List<String>> w = BildEchtHilfe.werteListen(bericht);
        Map<String, Integer> p = zahlen(BildEchtHilfe.wert(w, "statistik." + GRUPPE_PRUEFSTAND));
        Map<String, Integer> z = zahlen(BildEchtHilfe.wert(w, "statistik." + GRUPPE_ZUFALL));
        assertEquals(BildProbeQuellen.ANZAHL_PRUEFSTAND, p.values().stream().mapToInt(Integer::intValue).sum());
        assertEquals(BildProbeQuellen.ANZAHL_ZUFALL, z.values().stream().mapToInt(Integer::intValue).sum());
        assertTrue(p.size() > 1, "der Pruefstand endet mit mehr als einem Ausgang");
        assertEquals(Map.of("GELADEN", 1), zahlen(BildEchtHilfe.wert(w, "statistik." + GRUPPE_KONTROLLE)),
                "das Bild mit Text wird geladen");
        List<String> abweichungen = w.getOrDefault("abweichung", List.of());
        assertEquals(List.of(), unerwartet(abweichungen),
                "abweichende Enden ausser M-3 und M-26 bei einem Soll mit GELADEN (Name|Soll|Ausgang)");
        assertEquals(List.of(), jvm.spuren(), "nichts in Arbeits-, Temp- und Heimordner der zweiten JVM");
        assertEquals(vorher, BildItHilfe.stand(ordner), "die Quellen bleiben byte-gleich");
        assertEquals("true", BildEchtHilfe.wert(w, "headless"), "AK-58: die zweite JVM ist ohne Bildschirm");
        assertEquals("0", BildEchtHilfe.wert(w, "fenster"), "AK-58: es ist kein Fenster entstanden");
        List<String> bericht2 = new ArrayList<>(List.of(
                "T-12b BildFestigkeitIT [T]: echte Erkennung, Pruefstand und Zufallsbilder ueber die Sitzung",
                "Pruefstand: " + p, "Zufallsbilder: " + z,
                "Gesamtzeit der Durchlaeufe in Millisekunden: " + BildEchtHilfe.wert(w, "millis"),
                "Abweichungen vom Sollwert (Befund an die Hauptsitzung): " + abweichungen.size(),
                "davon M-3: " + abweichungen.stream().filter(a -> a.endsWith("|M-3")).count()
                        + ", M-26: " + abweichungen.stream().filter(a -> a.endsWith("|M-26")).count()));
        abweichungen.forEach(a -> bericht2.add("abweichung " + a));
        BildItHilfe.bericht("bild-t12b-festigkeit.txt", bericht2);
    }

    /**
     * Die Abweichungen ({@code Name|Soll|Ausgang}), die nicht zulässig sind: zulässig ist nur der Ausgang M-3 oder M-26
     * bei einem Soll, das {@code GELADEN} enthält (ein gültiges Bild ohne lesbaren Text).
     */
    static List<String> unerwartet(List<String> abweichungen) {
        return abweichungen.stream().filter(a -> {
            String[] t = a.split("\\|", -1);
            boolean sollGeladen = List.of(t[1].split(",")).contains("GELADEN");
            return !(sollGeladen && (t[2].equals("M-3") || t[2].equals("M-26")));
        }).toList();
    }

    @Test
    void dieAuswertungDerAbweichungen_lehntM3BeiEinemSollOhneGeladenAb_undLaesstEsMitGeladenZu() {
        String ohne = "a.png|M-7|M-3";
        String ohneZwei = "b.png|M-7,M-21,M-23|M-26";
        String mit = "c.png|GELADEN|M-3";
        String mitZufall = "d.png|GELADEN,M-7,M-21,M-23|M-26";
        String andererAusgang = "e.png|GELADEN|M-27";

        assertEquals(List.of(ohne, ohneZwei, andererAusgang),
                unerwartet(List.of(ohne, ohneZwei, mit, mitZufall, andererAusgang)));
    }

    @Test
    void dieZahlenDerGruppeWerdenAusDerAusgabeGelesen() {
        assertEquals(Map.of("GELADEN", 3, "M-7", 2), gruppe("pruefstand {GELADEN=3, M-7=2}\nzufall {M-7=1}\n",
                GRUPPE_PRUEFSTAND));
        assertEquals(Map.of("M-7", 1), gruppe("pruefstand {GELADEN=3, M-7=2}\nzufall {M-7=1}\n", GRUPPE_ZUFALL));
    }
}
