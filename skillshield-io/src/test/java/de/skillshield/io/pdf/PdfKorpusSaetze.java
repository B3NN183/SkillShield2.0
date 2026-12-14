package de.skillshield.io.pdf;

import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.pdf.PdfBaukasten.Seite;
import java.util.ArrayList;
import java.util.List;

/**
 * Die Korpus-PDFs fuer AK-14 und AK-59 (datei-import-pdf T-2): das Referenz-Ticket und alle vorhandenen Positiv- und
 * Negativkorpora des Kerns, je Satz eine eigene Zeile einer Pruef-PDF auf einer breiten Seite mit kleiner Schrift
 * (kein Umbruch), je Korpus eine PDF mit hoechstens 1000 Zeilen je Seite (also weit unter 200 Seiten). Dazu je Satz
 * eine Fassung mit eingestreuten Ligaturen, geschuetzten Leerzeichen und weichen Trennstrichen
 * ({@link #stoerFassung}): ihr bereinigter Text (D-4) ist der urspruengliche Satz. Saetze mit Steuerzeichen (die
 * eingebetteten {@code \n} und {@code \t} der Korpora) und leere Saetze stehen nicht in den PDFs (je Satz eine Zeile
 * ist dort nicht moeglich); ihre Zahl steht je Korpus im Ergebnis. Alle Saetze sind erfundene Korpustexte des Kerns.
 */
final class PdfKorpusSaetze {

    /** Die Korpora (relativ zum Testordner des Kerns), das Referenz-Ticket zuletzt. */
    static final List<String> KORPORA = List.of("begriffe/begriffe-negativkorpus.txt",
            "geheimnis/negativkorpus.txt", "geheimnis/verbindung-stichprobe.txt", "geheimnis/wortliste.txt",
            "name/holdout.txt", "name/negativkorpus.txt", "name/ticketkorpus.txt", "name/wortliste.txt",
            "oracle/negativkorpus.txt", "profil/negativkorpus.txt", "server/negativkorpus.txt",
            "telefon/negativkorpus.txt", "geheimnis/referenz-ticket.txt");

    /** Zeilen je Seite. */
    static final int ZEILEN_JE_SEITE = 1000;

    /** Die Ligaturen U+FB00, U+FB01 und U+FB02 als benannte Konstanten (nicht als Literal im Quelltext). */
    private static final String LIGATUR_FF = Character.toString(0xFB00);
    private static final String LIGATUR_FI = Character.toString(0xFB01);
    private static final String LIGATUR_FL = Character.toString(0xFB02);
    /** Das geschuetzte Leerzeichen U+00A0. */
    static final char GESCHUETZTES_LEERZEICHEN = (char) 0xA0;
    /** Der weiche Trennstrich U+00AD. */
    static final char WEICHER_TRENNSTRICH = (char) 0xAD;

    /**
     * Eine Korpus-PDF.
     *
     * @param korpus Quelle der Saetze
     * @param ausgeschlossen Zahl der Saetze, die nicht als Zeile gehen (Steuerzeichen oder leer)
     * @param saetze die Saetze, je einer als Zeile (Reihenfolge der Quelle)
     * @param bytes die Datei
     * @param seiten Zahl der Seiten
     */
    record KorpusPdf(String korpus, int ausgeschlossen, List<String> saetze, byte[] bytes, int seiten) { }

    private PdfKorpusSaetze() { }

    private static boolean steuerzeichen(String s) {
        return s.codePoints().anyMatch(c -> c < 0x20 || c == 0x7F);
    }

    /** Alle Saetze einer Quelle samt Zahl der ausgeschlossenen (ohne Steuerzeichen, nicht leer). */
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

    /** Eine PDF mit je einer Zeile je Satz; breite Seite, Schrift 6, Flate. */
    static byte[] pdf(List<String> zeilen) {
        PdfBaukasten k = PdfBaukasten.neu().flate(true);
        for (int von = 0; von < zeilen.size(); von += ZEILEN_JE_SEITE) {
            Seite s = k.seite().groesse(4000, ZEILEN_JE_SEITE * 9 + 100);
            double y = ZEILEN_JE_SEITE * 9 + 50;
            for (int i = von; i < Math.min(zeilen.size(), von + ZEILEN_JE_SEITE); i++) {
                s.zeile(20, y, 6, zeilen.get(i));
                y -= 9;
            }
        }
        return k.bytes();
    }

    /** Die PDFs aller Korpora in der Standardfassung. */
    static List<KorpusPdf> standard() {
        List<KorpusPdf> l = new ArrayList<>();
        for (String q : KORPORA) {
            int[] aus = new int[1];
            List<String> saetze = brauchbar(q, aus);
            l.add(new KorpusPdf(q, aus[0], saetze, pdf(saetze), (saetze.size() + ZEILEN_JE_SEITE - 1)
                    / ZEILEN_JE_SEITE));
        }
        return l;
    }

    /** Die PDFs aller Korpora mit eingestreuten Ligaturen, geschuetzten Leerzeichen und weichen Trennstrichen. */
    static List<KorpusPdf> mitStoerzeichen() {
        List<KorpusPdf> l = new ArrayList<>();
        for (String q : KORPORA) {
            int[] aus = new int[1];
            List<String> saetze = brauchbar(q, aus);
            List<String> stoer = new ArrayList<>();
            for (int i = 0; i < saetze.size(); i++) {
                stoer.add(stoerFassung(saetze.get(i), i));
            }
            l.add(new KorpusPdf(q, aus[0], saetze, pdf(stoer), (saetze.size() + ZEILEN_JE_SEITE - 1)
                    / ZEILEN_JE_SEITE));
        }
        return l;
    }

    /**
     * Streut in den Satz je nach Nummer ein: die erste Folge {@code fi}, {@code fl} oder {@code ff} wird zur Ligatur
     * (U+FB01, U+FB02, U+FB00), jedes dritte Leerzeichen zum geschuetzten Leerzeichen (U+00A0), in jedem zweiten Wort
     * nach dem vierten Zeichen ein weicher Trennstrich (U+00AD). Der bereinigte Text (D-4) ist der Satz.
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
}
