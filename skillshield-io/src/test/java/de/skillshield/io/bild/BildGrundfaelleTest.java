package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.bild.BildGueteLauf.Ausgang;
import de.skillshield.io.bild.BildGueteLauf.Produkt;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * [T] Grundfall, sehr kurzer Text und Transparenz mit dem Produkt (datei-import-screenshots T-13, N-146 Nr. 8; AK-15,
 * AK-27, AK-13 [T]). <b>AK-15:</b> Ein Bild mit fuenf Zeilen, je eine Marke (E-Mail, IP-Adresse, Pfad, Servername mit
 * Kontextwort, Kennwort mit Kontextwort), liefert fuenf Zeilen in der Reihenfolge des Bildes; jede Marke steht genau
 * einmal im Text und ist ein Fund. <b>AK-27:</b> Ein Bild mit einem einzigen Wort wird geladen (1 Wort); die Rueckfrage
 * nach D-11 prueft die Sitzung in ui ([L], {@code SitzungBildTest}), nicht dieser Test. <b>AK-13 [T]:</b> Ein Bild mit
 * dunklem Text auf durchsichtigem Grund ergibt denselben Text wie dasselbe Bild auf weissem Grund; die Gegenprobe mit
 * weisser Schrift auf durchsichtigem Grund ergibt keinen Text (M-3), sonst bewiese der Vergleich nichts. Die Werte der
 * Marken sind erfunden ({@link BildTestwerte}). Der Bericht {@code grundfaelle.txt} traegt nur Zahlen.
 */
class BildGrundfaelleTest {

    private static final String WORT = "Zugriffsfehler";
    private static final String TEXT_TRANSPARENZ = "Der Server meldet ein Zertifikat";
    private static final int SCHRIFT = 40;
    private static final int RAND = 40;
    private static final int BREITE = 1_300;
    private static final int HOEHE = 140;
    private static final int GRUND_RGB = 0xFFFFFF;
    private static final int TINTE_RGB = 0x202020;
    private static final int TRANSPARENT = 0;
    private static final int FUENF = 5;

    private static List<String> zeilen() {
        return List.of("Kontakt: " + BildTestwerte.email(1), "Der Rechner " + BildTestwerte.ip(0)
                + " ist nicht erreichbar", "Protokoll in " + BildTestwerte.pfad(1),
                "Server: " + BildTestwerte.host(0), "Kennwort: " + BildTestwerte.passwort(0));
    }

    private static List<String> marken() {
        return List.of(BildTestwerte.email(1), BildTestwerte.ip(0), BildTestwerte.pfad(1), BildTestwerte.host(0),
                BildTestwerte.passwort(0));
    }

    private static final List<String> TYPEN = List.of("EMAIL", "IP", "PFAD", "HOST", "PASSWORT");

    // ------------------------------------------------------------------------------------------------ AK-15

    @Test
    void sollText_hatJedeMarkeGenauEinmalAlsFundDesRichtigenTyps_dieVoraussetzungDesGrundfalls() {
        String soll = String.join("\n", zeilen());
        List<Finding> funde = DateiTestHilfe.standard().apply(soll);
        for (int i = 0; i < FUENF; i++) {
            String marke = marken().get(i);
            assertEquals(1, GuetemessungAuswertung.vorkommen(soll, marke), "Marke " + i + " genau einmal im Text");
            String typ = TYPEN.get(i);
            assertTrue(funde.stream().anyMatch(f -> f.originalValue().equals(marke) && f.type().name().equals(typ)),
                    "Marke " + i + " ist im Soll-Text ein Fund vom Typ " + typ);
        }
    }

    @Test
    void grundfall_fuenfZeilenMitJeEinerMarke_dieMarkenStehenEinmalImTextUndSindFunde_AK15() {
        EchteErkennung.voraussetzung();
        Produkt p = BildGueteLauf.lese(BildGueteLauf.png(zeilen().toArray(String[]::new)), "grundfall");
        assertEquals(Ausgang.GELADEN, p.ausgang());
        String text = GuetemessungAuswertung.bereinigt(p.text()).strip();
        List<Finding> funde = DateiTestHilfe.standard().apply(text);
        // gezaehlt werden Zeilen mit sichtbarem Inhalt, wie im Bericht der Datei; Leerzeilen zwischen Absaetzen nicht
        long zeilen = text.lines().filter(z -> !z.isBlank()).count();
        long leerzeilen = text.lines().filter(String::isBlank).count();
        List<String> bericht = new ArrayList<>();
        bericht.add("Grundfall AK-15 mit dem Produkt: Zeilen mit Inhalt " + zeilen + " (Soll " + FUENF
                + "), Leerzeilen dazwischen " + leerzeilen);
        int vorherPosition = -1;
        int gefunden = 0;
        boolean reihenfolge = true;
        for (int i = 0; i < FUENF; i++) {
            String marke = marken().get(i);
            int pos = text.indexOf(marke);
            boolean einmal = GuetemessungAuswertung.vorkommen(text, marke) == 1;
            String typ = TYPEN.get(i);
            boolean fund = funde.stream().anyMatch(f -> f.originalValue().equals(marke) && f.type().name().equals(typ));
            gefunden += fund && einmal ? 1 : 0;
            reihenfolge &= pos > vorherPosition;
            vorherPosition = Math.max(vorherPosition, pos);
            bericht.add("  Marke " + (i + 1) + " (Typ " + typ + "): im Text genau einmal " + einmal + ", Fund " + fund);
        }
        bericht.add("Marken als Fund gefunden: " + gefunden + " von " + FUENF);
        BildGueteLauf.bericht("grundfaelle.txt", bericht);
        assertEquals(FUENF, (int) zeilen, "AK-15: Bild und Text stimmen in der Zeilenzahl ueberein");
        assertTrue(reihenfolge, "AK-15: die Marken stehen in der Reihenfolge der Zeilen von oben nach unten");
        assertEquals(FUENF, gefunden, "AK-15: jede Marke steht einmal im Text und ist ein Fund");
    }

    // ------------------------------------------------------------------------------------------------ AK-27

    @Test
    void einBildMitEinemEinzigenWort_wirdGeladen_einWort_ohneMindestumfang_AK27() {
        EchteErkennung.voraussetzung();
        Produkt p = BildGueteLauf.lese(BildGueteLauf.png(WORT), "kurz");
        assertEquals(Ausgang.GELADEN, p.ausgang(), "ein einziges Wort wird geladen");
        assertEquals(1, p.woerter(), "AK-27: ein Wort");
        assertTrue(GuetemessungAuswertung.bereinigt(p.text()).strip().length() > 0, "es wurde Text gelesen");
    }

    // ------------------------------------------------------------------------------------------------ AK-13

    /** Ein PNG mit Alphakanal: Schrift in der Farbe auf dem Grund (0 ist vollstaendig durchsichtig). */
    private static byte[] argbPng(int grund, int tinte) {
        BufferedImage bild = new BufferedImage(BREITE, HOEHE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = bild.createGraphics();
        try {
            g.setComposite(AlphaComposite.Src);
            g.setColor(grund == TRANSPARENT ? new Color(0, 0, 0, 0) : new Color(grund));
            g.fillRect(0, 0, BREITE, HOEHE);
            g.setComposite(AlphaComposite.SrcOver);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setColor(new Color(tinte));
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, SCHRIFT));
            g.drawString(TEXT_TRANSPARENZ, RAND, RAND + SCHRIFT);
        } finally {
            g.dispose();
        }
        // der Schreiber des Malers schreibt nur in den Speicher (keine Cache-Datei im Temp-Ordner des Benutzers)
        return PruefbildMaler.schreibe(bild, PruefbildMaler.Format.PNG);
    }

    @Test
    void dunklerTextAufDurchsichtigemGrund_ergibtDenselbenTextWieAufWeissemGrund_AK13() {
        EchteErkennung.voraussetzung();
        Produkt durchsichtig = BildGueteLauf.lese(argbPng(TRANSPARENT, TINTE_RGB), "durchsichtig");
        Produkt weiss = BildGueteLauf.lese(argbPng(GRUND_RGB, TINTE_RGB), "weiss");
        assertEquals(Ausgang.GELADEN, durchsichtig.ausgang());
        assertEquals(Ausgang.GELADEN, weiss.ausgang());
        assertTrue(weiss.text().contains("Zertifikat"), "der Text auf weissem Grund wurde gelesen");
        // verglichen wird ohne Ausgabe der Texte (ein Fehlschlag soll keinen erkannten Text melden)
        assertTrue(weiss.text().equals(durchsichtig.text()),
                "AK-13: derselbe Text auf durchsichtigem und weissem Grund");
    }

    @Test
    void gegenprobe_weisseSchriftAufDurchsichtigemGrund_liegtAufWeissUndErgibtKeinenText() {
        EchteErkennung.voraussetzung();
        Produkt p = BildGueteLauf.lese(argbPng(TRANSPARENT, GRUND_RGB), "weisse-schrift");
        assertEquals(Ausgang.M3, p.ausgang(), "weisse Schrift auf durchsichtigem Grund liegt auf Weiss: kein Text");
    }
}
