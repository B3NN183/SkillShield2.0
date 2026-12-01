package de.skillshield.core.profil;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.recognizer.Recognizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Der Erkenner eines geladenen Profils (Plan profil-grundlage, Kapitel 1.2 bis 1.5; Anforderung D-3 bis D-6, D-11):
 * Er liefert Kandidaten fuer die Eintraege der Arten {@code wort} und {@code praefix} mit allen Optionen
 * ({@code stufe}, {@code kontext}, {@code schreibweise}, {@code ausser}; {@code anzeige} wirkt nur in der
 * Oberflaeche). Den Erkenner baut {@link ProfilLeser}; {@link ProfilZustand#erkenner()} gibt ihn heraus. Er steht
 * nie allein im {@code TextScanner}, sondern hinter {@code ProfilScanner}, der seine Funde nur in die Luecken
 * zwischen den eingebauten Funden legt.
 *
 * <p><b>Stand (T-4):</b> Eintraege der Art {@code muster} werden in diesem Stand weder gebaut noch ausgewertet; ein
 * Profil mit Mustern laedt, die Muster liefern aber keinen Fund. Dieser Vermerk entfaellt mit T-5.
 *
 * <h2>Woerter (D-5)</h2>
 * Gelesen wird nach Codepoints; ein Fund beginnt und endet nie in einem Ersatzzeichenpaar. Wortzeichen sind
 * Buchstaben, Ziffern, {@code _}, {@code -} und kombinierende Zeichen. Ein Wort im Text ist ein maximaler Lauf aus
 * Wortzeichen, Bindestriche am Anfang und am Ende gehoeren nicht dazu; ein Lauf nur aus Bindestrichen ist kein Wort.
 * Ein Eintrag trifft immer nur ein ganzes Wort, der Fund umfasst genau dieses Wort. {@code wort = X}: das Wort ist
 * gleich X. {@code praefix = X}: das Wort beginnt mit X, und mindestens ein weiteres Zeichen folgt.
 *
 * <h2>Optionen (D-6)</h2>
 * <ul>
 * <li>{@code stufe}: Konfidenz {@link #SICHER} (0,95), {@link #WAHRSCHEINLICH} (0,80, Vorgabe) oder
 * {@link #FRAGLICH} (0,50).</li>
 * <li>{@code kontext}: Der Fund gilt nur, wenn das ganze Wort davor (ohne Beachtung der Gross- und Kleinschreibung)
 * ein Kontextwort ist und zwischen dessen Ende und dem Fund 1 bis 8 Zeichen aus Leerzeichen, Tabulator, {@code :}
 * und {@code =} stehen (kein Zeilenumbruch, nichts anderes). Das Kontextwort gehoert nicht zum Fund.</li>
 * <li>{@code schreibweise}: {@code genau} (feste Zeichen wie angegeben), {@code egal} (Faltung je Codepoint mit
 * {@code Character.toLowerCase(int)}, ohne {@code Locale}) und {@code gross} (wie {@code genau}, und das Wort besteht
 * nur aus Grossbuchstaben, Ziffern, {@code _} und {@code -}).</li>
 * <li>{@code ausser}: Woerter des Abschnitts (gefaltet verglichen), die dort nie ein Fund sind; wirkt nur auf
 * Eintraege desselben Abschnitts.</li>
 * </ul>
 *
 * <h2>Auswahl je Wort</h2>
 * Je Abschnitt und Wort hoechstens ein Kandidat; Vorrang {@code wort} vor {@code praefix} (Quellen
 * {@value #QUELLE_WORT} und {@value #QUELLE_PRAEFIX}). Treffen mehrere Abschnitte dasselbe Wort, bleibt genau ein
 * Kandidat: hoechste Konfidenz, bei Gleichstand der Typname in alphabetischer Reihenfolge, dann die Quelle. Jede
 * Position bleibt geschuetzt. Die Funde sind aufsteigend sortiert und ueberlappungsfrei.
 *
 * <h2>Laufzeit (Plan 1.5)</h2>
 * Jedes Zeichen wird vom Zerleger einmal gelesen. Je Wort mit hoechstens 256 Zeichen sind ein Teilstring und je zwei
 * Nachschlagen in Hash-Tabellen noetig (genau und gefaltet), dazu je vorkommende Praefixlaenge unter der Wortlaenge
 * ein Nachschlagen (hoechstens 127 Laengen). Der Aufwand je Wort ist durch Konstanten begrenzt, der Gesamtaufwand
 * linear in der Textlaenge; es gibt keine Rekursion, kein Zuruecksetzen ueber die Wortgrenze und keinen regulaeren
 * Ausdruck. Fuer Woerter ueber 256 Zeichen wird kein Teilstring gebildet (Speicher unabhaengig von der Textlaenge).
 * Zusaetzlicher Speicher: die Tabellen des Profils und die Kandidatenliste.
 *
 * <h2>Bekannte Grenzen (je ein Test {@code bekannteGrenze...}: G-3, G-4, G-11 in {@code ProfilErkennerWortTest},
 * G-5 in {@code ProfilErkennerOptionenTest}, G-6 und G-15 in {@code ProfilScannerTest})</h2>
 * <ul>
 * <li>G-3: Woerter ueber 256 Zeichen sind nie ein Fund.</li>
 * <li>G-4: Der Fund endet am ersten Nicht-Wortzeichen. In {@code dbsrv-ora01.kvbsp.local} wird nur
 * {@code dbsrv-ora01} erfasst; {@code ArvisPro-Server} wird von {@code wort = ArvisPro} nicht erfasst, weil der
 * Bindestrich zum Wort gehoert.</li>
 * <li>G-5: Ein Wert an einer zweiten Stelle ohne Kontext bleibt dort stehen, wenn sein Eintrag ein {@code kontext}
 * verlangt. Eintraege ohne {@code kontext} treffen jedes Vorkommen.</li>
 * <li>G-6: Ein Wort innerhalb eines eingebauten Fundes ({@code ArvisPro} im Laufwerkspfad) geht im eingebauten Fund
 * auf (Lueckenregel in {@code ProfilScanner}); es hat dort keinen eigenen Platzhalter.</li>
 * <li>G-11: {@code egal} ist einfache Kleinschreibung je Codepoint, kein Sonderfall: das scharfe S (U+00DF) bleibt
 * unveraendert und ist nicht {@code SS}.</li>
 * <li>G-15: Ueberlappt ein Profilwort einen eingebauten Fund nur teilweise, wird nur der Teil ausserhalb ersetzt; das
 * Stueck traegt Profiltyp, Profilquelle und Stufe (Einzelheiten in {@code ProfilScanner}).</li>
 * </ul>
 *
 * <p>Der Erkenner ist zustandslos und unveraenderlich. Sein {@code toString()} nennt nur die Zahl der Abschnitte;
 * Fehlermeldungen enthalten keinen Profil- oder Textinhalt (D-14).
 */
public final class ProfilErkenner implements Recognizer {

    /** Quelle der Funde aus einem Eintrag der Art {@code wort}. */
    public static final String QUELLE_WORT = "profil-wort";
    /** Quelle der Funde aus einem Eintrag der Art {@code praefix}. */
    public static final String QUELLE_PRAEFIX = "profil-praefix";
    /** Quelle der Funde aus einem Eintrag der Art {@code muster} (ab T-5). */
    public static final String QUELLE_MUSTER = "profil-muster";

    /** Konfidenz der Stufe {@code sicher}. */
    public static final double SICHER = Abschnitt.SICHER;
    /** Konfidenz der Stufe {@code wahrscheinlich} (Vorgabe). */
    public static final double WAHRSCHEINLICH = Abschnitt.WAHRSCHEINLICH;
    /** Konfidenz der Stufe {@code fraglich}. */
    public static final double FRAGLICH = Abschnitt.FRAGLICH;

    /** Hoechste Wortlaenge (UTF-16), die ein Fund sein kann (G-3). */
    static final int MAX_WORT = 256;
    private static final int MAX_LUECKE = 8;
    /** Laengstes Kontextwort in UTF-16-Einheiten (64 Codepoints). */
    private static final int MAX_KONTEXTWORT = 128;
    private static final int MAX_PRAEFIX = 128;

    private static final int ART_WORT = 0;
    private static final int ART_PRAEFIX = 1;

    private final int abschnitte;
    private final FindingType[] typen;
    private final double[] konfidenz;
    private final boolean[] gross;
    private final List<Set<String>> kontext;
    private final List<Set<String>> ausser;
    private final Map<String, int[]> exaktWort = new HashMap<>();
    private final Map<String, int[]> gefaltetWort = new HashMap<>();
    private final Map<String, int[]> exaktPraefix = new HashMap<>();
    private final Map<String, int[]> gefaltetPraefix = new HashMap<>();
    private final boolean[] praefixLaenge = new boolean[MAX_PRAEFIX + 1];
    private final int hoechsteLaenge;
    private final boolean hatEgal;
    private final boolean hatPraefix;
    private final boolean leer;

    /** Baut den Erkenner aus den geprueften Abschnitten (nur {@link ProfilZustand}). */
    ProfilErkenner(List<Abschnitt> liste) {
        this.abschnitte = liste.size();
        typen = new FindingType[abschnitte];
        konfidenz = new double[abschnitte];
        gross = new boolean[abschnitte];
        kontext = new ArrayList<>(abschnitte);
        ausser = new ArrayList<>(abschnitte);
        boolean egal = false;
        boolean praefix = false;
        boolean eintraege = false;
        int hoechste = 0;
        for (int i = 0; i < abschnitte; i++) {
            Abschnitt a = liste.get(i);
            typen[i] = new FindingType(a.typ());
            konfidenz[i] = a.konfidenz();
            gross[i] = a.schreibweise() == Abschnitt.Schreibweise.GROSS;
            kontext.add(a.kontext());
            ausser.add(a.ausser());
            boolean gefaltet = a.schreibweise() == Abschnitt.Schreibweise.EGAL;
            for (String w : a.woerter()) {
                eintragen(gefaltet ? gefaltetWort : exaktWort, gefaltet ? ProfilZeichen.falte(w) : w, i);
                egal |= gefaltet;
                eintraege = true;
            }
            for (String p : a.praefixe()) {
                eintragen(gefaltet ? gefaltetPraefix : exaktPraefix, gefaltet ? ProfilZeichen.falte(p) : p, i);
                int laenge = ProfilZeichen.laenge(p);
                praefixLaenge[laenge] = true;
                hoechste = Math.max(hoechste, laenge);
                egal |= gefaltet;
                praefix = true;
                eintraege = true;
            }
        }
        this.hoechsteLaenge = hoechste;
        this.hatEgal = egal;
        this.hatPraefix = praefix;
        this.leer = !eintraege;
    }

    private static void eintragen(Map<String, int[]> tabelle, String schluessel, int abschnitt) {
        int[] alt = tabelle.get(schluessel);
        if (alt == null) {
            tabelle.put(schluessel, new int[] {abschnitt});
            return;
        }
        for (int a : alt) {
            if (a == abschnitt) {
                return;
            }
        }
        int[] neu = Arrays.copyOf(alt, alt.length + 1);
        neu[alt.length] = abschnitt;
        tabelle.put(schluessel, neu);
    }

    /**
     * Die Kandidaten des Textes (Funde der Arten {@code wort} und {@code praefix}), aufsteigend und
     * ueberlappungsfrei.
     *
     * @param text der Text, nicht {@code null}
     * @return die Funde, nie {@code null}
     * @throws NullPointerException bei {@code null} (Meldung {@code text})
     */
    @Override
    public List<Finding> detect(String text) {
        Objects.requireNonNull(text, "text");
        if (leer) {
            return List.of();
        }
        return new Lauf(text).funde();
    }

    @Override
    public String toString() {
        return "ProfilErkenner[abschnitte=" + abschnitte + "]";
    }

    /** Ein Durchlauf ueber einen Text; haelt den Zustand, damit der Erkenner selbst zustandslos bleibt. */
    private final class Lauf {
        private final String text;
        private final int[] gesehen = new int[abschnitte];
        private int wortNr;
        private int vorStart = -1;
        private int vorEnde = -1;
        private int wortStart;
        private int wortEnde;
        private String wort;
        private String gefaltet;
        private int besterAbschnitt;
        private int besteArt;

        Lauf(String text) {
            this.text = text;
        }

        List<Finding> funde() {
            List<Finding> ergebnis = new ArrayList<>();
            int n = text.length();
            int i = 0;
            while (i < n) {
                int cp = text.codePointAt(i);
                if (!ProfilZeichen.wortzeichen(cp)) {
                    i += Character.charCount(cp);
                    continue;
                }
                int lauf = i;
                while (i < n) {
                    cp = text.codePointAt(i);
                    if (!ProfilZeichen.wortzeichen(cp)) {
                        break;
                    }
                    i += Character.charCount(cp);
                }
                int von = lauf;
                int bis = i;
                while (von < bis && text.charAt(von) == '-') {
                    von++;
                }
                while (bis > von && text.charAt(bis - 1) == '-') {
                    bis--;
                }
                if (von == bis) {
                    continue;
                }
                if (bis - von <= MAX_WORT) {
                    wortStart = von;
                    wortEnde = bis;
                    Finding f = pruefeWort();
                    if (f != null) {
                        ergebnis.add(f);
                    }
                }
                vorStart = von;
                vorEnde = bis;
            }
            return ergebnis;
        }

        /** Sucht alle Treffer des Worts und liefert den staerksten Kandidaten oder {@code null}. */
        private Finding pruefeWort() {
            wortNr++;
            wort = text.substring(wortStart, wortEnde);
            gefaltet = hatEgal ? ProfilZeichen.falte(wort) : null;
            besterAbschnitt = -1;
            besteArt = -1;
            int[] t = exaktWort.get(wort);
            if (t != null) {
                sammle(t, ART_WORT);
            }
            if (gefaltet != null) {
                t = gefaltetWort.get(gefaltet);
                if (t != null) {
                    sammle(t, ART_WORT);
                }
            }
            if (hatPraefix) {
                praefixe(wort, exaktPraefix);
                if (gefaltet != null) {
                    praefixe(gefaltet, gefaltetPraefix);
                }
            }
            if (besterAbschnitt < 0) {
                return null;
            }
            return new Finding(typen[besterAbschnitt], wort, wortStart, wortEnde, konfidenz[besterAbschnitt],
                    besteArt == ART_WORT ? QUELLE_WORT : QUELLE_PRAEFIX);
        }

        /** Alle Praefixe des Worts (echte Teile, mindestens ein Zeichen bleibt uebrig) gegen die Tabelle. */
        private void praefixe(String s, Map<String, int[]> tabelle) {
            int zeichen = s.codePointCount(0, s.length());
            int grenze = Math.min(hoechsteLaenge, zeichen - 1);
            int pos = 0;
            for (int k = 1; k <= grenze; k++) {
                pos += Character.charCount(s.codePointAt(pos));
                if (praefixLaenge[k]) {
                    int[] t = tabelle.get(s.substring(0, pos));
                    if (t != null) {
                        sammle(t, ART_PRAEFIX);
                    }
                }
            }
        }

        private void sammle(int[] abschnittsListe, int art) {
            for (int a : abschnittsListe) {
                if (gesehen[a] == wortNr) {
                    continue;
                }
                gesehen[a] = wortNr;
                if (!bedingungenErfuellt(a)) {
                    continue;
                }
                if (besterAbschnitt < 0 || besser(a, art)) {
                    besterAbschnitt = a;
                    besteArt = art;
                }
            }
        }

        /** Hoehere Konfidenz, bei Gleichstand der Typname, dann die Quelle (Plan 1.2, D-11). */
        private boolean besser(int a, int art) {
            int c = Double.compare(konfidenz[a], konfidenz[besterAbschnitt]);
            if (c != 0) {
                return c > 0;
            }
            c = typen[a].name().compareTo(typen[besterAbschnitt].name());
            if (c != 0) {
                return c < 0;
            }
            return (art == ART_WORT ? QUELLE_WORT : QUELLE_PRAEFIX)
                    .compareTo(besteArt == ART_WORT ? QUELLE_WORT : QUELLE_PRAEFIX) < 0;
        }

        private boolean bedingungenErfuellt(int a) {
            if (gross[a] && !nurGrossZeichen()) {
                return false;
            }
            if (!ausser.get(a).isEmpty() && ausser.get(a).contains(gefaltetesWort())) {
                return false;
            }
            return kontext.get(a).isEmpty() || kontextErfuellt(kontext.get(a));
        }

        private boolean nurGrossZeichen() {
            for (int i = 0; i < wort.length();) {
                int cp = wort.codePointAt(i);
                if (!ProfilZeichen.grossZeichen(cp)) {
                    return false;
                }
                i += Character.charCount(cp);
            }
            return true;
        }

        private String gefaltetesWort() {
            if (gefaltet == null) {
                gefaltet = ProfilZeichen.falte(wort);
            }
            return gefaltet;
        }

        /** Kontext (D-6): vorheriges Wort in der Menge, dazwischen 1 bis 8 Zeichen aus Leerzeichen, TAB, ':' '='. */
        private boolean kontextErfuellt(Set<String> woerter) {
            if (vorEnde < 0) {
                return false;
            }
            int luecke = wortStart - vorEnde;
            if (luecke < 1 || luecke > MAX_LUECKE || vorEnde - vorStart > MAX_KONTEXTWORT) {
                return false;
            }
            for (int i = vorEnde; i < wortStart; i++) {
                char c = text.charAt(i);
                if (c != ' ' && c != '\t' && c != ':' && c != '=') {
                    return false;
                }
            }
            return woerter.contains(ProfilZeichen.falte(text.substring(vorStart, vorEnde)));
        }
    }
}
