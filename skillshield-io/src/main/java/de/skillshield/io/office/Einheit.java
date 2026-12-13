package de.skillshield.io.office;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.export.Ersetzung;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Eine Einheit einer Office-Datei (datei-import-stufe1 T-4, D-20, D-21): eine Folge von Segmenten und Trennstellen,
 * deren Texte hintereinander den Text der Einheit ergeben (ein Absatz, eine Feldanweisung, eine Zeichenfolge). Eine
 * Einheit enthaelt nie {@code \n}. Die Zerlegung der Teile in Einheiten gehoert zu den Auszuegen (T-5, T-6); diese
 * Klasse beschreibt nur die Einheit selbst und kennt die Verteilregel.
 *
 * <p><b>Verteilregel (D-21).</b> Eine Ersetzung {@code [start, ende) -> neu} wird so verteilt: {@code neu} steht in dem
 * Segment, in dem {@code start} liegt; die uebrigen Segmente verlieren nur ihre Zeichen im Bereich; jedes Segment
 * bleibt erhalten, auch leer; nichts ausserhalb des Bereichs aendert sich. Ein Bereich, der eine Trennstelle beruehrt,
 * ist nicht ersetzbar (M-15, AK-38).
 */
public final class Einheit {

    /**
     * Ein Stueck der Einheit: ein Segment mit seinem Text oder eine Trennstelle ({@code segment == null}).
     * {@code toString()} nennt den Text nicht.
     */
    public record Stueck(Segment segment, String text, boolean umbruch) {

        /** Der Zeilenumbruch im Text eines Segments erscheint in der Einheit als dieses Zeichen (D-20). */
        public static final char UMBRUCH = '\u000B';

        /** Ein Stueck ohne Umbrueche (Erweitert durch datei-import-stufe1 T-6: die Form des Bestands). */
        public Stueck(Segment segment, String text) {
            this(segment, text, false);
        }

        /** Ein Stueck mit Segment. */
        public static Stueck ausSegment(Segment segment, String text) {
            return new Stueck(Objects.requireNonNull(segment, "segment"), text, false);
        }

        /**
         * Ein Stueck mit Segment, dessen Text Zeilenumbrueche ({@code \n}) enthalten darf (Excel-Zelltext, D-20): In
         * der Einheit steht an ihrer Stelle {@link #UMBRUCH}; beim Schreiben wird es zurueckgesetzt. U+000B kann in
         * XML 1.0 nicht vorkommen, die Abbildung ist also eindeutig. Ein Fund, der das Zeichen enthaelt, ist nicht
         * ersetzbar (AK-38).
         */
        public static Stueck ausSegmentMitUmbruechen(Segment segment, String text) {
            Objects.requireNonNull(text, "text");
            return new Stueck(Objects.requireNonNull(segment, "segment"), text.replace('\n', UMBRUCH), true);
        }

        /** Eine Trennstelle (Umbruch, Tabulator, Bindestrich, Symbol) mit ihrem Darstellungszeichen. */
        public static Stueck ausTrennstelle(String zeichen) {
            return new Stueck(null, zeichen, false);
        }

        public Stueck {
            Objects.requireNonNull(text, "text");
            if (text.indexOf('\n') >= 0) {
                throw new IllegalArgumentException("Ein Stueck enthaelt nie einen Zeilenumbruch");
            }
        }

        /** Ob das Stueck eine Trennstelle ist. */
        public boolean trennstelle() {
            return segment == null;
        }

        @Override
        public String toString() {
            return (segment == null ? "Trennstelle" : "Segment") + "[" + text.length() + "]";
        }
    }

    private final List<Stueck> stuecke;
    private final int[] anfaenge;
    private final String text;

    /** Baut die Einheit aus ihren Stuecken in Reihenfolge. */
    public Einheit(List<Stueck> stuecke) {
        this.stuecke = List.copyOf(stuecke);
        this.anfaenge = new int[this.stuecke.size() + 1];
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < this.stuecke.size(); i++) {
            anfaenge[i] = sb.length();
            sb.append(this.stuecke.get(i).text());
        }
        anfaenge[this.stuecke.size()] = sb.length();
        this.text = sb.toString();
    }

    /** Der Text der Einheit (ohne Zeilenumbruch). */
    public String text() {
        return text;
    }

    /** Die Stuecke in Reihenfolge. */
    public List<Stueck> stuecke() {
        return stuecke;
    }

    /** Die Segmente in Reihenfolge. */
    public List<Segment> segmente() {
        List<Segment> segmente = new ArrayList<>();
        for (Stueck s : stuecke) {
            if (!s.trennstelle()) {
                segmente.add(s.segment());
            }
        }
        return segmente;
    }

    /** Ob der Bereich ersetzbar ist: nicht leer, in der Einheit und ohne Trennstelle (AK-38). */
    public boolean ersetzbar(int start, int ende) {
        if (start < 0 || ende <= start || ende > text.length()) {
            return false;
        }
        for (int i = 0; i < stuecke.size(); i++) {
            if (stuecke.get(i).trennstelle() && anfaenge[i] < ende && anfaenge[i + 1] > start) {
                return false;
            }
        }
        // Erweitert durch datei-import-stufe1 T-6: ein Umbruch im Text eines Segments ist ebenfalls eine Trennstelle
        int umbruch = text.indexOf(Stueck.UMBRUCH, start);
        return umbruch < 0 || umbruch >= ende;
    }

    /**
     * Verteilt die Ersetzungen auf die Segmente (D-21).
     *
     * @param ersetzungen aufsteigend, ohne Ueberlappung, jede nicht leer und innerhalb der Einheit
     * @return die neuen Texte der geaenderten Segmente (nur diese), in der Reihenfolge der Einheit
     * @throws DateiAbgelehnt M-15, wenn eine Ersetzung eine Trennstelle beruehrt; M-17 bei ungueltigen Bereichen
     */
    public Map<Segment, String> verteilen(List<Ersetzung> ersetzungen) throws DateiAbgelehnt {
        int vorher = 0;
        for (Ersetzung r : ersetzungen) {
            if (r.start() < vorher || r.ende() <= r.start() || r.ende() > text.length()) {
                throw new DateiAbgelehnt(Ablehnung.NICHT_GESPEICHERT);
            }
            if (!ersetzbar(r.start(), r.ende())) {
                throw new DateiAbgelehnt(Ablehnung.NICHT_ERSETZBAR, 1);
            }
            vorher = r.ende();
        }
        Map<Segment, String> ergebnis = new LinkedHashMap<>();
        for (int i = 0; i < stuecke.size(); i++) {
            Stueck s = stuecke.get(i);
            if (s.trennstelle()) {
                continue;
            }
            int von = anfaenge[i];
            int bis = anfaenge[i + 1];
            StringBuilder neu = new StringBuilder();
            int pos = von;
            boolean geaendert = false;
            for (Ersetzung r : ersetzungen) {
                if (r.ende() <= von || r.start() >= bis) {
                    continue;
                }
                geaendert = true;
                int a = Math.max(r.start(), von);
                neu.append(text, pos, a);
                if (r.start() >= von) {
                    neu.append(r.neu());
                }
                pos = Math.min(r.ende(), bis);
            }
            if (geaendert) {
                neu.append(text, pos, bis);
                // Erweitert durch datei-import-stufe1 T-6: das Darstellungszeichen zurueck in den Zeilenumbruch
                ergebnis.put(s.segment(), s.umbruch() ? neu.toString().replace(Stueck.UMBRUCH, '\n')
                        : neu.toString());
            }
        }
        return ergebnis;
    }

    @Override
    public String toString() {
        return "Einheit[" + stuecke.size() + " Stuecke, " + text.length() + " Zeichen]";
    }
}
