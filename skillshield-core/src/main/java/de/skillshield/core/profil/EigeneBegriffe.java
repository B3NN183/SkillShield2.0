package de.skillshield.core.profil;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.recognizer.Recognizer;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Eigene Begriffe (Feature eigene-begriffe, Plan Kapitel 1.3 bis 1.5): der Inhalt des Tresor-Eintrags
 * {@code begriffe}, seine Pruefung, der Aufbau, die Begriffsregel fuer eine Markierung und der Erkenner. Die Klasse
 * greift weder auf Dateien noch auf das Netz zu und kennt keinen Tresor; sie bekommt und liefert Bytes.
 *
 * <h2>Ort und Form (D-1, D-2)</h2>
 * Die Begriffe liegen nur im Tresor (D-1); dieses Paket hat keine Lese- oder Schreibstelle. Der Inhalt ist das
 * Profilformat in einer festen, engeren Form, genau so vom Programm geschrieben (UTF-8 ohne Byte-Order-Mark, Zeilenende
 * LF, keine Leerzeilen, keine Kommentare): die Kopfzeilen {@code profil-version = 1} und
 * {@code profil-name = Eigene Begriffe}, dann je Typ ein Abschnitt (Abschnitte nach Typname aufsteigend) mit den
 * Zeilen {@code anzeige}, {@code stufe = sicher}, {@code schreibweise = egal} und je Begriff einer Zeile
 * {@code wort = ...} in der Reihenfolge des Merkens. Es gibt keine Arten {@code praefix}, {@code muster},
 * {@code domaene} und keine Optionen {@code kontext}, {@code ausser}. Kein Abschnitt traegt einen eingebauten Typnamen
 * oder {@code DBDIENST}.
 *
 * <h2>Pruefung (D-2, D-9)</h2>
 * {@link #lesen(byte[])} prueft ganz oder gar nicht, allein und ohne den Profil-Pruefer: Der Profil-Pruefer
 * ({@code ProfilLeser.lesen}) wird <b>nicht</b> aufgerufen (nur seine paketinterne UTF-8-Dekodierung wird benutzt).
 * Grund ist die Mindestlaenge eines Begriffs: Sie zaehlt hier wie beim Merken UTF-16-Einheiten (mindestens drei), der
 * Profil-Pruefer zaehlt Codepoints; ein Wort aus zwei Zeichen ausserhalb der Grundebene ist hier gueltig (Katalogfall
 * M-21 des Pruefstands), der Profil-Pruefer lehnte es ab. Der Eintrag muss daher nicht von {@code ProfilLeser}
 * ladbar sein. Die eigene Pruefung prueft jedes Teil einzeln: mehr als 256 KiB, ungueltiges UTF-8, Steuerzeichen und
 * Zeilen ueber 512 Zeichen; Form (nur die erlaubten Zeilen, je einmal, nur die Werte {@code sicher} und
 * {@code egal}); jeder Begriff nach der Begriffsregel (Wortlaenge hoechstens 128 UTF-16-Einheiten); hoechstens 500
 * Begriffe; kein Begriff (gefaltet) zweimal; am Ende muessen die Bytes <b>gleich der kanonischen Form</b> sein, die aus
 * den geprueften Abschnitten neu gebaut wird (Kopfreihenfolge, Sortierung, kein BOM, kein CR). Sie ist sonst in jeder
 * Hinsicht strenger als der Profil-Pruefer. Nach aussen gibt es nur "gueltig" oder "nicht lesbar", ohne Zeile und
 * ohne Inhalt (D-14). Paketintern nennt {@link Grund} den Grund (nur fuer Tests).
 *
 * <p>Groesse: Ueberschritte ein Inhalt beim Merken 256 KiB (nur im Extremfall sehr vieler Abschnitte mit langen
 * Namen), wirft {@link #mitBegriff} {@code IllegalArgumentException("begriff")}, und der Stand bleibt unveraendert.
 *
 * <h2>Begriffsregel (D-3)</h2>
 * Ein Begriff ist ein einzelnes ganzes Wort im Sinn des Profils (Wortzeichen: Buchstabe, Ziffer, {@code _},
 * {@code -}, kombinierende Zeichen), 3 bis 128 UTF-16-Einheiten lang, mit mindestens einem Buchstaben, ohne
 * Bindestrich am Anfang oder Ende. {@link #pruefeMarkierung(String, int, int)} prueft eine Markierung im Text: der
 * Leerraum an den Raendern wird abgeschnitten; die Markierung muss im Text ein ganzes Wort im Sinn des Erkenners
 * sein, ein Wortteil wird abgelehnt. Was angenommen wird, findet der Erkenner an derselben Stelle wieder. Es gibt
 * keine Woerterbuchpruefung (G-4).
 *
 * <h2>Erkenner (D-4)</h2>
 * {@link #erkenner()} baut einen Erkenner der Wortregel des Profils ({@link ProfilErkenner}): immer nur ein ganzes
 * Wort, Schreibweise {@code egal} (Faltung je Codepoint), Stufe sicher (0,95), Quelle {@value #QUELLE}, Typ der
 * gewaehlten Art. Er steht in {@code ProfilScanner} als letzte Stufe und wirkt nur in den Luecken.
 *
 * <h2>Bekannte Grenzen (je ein Test {@code bekannteGrenze...} in {@code BegriffeGrenzenTest})</h2>
 * <ul>
 * <li>G-1: Nur ganze Einzelwoerter; Wortgruppen mit Leerzeichen lassen sich nicht merken.</li>
 * <li>G-2: Der Fund endet am ersten Nicht-Wortzeichen ({@code ArvisPro.exe}); {@code ArvisPro-Server} wird von
 * {@code ArvisPro} nicht erfasst.</li>
 * <li>G-3: Ein Begriff in einem frueheren Fund (Pfad, URL, E-Mail, Server) geht dort auf.</li>
 * <li>G-4: Kein Woerterbuch; ein gemerktes Alltagswort wird ueberall ersetzt.</li>
 * <li>G-6: {@code egal} ist einfache Kleinschreibung je Codepoint; {@code ss} ist nicht das scharfe S.</li>
 * <li>G-7: Der Eintrag gehoert dem Programm; jeder Inhalt, der die enge Form verletzt, ist nicht lesbar.</li>
 * <li>G-10: Nur Text im Scan (Methode {@code scan(String)}); Dateien und Screenshots gibt es nicht.</li>
 * <li>G-11: Ueberlappt ein Begriff einen frueheren Fund nur teilweise, bleibt der fruehere Fund unveraendert und
 * das Stueck ausserhalb mit dem Typ des Begriffs.</li>
 * </ul>
 * G-5, G-8, G-9 und G-12 betreffen die Oberflaeche und den Tresor.
 *
 * <p>Alle Objekte sind unveraenderlich. Kein {@code toString()}, keine Meldung und keine Ausnahme nennt einen Begriff,
 * einen Typ- oder Anzeigenamen oder eine Zeile des Inhalts. Es gibt keinen regulaeren Ausdruck. Die Kodierung nach
 * UTF-8 ist von Hand geschrieben (der Kern benutzt keine Ein-/Ausgabe-Pakete des JDK).
 */
public final class EigeneBegriffe {

    /** Die Quelle der Funde aus eigenen Begriffen. */
    public static final String QUELLE = "eigener-begriff";
    /** Der Profilname im Kopf des Eintrags. */
    public static final String PROFILNAME = "Eigene Begriffe";
    /** Hoechste Zahl der Begriffe (D-11). */
    public static final int MAX_BEGRIFFE = 500;
    /** Kleinste Laenge eines Begriffs in UTF-16-Einheiten. */
    public static final int MIN_ZEICHEN = 3;
    /** Groesste Laenge eines Begriffs in UTF-16-Einheiten. */
    public static final int MAX_ZEICHEN = 128;

    /** Groesse, die ein Eintrag nicht ueberschreiten darf (256 KiB; der Tresor nimmt mehr an). */
    static final int MAX_BYTES = ProfilLeser.MAX_BYTES;

    private static final int MAX_ZEILE = ProfilLeser.MAX_ZEILE;
    private static final int MAX_ANZEIGE = 40;
    private static final int BOM_LAENGE = 3;
    private static final String KOPF = "profil-version = 1\nprofil-name = " + PROFILNAME + "\n";
    /**
     * Eingebaute Typen, {@code TEXT} und {@code DBDIENST}: nie der Typ eines eigenen Begriffs (D-5). Spiegelt die
     * eingebauten Typen von {@code ProfilLeser} (dort privat) plus {@code DBDIENST}.
     */
    private static final Set<String> VERBOTENE_TYPEN = Set.of("PFAD", "EMAIL", "IP", "URL", "IK", "LANR", "KVNR",
            "BSNR", "PASSWORT", "TOKEN", "TEXT", "DBDIENST");
    private static final EigeneBegriffe LEER = new EigeneBegriffe(List.of());

    /** Ein gemerkter Begriff; {@code toString()} nennt keinen Inhalt. */
    public record Begriff(String wort, String typ, String anzeige) {
        @Override
        public String toString() {
            return "Begriff";
        }
    }

    /** Warum eine Markierung oder ein neues Wort abgelehnt wird (Plan 1.4). */
    public enum Ablehnung {
        LEER, MEHRERE_WOERTER, UNZULAESSIGES_ZEICHEN, ZU_KURZ, ZU_LANG, KEIN_BUCHSTABE, BINDESTRICH_AM_RAND,
        WORTTEIL, BEREITS_GEMERKT, GRENZE_ERREICHT
    }

    /** Bereich nach dem Abschneiden des Leerraums und die Ablehnung; {@code toString()} nennt nur Zahlen. */
    public record Markierung(int start, int ende, Optional<Ablehnung> ablehnung) {
        @Override
        public String toString() {
            return "Markierung[start=" + start + ", ende=" + ende + ", ablehnung="
                    + ablehnung.map(Enum::name).orElse("keine") + "]";
        }
    }

    /** Der Grund, aus dem ein Inhalt abgelehnt wird (nur fuer Tests). */
    enum Grund {
        GUELTIG, PROFILPRUEFUNG, FORM, BEGRIFF, ANZAHL, DOPPELT, KANONIK
    }

    /** Ein Abschnitt: Typ, Anzeigename und die Woerter in Merkreihenfolge. */
    private record Gruppe(String typ, String anzeige, List<String> woerter) {
    }

    private record Geparst(Grund grund, List<Gruppe> gruppen) {
    }

    private final List<Gruppe> gruppen;
    private final List<Begriff> begriffe;
    private final Set<String> gefaltet;

    private EigeneBegriffe(List<Gruppe> gruppen) {
        List<Gruppe> kopie = new ArrayList<>();
        List<Begriff> liste = new ArrayList<>();
        Set<String> falten = new HashSet<>();
        for (Gruppe g : gruppen) {
            kopie.add(new Gruppe(g.typ(), g.anzeige(), List.copyOf(g.woerter())));
            for (String w : g.woerter()) {
                liste.add(new Begriff(w, g.typ(), g.anzeige()));
                falten.add(ProfilZeichen.falte(w));
            }
        }
        this.gruppen = List.copyOf(kopie);
        this.begriffe = List.copyOf(liste);
        this.gefaltet = falten;
    }

    // ------------------------------------------------------------------ Fabriken

    /** Der Inhalt ohne Begriffe (nur der Kopf). */
    public static EigeneBegriffe leer() {
        return LEER;
    }

    /**
     * Prueft die Bytes eines Eintrags ganz oder gar nicht. Der Profil-Pruefer ({@code ProfilLeser.lesen}) wird nicht
     * aufgerufen (Grund: die Mindestlaenge in UTF-16-Einheiten, Katalogfall M-21); die eigene Pruefung prueft jedes
     * Teil einzeln und am Ende byte-genau gegen die Kanonik (Klassenbeschreibung).
     *
     * @param inhalt die Bytes, nicht {@code null}; sie werden nicht veraendert
     * @return die Begriffe, oder leer, wenn der Inhalt nicht lesbar ist
     * @throws NullPointerException bei {@code null} (Meldung {@code inhalt})
     */
    public static Optional<EigeneBegriffe> lesen(byte[] inhalt) {
        Objects.requireNonNull(inhalt, "inhalt");
        Geparst g = parse(inhalt);
        if (g.grund() != Grund.GUELTIG) {
            return Optional.empty();
        }
        return Optional.of(g.gruppen().isEmpty() ? LEER : new EigeneBegriffe(g.gruppen()));
    }

    /** Der Grund der Ablehnung eines Inhalts ({@code GUELTIG}, wenn er besteht); nur fuer Tests. */
    static Grund pruefen(byte[] inhalt) {
        Objects.requireNonNull(inhalt, "inhalt");
        return parse(inhalt).grund();
    }

    // ------------------------------------------------------------------ Begriffsregel

    /**
     * Prueft eine Markierung im Text (Plan 1.4, sieben Schritte in dieser Reihenfolge). Rein, ohne Zustand.
     *
     * @param text  der Text, nicht {@code null}
     * @param start Beginn der Markierung
     * @param ende  Ende der Markierung (ausschliesslich)
     * @return der Bereich nach dem Abschneiden von Leerraum und gegebenenfalls die Ablehnung
     * @throws NullPointerException      bei {@code null} als Text (Meldung {@code text})
     * @throws IndexOutOfBoundsException bei einem Bereich ausserhalb des Textes (Meldung nur mit Zahlen)
     */
    public static Markierung pruefeMarkierung(String text, int start, int ende) {
        Objects.requireNonNull(text, "text");
        if (start < 0 || ende > text.length() || start > ende) {
            throw new IndexOutOfBoundsException("start=" + start + ", ende=" + ende + ", laenge=" + text.length());
        }
        int s = start;
        int e = ende;
        while (s < e && leerraum(text.codePointAt(s))) {
            s += Character.charCount(text.codePointAt(s));
        }
        while (e > s && leerraum(text.codePointBefore(e))) {
            e -= Character.charCount(text.codePointBefore(e));
        }
        Ablehnung a = ablehnungDerMarkierung(text, s, e);
        return new Markierung(s, e, Optional.ofNullable(a));
    }

    private static Ablehnung ablehnungDerMarkierung(String text, int s, int e) {
        if (s >= e) {
            return Ablehnung.LEER;
        }
        boolean buchstabe = false;
        boolean mitLeerraum = false;
        boolean fremd = false;
        // nur die Markierung selbst ansehen: ein einzelnes Ersatzzeichen am Rand bildet kein Paar mit dem Nachbarn
        String m = text.substring(s, e);
        for (int i = 0; i < m.length();) {
            int cp = m.codePointAt(i);
            mitLeerraum |= leerraum(cp);
            fremd |= !ProfilZeichen.wortzeichen(cp);
            buchstabe |= Character.isLetter(cp);
            i += Character.charCount(cp);
        }
        if (mitLeerraum) {
            return Ablehnung.MEHRERE_WOERTER;
        }
        if (fremd) {
            return Ablehnung.UNZULAESSIGES_ZEICHEN;
        }
        int laenge = e - s;
        if (laenge < MIN_ZEICHEN) {
            return Ablehnung.ZU_KURZ;
        }
        if (laenge > MAX_ZEICHEN) {
            return Ablehnung.ZU_LANG;
        }
        if (!buchstabe) {
            return Ablehnung.KEIN_BUCHSTABE;
        }
        if (text.charAt(s) == '-' || text.charAt(e - 1) == '-') {
            return Ablehnung.BINDESTRICH_AM_RAND;
        }
        return wortteil(text, s, e) ? Ablehnung.WORTTEIL : null;
    }

    /**
     * Ob die Markierung nur ein Teil eines Wortes im Sinn des Erkenners ist: Neben ihr steht, ohne Trenner, ein
     * Wortzeichen, das kein Bindestrich ist (Bindestriche am Rand eines Laufs gehoeren nicht zum Wort). Die Laufzeit
     * ist linear: Jede Seite wird einmal bis zum ersten Nicht-Wortzeichen oder zum ersten Wortzeichen ohne
     * Bindestrich gelesen; ein langer Lauf nur aus Bindestrichen wird dabei ganz gelesen (die Grenze von 257 Zeichen
     * gilt nur ohne solche Laeufe), damit Merken und Finden uebereinstimmen.
     */
    private static boolean wortteil(String text, int s, int e) {
        int i = s;
        while (i > 0) {
            int cp = text.codePointBefore(i);
            if (!ProfilZeichen.wortzeichen(cp)) {
                break;
            }
            if (cp != '-') {
                return true;
            }
            i -= Character.charCount(cp);
        }
        i = e;
        while (i < text.length()) {
            int cp = text.codePointAt(i);
            if (!ProfilZeichen.wortzeichen(cp)) {
                break;
            }
            if (cp != '-') {
                return true;
            }
            i += Character.charCount(cp);
        }
        return false;
    }

    private static boolean leerraum(int cp) {
        return Character.isWhitespace(cp) || Character.isSpaceChar(cp);
    }

    /** Die Begriffsregel fuer das Wort selbst (ohne Lage im Text): Zeichen, Laenge, Buchstabe, Bindestrich-Rand. */
    private static boolean begriffGueltig(String w) {
        int n = w.length();
        if (n < MIN_ZEICHEN || n > MAX_ZEICHEN || w.charAt(0) == '-' || w.charAt(n - 1) == '-') {
            return false;
        }
        boolean buchstabe = false;
        for (int i = 0; i < n;) {
            int cp = w.codePointAt(i);
            if (!ProfilZeichen.wortzeichen(cp)) {
                return false;
            }
            buchstabe |= Character.isLetter(cp);
            i += Character.charCount(cp);
        }
        return buchstabe;
    }

    /**
     * Prueft ein neues Wort gegen den aktuellen Stand: schon gemerkt (gefaltet, jede Art) vor Grenze erreicht.
     *
     * @param wort das Wort, nicht {@code null}
     * @return die Ablehnung oder leer
     */
    public Optional<Ablehnung> pruefeNeu(String wort) {
        Objects.requireNonNull(wort, "wort");
        if (gefaltet.contains(ProfilZeichen.falte(wort))) {
            return Optional.of(Ablehnung.BEREITS_GEMERKT);
        }
        return begriffe.size() >= MAX_BEGRIFFE ? Optional.of(Ablehnung.GRENZE_ERREICHT) : Optional.empty();
    }

    // ------------------------------------------------------------------ Aufbau

    /**
     * Haengt einen Begriff an. Ein Abschnitt mit dem Typ entsteht mit {@code anzeige}, falls es ihn nicht gibt;
     * sonst bleibt seine Anzeige. Der Begriff muss die Begriffsregel erfuellen, darf noch nicht gemerkt sein, die
     * Grenze darf nicht erreicht sein, der Typ darf kein eingebauter Typ und nicht {@code DBDIENST} sein, und der
     * Anzeigename muss die Regel des Lesens erfuellen (1 bis 40 Codepoints aus Buchstaben, Ziffern, Leerzeichen und
     * Bindestrich, ohne Leerzeichen an den Raendern).
     *
     * @return der neue Stand
     * @throws NullPointerException     bei {@code null} (Meldung {@code wort}, {@code typ} bzw. {@code anzeige})
     * @throws IllegalArgumentException wenn der Begriff nicht angenommen wird (Meldung {@code begriff}, nie der
     *                                  Inhalt), auch wenn der Inhalt dadurch 256 KiB ueberschritte; der Stand bleibt
     *                                  in jedem Fall unveraendert
     */
    public EigeneBegriffe mitBegriff(String wort, String typ, String anzeige) {
        Objects.requireNonNull(wort, "wort");
        Objects.requireNonNull(typ, "typ");
        Objects.requireNonNull(anzeige, "anzeige");
        if (!begriffGueltig(wort) || pruefeNeu(wort).isPresent() || !typGueltig(typ) || !anzeigeGueltig(anzeige)) {
            throw new IllegalArgumentException("begriff");
        }
        List<Gruppe> neu = new ArrayList<>();
        boolean angehaengt = false;
        for (Gruppe g : gruppen) {
            if (g.typ().equals(typ)) {
                List<String> woerter = new ArrayList<>(g.woerter());
                woerter.add(wort);
                neu.add(new Gruppe(typ, g.anzeige(), woerter));
                angehaengt = true;
            } else {
                neu.add(g);
            }
        }
        if (!angehaengt) {
            neu.add(new Gruppe(typ, anzeige, List.of(wort)));
            neu.sort((a, b) -> a.typ().compareTo(b.typ()));
        }
        byte[] bytes = kodiere(kanonisch(neu));
        Optional<EigeneBegriffe> geprueft = lesen(bytes);
        Arrays.fill(bytes, (byte) 0);
        if (geprueft.isEmpty()) {
            throw new IllegalArgumentException("begriff");
        }
        return geprueft.get();
    }

    /**
     * Entfernt einen Begriff (zeichengleich, Gross-/Kleinschreibung zaehlt hier). Ein dadurch leerer Abschnitt
     * entfaellt.
     *
     * @return der neue Stand, oder leer, wenn der Begriff nicht vorhanden ist
     */
    public Optional<EigeneBegriffe> ohneBegriff(String wort) {
        Objects.requireNonNull(wort, "wort");
        List<Gruppe> neu = new ArrayList<>();
        boolean gefunden = false;
        for (Gruppe g : gruppen) {
            int index = g.woerter().indexOf(wort);
            if (index < 0) {
                neu.add(g);
                continue;
            }
            gefunden = true;
            List<String> woerter = new ArrayList<>(g.woerter());
            woerter.remove(index);
            if (!woerter.isEmpty()) {
                neu.add(new Gruppe(g.typ(), g.anzeige(), woerter));
            }
        }
        return gefunden ? Optional.of(neu.isEmpty() ? LEER : new EigeneBegriffe(neu)) : Optional.empty();
    }

    /** Wie beim Lesen: 1 bis 40 Codepoints aus Namenszeichen, ohne Leerzeichen oder Tabulator an den Raendern. */
    private static boolean anzeigeGueltig(String anzeige) {
        int n = ProfilZeichen.laenge(anzeige);
        return n >= 1 && n <= MAX_ANZEIGE && ProfilZeichen.nurNamenszeichen(anzeige)
                && anzeige.equals(ProfilZeichen.trimmen(anzeige));
    }

    private static boolean typGueltig(String typ) {
        return FindingType.isValidName(typ) && !VERBOTENE_TYPEN.contains(typ);
    }

    // ------------------------------------------------------------------ Sicht

    /** Die kanonischen Bytes des Eintrags (UTF-8, ohne BOM, LF); jedes Mal eine neue Kopie. */
    public byte[] inhalt() {
        return kodiere(kanonisch(gruppen));
    }

    /** Die Begriffe in Eintragsreihenfolge (Abschnitte nach Typ, darin Merkreihenfolge). */
    public List<Begriff> begriffe() {
        return begriffe;
    }

    /** Zahl der Begriffe. */
    public int anzahl() {
        return begriffe.size();
    }

    /**
     * Der Erkenner der Begriffe; leer bei 0 Begriffen. Er liefert Funde der Quelle {@value #QUELLE} mit dem Typ des
     * Begriffs und der Konfidenz 0,95; Reihenfolge und Ueberlappungsfreiheit wie beim Profil-Erkenner.
     */
    public Optional<Recognizer> erkenner() {
        if (begriffe.isEmpty()) {
            return Optional.empty();
        }
        List<Abschnitt> abschnitte = new ArrayList<>();
        for (Gruppe g : gruppen) {
            abschnitte.add(new Abschnitt(g.typ(), Abschnitt.SICHER, Abschnitt.Schreibweise.EGAL, Set.of(), Set.of(),
                    g.anzeige(), g.woerter(), List.of(), List.of()));
        }
        return Optional.of(new Erkenner(new ProfilErkenner(abschnitte)));
    }

    /** Typname auf Anzeigename; {@code toString()} der Sicht nennt nur die Zahl der Eintraege. */
    public Map<String, String> anzeigenamen() {
        Map<String, String> namen = new LinkedHashMap<>();
        for (Gruppe g : gruppen) {
            namen.put(g.typ(), g.anzeige());
        }
        return new Anzeigenamen(Collections.unmodifiableMap(namen));
    }

    @Override
    public String toString() {
        return "EigeneBegriffe[anzahl=" + begriffe.size() + "]";
    }

    /** Der Erkenner: ruft den Profil-Erkenner auf und gibt jedem Fund die Quelle der eigenen Begriffe. */
    private static final class Erkenner implements Recognizer {
        private final ProfilErkenner basis;

        Erkenner(ProfilErkenner basis) {
            this.basis = basis;
        }

        @Override
        public List<Finding> detect(String text) {
            Objects.requireNonNull(text, "text");
            List<Finding> ergebnis = new ArrayList<>();
            for (Finding f : basis.detect(text)) {
                ergebnis.add(new Finding(f.type(), f.originalValue(), f.start(), f.end(), f.confidence(), QUELLE));
            }
            return ergebnis;
        }

        @Override
        public String toString() {
            return "EigeneBegriffeErkenner";
        }
    }

    private static final class Anzeigenamen extends AbstractMap<String, String> {
        private final Map<String, String> daten;

        Anzeigenamen(Map<String, String> daten) {
            this.daten = daten;
        }

        @Override
        public Set<Map.Entry<String, String>> entrySet() {
            return daten.entrySet();
        }

        @Override
        public String toString() {
            return "Anzeigenamen[eintraege=" + daten.size() + "]";
        }
    }

    // ------------------------------------------------------------------ Kanonische Form und UTF-8

    private static String kanonisch(List<Gruppe> gruppen) {
        StringBuilder b = new StringBuilder(KOPF);
        for (Gruppe g : gruppen) {
            b.append('[').append(g.typ()).append("]\nanzeige = ").append(g.anzeige())
                    .append("\nstufe = sicher\nschreibweise = egal\n");
            for (String w : g.woerter()) {
                b.append("wort = ").append(w).append('\n');
            }
        }
        return b.toString();
    }

    /** UTF-8 von Hand (der Kern benutzt keine Ein-/Ausgabe-Pakete); der Text hat keine einzelnen Ersatzzeichen. */
    static byte[] kodiere(String text) {
        int laenge = 0;
        for (int i = 0; i < text.length();) {
            int cp = text.codePointAt(i);
            laenge += cp < 0x80 ? 1 : cp < 0x800 ? 2 : cp < 0x10000 ? 3 : 4;
            i += Character.charCount(cp);
        }
        byte[] aus = new byte[laenge];
        int k = 0;
        for (int i = 0; i < text.length();) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            if (cp < 0x80) {
                aus[k++] = (byte) cp;
            } else if (cp < 0x800) {
                aus[k++] = (byte) (0xC0 | (cp >> 6));
                aus[k++] = (byte) (0x80 | (cp & 0x3F));
            } else if (cp < 0x10000) {
                aus[k++] = (byte) (0xE0 | (cp >> 12));
                aus[k++] = (byte) (0x80 | ((cp >> 6) & 0x3F));
                aus[k++] = (byte) (0x80 | (cp & 0x3F));
            } else {
                aus[k++] = (byte) (0xF0 | (cp >> 18));
                aus[k++] = (byte) (0x80 | ((cp >> 12) & 0x3F));
                aus[k++] = (byte) (0x80 | ((cp >> 6) & 0x3F));
                aus[k++] = (byte) (0x80 | (cp & 0x3F));
            }
        }
        return aus;
    }

    // ------------------------------------------------------------------ Eigene Pruefung des Inhalts

    private static Geparst fehler(Grund g) {
        return new Geparst(g, List.of());
    }

    /** Ein Abschnitt in Arbeit. */
    private static final class Roh {
        final String typ;
        String anzeige;
        String stufe;
        String schreibweise;
        final List<String> woerter = new ArrayList<>();

        Roh(String typ) {
            this.typ = typ;
        }
    }

    private static boolean hatBom(byte[] d) {
        return d.length >= BOM_LAENGE && (d[0] & 0xFF) == 0xEF && (d[1] & 0xFF) == 0xBB && (d[2] & 0xFF) == 0xBF;
    }

    /** Zerlegt in Zeilen und prueft Kodierung, Steuerzeichen und Zeilenlaenge; {@code null} bei Fehler. */
    private static List<String> zeilen(byte[] d) {
        List<String> zeilen = new ArrayList<>();
        int n = d.length;
        int pos = hatBom(d) ? BOM_LAENGE : 0;
        StringBuilder puffer = new StringBuilder();
        while (true) {
            int ende = pos;
            while (ende < n && d[ende] != 0x0A) {
                ende++;
            }
            int bis = ende;
            if (bis > pos && d[bis - 1] == 0x0D) {
                bis--;
            }
            puffer.setLength(0);
            if (!ProfilLeser.dekodiere(d, pos, bis, puffer)
                    || puffer.codePointCount(0, puffer.length()) > MAX_ZEILE) {
                return null;
            }
            zeilen.add(puffer.toString());
            if (ende + 1 >= n) {
                return zeilen;
            }
            pos = ende + 1;
        }
    }

    private static Geparst parse(byte[] d) {
        if (d.length > MAX_BYTES) {
            return fehler(Grund.PROFILPRUEFUNG);
        }
        List<String> zeilen = zeilen(d);
        if (zeilen == null) {
            return fehler(Grund.PROFILPRUEFUNG);
        }
        List<Roh> liste = new ArrayList<>();
        Set<String> typen = new HashSet<>();
        Roh aktuell = null;
        boolean version = false;
        boolean name = false;
        for (String z : zeilen) {
            String t = ProfilZeichen.trimmen(z);
            if (t.isEmpty() || t.charAt(0) == '#') {
                continue;
            }
            if (t.length() >= 2 && t.charAt(0) == '[' && t.charAt(t.length() - 1) == ']') {
                String typ = t.substring(1, t.length() - 1);
                if (!typGueltig(typ) || !typen.add(typ)) {
                    return fehler(Grund.FORM);
                }
                aktuell = new Roh(typ);
                liste.add(aktuell);
                continue;
            }
            int gleich = t.indexOf('=');
            if (gleich < 0) {
                return fehler(Grund.FORM);
            }
            String schluessel = ProfilZeichen.trimmen(t.substring(0, gleich));
            String wert = ProfilZeichen.trimmen(t.substring(gleich + 1));
            if (aktuell == null) {
                if (schluessel.equals("profil-version") && !version && wert.equals("1")) {
                    version = true;
                } else if (schluessel.equals("profil-name") && !name && wert.equals(PROFILNAME)) {
                    name = true;
                } else {
                    return fehler(Grund.FORM);
                }
            } else if (!abschnittszeile(aktuell, schluessel, wert)) {
                return fehler(Grund.FORM);
            }
        }
        if (!version || !name) {
            return fehler(Grund.FORM);
        }
        return pruefeAbschnitte(d, liste);
    }

    /** Eine Zeile eines Abschnitts; {@code false}, wenn sie nicht zur engen Form gehoert. */
    private static boolean abschnittszeile(Roh a, String schluessel, String wert) {
        switch (schluessel) {
            case "anzeige" -> {
                int n = ProfilZeichen.laenge(wert);
                if (a.anzeige != null || n < 1 || n > MAX_ANZEIGE || !ProfilZeichen.nurNamenszeichen(wert)) {
                    return false;
                }
                a.anzeige = wert;
            }
            case "stufe" -> {
                if (a.stufe != null || !wert.equals("sicher")) {
                    return false;
                }
                a.stufe = wert;
            }
            case "schreibweise" -> {
                if (a.schreibweise != null || !wert.equals("egal")) {
                    return false;
                }
                a.schreibweise = wert;
            }
            case "wort" -> a.woerter.add(wert);
            default -> {
                return false;
            }
        }
        return true;
    }

    private static Geparst pruefeAbschnitte(byte[] d, List<Roh> liste) {
        int anzahl = 0;
        for (Roh a : liste) {
            // fehlende stufe und schreibweise hiessen wahrscheinlich und genau: nicht erlaubt
            if (a.stufe == null || a.schreibweise == null || a.woerter.isEmpty()) {
                return fehler(Grund.FORM);
            }
            anzahl += a.woerter.size();
        }
        for (Roh a : liste) {
            for (String w : a.woerter) {
                if (!begriffGueltig(w)) {
                    return fehler(Grund.BEGRIFF);
                }
            }
        }
        if (anzahl > MAX_BEGRIFFE) {
            return fehler(Grund.ANZAHL);
        }
        Set<String> gesehen = new HashSet<>();
        List<Gruppe> gruppen = new ArrayList<>();
        for (Roh a : liste) {
            for (String w : a.woerter) {
                if (!gesehen.add(ProfilZeichen.falte(w))) {
                    return fehler(Grund.DOPPELT);
                }
            }
            gruppen.add(new Gruppe(a.typ, a.anzeige == null ? a.typ : a.anzeige, a.woerter));
        }
        // die kanonische Form hat die Abschnitte nach Typname aufsteigend: jede andere Reihenfolge ist nicht kanonisch
        List<Gruppe> sortiert = new ArrayList<>(gruppen);
        sortiert.sort((a, b) -> a.typ().compareTo(b.typ()));
        byte[] neuGebaut = kodiere(kanonisch(sortiert));
        try {
            if (!Arrays.equals(neuGebaut, d)) {
                return fehler(Grund.KANONIK);
            }
        } finally {
            // die neu gebaute Kopie enthaelt alle Begriffe: nach dem Vergleich ueberschreiben, auch im Fehlerpfad
            Arrays.fill(neuGebaut, (byte) 0);
        }
        return new Geparst(Grund.GUELTIG, gruppen);
    }
}
