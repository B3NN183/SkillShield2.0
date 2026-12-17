package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.bild.BildFehlalarmKorpus.FehlalarmBild;
import de.skillshield.io.bild.BildLeckStellen.PixelStelle;
import de.skillshield.io.bild.BildPositivKorpus.Fassung;
import de.skillshield.io.bild.BildPositivKorpus.PositivBild;
import de.skillshield.io.bild.BilderOhneText.OhneText;
import de.skillshield.io.bild.PruefbildMaler.Gezeichnet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Alle gezeichneten Pruefbilder aus T-4 (datei-import-screenshots T-7, N-67 Nr. 2): jedes wird von der Vorpruefung
 * angenommen, der Leser des JDK liefert aus den Kernbytes dieselben Grauwerte wie aus der Originaldatei, und die Masse
 * stimmen mit denen des Zeichnens ueberein. Der Test zaehlt auch, wie viele JPEG-Dateien an der JFIF-Regel von N-63
 * scheitern (Soll 0; N-63 Nr. 4 verlangt die Zahl). Die Zahlen stehen in {@code target/datei-messung}.
 */
class BildDekodiererPruefbilderTest {

    /** Alle gezeichneten Pruefbilder (paketintern: {@code BildDateiFestigkeitTest} laeuft sie ueber die Fassade). */
    static Map<String, Gezeichnet> alleGezeichneten() {
        Map<String, Gezeichnet> m = new LinkedHashMap<>();
        for (PositivBild b : BildPositivKorpus.alle()) {
            for (Fassung f : Fassung.values()) {
                m.put("positiv/" + b.name() + "/" + f, b.zeichne(f));
            }
        }
        for (FehlalarmBild b : BildFehlalarmKorpus.alle()) {
            m.put("fehlalarm/" + b.name(), b.zeichne());
        }
        for (ReferenzTicketBild.Fassung f : ReferenzTicketBild.Fassung.values()) {
            m.put("referenz/" + f, ReferenzTicketBild.zeichne(f));
        }
        m.put("umlaut/deutsch", UmlautBilder.deutsch());
        m.put("umlaut/englisch", UmlautBilder.englisch());
        m.put("umlaut/gesamt", UmlautBilder.gesamt());
        m.put("tabelle", TabellenBild.zeichne());
        for (OhneText o : BilderOhneText.alle()) {
            m.put("ohne-text/" + o.name(), new Gezeichnet(o.bytes(), o.breite(), o.hoehe(), null, List.of()));
        }
        for (PixelStelle p : BildLeckStellen.pixelStellen()) {
            var s = p.stelle();
            byte[] d = s.datei().get();
            m.put("leck-pixel/" + s.nr(), new Gezeichnet(d, 0, 0, null, List.of()));
        }
        return m;
    }

    @Test
    void jedesGezeichnetePruefbild_wirdAngenommen_undDerLeserLiestDieKernbytesWieDieDatei() throws DateiAbgelehnt {
        Map<String, Gezeichnet> alle = alleGezeichneten();
        List<String> abgelehnt = new ArrayList<>();
        List<String> abweichend = new ArrayList<>();
        int jpeg = 0;
        int png = 0;
        for (Map.Entry<String, Gezeichnet> e : alle.entrySet()) {
            byte[] d = e.getValue().bytes();
            String endung = BildRohleser.istPng(d) ? "png" : "jpg";
            if (endung.equals("png")) {
                png++;
            } else {
                jpeg++;
            }
            Kernbild k;
            try {
                k = VorpruefungHilfe.pruefen(endung, d, DekodierHilfe.frist());
            } catch (DateiAbgelehnt a) {
                abgelehnt.add(e.getKey() + " M-" + a.grund().nummer());
                continue;
            }
            var bild = BildDekodierer.dekodieren(k, DekodierHilfe.frist());
            Gezeichnet g = e.getValue();
            if (g.breite() > 0) {
                assertEquals(g.breite(), bild.getWidth(), e.getKey());
                assertEquals(g.hoehe(), bild.getHeight(), e.getKey());
            }
            var original = DekodierHilfe.grauOhneVorpruefung(endung, d);
            var kern = Graustufen.aus(bild, 1, DekodierHilfe.frist());
            if (!Arrays.equals(original.grau(), kern.grau())) {
                abweichend.add(e.getKey());
            }
        }
        DateiTestHilfe.schreibeMessung("bild-t7-pruefbilder.txt", List.of(
                "Bericht T-7: gezeichnete Pruefbilder " + alle.size() + " (PNG " + png + ", JPEG " + jpeg + ")",
                "von der Vorpruefung abgelehnt (N-63 Nr. 4, soll 0): " + abgelehnt.size() + " " + abgelehnt,
                "Original und Kernbytes mit verschiedenen Grauwerten (N-67 Nr. 2, soll 0): " + abweichend.size()));
        assertTrue(alle.size() >= 100, "alle Pruefbilder wurden gefunden: " + alle.size());
        assertTrue(jpeg > 0 && png > 0);
        assertEquals(List.of(), abgelehnt, "die Vorpruefung nimmt jedes gezeichnete Pruefbild an");
        assertEquals(List.of(), abweichend, "Kernbytes werden wie die Datei gelesen");
    }
}
