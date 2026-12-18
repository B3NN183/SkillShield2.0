package de.skillshield.io;

/**
 * Die Schnittstelle der Texterkennung (datei-import-screenshots D-23, A-9): Sie bekommt nur Grauwerte, nie einen Pfad
 * und nie eine Datei. Die einzige Umsetzung im Produkt ist {@code bild/TesseractAnbindung}, erreichbar ueber
 * {@link Dateien#standardTexterkennung()}; Tests geben eigene Umsetzungen. Eine Umsetzung wirft nur die Ablehnungen
 * M-21 ({@link Ablehnung#ZU_AUFWENDIG}), M-24 ({@link Ablehnung#TEXTERKENNUNG_FEHLT}), M-25
 * ({@link Ablehnung#SPRACHMODELL_FEHLT}) und M-27 ({@link Ablehnung#TEXTERKENNUNG_FEHLER}). Es gibt keinen Schalter
 * und keine Einstellung, die die Umsetzung waehlt. Grenzen: G-105 (keine Abbruchtaste; nur die Frist der Fassade
 * beendet das Erkennen), G-113 (ein Absturz des nativen Teils beendet das Programm) und G-116 (haengende Erkennung).
 */
public interface Texterkennung {

    /**
     * Das Ergebnis: der erkannte Text und je erkanntem Wort die Sicherheit (0 bis 100, abgerundet) und die laufende
     * Nummer der Zeile. {@link #toString()} nennt nur Zahlen, nie Text.
     *
     * @param text der erkannte Text
     * @param wortSicherheit Sicherheit je Wort, 0 bis 100
     * @param wortZeile laufende Zeilennummer je Wort, beginnend bei 0, nie kleiner als beim Wort davor
     */
    record Ergebnis(String text, int[] wortSicherheit, int[] wortZeile) {

        /** Prueft, dass beide Felder gleich lang sind. */
        public Ergebnis {
            if (text == null || wortSicherheit == null || wortZeile == null
                    || wortSicherheit.length != wortZeile.length) {
                throw new IllegalArgumentException("Ergebnis der Texterkennung unvollstaendig");
            }
        }

        @Override
        public String toString() {
            return "Ergebnis[" + text.length() + " Zeichen, " + wortSicherheit.length + " Woerter]";
        }
    }

    /**
     * Erkennt den Text eines Graubildes.
     *
     * @param grau ein Byte je Pixel, Zeilenlaenge gleich {@code breite}; die Umsetzung aendert das Feld nicht
     * @param breite Breite in Pixeln
     * @param hoehe Hoehe in Pixeln
     * @param fristNanos die verbleibende Zeit in Nanosekunden
     * @return Text und Woerter
     * @throws DateiAbgelehnt M-21, M-24, M-25 oder M-27
     */
    Ergebnis erkennen(byte[] grau, int breite, int hoehe, long fristNanos) throws DateiAbgelehnt;
}
