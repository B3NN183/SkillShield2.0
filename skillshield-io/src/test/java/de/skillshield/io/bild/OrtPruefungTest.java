package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.UserPrincipal;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * [L] Pruefung des festen Ortes (datei-import-screenshots T-8; N-40, A-T8-1; AK-30, AK-32, AK-34, AK-59):
 * Vorhandensein, Rechte und Besitzer in einem nachgestellten Ort unter {@code @TempDir}, mit einer Abfrage, die
 * Rechte und Besitzer einstellbar macht. Dazu die Regeln fuer Systemkonten und ein Stolperdraht-Test gegen das echte
 * JDK, nur lesend. Keine Dateirechte werden geaendert, nichts wird nach {@code C:\Program Files} geschrieben.
 */
class OrtPruefungTest {

    private static final int ADMIN_HASH = OrtTestHilfe.ADMIN_SID.hashCode();
    private static final int ANDERER_HASH = ADMIN_HASH + 1;
    private static final String ECHTER_ORT = "C:\\Program Files\\Tesseract-OCR";
    private static final String WINDOWS_ORDNER = "C:\\Windows";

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
    void einGeschuetzterVollstaendigerOrt_wirdAngenommen() throws IOException {
        vorbereiten();
        assertDoesNotThrow(pruefung::pruefen);
    }

    @Test
    void diePfadeSindAbsolutUndEndenAufDieFestenNamen() throws IOException {
        vorbereiten();
        assertEquals(ort.resolve("libtesseract-5.dll").toAbsolutePath().toString(), pruefung.bibliothek());
        assertEquals(ort.resolve("tessdata").toAbsolutePath().toString(), pruefung.modellOrdner());
        assertEquals(jnaOrdner.toAbsolutePath().toString(), pruefung.jnaOrdner());
    }

    @Test
    void derFesteOrtHatDieVereinbartenNamen() {
        OrtPruefung fest = OrtPruefung.festerOrt();
        assertEquals(ECHTER_ORT + "\\libtesseract-5.dll", fest.bibliothek());
        assertEquals(ECHTER_ORT + "\\tessdata", fest.modellOrdner());
        assertEquals(ECHTER_ORT, fest.jnaOrdner());
    }

    // ------------------------------------------------------------------------------------ M-24: Programm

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
    void fehlenderJnaOrdner_istM24() throws IOException {
        vorbereiten();
        pruefung = new OrtPruefung(ort, jnaOrdner.resolve("gibt-es-nicht"), abfrage);
        assertM24();
    }

    @Test
    void schreibbareProgrammteile_sindM24() throws IOException {
        vorbereiten();
        for (Path p : new Path[] {ort, ort.resolve("libtesseract-5.dll"), jnaOrdner,
            jnaOrdner.resolve("jnidispatch.dll")}) {
            abfrage.schreibbar.clear();
            abfrage.schreibbar.add(p);
            assertM24();
        }
    }

    @Test
    void einBenutzerAlsBesitzerDerProgrammteile_istM24() throws IOException {
        vorbereiten();
        for (Path p : new Path[] {ort, ort.resolve("libtesseract-5.dll"), jnaOrdner,
            jnaOrdner.resolve("jnidispatch.dll")}) {
            abfrage.besitzer.clear();
            abfrage.besitzer.put(p, new OrtTestHilfe.Benutzer(ADMIN_HASH));
            assertM24();
        }
    }

    @Test
    void fehlschlagenDerAbfrageBeiDenProgrammteilen_istM24() throws IOException {
        vorbereiten();
        abfrage.besitzerWirftIo.add(ort.resolve("libtesseract-5.dll"));
        assertM24();
        abfrage.besitzerWirftIo.clear();
        abfrage.schreibbarWirft.add(jnaOrdner.resolve("jnidispatch.dll"));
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
    void schreibbareModelle_nennenDieSprache() throws IOException {
        vorbereiten();
        abfrage.schreibbar.add(ort.resolve("tessdata").resolve("deu.traineddata"));
        assertM25(SprachPruefung.DEU);
        abfrage.schreibbar.clear();
        abfrage.schreibbar.add(ort.resolve("tessdata").resolve("eng.traineddata"));
        assertM25(SprachPruefung.ENG);
        abfrage.schreibbar.add(ort.resolve("tessdata").resolve("deu.traineddata"));
        assertM25(SprachPruefung.BEIDE);
    }

    @Test
    void einSchreibbarerModellordner_nenntBeide() throws IOException {
        vorbereiten();
        abfrage.schreibbar.add(ort.resolve("tessdata"));
        assertM25(SprachPruefung.BEIDE);
    }

    @Test
    void einBenutzerAlsBesitzerEinesModells_nenntDieSprache() throws IOException {
        vorbereiten();
        UserPrincipal benutzer = new OrtTestHilfe.Benutzer(ADMIN_HASH);
        abfrage.besitzer.put(ort.resolve("tessdata").resolve("eng.traineddata"), benutzer);
        assertM25(SprachPruefung.ENG);
        abfrage.besitzer.put(ort.resolve("tessdata"), benutzer);
        assertM25(SprachPruefung.BEIDE);
    }

    @Test
    void fehlschlagenDerAbfrageBeiDenModellen_nenntDieSprache() throws IOException {
        vorbereiten();
        abfrage.besitzerWirftIo.add(ort.resolve("tessdata").resolve("deu.traineddata"));
        assertM25(SprachPruefung.DEU);
        abfrage.besitzerWirftIo.clear();
        abfrage.groesseWirft.add(ort.resolve("tessdata").resolve("eng.traineddata"));
        assertM25(SprachPruefung.ENG);
        abfrage.groesseWirft.clear();
        abfrage.schreibbarWirft.add(ort.resolve("tessdata").resolve("deu.traineddata"));
        assertM25(SprachPruefung.DEU);
        abfrage.schreibbarWirft.clear();
        abfrage.schreibbarWirft.add(ort.resolve("tessdata"));
        assertM25(SprachPruefung.BEIDE);
    }

    @Test
    void nachBehebungDesFehlersWirdBeimNaechstenMalAngenommen() throws IOException {
        vorbereiten();
        Files.delete(ort.resolve("tessdata").resolve("deu.traineddata"));
        assertM25(SprachPruefung.DEU);
        Files.write(ort.resolve("tessdata").resolve("deu.traineddata"), new byte[] {1});
        assertDoesNotThrow(pruefung::pruefen);
    }

    // ------------------------------------------------------------------------------------ Systemkonten (A-T8-1)

    @Test
    void dasAufgeloesteSystemkontoUndDasInstallationskontoSindSystemkonten() throws IOException {
        vorbereiten();
        assertTrue(pruefung.istSystemkonto(abfrage.system, ort));
        assertTrue(pruefung.istSystemkonto(abfrage.installer, ort));
    }

    @Test
    void einBenutzerkontoIstKeinSystemkonto_auchMitDemHashDerAdministratoren() throws IOException {
        vorbereiten();
        assertFalse(pruefung.istSystemkonto(new OrtTestHilfe.Benutzer(ANDERER_HASH), ort));
        assertFalse(pruefung.istSystemkonto(new OrtTestHilfe.Benutzer(ADMIN_HASH), ort),
                "ein Benutzerkonto ist keine Gruppe; der Hash allein reicht nicht");
    }

    @Test
    void eineGruppeMitDemHashDerAdministratorenIstEinSystemkonto() throws IOException {
        vorbereiten();
        assertTrue(pruefung.istSystemkonto(new OrtTestHilfe.Gruppe(ADMIN_HASH), ort));
    }

    @Test
    void eineGruppeMitAnderemHashIstKeinSystemkonto() throws IOException {
        vorbereiten();
        assertFalse(pruefung.istSystemkonto(new OrtTestHilfe.Gruppe(ANDERER_HASH), ort));
    }

    @Test
    void keinBesitzerIstKeinSystemkonto() throws IOException {
        vorbereiten();
        assertFalse(pruefung.istSystemkonto(null, ort));
    }

    @Test
    void scheitertDieAufloesungDerSystemkonten_gibtEsKeinenDurchlass() throws IOException {
        vorbereiten();
        abfrage.kontoWirftIo = true;
        assertFalse(pruefung.istSystemkonto(abfrage.system, ort));
        assertFalse(pruefung.istSystemkonto(abfrage.installer, ort));
        assertTrue(abfrage.kontoAnfragen >= 2, "beide Konten wurden aufzuloesen versucht");
        abfrage.kontoWirftIo = false;
        abfrage.kontoWirftLaufzeit = new SecurityException("Attrappe");
        assertFalse(pruefung.istSystemkonto(abfrage.system, ort));
        abfrage.kontoWirftLaufzeit = null;
        abfrage.konten.clear();
        assertFalse(pruefung.istSystemkonto(abfrage.system, ort), "kein Konto gefunden");
    }

    @Test
    void scheitertDieAufloesung_lehntDieOrtspruefungAb() throws IOException {
        vorbereiten();
        abfrage.kontoWirftIo = true;
        assertM24();
    }

    @Test
    void eineGruppeMitDemHashDerAdministratorenGenuegtAuchWennDieAufloesungScheitert() throws IOException {
        vorbereiten();
        abfrage.kontoWirftIo = true;
        abfrage.besitzer.put(ort, new OrtTestHilfe.Gruppe(ADMIN_HASH));
        abfrage.besitzer.put(ort.resolve("libtesseract-5.dll"), new OrtTestHilfe.Gruppe(ADMIN_HASH));
        abfrage.besitzer.put(jnaOrdner, new OrtTestHilfe.Gruppe(ADMIN_HASH));
        abfrage.besitzer.put(jnaOrdner.resolve("jnidispatch.dll"), new OrtTestHilfe.Gruppe(ADMIN_HASH));
        for (String name : new String[] {"tessdata", "tessdata/deu.traineddata", "tessdata/eng.traineddata"}) {
            abfrage.besitzer.put(ort.resolve(name), new OrtTestHilfe.Gruppe(ADMIN_HASH));
        }
        assertDoesNotThrow(pruefung::pruefen);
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
        assertTrue(echt.schreibbar(datei), "das eigene Testverzeichnis ist fuer den Benutzer schreibbar");
        assertNotNull(echt.besitzer(datei));
    }

    @Test
    void dieEchteAbfrage_findetKeinKontoMitUnsinnsnamen() {
        assertThrows(IOException.class, () -> OrtPruefung.echteAbfrage().konto(ort, "\\\\kein//Konto"));
    }

    // ------------------------------------------------------------------------------------ Stolperdraht (JDK)

    /** Der Besitzer des eigenen Testordners ist ein Benutzerkonto und wird nicht als Systemkonto erkannt. */
    @Test
    void stolperdraht_derBesitzerEinesTestordnersIstKeinSystemkonto() throws IOException {
        OrtPruefung echt = new OrtPruefung(ort, ort, OrtPruefung.echteAbfrage());
        UserPrincipal besitzer = Files.getOwner(ort);
        assertFalse(echt.istSystemkonto(besitzer, ort));
    }

    /** Der Besitzer des echten Ortes wird mit den Mitteln des JDK als Systemkonto erkannt (nur lesend). */
    @Test
    void stolperdraht_derBesitzerDesFestenOrtesIstEinSystemkonto() throws IOException {
        Path fest = Path.of(ECHTER_ORT);
        Assumptions.assumeTrue(Files.isDirectory(fest), "uebersprungen, nicht geprueft: fester Ort nicht vorhanden");
        OrtPruefung echt = OrtPruefung.festerOrt();
        assertTrue(echt.istSystemkonto(Files.getOwner(fest), fest));
        assertTrue(echt.istSystemkonto(Files.getOwner(fest.resolve("tessdata")), fest));
    }

    /** Der Besitzer eines Ordners des Betriebssystems ist das Installationskonto (nur lesend). */
    @Test
    void stolperdraht_derBesitzerDesWindowsOrdnersIstEinSystemkonto() throws IOException {
        Path windows = Path.of(WINDOWS_ORDNER);
        Assumptions.assumeTrue(Files.isDirectory(windows), "uebersprungen, nicht geprueft: kein Windows-Ordner");
        assertTrue(OrtPruefung.festerOrt().istSystemkonto(Files.getOwner(windows), windows));
    }
}
