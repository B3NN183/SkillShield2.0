package de.skillshield.ui.logik;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.profil.EigeneBegriffeTestdaten;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.ui.ProfilTestdaten;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Die Arten zur Wahl (eigene-begriffe T-4, D-5, AK-15): fuenf feste Arten in fester Reihenfolge, dahinter die Typen
 * des geladenen Admin-Profils ohne Doppelte und ohne {@code DBDIENST}; nie ein eingebauter Typ und nie {@code TEXT}.
 * Die Namen sind erfunden und stehen nur als feste Arten oder Profiltypen im Test.
 */
class BegriffsartTest {

    private static final List<String> FEST_TYPEN = List.of("PROGRAMM", "HOST", "KONTO", "PROJEKT", "BEGRIFF");
    private static final List<String> FEST_ANZEIGEN =
            List.of("Programm", "Server", "Konto", "Projekt", "Sonstiger Begriff");

    private static List<String> typen(List<Begriffsart> arten) {
        return arten.stream().map(Begriffsart::typ).toList();
    }

    private static List<String> anzeigen(List<Begriffsart> arten) {
        return arten.stream().map(Begriffsart::anzeige).toList();
    }

    @Test
    void ohneProfil_genauFuenfFesteArten_inFesterReihenfolge() {
        List<Begriffsart> arten = Begriffsart.zurWahl(ProfilZustand.keinProfil());
        assertEquals(FEST_TYPEN, typen(arten));
        assertEquals(FEST_ANZEIGEN, anzeigen(arten));
    }

    @Test
    void fehlerhaftesProfil_zaehltNicht_nurDieFuenfFesten() {
        assertEquals(5, Begriffsart.zurWahl(ProfilTestdaten.fehlerhaft(2)).size());
    }

    @Test
    void profilA_programmStehtNurEinmal_mitDerBeschriftungProgramm() {
        List<Begriffsart> arten = Begriffsart.zurWahl(ProfilTestdaten.profilA());
        assertEquals(FEST_TYPEN, typen(arten));
        assertEquals(1, arten.stream().filter(a -> a.typ().equals("PROGRAMM")).count());
        assertEquals("Programm", arten.get(0).anzeige());
    }

    @Test
    void profilB_dieWeiterenTypenInProfilreihenfolge_ohneDoppelte() {
        List<Begriffsart> arten = Begriffsart.zurWahl(ProfilTestdaten.profilB());
        assertEquals(List.of("PROGRAMM", "HOST", "KONTO", "PROJEKT", "BEGRIFF", "ROLLE", "GRUPPE", "SCHEMA", "TABELLE"),
                typen(arten));
        assertEquals(List.of("Rolle", "Gruppe", "Datenbankschema", "Datenbanktabelle"),
                anzeigen(arten.subList(5, 9)));
        assertEquals(arten.size(), arten.stream().map(Begriffsart::typ).distinct().count());
    }

    @Test
    void profilMitDbdienst_dbdienstStehtNichtZurWahl() {
        String text = "profil-version = 1\nprofil-name = Beispiel-KV\n[DBDIENST]\nanzeige = Datenbankdienst\n"
                + "stufe = sicher\nwort = DbDienstWortQ\n[ROLLE]\nanzeige = Funktionsrolle\nstufe = sicher\n"
                + "wort = Hausmeister\n";
        ProfilZustand profil = ProfilTestdaten.lesen(EigeneBegriffeTestdaten.utf8(text));
        assertEquals(ProfilZustand.Art.GELADEN, profil.art(), "Vorbedingung: der Profil-Pruefer erlaubt DBDIENST");
        List<Begriffsart> arten = Begriffsart.zurWahl(profil);
        assertFalse(typen(arten).contains("DBDIENST"));
        assertEquals(6, arten.size());
        assertEquals("ROLLE", arten.get(5).typ());
        assertEquals("Funktionsrolle", arten.get(5).anzeige());
    }

    @Test
    void eingebauteTypenUndTextStehenNieZurWahl() {
        for (ProfilZustand profil : List.of(ProfilZustand.keinProfil(), ProfilTestdaten.profilA(),
                ProfilTestdaten.profilB())) {
            List<String> typen = typen(Begriffsart.zurWahl(profil));
            for (String verboten : List.of("PFAD", "EMAIL", "IP", "URL", "IK", "LANR", "KVNR", "BSNR", "PASSWORT",
                    "TOKEN", "DBDIENST", "TEXT")) {
                assertFalse(typen.contains(verboten), verboten);
            }
        }
    }

    @Test
    void festeAnzeigenamen_stehenNurHier_inFesterReihenfolge() {
        assertEquals(FEST_TYPEN, List.copyOf(Begriffsart.festeAnzeigenamen().keySet()));
        assertEquals(FEST_ANZEIGEN, List.copyOf(Begriffsart.festeAnzeigenamen().values()));
        assertThrows(UnsupportedOperationException.class, () -> Begriffsart.festeAnzeigenamen().put("X", "Y"));
    }

    @Test
    void listeIstUnveraenderlich_toStringNenntNichts() {
        List<Begriffsart> arten = Begriffsart.zurWahl(ProfilTestdaten.profilB());
        assertThrows(UnsupportedOperationException.class, () -> arten.add(new Begriffsart("X", "Y")));
        for (Begriffsart art : arten) {
            assertEquals("Begriffsart", art.toString());
            assertFalse(art.toString().contains(art.anzeige()));
        }
        assertTrue(new Begriffsart("TYPQ", "AnzeigeQ").toString().equals("Begriffsart"));
    }
}
