package de.skillshield.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Negativ-Generator des Features profil-grundlage (Plan Kapitel 7.2, T-2; Anforderung AK-42): 100 000 Saetze mit
 * festem Seed, in denen mit Profil B ({@code profil-b.txt}) kein Eintrag treffen darf. Neun Kategorien, reihum
 * gleichmaessig verteilt: Fachbegriffe, Versionsnummern, Datumsangaben, Ticket- und Aenderungsnummern, Kontextwoerter
 * ohne Fund und vier Arten maschineller Fast-Treffer. Jeder Fast-Treffer entsteht aus einem passenden Wort durch
 * genau eine Aenderung, die den Treffer ausschliesst: Zeichen davor oder dahinter, andere Schreibweise bei
 * {@code genau} und {@code gross}, Praefix ohne Rest, falscher Trenner, fehlendes oder verschobenes Kontextwort,
 * leerer Mittelteil, abgeschnittene oder ausgetauschte Endung (Profil B hat kein {@code #}). {@link Lauf#basen()}
 * enthaelt zu jedem Fast-Treffer den Satz mit dem unveraenderten, passenden Wort (Gegenbeleg: dieser Satz trifft);
 * fuer die uebrigen Kategorien ist der Eintrag leer.
 *
 * <p>Der Generator ist deterministisch (fester Seed {@link #SEED}, {@link java.util.Random}). Die Saetze enthalten
 * keine Echtdaten. Ab Abnahme von T-2 ist die Klasse samt Seed eingefroren (Plan, Kapitel 6.3).
 */
final class ProfilNegativGenerator {

    static final long SEED = 20261130L;
    static final int ANZAHL = 100_000;

    static final String FACHBEGRIFF = "FACHBEGRIFF";
    static final String VERSION = "VERSION";
    static final String DATUM = "DATUM";
    static final String NUMMER = "NUMMER";
    static final String KONTEXT = "KONTEXT";
    static final String FAST_WORT = "FAST_WORT";
    static final String FAST_PRAEFIX = "FAST_PRAEFIX";
    static final String FAST_MUSTER = "FAST_MUSTER";
    static final String FAST_KONTEXT = "FAST_KONTEXT";

    /** Die Kategorien in der Reihenfolge der Verteilung (Index = laufende Nummer modulo 9). */
    static final List<String> KATEGORIEN = List.of(FACHBEGRIFF, VERSION, DATUM, NUMMER, KONTEXT, FAST_WORT,
            FAST_PRAEFIX, FAST_MUSTER, FAST_KONTEXT);

    /**
     * Ergebnis eines Laufs.
     *
     * @param texte       die Saetze
     * @param basen       zu jedem Satz der Fast-Treffer der Satz mit dem unveraenderten Wort, sonst ein leerer Text
     * @param jeKategorie Zahl der Saetze je Kategorie in der Reihenfolge von {@link #KATEGORIEN}
     */
    record Lauf(List<String> texte, List<String> basen, int[] jeKategorie) {
    }

    private static final List<String> RAHMEN = List.of(
            "Im Ticket steht: %s", "Bitte pruefe %s noch einmal.", "Nach dem Neustart wurde %s gemeldet.",
            "Laut Wiki gilt: %s.", "Der Fehler betrifft %s im Testsystem.", "Siehe auch %s in der Doku.",
            "Das Team nennt %s als Ursache.", "Zeile eins\n%s\nZeile drei", "(%s)", "%s",
            "Hinweis:\t%s", "Der Dienst meldet %s.", "Die Anfrage enthielt %s zweimal.",
            "Im Protokoll fehlt jeder Bezug auf %s.", "Rueckfrage zum Thema %s an den Fachbereich.",
            "Wir haben %s im Monitoring beobachtet, danach den Dienst neu gestartet.",
            "Betreff: %s", "Die Aenderung betrifft ausdruecklich %s und sonst nichts.",
            "Gemeldet von der Hotline: %s.", "Zusammenfassung - %s - Ende.",
            "Der Kollege fragt nach %s, dann nach Hilfe.",
            "In der Doku steht zu %s ein langer Absatz.", "Vermerk: %s", "Unter %s liegt die Beschreibung.");

    private static final List<String> BEGRIFFE = List.of("TLS-1.2", "UTF-8", "SHA-256", "Windows-10", "ISO-27001",
            "Server-2019", "AES-256", "COVID-19", "RSA-4096", "IPsec", "IKEv2", "Kerberos", "NTFS", "Hyper-V",
            "Active-Directory", "Single-Sign-On", "Round-Robin", "Failover", "Load-Balancer", "Proxy-Server",
            "Firewall-Regel", "Smartcard-Anmeldung", "Rollback-Plan", "Secure-Boot", "Dark-Mode", "JSON-Lines",
            "Log-Shipping", "Patch-Management", "First-Level-Support", "Change-Management", "MSI-Paket",
            "Terminalserver", "Webserver-01", "AD-Gruppe", "x64-Variante", "ISO-8859-1", "TLS-1.3", "SMTP-Relay",
            "Cron-Job", "Mock-Server", "Staging-System", "Runbook", "Heartbeat", "Quorum", "Truststore", "VLAN",
            "Windows-11", "Server-2022", "DNS-Eintrag", "Zertifikat");

    private static final List<String> BENIGN = List.of("wurde", "enthaelt", "3", "Ergebnisse", "geloescht", "war",
            "und", "aendern", "bleibt", "Spalten", "Zeilen", "oeffnen", "fehlt", "zeigt", "Hinweis", "importiert",
            "wird", "dokumentiert", "mit", "Filter", "geprueft");

    private static final List<String> KONTEXTWOERTER = List.of("Schema", "Tabelle", "View", "schema", "TABELLE",
            "SCHEMA", "view");

    private static final List<String> TRENNER = List.of(" ", ": ", " = ", "\t");

    private static final List<String> TAILS = List.of("abr", "export", "a1", "backup01", "APP07", "Ora01", "web",
            "sql", "Lesen", "Schreiben", "test", "prod", "x");

    private static final List<String> MITTEL = List.of("a", "Sachbearbeitung", "Export", "x1", "Lesen", "QS", "b2c");

    private static final List<String> TABELLEN = List.of("EXPORT_QUEUE", "ARCHIV", "ABC-1", "LOG", "QUEUE2",
            "A_B");

    private ProfilNegativGenerator() {
    }

    /** Erzeugt {@link #ANZAHL} Saetze mit dem festen Seed. */
    static Lauf lauf() {
        return lauf(SEED, ANZAHL);
    }

    /** Erzeugt {@code anzahl} Saetze mit dem Seed; ein kleinerer Lauf ist ein Praefix des vollen Laufs. */
    static Lauf lauf(long seed, int anzahl) {
        Random r = new Random(seed);
        List<String> texte = new ArrayList<>(anzahl);
        List<String> basen = new ArrayList<>(anzahl);
        int[] je = new int[KATEGORIEN.size()];
        for (int i = 0; i < anzahl; i++) {
            int k = i % KATEGORIEN.size();
            je[k]++;
            String rahmen = pick(r, RAHMEN);
            String[] wort = wort(r, KATEGORIEN.get(k));
            texte.add(rahmen.replace("%s", wort[0]));
            basen.add(wort[1].isEmpty() ? "" : rahmen.replace("%s", wort[1]));
        }
        return new Lauf(List.copyOf(texte), List.copyOf(basen), je);
    }

    private static <T> T pick(Random r, List<T> liste) {
        return liste.get(r.nextInt(liste.size()));
    }

    private static String ziffern(Random r, int n) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n; i++) {
            b.append((char) ('0' + r.nextInt(10)));
        }
        return b.toString();
    }

    private static String zwei(int n) {
        return n < 10 ? "0" + n : String.valueOf(n);
    }

    /** Das Wort (oder der Wortgruppe) des Satzes und, bei Fast-Treffern, die passende Grundform. */
    private static String[] wort(Random r, String kategorie) {
        switch (kategorie) {
            case FACHBEGRIFF:
                return new String[] {r.nextBoolean() ? pick(r, BEGRIFFE)
                        : pick(r, BEGRIFFE) + " und " + pick(r, BEGRIFFE), ""};
            case VERSION:
                return new String[] {version(r), ""};
            case DATUM:
                return new String[] {datum(r), ""};
            case NUMMER:
                return new String[] {nummer(r), ""};
            case KONTEXT:
                return new String[] {pick(r, KONTEXTWOERTER) + pick(r, TRENNER).replace("\t", " ")
                        .replace(" = ", ", ") + pick(r, BENIGN), ""};
            case FAST_WORT:
                return fastWort(r);
            case FAST_PRAEFIX:
                return fastPraefix(r);
            case FAST_MUSTER:
                return fastMuster(r);
            default:
                return fastKontext(r);
        }
    }

    private static String version(Random r) {
        int a = 1 + r.nextInt(20);
        int b = r.nextInt(30);
        int c = r.nextInt(12);
        return switch (r.nextInt(6)) {
            case 0 -> "Version " + a + "." + b;
            case 1 -> "v" + a + "." + b + "." + c;
            case 2 -> a + "." + b + "-rc" + (1 + r.nextInt(5));
            case 3 -> "Build " + ziffern(r, 5);
            case 4 -> "Release " + (2024 + r.nextInt(4)) + "." + (1 + r.nextInt(4));
            default -> "Version " + a + "." + b + "." + c + "-hf" + (1 + r.nextInt(3));
        };
    }

    private static String datum(Random r) {
        int tag = 1 + r.nextInt(28);
        int monat = 1 + r.nextInt(12);
        int jahr = 2024 + r.nextInt(3);
        return switch (r.nextInt(5)) {
            case 0 -> zwei(tag) + "." + zwei(monat) + "." + jahr;
            case 1 -> jahr + "-" + zwei(monat) + "-" + zwei(tag);
            case 2 -> "am " + zwei(tag) + "." + zwei(monat) + "." + jahr + " um " + zwei(r.nextInt(24)) + ":"
                    + zwei(r.nextInt(60)) + " Uhr";
            case 3 -> jahr + "-" + zwei(monat) + "-" + zwei(tag) + "T" + zwei(r.nextInt(24)) + ":"
                    + zwei(r.nextInt(60)) + ":00";
            default -> "bis zum " + tag + "." + monat + "." + jahr;
        };
    }

    private static String nummer(Random r) {
        return switch (r.nextInt(8)) {
            case 0 -> "Ticket #" + ziffern(r, 5);
            case 1 -> "CHG" + ziffern(r, 7);
            case 2 -> "INC" + ziffern(r, 7);
            case 3 -> "REQ" + ziffern(r, 7);
            case 4 -> "PRB" + ziffern(r, 7);
            case 5 -> "RITM" + ziffern(r, 7);
            case 6 -> "TASK" + ziffern(r, 7);
            default -> "Port " + ziffern(r, 4);
        };
    }

    private static String grossKlein(Random r, String s) {
        // andere Schreibweise: ganz klein, ganz gross oder Anfangsbuchstabe vertauscht
        return switch (r.nextInt(3)) {
            case 0 -> s.toLowerCase(Locale.ROOT);
            case 1 -> s.toUpperCase(Locale.ROOT);
            default -> Character.isUpperCase(s.charAt(0)) ? Character.toLowerCase(s.charAt(0)) + s.substring(1)
                    : Character.toUpperCase(s.charAt(0)) + s.substring(1);
        };
    }

    private static String[] fastWort(Random r) {
        String basis = "ArvisPro";
        String mutiert = switch (r.nextInt(6)) {
            case 0 -> pick(r, List.of("x", "My", "Neu", "Alt", "Pro")) + basis;
            case 1 -> basis + pick(r, List.of("s", "2", "_x", "-Server", "-Handbuch", "-2026", "X", "_", "Pro"));
            case 2 -> basis.toLowerCase(Locale.ROOT);
            case 3 -> pick(r, List.of("ARVISPRO", "Arvispro", "ARVISpro", "arvisPro"));
            case 4 -> pick(r, List.of("Arvis Pro", "ArvisPr", "Arvis", "visPro", "Arvis-Pro"));
            default -> basis + basis;
        };
        return new String[] {mutiert, basis};
    }

    private static String[] fastPraefix(Random r) {
        int art = r.nextInt(4);
        String tail = pick(r, TAILS);
        switch (art) {
            case 0: {
                String basis = "svc_" + tail;
                String mutiert = switch (r.nextInt(6)) {
                    case 0 -> "x" + basis;
                    case 1 -> "SVC_" + tail;
                    case 2 -> "svc-" + tail;
                    case 3 -> "svc" + tail;
                    case 4 -> "svc_";
                    default -> "Svc_" + tail;
                };
                return new String[] {mutiert, basis};
            }
            case 1: {
                String basis = "GG-" + tail;
                String mutiert = switch (r.nextInt(6)) {
                    case 0 -> "My" + basis;
                    case 1 -> "gg-" + tail;
                    case 2 -> "GG_" + tail;
                    case 3 -> "GG-";
                    case 4 -> "G-G-" + tail;
                    default -> "Gg-" + tail;
                };
                return new String[] {mutiert, basis};
            }
            case 2: {
                String basis = pick(r, List.of("srv-", "SRV-", "Srv-")) + tail;
                String mutiert = switch (r.nextInt(5)) {
                    case 0 -> "x" + basis;
                    case 1 -> "srv_" + tail;
                    case 2 -> pick(r, List.of("srv", "SRV", "srv-"));
                    case 3 -> "srvx-" + tail;
                    default -> "srv" + tail;
                };
                return new String[] {mutiert, basis};
            }
            default: {
                String basis = pick(r, List.of("dbsrv-", "DBSRV-", "Dbsrv-")) + tail;
                String mutiert = switch (r.nextInt(5)) {
                    case 0 -> "x" + basis;
                    case 1 -> "dbsrv_" + tail;
                    case 2 -> pick(r, List.of("dbsrv", "DBSRV", "dbsrv-"));
                    case 3 -> "dbsrvx-" + tail;
                    default -> "dbsrv" + tail;
                };
                return new String[] {mutiert, basis};
            }
        }
    }

    private static String[] fastMuster(Random r) {
        if (r.nextBoolean()) {
            String ende = r.nextBoolean() ? "RW" : "RO";
            String mitte = pick(r, MITTEL);
            String basis = "ABR_" + mitte + "_" + ende;
            String mutiert = switch (r.nextInt(8)) {
                case 0 -> "x" + basis;
                case 1 -> basis + "x";
                case 2 -> "ABR__" + ende;
                case 3 -> basis.toLowerCase(Locale.ROOT);
                case 4 -> "ABR_" + mitte + "_RX";
                case 5 -> "ABR-" + mitte + "_" + ende;
                case 6 -> "ABR_" + mitte + "_" + ende.charAt(0);
                default -> "ABR_" + ende;
            };
            return new String[] {mutiert, basis};
        }
        String kontext = r.nextBoolean() ? "Tabelle" : "View";
        String objekt = "T_" + pick(r, TABELLEN);
        String basis = kontext + " " + objekt;
        String mutiert = switch (r.nextInt(8)) {
            case 0 -> objekt;
            case 1 -> kontext + " " + "T_" + pick(r, List.of("Shirt", "Export", "Archiv", "x"));
            case 2 -> kontext + " " + objekt.toLowerCase(Locale.ROOT);
            case 3 -> kontext + "n " + objekt;
            case 4 -> kontext + ", " + objekt;
            case 5 -> kontext + "\n" + objekt;
            case 6 -> kontext + " x" + objekt;
            default -> kontext + " T_";
        };
        return new String[] {mutiert, basis};
    }

    private static String[] fastKontext(Random r) {
        String trenner = pick(r, List.of(" ", ": ", "=", "\t"));
        String basis = pick(r, List.of("Schema", "schema", "SCHEMA")) + trenner + "ABR_STAGE";
        String mutiert = switch (r.nextInt(9)) {
            case 0 -> "ABR_STAGE";
            case 1 -> "Datenbankschema ABR_STAGE";
            case 2 -> "Schemas ABR_STAGE";
            case 3 -> "Schema, ABR_STAGE";
            case 4 -> "Schema\nABR_STAGE";
            case 5 -> "Schema" + " ".repeat(9) + "ABR_STAGE";
            case 6 -> "Schema " + grossKlein(r, "ABR_STAGE").replace("ABR_STAGE", "abr_stage");
            case 7 -> "Schema " + pick(r, List.of("ABR_STAGE2", "xABR_STAGE", "ABR_STAGES", "Abr_Stage"));
            default -> "Schema \"ABR_STAGE\"";
        };
        return new String[] {mutiert, basis};
    }
}
