package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.bild.BildGueteLauf.Ausgang;
import de.skillshield.io.bild.BildGueteLauf.Produkt;
import de.skillshield.io.bild.GuetemessungLauf.Ergebnis;
import de.skillshield.io.bild.GuetemessungLauf.Umfang;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * [T] Fehlalarme am Bildkorpus mit dem Produkt (datei-import-screenshots T-13, N-146 Nr. 2; AK-69, AK-70): Funde je
 * 1.000 Woerter und Ablehnungen M-26 im Fehlalarmkorpus (48 Bilder ohne schuetzenswerten Wert), die Liste "muss
 * stehen bleiben", dazu getrennt ausgewiesen die Lage "KV-Kontextwort am Zeilenende" (N-32 Nr. 3, N-45 Nr. 3) und die
 * Ablehnungen von JPEG-Dateien durch das Produkt (JFIF-Regel, N-63 Nr. 4). Jeder Fund im Fehlalarmkorpus ist ein Halt
 * (N-146 Nr. 14: in T-5 waren es 0). Der Bericht {@code fehlalarm-<umfang>.txt} unter {@code target/datei-messung/t13}
 * traegt nur Zahlen. Die volle Messung laeuft mit {@code -Dskillshield.guete.voll=true}.
 */
class BildFehlalarmTest {

    private static final double MAX_FUNDE_JE_1000 = 1.0;
    private static final int MAX_ABLEHNUNGEN_M26 = 5;
    private static final int MIN_BILDER_VOLL = 40;
    private static final int MIN_WOERTER_VOLL = 3_000;
    private static final String ZEILE_MIT_FUND = "Der Server 192.0.2.7 meldet ein Zertifikat";

    @BeforeAll
    static void voraussetzung() {
        EchteErkennung.voraussetzung();
    }

    private static Ergebnis messung() {
        return BildGueteLauf.messe(BildGueteLauf.umfang());
    }

    private static long ablehnungenJpeg() {
        return BildGueteLauf.zahl(Ausgang.M7_JPEG);
    }

    @Test
    void fehlalarme_imFehlalarmkorpus_sindNull_undDieAblehnungenM26SindWenige_AK69() throws Exception {
        Ergebnis r = messung();
        List<String> z = new ArrayList<>();
        z.add("Fehlalarme mit dem Produkt, Umfang " + r.umfang() + " (T-5: 0 Funde in 4361 Woertern, 0 M-26)");
        z.add("Bilder " + (int) r.wert("fa.bilder") + ", Woerter " + (int) r.wert("fa.woerter") + ", Zeichen "
                + (int) r.wert("fa.zeichenZeilenlaengen") + " (Summe der Zeilenlaengen), Funde "
                + (int) r.wert("fa.funde") + ", Funde je 1000 Woerter "
                + String.format(Locale.ROOT, "%.2f", r.wert("fa.je1000")) + ", Ablehnung M-26 "
                + (int) r.wert("fa.ablehnungM26") + ", M-3 " + (int) r.wert("fa.ablehnungM3"));
        z.add("Lage KV-Kontextwort am Zeilenende im Fehlalarmkorpus (getrennt): Kontextwoerter "
                + (int) r.wert("lage.fehlalarm.kontextwoerter") + ", am Zeilenende "
                + (int) r.wert("lage.fehlalarm.zeilenende") + ", direkte Folgezeile mit Fund "
                + (int) r.wert("lage.fehlalarm.folgezeileFund") + ", naechste nicht leere Folgezeile mit Fund "
                + (int) r.wert("lage.fehlalarm.folgezeileNichtLeerFund"));
        z.add("JPEG-Dateien, die das Produkt mit M-7 ablehnt (JFIF-Regel und andere Gruende, N-63 Nr. 4): "
                + ablehnungenJpeg() + " (Soll 0)");
        // der Abschnitt der Zeilen der Messung zwischen "Fehlalarm:" und "Bilder ohne Text:" (Ursachen, Typen, Liste)
        boolean imAbschnitt = false;
        for (String zeile : r.zeilen()) {
            imAbschnitt = zeile.startsWith("Fehlalarm:") || imAbschnitt && !zeile.startsWith("Bilder ohne Text:");
            if (imAbschnitt) {
                z.add(zeile);
            }
        }
        BildGueteLauf.bericht("fehlalarm-" + r.umfang().name().toLowerCase(Locale.ROOT) + ".txt", z);

        assertEquals(0, (int) r.wert("fa.funde"), "Halt: ein Fund im Fehlalarmkorpus (in T-5: 0)");
        assertTrue(r.wert("fa.je1000") <= MAX_FUNDE_JE_1000, "AK-69: hoechstens 1 Fund je 1000 Woerter");
        assertTrue(r.wert("fa.ablehnungM26") <= MAX_ABLEHNUNGEN_M26, "AK-69: hoechstens 5 Ablehnungen M-26");
        if (r.umfang() == Umfang.VOLL) {
            assertTrue(r.wert("fa.bilder") >= MIN_BILDER_VOLL, "AK-69: mindestens 40 Bilder");
            assertTrue(r.wert("fa.woerter") >= MIN_WOERTER_VOLL, "AK-69: mindestens 3000 Woerter");
        }
    }

    @Test
    void jpegDateienDesKorpus_lehntDasProduktNichtAb_dieJfifRegelSchlaegtNichtAn_N63Nr4() {
        messung();
        assertEquals(0, ablehnungenJpeg(), "Befund an die Hauptsitzung: JPEG-Prueffassung vom Produkt abgelehnt");
    }

    @Test
    void mussStehenBleiben_keinRichtigGelesenerEintragWirdVonEinemFundErfasst_AK70() {
        Ergebnis r = messung();
        assertTrue(r.wert("muss.gelesen") > 0, "es wurden Eintraege der Liste richtig gelesen");
        assertTrue(r.wert("muss.gelesen") <= r.wert("muss.soll"), "gelesen hoechstens so viele wie im Soll-Text");
        assertEquals(0, (int) r.wert("muss.erfasst"), "Halt: ein Eintrag der Liste wurde zum Fund (AK-70)");
    }

    @Test
    void gegenprobe_einBildMitEinemEchtenFund_ergibtGenauEinenFund_dieZaehlungSchlaegtAn() {
        Produkt p = BildGueteLauf.lese(BildGueteLauf.png(ZEILE_MIT_FUND), "gegenprobe");
        assertEquals(Ausgang.GELADEN, p.ausgang());
        List<Finding> funde = DateiTestHilfe.standard().apply(GuetemessungAuswertung.bereinigt(p.text()));
        assertEquals(1, funde.size(), "ein Fund in einem Bild mit einer Adresse im Dokumentationsnetz");
    }
}
