package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.ProfilDatei;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * [L] Pruefung des festen Ortes (datei-import-screenshots T-8; N-40; installationspaket T-3, AK-19, AK-21, AK-22):
 * Vorhandensein, normale Datei und Groesse in einem nachgestellten Ort unter {@code @TempDir}. Rechte und Besitzer
 * gehoeren nicht mehr zur Pruefung (OF-4). Keine Dateirechte werden geaendert, nichts wird ausserhalb von
 * {@code @TempDir} geschrieben.
 */
class OrtPruefungTest {

    @TempDir
    Path ort;

    @TempDir
    Path jnaOrdner;

    private OrtTestHilfe.Abfrage abfrage;
    private OrtPruefung pruefung;

    private void vorbereiten() throws IOException {
        OrtTestHilfe.ortAnlegen(ort);
        Files.write(jnaOrdner.resolve("jnidispatch.dll"), new byte[] {1});
        abfrage = new OrtTestHilfe.Abfrage();
        pruefung = new OrtPruefung(ort, jnaOrdner, abfrage);
    }

    private DateiAbgelehnt ablehnung() {
        return assertThrows(DateiAbgelehnt.class, pruefung::pruefen);
    }

    private void assertM24() {
        DateiAbgelehnt e = ablehnung();
        assertEquals(Ablehnung.TEXTERKENNUNG_FEHLT, e.grund());
    }

    private void assertM25(int zahl) {
        DateiAbgelehnt e = ablehnung();
        assertEquals(Ablehnung.SPRACHMODELL_FEHLT, e.grund());
        assertEquals(zahl, e.zahl());
    }

    // ------------------------------------------------------------------------------------ vollstaendiger Ort

    @Test
    void einVollstaendigerOrt_wirdAngenommen() throws IOException {
        vorbereiten();
        assertDoesNotThrow(pruefung::pruefen);
    }

    @Test
    void einSchreibbarerOrtDesBenutzers_wirdAngenommen_keineRechtepruefung() throws IOException {
        vorbereiten();
        assertTrue(Files.isWritable(ort.resolve("libtesseract-5.dll")), "der Testordner gehoert dem Benutzer");
        assertDoesNotThrow(pruefung::pruefen);
        assertDoesNotThrow(new OrtPruefung(ort, ort, OrtPruefung.echteAbfrage())::pruefen,
                "auch mit der echten Abfrage, wenn die Dateien da sind");
    }

    @Test
    void diePfadeSindAbsolutUndEndenAufDieFestenNamen() throws IOException {
        vorbereiten();
        assertEquals(ort.resolve("libtesseract-5.dll").toAbsolutePath().toString(), pruefung.bibliothek());
        assertEquals(ort.resolve("tessdata").toAbsolutePath().toString(), pruefung.modellOrdner());
        assertEquals(jnaOrdner.toAbsolutePath().toString(), pruefung.jnaOrdner());
    }

    @Test
    void derFesteOrtIstDerOrdnerTexterkennungImAnwendungsordner() throws IOException {
        Path anwendung = ProfilDatei.anwendungsordner(OrtPruefung.class).orElseThrow();
        OrtPruefung fest = OrtPruefung.festerOrt();
        Path soll = anwendung.resolve("texterkennung");
        assertEquals(soll.resolve("libtesseract-5.dll").toAbsolutePath().toString(), fest.bibliothek());
        assertEquals(soll.resolve("tessdata").toAbsolutePath().toString(), fest.modellOrdner());
        assertEquals(soll.toAbsolutePath().toString(), fest.jnaOrdner());
        assertFalse(fest.bibliothek().contains("Program Files"), "kein fester Ort unter C:\\Program Files mehr");
    }

    @Test
    void imTestlaufLiegtKeineTexterkennungNebenDenKlassen_dasErgebnisIstM24() {
        // Die Klassen liegen unter target/classes oder in einer JAR im Maven-Speicher, nie neben einem Ordner
        // texterkennung: Der feste Ort ist dort leer, und das Produkt lehnt ab (sichere Seite).
        Path ordner = ProfilDatei.anwendungsordner(OrtPruefung.class).orElseThrow().resolve("texterkennung");
        org.junit.jupiter.api.Assumptions.assumeFalse(Files.exists(ordner), "Ordner ist zufaellig vorhanden");
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> OrtPruefung.festerOrt().pruefen());
        assertEquals(Ablehnung.TEXTERKENNUNG_FEHLT, e.grund());
    }

    // ------------------------------------------------------------------------------------ M-24: Programm

    @Test
    void nichtBestimmbarerOrt_istM24_ohneFrageAnDasDateisystem() {
        abfrage = new OrtTestHilfe.Abfrage();
        pruefung = new OrtPruefung(null, null, abfrage);
        assertM24();
        assertEquals(0, abfrage.anfragen);
    }

    @Test
    void fehlenderOrdner_istM24() throws IOException {
        vorbereiten();
        pruefung = new OrtPruefung(ort.resolve("gibt-es-nicht"), jnaOrdner, abfrage);
        assertM24();
    }

    @Test
    void fehlendeProgrammbibliothek_istM24() throws IOException {
        vorbereiten();
        Files.delete(ort.resolve("libtesseract-5.dll"));
        assertM24();
    }

    @Test
    void eineLeereProgrammbibliothek_istM24() throws IOException {
        vorbereiten();
        Files.write(ort.resolve("libtesseract-5.dll"), new byte[0]);
        assertM24();
    }

    @Test
    void eineProgrammbibliothekDieEinOrdnerIst_istM24() throws IOException {
        vorbereiten();
        Files.delete(ort.resolve("libtesseract-5.dll"));
        Files.createDirectory(ort.resolve("libtesseract-5.dll"));
        assertM24();
    }

    @Test
    void fehlendeJnidispatch_istM24() throws IOException {
        vorbereiten();
        Files.delete(jnaOrdner.resolve("jnidispatch.dll"));
        assertM24();
    }

    @Test
    void eineLeereJnidispatch_istM24() throws IOException {
        vorbereiten();
        Files.write(jnaOrdner.resolve("jnidispatch.dll"), new byte[0]);
        assertM24();
    }

    @Test
    void fehlenderJnaOrdner_istM24() throws IOException {
        vorbereiten();
        pruefung = new OrtPruefung(ort, jnaOrdner.resolve("gibt-es-nicht"), abfrage);
        assertM24();
    }

    @Test
    void fehlschlagenDerGroessenabfrageBeiDenProgrammteilen_istM24() throws IOException {
        vorbereiten();
        abfrage.groesseWirft.add(ort.resolve("libtesseract-5.dll"));
        assertM24();
        abfrage.groesseWirft.clear();
        abfrage.groesseWirft.add(jnaOrdner.resolve("jnidispatch.dll"));
        assertM24();
    }

    @Test
    void m24GehtVorM25_wennBeidesZutrifft() throws IOException {
        vorbereiten();
        Files.delete(ort.resolve("libtesseract-5.dll"));
        Files.delete(ort.resolve("tessdata").resolve("deu.traineddata"));
        assertM24();
    }

    // ------------------------------------------------------------------------------------ M-25: Modelle

    @Test
    void fehlendeModelle_nennenDasBetroffene() throws IOException {
        vorbereiten();
        Files.delete(ort.resolve("tessdata").resolve("deu.traineddata"));
        assertM25(SprachPruefung.DEU);
        Files.write(ort.resolve("tessdata").resolve("deu.traineddata"), new byte[] {1});
        Files.delete(ort.resolve("tessdata").resolve("eng.traineddata"));
        assertM25(SprachPruefung.ENG);
        Files.delete(ort.resolve("tessdata").resolve("deu.traineddata"));
        assertM25(SprachPruefung.BEIDE);
    }

    @Test
    void fehlenderModellordner_nenntBeide() throws IOException {
        vorbereiten();
        Files.delete(ort.resolve("tessdata").resolve("deu.traineddata"));
        Files.delete(ort.resolve("tessdata").resolve("eng.traineddata"));
        Files.delete(ort.resolve("tessdata"));
        assertM25(SprachPruefung.BEIDE);
    }

    @Test
    void leereModelle_sindM25() throws IOException {
        vorbereiten();
        Files.write(ort.resolve("tessdata").resolve("deu.traineddata"), new byte[0]);
        assertM25(SprachPruefung.DEU);
        Files.write(ort.resolve("tessdata").resolve("eng.traineddata"), new byte[0]);
        assertM25(SprachPruefung.BEIDE);
    }

    @Test
    void einModellDasEinOrdnerIst_istM25() throws IOException {
        vorbereiten();
        Files.delete(ort.resolve("tessdata").resolve("eng.traineddata"));
        Files.createDirectory(ort.resolve("tessdata").resolve("eng.traineddata"));
        assertM25(SprachPruefung.ENG);
    }

    @Test
    void fehlschlagenDerGroessenabfrageBeiDenModellen_nenntDieSprache() throws IOException {
        vorbereiten();
        abfrage.groesseWirft.add(ort.resolve("tessdata").resolve("deu.traineddata"));
        assertM25(SprachPruefung.DEU);
        abfrage.groesseWirft.clear();
        abfrage.groesseWirft.add(ort.resolve("tessdata").resolve("eng.traineddata"));
        assertM25(SprachPruefung.ENG);
    }

    @Test
    void nachBehebungDesFehlersWirdBeimNaechstenMalAngenommen() throws IOException {
        vorbereiten();
        Files.delete(ort.resolve("tessdata").resolve("deu.traineddata"));
        assertM25(SprachPruefung.DEU);
        Files.write(ort.resolve("tessdata").resolve("deu.traineddata"), new byte[] {1});
        assertDoesNotThrow(pruefung::pruefen);
    }

    // ------------------------------------------------------------------------------------ nur Vorhandensein, Groesse

    @Test
    void gefragtWirdNurNachDenBenanntenDateien_nichtNachDenWeiterenDlls() throws IOException {
        vorbereiten();
        Path leptonica = Files.write(ort.resolve("libleptonica-6.dll"), new byte[] {1});
        assertDoesNotThrow(pruefung::pruefen);
        assertFalse(abfrage.gefragt.contains(leptonica), "G-120: die weiteren DLLs werden nicht gefragt");
    }

    // ------------------------------------------------------------------------------------ echte Abfrage

    @Test
    void dieEchteAbfrage_liefertAttributeVonDateiUndOrdner() throws IOException {
        Path datei = Files.write(ort.resolve("a.bin"), new byte[] {1, 2});
        OrtPruefung.Abfrage echt = OrtPruefung.echteAbfrage();
        assertTrue(echt.istDatei(datei));
        assertFalse(echt.istOrdner(datei));
        assertTrue(echt.istOrdner(ort));
        assertFalse(echt.istDatei(ort));
        assertEquals(2L, echt.groesse(datei));
    }
}
