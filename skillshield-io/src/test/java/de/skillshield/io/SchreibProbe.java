package de.skillshield.io;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Hauptklasse fuer die zweite JVM von {@link TresorSchreibstelleTest#bekannteGrenze_g15_nachHartemAbsturz} (nur
 * Testcode): Sie schreibt in den Ordner, den das erste Argument nennt, und haelt im Schreibfenster an, nachdem die
 * Zwischendatei vollstaendig geschrieben und gesichert ist, aber bevor sie verschoben wird. Dort gibt sie das Wort
 * {@code bereit} aus und wartet; der Test beendet den Prozess dann hart. Die Ausgabe nennt nie einen Pfad.
 */
public final class SchreibProbe {

    private SchreibProbe() {
    }

    /** Argumente: der Tresorordner und die Laenge des Inhalts. */
    public static void main(String[] args) throws IOException, InterruptedException {
        Path ordner = Path.of(args[0]);
        byte[] inhalt = new byte[Integer.parseInt(args[1])];
        for (int i = 0; i < inhalt.length; i++) {
            inhalt[i] = (byte) (13 * i + 5);
        }
        TresorSchreibstelle stelle = TresorSchreibstelle.mitHaken(schritt -> {
            if (schritt == TresorSchreibstelle.Schritt.ERSETZEN) {
                System.out.println("bereit");
                System.out.flush();
                try {
                    Thread.sleep(Long.MAX_VALUE);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }, versuch -> { });
        stelle.ersetzen(ordner, inhalt);
    }
}
