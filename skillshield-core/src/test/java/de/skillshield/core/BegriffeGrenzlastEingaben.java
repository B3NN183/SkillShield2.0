package de.skillshield.core;

import de.skillshield.core.profil.EigeneBegriffeTestdaten;
import java.util.ArrayList;
import java.util.List;

/**
 * Grenzlast-Eingaben des Features eigene-begriffe (Plan Kapitel 7.3, T-2; Anforderung AK-51): dreizehn Eingaben mit
 * je einer Million Zeichen und der erwarteten Zahl der Funde mit der Quelle {@code eigener-begriff}, gegen den
 * 500er-Satz ohne Ticket-Woerter ({@link EigeneBegriffeTestdaten#inhalt500OhneTicketwoerter()}):
 * <ol>
 * <li>die elf Eingaben aus {@link ProfilGrenzlastEingaben#eingaben()} unveraendert (Maximalprofil als Admin-Profil
 * ist {@link ProfilGrenzlastEingaben#profilMax()}); kein Wort des 500er-Satzes steht in ihnen, erwartet sind 0
 * eigene Funde;</li>
 * <li>Fuellwoerter mit einem Begriff je 100 Zeichen: Einheit aus 86 Zeichen Fuellwoerter, einem Leerzeichen, dem
 * Begriff {@link EigeneBegriffeTestdaten#GRENZLAST_BEGRIFF} (12 Zeichen) und einem Leerzeichen, also genau 100
 * Zeichen; erwartet sind {@code 1 000 000 / 100 = 10 000} eigene Funde (Formel: Laenge geteilt durch Einheitslaenge,
 * ohne Rest, weil 100 die Laenge teilt);</li>
 * <li>nur Fast-Treffer: dieselbe Laenge von 100 Zeichen je Einheit mit fuenf Abwandlungen des Begriffs (ohne
 * Ziffer, zwei Ziffern, Zeichen davor, Fortsetzung hinter {@code -}, Leerzeichen vor der Ziffer) und einem
 * Fuellwort; erwartet sind 0 eigene Funde.</li>
 * </ol>
 * Die Laufzeit misst erst T-6; in T-2 stehen Eingaben und Fundzahlen fest. Ab Abnahme von T-2 eingefroren (Plan,
 * Kapitel 6.2). {@code toString()} der Eingabe nennt nur den Namen.
 */
final class BegriffeGrenzlastEingaben {

    /** Zeichen je Eingabe. */
    static final int LAENGE = ProfilGrenzlastEingaben.LAENGE;
    /** Zeichen je Einheit der beiden neuen Eingaben. */
    static final int EINHEIT = 100;
    private static final String FUELLER = "alpha beta gamma delta ";

    /**
     * Eine Eingabe.
     *
     * @param name  Name (in Meldungen)
     * @param text  der Text mit {@link #LAENGE} Zeichen
     * @param funde erwartete Zahl der Funde mit der Quelle {@code eigener-begriff}
     */
    record Eingabe(String name, String text, int funde) {
        @Override
        public String toString() {
            return "Eingabe[" + name + "]";
        }
    }

    private BegriffeGrenzlastEingaben() {
    }

    private static String wiederhole(String baustein, int laenge) {
        StringBuilder b = new StringBuilder(laenge + baustein.length());
        while (b.length() < laenge) {
            b.append(baustein);
        }
        b.setLength(laenge);
        return b.toString();
    }

    /** Die Einheit der Eingabe mit einem Begriff je 100 Zeichen. */
    static String einheitMitBegriff() {
        String einheit = wiederhole(FUELLER, 86) + " " + EigeneBegriffeTestdaten.GRENZLAST_BEGRIFF + " ";
        if (einheit.length() != EINHEIT) {
            throw new IllegalStateException("Einheitslaenge");
        }
        return einheit;
    }

    /** Die Einheit der Eingabe mit Fast-Treffern. */
    static String einheitFastTreffer() {
        String b = EigeneBegriffeTestdaten.GRENZLAST_BEGRIFF;
        String basis = b.substring(0, b.length() - 1);
        String einheit = basis + " " + b + "7 " + "x" + b + " " + b + "-b " + basis + " 7 " + "e".repeat(30) + " ";
        if (einheit.length() != EINHEIT) {
            throw new IllegalStateException("Einheitslaenge");
        }
        return einheit;
    }

    /** Das Admin-Profil der Grenzlast: das Maximalprofil (UTF-8, LF). */
    static byte[] adminProfil() {
        return EigeneBegriffeTestdaten.utf8(ProfilGrenzlastEingaben.profilMax());
    }

    /** Die Bytes des Eintrags der Grenzlast: der 500er-Satz ohne Ticket-Woerter. */
    static byte[] begriffe() {
        return EigeneBegriffeTestdaten.inhalt500OhneTicketwoerter();
    }

    /** Die dreizehn Eingaben mit Schranke: die elf des Profils, dann die beiden neuen. */
    static List<Eingabe> eingaben() {
        List<Eingabe> liste = new ArrayList<>();
        for (ProfilGrenzlastEingaben.Eingabe e : ProfilGrenzlastEingaben.eingaben()) {
            liste.add(new Eingabe(e.name(), e.text(), 0));
        }
        liste.add(new Eingabe("Fuellwoerter mit einem Begriff je 100 Zeichen",
                wiederhole(einheitMitBegriff(), LAENGE), LAENGE / EINHEIT));
        liste.add(new Eingabe("nur Fast-Treffer", wiederhole(einheitFastTreffer(), LAENGE), 0));
        return List.copyOf(liste);
    }
}
