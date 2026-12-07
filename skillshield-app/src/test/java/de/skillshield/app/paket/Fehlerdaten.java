package de.skillshield.app.paket;

import de.skillshield.core.profil.ProfilLeser;
import de.skillshield.core.profil.ProfilZustand;
import java.nio.charset.StandardCharsets;

/**
 * Erfundene Daten der Fehlerfaelle (einsatzreife T-6, AK-32 g; nur Testcode, steht in der {@code agent.jar}): ein
 * Profil mit einem Tippfehler. Der Test legt es als {@code skillshield-profil.txt} neben die Kopie des Programms, der
 * Agent berechnet daraus den Text, den die Fehlerliste des Programms zeigen muss. Das Profil enthaelt nur erfundene
 * Woerter; der Tippfehler ist ein Schluessel, den es nicht gibt.
 */
final class Fehlerdaten {

    /** Die Zeile mit dem Tippfehler (der Schluessel {@code wrot} statt {@code wort}); sie darf nie angezeigt werden. */
    static final String FEHLERZEILE = "wrot = Zweitwort";

    /** Das Profil: Kopf, ein gueltiger Abschnitt mit einem Wort, dahinter eine Zeile mit dem Tippfehler (Zeile 8). */
    static final String PROFIL = "profil-version = 1\n"
            + "profil-name = Fehlerprofil\n"
            + "\n"
            + "[PROGRAMM]\n"
            + "anzeige = Programm\n"
            + "stufe = sicher\n"
            + "wort = Beispielwort\n"
            + FEHLERZEILE + "\n";

    /** Zeilennummer der Fehlerzeile im Profil. */
    static final int FEHLERZEILE_NUMMER = 8;

    private Fehlerdaten() {
    }

    /** Die Bytes der Profildatei (UTF-8, Zeilenvorschub). */
    static byte[] profilBytes() {
        return PROFIL.getBytes(StandardCharsets.UTF_8);
    }

    /** Das Profil, wie das Programm es liest (die Pruefsumme spielt fuer die Fehlerliste keine Rolle). */
    static ProfilZustand profilZustand() {
        return ProfilLeser.lesen(profilBytes(), "ab".repeat(32));
    }
}
