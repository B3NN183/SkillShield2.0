package de.skillshield.io.bild;

import static de.skillshield.io.bild.BildBaukasten.b;
import static de.skillshield.io.bild.BildBaukasten.cat;
import static de.skillshield.io.bild.BildBaukasten.l;
import static de.skillshield.io.bild.VorpruefungHilfe.angenommen;
import static de.skillshield.io.bild.VorpruefungHilfe.jpegMarker;
import static de.skillshield.io.bild.VorpruefungHilfe.meldung;
import static de.skillshield.io.bild.VorpruefungHilfe.pruefeKernbytes;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.bild.BildBaukasten.Eintrag;
import de.skillshield.io.bild.BildBaukasten.Jpeg;
import de.skillshield.io.bild.BildBaukasten.Segment;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Die Vorpruefung von JPEG-Dateien (datei-import-screenshots T-6, D-20, N-6, N-8; AK-2, AK-8, AK-9, AK-11, AK-12,
 * AK-14, AK-36, AK-38): gueltige Varianten, die Masse im {@code SOF} an der Grenze und an der Grenze plus eins, jede
 * nicht unterstuetzte Variante, die Regeln fuer {@code DQT} und {@code APP14}, der Gang ueber Marker, Fuellbytes und
 * Entropiedaten, die Grenzen fuer Scans und Abschnitte, Kernbytes ohne Metadaten und ohne Bytes nach dem Ende,
 * Verhalten bei jedem Abschneiden und jeder Bytefaelschung, Frist und Laufzeit. Alle Dateien sind synthetisch aus Bytes
 * gebaut ({@link BildBaukasten}); die Marke steht nur in Abschnitten, die verworfen werden.
 */
class JpegPruefungTest {

    private static final String JPG = "jpg";
    private static final int MARKE = 150;
    private static final int KLEIN = 24;
    private static final int M7 = Ablehnung.UNGUELTIG.nummer();
    private static final int M23 = Ablehnung.BILDMASSE.nummer();
    private static final int SOS = 0xDA;
    private static final int EOI = 0xD9;
    private static final int APP14 = 0xEE;
    private static final int COM = 0xFE;
    private static final int MIB = 1 << 20;
    private static final double LINEAR_FAKTOR = 2.5;

    private static Jpeg grau() {
        return Jpeg.baseline(KLEIN, KLEIN, 1);
    }

    private static Jpeg farbe() {
        return Jpeg.baseline(KLEIN, KLEIN, 3);
    }

    private static byte[] mitSof(Jpeg j, int marker, byte[] nutzlast) {
        int i = j.erster(0xC0) >= 0 ? j.erster(0xC0) : j.erster(0xC2);
        j.segmente.set(i, Segment.von(marker, nutzlast));
        return j.bytes();
    }

    private static byte[] mitMasse(long breite, long hoehe) {
        return mitSof(grau(), 0xC0, BildBaukasten.sofNutzlast(8, (int) hoehe, (int) breite, 1));
    }

    private static byte[] mitDaten(Jpeg j, byte[] daten) {
        int i = j.erster(SOS);
        j.segmente.set(i, j.segmente.get(i).mitDaten(daten));
        return j.bytes();
    }

    // ------------------------------------------------------------------------------------------ gueltige Dateien

    @Test
    void gueltigeVarianten_werdenAngenommen_dieKernbytesSindDieDatei() throws DateiAbgelehnt {
        List<byte[]> dateien = List.of(Jpeg.baseline(37, 23, 1).bytes(), Jpeg.baseline(37, 23, 3).bytes(),
                Jpeg.progressiv(37, 23, 1).bytes(), Jpeg.progressiv(37, 23, 3).bytes(),
                Jpeg.baselineNeustart(37, 23, 1, 1, 0).bytes());
        for (byte[] d : dateien) {
            Kernbild k = angenommen(JPG, d);
            assertEquals(Kernbild.Art.JPEG, k.art());
            assertEquals(37, k.breite());
            assertEquals(23, k.hoehe());
            assertArrayEquals(d, k.kernbytes(), "nichts ausser den Kernabschnitten");
            pruefeKernbytes(k);
        }
    }

    @Test
    void sof1UndSof2WerdenAngenommen_wieSof0() throws DateiAbgelehnt {
        byte[] nutzlast = BildBaukasten.sofNutzlast(8, KLEIN, KLEIN, 1);
        for (int marker : new int[] {0xC0, 0xC1, 0xC2}) {
            Kernbild k = angenommen(JPG, mitSof(grau(), marker, nutzlast));
            assertEquals(KLEIN, k.breite());
        }
    }

    // ------------------------------------------------------------------------------------------------- Kennung

    @Test
    void kennungFFD8FFAnByte0_sonstM7() {
        byte[] d = grau().bytes();
        assertEquals(M7, meldung(JPG, new byte[0]));
        assertEquals(M7, meldung(JPG, Arrays.copyOf(d, 2)));
        assertEquals(M7, meldung(JPG, cat(b(0), d)));
        assertEquals(M7, meldung(JPG, cat(b(0xFF, 0xD8, 0x00), Arrays.copyOfRange(d, 3, d.length))));
        assertEquals(M7, meldung(JPG, cat(b(0xFF, 0xD9, 0xFF), Arrays.copyOfRange(d, 3, d.length))));
        assertEquals(M7, meldung(JPG, BildBaukasten.Png.grau(KLEIN, KLEIN).bytes()), "ein PNG");
    }

    // ------------------------------------------------------------------------------------------ Masse (M-23)

    @Test
    void masse_anDerGrenzeGeht_eineMehrIstM23() throws DateiAbgelehnt {
        long[][] erlaubt = {{20, 20}, {10_000, 20}, {20, 10_000}, {5000, 5000}, {2500, 10_000}, {10_000, 2500}};
        for (long[] m : erlaubt) {
            Kernbild k = angenommen(JPG, mitMasse(m[0], m[1]));
            assertEquals(m[0], k.breite(), m[0] + " x " + m[1]);
            assertEquals(m[1], k.hoehe(), m[0] + " x " + m[1]);
        }
        long[][] abgelehnt = {{19, 20}, {20, 19}, {10_001, 20}, {20, 10_001}, {5001, 5000}, {2501, 10_000},
            {5101, 4901}, {65_535, 65_535}, {1, 1}, {10_000, 10_000}};
        for (long[] m : abgelehnt) {
            assertEquals(M23, meldung(JPG, mitMasse(m[0], m[1])), m[0] + " x " + m[1]);
        }
    }

    @Test
    void breiteOderHoeheNull_istM7_nichtM23() {
        assertEquals(M7, meldung(JPG, mitMasse(0, 20)));
        assertEquals(M7, meldung(JPG, mitMasse(20, 0)));
        assertEquals(M7, meldung(JPG, mitMasse(0, 0)));
    }

    @Test
    void masseVorDerVariante_einUnterstuetztesFormatMitRiesigenMassenIstM23() {
        byte[] riesig = BildBaukasten.sofNutzlast(8, 65_535, 65_535, 1);
        assertEquals(M23, meldung(JPG, mitSof(grau(), 0xC0, riesig)));
        assertEquals(M23, meldung(JPG, mitSof(grau(), 0xC3, riesig)), "auch bei verlustfreier Kodierung: Masse zuerst");
    }

    // ------------------------------------------------------------------------------------- nicht unterstuetzt

    @Test
    void nichtUnterstuetzteVarianten_sindM7() {
        byte[] ok = BildBaukasten.sofNutzlast(8, KLEIN, KLEIN, 1);
        for (int marker : new int[] {0xC3, 0xC5, 0xC6, 0xC7, 0xC8, 0xC9, 0xCA, 0xCB, 0xCC, 0xCD, 0xCE, 0xCF, 0xDE,
            0xDF}) {
            assertEquals(M7, meldung(JPG, mitSof(grau(), marker, ok)), "Marker " + Integer.toHexString(marker));
        }
        for (int genauigkeit : new int[] {0, 1, 4, 12, 16, 255}) {
            assertEquals(M7, meldung(JPG, mitSof(grau(), 0xC1, BildBaukasten.sofNutzlast(genauigkeit, KLEIN, KLEIN,
                    1))), "Genauigkeit " + genauigkeit);
        }
        for (int komponenten : new int[] {0, 2, 4, 5, 255}) {
            assertEquals(M7, meldung(JPG, mitSof(grau(), 0xC0, BildBaukasten.sofNutzlast(8, KLEIN, KLEIN,
                    komponenten))), "Komponenten " + komponenten);
        }
    }

    @Test
    void sofMitFalscherLaenge_istM7() {
        byte[] ok = BildBaukasten.sofNutzlast(8, KLEIN, KLEIN, 1);
        assertEquals(M7, meldung(JPG, mitSof(grau(), 0xC0, cat(ok, b(0)))), "ein Byte zu lang");
        assertEquals(M7, meldung(JPG, mitSof(grau(), 0xC0, Arrays.copyOf(ok, ok.length - 1))), "ein Byte zu kurz");
        assertEquals(M7, meldung(JPG, mitSof(grau(), 0xC0, Arrays.copyOf(ok, 5))), "ohne Komponentenzahl");
        assertEquals(M7, meldung(JPG, mitSof(grau(), 0xC0, new byte[0])), "leer");
        byte[] farbe = BildBaukasten.sofNutzlast(8, KLEIN, KLEIN, 3);
        assertEquals(M7, meldung(JPG, mitSof(farbe(), 0xC0, Arrays.copyOf(farbe, farbe.length - 3))),
                "drei Komponenten, eine fehlt");
    }

    @Test
    void genauEinSof_vorDemErstenSos() {
        Jpeg zwei = grau();
        zwei.segmente.add(zwei.erster(0xC0), zwei.segmente.get(zwei.erster(0xC0)));
        assertEquals(M7, meldung(JPG, zwei.bytes()), "zwei SOF");
        Jpeg nachSos = grau();
        nachSos.segmente.add(nachSos.erster(SOS) + 1, nachSos.segmente.get(nachSos.erster(0xC0)));
        assertEquals(M7, meldung(JPG, nachSos.bytes()), "ein SOF nach dem SOS");
        assertEquals(M7, meldung(JPG, grau().entferne(0xC0).bytes()), "kein SOF");
        assertEquals(M7, meldung(JPG, grau().entferne(SOS).bytes()), "kein SOS");
    }

    // ----------------------------------------------------------------------------------------------- DQT, DHT

    @Test
    void dqt_jedeTabelleMit8BitGenauigkeit_diePaareDerSpaeterenTabellenZaehlenMit() throws DateiAbgelehnt {
        byte[] acht = new byte[65];
        byte[] sechzehn = new byte[129];
        sechzehn[0] = 0x10;
        for (int tq : new int[] {0, 1, 3, 4, 15}) {
            byte[] t = acht.clone();
            t[0] = (byte) tq;
            angenommen(JPG, ersetzeDqt(t)); // die Tabellennummer prueft die Vorpruefung nicht (N-6 Nr. 1)
        }
        assertEquals(M7, meldung(JPG, ersetzeDqt(sechzehn)), "16 Bit in der ersten Tabelle");
        byte[] zweiMal = new byte[130];
        zweiMal[65] = 0x11;
        assertEquals(M7, meldung(JPG, ersetzeDqt(zweiMal)), "16 Bit in der zweiten Tabelle");
        zweiMal[65] = 0x01;
        angenommen(JPG, ersetzeDqt(zweiMal));
        byte[] hoch = acht.clone();
        hoch[0] = (byte) 0x80;
        assertEquals(M7, meldung(JPG, ersetzeDqt(hoch)), "obere Bits gesetzt");
    }

    private static byte[] ersetzeDqt(byte[] nutzlast) {
        Jpeg j = grau();
        j.segmente.set(j.erster(0xDB), Segment.von(0xDB, nutzlast));
        return j.bytes();
    }

    @Test
    void dhtUndDri_werdenUebernommenOhneInhaltspruefung() throws DateiAbgelehnt {
        Jpeg j = grau();
        j.segmente.set(j.erster(0xC4), Segment.von(0xC4, b(0x04, 1, 2, 3)));
        j.vorSos(Segment.von(0xDD, b(0, 7)));
        Kernbild k = angenommen(JPG, j.bytes());
        assertArrayEquals(j.bytes(), k.kernbytes());
    }

    // ----------------------------------------------------------------------------------------------- APP14

    private static byte[] adobeMit(int nutzlast, int umwandlung) {
        byte[] daten = new byte[nutzlast];
        System.arraycopy(l("Adobe"), 0, daten, 0, 5);
        if (nutzlast > 11) {
            daten[11] = (byte) umwandlung;
        }
        return daten;
    }

    private static byte[] farbeMitApp14(byte[]... nutzlasten) {
        Jpeg j = farbe();
        for (byte[] n : nutzlasten) {
            j.nachSoi(Segment.von(APP14, n), 0);
        }
        return j.bytes();
    }

    /** Die Position des festen {@code APP14} in den Kernbytes: gleich hinter {@code SOI}. */
    private static void festesApp14(Kernbild k, int umwandlung) {
        byte[] x = k.kernbytes();
        assertArrayEquals(b(0xFF, 0xD8, 0xFF, APP14, 0, 14), Arrays.copyOf(x, 6));
        assertArrayEquals(l("Adobe"), Arrays.copyOfRange(x, 6, 11));
        assertArrayEquals(new byte[6], Arrays.copyOfRange(x, 11, 17), "Version und Kennzeichen");
        assertEquals(umwandlung, x[17] & 0xFF);
        assertEquals(1, BildRohleser.anzahlJpeg(BildRohleser.jpegAbschnitte(x), APP14));
    }

    @Test
    void app14_dreiKomponentenMitAdobeVonGenau12Byte_giltAlsFestesApp14() throws DateiAbgelehnt {
        for (int umwandlung : new int[] {0, 1, 2}) {
            Kernbild k = angenommen(JPG, farbeMitApp14(adobeMit(12, umwandlung)));
            festesApp14(k, umwandlung);
            pruefeKernbytes(k);
        }
    }

    @Test
    void app14_dreiKomponentenMitAdobeAndererLaenge_istM7() {
        for (int laenge : new int[] {5, 6, 11, 13, 14, 20, 100}) {
            assertEquals(M7, meldung(JPG, farbeMitApp14(adobeMit(laenge, 1))), "Nutzlast " + laenge);
        }
        assertEquals(M7, meldung(JPG, farbeMitApp14(adobeMit(12, 1), adobeMit(14, 1))), "ein guter, ein falscher");
    }

    @Test
    void app14_einKomponenteEntfaelltImmer_dreiKomponentenOhneAdobeEntfaellt() throws DateiAbgelehnt {
        byte[] grauBasis = grau().bytes();
        for (int laenge : new int[] {5, 12, 14, 20}) {
            Jpeg j = grau();
            j.nachSoi(Segment.von(APP14, adobeMit(laenge, 1)), 0);
            assertArrayEquals(grauBasis, angenommen(JPG, j.bytes()).kernbytes(), "Grau, Nutzlast " + laenge);
        }
        byte[] farbeBasis = farbe().bytes();
        for (byte[] ohneAdobe : new byte[][] {l("Adob"), l("Adobx0123456"), b(1, 2, 3), new byte[0]}) {
            assertArrayEquals(farbeBasis, angenommen(JPG, farbeMitApp14(ohneAdobe)).kernbytes());
        }
    }

    @Test
    void app14_mehrereAbschnitteMitAdobe12_dieLetzteInDerDateiGilt_wieImLeser() throws DateiAbgelehnt {
        Jpeg j = farbe();
        j.segmente.add(1, Segment.von(APP14, adobeMit(12, 0)));
        j.segmente.add(2, Segment.von(APP14, adobeMit(12, 1)));
        byte[] d = j.bytes();
        assertEquals(2, BildRohleser.anzahlJpeg(BildRohleser.jpegAbschnitte(d), APP14));
        festesApp14(angenommen(JPG, d), 1);
    }

    // ------------------------------------------------------------------------------------------------- JFIF

    private static final int[] KENNUNG_123 = {1, 2, 3};
    private static final int[] KENNUNG_RGB = {'R', 'G', 'B'};

    /** Ein Farbbild mit den Komponentenkennungen {@code ids} in SOF und SOS; {@code jfif} setzt den JFIF-Kopf. */
    private static Jpeg farbeMit(int[] ids, boolean jfif, int... adobeUmwandlung) {
        Jpeg j = farbe();
        int s = j.erster(0xC0);
        byte[] sof = j.segmente.get(s).nutzlast().clone();
        int d = j.erster(SOS);
        Segment sos = j.segmente.get(d);
        byte[] sosNutzlast = sos.nutzlast().clone();
        for (int i = 0; i < ids.length; i++) {
            sof[6 + 3 * i] = (byte) ids[i];
            sosNutzlast[1 + 2 * i] = (byte) ids[i];
        }
        j.segmente.set(s, Segment.von(0xC0, sof));
        j.segmente.set(d, new Segment(SOS, sosNutzlast, sos.daten(), false, null));
        for (int u : adobeUmwandlung) {
            j.nachSoi(BildBaukasten.adobe(u), 0);
        }
        if (jfif) {
            j.nachSoi(BildBaukasten.jfif(), 0);
        }
        return j;
    }

    /** Die Graustufen, die der JDK-Leser aus den Bytes liest (nur im Speicher, nur im Test). */
    private static byte[] farbdeutung(byte[] bytes) {
        java.awt.image.BufferedImage[] bild = new java.awt.image.BufferedImage[1];
        JdkLeser.Ergebnis e = JdkLeser.lese(bytes, false, bild);
        assertEquals("-", e.ausnahme(), e.zeile());
        assertEquals(0, e.warnungen(), e.zeile());
        return JdkLeser.grau(bild[0]);
    }

    private static void gleicheDeutungWieDasOriginal(byte[] original, String was) throws DateiAbgelehnt {
        Kernbild k = angenommen(JPG, original);
        assertArrayEquals(farbdeutung(original), farbdeutung(k.kernbytes()), was + ": Farben wie im Original");
        assertEquals(0, BildRohleser.anzahlJpeg(BildRohleser.jpegAbschnitte(k.kernbytes()), 0xE0), "kein JFIF");
    }

    /** Kennungen, bei denen der JDK-Leser mit JFIF anders liest als ohne (gemessen, siehe Test unten). */
    private static final int[][] ANDERE_KENNUNGEN = {KENNUNG_RGB, {0, 1, 2}, {'Y', 'C', 'c'}, {7, 8, 9}, {2, 1, 3},
        {1, 2, 4}};

    @Test
    void jfifMitDenKennungen123_wirdGeladen_mitDerselbenFarbdeutung() throws DateiAbgelehnt {
        gleicheDeutungWieDasOriginal(farbeMit(KENNUNG_123, true).bytes(), "JFIF, 1 2 3");
    }

    @Test
    void ohneJfifWerdenAlleKennungenGeladen_mitDerselbenFarbdeutung() throws DateiAbgelehnt {
        for (int[] ids : ANDERE_KENNUNGEN) {
            gleicheDeutungWieDasOriginal(farbeMit(ids, false).bytes(), Arrays.toString(ids) + " ohne JFIF");
        }
    }

    @Test
    void jfifMitAnderenKennungenAls123_istM7_weilDerLeserDieFarbenSonstAndersDeutenWuerde() {
        for (int[] ids : ANDERE_KENNUNGEN) {
            byte[] mit = farbeMit(ids, true).bytes();
            assertEquals(M7, meldung(JPG, mit), Arrays.toString(ids));
            // Begruendung (Messung am Leser): Das Original wird mit JFIF anders gedeutet als die Kernbytes ohne JFIF
            byte[] ohne = farbeMit(ids, false).bytes();
            assertFalse(Arrays.equals(farbdeutung(mit), farbdeutung(ohne)), Arrays.toString(ids));
        }
    }

    @Test
    void jfifMitAdobeApp14_istM7_beiJederUmwandlung() {
        for (int umwandlung : new int[] {0, 1, 2}) {
            byte[] d = farbeMit(KENNUNG_123, true, umwandlung).bytes();
            assertEquals(M7, meldung(JPG, d), "Umwandlung " + umwandlung);
        }
        assertEquals(M7, meldung(JPG, farbeMit(KENNUNG_RGB, true, 1).bytes()), "JFIF, RGB-Kennungen und Adobe");
    }

    @Test
    void adobeOhneJfif_bleibtMoeglich_undJfifAufEinerKomponenteIstOhneFolge() throws DateiAbgelehnt {
        for (int umwandlung : new int[] {0, 1}) {
            Kernbild k = angenommen(JPG, farbeMit(KENNUNG_123, false, umwandlung).bytes());
            festesApp14(k, umwandlung);
        }
        Jpeg grauMitAlles = grau();
        grauMitAlles.nachSoi(BildBaukasten.jfif(), 0);
        grauMitAlles.nachSoi(BildBaukasten.adobe(0), 0);
        assertArrayEquals(grau().bytes(), angenommen(JPG, grauMitAlles.bytes()).kernbytes());
    }

    @Test
    void einApp0AusserhalbVonJfifOderZuKurz_zaehltNichtAlsJfif() throws DateiAbgelehnt {
        Jpeg kurz = farbeMit(KENNUNG_RGB, false);
        kurz.nachSoi(BildBaukasten.app(0, "JFIF", b(1, 1)), 0); // "JFIF" + Ende + 2 Byte: unter 14 Byte
        angenommen(JPG, kurz.bytes());
        Jpeg anders = farbeMit(KENNUNG_RGB, false);
        anders.nachSoi(BildBaukasten.app(0, "JFXX", new byte[9]), 0);
        angenommen(JPG, anders.bytes());
    }

    // ------------------------------------------------------------------------------------------- Markergang

    @Test
    void markerDieNichtVorkommenDuerfen_sindM7() {
        for (int marker : new int[] {0x00, 0x01, 0x02, 0x7F, 0xBF, 0xD0, 0xD3, 0xD7, 0xD8}) {
            Jpeg j = grau();
            j.nachSoi(Segment.leer(marker), 0);
            assertEquals(M7, meldung(JPG, j.bytes()), "Marker " + Integer.toHexString(marker));
        }
    }

    @Test
    void streuendeBytesZwischenAbschnitten_sindM7() {
        Jpeg j = grau();
        j.nachSoi(Segment.von(COM, new byte[0]).mitDaten(b(0x12)), 0);
        assertEquals(M7, meldung(JPG, j.bytes()));
    }

    @Test
    void abschnittslaenge_unter2_oderUeberDasDateiendeHinaus_istM7() {
        for (int laenge : new int[] {0, 1}) {
            Jpeg j = grau();
            j.nachSoi(Segment.von(COM, new byte[0]).mitLaenge(laenge), 0);
            assertEquals(M7, meldung(JPG, j.bytes()), "Laenge " + laenge);
        }
        assertEquals(M7, meldung(JPG, b(0xFF, 0xD8, 0xFF, COM, 0xFF, 0xFF)), "Laenge 65535 am Dateiende");
        assertEquals(M7, meldung(JPG, b(0xFF, 0xD8, 0xFF, COM, 0x00)), "das Laengenfeld ist abgeschnitten");
        assertEquals(M7, meldung(JPG, b(0xFF, 0xD8, 0xFF, COM)), "ein Marker ohne Laengenfeld am Ende");
        Jpeg zuKurz = grau();
        zuKurz.nachSoi(Segment.von(COM, new byte[4]).mitLaenge(7), 0); // fuenf Byte Nutzlast behauptet, vier da
        assertEquals(M7, meldung(JPG, zuKurz.bytes()), "die Laenge reicht ueber den naechsten Marker");
    }

    @Test
    void jedeAbschneidung_istM7_dennEoiFehlt() {
        byte[] d = Jpeg.progressiv(KLEIN, KLEIN, 3).bytes();
        for (int laenge = 0; laenge < d.length; laenge++) {
            assertEquals(M7, meldung(JPG, Arrays.copyOf(d, laenge)), "abgeschnitten auf " + laenge);
        }
    }

    @Test
    void ohneEoiOhneSosOhneSof_istM7() {
        assertEquals(M7, meldung(JPG, grau().entferne(EOI).bytes()), "kein EOI");
        assertEquals(M7, meldung(JPG, b(0xFF, 0xD8, 0xFF, 0xD9)), "nur SOI und EOI");
        Jpeg ohneScan = grau();
        ohneScan.entferne(SOS);
        assertEquals(M7, meldung(JPG, ohneScan.bytes()), "kein Scan");
    }

    @Test
    void fuellbytesVorMarkernUndVorEoi_sindErlaubtUndEntfallen() throws DateiAbgelehnt {
        Jpeg j = grau();
        j.segmente.add(j.segmente.size() - 1, Segment.leer(0xFF));
        j.segmente.add(j.segmente.size() - 1, Segment.leer(0xFF));
        j.segmente.add(1, Segment.leer(0xFF));
        byte[] d = j.bytes();
        Kernbild k = angenommen(JPG, d);
        assertArrayEquals(grau().bytes(), k.kernbytes(), "die Fuellbytes sind nicht in den Kernbytes");
    }

    @Test
    void abschnitte_hoechstens10000_10001SindM7() throws DateiAbgelehnt {
        int basis = BildRohleser.jpegAbschnitte(grau().bytes()).size(); // DQT, SOF, DHT, DHT, SOS, EOI (ohne SOI)
        assertEquals(6, basis);
        assertEquals(10_000, JpegPruefung.MAX_ABSCHNITTE);
        Jpeg genau = grau();
        genau.segmente.addAll(1, Collections.nCopies(JpegPruefung.MAX_ABSCHNITTE - basis, BildBaukasten.com("x")));
        Kernbild k = angenommen(JPG, genau.bytes());
        assertArrayEquals(grau().bytes(), k.kernbytes(), "die Kommentare entfallen");
        Jpeg eins = grau();
        eins.segmente.addAll(1, Collections.nCopies(JpegPruefung.MAX_ABSCHNITTE - basis + 1,
                BildBaukasten.com("x")));
        assertEquals(M7, meldung(JPG, eins.bytes()));
    }

    @Test
    void scans_hoechstens64_65SindM7() throws DateiAbgelehnt {
        assertEquals(64, JpegPruefung.MAX_SCANS);
        assertEquals(M7, meldung(JPG, mitScans(JpegPruefung.MAX_SCANS + 1)));
        angenommen(JPG, mitScans(JpegPruefung.MAX_SCANS));
    }

    /** Ein progressives Graubild mit genau {@code n} Scans (die Wechselanteile werden wiederholt). */
    private static byte[] mitScans(int n) {
        Jpeg j = Jpeg.progressiv(KLEIN, KLEIN, 1);
        int vorhanden = BildRohleser.anzahlJpeg(BildRohleser.jpegAbschnitte(j.bytes()), SOS);
        Segment ac = j.segmente.get(j.segmente.size() - 2);
        for (int i = vorhanden; i < n; i++) {
            j.segmente.add(j.segmente.size() - 1, ac);
        }
        return j.bytes();
    }

    // ------------------------------------------------------------------------------------------- Entropiedaten

    @Test
    void entropiedaten_gestopftesFFUndNeustartMarkerGehoerenDazu() throws DateiAbgelehnt {
        byte[] daten = b(1, 0xFF, 0x00, 2, 0xFF, 0xD3, 3, 0xFF, 0xD0, 0xFF, 0x00);
        byte[] d = mitDaten(grau(), daten);
        Kernbild k = angenommen(JPG, d);
        assertArrayEquals(d, k.kernbytes());
        assertEquals(1, BildRohleser.anzahlJpeg(BildRohleser.jpegAbschnitte(k.kernbytes()), SOS));
    }

    @Test
    void entropiedaten_einEoiDarinBeendetDasBild_nachihmWirdNichtsGelesen() throws DateiAbgelehnt {
        String marke = BildLeckStellen.marke(MARKE);
        Jpeg j = grau();
        byte[] d = mitDaten(j, cat(b(1, 2, 0xFF, 0xD9), l(marke)));
        Kernbild k = angenommen(JPG, d);
        assertFalse(BildRohleser.roh(k.kernbytes(), marke), "die Marke nach dem Bildende ist nicht uebernommen");
        assertTrue(k.kernbytes().length < d.length);
        pruefeKernbytes(k);
    }

    @Test
    void entropiedaten_fuellbytesVorDemMarker_undFFAmDateiende() throws DateiAbgelehnt {
        Jpeg j = grau();
        j.entferne(EOI);
        byte[] mitFuell = mitDaten(j, b(1, 2, 0xFF, 0xFF, 0xFF, 0xD9));
        Kernbild k = angenommen(JPG, mitFuell);
        assertEquals(0xD9, k.kernbytes()[k.kernbytes().length - 1] & 0xFF);
        Jpeg ohneEnde = grau();
        ohneEnde.entferne(EOI);
        assertEquals(M7, meldung(JPG, mitDaten(ohneEnde, b(1, 2, 0xFF))), "FF als letztes Byte");
        assertEquals(M7, meldung(JPG, mitDaten(ohneEnde, b(1, 2, 0xFF, 0xFF, 0xFF))), "nur Fuellbytes am Ende");
        assertEquals(M7, meldung(JPG, mitDaten(ohneEnde, b(1, 2, 3))), "Daten ohne Ende");
    }

    // ------------------------------------------------------------------------------------ Kernbytes, Metadaten

    @Test
    void alleAnwendungsabschnitteUndKommentare_entfallen_dieMarkeIstNichtInDenKernbytes() throws DateiAbgelehnt {
        String marke = BildLeckStellen.marke(MARKE);
        Jpeg j = grau();
        j.nachSoi(BildBaukasten.com(marke), 0);
        j.nachSoi(BildBaukasten.app(5, "Privat", l(marke)), 0);
        j.nachSoi(BildBaukasten.icc(BildBaukasten.iccProfil(marke)), 0);
        j.nachSoi(BildBaukasten.iptc(120, marke), 0);
        j.nachSoi(BildBaukasten.xmp("<x:xmpmeta xmlns:x=\"adobe:ns:meta/\">" + marke + "</x:xmpmeta>"), 0);
        j.nachSoi(BildBaukasten.exif(BildBaukasten.tiff(List.of(Eintrag.text(0x010E, marke)), List.of(), List.of(),
                null)), 0);
        j.nachSoi(BildBaukasten.jfif(), 0);
        j.nachSoi(Segment.von(0xDC, b(0, 5)), 0); // DNL
        j.anhaengen(l("Ende-der-Bilddaten "));
        j.anhaengen(l(marke));
        byte[] d = j.bytes();
        assertTrue(BildRohleser.roh(d, marke), "die Marke steht in der Datei");
        Kernbild k = angenommen(JPG, d);
        assertFalse(BildRohleser.roh(k.kernbytes(), marke));
        assertArrayEquals(grau().bytes(), k.kernbytes());
        pruefeKernbytes(k);
    }

    @Test
    void zweitesBildNachEoi_wirdNichtGelesen_dieMassesindDieDesErsten() throws DateiAbgelehnt {
        String marke = BildLeckStellen.marke(MARKE);
        byte[] zweites = Jpeg.baseline(KLEIN * 2, KLEIN * 2, 1).nachSoi(BildBaukasten.com(marke), 0).bytes();
        Kernbild k = angenommen(JPG, cat(grau().bytes(), zweites));
        assertEquals(KLEIN, k.breite());
        assertFalse(BildRohleser.roh(k.kernbytes(), marke));
        assertArrayEquals(grau().bytes(), k.kernbytes());
    }

    @Test
    void kernbytesSindEineKopie_dieEingabeBleibtUnveraendert() throws DateiAbgelehnt {
        Jpeg j = grau();
        j.nachSoi(BildBaukasten.com("Pruefbild"), 0);
        byte[] d = j.bytes();
        byte[] vorher = d.clone();
        Kernbild k = angenommen(JPG, d);
        assertArrayEquals(vorher, d, "die Pruefung veraendert die Eingabe nicht");
        VorpruefungHilfe.istKopie(d, k);
    }

    @Test
    void markerlisteDerKernbytes_einfarbigOhneApp14_dreifarbigMitAdobe() throws DateiAbgelehnt {
        // die Liste der Abschnitte beginnt hinter dem SOI
        assertEquals(List.of(0xDB, 0xC0, 0xC4, 0xC4, SOS, EOI), jpegMarker(angenommen(JPG,
                grau().bytes()).kernbytes()));
        Kernbild mitAdobe = angenommen(JPG, farbeMitApp14(adobeMit(12, 1)));
        assertEquals(List.of(APP14, 0xDB, 0xC0, 0xC4, 0xC4, 0xC4, 0xC4, SOS, EOI), jpegMarker(mitAdobe.kernbytes()));
    }

    // ------------------------------------------------------------------------------- Frist, Robustheit, Zeit

    @Test
    void abgelaufeneFrist_wirftDieUngepruefteAbgelaufen_ohneTextUndUrsache() {
        byte[] d = grau().bytes();
        Frist.Abgelaufen e = assertThrows(Frist.Abgelaufen.class, () -> JpegPruefung.pruefen(d, Frist.ab(0)));
        assertNull(e.getMessage());
        assertNull(e.getCause());
        assertEquals(0, e.getStackTrace().length, "kein Stapel");
    }

    @Test
    void jedeEinzelneBytefaelschungEndetMitKernbildOderM7OderM23_nieMitEinerAnderenAusnahme() {
        Jpeg j = farbe();
        j.nachSoi(BildBaukasten.adobe(1), 0);
        j.nachSoi(BildBaukasten.com("Pruefbild"), 0);
        byte[] d = j.bytes();
        int angenommen = 0;
        int abgelehnt = 0;
        for (int i = 0; i < d.length; i++) {
            for (int wert : new int[] {0x00, 0xFF, 0x80}) {
                byte[] f = d.clone();
                f[i] = (byte) wert;
                try {
                    JpegPruefung.pruefen(f, VorpruefungHilfe.frist(60));
                    angenommen++;
                } catch (DateiAbgelehnt e) {
                    assertTrue(e.grund() == Ablehnung.UNGUELTIG || e.grund() == Ablehnung.BILDMASSE, "" + e.grund());
                    abgelehnt++;
                }
            }
        }
        assertTrue(abgelehnt > 0, "Faelschungen werden abgelehnt");
        assertTrue(angenommen > 0, "einige Faelschungen veraendern das Bild nur: " + angenommen);
    }

    @Test
    void laufzeit_dieDoppelteGroesseBrauchtHoechstens2Komma5MalSoLang() throws Throwable {
        byte[] halb = mitDaten(grau(), fuellen(8 * MIB));
        byte[] voll = mitDaten(grau(), fuellen(16 * MIB));
        long zeitHalb = VorpruefungHilfe.kleinsteZeit(5, () -> JpegPruefung.pruefen(halb, VorpruefungHilfe.frist(60)));
        long zeitVoll = VorpruefungHilfe.kleinsteZeit(5, () -> JpegPruefung.pruefen(voll, VorpruefungHilfe.frist(60)));
        assertTrue(zeitVoll <= LINEAR_FAKTOR * zeitHalb, "halb " + zeitHalb + " ns, doppelt " + zeitVoll + " ns");
    }

    private static byte[] fuellen(int n) {
        byte[] daten = new byte[n];
        Arrays.fill(daten, (byte) 0x55);
        return daten;
    }

}
