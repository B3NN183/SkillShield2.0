package de.skillshield.core.profil;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.BegriffeInhaltFaelle;
import de.skillshield.core.BegriffePruefstand;
import de.skillshield.core.profil.EigeneBegriffeTestdaten.Art;
import de.skillshield.core.profil.EigeneBegriffeTestdaten.Eintrag;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Inhalt des Eintrags {@code begriffe} (Plan eigene-begriffe T-3; Anforderung AK-5, AK-7, AK-8, AK-22): der Katalog
 * mit Grund, die Pruefung vor dem Profil-Pruefer (auch die 256-KiB-Grenze), die kanonischen Bytes (Inhalt E1 nach dem
 * Merken in dieser Reihenfolge), Schreiben und Lesen bei 0, 2, 10 und 500 Begriffen, mit Umlauten und Zeichen
 * ausserhalb der Grundebene, die groesste Form unter 256 KiB und der UTF-8-Kodierer. Vergleiche von Bytes laufen
 * als {@code assertTrue(equals, Fall-ID)}, damit keine Meldung einen Inhalt zeigt.
 */
class EigeneBegriffeInhaltTest {

    private static final String SZ = Character.toString(0xDF);
    private static final String OE = Character.toString(0xF6);
    private static final String AE = Character.toString(0xE4);
    private static final String DESERET = Character.toString(0x10428);
    private static final String CJK = Character.toString(0x4E2D);

    private static boolean profilLeserLaedt(byte[] inhalt) {
        return ProfilLeser.lesen(inhalt, "ab".repeat(32)).art() == ProfilZustand.Art.GELADEN;
    }

    private static EigeneBegriffe aufbauen(List<Eintrag> eintraege) {
        EigeneBegriffe stand = EigeneBegriffe.leer();
        for (Eintrag e : eintraege) {
            stand = stand.mitBegriff(e.wort(), e.art().typ(), e.art().anzeige());
        }
        return stand;
    }

    // ------------------------------------------------------------------ Katalog (AK-7, AK-8)

    @Test
    void ak7_katalog_jederFallEntsprichtDemErwartetenGrund() {
        List<String> abweichungen = new ArrayList<>();
        for (BegriffeInhaltFaelle.Fall f : BegriffeInhaltFaelle.faelle()) {
            String grund = EigeneBegriffe.pruefen(f.inhalt()).name();
            Optional<EigeneBegriffe> gelesen = EigeneBegriffe.lesen(f.inhalt());
            boolean ok = f.gueltig() ? gelesen.isPresent() && grund.equals("GUELTIG")
                    : gelesen.isEmpty() && f.gemeint().stream().anyMatch(g -> g.name().equals(grund));
            if (!ok) {
                abweichungen.add(f.id());
            }
        }
        assertTrue(abweichungen.isEmpty(), "Faelle mit anderem Grund: " + abweichungen);
    }

    @Test
    void ak7_katalog_jederEigeneGrundKommtVor() {
        java.util.Set<EigeneBegriffe.Grund> gesehen = java.util.EnumSet.noneOf(EigeneBegriffe.Grund.class);
        for (BegriffeInhaltFaelle.Fall f : BegriffeInhaltFaelle.faelle()) {
            gesehen.add(EigeneBegriffe.pruefen(f.inhalt()));
        }
        assertEquals(java.util.EnumSet.allOf(EigeneBegriffe.Grund.class), gesehen);
    }

    @Test
    void ak5_nichtLesbarHeisstLeer_ohneAusnahme_undKeinInhaltInMeldungOderToString() {
        for (BegriffeInhaltFaelle.Fall f : BegriffeInhaltFaelle.faelle()) {
            if (f.gueltig()) {
                continue;
            }
            Optional<EigeneBegriffe> r = EigeneBegriffe.lesen(f.inhalt());
            assertTrue(r.isEmpty(), "Fall nicht abgelehnt: " + f.id());
            assertFalse(r.toString().contains(EigeneBegriffeTestdaten.MARKE), "toString von " + f.id());
        }
        NullPointerException npe = assertThrows(NullPointerException.class, () -> EigeneBegriffe.lesen(null));
        assertEquals("inhalt", npe.getMessage());
    }

    // ------------------------------------------------------------------ Pruefung vor dem Profil-Pruefer

    @Test
    void engereFormGreiftVorDemProfilPruefer_dieserLaedtDieseInhalte() {
        // Inhalte, die der Profil-Pruefer laedt, die engere Form aber ablehnt: eigener Grund, nicht PROFILPRUEFUNG
        List<byte[]> inhalte = new ArrayList<>();
        List<String> ids = new ArrayList<>();
        for (BegriffeInhaltFaelle.Fall f : BegriffeInhaltFaelle.faelle()) {
            if (!f.gueltig() && profilLeserLaedt(f.inhalt())) {
                inhalte.add(f.inhalt());
                ids.add(f.id());
            }
        }
        assertTrue(inhalte.size() >= 20, "Faelle, die der Profil-Pruefer laedt: " + inhalte.size());
        for (int i = 0; i < inhalte.size(); i++) {
            EigeneBegriffe.Grund g = EigeneBegriffe.pruefen(inhalte.get(i));
            assertTrue(g != EigeneBegriffe.Grund.GUELTIG && g != EigeneBegriffe.Grund.PROFILPRUEFUNG,
                    "eigene Pruefung greift nicht in " + ids.get(i));
        }
    }

    @Test
    void engereFormGreiftVorDemProfilPruefer_einzelneFaelle() {
        String kopf = EigeneBegriffeTestdaten.KOPF;
        String dbdienst = kopf + "[DBDIENST]\nanzeige = Dienst\nstufe = sicher\nschreibweise = egal\nwort = Oracle\n";
        String lang = "a".repeat(129);
        String langWort = kopf + "[PROGRAMM]\nanzeige = Programm\nstufe = sicher\nschreibweise = egal\nwort = " + lang
                + "\n";
        String praefix = kopf + "[PROGRAMM]\nanzeige = Programm\nstufe = sicher\nschreibweise = egal\npraefix = svc_\n";
        String wahrsch = kopf + "[PROGRAMM]\nanzeige = Programm\nstufe = wahrscheinlich\nschreibweise = egal\n"
                + "wort = ArvisPro\n";
        String genau = kopf + "[PROGRAMM]\nanzeige = Programm\nstufe = sicher\nschreibweise = genau\nwort = ArvisPro\n";
        String[] namen = {"DBDIENST", "129 Einheiten", "praefix", "stufe wahrscheinlich", "schreibweise genau"};
        String[] texte = {dbdienst, langWort, praefix, wahrsch, genau};
        for (int i = 0; i < texte.length; i++) {
            byte[] b = texte[i].getBytes(StandardCharsets.UTF_8);
            // 129 ASCII-Einheiten sind fuer den Profil-Pruefer 129 Codepoints und damit zu lang; die anderen laedt er
            boolean laedt = profilLeserLaedt(b);
            assertTrue(laedt == (i != 1), "Profil-Pruefer bei " + namen[i]);
            assertTrue(EigeneBegriffe.lesen(b).isEmpty(), "nicht abgelehnt: " + namen[i]);
        }
    }

    /** E1, danach Kommentarzeilen (je 99 Zeichen und LF), die letzte kuerzer, bis genau {@code laenge} Byte. */
    private static byte[] mitKommentaren(byte[] anfang, int laenge) {
        byte[] b = Arrays.copyOf(anfang, laenge);
        for (int i = anfang.length; i < laenge; i++) {
            boolean zeilenende = (i - anfang.length) % 100 == 99 || i == laenge - 1;
            b[i] = zeilenende ? (byte) '\n' : (byte) '#';
        }
        return b;
    }

    @Test
    void groessengrenze_256KiB_genau_unddarueber_vorDemProfilPruefer() {
        byte[] e1 = EigeneBegriffeTestdaten.e1();
        byte[] genau = mitKommentaren(e1, 262_144);
        byte[] eins = mitKommentaren(e1, 262_145);
        byte[] einMiB = mitKommentaren(e1, 1_048_576);
        assertTrue(profilLeserLaedt(genau), "Profil-Pruefer laedt 256 KiB mit Kommentar");
        assertEquals(EigeneBegriffe.Grund.KANONIK, EigeneBegriffe.pruefen(genau));
        assertEquals(EigeneBegriffe.Grund.PROFILPRUEFUNG, EigeneBegriffe.pruefen(eins));
        assertEquals(EigeneBegriffe.Grund.PROFILPRUEFUNG, EigeneBegriffe.pruefen(einMiB));
        assertTrue(EigeneBegriffe.lesen(einMiB).isEmpty(), "1 MiB nicht lesbar");
    }

    // ------------------------------------------------------------------ Kanonische Bytes (AK-22)

    @Test
    void ak22_merkenInDieserReihenfolge_ergibtGenauInhaltE1() {
        EigeneBegriffe stand = EigeneBegriffe.leer()
                .mitBegriff("ArvisPro", "PROGRAMM", "Programm")
                .mitBegriff("SRV-APP07", "HOST", "Server");
        assertTrue(Arrays.equals(EigeneBegriffeTestdaten.e1(), stand.inhalt()), "AK-22 E1");
        assertEquals(2, stand.anzahl());
        assertTrue(Arrays.equals(EigeneBegriffeTestdaten.nurKopf(), EigeneBegriffe.leer().inhalt()), "nur Kopf");
        assertEquals(0, EigeneBegriffe.leer().anzahl());
    }

    @Test
    void ak22_inhaltIstJedesMalEineNeueKopie() {
        EigeneBegriffe stand = aufbauen(EigeneBegriffeTestdaten.e1Begriffe());
        byte[] a = stand.inhalt();
        Arrays.fill(a, (byte) 0);
        assertTrue(Arrays.equals(EigeneBegriffeTestdaten.e1(), stand.inhalt()), "Kopie");
    }

    @Test
    void ak22_schreibenUndLesen_nullZweiZehnUndFuenfhundertBegriffe() {
        List<List<Eintrag>> saetze = List.of(List.of(), EigeneBegriffeTestdaten.e1Begriffe(),
                EigeneBegriffeTestdaten.satz10(), EigeneBegriffeTestdaten.satz500(),
                EigeneBegriffeTestdaten.satz500OhneTicketwoerter());
        for (int i = 0; i < saetze.size(); i++) {
            EigeneBegriffe stand = aufbauen(saetze.get(i));
            byte[] soll = EigeneBegriffeTestdaten.inhalt(saetze.get(i));
            assertTrue(Arrays.equals(soll, stand.inhalt()), "Bytes in Satz " + i);
            EigeneBegriffe gelesen = EigeneBegriffe.lesen(stand.inhalt()).orElseThrow();
            assertTrue(Arrays.equals(soll, gelesen.inhalt()), "Neu gelesen in Satz " + i);
            assertEquals(saetze.get(i).size(), gelesen.anzahl());
            assertTrue(gelesen.begriffe().equals(stand.begriffe()), "gleiche Begriffe in Satz " + i);
            assertTrue(soll.length < 262_144, "kleiner als 256 KiB in Satz " + i);
        }
    }

    @Test
    void ak22_umlauteUndZeichenAusserhalbDerGrundebene_werdenGleichGelesen() {
        List<Eintrag> liste = List.of(
                new Eintrag("Gr" + OE + SZ + "enordnung", EigeneBegriffeTestdaten.BEGRIFF),
                new Eintrag("K" + AE + "se" + DESERET + "x", EigeneBegriffeTestdaten.PROGRAMM),
                new Eintrag(CJK + CJK + CJK + "abc", EigeneBegriffeTestdaten.HOST),
                new Eintrag("a" + DESERET + DESERET + "b", EigeneBegriffeTestdaten.KONTO));
        EigeneBegriffe stand = aufbauen(liste);
        byte[] soll = EigeneBegriffeTestdaten.inhalt(liste);
        assertTrue(Arrays.equals(soll, stand.inhalt()), "Bytes mit Umlauten");
        EigeneBegriffe gelesen = EigeneBegriffe.lesen(soll).orElseThrow();
        assertEquals(4, gelesen.anzahl());
        for (int i = 0; i < liste.size(); i++) {
            boolean gefunden = false;
            for (EigeneBegriffe.Begriff b : gelesen.begriffe()) {
                gefunden |= b.wort().equals(liste.get(i).wort()) && b.typ().equals(liste.get(i).art().typ());
            }
            assertTrue(gefunden, "Begriff " + i + " fehlt");
        }
    }

    @Test
    void utf8Kodierer_stimmtMitDemJdkUeberein() {
        String[] proben = {"", "abc", "Gr" + OE + SZ + "e", CJK + "x", DESERET + "y" + DESERET,
            "profil-version = 1\nwort = " + CJK + DESERET + "\n"};
        for (int i = 0; i < proben.length; i++) {
            assertTrue(Arrays.equals(proben[i].getBytes(StandardCharsets.UTF_8), EigeneBegriffe.kodiere(proben[i])),
                    "UTF-8 der Probe " + i);
        }
    }

    // ------------------------------------------------------------------ Groesse

    @Test
    void unguenstigsterFall_500LangeWoerterAusDreiByteZeichenInHundertAbschnitten_bleibtUnter256KiB() {
        EigeneBegriffe stand = EigeneBegriffe.leer();
        for (int i = 0; i < 500; i++) {
            String wort = CJK.repeat(60) + "w" + (1000 + i) + "x".repeat(63);
            String typ = "TYP" + (i % 100);
            stand = stand.mitBegriff(wort, typ, "A".repeat(40));
        }
        byte[] inhalt = stand.inhalt();
        assertEquals(500, stand.anzahl());
        assertTrue(inhalt.length < 262_144, "Groesse " + inhalt.length);
        assertEquals(500, EigeneBegriffe.lesen(inhalt).orElseThrow().anzahl());
    }

    @Test
    void ueberDerGroessengrenze_lehntMitBegriffDenBegriffMitFesterMeldungAb() {
        // 500 Abschnitte mit langem Typnamen, langer Anzeige und Wort mit Dreibyte-Zeichen ueberschreiten 256 KiB
        EigeneBegriffe stand = EigeneBegriffe.leer();
        IllegalArgumentException ex = null;
        for (int i = 0; i < 500 && ex == null; i++) {
            String wort = Character.toString(0x4E00 + i) + CJK.repeat(127);
            String typ = "T" + "A".repeat(20) + (1000 + i);
            try {
                stand = stand.mitBegriff(wort, typ, CJK.repeat(40));
            } catch (IllegalArgumentException e) {
                ex = e;
            }
        }
        assertTrue(ex != null, "Grenze nie erreicht");
        assertEquals("begriff", ex.getMessage());
        assertTrue(stand.inhalt().length <= 262_144, "Stand bleibt unter der Grenze");
        assertTrue(EigeneBegriffe.lesen(stand.inhalt()).isPresent(), "Stand bleibt lesbar");
    }

    // ------------------------------------------------------------------ Aufbau und Entfernen

    @Test
    void ohneBegriff_entferntZeichengleich_leererAbschnittEntfaellt() {
        EigeneBegriffe stand = aufbauen(EigeneBegriffeTestdaten.e1Begriffe());
        assertTrue(stand.ohneBegriff("arvispro").isEmpty(), "nur zeichengleich");
        EigeneBegriffe ohne = stand.ohneBegriff("ArvisPro").orElseThrow();
        assertEquals(1, ohne.anzahl());
        assertEquals(1, ohne.anzeigenamen().size());
        EigeneBegriffe leer = ohne.ohneBegriff("SRV-APP07").orElseThrow();
        assertTrue(Arrays.equals(EigeneBegriffeTestdaten.nurKopf(), leer.inhalt()), "nur Kopf");
        assertTrue(leer.erkenner().isEmpty(), "kein Erkenner ohne Begriffe");
    }

    @Test
    void mitBegriff_neueAbschnitteStehenNachTypnameSortiert_vorhandeneAnzeigeBleibt() {
        EigeneBegriffe stand = EigeneBegriffe.leer().mitBegriff("Zebrastall", "PROJEKT", "Projekt")
                .mitBegriff("Apfelbaum", "HOST", "Server").mitBegriff("Birnbaum", "PROJEKT", "Anderes");
        assertEquals(List.of("HOST", "PROJEKT"), List.copyOf(stand.anzeigenamen().keySet()));
        assertTrue("Projekt".equals(stand.anzeigenamen().get("PROJEKT")), "Anzeige bleibt");
        assertTrue("Apfelbaum".equals(stand.begriffe().get(0).wort()), "Reihenfolge 0");
        assertTrue("Zebrastall".equals(stand.begriffe().get(1).wort()), "Reihenfolge 1");
        assertTrue("Birnbaum".equals(stand.begriffe().get(2).wort()), "Reihenfolge 2");
    }

    @Test
    void mitBegriff_lehntUngueltigesAb_nurMitFesterMeldung() {
        EigeneBegriffe stand = aufbauen(EigeneBegriffeTestdaten.e1Begriffe());
        String marke = EigeneBegriffeTestdaten.MARKE;
        String[][] faelle = {{"ab", "PROGRAMM"}, {"Arvis Pro", "PROGRAMM"}, {"48213", "PROGRAMM"},
            {"-" + marke, "PROGRAMM"}, {marke + "x", "PFAD"}, {marke + "x", "DBDIENST"}, {marke + "x", "TEXT"},
            {marke + "x", "klein"}, {"ARVISPRO", "PROGRAMM"}, {marke + Character.toString(0xD800), "PROGRAMM"},
            {marke + Character.toString(0xDC00) + "x", "PROGRAMM"}, {marke + Character.toString(0), "PROGRAMM"}};
        for (String[] f : faelle) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> stand.mitBegriff(f[0], f[1], "Anzeige"));
            assertEquals("begriff", e.getMessage());
        }
        assertThrows(NullPointerException.class, () -> stand.mitBegriff(null, "PROGRAMM", "Programm"));
        assertTrue(Arrays.equals(EigeneBegriffeTestdaten.e1(), stand.inhalt()), "Stand unveraendert");
    }

    @Test
    void mitBegriff_pruefetDenAnzeigenamen_zeilenumbruchUndEigeneZeilenWerdenAbgelehnt() {
        EigeneBegriffe stand = aufbauen(EigeneBegriffeTestdaten.e1Begriffe());
        byte[] vorher = stand.inhalt();
        String marke = EigeneBegriffeTestdaten.MARKE;
        String[] anzeigen = {"Server\nwort = " + marke, "Server\n[ZZZ]\nanzeige = " + marke, marke + "\r", "", " ",
            " " + marke, marke + " ", marke + "\t", "A".repeat(41), marke + "!", marke + "=", "[" + marke + "]"};
        for (int i = 0; i < anzeigen.length; i++) {
            String anzeige = anzeigen[i];
            // ein neuer Typ nimmt die Anzeige in den Eintrag auf, ein vorhandener ignorierte sie bisher
            for (String typ : new String[] {"NEUERTYP", "PROGRAMM"}) {
                IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                        () -> stand.mitBegriff("Zusatzwort", typ, anzeige), "Anzeige " + i + " bei " + typ);
                assertEquals("begriff", e.getMessage());
                assertFalse(e.toString().contains(marke), "Marke in der Ausnahme " + i);
            }
        }
        assertTrue(Arrays.equals(vorher, stand.inhalt()), "Stand unveraendert");
        // eine gueltige Anzeige mit Leerzeichen, Ziffer und Bindestrich innen wird angenommen
        assertEquals(3, stand.mitBegriff("Zusatzwort", "NEUERTYP", "Neue Art-2").anzahl());
    }

    @Test
    void sichtenNennenKeinenInhalt() {
        EigeneBegriffe stand = EigeneBegriffe.leer().mitBegriff(EigeneBegriffeTestdaten.MARKE + "x", "PROGRAMM",
                "Programm");
        Art art = EigeneBegriffeTestdaten.PROGRAMM;
        List<String> sichten = List.of(stand.toString(), stand.begriffe().get(0).toString(),
                stand.anzeigenamen().toString(), stand.erkenner().orElseThrow().toString(),
                String.valueOf(stand.erkenner()), art.toString());
        for (String s : sichten) {
            assertFalse(s.contains(EigeneBegriffeTestdaten.MARKE) || s.contains("PROGRAMM") || s.contains("Programm"),
                    "Inhalt in einer Sicht");
        }
        assertEquals("EigeneBegriffe[anzahl=1]", stand.toString());
        assertEquals("Begriff", stand.begriffe().get(0).toString());
    }

    @Test
    void bruecke_scanFabrikLehntNichtLesbarenInhaltMitFesterMeldungAb() {
        byte[] kaputt = (EigeneBegriffeTestdaten.KOPF + EigeneBegriffeTestdaten.MARKE).getBytes(StandardCharsets.UTF_8);
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> BegriffePruefstand.ECHT.bauen(null, kaputt));
        assertEquals("inhalt", e.getMessage());
    }
}
