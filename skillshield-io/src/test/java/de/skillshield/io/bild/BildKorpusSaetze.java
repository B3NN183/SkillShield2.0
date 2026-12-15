package de.skillshield.io.bild;

import de.skillshield.io.DateiTestHilfe;
import java.util.ArrayList;
import java.util.List;

/**
 * Die Saetze fuer die Fundgleichheit (datei-import-screenshots T-4, AK-20, AK-29, Plan Kap. 10, [L]): das
 * Referenz-Ticket und alle vorhandenen Positiv- und Negativkorpora des Kerns, je Satz als <b>feste Ausgabe der
 * Texterkennung</b> (der Satz selbst) und als Fassung mit eingestreuten Ligaturen, geschuetzten Leerzeichen und weichen
 * Trennstrichen ({@link #stoerFassung}). Hier steht noch keine Bereinigung (die kommt mit dem Produkt, T-9); die
 * Selbstpruefung belegt mit einer eigenen, einfachen Umkehrung ({@link #bereinigeProbe}), dass jede Stoerfassung genau
 * den urspruenglichen Satz ergibt, wenn man die drei Arten von Zeichen so behandelt, wie D-4 es verlangt (Ligatur
 * aufloesen, geschuetztes Leerzeichen zum Leerzeichen, weichen Trennstrich entfernen). Saetze mit Steuerzeichen (die
 * eingebetteten {@code \n} und {@code \t} der Korpora) und leere Saetze sind keine Zeile einer Ausgabe und stehen nicht
 * hier; ihre Zahl steht je Korpus im Ergebnis. Alle Saetze sind erfundene Korpustexte des Kerns. Nach dem Muster von
 * {@code PdfKorpusSaetze}.
 */
final class BildKorpusSaetze {

    /** Die Korpora (relativ zum Testordner des Kerns), das Referenz-Ticket zuletzt. */
    static final List<String> KORPORA = List.of("begriffe/begriffe-negativkorpus.txt",
            "geheimnis/negativkorpus.txt", "geheimnis/verbindung-stichprobe.txt", "geheimnis/wortliste.txt",
            "name/holdout.txt", "name/negativkorpus.txt", "name/ticketkorpus.txt", "name/wortliste.txt",
            "oracle/negativkorpus.txt", "profil/negativkorpus.txt", "server/negativkorpus.txt",
            "telefon/negativkorpus.txt", "geheimnis/referenz-ticket.txt");

    private static final String LIGATUR_FF = Character.toString(0xFB00);
    private static final String LIGATUR_FI = Character.toString(0xFB01);
    private static final String LIGATUR_FL = Character.toString(0xFB02);
    /** Das geschuetzte Leerzeichen U+00A0. */
    static final char GESCHUETZTES_LEERZEICHEN = (char) 0xA0;
    /** Der weiche Trennstrich U+00AD. */
    static final char WEICHER_TRENNSTRICH = (char) 0xAD;

    /**
     * Ein Korpus.
     *
     * @param quelle Quelle der Saetze
     * @param ausgeschlossen Zahl der Saetze, die keine Zeile einer Ausgabe sind (Steuerzeichen oder leer)
     * @param saetze die Saetze (Reihenfolge der Quelle), zugleich die feste Ausgabe der Erkennung
     * @param stoer die Stoerfassungen, je Satz eine
     */
    record Korpus(String quelle, int ausgeschlossen, List<String> saetze, List<String> stoer) { }

    private BildKorpusSaetze() { }

    private static boolean steuerzeichen(String s) {
        return s.codePoints().anyMatch(c -> c < 0x20 || c == 0x7F);
    }

    /** Alle brauchbaren Saetze einer Quelle; die ausgeschlossenen zaehlt {@code ausgeschlossen[0]}. */
    static List<String> brauchbar(String korpus, int[] ausgeschlossen) {
        List<String> alle = new ArrayList<>();
        if (korpus.endsWith("referenz-ticket.txt")) {
            for (String z : DateiTestHilfe.kernText(korpus).split("\n")) {
                if (!z.isEmpty()) {
                    alle.add(z);
                }
            }
        } else {
            alle.addAll(DateiTestHilfe.saetze(korpus));
        }
        List<String> ok = new ArrayList<>();
        for (String s : alle) {
            if (steuerzeichen(s) || s.isBlank()) {
                ausgeschlossen[0]++;
            } else {
                ok.add(s);
            }
        }
        return ok;
    }

    /** Alle Korpora mit ihren Stoerfassungen. */
    static List<Korpus> alle() {
        List<Korpus> l = new ArrayList<>();
        for (String q : KORPORA) {
            int[] aus = new int[1];
            List<String> saetze = brauchbar(q, aus);
            List<String> stoer = new ArrayList<>();
            for (int i = 0; i < saetze.size(); i++) {
                stoer.add(stoerFassung(saetze.get(i), i));
            }
            l.add(new Korpus(q, aus[0], saetze, stoer));
        }
        return l;
    }

    /**
     * Streut in den Satz je nach Nummer ein: die erste Folge {@code fi}, {@code fl} oder {@code ff} wird zur Ligatur
     * (U+FB01, U+FB02, U+FB00), jedes dritte Leerzeichen zum geschuetzten Leerzeichen (U+00A0), in jedem zweiten Wort
     * nach dem vierten Zeichen ein weicher Trennstrich (U+00AD).
     */
    static String stoerFassung(String satz, int nr) {
        String s = satz;
        String[][] ligaturen = {{"fi", LIGATUR_FI}, {"fl", LIGATUR_FL}, {"ff", LIGATUR_FF}};
        for (String[] lig : ligaturen) {
            int i = s.indexOf(lig[0]);
            if (i >= 0 && (nr + lig[0].length()) % 2 == 0) {
                s = s.substring(0, i) + lig[1] + s.substring(i + 2);
            }
        }
        StringBuilder b = new StringBuilder();
        int wortLaenge = 0;
        int wort = 0;
        int leer = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == ' ') {
                b.append((nr + leer++) % 3 == 0 ? GESCHUETZTES_LEERZEICHEN : ' ');
                wortLaenge = 0;
                wort++;
                continue;
            }
            b.append(c);
            wortLaenge++;
            if (wortLaenge == 4 && (nr + wort) % 2 == 0 && !Character.isHighSurrogate(c)) {
                b.append(WEICHER_TRENNSTRICH);
            }
        }
        return b.toString();
    }

    /** Die einfache Umkehrung der Stoerfassung fuer die Selbstpruefung (nicht das Produkt). */
    static String bereinigeProbe(String text) {
        return text.replace(LIGATUR_FI, "fi").replace(LIGATUR_FL, "fl").replace(LIGATUR_FF, "ff")
                .replace(GESCHUETZTES_LEERZEICHEN, ' ').replace(Character.toString(WEICHER_TRENNSTRICH), "");
    }
}
