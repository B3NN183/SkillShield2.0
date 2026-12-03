package de.skillshield.vault;

import java.util.List;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * Schnittstelle zwischen dem Pruefstand und dem, was er pruefen soll (tresor-grundlage T-2, Plan 7.3 samt Nachtrag
 * zu T-2). In T-2 gibt es nur die Referenz und kuenstlich fehlerhafte Pruefling-Attrappen (Gegenproben); ab T-3
 * (Teil "Format") und T-4 (Teil "Entsperren") kommt das Produkt hinzu, die Referenz bleibt zweite Meinung. Ein
 * Pruefling gibt nach aussen nur das Ergebnis und nie ein Passwort, einen Schluessel oder Inhalt in Meldungen preis.
 *
 * <p><b>Lesen:</b> {@link #strukturLesbar}, {@link #entsperren}. <b>Schreiben:</b> {@link #verschluesseln} und
 * {@link #verschluesselnMehrfach}; die Pruefung prueft die erzeugten Dateien mit der Referenz (sie entschluesselt,
 * liest die Kopffelder, zaehlt Nonces und Salts).
 *
 * <p><b>Zuschnitt der Schreibpruefung.</b> Der Produktstandard ist 1 000 000 Iterationen; eine Ableitung dauert etwa
 * 0,2 s. Tausend Schreibvorgaenge mit je eigener Ableitung waeren zu langsam. {@link #verschluesselnMehrfach}
 * entspricht deshalb dem wirklichen Ablauf "Eintrag schreiben" im entsperrten Tresor (Plan 1.4): eine Ableitung,
 * der Schluessel wird gemerkt, Salt und Iterationszahl bleiben gleich (G-11), jede Datei bekommt eine frische Nonce.
 * Jedes {@link #verschluesseln} dagegen entspricht Einrichten, Passwort aendern oder Zuruecksetzen: eigene Ableitung,
 * neuer Salt. Beide Wege sind fuer die Referenz und fuer das Produkt gleich beschreibbar; das Produkt muss dafuer
 * keine eigene Testschnittstelle schaffen, die Pruefling-Huelle in T-3 ruft seine ueblichen Einstiege auf.
 */
public interface Pruefling {

    /** Zahl der Schreibvorgaenge der Nonce-Pruefung (Nachtrag zu T-2, Punkt 1c). */
    int SCHREIBVORGAENGE = 1000;

    /** Die drei Ausgaenge eines Entsperrversuchs (Plan 1.3). */
    enum Ausgang { OK, NICHT_LESBAR, PASSWORT_FALSCH_ODER_VERAENDERT }

    /**
     * Ergebnis eines Entsperrversuchs. Die Eintraege gibt es nur bei {@link Ausgang#OK}; bei jedem anderen Ausgang
     * muessen sie leer sein (kein Teilklartext).
     */
    record Entsperrung(Ausgang ausgang, SortedMap<String, byte[]> eintraege) {
        @Override
        public String toString() {
            return "Entsperrung[" + ausgang + "]";
        }
    }

    /** Strukturpruefung ohne Ableitung: {@code true}, wenn die Datei zur Entschluesselung weitergereicht wuerde. */
    boolean strukturLesbar(byte[] datei);

    /** Vollstaendiger Entsperrversuch; schreibt nichts. Der Aufrufer gibt ein Feld, das er selbst ueberschreibt. */
    Entsperrung entsperren(byte[] datei, char[] passwort);

    /**
     * Schreibt eine Tresordatei mit dem Produktstandard (1 000 000 Iterationen), neuem Salt und neuer Nonce aus
     * {@code SecureRandom}, eigener Ableitung.
     */
    byte[] verschluesseln(char[] passwort, SortedMap<String, byte[]> eintraege);

    /**
     * Schreibt {@code anzahl} Dateien mit gleichem Passwort und gleichem Inhalt nach dem Ablauf "Eintrag schreiben":
     * eine Ableitung, gleicher Salt, gleiche Iterationszahl, je Datei eine frische Nonce.
     */
    List<byte[]> verschluesselnMehrfach(char[] passwort, SortedMap<String, byte[]> eintraege, int anzahl);

    /**
     * Zahl der bisherigen Schluesselableitungen dieses Prueflings. Der Nachweis "keine Ableitung vor bestandener
     * Struktur" stuetzt sich darauf. Das Produkt muss deshalb in seiner einzigen Ableitungsstelle
     * ({@code Schluesselableitung}) zaehlen; ein Waechter in T-3 belegt, dass es keine zweite Stelle mit
     * {@code PBKDF2} oder {@code SecretKeyFactory} gibt (Nachtrag zu T-2, Punkt 3). Ein Pruefling, der nicht zaehlt
     * oder an anderer Stelle ableitet, bestaetigt die Pruefung nur scheinbar.
     */
    int ableitungen();

    /** Die Referenz als Pruefling. */
    final class ReferenzPruefling implements Pruefling {
        private final ReferenzTresor referenz = new ReferenzTresor();

        @Override
        public boolean strukturLesbar(byte[] datei) {
            return ReferenzTresor.pruefeStruktur(datei).isPresent();
        }

        @Override
        public Entsperrung entsperren(byte[] datei, char[] passwort) {
            ReferenzTresor.Ergebnis e = referenz.entschluesseln(datei, passwort);
            SortedMap<String, byte[]> eintraege = e.ausgang() == ReferenzTresor.Ausgang.OK ? e.eintraege()
                    : new TreeMap<>();
            return new Entsperrung(Ausgang.valueOf(e.ausgang().name()), eintraege);
        }

        @Override
        public byte[] verschluesseln(char[] passwort, SortedMap<String, byte[]> eintraege) {
            return referenz.schreiben(passwort, eintraege);
        }

        @Override
        public List<byte[]> verschluesselnMehrfach(char[] passwort, SortedMap<String, byte[]> eintraege,
                int anzahl) {
            return referenz.schreibenMehrfach(passwort, eintraege, anzahl);
        }

        @Override
        public int ableitungen() {
            return referenz.ableitungen();
        }

        @Override
        public String toString() {
            return "ReferenzPruefling";
        }
    }
}
