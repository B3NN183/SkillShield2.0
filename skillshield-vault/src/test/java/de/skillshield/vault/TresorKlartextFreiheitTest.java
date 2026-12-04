package de.skillshield.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.vault.TresorFormat.Ausgang;
import de.skillshield.vault.TresorFormat.Entschluesselt;
import de.skillshield.vault.TresorTestdaten.SpeicherAblage;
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

    // ---------------------------------------------------------------------------------- Tresor (T-4)

    private static void pruefeText(String text, String id) {
        assertFalse(text.contains(MARKE), "marke: " + id);
        assertFalse(text.contains("probe"), "name: " + id);
        assertFalse(text.contains("100000"), "iterationen: " + id);
        assertFalse(text.contains("1000000"), "iterationen: " + id);
        assertFalse(text.contains("Tresordatei"), "feste Fehlertexte der Ablage: " + id);
    }

    @Test
    void tresor_markeAlsPasswortUndInhalt_dieDateiEnthaeltNichts_undKeineAusgabeNenntSie() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = TresorTestAufbau.offen(ablage);
        List<String> texte = new ArrayList<>();
        texte.add(tresor.toString());
        texte.add(tresor.handlungen().toString());
        List<TresorErgebnis> ergebnisse = new ArrayList<>();

        ergebnisse.add(tresor.einrichten(MARKE.toCharArray(), MARKE.toCharArray()));
        assertEquals(TresorErgebnis.OK, ergebnisse.get(0));
        ergebnisse.add(tresor.eintragSchreiben("probe", MARKE.getBytes(StandardCharsets.UTF_8)));
        ergebnisse.add(tresor.eintragSchreiben("zweiter", MARKE.getBytes(StandardCharsets.UTF_8)));
        texte.add(tresor.toString());
        Lesung lesung = tresor.eintragLesen("probe");
        assertTrue(Arrays.equals(MARKE.getBytes(StandardCharsets.UTF_8), lesung.inhalt().orElseThrow()), "inhalt");
        texte.add(lesung.toString());
        texte.add(tresor.eintragLesen("fehlt").toString());
        texte.add(tresor.namen().toString());
        ergebnisse.add(tresor.passwortAendern(MARKE.toCharArray(), TresorTestdaten.passwortA(),
                TresorTestdaten.passwortA()));
        ergebnisse.add(tresor.passwortAendern(MARKE.toCharArray(), MARKE.toCharArray(), MARKE.toCharArray()));
        ergebnisse.add(tresor.passwortAendern(TresorTestdaten.passwortA(), MARKE.toCharArray(),
                MARKE.toCharArray()));
        ergebnisse.add(tresor.eintragEntfernen("zweiter"));
        ergebnisse.add(tresor.eintragSchreiben("gross", new byte[Tresor.MAX_INHALT + 1]));
        ergebnisse.add(tresor.zuruecksetzen(MARKE.toCharArray(), MARKE.toCharArray()));
        ergebnisse.add(tresor.eintragSchreiben("probe", MARKE.getBytes(StandardCharsets.UTF_8)));
        byte[] datei = TresorTestAufbau.datei(ablage);

        assertFalse(enthaelt(datei, MARKE.getBytes(StandardCharsets.UTF_8)), "datei-marke");
        assertFalse(enthaelt(datei, "probe".getBytes(StandardCharsets.US_ASCII)), "datei-name-probe");
        assertFalse(enthaelt(datei, "zweiter".getBytes(StandardCharsets.US_ASCII)), "datei-name-zweiter");
        tresor.sperren();
        texte.add(tresor.toString());
        texte.add(tresor.eintragLesen("probe").toString());
        ergebnisse.add(tresor.entsperren(TresorTestdaten.passwortB()));
        ergebnisse.add(tresor.entsperren(MARKE.toCharArray()));
        ergebnisse.add(tresor.eintragSchreiben("probe", new byte[1]));
        tresor.ohneTresorFortfahren();
        texte.add(tresor.toString());
        for (TresorErgebnis e : ergebnisse) {
            texte.add(e.toString());
            texte.add(e.name());
        }
        for (TresorZustand z : TresorZustand.values()) {
            texte.add(z.toString());
        }
        for (TresorHandlung h : TresorHandlung.values()) {
            texte.add(h.toString());
        }
        for (TresorErgebnis e : TresorErgebnis.values()) {
            texte.add(e.toString());
        }

        for (int i = 0; i < texte.size(); i++) {
            pruefeText(texte.get(i), "text-" + i);
        }
    }

    @Test
    void tresor_ausnahmen_habenFesteTexteOhneUrsache_keinNameKeinPasswort() {
        Tresor tresor = TresorTestAufbau.eingerichtet(new SpeicherAblage());
        List<Throwable> fehler = new ArrayList<>();
        fehler.add(assertThrows(IllegalArgumentException.class, () -> tresor.eintragSchreiben(MARKE, new byte[1])));
        fehler.add(assertThrows(IllegalArgumentException.class, () -> tresor.eintragLesen(MARKE)));
        fehler.add(assertThrows(IllegalArgumentException.class, () -> tresor.eintragEntfernen(MARKE)));
        fehler.add(assertThrows(NullPointerException.class, () -> tresor.eintragSchreiben(null, new byte[1])));
        fehler.add(assertThrows(NullPointerException.class, () -> tresor.eintragSchreiben("probe", null)));
        fehler.add(assertThrows(NullPointerException.class, () -> tresor.einrichten(MARKE.toCharArray(), null)));
        fehler.add(assertThrows(NullPointerException.class, () -> tresor.entsperren(null)));
        fehler.add(assertThrows(NullPointerException.class, () -> tresor.passwortAendern(null, null, null)));
        fehler.add(assertThrows(NullPointerException.class, () -> tresor.zuruecksetzen(null, null)));
        fehler.add(assertThrows(NullPointerException.class, () -> Passwortregel.pruefen(null, null)));
        fehler.add(assertThrows(IllegalArgumentException.class, () -> Tresor.oeffnenMitIterationen(
                new SpeicherAblage()::lesen, new SpeicherAblage()::ersetzen, 99_999)));
        fehler.add(assertThrows(NullPointerException.class, () -> new Lesung(null, java.util.Optional.empty())));
        fehler.add(assertThrows(NullPointerException.class, () -> new Namensliste(TresorErgebnis.OK, null)));

        for (int i = 0; i < fehler.size(); i++) {
            Throwable t = fehler.get(i);
            assertNull(t.getCause(), "keine weitergereichte Ursache " + i);
            assertNotNull(t.getMessage(), "fester Text " + i);
            pruefeText(t.getMessage(), "meldung-" + i);
            pruefeText(t.toString(), "toString-" + i);
            assertTrue(t.getMessage().length() <= 20, "kurzer fester Text " + i);
        }
    }

    @Test
    void tresor_fehlerDerAblage_gelangenNieNachAussen_nurAlsErgebnis() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = TresorTestAufbau.offen(ablage);
        ablage.lesefehlerSetzen(true);
        ablage.schreibfehlerSetzen(true);

        // kein Aufruf wirft: der Fehlertext "Tresordatei" der Ablage und jede Ursache bleiben im Tresor
        List<String> texte = new ArrayList<>();
        texte.add(tresor.einrichten(MARKE.toCharArray(), MARKE.toCharArray()).toString());
        texte.add(tresor.entsperren(MARKE.toCharArray()).toString());
        texte.add(tresor.zuruecksetzen(MARKE.toCharArray(), MARKE.toCharArray()).toString());
        texte.add(tresor.eintragSchreiben("probe", MARKE.getBytes(StandardCharsets.UTF_8)).toString());
        texte.add(tresor.namen().toString());
        texte.add(tresor.toString());
        for (int i = 0; i < texte.size(); i++) {
            pruefeText(texte.get(i), "ablagefehler-" + i);
        }
    }

    @Test
    void lesungUndNamensliste_toStringNenntNurDasErgebnis() {
        Lesung lesung = new Lesung(TresorErgebnis.OK, java.util.Optional.of(MARKE.getBytes(StandardCharsets.UTF_8)));
        Namensliste namen = new Namensliste(TresorErgebnis.OK, List.of("probe", "zweiter"));

        assertEquals("Lesung[OK]", lesung.toString());
        assertEquals("Namensliste[OK]", namen.toString());
        pruefeText(lesung.toString(), "lesung");
        pruefeText(namen.toString(), "namen");
    }
}
