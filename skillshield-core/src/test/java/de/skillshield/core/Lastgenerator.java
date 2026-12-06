package de.skillshield.core;

/**
 * Hilfsprozess fuer {@code LaufzeitUnterLastTest} (einsatzreife T-3, AK-5): lastet so viele Rechenfaeden aus, wie
 * Prozessorkerne angegeben sind, und beendet sich nach der angegebenen Zahl von Sekunden selbst. Er rechnet nur
 * (Gleitkommaschleifen), liest und schreibt keine Datei, hat keinen Netzwerk-Code und gibt als einzige Ausgabe die
 * Zeile {@code bereit <Zahl der Faeden>} aus, sobald alle Faeden laufen.
 *
 * <p>Aufruf: {@code java -cp <Testklassen> de.skillshield.core.Lastgenerator <Faeden> <Sekunden>}. Der Test beendet
 * den Prozess zusaetzlich am Ende selbst; endet die Test-JVM hart, schliesst die Leitung zur Standardeingabe des
 * Hilfsprozesses, und er beendet sich sofort (sonst gaelte die eigene Zeitgrenze).
 */
public final class Lastgenerator {

    /** Hoechste Zahl von Faeden (Schutz gegen einen Tippfehler im Aufruf). */
    static final int MAX_FAEDEN = 1024;
    /** Hoechste Laufzeit in Sekunden. */
    static final int MAX_SEKUNDEN = 3600;

    private static volatile double senke;

    private Lastgenerator() {
    }

    /** Rechnet bis zur Zeitgrenze; die Summe haelt die Schleife am Leben. */
    private static void rechne(long endeNanos) {
        double summe = 0;
        long i = 1;
        while (System.nanoTime() < endeNanos) {
            for (int k = 0; k < 100_000; k++) {
                summe += Math.sqrt(i) * Math.sin(i);
                i++;
            }
        }
        senke = summe;
    }

    /** Die zuletzt berechnete Summe (haelt die Schleife am Leben, damit sie nicht entfaellt). */
    static double letzteSumme() {
        return senke;
    }

    /** Liest eine ganze Zahl im Bereich; wirft bei anderem Inhalt {@code IllegalArgumentException} ohne den Wert. */
    static int zahl(String text, int min, int max) {
        try {
            int wert = Integer.parseInt(text);
            if (wert < min || wert > max) {
                throw new IllegalArgumentException("Zahl ausserhalb des erlaubten Bereichs");
            }
            return wert;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("keine ganze Zahl");
        }
    }

    /**
     * Beendet den Prozess, sobald die Standardeingabe das Ende meldet. Der Elternprozess haelt die Leitung offen;
     * stirbt er (auch hart), schliesst das Betriebssystem sie, und der Lastgenerator rechnet nicht bis zur
     * Zeitgrenze weiter. Es werden keine Eingaben ausgewertet.
     */
    private static void beendeBeiEndeDerStandardeingabe() {
        Thread waechter = new Thread(() -> {
            try {
                while (System.in.read() >= 0) {
                    // Eingaben werden verworfen
                }
            } catch (java.io.IOException e) {
                // gebrochene Leitung gilt wie das Ende
            }
            System.exit(0);
        }, "last-eingabe");
        waechter.setDaemon(true);
        waechter.start();
    }

    public static void main(String[] args) throws InterruptedException {
        if (args.length != 2) {
            throw new IllegalArgumentException("erwartet: <Faeden> <Sekunden>");
        }
        int faeden = zahl(args[0], 1, MAX_FAEDEN);
        int sekunden = zahl(args[1], 1, MAX_SEKUNDEN);
        long ende = System.nanoTime() + sekunden * 1_000_000_000L;
        Thread[] alle = new Thread[faeden];
        for (int i = 0; i < faeden; i++) {
            alle[i] = new Thread(() -> rechne(ende), "last-" + i);
            alle[i].setDaemon(true);
            alle[i].start();
        }
        beendeBeiEndeDerStandardeingabe();
        System.out.println("bereit " + faeden);
        System.out.flush();
        for (Thread t : alle) {
            t.join();
        }
    }
}
