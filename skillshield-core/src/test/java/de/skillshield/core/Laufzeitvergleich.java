package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.fail;

import java.time.Duration;
import java.util.Arrays;
import java.util.function.Function;
import java.util.function.IntFunction;

/**
 * Zeitpruefung auf Wachstum und gegen einen Referenzlauf auf demselben Rechner (einsatzreife T-3, Plan 1.5;
 * Anforderung AK-5). Sie ersetzt feste Sekundengrenzen, die auf einem ausgelasteten Rechner aus dem falschen Grund
 * scheitern, durch Verhaeltnisse, die von der Last des Rechners nicht abhaengen: Last trifft Messung und Referenz
 * gleichermassen, ein Erkenner mit entartetem Laufzeitverhalten aber nur die Messung.
 *
 * <p><b>Wachstum</b> ({@link #linear}): Dieselbe Bauart der Eingabe in der Groesse n und in n/8 laeuft
 * <em>abwechselnd</em> (Aufwaermlaeufe, dann Paare); verglichen werden die Mediane:
 * {@code t(n) <= 8 * 2 * max(t(n/8), 20 ms)}. Lineares Verhalten liegt bei etwa 8, quadratisches bei etwa 64.
 *
 * <p><b>Referenz</b> ({@link #nichtLangsamerAls}, {@link #gegenKalibrierung}): {@code t <= faktor * t(Referenz) +
 * zuschlag}. Die Referenz ist entweder ein zweiter Weg (zum Beispiel der Scan ohne Begriffsstufe, abwechselnd
 * gemessen) oder der feste Kalibrierschritt {@link #kalibrierung}, eine lineare Zeichenschleife ueber dieselbe
 * Eingabe. Die Faktoren {@link #K_PFAD_ERKENNER} und folgende sind <b>zweimal der Median des ohne Last
 * gemessenen Verhaeltnisses</b> (Messung bei jeder Konstante); sie wurden nicht nach Gefuehl gewaehlt und werden
 * nicht gelockert, um einen Test gruen zu bekommen.
 *
 * <p><b>Empfindlichkeit, ehrlich.</b> Eine gleichmaessige Verlangsamung schlaegt sicher an, wenn sie das Verhaeltnis
 * eines Falls ueber den Faktor hebt: Beim Erkenner ({@code K = 35}, Messspanne 10,8 bis 23,0, Median 17,5) ist das
 * bei einem Fall am Median ab etwa Faktor 2, beim Fall mit dem kleinsten Verhaeltnis erst ab etwa Faktor 3,2. Beim
 * Scanner ({@code K = 63,8}, Spanne 15,5 bis 51,7, Median 31,9) liegt die Schwelle am Median bei etwa 2, beim
 * kleinsten Verhaeltnis bei etwa 4,1. Diese Zahlen gelten fuer den vollen Lauf des Moduls; in einer frischen JVM
 * (zum Beispiel beim Einzelaufruf einer Klasse) sind die Verhaeltnisse etwa halb so gross, die Schwellen also etwa
 * doppelt so hoch (die Gegenprobe in {@code PathRecognizerUnixTest} nimmt deshalb Faktor 8). Bei {@link #K_PSEUDO}
 * und {@link #K_RESTORE} bestimmt der Zuschlag von 50 ms die Grenze, weil die Schritte nur wenige Millisekunden
 * brauchen: dort faellt erst eine Verlangsamung auf, die den Schritt auf mehr als etwa 50 ms bringt. Eine Entartung
 * des Wachstums (quadratisch) faengt zusaetzlich {@link #linear}, unabhaengig von diesen Faktoren. Die Pruefung ist
 * damit lockerer als eine Messung an einem festen Rechner im Ruhezustand; das ist die angenommene Abwaegung fuer
 * Stabilitaet unter Last (siehe {@code docs/features/einsatzreife/architektur.md}, Nachtrag der Hauptsitzung zu T-3).
 *
 * <p><b>Schutz gegen Haengen</b> ({@link #HAENGEN}): jeder Einzellauf ist durch {@code assertTimeoutPreemptively}
 * mit 60 Sekunden begrenzt, nur gegen Endlosschleifen, nicht als Aussage ueber die Geschwindigkeit.
 *
 * <p>Meldungen nennen nur Fall-ID und Zahlen (Millisekunden, Verhaeltnisse), nie Text oder Funde. Die Hilfe liest
 * und schreibt nichts, hat keinen Netzwerk-Code und keine Abhaengigkeit ausser JUnit.
 */
public final class Laufzeitvergleich {

    /** Grenze je Einzellauf nur gegen Endlosschleifen (nicht die Aussage der Pruefung). */
    public static final Duration HAENGEN = Duration.ofSeconds(60);
    /** Untergrenze der Zeit in {@link #linear}: kleinere Zeiten sind Rauschen (20 ms). */
    public static final long UNTERGRENZE_MS = 20;
    /** Zahl der Durchgaenge des Kalibrierschritts ueber die Eingabe. */
    public static final int PAESSE = 16;
    /** Aufwaermlaeufe und Paare der Standardpruefung. */
    public static final int AUFWAERM = 2;
    public static final int PAARE = 5;
    /** Hoechste Zahl von Versuchen in {@link #gegenKalibrierung}. */
    public static final int VERSUCHE = 3;

    /*
     * Messung der Faktoren (einsatzreife T-3, 06.12.2026, Rechner ohne Last): Gemessen wurde im Surefire-Lauf des
     * Kerns selbst (ein Lauf des ganzen Moduls, alle Tests in einer JVM), jeweils beim ersten Versuch jedes Falls.
     * Eine frische JVM misst ein anderes Verhaeltnis: Der Scanner ist nach tausenden anderen Tests (Profile des
     * Uebersetzers, Speicher) etwa doppelt so langsam im Verhaeltnis zur Kalibrierung (Median Erkenner 9,9 gegen
     * 17,5, Scanner 15,1 gegen 31,8); ein erster Wurf mit den Werten der frischen JVM scheiterte deshalb im vollen
     * Lauf ohne Last. Je Konstante steht der Median der Verhaeltnisse ueber alle Faelle, in Klammern kleinster und
     * groesster Einzelwert; der Faktor ist das Zweifache des Medians, auf zwei Stellen aufgerundet.
     */

    /**
     * Faktor fuer {@code PathRecognizer.detect} gegen die Kalibrierung ({@code PathRecognizerUnixTest}). Messung ueber
     * 75 Laeufe: Median 17,45 (10,77 bis 23,02); 2 x 17,45 = 34,91, also 35,0.
     */
    public static final double K_PFAD_ERKENNER = 35.0;
    /**
     * Faktor fuer {@code TextScanner.standard().scan} gegen die Kalibrierung ({@code PathRecognizerUnixTest}).
     * Messung ueber 74 Laeufe: Median 31,85 (15,54 bis 51,66); 2 x 31,85 = 63,70, also 63,8.
     */
    public static final double K_PFAD_SCANNER = 63.8;
    /**
     * Faktor fuer die Pseudonymisierung der Eingaben von {@code BegriffeGrenzlastTest} gegen die Kalibrierung.
     * Messung ueber 16 Laeufe: Median 0,074 (0,055 bis 1,085); 2 x 0,074 = 0,149, also 0,15. Der Schritt braucht nur
     * wenige Millisekunden; die Grenze ist deshalb im Wesentlichen der Zuschlag des Aufrufs.
     */
    public static final double K_PSEUDO = 0.15;
    /**
     * Faktor fuer die Rueckuebersetzung der Eingaben von {@code BegriffeGrenzlastTest} gegen die Kalibrierung.
     * Messung ueber 16 Laeufe: Median 0,053 (0,041 bis 0,971); 2 x 0,053 = 0,106, also 0,11 (Zuschlag wie oben).
     */
    public static final double K_RESTORE = 0.11;
    /**
     * Faktor fuer den Scan mit 500 Begriffen gegen den Scan ohne Begriffe ({@code BegriffeGrenzlastTest}, abwechselnd
     * gemessen). Messung ueber 16 Laeufe: Median 0,996 (0,934 bis 1,097); 2 x 0,996 = 1,993, also 2,0.
     */
    public static final double K_MIT_BEGRIFFEN = 2.0;

    private static volatile Object senke;

    private Laufzeitvergleich() {
    }

    /** Das Ergebnis des zuletzt gemessenen Schritts (haelt den Schritt am Leben, damit er nicht entfaellt). */
    static Object letztesErgebnis() {
        return senke;
    }

    // ------------------------------------------------------------------ Kalibrierschritt

    /**
     * Der feste Kalibrierschritt: {@link #PAESSE} lineare Durchgaenge mit einer Pruefsumme ueber die Zeichen der
     * Eingabe (jedes Zeichen haengt vom vorigen Wert ab, der Schritt laesst sich nicht wegoptimieren).
     */
    public static long kalibrierung(String text) {
        long h = 17;
        for (int pass = 0; pass < PAESSE; pass++) {
            for (int i = 0; i < text.length(); i++) {
                h = h * 31 + text.charAt(i);
            }
        }
        senke = h;
        return h;
    }

    // ------------------------------------------------------------------ Messhilfen

    private static long nanos(Runnable schritt) {
        long t0 = System.nanoTime();
        schritt.run();
        return System.nanoTime() - t0;
    }

    private static <T> T begrenzt(Function<String, T> schritt, String text) {
        T ergebnis = assertTimeoutPreemptively(HAENGEN, () -> schritt.apply(text));
        senke = ergebnis;
        return ergebnis;
    }

    private static long median(long[] werte) {
        long[] kopie = werte.clone();
        Arrays.sort(kopie);
        return kopie[kopie.length / 2];
    }

    private static long ms(long nanos) {
        return nanos / 1_000_000;
    }

    private static void pruefeParameter(int aufwaerm, int paare) {
        if (aufwaerm < 0 || paare < 1) {
            throw new IllegalArgumentException("aufwaerm >= 0 und paare >= 1");
        }
    }

    /** Median der Laufzeit des Kalibrierschritts ueber den Text in Nanosekunden aus drei Laeufen. */
    private static long kalibrierNanos(String text) {
        long[] t = new long[3];
        for (int i = 0; i < t.length; i++) {
            t[i] = nanos(() -> kalibrierung(text));
        }
        return median(t);
    }

    // ------------------------------------------------------------------ Wachstum

    /**
     * Wie {@link #linear(String, IntFunction, int, Function, int, int)} mit zwei Aufwaermlaeufen und fuenf Paaren
     * (Plan 1.5). Aufrufer mit 1 und 3 verweisen auf den Nachtrag der Hauptsitzung zu T-3 in architektur.md.
     */
    public static void linear(String fall, IntFunction<String> eingabe, int n, Function<String, ?> schritt) {
        linear(fall, eingabe, n, schritt, AUFWAERM, PAARE);
    }

    /**
     * {@code t(n) <= 8 * 2 * max(t(n/8), 20 ms)}, Mediane aus abwechselnden Laeufen (zuerst n/8, dann n).
     *
     * @param fall      Fall-ID der Meldung
     * @param eingabe   baut die Eingabe zu einer Groesse (gleiche Bauart in beiden Groessen)
     * @param n         grosse Groesse (mindestens 8)
     * @param schritt   der gemessene Schritt
     * @param aufwaerm  Zahl der Aufwaermlaeufe (je beide Groessen, nicht gemessen)
     * @param paare     Zahl der gemessenen Paare
     */
    public static void linear(String fall, IntFunction<String> eingabe, int n, Function<String, ?> schritt,
                              int aufwaerm, int paare) {
        pruefeParameter(aufwaerm, paare);
        if (n < 8) {
            throw new IllegalArgumentException("n >= 8");
        }
        String gross = eingabe.apply(n);
        String klein = eingabe.apply(n / 8);
        for (int i = 0; i < aufwaerm; i++) {
            begrenzt(schritt, klein);
            begrenzt(schritt, gross);
        }
        long[] tKlein = new long[paare];
        long[] tGross = new long[paare];
        for (int i = 0; i < paare; i++) {
            tKlein[i] = nanos(() -> begrenzt(schritt, klein));
            tGross[i] = nanos(() -> begrenzt(schritt, gross));
        }
        long mKlein = ms(median(tKlein));
        long mGross = ms(median(tGross));
        long grenze = 8 * 2 * Math.max(mKlein, UNTERGRENZE_MS);
        if (mGross > grenze) {
            fail(fall + ": Wachstum ueber der Grenze, t(n)=" + mGross + " ms, t(n/8)=" + mKlein + " ms, Grenze="
                    + grenze + " ms");
        }
    }

    // ------------------------------------------------------------------ Referenzlauf

    /** Wie {@link #nichtLangsamerAls(String, String, Function, Function, double, long, int, int)}, 2 und 5. */
    public static void nichtLangsamerAls(String fall, String text, Function<String, ?> referenz,
                                         Function<String, ?> kandidat, double faktor, long zuschlagMs) {
        nichtLangsamerAls(fall, text, referenz, kandidat, faktor, zuschlagMs, AUFWAERM, PAARE);
    }

    /**
     * {@code t(kandidat) <= faktor * t(referenz) + zuschlagMs}, Mediane aus abwechselnd gemessenen Laeufen
     * (zuerst Referenz, dann Kandidat).
     */
    public static void nichtLangsamerAls(String fall, String text, Function<String, ?> referenz,
                                         Function<String, ?> kandidat, double faktor, long zuschlagMs,
                                         int aufwaerm, int paare) {
        pruefeParameter(aufwaerm, paare);
        for (int i = 0; i < aufwaerm; i++) {
            begrenzt(referenz, text);
            begrenzt(kandidat, text);
        }
        long[] tRef = new long[paare];
        long[] tKand = new long[paare];
        for (int i = 0; i < paare; i++) {
            tRef[i] = nanos(() -> begrenzt(referenz, text));
            tKand[i] = nanos(() -> begrenzt(kandidat, text));
        }
        long mRef = ms(median(tRef));
        long mKand = ms(median(tKand));
        double grenze = faktor * mRef + zuschlagMs;
        if (mKand > grenze) {
            fail(fall + ": langsamer als der Referenzlauf, t=" + mKand + " ms, Referenz=" + mRef + " ms, Faktor="
                    + faktor + ", Zuschlag=" + zuschlagMs + " ms");
        }
    }

    /**
     * {@code t(schritt) <= faktor * t(Kalibrierung) + zuschlagMs}. Der Schritt laeuft in hoechstens
     * {@link #VERSUCHE} Versuchen, jeder Versuch zwischen zwei Messungen der Kalibrierung auf derselben Eingabe; der
     * Test besteht beim ersten Versuch innerhalb der Grenze (ein Lastspitzen-Ausreisser trifft nicht alle Versuche,
     * eine echte Verlangsamung trifft jeden). Gibt das Ergebnis des ersten Laufs zurueck, damit der Aufrufer es
     * weiter pruefen kann (der Schritt muss deterministisch sein). Ein Versuch statt fuenf Paaren und der groessere
     * der beiden Referenzwerte sind angenommene Abweichungen vom Plan (architektur.md, Nachtrag der Hauptsitzung zu
     * T-3); zur Empfindlichkeit siehe die Klassenbeschreibung.
     */
    public static <T> T gegenKalibrierung(String fall, String text, Function<String, T> schritt, double faktor,
                                          long zuschlagMs) {
        kalibrierung(text);
        T erstes = null;
        long beste = Long.MAX_VALUE;
        long refBeste = 0;
        for (int versuch = 0; versuch < VERSUCHE; versuch++) {
            long vor = kalibrierNanos(text);
            long t0 = System.nanoTime();
            T ergebnis = begrenzt(schritt, text);
            long t = System.nanoTime() - t0;
            long nach = kalibrierNanos(text);
            if (versuch == 0) {
                erstes = ergebnis;
            }
            long ref = Math.max(vor, nach);
            double grenzeMs = faktor * ms(ref) + zuschlagMs;
            if (ms(t) <= grenzeMs) {
                return erstes;
            }
            if (t < beste) {
                beste = t;
                refBeste = ref;
            }
        }
        fail(fall + ": langsamer als die Kalibrierung in allen " + VERSUCHE + " Versuchen, bester Lauf="
                + ms(beste) + " ms, Kalibrierung=" + ms(refBeste) + " ms, Faktor=" + faktor + ", Zuschlag="
                + zuschlagMs + " ms");
        return erstes;
    }

    /**
     * Das Verhaeltnis {@code t(schritt) / t(Kalibrierung)} als Median aus {@link #PAARE} abwechselnden Paaren nach
     * {@link #AUFWAERM} Aufwaermlaeufen. Dient der Messung der Faktoren ohne Last (nicht der Pruefung).
     */
    public static double verhaeltnis(String text, Function<String, ?> schritt) {
        for (int i = 0; i < AUFWAERM; i++) {
            kalibrierung(text);
            begrenzt(schritt, text);
        }
        long[] tKal = new long[PAARE];
        long[] tSchritt = new long[PAARE];
        for (int i = 0; i < PAARE; i++) {
            tKal[i] = nanos(() -> kalibrierung(text));
            tSchritt[i] = nanos(() -> begrenzt(schritt, text));
        }
        return (double) median(tSchritt) / Math.max(1, median(tKal));
    }

    /** Wie {@link #verhaeltnis(String, Function)}, aber {@code t(kandidat) / t(referenz)} mit einer Referenz. */
    public static double verhaeltnis(String text, Function<String, ?> referenz, Function<String, ?> kandidat) {
        for (int i = 0; i < AUFWAERM; i++) {
            begrenzt(referenz, text);
            begrenzt(kandidat, text);
        }
        long[] tRef = new long[PAARE];
        long[] tKand = new long[PAARE];
        for (int i = 0; i < PAARE; i++) {
            tRef[i] = nanos(() -> begrenzt(referenz, text));
            tKand[i] = nanos(() -> begrenzt(kandidat, text));
        }
        return (double) median(tKand) / Math.max(1, median(tRef));
    }
}
