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
 * nur Zustand und Zahlen, nie Namen, Pfade oder Text.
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

    /** Der allgemeine Vorschlagsname mit der Endung der Quelle (D-10, AK-51): nichts vom Namen der Quelle. */
    static String vorschlag(Dateiformat format, String name) {
        return name + "." + format.endung();
    }

    /** Nur Zustand, nie Namen, Pfade oder Text. */
    @Override
    public String toString() {
        return "Dateibedienung[dateimodus=" + (datei != null) + ", quellen=" + quellen().size() + "]";
    }
}
