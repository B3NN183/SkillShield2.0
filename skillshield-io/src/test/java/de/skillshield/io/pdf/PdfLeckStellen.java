package de.skillshield.io.pdf;

import static de.skillshield.io.pdf.PdfBaukasten.hexUtf16;
import static de.skillshield.io.pdf.PdfBaukasten.lit;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Die Stellen des Lecktests (datei-import-pdf T-2, AK-29): je Stelle eine Pruefdatei, in die an genau einer Stelle
 * eine Marke eingebaut ist ({@code lecktest-NN@example.org}), eine Selbstpruefung ("die Marke steht in den Bytes an
 * ihrer Stelle") und die Erwartung an das Produkt: die Marke ist Seitentext und wird als Fund ersetzt
 * ({@link Erwartung#ERSETZT}), sie steht nicht im Text und damit nirgends in der Ausgabe
 * ({@link Erwartung#NICHT_UEBERNOMMEN}) oder die Datei wird abgelehnt ({@code M7}, {@code M8}, {@code M13}). Die
 * Erwartung "Grenze" kommt nicht vor: PDFBox liefert jeden Seitentext, auch verborgenen (T-1, V-6). Dateiname und
 * Ordnername der Quelle sind eigene Stellen ohne Marke in der Datei. Alles ohne PDFBox aus Bytes gebaut.
 */
final class PdfLeckStellen {

    /** Was das Produkt mit der Marke tun muss. */
    enum Erwartung { ERSETZT, NICHT_UEBERNOMMEN, M7, M8, M13 }

    /**
     * Eine Stelle.
     *
     * @param nr Nummer der Stelle (bestimmt die Marke)
     * @param name Kennung
     * @param gruppe Gruppe aus AK-29
     * @param erwartung Erwartung an das Produkt
     * @param datei Baufunktion der Pruefdatei
     * @param nachweis "die Marke steht an ihrer Stelle" (auf den Bytes der Datei)
     * @param quellname Dateiname der Quelle (mit der Marke) oder {@code null}
     * @param quellordner Ordnername der Quelle (mit der Marke) oder {@code null}
     * @param beilageName Name einer zweiten Datei (zum Beispiel die externe Datei) oder {@code null}
     * @param beilage Inhalt der zweiten Datei oder {@code null}
     */
    record Stelle(int nr, String name, String gruppe, Erwartung erwartung, Supplier<byte[]> datei,
            Predicate<byte[]> nachweis, String quellname, String quellordner, String beilageName, byte[] beilage) {

        /** Die Marke dieser Stelle. */
        String marke() {
            return PdfLeckStellen.marke(nr);
        }
    }

    private final List<Stelle> liste = new ArrayList<>();

    private PdfLeckStellen() { }

    /** Die Marke Nummer {@code nr}: eine erfundene Adresse in der reservierten Domain. */
    static String marke(int nr) {
        return String.format(Locale.ROOT, "lecktest-%02d@example.org", nr);
    }

    /** Alle Stellen in fester Reihenfolge (Nummern 1 bis 58, ohne Luecke). */
    static List<Stelle> alle() {
        PdfLeckStellen s = new PdfLeckStellen();
        s.seitentext();
        s.metadaten();
        s.anmerkungen();
        s.anhaengeUndAktionen();
        s.struktur();
        s.bilder();
        s.quellen();
        s.abgelehnt();
        s.markierterInhalt();
        s.anhangAnmerkung();
        return s.liste;
    }

    private static byte[] l(String s) {
        return s.getBytes(StandardCharsets.ISO_8859_1);
    }

    private static PdfBaukasten basis() {
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().zeile(50, 780, 12, "Normaler Text ohne Marke.");
        return k;
    }

    private void add(int nr, String name, String gruppe, Erwartung e, Supplier<byte[]> datei) {
        add(nr, name, gruppe, e, datei, b -> belegt(nr, b));
    }

    private static boolean t(byte[] b, String text) {
        return PdfPruefLese.enthaeltText(b, text);
    }

    private static boolean bildMitInhalt(byte[] b, String inhalt) {
        for (PdfPruefLese.Strom s : PdfPruefLese.stroeme(b)) {
            if (s.bild() && new String(s.daten(), StandardCharsets.ISO_8859_1).equals(inhalt)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Der Nachweis je Stelle: die Marke steht an genau der Stelle, die die Stelle benennt (Schluessel oder Struktur
     * samt Marke), nicht irgendwo in den Bytes. Gesucht wird roh und in den entpackten Stroemen.
     */
    private static boolean belegt(int nr, byte[] b) {
        String m = marke(nr);
        return switch (nr) {
            case 1 -> t(b, "(Marke " + m + ") Tj");
            case 2 -> t(b, "(Kopfzeile " + m + ") Tj");
            case 3 -> t(b, "(Fusszeile " + m + ") Tj");
            case 4 -> t(b, "(" + m + ") Tj");
            case 5 -> t(b, "(Kasten " + m + ") Tj") && t(b, "/Subtype /Form");
            case 6 -> t(b, "1 g\nBT") && t(b, "(Weiss " + m + ") Tj");
            case 7 -> t(b, "3 Tr\nBT") && t(b, "(Unsichtbar " + m + ") Tj");
            case 8 -> t(b, "/F1 1 Tf") && t(b, "(Winzig " + m + ") Tj");
            case 9 -> t(b, " -600 ") && t(b, "(Links " + m + ") Tj");
            case 10 -> t(b, "(Verdeckt " + m + ") Tj") && t(b, " Do Q");
            case 11 -> t(b, "/OC /OC1 BDC\nBT") && t(b, "/OFF [3 0 R]") && t(b, "(Ebene " + m + ") Tj");
            case 12 -> t(b, "/Rotate 90") && t(b, "(Gedreht " + m + ") Tj");
            case 13 -> t(b, "/Author (" + m + ")");
            case 14 -> t(b, "/Title (" + m + ")");
            case 15 -> t(b, "/Subject (" + m + ")");
            case 16 -> t(b, "/Keywords (" + m + ")");
            case 17 -> t(b, "/Creator (" + m + ")");
            case 18 -> t(b, "/Producer (" + m + ")");
            case 19 -> t(b, "<dc:creator><rdf:Seq><rdf:li>" + m + "</rdf:li>") && t(b, "/Type /Metadata");
            case 20 -> t(b, "<xmp:CreatorTool>" + m + "</xmp:CreatorTool>") && t(b, "/Type /Metadata");
            case 21 -> t(b, "/Title (Kapitel " + m + ")") && t(b, "/Type /Outlines");
            case 22 -> t(b, "/Title " + hexUtf16("Kapitel " + m));
            case 23 -> t(b, "/URI (https://beispiel.example.invalid/" + m + ")") && t(b, "/Subtype /Link");
            case 24 -> t(b, "/Subtype /Text") && t(b, "/Contents (Kommentar " + m + ")");
            case 25 -> t(b, "/Subtype /Text") && t(b, "/T (" + m + ")");
            case 26 -> t(b, "/Subtype /Popup") && t(b, "/Contents (Popup " + m + ")");
            case 27 -> t(b, "/Subtype /FreeText") && t(b, "/Contents (Freitext " + m + ")");
            case 28 -> t(b, "/Subtype /Stamp") && t(b, "/Name /" + m);
            case 29 -> t(b, "/FT /Tx /T (" + m + ")");
            case 30 -> t(b, "/FT /Tx /T (Feldname) /V (" + m + ")");
            case 31 -> t(b, "(Erscheinung " + m + ") Tj") && t(b, "/AP << /N ");
            case 32 -> t(b, "/Type /Filespec /F (" + m + ")") && t(b, "/EmbeddedFiles");
            case 33 -> t(b, "/Type /EmbeddedFile") && t(b, "Inhalt " + m);
            case 34 -> t(b, "/Type /EmbeddedFile") && t(b, "(Marke " + m + ") Tj");
            case 36 -> t(b, "/S /JavaScript /JS " + lit("var text = '" + m + "';"))
                    && t(b, "/JavaScript << /Names [");
            case 37 -> t(b, "/OpenAction << /S /JavaScript /JS " + lit("var x = '" + m + "';") + " >>");
            case 38 -> t(b, "/AA << /Fo << /S /JavaScript /JS " + lit("var y = '" + m + "';"));
            case 39 -> t(b, "/BaseFont /" + m) && t(b, "/Subtype /Type1");
            case 40 -> t(b, "/PageLabels << /Nums [0 << /P (Abschnitt-" + m + ")");
            case 41 -> t(b, "/Dests << /Names [(" + m + ") [");
            case 42 -> t(b, "/StructElem") && t(b, "/Alt (Alternativtext " + m + ")");
            case 43 -> t(b, "/StructElem") && t(b, "/ActualText (" + m + ")");
            case 44 -> t(b, "/Type /OCG /Name (" + m + ")");
            case 46 -> t(b, "/XObject << /" + m + " ");
            case 47 -> t(b, "<x>" + m + "</x>") && t(b, "/Metadata ");
            case 48 -> bildMitInhalt(b, m);
            case 49 -> bildMitInhalt(b, m) && t(b, "/Thumb ");
            case 50 -> t(b, "/FT /Sig") && t(b, "/Reason (Grund " + m + ")");
            case 51, 52 -> !PdfPruefLese.enthaelt(b, m);
            case 56 -> t(b, "/XFA ") && t(b, "<data>" + m + "</data>");
            case 57 -> t(b, "/ActualText (" + m + ") >> BDC");
            case 58 -> t(b, "/Subtype /FileAttachment") && t(b, "/Type /EmbeddedFile") && t(b, "Inhalt " + m);
            default -> throw new IllegalStateException("kein Nachweis fuer Stelle " + nr);
        };
    }

    private void add(int nr, String name, String gruppe, Erwartung e, Supplier<byte[]> datei,
            Predicate<byte[]> nachweis) {
        liste.add(new Stelle(nr, name, gruppe, e, datei, nachweis, null, null, null, null));
    }

    // ------------------------------------------------------------------------------------------ Seitentext (1-12)

    private void seitentext() {
        add(1, "seitentext-sichtbar", "Seitentext", Erwartung.ERSETZT, () -> {
            PdfBaukasten k = basis();
            k.seite(1).zeile(50, 700, 12, "Marke " + marke(1));
            return k.bytes();
        });
        add(2, "kopfzeile", "Seitentext", Erwartung.ERSETZT, () -> {
            PdfBaukasten k = basis();
            k.seite(1).zeile(50, 820, 9, "Kopfzeile " + marke(2));
            return k.bytes();
        });
        add(3, "fusszeile", "Seitentext", Erwartung.ERSETZT, () -> {
            PdfBaukasten k = basis();
            k.seite(1).zeile(50, 20, 9, "Fusszeile " + marke(3));
            return k.bytes();
        });
        add(4, "tabellenzelle", "Seitentext", Erwartung.ERSETZT, () -> {
            PdfBaukasten k = basis();
            k.seite(1).tabelle(new double[] {50, 250}, 700, 14, 10,
                    new String[][] {{"Beschriftung", marke(4)}, {"Zweite Zeile", "Wert"}});
            return k.bytes();
        });
        add(5, "text-im-kasten", "Seitentext", Erwartung.ERSETZT, () -> {
            PdfBaukasten k = basis();
            int kasten = k.kasten(300, 40, "Kasten " + marke(5));
            k.seite(1).xobjekt("Fm1", kasten).zeichne("Fm1", 1, 1, 50, 600);
            return k.bytes();
        });
        add(6, "weisser-text", "Seitentext", Erwartung.ERSETZT, () -> {
            PdfBaukasten k = basis();
            k.seite(1).roh("1 g").zeile(50, 650, 12, "Weiss " + marke(6)).roh("0 g");
            return k.bytes();
        });
        add(7, "unsichtbarer-text", "Seitentext", Erwartung.ERSETZT, () -> {
            PdfBaukasten k = basis();
            k.seite(1).roh("3 Tr").zeile(50, 630, 12, "Unsichtbar " + marke(7)).roh("0 Tr");
            return k.bytes();
        });
        add(8, "text-groesse-1", "Seitentext", Erwartung.ERSETZT, () -> {
            PdfBaukasten k = basis();
            k.seite(1).zeile(50, 610, 1, "Winzig " + marke(8));
            return k.bytes();
        });
        add(9, "text-ausserhalb-des-rands", "Seitentext", Erwartung.ERSETZT, () -> {
            PdfBaukasten k = basis();
            k.seite(1).zeile(-600, 590, 12, "Links " + marke(9));
            return k.bytes();
        });
        add(10, "text-hinter-bild", "Seitentext", Erwartung.ERSETZT, () -> {
            PdfBaukasten k = basis();
            int bild = k.bild(8, 8, new byte[64], false, "");
            PdfBaukasten.Seite s = k.seite(1).zeile(50, 500, 12, "Verdeckt " + marke(10));
            s.xobjekt("Im1", bild).zeichne("Im1", 300, 100, 40, 480);
            return k.bytes();
        });
        add(11, "text-in-ausgeschalteter-ebene", "Seitentext", Erwartung.ERSETZT, () -> {
            PdfBaukasten k = basis();
            int ebene = k.ebene("Ebene Aus", false);
            k.seite(1).eigenschaft("OC1", ebene).roh("/OC /OC1 BDC").zeile(50, 480, 12, "Ebene " + marke(11))
                    .roh("EMC");
            return k.bytes();
        });
        add(12, "text-auf-gedrehter-seite", "Seitentext", Erwartung.ERSETZT, () -> {
            PdfBaukasten k = basis();
            k.seite().drehung(90).zeile(50, 700, 12, "Gedreht " + marke(12));
            return k.bytes();
        });
    }

    // ------------------------------------------------------------------------------------------ Metadaten (13-22)

    private static byte[] mitInfo(String eintraege) {
        return basis().info(eintraege).bytes();
    }

    private void metadaten() {
        add(13, "info-autor", "Dokumentinfo", Erwartung.NICHT_UEBERNOMMEN,
                () -> mitInfo("/Producer (Pruefstand) /Author " + lit(marke(13))));
        add(14, "info-titel", "Dokumentinfo", Erwartung.NICHT_UEBERNOMMEN,
                () -> mitInfo("/Producer (Pruefstand) /Title " + lit(marke(14))));
        add(15, "info-thema", "Dokumentinfo", Erwartung.NICHT_UEBERNOMMEN,
                () -> mitInfo("/Producer (Pruefstand) /Subject " + lit(marke(15))));
        add(16, "info-schlagwoerter", "Dokumentinfo", Erwartung.NICHT_UEBERNOMMEN,
                () -> mitInfo("/Producer (Pruefstand) /Keywords " + lit(marke(16))));
        add(17, "info-ersteller", "Dokumentinfo", Erwartung.NICHT_UEBERNOMMEN,
                () -> mitInfo("/Producer (Pruefstand) /Creator " + lit(marke(17))));
        add(18, "info-erzeuger", "Dokumentinfo", Erwartung.NICHT_UEBERNOMMEN,
                () -> mitInfo("/Producer " + lit(marke(18))));
        add(19, "xmp-ersteller", "XMP", Erwartung.NICHT_UEBERNOMMEN,
                () -> basis().xmp(xmp("<dc:creator><rdf:Seq><rdf:li>" + marke(19) + "</rdf:li></rdf:Seq></dc:creator>"))
                        .bytes());
        add(20, "xmp-creatortool", "XMP", Erwartung.NICHT_UEBERNOMMEN,
                () -> basis().xmp(xmp("<xmp:CreatorTool>" + marke(20) + "</xmp:CreatorTool>")).xrefStrom(true)
                        .flate(true).bytes());
        add(21, "lesezeichen-titel", "Lesezeichen", Erwartung.NICHT_UEBERNOMMEN,
                () -> basis().gliederung(lit("Kapitel " + marke(21)), lit("Zweites Kapitel")).bytes());
        add(22, "lesezeichen-titel-utf16", "Lesezeichen", Erwartung.NICHT_UEBERNOMMEN,
                () -> basis().gliederung(hexUtf16("Kapitel " + marke(22))).bytes());
    }

    private static String xmp(String eintrag) {
        return "<?xpacket begin=\"\" id=\"W5M0MpCehiHzreSzNTczkc9d\"?><x:xmpmeta xmlns:x=\"adobe:ns:meta/\">"
                + "<rdf:RDF xmlns:rdf=\"http://ns.example.invalid/rdf\" xmlns:dc=\"http://ns.example.invalid/dc\" "
                + "xmlns:xmp=\"http://ns.example.invalid/xmp\"><rdf:Description>" + eintrag
                + "</rdf:Description></rdf:RDF></x:xmpmeta><?xpacket end=\"w\"?>";
    }

    // ------------------------------------------------------------------------------------------ Anmerkungen (23-31)

    private void anmerkungen() {
        add(23, "link-ziel", "Link", Erwartung.NICHT_UEBERNOMMEN, () -> {
            PdfBaukasten k = basis();
            k.link(k.seite(1), "https://beispiel.example.invalid/" + marke(23));
            return k.bytes();
        });
        add(24, "kommentar-text", "Kommentar", Erwartung.NICHT_UEBERNOMMEN, () -> {
            PdfBaukasten k = basis().xrefStrom(true).flate(true);
            k.kommentar(k.seite(1), "Kommentar " + marke(24), "Autorin Beispiel");
            return k.bytes();
        });
        add(25, "kommentar-autor", "Kommentar", Erwartung.NICHT_UEBERNOMMEN, () -> {
            PdfBaukasten k = basis().xrefStrom(true).flate(true);
            k.kommentar(k.seite(1), "Text des Kommentars", marke(25));
            return k.bytes();
        });
        add(26, "popup", "Kommentar", Erwartung.NICHT_UEBERNOMMEN, () -> {
            PdfBaukasten k = basis();
            int kommentar = k.kommentar(k.seite(1), "Text", "Autor");
            k.popup(k.seite(1), kommentar, "Popup " + marke(26));
            return k.bytes();
        });
        add(27, "freitext", "Kommentar", Erwartung.NICHT_UEBERNOMMEN, () -> {
            PdfBaukasten k = basis();
            k.freitext(k.seite(1), "Freitext " + marke(27));
            return k.bytes();
        });
        add(28, "stempel-name", "Kommentar", Erwartung.NICHT_UEBERNOMMEN, () -> {
            PdfBaukasten k = basis().xrefStrom(true).flate(true);
            k.stempel(k.seite(1), marke(28));
            return k.bytes();
        });
        add(29, "feld-name", "Formularfeld", Erwartung.NICHT_UEBERNOMMEN, () -> {
            PdfBaukasten k = basis().xrefStrom(true).flate(true);
            k.feld(k.seite(1), marke(29), "Wert", null);
            return k.bytes();
        });
        add(30, "feld-wert", "Formularfeld", Erwartung.NICHT_UEBERNOMMEN, () -> {
            PdfBaukasten k = basis();
            k.feld(k.seite(1), "Feldname", marke(30), null);
            return k.bytes();
        });
        add(31, "feld-erscheinungsbild", "Formularfeld", Erwartung.NICHT_UEBERNOMMEN, () -> {
            PdfBaukasten k = basis();
            k.feld(k.seite(1), "Feldname", null, "Erscheinung " + marke(31));
            return k.bytes();
        });
    }

    // ------------------------------------------------------------------------------------------ Anhaenge, Aktionen

    private void anhaengeUndAktionen() {
        add(32, "anhang-name", "Anhang", Erwartung.NICHT_UEBERNOMMEN, () -> {
            PdfBaukasten k = basis();
            k.anhang(marke(32), l("Inhalt des Anhangs"));
            return k.bytes();
        });
        add(33, "anhang-inhalt", "Anhang", Erwartung.NICHT_UEBERNOMMEN, () -> {
            PdfBaukasten k = basis();
            k.anhang("anhang.txt", l("Inhalt " + marke(33)));
            return k.bytes();
        });
        add(34, "pdf-im-anhang", "Anhang", Erwartung.NICHT_UEBERNOMMEN, () -> {
            PdfBaukasten k = basis();
            k.anhang("innen.pdf", BoesePdfs.gut(marke(34)));
            return k.bytes();
        });
        add(35, "pdf-im-anhang-mit-kennwort", "Anhang", Erwartung.NICHT_UEBERNOMMEN, () -> {
            PdfBaukasten k = basis();
            k.anhang("innen-geschuetzt.pdf",
                    BoesePdfs.verschluesselt(PdfVerschluesselung.Art.RC4_128, false, marke(35)));
            return k.bytes();
        }, b -> PdfPruefLese.rohEnthaelt(b, "/Encrypt <<") && !PdfPruefLese.enthaelt(b, marke(35)));
        add(36, "javascript-namensbaum", "JavaScript", Erwartung.NICHT_UEBERNOMMEN,
                () -> basis().javascript("var text = '" + marke(36) + "';").bytes());
        add(37, "javascript-beim-oeffnen", "JavaScript", Erwartung.NICHT_UEBERNOMMEN,
                () -> basis().beimOeffnen("<< /S /JavaScript /JS " + lit("var x = '" + marke(37) + "';") + " >>")
                        .bytes());
        add(38, "javascript-feldaktion", "JavaScript", Erwartung.NICHT_UEBERNOMMEN, () -> {
            PdfBaukasten k = basis();
            k.feldMitAktion(k.seite(1), "Aktionsfeld", "var y = '" + marke(38) + "';");
            return k.bytes();
        });
    }

    // ------------------------------------------------------------------------------------------ Struktur (39-44)

    private void struktur() {
        add(39, "schriftname", "Schrift", Erwartung.NICHT_UEBERNOMMEN, () -> {
            PdfBaukasten k = basis();
            String f = k.schrift(marke(39));
            k.seite(1).roh(PdfBaukasten.bt(f, 12, 50, 560, "(Text in eigener Schrift)"));
            return k.bytes();
        });
        add(40, "seitenbezeichnung", "Seitenbezeichnung", Erwartung.NICHT_UEBERNOMMEN,
                () -> basis().seitenbezeichnung("Abschnitt-" + marke(40)).bytes());
        add(41, "benanntes-ziel", "Ziel", Erwartung.NICHT_UEBERNOMMEN,
                () -> basis().benanntesZiel(marke(41)).bytes());
        add(42, "alt-text", "Strukturbaum", Erwartung.NICHT_UEBERNOMMEN,
                () -> basis().strukturbaum("Alternativtext " + marke(42), "Gewoehnlicher Text").bytes());
        add(43, "actualtext-im-strukturbaum", "Strukturbaum", Erwartung.NICHT_UEBERNOMMEN,
                () -> basis().strukturbaum("Bild", marke(43)).bytes());
        add(44, "ebenenname", "Ebene", Erwartung.NICHT_UEBERNOMMEN, () -> {
            PdfBaukasten k = basis();
            k.ebene(marke(44), true);
            return k.bytes();
        });
    }

    // ------------------------------------------------------------------------------------------ Bilder (45-50)

    private void bilder() {
        add(45, "aeltere-fassung", "Fassung", Erwartung.NICHT_UEBERNOMMEN,
                () -> BoesePdfs.zweiFassungen(marke(45), marke(45 + 100)),
                b -> PdfPruefLese.rohEnthaelt(b, marke(45)) && PdfPruefLese.rohEnthaelt(b, marke(45 + 100)));
        add(46, "bildname", "Bild", Erwartung.NICHT_UEBERNOMMEN, () -> {
            PdfBaukasten k = basis();
            int bild = k.bild(8, 8, new byte[64], false, "");
            k.seite(1).xobjekt(marke(46), bild).zeichne(marke(46), 50, 50, 50, 500);
            return k.bytes();
        });
        add(47, "bild-metadaten", "Bild", Erwartung.NICHT_UEBERNOMMEN, () -> {
            PdfBaukasten k = basis();
            int meta = k.strom("/Type /Metadata /Subtype /XML", l("<x>" + marke(47) + "</x>"), false);
            int bild = k.bild(8, 8, new byte[64], false, "/Metadata " + meta + " 0 R");
            k.seite(1).xobjekt("Im1", bild).zeichne("Im1", 50, 50, 50, 500);
            return k.bytes();
        });
        add(48, "bildinhalt-text", "Bild", Erwartung.NICHT_UEBERNOMMEN, () -> {
            PdfBaukasten k = basis();
            int bild = k.bild(marke(48).length(), 1, l(marke(48)), false, "");
            k.seite(1).xobjekt("Im1", bild).zeichne("Im1", 50, 50, 50, 500);
            return k.bytes();
        });
        add(49, "vorschaubild", "Bild", Erwartung.NICHT_UEBERNOMMEN, () -> {
            PdfBaukasten k = basis();
            int vorschau = k.bild(marke(49).length(), 1, l(marke(49)), false, "");
            k.seite(1).seitenZusatz("/Thumb " + vorschau + " 0 R");
            return k.bytes();
        });
        add(50, "signatur-beschriftung", "Signatur", Erwartung.NICHT_UEBERNOMMEN, () -> {
            PdfBaukasten k = basis();
            k.signatur(k.seite(1), "Signatur1", "Grund " + marke(50), "Ort Beispielstadt");
            return k.bytes();
        });
    }

    // ------------------------------------------------------------------------------------------ Quellen (51-52)

    private void quellen() {
        liste.add(new Stelle(51, "quell-dateiname", "Quelle", Erwartung.NICHT_UEBERNOMMEN,
                () -> basis().bytes(), b -> belegt(51, b), "dokument-" + marke(51) + ".pdf", null, null, null));
        liste.add(new Stelle(52, "quell-ordnername", "Quelle", Erwartung.NICHT_UEBERNOMMEN,
                () -> basis().bytes(), b -> belegt(52, b), null, "ordner-" + marke(52), null, null));
    }

    // ------------------------------------------------------------------------------------------ Markierter Inhalt (57)

    private void anhangAnmerkung() {
        add(58, "anhang-anmerkung", "Anhang", Erwartung.NICHT_UEBERNOMMEN, () -> {
            PdfBaukasten k = basis();
            int anlage = k.anhang("anlage.txt", l("Inhalt " + marke(58)));
            k.anhangAnmerkung(k.seite(1), anlage);
            return k.bytes();
        });
    }

    private void markierterInhalt() {
        // Gemessen an PDFBox 3.0.5: der Textauszug ersetzt den markierten Text durch /ActualText, die Marke ist also
        // Seitentext (und wird als Fund ersetzt); anders als /ActualText im Strukturbaum (Stelle 43).
        add(57, "actualtext-im-inhaltsstrom", "Strukturbaum", Erwartung.ERSETZT, () -> {
            PdfBaukasten k = basis();
            k.seite(1).roh("/Span << /ActualText " + lit(marke(57)) + " >> BDC").zeile(50, 520, 12, "Sichtbarer Text")
                    .roh("EMC");
            return k.bytes();
        });
    }

    // ------------------------------------------------------------------------------------------ Ablehnungen (53-56)

    private void abgelehnt() {
        liste.add(new Stelle(53, "verschluesselte-datei", "Ablehnung", Erwartung.M8,
                () -> BoesePdfs.verschluesselt(PdfVerschluesselung.Art.RC4_128, false, marke(53)),
                b -> PdfPruefLese.rohEnthaelt(b, "/Encrypt <<") && !PdfPruefLese.enthaelt(b, marke(53)), null, null,
                null, null));
        liste.add(new Stelle(54, "beschaedigte-datei", "Ablehnung", Erwartung.M7, () -> {
            PdfBaukasten k = PdfBaukasten.neu();
            k.seite().zeile(50, 700, 12, "Marke " + marke(54));
            return BoesePdfs.ersetzeLetzte(k.bytes(), "\nxref\n", "\nxxxx\n");
        }, b -> PdfPruefLese.rohEnthaelt(b, marke(54)) && !PdfPruefLese.rohEnthaelt(b, "\nxref\n"), null, null, null,
                null));
        liste.add(new Stelle(55, "externe-datei", "Ablehnung", Erwartung.M13, () -> {
            PdfBaukasten k = basis();
            k.stromRoh("<< /F << /Type /Filespec /F (" + BoesePdfs.EXTERN_NAME + ") >> /Length 0 >>", new byte[0]);
            return k.bytes();
        }, b -> PdfPruefLese.rohEnthaelt(b, "/F (" + BoesePdfs.EXTERN_NAME + ")") && !PdfPruefLese.enthaelt(b,
                marke(55)), null, null, BoesePdfs.EXTERN_NAME, l("Inhalt der externen Datei " + marke(55) + "\n")));
        add(56, "xfa-formular", "Ablehnung", Erwartung.M13, () -> basis().xfa("<xdp:xdp xmlns:xdp=\""
                + "http://ns.example.invalid/xdp\"><data>" + marke(56) + "</data></xdp:xdp>").bytes());
    }
}
