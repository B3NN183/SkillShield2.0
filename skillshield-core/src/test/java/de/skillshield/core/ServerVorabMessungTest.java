package de.skillshield.core;

import static de.skillshield.core.SynthetischeServer.AT;
import static de.skillshield.core.SynthetischeServer.DIENST;
import static de.skillshield.core.SynthetischeServer.FQDN;
import static de.skillshield.core.SynthetischeServer.KURZNAME;
import static de.skillshield.core.SynthetischeServer.P1;
import static de.skillshield.core.SynthetischeServer.P3;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.profil.ProfilLeser;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.NameStand;
import de.skillshield.core.recognizer.ProfilScanner;
import de.skillshield.core.recognizer.Recognizer;
import de.skillshield.core.recognizer.ServerStand;
import de.skillshield.core.recognizer.TelefonStand;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.TextScannerStandServer;
import de.skillshield.core.reidentify.ReidentificationResult;
import de.skillshield.core.reidentify.Reidentifier;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Vorabmessung des heutigen Stands (Plan server-hosts-erkennung, Kapitel 7.1, T-1; Anforderung OF-1, OF-3, AK-10 bis
 * AK-26, AK-37, AK-49, AK-51): Die Beispiele der Anforderung laufen durch die eingefrorene Kopie
 * {@link TextScannerStandServer#ALT} und, mit einem Profil, durch {@link ServerStand#altMitProfil(Recognizer)}; je
 * Fall sind die gemessenen Funde (Typ, Bereich, Konfidenz, Quelle) und die Lage der Wertpositionen festgehalten:
 * {@code FREI} (kein Fund auf dem Wert), {@code TEIL} (ein Fund deckt einen Teil ab) oder {@code VOLL} (der Wert ist
 * ganz abgedeckt). Die Werte sind der gemessene Ist-Stand und ab Abnahme von T-1 eingefroren (Plan, Kapitel 6.3);
 * sie sind keine Sollwerte der spaeteren Erkenner. Meldungen nennen nur Fall-ID, Typen, Zahlen und Quellen, nie
 * Texte oder Werte.
 *
 * <p>Fuer alle Faelle ohne Eintrag in {@link #ERWARTET} gilt der Standard: kein Fund und Lage {@code FREI} an jedem
 * Wert. Alle Faelle laufen ohne Profil, mit Profil A und mit Profil B; mit Profil gilt {@link #ERWARTET},
 * ueberschrieben durch {@link #ERWARTET_A} (leer: Profil A kennt nur ArvisPro) und {@link #ERWARTET_B} (die Faelle
 * mit Profil-Funden; der Kurzname {@code dbsrv-ora01} ist dort HOST, auch im FQDN, im Oracle-Ziel und im ODBC-Ziel).
 * Das Ergebnis je Vermutung V-1 bis V-12 steht in der Auswertung am Ende dieses Kommentars.
 *
 * <p>Auswertung nach T-1 (alle zwoelf Vermutungen des Plans sind bestaetigt, keine Regel der Abweichung greift):
 * <ul>
 * <li>V-1: Das Referenz-Ticket liefert mit {@code ALT} genau die sieben Funde von heute; die Verbindungsangabe, ihr
 * Host, Port und Dienst, {@code auf dbsrv-ora01.}, {@code SRV-APP07} und das Dienstkonto sind frei; der Server im
 * UNC-Pfad und in der URL liegt ganz in deren Fund.</li>
 * <li>V-2: Profil A ergibt acht Funde, Profil B achtzehn, darunter elf Profil-Funde mit
 * {@code HOST[553,564)} ueber {@code dbsrv-ora01} in der Verbindungsangabe (Quelle {@code profil-praefix}).</li>
 * <li>V-3, V-4, V-5: Kein Beispiel aus AK-11 bis AK-20 hat einen PFAD-, URL- oder EMAIL-Fund; nur das PASSWORT der
 * Verbindungsregel (AK-13, AK-14, AK-15 mit Passwort, AK-17) und die Loopback-Adresse als IPv4 (AK-16, AK-20) sind
 * Funde. Host und Dienst bleiben frei, auch {@code @//host...} und {@code db01\SQLEXPRESS}.</li>
 * <li>V-6: Alle IPv6-Beispiele aus AK-23 bis AK-25 sind frei; {@code ::ffff:192.0.2.1} hat nur den IPv4-Fund ueber
 * {@code 192.0.2.1}; {@code http://[2001:db8::1]/x} ist ein URL-Fund. Zusatz (AK-27): {@code 1.2.3.4.5} ist heute
 * ein IPv4-Fund ueber alle neun Zeichen.</li>
 * <li>V-7, V-8, V-9, V-10: wie im Plan; Einzelheiten stehen in {@link #ERWARTET}.</li>
 * <li>V-11: Die Platzhalternummern zaehlen ueber alle Typen in Textreihenfolge ({@code [[HOST_6]]},
 * {@code [[DBDIENST_7]]}, {@code [[PASSWORT_8]]}, {@code [[URL_9]]}); gleiche Zeichenfolge gleichen Typs hat
 * unabhaengig von der Quelle denselben Platzhalter.</li>
 * <li>V-12: Alle 15 Grenzlast-Eingaben laufen mit {@code ALT} in jeweils 0,26 bis 0,57 s (Scan, Pseudonymisierung
 * und Rueckuebersetzung zusammen); nur {@code sqlplus a/b@} wiederholt hat Funde (83 333 PASSWORT).</li>
 * </ul>
 */
class ServerVorabMessungTest {

    private static final String KEINE = "keine";
    private static final String UE = String.valueOf((char) 0xFC);
    private static final String LOOPBACK = "127.0.0" + ".1";

    private static final FindingType HOST = new FindingType("HOST");
    private static final FindingType DBDIENST = new FindingType("DBDIENST");

    /** Die sieben Funde von heute im Referenz-Ticket (Siegel in {@code ProfilStandSiegelTest}). */
    private static final List<String> HEUTE = List.of("EMAIL[77,106)0.95:email", "PFAD[291,334)0.95:pfad-unc",
            "IP[419,429)0.85:ipv4", "PFAD[443,475)0.95:pfad-laufwerk", "PFAD[480,504)0.9:pfad-unix",
            "PASSWORT[673,684)0.95:passwort-kontext", "URL[691,744)0.95:url");

    /** Die elf Profil-Funde mit Profil B im Referenz-Ticket (Stand profil-grundlage T-5). */
    private static final List<String> PROFIL_FUNDE_B = List.of("ROLLE[170,192)0.8:profil-muster",
            "GRUPPE[204,223)0.95:profil-praefix", "PROGRAMM[261,269)0.95:profil-wort",
            "KONTO[389,403)0.95:profil-praefix", "HOST[408,417)0.8:profil-praefix",
            "HOST[509,520)0.8:profil-praefix", "HOST[553,564)0.8:profil-praefix", "SCHEMA[598,607)0.8:profil-wort",
            "TABELLE[617,631)0.8:profil-muster", "KONTO[657,671)0.95:profil-praefix",
            "GRUPPE[761,784)0.95:profil-praefix");

    // ------------------------------------------------------------------ Faelle und Messung

    private record Fall(String id, String text, List<String> werte) {
    }

    private static Fall roh(String id, String text, String... werte) {
        return new Fall(id, text, List.of(werte));
    }

    /** Ein Beispiel im Satz {@code Dienst <beispiel> laeuft}; der Wert ist das Beispiel. */
    private static Fall satz(String id, String beispiel) {
        return roh(id, "Dienst " + beispiel + " laeuft", beispiel);
    }

    private static String beschreibe(List<Finding> funde) {
        if (funde.isEmpty()) {
            return KEINE;
        }
        List<String> teile = new ArrayList<>();
        for (Finding f : funde) {
            teile.add(beschreibe(f));
        }
        return String.join(" ", teile);
    }

    private static String beschreibe(Finding f) {
        return f.type().name() + "[" + f.start() + "," + f.end() + ")" + f.confidence() + ":" + f.source();
    }

    private static List<String> beschreibeListe(List<Finding> funde) {
        List<String> liste = new ArrayList<>();
        funde.forEach(f -> liste.add(beschreibe(f)));
        return liste;
    }

    private static String lage(int von, int bis, List<Finding> funde) {
        int abgedeckt = 0;
        for (int pos = von; pos < bis; pos++) {
            for (Finding f : funde) {
                if (pos >= f.start() && pos < f.end()) {
                    abgedeckt++;
                    break;
                }
            }
        }
        if (abgedeckt == 0) {
            return "FREI";
        }
        return abgedeckt == bis - von ? "VOLL" : "TEIL";
    }

    private static String lagen(Fall f, List<Finding> funde) {
        List<String> teile = new ArrayList<>();
        for (String wert : f.werte()) {
            int von = f.text().indexOf(wert);
            teile.add(von < 0 ? "WERT-FEHLT" : lage(von, von + wert.length(), funde));
        }
        return String.join("/", teile);
    }

    private static String messe(Fall f, Function<String, List<Finding>> scan) {
        List<Finding> funde = scan.apply(f.text());
        return beschreibe(funde) + " " + lagen(f, funde);
    }

    private static String standard(Fall f) {
        return KEINE + " " + String.join("/", Collections.nCopies(f.werte().size(), "FREI"));
    }

    /** Abweichungen der Faelle vom festgehaltenen Stand (Fall-ID, Ist, Soll); leer, wenn alles stimmt. */
    private static List<String> abweichungen(List<Fall> faelle, Function<String, List<Finding>> scan,
            Map<String, String> erwartet) {
        List<String> abweichungen = new ArrayList<>();
        for (Fall f : faelle) {
            String ist = messe(f, scan);
            String soll = erwartet.getOrDefault(f.id(), standard(f));
            if (!ist.equals(soll)) {
                abweichungen.add(f.id() + ": ist=" + ist + " soll=" + soll);
            }
        }
        return abweichungen;
    }

    private static Function<String, List<Finding>> alt() {
        return TextScannerStandServer.ALT::scan;
    }

    private static Recognizer profil(String datei) {
        return ProfilLeser.lesen(ProfilPruefstand.bytes(datei), "ab".repeat(32)).erkenner();
    }

    private static Function<String, List<Finding>> altMitProfilA() {
        return ServerStand.altMitProfil(profil("profil-a.txt"));
    }

    private static Function<String, List<Finding>> altMitProfilB() {
        return ServerStand.altMitProfil(profil("profil-b.txt"));
    }

    // ------------------------------------------------------------------ Festgehaltener Stand

    /** Ohne Profil, gemessen mit {@code ALT} (ab T-1 eingefroren). */
    private static final Map<String, String> ERWARTET = new LinkedHashMap<>();

    /** Mit Profil A: nur die Faelle, die vom Stand ohne Profil abweichen (ab T-1 eingefroren). */
    private static final Map<String, String> ERWARTET_A = new LinkedHashMap<>();

    /** Mit Profil B: nur die Faelle, die vom Stand ohne Profil abweichen (ab T-1 eingefroren). */
    private static final Map<String, String> ERWARTET_B = new LinkedHashMap<>();

    static {
        // AK-10 (V-7): der Bestandsfund deckt die ganze Zeichenfolge, der Server liegt darin
        ERWARTET.put("AK-10-url", "URL[0,35)0.95:url VOLL");
        ERWARTET.put("AK-10-unc", "PFAD[0,43)0.95:pfad-unc VOLL");
        ERWARTET.put("AK-10-laufwerk", "PFAD[0,26)0.95:pfad-laufwerk VOLL");
        ERWARTET.put("AK-10-email", "EMAIL[0,25)0.95:email VOLL");
        ERWARTET.put("AK-10-hostpfad", "PFAD[0,23)0.8:pfad-host VOLL");
        // AK-21 (V-7): je ein URL-Fund ueber die ganze Zeichenfolge
        ERWARTET.put("AK-21-postgresql", "URL[0,50)0.95:url VOLL");
        ERWARTET.put("AK-21-sqlserver", "URL[0,53)0.95:url VOLL");
        ERWARTET.put("AK-21-https", "URL[0,26)0.95:url VOLL");
        // AK-22 (V-8, G-10): EMAIL ueber Benutzer, Passwort und Host; der Dienst hinter dem Port bleibt frei
        ERWARTET.put("AK-22-punktImZielMitDienst", "EMAIL[8,51)0.95:email VOLL/VOLL/FREI");
        ERWARTET.put("AK-22-punktImZielOhnePort", "EMAIL[8,44)0.95:email VOLL/VOLL");
        // AK-37 (V-9): nur der Unix-Pfad ist ein Fund
        ERWARTET.put("AK-37-3", "PFAD[7,31)0.9:pfad-unix VOLL");
        // AK-24, AK-26, AK-27 (V-6): URL mit IPv6 in Klammern, IPv4 in der eingebetteten Form, IPv4-Bestand
        ERWARTET.put("AK-24-url", "URL[7,29)0.95:url VOLL");
        ERWARTET.put("AK-26-eingebettet", "IP[14,23)0.85:ipv4 TEIL/VOLL");
        ERWARTET.put("AK-27-ipv4", "IP[7,17)0.85:ipv4 VOLL");
        ERWARTET.put("AK-27-ipv4Zwei", "IP[7,19)0.85:ipv4 VOLL");
        ERWARTET.put("AK-27-versionFuenf", "IP[7,16)0.85:ipv4 VOLL");
        // AK-13 bis AK-15 (V-4), AK-17 (V-5): nur das Passwort der Verbindungsregel ist ein Fund
        ERWARTET.put("AK-13", "PASSWORT[23,36)0.95:passwort-verbindung VOLL/FREI/FREI");
        ERWARTET.put("AK-14-sqlplus", "PASSWORT[14,27)0.95:passwort-verbindung VOLL/FREI/FREI");
        ERWARTET.put("AK-14-sqlplusOption", "PASSWORT[17,30)0.95:passwort-verbindung VOLL/FREI/FREI");
        ERWARTET.put("AK-14-connect", "PASSWORT[14,27)0.95:passwort-verbindung VOLL/FREI/FREI");
        ERWARTET.put("AK-14-expdp", "PASSWORT[12,25)0.95:passwort-verbindung VOLL/FREI/FREI");
        ERWARTET.put("AK-15-alias", "PASSWORT[14,27)0.95:passwort-verbindung VOLL/FREI");
        ERWARTET.put("AK-17-driver", "PASSWORT[47,58)0.95:passwort-verbindung FREI/FREI/VOLL");
        // AK-16, AK-20: die Loopback-Adresse ist ein IPv4-Fund des Bestands
        ERWARTET.put("AK-16-loopback", "IP[18,27)0.85:ipv4 VOLL/FREI");
        ERWARTET.put("AK-20-loopback", "IP[7,16)0.85:ipv4 VOLL");
        // OF-3 (V-10) und AK-22 ohne Profil
        ERWARTET.put("OF3-emailUeberlappt", "EMAIL[0,25)0.95:email VOLL/FREI");
        ERWARTET.put("OF3-uncAlleine", "PFAD[0,19)0.95:pfad-unc VOLL");
        ERWARTET.put("OF3-uncNebenProfilWort", "PFAD[12,31)0.95:pfad-unc VOLL/FREI");
        ERWARTET.put("AK-22-punktImZiel", "EMAIL[8,51)0.95:email VOLL/FREI");

        // Mit Profil B (alt mit Profil): die Profil-Funde HOST/KONTO (Quelle profil-praefix) kommen dazu
        // Profil A (nur ArvisPro) ergibt in keinem Fall einen anderen Stand: ERWARTET_A bleibt leer.
        // FQDN im freien Text (AK-1, AK-3): der Kurzname vorn im FQDN ist ein Profil-Fund, der Rest bleibt frei
        ERWARTET_B.put("AK-01", "HOST[18,29)0.8:profil-praefix TEIL");
        ERWARTET_B.put("AK-03-satzende", "HOST[7,18)0.8:profil-praefix TEIL");
        ERWARTET_B.put("AK-03-klammer", "HOST[8,19)0.8:profil-praefix TEIL");
        ERWARTET_B.put("AK-03-anfuehrung", "HOST[8,19)0.8:profil-praefix TEIL");
        ERWARTET_B.put("AK-03-komma", "HOST[7,18)0.8:profil-praefix TEIL");
        ERWARTET_B.put("AK-03-port", "HOST[7,18)0.8:profil-praefix TEIL");
        ERWARTET_B.put("AK-03-pfad", "HOST[7,18)0.8:profil-praefix TEIL");
        ERWARTET_B.put("AK-03-semikolon", "HOST[7,18)0.8:profil-praefix TEIL");
        ERWARTET_B.put("AK-03-textanfang", "HOST[0,11)0.8:profil-praefix TEIL");
        ERWARTET_B.put("AK-03-textende", "HOST[7,18)0.8:profil-praefix TEIL");
        // Kontextwoerter (AK-9): Profil B erkennt den Kurznamen, ohne Profil bleibt er frei
        ERWARTET_B.put("AK-09-1", "HOST[16,25)0.8:profil-praefix TEIL");
        ERWARTET_B.put("AK-09-2", "HOST[14,25)0.8:profil-praefix TEIL");
        ERWARTET_B.put("AK-09-6", "HOST[15,24)0.8:profil-praefix TEIL");
        // Oracle-Ziele (AK-11 bis AK-16): der Host ist ein Profil-Fund, auch ohne Port und neben dem PASSWORT
        ERWARTET_B.put("AK-11", "HOST[18,29)0.8:profil-praefix TEIL/FREI");
        ERWARTET_B.put("AK-11-zeile",
                "HOST[30,41)0.8:profil-praefix SCHEMA[75,84)0.8:profil-wort TEIL/FREI");
        ERWARTET_B.put("AK-12-doppelstrich", "HOST[20,31)0.8:profil-praefix VOLL/FREI");
        ERWARTET_B.put("AK-12-sid", "HOST[18,29)0.8:profil-praefix VOLL/FREI");
        ERWARTET_B.put("AK-12-gross", "HOST[18,29)0.8:profil-praefix VOLL/FREI");
        ERWARTET_B.put("AK-12-oci", "HOST[17,28)0.8:profil-praefix VOLL/FREI");
        ERWARTET_B.put("AK-12-dienstMitPunkten", "HOST[18,29)0.8:profil-praefix VOLL/FREI");
        ERWARTET_B.put("AK-12-nurHostPort", "HOST[18,29)0.8:profil-praefix VOLL");
        ERWARTET_B.put("AK-12-klammer", "HOST[19,30)0.8:profil-praefix VOLL/FREI");
        ERWARTET_B.put("AK-12-komma", "HOST[18,29)0.8:profil-praefix VOLL/FREI");
        ERWARTET_B.put("AK-12-punkt", "HOST[18,29)0.8:profil-praefix VOLL/FREI");
        ERWARTET_B.put("AK-13", "PASSWORT[23,36)0.95:passwort-verbindung HOST[37,48)0.8:profil-praefix "
                + "VOLL/VOLL/FREI");
        ERWARTET_B.put("AK-14-sqlplus", "PASSWORT[14,27)0.95:passwort-verbindung HOST[28,39)0.8:profil-praefix "
                + "VOLL/VOLL/FREI");
        ERWARTET_B.put("AK-14-sqlplusOption", "PASSWORT[17,30)0.95:passwort-verbindung "
                + "HOST[31,42)0.8:profil-praefix VOLL/VOLL/FREI");
        ERWARTET_B.put("AK-14-connect", "PASSWORT[14,27)0.95:passwort-verbindung HOST[28,39)0.8:profil-praefix "
                + "VOLL/VOLL/FREI");
        ERWARTET_B.put("AK-14-expdp", "PASSWORT[12,25)0.95:passwort-verbindung HOST[26,37)0.8:profil-praefix "
                + "VOLL/VOLL/FREI");
        ERWARTET_B.put("AK-14-ohneAnker", "HOST[20,31)0.8:profil-praefix FREI/VOLL/FREI");
        ERWARTET_B.put("AK-15-thinOhnePort", "HOST[18,29)0.8:profil-praefix VOLL");
        ERWARTET_B.put("AK-15-ociOhnePort", "HOST[17,28)0.8:profil-praefix VOLL");
        ERWARTET_B.put("AK-16-dienstOrcl", "HOST[18,29)0.8:profil-praefix VOLL/FREI");
        // ODBC (AK-18): der Host vor Port und Dienst ist ein Profil-Fund
        ERWARTET_B.put("AK-18-ziel", "HOST[12,23)0.8:profil-praefix VOLL/FREI");
        // OF-3, Teilueberlappung und Profil-Faelle (AK-30 bis AK-33, G-3)
        ERWARTET_B.put("OF3-uncNebenProfilWort",
                "PFAD[12,31)0.95:pfad-unc KONTO[38,52)0.95:profil-praefix VOLL/VOLL");
        ERWARTET_B.put("AK-30-kurzname",
                "HOST[22,31)0.8:profil-praefix HOST[36,47)0.8:profil-praefix VOLL/VOLL");
        ERWARTET_B.put("AK-31-fqdnImSatz", "HOST[7,16)0.8:profil-praefix VOLL/TEIL");
        ERWARTET_B.put("AK-31-fqdnImJdbc", "HOST[18,27)0.8:profil-praefix VOLL/TEIL");
        ERWARTET_B.put("AK-32-referenzzeile", "HOST[18,29)0.8:profil-praefix VOLL/TEIL/FREI");
        ERWARTET_B.put("AK-33-fqdnImSatz", "HOST[7,18)0.8:profil-praefix VOLL/TEIL");
        ERWARTET_B.put("G-03-oeffentlicheDomaene", "HOST[7,16)0.8:profil-praefix VOLL");
        ERWARTET_B.put("AK-17-hostImOdbc", "HOST[7,18)0.8:profil-praefix VOLL/FREI");
    }

    // ------------------------------------------------------------------ AK-1 bis AK-9: FQDN im freien Text

    private static String kette(int laenge) {
        int rest = laenge - ".local".length();
        StringBuilder sb = new StringBuilder();
        while (rest > 0) {
            int teil = Math.min(63, rest);
            sb.append("a".repeat(teil));
            rest -= teil;
            if (rest > 0) {
                sb.append('.');
                rest--;
            }
        }
        return sb.append(".local").toString();
    }

    private static List<Fall> fqdn() {
        List<Fall> f = new ArrayList<>();
        f.add(roh("AK-01", "Dienst laeuft auf " + FQDN + " seit gestern.", FQDN));
        for (String suffix : SynthetischeServer.SUFFIXE) {
            f.add(satz("AK-02-" + suffix, SynthetischeServer.host("app01", suffix)));
        }
        f.add(satz("AK-02-gross", "APP01.KVBSP.LOCAL"));
        f.add(satz("AK-02-tief", "a.b.c.kvbsp.local"));
        f.add(roh("AK-03-satzende", "Dienst " + FQDN + ".", FQDN));
        f.add(roh("AK-03-klammer", "Dienst (" + FQDN + ") laeuft", FQDN));
        f.add(roh("AK-03-anfuehrung", "Dienst \"" + FQDN + "\" laeuft", FQDN));
        f.add(roh("AK-03-komma", "Dienst " + FQDN + ", laeuft", FQDN));
        f.add(roh("AK-03-port", "Dienst " + FQDN + ":1521 laeuft", FQDN));
        f.add(roh("AK-03-pfad", "Dienst " + FQDN + "/share laeuft", FQDN));
        f.add(roh("AK-03-semikolon", "Dienst " + FQDN + "; laeuft", FQDN));
        f.add(roh("AK-03-textanfang", FQDN + " laeuft", FQDN));
        f.add(roh("AK-03-textende", "Dienst " + FQDN, FQDN));
        f.add(satz("AK-04-a", "fileserver.local"));
        f.add(satz("AK-04-b", "appsettings.local"));
        f.add(satz("AK-04-c", "srv01.lan"));
        f.add(satz("AK-04-d", "config.local"));
        String[] kein = {"wiki.kvbsp.de", "www.example.com", "mail.kv-beispiel.example", "a.b.localhost",
            "a.b.locale", "a.b.internals", "a.b.local.json", "host.kvbsp.local.bak"};
        for (int i = 0; i < kein.length; i++) {
            f.add(satz("AK-05-" + (i + 1), kein[i]));
        }
        String[] grenzen = {".config.dev.local", "x_a.b.local", "a-.b.local", "-a.b.local", "a..b.local",
            "a.b.local_x", "x.a.b.local"};
        for (int i = 0; i < grenzen.length; i++) {
            f.add(satz("AK-06-" + (i + 1), grenzen[i]));
        }
        f.add(satz("AK-07-unterstrich", "_ldap._tcp.kvbsp.local"));
        f.add(satz("AK-07-umlaut", "b" + UE + "ro.kvbsp.local"));
        f.add(satz("AK-07-label64", "a".repeat(64) + ".kvbsp.local"));
        f.add(satz("AK-07-label63", "a".repeat(63) + ".kvbsp.local"));
        f.add(satz("AK-07-kette253", kette(253)));
        f.add(satz("AK-07-kette254", kette(254)));
        String[] erstes = {"4.2.local", "10.20.local", "1.2.3.local", "4a.kvbsp.local"};
        for (int i = 0; i < erstes.length; i++) {
            f.add(satz("AK-08-" + (i + 1), erstes[i]));
        }
        String[] kontext = {"Server: SRV-APP07", "Host: dbsrv-ora01", "Server: Windows-10", "Host: SQL2019",
            "Rechner: laeuft", "Server SRV-APP07"};
        for (int i = 0; i < kontext.length; i++) {
            f.add(roh("AK-09-" + (i + 1), "Hinweis " + kontext[i] + " ok", kontext[i]));
        }
        f.add(roh("AK-09-7", "Hinweis Host: wiki.kvbsp.local ok", "wiki.kvbsp.local"));
        return f;
    }

    @Test
    void messung_fqdnImFreienText_ak1BisAk9_ohneProfil() {
        assertEquals(List.of(), abweichungen(fqdn(), alt(), ERWARTET));
    }

    // ------------------------------------------------------------------ AK-10, AK-21, AK-22: Bestand in der Kette

    private static List<Fall> bestandInDerKette() {
        return List.of(
                roh("AK-10-url", "https://wiki.kvbsp.local/display/IT", "wiki.kvbsp.local"),
                roh("AK-10-unc", "\\\\srv-fs02.kvbsp.local\\Abrechnung\\Export\\Q3", "srv-fs02.kvbsp.local"),
                roh("AK-10-laufwerk", "D:\\Daten\\srv.kvbsp.local\\x", "srv.kvbsp.local"),
                roh("AK-10-email", "t.krueger" + AT + "srv.kvbsp.local", "srv.kvbsp.local"),
                roh("AK-10-hostpfad", "srv.kvbsp.local:/export", "srv.kvbsp.local"),
                roh("AK-21-postgresql", "jdbc:postgresql://" + FQDN + ":5432/abr", FQDN),
                roh("AK-21-sqlserver", "jdbc:sqlserver://host.kvbsp.local:1433;databaseName=x", "host.kvbsp.local"),
                roh("AK-21-https", "https://wiki.kvbsp.local/x", "wiki.kvbsp.local"),
                roh("AK-22-punktImZielMitDienst", "sqlplus scott/" + P3 + AT + FQDN + ":1521/" + DIENST,
                        P3, FQDN, DIENST),
                roh("AK-22-punktImZielOhnePort", "sqlplus scott/" + P3 + AT + "orcl.kvbsp.local", P3,
                        "orcl.kvbsp.local"));
    }

    @Test
    void messung_bestandInDerKette_ak10Ak21Ak22_ohneProfil() {
        assertEquals(List.of(), abweichungen(bestandInDerKette(), alt(), ERWARTET));
    }

    // ------------------------------------------------------------------ AK-11 bis AK-16: Oracle-Verbindungsziel

    private static String jdbc(String ziel) {
        return "jdbc:oracle:thin:" + AT + ziel;
    }

    private static List<Fall> oracle() {
        List<Fall> f = new ArrayList<>();
        f.add(roh("AK-11", jdbc(FQDN + ":1521/" + DIENST), FQDN, DIENST));
        f.add(roh("AK-11-zeile", "Verbindung: " + jdbc(FQDN + ":1521/" + DIENST) + ", Schema ABR_STAGE.", FQDN,
                DIENST));
        f.add(roh("AK-12-doppelstrich", jdbc("//" + KURZNAME + ":1521/" + DIENST), KURZNAME, DIENST));
        f.add(roh("AK-12-sid", jdbc(KURZNAME + ":1521:" + DIENST), KURZNAME, DIENST));
        f.add(roh("AK-12-gross", "JDBC:ORACLE:THIN:" + AT + KURZNAME + ":1521/" + DIENST, KURZNAME, DIENST));
        f.add(roh("AK-12-oci", "jdbc:oracle:oci:" + AT + KURZNAME + ":1521/" + DIENST, KURZNAME, DIENST));
        f.add(roh("AK-12-dienstMitPunkten", jdbc(KURZNAME + ":1521/" + DIENST + ".kvbsp.local"), KURZNAME,
                DIENST + ".kvbsp.local"));
        f.add(roh("AK-12-nurHostPort", jdbc(KURZNAME + ":1521"), KURZNAME));
        f.add(roh("AK-12-klammer", "(" + jdbc(KURZNAME + ":1521/" + DIENST) + ")", KURZNAME, DIENST));
        f.add(roh("AK-12-komma", jdbc(KURZNAME + ":1521/" + DIENST) + ", Schema", KURZNAME, DIENST));
        f.add(roh("AK-12-punkt", jdbc(KURZNAME + ":1521/" + DIENST) + ".", KURZNAME, DIENST));
        f.add(roh("AK-13", "jdbc:oracle:thin:scott/" + P3 + AT + KURZNAME + ":1521/" + DIENST, P3, KURZNAME,
                DIENST));
        String ziel = KURZNAME + ":1521/" + DIENST;
        f.add(roh("AK-14-sqlplus", "sqlplus scott/" + P3 + AT + ziel, P3, KURZNAME, DIENST));
        f.add(roh("AK-14-sqlplusOption", "sqlplus -S scott/" + P3 + AT + ziel, P3, KURZNAME, DIENST));
        f.add(roh("AK-14-connect", "CONNECT scott/" + P3 + AT + ziel, P3, KURZNAME, DIENST));
        f.add(roh("AK-14-expdp", "expdp scott/" + P3 + AT + ziel, P3, KURZNAME, DIENST));
        f.add(roh("AK-14-ohneAnker", "scott/" + P3 + AT + ziel, P3, KURZNAME, DIENST));
        f.add(roh("AK-14-pfadName", "pfad/name" + AT + "host:1521/x", "host"));
        f.add(roh("AK-15-thinOhnePort", jdbc(KURZNAME), KURZNAME));
        f.add(roh("AK-15-ociOhnePort", "jdbc:oracle:oci:" + AT + KURZNAME, KURZNAME));
        f.add(roh("AK-15-alias", "sqlplus scott/" + P3 + AT + "ORCL", P3, "ORCL"));
        f.add(roh("AK-15-aliasOhnePasswort", "sqlplus scott" + AT + "ORCL", "ORCL"));
        f.add(roh("AK-16-platzhalter", jdbc("<host>:1521/<dienst>"), "<host>", "<dienst>"));
        f.add(roh("AK-16-variable", jdbc("${DB_HOST}:1521/${DB_SERVICE}"), "${DB_HOST}", "${DB_SERVICE}"));
        f.add(roh("AK-16-prozent", jdbc("%DB_HOST%:1521/x"), "%DB_HOST%"));
        f.add(roh("AK-16-localhost", jdbc("localhost:1521/XE"), "localhost", "XE"));
        f.add(roh("AK-16-loopback", jdbc(LOOPBACK + ":1521/ORCL"), LOOPBACK, "ORCL"));
        f.add(roh("AK-16-dienstOrcl", jdbc(KURZNAME + ":1521/orcl"), KURZNAME, "orcl"));
        f.add(roh("AK-16-ersetzt", jdbc("[[HOST_1]]:1521/[[DBDIENST_1]]"), "[[HOST_1]]", "[[DBDIENST_1]]"));
        return f;
    }

    @Test
    void messung_oracleVerbindungsziel_ak11BisAk16_ohneProfil() {
        assertEquals(List.of(), abweichungen(oracle(), alt(), ERWARTET));
    }

    // ------------------------------------------------------------------ AK-17 bis AK-20: ODBC/ADO

    private static List<Fall> odbc() {
        List<Fall> f = new ArrayList<>();
        f.add(roh("AK-17-driver", "Driver={X};Server=db01;Database=Demo;Uid=u;Pwd=" + P1 + ";", "db01", "Demo", P1));
        f.add(roh("AK-17-datasource", "Data Source=db01;Initial Catalog=Demo;User Id=u", "db01", "Demo"));
        f.add(roh("AK-17-host", "Host=db01.kvbsp.local;Database=Demo", "db01.kvbsp.local", "Demo"));
        f.add(roh("AK-18-tcp", "Server=tcp:db01,1433;Database=Demo;", "db01", "Demo"));
        f.add(roh("AK-18-port", "Server=db01:1433;Database=Demo;", "db01", "Demo"));
        f.add(roh("AK-18-instanz", "Server=db01\\SQLEXPRESS;Database=Demo;", "db01", "SQLEXPRESS", "Demo"));
        f.add(roh("AK-18-ziel", "Data Source=dbsrv-ora01:1521/ABRPROD;Application Name=x", "dbsrv-ora01",
                "ABRPROD"));
        f.add(roh("AK-19-einzeln", "Server=db01", "db01"));
        f.add(roh("AK-19-semikolon", "Server=db01;", "db01"));
        f.add(roh("AK-19-fliesstext", "Setzen Sie Server=db01 in der Verbindungszeichenfolge", "db01"));
        f.add(roh("AK-19-dienstEinzeln", "Database=Demo", "Demo"));
        f.add(roh("AK-19-umbruch", "Server=db01;\nDatabase=Demo", "db01", "Demo"));
        f.add(roh("AK-20-localhost", "Server=localhost;Database=master;", "localhost", "master"));
        f.add(roh("AK-20-punkt", "Server=.;Database=tempdb", "tempdb"));
        f.add(roh("AK-20-local", "Server=(local);Database=Demo", "(local)", "Demo"));
        f.add(roh("AK-20-platzhalter", "Server=<host>;Database=<db>", "<host>", "<db>"));
        f.add(roh("AK-20-variable", "Server=${DB_HOST};Database=${DB_NAME}", "${DB_HOST}", "${DB_NAME}"));
        f.add(roh("AK-20-prozent", "Server=%DB_HOST%;Encrypt=yes", "%DB_HOST%"));
        f.add(roh("AK-20-leer", "Server=;Database=;"));
        f.add(roh("AK-20-stern", "Server=*;Encrypt=yes"));
        f.add(roh("AK-20-leerzeichen", "Server=meine Daten;Encrypt=yes", "meine Daten"));
        f.add(roh("AK-20-loopback", "Server=" + LOOPBACK + ";Encrypt=yes", LOOPBACK));
        return f;
    }

    @Test
    void messung_odbcZeichenfolgen_ak17BisAk20_ohneProfil() {
        assertEquals(List.of(), abweichungen(odbc(), alt(), ERWARTET));
    }

    // ------------------------------------------------------------------ AK-23 bis AK-27: IPv6 und IPv4

    private static List<Fall> ipv6() {
        List<Fall> f = new ArrayList<>();
        f.add(satz("AK-23-voll", SynthetischeServer.IPV6_VOLL));
        f.add(satz("AK-23-kurz", SynthetischeServer.IPV6_KURZ));
        f.add(satz("AK-23-gross", "2001:DB8::8a2e:370:7334"));
        f.add(satz("AK-23-linkLocal", SynthetischeServer.IPV6_LINK_LOCAL));
        f.add(satz("AK-23-praefixEnde", "2001:db8::"));
        f.add(roh("AK-24-klammerPort", "Dienst [2001:db8::1]:8443 laeuft", "2001:db8::1"));
        f.add(roh("AK-24-praefix", "Netz 2001:db8::/32 laeuft", "2001:db8::"));
        f.add(roh("AK-24-satzende", "Gateway 2001:db8::1.", "2001:db8::1"));
        f.add(roh("AK-24-zwei", "Adressen 2001:db8::1, 2001:db8::2 laufen", "2001:db8::1", "2001:db8::2"));
        f.add(roh("AK-24-url", "Dienst http://[2001:db8::1]/x laeuft", "2001:db8::1"));
        f.add(roh("AK-24-zone", "Dienst fe80::1%eth0 laeuft", "fe80::1"));
        String[] kein = {"::1", "::", "1::", "a::b", "dead::beef", "Add::Bad", "std::string", "Namespace::Klasse",
            "Foo::bar()", "12:30:45", "3:1", "Port:8080", "ab:cd", "00:1A:2B:3C:4D:5E", "00-1A-2B-3C-4D-5E",
            "2001:db8:85a3:0:0:8a2e:370", "2001:db8:85a3:0:0:8a2e:370:7334:1", "20010:db8::1", "2001::db8::1",
            "2026-02-12T10:30:45", "x2001:db8::1", "2001:db8::1x", ":2001:db8::1"};
        for (int i = 0; i < kein.length; i++) {
            f.add(satz("AK-25-" + (i + 1), kein[i]));
        }
        f.add(roh("AK-26-eingebettet", "Dienst ::ffff:192.0.2.1 laeuft", "::ffff:192.0.2.1", "192.0.2.1"));
        f.add(roh("AK-27-ipv4", "Dienst 192.0.2.47 laeuft", "192.0.2.47"));
        f.add(roh("AK-27-ipv4Zwei", "Dienst 198.51.100.7 laeuft", "198.51.100.7"));
        f.add(satz("AK-27-versionFuenf", "1.2.3.4.5"));
        return f;
    }

    @Test
    void messung_ipv6UndIpv4_ak23BisAk27_ohneProfil() {
        assertEquals(List.of(), abweichungen(ipv6(), alt(), ERWARTET));
    }

    // ------------------------------------------------------------------ AK-37: Fehlalarmfaelle

    private static List<Fall> ak37() {
        String[] faelle = {"export.log", "batch.log", "/var/log/arvis/batch.log", "Node.js", "Vue.js", "ASP.NET",
            "System.Net.Http", "java.util.List", "z.B.", "d.h.", "u.a.", "bzw.", "Version 4.2", "4.2.1",
            "v4.2.1-rc1", "12.02.2026", "2026-02-12", "Ticket #48213", "CHG0012345", "INC0004711", "UTF-8",
            "SHA-256", "COVID-19", "Windows-10", "TLS-1.2", "10:30", "12:30:45", "1521", "Port 1521"};
        List<Fall> f = new ArrayList<>();
        for (int i = 0; i < faelle.length; i++) {
            f.add(satz("AK-37-" + (i + 1), faelle[i]));
        }
        return f;
    }

    @Test
    void messung_fehlalarmfaelle_ak37_ohneProfil() {
        assertEquals(List.of(), abweichungen(ak37(), alt(), ERWARTET));
    }

    // ------------------------------------------------------------------ OF-3, AK-29 bis AK-33: Profil, Teilueberlapp.

    private static List<Fall> mitProfil() {
        return List.of(
                roh("OF3-emailUeberlappt", "x" + AT + FQDN + ":1521/" + DIENST, FQDN, DIENST),
                roh("OF3-uncAlleine", "\\\\srv.kvbsp.local\\x", "srv.kvbsp.local"),
                roh("OF3-uncNebenProfilWort", "Zugriff auf \\\\srv.kvbsp.local\\x durch svc_abr_export",
                        "srv.kvbsp.local", "svc_abr_export"),
                roh("AK-30-kurzname", "Der Dienst laeuft auf SRV-APP07 und " + KURZNAME + ".", "SRV-APP07",
                        KURZNAME),
                roh("AK-31-fqdnImSatz", "Dienst srv-app07.kvbsp.local laeuft", "srv-app07", "srv-app07.kvbsp.local"),
                roh("AK-31-fqdnImJdbc", jdbc("srv-app07.kvbsp.local:1521/x"), "srv-app07", "srv-app07.kvbsp.local"),
                roh("AK-32-referenzzeile", jdbc(FQDN + ":1521/" + DIENST), KURZNAME, FQDN, DIENST),
                roh("AK-33-fqdnImSatz", "Dienst " + FQDN + " laeuft", KURZNAME, FQDN),
                roh("G-03-oeffentlicheDomaene", "Dienst srv-app07.kvbsp.de laeuft", "srv-app07"),
                roh("AK-22-punktImZiel", "sqlplus scott/" + P3 + AT + FQDN + ":1521/" + DIENST, KURZNAME, DIENST),
                roh("AK-17-hostImOdbc", "Server=" + KURZNAME + ";Database=Demo", KURZNAME, "Demo"),
                roh("AK-17-ohneProfil", "Server=db01;Database=Demo", "db01", "Demo"));
    }

    @Test
    void messung_profilUndTeilueberlappung_ohneProfil() {
        assertEquals(List.of(), abweichungen(mitProfil(), alt(), ERWARTET));
    }

    /** Alle Faelle der Gruppen oben (AK-1 bis AK-37, OF-3); die Ids sind eindeutig. */
    private static List<Fall> alleFaelle() {
        List<Fall> alle = new ArrayList<>();
        for (List<Fall> gruppe : List.of(fqdn(), bestandInDerKette(), oracle(), odbc(), ipv6(), ak37(),
                mitProfil())) {
            alle.addAll(gruppe);
        }
        return alle;
    }

    /** Erwartung mit einem Profil: der Stand ohne Profil, ueberschrieben an den Faellen mit Profil-Funden. */
    private static Map<String, String> mitUeberschreibung(Map<String, String> profilFunde) {
        Map<String, String> erwartet = new LinkedHashMap<>(ERWARTET);
        erwartet.putAll(profilFunde);
        return erwartet;
    }

    @Test
    void messung_alleFaelle_mitProfilA_gleichOhneProfil_keinFallHatEinenProfilFund() {
        List<Fall> alle = alleFaelle();
        assertEquals(alle.size(), alle.stream().map(Fall::id).distinct().count(), "Ids eindeutig");
        assertEquals(List.of(), abweichungen(alle, altMitProfilA(), mitUeberschreibung(ERWARTET_A)));
        assertTrue(ERWARTET_A.isEmpty(), "Profil A kennt nur ArvisPro, das in keinem Fall vorkommt");
    }

    @Test
    void messung_alleFaelle_mitProfilB() {
        assertEquals(List.of(), abweichungen(alleFaelle(), altMitProfilB(), mitUeberschreibung(ERWARTET_B)));
    }

    // ------------------------------------------------------------------ V-1, V-2: Referenz-Ticket

    private static boolean frei(String text, String wert, List<Finding> funde) {
        int von = text.indexOf(wert);
        return von >= 0 && lage(von, von + wert.length(), funde).equals("FREI");
    }

    private static boolean voll(String text, String wert, List<Finding> funde) {
        int von = text.indexOf(wert);
        return von >= 0 && lage(von, von + wert.length(), funde).equals("VOLL");
    }

    @Test
    void v1_referenzTicket_ohneProfil_dieSiebenFundeVonHeute_dieVerbindungszeileIstFrei() {
        String ticket = SynthetischeServer.ticket();
        List<Finding> funde = TextScannerStandServer.ALT.scan(ticket);
        assertEquals(HEUTE, beschreibeListe(funde));
        assertTrue(frei(ticket, SynthetischeServer.JDBC_REFERENZ, funde), "ganze Verbindungsangabe");
        assertTrue(frei(ticket, FQDN, funde), "Host der Verbindungsangabe");
        assertTrue(frei(ticket, ":1521/" + DIENST, funde), "Port und Dienst");
        assertTrue(frei(ticket, "auf " + KURZNAME + ".", funde), "Kurzname im Satz");
        assertTrue(frei(ticket, "SRV-APP07", funde), "SRV-APP07");
        assertTrue(frei(ticket, "svc_abr_export auf", funde), "Dienstkonto");
        assertTrue(voll(ticket, "srv-fs02.kvbsp.local", funde), "Server im UNC-Pfad liegt im PFAD-Fund");
        assertTrue(voll(ticket, "wiki.kvbsp.local", funde), "Server in der URL liegt im URL-Fund");
    }

    @Test
    void v2_referenzTicket_mitProfilA_achtFunde_mitProfilB_achtzehnFundeDarunterElfProfilFunde() {
        String ticket = SynthetischeServer.ticket();
        List<Finding> a = ServerStand.altMitProfil(profil("profil-a.txt")).apply(ticket);
        assertEquals(8, a.size());
        assertEquals(List.of("PROGRAMM[261,269)0.95:profil-wort"), profilFunde(beschreibeListe(a)));
        List<Finding> b = altMitProfilB().apply(ticket);
        assertEquals(18, b.size());
        assertEquals(PROFIL_FUNDE_B, profilFunde(beschreibeListe(b)));
        assertTrue(beschreibeListe(b).containsAll(HEUTE), "die sieben Funde von heute bleiben");
        assertEquals(553, ticket.indexOf(FQDN));
        assertEquals(KURZNAME, ticket.substring(553, 564));
        assertEquals("HOST[553,564)0.8:profil-praefix", beschreibe(findeAn(b, 553)));
        // Umgestellt durch telefonnummern-erkennung T-4 (Regel 1, Plan 6.4): ohne die Funde dieses Features (Menge
        // Referenz-Ticket, 1 Fund: die Rufnummer, Quelle telefon-kontext); Erwartungen unveraendert.
        // Umgestellt durch personennamen-erkennung T-4 (Regel 1): ebenso ohne die Funde dieses Features (Menge
        // Referenz-Ticket, 1 Fund: der Name hinter Melder:, Quelle name-rolle); Erwartungen unveraendert.
        List<Finding> scanner = NameStand.ohneNamenFunde(TelefonStand.ohneTelefonFunde(
                new ProfilScanner(TextScanner.standard(), profil("profil-b.txt")).scan(ticket)));
        // Umgestellt durch server-hosts-erkennung T-5: alt: ProfilScanner mit standard() ist gleich "alt mit Profil";
        // neu: gleich, nachdem (a) die Funde der sechs Quellen des Features entfernt sind und (b) der Profil-Fund
        // HOST[553,564) fehlt, weil er ganz im Fund jdbc-host HOST[553,576) liegt (Vorrang vor dem Profil, AK-32);
        // die zwei Funde des Features sind exakt HOST[553,576) und DBDIENST[582,589).
        List<String> erwartetOhne = new ArrayList<>(beschreibeListe(b));
        assertTrue(erwartetOhne.remove("HOST[553,564)0.8:profil-praefix"), "entfallener Profil-Fund");
        assertEquals(erwartetOhne, beschreibeListe(ServerStand.ohneServerFunde(scanner)),
                "T-5: ProfilScanner mit standard() ohne Server-Funde gleich alt mit Profil ohne den entfallenen Fund");
        assertEquals(List.of("HOST[553,576)0.95:jdbc-host", "DBDIENST[582,589)0.95:jdbc-dienst"),
                beschreibeListe(scanner.stream().filter(ServerStand::istServerFund).toList()));
    }

    private static Finding findeAn(List<Finding> funde, int start) {
        return funde.stream().filter(f -> f.start() == start).findFirst().orElseThrow();
    }

    private static List<String> profilFunde(List<String> beschrieben) {
        return beschrieben.stream().filter(b -> b.contains(":profil-")).toList();
    }

    // ------------------------------------------------------------------ V-11: Platzhalternummern

    /** Ein Fund ueber den ersten Wert hinter {@code vorlauf} (der Vorlauf gehoert nicht zum Fund). */
    private static Finding fundHinter(String text, String vorlauf, String wert, FindingType typ, String quelle) {
        int von = text.indexOf(vorlauf + wert) + vorlauf.length();
        return new Finding(typ, wert, von, von + wert.length(), 0.95, quelle);
    }

    private static List<Finding> sortiert(List<Finding> funde) {
        List<Finding> liste = new ArrayList<>(funde);
        liste.sort(Comparator.comparingInt(Finding::start));
        return liste;
    }

    @Test
    void v11_platzhalternummern_zaehlerGiltUeberAlleTypen_inTextreihenfolge() {
        String ticket = SynthetischeServer.ticket();
        List<Finding> funde = new ArrayList<>(TextScannerStandServer.ALT.scan(ticket));
        funde.add(fundHinter(ticket, AT, FQDN, HOST, "jdbc-host"));
        funde.add(fundHinter(ticket, ":1521/", DIENST, DBDIENST, "jdbc-dienst"));
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(ticket, sortiert(funde));
        String ersetzt = p.text();
        for (String platzhalter : List.of("[[EMAIL_1]]", "[[PFAD_2]]", "[[IP_3]]", "[[PFAD_4]]", "[[PFAD_5]]",
                "[[HOST_6]]", "[[DBDIENST_7]]", "[[PASSWORT_8]]", "[[URL_9]]")) {
            assertTrue(ersetzt.contains(platzhalter), "Platzhalter " + platzhalter);
        }
        assertTrue(ersetzt.contains("Verbindung: jdbc:oracle:thin:" + AT + "[[HOST_6]]:1521/[[DBDIENST_7]], "
                + "Schema ABR_STAGE, Tabelle T_EXPORT_QUEUE."), "die Verbindungszeile");
        assertTrue(ticket.equals(new Reidentifier().restore(ersetzt, p.mapping()).text()), "Roundtrip");
    }

    @Test
    void v11_derselbeWertAlsHostUndAlsDbdienst_hatZweiNummern_gleicheZeichenfolgeGleichenTypsEinenPlatzhalter() {
        String text = "Server db01 und Datenbank db01 und wieder db01 sowie Server db01";
        int a = text.indexOf("db01");
        int b = text.indexOf("db01", a + 1);
        int c = text.indexOf("db01", b + 1);
        int d = text.indexOf("db01", c + 1);
        List<Finding> funde = List.of(
                new Finding(HOST, "db01", a, a + 4, 0.9, "profil-praefix"),
                new Finding(DBDIENST, "db01", b, b + 4, 0.9, "odbc-dienst"),
                new Finding(HOST, "db01", c, c + 4, 0.9, "fqdn"),
                new Finding(HOST, "db01", d, d + 4, 0.9, "odbc-host"));
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        assertEquals("Server [[HOST_1]] und Datenbank [[DBDIENST_2]] und wieder [[HOST_1]] sowie Server [[HOST_1]]",
                p.text());
        ReidentificationResult r = new Reidentifier().restore(p.text(), p.mapping());
        assertTrue(text.equals(r.text()), "Roundtrip");
    }

    // ------------------------------------------------------------------ V-12: Grenzlast mit ALT

    private static final Duration GRENZE = Duration.ofSeconds(2);
    private static final int MIN_ZEICHEN = 1_000_000;

    private static <T> T zeitbegrenzt(Supplier<T> schritt) {
        return assertTimeoutPreemptively(GRENZE, schritt::get);
    }

    private static String wiederholt(String baustein) {
        return baustein.repeat((MIN_ZEICHEN + baustein.length() - 1) / baustein.length());
    }

    /** Die 15 Eingaben aus AK-49 zu je mindestens einer Million Zeichen (Name auf Text). */
    static Map<String, String> grenzlastEingaben() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("G01 a.", wiederholt("a."));
        m.put("G02 a.b.", wiederholt("a.b."));
        m.put("G03 ab.cd.local", wiederholt("ab.cd.local "));
        m.put("G04 Label von einer Million Buchstaben", "a".repeat(MIN_ZEICHEN) + ".b.local");
        m.put("G05 a-", wiederholt("a-"));
        m.put("G06 :", wiederholt(":"));
        m.put("G07 ::", wiederholt("::"));
        m.put("G08 1:", wiederholt("1:"));
        m.put("G09 IPv6 kurz", wiederholt(SynthetischeServer.IPV6_KURZ + " "));
        m.put("G10 fe80::", wiederholt("fe80::"));
        m.put("G11 Server=a;", wiederholt("Server=a;"));
        m.put("G12 Server=", wiederholt("Server="));
        m.put("G13 jdbc-Anker", wiederholt("jdbc:oracle:thin:" + AT));
        m.put("G14 jdbc-Anker mit Ziel", wiederholt("jdbc:oracle:thin:" + AT + "a:1/"));
        m.put("G15 sqlplus-Anker", wiederholt("sqlplus a/b" + AT));
        return m;
    }

    /** Zahl der Funde je Eingabe mit {@code ALT} (gemessen in T-1). */
    private static final Map<String, Integer> GRENZLAST_FUNDE = new LinkedHashMap<>();

    static {
        // Nur G15 hat Funde: ein PASSWORT-Fund je Wiederholung ausser der letzten, die kein Ziel mehr hat
        // (83 334 Wiederholungen zu zwoelf Zeichen); alle anderen Eingaben liefern heute keinen Fund
        for (String name : grenzlastEingaben().keySet()) {
            GRENZLAST_FUNDE.put(name, 0);
        }
        GRENZLAST_FUNDE.put("G15 sqlplus-Anker", 83_333);
    }

    static Stream<Arguments> grenzlast() {
        return grenzlastEingaben().entrySet().stream().map(e -> Arguments.of(e.getKey(), e.getValue()));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("grenzlast")
    void v12_grenzlast_mitAlt_scanPseudonymisierungRueckuebersetzungJeUnterZweiSekunden(String name, String text) {
        assertTrue(text.length() >= MIN_ZEICHEN, name + ": Text zu kurz");
        List<Finding> funde = zeitbegrenzt(() -> TextScannerStandServer.ALT.scan(text));
        PseudonymizationResult p = zeitbegrenzt(() -> new Pseudonymizer().pseudonymize(text, funde));
        ReidentificationResult r = zeitbegrenzt(() -> new Reidentifier().restore(p.text(), p.mapping()));
        assertEquals(GRENZLAST_FUNDE.get(name), funde.size(), name + ": Zahl der Funde");
        assertTrue(text.equals(r.text()), name + ": Roundtrip nicht zeichengleich");
        assertTrue(r.unresolved().isEmpty(), name + ": unaufgeloeste Platzhalter");
    }

    @Test
    void v12_grenzlast_fuenfzehnEingaben_jedeMitDerErwartetenFundzahl() {
        assertEquals(15, grenzlastEingaben().size());
        assertEquals(grenzlastEingaben().keySet(), GRENZLAST_FUNDE.keySet());
    }

    // ------------------------------------------------------------------ Gegenproben

    @Test
    void gegenprobe_dieMessungSchlaegtAn_wennEinErwartungswertNichtStimmt() {
        Fall fall = roh("probe", jdbc(FQDN + ":1521/" + DIENST), FQDN);
        List<String> ohne = abweichungen(List.of(fall), alt(), Map.of());
        assertTrue(ohne.isEmpty(), "Standard kein Fund, FREI: heute stimmt es");
        List<String> falsch = abweichungen(List.of(fall), alt(), Map.of("probe", "PFAD[0,1)0.5:x VOLL"));
        assertEquals(1, falsch.size());
        assertTrue(falsch.get(0).startsWith("probe: ist=keine FREI soll=PFAD"), "Meldung nennt Ist und Soll");
    }

    @Test
    void gegenprobe_dieMessungSiehtFundeDerProdukterkenner() {
        Fall fall = roh("probe", "Mail an t.krueger" + AT + "kv-beispiel.example heute", "t.krueger");
        String ist = messe(fall, alt());
        assertTrue(ist.startsWith("EMAIL[") && ist.endsWith(" VOLL"), "E-Mail-Fund, Wert ganz abgedeckt");
    }

    @Test
    void gegenprobe_meldungenNennenKeinenTextOderWert() {
        Fall fall = roh("probe", "Dienst " + FQDN + " laeuft", FQDN);
        List<String> meldungen = abweichungen(List.of(fall), alt(), Map.of("probe", "falsch"));
        assertEquals(1, meldungen.size());
        assertTrue(!meldungen.get(0).contains("kvbsp") && !meldungen.get(0).contains("dbsrv"),
                "Inhalt in der Meldung");
    }

    @Test
    void gegenprobe_langeKettenHabenDieErwarteteLaenge() {
        assertEquals(253, kette(253).length());
        assertEquals(254, kette(254).length());
        assertTrue(!kette(253).contains(".."), "kein leeres Label");
    }
}
