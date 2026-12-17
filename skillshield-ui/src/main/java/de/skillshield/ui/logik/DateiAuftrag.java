package de.skillshield.ui.logik;

import de.skillshield.core.model.Finding;
import de.skillshield.core.pseudonymize.PlaceholderMapping;
import de.skillshield.core.pseudonymize.PlaceholderSyntax;
import de.skillshield.io.Ausgabe;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateiformat;
import de.skillshield.io.Dateiquelle;
import de.skillshield.io.Dateien;
import de.skillshield.io.GeladeneDatei;
import de.skillshield.io.Rueckgabe;
import de.skillshield.io.Texterkennung;
import de.skillshield.io.Ziel;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/**
 * Momentaufnahme einer Dateiarbeit für den Hintergrund (datei-import-stufe1 D-3, AK-10), wie {@link ScanAuftrag}:
 * Laden, Speichern, Zurückübersetzen oder Schreiben einer zurückübersetzten Datei. Die Sitzung baut jeden Auftrag
 * selbst und nur aus ihrem eigenen, gültigen Zustand; die Oberfläche kann keinen Auftrag mit anderem Text erzeugen
 * (die Fabriken sind nicht öffentlich).
 *
 * <p>Der Auftrag für {@link Art#SPEICHERN} trägt genau den Text aus Bereich 3 des gültigen Scans
 * ({@code bereich3}) und genau die dazu angewählten Funde; nie den Text aus Bereich 1 und nie einen veralteten Text.
 * Er läuft im Hintergrund ({@link #ausfuehren()}); alle Ausnahmen sind {@link DateiAbgelehnt} mit festem Wert.
 * {@link #toString()} nennt nur Art und Zahlen. Grenzen: G-6 (Zuordnung nur im Arbeitsspeicher), G-12 (Zwischendatei
 * beim Ersetzen), G-15 (Laden ohne Abbruch), G-16 (CSV-Aufbau).
 */
public final class DateiAuftrag {

    /** Die vier Arbeiten. */
    public enum Art { LADEN, SPEICHERN, UEBERSETZEN, SCHREIBEN }

    private final Art art;
    private final Dateiquelle quelle;
    private final GeladeneDatei datei;
    private final String bereich3;
    private final List<Finding> angewaehlt;
    private final Set<String> abgewaehlteWerte;
    private final PlaceholderMapping zuordnung;
    private final Function<String, List<Finding>> scanner;
    private final Ziel ziel;
    private final boolean ersetzen;
    private final byte[] bytes;
    private final int stellen;
    /** Nur beim Laden gesetzt (T-11): die Erkennung für Bilddateien; sonst {@code null}. */
    private final Texterkennung texterkennung;

    private DateiAuftrag(Art art, Dateiquelle quelle, GeladeneDatei datei, String bereich3, List<Finding> angewaehlt,
            Set<String> abgewaehlteWerte, PlaceholderMapping zuordnung, Function<String, List<Finding>> scanner,
            Ziel ziel, boolean ersetzen, byte[] bytes, int stellen, Texterkennung texterkennung) {
        this.texterkennung = texterkennung;
        this.art = art;
        this.quelle = quelle;
        this.datei = datei;
        this.bereich3 = bereich3;
        this.angewaehlt = angewaehlt;
        this.abgewaehlteWerte = abgewaehlteWerte;
        this.zuordnung = zuordnung;
        this.scanner = scanner;
        this.ziel = ziel;
        this.ersetzen = ersetzen;
        this.bytes = bytes;
        this.stellen = stellen;
    }

    /** Laden einer Datei; Bilder liest die übergebene Texterkennung. */
    static DateiAuftrag laden(Dateiquelle quelle, Texterkennung texterkennung) {
        return new DateiAuftrag(Art.LADEN, Objects.requireNonNull(quelle, "quelle"), null, null, List.of(), Set.of(),
                null, null, null, false, null, 0, Objects.requireNonNull(texterkennung, "texterkennung"));
    }

    /**
     * Speichern der pseudonymisierten Datei: {@code bereich3} ist der Text für die KI des gültigen Scans,
     * {@code angewaehlt} sind genau die dazu angewählten Funde.
     */
    static DateiAuftrag speichern(GeladeneDatei datei, String bereich3, List<Finding> angewaehlt,
            Set<String> abgewaehlteWerte, PlaceholderMapping zuordnung, Function<String, List<Finding>> scanner,
            Ziel ziel, boolean ersetzen) {
        return new DateiAuftrag(Art.SPEICHERN, null, Objects.requireNonNull(datei, "datei"),
                Objects.requireNonNull(bereich3, "bereich3"), List.copyOf(angewaehlt), Set.copyOf(abgewaehlteWerte),
                Objects.requireNonNull(zuordnung, "zuordnung"), Objects.requireNonNull(scanner, "scanner"),
                Objects.requireNonNull(ziel, "ziel"), ersetzen, null, 0, null);
    }

    /** Laden einer Quelle und Zurückübersetzen mit der eingefrorenen Zuordnung. */
    static DateiAuftrag uebersetzen(Dateiquelle quelle, PlaceholderMapping zuordnung) {
        return new DateiAuftrag(Art.UEBERSETZEN, Objects.requireNonNull(quelle, "quelle"), null, null, List.of(),
                Set.of(), Objects.requireNonNull(zuordnung, "zuordnung"), null, null, false, null, 0, null);
    }

    /** Schreiben der fertigen Bytes einer zurückübersetzten Datei. */
    static DateiAuftrag schreiben(Ziel ziel, boolean ersetzen, byte[] bytes, int stellen) {
        return new DateiAuftrag(Art.SCHREIBEN, null, null, null, List.of(), Set.of(), null, null,
                Objects.requireNonNull(ziel, "ziel"), ersetzen, Objects.requireNonNull(bytes, "bytes"), stellen, null);
    }

    /** Die Art der Arbeit. */
    public Art art() {
        return art;
    }

    /**
     * Führt die Arbeit aus; darf auf einem Hintergrund-Thread laufen. Eine Ablehnung ist ein Aufzählungswert, nie
     * Text aus Datei, Pfad oder Parser.
     *
     * @throws DateiAbgelehnt M-1 bis M-18 je nach Art
     */
    public DateiErgebnis ausfuehren() throws DateiAbgelehnt {
        switch (art) {
            case LADEN:
                return new DateiErgebnis(Dateien.laden(quelle, texterkennung), null, 0, 0);
            case SPEICHERN:
                Ausgabe ausgabe = Dateien.pseudonymisiert(datei, bereich3, angewaehlt, zuordnung, scanner,
                        abgewaehlteWerte);
                Dateien.schreiben(ziel, ausgabe.bytes(), ersetzen);
                return new DateiErgebnis(null, null, ausgabe.ersetzt(), 0, ausgabe.stehenGeblieben());
            case UEBERSETZEN:
                GeladeneDatei quellDatei = Dateien.laden(quelle);
                Rueckgabe rueckgabe = Dateien.zurueckuebersetzt(quellDatei, zuordnung);
                int csv = quellDatei.format() == Dateiformat.CSV
                        ? csvStellen(quellDatei.text(), zuordnung) : 0;
                return new DateiErgebnis(null, rueckgabe, 0, csv);
            case SCHREIBEN:
                try {
                    Dateien.schreiben(ziel, bytes, ersetzen);
                } finally {
                    Arrays.fill(bytes, (byte) 0);
                }
                return new DateiErgebnis(null, null, stellen, 0);
            default:
                throw new IllegalStateException("art");
        }
    }

    /**
     * Zahl der Platzhalter im Text, deren Originalwert ein Trennzeichen, Anführungszeichen oder einen Zeilenumbruch
     * enthält (AK-18, AK-63); gezählt je Vorkommen im Text.
     */
    static int csvStellen(String text, PlaceholderMapping zuordnung) {
        int zahl = 0;
        for (PlaceholderSyntax.Token t : PlaceholderSyntax.tokenize(text, 0, text.length(), zuordnung.typeNames())) {
            if (t.kind() == PlaceholderSyntax.Token.Kind.PLATZHALTER
                    && zuordnung.resolve(t.canonical()).filter(Dateibedienung::hatCsvZeichen).isPresent()) {
                zahl++;
            }
        }
        return zahl;
    }

    /** Überschreibt die gehaltenen Bytes einer zurückübersetzten Datei (Klartext), wenn der Auftrag nicht läuft. */
    void verwerfen() {
        if (bytes != null) {
            Arrays.fill(bytes, (byte) 0);
        }
    }

    /** Der Text aus Bereich 3, den dieser Speicher-Auftrag trägt; sonst {@code null}. */
    String bereich3() {
        return bereich3;
    }

    /** Die Funde, die dieser Speicher-Auftrag trägt (genau die angewählten). */
    List<Finding> angewaehlt() {
        return angewaehlt;
    }

    /** Die Zuordnung, mit der der Auftrag arbeitet; sonst {@code null}. */
    PlaceholderMapping zuordnung() {
        return zuordnung;
    }

    /** Die Quelle eines Lade- oder Übersetzungsauftrags; sonst {@code null}. */
    Dateiquelle quelle() {
        return quelle;
    }

    /**
     * Das Format der Quelle für den Text einer Ablehnung (datei-import-pdf D-21): bei Laden und Zurückübersetzen das
     * der Quelldatei, beim Speichern das der geladenen Datei, beim Schreiben einer zurückübersetzten Datei keines
     * ({@code null}).
     */
    Dateiformat quellformat() {
        if (quelle != null) {
            return quelle.format();
        }
        return datei != null ? datei.format() : null;
    }

    /** Nur Art und Zahlen, nie Text, Namen oder Pfade. */
    @Override
    public String toString() {
        return "DateiAuftrag[art=" + art + ", angewaehlt=" + angewaehlt.size() + "]";
    }
}
