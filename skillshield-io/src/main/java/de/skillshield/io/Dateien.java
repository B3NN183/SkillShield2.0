package de.skillshield.io;

import de.skillshield.core.model.Finding;
import de.skillshield.core.pseudonymize.PlaceholderMapping;
import de.skillshield.core.pseudonymize.PlaceholderSyntax;
import de.skillshield.core.reidentify.ReidentificationResult;
import de.skillshield.core.reidentify.Reidentifier;
import de.skillshield.io.text.Textdatei;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/**
 * Die statische Fassade fuer Dateien (datei-import-stufe1 5.1, D-17 bis D-27): ohne Zustand, nur Aufrufe an die eine
 * Lesestelle und die eine Schreibstelle fuer Anwenderdateien und an {@code Textdatei}. Hier stehen die festen Grenzen.
 *
 * <p><b>Stand T-2:</b> Es gibt die Textformate ({@code .txt}, {@code .md}, {@code .log}, {@code .csv}).
 * {@code .docx} und {@code .xlsx} sind als Format bekannt, werden hier aber noch mit M-1 abgelehnt (Zwischenstand, er
 * gilt bis T-5 und T-6).
 *
 * <p><b>Laden</b> in fester Reihenfolge, der erste Fehler gewinnt: (1) Format M-1 (ohne Dateizugriff, schon in
 * {@link Dateiquelle#aus}); (2) normale Datei, Name, Groesse bis {@value #MAX_TEXTDATEI} Byte, begrenztes Lesen,
 * Nachpruefung M-2 und M-4; (3) 0 Byte M-3; (4) und (5) Zeichensatz M-6; (6) mehr als {@value #MAX_ZEICHEN} Zeichen
 * M-5; (7) nur Leerraum M-3. Die Datei wird nur gelesen und sofort wieder geschlossen.
 *
 * <p><b>Ausgabe.</b> Bei den Textformaten ist die Ausgabe genau der Text aus Bereich 3 im Zeichensatz der Quelle, mit
 * derselben Kennung (AK-49, AK-11); weil nur die Fundbereiche ersetzt wurden und das Kodieren das Dekodieren umkehrt,
 * ist sie ausserhalb der ersetzten Stellen byte-gleich zur Eingabe (AK-16, AK-17). Rueckuebersetzt wird mit
 * {@code Reidentifier.restore} auf den ganzen Text (AK-61).
 *
 * <p>Alle Ausnahmen sind {@link DateiAbgelehnt} mit festem Wert, nie mit Inhalt, Pfad oder Ausnahmetext (D-27).
 */
public final class Dateien {

    /** Groesste Textdatei in Byte (D-5), geprueft vor dem Dekodieren (M-4). */
    public static final int MAX_TEXTDATEI = 4_194_304;

    /** Groesste Office-Datei in Byte (D-5); gilt ab T-4. */
    public static final int MAX_OFFICEDATEI = 10_485_760;

    /** Groesster Text einer Datei in Zeichen (UTF-16-Einheiten) inklusive Trennern (D-5, M-5). */
    public static final int MAX_ZEICHEN = 1_000_000;

    private Dateien() {
    }

    /**
     * Laedt die Datei und dekodiert sie.
     *
     * @param q die vom Anwender gewaehlte Quelle (nach {@link Dateiquelle#aus})
     * @throws DateiAbgelehnt M-1 bis M-6
     */
    public static GeladeneDatei laden(Dateiquelle q) throws DateiAbgelehnt {
        Dateiformat format = q.format();
        if (!format.istText()) {
            throw new DateiAbgelehnt(Ablehnung.FORMAT);
        }
        return textAusBytes(format, AnwenderdateiLesestelle.lesen(q.pfad(), MAX_TEXTDATEI));
    }

    /**
     * Die Pruefreihenfolge nach dem Lesen (Schritte 3 bis 7): 0 Byte (M-3), Zeichensatz (M-6), Zeichenzahl (M-5), nur
     * Leerraum (M-3). Die Byte-Grenze (M-4) hat die Lesestelle schon durchgesetzt.
     */
    private static GeladeneDatei textAusBytes(Dateiformat format, byte[] bytes) throws DateiAbgelehnt {
        Textdatei.Inhalt inhalt = Textdatei.dekodieren(bytes);
        if (inhalt.text().length() > MAX_ZEICHEN) {
            throw new DateiAbgelehnt(Ablehnung.ZU_LANG);
        }
        if (nurLeerraum(inhalt.text())) {
            throw new DateiAbgelehnt(Ablehnung.KEIN_TEXT);
        }
        return GeladeneDatei.text(format, inhalt.text(), inhalt.zeichensatz());
    }

    /**
     * Die pseudonymisierte Ausgabedatei. Bei den Textformaten ist sie der Text aus Bereich 3 im Zeichensatz der
     * Quelle; {@code scanner} und {@code abgewaehlteWerte} gehoeren zur Restsuche der Office-Formate und bleiben hier
     * ungenutzt. Die Zahl der ersetzten Stellen ist die Zahl der angewaehlten Funde; es bleibt nichts stehen. Das
     * Kodieren ist streng: Ein Zeichen, das der Zeichensatz nicht darstellt, wird nie ersetzt.
     *
     * <p>Eine Gegenprobe, ob die Werte der angewaehlten Funde in {@code bereich3} fehlen, gibt es hier bewusst nicht:
     * Sie wuerde zu Unrecht ablehnen, wenn derselbe Wert an anderer Stelle bewusst abgewaehlt ist oder ein Platzhalter
     * ihn zufaellig enthaelt. Dass {@code bereich3} der Text des gueltigen Scans ist, stellt die Oberflaeche sicher
     * (Vorgabe fuer T-3).
     *
     * @throws DateiAbgelehnt M-17, wenn der Text im Zeichensatz der Quelle nicht kodierbar ist (bei Bereich 3 aus dem
     *         geladenen Text nicht moeglich; nur ein Text, der nicht aus der geladenen Datei stammt, fuehrt dahin)
     */
    public static Ausgabe pseudonymisiert(GeladeneDatei d, String bereich3, List<Finding> angewaehlt,
            PlaceholderMapping zuordnung, Function<String, List<Finding>> scanner, Set<String> abgewaehlteWerte)
            throws DateiAbgelehnt {
        if (!d.format().istText()) {
            throw new DateiAbgelehnt(Ablehnung.FORMAT);
        }
        byte[] bytes;
        try {
            bytes = Textdatei.kodieren(bereich3, d.zeichensatz());
        } catch (DateiAbgelehnt e) {
            throw new DateiAbgelehnt(Ablehnung.NICHT_GESPEICHERT);
        }
        return new Ausgabe(bytes, angewaehlt.size(), 0);
    }

    /**
     * Uebersetzt den Text der geladenen Datei zurueck (AK-61): {@code Reidentifier.restore} auf den ganzen Text mit
     * der Zuordnung der Sitzung. Nicht aufloesbare Platzhalter bleiben stehen und stehen in der Liste.
     *
     * @throws DateiAbgelehnt M-18, wenn ein eingesetzter Wert im Zeichensatz der Datei nicht darstellbar ist
     */
    public static Rueckgabe zurueckuebersetzt(GeladeneDatei d, PlaceholderMapping zuordnung) throws DateiAbgelehnt {
        if (!d.format().istText()) {
            throw new DateiAbgelehnt(Ablehnung.FORMAT);
        }
        ReidentificationResult ergebnis = new Reidentifier().restore(d.text(), zuordnung);
        int gesamt = PlaceholderSyntax.tokenize(d.text(), 0, d.text().length(), zuordnung.typeNames()).size();
        byte[] bytes = Textdatei.kodieren(ergebnis.text(), d.zeichensatz());
        return new Rueckgabe(ergebnis.text(), ergebnis.unresolved(), gesamt, bytes);
    }

    /**
     * Prueft ein Ziel, ohne etwas zu schreiben (AK-50, AK-52, AK-53, D-26).
     *
     * @param pfad    der vom Anwender gewaehlte Pfad der Ausgabedatei
     * @param format  das Format der Quelle; die Endung muss dieselbe sein, fehlt sie, wird sie angehaengt
     * @param quellen die Quellen der Sitzung: die geladene Datei und die Quelle der laufenden Rueckuebersetzung
     * @throws DateiAbgelehnt M-16
     */
    public static Ziel zielPruefen(String pfad, Dateiformat format, List<Dateiquelle> quellen) throws DateiAbgelehnt {
        List<String> pfade = new ArrayList<>();
        for (Dateiquelle q : quellen) {
            pfade.add(q.pfad());
        }
        return AnwenderdateiSchreibstelle.imProgramm().pruefen(pfad, format.endung(), pfade);
    }

    /**
     * Schreibt die Ausgabe ins gepruefte Ziel, vollstaendig oder gar nicht (OF-7, AK-53 bis AK-55). Ein bestehendes
     * Ziel wird nur ersetzt, wenn {@code ersetzenBestaetigt} gilt.
     *
     * @throws DateiAbgelehnt M-17 (oder M-16, wenn das bestehende Ziel inzwischen keine normale Datei mehr ist)
     */
    public static void schreiben(Ziel ziel, byte[] bytes, boolean ersetzenBestaetigt) throws DateiAbgelehnt {
        AnwenderdateiSchreibstelle.imProgramm().schreiben(ziel, bytes, ersetzenBestaetigt);
    }

    /** Leer oder nur Leerraum (auch Unicode-Leerzeichen); dieselbe Regel wie die Eingabepruefung der Oberflaeche. */
    private static boolean nurLeerraum(String text) {
        return text.codePoints().allMatch(cp -> Character.isWhitespace(cp) || Character.isSpaceChar(cp));
    }
}
