package de.skillshield.core;

import de.skillshield.core.profil.EigeneBegriffeTestdaten;
import de.skillshield.core.profil.EigeneBegriffeTestdaten.Eintrag;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Negativ-Generator des Features eigene-begriffe (Plan Kapitel 7.3, T-2; Anforderung AK-44): 100 000 Saetze mit
 * festem Seed, in denen mit dem 10er-Satz ({@link EigeneBegriffeTestdaten#satz10()}) und mit dem 500er-Satz ohne
 * Ticket-Woerter kein eigener Begriff treffen darf. Zehn Kategorien, reihum gleichmaessig verteilt: Fachbegriffe,
 * Versionsnummern, Datumsangaben, Ticket- und Aenderungsnummern, Alltagssaetze und fuenf Arten maschineller
 * Fast-Treffer. Jeder Fast-Treffer entsteht aus einem Begriff des 10er-Satzes durch genau eine Aenderung, die den
 * Treffer ausschliesst: ein Zeichen davor, ein Zeichen oder eine Ziffer dahinter, eine Fortsetzung hinter {@code -}
 * oder {@code _}, ein geloeschtes oder ersetztes Zeichen, ein eingefuegtes Leerzeichen. {@link Lauf#basen()} enthaelt
 * zu jedem Fast-Treffer den Satz mit dem unveraenderten Begriff (Gegenbeleg: dieser Satz trifft genau einmal); fuer
 * die uebrigen Kategorien ist der Eintrag leer.
 *
 * <p>Deterministisch (fester Seed, {@link java.util.Random}); die Saetze enthalten keine Echtdaten. Ab Abnahme von
 * T-2 eingefroren (Plan, Kapitel 6.2).
 */
public final class BegriffeNegativGenerator {

    public static final long SEED = 20261205L;
    public static final int ANZAHL = 100_000;

    public static final String FACHBEGRIFF = "FACHBEGRIFF";
    public static final String VERSION = "VERSION";
    public static final String DATUM = "DATUM";
    public static final String NUMMER = "NUMMER";
    public static final String ALLTAG = "ALLTAG";
    public static final String FAST_DAVOR = "FAST_DAVOR";
    public static final String FAST_DAHINTER = "FAST_DAHINTER";
    public static final String FAST_FORTSETZUNG = "FAST_FORTSETZUNG";
    public static final String FAST_GEAENDERT = "FAST_GEAENDERT";
    public static final String FAST_LEERZEICHEN = "FAST_LEERZEICHEN";

    /** Die Kategorien in der Reihenfolge der Verteilung (Index = laufende Nummer modulo 10). */
    public static final List<String> KATEGORIEN = List.of(FACHBEGRIFF, VERSION, DATUM, NUMMER, ALLTAG, FAST_DAVOR,
            FAST_DAHINTER, FAST_FORTSETZUNG, FAST_GEAENDERT, FAST_LEERZEICHEN);

    /**
     * Ergebnis eines Laufs.
     *
     * @param texte       die Saetze
     * @param basen       zu jedem Satz der Fast-Treffer der Satz mit dem unveraenderten Begriff, sonst ein leerer Text
     * @param jeKategorie Zahl der Saetze je Kategorie in der Reihenfolge von {@link #KATEGORIEN}
     */
    public record Lauf(List<String> texte, List<String> basen, int[] jeKategorie) {
        @Override
        public String toString() {
            return "Lauf";
        }
    }

    private static final List<String> RAHMEN = List.of(
            "Im Ticket steht: %s", "Bitte pruefe %s noch einmal.", "Nach dem Neustart wurde %s gemeldet.",
            "Laut Wiki gilt: %s.", "Der Fehler betrifft %s im Testsystem.", "Siehe auch %s in der Doku.",
            "Das Team nennt %s als Ursache.", "Zeile eins\n%s\nZeile drei", "(%s)", "%s",
            "Hinweis:\t%s", "Der Dienst meldet %s.", "Die Anfrage enthielt %s zweimal.",
            "Im Protokoll fehlt jeder Bezug auf %s.", "Rueckfrage zum Thema %s an den Fachbereich.",
            "Wir haben %s im Monitoring beobachtet, danach den Dienst neu gestartet.", "Betreff: %s",
            "Die Aenderung betrifft ausdruecklich %s und sonst nichts.", "Gemeldet von der Hotline: %s.",
            "Zusammenfassung - %s - Ende.", "Der Kollege fragt nach %s, dann nach Hilfe.",
            "In der Doku steht zu %s ein langer Absatz.", "Vermerk: %s", "Unter %s liegt die Beschreibung.");

    private static final List<String> FACHBEGRIFFE = List.of("TLS-1.2", "UTF-8", "SHA-256", "Windows-10", "ISO-27001",
            "Server-2019", "AES-256", "COVID-19", "RSA-4096", "IPsec", "IKEv2", "Kerberos", "NTFS", "Hyper-V",
            "Active-Directory", "Single-Sign-On", "Round-Robin", "Failover", "Load-Balancer", "Proxy-Server",
            "Firewall-Regel", "Smartcard-Anmeldung", "Rollback-Plan", "Secure-Boot", "Dark-Mode", "JSON-Lines",
            "Log-Shipping", "Patch-Management", "First-Level-Support", "Change-Management", "MSI-Paket",
            "Terminalserver", "Webserver-01", "AD-Gruppe", "x64-Variante", "ISO-8859-1", "TLS-1.3", "SMTP-Relay",
            "Cron-Job", "Mock-Server", "Staging-System", "Runbook", "Heartbeat", "Quorum", "Truststore", "VLAN",
            "Windows-11", "Server-2022", "DNS-Eintrag", "Zertifikat");

    private static final List<String> ALLTAGSWOERTER = List.of("der", "Drucker", "Support", "meldet", "keinen",
            "Toner", "Kollegin", "Monitor", "getauscht", "Hotline", "erreichbar", "Schulung", "naechste", "Woche",
            "Anleitung", "ueberarbeitet", "Tastatur", "ersetzt", "Fachbereich", "Rueckmeldung", "steht", "noch",
            "aus", "Benutzer", "Datei", "geloescht", "Sicherung", "wiederhergestellt", "Techniker", "kommt",
            "Vormittag", "vorbei", "Ticket", "geschlossen", "Besprechung", "verlegt", "Nachmittag", "Laptop");

    private static final String[] PRAEFIXE = {"x", "7", "Neu", "a-", "_", "ab", "Alt", "9"};
    private static final String[] SUFFIXE = {"s", "7", "x", "2026", "_b", "-1", "en", "9"};
    private static final String[] TRENNER = {"-", "_"};
    private static final String[] ENDEN = {"neu", "alt", "b", "01", "test", "x2"};
    private static final String ERSATZ = "0123456789xqz";

    private static final List<String> BASISWOERTER = basiswoerter();

    private BegriffeNegativGenerator() {
    }

    private static List<String> basiswoerter() {
        List<String> liste = new ArrayList<>();
        for (Eintrag e : EigeneBegriffeTestdaten.satz10()) {
            liste.add(e.wort());
        }
        return List.copyOf(liste);
    }

    /** Die Woerter, aus denen die Fast-Treffer entstehen (die zehn Begriffe des 10er-Satzes). */
    public static List<String> basiswoerter10() {
        return BASISWOERTER;
    }

    /** Erzeugt {@link #ANZAHL} Saetze mit dem festen Seed. */
    public static Lauf lauf() {
        return lauf(SEED, ANZAHL);
    }

    /** Erzeugt {@code anzahl} Saetze mit dem Seed; ein kleinerer Lauf ist ein Praefix des vollen Laufs. */
    public static Lauf lauf(long seed, int anzahl) {
        Random r = new Random(seed);
        List<String> texte = new ArrayList<>(anzahl);
        List<String> basen = new ArrayList<>(anzahl);
        int[] je = new int[KATEGORIEN.size()];
        for (int i = 0; i < anzahl; i++) {
            int k = i % KATEGORIEN.size();
            je[k]++;
            String rahmen = RAHMEN.get(r.nextInt(RAHMEN.size()));
            String[] wort = wort(r, KATEGORIEN.get(k));
            texte.add(rahmen.replace("%s", wort[0]));
            basen.add(wort[1].isEmpty() ? "" : rahmen.replace("%s", wort[1]));
        }
        return new Lauf(List.copyOf(texte), List.copyOf(basen), je);
    }

    private static String ziffern(Random r, int n) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n; i++) {
            b.append((char) ('0' + r.nextInt(10)));
        }
        return b.toString();
    }

    private static String zweistellig(int n) {
        return n < 10 ? "0" + n : String.valueOf(n);
    }

    /** Liefert {Text, Grundtext}; der Grundtext ist beim Fast-Treffer der unveraenderte Begriff, sonst leer. */
    private static String[] wort(Random r, String kategorie) {
        switch (kategorie) {
            case FACHBEGRIFF:
                return new String[] {FACHBEGRIFFE.get(r.nextInt(FACHBEGRIFFE.size())), ""};
            case VERSION: {
                String v = (1 + r.nextInt(40)) + "." + r.nextInt(30) + "." + r.nextInt(100);
                return new String[] {switch (r.nextInt(4)) {
                    case 0 -> v;
                    case 1 -> "v" + v;
                    case 2 -> "Build " + (100 + r.nextInt(9000));
                    default -> "Version " + (1 + r.nextInt(20)) + "." + r.nextInt(10);
                }, ""};
            }
            case DATUM: {
                int tag = 1 + r.nextInt(28);
                int monat = 1 + r.nextInt(12);
                int jahr = 2026 + r.nextInt(2);
                return new String[] {switch (r.nextInt(3)) {
                    case 0 -> zweistellig(tag) + "." + zweistellig(monat) + "." + jahr;
                    case 1 -> jahr + "-" + zweistellig(monat) + "-" + zweistellig(tag);
                    default -> tag + "." + monat + "." + jahr;
                }, ""};
            }
            case NUMMER: {
                String[] pre = {"INC", "CHG", "TASK", "REQ", "PRB", "PRJ", "HD"};
                String p = pre[r.nextInt(pre.length)];
                return new String[] {switch (r.nextInt(3)) {
                    case 0 -> p + "-" + ziffern(r, 5);
                    case 1 -> p + "-2026-" + ziffern(r, 4);
                    default -> "Nr. " + ziffern(r, 4);
                }, ""};
            }
            case ALLTAG: {
                StringBuilder b = new StringBuilder();
                int n = 3 + r.nextInt(5);
                for (int i = 0; i < n; i++) {
                    if (i > 0) {
                        b.append(' ');
                    }
                    b.append(ALLTAGSWOERTER.get(r.nextInt(ALLTAGSWOERTER.size())));
                }
                return new String[] {b.toString(), ""};
            }
            default:
                return fast(r, kategorie);
        }
    }

    private static String[] fast(Random r, String kategorie) {
        String basis = BASISWOERTER.get(r.nextInt(BASISWOERTER.size()));
        String neu;
        do {
            neu = switch (kategorie) {
                case FAST_DAVOR -> PRAEFIXE[r.nextInt(PRAEFIXE.length)] + basis;
                case FAST_DAHINTER -> basis + SUFFIXE[r.nextInt(SUFFIXE.length)];
                case FAST_FORTSETZUNG -> basis + TRENNER[r.nextInt(TRENNER.length)] + ENDEN[r.nextInt(ENDEN.length)];
                case FAST_GEAENDERT -> geaendert(r, basis);
                default -> leerzeichen(r, basis);
            };
        } while (istBasiswort(neu));
        return new String[] {neu, basis};
    }

    private static String geaendert(Random r, String basis) {
        int pos = r.nextInt(basis.length());
        if (r.nextBoolean()) {
            return basis.substring(0, pos) + basis.substring(pos + 1);
        }
        char c = ERSATZ.charAt(r.nextInt(ERSATZ.length()));
        return basis.substring(0, pos) + c + basis.substring(pos + 1);
    }

    private static String leerzeichen(Random r, String basis) {
        int pos = 1 + r.nextInt(basis.length() - 1);
        return basis.substring(0, pos) + " " + basis.substring(pos);
    }

    /** Ob der Text (gefaltet) einer der Basiswoerter ist: dann waere er kein Fast-Treffer, sondern ein Treffer. */
    private static boolean istBasiswort(String text) {
        String f = BegriffePruefstand.Referenz.falte(text);
        for (String b : BASISWOERTER) {
            if (BegriffePruefstand.Referenz.falte(b).equals(f)) {
                return true;
            }
        }
        return false;
    }
}
