package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.io.Ausgabe;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.Dateien;
import de.skillshield.io.GeladeneDatei;
import de.skillshield.io.Rueckgabe;
import de.skillshield.io.Zufallsdateien.PruefFormat;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Abnahme am Referenz-Ticket in allen sechs Formaten (datei-import-stufe1 T-7; AK-80, AK-79, AK-35): Das Ticket liegt
 * als {@code .txt}, {@code .md}, {@code .log}, {@code .csv}, {@code .docx} (ein Absatz je Zeile) und {@code .xlsx}
 * (eine Zeichenfolge je Zeile) vor. Je Fassung (ohne Profil, Beispielprofil) gilt: Die Funde sind gleich denen des
 * Absatz-fuer-Absatz-Scans (Textformate: des Scans des eingefuegten Tickets); alles, was die Pflichtliste nennt (Werte
 * aus {@code einsatzreife} AK-26), steht in der Ausgabedatei nicht mehr, wobei die Werte, die der Scan nicht erkennt,
 * der Test von Hand markiert (Zahl je Fassung im Bericht); alles, was beim eingefuegten Ticket stehen bleibt (Liste
 * aus der Uebersicht, Abschnitt 6), steht in jeder Ausgabe unveraendert da; die Rueckuebersetzung ergibt das Ticket
 * zeichengleich (Textformate byte-gleich). Alle Daten sind erfunden; Dateien liegen nur in {@code @TempDir}.
 */
class ReferenzTicketDateienTest {

    @TempDir
    Path wurzel;

    private static final String TICKET = DateiTestHilfe.kernText("geheimnis/referenz-ticket.txt");

    /** Die Muss-stehen-bleiben-Liste der Uebersicht (Abschnitt 6) und {@code einsatzreife} AK-27. */
    private static final List<String> BLEIBT = List.of("Ticket #48213", "Version 4.2", "CHG0012345", "Export",
            "Abrechnungsexport", "Dienst neu gestartet", "Berechtigungsfehler", "Benutzer", "Rolle", "AD-Gruppe",
            "Schema", "Tabelle", "Verbindung", "Doku", "L\u00F6sung", "Update", "Tempor\u00E4res Passwort f\u00FCr",
            "jdbc:oracle:thin:@", ":1521");

    /** Die Pflichtliste (einsatzreife AK-26); Name, Rufnummer und Passwort werden dem Ticket entnommen. */
    private static List<String> pflicht() {
        int melder = TICKET.indexOf("Melder: ") + "Melder: ".length();
        String name = TICKET.substring(melder, TICKET.indexOf(" (", melder));
        int tel = TICKET.indexOf("Tel. ") + "Tel. ".length();
        String rufnummer = TICKET.substring(tel, TICKET.indexOf('\n', tel));
        int klammer = TICKET.indexOf('(', melder) + 1;
        String mail = TICKET.substring(klammer, TICKET.indexOf(')', klammer));
        return List.of(mail, name, rufnummer, "KVBSP\\tkrueger", "ABR_Sachbearbeitung_RW", "GG-ABR-Export-Lesen",
                "GG-ABR-Export-Schreiben", "ArvisPro", "\\\\srv-fs02.kvbsp.local", "svc_abr_export", "SRV-APP07",
                "dbsrv-ora01", "192.0.2.47", "D:\\Apps\\ArvisPro\\logs\\export.log", "/var/log/arvis/batch.log",
                "ABRPROD", "ABR_STAGE", "T_EXPORT_QUEUE", DateiTestHilfe.ticketPasswort(), "wiki.kvbsp.local");
    }

    private static boolean ueberlappt(List<Finding> funde, int von, int bis) {
        for (Finding f : funde) {
            if (von < f.end() && bis > f.start()) {
                return true;
            }
        }
        return false;
    }

    private static List<String> artUndWert(List<Finding> funde) {
        List<String> l = new ArrayList<>();
        funde.forEach(f -> l.add(f.type() + "|" + f.originalValue()));
        return l;
    }

    private static boolean enthaeltIrgendwo(byte[] bytes, String wert) {
        if (OfficeTestHilfe.enthaelt(bytes, wert)) {
            return true;
        }
        if (bytes.length > 1 && bytes[0] == 'P' && bytes[1] == 'K') {
            for (byte[] teil : WordTestHilfe.teileMitJdk(bytes).values()) {
                if (OfficeTestHilfe.enthaelt(teil, wert)) {
                    return true;
                }
            }
        }
        return false;
    }

    @Test
    void dasReferenzTicketInAllenSechsFormatenMitUndOhneProfil() throws Exception {
        List<String> messung = new ArrayList<>();
        for (Map.Entry<String, Function<String, List<Finding>>> fassung : GesamtHilfe.fassungen().entrySet()) {
            Function<String, List<Finding>> scanner = fassung.getValue();
            for (PruefFormat f : PruefFormat.values()) {
                boolean office = f == PruefFormat.DOCX || f == PruefFormat.XLSX;
                String id = f + " " + fassung.getKey();
                byte[] bytes = GesamtHilfe.datei(f, TICKET);
                GeladeneDatei d = GesamtHilfe.laden(wurzel, "t-" + f + "-" + fassung.getKey().charAt(0), f, bytes);
                GesamtHilfe.gleichOhneWerte(GesamtHilfe.erwarteterText(f, TICKET), d.text(),
                        id + ": der Text der Datei");

                // die Funde sind gleich denen des Absatz-fuer-Absatz-Scans (Textformate: des eingefuegten Tickets)
                Function<String, List<Finding>> je = d.einheitenweise(scanner);
                List<Finding> funde = je.apply(d.text());
                List<Finding> erwartet = new ArrayList<>();
                if (office) {
                    for (String zeile : GesamtHilfe.zeilen(TICKET)) {
                        erwartet.addAll(scanner.apply(zeile));
                    }
                } else {
                    erwartet.addAll(scanner.apply(TICKET));
                }
                GesamtHilfe.gleichOhneWerte(artUndWert(erwartet), artUndWert(funde),
                        id + ": Funde gleich dem Einzelscan");
                for (Finding x : funde) {
                    assertTrue(d.ersetzbar(x.start(), x.end()), id + ": jeder Fund ist ersetzbar");
                }

                // Handarbeit: Werte der Pflichtliste, die der Scan nicht (ganz) erkannt hat
                List<Finding> alle = new ArrayList<>(funde);
                int geprueftePflichtwerte = 0;
                int hand = 0;
                List<String> handWerte = new ArrayList<>();
                for (String wert : pflicht()) {
                    boolean gebraucht = false;
                    for (int i = d.text().indexOf(wert); i >= 0; i = d.text().indexOf(wert, i + 1)) {
                        if (!ueberlappt(alle, i, i + wert.length())) {
                            alle.add(Finding.manual(FindingType.TEXT, wert, i, i + wert.length()));
                            hand++;
                            gebraucht = true;
                        }
                    }
                    if (gebraucht) {
                        handWerte.add(wert.length() + "z");
                    }
                    geprueftePflichtwerte++;
                }
                assertEquals(20, geprueftePflichtwerte);
                alle.sort(Comparator.comparingInt(Finding::start));
                PseudonymizationResult r = new Pseudonymizer().pseudonymize(d.text(), alle);
                Ausgabe a = Dateien.pseudonymisiert(d, r.text(), alle, r.mapping(), je, Set.of());
                GeladeneDatei aus = GesamtHilfe.laden(wurzel, "a-" + f + "-" + fassung.getKey().charAt(0), f,
                        a.bytes());

                // nichts aus der Pflichtliste steht in der Ausgabe (Einheiten, roh, entpackt, UTF-8 und UTF-16)
                for (String wert : pflicht()) {
                    assertFalse(aus.text().contains(wert), id + ": Pflichtwert steht noch (" + wert.length() + ")");
                    assertFalse(enthaeltIrgendwo(a.bytes(), wert), id + ": Pflichtwert in Bytes (" + wert.length()
                            + ")");
                }
                // jeder Eintrag der Liste steht im Ticket (sonst bliebe die Pruefung still gruen) und in der Ausgabe
                int bleibtNr = 0;
                for (String s : BLEIBT) {
                    assertTrue(TICKET.contains(s), "Eintrag " + bleibtNr + " der Muss-stehen-bleiben-Liste fehlt "
                            + "im Ticket");
                    assertTrue(aus.text().contains(s), id + ": Eintrag " + bleibtNr + " bleibt nicht stehen");
                    bleibtNr++;
                }
                // die Rueckuebersetzung ergibt das Ticket zeichengleich, Textformate byte-gleich
                Rueckgabe rg = Dateien.zurueckuebersetzt(aus, r.mapping());
                GesamtHilfe.gleichOhneWerte(GesamtHilfe.erwarteterText(f, TICKET), rg.text(),
                        id + ": zeichengleich");
                assertEquals(0, rg.offen().size(), id);
                if (!office) {
                    assertArrayEquals(bytes, rg.bytes(), id + ": byte-gleich");
                } else {
                    GeladeneDatei zurueck = GesamtHilfe.laden(wurzel, "z-" + f + "-" + fassung.getKey().charAt(0), f,
                            rg.bytes());
                    GesamtHilfe.gleichOhneWerte(d.text(), zurueck.text(), id);
                }
                messung.add(id + " | funde=" + funde.size() + " | handmarkiert=" + hand + " | ersetzt="
                        + a.ersetzt() + " | handWerteLaengen=" + handWerte);
            }
        }
        DateiTestHilfe.schreibeMessung("t7-referenz-ticket.txt", messung);
    }
}
