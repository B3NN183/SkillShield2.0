package de.skillshield.core.recognizer;

import de.skillshield.core.model.Finding;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * Hilfen fuer den Vergleich "alt gegen neu" im Feature server-hosts-erkennung (Plan Kapitel 6.3, 6.4, 6.6, 7.2;
 * T-1). Ab Abnahme von T-1 eingefroren; es sind nur Ergaenzungen erlaubt.
 *
 * <p>{@link #QUELLEN} sind die sechs Quellen der Funde dieses Features (Anforderung D-10). Die Liste steht hier als
 * Literal und wird in T-7 mit den Produktkonstanten abgeglichen. {@link #ohneServerFunde(Function)} entfernt genau
 * die Funde mit einer dieser Quellen (nicht nach Typ, sonst fielen Profil-Funde vom Typ {@code HOST} mit heraus).
 * {@link #altMitProfil(Recognizer)} ist "alt mit Profil" nach Plan 7.2: {@code ALT.luecken(text, profil.detect(text),
 * ALT.scan(text))}, also der Scan vor dem Feature, in dessen Luecken die Profil-Kandidaten gelegt werden.
 *
 * <p>Die Klasse liegt im Paket des Produkts, weil {@code luecken} dort paketintern ist. Meldungen und Rueckgaben
 * enthalten keinen Textinhalt.
 */
public final class ServerStand {

    /** Die sechs Quellen der Funde dieses Features (D-10). */
    public static final List<String> QUELLEN = List.of("fqdn", "jdbc-host", "jdbc-dienst", "odbc-host",
            "odbc-dienst", "ipv6");

    private ServerStand() {
    }

    /** {@code true}, wenn der Fund eine der sechs Quellen dieses Features hat. */
    public static boolean istServerFund(Finding fund) {
        Objects.requireNonNull(fund, "fund");
        return QUELLEN.contains(fund.source());
    }

    /** Die Liste ohne die Funde dieses Features (Reihenfolge der uebrigen Funde unveraendert). */
    public static List<Finding> ohneServerFunde(List<Finding> funde) {
        Objects.requireNonNull(funde, "funde");
        List<Finding> rest = new ArrayList<>(funde.size());
        for (Finding f : funde) {
            if (!istServerFund(f)) {
                rest.add(f);
            }
        }
        return rest;
    }

    /** Umhuellt eine Scanfunktion so, dass ihre Fundlisten ohne die Funde dieses Features zurueckkommen. */
    public static Function<String, List<Finding>> ohneServerFunde(Function<String, List<Finding>> scan) {
        Objects.requireNonNull(scan, "scan");
        return text -> ohneServerFunde(scan.apply(text));
    }

    /**
     * "Alt mit Profil" (Plan 7.2): der Scan vor dem Feature, die Kandidaten des Profil-Erkenners in den Luecken.
     *
     * @param profil der Profil-Erkenner, nicht {@code null}
     */
    public static Function<String, List<Finding>> altMitProfil(Recognizer profil) {
        Objects.requireNonNull(profil, "profil");
        return text -> TextScannerStandServer.luecken(text, profil.detect(text),
                TextScannerStandServer.ALT.scan(text));
    }
}
