package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.reidentify.Reidentifier;
import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.Zufallsdateien;
import de.skillshield.io.export.Ersetzungsplan;
import de.skillshield.io.export.Restsuche;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Roundtrip der {@code .xlsx} (datei-import-stufe1 T-6; AK-62, AK-33, AK-61, AK-57, AK-46, G-5, G-7): laden, je Einheit
 * scannen, pseudonymisiert speichern, die gespeicherte Datei zurueckuebersetzen, speichern. Die Einheitentexte sind
 * gleich dem Original, die geprueften Teile XML-gleich, mit den benannten Ausnahmen: entfernte Eigenschaften (G-5) und
 * das hinzugefuegte Leerraum-Kennzeichen (G-7). Der Test laeuft fuer 100 Zufallsdateien (fester Seed) und eine
 * {@code .xlsx} aus dem Referenz-Ticket; die gespeicherten Dateien liest ein vom Produkt unabhaengiger Leser (JDK-DOM,
 * AK-57). Messwerte stehen in {@code target/datei-messung}. Alle Daten sind erfunden.
 */
class ExcelRoundtripTest {

    private static final String LEERRAUM = " http://www.w3.org/XML/1998/namespace|xml:space=preserve";

    private static List<Finding> funde(Auszug a, Function<String, List<Finding>> scanner) {
        List<Finding> gut = new ArrayList<>();
        int pos = 0;
        for (Einheit e : a.einheiten()) {
            for (Finding f : scanner.apply(e.text())) {
                Finding g = new Finding(f.type(), f.originalValue(), f.start() + pos, f.end() + pos, f.confidence(),
                        f.source());
                assertTrue(a.ersetzbar(g.start(), g.end()), "ohne Trennstellen ist jeder Fund ersetzbar");
                gut.add(g);
            }
            pos += e.text().length() + 1;
        }
        return gut;
    }

    private record Ergebnis(byte[] pseudo, byte[] zurueck, int funde, String urtext) {
    }

    private static Ergebnis durchlauf(byte[] xlsx, Function<String, List<Finding>> scanner) throws Exception {
        Auszug a = ExcelTestHilfe.auszug(xlsx);
        assertEquals(0, Restsuche.pruefen(a.resttexte(), a.resttexteNurGanz(), scanner, Set.of(), Set.of())
                .sperrend());
        List<Finding> f = funde(a, scanner);
        PseudonymizationResult r = new Pseudonymizer().pseudonymize(a.text(), f);
        byte[] pseudo = a.schreiben(Ersetzungsplan.ausAuswahl(a.text(), f, r.mapping(), r.text()), r.text());
        Auszug b = ExcelTestHilfe.auszug(pseudo);
        assertEquals(r.text(), b.text(), "AK-49: Einheitentexte der Ausgabe gleich Bereich 3");
        assertEquals(r.text(), ExcelTestHilfe.textUnabhaengig(pseudo), "AK-57: ein unabhaengiger Leser sieht dasselbe");
        String erwartet = new Reidentifier().restore(b.text(), r.mapping()).text();
        byte[] zurueck = b.schreiben(Ersetzungsplan.ausPlatzhaltern(b.text(), r.mapping()), erwartet);
        return new Ergebnis(pseudo, zurueck, f.size(), a.text());
    }

    private static void xmlGleich(byte[] original, byte[] zurueck, String id) {
        Map<String, byte[]> vorher = WordTestHilfe.teileMitJdk(original);
        Map<String, byte[]> nachher = WordTestHilfe.teileMitJdk(zurueck);
        assertEquals(List.copyOf(vorher.keySet()), List.copyOf(nachher.keySet()), id + " Teile");
        for (String name : vorher.keySet()) {
            if (name.startsWith("docProps/")) {
                continue;
            }
            assertEquals(OfficeTestHilfe.kanon(vorher.get(name)).replace(LEERRAUM, ""),
                    OfficeTestHilfe.kanon(nachher.get(name)).replace(LEERRAUM, ""), id + " " + name);
        }
    }

    @Test
    void hundertZufallsdateienKommenGleichZurueck() throws Exception {
        int dateien = 0;
        int funde = 0;
        int einheiten = 0;
        for (int i = 0; i < Zufallsdateien.JE_FORMAT; i++) {
            Zufallsdateien.Datei d = Zufallsdateien.erzeuge(Zufallsdateien.PruefFormat.XLSX, i);
            Ergebnis e = durchlauf(d.bytes(), DateiTestHilfe.standard());
            assertEquals(e.urtext(), ExcelTestHilfe.text(e.zurueck()), d.toString());
            assertEquals(String.join("\n", d.einheiten().stream().filter(x -> !x.isEmpty()).toList()),
                    ExcelTestHilfe.text(e.zurueck()), d.toString());
            xmlGleich(d.bytes(), e.zurueck(), d.toString());
            Map<String, byte[]> teile = WordTestHilfe.teileMitJdk(e.pseudo());
            Map<String, byte[]> original = WordTestHilfe.teileMitJdk(d.bytes());
            assertEquals(ExcelTestHilfe.sstAttribut(d.bytes(), "count"),
                    ExcelTestHilfe.sstAttribut(e.pseudo(), "count"));
            assertEquals(ExcelTestHilfe.sstAttribut(d.bytes(), "uniqueCount"),
                    ExcelTestHilfe.sstAttribut(e.pseudo(), "uniqueCount"));
            assertEquals(ExcelTestHilfe.gemeinsam(original.get("xl/sharedStrings.xml")).size(),
                    ExcelTestHilfe.gemeinsam(teile.get("xl/sharedStrings.xml")).size(), d.toString());
            dateien++;
            funde += e.funde();
            einheiten += d.einheiten().size();
        }
        assertEquals(Zufallsdateien.JE_FORMAT, dateien);
        assertTrue(funde > 100, "die Zufallsdateien enthalten Funde: " + funde);
        DateiTestHilfe.schreibeMessung("t6-roundtrip-excel.txt", List.of("zufalls-xlsx=" + dateien + " einheiten="
                + einheiten + " funde=" + funde));
    }

    @Test
    void jederPseudonymisierteTextHatKeinenFundMehr() throws Exception {
        for (int i = 0; i < 30; i++) {
            Zufallsdateien.Datei d = Zufallsdateien.erzeuge(Zufallsdateien.PruefFormat.XLSX, i);
            Ergebnis e = durchlauf(d.bytes(), DateiTestHilfe.standard());
            assertEquals(0, funde(ExcelTestHilfe.auszug(e.pseudo()), DateiTestHilfe.standard()).size(), d.toString());
        }
    }

    @Test
    void dasReferenzTicketAlsXlsxKommtGleichZurueck_eineZeichenfolgeJeZeile() throws Exception {
        String ticket = DateiTestHilfe.kernText("geheimnis/referenz-ticket.txt");
        OoxmlBaukasten.Xlsx x = new OoxmlBaukasten.Xlsx();
        OoxmlBaukasten.Blatt blatt = x.blatt("Ticket");
        int zeile = 1;
        for (String text : ticket.split("\n", -1)) {
            if (!text.isEmpty()) {
                blatt.zelleText("A" + zeile++, x.gemeinsam(text));
                x.zaehleVerweis();
            }
        }
        byte[] bytes = x.bytes();

        for (Function<String, List<Finding>> scanner : List.of(DateiTestHilfe.standard(),
                DateiTestHilfe.mitProfil("profil/profil-a.txt"))) {
            Ergebnis e = durchlauf(bytes, scanner);

            assertEquals(ExcelTestHilfe.text(bytes), ExcelTestHilfe.text(e.zurueck()));
            assertTrue(e.funde() > 5, "das Ticket enthaelt Funde");
            xmlGleich(bytes, e.zurueck(), "Referenz-Ticket");
            for (Finding f : funde(ExcelTestHilfe.auszug(bytes), scanner)) {
                assertFalse(ExcelTestHilfe.text(e.pseudo()).contains(f.originalValue()), f.type().name());
            }
        }
    }

    @Test
    void gleicheWerteInVerschiedenenBlaettern_gleichePlatzhalter() throws Exception {
        OoxmlBaukasten.Xlsx x = new OoxmlBaukasten.Xlsx();
        x.blatt("Eins").zelleInline("A1", "Mail a@example.org");
        x.blatt("Zwei").zelleErgebnis("A1", "und a@example.org noch").zelleInline("B1", "a@example.org");
        byte[] bytes = x.bytes();

        Ergebnis e = durchlauf(bytes, DateiTestHilfe.standard());

        assertEquals("Mail [[EMAIL_1]]\nund [[EMAIL_1]] noch\n[[EMAIL_1]]", ExcelTestHilfe.text(e.pseudo()));
        assertEquals(ExcelTestHilfe.text(bytes), ExcelTestHilfe.text(e.zurueck()));
    }

    // ------------------------------------------------------------------ OF-10: Zeichengrenze je Zelle

    @Test
    void eineZelleDarfNachDemErsetzenHoechstens32767ZeichenHaben() throws Exception {
        String fuell = "x".repeat(Auszug.MAX_ZELLE - 13);
        OoxmlBaukasten.Xlsx x = new OoxmlBaukasten.Xlsx();
        x.blatt("Tabelle1").zelleInline("A1", "a@example.org " + fuell.substring(1));
        Auszug a = ExcelTestHilfe.auszug(x.bytes());
        List<Finding> f = List.of(Finding.manual(de.skillshield.core.model.FindingType.EMAIL, "a@example.org", 0, 13));
        PseudonymizationResult r = new Pseudonymizer().pseudonymize(a.text(), f);

        // 13 Zeichen werden durch "[[EMAIL_1]]" (11 Zeichen) ersetzt: kuerzer, passt
        byte[] aus = a.schreiben(Ersetzungsplan.ausAuswahl(a.text(), f, r.mapping(), r.text()), r.text());
        assertEquals(r.text(), ExcelTestHilfe.text(aus));

        // ein langer Platzhalter dagegen laesst die Zelle ueber die Grenze wachsen: nichts wird gespeichert
        String lang = "x".repeat(Auszug.MAX_ZELLE - 5) + "a@b.de";
        OoxmlBaukasten.Xlsx y = new OoxmlBaukasten.Xlsx();
        y.blatt("Tabelle1").zelleInline("A1", lang);
        Auszug b = ExcelTestHilfe.auszug(y.bytes());
        List<Finding> g = List.of(Finding.manual(de.skillshield.core.model.FindingType.EMAIL, "a@b.de",
                lang.length() - 6, lang.length()));
        PseudonymizationResult s = new Pseudonymizer().pseudonymize(b.text(), g);
        assertTrue(s.text().length() > Auszug.MAX_ZELLE);

        DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> b.schreiben(Ersetzungsplan.ausAuswahl(b.text(), g,
                s.mapping(), s.text()), s.text()));
        assertEquals(Ablehnung.NICHT_GESPEICHERT, e.grund());
    }

    @Test
    void genau32767ZeichenSindErlaubt() throws Exception {
        OoxmlBaukasten.Xlsx x = new OoxmlBaukasten.Xlsx();
        x.blatt("Tabelle1").zelleInline("A1", "y".repeat(Auszug.MAX_ZELLE));
        Auszug a = ExcelTestHilfe.auszug(x.bytes());

        assertEquals(Auszug.MAX_ZELLE, a.text().length());
        assertEquals(a.text(), ExcelTestHilfe.text(a.schreiben(List.of(), a.text())));
    }

    @Test
    void dieGrenzeJeZelleGiltNichtFuerWord() throws Exception {
        byte[] docx = new OoxmlBaukasten.Docx().absatz("z".repeat(Auszug.MAX_ZELLE + 10)).bytes();
        Auszug a = WordTestHilfe.auszug(docx);

        assertEquals(Auszug.MAX_ZELLE + 10, WordTestHilfe.text(a.schreiben(List.of(), a.text())).length());
    }
}
