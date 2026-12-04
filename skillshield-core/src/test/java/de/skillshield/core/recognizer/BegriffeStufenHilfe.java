package de.skillshield.core.recognizer;

import de.skillshield.core.model.Finding;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * Zugang der Messtests von eigene-begriffe (T-1) zur Lueckenregel {@code TextScanner.luecken}, die paketintern ist
 * (Plan 7.1, V-2: "TextScanner.luecken aus einem Test im Paket recognizer"). Die Klasse liegt im Paket des Produkts,
 * weil nur dort {@code luecken} erreichbar ist; sie nimmt nichts am Produkt vor und bildet nur den Prototyp der
 * letzten Lueckenstufe nach: Standard-Scan, dann (falls vorhanden) die Profil-Kandidaten in den Luecken, dann die
 * Kandidaten der eigenen Begriffe in den Luecken des Ergebnisses. Ab Abnahme von T-1 eingefroren; es sind nur
 * Ergaenzungen erlaubt. Meldungen und Rueckgaben enthalten keinen Textinhalt.
 */
public final class BegriffeStufenHilfe {

    /** Die Quelle der Funde aus eigenen Begriffen (Plan 1.5). */
    public static final String QUELLE_EIGENER_BEGRIFF = "eigener-begriff";

    private BegriffeStufenHilfe() {
    }

    /** Umhuellt einen Erkenner so, dass jeder Fund die Quelle {@code eigener-begriff} traegt (sonst unveraendert). */
    public static Recognizer alsEigenerBegriff(Recognizer erkenner) {
        Objects.requireNonNull(erkenner, "erkenner");
        return text -> {
            List<Finding> neu = new ArrayList<>();
            for (Finding f : erkenner.detect(text)) {
                neu.add(new Finding(f.type(), f.originalValue(), f.start(), f.end(), f.confidence(),
                        QUELLE_EIGENER_BEGRIFF));
            }
            return neu;
        };
    }

    /**
     * Der Prototyp der Scanfunktion mit eigenen Begriffen als letzter Lueckenstufe.
     *
     * @param profil   der Profil-Erkenner oder {@code null} (kein Admin-Profil)
     * @param begriffe der Erkenner der eigenen Begriffe (Quelle wird auf {@code eigener-begriff} gesetzt)
     */
    public static Function<String, List<Finding>> prototyp(Recognizer profil, Recognizer begriffe) {
        Objects.requireNonNull(begriffe, "begriffe");
        TextScanner standard = TextScanner.standard();
        Recognizer eigene = alsEigenerBegriff(begriffe);
        return text -> {
            List<Finding> e = standard.scan(text);
            if (profil != null) {
                e = TextScanner.luecken(text, profil.detect(text), e);
            }
            return TextScanner.luecken(text, eigene.detect(text), e);
        };
    }
}
