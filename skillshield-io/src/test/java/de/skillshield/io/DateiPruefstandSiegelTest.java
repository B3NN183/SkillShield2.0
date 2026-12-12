package de.skillshield.io;

import static org.junit.jupiter.api.Assertions.assertEquals;

import de.skillshield.io.office.BoeseArchive;
import de.skillshield.io.office.Grenzfaelle;
import de.skillshield.io.office.LeckStellen;
import de.skillshield.io.office.OfficeFehlalarmKorpus;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Siegel des Pruefstands von datei-import-stufe1 (T-1, Plan Kap. 8 "Pruefstand vor der Logik"): SHA-256 ueber die
 * erzeugten Bytes aller Pruefstand-Dateien, je Gruppe zu einem Wert zusammengefasst (Anzahl und SHA-256 ueber die
 * Zeilen {@code Kennung|Laenge|SHA-256}). Ab Abnahme von T-1 ist der Pruefstand eingefroren: Ein Treffer im Pruefstand
 * aendert das Produkt, nie den Pruefstand; ein Siegel, das anschlaegt, heisst, dass ein Baustein veraendert wurde.
 * Die Bytes sind bei gleicher JDK-Fassung gleich (das Deflate des JDK ist bei gleicher Eingabe deterministisch; gebaut
 * mit Temurin 21.0.13). Die Einzelsiegel schreibt der Test nach {@code target/datei-messung/pruefstand-siegel-ist.txt}.
 * Alle Daten sind erfunden; Meldungen nennen nur Gruppen.
 */
class DateiPruefstandSiegelTest {

    /** Gruppe zu {@code Anzahl|SHA-256}. */
    static final Map<String, String> SOLL = Map.of(
            "lecktest", "53|40701ffd7a928375e8bc921b2114" + "12339eb781c8a05b0501aaa7e8e9b7570227",
            "fehlalarm", "40|4705fad6b59b2604fa597ac57d54efb8a5236801b2bb78601ca11988f96d1484",
            "zufall", "600|5a9b08e35c1c2922d2d9e921eb19ab86acb3f1bed5ae302b145eff7359cba4e0",
            "textmatrix", "40|68a49a74d9a19ad768a7fac5773e803abd27a5c217c2dcaeb64d40a165d015f2",
            "boese", "33|fe60c3b364175bfe28c866645db64d3dfd7213b2f3531c5cc92b0957651dbc0b",
            "grenzen-text", "8|e387b3e1f67848063dea22b31aabbe67b98260da2b3eb63465fee3bf81103413",
            "grenzen-office", "14|3c0aa2a97a12a625afb4e31736a7acf9dce8c60fd9e95c61f78e1b9146fc6b0f");

    private static String zeile(String id, byte[] bytes) {
        return id + "|" + bytes.length + "|" + DateiTestHilfe.sha256(bytes);
    }

    private static String gruppe(List<String> zeilen) {
        return zeilen.size() + "|" + DateiTestHilfe.sha256(String.join("\n", zeilen));
    }

    private static Map<String, List<String>> einzelzeilen() {
        Map<String, List<String>> g = new LinkedHashMap<>();
        List<String> leck = new ArrayList<>();
        int nr = 0;
        for (LeckStellen.Stelle s : LeckStellen.alle()) {
            nr++;
            leck.add(zeile(s.id(), s.bau().apply(LeckStellen.marke(nr))));
        }
        g.put("lecktest", leck);
        List<String> fehl = new ArrayList<>();
        OfficeFehlalarmKorpus.alle().forEach(d -> fehl.add(zeile(d.id(), d.bytes())));
        g.put("fehlalarm", fehl);
        List<String> zufall = new ArrayList<>();
        Zufallsdateien.alle().forEach(d -> zufall.add(zeile(d.format() + "-" + d.nr(), d.bytes())));
        g.put("zufall", zufall);
        List<String> text = new ArrayList<>();
        Textdateien.matrix().forEach(f -> text.add(zeile(f.id(), f.bytes())));
        Textdateien.ablehnungen().forEach(f -> text.add(zeile(f.id(), f.bytes())));
        text.add(zeile(Textdateien.nurWindows1252().id(), Textdateien.nurWindows1252().bytes()));
        g.put("textmatrix", text);
        List<String> boese = new ArrayList<>();
        boese.add(zeile("kontrolle", BoeseArchive.kontrolleBytes()));
        BoeseArchive.alle().forEach(f -> boese.add(zeile(f.id(), f.bytes())));
        g.put("boese", boese);
        List<String> gt = new ArrayList<>();
        Grenzfaelle.text().forEach(f -> gt.add(zeile(f.id(), f.bytes())));
        g.put("grenzen-text", gt);
        List<String> go = new ArrayList<>();
        Grenzfaelle.office().forEach(f -> go.add(zeile(f.id(), f.bytes())));
        g.put("grenzen-office", go);
        return g;
    }

    @Test
    void pruefstand_siegelStehen() {
        Map<String, List<String>> einzel = einzelzeilen();
        Map<String, String> ist = new LinkedHashMap<>();
        List<String> ausgabe = new ArrayList<>();
        einzel.forEach((name, zeilen) -> {
            ist.put(name, gruppe(zeilen));
            ausgabe.add("# " + name + " " + gruppe(zeilen));
            ausgabe.addAll(zeilen);
        });
        DateiTestHilfe.schreibeMessung("pruefstand-siegel-ist.txt", ausgabe);
        assertEquals(SOLL.keySet(), ist.keySet(), "Gruppen");
        List<String> abweichungen = new ArrayList<>();
        SOLL.forEach((name, soll) -> {
            if (!soll.equals(ist.get(name))) {
                abweichungen.add(name);
            }
        });
        assertEquals(List.of(), abweichungen, "abweichende Gruppen");
    }
}
