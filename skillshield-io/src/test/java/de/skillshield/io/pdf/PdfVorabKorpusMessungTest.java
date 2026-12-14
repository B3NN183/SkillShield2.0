package de.skillshield.io.pdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.pdf.PdfBaukasten.Seite;
import de.skillshield.io.pdf.PdfMessEngines.TextDurchgang;
import de.skillshield.io.pdf.PdfMessEngines.ZeichenDurchgang;
import java.io.IOException;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Vorab-Messungen V-7 (Korpussaetze kommen zeichengleich zurueck, AK-59), V-6 (Zeichen, die der Extraktor selbst
 * umformt) und V-17 / OF-6 (Laufzeit und entpackte Groesse an Pruef-PDFs realistischer Groesse, AK-64) am echten
 * PDFBox-JAR 3.0.5 (datei-import-pdf T-1). Die Saetze stammen aus den Korpora des Kerns und dem Referenz-Ticket (alle
 * erfunden); je Satz eine eigene Zeile einer Pruef-PDF auf einer breiten Seite mit kleiner Schrift (kein Umbruch).
 * Der Bericht nennt nur Zahlen und Zeilennummern, nie einen Satz. Nichts schreibt ausserhalb von {@code target}.
 */
class PdfVorabKorpusMessungTest {

    private static final PdfMessHilfe.Bericht BERICHT = new PdfMessHilfe.Bericht("pdf-vorab-korpus-messung.txt");

    private static final List<String> KORPORA = List.of("begriffe/begriffe-negativkorpus.txt",
            "geheimnis/negativkorpus.txt", "geheimnis/verbindung-stichprobe.txt", "geheimnis/wortliste.txt",
            "name/holdout.txt", "name/negativkorpus.txt", "name/ticketkorpus.txt", "name/wortliste.txt",
            "oracle/negativkorpus.txt", "profil/negativkorpus.txt", "server/negativkorpus.txt",
            "telefon/negativkorpus.txt");

    @BeforeAll
    static void vorbereiten() {
        PdfSchriftMapper.installieren();
    }

    @AfterAll
    static void schreiben() {
        BERICHT.schreibe();
    }

    /** Gibt die Saetze als je eine Zeile einer Pruef-PDF aus (hoechstens 1000 Zeilen je Seite). */
    private static byte[] satzPdf(List<String> saetze) {
        PdfBaukasten k = PdfBaukasten.neu().flate(true);
        int zeilenJeSeite = 1000;
        for (int von = 0; von < saetze.size(); von += zeilenJeSeite) {
            Seite s = k.seite().groesse(4000, 1000 * 9 + 100);
            double y = 1000 * 9 + 50;
            for (int i = von; i < Math.min(saetze.size(), von + zeilenJeSeite); i++) {
                s.zeile(20, y, 6, saetze.get(i));
                y -= 9;
            }
        }
        return k.bytes();
    }

    private static List<String> beschreibe(Function<String, List<Finding>> scanner, String text) {
        List<String> l = new ArrayList<>();
        for (Finding f : scanner.apply(text)) {
            l.add(DateiTestHilfe.beschreibe(f) + "|" + f.originalValue());
        }
        return l;
    }

    private static boolean steuerzeichen(String s) {
        return s.codePoints().anyMatch(c -> c < 0x20 || c == 0x7F);
    }

    private static String normLeerraum(String s) {
        return s.trim().replaceAll("\\s+", " ");
    }

    @Test
    void v7_korpussaetzeKommenZeichengleichZurueck() throws IOException {
        Function<String, List<Finding>> scanner = DateiTestHilfe.standard();
        List<String> quellen = new ArrayList<>(KORPORA);
        quellen.add("geheimnis/referenz-ticket.txt");
        int alleSaetze = 0;
        int alleGleich = 0;
        int alleFundAbweichung = 0;
        for (String q : quellen) {
            List<String> saetze;
            if (q.endsWith("referenz-ticket.txt")) {
                saetze = new ArrayList<>();
                for (String z : DateiTestHilfe.kernText(q).split("\n")) {
                    if (!z.isEmpty()) {
                        saetze.add(z);
                    }
                }
            } else {
                saetze = DateiTestHilfe.saetze(q);
            }
            int ausgeschlossen = 0;
            List<String> brauchbar = new ArrayList<>();
            for (String s : saetze) {
                if (steuerzeichen(s) || s.isBlank()) {
                    ausgeschlossen++;
                } else {
                    brauchbar.add(s);
                }
            }
            byte[] datei = satzPdf(brauchbar);
            String text = PdfMessHilfe.text(datei);
            List<String> zeilen = new ArrayList<>(Arrays.asList(text.split("\n", -1)));
            zeilen.removeIf(String::isEmpty);
            int gleich = 0;
            int leerraum = 0;
            int sonst = 0;
            int fundAbweichung = 0;
            List<Integer> beispiele = new ArrayList<>();
            if (zeilen.size() == brauchbar.size()) {
                for (int i = 0; i < brauchbar.size(); i++) {
                    String soll = brauchbar.get(i);
                    String ist = zeilen.get(i);
                    if (soll.equals(ist)) {
                        gleich++;
                    } else {
                        if (normLeerraum(soll).equals(normLeerraum(ist))) {
                            leerraum++;
                        } else {
                            sonst++;
                        }
                        if (beispiele.size() < 5) {
                            beispiele.add(i);
                        }
                    }
                    if (!beschreibe(scanner, soll).equals(beschreibe(scanner, ist))) {
                        fundAbweichung++;
                    }
                }
            }
            BERICHT.zeile("V-7 " + q + ": Saetze=" + saetze.size() + ", ausgeschlossen (Steuerzeichen)="
                    + ausgeschlossen + ", in PDF=" + brauchbar.size() + ", Zeilen gelesen=" + zeilen.size()
                    + ", zeichengleich=" + gleich + ", nur Leerraum verschieden=" + leerraum
                    + ", sonst verschieden=" + sonst
                    + ", Funde verschieden=" + fundAbweichung + ", Beispiel-Zeilen " + beispiele + ", PDF "
                    + datei.length + " Byte");
            alleSaetze += brauchbar.size();
            alleGleich += gleich;
            alleFundAbweichung += fundAbweichung;
            assertEquals(brauchbar.size(), zeilen.size(), q + ": je Satz genau eine Zeile");
        }
        BERICHT.zeile("V-7 Summe: Saetze in PDF=" + alleSaetze + ", zeichengleich=" + alleGleich
                + ", Funde verschieden=" + alleFundAbweichung);
        assertEquals(0, alleFundAbweichung, "AK-59: Funde je Satz gleich");
        assertEquals(alleSaetze, alleGleich, "V-7: alle Korpussaetze zeichengleich");
    }

    @Test
    void v6_zeichen_dieDerExtraktorSelbstUmformt() throws IOException {
        List<Integer> punkte = new ArrayList<>();
        for (int c = 0xA0; c <= 0xFFFC; c++) {
            if (Character.isDefined(c) && !Character.isISOControl(c) && !(c >= 0xD800 && c <= 0xDFFF)
                    && !(c >= 0xE000 && c <= 0xF8FF)) {
                punkte.add(c);
            }
        }
        List<String> zeilen = new ArrayList<>();
        for (int c : punkte) {
            zeilen.add("x" + new String(Character.toChars(c)) + "y");
        }
        byte[] datei = satzPdf(zeilen);
        String text = PdfMessHilfe.text(datei);
        List<String> gelesen = new ArrayList<>(Arrays.asList(text.split("\n", -1)));
        gelesen.removeIf(String::isEmpty);
        assertEquals(zeilen.size(), gelesen.size(), "je Zeichen eine Zeile");
        List<String> geaendert = new ArrayList<>();
        int bis = -1;
        int von = -1;
        for (int i = 0; i < zeilen.size(); i++) {
            if (!zeilen.get(i).equals(gelesen.get(i))) {
                int c = punkte.get(i);
                if (von >= 0 && c == bis + 1) {
                    bis = c;
                } else {
                    if (von >= 0) {
                        geaendert.add(String.format("U+%04X..U+%04X", von, bis));
                    }
                    von = c;
                    bis = c;
                }
            }
        }
        if (von >= 0) {
            geaendert.add(String.format("U+%04X..U+%04X", von, bis));
        }
        long zahl = 0;
        for (int i = 0; i < zeilen.size(); i++) {
            if (!zeilen.get(i).equals(gelesen.get(i))) {
                zahl++;
            }
        }
        BERICHT.zeile("V-6 Zeichen von U+00A0 bis U+FFFC (ohne Steuerzeichen, Ersatz- und privaten Bereich), je eines "
                + "zwischen x und y, ueber Type0/ToUnicode: " + zeilen.size()
                + " geprueft, vom Extraktor veraendert: " + zahl);
        BERICHT.zeile("V-6 veraenderte Bereiche (nur Anfang und Ende): " + geaendert);
        // Ligaturen U+FB00 bis U+FB06 sind darunter: die Bibliothek loest sie selbst auf (D-4 (1))
        int lig = punkte.indexOf(0xFB01);
        assertEquals("xfiy", gelesen.get(lig), "U+FB01 wird vom Extraktor zu fi");
        assertTrue(zahl > 0 && !zeilen.get(lig).equals(gelesen.get(lig)));
        int nbsp = punkte.indexOf(0xA0);
        assertEquals(zeilen.get(nbsp), gelesen.get(nbsp), "U+00A0 bleibt unveraendert");
        int shy = punkte.indexOf(0xAD);
        assertEquals(zeilen.get(shy), gelesen.get(shy), "U+00AD bleibt unveraendert");
    }

    // ------------------------------------------------------------------------------------------------ V-17

    /** Nachbau der Bereinigung D-4 als Zeitprobe (zeichenweise); liefert die Zahl der behaltenen Zeichen. */
    private static int bereinigen(String roh) {
        int n = 0;
        for (int i = 0; i < roh.length(); i++) {
            char c = roh.charAt(i);
            if (c == 0xAD || c >= 0x200B && c <= 0x200D || c == 0xFEFF || c == 0xFFFD || c < 0x20 && c != '\n'
                    && c != '\t') {
                continue;
            }
            n++;
        }
        return n;
    }

    private static List<String> woerter() {
        List<String> z = new ArrayList<>(DateiTestHilfe.saetze("name/ticketkorpus.txt"));
        z.removeIf(s -> steuerzeichen(s) || s.length() < 20);
        return z;
    }

    /** 200 Seiten mit je 50 Zeilen zu etwa 100 Zeichen (aus Korpussaetzen zusammengesetzt). */
    private static byte[] grossesDokument(int seiten, int zeilenJeSeite, boolean mitKopfFuss, boolean tabellen) {
        List<String> basis = woerter();
        PdfBaukasten k = PdfBaukasten.neu().flate(true);
        int pos = 0;
        for (int s = 0; s < seiten; s++) {
            Seite seite = k.seite();
            if (mitKopfFuss) {
                seite.zeile(50, 820, 9, "Betriebshandbuch Beispiel Kopfzeile").zeile(50, 20, 9,
                        "Seite " + (s + 1) + " von " + seiten);
            }
            double y = 800;
            for (int z = 0; z < zeilenJeSeite; z++) {
                StringBuilder b = new StringBuilder();
                while (b.length() < 95) {
                    b.append(b.length() > 0 ? " " : "").append(basis.get(pos++ % basis.size()));
                }
                String zeile = b.substring(0, Math.min(b.length(), 100));
                if (tabellen && z % 3 == 0) {
                    int h = zeile.indexOf(' ', 20);
                    seite.zeile(50, y, 6, zeile.substring(0, h)).zeile(250, y, 6, zeile.substring(h + 1));
                } else {
                    seite.zeile(50, y, 6, zeile);
                }
                y -= 8.5;
            }
        }
        return k.bytes();
    }

    /** Median der Zeiten in ms, Zahl der nach der Bereinigung behaltenen Zeichen und Text des letzten Laufs. */
    private record Messung(String text, int bereinigt, long pdfMs, long scanMs) {
        double faktor() {
            return (double) pdfMs / Math.max(1, scanMs);
        }
    }

    private Messung messe(String name, byte[] datei, int seiten) throws IOException {
        Function<String, List<Finding>> scanner = DateiTestHilfe.standard();
        long[] pdf = new long[3];
        long[] scan = new long[3];
        String text = null;
        int bereinigt = 0;
        for (int lauf = 0; lauf < 3; lauf++) {
            long t0 = System.nanoTime();
            String t;
            try (PDDocument d = PdfMessHilfe.streng(datei)) {
                // Zeichen-Durchgang ueber alle Seiten und Text-Durchgang mit Haken: der Umfang von T-4/T-5
                ZeichenDurchgang zd = new ZeichenDurchgang();
                for (int s = 0; s < d.getNumberOfPages(); s++) {
                    zd.seite(d.getPage(s));
                }
                TextDurchgang td = new TextDurchgang(true);
                StringWriter w = new StringWriter();
                td.writeText(d, w);
                t = String.join("\n", td.seitenTexte);
                bereinigt = bereinigen(t);
            }
            pdf[lauf] = (System.nanoTime() - t0) / 1_000_000;
            long t1 = System.nanoTime();
            scanner.apply(t);
            scan[lauf] = (System.nanoTime() - t1) / 1_000_000;
            text = t;
        }
        Arrays.sort(pdf);
        Arrays.sort(scan);
        BERICHT.zeile("V-17 " + name + ": Seiten=" + seiten + ", Datei=" + datei.length + " Byte, Zeichen im Text="
                + text.length() + ", PDF-Lesen (Median von 3, alle Laeufe) " + pdf[1] + " ms [" + Arrays.toString(pdf)
                + "], Scan desselben Textes " + scan[1] + " ms [" + Arrays.toString(scan) + "], Faktor "
                + String.format(java.util.Locale.ROOT, "%.2f", (double) pdf[1] / Math.max(1, scan[1]))
                + " (Faktor des ungewaermten ersten Laufs "
                + String.format(java.util.Locale.ROOT, "%.2f", (double) pdf[0] / Math.max(1, scan[0])) + ")");
        return new Messung(text, bereinigt, pdf[1], scan[1]);
    }

    @Test
    void v17_laufzeitUndGroesseRealistischerPruefPdfs() throws IOException {
        // Ticket-Export, 5 Seiten
        PdfBaukasten k = PdfBaukasten.neu().flate(true);
        String ticket = DateiTestHilfe.kernText("geheimnis/referenz-ticket.txt");
        for (int s = 0; s < 5; s++) {
            Seite seite = k.seite().groesse(1600, 842);
            double y = 800;
            for (String z : ticket.split("\n")) {
                if (!z.isEmpty()) {
                    seite.zeile(50, y, 10, z);
                    y -= 14;
                }
            }
        }
        Messung ticketExport = messe("Ticket-Export 5 Seiten", k.bytes(), 5);
        Messung handbuch = messe("Betriebshandbuch 150 Seiten mit Tabellen, Kopf- und Fusszeilen",
                grossesDokument(150, 70, true, true), 150);
        Messung gross = messe("200 Seiten mit rund 1.000.000 Zeichen", grossesDokument(200, 50, false, false), 200);
        assertTrue(gross.text().length() > 900_000, "mindestens 900000 Zeichen: " + gross.text().length());
        // AK-64 / OF-6: Faktor hoechstens 10 und absolute Zeit unter 60 s; die Messwerte liegen bei etwa 3 (Median
        // von 3 Laeufen), die Grenzen sind die des Plans, also grosszuegig gegen Lastschwankungen.
        for (Messung m : List.of(handbuch, gross)) {
            assertTrue(m.bereinigt() > 0 && m.bereinigt() <= m.text().length(), "Bereinigung lieferte einen Wert");
            assertTrue(m.faktor() <= 10.0, "Faktor " + m.faktor());
            assertTrue(m.pdfMs() < 60_000, "Zeit " + m.pdfMs() + " ms");
        }
        assertTrue(ticketExport.pdfMs() < 60_000 && ticketExport.bereinigt() > 0);
        BERICHT.zeile("V-17 Faktoren: Ticket " + String.format(java.util.Locale.ROOT, "%.2f", ticketExport.faktor())
                + ", Handbuch " + String.format(java.util.Locale.ROOT, "%.2f", handbuch.faktor()) + ", 200 Seiten "
                + String.format(java.util.Locale.ROOT, "%.2f", gross.faktor()));
    }
}
