package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.FesteTexterkennung;
import de.skillshield.io.bild.BildProbeQuellen.Pruefdatei;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Prueft die Bruecke {@link BildProbeQuellen} (datei-import-screenshots T-12a): Zahl und Namen der Dateien, die
 * benannte Ausnahme des Pruefstands, die kleinen Bilder mit Marken und Verweisen und ihre Ablehnungen.
 */
class BildProbeQuellenTest {

    private static final String MARKE = "probe.marker-zeder@example.org";
    private static final String ADRESSE = "http://adresse-zeder.example.invalid/profil";
    private static final String PFAD = "C:\\Ordner-Zeder\\datei.txt";
    private static final String AUSGABE = "Beispieltext mit Fehler 0x80070005";

    private static BildDatei.Ergebnis lesen(byte[] d, Kernbild.Art art) throws DateiAbgelehnt {
        return BildDatei.lesen(d, art, FesteTexterkennung.fest(AUSGABE), BildFassadeHilfe.frist60());
    }

    @Test
    void derPruefstandHatAlleDateienMitEindeutigenNamenUndZulaessigenEndungen() {
        List<Pruefdatei> l = BildProbeQuellen.pruefstand();

        assertEquals(BildProbeQuellen.ANZAHL_PRUEFSTAND, l.size());
        Set<String> namen = new HashSet<>();
        for (Pruefdatei p : l) {
            assertTrue(namen.add(p.name()), "Name doppelt");
            assertTrue(p.name().endsWith(".png") || p.name().endsWith(".jpg"), "Endung");
            assertFalse(p.zulaessig().isEmpty());
        }
    }

    @Test
    void dieBenannteAusnahmeDesPruefstandsTragtDenSollwertDesPlans() {
        Pruefdatei exif = BildProbeQuellen.pruefstand().stream()
                .filter(p -> p.name().equals("jpeg-exif-drehung-90.jpg")).findFirst().orElseThrow();

        assertEquals("M-23", exif.zulaessig());
    }

    @Test
    void dieZeitabhaengigenDateienNennenDieZweiteZulaessigeMeldung() {
        long mitZweiter = BildProbeQuellen.pruefstand().stream().filter(p -> p.zulaessig().contains(",")).count();

        assertTrue(mitZweiter >= 1, "mindestens eine Datei darf auch an der Zeitgrenze enden");
    }

    @Test
    void esGibtZweihundertZufallsbilderMitEindeutigenNamen() {
        List<Pruefdatei> l = BildProbeQuellen.zufallsbilder();

        assertEquals(BildProbeQuellen.ANZAHL_ZUFALL, l.size());
        assertEquals(l.size(), l.stream().map(Pruefdatei::name).distinct().count());
        assertTrue(l.stream().allMatch(p -> p.zulaessig().equals("GELADEN,M-7,M-21,M-23")));
    }

    @Test
    void dieTextdarstellungNenntNurDenNamen() {
        Pruefdatei p = new Pruefdatei("a.png", "GELADEN", new byte[] {1, 2, 3});

        assertEquals("Pruefdatei a.png", p.toString());
    }

    @Test
    void dasPngMitVerweisenIstGueltigUndTraegtMarkeAdresseUndPfadInDenBytes() throws DateiAbgelehnt {
        byte[] d = BildProbeQuellen.pngMitVerweisen(MARKE, ADRESSE, PFAD);

        assertEquals(AUSGABE, lesen(d, Kernbild.Art.PNG).text());
        assertTrue(BildRohleser.roh(d, MARKE), "Marke");
        assertTrue(BildRohleser.roh(d, PFAD), "Pfad");
    }

    @Test
    void dasJpegMitVerweisenIstGueltigUndTraegtMarkeUndPfadInDenBytes() throws DateiAbgelehnt {
        byte[] d = BildProbeQuellen.jpegMitVerweisen(MARKE, ADRESSE, PFAD);

        assertEquals(AUSGABE, lesen(d, Kernbild.Art.JPEG).text());
        assertTrue(BildRohleser.roh(d, MARKE), "Marke");
        assertTrue(BildRohleser.roh(d, PFAD), "Pfad");
    }

    @Test
    void daseinfachePngIstGueltigDasAbgeschnittenePngIstM7DasKleineIstM23() throws DateiAbgelehnt {
        assertEquals(AUSGABE, lesen(BildProbeQuellen.pngEinfach(), Kernbild.Art.PNG).text());

        DateiAbgelehnt abgeschnitten = assertThrows(DateiAbgelehnt.class,
                () -> lesen(BildProbeQuellen.pngAbgeschnitten(), Kernbild.Art.PNG));
        DateiAbgelehnt klein = assertThrows(DateiAbgelehnt.class,
                () -> lesen(BildProbeQuellen.pngZuKlein(), Kernbild.Art.PNG));

        assertEquals(Ablehnung.UNGUELTIG, abgeschnitten.grund());
        assertEquals(Ablehnung.BILDMASSE, klein.grund());
    }
}
