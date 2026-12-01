package de.skillshield.core;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.profil.ProfilLeser;
import de.skillshield.core.recognizer.ProfilScanner;
import de.skillshield.core.recognizer.TextScanner;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Gemeinsame Hilfen des Pruefstands von profil-grundlage (Plan Kapitel 7.2, T-2): Profile als Bytes und Text laden,
 * Korpusleser, Siegel und die Scanfunktion. Ab Abnahme von T-2 ist die Klasse eingefroren (Plan, Kapitel 6.3).
 *
 * <p>Scanfunktion: Die Pruefstandtests laufen gegen eine {@link Function} von Text auf Fundliste. Die Fabrik
 * {@link #ECHT} liefert zu den Bytes einer Profildatei die Scanfunktion des echten Erkenners; sie ist in T-2 noch
 * leer (es gibt weder Leser noch Erkenner) und wird ab T-4 mit {@code ProfilScanner} belegt. Bis dahin laufen die
 * Pruefstandtests gegen den Referenz-Auswerter {@link Referenz}: eine unabhaengige, langsame und einfache
 * Auswertung der Profilregeln D-3 bis D-6 (nur fuer gueltige Dateien), die nur im Testbaum steht. Sie belegt, dass
 * Korpus, Generator und erwartete Funde zu den Regeln des Plans passen, bevor es Produktcode gibt. Meldungen des
 * Pruefstands nennen nie ein Profilwort, nur Fall-IDs, Kategorien, Indizes und Positionen.
 */
final class ProfilPruefstand {

    /** Fabrik: Bytes einer Profildatei auf die Scanfunktion. */
    interface ScanFabrik extends Function<byte[], Function<String, List<Finding>>> {
    }

    /** Der echte Erkenner; in T-2 nicht vorhanden ({@code null}), ab T-4 mit ProfilScanner belegt. */
    static final ScanFabrik ECHT = bytes -> new ProfilScanner(TextScanner.standard(),
            ProfilLeser.lesen(bytes, "ab".repeat(32)).erkenner())::scan;

    /** Der Referenz-Auswerter als Fabrik. */
    static final ScanFabrik REFERENZ = bytes -> Referenz.lesen(
            SynthetischeGeheimnisse.dekodiere(bytes, "profil"))::funde;

    static final String QUELLE_PRAEFIX = "profil-";
    static final double SICHER = 0.95;
    static final double WAHRSCHEINLICH = 0.80;
    static final double FRAGLICH = 0.50;

    private static final String PFAD = "/de/skillshield/core/profil/";
    private static final Pattern KATEGORIE_ZEILE = Pattern.compile("# Kategorie: ([A-Z0-9_]+)");

    private ProfilPruefstand() {
    }

    // ------------------------------------------------------------------ Ressourcen

    /** Die Bytes einer Ressource unter {@code de/skillshield/core/profil/}. */
    static byte[] bytes(String name) {
        try (InputStream in = ProfilPruefstand.class.getResourceAsStream(PFAD + name)) {
            if (in == null) {
                throw new IllegalStateException("Ressource fehlt: " + name);
            }
            return in.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException("Ressource nicht lesbar: " + name);
        }
    }

    /** Der Text einer Ressource: strikt UTF-8, ohne BOM, Zeilenenden als LF. */
    static String text(String name) {
        return SynthetischeGeheimnisse.dekodiere(bytes(name), name);
    }

    /** Die Bytes von Profil B (LF-normalisiert). */
    static byte[] profilB() {
        return text("profil-b.txt").getBytes(StandardCharsets.UTF_8);
    }

    // ------------------------------------------------------------------ Negativkorpus

    /** Die Saetze des Negativkorpus je Kategorie in Dateireihenfolge. */
    static Map<String, List<String>> negativkorpus() {
        Map<String, List<String>> kategorien = new LinkedHashMap<>();
        String aktuell = null;
        for (String zeile : text("negativkorpus.txt").split("\n", -1)) {
            if (zeile.isEmpty()) {
                continue;
            }
            if (zeile.charAt(0) == '#') {
                Matcher m = KATEGORIE_ZEILE.matcher(zeile);
                if (m.matches()) {
                    aktuell = m.group(1);
                    kategorien.put(aktuell, new ArrayList<>());
                }
                continue;
            }
            if (aktuell == null) {
                throw new IllegalStateException("Satz vor der ersten Kategoriezeile");
            }
            kategorien.get(aktuell).add(zeile.replace("\\n", "\n").replace("\\t", "\t"));
        }
        return kategorien;
    }

    /** Alle Saetze des Negativkorpus in Dateireihenfolge. */
    static List<String> negativSaetze() {
        List<String> alle = new ArrayList<>();
        negativkorpus().values().forEach(alle::addAll);
        return alle;
    }

    // ------------------------------------------------------------------ Funde und Siegel

    /** Zahl der Funde mit einer Quelle {@code profil-...}. */
    static int profilFunde(List<Finding> funde) {
        int n = 0;
        for (Finding f : funde) {
            if (f.source().startsWith(QUELLE_PRAEFIX)) {
                n++;
            }
        }
        return n;
    }

    /** Setzt Gruppen zu einem Hexwert zusammen (Quelltext ohne Ziffernfolgen ab neun Stellen). */
    static String hex(String... gruppen) {
        return String.join("", gruppen);
    }

    /** SHA-256 ueber die UTF-8-Bytes, 64 Hexzeichen. */
    static String sha256(String text) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 fehlt");
        }
    }

    /** SHA-256 ueber die Texte, getrennt durch das Zeichen mit dem Wert 1 (kein Text enthaelt es). */
    static String sha256Ueber(List<String> texte) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            for (String t : texte) {
                md.update(t.getBytes(StandardCharsets.UTF_8));
                md.update((byte) 1);
            }
            return HexFormat.of().formatHex(md.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 fehlt");
        }
    }

    // ------------------------------------------------------------------ Referenz-Auswerter

    /**
     * Referenz-Auswerter der Profilregeln (nur gueltige Dateien, nur im Testbaum). Er setzt D-5 und D-6 so direkt
     * wie moeglich um: Woerter als maximale Laeufe von Wortzeichen ohne Bindestriche an den Enden, Arten
     * {@code wort}, {@code praefix}, {@code muster}, Optionen {@code stufe}, {@code kontext}, {@code schreibweise},
     * {@code ausser}; Vorrang je Wort und Abschnitt {@code wort} vor {@code praefix} vor {@code muster}; Konflikte
     * zwischen Abschnitten wie beim ConflictResolver (hoehere Konfidenz, dann Typname, dann Quelle).
     * Muster werden mit einer Tabelle gegen das Wort abgeglichen (kein regulaerer Ausdruck).
     */
    static final class Referenz {

        private static final class Abschnitt {
            String typ;
            String stufe = "wahrscheinlich";
            String schreibweise = "genau";
            final Set<String> kontext = new HashSet<>();
            final Set<String> ausser = new HashSet<>();
            final List<String> woerter = new ArrayList<>();
            final List<String> praefixe = new ArrayList<>();
            final List<String> muster = new ArrayList<>();

            // Aufbereitet in fertig()
            Set<String> wortMenge;
            Map<Integer, Set<String>> praefixNachLaenge;
            Map<Integer, List<int[]>> musterNachErstem;

            boolean egal() {
                return schreibweise.equals("egal");
            }

            String falte(String s) {
                return egal() ? Referenz.falte(s) : s;
            }

            void fertig() {
                wortMenge = new HashSet<>();
                for (String w : woerter) {
                    wortMenge.add(falte(w));
                }
                praefixNachLaenge = new HashMap<>();
                for (String p : praefixe) {
                    praefixNachLaenge.computeIfAbsent(p.codePointCount(0, p.length()), k -> new HashSet<>())
                            .add(falte(p));
                }
                musterNachErstem = new HashMap<>();
                for (String m : muster) {
                    int[] cps = m.codePoints().toArray();
                    musterNachErstem.computeIfAbsent(schluessel(cps[0]), k -> new ArrayList<>())
                            .add(egal() ? faltung(cps) : cps);
                }
            }

            /** Schluessel der Faecher: das (ggf. gefaltete) erste feste Zeichen, sonst -1 (Sonderzeichen). */
            int schluessel(int cp) {
                if (cp == '*' || cp == '?' || cp == '#') {
                    return -1;
                }
                return egal() ? Character.toLowerCase(cp) : cp;
            }
        }

        private final List<Abschnitt> abschnitte;

        private Referenz(List<Abschnitt> abschnitte) {
            this.abschnitte = abschnitte;
        }

        /** Faltung nach D-6 ({@code egal}): je Codepoint {@code Character.toLowerCase}, ohne Locale. */
        static String falte(String s) {
            StringBuilder b = new StringBuilder(s.length());
            s.codePoints().forEach(cp -> b.appendCodePoint(Character.toLowerCase(cp)));
            return b.toString();
        }

        private static int[] faltung(int[] cps) {
            int[] r = new int[cps.length];
            for (int i = 0; i < cps.length; i++) {
                r[i] = cps[i] == '*' || cps[i] == '?' || cps[i] == '#' ? cps[i] : Character.toLowerCase(cps[i]);
            }
            return r;
        }

        /** Liest eine gueltige Profildatei (LF-normalisiert, ohne BOM); Meldungen ohne Zeileninhalt. */
        static Referenz lesen(String datei) {
            List<Abschnitt> liste = new ArrayList<>();
            Abschnitt aktuell = null;
            for (String roh : datei.split("\n", -1)) {
                String zeile = roh.strip();
                if (zeile.isEmpty() || zeile.charAt(0) == '#') {
                    continue;
                }
                if (zeile.charAt(0) == '[') {
                    aktuell = new Abschnitt();
                    aktuell.typ = zeile.substring(1, zeile.length() - 1);
                    liste.add(aktuell);
                    continue;
                }
                int gleich = zeile.indexOf('=');
                if (gleich < 0) {
                    throw new IllegalArgumentException("Zeile ohne Gleichheitszeichen");
                }
                String schluessel = zeile.substring(0, gleich).strip();
                String wert = zeile.substring(gleich + 1).strip();
                if (aktuell == null) {
                    continue;
                }
                Abschnitt a = aktuell;
                switch (schluessel) {
                    case "stufe" -> a.stufe = wert;
                    case "schreibweise" -> a.schreibweise = wert;
                    case "kontext" -> liste(wert).forEach(w -> a.kontext.add(falte(w)));
                    case "ausser" -> liste(wert).forEach(w -> a.ausser.add(falte(w)));
                    case "anzeige" -> { }
                    case "wort" -> a.woerter.add(wert);
                    case "praefix" -> a.praefixe.add(wert);
                    case "muster" -> a.muster.add(wert);
                    default -> throw new IllegalArgumentException("unbekannter Schluessel");
                }
            }
            liste.forEach(Abschnitt::fertig);
            return new Referenz(liste);
        }

        private static List<String> liste(String wert) {
            List<String> r = new ArrayList<>();
            for (String teil : wert.split(",")) {
                r.add(teil.strip());
            }
            return r;
        }

        static double konfidenz(String stufe) {
            return switch (stufe) {
                case "sicher" -> SICHER;
                case "wahrscheinlich" -> WAHRSCHEINLICH;
                case "fraglich" -> FRAGLICH;
                default -> throw new IllegalArgumentException("unbekannte Stufe");
            };
        }

        private static boolean wortzeichen(int cp) {
            if (Character.isLetter(cp) || Character.isDigit(cp) || cp == '_' || cp == '-') {
                return true;
            }
            int t = Character.getType(cp);
            return t == Character.NON_SPACING_MARK || t == Character.COMBINING_SPACING_MARK
                    || t == Character.ENCLOSING_MARK;
        }

        /** Woerter als {start, ende}-Paare (UTF-16), Bindestriche an den Enden abgeschnitten, leere ausgelassen. */
        static List<int[]> woerter(String text) {
            List<int[]> liste = new ArrayList<>();
            int i = 0;
            int n = text.length();
            while (i < n) {
                int cp = text.codePointAt(i);
                if (!wortzeichen(cp)) {
                    i += Character.charCount(cp);
                    continue;
                }
                int von = i;
                while (i < n && wortzeichen(text.codePointAt(i))) {
                    i += Character.charCount(text.codePointAt(i));
                }
                int ws = von;
                int we = i;
                while (ws < we && text.charAt(ws) == '-') {
                    ws++;
                }
                while (we > ws && text.charAt(we - 1) == '-') {
                    we--;
                }
                if (ws < we) {
                    liste.add(new int[] {ws, we});
                }
            }
            return liste;
        }

        private static boolean alleGross(int[] wc) {
            for (int cp : wc) {
                if (!(Character.isUpperCase(cp) || Character.isDigit(cp) || cp == '_' || cp == '-')) {
                    return false;
                }
            }
            return true;
        }

        /** Tabellen-Abgleich eines Musters (nur {@code *} mit mindestens einem Zeichen, {@code ?}, {@code #}). */
        static boolean passt(int[] muster, int[] wort) {
            int m = muster.length;
            int n = wort.length;
            boolean[][] dp = new boolean[m + 1][n + 1];
            dp[0][0] = true;
            for (int i = 1; i <= m; i++) {
                int p = muster[i - 1];
                for (int j = 1; j <= n; j++) {
                    int w = wort[j - 1];
                    if (p == '*') {
                        dp[i][j] = dp[i - 1][j - 1] || dp[i][j - 1];
                    } else if (p == '?') {
                        dp[i][j] = dp[i - 1][j - 1];
                    } else if (p == '#') {
                        dp[i][j] = dp[i - 1][j - 1] && w >= '0' && w <= '9';
                    } else {
                        dp[i][j] = dp[i - 1][j - 1] && p == w;
                    }
                }
            }
            return dp[m][n];
        }

        /** Die Art des Treffers ({@code wort}, {@code praefix}, {@code muster}) oder {@code null}. */
        private String art(Abschnitt a, String wort) {
            String gefaltet = a.falte(wort);
            int[] wc = gefaltet.codePoints().toArray();
            if (a.wortMenge.contains(gefaltet)) {
                return "wort";
            }
            for (Map.Entry<Integer, Set<String>> e : a.praefixNachLaenge.entrySet()) {
                int laenge = e.getKey();
                if (wc.length > laenge && e.getValue().contains(
                        new String(wc, 0, laenge))) {
                    return "praefix";
                }
            }
            for (int schluessel : new int[] {a.schluessel(wc[0]), -1}) {
                List<int[]> kandidaten = a.musterNachErstem.get(schluessel);
                if (kandidaten == null) {
                    continue;
                }
                for (int[] muster : kandidaten) {
                    // Mindestlaenge: jedes Zeichen des Musters, auch jedes *, braucht mindestens ein Wortzeichen
                    if (wc.length >= muster.length && passt(muster, wc)) {
                        return "muster";
                    }
                }
            }
            return null;
        }

        /** Alle Profil-Funde des Textes, ueberlappungsfrei, aufsteigend. */
        List<Finding> funde(String text) {
            List<int[]> woerter = woerter(text);
            List<Finding> ergebnis = new ArrayList<>();
            for (int k = 0; k < woerter.size(); k++) {
                int[] w = woerter.get(k);
                if (w[1] - w[0] > 256) {
                    continue;
                }
                String wort = text.substring(w[0], w[1]);
                int[] wc = wort.codePoints().toArray();
                List<Finding> kandidaten = new ArrayList<>();
                for (Abschnitt a : abschnitte) {
                    if (a.schreibweise.equals("gross") && !alleGross(wc)) {
                        continue;
                    }
                    if (a.ausser.contains(falte(wort))) {
                        continue;
                    }
                    String art = art(a, wort);
                    if (art == null) {
                        continue;
                    }
                    if (!a.kontext.isEmpty() && !kontextErfuellt(a, text, woerter, k)) {
                        continue;
                    }
                    kandidaten.add(new Finding(new FindingType(a.typ), wort, w[0], w[1], konfidenz(a.stufe),
                            QUELLE_PRAEFIX + art));
                }
                kandidaten.sort(Comparator.comparingDouble(Finding::confidence).reversed()
                        .thenComparing(f -> f.type().name()).thenComparing(Finding::source));
                if (!kandidaten.isEmpty()) {
                    ergebnis.add(kandidaten.get(0));
                }
            }
            return ergebnis;
        }

        private static boolean kontextErfuellt(Abschnitt a, String text, List<int[]> woerter, int k) {
            if (k == 0) {
                return false;
            }
            int[] vor = woerter.get(k - 1);
            int[] w = woerter.get(k);
            int luecke = w[0] - vor[1];
            if (luecke < 1 || luecke > 8) {
                return false;
            }
            for (int i = vor[1]; i < w[0]; i++) {
                char c = text.charAt(i);
                if (c != ' ' && c != '\t' && c != ':' && c != '=') {
                    return false;
                }
            }
            return a.kontext.contains(falte(text.substring(vor[0], vor[1])));
        }
    }
}
