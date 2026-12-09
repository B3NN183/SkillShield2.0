package de.skillshield.core.recognizer.telefon;

/**
 * Liest eine Rufnummer nach D-7 ab einer Position (Plan telefonnummern-erkennung, Kapitel 1.4). Die Klasse hat keinen
 * Zustand, liefert nur Zahlen (nie Text) und verwendet keinen regulaeren Ausdruck.
 *
 * <p><b>Aufbau.</b> Beginn ist eine ASCII-Ziffer, ein {@code +} mit ASCII-Ziffer dahinter oder eine Vorwahl in
 * Klammern ({@code (} mit 1 bis 6 Ziffern und {@code )}, P-9). Gruppen sind Laeufe aus ASCII-Ziffern; zwischen zwei
 * Gruppen steht eine Trennerfolge aus Leerzeichen, {@code -} und {@code /} mit 1 bis 3 Zeichen (nach der schliessenden
 * Klammer 0 bis 3). Ist die Folge laenger oder folgt auf sie keine Ziffer, endet die Nummer vor der Folge. Punkt,
 * Komma, Doppelpunkt, Tabulator und Zeilenumbruch sind nie Trenner (G-9, G-15). Hinter einer Landesvorwahl ({@code +}
 * mit Ziffern oder {@code 00} mit Ziffern als erste Gruppe) darf {@code (0)} stehen, mit 0 bis 3 Leerzeichen davor
 * und dahinter; die {@code 0} zaehlt nicht mit.
 *
 * <p><b>Einzelziffer (P-2 mit Aenderung zu T-2).</b> Eine Gruppe aus genau einer Ziffer gehoert nur dazu, wenn die
 * Trennerfolge davor mindestens ein {@code -} oder {@code /} enthaelt ({@code 030 23125-0}); besteht sie nur aus
 * Leerzeichen, endet die Nummer vor ihr. Einzige Ausnahme: die erste Gruppe direkt hinter einer Landesvorwahl
 * (Beginn mit {@code +} oder {@code 00}) zaehlt auch als Einzelziffer mit Leerzeichen davor ({@code +43 1 ...}).
 *
 * <p><b>Ende, Obergrenze, Datum.</b> Die Kette wird immer bis zu ihrem Ende gelesen und dabei gezaehlt. Steht hinter
 * der letzten Ziffer (oder der schliessenden Klammer) ein Wortzeichen (auch {@code _}, auch eine Nicht-ASCII-Ziffer),
 * ist {@code grenzeGut} falsch und die ganze Kette kein Fund. Die Ziffernzahl pruefen die Aufrufer; sie lesen hinter
 * der Kette weiter ({@code weiter}), nie mitten in ihr. Bilden die ersten drei Gruppen die Form {@code TT?MM?JJJJ}
 * oder {@code JJJJ?MM?TT} (2-2-4 beziehungsweise 4-2-2 Ziffern, {@code ?} jeweils genau ein {@code -} oder genau ein
 * {@code /}, Tag 01 bis 31, Monat 01 bis 12), ist {@code datum} wahr (P-4, G-16).
 *
 * <p><b>Aufwand.</b> Ein Durchlauf ueber die Kette; zurueckgelesen wird hoechstens eine Trennerfolge von drei
 * Zeichen (die vierte wird nur angesehen, nicht gezaehlt) und der Beginn von {@code (0)}. Der Speicher ist konstant
 * (je Kette drei Gruppenlaengen).
 */
final class Rufnummer {

    /** Hoechste Zahl Zeichen einer Trennerfolge (D-7 Nr. 2). */
    static final int MAX_TRENNER = 3;

    /** Hoechste Zahl Ziffern einer Vorwahl in Klammern (P-9). */
    static final int MAX_KLAMMER_ZIFFERN = 6;

    /** Hoechste Zahl Leerzeichen vor und hinter {@code (0)}. */
    private static final int MAX_NULL_LEERZEICHEN = 3;

    private Rufnummer() {
    }

    /**
     * Ergebnis des Lesens, nur Zahlen und Wahrheitswerte (kein Text).
     *
     * @param start                    erstes Zeichen der Kette (Ziffer, {@code +} oder oeffnende Klammer)
     * @param ende                     Ende (exklusiv), hinter der letzten Ziffer oder der schliessenden Klammer
     * @param ziffern                  Zahl der ASCII-Ziffern der ganzen Kette ohne die {@code 0} in {@code (0)}
     * @param ziffernNachLandesvorwahl Zahl der Ziffern hinter {@code +49} oder {@code 0049}, sonst {@code -1}
     * @param landesvorwahl49          die Kette beginnt mit {@code +49} oder {@code 0049}
     * @param grenzeGut                hinter {@code ende} steht kein Wortzeichen
     * @param datum                    die ersten drei Gruppen bilden eine plausible Datumsform (P-4)
     * @param weiter                   Position, an der die Hauptschleife weiterliest; stets groesser als
     *                                 {@code start}
     */
    record Kette(int start, int ende, int ziffern, int ziffernNachLandesvorwahl, boolean landesvorwahl49,
                 boolean grenzeGut, boolean datum, int weiter) {
    }

    /**
     * Ob an {@code pos} eine Nummer beginnen kann: ASCII-Ziffer, {@code +} mit ASCII-Ziffer dahinter oder eine
     * Vorwahl in Klammern (1 bis 6 ASCII-Ziffern, dann {@code )}).
     *
     * @param text der Text, nicht {@code null}
     * @param pos  die Position, auch ausserhalb des Textes erlaubt (dann {@code false})
     * @return {@code true}, wenn dort der Beginn einer Nummer steht
     */
    static boolean beginntNummer(String text, int pos) {
        int n = text.length();
        if (pos < 0 || pos >= n) {
            return false;
        }
        char c = text.charAt(pos);
        if (TelefonZeichen.istAsciiZiffer(c)) {
            return true;
        }
        if (c == '+') {
            return pos + 1 < n && TelefonZeichen.istAsciiZiffer(text.charAt(pos + 1));
        }
        if (c == '(') {
            int q = ziffernEnde(text, pos + 1);
            int laenge = q - pos - 1;
            return laenge >= 1 && laenge <= MAX_KLAMMER_ZIFFERN && q < n && text.charAt(q) == ')';
        }
        return false;
    }

    /**
     * Liest die laengste Kette ab {@code start}.
     *
     * @param text  der Text, nicht {@code null}
     * @param start Beginn der Nummer; dort muss {@link #beginntNummer(String, int)} gelten
     * @return die gelesene Kette
     * @throws IllegalArgumentException wenn dort keine Nummer beginnt (Meldung {@code start})
     */
    static Kette lese(String text, int start) {
        if (!beginntNummer(text, start)) {
            throw new IllegalArgumentException("start");
        }
        int n = text.length();
        // Laenge, Wert (nur bei hoechstens vier Ziffern) und "Trenner davor ist genau ein - oder /" der ersten drei
        // Gruppen fuer die Datumspruefung; mehr Zustand braucht die Kette nicht.
        int[] laenge = new int[3];
        int[] wert = new int[3];
        boolean[] einzeln = new boolean[3];
        int gruppen = 1;
        int ziffern;
        int pos;
        boolean landesform;
        char c0 = text.charAt(start);
        if (c0 == '(') {
            int q = ziffernEnde(text, start + 1);
            ziffern = q - start - 1;
            merke(text, start + 1, q, laenge, wert, 0);
            pos = q + 1;
            landesform = false;
        } else {
            int p = c0 == '+' ? start + 1 : start;
            int q = ziffernEnde(text, p);
            ziffern = q - p;
            merke(text, p, q, laenge, wert, 0);
            pos = q;
            landesform = c0 == '+' || text.startsWith("00", p);
        }
        int ende = pos;
        while (true) {
            if (gruppen == 1 && landesform) {
                int naechste = hinterNullInKlammern(text, pos);
                if (naechste > 0) {
                    int q = ziffernEnde(text, naechste);
                    ziffern += q - naechste;
                    merke(text, naechste, q, laenge, wert, gruppen);
                    gruppen++;
                    pos = q;
                    ende = q;
                    continue;
                }
            }
            int e = pos;
            boolean strich = false;
            while (e < n && e - pos <= MAX_TRENNER && TelefonZeichen.istTrenner(text.charAt(e))) {
                strich |= text.charAt(e) == '-' || text.charAt(e) == '/';
                e++;
            }
            if (e - pos > MAX_TRENNER || e >= n || !TelefonZeichen.istAsciiZiffer(text.charAt(e))) {
                break;
            }
            int q = ziffernEnde(text, e);
            boolean hinterLandesvorwahl = gruppen == 1 && landesform;
            if (q - e == 1 && !hinterLandesvorwahl && !strich) {
                break;
            }
            if (gruppen < 3) {
                einzeln[gruppen] = e - pos == 1 && strich;
                merke(text, e, q, laenge, wert, gruppen);
            }
            gruppen++;
            ziffern += q - e;
            pos = q;
            ende = q;
        }
        boolean grenzeGut = ende >= n || !TelefonZeichen.istWortzeichen(text.codePointAt(ende));
        boolean datum = gruppen >= 3 && einzeln[1] && einzeln[2] && istDatum(laenge, wert);
        boolean plus49 = text.startsWith("+49", start);
        boolean null49 = text.startsWith("0049", start);
        int nach = plus49 ? ziffern - 2 : null49 ? ziffern - 4 : -1;
        return new Kette(start, ende, ziffern, nach, plus49 || null49, grenzeGut, datum, ende);
    }

    /** Ende des Laufs aus ASCII-Ziffern ab {@code von} (Index hinter der letzten Ziffer). */
    private static int ziffernEnde(String text, int von) {
        int q = von;
        while (q < text.length() && TelefonZeichen.istAsciiZiffer(text.charAt(q))) {
            q++;
        }
        return q;
    }

    private static void merke(String text, int von, int bis, int[] laenge, int[] wert, int index) {
        if (index >= laenge.length) {
            return;
        }
        laenge[index] = bis - von;
        int w = 0;
        if (bis - von <= 4) {
            for (int i = von; i < bis; i++) {
                w = w * 10 + (text.charAt(i) - '0');
            }
        }
        wert[index] = w;
    }

    /** {@code TT-MM-JJJJ} (2-2-4) oder {@code JJJJ-MM-TT} (4-2-2) mit Tag 1 bis 31 und Monat 1 bis 12. */
    private static boolean istDatum(int[] laenge, int[] wert) {
        if (laenge[0] == 2 && laenge[1] == 2 && laenge[2] == 4) {
            return tagOk(wert[0]) && monatOk(wert[1]);
        }
        if (laenge[0] == 4 && laenge[1] == 2 && laenge[2] == 2) {
            return monatOk(wert[1]) && tagOk(wert[2]);
        }
        return false;
    }

    private static boolean tagOk(int v) {
        return v >= 1 && v <= 31;
    }

    private static boolean monatOk(int v) {
        return v >= 1 && v <= 12;
    }

    /**
     * Position der ersten Ziffer hinter {@code (0)} (mit 0 bis 3 Leerzeichen davor und dahinter), sonst {@code -1}.
     */
    private static int hinterNullInKlammern(String text, int pos) {
        int n = text.length();
        int a = pos;
        int k = 0;
        while (a < n && k < MAX_NULL_LEERZEICHEN && TelefonZeichen.istLeerzeichen(text.charAt(a))) {
            a++;
            k++;
        }
        if (!text.startsWith("(0)", a)) {
            return -1;
        }
        int b = a + 3;
        k = 0;
        while (b < n && k < MAX_NULL_LEERZEICHEN && TelefonZeichen.istLeerzeichen(text.charAt(b))) {
            b++;
            k++;
        }
        return b < n && TelefonZeichen.istAsciiZiffer(text.charAt(b)) ? b : -1;
    }
}
