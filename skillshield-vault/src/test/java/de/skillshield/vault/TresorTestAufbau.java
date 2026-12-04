package de.skillshield.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;

import de.skillshield.vault.TresorTestdaten.SpeicherAblage;
import java.util.Arrays;

/**
 * Gemeinsame Hilfen der Tresor-Tests (tresor-grundlage T-4): Tresor auf der In-Speicher-Ablage aus
 * {@code TresorTestdaten} oeffnen und einrichten, Dateikopf lesen, Felder auf Nullen pruefen. Alle Passwoerter und
 * Inhalte kommen aus {@code TresorTestdaten}; es wird nie in den echten Benutzerbereich geschrieben.
 */
final class TresorTestAufbau {

    private TresorTestAufbau() {
    }

    /** Oeffnet einen Tresor auf der Ablage mit der Test-Iterationszahl (100 000). */
    static Tresor offen(SpeicherAblage ablage) {
        return offen(ablage, TresorTestdaten.TEST_ITERATIONEN);
    }

    static Tresor offen(SpeicherAblage ablage, int iterationen) {
        return Tresor.oeffnenMitIterationen(ablage::lesen, ablage::ersetzen, iterationen);
    }

    /** Neue leere Ablage, darauf ein eingerichteter, entsperrter Tresor mit {@code passwortA}. */
    static Tresor eingerichtet(SpeicherAblage ablage) {
        Tresor tresor = offen(ablage);
        assertEquals(TresorErgebnis.OK, tresor.einrichten(TresorTestdaten.passwortA(), TresorTestdaten.passwortA()));
        return tresor;
    }

    /** Eine Ablage mit einem eingerichteten Tresor (passwortA); der Tresor selbst wird gesperrt. */
    static SpeicherAblage ablageMitTresor() {
        SpeicherAblage ablage = new SpeicherAblage();
        eingerichtet(ablage).sperren();
        return ablage;
    }

    /** Der Dateikopf der Ablage; die Datei muss strukturell gueltig sein. */
    static Kopf kopf(SpeicherAblage ablage) {
        return TresorFormat.pruefeStruktur(ablage.inhaltKopie().orElseThrow()).orElseThrow();
    }

    /** Die Datei der Ablage (Kopie); die Ablage muss eine Datei haben. */
    static byte[] datei(SpeicherAblage ablage) {
        return ablage.inhaltKopie().orElseThrow();
    }

    static boolean istNull(char[] feld) {
        for (char c : feld) {
            if (c != '\0') {
                return false;
            }
        }
        return true;
    }

    static boolean istNull(byte[] feld) {
        for (byte b : feld) {
            if (b != 0) {
                return false;
            }
        }
        return true;
    }

    /** Wahr, wenn beide Ablagen denselben Inhalt (oder beide keine Datei) haben. */
    static boolean gleich(SpeicherAblage a, SpeicherAblage b) {
        return a.inhaltKopie().isPresent() == b.inhaltKopie().isPresent()
                && (a.inhaltKopie().isEmpty() || Arrays.equals(datei(a), datei(b)));
    }

    /** Das abgeleitete Schluesselbytefeld fuer Passwort, Salt und Iterationszahl der Datei der Ablage. */
    static byte[] schluesselAusDatei(SpeicherAblage ablage, char[] passwort) {
        Kopf kopf = kopf(ablage);
        return Schluesselableitung.ableiten(passwort, kopf.salt(), kopf.iterationen());
    }
}
