package de.skillshield.io.bild;

import de.skillshield.core.model.Finding;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.bild.PruefbildMaler.Farben;
import de.skillshield.io.bild.PruefbildMaler.Format;
import de.skillshield.io.bild.PruefbildMaler.Gezeichnet;
import de.skillshield.io.bild.PruefbildMaler.Parameter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.function.Function;

/**
 * Der Fehlalarm-Korpus der gezeichneten Pruefbilder (datei-import-screenshots T-4, AK-69, AK-70, Plan Kap. 10): 48
 * Bilder in acht Arten (Ticket-Ansicht, Konsole mit Eingabeaufforderung, Fehlermeldungen mit Fehlercodes, Stack-Zeilen,
 * Verwaltungsoberflaeche mit Menues und Tabellen, Protokollzeilen mit Uhrzeiten und Datumsangaben, Versionsnummern und
 * Release-Saetze, Fachbegriffe), hell auf dunkel und dunkel auf hell, Schriftgroessen 9 bis 16, PNG und JPEG. Kein Bild
 * enthaelt einen schuetzenswerten Wert; die Zeilen entstehen aus Vorlagen mit festem Zufallsstart. Jede Zeile wird beim
 * Bauen mit dem Scanner geprueft; eine Zeile mit Fund kommt nicht in den Korpus und wird gezaehlt ({@code verworfen};
 * die Selbstpruefung verlangt 0, damit der Korpus keinen Fehlalarm still ausblendet). Ein Fund im Soll-Text waere ein
 * Fehler des Korpus, nicht des Produkts (Plan Kap. 10). Die Vorlagen enthalten, was bei Fehlalarmen zaehlt: Datums- und
 * Uhrzeitangaben, Versionsnummern, Ticket- und Change-Nummern, Fehlercodes wie {@code 0x80070005} und Fachbegriffe.
 */
final class BildFehlalarmKorpus {

    /** Zahl der Bilder. */
    static final int BILDER = 48;
    /** Zeilen je Bild. */
    private static final int ZEILEN = 16;

    /** Die Namen der acht Arten. */
    static final List<String> ARTEN = List.of("ticket-ansicht", "konsole", "fehlermeldungen", "stack-zeilen",
            "verwaltung", "protokoll", "versionen", "fachbegriffe");

    /**
     * Ein Bild des Korpus.
     *
     * @param nr Nummer ab 1
     * @param name Kennung
     * @param art Art 0 bis 7
     * @param paare die Zeilen ({@code {text, null}} oder {@code {beschriftung, wert}})
     * @param parameter die Zeichenparameter
     * @param verworfen Zahl der beim Bauen aussortierten Kandidaten
     */
    record FehlalarmBild(int nr, String name, int art, List<String[]> paare, Parameter parameter, int verworfen) {

        /** Der Soll-Text: eine Zeile je Zeile des Bildes. */
        List<String> zeilen() {
            return soll(paare);
        }

        /** Zahl der Woerter im Soll-Text. */
        int woerter() {
            int n = 0;
            for (String z : zeilen()) {
                n += z.isBlank() ? 0 : z.strip().split("\\s+").length;
            }
            return n;
        }

        /** Zeichnet das Bild. */
        Gezeichnet zeichne() {
            return PruefbildMaler.zeichneTabelle(paare, parameter);
        }
    }

    private BildFehlalarmKorpus() { }

    /** Der Soll-Text zu den Zeilen: Beschriftung und Wert mit einem Leerzeichen, sonst der Text. */
    static List<String> soll(List<String[]> paare) {
        List<String> l = new ArrayList<>();
        for (String[] p : paare) {
            l.add(p[1] == null ? p[0] : p[0] + " " + p[1]);
        }
        return l;
    }

    private static int n(Random r, int von, int bis) {
        return von + r.nextInt(bis - von + 1);
    }

    private static String f(String muster, Object... args) {
        return String.format(Locale.ROOT, muster, args);
    }

    private static final List<String> STATUS = List.of("Offen", "Geschlossen", "In Arbeit", "Wartet", "Gelöst");
    private static final List<String> THEMEN = List.of("Export hängt", "Berechtigungsfehler", "Druck verzögert",
            "Dienst neu gestartet", "Zeitüberschreitung", "Abrechnungsexport", "Update eingespielt",
            "Schnittstelle gestört");
    private static final List<String> DIENSTE = List.of("Druckdienst", "Exportdienst", "Nachtlauf", "Berichtsdienst",
            "Schnittstelle", "Warteschlange", "Archivdienst", "Importdienst");
    private static final List<String> CODES = List.of("0x80070005", "0x800705B4", "0x80004005", "0x8007000E",
            "0xC0000005", "0x80070057");

    private static String datum(Random r) {
        return f("%02d.%02d.2026", n(r, 1, 28), n(r, 1, 12));
    }

    private static String zeit(Random r) {
        return f("%02d:%02d:%02d", n(r, 0, 23), n(r, 0, 59), n(r, 0, 59));
    }

    /** Die Zeile Nummer {@code i} einer Art; {@code {text, null}} oder {@code {beschriftung, wert}}. */
    static String[] paar(int art, Random r, int i) {
        return switch (art) {
            case 0 -> ticket(r, i);
            case 1 -> new String[] {konsole(r, i), null};
            case 2 -> new String[] {fehler(r, i), null};
            case 3 -> new String[] {stack(r, i), null};
            case 4 -> verwaltung(r, i);
            case 5 -> new String[] {protokoll(r, i), null};
            case 6 -> new String[] {satz(r, i), null};
            default -> new String[] {fach(r, i), null};
        };
    }

    private static final List<String[]> NEUTRAL_TABELLE = List.of(new String[] {"Bereich:", "Anwendungen"},
            new String[] {"Kategorie:", "Berechtigungsfehler"}, new String[] {"Betrifft:", "Abrechnungsexport"},
            new String[] {"Lösung:", "Dienst neu gestartet"}, new String[] {"Status:", "In Arbeit"},
            new String[] {"Dringlichkeit:", "Hoch"});

    private static final List<String> NEUTRAL_KONSOLE = List.of("$ exit", "Dienst neu gestartet", "$ df -h",
            "$ java -version", "$ clear", "Vorgang abgeschlossen.");

    private static final List<String> NEUTRAL_TEXT = List.of("Der Abrechnungsexport läuft über die Warteschlange.",
            "Das Rollenkonzept regelt den Zugriff; Einzelrechte werden nicht vergeben.",
            "Die Datensicherung läuft nachts und wird im Wiki dokumentiert.",
            "Dienst neu gestartet, danach lief der Nachtlauf wieder durch.",
            "Im Anschluss wurde der Zwischenspeicher geleert und die Anwendung neu gestartet.",
            "Bitte vor dem Neustart alle offenen Vorgänge speichern.");

    /**
     * Eine Zeile ohne Ziffer, die nach einer Marke steht: Die Erkenner der KV-Nummern lesen ihr Kontextwort ueber einen
     * Zeilenumbruch hinweg, eine Ziffernfolge in der naechsten Zeile wuerde sonst zum Fund. Art 0 Tabelle, 1 Konsole,
     * sonst Fliesstext.
     */
    static String[] neutral(int art, int i) {
        return switch (art) {
            case 0 -> NEUTRAL_TABELLE.get(Math.floorMod(i, NEUTRAL_TABELLE.size())).clone();
            case 1 -> new String[] {NEUTRAL_KONSOLE.get(Math.floorMod(i, NEUTRAL_KONSOLE.size())), null};
            default -> new String[] {NEUTRAL_TEXT.get(Math.floorMod(i, NEUTRAL_TEXT.size())), null};
        };
    }

    private static String[] ticket(Random r, int i) {
        return switch (i % 14) {
            case 0 -> new String[] {"Ticket:", "#" + n(r, 40000, 49999)};
            case 1 -> new String[] {"Titel:", THEMEN.get(r.nextInt(THEMEN.size()))};
            case 2 -> new String[] {"Status:", STATUS.get(r.nextInt(STATUS.size()))};
            case 3 -> new String[] {"Priorität:", String.valueOf(n(r, 1, 4))};
            case 4 -> new String[] {"Kategorie:", "Berechtigungsfehler"};
            case 5 -> new String[] {"Bereich:", "Anwendungen"};
            case 6 -> new String[] {"Erstellt:", datum(r) + " " + zeit(r).substring(0, 5)};
            case 7 -> new String[] {"Geändert:", datum(r) + " " + zeit(r).substring(0, 5)};
            case 8 -> new String[] {"Version:", f("%d.%d", n(r, 1, 9), n(r, 0, 9))};
            case 9 -> new String[] {"Change:", f("CHG%07d", n(r, 10000, 90000))};
            case 10 -> new String[] {"Betrifft:", "Abrechnungsexport"};
            case 11 -> new String[] {"Auswirkung:", f("%d Arbeitsplätze", n(r, 2, 40))};
            case 12 -> new String[] {"Frist:", datum(r)};
            default -> new String[] {"Lösung:", "Dienst neu gestartet"};
        };
    }

    private static String konsole(Random r, int i) {
        return switch (i % 14) {
            case 0 -> "$ systemctl status " + DIENSTE.get(r.nextInt(DIENSTE.size())).toLowerCase(Locale.ROOT);
            case 1 -> "Active: active (running) seit " + datum(r) + " " + zeit(r);
            case 2 -> f("Tasks: %d, Memory: %d.%dM", n(r, 5, 60), n(r, 100, 900), n(r, 0, 9));
            case 3 -> "$ tail -n 20 batch.log";
            case 4 -> f("%s INFO Export gestartet (Lauf %d)", zeit(r), n(r, 1, 99));
            case 5 -> f("%s WARN Zeitüberschreitung beim Schreiben (Wiederholung %d von 3)", zeit(r), n(r, 1, 3));
            case 6 -> "$ df -h";
            case 7 -> f("Belegt: %d%%, frei: %d GB", n(r, 10, 95), n(r, 2, 400));
            case 8 -> "$ java -version";
            case 9 -> f("Laufzeitumgebung Version %d.%d.%d", n(r, 17, 21), n(r, 0, 9), n(r, 0, 20));
            case 10 -> "Dienst neu gestartet";
            case 11 -> f("%s INFO Export beendet nach %d Sekunden", zeit(r), n(r, 5, 300));
            case 12 -> "$ exit";
            default -> f("Prozess beendet mit Exit-Code %d", n(r, 0, 3));
        };
    }

    private static String fehler(Random r, int i) {
        String code = CODES.get(r.nextInt(CODES.size()));
        return switch (i % 12) {
            case 0 -> "Fehler " + code + ": Zugriff verweigert";
            case 1 -> "Access is denied (" + code + ")";
            case 2 -> f("Fehler %d: Der Dienst reagierte nicht rechtzeitig", n(r, 1000, 1999));
            case 3 -> f("Ereignis %d: Der Dienst wurde unerwartet beendet", n(r, 7000, 7099));
            case 4 -> f("Exit-Code %d: Export abgebrochen", n(r, 1, 9));
            case 5 -> f("HTTP %d: Dienst vorübergehend nicht verfügbar", n(r, 500, 504));
            case 6 -> f("ORA-%05d: Der Verbindungsbezeichner konnte nicht aufgelöst werden", n(r, 12000, 12999));
            case 7 -> f("Zeitüberschreitung nach %d Sekunden (%s)", n(r, 5, 120), code);
            case 8 -> f("SQLSTATE 08001: Verbindung nicht möglich (Versuch %d von 3)", n(r, 1, 3));
            case 9 -> "The service did not respond in a timely fashion (" + code + ")";
            case 10 -> f("Warnung: Die Warteschlange enthält %d offene Nachrichten", n(r, 2, 400));
            default -> "Operation failed with error " + code + ": not enough memory";
        };
    }

    private static String stack(Random r, int i) {
        return switch (i % 10) {
            case 0 -> "Traceback (most recent call last):";
            case 1 -> f("  File \"export.py\", line %d, in lauf", n(r, 10, 400));
            case 2 -> f("  File \"schnittstelle.py\", line %d, in senden", n(r, 10, 400));
            case 3 -> "ValueError: ungültiger Wert für den Parameter Menge";
            case 4 -> f("  at de.beispiel.export.ExportDienst.lauf(ExportDienst.java:%d)", n(r, 10, 400));
            case 5 -> f("  at org.beispiel.queue.Warteschlange.abarbeiten(Warteschlange.java:%d)", n(r, 10, 400));
            case 6 -> f("  at java.base/java.util.ArrayList.get(ArrayList.java:%d)", n(r, 10, 600));
            case 7 -> "Caused by: java.io.IOException: Zugriff verweigert";
            case 8 -> f("  ... %d weitere", n(r, 2, 40));
            default -> "Exception in thread \"main\" java.lang.IllegalStateException: Wert fehlt";
        };
    }

    private static String[] verwaltung(Random r, int i) {
        return switch (i % 12) {
            case 0 -> new String[] {"Datei   Bearbeiten   Ansicht   Extras   Hilfe", null};
            case 1 -> new String[] {"Benutzer   Rollen   Gruppen   Dienste   Protokoll", null};
            case 2, 3, 4, 5 -> new String[] {DIENSTE.get(r.nextInt(DIENSTE.size())),
                STATUS.get(r.nextInt(STATUS.size())) + " " + f("Version %d.%d", n(r, 1, 9), n(r, 0, 9))};
            case 6 -> new String[] {"Speichern   Abbrechen   Übernehmen", null};
            case 7 -> new String[] {f("Seite %d von %d", n(r, 1, 5), n(r, 5, 12)), null};
            case 8 -> new String[] {f("Einträge %d bis %d von %d", 1, 25, n(r, 26, 400)), null};
            case 9 -> new String[] {"Einstellungen > Allgemein > Sprache:", "Deutsch"};
            case 10 -> new String[] {"Letzte Änderung:", datum(r) + " " + zeit(r).substring(0, 5)};
            default -> new String[] {"Anzahl aktiver Dienste:", String.valueOf(n(r, 3, 40))};
        };
    }

    private static String protokoll(Random r, int i) {
        return switch (i % 10) {
            case 0 -> f("2026-%02d-%02d %s INFO Lauf gestartet (Ticket #%d)", n(r, 1, 12), n(r, 1, 28), zeit(r),
                    n(r, 40000, 49999));
            case 1 -> f("2026-%02d-%02d %s INFO Dienst neu gestartet", n(r, 1, 12), n(r, 1, 28), zeit(r));
            case 2 -> f("%s %s Zeitüberschreitung bei Schritt %d", datum(r), zeit(r), n(r, 1, 9));
            case 3 -> f("%s,%03d WARN Wiederholung %d von 3", zeit(r), n(r, 0, 999), n(r, 1, 3));
            case 4 -> f("Lauf %d beendet nach %d Minuten und %d Sekunden", n(r, 1, 99), n(r, 1, 59), n(r, 1, 59));
            case 5 -> f("%s INFO Change CHG%07d eingespielt", zeit(r), n(r, 10000, 90000));
            case 6 -> f("%s ERROR Berechtigungsfehler (%s)", zeit(r), CODES.get(r.nextInt(CODES.size())));
            case 7 -> f("%s DEBUG %d Datensätze verarbeitet", zeit(r), n(r, 10, 9000));
            case 8 -> f("%s INFO Sicherung abgeschlossen, Größe %d MB", zeit(r), n(r, 2, 900));
            default -> f("Wartungsfenster %s von 06:00 bis 08:00 Uhr", datum(r));
        };
    }

    private static final List<Function<Random, String>> SAETZE = List.of(
            r -> f("Der Export nach Q%d wurde ohne Fehler abgeschlossen.", n(r, 1, 4)),
            r -> f("Beim Abrechnungsexport trat ein Berechtigungsfehler auf, der mit Version %d.%d behoben wurde.",
                    n(r, 2, 9), n(r, 0, 9)),
            r -> "Dienst neu gestartet, danach lief der Nachtlauf wieder durch.",
            r -> f("Siehe Change CHG%07d und Ticket #%d.", n(r, 10000, 90000), n(r, 40000, 49999)),
            r -> f("Die Änderung wurde am %s um %s Uhr eingespielt.", datum(r), zeit(r).substring(0, 5)),
            r -> f("Release %d.%d.%d enthält Korrekturen für den Druckdienst.", n(r, 1, 9), n(r, 0, 9), n(r, 0, 9)),
            r -> f("Die Wiederherstellung dauerte %d Minuten und %d Sekunden.", n(r, 1, 59), n(r, 1, 59)),
            r -> f("Der Dienst wurde von Version %d.%d auf Version %d.%d aktualisiert.", n(r, 1, 4), n(r, 0, 9),
                    n(r, 5, 9), n(r, 0, 9)),
            r -> "Für die Verbindung wird jdbc:oracle:thin:@ als Präfix der Verbindungszeichenfolge genannt.",
            r -> "Der Standardport :1521 bleibt unverändert.",
            r -> f("Die Sicherung läuft jede Nacht und wird nach %d Tagen gelöscht.", n(r, 7, 30)),
            r -> f("Ticket #%d wurde geschlossen, da das Problem nicht mehr auftrat.", n(r, 40000, 49999)),
            r -> "Der Abrechnungsexport läuft über die Warteschlange und wird stündlich abgearbeitet.",
            r -> f("Zwischen %02d:%02d und %02d:%02d Uhr war die Anwendung nicht erreichbar.", n(r, 0, 11),
                    n(r, 0, 59), n(r, 12, 23), n(r, 0, 59)),
            r -> f("Die Störung betraf %d Arbeitsplätze und wurde nach %d Minuten behoben.", n(r, 2, 40),
                    n(r, 5, 55)),
            r -> "Im Anschluss wurde der Zwischenspeicher geleert und die Anwendung neu gestartet.",
            r -> "Zur Kontrolle wurde der Export erneut angestoßen; das Ergebnis war unauffällig.",
            r -> f("Die Größe der Ausgabedatei liegt bei etwa %d MB.", n(r, 2, 900)),
            r -> f("Version %d.%d.%d ist ab dem %s freigegeben.", n(r, 1, 9), n(r, 0, 9), n(r, 0, 9), datum(r)),
            r -> "Das Zertifikat läuft im Januar 2027 ab und wird rechtzeitig erneuert.",
            r -> "Bitte vor dem Neustart alle offenen Vorgänge speichern.",
            r -> f("Änderungsnummer CHG%07d, Priorität %d, Status geschlossen.", n(r, 10000, 90000), n(r, 1, 4)),
            r -> f("Schritt %d: Dienst beenden. Schritt %d: Datei sichern. Schritt %d: Dienst starten.", 1, 2, 3));

    private static String satz(Random r, int i) {
        return SAETZE.get((i + r.nextInt(3)) % SAETZE.size()).apply(r);
    }

    private static final List<String> BEGRIFFE = List.of("Mandant", "Stammdaten", "Schnittstelle", "Protokoll",
            "Warteschlange", "Berechtigungsfehler", "Abrechnungsexport", "Wartungsfenster", "Zwischenspeicher",
            "Verbindungszeichenfolge", "Datensicherung", "Rollenkonzept");

    private static String fach(Random r, int i) {
        return switch (i % 14) {
            case 6 -> "Ticket #48213 wurde mit dem Titel Berechtigungsfehler Abrechnungsexport angelegt.";
            case 7 -> "Seit dem Update auf Version 4.2 läuft der Export wieder.";
            case 8 -> "Siehe auch Change CHG0012345 und die Doku.";
            case 9 -> "Benutzer, Rolle, AD-Gruppe, Schema, Tabelle und Verbindung sind Beschriftungen.";
            case 10 -> "Temporäres Passwort für";
            case 11 -> "Lösung: Dienst neu gestartet.";
            case 12 -> "Verbindung über jdbc:oracle:thin:@ auf Port :1521.";
            case 13 -> "Die Doku und die Lösung stehen im Wiki, ein Update folgt.";
            case 0 -> "Fachbegriffe wie " + BEGRIFFE.get(r.nextInt(BEGRIFFE.size())) + ", "
                    + BEGRIFFE.get(r.nextInt(BEGRIFFE.size())) + " und " + BEGRIFFE.get(r.nextInt(BEGRIFFE.size()))
                    + " bleiben unverändert.";
            case 1 -> "Der Abrechnungsexport läuft über die Warteschlange.";
            case 2 -> "Das Rollenkonzept regelt den Zugriff; Einzelrechte werden nicht vergeben.";
            case 3 -> "Die Datensicherung läuft nachts und wird im Wiki dokumentiert.";
            case 4 -> "Zuständig ist das Team Betrieb, Vertretung übernimmt das Team Anwendungen.";
            default -> "Straße, Größe, Übersicht, Weiß, Fußzeile und Schlüssel sind Beispielwörter.";
        };
    }

    /** Die Zeichenparameter des Bildes {@code nr}: Groesse 9 bis 16, Farben, Format und Schrift im Wechsel. */
    static Parameter parameter(int nr, int art) {
        int groesse = 9 + (nr * 3) % 8;
        Farben farben = nr % 2 == 0 ? Farben.DUNKEL_AUF_HELL : Farben.HELL_AUF_DUNKEL;
        Format format = nr % 3 == 2 ? Format.JPEG75 : Format.PNG;
        String schrift = art == 1 || art == 3 || art == 5 ? "Monospaced" : "Dialog";
        return Parameter.von(schrift, groesse, farben, format);
    }

    /** Alle Bilder in fester Reihenfolge. */
    static List<FehlalarmBild> alle() {
        Function<String, List<Finding>> scanner = DateiTestHilfe.standard();
        List<FehlalarmBild> l = new ArrayList<>();
        for (int nr = 1; nr <= BILDER; nr++) {
            int art = (nr - 1) % 8;
            Random r = new Random(20261215L * 17 + nr);
            List<String[]> paare = new ArrayList<>();
            int verworfen = 0;
            int i = r.nextInt(5);
            while (paare.size() < ZEILEN) {
                String[] p = paar(art, r, i++);
                String soll = p[1] == null ? p[0] : p[0] + " " + p[1];
                if (!scanner.apply(soll).isEmpty()) {
                    verworfen++;
                    continue;
                }
                paare.add(p);
            }
            l.add(new FehlalarmBild(nr, String.format(Locale.ROOT, "fehlalarm-%02d-%s", nr, ARTEN.get(art)), art,
                    paare, parameter(nr, art), verworfen));
        }
        return l;
    }
}
