package de.skillshield.core.profil;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Gemeinsame Hilfen der Tests der Profilpruefung (profil-grundlage T-3). Alle Namen und Werte sind erfunden. Die
 * Marke {@link #MARKE} steht nur in Testcode: Sie wird in fehlerhafte Zeilen gesetzt, um zu pruefen, dass kein
 * Zeileninhalt in Meldungen, {@code toString()} oder Ausnahmen gelangt. Sonderzeichen entstehen ueber Codepoints,
 * nicht ueber Escape-Folgen.
 */
final class ProfilLeserHilfen {

    /** Die Marke, die kein Ergebnis und keine Meldung enthalten darf. */
    static final String MARKE = "ProfilMarke7Q";

    /** Eine feste, erfundene Pruefsumme (64 Hexzeichen). */
    static final String PRUEFSUMME = "ab".repeat(32);

    /** Kopf einer gueltigen Datei (zwei Zeilen). */
    static final String KOPF = "profil-version = 1\nprofil-name = Beispiel-KV\n";

    private ProfilLeserHilfen() {
    }

    static String zeichen(int codepoint) {
        return new String(Character.toChars(codepoint));
    }

    static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    static ProfilZustand lesen(String text) {
        return ProfilLeser.lesen(utf8(text), PRUEFSUMME);
    }

    static ProfilZustand lesen(byte[] daten) {
        return ProfilLeser.lesen(daten, PRUEFSUMME);
    }

    /** Die Zeilen, getrennt und beendet durch LF. */
    static String zeilen(String... zeilen) {
        return String.join("\n", zeilen) + "\n";
    }

    /** Kopf und danach die Zeilen. */
    static String datei(String... zeilen) {
        return KOPF + zeilen(zeilen);
    }

    /** Die Fehler als {@code zeile:ART}. */
    static List<String> fehlerListe(ProfilZustand z) {
        List<String> liste = new ArrayList<>();
        for (ProfilFehler f : z.fehler()) {
            liste.add(f.zeile() + ":" + f.art().name());
        }
        return liste;
    }

    /** Die Fehler einer Datei als {@code zeile:ART}. */
    static List<String> fehler(String text) {
        return fehlerListe(lesen(text));
    }

    /** Die Bytes mehrerer Teile hintereinander. */
    static byte[] bytes(byte[]... teile) {
        ByteArrayOutputStream aus = new ByteArrayOutputStream();
        for (byte[] t : teile) {
            aus.write(t, 0, t.length);
        }
        return aus.toByteArray();
    }

    static byte[] bytes(int... werte) {
        byte[] b = new byte[werte.length];
        for (int i = 0; i < werte.length; i++) {
            b[i] = (byte) werte[i];
        }
        return b;
    }

    /** Eine Testressource unter {@code de/skillshield/core/profil/} (Profil A, Profil B). */
    static byte[] ressource(String name) {
        try (InputStream in = ProfilLeserHilfen.class.getResourceAsStream("/de/skillshield/core/profil/" + name)) {
            if (in == null) {
                throw new IllegalStateException("Ressource fehlt: " + name);
            }
            return in.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException("Ressource nicht lesbar: " + name);
        }
    }

    /** Vergleicht ohne Inhalt in der Fehlermeldung: bei Abweichung erscheint nur die Fall-ID. */
    static void gleich(Object erwartet, Object ist, String fallId) {
        assertTrue(erwartet.equals(ist), fallId);
    }

    /** Ob der Text die Marke enthaelt. */
    static boolean enthaeltMarke(String text) {
        return text != null && text.contains(MARKE);
    }

    /** Fuellt eine Datei mit Kommentar- und Leerzeilen auf genau die gewuenschte Byte-Zahl auf. */
    static byte[] aufGroesse(String basis, int bytes) {
        byte[] b = utf8(basis);
        if (b.length > bytes) {
            throw new IllegalArgumentException("Basis zu gross");
        }
        StringBuilder s = new StringBuilder(basis);
        int rest = bytes - b.length;
        while (rest > 0) {
            int laenge = Math.min(rest, 100);
            if (laenge == 1) {
                s.append('\n');
            } else {
                s.append('#').append("x".repeat(laenge - 2)).append('\n');
            }
            rest -= laenge;
        }
        return utf8(s.toString());
    }

    /** Alle Texte einer Ausnahme (Meldung, toString, Ursachen, Unterdrueckte). */
    static List<String> ausnahmeTexte(Throwable t) {
        List<String> texte = new ArrayList<>();
        List<Throwable> offen = new ArrayList<>();
        offen.add(t);
        for (int i = 0; i < offen.size() && i < 50; i++) {
            Throwable x = offen.get(i);
            texte.add(x.getMessage());
            texte.add(x.toString());
            if (x.getCause() != null) {
                offen.add(x.getCause());
            }
            offen.addAll(List.of(x.getSuppressed()));
        }
        return texte;
    }
}
