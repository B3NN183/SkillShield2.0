package de.skillshield.core.recognizer.geheimnis;

import de.skillshield.core.model.Finding;
import de.skillshield.core.recognizer.Recognizer;
import java.util.List;
import java.util.Objects;

/**
 * Eingefrorene Kopie des {@code PasswortRecognizer} im Stand {@code ge-t7-formen} (Plan geheimnisse-erkennung, T-8):
 * ruft {@link ZweiDurchgaengeStandT6} auf, die woertliche Kopie der Durchgaenge am Tag {@code ge-t6-token}. Die
 * Quelltexte von {@code KontextRegel}, {@code SchwacheVerbinder}, {@code TokenKontext} und {@code ZweiDurchgaenge}
 * sind zwischen {@code ge-t6-token} und {@code ge-t7-formen} unveraendert geblieben (Diff ohne Klassennamen und
 * Zeilenumbrueche im Javadoc leer); die Kopien {@code ...StandT6} sind damit der Stand T-7 und werden hier
 * wiederverwendet. Sie ist oeffentlich, damit Tests ausserhalb des Pakets den Stand T-7 als Massstab nutzen koennen.
 * Nicht aendern.
 */
public final class PasswortRecognizerStandT7 implements Recognizer {

    @Override
    public List<Finding> detect(String text) {
        Objects.requireNonNull(text, "text");
        return ZweiDurchgaengeStandT6.finde(text, Art.PASSWORT);
    }
}
