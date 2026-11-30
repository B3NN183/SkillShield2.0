package de.skillshield.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Grenzlast-Eingaben des Features profil-grundlage (Plan Kapitel 7.2, T-2; Anforderung AK-55): die Erzeugungsvorschrift
 * des Maximalprofils und der vier Gegnerprofile sowie die Eingaben mit je einer Million Zeichen samt erwarteter
 * Fundzahl. Zwei Gruppen, getrennt:
 * <ul>
 * <li>{@link #eingaben()}: elf Eingaben <b>mit Schranke</b> (AK-55: weniger als 2 Sekunden) gegen das
 * Maximalprofil;</li>
 * <li>{@link #gegnerEingaben()}: vier Gegner-Faelle zu G-16 (absichtlich boesartig gebaute Profile, Restrisiko vom
 * Nutzer hingenommen) <b>ohne Schranke</b>, T-5 misst und nennt nur die Zahl.</li>
 * </ul>
 * Die Laufzeit misst erst T-5 ({@code ProfilGrenzlastTest}); in T-2 stehen die Eingaben und ihre Fundzahlen fest. Der
 * Referenz-Auswerter des Pruefstands belegt sie voll oder, wo er zu langsam ist, an einer Stichprobe (ein Anfangsstueck
 * aus ganzen Wiederholungseinheiten); voll belegt sie erst der echte Erkenner in T-5. Ab Abnahme von T-2 ist die
 * Klasse eingefroren (Plan, Kapitel 6.3).
 *
 * <p>Das Maximalprofil hat genau 2 000 Eintraege (Grenze D-8): 1 000 Muster mit je drei {@code *}, 499 Woerter
 * (399 im Abschnitt {@code WOERTER}, 100 im Abschnitt {@code FALTUNG} mit {@code schreibweise = egal} und
 * {@code ausser}), 499 Praefixe (372 kurze und 127 Praefixe {@code a...aQ} mit allen Laengen von 2 bis 128) sowie je
 * einen Eintrag in den Abschnitten {@code KONTEXTZIEL} (mit {@code kontext = Schema}) und {@code FUNDWORT}. Die
 * festen Zeichen der Muster und der Woerter enthalten Grossbuchstaben und Ziffern, die Eingaben meist nur kleine
 * Buchstaben, ausser dem einen Fundwort, {@code Schema} und den Eingaben fuer die Auswertungspfade der Muster
 * (volles Fach, Maske) und der Faltung.
 *
 * <p>Abweichung vom Wortlaut des Plans: Dort steht das Muster {@code *a*a*a*b}; es hat vier {@code *} und waere nach
 * D-5 (hoechstens drei {@code *}) ein ungueltiger Eintrag. Das Maximalprofil enthaelt stattdessen die beiden gueltigen
 * Muster {@code a*a*a*b} und {@code *a*a*b} (je drei {@code *}); die Eingabe ist dieselbe (Woerter aus 256 Zeichen
 * {@code a}), die erwartete Fundzahl 0.
 */
final class ProfilGrenzlastEingaben {

    /** Zeichen je Eingabe. */
    static final int LAENGE = 1_000_000;
    static final int EINTRAEGE = 2_000;
    static final int MUSTER = 1_000;
    static final String FUNDWORT = "ProfilWortQ9";
    static final String KONTEXTZIEL = "KontextZiel7";

    private static final String FUELLER = "alpha beta gamma delta ";
    private static final String X_ZEICHEN = "cdefghijklmnopqrs";

    /**
     * Eine Eingabe.
     *
     * @param name           Name (in Meldungen)
     * @param text           der Text mit {@link #LAENGE} Zeichen
     * @param funde          erwartete Fundzahl mit dem Profil der Eingabe
     * @param profil         die Profildatei, gegen die die Eingabe laeuft
     * @param stichprobe     Anfangsstueck aus ganzen Wiederholungseinheiten fuer den Referenz-Auswerter, oder
     *                       {@code null}, wenn er den ganzen Text auswerten kann
     * @param stichprobeFunde erwartete Fundzahl der Stichprobe
     */
    record Eingabe(String name, String text, int funde, String profil, String stichprobe, int stichprobeFunde) {

        @Override
        public String toString() {
            return "Eingabe[" + name + "]";
        }
    }

    private ProfilGrenzlastEingaben() {
    }

    private static String wiederhole(String baustein, int laenge) {
        StringBuilder b = new StringBuilder(laenge + baustein.length());
        while (b.length() < laenge) {
            b.append(baustein);
        }
        b.setLength(laenge);
        return b.toString();
    }

    /** Das Maximalprofil als Text (UTF-8, LF); die Erzeugungsvorschrift ist der Quelltext dieser Methode. */
    static String profilMax() {
        StringBuilder b = new StringBuilder();
        b.append("profil-version = 1\nprofil-name = Maximalprofil\n");
        for (int s = 0; s < 10; s++) {
            b.append("[MUSTER").append(s < 9 ? "0" : "").append(s + 1).append("]\nstufe = fraglich\n");
            for (int i = 0; i < 100; i++) {
                int k = s * 100 + i;
                String muster = k == 0 ? "a*a*a*b" : k == 1 ? "*a*a*b" : "Z" + k + "*a*a*b";
                b.append("muster = ").append(muster).append('\n');
            }
        }
        b.append("[WOERTER]\nstufe = sicher\n");
        for (int k = 0; k < 399; k++) {
            b.append("wort = WortNr").append(k).append("Q\n");
        }
        b.append("[FALTUNG]\nstufe = sicher\nschreibweise = egal\nausser = faltwort5q, anderes\n");
        for (int k = 0; k < 100; k++) {
            b.append("wort = FaltWort").append(k).append("Q\n");
        }
        b.append("[PRAEFIXE]\nstufe = wahrscheinlich\n");
        for (int k = 0; k < 372; k++) {
            b.append("praefix = Pf").append(k).append("Q-\n");
        }
        for (int laenge = 2; laenge <= 128; laenge++) {
            b.append("praefix = ").append("a".repeat(laenge - 1)).append("Q\n");
        }
        b.append("[KONTEXTZIEL]\nkontext = Schema\nwort = ").append(KONTEXTZIEL).append('\n');
        b.append("[FUNDWORT]\nstufe = sicher\nwort = ").append(FUNDWORT).append('\n');
        return b.toString();
    }

    /**
     * Das Profil des ersten Gegner-Falls (Plan 1.5, G-16): 2 000 lange Muster mit je drei {@code *}, die alle mit
     * {@code a} beginnen und auf {@code b} enden; gegen Woerter aus {@code a} (ohne {@code b}) ist die erwartete
     * Fundzahl 0. Die Laufzeit wird in T-5 nur gemessen, es gibt keine Schranke.
     */
    static String gegnerProfil() {
        StringBuilder b = new StringBuilder("profil-version = 1\nprofil-name = Gegnerprofil\n[GEGNER]\n");
        for (int idx = 0; idx < EINTRAEGE; idx++) {
            int i = 1 + idx % 13;
            int j = 1 + (idx / 13) % 13;
            int k = 1 + (idx / 169) % 13;
            b.append("muster = ").append("a".repeat(i)).append('*').append("a".repeat(j)).append('*')
                    .append("a".repeat(k)).append("*b\n");
        }
        return b.toString();
    }

    /**
     * Das zweite Gegnerprofil (Mittelsegment scheitert spaet): 2 000 Muster {@code a*} + {@code a}x m + x +
     * {@code *a*b} mit m von 1 bis 120 und x aus {@code cdefghijklmnopqrs}; je drei {@code *}, hoechstens 127
     * Zeichen.
     */
    static String gegnerProfil2() {
        StringBuilder b = new StringBuilder("profil-version = 1\nprofil-name = Gegnerprofil Zwei\n[GEGNERZWEI]\n");
        for (int idx = 0; idx < EINTRAEGE; idx++) {
            int m = 1 + idx % 120;
            char x = X_ZEICHEN.charAt((idx / 120) % X_ZEICHEN.length());
            b.append("muster = a*").append("a".repeat(m)).append(x).append("*a*b\n");
        }
        return b.toString();
    }

    /**
     * Gegnerprofil mit Faltung: dieselben 2 000 Muster wie {@link #gegnerProfil2()}, aber in Grossbuchstaben und in
     * einem Abschnitt mit {@code schreibweise = egal}; die Faltung wirkt beim Faechern und beim Segmentvergleich.
     * Gueltig nach D-5 (drei {@code *}, hoechstens 127 Zeichen).
     */
    static String gegnerProfilFaltung() {
        StringBuilder b = new StringBuilder("profil-version = 1\nprofil-name = Gegnerprofil Faltung\n"
                + "[GEGNERFALTUNG]\nschreibweise = egal\n");
        for (int idx = 0; idx < EINTRAEGE; idx++) {
            int m = 1 + idx % 120;
            char x = Character.toUpperCase(X_ZEICHEN.charAt((idx / 120) % X_ZEICHEN.length()));
            b.append("muster = A*").append("A".repeat(m)).append(x).append("*A*B\n");
        }
        return b.toString();
    }

    /**
     * Gegnerprofil mit Sonderfach: 2 000 Muster, die mit {@code *}, {@code ?} oder {@code #} beginnen und deshalb
     * gegen jedes Wort laufen: Anfang, dann {@code a}x m, ein Buchstabe x aus {@code cdefghijklmnopqrs} und
     * {@code *a*b} (m von 1 bis 120). Gueltig nach D-5 (hoechstens drei {@code *}, hoechstens 127 Zeichen).
     */
    static String gegnerProfilSonderfach() {
        StringBuilder b = new StringBuilder("profil-version = 1\nprofil-name = Gegnerprofil Sonderfach\n"
                + "[GEGNERSONDER]\n");
        for (int idx = 0; idx < EINTRAEGE; idx++) {
            char anfang = "*?#".charAt(idx % 3);
            int m = 1 + (idx / 3) % 120;
            char x = X_ZEICHEN.charAt((idx / 360) % X_ZEICHEN.length());
            b.append("muster = ").append(anfang).append("a".repeat(m)).append(x).append("*a*b\n");
        }
        return b.toString();
    }

    /** Das Wort des Mittelsegment-Gegners: {@code a} x 235, dann {@code cdefghijklmnopqrs}, dann {@code ab}. */
    private static String gegnerWort() {
        return "a".repeat(235) + X_ZEICHEN + "ab ";
    }

    /**
     * Die Gegner-Faelle zu G-16 (bewusst boesartig gebaute Profile, Restrisiko vom Nutzer hingenommen): Es gilt
     * <b>keine Laufzeitschranke</b>, T-5 misst sie nur und nennt die Zahl. Erwartet ist jeweils die exakte Fundzahl 0
     * (die Woerter enden nie so, dass ein Muster passt), belegt am Referenz-Auswerter an einer Stichprobe:
     * <ol>
     * <li>Muster {@code a*a*a*b} gegen Woerter aus 256 {@code a} ({@link #gegnerProfil()});</li>
     * <li>Mittelsegment scheitert spaet ({@link #gegnerProfil2()});</li>
     * <li>Faltung bei Mustern, gemischte Schreibweise der Woerter ({@link #gegnerProfilFaltung()});</li>
     * <li>Muster im Sonderfach ({@link #gegnerProfilSonderfach()}).</li>
     * </ol>
     */
    static List<Eingabe> gegnerEingaben() {
        List<Eingabe> liste = new ArrayList<>();
        liste.add(stichprobe("Gegner-Fall", "a".repeat(256) + " ", 0, gegnerProfil(), 3));
        liste.add(stichprobe("Gegner Mittelsegment scheitert spaet", gegnerWort(), 0, gegnerProfil2(), 4));
        liste.add(stichprobe("Gegner Faltung bei Mustern", "A".repeat(235) + "CdEfGhIjKlMnOpQrS" + "aB ", 0,
                gegnerProfilFaltung(), 4));
        liste.add(stichprobe("Gegner Sonderfach", gegnerWort(), 0, gegnerProfilSonderfach(), 4));
        return List.copyOf(liste);
    }

    /** Die Eingabe des ersten Gegner-Falls: Woerter aus 256 Zeichen {@code a}, durch Leerzeichen getrennt. */
    static Eingabe gegnerEingabe() {
        return gegnerEingaben().get(0);
    }

    private static Eingabe max(String name, String text, int funde) {
        return new Eingabe(name, text, funde, profilMax(), null, 0);
    }

    private static Eingabe stichprobe(String name, String einheit, int fundeJeEinheit, String profil,
            int einheitenInStichprobe) {
        String text = wiederhole(einheit, LAENGE);
        int funde = fundeJeEinheit * (LAENGE / einheit.length());
        return new Eingabe(name, text, funde, profil, einheit.repeat(einheitenInStichprobe),
                fundeJeEinheit * einheitenInStichprobe);
    }

    /**
     * Die elf Eingaben mit Schranke: AK-55 (je eine Million Zeichen, weniger als 2 Sekunden, exakte Fundzahl) gegen
     * das Maximalprofil, dazu die Eingaben der Sicherheitspruefung fuer die teuren Pfade (volles Fach, Praefixlaengen,
     * viele Woerter, Faltung mit {@code ausser}). Die Gegner-Faelle ohne Schranke stehen in
     * {@link #gegnerEingaben()}.
     */
    static List<Eingabe> eingaben() {
        List<Eingabe> liste = new ArrayList<>();
        liste.add(max("kurze Woerter ohne Fund", wiederhole(FUELLER, LAENGE), 0));
        String filler = wiederhole(FUELLER, 86);
        liste.add(max("ein Fund je 100 Zeichen", wiederhole(filler + " " + FUNDWORT + " ", LAENGE), LAENGE / 100));
        liste.add(max("ein Wort aus einer Million Buchstaben", wiederhole("a", LAENGE), 0));
        liste.add(max("AB ohne Leerzeichen", wiederhole("AB", LAENGE), 0));
        liste.add(max("Woerter aus 256 a gegen Muster mit drei Sternen", wiederhole("a".repeat(256) + " ", LAENGE), 0));
        liste.add(max("Schema wiederholt hinter einem Kontext-Eintrag", wiederhole("Schema ", LAENGE), 0));
        liste.add(max("ein Wort aus Bindestrichen", wiederhole("-", LAENGE), 0));
        // Eingaben fuer die teuren Auswertungspfade (Sicherheitspruefung T-2)
        liste.add(stichprobe("volles Fach, Maske passt", "Z1023456789aab ", 0, profilMax(), 100));
        liste.add(max("Woerter aus 255 a und c gegen 127 Praefixlaengen", wiederhole("a".repeat(255) + "c ", LAENGE),
                0));
        liste.add(max("sehr viele kurze Woerter", wiederhole("a ", LAENGE), 0));
        liste.add(new Eingabe("Faltung und ausser bei gemischter Schreibweise",
                wiederhole("fAlTwOrT5q fAlTwOrT6q ", LAENGE), LAENGE / 22, profilMax(), null, 0));
        return List.copyOf(liste);
    }
}
