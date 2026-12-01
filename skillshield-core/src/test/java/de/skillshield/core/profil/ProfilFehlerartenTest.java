package de.skillshield.core.profil;

import static de.skillshield.core.profil.ProfilLeserHilfen.KOPF;
import static de.skillshield.core.profil.ProfilLeserHilfen.MARKE;
import static de.skillshield.core.profil.ProfilLeserHilfen.PRUEFSUMME;
import static de.skillshield.core.profil.ProfilLeserHilfen.ausnahmeTexte;
import static de.skillshield.core.profil.ProfilLeserHilfen.bytes;
import static de.skillshield.core.profil.ProfilLeserHilfen.datei;
import static de.skillshield.core.profil.ProfilLeserHilfen.enthaeltMarke;
import static de.skillshield.core.profil.ProfilLeserHilfen.fehlerListe;
import static de.skillshield.core.profil.ProfilLeserHilfen.lesen;
import static de.skillshield.core.profil.ProfilLeserHilfen.utf8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Je Fehlerart ein Inhalt mit der Marke in der fehlerhaften Zeile (AK-21, AK-54; Plan 6.1): richtige Zeile, richtige
 * Fehlerart, und die Marke steht in keiner Meldung, keinem {@code toString()} und keiner Ausnahme. Die Fehlerart
 * {@code KEINE_NORMALE_DATEI} entsteht erst bei der Lesestelle (Modul io); hier wird sie als Wert geprueft.
 */
class ProfilFehlerartenTest {

    private static final String BASIS = KOPF + "[PROGRAMM]\nwort = Gueltig\n";

    /** Ein Fall: erwartete Fehlerart, erwartete Zeile (0 = Datei) und der Inhalt. */
    private record Fall(Fehlerart art, int zeile, byte[] inhalt) {
    }

    private static List<Fall> faelle() {
        List<Fall> f = new ArrayList<>();
        byte[] zuGross = new byte[ProfilLeser.MAX_BYTES + 1];
        byte[] marke = utf8(MARKE);
        System.arraycopy(marke, 0, zuGross, 0, marke.length);
        f.add(new Fall(Fehlerart.DATEI_ZU_GROSS, 0, zuGross));
        f.add(new Fall(Fehlerart.UNGUELTIGES_ZEICHEN, 5,
                bytes(utf8(BASIS + "praefix = " + MARKE), bytes(0xFF), utf8("\n"))));
        f.add(new Fall(Fehlerart.ZEILE_ZU_LANG, 5, utf8(BASIS + "# " + MARKE.repeat(50) + "\n")));
        f.add(new Fall(Fehlerart.ZEILE_UNVERSTAENDLICH, 5, utf8(BASIS + MARKE + " ohne Gleichheitszeichen\n")));
        f.add(new Fall(Fehlerart.UNBEKANNTER_SCHLUESSEL, 5, utf8(BASIS + MARKE + " = x\n")));
        f.add(new Fall(Fehlerart.ART_NICHT_UNTERSTUETZT, 5, utf8(BASIS + "domaene = " + MARKE + "\n")));
        f.add(new Fall(Fehlerart.OPTION_DOPPELT, 6, utf8(BASIS + "stufe = sicher\nstufe = " + MARKE + "\n")));
        f.add(new Fall(Fehlerart.UNGUELTIGER_OPTIONSWERT, 5, utf8(BASIS + "stufe = " + MARKE + "\n")));
        f.add(new Fall(Fehlerart.KOPFANGABE, 1,
                utf8("profil-version = " + MARKE + "\nprofil-name = Beispiel-KV\n[PROGRAMM]\nwort = Gueltig\n")));
        f.add(new Fall(Fehlerart.UNGUELTIGER_TYPNAME, 5, utf8(BASIS + "[" + MARKE + "]\nwort = Zweites\n")));
        f.add(new Fall(Fehlerart.EINGEBAUTER_TYPNAME, 5, utf8(BASIS + "[PFAD]\nwort = " + MARKE + "\n")));
        f.add(new Fall(Fehlerart.ABSCHNITT_DOPPELT, 5, utf8(BASIS + "[PROGRAMM]\nwort = " + MARKE + "\n")));
        f.add(new Fall(Fehlerart.ABSCHNITT_OHNE_EINTRAG, 5,
                utf8(BASIS + "[ZWEITER]\n# " + MARKE + "\nstufe = sicher\n")));
        f.add(new Fall(Fehlerart.EINTRAG_VOR_ABSCHNITT, 3,
                utf8(KOPF + "wort = " + MARKE + "\n[PROGRAMM]\nwort = Gueltig\n")));
        f.add(new Fall(Fehlerart.UNGUELTIGER_EINTRAG, 5, utf8(BASIS + "wort = " + MARKE + " # Programm\n")));
        f.add(new Fall(Fehlerart.DOPPELTER_EINTRAG, 6, utf8(BASIS + "wort = " + MARKE + "\nwort = " + MARKE + "\n")));
        StringBuilder viele = new StringBuilder(KOPF).append("[PROGRAMM]\n");
        for (int i = 0; i < ProfilLeser.MAX_EINTRAEGE; i++) {
            viele.append("wort = Eintrag").append(i).append('\n');
        }
        viele.append("wort = ").append(MARKE).append('\n');
        f.add(new Fall(Fehlerart.ZU_VIELE_EINTRAEGE, 2 + 1 + ProfilLeser.MAX_EINTRAEGE + 1, utf8(viele.toString())));
        return f;
    }

    private static void keineMarke(String fall, ProfilZustand z) {
        assertFalse(enthaeltMarke(z.toString()), fall + ": toString");
        for (ProfilFehler pf : z.fehler()) {
            assertFalse(enthaeltMarke(pf.toString()), fall + ": ProfilFehler.toString");
            assertFalse(enthaeltMarke(pf.art().text()), fall + ": text");
            assertFalse(enthaeltMarke(pf.art().name()), fall + ": name");
        }
        assertFalse(enthaeltMarke(z.fehler().toString()), fall + ": Liste");
        assertFalse(enthaeltMarke(z.anzeigenamen().toString()), fall + ": anzeigenamen");
    }

    @Test
    void jedeFehlerartEntstehtMitRichtigerZeile_undDieMarkeTauchtNirgendsAuf() {
        Set<Fehlerart> gesehen = EnumSet.noneOf(Fehlerart.class);
        for (Fall fall : faelle()) {
            String id = fall.art().name();
            assertTrue(fall.art() == Fehlerart.DATEI_ZU_GROSS || enthaeltMarke(new String(fall.inhalt(),
                    java.nio.charset.StandardCharsets.ISO_8859_1)), id + ": Marke im Inhalt");
            ProfilZustand z = lesen(fall.inhalt());
            assertEquals(ProfilZustand.Art.FEHLERHAFT, z.art(), id);
            assertEquals(List.of(fall.zeile() + ":" + fall.art().name()), fehlerListe(z), id);
            assertFalse(z.weitereFehler(), id);
            assertEquals(List.of(), z.abschnitte(), id);
            keineMarke(id, z);
            gesehen.add(fall.art());
        }
        gesehen.add(Fehlerart.KEINE_NORMALE_DATEI);
        assertEquals(EnumSet.allOf(Fehlerart.class), gesehen);
    }

    @Test
    void keineNormaleDatei_istEinDateifehlerOhneZeilennummer_ohneMarke() {
        ProfilFehler f = new ProfilFehler(0, Fehlerart.KEINE_NORMALE_DATEI);
        ProfilZustand z = ProfilZustand.fehlerhaft(List.of(f), false);
        assertEquals("0:KEINE_NORMALE_DATEI", fehlerListe(z).get(0));
        keineMarke("KEINE_NORMALE_DATEI", z);
    }

    @Test
    void fehlerartenHabenFesteEindeutigeTexteOhneInhalt() {
        assertEquals(18, Fehlerart.values().length);
        Set<String> texte = new HashSet<>();
        for (Fehlerart a : Fehlerart.values()) {
            assertFalse(a.text().isBlank(), a.name());
            assertTrue(texte.add(a.text()), "Text eindeutig: " + a.name());
            assertFalse(enthaeltMarke(a.text()), a.name());
        }
        assertEquals(Set.of(Fehlerart.DATEI_ZU_GROSS, Fehlerart.KEINE_NORMALE_DATEI),
                EnumSet.copyOf(java.util.Arrays.stream(Fehlerart.values()).filter(Fehlerart::dateiweit).toList()));
    }

    @Test
    void profilFehler_pruefteZeileGegenFehlerart() {
        assertEquals("art", assertThrows(NullPointerException.class, () -> new ProfilFehler(1, null)).getMessage());
        assertThrows(IllegalArgumentException.class, () -> new ProfilFehler(0, Fehlerart.UNGUELTIGER_EINTRAG));
        assertThrows(IllegalArgumentException.class, () -> new ProfilFehler(-1, Fehlerart.UNGUELTIGER_EINTRAG));
        assertThrows(IllegalArgumentException.class, () -> new ProfilFehler(3, Fehlerart.DATEI_ZU_GROSS));
        assertThrows(IllegalArgumentException.class, () -> new ProfilFehler(1, Fehlerart.KEINE_NORMALE_DATEI));
        assertEquals("ProfilFehler[zeile=7, art=OPTION_DOPPELT]",
                new ProfilFehler(7, Fehlerart.OPTION_DOPPELT).toString());
    }

    @Test
    void geladenerZustand_toStringNenntWederNamenNochEintraege() {
        String text = "profil-version = 1\nprofil-name = " + MARKE + "\n[" + "PROGRAMM" + "]\nanzeige = " + MARKE
                + "\nwort = " + MARKE + "\nkontext = " + MARKE + "\nausser = " + MARKE + "\n";
        ProfilZustand z = lesen(text);
        assertEquals(ProfilZustand.Art.GELADEN, z.art());
        assertTrue(MARKE.equals(z.name()), "Name wird uebernommen");
        assertFalse(enthaeltMarke(z.toString()));
        assertTrue("ProfilZustand[art=GELADEN, eintraege=1, fehler=0]".equals(z.toString()), "toString");
        // Typ- und Anzeigenamen stehen in der Abbildung, aber nicht in ihrem toString()
        assertEquals(1, z.anzeigenamen().size());
        assertTrue(MARKE.equals(z.anzeigenamen().get("PROGRAMM")), "Anzeigename wird uebernommen");
        assertFalse(enthaeltMarke(z.anzeigenamen().toString()), "anzeigenamen().toString()");
        assertTrue("Anzeigenamen[eintraege=1]".equals(z.anzeigenamen().toString()), "toString Anzeigenamen");
        assertFalse(enthaeltMarke(z.abschnitte().toString()));
        assertFalse(enthaeltMarke(z.abschnitte().get(0).toString()));
        assertFalse(enthaeltMarke(ProfilZustand.keinProfil().toString()));
    }

    @Test
    void ausnahmenDerKlassenEnthaltenDieMarkeNicht() {
        Map<String, Throwable> ausnahmen = new java.util.LinkedHashMap<>();
        byte[] daten = utf8(KOPF + "wort = " + MARKE + "\n");
        ausnahmen.put("daten null",
                assertThrows(NullPointerException.class, () -> ProfilLeser.lesen(null, PRUEFSUMME)));
        ausnahmen.put("pruefsumme null",
                assertThrows(NullPointerException.class, () -> ProfilLeser.lesen(daten, null)));
        ausnahmen.put("pruefsumme Marke", assertThrows(IllegalArgumentException.class,
                () -> ProfilLeser.lesen(daten, MARKE + "x".repeat(51))));
        // Umgestellt durch profil-grundlage T-4: vorher wurde hier eine gueltige Datei benutzt, deren erkenner()
        // bis T-4 immer warf; ab T-4 liefert der Zustand GELADEN einen Erkenner, die Ausnahme gibt es nur noch
        // ausserhalb von GELADEN (hier: Eintrag vor dem ersten Abschnitt, Zustand FEHLERHAFT).
        ausnahmen.put("erkenner", assertThrows(IllegalStateException.class, () -> lesen(datei("wort = " + MARKE))
                .erkenner()));
        ausnahmen.put("name", assertThrows(IllegalStateException.class, () -> lesen(datei("wort = " + MARKE)).name()));
        ausnahmen.put("pruefsumme", assertThrows(IllegalStateException.class,
                () -> lesen(datei("wort = " + MARKE)).pruefsumme()));
        ausnahmen.put("fehlerhaft leer", assertThrows(IllegalArgumentException.class,
                () -> ProfilZustand.fehlerhaft(List.of(), false)));
        ausnahmen.put("fehlerhaft null", assertThrows(NullPointerException.class,
                () -> ProfilZustand.fehlerhaft(null, false)));
        ausnahmen.put("ProfilFehler art", assertThrows(NullPointerException.class, () -> new ProfilFehler(1, null)));
        ausnahmen.put("ProfilFehler zeile", assertThrows(IllegalArgumentException.class,
                () -> new ProfilFehler(0, Fehlerart.ZEILE_ZU_LANG)));
        for (Map.Entry<String, Throwable> e : ausnahmen.entrySet()) {
            for (String t : ausnahmeTexte(e.getValue())) {
                assertFalse(enthaeltMarke(t), e.getKey());
            }
            assertEquals(null, e.getValue().getCause(), e.getKey());
            assertEquals(0, e.getValue().getSuppressed().length, e.getKey());
        }
        assertEquals("kein Erkenner", ausnahmen.get("erkenner").getMessage());
    }
}
