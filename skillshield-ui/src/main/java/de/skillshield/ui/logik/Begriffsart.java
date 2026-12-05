package de.skillshield.ui.logik;

import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.core.recognizer.server.ServerTypen;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Eine Art, die der Anwender beim Merken waehlt (eigene-begriffe D-5, Plan 1.7): ein Typname und der Anzeigename.
 * Fest stehen {@code PROGRAMM} ("Programm"), {@code HOST} ("Server"), {@code KONTO} ("Konto"), {@code PROJEKT}
 * ("Projekt") und {@code BEGRIFF} ("Sonstiger Begriff"); dahinter, nur bei geladenem Admin-Profil, jeder Typ des
 * Profils in dessen Reihenfolge, der nicht fest ist und nicht {@code DBDIENST}. Die eingebauten Typen der Erkenner und
 * {@code TEXT} stehen nie zur Wahl. Die festen Beschriftungen stehen nur hier (nicht in {@link Beschriftungen}).
 * Typ- und Anzeigename eines Profils sind Profilinhalt und gehoeren in keine Meldung; {@link #toString()} nennt
 * nichts davon.
 *
 * @param typ     Typname
 * @param anzeige Anzeigename
 */
public record Begriffsart(String typ, String anzeige) {

    private static final Map<String, String> FEST = bauen();

    private static Map<String, String> bauen() {
        Map<String, String> fest = new LinkedHashMap<>();
        fest.put("PROGRAMM", "Programm");
        fest.put(ServerTypen.HOST.name(), "Server");
        fest.put("KONTO", "Konto");
        fest.put("PROJEKT", "Projekt");
        fest.put("BEGRIFF", "Sonstiger Begriff");
        return Collections.unmodifiableMap(fest);
    }

    /**
     * Die Arten zur Wahl in fester Reihenfolge: die fuenf festen, danach (nur bei geladenem Profil) die Typen des
     * Profils ohne Doppelte und ohne {@code DBDIENST} (AK-15).
     *
     * @throws NullPointerException wenn {@code profil} {@code null} ist
     */
    public static List<Begriffsart> zurWahl(ProfilZustand profil) {
        List<Begriffsart> arten = new ArrayList<>();
        for (Map.Entry<String, String> e : FEST.entrySet()) {
            arten.add(new Begriffsart(e.getKey(), e.getValue()));
        }
        if (profil.art() == ProfilZustand.Art.GELADEN) {
            for (Map.Entry<String, String> e : profil.anzeigenamen().entrySet()) {
                if (!FEST.containsKey(e.getKey()) && !e.getKey().equals(ServerTypen.DBDIENST.name())) {
                    arten.add(new Begriffsart(e.getKey(), e.getValue()));
                }
            }
        }
        return List.copyOf(arten);
    }

    /** Typname auf Anzeigename der fuenf festen Arten (unveraenderlich, in fester Reihenfolge). */
    static Map<String, String> festeAnzeigenamen() {
        return FEST;
    }

    /** Nie Typ oder Anzeigename. */
    @Override
    public String toString() {
        return "Begriffsart";
    }
}
