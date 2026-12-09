package de.skillshield.core.recognizer;

import de.skillshield.core.model.Finding;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * Hilfen fuer den Vergleich "alt gegen neu" im Feature telefonnummern-erkennung (Plan Kapitel 6.3, 6.4, 7.2; T-1).
 * Ab Abnahme von T-1 eingefroren; es sind nur Ergaenzungen erlaubt.
 *
 * <p>{@link #QUELLEN} sind die drei Quellen der Funde dieses Features (Anforderung D-9). Die Liste steht hier als
 * Literal und wird in T-5 mit den Produktkonstanten abgeglichen. {@link #ohneTelefonFunde(Function)} entfernt genau
 * die Funde mit einer dieser Quellen (nicht nach Typ, sonst fielen Profil-Funde vom Typ {@code TELEFON} mit heraus).
 * {@link #altMitProfil(Recognizer)} ist "alt mit Profil" nach Plan 7.2: {@code ALT.luecken(text, profil.detect(text),
 * ALT.scan(text))}, also der Scan vor dem Feature, in dessen Luecken die Profil-Kandidaten gelegt werden.
 * Dieselbe Funktion dient fuer "ein gemerktes Wort ohne Profil" (Erkenner der eigenen Begriffe als Argument).
 *
 * <p>Die Klasse liegt im Paket des Produkts, weil {@code luecken} dort paketintern ist. Meldungen und Rueckgaben
 * enthalten keinen Textinhalt.
 */
public final class TelefonStand {

    /** Die drei Quellen der Funde dieses Features (D-9). */
    public static final List<String> QUELLEN = List.of("telefon-kontext", "telefon-durchwahl",
            "telefon-landesvorwahl");

    private TelefonStand() {
    }

    /** {@code true}, wenn der Fund eine der drei Quellen dieses Features hat. */
    public static boolean istTelefonFund(Finding fund) {
        Objects.requireNonNull(fund, "fund");
        return QUELLEN.contains(fund.source());
    }

    /** Die Liste ohne die Funde dieses Features (Reihenfolge der uebrigen Funde unveraendert). */
    public static List<Finding> ohneTelefonFunde(List<Finding> funde) {
        Objects.requireNonNull(funde, "funde");
        List<Finding> rest = new ArrayList<>(funde.size());
        for (Finding f : funde) {
            if (!istTelefonFund(f)) {
                rest.add(f);
            }
        }
        return rest;
    }

    /** Umhuellt eine Scanfunktion so, dass ihre Fundlisten ohne die Funde dieses Features zurueckkommen. */
    public static Function<String, List<Finding>> ohneTelefonFunde(Function<String, List<Finding>> scan) {
        Objects.requireNonNull(scan, "scan");
        return text -> ohneTelefonFunde(scan.apply(text));
    }

    /**
     * Ergaenzung durch telefonnummern-erkennung T-3 (Regel 1 aus Plan 6.4 fuer Tests, die ein
     * {@code TextScanner}-Objekt statt einer Scanfunktion halten): der Standard-Scanner ohne den
     * {@code TelefonRecognizer}, also die Erkenner von {@code standard()} in unveraenderter Reihenfolge ohne den
     * Erkenner dieses Features. Er liefert dieselben Listen wie {@code ohneTelefonFunde(standard())}: Der Erkenner
     * liefert allein Funde mit den Quellen aus {@link #QUELLEN}, und die Lueckenstufe veraendert
     * keinen anderen Fund (Eigenschaft (a) in {@code TextScanner}; {@code TelefonDifferenzTest} belegt die
     * Gleichheit auf allen Mengen).
     *
     * @return ein neuer Scanner ohne den Telefon-Erkenner
     */
    public static TextScanner standardOhneTelefon() {
        List<Recognizer> liste = new ArrayList<>();
        for (Recognizer r : TextScanner.standard().recognizers()) {
            if (!(r instanceof de.skillshield.core.recognizer.telefon.TelefonRecognizer)) {
                liste.add(r);
            }
        }
        return new TextScanner(liste);
    }

    /**
     * "Alt mit Profil" (Plan 7.2): der Scan vor dem Feature, die Kandidaten des Profil-Erkenners in den Luecken.
     *
     * @param profil der Profil-Erkenner, nicht {@code null}
     */
    public static Function<String, List<Finding>> altMitProfil(Recognizer profil) {
        Objects.requireNonNull(profil, "profil");
        return text -> TextScannerStandTelefon.luecken(text, profil.detect(text),
                TextScannerStandTelefon.ALT.scan(text));
    }
}
