package de.skillshield.core.recognizer.server.standoracle;

import java.util.List;

/**
 * Der Wert-Test fuer Host und Dienstname (Anforderung D-8, Plan server-hosts-erkennung, Kapitel 1.6): Fehlalarmschutz
 * der Verbindungsregeln. Paketintern, ohne Zustand, liest nur den Wert (hoechstens 253 Zeichen beim Host, 128 beim
 * Dienst; ein laengerer Wert besteht den Test ohne weiteres Lesen nicht). Kein regulaerer Ausdruck, keine
 * Netzwerkklassen.
 *
 * <p>Ein Wert ist <b>kein</b> Fund, wenn: er leer ist; er nur aus {@code .} besteht; er mit einem der Zeichen
 * {@code <}, {@code %}, {@code [}, {@code *}, mit der geschweiften Klammer auf, mit Dollarzeichen und geschweifter
 * Klammer auf oder mit Dollarzeichen und runder Klammer auf beginnt (Platzhalter, Variable, Maske); er ein Zeichen
 * ausserhalb der Zeichenmenge der jeweiligen Regel enthaelt (Leerzeichen, Umlaute: kein Fund, kein Teilfund); beim
 * Host {@code localhost}, {@code (local)}, {@code 127.0.0&#46;1} (ASCII ohne Gross-/Kleinschreibung) oder eine
 * IPv4-Form (vier Bloecke aus ein bis drei Ziffern, je hoechstens 255, durch {@code .} getrennt; die schuetzt der
 * IPv4-Erkenner); beim Dienst ein Standardname der Liste {@link #STANDARD_DIENSTE} (G-14). Sonst ist der Wert ein
 * Fund; er muss nicht wie ein Name aussehen ({@code Database=Demo} ist ein Fund).
 *
 * <p>Zeichenmengen: Host {@code A-Z a-z 0-9 - _ .}; Dienst {@code A-Z a-z 0-9 _ - . $ #} (nur ASCII, G-12).
 * Vergleiche zeichenweise mit {@link ServerZeichen#asciiKlein(int)}, ohne {@code toLowerCase} und ohne Locale.
 */
final class ServerWerttest {

    /**
     * Die Standard-Dienstnamen (D-8 Nr. 3): geschlossene, pflegbare Liste, nur ASCII-Kleinbuchstaben und Ziffern;
     * der Vergleich ignoriert Gross-/Kleinschreibung.
     */
    static final List<String> STANDARD_DIENSTE = List.of("master", "model", "msdb", "tempdb", "postgres",
            "template1", "mysql", "sys", "system", "xe", "xepdb1", "orcl", "orclcdb", "orclpdb1", "freepdb1");

    /** Hoechstlaenge eines Hostnamens. */
    static final int MAX_HOST = 253;

    /** Hoechstlaenge eines Dienstnamens. */
    static final int MAX_DIENST = 128;

    private static final String HOST_LOCALHOST = "localhost";
    private static final String HOST_LOCAL = "(local)";
    private static final String HOST_LOOPBACK = "127.0.0." + "1";

    private ServerWerttest() {
    }

    /**
     * Ob {@code text[start, end)} als Host ein Fund ist (D-8).
     *
     * @param text  der Text
     * @param start Anfang des Werts
     * @param end   Ende des Werts (ausschliesslich)
     * @return {@code true}, wenn der Wert den Wert-Test besteht
     */
    static boolean hostBesteht(String text, int start, int end) {
        if (end - start > MAX_HOST || leerOderMaske(text, start, end)) {
            return false;
        }
        for (int p = start; p < end; p++) {
            if (!istHostzeichen(text.charAt(p))) {
                return false;
            }
        }
        return !gleichKlein(text, start, end, HOST_LOCALHOST) && !gleichKlein(text, start, end, HOST_LOCAL)
                && !gleichKlein(text, start, end, HOST_LOOPBACK) && !istIpv4Form(text, start, end);
    }

    /**
     * Ob {@code text[start, end)} als Dienstname ein Fund ist (D-8).
     *
     * @param text  der Text
     * @param start Anfang des Werts
     * @param end   Ende des Werts (ausschliesslich)
     * @return {@code true}, wenn der Wert den Wert-Test besteht
     */
    static boolean dienstBesteht(String text, int start, int end) {
        if (end - start > MAX_DIENST || leerOderMaske(text, start, end)) {
            return false;
        }
        for (int p = start; p < end; p++) {
            if (!istDienstzeichen(text.charAt(p))) {
                return false;
            }
        }
        for (String name : STANDARD_DIENSTE) {
            if (gleichKlein(text, start, end, name)) {
                return false;
            }
        }
        return true;
    }

    /** Hostzeichen: ASCII-Buchstabe, Ziffer, {@code -}, {@code _}, {@code .}. */
    static boolean istHostzeichen(int c) {
        return ServerZeichen.istAsciiBuchstabeOderZiffer(c) || c == '-' || c == '_' || c == '.';
    }

    /** Dienstzeichen: ASCII-Buchstabe, Ziffer, {@code _}, {@code -}, {@code .}, {@code $}, {@code #}. */
    static boolean istDienstzeichen(int c) {
        return ServerZeichen.istAsciiBuchstabeOderZiffer(c) || c == '_' || c == '-' || c == '.' || c == '$'
                || c == '#';
    }

    /** D-8 Nr. 1: leer, nur Punkte oder Anfang mit einem Zeichen der Platzhalter- und Maskenliste. */
    private static boolean leerOderMaske(String text, int start, int end) {
        if (end <= start) {
            return true;
        }
        boolean nurPunkte = true;
        for (int p = start; p < end && nurPunkte; p++) {
            nurPunkte = text.charAt(p) == '.';
        }
        if (nurPunkte) {
            return true;
        }
        char erstes = text.charAt(start);
        if (erstes == '<' || erstes == '%' || erstes == '{' || erstes == '[' || erstes == '*') {
            return true;
        }
        return erstes == '$' && end - start >= 2 && (text.charAt(start + 1) == '{' || text.charAt(start + 1) == '(');
    }

    /** Ob {@code text[start, end)} ASCII-gleich (ohne Gross-/Kleinschreibung) dem Kleinbuchstaben-Wort ist. */
    private static boolean gleichKlein(String text, int start, int end, String klein) {
        if (end - start != klein.length()) {
            return false;
        }
        for (int k = 0; k < klein.length(); k++) {
            if (ServerZeichen.asciiKlein(text.charAt(start + k)) != klein.charAt(k)) {
                return false;
            }
        }
        return true;
    }

    /** Vier Bloecke aus ein bis drei Ziffern, je hoechstens 255, durch Punkte getrennt. */
    private static boolean istIpv4Form(String text, int start, int end) {
        int bloecke = 0;
        int p = start;
        while (p <= end) {
            int blockStart = p;
            int wert = 0;
            while (p < end && ServerZeichen.istAsciiZiffer(text.charAt(p))) {
                wert = wert * 10 + (text.charAt(p) - '0');
                p++;
                if (p - blockStart > 3) {
                    return false;
                }
            }
            if (p == blockStart || wert > 255) {
                return false;
            }
            bloecke++;
            if (p == end) {
                return bloecke == 4;
            }
            if (text.charAt(p) != '.') {
                return false;
            }
            p++;
        }
        return false;
    }
}
