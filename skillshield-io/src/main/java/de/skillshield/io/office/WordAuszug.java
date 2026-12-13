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
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Zerlegt eine {@code .docx} in Einheiten (datei-import-stufe1 T-5, D-7, D-20, D-21, D-24; AK-30, AK-34, AK-37 bis
 * AK-41). Gelesen werden nur die geprueften Teile des {@link Officepaket}s mit dem Strom-Leser {@link XmlLeser}.
 *
 * <p><b>Einheiten (AK-37).</b> Ein Absatz ({@code w:p}) ist eine Einheit, auch in Tabellenzellen und
 * Inhaltssteuerelementen; seine Segmente sind die Textknoten der {@code w:t}. Die Anweisung eines Feldes (alle
 * {@code w:instrText} zwischen {@code begin} und {@code separate}, oder {@code w:fldSimple/@w:instr}) ist eine eigene
 * Einheit und folgt unmittelbar hinter dem Absatz, in dem die Anweisung endet. Das Ziel eines externen Hyperlinks
 * (V-4) ist eine eigene Einheit. Reihenfolge: Haupttext, Kopfzeilen, Fusszeilen, Fussnoten, Endnoten (je Art nach
 * Teilname aufsteigend), danach die Hyperlink-Ziele der {@code .rels} nach Teilname. Leere Einheiten werden nicht
 * aufgefuehrt; ihre leeren Segmente bleiben unberuehrt. Ein Textknoten mit Zeilenumbruch oder Wagenruecklauf ist kein
 * Segment (eine Einheit enthaelt nie {@code \n}); er wird als Resttext durchsucht.
 *
 * <p><b>Trennstellen (D-20).</b> Im Lauf ({@code w:r}) sind {@code w:tab} und {@code w:ptab} ein Tabulator,
 * {@code w:br} und {@code w:cr} ein weicher Umbruch ({@code \u000B}), {@code w:noBreakHyphen} {@code U+2011},
 * {@code w:softHyphen} {@code U+00AD} und {@code w:sym} {@code U+FFFC}; ein Fund, der sie enthaelt, ist nicht
 * ersetzbar. Ein Tabulator, der als Zeichen in {@code w:t} steht, ist gewoehnlicher Text.
 *
 * <p><b>Abgelehnt (M-13, V-5)</b>, in allen Teilen ausser den Huellen: Aenderungsverfolgung (Teilart Aenderungen),
 * Kommentaranker (Kommentare), Zeichnungen, Objekte, Textfelder, Steuerelemente und {@code mc:AlternateContent}
 * (Diagramme oder Objekte, Grenzen G-19, G-34), {@code w:altChunk} und {@code w:subDoc} (externe Verweise),
 * {@code w:customXml} (sonstiges) sowie Felder, die eine externe Quelle laden (G-35): {@code INCLUDETEXT},
 * {@code INCLUDEPICTURE}, {@code INCLUDE}, {@code LINK}, {@code DDE}, {@code DDEAUTO}, {@code IMPORT},
 * {@code EMBED}, {@code DATABASE}, {@code MACROBUTTON}, {@code RD}. Geprueft wird das erste Wort der ganzen
 * Anweisung, auch wenn sie ueber mehrere Textknoten verteilt ist oder Zeilenumbrueche enthaelt (sie gelten wie
 * Leerraum, jedes Unicode-Leerzeichen eingeschlossen). G-35 ist eine Liste von Namen: Ein Feld, das sie nicht
 * nennt, wird verarbeitet; die Anweisung steht dann als Einheit in der Fundtabelle. Felder wie {@code PAGE} und
 * {@code HYPERLINK} sind zulaessig (AK-41).
 *
 * <p><b>Rest.</b> Alles andere Textliche, auch in den Format- und Huellenteilen, sammelt {@link Resttexte}.
 * Eine Selbstpruefung stellt sicher, dass jedes Segment in genau einer Einheit landet; sonst wird die Datei
 * abgelehnt (M-13 "sonstiges"), nie stillschweigend uebernommen.
 *
 * <p>Die Ordnungsnummern der Segmente gehoeren zu {@link XmlLeser}. Die Klasse hat keinen Zustand und enthaelt
 * weder Texte noch Namen in Meldungen.
 */
public final class WordAuszug {

    private static final String NS = Paketregeln.NS_WORD;

    /** Felder, die externe Quellen laden oder etwas ausfuehren (V-5); Vergleich ohne Beachtung der Schreibweise. */
    private static final Set<String> EXTERNE_FELDER = Set.of("INCLUDETEXT", "INCLUDEPICTURE", "INCLUDE", "LINK", "DDE",
            "DDEAUTO", "IMPORT", "EMBED", "DATABASE", "MACROBUTTON", "RD");

    private static final Set<String> AENDERUNGEN = Set.of("ins", "del", "moveFrom", "moveTo", "moveFromRangeStart",
            "moveFromRangeEnd", "moveToRangeStart", "moveToRangeEnd", "delText", "delInstrText", "cellIns", "cellDel",
            "cellMerge", "rPrChange", "pPrChange", "sectPrChange", "tblPrChange", "tblPrExChange", "trPrChange",
            "tcPrChange", "tblGridChange", "numberingChange");

    private static final Set<String> KOMMENTARE = Set.of("commentRangeStart", "commentRangeEnd", "commentReference",
            "annotationRef");

    private static final Set<String> OBJEKTE = Set.of("drawing", "pict", "object", "txbxContent", "control");

    /** {@code w:mailMerge} (Serienbrief-Datenverbindung in {@code settings.xml}) ab T-7 (G-49, S-2). */
    private static final Set<String> EXTERN = Set.of("altChunk", "subDoc", "mailMerge");

    private WordAuszug() {
    }

    /**
     * Zerlegt die geladene {@code .docx}.
     *
     * @param paket das gepruefte Paket (Format {@code DOCX})
     * @return der Auszug mit Einheiten und Resttexten
     * @throws DateiAbgelehnt M-13 (mit Teilart), M-10, M-5, M-3, M-12
     */
    public static Auszug lesen(Officepaket paket) throws DateiAbgelehnt {
        List<Officepaket.Teil> teile = paket.teile();
        List<Einheit> einheiten = new ArrayList<>();
        Map<Integer, Set<Integer>> textSegmente = new HashMap<>();
        Map<Integer, Set<Integer>> attributSegmente = new HashMap<>();
        for (int i : textTeile(teile)) {
            TeilLeser leser = new TeilLeser(i, einheiten);
            XmlLeser.lesen(teile.get(i).daten(), leser);
            leser.abschliessen();
            textSegmente.put(i, leser.textSegmente);
            attributSegmente.put(i, leser.attributSegmente);
        }
        for (int i = 0; i < teile.size(); i++) {
            if (teile.get(i).einstufung().rolle() == Paketregeln.Rolle.FORMAT) {
                XmlLeser.lesen(teile.get(i).daten(), new TeilLeser(i, new ArrayList<>()));
            }
        }
        for (int i : paket.beziehungsteile()) {
            attributSegmente.put(i, VerweisLeser.lesen(paket, i, einheiten));
        }
        // Erweitert durch datei-import-stufe1 T-6: mit den Standardwerten fester Stellen (nur als ganzer Wert gesucht)
        Resttexte.Ergebnis rest = Resttexte.sammeln(paket, textSegmente, attributSegmente, Map.of());
        return Auszug.von(paket, WordAuszug::lesen, einheiten, rest, new int[3]);
    }

    // ------------------------------------------------------------------ Reihenfolge der Teile

    /** Die Indizes der Teile mit Einheiten in der Reihenfolge von AK-37. */
    private static List<Integer> textTeile(List<Officepaket.Teil> teile) {
        List<Integer> liste = new ArrayList<>();
        for (int i = 0; i < teile.size(); i++) {
            if (teile.get(i).einstufung().rolle().durchsucht()) {
                liste.add(i);
            }
        }
        liste.sort(Comparator.<Integer>comparingInt(i -> art(teile.get(i)))
                .thenComparing(Comparator.<Integer, String>comparing(i -> teile.get(i).name())));
        return liste;
    }

    private static int art(Officepaket.Teil t) {
        String typ = t.typ().toLowerCase(Locale.ROOT);
        if (t.einstufung().rolle() == Paketregeln.Rolle.HAUPTTEIL) {
            return 0;
        }
        if (typ.endsWith("header+xml")) {
            return 1;
        }
        if (typ.endsWith("footer+xml")) {
            return 2;
        }
        return typ.endsWith("footnotes+xml") ? 3 : 4;
    }

    // ------------------------------------------------------------------ Hyperlink-Ziele (V-4)

    /** Liest einen Beziehungsteil: das Ziel jedes externen Verweises ist eine Einheit. */
    static final class VerweisLeser implements XmlLeser.Besucher {
        private final int teil;
        private final List<Einheit> einheiten;
        final Set<Integer> attributSegmente = new HashSet<>();

        // Erweitert durch datei-import-stufe1 T-6: auch der Auszug fuer Excel liest die Hyperlink-Ziele so
        private VerweisLeser(int teil, List<Einheit> einheiten) {
            this.teil = teil;
            this.einheiten = einheiten;
        }

        /**
         * Liest den Beziehungsteil {@code teil} des Pakets und haengt das Ziel jedes externen Verweises als Einheit an.
         *
         * @return die laufenden Nummern der Attributwerte, die dadurch Segmente sind
         */
        static Set<Integer> lesen(Officepaket paket, int teil, List<Einheit> einheiten) throws DateiAbgelehnt {
            VerweisLeser leser = new VerweisLeser(teil, einheiten);
            XmlLeser.lesen(paket.teile().get(teil).daten(), leser);
            return leser.attributSegmente;
        }

        @Override
        public void elementStart(String praefix, String uri, String lokal, List<XmlLeser.Namensraum> deklarationen,
                List<XmlLeser.Attribut> attribute, int tiefe, int elementNr) {
            if (!lokal.equals("Relationship")) {
                return;
            }
            boolean extern = false;
            XmlLeser.Attribut ziel = null;
            for (XmlLeser.Attribut a : attribute) {
                if (a.lokal().equals("TargetMode") && a.wert().equals("External")) {
                    extern = true;
                } else if (a.lokal().equals("Target")) {
                    ziel = a;
                }
            }
            if (extern && ziel != null && ziel.wert().indexOf('\n') < 0 && ziel.wert().indexOf('\r') < 0) {
                attributSegmente.add(ziel.ordinal());
                Einheit e = new Einheit(List.of(
                        Einheit.Stueck.ausSegment(new Segment(teil, ziel.ordinal(), true), ziel.wert())));
                if (!e.text().isEmpty()) {
                    einheiten.add(e);
                }
            }
        }
    }

    // ------------------------------------------------------------------ Text- und Formatteile

    /** Der Name des Feldes: das erste Wort der Anweisung, grossgeschrieben; leer ohne Wort. */
    static String feldName(String anweisung) {
        int i = 0;
        // vor dem Namen: Leerraum, unsichtbare Formatzeichen und Anfuehrungszeichen (M-2)
        while (i < anweisung.length() && (istLeerraum(anweisung.charAt(i)) || unsichtbar(anweisung.charAt(i))
                || anweisung.charAt(i) == '"')) {
            i++;
        }
        StringBuilder name = new StringBuilder();
        for (; i < anweisung.length(); i++) {
            char c = anweisung.charAt(i);
            if (istLeerraum(c) || c == '\\' || c == '"') {
                break;
            }
            if (!unsichtbar(c)) {
                name.append(c);
            }
        }
        return name.toString().toUpperCase(Locale.ROOT);
    }

    /** Unsichtbare Formatzeichen (etwa U+200B, U+FEFF): fuer die Namenssuche nicht vorhanden (M-2). */
    private static boolean unsichtbar(char c) {
        return Character.getType(c) == Character.FORMAT;
    }

    /** Leerraum fuer die Feldpruefung: Steuerzeichen, Zeilenumbruch, jedes Unicode-Leerzeichen (S-2). */
    static boolean istLeerraum(char c) {
        return c <= ' ' || Character.isWhitespace(c) || Character.isSpaceChar(c) || Character.isISOControl(c);
    }

    /** Ein Darstellungszeichen einer Trennstelle aus seinem Code (kein woertliches Sonderzeichen im Quelltext). */
    static String zeichen(int codepunkt) {
        return String.valueOf((char) codepunkt);
    }

    private static void feldPruefen(String anweisung) throws DateiAbgelehnt {
        if (EXTERNE_FELDER.contains(feldName(anweisung))) {
            throw new DateiAbgelehnt(Ablehnung.NICHT_GEPRUEFT, Teilart.EXTERNE_VERWEISE);
        }
    }

    /** Ein offener Absatz: seine Stuecke und die Einheiten (Feldanweisungen), die hinter ihm folgen. */
    private static final class Absatz {
        final List<Einheit.Stueck> stuecke = new ArrayList<>();
        final List<Einheit> danach = new ArrayList<>();
    }

    /** Eine offene Feldanweisung. */
    private static final class Feld {
        final List<Einheit.Stueck> stuecke = new ArrayList<>();
        /** Der ganze Pruefungstext der Anweisung, auch Teile mit Zeilenumbruch, die kein Segment sind (S-2). */
        final StringBuilder pruef = new StringBuilder();
        /** Ob die Anweisung ein inneres Feld enthaelt (M-2): Der Name kann dann erst aus dessen Ergebnis kommen. */
        boolean innen;
        /** Laenge des Pruefungstextes, bevor das erste innere Feld begann: Dort muss der Name schon stehen. */
        int vorInnen;
        boolean offen = true;
    }

    /**
     * Liest einen Haupt-, Text- oder Formatteil: prueft die verbotenen Elemente und Felder und, solange Absaetze
     * auftreten, bildet die Einheiten.
     */
    private static final class TeilLeser implements XmlLeser.Besucher {
        private final int teil;
        private final List<Einheit> einheiten;
        final Set<Integer> textSegmente = new HashSet<>();
        final Set<Integer> attributSegmente = new HashSet<>();
        private final Deque<String> elemente = new ArrayDeque<>();
        private final Deque<Absatz> absaetze = new ArrayDeque<>();
        private final Deque<Feld> felder = new ArrayDeque<>();
        private int registriert;
        private int eingeordnet;

        TeilLeser(int teil, List<Einheit> einheiten) {
            this.teil = teil;
            this.einheiten = einheiten;
        }

        private static String schluessel(String uri, String lokal) {
            return uri.equals(NS) ? lokal : "~";
        }

        private void verbotenPruefen(String uri, String lokal) throws DateiAbgelehnt {
            if (uri.equals(Paketregeln.NS_KOMPATIBILITAET) && lokal.equals("AlternateContent")) {
                throw new DateiAbgelehnt(Ablehnung.NICHT_GEPRUEFT, Teilart.OBJEKTE);
            }
            if (!uri.equals(NS)) {
                return;
            }
            Teilart art = null;
            if (AENDERUNGEN.contains(lokal)) {
                art = Teilart.AENDERUNGEN;
            } else if (KOMMENTARE.contains(lokal)) {
                art = Teilart.KOMMENTARE;
            } else if (OBJEKTE.contains(lokal)) {
                art = Teilart.OBJEKTE;
            } else if (EXTERN.contains(lokal)) {
                art = Teilart.EXTERNE_VERWEISE;
            } else if (lokal.startsWith("customXml")) {
                art = Teilart.SONSTIGES;
            }
            if (art != null) {
                throw new DateiAbgelehnt(Ablehnung.NICHT_GEPRUEFT, art);
            }
        }

        @Override
        public void elementStart(String praefix, String uri, String lokal, List<XmlLeser.Namensraum> deklarationen,
                List<XmlLeser.Attribut> attribute, int tiefe, int elementNr) throws DateiAbgelehnt {
            verbotenPruefen(uri, lokal);
            if (uri.equals(NS)) {
                wordElement(lokal, attribute);
            }
            elemente.push(schluessel(uri, lokal));
        }

        private void wordElement(String lokal, List<XmlLeser.Attribut> attribute) throws DateiAbgelehnt {
            switch (lokal) {
                case "p" -> absaetze.push(new Absatz());
                case "fldChar" -> feldZeichen(attributWert(attribute, "fldCharType"));
                case "fldSimple" -> {
                    for (XmlLeser.Attribut a : attribute) {
                        if (a.uri().equals(NS) && a.lokal().equals("instr")) {
                            feldPruefen(a.wert());
                            if (a.wert().indexOf('\n') < 0 && a.wert().indexOf('\r') < 0) {
                                attributSegmente.add(a.ordinal());
                                registriert++;
                                ausgeben(List.of(Einheit.Stueck.ausSegment(new Segment(teil, a.ordinal(), true),
                                        a.wert())));
                            }
                        }
                    }
                }
                case "tab", "ptab" -> trennstelle("\t");
                case "br", "cr" -> trennstelle("\u000B");
                case "noBreakHyphen" -> trennstelle(zeichen(0x2011));
                case "softHyphen" -> trennstelle(zeichen(0x00AD));
                case "sym" -> trennstelle(zeichen(0xFFFC));
                default -> { }
            }
        }

        private static String attributWert(List<XmlLeser.Attribut> attribute, String lokal) {
            for (XmlLeser.Attribut a : attribute) {
                if (a.uri().equals(NS) && a.lokal().equals(lokal)) {
                    return a.wert();
                }
            }
            return "";
        }

        /** Eine Trennstelle zaehlt nur direkt im Lauf eines offenen Absatzes (nicht etwa als Tabulatorstopp). */
        private void trennstelle(String darstellung) {
            if (!absaetze.isEmpty() && "r".equals(elemente.peek())) {
                absaetze.peek().stuecke.add(Einheit.Stueck.ausTrennstelle(darstellung));
            }
        }

        private void feldZeichen(String art) throws DateiAbgelehnt {
            switch (art) {
                case "begin" -> {
                    Feld aussen = felder.peek();
                    if (aussen != null && aussen.offen && !aussen.innen) {
                        aussen.innen = true;
                        aussen.vorInnen = aussen.pruef.length();
                    }
                    felder.push(new Feld());
                }
                case "separate" -> {
                    Feld f = felder.peek();
                    if (f != null && f.offen) {
                        f.offen = false;
                        feldAbschliessen(f);
                    }
                }
                case "end" -> {
                    Feld f = felder.poll();
                    if (f != null && f.offen) {
                        feldAbschliessen(f);
                    }
                }
                default -> { }
            }
        }

        private void feldAbschliessen(Feld f) throws DateiAbgelehnt {
            feldPruefen(f.pruef.toString());
            if (f.innen && feldName(f.pruef.substring(0, f.vorInnen)).isEmpty()) {
                // der Name kommt aus einem inneren Feld und ist nicht zu pruefen: lieber ablehnen (M-2)
                throw new DateiAbgelehnt(Ablehnung.NICHT_GEPRUEFT, Teilart.EXTERNE_VERWEISE);
            }
            if (!f.stuecke.isEmpty()) {
                ausgeben(f.stuecke);
            }
        }

        /** Legt eine Einheit ab: hinter dem offenen Absatz oder, ohne Absatz, sofort. */
        private void ausgeben(List<Einheit.Stueck> stuecke) {
            Einheit e = new Einheit(stuecke);
            eingeordnet += segmente(stuecke);
            if (e.text().isEmpty()) {
                return;
            }
            Absatz offen = absaetze.peek();
            if (offen != null) {
                offen.danach.add(e);
            } else {
                einheiten.add(e);
            }
        }

        private static int segmente(List<Einheit.Stueck> stuecke) {
            int n = 0;
            for (Einheit.Stueck s : stuecke) {
                if (!s.trennstelle()) {
                    n++;
                }
            }
            return n;
        }

        @Override
        public void text(String text, int ordinal) throws DateiAbgelehnt {
            boolean einzeilig = text.indexOf('\n') < 0 && text.indexOf('\r') < 0;
            String oben = elemente.peek();
            if ("t".equals(oben) && einzeilig && !absaetze.isEmpty()) {
                textSegmente.add(ordinal);
                registriert++;
                absaetze.peek().stuecke.add(Einheit.Stueck.ausSegment(new Segment(teil, ordinal, false), text));
            } else if ("instrText".equals(oben)) {
                anweisungsText(text, ordinal, einzeilig);
            }
        }

        /**
         * Ein Textknoten einer Feldanweisung (S-2): Er geht immer in den Pruefungstext des offenen Feldes, auch mit
         * Zeilenumbruch (der gilt dort als Leerraum). Segment einer Einheit wird er nur ohne Zeilenumbruch; sonst ist
         * er Resttext.
         */
        private void anweisungsText(String text, int ordinal, boolean einzeilig) throws DateiAbgelehnt {
            Feld f = felder.peek();
            boolean imFeld = f != null && f.offen;
            if (imFeld) {
                f.pruef.append(text);
            } else {
                feldPruefen(text);
            }
            if (!einzeilig) {
                return;
            }
            textSegmente.add(ordinal);
            registriert++;
            Einheit.Stueck stueck = Einheit.Stueck.ausSegment(new Segment(teil, ordinal, false), text);
            if (imFeld) {
                f.stuecke.add(stueck);
            } else {
                ausgeben(List.of(stueck));
            }
        }

        @Override
        public void elementEnde(String praefix, String uri, String lokal, int tiefe) throws DateiAbgelehnt {
            elemente.pop();
            if (uri.equals(NS) && lokal.equals("p") && !absaetze.isEmpty()) {
                Absatz a = absaetze.pop();
                Einheit e = new Einheit(a.stuecke);
                eingeordnet += segmente(a.stuecke);
                List<Einheit> ziel = absaetze.isEmpty() ? einheiten : absaetze.peek().danach;
                if (!e.text().isEmpty()) {
                    ziel.add(e);
                }
                ziel.addAll(a.danach);
            }
            if (tiefe == 1) {
                while (!felder.isEmpty()) {
                    Feld f = felder.pop();
                    if (f.offen) {
                        feldAbschliessen(f);
                    }
                }
            }
        }

        /** Selbstpruefung: Jedes Segment liegt in genau einer ausgegebenen Einheit, sonst waere Text ungeprueft. */
        void abschliessen() throws DateiAbgelehnt {
            if (registriert != eingeordnet || !absaetze.isEmpty()) {
                throw new DateiAbgelehnt(Ablehnung.NICHT_GEPRUEFT, Teilart.SONSTIGES);
            }
        }
    }
}
