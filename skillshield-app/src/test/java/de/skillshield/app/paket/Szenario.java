package de.skillshield.app.paket;

import java.util.List;

/**
 * Die Szenarien der zweiten JVM (einsatzreife T-5, Plan Kap. 9; nur Testcode). Jedes Szenario nennt seine Schritte
 * in der Reihenfolge, in der {@code Szenarien} sie abspielt. Ein Schritt steht in der Ergebnisdatei als
 * {@code ok <schritt>}; fehlt einer der genannten Schritte oder steht dort eine {@code fehler}-Zeile, scheitert die
 * Probe. Schrittnamen bestehen nur aus Kleinbuchstaben, Ziffern und Bindestrich und enthalten nie einen Wert.
 *
 * <p>{@link #START_OHNE_FENSTER} (T-1) und {@link #KONTROLLE} (Kontrollschritt, AK-19) haben kein Fenster und keine
 * Schritte; alle anderen brauchen einen Bildschirm.
 */
enum Szenario {

    /** Start ohne Bildschirm: das Programm endet mit Code 2 (T-1). */
    START_OHNE_FENSTER(false),

    /** Kontrollschritt: der Agent prueft nur das Heim, danach laeuft {@code TresorProbe} (AK-19). */
    KONTROLLE(false),

    /** Der Hauptweg am Referenz-Ticket, Start ueber {@code SkillShield.cmd} mit Laufzeitbild (AK-18, AK-22-30). */
    HAUPTWEG(true,
            "fenster-titel", "startdialog-knoepfe", "ohne-tresor-gewaehlt", "fokus-eingabefeld",
            "einfuegen-zeichengleich", "scan-fundliste", "statuszeile-profil-tresor", "scan-meldung-ohne-begriffe",
            "abwaehlen-anwaehlen", "alle-anwaehlen", "sicherheit-als-wort", "kopieren-nur-text",
            "rueckuebersetzung-zeichengleich", "unbekannter-platzhalter", "tresor-einrichten-11-abgelehnt",
            "tresor-einrichten-12", "tresordatei-im-probeheim", "begriff-merken", "fundliste-nach-merken",
            "neuer-scan-mit-programm", "markierung-nach-aenderung-abgelehnt", "handarbeit", "manuell-typ",
            "kein-pflichtwert-im-ki-text", "fachbegriffe-bleiben", "zweites-vorkommen", "tresordatei-ohne-klartext",
            "beenden-angefordert"),

    /** Neustart mit Tresordatei: falsches und richtiges Passwort, Begriff wirkt, Entfernen (AK-29, AK-30). */
    NEUSTART(true,
            "fenster-titel", "tresordatei-ohne-klartext", "entsperren-dialog", "falsches-passwort",
            "richtiges-passwort", "scan-mit-programm", "begriffe-dialog", "entfernen-vorgabe-abbrechen",
            "entfernen", "scan-ohne-programm", "beenden-angefordert"),

    /** Weiterer Start, "Ohne Tresor fortfahren" per Knopf (AK-29 (7)). */
    OHNE_TRESOR_KNOPF(true,
            "fenster-titel", "entsperren-dialog", "ohne-tresor-gewaehlt", "scan-meldung-ohne-begriffe",
            "tresordatei-unveraendert", "beenden-angefordert"),

    /** Weiterer Start, "Ohne Tresor fortfahren" per Esc (AK-29 (7)). */
    OHNE_TRESOR_ESC(true,
            "fenster-titel", "entsperren-dialog", "ohne-tresor-gewaehlt", "scan-meldung-ohne-begriffe",
            "tresordatei-unveraendert", "beenden-angefordert"),

    /** Das Beispielprofil aus dem Paket als aktives Profil (AK-13, AK-26 b, AK-27 b, AK-48, AK-50). */
    BEISPIELPROFIL(true,
            "fenster-titel", "ohne-tresor-gewaehlt", "profil-geladen", "einfuegen-zeichengleich",
            "scan-fundliste", "handarbeit", "kein-pflichtwert-im-ki-text", "fachbegriffe-bleiben",
            "rueckuebersetzung-zeichengleich", "beenden-angefordert");

    private final boolean mitFenster;
    private final List<String> schritte;

    Szenario(boolean mitFenster, String... schritte) {
        this.mitFenster = mitFenster;
        this.schritte = List.of(schritte);
    }

    /** Ob das Szenario ein Fenster bedient (und damit einen Bildschirm braucht). */
    boolean mitFenster() {
        return mitFenster;
    }

    /** Die Schritte in der Reihenfolge des Szenarios; leer ohne Fenster. */
    List<String> schritte() {
        return schritte;
    }
}
