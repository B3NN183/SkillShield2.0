package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.concurrent.TimeUnit;
import javax.swing.JButton;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Die reinen Messungen der Ersatzpruefungen (einsatzreife T-6; {@link Ersatzmessung}) mit Gegenproben: Jede Messung
 * muss anschlagen, wenn das Gemessene fehlt. Sie haengen an keinem Fenster; die Anwendung im echten Fenster
 * ({@code ErsatzpruefungenIT}) laeuft nur im Bildschirmlauf.
 */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class ErsatzmessungTest {

    private static final Rectangle BILDSCHIRM = new Rectangle(0, 0, 1920, 1040);
    private static final Rectangle DIALOG = new Rectangle(700, 300, 500, 400);

    private static List<String> lage(Rectangle frage, boolean sichtbar, boolean modal, boolean eigner,
                                     boolean dialogSichtbar) {
        return Ersatzmessung.lageDerRueckfrage(frage, DIALOG, BILDSCHIRM, sichtbar, modal, eigner, dialogSichtbar);
    }

    // ------------------------------------------------------------------ AK-33

    @Test
    void rueckfrageMittigUeberDemDialog_sichtbarModalImBildschirm_hatKeinenMangel() {
        assertEquals(List.of(), lage(new Rectangle(800, 400, 300, 150), true, true, true, true));
    }

    @Test
    void gegenprobe_jedeAbweichungDerLageWirdGemeldet() {
        assertEquals(List.of("Rueckfrage nicht sichtbar"), lage(new Rectangle(800, 400, 300, 150), false, true, true,
                true));
        assertEquals(List.of("Rueckfrage nicht modal"), lage(new Rectangle(800, 400, 300, 150), true, false, true,
                true));
        assertEquals(List.of("Rueckfrage gehoert nicht dem Dialog"), lage(new Rectangle(800, 400, 300, 150), true,
                true, false, true));
        assertEquals(List.of("Dialog nicht mehr sichtbar"), lage(new Rectangle(800, 400, 300, 150), true, true, true,
                false));
        // Dialog am rechten und am unteren Rand: Die Rueckfrage ragt hinaus, ueberlappt den Dialog aber noch.
        List<String> rechts = Ersatzmessung.lageDerRueckfrage(new Rectangle(1800, 400, 300, 150),
                new Rectangle(1700, 300, 220, 400), BILDSCHIRM, true, true, true, true);
        assertEquals(List.of("Rueckfrage nicht vollstaendig im sichtbaren Bereich"), rechts, "rechts hinaus");
        List<String> unten = Ersatzmessung.lageDerRueckfrage(new Rectangle(800, 950, 300, 150),
                new Rectangle(700, 900, 500, 140), BILDSCHIRM, true, true, true, true);
        assertEquals(List.of("Rueckfrage nicht vollstaendig im sichtbaren Bereich"), unten, "unten hinaus");
        assertTrue(lage(new Rectangle(800, 400, 0, 0), true, true, true, true)
                .contains("Rueckfrage nicht vollstaendig im sichtbaren Bereich"), "leere Flaeche");
        assertEquals(List.of("Rueckfrage ueberlappt den Dialog nicht"),
                lage(new Rectangle(100, 100, 300, 150), true, true, true, true), "neben dem Dialog");
    }

    // ------------------------------------------------------------------ Mausklick auf die Titelleiste (Sicherheit)

    @Test
    void klickErlaubt_nurWennImmerObenUnterstuetztUndGesetztIstUndEinZielBesteht() {
        Point ziel = new Point(10, 10);
        assertTrue(Bedienung.klickErlaubt(true, true, ziel));
        assertFalse(Bedienung.klickErlaubt(false, true, ziel), "immer oben nicht unterstuetzt");
        assertFalse(Bedienung.klickErlaubt(true, false, ziel), "immer oben liess sich nicht setzen");
        assertFalse(Bedienung.klickErlaubt(true, true, null), "kein Zielpunkt");
    }

    // ------------------------------------------------------------------ AK-35

    private static BufferedImage bild(int breite, int hoehe, Color farbe) {
        BufferedImage b = new BufferedImage(breite, hoehe, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < hoehe; y++) {
            for (int x = 0; x < breite; x++) {
                b.setRGB(x, y, farbe.getRGB());
            }
        }
        return b;
    }

    @Test
    void randUnterschied_gleicheBilderKeiner_einPunktImRandstreifenIrgendwoJa_einPunktInnenNein() {
        BufferedImage a = bild(40, 20, Color.WHITE);
        assertFalse(Ersatzmessung.randUnterschied(a, bild(40, 20, Color.WHITE)));

        for (int[] punkt : new int[][] {{0, 0}, {39, 19}, {2, 10}, {20, 2}, {37, 10}, {20, 17}}) {
            BufferedImage b = bild(40, 20, Color.WHITE);
            b.setRGB(punkt[0], punkt[1], Color.BLUE.getRGB());
            assertTrue(Ersatzmessung.randUnterschied(a, b), "Punkt im Randstreifen " + punkt[0] + "," + punkt[1]);
        }
        for (int[] punkt : new int[][] {{3, 3}, {20, 10}, {36, 16}}) {
            BufferedImage b = bild(40, 20, Color.WHITE);
            b.setRGB(punkt[0], punkt[1], Color.BLUE.getRGB());
            assertFalse(Ersatzmessung.randUnterschied(a, b), "Punkt innen " + punkt[0] + "," + punkt[1]);
        }
        assertThrows(IllegalArgumentException.class, () -> Ersatzmessung.randUnterschied(a, bild(41, 20, Color.WHITE)));
    }

    @Test
    void zeichne_liefertEinBildDerGroesseDesBauteils_undRahmenZielIstDerRollbereich() {
        JButton knopf = new JButton("Beispiel");
        knopf.setSize(90, 28);
        BufferedImage bild = Ersatzmessung.zeichne(knopf);
        assertEquals(90, bild.getWidth());
        assertEquals(28, bild.getHeight());

        JList<String> liste = new JList<>(new String[] {"a"});
        JScrollPane scroll = new JScrollPane(liste);
        assertSame(scroll, Ersatzmessung.rahmenZiel(liste), "Fokus einer Liste zeigt der Rahmen des Rollbereichs");
        assertSame(knopf, Ersatzmessung.rahmenZiel(knopf), "ein Knopf zeigt den Fokus an sich selbst");
    }

    // ------------------------------------------------------------------ AK-36

    @Test
    void kuerzelStruktur_gueltigeKuerzel_keinMangel_gegenprobeFalscheBuchstabenUndFehlenderIndex() {
        JPanel flaeche = new JPanel();
        JButton gut = new JButton("Scannen");
        gut.setName("gut");
        gut.setMnemonic('S');
        gut.setDisplayedMnemonicIndex(0);
        JButton ohneBuchstabe = new JButton("Scannen");
        ohneBuchstabe.setName("ohneBuchstabe");
        ohneBuchstabe.setMnemonic('X');
        JButton ohneIndex = new JButton("Beenden");
        ohneIndex.setName("ohneIndex");
        ohneIndex.setMnemonic('E');
        ohneIndex.setDisplayedMnemonicIndex(-1);
        JButton ohneKuerzel = new JButton("Nichts");
        ohneKuerzel.setName("ohneKuerzel");
        flaeche.add(gut);
        assertEquals(List.of(), Ersatzmessung.kuerzelStruktur(flaeche));

        flaeche.add(ohneBuchstabe);
        flaeche.add(ohneIndex);
        flaeche.add(ohneKuerzel);
        assertEquals(List.of("ohneBuchstabe: Kuerzelbuchstabe nicht in der Beschriftung",
                "ohneIndex: Unterstreichungsindex nicht gesetzt oder falsch"), Ersatzmessung.kuerzelStruktur(flaeche));
        assertEquals(3, Ersatzmessung.kuerzelKnoepfe(flaeche).size(), "nur Schaltflaechen mit Kuerzel");
    }
}
