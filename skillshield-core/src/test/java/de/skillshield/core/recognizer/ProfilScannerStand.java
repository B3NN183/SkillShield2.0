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
 * <p>Aufwand: der Standard-Scan wie bisher, der Profil-Erkenner linear in der Textlaenge, dazu die Lueckenregel in
 * O((k + m + s) log (k + m + s)) (Javadoc von {@link TextScanner}). Es gibt keinen regulaeren Ausdruck. Der Scanner
 * ist unveraenderlich und haelt keinen Textinhalt; sein {@code toString()} nennt nur die Zahl der Erkenner.
 */
public final class ProfilScannerStand {

    private final TextScanner basis;
    private final Recognizer profil;
    private final List<Recognizer> erkenner;

    /**
     * @param basis  der Standard-Scanner, nicht {@code null}
     * @param profil der Profil-Erkenner, nicht {@code null}
     * @throws NullPointerException wenn ein Argument {@code null} ist (Meldung {@code basis} bzw. {@code profil})
     */
    public ProfilScannerStand(TextScanner basis, Recognizer profil) {
        this.basis = Objects.requireNonNull(basis, "basis");
        this.profil = Objects.requireNonNull(profil, "profil");
        List<Recognizer> liste = new ArrayList<>(basis.recognizers());
        liste.add(profil);
        this.erkenner = List.copyOf(liste);
    }

    /**
     * Die Erkenner in der Aufrufreihenfolge: {@code basis.recognizers()} unveraendert, dahinter der Profil-Erkenner
     * (AK-57). Tests fuer die Schutzgarantie nehmen diese Liste.
     *
     * @return unveraenderliche Liste
     */
    public List<Recognizer> recognizers() {
        return erkenner;
    }

    /**
     * Durchsucht den Text: Standard-Scan, dann Profil-Funde nur in den Luecken.
     *
     * @param text der Text, nicht {@code null}
     * @return unveraenderliche, ueberlappungsfreie Fundliste, aufsteigend nach {@code start}
     * @throws NullPointerException  bei {@code null} als Text (Meldung {@code text}) oder wenn der Profil-Erkenner
     *                               {@code null} liefert
     * @throws IllegalStateException wenn der Profil-Erkenner einen Fund liefert, der nicht zum Text passt (ohne
     *                               Fundwert in der Meldung), oder eine {@link RuntimeException} wirft (die Meldung
     *                               nennt nur Index und Klassenname; keine Ursache, keine unterdrueckten Ausnahmen)
     */
    public List<Finding> scan(String text) {
        Objects.requireNonNull(text, "text");
        List<Finding> alt = basis.scan(text);
        List<Finding> kandidaten = detect(text);
        return TextScanner.luecken(text, kandidaten, alt);
    }

    /** Ruft den Profil-Erkenner auf und kapselt seine Ausnahmen klartextfrei (wie {@code TextScanner}). */
    private List<Finding> detect(String text) {
        List<Finding> gefunden;
        try {
            gefunden = profil.detect(text);
        } catch (RuntimeException e) {
            throw new IllegalStateException("Erkenner an Index " + basis.recognizers().size()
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
