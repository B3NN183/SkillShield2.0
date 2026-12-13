package de.skillshield.io.office;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.Dateiformat;
import de.skillshield.io.Teilart;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Die festen Regeln fuer Office-Pakete (datei-import-stufe1 T-4, D-7, D-24, Plan Kap. 6.3; AK-28, AK-29, AK-30,
 * AK-31): Positivliste der Teile nach Inhaltstyp, zulaessige Verweistypen je Quellteil, zulaessige Namensraeume und
 * die Tabelle der technischen Formen. Alles hier ist reine Logik ohne Dateizugriff.
 *
 * <p><b>Positivliste der Teile.</b> Es gibt keinen zugelassenen Binaerteil; jeder zugelassene Teil ist XML und wird
 * ganz gelesen. Ein Teil, dessen Inhaltstyp nicht in der Liste steht, laesst die Datei scheitern (M-9 bei Makros und
 * ActiveX, sonst M-13 mit der Teilart nach Stichwort im Typ; unbekannte Teile sind "sonstiges"; die Meldung nennt nie
 * einen Teilnamen).
 * <table>
 * <caption>Positivliste</caption>
 * <tr><th>Rolle</th><th>docx</th><th>xlsx</th><th>Regel</th></tr>
 * <tr><td>HAUPTTEIL</td><td>document.main</td><td>sheet.main</td><td>durchsucht und ersetzt</td></tr>
 * <tr><td>TEXT</td><td>header, footer, footnotes, endnotes</td><td>worksheet, sharedStrings</td>
 * <td>durchsucht und ersetzt</td></tr>
 * <tr><td>FORMAT</td><td>styles, stylesWithEffects, settings, webSettings, fontTable, numbering, theme</td>
 * <td>styles, theme</td><td>byte-gleich uebernommen, Restsuche</td></tr>
 * <tr><td>HUELLE</td><td>[Content_Types].xml, .rels</td><td>ebenso</td>
 * <td>uebernommen (Hyperlink-Ziele ersetzt), Restsuche</td></tr>
 * <tr><td>KERN, ERWEITERT, BENUTZERDEFINIERT</td><td>core, app, custom</td><td>ebenso</td>
 * <td>geleert (feste leere Wurzel)</td></tr>
 * <tr><td>Kommentare, Personen</td><td>comments*, people</td><td>comments, threadedComments, persons</td>
 * <td>M-13 Kommentare</td></tr>
 * <tr><td>Bilder</td><td>image/*, Miniaturansicht</td><td>ebenso</td><td>M-13 Bilder</td></tr>
 * <tr><td>Diagramme, Objekte</td><td>chart, diagram*, embeddings, vml, drawing</td><td>ebenso</td>
 * <td>M-13 Diagramme oder Objekte</td></tr>
 * <tr><td>Makros</td><td>vbaProject, activeX, macroEnabled</td><td>ebenso</td><td>M-9</td></tr>
 * <tr><td>Extern</td><td>externalLink, externe Verweise ausser Hyperlink</td><td>ebenso</td>
 * <td>M-13 externe Verweise</td></tr>
 * <tr><td>Formeln</td><td>-</td><td>calcChain, f in Zellen</td><td>M-13 Formeln</td></tr>
 * <tr><td>Aenderungen</td><td>-</td><td>revisionHeaders, revisionLog</td><td>M-13 Aenderungen</td></tr>
 * <tr><td>Sonstiges</td><td>customXml, glossary, eingebettete Schriften, alles andere</td>
 * <td>table, pivot*, connections, printerSettings, customXml, alles andere</td><td>M-13 sonstiges</td></tr>
 * </table>
 *
 * <p><b>Verweise.</b> Je Quellteil sind nur bestimmte Verweistypen zugelassen ({@link #verweisTypErlaubt}); ein
 * externer Verweis ist nur vom Typ Hyperlink zugelassen (sonst M-13 "externe Verweise"); der Hyperlink-Zielwert wird
 * wie Text durchsucht und ersetzt.
 *
 * <p><b>Namensraeume.</b> Nur Namensraeume der festen Herstellerpraefixe sind zulaessig, in Deklarationen, Elementen
 * und Attributen: {@code http://schemas.openxmlformats.org/}, {@code http://schemas.microsoft.com/office/},
 * {@code http://purl.org/dc/}, {@code http://www.w3.org/XML/1998/namespace},
 * {@code http://www.w3.org/2001/XMLSchema-instance}, {@code urn:schemas-microsoft-com:}; jeder andere ist
 * M-13 "sonstiges" (Grenze G-24).
 *
 * <p><b>Technische Formen (D-24 c).</b> {@link #technischeForm} ist die Tabelle Element/Attribut -&gt; Form. Nur ein
 * Wert mit genau dieser Form darf die Restsuche auslassen; jeder andere Wert wird durchsucht. Die Tabelle:
 * <ul>
 * <li>Word: {@code w:rsid*} und {@code w:rsid/@w:val}, {@code w:rsidRoot/@w:val}, {@code w14:paraId},
 * {@code w14:textId}: genau acht Hexadezimalziffern; {@code r:id}, {@code r:embed}: Kennung eines vorhandenen
 * Verweises des Teils; {@code w:compatSetting/@w:uri}: genau {@code http://schemas.microsoft.com/office/word}
 * (die Messung T-1 zeigte, dass dieser Wert vom Scanner als Adresse erkannt wird).</li>
 * <li>Excel (nur Elemente im Tabellen-Namensraum einer {@code .xlsx}, gebunden an die Grenzen von Excel, T-6):
 * {@code c/@r} Zellbezug (Spalte bis XFD, Zeile 1 bis 1.048.576), {@code row/@r} Zeile, {@code row/@spans}
 * Spaltenpaare (1 bis 16.384), {@code c/@s} Zellformat (0 bis 65.535), {@code c/@t} einer der Zelltypen,
 * {@code col/@min} und {@code col/@max} Spalte (1 bis 16.384). Die Regel fuer {@code v} einer Zahl-, Datums-,
 * Wahrheits- oder Fehlerzelle braucht die Zelle und steht in {@link ExcelRegeln#zellwertForm}; sie gilt nur, wenn der
 * Wert die strenge Form des Zelltyps hat.</li>
 * </ul>
 */
public final class Paketregeln {

    /** Namensraum von WordprocessingML. */
    public static final String NS_WORD = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";

    /** Namensraum von Word 2010 (paraId, textId). */
    public static final String NS_WORD14 = "http://schemas.microsoft.com/office/word/2010/wordml";

    /** Namensraum von SpreadsheetML. */
    public static final String NS_TABELLE = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";

    /** Namensraum der Verweise zwischen Dokumentteilen ({@code r:id}). */
    public static final String NS_VERWEIS =
            "http://schemas.openxmlformats.org/officeDocument/2006/relationships";

    /** Namensraum der Inhaltstypen. */
    public static final String NS_INHALTSTYPEN = "http://schemas.openxmlformats.org/package/2006/content-types";

    /** Namensraum der Beziehungsteile ({@code .rels}). */
    public static final String NS_BEZIEHUNGEN = "http://schemas.openxmlformats.org/package/2006/relationships";

    /** Wurzel der Verweistypen des Office-Dokuments. */
    public static final String VERWEIS_TYP = NS_VERWEIS + "/";

    /** Wurzel der Verweistypen des Pakets. */
    public static final String PAKET_VERWEIS_TYP = NS_BEZIEHUNGEN + "/";

    /** Typ des Verweises auf den Hauptteil. */
    public static final String TYP_HAUPTTEIL = VERWEIS_TYP + "officeDocument";

    /** Typ eines Hyperlinks. */
    public static final String TYP_HYPERLINK = VERWEIS_TYP + "hyperlink";

    private static final String WP = "application/vnd.openxmlformats-officedocument.wordprocessingml.";
    private static final String SP = "application/vnd.openxmlformats-officedocument.spreadsheetml.";
    private static final String THEME = "application/vnd.openxmlformats-officedocument.theme+xml";
    private static final String RELS = "application/vnd.openxmlformats-package.relationships+xml";
    private static final String KERN = "application/vnd.openxmlformats-package.core-properties+xml";
    private static final String ERWEITERT = "application/vnd.openxmlformats-officedocument.extended-properties+xml";
    private static final String BENUTZER = "application/vnd.openxmlformats-officedocument.custom-properties+xml";

    private static final Set<String> NAMENSRAUM_PRAEFIXE = Set.of("http://schemas.openxmlformats.org/",
            "http://schemas.microsoft.com/office/", "http://purl.org/dc/", "http://www.w3.org/XML/1998/namespace",
            "http://www.w3.org/2001/XMLSchema-instance", "urn:schemas-microsoft-com:");

    /** Rolle eines zugelassenen Teils im Paket. */
    public enum Rolle {
        /** Hauptteil: durchsucht und ersetzt. */
        HAUPTTEIL,
        /** Textteil: durchsucht und ersetzt. */
        TEXT,
        /** Formatteil: byte-gleich uebernommen, Restsuche. */
        FORMAT,
        /** Huelle ({@code [Content_Types].xml}, {@code .rels}): uebernommen, Hyperlink-Ziele ersetzt. */
        HUELLE,
        /** Kerneigenschaften: geleert. */
        KERN,
        /** Erweiterte Eigenschaften: geleert. */
        ERWEITERT,
        /** Benutzerdefinierte Eigenschaften: geleert. */
        BENUTZERDEFINIERT,
        /** Nicht zugelassen. */
        ABGELEHNT;

        /** Ob der Teil durchsucht und ersetzt wird. */
        public boolean durchsucht() {
            return this == HAUPTTEIL || this == TEXT;
        }

        /** Ob der Inhalt des Teils beim Schreiben durch eine feste leere Wurzel ersetzt wird. */
        public boolean geleert() {
            return this == KERN || this == ERWEITERT || this == BENUTZERDEFINIERT;
        }
    }

    /**
     * Die Einstufung eines Teils: bei {@link Rolle#ABGELEHNT} sind {@code grund} ({@code MAKROS} oder
     * {@code NICHT_GEPRUEFT}) und bei {@code NICHT_GEPRUEFT} die {@code teilart} gesetzt, sonst {@code null}.
     */
    public record Einstufung(Rolle rolle, Ablehnung grund, Teilart teilart) {
    }

    private static final Map<String, Rolle> DOCX = Map.ofEntries(Map.entry(WP + "document.main+xml", Rolle.HAUPTTEIL),
            Map.entry(WP + "header+xml", Rolle.TEXT), Map.entry(WP + "footer+xml", Rolle.TEXT),
            Map.entry(WP + "footnotes+xml", Rolle.TEXT), Map.entry(WP + "endnotes+xml", Rolle.TEXT),
            Map.entry(WP + "styles+xml", Rolle.FORMAT), Map.entry(WP + "settings+xml", Rolle.FORMAT),
            Map.entry(WP + "webSettings+xml", Rolle.FORMAT), Map.entry(WP + "fontTable+xml", Rolle.FORMAT),
            Map.entry(WP + "numbering+xml", Rolle.FORMAT),
            Map.entry("application/vnd.ms-word.stylesWithEffects+xml", Rolle.FORMAT),
            Map.entry(THEME, Rolle.FORMAT), Map.entry(RELS, Rolle.HUELLE), Map.entry(KERN, Rolle.KERN),
            Map.entry(ERWEITERT, Rolle.ERWEITERT), Map.entry(BENUTZER, Rolle.BENUTZERDEFINIERT));

    private static final Map<String, Rolle> XLSX = Map.ofEntries(Map.entry(SP + "sheet.main+xml", Rolle.HAUPTTEIL),
            Map.entry(SP + "worksheet+xml", Rolle.TEXT), Map.entry(SP + "sharedStrings+xml", Rolle.TEXT),
            Map.entry(SP + "styles+xml", Rolle.FORMAT), Map.entry(THEME, Rolle.FORMAT),
            Map.entry(RELS, Rolle.HUELLE), Map.entry(KERN, Rolle.KERN), Map.entry(ERWEITERT, Rolle.ERWEITERT),
            Map.entry(BENUTZER, Rolle.BENUTZERDEFINIERT));

    private Paketregeln() {
    }

    private static String klein(String s) {
        return s.toLowerCase(Locale.ROOT);
    }

    /** Der Inhaltstyp des Hauptteils des Formats. */
    public static String hauptteilTyp(Dateiformat format) {
        return format == Dateiformat.DOCX ? WP + "document.main+xml" : SP + "sheet.main+xml";
    }

    /** Ob der Inhaltstyp einer makrofaehigen Datei oder einem Makro-Teil gehoert (M-9). */
    public static boolean makroTyp(String typ) {
        String t = klein(typ);
        return t.contains("vba") || t.contains("activex") || t.contains("macroenabled") || t.contains("macrosheet");
    }

    /**
     * Stuft einen Teil nach seinem Inhaltstyp ein (Gross-/Kleinschreibung des Typs zaehlt nicht).
     *
     * @param inhaltstyp der Inhaltstyp aus {@code [Content_Types].xml}
     * @param format     {@code DOCX} oder {@code XLSX}
     * @return die Rolle; bei {@link Rolle#ABGELEHNT} Grund und Teilart
     */
    public static Einstufung einstufen(String inhaltstyp, Dateiformat format) {
        Map<String, Rolle> liste = format == Dateiformat.DOCX ? DOCX : XLSX;
        for (Map.Entry<String, Rolle> e : liste.entrySet()) {
            if (e.getKey().equalsIgnoreCase(inhaltstyp)) {
                return new Einstufung(e.getValue(), null, null);
            }
        }
        return abgelehnt(inhaltstyp);
    }

    /**
     * Grund und Teilart eines nicht zugelassenen Teils oder Verweistyps nach Stichwort im Typ (Inhaltstyp oder
     * Verweistyp): Makros M-9, sonst M-13 mit Teilart; was kein Stichwort trifft, ist "sonstiges".
     */
    public static Einstufung abgelehnt(String typ) {
        String t = klein(typ);
        if (makroTyp(t)) {
            return new Einstufung(Rolle.ABGELEHNT, Ablehnung.MAKROS, null);
        }
        Teilart art;
        if (t.startsWith("image/") || t.contains("/image") || t.contains("thumbnail")) {
            art = Teilart.BILDER;
        } else if (t.contains("comment") || t.contains("people") || t.contains("person")) {
            art = Teilart.KOMMENTARE;
        } else if (t.contains("revision") || t.contains("trackedchange")) {
            art = Teilart.AENDERUNGEN;
        } else if (t.contains("calcchain")) {
            art = Teilart.FORMELN;
        } else if (t.contains("externallink")) {
            art = Teilart.EXTERNE_VERWEISE;
        } else if (t.contains("chart") || t.contains("diagram") || t.contains("drawing") || t.contains("oleobject")
                || t.endsWith("/package") || t.endsWith(".package") || t.contains("control")) {
            art = Teilart.OBJEKTE;
        } else {
            art = Teilart.SONSTIGES;
        }
        return new Einstufung(Rolle.ABGELEHNT, Ablehnung.NICHT_GEPRUEFT, art);
    }

    /**
     * Ob der Verweistyp von diesem Quellteil aus zugelassen ist.
     *
     * @param quelle  die Rolle des Quellteils; {@code null} fuer das Paket selbst ({@code _rels/.rels})
     * @param format  das Format
     * @param typ     der Verweistyp
     */
    public static boolean verweisTypErlaubt(Rolle quelle, Dateiformat format, String typ) {
        if (quelle == null) {
            return typ.equals(TYP_HAUPTTEIL) || typ.equals(PAKET_VERWEIS_TYP + "metadata/core-properties")
                    || typ.equals(VERWEIS_TYP + "extended-properties") || typ.equals(VERWEIS_TYP + "custom-properties");
        }
        if (quelle == Rolle.HAUPTTEIL || quelle == Rolle.TEXT) {
            if (typ.equals(TYP_HYPERLINK)) {
                return !(quelle == Rolle.HAUPTTEIL && format == Dateiformat.XLSX);
            }
        }
        if (quelle != Rolle.HAUPTTEIL) {
            return false;
        }
        if (format == Dateiformat.DOCX) {
            return Set.of("styles", "settings", "webSettings", "fontTable", "numbering", "theme", "header", "footer",
                    "footnotes", "endnotes").contains(nachWurzel(typ, VERWEIS_TYP))
                    || typ.equals("http://schemas.microsoft.com/office/2007/relationships/stylesWithEffects");
        }
        return Set.of("worksheet", "sharedStrings", "styles", "theme").contains(nachWurzel(typ, VERWEIS_TYP));
    }

    /**
     * Der Inhaltstyp, den das Ziel eines internen Verweises dieses Typs haben muss (S-1 a, feste Tabelle). Damit passen
     * Verweistyp, Inhaltstyp und Rolle des Ziels zusammen; {@code null}: kein interner Verweis dieses Typs zulaessig.
     */
    public static String zielTyp(Dateiformat format, String verweisTyp) {
        if (verweisTyp.equals(TYP_HAUPTTEIL)) {
            return hauptteilTyp(format);
        }
        if (verweisTyp.equals(PAKET_VERWEIS_TYP + "metadata/core-properties")) {
            return KERN;
        }
        if (verweisTyp.equals(VERWEIS_TYP + "extended-properties")) {
            return ERWEITERT;
        }
        if (verweisTyp.equals(VERWEIS_TYP + "custom-properties")) {
            return BENUTZER;
        }
        if (verweisTyp.equals("http://schemas.microsoft.com/office/2007/relationships/stylesWithEffects")) {
            return format == Dateiformat.DOCX ? "application/vnd.ms-word.stylesWithEffects+xml" : null;
        }
        String name = nachWurzel(verweisTyp, VERWEIS_TYP);
        if (name.equals("theme")) {
            return THEME;
        }
        String vorsatz = format == Dateiformat.DOCX ? WP : SP;
        boolean word = format == Dateiformat.DOCX;
        return switch (name) {
            case "styles" -> vorsatz + "styles+xml";
            case "settings", "webSettings", "fontTable", "numbering", "header", "footer", "footnotes", "endnotes" ->
                word ? vorsatz + name + "+xml" : null;
            case "worksheet" -> word ? null : vorsatz + "worksheet+xml";
            case "sharedStrings" -> word ? null : vorsatz + "sharedStrings+xml";
            default -> null;
        };
    }

    /** Die Eigenschafts-Rolle, die ein Verweis dieses Typs seinem Ziel gibt, sonst {@code null} (S-1 c). */
    public static Rolle eigenschaftsRolle(String verweisTyp) {
        if (verweisTyp.equals(PAKET_VERWEIS_TYP + "metadata/core-properties")) {
            return Rolle.KERN;
        }
        if (verweisTyp.equals(VERWEIS_TYP + "extended-properties")) {
            return Rolle.ERWEITERT;
        }
        return verweisTyp.equals(VERWEIS_TYP + "custom-properties") ? Rolle.BENUTZERDEFINIERT : null;
    }

    /** Der feste Inhaltstyp der Standard-Endungen {@code rels} und {@code xml}; sonst {@code null} (S-2). */
    public static String standardEndungTyp(String endungKlein) {
        return switch (endungKlein) {
            case "rels" -> RELS;
            case "xml" -> "application/xml";
            default -> null;
        };
    }

    /** Eine uebliche Kennung eines Verweises: {@code rId} und hoechstens sechs Ziffern (S-2, G-33). */
    public static boolean verweisIdUeblich(String id) {
        return id.startsWith("rId") && id.length() > 3 && id.length() <= 9 && ziffern(id.substring(3));
    }

    /**
     * Ob der Teilname zu den ueblichen Namen des Formats gehoert (S-2, G-33): feste Namen und nummerierte Muster
     * ({@code header<N>}, {@code footer<N>}, {@code theme<N>}, {@code sheet<N>}, N hoechstens sechs Ziffern; fuer
     * Kopf- und Fusszeilen auch die Pruefstandsform {@code headerx<N>}, {@code footerx<N>}). Gross-/Kleinschreibung
     * zaehlt hier.
     */
    public static boolean teilNameUeblich(Dateiformat format, String name) {
        if (name.equals("docProps/core.xml") || name.equals("docProps/app.xml") || name.equals("docProps/custom.xml")) {
            return true;
        }
        if (format == Dateiformat.DOCX) {
            return Set.of("word/document.xml", "word/footnotes.xml", "word/endnotes.xml", "word/styles.xml",
                    "word/stylesWithEffects.xml", "word/settings.xml", "word/webSettings.xml",
                    "word/fontTable.xml", "word/numbering.xml").contains(name)
                    || nummeriert(name, "word/header", true) || nummeriert(name, "word/footer", true)
                    || nummeriert(name, "word/theme/theme", false);
        }
        return Set.of("xl/workbook.xml", "xl/sharedStrings.xml", "xl/styles.xml").contains(name)
                || nummeriert(name, "xl/worksheets/sheet", false) || nummeriert(name, "xl/theme/theme", false);
    }

    private static boolean nummeriert(String name, String vorsatz, boolean mitX) {
        if (!name.startsWith(vorsatz) || !name.endsWith(".xml")) {
            return false;
        }
        String mitte = name.substring(vorsatz.length(), name.length() - 4);
        if (mitX && mitte.startsWith("x")) {
            mitte = mitte.substring(1);
        }
        return mitte.length() <= 6 && ziffern(mitte);
    }

    private static String nachWurzel(String typ, String wurzel) {
        return typ.startsWith(wurzel) ? typ.substring(wurzel.length()) : "";
    }

    /**
     * Die Namensraeume, die in echten Word-Dateien vorkommen, mit ihrer ganzen Adresse (datei-import-stufe1 T-5, V-1,
     * D-24 a). Nur ein Namensraum, der genau so in der Liste steht, darf die Restsuche auslassen; jeder andere, auch
     * einer unter den festen Praefixen, wird als Text durchsucht, weil sein Rest ein freier Text sein koennte.
     */
    private static final Set<String> BEKANNTE_NAMENSRAEUME = Set.of(
            "http://schemas.openxmlformats.org/wordprocessingml/2006/main",
            "http://schemas.openxmlformats.org/spreadsheetml/2006/main",
            "http://schemas.openxmlformats.org/officeDocument/2006/relationships",
            "http://schemas.openxmlformats.org/officeDocument/2006/math",
            "http://schemas.openxmlformats.org/officeDocument/2006/sharedTypes",
            "http://schemas.openxmlformats.org/officeDocument/2006/docPropsVTypes",
            "http://schemas.openxmlformats.org/officeDocument/2006/extended-properties",
            "http://schemas.openxmlformats.org/officeDocument/2006/custom-properties",
            "http://schemas.openxmlformats.org/drawingml/2006/main",
            "http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing",
            "http://schemas.openxmlformats.org/drawingml/2006/picture",
            "http://schemas.openxmlformats.org/drawingml/2006/chart",
            "http://schemas.openxmlformats.org/drawingml/2006/spreadsheetDrawing",
            "http://schemas.openxmlformats.org/markup-compatibility/2006",
            "http://schemas.openxmlformats.org/package/2006/relationships",
            "http://schemas.openxmlformats.org/package/2006/content-types",
            "http://schemas.openxmlformats.org/package/2006/metadata/core-properties",
            "http://schemas.microsoft.com/office/word/2006/wordml",
            "http://schemas.microsoft.com/office/word/2010/wordml",
            "http://schemas.microsoft.com/office/word/2012/wordml",
            "http://schemas.microsoft.com/office/word/2015/wordml/symex",
            "http://schemas.microsoft.com/office/word/2016/wordml/cid",
            "http://schemas.microsoft.com/office/word/2018/wordml",
            "http://schemas.microsoft.com/office/word/2018/wordml/cex",
            "http://schemas.microsoft.com/office/word/2010/wordprocessingShape",
            "http://schemas.microsoft.com/office/word/2010/wordprocessingGroup",
            "http://schemas.microsoft.com/office/word/2010/wordprocessingCanvas",
            "http://schemas.microsoft.com/office/word/2010/wordprocessingInk",
            "http://schemas.microsoft.com/office/drawing/2010/main",
            "http://schemas.microsoft.com/office/spreadsheetml/2009/9/main",
            "http://schemas.microsoft.com/office/spreadsheetml/2009/9/ac",
            "http://schemas.microsoft.com/office/spreadsheetml/2010/11/main",
            "http://schemas.microsoft.com/office/spreadsheetml/2010/11/ac",
            // Erweitert durch datei-import-stufe1 T-6: Adressen, die jede Excel-Datei traegt (Messung am Korpus)
            "http://schemas.microsoft.com/office/excel/2006/main",
            "http://schemas.microsoft.com/office/spreadsheetml/2014/revision",
            "http://schemas.microsoft.com/office/spreadsheetml/2015/revision2",
            "http://schemas.microsoft.com/office/spreadsheetml/2016/revision3",
            "http://schemas.microsoft.com/office/spreadsheetml/2016/revision6",
            "http://schemas.microsoft.com/office/spreadsheetml/2016/revision9",
            "http://schemas.microsoft.com/office/spreadsheetml/2016/revision10",
            "http://purl.org/dc/elements/1.1/", "http://purl.org/dc/terms/", "http://purl.org/dc/dcmitype/",
            "http://www.w3.org/XML/1998/namespace", "http://www.w3.org/2001/XMLSchema-instance",
            "urn:schemas-microsoft-com:vml", "urn:schemas-microsoft-com:office:office",
            "urn:schemas-microsoft-com:office:word", "urn:schemas-microsoft-com:office:excel");

    /** Namensraum der Markup-Kompatibilitaet ({@code mc:AlternateContent}). */
    public static final String NS_KOMPATIBILITAET = "http://schemas.openxmlformats.org/markup-compatibility/2006";

    /**
     * Ob die Adresse genau eine der bekannten Namensraum-Adressen ist (T-5, V-1). Eine andere Adresse ist ein
     * moeglicher verdeckter Kanal und wird von der Restsuche wie Text durchsucht; fuer eine zulaessige, aber
     * unbekannte Adresse gilt Grenze G-36.
     */
    public static boolean namensraumBekannt(String uri) {
        return BEKANNTE_NAMENSRAEUME.contains(uri);
    }

    /** Ob der Namensraum zu den festen Herstellerpraefixen gehoert (leer = kein Namensraum, zulaessig). */
    public static boolean namensraumZulaessig(String uri) {
        if (uri.isEmpty()) {
            return true;
        }
        for (String p : NAMENSRAUM_PRAEFIXE) {
            if (uri.startsWith(p)) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ feste Standardstellen (T-6)

    /** Namensraum von DrawingML (Design). */
    private static final String NS_DESIGN = "http://schemas.openxmlformats.org/drawingml/2006/main";

    /**
     * Ob das Attribut an dieser Stelle einen Standardnamen tragen kann (datei-import-stufe1 T-6, D-24, S-3): Format-
     * name, Formatverweis und Schriftname. Die Stelle ist mit ihrem Elternelement festgelegt ({@code w:name} nur unter
     * {@code w:style}, nie unter {@code w:ffData}, wo es einen Formularfeldnamen traegt). Das allein macht einen Wert
     * noch nicht zum Standardwert: Die Restsuche nimmt ihn nur dann aus der Teilwort-Suche, wenn er zusaetzlich auf
     * der Liste der eingebauten Namen steht ({@link #eingebaut}). Jede Office-Datei traegt dort Namen wie
     * "Normal", "Table Grid", "Calibri" oder "Office"; die Teilwort-Suche wuerde sie als Teil eines Mehrwort-Fundes
     * ("Office Support") treffen und das Speichern sperren (Grenze G-40).
     *
     * @param format       das Format
     * @param elementNs    Namensraum des Elements
     * @param eltern       lokaler Name des Elternelements ({@code ""} fuer die Wurzel)
     * @param element      lokaler Name des Elements
     * @param attributNs   Namensraum des Attributs (leer, wenn keiner)
     * @param attribut     lokaler Name des Attributs
     */
    public static boolean standardStelle(Dateiformat format, String elementNs, String eltern, String element,
            String attributNs, String attribut) {
        if (elementNs.equals(NS_DESIGN) && attributNs.isEmpty()) {
            return (attribut.equals("name") && DESIGN_SCHEMA.contains(element)
                    && (eltern.isEmpty() || eltern.equals("themeElements")))
                    || (attribut.equals("typeface") && DESIGN_SCHRIFT.contains(element)
                    && DESIGN_SCHRIFT_ELTERN.contains(eltern));
        }
        if (format == Dateiformat.DOCX && elementNs.equals(NS_WORD) && attributNs.equals(NS_WORD)) {
            return switch (element) {
                case "style" -> eltern.equals("styles") && (attribut.equals("styleId") || attribut.equals("type"));
                case "font" -> eltern.equals("fonts") && attribut.equals("name");
                case "lsdException" -> eltern.equals("latentStyles") && attribut.equals("name");
                case "name", "basedOn", "next", "link" -> eltern.equals("style") && attribut.equals("val");
                case "altName" -> eltern.equals("font") && attribut.equals("val");
                case "pStyle" -> eltern.equals("pPr") && attribut.equals("val");
                case "rStyle" -> eltern.equals("rPr") && attribut.equals("val");
                case "tblStyle" -> eltern.equals("tblPr") && attribut.equals("val");
                case "rFonts" -> eltern.equals("rPr") && WORD_SCHRIFTEN.contains(attribut);
                default -> false;
            };
        }
        if (format == Dateiformat.XLSX && elementNs.equals(NS_TABELLE) && attributNs.isEmpty()) {
            return switch (element) {
                case "cellStyle" -> eltern.equals("cellStyles") && attribut.equals("name");
                case "tableStyle" -> eltern.equals("tableStyles") && attribut.equals("name");
                case "name", "scheme" -> eltern.equals("font") && attribut.equals("val");
                case "rFont" -> eltern.equals("rPr") && attribut.equals("val");
                default -> false;
            };
        }
        return false;
    }

    /**
     * Die Namen, die jede Office-Datei selbst traegt (S-3, G-40; verlegt aus {@code Restsuche} durch
     * datei-import-stufe1 T-7): eingebaute Format-, Schrift- und Designnamen von Word und Excel, deutsch und
     * englisch, in Normalform. Nur ein Wert, der ganz einem dieser Namen gleicht und an einer Standardstelle steht,
     * wird von der Restsuche nicht nach Teilwoertern durchsucht. Die Liste ist klein und enthaelt nur ganze Namen
     * eingebauter Formate und Schriften, nie ein einzelnes Wort wie "Roman" oder "Light" fuer sich: ein Wort, das ein
     * Nachname sein kann, ist kein Eintrag.
     */
    private static final Set<String> EINGEBAUTE_NAMEN = eingebauteNamen();

    private static Set<String> eingebauteNamen() {
        Set<String> s = new java.util.HashSet<>(java.util.List.of(
                // Schriften und Design
                "calibri", "calibri light", "cambria", "aptos", "aptos display", "aptos narrow", "arial",
                "times new roman", "courier new", "verdana", "tahoma", "segoe ui", "symbol", "wingdings", "office",
                "office theme", "office design",
                // Formattypen
                "paragraph", "character", "table", "numbering",
                // Word-Formate
                "normal", "standard", "default paragraph font", "table normal", "table grid", "no list", "header",
                "footer", "footnote text", "footnote reference", "endnote text", "endnote reference", "hyperlink",
                "followed hyperlink", "title", "subtitle", "list paragraph", "body text", "strong", "emphasis",
                "comment text", "comment reference", "kopfzeile", "fusszeile", "fussnotentext", "fussnotenzeichen",
                "endnotentext", "endnotenzeichen", "titel", "untertitel", "listenabsatz", "textkoerper",
                "absatz standardschriftart", "normale tabelle", "tabellenraster", "keine liste",
                // Excel-Zellformate
                "good", "bad", "neutral", "calculation", "check cell", "explanatory text", "input", "linked cell",
                "note", "output", "warning text", "total", "comma", "currency", "percent", "gut", "schlecht",
                "berechnung",
                "zelle ueberpruefen", "erklaerender text", "eingabe", "verknuepfte zelle", "notiz", "ausgabe",
                "warnender text", "summe", "dezimal", "waehrung", "prozent"));
        for (int i = 1; i <= 9; i++) {
            s.add("heading " + i);
            s.add("ueberschrift " + i);
        }
        for (int i = 1; i <= 6; i++) {
            s.add("accent" + i);
            s.add("akzent" + i);
        }
        return Set.copyOf(s);
    }

    /** Ob der Text (in beliebiger Schreibweise) ganz ein eingebauter Name ist (S-3). */
    public static boolean eingebaut(String text) {
        return EINGEBAUTE_NAMEN.contains(de.skillshield.io.export.Restsuche.normalform(text).strip());
    }

    private static final Set<String> DESIGN_SCHEMA = Set.of("theme", "clrScheme", "fontScheme", "fmtScheme");
    private static final Set<String> DESIGN_SCHRIFT = Set.of("latin", "ea", "cs", "font");
    private static final Set<String> DESIGN_SCHRIFT_ELTERN = Set.of("majorFont", "minorFont");
    private static final Set<String> WORD_SCHRIFTEN = Set.of("ascii", "hAnsi", "eastAsia", "cs");

    // ------------------------------------------------------------------ technische Formen (D-24 c)

    /**
     * Ob der Wert die technische Form hat, die zu Namensraum, Element und Attribut gehoert (Tabelle D-24 c). Nur dann
     * darf die Restsuche ihn auslassen; ein Wert ohne diese Form oder ein Attribut, das nicht in der Tabelle steht,
     * ergibt {@code false} (der Wert wird durchsucht). Diese Form gilt nur fuer bestehende Tests (sie behandelt jedes
     * Element wie ein Element einer {@code .xlsx}); der Produktivcode nimmt die Form mit Element-Namensraum und Format.
     *
     * @param namensraum  Namensraum des Attributs (leer, wenn keiner)
     * @param element     lokaler Name des Elements
     * @param attribut    lokaler Name des Attributs
     * @param wert        der Wert
     * @param verweisIds  die Kennungen der Verweise des Teils (fuer {@code r:id}, {@code r:embed})
     */
    public static boolean technischeForm(String namensraum, String element, String attribut, String wert,
            Set<String> verweisIds) {
        return technischeForm(NS_TABELLE, Dateiformat.XLSX, namensraum, element, attribut, wert, verweisIds);
    }

    /**
     * Wie {@link #technischeForm(String, String, String, String, Set)}, mit Namensraum des Elements und Format
     * (S-4): Die Formen der Tabelle (Zellbezug, Zeilennummer, Spannen und so weiter) gelten nur fuer ein Element im
     * Tabellen-Namensraum in einer {@code .xlsx}; ein gleichnamiges Element in einer {@code .docx} ist kein Zellbezug.
     * Die Formen sind seit T-6 an die Grenzen von Excel gebunden (Zeile, Spalte, Zellformat).
     *
     * @param elementNamensraum Namensraum des Elements
     * @param format            das Format der Datei
     */
    public static boolean technischeForm(String elementNamensraum, Dateiformat format, String namensraum,
            String element, String attribut, String wert, Set<String> verweisIds) {
        if (namensraum.equals(NS_WORD)) {
            if (attribut.startsWith("rsid") && !attribut.equals("rsid")) {
                return hex8(wert);
            }
            if ((element.equals("rsid") || element.equals("rsidRoot")) && attribut.equals("val")) {
                return hex8(wert);
            }
            return element.equals("compatSetting") && attribut.equals("uri")
                    && wert.equals("http://schemas.microsoft.com/office/word");
        }
        if (namensraum.equals(NS_WORD14)) {
            return (attribut.equals("paraId") || attribut.equals("textId")) && hex8(wert);
        }
        if (namensraum.equals(NS_VERWEIS)) {
            return (attribut.equals("id") || attribut.equals("embed")) && verweisIds.contains(wert);
        }
        if (namensraum.isEmpty() && format == Dateiformat.XLSX && elementNamensraum.equals(NS_TABELLE)) {
            return tabellenForm(element, attribut, wert);
        }
        return false;
    }

    /** Letzte Zeile (1.048.576) und letzte Spalte (XFD = 16.384) eines Excel-Blatts, Hoechstzahl der Zellformate. */
    static final int MAX_ZEILE = 1_048_576;
    static final int MAX_SPALTE = 16_384;
    static final int MAX_STIL = 65_535;

    /**
     * Erweitert durch datei-import-stufe1 T-6: Die Formen sind an die Grenzen von Excel gebunden (Zeile hoechstens
     * 1.048.576, Spalte hoechstens XFD = 16.384, Zellformat hoechstens 65.535); ein Wert darueber ist keine
     * technische Form mehr und wird durchsucht. Damit passen Zahlen- und Buchstabenformen wie KVNR, LANR oder BSNR
     * nicht (Zellbezug: bis drei Buchstaben, dann eine Zeile bis 1.048.576; reine Zahlen hoechstens in den Grenzen).
     */
    private static boolean tabellenForm(String element, String attribut, String wert) {
        switch (element) {
            case "c":
                return switch (attribut) {
                    case "r" -> zellbezug(wert);
                    case "s" -> zahlBis(wert, MAX_STIL, 0);
                    case "t" -> Set.of("b", "d", "e", "inlineStr", "n", "s", "str").contains(wert);
                    default -> false;
                };
            case "row":
                return switch (attribut) {
                    case "r" -> zahlBis(wert, MAX_ZEILE, 1);
                    case "spans" -> spannen(wert);
                    default -> false;
                };
            case "col":
                return (attribut.equals("min") || attribut.equals("max")) && zahlBis(wert, MAX_SPALTE, 1);
            default:
                return false;
        }
    }

    /** Eine Zahl ohne Vorzeichen und ohne fuehrende Null (ausser {@code 0}) im Bereich {@code [min, max]}. */
    static boolean zahlBis(String s, int max, int min) {
        if (s.isEmpty() || s.length() > 7 || s.length() > 1 && s.charAt(0) == '0') {
            return false;
        }
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
            n = n * 10 + (c - '0');
        }
        return n >= min && n <= max;
    }

    private static boolean hex8(String s) {
        if (s.length() != 8) {
            return false;
        }
        for (int i = 0; i < 8; i++) {
            char c = s.charAt(i);
            if (!(c >= '0' && c <= '9' || c >= 'A' && c <= 'F' || c >= 'a' && c <= 'f')) {
                return false;
            }
        }
        return true;
    }

    private static boolean ziffern(String s) {
        if (s.isEmpty() || s.length() > 9) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) < '0' || s.charAt(i) > '9') {
                return false;
            }
        }
        return true;
    }

    /** Ein Zellbezug: ein bis drei Grossbuchstaben (hoechstens XFD), dann eine Zeile 1 bis 1.048.576. */
    static boolean zellbezug(String s) {
        int i = 0;
        int spalte = 0;
        while (i < s.length() && s.charAt(i) >= 'A' && s.charAt(i) <= 'Z') {
            spalte = spalte * 26 + (s.charAt(i) - 'A' + 1);
            i++;
        }
        return i >= 1 && i <= 3 && spalte <= MAX_SPALTE && zahlBis(s.substring(i), MAX_ZEILE, 1);
    }

    /** Spannen der Form {@code 1:5} oder {@code 1:5 7:9}. */
    private static boolean spannen(String s) {
        int start = 0;
        if (s.isEmpty()) {
            return false;
        }
        while (start <= s.length()) {
            int ende = s.indexOf(' ', start);
            if (ende < 0) {
                ende = s.length();
            }
            String paar = s.substring(start, ende);
            int doppelpunkt = paar.indexOf(':');
            if (doppelpunkt < 0 || !zahlBis(paar.substring(0, doppelpunkt), MAX_SPALTE, 1)
                    || !zahlBis(paar.substring(doppelpunkt + 1), MAX_SPALTE, 1)) {
                return false;
            }
            start = ende + 1;
        }
        return true;
    }
}
