package de.skillshield.io.bild;

import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.Dateiformat;
import de.skillshield.io.Texterkennung;
import de.skillshield.io.bild.GuetemessungLauf.Bild;
import de.skillshield.io.bild.GuetemessungLauf.Ergebnis;
import de.skillshield.io.bild.GuetemessungLauf.Umfang;
import de.skillshield.io.bild.OcrMessHilfe.Erkannt;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Die Guetemessung mit dem Produkt (datei-import-screenshots T-13, N-146 Nr. 1): dieselben Pruefbilder wie T-5, aber
 * nicht ueber die Messhilfen, sondern als Datei ueber {@link BildDatei#lesen(byte[], Dateiformat, Texterkennung)} mit
 * der Texterkennung des Produkts ({@link TesseractAnbindung}, fester Ort, feste Einstellungen), also ueber Dekodieren,
 * {@link Graustufen}, Vergroesserung und {@link BildBereinigung}. Die Rechnung ist die von {@link GuetemessungLauf}
 * ({@link GuetemessungAuswertung}, Schwellen unveraendert); nur die Erkennung kommt aus dem Produkt. Eine Ablehnung
 * M-3 oder M-26 des Produkts geht als leerer beziehungsweise nicht sicher lesbarer Text in die Rechnung ein, jede
 * andere Ablehnung ausser M-7 bei einem JPEG ist ein Fehlschlag der Messung (nur mit der Nummer, nie mit Text). Die
 * Ergebnisse stehen nur im Speicher; Berichte tragen nur Zahlen. Nur Testcode.
 */
final class BildGueteLauf {

    /** Die Systemeigenschaft der vollen Messung (alle Pruefbilder, die grossen Bilder); sonst eine Teilmenge. */
    static final String EIGENSCHAFT_VOLL = "skillshield.guete.voll";

    /** Wie das Produkt ein Bild beendet hat. */
    enum Ausgang { GELADEN, M3, M26, M7_JPEG }

    /**
     * Das Ergebnis des Produkts fuer ein Bild.
     *
     * @param ausgang wie das Bild endete
     * @param text der Text (nur im Speicher; leer bei einer Ablehnung)
     * @param woerter die Zahl der Woerter nach dem Bericht des Produkts (bei einer Ablehnung 0)
     * @param nanos die Dauer des Lesens
     */
    record Produkt(Ausgang ausgang, String text, int woerter, long nanos) {
        @Override
        public String toString() {
            return "Produkt[" + ausgang + ", zeichen=" + text.length() + ", woerter=" + woerter + "]";
        }
    }

    private static final int TSV_FELDER = 12;
    private static final int TSV_KONFIDENZ = 10;
    private static final int SICHER = 90;
    private static final int UNSICHER = 0;
    private static final int PNG_KENNUNG = 0x89;
    private static final int MIN_WOERTER_M26 = 10;
    private static final int PROBE_SCHRIFT = 40;
    private static final Texterkennung TEXTERKENNUNG = BildPruefbilder.texterkennungAm(TesseractOrt.ORDNER);
    private static final Map<String, Produkt> PRODUKTE = new HashMap<>();
    private static final Map<Umfang, Ergebnis> ERGEBNISSE = new EnumMap<>(Umfang.class);
    private static final Map<Ausgang, Integer> ZAEHLER = new EnumMap<>(Ausgang.class);

    private BildGueteLauf() { }

    /** Ob die volle Messung laeuft (Systemeigenschaft). */
    static boolean voll() {
        return Boolean.getBoolean(EIGENSCHAFT_VOLL);
    }

    /** Der Umfang dieses Laufs. */
    static Umfang umfang() {
        return voll() ? Umfang.VOLL : Umfang.KLEIN;
    }

    /** Das Format der Datei nach den ersten Bytes (die Pruefbilder sind PNG oder JPEG). */
    static Dateiformat format(byte[] bytes) {
        return bytes.length > 0 && (bytes[0] & 0xFF) == PNG_KENNUNG ? Dateiformat.PNG : Dateiformat.JPEG;
    }

    /** Eine TSV-Ausgabe mit {@code woerter} Woertern, die ersten {@code unsicher} mit Sicherheit 0 (nur Zahlen). */
    static String tsv(int woerter, int unsicher) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < woerter; i++) {
            String[] f = new String[TSV_FELDER];
            Arrays.fill(f, "0");
            f[0] = "5";
            f[TSV_KONFIDENZ] = Integer.toString(i < unsicher ? UNSICHER : SICHER);
            f[TSV_FELDER - 1] = "w";
            s.append(String.join("\t", f)).append('\n');
        }
        return s.toString();
    }

    /**
     * Ein Bild als PNG-Datei mit dem Text in den Zeilen (weisser Grund, schwarze Schrift, 8 Bit Grau, Schrift 40).
     * Geschrieben wird mit dem Schreiber des Malers, nur in den Speicher (keine Cache-Datei, kein eigenes ImageIO).
     */
    static byte[] png(String... zeilen) {
        MessBild.Bild b = MessBild.text(PROBE_SCHRIFT, zeilen);
        BufferedImage bild = new BufferedImage(b.breite(), b.hoehe(), BufferedImage.TYPE_BYTE_GRAY);
        bild.getRaster().setDataElements(0, 0, b.breite(), b.hoehe(), b.grau());
        return PruefbildMaler.schreibe(bild, PruefbildMaler.Format.PNG);
    }

    /** Liest die Bytes mit dem Produkt (nicht gemerkt). */
    static Produkt lese(byte[] bytes, String name) {
        long t0 = System.nanoTime();
        try {
            BildDatei.Ergebnis e = BildDatei.lesen(bytes, format(bytes), TEXTERKENNUNG);
            return new Produkt(Ausgang.GELADEN, e.text(), e.bericht().woerter(), System.nanoTime() - t0);
        } catch (DateiAbgelehnt e) {
            long dauer = System.nanoTime() - t0;
            Dateiformat f = format(bytes);
            return switch (e.grund()) {
                case KEIN_TEXT -> new Produkt(Ausgang.M3, "", 0, dauer);
                case NICHT_SICHER_LESBAR -> new Produkt(Ausgang.M26, "x", MIN_WOERTER_M26, dauer);
                case UNGUELTIG -> {
                    if (f != Dateiformat.JPEG) {
                        throw new IllegalStateException("Ablehnung M-" + e.grund().nummer() + " bei " + name);
                    }
                    yield new Produkt(Ausgang.M7_JPEG, "", 0, dauer);
                }
                default -> throw new IllegalStateException("Ablehnung M-" + e.grund().nummer() + " bei " + name);
            };
        }
    }

    /** Das Ergebnis des Produkts fuer ein Pruefbild; je Bild wird nur einmal gelesen. */
    static synchronized Produkt produkt(Bild b) {
        return PRODUKTE.computeIfAbsent(b.name(), k -> {
            Produkt p = lese(b.bytes(), b.name());
            ZAEHLER.merge(p.ausgang(), 1, Integer::sum);
            return p;
        });
    }

    /** Das Ergebnis des Produkts fuer ein schon gelesenes Pruefbild (ohne es zu lesen), sonst leer. */
    static synchronized Optional<Produkt> gelesen(Bild b) {
        return Optional.ofNullable(PRODUKTE.get(b.name()));
    }

    /** Das Produkt als {@link Erkannt} fuer die Rechnung von {@link GuetemessungLauf}. */
    static Erkannt erkenne(Bild b) {
        Produkt p = produkt(b);
        String tsv = switch (p.ausgang()) {
            case GELADEN -> tsv(p.woerter(), 0);
            case M26 -> tsv(MIN_WOERTER_M26, MIN_WOERTER_M26);
            default -> "";
        };
        return new Erkannt(p.text(), tsv, 0, p.nanos());
    }

    /** Die Messung mit dem Produkt ueber die Bilder des Umfangs; einmal je Umfang und Lauf. */
    static synchronized Ergebnis messe(Umfang u) {
        Ergebnis r = ERGEBNISSE.get(u);
        if (r == null) {
            r = GuetemessungLauf.messe(GuetemessungReihe.GEWAEHLT, u, BildGueteLauf::erkenne);
            ERGEBNISSE.put(u, r);
        }
        return r;
    }

    /** Wie oft das Produkt ein Bild so beendet hat (alle gelesenen Bilder des Laufs). */
    static synchronized int zahl(Ausgang a) {
        return ZAEHLER.getOrDefault(a, 0);
    }

    /** Schreibt einen Bericht unter {@code target/datei-messung/t13} (nur Zahlen und feste Ursachen). */
    static void bericht(String name, List<String> zeilen) {
        try {
            Files.createDirectories(DateiTestHilfe.MESSUNG.resolve("t13"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        DateiTestHilfe.schreibeMessung("t13/" + name, zeilen);
    }

    /** Der Pfad eines Berichts (Test). */
    static Path berichtPfad(String name) {
        return DateiTestHilfe.MESSUNG.resolve("t13").resolve(name);
    }

    /** Die Kennzahlen eines Ergebnisses als Zeilen {@code schluessel=wert}, sortiert (nur Zahlen). */
    static List<String> werteZeilen(Ergebnis r) {
        List<String> z = new ArrayList<>();
        for (Map.Entry<String, Double> w : new TreeMap<>(r.werte()).entrySet()) {
            z.add(w.getKey() + "=" + String.format(Locale.ROOT, "%.4f", w.getValue()));
        }
        return z;
    }

    /** Der Anteil als Prozent mit einer Nachkommastelle (kaufmaennisch gerundet, nur fuer die Anzeige). */
    static String prozent(double anteil) {
        return String.format(Locale.ROOT, "%.1f", anteil * 100);
    }
}
