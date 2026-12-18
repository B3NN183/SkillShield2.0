package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.fail;

import java.nio.file.Files;
import org.junit.jupiter.api.Assumptions;

/**
 * Die Voraussetzung der [T]-Tests mit der echten Texterkennung im Modul io (datei-import-screenshots T-13, D-30):
 * Tesseract mit {@code deu} und {@code eng} und {@code jnidispatch.dll} liegen am festen Ort. Fehlt etwas, wird der
 * Test mit Begruendung uebersprungen ("uebersprungen, nicht geprueft", nie bestanden); mit der Systemeigenschaft
 * {@value #PFLICHT} {@code =true} schlaegt er stattdessen fehl. Es wird nur gelesen, nie geschrieben. Nur Testcode.
 */
final class EchteErkennung {

    /** Die Systemeigenschaft, die ein Fehlen der Voraussetzung zum Fehlschlag macht (D-30). */
    static final String PFLICHT = "skillshield.texterkennung.pflicht";
    /** Der Dateiname der nativen Datei von JNA am festen Ort. */
    static final String JNIDISPATCH = "jnidispatch.dll";

    /** Was ein Test tut, wenn die Voraussetzung fehlt oder da ist. */
    enum Entscheidung { LAUFEN, UEBERSPRINGEN, FEHLSCHLAGEN }

    private EchteErkennung() { }

    /** Die Regel von D-30: Ohne Voraussetzung wird uebersprungen, mit der Pflicht schlaegt der Test fehl. */
    static Entscheidung entscheide(boolean vorhanden, boolean pflicht) {
        if (vorhanden) {
            return Entscheidung.LAUFEN;
        }
        return pflicht ? Entscheidung.FEHLSCHLAGEN : Entscheidung.UEBERSPRINGEN;
    }

    /** Ob Tesseract mit den beiden Modellen und {@code jnidispatch.dll} am festen Ort liegen (nur Attribute). */
    static boolean vorhanden() {
        return TesseractOrt.vorhanden() && Files.isRegularFile(TesseractOrt.ORDNER.resolve(JNIDISPATCH));
    }

    /** Stellt die Voraussetzung her: ueberspringen mit Begruendung oder, mit der Pflicht, fehlschlagen. */
    static void voraussetzung() {
        String grund = "Tesseract mit deu und eng und jnidispatch.dll liegen nicht am festen Ort";
        switch (entscheide(vorhanden(), Boolean.getBoolean(PFLICHT))) {
            case UEBERSPRINGEN -> Assumptions.assumeTrue(false, "uebersprungen, nicht geprueft: " + grund);
            case FEHLSCHLAGEN -> fail("Pflicht (" + PFLICHT + "): " + grund);
            default -> { }
        }
    }
}
