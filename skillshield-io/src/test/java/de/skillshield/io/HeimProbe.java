package de.skillshield.io;

/**
 * Hauptklasse fuer die zweite JVM der Messung V-2 (tresor-grundlage T-1, nur Testcode): Sie gibt ausschliesslich den
 * Wert der Systemeigenschaft {@code user.home} aus, ohne Zeilenumbruch, und schreibt nichts auf die Platte. Gestartet
 * wird sie von {@link TresorPlattformMessungTest} mit umgelenktem Temp-Ordner und ohne Perf-Daten.
 */
public final class HeimProbe {

    private HeimProbe() {
    }

    /** Gibt {@code user.home} aus. */
    public static void main(String[] args) {
        System.out.print(System.getProperty("user.home"));
        System.out.flush();
    }
}
