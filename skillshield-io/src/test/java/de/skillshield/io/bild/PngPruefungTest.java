package de.skillshield.io.bild;

import static de.skillshield.io.bild.BildBaukasten.b;
import static de.skillshield.io.bild.BildBaukasten.cat;
import static de.skillshield.io.bild.BildBaukasten.l;
import static de.skillshield.io.bild.VorpruefungHilfe.angenommen;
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
import de.skillshield.io.bild.BildBaukasten.Block;
import de.skillshield.io.bild.BildBaukasten.Png;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Die Vorpruefung von PNG-Dateien (datei-import-screenshots T-6, D-20, N-6; AK-2, AK-8, AK-9, AK-11, AK-12, AK-14,
 * AK-36, AK-38): gueltige Varianten mit ihren Massen, jede Regel des Kopfes, der Bloecke und der Bilddaten mit einer
 * eigenen Datei, die Kernbytes ohne Metadaten und ohne Bytes nach dem Ende, die Grenzen an der Grenze und an der Grenze
 * plus eins, Verhalten bei jedem Abschneiden und jeder Bytefaelschung, Frist und Laufzeit. Alle Dateien sind
 * synthetisch aus Bytes gebaut ({@link BildBaukasten}), die Marke steht nur in Bloecken, die verworfen werden.
 */
class PngPruefungTest {

    private static final String PNG = "png";
    private static final int MARKE = 150;
    private static final int FALSCHE_CRC = 0x12345678;
    private static final int KLEIN = 24;
    private static final int M7 = Ablehnung.UNGUELTIG.nummer();
    private static final int M23 = Ablehnung.BILDMASSE.nummer();
    private static final long ZWEI_HOCH_31 = 1L << 31;
    private static final int MIB = 1 << 20;
    private static final int SIEBEN_MIT_ZEILEN = 7;
    private static final double LINEAR_FAKTOR = 2.5;

    private static byte[] kleinesGrau() {
        return Png.grau(KLEIN, KLEIN).bytes();
    }

    private static Block ihdr(long breite, long hoehe, int farbtyp, int bittiefe, int kompression, int filter,
            int verschraenkung) {
        return Block.von("IHDR", BildBaukasten.ihdr(breite, hoehe, farbtyp, bittiefe, kompression, filter,
                verschraenkung));
    }

    // ------------------------------------------------------------------------------------------ gueltige Dateien

    @Test
    void alleGueltigenFarbtypenBittiefenUndVerschraenkungen_werdenAngenommen_dieKernbytesSindDieDatei()
            throws DateiAbgelehnt {
        int[][] paare = {{0, 1}, {0, 2}, {0, 4}, {0, 8}, {0, 16}, {2, 8}, {2, 16}, {3, 1}, {3, 2}, {3, 4}, {3, 8},
            {4, 8}, {4, 16}, {6, 8}, {6, 16}};
        for (int verschraenkung = 0; verschraenkung <= 1; verschraenkung++) {
            for (int[] p : paare) {
                byte[] d = Png.neu(37, 23, p[0], p[1], verschraenkung).bytes();
                String was = "Farbtyp " + p[0] + ", Bittiefe " + p[1] + ", Verschraenkung " + verschraenkung;
                Kernbild k = angenommen(PNG, d);
                assertEquals(Kernbild.Art.PNG, k.art(), was);
                assertEquals(37, k.breite(), was);
                assertEquals(23, k.hoehe(), was);
                assertArrayEquals(d, k.kernbytes(), was + ": nichts ausser den Kernbloecken");
                pruefeKernbytes(k);
            }
        }
    }

    @Test
    void sollLaenge_stimmtMitDemUnabhaengigenBaukastenUeberein_auchBeiWinzigenAdam7Bildern() {
        int[][] paare = {{0, 1}, {0, 16}, {2, 8}, {2, 16}, {3, 4}, {4, 8}, {6, 16}};
        int pruefungen = 0;
        for (int w = 1; w <= 12; w++) {
            for (int h = 1; h <= 12; h++) {
                for (int[] p : paare) {
                    for (int verschraenkung = 0; verschraenkung <= 1; verschraenkung++) {
                        long[][] durchgaenge = PngPruefung.durchgaenge(w, h, p[0], p[1], verschraenkung);
                        long summe = 0;
                        for (long[] d : durchgaenge) {
                            assertTrue(d[0] > 1 && d[1] > 0, "kein leerer Durchgang");
                            summe += d[0] * d[1];
                        }
                        assertEquals(BildBaukasten.sollLaenge(w, h, p[0], p[1], verschraenkung), summe,
                                w + "x" + h + " " + p[0] + "/" + p[1] + "/" + verschraenkung);
                        assertTrue(durchgaenge.length <= (verschraenkung == 0 ? 1 : SIEBEN_MIT_ZEILEN));
                        pruefungen++;
                    }
                }
            }
        }
        assertEquals(12 * 12 * paare.length * 2, pruefungen);
        assertEquals(1, PngPruefung.durchgaenge(1, 1, 0, 8, 1).length, "ein Pixel: nur der erste Durchgang");
    }

    @Test
    void idatInVielenTeilen_auchInEinzelnenBytesUndMitLeerenTeilen_wirdAngenommen() throws DateiAbgelehnt {
        Png p = Png.neu(KLEIN, KLEIN, 2, 8);
        byte[] zlib = p.bloecke.get(p.erster("IDAT")).daten();
        Png einzeln = Png.neu(KLEIN, KLEIN, 2, 8);
        int stelle = einzeln.erster("IDAT");
        einzeln.bloecke.remove(stelle);
        List<Block> teile = new ArrayList<>();
        for (int i = 0; i < zlib.length; i++) {
            teile.add(Block.von("IDAT", new byte[] {zlib[i]}));
            if (i % 5 == 0) {
                teile.add(Block.von("IDAT", new byte[0]));
            }
        }
        einzeln.bloecke.addAll(stelle, teile);
        byte[] d = einzeln.bytes();
        Kernbild k = angenommen(PNG, d);
        assertArrayEquals(d, k.kernbytes());
        assertEquals(KLEIN, k.breite());
    }

    // ------------------------------------------------------------------------------------------------- Kennung

    @Test
    void kennungMussAnByte0StehenUndVollstaendigSein() {
        byte[] d = kleinesGrau();
        assertEquals(M7, meldung(PNG, new byte[0]));
        assertEquals(M7, meldung(PNG, Arrays.copyOf(d, 7)));
        assertEquals(M7, meldung(PNG, cat(b(0), d)));
        byte[] falsch = d.clone();
        falsch[7] ^= 1;
        assertEquals(M7, meldung(PNG, falsch));
        falsch = d.clone();
        falsch[0] = 0x59;
        assertEquals(M7, meldung(PNG, falsch));
        assertEquals(M7, meldung(PNG, l("%PDF-1.4 kein Bild")));
    }

    // ------------------------------------------------------------------------------------------ Masse (M-23)

    @Test
    void masseAusserhalbDerGrenzen_sindM23_ohneDassEtwasEntpacktWird() {
        long[][] masse = {{19, 20}, {20, 19}, {10_001, 20}, {20, 10_001}, {5001, 5000}, {5101, 4901},
            {100_000, 100_000}, {ZWEI_HOCH_31, 20}, {20, ZWEI_HOCH_31}, {0xFFFFFFFFL, 0xFFFFFFFFL}, {1, 1}};
        for (long[] m : masse) {
            Png p = Png.grau(20, 20);
            p.ersetze("IHDR", ihdr(m[0], m[1], 0, 8, 0, 0, 0));
            // Die Bilddaten sind eine Bombe: Wuerde sie entpackt, wuerde die Meldung M-7 statt M-23
            p.ersetze("IDAT", Block.von("IDAT", BildBaukasten.zlibNullen(16L * MIB)));
            assertEquals(M23, meldung(PNG, p.bytes()), m[0] + " x " + m[1]);
        }
    }

    @Test
    void breiteOderHoeheNull_istM7_nichtM23() {
        for (long[] m : new long[][] {{0, 20}, {20, 0}, {0, 0}}) {
            Png p = Png.grau(20, 20);
            p.ersetze("IHDR", ihdr(m[0], m[1], 0, 8, 0, 0, 0));
            assertEquals(M7, meldung(PNG, p.bytes()), m[0] + " x " + m[1]);
        }
    }

    @Test
    void kleinsteGueltigeMasse_20x20_werdenAngenommen() throws DateiAbgelehnt {
        Kernbild k = angenommen(PNG, Png.grau(20, 20).bytes());
        assertEquals(20, k.breite());
        assertEquals(20, k.hoehe());
    }

    // --------------------------------------------------------------------------------------------- Kopfblock

    @Test
    void kopfblock_laengeUndReihenfolge() {
        Png laenge12 = Png.grau(KLEIN, KLEIN);
        laenge12.ersetze("IHDR", Block.von("IHDR", Arrays.copyOf(BildBaukasten.ihdr(KLEIN, KLEIN, 0, 8, 0, 0, 0), 12)));
        assertEquals(M7, meldung(PNG, laenge12.bytes()));
        Png laenge0 = Png.grau(KLEIN, KLEIN);
        laenge0.ersetze("IHDR", Block.von("IHDR", new byte[0]));
        assertEquals(M7, meldung(PNG, laenge0.bytes()));
        Png zweiter = Png.grau(KLEIN, KLEIN);
        zweiter.bloecke.add(1, zweiter.bloecke.get(0));
        assertEquals(M7, meldung(PNG, zweiter.bytes()), "zwei IHDR");
        Png nichtErster = Png.grau(KLEIN, KLEIN);
        nichtErster.bloecke.add(0, Block.von("abcd", new byte[0]));
        assertEquals(M7, meldung(PNG, nichtErster.bytes()), "ein anderer Block vor dem IHDR");
        assertEquals(M7, meldung(PNG, Png.grau(KLEIN, KLEIN).entferne("IHDR").bytes()), "kein IHDR");
    }

    @Test
    void kompressionFilterUndVerschraenkung_nurDieWerteDerNorm() {
        int[][] falsch = {{1, 0, 0}, {255, 0, 0}, {0, 1, 0}, {0, 255, 0}, {0, 0, 2}, {0, 0, 255}};
        for (int[] f : falsch) {
            Png p = Png.grau(KLEIN, KLEIN);
            p.ersetze("IHDR", ihdr(KLEIN, KLEIN, 0, 8, f[0], f[1], f[2]));
            assertEquals(M7, meldung(PNG, p.bytes()), Arrays.toString(f));
        }
    }

    @Test
    void farbtypUndBittiefe_nurDiePaareDerNorm_jedesAndereIstM7() {
        int[] farbtypen = {0, 1, 2, 3, 4, 5, 6, 7, 255};
        int[] tiefen = {0, 1, 2, 3, 4, 5, 8, 16, 17, 255};
        int abgelehnt = 0;
        for (int ft : farbtypen) {
            for (int bt : tiefen) {
                if (paarErlaubt(ft, bt)) {
                    continue;
                }
                Png p = Png.grau(KLEIN, KLEIN);
                p.ersetze("IHDR", ihdr(KLEIN, KLEIN, ft, bt, 0, 0, 0));
                assertEquals(M7, meldung(PNG, p.bytes()), "Farbtyp " + ft + ", Bittiefe " + bt);
                abgelehnt++;
            }
        }
        assertEquals(farbtypen.length * tiefen.length - 15, abgelehnt, "15 erlaubte Paare der Norm");
    }

    private static boolean paarErlaubt(int ft, int bt) {
        return switch (ft) {
            case 0 -> List.of(1, 2, 4, 8, 16).contains(bt);
            case 2, 4, 6 -> bt == 8 || bt == 16;
            case 3 -> List.of(1, 2, 4, 8).contains(bt);
            default -> false;
        };
    }

    // ------------------------------------------------------------------------------ Blockaufbau, Pruefsummen

    @Test
    void jederBlockMitFalscherPruefsumme_istM7() {
        int zahl = reichesPng().bloecke.size();
        for (int i = 0; i < zahl; i++) {
            Png p = reichesPng();
            String typ = p.bloecke.get(i).typ();
            p.bloecke.set(i, p.bloecke.get(i).mitCrc(FALSCHE_CRC));
            assertEquals(M7, meldung(PNG, p.bytes()), "Block " + typ);
        }
    }

    /** Ein Bild mit Palette, Transparenz und Textblock: IHDR, PLTE, tRNS, tEXt, IDAT, IEND. */
    private static Png reichesPng() {
        Png p = Png.neu(KLEIN, KLEIN, 3, 2);
        p.nach("PLTE", Block.von("tRNS", b(255, 128, 0)));
        p.zusatz(BildBaukasten.tEXt("Titel", "Pruefbild"));
        return p;
    }

    @Test
    void transparenzMitLaengeNullBeiPalette_wirdAngenommen() throws DateiAbgelehnt {
        Png p = Png.neu(KLEIN, KLEIN, 3, 2);
        p.nach("PLTE", Block.von("tRNS", new byte[0]));
        Kernbild k = angenommen(PNG, p.bytes());
        assertTrue(VorpruefungHilfe.pngTypen(k.kernbytes()).contains("tRNS"));
    }

    @Test
    void blocktypNurAusVierBuchstaben_auchBeiNebenbloecken() {
        for (String typ : List.of("tE1t", "te-t", "te t", "te_t", "täxt", "TEX1", "0abc")) {
            Png p = Png.grau(KLEIN, KLEIN).zusatz(Block.von(typ, new byte[0]));
            assertEquals(M7, meldung(PNG, p.bytes()), typ);
        }
    }

    @Test
    void endeUndLuecken_keinIendKeinIdatIendMitDatenAbgeschnittenInJederLaenge() {
        assertEquals(M7, meldung(PNG, Png.grau(KLEIN, KLEIN).entferne("IEND").bytes()), "kein IEND");
        assertEquals(M7, meldung(PNG, Png.grau(KLEIN, KLEIN).entferne("IDAT").bytes()), "kein IDAT");
        Png iendMitDaten = Png.grau(KLEIN, KLEIN);
        iendMitDaten.bloecke.set(iendMitDaten.erster("IEND"), Block.von("IEND", b(1)));
        assertEquals(M7, meldung(PNG, iendMitDaten.bytes()), "IEND mit Laenge 1");
        byte[] d = Png.neu(KLEIN, KLEIN, 3, 2).zusatz(BildBaukasten.tEXt("Titel", "Pruefbild")).bytes();
        for (int laenge = 0; laenge < d.length; laenge++) {
            assertEquals(M7, meldung(PNG, Arrays.copyOf(d, laenge)), "abgeschnitten auf " + laenge);
        }
    }

    @Test
    void blocklaengeUeberDerDateiOderAb2Hoch31_istM7() {
        Png zuLang = Png.grau(KLEIN, KLEIN);
        int i = zuLang.erster("IDAT");
        long rest = zuLang.bloecke.get(i).daten().length;
        zuLang.bloecke.set(i, zuLang.bloecke.get(i).mitLaenge(rest + 1));
        assertEquals(M7, meldung(PNG, zuLang.bytes()), "Laenge um eins zu gross");
        for (long laenge : new long[] {Integer.MAX_VALUE, ZWEI_HOCH_31, 0xFFFFFFFFL}) {
            Png p = Png.grau(KLEIN, KLEIN);
            p.bloecke.set(p.erster("IDAT"), p.bloecke.get(p.erster("IDAT")).mitLaenge(laenge));
            assertEquals(M7, meldung(PNG, p.bytes()), "Laenge " + laenge);
        }
    }

    @Test
    void blockzahl_100000Gehen_100001SindM7() throws DateiAbgelehnt {
        int hoechstens = PngPruefung.MAX_BLOECKE;
        assertEquals(100_000, hoechstens);
        byte[] genau = mitNebenbloecken(hoechstens - 3);
        Kernbild k = angenommen(PNG, genau);
        assertEquals(KLEIN, k.breite());
        assertEquals(M7, meldung(PNG, mitNebenbloecken(hoechstens - 2)));
    }

    /** Ein Graubild (IHDR, IDAT, IEND) mit {@code n} leeren Nebenbloecken hinter dem IHDR. */
    private static byte[] mitNebenbloecken(int n) {
        Png p = Png.grau(KLEIN, KLEIN);
        p.bloecke.addAll(1, Collections.nCopies(n, Block.von("abcd", new byte[0])));
        return p.bytes();
    }

    // ------------------------------------------------------------------------------------------ PLTE und tRNS

    @Test
    void palette_regeln() throws DateiAbgelehnt {
        angenommen(PNG, Png.neu(KLEIN, KLEIN, 3, 8).bytes()); // 256 Eintraege bei Farbtyp 3, Bittiefe 8
        angenommen(PNG, Png.neu(KLEIN, KLEIN, 3, 1).bytes()); // 2 Eintraege bei Bittiefe 1
        angenommen(PNG, Png.neu(KLEIN, KLEIN, 2, 8).zusatz(Block.von("PLTE", BildBaukasten.palette(256))).bytes());
        assertEquals(M7, meldung(PNG, Png.neu(KLEIN, KLEIN, 2, 8)
                .zusatz(Block.von("PLTE", BildBaukasten.palette(257))).bytes()), "257 Eintraege");
        assertEquals(M7, meldung(PNG, Png.neu(KLEIN, KLEIN, 3, 1).ersetze("PLTE",
                Block.von("PLTE", BildBaukasten.palette(3))).bytes()), "3 Eintraege bei Bittiefe 1");
        assertEquals(M7, meldung(PNG, Png.neu(KLEIN, KLEIN, 3, 8).ersetze("PLTE",
                Block.von("PLTE", new byte[0])).bytes()), "leere Palette");
        for (int farbtyp : new int[] {0, 4}) {
            assertEquals(M7, meldung(PNG, Png.neu(KLEIN, KLEIN, farbtyp, 8)
                    .zusatz(Block.von("PLTE", BildBaukasten.palette(4))).bytes()), "Palette bei Farbtyp " + farbtyp);
        }
    }

    @Test
    void transparenz_regelnJeFarbtyp() throws DateiAbgelehnt {
        Kernbild grau = angenommen(PNG, Png.neu(KLEIN, KLEIN, 0, 8).zusatz(Block.von("tRNS", b(0, 5))).bytes());
        assertTrue(VorpruefungHilfe.pngTypen(grau.kernbytes()).contains("tRNS"), "tRNS bleibt in den Kernbytes");
        for (int laenge : new int[] {0, 1, 3, 6}) {
            assertEquals(M7, meldung(PNG, Png.neu(KLEIN, KLEIN, 0, 8)
                    .zusatz(Block.von("tRNS", new byte[laenge])).bytes()), "Grau, Laenge " + laenge);
        }
        angenommen(PNG, Png.neu(KLEIN, KLEIN, 2, 8).zusatz(Block.von("tRNS", new byte[6])).bytes());
        for (int laenge : new int[] {2, 5, 7}) {
            assertEquals(M7, meldung(PNG, Png.neu(KLEIN, KLEIN, 2, 8)
                    .zusatz(Block.von("tRNS", new byte[laenge])).bytes()), "RGB, Laenge " + laenge);
        }
        Png vier = Png.neu(KLEIN, KLEIN, 3, 2);
        vier.nach("PLTE", Block.von("tRNS", new byte[4]));
        angenommen(PNG, vier.bytes()); // genau so viele wie Palette-Eintraege
        Png fuenf = Png.neu(KLEIN, KLEIN, 3, 2);
        fuenf.nach("PLTE", Block.von("tRNS", new byte[5]));
        assertEquals(M7, meldung(PNG, fuenf.bytes()), "ein Eintrag mehr als die Palette");
    }

    @Test
    void transparenz_nurEinmal_nurVorDenBilddaten_beiPaletteNachDerPalette() {
        Png zweimal = Png.neu(KLEIN, KLEIN, 0, 8).zusatz(Block.von("tRNS", b(0, 5)));
        zweimal.zusatz(Block.von("tRNS", b(0, 6)));
        assertEquals(M7, meldung(PNG, zweimal.bytes()), "zweimal");
        Png nachIdat = Png.neu(KLEIN, KLEIN, 0, 8).nach("IDAT", Block.von("tRNS", b(0, 5)));
        assertEquals(M7, meldung(PNG, nachIdat.bytes()), "nach den Bilddaten");
        Png vorPalette = Png.neu(KLEIN, KLEIN, 3, 2).vor("PLTE", Block.von("tRNS", b(255)));
        assertEquals(M7, meldung(PNG, vorPalette.bytes()), "vor der Palette");
    }

    // -------------------------------------------------------------------------------------------- Bilddaten

    @Test
    void bilddaten_nichtLueckenlos_istM7() {
        Png p = Png.neu(KLEIN, KLEIN, 2, 8).idatTeile(2);
        p.bloecke.add(p.erster("IDAT") + 1, BildBaukasten.tEXt("Titel", "Pruefbild"));
        assertEquals(M7, meldung(PNG, p.bytes()));
        Png nachEnde = Png.neu(KLEIN, KLEIN, 2, 8).idatTeile(2);
        nachEnde.bloecke.add(nachEnde.letzter("IDAT") + 1, Block.von("IDAT", new byte[0]));
        nachEnde.bloecke.add(nachEnde.letzter("IDAT"), Block.von("abcd", new byte[0]));
        assertEquals(M7, meldung(PNG, nachEnde.bytes()), "ein weiterer IDAT nach einem anderen Block");
    }

    /** Rohdaten eines 24x24-Graubildes mit Filterbyte {@code filter} in der Zeile {@code zeile}. */
    private static byte[] rohGrau(int zeile, int filter, int zusatz) {
        byte[] roh = new byte[KLEIN * (KLEIN + 1) + zusatz];
        if (zeile >= 0) {
            roh[zeile * (KLEIN + 1)] = (byte) filter;
        }
        return roh;
    }

    private static byte[] mitRoh(byte[] zlib) {
        return Png.grau(KLEIN, KLEIN).ersetze("IDAT", Block.von("IDAT", zlib)).bytes();
    }

    @Test
    void filterbyte_jedeZeileMussNullBisVierHaben_auchInDerLetztenZeile() throws DateiAbgelehnt {
        for (int filter = 0; filter <= 4; filter++) {
            angenommen(PNG, mitRoh(BildBaukasten.zlib(rohGrau(KLEIN - 1, filter, 0))));
        }
        for (int zeile : new int[] {0, 1, KLEIN / 2, KLEIN - 1}) {
            for (int filter : new int[] {5, 17, 255}) {
                assertEquals(M7, meldung(PNG, mitRoh(BildBaukasten.zlib(rohGrau(zeile, filter, 0)))),
                        "Zeile " + zeile + ", Filterbyte " + filter);
            }
        }
    }

    @Test
    void laengeDerBilddaten_einByteWenigerOderMehrIstM7() throws DateiAbgelehnt {
        int soll = KLEIN * (KLEIN + 1);
        angenommen(PNG, mitRoh(BildBaukasten.zlib(new byte[soll])));
        assertEquals(M7, meldung(PNG, mitRoh(BildBaukasten.zlib(new byte[soll - 1]))), "ein Byte zu wenig");
        assertEquals(M7, meldung(PNG, mitRoh(BildBaukasten.zlib(new byte[soll + 1]))), "ein Byte zu viel");
        assertEquals(M7, meldung(PNG, mitRoh(BildBaukasten.zlib(new byte[0]))), "kein Byte");
    }

    @Test
    void bytesNachDemEndeDesZlibStroms_sindM7() {
        byte[] strom = BildBaukasten.zlib(new byte[KLEIN * (KLEIN + 1)]);
        assertEquals(M7, meldung(PNG, mitRoh(cat(strom, b(0)))), "ein Byte nach dem Strom");
        Png geteilt = Png.grau(KLEIN, KLEIN);
        int i = geteilt.erster("IDAT");
        geteilt.bloecke.set(i, Block.von("IDAT", strom));
        geteilt.bloecke.add(i + 1, Block.von("IDAT", b(1, 2, 3)));
        assertEquals(M7, meldung(PNG, geteilt.bytes()), "ein weiterer IDAT mit Inhalt nach dem Strom");
    }

    @Test
    void zlibStromOhneEnde_ohnePruefsummeOderMitFalscherPruefsumme_istM7() {
        byte[] strom = BildBaukasten.zlib(new byte[KLEIN * (KLEIN + 1)]);
        assertEquals(M7, meldung(PNG, mitRoh(Arrays.copyOf(strom, strom.length - 4))), "ohne Adler-32");
        assertEquals(M7, meldung(PNG, mitRoh(Arrays.copyOf(strom, strom.length - 1))), "Adler-32 abgeschnitten");
        byte[] falsch = strom.clone();
        falsch[falsch.length - 1] ^= 1;
        assertEquals(M7, meldung(PNG, mitRoh(falsch)), "falsche Adler-32");
        assertEquals(M7, meldung(PNG, mitRoh(b(0x78))), "nur ein Byte");
    }

    // ----------------------------------------------------------------------------- Bloecke, die entfallen

    @Test
    void unbekannterKritischerBlock_istM7_unbekannteNebenbloeckeEntfallen() throws DateiAbgelehnt {
        for (String typ : List.of("ABCD", "Abcd", "IDAX", "Plte")) {
            assertEquals(M7, meldung(PNG, Png.grau(KLEIN, KLEIN).zusatz(Block.von(typ, b(1))).bytes()), typ);
        }
        byte[] basis = kleinesGrau();
        Kernbild k = angenommen(PNG, Png.grau(KLEIN, KLEIN).zusatz(Block.von("aBCD", b(1, 2, 3))).bytes());
        assertArrayEquals(basis, k.kernbytes(), "ein unbekannter Nebenblock entfaellt");
    }

    @Test
    void alleBekanntenNebenbloeckeEntfallen_dieKernbytesSindDasBildOhneMetadaten() throws DateiAbgelehnt {
        Png p = Png.grau(KLEIN, KLEIN);
        BildBaukasten.bekannteNebenbloecke().forEach(p::zusatz);
        Kernbild k = angenommen(PNG, p.bytes());
        assertArrayEquals(kleinesGrau(), k.kernbytes());
        pruefeKernbytes(k);
    }

    @Test
    void markeInNebenbloeckenUndNachIend_stehtNichtInDenKernbytes() throws DateiAbgelehnt {
        String marke = BildLeckStellen.marke(MARKE);
        Png p = Png.grau(KLEIN, KLEIN);
        p.zusatz(BildBaukasten.tEXt("Titel", marke));
        p.zusatz(BildBaukasten.zTXt("Notiz", marke));
        p.zusatz(BildBaukasten.iTXt("Info", marke, true));
        p.zusatz(BildBaukasten.iTXt("Roh", marke, false));
        p.zusatz(Block.von("eXIf", l(marke)));
        p.anhaengen(l("Ende-der-Bilddaten "));
        p.anhaengen(l(marke));
        byte[] d = p.bytes();
        assertTrue(BildRohleser.roh(d, marke), "die Marke steht in der Datei");
        Kernbild k = angenommen(PNG, d);
        assertFalse(BildRohleser.roh(k.kernbytes(), marke), "die Marke steht nicht in den Kernbytes");
        assertArrayEquals(kleinesGrau(), k.kernbytes());
    }

    @Test
    void kernbytesSindEineKopie_dieEingabeBleibtUnveraendert() throws DateiAbgelehnt {
        byte[] d = Png.grau(KLEIN, KLEIN).zusatz(BildBaukasten.tEXt("Titel", "Pruefbild")).bytes();
        byte[] vorher = d.clone();
        Kernbild k = angenommen(PNG, d);
        assertArrayEquals(vorher, d, "die Pruefung veraendert die Eingabe nicht");
        VorpruefungHilfe.istKopie(d, k);
    }

    // ---------------------------------------------------------------------------- komprimierte Nebenbloecke

    private static Block iccp(long entpackt) {
        return Block.von("iCCP", cat(l("Profil"), b(0, 0), BildBaukasten.zlibNullen(entpackt)));
    }

    @Test
    void komprimierteNebenbloecke_einKaputterStromBleibtOhneFolge() throws DateiAbgelehnt {
        byte[] garbage = cat(l("Profil"), b(0, 0), b(1, 2, 3, 4, 5, 6, 7, 8));
        Kernbild k = angenommen(PNG, Png.grau(KLEIN, KLEIN).zusatz(Block.von("iCCP", garbage)).bytes());
        assertArrayEquals(kleinesGrau(), k.kernbytes(), "der Block wird verworfen");
        byte[] ohneEnde = cat(l("Profil"), b(0, 0));
        angenommen(PNG, Png.grau(KLEIN, KLEIN).zusatz(Block.von("iCCP", ohneEnde)).bytes());
        angenommen(PNG, Png.grau(KLEIN, KLEIN).zusatz(Block.von("zTXt", b(65, 66))).bytes());
        angenommen(PNG, Png.grau(KLEIN, KLEIN).zusatz(Block.von("iTXt", b(65, 0, 1))).bytes());
    }

    @Test
    void summeAllerKomprimiertenNebenbloecke_64MiBGehen_einByteMehrIstM7() throws DateiAbgelehnt {
        assertEquals(64L * MIB, PngPruefung.MAX_NEBENBLOECKE_GESAMT);
        assertEquals(16 * MIB, PngPruefung.MAX_NEBENBLOCK);
        Block gross = iccp(PngPruefung.MAX_NEBENBLOCK);
        Png genau = Png.grau(KLEIN, KLEIN);
        for (int i = 0; i < 4; i++) {
            genau.zusatz(gross);
        }
        angenommen(PNG, genau.bytes());
        Png ueber = Png.grau(KLEIN, KLEIN);
        for (int i = 0; i < 4; i++) {
            ueber.zusatz(gross);
        }
        ueber.zusatz(iccp(1));
        assertEquals(M7, meldung(PNG, ueber.bytes()), "64 MiB und ein Byte");
    }

    // ----------------------------------------------------------------------------------- Frist, Robustheit

    @Test
    void abgelaufeneFrist_wirftDieUngepruefteAbgelaufen_ohneTextUndUrsache() {
        byte[] d = kleinesGrau();
        Frist.Abgelaufen e = assertThrows(Frist.Abgelaufen.class, () -> PngPruefung.pruefen(d, Frist.ab(0)));
        assertNull(e.getMessage());
        assertNull(e.getCause());
        assertEquals(0, e.getStackTrace().length, "kein Stapel");
    }

    @Test
    void jedeEinzelneBytefaelschungEndetMitKernbildOderM7OderM23_nieMitEinerAnderenAusnahme() {
        byte[] d = Png.neu(KLEIN, KLEIN, 3, 2).zusatz(BildBaukasten.tEXt("Titel", "Pruefbild")).bytes();
        int angenommen = 0;
        int abgelehnt = 0;
        for (int i = 0; i < d.length; i++) {
            for (int wert : new int[] {0x00, 0xFF, 0x80}) {
                byte[] f = d.clone();
                f[i] = (byte) wert;
                try {
                    PngPruefung.pruefen(f, VorpruefungHilfe.frist(60));
                    angenommen++;
                } catch (DateiAbgelehnt e) {
                    assertTrue(e.grund() == Ablehnung.UNGUELTIG || e.grund() == Ablehnung.BILDMASSE, "" + e.grund());
                    abgelehnt++;
                }
            }
        }
        assertTrue(abgelehnt > angenommen, "die meisten Faelschungen werden abgelehnt: " + abgelehnt);
        assertTrue(angenommen > 0, "einige Faelschungen veraendern das Bild nur");
    }

    // ------------------------------------------------------------------------------------------- Linearitaet

    @Test
    void laufzeit_dieDoppelteGroesseBrauchtHoechstens2Komma5MalSoLang() throws Throwable {
        byte[] gross = BoeseBilder.alle().stream().filter(x -> x.name().equals("masse-5000x5000-png")).findFirst()
                .orElseThrow().datei().get();
        byte[] halb = Png.grau(5000, 2500).bytes();
        long zeitHalb = VorpruefungHilfe.kleinsteZeit(5, () -> PngPruefung.pruefen(halb, VorpruefungHilfe.frist(60)));
        long zeitGross = VorpruefungHilfe.kleinsteZeit(5, () -> PngPruefung.pruefen(gross,
                VorpruefungHilfe.frist(60)));
        assertTrue(zeitGross <= LINEAR_FAKTOR * zeitHalb, "halb " + zeitHalb + " ns, doppelt " + zeitGross + " ns");
    }

    @Test
    void laufzeit_dieDoppelteBlockzahlBrauchtHoechstens2Komma5MalSoLang() throws Throwable {
        byte[] wenig = mitNebenbloecken(40_000);
        byte[] viel = mitNebenbloecken(80_000);
        long zeitWenig = VorpruefungHilfe.kleinsteZeit(5, () -> PngPruefung.pruefen(wenig,
                VorpruefungHilfe.frist(60)));
        long zeitViel = VorpruefungHilfe.kleinsteZeit(5, () -> PngPruefung.pruefen(viel,
                VorpruefungHilfe.frist(60)));
        assertTrue(zeitViel <= LINEAR_FAKTOR * zeitWenig, "wenig " + zeitWenig + " ns, viel " + zeitViel + " ns");
    }
}
