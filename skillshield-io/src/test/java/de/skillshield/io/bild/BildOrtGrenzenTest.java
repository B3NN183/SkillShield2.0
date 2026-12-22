package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Die bekannte Grenze G-120 zum Ort der Texterkennung (datei-import-screenshots T-14, AK-83, D-23, N-39, N-40;
 * neu gefasst in installationspaket T-3, OF-4) [L]: Das Programm prueft nur Vorhandensein, normale Datei und Groesse
 * der benannten Dateien des Ortes (Programmbibliothek, {@code jnidispatch.dll}, Modelle), nicht Inhalt, Rechte oder
 * Besitzer, und nicht die rund 25 weiteren DLLs. Die Grenze G-124 (Erkennen der Administratorengruppe) entfaellt mit
 * der Rechtepruefung. Der Ort ist ein nachgestellter Ordner unter {@code @TempDir}; es werden keine Dateirechte
 * geaendert und nichts ausserhalb davon geschrieben.
 */
class BildOrtGrenzenTest {

    @TempDir
    Path ort;

    @TempDir
    Path jnaOrdner;

    private OrtTestHilfe.Abfrage einrichten() throws IOException {
        OrtTestHilfe.ortAnlegen(ort);
        Files.write(jnaOrdner.resolve(OrtPruefung.JNA_DATEI), new byte[] {1});
        return new OrtTestHilfe.Abfrage();
    }

    /** Die Pfade, nach denen die Pruefung fragen darf (Ort, Programmbibliothek, JNA, Modelle). */
    private Set<Path> geprueftePfade() {
        Path modelle = ort.resolve(OrtPruefung.MODELLORDNER);
        return Set.of(ort, ort.resolve(OrtPruefung.BIBLIOTHEK), jnaOrdner, jnaOrdner.resolve(OrtPruefung.JNA_DATEI),
                modelle, modelle.resolve(OrtPruefung.MODELL_DEU), modelle.resolve(OrtPruefung.MODELL_ENG));
    }

    @Test
    void bekannteGrenzeG120_nurDieBenanntenDateienWerdenGeprueft_dieWeiterenDllsNicht() throws IOException {
        OrtTestHilfe.Abfrage abfrage = einrichten();
        // Diese Dateien sind leer oder nur ein Platzhalter: Die Pruefung sieht sie nie.
        Path leptonica = Files.write(ort.resolve("libleptonica-6.dll"), new byte[0]);
        Path fremd = Files.write(ort.resolve("libfremd-1.dll"), new byte[] {1});
        OrtPruefung pruefung = new OrtPruefung(ort, jnaOrdner, abfrage);

        assertDoesNotThrow(pruefung::pruefen);
        assertFalse(abfrage.gefragt.contains(leptonica), "G-120: die weiteren DLLs werden nicht gefragt");
        assertFalse(abfrage.gefragt.contains(fremd));
        assertEquals(geprueftePfade(), abfrage.gefragt, "gefragt wird genau nach den benannten Dateien");

        // Gegenprobe: dieselbe Lage bei einer benannten Datei lehnt ab
        Files.write(ort.resolve(OrtPruefung.BIBLIOTHEK), new byte[0]);
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, pruefung::pruefen);
        assertEquals(Ablehnung.TEXTERKENNUNG_FEHLT, e.grund());
    }

    /**
     * G-124 (Erkennen der Administratorengruppe) entfaellt mit der Rechte- und Besitzerpruefung (OF-4): Die Nummer
     * bleibt in der Reihe G-99 bis G-125 mit dem Vermerk "entfaellt". Ein fuer den Benutzer schreibbarer Ort gehoert
     * ihm; die Pruefung nimmt ihn an, und die Abfrage kennt weder Besitzer noch Rechte.
     */
    @Test
    void bekannteGrenzeG124_entfaelltMitDerRechtepruefung_einSchreibbarerOrtWirdAngenommen() throws IOException {
        einrichten();
        assertTrue(Files.isWritable(ort.resolve(OrtPruefung.BIBLIOTHEK)), "der Ort gehoert dem Benutzer");
        assertDoesNotThrow(new OrtPruefung(ort, jnaOrdner, OrtPruefung.echteAbfrage())::pruefen);
        for (java.lang.reflect.Method m : OrtPruefung.Abfrage.class.getDeclaredMethods()) {
            assertFalse(m.getName().contains("besitzer") || m.getName().contains("schreibbar")
                    || m.getName().contains("konto"), "keine Rechte- und Besitzerabfrage mehr: " + m.getName());
        }
    }

    @Test
    void g120GehoertDazu_derInhaltDerBenanntenDateienWirdNichtGeprueft() throws IOException {
        OrtTestHilfe.Abfrage abfrage = einrichten();
        // Ein Byte Unsinn statt einer Bibliothek: Die Ortspruefung nimmt es an, erst das Laden scheitert (M-24 dort).
        Files.write(ort.resolve(OrtPruefung.BIBLIOTHEK), new byte[] {42});
        assertDoesNotThrow(new OrtPruefung(ort, jnaOrdner, abfrage)::pruefen);
    }
}
