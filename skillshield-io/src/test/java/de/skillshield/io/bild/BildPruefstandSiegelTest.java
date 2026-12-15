package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;

import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.bild.BildLeckStellen.Stelle;
import de.skillshield.io.bild.BoeseBilder.Boese;
import de.skillshield.io.bild.ZufallsBilder.ZufallsBild;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Siegel des Pruefstands der Bilder aus Bytes (datei-import-screenshots T-3, Plan Kap. 10 und D-29): SHA-256 ueber die
 * Bytes aller erzeugten Pruefdateien, zu einer Zeile je Datei und zu einem Wert je Gruppe zusammengefasst (Anzahl und
 * Pruefsumme). Die Zeile einer boesen oder Grenzdatei nennt auch Gruppe, Endung, Sollwert (genau eine Meldung oder
 * GELADEN, bei der Zeitgrenze die zweite erlaubte), Stufe, Frist und ob die Datei selbst gueltig ist; diese Angaben
 * sind damit mit eingefroren, ebenso Marke, Erwartung und Endung der Leckstellen und Art und Vorlage der
 * Zufallsbilder. Gruppen: {@code boese} (alle Dateien der Gruppen Kopf bis Gueltig), {@code leck} (Metadaten-Teil der
 * Leckstellen), {@code zufall} (200 verfaelschte Dateien, Startzahl 20261215). Die gezeichneten Bilder (Text im Bild)
 * kommen in T-4 mit eigenen Gruppen; weil sie von Schrift und Betriebssystem abhaengen, werden dort die Soll-Texte,
 * Parameter und Marken gesiegelt, nicht die gezeichneten Bytes (D-29). Dieser Test darf nach der Abnahme von T-3 nicht
 * mehr geaendert werden: Ein anschlagendes Siegel heisst, dass sich ein Pruefdatei-Byte veraendert hat (Baukasten,
 * Zufallsstart oder JDK-Deflate), und ist nur durch ausdrueckliche Freigabe des Nutzers loesbar: Ein Treffer im
 * Pruefstand aendert das Produkt, nie den Pruefstand. Die Bytes sind bei gleicher JDK-Fassung gleich (Deflate des
 * JDK; gebaut mit Temurin 21.0.13). Die Pruefsummen stehen in Achterbloecken, getrennt durch {@code x} ({@link #h}),
 * weil der Waechter fuer Ziffernketten in einem Hexwert zufaellig auf neun Ziffern treffen kann. Der Test berechnet
 * alle Werte zweimal und verlangt gleiche Ergebnisse; die Einzelzeilen schreibt er nach {@code target/datei-messung}.
 */
class BildPruefstandSiegelTest {

    /** Gruppe zu {@code Anzahl|SHA-256}. */
    static final Map<String, String> SOLL = new LinkedHashMap<>();

    /**
     * Die eingefrorenen Werte, gemessen am 15.12.2026 vor jedem Produktcode der Bildverarbeitung (Bezugsstand f112bb7
     * plus T-3, Durchlaeufe 2 und 3: Gruppe boese auf 157 Dateien erweitert; leck und zufall unveraendert).
     */
    static {
        SOLL.put("boese",
                h("157|ce40x758da716x3fff42f3x4a2a33b8xdb18dd63x6c279c63xbb20274dxc363a18dx2ba4"));
        SOLL.put("leck",
                h("33|ae46ax8e290256x979c252dxbac72458xc4718125x30e492b9x33873f86xfa6b9910xed1"));
        SOLL.put("zufall",
                h("200|295dx3c916deex1fceca99x95b6ddc6x3b446566x16726db4x5087751dxb97bc6c9x48de"));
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

    private static String datei(String name, byte[] bytes) {
        return name + "|" + bytes.length + "|" + DateiTestHilfe.sha256(bytes);
    }

    private static String gruppe(List<String> zeilen) {
        return zeilen.size() + "|" + DateiTestHilfe.sha256(String.join("\n", zeilen));
    }

    /** Alle Zeilen je Gruppe. */
    private static Map<String, List<String>> zeilen() {
        Map<String, List<String>> m = new LinkedHashMap<>();
        List<String> boese = new ArrayList<>();
        for (Boese b : BoeseBilder.alle()) {
            boese.add(datei(b.siegelKopf(), b.datei().get()));
        }
        m.put("boese", boese);
        List<String> leck = new ArrayList<>();
        for (Stelle s : BildLeckStellen.alle()) {
            leck.add(datei(s.nr() + "|" + s.name() + "|" + s.gruppe() + "|" + s.endung() + "|" + s.erwartung() + "|"
                    + s.marke(), s.datei().get()));
        }
        m.put("leck", leck);
        List<String> zufall = new ArrayList<>();
        for (ZufallsBild z : ZufallsBilder.alle()) {
            zufall.add(datei("zufall-" + z.nr() + "|" + z.vorlage() + "|" + z.art() + "|" + z.endung(), z.bytes()));
        }
        m.put("zufall", zufall);
        return m;
    }

    @Test
    void siegelStehtUndIstDeterministisch() {
        Map<String, List<String>> eins = zeilen();
        Map<String, List<String>> zwei = zeilen();
        assertEquals(eins, zwei, "zwei Berechnungen hintereinander ergeben dieselben Bytes");
        Map<String, String> ist = new LinkedHashMap<>();
        List<String> vorlage = new ArrayList<>();
        List<String> einzel = new ArrayList<>();
        for (Map.Entry<String, List<String>> e : eins.entrySet()) {
            String wert = gruppe(e.getValue());
            ist.put(e.getKey(), wert);
            vorlage.add("SOLL.put(\"" + e.getKey() + "\",\n        h(\"" + geteilt(wert) + "\"));");
            e.getValue().forEach(z -> einzel.add(e.getKey() + ": " + z));
        }
        DateiTestHilfe.schreibeMessung("bild-pruefstand-siegel-soll-vorlage.txt", vorlage);
        DateiTestHilfe.schreibeMessung("bild-pruefstand-siegel-ist.txt", einzel);
        assertEquals(SOLL, ist, "Siegel des Pruefstands (Vorlage: target/datei-messung)");
    }
}
