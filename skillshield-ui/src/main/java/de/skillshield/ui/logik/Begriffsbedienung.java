package de.skillshield.ui.logik;

import de.skillshield.core.profil.EigeneBegriffe;
import de.skillshield.core.recognizer.Recognizer;
import de.skillshield.vault.Lesung;
import de.skillshield.vault.Tresor;
import de.skillshield.vault.TresorErgebnis;
import de.skillshield.vault.TresorZustand;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Bedienlogik der eigenen Begriffe (eigene-begriffe T-4, Plan 1.6 bis 1.8; D-1, D-6, D-7, D-9, D-10, D-14). Die Klasse
 * haelt den {@link Tresor}, den zuletzt gelesenen und geprueften Stand ({@link EigeneBegriffe}) und den daraus gebauten
 * Erkenner. Sie kennt weder Swing noch AWT und hat keine eigene Lese- oder Schreibstelle fuer Dateien (D-1): Gelesen
 * und geschrieben wird nur ueber {@code Tresor.eintragLesen("begriffe")} und {@code Tresor.eintragSchreiben}. Es gibt
 * keinen Aufruf von {@code eintragEntfernen}; der Eintrag bleibt auch ohne Begriffe mit dem Kopf bestehen.
 *
 * <p><b>Zustand.</b> {@link #zustand()} wird bei jedem Aufruf aus {@code Tresor.zustand()} (nicht blockierend) und dem
 * gelesenen Stand abgeleitet (Plan 1.6). Ist der Tresor nicht entsperrt, gilt der gelesene Stand nie: Jeder Zugriff
 * dieser Klasse verwirft ihn dann ({@link #verwerfen()}), auch wenn ein Ereignis verpasst wurde (S-1). Ein entsperrter
 * Tresor ohne gelesenen Stand (noch nicht gelesen oder nach "verwerfen") gilt vorsichtig als "Begriffe nicht lesbar":
 * nichts wird angewendet, nichts geschrieben. Texte und Anzeige folgen immer {@code tresor.zustand()}, nie allein
 * einem Schreibergebnis (Nachtrag der Hauptsitzung vom 04.12.2026).
 *
 * <p><b>Lesen.</b> {@link #neuLesen()} liest den Eintrag ueber den Tresor (der die Datei bei jedem Aufruf selbst neu
 * liest, D-9) und prueft ihn mit {@link EigeneBegriffe#lesen}; die Lesung wird sofort nach dem Auswerten mit
 * {@code Lesung.ueberschreiben()} geleert, die Kopie der Bytes ueberschrieben (S-1). Ein nicht lesbarer Eintrag wird
 * nie repariert, ueberschrieben oder entfernt (D-7): Im Zustand "Begriffe nicht lesbar" gibt es keinen Aufruf von
 * {@code eintragSchreiben}.
 *
 * <p><b>Schreiben.</b> {@link #merken} und {@link #entfernen} bauen den neuen Stand, schreiben seine kanonischen Bytes
 * und ueberschreiben den Schreibpuffer danach auf jedem Weg. Erst nach {@code OK} wird der neue Stand (und sein
 * Erkenner) uebernommen; bei {@code NICHT_GESPEICHERT} und {@code GRENZE_UEBERSCHRITTEN} bleibt der Stand unveraendert
 * (der neue Begriff gilt nicht), nach {@code VERAENDERT} und {@code GESPERRT} werden Stand und Erkenner in jedem
 * Folgezustand verworfen. Ein Scan, der schon laeuft, behaelt den Erkenner, mit dem er gestartet wurde.
 *
 * <p>Kein Text, kein {@code toString()}, keine Ausnahme nennt einen Begriff, eine Art oder einen Inhalt (D-14); die
 * Meldungen sind feste Texte aus {@link Texte} und die Tresortexte unveraendert. Nicht threadsicher: alle Aufrufe
 * kommen vom Ereignis-Thread. Begriffe liegen als {@code String} im Speicher, solange der Tresor entsperrt ist; sie
 * lassen sich nicht ueberschreiben und bleiben bis zur Speicherbereinigung (Grenze G-12). Aufrufer rufen
 * {@link #neuLesen()} nie, solange eine Tresor-Handlung laeuft (der Tresor blockierte dann den Ereignis-Thread).
 */
public final class Begriffsbedienung {

    /** Name des Tresor-Eintrags. */
    static final String EINTRAG = "begriffe";

    /**
     * Beobachter nur fuer Tests: sieht jede Lesung und jede Kopie nach dem Gebrauch und jeden Schreibpuffer nach dem
     * Ueberschreiben (harte Pruefung der Regel "Bytes nach Gebrauch ueberschreiben"). Im Produkt tut er nichts.
     */
    interface Nachweis {
        /** Nach dem Auswerten einer Lesung: die Lesung (nach {@code ueberschreiben()}) und die
         * Kopie ihres Inhalts (nach dem Ueberschreiben), oder {@code null}, wenn es keinen Inhalt gab. */
        void lesungNachGebrauch(Lesung lesung, byte[] kopie);

        /** Nach dem Schreiben: der Schreibpuffer, nach dem Ueberschreiben. */
        void schreibpufferNachGebrauch(byte[] puffer);
    }

    private static final Nachweis KEIN_NACHWEIS = new Nachweis() {
        @Override
        public void lesungNachGebrauch(Lesung lesung, byte[] kopie) {
        }

        @Override
        public void schreibpufferNachGebrauch(byte[] puffer) {
        }
    };

    private final Tresor tresor;
    /** Nur fuer {@link Tresorbedienung#antwortFuer}: uebersetzt Tresor-Ergebnisse in die festen Tresortexte. */
    private final Tresorbedienung tresortexte;
    private final Nachweis nachweis;
    /** Der zuletzt gelesene, gepruefte Stand; {@code null}: nichts gelesen, verworfen oder nicht lesbar. */
    private EigeneBegriffe stand;
    private Optional<Recognizer> erkenner = Optional.empty();
    /** Ergebnis des letzten Schreibversuchs von {@link #merken} oder {@link #entfernen}; {@code null} ohne Versuch. */
    private TresorErgebnis letztesErgebnis;
    /** Ergebnis des letzten {@link #neuLesen()}; {@code null}, wenn dabei nicht gelesen wurde. */
    private TresorErgebnis leseErgebnis;

    /**
     * Legt die Bedienung an. Ist der Tresor schon entsperrt, wird der Eintrag einmal gelesen, damit Zustand und Anzahl
     * stimmen.
     *
     * @param tresor der Tresor dieser Sitzung (fuer Sitzungen ohne Tresordatei {@code Tresor.ohneDatei()})
     */
    public Begriffsbedienung(Tresor tresor) {
        this(tresor, KEIN_NACHWEIS);
    }

    Begriffsbedienung(Tresor tresor, Nachweis nachweis) {
        this.tresor = Objects.requireNonNull(tresor, "tresor");
        this.tresortexte = new Tresorbedienung(tresor);
        this.nachweis = Objects.requireNonNull(nachweis, "nachweis");
        if (tresor.zustand() == TresorZustand.ENTSPERRT) {
            neuLesen();
        }
    }

    // ------------------------------------------------------------------------------------ Zustand und Anzeige

    /** Der Zustand der Begriffe, abgeleitet aus dem Zustand des Tresors und dem gelesenen Stand (Plan 1.6). */
    public Begriffszustand zustand() {
        return switch (tresorZustand()) {
            case KEIN_TRESOR -> Begriffszustand.TRESOR_NICHT_EINGERICHTET;
            case GESPERRT -> Begriffszustand.TRESOR_GESPERRT;
            case OHNE_TRESOR_FORTGEFAHREN -> Begriffszustand.OHNE_TRESOR_FORTGEFAHREN;
            case NICHT_LESBAR -> Begriffszustand.TRESORDATEI_NICHT_LESBAR;
            case ENTSPERRT -> stand != null ? Begriffszustand.ANGEWENDET : Begriffszustand.BEGRIFFE_NICHT_LESBAR;
        };
    }

    /** Der feste Text der Statuszeile (D-6, AK-2, AK-4): "Eigene Begriffe: n" oder der Hinweis mit dem Grund. */
    public String statustext() {
        return switch (zustand()) {
            case ANGEWENDET -> Texte.begriffeAngewendet(stand.anzahl());
            case TRESOR_NICHT_EINGERICHTET -> Texte.BEGRIFFE_NICHT_ANGEWENDET + Texte.BEGRIFFE_GRUND_KEIN_TRESOR;
            case TRESOR_GESPERRT -> Texte.BEGRIFFE_NICHT_ANGEWENDET + Texte.BEGRIFFE_GRUND_GESPERRT;
            case OHNE_TRESOR_FORTGEFAHREN -> Texte.BEGRIFFE_NICHT_ANGEWENDET + Texte.BEGRIFFE_GRUND_OHNE_TRESOR;
            case TRESORDATEI_NICHT_LESBAR -> Texte.BEGRIFFE_NICHT_ANGEWENDET + Texte.BEGRIFFE_GRUND_TRESORDATEI;
            case BEGRIFFE_NICHT_LESBAR -> Texte.BEGRIFFE_NICHT_ANGEWENDET + Texte.BEGRIFFE_GRUND_NICHT_LESBAR;
        };
    }

    /** Der Sperrgrund fuer Merken, Liste und Entfernen (AK-6); leer im Zustand "angewendet". */
    public Optional<String> sperrgrund() {
        return switch (zustand()) {
            case ANGEWENDET -> Optional.empty();
            case TRESOR_NICHT_EINGERICHTET -> Optional.of(Texte.BEGRIFFE_SPERRE_KEIN_TRESOR);
            case TRESOR_GESPERRT -> Optional.of(Texte.BEGRIFFE_SPERRE_GESPERRT);
            case OHNE_TRESOR_FORTGEFAHREN -> Optional.of(Texte.BEGRIFFE_SPERRE_OHNE_TRESOR);
            case TRESORDATEI_NICHT_LESBAR -> Optional.of(Texte.BEGRIFFE_SPERRE_TRESORDATEI);
            case BEGRIFFE_NICHT_LESBAR -> Optional.of(Texte.BEGRIFFE_SPERRE_NICHT_LESBAR);
        };
    }

    /** Zahl der Begriffe; 0, wenn die Begriffe nicht angewendet werden. */
    public int anzahl() {
        return zustand() == Begriffszustand.ANGEWENDET ? stand.anzahl() : 0;
    }

    /**
     * Der Erkenner fuer den naechsten Scan: nur im Zustand "angewendet" und mit mindestens einem Begriff, sonst leer.
     * Liest nie den Tresor.
     */
    public Optional<Recognizer> erkenner() {
        return zustand() == Begriffszustand.ANGEWENDET ? erkenner : Optional.empty();
    }

    /**
     * Typname auf Anzeigename der gemerkten Begriffe; leer, wenn die Begriffe nicht angewendet werden. Die Namen sind
     * Inhalt des Eintrags und gehoeren in keine Meldung; nur {@code toString()} der Abbildung ist inhaltsfrei.
     */
    public Map<String, String> anzeigenamen() {
        return zustand() == Begriffszustand.ANGEWENDET ? stand.anzeigenamen() : Map.of();
    }

    /** Die gemerkten Begriffe in Eintragsreihenfolge; leer, wenn die Begriffe nicht angewendet werden. */
    List<EigeneBegriffe.Begriff> begriffe() {
        return zustand() == Begriffszustand.ANGEWENDET ? stand.begriffe() : List.of();
    }

    /**
     * Prueft ein neues Wort gegen den gelesenen Stand (schon gemerkt, Grenze); leer, wenn das Wort zulaessig ist oder
     * die Begriffe nicht angewendet werden (der Aufrufer prueft den Zustand).
     */
    Optional<EigeneBegriffe.Ablehnung> pruefeNeu(String wort) {
        Objects.requireNonNull(wort, "wort");
        return zustand() == Begriffszustand.ANGEWENDET ? stand.pruefeNeu(wort) : Optional.empty();
    }

    /** Das Ergebnis des letzten Schreibversuchs von {@link #merken} oder {@link #entfernen}; leer ohne Versuch. */
    Optional<TresorErgebnis> letztesErgebnis() {
        return Optional.ofNullable(letztesErgebnis);
    }

    /**
     * Hat das letzte {@link #neuLesen()} {@code VERAENDERT} ergeben (die Datei ist seit dem Entsperren nicht mehr mit
     * dem Schluessel dieses Programms lesbar), liefert dies den Tresortext, der dem Zustand folgt, mit dem Zusatz
     * (zum Beispiel {@link Texte#NICHTS_GEMERKT}); sonst leer.
     */
    Optional<Tresorbedienung.Antwort> leseVeraendert(String zusatz) {
        if (leseErgebnis != TresorErgebnis.VERAENDERT) {
            return Optional.empty();
        }
        return Optional.of(new Tresorbedienung.Antwort(false,
                tresortexte.antwortFuer(TresorErgebnis.VERAENDERT, false).meldung() + zusatz));
    }

    /** Nur fuer Tests: {@code true}, solange Begriffe oder ein Erkenner gehalten werden. */
    boolean haeltBegriffe() {
        return stand != null || erkenner.isPresent();
    }

    // ------------------------------------------------------------------------------------ Lesen und Verwerfen

    /**
     * Liest den Eintrag neu (Plan 1.6, D-9): ist der Tresor nicht entsperrt, werden die Begriffe verworfen; sonst
     * wird der Eintrag ueber den Tresor gelesen und geprueft. Kein Eintrag gilt als "gueltig, 0 Begriffe" (der
     * Eintrag wird dadurch nicht angelegt); ein Eintrag, der die Pruefung nicht besteht, als "Begriffe nicht lesbar".
     * Nicht rufen, solange eine Tresor-Handlung laeuft.
     */
    void neuLesen() {
        leseErgebnis = null;
        if (tresor.zustand() != TresorZustand.ENTSPERRT) {
            verwerfen();
            return;
        }
        Lesung lesung = tresor.eintragLesen(EINTRAG);
        leseErgebnis = lesung.ergebnis();
        byte[] kopie = null;
        EigeneBegriffe neu = null;
        try {
            if (lesung.ergebnis() == TresorErgebnis.OK) {
                Optional<byte[]> inhalt = lesung.inhalt();
                if (inhalt.isEmpty()) {
                    neu = EigeneBegriffe.leer();
                } else {
                    kopie = inhalt.get();
                    neu = EigeneBegriffe.lesen(kopie).orElse(null);
                }
            }
        } finally {
            lesung.ueberschreiben();
            if (kopie != null) {
                Arrays.fill(kopie, (byte) 0);
            }
            nachweis.lesungNachGebrauch(lesung, kopie);
        }
        uebernehmen(neu);
    }

    /** Verwirft Begriffe und Erkenner (S-1): bei jedem Zustand ausser "entsperrt" und beim Beenden. */
    void verwerfen() {
        uebernehmen(null);
    }

    private void uebernehmen(EigeneBegriffe neu) {
        stand = neu;
        erkenner = neu == null ? Optional.empty() : neu.erkenner();
    }

    /** Der Zustand des Tresors; ist er nicht "entsperrt", wird ein gehaltener Stand verworfen. */
    private TresorZustand tresorZustand() {
        TresorZustand zustand = tresor.zustand();
        if (zustand != TresorZustand.ENTSPERRT && (stand != null || erkenner.isPresent())) {
            verwerfen();
        }
        return zustand;
    }

    // ------------------------------------------------------------------------------------ Schreiben

    /**
     * Merkt einen Begriff (Plan 1.7, Schritt 6): baut den neuen Stand, schreibt ihn in den Tresor und uebernimmt ihn
     * nur nach {@code OK}. Die Pruefung der Markierung und des Zustands macht der Aufrufer vorher; hier wird der
     * Zustand trotzdem geprueft. Kann der Eintrag den Begriff nicht aufnehmen (der Inhalt wuerde 256 KiB
     * ueberschreiten, Nachtrag zu T-3, Punkt 2), ist das "nichts gemerkt" mit fester Meldung, und der Stand bleibt
     * unveraendert.
     *
     * @return {@code erfolg} bei {@code OK}; sonst die feste Meldung, ohne Begriff und ohne Art
     */
    Tresorbedienung.Antwort merken(String wort, Begriffsart art) {
        Objects.requireNonNull(wort, "wort");
        Objects.requireNonNull(art, "art");
        letztesErgebnis = null;
        if (zustand() != Begriffszustand.ANGEWENDET) {
            return new Tresorbedienung.Antwort(false, sperrgrund().orElse("") + Texte.NICHTS_GEMERKT);
        }
        EigeneBegriffe neu;
        try {
            neu = stand.mitBegriff(wort, art.typ(), art.anzeige());
        } catch (IllegalArgumentException e) {
            // mitBegriff lehnt auch ungueltigen Typ oder Anzeigenamen so ab (Meldung nur "begriff"): neutraler Text
            return new Tresorbedienung.Antwort(false, Texte.BEGRIFF_NICHT_AUFGENOMMEN);
        }
        return schreiben(neu, Texte.NICHTS_GEMERKT);
    }

    /**
     * Entfernt einen Begriff (zeichengleich, Plan 1.8): schreibt den Stand ohne ihn; der letzte Begriff laesst den
     * Eintrag mit dem Kopf bestehen. Ist der Begriff nicht (mehr) vorhanden, wird nichts geschrieben.
     */
    Tresorbedienung.Antwort entfernen(String wort) {
        Objects.requireNonNull(wort, "wort");
        letztesErgebnis = null;
        if (zustand() != Begriffszustand.ANGEWENDET) {
            return new Tresorbedienung.Antwort(false, sperrgrund().orElse("") + Texte.NICHTS_ENTFERNT);
        }
        Optional<EigeneBegriffe> neu = stand.ohneBegriff(wort);
        if (neu.isEmpty()) {
            return new Tresorbedienung.Antwort(false, Texte.BEGRIFF_SCHON_ENTFERNT);
        }
        return schreiben(neu.get(), Texte.NICHTS_ENTFERNT);
    }

    private Tresorbedienung.Antwort schreiben(EigeneBegriffe neu, String nichts) {
        byte[] puffer = neu.inhalt();
        TresorErgebnis ergebnis;
        try {
            ergebnis = tresor.eintragSchreiben(EINTRAG, puffer);
        } finally {
            Arrays.fill(puffer, (byte) 0);
            nachweis.schreibpufferNachGebrauch(puffer);
        }
        letztesErgebnis = ergebnis;
        switch (ergebnis) {
            case OK -> {
                uebernehmen(neu);
                return new Tresorbedienung.Antwort(true, "");
            }
            case VERAENDERT, GESPERRT -> verwerfen();
            default -> {
                // NICHT_GESPEICHERT, GRENZE_UEBERSCHRITTEN: der alte Stand gilt weiter, der neue Begriff nicht
            }
        }
        return new Tresorbedienung.Antwort(false, tresortexte.antwortFuer(ergebnis, false).meldung() + nichts);
    }

    /** Nur Zustand und Zahl, nie Inhalt. */
    @Override
    public String toString() {
        return "Begriffsbedienung[" + zustand() + ", anzahl=" + anzahl() + "]";
    }
}
