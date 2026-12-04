package de.skillshield.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.vault.TresorTestdaten.SpeicherAblage;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Passwortregeln D-5 (tresor-grundlage T-4; AK-4): 12 und 128 Zeichen gueltig, 11 und 129 nicht, Zeichen sind
 * Codepoints nach NFC, leer und nur Leerraum, Wiederholung auch nur in der Grossschreibung, NFC-Gleichheit, innere
 * Leerzeichen, Zeichen ausserhalb der Grundebene. Die Pruefung ueberschreibt die Felder nicht. Meldungen nennen nur
 * Fall-IDs, nie ein Passwort.
 */
class PasswortregelTest {

    private static char[] zeichen(int anzahl, int codepoint) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < anzahl; i++) {
            b.appendCodePoint(codepoint);
        }
        return b.toString().toCharArray();
    }

    private static TresorErgebnis pruefe(char[] pw) {
        return Passwortregel.pruefen(pw, pw.clone());
    }

    @Test
    void grenzen_zwoelfUndHundertachtundzwanzigGueltig_elfUndHundertneunundzwanzigNicht() {
        assertEquals(TresorErgebnis.OK, pruefe(TresorTestdaten.passwortMinimum()));
        assertEquals(TresorErgebnis.OK, pruefe(TresorTestdaten.passwortMaximum()));
        assertEquals(TresorErgebnis.PASSWORT_ZU_KURZ, pruefe(TresorTestdaten.passwortZuKurz()));
        assertEquals(TresorErgebnis.PASSWORT_ZU_LANG, pruefe(TresorTestdaten.passwortZuLang()));
        assertEquals(12, TresorTestdaten.passwortMinimum().length);
        assertEquals(11, TresorTestdaten.passwortZuKurz().length);
        assertEquals(128, TresorTestdaten.passwortMaximum().length);
        assertEquals(129, TresorTestdaten.passwortZuLang().length);
        assertEquals(12, Passwortregel.MIN);
        assertEquals(128, Passwortregel.MAX);
    }

    @Test
    void leerUndNurLeerraum_sindLeer_auchZwoelfLeerzeichen() {
        assertEquals(TresorErgebnis.PASSWORT_LEER, pruefe(new char[0]));
        assertEquals(TresorErgebnis.PASSWORT_LEER, pruefe(zeichen(1, ' ')));
        assertEquals(TresorErgebnis.PASSWORT_LEER, pruefe(zeichen(12, ' ')));
        assertEquals(TresorErgebnis.PASSWORT_LEER, pruefe(zeichen(40, ' ')));
        for (int leerraum : new int[] {'\t', '\n', 0x00A0, 0x2003, 0x3000, 0x2007, 0x202F, 0x2028}) {
            assertEquals(TresorErgebnis.PASSWORT_LEER, pruefe(zeichen(15, leerraum)), "leerraum-" + leerraum);
        }
        // gemischter Leerraum
        assertEquals(TresorErgebnis.PASSWORT_LEER, pruefe(folge(' ', '\t', 0x00A0, 0x3000, ' ', '\n', ' ')));
    }

    private static char[] folge(int... codepoints) {
        StringBuilder b = new StringBuilder();
        for (int cp : codepoints) {
            b.appendCodePoint(cp);
        }
        return b.toString().toCharArray();
    }

    @Test
    void innereLeerzeichen_sindErlaubt_undZaehlenAlsZeichen() {
        assertEquals(TresorErgebnis.OK, pruefe("a b c d e f g h".toCharArray()));
        assertEquals(TresorErgebnis.OK, pruefe("  zwoelf zeichen mit Rand ".toCharArray()));
        // genau 12 Zeichen mit Leerzeichen innen, und 11
        assertEquals(TresorErgebnis.OK, pruefe("ab cd ef ghi".toCharArray()));
        assertEquals(TresorErgebnis.PASSWORT_ZU_KURZ, pruefe("ab cd ef gh".toCharArray()));
    }

    @Test
    void zeichenAusserhalbDerGrundebene_zaehlenAlsEinZeichen() {
        int schloss = 0x1F512;
        assertEquals(TresorErgebnis.OK, pruefe(zeichen(12, schloss)));
        assertEquals(24, zeichen(12, schloss).length);
        assertEquals(TresorErgebnis.PASSWORT_ZU_KURZ, pruefe(zeichen(11, schloss)));
        assertEquals(22, zeichen(11, schloss).length);
        assertEquals(TresorErgebnis.OK, pruefe(zeichen(128, schloss)));
        assertEquals(256, zeichen(128, schloss).length);
        assertEquals(TresorErgebnis.PASSWORT_ZU_LANG, pruefe(zeichen(129, schloss)));
        assertEquals(TresorErgebnis.OK, pruefe(TresorTestdaten.passwortUmlaute()));
    }

    @Test
    void laengeZaehltNachNfc_zerlegteUmlauteZaehlenEinfach() {
        // 11 Zeichen in NFC, zerlegt 22 Zeichen: nach NFC zu kurz
        char[] elfUe = Normalizer.normalize(new String(zeichen(11, 0x00FC)), Normalizer.Form.NFD).toCharArray();
        assertEquals(22, elfUe.length);
        assertEquals(TresorErgebnis.PASSWORT_ZU_KURZ, pruefe(elfUe));
        char[] zwoelfUe = Normalizer.normalize(new String(zeichen(12, 0x00FC)), Normalizer.Form.NFD).toCharArray();
        assertEquals(TresorErgebnis.OK, pruefe(zwoelfUe));
        // 129 Zeichen in NFC, zerlegt 258
        char[] zu = Normalizer.normalize(new String(zeichen(129, 0x00E4)), Normalizer.Form.NFD).toCharArray();
        assertEquals(TresorErgebnis.PASSWORT_ZU_LANG, pruefe(zu));
    }

    @Test
    void wiederholung_abweichendAuchNurInDerGrossschreibung() {
        char[] pw = TresorTestdaten.passwortA();
        char[] gross = TresorTestdaten.passwortA();
        gross[0] = Character.toLowerCase(gross[0]);
        char[] anders = TresorTestdaten.passwortB();
        char[] leerzeichen = Arrays.copyOf(TresorTestdaten.passwortA(), TresorTestdaten.passwortA().length + 1);
        leerzeichen[leerzeichen.length - 1] = ' ';

        assertEquals(TresorErgebnis.OK, Passwortregel.pruefen(pw, TresorTestdaten.passwortA()));
        assertEquals(TresorErgebnis.WIEDERHOLUNG_ABWEICHEND, Passwortregel.pruefen(pw, gross));
        assertEquals(TresorErgebnis.WIEDERHOLUNG_ABWEICHEND, Passwortregel.pruefen(pw, anders));
        assertEquals(TresorErgebnis.WIEDERHOLUNG_ABWEICHEND, Passwortregel.pruefen(pw, leerzeichen));
        assertEquals(TresorErgebnis.WIEDERHOLUNG_ABWEICHEND, Passwortregel.pruefen(pw, new char[0]));
    }

    @Test
    void wiederholung_inNfcGleich_istGleich() {
        assertEquals(TresorErgebnis.OK, Passwortregel.pruefen(TresorTestdaten.passwortUmlaute(),
                TresorTestdaten.passwortUmlauteZerlegt()));
        assertEquals(TresorErgebnis.OK, Passwortregel.pruefen(TresorTestdaten.passwortUmlauteZerlegt(),
                TresorTestdaten.passwortUmlaute()));
    }

    @Test
    void reihenfolge_leerVorKurzVorLangVorWiederholung() {
        assertEquals(TresorErgebnis.PASSWORT_LEER, Passwortregel.pruefen(zeichen(5, ' '), TresorTestdaten.passwortB()));
        assertEquals(TresorErgebnis.PASSWORT_ZU_KURZ, Passwortregel.pruefen(TresorTestdaten.passwortZuKurz(),
                TresorTestdaten.passwortB()));
        assertEquals(TresorErgebnis.PASSWORT_ZU_LANG, Passwortregel.pruefen(TresorTestdaten.passwortZuLang(),
                TresorTestdaten.passwortB()));
    }

    @Test
    void ohneWiederholung_nurDasPasswortWirdGeprueft() {
        assertEquals(TresorErgebnis.OK, Passwortregel.pruefen(TresorTestdaten.passwortA(), null));
        assertEquals(TresorErgebnis.PASSWORT_ZU_KURZ, Passwortregel.pruefen(TresorTestdaten.passwortZuKurz(), null));
        assertEquals(TresorErgebnis.PASSWORT_LEER, Passwortregel.pruefen(new char[0], null));
    }

    @Test
    void pruefen_ueberschreibtDieFelderNicht() {
        char[] pw = TresorTestdaten.passwortUmlauteZerlegt();
        char[] wdh = TresorTestdaten.passwortUmlaute();
        char[] pwKopie = pw.clone();
        char[] wdhKopie = wdh.clone();

        Passwortregel.pruefen(pw, wdh);

        assertTrue(Arrays.equals(pw, pwKopie), "passwort unveraendert");
        assertTrue(Arrays.equals(wdh, wdhKopie), "wiederholung unveraendert");
    }

    // ---------------------------------------------------------------------------------- Live-Pruefung ohne Normalizer

    @Test
    void pruefenOhneAngleichen_liefertBeiZeichenUnterU0300DasselbeWiePruefen() {
        char[][] passwoerter = {TresorTestdaten.passwortMinimum(), TresorTestdaten.passwortMaximum(),
            TresorTestdaten.passwortZuKurz(), TresorTestdaten.passwortZuLang(), new char[0], zeichen(14, ' '),
            TresorTestdaten.passwortA(), "Gr".concat(new String(new char[] {0x00FC, 0x00DF})).concat("e-Tresor-Test")
                .toCharArray()};
        char[][] wiederholungen = {null, TresorTestdaten.passwortA(), TresorTestdaten.passwortB(), new char[0]};
        for (int i = 0; i < passwoerter.length; i++) {
            for (int j = 0; j < wiederholungen.length; j++) {
                char[] wdh = wiederholungen[j] == null ? null : wiederholungen[j].clone();
                char[] pw = passwoerter[i].clone();
                assertEquals(Optional.of(Passwortregel.pruefen(pw, wdh)), Passwortregel.pruefenOhneAngleichen(pw, wdh),
                        "fall-" + i + "-" + j);
                assertTrue(Arrays.equals(pw, passwoerter[i]), "passwort unveraendert, fall-" + i + "-" + j);
            }
        }
    }

    @Test
    void pruefenOhneAngleichen_beiZeichenAbU0300_istDieLaengeErstBeimAbsendenPruefbar() {
        // kombinierendes Zeichen im Passwort, Euro-Zeichen, griechisch, Emoji; auch in der Wiederholung
        char[][] ab = {TresorTestdaten.passwortUmlauteZerlegt(), folge('a', 0x20AC, 'b'), folge(0x03B1, 0x03B2),
            zeichen(12, 0x1F512), folge('x', 0x0300)};
        for (int i = 0; i < ab.length; i++) {
            assertEquals(Optional.empty(), Passwortregel.pruefenOhneAngleichen(ab[i], null), "passwort-" + i);
            assertEquals(Optional.empty(), Passwortregel.pruefenOhneAngleichen(ab[i], ab[i].clone()), "paar-" + i);
            assertEquals(Optional.empty(), Passwortregel.pruefenOhneAngleichen(TresorTestdaten.passwortA(),
                    ab[i]), "wiederholung-" + i);
        }
        // die Grenze liegt genau bei U+0300
        assertEquals(Optional.of(TresorErgebnis.OK), Passwortregel.pruefenOhneAngleichen(
                folge(0x02FF, 'a', 'b', 'c', 'd', 'e', 'f', 'g', 'h', 'i', 'j', 'k'), null));
        assertEquals(Optional.empty(), Passwortregel.pruefenOhneAngleichen(
                folge(0x0300, 'a', 'b', 'c', 'd', 'e', 'f', 'g', 'h', 'i', 'j', 'k'), null));
    }

    @Test
    void pruefenOhneAngleichen_nullPasswortIstEinProgrammfehler() {
        NullPointerException e = assertThrows(NullPointerException.class,
                () -> Passwortregel.pruefenOhneAngleichen(null, null));

        assertEquals("passwort", e.getMessage());
    }

    @Test
    void nullPasswort_istEinProgrammfehlerMitFestemText() {
        NullPointerException e = assertThrows(NullPointerException.class, () -> Passwortregel.pruefen(null, null));

        assertEquals("passwort", e.getMessage());
    }

    // ---------------------------------------------------------------------------------- ueber den Tresor (AK-4)

    @Test
    void einrichten_jedeAblehnung_schreibtNichts() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = TresorTestAufbau.offen(ablage);
        int lesungen = ablage.lesungen();
        int ableitungen = Schluesselableitung.ableitungen();

        assertEquals(TresorErgebnis.PASSWORT_ZU_KURZ,
                tresor.einrichten(TresorTestdaten.passwortZuKurz(), TresorTestdaten.passwortZuKurz()));
        assertEquals(TresorErgebnis.PASSWORT_ZU_LANG,
                tresor.einrichten(TresorTestdaten.passwortZuLang(), TresorTestdaten.passwortZuLang()));
        assertEquals(TresorErgebnis.PASSWORT_LEER, tresor.einrichten(new char[0], new char[0]));
        assertEquals(TresorErgebnis.PASSWORT_LEER, tresor.einrichten(zeichen(20, ' '), zeichen(20, ' ')));
        assertEquals(TresorErgebnis.WIEDERHOLUNG_ABWEICHEND,
                tresor.einrichten(TresorTestdaten.passwortA(), TresorTestdaten.passwortB()));
        char[] gross = TresorTestdaten.passwortA();
        gross[0] = Character.toLowerCase(gross[0]);
        assertEquals(TresorErgebnis.WIEDERHOLUNG_ABWEICHEND, tresor.einrichten(TresorTestdaten.passwortA(), gross));

        assertEquals(0, ablage.schreibungen());
        assertTrue(ablage.inhaltKopie().isEmpty(), "keine Datei");
        assertEquals(lesungen, ablage.lesungen(), "Regelverstoss liest nichts");
        assertEquals(ableitungen, Schluesselableitung.ableitungen(), "Regelverstoss leitet nichts ab");
        assertEquals(TresorZustand.KEIN_TRESOR, tresor.zustand());
    }

    @Test
    void einrichten_gueltigeGrenzfaelle_werdenAngenommen() {
        char[][] gueltig = {TresorTestdaten.passwortMinimum(), TresorTestdaten.passwortMaximum(),
            TresorTestdaten.passwortUmlaute(), "mit inneren Leerzeichen drin".toCharArray(),
            zeichen(12, 0x1F512)};
        for (int i = 0; i < gueltig.length; i++) {
            SpeicherAblage ablage = new SpeicherAblage();
            Tresor tresor = TresorTestAufbau.offen(ablage);

            assertEquals(TresorErgebnis.OK, tresor.einrichten(gueltig[i].clone(), gueltig[i].clone()), "fall-" + i);
            assertEquals(TresorZustand.ENTSPERRT, tresor.zustand(), "fall-" + i);
            Tresor neu = TresorTestAufbau.offen(ablage);
            assertEquals(TresorErgebnis.OK, neu.entsperren(gueltig[i].clone()), "fall-" + i);
        }
    }

    @Test
    void nfcUndNfd_ergebenDenselbenSchluessel_beideRichtungen() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor eins = TresorTestAufbau.offen(ablage);
        assertEquals(TresorErgebnis.OK, eins.einrichten(TresorTestdaten.passwortUmlaute(),
                TresorTestdaten.passwortUmlaute()));
        assertEquals(TresorErgebnis.OK, eins.eintragSchreiben("probe", TresorTestdaten.formatDaten()));
        Tresor zerlegt = TresorTestAufbau.offen(ablage);

        assertEquals(TresorErgebnis.OK, zerlegt.entsperren(TresorTestdaten.passwortUmlauteZerlegt()));
        Lesung lesung = zerlegt.eintragLesen("probe");
        assertEquals(TresorErgebnis.OK, lesung.ergebnis());
        assertTrue(Arrays.equals(lesung.inhalt().orElseThrow(), TresorTestdaten.formatDaten()), "inhalt");

        SpeicherAblage andere = new SpeicherAblage();
        Tresor zwei = TresorTestAufbau.offen(andere);
        assertEquals(TresorErgebnis.OK, zwei.einrichten(TresorTestdaten.passwortUmlauteZerlegt(),
                TresorTestdaten.passwortUmlauteZerlegt()));
        Tresor normal = TresorTestAufbau.offen(andere);
        assertEquals(TresorErgebnis.OK, normal.entsperren(TresorTestdaten.passwortUmlaute()));
    }
}
