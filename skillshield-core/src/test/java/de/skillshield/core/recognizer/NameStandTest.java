package de.skillshield.core.recognizer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import de.skillshield.core.SynthetischeNamen;
import de.skillshield.core.model.Finding;
import de.skillshield.core.recognizer.name.NameRecognizer;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * {@link NameStand#standardOhneName()} (Plan personennamen-erkennung, Kapitel 6.4, T-3): Der Scanner hat genau die
 * Erkenner von {@code TextScanner.standard()} ohne den {@code NameRecognizer}, also die Liste der eingefrorenen Kopie
 * {@link TextScannerStandName#ALT}, und liefert auch mit Namen hinter Anreden genau die Funde des Stands vor dem
 * Feature. Als Basis eines {@link ProfilScanner} ergibt er den Stand vor dem Feature.
 */
class NameStandTest {

    private static List<String> klassen(List<Recognizer> liste) {
        return liste.stream().map(r -> r.getClass().getName()).toList();
    }

    @Test
    void standardOhneName_hatDieErkennerVonAlt_inReihenfolgeUndKlasse() {
        List<Recognizer> ohne = NameStand.standardOhneName().recognizers();
        assertEquals(13, ohne.size());
        assertEquals(klassen(TextScannerStandName.ALT.recognizers()), klassen(ohne));
        assertEquals(14, TextScanner.standard().recognizers().size());
        assertFalse(klassen(ohne).contains(NameRecognizer.class.getName()));
    }

    @Test
    void standardOhneName_liefertAufTextenMitNamen_genauDieFundeVonAlt() {
        String text = "Sehr geehrter Herr " + SynthetischeNamen.BEISPIELMANN + ", Tel. 030 23125-123, siehe "
                + "https://wiki.kv-beispiel.example/Seite";
        List<Finding> ohne = NameStand.standardOhneName().scan(text);
        assertEquals(TextScannerStandName.ALT.scan(text), ohne);
        assertEquals(ohne, NameStand.ohneNamenFunde(TextScanner.standard().scan(text)));
        assertEquals(ohne.size() + 1, TextScanner.standard().scan(text).size(), "standard() hat einen NAME-Fund mehr");
    }
}
