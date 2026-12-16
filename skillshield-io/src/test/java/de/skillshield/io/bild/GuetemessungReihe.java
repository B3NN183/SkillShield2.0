package de.skillshield.io.bild;

import de.skillshield.io.bild.GuetemessungLauf.Ergebnis;
import de.skillshield.io.bild.GuetemessungLauf.Umfang;
import de.skillshield.io.bild.OcrMessHilfe.Einstellung;
import de.skillshield.io.bild.OcrMessHilfe.Invertieren;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Die benannten Messreihen der Guetemessung von datei-import-screenshots T-5 (Plan A-6): Je Einstellung eine Reihe, in
 * der eine Einstellung wechselt und die anderen auf dem Ausgangspunkt {@link Einstellung#BASIS} bleiben (oder, mit
 * {@code <reihe>@<Kennung>}, auf der Kennung). Eine Reihe heisst {@code psm}, {@code faktor}, {@code invert},
 * {@code dawg}, {@code engine} oder {@code dpi}; {@code einzeln:} mit einer Kennung misst genau diese Einstellung.
 * Die Ergebnisse stehen als Zahlen in {@code target/datei-messung/t5/<kennung>-<umfang>.txt}. Aufruf als Programm:
 * {@code <reihe> <KLEIN|VOLL>}. Nur Testcode.
 */
public final class GuetemessungReihe {

    /** Der Ordner der Ergebnisse. */
    static final Path ORDNER = OcrMessHilfe.ARBEIT;

    /**
     * Die nach der Messung gewaehlte Einstellung (Plan A-6; die Begruendung steht in {@code messung-t5.txt}): eine
     * Spalte mit verschiedenen Groessen, Faktor 2, Invertieren nach der Voreinstellung der Engine, ohne Woerterbuecher
     * (gleiche Zahlen wie mit; Gleichstand), nur die LSTM-Engine, Aufloesungsangabe 150.
     */
    static final Einstellung GEWAEHLT = new Einstellung(4, 2, Invertieren.ENGINE, false, 1, 150);

    private GuetemessungReihe() { }

    /** Die Einstellungen einer benannten Reihe. */
    static List<Einstellung> reihe(String vollerName) {
        // "<reihe>@<Kennung>": die anderen Einstellungen bleiben auf der Kennung statt auf dem Ausgangspunkt
        int at = vollerName.indexOf('@');
        String name = at < 0 ? vollerName : vollerName.substring(0, at);
        Einstellung b = at < 0 ? Einstellung.BASIS : Einstellung.aus(vollerName.substring(at + 1));
        List<Einstellung> l = new ArrayList<>();
        switch (name) {
            case "psm" -> {
                for (int m : new int[] {3, 4, 6, 11}) {
                    l.add(b.mitSeitenmodus(m));
                }
            }
            case "faktor" -> {
                for (int f : new int[] {1, 2, 3}) {
                    l.add(b.mitFaktor(f));
                }
            }
            case "invert" -> {
                for (Invertieren i : Invertieren.values()) {
                    l.add(b.mitInvertieren(i));
                }
            }
            case "dawg" -> {
                l.add(b.mitWoerterbuechern(true));
                l.add(b.mitWoerterbuechern(false));
            }
            case "engine" -> {
                for (int o : new int[] {3, 1}) {
                    l.add(b.mitEngine(o));
                }
            }
            case "dpi" -> {
                for (int d : new int[] {0, 70, 96, 150, 300}) {
                    l.add(b.mitDpi(d));
                }
            }
            default -> {
                if (name.startsWith("einzeln:")) {
                    l.add(Einstellung.aus(name.substring("einzeln:".length())));
                } else {
                    throw new IllegalArgumentException("Reihe unbekannt");
                }
            }
        }
        return l;
    }

    /** Datei zu einer Einstellung und einem Umfang. */
    static Path datei(Einstellung e, Umfang u) {
        return ORDNER.resolve(e.kennung() + "-" + u.name().toLowerCase(java.util.Locale.ROOT) + ".txt");
    }

    /** Misst eine Reihe und schreibt je Einstellung eine Datei mit Kennzahlen und Zeilen (nur Zahlen). */
    static List<Ergebnis> laufe(String name, Umfang u) {
        List<Ergebnis> alle = new ArrayList<>();
        for (Einstellung e : reihe(name)) {
            Ergebnis r = GuetemessungLauf.messe(e, u);
            schreibe(r);
            alle.add(r);
        }
        return alle;
    }

    /** Schreibt das Ergebnis: erst die Kennzahlen als {@code name=wert}, dann die Zeilen zur Ansicht. */
    static void schreibe(Ergebnis r) {
        List<String> z = new ArrayList<>();
        z.add("# " + r.einstellung().kennung() + " " + r.umfang());
        for (Map.Entry<String, Double> w : r.werte().entrySet()) {
            z.add(w.getKey() + "=" + String.format(java.util.Locale.ROOT, "%.4f", w.getValue()));
        }
        z.add("# Ansicht");
        z.addAll(r.zeilen());
        try {
            Files.createDirectories(ORDNER);
            Files.write(datei(r.einstellung(), r.umfang()), (String.join("\n", z) + "\n")
                    .getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException("Ergebnis nicht schreibbar", e);
        }
    }

    /** Einstieg als Programm. */
    public static void main(String[] args) {
        System.setProperty("java.awt.headless", "true");
        for (Ergebnis r : laufe(args[0], Umfang.valueOf(args[1]))) {
            System.out.println(r.einstellung().kennung() + " " + r.umfang() + " ms/Bild "
                    + String.format(java.util.Locale.ROOT, "%.0f", r.wert("zeit.proBildMs")));
        }
    }
}
