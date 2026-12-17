package de.skillshield.io;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Eine Umsetzung von {@link Texterkennung} fuer Tests ohne Tesseract (datei-import-screenshots Kap. 10, N-93): Sie
 * liefert eine feste, einstellbare Ausgabe, kann sich verlangsamen oder haengen (mit Riegel, der das Ergebnis erst
 * nach der Meldung der Fassade frei gibt, AK-37) und kann die Ablehnungen M-21, M-24, M-25, M-27 oder einen
 * beliebigen Fehler werfen. Sie liegt im Testbaum von {@code skillshield-io} und ist ueber das Test-JAR fuer die
 * Tests der Oberflaeche nutzbar; kein Produktcode haengt von ihr ab. Sie merkt sich, wie oft und womit sie gerufen
 * wurde, und haelt dazu die Referenz auf das uebergebene Graubild (nicht eine Kopie), damit ein Test pruefen kann, ob
 * die Fassade es nach Gebrauch ueberschreibt (N-74). Die Texte der Tests stehen in den Tests; hier steht kein Text.
 */
public final class FesteTexterkennung implements Texterkennung {

    /** Die Sicherheit, die ein Wort in {@link #fest(String)} bekommt (sicher, ab 60). */
    public static final int SICHER = 95;
    /** Die Sicherheit eines unsicheren Wortes in {@link #mitAnteil(int, int)} (unter 60). */
    public static final int UNSICHER = 59;

    private enum Art { FEST, VERLANGSAMT, HAENGEND, ABLEHNEN, WERFEN }

    private final Art art;
    private final Ergebnis ergebnis;
    private final DateiAbgelehnt ablehnung;
    private final Throwable fehler;
    private final long millis;

    private final CountDownLatch begonnen = new CountDownLatch(1);
    private final CountDownLatch freigabe = new CountDownLatch(1);
    private final CountDownLatch beendet = new CountDownLatch(1);
    private final AtomicInteger aufrufe = new AtomicInteger();
    private final AtomicInteger geliefert = new AtomicInteger();
    private volatile byte[] letztesGrau;
    private volatile int letzteBreite;
    private volatile int letzteHoehe;
    private volatile long letzteFrist;

    private FesteTexterkennung(Art art, Ergebnis ergebnis, DateiAbgelehnt ablehnung, Throwable fehler, long millis) {
        this.art = art;
        this.ergebnis = ergebnis;
        this.ablehnung = ablehnung;
        this.fehler = fehler;
        this.millis = millis;
    }

    // ------------------------------------------------------------------------------------------------ Ausgaben

    /** Eine feste Ausgabe: jedes Wort des Textes ist sicher ({@link #SICHER}), die Zeile eines Wortes zaehlt ab 0. */
    public static FesteTexterkennung fest(String text) {
        return fest(text, SICHER);
    }

    /** Eine feste Ausgabe mit derselben Sicherheit fuer jedes Wort. */
    public static FesteTexterkennung fest(String text, int sicherheit) {
        List<int[]> w = woerter(text);
        int[] s = new int[w.size()];
        Arrays.fill(s, sicherheit);
        return mitWoertern(text, s, zeilen(w));
    }

    /** Eine feste Ausgabe mit einer Sicherheit je Wort des Textes (Woerter durch Leerraum getrennt). */
    public static FesteTexterkennung mitSicherheiten(String text, int... sicherheit) {
        List<int[]> w = woerter(text);
        if (w.size() != sicherheit.length) {
            throw new IllegalArgumentException("Zahl der Sicherheiten passt nicht zur Zahl der Woerter");
        }
        return mitWoertern(text, sicherheit, zeilen(w));
    }

    /** Eine feste Ausgabe mit allen Angaben je Wort; der Text kann dazu beliebig sein. */
    public static FesteTexterkennung mitWoertern(String text, int[] sicherheit, int[] zeile) {
        return new FesteTexterkennung(Art.FEST, new Ergebnis(text, sicherheit.clone(), zeile.clone()), null, null, 0);
    }

    /** Eine feste Ausgabe mit {@code woerter} Woertern (eines je Zeile), die ersten {@code unsicher} unsicher. */
    public static FesteTexterkennung mitAnteil(int woerter, int unsicher) {
        StringBuilder b = new StringBuilder();
        int[] s = new int[woerter];
        int[] z = new int[woerter];
        for (int i = 0; i < woerter; i++) {
            b.append(i == 0 ? "" : "\n").append("wort").append(i);
            s[i] = i < unsicher ? UNSICHER : SICHER;
            z[i] = i;
        }
        return mitWoertern(b.toString(), s, z);
    }

    /** Eine feste Ausgabe ohne ein Wort und ohne Text. */
    public static FesteTexterkennung leer() {
        return mitWoertern("", new int[0], new int[0]);
    }

    // ------------------------------------------------------------------------------------------------ Zeit

    /**
     * Wie {@link #fest(String)}, aber erst nach {@code millis} Millisekunden. Eine Unterbrechung beendet das Warten
     * mit M-21 (wie die echte Anbindung bei abgelaufener Frist).
     */
    public static FesteTexterkennung verlangsamt(String text, long millis) {
        FesteTexterkennung f = fest(text);
        return new FesteTexterkennung(Art.VERLANGSAMT, f.ergebnis, null, null, millis);
    }

    /**
     * Haengt, bis {@link #freigeben()} gerufen wird, und ignoriert Frist und Unterbrechung; danach liefert sie die
     * feste Ausgabe, auch wenn die Fassade laengst M-21 gemeldet hat (Ergebnis nach der Meldung, AK-37).
     */
    public static FesteTexterkennung haengend(String text) {
        FesteTexterkennung f = fest(text);
        return new FesteTexterkennung(Art.HAENGEND, f.ergebnis, null, null, 0);
    }

    // ------------------------------------------------------------------------------------------------ Fehler

    /** Wirft die Ablehnung (nur M-21, M-24, M-25, M-27 sind laut Schnittstelle erlaubt). */
    public static FesteTexterkennung lehntAb(DateiAbgelehnt ablehnung) {
        return new FesteTexterkennung(Art.ABLEHNEN, null, ablehnung, null, 0);
    }

    /** Die Texterkennung fehlt (M-24). */
    public static FesteTexterkennung fehlt() {
        return lehntAb(new DateiAbgelehnt(Ablehnung.TEXTERKENNUNG_FEHLT));
    }

    /** Ein Sprachmodell fehlt (M-25); {@code modell} ist 1 ({@code deu}), 2 ({@code eng}) oder 3 (beide). */
    public static FesteTexterkennung modellFehlt(int modell) {
        return lehntAb(new DateiAbgelehnt(Ablehnung.SPRACHMODELL_FEHLT, modell));
    }

    /** Die Erkennung ist defekt (M-27). */
    public static FesteTexterkennung defekt() {
        return lehntAb(new DateiAbgelehnt(Ablehnung.TEXTERKENNUNG_FEHLER));
    }

    /** Die Erkennung ist zu aufwendig (M-21). */
    public static FesteTexterkennung zuAufwendig() {
        return lehntAb(new DateiAbgelehnt(Ablehnung.ZU_AUFWENDIG));
    }

    /** Wirft einen Fehler oder eine Ausnahme, die die Schnittstelle nicht vorsieht. */
    public static FesteTexterkennung wirft(Throwable fehler) {
        return new FesteTexterkennung(Art.WERFEN, null, null, fehler, 0);
    }

    // ------------------------------------------------------------------------------------------------ Aufruf

    @Override
    public Ergebnis erkennen(byte[] grau, int breite, int hoehe, long fristNanos) throws DateiAbgelehnt {
        aufrufe.incrementAndGet();
        letztesGrau = grau;
        letzteBreite = breite;
        letzteHoehe = hoehe;
        letzteFrist = fristNanos;
        begonnen.countDown();
        try {
            return switch (art) {
                case FEST -> liefern();
                case VERLANGSAMT -> verlangsamt();
                case HAENGEND -> haengen();
                case ABLEHNEN -> throw ablehnung;
                default -> throw werfen();
            };
        } finally {
            beendet.countDown();
        }
    }

    private Ergebnis liefern() {
        geliefert.incrementAndGet();
        return new Ergebnis(ergebnis.text(), ergebnis.wortSicherheit().clone(), ergebnis.wortZeile().clone());
    }

    private Ergebnis verlangsamt() throws DateiAbgelehnt {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new DateiAbgelehnt(Ablehnung.ZU_AUFWENDIG);
        }
        return liefern();
    }

    private Ergebnis haengen() {
        boolean unterbrochen = false;
        while (true) {
            try {
                freigabe.await();
                break;
            } catch (InterruptedException e) {
                unterbrochen = true;
            }
        }
        if (unterbrochen) {
            Thread.currentThread().interrupt();
        }
        return liefern();
    }

    private RuntimeException werfen() {
        if (fehler instanceof Error e) {
            throw e;
        }
        return fehler instanceof RuntimeException r ? r : new IllegalStateException();
    }

    // ------------------------------------------------------------------------------------------------ Auskunft

    /** Wie oft {@link #erkennen} gerufen wurde. */
    public int aufrufe() {
        return aufrufe.get();
    }

    /** Wie oft ein Ergebnis geliefert wurde (auch nach der Meldung der Fassade). */
    public int geliefert() {
        return geliefert.get();
    }

    /** Die Referenz auf das zuletzt uebergebene Graubild (nicht eine Kopie), sonst {@code null}. */
    public byte[] letztesGrau() {
        return letztesGrau;
    }

    /** Die zuletzt uebergebene Breite. */
    public int letzteBreite() {
        return letzteBreite;
    }

    /** Die zuletzt uebergebene Hoehe. */
    public int letzteHoehe() {
        return letzteHoehe;
    }

    /** Die zuletzt uebergebene Frist in Nanosekunden. */
    public long letzteFristNanos() {
        return letzteFrist;
    }

    /** Wartet, bis die Erkennung begonnen hat; {@code true}, wenn sie in der Zeit begonnen hat. */
    public boolean warteAufBeginn(long maxMillis) throws InterruptedException {
        return begonnen.await(maxMillis, TimeUnit.MILLISECONDS);
    }

    /** Gibt eine haengende Erkennung frei. */
    public void freigeben() {
        freigabe.countDown();
    }

    /** Wartet, bis ein Aufruf zu Ende ist (Ergebnis oder Ausnahme); {@code true}, wenn er in der Zeit endete. */
    public boolean warteAufEnde(long maxMillis) throws InterruptedException {
        return beendet.await(maxMillis, TimeUnit.MILLISECONDS);
    }

    @Override
    public String toString() {
        return "FesteTexterkennung[" + art + ", aufrufe=" + aufrufe.get() + "]";
    }

    // ------------------------------------------------------------------------------------------------ Hilfen

    /** Anfang und Ende jedes Wortes (durch Leerraum getrennt) im Text, und die Zeile (Anzahl {@code \n} davor). */
    private static List<int[]> woerter(String text) {
        List<int[]> l = new ArrayList<>();
        int zeile = 0;
        int beginn = -1;
        for (int i = 0; i <= text.length(); i++) {
            boolean ende = i == text.length() || Character.isWhitespace(text.charAt(i))
                    || Character.isSpaceChar(text.charAt(i));
            if (!ende && beginn < 0) {
                beginn = i;
            } else if (ende && beginn >= 0) {
                l.add(new int[] {beginn, i, zeile});
                beginn = -1;
            }
            if (i < text.length() && text.charAt(i) == '\n') {
                zeile++;
            }
        }
        return l;
    }

    private static int[] zeilen(List<int[]> woerter) {
        int[] z = new int[woerter.size()];
        for (int i = 0; i < z.length; i++) {
            z[i] = woerter.get(i)[2];
        }
        return z;
    }
}
