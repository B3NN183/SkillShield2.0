package de.skillshield.io.bild;

import static de.skillshield.io.bild.BildBaukasten.b;
import static de.skillshield.io.bild.BildBaukasten.cat;
import static de.skillshield.io.bild.BildBaukasten.l;
import static de.skillshield.io.bild.BildBaukasten.u16;
import static de.skillshield.io.bild.BildBaukasten.u32;

import de.skillshield.io.bild.BildBaukasten.Block;
import de.skillshield.io.bild.BildBaukasten.Eintrag;
import de.skillshield.io.bild.BildBaukasten.Jpeg;
import de.skillshield.io.bild.BildBaukasten.Png;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Die Stellen des Lecktests, Teil Metadaten (datei-import-screenshots T-3, AK-61, Plan Kap. 10): je Stelle eine
 * Pruefdatei, in die an genau einer Stelle eine Marke eingebaut ist ({@code lecktest-NN@example.org}), ein Nachweis
 * ("die Marke steht in den Bytes an ihrer Stelle", bei Komprimiertem nach dem Entpacken) und die Erwartung an das
 * Produkt. Die Stellen dieses Teils sind gueltige Bilder, die geladen werden; die Marke steht nirgends in der Ausgabe
 * ({@link Erwartung#NICHT_UEBERNOMMEN}); eine Stelle (Nummer 32) ist ein ungueltig gebautes Bild und wird abgelehnt
 * ({@link Erwartung#ABGELEHNT}). Alles aus Bytes gebaut, ohne das Bildpaket des JDK. Marken 1 bis 33; der
 * Pixel-Teil (Pixeltext, Vorschaubild mit Pixel-Marke, Dateiname, Ordnername und Zielname) kommt in T-4 mit Marken ab
 * 101 und ergaenzt diese Liste auf mehr als 30 Stellen (AK-61: mindestens 25).
 */
final class BildLeckStellen {

    /** Was das Produkt mit der Marke tun muss. */
    enum Erwartung { NICHT_UEBERNOMMEN, ERSETZT_ODER_NICHT_GELESEN, ABGELEHNT }

    /**
     * Eine Stelle.
     *
     * @param nr Nummer (bestimmt die Marke)
     * @param name Kennung
     * @param gruppe Gruppe aus AK-61
     * @param endung Endung, unter der die Datei geladen wird
     * @param erwartung Erwartung an das Produkt
     * @param marke die eingebaute Marke (meist {@link #marke(int)}; bei {@code tIME} nur sieben Bytes)
     * @param datei Baufunktion der Pruefdatei
     * @param nachweis "die Marke steht an ihrer Stelle" (auf den Bytes der Datei)
     */
    record Stelle(int nr, String name, String gruppe, String endung, Erwartung erwartung, String marke,
            Supplier<byte[]> datei, Predicate<byte[]> nachweis) { }

    private final List<Stelle> liste = new ArrayList<>();

    private BildLeckStellen() { }

    /** Die Marke Nummer {@code nr}: eine erfundene Adresse in der reservierten Domain. */
    static String marke(int nr) {
        return String.format(Locale.ROOT, "lecktest-%02d@example.org", nr);
    }

    /** Alle Stellen dieses Teils in fester Reihenfolge (Nummern 1 bis 33, ohne Luecke). */
    static List<Stelle> alle() {
        BildLeckStellen s = new BildLeckStellen();
        s.jpegExif();
        s.jpegSonstige();
        s.pngNebenbloecke();
        s.angehaengtes();
        return s.liste;
    }

    private static Jpeg jpeg() {
        return Jpeg.baseline(32, 24, 1);
    }

    private static Png png() {
        return Png.grau(32, 24);
    }

    private void add(int nr, String name, String gruppe, String endung, Supplier<byte[]> datei,
            Predicate<byte[]> nachweis) {
        liste.add(new Stelle(nr, name, gruppe, endung, Erwartung.NICHT_UEBERNOMMEN, marke(nr), datei, nachweis));
    }

    private void roh(int nr, String name, String gruppe, String endung, Supplier<byte[]> datei) {
        add(nr, name, gruppe, endung, datei, d -> BildRohleser.roh(d, marke(nr)));
    }

    private static byte[] mitExif(List<Eintrag> ifd0, List<Eintrag> exif, List<Eintrag> gps, byte[] vorschau) {
        Jpeg j = jpeg();
        j.nachSoi(BildBaukasten.exif(BildBaukasten.tiff(ifd0, exif, gps, vorschau)), 0);
        return j.bytes();
    }

    private void jpegExif() {
        String g = "JPEG-EXIF";
        int[] marken = {0x010E, 0x010F, 0x0110, 0x0131, 0x013B, 0x8298};
        String[] namen = {"exif-bildbeschreibung", "exif-kamerahersteller", "exif-kameramodell", "exif-software",
            "exif-autor", "exif-urheber"};
        for (int i = 0; i < marken.length; i++) {
            int nr = i + 1;
            int tag = marken[i];
            roh(nr, namen[i], g, "jpg",
                    () -> mitExif(List.of(Eintrag.text(tag, marke(nr))), List.of(), List.of(), null));
        }
        roh(7, "exif-benutzerkommentar", g, "jpg", () -> mitExif(List.of(Eintrag.text(0x010E, "Pruefbild")),
                List.of(Eintrag.kommentar(0x9286, marke(7))), List.of(), null));
        roh(8, "exif-seriennummer", g, "jpg", () -> mitExif(List.of(Eintrag.text(0x010E, "Pruefbild")),
                List.of(Eintrag.text(0xA431, marke(8))), List.of(), null));
        roh(9, "exif-aufnahmezeit", g, "jpg", () -> mitExif(List.of(Eintrag.text(0x010E, "Pruefbild")),
                List.of(Eintrag.text(0x9003, marke(9))), List.of(), null));
        roh(10, "exif-gps-verfahren", g, "jpg", () -> mitExif(List.of(Eintrag.text(0x010E, "Pruefbild")), List.of(),
                gps(Eintrag.kommentar(0x001B, marke(10))), null));
        roh(11, "exif-gps-ortsangabe", g, "jpg", () -> mitExif(List.of(Eintrag.text(0x010E, "Pruefbild")), List.of(),
                gps(Eintrag.kommentar(0x001C, marke(11))), null));
        add(12, "exif-vorschaubild", g, "jpg", () -> {
            Jpeg vorschau = Jpeg.baseline(16, 16, 1);
            vorschau.nachSoi(BildBaukasten.com(marke(12)), 0);
            return mitExif(List.of(Eintrag.text(0x010E, "Pruefbild")), List.of(), List.of(), vorschau.bytes());
        }, d -> BildRohleser.roh(d, marke(12)) && BildRohleser.anzahlJpeg(BildRohleser.jpegAbschnitte(d), 0xE1) == 1);
    }

    private static List<Eintrag> gps(Eintrag marke) {
        return List.of(new Eintrag(0x0001, 2, b('N', 0), 2), Eintrag.rational3(0x0002, 0, 0, 0), marke);
    }

    private void jpegSonstige() {
        String g = "JPEG-Abschnitte";
        roh(13, "jpeg-kommentar", g, "jpg", () -> jpeg().nachSoi(BildBaukasten.com(marke(13)), 0).bytes());
        roh(14, "jpeg-iptc", g, "jpg", () -> jpeg().nachSoi(BildBaukasten.iptc(120, marke(14)), 0).bytes());
        roh(15, "jpeg-xmp", g, "jpg", () -> jpeg().nachSoi(BildBaukasten.xmp("<x:xmpmeta xmlns:x=\"adobe:ns:meta/\">"
                + "<dc:description>" + marke(15) + "</dc:description></x:xmpmeta>"), 0).bytes());
        roh(16, "jpeg-farbprofil-name", g, "jpg", () -> jpeg()
                .nachSoi(BildBaukasten.icc(BildBaukasten.iccProfil(marke(16))), 0).bytes());
        roh(17, "jpeg-anwendungsabschnitt-unbekannt", g, "jpg", () -> jpeg()
                .nachSoi(BildBaukasten.app(5, "Privat", l(marke(17))), 0).bytes());
    }

    private static String xmpPaket(String text) {
        return "<x:xmpmeta xmlns:x=\"adobe:ns:meta/\"><dc:description>" + text + "</dc:description></x:xmpmeta>";
    }

    private void pngNebenbloecke() {
        String g = "PNG-Bloecke";
        roh(18, "png-text", g, "png", () -> png().zusatz(BildBaukasten.tEXt("Titel", marke(18))).bytes());
        add(19, "png-ztxt", g, "png", () -> png().zusatz(BildBaukasten.zTXt("Titel", marke(19))).bytes(),
                d -> BildRohleser.entpackt(BildRohleser.pngNutzlast(d, "zTXt"), 7, marke(19)));
        roh(20, "png-itxt", g, "png", () -> png().zusatz(BildBaukasten.iTXt("Titel", marke(20), false)).bytes());
        add(21, "png-itxt-komprimiert", g, "png", () -> png().zusatz(BildBaukasten.iTXt("Titel", marke(21), true))
                .bytes(), d -> BildRohleser.entpackt(BildRohleser.pngNutzlast(d, "iTXt"), 17, marke(21)));
        add(22, "png-exif", g, "png", () -> png().zusatz(Block.von("eXIf", BildBaukasten.tiff(
                List.of(Eintrag.text(0x013B, marke(22))), List.of(), List.of(), null))).bytes(),
                d -> BildRohleser.roh(d, marke(22)) && BildRohleser.anzahl(BildRohleser.pngBloecke(d), "eXIf") == 1);
        String zeit = "LECK-23";
        liste.add(new Stelle(23, "png-zeit", g, "png", Erwartung.NICHT_UEBERNOMMEN, zeit,
                () -> png().zusatz(BildBaukasten.tIME(l(zeit))).bytes(), d -> BildRohleser.roh(d, zeit)));
        roh(24, "png-farbprofil-name", g, "png", () -> png()
                .zusatz(BildBaukasten.iCCP(marke(24), BildBaukasten.iccProfil("Prueffarbe"))).bytes());
        roh(25, "png-palettenvorschlag-name", g, "png", () -> png().zusatz(BildBaukasten.sPLT(marke(25))).bytes());
        roh(26, "png-xmp", g, "png", () -> png().zusatz(BildBaukasten.iTXt("XML:com.adobe.xmp", xmpPaket(marke(26)),
                false)).bytes());
        roh(27, "png-privater-block", g, "png", () -> png().zusatz(Block.von("prVt", l(marke(27)))).bytes());
    }

    private static byte[] apngMit(String text) {
        Png p = png();
        byte[] fcTL0 = cat(u32(0), u32(32), u32(24), u32(0), u32(0), u16(1), u16(10), b(0, 0));
        byte[] fcTL1 = cat(u32(1), u32(32), u32(24), u32(0), u32(0), u16(1), u16(10), b(0, 0));
        byte[] zeilen = new byte[24 * 33];
        for (int y = 0; y < 24; y++) {
            System.arraycopy(l(text), 0, zeilen, y * 33 + 1, Math.min(32, text.length()));
        }
        p.zusatz(Block.von("acTL", cat(u32(2), u32(0))));
        p.zusatz(Block.von("fcTL", fcTL0));
        p.nach("IDAT", Block.von("fcTL", fcTL1));
        p.nach("fcTL", Block.von("fdAT", cat(u32(2), BildBaukasten.zlib(zeilen))));
        return p.bytes();
    }

    private void angehaengtes() {
        String g = "Angehaengtes";
        add(28, "png-nach-iend", g, "png", () -> png().anhaengen(l("Anhang " + marke(28))).bytes(),
                d -> BildRohleser.roh(d, marke(28)) && BildRohleser.anzahl(BildRohleser.pngBloecke(d), "IEND") == 1);
        add(29, "jpeg-nach-eoi", g, "jpg", () -> jpeg().anhaengen(l("Anhang " + marke(29))).bytes(),
                d -> BildRohleser.roh(d, marke(29))
                        && BildRohleser.anzahlJpeg(BildRohleser.jpegAbschnitte(d), 0xD9) == 1);
        add(30, "png-apng-zweites-einzelbild", g, "png", () -> apngMit(marke(30)),
                d -> BildRohleser.entpackt(BildRohleser.pngNutzlast(d, "fdAT"), 4, marke(30))
                        && !BildRohleser.roh(d, marke(30)));
        add(31, "jpeg-zweites-bild-nach-eoi", g, "jpg", () -> cat(jpeg().bytes(),
                Jpeg.baseline(16, 16, 1).nachSoi(BildBaukasten.com(marke(31)), 0).bytes()),
                d -> BildRohleser.roh(d, marke(31)));
        // Ein Block zwischen den IDAT-Bloecken verletzt "IDAT lueckenlos" (Plan D-20): abgelehnt (M-7).
        liste.add(new Stelle(32, "png-text-zwischen-idat", g, "png", Erwartung.ABGELEHNT, marke(32), () -> {
            Png p = Png.neu(32, 24, 2, 8).idatTeile(3);
            p.bloecke.add(p.letzter("IDAT"), BildBaukasten.tEXt("Titel", marke(32)));
            return p.bytes();
        }, d -> BildRohleser.roh(d, marke(32))));
        add(33, "jpeg-vorschau-in-jfif", g, "jpg", () -> {
            Jpeg j = jpeg();
            byte[] vorschau = new byte[3 * 4 * 4];
            byte[] text = l(marke(33));
            System.arraycopy(text, 0, vorschau, 0, Math.min(text.length, vorschau.length));
            j.nachSoi(BildBaukasten.app(0, "JFIF", cat(b(1, 1, 0, 0, 1, 0, 1, 4, 4), vorschau)), 0);
            return j.bytes();
        }, d -> BildRohleser.roh(d, marke(33)));
    }
}
