package de.skillshield.core;

import de.skillshield.core.BegriffePruefstand.Grund;
import de.skillshield.core.profil.EigeneBegriffeTestdaten;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Katalog der Inhaltsfaelle des Features eigene-begriffe (Plan Kapitel 7.3, T-2; Anforderung AK-7, AK-8; Nachtrag zu
 * T-1 Punkt 4): je ein Inhalt fuer jeden Ablehnungsfall und fuer jede Fehlerart des Profil-Pruefers, die fehlerhafte
 * Zeile jeweils mit der Marke, dazu gueltige Faelle (E1, nur Kopf, 500 Begriffe, Umlaute, 128 Einheiten, die
 * unguenstigste Groesse). Ein Inhalt ist der Eintrag {@code begriffe} als Bytefolge.
 *
 * <p><b>Erwartung je Fall</b> ist die Menge {@code gemeint} der zulaessigen Gruende (leer = der Inhalt besteht):
 * <ul>
 * <li>Die Reihenfolge der Pruefung (Plan 1.3 Schritt 1 gegen Nachtrag zu T-1 Punkt 4: "prueft selbst und vor dem
 * Profil-Pruefer") ist fuer ein Produkt in T-3 zwei Moeglichkeiten. Lehnt der Profil-Pruefer ({@code ProfilLeser})
 * den Inhalt selbst ab, ist {@link Grund#PROFILPRUEFUNG} ein zulaessiger Grund; daneben steht der Grund der eigenen
 * Pruefung der Referenz ({@code FORM}, {@code BEGRIFF}, {@code ANZAHL}, {@code DOPPELT}, {@code KANONIK}). Beide
 * Gruende sind je Fall eingetragen. Lehnt der Profil-Pruefer den Inhalt nicht ab, gibt es genau einen Grund.</li>
 * <li>{@code PROFILPRUEFUNG} allein steht fuer Inhalte, die schon vor jeder Zerlegung scheitern: ueber 256 KiB,
 * kein gueltiges UTF-8, ein Steuerzeichen ausser Tabulator, eine Zeile ueber 512 Zeichen.</li>
 * <li>Der Pruefstand belegt die Eintraege dreifach ({@code BegriffePruefstandTest}): die Referenz liefert den
 * eigenen Grund, der Profil-Pruefer lehnt genau die Faelle mit {@code PROFILPRUEFUNG} in der Menge ab, und jeder
 * Fall mit Marke enthaelt die Marke in seinen Bytes.</li>
 * </ul>
 *
 * <p>Fall-IDs: {@code G-} gueltig, {@code PP-} Profilpruefung allein, {@code FO-} engere Form, {@code BE-} Begriff,
 * {@code AN-} Anzahl, {@code DO-} doppelt, {@code KA-} Kanonik, {@code MA-} mit Marke in der fehlerhaften Zeile.
 * Meldungen nennen nur die ID. Ab Abnahme von T-2 ist die Klasse eingefroren (Plan, Kapitel 6.2).
 */
public final class BegriffeInhaltFaelle {

    /**
     * Ein Fall.
     *
     * @param id       Fall-ID, die einzige Angabe in Testmeldungen
     * @param inhalt   die Bytes des Eintrags
     * @param gemeint  die zulaessigen Gruende (leer: der Inhalt besteht)
     * @param mitMarke ob die fehlerhafte Zeile die Marke enthaelt (AK-8)
     */
    public record Fall(String id, byte[] inhalt, Set<Grund> gemeint, boolean mitMarke) {

        /** Besteht der Inhalt? */
        public boolean gueltig() {
            return gemeint.isEmpty();
        }

        /** Nur die ID, nie der Inhalt. */
        @Override
        public String toString() {
            return "Fall[" + id + "]";
        }
    }

    private static final String KOPF = EigeneBegriffeTestdaten.KOPF;
    private static final String M = EigeneBegriffeTestdaten.MARKE;
    private static final String OE = String.valueOf((char) 0xF6);
    private static final String AE = String.valueOf((char) 0xE4);
    private static final String SZ = String.valueOf((char) 0xDF);
    private static final String FETT_A = new String(Character.toChars(0x1D400));
    private static final String NBSP = String.valueOf((char) 0xA0);
    private static final String CJK = String.valueOf((char) 0x4E00);

    /** Gemeinsamer gueltiger Rumpf der Fehlerart-Faelle. */
    private static final String BASIS = KOPF + abschnitt("PROGRAMM", "Programm", "Gueltig");

    private static final List<String> EINGEBAUTE = List.of("PFAD", "EMAIL", "IP", "URL", "IK", "LANR", "KVNR", "BSNR",
            "PASSWORT", "TOKEN", "TEXT");

    private static final List<Fall> FAELLE = baue();

    private BegriffeInhaltFaelle() {
    }

    /** Alle Faelle in fester Reihenfolge (unveraenderlich). */
    public static List<Fall> faelle() {
        return FAELLE;
    }

    // ------------------------------------------------------------------ Bausteine

    /** Ein Abschnitt in kanonischer Form. */
    private static String abschnitt(String typ, String anzeige, String... woerter) {
        return abschnittMit(typ, anzeige, "", woerter);
    }

    /** Ein Abschnitt in kanonischer Form mit zusaetzlichen Zeilen nach {@code schreibweise}. */
    private static String abschnittMit(String typ, String anzeige, String extra, String... woerter) {
        StringBuilder b = new StringBuilder();
        b.append('[').append(typ).append("]\nanzeige = ").append(anzeige).append("\nstufe = sicher\n");
        b.append("schreibweise = egal\n").append(extra);
        for (String w : woerter) {
            b.append("wort = ").append(w).append('\n');
        }
        return b.toString();
    }

    private static byte[] b(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] bytes(byte[]... teile) {
        int n = 0;
        for (byte[] t : teile) {
            n += t.length;
        }
        byte[] aus = new byte[n];
        int pos = 0;
        for (byte[] t : teile) {
            System.arraycopy(t, 0, aus, pos, t.length);
            pos += t.length;
        }
        return aus;
    }

    private static byte[] roh(int... werte) {
        byte[] aus = new byte[werte.length];
        for (int i = 0; i < werte.length; i++) {
            aus[i] = (byte) werte[i];
        }
        return aus;
    }

    private static Set<Grund> menge(Grund... gruende) {
        Set<Grund> m = EnumSet.noneOf(Grund.class);
        m.addAll(List.of(gruende));
        return Set.copyOf(m);
    }

    private static void gueltig(List<Fall> f, String id, byte[] inhalt) {
        f.add(new Fall(id, inhalt, Set.of(), false));
    }

    /** Ein Fall, den nur die eigene Pruefung ablehnt (der Profil-Pruefer laedt ihn). */
    private static void nurEigen(List<Fall> f, String id, Grund grund, byte[] inhalt) {
        f.add(new Fall(id, inhalt, menge(grund), false));
    }

    /** Ein Fall, den auch der Profil-Pruefer ablehnt: zulaessig sind PROFILPRUEFUNG und der eigene Grund. */
    private static void beide(List<Fall> f, String id, Grund grund, byte[] inhalt) {
        f.add(new Fall(id, inhalt, menge(Grund.PROFILPRUEFUNG, grund), false));
    }

    /** Ein Fall, der vor jeder Zerlegung scheitert. */
    private static void vorab(List<Fall> f, String id, byte[] inhalt) {
        f.add(new Fall(id, inhalt, menge(Grund.PROFILPRUEFUNG), false));
    }

    private static void mitMarke(List<Fall> f, String id, Set<Grund> gemeint, byte[] inhalt) {
        f.add(new Fall(id, inhalt, gemeint, true));
    }

    private static String viele(String praefix, int anzahl) {
        String[] liste = new String[anzahl];
        for (int i = 0; i < anzahl; i++) {
            liste[i] = praefix + i + "Q";
        }
        return abschnitt("PROGRAMM", "Programm", liste);
    }

    // ------------------------------------------------------------------ Katalog

    private static List<Fall> baue() {
        List<Fall> f = new ArrayList<>();
        gueltige(f);
        vorabFaelle(f);
        formFaelle(f);
        begriffFaelle(f);
        anzahlUndDoppelte(f);
        kanonikFaelle(f);
        markeFaelle(f);
        Set<String> ids = new HashSet<>();
        for (Fall fall : f) {
            if (!ids.add(fall.id())) {
                throw new IllegalStateException("Fall-ID doppelt");
            }
        }
        return List.copyOf(f);
    }

    private static void gueltige(List<Fall> f) {
        gueltig(f, "G-01", EigeneBegriffeTestdaten.e1());
        gueltig(f, "G-02", EigeneBegriffeTestdaten.nurKopf());
        gueltig(f, "G-03", EigeneBegriffeTestdaten.inhalt500());
        gueltig(f, "G-04", EigeneBegriffeTestdaten.inhalt500OhneTicketwoerter());
        gueltig(f, "G-05", b(KOPF + abschnitt("HOST", "Server", "Stra" + SZ + "e", "STRASSE")
                + abschnitt("PROGRAMM", "Programm", "Gr" + OE + SZ + "enordnung", "St" + AE + "dtetag",
                        "Gro" + SZ + "kopf")));
        gueltig(f, "G-06", b(KOPF + abschnitt("BEGRIFF", "Sonstiger Begriff", "a".repeat(128))));
        gueltig(f, "G-07", b(KOPF + abschnitt("BEGRIFF", "Sonstiger Begriff", FETT_A.repeat(64))));
        gueltig(f, "G-08", b(KOPF + abschnitt("BEGRIFF", "Sonstiger Begriff", "Abc")));
        gueltig(f, "G-09", b(KOPF + abschnitt("HOST", "Server", "SRV-APP07")
                + abschnitt("KONTO", "Konto", "svc_abr_export") + abschnitt("PROGRAMM", "Programm", "Sommer2026")));
        gueltig(f, "G-10", b(KOPF + abschnitt("BEGRIFF", "Sonstiger Begriff", "Lindwurm", "Quantenzirkel")
                + abschnitt("HOST", "Server", "SRV-APP07", "SRV-FS09")
                + abschnitt("KONTO", "Konto", "svc_abr_export", "svc_mail_sync")
                + abschnitt("PROGRAMM", "Programm", "ArvisPro", "Tulpenfeld")
                + abschnitt("PROJEKT", "Projekt", "ProjektMerkur", "ProjektOrion")
                + abschnitt("ROLLE", "Rolle", "Zwirnmeister", "Kupferlotse7")));
        gueltig(f, "G-11", ungeunstigsteGroesse());
        gueltig(f, "G-12", b(KOPF + abschnitt("BEGRIFF", "Sonstiger Begriff", "_abc", "a-b", "x1_")));
        gueltig(f, "G-13", b(KOPF + abschnitt("BEGRIFF", "X".repeat(40), "Eins") + abschnitt("HOST", "Server-2",
                "Zwei") + abschnitt("PROGRAMM", "Sonstiger Begriff 2", "Drei")));
        gueltig(f, "G-14", b(KOPF + abschnitt("A" + "B".repeat(31), "Lang", "Viertel") + abschnitt("X", "Kurz",
                "Achtel")));
        gueltig(f, "G-15", b(KOPF + abschnitt("BEGRIFF", "Sonstiger Begriff", "Stra" + SZ + "e", "STRASSE")));
        gueltig(f, "G-16", b(KOPF + abschnitt("BEGRIFF", "Sonstiger Begriff", "Cafe" + (char) 0x301)));
        gueltig(f, "G-17", b(KOPF + abschnitt("BEGRIFF", "Sonstiger Begriff", "a" + FETT_A + "b")));
        gueltig(f, "G-18", b(KOPF + abschnitt("HOST", "Server", "Fuenf", "Sechs", "Sieben", "Acht")));
        // zwei Zeichen ausserhalb der Grundebene in einem Wort, einmal nebeneinander, einmal getrennt
        gueltig(f, "G-21", b(KOPF + abschnitt("BEGRIFF", "Sonstiger Begriff", "a" + FETT_A + FETT_A + "b",
                "x" + FETT_A + "y" + FETT_A)));
        // Woerter, die Schluesselwoerter, Typnamen oder Platzhalterteile sind, bestehen als Begriff
        gueltig(f, "G-22", b(KOPF + abschnitt("BEGRIFF", "Sonstiger Begriff", "wort", "profil-name",
                "profil-version", "stufe", "anzeige")));
        gueltig(f, "G-23", b(KOPF + abschnitt("BEGRIFF", "Sonstiger Begriff", "PROGRAMM", "HOST_1", "TEXT",
                "DBDIENST", "PFAD")));
        gueltig(f, "G-24", b(KOPF + abschnitt("HOST", "Server", "HOST") + abschnitt("PROGRAMM", "Programm",
                "PROGRAMM")));
    }

    /** 500 Abschnitte mit je einem Wort aus 128 Zeichen zu drei Byte: die groesste Datei, die bestehen kann. */
    private static byte[] ungeunstigsteGroesse() {
        StringBuilder s = new StringBuilder(KOPF);
        for (int i = 0; i < 500; i++) {
            String typ = "TYP" + (i < 10 ? "00" : i < 100 ? "0" : "") + i;
            String wort = CJK.repeat(127) + (char) (0x4E00 + 1 + i);
            s.append(abschnitt(typ, "X".repeat(40), wort));
        }
        return b(s.toString());
    }

    /** Inhalte, die vor jeder Zerlegung scheitern: nur PROFILPRUEFUNG. */
    private static void vorabFaelle(List<Fall> f) {
        byte[] e1 = EigeneBegriffeTestdaten.e1();
        byte[] ungueltig = e1.clone();
        ungueltig[e1.length - 3] = (byte) 0xFF;
        vorab(f, "PP-01", ungueltig);
        StringBuilder gross = new StringBuilder(KOPF);
        String zeile = "# " + "x".repeat(500) + "\n";
        while (gross.length() <= BegriffePruefstand.MAX_BYTES) {
            gross.append(zeile);
        }
        gross.append(abschnitt("PROGRAMM", "Programm", "ArvisPro"));
        vorab(f, "PP-02", b(gross.toString()));
        vorab(f, "PP-03", b(KOPF + "[PROGRAMM]\nanzeige = Programm\nstufe = sicher\nschreibweise = egal\nwort = Arvis"
                + (char) 1 + "Pro\n"));
        vorab(f, "PP-04", b(KOPF + "[PROGRAMM]\nanzeige = Programm\nstufe = sicher\nschreibweise = egal\nwort = Arvis"
                + (char) 0x85 + "Pro\n"));
        vorab(f, "PP-05", b(KOPF + "[PROGRAMM]\nanzeige = Programm\nstufe = sicher\nschreibweise = egal\nwort = Arvis\r"
                + "Pro\n"));
        vorab(f, "PP-06", b(KOPF + "# " + "x".repeat(511) + "\n" + abschnitt("PROGRAMM", "Programm", "ArvisPro")));
        vorab(f, "PP-07", bytes(e1, roh(0)));
        vorab(f, "PP-08", bytes(e1, roh(0xC0, 0x80), b("\n")));
        vorab(f, "PP-09", bytes(e1, roh(0xED, 0xA0, 0x80), b("\n")));
        vorab(f, "PP-10", b(E1_MIT_CR));
        vorab(f, "PP-11", bytes(e1, roh(0xC3)));
        vorab(f, "PP-12", bytes(e1, roh(0xF4, 0x90, 0x80, 0x80), b("\n")));
    }

    private static final String E1_MIT_CR = "profil-version = 1\rprofil-name = Eigene Begriffe\r[PROGRAMM]\r"
            + "anzeige = Programm\rstufe = sicher\rschreibweise = egal\rwort = ArvisPro\r";

    /** Verletzungen der engeren Form: nur wort-Eintraege, nur erlaubte Typen, Kopf, stufe und schreibweise. */
    private static void formFaelle(List<Fall> f) {
        String sec = "[PROGRAMM]\nanzeige = Programm\n";
        // Der Profil-Pruefer laedt diese Inhalte; erst die engere Form lehnt sie ab
        nurEigen(f, "FO-01", Grund.FORM, b(KOPF + abschnittMit("PROGRAMM", "Programm", "praefix = svc_\n",
                "ArvisPro")));
        nurEigen(f, "FO-02", Grund.FORM, b(KOPF + abschnittMit("PROGRAMM", "Programm", "muster = ABR_*\n",
                "ArvisPro")));
        nurEigen(f, "FO-03", Grund.FORM, b(KOPF + abschnittMit("PROGRAMM", "Programm", "kontext = Schema\n",
                "ArvisPro")));
        nurEigen(f, "FO-04", Grund.FORM, b(KOPF + abschnittMit("PROGRAMM", "Programm", "ausser = abc\n",
                "ArvisPro")));
        nurEigen(f, "FO-05", Grund.FORM, b(KOPF + sec + "stufe = wahrscheinlich\nschreibweise = egal\n"
                + "wort = ArvisPro\n"));
        nurEigen(f, "FO-06", Grund.FORM, b(KOPF + sec + "stufe = fraglich\nschreibweise = egal\nwort = ArvisPro\n"));
        nurEigen(f, "FO-07", Grund.FORM, b(KOPF + sec + "stufe = sicher\nschreibweise = genau\nwort = ArvisPro\n"));
        nurEigen(f, "FO-08", Grund.FORM, b(KOPF + sec + "stufe = sicher\nschreibweise = gross\nwort = ArvisPro\n"));
        nurEigen(f, "FO-09", Grund.FORM, b("profil-version = 1\nprofil-name = Beispiel-KV\n"
                + abschnitt("PROGRAMM", "Programm", "ArvisPro")));
        nurEigen(f, "FO-10", Grund.FORM, b("profil-version = 1\nprofil-name = Eigene begriffe\n"
                + abschnitt("PROGRAMM", "Programm", "ArvisPro")));
        nurEigen(f, "FO-11", Grund.FORM, b("profil-version = 1\nprofil-name = Eigene Begriffe 2\n"
                + abschnitt("PROGRAMM", "Programm", "ArvisPro")));
        nurEigen(f, "FO-12", Grund.FORM, b(KOPF + abschnitt("DBDIENST", "Datenbankdienst", "OraProd")));
        nurEigen(f, "FO-13", Grund.FORM, b(KOPF + sec + "wort = ArvisPro\n"));
        nurEigen(f, "FO-14", Grund.FORM, b(KOPF + sec + "schreibweise = egal\nwort = ArvisPro\n"));
        nurEigen(f, "FO-15", Grund.FORM, b(KOPF + sec + "stufe = sicher\nwort = ArvisPro\n"));
        nurEigen(f, "FO-16", Grund.FORM, b(KOPF + abschnitt("DBDIENST", "Datenbankdienst", "OraProd")
                + abschnitt("PROGRAMM", "Programm", "ArvisPro")));
        // Der Profil-Pruefer lehnt auch diese Inhalte ab
        beide(f, "FO-17", Grund.FORM, b(KOPF + abschnittMit("PROGRAMM", "Programm", "domaene = KVBSP\n",
                "ArvisPro")));
        beide(f, "FO-18", Grund.FORM, b(KOPF + abschnittMit("PROGRAMM", "Programm", "unbekannt = x\n", "ArvisPro")));
        for (int i = 0; i < EINGEBAUTE.size(); i++) {
            beide(f, "FO-" + (19 + i), Grund.FORM, b(KOPF + abschnitt(EINGEBAUTE.get(i), "Typ", "ArvisPro")));
        }
        beide(f, "FO-30", Grund.FORM, b(KOPF + abschnitt("Programm", "Programm", "ArvisPro")));
        beide(f, "FO-31", Grund.FORM, b(KOPF + abschnitt("A" + "B".repeat(32), "Programm", "ArvisPro")));
        beide(f, "FO-32", Grund.FORM, b(KOPF + "[]\nanzeige = Programm\nstufe = sicher\nschreibweise = egal\n"
                + "wort = ArvisPro\n"));
        beide(f, "FO-33", Grund.FORM, b(BASIS + abschnitt("PROGRAMM", "Programm", "Zweites")));
        beide(f, "FO-34", Grund.FORM, b(KOPF + "[PROGRAMM]\nanzeige = Programm\nstufe = sicher\n"
                + "schreibweise = egal\n"));
        beide(f, "FO-35", Grund.FORM, b(KOPF + "wort = ArvisPro\n" + abschnitt("PROGRAMM", "Programm", "Zweites")));
        beide(f, "FO-36", Grund.FORM, b(KOPF + "keine Gleichheitszeichen\n" + abschnitt("PROGRAMM", "Programm",
                "ArvisPro")));
        beide(f, "FO-37", Grund.FORM, b("profil-version = 2\nprofil-name = Eigene Begriffe\n"
                + abschnitt("PROGRAMM", "Programm", "ArvisPro")));
        beide(f, "FO-38", Grund.FORM, b("profil-name = Eigene Begriffe\n" + abschnitt("PROGRAMM", "Programm",
                "ArvisPro")));
        beide(f, "FO-39", Grund.FORM, b("profil-version = 1\n" + abschnitt("PROGRAMM", "Programm", "ArvisPro")));
        beide(f, "FO-40", Grund.FORM, b(KOPF + "profil-version = 1\n" + abschnitt("PROGRAMM", "Programm",
                "ArvisPro")));
        beide(f, "FO-41", Grund.FORM, b(KOPF + abschnittMit("PROGRAMM", "Programm", "stufe = sicher\n",
                "ArvisPro")));
        beide(f, "FO-42", Grund.FORM, b(KOPF + sec + "stufe = sicher\nschreibweise = egal\nanzeige = Zwei\n"
                + "wort = ArvisPro\n"));
        beide(f, "FO-43", Grund.FORM, b(KOPF + abschnitt("PROGRAMM", "<b>x</b>", "ArvisPro")));
        beide(f, "FO-44", Grund.FORM, b(KOPF + abschnitt("PROGRAMM", "X".repeat(41), "ArvisPro")));
        beide(f, "FO-45", Grund.FORM, b(KOPF + abschnitt("PROGRAMM", "", "ArvisPro")));
        beide(f, "FO-46", Grund.FORM, b(KOPF + abschnittMit("PROGRAMM", "Programm", "stufe = " + M + "\n",
                "ArvisPro")));
        beide(f, "FO-47", Grund.FORM, b(KOPF + abschnitt("PROGRAMM", "Programm", "ArvisPro") + "profil-version = 1\n"));
        beide(f, "FO-48", Grund.FORM, b(KOPF + abschnitt("PROGRAMM", "Programm", "ArvisPro")
                + "Wort = Zweites\n"));
        beide(f, "FO-49", Grund.FORM, b(""));
        beide(f, "FO-50", Grund.FORM, b("\n"));
        beide(f, "FO-51", Grund.FORM, b("# nur ein Kommentar\n"));
        beide(f, "FO-52", Grund.FORM, b(abschnitt("PROGRAMM", "Programm", "ArvisPro")));
    }

    /** Verletzungen der Begriffsregel (Plan 1.4, Anforderung AK-17, AK-18). */
    private static void begriffFaelle(List<Fall> f) {
        // Der Profil-Pruefer laedt diese Woerter
        nurEigen(f, "BE-01", Grund.BEGRIFF, wort("48213"));
        nurEigen(f, "BE-02", Grund.BEGRIFF, wort("2026"));
        nurEigen(f, "BE-03", Grund.BEGRIFF, wort("12_34"));
        nurEigen(f, "BE-04", Grund.BEGRIFF, wort("___"));
        nurEigen(f, "BE-05", Grund.BEGRIFF, wort(FETT_A.repeat(65)));
        nurEigen(f, "BE-06", Grund.BEGRIFF, wort(FETT_A.repeat(128)));
        nurEigen(f, "BE-07", Grund.BEGRIFF, wort("a".repeat(100) + FETT_A.repeat(15) + "b"));
        // Der Profil-Pruefer lehnt auch diese Woerter ab
        beide(f, "BE-08", Grund.BEGRIFF, wort("Ab"));
        beide(f, "BE-09", Grund.BEGRIFF, wort("---"));
        beide(f, "BE-10", Grund.BEGRIFF, wort("-ArvisPro"));
        beide(f, "BE-11", Grund.BEGRIFF, wort("ArvisPro-"));
        beide(f, "BE-12", Grund.BEGRIFF, wort("Arvis Pro"));
        beide(f, "BE-13", Grund.BEGRIFF, wort("Arvis.Pro"));
        beide(f, "BE-14", Grund.BEGRIFF, wort("Arvis/Pro"));
        beide(f, "BE-15", Grund.BEGRIFF, wort("Arvis\\Pro"));
        beide(f, "BE-16", Grund.BEGRIFF, wort("Arvis:Pro"));
        beide(f, "BE-17", Grund.BEGRIFF, wort("Arvis\"Pro"));
        beide(f, "BE-18", Grund.BEGRIFF, wort("Arvis,Pro"));
        beide(f, "BE-19", Grund.BEGRIFF, wort("Arvis(Pro"));
        beide(f, "BE-20", Grund.BEGRIFF, wort("a".repeat(129)));
        beide(f, "BE-21", Grund.BEGRIFF, wort(""));
        beide(f, "BE-22", Grund.BEGRIFF, wort("Arvis" + NBSP + "Pro"));
        beide(f, "BE-23", Grund.BEGRIFF, wort("Arvis\tPro"));
        beide(f, "BE-24", Grund.BEGRIFF, wort("ArvisPro # Kommentar"));
        beide(f, "BE-25", Grund.BEGRIFF, wort("<b>x</b>"));
        beide(f, "BE-26", Grund.BEGRIFF, wort("Arvis" + (char) 0x200B + "Pro"));
        // Ein einzelnes Ersatzzeichen ist kein UTF-8: der Inhalt scheitert schon an der Pruefung der Bytes
        vorab(f, "BE-27", wortRoh(roh(0xED, 0xA0, 0x80), "Pro"));
        vorab(f, "BE-31", wortRoh(roh(0xED, 0xB0, 0x80), "Pro"));
        beide(f, "BE-32", Grund.BEGRIFF, wort("[[HOST_1]]"));
        beide(f, "BE-33", Grund.BEGRIFF, wort("[abc"));
        beide(f, "BE-34", Grund.BEGRIFF, wort("abc]"));
        beide(f, "BE-28", Grund.BEGRIFF, wort("a'b"));
        beide(f, "BE-29", Grund.BEGRIFF, wort("--ab"));
        beide(f, "BE-30", Grund.BEGRIFF, wort("Arvis=Pro"));
    }

    /** Ein Wort mit einer rohen Bytefolge vorn (zum Beispiel ein einzelnes Ersatzzeichen, das UTF-8 nicht kennt). */
    private static byte[] wortRoh(byte[] vorn, String rest) {
        return bytes(b(KOPF + "[PROGRAMM]\nanzeige = Programm\nstufe = sicher\nschreibweise = egal\nwort = "), vorn,
                b(rest + "\n"));
    }

    private static byte[] wort(String w) {
        return b(KOPF + "[PROGRAMM]\nanzeige = Programm\nstufe = sicher\nschreibweise = egal\nwort = " + w + "\n");
    }

    /** Mehr als 500 Begriffe und doppelte Begriffe (auch gefaltet, auch in zwei Abschnitten). */
    private static void anzahlUndDoppelte(List<Fall> f) {
        nurEigen(f, "AN-01", Grund.ANZAHL, b(KOPF + viele("WortNr", 501)));
        nurEigen(f, "AN-02", Grund.ANZAHL, b(KOPF + abschnitt("HOST", "Server", slice("HostNr", 0, 250))
                + abschnitt("PROGRAMM", "Programm", slice("ProgNr", 0, 251))));
        nurEigen(f, "AN-03", Grund.ANZAHL, b(KOPF + viele("WortNr", 1000)));
        nurEigen(f, "AN-04", Grund.ANZAHL, b(KOPF + abschnitt("BEGRIFF", "Sonstiger Begriff", slice("A", 0, 501))));
        gueltig(f, "G-19", b(KOPF + viele("WortNr", 500)));
        gueltig(f, "G-20", b(KOPF + viele("WortNr", 499)));
        beide(f, "DO-01", Grund.DOPPELT, b(KOPF + abschnitt("PROGRAMM", "Programm", "ArvisPro", "ArvisPro")));
        beide(f, "DO-02", Grund.DOPPELT, b(KOPF + abschnitt("PROGRAMM", "Programm", "ArvisPro", "ARVISPRO")));
        beide(f, "DO-03", Grund.DOPPELT, b(KOPF + abschnitt("HOST", "Server", "ArvisPro")
                + abschnitt("PROGRAMM", "Programm", "ArvisPro")));
        beide(f, "DO-04", Grund.DOPPELT, b(KOPF + abschnitt("HOST", "Server", "ARVISPRO")
                + abschnitt("PROGRAMM", "Programm", "arvisPro")));
        beide(f, "DO-05", Grund.DOPPELT, b(KOPF + abschnitt("BEGRIFF", "Sonstiger Begriff", "Stra" + SZ + "e",
                "STRA" + SZ + "E")));
        beide(f, "DO-06", Grund.DOPPELT, b(KOPF + abschnitt("PROGRAMM", "Programm", "Gr" + OE + SZ + "e",
                "GR" + (char) 0xD6 + SZ + "E")));
        beide(f, "DO-07", Grund.DOPPELT, b(KOPF + abschnitt("BEGRIFF", "Sonstiger Begriff", "Eins", "Zwei", "Drei",
                "zwei")));
    }

    private static String[] slice(String praefix, int von, int bis) {
        String[] liste = new String[bis - von];
        for (int i = von; i < bis; i++) {
            liste[i - von] = praefix + i + "Q";
        }
        return liste;
    }

    /** Inhalte, die nur von der Kanonik abgelehnt werden: Aufbau, Reihenfolge, Zeichen, Zeilenenden. */
    private static void kanonikFaelle(List<Fall> f) {
        String e1 = new String(EigeneBegriffeTestdaten.e1(), StandardCharsets.UTF_8);
        byte[] e1b = EigeneBegriffeTestdaten.e1();
        nurEigen(f, "KA-01", Grund.KANONIK, bytes(roh(0xEF, 0xBB, 0xBF), e1b));
        nurEigen(f, "KA-02", Grund.KANONIK, b(e1.replace("\n", "\r\n")));
        nurEigen(f, "KA-03", Grund.KANONIK, b(KOPF + "# Kommentar\n" + abschnitt("PROGRAMM", "Programm", "ArvisPro")));
        nurEigen(f, "KA-04", Grund.KANONIK, b(KOPF + "\n" + abschnitt("PROGRAMM", "Programm", "ArvisPro")));
        nurEigen(f, "KA-05", Grund.KANONIK, b("profil-name = Eigene Begriffe\nprofil-version = 1\n"
                + abschnitt("PROGRAMM", "Programm", "ArvisPro")));
        nurEigen(f, "KA-06", Grund.KANONIK, b(KOPF + "[PROGRAMM]\nstufe = sicher\nschreibweise = egal\n"
                + "wort = ArvisPro\n"));
        nurEigen(f, "KA-07", Grund.KANONIK, b(KOPF + abschnitt("PROGRAMM", "Programm", "ArvisPro")
                + abschnitt("HOST", "Server", "SRV-APP07")));
        nurEigen(f, "KA-08", Grund.KANONIK, b(e1.substring(0, e1.length() - 1)));
        nurEigen(f, "KA-09", Grund.KANONIK, b(e1 + "\n"));
        nurEigen(f, "KA-10", Grund.KANONIK, b(e1.replace("wort = ", "wort=")));
        nurEigen(f, "KA-11", Grund.KANONIK, b(e1.replace("wort = ", "wort =  ")));
        nurEigen(f, "KA-12", Grund.KANONIK, b(e1.replace("wort = ", "wort\t=\t")));
        nurEigen(f, "KA-13", Grund.KANONIK, b(e1.replace("wort = ArvisPro", "  wort = ArvisPro")));
        nurEigen(f, "KA-14", Grund.KANONIK, b(e1.replace("wort = ArvisPro", "wort = ArvisPro ")));
        nurEigen(f, "KA-15", Grund.KANONIK, b(KOPF + "[PROGRAMM]\nstufe = sicher\nanzeige = Programm\n"
                + "schreibweise = egal\nwort = ArvisPro\n"));
        nurEigen(f, "KA-16", Grund.KANONIK, b(KOPF + "[PROGRAMM]\nanzeige = Programm\nschreibweise = egal\n"
                + "stufe = sicher\nwort = ArvisPro\n"));
        nurEigen(f, "KA-17", Grund.KANONIK, b(KOPF + "# " + "x".repeat(510) + "\n"
                + abschnitt("PROGRAMM", "Programm", "ArvisPro")));
        nurEigen(f, "KA-18", Grund.KANONIK, b(e1 + "# Ende\n"));
        nurEigen(f, "KA-19", Grund.KANONIK, b("profil-version = 1\nprofil-name =  Eigene Begriffe\n"));
        nurEigen(f, "KA-20", Grund.KANONIK, b("profil-version = 1\nprofil-name = Eigene Begriffe"));
        nurEigen(f, "KA-21", Grund.KANONIK, b("profil-version = 1\r\nprofil-name = Eigene Begriffe\r\n"));
        nurEigen(f, "KA-22", Grund.KANONIK, b(KOPF + abschnitt("PROGRAMM", "Programm", "ArvisPro").replace("[PROGRAMM]",
                "[PROGRAMM] ")));
        nurEigen(f, "KA-23", Grund.KANONIK, b(KOPF + abschnitt("KONTO", "Konto", "svc_abr_export")
                + abschnitt("HOST", "Server", "SRV-APP07")));
        nurEigen(f, "KA-24", Grund.KANONIK, b(KOPF + abschnitt("PROGRAMM", " Programm", "ArvisPro")));
    }

    /** Je Fehlerart des Profil-Pruefers und je eigenem Grund ein Inhalt mit der Marke in der fehlerhaften Zeile. */
    private static void markeFaelle(List<Fall> f) {
        // DATEI_ZU_GROSS: die Marke steht am Anfang
        byte[] zuGross = new byte[BegriffePruefstand.MAX_BYTES + 1];
        java.util.Arrays.fill(zuGross, (byte) 'x');
        byte[] marke = b(M);
        System.arraycopy(marke, 0, zuGross, 0, marke.length);
        mitMarke(f, "MA-01", menge(Grund.PROFILPRUEFUNG), zuGross);
        mitMarke(f, "MA-02", menge(Grund.PROFILPRUEFUNG), bytes(b(BASIS + "praefix = " + M), roh(0xFF), b("\n")));
        mitMarke(f, "MA-03", menge(Grund.PROFILPRUEFUNG), b(BASIS + "# " + M.repeat(50) + "\n"));
        mitMarke(f, "MA-04", menge(Grund.PROFILPRUEFUNG, Grund.FORM), b(BASIS + M + " ohne Gleichheitszeichen\n"));
        mitMarke(f, "MA-05", menge(Grund.PROFILPRUEFUNG, Grund.FORM), b(BASIS + M + " = x\n"));
        mitMarke(f, "MA-06", menge(Grund.PROFILPRUEFUNG, Grund.FORM), b(BASIS + "domaene = " + M + "\n"));
        mitMarke(f, "MA-07", menge(Grund.PROFILPRUEFUNG, Grund.FORM), b(BASIS + "stufe = sicher\nstufe = " + M
                + "\n"));
        mitMarke(f, "MA-08", menge(Grund.PROFILPRUEFUNG, Grund.FORM), b(BASIS + "[ZWEITER]\nstufe = " + M
                + "\nwort = Zweites\n"));
        mitMarke(f, "MA-09", menge(Grund.PROFILPRUEFUNG, Grund.FORM), b("profil-version = " + M
                + "\nprofil-name = Eigene Begriffe\n" + abschnitt("PROGRAMM", "Programm", "Gueltig")));
        mitMarke(f, "MA-10", menge(Grund.PROFILPRUEFUNG, Grund.FORM), b(BASIS + "[" + M + "]\nwort = Zweites\n"));
        mitMarke(f, "MA-11", menge(Grund.PROFILPRUEFUNG, Grund.FORM), b(BASIS + "[PFAD]\nwort = " + M + "\n"));
        mitMarke(f, "MA-12", menge(Grund.PROFILPRUEFUNG, Grund.FORM), b(BASIS + "[PROGRAMM]\nwort = " + M + "\n"));
        mitMarke(f, "MA-13", menge(Grund.PROFILPRUEFUNG, Grund.FORM), b(BASIS + "[ZWEITER]\n# " + M
                + "\nstufe = sicher\n"));
        mitMarke(f, "MA-14", menge(Grund.PROFILPRUEFUNG, Grund.FORM), b(KOPF + "wort = " + M + "\n"
                + abschnitt("PROGRAMM", "Programm", "Gueltig")));
        mitMarke(f, "MA-15", menge(Grund.PROFILPRUEFUNG, Grund.BEGRIFF), b(BASIS + "wort = " + M
                + " # Programm\n"));
        mitMarke(f, "MA-16", menge(Grund.PROFILPRUEFUNG, Grund.DOPPELT), b(BASIS + "wort = " + M + "\nwort = " + M
                + "\n"));
        String[] viele = new String[2001];
        for (int i = 0; i < 2000; i++) {
            viele[i] = "Eintrag" + i;
        }
        viele[2000] = M;
        mitMarke(f, "MA-17", menge(Grund.PROFILPRUEFUNG, Grund.ANZAHL), b(KOPF + abschnitt("PROGRAMM", "Programm",
                viele)));
        // Die eigene Pruefung allein
        mitMarke(f, "MA-18", menge(Grund.FORM), b(BASIS + "praefix = " + M + "\n"));
        mitMarke(f, "MA-19", menge(Grund.PROFILPRUEFUNG, Grund.BEGRIFF), b(BASIS + "wort = " + M + ".x\n"));
        String[] fast = new String[501];
        for (int i = 0; i < 500; i++) {
            fast[i] = "WortNr" + i + "Q";
        }
        fast[500] = M;
        mitMarke(f, "MA-20", menge(Grund.ANZAHL), b(KOPF + abschnitt("PROGRAMM", "Programm", fast)));
        mitMarke(f, "MA-21", menge(Grund.KANONIK), b(BASIS + "# " + M + "\n"));
        mitMarke(f, "MA-22", menge(Grund.FORM), b(KOPF + "[PROGRAMM]\nanzeige = " + M + "\nstufe = wahrscheinlich\n"
                + "schreibweise = egal\nwort = Gueltig\n"));
        mitMarke(f, "MA-23", menge(Grund.FORM), b("profil-version = 1\nprofil-name = " + M + "\n"
                + abschnitt("PROGRAMM", "Programm", "Gueltig")));
        mitMarke(f, "MA-24", menge(Grund.PROFILPRUEFUNG, Grund.BEGRIFF), b(BASIS + "wort = -" + M + "\n"));
    }
}
