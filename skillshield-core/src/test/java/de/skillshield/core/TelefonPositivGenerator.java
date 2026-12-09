package de.skillshield.core;

import de.skillshield.core.TelefonPositivKorpus.Bau;
import de.skillshield.core.TelefonPositivKorpus.Erwartung;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Positiv-Generator (Plan telefonnummern-erkennung, Kapitel 7.3, T-2; Anforderung AK-26): drei Laeufe zu je 100 000
 * Texten mit genau einem erwarteten Fund ueber die ganze Nummer.
 * <ol>
 * <li>{@link #kontext()}: Kontextwort der Liste D-4 (alle 29 Eintraege, Schreibweise klein, gross am Anfang oder ganz
 * gross, zwoelf Luecken mit Leerzeichen, Tabulator, {@code :} oder {@code =}) vor einer Nummer mit 6 bis 17 Ziffern in
 * fuenf Arten: national mit fuehrender {@code 0}, Vorwahl in Klammern, {@code +49}, {@code 0049} (mit und ohne
 * {@code (0)}) und eine Einzelziffer hinter {@code -} oder {@code /}. Erwartung: {@code telefon-kontext}, 0,90.</li>
 * <li>{@link #landesvorwahl()}: {@code +49} oder {@code 0049} ohne Kontextwort mit 5 bis 13 Ziffern danach (mit und
 * ohne {@code (0)}) in 15 Rahmensaetzen. Erwartung: {@code telefon-landesvorwahl}, 0,90.</li>
 * <li>{@link #durchwahl()}: Wort der Liste D-5 vor einer Nummer mit 3 bis 17 Ziffern, in 30 Prozent der Faelle mit
 * einem einzelnen {@code -} direkt vor der ersten Ziffer (gehoert nicht zum Fund). Erwartung:
 * {@code telefon-durchwahl}, 0,85.</li>
 * </ol>
 * <b>Nummern.</b> Ab sechs Ziffern beginnt jede Nummer mit einem erlaubten Bereich (Plan 6.2: {@code 0123},
 * {@code 030 23125}, {@code 0391 123}; nach einer Landesvorwahl {@code 123}, {@code 30 23125}, {@code 391 123}),
 * der Rest sind Zufallsziffern. Kuerzere Durchwahlen (3 bis 5 Ziffern) sind Zufallsziffern. Die Ziffern werden in
 * Gruppen von 2 bis 6 Ziffern geteilt (nie eine einzelne Ziffer, ausser als letzte Gruppe hinter {@code -} oder
 * {@code /}); Trenner sind Leerzeichen, {@code -}, {@code /} und Folgen daraus mit bis zu drei Zeichen. Der Generator
 * bildet nie zufaellig eine Datumsform (P-4): Ist die Nummer eine, wird ihr erster {@code -} oder {@code /} durch ein
 * Leerzeichen ersetzt ({@link #entdatiere(String)}). Kein Rahmensatz enthaelt ein Kontextwort ausser dem gewollten,
 * und hinter der Nummer steht nie ein Leerzeichen mit Ziffer.
 *
 * <p>Jeder Lauf ist deterministisch (fester Seed); ein kurzer Lauf ist Praefix des laengeren. Eingefroren ab
 * Abnahme T-2 samt Seeds, Listen und Reihenfolge der Zufallsaufrufe (die Siegel in {@code TelefonGeneratorTest}
 * sichern das).
 */
final class TelefonPositivGenerator {

    static final long SEED_KONTEXT = 20261211L;
    static final long SEED_LANDESVORWAHL = 20261212L;
    static final long SEED_DURCHWAHL = 20261213L;

    /** Zahl der Texte je Lauf (AK-26). */
    static final int ANZAHL = 100_000;

    /** Zahl der ersten Texte, ueber die das kurze Siegel gebildet wird. */
    static final int SIEGEL_ANZAHL = 1000;

    /** Arten des Kontext-Laufs. */
    static final int K_NATIONAL = 0;
    static final int K_KLAMMER = 1;
    static final int K_PLUS49 = 2;
    static final int K_NULL49 = 3;
    static final int K_EINZELZIFFER = 4;

    /** Arten des Landesvorwahl-Laufs. */
    static final int L_PLUS49 = 0;
    static final int L_NULL49 = 1;
    static final int L_PLUS49_NULL_KLAMMER = 2;
    static final int L_NULL49_NULL_KLAMMER = 3;

    /** Arten des Durchwahl-Laufs. */
    static final int D_KURZ = 0;
    static final int D_LANG = 1;
    static final int D_KURZ_MINUS = 2;
    static final int D_LANG_MINUS = 3;

    /** Ein erzeugter Text mit der Erwartung und der Art. */
    record Text(String text, List<Erwartung> funde, int art) {

        /** Nur Art, Zahl der Funde und Laenge, nie der Text (Plan Kapitel 6). */
        @Override
        public String toString() {
            return "Text[art=" + art + ", funde=" + funde.size() + ", laenge=" + text.length() + "]";
        }
    }

    /** Ein Lauf mit der Zahl der Texte je Art. */
    record Lauf(List<Text> texte, int[] jeArt) {

        /** Nur Zahlen, nie ein Text. */
        @Override
        public String toString() {
            return "Lauf[texte=" + texte.size() + "]";
        }
    }

    private static final String UE = String.valueOf((char) 0xFC);
    private static final String AE = String.valueOf((char) 0xE4);

    /** Anfaenge nationaler Nummern (mit fuehrender 0): {@code 0123}, {@code 030 23125}, {@code 0391 123}. */
    private static final List<String> PRAEFIXE = List.of("0123", "03023125", "0391123");

    /** Anfaenge hinter einer Landesvorwahl (ohne fuehrende 0). */
    private static final List<String> REST_PRAEFIXE = List.of("123", "3023125", "391123");

    // Ein Schraegstrich hinter einem Leerzeichen (" /", " / ") bildet mit einem weiteren "/" in der Nummer einen
    // Unix-Pfad des Bestands (pfad-unix, Startgrenze Leerzeichen); solche Trenner fehlen hier, damit die Erwartung
    // (ein Fund ueber die ganze Nummer) nicht von der Lueckenregel zugeschnitten wird. Die Pfad-Wechselwirkung ist
    // Sache der Tests von T-3/T-4 (Plan 7.1, G-5); im Positivkorpus stehen diese Formen einzeln.
    private static final List<String> TRENNER = List.of(" ", " ", " ", "-", "/", " - ", "- ", " -", "-", "/ ", " - ",
            " ");

    private static final List<String> TRENNER_MIT_STRICH = List.of("-", "/", " - ", "- ", " -", "/ ", " - ", "-");

    private static final List<String> LUECKEN = List.of(" ", " ", ": ", ": ", ":", " = ", "=", "\t", " \t", "  ",
            " : ", ":  ");

    static final List<String> RAHMEN_KONTEXT = List.of("{K}", "Hinweis: {K}", "Im Ticket steht {K}.",
            "Siehe {K} im Wiki.", "Bitte {K} pr" + UE + "fen.", "({K})", "\"{K}\"", "Zeile 1: {K}",
            "{K}, danach Neustart.", "Kommentar: {K} wurde ge" + AE + "ndert.", "Notiz {K};", "Danke f" + UE
                    + "r {K}!", "Ist das {K}?", "{K}.", "[{K}]");

    private static final List<String> RAHMEN_NUMMER = List.of("{N}", "Bitte unter {N} zur" + UE + "ckrufen.",
            "Zentrale: {N}", "({N})", "\"{N}\"", "Anna Beispielfrau, {N}", "{N}, danach Neustart", "Hinweis: {N}.",
            "Kontakt:{N}", "Notiz {N};", "{N} und danach Neustart.", "Danke f" + UE + "r {N}!", "Ist das {N}?",
            "[{N}]", "{N}.");

    private TelefonPositivGenerator() {
    }

    // ------------------------------------------------------------------ Bausteine fuer Nummern (auch Negativ)

    /** {@code n} Zufallsziffern. */
    static String zufallsZiffern(Random r, int n) {
        StringBuilder sb = new StringBuilder(n);
        for (int i = 0; i < n; i++) {
            sb.append((char) ('0' + r.nextInt(10)));
        }
        return sb.toString();
    }

    /** Ein erlaubter Anfang (hoechstens {@code laenge} Ziffern) und Zufallsziffern bis zur Laenge {@code laenge}. */
    static String ziffernMit(Random r, List<String> praefixe, int laenge) {
        List<String> passend = new ArrayList<>();
        for (String p : praefixe) {
            if (p.length() <= laenge) {
                passend.add(p);
            }
        }
        String p = passend.get(r.nextInt(passend.size()));
        return p + zufallsZiffern(r, laenge - p.length());
    }

    /** Ersetzt jede Folge {@code 0049} durch {@code 0048}, damit keine Gruppe als Landesvorwahl gelesen wird. */
    static String entschaerfe(String ziffern) {
        String s = ziffern;
        while (s.contains("0049")) {
            s = s.replace("0049", "0048");
        }
        return s;
    }

    private static List<Integer> gruppenGroessen(Random r, int d) {
        List<Integer> groessen = new ArrayList<>();
        if (d <= 3 || r.nextInt(8) == 0) {
            groessen.add(d);
            return groessen;
        }
        int rest = d;
        while (rest > 0) {
            int s;
            if (rest <= 6) {
                s = rest >= 4 && r.nextBoolean() ? 2 + r.nextInt(rest - 3) : rest;
            } else {
                s = 2 + r.nextInt(5);
                if (rest - s == 1) {
                    s++;
                }
            }
            groessen.add(s);
            rest -= s;
        }
        return groessen;
    }

    /**
     * Teilt die Ziffern in Gruppen mit Trennern; mit {@code einzel} steht die letzte Ziffer als Einzelziffer hinter
     * {@code -} oder {@code /} (mindestens sechs Ziffern).
     */
    static String gruppiere(Random r, String ziffern, boolean einzel) {
        int n = ziffern.length();
        boolean mitEinzel = einzel && n >= 6;
        String kopf = mitEinzel ? ziffern.substring(0, n - 1) : ziffern;
        List<Integer> groessen = gruppenGroessen(r, kopf.length());
        StringBuilder sb = new StringBuilder();
        int pos = 0;
        for (int i = 0; i < groessen.size(); i++) {
            if (i > 0) {
                sb.append(TRENNER.get(r.nextInt(TRENNER.size())));
            }
            sb.append(kopf, pos, pos + groessen.get(i));
            pos += groessen.get(i);
        }
        if (mitEinzel) {
            sb.append(TRENNER_MIT_STRICH.get(r.nextInt(TRENNER_MIT_STRICH.size()))).append(ziffern.charAt(n - 1));
        }
        return entdatiere(sb.toString());
    }

    /**
     * Ersetzt den ersten {@code -} oder {@code /} durch ein Leerzeichen, solange die Nummer in den ersten drei Gruppen
     * eine plausible Datumsform hat (P-4). Gibt sonst die Nummer unveraendert zurueck.
     */
    static String entdatiere(String nummer) {
        String s = nummer;
        for (int i = 0; i < 3 && TelefonPruefstand.beginntNummer(s, 0) && TelefonPruefstand.lese(s, 0).datum(); i++) {
            int a = s.indexOf('-');
            int b = s.indexOf('/');
            int p = a < 0 ? b : (b < 0 ? a : Math.min(a, b));
            s = s.substring(0, p) + " " + s.substring(p + 1);
        }
        return s;
    }

    /** Eine nationale Nummer mit fuehrender 0 und {@code d} Ziffern (6 bis 17), in Gruppen. */
    static String nationalNummer(Random r, int d, boolean einzel) {
        return gruppiere(r, entschaerfe(ziffernMit(r, PRAEFIXE, d)), einzel);
    }

    private static String klammerNummer(Random r, int d) {
        String ziffern = entschaerfe(ziffernMit(r, PRAEFIXE, d));
        int vorwahl = ziffern.startsWith("030") ? 3 : 4;
        String sep = List.of("", " ", "-", " ").get(r.nextInt(4));
        return entdatiere("(" + ziffern.substring(0, vorwahl) + ")" + sep
                + gruppiere(r, ziffern.substring(vorwahl), false));
    }

    /**
     * Eine Nummer mit Landesvorwahl {@code kopf} ({@code +49} oder {@code 0049}) und {@code rest} Ziffern danach.
     * Mit {@code nullInKlammern} steht {@code (0)} hinter der Landesvorwahl.
     */
    static String landesNummer(Random r, String kopf, int rest, boolean nullInKlammern) {
        String ziffern = entschaerfe(ziffernMit(r, REST_PRAEFIXE, rest));
        boolean plus = kopf.startsWith("+");
        if (nullInKlammern) {
            String s0 = r.nextBoolean() ? "" : " ";
            String s1 = List.of("", " ", "  ").get(r.nextInt(3));
            return entdatiere(kopf + s0 + "(0)" + s1 + gruppiere(r, ziffern, false));
        }
        // Geaendert durch die Hauptsitzung zu telefonnummern-erkennung T-3 (Aenderung von D-6): hinter 0049 steht
        // immer ein Trenner; der Eintrag "" der Liste fuer 0049 ist durch " " ersetzt (gleiche Zahl der Eintraege,
        // damit sich die Zufallsfolge nicht verschiebt). +49 bleibt unveraendert, auch ohne Trenner.
        List<String> seps = plus ? List.of(" ", "-", "", " ", " - ") : List.of(" ", " ", " - ", " ");
        String sep = seps.get(r.nextInt(seps.size()));
        return entdatiere(kopf + sep + gruppiere(r, ziffern, r.nextInt(10) == 0));
    }

    // ------------------------------------------------------------------ Kontextwoerter und Rahmen

    private static String stil(String wort, int stil) {
        switch (stil) {
            case 1:
                return wort.substring(0, 1).toUpperCase(Locale.ROOT) + wort.substring(1);
            case 2:
                return wort.toUpperCase(Locale.ROOT);
            default:
                return wort;
        }
    }

    static String kontextwort(Random r, List<String> liste) {
        return stil(liste.get(r.nextInt(liste.size())), r.nextInt(3));
    }

    static String luecke(Random r) {
        return LUECKEN.get(r.nextInt(LUECKEN.size()));
    }

    private static Text bauen(String rahmen, String marke, String vorNummer, TelefonPositivKorpus.Treffer treffer,
            int art) {
        int p = rahmen.indexOf(marke);
        Bau bau = new Bau().text(rahmen.substring(0, p)).text(vorNummer).fund(treffer)
                .text(rahmen.substring(p + marke.length()));
        return new Text(bau.text(), bau.funde(), art);
    }

    // ------------------------------------------------------------------ Laeufe

    /** Der Kontext-Lauf mit {@link #ANZAHL} Texten. */
    static Lauf kontext() {
        return kontext(SEED_KONTEXT, ANZAHL);
    }

    /** Der Kontext-Lauf mit {@code anzahl} Texten; ein kurzer Lauf ist Praefix des laengeren. */
    static Lauf kontext(long seed, int anzahl) {
        Random r = new Random(seed);
        List<Text> texte = new ArrayList<>(anzahl);
        int[] jeArt = new int[5];
        for (int i = 0; i < anzahl; i++) {
            int art = r.nextInt(5);
            String wort = kontextwort(r, TelefonPruefstand.KONTEXT_D4);
            String luecke = luecke(r);
            String nummer;
            switch (art) {
                case K_NATIONAL:
                    nummer = nationalNummer(r, 6 + r.nextInt(12), false);
                    break;
                case K_KLAMMER:
                    nummer = klammerNummer(r, 7 + r.nextInt(11));
                    break;
                case K_PLUS49:
                    nummer = landesNummer(r, "+49", 4 + r.nextInt(12), r.nextInt(4) == 0);
                    break;
                case K_NULL49:
                    nummer = landesNummer(r, "0049", 4 + r.nextInt(10), r.nextInt(4) == 0);
                    break;
                default:
                    nummer = nationalNummer(r, 6 + r.nextInt(12), true);
                    break;
            }
            String rahmen = RAHMEN_KONTEXT.get(r.nextInt(RAHMEN_KONTEXT.size()));
            texte.add(bauen(rahmen, "{K}", wort + luecke, TelefonPositivKorpus.k(nummer), art));
            jeArt[art]++;
        }
        return new Lauf(texte, jeArt);
    }

    /** Der Landesvorwahl-Lauf mit {@link #ANZAHL} Texten. */
    static Lauf landesvorwahl() {
        return landesvorwahl(SEED_LANDESVORWAHL, ANZAHL);
    }

    /** Der Landesvorwahl-Lauf mit {@code anzahl} Texten; ein kurzer Lauf ist Praefix des laengeren. */
    static Lauf landesvorwahl(long seed, int anzahl) {
        Random r = new Random(seed);
        List<Text> texte = new ArrayList<>(anzahl);
        int[] jeArt = new int[4];
        for (int i = 0; i < anzahl; i++) {
            int art = r.nextInt(4);
            String kopf = art == L_PLUS49 || art == L_PLUS49_NULL_KLAMMER ? "+49" : "0049";
            boolean klammer = art == L_PLUS49_NULL_KLAMMER || art == L_NULL49_NULL_KLAMMER;
            String nummer = landesNummer(r, kopf, 5 + r.nextInt(9), klammer);
            String rahmen = RAHMEN_NUMMER.get(r.nextInt(RAHMEN_NUMMER.size()));
            texte.add(bauen(rahmen, "{N}", "", TelefonPositivKorpus.l(nummer), art));
            jeArt[art]++;
        }
        return new Lauf(texte, jeArt);
    }

    /** Der Durchwahl-Lauf mit {@link #ANZAHL} Texten. */
    static Lauf durchwahl() {
        return durchwahl(SEED_DURCHWAHL, ANZAHL);
    }

    /** Der Durchwahl-Lauf mit {@code anzahl} Texten; ein kurzer Lauf ist Praefix des laengeren. */
    static Lauf durchwahl(long seed, int anzahl) {
        Random r = new Random(seed);
        List<Text> texte = new ArrayList<>(anzahl);
        int[] jeArt = new int[4];
        for (int i = 0; i < anzahl; i++) {
            boolean kurz = r.nextInt(10) < 4;
            boolean minus = r.nextInt(10) < 3;
            int art = (kurz ? D_KURZ : D_LANG) + (minus ? 2 : 0);
            String wort = kontextwort(r, TelefonPruefstand.KONTEXT_D5);
            String luecke = luecke(r);
            String nummer;
            if (kurz) {
                nummer = gruppiere(r, zufallsZiffern(r, 3 + r.nextInt(3)), false);
            } else {
                nummer = nationalNummer(r, 6 + r.nextInt(12), r.nextInt(10) == 0);
            }
            String rahmen = RAHMEN_KONTEXT.get(r.nextInt(RAHMEN_KONTEXT.size()));
            texte.add(bauen(rahmen, "{K}", wort + luecke + (minus ? "-" : ""), TelefonPositivKorpus.d(nummer),
                    art));
            jeArt[art]++;
        }
        return new Lauf(texte, jeArt);
    }
}
