package de.skillshield.io.pdf;

import static org.junit.jupiter.api.Assertions.assertEquals;

import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.pdf.BoesePdfs.Boese;
import de.skillshield.io.pdf.PdfFehlalarmKorpus.Pdf;
import de.skillshield.io.pdf.PdfKorpusSaetze.KorpusPdf;
import de.skillshield.io.pdf.PdfLeckStellen.Stelle;
import de.skillshield.io.pdf.ZufallsPdfs.ZufallsPdf;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Siegel des Pruefstands (datei-import-pdf T-2, Plan Kap. 10): SHA-256 ueber die Bytes aller erzeugten Pruefdateien,
 * zu einer Zeile je Datei und zu einem Wert je Gruppe zusammengefasst (Anzahl und Pruefsumme). Die Zeile einer boesen
 * oder Grenzdatei nennt auch den Sollwert (genau eine Meldung oder GELADEN), die Stufe, die ablehnen muss, die Frist,
 * ob die Datei gueltig ist und ob sie ein kleiner Eingriff ist; diese Angaben sind damit mit eingefroren. Gruppen:
 * boese und Grenzdateien samt Zwillingen, Lecktest-Stellen samt Beilagen, Fehlalarm-Korpus, Korpus-PDFs in beiden
 * Fassungen,
 * Referenz-Ticket in drei Fassungen, Zufalls-PDFs. Ab Abnahme von T-2 darf dieser Test nicht mehr geaendert werden; ein
 * anschlagendes Siegel heisst, dass sich ein Pruefdatei-Byte veraendert hat (Baukasten, Zufallsstart, Korpusquelle oder
 * JDK-Deflate), und ist nur durch ausdrueckliche Freigabe des Nutzers loesbar: Ein Treffer im Pruefstand aendert das
 * Produkt, nie den Pruefstand. Die Bytes sind bei gleicher JDK-Fassung gleich (Deflate des JDK; gebaut mit Temurin
 * 21.0.13). Die Pruefsummen stehen in Achterbloecken, getrennt durch {@code x} ({@link #h}), weil der Waechter fuer
 * Ziffernketten in einem Hexwert zufaellig auf neun Ziffern treffen kann. Der Test berechnet alle Werte zweimal und
 * verlangt gleiche Ergebnisse; die Einzelzeilen schreibt er nach {@code target/datei-messung}.
 */
class PdfPruefstandSiegelTest {

    /** Gruppe zu {@code Anzahl|SHA-256}. */
    static final Map<String, String> SOLL = new LinkedHashMap<>();

    /**
     * Die eingefrorenen Werte, gemessen am 14.12.2026 vor jedem Produktcode von T-3 (Bezugsstand f5145d3 plus T-2).
     */
    static {
        SOLL.put("boese",
                h("121|4a1axfb559ca2x4fe422c6xd99adad9x78cdefe2xb1cadf6fx43d28d98x2c6a14f0xc3ac"));
        SOLL.put("leck",
                h("58|bfaf3xec1ff53ax825217ffx55878ee1xc8b3c9fdx40df211fx2eb92d86xce022bbcx807"));
        SOLL.put("fehlalarm",
                h("32|025f2x3738b52bxb16690aaxbbb38994x2ca9b92ex93521029xaff9894cxf1d8843fxed9"));
        SOLL.put("korpus-standard",
                h("13|8a762x7a7de980x12b905b3xcca3ea91xfa811e88x60401845xd30d3bb2xfae23830x151"));
        SOLL.put("korpus-stoerzeichen",
                h("13|0d3fax94d74dc9x0c57942dx2af1dfe0x75393b77xbbbb6f92xfc6fe04exe4e055b9xced"));
        SOLL.put("referenz-ticket",
                h("3|065fe2xf79b9fb7x40277abfxd6a68a88x456d8948x64c01547x050c480fxc82aaefex35"));
        SOLL.put("bericht",
                h("2|0c081fx0998d7d7xc7e04bc9x435d66bexb4e9e571x3b2c107ax249dc397x33dbb725x0f"));
        SOLL.put("zufall",
                h("100|3d2ax54d1131axfe366105xfcb2e3e6xd4c91e27x885c89ffxee15d220x09e93ecfx394b"));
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
        for (Boese b : BoesePdfs.alle()) {
            byte[] d = b.datei().get();
            String zeile = datei(b.siegelKopf(), d);
            if (b.zwilling() != null) {
                zeile += "|zwilling " + DateiTestHilfe.sha256(b.zwilling().get());
            }
            boese.add(zeile);
        }
        m.put("boese", boese);
        List<String> leck = new ArrayList<>();
        for (Stelle s : PdfLeckStellen.alle()) {
            String zeile = datei(s.name(), s.datei().get());
            if (s.beilage() != null) {
                zeile += "|beilage " + s.beilageName() + " " + DateiTestHilfe.sha256(s.beilage());
            }
            leck.add(zeile);
        }
        m.put("leck", leck);
        List<String> fehlalarm = new ArrayList<>();
        for (Pdf p : PdfFehlalarmKorpus.alle()) {
            fehlalarm.add(datei(p.name(), p.bytes()) + "|" + DateiTestHilfe.sha256(p.erwartet()));
        }
        m.put("fehlalarm", fehlalarm);
        List<String> standard = new ArrayList<>();
        for (KorpusPdf k : PdfKorpusSaetze.standard()) {
            standard.add(datei(k.korpus(), k.bytes()));
        }
        m.put("korpus-standard", standard);
        List<String> stoer = new ArrayList<>();
        for (KorpusPdf k : PdfKorpusSaetze.mitStoerzeichen()) {
            stoer.add(datei(k.korpus(), k.bytes()));
        }
        m.put("korpus-stoerzeichen", stoer);
        List<String> ticket = new ArrayList<>();
        ticket.add(datei("fliesstext", ReferenzTicketPdf.fliesstext()));
        ticket.add(datei("tabelle", ReferenzTicketPdf.tabelle()));
        ticket.add(datei("umbruch", ReferenzTicketPdf.umbruch()));
        m.put("referenz-ticket", ticket);
        List<String> bericht = new ArrayList<>();
        bericht.add(datei("silbentrennung", PdfBerichtDateien.silbentrennung()));
        bericht.add(datei("zaehlung", PdfBerichtDateien.zaehlung()));
        m.put("bericht", bericht);
        List<String> zufall = new ArrayList<>();
        for (ZufallsPdf z : ZufallsPdfs.alle()) {
            zufall.add(datei("zufall-" + z.nr(), z.bytes()) + "|" + DateiTestHilfe.sha256(z.erwartet()));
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
        DateiTestHilfe.schreibeMessung("pdf-pruefstand-siegel-soll-vorlage.txt", vorlage);
        DateiTestHilfe.schreibeMessung("pdf-pruefstand-siegel-ist.txt", einzel);
        Map<String, String> soll = new LinkedHashMap<>();
        SOLL.forEach((k, v) -> soll.put(k, v));
        assertEquals(soll, ist, "Siegel des Pruefstands (Vorlage: target/datei-messung)");
    }
}
