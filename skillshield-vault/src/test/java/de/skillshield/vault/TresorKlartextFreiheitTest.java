package de.skillshield.vault;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.vault.TresorFormat.Ausgang;
import de.skillshield.vault.TresorFormat.Entschluesselt;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.SortedMap;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/**
 * Kein Klartext (tresor-grundlage T-3, Teil Format; AK-15, AK-31, G-5): Die Datei enthaelt weder Passwort noch
 * Schluessel noch Eintragsnamen noch Inhalt; {@code toString()}, Meldungen und Ausnahmen der Klassen des Formats
 * nennen weder die Marke noch das Passwort, Salt, Nonce oder die Iterationszahl. Die Marke steht einmal als
 * Passwort und einmal als Inhalt. Die Pruefungen vergleichen Wahrheitswerte; ein Fehlschlag nennt nur die Fall-ID.
 */
class TresorKlartextFreiheitTest {

    private static final String MARKE = TresorTestdaten.MARKE;

    private static boolean enthaelt(byte[] heuhaufen, byte[] nadel) {
        outer:
        for (int i = 0; i + nadel.length <= heuhaufen.length; i++) {
            for (int j = 0; j < nadel.length; j++) {
                if (heuhaufen[i + j] != nadel[j]) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }

    private static byte[] utf8(char[] text) {
        return new String(text).getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] dateiMitMarke(char[] passwort) {
        SortedMap<String, byte[]> eintraege = new TreeMap<>();
        eintraege.put("probe", MARKE.getBytes(StandardCharsets.UTF_8));
        eintraege.put("zweiter", TresorTestdaten.formatDaten());
        byte[] salt = TresorFormat.neuerSalt();
        byte[] schluessel = Schluesselableitung.ableiten(passwort, salt, 100_000);
        return TresorFormat.verschluesseln(schluessel, salt, 100_000, Eintraege.bauen(eintraege));
    }

    @Test
    void datei_enthaeltWederMarkeNochPasswortNochNamenNochInhalt() {
        char[][] passwoerter = {MARKE.toCharArray(), TresorTestdaten.passwortA(),
            TresorTestdaten.passwortUmlaute()};
        for (int i = 0; i < passwoerter.length; i++) {
            byte[] datei = dateiMitMarke(passwoerter[i]);

            assertFalse(enthaelt(datei, MARKE.getBytes(StandardCharsets.UTF_8)), "marke-" + i);
            assertFalse(enthaelt(datei, utf8(passwoerter[i])), "passwort-" + i);
            assertFalse(enthaelt(datei, "probe".getBytes(StandardCharsets.US_ASCII)), "name-probe-" + i);
            assertFalse(enthaelt(datei, "zweiter".getBytes(StandardCharsets.US_ASCII)), "name-zweiter-" + i);
            assertFalse(enthaelt(datei, TresorTestdaten.formatDaten()), "inhalt-abc-" + i);
        }
    }

    @Test
    void datei_enthaeltKeinenSchluesselUndKeinenHinweisDarauf() {
        byte[] salt = TresorFormat.neuerSalt();
        byte[] schluessel = Schluesselableitung.ableiten(MARKE.toCharArray(), salt, 100_000);
        SortedMap<String, byte[]> eintraege = new TreeMap<>();
        eintraege.put("probe", MARKE.getBytes(StandardCharsets.UTF_8));
        byte[] datei = TresorFormat.verschluesseln(schluessel, salt, 100_000, Eintraege.bauen(eintraege));

        assertFalse(enthaelt(datei, schluessel), "schluessel");
        for (int i = 0; i + 8 <= schluessel.length; i += 8) {
            byte[] teil = Arrays.copyOfRange(schluessel, i, i + 8);
            assertFalse(enthaelt(datei, teil), "schluesselteil-" + i);
        }
    }

    @Test
    void toStringUndAusnahmen_nennenWedMarkeNochPasswortNochWerte() {
        List<String> texte = new ArrayList<>();
        Kopf kopf = TresorFormat.pruefeStruktur(TresorTestdaten.formatvektor100k()).orElseThrow();
        texte.add(kopf.toString());
        Entschluesselt falsch = TresorFormat.entschluesseln(TresorTestdaten.formatvektor100k(),
                MARKE.toCharArray());
        assertTrue(falsch.ausgang() == Ausgang.PASSWORT_FALSCH_ODER_VERAENDERT);
        texte.add(falsch.toString());
        texte.add(TresorFormat.entschluesseln(new byte[3], MARKE.toCharArray()).toString());
        SortedMap<String, byte[]> mitMarke = new TreeMap<>();
        mitMarke.put("probe", MARKE.getBytes(StandardCharsets.UTF_8));
        texte.add(new Entschluesselt(Ausgang.OK, mitMarke).toString());

        List<Throwable> fehler = new ArrayList<>();
        fehler.add(assertThrows(IllegalArgumentException.class,
                () -> Schluesselableitung.ableiten(MARKE.toCharArray(), new byte[3], 123_456)));
        fehler.add(assertThrows(IllegalArgumentException.class,
                () -> Schluesselableitung.ableiten(MARKE.toCharArray(), TresorTestdaten.formatSalt(), 99_999)));
        fehler.add(assertThrows(IllegalArgumentException.class,
                () -> TresorFormat.verschluesseln(MARKE.getBytes(StandardCharsets.UTF_8),
                        TresorTestdaten.formatSalt(), 100_000, MARKE.getBytes(StandardCharsets.UTF_8))));
        fehler.add(assertThrows(IllegalArgumentException.class,
                () -> TresorFormat.kopfBauen(123_456, new byte[3], TresorTestdaten.formatNonce(), 30)));
        SortedMap<String, byte[]> ungueltigerName = new TreeMap<>();
        ungueltigerName.put(MARKE, MARKE.getBytes(StandardCharsets.UTF_8));
        fehler.add(assertThrows(IllegalArgumentException.class, () -> Eintraege.bauen(ungueltigerName)));
        fehler.add(assertThrows(IllegalArgumentException.class, () -> TresorFormat
                .entschluesselnMitSchluessel(TresorTestdaten.formatvektor100k(), MARKE.getBytes(
                        StandardCharsets.UTF_8))));
        for (Throwable t : fehler) {
            assertNull(t.getCause(), "keine weitergereichte Ursache");
            assertNotNull(t.getMessage());
            texte.add(t.getMessage());
            texte.add(t.toString());
        }

        for (int i = 0; i < texte.size(); i++) {
            String t = texte.get(i);
            assertFalse(t.contains(MARKE), "marke-text-" + i);
            assertFalse(t.contains("probe"), "name-text-" + i);
            assertFalse(t.contains("123456"), "iterationen-text-" + i);
            assertFalse(t.contains("100000"), "iterationen-text-" + i);
        }
    }
}
