package de.skillshield.core.recognizer.telefon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import de.skillshield.core.recognizer.telefon.Kontextwoerter.Art;
import de.skillshield.core.recognizer.telefon.Kontextwoerter.Treffer;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Die geschlossenen Listen D-4 und D-5 und der Abgleich an einer Position (Plan telefonnummern-erkennung, Kapitel
 * 1.3, T-4): jedes Wort, Gross-/Kleinschreibung, Wortgrenzen, laengster Eintrag, Vergleich ohne Locale (P-5) und die
 * Luecke hinter dem Wort. Es kommen keine Nummern vor; Meldungen nennen nur Indizes und Zahlen.
 */
class KontextwoerterTest {

    private static final String UE = String.valueOf((char) 0xFC);

    /** Die Liste D-4: 27 Eintraege der Anforderung und {@code Fax-Nr.}, {@code Mobil-Nr.} (Nachtrag zu T-1). */
    private static final List<String> D4 = List.of("Tel", "Tel.", "Tel.-Nr.", "Tel.Nr.", "Tel./Fax", "Tel/Fax",
            "Telefon", "Telefonnummer", "Telefonnr.", "Rufnummer", "Rufnr.", "Fax", "Telefax", "Faxnummer", "Faxnr.",
            "Mobil", "Mobilnummer", "Mobilnr.", "Mobiltelefon", "Handy", "Handynummer", "R" + UE + "ckruf",
            "R" + UE + "ckrufnummer", "R" + UE + "ckruf unter", "erreichbar unter", "Phone", "Mobile", "Fax-Nr.",
            "Mobil-Nr.");

    private static final List<String> D5 = List.of("Durchwahl", "Durchwahl-Nr.", "Nebenstelle");

    private static boolean treffer(String text, int pos, int ende, Art art) {
        Treffer t = Kontextwoerter.laengster(text, pos);
        return t != null && t.ende() == ende && t.art() == art;
    }

    @Test
    void jedesWortDerListeD4_wirdGanzErkannt_alsArtTelefon() {
        assertEquals(29, D4.size());
        for (int i = 0; i < D4.size(); i++) {
            String wort = D4.get(i);
            assertEquals(true, treffer(wort, 0, wort.length(), Art.TELEFON), "D-4, Eintrag " + i);
            assertEquals(true, treffer(wort + " x", 0, wort.length(), Art.TELEFON), "D-4, Eintrag " + i + " im Satz");
            assertEquals(true, treffer("a " + wort + ":", 2, 2 + wort.length(), Art.TELEFON),
                    "D-4, Eintrag " + i + " mit Doppelpunkt");
        }
    }

    @Test
    void jedesWortDerListeD5_wirdGanzErkannt_alsArtDurchwahl() {
        for (int i = 0; i < D5.size(); i++) {
            String wort = D5.get(i);
            assertEquals(true, treffer(wort, 0, wort.length(), Art.DURCHWAHL), "D-5, Eintrag " + i);
            assertEquals(true, treffer(wort + " x", 0, wort.length(), Art.DURCHWAHL), "D-5, Eintrag " + i + " im Satz");
        }
    }

    @Test
    void grossUndKleinschreibung_gleichgueltig_auchBeiUmlaut() {
        for (int i = 0; i < D4.size(); i++) {
            String gross = D4.get(i).toUpperCase(java.util.Locale.ROOT);
            assertEquals(true, treffer(gross, 0, gross.length(), Art.TELEFON), "D-4 gross, Eintrag " + i);
            String klein = D4.get(i).toLowerCase(java.util.Locale.ROOT);
            assertEquals(true, treffer(klein, 0, klein.length(), Art.TELEFON), "D-4 klein, Eintrag " + i);
        }
        assertEquals(true, treffer("R" + (char) 0xDC + "CKRUF", 0, 7, Art.TELEFON), "Ue gross");
        assertEquals(true, treffer("DURCHWAHL", 0, 9, Art.DURCHWAHL), "D-5 gross");
        assertEquals(true, treffer("TeL", 0, 3, Art.TELEFON), "gemischt");
    }

    @Test
    void wortende_keinWortzeichenDahinter_telefonanlageUndCoSindKeineTreffer() {
        for (String text : List.of("Telefonanlage", "Faxger" + (char) 0xE4 + "t", "Mobilit" + (char) 0xE4 + "t",
                "Handyvertrag", "Telefonie", "Nebenstellenanlage", "Telx", "Tel1", "Tel_", "Fax_", "Mobil" + UE,
                "Durchwahlen", "Phones", "Tel" + (char) 0x308)) {
            assertNull(Kontextwoerter.laengster(text, 0), "kein Treffer: Text der Laenge " + text.length());
        }
    }

    @Test
    void wortendeAmTextendeOderVorSatzzeichenOderLeerraum_istErlaubt() {
        for (String ende : List.of("", " ", ":", ".", ",", ";", "\t", "\n", "=", ")", "\"")) {
            Treffer t = Kontextwoerter.laengster("Fax" + ende, 0);
            assertNotNull(t, "Ende " + ende.length());
            assertEquals(3, t.ende());
        }
    }

    @Test
    void laengsterEintragGewinnt() {
        assertEquals(8, Kontextwoerter.laengster("Tel.-Nr. x", 0).ende(), "Tel.-Nr. vor Tel.");
        assertEquals(4, Kontextwoerter.laengster("Tel. x", 0).ende(), "Tel. vor Tel");
        assertEquals(3, Kontextwoerter.laengster("Tel x", 0).ende(), "Tel");
        assertEquals(8, Kontextwoerter.laengster("Tel./Fax", 0).ende(), "Tel./Fax");
        assertEquals(7, Kontextwoerter.laengster("Tel.Nr.", 0).ende(), "Tel.Nr.");
        assertEquals(13, Kontextwoerter.laengster("R" + UE + "ckruf unter", 0).ende(), "Rueckruf unter vor Rueckruf");
        assertEquals(7, Kontextwoerter.laengster("R" + UE + "ckruf unterwegs", 0).ende(),
                "Rueckruf unterwegs: unter hat kein Wortende, also nur Rueckruf");
        assertEquals(6, Kontextwoerter.laengster("Mobile x", 0).ende(), "Mobile vor Mobil");
        assertEquals(5, Kontextwoerter.laengster("Mobil x", 0).ende());
        assertEquals(9, Kontextwoerter.laengster("Mobil-Nr.", 0).ende(), "Mobil-Nr. vor Mobil");
        assertEquals(7, Kontextwoerter.laengster("Fax-Nr.", 0).ende(), "Fax-Nr. vor Fax");
        assertEquals(3, Kontextwoerter.laengster("Fax-Nummer", 0).ende(), "Fax-Nummer: nur Fax");
        assertEquals(13, Kontextwoerter.laengster("Durchwahl-Nr.", 0).ende(), "Durchwahl-Nr. vor Durchwahl");
    }

    @Test
    void mehrwortEintraege_einOderMehrLeerzeichenOderTabulatoren_keinZeilenumbruch() {
        assertEquals(true, treffer("erreichbar unter", 0, 16, Art.TELEFON));
        assertEquals(true, treffer("erreichbar   unter x", 0, 18, Art.TELEFON));
        assertEquals(true, treffer("erreichbar\tunter", 0, 16, Art.TELEFON));
        assertEquals(true, treffer("erreichbar" + (char) 0xA0 + "unter", 0, 16, Art.TELEFON));
        assertNull(Kontextwoerter.laengster("erreichbarunter", 0));
        assertNull(Kontextwoerter.laengster("erreichbar\nunter", 0));
        assertNull(Kontextwoerter.laengster("erreichbar", 0));
    }

    @Test
    void ohneLocale_iMitPunktUndZerlegtesUe_sindKeineTreffer_p5_g14() {
        assertNull(Kontextwoerter.laengster("MOB" + (char) 0x130 + "L", 0), "I mit Punkt");
        assertNull(Kontextwoerter.laengster("MOB" + (char) 0x131 + "L", 0), "i ohne Punkt");
        assertNull(Kontextwoerter.laengster("R" + "u" + (char) 0x308 + "ckruf", 0), "zerlegtes ue");
        assertNull(Kontextwoerter.laengster("TELEFON" + (char) 0x1E9E, 0), "grosses scharfes s hinter dem Wort");
        assertNull(Kontextwoerter.laengster("Handy", 5), "ausserhalb");
    }

    @Test
    void zeichenFaltung_nurAZUndUe_keinTeilWortInnerhalbEinesAnderenWortes() {
        // Der Aufrufer prueft den Wortanfang; hier gilt nur: an der Position beginnt das Wort oder nicht
        assertNull(Kontextwoerter.laengster("xFax", 0));
        assertEquals(4, Kontextwoerter.laengster("xFax", 1).ende());
    }

    @Test
    void hinterLuecke_leerzeichenTabulatorHoechstensEinDoppelpunktOderGleich() {
        assertEquals(5, Kontextwoerter.hinterLuecke("Fax  x", 3, Art.TELEFON));
        assertEquals(5, Kontextwoerter.hinterLuecke("Fax: x", 3, Art.TELEFON));
        assertEquals(5, Kontextwoerter.hinterLuecke("Fax =x", 3, Art.TELEFON));
        assertEquals(4, Kontextwoerter.hinterLuecke("Fax:x", 3, Art.TELEFON));
        assertEquals(5, Kontextwoerter.hinterLuecke("Fax\t\tx", 3, Art.TELEFON));
        assertEquals(5, Kontextwoerter.hinterLuecke("Fax :x", 3, Art.TELEFON));
        // zwei Zeichen : und = ergeben nur das erste in der Luecke
        assertEquals(4, Kontextwoerter.hinterLuecke("Fax:=1", 3, Art.TELEFON));
        // kein Zeilenumbruch in der Luecke
        assertEquals(3, Kontextwoerter.hinterLuecke("Fax\nx", 3, Art.TELEFON));
        assertEquals(4, Kontextwoerter.hinterLuecke("Fax \nx", 3, Art.TELEFON));
        // am Textende
        assertEquals(3, Kontextwoerter.hinterLuecke("Fax", 3, Art.TELEFON));
    }

    @Test
    void hinterLuecke_strichVorDerErstenZiffer_nurBeiDurchwahl() {
        assertEquals(11, Kontextwoerter.hinterLuecke("Durchwahl -4", 9, Art.DURCHWAHL));
        assertEquals(12, Kontextwoerter.hinterLuecke("Durchwahl: -4", 9, Art.DURCHWAHL));
        assertEquals(10, Kontextwoerter.hinterLuecke("Durchwahl -4", 9, Art.TELEFON));
        // Strich ohne Ziffer dahinter oder zwei Striche: nicht ueberlesen
        assertEquals(10, Kontextwoerter.hinterLuecke("Durchwahl -x", 9, Art.DURCHWAHL));
        assertEquals(10, Kontextwoerter.hinterLuecke("Durchwahl --4", 9, Art.DURCHWAHL));
        assertEquals(10, Kontextwoerter.hinterLuecke("Durchwahl -", 9, Art.DURCHWAHL));
    }
}
