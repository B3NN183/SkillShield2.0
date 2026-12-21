package de.skillshield.io.bild;

import de.skillshield.io.Texterkennung;
import de.skillshield.io.bild.BildPositivKorpus.Fassung;
import de.skillshield.io.bild.BildPositivKorpus.PositivBild;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.attribute.UserPrincipal;
import java.util.ArrayList;
import java.util.List;

/**
 * Zugang fuer die Vorab-Messung von installationspaket T-1 (nur Testcode, keine Aenderung am Produkt): die
 * synthetischen Pruefbilder der Guetemessung im Umfang des normalen Builds (dieselbe Auswahl wie
 * {@code GuetemessungLauf} mit {@code Umfang.KLEIN}) und die Anbindung der Texterkennung an einem frei gewaehlten Ort.
 * Der Ort wird mit der echten Pruefung des Produkts ({@link OrtPruefung}) geprueft, nur die Rechte- und
 * Besitzerabfrage ist ersetzt: Ein Ordner unter {@code target} gehoert dem Benutzer und ist schreibbar, die Pruefung
 * des Produkts wuerde ihn sonst immer ablehnen. Alle Bilder sind erfunden und werden zur Laufzeit gezeichnet.
 */
public final class PaketVorabHilfe {

    private static final String SYSTEMKONTO = "NT AUTHORITY\\SYSTEM";

    private PaketVorabHilfe() { }

    /** Die Abfrage des Produkts, aber ohne Rechte- und Besitzerpruefung (nur fuer diese Messung). */
    private static final class OhneRechte implements OrtPruefung.Abfrage {
        private final OrtPruefung.Abfrage echt = OrtPruefung.echteAbfrage();

        @Override
        public boolean istDatei(Path p) {
            return echt.istDatei(p);
        }

        @Override
        public boolean istOrdner(Path p) {
            return echt.istOrdner(p);
        }

        @Override
        public long groesse(Path p) throws IOException {
            return echt.groesse(p);
        }

        @Override
        public boolean schreibbar(Path p) {
            return false;
        }

        @Override
        public UserPrincipal besitzer(Path p) throws IOException {
            return echt.konto(p, SYSTEMKONTO);
        }

        @Override
        public UserPrincipal konto(Path bezug, String name) throws IOException {
            return echt.konto(bezug, name);
        }
    }

    /**
     * Die Texterkennung des Produkts an einem anderen Ort (Ordner mit der Programmbibliothek, {@code jnidispatch.dll}
     * und {@code tessdata}); Dateien und Sprachen werden wie im Produkt geprueft.
     */
    public static Texterkennung texterkennungAm(Path ort) {
        return new TesseractAnbindung(new OrtPruefung(ort, ort, new OhneRechte()));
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
