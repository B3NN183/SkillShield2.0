package de.skillshield.core.recognizer;

import de.skillshield.core.model.Finding;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * Hilfen fuer den Vergleich "alt gegen neu" im Feature oracle-passwortluecke (Plan D-11, D-12; T-1). Ab Abnahme von
 * T-1 eingefroren; es sind nur Ergaenzungen erlaubt.
 *
 * <p>{@link #ALT} ist der Scanner vor dem Feature (Commit {@code dd41432}): ein echter {@link TextScanner} mit den
 * Erkennern von {@code TextScanner.standard()} in derselben Reihenfolge, an Stelle des {@code PasswortRecognizer} und
 * des {@code ServerRecognizer} die woertlichen Kopien aus den Paketen {@code recognizer.geheimnis.standoracle} und
 * {@code recognizer.server.standoracle} (Testbaum). Alle uebrigen Erkenner sind die des Produkts. Die Kopien sind in
 * T-1 gleich den Originalen ({@code OracleKopieTest}); ab T-2 aendern sich nur die Originale. Damit funktioniert auch
 * {@code new ProfilScanner(ALT, profil)}.
 *
 * <p>{@link #betroffen(String)} ist ein einfaches, von den Regeln unabhaengiges Pruefwort fuer die Zeilen, in denen
 * das Feature Zusatzfunde bringen darf (Anforderung AK-17): Die Zeile hat einen der sechs Anker als ganzes Wort und
 * dahinter mindestens drei Optionen oder, nach den Optionen, ein Anfuehrungszeichen unmittelbar vor einem
 * Buchstaben. Meldungen und Rueckgaben enthalten keinen Textinhalt.
 */
public final class OracleStand {

    /** Die sechs Anker der Oracle-Regeln (klein geschrieben). */
    public static final List<String> ANKER = List.of("sqlplus", "sqlldr", "expdp", "impdp", "connect", "conn");

    /** Der Scanner vor dem Feature (Klassenbeschreibung). */
    public static final TextScanner ALT = baueAlt();

    private OracleStand() {
    }

    private static TextScanner baueAlt() {
        List<Recognizer> liste = new ArrayList<>();
        for (Recognizer r : TextScanner.standard().recognizers()) {
            if (r instanceof de.skillshield.core.recognizer.geheimnis.PasswortRecognizer) {
                liste.add(new de.skillshield.core.recognizer.geheimnis.standoracle.PasswortRecognizer());
            } else if (r instanceof de.skillshield.core.recognizer.server.ServerRecognizer) {
                liste.add(new de.skillshield.core.recognizer.server.standoracle.ServerRecognizer());
            } else {
                liste.add(r);
            }
        }
        return new TextScanner(liste);
    }

    /**
     * "Alt mit Profil": {@code new ProfilScanner(ALT, profil)}, also der Scan vor dem Feature mit den Kandidaten des
     * Profil-Erkenners in den Luecken und der NAME-Stufe dahinter.
     *
     * @param profil der Profil-Erkenner, nicht {@code null}
     */
    public static Function<String, List<Finding>> altMitProfil(Recognizer profil) {
        Objects.requireNonNull(profil, "profil");
        return new ProfilScanner(ALT, profil)::scan;
    }

    /**
     * {@code true}, wenn die Zeile einen Anker als ganzes Wort hat und dahinter mindestens drei Optionen oder nach den
     * Optionen ein {@code "} oder {@code '} unmittelbar vor einem ASCII-Buchstaben (Klassenbeschreibung). Leerraum
     * sind Leerzeichen und Tabulator; eine Option ist ein {@code -} mit den Zeichen bis zum naechsten Leerraum.
     *
     * @param zeile der Text, nicht {@code null}
     */
    public static boolean betroffen(String zeile) {
        Objects.requireNonNull(zeile, "zeile");
        int n = zeile.length();
        for (int i = 0; i < n; i++) {
            if (i > 0 && wortzeichen(zeile.charAt(i - 1))) {
                continue;
            }
            for (String anker : ANKER) {
                int ende = i + anker.length();
                if (!zeile.regionMatches(true, i, anker, 0, anker.length()) || ende >= n
                        || !leer(zeile.charAt(ende))) {
                    continue;
                }
                if (betroffenHinter(zeile, ende)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean betroffenHinter(String zeile, int ende) {
        int n = zeile.length();
        int p = ende;
        int optionen = 0;
        while (true) {
            while (p < n && leer(zeile.charAt(p))) {
                p++;
            }
            if (p < n && zeile.charAt(p) == '-') {
                optionen++;
                while (p < n && !leer(zeile.charAt(p))) {
                    p++;
                }
                continue;
            }
            break;
        }
        if (optionen >= 3) {
            return true;
        }
        return p + 1 < n && (zeile.charAt(p) == '"' || zeile.charAt(p) == '\'') && asciiBuchstabe(zeile.charAt(p + 1));
    }

    private static boolean leer(char c) {
        return c == ' ' || c == '\t';
    }

    private static boolean wortzeichen(char c) {
        return asciiBuchstabe(c) || (c >= '0' && c <= '9') || c == '_';
    }

    private static boolean asciiBuchstabe(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
    }
}
