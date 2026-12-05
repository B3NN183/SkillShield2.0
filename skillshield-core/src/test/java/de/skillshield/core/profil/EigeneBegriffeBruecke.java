package de.skillshield.core.profil;

import de.skillshield.core.BegriffePruefstand;
import de.skillshield.core.model.Finding;
import de.skillshield.core.recognizer.ProfilScanner;
import de.skillshield.core.recognizer.Recognizer;
import de.skillshield.core.recognizer.TextScanner;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * Brueckenklasse des Pruefstands von eigene-begriffe (Plan, Nachtrag zu T-2 Punkt 10; T-3): Sie liegt im Testpaket
 * {@code de.skillshield.core.profil}, weil nur von dort die paketinterne Pruefung {@code EigeneBegriffe.pruefen}
 * erreichbar ist, und belegt die Haken {@code BegriffePruefstand.ECHT}, {@code ECHT_INHALT}, {@code ECHT_MARKIERUNG}
 * und {@code ECHT_NEU}. Der Pruefstand selbst importiert nichts aus {@code EigeneBegriffe} (das Importverbot in
 * {@code BegriffeReferenzUnabhaengigkeitTest} bleibt). Die Klasse enthaelt keine Regel, sie ruft nur das Produkt auf
 * und uebersetzt Ergebnisse in die Typen des Pruefstands. Meldungen nennen nie einen Inhalt.
 */
public final class EigeneBegriffeBruecke {

    private static final String PRUEFSUMME = "ab".repeat(32);

    private EigeneBegriffeBruecke() {
    }

    /**
     * Die Scanfabrik des Produkts: Standard-Scan, Admin-Profil (falls Bytes gegeben) und die eigenen Begriffe als
     * letzte Lueckenstufe (der Weg, den die Sitzung ab T-4 geht). Bytes, die nicht bestehen, ergeben eine Ausnahme.
     */
    public static BegriffePruefstand.ScanFabrik scanFabrik() {
        return (adminProfil, begriffe) -> {
            Optional<EigeneBegriffe> eintrag = EigeneBegriffe.lesen(begriffe);
            if (eintrag.isEmpty()) {
                throw new IllegalArgumentException("inhalt");
            }
            TextScanner standard = TextScanner.standard();
            Recognizer profil = adminProfil == null ? null : ProfilLeser.lesen(adminProfil, PRUEFSUMME).erkenner();
            Recognizer erkenner = eintrag.get().erkenner().orElse(null);
            if (profil == null && erkenner == null) {
                return standard::scan;
            }
            Recognizer stufe1 = profil == null ? text -> {
                Objects.requireNonNull(text, "text");
                return List.<Finding>of();
            } : profil;
            ProfilScanner scanner = erkenner == null ? new ProfilScanner(standard, stufe1)
                    : new ProfilScanner(standard, stufe1, erkenner);
            Function<String, List<Finding>> f = scanner::scan;
            return f;
        };
    }

    /** Die Inhaltspruefung des Produkts: der Name des Grundes ({@code GUELTIG}, wenn der Inhalt besteht). */
    public static BegriffePruefstand.InhaltsPruefer inhaltsPruefer() {
        return inhalt -> EigeneBegriffe.pruefen(inhalt).name();
    }

    /** Die Markierungspruefung des Produkts. */
    public static BegriffePruefstand.MarkierungsPruefer markierungsPruefer() {
        return (text, start, ende) -> {
            EigeneBegriffe.Markierung m = EigeneBegriffe.pruefeMarkierung(text, start, ende);
            BegriffePruefstand.Ablehnung a = m.ablehnung().map(x -> BegriffePruefstand.Ablehnung.valueOf(x.name()))
                    .orElse(null);
            return new BegriffePruefstand.Markierung(m.start(), m.ende(), a);
        };
    }

    /** Die Pruefung eines neuen Wortes gegen den Stand (alle gemerkten Woerter als Sonstiger Begriff). */
    public static BegriffePruefstand.NeuPruefer neuPruefer() {
        return (gemerkt, wort) -> {
            EigeneBegriffe stand = EigeneBegriffe.leer();
            for (String w : new ArrayList<>(gemerkt)) {
                stand = stand.mitBegriff(w, "BEGRIFF", "Sonstiger Begriff");
            }
            return stand.pruefeNeu(wort).map(Enum::name).orElse(null);
        };
    }
}
