package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.bild.BildPositivKorpus.Fassung;
import de.skillshield.io.bild.GuetemessungLauf.Ergebnis;
import de.skillshield.io.bild.GuetemessungLauf.Umfang;
import de.skillshield.io.bild.OcrMessHilfe.Erkannt;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/**
 * [L] Die Aggregation der Messreihe ohne Tesseract (datei-import-screenshots T-5): Liefert die "Erkennung" genau den
 * Soll-Text jedes Bildes, muessen alle Kennzahlen ihre Idealwerte haben (alles wiedergefunden, keine Fehlalarme, keine
 * Zeichenfehler, alle Pflichtwerte ersetzt, alle Bilder ohne Text mit M-3). Das belegt Anteile, Zaehlung je Typ, "muss
 * stehen bleiben" und die Quoten am Ticket, ohne dass ein Wert von der Texterkennung abhaengt. Meldungen tragen nur
 * Namen von Kennzahlen, nie Text oder Fundwerte.
 */
class GuetemessungLaufTest {

    private static Ergebnis ideal() {
        return GuetemessungLauf.messe(GuetemessungReihe.GEWAEHLT, Umfang.KLEIN,
                b -> new Erkannt(b.soll(), "", 0, 0));
    }

    @Test
    void sollTextAlsErkannterText_ergibtDieIdealwerteAllerKennzahlen() {
        Ergebnis r = ideal();
        for (Fassung f : Fassung.values()) {
            String n = "wieder." + f.name().toLowerCase(Locale.ROOT);
            assertTrue(r.wert(n + ".marken") >= 30, n + ": Marken");
            assertEquals(r.wert(n + ".marken"), r.wert(n + ".gefunden"), n + ": alle gefunden");
            assertEquals(1.0, r.wert(n + ".anteil"), 0.0, n);
            assertEquals(1.0, r.wert(n + ".minTyp"), 0.0, n + ": jeder Typ");
            assertEquals(0.0, r.wert(n + ".cer"), 0.0, n + ": Zeichenfehler");
            assertEquals(0.0, r.wert(n + ".anderesTypKv"), 0.0, n);
            assertEquals(0.0, r.wert(n + ".lage.zeilenende"), 0.0, n + ": Soll-Text trennt nie");
        }
        assertEquals(0.0, r.wert("fa.funde"), 0.0);
        assertEquals(0.0, r.wert("fa.je1000"), 0.0);
        assertEquals(0.0, r.wert("fa.ablehnungM26"), 0.0);
        assertTrue(r.wert("fa.woerter") > 500);
        assertTrue(r.wert("muss.soll") > 20, "Eintraege der Liste kommen vor");
        assertEquals(r.wert("muss.soll"), r.wert("muss.gelesen"), 0.0, "alle richtig gelesen");
        assertEquals(0.0, r.wert("muss.erfasst"), 0.0, "kein Eintrag von einem Fund erfasst");
        assertEquals(r.wert("ohne.bilder"), r.wert("ohne.m3"), 0.0, "alle Bilder ohne Text mit M-3");
        assertEquals(0.0, r.wert("ohne.geladen"), 0.0);
        assertEquals(0.0, r.wert("umlaut.deutsch.cer") + r.wert("umlaut.englisch.cer")
                + r.wert("umlaut.gesamt.cer"), 0.0);
        assertEquals(1.0, r.wert("tabelle.streng"), 0.0);
        assertEquals(1.0, r.wert("tabelle.tolerant"), 0.0);
        for (String f : new String[] {"A", "B", "C"}) {
            for (String p : new String[] {"ohne", "mit"}) {
                String n = "ref." + f + "." + p;
                assertTrue(r.wert(n + ".pflicht") >= 11, n + ": Pflichtwerte");
                assertEquals(1.0, r.wert(n + ".ersetzt"), 0.0, n);
                assertEquals(0.0, r.wert(n + ".zusaetzlicheFunde"), 0.0, n);
                assertEquals(0.0, r.wert(n + ".zusaetzlicheFundeAehnlich"), 0.0, n);
            }
        }
        assertEquals(r.wert("zeit.bilder"), 8 * 4 + 8 + 7 + 3 + 1 + 3, 0.0, "54 Bilder der kleinen Auswahl");
    }

    @Test
    void nachtrag_lageZaehlerSindFuerJedenKorpusVorhanden() {
        Ergebnis r = ideal();
        for (String korpus : new String[] {"soll", "positiv", "fehlalarm", "ticket"}) {
            for (String z : new String[] {"kontextwoerter", "zeilenende", "folgezeileFund",
                "folgezeileNichtLeerFund"}) {
                assertTrue(r.werte().containsKey("lage." + korpus + "." + z), korpus + " " + z);
            }
        }
        for (String f : new String[] {"A", "B", "C"}) {
            assertTrue(r.werte().containsKey("lage.ticket." + f + ".zeilenende"), f);
        }
        assertTrue(r.zeilen().stream().anyMatch(z -> z.startsWith("Lage (KV-Kontextwort am Zeilenende)")));
        assertTrue(r.zeilen().stream().anyMatch(z -> z.contains("naechste nicht leere Folgezeile mit Fund")));
    }

    @Test
    void zeilenDerAnsicht_tragenKeinenSollTextDerPositivbilder() {
        Ergebnis r = ideal();
        for (BildPositivKorpus.PositivBild b : BildPositivKorpus.alle()) {
            for (String zeile : b.zeilen()) {
                for (String ansicht : r.zeilen()) {
                    assertTrue(zeile.length() < 12 || !ansicht.contains(zeile), "Soll-Text steht in der Ansicht");
                }
            }
        }
    }
}
