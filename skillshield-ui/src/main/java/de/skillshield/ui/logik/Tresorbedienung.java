package de.skillshield.ui.logik;

import de.skillshield.vault.Passwortregel;
import de.skillshield.vault.Tresor;
import de.skillshield.vault.TresorErgebnis;
import de.skillshield.vault.TresorHandlung;
import de.skillshield.vault.TresorZustand;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Bedienlogik des Tresors fuer die Oberflaeche (tresor-grundlage T-6, Plan 1.4 und 1.8; D-8, D-10, D-12): feste Texte
 * je Zustand und Ergebnis, Startart, Handlungen und die vier Passwort-Handlungen. Die Klasse kennt weder Swing noch
 * AWT und enthaelt keine Tresorlogik: sie reicht an den {@link Tresor} weiter und uebersetzt dessen Ergebnisse in die
 * festen Meldungen aus {@link Texte} (AK-36). Kein Text, kein {@code toString()} nennt ein Passwort, einen Pfad, einen
 * Eintragsnamen, eine Zahl oder Inhalt.
 *
 * <p><b>Threads.</b> Die vier Handlungen {@link #einrichten}, {@link #entsperren}, {@link #passwortAendern} und
 * {@link #zuruecksetzen} leiten ab (je nach Rechner 0,2 s und mehr) und duerfen nie auf dem Ereignis-Thread laufen;
 * die Oberflaeche ruft sie aus einem Hintergrund-Thread. Weil der {@link Tresor} jede Handlung unter einer Sperre
 * ausfuehrt, blockieren {@code aktualisieren()} und {@code sperren()} des Tresors, solange eine Handlung laeuft. Die
 * Oberflaeche meldet deshalb Anfang und Ende einer Handlung ({@link #handlungBeginnt()}, {@link #handlungEndet()}, auf
 * dem Ereignis-Thread); solange eine laeuft, tun {@link #aktualisieren()} und {@link #sperren()} dieser Klasse nichts,
 * und der Tresor wird auf dem Ereignis-Thread nicht angefasst. Gelesen wird der Zustand ohne Warten
 * ({@link Tresor#zustand()} ist {@code volatile}).
 *
 * <p><b>Passwoerter (D-11).</b> Nur als {@code char[]}; jede Handlung ueberschreibt die uebergebenen Felder auf jedem
 * Weg, auch bei einer Ausnahme. Die Live-Pruefung {@link #regelhinweis} nutzt nur
 * {@link Passwortregel#pruefenOhneAngleichen} (kein {@code Normalizer}, kein {@code String}) und aendert die Felder
 * nicht.
 *
 * <p><b>Texte richten sich nach dem Zustand.</b> Nach {@link TresorErgebnis#VERAENDERT} und
 * {@link TresorErgebnis#GESPERRT} bestimmt {@link Tresor#zustand()} den Text ("nicht lesbar" oder "bitte neu
 * entsperren"), nicht das Ergebnis allein (Nachtrag zu T-4, Punkt 1).
 */
public final class Tresorbedienung {

    /**
     * Ergebnis einer Handlung fuer die Oberflaeche: Erfolg oder die feste Meldung (leer bei Erfolg).
     *
     * @param erfolg  {@code true} nur bei {@link TresorErgebnis#OK}
     * @param meldung fester Text aus {@link Texte}, nie Passwort, Pfad oder Inhalt; bei Erfolg leer
     */
    public record Antwort(boolean erfolg, String meldung) {

        /** Nur der Erfolg, nie der Text. */
        @Override
        public String toString() {
            return "Antwort[erfolg=" + erfolg + "]";
        }
    }

    /** Was der Startdialog zeigt (D-8). */
    public enum Startart {
        /** Keine Datei: Einrichten oder ohne Tresor fortfahren. */
        EINRICHTEN,
        /** Datei vorhanden: Entsperren oder ohne Tresor fortfahren. */
        ENTSPERREN,
        /** Datei nicht lesbar: ohne Tresor fortfahren (Vorgabe) oder zuruecksetzen. */
        NICHT_LESBAR
    }

    private final Tresor tresor;
    private final AtomicInteger laufendeHandlungen = new AtomicInteger();

    /** @param tresor der Tresor dieser Sitzung (fuer Sitzungen ohne Tresordatei {@code Tresor.ohneDatei()}) */
    public Tresorbedienung(Tresor tresor) {
        this.tresor = Objects.requireNonNull(tresor, "tresor");
    }

    /** Der Tresor, fuer {@code eigene-begriffe}; es gibt keine eigene Lese- oder Schreibstelle daneben. */
    public Tresor tresor() {
        return tresor;
    }

    // ------------------------------------------------------------------------------------ Anzeige

    /** Der feste Text der Statuszeile nach {@link Tresor#zustand()} (AK-34); nie Pfad, Name, Zahl oder Inhalt. */
    public String statustext() {
        return switch (tresor.zustand()) {
            case KEIN_TRESOR -> Texte.TRESOR_KEIN;
            case GESPERRT -> Texte.TRESOR_GESPERRT;
            case ENTSPERRT -> Texte.TRESOR_ENTSPERRT;
            case NICHT_LESBAR -> Texte.TRESOR_NICHT_LESBAR_STATUS;
            case OHNE_TRESOR_FORTGEFAHREN -> Texte.TRESOR_OHNE_FORTGEFAHREN;
        };
    }

    /** Die Handlungen, die der Zustand der Datei erlaubt, in fester Reihenfolge des Menues (AK-8). */
    public List<TresorHandlung> handlungen() {
        return List.of(TresorHandlung.values()).stream().filter(tresor.handlungen()::contains).toList();
    }

    /** Der Text des Menueeintrags einer Handlung. */
    public static String menuetext(TresorHandlung handlung) {
        return switch (handlung) {
            case EINRICHTEN -> Texte.MENUE_EINRICHTEN;
            case ENTSPERREN -> Texte.MENUE_ENTSPERREN;
            case PASSWORT_AENDERN -> Texte.MENUE_PASSWORT_AENDERN;
            case ZURUECKSETZEN -> Texte.MENUE_ZURUECKSETZEN;
        };
    }

    /**
     * Was der Startdialog zeigt; leer, wenn kein Startdialog noetig ist (der Tresor ist schon entsperrt oder der
     * Anwender hat schon ohne Tresor fortgefahren).
     */
    public Optional<Startart> startart() {
        return switch (tresor.zustand()) {
            case KEIN_TRESOR -> Optional.of(Startart.EINRICHTEN);
            case GESPERRT -> Optional.of(Startart.ENTSPERREN);
            case NICHT_LESBAR -> Optional.of(Startart.NICHT_LESBAR);
            case ENTSPERRT, OHNE_TRESOR_FORTGEFAHREN -> Optional.empty();
        };
    }

    // ------------------------------------------------------------------------------------ Live-Pruefung

    /**
     * Live-Hinweis zu Passwort und Wiederholung (AK-3, AK-4): der Regeltext der ersten verletzten Regel, sonst leer.
     * Nur {@link Passwortregel#pruefenOhneAngleichen}; enthaelt ein Feld ein Zeichen ab U+0300, ist die Laenge erst
     * beim Absenden pruefbar und der Hinweis leer (Nachtrag zu T-4, Punkt 4). Beide Felder bleiben unveraendert;
     * {@code wiederholung == null} prueft nur das Passwort.
     */
    public Optional<String> regelhinweis(char[] passwort, char[] wiederholung) {
        Optional<TresorErgebnis> regel = Passwortregel.pruefenOhneAngleichen(passwort, wiederholung);
        return regel.flatMap(Tresorbedienung::regeltext);
    }

    /**
     * Ob die Eingabe zum Absenden freigegeben ist (AK-3): die Live-Pruefung meldet keinen Verstoss. Ist sie nicht
     * moeglich (Zeichen ab U+0300), genuegt ein nicht leeres Passwort; die Regeln prueft dann der Tresor beim
     * Absenden. Beide Felder bleiben unveraendert.
     */
    public boolean absendbar(char[] passwort, char[] wiederholung) {
        Optional<TresorErgebnis> regel = Passwortregel.pruefenOhneAngleichen(passwort, wiederholung);
        return regel.map(r -> r == TresorErgebnis.OK).orElse(passwort.length > 0);
    }

    private static Optional<String> regeltext(TresorErgebnis regel) {
        return switch (regel) {
            case PASSWORT_LEER -> Optional.of(Texte.PASSWORT_LEER);
            case PASSWORT_ZU_KURZ -> Optional.of(Texte.PASSWORT_ZU_KURZ);
            case PASSWORT_ZU_LANG -> Optional.of(Texte.PASSWORT_ZU_LANG);
            case WIEDERHOLUNG_ABWEICHEND -> Optional.of(Texte.WIEDERHOLUNG_ABWEICHEND);
            default -> Optional.empty();
        };
    }

    // ------------------------------------------------------------------------------------ Handlungen

    /** Richtet den Tresor ein. Nicht auf dem Ereignis-Thread rufen (Ableitung). Ueberschreibt beide Felder immer. */
    public Antwort einrichten(char[] passwort, char[] wiederholung) {
        try {
            return antwortFuer(tresor.einrichten(passwort, wiederholung), false);
        } finally {
            ueberschreiben(passwort);
            ueberschreiben(wiederholung);
        }
    }

    /** Entsperrt den Tresor. Nicht auf dem Ereignis-Thread rufen (Ableitung). Ueberschreibt das Feld immer. */
    public Antwort entsperren(char[] passwort) {
        try {
            return antwortFuer(tresor.entsperren(passwort), false);
        } finally {
            ueberschreiben(passwort);
        }
    }

    /**
     * Aendert das Passwort. Nicht auf dem Ereignis-Thread rufen (Ableitung). Ueberschreibt alle drei Felder immer.
     * Scheitert das Speichern, sagt die Meldung ausdruecklich, dass das Passwort nicht geaendert wurde.
     */
    public Antwort passwortAendern(char[] alt, char[] neu, char[] wiederholung) {
        try {
            return antwortFuer(tresor.passwortAendern(alt, neu, wiederholung), true);
        } finally {
            ueberschreiben(alt);
            ueberschreiben(neu);
            ueberschreiben(wiederholung);
        }
    }

    /**
     * Setzt den Tresor zurueck (die Bestaetigung holt die Oberflaeche vorher). Nicht auf dem Ereignis-Thread rufen
     * (Ableitung). Ueberschreibt beide Felder immer.
     */
    public Antwort zuruecksetzen(char[] neu, char[] wiederholung) {
        try {
            return antwortFuer(tresor.zuruecksetzen(neu, wiederholung), false);
        } finally {
            ueberschreiben(neu);
            ueberschreiben(wiederholung);
        }
    }

    /** Merkt "ohne Tresor fortgefahren" (nur diese Sitzung); liest und schreibt nichts. */
    public void ohneTresorFortfahren() {
        tresor.ohneTresorFortfahren();
    }

    // ------------------------------------------------------------------------------------ Lauf einer Handlung

    /** Die Oberflaeche startet eine Handlung (Ereignis-Thread, vor dem Start des Hintergrund-Threads). */
    public void handlungBeginnt() {
        laufendeHandlungen.incrementAndGet();
    }

    /** Die Oberflaeche hat das Ergebnis einer Handlung angewendet (Ereignis-Thread); jedem Beginn folgt ein Ende. */
    public void handlungEndet() {
        laufendeHandlungen.updateAndGet(n -> Math.max(0, n - 1));
    }

    /** {@code true}, solange eine Handlung laeuft. */
    public boolean handlungLaeuft() {
        return laufendeHandlungen.get() > 0;
    }

    /**
     * Prueft die Datei erneut, nur die Struktur und ohne Ableitung (Plan 1.4), damit das Menue stimmt, wenn ein zweites
     * Programm inzwischen eingerichtet oder zurueckgesetzt hat. Laeuft eine Handlung, geschieht nichts (der Tresor
     * wuerde sonst den Ereignis-Thread blockieren).
     *
     * @return {@code true}, wenn die Datei geprueft wurde
     */
    public boolean aktualisieren() {
        if (handlungLaeuft()) {
            return false;
        }
        tresor.aktualisieren();
        return true;
    }

    /**
     * Sperrt den Tresor (Beenden, D-12): Schluessel und Salt werden ueberschrieben. Laeuft eine Handlung, geschieht
     * nichts (der Tresor wuerde den Ereignis-Thread blockieren).
     *
     * @return {@code true}, wenn gesperrt wurde
     */
    public boolean sperren() {
        if (handlungLaeuft()) {
            return false;
        }
        tresor.sperren();
        return true;
    }

    /**
     * Vor dem Zuruecksetzen (Nachtrag zu T-4, Punkt 7): prueft die Datei erneut und liefert, ob "Zuruecksetzen" jetzt
     * noch angeboten wird. Ein voruebergehender Lesefehler fuehrt zu "nicht lesbar", wo nur Zuruecksetzen angeboten
     * wird; ein zweites Programm kann die Lage inzwischen geaendert haben.
     */
    public boolean zuruecksetzenVorbereiten() {
        aktualisieren();
        return tresor.handlungen().contains(TresorHandlung.ZURUECKSETZEN);
    }

    // ------------------------------------------------------------------------------------ Meldungen

    /** Uebersetzt ein Ergebnis des Tresors in die feste Meldung (paketintern, damit Tests jeden Wert pruefen). */
    Antwort antwortFuer(TresorErgebnis ergebnis, boolean passwortWechsel) {
        return switch (ergebnis) {
            case OK -> new Antwort(true, "");
            case PASSWORT_LEER -> new Antwort(false, Texte.PASSWORT_LEER);
            case PASSWORT_ZU_KURZ -> new Antwort(false, Texte.PASSWORT_ZU_KURZ);
            case PASSWORT_ZU_LANG -> new Antwort(false, Texte.PASSWORT_ZU_LANG);
            case WIEDERHOLUNG_ABWEICHEND -> new Antwort(false, Texte.WIEDERHOLUNG_ABWEICHEND);
            case PASSWORT_FALSCH_ODER_VERAENDERT -> new Antwort(false, Texte.PASSWORT_FALSCH);
            case NICHT_LESBAR -> new Antwort(false, Texte.TRESOR_NICHT_LESBAR);
            case VERAENDERT, GESPERRT -> new Antwort(false, nachZustand());
            case NICHT_GESPEICHERT, GRENZE_UEBERSCHRITTEN -> new Antwort(false, passwortWechsel
                    ? Texte.TRESOR_NICHT_GESPEICHERT + Texte.PASSWORT_NICHT_GEAENDERT
                    : Texte.TRESOR_NICHT_GESPEICHERT);
        };
    }

    /**
     * Text nach "veraendert" oder "gesperrt": die Anzeige folgt {@link Tresor#zustand()} ("nicht lesbar", "nicht mehr
     * vorhanden" bei KEIN_TRESOR, sonst "bitte neu entsperren"; AK-36, Ergaenzt T-6).
     */
    private String nachZustand() {
        TresorZustand zustand = tresor.zustand();
        if (zustand == TresorZustand.NICHT_LESBAR) {
            return Texte.TRESOR_NICHT_LESBAR;
        }
        return zustand == TresorZustand.KEIN_TRESOR ? Texte.TRESOR_NICHT_MEHR_VORHANDEN : Texte.TRESOR_VERAENDERT;
    }

    private static void ueberschreiben(char[] feld) {
        if (feld != null) {
            Arrays.fill(feld, '\0');
        }
    }

    /** Nur der Zustand, nie Text. */
    @Override
    public String toString() {
        return "Tresorbedienung[" + tresor.zustand() + "]";
    }
}
