package de.skillshield.io.pdf;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateibericht;
import de.skillshield.io.Dateien;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Die Fassade des Pakets {@code de.skillshield.io.pdf} (datei-import-pdf D-14, D-17, N-9, N-19, N-20). Sie fuehrt
 * Vorpruefung und Lesen in einem eigenen Daemon-Faden aus und wartet hoechstens bis zur Frist (60 Sekunden ab Beginn)
 * plus zwei Sekunden. Im Faden wird jedes {@link Throwable} gefangen: {@link Frist.Abgelaufen} und
 * {@link OutOfMemoryError} ergeben M-21, {@link StackOverflowError} und jedes andere M-7, nie mit Text oder Ursache.
 * {@link Frist.Abgelaufen} und der {@link PdfLeser.Abbruch} werden getrennt gefangen; die Frist endet nie als M-7.
 *
 * <p>Reihenfolge (Plan Kap. 8.2): Vorpruefung, laden, flacher Gang, Nutzungspruefung, Seitenbaum, Seitenzahl und
 * -mass, Kreis ueber Type3 und Muster, Text-Durchgang (Glyphen- und Zeichenbudget M-5), Bereinigen und Verbinden.
 * Das Ergebnis ist der Text und die Zahlen des Berichts (T-4b); die Einordnung (M-19, M-20, M-3), die Zaehlung der
 * uebrigen Inhalte und der Zeichen-Durchgang folgen in T-5. Die Konstanten {@code MAX_STROM}, {@code MAX_STROEME},
 * {@code MAX_OBJEKTE} und {@code MAX_TIEFE} stehen nur in {@code PdfVorpruefung} (N-20).
 *
 * <p>Bekannte Grenze G-75: Kehrt der Faden trotz Frist nicht zurueck (die Bibliothek haengt intern), meldet diese
 * Klasse M-21 und merkt den Faden; solange er lebt, wird jede weitere Datei sofort mit M-21 abgelehnt, und die Bytes
 * bleiben im Arbeitsspeicher. Es gibt keine Abbruchtaste (G-63). Die Klasse ist ohne Zustand, ausser diesem Merker. Die
 * Fassade des Produkts ({@code Dateien}) ruft sie erst mit T-5 auf; bis dahin wird {@code .pdf} mit M-1 abgelehnt.
 */
public final class PdfDatei {

    /** Hoechste Zahl Seiten des Seitenbaums (M-10). */
    public static final int MAX_SEITEN = 200;
    /** Hoechste Dauer des Lesens in Sekunden (M-21). */
    public static final int MAX_DAUER_SEKUNDEN = 60;
    /** Hoechste Breite und Hoehe von MediaBox und CropBox je Seite in Einheiten (N-2, G-79; M-10). */
    public static final int MAX_SEITENKANTE = 14_400;
    /** Hoechste Zahl Formularaufrufe je Durchgang und Datei (N-4, G-83; M-10). */
    public static final int MAX_FORMULARAUFRUFE = 10_000;

    /** Zusaetzliche Wartezeit nach der Frist, bevor der Faden als haengend gilt. */
    private static final long NACHLAUF_NANOS = TimeUnit.SECONDS.toNanos(2);

    /** Die haengenden Faeden (G-75), solange sie leben; ein gleichzeitiges Anlegen mehrerer geht nicht verloren. */
    private static final Object SPERRE = new Object();

    private static final Set<Thread> HAENGENDE = ConcurrentHashMap.newKeySet();

    private PdfDatei() { }

    /**
     * Das Ergebnis des Lesens: der Text der Datei (bereinigt nach D-4, Seiten mit Text durch eine Leerzeile getrennt)
     * und die Zahlen des Berichts. Es haelt weder Bytes noch Objekte der Bibliothek; {@code toString} nennt nur Zahlen,
     * nie den Text (AK-52).
     *
     * @param text   der Text der Datei
     * @param bericht die Zahlen des Berichts (bis T-5 nur Seiten, Zeichen und die Zahlen des Text-Durchgangs)
     */
    public record Ergebnis(String text, Dateibericht.Pdf bericht) {

        /** Die Zahl der Seiten (Kurzform fuer {@code bericht().seiten()}). */
        public int seiten() {
            return bericht.seiten();
        }

        @Override
        public String toString() {
            return "Ergebnis[seiten=" + bericht.seiten() + ", zeichen=" + text.length() + "]";
        }
    }

    /**
     * Liest die PDF-Datei mit der Frist von 60 Sekunden.
     *
     * @throws DateiAbgelehnt M-7, M-8, M-10 oder M-21 (nie mit Text)
     */
    public static Ergebnis lesen(byte[] bytes) throws DateiAbgelehnt {
        return lesen(bytes, Frist.ab(TimeUnit.SECONDS.toNanos(MAX_DAUER_SEKUNDEN)), () -> { });
    }

    /**
     * Wie {@link #lesen(byte[])}, mit eigener Frist und einer Bremse, die jeder Schritt der Durchlaeufe aufruft (Tests,
     * AK-35).
     */
    static Ergebnis lesen(byte[] bytes, Frist frist, Runnable bremse) throws DateiAbgelehnt {
        // S-4: Pruefen der haengenden Faeden und Starten des eigenen Fadens unter einer gemeinsamen Sperre; ein
        // gleichzeitiger Zugriff mehrerer Aufrufer vergisst so keinen haengenden Faden. Gewartet wird ausserhalb.
        FutureTask<Ergebnis> aufgabe = new FutureTask<>(() -> arbeit(bytes, frist, bremse));
        Thread faden = new Thread(aufgabe, "pdf-lesen");
        faden.setDaemon(true);
        synchronized (SPERRE) {
            HAENGENDE.removeIf(t -> !t.isAlive());
            if (!HAENGENDE.isEmpty()) {
                throw new DateiAbgelehnt(Ablehnung.ZU_AUFWENDIG);
            }
            faden.start();
        }
        try {
            return aufgabe.get(Math.max(0L, frist.restNanos()) + NACHLAUF_NANOS, TimeUnit.NANOSECONDS);
        } catch (TimeoutException e) {
            merken(faden);
            faden.interrupt();
            throw new DateiAbgelehnt(Ablehnung.ZU_AUFWENDIG);
        } catch (InterruptedException e) {
            merken(faden);
            faden.interrupt();
            Thread.currentThread().interrupt();
            throw new DateiAbgelehnt(Ablehnung.ZU_AUFWENDIG);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof DateiAbgelehnt d) {
                throw d;
            }
            // S-5: scheitert schon das Anlegen der Ablehnung im Faden, kommt der Fehler selbst hier an
            if (e.getCause() instanceof OutOfMemoryError) {
                throw new DateiAbgelehnt(Ablehnung.ZU_AUFWENDIG);
            }
            throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
        }
    }

    private static void merken(Thread faden) {
        synchronized (SPERRE) {
            HAENGENDE.add(faden);
        }
    }

    /** Die Zahl der haengenden Faeden, die noch leben (Test). */
    static int haengende() {
        HAENGENDE.removeIf(t -> !t.isAlive());
        return HAENGENDE.size();
    }

    /**
     * Verbindet die Seiten zum Text (D-18) und bildet die Zahlen des Berichts. Mehr als {@link Dateien#MAX_ZEICHEN}
     * Zeichen sind M-5 (der Leser bricht schon beim Zaehlen ab; das ist die zweite Pruefung am fertigen Text).
     */
    private static Ergebnis ergebnis(PdfLeser.Inhalt inhalt) throws DateiAbgelehnt {
        String text = PdfBereinigung.verbinden(inhalt.seiten().stream().map(PdfLeser.Seite::text).toList());
        if (text.length() > Dateien.MAX_ZEICHEN) {
            throw new DateiAbgelehnt(Ablehnung.ZU_LANG);
        }
        int aufgeloest = 0;
        int entfernt = 0;
        int unlesbar = 0;
        int trennstrich = 0;
        for (PdfLeser.Seite s : inhalt.seiten()) {
            aufgeloest += s.aufgeloest();
            entfernt += s.entfernt();
            unlesbar += s.unlesbar();
            trennstrich += s.trennstrichZeilen();
        }
        // Die Zahlen der uebrigen Inhalte (Bilder, Anmerkungen, Felder, ...) folgen mit T-5.
        return new Ergebnis(text, new Dateibericht.Pdf(inhalt.seiten().size(), text.length(), 0, 0, 0, 0, 0, 0, 0, 0,
                0, false, 0, aufgeloest, entfernt, unlesbar, trennstrich));
    }

    /** Die Arbeit im Faden; jedes {@link Throwable} wird zu einer Ablehnung (N-9). */
    private static Ergebnis arbeit(byte[] bytes, Frist frist, Runnable bremse) throws DateiAbgelehnt {
        // S-5: die Ablehnungen vorab anlegen, damit sie nach einem OutOfMemoryError nicht neu entstehen muessen
        DateiAbgelehnt zuAufwendig = new DateiAbgelehnt(Ablehnung.ZU_AUFWENDIG);
        DateiAbgelehnt ungueltig = new DateiAbgelehnt(Ablehnung.UNGUELTIG);
        try {
            PdfVorpruefung.Befund befund = PdfVorpruefung.pruefen(bytes, frist);
            PdfLeser.Inhalt inhalt = PdfLeser.lesen(bytes, befund, frist, bremse);
            return ergebnis(inhalt);
        } catch (DateiAbgelehnt e) {
            throw e;
        } catch (Frist.Abgelaufen e) {
            throw zuAufwendig;
        } catch (PdfLeser.Abbruch e) {
            throw e.ablehnung();
        } catch (OutOfMemoryError e) {
            throw zuAufwendig;
        } catch (StackOverflowError e) {
            throw ungueltig;
        } catch (Throwable e) {
            throw ungueltig;
        }
    }
}
