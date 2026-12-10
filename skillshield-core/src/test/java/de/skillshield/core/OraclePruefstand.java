package de.skillshield.core;

import de.skillshield.core.model.Finding;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Pruefstand des Features oracle-passwortluecke (Plan D-12, T-1): Laden des Negativkorpus, Bewertung der Funde und
 * Siegel. Eingefroren ab Abnahme T-1; es sind nur Ergaenzungen erlaubt. Meldungen nennen Menge, Index, Fall-ID und
 * Zahlen, nie einen Text oder Wert.
 *
 * <p><b>Fehlalarm.</b> Ein Fund der Oracle-Regeln in einer Negativzeile: Typ {@code PASSWORT} oder ein Fund mit der
 * Quelle {@code jdbc-host} oder {@code jdbc-dienst}. Funde anderer Erkenner (Pfad, Datum, E-Mail) sind kein Fehlalarm
 * dieses Features; dass der alte und der neue Scan sie gleich liefern, prueft {@code OracleDifferenzTest}.
 *
 * <p><b>Bewertung eines Positivfalls</b> ({@link #bewerte}): {@code VERPASST}, wenn ein Zeichen des geschuetzten Teils
 * in keinem Fund liegt; {@code RICHTIG}, wenn jedes Zeichen in einem Fund der Oracle-Regel liegt (PASSWORT mit Quelle
 * {@code passwort-verbindung}, beim Host HOST mit Quelle {@code jdbc-host}); {@code FALSCHE_QUELLE}, wenn ein
 * Zeichen von einem PASSWORT-, HOST- oder DBDIENST-Fund einer anderen Quelle gedeckt ist; sonst {@code BESTAND}
 * (der Teil liegt ganz in Funden eines anderen Erkenners, zum Beispiel E-Mail bei Punkt im Ziel: V-2, G-6).
 */
final class OraclePruefstand {

    static final String KORPUS_PFAD = "/de/skillshield/core/oracle/negativkorpus.txt";
    static final String Q_PASSWORT = "passwort-verbindung";
    static final String Q_HOST = "jdbc-host";
    static final String Q_DIENST = "jdbc-dienst";

    /** Ergebnis der Bewertung eines Positivfalls. */
    enum Ergebnis { VERPASST, BESTAND, RICHTIG, FALSCHE_QUELLE }

    /** Zahlen einer Bewertung. */
    record Auswertung(int richtig, int bestand, int verpasst, int falscheQuelle, List<String> verpasstIds) {

        int summe() {
            return richtig + bestand + verpasst + falscheQuelle;
        }

        String kurz() {
            return "richtig=" + richtig + " bestand=" + bestand + " verpasst=" + verpasst + " falscheQuelle="
                    + falscheQuelle;
        }
    }

    private OraclePruefstand() {
    }

    // ------------------------------------------------------------------ Korpus

    /** Der Negativkorpus nach Gruppen (a bis h), Platzhalter {AT} und {P} sind ersetzt. */
    static Map<String, List<String>> negativ() {
        String text = korpusText();
        Map<String, List<String>> gruppen = new LinkedHashMap<>();
        List<String> aktuell = null;
        for (String zeile : text.split("\n", -1)) {
            if (zeile.startsWith("# Gruppe: ")) {
                aktuell = new ArrayList<>();
                gruppen.put(zeile.substring("# Gruppe: ".length()), aktuell);
            } else if (zeile.isEmpty() || zeile.startsWith("#")) {
                continue;
            } else {
                if (aktuell == null) {
                    throw new IllegalStateException("Zeile vor der ersten Gruppe");
                }
                aktuell.add(zeile.replace("{AT}", SynthetischeServer.AT).replace("{P}",
                        SynthetischeGeheimnisse.P_ORACLE));
            }
        }
        return gruppen;
    }

    /** Alle Zeilen des Negativkorpus in der Reihenfolge der Datei. */
    static List<String> negativSaetze() {
        List<String> alle = new ArrayList<>();
        negativ().values().forEach(alle::addAll);
        return alle;
    }

    /** Der rohe Text der Korpusdatei (strikt UTF-8 ohne BOM, LF). */
    static String korpusText() {
        try (InputStream in = OraclePruefstand.class.getResourceAsStream(KORPUS_PFAD)) {
            if (in == null) {
                throw new IllegalStateException("Korpusdatei fehlt");
            }
            return SynthetischeGeheimnisse.dekodiere(in.readAllBytes(), "negativkorpus.txt");
        } catch (IOException e) {
            throw new IllegalStateException("Korpusdatei nicht lesbar");
        }
    }

    // ------------------------------------------------------------------ Bewertung

    /** {@code true}, wenn der Fund ein Fund der Oracle-Regeln ist (Klassenbeschreibung, Fehlalarm). */
    static boolean istOracleFund(Finding f) {
        return "PASSWORT".equals(f.type().name()) || Q_HOST.equals(f.source()) || Q_DIENST.equals(f.source());
    }

    /** Die Indizes der Zeilen mit mindestens einem Fund der Oracle-Regeln (Fehlalarme) als Meldungen ohne Text. */
    static List<String> fehlalarme(String menge, List<String> texte, Function<String, List<Finding>> scan) {
        List<String> meldungen = new ArrayList<>();
        for (int i = 0; i < texte.size(); i++) {
            for (Finding f : scan.apply(texte.get(i))) {
                if (istOracleFund(f)) {
                    meldungen.add(menge + "#" + i + ": " + f.type().name() + "[" + f.start() + "," + f.end() + ")"
                            + f.source());
                }
            }
        }
        return meldungen;
    }

    /**
     * Bewertet den geschuetzten Bereich [von, bis) einer Zeile.
     *
     * @param passwort {@code true}, wenn der Bereich ein Passwort ist (sonst ein Host)
     */
    static Ergebnis bewerte(int von, int bis, boolean passwort, List<Finding> funde) {
        boolean alleRichtig = true;
        boolean falscheQuelle = false;
        for (int i = von; i < bis; i++) {
            boolean gedeckt = false;
            boolean richtig = false;
            for (Finding f : funde) {
                if (f.start() <= i && i < f.end()) {
                    gedeckt = true;
                    boolean korrekt = passwort
                            ? "PASSWORT".equals(f.type().name()) && Q_PASSWORT.equals(f.source())
                            : "HOST".equals(f.type().name()) && Q_HOST.equals(f.source());
                    if (korrekt) {
                        richtig = true;
                    } else if (istOracleTyp(f)) {
                        falscheQuelle = true;
                    }
                }
            }
            if (!gedeckt) {
                return Ergebnis.VERPASST;
            }
            alleRichtig &= richtig;
        }
        if (alleRichtig) {
            return Ergebnis.RICHTIG;
        }
        return falscheQuelle ? Ergebnis.FALSCHE_QUELLE : Ergebnis.BESTAND;
    }

    private static boolean istOracleTyp(Finding f) {
        String t = f.type().name();
        return "PASSWORT".equals(t) || "HOST".equals(t) || "DBDIENST".equals(t);
    }

    /** Bewertet alle Faelle des Positivkorpus mit der Scanfunktion. */
    static Auswertung bewertePositiv(List<OraclePositivKorpus.Fall> faelle, Function<String, List<Finding>> scan) {
        int[] n = new int[4];
        List<String> verpasst = new ArrayList<>();
        for (OraclePositivKorpus.Fall f : faelle) {
            int von = f.text().indexOf(f.schutz());
            Ergebnis e = bewerte(von, von + f.schutz().length(), f.istPasswort(), scan.apply(f.text()));
            n[e.ordinal()]++;
            if (e == Ergebnis.VERPASST) {
                verpasst.add(f.id());
            }
        }
        return new Auswertung(n[Ergebnis.RICHTIG.ordinal()], n[Ergebnis.BESTAND.ordinal()],
                n[Ergebnis.VERPASST.ordinal()], n[Ergebnis.FALSCHE_QUELLE.ordinal()], verpasst);
    }

    /**
     * Bewertet die Positivzeilen des Generators (k = 0 bis 8) und gibt zurueck, wie viele Zeilen es sind; die
     * Negativzeilen und die Zeilen mit k = 9 zaehlen nicht ({@link #fehlalarmeGenerator}).
     */
    static Auswertung bewerteGenerator(List<OracleGenerator.Text> texte, Function<String, List<Finding>> scan) {
        int[] n = new int[4];
        List<String> verpasst = new ArrayList<>();
        for (int i = 0; i < texte.size(); i++) {
            OracleGenerator.Text t = texte.get(i);
            if (!t.positiv()) {
                continue;
            }
            Ergebnis e = bewerte(t.schutzStart(), t.schutzEnde(), true, scan.apply(t.text()));
            n[e.ordinal()]++;
            if (e == Ergebnis.VERPASST && verpasst.size() < 20) {
                verpasst.add("gen#" + i);
            }
        }
        return new Auswertung(n[Ergebnis.RICHTIG.ordinal()], n[Ergebnis.BESTAND.ordinal()],
                n[Ergebnis.VERPASST.ordinal()], n[Ergebnis.FALSCHE_QUELLE.ordinal()], verpasst);
    }

    /** Fehlalarme in den Negativzeilen und den Zeilen mit k = 9 des Generators. */
    static List<String> fehlalarmeGenerator(List<OracleGenerator.Text> texte, Function<String, List<Finding>> scan) {
        List<String> meldungen = new ArrayList<>();
        for (int i = 0; i < texte.size(); i++) {
            OracleGenerator.Text t = texte.get(i);
            if (t.positiv()) {
                continue;
            }
            for (Finding f : scan.apply(t.text())) {
                if (istOracleFund(f)) {
                    meldungen.add("gen#" + i + ": " + f.type().name() + "[" + f.start() + "," + f.end() + ")"
                            + f.source());
                    if (meldungen.size() >= 50) {
                        return meldungen;
                    }
                }
            }
        }
        return meldungen;
    }

    // ------------------------------------------------------------------ Hilfen

    /**
     * Ein einfaches Mass fuer "Zeile hat drei oder mehr Optionen oder eine Anfuehrung": mindestens drei Woerter mit
     * {@code -} am Anfang oder ein {@code "} oder {@code '} unmittelbar vor einem ASCII-Buchstaben. Anders als
     * {@code OracleStand.betroffen} braucht es keinen Anker; es misst, ob die Zeile die Form der Luecke traegt.
     */
    static boolean aehnlichBetroffen(String zeile) {
        int optionen = 0;
        for (String w : zeile.split("[ \t]+")) {
            if (w.startsWith("-") && w.length() > 1) {
                optionen++;
            }
        }
        if (optionen >= 3) {
            return true;
        }
        for (int i = 0; i + 1 < zeile.length(); i++) {
            char c = zeile.charAt(i);
            char d = zeile.charAt(i + 1);
            if ((c == '"' || c == '\'') && ((d >= 'a' && d <= 'z') || (d >= 'A' && d <= 'Z'))) {
                return true;
            }
        }
        return false;
    }

    /** SHA-256 des Textes (UTF-8), die ersten acht Hexziffern; das Siegel der eingefrorenen Pruefstaende. */
    static String siegel(String text) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(8);
            for (int i = 0; i < 4; i++) {
                sb.append(String.format("%02x", hash[i] & 0xFF));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 fehlt");
        }
    }

    /** Siegel ueber alle Texte, getrennt durch das Zeichen 1. */
    static String siegelUeberTexte(List<String> texte) {
        return siegel(String.join(String.valueOf((char) 1), texte));
    }

    /** Die Texte der Generatorzeilen. */
    static List<String> texte(List<OracleGenerator.Text> zeilen) {
        List<String> liste = new ArrayList<>(zeilen.size());
        for (OracleGenerator.Text t : zeilen) {
            liste.add(t.text());
        }
        return liste;
    }
}
