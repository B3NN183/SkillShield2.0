package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.NameStand;
import de.skillshield.core.recognizer.ServerStand;
import de.skillshield.core.recognizer.TelefonStand;
import de.skillshield.core.recognizer.TextScanner;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Vorabmessung des heutigen Stands (Plan profil-grundlage, Kapitel 7.1 und 7.4, T-1; Anforderung AK-24 bis AK-30,
 * AK-36, AK-37, AK-58 Punkt 1, OF-2): Die Beispiele der Anforderung laufen durch {@code TextScanner.standard()}; je
 * Fall sind die gemessenen Funde (Typ, Bereich, Konfidenz, Quelle) und die Lage des Profilworts festgehalten:
 * {@code FREI} (kein Fund auf dem Wort), {@code TEIL} (ein Fund deckt einen Teil ab) oder {@code VOLL} (das Wort ist
 * ganz abgedeckt). Die Werte sind der gemessene Ist-Stand und ab Abnahme von T-1 eingefroren (Plan, Kapitel 6.2);
 * sie sind keine Sollwerte des spaeteren Profil-Erkenners. Meldungen nennen nur Fall-ID, Typen, Zahlen und
 * Quellen, nie Texte oder Werte.
 *
 * <p>Fuer alle Faelle ohne Eintrag in {@link #ERWARTET} gilt der Standard: kein Fund und Lage {@code FREI}.
 *
 * <p>Ergebnis (Auswertung nach T-1): Kein Beispiel aus AK-24 bis AK-30 ({@code ArvisPro.exe} und
 * {@code ArvisPro/logs} eingeschlossen, im Satz wie allein) liegt heute in einem eingebauten Fund. Die drei Texte
 * von AK-36 ergeben je einen Fund ueber den ganzen Text (PFAD, URL, EMAIL). Fuer AK-37 beginnt bzw. endet der
 * IP-Fund mitten im Wortlauf ({@code 37-a}, {@code 37-b}); das Stueck des Worts ausserhalb bleibt heute frei. Im
 * Referenz-Ticket sind die elf Stellen von Profil B alle frei; belegt sind nur {@code ArvisPro} im Pfad und
 * {@code srv-fs02} im UNC-Pfad. Die Vermutungen des Plans (Kapitel 7.4) sind damit bestaetigt.
 */
class ProfilVorabMessungTest {

    private static final String KEINE = "keine";
    private static final String STANDARD = KEINE + " FREI";

    /** Die Zeichen ausserhalb von ASCII, getrennt gehalten (Quelltext bleibt ASCII). */
    private static final String OE_GROSS = String.valueOf((char) 0xD6);
    private static final String OE_KLEIN = String.valueOf((char) 0xF6);
    private static final String SZ = String.valueOf((char) 0xDF);
    private static final String ANF_UNTEN = String.valueOf((char) 0x201E);
    private static final String ANF_OBEN = String.valueOf((char) 0x201C);
    private static final String EMOJI = new String(Character.toChars(0x1F600));

    private record Fall(String id, String text, String wert) {
    }

    private static Fall satz(String id, String beispiel, String wert) {
        return new Fall(id, "Dienst " + beispiel + " laeuft", wert);
    }

    private static Fall satz(String id, String beispiel) {
        return satz(id, beispiel, beispiel);
    }

    private static String beschreibe(List<Finding> funde) {
        if (funde.isEmpty()) {
            return KEINE;
        }
        List<String> teile = new ArrayList<>();
        for (Finding f : funde) {
            teile.add(f.type().name() + "[" + f.start() + "," + f.end() + ")" + f.confidence() + ":" + f.source());
        }
        return String.join(" ", teile);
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

    private static String messe(Fall f) {
        List<Finding> funde = TextScanner.standard().scan(f.text());
        int von = f.text().indexOf(f.wert());
        if (von < 0) {
            return "WERT-FEHLT";
        }
        return beschreibe(funde) + " " + lage(von, von + f.wert().length(), funde);
    }

    /** Abweichungen der Faelle vom festgehaltenen Stand (Fall-ID, Ist, Soll); leer, wenn alles stimmt. */
    private static List<String> abweichungen(List<Fall> faelle) {
        List<String> abweichungen = new ArrayList<>();
        for (Fall f : faelle) {
            String ist = messe(f);
            String soll = ERWARTET.getOrDefault(f.id(), STANDARD);
            if (!ist.equals(soll)) {
                abweichungen.add(f.id() + ": ist=" + ist + " soll=" + soll);
            }
        }
        return abweichungen;
    }

    // ------------------------------------------------------------------ Festgehaltener Stand

    private static final Map<String, String> ERWARTET = Map.ofEntries(
        // AK-36: je ein Fund ueber den ganzen Text, das Wort liegt ganz darin
        Map.entry("36-pfad", "PFAD[0,32)0.95:pfad-laufwerk VOLL"),
        Map.entry("36-url", "URL[0,33)0.95:url VOLL"),
        Map.entry("36-mail", "EMAIL[0,22)0.95:email VOLL"),
        // AK-37: der IP-Fund beginnt bzw. endet mitten im Wortlauf (TEIL); der Pfad deckt den Lauf ganz (VOLL)
        Map.entry("37-a", "IP[14,24)0.85:ipv4 TEIL"),
        Map.entry("37-b", "IP[5,15)0.85:ipv4 TEIL"),
        Map.entry("37-c", "PFAD[6,28)0.95:pfad-laufwerk VOLL"));

    // ------------------------------------------------------------------ AK-24: ganze Woerter

    private static List<Fall> ak24() {
        String wort = "ArvisPro";
        return List.of(
                satz("24-01", "ArvisPro"),
                satz("24-02", "(ArvisPro)", wort),
                satz("24-03", ANF_UNTEN + "ArvisPro" + ANF_OBEN, wort),
                satz("24-04", "ArvisPro.", wort),
                satz("24-05", "ArvisPro,", wort),
                satz("24-06", "ArvisPro-", wort),
                satz("24-07", "ArvisPro.exe", wort),
                satz("24-08", "ArvisPro/logs", wort),
                new Fall("24-09", "ArvisPro laeuft", wort),
                new Fall("24-10", "Dienst ArvisPro", wort),
                new Fall("24-11", "Dienst " + EMOJI + "ArvisPro" + EMOJI + " laeuft", wort),
                new Fall("24-12", "ArvisPro.exe", wort),
                new Fall("24-13", "ArvisPro/logs", wort),
                satz("24-21", "ArvisPros"),
                satz("24-22", "MyArvisPro"),
                satz("24-23", "ArvisPro2"),
                satz("24-24", "ArvisPro_x"),
                satz("24-25", "ArvisPro-Server"),
                satz("24-26", "arvispro"),
                satz("24-27", "Arvis Pro"),
                satz("24-28", "ArvisPr"),
                satz("24-29", "Arvis"));
    }

    // ------------------------------------------------------------------ AK-25, AK-26: Praefix und Muster

    private static List<Fall> ak25und26() {
        return List.of(
                satz("25-01", "svc_abr_export"),
                satz("25-02", "svc_x"),
                satz("25-03", "svc_"),
                satz("25-04", "xsvc_a"),
                satz("25-05", "SVC_a"),
                satz("25-06", "svc"),
                satz("25-07", "svc-a"),
                satz("26-01", "ABR_Sachbearbeitung_RW"),
                satz("26-02", "ABR_a_RW"),
                satz("26-03", "ABR__RW"),
                satz("26-04", "ABR_a_RWx"),
                satz("26-05", "xABR_a_RW"),
                satz("26-06", "ABR_a_RO"),
                satz("26-07", "abr_a_rw"),
                satz("26-08", "AB7x"),
                satz("26-09", "ABx7"),
                satz("26-10", "AB7"),
                satz("26-11", "AB77x"),
                satz("26-12", "T_EXPORT_QUEUE"),
                satz("26-13", "T_ABC-1"),
                satz("26-14", "T_Shirt"),
                satz("26-15", "T_x"));
    }

    // ------------------------------------------------------------------ AK-28 bis AK-30: Kontext, Schreibweise

    private static List<Fall> ak28bis30() {
        String stage = "ABR_STAGE";
        return List.of(
                new Fall("28-01", "Schema ABR_STAGE", stage),
                new Fall("28-02", "Schema: ABR_STAGE", stage),
                new Fall("28-03", "schema=ABR_STAGE", stage),
                new Fall("28-04", "Schema\tABR_STAGE", stage),
                new Fall("28-05", "ABR_STAGE", stage),
                new Fall("28-06", "Datenbankschema ABR_STAGE", stage),
                new Fall("28-07", "Schema, ABR_STAGE", stage),
                new Fall("28-08", "Schema \"ABR_STAGE\"", stage),
                new Fall("28-09", "Schema\nABR_STAGE", stage),
                new Fall("28-10", "Schema" + " ".repeat(9) + "ABR_STAGE", stage),
                new Fall("28-11", "Schemas ABR_STAGE", stage),
                new Fall("28-12", "Tabelle T_EXPORT_QUEUE", "T_EXPORT_QUEUE"),
                new Fall("28-13", "View V_ABR", "V_ABR"),
                satz("29-01", "srv-a"),
                satz("29-02", "SRV-APP07"),
                satz("29-03", "Srv-A"),
                satz("29-04", "ABR_STAGE"),
                satz("29-05", "abr_stage"),
                satz("29-06", "Abr_Stage"),
                satz("29-07", "GG-ABR-Export-Lesen"),
                satz("29-08", "gg-abr"),
                satz("29-09", "Gr" + OE_KLEIN + SZ + "enordnung"),
                satz("29-10", "GR" + OE_GROSS + "SSENORDNUNG"),
                satz("29-11", "gr" + OE_KLEIN + "ssenordnung"),
                satz("30-01", "svc_test"),
                satz("30-02", "SVC_TEST"),
                satz("30-03", "svc_abr_export"));
    }

    @Test
    void messung_wortPraefixMusterKontext_beispieleAusAk24BisAk30() {
        List<Fall> faelle = new ArrayList<>();
        faelle.addAll(ak24());
        faelle.addAll(ak25und26());
        faelle.addAll(ak28bis30());
        assertEquals(List.of(), abweichungen(faelle));
    }

    // ------------------------------------------------------------------ AK-36: Wort in einem eingebauten Fund

    @Test
    void messung_ak36_wortInPfadUrlEmail_einFundUeberAlles() {
        List<Fall> faelle = List.of(
                new Fall("36-pfad", "D:\\Apps\\ArvisPro\\logs\\export.log", "ArvisPro"),
                new Fall("36-url", "https://wiki.kvbsp.local/ArvisPro", "ArvisPro"),
                new Fall("36-mail", "arvis@ArvisPro.example", "ArvisPro"));
        assertEquals(List.of(), abweichungen(faelle));
        // ein einziger Fund, der den ganzen Text deckt
        for (Fall f : faelle) {
            List<Finding> funde = TextScanner.standard().scan(f.text());
            assertEquals(1, funde.size(), f.id());
            assertEquals(0, funde.get(0).start(), f.id());
            assertEquals(f.text().length(), funde.get(0).end(), f.id());
        }
    }

    @Test
    void messung_ak36_mailAdresse_arvisProStehtImDomaenenteil() {
        String text = "arvis@ArvisPro.example";
        assertEquals(text.indexOf("@") + 1, text.indexOf("ArvisPro"), "ArvisPro steht hinter dem @");
    }

    // ------------------------------------------------------------------ AK-37: Teilueberlappung

    @Test
    void messung_ak37_eingebauterFundEndetOderBeginntMitteImWortlauf() {
        List<Fall> faelle = List.of(
                new Fall("37-a", "Host ArvisPro-192.0.2.47 erreichbar", "ArvisPro-192"),
                new Fall("37-b", "Host 192.0.2.47-ArvisPro erreichbar", "47-ArvisPro"),
                new Fall("37-c", "Datei C:\\Temp\\x.log-ArvisPro gelesen", "log-ArvisPro"));
        assertEquals(List.of(), abweichungen(faelle));
    }

    // ------------------------------------------------------------------ Referenz-Ticket (AK-58 Punkt 1)

    private static String ticket() {
        return SynthetischeGeheimnisse.korpusText("referenz-ticket.txt");
    }

    /** Beginn des n-ten (ab 0) Vorkommens, -1 wenn es fehlt. */
    private static int position(String text, String wort, int n) {
        int p = -1;
        for (int i = 0; i <= n; i++) {
            p = text.indexOf(wort, p + 1);
            if (p < 0) {
                return -1;
            }
        }
        return p;
    }

    @Test
    void messung_referenzTicket_dieFundeVonHeute() {
        String erwartet = "EMAIL[77,106)0.95:email PFAD[291,334)0.95:pfad-unc IP[419,429)0.85:ipv4 "
                + "PFAD[443,475)0.95:pfad-laufwerk PFAD[480,504)0.9:pfad-unix "
                + "PASSWORT[673,684)0.95:passwort-kontext URL[691,744)0.95:url";
        // Umgestellt durch server-hosts-erkennung T-5: alt: Funde von standard(); neu: ohne die Funde der sechs
        // Quellen des Features (HOST und DBDIENST der Verbindungszeile), Erwartung unveraendert (Plan 6.4).
        // Umgestellt durch telefonnummern-erkennung T-4 (Regel 1): zusaetzlich ohne die Funde dieses Features (Menge
        // Referenz-Ticket, 1 Fund: die Rufnummer, Quelle telefon-kontext), Erwartung unveraendert.
        // Umgestellt durch personennamen-erkennung T-4 (Regel 1): zusaetzlich ohne die Funde dieses Features (Menge
        // Referenz-Ticket, 1 Fund: der Name hinter Melder:, Quelle name-rolle), Erwartung unveraendert.
        assertEquals(erwartet, beschreibe(NameStand.ohneNamenFunde(TelefonStand.ohneTelefonFunde(
                ServerStand.ohneServerFunde(TextScanner.standard().scan(ticket()))))));
    }

    @Test
    void messung_referenzTicket_lageDerProfilWoerter() {
        String ticket = ticket();
        // Umgestellt durch server-hosts-erkennung T-5: alt: Funde von standard(); neu: ohne die Funde der sechs
        // Quellen des Features; sonst stuende dbsrv-ora01#1[553,564) als VOLL (liegt im Fund jdbc-host). Die
        // Erwartung (Stand "heute") bleibt unveraendert (Plan 6.4).
        List<Finding> funde = ServerStand.ohneServerFunde(TextScanner.standard().scan(ticket));
        List<String> stellen = new ArrayList<>();
        String[][] woerter = {
            {"ArvisPro", "0"}, {"ArvisPro", "1"}, {"ABR_Sachbearbeitung_RW", "0"}, {"GG-ABR-Export-Lesen", "0"},
            {"GG-ABR-Export-Schreiben", "0"}, {"svc_abr_export", "0"}, {"svc_abr_export", "1"},
            {"SRV-APP07", "0"}, {"dbsrv-ora01", "0"}, {"dbsrv-ora01", "1"}, {"ABR_STAGE", "0"},
            {"T_EXPORT_QUEUE", "0"}, {"srv-fs02", "0"}};
        for (String[] w : woerter) {
            int von = position(ticket, w[0], Integer.parseInt(w[1]));
            assertTrue(von >= 0, w[0] + " fehlt");
            stellen.add(w[0] + "#" + w[1] + "[" + von + "," + (von + w[0].length()) + ")="
                    + lage(von, von + w[0].length(), funde));
        }
        // Die elf Stellen von Profil B (AK-58 Punkt 3) sind heute alle frei; belegt sind nur ArvisPro im Pfad
        // (zweites Vorkommen) und srv-fs02 im UNC-Pfad.
        assertEquals(List.of("ArvisPro#0[261,269)=FREI", "ArvisPro#1[451,459)=VOLL",
                "ABR_Sachbearbeitung_RW#0[170,192)=FREI", "GG-ABR-Export-Lesen#0[204,223)=FREI",
                "GG-ABR-Export-Schreiben#0[761,784)=FREI", "svc_abr_export#0[389,403)=FREI",
                "svc_abr_export#1[657,671)=FREI", "SRV-APP07#0[408,417)=FREI", "dbsrv-ora01#0[509,520)=FREI",
                "dbsrv-ora01#1[553,564)=FREI", "ABR_STAGE#0[598,607)=FREI", "T_EXPORT_QUEUE#0[617,631)=FREI",
                "srv-fs02#0[293,301)=VOLL"), stellen);
    }

    @Test
    void messung_referenzTicket_platzhalterNummerMitProgrammFund() {
        String ticket = ticket();
        // Umgestellt durch telefonnummern-erkennung T-4 (Regel 1): ohne die Funde dieses Features (der Fund der
        // Rufnummer ginge vor PROGRAMM und schoebe den Platzhalter auf PROGRAMM_3); Erwartung unveraendert.
        // Umgestellt durch personennamen-erkennung T-4 (Regel 1): ebenso ohne den Fund des Namens (NAME_1 ginge vor
        // PROGRAMM und schoebe den Platzhalter auf PROGRAMM_3); Erwartung unveraendert.
        List<Finding> funde = new ArrayList<>(NameStand.ohneNamenFunde(
                TelefonStand.ohneTelefonFunde(TextScanner.standard().scan(ticket))));
        int von = position(ticket, "ArvisPro", 0);
        funde.add(new Finding(new FindingType("PROGRAMM"), "ArvisPro", von, von + 8, 0.95, "profil-wort"));
        PseudonymizationResult ergebnis = new Pseudonymizer().pseudonymize(ticket, funde);
        // Der Pseudonymizer nummeriert ueber alle Typen fortlaufend; die E-Mail-Adresse steht vorher (Praezisierung
        // P-1 des Plans): Im Ticket heisst der Platzhalter PROGRAMM_2, im Einzelsatz PROGRAMM_1.
        assertTrue(ergebnis.text().contains("von [[PROGRAMM_2]] kann"), "Platzhalter im Ticket");
        PseudonymizationResult einzeln = new Pseudonymizer().pseudonymize("Seit dem Update von ArvisPro kann",
                List.of(new Finding(new FindingType("PROGRAMM"), "ArvisPro", 20, 28, 0.95, "profil-wort")));
        assertEquals("Seit dem Update von [[PROGRAMM_1]] kann", einzeln.text());
    }
}
