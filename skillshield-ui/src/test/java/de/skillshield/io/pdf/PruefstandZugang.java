package de.skillshield.io.pdf;

import java.util.ArrayList;
import java.util.List;

/**
 * Lesezugang der ui-Tests zum Pruefstand der PDF-Dateien (datei-import-pdf T-7, AK-29, AK-60): Die Stellen des
 * Lecktests und der Fehlalarm-Korpus liegen als paketinterne Klassen im Testbaum von skillshield-io
 * ({@code PdfLeckStellen}, {@code PdfFehlalarmKorpus}); der Pruefstand ist eingefroren und bleibt unveraendert. Diese
 * Klasse liegt bewusst im selben Paketnamen und reicht nur die Werte nach aussen weiter (Bytes, Namen, Erwartung);
 * sie baut keine eigene Datei und aendert nichts. Nur Testcode, alle Daten erfunden.
 */
public final class PruefstandZugang {

    /** Was das Produkt mit der Marke einer Stelle tun muss (wie {@code PdfLeckStellen.Erwartung}). */
    public enum Erwartung { ERSETZT, NICHT_UEBERNOMMEN, M7, M8, M13 }

    /**
     * Eine Stelle des Lecktests.
     *
     * @param nr Nummer (1 bis 58)
     * @param name Kennung
     * @param erwartung Erwartung an das Produkt
     * @param marke die Marke dieser Stelle
     * @param datei die Pruefdatei
     * @param nachweisImEingang ob die Marke nachweislich an ihrer Stelle der Eingabe steht
     * @param quellname Dateiname der Quelle (mit der Marke) oder {@code null}
     * @param quellordner Ordnername der Quelle (mit der Marke) oder {@code null}
     * @param beilageName Name einer zweiten Datei oder {@code null}
     * @param beilage Inhalt der zweiten Datei oder {@code null}
     */
    public record Stelle(int nr, String name, Erwartung erwartung, String marke, byte[] datei,
            boolean nachweisImEingang, String quellname, String quellordner, String beilageName, byte[] beilage) {

        /** Ohne Marke und ohne Inhalt. */
        @Override
        public String toString() {
            return "Stelle[nr=" + nr + ", name=" + name + "]";
        }
    }

    /** Eine Datei des Fehlalarm-Korpus. */
    public record KorpusDatei(String name, byte[] bytes, int seiten) {

        /** Ohne Inhalt. */
        @Override
        public String toString() {
            return "KorpusDatei[name=" + name + "]";
        }
    }

    private PruefstandZugang() { }

    /** Alle Stellen in der Reihenfolge des Pruefstands. */
    public static List<Stelle> stellen() {
        List<Stelle> aus = new ArrayList<>();
        for (PdfLeckStellen.Stelle s : PdfLeckStellen.alle()) {
            byte[] datei = s.datei().get();
            aus.add(new Stelle(s.nr(), s.name(), Erwartung.valueOf(s.erwartung().name()), s.marke(), datei,
                    s.nachweis().test(datei), s.quellname(), s.quellordner(), s.beilageName(), s.beilage()));
        }
        return aus;
    }

    /** Alle Dateien des Fehlalarm-Korpus (keine enthaelt einen schuetzenswerten Wert). */
    public static List<KorpusDatei> fehlalarmKorpus() {
        List<KorpusDatei> aus = new ArrayList<>();
        for (PdfFehlalarmKorpus.Pdf p : PdfFehlalarmKorpus.alle()) {
            aus.add(new KorpusDatei(p.name(), p.bytes(), p.seiten()));
        }
        return aus;
    }
}
