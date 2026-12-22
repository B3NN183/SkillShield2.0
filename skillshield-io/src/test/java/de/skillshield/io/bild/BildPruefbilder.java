package de.skillshield.io.bild;

import de.skillshield.io.bild.BildLeckStellen.Erwartung;
import de.skillshield.io.bild.BildLeckStellen.Stelle;
import de.skillshield.io.bild.BildPositivKorpus.Fassung;
import de.skillshield.io.bild.BildPositivKorpus.PositivBild;
import java.util.ArrayList;
import java.util.List;

/**
 * Der oeffentliche Zugang der Tests in ui und app zu den Pruefbildern dieses Pakets (datei-import-screenshots T-13):
 * die drei Fassungen des Referenz-Tickets, 20 Bilder des Positivkorpus und die 43 Stellen des Lecktests, jeweils als
 * Bytes der Bilddatei. Die Klassen dahinter sind paketintern; dieser Zugang reicht nur Bytes und Kennungen weiter, nie
 * einen Soll-Text. Dazu die Voraussetzung der Tests mit echter Texterkennung ({@link EchteErkennung}). Alle Bilder
 * sind erfunden und werden zur Laufzeit gezeichnet. Nur Testcode.
 */
public final class BildPruefbilder {

    /** Zahl der Bilder des Positivkorpus, die {@link #positivBilder()} liefert. */
    public static final int POSITIV_ANZAHL = 20;
    /** Der Abstand der Bilder des Positivkorpus in der Auswahl (jedes zweite, fuer eine Mischung der Arten). */
    private static final int POSITIV_ABSTAND = 2;
    private static final String LESBARE_ZEILE = "Der Server 192.0.2.7 meldet ein Zertifikat";

    /**
     * Ein Pruefbild.
     *
     * @param name die Kennung
     * @param bytes die Bytes der Bilddatei (PNG)
     */
    public record Bild(String name, byte[] bytes) {
        @Override
        public String toString() {
            return "Bild[" + name + ", bytes=" + bytes.length + "]";
        }
    }

    /**
     * Eine Stelle des Lecktests.
     *
     * @param nr die Nummer (1 bis 33 Metadaten, 101 bis 110 Pixel und Namen)
     * @param name die Kennung
     * @param endung die Endung der Datei ({@code png} oder {@code jpg})
     * @param marke die eingebaute Marke
     * @param namensart {@code datei}, {@code ordner}, {@code ziel} oder {@code null}
     * @param abgelehnt ob das Produkt die Datei ablehnen muss (ein ungueltig gebautes Bild)
     * @param pixeltext ob die Marke als Pixeltext gezeichnet ist (wird gelesen oder nicht)
     * @param bytes die Bytes der Datei
     */
    public record LeckStelle(int nr, String name, String endung, String marke, String namensart, boolean abgelehnt,
            boolean pixeltext, byte[] bytes) {
        @Override
        public String toString() {
            return "LeckStelle[" + nr + " " + name + "]";
        }
    }

    private BildPruefbilder() { }

    /** Ob Tesseract und {@code jnidispatch.dll} am festen Ort liegen. */
    public static boolean vorhanden() {
        return EchteErkennung.vorhanden();
    }

    /** Ueberspringt den Test mit Begruendung, wenn die Voraussetzung fehlt; mit der Pflicht-Eigenschaft Fehlschlag. */
    public static void voraussetzung() {
        EchteErkennung.voraussetzung();
    }

    /**
     * Die Texterkennung des Produkts an einem frei gewaehlten Ort (Ordner mit Programmbibliothek, {@code
     * jnidispatch.dll} und {@code tessdata}), mit der Ortspruefung des Produkts. Die Tests mit echter Erkennung
     * benutzen sie mit {@link TesseractOrt#ORDNER} (die vorhandene Installation, nur gelesen): Der Ort des Produkts
     * liegt im Programmordner und ist im Testlauf nicht vorhanden. Nur Testcode.
     */
    public static de.skillshield.io.Texterkennung texterkennungAm(java.nio.file.Path ort) {
        return new TesseractAnbindung(new OrtPruefung(ort, ort, OrtPruefung.echteAbfrage()));
    }

    /** Die echte Texterkennung an der vorhandenen Installation ({@link TesseractOrt#ORDNER}, nur gelesen). */
    public static de.skillshield.io.Texterkennung echteErkennung() {
        return texterkennungAm(TesseractOrt.ORDNER);
    }

    /** Die drei Fassungen A, B und C des Referenz-Tickets (AK-73) als PNG. */
    public static List<Bild> referenzTicket() {
        List<Bild> l = new ArrayList<>();
        for (ReferenzTicketBild.Fassung f : ReferenzTicketBild.Fassung.values()) {
            l.add(new Bild("ticket-" + f, ReferenzTicketBild.zeichne(f).bytes()));
        }
        return l;
    }

    /** Zwanzig Bilder des Positivkorpus in der Fassung sauber (jedes zweite Bild, Fliesstext, Tabelle, Konsole). */
    public static List<Bild> positivBilder() {
        List<Bild> l = new ArrayList<>();
        List<PositivBild> alle = BildPositivKorpus.alle();
        for (int i = 0; i < POSITIV_ANZAHL; i++) {
            PositivBild b = alle.get(i * POSITIV_ABSTAND);
            l.add(new Bild(b.name(), b.zeichne(Fassung.SAUBER).bytes()));
        }
        return l;
    }

    /**
     * Ein Bild mit gut lesbarem Text ohne Marke (eine Zeile mit einer IP-Adresse im Dokumentationsnetz, also mit
     * einem Fund): Die echte Erkennung laedt es, und es laeuft durch Scan, Speichern und Kopieren.
     */
    public static byte[] lesbaresBild() {
        return BildGueteLauf.png(LESBARE_ZEILE);
    }

    /**
     * Alle 43 Stellen des Lecktests: Metadaten 1 bis 33, Pixel und Namen 101 bis 110. Die Dateien der Stellen mit
     * Marke im Namen (Datei, Ordner, Ziel) sind hier ein {@link #lesbaresBild() lesbares Bild}, weil die kleinen leeren
     * Bilder der Pruefstaende mit der echten Erkennung nur M-3 ergaeben und der Name dann nie bis zum Speichern kaeme;
     * die Marke steht dort nur im Namen. Alle anderen Dateien sind die des Pruefstands.
     */
    public static List<LeckStelle> leckstellen() {
        List<LeckStelle> l = new ArrayList<>();
        for (Stelle s : BildLeckStellen.gesamt()) {
            String namensart = BildLeckStellen.namensart(s);
            l.add(new LeckStelle(s.nr(), s.name(), s.endung(), s.marke(), namensart,
                    s.erwartung() == Erwartung.ABGELEHNT, s.erwartung() == Erwartung.ERSETZT_ODER_NICHT_GELESEN,
                    namensart == null ? s.datei().get() : lesbaresBild()));
        }
        return l;
    }
}
