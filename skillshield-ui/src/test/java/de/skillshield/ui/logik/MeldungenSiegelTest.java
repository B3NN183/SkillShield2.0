package de.skillshield.ui.logik;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.Teilart;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Siegel der Meldungen M-1 bis M-18 vor datei-import-pdf (T-1, Plan Kap. 10, AK-58, AK-51): je Meldung ein SHA-256
 * ueber den Text von {@code Texte.ablehnung(DateiAbgelehnt)} fuer jede Teilart (keine und die sieben der Stufe 1)
 * und die Zahlen 0, 1 und 2. Eingefroren am Bezugsstand von T-1, vor jedem Produktcode des Features; ab Abnahme
 * von T-1 nicht mehr aendern. Die einzige erlaubte Aenderung ist die Endungsliste in M-1: Im Text von M-1 steht
 * sie als Platzhalter, und die Liste selbst muss bis auf die Eintraege {@code .pdf} und (seit datei-import-screenshots
 * T-10) {@code .png}, {@code .jpg} und {@code .jpeg} die alte sein. Neue
 * Aufzaehlungswerte ({@code Ablehnung} ab M-19, {@code Teilart} ab {@code FORMULARE_XFA}) sind nicht Teil des
 * Siegels; ihre Texte pruefen die Tests der Tasks, die sie einfuehren. Die Texte sind feste Saetze ohne Inhalt; die
 * Meldungen dieses Tests nennen nur Nummern.
 */
class MeldungenSiegelTest {

    /** Die Endungsliste von M-1 vor dem Feature. */
    static final String ALTE_ENDUNGEN = ".txt, .md, .log, .csv, .docx, .xlsx";

    /** Zahl der Meldungen der Stufe 1 (M-1 bis M-18) und der Teilarten der Stufe 1. */
    private static final int STUFE1_MELDUNGEN = 18;
    private static final int STUFE1_TEILARTEN = 7;

    /** Meldungsnummer zu {@code Zahlen|SHA-256}. */
    static final Map<Integer, String> SOLL = new LinkedHashMap<>();

    /**
     * Die eingefrorenen Werte, gemessen am 14.12.2026 am Bezugsstand 6d4186f. Die Pruefsummen sind in Achterbloecke
     * geteilt, getrennt durch {@code x} ({@link #h}), weil der Waechter fuer Ziffernketten
     * ({@code TestdatenSynthetischTest}) in einem Hexwert zufaellig auf neun Ziffern in Folge treffen kann; es sind
     * berechnete SHA-256-Werte, keine Nummern.
     */
    static {
        SOLL.put(1, h("24|42ef4x563ced28x89ae01b2x7bd8b6e8x78db3c65x8dd21306x331ef8c2xf3b262ffxe88"));
        SOLL.put(2, h("24|4aefaxd4a1a50bx61df069axae018610xdb2e1757x0be9a01fx7ec533c7x10a185faxc20"));
        SOLL.put(3, h("24|cf3fbx29fcb7ecx022512a4xeb8989e9xcfb4f04bx6ccd8174x07451b4bxab128d8exe06"));
        SOLL.put(4, h("24|5c0afx5bfc4ef6x77bda9fcx3d249c4bx907c6656x2c46fba9x861f82bax0a2c88aaxe29"));
        SOLL.put(5, h("24|911f9xf32781dex29e57be6xa7b00941x2ab1a003x1758f575x1f0f944dxc8fe716ax131"));
        SOLL.put(6, h("24|92a67x6a52c891x46ec4a73xbdce0d3fx8725756bxc7797116xe04f7958x3d4fbc96x883"));
        SOLL.put(7, h("24|ecdd3xf1560f7axcd0d4786x11c82e83x3cb8b562x0ee35b03x47a61d43xd974d412xcf1"));
        SOLL.put(8, h("24|5a3b4x187de55bx2e66edc3x22adb607xb148dd2excf06fe6dxbfae53efx8a89181exaa7"));
        SOLL.put(9, h("24|82176x36d37bc8xc5b5d2f0x693e1b93x579c080bxc6ac39cfx10f27c5fx1535d1cbx042"));
        SOLL.put(10, h("24|981b9x043cffb6xf53737d9xfaba0c0dx20e4fc9dxc7b61980x78427d21x7368ce2cxba0"));
        SOLL.put(11, h("24|3462ax31e796afx8fd89ddex9c71c5f2x3a683e29x6d55214ex584fa767x550e51dexccc"));
        SOLL.put(12, h("24|b7fc3x1ebd67e0x47c6aadfxb0c16df7x780cfe89x48da5fccx77389e83x44928058x445"));
        SOLL.put(13, h("24|a90e8xd1fcdbe7x164684b9x2c750d99xc23044b4xc239aafaxaa6fe418x28ad1b63x708"));
        SOLL.put(14, h("24|f4390xfe76e0fbx4836feecx870e32b5x22695974x32f4f350x4766df90x4126c1fax8ea"));
        SOLL.put(15, h("24|ca5a9xaab05dc2xae78f1f0xd9330981xabc5d0bdx50be0137xa3b4d8e4x0865aa58x736"));
        SOLL.put(16, h("24|bf342x014b55ffx77595dbexd73b6babxce250fc5xb184e24cxd6a3ad4ex3b90bc52x0c5"));
        SOLL.put(17, h("24|22a65x6bee1a73x77626c65x4d2622f9x7f865dc7xc67b82dfxdef915d9xe4e6bff5x007"));
        SOLL.put(18, h("24|d6e2fx9cb599b9xb40706b0xdee36ac7x7e3379e7x56167e6dxd5352473xa4555245xc58"));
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

    /** Erweitert durch datei-import-screenshots T-10 (Kap. 11 Nr. 6): zusaetzlich {@code .png, .jpg, .jpeg}. */
    private static String ohneNeueEndung(String liste) {
        return liste.replace(", .pdf", "").replace(".pdf, ", "").replace(", .png, .jpg, .jpeg", "");
    }

    private static Map<Integer, String> berechne() {
        Map<Integer, String> ist = new LinkedHashMap<>();
        Ablehnung[] gruende = Ablehnung.values();
        Teilart[] teilarten = Teilart.values();
        for (int g = 0; g < STUFE1_MELDUNGEN; g++) {
            List<String> zeilen = new ArrayList<>();
            List<Teilart> varianten = new ArrayList<>();
            varianten.add(null);
            for (int t = 0; t < STUFE1_TEILARTEN; t++) {
                varianten.add(teilarten[t]);
            }
            for (Teilart t : varianten) {
                for (int zahl = 0; zahl <= 2; zahl++) {
                    String text = Texte.ablehnung(new DateiAbgelehnt(gruende[g], t, zahl));
                    if (g == 0) {
                        text = text.replace(Texte.ERLAUBTE_ENDUNGEN, "<ENDUNGEN>");
                    }
                    zeilen.add(t + "|" + zahl + "|" + text);
                }
            }
            ist.put(g + 1, zeilen.size() + "|" + DateiTestHilfe.sha256(String.join("\n", zeilen)));
        }
        return ist;
    }

    @Test
    void endungslisteVonM1_istDieAlteHoechstensMitPdfUndBildern() {
        assertEquals(ALTE_ENDUNGEN, ohneNeueEndung(Texte.ERLAUBTE_ENDUNGEN),
                "M-1: nur die Endungsliste darf sich aendern, und nur um .pdf, .png, .jpg und .jpeg");
    }

    @Test
    void m1BisM18_siegelSindUnveraendert() {
        Map<Integer, String> ist = berechne();
        List<String> ausgabe = new ArrayList<>();
        ist.forEach((k, v) -> {
            ausgabe.add("        SOLL.put(" + k + ",");
            ausgabe.add("                h(\"" + geteilt(v) + "\"));");
        });
        DateiTestHilfe.schreibeMessung("meldungen-siegel-ist.txt", ausgabe);
        assertFalse(ist.isEmpty());
        assertEquals(SOLL.keySet(), ist.keySet(), "Meldungsnummern");
        List<Integer> abweichungen = new ArrayList<>();
        SOLL.forEach((nr, soll) -> {
            if (!soll.equals(ist.get(nr))) {
                abweichungen.add(nr);
            }
        });
        assertEquals(List.of(), abweichungen, "Meldungen, deren Text sich geaendert hat (Nummern)");
    }
}
