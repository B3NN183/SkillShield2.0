package de.skillshield.io.pdf;

import de.skillshield.io.pdf.PdfBaukasten.Schrift;
import de.skillshield.io.pdf.PdfBaukasten.Seite;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Hundert zufaellige synthetische Pruef-PDFs (datei-import-pdf T-2, AK-42): feste Startzahl, Saetze aus den Korpora
 * und dem Referenz-Ticket (nur Saetze, die ueber den Baukasten und einen Leser unveraendert zurueckkommen), eine bis
 * fuenf Seiten, gemischte Schriftgroessen, Schriftarten (Helvetica oder die zusammengesetzte Schrift mit
 * ToUnicode-Zuordnung) und gemischter Aufbau (Querverweistabelle oder -strom mit Objektstrom, mit und ohne Flate).
 * Je Seite sind die Zeilen untereinander ohne Ueberlappung gesetzt; der erwartete Text ist die Folge der Zeilen.
 */
final class ZufallsPdfs {

    /** Startzahl des Zufallsgenerators. */
    static final long STARTZAHL = 20261213L;
    /** Zahl der Dateien. */
    static final int ANZAHL = 100;
    private static final int[] GROESSEN = {7, 8, 9, 10, 12};

    /**
     * Eine zufaellige Pruef-PDF.
     *
     * @param nr laufende Nummer (ab 1)
     * @param bytes die Datei
     * @param seitenZeilen die Zeilen je Seite (erwarteter Text)
     */
    record ZufallsPdf(int nr, byte[] bytes, List<List<String>> seitenZeilen) {
        /** Der erwartete Text: je Seite die Zeilen mit LF, Seiten durch eine Leerzeile getrennt. */
        String erwartet() {
            List<String> seiten = new ArrayList<>();
            for (List<String> z : seitenZeilen) {
                seiten.add(String.join("\n", z));
            }
            return String.join("\n\n", seiten);
        }
    }

    private ZufallsPdfs() { }

    private static List<String> pool() {
        List<String> pool = new ArrayList<>();
        for (String q : PdfKorpusSaetze.KORPORA) {
            for (String s : PdfKorpusSaetze.brauchbar(q, new int[1])) {
                if (s.length() <= 300 && s.equals(s.strip()) && !s.contains("  ") && istEinfach(s)) {
                    pool.add(s);
                }
            }
        }
        return pool;
    }

    /** Nur Zeichen, die der Leser unveraendert zurueckgibt (keine Ligaturen, Sonderleerzeichen, Trennstriche). */
    private static boolean istEinfach(String s) {
        return s.codePoints().allMatch(c -> c >= 0x20 && c != 0x7F && c != 0xA0 && c != 0xAD
                && !(c >= 0x2000 && c <= 0x200F) && !(c >= 0x2028 && c <= 0x202F) && !(c >= 0x2060 && c <= 0x206F)
                && !(c >= 0xD800 && c <= 0xF8FF) && !(c >= 0xFB00 && c <= 0xFFFF));
    }

    /** Alle hundert Dateien in fester Reihenfolge. */
    static List<ZufallsPdf> alle() {
        List<String> pool = pool();
        Random r = new Random(STARTZAHL);
        List<ZufallsPdf> l = new ArrayList<>();
        for (int nr = 1; nr <= ANZAHL; nr++) {
            PdfBaukasten k = PdfBaukasten.neu().flate(r.nextBoolean()).xrefStrom(r.nextInt(3) == 0);
            int seiten = 1 + r.nextInt(5);
            List<List<String>> alleZeilen = new ArrayList<>();
            for (int s = 0; s < seiten; s++) {
                Seite seite = k.seite().groesse(4000, 842);
                int zeilen = 3 + r.nextInt(23);
                int groesse = GROESSEN[r.nextInt(GROESSEN.length)];
                double y = 800;
                List<String> seitenZeilen = new ArrayList<>();
                for (int z = 0; z < zeilen; z++) {
                    String satz = pool.get(r.nextInt(pool.size()));
                    if (r.nextInt(4) == 0) {
                        seite.zeile(50, y, groesse, satz, Schrift.TYPE0);
                    } else {
                        seite.zeile(50, y, groesse, satz);
                    }
                    seitenZeilen.add(satz);
                    y -= groesse * 1.8;
                }
                alleZeilen.add(seitenZeilen);
            }
            l.add(new ZufallsPdf(nr, k.bytes(), alleZeilen));
        }
        return l;
    }
}
