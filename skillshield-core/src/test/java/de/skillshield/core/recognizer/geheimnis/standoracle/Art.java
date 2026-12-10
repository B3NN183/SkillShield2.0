package de.skillshield.core.recognizer.geheimnis.standoracle;

import de.skillshield.core.model.FindingType;
import de.skillshield.core.recognizer.geheimnis.GeheimnisTypen;

/**
 * Art der Kontextregel (Plan geheimnisse-erkennung, Kapitel 2.2): bestimmt Typ und Quelle der Funde. {@link #PASSWORT}
 * gibt es seit T-4, {@link #TOKEN} seit T-6 (Token-Erkenner).
 */
enum Art {

    /** Passwort nach Kontextwort (D-4), Quelle {@code passwort-kontext}. */
    PASSWORT(GeheimnisTypen.PASSWORT, PasswortRecognizer.QUELLE_KONTEXT, PasswortRecognizer.QUELLE_VERBINDUNG),

    /** Token nach Kontextwort oder Schema-Wort (D-5, D-11), Quelle {@code token-kontext}. */
    TOKEN(GeheimnisTypen.TOKEN, TokenRecognizer.QUELLE_KONTEXT, TokenRecognizer.QUELLE_KONTEXT);

    private final FindingType typ;
    private final String quelle;
    private final String quelleVerbindung;

    Art(FindingType typ, String quelle, String quelleVerbindung) {
        this.typ = typ;
        this.quelle = quelle;
        this.quelleVerbindung = quelleVerbindung;
    }

    /**
     * Quelle der Funde der {@link Verbindungsregel} (T-8): {@code passwort-verbindung} fuer das Passwort, fuer Tokens
     * wie bei der Kontextregel {@code token-kontext} (Plan Kapitel 11 Punkt 8).
     */
    String quelleVerbindung() {
        return quelleVerbindung;
    }

    /** Typ der Funde dieser Art. */
    FindingType typ() {
        return typ;
    }

    /** Quelle der Funde dieser Art. */
    String quelle() {
        return quelle;
    }
}
