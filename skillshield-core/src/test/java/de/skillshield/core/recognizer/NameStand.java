package de.skillshield.core.recognizer;

import de.skillshield.core.model.Finding;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * Hilfen fuer den Vergleich "alt gegen neu" im Feature personennamen-erkennung (Plan Kapitel 6.3, 6.4, 7.2; T-1).
 * Ab Abnahme von T-1 eingefroren; es sind nur Ergaenzungen erlaubt (ab T-3 kommt {@code standardOhneName()} dazu).
 *
 * <p>{@link #QUELLEN} sind die fuenf Quellen der Funde dieses Features (Anforderung D-3). Die Liste steht hier als
 * Literal und wird in T-6 mit den Produktkonstanten abgeglichen. {@link #ohneNamenFunde(Function)} entfernt genau
 * die Funde mit einer dieser Quellen (nicht nach Typ, sonst fielen Profil-Funde vom Typ {@code NAME} mit heraus).
 * {@link #altMitProfil(Recognizer)} ist "alt mit Profil" nach Plan 7.2: {@code ALT.luecken(text, profil.detect(text),
 * ALT.scan(text))}, also der Scan vor dem Feature, in dessen Luecken die Profil-Kandidaten gelegt werden.
 * {@link #altMitProfilUndBegriffen(Recognizer, Recognizer)} legt danach die Kandidaten der eigenen Begriffe in die
 * Luecken des Ergebnisses (Kopie der Lueckenregel zweimal hinter {@code ALT.scan}, wie {@code ProfilScanner}); der
 * Profil-Erkenner darf {@code null} sein (nur gemerkte Begriffe, kein Profil).
 *
 * <p>Die Klasse liegt im Paket des Produkts, weil {@code luecken} dort paketintern ist. Meldungen und Rueckgaben
 * enthalten keinen Textinhalt.
 */
public final class NameStand {

    /** Die fuenf Quellen der Funde dieses Features (D-3). */
    public static final List<String> QUELLEN = List.of("name-anrede", "name-rolle", "name-von", "name-signatur",
            "name-gruss");

    private NameStand() {
    }

    /** {@code true}, wenn der Fund eine der fuenf Quellen dieses Features hat. */
    public static boolean istNameFund(Finding fund) {
        Objects.requireNonNull(fund, "fund");
        return QUELLEN.contains(fund.source());
    }

    /** Die Liste ohne die Funde dieses Features (Reihenfolge der uebrigen Funde unveraendert). */
    public static List<Finding> ohneNamenFunde(List<Finding> funde) {
        Objects.requireNonNull(funde, "funde");
        List<Finding> rest = new ArrayList<>(funde.size());
        for (Finding f : funde) {
            if (!istNameFund(f)) {
                rest.add(f);
            }
        }
        return rest;
    }

    /**
     * {@code TextScanner.standard()} ohne den {@code NameRecognizer} (Plan 6.4, ab T-3): ein Scanner mit den ersten
     * Erkennern von {@code standard()}, ohne den letzten (den Namen-Erkenner). Er hat dieselben Erkenner in derselben
     * Reihenfolge wie {@code TextScannerStandName.ALT}, ist aber aus den Erkennern von {@code standard()} gebaut,
     * damit eine spaetere Aenderung der Standardliste (ein weiterer Erkenner) hier auffaellt: Der Test
     * {@code NameStandTest} haelt fest, dass die Liste die der ALT-Kopie ist. Als Basis eines {@code ProfilScanner}
     * ergibt er den Stand vor dem Feature.
     */
    public static TextScanner standardOhneName() {
        return ohneNamenErkenner(TextScanner.standard());
    }

    /**
     * Der Scanner mit den Erkennern des uebergebenen Scanners ohne den {@code NameRecognizer} (Plan 6.4, Regel 1, fuer
     * Tests, die einen eigenen Stand vor diesem Feature bauen, zum Beispiel {@code TelefonStand.standardOhneTelefon()}
     * ohne die NAME-Stufe). Die Reihenfolge der uebrigen Erkenner bleibt.
     *
     * @param scanner der Scanner, nicht {@code null}
     * @return ein neuer Scanner ohne den Namen-Erkenner
     */
    public static TextScanner ohneNamenErkenner(TextScanner scanner) {
        Objects.requireNonNull(scanner, "scanner");
        List<Recognizer> ohne = new ArrayList<>();
        for (Recognizer r : scanner.recognizers()) {
            if (!(r instanceof de.skillshield.core.recognizer.name.NameRecognizer)) {
                ohne.add(r);
            }
        }
        return new TextScanner(ohne);
    }

    /** Umhuellt eine Scanfunktion so, dass ihre Fundlisten ohne die Funde dieses Features zurueckkommen. */
    public static Function<String, List<Finding>> ohneNamenFunde(Function<String, List<Finding>> scan) {
        Objects.requireNonNull(scan, "scan");
        return text -> ohneNamenFunde(scan.apply(text));
    }

    /**
     * "Alt mit Profil" (Plan 7.2): der Scan vor dem Feature, die Kandidaten des Profil-Erkenners in den Luecken.
     * Dieselbe Funktion dient fuer "ein gemerktes Wort ohne Profil" (Erkenner der eigenen Begriffe als Argument).
     *
     * @param profil der Profil-Erkenner, nicht {@code null}
     */
    public static Function<String, List<Finding>> altMitProfil(Recognizer profil) {
        Objects.requireNonNull(profil, "profil");
        return text -> TextScannerStandName.luecken(text, profil.detect(text),
                TextScannerStandName.ALT.scan(text));
    }

    /**
     * "Alt mit Profil und Begriffen" (Plan 7.2): der Scan vor dem Feature, die Kandidaten des Profil-Erkenners in
     * den Luecken, danach die Kandidaten der eigenen Begriffe in den Luecken des Ergebnisses (wie
     * {@code ProfilScanner}).
     *
     * @param profil   der Profil-Erkenner oder {@code null} (kein Profil)
     * @param begriffe der Erkenner der eigenen Begriffe, nicht {@code null}
     */
    public static Function<String, List<Finding>> altMitProfilUndBegriffen(Recognizer profil, Recognizer begriffe) {
        Objects.requireNonNull(begriffe, "begriffe");
        return text -> {
            List<Finding> ergebnis = TextScannerStandName.ALT.scan(text);
            if (profil != null) {
                ergebnis = TextScannerStandName.luecken(text, profil.detect(text), ergebnis);
            }
            return TextScannerStandName.luecken(text, begriffe.detect(text), ergebnis);
        };
    }
}
