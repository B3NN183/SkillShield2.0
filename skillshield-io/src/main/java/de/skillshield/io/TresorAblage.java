package de.skillshield.io;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;

/**
 * Der Ort der Tresordatei und der Weg zu den zwei einzigen Stellen, die sie lesen und schreiben (tresor-grundlage
 * T-5, Plan 1.6 und 1.7; AK-2, AK-10, AK-25). Die Ablage selbst oeffnet nichts; sie haelt nur den Ordner und reicht
 * {@link #lesen()} an {@code TresorLesestelle} und {@link #ersetzen(byte[])} an {@code TresorSchreibstelle} weiter.
 * Im Programm werden die beiden Methoden als {@code Tresor.Leser} und {@code Tresor.Schreiber} eingesetzt
 * (Verdrahtung in app, T-7); io haengt nicht von vault ab.
 *
 * <h2>Ort (Plan 1.6, Nachtrag zu T-1, Punkt 6)</h2>
 * {@link #amBenutzerort()} liest genau einmal die Systemeigenschaft {@code user.home} und sonst nichts: keine
 * Umgebungsvariable, kein Arbeitsverzeichnis, keine eigene Einstellung, kein Argument. Ist der Wert leer oder kein
 * absoluter Pfad, hat die Ablage keinen Ort: Lesen und Schreiben scheitern dann mit einer Ausnahme. Unter Windows
 * (Trenner {@code \} im Dateisystem des Heimpfads) liegt die Datei in
 * {@code <user.home>\AppData\Local\SkillShield\skillshield-tresor.bin} (lokal, nicht im Roaming-Ordner), sonst in
 * {@code <user.home>/.local/share/skillshield/skillshield-tresor.bin}. Der Elternordner {@code AppData\Local}
 * beziehungsweise {@code .local/share} wird nie angelegt. Ein Benutzerordner auf einem Netzlaufwerk (UNC) bleibt
 * erlaubt.
 *
 * <p><b>Bekannte Grenzen.</b> G-12: Die Datei gehoert zu einem Benutzer auf einem Rechner; ein anderer Benutzer oder
 * ein anderer Rechner hat einen eigenen Tresor. G-13: {@code user.home} laesst sich ueber die Startbefehlszeile
 * ({@code -Duser.home}) und die Optionsvariablen der JVM umlenken; wer das kann, handelt bereits als dieser Benutzer
 * (Plan 1.6). Beides ist in {@code TresorAblageOrtTest} belegt. G-9: Es gibt keine Sperre zwischen Programmen;
 * entsteht eine Tresordatei genau zwischen dem letzten Lesen und dem Ersetzen, wird ein ganzer vorhandener Tresor
 * ersetzt (Verfuegbarkeit, nie Vertraulichkeit; Einzelheiten bei der Schreibstelle). Liegt das Benutzerprofil auf
 * einem Netzlaufwerk, koennen Administratoren und Sicherungen die verschluesselte Datei lesen (G-6), und eine
 * Meldung "nicht gespeichert" kann zutreffen, obwohl der Server die Umbenennung schon ausfuehrte.
 *
 * <p>{@link #toString()} nennt nie den Pfad.
 */
public final class TresorAblage {

    /** Name der Tresordatei, fest. */
    public static final String DATEINAME = "skillshield-tresor.bin";

    private static final String WINDOWS_TRENNER = "\\";

    /** Der Tresorordner; {@code null}: die Ablage hat keinen Ort. */
    private final Path ordner;
    private final TresorSchreibstelle schreibstelle;

    private TresorAblage(Path ordner) {
        this.ordner = ordner;
        this.schreibstelle = TresorSchreibstelle.imProgramm();
    }

    /**
     * Die Ablage am Ort des Benutzers (Plan 1.6). Liest genau einmal die Systemeigenschaft {@code user.home}; fuehrt
     * keine Ein- oder Ausgabe aus.
     *
     * @return die Ablage; ohne Ort, wenn der Wert leer oder kein absoluter Pfad ist
     */
    public static TresorAblage amBenutzerort() {
        return new TresorAblage(ordnerUnter(System.getProperty("user.home")).orElse(null));
    }

    /**
     * Nur fuer Tests: die Ablage in einem vorgegebenen Ordner; der Elternordner dieses Ordners muss beim Schreiben
     * bestehen. Kein Produktivcode ruft das (Waechter in {@code LeseStellenTest}).
     */
    public static TresorAblage imOrdner(Path ordner) {
        if (ordner == null) {
            throw new NullPointerException("ordner");
        }
        return new TresorAblage(ordner);
    }

    /**
     * Reine Pfadrechnung, ohne Ein- oder Ausgabe: der Tresorordner zu einem Heimpfad. Leer bei {@code null}, leerem
     * Text, ungueltigem oder nicht absolutem Pfad.
     */
    static Optional<Path> ordnerUnter(String heim) {
        if (heim == null || heim.isBlank()) {
            return Optional.empty();
        }
        try {
            Path heimPfad = Path.of(heim);
            if (!heimPfad.isAbsolute()) {
                return Optional.empty();
            }
            return Optional.of(ordnerUnter(heimPfad, WINDOWS_TRENNER.equals(heimPfad.getFileSystem().getSeparator())));
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    /** Die Pfadrechnung selbst; {@code windows} entscheidet allein ueber den Aufbau (so ohne Windows pruefbar). */
    static Path ordnerUnter(Path heim, boolean windows) {
        if (windows) {
            return heim.resolve("AppData").resolve("Local").resolve("SkillShield");
        }
        return heim.resolve(".local").resolve("share").resolve("skillshield");
    }

    /**
     * Liest die Tresordatei ueber die Lesestelle.
     *
     * @return die Bytes; leer, wenn es keinen Tresorordner oder keine Datei gibt
     * @throws IOException mit festem Text, wenn die Ablage keinen Ort hat oder die Datei nicht lesbar ist
     */
    public Optional<byte[]> lesen() throws IOException {
        if (ordner == null) {
            throw new IOException(TresorLesestelle.MELDUNG);
        }
        return TresorLesestelle.lesen(ordner);
    }

    /**
     * Ersetzt die Tresordatei ueber die Schreibstelle vollstaendig oder gar nicht.
     *
     * @param inhalt die vollstaendige neue Datei
     * @throws IOException mit festem Text, wenn die Ablage keinen Ort hat oder nicht gespeichert werden konnte; die
     *         alte Datei bleibt dann unveraendert
     */
    public void ersetzen(byte[] inhalt) throws IOException {
        if (ordner == null) {
            throw new IOException(TresorSchreibstelle.MELDUNG);
        }
        schreibstelle.ersetzen(ordner, inhalt);
    }

    @Override
    public String toString() {
        return "TresorAblage";
    }
}
