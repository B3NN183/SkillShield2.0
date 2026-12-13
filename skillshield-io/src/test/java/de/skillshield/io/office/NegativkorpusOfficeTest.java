package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.GeladeneDatei;
import de.skillshield.io.Zufallsdateien.PruefFormat;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Die Negativkorpora als Office-Dateien (datei-import-stufe1 T-7; AK-79): Jeder Satz der vorhandenen Negativkorpora
 * (dieselben Dateien wie in {@code DateiStandSiegelTest}) steht einmal als Absatz in einer {@code .docx} und einmal als
 * Zelle in einer {@code .xlsx}; die Fundzahl je Satz ist dieselbe wie beim eingefuegten Satz, also 0 Fehlalarme dort,
 * wo es beim Einfuegen 0 sind (ohne Profil, Profil A, Profil B). Saetze mit Steuerzeichen oder Randleerraum, die ein
 * Absatz nicht unveraendert tragen kann, kommen nicht in die Dateien; ihre Zahl steht im Bericht. Alle Daten sind
 * erfunden.
 */
class NegativkorpusOfficeTest {

    @TempDir
    Path wurzel;

    /** Dieselben Korpora wie {@code DateiStandSiegelTest.KORPORA} (Siegel aus T-1). */
    private static final List<String> KORPORA = List.of("begriffe/begriffe-negativkorpus.txt",
            "geheimnis/negativkorpus.txt", "geheimnis/verbindung-stichprobe.txt", "geheimnis/wortliste.txt",
            "name/holdout.txt", "name/negativkorpus.txt", "name/ticketkorpus.txt", "name/wortliste.txt",
            "oracle/negativkorpus.txt", "profil/negativkorpus.txt", "server/negativkorpus.txt",
            "telefon/negativkorpus.txt");

    /** Zeilentrenner U+2028 und Absatztrenner U+2029 (als Codepunkt): ein Absatz traegt sie nicht unveraendert. */
    private static final char ZEILENTRENNER = (char) 0x2028;
    private static final char ABSATZTRENNER = (char) 0x2029;
    private static final char DEL = (char) 0x7F;

    private static boolean tragbar(String satz) {
        if (satz.isEmpty() || !satz.equals(satz.strip()) || satz.length() > 5000) {
            return false;
        }
        for (int i = 0; i < satz.length(); i++) {
            char c = satz.charAt(i);
            if (c < ' ' || c == DEL || c == ZEILENTRENNER || c == ABSATZTRENNER || Character.isSurrogate(c)) {
                return false;
            }
        }
        return true;
    }

    private static int[] anfaenge(String text) {
        List<Integer> a = new ArrayList<>();
        a.add(0);
        for (int i = text.indexOf('\n'); i >= 0; i = text.indexOf('\n', i + 1)) {
            a.add(i + 1);
        }
        return a.stream().mapToInt(Integer::intValue).toArray();
    }

    private static int zeileVon(int[] anfaenge, int pos) {
        int z = 0;
        while (z + 1 < anfaenge.length && anfaenge[z + 1] <= pos) {
            z++;
        }
        return z;
    }

    @Test
    void jederSatzDerNegativkorporaLiefertAlsAbsatzUndAlsZelleDieFundzahlDesEingefuegtenSatzes() throws Exception {
        Map<String, Function<String, List<Finding>>> fassungen = new java.util.LinkedHashMap<>();
        fassungen.put("standard", DateiTestHilfe.standard());
        fassungen.put("profilA", DateiTestHilfe.mitProfil("profil/profil-a.txt"));
        fassungen.put("profilB", DateiTestHilfe.mitProfil("profil/profil-b.txt"));
        List<String> messung = new ArrayList<>();
        int saetzeGesamt = 0;
        int ausgeschlossen = 0;
        int mitFund = 0;
        for (String korpus : KORPORA) {
            List<String> saetze = new ArrayList<>();
            for (String s : DateiTestHilfe.saetze(korpus)) {
                if (tragbar(s)) {
                    saetze.add(s);
                } else if (!s.isBlank()) {
                    ausgeschlossen++;
                }
            }
            assertTrue(saetze.size() > 50, korpus);
            String text = String.join("\n", saetze);
            for (PruefFormat f : List.of(PruefFormat.DOCX, PruefFormat.XLSX)) {
                GeladeneDatei d = GesamtHilfe.laden(wurzel, korpus.replace('/', '-') + "-" + f, f,
                        GesamtHilfe.datei(f, text));
                assertEquals(text, d.text(), korpus + " " + f + ": jede Einheit ist ein Satz");
                int[] anf = anfaenge(d.text());
                for (Map.Entry<String, Function<String, List<Finding>>> fassung : fassungen.entrySet()) {
                    Function<String, List<Finding>> scanner = fassung.getValue();
                    int[] jeZeile = new int[saetze.size()];
                    for (Finding x : d.einheitenweise(scanner).apply(d.text())) {
                        jeZeile[zeileVon(anf, x.start())]++;
                    }
                    int summe = 0;
                    for (int i = 0; i < saetze.size(); i++) {
                        int eingefuegt = scanner.apply(saetze.get(i)).size();
                        assertEquals(eingefuegt, jeZeile[i], korpus + " " + f + " " + fassung.getKey() + " Satz " + i);
                        summe += eingefuegt;
                    }
                    if (f == PruefFormat.DOCX) {
                        saetzeGesamt += saetze.size();
                        mitFund += summe;
                    }
                    messung.add(korpus + " | " + f + " | " + fassung.getKey() + " | saetze=" + saetze.size()
                            + " | funde=" + summe);
                }
            }
        }
        messung.add(0, "korpora=" + KORPORA.size() + " saetzeJeFassungSumme=" + saetzeGesamt + " ausgeschlossen="
                + ausgeschlossen + " fundeSummeDocx=" + mitFund);
        DateiTestHilfe.schreibeMessung("t7-negativkorpus-office.txt", messung);
    }
}
