package de.skillshield.io.office;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateiformat;
import de.skillshield.io.export.Ersetzung;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Der Auszug einer Office-Datei (datei-import-stufe1 T-5, D-19, D-20, D-21, D-23, D-24; AK-37, AK-42): die nicht
 * leeren {@link Einheit Einheiten} in fester Reihenfolge, ihr Gesamttext (eine Zeile je Einheit, durch {@code \n}
 * verbunden), die Resttexte der Restsuche und das gepruefte {@link Officepaket}, aus dem er entstand. Die Zerlegung
 * der Teile in Einheiten leisten {@link WordAuszug} und (T-6) der Auszug fuer Excel; diese Klasse kennt nur die
 * Abbildung zwischen Gesamttext und Einheiten und baut aus Ersetzungen ueber dem Gesamttext die neue Datei.
 *
 * <p><b>Grenzen</b> (D-5, in dieser Reihenfolge geprueft): mehr als {@value #MAX_EINHEITEN} nicht leere Einheiten
 * M-10; mehr als {@value #MAX_ZEICHEN} Zeichen Gesamttext (mit den Trennern) M-5; keine nicht leere Einheit M-3.
 *
 * <p><b>Gegenprobe (D-23, V-7).</b> {@link #schreiben} liest die fertigen Bytes mit demselben Leser erneut: Das
 * Paket muss gueltig sein, und der Gesamttext der Einheiten (Hyperlink-Ziele eingeschlossen) muss genau dem erwarteten
 * Text entsprechen, sonst ist die Datei nicht gespeichert (M-17).
 *
 * <p>{@code toString()} nennt nur Zahlen.
 */
public final class Auszug {

    /** Hoechste Zahl nicht leerer Einheiten (D-5, M-10). */
    public static final int MAX_EINHEITEN = 100_000;

    /** Hoechste Zeichenzahl des Gesamttextes mit den Trennern (D-5, M-5); gleich {@code Dateien.MAX_ZEICHEN}. */
    public static final int MAX_ZEICHEN = 1_000_000;

    /** Hoechste Zeichenzahl einer Excel-Zelle (OF-10, T-6): laenger darf kein Zelltext werden. */
    public static final int MAX_ZELLE = 32_767;

    /** Liest einen Teil des Pakets erneut in einen Auszug (fuer die Gegenprobe): die Zerlegung des Formats. */
    @FunctionalInterface
    interface Zerleger {
        Auszug zerlegen(Officepaket paket) throws DateiAbgelehnt;
    }

    private final Officepaket paket;
    private final Zerleger zerleger;
    private final List<Einheit> einheiten;
    private final int[] anfaenge;
    private final String text;
    private final List<String> resttexte;
    private final Set<String> nurGanz;
    private final int[] ausgeblendet;

    private Auszug(Officepaket paket, Zerleger zerleger, List<Einheit> einheiten, int[] anfaenge, String text,
            List<String> resttexte, Set<String> nurGanz, int[] ausgeblendet) {
        this.paket = paket;
        this.zerleger = zerleger;
        this.einheiten = einheiten;
        this.anfaenge = anfaenge;
        this.text = text;
        this.resttexte = resttexte;
        this.nurGanz = nurGanz;
        this.ausgeblendet = ausgeblendet;
    }

    /**
     * Baut den Auszug und prueft die Grenzen.
     *
     * @param einheiten    die nicht leeren Einheiten in der Reihenfolge des Formats
     * @param rest         die Resttexte und die Standardwerte der Restsuche (T-6)
     * @param ausgeblendet drei Zahlen: Blaetter, Zeilen, Spalten (nur {@code .xlsx})
     * @throws DateiAbgelehnt M-10, M-5, M-3
     */
    static Auszug von(Officepaket paket, Zerleger zerleger, List<Einheit> einheiten, Resttexte.Ergebnis rest,
            int[] ausgeblendet) throws DateiAbgelehnt {
        if (einheiten.size() > MAX_EINHEITEN) {
            throw new DateiAbgelehnt(Ablehnung.ARCHIVGRENZEN);
        }
        if (einheiten.isEmpty()) {
            throw new DateiAbgelehnt(Ablehnung.KEIN_TEXT);
        }
        long laenge = einheiten.size() - 1L;
        for (Einheit e : einheiten) {
            laenge += e.text().length();
        }
        if (laenge > MAX_ZEICHEN) {
            throw new DateiAbgelehnt(Ablehnung.ZU_LANG);
        }
        int[] anfaenge = new int[einheiten.size()];
        StringBuilder sb = new StringBuilder((int) laenge);
        for (int i = 0; i < anfaenge.length; i++) {
            if (i > 0) {
                sb.append('\n');
            }
            anfaenge[i] = sb.length();
            sb.append(einheiten.get(i).text());
        }
        return new Auszug(paket, zerleger, List.copyOf(einheiten), anfaenge, sb.toString(), rest.alle(),
                rest.nurGanz(), ausgeblendet.clone());
    }

    /** Das gepruefte Paket, aus dem der Auszug stammt. */
    public Officepaket paket() {
        return paket;
    }

    /** Die nicht leeren Einheiten in der Reihenfolge des Formats. */
    public List<Einheit> einheiten() {
        return einheiten;
    }

    /** Der Gesamttext: eine Zeile je Einheit (D-20, AK-37). */
    public String text() {
        return text;
    }

    /** Der Anfang der Einheit {@code i} im Gesamttext. */
    public int einheitAnfang(int i) {
        return anfaenge[i];
    }

    /** Die Texte aus allem, was nicht Einheit ist, ohne Wiederholungen (D-24); jeder wird einmal durchsucht. */
    public List<String> resttexte() {
        return resttexte;
    }

    /**
     * Die Resttexte, die nur als ganzer Wert gesucht werden, nie als Teilwort eines Mehrwort-Fundes (T-6, G-40):
     * Standardnamen fester Stellen der Formatteile. Jeder ist auch in {@link #resttexte()}.
     */
    public Set<String> resttexteNurGanz() {
        return nurGanz;
    }

    /** Die Zahl der ausgeblendeten Blaetter (nur {@code .xlsx}, sonst 0; AK-7, AK-45). */
    public int ausgeblendeteBlaetter() {
        return ausgeblendet[0];
    }

    /** Die Zahl der ausgeblendeten Zeilen (nur {@code .xlsx}). */
    public int ausgeblendeteZeilen() {
        return ausgeblendet[1];
    }

    /** Die Zahl der ausgeblendeten Spalten (nur {@code .xlsx}). */
    public int ausgeblendeteSpalten() {
        return ausgeblendet[2];
    }

    /** Die Zahl der Eigenschaftsteile, die beim Speichern geleert werden (AK-7, AK-31). */
    public int eigenschaften() {
        return paket.eigenschaften();
    }

    /** Der Index der Einheit, in der {@code pos} liegt oder deren Zeilenende {@code pos} ist (groesstes Anfang <=). */
    private int einheitBei(int pos) {
        int von = 0;
        int bis = anfaenge.length - 1;
        while (von < bis) {
            int mitte = (von + bis + 1) >>> 1;
            if (anfaenge[mitte] <= pos) {
                von = mitte;
            } else {
                bis = mitte - 1;
            }
        }
        return von;
    }

    private int einheitEnde(int i) {
        return anfaenge[i] + einheiten.get(i).text().length();
    }

    /**
     * Ob der Bereich {@code [start, ende)} ueber mehr als eine Einheit reicht, also einen Zeilenumbruch des
     * Gesamttextes enthaelt (AK-36).
     */
    public boolean ueberEinheitsgrenze(int start, int ende) {
        if (start < 0 || ende <= start || ende > text.length()) {
            return false;
        }
        return ende > einheitEnde(einheitBei(start));
    }

    /** Ob der Bereich in genau einer Einheit liegt, nicht leer ist und keine Trennstelle beruehrt (AK-38). */
    public boolean ersetzbar(int start, int ende) {
        if (start < 0 || ende <= start || ende > text.length()) {
            return false;
        }
        int i = einheitBei(start);
        if (start >= einheitEnde(i) || ende > einheitEnde(i)) {
            return false;
        }
        return einheiten.get(i).ersetzbar(start - anfaenge[i], ende - anfaenge[i]);
    }

    /**
     * Baut die neue Datei: verteilt die Ersetzungen ueber dem Gesamttext auf die Segmente (D-21), baut das Paket neu
     * (D-23) und fuehrt die Gegenprobe aus.
     *
     * @param ersetzungen aufsteigend, ohne Ueberlappung, je Ersetzung in einer Einheit; der Gesamttext mit ihnen
     *                    angewandt ist der erwartete Text
     * @param erwartet    der Gesamttext, den die Einheiten der fertigen Datei haben muessen
     * @return die Bytes der neuen Datei
     * @throws DateiAbgelehnt M-15 (Ersetzung ueber eine Grenze oder Trennstelle), M-17 (auch bei der Gegenprobe),
     *                        M-18 (nicht darstellbares Zeichen)
     */
    public byte[] schreiben(List<Ersetzung> ersetzungen, String erwartet) throws DateiAbgelehnt {
        zellgrenzePruefen(erwartet);
        Map<Integer, List<Ersetzung>> jeEinheit = new LinkedHashMap<>();
        int vorher = 0;
        for (Ersetzung r : ersetzungen) {
            if (r.start() < vorher || r.ende() <= r.start() || r.ende() > text.length()) {
                throw new DateiAbgelehnt(Ablehnung.NICHT_GESPEICHERT);
            }
            int i = einheitBei(r.start());
            if (r.start() >= einheitEnde(i) || r.ende() > einheitEnde(i)) {
                throw new DateiAbgelehnt(Ablehnung.NICHT_ERSETZBAR, 1);
            }
            jeEinheit.computeIfAbsent(i, k -> new ArrayList<>())
                    .add(new Ersetzung(r.start() - anfaenge[i], r.ende() - anfaenge[i], r.neu()));
            vorher = r.ende();
        }
        Map<Segment, String> neu = new LinkedHashMap<>();
        for (Map.Entry<Integer, List<Ersetzung>> e : jeEinheit.entrySet()) {
            neu.putAll(einheiten.get(e.getKey()).verteilen(e.getValue()));
        }
        byte[] bytes = paket.bauen(neu);
        gegenprobe(bytes, erwartet);
        return bytes;
    }

    /**
     * Bei {@code .xlsx} darf keine Einheit des erwarteten Textes laenger als {@value #MAX_ZELLE} Zeichen sein: Ein
     * Platzhalter ist meist laenger als der Wert, eine Rueckuebersetzung ebenso; Excel wuerde die Zelle kuerzen oder
     * die Datei als beschaedigt melden. Dann ist nichts gespeichert (M-17).
     */
    private void zellgrenzePruefen(String erwartet) throws DateiAbgelehnt {
        if (paket.format() != Dateiformat.XLSX) {
            return;
        }
        int start = 0;
        while (start <= erwartet.length()) {
            int ende = erwartet.indexOf('\n', start);
            if (ende < 0) {
                ende = erwartet.length();
            }
            if (ende - start > MAX_ZELLE) {
                throw new DateiAbgelehnt(Ablehnung.NICHT_GESPEICHERT);
            }
            start = ende + 1;
        }
    }

    /** Liest die fertigen Bytes erneut: gueltiges Paket, gleiche Einheitentexte wie erwartet (D-23, V-7). */
    private void gegenprobe(byte[] bytes, String erwartet) throws DateiAbgelehnt {
        try {
            Officepaket gelesen = Officepaket.laden(bytes, paket.format());
            Auszug neuer = zerleger.zerlegen(gelesen);
            if (!neuer.text.equals(erwartet)) {
                throw new DateiAbgelehnt(Ablehnung.NICHT_GESPEICHERT);
            }
        } catch (DateiAbgelehnt e) {
            // jede Ablehnung der Gegenprobe heisst: die Datei ist nicht gespeichert (kein Grund nach aussen)
            throw new DateiAbgelehnt(Ablehnung.NICHT_GESPEICHERT);
        }
    }

    @Override
    public String toString() {
        return "Auszug[" + paket.format() + ", " + einheiten.size() + " Einheiten, " + text.length() + " Zeichen, "
                + resttexte.size() + " Resttexte]";
    }
}
