package de.skillshield.vault;

import java.util.Arrays;
import java.util.List;
import java.util.SortedMap;

/**
 * Das Produkt als {@link Pruefling} fuer den Teil "Format" des eingefrorenen Pruefstands (tresor-grundlage T-3,
 * Nachtrag zu T-2, Punkt 2 und 6b). Die Huelle benutzt nur die ueblichen Einstiege des Produkts: die
 * Strukturpruefung und Entschluesselung aus {@code TresorFormat}, die einzige Ableitungsstelle
 * {@code Schluesselableitung} und die oeffentlichen Verschluesselungswege mit frischer Nonce. Sie benutzt nicht den
 * Einstieg mit vorgegebener Nonce, hat keine eigene Zufallsquelle und keine eigene Kryptografie. Das Passwort
 * des Aufrufers wird nicht veraendert; der abgeleitete Schluessel wird nach jedem Gebrauch ueberschrieben.
 *
 * <p>Die Regeln zur Passwortlaenge und die NFC-Angleichung beim Entsperren gehoeren zum Teil "Entsperren" (T-4);
 * die Huelle prueft sie nicht. Meldungen nennen nie Passwort, Schluessel oder Inhalt.
 */
final class TresorProduktPruefling implements Pruefling {

    @Override
    public boolean strukturLesbar(byte[] datei) {
        return TresorFormat.pruefeStruktur(datei).isPresent();
    }

    @Override
    public Entsperrung entsperren(byte[] datei, char[] passwort) {
        TresorFormat.Entschluesselt e = TresorFormat.entschluesseln(datei, passwort);
        // Eintraege unveraendert durchreichen, auch bei Ausgang ungleich OK: die Teilklartext-Pruefung des
        // Pruefstands soll das Produkt wirklich treffen
        return new Entsperrung(Ausgang.valueOf(e.ausgang().name()), e.eintraege());
    }

    @Override
    public byte[] verschluesseln(char[] passwort, SortedMap<String, byte[]> eintraege) {
        return verschluesselnMehrfach(passwort, eintraege, 1).get(0);
    }

    @Override
    public List<byte[]> verschluesselnMehrfach(char[] passwort, SortedMap<String, byte[]> eintraege, int anzahl) {
        byte[] klartext = Eintraege.bauen(eintraege);
        byte[] salt = TresorFormat.neuerSalt();
        byte[] schluessel = Schluesselableitung.ableiten(passwort, salt, TresorFormat.STANDARD_ITERATIONEN);
        try {
            byte[][] dateien = new byte[anzahl][];
            for (int i = 0; i < anzahl; i++) {
                dateien[i] = TresorFormat.verschluesseln(schluessel, salt, TresorFormat.STANDARD_ITERATIONEN,
                        klartext);
            }
            return List.of(dateien);
        } finally {
            Arrays.fill(schluessel, (byte) 0);
            Arrays.fill(klartext, (byte) 0);
        }
    }

    @Override
    public int ableitungen() {
        return Schluesselableitung.ableitungen();
    }

    @Override
    public String toString() {
        return "TresorProduktPruefling";
    }
}
