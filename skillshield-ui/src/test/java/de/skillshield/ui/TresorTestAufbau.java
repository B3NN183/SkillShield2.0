package de.skillshield.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import de.skillshield.vault.Tresor;
import de.skillshield.vault.TresorErgebnis;
import de.skillshield.vault.TresorTestdaten;
import de.skillshield.vault.TresorTestdaten.SpeicherAblage;

/**
 * Tresoren fuer die Tests der Oberflaeche (tresor-grundlage T-6): alle fuenf Zustaende ueber die Speicher-Ablage aus
 * {@link TresorTestdaten} (vault-Test-JAR), mit der Testiterationszahl. Passwoerter, Marke und Ablage kommen nur von
 * dort; es entsteht nie eine Datei, und der echte Benutzerordner wird nie beruehrt.
 */
public final class TresorTestAufbau {

    /** Name des Eintrags "entsperrt mit Eintrag" (Plan 7.2). */
    public static final String EINTRAG = "probe";

    private TresorTestAufbau() {
    }

    /** Oeffnet einen Tresor auf der Ablage (Testiterationen). */
    public static Tresor oeffnen(SpeicherAblage ablage) {
        return Tresor.oeffnenMitIterationen(ablage::lesen, ablage::ersetzen, TresorTestdaten.TEST_ITERATIONEN);
    }

    /** Eine Ablage mit einem eingerichteten Tresor (Passwort A), der Tresor selbst ist danach gesperrt. */
    public static SpeicherAblage ablageMitTresor() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = oeffnen(ablage);
        assertEquals(TresorErgebnis.OK, tresor.einrichten(passwortA(), passwortA()));
        tresor.sperren();
        return ablage;
    }

    /**
     * Eine Ablage, die ein "zweites Programm" veraendern kann: Die Datei wird "von aussen" eingerichtet oder
     * geloescht; der Tresor dieser Welt liest durch einen Zaehler. Alles im Arbeitsspeicher.
     */
    public static final class Aussenwelt {
        private final SpeicherAblage ablage;
        private volatile boolean geloescht;
        private final java.util.concurrent.atomic.AtomicInteger lesungen =
                new java.util.concurrent.atomic.AtomicInteger();
        private final java.util.concurrent.atomic.AtomicInteger schreibungen =
                new java.util.concurrent.atomic.AtomicInteger();
        private final java.util.concurrent.atomic.AtomicInteger zugriffeAufEdt =
                new java.util.concurrent.atomic.AtomicInteger();

        /** @param ablage die zugrundeliegende Ablage (leer oder mit eingerichtetem Tresor) */
        public Aussenwelt(SpeicherAblage ablage) {
            this.ablage = ablage;
        }

        /** Ein Tresor, der die Datei dieser Welt liest (jede Lesung wird gezaehlt). */
        public Tresor tresor() {
            return Tresor.oeffnenMitIterationen(() -> {
                lesungen.incrementAndGet();
                merkeEdt();
                return geloescht ? java.util.Optional.empty() : ablage.lesen();
            }, inhalt -> {
                schreibungen.incrementAndGet();
                merkeEdt();
                ablage.ersetzen(inhalt);
            }, TresorTestdaten.TEST_ITERATIONEN);
        }

        private void merkeEdt() {
            if (javax.swing.SwingUtilities.isEventDispatchThread()) {
                zugriffeAufEdt.incrementAndGet();
            }
        }

        /** Zahl der Schreibungen durch den Tresor dieser Welt. */
        public int schreibungen() {
            return schreibungen.get();
        }

        /** Zahl der Lese- und Schreibzugriffe, die auf dem Ereignis-Thread liefen. */
        public int zugriffeAufEdt() {
            return zugriffeAufEdt.get();
        }

        /** Ein anderes Programm loescht die Datei. */
        public void loeschen() {
            geloescht = true;
        }

        /** Ein anderes Programm richtet einen Tresor (Passwort A) auf der leeren Ablage ein. */
        public void vonAussenEinrichten() {
            Tresor anderer = oeffnen(ablage);
            assertEquals(TresorErgebnis.OK, anderer.einrichten(passwortA(), passwortA()));
            anderer.sperren();
        }

        /** Zahl der Lesungen der Datei durch den Tresor dieser Welt. */
        public int lesungen() {
            return lesungen.get();
        }
    }

    /** Zustand KEIN_TRESOR: keine Datei. */
    public static Tresor keinTresor() {
        return oeffnen(new SpeicherAblage());
    }

    /** Zustand GESPERRT: Datei vorhanden, nicht entsperrt (Passwort A). */
    public static Tresor gesperrt() {
        return oeffnen(ablageMitTresor());
    }

    /** Zustand NICHT_LESBAR: eine Datei, die keine Tresordatei ist. */
    public static Tresor nichtLesbar() {
        return oeffnen(new SpeicherAblage(new byte[] {1, 2, 3}));
    }

    /** Zustand OHNE_TRESOR_FORTGEFAHREN: keine Datei, der Anwender hat fortgefahren. */
    public static Tresor ohneTresorFortgefahren() {
        Tresor tresor = keinTresor();
        tresor.ohneTresorFortfahren();
        return tresor;
    }

    /** Zustand ENTSPERRT ohne Eintraege (Passwort A). */
    public static Tresor entsperrtLeer() {
        Tresor tresor = oeffnen(new SpeicherAblage());
        assertEquals(TresorErgebnis.OK, tresor.einrichten(passwortA(), passwortA()));
        return tresor;
    }

    /** Zustand ENTSPERRT mit dem Eintrag {@link #EINTRAG} (Inhalt: die Marke). */
    public static Tresor entsperrtMitEintrag() {
        Tresor tresor = entsperrtLeer();
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben(EINTRAG, TresorTestdaten.MARKE.getBytes(
                java.nio.charset.StandardCharsets.UTF_8)));
        return tresor;
    }

    /** Frisches Testpasswort A (jede Handlung ueberschreibt ihre Felder). */
    public static char[] passwortA() {
        return TresorTestdaten.passwortA();
    }

    /** Frisches Testpasswort B. */
    public static char[] passwortB() {
        return TresorTestdaten.passwortB();
    }

    /** Frisches Testpasswort C. */
    public static char[] passwortC() {
        return TresorTestdaten.passwortC();
    }

    /** Ein zu kurzes Testpasswort. */
    public static char[] passwortZuKurz() {
        return TresorTestdaten.passwortZuKurz();
    }

    /** Ein zu langes Testpasswort. */
    public static char[] passwortZuLang() {
        return TresorTestdaten.passwortZuLang();
    }

    /** Ein Testpasswort mit Zeichen ab U+0300 (Umlaute und ein Zeichen ausserhalb der Grundebene). */
    public static char[] passwortUmlaute() {
        return TresorTestdaten.passwortUmlaute();
    }

    /**
     * Ob {@code text} das Passwort als Teilfolge enthaelt; vergleicht Zeichen fuer Zeichen, ohne aus dem Passwort
     * einen {@code String} zu bilden.
     */
    public static boolean enthaelt(CharSequence text, char[] passwort) {
        for (int start = 0; start + passwort.length <= text.length(); start++) {
            int i = 0;
            while (i < passwort.length && text.charAt(start + i) == passwort[i]) {
                i++;
            }
            if (i == passwort.length) {
                return true;
            }
        }
        return false;
    }

    /** Die Marke, die in keinem Text, keiner Meldung und keinem {@code toString()} vorkommen darf. */
    public static String marke() {
        return TresorTestdaten.MARKE;
    }
}
