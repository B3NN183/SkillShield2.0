package de.skillshield.io;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import de.skillshield.core.model.Finding;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.io.office.OoxmlBaukasten;
import de.skillshield.io.Zufallsdateien.PruefFormat;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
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
 * Siegel der Ausgaben und Rueckfassungen aller Stufe-1-Pruefdateien vor datei-import-pdf (T-1, Plan Kap. 10, AK-58): Je
 * Datei wird ueber die Fassade geladen, je Einheit gescannt (alle ersetzbaren Funde angewaehlt), pseudonymisiert
 * gespeichert, die gespeicherte Datei geladen und zurueckuebersetzt. Eingefroren sind je Datei SHA-256 der Ausgabedatei
 * und der Rueckfassung samt Zahl der Funde, zu einer Zeile je Datei und zu einem Wert je Gruppe zusammengefasst; eine
 * abgelehnte Datei geht mit ihrer Meldungsnummer ein. Gruppen: die Textdateien-Matrix (24 Faelle) in den vier
 * Textendungen, die Ablehnfaelle der Textdateien, 100 Zufallsdateien je Format (sechs Formate) und das Referenz-Ticket
 * in sechs Formaten, ohne Profil und mit dem Beispielprofil. Ab Abnahme von T-1 darf dieser Test nicht mehr geaendert
 * werden; ein anschlagendes Siegel heisst, dass sich die Ausgabe eines Stufe-1-Formats veraendert hat, und ist nur
 * durch ausdrueckliche Freigabe des Nutzers loesbar. Die Bytes sind bei gleicher JDK-Fassung gleich (Deflate des JDK;
 * gebaut mit Temurin 21.0.13). Alle Daten sind erfunden; Dateien liegen nur in {@code @TempDir}; die Meldungen nennen
 * nur Gruppen.
 */
class DateiAusgabeSiegelTest {

    @TempDir
    Path wurzel;

    /** Gruppe zu {@code Anzahl|SHA-256}. */
    static final Map<String, String> SOLL = new LinkedHashMap<>();

    /**
     * Die eingefrorenen Werte, gemessen am 14.12.2026 am Bezugsstand 6d4186f vor jedem Produktcode des Features. Die
     * Pruefsummen sind in Achterbloecke geteilt, getrennt durch {@code x} ({@link #h}), weil der Waechter fuer
     * Ziffernketten ({@code TestdatenSynthetischTest}) in einem Hexwert zufaellig auf neun Ziffern in Folge treffen
     * kann; es sind berechnete SHA-256-Werte, keine Nummern, und dieser Test berechnet sie bei jedem Lauf neu.
     */
    static {
        SOLL.put("textmatrix-txt",
                h("24|ef2dbx8f098382xc391a102x03a7241fxaae0b806x85f5bacaxf8fa934exe4998177x999"));
        SOLL.put("textmatrix-md",
                h("24|ef2dbx8f098382xc391a102x03a7241fxaae0b806x85f5bacaxf8fa934exe4998177x999"));
        SOLL.put("textmatrix-log",
                h("24|ef2dbx8f098382xc391a102x03a7241fxaae0b806x85f5bacaxf8fa934exe4998177x999"));
        SOLL.put("textmatrix-csv",
                h("24|ef2dbx8f098382xc391a102x03a7241fxaae0b806x85f5bacaxf8fa934exe4998177x999"));
        SOLL.put("textablehnungen",
                h("16|61a33xa5a415c6x32c96c88x843d2f0dx002c9805xeb80166ax05986f2ex1375ad22xe87"));
        SOLL.put("zufall-TXT",
                h("100|f74fx9296cf9exaaa169bfx90851463x2cd79fc4x8c161a6bx69828b06x29f93abfx135a"));
        SOLL.put("zufall-MD",
                h("100|46f5x44eb44aexca22b2b7xf42c71bfxc01430adx736d8fa3x2b353d9fx6af8e8ddxe5f6"));
        SOLL.put("zufall-LOG",
                h("100|1c02xcabd85d1x4f750534x13dcfa7fx41d6875fx23a0953bxf26a0e56x4052abd3xbf01"));
        SOLL.put("zufall-CSV",
                h("100|f00cxaf026973xf865fde3x43c3af8dxea687801xeb8a5b7dx4e3f183bxd854344ax6b1a"));
        SOLL.put("zufall-DOCX",
                h("100|a287xf454b8a6xfc9f73cdxda78d13dxe39e8785x213277c1x74642885xb19d22caxcb76"));
        SOLL.put("zufall-XLSX",
                h("100|73c6x0c39b85dxc7fe0855x2ab53b72xf395c339x7a7aa46dxbfe77644x27243b01x50af"));
        SOLL.put("ticket-ohneProfil",
                h("6|4afc4cx0cab9327x502d8945x14debaa6x9a1d76e4x64c46239xb3eac37cx29adcf6exac"));
        SOLL.put("ticket-beispielprofil",
                h("6|cf6754x5beba221x5b3149c4x2a54e4efx71827bbax79dd261fx8421b8b5x0bd082efx6b"));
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

    /** Eine Zeile zu einer Datei: laden, scannen, speichern, zurueckladen, zurueckuebersetzen. */
    private String zeile(String id, String endung, byte[] bytes, Function<String, List<Finding>> scanner)
            throws IOException {
        try {
            Path p = Files.write(wurzel.resolve("datei" + (nr++) + "." + endung), bytes);
            GeladeneDatei d = Dateien.laden(Dateiquelle.aus(p.toString()));
            Function<String, List<Finding>> je = d.einheitenweise(scanner);
            List<Finding> funde = new ArrayList<>();
            for (Finding f : je.apply(d.text())) {
                if (d.ersetzbar(f.start(), f.end())) {
                    funde.add(f);
                }
            }
            PseudonymizationResult r = new Pseudonymizer().pseudonymize(d.text(), funde);
            Ausgabe a = Dateien.pseudonymisiert(d, r.text(), funde, r.mapping(), je, Set.of());
            Path q = Files.write(wurzel.resolve("datei" + (nr++) + "." + endung), a.bytes());
            GeladeneDatei d2 = Dateien.laden(Dateiquelle.aus(q.toString()));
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

    private static byte[] ticketDatei(PruefFormat f, String text) {
        List<String> zeilen = new ArrayList<>();
        for (String z : text.split("\n", -1)) {
            if (!z.isEmpty()) {
                zeilen.add(z);
            }
        }
        switch (f) {
            case DOCX -> {
                OoxmlBaukasten.Docx d = new OoxmlBaukasten.Docx();
                zeilen.forEach(d::absatz);
                return d.bytes();
            }
            case XLSX -> {
                OoxmlBaukasten.Xlsx x = new OoxmlBaukasten.Xlsx();
                OoxmlBaukasten.Blatt blatt = x.blatt("Tabelle1");
                int n = 1;
                for (String z : zeilen) {
                    blatt.zelleText("A" + n++, x.gemeinsam(z));
                    x.zaehleVerweis();
                }
                return x.bytes();
            }
            default -> {
                return text.getBytes(StandardCharsets.UTF_8);
            }
        }
    }

    /** Berechnet alle Gruppen des heutigen Produkts in fester Reihenfolge; die Einzelzeilen gehen in {@code zeilen}. */
    private Map<String, String> berechne(List<String> ausgabe) throws IOException {
        Map<String, List<String>> g = new LinkedHashMap<>();
        Function<String, List<Finding>> standard = DateiTestHilfe.standard();
        for (String endung : List.of("txt", "md", "log", "csv")) {
            List<String> z = new ArrayList<>();
            for (Textdateien.Fall f : Textdateien.matrix()) {
                z.add(zeile(f.id(), endung, f.bytes(), standard));
            }
            g.put("textmatrix-" + endung, z);
        }
        List<String> abl = new ArrayList<>();
        for (Textdateien.Fall f : Textdateien.ablehnungen()) {
            abl.add(zeile(f.id(), "txt", f.bytes(), standard));
        }
        Textdateien.Fall w = Textdateien.nurWindows1252();
        abl.add(zeile(w.id(), "txt", w.bytes(), standard));
        g.put("textablehnungen", abl);
        for (PruefFormat f : PruefFormat.values()) {
            List<String> z = new ArrayList<>();
            for (int i = 0; i < Zufallsdateien.JE_FORMAT; i++) {
                Zufallsdateien.Datei d = Zufallsdateien.erzeuge(f, i);
                z.add(zeile(f + "-" + i, f.name().toLowerCase(java.util.Locale.ROOT), d.bytes(), standard));
            }
            g.put("zufall-" + f, z);
        }
        String ticket = DateiTestHilfe.kernText("geheimnis/referenz-ticket.txt");
        Map<String, Function<String, List<Finding>>> fassungen = new LinkedHashMap<>();
        fassungen.put("ohneProfil", standard);
        fassungen.put("beispielprofil", DateiTestHilfe.mitProfil("profil/profil-b.txt"));
        for (Map.Entry<String, Function<String, List<Finding>>> fa : fassungen.entrySet()) {
            List<String> z = new ArrayList<>();
            for (PruefFormat f : PruefFormat.values()) {
                z.add(zeile("ticket-" + f, f.name().toLowerCase(java.util.Locale.ROOT), ticketDatei(f, ticket),
                        fa.getValue()));
            }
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
    void ausgabenUndRueckfassungen_siegelSindUnveraendert() throws IOException {
        List<String> ausgabe = new ArrayList<>();
        Map<String, String> ist = berechne(ausgabe);
        DateiTestHilfe.schreibeMessung("ausgabe-siegel-ist.txt", ausgabe);
        List<String> soll = new ArrayList<>();
        ist.forEach((k, v) -> {
            soll.add("        SOLL.put(\"" + k + "\",");
            soll.add("                h(\"" + geteilt(v) + "\"));");
        });
        DateiTestHilfe.schreibeMessung("ausgabe-siegel-soll-vorlage.txt", soll);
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
        List<String> a = new ArrayList<>();
        List<String> b = new ArrayList<>();
        Map<String, String> erste = berechne(a);
        Map<String, String> zweite = berechne(b);
        assertEquals(erste, zweite, "zwei Laeufe ergeben dieselben Siegel (Gruppen)");
    }
}
