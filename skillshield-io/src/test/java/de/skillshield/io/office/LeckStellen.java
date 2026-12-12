package de.skillshield.io.office;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Stellenliste des Lecktests (datei-import-stufe1 T-1, Plan Kap. 8; AK-35): Je Stelle baut {@link Stelle#bau} eine
 * Datei, in der genau eine Marke an genau dieser Stelle steht, und {@link Stelle#erwartung} sagt, was das Produkt
 * spaeter tun muss. Die Liste ist eingefroren (Siegel in {@code DateiPruefstandSiegelTest}); ein Treffer im Pruefstand
 * aendert das Produkt, nie diese Liste.
 *
 * <p>Erwartungen: {@code ERSETZT} (die Marke steht in einer Einheit; sie ist ein Fund und wird ersetzt),
 * {@code ENTFERNT} (Eigenschaft: der Teil bleibt, sein Inhalt ist leer), {@code ABGELEHNT} (Datei abgelehnt, mit
 * Grund und Teilart), {@code RESTFUND} (die Stelle ist nicht ersetzbar; die Restsuche meldet M-14, solange der Fund
 * angewaehlt ist). Die Marke ist eine erfundene Adresse einer reservierten Domain, damit der Standard-Scanner sie als
 * Fund erkennt. Ein Name wie {@code lecktest-14@example.org} ist als Lesezeichen- oder Blattname in Word und Excel
 * nicht zulaessig; der Pruefstand prueft den Leser des Produkts, nicht Word oder Excel.
 */
public final class LeckStellen {

    /** Das Dateiformat der Stelle. */
    public enum Format { DOCX, XLSX }

    /** Das erwartete Verhalten des Produkts. */
    public enum Erwartung { ERSETZT, ENTFERNT, ABGELEHNT, RESTFUND }

    /**
     * Eine Stelle.
     *
     * @param id         Kennung, zum Beispiel {@code W-01}
     * @param format     Format
     * @param bereich    Kurzbeschreibung der Stelle
     * @param teil       Name des Archivteils, in dem die Marke steht
     * @param ort        {@code TEXT}, {@code ATTR:<Name>} oder {@code GETEILT:<Element>} (Marke ueber Laeufe verteilt)
     * @param vorkommen  Zahl der Vorkommen der Marke im Teil (DOM: Textknoten und Attributwerte, je Fund eins)
     * @param erwartung  erwartetes Verhalten
     * @param ablehnung  bei {@code ABGELEHNT}/{@code RESTFUND} die Meldung (M-n), sonst leer
     * @param teilart    bei M-13 die Teilart, sonst leer
     * @param bau        baut die Datei mit der Marke
     */
    public record Stelle(String id, Format format, String bereich, String teil, String ort, int vorkommen,
            Erwartung erwartung, String ablehnung, String teilart, Function<String, byte[]> bau) {
        @Override
        public String toString() {
            return "Stelle[" + id + "]";
        }
    }

    private LeckStellen() {
    }

    /** Die Marke der Stelle Nr. {@code nr} (1-basiert). */
    public static String marke(int nr) {
        return String.format("lecktest-%02d@example.org", nr);
    }

    private static Stelle w(String id, String bereich, String teil, String ort, int vorkommen, Erwartung e,
            String ablehnung, String teilart, Function<String, byte[]> bau) {
        return new Stelle(id, Format.DOCX, bereich, teil, ort, vorkommen, e, ablehnung, teilart, bau);
    }

    private static Stelle x(String id, String bereich, String teil, String ort, int vorkommen, Erwartung e,
            String ablehnung, String teilart, Function<String, byte[]> bau) {
        return new Stelle(id, Format.XLSX, bereich, teil, ort, vorkommen, e, ablehnung, teilart, bau);
    }

    private static OoxmlBaukasten.Docx docx() {
        return new OoxmlBaukasten.Docx().absatz("Betriebshandbuch Abrechnungsexport");
    }

    private static OoxmlBaukasten.Xlsx mappe(OoxmlBaukasten.Blatt[] blatt) {
        OoxmlBaukasten.Xlsx m = new OoxmlBaukasten.Xlsx();
        blatt[0] = m.blatt("Tabelle1");
        int i = m.gemeinsam("Ticket #48213");
        blatt[0].zelleText("A1", i);
        m.zaehleVerweis();
        return m;
    }

    private static byte[] mitTitelListe(byte[] archiv, String zusatz) {
        List<OoxmlBaukasten.Teil> teile = new ArrayList<>();
        for (OoxmlBaukasten.Teil t : BoeseArchive.entpacke(archiv)) {
            if (t.name().equals("docProps/app.xml")) {
                String xml = new String(t.daten(), StandardCharsets.UTF_8).replace("size=\"1\" baseType=\"lpstr\">",
                        "size=\"2\" baseType=\"lpstr\">").replace("</vt:vector></TitlesOfParts>",
                        "<vt:lpstr>" + OoxmlBaukasten.x(zusatz) + "</vt:lpstr></vt:vector></TitlesOfParts>");
                teile.add(new OoxmlBaukasten.Teil(t.name(), xml.getBytes(StandardCharsets.UTF_8)));
            } else {
                teile.add(t);
            }
        }
        return OoxmlBaukasten.zip(teile);
    }

    /** Die Stellen in fester Reihenfolge (Word, dann Excel); mindestens 40. */
    public static List<Stelle> alle() {
        List<Stelle> s = new ArrayList<>();
        // ---- Word, Text und Verweise
        s.add(w("W-01", "Absatz", "word/document.xml", "TEXT", 1, Erwartung.ERSETZT, "", "",
                m -> docx().absatz("Gemeldet von " + m).bytes()));
        s.add(w("W-02", "Tabellenzelle", "word/document.xml", "TEXT", 1, Erwartung.ERSETZT, "", "",
                m -> docx().tabelle(new String[][] {{"Melder", m}, {"Status", "offen"}}).bytes()));
        s.add(w("W-03", "Textfeld (DrawingML und VML-Ersatz)", "word/document.xml", "TEXT", 2, Erwartung.ABGELEHNT,
                "M-13", "OBJEKTE", m -> docx().textfeld(m).bytes()));
        s.add(w("W-04", "Kopfzeile erste Seite", "word/header1.xml", "TEXT", 1, Erwartung.ERSETZT, "", "",
                m -> docx().kopfzeile("first", m).bytes()));
        s.add(w("W-05", "Kopfzeile gerade Seiten", "word/header1.xml", "TEXT", 1, Erwartung.ERSETZT, "", "",
                m -> docx().kopfzeile("even", m).bytes()));
        s.add(w("W-06", "Kopfzeile ungerade Seiten", "word/header1.xml", "TEXT", 1, Erwartung.ERSETZT, "", "",
                m -> docx().kopfzeile("default", m).bytes()));
        s.add(w("W-07", "Fusszeile", "word/footer1.xml", "TEXT", 1, Erwartung.ERSETZT, "", "",
                m -> docx().fusszeileMitSeitenzahl("default", m + " Seite ").bytes()));
        s.add(w("W-08", "Fussnote", "word/footnotes.xml", "TEXT", 1, Erwartung.ERSETZT, "", "",
                m -> docx().fussnote("Siehe Notiz", m).bytes()));
        s.add(w("W-09", "Endnote", "word/endnotes.xml", "TEXT", 1, Erwartung.ERSETZT, "", "",
                m -> docx().endnote("Siehe Notiz", m).bytes()));
        s.add(w("W-10", "Text eines Hyperlinks", "word/document.xml", "TEXT", 1, Erwartung.ERSETZT, "", "",
                m -> docx().hyperlink("Quelle: ", m, "https://example.org/hilfe").bytes()));
        s.add(w("W-11", "Ziel eines Hyperlinks", "word/_rels/document.xml.rels", "ATTR:Target", 1,
                Erwartung.ERSETZT, "", "", m -> docx().hyperlink("Quelle: ", "Hilfeseite", "mailto:" + m).bytes()));
        s.add(w("W-12", "Feldanweisung", "word/document.xml", "TEXT", 1, Erwartung.ERSETZT, "", "",
                m -> docx().feld("Serienfeld: ", "MERGEFIELD " + m, "Feld").bytes()));
        s.add(w("W-13", "Text eines Inhaltssteuerelements", "word/document.xml", "TEXT", 1, Erwartung.ERSETZT, "",
                "", m -> docx().inhaltssteuerelement(m, "Kennung1", "Titel1").bytes()));
        s.add(w("W-14", "Marke (tag) eines Inhaltssteuerelements", "word/document.xml", "ATTR:val", 1,
                Erwartung.RESTFUND, "M-14", "", m -> docx().inhaltssteuerelement("Eingabe", m, "Titel2").bytes()));
        s.add(w("W-15", "Titel (alias) eines Inhaltssteuerelements", "word/document.xml", "ATTR:val", 1,
                Erwartung.RESTFUND, "M-14", "", m -> docx().inhaltssteuerelement("Eingabe", "Kennung3", m).bytes()));
        s.add(w("W-16", "Lesezeichenname", "word/document.xml", "ATTR:name", 1, Erwartung.RESTFUND, "M-14", "",
                m -> docx().lesezeichen(m, "Abschnitt").bytes()));
        s.add(w("W-17", "Alt-Text einer Form", "word/document.xml", "ATTR:descr", 1, Erwartung.ABGELEHNT, "M-13",
                "OBJEKTE", m -> docx().formMitAltText(m).bytes()));
        s.add(w("W-18", "Verweis auf eine Vorlage", "word/_rels/settings.xml.rels", "ATTR:Target", 1,
                Erwartung.ABGELEHNT, "M-13", "EXTERNE_VERWEISE",
                m -> docx().vorlage("file:///C:/Vorlagen/" + m + ".dotx").bytes()));
        // ---- Word, Eigenschaften
        String[][] kern = {{"creator", "Autor"}, {"lastModifiedBy", "zuletzt gespeichert von"}, {"title", "Titel"},
            {"subject", "Thema"}, {"keywords", "Schlagwoerter"}, {"category", "Kategorie"},
            {"description", "Beschreibung"}};
        int nr = 18;
        for (String[] k : kern) {
            nr++;
            s.add(w("W-" + nr, "Eigenschaft " + k[1], "docProps/core.xml", "TEXT", 1, Erwartung.ENTFERNT, "", "",
                    m -> docx().kern(k[0], m).bytes()));
        }
        s.add(w("W-26", "Eigenschaft Firma", "docProps/app.xml", "TEXT", 1, Erwartung.ENTFERNT, "", "",
                m -> docx().app("Company", m).bytes()));
        s.add(w("W-27", "Eigenschaft Manager", "docProps/app.xml", "TEXT", 1, Erwartung.ENTFERNT, "", "",
                m -> docx().app("Manager", m).bytes()));
        s.add(w("W-28", "Eigene Eigenschaft", "docProps/custom.xml", "TEXT", 1, Erwartung.ENTFERNT, "", "",
                m -> docx().eigene("Projekt", m).bytes()));
        // ---- Excel, Zellen
        s.add(x("X-01", "gemeinsame Zeichenfolge mit Formatierungsabschnitten", "xl/sharedStrings.xml", "GETEILT:si",
                1, Erwartung.ERSETZT, "", "", m -> {
                    OoxmlBaukasten.Blatt[] b = new OoxmlBaukasten.Blatt[1];
                    OoxmlBaukasten.Xlsx mp = mappe(b);
                    int i = mp.gemeinsamGeteilt(m.substring(0, 9), m.substring(9));
                    b[0].zelleText("A2", i);
                    mp.zaehleVerweis();
                    return mp.bytes();
                }));
        s.add(x("X-02", "gemeinsame Zeichenfolge", "xl/sharedStrings.xml", "TEXT", 1, Erwartung.ERSETZT, "", "",
                m -> {
                    OoxmlBaukasten.Blatt[] b = new OoxmlBaukasten.Blatt[1];
                    OoxmlBaukasten.Xlsx mp = mappe(b);
                    b[0].zelleText("A2", mp.gemeinsam("Melder " + m));
                    mp.zaehleVerweis();
                    return mp.bytes();
                }));
        s.add(x("X-03", "verwaiste gemeinsame Zeichenfolge", "xl/sharedStrings.xml", "TEXT", 1, Erwartung.ERSETZT,
                "", "", m -> {
                    OoxmlBaukasten.Blatt[] b = new OoxmlBaukasten.Blatt[1];
                    OoxmlBaukasten.Xlsx mp = mappe(b);
                    mp.gemeinsam(m);
                    return mp.bytes();
                }));
        s.add(x("X-04", "Inline-Text", "xl/worksheets/sheet1.xml", "TEXT", 1, Erwartung.ERSETZT, "", "", m -> {
            OoxmlBaukasten.Blatt[] b = new OoxmlBaukasten.Blatt[1];
            OoxmlBaukasten.Xlsx mp = mappe(b);
            b[0].zelleInline("A2", m);
            return mp.bytes();
        }));
        s.add(x("X-05", "Text-Ergebnis einer Zelle", "xl/worksheets/sheet1.xml", "TEXT", 1, Erwartung.ERSETZT, "",
                "", m -> {
                    OoxmlBaukasten.Blatt[] b = new OoxmlBaukasten.Blatt[1];
                    OoxmlBaukasten.Xlsx mp = mappe(b);
                    b[0].zelleErgebnis("A2", m);
                    return mp.bytes();
                }));
        s.add(x("X-06", "Blattname", "xl/workbook.xml", "ATTR:name", 1, Erwartung.RESTFUND, "M-14", "", m -> {
            OoxmlBaukasten.Xlsx mp = new OoxmlBaukasten.Xlsx().ohneEigenschaftsteile();
            OoxmlBaukasten.Blatt b = mp.blatt(m);
            b.zelleText("A1", mp.gemeinsam("Ticket #48213"));
            mp.zaehleVerweis();
            return mp.bytes();
        }));
        s.add(x("X-07", "ausgeblendetes Blatt", "xl/worksheets/sheet2.xml", "TEXT", 1, Erwartung.ERSETZT, "", "",
                m -> {
                    OoxmlBaukasten.Blatt[] b = new OoxmlBaukasten.Blatt[1];
                    OoxmlBaukasten.Xlsx mp = mappe(b);
                    mp.blatt("Intern").zustand("hidden").zelleInline("A1", m);
                    return mp.bytes();
                }));
        s.add(x("X-08", "ausgeblendete Zeile", "xl/worksheets/sheet1.xml", "TEXT", 1, Erwartung.ERSETZT, "", "",
                m -> {
                    OoxmlBaukasten.Blatt[] b = new OoxmlBaukasten.Blatt[1];
                    OoxmlBaukasten.Xlsx mp = mappe(b);
                    b[0].zelleInline("A2", m).zeileAusgeblendet(2);
                    return mp.bytes();
                }));
        s.add(x("X-09", "ausgeblendete Spalte", "xl/worksheets/sheet1.xml", "TEXT", 1, Erwartung.ERSETZT, "", "",
                m -> {
                    OoxmlBaukasten.Blatt[] b = new OoxmlBaukasten.Blatt[1];
                    OoxmlBaukasten.Xlsx mp = mappe(b);
                    b[0].zelleInline("B1", m).spalteAusgeblendet(2);
                    return mp.bytes();
                }));
        s.add(x("X-10", "definierter Name", "xl/workbook.xml", "ATTR:name", 1, Erwartung.RESTFUND, "M-14", "", m -> {
            OoxmlBaukasten.Blatt[] b = new OoxmlBaukasten.Blatt[1];
            OoxmlBaukasten.Xlsx mp = mappe(b);
            return mp.definierterName(m, "Tabelle1!$A$1").bytes();
        }));
        s.add(x("X-11", "Ziel eines Hyperlinks", "xl/worksheets/_rels/sheet1.xml.rels", "ATTR:Target", 1,
                Erwartung.ERSETZT, "", "", m -> {
                    OoxmlBaukasten.Blatt[] b = new OoxmlBaukasten.Blatt[1];
                    OoxmlBaukasten.Xlsx mp = mappe(b);
                    b[0].hyperlink("A1", "mailto:" + m);
                    return mp.bytes();
                }));
        s.add(x("X-12", "Datenpruefliste", "xl/worksheets/sheet1.xml", "TEXT", 1, Erwartung.RESTFUND, "M-14", "",
                m -> {
                    OoxmlBaukasten.Blatt[] b = new OoxmlBaukasten.Blatt[1];
                    OoxmlBaukasten.Xlsx mp = mappe(b);
                    b[0].datenpruefliste("B2", "eins," + m);
                    return mp.bytes();
                }));
        s.add(x("X-13", "Kopfzeile der Druckansicht", "xl/worksheets/sheet1.xml", "TEXT", 1, Erwartung.RESTFUND,
                "M-14", "", m -> {
                    OoxmlBaukasten.Blatt[] b = new OoxmlBaukasten.Blatt[1];
                    OoxmlBaukasten.Xlsx mp = mappe(b);
                    b[0].druckkopf(m, "Seite &P");
                    return mp.bytes();
                }));
        s.add(x("X-14", "Fusszeile der Druckansicht", "xl/worksheets/sheet1.xml", "TEXT", 1, Erwartung.RESTFUND,
                "M-14", "", m -> {
                    OoxmlBaukasten.Blatt[] b = new OoxmlBaukasten.Blatt[1];
                    OoxmlBaukasten.Xlsx mp = mappe(b);
                    b[0].druckkopf("Betriebshandbuch", m);
                    return mp.bytes();
                }));
        // ---- Excel, Eigenschaften
        nr = 14;
        for (String[] k : kern) {
            nr++;
            s.add(x("X-" + nr, "Eigenschaft " + k[1], "docProps/core.xml", "TEXT", 1, Erwartung.ENTFERNT, "", "",
                    m -> {
                        OoxmlBaukasten.Blatt[] b = new OoxmlBaukasten.Blatt[1];
                        return mappe(b).kern(k[0], m).bytes();
                    }));
        }
        s.add(x("X-22", "Eigenschaft Firma", "docProps/app.xml", "TEXT", 1, Erwartung.ENTFERNT, "", "", m -> {
            OoxmlBaukasten.Blatt[] b = new OoxmlBaukasten.Blatt[1];
            return mappe(b).app("Company", m).bytes();
        }));
        s.add(x("X-23", "Eigenschaft Manager", "docProps/app.xml", "TEXT", 1, Erwartung.ENTFERNT, "", "", m -> {
            OoxmlBaukasten.Blatt[] b = new OoxmlBaukasten.Blatt[1];
            return mappe(b).app("Manager", m).bytes();
        }));
        s.add(x("X-24", "Eigene Eigenschaft", "docProps/custom.xml", "TEXT", 1, Erwartung.ENTFERNT, "", "", m -> {
            OoxmlBaukasten.Blatt[] b = new OoxmlBaukasten.Blatt[1];
            return mappe(b).eigene("Projekt", m).bytes();
        }));
        s.add(x("X-25", "Eigenschaft Liste der Blattnamen", "docProps/app.xml", "TEXT", 1, Erwartung.ENTFERNT, "",
                "", m -> {
                    OoxmlBaukasten.Blatt[] b = new OoxmlBaukasten.Blatt[1];
                    return mitTitelListe(mappe(b).bytes(), m);
                }));
        return s;
    }
}
