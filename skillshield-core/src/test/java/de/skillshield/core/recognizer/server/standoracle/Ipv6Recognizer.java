package de.skillshield.core.recognizer.server.standoracle;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.recognizer.Recognizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Erkennt IPv6-Adressen (Anforderung D-9, Plan server-hosts-erkennung, Kapitel 1.7) von Hand, ohne regulaeren
 * Ausdruck und ohne Netzwerkklassen des JDK; es gibt keine Namensaufloesung. Typ {@code IP}, Quelle {@link #QUELLE}.
 *
 * <p><b>Lauf:</b> maximale Folge aus ASCII-Hexziffern und {@code :}. Je Lauf gilt:
 * <ol>
 * <li>Grenze davor: das Zeichen (Codepoint) vor dem Lauf ist kein Wortzeichen, nicht {@code _} und nicht
 * {@code -}.</li>
 * <li>Grenze dahinter: das Zeichen hinter dem Lauf ist kein Wortzeichen, nicht {@code _} und nicht {@code -}, und
 * nicht ein {@code .}, auf das eine ASCII-Ziffer folgt (eingebettete IPv4 wie {@code ::ffff:192.0.2.1} ist kein
 * IPv6-Fund, P-2; der IPv4-Bestand findet den IPv4-Teil). Ein {@code .} am Satzende, {@code /}, {@code ]}, {@code %},
 * {@code ,} und Leerraum sind erlaubt.</li>
 * <li>Der ganze Lauf wird geprueft (keine Teilsuche): Gruppen aus einer bis vier Hexziffern, getrennt durch genau ein
 * {@code :}, hoechstens einmal {@code ::} (auch am Anfang oder Ende), kein einzelnes {@code :} am Anfang oder
 * Ende, kein {@code :::}. <b>Volle Form:</b> genau acht Gruppen, kein {@code ::}: Konfidenz
 * {@link #KONFIDENZ_VOLL}. <b>Verkuerzte Form:</b> genau ein {@code ::}, zwei bis sieben Gruppen, mindestens fuenf
 * Hexziffern insgesamt und mindestens eine dezimale Ziffer: Konfidenz {@link #KONFIDENZ_KURZ}.</li>
 * </ol>
 * <p><b>Einzelner Doppelpunkt (Nachtrag zu T-3, Plan Kapitel 1.7):</b> (a) Endet ein Lauf auf genau ein {@code :}
 * (nicht {@code ::}) und besteht die Grenze dahinter, wird dieses eine {@code :} abgeschnitten und der Rest nach D-9
 * geprueft; der Fund endet vor dem {@code :} ({@code Antwort von 2001:db8::1: Zeit}, {@code ping 2001:db8::1:}).
 * (b) Beginnt ein Lauf im Wort, weil davor ein Wort steht, das unmittelbar mit einem einzelnen {@code :} endet
 * ({@code IPv6:fe80::1}, {@code Adresse:2001:db8::1}, {@code IP:2001:db8::1}) und mindestens zwei Wortzeichen
 * direkt vor dem Lauf stehen (ein einzelner Buchstabe vor der Adresse, {@code x2001:db8::1}, bleibt kein Fund, ebenso
 * {@code v6:fe80::1}), wird der Teil hinter dem ersten
 * {@code :} des Laufs als eigener Lauf nach D-9 geprueft (nur wenn dieses {@code :} einzeln steht); der Fund beginnt
 * hinter dem {@code :}, das Wort davor bleibt stehen. Alle uebrigen Bedingungen von D-9 bleiben unveraendert.
 * Beide Schritte lesen nie ueber den Lauf hinaus und hoechstens zwei Zeichen vor den Lauf zurueck.
 *
 * <p>Nicht zum Fund gehoeren Klammern, Port, {@code /Praefixlaenge} und eine Zone ({@code %eth0}).
 *
 * <p>Folgen: {@code ::1}, {@code ::}, {@code 1::}, {@code a::b}, {@code dead::beef}, {@code Add::Bad},
 * {@code std::string}, {@code 12:30:45}, {@code 00:1A:2B:3C:4D:5E} sind kein Fund; {@code [2001:db8::1]:8443} liefert
 * {@code 2001:db8::1}.
 *
 * <p><b>Laufzeit:</b> Jedes Zeichen wird als Teil genau eines Laufs gelesen; die Pruefung eines Laufs ist linear in
 * seiner Laenge und bricht bei der neunten Gruppe, bei einer Gruppe mit mehr als vier Ziffern, beim zweiten
 * {@code ::} und bei {@code :::} ab ({@code :} oder {@code ::} oder {@code 1:} unendlich wiederholt: je ein Lauf,
 * linear). Keine Rekursion, kein Zuruecksetzen der Leseposition, zusaetzlicher Speicher konstant. Die Ausgabe ist
 * nach {@code start} sortiert und ueberlappungsfrei (Laeufe sind disjunkt). Der Erkenner ist zustandslos und nennt
 * in keiner Meldung einen Text.
 *
 * <p><b>Bekannte Grenzen</b> (Tests {@code bekannteGrenze...} in {@code Ipv6GrenzenTest}):
 * <ul>
 * <li>G-8: {@code ::1}, {@code ::}, {@code 1::}, Adressen mit weniger als fuenf Hexziffern ({@code a::b}), ohne
 * dezimale Ziffer ({@code dead::beef}) und Formen mit mehr als sieben Gruppen und {@code ::} sind kein Fund. Mit
 * dem Nachtrag zu T-3 sind {@code 2001:db8::1:} (Fund ohne den Doppelpunkt) und {@code Adresse:2001:db8::1} (Fund
 * hinter dem Doppelpunkt) Funde; weiter kein Fund bleiben ein einzelnes {@code :} am Anfang ohne Wort davor
 * ({@code :2001:db8::1}), ein Doppelpunkt am Ende vor einem Buchstaben ({@code fe80::1:x}), {@code :::}, zwei
 * {@code ::}, eine Adresse direkt hinter einem Buchstaben ohne {@code :} ({@code x2001:db8::1}), {@code Port:8080},
 * {@code Zeit:12:30}, {@code std::string} und MAC-Adressen. Umgekehrt ist eine Bezeichner-Folge wie
 * {@code ab1&#58;&#58;cd2} (sechs Hexziffern, eine dezimale Ziffer) ein Fund, ebenso der Teil hinter einem Wort mit
 * einzelnem {@code :} ({@code Wert:ab1::cd2}); dieser Fehlalarm ist in Kauf genommen.</li>
 * <li>G-9: Zone ({@code %eth0}), {@code /Praefixlaenge} und Port gehoeren nicht zum Fund; Adressen mit eingebetteter
 * IPv4 ({@code ::ffff:192.0.2.1}) sind kein IPv6-Fund; das URL-Literal {@code http://[2001:db8::1]/x} bleibt ein
 * URL-Fund des Bestands; Namen wie {@code ip6.arpa} werden nicht erkannt.</li>
 * </ul>
 */
public final class Ipv6Recognizer implements Recognizer {

    /** Quelle der Funde. */
    public static final String QUELLE = "ipv6";

    /** Konfidenz der vollen Form (acht Gruppen), Stufe sicher. */
    public static final double KONFIDENZ_VOLL = 0.90;

    /** Konfidenz der verkuerzten Form, Stufe wahrscheinlich. */
    public static final double KONFIDENZ_KURZ = 0.85;

    /**
     * Nachtrag zu T-3 (b): so viele Wortzeichen muessen vor dem Lauf stehen. Ein einzelner Buchstabe vor einer
     * Adresse ({@code x2001:db8::1}) ist eine Adresse mit Buchstaben davor (AK-25, kein Fund), kein Wort mit
     * einzelnem Doppelpunkt.
     */
    private static final int MIN_WORTZEICHEN = 2;

    private static final int GRUPPEN_VOLL = 8;
    private static final int MAX_GRUPPENLAENGE = 4;
    private static final int MIN_KURZ_GRUPPEN = 2;
    private static final int MIN_KURZ_HEXZIFFERN = 5;

    @Override
    public List<Finding> detect(String text) {
        Objects.requireNonNull(text, "text");
        List<Finding> ergebnis = new ArrayList<>();
        int n = text.length();
        int i = 0;
        while (i < n) {
            char c = text.charAt(i);
            if (c != ':' && !ServerZeichen.istHexziffer(c)) {
                i++;
                continue;
            }
            int start = i;
            while (i < n && (text.charAt(i) == ':' || ServerZeichen.istHexziffer(text.charAt(i)))) {
                i++;
            }
            int ende = i;
            int von = start;
            if (!grenzeDavor(text, start)) {
                von = hinterWortDoppelpunkt(text, start, ende);
                if (von < 0) {
                    continue;
                }
            }
            if (!grenzeDahinter(text, ende)) {
                continue;
            }
            int bis = ende;
            if (bis - 1 > von && text.charAt(bis - 1) == ':' && text.charAt(bis - 2) != ':') {
                bis--; // Nachtrag zu T-3 (a): ein einzelner Doppelpunkt am Ende gehoert nicht zur Adresse
            }
            double konfidenz = pruefe(text, von, bis);
            if (konfidenz > 0) {
                ergebnis.add(new Finding(FindingType.IP, text.substring(von, bis), von, bis, konfidenz, QUELLE));
            }
        }
        return ergebnis;
    }

    /**
     * Nachtrag zu T-3 (b): Beginnt der Lauf {@code [start, ende)} im Wort (davor steht ein Wortzeichen), liefert die
     * Methode den Anfang des Teils hinter dem ersten {@code :} des Laufs, wenn dieses {@code :} einzeln steht (ein
     * Wort endet unmittelbar auf ein einzelnes {@code :}, etwa {@code IPv6:fe80::1}); sonst {@code -1}. Gelesen
     * wird hoechstens bis zum ersten {@code :} des Laufs, also nie ueber den Lauf hinaus.
     */
    private static int hinterWortDoppelpunkt(String text, int start, int ende) {
        int wortzeichen = 0;
        int p = start;
        while (wortzeichen < MIN_WORTZEICHEN && p > 0 && ServerZeichen.istWortzeichen(text.codePointBefore(p))) {
            p -= Character.charCount(text.codePointBefore(p));
            wortzeichen++;
        }
        if (wortzeichen < MIN_WORTZEICHEN) {
            return -1;
        }
        int c = start;
        while (c < ende && text.charAt(c) != ':') {
            c++;
        }
        if (c + 1 >= ende || text.charAt(c + 1) == ':') {
            return -1;
        }
        return c + 1;
    }

    private static boolean grenzeDavor(String text, int start) {
        if (start == 0) {
            return true;
        }
        int cp = text.codePointBefore(start);
        return !ServerZeichen.istWortzeichen(cp) && cp != '_' && cp != '-';
    }

    private static boolean grenzeDahinter(String text, int ende) {
        if (ende >= text.length()) {
            return true;
        }
        int cp = text.codePointAt(ende);
        if (ServerZeichen.istWortzeichen(cp) || cp == '_' || cp == '-') {
            return false;
        }
        return !(cp == '.' && ende + 1 < text.length() && ServerZeichen.istAsciiZiffer(text.charAt(ende + 1)));
    }

    /** Konfidenz des Laufs {@code [start, ende)} oder 0, wenn er keine Adresse nach D-9 ist. */
    private static double pruefe(String text, int start, int ende) {
        int i = start;
        int gruppen = 0;
        int hexziffern = 0;
        boolean dezimal = false;
        boolean doppelt = false;
        if (text.charAt(i) == ':') {
            if (i + 1 >= ende || text.charAt(i + 1) != ':') {
                return 0;
            }
            if (i + 2 < ende && text.charAt(i + 2) == ':') {
                return 0;
            }
            doppelt = true;
            i += 2;
        }
        while (i < ende) {
            int g = i;
            while (i < ende && ServerZeichen.istHexziffer(text.charAt(i))) {
                if (ServerZeichen.istAsciiZiffer(text.charAt(i))) {
                    dezimal = true;
                }
                i++;
                if (i - g > MAX_GRUPPENLAENGE) {
                    return 0;
                }
            }
            gruppen++;
            hexziffern += i - g;
            if (gruppen > GRUPPEN_VOLL) {
                return 0;
            }
            if (i == ende) {
                break;
            }
            // hier steht ein ':'
            if (i + 1 == ende) {
                return 0;
            }
            if (text.charAt(i + 1) == ':') {
                if (doppelt || (i + 2 < ende && text.charAt(i + 2) == ':')) {
                    return 0;
                }
                doppelt = true;
                i += 2;
            } else {
                i++;
            }
        }
        if (!doppelt) {
            return gruppen == GRUPPEN_VOLL ? KONFIDENZ_VOLL : 0;
        }
        boolean kurz = gruppen >= MIN_KURZ_GRUPPEN && gruppen < GRUPPEN_VOLL && hexziffern >= MIN_KURZ_HEXZIFFERN
                && dezimal;
        return kurz ? KONFIDENZ_KURZ : 0;
    }
}
