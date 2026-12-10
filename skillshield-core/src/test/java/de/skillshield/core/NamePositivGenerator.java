package de.skillshield.core;

import de.skillshield.core.NamePositivKorpus.Bau;
import de.skillshield.core.NamePositivKorpus.Erwartung;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Positiv-Generator (Plan personennamen-erkennung, Kapitel 7.3, T-2; Anforderung AK-23): 100 000 gueltige Texte mit
 * genau einem erwarteten Fund ueber die ganze Namensfolge. Namen stammen ausschliesslich aus den Methoden von
 * {@link SynthetischeNamen} (Zufall mit dem uebergebenen {@link Random}); Ausloeser aus den Listen von D-4 bis D-7
 * (die Listen des {@link NamePositivKorpus}).
 *
 * <p>Neun Arten: (0) Anrede mit Nachname, (1) Anrede mit Titeln, (2) Kollege, (3) Anrede mit Namensfolge in allen
 * Formen von D-8, (4) Rollenwort mit allen Schreibweisen und Namensformen, auch der Komma-Form, (5) "von" und "im
 * Auftrag", (6) Verabschiedung mit dem Namen in der Folgezeile (mit und ohne Leerzeile, LF, CR LF und CR), (7)
 * Verabschiedung mit dem Namen auf derselben Zeile, (8) Begruessung.
 *
 * <p><b>Rahmen.</b> Damit der erwartete Bereich stimmt, folgt auf den Namen immer ein Satzzeichen, das Zeilenende
 * oder ein kleingeschriebenes Wort; ein grossgeschriebenes Wort direkt dahinter misst nur der Ticket-Korpus. Vor einem
 * Ausloeser steht kein weiterer Ausloeser (der Rahmen kommt aus fester Liste und aus der Wortliste, die keine
 * Ausloeserwoerter enthaelt). Ausloeser am Zeilenanfang (Verabschiedung, Begruessung) stehen am Anfang des Textes oder
 * hinter einer Zeile aus der Wortliste.
 *
 * <p>Der Lauf ist deterministisch (fester Seed); ein kurzer Lauf ist Praefix des laengeren. Eingefroren ab Abnahme T-2
 * samt Seed, Listen und Reihenfolge der Zufallsaufrufe (das Siegel in {@code NameGeneratorTest} sichert das).
 */
final class NamePositivGenerator {

    static final long SEED = 20261223L;

    /** Zahl der Texte (AK-23). */
    static final int ANZAHL = 100_000;

    /** Zahl der ersten Texte, ueber die das kurze Siegel gebildet wird. */
    static final int SIEGEL_ANZAHL = 1000;

    /** Die neun Arten. */
    static final int A_ANREDE = 0;
    static final int A_ANREDE_TITEL = 1;
    static final int A_KOLLEGE = 2;
    static final int A_ANREDE_FOLGE = 3;
    static final int A_ROLLE = 4;
    static final int A_VON = 5;
    static final int A_SIGNATUR_ZEILE = 6;
    static final int A_SIGNATUR_GLEICH = 7;
    static final int A_GRUSS = 8;
    static final int ARTEN = 9;

    /** Ein erzeugter Text mit der Erwartung und der Art. */
    record Text(String text, List<Erwartung> funde, int art) {

        /** Nur Art, Zahl der Funde und Laenge, nie der Text (Plan Kapitel 6). */
        @Override
        public String toString() {
            return "Text[art=" + art + ", funde=" + funde.size() + ", laenge=" + text.length() + "]";
        }
    }

    /** Ein Lauf mit der Zahl der Texte je Art. */
    record Lauf(List<Text> texte, int[] jeArt) {

        /** Nur Zahlen, nie ein Text. */
        @Override
        public String toString() {
            return "Lauf[texte=" + texte.size() + "]";
        }
    }

    private static final List<String> ANREDEN = List.of("Herr", "Herrn", "Hr.", "Frau", "Fr.", "Dr.", "Prof.");
    private static final List<String> TITEL = List.of("Dr.", "Prof.", "med.");
    private static final List<String> KOLLEGEN = List.of("Kollege", "Kollegin");
    private static final List<String> TRENNER_ROLLE = List.of(": ", ": ", ": ", " : ", " = ", "=", ":\t", ":", ":  ");
    private static final List<String> UMBRUECHE = List.of("\n", "\n", "\r\n", "\r");

    /** Rahmen vor dem Ausloeser (kein Ausloeser darin). */
    private static final List<String> VOR = List.of("", "", "", "Bitte ", "Danke an ", "Ticket von ", "Betreff: ",
            "Hinweis: ", "Netzwerk ", "Zeile 1: ", "Siehe auch ", "(", "\"");

    /** Rahmen nach dem Namen: Satzzeichen, Zeilenende oder kleingeschriebenes Wort. */
    private static final List<String> NACH = List.of("", ".", ",", ";", " hat angerufen.", " ist erreichbar", ")",
            "\n", "\r\nweiter im Text", " und weiter", "!", "\"", " (Test)");

    /** Rahmen nach dem Namen am Zeilenende (Verabschiedung). */
    private static final List<String> NACH_ZEILE = List.of("", "", ".", ",", "  ", " \t");

    /** Folgezeilen hinter einer Verabschiedung (kleingeschrieben oder leer). */
    private static final List<String> NACHTEXT = List.of("", "", "\nund weiter im Text.", "\n\nnach der Leerzeile",
            "\r\nnoch ein Satz");

    private NamePositivGenerator() {
    }

    // ------------------------------------------------------------------ Zufallsbausteine

    private static <T> T wahl(List<T> liste, Random r) {
        return liste.get(r.nextInt(liste.size()));
    }

    /** Eine Namensfolge in einer der Formen von D-8 (nur ein Fund, ohne Titel); Reihenfolge der Aufrufe fest. */
    private static String name(Random r) {
        switch (r.nextInt(12)) {
            case 0:
                return SynthetischeNamen.vorname(r);
            case 1:
            case 2:
            case 3:
                return SynthetischeNamen.nachname(r);
            case 4:
            case 5:
                return SynthetischeNamen.folge(r);
            case 6:
                return SynthetischeNamen.folgeMitPartikel(r);
            case 7:
                return SynthetischeNamen.folgeMitInitiale(r);
            case 8:
                return SynthetischeNamen.doppelname(r);
            case 9:
                return SynthetischeNamen.apostrophname(r).replace('\'', r.nextBoolean() ? '\'' : (char) 0x2019);
            case 10:
                return SynthetischeNamen.genitiv(SynthetischeNamen.nachname(r));
            default:
                return SynthetischeNamen.vorname(r) + " " + SynthetischeNamen.doppelname(r);
        }
    }

    private static String umbruch(Random r) {
        return wahl(UMBRUECHE, r);
    }

    private static String vor(Random r) {
        return wahl(VOR, r);
    }

    /** Schreibweise: klein, gross am Anfang oder ganz gross (Ausloeser werden ohne Gross-/Kleinschreibung gelesen). */
    private static String schreibweise(String s, Random r) {
        switch (r.nextInt(6)) {
            case 0:
                return s.toLowerCase(java.util.Locale.ROOT);
            case 1:
                // Grosses Eszett wird beim Grossschreiben zu SS und ist dann ein anderes Wort: so nicht
                return s.indexOf((char) 0xDF) >= 0 ? s : s.toUpperCase(java.util.Locale.ROOT);
            default:
                return s;
        }
    }

    private static Text text(int art, Bau bau) {
        return new Text(bau.text(), bau.funde(), art);
    }

    // ------------------------------------------------------------------ der Lauf

    /** Der volle Lauf mit {@link #SEED} und {@link #ANZAHL} Texten. */
    static Lauf lauf() {
        return lauf(SEED, ANZAHL);
    }

    /** Ein Lauf mit {@code anzahl} Texten; ein kurzer Lauf ist Praefix des laengeren. */
    static Lauf lauf(long seed, int anzahl) {
        Random r = new Random(seed);
        List<Text> texte = new ArrayList<>(anzahl);
        int[] jeArt = new int[ARTEN];
        for (int i = 0; i < anzahl; i++) {
            int art = r.nextInt(ARTEN);
            texte.add(erzeuge(art, r));
            jeArt[art]++;
        }
        return new Lauf(List.copyOf(texte), jeArt);
    }

    private static Text erzeuge(int art, Random r) {
        switch (art) {
            case A_ANREDE:
                return text(art, new Bau().teile(vor(r), schreibweise(wahl(ANREDEN, r), r) + " ",
                        NamePositivKorpus.anrede(SynthetischeNamen.nachname(r)), wahl(NACH, r)));
            case A_ANREDE_TITEL:
                return anredeTitel(r);
            case A_KOLLEGE:
                return text(art, new Bau().teile(vor(r), schreibweise(wahl(KOLLEGEN, r), r) + " ",
                        NamePositivKorpus.kollege(name(r)), wahl(NACH, r)));
            case A_ANREDE_FOLGE:
                return text(art, new Bau().teile(vor(r), wahl(ANREDEN, r) + " ",
                        NamePositivKorpus.anrede(name(r)), wahl(NACH, r)));
            case A_ROLLE:
                return rolle(r);
            case A_VON:
                return text(art, new Bau().teile(vor(r), schreibweise(wahl(NamePositivKorpus.VON_FORMEN, r), r)
                        + " ", NamePositivKorpus.von(name(r)), wahl(NACH, r)));
            case A_SIGNATUR_ZEILE:
                return signaturZeile(r);
            case A_SIGNATUR_GLEICH:
                return signaturGleich(r);
            default:
                return gruss(r);
        }
    }

    private static Text anredeTitel(Random r) {
        StringBuilder titel = new StringBuilder();
        int n = 1 + r.nextInt(3);
        for (int i = 0; i < n; i++) {
            titel.append(wahl(TITEL, r)).append(' ');
        }
        String anrede = wahl(List.of("Herr", "Herrn", "Frau", "Hr.", "Fr."), r);
        return text(A_ANREDE_TITEL, new Bau().teile(vor(r), anrede + " " + titel,
                NamePositivKorpus.anrede(name(r)), wahl(NACH, r)));
    }

    private static Text rolle(Random r) {
        String wort = schreibweise(wahl(NamePositivKorpus.ROLLENWOERTER, r), r);
        String trenner = wahl(TRENNER_ROLLE, r);
        boolean komma = r.nextInt(5) == 0;
        String wert = komma ? SynthetischeNamen.nachname(r) + ", " + SynthetischeNamen.vorname(r) : name(r);
        return text(A_ROLLE, new Bau().teile(vor(r), wort + trenner, NamePositivKorpus.rolle(wert), wahl(NACH, r)));
    }

    private static String formel(Random r) {
        return schreibweise(NamePruefstand.u(wahl(NamePositivKorpus.VERABSCHIEDUNGEN, r)), r);
    }

    private static Text signaturZeile(Random r) {
        String zeilenvor = r.nextBoolean() ? "" : "Hinweis zum Ticket." + umbruch(r);
        String fuehrend = r.nextInt(4) == 0 ? "  " : "";
        String komma = r.nextInt(4) == 0 ? "," : "";
        String ende = umbruch(r);
        String leerzeile = r.nextInt(3) == 0 ? umbruch(r) : "";
        String namenszeileVor = r.nextInt(4) == 0 ? " \t" : "";
        return text(A_SIGNATUR_ZEILE, new Bau().teile(zeilenvor, fuehrend + formel(r) + komma + ende + leerzeile
                + namenszeileVor, NamePositivKorpus.signatur(name(r)), wahl(NACH_ZEILE, r), wahl(NACHTEXT, r)));
    }

    private static Text signaturGleich(Random r) {
        String zeilenvor = r.nextBoolean() ? "" : "Hinweis zum Ticket." + umbruch(r);
        String fuehrend = r.nextInt(4) == 0 ? "  " : "";
        String trenner = r.nextBoolean() ? " " : ", ";
        return text(A_SIGNATUR_GLEICH, new Bau().teile(zeilenvor, fuehrend + formel(r) + trenner,
                NamePositivKorpus.signatur(name(r)), wahl(NACH_ZEILE, r), wahl(NACHTEXT, r)));
    }

    private static Text gruss(Random r) {
        String zeilenvor = r.nextBoolean() ? "" : "Hinweis zum Ticket." + umbruch(r);
        String fuehrend = r.nextInt(4) == 0 ? "  " : "";
        String zeichen = r.nextBoolean() ? "," : "!";
        return text(A_GRUSS, new Bau().teile(zeilenvor, fuehrend + schreibweise(wahl(NamePositivKorpus
                .BEGRUESSUNGEN, r), r) + " ", NamePositivKorpus.gruss(name(r)), zeichen,
                wahl(List.of("", "", " Text.", "\nder Server l" + "{ue}uft wieder."), r)));
    }

    /** Hilfe fuer Tests: der erwartete Name eines Textes (der Wert des einzigen erwarteten Fundes). */
    static String erwarteterName(Text t) {
        Erwartung e = t.funde().get(0);
        return t.text().substring(e.start(), e.end());
    }
}
