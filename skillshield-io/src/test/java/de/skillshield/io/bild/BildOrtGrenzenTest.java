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
import java.nio.file.attribute.GroupPrincipal;
import java.nio.file.attribute.UserPrincipal;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Die bekannten Grenzen G-120 und G-124 zum Schutz des festen Ortes der Texterkennung (datei-import-screenshots T-14,
 * AK-83, D-23, N-39, N-40, N-85) [L]: G-120, das Programm prueft Rechte und Besitzer nur fuer die benannten Dateien
 * des Ortes, nicht fuer die weiteren DLLs; G-124, die Gruppe der Administratoren wird ueber das Verhalten des JDK
 * erkannt, und alles andere lehnt ab (M-24 oder M-25, nie ein Durchlass). Der Ort ist ein nachgestellter Ordner unter
 * {@code @TempDir}; Rechte und Besitzer stellt eine Abfrage ein, es werden keine Dateirechte geaendert und nichts nach
 * {@code C:\Program Files} geschrieben. Nur der Stolperdraht in G-124 liest (nur lesend) den Besitzer von
 * {@code jnidispatch.dll} am festen Ort; ist die Datei nicht da oder gehoert sie keiner Gruppe, wird er mit
 * Begruendung uebersprungen (dann ist die Gruppen-Erkennung nur mit Attrappe belegt).
 */
class BildOrtGrenzenTest {

    private static final int ADMIN_HASH = OrtTestHilfe.ADMIN_SID.hashCode();
    private static final int ANDERER_HASH = ADMIN_HASH + 1;
    private static final int ANDERES_KONTO = 7;
    private static final Path FESTE_DATEI = Path.of(OrtPruefung.ORT, OrtPruefung.JNA_DATEI);

    @TempDir
    Path ort;

    @TempDir
    Path jnaOrdner;

    /** Eine Abfrage, die die Pfade merkt, nach denen das Programm Rechte oder Besitzer fragt. */
    private static final class Mitschrift implements OrtPruefung.Abfrage {
        private final OrtPruefung.Abfrage innen;
        final Set<Path> gefragt = new HashSet<>();

        Mitschrift(OrtPruefung.Abfrage innen) {
            this.innen = innen;
        }

        @Override
        public boolean istDatei(Path p) {
            return innen.istDatei(p);
        }

        @Override
        public boolean istOrdner(Path p) {
            return innen.istOrdner(p);
        }

        @Override
        public long groesse(Path p) throws IOException {
            return innen.groesse(p);
        }

        @Override
        public boolean schreibbar(Path p) {
            gefragt.add(p);
            return innen.schreibbar(p);
        }

        @Override
        public UserPrincipal besitzer(Path p) throws IOException {
            gefragt.add(p);
            return innen.besitzer(p);
        }

        @Override
        public UserPrincipal konto(Path bezug, String name) throws IOException {
            return innen.konto(bezug, name);
        }
    }

    private OrtTestHilfe.Abfrage einrichten() throws IOException {
        OrtTestHilfe.ortAnlegen(ort);
        Files.write(jnaOrdner.resolve(OrtPruefung.JNA_DATEI), new byte[] {1});
        return new OrtTestHilfe.Abfrage();
    }

    /** Die Pfade, deren Besitzer die Pruefung abfragt (Ort, Programmbibliothek, JNA, Modelle). */
    private Set<Path> geprueftePfade() {
        Path modelle = ort.resolve(OrtPruefung.MODELLORDNER);
        return Set.of(ort, ort.resolve(OrtPruefung.BIBLIOTHEK), jnaOrdner, jnaOrdner.resolve(OrtPruefung.JNA_DATEI),
                modelle, modelle.resolve(OrtPruefung.MODELL_DEU), modelle.resolve(OrtPruefung.MODELL_ENG));
    }

    // ------------------------------------------------------------------------------------------------ G-120

    @Test
    void bekannteGrenzeG120_nurDieBenanntenDateienWerdenGeprueft_dieWeiterenDllsNicht() throws IOException {
        OrtTestHilfe.Abfrage abfrage = einrichten();
        Path leptonica = Files.write(ort.resolve("libleptonica-6.dll"), new byte[] {1});
        Path fremd = Files.write(ort.resolve("libfremd-1.dll"), new byte[] {1});
        // diese Dateien waeren ungeschuetzt: fuer den Benutzer schreibbar und im Besitz eines Benutzerkontos
        for (Path p : Set.of(leptonica, fremd)) {
            abfrage.schreibbar.add(p);
            abfrage.besitzer.put(p, new OrtTestHilfe.Benutzer(ANDERES_KONTO));
        }
        Mitschrift mitschrift = new Mitschrift(abfrage);
        OrtPruefung pruefung = new OrtPruefung(ort, jnaOrdner, mitschrift);

        assertDoesNotThrow(pruefung::pruefen);
        assertFalse(mitschrift.gefragt.contains(leptonica), "G-120: die weiteren DLLs werden nicht gefragt");
        assertFalse(mitschrift.gefragt.contains(fremd));
        assertEquals(geprueftePfade(), mitschrift.gefragt, "gefragt wird genau nach den benannten Dateien");

        // Gegenprobe: dieselbe Lage bei einer benannten Datei lehnt ab
        abfrage.schreibbar.add(ort.resolve(OrtPruefung.BIBLIOTHEK));
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, pruefung::pruefen);
        assertEquals(Ablehnung.TEXTERKENNUNG_FEHLT, e.grund());
    }

    // ------------------------------------------------------------------------------------------------ G-124

    @Test
    void bekannteGrenzeG124_dieAdministratorenGruppeWirdUeberDenHashDesJdkErkannt_AllesAndereLehntAb()
            throws IOException {
        OrtTestHilfe.Abfrage abfrage = einrichten();
        OrtPruefung pruefung = new OrtPruefung(ort, jnaOrdner, abfrage);
        for (Path p : geprueftePfade()) {
            abfrage.besitzer.put(p, new OrtTestHilfe.Gruppe(ADMIN_HASH));
        }
        assertDoesNotThrow(pruefung::pruefen);

        // aendert sich das Verhalten des JDK (anderer Hash), lehnt das Programm ab: M-24, bei den Modellen M-25
        for (Path p : geprueftePfade()) {
            abfrage.besitzer.put(p, new OrtTestHilfe.Gruppe(ANDERER_HASH));
        }
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, pruefung::pruefen);
        assertEquals(Ablehnung.TEXTERKENNUNG_FEHLT, e.grund(), "kein Durchlass: M-24");
        Path modelle = ort.resolve(OrtPruefung.MODELLORDNER);
        for (Path p : geprueftePfade()) {
            abfrage.besitzer.put(p, new OrtTestHilfe.Gruppe(ADMIN_HASH));
        }
        abfrage.besitzer.put(modelle.resolve(OrtPruefung.MODELL_DEU), new OrtTestHilfe.Gruppe(ANDERER_HASH));
        DateiAbgelehnt modell = assertThrows(DateiAbgelehnt.class, pruefung::pruefen);
        assertEquals(Ablehnung.SPRACHMODELL_FEHLT, modell.grund(), "bei einem Modell: M-25");
        assertEquals(1, modell.zahl(), "mit der Sprache deu");

        // ein Benutzerkonto mit demselben Hash ist keine Gruppe und genuegt nicht
        for (Path p : geprueftePfade()) {
            abfrage.besitzer.put(p, new OrtTestHilfe.Benutzer(ADMIN_HASH));
        }
        assertEquals(Ablehnung.TEXTERKENNUNG_FEHLT,
                assertThrows(DateiAbgelehnt.class, pruefung::pruefen).grund());

    }

    /**
     * Stolperdraht gegen das echte JDK (nur lesend): Gehoert {@code jnidispatch.dll} am festen Ort der Gruppe der
     * Administratoren, muss das JDK sie als Gruppe mit dem Hash der SID liefern. Aendert eine neue Java-Fassung das,
     * schlaegt dieser Test an (G-124, IT-Anleitung). Fehlt die Datei oder gehoert sie einem anderen Besitzer, wird
     * uebersprungen: Dann ist die Gruppen-Erkennung nur mit Attrappe belegt.
     */
    @Test
    void stolperdrahtG124_einEchterGruppenBesitzerDerAdministratorenWirdAlsSystemkontoErkannt() throws IOException {
        Assumptions.assumeTrue(Files.isRegularFile(FESTE_DATEI), "keine Datei am festen Ort: nicht geprueft");
        OrtPruefung.Abfrage echt = OrtPruefung.echteAbfrage();
        UserPrincipal besitzer = echt.besitzer(FESTE_DATEI);
        Assumptions.assumeTrue(besitzer instanceof GroupPrincipal,
                "die Datei gehoert keiner Gruppe (Erwartung: Administratoren): nicht geprueft");
        assertEquals(ADMIN_HASH, besitzer.hashCode(), "das JDK liefert die Gruppe mit dem Hash der SID");
        assertTrue(new OrtPruefung(ort, jnaOrdner, echt).istSystemkonto(besitzer, FESTE_DATEI),
                "die echte Gruppe der Administratoren gilt als Systemkonto");
    }
}
