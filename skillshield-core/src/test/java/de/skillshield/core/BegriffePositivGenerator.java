package de.skillshield.core;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.profil.EigeneBegriffeTestdaten;
import de.skillshield.core.profil.EigeneBegriffeTestdaten.Art;
import de.skillshield.core.profil.EigeneBegriffeTestdaten.Eintrag;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Positiv-Generator des Features eigene-begriffe (Plan Kapitel 7.3, T-2; Anforderung AK-46): 100 000 gueltige
 * Begriffe mit festem Seed, je ein Satz mit genau einem Fund ueber das Wort. Zehn Kategorien reihum: Silbenwort,
 * Bindestrich, Unterstrich, Ziffern, Umlaute, Grossschreibung im Text, Kleinschreibung im Text, gemischte
 * Schreibweise, lange Woerter (bis 60 Zeichen) und Woerter aus Zeichen ausserhalb der Grundebene. Die Woerter
 * bestehen aus Silben mit Konsonanten, die keine Hexziffern sind, und Vokalen; sie sind erfunden und werden vom
 * Standard-Erkenner nicht als Kennung oder Token gelesen (das belegt der Test, ein Fall, den der Bestand schon deckt,
 * ist eine Abweichung und wird gezaehlt). Je 500 Faelle bilden eine Gruppe, die als ein Eintrag (Inhalt) gemerkt wird;
 * innerhalb einer Gruppe sind die Woerter ohne Gross- und Kleinschreibung eindeutig, sechs Arten
 * ({@code PROGRAMM}, {@code HOST}, {@code KONTO}, {@code PROJEKT}, {@code BEGRIFF}, {@code ROLLE}) gehen reihum.
 * Ab Abnahme von T-2 eingefroren (Plan, Kapitel 6.2): Seed, Silben und Rahmensaetze bleiben.
 *
 * <p>{@code toString()} der Typen nennt keinen Inhalt.
 */
public final class BegriffePositivGenerator {

    public static final long SEED = 20261206L;
    public static final int ANZAHL = 100_000;
    /** Zahl der Begriffe je Gruppe (je ein Eintrag); der Eintrag fasst hoechstens 500 Begriffe. */
    public static final int GRUPPE = 500;

    public static final String SILBE = "SILBE";
    public static final String BINDESTRICH = "BINDESTRICH";
    public static final String UNTERSTRICH = "UNTERSTRICH";
    public static final String ZIFFER = "ZIFFER";
    public static final String UMLAUT = "UMLAUT";
    public static final String GROSS = "GROSS";
    public static final String KLEIN = "KLEIN";
    public static final String MISCH = "MISCH";
    public static final String LANG = "LANG";
    public static final String ERSATZPAAR = "ERSATZPAAR";

    /** Die Kategorien in der Reihenfolge der Verteilung (Index = laufende Nummer modulo 10). */
    public static final List<String> KATEGORIEN = List.of(SILBE, BINDESTRICH, UNTERSTRICH, ZIFFER, UMLAUT, GROSS,
            KLEIN, MISCH, LANG, ERSATZPAAR);

    /**
     * Ein Fall: der Begriff mit Art, der Satz, der erwartete Fund und die Kategorie.
     */
    public record Fall(Eintrag begriff, String text, Finding erwartet, String kategorie) {
        @Override
        public String toString() {
            return "Fall";
        }
    }

    /**
     * Ergebnis eines Laufs.
     *
     * @param faelle      alle Faelle
     * @param jeKategorie Zahl der Faelle je Kategorie in der Reihenfolge von {@link #KATEGORIEN}
     */
    public record Lauf(List<Fall> faelle, int[] jeKategorie) {

        /** Die kanonischen Bytes des Eintrags der Gruppe {@code g} (Faelle {@code g*500} bis {@code g*500+499}). */
        public byte[] gruppenInhalt(int g) {
            int von = g * GRUPPE;
            int bis = Math.min(faelle.size(), von + GRUPPE);
            List<Eintrag> liste = new ArrayList<>(bis - von);
            for (int i = von; i < bis; i++) {
                liste.add(faelle.get(i).begriff());
            }
            return EigeneBegriffeTestdaten.inhalt(liste);
        }

        /** Zahl der Gruppen. */
        public int gruppen() {
            return (faelle.size() + GRUPPE - 1) / GRUPPE;
        }

        @Override
        public String toString() {
            return "Lauf";
        }
    }

    private static final String[] KONSONANTEN = {"g", "h", "j", "k", "l", "m", "n", "p", "q", "r", "s", "t", "v", "w",
        "x", "z"};
    private static final String[] VOKALE = {"a", "e", "i", "o", "u"};
    private static final Art[] ARTEN = {EigeneBegriffeTestdaten.PROGRAMM, EigeneBegriffeTestdaten.HOST,
        EigeneBegriffeTestdaten.KONTO, EigeneBegriffeTestdaten.PROJEKT, EigeneBegriffeTestdaten.BEGRIFF,
        EigeneBegriffeTestdaten.ROLLE};

    /** Rahmensaetze: {@code %s} steht fuer das Wort; kein Rahmensatz enthaelt eines der erzeugten Woerter. */
    private static final List<String> RAHMEN = List.of(
            "Im Ticket steht: %s", "Bitte pruefe %s noch einmal.", "Nach dem Neustart wurde %s gemeldet.",
            "Laut Wiki gilt: %s.", "Der Fehler betrifft %s im Testsystem.", "Siehe auch %s in der Doku.",
            "Das Team nennt %s als Ursache.", "Zeile eins\n%s\nZeile drei", "%s", "Hinweis:\t%s",
            "Der Dienst meldet %s.", "Die Anfrage enthielt %s zweimal.", "Im Protokoll fehlt jeder Bezug auf %s.",
            "Rueckfrage zum Thema %s an den Fachbereich.", "Betreff: %s",
            "Die Aenderung betrifft ausdruecklich %s und sonst nichts.", "Gemeldet von der Hotline: %s.",
            "Der Kollege fragt nach %s, dann nach Hilfe.", "In der Doku steht zu %s ein langer Absatz.",
            "Vermerk: %s", "Unter %s liegt die Beschreibung.", "Wir haben %s beobachtet und danach neu gestartet.");

    private static final List<String[]> UMRANDUNGEN = List.of(new String[] {"", ""}, new String[] {"(", ")"},
            new String[] {Character.toString(0x201E), Character.toString(0x201C)}, new String[] {"", ","},
            new String[] {"", ":"},
            new String[] {"'", "'"}, new String[] {"[", "]"}, new String[] {"-", "-"});

    private BegriffePositivGenerator() {
    }

    /** Erzeugt {@link #ANZAHL} Faelle mit dem festen Seed. */
    public static Lauf lauf() {
        return lauf(SEED, ANZAHL);
    }

    /** Erzeugt {@code anzahl} Faelle; ein kleinerer Lauf ist ein Praefix des vollen Laufs. */
    public static Lauf lauf(long seed, int anzahl) {
        Random r = new Random(seed);
        List<Fall> faelle = new ArrayList<>(anzahl);
        int[] je = new int[KATEGORIEN.size()];
        Set<String> gruppe = new HashSet<>();
        for (int i = 0; i < anzahl; i++) {
            if (i % GRUPPE == 0) {
                gruppe.clear();
            }
            int k = i % KATEGORIEN.size();
            je[k]++;
            String wort;
            do {
                wort = wort(r, KATEGORIEN.get(k));
            } while (!gruppe.add(falte(wort)));
            String flaeche = flaeche(r, KATEGORIEN.get(k), wort);
            Art art = ARTEN[i % ARTEN.length];
            String rahmen = RAHMEN.get(r.nextInt(RAHMEN.size()));
            String[] um = UMRANDUNGEN.get(r.nextInt(UMRANDUNGEN.size()));
            String eingesetzt = um[0] + flaeche + um[1];
            String text = rahmen.replace("%s", eingesetzt);
            int start = rahmen.indexOf("%s") + um[0].length();
            Finding erwartet = new Finding(new FindingType(art.typ()), flaeche, start, start + flaeche.length(),
                    BegriffePruefstand.SICHER, BegriffePruefstand.QUELLE);
            faelle.add(new Fall(new Eintrag(wort, art), text, erwartet, KATEGORIEN.get(k)));
        }
        return new Lauf(List.copyOf(faelle), je);
    }

    /** Faltung je Codepoint (wie in der Referenz). */
    private static String falte(String s) {
        return BegriffePruefstand.Referenz.falte(s);
    }

    private static String silben(Random r, int n) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n; i++) {
            b.append(KONSONANTEN[r.nextInt(KONSONANTEN.length)]).append(VOKALE[r.nextInt(VOKALE.length)]);
        }
        return b.toString();
    }

    private static String gross(String s) {
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static String wort(Random r, String kategorie) {
        switch (kategorie) {
            case BINDESTRICH:
                return gross(silben(r, 2 + r.nextInt(2))) + "-" + silben(r, 2 + r.nextInt(2))
                        + (r.nextBoolean() ? "-" + silben(r, 1 + r.nextInt(2)) : "");
            case UNTERSTRICH:
                return silben(r, 2 + r.nextInt(2)) + "_" + silben(r, 2 + r.nextInt(2))
                        + (r.nextBoolean() ? "_" + silben(r, 1 + r.nextInt(2)) : "");
            case ZIFFER:
                return gross(silben(r, 3 + r.nextInt(2))) + (1 + r.nextInt(999));
            case UMLAUT: {
                String s = silben(r, 3 + r.nextInt(2));
                String[] umlaute = {Character.toString(0xE4), Character.toString(0xF6), Character.toString(0xFC),
                    Character.toString(0xDF)};
                int pos = 1 + r.nextInt(s.length() - 1);
                return gross(s.substring(0, pos) + umlaute[r.nextInt(umlaute.length)] + s.substring(pos));
            }
            case LANG: {
                StringBuilder b = new StringBuilder();
                int anzahl = 12 + r.nextInt(14);
                for (int i = 0; i < anzahl; i++) {
                    if (i > 0 && i % 7 == 0) {
                        b.append('-');
                    }
                    b.append(silben(r, 1));
                }
                return gross(b.toString());
            }
            case ERSATZPAAR: {
                StringBuilder b = new StringBuilder();
                int n = 3 + r.nextInt(3);
                for (int i = 0; i < n; i++) {
                    b.appendCodePoint(0x10400 + r.nextInt(0x28));
                }
                return b.toString();
            }
            default:
                return gross(silben(r, 3 + r.nextInt(3)));
        }
    }

    /** Die Schreibweise im Text: je Codepoint gross, klein oder gemischt, nur wenn die Faltung gleich bleibt. */
    private static String flaeche(Random r, String kategorie, String wort) {
        switch (kategorie) {
            case GROSS:
                return umsetzen(wort, 1, r);
            case KLEIN:
                return umsetzen(wort, 0, r);
            case MISCH:
                return umsetzen(wort, 2, r);
            case ERSATZPAAR:
                return umsetzen(wort, r.nextBoolean() ? 0 : 2, r);
            default:
                return wort;
        }
    }

    private static String umsetzen(String wort, int modus, Random r) {
        StringBuilder b = new StringBuilder();
        wort.codePoints().forEach(cp -> {
            int neu = switch (modus) {
                case 1 -> Character.toUpperCase(cp);
                case 0 -> Character.toLowerCase(cp);
                default -> r.nextBoolean() ? Character.toUpperCase(cp) : Character.toLowerCase(cp);
            };
            // nur wenn die Faltung gleich bleibt (zum Beispiel nicht beim Eszett)
            b.appendCodePoint(Character.toLowerCase(neu) == Character.toLowerCase(cp) ? neu : cp);
        });
        return b.toString();
    }
}
