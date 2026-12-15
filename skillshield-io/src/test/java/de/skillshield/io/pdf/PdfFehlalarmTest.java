package de.skillshield.io.pdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.GeladeneDatei;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Fehlalarm-Messung ueber die Fassade (datei-import-pdf T-5; AK-60 io, N-21, N-31, N-34; Grenzen G-86 bis G-91): Alle
 * gueltigen, synthetischen Pruefdateien (der Fehlalarm-Korpus mit mindestens 30 Dateien und 100 Seiten, die Korpus-
 * PDFs, das Referenz-Ticket, die Berichtsdateien, 100 Zufalls-PDFs, die gueltigen Grenzdateien und Zwillinge) werden
 * als {@code .pdf} geladen: Soll 0 Ablehnungen und im Fehlalarm-Korpus 0 Funde. Der Bericht (nur {@code target})
 * nennt je Strenge-Regel aus N-21 die Zahl der Treffer, das heisst der gueltigen Dateien, die das Produkt abgelehnt hat
 * (Zuordnung ueber den Ablehnungsgrund; jede Regel ist M-7, nur die Seitenzahl und -groesse M-10); die Regeln selbst
 * pruefen {@code PdfVorpruefungTest}, {@code PdfGraphTest}, {@code PdfRessourcenTest} und {@code PdfTextTest} an
 * Kontrolldateien. Zusaetzlich werden gueltige, inkrementell gespeicherte PDFs mit ersetztem Bild gegen die Regel
 * "doppelte Nummer" (G-86, N-27) gemessen: die Zahl der Ablehnungen steht im Bericht, sie ist hier Absicht. Echte PDFs
 * gibt es nicht; die Messung am echten Bestand ist "nicht geprueft" (Plan Kap. 17).
 */
class PdfFehlalarmTest {

    private static final Path BERICHT = Path.of("target", "datei-messung", "pdf-fehlalarm-t5.txt");

    @TempDir
    Path wurzel;

    private int nummer;

    /** Laedt die Datei als echte {@code .pdf}; liefert die Ablehnung oder {@code null} (dann steht {@code d[0]}). */
    private DateiAbgelehnt lade(byte[] bytes, GeladeneDatei[] d) throws IOException {
        Path datei = PdfFassadeHilfe.schreibe(wurzel, "f" + (nummer++) + ".pdf", bytes);
        try {
            d[0] = PdfFassadeHilfe.laden(datei);
            return null;
        } catch (DateiAbgelehnt e) {
            return e;
        } finally {
            Files.deleteIfExists(datei);
        }
    }

    /** Ergebnis einer Messung ueber eine Gruppe gueltiger Dateien. */
    private static final class Messung {
        final String gruppe;
        int dateien;
        int seiten;
        long zeichen;
        int funde;
        final Map<de.skillshield.io.Ablehnung, Integer> ablehnungen = new EnumMap<>(de.skillshield.io.Ablehnung.class);
        final List<String> abgelehnt = new ArrayList<>();

        Messung(String gruppe) {
            this.gruppe = gruppe;
        }

        int abgelehntGesamt() {
            return ablehnungen.values().stream().mapToInt(Integer::intValue).sum();
        }

        String zeile() {
            return String.format("%-28s Dateien %4d  Seiten %5d  Zeichen %9d  Funde %3d  abgelehnt %d %s", gruppe,
                    dateien, seiten, zeichen, funde, abgelehntGesamt(), ablehnungen);
        }
    }

    private Messung messe(String gruppe, List<PdfLeseHilfe.Gueltig> dateien, boolean mitFunden) throws IOException {
        Messung m = new Messung(gruppe);
        Function<String, List<Finding>> scanner = DateiTestHilfe.standard();
        for (PdfLeseHilfe.Gueltig g : dateien) {
            m.dateien++;
            GeladeneDatei[] d = new GeladeneDatei[1];
            DateiAbgelehnt e = lade(g.datei().get(), d);
            if (e != null) {
                m.ablehnungen.merge(e.grund(), 1, Integer::sum);
                m.abgelehnt.add(g.name());
                continue;
            }
            m.seiten += d[0].bericht().pdf().orElseThrow().seiten();
            m.zeichen += d[0].text().length();
            if (mitFunden) {
                m.funde += scanner.apply(d[0].text()).size();
            }
        }
        return m;
    }

    private static List<PdfLeseHilfe.Gueltig> gruppe(String vorsatz, List<PdfLeseHilfe.Gueltig> alle) {
        return alle.stream().filter(g -> g.name().startsWith(vorsatz)).toList();
    }

    @Test
    void ak60_keineDerGueltigenSyntetischenDateienWirdAbgelehnt_derFehlalarmKorpusHatKeinenFund() throws IOException {
        List<PdfLeseHilfe.Gueltig> alle = PdfLeseHilfe.gueltige();
        List<String> bericht = new ArrayList<>();
        bericht.add("Fehlalarm-Bericht T-5 (datei-import-pdf): nur synthetische Dateien, keine echten PDFs.");
        List<Messung> gruppen = new ArrayList<>();
        // der Fehlalarm-Korpus: 0 Funde und 0 Ablehnungen (AK-60)
        Messung korpus = messe("Fehlalarm-Korpus", gruppe("fehlalarm-", alle), true);
        gruppen.add(korpus);
        assertTrue(korpus.dateien >= 30, "mindestens 30 Dateien: " + korpus.dateien);
        assertTrue(korpus.seiten >= 100, "mindestens 100 Seiten: " + korpus.seiten);
        assertEquals(0, korpus.funde, "der Fehlalarm-Korpus hat keinen schuetzenswerten Wert, also keinen Fund");
        // die Zufalls-PDFs, die Korpus-PDFs, das Referenz-Ticket, die Berichtsdateien
        gruppen.add(messe("Zufalls-PDFs", gruppe("zufall-", alle), false));
        gruppen.add(messe("Korpus-PDFs", gruppe("korpus-", alle), false));
        gruppen.add(messe("Referenz-Ticket", gruppe("referenz-", alle), false));
        gruppen.add(messe("Berichtsdateien", gruppe("bericht-", alle), false));
        // die gueltigen Grenzdateien und die Zwillinge der boesen Dateien (jeder Zwilling ist gueltig)
        List<PdfLeseHilfe.Gueltig> rest = alle.stream().filter(g -> g.name().startsWith("zwilling-")
                || !(g.name().startsWith("fehlalarm-") || g.name().startsWith("zufall-")
                        || g.name().startsWith("korpus-") || g.name().startsWith("referenz-")
                        || g.name().startsWith("bericht-"))).toList();
        gruppen.add(messe("Grenzdateien und Zwillinge", rest, false));
        int gesamt = 0;
        int abgelehnt = 0;
        for (Messung m : gruppen) {
            bericht.add(m.zeile());
            gesamt += m.dateien;
            abgelehnt += m.abgelehntGesamt();
        }
        bericht.add(String.format("Gesamt: %d gueltige synthetische Dateien, %d abgelehnt.", gesamt, abgelehnt));
        assertTrue(gruppen.get(1).dateien >= 100, "100 Zufalls-PDFs");
        assertTrue(gesamt >= 250, "Dateien insgesamt: " + gesamt);
        // Treffer je Strenge-Regel (N-21, N-31, N-34): keine gueltige Datei wurde abgelehnt, also ist jede Zahl 0
        bericht.add(String.format("Strenge-Regeln (N-21, N-31, N-34): %d von %d abgelehnt; damit je Regel 0; "
                + "keine regelgenaue Messung.", abgelehnt, gesamt));
        for (String regel : REGELN) {
            bericht.add("  " + regel);
        }
        for (Messung m : gruppen) {
            assertEquals(List.of(), m.abgelehnt, m.gruppe + ": abgelehnte gueltige Dateien");
        }
        assertEquals(0, abgelehnt, "Soll 0 Ablehnungen");
        // G-86: inkrementell gespeicherte gueltige PDFs mit ersetztem Bild gegen die Regel "doppelte Nummer"
        int ersetzt = 0;
        int abgelehntG86 = 0;
        for (byte[] datei : inkrementellMitErsetztemBild()) {
            ersetzt++;
            GeladeneDatei[] d = new GeladeneDatei[1];
            DateiAbgelehnt e = lade(datei, d);
            if (e != null) {
                abgelehntG86++;
                PdfLeseHilfe.sollwert("M-7", e, "inkrementell, Bild ersetzt");
            }
        }
        bericht.add(String.format("  %-62s %d von %d", "doppelte Nummer (G-86, N-27): inkrementell, Bild ersetzt",
                abgelehntG86, ersetzt));
        bericht.add("Die Messung an echten PDFs ist nicht geprueft (keine echten Dateien).");
        Files.createDirectories(BERICHT.getParent());
        Files.writeString(BERICHT, String.join("\n", bericht) + "\n", StandardCharsets.UTF_8);
        // das Ergebnis: ein ersetztes Bild unter derselben Nummer lehnt die Datei ab (G-86, bekannte Grenze)
        assertEquals(ersetzt, abgelehntG86, "gemessen: jede inkrementell gespeicherte Datei mit ersetztem Bild");
        assertTrue(ersetzt >= 3);
    }

    /** Die Regeln aus N-21, N-31 und N-34 (Kennung und Kurzname). */
    private static final List<String> REGELN = List.of(
            "N-18 a Klammer-Zeichenfolge mit vorzeitigem Ende", "N-18 b /DecodeParms ohne FlateDecode",
            "N-18 c /DP im Stromwoerterbuch", "G-87 Name mit # ohne zwei Hexziffern",
            "G-87 Zahl mit mehr als 18 Stellen", "G-87 Querverweis-Eintrag nicht 20 Byte",
            "G-87 stream nicht mit LF oder CRLF", "G-87 TIFF-Praedikator im Querverweisstrom",
            "N-27/N-39 Objektnummer ab /Size, /Index ueber /Size", "N-25/N-27 Seitenbaum: Woerterbuch, /Kids, /Parent",
            "N-27 Seitenbox kein Feld aus vier Zahlen, /Count", "N-31 a innerer Knoten ohne /Type /Pages",
            "N-31 b /Resources an Seite oder Knoten kein Woerterbuch", "N-31 c /Resources am Formular kein Woerterbuch",
            "N-31 d Type0 mit /ToUnicode, das kein Strom ist", "N-31 e Type3-Zeichenprozedur mit /Resources",
            "N-34 Type0 ohne /ToUnicode (unlesbar, M-20)");

    /** Gueltige PDFs, deren Bild in einem zweiten Abschnitt unter derselben Objektnummer ersetzt wird. */
    private static List<byte[]> inkrementellMitErsetztemBild() {
        List<byte[]> l = new ArrayList<>();
        for (int variante = 0; variante < 3; variante++) {
            PdfBaukasten k = PdfBaukasten.neu();
            int bild = k.bild(8, 8, new byte[64], false, "");
            k.seite().zeile(50, 780, 12, "Seite mit Bild " + variante).xobjekt("Im1", bild)
                    .zeichne("Im1", 100, 100, 50, 600);
            byte[] basis = k.bytes();
            byte[] neu = PdfBaukasten.stromObjekt("/Type /XObject /Subtype /Image /Width 8 /Height 8 /ColorSpace "
                    + "/DeviceGray /BitsPerComponent 8" + (variante == 2 ? " /Interpolate true" : ""),
                    new byte[64 + variante]);
            l.add(PdfBaukasten.aendern(basis, bild, neu));
        }
        return l;
    }
}
