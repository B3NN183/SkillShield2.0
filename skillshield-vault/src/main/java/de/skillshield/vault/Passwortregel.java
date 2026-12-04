package de.skillshield.vault;

import java.util.Arrays;
import java.util.Optional;

/**
 * Die Passwortregeln der Anforderung D-5 ohne Ableitung und ohne Zustand (tresor-grundlage T-4, Plan 1.5; AK-4). Die
 * Regeln stehen an einer Stelle, damit die Oberflaeche (Live-Hinweis, T-6) und der {@link Tresor} dieselben anwenden:
 * <ol>
 * <li>Das Passwort wird in NFC gebracht (eine Kopie).
 * <li>Leer oder nur Leerraum ({@code Character.isWhitespace} oder {@code Character.isSpaceChar} je Codepoint):
 * {@link TresorErgebnis#PASSWORT_LEER}.
 * <li>Weniger als {@link #MIN} Codepoints: {@link TresorErgebnis#PASSWORT_ZU_KURZ}; mehr als {@link #MAX}:
 * {@link TresorErgebnis#PASSWORT_ZU_LANG}. Ein Zeichen ausserhalb der Grundebene zaehlt als ein Zeichen.
 * <li>Die Wiederholung (ebenfalls in NFC) muss zeichengleich sein, sonst
 * {@link TresorErgebnis#WIEDERHOLUNG_ABWEICHEND}, auch bei nur abweichender Grossschreibung.
 * </ol>
 * Es gibt keine Zusammensetzungsregeln und keine Wortliste (G-3: ein schwaches, aber langes Passwort wird akzeptiert).
 * Innere Leerzeichen sind erlaubt.
 *
 * <p><b>Speicher (D-11, G-14).</b> {@link #pruefen(char[], char[])} ueberschreibt die uebergebenen Felder nicht (das
 * tut der Aufrufer); die eigenen NFC-Kopien werden ueberschrieben. Es entsteht nie ein {@code String} aus dem Passwort
 * ausser im {@code Normalizer} bei Zeichen ab U+0300. <b>G-14:</b> Je Angleichen eines Passworts mit mindestens einem
 * Zeichen ab U+0300 (kombinierende Zeichen, aber auch zum Beispiel das Euro-Zeichen, griechische oder kyrillische
 * Buchstaben, Emoji) entstehen bis zu zwei nicht loeschbare {@code String}-Kopien, die bis zur Speicherbereinigung im
 * Speicher bleiben. Sind Passwort und Wiederholung zeichengleich, wird die Wiederholung gar nicht angeglichen; kommt
 * sie in anderer Normalform, wird auch sie angeglichen (insgesamt dann gegebenenfalls mehr als zwei Kopien). Die
 * Live-Pruefung {@link #pruefenOhneAngleichen} vermeidet das: sie rechnet nur bei Zeichen unter U+0300 und
 * signalisiert sonst "erst beim Absenden pruefbar".
 *
 * <p>Meldungen und Ausnahmen: nur feste Texte, nie ein Passwort. {@code null} fuer das Passwort ist ein
 * Programmfehler ({@link NullPointerException} mit dem Parameternamen).
 */
public final class Passwortregel {

    /** Kleinste Passwortlaenge in Zeichen (Codepoints nach NFC), D-5. */
    public static final int MIN = 12;
    /** Groesste Passwortlaenge in Zeichen (Codepoints nach NFC), D-5. */
    public static final int MAX = 128;

    private Passwortregel() {
    }

    /**
     * Prueft das Passwort und, wenn {@code wiederholung} nicht {@code null} ist, die Wiederholung. Beide Felder werden
     * nicht veraendert. Rueckgabe {@link TresorErgebnis#OK} oder die erste verletzte Regel in der Reihenfolge leer,
     * zu kurz, zu lang, Wiederholung abweichend.
     */
    public static TresorErgebnis pruefen(char[] passwort, char[] wiederholung) {
        if (passwort == null) {
            throw new NullPointerException("passwort");
        }
        char[] normal = Schluesselableitung.nfc(passwort);
        try {
            return pruefenMitNfc(passwort, normal, wiederholung);
        } finally {
            Arrays.fill(normal, '\0');
        }
    }

    /**
     * Live-Pruefung ohne {@code Normalizer} fuer die Oberflaeche (T-6, bei jedem Tastendruck): Liegen alle Zeichen von
     * Passwort und Wiederholung unter U+0300, sind sie sicher in NFC, und die Regeln gelten unmittelbar auf den
     * Feldern (kein {@code String}, keine Kopie); das Ergebnis ist dasselbe wie bei {@link #pruefen}. Enthaelt eines
     * der Felder ein Zeichen ab U+0300, ist die Laenge erst beim Absenden pruefbar: die Rueckgabe ist leer. Beide
     * Felder werden nicht veraendert; {@code wiederholung == null} prueft nur das Passwort.
     */
    public static Optional<TresorErgebnis> pruefenOhneAngleichen(char[] passwort, char[] wiederholung) {
        if (passwort == null) {
            throw new NullPointerException("passwort");
        }
        if (!nurUnterU0300(passwort) || (wiederholung != null && !nurUnterU0300(wiederholung))) {
            return Optional.empty();
        }
        TresorErgebnis laenge = laengeNfc(passwort);
        if (laenge != TresorErgebnis.OK || wiederholung == null || Arrays.equals(passwort, wiederholung)) {
            return Optional.of(laenge);
        }
        return Optional.of(TresorErgebnis.WIEDERHOLUNG_ABWEICHEND);
    }

    /** Alle Zeichen unter U+0300: sicher in NFC (kein Normalizer, kein String). */
    private static boolean nurUnterU0300(char[] feld) {
        for (char c : feld) {
            if (c >= 0x0300) {
                return false;
            }
        }
        return true;
    }

    /**
     * Wie {@link #pruefen}, aber der Aufrufer hat das Passwort schon in NFC gebracht ({@code normal}, Kopie von
     * {@code passwort}) und uebernimmt dessen Ueberschreiben. So durchlaeuft ein Passwort je Vorgang nur einmal den
     * {@code Normalizer}. Paketintern, fuer den {@link Tresor}.
     */
    static TresorErgebnis pruefenMitNfc(char[] passwort, char[] normal, char[] wiederholung) {
        TresorErgebnis laenge = laengeNfc(normal);
        if (laenge != TresorErgebnis.OK || wiederholung == null) {
            return laenge;
        }
        if (Arrays.equals(passwort, wiederholung)) {
            return TresorErgebnis.OK;
        }
        char[] normalWdh = Schluesselableitung.nfc(wiederholung);
        try {
            return Arrays.equals(normal, normalWdh) ? TresorErgebnis.OK : TresorErgebnis.WIEDERHOLUNG_ABWEICHEND;
        } finally {
            Arrays.fill(normalWdh, '\0');
        }
    }

    /** Leer oder nur Leerraum, zu kurz, zu lang oder {@link TresorErgebnis#OK}; Zeichen sind Codepoints. */
    private static TresorErgebnis laengeNfc(char[] normal) {
        boolean nurLeerraum = true;
        int i = 0;
        while (i < normal.length) {
            int zeichen = Character.codePointAt(normal, i);
            if (!Character.isWhitespace(zeichen) && !Character.isSpaceChar(zeichen)) {
                nurLeerraum = false;
            }
            i += Character.charCount(zeichen);
        }
        if (nurLeerraum) {
            return TresorErgebnis.PASSWORT_LEER;
        }
        int zeichen = Character.codePointCount(normal, 0, normal.length);
        if (zeichen < MIN) {
            return TresorErgebnis.PASSWORT_ZU_KURZ;
        }
        return zeichen > MAX ? TresorErgebnis.PASSWORT_ZU_LANG : TresorErgebnis.OK;
    }
}
