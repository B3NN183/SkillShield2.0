package de.skillshield.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.vault.TresorTestdaten.SpeicherAblage;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.crypto.spec.SecretKeySpec;
import javax.security.auth.DestroyFailedException;
import org.junit.jupiter.api.Test;

/**
 * Die bekannten Grenzen, soweit sie das Verhalten des Tresors betreffen (tresor-grundlage T-4; AK-39, Plan Kap. 10):
 * G-2, G-3, G-4, G-7, G-8, G-9, G-10, G-11 und G-14. G-1 und G-5 stehen in {@code TresorFormatTest}; G-6 und G-12 folgen
 * mit der Datei (T-5). Jeder Test heisst {@code bekannteGrenze_gN_...} und haelt fest, was gilt, damit eine Aenderung
 * am Verhalten auffaellt. Meldungen nennen nur Fall-IDs.
 */
class TresorGrenzenTest {

    // G-2: Speicher, JDK-Kopien
    @Test
    void bekannteGrenze_g2_schluesselfeldWirdGenulltKopienImJdkSindNichtPruefbar_destroyWirdNichtUnterstuetzt() {
        Tresor tresor = TresorTestAufbau.eingerichtet(new SpeicherAblage());
        byte[] feld = tresor.schluesselFeldFuerTests();
        assertFalse(TresorTestAufbau.istNull(feld), "solange entsperrt, steht der Schluessel im Speicher");

        tresor.sperren();

        assertTrue(TresorTestAufbau.istNull(feld), "das eigene Feld wird ueberschrieben");
        // Ergebnis V-7 (Nachtrag zu T-1, Punkt 5): destroy() wird von den Schluesselobjekten des JDK nicht
        // unterstuetzt; die Kopien im JDK (Passwort im Schluesselobjekt, SecretKeySpec) sind nicht von aussen loeschbar
        SecretKeySpec spec = new SecretKeySpec(new byte[32], "AES");
        assertThrows(DestroyFailedException.class, spec::destroy);
        assertFalse(spec.isDestroyed(), "destroy() hat nichts bewirkt");
    }

    // G-3: schwaches langes Passwort
    @Test
    void bekannteGrenze_g3_einSchwachesAberLangesPasswortWirdAkzeptiert() {
        for (String schwach : new String[] {"aaaaaaaaaaaa", "passwortpasswort", "123456789012", "qwertzuiopasdf",
            "Passwort1234", "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"}) {
            SpeicherAblage ablage = new SpeicherAblage();
            Tresor tresor = TresorTestAufbau.offen(ablage);

            assertEquals(TresorErgebnis.OK, tresor.einrichten(schwach.toCharArray(), schwach.toCharArray()), schwach.length()
                    + " Zeichen");
            assertEquals(TresorZustand.ENTSPERRT, tresor.zustand());
        }
    }

    // G-4: vergessenes Passwort = Inhalt verloren
    @Test
    void bekannteGrenze_g4_vergessenesPasswort_zuruecksetzenLegtEinenLeerenTresorAn_derAlteInhaltBleibtUnlesbar() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = TresorTestAufbau.eingerichtet(ablage);
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("geheim", TresorTestdaten.formatDaten()));
        tresor.sperren();
        byte[] alteDatei = TresorTestAufbau.datei(ablage);

        Tresor vergessen = TresorTestAufbau.offen(ablage);
        assertEquals(TresorErgebnis.PASSWORT_FALSCH_ODER_VERAENDERT, vergessen.entsperren(
                TresorTestdaten.passwortB()));
        assertEquals(TresorErgebnis.OK, vergessen.zuruecksetzen(TresorTestdaten.passwortB(),
                TresorTestdaten.passwortB()));

        assertEquals(List.of(), vergessen.namen().namen(), "leer");
        assertFalse(Arrays.equals(alteDatei, TresorTestAufbau.datei(ablage)), "Datei ersetzt");
        Tresor spaeter = TresorTestAufbau.offen(ablage);
        assertEquals(TresorErgebnis.PASSWORT_FALSCH_ODER_VERAENDERT, spaeter.entsperren(TresorTestdaten.passwortA()));
        assertEquals(TresorErgebnis.OK, spaeter.entsperren(TresorTestdaten.passwortB()));
        assertTrue(spaeter.eintragLesen("geheim").inhalt().isEmpty(), "der alte Inhalt ist nirgends mehr lesbar");
        // die alte Datei laesst sich nur mit dem alten Passwort lesen; ohne es gibt es keinen Weg zum Inhalt
        assertEquals(ReferenzTresor.Ausgang.PASSWORT_FALSCH_ODER_VERAENDERT, new ReferenzTresor().entschluesseln(
                alteDatei, TresorTestdaten.passwortB()).ausgang());
    }

    // G-7: keine Begrenzung der Fehlversuche
    @Test
    void bekannteGrenze_g7_keineBegrenzungDerFehlversuche_keineSperre() {
        SpeicherAblage ablage = TresorTestAufbau.ablageMitTresor();
        Tresor tresor = TresorTestAufbau.offen(ablage);
        int ableitungen = Schluesselableitung.ableitungen();

        for (int i = 0; i < 40; i++) {
            assertEquals(TresorErgebnis.PASSWORT_FALSCH_ODER_VERAENDERT, tresor.entsperren(
                    TresorTestdaten.passwortB()), "versuch-" + i);
            assertEquals(TresorZustand.GESPERRT, tresor.zustand(), "versuch-" + i);
            assertEquals(EnumSet.of(TresorHandlung.ENTSPERREN, TresorHandlung.ZURUECKSETZEN), tresor.handlungen(),
                    "versuch-" + i);
        }

        assertEquals(ableitungen + 40, Schluesselableitung.ableitungen(), "jeder Fehlversuch rechnet voll");
        assertEquals(TresorErgebnis.OK, tresor.entsperren(TresorTestdaten.passwortA()));
    }

    // G-8: Zurueckspielen eines aelteren Stands
    @Test
    void bekannteGrenze_g8_eineAeltereGueltigeKopieWirdNichtErkannt() throws IOException {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = TresorTestAufbau.eingerichtet(ablage);
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("probe", new byte[] {1}));
        byte[] aelterer = TresorTestAufbau.datei(ablage);
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("probe", new byte[] {2}));
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("neu", new byte[] {3}));

        ablage.ersetzen(aelterer);

        // dieselbe Sitzung (gleicher Schluessel und Salt) liest den aelteren Stand ohne Meldung
        assertEquals(1, tresor.eintragLesen("probe").inhalt().orElseThrow()[0], "aelterer Stand");
        assertEquals(List.of("probe"), tresor.namen().namen());
        assertEquals(TresorZustand.ENTSPERRT, tresor.zustand());
        // und auch ein neuer Start
        Tresor neu = TresorTestAufbau.offen(ablage);
        assertEquals(TresorErgebnis.OK, neu.entsperren(TresorTestdaten.passwortA()));
        assertEquals(List.of("probe"), neu.namen().namen());
    }

    // G-9: gleichzeitige Programme
    @Test
    void bekannteGrenze_g9_verschraenkteAbfolge_dieAenderungDesEinenGehtVerloren_dieDateiBleibtGueltig() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor b = TresorTestAufbau.eingerichtet(ablage);
        AtomicBoolean zwischen = new AtomicBoolean(false);
        Tresor a = Tresor.oeffnenMitIterationen(() -> {
            Optional<byte[]> gelesen = ablage.lesen();
            if (zwischen.compareAndSet(true, false)) {
                // genau zwischen dem Lesen und dem Ersetzen von A schreibt B seinen Eintrag
                assertEquals(TresorErgebnis.OK, b.eintragSchreiben("von-b", new byte[] {2}));
            }
            return gelesen;
        }, ablage::ersetzen, 100_000);
        assertEquals(TresorErgebnis.OK, a.entsperren(TresorTestdaten.passwortA()));
        zwischen.set(true);

        assertEquals(TresorErgebnis.OK, a.eintragSchreiben("von-a", new byte[] {1}));

        Tresor pruefer = TresorTestAufbau.offen(ablage);
        assertEquals(TresorErgebnis.OK, pruefer.entsperren(TresorTestdaten.passwortA()));
        assertEquals(List.of("von-a"), pruefer.namen().namen(), "die Aenderung von B ging verloren (G-9)");
        ReferenzTresor.Ergebnis referenz = new ReferenzTresor().entschluesseln(TresorTestAufbau.datei(ablage),
                TresorTestdaten.passwortA());
        assertEquals(ReferenzTresor.Ausgang.OK, referenz.ausgang(), "die Datei ist ein vollstaendiger, gueltiger Stand");
    }

    // G-10: kein Sperren in der Sitzung
    @Test
    void bekannteGrenze_g10_derTresorBleibtBisZumBeendenEntsperrt_keineHandlungSperrtAusserSperren() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = TresorTestAufbau.eingerichtet(ablage);

        tresor.aktualisieren();
        tresor.ohneTresorFortfahren();
        tresor.namen();
        tresor.eintragSchreiben("probe", new byte[1]);
        tresor.eintragEntfernen("fehlt");
        tresor.entsperren(TresorTestdaten.passwortB());
        tresor.einrichten(TresorTestdaten.passwortB(), TresorTestdaten.passwortB());
        tresor.passwortAendern(TresorTestdaten.passwortC(), TresorTestdaten.passwortB(), TresorTestdaten.passwortB());
        tresor.passwortAendern(TresorTestdaten.passwortA(), TresorTestdaten.passwortZuKurz(),
                TresorTestdaten.passwortZuKurz());
        tresor.zuruecksetzen(TresorTestdaten.passwortZuKurz(), TresorTestdaten.passwortZuKurz());

        assertEquals(TresorZustand.ENTSPERRT, tresor.zustand(), "nichts davon sperrt");
        tresor.sperren();
        assertEquals(TresorZustand.GESPERRT, tresor.zustand(), "nur sperren() sperrt (beim Beenden)");
    }

    // G-11: Iterationszahl bleibt
    @Test
    void bekannteGrenze_g11_dieIterationszahlEinerBestehendenDateiBleibt_auchBeiHoehererEinstellung() {
        SpeicherAblage ablage = TresorTestAufbau.ablageMitTresor();
        assertEquals(100_000, TresorTestAufbau.kopf(ablage).iterationen());
        Tresor tresor = TresorTestAufbau.offen(ablage, 150_000);
        assertEquals(TresorErgebnis.OK, tresor.entsperren(TresorTestdaten.passwortA()));

        for (int i = 0; i < 3; i++) {
            assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("probe", new byte[] {(byte) i}));
            assertEquals(100_000, TresorTestAufbau.kopf(ablage).iterationen(), "keine automatische Erhoehung");
        }
        assertEquals(TresorErgebnis.OK, tresor.passwortAendern(TresorTestdaten.passwortA(),
                TresorTestdaten.passwortA(), TresorTestdaten.passwortA()));
        assertEquals(150_000, TresorTestAufbau.kopf(ablage).iterationen(), "erst der Passwortwechsel nimmt den neuen Wert");
    }

    // G-14: NFC erzeugt bei Zeichen ab U+0300 nicht loeschbare Strings (nicht beobachtbar) - beobachtbar ist die Gleichheit
    @Test
    void bekannteGrenze_g14_nfcUndNfdErgebenDenselbenSchluessel_dieStringKopienImNormalizerSindNichtPruefbar() {
        SpeicherAblage nfc = new SpeicherAblage();
        SpeicherAblage nfd = new SpeicherAblage();
        Tresor eins = TresorTestAufbau.offen(nfc);
        Tresor zwei = TresorTestAufbau.offen(nfd);
        assertEquals(TresorErgebnis.OK, eins.einrichten(TresorTestdaten.passwortUmlaute(),
                TresorTestdaten.passwortUmlaute()));
        assertEquals(TresorErgebnis.OK, zwei.einrichten(TresorTestdaten.passwortUmlauteZerlegt(),
                TresorTestdaten.passwortUmlauteZerlegt()));

        // gleiche Eingabe in zwei Formen: mit demselben Salt ergaebe sich derselbe Schluessel
        byte[] salt = TresorTestAufbau.kopf(nfc).salt();
        byte[] ausNfc = Schluesselableitung.ableiten(TresorTestdaten.passwortUmlaute(), salt, 100_000);
        byte[] ausNfd = Schluesselableitung.ableiten(TresorTestdaten.passwortUmlauteZerlegt(), salt, 100_000);
        assertTrue(MessageDigest.isEqual(ausNfc, ausNfd), "NFC und NFD ergeben denselben Schluessel");
        assertTrue(MessageDigest.isEqual(ausNfc, eins.schluesselFeldFuerTests()), "und der Tresor merkt genau ihn");
        // jede Form entsperrt jede Datei
        assertEquals(TresorErgebnis.OK, TresorTestAufbau.offen(nfc).entsperren(
                TresorTestdaten.passwortUmlauteZerlegt()));
        assertEquals(TresorErgebnis.OK, TresorTestAufbau.offen(nfd).entsperren(TresorTestdaten.passwortUmlaute()));
        // ein Passwort nur aus Zeichen unter U+0300 braucht keinen Normalizer und ergibt denselben Schluessel
        char[] ascii = TresorTestdaten.passwortA();
        byte[] k1 = Schluesselableitung.ableiten(ascii, salt, 100_000);
        byte[] k2 = Schluesselableitung.ableitenAusNfc(Schluesselableitung.nfc(ascii), salt, 100_000);
        assertTrue(MessageDigest.isEqual(k1, k2), "ableiten und ableitenAusNfc stimmen ueberein");
    }
}
