package de.skillshield.io;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import de.skillshield.core.model.Finding;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Siegel des Standes vor datei-import-stufe1 (T-1, Plan Kap. 8 "Vergleich alt gegen neu", AK-77): friert die
 * Fundlisten (Typ, Bereich, Konfidenz, Quelle; nie ein Wert) und Zahlen des Referenz-Tickets (ohne Profil,
 * Beispielprofil als Profil B, gemerktes {@code ArvisPro}) und aller Korpora des Kerns ein. T-7 prueft Gleichheit;
 * ab Abnahme von T-1 wird dieser Test nicht mehr geaendert, und eine Abweichung ist nur durch ausdrueckliche
 * Freigabe des Nutzers loesbar.
 *
 * <p>Je Korpusdatei und Fassung (ohne Profil, Profil A, Profil B) gibt es zwei Siegel: {@code saetze} (jeder Satz
 * einzeln gescannt, wie {@code KorpusZahlenTest} und der Einheitenscan der Office-Formate: Anzahl der Saetze,
 * Anzahl der Funde, SHA-256 ueber die Fundbeschreibungen mit Satznummer) und {@code ganz} (die LF-Fassung der
 * ganzen Datei als eine Einheit, wie ein Textformat: Anzahl der Funde und SHA-256). Das Ticket steht zusaetzlich
 * Zeile fuer Zeile (AK-80: "gleich denen des Absatz-fuer-Absatz-Scans"). Die Fundlisten des Tickets stehen im
 * Klartext (Kopie der Listen von {@code ReferenzTicketStand} im Modul app, dort eingefroren). Nicht enthalten: die
 * Positivkorpora und Generatoren im Test-Baum des Kerns; ihre Siegel stehen in {@code PositivKorporaStandSiegelTest}
 * im Modul ui (nur dort ist das Test-JAR des Kerns erreichbar). Alle Daten sind erfunden; die Meldungen nennen nur
 * Schluessel und Zahlen.
 */
class DateiStandSiegelTest {

    static final List<String> TICKET_OHNE_PROFIL = List.of(
            "NAME[62,75)0.85:name-rolle",
            "EMAIL[77,106)0.95:email",
            "TELEFON[114,127)0.9:telefon-kontext",
            "PFAD[291,334)0.95:pfad-unc",
            "IP[419,429)0.85:ipv4",
            "PFAD[443,475)0.95:pfad-laufwerk",
            "PFAD[480,504)0.9:pfad-unix",
            "HOST[553,576)0.95:jdbc-host",
            "DBDIENST[582,589)0.95:jdbc-dienst",
            "PASSWORT[673,684)0.95:passwort-kontext",
            "URL[691,744)0.95:url");

    static final List<String> TICKET_BEISPIELPROFIL = List.of(
            "NAME[62,75)0.85:name-rolle",
            "EMAIL[77,106)0.95:email",
            "TELEFON[114,127)0.9:telefon-kontext",
            "ROLLE[170,192)0.8:profil-muster",
            "GRUPPE[204,223)0.95:profil-praefix",
            "PROGRAMM[261,269)0.95:profil-wort",
            "PFAD[291,334)0.95:pfad-unc",
            "KONTO[389,403)0.95:profil-praefix",
            "HOST[408,417)0.8:profil-praefix",
            "IP[419,429)0.85:ipv4",
            "PFAD[443,475)0.95:pfad-laufwerk",
            "PFAD[480,504)0.9:pfad-unix",
            "HOST[509,520)0.8:profil-praefix",
            "HOST[553,576)0.95:jdbc-host",
            "DBDIENST[582,589)0.95:jdbc-dienst",
            "SCHEMA[598,607)0.8:profil-wort",
            "TABELLE[617,631)0.8:profil-muster",
            "KONTO[657,671)0.95:profil-praefix",
            "PASSWORT[673,684)0.95:passwort-kontext",
            "URL[691,744)0.95:url",
            "GRUPPE[761,784)0.95:profil-praefix");

    static final List<String> TICKET_ARVISPRO = List.of(
            "NAME[62,75)0.85:name-rolle",
            "EMAIL[77,106)0.95:email",
            "TELEFON[114,127)0.9:telefon-kontext",
            "PROGRAMM[261,269)0.95:eigener-begriff",
            "PFAD[291,334)0.95:pfad-unc",
            "IP[419,429)0.85:ipv4",
            "PFAD[443,475)0.95:pfad-laufwerk",
            "PFAD[480,504)0.9:pfad-unix",
            "HOST[553,576)0.95:jdbc-host",
            "DBDIENST[582,589)0.95:jdbc-dienst",
            "PASSWORT[673,684)0.95:passwort-kontext",
            "URL[691,744)0.95:url");

    static final String TICKET = "geheimnis/referenz-ticket.txt";

    static final List<String> KORPORA = List.of("begriffe/begriffe-negativkorpus.txt",
            "geheimnis/negativkorpus.txt", "geheimnis/verbindung-stichprobe.txt", "geheimnis/wortliste.txt",
            "name/holdout.txt", "name/negativkorpus.txt", "name/ticketkorpus.txt", "name/wortliste.txt",
            "oracle/negativkorpus.txt", "profil/negativkorpus.txt", "server/negativkorpus.txt",
            "telefon/negativkorpus.txt");

    /** Die eingefrorenen Siegel; Schluessel {@code Datei|Fassung|Modus}, Wert {@code Zahlen|SHA-256}. */
    static final Map<String, String> SIEGEL = SiegelWerte.WERTE;

    private static Map<String, Function<String, List<Finding>>> fassungen() {
        Map<String, Function<String, List<Finding>>> f = new LinkedHashMap<>();
        f.put("standard", DateiTestHilfe.standard());
        f.put("profilA", DateiTestHilfe.mitProfil("profil/profil-a.txt"));
        f.put("profilB", DateiTestHilfe.mitProfil("profil/profil-b.txt"));
        return f;
    }

    private static String summe(List<String> zeilen) {
        return DateiTestHilfe.sha256(String.join("\n", zeilen).getBytes(StandardCharsets.UTF_8));
    }

    /** Berechnet alle Siegel des heutigen Produkts in fester Reihenfolge. */
    static Map<String, String> berechne() {
        Map<String, String> ist = new LinkedHashMap<>();
        Map<String, Function<String, List<Finding>>> fassungen = fassungen();
        String ticket = DateiTestHilfe.kernText(TICKET);
        for (Map.Entry<String, Function<String, List<Finding>>> e : fassungen.entrySet()) {
            // Ticket als ein Text (Plan "Fundlisten") und Zeile fuer Zeile (AK-80)
            List<String> ganz = DateiTestHilfe.beschreibe(e.getValue().apply(ticket));
            ist.put(TICKET + "|" + e.getKey() + "|ganz", ganz.size() + "|" + summe(ganz));
            List<String> zeilen = new ArrayList<>();
            int nr = 0;
            for (String zeile : ticket.split("\n", -1)) {
                for (String b : DateiTestHilfe.beschreibe(e.getValue().apply(zeile))) {
                    zeilen.add(nr + ":" + b);
                }
                nr++;
            }
            ist.put(TICKET + "|" + e.getKey() + "|zeilen", nr + "|" + zeilen.size() + "|" + summe(zeilen));
        }
        ist.put(TICKET + "|arvispro|ganz", TICKET_ARVISPRO.size() + "|"
                + summe(DateiTestHilfe.beschreibe(DateiTestHilfe.mitArvisPro().apply(ticket))));
        for (String korpus : KORPORA) {
            String text = DateiTestHilfe.kernText(korpus);
            List<String> saetze = DateiTestHilfe.saetze(korpus);
            for (Map.Entry<String, Function<String, List<Finding>>> e : fassungen.entrySet()) {
                List<String> beschr = new ArrayList<>();
                for (int i = 0; i < saetze.size(); i++) {
                    for (String b : DateiTestHilfe.beschreibe(e.getValue().apply(saetze.get(i)))) {
                        beschr.add(i + ":" + b);
                    }
                }
                ist.put(korpus + "|" + e.getKey() + "|saetze", saetze.size() + "|" + beschr.size() + "|"
                        + summe(beschr));
                List<String> ganz = DateiTestHilfe.beschreibe(e.getValue().apply(text));
                ist.put(korpus + "|" + e.getKey() + "|ganz", ganz.size() + "|" + summe(ganz));
            }
        }
        return ist;
    }

    @Test
    void ticket_fundlistenSindDieEingefrorenen() {
        Function<String, List<Finding>> standard = DateiTestHilfe.standard();
        String ticket = DateiTestHilfe.kernText(TICKET);
        assertEquals(TICKET_OHNE_PROFIL, DateiTestHilfe.beschreibe(standard.apply(ticket)), "ohne Profil");
        assertEquals(TICKET_BEISPIELPROFIL,
                DateiTestHilfe.beschreibe(DateiTestHilfe.mitProfil("profil/profil-b.txt").apply(ticket)),
                "Beispielprofil (Profil B)");
        assertEquals(TICKET_ARVISPRO, DateiTestHilfe.beschreibe(DateiTestHilfe.mitArvisPro().apply(ticket)),
                "gemerktes ArvisPro");
    }

    @Test
    void korporaUndTicket_siegelSindUnveraendert() {
        Map<String, String> ist = berechne();
        List<String> zeilen = new ArrayList<>();
        ist.forEach((k, v) -> zeilen.add("            \"" + k + "\", \"" + v + "\","));
        DateiTestHilfe.schreibeMessung("stand-siegel-ist.txt", zeilen);
        assertFalse(SIEGEL.isEmpty(), "Siegel stehen");
        assertEquals(SIEGEL.keySet(), ist.keySet(), "Schluessel der Siegel");
        List<String> abweichungen = new ArrayList<>();
        for (Map.Entry<String, String> e : SIEGEL.entrySet()) {
            if (!e.getValue().equals(ist.get(e.getKey()))) {
                abweichungen.add(e.getKey());
            }
        }
        assertEquals(List.of(), abweichungen, "abweichende Siegel (Schluessel)");
    }
}
