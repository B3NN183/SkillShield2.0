package de.skillshield.io.bild;

import de.skillshield.io.bild.PruefbildMaler.Farben;
import de.skillshield.io.bild.PruefbildMaler.Format;
import de.skillshield.io.bild.PruefbildMaler.Gezeichnet;
import de.skillshield.io.bild.PruefbildMaler.Parameter;
import java.util.ArrayList;
import java.util.List;

/**
 * Die Umlaut-Pruefbilder (datei-import-screenshots T-4, AK-17, AK-72): zehn Zeilen deutscher Text mit Umlauten und
 * {@code ss}-Zeichen und zehn Zeilen englischer Fehlermeldungen, als je ein Bild und zusammen als ein Bild mit zwanzig
 * Zeilen (AK-17 nennt "ein Pruefbild mit je 10 Zeilen"). Dunkel auf hell, Proportionalschrift 13 Punkt, PNG. Die Zeilen
 * sind erfundene Betriebstexte ohne schuetzenswerten Wert (die Selbstpruefung verlangt 0 Funde). Die Zeichenfehlerrate
 * der Texterkennung gegen diesen Soll-Text misst T-5.
 */
final class UmlautBilder {

    /** Zehn deutsche Zeilen mit Umlauten und Eszett. */
    static final List<String> DEUTSCH = List.of(
            "Die Größe der Sicherung überschreitet das festgelegte Maß.",
            "Für Änderungen am Zertifikat ist eine Freigabe erforderlich.",
            "Der Dienst läuft seit dem Neustart ohne Störung.",
            "Bitte prüfen Sie, ob die Anmeldung über das Gerät möglich ist.",
            "Die Übertragung der Daten dauert wegen der Auslastung länger.",
            "Löschen Sie vorher den Zwischenspeicher und starten Sie neu.",
            "Öffnen Sie die Konsole, außerdem wurde die Schnittstelle angepasst.",
            "Die Prüfsumme stimmt nicht mit dem Wert aus der Ablage überein.",
            "Straße, Fußzeile und Übersicht sind Beispiele mit Umlauten.",
            "Größere Änderungen werden zuerst im Testsystem geprüft.");

    /** Zehn englische Fehlermeldungen. */
    static final List<String> ENGLISCH = List.of(
            "Access is denied. The service could not be started.",
            "Error 1053: The service did not respond in a timely fashion.",
            "Failed to connect to the database. Retrying in 30 seconds.",
            "The certificate has expired or is not yet valid.",
            "Unable to write the output file: permission denied.",
            "Operation timed out after 60 seconds.",
            "The requested resource is currently unavailable.",
            "Warning: the queue contains 42 pending messages.",
            "Connection reset by peer while reading the response.",
            "Unexpected end of file. The archive may be corrupt.");

    private UmlautBilder() { }

    /** Die Zeichenparameter aller drei Bilder. */
    static Parameter parameter() {
        return Parameter.von("Dialog", 13, Farben.DUNKEL_AUF_HELL, Format.PNG);
    }

    /** Alle zwanzig Zeilen, deutsch zuerst. */
    static List<String> beide() {
        List<String> l = new ArrayList<>(DEUTSCH);
        l.addAll(ENGLISCH);
        return l;
    }

    /** Das Bild mit den deutschen Zeilen. */
    static Gezeichnet deutsch() {
        return PruefbildMaler.zeichne(DEUTSCH, parameter());
    }

    /** Das Bild mit den englischen Zeilen. */
    static Gezeichnet englisch() {
        return PruefbildMaler.zeichne(ENGLISCH, parameter());
    }

    /** Das Bild mit allen zwanzig Zeilen. */
    static Gezeichnet gesamt() {
        return PruefbildMaler.zeichne(beide(), parameter());
    }
}
