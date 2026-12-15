package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;

import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.bild.BildFehlalarmKorpus.FehlalarmBild;
import de.skillshield.io.bild.BildLeckStellen.PixelStelle;
import de.skillshield.io.bild.BildPositivKorpus.Fassung;
import de.skillshield.io.bild.BildPositivKorpus.Marke;
import de.skillshield.io.bild.BildPositivKorpus.PositivBild;
import de.skillshield.io.bild.BilderOhneText.OhneText;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Siegel der gezeichneten Pruefbilder und Korpora (datei-import-screenshots T-4, Plan Kap. 10 und D-29): SHA-256
 * ueber die <b>Soll-Texte, Parameter und Marken</b>, nicht ueber die gezeichneten Bytes. Die gezeichneten Bytes
 * haengen von den Schriften und vom Betriebssystem des Rechners ab (D-29, R-9); sie stehen nur im Bericht der
 * Selbstpruefung ({@code BildKorpusSelbstpruefungTest}) zusammen mit Betriebssystem, JDK und Schriftabdruck. Je Gruppe
 * steht die Zahl der Zeilen und die Pruefsumme ueber alle Zeilen. Gruppen: {@code positiv} (44 Bilder: Soll-Text,
 * Marken mit Typ, Zeile und Text, Parameter der vier Fassungen), {@code fehlalarm} (48 Bilder: Soll-Text, Parameter,
 * Zahl der Woerter und der aussortierten Zeilen), {@code ohnetext} (20 Bilder: Art, Masse, Format; sie enthalten
 * keine Schrift), {@code referenz} (Fassungen A, B, C), {@code umlaut}, {@code tabelle}, {@code saetze}
 * (Korpussaetze und ihre Stoerfassungen je Korpus) und {@code leckpixel} (Pixel-Teil der Leckstellen: Nummer, Marke,
 * Erwartung, Soll-Text, Parameter). Das Siegel des Pruefstands aus T-3 ({@code BildPruefstandSiegelTest}) bleibt
 * unveraendert; dieser Test ist neu und ergaenzt es. Er darf nach der Abnahme von T-4 nicht mehr geaendert werden:
 * Ein anschlagendes Siegel heisst, dass sich ein Soll-Text, ein Parameter oder eine Marke veraendert hat (oder eine
 * Vorlage, ein Korpus des Kerns, die Zufallsfolge), und ist nur durch ausdrueckliche Freigabe des Nutzers loesbar.
 * Die Pruefsummen stehen in Achterbloecken, getrennt durch {@code x} ({@link #h}), weil der Waechter fuer
 * Ziffernketten in einem Hexwert zufaellig auf neun Ziffern treffen kann. Der Test berechnet alle Werte zweimal und
 * verlangt gleiche Ergebnisse; die Einzelzeilen schreibt er nach {@code target/datei-messung}.
 */
class BildKorpusSiegelTest {

    /** Gruppe zu {@code Anzahl|SHA-256}. */
    static final Map<String, String> SOLL = new LinkedHashMap<>();

    /** Die eingefrorenen Werte, gemessen am 15.12.2026 vor jedem Produktcode der Bildverarbeitung (T-4). */
    static {
        SOLL.put("positiv",
                h("44|44a24xfcbe508ex306ff4bexaf4854b4x31ad514dx06e555fbxe2b8cf1ax19263bfax4e1"));
        SOLL.put("fehlalarm",
                h("48|910e0x318ecfaexebdb3372xbfec47ecxb790226ex920e80f4xf50c49abxd5d4a36exa06"));
        SOLL.put("ohnetext",
                h("20|da623x153ccf08x46a4ed57xd8daff64xa18d54d1xff47d919xa53d1789xa372d3eex34a"));
        SOLL.put("referenz",
                h("3|b8c47fx2d1a10a0xe063986dx7f6de3fdx9ed202ddx75a36bb8x2cb4dc6cx02b4f0adx75"));
        SOLL.put("umlaut",
                h("3|1c7a1ax433adbf6x12690eaaxc6988527x0c39a618xb87e401fx84dabac5xa7a38db9x69"));
        SOLL.put("tabelle",
                h("1|a13ff0xc6ecb80dxced43aa9xd3e26aa8x0de46b3ex07d9ecf0xb8cb822dx6b9d4887x72"));
        SOLL.put("saetze",
                h("13|d3efcx8463036cxbd723a94x9a76b5c1x229c33c7xeb28de09x4f26f8caxb180ab8ax22f"));
        SOLL.put("leckpixel",
                h("10|202efx91b49a5bx021c7f42x5dab8f41x745fed16x2dcb93dbx31f75fd6xe72fdefcx2f6"));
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

    /** Die ersten zwei Felder einer Zeile (Nummer und Name, Fassung und Parameter, Quelle): nie eine Marke. */
    private static String kopf(String zeile) {
        int a = zeile.indexOf('|');
        int b = a < 0 ? -1 : zeile.indexOf('|', a + 1);
        return b < 0 ? (a < 0 ? "-" : zeile.substring(0, a)) : zeile.substring(0, b);
    }

    private static String gruppe(List<String> zeilen) {
        return zeilen.size() + "|" + DateiTestHilfe.sha256(String.join("\n", zeilen));
    }

    private static String sha(List<String> zeilen) {
        return DateiTestHilfe.sha256(String.join("\n", zeilen));
    }

    private static String paare(List<String[]> paare) {
        List<String> l = new ArrayList<>();
        for (String[] p : paare) {
            l.add(p[0] + "\t" + p[1]);
        }
        return DateiTestHilfe.sha256(String.join("\n", l));
    }

    /** Alle Zeilen je Gruppe. */
    private static Map<String, List<String>> zeilen() {
        Map<String, List<String>> m = new LinkedHashMap<>();
        List<String> positiv = new ArrayList<>();
        for (PositivBild b : BildPositivKorpus.alle()) {
            List<String> marken = new ArrayList<>();
            for (Marke k : b.marken()) {
                marken.add(k.typ() + "@" + k.zeile() + "=" + k.text());
            }
            List<String> fassungen = new ArrayList<>();
            for (Fassung f : Fassung.values()) {
                fassungen.add(f + ":" + b.parameter(f).kennung());
            }
            positiv.add(b.nr() + "|" + b.name() + "|" + b.art() + "|" + sha(b.zeilen()) + "|" + paare(b.paare()) + "|"
                    + String.join(";", marken) + "|" + String.join(";", fassungen));
        }
        m.put("positiv", positiv);
        List<String> fehlalarm = new ArrayList<>();
        for (FehlalarmBild b : BildFehlalarmKorpus.alle()) {
            fehlalarm.add(b.nr() + "|" + b.name() + "|" + b.art() + "|" + b.parameter().kennung() + "|" + b.woerter()
                    + "|" + b.verworfen() + "|" + sha(b.zeilen()) + "|" + paare(b.paare()));
        }
        m.put("fehlalarm", fehlalarm);
        List<String> ohne = new ArrayList<>();
        for (OhneText o : BilderOhneText.alle()) {
            ohne.add(o.nr() + "|" + o.kennung());
        }
        m.put("ohnetext", ohne);
        List<String> referenz = new ArrayList<>();
        for (ReferenzTicketBild.Fassung f : ReferenzTicketBild.Fassung.values()) {
            referenz.add(f + "|" + ReferenzTicketBild.parameter(f).kennung() + "|"
                    + sha(BildFehlalarmKorpus.soll(ReferenzTicketBild.paare(f))) + "|"
                    + paare(ReferenzTicketBild.paare(f)));
        }
        m.put("referenz", referenz);
        List<String> umlaut = new ArrayList<>();
        umlaut.add("deutsch|" + UmlautBilder.parameter().kennung() + "|" + sha(UmlautBilder.DEUTSCH));
        umlaut.add("englisch|" + UmlautBilder.parameter().kennung() + "|" + sha(UmlautBilder.ENGLISCH));
        umlaut.add("gesamt|" + UmlautBilder.parameter().kennung() + "|" + sha(UmlautBilder.beide()));
        m.put("umlaut", umlaut);
        List<String> tabelle = new ArrayList<>();
        tabelle.add("tabelle|" + TabellenBild.parameter().kennung() + "|" + sha(TabellenBild.zeilen()) + "|"
                + paare(TabellenBild.paare()));
        m.put("tabelle", tabelle);
        List<String> saetze = new ArrayList<>();
        for (BildKorpusSaetze.Korpus k : BildKorpusSaetze.alle()) {
            saetze.add(k.quelle() + "|" + k.ausgeschlossen() + "|" + k.saetze().size() + "|" + sha(k.saetze()) + "|"
                    + sha(k.stoer()));
        }
        m.put("saetze", saetze);
        List<String> leck = new ArrayList<>();
        for (PixelStelle p : BildLeckStellen.pixelStellen()) {
            BildLeckStellen.Stelle s = p.stelle();
            leck.add(s.nr() + "|" + s.name() + "|" + s.gruppe() + "|" + s.endung() + "|" + s.erwartung() + "|"
                    + s.marke() + "|" + p.parameter() + "|" + sha(p.sollZeilen()));
        }
        m.put("leckpixel", leck);
        return m;
    }

    @Test
    void siegelStehtUndIstDeterministisch() {
        Map<String, List<String>> eins = zeilen();
        Map<String, List<String>> zwei = zeilen();
        assertEquals(eins, zwei, "zwei Berechnungen hintereinander ergeben dieselben Soll-Werte");
        Map<String, String> ist = new LinkedHashMap<>();
        List<String> vorlage = new ArrayList<>();
        List<String> einzel = new ArrayList<>();
        for (Map.Entry<String, List<String>> e : eins.entrySet()) {
            String wert = gruppe(e.getValue());
            ist.put(e.getKey(), wert);
            vorlage.add("SOLL.put(\"" + e.getKey() + "\",\n        h(\"" + geteilt(wert) + "\"));");
            // Die Ist-Datei nennt keine Marken (darunter Beispielpasswoerter und -tokens): nur die ersten zwei Felder
            // der Zeile und die Pruefsumme der ganzen Zeile.
            e.getValue().forEach(z -> einzel.add(e.getKey() + ": " + kopf(z) + "|" + DateiTestHilfe.sha256(z)));
        }
        DateiTestHilfe.schreibeMessung("bild-korpus-siegel-soll-vorlage.txt", vorlage);
        DateiTestHilfe.schreibeMessung("bild-korpus-siegel-ist.txt", einzel);
        assertEquals(SOLL, ist, "Siegel der gezeichneten Pruefbilder (Vorlage: target/datei-messung)");
    }
}
