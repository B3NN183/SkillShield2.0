package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.FesteTexterkennung;
import de.skillshield.io.Texterkennung;
import de.skillshield.io.bild.BildLeckStellen.Erwartung;
import de.skillshield.io.bild.BildLeckStellen.Stelle;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Meldungen ohne Marke (datei-import-screenshots AK-41, AK-5 io, D-16; Kap. 8.3): Fuer jeden Ablehnungsgrund, den die
 * Fassade ausloesen kann, steht eine erfundene Marke im Bildtext, im Text einer Ausnahme der Texterkennung oder in den
 * Metadaten der Bilddatei; die Ablehnung traegt trotzdem nur den Wertnamen, keine Ursache, keinen Stapel mit Text und
 * keine unterdrueckte Ausnahme. Die Dateinamen und Ordnernamen gehoeren zur Fassade {@code Dateien} (T-10).
 */
class BildMeldungenOhneMarkeTest {

    private static final String MARKE = BildLeckStellen.marke(77);
    private static final String KERN = "lecktest-77";
    private static final int FUENFZEHN_WOERTER = 15;
    private static final int MINDESTENS_GELADEN = 25;

    /** Jeder Fall, der eine Ablehnung ausloest, mit einer Marke an der Stelle, die der Fall nennt. */
    private static Map<String, DateiAbgelehnt> faelle() {
        Map<String, DateiAbgelehnt> m = new LinkedHashMap<>();
        String unsicher = ("wort " + MARKE + " ").repeat(FUENFZEHN_WOERTER);
        m.put("M-26", abgelehnt(FesteTexterkennung.fest(unsicher, FesteTexterkennung.UNSICHER)));
        m.put("M-5", abgelehnt(FesteTexterkennung.fest(MARKE + "a".repeat(1_000_000))));
        m.put("M-3", abgelehnt(FesteTexterkennung.fest(Zeichen.WEICH + Zeichen.OHNE_BREITE + " " + Zeichen.FORMFEED)));
        for (Throwable f : List.of(new IllegalStateException(MARKE),
                new IllegalArgumentException(MARKE, new RuntimeException(MARKE)), new StackOverflowError(),
                new NullPointerException(MARKE))) {
            m.put("M-27 " + f.getClass().getSimpleName(), abgelehnt(FesteTexterkennung.wirft(f)));
        }
        m.put("M-27 defekt", abgelehnt(FesteTexterkennung.defekt()));
        m.put("M-24", abgelehnt(FesteTexterkennung.fehlt()));
        m.put("M-25", abgelehnt(FesteTexterkennung.modellFehlt(3)));
        m.put("M-21 Erkennung", abgelehnt(FesteTexterkennung.zuAufwendig()));
        m.put("M-21 Speicher", abgelehnt(FesteTexterkennung.wirft(new OutOfMemoryError())));
        Texterkennung kaputt = (g, b, h, f) -> null;
        m.put("M-27 Vertragsbruch null", abgelehnt(kaputt));
        m.put("M-7 Kopf", vorpruefung(BildBaukasten.l("GIF89a " + MARKE), Frist.ab(60_000_000_000L)));
        byte[] klein = BildBaukasten.Png.neu(BildDatei.MIN_KANTE - 1, BildDatei.MIN_KANTE, 0, 8).bytes();
        m.put("M-23", vorpruefung(klein, Frist.ab(60_000_000_000L)));
        m.put("M-21 Frist", vorpruefung(BildFassadeHilfe.png(), Frist.ab(0)));
        return m;
    }

    private static DateiAbgelehnt abgelehnt(Texterkennung t) {
        return assertThrows(DateiAbgelehnt.class, () -> BildFassadeHilfe.lesen(t));
    }

    private static DateiAbgelehnt vorpruefung(byte[] d, Frist frist) {
        return assertThrows(DateiAbgelehnt.class,
                () -> BildDatei.lesen(d, Kernbild.Art.PNG, FesteTexterkennung.fest(MARKE), frist));
    }

    @Test
    void jedeAblehnung_traegtNurDenWertnamen_keineUrsache_keinenStapelMitMarke() {
        for (Map.Entry<String, DateiAbgelehnt> f : faelle().entrySet()) {
            DateiAbgelehnt e = f.getValue();
            String was = f.getKey();
            assertEquals(e.grund().name(), e.getMessage(), was);
            assertEquals(DateiAbgelehnt.class.getName() + ": " + e.grund().name(), e.toString(), was);
            assertNull(e.getCause(), was);
            assertEquals(0, e.getSuppressed().length, was);
            assertTrue(e.teilart().isEmpty(), was);
            for (StackTraceElement s : e.getStackTrace()) {
                assertFalse(s.toString().contains(KERN), was + ": Stapel");
            }
            assertFalse(e.toString().contains(KERN), was);
        }
    }

    @Test
    void jederGrundDerMitBildernNeuIstOderNeuBelegtWird_wird_ausgeloest_mitDenRichtigenZahlen() {
        Map<String, DateiAbgelehnt> f = faelle();
        Set<Ablehnung> gruende = EnumSet.noneOf(Ablehnung.class);
        f.values().forEach(e -> gruende.add(e.grund()));
        assertEquals(EnumSet.of(Ablehnung.KEIN_TEXT, Ablehnung.ZU_LANG, Ablehnung.UNGUELTIG, Ablehnung.ZU_AUFWENDIG,
                Ablehnung.BILDMASSE, Ablehnung.TEXTERKENNUNG_FEHLT, Ablehnung.SPRACHMODELL_FEHLT,
                Ablehnung.NICHT_SICHER_LESBAR, Ablehnung.TEXTERKENNUNG_FEHLER), gruende);
        assertEquals(FUENFZEHN_WOERTER * 2, f.get("M-26").gesamt(), "Marke und Wort sind zwei Woerter je Satz");
        assertEquals(f.get("M-26").gesamt(), f.get("M-26").zahl(), "alle Woerter unsicher");
        assertEquals(3, f.get("M-25").zahl(), "das Modell bleibt eine Zahl");
    }

    @Test
    void jedeStelleDerMetadaten_istNichtInDerAusgabe_oderDieDateiIstMitNurDemWertnamenAbgelehnt() {
        int geladen = 0;
        int abgelehnt = 0;
        List<String> verstoesse = new ArrayList<>();
        for (Stelle s : BildLeckStellen.alle()) {
            byte[] d = s.datei().get();
            FesteTexterkennung t = FesteTexterkennung.fest("Beispieltext ohne Marke");
            try {
                BildDatei.Ergebnis e = BildDatei.lesen(d, DekodierHilfe.art(s.endung()), t,
                        BildFassadeHilfe.frist60());
                geladen++;
                if (s.erwartung() != Erwartung.NICHT_UEBERNOMMEN) {
                    verstoesse.add(s.name() + ": haette abgelehnt werden muessen");
                }
                String alles = e.text() + e + e.bericht();
                if (alles.contains(s.marke()) || alles.contains("lecktest-")) {
                    verstoesse.add(s.name() + ": Marke in der Ausgabe");
                }
            } catch (DateiAbgelehnt e) {
                abgelehnt++;
                if (s.erwartung() != Erwartung.ABGELEHNT) {
                    verstoesse.add(s.name() + ": unerwartet abgelehnt, M-" + e.grund().nummer());
                }
                assertEquals(e.grund().name(), e.getMessage(), s.name());
                assertNull(e.getCause(), s.name());
            }
        }
        assertEquals(List.of(), verstoesse);
        assertTrue(geladen >= MINDESTENS_GELADEN, "mindestens 25 Stellen geladen: " + geladen);
        assertEquals(1, abgelehnt, "genau die eine ungueltig gebaute Stelle (Nummer 32)");
    }
}
