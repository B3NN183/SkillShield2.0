package de.skillshield.core.profil;

/**
 * Ein uebersetztes Muster der Art {@code muster} (Plan profil-grundlage, Kapitel 1.5; Anforderung D-5): Es besteht aus
 * hoechstens vier Segmenten zwischen hoechstens drei {@code *}. {@code *} steht fuer ein oder mehr Wortzeichen,
 * {@code ?} fuer genau ein Wortzeichen, {@code #} fuer genau eine ASCII-Ziffer; jedes andere Zeichen steht fuer sich.
 * Nur paketintern; {@link ProfilErkenner} baut die Muster und gruppiert sie nach ihrem ersten festen Zeichen.
 *
 * <h2>Abgleich (kein regulaerer Ausdruck, keine Rekursion)</h2>
 * Gearbeitet wird auf den Codepoints des Wortes. Zuerst zwei Vorfilter in O(1): die Laenge des Wortes (mindestens die
 * Zahl der Zeichen des Musters mit je einem Zeichen fuer jedes {@code *}; hoechstens die Laenge des Musters, wenn es
 * kein {@code *} hat) und eine 64-Bit-Maske der festen Zeichen des Musters, die im Wort vorkommen muessen. Dann der
 * Segmentvergleich: das erste Segment ist am Wortanfang, das letzte am Wortende verankert, jedes mittlere Segment steht
 * an der fruehesten passenden Stelle hinter dem vorigen Segment mit mindestens einem Zeichen Abstand. Die gierige
 * Wahl ist hier korrekt, weil {@code *} jede Folge von Wortzeichen erlaubt und ein Segment nur von seinen eigenen
 * Zeichen abhaengt: die fruehste Stelle laesst den meisten Platz fuer die folgenden Segmente. Der Aufwand je Muster
 * ist hoechstens die Wortlaenge mal die Musterlaenge (beide durch Konstanten begrenzt: 256 und 128).
 *
 * <p>Bei {@code schreibweise = egal} steht das Muster gefaltet ({@link ProfilZeichen#falte(int)}) und wird mit dem
 * gefalteten Wort verglichen; {@code *}, {@code ?} und {@code #} bleiben dabei unveraendert.
 */
final class Muster {

    private final int abschnitt;
    private final boolean gefaltet;
    private final int[] zeichen;
    private final int[] segStart;
    private final int[] segLaenge;
    private final int min;
    private final int max;
    private final long maske;
    private final int erstes;

    /**
     * @param abschnitt Index des Abschnitts
     * @param muster    das Muster wie im Profil geschrieben (bereits geprueft: Wortzeichen und Platzhalter)
     * @param gefaltet  ob der Abschnitt {@code schreibweise = egal} hat (das Muster wird gefaltet)
     */
    Muster(int abschnitt, String muster, boolean gefaltet) {
        this.abschnitt = abschnitt;
        this.gefaltet = gefaltet;
        String text = gefaltet ? ProfilZeichen.falte(muster) : muster;
        this.zeichen = text.codePoints().toArray();
        int sterne = 0;
        for (int cp : zeichen) {
            if (cp == '*') {
                sterne++;
            }
        }
        segStart = new int[sterne + 1];
        segLaenge = new int[sterne + 1];
        int seg = 0;
        int von = 0;
        long m = 0L;
        for (int i = 0; i < zeichen.length; i++) {
            int cp = zeichen[i];
            if (cp == '*') {
                segStart[seg] = von;
                segLaenge[seg] = i - von;
                seg++;
                von = i + 1;
            } else if (cp != '?' && cp != '#') {
                m |= bit(cp);
            }
        }
        segStart[seg] = von;
        segLaenge[seg] = zeichen.length - von;
        this.maske = m;
        int festeUndPlatzhalter = zeichen.length - sterne;
        this.min = festeUndPlatzhalter + sterne;
        this.max = sterne == 0 ? festeUndPlatzhalter : Integer.MAX_VALUE;
        int erstesZeichen = zeichen[0];
        this.erstes = erstesZeichen == '*' || erstesZeichen == '?' || erstesZeichen == '#' ? -1 : erstesZeichen;
    }

    /** Das Bit eines Zeichens in der Maske. */
    static long bit(int cp) {
        return 1L << (cp & 63);
    }

    /** Die Maske der Zeichen eines Wortes. */
    static long maske(int[] wort, int laenge) {
        long m = 0L;
        for (int i = 0; i < laenge; i++) {
            m |= bit(wort[i]);
        }
        return m;
    }

    int abschnitt() {
        return abschnitt;
    }

    boolean gefaltet() {
        return gefaltet;
    }

    /**
     * Das erste feste Zeichen (bei {@code gefaltet} bereits gefaltet) oder -1, wenn das Muster mit einem Platzhalter
     * beginnt.
     */
    int erstes() {
        return erstes;
    }

    /** Vorfilter in O(1): Laenge und Zeichenmaske des Wortes. */
    boolean moeglich(int laenge, long wortMaske) {
        return laenge >= min && laenge <= max && (maske & ~wortMaske) == 0L;
    }

    private boolean passtBei(int segment, int[] wort, int pos) {
        int von = segStart[segment];
        int laenge = segLaenge[segment];
        for (int j = 0; j < laenge; j++) {
            int p = zeichen[von + j];
            int w = wort[pos + j];
            if (p == '?') {
                continue;
            }
            if (p == '#') {
                if (w < '0' || w > '9') {
                    return false;
                }
            } else if (p != w) {
                return false;
            }
        }
        return true;
    }

    /**
     * Ob das ganze Wort auf das Muster passt (nach dem Vorfilter).
     *
     * @param wort    die Codepoints des Wortes (bei {@code gefaltet} gefaltet)
     * @param laenge  Zahl der Codepoints
     */
    boolean passt(int[] wort, int laenge) {
        int letztes = segStart.length - 1;
        if (letztes == 0) {
            return laenge == segLaenge[0] && passtBei(0, wort, 0);
        }
        if (!passtBei(0, wort, 0)) {
            return false;
        }
        int ende = laenge - segLaenge[letztes];
        if (ende < segLaenge[0] + 1 || !passtBei(letztes, wort, ende)) {
            return false;
        }
        // mittlere Segmente: fruehste Stelle hinter dem vorigen Segment (mindestens ein Zeichen Abstand)
        int pos = segLaenge[0] + 1;
        for (int s = 1; s < letztes; s++) {
            int laengeS = segLaenge[s];
            int letzteStelle = ende - 1 - laengeS;
            int stelle = pos;
            while (stelle <= letzteStelle && !passtBei(s, wort, stelle)) {
                stelle++;
            }
            if (stelle > letzteStelle) {
                return false;
            }
            pos = stelle + laengeS + 1;
        }
        return pos <= ende;
    }
}
