package de.skillshield.io.pdf;

import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.pdf.PdfBaukasten.Seite;
import java.util.ArrayList;
import java.util.List;

/**
 * Das Referenz-Ticket als Pruef-PDF in drei Fassungen (datei-import-pdf T-2, AK-61 bis AK-63): Fliesstext (eine Zeile
 * je Zeile des Tickets), Tabelle (Beschriftung und Wert auf derselben Grundlinie in zwei Spalten, wo das Ticket
 * "Beschriftung: Wert" zeigt) und Umbruch nach 60 Zeichen (hart, auch mitten in einem Pfad, einer Adresse und nach
 * einem Bindestrich). Das Ticket ist die Testfassung des Kerns (alle Werte erfunden). Die erwarteten Zeilen sind der
 * Text, den ein Leser liefern muss; die Fassung "Tabelle" hat dieselben Zeilen wie der Fliesstext.
 */
final class ReferenzTicketPdf {

    /** Beschriftungen, die in der Tabellenfassung eine eigene Spalte bekommen. */
    private static final List<String> BESCHRIFTUNGEN = List.of("Melder", "Betroffen", "Verbindung",
            "Temporäres Passwort für svc_abr_export", "Doku", "Lösung");

    /** Zeichen je Zeile in der Umbruchfassung. */
    static final int UMBRUCH = 60;

    private ReferenzTicketPdf() { }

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

    /** Erwarteter Text des Fliesstextes und der Tabelle (beide haben dieselben Zeilen): die Zeilen des Tickets. */
    static List<String> erwartetZeilen() {
        return zeilen();
    }

    /** Die Stuecke zu je 60 Zeichen aller Zeilen (ohne reine Leerraum-Stuecke), so wie sie gesetzt werden. */
    private static List<String> stuecke() {
        List<String> l = new ArrayList<>();
        for (String z : zeilen()) {
            for (int i = 0; i < z.length(); i += UMBRUCH) {
                String stueck = z.substring(i, Math.min(z.length(), i + UMBRUCH));
                if (!stueck.isBlank()) {
                    l.add(stueck);
                }
            }
        }
        return l;
    }

    /** Erwartete Zeilen der Umbruchfassung: die Stuecke ohne Leerraum an den Raendern. */
    static List<String> erwartetUmbruch() {
        return stuecke().stream().map(String::strip).toList();
    }

    private static byte[] schreibe(List<String> zeilen, boolean tabelle) {
        PdfBaukasten k = PdfBaukasten.neu().flate(true);
        Seite s = k.seite().groesse(3000, 842);
        double y = 800;
        for (String z : zeilen) {
            String beschriftung = tabelle ? beschriftungVon(z) : null;
            if (beschriftung == null) {
                s.zeile(50, y, 10, z);
            } else {
                s.zeile(50, y, 10, beschriftung + ":");
                s.zeile(300, y, 10, z.substring(beschriftung.length() + 2));
            }
            y -= 14;
        }
        return k.bytes();
    }

    private static String beschriftungVon(String zeile) {
        for (String b : BESCHRIFTUNGEN) {
            if (zeile.startsWith(b + ": ")) {
                return b;
            }
        }
        return null;
    }

    /** Fassung 1: Fliesstext. */
    static byte[] fliesstext() {
        return schreibe(zeilen(), false);
    }

    /** Fassung 2: Tabelle. */
    static byte[] tabelle() {
        return schreibe(zeilen(), true);
    }

    /** Fassung 3: Umbruch nach 60 Zeichen. */
    static byte[] umbruch() {
        return schreibe(stuecke(), false);
    }

    /** Die Zahl der Zeilen des Tickets, die in der Tabelle in zwei Spalten stehen. */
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
