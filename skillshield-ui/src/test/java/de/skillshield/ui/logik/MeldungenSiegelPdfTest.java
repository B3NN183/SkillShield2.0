package de.skillshield.ui.logik;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.Dateiformat;
import de.skillshield.io.Teilart;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Siegel der Meldungen M-19 bis M-22 und der PDF-Fassungen von M-4, M-7, M-10 und M-16 vor datei-import-screenshots
 * (T-1, Plan Kap. 10, AK-68, AK-60): je Meldung ein SHA-256 ueber den Text von {@code Texte.ablehnung} fuer jede
 * Teilart (keine und alle acht) und die Zahlen 0, 1 und 2, bei M-19 bis M-22 zusaetzlich mit der Quelle PDF, bei den
 * PDF-Fassungen mit der Quelle PDF. Eingefroren am Bezugsstand von T-1 (Stand c25be5c), vor jedem Produktcode des
 * Features; ab Abnahme von T-1 nicht mehr aendern. Erlaubte Aenderungen sind nur zwei: Im Text von M-19 steht der Satz
 * zwischen "(gescannt oder nur Bild)." und "Es wurde nichts geladen." als Platzhalter (der Wegsatz), und im Text von
 * M-22 steht die Quellenangabe am Satzanfang ("Eine PDF-Datei", spaeter "Eine PDF-Datei oder ein Bild") als
 * Platzhalter. Alles andere an diesen Texten, auch die Anker um die Platzhalter, bleibt wortgleich. Die Texte sind
 * feste Saetze ohne Inhalt; die Meldungen dieses Tests nennen nur Nummern. Die Siegel von M-1 bis M-18 stehen in
 * {@link MeldungenSiegelTest}.
 */
class MeldungenSiegelPdfTest {

    /** Meldungsschluessel zu {@code Zahl|SHA-256}. */
    static final Map<String, String> SOLL = new LinkedHashMap<>();

    /**
     * Die eingefrorenen Werte, gemessen am 15.12.2026 am Bezugsstand c25be5c. Die Pruefsummen sind in Achterbloecke
     * geteilt, getrennt durch {@code x} ({@link #h}), weil der Waechter fuer Ziffernketten
     * ({@code TestdatenSynthetischTest}) in einem Hexwert zufaellig auf neun Ziffern in Folge treffen kann; es sind
     * berechnete SHA-256-Werte, keine Nummern.
     */
    static {
        SOLL.put("M-19",
                h("54|87aa2x44018a46xc4650faax8453cafax546182f1xe3ca318bx1e08db47xbe9dc834xe59"));
        SOLL.put("M-20",
                h("54|856b9x9b5e4a87x530cc0f2xf9aad753xf9cd7c38x819ee17ax8f813720xcffadb1fx595"));
        SOLL.put("M-21",
                h("54|dfdffx36249a4axfd0f2898x895b48eex1c97f20dx861524fcx07f614eax149bf20cx48f"));
        SOLL.put("M-22",
                h("54|b27ffx80faae97xdbd1c4c0x5484d7dbx92d9c4c2x5b3e44e7x06d04edfx501290d5xbaa"));
        SOLL.put("PDF-M-4",
                h("27|99c88x4fbbe249x2510a996x70fbdc5cx38103323xc37da181x2f6b8003x2d64f527xaba"));
        SOLL.put("PDF-M-7",
                h("27|f232axa831adeex1809c0c3xf327c45bx8646b331x5d457df8x7bc61869x332a52bfx7b3"));
        SOLL.put("PDF-M-10",
                h("27|17391x2635a032xf4358b8ax70f30796x11f889c3x6c9826afxd6134300x9c502bb9xaab"));
        SOLL.put("PDF-M-16",
                h("27|de962x7719e39exc24a79a4xbbe1d364xf218be8ax85f1c776x35cff7c6x189df18dx7ea"));
    }

    /** Entfernt die Trenner {@code x}, mit denen die Werte im Quelltext in Achterbloecke geteilt sind. */
    private static String h(String geteilt) {
        return geteilt.replace("x", "");
    }

    /** Teilt einen Wert in Achterbloecke mit {@code x} dazwischen (Vorlage fuer {@link #SOLL}). */
    private static String geteilt(String wert) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < wert.length(); i++) {
            if (i > 0 && i % 8 == 0) {
                b.append('x');
            }
            b.append(wert.charAt(i));
        }
        return b.toString();
    }

    /** Setzt den Wegsatz von M-19 und die Quellenangabe von M-22 auf Platzhalter. */
    static String ohneVariablenTeil(Ablehnung grund, String text) {
        if (grund == Ablehnung.SEITEN_OHNE_TEXT) {
            return text.replaceFirst("(?<=\\(gescannt oder nur Bild\\)\\. ).*?(?= Es wurde nichts geladen\\.)",
                    "<WEGSATZ>");
        }
        if (grund == Ablehnung.PDF_NICHT_ZURUECK) {
            return text.replaceFirst("^Eine PDF-Datei( oder ein Bild)?(?= kann nicht)", "<QUELLE>");
        }
        return text;
    }

    private static List<Teilart> varianten() {
        List<Teilart> v = new ArrayList<>();
        v.add(null);
        v.addAll(List.of(Teilart.values()));
        return v;
    }

    /** Eine Zeile je Teilart, Zahl und Quelle; die Quelle {@code null} steht fuer den Aufruf ohne Format. */
    private static String siegel(Ablehnung grund, Dateiformat quelle, boolean mitOhneQuelle) {
        List<String> zeilen = new ArrayList<>();
        List<Dateiformat> quellen = new ArrayList<>();
        if (mitOhneQuelle) {
            quellen.add(null);
        }
        quellen.add(quelle);
        for (Dateiformat q : quellen) {
            for (Teilart t : varianten()) {
                for (int zahl = 0; zahl <= 2; zahl++) {
                    DateiAbgelehnt a = new DateiAbgelehnt(grund, t, zahl);
                    String text = q == null ? Texte.ablehnung(a) : Texte.ablehnung(a, q);
                    zeilen.add(q + "|" + t + "|" + zahl + "|" + ohneVariablenTeil(grund, text));
                }
            }
        }
        return zeilen.size() + "|" + DateiTestHilfe.sha256(String.join("\n", zeilen));
    }

    private static Map<String, String> berechne() {
        Map<String, String> ist = new LinkedHashMap<>();
        for (Ablehnung g : List.of(Ablehnung.SEITEN_OHNE_TEXT, Ablehnung.TEXT_UNLESBAR, Ablehnung.ZU_AUFWENDIG,
                Ablehnung.PDF_NICHT_ZURUECK)) {
            ist.put("M-" + g.nummer(), siegel(g, Dateiformat.PDF, true));
        }
        for (Ablehnung g : List.of(Ablehnung.ZU_GROSS, Ablehnung.UNGUELTIG, Ablehnung.ARCHIVGRENZEN,
                Ablehnung.ZIEL)) {
            ist.put("PDF-M-" + g.nummer(), siegel(g, Dateiformat.PDF, false));
        }
        return ist;
    }

    @Test
    void m19BisM22UndPdfFassungen_siegelSindUnveraendert() {
        Map<String, String> ist = berechne();
        List<String> ausgabe = new ArrayList<>();
        ist.forEach((k, v) -> {
            ausgabe.add("        SOLL.put(\"" + k + "\",");
            ausgabe.add("                h(\"" + geteilt(v) + "\"));");
        });
        DateiTestHilfe.schreibeMessung("meldungen-siegel-pdf-ist.txt", ausgabe);
        assertFalse(ist.isEmpty());
        assertEquals(SOLL.keySet(), ist.keySet(), "Meldungsschluessel");
        List<String> abweichungen = new ArrayList<>();
        SOLL.forEach((nr, soll) -> {
            if (!soll.equals(ist.get(nr))) {
                abweichungen.add(nr);
            }
        });
        assertEquals(List.of(), abweichungen, "Meldungen, deren Text sich geaendert hat (Schluessel)");
    }

    @Test
    void platzhalterSindImHeutigenTextGefunden() {
        String m19 = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.SEITEN_OHNE_TEXT, null, 3));
        assertTrue(ohneVariablenTeil(Ablehnung.SEITEN_OHNE_TEXT, m19).contains("<WEGSATZ>"), "M-19: Wegsatz");
        String m22 = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.PDF_NICHT_ZURUECK));
        assertTrue(ohneVariablenTeil(Ablehnung.PDF_NICHT_ZURUECK, m22).startsWith("<QUELLE> kann nicht"),
                "M-22: Quellenangabe");
    }
}
