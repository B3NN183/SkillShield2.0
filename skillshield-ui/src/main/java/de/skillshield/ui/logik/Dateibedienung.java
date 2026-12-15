package de.skillshield.ui.logik;

import de.skillshield.core.model.Finding;
import de.skillshield.io.Dateiformat;
import de.skillshield.io.Dateiquelle;
import de.skillshield.io.GeladeneDatei;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Der Zustand des Dateimodus einer {@link Sitzung} (datei-import-stufe1 D-3, D-18, D-26, 5.5): die geladene Datei mit
 * ihrer Quelle und die Quelle der laufenden Rückübersetzung. Die Klasse hält nur Verweise; den Ablauf (Rückfragen,
 * Aufträge, Meldungen) führt die {@link Sitzung}. Nach {@link #verwerfen()} (Zurücksetzen, Beenden) hält sie keinen
 * Verweis mehr auf Text oder Quellen (AK-6); beim Laden einer anderen Datei ersetzt {@link #geladen} die alte.
 *
 * <p>Der Pfad einer Quelle ist nur für die Prüfung des Ziels nötig ({@link #quellen()}); {@link #toString()} nennt
 * nur Zustand und Zahlen, nie Namen, Pfade oder Text (D-11). Die Zuordnung bleibt im Arbeitsspeicher (D-12, G-6);
 * ein Wert mit CSV-Zeichen kann die Spalten ändern (G-16).
 */
public final class Dateibedienung {

    /** Zeichen, die den Aufbau einer CSV-Datei verändern können (AK-18): Trennzeichen, Anführungszeichen, Umbruch. */
    private static final String CSV_ZEICHEN = ",;\t\"\r\n";

    private Dateiquelle quelle;
    private GeladeneDatei datei;
    private Dateiquelle rueckQuelle;

    /** {@code true}, solange eine Datei geladen ist (der Dateimodus). */
    boolean dateimodus() {
        return datei != null;
    }

    /** Die geladene Datei, falls es eine gibt. */
    Optional<GeladeneDatei> datei() {
        return Optional.ofNullable(datei);
    }

    /** Der Dateiname ohne Ordner für das Anzeigefeld (D-11); leer ohne Datei. */
    Optional<String> anzeigename() {
        return quelle == null ? Optional.empty() : Optional.of(quelle.anzeigename());
    }

    /** Beginnt den Dateimodus mit der neuen Datei; die alte Datei ist danach nicht mehr referenziert. */
    void geladen(Dateiquelle neueQuelle, GeladeneDatei neueDatei) {
        this.quelle = neueQuelle;
        this.datei = neueDatei;
    }

    /** Merkt die Quelle der laufenden Rückübersetzung (D-26). */
    void rueckQuelleSetzen(Dateiquelle neueQuelle) {
        this.rueckQuelle = neueQuelle;
    }

    /** Alle Quellen der Sitzung: die geladene Datei und die Quelle der Rückübersetzung (D-26, Vorgabe 5). */
    List<Dateiquelle> quellen() {
        List<Dateiquelle> liste = new ArrayList<>(2);
        if (quelle != null) {
            liste.add(quelle);
        }
        if (rueckQuelle != null) {
            liste.add(rueckQuelle);
        }
        return liste;
    }

    /** Verwirft alles: Datei und Quellen. */
    void verwerfen() {
        quelle = null;
        datei = null;
        rueckQuelle = null;
    }

    /** {@code true}, wenn eine Office-Datei geladen ist (Einheiten mit Trennstellen, Restsuche). */
    boolean officeModus() {
        return datei != null && datei.format().istOffice(); // Erweitert durch datei-import-pdf T-5: nicht bei PDF
    }

    /**
     * {@code true}, wenn der Fund nicht ersetzt werden kann (AK-38): bei Office ein Fund über eine Einheitsgrenze oder
     * über eine Trennstelle (Tabulator, weicher Umbruch und weitere). Bei Textformaten und ohne Datei nie.
     */
    boolean nichtErsetzbar(Finding fund) {
        return officeModus() && !datei.ersetzbar(fund.start(), fund.end());
    }

    /** Zahl der angewählten Funde, die nicht ersetzbar sind (AK-38, M-15); 0 außerhalb von Office. */
    int nichtErsetzbarAngewaehlt(List<Finding> funde, boolean[] angewaehlt) {
        if (!officeModus()) {
            return 0;
        }
        int zahl = 0;
        for (int i = 0; i < funde.size(); i++) {
            if (angewaehlt[i] && nichtErsetzbar(funde.get(i))) {
                zahl++;
            }
        }
        return zahl;
    }

    /**
     * Der Bereich einer Markierung, wie er als Fund hinzugefügt wird (AK-36). Bei Textformaten unverändert. Bei Office
     * gehören Zeilenumbrüche am Rand nicht zur Markierung (eine ganze markierte Zeile ist die Einheit); reicht der Rest
     * über mehrere Einheiten oder über eine Trennstelle, ist er nicht ersetzbar (M-15): {@code null}. Ein leerer Rest
     * wird unverändert weitergereicht, damit die Ablehnung wie bei jeder leeren Markierung bleibt.
     *
     * @return {@code {start, ende}} oder {@code null}, wenn die Markierung nicht ersetzbar ist
     */
    int[] markierungBereich(String text, int start, int ende) {
        if (!officeModus()) {
            return new int[] {start, ende};
        }
        int von = start;
        int bis = ende;
        while (von < bis && text.charAt(von) == '\n') {
            von++;
        }
        while (bis > von && text.charAt(bis - 1) == '\n') {
            bis--;
        }
        if (von >= bis) {
            return new int[] {start, ende};
        }
        return datei.ersetzbar(von, bis) ? new int[] {von, bis} : null;
    }

    /** {@code true}, wenn der Wert ein Trennzeichen, Anführungszeichen oder einen Zeilenumbruch enthält. */
    static boolean hatCsvZeichen(String wert) {
        for (int i = 0; i < wert.length(); i++) {
            if (CSV_ZEICHEN.indexOf(wert.charAt(i)) >= 0) {
                return true;
            }
        }
        return false;
    }

    /** Zahl der angewählten Funde, deren Wert ein CSV-Zeichen enthält (AK-18). */
    static int csvStellen(List<Finding> angewaehlt) {
        int zahl = 0;
        for (Finding fund : angewaehlt) {
            if (hatCsvZeichen(fund.originalValue())) {
                zahl++;
            }
        }
        return zahl;
    }

    /**
     * Der allgemeine Vorschlagsname mit der Endung der Ausgabe (D-10, AK-51; bei PDF {@code .txt}, datei-import-pdf
     * AK-40, {@link Dateiformat#ausgabe()}): nichts vom Namen der Quelle.
     */
    static String vorschlag(Dateiformat format, String name) {
        return name + "." + format.ausgabe().endung();
    }

    /** Nur Zustand, nie Namen, Pfade oder Text. */
    @Override
    public String toString() {
        return "Dateibedienung[dateimodus=" + (datei != null) + ", quellen=" + quellen().size() + "]";
    }
}
