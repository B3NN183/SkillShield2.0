package de.skillshield.vault;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * Der Klartext des Tresors: benannte Eintraege aus Bytes (tresor-grundlage T-3, Plan 1.2; D-6, D-7). Der Tresor kennt
 * keine Inhaltsarten. Zerlegen und Bauen kennen weder Passwort noch Schluessel noch Datei.
 *
 * <p><b>Aufbau (Version 1, alle Zahlen vorzeichenlos, hoechstwertiges Byte zuerst):</b> Byte 0 ist die Zahl der
 * Eintraege n (0 bis 16); danach je Eintrag ein Byte Namenslaenge k (1 bis 32), k Byte Name (ASCII, erstes Zeichen
 * {@code a} bis {@code z}, weitere {@code a} bis {@code z}, {@code 0} bis {@code 9}, {@code -}), vier Byte
 * Datenlaenge d und d Byte Daten. Die Eintraege stehen nach Name aufsteigend (Bytevergleich), ohne doppelte Namen; die
 * Summe aller d ist hoechstens 1 048 576; nach dem letzten Eintrag folgt kein weiteres Byte. Ein leerer Tresor ist der
 * Klartext {@code 00}. Der groesste Klartext hat 1 + 16 mal 37 + 1 048 576 = 1 049 169 Byte.
 *
 * <p>Zerlegen meldet jeden Verstoss als leeres Ergebnis (nie als Teilergebnis und nie mit einer Meldung, die Namen
 * oder Inhalt nennt). Bauen wirft bei einem Verstoss eine {@link IllegalArgumentException} mit festem Text
 * ({@code name}, {@code eintraege}, {@code daten}); {@link #pruefen(Map)} sagt vorher, welche Grenze verletzt wird,
 * damit der Tresor (T-4) vor jeder Ein- und Ausgabe ablehnen kann. Alle Ergebnisse sind Kopien; der Klartext, den der
 * Aufrufer uebergibt oder erhaelt, wird von ihm nach Gebrauch ueberschrieben.
 */
final class Eintraege {

    /** Hoechstzahl der Eintraege (D-7). */
    static final int MAX_EINTRAEGE = 16;
    /** Hoechstlaenge eines Namens (D-6). */
    static final int MAX_NAME = 32;
    /** Hoechstsumme aller Daten in Byte, 1 MiB (D-7). */
    static final int MAX_INHALT = 1_048_576;
    /** Grosster Klartext: 1 + 16 * 37 + 1 048 576 Byte. */
    static final int MAX_KLARTEXT = 1 + MAX_EINTRAEGE * (1 + MAX_NAME + 4) + MAX_INHALT;

    /** Ergebnis von {@link #pruefen(Map)}: die erste verletzte Regel oder {@link #OK}. */
    enum Pruefung { OK, NAME_UNGUELTIG, ZU_VIELE_EINTRAEGE, ZU_GROSS }

    private Eintraege() {
    }

    /** Namensregel D-6: {@code [a-z][a-z0-9-]{0,31}}, ohne regulaeren Ausdruck. */
    static boolean gueltigerName(String name) {
        if (name == null || name.isEmpty() || name.length() > MAX_NAME) {
            return false;
        }
        for (int i = 0; i < name.length(); i++) {
            if (!namensZeichenErlaubt(name.charAt(i), i == 0)) {
                return false;
            }
        }
        return true;
    }

    private static boolean namensZeichenErlaubt(int zeichen, boolean erstes) {
        boolean buchstabe = zeichen >= 'a' && zeichen <= 'z';
        if (erstes) {
            return buchstabe;
        }
        return buchstabe || (zeichen >= '0' && zeichen <= '9') || zeichen == '-';
    }

    /**
     * Prueft Anzahl, Namen und Gesamtgroesse. Reihenfolge der Pruefung: Anzahl, Namen, Summe. {@code null} als
     * Map, Name oder Daten ist ein Programmfehler ({@link NullPointerException}).
     */
    static Pruefung pruefen(Map<String, byte[]> eintraege) {
        if (eintraege == null) {
            throw new NullPointerException("eintraege");
        }
        if (eintraege.size() > MAX_EINTRAEGE) {
            return Pruefung.ZU_VIELE_EINTRAEGE;
        }
        long summe = 0;
        for (Map.Entry<String, byte[]> e : eintraege.entrySet()) {
            if (!gueltigerName(e.getKey())) {
                return Pruefung.NAME_UNGUELTIG;
            }
            if (e.getValue() == null) {
                throw new NullPointerException("daten");
            }
            summe += e.getValue().length;
        }
        return summe > MAX_INHALT ? Pruefung.ZU_GROSS : Pruefung.OK;
    }

    /** Baut den Klartext (Eintraege aufsteigend nach Name); wirft bei jedem Verstoss mit festem Text. */
    static byte[] bauen(Map<String, byte[]> eintraege) {
        Pruefung pruefung = pruefen(eintraege);
        if (pruefung == Pruefung.ZU_VIELE_EINTRAEGE) {
            throw new IllegalArgumentException("eintraege");
        }
        if (pruefung == Pruefung.NAME_UNGUELTIG) {
            throw new IllegalArgumentException("name");
        }
        if (pruefung == Pruefung.ZU_GROSS) {
            throw new IllegalArgumentException("daten");
        }
        SortedMap<String, byte[]> sortiert = new TreeMap<>(eintraege);
        long groesse = 1;
        for (Map.Entry<String, byte[]> e : sortiert.entrySet()) {
            groesse += 1L + e.getKey().length() + 4 + e.getValue().length;
        }
        ByteBuffer aus = ByteBuffer.allocate((int) groesse);
        aus.put((byte) sortiert.size());
        for (Map.Entry<String, byte[]> e : sortiert.entrySet()) {
            String name = e.getKey();
            aus.put((byte) name.length());
            for (int i = 0; i < name.length(); i++) {
                aus.put((byte) name.charAt(i));
            }
            aus.putInt(e.getValue().length);
            aus.put(e.getValue());
        }
        return aus.array();
    }

    /**
     * Zerlegt den Klartext nach Version 1; leer bei jedem Verstoss, nie ein Teilergebnis. Lehnt die Zerlegung den
     * Klartext ab, werden die bis dahin kopierten Datenfelder ueberschrieben (Nachtrag zu T-3, Punkt 5). Das Ergebnis
     * bei Erfolg gehoert dem Aufrufer.
     */
    static Optional<SortedMap<String, byte[]>> zerlegen(byte[] klartext) {
        if (klartext == null || klartext.length < 1 || klartext.length > MAX_KLARTEXT) {
            return Optional.empty();
        }
        TreeMap<String, byte[]> ergebnis = new TreeMap<>();
        if (!zerlegeNach(klartext, ergebnis)) {
            loeschen(ergebnis);
            return Optional.empty();
        }
        return Optional.of(ergebnis);
    }

    /** Ueberschreibt alle Datenfelder der Map mit Nullen und leert sie. */
    private static void loeschen(Map<String, byte[]> eintraege) {
        for (byte[] daten : eintraege.values()) {
            Arrays.fill(daten, (byte) 0);
        }
        eintraege.clear();
    }

    /** Zerlegt in {@code ergebnis}; {@code false} bei jedem Verstoss (die Map kann dann Teile enthalten). */
    private static boolean zerlegeNach(byte[] klartext, Map<String, byte[]> ergebnis) {
        int anzahl = klartext[0] & 0xFF;
        if (anzahl > MAX_EINTRAEGE) {
            return false;
        }
        long position = 1;
        long summe = 0;
        String vorher = null;
        for (int i = 0; i < anzahl; i++) {
            if (position >= klartext.length) {
                return false;
            }
            int namenLaenge = klartext[(int) position] & 0xFF;
            position++;
            if (namenLaenge < 1 || namenLaenge > MAX_NAME || position + namenLaenge + 4 > klartext.length) {
                return false;
            }
            String name = nameLesen(klartext, (int) position, namenLaenge);
            position += namenLaenge;
            if (name == null || (vorher != null && vorher.compareTo(name) >= 0)) {
                return false;
            }
            long datenLaenge = TresorFormat.zahl32(klartext, (int) position);
            position += 4;
            summe += datenLaenge;
            if (summe > MAX_INHALT || position + datenLaenge > klartext.length) {
                return false;
            }
            ergebnis.put(name, Arrays.copyOfRange(klartext, (int) position, (int) (position + datenLaenge)));
            position += datenLaenge;
            vorher = name;
        }
        return position == klartext.length;
    }

    /** Liest einen Namen Zeichen fuer Zeichen mit der Namensregel; {@code null} bei einem Verstoss. */
    private static String nameLesen(byte[] klartext, int von, int laenge) {
        StringBuilder name = new StringBuilder(laenge);
        for (int i = 0; i < laenge; i++) {
            int zeichen = klartext[von + i] & 0xFF;
            if (!namensZeichenErlaubt(zeichen, i == 0)) {
                return null;
            }
            name.append((char) zeichen);
        }
        return name.toString();
    }
}
