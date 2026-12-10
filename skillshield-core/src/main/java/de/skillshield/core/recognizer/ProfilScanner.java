package de.skillshield.core.recognizer;

import de.skillshield.core.model.Finding;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Standard-Scan plus Profil-Funde in den Luecken (Plan profil-grundlage, Kapitel 1.2; Anforderung D-11, D-15,
 * AK-34 bis AK-38, AK-57).
 *
 * <p>Ablauf von {@link #scan(String)}: (1) {@code alt = basis.scan(text)}, Schritt fuer Schritt der heutige Scan mit
 * {@code TextScanner.standard()}; (2) die Kandidaten des Profil-Erkenners, gekapselt wie in {@link TextScanner}
 * (eine {@link RuntimeException} wird zu einer {@link IllegalStateException} mit Index und Klassenname, ohne
 * Ursache und ohne Meldung des Erkenners; {@code null} und Funde, die nicht zum Text passen, werden abgelehnt);
 * (3) die Lueckenregel {@link TextScanner#luecken}, dieselbe wie fuer PASSWORT und TOKEN: Jeder Profil-Kandidat wird
 * auf die Teile ausserhalb aller Funde von {@code alt} zugeschnitten; liegt er ganz in {@code alt}, entfaellt er.
 * Ohne Kandidaten ist das Ergebnis die Liste {@code alt} selbst; ein Scanner ohne Profil ist also genau
 * {@code TextScanner.standard()} (die Oberflaeche ruft ihn dann unmittelbar auf).
 *
 * <p>Eigenschaften (a) bis (d) der Lueckenregel (Beweis im Javadoc von {@link TextScanner}), mit "Profiltyp" statt
 * "PASSWORT oder TOKEN": (a) jeder Fund von {@code alt} steht feldgleich im Ergebnis (Typ, Bereich, Konfidenz,
 * Quelle, Originalwert); (b) jeder weitere Fund stammt aus Profil-Kandidaten, ueberlappt keinen Fund von {@code alt}
 * und hat den Typ des Kandidaten; (c) die Abdeckung des Ergebnisses ist die Abdeckung von {@code alt} vereinigt mit
 * den Positionen aller Profil-Kandidaten (Schutzgarantie); (d) das Ergebnis haengt nicht von der Reihenfolge der
 * Kandidaten ab. Folgen: Ein Wort ganz in einem eingebauten Fund ({@code ArvisPro} in Pfad, URL oder E-Mail-Adresse)
 * ergibt keinen Profil-Fund (G-6); ein Profilwort, das einen eingebauten Fund nur teilweise ueberlappt, laesst den
 * eingebauten Fund unveraendert, und der Teil ausserhalb bleibt als Teilstueck mit Profiltyp, Profilquelle und Stufe
 * (G-15, ohne Kuerzung des Stuecks); ein Profil-Fund neben PASSWORT, TOKEN oder KV-Fund aendert diese nicht. Der
 * {@code ConflictResolver} und der {@code TextScanner} bleiben unveraendert.
 *
 * <p>Bekannte Grenzen G-6 und G-15 (je ein Test {@code bekannteGrenze...} in {@code ProfilScannerTest}): G-6 das Wort
 * in einem eingebauten Fund hat dort keinen eigenen Platzhalter; G-15 die Teilueberlappung ersetzt nur den Teil
 * ausserhalb. Die uebrigen Grenzen der Profil-Erkennung nennt das Javadoc von
 * {@code de.skillshield.core.profil.ProfilErkenner}.
 *
 * <p>Eigene Begriffe (Feature eigene-begriffe): Der Konstruktor mit drei Argumenten haengt hinter die Profil-Stufe
 * eine letzte Stufe mit derselben Lueckenregel. Das Ergebnis der Profil-Stufe ist dann das {@code alt} der letzten
 * Stufe; fuer sie gelten (a) bis (d) ebenso. Steht dasselbe Wort im Profil und unter den eigenen Begriffen, gewinnt
 * das Profil; ein Begriff ganz in einem frueheren Fund entfaellt; ein teilweise ueberlappender Begriff laesst den
 * frueheren Fund unveraendert und bleibt mit dem Stueck ausserhalb (G-11). Ohne letzte Stufe ({@code null}) und im
 * Konstruktor mit zwei Argumenten ist der Ablauf Zeile fuer Zeile der bisherige (belegt durch einen Differenztest
 * gegen die eingefrorene Kopie).
 *
 * <p>NAME als letzte Stufe (Plan personennamen-erkennung, Kapitel 1.1; D-11): {@code basis.stufen(text)} liefert die
 * Fundliste des Standard-Scans ohne die NAME-Stufe ({@code bisher}, feldgleich die heutige Ausgabe von
 * {@code basis.scan} vor diesem Feature) und die NAME-Kandidaten. Profil- und Begriffs-Kandidaten werden wie oben in
 * die Luecken von {@code bisher} gelegt; danach wird {@link TextScanner#lueckenMitBuchstaben} mit den NAME-Kandidaten
 * auf das Ergebnis angewendet. Ein gepflegtes Wort bleibt damit ein Profil-Fund oder ein Fund {@code eigener-begriff}
 * mit seinem Typ; NAME fuellt nur die Luecken (Eigenschaften (a) bis (e) im Javadoc von {@link TextScanner};
 * Reststuecke ohne Buchstaben entfallen). Ohne NAME-Kandidaten ist das Ergebnis die Liste der Profil- und
 * Begriffs-Stufe selbst. Die Erkennerliste {@link #recognizers()} bleibt "Basis, Profil, Begriffe"; die NAME-Stufe
 * laeuft trotz ihres Index 13 in der Basis als letzte. Fehler des Profil-Erkenners nennen deshalb den Index
 * {@code basis.recognizers().size()}, die der Begriffe den Index {@code basis.recognizers().size() + 1}.
 *
 * <p>Aufwand: der Standard-Scan wie bisher, der Profil-Erkenner linear in der Textlaenge, dazu die Lueckenregel in
 * O((k + m + s) log (k + m + s)) (Javadoc von {@link TextScanner}). Es gibt keinen regulaeren Ausdruck. Der Scanner
 * ist unveraenderlich und haelt keinen Textinhalt; sein {@code toString()} nennt nur die Zahl der Erkenner.
 */
public final class ProfilScanner {

    private final TextScanner basis;
    private final Recognizer profil;
    private final Recognizer begriffe;
    private final List<Recognizer> erkenner;

    /**
     * @param basis  der Standard-Scanner, nicht {@code null}
     * @param profil der Profil-Erkenner, nicht {@code null}
     * @throws NullPointerException wenn ein Argument {@code null} ist (Meldung {@code basis} bzw. {@code profil})
     */
    public ProfilScanner(TextScanner basis, Recognizer profil) {
        this.basis = Objects.requireNonNull(basis, "basis");
        this.profil = Objects.requireNonNull(profil, "profil");
        this.begriffe = null;
        List<Recognizer> liste = new ArrayList<>(basis.recognizers());
        liste.add(profil);
        this.erkenner = List.copyOf(liste);
    }

    /**
     * Wie der Konstruktor mit zwei Argumenten, dahinter eine weitere Luecken-Stufe fuer die eigenen Begriffe (Plan
     * eigene-begriffe, Kapitel 1.2 und Nachtrag zu T-1, Punkt 1): Nach der Profil-Stufe wird dieselbe Lueckenregel ein
     * zweites Mal angewendet, mit der Fundliste der Profil-Stufe als {@code alt}. Kein frueherer Fund aendert sich
     * dadurch (Eigenschaften (a) bis (d) je Stufe). Ein Fehler des Erkenners der zweiten Stufe nennt den Index
     * {@code basis.recognizers().size() + 1}.
     *
     * @param basis    der Standard-Scanner, nicht {@code null}
     * @param profil   der Profil-Erkenner (erste Stufe), nicht {@code null}
     * @param begriffe der Erkenner der eigenen Begriffe (letzte Stufe); {@code null} heisst: keine Stufe, dann ist das
     *                 Ergebnis in jedem Fall das des Konstruktors mit zwei Argumenten
     * @throws NullPointerException wenn {@code basis} oder {@code profil} {@code null} ist (Meldung {@code basis}
     *                              bzw. {@code profil})
     */
    public ProfilScanner(TextScanner basis, Recognizer profil, Recognizer begriffe) {
        this.basis = Objects.requireNonNull(basis, "basis");
        this.profil = Objects.requireNonNull(profil, "profil");
        this.begriffe = begriffe;
        List<Recognizer> liste = new ArrayList<>(basis.recognizers());
        liste.add(profil);
        if (begriffe != null) {
            liste.add(begriffe);
        }
        this.erkenner = List.copyOf(liste);
    }

    /**
     * Die Erkenner in der Aufrufreihenfolge: {@code basis.recognizers()} unveraendert, dahinter der Profil-Erkenner
     * (AK-57), und, falls es eine letzte Stufe gibt, dahinter der Erkenner der eigenen Begriffe. Tests fuer die
     * Schutzgarantie nehmen diese Liste.
     *
     * @return unveraenderliche Liste
     */
    public List<Recognizer> recognizers() {
        return erkenner;
    }

    /**
     * Durchsucht den Text: Standard-Scan, dann Profil-Funde nur in den Luecken, dann (falls es die letzte Stufe gibt)
     * die Funde der eigenen Begriffe nur in den Luecken des bisherigen Ergebnisses.
     *
     * @param text der Text, nicht {@code null}
     * @return unveraenderliche, ueberlappungsfreie Fundliste, aufsteigend nach {@code start}
     * @throws NullPointerException  bei {@code null} als Text (Meldung {@code text}) oder wenn der Profil-Erkenner
     *                               oder der Erkenner der letzten Stufe {@code null} liefert
     * @throws IllegalStateException wenn der Profil-Erkenner oder der Erkenner der letzten Stufe einen Fund liefert,
     *                               der nicht zum Text passt (ohne Fundwert in der Meldung), oder eine
     *                               {@link RuntimeException} wirft (die Meldung nennt nur Index und Klassenname; keine
     *                               Ursache, keine unterdrueckten Ausnahmen)
     */
    public List<Finding> scan(String text) {
        Objects.requireNonNull(text, "text");
        TextScanner.Stufen s = basis.stufen(text);
        List<Finding> kandidaten = detect(profil, text, 0);
        List<Finding> ergebnis = TextScanner.luecken(text, kandidaten, s.bisher());
        if (begriffe != null) {
            ergebnis = TextScanner.luecken(text, detect(begriffe, text, 1), ergebnis);
        }
        return TextScanner.lueckenMitBuchstaben(text, s.namen(), ergebnis);
    }

    /** Ruft einen Erkenner einer Stufe auf und kapselt seine Ausnahmen klartextfrei (wie {@code TextScanner}). */
    private List<Finding> detect(Recognizer stufe, String text, int stufenIndex) {
        List<Finding> gefunden;
        try {
            gefunden = stufe.detect(text);
        } catch (RuntimeException e) {
            throw new IllegalStateException("Erkenner an Index " + (basis.recognizers().size() + stufenIndex)
                    + " fehlgeschlagen: " + e.getClass().getName());
        }
        Objects.requireNonNull(gefunden, "Erkenner lieferte null");
        for (Finding f : gefunden) {
            Objects.requireNonNull(f, "Erkenner lieferte null-Element");
            if (!text.regionMatches(f.start(), f.originalValue(), 0, f.originalValue().length())) {
                throw new IllegalStateException("Erkenner lieferte einen Fund, der nicht zum Text passt");
            }
        }
        return gefunden;
    }

    @Override
    public String toString() {
        return "ProfilScanner[erkenner=" + erkenner.size() + "]";
    }
}
