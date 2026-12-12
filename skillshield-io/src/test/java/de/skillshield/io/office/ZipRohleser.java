package de.skillshield.io.office;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Roher Leser fuer ZIP-Archive, nur fuer den Pruefstand (datei-import-stufe1 T-1, Selbstpruefung S-3): Er liest, ohne
 * etwas zu pruefen oder zu glauben, die Koepfe der Eintraege (lokal), die Eintraege des Verzeichnisses am Ende und die
 * Felder des Endsatzes und ermoeglicht so den Vergleich eines boesen Archivs mit der gueltigen Kontrolle. Er ist kein
 * Produktcode und wird an der Kontrolle gegen den JDK-Leser {@code ZipFile} geprueft. Mehrfache Namen werden mit
 * {@code #n} durchnummeriert. Alle Daten sind erfunden.
 */
public final class ZipRohleser {

    /** Die drei Sichten auf ein Archiv: lokale Koepfe, Verzeichnis, Endsatz. */
    public record Ansicht(Map<String, String> lokal, Map<String, String> verzeichnis, Map<String, Long> ende) {
    }

    private ZipRohleser() {
    }

    private static ByteBuffer puffer(byte[] b) {
        return ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
    }

    private static String eintrag(ByteBuffer p, int o, boolean verzeichnis) {
        int a = verzeichnis ? 8 : 6;
        long flags = p.getShort(o + a) & 0xFFFF;
        long methode = p.getShort(o + a + 2) & 0xFFFF;
        long crc = p.getInt(o + a + 8) & 0xFFFFFFFFL;
        long csize = p.getInt(o + a + 12) & 0xFFFFFFFFL;
        long usize = p.getInt(o + a + 16) & 0xFFFFFFFFL;
        long extra = p.getShort(o + a + 22) & 0xFFFF;
        return "f=" + flags + "|m=" + methode + "|c=" + csize + "|u=" + usize + "|crc=" + crc + "|x=" + extra;
    }

    private static String schluessel(Map<String, String> bisher, String name) {
        int n = 0;
        while (bisher.containsKey(name + "#" + n)) {
            n++;
        }
        return name + "#" + n;
    }

    /** Liest die Ansichten; {@code null}, wenn kein Endsatz zu finden ist (kein ZIP, abgeschnitten). */
    public static Ansicht lese(byte[] bytes) {
        ByteBuffer p = puffer(bytes);
        int eocd = -1;
        for (int i = bytes.length - 22; i >= 0; i--) {
            if (p.getInt(i) == 0x06054B50) {
                eocd = i;
                break;
            }
        }
        if (eocd < 0) {
            return null;
        }
        Map<String, Long> ende = new LinkedHashMap<>();
        ende.put("scheibe", (long) (p.getShort(eocd + 4) & 0xFFFF));
        ende.put("anzahl", (long) (p.getShort(eocd + 10) & 0xFFFF));
        ende.put("kommentarfeld", (long) (p.getShort(eocd + 20) & 0xFFFF));
        ende.put("rest", (long) (bytes.length - (eocd + 22)));
        ende.put("zip64", eocd >= 20 && p.getInt(eocd - 20) == 0x07064B50 ? 1L : 0L);
        long verzStart = p.getInt(eocd + 16) & 0xFFFFFFFFL;
        long verzGroesse = p.getInt(eocd + 12) & 0xFFFFFFFFL;
        Map<String, String> lokal = new LinkedHashMap<>();
        int pos = 0;
        while (pos + 30 <= bytes.length && p.getInt(pos) == 0x04034B50) {
            int nlen = p.getShort(pos + 26) & 0xFFFF;
            int elen = p.getShort(pos + 28) & 0xFFFF;
            long csize = p.getInt(pos + 18) & 0xFFFFFFFFL;
            if (pos + 30 + nlen > bytes.length) {
                break;
            }
            String name = new String(bytes, pos + 30, nlen, StandardCharsets.UTF_8);
            lokal.put(schluessel(lokal, name), eintrag(p, pos, false));
            long naechste = pos + 30L + nlen + elen + csize;
            if (naechste > bytes.length) {
                break;
            }
            pos = (int) naechste;
        }
        Map<String, String> verz = new LinkedHashMap<>();
        long o = verzStart;
        while (o + 46 <= bytes.length && o < verzStart + verzGroesse && p.getInt((int) o) == 0x02014B50) {
            int nlen = p.getShort((int) o + 28) & 0xFFFF;
            int elen = p.getShort((int) o + 30) & 0xFFFF;
            int clen = p.getShort((int) o + 32) & 0xFFFF;
            String name = new String(bytes, (int) o + 46, nlen, StandardCharsets.UTF_8);
            verz.put(schluessel(verz, name), eintrag(p, (int) o, true));
            o += 46L + nlen + elen + clen;
        }
        return new Ansicht(lokal, verz, ende);
    }

    private static String[] teile(String wert) {
        return wert.split("\\|");
    }

    private static void vergleiche(String sicht, Map<String, String> kontrolle, Map<String, String> fall,
            TreeSet<String> tokens) {
        TreeMap<String, String> alle = new TreeMap<>();
        kontrolle.keySet().forEach(k -> alle.put(k, ""));
        fall.keySet().forEach(k -> alle.put(k, ""));
        for (String k : alle.keySet()) {
            String a = kontrolle.get(k);
            String b = fall.get(k);
            if (a == null) {
                tokens.add(sicht + ":+" + k);
            } else if (b == null) {
                tokens.add(sicht + ":-" + k);
            } else if (!a.equals(b)) {
                String[] x = teile(a);
                String[] y = teile(b);
                for (int i = 0; i < x.length; i++) {
                    if (!x[i].equals(y[i])) {
                        tokens.add(sicht + ":~" + k + ":" + x[i].substring(0, x[i].indexOf('=')));
                    }
                }
            }
        }
    }

    /**
     * Die Abweichungen des Falls von der Kontrolle als sortierte Zeichen: {@code L:} lokale Koepfe, {@code C:}
     * Verzeichnis ({@code +} nur im Fall, {@code -} nur in der Kontrolle, {@code ~} Feld geaendert; Felder f = Flags,
     * m = Methode, c = gepackte Groesse, u = Groesse, crc, x = Laenge des Zusatzfelds), {@code E:} Feld des Endsatzes.
     */
    public static List<String> abweichungen(Ansicht kontrolle, Ansicht fall) {
        TreeSet<String> tokens = new TreeSet<>();
        vergleiche("L", kontrolle.lokal(), fall.lokal(), tokens);
        vergleiche("C", kontrolle.verzeichnis(), fall.verzeichnis(), tokens);
        for (Map.Entry<String, Long> e : kontrolle.ende().entrySet()) {
            if (!e.getValue().equals(fall.ende().get(e.getKey()))) {
                tokens.add("E:" + e.getKey());
            }
        }
        return new ArrayList<>(tokens);
    }
}
