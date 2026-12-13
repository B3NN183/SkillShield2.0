package de.skillshield.io.office;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Teilart;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Zerlegt eine {@code .xlsx} in Einheiten (datei-import-stufe1 T-6, D-7, D-20, D-24; AK-42 bis AK-47, AK-30, AK-34).
 * Gelesen werden nur die geprueften Teile des {@link Officepaket}s mit dem Strom-Leser {@link XmlLeser}.
 *
 * <p><b>Einheiten (AK-42).</b> Jede gemeinsame Zeichenfolge ({@code si}, auch mit Formatierungsabschnitten) ist genau
 * eine Einheit, auch eine verwaiste, auf die keine Zelle zeigt; der phonetische Text ({@code rPh/t}) ist je eine eigene
 * Einheit hinter ihrer Zeichenfolge. Dann folgen die Zelltexte je Blatt in der Reihenfolge der Arbeitsmappe, Zeile fuer
 * Zeile: jeder Inline-Text ({@code is}, mit {@code r} und {@code rPh}) und jedes Text-Ergebnis ({@code t="str"},
 * {@code v}). Danach die Pfadangabe der Arbeitsmappe ({@code absPath/@url}, ein Pfad des Rechners, auf dem sie zuletzt
 * gespeichert wurde) und die Ziele der Hyperlinks. Eine Zeichenfolge wird nie hinzugefuegt, entfernt oder umgeordnet
 * (AK-46). Ein Zeilenumbruch im Zelltext erscheint in der Einheit als {@code U+000B} und ist eine Trennstelle (D-20).
 *
 * <p><b>Zahlen (AK-43, G-2).</b> Der Wert {@code v} einer Zahl-, Datums-, Wahrheits- oder Fehlerzelle ist keine
 * Einheit und wird nicht geprueft; er entfaellt aus der Restsuche nur mit der strengen Form seines Zelltyps
 * ({@link ExcelRegeln#zellwertForm}), jeder andere Wert ist Resttext.
 *
 * <p><b>Abgelehnt (M-13)</b>, in allen Teilen ausser den Huellen: Formeln jeder Art (AK-44, Teilart Formeln mit der
 * Zahl der Stellen) in Zellen, definierten Namen, bedingter Formatierung und Datenpruefung, ausgenommen reine Bezuege
 * und die woertliche Liste einer Datenpruefung ({@link ExcelRegeln}); ein Bezug auf eine andere Mappe ({@code [1]}) mit
 * Teilart externe Verweise; Zeichnungen, Steuerelemente und OLE-Objekte ({@code oleObjects}), Hintergrundbilder,
 * externe Verknuepfungen ({@code externalReferences}, {@code ddeLink}), Tabellenobjekte, Pivot und weitere Elemente
 * ohne Pruefung (sonstiges). Die Teile dazu lehnt schon {@link Officepaket} ab (AK-47).
 *
 * <p><b>Ausgeblendetes (AK-45).</b> Ausgeblendete Blaetter ({@code hidden}, {@code veryHidden}), Zeilen und Spalten
 * werden wie sichtbare gelesen und gezaehlt (Dateibericht).
 *
 * <p><b>Rest.</b> Alles andere Textliche, auch Blattnamen, definierte Namen, Texte der Datenpruefung, Kopf- und
 * Fusszeilen des Druckbilds und die Format- und Huellenteile, sammelt {@link Resttexte}. Eine Selbstpruefung stellt
 * sicher, dass jedes Segment in genau einer Einheit landet; sonst wird die Datei abgelehnt (M-13 "sonstiges").
 */
public final class ExcelAuszug {

    private static final String NS = Paketregeln.NS_TABELLE;
    private static final String NS_XM = "http://schemas.microsoft.com/office/excel/2006/main";
    private static final String NS_PFAD = "http://schemas.microsoft.com/office/spreadsheetml/2010/11/ac";

    private static final Set<String> OBJEKTE = Set.of("drawing", "legacyDrawing", "legacyDrawingHF", "drawingHF",
            "oleObjects", "oleObject", "controls", "control");
    private static final Set<String> BILDER = Set.of("picture");
    private static final Set<String> EXTERN = Set.of("externalReferences", "externalReference", "externalBook",
            "externalLink", "ddeLink", "oleLink", "ddeItems", "oleItems", "webPublishObjects", "webPublishObject");

    /**
     * Die zulaessigen direkten Kindelemente von {@code workbook} (Tabellen-Namensraum, S-1, G-45): Standardelemente
     * ohne Aussenwirkung, kein Verweis nach aussen und keine Ausfuehrung. Ein anderes Kindelement lehnt die Datei ab.
     * Dieselbe Liste gilt fuer die Kinder von {@code mc:Choice} und {@code mc:Fallback} unmittelbar unter der Wurzel.
     */
    static final Set<String> KINDER_MAPPE = Set.of("fileVersion", "fileSharing", "workbookPr", "workbookProtection",
            "bookViews", "sheets", "definedNames", "calcPr", "extLst", "fileRecoveryPr", "oleSize",
            "customWorkbookViews");

    /** Die zulaessigen direkten Kindelemente von {@code worksheet} (wie {@link #KINDER_MAPPE}). */
    static final Set<String> KINDER_BLATT = Set.of("sheetPr", "dimension", "sheetViews", "sheetFormatPr", "cols",
            "sheetData", "sheetProtection", "autoFilter", "sortState", "mergeCells", "phoneticPr",
            "conditionalFormatting", "dataValidations", "hyperlinks", "printOptions", "pageMargins", "pageSetup",
            "headerFooter", "rowBreaks", "colBreaks", "ignoredErrors", "extLst", "protectedRanges",
            "customSheetViews", "sheetCalcPr", "cellWatches");
    private static final Set<String> SONSTIGES = Set.of("tableParts", "tablePart", "pivotCaches", "pivotCache",
            "customProperties", "customProperty", "scenarios", "scenario", "smartTags", "smartTagTypes",
            "webPublishing", "webPublishItems", "dataConsolidate", "queryTable", "connections");

    /**
     * Attribute im Tabellen-Namensraum, deren Wert eine Formel ist (S-2): die Verknuepfungen der Steuerelemente
     * ({@code fmlaGroup}, {@code fmlaLink}, {@code fmlaRange}, {@code fmlaTxbx}, {@code fmlaMacro}). Die Liste folgt
     * den formelwertigen Attributen des Schemas SpreadsheetML (ECMA-376 Teil 1, {@code sml.xsd}); {@code cfvo/@val}
     * wird eigens geprueft. Sie ist aus dem Gedaechtnis des Schemas zusammengestellt, nicht maschinell abgeglichen.
     */
    private static final Set<String> FORMEL_ATTRIBUTE = Set.of("fmlaGroup", "fmlaLink", "fmlaRange", "fmlaTxbx",
            "fmlaMacro");

    private ExcelAuszug() {
    }

    /** Die Zaehler, die ueber alle Teile hinweg laufen. */
    private static final class Zaehler {
        int formeln;
        int blaetter;
        int zeilen;
        int spalten;
        int zeichenfolgen;
    }

    /** Ein Blatt der Arbeitsmappe: die Kennung des Verweises. */
    private record Blatt(String kennung) {
    }

    /** Die Arbeit an einem Teil: Einheiten und die Nummern der Segmente und der technischen Texte. */
    private static final class Ergebnis {
        final List<Einheit> einheiten = new ArrayList<>();
        final Set<Integer> textSegmente = new HashSet<>();
        final Set<Integer> attributSegmente = new HashSet<>();
        final Set<Integer> technischeTexte = new HashSet<>();
    }

    /**
     * Zerlegt die geladene {@code .xlsx}.
     *
     * @param paket das gepruefte Paket (Format {@code XLSX})
     * @return der Auszug mit Einheiten, Resttexten und der Zahl des Ausgeblendeten
     * @throws DateiAbgelehnt M-13 (mit Teilart, bei Formeln mit Zahl), M-10, M-5, M-3, M-12
     */
    public static Auszug lesen(Officepaket paket) throws DateiAbgelehnt {
        List<Officepaket.Teil> teile = paket.teile();
        Zaehler zaehler = new Zaehler();
        Map<Integer, Ergebnis> jeTeil = new HashMap<>();

        // 1. die Arbeitsmappe: Blaetter in ihrer Reihenfolge, definierte Namen
        List<Blatt> blaetter = new ArrayList<>();
        Ergebnis mappe = new Ergebnis();
        jeTeil.put(paket.hauptteilIndex(), mappe);
        Leser.mappe(paket.hauptteilIndex(), mappe, zaehler, blaetter).lesenIn(teile.get(paket.hauptteilIndex()));

        // 2. die gemeinsamen Zeichenfolgen (vor den Blaettern: ihre Zahl gehoert zu den Zellwerten)
        List<Einheit> einheiten = new ArrayList<>();
        for (int i : teileMitTyp(teile, "sharedStrings+xml")) {
            Ergebnis e = new Ergebnis();
            jeTeil.put(i, e);
            Leser.zeichenfolgen(i, e, zaehler).lesenIn(teile.get(i));
            einheiten.addAll(e.einheiten);
        }

        // 3. die Blaetter in der Reihenfolge der Arbeitsmappe, dann die uebrigen nach Teilname
        for (int i : blattReihenfolge(paket, blaetter)) {
            Ergebnis e = new Ergebnis();
            jeTeil.put(i, e);
            Leser.blatt(i, e, zaehler).lesenIn(teile.get(i));
            einheiten.addAll(e.einheiten);
        }
        einheiten.addAll(mappe.einheiten);

        // 4. die Formatteile (nur Pruefung der Elemente), dann die Ziele der Hyperlinks
        for (int i = 0; i < teile.size(); i++) {
            if (teile.get(i).einstufung().rolle() == Paketregeln.Rolle.FORMAT) {
                Ergebnis e = new Ergebnis();
                jeTeil.put(i, e);
                Leser.format(i, e, zaehler).lesenIn(teile.get(i));
            }
        }
        for (int i : paket.beziehungsteile()) {
            Ergebnis e = new Ergebnis();
            e.attributSegmente.addAll(WordAuszug.VerweisLeser.lesen(paket, i, einheiten));
            jeTeil.put(i, e);
        }

        if (zaehler.formeln > 0) {
            throw new DateiAbgelehnt(Ablehnung.NICHT_GEPRUEFT, Teilart.FORMELN, zaehler.formeln);
        }
        Map<Integer, Set<Integer>> textSegmente = new HashMap<>();
        Map<Integer, Set<Integer>> attributSegmente = new HashMap<>();
        Map<Integer, Set<Integer>> technisch = new HashMap<>();
        for (Map.Entry<Integer, Ergebnis> e : jeTeil.entrySet()) {
            textSegmente.put(e.getKey(), e.getValue().textSegmente);
            attributSegmente.put(e.getKey(), e.getValue().attributSegmente);
            technisch.put(e.getKey(), e.getValue().technischeTexte);
        }
        Resttexte.Ergebnis rest = Resttexte.sammeln(paket, textSegmente, attributSegmente, technisch);
        return Auszug.von(paket, ExcelAuszug::lesen, einheiten, rest,
                new int[] {zaehler.blaetter, zaehler.zeilen, zaehler.spalten});
    }

    // ------------------------------------------------------------------ Reihenfolge der Teile

    /** Die Indizes der Teile, deren Inhaltstyp so endet, nach Teilname aufsteigend. */
    private static List<Integer> teileMitTyp(List<Officepaket.Teil> teile, String endung) {
        List<Integer> liste = new ArrayList<>();
        for (int i = 0; i < teile.size(); i++) {
            if (teile.get(i).typ().toLowerCase(Locale.ROOT).endsWith(endung.toLowerCase(Locale.ROOT))
                    && teile.get(i).einstufung().rolle().durchsucht()) {
                liste.add(i);
            }
        }
        liste.sort(Comparator.<Integer, String>comparing(i -> teile.get(i).name()));
        return liste;
    }

    /** Die Blaetter in der Reihenfolge der Arbeitsmappe; Blatt-Teile ohne Eintrag dort folgen nach Teilname. */
    private static List<Integer> blattReihenfolge(Officepaket paket, List<Blatt> blaetter) {
        List<Officepaket.Teil> teile = paket.teile();
        List<Integer> alle = teileMitTyp(teile, "worksheet+xml");
        List<Integer> reihenfolge = new ArrayList<>();
        String mappe = teile.get(paket.hauptteilIndex()).name();
        for (Blatt b : blaetter) {
            int i = paket.verweisZiel(mappe, b.kennung());
            if (i >= 0 && alle.contains(i) && !reihenfolge.contains(i)) {
                reihenfolge.add(i);
            }
        }
        for (int i : alle) {
            if (!reihenfolge.contains(i)) {
                reihenfolge.add(i);
            }
        }
        return reihenfolge;
    }

    // ------------------------------------------------------------------ Lesen eines Teils

    /** Die Art des Teils, die das Lesen bestimmt. */
    private enum Art { MAPPE, ZEICHENFOLGEN, BLATT, FORMAT }

    /** Eine offene Zeichenfolge ({@code si} oder {@code is}): der Haupttext und die phonetischen Texte. */
    private static final class Zeichenfolge {
        final List<Einheit.Stueck> haupt = new ArrayList<>();
        final List<List<Einheit.Stueck>> phonetisch = new ArrayList<>();
    }

    /** Liest einen Teil: prueft Elemente und Formeln, bildet je nach Art die Einheiten. */
    private static final class Leser implements XmlLeser.Besucher {
        private final Art art;
        private final int teil;
        private final Ergebnis ergebnis;
        private final Zaehler zaehler;
        private final List<Blatt> blaetter;
        private final Deque<String> pfad = new ArrayDeque<>();
        private Zeichenfolge offen;
        private List<Einheit.Stueck> phonetik;
        private String zelltyp = "";
        private int registriert;
        private int eingeordnet;

        private Leser(Art art, int teil, Ergebnis ergebnis, Zaehler zaehler, List<Blatt> blaetter) {
            this.art = art;
            this.teil = teil;
            this.ergebnis = ergebnis;
            this.zaehler = zaehler;
            this.blaetter = blaetter;
        }

        static Leser mappe(int teil, Ergebnis e, Zaehler z, List<Blatt> blaetter) {
            return new Leser(Art.MAPPE, teil, e, z, blaetter);
        }

        static Leser zeichenfolgen(int teil, Ergebnis e, Zaehler z) {
            return new Leser(Art.ZEICHENFOLGEN, teil, e, z, null);
        }

        static Leser blatt(int teil, Ergebnis e, Zaehler z) {
            return new Leser(Art.BLATT, teil, e, z, null);
        }

        static Leser format(int teil, Ergebnis e, Zaehler z) {
            return new Leser(Art.FORMAT, teil, e, z, null);
        }

        void lesenIn(Officepaket.Teil t) throws DateiAbgelehnt {
            XmlLeser.lesen(t.daten(), this);
            if (registriert != eingeordnet || offen != null) {
                throw new DateiAbgelehnt(Ablehnung.NICHT_GEPRUEFT, Teilart.SONSTIGES);
            }
        }

        private static String schluessel(String uri, String lokal) {
            if (uri.equals(NS)) {
                return lokal;
            }
            return uri.equals(NS_XM) ? "xm:" + lokal : "~" + lokal;
        }

        private static String attribut(List<XmlLeser.Attribut> attribute, String uri, String lokal) {
            for (XmlLeser.Attribut a : attribute) {
                if (a.uri().equals(uri) && a.lokal().equals(lokal)) {
                    return a.wert();
                }
            }
            return null;
        }

        private static boolean wahr(String wert) {
            // Erweitert durch T-7 (S-1): XML-Leerraum um den Wert zaehlt nicht (" 1 " ist wahr, so liest es Excel)
            String w = wert == null ? null : wert.trim();
            return "1".equals(w) || "true".equals(w);
        }

        private static void verbotenPruefen(String uri, String lokal) throws DateiAbgelehnt {
            if (!uri.equals(NS)) {
                return;
            }
            Teilart teilart = null;
            if (OBJEKTE.contains(lokal)) {
                teilart = Teilart.OBJEKTE;
            } else if (BILDER.contains(lokal)) {
                teilart = Teilart.BILDER;
            } else if (EXTERN.contains(lokal)) {
                teilart = Teilart.EXTERNE_VERWEISE;
            } else if (SONSTIGES.contains(lokal)) {
                teilart = Teilart.SONSTIGES;
            }
            if (teilart != null) {
                throw new DateiAbgelehnt(Ablehnung.NICHT_GEPRUEFT, teilart);
            }
        }

        @Override
        public void elementStart(String praefix, String uri, String lokal, List<XmlLeser.Namensraum> deklarationen,
                List<XmlLeser.Attribut> attribute, int tiefe, int elementNr) throws DateiAbgelehnt {
            verbotenPruefen(uri, lokal);
            // Erweitert durch datei-import-stufe1 T-7 (G-47): auch die Kinder von mc:Choice und mc:Fallback direkt
            // unter der Wurzel, und ein Element im leeren Namensraum direkt unter der Wurzel, sind abgelehnt.
            if (tiefe == 2 && uri.isEmpty() && (art == Art.MAPPE || art == Art.BLATT)) {
                throw new DateiAbgelehnt(Ablehnung.NICHT_GEPRUEFT, Teilart.SONSTIGES);
            }
            if (uri.equals(NS) && (tiefe == 2 || tiefe == 4 && inAlternative())) {
                kindPruefen(lokal);
            }
            String oben = pfad.peek();
            if (uri.equals(NS)) {
                tabellenElement(lokal, attribute, oben);
            } else if (uri.equals(NS_PFAD) && lokal.equals("absPath") && art == Art.MAPPE) {
                pfadElement(attribute);
            }
            pfad.push(schluessel(uri, lokal));
        }

        /** Ob das Elternelement ein {@code Choice} oder {@code Fallback} in einem {@code AlternateContent} ist. */
        private boolean inAlternative() {
            Iterator<String> it = pfad.iterator();
            String eltern = it.hasNext() ? it.next() : "";
            String grosseltern = it.hasNext() ? it.next() : "";
            return (eltern.equals("~Choice") || eltern.equals("~Fallback")) && grosseltern.equals("~AlternateContent");
        }

        /**
         * Positivliste (S-1): Ein direktes Kindelement von {@code workbook} oder {@code worksheet} im
         * Tabellen-Namensraum muss auf der Liste stehen, sonst ist die Datei abgelehnt (M-13 "sonstiges"). Die
         * Sperrliste allein liess ein unbekanntes Element mit Aussenwirkung durch ({@code webPublishObjects}).
         */
        private void kindPruefen(String lokal) throws DateiAbgelehnt {
            Set<String> erlaubt = art == Art.MAPPE ? KINDER_MAPPE : art == Art.BLATT ? KINDER_BLATT : null;
            if (erlaubt != null && !erlaubt.contains(lokal)) {
                throw new DateiAbgelehnt(Ablehnung.NICHT_GEPRUEFT, Teilart.SONSTIGES);
            }
        }

        private void tabellenElement(String lokal, List<XmlLeser.Attribut> attribute, String oben)
                throws DateiAbgelehnt {
            switch (lokal) {
                case "sheet" -> {
                    if (art == Art.MAPPE) {
                        String state = attribut(attribute, "", "state");
                        if ("hidden".equals(state) || "veryHidden".equals(state)) {
                            zaehler.blaetter++;
                        }
                        String id = attribut(attribute, Paketregeln.NS_VERWEIS, "id");
                        if (id != null) {
                            blaetter.add(new Blatt(id));
                        }
                    }
                }
                case "row" -> {
                    if (art == Art.BLATT && wahr(attribut(attribute, "", "hidden"))) {
                        zaehler.zeilen++;
                    }
                }
                case "col" -> {
                    if (art == Art.BLATT && wahr(attribut(attribute, "", "hidden"))) {
                        zaehler.spalten += breite(attribut(attribute, "", "min"), attribut(attribute, "", "max"));
                    }
                }
                case "c" -> {
                    String t = attribut(attribute, "", "t");
                    zelltyp = t == null ? "" : t;
                }
                case "f" -> {
                    if ("c".equals(oben)) {
                        zaehler.formeln++;
                    }
                }
                case "si" -> {
                    if (art == Art.ZEICHENFOLGEN) {
                        offen = new Zeichenfolge();
                        zaehler.zeichenfolgen++;
                    }
                }
                case "is" -> {
                    if (art == Art.BLATT) {
                        offen = new Zeichenfolge();
                    }
                }
                case "rPh" -> {
                    if (offen != null) {
                        phonetik = new ArrayList<>();
                        offen.phonetisch.add(phonetik);
                    }
                }
                // S-2: der Wert eines Schwellenwerts ist bei jedem Typ Formeltext (Zahl oder reiner Bezug erlaubt)
                case "cfvo" -> formelText(attribut(attribute, "", "val"), false);
                // Erweitert durch datei-import-stufe1 T-7 (G-48): Benutzerangaben, die der Scanner nicht erkennt und
                // die keine Einheit sind: die Sicherheitskennung (Windows-SID) eines geschuetzten Bereichs und der
                // Benutzername einer Dateifreigabe. Eine Datei mit einer solchen Angabe wird abgelehnt (M-13).
                case "protectedRange" -> benutzerangabe(attribut(attribute, "", "securityDescriptor"));
                case "fileSharing" -> benutzerangabe(attribut(attribute, "", "userName"));
                // Erweitert durch T-7 (G-48, S-1): Excel schreibt in den Namen einer persoenlichen Ansicht den
                // Benutzernamen ("<Name> - Persoenliche Ansicht")
                case "customWorkbookView" -> {
                    if (wahr(attribut(attribute, "", "personalView"))) {
                        benutzerangabe(attribut(attribute, "", "name"));
                    }
                }
                default -> { }
            }
            for (XmlLeser.Attribut a : attribute) {
                if (a.uri().isEmpty() && FORMEL_ATTRIBUTE.contains(a.lokal())) {
                    formelText(a.wert(), false);
                }
            }
        }

        /** Eine nicht leere Benutzerangabe lehnt die Datei ab (G-48); sie wird nie ersetzt und nicht gesucht. */
        private static void benutzerangabe(String wert) throws DateiAbgelehnt {
            if (wert != null && !wert.isBlank()) {
                throw new DateiAbgelehnt(Ablehnung.NICHT_GEPRUEFT, Teilart.SONSTIGES);
            }
        }

        /** Die Pfadangabe der Arbeitsmappe ({@code absPath/@url}) ist eine Einheit (ein Pfad des Rechners). */
        private void pfadElement(List<XmlLeser.Attribut> attribute) {
            for (XmlLeser.Attribut a : attribute) {
                if (a.uri().isEmpty() && a.lokal().equals("url") && a.wert().indexOf('\n') < 0
                        && a.wert().indexOf('\r') < 0) {
                    ergebnis.attributSegmente.add(a.ordinal());
                    registriert++;
                    ausgeben(ergebnis.einheiten, List.of(Einheit.Stueck.ausSegmentMitUmbruechen(
                            new Segment(teil, a.ordinal(), true), a.wert())));
                }
            }
        }

        private static int breite(String min, String max) {
            if (min == null || max == null || !Paketregeln.zahlBis(min, Paketregeln.MAX_SPALTE, 1)
                    || !Paketregeln.zahlBis(max, Paketregeln.MAX_SPALTE, 1)) {
                return 1;
            }
            return Math.max(1, Integer.parseInt(max) - Integer.parseInt(min) + 1);
        }

        /** Legt eine Einheit ab (nicht leer) und rechnet ihre Segmente als eingeordnet. */
        private void ausgeben(List<Einheit> ziel, List<Einheit.Stueck> stuecke) {
            Einheit e = new Einheit(stuecke);
            eingeordnet += stuecke.size();
            if (!e.text().isEmpty()) {
                ziel.add(e);
            }
        }

        @Override
        public void elementEnde(String praefix, String uri, String lokal, int tiefe) throws DateiAbgelehnt {
            pfad.pop();
            if (!uri.equals(NS)) {
                return;
            }
            if (lokal.equals("rPh")) {
                phonetik = null;
            } else if ((lokal.equals("si") && art == Art.ZEICHENFOLGEN || lokal.equals("is") && art == Art.BLATT)
                    && offen != null) {
                Zeichenfolge z = offen;
                offen = null;
                ausgeben(ergebnis.einheiten, z.haupt);
                for (List<Einheit.Stueck> p : z.phonetisch) {
                    ausgeben(ergebnis.einheiten, p);
                }
            } else if (lokal.equals("c")) {
                zelltyp = "";
            }
        }

        @Override
        public void text(String text, int ordinal) throws DateiAbgelehnt {
            String oben = pfad.peek();
            if (oben == null) {
                return;
            }
            Iterator<String> it = pfad.iterator();
            it.next();
            String eltern = it.hasNext() ? it.next() : "";
            switch (oben) {
                case "t" -> {
                    if (offen != null && text.indexOf('\r') < 0) {
                        zeichenfolgenText(text, ordinal, eltern);
                    }
                }
                case "v" -> zellwert(text, ordinal, eltern);
                case "f" -> {
                    if ("c".equals(eltern)) {
                        pruefeExtern(text);
                    } else {
                        formelText(text, false);
                    }
                }
                // die Sicherheitskennung als Kindelement des geschuetzten Bereichs (G-48, S-1)
                case "securityDescriptor" -> {
                    if ("protectedRange".equals(eltern)) {
                        benutzerangabe(text);
                    }
                }
                case "formula", "definedName" -> formelText(text, false);
                case "formula1", "formula2" -> formelText(text, true);
                case "xm:f" -> formelText(text, eltern.equals("~formula1") || eltern.equals("~formula2"));
                default -> { }
            }
        }

        /** Ein Textknoten von {@code t}: ein Segment der offenen Zeichenfolge (Haupttext oder phonetischer Text). */
        private void zeichenfolgenText(String text, int ordinal, String eltern) {
            Einheit.Stueck stueck = Einheit.Stueck.ausSegmentMitUmbruechen(new Segment(teil, ordinal, false), text);
            List<Einheit.Stueck> ziel;
            if (eltern.equals("si") || eltern.equals("is") || eltern.equals("r") && !imPhonetischen()) {
                ziel = offen.haupt;
            } else if (eltern.equals("rPh") && phonetik != null) {
                ziel = phonetik;
            } else {
                return;
            }
            ergebnis.textSegmente.add(ordinal);
            registriert++;
            ziel.add(stueck);
        }

        private boolean imPhonetischen() {
            return phonetik != null;
        }

        /**
         * Der Wert {@code v} einer Zelle: ein Text-Ergebnis ({@code t="str"}) ist eine Einheit; der Wert einer Zahl-,
         * Datums-, Wahrheits- oder Fehlerzelle ist technisch, wenn er die strenge Form seines Typs hat; alles andere
         * bleibt Resttext.
         */
        private void zellwert(String text, int ordinal, String eltern) {
            if (art != Art.BLATT || !"c".equals(eltern)) {
                return;
            }
            if (zelltyp.equals("str")) {
                if (text.indexOf('\r') < 0) {
                    ergebnis.textSegmente.add(ordinal);
                    registriert++;
                    ausgeben(ergebnis.einheiten, List.of(Einheit.Stueck.ausSegmentMitUmbruechen(
                            new Segment(teil, ordinal, false), text)));
                }
            } else if (ExcelRegeln.zellwertForm(zelltyp, text, zaehler.zeichenfolgen)) {
                ergebnis.technischeTexte.add(ordinal);
            }
        }

        private void pruefeExtern(String text) throws DateiAbgelehnt {
            if (ExcelRegeln.externerBezug(text)) {
                throw new DateiAbgelehnt(Ablehnung.NICHT_GEPRUEFT, Teilart.EXTERNE_VERWEISE);
            }
        }

        /**
         * Formeltext ausserhalb einer Zelle (AK-44): ein Bezug auf eine andere Mappe ist abgelehnt; ein reiner Bezug,
         * eine Zahl und (nur in der Datenpruefung) die woertliche Liste sind keine Formel und bleiben Resttext;
         * alles andere zaehlt als Formel.
         */
        private void formelText(String text, boolean listeErlaubt) throws DateiAbgelehnt {
            if (text == null || text.isBlank()) {
                return;
            }
            pruefeExtern(text);
            boolean keineFormel = ExcelRegeln.reinerBezug(text) || ExcelRegeln.zahl(text)
                    || listeErlaubt && ExcelRegeln.literaleListe(text);
            if (!keineFormel) {
                zaehler.formeln++;
            }
        }
    }
}
