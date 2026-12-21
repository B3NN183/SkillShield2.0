package de.skillshield.ui.logik;

import de.skillshield.core.model.ConfidenceLevel;
import de.skillshield.core.model.Finding;
import de.skillshield.core.profil.EigeneBegriffe;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.core.pseudonymize.PlaceholderMapping;
import de.skillshield.core.pseudonymize.PlaceholderSyntax;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.ProfilScanner;
import de.skillshield.core.recognizer.Recognizer;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.reidentify.ReidentificationResult;
import de.skillshield.core.reidentify.Reidentifier;
import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateibericht;
import de.skillshield.io.Dateiformat;
import de.skillshield.io.Dateien;
import de.skillshield.io.Dateiquelle;
import de.skillshield.io.GeladeneDatei;
import de.skillshield.io.Rueckgabe;
import de.skillshield.io.Texterkennung;
import de.skillshield.io.Ziel;
import de.skillshield.vault.Tresor;
import de.skillshield.vault.TresorErgebnis;
import de.skillshield.vault.TresorHandlung;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * Zustand und Regeln eines Arbeitsgangs: Scan-Zustand, Fundliste mit Auswahl, Live-Ergebnis der Pseudonymisierung
 * und aktive Zuordnung (Architektur-Plan Kap. 2.1, 3.1, 3.2). Die Klasse kennt weder Swing noch AWT. Nicht
 * threadsicher: alle Aufrufe kommen von einem Thread (dem Ereignis-Thread); nur {@link ScanAuftrag#ausfuehren()}
 * läuft im Hintergrund.
 *
 * <p>Schutz geht vor (D-2): Nach jedem Scan sind alle Funde angewählt, es gibt keine Funktion, die nach Stufe oder
 * Konfidenz an- oder abwählt, filtert oder ausblendet, und kein "alle abwählen". Die Klasse ruft nur den Kern auf
 * und bewertet nichts selbst (AK-53). Meldungen entstehen nur aus {@link Texte} und Zahlen; {@link #toString()}
 * enthält nie Text.
 *
 * <p>Stand T-5: Scan, Auswahl, Live-Ergebnis, manuelles Hinzufügen, Kopieren, Rückübersetzung, Statusleiste,
 * Bedienzustand sowie Zurücksetzen und Beenden mit ihren Rückfragen. Die aktive Zuordnung (für die
 * Statusleiste und Rückfragen) folgt dem Live-Ergebnis, bis aus Bereich 3 kopiert wird; dann ist sie auf das kopierte
 * Ergebnis eingefroren (Abweichung A-2, Kap. 3.5), bis neu gescannt wird. Zurückübersetzt wird nur mit einer
 * eingefrorenen Zuordnung (S-2), also nur die Antwort zum zuletzt kopierten Text.
 *
 * <p>Profilzustand (profil-grundlage D-10 bis D-12): Die Sitzung bekommt den beim Start geladenen Zustand der
 * Profildatei ({@link #mitProfil}) und ändert ihn nie. Ohne Profil und nach "Ohne Profil fortfahren" scannt sie mit
 * {@code TextScanner.standard()}, mit gültigem Profil mit dem Profil-Scanner, bei fehlerhaftem Profil ist
 * {@code SCANNEN} gesperrt (auch über {@link #scanAnfordern}), bis die Anwenderin fortfährt; diese Entscheidung gilt
 * bis zum Programmende, auch nach "Zurücksetzen". Die Statuszeile zeigt nur Zustand, Name, Zahl und Prüfsumme
 * ({@link #profilanzeige()}), nie Einträge oder Zeilen der Datei.
 *
 * <p>Tresor (tresor-grundlage T-6): Die Sitzung trägt die {@link Tresorbedienung} ihres Tresors
 * ({@link #mitProfilUndTresor}; die übrigen Fabriken nehmen {@code Tresor.ohneDatei()}). Der Scan liest den Tresor
 * nie; Beenden sperrt ihn und gibt {@code false} zurück, solange eine Handlung läuft. Startdialog und Handlungen
 * laufen über {@link Dialoge}, danach werden die Beobachter benachrichtigt.
 *
 * <p>Eigene Begriffe (eigene-begriffe T-4, Plan 1.1, 1.6 bis 1.8): Die Sitzung traegt die {@link Begriffsbedienung}
 * ihres Tresors. Nur {@link #mitProfilUndTresor} bindet sie an Scan, Meldungen und Funktionen an; die aelteren
 * Fabriken (Standard, {@link #mitProfil}, Testkonstruktoren) bekommen eine Bedienung ueber {@code Tresor.ohneDatei()}
 * ohne Anbindung: ihr Scan, ihre Meldungen und ihr Bedienzustand bleiben wie vor dem Feature (die beiden neuen
 * Funktionen sind gesperrt). Der Scan liest den Tresor nie: Ohne anwendbaren Erkenner (Tresor nicht entsperrt,
 * Begriffe nicht lesbar oder keine Begriffe) bekommt der Auftrag dasselbe Funktionsobjekt wie vor dem Feature; mit
 * Erkenner laufen die Begriffe als letzte Luecken-Stufe hinter Standard-Scan und Profil. Ist der Tresor nicht
 * entsperrt oder sind die Begriffe nicht lesbar, haengt die Meldung nach dem Scan {@link Texte#SCAN_OHNE_BEGRIFFE}
 * an (AK-4). Gelesen wird der Eintrag nur beim Anlegen mit entsperrtem Tresor, nach einer Tresor-Handlung
 * ({@link #tresorGeaendert()}), beim Oeffnen der Liste und vor Merken und Entfernen, und nie waehrend einer
 * Tresor-Handlung. Kein Begriff und keine Art steht in einer Meldung, einem Sperrgrund, einem Fehlerdialog oder
 * {@link #toString()}.
 *
 * <p>Invariante von {@code zuletztKopierteZuordnung}: Sie überlebt einen neuen Scan und wird nur für den Hinweis
 * "Platzhalter geändert" verglichen, nie zur Rückübersetzung benutzt; Zurücksetzen und Beenden verwerfen sie.
 *
 * <p>Dateimodus (datei-import-stufe1 T-3, D-3, D-18, D-25, D-26): Mit {@link #dateiOeffnenAnfordern} beginnt der
 * Dateimodus; dann scannt die Sitzung genau den Text der geladenen Datei, und {@link #dateiSpeichernAnfordern}
 * übergibt dem Auftrag nur Bereich 3 des gültigen Scans mit den dazu angewählten Funden. Dateiarbeit läuft im
 * Hintergrund und sperrt Scan, Auswahl, Markieren, Kopieren, Zurückübersetzen, Zurücksetzen und Beenden; speichern
 * friert die Zuordnung nur ein, wenn der Stand seit dem Auftrag unverändert ist. Die Abläufe liegen hier und nicht in
 * {@link Dateibedienung}, weil sie Scan-Zustand, Live-Ergebnis, Zuordnung, Meldung und Rückfragen lesen und
 * schreiben, die privat zu dieser Klasse gehören; {@code Dateibedienung} hält nur Datei und Quellen. Die Auslagerung
 * ist für T-5 und T-6 vorgesehen.
 */
public final class Sitzung {

    /** Obergrenze des Eingabetextes, gezählt als {@code String.length()} (D-10). */
    public static final int MAX_ZEICHEN = 1_000_000;

    /**
     * Der leere Profil-Erkenner fuer den Weg ohne Profil mit eigenen Begriffen ({@code ProfilScanner} verlangt einen
     * Profil-Erkenner). Er steht im Produkt an genau dieser Stelle (Nachtrag zu T-3, Punkt 5) und liefert nie einen
     * Fund; dann ist das Ergebnis der Profil-Stufe die Liste des Standard-Scans selbst.
     */
    private static final Recognizer KEIN_PROFIL_ERKENNER = text -> List.of();

    /**
     * Fertig berechnetes Ergebnis für eine Auswahl: Text für die KI, Zuordnung und die Tabellenzeilen. Alles, was
     * scheitern kann, ist beim Anlegen erledigt; das Festschreiben besteht nur noch aus Zuweisungen.
     */
    private record Live(String text, PlaceholderMapping zuordnung, List<FundZeile> zeilen) {
        static final Live LEER = new Live("", PlaceholderMapping.empty(), List.of());

        /** Nur Länge und Zahl der Platzhalter, nie der Text. */
        @Override
        public String toString() {
            return "Live[zeichen=" + text.length() + ", platzhalter=" + zuordnung.size() + "]";
        }
    }

    private final Function<String, List<Finding>> scanner;
    private final ZwischenablageRegel zwischenablage;
    private final Dialoge dialoge;
    /** Die Texterkennung für Bilddateien; wird nur an {@link DateiAuftrag#laden} weitergereicht (T-11). */
    private final Texterkennung texterkennung;
    private final Pseudonymizer pseudonymizer = new Pseudonymizer();
    /** Rückübersetzung; im Test austauschbar, im Programm der {@link Reidentifier} des Kerns. */
    private final BiFunction<String, PlaceholderMapping, ReidentificationResult> restore;
    private final List<Runnable> beobachter = new ArrayList<>();
    /** Zustand der Profildatei; unveränderlich. Nie in Logs ausgeben (D-14). */
    private final ProfilZustand profil;
    /** Anzeigenamen des Profils (Typname auf Anzeigename); leer, solange das Profil nicht geladen ist. */
    private final Map<String, String> profilNamen;
    /** {@code true}, wenn der Anwender bei fehlerhaftem Profil "Ohne Profil fortfahren" gewählt hat (AK-8). */
    private boolean ohneProfilFortgefahren;
    /** Bedienung des Tresors dieser Sitzung (tresor-grundlage T-6); der Scan liest den Tresor nie. */
    private final Tresorbedienung tresorbedienung;
    /** Bedienung der eigenen Begriffe (eigene-begriffe T-4); liest den Tresor nie beim Scan. */
    private final Begriffsbedienung begriffe;
    /** {@code true} nur bei {@link #mitProfilUndTresor}: Scan, Meldungen und Funktionen sind angebunden (P-14). */
    private final boolean begriffeAngebunden;
    /** {@code true}, wenn der laufende Scan ohne eigene Begriffe gestartet wurde, obwohl sie angebunden sind. */
    private boolean laufenderScanOhneBegriffe;
    /** {@code true}, wenn der zuletzt uebernommene Scan ohne eigene Begriffe lief (Hinweis in der Meldung). */
    private boolean letzterScanOhneBegriffe;

    private ScanZustand zustand = ScanZustand.KEIN_SCAN;
    private ScanZustand vorherigerZustand = ScanZustand.KEIN_SCAN;
    private long generation;
    /** Der laufende Auftrag (Identität); Rückrufe anderer Aufträge werden ignoriert. */
    private ScanAuftrag laufenderAuftrag;
    private String text = "";
    private List<Finding> funde = List.of();
    private boolean[] angewaehlt = new boolean[0];
    private Live live = Live.LEER;
    /** Aktive Zuordnung; {@code null}, solange kein Scan erfolgreich war. */
    private PlaceholderMapping zuordnung;
    /**
     * {@code true}, wenn {@link #zuordnung} beim Kopieren aus Bereich 3 eingefroren wurde (A-2). Nur dann ist
     * "Zurückübersetzen" möglich (S-2); ein neuer Scan hebt das Einfrieren auf.
     */
    private boolean zuordnungEingefroren;
    /**
     * Die zuletzt beim Kopieren für die KI eingefrorene Zuordnung, auch über einen neuen Scan hinweg; nur für den
     * Hinweis, dass sich Platzhalter geändert haben (S-3). Nur im Arbeitsspeicher, nie ausgegeben.
     */
    private PlaceholderMapping zuletztKopierteZuordnung;
    private boolean antwortLeer = true;
    private Rueckuebersetzung rueckuebersetzung;
    private String meldung = Texte.BEREIT;
    /** Dateimodus (datei-import-stufe1): geladene Datei und Quellen der Sitzung; leer ausserhalb des Dateimodus. */
    private final Dateibedienung datei = new Dateibedienung();
    /** Der laufende Dateiauftrag (Identität); der Rückruf eines anderen Auftrags wird ignoriert. */
    private DateiAuftrag laufenderDateiAuftrag;
    /** Zählt jedes Laden und Verwerfen einer Datei; die Ansicht erkennt daran, dass sie das Feld neu setzen muss. */
    private long dateiStand;
    /** Die Scanfunktion des gültigen Scans (für die Restsuche der Dateien); {@code null} ohne gültigen Scan. */
    private Function<String, List<Finding>> gescannteFunktion;

    /**
     * @param scanner        Scan-Funktion, threadsicher (im Test austauschbar)
     * @param zwischenablage Zwischenablage
     * @param dialoge        Rückfragen und Fehlerdialog
     */
    public Sitzung(Function<String, List<Finding>> scanner, Zwischenablage zwischenablage, Dialoge dialoge) {
        this(scanner, zwischenablage, dialoge, Dateien.standardTexterkennung());
    }

    /**
     * Wie der Konstruktor mit drei Argumenten, mit der Texterkennung für Bilddateien (datei-import-screenshots T-11,
     * N-113 Nr. 1); Tests übergeben eine feste Ausgabe. Die Sitzung reicht sie nur an das Laden weiter.
     */
    public Sitzung(Function<String, List<Finding>> scanner, Zwischenablage zwischenablage, Dialoge dialoge,
            Texterkennung texterkennung) {
        this(scanner, zwischenablage, dialoge, new Reidentifier()::restore, ProfilZustand.keinProfil(),
                Tresor.ohneDatei(), false, texterkennung);
    }

    /** Wie der öffentliche Konstruktor, mit austauschbarer Rückübersetzung (für Tests des Fehlerzweigs). */
    Sitzung(Function<String, List<Finding>> scanner, Zwischenablage zwischenablage, Dialoge dialoge,
            BiFunction<String, PlaceholderMapping, ReidentificationResult> restore) {
        this(scanner, zwischenablage, dialoge, restore, ProfilZustand.keinProfil(), Tresor.ohneDatei(), false,
                Dateien.standardTexterkennung());
    }

    private Sitzung(Function<String, List<Finding>> scanner, Zwischenablage zwischenablage, Dialoge dialoge,
            BiFunction<String, PlaceholderMapping, ReidentificationResult> restore, ProfilZustand profil,
            Tresor tresor, boolean begriffeAngebunden, Texterkennung texterkennung) {
        this.texterkennung = Objects.requireNonNull(texterkennung, "texterkennung");
        this.tresorbedienung = new Tresorbedienung(Objects.requireNonNull(tresor, "tresor"));
        this.begriffe = new Begriffsbedienung(tresor);
        this.begriffeAngebunden = begriffeAngebunden;
        this.scanner = Objects.requireNonNull(scanner, "scanner");
        this.zwischenablage = new ZwischenablageRegel(Objects.requireNonNull(zwischenablage, "zwischenablage"));
        this.dialoge = Objects.requireNonNull(dialoge, "dialoge");
        this.restore = Objects.requireNonNull(restore, "restore");
        this.profil = profil;
        this.profilNamen = profil.art() == ProfilZustand.Art.GELADEN ? profil.anzeigenamen() : Map.of();
    }

    /** Sitzung mit dem Standard-Scanner des Kerns ({@code TextScanner.standard()}), ohne Profil. */
    public static Sitzung standard(Zwischenablage zwischenablage, Dialoge dialoge) {
        return mitProfil(ProfilZustand.keinProfil(), zwischenablage, dialoge);
    }

    /**
     * Sitzung mit dem Zustand der Profildatei (profil-grundlage, D-10 bis D-12). Ohne Profil und im Zustand
     * "fehlerhaft" scannt die Sitzung mit {@code TextScanner.standard()}; im Zustand "fehlerhaft" ist das Scannen
     * gesperrt, bis {@link #ohneProfilFortfahren()} bestätigt wurde. Mit geladenem Profil gilt
     * {@link ProfilScanner} (Standard-Scan plus Profil-Funde in den Lücken). Die Sitzung hält den Zustand und gibt
     * nie Profilinhalt aus: {@link #toString()} und Meldungen nennen nur feste Texte und Zahlen (D-14).
     *
     * @throws NullPointerException wenn ein Argument {@code null} ist
     */
    public static Sitzung mitProfil(ProfilZustand profil, Zwischenablage zwischenablage, Dialoge dialoge) {
        return bauen(profil, Tresor.ohneDatei(), zwischenablage, dialoge, false);
    }

    /**
     * Sitzung mit Profilzustand und Tresor (tresor-grundlage T-6). Der Tresor ist in diesem Feature nicht mit dem Scan
     * verbunden: Der Scan liest ihn nie, die Fundlisten sind in jedem Tresorzustand dieselben wie ohne Tresor (AK-14).
     * Die Sitzung gibt den Tresor nur ueber {@link #tresorbedienung()} heraus und sperrt ihn beim Beenden
     * ({@link #beendenAnfordern()}); ein Sperren waehrend der Sitzung gibt es nicht (G-10).
     *
     * @throws NullPointerException wenn ein Argument {@code null} ist
     */
    public static Sitzung mitProfilUndTresor(ProfilZustand profil, Tresor tresor, Zwischenablage zwischenablage,
                                             Dialoge dialoge) {
        return bauen(profil, tresor, zwischenablage, dialoge, true);
    }

    /**
     * Baut die Sitzung; die Scanfunktion ohne eigene Begriffe ist dieselbe wie vor dem Feature. Nur der Weg
     * {@link #mitProfilUndTresor} bindet die eigenen Begriffe an (P-14).
     */
    private static Sitzung bauen(ProfilZustand profil, Tresor tresor, Zwischenablage zwischenablage, Dialoge dialoge,
                                 boolean begriffeAngebunden) {
        Objects.requireNonNull(profil, "profil");
        Function<String, List<Finding>> scanner = profil.art() == ProfilZustand.Art.GELADEN
                ? new ProfilScanner(TextScanner.standard(), profil.erkenner())::scan
                : TextScanner.standard()::scan;
        return new Sitzung(scanner, zwischenablage, dialoge, new Reidentifier()::restore, profil, tresor,
                begriffeAngebunden, Dateien.standardTexterkennung());
    }

    /** Meldet einen Beobachter an, der nach jeder Zustandsänderung aufgerufen wird. */
    public void beobachten(Runnable beobachter) {
        this.beobachter.add(Objects.requireNonNull(beobachter, "beobachter"));
    }

    // ------------------------------------------------------------------ Scan

    /**
     * Prüft die Eingabe und startet gegebenenfalls einen Scan: (1) leer oder nur Leerraum, (2) länger als
     * {@link #MAX_ZEICHEN}, (3) Rückfrage bei bestehender Zuordnung mit mindestens einem Platzhalter. Bei einer
     * Ablehnung ändern sich Funde, Zuordnung und Zustand nicht (nur die Statusmeldung bei (1) und (2)). Läuft schon
     * ein Scan, geschieht nichts.
     *
     * @return der Auftrag für den Hintergrund-Scan; leer, wenn nicht gescannt wird
     */
    public Optional<ScanAuftrag> scanAnfordern(String eingabeFeld) {
        Objects.requireNonNull(eingabeFeld, "eingabe");
        if (profilFehlerhaft()) {
            return ablehnen(Texte.PROFIL_GESPERRT);
        }
        if (zustand == ScanZustand.LAEUFT || laufenderDateiAuftrag != null) {
            return Optional.empty();
        }
        // Im Dateimodus scannt die Sitzung genau den dekodierten Text der Datei, nie den Inhalt des Feldes (D-18).
        String eingabe = datei.datei().map(GeladeneDatei::text).orElse(eingabeFeld);
        if (Leerraum.istLeer(eingabe)) {
            return ablehnen(Texte.TEXT_FEHLT);
        }
        if (eingabe.length() > MAX_ZEICHEN) {
            return ablehnen(Texte.zuLang(MAX_ZEICHEN));
        }
        if (hatZuordnungMitPlatzhalter() && !dialoge.bestaetigt(Rueckfrage.NEUER_SCAN)) {
            return Optional.empty();
        }
        if (zustand == ScanZustand.GUELTIG && !eingabe.equals(text)) {
            eingabeGeaendert();
        }
        vorherigerZustand = zustand;
        zustand = ScanZustand.LAEUFT;
        generation++;
        meldung = Texte.SCAN_LAEUFT;
        laufenderAuftrag = new ScanAuftrag(scanfunktion(), eingabe, generation);
        informieren();
        return Optional.of(laufenderAuftrag);
    }

    /**
     * Die Scanfunktion fuer den naechsten Auftrag, ohne den Tresor zu lesen: Ohne anwendbaren Erkenner ist es das
     * beim Bau gewaehlte Funktionsobjekt {@link #scanner} (objektgleich wie vor dem Feature), sonst der Profil-Scanner
     * mit dem Erkenner der eigenen Begriffe als letzter Stufe. Merkt sich in {@link #laufenderScanOhneBegriffe}, ob
     * der Scan ohne Begriffe laeuft, obwohl der Tresor nicht entsperrt oder der Eintrag nicht lesbar ist (AK-4).
     */
    private Function<String, List<Finding>> scanfunktion() {
        Function<String, List<Finding>> basis = scanfunktionOhneDatei();
        return datei.datei().map(d -> d.einheitenweise(basis)).orElse(basis);
    }

    private Function<String, List<Finding>> scanfunktionOhneDatei() {
        laufenderScanOhneBegriffe = false;
        if (!begriffeAngebunden) {
            return scanner;
        }
        if (begriffe.zustand() != Begriffszustand.ANGEWENDET) {
            // Ohne Tresordatei kann kein gemerkter Begriff ungeschützt bleiben: kein Anhang (bedienung-aufraeumen A-1).
            laufenderScanOhneBegriffe = begriffe.zustand() != Begriffszustand.TRESOR_NICHT_EINGERICHTET;
            return scanner;
        }
        Optional<Recognizer> erkenner = begriffe.erkenner();
        if (erkenner.isEmpty()) {
            return scanner;
        }
        Recognizer profilStufe = profil.art() == ProfilZustand.Art.GELADEN ? profil.erkenner() : KEIN_PROFIL_ERKENNER;
        return new ProfilScanner(TextScanner.standard(), profilStufe, erkenner.get())::scan;
    }

    /**
     * Übernimmt das Ergebnis des Hintergrund-Scans: Funde unverändert (keine Filterung), alle angewählt, neue aktive
     * Zuordnung. Die Berechnung erfolgt vor dem Festschreiben; scheitert sie, gilt {@link #scanFehlgeschlagen}.
     * Ein veraltetes Ergebnis (Eingabe zwischenzeitlich geändert) wird verworfen; der Rückruf eines anderen als des
     * laufenden Auftrags wird still ignoriert.
     */
    public void scanAbgeschlossen(ScanAuftrag auftrag, List<Finding> ergebnis) {
        Objects.requireNonNull(auftrag, "auftrag");
        Objects.requireNonNull(ergebnis, "ergebnis");
        if (!istLaufenderAuftrag(auftrag)) {
            return;
        }
        if (auftrag.generation() != generation) {
            zurueckZumVorherigenZustand();
            informieren();
            return;
        }
        List<Finding> neueFunde;
        boolean[] alle;
        Live neuesLive;
        String neueMeldung;
        try {
            neueFunde = List.copyOf(ergebnis);
            alle = new boolean[neueFunde.size()];
            Arrays.fill(alle, true);
            neuesLive = berechne(auftrag.text(), neueFunde, alle);
            neueMeldung = zaehlung(neueFunde, alle) + hinweisOhneBegriffe(laufenderScanOhneBegriffe);
        } catch (RuntimeException e) {
            scanFehlgeschlagen(auftrag, e);
            return;
        }
        // Festschreiben: nur noch Zuweisungen, nichts kann mehr scheitern.
        text = auftrag.text();
        funde = neueFunde;
        angewaehlt = alle;
        live = neuesLive;
        zuordnung = neuesLive.zuordnung();
        zuordnungEingefroren = false;
        gescannteFunktion = auftrag.scanner();
        letzterScanOhneBegriffe = laufenderScanOhneBegriffe;
        // Das Ergebnis der Rückübersetzung gehört zur alten Zuordnung und hält Originalwerte: Es wird mit ihr
        // verworfen, damit es nach einem neuen Scan nicht mehr als "Ergebnis kopieren" bedienbar ist (T-5).
        rueckuebersetzung = null;
        laufenderAuftrag = null;
        zustand = ScanZustand.GUELTIG;
        meldung = neueMeldung;
        informieren();
    }

    /**
     * Meldet einen gescheiterten Scan: Eingabe, Funde, Zuordnung und Zustand bleiben wie vor dem Scan (ein vorher
     * gültiger Scan bleibt gültig, Auslegung A-5), der Dialog zeigt festen Text und Klassennamen, nie die Meldung
     * der Ausnahme. Der Rückruf eines anderen als des laufenden Auftrags wird still ignoriert.
     */
    public void scanFehlgeschlagen(ScanAuftrag auftrag, Throwable fehler) {
        Objects.requireNonNull(auftrag, "auftrag");
        Objects.requireNonNull(fehler, "fehler");
        if (!istLaufenderAuftrag(auftrag)) {
            return;
        }
        zurueckZumVorherigenZustand();
        meldung = Texte.FEHLER;
        informieren();
        dialoge.fehler(Texte.fehlerMeldung(fehler));
    }

    /**
     * Der Eingabetext wurde geändert: ein gültiger Scan wird {@link ScanZustand#VERALTET} (D-4). Tabelle und Text
     * für die KI sind danach leer, die aktive Zuordnung bleibt (AK-12). Ein laufender Scan wird verworfen.
     */
    public void eingabeGeaendert() {
        switch (zustand) {
            case GUELTIG -> {
                zustand = ScanZustand.VERALTET;
                verwerfeFunde();
                meldung = Texte.NEUER_SCAN_NOETIG;
                informieren();
            }
            case LAEUFT -> {
                generation++;
                if (vorherigerZustand == ScanZustand.GUELTIG) {
                    vorherigerZustand = ScanZustand.VERALTET;
                }
                verwerfeFunde();
                informieren();
            }
            case KEIN_SCAN, VERALTET -> { }
        }
    }

    /** Aktueller Scan-Zustand. */
    public ScanZustand scanZustand() {
        return zustand;
    }

    // ------------------------------------------------------------------ Funde prüfen

    /** Tabellenzeilen aller Funde in Positionsreihenfolge; leer ohne gültigen Scan. Unveränderlich. */
    public List<FundZeile> zeilen() {
        return zustand == ScanZustand.GUELTIG ? live.zeilen() : List.of();
    }

    /**
     * Wählt einen Fund an oder ab und berechnet das Live-Ergebnis neu. Ohne gültigen Scan geschieht nichts.
     *
     * @throws IndexOutOfBoundsException bei einer Zeile außerhalb der Tabelle
     */
    public void anwaehlen(int zeile, boolean neuAngewaehlt) {
        if (zustand != ScanZustand.GUELTIG || laufenderDateiAuftrag != null) {
            return;
        }
        Objects.checkIndex(zeile, angewaehlt.length);
        if (angewaehlt[zeile] == neuAngewaehlt) {
            return;
        }
        boolean[] neu = angewaehlt.clone();
        neu[zeile] = neuAngewaehlt;
        auswahlUebernehmen(neu);
    }

    /** Wählt alle Funde an, auch einzeln abgewählte (AK-16). Ohne gültigen Scan geschieht nichts. */
    public void alleAnwaehlen() {
        if (zustand != ScanZustand.GUELTIG || laufenderDateiAuftrag != null) {
            return;
        }
        boolean[] neu = new boolean[angewaehlt.length];
        Arrays.fill(neu, true);
        auswahlUebernehmen(neu);
    }

    /**
     * Fügt die markierte Stelle {@code [start, ende)} des Eingabetextes und alle weiteren zeichengleichen Vorkommen
     * als manuelle Funde hinzu (D-7 bis D-9, Algorithmus in {@link ManuellerFund}). Die neuen Funde sind
     * angewählt, die Auswahl der übrigen Zeilen bleibt. Ohne gültigen Scan geschieht nichts (die Funktion ist
     * gesperrt, AK-26). Eine leere oder nur aus Leerraum bestehende Markierung ändert nur die Statusmeldung.
     * Berechnet wird vor dem Festschreiben: Scheitert die Neuberechnung, bleibt der bisherige Zustand vollständig
     * erhalten und die Ausnahme erreicht den Aufrufer.
     *
     * @throws IndexOutOfBoundsException wenn die Markierung nicht im Text liegt
     */
    public void markierungHinzufuegen(int start, int ende) {
        if (zustand != ScanZustand.GUELTIG || laufenderDateiAuftrag != null) {
            return;
        }
        Objects.checkFromToIndex(start, ende, text.length());
        // Erweitert durch datei-import-stufe1 T-5 (AK-36): Bei einer Office-Datei darf eine Markierung nicht über
        // mehrere Einheiten oder über eine Trennstelle reichen (M-15); der Zustand bleibt, nur die Meldung ändert sich.
        int[] bereich = datei.markierungBereich(text, start, ende);
        if (bereich == null) {
            meldung = Texte.markierungNichtErsetzbar();
            informieren();
            return;
        }
        ManuellerFund.Ergebnis hinzu = ManuellerFund.hinzufuegen(text, live.zeilen(), bereich[0], bereich[1]);
        if (hinzu.abgelehnt()) {
            meldung = Texte.MARKIERUNG_FEHLT;
            informieren();
            return;
        }
        List<Finding> neueFunde = new ArrayList<>(hinzu.zeilen().size());
        boolean[] neueAuswahl = new boolean[hinzu.zeilen().size()];
        for (int i = 0; i < neueAuswahl.length; i++) {
            FundZeile zeile = hinzu.zeilen().get(i);
            neueFunde.add(zeile.fund());
            neueAuswahl[i] = zeile.angewaehlt();
        }
        Live neuesLive = berechne(text, neueFunde, neueAuswahl);
        // Hinzufüge-Meldung und aktuelle Zählung (AK-20) stehen zusammen in der Meldungszeile.
        String neueMeldung = Texte.hinzugefuegt(hinzu.hinzugefuegt(), hinzu.bereitsGeschuetzt(), hinzu.ersetzt())
                + " " + zaehlung(neueFunde, neueAuswahl) + auswahlHinweis(neuesLive);
        // Festschreiben: nur noch Zuweisungen, nichts kann mehr scheitern.
        funde = List.copyOf(neueFunde);
        angewaehlt = neueAuswahl;
        live = neuesLive;
        zuordnungFolgtLive(neuesLive);
        meldung = neueMeldung;
        informieren();
    }

    /** Text für die KI (Bereich 3): der Text mit den angewählten Funden als Platzhalter; leer ohne gültigen Scan. */
    public String textFuerKi() {
        return zustand == ScanZustand.GUELTIG ? live.text() : "";
    }

    // ------------------------------------------------------------------ Kopieren und Rückübersetzung

    /**
     * "Für KI kopieren": legt den ganzen Text aus Bereich 3 ({@link #textFuerKi()}) als reinen Text in die
     * Zwischenablage (AK-31) und friert die aktive Zuordnung auf dieses Ergebnis ein (A-2). Ohne gültigen Scan
     * geschieht nichts (AK-30). Ist kein Fund angewählt (auch bei null Funden), wird vorher mit
     * {@link Rueckfrage#UNVERAENDERT_KOPIEREN} gefragt (AK-32); bei einem geladenen Bild kommt vorher immer
     * {@link Rueckfrage#TEXTERKENNUNG}. Bei "Abbrechen" ändert sich nichts. Nimmt die
     * Zwischenablage den Text nicht an, meldet das Programm es und ändert nichts weiter. Die Rückfrage ist modal;
     * hat sich währenddessen der Text für die KI geändert, wird nicht kopiert.
     */
    public void fuerKiKopieren() {
        if (zustand != ScanZustand.GUELTIG || laufenderDateiAuftrag != null) {
            return;
        }
        String kopiertText = textFuerKi();
        boolean unveraendert = keinFundAngewaehlt();
        // datei-import-screenshots T-11 (D-11, S-7): auch der Weg über die Zwischenablage fragt bei einem Bild zuerst
        boolean bild = datei.datei().filter(d -> d.format().istBild()).isPresent();
        if (bild && !dialoge.bestaetigt(Rueckfrage.TEXTERKENNUNG)) {
            return;
        }
        if (unveraendert && !dialoge.bestaetigt(Rueckfrage.UNVERAENDERT_KOPIEREN)) {
            return;
        }
        if ((bild || unveraendert) && (zustand != ScanZustand.GUELTIG || !kopiertText.equals(textFuerKi()))) {
            return;
        }
        int ersetzt = angewaehlteZahl();
        if (!ablegen(kopiertText)) {
            return;
        }
        boolean geaendert = platzhalterGeaendert(zuletztKopierteZuordnung, live.zuordnung());
        zuordnung = live.zuordnung();
        zuordnungEingefroren = true;
        zuletztKopierteZuordnung = zuordnung;
        meldung = (unveraendert ? Texte.UNVERAENDERT_KOPIERT : Texte.kopiert(ersetzt))
                + (geaendert ? " " + Texte.PLATZHALTER_GEAENDERT : "");
        informieren();
    }

    /**
     * {@code true}, wenn ein Platzhalter der früher kopierten Zuordnung in der neuen fehlt oder dort für einen
     * anderen Wert steht (S-3). Zusätzliche Platzhalter allein ändern nichts an früheren Antworten.
     */
    private static boolean platzhalterGeaendert(PlaceholderMapping frueher, PlaceholderMapping neu) {
        if (frueher == null) {
            return false;
        }
        for (String platzhalter : frueher.placeholders()) {
            if (!neu.resolve(platzhalter).equals(frueher.resolve(platzhalter))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Strg+C/X aus der Eingabe, der KI-Antwort oder dem Ergebnis: legt den markierten Ausschnitt ab und merkt ihn
     * für die Zwischenablage-Regel (D-6). Ein leerer Ausschnitt tut nichts. Aus Bereich 3 kopiert die Ansicht über
     * {@link #fuerKiKopieren()}, nie über diese Methode.
     *
     * @return {@code true}, wenn der Ausschnitt abgelegt wurde; die Ansicht löscht beim Ausschneiden nur dann
     *         (T-6: sonst ginge der Text verloren, wenn die Zwischenablage gesperrt ist)
     */
    public boolean textKopieren(String teil) {
        if (teil == null || teil.isEmpty()) {
            return false;
        }
        return ablegen(teil);
    }

    /** Die Ansicht meldet, ob das Feld "KI-Antwort" leer ist; davon hängt "Zurückübersetzen" ab (AK-36). */
    public void kiAntwortGeaendert(boolean leer) {
        if (antwortLeer != leer) {
            antwortLeer = leer;
            informieren();
        }
    }

    /**
     * Übersetzt die KI-Antwort mit der beim Kopieren eingefrorenen Zuordnung zurück (AK-37, AK-38). Möglich ist das
     * nur, wenn im aktuellen Scan bereits für die KI kopiert wurde (S-2); sonst, und während des Scans, geschieht
     * nichts. Bei leerer Antwort meldet die Statusleiste {@link Texte#ANTWORT_FEHLT}, bei einer Antwort über
     * {@link #MAX_ZEICHEN} {@link Texte#antwortZuLang} (S-4); beides ändert nur die Meldung. Berechnet wird vor dem
     * Festschreiben; scheitert es, bleibt alles wie vorher, die Meldung ist
     * {@link Texte#RUECKUEBERSETZEN_FEHLGESCHLAGEN} und der Dialog zeigt diesen Text mit dem Klassennamen der
     * Ausnahme.
     */
    public void zurueckuebersetzen(String antwort) {
        Objects.requireNonNull(antwort, "antwort");
        if (!zuordnungEingefroren || zustand == ScanZustand.LAEUFT || laufenderDateiAuftrag != null) {
            return;
        }
        if (antwort.isEmpty()) {
            meldung = Texte.ANTWORT_FEHLT;
            informieren();
            return;
        }
        if (antwort.length() > MAX_ZEICHEN) {
            meldung = Texte.antwortZuLang(MAX_ZEICHEN);
            informieren();
            return;
        }
        Rueckuebersetzung neu;
        try {
            ReidentificationResult ergebnis = restore.apply(antwort, zuordnung);
            int gesamt = PlaceholderSyntax.tokenize(antwort, 0, antwort.length(), zuordnung.typeNames()).size();
            neu = new Rueckuebersetzung(ergebnis.text(), ergebnis.unresolved(), gesamt);
        } catch (RuntimeException e) {
            meldung = Texte.RUECKUEBERSETZEN_FEHLGESCHLAGEN;
            informieren();
            dialoge.fehler(Texte.rueckuebersetzenFehlerMeldung(e));
            return;
        }
        String neueMeldung;
        if (!neu.offen().isEmpty()) {
            neueMeldung = Texte.nichtZurueckuebersetzt(neu.offen().size());
        } else {
            neueMeldung = neu.platzhalterGesamt() == 0 ? Texte.KEINE_PLATZHALTER : Texte.ALLE_ZURUECK;
        }
        rueckuebersetzung = neu;
        meldung = neueMeldung;
        informieren();
    }

    /** Ergebnis der letzten Rückübersetzung für Bereich 4; leer vor der ersten Rückübersetzung. */
    public Optional<Rueckuebersetzung> rueckuebersetzung() {
        return Optional.ofNullable(rueckuebersetzung);
    }

    /** "Rückübersetzten Text kopieren": legt genau den Ergebnistext ab (AK-39). Ohne Ergebnis geschieht nichts. */
    public void ergebnisKopieren() {
        if (rueckuebersetzung == null || rueckuebersetzung.text().isEmpty() || zustand == ScanZustand.LAEUFT
                || laufenderDateiAuftrag != null) {
            return;
        }
        if (ablegen(rueckuebersetzung.text())) {
            meldung = Texte.ERGEBNIS_KOPIERT;
            informieren();
        }
    }

    // ------------------------------------------------------------------ Lebenszyklus (T-5)

    /**
     * "Zurücksetzen" (AK-42): Bei bestehender Zuordnung mit mindestens einem Platzhalter wird vorher mit
     * {@link Rueckfrage#ZURUECKSETZEN} gefragt (Standard "Abbrechen"); bei "Abbrechen" ändert sich nichts. Dann gilt
     * die Zwischenablage-Regel für das Zurücksetzen (nur nachweislich eigener Inhalt wird geleert, kein Dialog), und
     * der gesamte Zustand mit allem Klartext wird verworfen: Die Sitzung ist wie neu erzeugt (Statusmeldung
     * {@link Texte#BEREIT}). Konnte die Zwischenablage nicht geleert werden, bleibt nur der Vergleichstext der Regel
     * für einen späteren Versuch erhalten, und die Meldung ist {@link Texte#ZWISCHENABLAGE_NICHT_GELEERT}. Während
     * eines Scans ist die Funktion gesperrt und tut nichts.
     *
     * @return {@code true}, wenn zurückgesetzt wurde; die Ansicht leert dann ihre Felder
     */
    public boolean zuruecksetzenAnfordern() {
        if (zustand == ScanZustand.LAEUFT || laufenderDateiAuftrag != null) {
            return false;
        }
        if (hatZuordnungMitPlatzhalter() && !dialoge.bestaetigt(Rueckfrage.ZURUECKSETZEN)) {
            return false;
        }
        boolean geleert = eigenenZwischenablageInhaltLeeren();
        verwerfeAlles();
        meldung = geleert ? Texte.BEREIT : Texte.ZWISCHENABLAGE_NICHT_GELEERT;
        informieren();
        return true;
    }

    /**
     * Der einzige Einstieg zum Beenden (AK-43, Schaltfläche, Fenster schließen und Alt+F4 laufen alle hierher), in
     * fester Reihenfolge: (1) Rückfrage {@link Rueckfrage#BEENDEN} bei bestehender Zuordnung mit mindestens einem
     * Platzhalter (Standard "Abbrechen"; dann {@code false}, nichts ändert sich); (2) Zwischenablage-Regel für das
     * Beenden (V-2: geleert wird alles, was nicht nachweislich fremd ist); scheitert das Leeren, folgt die Rückfrage
     * {@link Rueckfrage#ZWISCHENABLAGE_NICHT_GELEERT}: "Erneut versuchen" wiederholt (unbegrenzt oft), "Trotzdem
     * beenden" fährt fort; (3) aller Klartext der Sitzung wird verworfen. Die Methode beendet nichts selbst.
     *
     * @return {@code true}, wenn das Programm beendet werden darf
     */
    public boolean beendenAnfordern() {
        if (tresorbedienung.handlungLaeuft() || laufenderDateiAuftrag != null) {
            return false;
        }
        if (hatZuordnungMitPlatzhalter() && !dialoge.bestaetigt(Rueckfrage.BEENDEN)) {
            return false;
        }
        while (!zwischenablage.beimBeendenLeeren()) {
            if (!dialoge.erneutVersuchen(Rueckfrage.ZWISCHENABLAGE_NICHT_GELEERT)) {
                zwischenablage.vergleichstextVerwerfen();
                break;
            }
        }
        verwerfeAlles();
        begriffe.verwerfen();
        tresorbedienung.sperren();
        informieren();
        return true;
    }

    private boolean hatZuordnungMitPlatzhalter() {
        return zuordnung != null && zuordnung.size() >= 1;
    }

    /**
     * Verwirft allen Klartext und stellt den Startzustand her: Funde, Text, Live-Ergebnis, aktive und zuletzt
     * kopierte Zuordnung (Originalwerte), Rückübersetzung. Ein laufender Scan gilt als überholt, sein Rückruf wird
     * ignoriert. Der Vergleichstext der Zwischenablage-Regel bleibt der Regel überlassen.
     */
    private void verwerfeAlles() {
        verwerfeFunde();
        zustand = ScanZustand.KEIN_SCAN;
        vorherigerZustand = ScanZustand.KEIN_SCAN;
        generation++;
        laufenderAuftrag = null;
        laufenderDateiAuftrag = null;
        if (datei.dateimodus()) {
            dateiStand++;
        }
        datei.verwerfen();
        zuordnung = null;
        zuordnungEingefroren = false;
        zuletztKopierteZuordnung = null;
        antwortLeer = true;
        rueckuebersetzung = null;
        letzterScanOhneBegriffe = false;
        laufenderScanOhneBegriffe = false;
        meldung = Texte.BEREIT;
    }

    /** Zwischenablage-Regel für das Zurücksetzen, siehe {@link ZwischenablageRegel#eigenenInhaltLeeren()}. */
    boolean eigenenZwischenablageInhaltLeeren() {
        return zwischenablage.eigenenInhaltLeeren();
    }

    /** Legt Text ab und merkt ihn; scheitert das, melden Statusleiste und Dialog es ohne Textinhalt. */
    private boolean ablegen(String inhalt) {
        if (!zwischenablage.ablegen(inhalt)) {
            meldung = Texte.ZWISCHENABLAGE_NICHT_VERFUEGBAR;
            informieren();
            dialoge.fehler(Texte.ZWISCHENABLAGE_NICHT_VERFUEGBAR);
            return false;
        }
        return true;
    }

    private boolean keinFundAngewaehlt() {
        return angewaehlteZahl() == 0;
    }

    private int angewaehlteZahl() {
        int anzahl = 0;
        for (boolean b : angewaehlt) {
            if (b) {
                anzahl++;
            }
        }
        return anzahl;
    }

    // ------------------------------------------------------------------ Anzeige

    /** Aktivierung jeder Funktion mit Sperrgrund für gesperrte (AK-4, AK-10, AK-30, AK-48). */
    public Bedienzustand bedienzustand() {
        Set<Funktion> aktiv = EnumSet.noneOf(Funktion.class);
        Map<Funktion, String> sperrgrund = new EnumMap<>(Funktion.class);
        boolean laeuft = zustand == ScanZustand.LAEUFT;
        boolean gueltig = zustand == ScanZustand.GUELTIG;
        String ohneScan = sperrgrundOhneGueltigenScan();

        // Dateiarbeit im Hintergrund (datei-import-stufe1): wie ein laufender Scan sperrt sie Scannen, Zuruecksetzen
        // und die Dateifunktionen; im Dateimodus ist das Eingabefeld schreibgeschuetzt (D-3).
        boolean dateiArbeit = laufenderDateiAuftrag != null;
        boolean beschaeftigt = laeuft || dateiArbeit;
        String grundBeschaeftigt = laeuft ? Texte.SCAN_LAEUFT : Texte.DATEI_ARBEIT_LAEUFT;
        boolean profilGesperrt = profilFehlerhaft();
        schalte(aktiv, sperrgrund, Funktion.SCANNEN, !beschaeftigt && !profilGesperrt,
                profilGesperrt ? Texte.PROFIL_GESPERRT : grundBeschaeftigt);
        schalte(aktiv, sperrgrund, Funktion.EINGABE_BEARBEITEN, !beschaeftigt && !datei.dateimodus(),
                beschaeftigt ? grundBeschaeftigt : Texte.EINGABE_SCHREIBGESCHUETZT);
        boolean hatFunde = gueltig && !funde.isEmpty();
        String ohneFunde = gueltig ? Texte.KEINE_FUNDE : ohneScan;
        // Waehrend einer Dateiarbeit aendert nichts den Stand, den der Auftrag traegt: Auswahl, Markieren und
        // Kopieren sind gesperrt wie das Scannen (Sperrgrund DATEI_ARBEIT_LAEUFT).
        schalte(aktiv, sperrgrund, Funktion.ALLE_ANWAEHLEN, hatFunde && !dateiArbeit,
                dateiArbeit ? Texte.DATEI_ARBEIT_LAEUFT : ohneFunde);
        schalte(aktiv, sperrgrund, Funktion.FUND_UMSCHALTEN, hatFunde && !dateiArbeit,
                dateiArbeit ? Texte.DATEI_ARBEIT_LAEUFT : ohneFunde);
        schalte(aktiv, sperrgrund, Funktion.MARKIERUNG_HINZUFUEGEN, gueltig && !dateiArbeit,
                dateiArbeit ? Texte.DATEI_ARBEIT_LAEUFT : ohneScan);
        schalte(aktiv, sperrgrund, Funktion.FUER_KI_KOPIEREN, gueltig && !dateiArbeit,
                dateiArbeit ? Texte.DATEI_ARBEIT_LAEUFT : ohneScan);
        // Rückübersetzen: im aktuellen Scan wurde für die KI kopiert (eingefrorene Zuordnung, auch ohne Platzhalter,
        // S-2) und die Antwort ist nicht leer (AK-36).
        String ohneAntwort = laeuft ? Texte.SCAN_LAEUFT : dateiArbeit ? Texte.DATEI_ARBEIT_LAEUFT
                : zuordnung == null ? Texte.ERST_SCANNEN
                : !zuordnungEingefroren ? Texte.ERST_KOPIEREN : Texte.ANTWORT_FEHLT;
        schalte(aktiv, sperrgrund, Funktion.ZURUECKUEBERSETZEN,
                zuordnungEingefroren && !beschaeftigt && !antwortLeer, ohneAntwort);
        boolean hatErgebnis = rueckuebersetzung != null && !rueckuebersetzung.text().isEmpty();
        String ohneErgebnis = rueckuebersetzung == null ? Texte.ERST_ZURUECKUEBERSETZEN : Texte.ERGEBNIS_LEER;
        schalte(aktiv, sperrgrund, Funktion.ERGEBNIS_KOPIEREN, hatErgebnis && !beschaeftigt,
                beschaeftigt ? grundBeschaeftigt : ohneErgebnis);
        schalte(aktiv, sperrgrund, Funktion.ZURUECKSETZEN, !beschaeftigt, grundBeschaeftigt);
        schalte(aktiv, sperrgrund, Funktion.BEENDEN, true, "");
        schalte(aktiv, sperrgrund, Funktion.DATEI_OEFFNEN, !beschaeftigt, grundBeschaeftigt);
        // Erweitert durch datei-import-stufe1 T-5 (AK-38): Solange ein angewählter Fund nicht ersetzbar ist, bleibt
        // "Datei speichern" gesperrt (M-15 mit Zahl); der Anwender kann ihn abwählen.
        int nichtErsetzbar = datei.dateimodus() && gueltig ? datei.nichtErsetzbarAngewaehlt(funde, angewaehlt) : 0;
        schalte(aktiv, sperrgrund, Funktion.DATEI_SPEICHERN,
                datei.dateimodus() && gueltig && !dateiArbeit && nichtErsetzbar == 0,
                beschaeftigt ? grundBeschaeftigt : !datei.dateimodus() ? Texte.ERST_DATEI_OEFFNEN
                        : !gueltig ? ohneScan : Texte.speichernGesperrtNichtErsetzbar(nichtErsetzbar));
        boolean mitPlatzhalter = zuordnungEingefroren && zuordnung != null && zuordnung.size() >= 1;
        String ohnePlatzhalter = beschaeftigt ? grundBeschaeftigt : zuordnung == null ? Texte.ERST_SCANNEN
                : !zuordnungEingefroren ? Texte.ERST_SPEICHERN_ODER_KOPIEREN : Texte.KEIN_PLATZHALTER_ZUORDNUNG;
        schalte(aktiv, sperrgrund, Funktion.DATEI_ZURUECKUEBERSETZEN, mitPlatzhalter && !beschaeftigt,
                ohnePlatzhalter);
        String begriffeGrund = begriffeGrund();
        schalte(aktiv, sperrgrund, Funktion.BEGRIFF_MERKEN, gueltig && !dateiArbeit && begriffeGrund.isEmpty(),
                dateiArbeit ? Texte.DATEI_ARBEIT_LAEUFT : !gueltig ? ohneScan : begriffeGrund);
        schalte(aktiv, sperrgrund, Funktion.BEGRIFFE_VERWALTEN, !laeuft && begriffeGrund.isEmpty(),
                laeuft ? Texte.SCAN_LAEUFT : begriffeGrund);
        return new Bedienzustand(aktiv, sperrgrund);
    }

    /**
     * Der Grund, aus dem "Begriff merken" und "Eigene Begriffe verwalten" nach dem Zustand der Begriffe gesperrt sind
     * (AK-6); leer, wenn sie bedienbar waeren. Ohne Anbindung (aeltere Fabriken) sind sie immer gesperrt.
     */
    private String begriffeGrund() {
        if (!begriffeAngebunden) {
            return begriffe.sperrgrund().orElse(Texte.BEGRIFFE_SPERRE_KEIN_TRESOR);
        }
        if (tresorbedienung.handlungLaeuft()) {
            return Texte.BEGRIFFE_SPERRE_HANDLUNG;
        }
        // Ohne Tresordatei sind die Funktionen bedienbar; sie bieten das Einrichten an (bedienung-aufraeumen T-2).
        if (begriffe.zustand() == Begriffszustand.TRESOR_NICHT_EINGERICHTET) {
            return "";
        }
        return begriffe.sperrgrund().orElse("");
    }

    /** Statusmeldung links und Zuordnungsanzeige rechts (AK-4, AK-20, AK-40). */
    public Statusleiste statusleiste() {
        String anzeige = zuordnung == null ? Texte.KEINE_ZUORDNUNG
                : zuordnungEingefroren ? Texte.zuordnung(zuordnung.size()) : Texte.ZUORDNUNG_ERST_NACH_KOPIEREN;
        return new Statusleiste(meldung, anzeige);
    }

    // ------------------------------------------------------------------ Profil (profil-grundlage T-6)

    /**
     * Die Anzeige des Profilzustands für die Statuszeile (D-12, AK-49): vier Zustände "kein Profil", "geladen" (Name,
     * Zahl der Einträge, die ersten 12 Zeichen der Prüfsumme; die vollständige als Kurzinfo), "fehlerhaft" (mit Zahl
     * der Fehler) und "ohne Profil fortgefahren". Nie Einträge, Typnamen, Kontextwörter oder Zeilen der Datei (AK-50).
     */
    public Profilanzeige profilanzeige() {
        if (ohneProfilFortgefahren) {
            return new Profilanzeige(Texte.PROFIL_OHNE_FORTGEFAHREN, "");
        }
        return switch (profil.art()) {
            case KEIN_PROFIL -> new Profilanzeige(Texte.PROFIL_KEIN, "");
            case GELADEN -> new Profilanzeige(
                    Texte.profilGeladen(profil.name(), profil.eintraege(),
                            profil.pruefsumme().substring(0, Texte.PRUEFSUMME_KURZ)),
                    Texte.profilKurzinfo(profil.pruefsumme()));
            case FEHLERHAFT -> new Profilanzeige(
                    Texte.profilFehlerhaft(profil.fehler().size(), profil.weitereFehler()), "");
        };
    }

    /** {@code true}, solange das Profil fehlerhaft ist und der Anwender nicht "Ohne Profil fortfahren" gewählt hat. */
    public boolean profilFehlerhaft() {
        return profil.art() == ProfilZustand.Art.FEHLERHAFT && !ohneProfilFortgefahren;
    }

    /**
     * Fragt bei fehlerhaftem Profil mit der Fehlerliste, ob ohne Profil fortgefahren wird (AK-8, AK-9). Bei der
     * ausdrücklichen Bestätigung ist der Scan frei (ohne Profil-Funde, wie {@code TextScanner.standard()}); bei
     * "Abbrechen" ändert sich nichts. Ohne fehlerhaftes Profil oder nach dem Fortfahren geschieht nichts. Die
     * Entscheidung gilt nur für diese Sitzung; beim nächsten Start gilt wieder die Profildatei.
     */
    public void ohneProfilFortfahren() {
        if (!profilFehlerhaft()) {
            return;
        }
        if (dialoge.ohneProfilFortfahren(Texte.profilFehlerliste(profil.fehler(), profil.weitereFehler()))) {
            ohneProfilFortgefahren = true;
            meldung = Texte.BEREIT;
            informieren();
        }
    }

    /**
     * Die Bedienung des Tresors dieser Sitzung (tresor-grundlage T-6): Texte, Handlungen, Startart. Über
     * {@link Tresorbedienung#tresor()} greift {@code eigene-begriffe} auf den Tresor zu; der Scan liest ihn in diesem
     * Feature nie.
     */
    public Tresorbedienung tresorbedienung() {
        return tresorbedienung;
    }

    /**
     * Meldet den Beobachtern, dass sich der Zustand des Tresors geändert haben kann (Statuszeile), und liest vorher
     * den Eintrag der eigenen Begriffe neu (P-4: nach Einrichten, Entsperren, Passwort ändern und Zurücksetzen); ist
     * der Tresor nicht entsperrt, werden die Begriffe verworfen. Laeuft eine Tresor-Handlung, wird nicht gelesen.
     */
    public void tresorGeaendert() {
        begriffeNeuLesen();
        informieren();
    }

    /**
     * Liest die eigenen Begriffe neu, ausser waehrend einer Tresor-Handlung (der Tresor blockierte den Thread).
     *
     * @return {@code true}, wenn gelesen wurde; {@code false}, wenn eine Handlung laeuft (dann nicht schreiben)
     */
    private boolean begriffeNeuLesen() {
        if (tresorbedienung.handlungLaeuft()) {
            return false;
        }
        begriffe.neuLesen();
        return true;
    }

    /**
     * Der Startdialog des Tresors (D-8): einrichten, entsperren oder "nicht lesbar", je nach Zustand; ohne Bildschirm
     * (Vorgabe der {@link Dialoge}) wird ohne Tresor fortgefahren. Danach werden die Beobachter benachrichtigt.
     */
    public void tresorStart() {
        dialoge.tresorStart(tresorbedienung);
        begriffeNeuLesen();
        informieren();
    }

    /**
     * Eine Handlung aus der Statuszeile (D-8): prüft die Datei erneut (nur die Struktur, ohne Ableitung; nie, solange
     * eine Handlung läuft) und öffnet den Dialog nur, wenn die Handlung noch angeboten wird. Danach werden die
     * Beobachter benachrichtigt (Zustand und Menü stimmen wieder).
     */
    public void tresorHandlungAnfordern(TresorHandlung handlung) {
        Objects.requireNonNull(handlung, "handlung");
        tresorbedienung.aktualisieren();
        if (tresorbedienung.handlungen().contains(handlung)) {
            dialoge.tresorDialog(tresorbedienung, handlung);
        }
        begriffeNeuLesen();
        informieren();
    }

    /**
     * Beschriftung des Fundtyps für die Fundtabelle: eingebaute Beschriftung, sonst Anzeigename des Profils, sonst
     * der Typname (AK-51). Mit angebundenen eigenen Begriffen (eigene-begriffe, AK-52) gilt dazwischen: eingebaut,
     * Admin-Profil, eigene Begriffe, feste Arten ({@link Begriffsart}), Typname.
     */
    public String typBeschriftung(Finding fund) {
        if (!begriffeAngebunden) {
            return Beschriftungen.typ(fund, profilNamen);
        }
        Map<String, String> namen = new HashMap<>(Begriffsart.festeAnzeigenamen());
        namen.putAll(begriffe.anzeigenamen());
        namen.putAll(profilNamen);
        return Beschriftungen.typ(fund, namen);
    }

    // ------------------------------------------------------------------ Eigene Begriffe (eigene-begriffe T-4)

    /** Der Text der Statuszeile zu den eigenen Begriffen (D-6): nie ein Begriff, eine Art oder ein Inhalt. */
    public String begriffeanzeige() {
        return begriffe.statustext();
    }

    /** Die Bedienung der eigenen Begriffe dieser Sitzung (für Tests und die Ansicht). */
    public Begriffsbedienung begriffsbedienung() {
        return begriffe;
    }

    /**
     * "Begriff merken" (D-8, Plan 1.7): Die Markierung {@code [start, ende)} des gescannten Textes wird nach der
     * Begriffsregel geprüft (nichts im Tresor, keine Markierung bei Ablehnung, AK-18); nach der Wahl der Art im Dialog
     * wird zuerst die Stelle wie bei {@link #markierungHinzufuegen} geschützt (Schutz geht vor) und danach neu gelesen
     * (Zustand und Doppelte prüfen, AK-12, AK-19, AK-20) und der Begriff in den Tresor geschrieben. Kann nicht
     * gespeichert werden (Neu-Lesen zeigt "verändert", gesperrt, nicht lesbar oder gelöscht, laufende Tresor-Handlung,
     * Schreibfehler, Grenze, Begriff nicht aufgenommen), bleibt die Markierung bestehen und die Meldung nennt
     * "Nichts gemerkt" (AK-21). Stellt erst das Neu-Lesen nach dem Dialog fest, dass ein zweites Programm das Wort
     * inzwischen gemerkt hat, bleibt die Stelle markiert und die Ablehnung "schon gemerkt" wird gemeldet (AK-19, Schutz
     * geht vor); "bereits gemerkt" ohne Markierung gilt nur für die Prüfung vor dem Dialog. Die Fundliste ändert
     * sich nur um die manuellen Funde (P-3); der Begriff gilt ab dem nächsten Scan (D-9). Ohne gültigen Scan, ohne
     * angewendete Begriffe oder während einer Tresor-Handlung geschieht nichts (die Funktion ist gesperrt).
     * "Abbrechen" im Dialog ändert nichts und meldet nichts (AK-14). Ohne Tresordatei wird vor der Prüfung der Begriffe
     * "Tresor einrichten" angeboten (bedienung-aufraeumen T-2); danach läuft der Ablauf unverändert mit der
     * ausdrücklichen Wahl der Art weiter, bei Abbruch meldet die Sitzung "nicht eingerichtet" und merkt nichts.
     *
     * @throws IndexOutOfBoundsException wenn die Markierung nicht im Text liegt
     */
    public void begriffMerken(int start, int ende) {
        if (!bedienzustand().istAktiv(Funktion.BEGRIFF_MERKEN)) {
            return;
        }
        EigeneBegriffe.Markierung markierung = EigeneBegriffe.pruefeMarkierung(text, start, ende);
        if (markierung.ablehnung().isPresent()) {
            meldung = Texte.begriffAblehnung(markierung.ablehnung().get());
            informieren();
            return;
        }
        String gescannt = text;
        String wort = gescannt.substring(markierung.start(), markierung.ende());
        if (begriffe.zustand() == Begriffszustand.TRESOR_NICHT_EINGERICHTET) {
            if (!tresorEinrichtenAnbieten()) {
                meldung = Texte.TRESOR_NICHT_EINGERICHTET_MELDUNG + Texte.NICHTS_GEMERKT;
                informieren();
                return;
            }
            // wie nach dem Dialog "Begriff merken": nur mit demselben, noch gültigen Scan weiter
            if (zustand != ScanZustand.GUELTIG || gescannt != text) {
                return;
            }
        }
        Optional<EigeneBegriffe.Ablehnung> doppelt = begriffe.pruefeNeu(wort);
        if (doppelt.isPresent()) {
            meldung = Texte.begriffAblehnung(doppelt.get());
            informieren();
            return;
        }
        List<Begriffsart> arten = Begriffsart.zurWahl(profil);
        Optional<Begriffsart> art = dialoge.begriffMerken(wort, arten);
        // "gescannt != text" ist absichtlich ein Referenzvergleich: nur ein neuer Scan ersetzt das Feld "text"
        if (art.isEmpty() || !arten.contains(art.get()) || zustand != ScanZustand.GUELTIG || gescannt != text) {
            return;
        }
        // Schutz geht vor (Nachtrag zu T-6): Nach bestätigter Art wird die Stelle immer geschützt, auch wenn danach
        // nichts gespeichert werden kann.
        markierungHinzufuegen(markierung.start(), markierung.ende());
        String markierungsmeldung = meldung;
        if (!begriffeNeuLesen()) {
            // ohne frisches Lesen wird nie mit altem Stand geschrieben
            meldung = Texte.BEGRIFFE_SPERRE_HANDLUNG + Texte.NICHTS_GEMERKT;
            informieren();
            return;
        }
        if (begriffe.zustand() != Begriffszustand.ANGEWENDET) {
            begriffeNichtAngewendetMelden(Texte.NICHTS_GEMERKT);
            return;
        }
        doppelt = begriffe.pruefeNeu(wort);
        if (doppelt.isPresent()) {
            meldung = Texte.begriffAblehnung(doppelt.get());
            informieren();
            return;
        }
        Tresorbedienung.Antwort antwort = begriffe.merken(wort, art.get());
        if (antwort.erfolg()) {
            meldung = markierungsmeldung + " " + Texte.BEGRIFF_GEMERKT;
            informieren();
            return;
        }
        meldung = antwort.meldung();
        boolean fehlerdialog = begriffe.letztesErgebnis().filter(e -> e != TresorErgebnis.GESPERRT).isPresent();
        informieren();
        if (fehlerdialog) {
            dialoge.fehler(antwort.meldung());
        }
    }

    /**
     * "Eigene Begriffe verwalten" (D-10, Plan 1.8): liest den Eintrag neu und öffnet den Dialog mit der
     * {@link Begriffsliste}; Öffnen und Schließen schreiben nichts (AK-42). Sind die Begriffe nicht angewendet, nennt
     * die Meldung den Grund und der Dialog öffnet nicht (AK-6). Jedes Ergebnis eines Entfernens erscheint als Meldung
     * in der Statusleiste.
     */
    public void begriffeVerwalten() {
        if (!bedienzustand().istAktiv(Funktion.BEGRIFFE_VERWALTEN)) {
            return;
        }
        begriffeNeuLesen();
        if (begriffe.zustand() == Begriffszustand.TRESOR_NICHT_EINGERICHTET && !tresorEinrichtenAnbieten()) {
            meldung = Texte.TRESOR_NICHT_EINGERICHTET_MELDUNG + Texte.NICHTS_GEMERKT;
            informieren();
            return;
        }
        if (begriffe.zustand() != Begriffszustand.ANGEWENDET) {
            begriffeNichtAngewendetMelden("");
            return;
        }
        informieren();
        dialoge.begriffeVerwalten(new Begriffsliste(begriffe, dialoge, this::begriffeNeuLesen, this::begriffeMeldung));
        informieren();
    }

    /**
     * Öffnet "Tresor einrichten" (Bauart Statuszeile: Abbrechen, Esc schreibt nichts) und liest danach neu.
     *
     * @return {@code true} nur, wenn danach die Begriffe angewendet werden
     */
    private boolean tresorEinrichtenAnbieten() {
        dialoge.tresorDialog(tresorbedienung, TresorHandlung.EINRICHTEN);
        begriffeNeuLesen();
        informieren();
        return begriffe.zustand() == Begriffszustand.ANGEWENDET;
    }

    /**
     * Meldet nach dem Neu-Lesen, dass die Begriffe nicht angewendet werden: hat der Tresor "veraendert" gemeldet, mit
     * dem Tresortext unveraendert (und einem Fehlerdialog, AK-12), sonst mit dem Sperrgrund des Zustands. Der
     * {@code zusatz} sagt, was nicht geschah.
     */
    private void begriffeNichtAngewendetMelden(String zusatz) {
        Optional<Tresorbedienung.Antwort> veraendert = begriffe.leseVeraendert(zusatz);
        meldung = veraendert.map(Tresorbedienung.Antwort::meldung).orElse(begriffe.sperrgrund().orElse("") + zusatz);
        informieren();
        if (veraendert.isPresent()) {
            dialoge.fehler(meldung);
        }
    }

    private void begriffeMeldung(String neueMeldung) {
        meldung = neueMeldung;
        informieren();
    }

    // ------------------------------------------------------------------ Dateien (datei-import-stufe1 T-3)

    /** Die geladene Datei, solange der Dateimodus besteht (für die Ansicht: Text des Eingabefeldes). */
    public Optional<GeladeneDatei> geladeneDatei() {
        return datei.datei();
    }

    /** Zählt jedes Laden und Verwerfen einer Datei; wer es sich merkt, hält keinen Verweis auf die Datei selbst. */
    public long dateiStand() {
        return dateiStand;
    }

    /**
     * {@code true}, wenn der Fund der Tabellenzeile nicht ersetzt werden kann (AK-38): bei einer Office-Datei ein Fund
     * über eine Einheitsgrenze oder eine Trennstelle. Die Tabelle kennzeichnet ihn; solange er angewählt ist, bleibt
     * "Datei speichern" gesperrt. Bei einer ungültigen Zeile {@code false}.
     */
    public boolean nichtErsetzbar(int zeile) {
        List<FundZeile> alle = zeilen();
        return zeile >= 0 && zeile < alle.size() && datei.nichtErsetzbar(alle.get(zeile).fund());
    }

    /** Der Dateiname ohne Ordner für das Anzeigefeld (D-11); leer ausserhalb des Dateimodus. */
    public Optional<String> dateianzeige() {
        return datei.anzeigename();
    }

    /** Der Dateibericht (AK-7): feste Texte und Zahlen; leer ausserhalb des Dateimodus. */
    public Optional<String> dateibericht() {
        return datei.datei().map(d -> Texte.dateibericht(d.bericht()));
    }

    /** Der Hinweis zum Format der geladenen Datei; leer, solange kein Dateimodus besteht (AK-2, AK-4). */
    public Optional<String> dateihinweis() {
        return datei.datei().map(d -> Texte.dateihinweis(d.format()));
    }

    /** Der Zustand des Dateimodus für Tests: nur Zahlen und Wahrheitswerte. */
    public Dateibedienung dateibedienung() {
        return datei;
    }

    /**
     * "Datei öffnen …" (AK-1 bis AK-4): fragt über {@link Dialoge#dateiZumOeffnen()} nach der Datei, prüft den Namen
     * ohne Dateizugriff (M-1, M-2; dann ändert sich nichts ausser der Meldung) und fragt bei nicht leerem Eingabefeld
     * mit {@link Rueckfrage#EINGABE_ERSETZEN} (Vorgabe "Abbrechen"). Gelesen wird im Hintergrund
     * ({@link DateiAuftrag#ausfuehren()}); das Ergebnis kommt über {@link #dateiAbgeschlossen}.
     *
     * @param eingabe der aktuelle Text des Eingabefeldes (nur zur Rückfrage)
     * @return der Auftrag für den Hintergrund; leer, wenn nichts geladen wird
     */
    public Optional<DateiAuftrag> dateiOeffnenAnfordern(String eingabe) {
        Objects.requireNonNull(eingabe, "eingabe");
        if (!bedienzustand().istAktiv(Funktion.DATEI_OEFFNEN)) {
            return Optional.empty();
        }
        Optional<String> pfad = dialoge.dateiZumOeffnen();
        if (pfad == null || pfad.isEmpty()) {
            return Optional.empty();
        }
        Dateiquelle quelle;
        try {
            quelle = Dateiquelle.aus(pfad.get());
        } catch (DateiAbgelehnt e) {
            dateiAbgelehntMelden(e);
            return Optional.empty();
        }
        if (!Leerraum.istLeer(eingabe) && !dialoge.bestaetigt(Rueckfrage.EINGABE_ERSETZEN)) {
            return Optional.empty();
        }
        if (!bedienzustand().istAktiv(Funktion.DATEI_OEFFNEN)) {
            return Optional.empty();
        }
        return dateiAuftragStarten(DateiAuftrag.laden(quelle, texterkennung), ladeStatus(quelle.format()));
    }

    /** Der Status beim Laden: bei PDF "Datei wird gelesen" (pdf AK-56), bei einem Bild "Texterkennung läuft". */
    private static String ladeStatus(Dateiformat format) {
        if (format.istBild()) {
            return Texte.TEXTERKENNUNG_LAEUFT;
        }
        return format == Dateiformat.PDF ? Texte.DATEI_WIRD_GELESEN : Texte.DATEI_WIRD_GEPRUEFT;
    }

    /**
     * "Datei speichern …" (AK-49 bis AK-55): nur im Dateimodus nach einem gültigen Scan. Übergeben wird dem Auftrag
     * ausschliesslich der Text aus Bereich 3 ({@link #textFuerKi()}) des gültigen Scans und die dazu angewählten
     * Funde, nie der Text aus Bereich 1 und nie ein veralteter Stand; nach jeder Zustandsänderung, die den Scan
     * ungültig macht (Text geändert, neue Datei, Zurücksetzen, Beenden), ist die Funktion gesperrt, bis wieder ein
     * gültiger Scan vorliegt. Die Reihenfolge der Rückfragen: bei einem Bild immer zuerst
     * {@link Rueckfrage#TEXTERKENNUNG} (datei-import-screenshots D-11), dann ohne angewählten Fund
     * {@link Rueckfrage#OHNE_ERSETZUNG_SPEICHERN}, bei CSV mit Trennzeichen in Funden {@link Rueckfrage#CSV_AUFBAU},
     * bei einer PDF-Datei mit nicht Übernommenem {@link Rueckfrage#PDF_NICHT_UEBERNOMMEN} (pdf AK-28), dann der
     * Dialog für das Ziel (bei PDF mit dem Format {@code .txt}, {@link Dateiformat#ausgabe()}), die Prüfung des
     * Ziels gegen alle Quellen der Sitzung (D-26) und bei einem bestehenden Ziel {@link Rueckfrage#ZIEL_ERSETZEN}.
     * Geschrieben wird im Hintergrund.
     *
     * @return der Auftrag für den Hintergrund; leer, wenn nichts gespeichert wird
     */
    public Optional<DateiAuftrag> dateiSpeichernAnfordern() {
        if (!bedienzustand().istAktiv(Funktion.DATEI_SPEICHERN)) {
            return Optional.empty();
        }
        GeladeneDatei geladen = datei.datei().orElseThrow();
        Live stand = live;
        // datei-import-screenshots T-11 (D-11, D-28, AK-46): bei einem Bild immer zuerst, nicht abschaltbar
        if (geladen.format().istBild() && !dialoge.bestaetigt(Rueckfrage.TEXTERKENNUNG)) {
            return Optional.empty();
        }
        List<Finding> gewaehlt = angewaehlteFunde();
        if (gewaehlt.isEmpty() && !dialoge.bestaetigt(Rueckfrage.OHNE_ERSETZUNG_SPEICHERN)) {
            return Optional.empty();
        }
        int csv = geladen.format() == Dateiformat.CSV ? Dateibedienung.csvStellen(gewaehlt) : 0;
        if (csv > 0 && !dialoge.bestaetigtMitZahl(Rueckfrage.CSV_AUFBAU, csv)) {
            return Optional.empty();
        }
        // Erweitert durch datei-import-pdf T-6 (AK-28, D-11): Rückfrage nach den Zahlen, bevor ein Ziel gewählt wird
        Optional<Dateibericht.Pdf> pdf = geladen.bericht().pdf();
        if (pdf.isPresent() && pdf.get().rueckfrageNoetig()
                && !dialoge.bestaetigtMitText(Rueckfrage.PDF_NICHT_UEBERNOMMEN,
                        Texte.pdfNichtUebernommenFrage(pdf.get()))) {
            return Optional.empty();
        }
        // Erweitert durch datei-import-pdf T-6 (AK-40): Vorschlag und Dialog nennen die Ausgabe (.txt bei PDF)
        Optional<String> pfad = dialoge.dateiZumSpeichern(
                Dateibedienung.vorschlag(geladen.format(), Texte.VORSCHLAG_NAME), geladen.format().ausgabe());
        if (pfad == null || pfad.isEmpty()) {
            return Optional.empty();
        }
        Ziel ziel = zielPruefen(pfad.get(), geladen.format());
        if (ziel == null) {
            return Optional.empty();
        }
        boolean ersetzen = ziel.besteht();
        if (ersetzen && !dialoge.bestaetigt(Rueckfrage.ZIEL_ERSETZEN)) {
            return Optional.empty();
        }
        // Nach den Rückfragen muss genau der Stand gelten, der gefragt wurde (wie beim Kopieren).
        if (!bedienzustand().istAktiv(Funktion.DATEI_SPEICHERN) || live != stand) {
            return Optional.empty();
        }
        DateiAuftrag auftrag = DateiAuftrag.speichern(geladen, textFuerKi(), gewaehlt, abgewaehlteWerte(),
                stand.zuordnung(), gescannteFunktion, ziel, ersetzen);
        return dateiAuftragStarten(auftrag, Texte.DATEI_WIRD_GESPEICHERT);
    }

    /**
     * "Datei zurückübersetzen …" (AK-60 bis AK-63): nur mit eingefrorener Zuordnung mit mindestens einem Platzhalter
     * (D-25). Die Quelle durchläuft dieselben Prüfungen wie beim Laden; sie wird als Quelle der Rückübersetzung
     * gemerkt (D-26). Laden und Zurückübersetzen laufen im Hintergrund; danach fragt {@link #dateiAbgeschlossen}.
     *
     * @return der Auftrag für den Hintergrund; leer, wenn nichts geschieht
     */
    public Optional<DateiAuftrag> dateiZurueckuebersetzenAnfordern() {
        if (!bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN)) {
            return Optional.empty();
        }
        Optional<String> pfad = dialoge.dateiZumOeffnen();
        if (pfad == null || pfad.isEmpty()) {
            return Optional.empty();
        }
        Dateiquelle quelle;
        try {
            quelle = Dateiquelle.aus(pfad.get());
        } catch (DateiAbgelehnt e) {
            dateiAbgelehntMelden(e);
            return Optional.empty();
        }
        // Erweitert durch datei-import-pdf T-6 (D-22, AK-43) und screenshots T-11 (AK-48): eine PDF-Datei und ein
        // Bild sind nie Quelle der Rückübersetzung; M-22, bevor ein Auftrag entsteht (die Texterkennung läuft nicht),
        // der Zustand bleibt (auch die Quelle der Rückübersetzung)
        if (quelle.format() == Dateiformat.PDF || quelle.format().istBild()) {
            dateiAbgelehntMelden(new DateiAbgelehnt(Ablehnung.PDF_NICHT_ZURUECK), null);
            return Optional.empty();
        }
        if (!bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN)) {
            return Optional.empty();
        }
        datei.rueckQuelleSetzen(quelle);
        return dateiAuftragStarten(DateiAuftrag.uebersetzen(quelle, zuordnung), Texte.DATEI_WIRD_GEPRUEFT);
    }

    /**
     * Übernimmt das Ergebnis eines Dateiauftrags (auf dem Ereignis-Thread). Der Rückruf eines anderen als des
     * laufenden Auftrags wird still ignoriert. Nach dem Laden beginnt der Dateimodus (Fundliste leer, Eingabefeld
     * schreibgeschützt, Zuordnung unverändert); nach dem Speichern wird die Zuordnung wie bei "Für KI kopieren"
     * eingefroren (D-25); nach dem Zurückübersetzen erscheinen Ergebnis und Liste "Nicht zurückübersetzt" in Bereich 4
     * und die Rückfragen vor dem Schreiben folgen.
     *
     * @return der Folgeauftrag (Schreiben der zurückübersetzten Datei); sonst leer
     */
    public Optional<DateiAuftrag> dateiAbgeschlossen(DateiAuftrag auftrag, DateiErgebnis ergebnis) {
        Objects.requireNonNull(auftrag, "auftrag");
        Objects.requireNonNull(ergebnis, "ergebnis");
        if (auftrag != laufenderDateiAuftrag) {
            return Optional.empty();
        }
        laufenderDateiAuftrag = null;
        switch (auftrag.art()) {
            case LADEN -> dateiGeladen(auftrag.quelle(), ergebnis.datei());
            case SPEICHERN -> dateiGespeichert(auftrag, ergebnis);
            case UEBERSETZEN -> {
                return uebersetzt(auftrag, ergebnis);
            }
            case SCHREIBEN -> {
                meldung = Texte.rueckDateiGespeichert(ergebnis.stellen());
                informieren();
            }
        }
        return Optional.empty();
    }

    /**
     * Meldet eine Ablehnung (M-1 bis M-18) eines Dateiauftrags: nur der feste Text zum Aufzählungswert. Der Zustand
     * bleibt wie vor dem Auftrag; ein gültiger Scan bleibt gültig, so dass erneut gespeichert werden kann (AK-55).
     */
    public void dateiAbgelehnt(DateiAuftrag auftrag, DateiAbgelehnt abgelehnt) {
        Objects.requireNonNull(auftrag, "auftrag");
        Objects.requireNonNull(abgelehnt, "abgelehnt");
        if (auftrag != laufenderDateiAuftrag) {
            return;
        }
        laufenderDateiAuftrag = null;
        auftrag.verwerfen();
        dateiAbgelehntMelden(abgelehnt, auftrag.quellformat());
    }

    /** Meldet einen unerwarteten Fehler eines Dateiauftrags: fester Text mit Klassennamen, nie dessen Meldung. */
    public void dateiFehlgeschlagen(DateiAuftrag auftrag, Throwable fehler) {
        Objects.requireNonNull(auftrag, "auftrag");
        Objects.requireNonNull(fehler, "fehler");
        if (auftrag != laufenderDateiAuftrag) {
            return;
        }
        laufenderDateiAuftrag = null;
        auftrag.verwerfen();
        meldung = Texte.FEHLER;
        informieren();
        dialoge.fehler(Texte.fehlerMeldung(fehler));
    }

    private Optional<DateiAuftrag> dateiAuftragStarten(DateiAuftrag auftrag, String statusMeldung) {
        laufenderDateiAuftrag = auftrag;
        meldung = statusMeldung;
        informieren();
        return Optional.of(auftrag);
    }

    private void dateiAbgelehntMelden(DateiAbgelehnt abgelehnt) {
        dateiAbgelehntMelden(abgelehnt, null);
    }

    /** Wie oben, mit dem Format der Quelle für die PDF-Fassungen von M-4, M-7, M-10 und M-16 (D-21). */
    private void dateiAbgelehntMelden(DateiAbgelehnt abgelehnt, Dateiformat quelle) {
        meldung = Texte.ablehnung(abgelehnt, quelle);
        informieren();
        dialoge.fehler(meldung);
    }

    /** Beginnt den Dateimodus: Fundliste leer, kein Scan, Zuordnung unverändert bis zum nächsten Scan (AK-4). */
    private void dateiGeladen(Dateiquelle quelle, GeladeneDatei geladen) {
        verwerfeFunde();
        zustand = ScanZustand.KEIN_SCAN;
        vorherigerZustand = ScanZustand.KEIN_SCAN;
        generation++;
        datei.geladen(quelle, geladen);
        dateiStand++;
        meldung = Texte.dateiGeladen(geladen.bericht(), geladen.einheitenzahl());
        informieren();
    }

    /** Nach dem Speichern friert die Zuordnung wie beim Kopieren für die KI ein (D-25). */
    private void dateiGespeichert(DateiAuftrag auftrag, DateiErgebnis ergebnis) {
        // Erweitert durch datei-import-stufe1 T-5 (AK-34): Blieben abgewählte Funde an nicht ersetzbarer Stelle
        // (Restsuche) stehen, nennt die Meldung ihre Zahl.
        String gespeichert = Texte.dateiGespeichert(ergebnis.stellen())
                + (ergebnis.stehenGeblieben() > 0 ? " " + Texte.stehenGeblieben(ergebnis.stehenGeblieben()) : "");
        // Zweite Sicherung: Eingefroren wird nur, wenn der Stand seit dem Auftrag unveraendert ist; sonst koennten
        // Zuordnung und ausgegebene Fassung (Datei, Zwischenablage) auseinanderlaufen.
        if (zustand != ScanZustand.GUELTIG || live.zuordnung() != auftrag.zuordnung()) {
            meldung = gespeichert + " " + Texte.NICHT_EINGEFROREN;
            informieren();
            return;
        }
        boolean geaendert = platzhalterGeaendert(zuletztKopierteZuordnung, auftrag.zuordnung());
        zuordnung = auftrag.zuordnung();
        zuordnungEingefroren = true;
        zuletztKopierteZuordnung = zuordnung;
        meldung = gespeichert + (geaendert ? " " + Texte.PLATZHALTER_GEAENDERT : "");
        informieren();
    }

    /** Ergebnis der Rückübersetzung anzeigen, dann die Rückfragen vor dem Schreiben (AK-61, AK-63). */
    private Optional<DateiAuftrag> uebersetzt(DateiAuftrag auftrag, DateiErgebnis ergebnis) {
        Rueckgabe rueck = ergebnis.rueckgabe();
        Rueckuebersetzung neu = new Rueckuebersetzung(rueck.text(), rueck.offen(), rueck.platzhalterGesamt());
        rueckuebersetzung = neu;
        String ergebnisMeldung = !neu.offen().isEmpty() ? Texte.nichtZurueckuebersetzt(neu.offen().size())
                : neu.platzhalterGesamt() == 0 ? Texte.KEINE_PLATZHALTER : Texte.ALLE_ZURUECK;
        meldung = ergebnisMeldung;
        informieren();
        Dateiformat format = auftrag.quelle().format();
        String abbruch = ergebnisMeldung + " " + Texte.RUECK_DATEI_NICHT_GESPEICHERT;
        if (!dialoge.bestaetigt(Rueckfrage.KLARTEXT_SPEICHERN)
                || (ergebnis.csvStellen() > 0
                        && !dialoge.bestaetigtMitZahl(Rueckfrage.CSV_AUFBAU, ergebnis.csvStellen()))) {
            return rueckNichtSchreiben(rueck, abbruch);
        }
        Optional<String> pfad = dialoge.dateiZumSpeichern(
                Dateibedienung.vorschlag(format, Texte.VORSCHLAG_NAME_RUECK), format);
        if (pfad == null || pfad.isEmpty()) {
            return rueckNichtSchreiben(rueck, abbruch);
        }
        Ziel ziel = zielPruefen(pfad.get(), format);
        if (ziel == null) {
            return rueckNichtSchreiben(rueck, null);
        }
        boolean ersetzen = ziel.besteht();
        if (ersetzen && !dialoge.bestaetigt(Rueckfrage.ZIEL_ERSETZEN)) {
            return rueckNichtSchreiben(rueck, abbruch);
        }
        int stellen = rueck.platzhalterGesamt() - rueck.offen().size();
        return dateiAuftragStarten(DateiAuftrag.schreiben(ziel, ersetzen, rueck.bytes(), stellen),
                Texte.DATEI_WIRD_GESPEICHERT);
    }

    /** Verwirft die Bytes der zurückübersetzten Datei (Klartext), weil nicht geschrieben wird; Meldung optional. */
    private Optional<DateiAuftrag> rueckNichtSchreiben(Rueckgabe rueck, String neueMeldung) {
        Arrays.fill(rueck.bytes(), (byte) 0);
        if (neueMeldung != null) {
            meldung = neueMeldung;
            informieren();
        }
        return Optional.empty();
    }

    /** Prüft das Ziel gegen alle Quellen der Sitzung (D-26); bei Ablehnung Meldung und {@code null}. */
    private Ziel zielPruefen(String pfad, Dateiformat format) {
        try {
            return Dateien.zielPruefen(pfad, format, datei.quellen());
        } catch (DateiAbgelehnt e) {
            dateiAbgelehntMelden(e, format);
            return null;
        }
    }

    /** Die angewählten Funde des gültigen Scans in Fundreihenfolge. */
    private List<Finding> angewaehlteFunde() {
        List<Finding> gewaehlt = new ArrayList<>();
        for (int i = 0; i < funde.size(); i++) {
            if (angewaehlt[i]) {
                gewaehlt.add(funde.get(i));
            }
        }
        return gewaehlt;
    }

    /**
     * Die Werte, die der Anwender abgewählt hat (für die Restsuche der Office-Formate, D-24). Ein Wert, der an
     * irgendeiner Stelle angewählt ist, gehört nicht dazu (S-5): Er soll ersetzt werden und darf auch im Rest nicht
     * stehen bleiben.
     */
    private Set<String> abgewaehlteWerte() {
        Set<String> werte = new HashSet<>();
        for (int i = 0; i < funde.size(); i++) {
            if (!angewaehlt[i]) {
                werte.add(funde.get(i).originalValue());
            }
        }
        for (int i = 0; i < funde.size(); i++) {
            if (angewaehlt[i]) {
                werte.remove(funde.get(i).originalValue());
            }
        }
        return werte;
    }

    /** Nur Zustand und Zahlen, nie Text. */
    @Override
    public String toString() {
        return "Sitzung[zustand=" + zustand + ", funde=" + funde.size() + ", zuordnung="
                + (zuordnung == null ? 0 : zuordnung.size()) + "]";
    }

    // ------------------------------------------------------------------ intern

    private static void schalte(Set<Funktion> aktiv, Map<Funktion, String> sperrgrund, Funktion funktion,
                                boolean bedienbar, String grund) {
        if (bedienbar) {
            aktiv.add(funktion);
        } else {
            sperrgrund.put(funktion, grund);
        }
    }

    private String sperrgrundOhneGueltigenScan() {
        return switch (zustand) {
            case LAEUFT -> Texte.SCAN_LAEUFT;
            case VERALTET -> Texte.NEUER_SCAN_NOETIG;
            case KEIN_SCAN, GUELTIG -> Texte.ERST_SCANNEN;
        };
    }

    private Optional<ScanAuftrag> ablehnen(String grund) {
        meldung = grund;
        informieren();
        return Optional.empty();
    }

    private boolean istLaufenderAuftrag(ScanAuftrag auftrag) {
        return zustand == ScanZustand.LAEUFT && auftrag == laufenderAuftrag;
    }

    private void zurueckZumVorherigenZustand() {
        zustand = vorherigerZustand;
        laufenderAuftrag = null;
        meldung = switch (zustand) {
            case VERALTET -> Texte.NEUER_SCAN_NOETIG;
            case GUELTIG -> zaehlung(funde, angewaehlt) + auswahlHinweis(live)
                    + hinweisOhneBegriffe(letzterScanOhneBegriffe);
            case KEIN_SCAN, LAEUFT -> Texte.BEREIT;
        };
    }

    /** Der Anhang " Scan ohne eigene Begriffe." (AK-4); leer, wenn der Scan mit Begriffen lief oder ohne Anbindung. */
    private static String hinweisOhneBegriffe(boolean ohneBegriffe) {
        return ohneBegriffe ? " " + Texte.SCAN_OHNE_BEGRIFFE : "";
    }

    private void verwerfeFunde() {
        gescannteFunktion = null;
        text = "";
        funde = List.of();
        angewaehlt = new boolean[0];
        live = Live.LEER;
    }

    /**
     * Berechnet Live-Ergebnis, Zeilen und Meldung für die Auswahl und schreibt sie erst danach fest. Scheitert die
     * Berechnung, bleibt der bisherige Zustand vollständig erhalten und die Ausnahme erreicht den Aufrufer.
     */
    private void auswahlUebernehmen(boolean[] neueAuswahl) {
        Live neuesLive = berechne(text, funde, neueAuswahl);
        String neueMeldung = zaehlung(funde, neueAuswahl) + auswahlHinweis(neuesLive);
        angewaehlt = neueAuswahl;
        live = neuesLive;
        zuordnungFolgtLive(neuesLive);
        meldung = neueMeldung;
        informieren();
    }

    /** Die aktive Zuordnung folgt dem Live-Ergebnis, solange sie nicht eingefroren ist (A-2). */
    private void zuordnungFolgtLive(Live neuesLive) {
        if (!zuordnungEingefroren) {
            zuordnung = neuesLive.zuordnung();
        }
    }

    /**
     * Hinweis für die Statusmeldung, wenn die eingefrorene Zuordnung nicht mehr zur Live-Auswahl passt (A-2);
     * sonst leer. Nur ein fester Text.
     */
    private String auswahlHinweis(Live neuesLive) {
        return zuordnungEingefroren && !neuesLive.zuordnung().equals(zuordnung)
                ? " " + Texte.AUSWAHL_NACH_KOPIEREN_GEAENDERT : "";
    }

    /** Berechnet alles, was aus Text, Funden und Auswahl folgt, ohne den Zustand zu ändern. */
    private Live berechne(String eingabe, List<Finding> alleFunde, boolean[] auswahl) {
        List<Finding> gewaehlt = new ArrayList<>();
        for (int i = 0; i < alleFunde.size(); i++) {
            if (auswahl[i]) {
                gewaehlt.add(alleFunde.get(i));
            }
        }
        PseudonymizationResult ergebnis = pseudonymizer.pseudonymize(eingabe, gewaehlt);
        Map<FundSchluessel, String> platzhalter = PlatzhalterJeFund.aus(ergebnis.mapping());
        List<FundZeile> neueZeilen = new ArrayList<>(alleFunde.size());
        for (int i = 0; i < alleFunde.size(); i++) {
            Finding fund = alleFunde.get(i);
            String zeilenPlatzhalter = null;
            if (auswahl[i]) {
                zeilenPlatzhalter = platzhalter.get(new FundSchluessel(fund.type().name(), fund.originalValue()));
                if (zeilenPlatzhalter == null) {
                    throw new IllegalStateException("Kein Platzhalter für einen angewählten Fund");
                }
            }
            neueZeilen.add(new FundZeile(fund, auswahl[i], zeilenPlatzhalter));
        }
        return new Live(ergebnis.text(), ergebnis.mapping(), List.copyOf(neueZeilen));
    }

    private static String zaehlung(List<Finding> alleFunde, boolean[] auswahl) {
        int gewaehlt = 0;
        int fraglich = 0;
        for (int i = 0; i < alleFunde.size(); i++) {
            if (auswahl[i]) {
                gewaehlt++;
            }
            if (ConfidenceLevel.of(alleFunde.get(i).confidence()) == ConfidenceLevel.FRAGLICH) {
                fraglich++;
            }
        }
        return Texte.zaehlung(alleFunde.size(), gewaehlt, fraglich);
    }

    private void informieren() {
        for (Runnable b : List.copyOf(beobachter)) {
            b.run();
        }
    }
}
