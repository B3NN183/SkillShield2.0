package de.skillshield.io.pdf;

import de.skillshield.core.model.Finding;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.pdf.PdfBaukasten.Schrift;
import de.skillshield.io.pdf.PdfBaukasten.Seite;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.function.Function;

/**
 * Der Fehlalarm-Korpus fuer AK-60 (datei-import-pdf T-2): 32 synthetische Pruef-PDFs, zusammen mehr als 120 Seiten,
 * in acht Arten (Ticket-Export, Betriebshandbuch, Aenderungsprotokoll, Tabellen, Ligaturen und Sonderleerzeichen,
 * mehrere Schriften, Fachbegriffe, Kopf- und Fusszeilen) mit Datumsangaben, Versionsnummern, Ticket- und
 * Change-Nummern, Fachbegriffen, Umlauten, Ligaturen, geschuetzten Leerzeichen und "Seite 3 von 12". Keine Datei
 * enthaelt einen schuetzenswerten Wert. Die Zeilen entstehen aus Vorlagen mit festem Zufallsstart; jede Zeile wird
 * beim Bauen mit dem Scanner geprueft, eine Zeile mit Fund kommt nicht in den Korpus und wird gezaehlt
 * ({@link Pdf#verworfen}; der Test verlangt 0, damit der Korpus keinen Fehlalarm still ausblendet): ein Fund hier ist
 * ein Fehler des Korpus, nicht des Produkts (Plan Kap. 10). Kopf- und Fusszeilen werden nicht aussortiert, sondern
 * vom Test auf 0 Funde geprueft. Der Test {@code PdfBaukastenSelbstpruefungTest} prueft den von
 * PDFBox gelesenen Text der fertigen Dateien noch einmal mit dem Scanner (0 Funde).
 */
final class PdfFehlalarmKorpus {

    /** Zahl der Dateien. */
    static final int DATEIEN = 32;
    /** Zeilen je Seite im Textteil. */
    private static final int ZEILEN = 28;

    /**
     * Eine Datei des Korpus.
     *
     * @param name Kennung
     * @param art Art (0 bis 7)
     * @param bytes die Datei
     * @param seiten Zahl der Seiten
     * @param erwartet der bereinigte Text, den ein Leser liefern muss (Seiten durch eine Leerzeile getrennt)
     * @param verworfen Zahl der beim Bauen aussortierten Kandidaten (mit Fund des Scanners)
     * @param verworfeneVorlagen die Nummern der Vorlagen, aus denen aussortierte Kandidaten stammten
     */
    record Pdf(String name, int art, byte[] bytes, int seiten, String erwartet, int verworfen,
            List<Integer> verworfeneVorlagen) { }

    private record Zeile(String[] zellen, int stil, String anzeige) {
        String erwartet() {
            return String.join(" ", zellen);
        }
    }

    private PdfFehlalarmKorpus() { }

    private static int n(Random r, int von, int bis) {
        return von + r.nextInt(bis - von + 1);
    }

    private static String f(String muster, Object... args) {
        return String.format(Locale.ROOT, muster, args);
    }

    /** Die Vorlagen fuer Saetze (ohne personenbezogene Werte, Namen, Adressen, Konten). */
    private static final List<Function<Random, String>> SAETZE = List.of(
            r -> f("Der Export nach Q%d wurde ohne Fehler abgeschlossen.", n(r, 1, 4)),
            r -> f("Beim Abrechnungsexport trat ein Berechtigungsfehler auf, der mit Version %d.%d behoben wurde.",
                    n(r, 2, 9), n(r, 0, 9)),
            r -> "Dienst neu gestartet, danach lief der Nachtlauf wieder durch.",
            r -> f("Siehe Change CHG%07d und Ticket #%d.", n(r, 10000, 90000), n(r, 40000, 49999)),
            r -> f("Die Änderung wurde am %02d.%02d.2026 um %02d:%02d Uhr eingespielt.", n(r, 1, 28),
                    n(r, 1, 12), n(r, 0, 23), n(r, 0, 59)),
            r -> f("Release %d.%d.%d enthält Korrekturen für den Druckdienst.", n(r, 1, 9), n(r, 0, 9),
                    n(r, 0, 9)),
            r -> f("Die Wiederherstellung dauerte %d Minuten und %d Sekunden.", n(r, 1, 59), n(r, 1, 59)),
            r -> f("Wartungsfenster: Samstag, %02d.%02d.2026, von 06:00 bis 08:00 Uhr.", n(r, 1, 28), n(r, 1, 12)),
            r -> f("Der Dienst wurde von Version %d.%d auf Version %d.%d aktualisiert.", n(r, 1, 4), n(r, 0, 9),
                    n(r, 5, 9), n(r, 0, 9)),
            r -> "Für die Verbindung wird jdbc:oracle:thin:@ als Präfix der Verbindungszeichenfolge genannt.",
            r -> "Der Standardport :1521 bleibt unverändert.",
            r -> f("Die Sicherung läuft jede Nacht und wird nach %d Tagen gelöscht.", n(r, 7, 30)),
            r -> f("Ticket #%d wurde geschlossen, da das Problem nicht mehr auftrat.", n(r, 40000, 49999)),
            r -> "Der Abrechnungsexport läuft über die Warteschlange und wird stündlich abgearbeitet.",
            r -> "Fachbegriffe wie Mandant, Stammdaten, Schnittstelle und Protokoll bleiben unverändert.",
            r -> "Für die Auswertung stehen drei Berichte zur Verfügung: Tagesbericht, Wochenbericht und "
                    + "Monatsbericht.",
            r -> f("Zwischen %02d:%02d und %02d:%02d Uhr war die Anwendung nicht erreichbar.", n(r, 0, 11),
                    n(r, 0, 59), n(r, 12, 23), n(r, 0, 59)),
            r -> f("Die Störung betraf %d Arbeitsplätze und wurde nach %d Minuten behoben.", n(r, 2, 40),
                    n(r, 5, 55)),
            r -> "Im Anschluss wurde der Zwischenspeicher geleert und die Anwendung neu gestartet.",
            r -> "Zur Kontrolle wurde der Export erneut angestoßen; das Ergebnis war unauffällig.",
            r -> f("Die Größe der Ausgabedatei liegt bei etwa %d MB.", n(r, 2, 900)),
            r -> f("Version %d.%d.%d ist ab dem %02d.%02d.2026 freigegeben.", n(r, 1, 9), n(r, 0, 9), n(r, 0, 9),
                    n(r, 1, 28), n(r, 1, 12)),
            r -> "Das Zertifikat läuft im Januar 2027 ab und wird rechtzeitig erneuert.",
            r -> "Die Konfiguration wurde dokumentiert und im Wiki abgelegt.",
            r -> "Bitte vor dem Neustart alle offenen Vorgänge speichern.",
            r -> "Der Zugriff erfolgt über das Rollenkonzept; Einzelrechte werden nicht vergeben.",
            r -> f("Die Lastspitzen treten montags zwischen %02d:00 und %02d:00 Uhr auf.", n(r, 6, 9), n(r, 10, 12)),
            r -> f("Schritt %d: Dienst beenden. Schritt %d: Datei sichern. Schritt %d: Dienst starten.", 1, 2, 3),
            r -> f("Fehlermeldung: Zeitüberschreitung beim Schreiben der Exportdatei (Wiederholung %d von 3).",
                    n(r, 1, 3)),
            r -> f("Änderungsnummer CHG%07d, Priorität %d, Status geschlossen.", n(r, 10000, 90000),
                    n(r, 1, 4)),
            r -> "Straße, Größe, Übersicht, Weiß, Fußzeile, Schlüssel und "
                    + "Prüfsumme sind Beispielwörter mit Umlauten.",
            r -> "Die Anwendung unterstützt mehrere Schriftarten und Sonderzeichen wie €, ä, "
                    + "ö, ü und ß.",
            r -> f("Zahlen und Einheiten: %d,%d GB, %d %%, %d ms.", n(r, 1, 9), n(r, 0, 9), n(r, 1, 99), n(r, 10, 990)),
            r -> "Das Dokument wird halbjährlich überprüft und bei Bedarf angepasst.",
            r -> "Zuständig ist das Team Betrieb, Vertretung übernimmt das Team Anwendungen.",
            r -> "Alle Zeiten verstehen sich als Ortszeit.",
            r -> f("Die Datenbank wurde am %02d.%02d.2026 reorganisiert; die Laufzeit blieb unverändert.",
                    n(r, 1, 28), n(r, 1, 12)),
            r -> "Offene Punkte: Testen der Wiederherstellung, Aktualisieren der Betriebsdokumentation.",
            r -> "Die Bereitstellung erfolgt in drei Stufen: Test, Abnahme, Produktion.",
            r -> f("Eine Rücknahme der Änderung ist innerhalb von %d Stunden möglich.", n(r, 1, 48)),
            r -> f("Die Protokolle werden %d Tage aufbewahrt.", n(r, 7, 90)),
            r -> "Hinweis: Nach dem Update ist eine einmalige Anmeldung erforderlich.",
            r -> "Das flüssige Verfahren, die Auffassung und der Briefkästenfilter sind Ligaturwörter.");

    private static final String[] STATUS = {"Offen", "Geschlossen", "In Arbeit", "Wartet", "Gelöst"};
    private static final String[] DIENSTE = {"Druckdienst", "Exportdienst", "Nachtlauf", "Berichtsdienst",
        "Schnittstelle", "Warteschlange", "Archivdienst", "Importdienst"};
    private static final String[] THEMEN = {"Export hängt", "Berechtigungsfehler", "Druck verzögert",
        "Dienst neu gestartet", "Zeitüberschreitung", "Abrechnungsexport", "Update eingespielt",
        "Schnittstelle gestört"};

    private static String[] tabellenZeile(int art, Random r) {
        return switch (art) {
            case 0 -> new String[] {"#" + n(r, 40000, 49999), THEMEN[r.nextInt(THEMEN.length)],
                STATUS[r.nextInt(STATUS.length)], f("Version %d.%d", n(r, 1, 9), n(r, 0, 9))};
            case 2 -> new String[] {f("CHG%07d", n(r, 10000, 90000)), f("%02d.%02d.2026", n(r, 1, 28), n(r, 1, 12)),
                f("Version %d.%d.%d", n(r, 1, 9), n(r, 0, 9), n(r, 0, 9)), STATUS[r.nextInt(STATUS.length)]};
            default -> new String[] {DIENSTE[r.nextInt(DIENSTE.length)], STATUS[r.nextInt(STATUS.length)],
                f("Version %d.%d", n(r, 1, 9), n(r, 0, 9)), f("%d Minuten", n(r, 1, 59))};
        };
    }

    /** Alle 32 Dateien in fester Reihenfolge. */
    static List<Pdf> alle() {
        Function<String, List<Finding>> scanner = DateiTestHilfe.standard();
        List<Pdf> l = new ArrayList<>();
        for (int d = 0; d < DATEIEN; d++) {
            l.add(baue(d, scanner));
        }
        return l;
    }

    private static Pdf baue(int d, Function<String, List<Finding>> scanner) {
        int art = d % 8;
        Random r = new Random(20261214L * 31 + d);
        int seiten = 4 + (d < 8 ? 1 : 0);
        PdfBaukasten k = PdfBaukasten.neu().flate(d % 2 == 0).xrefStrom(d % 5 == 4);
        String courier = k.schrift("Courier");
        List<String> seitenTexte = new ArrayList<>();
        int verworfen = 0;
        List<Integer> vorlagen = new ArrayList<>();
        int satzNr = d * 7;
        for (int s = 1; s <= seiten; s++) {
            Seite seite = k.seite();
            List<String> texte = new ArrayList<>();
            String kopf = "Betriebshandbuch Beispiel, Kapitel " + (d % 9 + 1);
            String fuss = "Seite " + s + " von " + seiten;
            seite.zeile(50, 820, 9, kopf);
            texte.add(kopf);
            double y = 780;
            for (int z = 0; z < ZEILEN; z++) {
                Zeile zeile;
                boolean tabelle = art == 3 || art == 0 && z % 5 < 3 || art == 2 && z % 2 == 0;
                if (tabelle) {
                    String[] zellen = tabellenZeile(art, r);
                    zeile = new Zeile(zellen, 0, String.join(" ", zellen));
                    if (!scanner.apply(zeile.erwartet()).isEmpty()) {
                        verworfen++;
                        continue;
                    }
                } else {
                    int vorlage = satzNr++ % SAETZE.size();
                    String satz = SAETZE.get(vorlage).apply(r);
                    if (art == 6) {
                        satz = DIENSTE[r.nextInt(DIENSTE.length)] + ": " + THEMEN[r.nextInt(THEMEN.length)] + ", "
                                + STATUS[r.nextInt(STATUS.length)] + ".";
                    }
                    if (!scanner.apply(satz).isEmpty()) {
                        verworfen++;
                        vorlagen.add(vorlage);
                        continue;
                    }
                    String anzeige = art == 4 ? PdfKorpusSaetze.stoerFassung(satz, z + s) : satz;
                    int stil = art == 5 ? z % 3 : 0;
                    zeile = new Zeile(new String[] {satz}, stil, anzeige);
                }
                schreibe(seite, zeile, y, courier);
                texte.add(zeile.erwartet());
                y -= 16;
            }
            seite.zeile(50, 20, 9, fuss);
            texte.add(fuss);
            seitenTexte.add(String.join("\n", texte));
        }
        return new Pdf(String.format(Locale.ROOT, "fehlalarm-%02d-art%d", d + 1, art), art, k.bytes(), seiten,
                String.join("\n\n", seitenTexte), verworfen, vorlagen);
    }

    private static void schreibe(Seite seite, Zeile z, double y, String courier) {
        if (z.zellen().length > 1) {
            for (int i = 0; i < z.zellen().length; i++) {
                seite.zeile(50 + i * 150, y, 9, z.zellen()[i]);
            }
        } else if (z.stil() == 1) {
            seite.zeile(50, y, 10, z.anzeige(), Schrift.TYPE0);
        } else if (z.stil() == 2) {
            seite.roh(PdfBaukasten.bt(courier, 10, 50, y, PdfBaukasten.lit(z.anzeige())));
        } else {
            seite.zeile(50, y, 10, z.anzeige());
        }
    }
}
