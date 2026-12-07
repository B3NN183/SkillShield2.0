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
            "rueckuebersetzung-zeichengleich", "beenden-angefordert"),

    /** Fehler- und Randfaelle der Eingabe und der Rueckfragen, ohne Tresor (einsatzreife T-6, AK-32 a bis f). */
    FEHLER_EINGABEN(true,
            "fenster-titel", "startdialog-knoepfe", "ohne-tresor-gewaehlt", "leere-eingabe", "text-ohne-fund",
            "nur-leerraum", "zu-lang", "scan-nach-zu-lang", "beenden-abbrechen", "zuruecksetzen-abbrechen",
            "zuruecksetzen-esc", "beenden-angefordert"),

    /** Profil mit einem Tippfehler im Probeordner (einsatzreife T-6, AK-32 g, AK-36 Alt+P). */
    PROFIL_FEHLER(true,
            "fenster-titel", "startdialog-knoepfe", "ohne-tresor-gewaehlt", "profil-fehlerhaft", "scan-gesperrt",
            "kuerzel-profilfehler", "fehlerliste-ohne-inhalt", "ohne-profil-fortfahren", "scan-mit-hinweis",
            "beenden-angefordert"),

    /** Tresordatei auf die Haelfte gekuerzt, vor dem Start vom Test (einsatzreife T-6, AK-32 h). */
    TRESOR_BESCHAEDIGT(true,
            "fenster-titel", "tresor-nicht-lesbar", "ohne-tresor-fortgefahren", "tresordatei-unveraendert",
            "scan-ohne-tresor", "beenden-angefordert"),

    /** Tresordatei im laufenden Programm geloescht, dann "Begriff merken" (einsatzreife T-6, AK-32 i). */
    TRESOR_FEHLT(true,
            "fenster-titel", "tresor-eingerichtet", "scan-ticket", "begriff-markiert", "tresordatei-geloescht",
            "begriff-merken-ohne-datei", "stelle-geschuetzt", "keine-datei-entstanden", "beenden-angefordert"),

    /** Ersatzpruefungen bei 100 Prozent: Fokusrahmen, Statusleiste, Hinweis, Rueckfrage, Alt-Kuerzel (T-6). */
    ERSATZ(true,
            "fenster-titel", "tresor-eingerichtet", "scan-ticket", "kopieren-nur-text",
            "rueckuebersetzung-zeichengleich", "unbekannter-platzhalter", "fokusrahmen", "statuszeile-breite",
            "hinweis-bereich-3", "begriff-merken", "fundliste-nach-merken", "rueckfrage-lage-standard",
            "rueckfrage-lage-mindestgroesse", "alt-kuerzel-struktur", "alt-kuerzel-ausloesen",
            "beenden-angefordert"),

    /** Statusleiste und Hinweis bei Bildschirmskalierung 125 und 150 Prozent (einsatzreife T-6, AK-34, AK-44). */
    ERSATZ_SKALIERT(true,
            "fenster-titel", "startdialog-knoepfe", "ohne-tresor-gewaehlt", "statuszeile-breite",
            "hinweis-bereich-3", "scan-ticket", "hinweis-nach-scan", "beenden-angefordert");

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
