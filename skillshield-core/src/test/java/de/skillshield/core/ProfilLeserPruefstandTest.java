package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.profil.Fehlerart;
import de.skillshield.core.profil.ProfilFehler;
import de.skillshield.core.profil.ProfilLeser;
import de.skillshield.core.profil.ProfilZustand;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Die Profile des eingefrorenen Pruefstands (T-2) werden vom Leser fehlerfrei gelesen (Plan T-3): Profil A, Profil B,
 * das Maximalprofil (2 000 Eintraege, davon 1 000 Muster mit drei {@code *}) und die vier Gegnerprofile (sie sind
 * gueltig). Das Maximalprofil laedt in weniger als einer Sekunde (AK-55). Der Pruefstand selbst bleibt unveraendert;
 * der Test nutzt nur seine oeffentlichen Eingaben.
 */
class ProfilLeserPruefstandTest {

    private static final String PRUEFSUMME = "cd".repeat(32);
    private static final long GRENZE_NANOS = 1_000_000_000L;

    private static ProfilZustand lesen(String text) {
        return ProfilLeser.lesen(text.getBytes(StandardCharsets.UTF_8), PRUEFSUMME);
    }

    private static String fehler(ProfilZustand z) {
        StringBuilder b = new StringBuilder();
        for (ProfilFehler f : z.fehler()) {
            b.append(f.zeile()).append(':').append(f.art()).append(' ');
        }
        return b.toString();
    }

    @Test
    void profilA_undProfilB_ladenFehlerfrei() {
        ProfilZustand a = ProfilLeser.lesen(ProfilPruefstand.bytes("profil-a.txt"), PRUEFSUMME);
        assertEquals(ProfilZustand.Art.GELADEN, a.art(), fehler(a));
        assertEquals(1, a.eintraege());
        assertTrue("Beispiel-KV".equals(a.name()), "Profil A: Name");
        ProfilZustand b = ProfilLeser.lesen(ProfilPruefstand.bytes("profil-b.txt"), PRUEFSUMME);
        assertEquals(ProfilZustand.Art.GELADEN, b.art(), fehler(b));
        assertEquals(9, b.eintraege());
        // die LF-normalisierte Fassung (wie der Pruefstand sie nutzt) ergibt dasselbe
        ProfilZustand b2 = ProfilLeser.lesen(ProfilPruefstand.profilB(), PRUEFSUMME);
        assertEquals(b.toString(), b2.toString());
    }

    @Test
    void maximalprofil_ladetFehlerfrei_mit2000Eintraegen_unterEinerSekunde() {
        byte[] daten = ProfilGrenzlastEingaben.profilMax().getBytes(StandardCharsets.UTF_8);
        assertTrue(daten.length <= ProfilLeser.MAX_BYTES, "Groesse " + daten.length);
        // Aufwaermen, dann messen (das Laden der Klassen gehoert nicht zur Ladezeit der Datei)
        ProfilLeser.lesen(daten, PRUEFSUMME);
        long t0 = System.nanoTime();
        ProfilZustand z = ProfilLeser.lesen(daten, PRUEFSUMME);
        long dauer = System.nanoTime() - t0;
        assertEquals(ProfilZustand.Art.GELADEN, z.art(), fehler(z));
        assertEquals(ProfilGrenzlastEingaben.EINTRAEGE, z.eintraege());
        assertTrue("Maximalprofil".equals(z.name()), "Maximalprofil: Name");
        assertTrue(dauer < GRENZE_NANOS, "Ladezeit Maximalprofil in ms: " + dauer / 1_000_000);
    }

    @Test
    void maximalprofil_auchBeimErstenLadenUnterEinerSekunde() {
        byte[] daten = ProfilGrenzlastEingaben.profilMax().getBytes(StandardCharsets.UTF_8);
        long t0 = System.nanoTime();
        ProfilZustand z = ProfilLeser.lesen(daten, PRUEFSUMME);
        long dauer = System.nanoTime() - t0;
        assertEquals(ProfilZustand.Art.GELADEN, z.art());
        assertTrue(dauer < GRENZE_NANOS, "Ladezeit in ms: " + dauer / 1_000_000);
    }

    @Test
    void maximalprofilMitEinemEintragMehr_wirdAbgelehnt() {
        String zuViel = ProfilGrenzlastEingaben.profilMax() + "wort = ZusatzWortQ1\n";
        ProfilZustand z = lesen(zuViel);
        assertEquals(ProfilZustand.Art.FEHLERHAFT, z.art());
        assertEquals(1, z.fehler().size());
        assertTrue(z.fehler().get(0).art() == Fehlerart.ZU_VIELE_EINTRAEGE, "Fehlerart");
        // die Datei hat den letzten Abschnitt FUNDWORT; der Zusatz steht darin
        int zeilen = 0;
        for (int i = 0; i < zuViel.length(); i++) {
            if (zuViel.charAt(i) == '\n') {
                zeilen++;
            }
        }
        assertEquals(zeilen, z.fehler().get(0).zeile());
    }

    @Test
    void gegnerprofile_sindGueltig_undLadenUnterEinerSekunde() {
        List<String> profile = List.of(ProfilGrenzlastEingaben.gegnerProfil(),
                ProfilGrenzlastEingaben.gegnerProfil2(), ProfilGrenzlastEingaben.gegnerProfilFaltung(),
                ProfilGrenzlastEingaben.gegnerProfilSonderfach());
        for (int i = 0; i < profile.size(); i++) {
            byte[] daten = profile.get(i).getBytes(StandardCharsets.UTF_8);
            assertTrue(daten.length <= ProfilLeser.MAX_BYTES, "Groesse Gegnerprofil " + i);
            long t0 = System.nanoTime();
            ProfilZustand z = ProfilLeser.lesen(daten, PRUEFSUMME);
            long dauer = System.nanoTime() - t0;
            assertEquals(ProfilZustand.Art.GELADEN, z.art(), "Gegnerprofil " + i + ": " + fehler(z));
            assertEquals(ProfilGrenzlastEingaben.EINTRAEGE, z.eintraege(), "Gegnerprofil " + i);
            assertTrue(dauer < GRENZE_NANOS, "Ladezeit Gegnerprofil " + i);
        }
    }
}
