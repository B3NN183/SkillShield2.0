package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.bild.BildGueteLauf.Ausgang;
import de.skillshield.io.bild.BildGueteLauf.Produkt;
import de.skillshield.io.bild.BildPositivKorpus.Fassung;
import de.skillshield.io.bild.BildPositivKorpus.PositivBild;
import de.skillshield.io.bild.GuetemessungLauf.Ergebnis;
import de.skillshield.io.bild.GuetemessungLauf.Umfang;
import de.skillshield.io.bild.OcrMessHilfe.Erkannt;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * [T] Die Guetemessung mit dem Produkt (datei-import-screenshots T-13, N-146 Nr. 1; AK-17, AK-18, AK-71, AK-72): die
 * Pruefbilder aus T-5 werden als Datei ueber {@link BildDatei} mit der Texterkennung des Produkts gelesen und mit den
 * Zaehlregeln und Schwellen aus {@link GuetemessungAuswertung} ausgewertet ({@link BildGueteLauf}). Die Tests belegen
 * zweierlei: Die <b>erreichten</b> Vorgaben bleiben erreicht (Umlaute, Tabelle, Zeichenfehlerrate; AK-17, AK-18, AK-72;
 * eine verfehlte ist ein Halt, kein Anpassen). Die <b>verfehlten</b> Vorgaben aus T-5 sind bekannte Grenzen (G-121,
 * G-122): Die Tests halten fest, dass sie weiter verfehlt sind, und schreiben die gemessene Zahl in den Bericht; sie
 * erklaeren die Zahl nie fuer gut. Der normale Lauf misst eine kleine, feste Teilmenge, die volle Messung (alle 251
 * Bilder) nur mit {@code -Dskillshield.guete.voll=true}. Ohne Tesseract am festen Ort werden die Tests uebersprungen.
 * Die Berichte unter {@code target/datei-messung/t13} tragen nur Zahlen und feste Ursachen.
 *
 * <p><b>Was die Teilmenge im Build belegt und was nur der volle Lauf:</b> Die Teilmenge (54 von 251 Bildern, davon 8
 * je Fassung des Positivkorpus) belegt Zeichenfehlerrate sauber, Umlaute, Tabellenbild, Fehlalarme, die drei
 * Fassungen des Referenz-Tickets und dass die Vorgaben von G-121 und G-122 weiter verfehlt sind. Nur der volle Lauf
 * belegt die Halt-Regel gegen T-5 (Marken je Fassung), die JPEG-Vorgabe, das Wiederfinden je Fassung, die Zahlen von
 * G-122 (48 Marken, 13 Ablehnungen M-26) und G-121 fuer dunkel sowie 25 Megapixel (Laufzeit-Test).
 */
class BildGueteTest {

    // Die Vorgaben aus D-17 (AK-71 bis AK-73)
    private static final double VORGABE_SAUBER = 0.90;
    private static final double VORGABE_JE_TYP = 0.80;
    private static final double VORGABE_DUNKEL = 0.80;
    private static final double VORGABE_KLEIN = 0.70;
    private static final double VORGABE_JPEG = 0.70;
    private static final double VORGABE_ZEICHENFEHLER = 0.03;
    private static final double VORGABE_UMLAUT = 0.05;
    private static final double VORGABE_TABELLE = 0.90;
    private static final double VORGABE_TICKET_A = 0.90;
    private static final double VORGABE_TICKET_C = 0.80;

    // Die Vergleichswerte aus messung-t5.txt Abschnitt 5 (Anteile; nach T-5b unveraendert, N-54)
    private static final Map<String, Double> T5 = new TreeMap<>(Map.ofEntries(
            Map.entry("wieder.sauber.anteil", 147 / 200.0), Map.entry("wieder.dunkel.anteil", 131 / 200.0),
            Map.entry("wieder.klein.anteil", 58 / 200.0), Map.entry("wieder.jpeg75.anteil", 145 / 200.0),
            Map.entry("wieder.sauber.cer", 0.005), Map.entry("wieder.dunkel.cer", 0.009),
            Map.entry("wieder.jpeg75.cer", 0.006), Map.entry("wieder.klein.cer", 0.139),
            Map.entry("umlaut.gesamt.cer", 0.0), Map.entry("tabelle.streng", 1.0),
            Map.entry("ref.A.ohne.ersetzt", 9 / 11.0), Map.entry("ref.A.mit.ersetzt", 16 / 20.0),
            Map.entry("ref.C.ohne.ersetzt", 7 / 11.0), Map.entry("ref.C.mit.ersetzt", 14 / 20.0)));

    /** Die in T-5 wiedergefundenen Marken je Fassung, ohne klein (siehe {@link #pruefeFassungenGegenT5}). */
    private static final Map<String, Integer> T5_GEFUNDEN = Map.of("sauber", 147, "dunkel", 131, "jpeg75", 145);
    private static final int T5_GEFUNDEN_KLEIN = 58;
    /** G-122, gemessen mit dem Produkt (messung-t13.txt Abschnitt 11): wiedergefundene Marken der Fassung klein. */
    private static final int G122_GEFUNDEN = 48;
    /** G-122, gemessen mit dem Produkt (messung-t13.txt Abschnitt 11): Bilder der Fassung klein mit M-26 von 44. */
    private static final int G122_ABGELEHNT_M26 = 13;
    /** Wie viele Marken (oder Pflichtwerte) eine Fassung unter T-5 liegen darf, bevor die Halt-Regel greift. */
    private static final int TOLERANZ_MARKEN = 2;
    private static final int MIN_MARKEN_JE_FASSUNG = 30;
    private static final int MIN_WOERTER = 500;
    private static final int MIN_OHNE_BILDER = 5;

    @BeforeAll
    static void voraussetzung() {
        EchteErkennung.voraussetzung();
    }

    private static Ergebnis messung() {
        return BildGueteLauf.messe(BildGueteLauf.umfang());
    }

    // ------------------------------------------------------------------------------------------------ Messung

    @Test
    void messungMitDemProdukt_schreibtZahlenUndDenVergleichMitT5_ohneTextUndOhneFundwerte() throws Exception {
        Ergebnis r = messung();
        List<String> bericht = new ArrayList<>();
        bericht.add("Messung mit dem Produkt (BildDatei, TesseractAnbindung), Umfang " + r.umfang());
        bericht.add("Betriebssystem " + System.getProperty("os.name") + " " + System.getProperty("os.version")
                + ", JDK " + System.getProperty("java.vendor") + " " + System.getProperty("java.version"));
        bericht.add("Schriftabdruck " + PruefbildMaler.schriftabdruck());
        bericht.add("Ausgang des Produkts (alle bisher in diesem Lauf gelesenen Bilder): geladen "
                + BildGueteLauf.zahl(Ausgang.GELADEN) + ", M-3 "
                + BildGueteLauf.zahl(Ausgang.M3) + ", M-26 " + BildGueteLauf.zahl(Ausgang.M26)
                + ", M-7 bei JPEG (JFIF-Regel und andere) " + BildGueteLauf.zahl(Ausgang.M7_JPEG));
        bericht.addAll(vergleich(r));
        bericht.addAll(ablehnungenJeFassung());
        if (r.umfang() == Umfang.VOLL) {
            int klein = (int) r.wert("wieder.klein.gefunden");
            bericht.add("Halt-Regel (N-146 Nr. 14): Fassung klein " + klein + " Marken wiedergefunden, T-5 "
                    + T5_GEFUNDEN_KLEIN + ", Differenz " + (klein - T5_GEFUNDEN_KLEIN) + " Marken (Toleranz "
                    + TOLERANZ_MARKEN + "); die Ursache steht in den Zeilen zu M-26 je Fassung oben (die Messhilfen "
                    + "aus T-5 kannten die Ablehnung durch das Produkt nicht)");
        }
        bericht.addAll(r.zeilen());
        bericht.addAll(BildGueteLauf.werteZeilen(r));
        BildGueteLauf.bericht("produkt-" + r.umfang().name().toLowerCase(Locale.ROOT) + ".txt", bericht);

        for (Map.Entry<String, Double> w : r.werte().entrySet()) {
            assertFalse(w.getValue().isNaN(), w.getKey());
            assertTrue(w.getValue() >= 0, w.getKey());
        }
        String datei = Files.readString(BildGueteLauf.berichtPfad("produkt-"
                + r.umfang().name().toLowerCase(Locale.ROOT) + ".txt"));
        for (PositivBild b : BildPositivKorpus.alle()) {
            assertFalse(datei.contains(b.zeilen().get(0)), "kein Soll-Text im Bericht");
        }
        assertTrue(r.wert("fa.woerter") > MIN_WOERTER, "Fehlalarmkorpus gezaehlt");
        assertTrue(r.wert("ohne.bilder") >= MIN_OHNE_BILDER, "Bilder ohne Text gezaehlt");
        for (String f : List.of("sauber", "dunkel", "klein", "jpeg75")) {
            assertTrue(r.wert("wieder." + f + ".marken") >= MIN_MARKEN_JE_FASSUNG, f + ": Marken gemessen");
            assertTrue(r.wert("wieder." + f + ".anteil") > 0, f + ": nichts wiedergefunden, die Kette ist kaputt");
        }
    }

    /** Die Zeilen "Kennzahl, T-5, T-13, Differenz" (nur Zahlen; Prozent mit einer Stelle, nur zur Anzeige gerundet). */
    private static List<String> vergleich(Ergebnis r) {
        List<String> z = new ArrayList<>();
        z.add("Vergleich mit T-5 (Anteile in Prozent; T-5 ist die volle Messung, "
                + (r.umfang() == Umfang.VOLL ? "dieser Lauf auch" : "dieser Lauf nur eine Teilmenge") + ")");
        for (Map.Entry<String, Double> e : T5.entrySet()) {
            double neu = r.wert(e.getKey());
            z.add("  " + e.getKey() + ": T-5 " + BildGueteLauf.prozent(e.getValue()) + ", T-13 "
                    + BildGueteLauf.prozent(neu) + ", Differenz in Prozentpunkten "
                    + String.format(Locale.ROOT, "%+.1f", (neu - e.getValue()) * 100));
        }
        return z;
    }

    /**
     * Je Fassung des Positivkorpus: wie viele gelesene Bilder das Produkt mit M-26 ablehnt (die Messhilfen aus T-5
     * kennen diese Ablehnung nicht; eine abgelehnte Datei liefert keinen Text, ihre Marken gelten als nicht gefunden)
     * und die Zeichenfehlerrate nur der geladenen Bilder. Das ist die Ursache der Abweichung zu T-5 bei "klein".
     */
    private static List<String> ablehnungenJeFassung() {
        List<String> z = new ArrayList<>();
        z.add("Positivkorpus je Fassung: Bilder vom Produkt mit M-26 abgelehnt, Zeichenfehlerrate nur der geladenen "
                + "Bilder (die Zeichenfehlerrate oben zaehlt eine Ablehnung als Totalfehler)");
        for (Fassung f : Fassung.values()) {
            int gelesen = 0;
            int m26 = 0;
            double fehler = 0;
            double soll = 0;
            for (PositivBild b : BildPositivKorpus.alle()) {
                Optional<Produkt> p = BildGueteLauf.gelesen(GuetemessungLauf.positiv(b, f));
                if (p.isEmpty()) {
                    continue;
                }
                gelesen++;
                if (p.get().ausgang() == Ausgang.M26) {
                    m26++;
                } else if (p.get().ausgang() == Ausgang.GELADEN) {
                    fehler += GuetemessungAuswertung.zeichenfehler(b.zeilen(), p.get().text());
                    soll += GuetemessungAuswertung.sollZeichen(b.zeilen());
                }
            }
            z.add("  " + f + ": gelesene Bilder " + gelesen + ", mit M-26 abgelehnt " + m26
                    + ", Zeichenfehlerrate der geladenen Bilder "
                    + BildGueteLauf.prozent(soll == 0 ? 0 : fehler / soll) + " %");
        }
        return z;
    }

    // ------------------------------------------------------------------------------------------------ erreicht

    /** Die Vorgaben, die in T-5 erreicht waren und weiter erreicht bleiben muessen (N-146 Nr. 14: sonst Halt). */
    private static void pruefeErreichteVorgaben(Ergebnis r) {
        assertTrue(r.wert("wieder.sauber.cer") <= VORGABE_ZEICHENFEHLER, "AK-72: Zeichenfehlerrate sauber");
        for (String u : List.of("deutsch", "englisch", "gesamt")) {
            assertTrue(r.wert("umlaut." + u + ".cer") <= VORGABE_UMLAUT, "AK-17, AK-72: Umlaut-Bild " + u);
        }
        assertTrue(r.wert("tabelle.streng") >= VORGABE_TABELLE, "AK-18: Tabellenbild");
        if (r.umfang() == Umfang.VOLL) {
            assertTrue(r.wert("wieder.jpeg75.anteil") >= VORGABE_JPEG, "AK-71: JPEG 75");
        }
    }

    /**
     * Die zweite Halt-Regel (N-146 Nr. 14): Keine Fassung des Positivkorpus liegt mehr als zwei Marken unter dem Wert
     * von T-5. Sie gilt nur fuer die volle Messung (alle 44 Bilder) und hier fuer die Fassungen, die seit T-5 keine
     * Abweichung haben. Die Fassung klein liegt 10 Marken darunter (Ursache M-26-Ablehnungen des Produkts); die
     * Hauptsitzung hat das als sichere Richtung und nicht als Produktfehler bewertet. Sie hat ihre eigene Pruefung
     * mit der Zahl des Produkts: {@link #pruefeG122}.
     */
    private static void pruefeFassungenGegenT5(Ergebnis r) {
        if ((int) r.wert("wieder.sauber.bilder") != BildPositivKorpus.BILDER) {
            return;
        }
        for (Map.Entry<String, Integer> e : T5_GEFUNDEN.entrySet()) {
            assertTrue(r.wert("wieder." + e.getKey() + ".gefunden") >= e.getValue() - TOLERANZ_MARKEN,
                    "Halt: Fassung " + e.getKey() + " liegt mehr als " + TOLERANZ_MARKEN + " Marken unter T-5");
        }
    }

    @Test
    void erreichteVorgaben_bleibenErreicht_zeichenfehlerUmlauteTabelleUndJpeg_AK17_AK18_AK71_AK72() {
        Ergebnis r = messung();
        pruefeErreichteVorgaben(r);
        pruefeFassungenGegenT5(r);
    }

    @Test
    void gegenprobe_dieHaltRegelFuerFassungenSchlaegtAnEinerSchlechterenFassungAn() {
        Map<String, Double> gut = new TreeMap<>();
        gut.put("wieder.sauber.bilder", (double) BildPositivKorpus.BILDER);
        for (Map.Entry<String, Integer> e : T5_GEFUNDEN.entrySet()) {
            gut.put("wieder." + e.getKey() + ".gefunden", (double) e.getValue());
        }
        pruefeFassungenGegenT5(new Ergebnis(GuetemessungReihe.GEWAEHLT, Umfang.VOLL, gut, List.of()));
        Map<String, Double> schlecht = new TreeMap<>(gut);
        schlecht.put("wieder.dunkel.gefunden", (double) T5_GEFUNDEN.get("dunkel") - TOLERANZ_MARKEN - 1);
        assertThrows(AssertionError.class, () -> pruefeFassungenGegenT5(
                new Ergebnis(GuetemessungReihe.GEWAEHLT, Umfang.VOLL, schlecht, List.of())));
        Map<String, Double> grenze = new TreeMap<>(gut);
        grenze.put("wieder.dunkel.gefunden", (double) T5_GEFUNDEN.get("dunkel") - TOLERANZ_MARKEN);
        pruefeFassungenGegenT5(new Ergebnis(GuetemessungReihe.GEWAEHLT, Umfang.VOLL, grenze, List.of()));
    }

    @Test
    void gegenprobe_einLeererText_verfehltDieErreichtenVorgaben_derHaltSchlaegtAn() {
        Ergebnis leer = GuetemessungLauf.messe(GuetemessungReihe.GEWAEHLT, Umfang.KLEIN,
                b -> new Erkannt("", "", 0, 0));
        assertThrows(AssertionError.class, () -> pruefeErreichteVorgaben(leer));
    }

    // ------------------------------------------------------------------------------------------------ Grenzen

    @Test
    void bekannteGrenzeG121_wertartenWieHostPfadUrlDbdienstTokenWerdenOftNichtVollstaendigErkannt() {
        Ergebnis r = messung();
        // Die Zahlen stehen im Bericht (produkt-<umfang>.txt, Zeilen "Typ ..."); verfehlt bleibt jede der Vorgaben.
        assertTrue(r.wert("wieder.sauber.anteil") < VORGABE_SAUBER, "AK-71 sauber ist weiter verfehlt (G-121)");
        assertTrue(r.wert("wieder.sauber.minTyp") < VORGABE_JE_TYP, "AK-71 je Typ ist weiter verfehlt (G-121)");
        assertTrue(r.wert("ref.A.ohne.ersetzt") < VORGABE_TICKET_A, "AK-73 Ticket A ist weiter verfehlt (G-121)");
        assertTrue(r.wert("ref.C.ohne.ersetzt") < VORGABE_TICKET_C, "AK-73 Ticket C ist weiter verfehlt (G-121)");
        if (r.umfang() == Umfang.VOLL) {
            assertTrue(r.wert("wieder.dunkel.anteil") < VORGABE_DUNKEL, "AK-71 dunkel ist weiter verfehlt (G-121)");
        }
    }

    /** Wie viele Bilder der Fassung das Produkt mit M-26 ablehnt (nur schon gelesene Bilder zaehlen). */
    private static int m26(Fassung f) {
        int n = 0;
        for (PositivBild b : BildPositivKorpus.alle()) {
            Optional<Produkt> p = BildGueteLauf.gelesen(GuetemessungLauf.positiv(b, f));
            n += p.isPresent() && p.get().ausgang() == Ausgang.M26 ? 1 : 0;
        }
        return n;
    }

    /**
     * G-122 mit der Zahl des Produkts (Entscheidung der Hauptsitzung zu T-13): Die Vorgabe 70 % bleibt verfehlt, und
     * in der vollen Messung (alle 44 Bilder) werden mindestens die gemessenen Marken wiedergefunden (minus Toleranz)
     * und hoechstens die gemessene Zahl Bilder mit M-26 abgelehnt (plus Toleranz). Wer die Zahlen hebt oder senkt,
     * aendert Produkt oder Einstellung und muss G-122 neu fassen. In der Teilmenge des Builds (8 Bilder) gibt es keine
     * vergleichbare Zahl: dort gilt nur "Vorgabe verfehlt".
     */
    private static void pruefeG122(double anteil, int gefunden, int m26, boolean voll) {
        assertTrue(anteil < VORGABE_KLEIN, "AK-71 klein ist weiter verfehlt (G-122)");
        if (voll) {
            assertTrue(gefunden >= G122_GEFUNDEN - TOLERANZ_MARKEN,
                    "G-122: weniger Marken als gemessen, Grenze neu fassen (messung-t13.txt)");
            assertTrue(m26 <= G122_ABGELEHNT_M26 + TOLERANZ_MARKEN,
                    "G-122: mehr Ablehnungen M-26 als gemessen, Grenze neu fassen (messung-t13.txt)");
        }
    }

    @Test
    void bekannteGrenzeG122_kleineSchriftWirdNurZumTeilVollstaendigErkannt_ZahlDesProdukts() {
        Ergebnis r = messung();
        pruefeG122(r.wert("wieder.klein.anteil"), (int) r.wert("wieder.klein.gefunden"), m26(Fassung.KLEIN),
                r.umfang() == Umfang.VOLL);
    }

    @Test
    void gegenprobe_diePruefungVonG122SchlaegtBeiSchlechterenWertenAn() {
        pruefeG122(0.24, G122_GEFUNDEN, G122_ABGELEHNT_M26, true);
        pruefeG122(0.24, G122_GEFUNDEN - TOLERANZ_MARKEN, G122_ABGELEHNT_M26 + TOLERANZ_MARKEN, true);
        assertThrows(AssertionError.class,
                () -> pruefeG122(0.24, G122_GEFUNDEN - TOLERANZ_MARKEN - 1, G122_ABGELEHNT_M26, true));
        assertThrows(AssertionError.class,
                () -> pruefeG122(0.24, G122_GEFUNDEN, G122_ABGELEHNT_M26 + TOLERANZ_MARKEN + 1, true));
        assertThrows(AssertionError.class, () -> pruefeG122(VORGABE_KLEIN, G122_GEFUNDEN, G122_ABGELEHNT_M26, true));
        pruefeG122(0.24, 0, G122_ABGELEHNT_M26 + 100, false); // in der Teilmenge zaehlen die Zahlen nicht
    }

    // ------------------------------------------------------------------------------------------------ Zaehlung

    @Test
    void jedesGemesseneBildWurdeVomProduktGelesen_undJeUmfangGibtEsNurEineMessung() {
        Ergebnis a = messung();
        assertTrue(a == messung(), "je Umfang eine Messung");
        int gelesen = BildGueteLauf.zahl(Ausgang.GELADEN) + BildGueteLauf.zahl(Ausgang.M3)
                + BildGueteLauf.zahl(Ausgang.M26) + BildGueteLauf.zahl(Ausgang.M7_JPEG);
        assertTrue(gelesen >= (int) a.wert("zeit.bilder"), "jedes gemessene Bild wurde vom Produkt gelesen");
    }
}
