package de.skillshield.io;

import de.skillshield.core.model.Finding;
import de.skillshield.core.pseudonymize.PlaceholderMapping;
import de.skillshield.core.pseudonymize.PlaceholderSyntax;
import de.skillshield.core.reidentify.ReidentificationResult;
import de.skillshield.core.reidentify.Reidentifier;
import de.skillshield.io.bild.BildDatei;
import de.skillshield.io.bild.TesseractAnbindung;
import de.skillshield.io.export.Ersetzung;
import de.skillshield.io.export.Ersetzungsplan;
import de.skillshield.io.export.Restsuche;
import de.skillshield.io.office.Auszug;
import de.skillshield.io.office.ExcelAuszug;
import de.skillshield.io.office.Officepaket;
import de.skillshield.io.office.WordAuszug;
import de.skillshield.io.pdf.PdfDatei;
import de.skillshield.io.text.Textdatei;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/**
 * Die statische Fassade fuer Dateien (datei-import-stufe1 5.1, D-17 bis D-27): ohne Zustand, nur Aufrufe an die eine
 * Lesestelle und die eine Schreibstelle fuer Anwenderdateien und an {@code Textdatei}. Hier stehen die festen Grenzen.
 *
 * <p><b>Stand T-6:</b> Es gibt die Textformate ({@code .txt}, {@code .md}, {@code .log}, {@code .csv}),
 * {@code .docx} (Erweitert durch datei-import-stufe1 T-5: Paket, Einheiten, Restsuche, Ersetzungsplan, neu gepacktes
 * Archiv mit Gegenprobe; Entscheidungen D-7, D-19 bis D-24, Grenzen G-19 bis G-25 und G-34 bis G-38) und, seit
 * T-6, {@code .xlsx} (Zeichenfolgen, Inline-Texte und Text-Ergebnisse als Einheiten, Formeln abgelehnt, Zahlen nicht
 * geprueft; Grenzen G-2, G-22, G-40 ff.).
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
 * <p><b>PDF (datei-import-pdf T-5):</b> {@code .pdf} wird mit einem Limit von {@value #MAX_PDFDATEI} Byte gelesen und
 * ueber {@link PdfDatei} zu Text und Zahlen; die Bytes werden danach mit 0 ueberschrieben. Die Ausgabe ist der Text
 * aus Bereich 3 als UTF-8 ohne Kennung, das Ziel endet auf {@code .txt} ({@link Dateiformat#ausgabe()}); eine
 * Rueckuebersetzung einer PDF-Datei ist M-22.
 *
 * <p><b>Bilder (datei-import-screenshots T-10):</b> {@code .png}, {@code .jpg} und {@code .jpeg} werden mit einem
 * Limit von {@value #MAX_BILDDATEI} Byte gelesen und ueber {@link BildDatei} zu Text und Zahlen (die Texterkennung
 * gibt der Aufrufer, {@link #laden(Dateiquelle, Texterkennung)}); die Bytes werden im {@code finally} mit 0
 * ueberschrieben. Die Ausgabe ist der Text aus Bereich 3 als UTF-8 ohne Kennung, das Ziel endet auf {@code .txt}; eine
 * Rueckuebersetzung eines Bildes ist M-22.
 *
 * <p>Alle Ausnahmen sind {@link DateiAbgelehnt} mit festem Wert, nie mit Inhalt, Pfad oder Ausnahmetext (D-27).
 */
public final class Dateien {

    /** Groesste Textdatei in Byte (D-5), geprueft vor dem Dekodieren (M-4). */
    public static final int MAX_TEXTDATEI = 4_194_304;

    /** Groesste Office-Datei in Byte (D-5); gilt ab T-4. */
    public static final int MAX_OFFICEDATEI = 10_485_760;

    /** Groesste PDF-Datei in Byte (datei-import-pdf, M-4), geprueft vor dem Oeffnen und beim begrenzten Lesen. */
    public static final int MAX_PDFDATEI = 10_485_760;

    /** Groesste Bilddatei in Byte (datei-import-screenshots D-4, M-4), geprueft vor dem Oeffnen und beim Lesen. */
    public static final int MAX_BILDDATEI = 10_485_760;

    /** Kleinste Breite und Hoehe eines Bildes in Pixeln (M-23); der Wert steht nur in {@code bild/Kernbild}. */
    public static final int BILD_MIN_KANTE = BildDatei.MIN_KANTE;

    /** Groesste Breite und Hoehe eines Bildes in Pixeln (M-23). */
    public static final int BILD_MAX_KANTE = BildDatei.MAX_KANTE;

    /** Groesste Pixelzahl eines Bildes, Breite mal Hoehe (M-23); {@code long} wie in {@code BildDatei} (A-T9-4). */
    public static final long BILD_MAX_PIXEL = BildDatei.MAX_PIXEL;

    /** Groesster Text einer Datei in Zeichen (UTF-16-Einheiten) inklusive Trennern (D-5, M-5). */
    public static final int MAX_ZEICHEN = 1_000_000;

    private Dateien() {
    }

    /**
     * Die einzige Texterkennung des Produkts (datei-import-screenshots D-23, T-8). Der Aufruf liefert nur ein kleines
     * Objekt; erst {@link Texterkennung#erkennen} prueft den festen Ort und laedt die Programmbibliothek (AK-33).
     * Kein Schalter und keine Einstellung waehlt eine andere Umsetzung (A-9).
     */
    public static Texterkennung standardTexterkennung() {
        return new TesseractAnbindung();
    }

    /**
     * Laedt die Datei und dekodiert sie; ein Bild liest die Texterkennung des Produkts ({@link
     * #standardTexterkennung()}).
     *
     * @param q die vom Anwender gewaehlte Quelle (nach {@link Dateiquelle#aus})
     * @throws DateiAbgelehnt M-1 bis M-7 und die Ablehnungen der anderen Formate, bei Bildern auch M-21, M-23 bis M-27
     */
    public static GeladeneDatei laden(Dateiquelle q) throws DateiAbgelehnt {
        return laden(q, standardTexterkennung());
    }

    /**
     * Laedt die Datei und dekodiert sie, mit der gegebenen Texterkennung fuer Bilder (datei-import-screenshots N-105
     * Nr. 3); sie wird nur bei {@code .png}, {@code .jpg} und {@code .jpeg} gebraucht, fuer jedes andere Format
     * bleibt sie ungenutzt. Die gelesenen Bytes einer Bilddatei werden danach mit 0 ueberschrieben (N-102 Nr. 3).
     *
     * @param q die vom Anwender gewaehlte Quelle (nach {@link Dateiquelle#aus})
     * @param t die Texterkennung fuer Bilder; nicht {@code null}
     * @throws DateiAbgelehnt M-1 bis M-7 und die Ablehnungen der anderen Formate, bei Bildern auch M-21, M-23 bis M-27
     */
    public static GeladeneDatei laden(Dateiquelle q, Texterkennung t) throws DateiAbgelehnt {
        Objects.requireNonNull(t, "t");
        Dateiformat format = q.format();
        int grenze = format.istText() ? MAX_TEXTDATEI : format == Dateiformat.PDF ? MAX_PDFDATEI
                : format.istBild() ? MAX_BILDDATEI : MAX_OFFICEDATEI;
        // genau ein Aufruf der Lesestelle (LeseStellenTest)
        byte[] bytes = AnwenderdateiLesestelle.lesen(q.pfad(), grenze);
        if (format == Dateiformat.PDF) {
            return pdfAusBytes(bytes);
        }
        if (format.istBild()) {
            return bildAusBytes(format, bytes, t);
        }
        return format.istText() ? textAusBytes(format, bytes) : officeAusBytes(format, bytes);
    }

    /**
     * Laedt eine {@code .png}, {@code .jpg} oder {@code .jpeg} aus den gelesenen Bytes (datei-import-screenshots D-24,
     * N-102 Nr. 3): 0 Byte M-3, dann {@link BildDatei#lesen}. Jede Ablehnung bleibt, ein Speichermangel wird M-21 und
     * jeder andere Fehler M-7, nie mit Text oder Ursache. Die gelesenen Bytes werden im {@code finally} mit 0
     * ueberschrieben, bei Ergebnis, Ablehnung und M-21; nach dem Laden haelt die Datei nur Text und Zahlen (AK-6).
     */
    static GeladeneDatei bildAusBytes(Dateiformat format, byte[] bytes, Texterkennung t) throws DateiAbgelehnt {
        return bildAbgesichert(bytes, b -> {
            BildDatei.Ergebnis e = BildDatei.lesen(b, format, t);
            return GeladeneDatei.bild(format, e.text(), e.bericht());
        });
    }

    /** Das Lesen eines Bildes aus seinen Bytes (der Teil, der abgesichert wird). */
    @FunctionalInterface
    interface BildLaden {
        GeladeneDatei laden(byte[] bytes) throws DateiAbgelehnt;
    }

    /**
     * Laedt mit dem gegebenen Lesen und bildet jeden Fehler, der keine Ablehnung ist, auf einen festen Wert ohne Text
     * ab: 0 Byte M-3, ein Speichermangel M-21, jedes andere {@link Throwable} M-7. Die Bytes werden in jedem Fall mit
     * 0 ueberschrieben.
     */
    static GeladeneDatei bildAbgesichert(byte[] bytes, BildLaden laden) throws DateiAbgelehnt {
        try {
            if (bytes.length == 0) {
                throw new DateiAbgelehnt(Ablehnung.KEIN_TEXT);
            }
            return laden.laden(bytes);
        } catch (DateiAbgelehnt e) {
            throw e;
        } catch (OutOfMemoryError e) {
            throw new DateiAbgelehnt(Ablehnung.ZU_AUFWENDIG);
        } catch (Throwable e) {
            throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
        } finally {
            Arrays.fill(bytes, (byte) 0);
        }
    }

    /**
     * Laedt eine {@code .pdf} aus den gelesenen Bytes (datei-import-pdf D-14, D-17, N-9): 0 Byte M-3, dann
     * {@link PdfDatei#lesen}. Jede Ablehnung der PDF-Stufe bleibt, ein Speichermangel wird M-21 und jeder andere Fehler
     * M-7, nie mit Text oder Ursache. Die gelesenen Bytes werden danach mit 0 ueberschrieben (S-6); nach dem Laden
     * haelt die Datei nur Text und Zahlen (AK-5).
     */
    static GeladeneDatei pdfAusBytes(byte[] bytes) throws DateiAbgelehnt {
        try {
            if (bytes.length == 0) {
                throw new DateiAbgelehnt(Ablehnung.KEIN_TEXT);
            }
            PdfDatei.Ergebnis e = PdfDatei.lesen(bytes);
            return GeladeneDatei.pdf(e.text(), e.bericht());
        } catch (DateiAbgelehnt e) {
            throw e;
        } catch (OutOfMemoryError e) {
            throw new DateiAbgelehnt(Ablehnung.ZU_AUFWENDIG);
        } catch (Throwable e) {
            throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
        } finally {
            Arrays.fill(bytes, (byte) 0);
        }
    }

    /**
     * Laedt eine {@code .docx} oder {@code .xlsx} aus den gelesenen Bytes (D-7, Plan Kap. 6.2): 0 Byte M-3, dann
     * Paket und Auszug. Die Quelle wird nicht gehalten; nach der Rueckkehr haengt nichts mehr an den gelesenen Bytes
     * (V-6). Jeder Programmfehler im Paket {@code office} (auch ein {@code BesucherFehler}) und ein Speichermangel
     * werden zu einem festen Wert ohne Text: M-7 bzw. M-10. Erweitert durch datei-import-stufe1 T-6: auch
     * {@code .xlsx}.
     */
    static GeladeneDatei officeAusBytes(Dateiformat format, byte[] bytes) throws DateiAbgelehnt {
        // S-6: ausdrueckliche Weiche, jedes andere Format ist M-1
        if (format != Dateiformat.DOCX && format != Dateiformat.XLSX) {
            throw new DateiAbgelehnt(Ablehnung.FORMAT);
        }
        return abgesichert(bytes, b -> {
            Officepaket paket = Officepaket.laden(b, format);
            Auszug auszug = format == Dateiformat.DOCX ? WordAuszug.lesen(paket) : ExcelAuszug.lesen(paket);
            return GeladeneDatei.office(format, auszug);
        });
    }

    /** Die Zerlegung einer Office-Datei aus ihren Bytes (der Teil, der abgesichert wird). */
    @FunctionalInterface
    interface OfficeLaden {
        GeladeneDatei laden(byte[] bytes) throws DateiAbgelehnt;
    }

    /**
     * Laedt mit der gegebenen Zerlegung und bildet jeden Fehler, der keine Ablehnung ist, auf einen festen Wert ohne
     * Text ab (V-6): 0 Byte M-3, jede {@code RuntimeException} aus dem Paket {@code office} (auch ein
     * {@code BesucherFehler}) M-7, ein Speichermangel M-10. Ein Fehler traegt nie Text oder Ursache weiter.
     */
    static GeladeneDatei abgesichert(byte[] bytes, OfficeLaden laden) throws DateiAbgelehnt {
        if (bytes.length == 0) {
            throw new DateiAbgelehnt(Ablehnung.KEIN_TEXT);
        }
        try {
            return laden.laden(bytes);
        } catch (OutOfMemoryError e) {
            throw new DateiAbgelehnt(Ablehnung.ARCHIVGRENZEN);
        } catch (RuntimeException e) {
            throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
        }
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
        if (d.auszug() != null) {
            return officeAusgabe(d, bereich3, angewaehlt, zuordnung, scanner, abgewaehlteWerte);
        }
        if (!d.format().istText() && d.format() != Dateiformat.PDF && !d.format().istBild()) {
            throw new DateiAbgelehnt(Ablehnung.FORMAT);
        }
        // eine PDF-Datei und ein Bild werden wie Text ausgegeben: genau Bereich 3, UTF-8 ohne Kennung (D-22, D-27)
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
        if (d.auszug() != null) {
            return officeRueckgabe(d, zuordnung);
        }
        if (d.format() == Dateiformat.PDF || d.format().istBild()) {
            throw new DateiAbgelehnt(Ablehnung.PDF_NICHT_ZURUECK); // zweite Sicherung zu Sitzung (D-22, D-27)
        }
        if (!d.format().istText()) {
            throw new DateiAbgelehnt(Ablehnung.FORMAT);
        }
        ReidentificationResult ergebnis = new Reidentifier().restore(d.text(), zuordnung);
        int gesamt = PlaceholderSyntax.tokenize(d.text(), 0, d.text().length(), zuordnung.typeNames()).size();
        byte[] bytes = Textdatei.kodieren(ergebnis.text(), d.zeichensatz());
        return new Rueckgabe(ergebnis.text(), ergebnis.unresolved(), gesamt, bytes);
    }

    /**
     * Die Ausgabe einer Office-Datei (D-22, D-23, D-24): angewaehlte Funde an nicht ersetzbarer Stelle M-15, Funde der
     * Restsuche, die nicht abgewaehlt sind, M-14, dann der Ersetzungsplan mit Pflichtprobe, das neue Paket und die
     * Gegenprobe (M-17). Die Restsuche benutzt den Scanner ohne Einheiten-Umschlag: Ein Resttext wird als Ganzes
     * durchsucht. Jeder Programmfehler und ein Speichermangel werden zu M-17 (V-6).
     */
    private static Ausgabe officeAusgabe(GeladeneDatei d, String bereich3, List<Finding> angewaehlt,
            PlaceholderMapping zuordnung, Function<String, List<Finding>> scanner, Set<String> abgewaehlteWerte)
            throws DateiAbgelehnt {
        try {
            int nichtErsetzbar = 0;
            for (Finding f : angewaehlt) {
                if (!d.ersetzbar(f.start(), f.end())) {
                    nichtErsetzbar++;
                }
            }
            if (nichtErsetzbar > 0) {
                throw new DateiAbgelehnt(Ablehnung.NICHT_ERSETZBAR, nichtErsetzbar);
            }
            Function<String, List<Finding>> ganzer = scanner instanceof GeladeneDatei.Einheitenscanner e
                    ? e.basis() : scanner;
            Set<String> angewaehlteWerte = new HashSet<>();
            for (Finding f : angewaehlt) {
                angewaehlteWerte.add(f.originalValue());
            }
            Restsuche.Ergebnis rest = Restsuche.pruefen(d.resttexte(), d.resttexteNurGanz(), ganzer,
                    abgewaehlteWerte, angewaehlteWerte);
            if (rest.sperrend() > 0) {
                throw new DateiAbgelehnt(Ablehnung.RESTFUND, rest.sperrend());
            }
            List<Ersetzung> plan = Ersetzungsplan.ausAuswahl(d.text(), angewaehlt, zuordnung, bereich3);
            byte[] bytes = d.auszug().schreiben(plan, bereich3);
            return new Ausgabe(bytes, angewaehlt.size(), rest.stehenGeblieben());
        } catch (OutOfMemoryError | RuntimeException e) {
            throw new DateiAbgelehnt(Ablehnung.NICHT_GESPEICHERT);
        }
    }

    /**
     * Die Rueckuebersetzung einer Office-Datei (AK-61, AK-63): jeder bekannte Platzhalter im Text der Einheiten wird
     * durch seinen Originalwert ersetzt, auch ein ueber mehrere Textabschnitte verteilter. Ein Originalwert mit
     * Zeilenumbruch, Wagenruecklauf, Tabulator oder weichem Umbruch oder mit einem Zeichen, das XML 1.0 nicht
     * darstellt, ergibt M-18. Jeder Programmfehler und ein Speichermangel werden zu M-17 (V-6).
     */
    private static Rueckgabe officeRueckgabe(GeladeneDatei d, PlaceholderMapping zuordnung) throws DateiAbgelehnt {
        try {
            String text = d.text();
            ReidentificationResult ergebnis = new Reidentifier().restore(text, zuordnung);
            int gesamt = PlaceholderSyntax.tokenize(text, 0, text.length(), zuordnung.typeNames()).size();
            List<Ersetzung> plan = Ersetzungsplan.ausPlatzhaltern(text, zuordnung);
            for (Ersetzung r : plan) {
                if (hatTrennzeichen(r.neu())) {
                    throw new DateiAbgelehnt(Ablehnung.NICHT_DARSTELLBAR);
                }
            }
            byte[] bytes = d.auszug().schreiben(plan, ergebnis.text());
            return new Rueckgabe(ergebnis.text(), ergebnis.unresolved(), gesamt, bytes);
        } catch (OutOfMemoryError | RuntimeException e) {
            throw new DateiAbgelehnt(Ablehnung.NICHT_GESPEICHERT);
        }
    }

    /** Zeichen, die in einer Einheit einer Office-Datei nie vorkommen (Zeilenende, Tabulator, weicher Umbruch). */
    private static boolean hatTrennzeichen(String wert) {
        for (int i = 0; i < wert.length(); i++) {
            char c = wert.charAt(i);
            if (c == '\n' || c == '\r' || c == '\t' || c == '\u000B') {
                return true;
            }
        }
        return false;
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
        return AnwenderdateiSchreibstelle.imProgramm().pruefen(pfad, format.ausgabe().endung(), pfade);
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
