package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Gegenproben zu {@link Laufzeitvergleich} (einsatzreife T-3, Plan 1.5 Punkt 5; AK-5): Ein kuenstlich quadratischer
 * Schritt scheitert am Wachstum, ein kuenstlich um den Faktor 3 verlangsamter linearer Schritt scheitert am
 * Referenzlauf und an der Kalibrierung, und derselbe Schritt ohne Verlangsamung besteht alle drei Pruefungen. Die
 * Schritte rechnen nur ueber synthetische Zeichen (kein Text, keine Funde). Die Meldungen nennen den Fall und Zahlen.
 */
class LaufzeitvergleichTest {

    /** Einfache lineare Eingabe der Groesse {@code k * 1000} Zeichen. */
    private static String eingabe(int k) {
        return "abcdefghij".repeat(k * 100);
    }

    /** Einmal linear ueber alle Zeichen mit {@code paesse} Durchgaengen (eine Pruefsumme, nicht wegzuoptimieren). */
    private static long linear(String t, int paesse) {
        long h = 7;
        for (int p = 0; p < paesse; p++) {
            for (int i = 0; i < t.length(); i++) {
                h = h * 131 + t.charAt(i);
            }
        }
        return h;
    }

    /** Quadratisch: ein Rechenschritt je Paar aus den ersten {@code Laenge / 16} Zeichen. */
    private static long quadratisch(String t) {
        long h = 7;
        int n = t.length() / 16;
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                h = h * 31 + (t.charAt(i) ^ t.charAt(j));
            }
        }
        return h;
    }

    @Test
    void wachstum_linearerSchritt_besteht() {
        assertDoesNotThrow(() -> Laufzeitvergleich.linear("linear", LaufzeitvergleichTest::eingabe, 480,
                t -> linear(t, 8)));
    }

    @Test
    void wachstum_quadratischerSchritt_scheitertMitFallIdUndZahlen() {
        AssertionError fehler = assertThrows(AssertionError.class, () -> Laufzeitvergleich.linear("quadratisch",
                LaufzeitvergleichTest::eingabe, 480, LaufzeitvergleichTest::quadratisch));
        String meldung = fehler.getMessage();
        assertTrue(meldung.startsWith("quadratisch: Wachstum"), "Meldung nennt den Fall");
        assertTrue(meldung.contains("t(n)=") && meldung.contains("t(n/8)=") && meldung.contains("Grenze="),
                "Meldung nennt die Zahlen");
    }

    @Test
    void referenzlauf_gleicherSchrittBesteht_dreifachVerlangsamterScheitert() {
        String text = "abcdefghij".repeat(100_000);
        Function<String, Object> referenz = t -> linear(t, 100);
        assertDoesNotThrow(() -> Laufzeitvergleich.nichtLangsamerAls("gleich", text, referenz, referenz, 1.25, 50));
        Function<String, Object> dreimal = t -> linear(t, 300);
        AssertionError fehler = assertThrows(AssertionError.class,
                () -> Laufzeitvergleich.nichtLangsamerAls("dreifach", text, referenz, dreimal, 1.25, 50));
        assertTrue(fehler.getMessage().startsWith("dreifach: langsamer als der Referenzlauf"), "Meldung");
    }

    @Test
    void kalibrierung_schrittImSolltempoBesteht_dreifachVerlangsamterScheitert() {
        String text = "abcdefghij".repeat(100_000);
        // Der Schritt ist die Kalibrierung selbst, fuenfmal: Verhaeltnis etwa 5; Faktor 10 = zweimal das Verhaeltnis
        Function<String, Object> fuenfmal = t -> {
            long h = 0;
            for (int i = 0; i < 5; i++) {
                h += Laufzeitvergleich.kalibrierung(t);
            }
            return h;
        };
        Object ergebnis = Laufzeitvergleich.gegenKalibrierung("sollzeit", text, fuenfmal, 10, 0);
        assertNotNull(ergebnis, "Ergebnis des ersten Laufs wird zurueckgegeben");
        Function<String, Object> fuenfzehnmal = t -> {
            long h = 0;
            for (int i = 0; i < 15; i++) {
                h += Laufzeitvergleich.kalibrierung(t);
            }
            return h;
        };
        AssertionError fehler = assertThrows(AssertionError.class,
                () -> Laufzeitvergleich.gegenKalibrierung("dreifach", text, fuenfzehnmal, 10, 0));
        assertTrue(fehler.getMessage().startsWith("dreifach: langsamer als die Kalibrierung in allen 3 Versuchen"),
                "Meldung");
    }

    @Test
    void kalibrierung_liefertDasErgebnisDesErstenLaufsUndIstDeterministisch() {
        String text = "abc".repeat(1000);
        assertEquals(Laufzeitvergleich.kalibrierung(text), Laufzeitvergleich.kalibrierung(text));
        assertEquals(Laufzeitvergleich.kalibrierung(text), Laufzeitvergleich.letztesErgebnis());
        assertEquals(Laufzeitvergleich.kalibrierung(text),
                Laufzeitvergleich.gegenKalibrierung("deterministisch", text, Laufzeitvergleich::kalibrierung, 1000,
                        1000));
    }

    @Test
    void verhaeltnis_einSchrittMitFuenffacherKalibrierungLiegtBeiEtwaFuenf() {
        String text = "abcdefghij".repeat(100_000);
        double v = Laufzeitvergleich.verhaeltnis(text, t -> {
            long h = 0;
            for (int i = 0; i < 5; i++) {
                h += Laufzeitvergleich.kalibrierung(t);
            }
            return h;
        });
        assertTrue(v > 2.5 && v < 10, "Verhaeltnis ausserhalb des Erwarteten: " + v);
        double gleich = Laufzeitvergleich.verhaeltnis(text, Laufzeitvergleich::kalibrierung,
                Laufzeitvergleich::kalibrierung);
        assertTrue(gleich > 0.5 && gleich < 2, "gleicher Schritt gegen sich selbst: " + gleich);
    }

    @Test
    void parameter_ungueltigeWerteWerdenAbgelehnt() {
        assertThrows(IllegalArgumentException.class,
                () -> Laufzeitvergleich.linear("x", LaufzeitvergleichTest::eingabe, 800, t -> 1, -1, 3));
        assertThrows(IllegalArgumentException.class,
                () -> Laufzeitvergleich.linear("x", LaufzeitvergleichTest::eingabe, 800, t -> 1, 1, 0));
        assertThrows(IllegalArgumentException.class,
                () -> Laufzeitvergleich.linear("x", LaufzeitvergleichTest::eingabe, 4, t -> 1, 1, 3));
        assertThrows(IllegalArgumentException.class,
                () -> Laufzeitvergleich.nichtLangsamerAls("x", "t", t -> 1, t -> 1, 1.25, 50, 1, 0));
    }

    @Test
    void konstanten_sindDasAufgerundeteZweifacheDerDokumentiertenMedianwerte() {
        // Die Medianwerte stehen im Javadoc der Konstanten; wer einen Faktor aendert, muss die Messung neu fuehren
        pruefeFaktor("K_PFAD_ERKENNER", Laufzeitvergleich.K_PFAD_ERKENNER, 17.45);
        pruefeFaktor("K_PFAD_SCANNER", Laufzeitvergleich.K_PFAD_SCANNER, 31.85);
        pruefeFaktor("K_PSEUDO", Laufzeitvergleich.K_PSEUDO, 0.074);
        pruefeFaktor("K_RESTORE", Laufzeitvergleich.K_RESTORE, 0.053);
        pruefeFaktor("K_MIT_BEGRIFFEN", Laufzeitvergleich.K_MIT_BEGRIFFEN, 0.996);
    }

    /** Der Faktor ist mindestens das Zweifache des Medians und hoechstens 0,1 darueber (Aufrundung). */
    private static void pruefeFaktor(String name, double faktor, double median) {
        assertTrue(faktor >= 2 * median, name + " liegt unter dem Zweifachen des Medians");
        assertTrue(faktor <= 2 * median + 0.1, name + " liegt mehr als die Rundung ueber dem Zweifachen des Medians");
    }

    @Test
    void lastgenerator_pruefteSeineArgumente() {
        assertEquals(4, Lastgenerator.zahl("4", 1, 1024));
        for (String falsch : new String[] {"0", "-1", "1025", "abc", ""}) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> Lastgenerator.zahl(falsch, 1, 1024));
            assertFalse(e.getMessage().contains("abc"), "Meldung enthaelt den Wert nicht");
        }
        assertThrows(IllegalArgumentException.class, () -> Lastgenerator.main(new String[] {"2"}));
        assertEquals(0.0, Lastgenerator.letzteSumme(), "in diesem Prozess hat kein Lastfaden gerechnet");
    }
}
