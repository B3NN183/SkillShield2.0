package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.profil.ProfilLeser;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.ProfilScanner;
import de.skillshield.core.recognizer.Recognizer;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.reidentify.ReidentificationResult;
import de.skillshield.core.reidentify.Reidentifier;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.BitSet;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Grenzlast des Profil-Erkenners (Plan profil-grundlage, Kapitel 7.2 und 1.5, T-5; Anforderung AK-55, AK-57
 * (Grenzlast), AK-60 (G-16)): Die elf Eingaben mit je einer Million Zeichen aus
 * {@link ProfilGrenzlastEingaben#eingaben()} laufen gegen das Maximalprofil (2 000 Eintraege, davon 1 000 Muster mit
 * je drei {@code *}); Scan mit {@code ProfilScanner} (Standard-Scan plus Profil), Pseudonymisierung und
 * Rueckuebersetzung brauchen je Schritt weniger als zwei Sekunden und der Scan liefert die exakte Fundzahl. Dazu
 * Schutzgarantie und Abdeckung wie in {@code GrenzlastTest}: die Abdeckung des Ergebnisses ist die des Standard-Scans
 * vereinigt mit den Kandidaten des Profil-Erkenners. Das Laden des Maximalprofils dauert weniger als eine Sekunde.
 *
 * <p>Die vier Gegner-Faelle ({@link ProfilGrenzlastEingaben#gegnerEingaben()}) gehoeren zu G-16: absichtlich boesartig
 * gebaute Profile, deren Laufzeit nur durch eine grosse Konstante begrenzt ist (Restrisiko vom Nutzer hingenommen).
 * Es gibt <b>keine Schranke</b>. Der Test laeuft sie an der Stichprobe (ganze Wiederholungseinheiten) und prueft die
 * exakte Fundzahl 0 und den Roundtrip; die Zeiten der vollen Eingaben von einer Million Zeichen nennt der
 * Abnahmebericht (sie liegen je Fall bei Sekunden bis Minuten und gehoeren nicht in jeden Build). Gegner-Fall 1 misst
 * nur den Masken-Vorfilter (alle Muster werden verworfen); teuer sind die Faelle 2 bis 4.
 *
 * <p>Meldungen nennen nur den Namen und die Nummer der Eingabe und Zahlen, nie Text oder Profilinhalt.
 */
class ProfilGrenzlastTest {

    private static final Duration GRENZE = Duration.ofSeconds(2);
    private static final Pseudonymizer PSEUDONYMIZER = new Pseudonymizer();
    private static final Reidentifier REIDENTIFIER = new Reidentifier();

    static Stream<Integer> nummern() {
        return IntStream.range(0, ProfilGrenzlastEingaben.eingaben().size()).boxed();
    }

    private static <T> T begrenzt(Supplier<T> schritt) {
        return assertTimeoutPreemptively(GRENZE, schritt::get);
    }

    private static Recognizer erkenner(String profil) {
        ProfilZustand z = ProfilLeser.lesen(profil.getBytes(StandardCharsets.UTF_8), "ab".repeat(32));
        assertEquals(ProfilZustand.Art.GELADEN, z.art(), "Profil der Eingabe laedt nicht");
        return z.erkenner();
    }

    private static BitSet abdeckung(List<Finding> funde) {
        BitSet bits = new BitSet();
        for (Finding f : funde) {
            bits.set(f.start(), f.end());
        }
        return bits;
    }

    private static long profilFunde(List<Finding> funde) {
        return funde.stream().filter(f -> f.source().startsWith("profil-")).count();
    }

    // ------------------------------------------------------------------ Laden

    @Test
    void maximalprofil_hat2000Eintraege_ladenDauertWenigerAlsEineSekunde() {
        String profil = ProfilGrenzlastEingaben.profilMax();
        ProfilZustand z = assertTimeoutPreemptively(Duration.ofSeconds(1),
                () -> ProfilLeser.lesen(profil.getBytes(StandardCharsets.UTF_8), "ab".repeat(32)));
        assertEquals(ProfilZustand.Art.GELADEN, z.art());
        assertEquals(ProfilGrenzlastEingaben.EINTRAEGE, z.eintraege());
    }

    // ------------------------------------------------------------------ AK-55: Eingaben mit Schranke

    @Test
    void eingaben_elfStueckMitEinerMillionZeichen() {
        List<ProfilGrenzlastEingaben.Eingabe> liste = ProfilGrenzlastEingaben.eingaben();
        assertEquals(11, liste.size());
        for (ProfilGrenzlastEingaben.Eingabe e : liste) {
            assertEquals(ProfilGrenzlastEingaben.LAENGE, e.text().length(), "Laenge: " + e.name());
        }
    }

    @ParameterizedTest(name = "Eingabe {0}")
    @MethodSource("nummern")
    void ak55_eingabe_dreiSchritteUnterZweiSekunden_exakteFundzahl_schutzgarantie(int nummer) {
        ProfilGrenzlastEingaben.Eingabe e = ProfilGrenzlastEingaben.eingaben().get(nummer);
        String id = "Eingabe " + nummer + " (" + e.name() + ")";
        Recognizer profil = erkenner(e.profil());
        ProfilScanner scanner = new ProfilScanner(TextScanner.standard(), profil);
        String text = e.text();

        List<Finding> funde = begrenzt(() -> scanner.scan(text));
        PseudonymizationResult pseudo = begrenzt(() -> PSEUDONYMIZER.pseudonymize(text, funde));
        ReidentificationResult zurueck = begrenzt(() -> REIDENTIFIER.restore(pseudo.text(), pseudo.mapping()));

        assertEquals(e.funde(), funde.size(), id + ": Fundzahl");
        assertEquals((long) e.funde(), profilFunde(funde), id + ": Profil-Funde");
        assertTrue(text.equals(zurueck.text()), id + ": Roundtrip nicht zeichengleich");
        assertTrue(zurueck.unresolved().isEmpty(), id + ": unaufgeloeste Platzhalter");
        if (e.funde() > 0) {
            assertFalse(pseudo.text().equals(text), id + ": Text mit Funden blieb unveraendert");
        }

        // Schutzgarantie und Abdeckung (ausserhalb der Zeitmessung): neu = Standard-Scan + Kandidaten des Profils
        BitSet soll = abdeckung(TextScanner.standard().scan(text));
        soll.or(abdeckung(profil.detect(text)));
        assertTrue(soll.equals(abdeckung(funde)), id + ": Abdeckung ist nicht Standard-Scan plus Kandidaten");
    }

    // ------------------------------------------------------------------ G-16: Gegner-Faelle ohne Schranke

    @Test
    void gegnerFaelle_vierStueck_mitStichprobe_exakteFundzahlNull_ohneSchranke() {
        List<ProfilGrenzlastEingaben.Eingabe> liste = ProfilGrenzlastEingaben.gegnerEingaben();
        assertEquals(4, liste.size());
        for (int i = 0; i < liste.size(); i++) {
            ProfilGrenzlastEingaben.Eingabe e = liste.get(i);
            String id = "Gegner " + i + " (" + e.name() + ")";
            assertEquals(ProfilGrenzlastEingaben.LAENGE, e.text().length(), id + ": Laenge");
            assertEquals(0, e.funde(), id + ": erwartet 0 Funde");
            assertTrue(e.stichprobe() != null, id + ": Stichprobe fehlt");
            ProfilScanner scanner = new ProfilScanner(TextScanner.standard(), erkenner(e.profil()));
            List<Finding> funde = scanner.scan(e.stichprobe());
            assertEquals(e.stichprobeFunde(), funde.size(), id + ": Fundzahl der Stichprobe");
            PseudonymizationResult p = PSEUDONYMIZER.pseudonymize(e.stichprobe(), funde);
            assertTrue(e.stichprobe().equals(REIDENTIFIER.restore(p.text(), p.mapping()).text()),
                    id + ": Roundtrip");
        }
    }

    /**
     * G-16: Die Laufzeit mit einem absichtlich boesartig gebauten Profil ist nur durch eine grosse Konstante begrenzt.
     * Belegt wird hier die Voraussetzung: Die vier Gegnerprofile sind gueltige Dateien mit 2 000 Eintraegen (die
     * Grenzen der Datei D-8 gelten, mehr kann das Profil nicht), und ihr Ergebnis bleibt exakt (keine falschen
     * Funde). Die Zeiten der Gegner-Faelle stehen im Abnahmebericht.
     */
    @Test
    void bekannteGrenze_G16_gegnerprofileSindGueltigeDateienMitDerHoechstzahlAnEintraegen() {
        for (String profil : List.of(ProfilGrenzlastEingaben.gegnerProfil(), ProfilGrenzlastEingaben.gegnerProfil2(),
                ProfilGrenzlastEingaben.gegnerProfilFaltung(), ProfilGrenzlastEingaben.gegnerProfilSonderfach())) {
            ProfilZustand z = ProfilLeser.lesen(profil.getBytes(StandardCharsets.UTF_8), "ab".repeat(32));
            assertEquals(ProfilZustand.Art.GELADEN, z.art(), "Gegnerprofil laedt");
            assertEquals(ProfilGrenzlastEingaben.EINTRAEGE, z.eintraege(), "Zahl der Eintraege");
        }
    }
}
