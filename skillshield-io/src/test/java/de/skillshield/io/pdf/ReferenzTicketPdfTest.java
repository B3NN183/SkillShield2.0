package de.skillshield.io.pdf;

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
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Abnahme am Referenz-Ticket als Pruef-PDF (datei-import-pdf T-7; AK-61, AK-62, AK-63, AK-58 Teil Funde): Das Ticket
 * liegt in drei Fassungen vor (Fliesstext, Tabelle, Umbruch nach 60 Zeichen). Je Fassung Fliesstext und Tabelle, ohne
 * Profil, mit Beispielprofil und mit gemerktem {@code ArvisPro}, gilt: Die Funde sind gleich denen des eingefuegten
 * Tickets; alles, was der Scan ersetzt, und die von Hand markierten Werte der Pflichtliste stehen in der Ausgabe nicht
 * mehr (roh in UTF-8, UTF-16, Latin-1 und im Text); alles, was beim eingefuegten Ticket stehen bleibt (Liste der
 * Uebersicht, Abschnitt 6), bleibt stehen; die Rueckuebersetzung der Ausgabe ergibt den Text der Datei zeichengleich.
 * Die Umbruchfassung belegt die Grenze G-55: Die verlorenen Funde (Zahl und Typen) stehen fest, der Bericht nennt die
 * Zahl der Zeilen mit Bindestrich am Ende. Alle Daten sind erfunden; Dateien liegen in {@code @TempDir}.
 */
class ReferenzTicketPdfTest {

    @TempDir
    Path wurzel;

    private static final String TICKET = DateiTestHilfe.kernText("geheimnis/referenz-ticket.txt");

    /** Die Muss-stehen-bleiben-Liste der Uebersicht (Abschnitt 6). */
    private static final List<String> BLEIBT = List.of("Ticket #48213", "Version 4.2", "CHG0012345", "Export",
            "Abrechnungsexport", "Dienst neu gestartet", "Berechtigungsfehler", "Benutzer", "Rolle", "AD-Gruppe",
            "Schema", "Tabelle", "Verbindung", "Doku", "L\u00F6sung", "Update", "Tempor\u00E4res Passwort f\u00FCr",
            "jdbc:oracle:thin:@", ":1521");

    /** Die Pflichtliste (wie Stufe 1 AK-80); Name, Rufnummer und Mail werden dem Ticket entnommen. */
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

    private static Map<String, Function<String, List<Finding>>> fassungen() {
        Map<String, Function<String, List<Finding>>> m = new LinkedHashMap<>();
        m.put("ohne Profil", DateiTestHilfe.standard());
        m.put("Beispielprofil", DateiTestHilfe.mitProfil("profil/profil-b.txt"));
        m.put("gemerkter ArvisPro", DateiTestHilfe.mitArvisPro());
        return m;
    }

    private static GeladeneDatei laden(Path ordner, String name, byte[] bytes) throws Exception {
        return PdfFassadeHilfe.laden(PdfFassadeHilfe.schreibe(ordner, name, bytes));
    }

    private static boolean ueberlappt(List<Finding> funde, int von, int bis) {
        for (Finding f : funde) {
            if (von < f.end() && bis > f.start()) {
                return true;
            }
        }
        return false;
    }

    private static void gleich(Object erwartet, Object ist, String meldung) {
        assertTrue(erwartet.equals(ist), meldung + " (Hash " + erwartet.hashCode() + " gegen " + ist.hashCode() + ")");
    }

    @Test
    void ak61bis62_dasReferenzTicketAlsFliesstextUndTabelle_mitUndOhneProfil() throws Exception {
        String eingefuegt = String.join("\n", ReferenzTicketPdf.erwartetZeilen());
        Map<String, byte[]> dateien = new LinkedHashMap<>();
        dateien.put("fliesstext", ReferenzTicketPdf.fliesstext());
        dateien.put("tabelle", ReferenzTicketPdf.tabelle());
        List<String> messung = new ArrayList<>();
        for (Map.Entry<String, byte[]> datei : dateien.entrySet()) {
            for (Map.Entry<String, Function<String, List<Finding>>> fassung : fassungen().entrySet()) {
                Function<String, List<Finding>> scanner = fassung.getValue();
                String id = datei.getKey() + " " + fassung.getKey();
                Path ordner = wurzel.resolve(id.replace(' ', '-'));
                GeladeneDatei d = laden(ordner, "t.pdf", datei.getValue());
                gleich(eingefuegt, d.text(), id + ": der Text der Datei");

                // AK-58/AK-62: die Funde sind gleich denen des eingefuegten Tickets
                List<Finding> funde = scanner.apply(d.text());
                gleich(DateiTestHilfe.beschreibe(scanner.apply(eingefuegt)), DateiTestHilfe.beschreibe(funde),
                        id + ": Funde gleich dem eingefuegten Ticket");
                assertFalse(funde.isEmpty(), id);

                // Handarbeit: Werte der Pflichtliste, die der Scan nicht (ganz) erkannt hat
                List<Finding> alle = new ArrayList<>(funde);
                int hand = 0;
                for (String wert : pflicht()) {
                    for (int i = d.text().indexOf(wert); i >= 0; i = d.text().indexOf(wert, i + 1)) {
                        if (!ueberlappt(alle, i, i + wert.length())) {
                            alle.add(Finding.manual(FindingType.TEXT, wert, i, i + wert.length()));
                            hand++;
                        }
                    }
                }
                alle.sort(Comparator.comparingInt(Finding::start));
                PseudonymizationResult r = new Pseudonymizer().pseudonymize(d.text(), alle);
                Ausgabe a = Dateien.pseudonymisiert(d, r.text(), alle, r.mapping(), scanner, Set.of());

                // nichts aus der Pflichtliste steht in der Ausgabe (Text und Bytes)
                GeladeneDatei aus = laden(ordner, "aus.txt", a.bytes());
                for (String wert : pflicht()) {
                    assertFalse(aus.text().contains(wert), id + ": Pflichtwert steht noch (" + wert.length() + ")");
                    assertFalse(PdfFassadeHilfe.enthaelt(a.bytes(), wert), id + ": Pflichtwert in Bytes ("
                            + wert.length() + ")");
                }
                // AK-61: alles, was stehen bleiben muss, steht unveraendert da
                int nr = 0;
                for (String s : BLEIBT) {
                    assertTrue(TICKET.contains(s), "Eintrag " + nr + " der Liste fehlt im Ticket");
                    assertTrue(aus.text().contains(s), id + ": Eintrag " + nr + " bleibt nicht stehen");
                    nr++;
                }
                // AK-42/AK-62: die Rueckuebersetzung ergibt den Text der Datei zeichengleich
                Rueckgabe rg = Dateien.zurueckuebersetzt(aus, r.mapping());
                gleich(d.text(), rg.text(), id + ": zeichengleich");
                assertEquals(0, rg.offen().size(), id);
                assertEquals(d.text(), new String(rg.bytes(), StandardCharsets.UTF_8), id + ": byte-gleich");
                messung.add(id + " | funde=" + funde.size() + " | handmarkiert=" + hand + " | ersetzt="
                        + a.ersetzt());
            }
        }
        DateiTestHilfe.schreibeMessung("t7-referenz-ticket-pdf.txt", messung);
    }

    /** Die Zahl je Fundtyp. */
    private static Map<String, Integer> nachTyp(List<Finding> funde) {
        Map<String, Integer> m = new TreeMap<>();
        for (Finding f : funde) {
            m.merge(f.type().name(), 1, Integer::sum);
        }
        return m;
    }

    @Test
    void ak63_dieUmbruchfassungVerliertFunde_G55_derBerichtNenntDieZeilenMitBindestrich() throws Exception {
        Function<String, List<Finding>> scanner = DateiTestHilfe.standard();
        List<Finding> vorher = scanner.apply(String.join("\n", ReferenzTicketPdf.erwartetZeilen()));
        GeladeneDatei d = laden(wurzel.resolve("umbruch"), "u.pdf", ReferenzTicketPdf.umbruch());
        List<String> zeilen = new ArrayList<>();
        for (String z : d.text().split("\n")) {
            if (!z.isBlank()) {
                zeilen.add(z.strip()); // der Umbruch laesst Leerraum an den Raendern der Stuecke stehen
            }
        }
        gleich(ReferenzTicketPdf.erwartetUmbruch(), zeilen, "die Zeilen der Umbruchfassung");
        List<Finding> nachher = scanner.apply(d.text());

        Map<String, Integer> soll = nachTyp(vorher);
        Map<String, Integer> ist = nachTyp(nachher);
        Map<String, Integer> verloren = new TreeMap<>();
        for (Map.Entry<String, Integer> e : soll.entrySet()) {
            int fehlt = e.getValue() - ist.getOrDefault(e.getKey(), 0);
            if (fehlt > 0) {
                verloren.put(e.getKey(), fehlt);
            }
        }
        DateiTestHilfe.schreibeMessung("t7-referenz-ticket-umbruch.txt", List.of("eingefuegt " + soll,
                "Umbruch " + ist, "verloren " + verloren));
        // der Umbruch mitten in Pfad, Adresse und nach Bindestrich verliert Funde (Grenze G-55, kein Anspruch)
        assertFalse(verloren.isEmpty(), "der Umbruch kostet Funde: " + soll + " gegen " + ist);
        assertEquals(VERLOREN, verloren, "Zahl und Typen der verlorenen Funde");
        // der Bericht nennt die Zahl der Zeilen mit Bindestrich am Ende (D-5)
        long erwartet = ReferenzTicketPdf.erwartetUmbruch().stream()
                .filter(z -> z.endsWith("-") || z.endsWith("\u2010") || z.endsWith("\u2011")
                        || z.endsWith("\u00AD")).count();
        // gemessen: die Stuecke zu 60 Zeichen enden bei diesem Ticket nie auf einem Bindestrich (Zahl 0 im Bericht)
        assertEquals((int) erwartet, d.bericht().pdf().orElseThrow().zeilenMitTrennstrich());
        // dass der Bericht die Zahl wirklich zaehlt, zeigt die Pruefdatei mit Trennstrichen am Zeilenende
        GeladeneDatei trennung = laden(wurzel.resolve("trennung"), "t.pdf", PdfBerichtDateien.silbentrennung());
        assertTrue(trennung.bericht().pdf().orElseThrow().zeilenMitTrennstrich() > 0);
    }

    /** Gemessen in T-7 (Tabelle Typ zu Zahl): die Funde, die der Umbruch nach 60 Zeichen verloren gehen laesst. */
    private static final Map<String, Integer> VERLOREN = new TreeMap<>(Map.of("TELEFON", 1));
}
