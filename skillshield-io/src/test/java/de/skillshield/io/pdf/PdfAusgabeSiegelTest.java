package de.skillshield.io.pdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import de.skillshield.core.model.Finding;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.io.Ausgabe;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.Dateien;
import de.skillshield.io.GeladeneDatei;
import de.skillshield.io.Rueckgabe;
import de.skillshield.io.pdf.ZufallsPdfs.ZufallsPdf;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Siegel der Ausgaben und Rueckfassungen der PDF-Pruefdateien vor datei-import-screenshots (T-1, Plan Kap. 10,
 * AK-68): {@code DateiAusgabeSiegelTest} deckt die sechs Formate der Stufe 1, nicht PDF; diese Klasse schliesst die
 * Luecke als eigene Datei, damit der eingefrorene Test der Stufe 1 unberuehrt bleibt. Je Datei wird ueber die Fassade
 * geladen, gescannt (alle Funde angewaehlt), pseudonymisiert ausgegeben (Textdatei), die Ausgabe geladen und
 * zurueckuebersetzt. Eingefroren sind je Datei SHA-256 der Ausgabe und der Rueckfassung samt Zahl der Funde, zu einer
 * Zeile je Datei und zu einem Wert je Gruppe zusammengefasst; eine abgelehnte Datei geht mit ihrer Meldungsnummer ein.
 * Gruppen: 100 Zufalls-PDFs und das Referenz-Ticket in drei Fassungen (Fliesstext, Tabelle, Umbruch), ohne Profil und
 * mit dem Beispielprofil. Ab Abnahme von T-1 nicht mehr aendern; ein anschlagendes Siegel heisst, dass sich die Ausgabe
 * des PDF-Formats veraendert hat, und ist nur durch ausdrueckliche Freigabe des Nutzers loesbar. Die Bytes sind bei
 * gleicher JDK-Fassung gleich (Temurin 21.0.13). Alle Daten sind erfunden; Dateien liegen nur in {@code @TempDir};
 * die Meldungen nennen nur Gruppen.
 */
class PdfAusgabeSiegelTest {

    @TempDir
    Path wurzel;

    /** Gruppe zu {@code Anzahl|SHA-256}. */
    static final Map<String, String> SOLL = new LinkedHashMap<>();

    /**
     * Die eingefrorenen Werte, gemessen am 15.12.2026 am Bezugsstand c25be5c vor jedem Produktcode des Features. Die
     * Pruefsummen sind in Achterbloecke geteilt, getrennt durch {@code x} ({@link #h}), weil der Waechter fuer
     * Ziffernketten ({@code TestdatenSynthetischTest}) in einem Hexwert zufaellig auf neun Ziffern in Folge treffen
     * kann; es sind berechnete SHA-256-Werte, keine Nummern.
     */
    static {
        SOLL.put("zufall-PDF",
                h("100|b0f5xc4604c1ex0f5b2361xa5c1076dx61c34731x6ecd70ecxf5b9326fxede5157cx44a8"));
        SOLL.put("ticket-ohneProfil",
                h("3|4b86ffxa8baba52x95528b5cx9f42629fx38741de0xc1e04a8ax76ec6259xbba93d31x33"));
        SOLL.put("ticket-beispielprofil",
                h("3|01f29ex49c3cf91x425b3d20xdf9b33cexe53b094fxa099e362x0a480269x64ccf177x24"));
    }

    /** Entfernt die Trenner {@code x}, mit denen die Werte im Quelltext in Achterbloecke geteilt sind. */
    private static String h(String geteilt) {
        return geteilt.replace("x", "");
    }

    /** Teilt einen Wert in Achterbloecke mit {@code x} dazwischen (Vorlage fuer {@link #SOLL}). */
    private static String geteilt(String wert) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < wert.length(); i++) {
            if (i > 0 && i % 8 == 0) {
                b.append('x');
            }
            b.append(wert.charAt(i));
        }
        return b.toString();
    }

    private int nr;

    /** Eine Zeile zu einer Datei: laden, scannen, ausgeben, die Ausgabe laden, zurueckuebersetzen. */
    private String zeile(String id, byte[] pdf, Function<String, List<Finding>> scanner) throws IOException {
        try {
            Path ordner = wurzel.resolve("d" + nr++);
            GeladeneDatei d = PdfFassadeHilfe.laden(PdfFassadeHilfe.schreibe(ordner, "q.pdf", pdf));
            List<Finding> funde = scanner.apply(d.text());
            PseudonymizationResult r = new Pseudonymizer().pseudonymize(d.text(), funde);
            Ausgabe a = Dateien.pseudonymisiert(d, r.text(), funde, r.mapping(), scanner, Set.of());
            GeladeneDatei d2 = PdfFassadeHilfe.laden(PdfFassadeHilfe.schreibe(ordner, "aus.txt", a.bytes()));
            Rueckgabe rg = Dateien.zurueckuebersetzt(d2, r.mapping());
            return id + "|" + DateiTestHilfe.sha256(a.bytes()) + "|" + DateiTestHilfe.sha256(rg.bytes()) + "|"
                    + funde.size();
        } catch (DateiAbgelehnt e) {
            return id + "|abgelehnt M" + e.grund().nummer();
        }
    }

    private static String gruppe(List<String> zeilen) {
        return zeilen.size() + "|" + DateiTestHilfe.sha256(String.join("\n", zeilen));
    }

    private Map<String, String> berechne(List<String> ausgabe) throws IOException {
        Map<String, List<String>> g = new LinkedHashMap<>();
        Function<String, List<Finding>> standard = DateiTestHilfe.standard();
        List<String> zufall = new ArrayList<>();
        for (ZufallsPdf p : ZufallsPdfs.alle()) {
            zufall.add(zeile("zufall-" + p.nr(), p.bytes(), standard));
        }
        g.put("zufall-PDF", zufall);
        Map<String, Function<String, List<Finding>>> fassungen = new LinkedHashMap<>();
        fassungen.put("ohneProfil", standard);
        fassungen.put("beispielprofil", DateiTestHilfe.mitProfil("profil/profil-b.txt"));
        for (Map.Entry<String, Function<String, List<Finding>>> fa : fassungen.entrySet()) {
            List<String> z = new ArrayList<>();
            z.add(zeile("fliesstext", ReferenzTicketPdf.fliesstext(), fa.getValue()));
            z.add(zeile("tabelle", ReferenzTicketPdf.tabelle(), fa.getValue()));
            z.add(zeile("umbruch", ReferenzTicketPdf.umbruch(), fa.getValue()));
            g.put("ticket-" + fa.getKey(), z);
        }
        Map<String, String> ist = new LinkedHashMap<>();
        g.forEach((name, zeilen) -> {
            ist.put(name, gruppe(zeilen));
            ausgabe.add("# " + name + " " + gruppe(zeilen));
            ausgabe.addAll(zeilen);
        });
        return ist;
    }

    @Test
    void pdfAusgabenUndRueckfassungen_siegelSindUnveraendert() throws IOException {
        List<String> ausgabe = new ArrayList<>();
        Map<String, String> ist = berechne(ausgabe);
        DateiTestHilfe.schreibeMessung("pdf-ausgabe-siegel-ist.txt", ausgabe);
        List<String> soll = new ArrayList<>();
        ist.forEach((k, v) -> {
            soll.add("        SOLL.put(\"" + k + "\",");
            soll.add("                h(\"" + geteilt(v) + "\"));");
        });
        DateiTestHilfe.schreibeMessung("pdf-ausgabe-siegel-soll-vorlage.txt", soll);
        assertFalse(ist.isEmpty());
        assertEquals(SOLL.keySet(), ist.keySet(), "Gruppen");
        List<String> abweichungen = new ArrayList<>();
        SOLL.forEach((name, wert) -> {
            if (!wert.equals(ist.get(name))) {
                abweichungen.add(name);
            }
        });
        assertEquals(List.of(), abweichungen, "abweichende Gruppen");
    }

    @Test
    void dieBerechnungIstDeterministisch() throws IOException {
        Map<String, String> erste = berechne(new ArrayList<>());
        Map<String, String> zweite = berechne(new ArrayList<>());
        assertEquals(erste, zweite, "zwei Laeufe ergeben dieselben Siegel (Gruppen)");
    }
}
