package de.skillshield.core.recognizer.name;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Geschlossene Ausnahmeliste (Anforderung D-9 Nr. 1, Plan 1.5, OF-A5, AK-35): Ein Namenswort, das hier steht, ist kein
 * Namenswort. Die Liste ist fest im Code; kein Profil kann sie verlaengern oder verkuerzen. Sie hat hoechstens
 * {@link #MAX_EINTRAEGE} Eintraege, enthaelt keinen Personennamen und ist nicht aus einem Korpus abgeleitet. Der
 * Vergleich ist zeichenweise ohne Gross-/Kleinschreibung ({@link NameZeichen#falte(char)}, P-3).
 *
 * <p>Gruppen:
 * <ul>
 * <li>(a) Anreden, Titel, Rollen und Personengruppen ({@code Herr}, {@code Kollegen}, {@code Kunde},
 * {@code Administrator}, {@code Mitarbeiter}, {@code Hersteller}, {@code Alle}, {@code Leute}).</li>
 * <li>(b) Teams, Stellen, Firma ({@code Team}, {@code Support}, {@code Helpdesk}, {@code Abteilung}, {@code Firma},
 * {@code Dein}, {@code Euer}, {@code Ihr}, {@code Gruesse}).</li>
 * <li>(c) Systeme, Werkzeuge, Automatismen ({@code System}, {@code Monitoring}, {@code Skript}, {@code Dienst},
 * {@code Hand}, wenige allgemein bekannte Ueberwachungs- und Ticketwerkzeuge).</li>
 * <li>(d) Stichwoerter anderer Erkenner und haeufige Ticketwoerter ({@code Tel}, {@code Passwort}, {@code Konto},
 * {@code Version}, {@code Ticket}, {@code Server}, {@code Zugriff}, {@code Fehler}, {@code Export}).</li>
 * <li>(e) Wochentage und Monatsnamen.</li>
 * <li>(f) jedes einwortige Ausloeserwort ohne Punkt aus D-4 bis D-7 (P-5; sonst waere {@code Melder: Melder:} ein
 * Fund), (g) Titel- und Firmenkuerzel ohne Punkt, Mehrzahlformen, Tageszeiten und {@code Web} (wegen {@code Dr. Web}).
 * </li>
 * <li>(h) KV-Fachwoerter hinter einer Anrede ({@code Praxis}, {@code Patienten}, {@code Rechnung}, {@code Arzt},
 * {@code Behandler}, {@code Lanr} und Verwandte; Ergaenzung T-3 durch die Hauptsitzung).</li>
 * </ul>
 * Organisationsspezifische Woerter stehen nicht hier, sondern im Profil oder in den eigenen Begriffen. Jede Ergaenzung
 * nach der ersten Messung nennt der Bericht des Tasks einzeln mit dem ausloesenden Fall.
 *
 * <p>Die Klasse hat keinen Zustand ausser der unveraenderlichen Menge und liest nur.
 */
final class Ausnahmen {

    /** Hoechste Zahl der Eintraege (D-9 Nr. 1). */
    static final int MAX_EINTRAEGE = 200;

    /** Laengstes Namenswort; ein laengeres Wort ist kein Namenswort (D-8) und kommt hier nicht an. */
    static final int MAX_WORTLAENGE = Namensfolge.MAX_WORTLAENGE;

    private static final String AE = String.valueOf((char) 0xE4);
    private static final String OE = String.valueOf((char) 0xF6);
    private static final String UE = String.valueOf((char) 0xFC);
    private static final String SS = String.valueOf((char) 0xDF);

    private static final List<String> GRUPPE_A = List.of("Herr", "Frau", "Doktor", "Professor", "Kollege",
            "Kollegin", "Kollegen", "Kolleginnen", "Kunde", "Kundin", "Chef", "Administrator", "Admin", "Benutzer",
            "Anwender", "Nutzer", "Mitarbeiter", "Techniker", "Entwickler", "Hersteller", "Dienstleister",
            "Lieferant", "Leiter", "Dritte", "Dritten", "Zusammen", "Alle", "Leute");

    private static final List<String> GRUPPE_B = List.of("Team", "Support", "Helpdesk", "Servicedesk", "Service",
            "Abteilung", "Betrieb", "Gesch" + AE + "ftsf" + UE + "hrung", "Firma", "Dein", "Euer", "Ihr",
            "Gr" + UE + SS + "e", "Gru" + SS, "Gruesse");

    private static final List<String> GRUPPE_C = List.of("System", "Monitoring", "Skript", "Script", "Job", "Batch",
            "Dienst", "Scheduler", "Hand", "Automatik", "Nagios", "Zabbix", "Icinga", "Prometheus", "Grafana",
            "Splunk");

    private static final List<String> GRUPPE_D = List.of("Tel", "Telefon", "Fax", "Mobil", "Handy", "Rufnummer",
            "Passwort", "Konto", "Rolle", "Gruppe", "Schema", "Tabelle", "Version", "Ticket", "Change", "Incident",
            "Server", "Drucker", "Rechner", "Laptop", "Zugang", "Zugriff", "Fehler", "Problem", "St" + OE + "rung",
            "Ausfall", "Export", "Import", "Update", "Anfrage");

    private static final List<String> GRUPPE_E = List.of("Montag", "Dienstag", "Mittwoch", "Donnerstag", "Freitag",
            "Samstag", "Sonntag", "Januar", "Februar", "M" + AE + "rz", "April", "Mai", "Juni", "Juli", "August",
            "September", "Oktober", "November", "Dezember");

    private static final List<String> GRUPPE_F = List.of("Melder", "Melderin", "Ansprechpartner",
            "Ansprechpartnerin", "Bearbeiter", "Bearbeiterin", "Anrufer", "Anruferin", "Ersteller", "Erstellerin",
            "Antragsteller", "Antragstellerin", "Auftraggeber", "Auftraggeberin", "Kontaktperson", "Reporter",
            "Requester", "Caller", "Assignee", "Herrn", "Hallo", "Hi", "Hey", "Moin", "Liebe", "Lieber", "Gruss",
            "LG", "VG", "MfG", "Regards");

    private static final List<String> GRUPPE_G = List.of("Dr", "Prof", "Hr", "Fr", "Fa", "Dipl", "Ing", "Med",
            "Kunden", "Kundinnen", "Mitarbeitende", "Morgen", "Vormittag", "Mittag", "Nachmittag", "Abend", "Nacht",
            "Web");

    /** Gruppe (h), Ergaenzung T-3 (Hauptsitzung): KV-Fachwoerter, die hinter einer Anrede kein Name sind. */
    private static final List<String> GRUPPE_H = List.of("Praxis", "Patient", "Patienten", "Patientin", "Ordination",
            "Nummer", "Nummern", "Praxisnummer", "Arztnummer", "Rechnung", "Arzt", "Arztes",
            (char) 0xC4 + "rztin", "Behandler", "Behandlers", "Lanr");

    private static final Set<String> LISTE = gefaltet();

    private Ausnahmen() {
    }

    private static Set<String> gefaltet() {
        Set<String> menge = new HashSet<>();
        for (List<String> gruppe : List.of(GRUPPE_A, GRUPPE_B, GRUPPE_C, GRUPPE_D, GRUPPE_E, GRUPPE_F, GRUPPE_G,
                GRUPPE_H)) {
            for (String wort : gruppe) {
                menge.add(falte(wort));
            }
        }
        return Set.copyOf(menge);
    }

    private static String falte(String wort) {
        char[] zeichen = new char[wort.length()];
        for (int i = 0; i < zeichen.length; i++) {
            zeichen[i] = NameZeichen.falte(wort.charAt(i));
        }
        return new String(zeichen);
    }

    /**
     * Ob der Textausschnitt {@code [von, bis)} (ein Namenswort oder ein Teil eines Bindestrich-Namens) auf der Liste
     * steht. Laengere Ausschnitte als {@link #MAX_WORTLAENGE} stehen nie darauf. Der Aufwand ist die Laenge des
     * Ausschnitts (hoechstens 30 Zeichen) und wird nur an Ausloesern gezahlt.
     *
     * @param text der Text
     * @param von  Beginn des Ausschnitts
     * @param bis  Ende des Ausschnitts (ausschliesslich)
     * @return {@code true}, wenn der Ausschnitt ohne Gross-/Kleinschreibung auf der Liste steht
     */
    static boolean enthaelt(String text, int von, int bis) {
        int laenge = bis - von;
        if (laenge <= 0 || laenge > MAX_WORTLAENGE) {
            return false;
        }
        char[] puffer = new char[laenge];
        for (int k = 0; k < laenge; k++) {
            puffer[k] = NameZeichen.falte(text.charAt(von + k));
        }
        return LISTE.contains(new String(puffer));
    }

    /** Zahl der Eintraege (nach dem Falten, ohne Doppelte). */
    static int anzahl() {
        return LISTE.size();
    }

    /** Alle Eintraege, gefaltet (kleingeschrieben), fuer Tests der Liste selbst. */
    static Set<String> eintraege() {
        return LISTE;
    }
}
