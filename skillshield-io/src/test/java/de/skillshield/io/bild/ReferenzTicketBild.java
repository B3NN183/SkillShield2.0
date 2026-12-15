package de.skillshield.io.bild;

import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.bild.PruefbildMaler.Farben;
import de.skillshield.io.bild.PruefbildMaler.Format;
import de.skillshield.io.bild.PruefbildMaler.Gezeichnet;
import de.skillshield.io.bild.PruefbildMaler.Parameter;
import java.util.ArrayList;
import java.util.List;

/**
 * Das Referenz-Ticket als Pruefbild in drei Fassungen (datei-import-screenshots T-4, AK-73, Plan Kap. 10): <b>A</b>
 * Ticket-Ansicht als Fliesstext (Proportionalschrift 12 Punkt, dunkel auf hell, 100 Prozent, PNG), <b>B</b>
 * Konsolenausgabe (Monospace, hell auf dunkel, PNG), <b>C</b> Ticket-Ansicht als Tabelle (Beschriftung links, Wert
 * rechts, PNG). Das Ticket ist die Testfassung des Kerns (alle Werte erfunden); der Soll-Text jeder Fassung ist die
 * Liste seiner nicht leeren Zeilen, bei C steht in der rechten Spalte, was im Ticket hinter {@code Beschriftung: }
 * steht (der Soll-Text einer Zeile ist wieder {@code Beschriftung: Wert}). Nach dem Muster von
 * {@code ReferenzTicketPdf}. Die Zeilen stehen ungebrochen im Bild (es ist so breit wie die laengste Zeile).
 */
final class ReferenzTicketBild {

    /** Die Fassung. */
    enum Fassung { A, B, C }

    /** Beschriftungen, die in Fassung C eine eigene Spalte bekommen (wie in der PDF-Fassung). */
    private static final List<String> BESCHRIFTUNGEN = List.of("Melder", "Betroffen", "Verbindung",
            "Temporäres Passwort für svc_abr_export", "Doku", "Lösung");

    private ReferenzTicketBild() { }

    /** Die nicht leeren Zeilen des Tickets. */
    static List<String> zeilen() {
        List<String> l = new ArrayList<>();
        for (String z : DateiTestHilfe.kernText("geheimnis/referenz-ticket.txt").split("\n")) {
            if (!z.isEmpty()) {
                l.add(z);
            }
        }
        return l;
    }

    private static String beschriftungVon(String zeile) {
        for (String b : BESCHRIFTUNGEN) {
            if (zeile.startsWith(b + ": ")) {
                return b;
            }
        }
        return null;
    }

    /** Die Zeilen der Fassung zum Zeichnen. */
    static List<String[]> paare(Fassung f) {
        List<String[]> l = new ArrayList<>();
        for (String z : zeilen()) {
            String b = f == Fassung.C ? beschriftungVon(z) : null;
            l.add(b == null ? new String[] {z, null} : new String[] {b + ":", z.substring(b.length() + 2)});
        }
        return l;
    }

    /** Die Zeichenparameter der Fassung. */
    static Parameter parameter(Fassung f) {
        return switch (f) {
            case A, C -> Parameter.von("Dialog", 12, Farben.DUNKEL_AUF_HELL, Format.PNG);
            case B -> Parameter.von("Monospaced", 12, Farben.HELL_AUF_DUNKEL, Format.PNG);
        };
    }

    /** Zeichnet die Fassung. */
    static Gezeichnet zeichne(Fassung f) {
        return PruefbildMaler.zeichneTabelle(paare(f), parameter(f));
    }

    /** Die Zahl der Zeilen des Tickets, die in Fassung C in zwei Spalten stehen. */
    static int tabellenzeilen() {
        int n = 0;
        for (String z : zeilen()) {
            if (beschriftungVon(z) != null) {
                n++;
            }
        }
        return n;
    }
}
