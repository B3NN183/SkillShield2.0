package de.skillshield.io.office;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateiformat;
import de.skillshield.io.Teilart;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Sammelt alles Textliche eines Pakets, das nicht Einheit ist (datei-import-stufe1 T-5, D-8, D-24; AK-34), als
 * Resttexte fuer die Restsuche. Das Netz unter der Positivliste: Was das Programm nicht ersetzen kann, aber in die
 * Ausgabe uebernimmt, wird mit demselben Scanner durchsucht.
 *
 * <p><b>Umfang (V-2).</b> Jeder Teil mit der Rolle Haupt-, Text-, Format- oder Huellenteil wird ganz gelesen, auch ein
 * Teil, der byte-gleich uebernommen wird: jeder Textknoten und jeder Attributwert, der kein Segment einer Einheit
 * ist, jeder Kommentar und jede Verarbeitungsanweisung (Ziel und Daten). Nur reiner Leerraum entfaellt. Die
 * Eigenschaftsteile werden beim Schreiben durch feste leere Wurzeln ersetzt und sind nicht dabei. Text ausserhalb der
 * Absatztexte ({@code w:t}), etwa Formeltext oder ein Textknoten mit Zeilenumbruch, ist deshalb Rest und wird nie
 * ersetzt (Grenze G-38); ein Fund dort sperrt das Speichern, und nur die Abwahl derselben Zeichenfolge in der
 * Fundtabelle gibt es frei (Grenze G-37).
 *
 * <p><b>Namen (V-1, Entscheidung).</b> Auch die Namen sind ein Kanal: lokale Namen von Elementen und Attributen,
 * Namensraum-Praefixe und die Adresse eines Namensraums, der nicht genau in der festen Liste
 * ({@link Paketregeln#namensraumBekannt}) steht. Sie werden wie Text durchsucht (jeder verschiedene Name einmal),
 * statt gegen eine Liste aller Namen von OOXML zu pruefen: Eine solche Liste umfasst Hunderte Namen, jeder fehlende
 * lehnte ein echtes Dokument ab; der Scanner dagegen findet in einem einzelnen Namen praktisch nichts (Messung am
 * Fehlalarm-Korpus, {@code WordRestsucheTest}). Namen, die ein strenger Leser schon exakt prueft (Huellenteile), sind
 * ohnehin fest.
 *
 * <p><b>Ausnahmen, nur mit Nachweis (D-24 b, c, V-3).</b> In den Huellenteilen ({@code [Content_Types].xml} und
 * {@code .rels}) lesen {@link Officepaket#laden} nur feste Elemente und Attribute; ihre Werte {@code ContentType},
 * {@code Type}, {@code TargetMode}, {@code PartName}, das interne {@code Target}, {@code Id} (die Form {@code rId<N>},
 * hoechstens sechs Ziffern, Grenze G-33) und {@code Extension} ({@code rels} oder {@code xml}) sind dort gegen feste
 * Listen geprueft und entfallen; der Ziffernkanal von {@code Id} und die Pruefstandsform der Teilnamen sind das
 * bekannte Restrisiko von G-33 (V-8). In allen anderen Teilen entfaellt ein Wert nur, wenn er die technische Form der
 * Tabelle {@link Paketregeln#technischeForm} hat. Die Hyperlink-Ziele der {@code .rels} sind Segmente und stehen als
 * Einheiten in der Fundtabelle (V-4).
 *
 * <p><b>Erweitert durch datei-import-stufe1 T-6.</b> Der Wert {@code v} einer Zahl-, Datums-, Wahrheits- oder
 * Fehlerzelle ist ein Textknoten und entfaellt nur, wenn {@code ExcelAuszug} ihn mit der strengen Form seines Typs
 * als technisch gemeldet hat ({@code technischeTexte}). Werte, die nur an den festen Standardstellen mit geprueftem
 * Elternelement (Format- und Schriftnamen, {@link Paketregeln#standardStelle}) stehen, bleiben Resttext, sind aber
 * getrennt aufgefuehrt ({@link Ergebnis#nurGanz()}); die Restsuche sucht sie nur als ganzen Wert, wenn der Wert
 * zusaetzlich ein eingebauter Name ist (Grenze G-40).
 */
final class Resttexte {

    private Resttexte() {
    }

    /**
     * Sammelt die Resttexte aller Teile.
     *
     * @param paket       das gepruefte Paket
     * @param textSegmente je Teil die laufenden Nummern der Textknoten, die Segment einer Einheit sind
     * @param attributSegmente je Teil die laufenden Nummern der Attributwerte, die Segment einer Einheit sind
     * @return die verschiedenen Resttexte in der Reihenfolge des ersten Auftretens
     */
    static List<String> sammeln(Officepaket paket, Map<Integer, Set<Integer>> textSegmente,
            Map<Integer, Set<Integer>> attributSegmente) throws DateiAbgelehnt {
        return sammeln(paket, textSegmente, attributSegmente, Map.of()).alle();
    }

    /**
     * Die Resttexte und, davon getrennt, die Standardwerte (Erweitert durch datei-import-stufe1 T-6).
     *
     * @param alle    die verschiedenen Resttexte in der Reihenfolge des ersten Auftretens
     * @param nurGanz die Werte, die nur an festen Standardstellen mit geprueftem Elternelement vorkommen
     *                ({@link Paketregeln#standardStelle}); die Restsuche sucht sie nur dann nur als ganzen Wert, wenn
     *                sie zusaetzlich auf der Liste der eingebauten Namen stehen ({@code Restsuche#eingebaut})
     */
    record Ergebnis(List<String> alle, Set<String> nurGanz) {
        /** Nur Zahlen, nie ein Resttext (S-5). */
        @Override
        public String toString() {
            return "Ergebnis[resttexte=" + alle.size() + ", nurGanz=" + nurGanz.size() + "]";
        }
    }

    /**
     * Wie {@link #sammeln(Officepaket, Map, Map)}, mit den Textknoten, die eine nachgewiesene technische Form haben
     * (T-6: Wert einer Zahl-, Datums-, Wahrheits- oder Fehlerzelle) und der Trennung der Standardwerte.
     *
     * @param technischeTexte je Teil die laufenden Nummern der Textknoten, die die Restsuche auslassen darf
     */
    static Ergebnis sammeln(Officepaket paket, Map<Integer, Set<Integer>> textSegmente,
            Map<Integer, Set<Integer>> attributSegmente, Map<Integer, Set<Integer>> technischeTexte)
            throws DateiAbgelehnt {
        Set<String> alle = new LinkedHashSet<>();
        Set<String> standard = new HashSet<>();
        Set<String> sonst = new HashSet<>();
        List<Officepaket.Teil> teile = paket.teile();
        for (int i = 0; i < teile.size(); i++) {
            Officepaket.Teil t = teile.get(i);
            Paketregeln.Rolle rolle = t.einstufung().rolle();
            if (rolle.geleert()) {
                continue;
            }
            boolean huelle = rolle == Paketregeln.Rolle.HUELLE;
            Sammler s = new Sammler(alle, huelle, huelle ? null : standard, sonst,
                    paket.format(), textSegmente.getOrDefault(i, Set.of()), attributSegmente.getOrDefault(i, Set.of()),
                    technischeTexte.getOrDefault(i, Set.of()), paket.verweisKennungen(t.name()));
            XmlLeser.lesen(t.daten(), s);
        }
        standard.removeAll(sonst);
        return new Ergebnis(List.copyOf(alle), Set.copyOf(standard));
    }

    /** Die Attribute der Huellenteile, die {@link Officepaket#laden} gegen feste Listen prueft (V-3, S-1). */
    private static final Set<String> HUELLEN_ATTRIBUTE = Set.of("Id", "Type", "TargetMode", "Extension", "PartName",
            "ContentType");

    private static boolean extern(List<XmlLeser.Attribut> attribute) {
        for (XmlLeser.Attribut a : attribute) {
            if (a.lokal().equals("TargetMode") && a.wert().equals("External")) {
                return true;
            }
        }
        return false;
    }

    private static boolean nurLeerraum(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (!XmlLeser.xmlLeerraum(s.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    /** Liest einen Teil und legt alles ab, was nicht Segment und nicht nachweislich technisch ist. */
    private static final class Sammler implements XmlLeser.Besucher {
        private final Set<String> ziel;
        private final boolean huelle;
        /** Die Standardwerte (nicht in den Huellenteilen), sonst {@code null}. */
        private final Set<String> standard;
        /** Alles, was nicht an einer Standardstelle steht. */
        private final Set<String> sonst;
        private final Dateiformat format;
        private final Set<Integer> textSegmente;
        private final Set<Integer> attributSegmente;
        private final Set<Integer> technischeTexte;
        private final Set<String> verweisIds;
        /** Die lokalen Namen der offenen Elemente (oben das innerste): fuer die Pruefung des Elternelements. */
        private final Deque<String> eltern = new ArrayDeque<>();

        Sammler(Set<String> ziel, boolean huelle, Set<String> standard, Set<String> sonst, Dateiformat format,
                Set<Integer> textSegmente, Set<Integer> attributSegmente, Set<Integer> technischeTexte,
                Set<String> verweisIds) {
            this.ziel = ziel;
            this.huelle = huelle;
            this.standard = standard;
            this.sonst = sonst;
            this.format = format;
            this.textSegmente = textSegmente;
            this.attributSegmente = attributSegmente;
            this.technischeTexte = technischeTexte;
            this.verweisIds = verweisIds;
        }

        private void ablegen(String s) {
            if (!s.isEmpty() && !nurLeerraum(s)) {
                ziel.add(s);
                sonst.add(s);
            }
        }

        /** Ein Wert an einer festen Standardstelle (T-6): wird nur als ganzer Wert gesucht. */
        private void standardAblegen(String s) {
            if (!s.isEmpty() && !nurLeerraum(s)) {
                ziel.add(s);
                standard.add(s);
            }
        }

        private void namensraumAblegen(String praefix, String uri) {
            ablegen(praefix);
            if (!Paketregeln.namensraumBekannt(uri)) {
                ablegen(uri);
            }
        }

        @Override
        public void elementStart(String praefix, String uri, String lokal, List<XmlLeser.Namensraum> deklarationen,
                List<XmlLeser.Attribut> attribute, int tiefe, int elementNr) throws DateiAbgelehnt {
            String elternName = eltern.isEmpty() ? "" : eltern.peek();
            eltern.push(lokal);
            ablegen(lokal);
            namensraumAblegen(praefix, uri);
            for (XmlLeser.Namensraum n : deklarationen) {
                namensraumAblegen(n.praefix(), n.uri());
            }
            for (XmlLeser.Attribut a : attribute) {
                ablegen(a.lokal());
                namensraumAblegen(a.praefix(), a.uri());
                if (attributSegmente.contains(a.ordinal())) {
                    continue;
                }
                boolean technisch;
                if (huelle) {
                    technisch = a.uri().isEmpty() && HUELLEN_ATTRIBUTE.contains(a.lokal());
                    if (a.uri().isEmpty() && a.lokal().equals("Target")) {
                        if (extern(attribute)) {
                            // ein externes Ziel, das kein Segment wurde: lieber ablehnen als durchlassen (S-1)
                            throw new DateiAbgelehnt(Ablehnung.NICHT_GEPRUEFT, Teilart.EXTERNE_VERWEISE);
                        }
                        technisch = true;
                    }
                } else {
                    technisch = Paketregeln.technischeForm(uri, format, a.uri(), lokal, a.lokal(), a.wert(),
                            verweisIds);
                }
                if (!technisch) {
                    if (standard != null
                            && Paketregeln.standardStelle(format, uri, elternName, lokal, a.uri(), a.lokal())) {
                        standardAblegen(a.wert());
                    } else {
                        ablegen(a.wert());
                    }
                }
            }
        }

        @Override
        public void elementEnde(String praefix, String uri, String lokal, int tiefe) {
            eltern.pop();
        }

        @Override
        public void text(String text, int ordinal) {
            if (!textSegmente.contains(ordinal) && !technischeTexte.contains(ordinal)) {
                ablegen(text);
            }
        }

        @Override
        public void kommentar(String text) {
            ablegen(text);
        }

        @Override
        public void anweisung(String ziel, String daten) {
            ablegen(ziel);
            ablegen(daten);
        }
    }
}
