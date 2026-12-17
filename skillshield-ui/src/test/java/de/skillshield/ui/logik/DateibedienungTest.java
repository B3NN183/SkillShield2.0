package de.skillshield.ui.logik;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.pseudonymize.PlaceholderMapping;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateiformat;
import de.skillshield.io.Dateiquelle;
import de.skillshield.io.Dateien;
import de.skillshield.io.GeladeneDatei;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * datei-import-stufe1 T-3: Zustand des Dateimodus ({@link Dateibedienung}) und seine Hilfen: die Quellen der Sitzung
 * für die Zielprüfung (D-26), Vorschlagsname, CSV-Zeichen (AK-18) und {@code toString} ohne Namen, Pfade und Text.
 */
class DateibedienungTest {

    private static final String MARKE = "bedienungsmarke-w8r";

    @TempDir
    Path ordner;

    private Dateiquelle quelle(String name) throws IOException, DateiAbgelehnt {
        return Dateiquelle.aus(Files.writeString(ordner.resolve(name), "Text " + MARKE).toString());
    }

    @Test
    void imStartzustandGibtEsKeineDateiUndKeineQuellen() {
        Dateibedienung d = new Dateibedienung();

        assertFalse(d.dateimodus());
        assertTrue(d.datei().isEmpty());
        assertTrue(d.anzeigename().isEmpty());
        assertEquals(List.of(), d.quellen());
        assertEquals("Dateibedienung[dateimodus=false, quellen=0]", d.toString());
    }

    @Test
    void dieQuellenSindDieGeladeneDateiUndDieQuelleDerRueckuebersetzung() throws Exception {
        Dateibedienung d = new Dateibedienung();
        Dateiquelle geladen = quelle("a.txt");
        Dateiquelle rueck = quelle("b.txt");
        GeladeneDatei datei = Dateien.laden(geladen);

        d.geladen(geladen, datei);
        assertEquals(List.of(geladen), d.quellen());
        d.rueckQuelleSetzen(rueck);
        assertEquals(List.of(geladen, rueck), d.quellen(), "Vorgabe 5: beide Quellen gehen an die Zielprüfung");
        assertEquals("a.txt", d.anzeigename().orElseThrow());
        assertTrue(d.dateimodus());
    }

    @Test
    void eineRueckuebersetzungOhneGeladeneDateiHatNurDieEineQuelle() throws Exception {
        Dateibedienung d = new Dateibedienung();
        Dateiquelle rueck = quelle("b.txt");

        d.rueckQuelleSetzen(rueck);

        assertEquals(List.of(rueck), d.quellen());
        assertFalse(d.dateimodus());
    }

    @Test
    void verwerfenLeertAlles() throws Exception {
        Dateibedienung d = new Dateibedienung();
        Dateiquelle q = quelle("a.txt");
        d.geladen(q, Dateien.laden(q));
        d.rueckQuelleSetzen(quelle("b.txt"));

        d.verwerfen();

        assertFalse(d.dateimodus());
        assertEquals(List.of(), d.quellen());
        assertTrue(d.anzeigename().isEmpty());
    }

    @Test
    void toStringNenntNurZustandUndZahlen() throws Exception {
        Dateibedienung d = new Dateibedienung();
        Dateiquelle q = quelle("name-" + MARKE + ".txt");
        d.geladen(q, Dateien.laden(q));

        String text = d.toString();

        assertEquals("Dateibedienung[dateimodus=true, quellen=1]", text);
        assertFalse(text.contains(MARKE) || text.contains(ordner.toString()));
    }

    @Test
    void derVorschlagNenntNurEndungUndAllgemeinenNamen() {
        for (Dateiformat format : Dateiformat.values()) {
            if (format == Dateiformat.PDF || format.istBild()) {
                // Erweitert durch datei-import-pdf T-6 (N-49, AK-40): der Vorschlag nennt die Ausgabe .txt;
                // durch datei-import-screenshots T-10 (AK-44) ebenso bei Bildern
                continue;
            }
            assertEquals("pseudonymisiert." + format.endung(), Dateibedienung.vorschlag(format, Texte.VORSCHLAG_NAME));
        }
        assertEquals("pseudonymisiert.txt", Dateibedienung.vorschlag(Dateiformat.PDF, Texte.VORSCHLAG_NAME));
        assertEquals("pseudonymisiert.txt", Dateibedienung.vorschlag(Dateiformat.PNG, Texte.VORSCHLAG_NAME));
        assertEquals("pseudonymisiert.txt", Dateibedienung.vorschlag(Dateiformat.JPEG, Texte.VORSCHLAG_NAME));
        assertEquals("rueckuebersetzt.csv", Dateibedienung.vorschlag(Dateiformat.CSV, Texte.VORSCHLAG_NAME_RUECK));
    }

    @Test
    void einAbgebrochenerSchreibauftragUeberschreibtDieKlartextBytes() throws Exception {
        byte[] bytes = "Klartext".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        de.skillshield.io.Ziel ziel = Dateien.zielPruefen(ordner.resolve("z.txt").toString(), Dateiformat.TXT,
                List.of());
        DateiAuftrag auftrag = DateiAuftrag.schreiben(ziel, false, bytes, 1);

        auftrag.verwerfen();

        assertEquals(new String(new byte[bytes.length], java.nio.charset.StandardCharsets.ISO_8859_1),
                new String(bytes, java.nio.charset.StandardCharsets.ISO_8859_1));
    }

    @Test
    void csvZeichenSindTrennzeichenAnfuehrungszeichenUndUmbrueche() {
        for (String wert : List.of("a,b", "a;b", "a\tb", "a\"b", "a\nb", "a\rb")) {
            assertTrue(Dateibedienung.hatCsvZeichen(wert), wert);
        }
        for (String wert : List.of("", "abc", "a b", "a.b", "a|b", "a:b", "Müller")) {
            assertFalse(Dateibedienung.hatCsvZeichen(wert), wert);
        }
    }

    @Test
    void csvStellenZaehltNurFundeMitCsvZeichen() {
        Finding mit = Finding.manual(FindingType.TEXT, "Müller, Hans", 0, 12);
        Finding ohne = Finding.manual(FindingType.TEXT, "Hans", 0, 4);

        assertEquals(1, Dateibedienung.csvStellen(List.of(mit, ohne)));
        assertEquals(0, Dateibedienung.csvStellen(List.of(ohne)));
        assertEquals(0, Dateibedienung.csvStellen(List.of()));
    }

    @Test
    void csvStellenDerRueckuebersetzungZaehltPlatzhalterMitCsvZeichenJeVorkommen() {
        PlaceholderMapping zuordnung = PlaceholderMapping.of(Map.of("[[TEXT_1]]", "Müller, Hans",
                "[[TEXT_2]]", "Hans"));

        assertEquals(2, DateiAuftrag.csvStellen("a [[TEXT_1]] b [[TEXT_2]] c [[TEXT_1]]", zuordnung));
        assertEquals(0, DateiAuftrag.csvStellen("nur [[TEXT_2]] und [[TEXT_9]]", zuordnung));
    }
}
