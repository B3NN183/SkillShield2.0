package de.skillshield.io.bild;

import de.skillshield.io.Texterkennung;
import de.skillshield.io.bild.BildPositivKorpus.Fassung;
import de.skillshield.io.bild.BildPositivKorpus.PositivBild;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Zugang fuer die Vorab-Messung von installationspaket T-1 (nur Testcode, keine Aenderung am Produkt): die
 * synthetischen Pruefbilder der Guetemessung im Umfang des normalen Builds (dieselbe Auswahl wie
 * {@code GuetemessungLauf} mit {@code Umfang.KLEIN}) und die Anbindung der Texterkennung an einem frei gewaehlten Ort.
 * Der Ort wird mit der echten Pruefung des Produkts ({@link OrtPruefung}) geprueft (seit installationspaket T-3 ohne
 * Rechte- und Besitzerpruefung). Alle Bilder sind erfunden und werden zur Laufzeit gezeichnet.
 */
public final class PaketVorabHilfe {

    private PaketVorabHilfe() { }

    /**
     * Die Texterkennung des Produkts an einem anderen Ort (Ordner mit der Programmbibliothek, {@code jnidispatch.dll}
     * und {@code tessdata}); Dateien und Sprachen werden wie im Produkt geprueft.
     */
    public static Texterkennung texterkennungAm(Path ort) {
        return new TesseractAnbindung(new OrtPruefung(ort, ort, OrtPruefung.echteAbfrage()));
    }

    /** Ein Bild mit den Zeilen als Text (weisser Grund, schwarze Schrift, Grau), als PNG oder JPEG (Qualitaet 75). */
    public static byte[] bildMitText(boolean jpeg, String... zeilen) {
        MessBild.Bild b = MessBild.text(40, zeilen);
        java.awt.image.BufferedImage bild = new java.awt.image.BufferedImage(b.breite(), b.hoehe(),
                java.awt.image.BufferedImage.TYPE_BYTE_GRAY);
        bild.getRaster().setDataElements(0, 0, b.breite(), b.hoehe(), b.grau());
        return PruefbildMaler.schreibe(bild, jpeg ? PruefbildMaler.Format.JPEG75 : PruefbildMaler.Format.PNG);
    }

    private static boolean dabei(int nr, int schritt, int klein) {
        return (nr - 1) % schritt == 0 && nr - 1 < klein * schritt;
    }

    /**
     * Die Pruefbilder der Guetemessung im Umfang des normalen Builds, dazu die drei Fassungen des Referenz-Tickets,
     * drei Umlautbilder, die Tabelle, das lesbare Bild und das Standardbild der Messungen (jeweils als Bytes).
     */
    public static List<BildPruefbilder.Bild> bilder() {
        List<BildPruefbilder.Bild> l = new ArrayList<>();
        for (ReferenzTicketBild.Fassung f : ReferenzTicketBild.Fassung.values()) {
            l.add(new BildPruefbilder.Bild("ticket-" + f, ReferenzTicketBild.zeichne(f).bytes()));
        }
        for (PositivBild b : BildPositivKorpus.alle()) {
            if (dabei(b.nr(), 5, 8)) {
                for (Fassung f : Fassung.values()) {
                    l.add(new BildPruefbilder.Bild(b.name() + "-" + f, b.zeichne(f).bytes()));
                }
            }
        }
        for (BildFehlalarmKorpus.FehlalarmBild b : BildFehlalarmKorpus.alle()) {
            if (dabei(b.nr(), 6, 8)) {
                l.add(new BildPruefbilder.Bild(b.name(), b.zeichne().bytes()));
            }
        }
        for (BilderOhneText.OhneText b : BilderOhneText.alle()) {
            if (dabei(b.nr(), 3, 7)) {
                l.add(new BildPruefbilder.Bild(b.name(), b.bytes()));
            }
        }
        l.add(new BildPruefbilder.Bild("umlaut-0", UmlautBilder.deutsch().bytes()));
        l.add(new BildPruefbilder.Bild("umlaut-1", UmlautBilder.englisch().bytes()));
        l.add(new BildPruefbilder.Bild("umlaut-2", UmlautBilder.gesamt().bytes()));
        l.add(new BildPruefbilder.Bild("tabelle", TabellenBild.zeichne().bytes()));
        l.add(new BildPruefbilder.Bild("lesbar", BildPruefbilder.lesbaresBild()));
        l.add(new BildPruefbilder.Bild("probe", BildGueteLauf.png(MessBild.ZEILE_1, MessBild.ZEILE_2)));
        return l;
    }
}
