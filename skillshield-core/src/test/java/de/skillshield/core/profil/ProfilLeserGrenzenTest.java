package de.skillshield.core.profil;

import static de.skillshield.core.profil.ProfilLeserHilfen.KOPF;
import static de.skillshield.core.profil.ProfilLeserHilfen.PRUEFSUMME;
import static de.skillshield.core.profil.ProfilLeserHilfen.aufGroesse;
import static de.skillshield.core.profil.ProfilLeserHilfen.bytes;
import static de.skillshield.core.profil.ProfilLeserHilfen.fehler;
import static de.skillshield.core.profil.ProfilLeserHilfen.fehlerListe;
import static de.skillshield.core.profil.ProfilLeserHilfen.lesen;
import static de.skillshield.core.profil.ProfilLeserHilfen.utf8;
import static de.skillshield.core.profil.ProfilLeserHilfen.zeichen;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Obergrenzen und Fehlerzahl der Profilpruefung (Anforderung AK-5, AK-19, AK-21; Plan 1.6): 262 144 und 262 145 Byte,
 * 512 und 513 Zeichen je Zeile, 2 000 und 2 001 Eintraege, hoechstens zehn gemeldete Fehler aufsteigend nach Zeile
 * plus der Hinweis auf weitere. Die Meldungen nennen nur Nummern, nie Dateiinhalt.
 */
class ProfilLeserGrenzenTest {

    private static final String BASIS = KOPF + "[PROGRAMM]\nwort = Abcde\n";
    private static final byte[] BOM = bytes(0xEF, 0xBB, 0xBF);

    // ------------------------------------------------------------------ Dateigroesse

    @Test
    void konstantenSindDieGrenzenDerAnforderung() {
        assertEquals(262_144, ProfilLeser.MAX_BYTES);
        assertEquals(512, ProfilLeser.MAX_ZEILE);
        assertEquals(2_000, ProfilLeser.MAX_EINTRAEGE);
        assertEquals(10, ProfilLeser.MAX_GEMELDET);
    }

    @Test
    void ak19_dateiMitGenau262144Byte_laedt() {
        byte[] daten = aufGroesse(BASIS, ProfilLeser.MAX_BYTES);
        assertEquals(262_144, daten.length);
        ProfilZustand z = lesen(daten);
        assertEquals(ProfilZustand.Art.GELADEN, z.art());
        assertEquals(1, z.eintraege());
    }

    @Test
    void ak19_dateiMit262145Byte_wirdAlsZuGrossAbgelehnt_ohneZeilennummer() {
        byte[] daten = aufGroesse(BASIS, ProfilLeser.MAX_BYTES + 1);
        assertEquals(262_145, daten.length);
        ProfilZustand z = lesen(daten);
        assertEquals(ProfilZustand.Art.FEHLERHAFT, z.art());
        assertEquals(List.of("0:DATEI_ZU_GROSS"), fehlerListe(z));
        assertFalse(z.weitereFehler());
        assertEquals(0, z.fehler().get(0).zeile());
    }

    @Test
    void ak19_dasBomZaehltZurDateigroesse() {
        assertEquals(ProfilZustand.Art.GELADEN,
                lesen(bytes(BOM, aufGroesse(BASIS, ProfilLeser.MAX_BYTES - 3))).art());
        assertEquals(List.of("0:DATEI_ZU_GROSS"),
                fehlerListe(lesen(bytes(BOM, aufGroesse(BASIS, ProfilLeser.MAX_BYTES - 2)))));
    }

    @Test
    void ak19_eineZuGrosseDateiMeldetNurZuGross_auchWennIhrInhaltUngueltigIst() {
        byte[] ungueltig = new byte[ProfilLeser.MAX_BYTES + 1];
        Arrays.fill(ungueltig, (byte) 0xFF);
        assertEquals(List.of("0:DATEI_ZU_GROSS"), fehlerListe(lesen(ungueltig)));
        byte[] gross = new byte[4_000_000];
        Arrays.fill(gross, (byte) 0x0A);
        assertEquals(List.of("0:DATEI_ZU_GROSS"), fehlerListe(lesen(gross)));
        // genau an der Grenze wird der Inhalt dagegen geprueft
        byte[] anGrenze = new byte[ProfilLeser.MAX_BYTES];
        Arrays.fill(anGrenze, (byte) 0xFF);
        assertEquals(List.of("1:UNGUELTIGES_ZEICHEN"), fehlerListe(lesen(anGrenze)));
    }

    @Test
    void leereDateiUndNurBom_sindKopfangabeFehler() {
        assertEquals(List.of("1:KOPFANGABE"), fehlerListe(lesen(new byte[0])));
        assertEquals(List.of("1:KOPFANGABE"), fehlerListe(lesen(BOM)));
    }

    // ------------------------------------------------------------------ Zeilenlaenge

    private static String kommentar(int zeichen) {
        return "#" + "x".repeat(zeichen - 1);
    }

    @Test
    void ak19_zeileMit512Zeichen_istGueltig_mit513Zeichen_zuLang() {
        assertEquals(ProfilZustand.Art.GELADEN, lesen(BASIS + kommentar(512) + "\n").art());
        assertEquals(List.of("5:ZEILE_ZU_LANG"), fehler(BASIS + kommentar(513) + "\n"));
        assertEquals(List.of("5:ZEILE_ZU_LANG"), fehler(BASIS + kommentar(5_000) + "\n"));
    }

    @Test
    void ak19_zeileOhneZeilenendeAmDateiende_wirdGleichGezaehlt() {
        assertEquals(ProfilZustand.Art.GELADEN, lesen(BASIS + kommentar(512)).art());
        assertEquals(List.of("5:ZEILE_ZU_LANG"), fehler(BASIS + kommentar(513)));
    }

    @Test
    void ak19_dasZeilenendeZaehltNichtMit_crLfAuchNicht() {
        String basis = BASIS.replace("\n", "\r\n");
        assertEquals(ProfilZustand.Art.GELADEN, lesen(basis + kommentar(512) + "\r\n").art());
        assertEquals(ProfilZustand.Art.GELADEN, lesen(basis + kommentar(512) + "\r").art());
        assertEquals(List.of("5:ZEILE_ZU_LANG"), fehler(basis + kommentar(513) + "\r\n"));
    }

    @Test
    void ak19_gezaehltWirdInCodepoints_nichtInBytesOderUtf16Einheiten() {
        String zwei = "#" + zeichen(0xE4).repeat(511);
        String vier = "#" + zeichen(0x1F600).repeat(511);
        assertEquals(ProfilZustand.Art.GELADEN, lesen(BASIS + zwei + "\n").art());
        assertEquals(ProfilZustand.Art.GELADEN, lesen(BASIS + vier + "\n").art());
        assertEquals(List.of("5:ZEILE_ZU_LANG"), fehler(BASIS + zwei + zeichen(0xE4) + "\n"));
        assertEquals(List.of("5:ZEILE_ZU_LANG"), fehler(BASIS + vier + zeichen(0x1F600) + "\n"));
    }

    @Test
    void ak19_fuehrendeUndNachlaufendeLeerzeichenZaehlenZurZeilenlaenge() {
        assertEquals(ProfilZustand.Art.GELADEN, lesen(BASIS + "   " + kommentar(509) + "\n").art());
        assertEquals(List.of("5:ZEILE_ZU_LANG"), fehler(BASIS + "   " + kommentar(510) + "\n"));
        assertEquals(ProfilZustand.Art.GELADEN, lesen(BASIS + kommentar(500) + " ".repeat(12) + "\n").art());
        assertEquals(List.of("5:ZEILE_ZU_LANG"), fehler(BASIS + kommentar(500) + " ".repeat(13) + "\n"));
    }

    @Test
    void ak19_einEintragMit512Zeichen_istGueltig_mit513Zeichen_zuLang() {
        String liste = "a,".repeat(250) + "a";
        String zeile = "kontext = " + liste + " ";
        assertEquals(512, zeile.length());
        ProfilZustand z = lesen(BASIS + zeile + "\n");
        assertEquals(ProfilZustand.Art.GELADEN, z.art());
        assertEquals(Set.of("a"), z.abschnitte().get(0).kontext());
        assertEquals(List.of("5:ZEILE_ZU_LANG"), fehler(BASIS + zeile + " \n"));
    }

    @Test
    void ak19_dieZeileMitUngueltigemByteMeldetUngueltigesZeichen_auchWennSieZuLangIst() {
        byte[] daten = bytes(utf8(BASIS + kommentar(600)), bytes(0xFF), utf8("\n"));
        assertEquals(List.of("5:UNGUELTIGES_ZEICHEN"), fehlerListe(lesen(daten)));
    }

    @Test
    void ak19_nachEinerZuLangenZeileWirdNormalWeitergelesen() {
        assertEquals(List.of("5:ZEILE_ZU_LANG", "7:UNBEKANNTER_SCHLUESSEL"),
                fehler(BASIS + kommentar(513) + "\n# ok\nfoo = bar\n"));
    }

    // ------------------------------------------------------------------ Eintraege

    /** Datei mit {@code anzahl} Eintraegen, je 20 in einem Abschnitt; die Eintraege sind verschieden und gueltig. */
    private static String mitEintraegen(int anzahl) {
        StringBuilder b = new StringBuilder(KOPF);
        for (int i = 0; i < anzahl; i++) {
            if (i % 20 == 0) {
                b.append("[S").append(i / 20).append("]\n");
            }
            b.append("wort = Eintrag").append(i).append('\n');
        }
        return b.toString();
    }

    /** Zeilennummer des {@code n}-ten Eintrags (ab 1) in {@link #mitEintraegen(int)}. */
    private static int zeileDesEintrags(int n) {
        int i = n - 1;
        return 2 + (i / 20 + 1) + n;
    }

    @Test
    void ak19_2000Eintraege_laden() {
        ProfilZustand z = lesen(mitEintraegen(2_000));
        assertEquals(ProfilZustand.Art.GELADEN, z.art());
        assertEquals(2_000, z.eintraege());
        assertEquals(100, z.abschnitte().size());
        assertEquals(2_000, z.abschnitte().stream().mapToInt(Abschnitt::eintraege).sum());
    }

    @Test
    void ak19_2001Eintraege_sindZuViele_ZeileDesEinTausendUndErsten() {
        ProfilZustand z = lesen(mitEintraegen(2_001));
        assertEquals(ProfilZustand.Art.FEHLERHAFT, z.art());
        assertEquals(List.of(zeileDesEintrags(2_001) + ":ZU_VIELE_EINTRAEGE"), fehlerListe(z));
        assertEquals(zeileDesEintrags(2_001), z.fehler().get(0).zeile());
    }

    @Test
    void ak19_nochMehrEintraege_meldenDenFehlerNurEinmalAnDerZeileDes2001() {
        List<String> erwartet = List.of(zeileDesEintrags(2_001) + ":ZU_VIELE_EINTRAEGE");
        assertEquals(erwartet, fehlerListe(lesen(mitEintraegen(2_050))));
        assertEquals(erwartet, fehlerListe(lesen(mitEintraegen(9_000))));
    }

    @Test
    void ak19_eintraegeHinterDerGrenzeWerdenNochGeprueft_abernichtMehrGezaehlt() {
        String text = mitEintraegen(2_001) + "wort = x\nfoo = bar\nwort = Eintrag5\n";
        int ende = zeileDesEintrags(2_001);
        assertEquals(List.of(ende + ":ZU_VIELE_EINTRAEGE", (ende + 1) + ":UNGUELTIGER_EINTRAG",
                (ende + 2) + ":UNBEKANNTER_SCHLUESSEL", (ende + 3) + ":DOPPELTER_EINTRAG"), fehler(text));
    }

    @Test
    void ak19_diePruefungFindetFehlerVorUndHinterDerGrenze_aufsteigendSortiert() {
        // "wort = x" ist ungueltig, zaehlt aber als Eintrag 1; deshalb ist der letzte der 2 000 weiteren Eintraege
        // der 2 001. und meldet ZU_VIELE_EINTRAEGE; der Zusatz dahinter wird nur noch geprueft (gueltig)
        String text = KOPF + "[A]\nwort = x\n" + mitEintraegen(2_000).substring(KOPF.length()) + "wort = Zusatz1\n";
        List<String> f = fehler(text);
        assertEquals(2, f.size());
        assertEquals("4:UNGUELTIGER_EINTRAG", f.get(0));
        assertTrue(f.get(1).endsWith(":ZU_VIELE_EINTRAEGE"), f.get(1));
    }

    @Test
    void ak19_optionenUndKommentareZaehlenNichtAlsEintraege() {
        StringBuilder b = new StringBuilder(KOPF).append("[A]\n");
        for (int i = 0; i < 1_900; i++) {
            b.append("# Kommentar ").append(i).append('\n');
        }
        b.append("stufe = sicher\nschreibweise = egal\nkontext = x\nausser = y\nanzeige = Z\n");
        for (int i = 0; i < 2_000; i++) {
            b.append("wort = Eintrag").append(i).append('\n');
        }
        assertEquals(2_000, lesen(b.toString()).eintraege());
    }

    @Test
    void ak19_diedreiArtenZaehlenGemeinsam() {
        StringBuilder b = new StringBuilder(KOPF).append("[A]\n");
        for (int i = 0; i < 700; i++) {
            b.append("wort = Eintrag").append(i).append('\n');
            b.append("praefix = Pfx").append(i).append('\n');
            b.append("muster = Mst").append(i).append("*\n");
        }
        ProfilZustand z = lesen(b.toString());
        assertEquals(List.of((2 + 1 + 2_001) + ":ZU_VIELE_EINTRAEGE"), fehlerListe(z));
    }

    // ------------------------------------------------------------------ Fehlerzahl und Reihenfolge

    private static String mitFehlerzeilen(int anzahl) {
        StringBuilder b = new StringBuilder(BASIS);
        for (int i = 0; i < anzahl; i++) {
            b.append("foo = x\n");
        }
        return b.toString();
    }

    private static List<String> zeilen(int von, int bis, String art) {
        List<String> liste = new ArrayList<>();
        for (int i = von; i <= bis; i++) {
            liste.add(i + ":" + art);
        }
        return liste;
    }

    @Test
    void ak21_einBisNeunFehler_werdenAlleGemeldet_ohneHinweisAufWeitere() {
        for (int n = 1; n <= 9; n++) {
            ProfilZustand z = lesen(mitFehlerzeilen(n));
            assertEquals(zeilen(5, 4 + n, "UNBEKANNTER_SCHLUESSEL"), fehlerListe(z), "n=" + n);
            assertFalse(z.weitereFehler(), "n=" + n);
        }
    }

    @Test
    void ak21_genauZehnFehler_werdenAlleGemeldet_ohneHinweisAufWeitere() {
        ProfilZustand z = lesen(mitFehlerzeilen(10));
        assertEquals(zeilen(5, 14, "UNBEKANNTER_SCHLUESSEL"), fehlerListe(z));
        assertFalse(z.weitereFehler());
    }

    @Test
    void ak21_elfBisViele_meldenGenauZehnAufsteigendUndDenHinweisAufWeitere() {
        for (int n : new int[] {11, 12, 25, 1_000, 20_000}) {
            ProfilZustand z = lesen(mitFehlerzeilen(n));
            assertEquals(ProfilZustand.Art.FEHLERHAFT, z.art(), "n=" + n);
            assertEquals(zeilen(5, 14, "UNBEKANNTER_SCHLUESSEL"), fehlerListe(z), "n=" + n);
            assertTrue(z.weitereFehler(), "n=" + n);
        }
    }

    @Test
    void ak21_fehlerAmDateiendeWerdenEingeordnet_dieZehnKleinstenZeilenWerdenGemeldet() {
        // Abschnitt A (Zeile 3) hat keine Art: der Fehler entsteht erst am Dateiende, gehoert aber an Zeile 3
        StringBuilder b = new StringBuilder(KOPF).append("[A]\n");
        for (int i = 0; i < 11; i++) {
            b.append("foo = x\n");
        }
        ProfilZustand z = lesen(b.toString());
        List<String> erwartet = new ArrayList<>();
        erwartet.add("3:ABSCHNITT_OHNE_EINTRAG");
        erwartet.addAll(zeilen(4, 12, "UNBEKANNTER_SCHLUESSEL"));
        assertEquals(erwartet, fehlerListe(z));
        assertTrue(z.weitereFehler());
    }

    @Test
    void ak21_fehlendeKopfangabeMeldetZeile1_undSortiertVorDieAnderen() {
        StringBuilder b = new StringBuilder("[A]\nwort = Abcde\n");
        for (int i = 0; i < 11; i++) {
            b.append("foo = x\n");
        }
        ProfilZustand z = lesen(b.toString());
        List<String> erwartet = new ArrayList<>();
        erwartet.add("1:KOPFANGABE");
        erwartet.addAll(zeilen(3, 11, "UNBEKANNTER_SCHLUESSEL"));
        assertEquals(erwartet, fehlerListe(z));
        assertTrue(z.weitereFehler());
    }

    @Test
    void ak21_beiGleicherZeileBleibtDieReihenfolgeDesFeststellens() {
        // zwei Fehler an einer Zeile aus verschiedenen Pruefstufen gibt es nicht: die fehlende Kopfangabe entfaellt
        assertEquals(List.of("1:ZEILE_UNVERSTAENDLICH"), fehler("xyz\n[A]\nwort = Abcde\n"));
        assertEquals(List.of("1:UNBEKANNTER_SCHLUESSEL"), fehler("foo = x\n[A]\nwort = Abcde\n"));
        // Abschnitt ohne Eintrag in Zeile 1: nur dieser Fehler, nicht zusaetzlich KOPFANGABE
        assertEquals(List.of("1:ABSCHNITT_OHNE_EINTRAG"), fehler("[A]\n"));
        assertEquals(List.of("1:ABSCHNITT_OHNE_EINTRAG", "2:ABSCHNITT_OHNE_EINTRAG"), fehler("[A]\n[B]\n"));
        // Fehler erst in Zeile 2: die fehlende Kopfangabe (Zeile 1) kommt dazu
        assertEquals(List.of("1:KOPFANGABE", "2:ZEILE_UNVERSTAENDLICH"), fehler("profil-version = 1\nxyz\n"));
    }

    @Test
    void unlesbareZeile2VorDemErstenAbschnitt_unterdrueckeDieMeldungZurFehlendenKopfangabe() {
        // Zeile 1 ist gueltig, Zeile 2 unlesbar (kann profil-name gewesen sein): nur der Zeichenfehler, kein KOPFANGABE
        byte[] daten = bytes(utf8("profil-version = 1\n"), bytes(0x01), utf8("\n[A]\nwort = Abcde\n"));
        assertEquals(List.of("2:UNGUELTIGES_ZEICHEN"), fehlerListe(lesen(daten)));
        // zu lange Zeile 2 ebenso
        assertEquals(List.of("2:ZEILE_ZU_LANG"),
                fehler("profil-version = 1\n#" + "x".repeat(600) + "\n[A]\nwort = Abcde\n"));
        // nach dem ersten Abschnitt gilt das nicht mehr: die fehlende Kopfangabe wird zusaetzlich gemeldet
        byte[] spaeter = bytes(utf8("profil-version = 1\n[A]\nwort = Abcde\n"), bytes(0x01), utf8("\n"));
        assertEquals(List.of("1:KOPFANGABE", "4:UNGUELTIGES_ZEICHEN"), fehlerListe(lesen(spaeter)));
    }

    @Test
    void ak21_keineZeileHatMehrAlsEinenFehler() {
        for (String text : new String[] {"", "xyz\n", "[A]\n", "[A]\nwort = x\n", "foo = x\n[A]\n", "wort = Abcde\n",
            "[PFAD]\n", "profil-version = 2\n[A]\n", "\r\n[A]\n", "profil-name = a\n[A]\nwort = Abcde\n"}) {
            List<String> f = fehler(text);
            long verschieden = f.stream().map(s -> s.substring(0, s.indexOf(':'))).distinct().count();
            assertEquals(f.size(), verschieden, "Zeile mit mehreren Fehlern");
        }
    }

    @Test
    void ak21_einFehlerJeZeile() {
        // Eine Zeile, die mehrere Fehler haette (ungueltiger Schluessel und Wert), meldet genau einen
        assertEquals(List.of("5:UNBEKANNTER_SCHLUESSEL"), fehler(BASIS + "foo bar = a b c !\n"));
        assertEquals(List.of("5:ZEILE_UNVERSTAENDLICH"), fehler(BASIS + "a b c !\n"));
    }

    // ------------------------------------------------------------------ ProfilZustand.fehlerhaft und Pruefsumme

    @Test
    void zustand_fehlerhaft_pruefteEingaben() {
        ProfilFehler f5 = new ProfilFehler(5, Fehlerart.UNGUELTIGER_EINTRAG);
        ProfilFehler f3 = new ProfilFehler(3, Fehlerart.UNGUELTIGER_EINTRAG);
        assertEquals("fehler", assertThrows(NullPointerException.class,
                () -> ProfilZustand.fehlerhaft(null, false)).getMessage());
        assertEquals("fehler", assertThrows(NullPointerException.class,
                () -> ProfilZustand.fehlerhaft(Arrays.asList(f5, null), false)).getMessage());
        assertEquals("fehler", assertThrows(IllegalArgumentException.class,
                () -> ProfilZustand.fehlerhaft(List.of(), false)).getMessage());
        List<ProfilFehler> elf = new ArrayList<>();
        for (int i = 1; i <= 11; i++) {
            elf.add(new ProfilFehler(i, Fehlerart.UNGUELTIGER_EINTRAG));
        }
        assertEquals("fehler", assertThrows(IllegalArgumentException.class,
                () -> ProfilZustand.fehlerhaft(elf, true)).getMessage());
        assertEquals("fehler", assertThrows(IllegalArgumentException.class,
                () -> ProfilZustand.fehlerhaft(List.of(f5, f3), false)).getMessage());
        ProfilZustand ok = ProfilZustand.fehlerhaft(List.of(f3, f5), true);
        assertEquals(ProfilZustand.Art.FEHLERHAFT, ok.art());
        assertTrue(ok.weitereFehler());
        assertEquals(List.of(f3, f5), ok.fehler());
        assertThrows(UnsupportedOperationException.class, () -> ok.fehler().add(f5));
        // die Liste des Aufrufers wird kopiert
        List<ProfilFehler> quelle = new ArrayList<>(List.of(f3));
        ProfilZustand kopie = ProfilZustand.fehlerhaft(quelle, false);
        quelle.add(f5);
        assertEquals(1, kopie.fehler().size());
    }

    @Test
    void zustand_keinProfil_hatKeineFehlerUndKeinenInhalt() {
        ProfilZustand z = ProfilZustand.keinProfil();
        assertEquals(ProfilZustand.Art.KEIN_PROFIL, z.art());
        assertEquals(List.of(), z.fehler());
        assertFalse(z.weitereFehler());
        assertEquals(0, z.eintraege());
        assertEquals(Map.of(), z.anzeigenamen());
        assertThrows(IllegalStateException.class, z::name);
        assertThrows(IllegalStateException.class, z::pruefsumme);
        assertTrue(ProfilZustand.keinProfil() == z);
    }

    @Test
    void anzeigenamen_imZustandGeladen_sindUnveraenderlich() {
        ProfilZustand z = lesen(KOPF + "[A]\nanzeige = Eins\nwort = Abcde\n[B]\nwort = Fghij\n");
        Map<String, String> namen = z.anzeigenamen();
        assertEquals(2, namen.size());
        assertThrows(UnsupportedOperationException.class, () -> namen.put("C", "Drei"));
        assertThrows(UnsupportedOperationException.class, () -> namen.put("A", "Anders"));
        assertThrows(UnsupportedOperationException.class, () -> namen.remove("A"));
        assertThrows(UnsupportedOperationException.class, namen::clear);
        assertThrows(UnsupportedOperationException.class, () -> namen.putAll(Map.of("C", "Drei")));
        assertThrows(UnsupportedOperationException.class, () -> namen.entrySet().iterator().next().setValue("x"));
        assertThrows(UnsupportedOperationException.class, () -> namen.entrySet().clear());
        assertThrows(UnsupportedOperationException.class, () -> namen.keySet().remove("A"));
        assertThrows(UnsupportedOperationException.class, () -> namen.values().remove("Eins"));
        assertThrows(UnsupportedOperationException.class, () -> namen.keySet().clear());
        assertThrows(UnsupportedOperationException.class, () -> namen.values().clear());
        // unveraendert
        assertEquals(2, namen.size());
        assertEquals(2, z.anzeigenamen().size());
        assertTrue(namen.get("A").equals("Eins"), "Anzeige A");
    }

    @Test
    void pruefsumme_mussAus64HexzeichenBestehen() {
        byte[] daten = utf8(KOPF);
        for (String schlecht : new String[] {"", "ab", "a".repeat(63), "a".repeat(65), "g" + "a".repeat(63),
            " " + "a".repeat(63), "a".repeat(63) + "-", "a".repeat(62) + zeichen(0xE4) + "a"}) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> ProfilLeser.lesen(daten, schlecht));
            assertEquals("pruefsumme", e.getMessage());
        }
        assertEquals("pruefsumme", assertThrows(NullPointerException.class, () -> ProfilLeser.lesen(daten, null))
                .getMessage());
        assertEquals("daten", assertThrows(NullPointerException.class, () -> ProfilLeser.lesen(null, PRUEFSUMME))
                .getMessage());
        // Grossbuchstaben sind Hexzeichen; gespeichert wird die Fassung in Kleinbuchstaben
        assertEquals("ab".repeat(32), ProfilLeser.lesen(daten, "AB".repeat(32)).pruefsumme());
        assertEquals("0123456789abcdef".repeat(4), ProfilLeser.lesen(daten, "0123456789ABCDEF".repeat(4)).pruefsumme());
    }

    @Test
    void pruefsumme_wirdAuchBeiFehlerhafterDateiGeprueft() {
        assertThrows(IllegalArgumentException.class, () -> ProfilLeser.lesen(new byte[0], "zu kurz"));
        assertThrows(IllegalArgumentException.class, () -> ProfilLeser.lesen(new byte[300_000], "zu kurz"));
    }

    @Test
    void lesen_veraendertDieEingabeNicht_undLiefertGleichesErgebnisBeiWiederholung() {
        byte[] daten = utf8(BASIS + "foo = x\n");
        byte[] kopie = daten.clone();
        ProfilZustand a = lesen(daten);
        ProfilZustand b = lesen(daten);
        assertTrue(Arrays.equals(daten, kopie));
        assertEquals(fehlerListe(a), fehlerListe(b));
        assertEquals(a.toString(), b.toString());
    }
}
