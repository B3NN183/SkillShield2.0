package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;

import de.skillshield.io.bild.BildGueteLauf.Ausgang;
import de.skillshield.io.bild.BildGueteLauf.Produkt;
import de.skillshield.io.bild.BilderOhneText.OhneText;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * [T] Bilder ohne Text mit dem Produkt (datei-import-screenshots T-13, N-146 Nr. 5; AK-26): Von den 20 Pruefbildern
 * ohne Text (einfarbig, Verlauf, Linien und Kreise, Schachbrett, Rauschen, sehr kleine Muster, Linien statt Text)
 * wird keines geladen: Jedes endet mit M-3 oder M-26. Dass eines geladen wird, ist ein Halt (in T-5: 20 von 20 mit
 * M-3). Der Bericht {@code bilder-ohne-text.txt} unter {@code target/datei-messung/t13} traegt nur Zahlen. Die Bilder
 * liest das Produkt in jedem Lauf alle 20, auch im normalen Lauf.
 */
class BilderOhneTextTest {

    private static final int ANZAHL = 20;
    private static final String PROBEZEILE = "Der Server meldet ein Zertifikat";

    @Test
    void zwanzigBilderOhneText_keinesWirdGeladen_jedesEndetMitM3OderM26_AK26() {
        EchteErkennung.voraussetzung();
        List<OhneText> bilder = BilderOhneText.alle();
        assertEquals(ANZAHL, bilder.size(), "20 Pruefbilder ohne Text");
        int m3 = 0;
        int m26 = 0;
        int geladen = 0;
        List<String> z = new ArrayList<>();
        for (OhneText b : bilder) {
            Produkt p = BildGueteLauf.produkt(GuetemessungLauf.ohneText(b));
            switch (p.ausgang()) {
                case M3 -> m3++;
                case M26 -> m26++;
                default -> {
                    geladen++;
                    z.add("  weder M-3 noch M-26 (Fehler): Bild " + b.nr() + " " + b.name() + ", Ausgang "
                            + p.ausgang() + ", Woerter " + p.woerter());
                }
            }
        }
        z.add(0, "Bilder ohne Text mit dem Produkt (T-5: M-3 20, M-26 0, geladen 0): Bilder " + bilder.size()
                + ", M-3 " + m3 + ", M-26 " + m26 + ", geladen (Fehler) " + geladen);
        BildGueteLauf.bericht("bilder-ohne-text.txt", z);
        assertEquals(0, geladen, "Halt: ein Bild ohne Text wurde geladen (AK-26)");
        assertEquals(ANZAHL, m3 + m26, "20 von 20 mit M-3 oder M-26");
    }

    @Test
    void gegenprobe_einBildMitText_wirdGeladen_dieUnterscheidungSchlaegtAn() {
        EchteErkennung.voraussetzung();
        Produkt p = BildGueteLauf.lese(BildGueteLauf.png(PROBEZEILE), "gegenprobe");
        assertEquals(Ausgang.GELADEN, p.ausgang(), "ein Bild mit Text endet nicht mit M-3 oder M-26");
    }
}
