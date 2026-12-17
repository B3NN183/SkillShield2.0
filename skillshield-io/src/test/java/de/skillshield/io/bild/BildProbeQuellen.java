package de.skillshield.io.bild;

import de.skillshield.io.bild.BildBaukasten.Eintrag;
import de.skillshield.io.bild.BildBaukasten.Jpeg;
import de.skillshield.io.bild.BildBaukasten.Png;
import de.skillshield.io.bild.BoeseBilder.Boese;
import de.skillshield.io.bild.ZufallsBilder.ZufallsBild;
import java.util.ArrayList;
import java.util.List;

/**
 * Die Bilder des Pruefstands und der Zufallsbilder fuer die Tests in {@code skillshield-app}
 * (datei-import-screenshots T-12a, N-125 Nr. 1): {@code BoeseBilder} und {@code ZufallsBilder} sind paketintern und
 * bleiben unveraendert; diese Klasse gibt ihre Dateien nur lesend und mit Namen weiter. Dazu kommen kleine gueltige
 * Bilder, die Marken und Verweise (Adressen, Pfade) in den Metadaten tragen (AK-55, AK-62). Der eine Widerspruch des
 * Pruefstands zum Plan ({@code jpeg-exif-drehung-90}, N-64) steht wie in {@code PruefstandAusnahmen} mit dem Sollwert
 * M-23. Alle Werte sind erfunden. Nur Testcode.
 */
public final class BildProbeQuellen {

    /** Der Sollwert einer geladenen Datei in {@link Pruefdatei#zulaessig()}. */
    public static final String GELADEN = "GELADEN";

    /** Die Zahl der Dateien des Pruefstands ({@code BoeseBilder}): 90 + 3 + 19 + 45 wie in den Tests der Fassade. */
    public static final int ANZAHL_PRUEFSTAND = 157;

    /** Die Zahl der Zufallsbilder (AK-40). */
    public static final int ANZAHL_ZUFALL = ZufallsBilder.ANZAHL;

    private static final int KANTE_BREITE = 40;
    private static final int KANTE_HOEHE = 30;
    private static final int FARBTYP_GRAU = 0;
    private static final int BITTIEFE_ACHT = 8;
    private static final int BILDBESCHREIBUNG = 0x010E;
    private static final int DOKUMENTNAME = 0x010D;
    private static final String SCHLUESSEL_XMP = "XML:com.adobe.xmp";

    private BildProbeQuellen() { }

    /**
     * Eine Datei zum Laden.
     *
     * @param name der Dateiname mit Endung
     * @param zulaessig die zulaessigen Ausgaenge, durch Komma getrennt: {@link #GELADEN} oder {@code M-n}
     * @param bytes der Inhalt
     */
    public record Pruefdatei(String name, String zulaessig, byte[] bytes) {
        /** Nur der Name, nie der Inhalt. */
        @Override
        public String toString() {
            return "Pruefdatei " + name;
        }
    }

    /**
     * Alle Dateien des Pruefstands in fester Reihenfolge, mit dem Sollwert nach dem Plan (die Ausnahme aus N-64 mit
     * M-23) und der zweiten zulaessigen Meldung bei der Zeitgrenze.
     */
    public static List<Pruefdatei> pruefstand() {
        List<Pruefdatei> l = new ArrayList<>();
        for (Boese b : BoeseBilder.alle()) {
            String soll = PruefstandAusnahmen.WIDERSPRUCH_ZUM_PLAN.getOrDefault(b.name(), b.erwartung());
            String zulaessig = b.auchErlaubt() == null ? soll : soll + "," + b.auchErlaubt();
            l.add(new Pruefdatei(b.name() + "." + b.endung(), zulaessig, b.datei().get()));
        }
        return l;
    }

    /**
     * Die zweihundert zufaellig veraenderten Dateien (AK-40): geladen oder mit genau einer der Meldungen M-7, M-21 und
     * M-23 abgelehnt (wie {@code BildDateiFestigkeitTest}).
     */
    public static List<Pruefdatei> zufallsbilder() {
        List<Pruefdatei> l = new ArrayList<>();
        for (ZufallsBild z : ZufallsBilder.alle()) {
            l.add(new Pruefdatei("zufall-" + z.nr() + "." + z.endung(), GELADEN + ",M-7,M-21,M-23", z.bytes()));
        }
        return l;
    }

    /** Ein kleines gueltiges Graubild ohne Metadaten. */
    public static byte[] pngEinfach() {
        return Png.neu(KANTE_BREITE, KANTE_HOEHE, FARBTYP_GRAU, BITTIEFE_ACHT).bytes();
    }

    /** Ein gueltiges PNG-Bild ohne seine letzten 40 Bytes (das Ende fehlt): es laesst sich nicht dekodieren (M-7). */
    public static byte[] pngAbgeschnitten() {
        byte[] voll = pngEinfach();
        return java.util.Arrays.copyOf(voll, voll.length - 40);
    }

    /** Ein PNG-Bild unter der kleinsten Kante (M-23). */
    public static byte[] pngZuKlein() {
        return Png.neu(8, 8, FARBTYP_GRAU, BITTIEFE_ACHT).bytes();
    }

    /**
     * Ein gueltiges PNG-Bild mit der Marke in Textbloecken und mit Verweisen in den Metadaten (AK-55, AK-62): eine
     * Adresse in XMP ({@code rdf:about}), eine Adresse im Namen eines Farbprofils und ein Dateipfad im Text.
     *
     * @param marke eine erfundene Marke
     * @param adresse eine erfundene Adresse (reservierte Domain)
     * @param pfad ein erfundener Dateipfad
     */
    public static byte[] pngMitVerweisen(String marke, String adresse, String pfad) {
        String xmp = "<x:xmpmeta xmlns:x=\"adobe:ns:meta/\"><rdf:RDF xmlns:rdf=\"http://www.w3.org/1999/02/"
                + "22-rdf-syntax-ns#\"><rdf:Description rdf:about=\"" + adresse + "\"/></rdf:RDF></x:xmpmeta>";
        Png p = Png.neu(KANTE_BREITE, KANTE_HOEHE, FARBTYP_GRAU, BITTIEFE_ACHT);
        p.zusatz(BildBaukasten.tEXt("Titel", marke));
        p.zusatz(BildBaukasten.tEXt("Quelle", pfad));
        p.zusatz(BildBaukasten.iTXt(SCHLUESSEL_XMP, xmp, false));
        p.zusatz(BildBaukasten.iCCP("profil", BildBaukasten.iccProfil(adresse)));
        return p.bytes();
    }

    /**
     * Ein gueltiges JPEG-Bild mit der Marke im Kommentar und mit Verweisen in den Metadaten (AK-55, AK-62): eine
     * Adresse in XMP, eine Adresse im Farbprofil und ein Dateipfad in EXIF.
     */
    public static byte[] jpegMitVerweisen(String marke, String adresse, String pfad) {
        String xmp = "<x:xmpmeta xmlns:x=\"adobe:ns:meta/\"><rdf:RDF xmlns:rdf=\"http://www.w3.org/1999/02/"
                + "22-rdf-syntax-ns#\"><rdf:Description rdf:about=\"" + adresse + "\"/></rdf:RDF></x:xmpmeta>";
        Jpeg j = Jpeg.baseline(KANTE_BREITE, KANTE_HOEHE, 1);
        j.nachSoi(BildBaukasten.xmp(xmp), 0);
        j.nachSoi(BildBaukasten.icc(BildBaukasten.iccProfil(adresse)), 0);
        j.nachSoi(BildBaukasten.exif(BildBaukasten.tiff(
                List.of(Eintrag.text(BILDBESCHREIBUNG, marke), Eintrag.text(DOKUMENTNAME, pfad)), List.of(),
                List.of(), null)), 0);
        j.nachSoi(BildBaukasten.com(marke), 0);
        j.nachSoi(BildBaukasten.jfif(), 0);
        return j.bytes();
    }
}
