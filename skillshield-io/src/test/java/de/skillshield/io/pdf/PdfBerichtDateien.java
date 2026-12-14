package de.skillshield.io.pdf;

import static de.skillshield.io.pdf.PdfBaukasten.lit;

import de.skillshield.io.pdf.PdfBaukasten.Seite;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Zwei Pruefdateien fuer die Zahlen des Dateiberichts (datei-import-pdf T-2, vorbereitet fuer AK-7, AK-15, AK-16,
 * AK-27, AK-28): eine PDF mit drei Zeilen, die auf einen Bindestrich nach Buchstabe oder Ziffer enden, und eine PDF mit
 * den nicht uebernommenen Inhalten in genau den Zahlen von AK-27 (2 Links, 3 Kommentare, 4 Formularfelder davon 2
 * ausgefuellt, 1 Anhang, 2 Ebenen, JavaScript, 5 Lesezeichen, 6 Bilder). Ohne PDFBox aus Bytes gebaut, alle Werte
 * erfunden.
 */
final class PdfBerichtDateien {

    /** Die Zeilen der Silbentrennungs-Datei in Leserichtung. */
    static final List<String> SILBENTRENNUNG = List.of("Der Dienst laeuft auf dbsrv-",
            "ora01 und wird nachts gesichert.", "Das neue Pass-", "wort wird beim Anmelden abgefragt.",
            "Die Freigabe liegt auf srv-",
            "fs02 und ist erreichbar.");

    /** Zahl der Zeilen mit Trennstrich am Ende (AK-15). */
    static final int ZEILEN_MIT_TRENNSTRICH = 3;

    /** Die Zahlen der Zaehl-Datei nach AK-27. */
    record Zaehlung(int links, int kommentare, int felder, int feldAusgefuellt, int anhaenge, int ebenen,
            int lesezeichen, int bilder, boolean javascript) { }

    /** Die Zahlen, die die Zaehl-Datei tragen muss. */
    static final Zaehlung ERWARTET = new Zaehlung(2, 3, 4, 2, 1, 2, 5, 6, true);

    private PdfBerichtDateien() { }

    /** Die Datei mit drei Zeilen, die auf einen Bindestrich enden. */
    static byte[] silbentrennung() {
        PdfBaukasten k = PdfBaukasten.neu();
        Seite s = k.seite();
        double y = 780;
        for (String z : SILBENTRENNUNG) {
            s.zeile(50, y, 12, z);
            y -= 16;
        }
        return k.bytes();
    }

    /** Die Datei mit den Inhalten, die nicht in den Text kommen, in den Zahlen von {@link #ERWARTET}. */
    static byte[] zaehlung() {
        PdfBaukasten k = PdfBaukasten.neu();
        Seite s = k.seite().zeile(50, 780, 12, "Normaler Text auf Seite eins.");
        Seite s2 = k.seite().zeile(50, 780, 12, "Normaler Text auf Seite zwei.");
        k.link(s, "https://beispiel.example.invalid/a");
        k.link(s2, "https://beispiel.example.invalid/b");
        k.kommentar(s, "Erster Kommentar", "Autor Eins");
        k.freitext(s, "Freitext");
        k.stempel(s2, "Genehmigt");
        k.feld(s, "FeldA", "Wert A", null);
        k.feld(s, "FeldB", "Wert B", null);
        k.feld(s2, "FeldC", null, null);
        k.feld(s2, "FeldD", "", null);
        k.anhang("anlage.txt", "Inhalt der Anlage".getBytes(StandardCharsets.ISO_8859_1));
        k.ebene("Ebene Eins", true);
        k.ebene("Ebene Zwei", false);
        k.javascript("var x = 1;");
        k.gliederung(lit("Kapitel 1"), lit("Kapitel 2"), lit("Kapitel 3"), lit("Kapitel 4"), lit("Kapitel 5"));
        int bild = k.bild(8, 8, new byte[64], false, "");
        for (int i = 0; i < 3; i++) {
            s.xobjekt("Im1", bild).zeichne("Im1", 40, 40, 50 + i * 60, 600);
            s2.xobjekt("Im1", bild).zeichne("Im1", 40, 40, 50 + i * 60, 600);
        }
        return k.bytes();
    }
}
