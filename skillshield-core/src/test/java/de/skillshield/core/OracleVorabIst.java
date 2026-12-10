package de.skillshield.core;

import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Die festen Ist-Werte des alten Standes (Messung T-1, Plan Kapitel 4): Die Ressource {@code oracle/vorab-ist.txt} hat
 * je Zeile {@code <Schluessel> = <Beschreibung>} (Format: {@code OracleVorabMessungTest}). Eingefroren ab Abnahme T-1;
 * sie beschreiben {@code OracleStand.ALT} und aendern sich nie.
 */
final class OracleVorabIst {

    static final String PFAD = "/de/skillshield/core/oracle/vorab-ist.txt";

    /** Schluessel und Beschreibung in der Reihenfolge der Datei. */
    static final Map<String, String> IST = lade();

    private OracleVorabIst() {
    }

    private static Map<String, String> lade() {
        try (InputStream in = OracleVorabIst.class.getResourceAsStream(PFAD)) {
            if (in == null) {
                throw new IllegalStateException("Ist-Werte fehlen");
            }
            String text = SynthetischeGeheimnisse.dekodiere(in.readAllBytes(), "vorab-ist.txt");
            Map<String, String> m = new LinkedHashMap<>();
            for (String zeile : text.split("\n")) {
                int trenner = zeile.indexOf(" = ");
                if (trenner > 0) {
                    m.put(zeile.substring(0, trenner), zeile.substring(trenner + 3));
                }
            }
            return m;
        } catch (IOException e) {
            throw new IllegalStateException("Ist-Werte nicht lesbar");
        }
    }
}
