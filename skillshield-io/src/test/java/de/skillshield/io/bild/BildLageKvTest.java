package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.bild.BildGueteLauf.Ausgang;
import de.skillshield.io.bild.BildGueteLauf.Produkt;
import de.skillshield.io.bild.GuetemessungAuswertung.Lage;
import de.skillshield.io.bild.PruefbildMaler.Farben;
import de.skillshield.io.bild.PruefbildMaler.Format;
import de.skillshield.io.bild.PruefbildMaler.Parameter;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * [T] Die Lage "KV-Kontextwort am Zeilenende" an eigenen Bildern (datei-import-screenshots T-13, N-146 Nr. 3; N-28,
 * N-45 Nr. 3): Steht ein KV-Kontextwort ({@code IK:}, {@code LANR:}, {@code KVNR:}, {@code BSNR:}) am Ende einer Zeile,
 * liest der Kern eine kurze Angabe der Folgezeile als KV-Fund: Eine Telefonangabe mit Beschriftung wird zum KV-Fund
 * statt zum Telefon (Typabweichung), eine Telefonnummer ohne Beschriftung oder eine Change-Nummer wird zum Fund,
 * obwohl der Kern ohne Kontextwort keinen Fund liefert (Fehlalarm). Die Bilder sind eigene Bilder dieser Klasse (der
 * Pruefstand bleibt unveraendert) in drei Gruppen: {@code zeilenende} (Zeilen mit Kontextwort am Ende), {@code tabelle}
 * (Tabellenansicht, Angabe in der Folgezeile) und {@code spalten} (Kontextwort und Angabe in einer Zeile der Tabelle,
 * nicht die Lage, als Vergleich). Gezaehlt wird getrennt fuer den Soll-Text (so steht der Text in einer Textdatei: die
 * Lage des Kerns, gewollt) und fuer den vom Produkt gelesenen Text: Kontextwoerter, Kontextwoerter am Zeilenende,
 * Typabweichungen, Fehlalarme, richtig ersetzt, gelesen ohne Fund. Der Kern wird nicht geaendert (N-28 Nr. 3); die
 * Zahlen sind ein Messwert, kein Pruefstand. Der Bericht {@code lage-kv.txt} unter {@code target/datei-messung/t13}
 * traegt nur Zahlen und Fallnamen.
 */
class BildLageKvTest {

    private static final String TELEFON = "TELEFON";
    private static final String IP = "IP";
    /** Eine erfundene Rufnummer nach der Projektregel (zur Laufzeit gebildet: keine Ziffernkette im Quelltext). */
    private static final String RUFNUMMER = BildTestwerte.telefon(0);
    private static final String MIT_BESCHRIFTUNG = "Telefon: " + RUFNUMMER;
    private static final String ADRESSE = "192.0.2.7";
    private static final String CHANGE = "CHG0012345";
    private static final String DANK = "Vielen Dank für die Rückmeldung.";
    private static final String PRAEFIX_ZEILENENDE = "zeilenende";
    private static final String PRAEFIX_TABELLE = "tabelle";
    private static final String PRAEFIX_SPALTEN = "spalten";
    private static final List<String> GRUPPEN = List.of(PRAEFIX_ZEILENENDE, PRAEFIX_TABELLE, PRAEFIX_SPALTEN);
    private static final int SCHRIFT = 13;

    /** Wie der Scanner mit der Angabe eines Falls umgeht. */
    private record Zaehlung(int kontextwoerter, int amZeilenende, int typabweichung, int fehlalarm, int ersetzt,
            int ohneFund, int nichtGelesen) {
        static final Zaehlung NULL = new Zaehlung(0, 0, 0, 0, 0, 0, 0);

        Zaehlung plus(Zaehlung o) {
            return new Zaehlung(kontextwoerter + o.kontextwoerter, amZeilenende + o.amZeilenende,
                    typabweichung + o.typabweichung, fehlalarm + o.fehlalarm, ersetzt + o.ersetzt,
                    ohneFund + o.ohneFund, nichtGelesen + o.nichtGelesen);
        }

        String text() {
            return "Kontextwoerter " + kontextwoerter + ", am Zeilenende " + amZeilenende + ", Typabweichungen "
                    + typabweichung + ", Fehlalarme " + fehlalarm + ", richtig ersetzt " + ersetzt
                    + ", gelesen ohne Fund " + ohneFund + ", nicht gelesen " + nichtGelesen;
        }
    }

    /**
     * Ein Fall.
     *
     * @param name die Kennung, beginnt mit dem Namen der Gruppe
     * @param wert die Angabe, deren Behandlung gezaehlt wird
     * @param typ der Typ, den der Scanner ohne Kontextwort liefert, oder {@code null} (dann kein Fund erwartet)
     * @param soll der Soll-Text
     * @param bild die Bytes des Bildes
     */
    private record Fall(String name, String wert, String typ, String soll, byte[] bild) {
        String gruppe() {
            return GRUPPEN.stream().filter(name::startsWith).findFirst().orElseThrow();
        }
    }

    private static final Parameter PARAMETER = Parameter.von("Dialog", SCHRIFT, Farben.DUNKEL_AUF_HELL, Format.PNG);

    private static Fall zeilen(String name, String kontext, String folgezeile, String wert, String typ) {
        List<String> z = List.of(kontext, folgezeile, DANK);
        return new Fall(name, wert, typ, String.join("\n", z), PruefbildMaler.zeichne(z, PARAMETER).bytes());
    }

    private static Fall tabelle(String name, String kontext, String folgezeile, String wert, String typ) {
        List<String[]> paare = List.of(new String[] {kontext, null}, new String[] {folgezeile, null},
                new String[] {DANK, null});
        return new Fall(name, wert, typ, String.join("\n", BildFehlalarmKorpus.soll(paare)),
                PruefbildMaler.zeichneTabelle(paare, PARAMETER).bytes());
    }

    private static Fall spalten(String name, String kontext, String wert, String typ) {
        List<String[]> paare = List.of(new String[] {kontext, wert}, new String[] {"Status:", "Offen"},
                new String[] {DANK, null});
        return new Fall(name, wert, typ, String.join("\n", BildFehlalarmKorpus.soll(paare)),
                PruefbildMaler.zeichneTabelle(paare, PARAMETER).bytes());
    }

    private static List<Fall> faelle() {
        List<Fall> l = new ArrayList<>();
        l.add(zeilen("zeilenende-telefon-ik", "Rückfragen an die Abrechnung IK:", MIT_BESCHRIFTUNG, RUFNUMMER,
                TELEFON));
        l.add(zeilen("zeilenende-telefon-kvnr", "Zum Vorgang gehört KVNR:", MIT_BESCHRIFTUNG, RUFNUMMER, TELEFON));
        l.add(zeilen("zeilenende-nummer-ik", "Rückfragen an die Abrechnung IK:", RUFNUMMER, RUFNUMMER, null));
        l.add(zeilen("zeilenende-ip-lanr", "Der Dienst auf dem Rechner LANR:", ADRESSE, ADRESSE, IP));
        l.add(zeilen("zeilenende-ip-bsnr", "Betrifft die Betriebsstätte BSNR:", ADRESSE, ADRESSE, IP));
        l.add(zeilen("zeilenende-change-kvnr", "Zum Vorgang gehört KVNR:", CHANGE, CHANGE, null));
        l.add(zeilen("zeilenende-change-ik", "Betrifft die Einrichtung IK:", CHANGE, CHANGE, null));
        l.add(tabelle("tabelle-telefon-ik", "IK:", MIT_BESCHRIFTUNG, RUFNUMMER, TELEFON));
        l.add(tabelle("tabelle-ip-lanr", "LANR:", ADRESSE, ADRESSE, IP));
        l.add(tabelle("tabelle-change-bsnr", "BSNR:", CHANGE, CHANGE, null));
        l.add(spalten("spalten-telefon-ik", "IK:", MIT_BESCHRIFTUNG, TELEFON));
        l.add(spalten("spalten-ip-lanr", "LANR:", ADRESSE, IP));
        l.add(spalten("spalten-change-bsnr", "BSNR:", CHANGE, null));
        return l;
    }

    /** Zaehlt am Text: die Angabe des Falls und was der Scanner daraus macht. */
    private static Zaehlung zaehle(Fall f, String text, Function<String, List<Finding>> scanner) {
        List<Finding> funde = scanner.apply(text);
        Lage lage = GuetemessungAuswertung.lage(text, funde);
        int von = text.indexOf(f.wert());
        if (von < 0) {
            return new Zaehlung(lage.kontextwoerter(), lage.amZeilenende(), 0, 0, 0, 0, 1);
        }
        int bis = von + f.wert().length();
        List<Finding> darueber = funde.stream().filter(x -> x.start() < bis && x.end() > von).toList();
        int typabweichung = 0;
        int fehlalarm = 0;
        int ersetzt = 0;
        int ohneFund = 0;
        if (f.typ() == null) {
            fehlalarm = darueber.isEmpty() ? 0 : 1;
        } else if (darueber.isEmpty()) {
            ohneFund = 1;
        } else if (darueber.stream().anyMatch(x -> x.type().name().equals(f.typ()) && x.start() <= von
                && x.end() >= bis)) {
            ersetzt = 1;
        } else {
            typabweichung = 1;
        }
        return new Zaehlung(lage.kontextwoerter(), lage.amZeilenende(), typabweichung, fehlalarm, ersetzt, ohneFund,
                0);
    }

    @Test
    void lageKvAnEigenenBildern_zahlDerTypabweichungenUndFehlalarmeGetrenntAusgewiesen_N45Nr3() {
        EchteErkennung.voraussetzung();
        Function<String, List<Finding>> scanner = DateiTestHilfe.standard();
        Zaehlung[] soll = new Zaehlung[GRUPPEN.size()];
        Zaehlung[] ocr = new Zaehlung[GRUPPEN.size()];
        Arrays.fill(soll, Zaehlung.NULL);
        Arrays.fill(ocr, Zaehlung.NULL);
        List<Fall> faelle = faelle();
        List<String> bericht = new ArrayList<>();
        bericht.add("Lage KV-Kontextwort am Zeilenende an eigenen Bildern (kein Pruefstand), Faelle " + faelle.size());
        for (Fall f : faelle) {
            Produkt p = BildGueteLauf.lese(f.bild(), f.name());
            assertEquals(Ausgang.GELADEN, p.ausgang(), "Fall " + f.name() + ": vom Produkt geladen");
            String text = GuetemessungAuswertung.bereinigt(p.text());
            int g = GRUPPEN.indexOf(f.gruppe());
            Zaehlung s = zaehle(f, f.soll(), scanner);
            Zaehlung o = zaehle(f, text, scanner);
            soll[g] = soll[g].plus(s);
            ocr[g] = ocr[g].plus(o);
            bericht.add("  " + f.name() + ": Soll-Text: " + s.text() + "; gelesener Text: " + o.text());
        }
        for (int g = 0; g < GRUPPEN.size(); g++) {
            bericht.add("Gruppe " + GRUPPEN.get(g) + " zusammen, Soll-Text (Textdatei): " + soll[g].text());
            bericht.add("Gruppe " + GRUPPEN.get(g) + " zusammen, gelesener Text (Produkt): " + ocr[g].text());
        }
        BildGueteLauf.bericht("lage-kv.txt", bericht);
        assertTrue(Files.isRegularFile(BildGueteLauf.berichtPfad("lage-kv.txt")), "Bericht geschrieben");
        // Gegenprobe: Die Lage gibt es wirklich. Im Soll-Text mit Kontextwort am Zeilenende zeigt der Kern sie
        // (Typabweichung oder Fehlalarm); sonst wuerde diese Klasse nichts messen.
        assertTrue(soll[0].amZeilenende() > 0, "die Faelle haben ein Kontextwort am Zeilenende");
        assertTrue(soll[0].typabweichung() > 0, "Gegenprobe: der Kern zeigt eine Typabweichung im Soll-Text (N-28)");
        assertTrue(soll[0].fehlalarm() > 0, "Gegenprobe: der Kern zeigt einen Fehlalarm im Soll-Text (N-28)");
        assertTrue(ocr[0].kontextwoerter() > 0, "die Erkennung liest die Kontextwoerter");
    }

    @Test
    void jederFallHatEinBildUndDieAngabeGenauEinmalImSollText_beiKontextwortAmZeilenendeInDerFolgezeile() {
        for (Fall f : faelle()) {
            assertEquals(1, GuetemessungAuswertung.vorkommen(f.soll(), f.wert()), "Fall " + f.name() + ": Angabe");
            assertTrue(f.bild().length > 0, "Fall " + f.name() + ": Bild gezeichnet");
            String[] zeilen = f.soll().split("\n", -1);
            if (!f.gruppe().equals(PRAEFIX_SPALTEN)) {
                assertTrue(zeilen[1].endsWith(f.wert()), "Fall " + f.name() + ": Angabe in der Folgezeile");
                assertTrue(zeilen[0].endsWith(":"), "Fall " + f.name() + ": Kontextwort am Ende der ersten Zeile");
            }
        }
    }

    @Test
    void gegenprobe_ohneKontextwortAmZeilenendeHatDieAngabeKeineTypabweichungUndKeinenFehlalarm() {
        // dieselben Angaben ohne Kontextwort vor der Zeile: Telefon bleibt Telefon, IP bleibt IP, die Change-Nummer
        // und die Nummer ohne Beschriftung bleiben ohne Fund
        Function<String, List<Finding>> scanner = DateiTestHilfe.standard();
        String[][] faelle = {{MIT_BESCHRIFTUNG, RUFNUMMER, TELEFON}, {ADRESSE, ADRESSE, IP},
            {CHANGE, CHANGE, null}, {RUFNUMMER, RUFNUMMER, null}};
        for (String[] a : faelle) {
            String text = "Rückfragen an die Abrechnung\n" + a[0] + "\n" + DANK;
            Fall f = new Fall("ohne-kontext", a[1], a[2], text, new byte[0]);
            Zaehlung z = zaehle(f, text, scanner);
            assertEquals(0, z.typabweichung(), "ohne Kontextwort keine Typabweichung");
            assertEquals(0, z.fehlalarm(), "ohne Kontextwort kein Fehlalarm");
            assertEquals(a[2] == null ? 0 : 1, z.ersetzt(), "ohne Kontextwort wie erwartet erkannt");
        }
    }
}
