package de.skillshield.vault;

import java.io.IOException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.SortedMap;

/**
 * Die Zustandsmaschine des Tresors (tresor-grundlage T-4, Plan 1.3 bis 1.5 und 2.2; D-4 bis D-12): Zustaende,
 * Passwortregeln, Einrichten, Entsperren, Passwort aendern, Zuruecksetzen, Sperren und Eintraege lesen, schreiben und
 * entfernen. Die Klasse oeffnet keine Datei: die Datei bekommt sie von aussen ueber {@link Leser} und
 * {@link Schreiber} (spaeter {@code TresorAblage}); sie rechnet nur ({@code TresorFormat}, {@code Schluesselableitung},
 * {@code Eintraege}).
 *
 * <p><b>Zustaende (D-8).</b> {@link #zustand()} liefert {@link TresorZustand#ENTSPERRT}, sonst bei gesetztem Merker
 * "ohne Tresor fortgefahren" {@link TresorZustand#OHNE_TRESOR_FORTGEFAHREN}, sonst den Zustand der Datei:
 * {@link TresorZustand#KEIN_TRESOR}, {@link TresorZustand#GESPERRT}, {@link TresorZustand#NICHT_LESBAR}. Der Zustand
 * wird in einem {@code volatile}-Feld veroeffentlicht und ist ohne Warten lesbar, auch waehrend eine Ableitung laeuft;
 * alle Handlungen laufen unter einer Sperre des Objekts, also nie zwei gleichzeitig.
 * <pre>
 * Zustand der Datei    Handlungen                       Wechsel
 * KEIN_TRESOR          EINRICHTEN                       einrichten OK: ENTSPERRT
 * GESPERRT             ENTSPERREN, ZURUECKSETZEN        entsperren OK: ENTSPERRT; zuruecksetzen OK: ENTSPERRT
 * NICHT_LESBAR         ZURUECKSETZEN                    zuruecksetzen OK: ENTSPERRT
 * ENTSPERRT            PASSWORT_AENDERN, ZURUECKSETZEN  sperren: GESPERRT; Datei veraendert: Zustand der Datei
 * </pre>
 * "Ohne Tresor fortgefahren" ({@link #ohneTresorFortfahren()}) setzt nur den Merker, liest und schreibt nichts und
 * aendert die Handlungen nicht; Entsperren, Einrichten und Zuruecksetzen loeschen ihn.
 *
 * <p><b>Speicher (D-11, G-2, G-14).</b> Entsperrt haelt der Tresor nur den Schluessel (32 Byte), den Salt und die
 * Iterationszahl der Datei, nie entschluesselten Inhalt: jedes Lesen, Schreiben und Entfernen liest die Datei neu und
 * entschluesselt sie neu (D-10, ohne Ableitung). Salt und Iterationszahl gehoeren zum Schluessel und werden nur
 * zusammen gesetzt und geloescht; sie stammen immer aus der Ableitung dieses Schluessels. {@code char[]}-Passwoerter
 * und {@code byte[]}-Schluessel werden auf jedem Weg ueberschrieben, auch bei Regelverstoss, Fehler und Ausnahme; die
 * Methoden, die ein Passwort annehmen, ueberschreiben die uebergebenen Felder immer: vor dem {@code try} stehen nur
 * Deklarationen mit {@code null}, danach ueberschreibt das {@code finally} jedes Passwortfeld und jede eigene Kopie
 * unbedingt (ein Waechtertest prueft das). Das Schluesselobjekt des JDK bleibt in {@code Schluesselableitung} lokal.
 * Beim Sperren werden Schluessel und Salt ueberschrieben und die Verweise geloescht. Das JDK haelt trotzdem Kopien
 * (G-2); gelesene Eintragsdaten liegen als Kopie in der {@link Lesung} und in den Kopien, die der Aufrufer erhaelt,
 * bis er sie ueberschreibt. G-14: Je Angleichen eines Passworts mit Zeichen ab U+0300 entstehen bis zu zwei nicht
 * loeschbare {@code String}-Kopien im {@code Normalizer}; der Tresor gleicht jedes Passwort je Vorgang einmal an,
 * eine Wiederholung nur, wenn sie von der Eingabe abweicht (insgesamt gegebenenfalls mehr als zwei).
 *
 * <p><b>Lesen vor Schreiben (D-10, OF-9).</b> Vor jedem Schreiben (Eintrag schreiben oder entfernen, Passwort aendern)
 * wird die Datei neu gelesen und mit dem gemerkten Schluessel entschluesselt; die Aenderung geschieht auf diesem
 * frischen Stand. Ist die Datei nicht mehr lesbar, hat einen anderen Salt oder eine andere Iterationszahl oder
 * scheitert die GCM-Pruefung, wird nichts geschrieben, der Schluessel verworfen, der Zustand folgt der frischen Datei
 * (meist {@code GESPERRT}) und das Ergebnis ist {@link TresorErgebnis#VERAENDERT}. Zwischen Lesen und Ersetzen liegt
 * keine Ableitung: beim Passwortwechsel wird der neue Schluessel vor dem Lesen abgeleitet, beim Einrichten und
 * Zuruecksetzen vor dem Pruefen und Ersetzen. Der Schreibweg laeuft ausschliesslich ueber
 * {@code TresorFormat.verschluesseln} (je Schreibvorgang eine frische Nonce; der Tresor haelt keine Nonce). Salt und
 * Iterationszahl sind neu bei Einrichten, Passwort aendern und Zuruecksetzen, sonst unveraendert (G-11).
 *
 * <p><b>Ergebnisse und Fehler.</b> Nach aussen gibt es nur {@link TresorErgebnis} und die Zustaende (S-3, kein
 * Orakel). Scheitert das Schreiben ({@link Schreiber} wirft), ist das Ergebnis
 * {@link TresorErgebnis#NICHT_GESPEICHERT}, der Zustand im Speicher bleibt unveraendert, bei "Passwort aendern" also
 * beim alten Schluessel und Salt; das Passwort wurde nicht geaendert. Ein Fehler des {@link Leser} ist wie eine
 * nicht lesbare Datei. Ungueltige Namen sind Programmfehler ({@link IllegalArgumentException} mit festem Text
 * {@code name}), {@code null} eine {@link NullPointerException} mit dem Parameternamen. Meldungen, Ausnahmen und
 * {@link #toString()} enthalten nie ein Passwort, einen Schluessel, Klartext, Eintragsnamen, Pfad, Salt, Nonce, die
 * Iterationszahl oder eine weitergereichte Ursache.
 *
 * <p><b>Bekannte Grenzen (je ein Test {@code bekannteGrenze_gN} in {@code TresorGrenzenTest}, G-1 und G-5 in
 * {@code TresorFormatTest}).</b> G-2 Speicher: Schluessel und Kopien im JDK; G-3 kein Wortlistenschutz; G-4 vergessenes
 * Passwort bedeutet verlorenen Inhalt, "Zuruecksetzen" legt einen leeren Tresor an; G-6 (Kopie und Raten ausserhalb)
 * und G-12 (je Benutzer und Rechner) folgen mit der Datei (T-5); G-7 keine Begrenzung der Fehlversuche; G-8 ein
 * aelterer gueltiger Stand wird nicht erkannt; G-9 zwei Programme koennen sich gegenseitig eine Aenderung
 * ueberschreiben, die Datei bleibt ein vollstaendiger Stand, und {@code einrichten} kann im Zeitfenster zwischen
 * dem letzten Lesen und dem Ersetzen einen ganzen vorhandenen Tresor durch den neuen leeren ersetzen (zweites
 * Programm richtet im selben Augenblick ein, oder ein Netzlaufwerk meldet kurz "Datei nicht vorhanden"; betroffen
 * ist die Verfuegbarkeit, nie die Vertraulichkeit); G-10 kein Sperren waehrend der Sitzung; G-11 die
 * Iterationszahl einer bestehenden Datei bleibt, bis das Passwort geaendert oder der Tresor zurueckgesetzt wird; G-14
 * NFC erzeugt bei Zeichen ab U+0300 nicht loeschbare String-Kopien.
 *
 * <p><b>Testeinstiege.</b> {@link #oeffnenMitIterationen} (100 000 bis 1 000 000) und
 * {@code schluesselFeldFuerTests()} sind nur fuer Tests da; ein Waechtertest ({@code VaultQuellenWaechterTest})
 * belegt, dass kein Produktivcode sie aufruft.
 */
public final class Tresor {

    /** Iterationszahl beim Einrichten, Passwort aendern und Zuruecksetzen im Produkt (D-2, Nachtrag zu T-1). */
    public static final int STANDARD_ITERATIONEN = TresorFormat.STANDARD_ITERATIONEN;
    /** Kleinste Iterationszahl, die gelesen und fuer Tests gesetzt werden darf. */
    public static final int MIN_ITERATIONEN = TresorFormat.MIN_ITERATIONEN;
    /** Groesste Iterationszahl, die gelesen werden darf. */
    public static final int MAX_ITERATIONEN = TresorFormat.MAX_ITERATIONEN;
    /** Hoechstzahl der Eintraege (D-7). */
    public static final int MAX_EINTRAEGE = Eintraege.MAX_EINTRAEGE;
    /** Hoechstsumme aller Eintragsdaten in Byte (D-7). */
    public static final int MAX_INHALT = Eintraege.MAX_INHALT;
    /** Hoechstlaenge eines Eintragsnamens (D-6). */
    public static final int MAX_NAME = Eintraege.MAX_NAME;
    /** Groesste Datei, die gelesen wird: 1 MiB plus 1 KiB (D-7). */
    public static final int MAX_DATEI = TresorFormat.MAX_DATEI;

    /** Liest die Tresordatei (die einzige Lesestelle des Produkts); leer, wenn es sie nicht gibt. */
    @FunctionalInterface
    public interface Leser {
        /** Gibt die Datei als Kopie zurueck, leer ohne Datei; wirft {@link IOException} ohne Pfad und Ursache. */
        Optional<byte[]> lesen() throws IOException;
    }

    /** Ersetzt die Tresordatei vollstaendig oder gar nicht (die einzige Schreibstelle des Produkts). */
    @FunctionalInterface
    public interface Schreiber {
        /** Ersetzt die Datei durch {@code inhalt}; wirft {@link IOException} ohne Pfad und Ursache. */
        void ersetzen(byte[] inhalt) throws IOException;
    }

    private final Leser leser;
    private final Schreiber schreiber;
    private final int iterationen;
    private volatile TresorZustand sichtbar;
    private volatile Set<TresorHandlung> erlaubt;
    private TresorZustand grund;
    private boolean fortgefahren;
    private byte[] schluessel;
    private byte[] salt;
    private int schluesselIterationen;

    private Tresor(Leser leser, Schreiber schreiber, int iterationen) {
        this.leser = Objects.requireNonNull(leser, "leser");
        this.schreiber = Objects.requireNonNull(schreiber, "schreiber");
        this.iterationen = iterationen;
        this.grund = TresorZustand.NICHT_LESBAR;
    }

    // ------------------------------------------------------------------------------------ Einstiege

    /** Oeffnet den Tresor mit der Standard-Iterationszahl (Produkt); liest die Datei einmal, nur die Struktur. */
    public static Tresor oeffnen(Leser leser, Schreiber schreiber) {
        return gebaut(leser, schreiber, STANDARD_ITERATIONEN);
    }

    /**
     * Nur fuer Tests: wie {@link #oeffnen}, aber neue Schluessel entstehen mit {@code iterationen} (100 000 bis
     * 1 000 000, sonst {@link IllegalArgumentException}). Kein Produktivcode ruft das auf (Waechtertest).
     */
    public static Tresor oeffnenMitIterationen(Leser leser, Schreiber schreiber, int iterationen) {
        if (iterationen < MIN_ITERATIONEN || iterationen > MAX_ITERATIONEN) {
            throw new IllegalArgumentException("iterationen");
        }
        return gebaut(leser, schreiber, iterationen);
    }

    /** Ohne Datei und ohne Schreibmoeglichkeit: {@code KEIN_TRESOR}, Schreiben scheitert (Fabriken ohne Tresor). */
    public static Tresor ohneDatei() {
        return gebaut(Tresor::keineDatei, Tresor::keinSchreiben, STANDARD_ITERATIONEN);
    }

    private static Optional<byte[]> keineDatei() {
        return Optional.empty();
    }

    private static void keinSchreiben(byte[] inhalt) throws IOException {
        throw new IOException("Tresordatei");
    }

    private static Tresor gebaut(Leser leser, Schreiber schreiber, int iterationen) {
        Tresor tresor = new Tresor(leser, schreiber, iterationen);
        tresor.aktualisieren();
        return tresor;
    }

    // ------------------------------------------------------------------------------------ Zustand

    /** Der Zustand (D-8); gibt immer sofort zurueck, auch waehrend einer Ableitung. */
    public TresorZustand zustand() {
        return sichtbar;
    }

    /** Die Handlungen, die der Zustand der Datei erlaubt (Plan 1.4); unveraenderlich, ohne Warten lesbar. */
    public Set<TresorHandlung> handlungen() {
        return erlaubt;
    }

    /**
     * Prueft die Datei erneut, nur ihre Struktur und ohne Ableitung, damit das Menue stimmt, wenn ein zweites Programm
     * inzwischen eingerichtet oder zurueckgesetzt hat. Im Zustand {@code ENTSPERRT} geschieht nichts.
     */
    public synchronized void aktualisieren() {
        if (schluessel == null) {
            lesenUndZustand();
        }
    }

    /** Merkt, dass der Anwender ohne Tresor weitermacht (nur diese Sitzung); liest und schreibt nichts. */
    public synchronized void ohneTresorFortfahren() {
        if (schluessel == null) {
            fortgefahren = true;
            veroeffentlichen();
        }
    }

    /**
     * Sperrt: Schluessel und Salt werden ueberschrieben, die Verweise geloescht; war der Tresor entsperrt, ist der
     * Zustand danach {@code GESPERRT}. Jede Eintragsoperation liefert danach {@link TresorErgebnis#GESPERRT}.
     */
    public synchronized void sperren() {
        boolean warEntsperrt = schluessel != null;
        schluesselVerwerfen();
        if (warEntsperrt) {
            grund = TresorZustand.GESPERRT;
        }
        veroeffentlichen();
    }

    // ------------------------------------------------------------------------------------ Handlungen

    /**
     * Richtet den Tresor ein (nur ohne Datei): Passwortregeln, dann Ableitung mit neuem Salt, dann Datei neu lesen
     * (existiert sie inzwischen: {@link TresorErgebnis#VERAENDERT}, nichts geschrieben), dann der leere Tresor mit
     * neuer Nonce. Beide Felder werden immer ueberschrieben. Bei {@link TresorErgebnis#NICHT_GESPEICHERT} bleibt der
     * Zustand unveraendert.
     */
    public synchronized TresorErgebnis einrichten(char[] passwort, char[] wiederholung) {
        char[] normal = null;
        byte[] neuerSchluessel = null;
        byte[] klartext = null;
        try {
            Objects.requireNonNull(passwort, "passwort");
            Objects.requireNonNull(wiederholung, "wiederholung");
            normal = Schluesselableitung.nfc(passwort);
            TresorErgebnis regel = Passwortregel.pruefenMitNfc(passwort, normal, wiederholung);
            if (regel != TresorErgebnis.OK) {
                return regel;
            }
            if (schluessel != null) {
                return TresorErgebnis.VERAENDERT;
            }
            byte[] neuerSalt = TresorFormat.neuerSalt();
            neuerSchluessel = Schluesselableitung.ableitenAusNfc(normal, neuerSalt, iterationen);
            lesenUndZustand();
            if (grund != TresorZustand.KEIN_TRESOR) {
                return TresorErgebnis.VERAENDERT;
            }
            klartext = Eintraege.bauen(Map.of());
            if (!ablegen(dateiBauen(neuerSchluessel, neuerSalt, iterationen, klartext))) {
                return TresorErgebnis.NICHT_GESPEICHERT;
            }
            uebernehmen(neuerSchluessel, neuerSalt, iterationen);
            return TresorErgebnis.OK;
        } finally {
            ueberschreiben(passwort);
            ueberschreiben(wiederholung);
            ueberschreiben(normal);
            ueberschreiben(neuerSchluessel);
            ueberschreiben(klartext);
        }
    }

    /**
     * Entsperrt (Plan 1.3): Datei lesen und Struktur pruefen ({@link TresorErgebnis#NICHT_LESBAR}, ohne Ableitung);
     * ein Passwort ausserhalb von 12 bis 128 Zeichen (nach NFC) ist sofort
     * {@link TresorErgebnis#PASSWORT_FALSCH_ODER_VERAENDERT}, ohne Ableitung; dann Ableitung mit Salt und
     * Iterationszahl aus der Datei und GCM-Pruefung. Die Datei wird nie geschrieben. Gibt es keine Datei mehr, ist das
     * Ergebnis {@link TresorErgebnis#VERAENDERT}. Ist der Tresor schon entsperrt, wird nur das Passwort geprueft.
     */
    public synchronized TresorErgebnis entsperren(char[] passwort) {
        char[] normal = null;
        byte[] abgeleitet = null;
        try {
            Objects.requireNonNull(passwort, "passwort");
            if (schluessel != null) {
                return altesPasswortStimmt(passwort) ? TresorErgebnis.OK
                        : TresorErgebnis.PASSWORT_FALSCH_ODER_VERAENDERT;
            }
            byte[] datei = lesenUndZustand();
            if (datei == null) {
                return grund == TresorZustand.KEIN_TRESOR ? TresorErgebnis.VERAENDERT : TresorErgebnis.NICHT_LESBAR;
            }
            Kopf kopf = TresorFormat.pruefeStruktur(datei).orElseThrow();
            normal = Schluesselableitung.nfc(passwort);
            if (Passwortregel.pruefenMitNfc(passwort, normal, null) != TresorErgebnis.OK) {
                return TresorErgebnis.PASSWORT_FALSCH_ODER_VERAENDERT;
            }
            abgeleitet = Schluesselableitung.ableitenAusNfc(normal, kopf.salt(), kopf.iterationen());
            TresorFormat.Entschluesselt klar = TresorFormat.entschluesselnMitSchluessel(datei, abgeleitet);
            loeschen(klar.eintraege());
            if (klar.ausgang() == TresorFormat.Ausgang.OK) {
                uebernehmen(abgeleitet, kopf.salt(), kopf.iterationen());
                return TresorErgebnis.OK;
            }
            if (klar.ausgang() == TresorFormat.Ausgang.NICHT_LESBAR) {
                grundSetzen(TresorZustand.NICHT_LESBAR);
                return TresorErgebnis.NICHT_LESBAR;
            }
            return TresorErgebnis.PASSWORT_FALSCH_ODER_VERAENDERT;
        } finally {
            ueberschreiben(passwort);
            ueberschreiben(normal);
            ueberschreiben(abgeleitet);
        }
    }

    /**
     * Aendert das Passwort (nur entsperrt): neue Regeln, dann das alte Passwort ableiten und mit
     * {@code MessageDigest.isEqual} gegen den gemerkten Schluessel vergleichen (falsch:
     * {@link TresorErgebnis#PASSWORT_FALSCH_ODER_VERAENDERT}, nichts geschrieben, bleibt entsperrt), dann neuer Salt
     * und neuer Schluessel, danach die Datei neu lesen (nicht mehr mit dem alten Schluessel lesbar:
     * {@link TresorErgebnis#VERAENDERT}) und mit dem neuen Schluessel und frischer Nonce ersetzen. Erst nach Erfolg
     * ersetzt der neue Schluessel den alten. Bei {@link TresorErgebnis#NICHT_GESPEICHERT} wurde das Passwort NICHT
     * geaendert: die Datei ist der alte Stand, der Zustand im Speicher hat den alten Schluessel und Salt, das alte
     * Passwort gilt weiter. Alle drei Felder werden immer ueberschrieben.
     */
    public synchronized TresorErgebnis passwortAendern(char[] alt, char[] neu, char[] wiederholung) {
        char[] normalNeu = null;
        byte[] neuerSchluessel = null;
        byte[] klartext = null;
        SortedMap<String, byte[]> eintraege = null;
        try {
            Objects.requireNonNull(alt, "alt");
            Objects.requireNonNull(neu, "neu");
            Objects.requireNonNull(wiederholung, "wiederholung");
            if (schluessel == null) {
                return TresorErgebnis.GESPERRT;
            }
            normalNeu = Schluesselableitung.nfc(neu);
            TresorErgebnis regel = Passwortregel.pruefenMitNfc(neu, normalNeu, wiederholung);
            if (regel != TresorErgebnis.OK) {
                return regel;
            }
            if (!altesPasswortStimmt(alt)) {
                return TresorErgebnis.PASSWORT_FALSCH_ODER_VERAENDERT;
            }
            byte[] neuerSalt = TresorFormat.neuerSalt();
            neuerSchluessel = Schluesselableitung.ableitenAusNfc(normalNeu, neuerSalt, iterationen);
            eintraege = frischLesen();
            if (eintraege == null) {
                return TresorErgebnis.VERAENDERT;
            }
            klartext = Eintraege.bauen(eintraege);
            if (!ablegen(dateiBauen(neuerSchluessel, neuerSalt, iterationen, klartext))) {
                return TresorErgebnis.NICHT_GESPEICHERT;
            }
            uebernehmen(neuerSchluessel, neuerSalt, iterationen);
            return TresorErgebnis.OK;
        } finally {
            ueberschreiben(alt);
            ueberschreiben(neu);
            ueberschreiben(wiederholung);
            ueberschreiben(normalNeu);
            ueberschreiben(neuerSchluessel);
            ueberschreiben(klartext);
            loeschen(eintraege);
        }
    }

    /**
     * Setzt den Tresor zurueck (jeder Zustand ausser {@code KEIN_TRESOR}; die Bestaetigung holt die Oberflaeche): neue
     * Regeln, neuer Salt, Ableitung, der leere Tresor ersetzt die Datei, ohne den alten Inhalt zu lesen; danach
     * {@code ENTSPERRT}. Der alte Inhalt bleibt unlesbar (G-4). Ohne Erfolg bleibt alles wie vorher. Beide Felder
     * werden immer ueberschrieben.
     */
    public synchronized TresorErgebnis zuruecksetzen(char[] neu, char[] wiederholung) {
        char[] normal = null;
        byte[] neuerSchluessel = null;
        byte[] klartext = null;
        try {
            Objects.requireNonNull(neu, "neu");
            Objects.requireNonNull(wiederholung, "wiederholung");
            if (schluessel == null && grund == TresorZustand.KEIN_TRESOR) {
                return TresorErgebnis.VERAENDERT;
            }
            normal = Schluesselableitung.nfc(neu);
            TresorErgebnis regel = Passwortregel.pruefenMitNfc(neu, normal, wiederholung);
            if (regel != TresorErgebnis.OK) {
                return regel;
            }
            byte[] neuerSalt = TresorFormat.neuerSalt();
            neuerSchluessel = Schluesselableitung.ableitenAusNfc(normal, neuerSalt, iterationen);
            klartext = Eintraege.bauen(Map.of());
            if (!ablegen(dateiBauen(neuerSchluessel, neuerSalt, iterationen, klartext))) {
                return TresorErgebnis.NICHT_GESPEICHERT;
            }
            uebernehmen(neuerSchluessel, neuerSalt, iterationen);
            return TresorErgebnis.OK;
        } finally {
            ueberschreiben(neu);
            ueberschreiben(wiederholung);
            ueberschreiben(normal);
            ueberschreiben(neuerSchluessel);
            ueberschreiben(klartext);
        }
    }

    // ------------------------------------------------------------------------------------ Eintraege

    /**
     * Liest einen Eintrag: die Datei wird neu gelesen und entschluesselt (D-10), der Tresor haelt keinen Inhalt.
     * Fehlt der Eintrag, ist {@code inhalt} leer bei Ergebnis {@code OK}. Nicht entsperrt:
     * {@link TresorErgebnis#GESPERRT}; Datei veraendert: {@link TresorErgebnis#VERAENDERT}.
     */
    public synchronized Lesung eintragLesen(String name) {
        namePruefen(name);
        if (schluessel == null) {
            return new Lesung(TresorErgebnis.GESPERRT, Optional.empty());
        }
        SortedMap<String, byte[]> eintraege = frischLesen();
        if (eintraege == null) {
            return new Lesung(TresorErgebnis.VERAENDERT, Optional.empty());
        }
        try {
            return new Lesung(TresorErgebnis.OK, Optional.ofNullable(eintraege.get(name)));
        } finally {
            loeschen(eintraege);
        }
    }

    /** Die Namen aller Eintraege aufsteigend; die Datei wird neu gelesen (D-10). */
    public synchronized Namensliste namen() {
        if (schluessel == null) {
            return new Namensliste(TresorErgebnis.GESPERRT, List.of());
        }
        SortedMap<String, byte[]> eintraege = frischLesen();
        if (eintraege == null) {
            return new Namensliste(TresorErgebnis.VERAENDERT, List.of());
        }
        try {
            return new Namensliste(TresorErgebnis.OK, List.copyOf(eintraege.keySet()));
        } finally {
            loeschen(eintraege);
        }
    }

    /**
     * Legt einen Eintrag an oder ersetzt ihn (D-6, D-7, D-10). Der Name wird vor jeder Ein- und Ausgabe geprueft (ein
     * ungueltiger Name ist ein Programmfehler), ebenso die Groesse der Daten; danach wird die Datei neu gelesen, auf
     * dem frischen Stand geaendert, die Grenzen (16 Eintraege, 1 MiB) geprueft
     * ({@link TresorErgebnis#GRENZE_UEBERSCHRITTEN}, nichts geschrieben) und mit frischer Nonce, gleichem Salt und
     * gleicher Iterationszahl geschrieben. Die Daten des Aufrufers werden kopiert, nicht veraendert.
     */
    public synchronized TresorErgebnis eintragSchreiben(String name, byte[] daten) {
        namePruefen(name);
        Objects.requireNonNull(daten, "daten");
        if (schluessel == null) {
            return TresorErgebnis.GESPERRT;
        }
        if (daten.length > MAX_INHALT) {
            return TresorErgebnis.GRENZE_UEBERSCHRITTEN;
        }
        return aendern(name, daten);
    }

    /** Entfernt einen Eintrag; fehlt er, ist das Ergebnis {@code OK} und nichts wird geschrieben. */
    public synchronized TresorErgebnis eintragEntfernen(String name) {
        namePruefen(name);
        if (schluessel == null) {
            return TresorErgebnis.GESPERRT;
        }
        return aendern(name, null);
    }

    /** Fuer Tests (AK-13): genau das Schluesselfeld, {@code null} wenn nicht entsperrt; kein Produktivaufruf. */
    synchronized byte[] schluesselFeldFuerTests() {
        return schluessel;
    }

    @Override
    public String toString() {
        return "Tresor[" + sichtbar + "]";
    }

    // ------------------------------------------------------------------------------------ Hilfen (unter der Sperre)

    private static void namePruefen(String name) {
        Objects.requireNonNull(name, "name");
        if (!Eintraege.gueltigerName(name)) {
            throw new IllegalArgumentException("name");
        }
    }

    /**
     * Aendert den frisch gelesenen Stand: {@code daten == null} entfernt den Eintrag, sonst legt es ihn an oder
     * ersetzt ihn. Voraussetzung: entsperrt, Name und Datengroesse geprueft.
     */
    private TresorErgebnis aendern(String name, byte[] daten) {
        SortedMap<String, byte[]> eintraege = frischLesen();
        if (eintraege == null) {
            return TresorErgebnis.VERAENDERT;
        }
        byte[] klartext = null;
        try {
            if (daten == null) {
                byte[] entfernt = eintraege.remove(name);
                if (entfernt == null) {
                    return TresorErgebnis.OK;
                }
                ueberschreiben(entfernt);
            } else {
                ueberschreiben(eintraege.put(name, daten.clone()));
            }
            if (Eintraege.pruefen(eintraege) != Eintraege.Pruefung.OK) {
                return TresorErgebnis.GRENZE_UEBERSCHRITTEN;
            }
            klartext = Eintraege.bauen(eintraege);
            return ablegen(dateiBauen(schluessel, salt, schluesselIterationen, klartext)) ? TresorErgebnis.OK
                    : TresorErgebnis.NICHT_GESPEICHERT;
        } finally {
            ueberschreiben(klartext);
            loeschen(eintraege);
        }
    }

    /** Die einzige Stelle, die eine Datei baut: {@code TresorFormat.verschluesseln} (frische Nonce je Aufruf). */
    private static byte[] dateiBauen(byte[] schluessel, byte[] salt, int iterationen, byte[] klartext) {
        return TresorFormat.verschluesseln(schluessel, salt, iterationen, klartext);
    }

    /** Die einzige Stelle, die schreibt; {@code false}, wenn der Schreiber scheitert (nichts veraendert). */
    private boolean ablegen(byte[] datei) {
        try {
            schreiber.ersetzen(datei);
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    private Optional<byte[]> leseDatei() throws IOException {
        Optional<byte[]> datei = leser.lesen();
        if (datei == null) {
            throw new IOException("Tresordatei");
        }
        return datei;
    }

    /**
     * Liest die Datei und bestimmt den Zustand der Datei (Plan 1.3, Punkt 1 und 2, ohne Ableitung). Nur ohne
     * Schluessel aufrufen. Gibt die Bytes nur zurueck, wenn die Struktur gueltig ist ({@code GESPERRT}), sonst
     * {@code null}.
     */
    private byte[] lesenUndZustand() {
        Optional<byte[]> datei;
        try {
            datei = leseDatei();
        } catch (IOException | RuntimeException e) {
            grundSetzen(TresorZustand.NICHT_LESBAR);
            return null;
        }
        if (datei.isEmpty()) {
            grundSetzen(TresorZustand.KEIN_TRESOR);
            return null;
        }
        if (TresorFormat.pruefeStruktur(datei.get()).isEmpty()) {
            grundSetzen(TresorZustand.NICHT_LESBAR);
            return null;
        }
        grundSetzen(TresorZustand.GESPERRT);
        return datei.get();
    }

    /**
     * Liest die Datei neu und entschluesselt sie mit dem gemerkten Schluessel (D-10). {@code null}, wenn das nicht
     * mehr geht (nicht lesbar, keine Datei, Struktur, anderer Salt oder andere Iterationszahl, GCM): dann ist nichts
     * geschrieben, der Schluessel verworfen und der Zustand folgt der frischen Datei. Sonst die Eintraege (Kopien, der
     * Aufrufer ueberschreibt sie). Nur mit Schluessel aufrufen.
     */
    private SortedMap<String, byte[]> frischLesen() {
        Optional<byte[]> datei;
        try {
            datei = leseDatei();
        } catch (IOException | RuntimeException e) {
            verloren(TresorZustand.NICHT_LESBAR);
            return null;
        }
        if (datei.isEmpty()) {
            verloren(TresorZustand.KEIN_TRESOR);
            return null;
        }
        Optional<Kopf> kopf = TresorFormat.pruefeStruktur(datei.get());
        if (kopf.isEmpty()) {
            verloren(TresorZustand.NICHT_LESBAR);
            return null;
        }
        if (kopf.get().iterationen() != schluesselIterationen || !MessageDigest.isEqual(kopf.get().salt(), salt)) {
            verloren(TresorZustand.GESPERRT);
            return null;
        }
        TresorFormat.Entschluesselt klar = TresorFormat.entschluesselnMitSchluessel(datei.get(), schluessel);
        if (klar.ausgang() == TresorFormat.Ausgang.OK) {
            return klar.eintraege();
        }
        verloren(klar.ausgang() == TresorFormat.Ausgang.NICHT_LESBAR ? TresorZustand.NICHT_LESBAR
                : TresorZustand.GESPERRT);
        return null;
    }

    /** Das alte Passwort gegen den gemerkten Schluessel (Ableitung mit gemerktem Salt, {@code isEqual}). */
    private boolean altesPasswortStimmt(char[] passwort) {
        char[] normal = Schluesselableitung.nfc(passwort);
        byte[] abgeleitet = null;
        try {
            if (Passwortregel.pruefenMitNfc(passwort, normal, null) != TresorErgebnis.OK) {
                return false;
            }
            abgeleitet = Schluesselableitung.ableitenAusNfc(normal, salt, schluesselIterationen);
            return MessageDigest.isEqual(abgeleitet, schluessel);
        } finally {
            ueberschreiben(normal);
            ueberschreiben(abgeleitet);
        }
    }

    /**
     * Setzt Schluessel, Salt und Iterationszahl zusammen (eigene Kopien; die Quellen gehoeren dem Aufrufer), ueber-
     * schreibt zuvor den alten Satz, loescht den Merker und veroeffentlicht {@code ENTSPERRT}.
     */
    private void uebernehmen(byte[] neuerSchluessel, byte[] neuerSalt, int neueIterationen) {
        schluesselVerwerfen();
        schluessel = neuerSchluessel.clone();
        salt = neuerSalt.clone();
        schluesselIterationen = neueIterationen;
        fortgefahren = false;
        grundSetzen(TresorZustand.ENTSPERRT);
    }

    private void schluesselVerwerfen() {
        ueberschreiben(schluessel);
        ueberschreiben(salt);
        schluessel = null;
        salt = null;
        schluesselIterationen = 0;
    }

    /** Die Datei hat sich veraendert: Schluessel verwerfen, Zustand folgt der frischen Datei. */
    private void verloren(TresorZustand neuerGrund) {
        schluesselVerwerfen();
        grundSetzen(neuerGrund);
    }

    private void grundSetzen(TresorZustand neuerGrund) {
        grund = neuerGrund;
        veroeffentlichen();
    }

    private void veroeffentlichen() {
        if (grund != TresorZustand.ENTSPERRT && fortgefahren) {
            sichtbar = TresorZustand.OHNE_TRESOR_FORTGEFAHREN;
        } else {
            sichtbar = grund;
        }
        erlaubt = handlungenFuer(grund);
    }

    private static Set<TresorHandlung> handlungenFuer(TresorZustand zustand) {
        if (zustand == TresorZustand.KEIN_TRESOR) {
            return Collections.unmodifiableSet(EnumSet.of(TresorHandlung.EINRICHTEN));
        }
        if (zustand == TresorZustand.GESPERRT) {
            return Collections.unmodifiableSet(EnumSet.of(TresorHandlung.ENTSPERREN, TresorHandlung.ZURUECKSETZEN));
        }
        if (zustand == TresorZustand.ENTSPERRT) {
            return Collections.unmodifiableSet(EnumSet.of(TresorHandlung.PASSWORT_AENDERN,
                    TresorHandlung.ZURUECKSETZEN));
        }
        return Collections.unmodifiableSet(EnumSet.of(TresorHandlung.ZURUECKSETZEN));
    }

    private static void ueberschreiben(char[] feld) {
        if (feld != null) {
            Arrays.fill(feld, '\0');
        }
    }

    private static void ueberschreiben(byte[] feld) {
        if (feld != null) {
            Arrays.fill(feld, (byte) 0);
        }
    }

    /** Ueberschreibt alle Datenfelder der Map mit Nullen und leert sie. */
    private static void loeschen(Map<String, byte[]> eintraege) {
        if (eintraege == null) {
            return;
        }
        for (byte[] daten : eintraege.values()) {
            ueberschreiben(daten);
        }
        eintraege.clear();
    }
}
