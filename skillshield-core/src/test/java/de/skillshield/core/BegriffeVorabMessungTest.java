package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.ConfidenceLevel;
import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.profil.ProfilErkenner;
import de.skillshield.core.profil.ProfilFehler;
import de.skillshield.core.profil.ProfilLeser;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.BegriffeStufenHilfe;
import de.skillshield.core.recognizer.NameStand;
import de.skillshield.core.recognizer.ProfilScanner;
import de.skillshield.core.recognizer.Recognizer;
import de.skillshield.core.recognizer.TelefonStand;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.reidentify.Reidentifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Vorabmessung des heutigen Stands fuer das Feature eigene-begriffe (Plan Kapitel 7.1, T-1; Anforderung AK-32 bis
 * AK-35, AK-51, AK-55): Die Vermutungen V-1 bis V-7 und V-9 des Plans werden gemessen, bevor Produktcode entsteht.
 * Die Werte sind der gemessene Ist-Stand und ab Abnahme von T-1 eingefroren (Plan 6.2); sie sind keine Sollwerte
 * des spaeteren Erkenners. Hart geprueft werden die Vorbedingungen V-3 (Konfidenz 0,95 ist "sicher") und V-5
 * (Wortregel des Profil-Erkenners); die uebrigen Messungen halten ihre Ist-Werte fest. Die Messung der
 * Tresor-Schnittstelle (V-8) steht in {@code BegriffeTresorMessungTest} des Moduls ui.
 *
 * <p><b>Prototyp.</b> Der Prototyp der Scanfunktion mit eigenen Begriffen steht nur hier und in
 * {@link BegriffeStufenHilfe}: Standard-Scan, dann (falls ein Admin-Profil gewaehlt ist) dessen Kandidaten in den
 * Luecken, dann die Kandidaten der eigenen Begriffe in den Luecken; die eigenen Begriffe sind ein Profilinhalt in
 * fester Form, gelesen mit {@code ProfilLeser}, gesucht mit dem Profil-Erkenner, mit der Quelle
 * {@code eigener-begriff}. Es entsteht kein Produktcode.
 *
 * <p>Meldungen nennen nur Fall-IDs, Typen, Bereiche, Zahlen und Quellen, nie Text oder Wert. Die erfundenen Namen
 * ({@code ArvisPro}, {@code SRV-APP07}, {@code svc_abr_export}) stehen nur im Testcode (Plan 6.1).
 */
class BegriffeVorabMessungTest {

    private static final String PRUEFSUMME = "0".repeat(64);
    private static final String KOPF = "profil-version = 1\nprofil-name = Eigene Begriffe\n";

    /** Die Zeichen ausserhalb von ASCII, getrennt gehalten (Quelltext bleibt ASCII). */
    private static final String UE = String.valueOf((char) 0xFC);
    private static final String SZ = String.valueOf((char) 0xDF);
    private static final String ANF_UNTEN = String.valueOf((char) 0x201E);
    private static final String ANF_OBEN = String.valueOf((char) 0x201C);
    private static final String EMOJI = new String(Character.toChars(0x1F600));
    private static final String FETT_A = new String(Character.toChars(0x1D400));

    private static final FindingType PROGRAMM = new FindingType("PROGRAMM");

    // ------------------------------------------------------------------ Inhalte

    private static String abschnittMit(String typ, String anzeige, String extra, String... woerter) {
        StringBuilder b = new StringBuilder();
        b.append('[').append(typ).append("]\nanzeige = ").append(anzeige).append("\nstufe = sicher\n");
        b.append("schreibweise = egal\n").append(extra);
        for (String w : woerter) {
            b.append("wort = ").append(w).append('\n');
        }
        return b.toString();
    }

    private static String abschnitt(String typ, String anzeige, String... woerter) {
        return abschnittMit(typ, anzeige, "", woerter);
    }

    /** Inhalt E1 der Anforderung: ArvisPro als Programm und SRV-APP07 als Server. */
    private static final String E1 = KOPF + abschnitt("HOST", "Server", "SRV-APP07")
            + abschnitt("PROGRAMM", "Programm", "ArvisPro");

    /** Prototyp-Inhalt aus V-2: E1 plus {@code [KONTO] svc_abr_export}. */
    private static final String E1_KONTO = KOPF + abschnitt("HOST", "Server", "SRV-APP07")
            + abschnitt("KONTO", "Konto", "svc_abr_export") + abschnitt("PROGRAMM", "Programm", "ArvisPro");

    private static byte[] utf8(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    private static Recognizer erkenner(String inhalt) {
        ProfilZustand z = ProfilLeser.lesen(utf8(inhalt), PRUEFSUMME);
        assertEquals(ProfilZustand.Art.GELADEN, z.art(), "Inhalt laedt nicht");
        return z.erkenner();
    }

    private static Recognizer adminProfil(String datei) {
        ProfilZustand z = ProfilLeser.lesen(ProfilPruefstand.bytes(datei), "ab".repeat(32));
        assertEquals(ProfilZustand.Art.GELADEN, z.art(), "Admin-Profil laedt nicht");
        return z.erkenner();
    }

    private static String referenzTicket() {
        return SynthetischeGeheimnisse.korpusText("referenz-ticket.txt");
    }

    // ------------------------------------------------------------------ Beschreibungen

    private static String beschreibe(Finding f) {
        return f.type().name() + "[" + f.start() + "," + f.end() + ")" + f.confidence() + ":" + f.source();
    }

    private static String beschreibe(List<Finding> funde) {
        if (funde.isEmpty()) {
            return "keine";
        }
        List<String> teile = new ArrayList<>();
        for (Finding f : funde) {
            teile.add(beschreibe(f));
        }
        return String.join(" ", teile);
    }

    /** {@code FREI}, {@code TEIL} oder {@code VOLL}: wie weit die Funde den Bereich {@code [von, bis)} abdecken. */
    static String lage(int von, int bis, List<Finding> funde) {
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

    private static List<Integer> vorkommen(String text, String wort) {
        List<Integer> liste = new ArrayList<>();
        String klein = text.toLowerCase(Locale.ROOT);
        String suche = wort.toLowerCase(Locale.ROOT);
        for (int p = klein.indexOf(suche); p >= 0; p = klein.indexOf(suche, p + 1)) {
            liste.add(p);
        }
        return liste;
    }

    /** Die Ist-Werte als Zeilen {@code id=wert}; so stehen sie auch im festgehaltenen Soll. */
    private static String zeilen(Map<String, String> ist) {
        StringBuilder b = new StringBuilder();
        ist.forEach((k, v) -> b.append(k).append('=').append(v).append('\n'));
        return b.toString();
    }

    // ------------------------------------------------------------------ V-3

    @Test
    void v3_konfidenzNullKommaNeunFuenfIstSicher() {
        assertEquals(0.95, ProfilErkenner.SICHER, "Konfidenz der Stufe sicher");
        assertEquals(ConfidenceLevel.SICHER, ConfidenceLevel.of(0.95));
        assertEquals(ConfidenceLevel.SICHER, ConfidenceLevel.of(ProfilErkenner.SICHER));
    }

    // ------------------------------------------------------------------ V-1: Referenz-Ticket heute

    /**
     * Gemessen in T-1: neun Funde heute; ArvisPro im Satz [261,269) frei, im Laufwerkspfad ganz im PFAD-Fund;
     * SRV-APP07 und svc_abr_export (beide Stellen) frei; der PASSWORT-Fund liegt nur ueber das Passwort.
     */
    private static final String SOLL_V1 = """
            v1.anzahl=9
            v1.fund.0=EMAIL[77,106)0.95:email
            v1.fund.1=PFAD[291,334)0.95:pfad-unc
            v1.fund.2=IP[419,429)0.85:ipv4
            v1.fund.3=PFAD[443,475)0.95:pfad-laufwerk
            v1.fund.4=PFAD[480,504)0.9:pfad-unix
            v1.fund.5=HOST[553,576)0.95:jdbc-host
            v1.fund.6=DBDIENST[582,589)0.95:jdbc-dienst
            v1.fund.7=PASSWORT[673,684)0.95:passwort-kontext
            v1.fund.8=URL[691,744)0.95:url
            v1.ArvisPro@261=FREI
            v1.ArvisPro@451=VOLL
            v1.SRV-APP07@408=FREI
            v1.svc_abr_export@389=FREI
            v1.svc_abr_export@657=FREI
            """;

    @Test
    void v1_referenzTicketHeute_dieDreiWoerterUndDerPasswortFund() {
        String ticket = referenzTicket();
        // Umgestellt durch telefonnummern-erkennung T-4 (Regel 1, Plan 6.4): Menge Referenz-Ticket, 1 Fund (die
        // Rufnummer, Quelle telefon-kontext); Erwartung (SOLL_V1) unveraendert.
        // Umgestellt durch personennamen-erkennung T-4 (Regel 1): ebenso ohne die Funde dieses Features (Menge
        // Referenz-Ticket, 1 Fund: der Name hinter Melder:, Quelle name-rolle); Erwartung (SOLL_V1) unveraendert.
        List<Finding> funde = NameStand.ohneNamenFunde(TelefonStand.ohneTelefonFunde(
                TextScanner.standard().scan(ticket)));
        Map<String, String> ist = new LinkedHashMap<>();
        ist.put("v1.anzahl", String.valueOf(funde.size()));
        for (int i = 0; i < funde.size(); i++) {
            ist.put("v1.fund." + i, beschreibe(funde.get(i)));
        }
        for (String wort : List.of("ArvisPro", "SRV-APP07", "svc_abr_export")) {
            for (int p : vorkommen(ticket, wort)) {
                ist.put("v1." + wort + "@" + p, lage(p, p + wort.length(), funde));
            }
        }
        assertEquals(SOLL_V1, zeilen(ist), "V-1");
    }

    // ------------------------------------------------------------------ V-2: Prototyp am Referenz-Ticket

    /**
     * Gemessen in T-1: Ohne Admin-Profil genau vier neue Funde mit den Platzhaltern aus dem globalen Zaehler (P-9);
     * mit Profil A drei (ArvisPro ist dort ein Profil-Fund); mit Profil B keiner (alle drei Woerter sind Profil-B-
     * Funde). Die Zahlen hinter {@code funde} sind die Gesamtzahlen der Fundliste (alt plus neu).
     */
    private static final String SOLL_V2 = """
            v2.ohneProfil.neu.0=PROGRAMM[261,269)0.95:eigener-begriff -> [[PROGRAMM_2]]
            v2.ohneProfil.neu.1=KONTO[389,403)0.95:eigener-begriff -> [[KONTO_4]]
            v2.ohneProfil.neu.2=HOST[408,417)0.95:eigener-begriff -> [[HOST_5]]
            v2.ohneProfil.neu.3=KONTO[657,671)0.95:eigener-begriff -> [[KONTO_4]]
            v2.ohneProfil.neueFunde=4
            v2.ohneProfil.funde=13
            v2.profilA.neu.0=KONTO[389,403)0.95:eigener-begriff -> [[KONTO_4]]
            v2.profilA.neu.1=HOST[408,417)0.95:eigener-begriff -> [[HOST_5]]
            v2.profilA.neu.2=KONTO[657,671)0.95:eigener-begriff -> [[KONTO_4]]
            v2.profilA.neueFunde=3
            v2.profilA.funde=13
            v2.profilB.neueFunde=0
            v2.profilB.funde=19
            """;

    private static String platzhalter(PseudonymizationResult p, Finding f) {
        for (String ph : p.mapping().placeholders()) {
            if (ph.startsWith("[[" + f.type().name() + "_") && p.mapping().resolve(ph).orElse("").equals(
                    f.originalValue())) {
                return ph;
            }
        }
        return "kein-Platzhalter";
    }

    private static void misseProtoyp(Map<String, String> ist, String id, Recognizer profil, String inhalt) {
        String ticket = referenzTicket();
        // Umgestellt durch telefonnummern-erkennung T-4 (Regel 1, Plan 6.4): Menge Referenz-Ticket, 1 Fund (die
        // Rufnummer, Quelle telefon-kontext, schiebt die Platzhalternummern); beide Listen ohne die Funde dieses
        // Features, Erwartung (SOLL_V2) unveraendert.
        // Umgestellt durch personennamen-erkennung T-4 (Regel 1): beide Listen zusaetzlich ohne die Funde dieses
        // Features (Menge Referenz-Ticket, 1 Fund: der Name hinter Melder:, Quelle name-rolle, schiebt die
        // Platzhalternummern); Erwartung (SOLL_V2) unveraendert.
        List<Finding> alt = NameStand.ohneNamenFunde(TelefonStand.ohneTelefonFunde(profil == null
                ? TextScanner.standard().scan(ticket)
                : new ProfilScanner(TextScanner.standard(), profil).scan(ticket)));
        Function<String, List<Finding>> prototyp = BegriffeStufenHilfe.prototyp(profil, erkenner(inhalt));
        List<Finding> neu = NameStand.ohneNamenFunde(TelefonStand.ohneTelefonFunde(prototyp.apply(ticket)));
        for (Finding f : alt) {
            assertTrue(neu.contains(f), id + ": Fund von alt veraendert");
        }
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(ticket, neu);
        assertTrue(ticket.equals(new Reidentifier().restore(p.text(), p.mapping()).text()), id + ": Roundtrip");
        int zahl = 0;
        for (Finding f : neu) {
            if (alt.contains(f)) {
                continue;
            }
            ist.put(id + ".neu." + zahl, beschreibe(f) + " -> " + platzhalter(p, f));
            zahl++;
            assertEquals(BegriffeStufenHilfe.QUELLE_EIGENER_BEGRIFF, f.source(), id + ": Quelle");
        }
        ist.put(id + ".neueFunde", String.valueOf(zahl));
        ist.put(id + ".funde", String.valueOf(neu.size()));
    }

    @Test
    void v2_prototypAmReferenzTicket_vierNeueFunde_mitProfilBKeiner_mitProfilADrei() {
        Map<String, String> ist = new LinkedHashMap<>();
        misseProtoyp(ist, "v2.ohneProfil", null, E1_KONTO);
        misseProtoyp(ist, "v2.profilA", adminProfil("profil-a.txt"), E1_KONTO);
        misseProtoyp(ist, "v2.profilB", adminProfil("profil-b.txt"), E1_KONTO);
        assertEquals(SOLL_V2, zeilen(ist), "V-2");
    }

    // ------------------------------------------------------------------ V-4: Verhalten des Profil-Pruefers

    /**
     * Gemessen in T-1. Folgerungen fuer {@code EigeneBegriffe}: (1) Ein Inhalt nur mit Kopf ist fuer den Pruefer
     * gueltig (0 Eintraege): kein Sonderfall noetig. (2) {@code [HOST]} und {@code [DBDIENST]} laedt der Pruefer,
     * {@code [PFAD]} und {@code [TEXT]} nicht. (3) Der Pruefer lehnt {@code Ab}, {@code ---}, {@code -ArvisPro},
     * {@code ArvisPro-}, Leerzeichen und Punkt im Wort ab, laedt aber {@code 48213}. (4) Die Wortlaenge zaehlt er in
     * Codepoints, nicht in UTF-16-Einheiten: 65 Ersatzzeichenpaare (130 Einheiten) laedt er, 129 Zeichen der
     * Grundebene nicht. (5) Dasselbe Wort (auch gefaltet) in zwei Abschnitten lehnt er ab. (6) Er laedt praefix,
     * muster, kontext, ausser, stufe wahrscheinlich, schreibweise genau, 501 Woerter, ein anderes Kopf-Namensfeld,
     * BOM, CRLF, Kommentare, Leerzeilen, vertauschten Kopf, fehlende Schluessel, unsortierte Abschnitte und ein
     * fehlendes Zeilenende; das faengt erst die engere Form mit der Kanonik ab. Nur domaene, ungueltiges UTF-8 und
     * Inhalt ueber der Profilgrenze lehnt der Pruefer selbst ab.
     */
    private static final String SOLL_V4 = """
            e1=GELADEN eintraege=2 typen=2
            nur-kopf=GELADEN eintraege=0 typen=0
            leer=FEHLERHAFT [KOPFANGABE@1]
            kopf-anderer-name=GELADEN eintraege=1 typen=1
            typ-host=GELADEN eintraege=1 typen=1
            typ-dbdienst=GELADEN eintraege=1 typen=1
            typ-pfad=FEHLERHAFT [EINGEBAUTER_TYPNAME@3]
            typ-text=FEHLERHAFT [EINGEBAUTER_TYPNAME@3]
            wort-ab=FEHLERHAFT [UNGUELTIGER_EINTRAG@7]
            wort-ziffern=GELADEN eintraege=1 typen=1
            wort-nur-bindestriche=FEHLERHAFT [UNGUELTIGER_EINTRAG@7]
            wort-bindestrich-anfang=FEHLERHAFT [UNGUELTIGER_EINTRAG@7]
            wort-bindestrich-ende=FEHLERHAFT [UNGUELTIGER_EINTRAG@7]
            wort-leerzeichen=FEHLERHAFT [UNGUELTIGER_EINTRAG@7]
            wort-punkt=FEHLERHAFT [UNGUELTIGER_EINTRAG@7]
            wort-umlaut=GELADEN eintraege=1 typen=1
            wort-128-einheiten=GELADEN eintraege=1 typen=1
            wort-129-einheiten=FEHLERHAFT [UNGUELTIGER_EINTRAG@7]
            wort-64-ersatzpaare=GELADEN eintraege=1 typen=1
            wort-65-ersatzpaare=GELADEN eintraege=1 typen=1
            doppelt-ein-abschnitt=FEHLERHAFT [DOPPELTER_EINTRAG@8]
            doppelt-gefaltet-ein-abschnitt=FEHLERHAFT [DOPPELTER_EINTRAG@8]
            doppelt-zwei-abschnitte=FEHLERHAFT [DOPPELTER_EINTRAG@12]
            doppelt-gefaltet-zwei-abschnitte=FEHLERHAFT [DOPPELTER_EINTRAG@12]
            ak7-praefix=GELADEN eintraege=2 typen=1
            ak7-muster=GELADEN eintraege=2 typen=1
            ak7-domaene=FEHLERHAFT [ART_NICHT_UNTERSTUETZT@7]
            ak7-kontext=GELADEN eintraege=1 typen=1
            ak7-ausser=GELADEN eintraege=1 typen=1
            ak7-stufe-wahrscheinlich=GELADEN eintraege=1 typen=1
            ak7-schreibweise-genau=GELADEN eintraege=1 typen=1
            ak7-501-woerter=GELADEN eintraege=501 typen=1
            ak7-500-woerter=GELADEN eintraege=500 typen=1
            ak7-ungueltiges-utf8=FEHLERHAFT [ABSCHNITT_OHNE_EINTRAG@8, UNGUELTIGES_ZEICHEN@12]
            ak7-ueber-profilgrenze=FEHLERHAFT [DATEI_ZU_GROSS@0]
            form-bom=GELADEN eintraege=2 typen=2
            form-crlf=GELADEN eintraege=2 typen=2
            form-kommentar=GELADEN eintraege=1 typen=1
            form-leerzeile=GELADEN eintraege=1 typen=1
            form-kopf-vertauscht=GELADEN eintraege=1 typen=1
            form-ohne-stufe-und-schreibweise=GELADEN eintraege=1 typen=1
            form-ohne-anzeige=GELADEN eintraege=1 typen=1
            form-abschnitte-unsortiert=GELADEN eintraege=2 typen=2
            form-ohne-lf-am-ende=GELADEN eintraege=2 typen=2
            marke-in-zeile=FEHLERHAFT [ABSCHNITT_OHNE_EINTRAG@3, UNBEKANNTER_SCHLUESSEL@4]
            """;

    private static String pruefeDatei(byte[] daten) {
        ProfilZustand z = ProfilLeser.lesen(daten, PRUEFSUMME);
        if (z.art() == ProfilZustand.Art.GELADEN) {
            return "GELADEN eintraege=" + z.eintraege() + " typen=" + z.anzeigenamen().size();
        }
        List<String> fehler = new ArrayList<>();
        for (ProfilFehler f : z.fehler()) {
            fehler.add(f.art().name() + "@" + f.zeile());
        }
        return "FEHLERHAFT " + fehler + (z.weitereFehler() ? "+" : "");
    }

    private static String woerter(int zahl) {
        String[] liste = new String[zahl];
        for (int i = 0; i < zahl; i++) {
            liste[i] = "WortNr" + i + "Q";
        }
        return abschnitt("PROGRAMM", "Programm", liste);
    }

    private static byte[] ungueltigesUtf8() {
        byte[] daten = utf8(E1);
        daten[daten.length - 3] = (byte) 0xFF;
        return daten;
    }

    private static byte[] zuGross() {
        StringBuilder b = new StringBuilder(KOPF);
        String zeile = "# " + "x".repeat(500) + "\n";
        while (b.length() <= ProfilLeser.MAX_BYTES) {
            b.append(zeile);
        }
        b.append(abschnitt("PROGRAMM", "Programm", "ArvisPro"));
        return utf8(b.toString());
    }

    private static byte[] mitBom() {
        byte[] daten = utf8(E1);
        byte[] bom = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
        byte[] aus = new byte[daten.length + 3];
        System.arraycopy(bom, 0, aus, 0, 3);
        System.arraycopy(daten, 0, aus, 3, daten.length);
        return aus;
    }

    @Test
    void v4_profilPruefer_gemesseneAntwortenAufInhalteDerEigenenBegriffe() {
        Map<String, String> faelle = new LinkedHashMap<>();
        faelle.put("e1", pruefeDatei(utf8(E1)));
        faelle.put("nur-kopf", pruefeDatei(utf8(KOPF)));
        faelle.put("leer",pruefeDatei(new byte[0]));
        faelle.put("kopf-anderer-name", pruefeDatei(utf8("profil-version = 1\nprofil-name = Beispiel-KV\n"
                + abschnitt("PROGRAMM", "Programm", "ArvisPro"))));
        faelle.put("typ-host", pruefeDatei(utf8(KOPF + abschnitt("HOST", "Server", "SRV-APP07"))));
        faelle.put("typ-dbdienst", pruefeDatei(utf8(KOPF + abschnitt("DBDIENST", "Datenbankdienst", "OraProd"))));
        faelle.put("typ-pfad", pruefeDatei(utf8(KOPF + abschnitt("PFAD", "Pfad", "ArvisPro"))));
        faelle.put("typ-text", pruefeDatei(utf8(KOPF + abschnitt("TEXT", "Text", "ArvisPro"))));
        faelle.put("wort-ab", pruefeDatei(utf8(KOPF + abschnitt("PROGRAMM", "Programm", "Ab"))));
        faelle.put("wort-ziffern", pruefeDatei(utf8(KOPF + abschnitt("PROGRAMM", "Programm", "48213"))));
        faelle.put("wort-nur-bindestriche", pruefeDatei(utf8(KOPF + abschnitt("PROGRAMM", "Programm", "---"))));
        faelle.put("wort-bindestrich-anfang",
                pruefeDatei(utf8(KOPF + abschnitt("PROGRAMM", "Programm", "-ArvisPro"))));
        faelle.put("wort-bindestrich-ende",
                pruefeDatei(utf8(KOPF + abschnitt("PROGRAMM", "Programm", "ArvisPro-"))));
        faelle.put("wort-leerzeichen", pruefeDatei(utf8(KOPF + abschnitt("PROGRAMM", "Programm", "Arvis Pro"))));
        faelle.put("wort-punkt", pruefeDatei(utf8(KOPF + abschnitt("PROGRAMM", "Programm", "Arvis.Pro"))));
        faelle.put("wort-umlaut", pruefeDatei(utf8(KOPF + abschnitt("PROGRAMM", "Programm",
                "Gr" + UE + SZ + "enordnung"))));
        faelle.put("wort-128-einheiten", pruefeDatei(utf8(KOPF + abschnitt("PROGRAMM", "Programm",
                "a".repeat(128)))));
        faelle.put("wort-129-einheiten", pruefeDatei(utf8(KOPF + abschnitt("PROGRAMM", "Programm",
                "a".repeat(129)))));
        faelle.put("wort-64-ersatzpaare", pruefeDatei(utf8(KOPF + abschnitt("PROGRAMM", "Programm",
                FETT_A.repeat(64)))));
        faelle.put("wort-65-ersatzpaare", pruefeDatei(utf8(KOPF + abschnitt("PROGRAMM", "Programm",
                FETT_A.repeat(65)))));
        faelle.put("doppelt-ein-abschnitt", pruefeDatei(utf8(KOPF + abschnitt("PROGRAMM", "Programm", "ArvisPro",
                "ArvisPro"))));
        faelle.put("doppelt-gefaltet-ein-abschnitt", pruefeDatei(utf8(KOPF + abschnitt("PROGRAMM", "Programm",
                "ArvisPro", "ARVISPRO"))));
        faelle.put("doppelt-zwei-abschnitte", pruefeDatei(utf8(KOPF + abschnitt("HOST", "Server", "ArvisPro")
                + abschnitt("PROGRAMM", "Programm", "ArvisPro"))));
        faelle.put("doppelt-gefaltet-zwei-abschnitte", pruefeDatei(utf8(KOPF + abschnitt("HOST", "Server",
                "ARVISPRO") + abschnitt("PROGRAMM", "Programm", "ArvisPro"))));
        faelle.put("ak7-praefix", pruefeDatei(utf8(KOPF + abschnittMit("PROGRAMM", "Programm", "praefix = svc_\n",
                "ArvisPro"))));
        faelle.put("ak7-muster", pruefeDatei(utf8(KOPF + abschnittMit("PROGRAMM", "Programm", "muster = ABR_*\n",
                "ArvisPro"))));
        faelle.put("ak7-domaene", pruefeDatei(utf8(KOPF + abschnittMit("PROGRAMM", "Programm", "domaene = KVBSP\n",
                "ArvisPro"))));
        faelle.put("ak7-kontext", pruefeDatei(utf8(KOPF + abschnittMit("PROGRAMM", "Programm", "kontext = Schema\n",
                "ArvisPro"))));
        faelle.put("ak7-ausser", pruefeDatei(utf8(KOPF + abschnittMit("PROGRAMM", "Programm", "ausser = abc\n",
                "ArvisPro"))));
        faelle.put("ak7-stufe-wahrscheinlich", pruefeDatei(utf8(KOPF + "[PROGRAMM]\nanzeige = Programm\n"
                + "stufe = wahrscheinlich\nschreibweise = egal\nwort = ArvisPro\n")));
        faelle.put("ak7-schreibweise-genau", pruefeDatei(utf8(KOPF + "[PROGRAMM]\nanzeige = Programm\n"
                + "stufe = sicher\nschreibweise = genau\nwort = ArvisPro\n")));
        faelle.put("ak7-501-woerter", pruefeDatei(utf8(KOPF + woerter(501))));
        faelle.put("ak7-500-woerter", pruefeDatei(utf8(KOPF + woerter(500))));
        faelle.put("ak7-ungueltiges-utf8", pruefeDatei(ungueltigesUtf8()));
        faelle.put("ak7-ueber-profilgrenze", pruefeDatei(zuGross()));
        faelle.put("form-bom", pruefeDatei(mitBom()));
        faelle.put("form-crlf", pruefeDatei(utf8(E1.replace("\n", "\r\n"))));
        faelle.put("form-kommentar", pruefeDatei(utf8(KOPF + "# Kommentar\n" + abschnitt("PROGRAMM", "Programm",
                "ArvisPro"))));
        faelle.put("form-leerzeile", pruefeDatei(utf8(KOPF + "\n" + abschnitt("PROGRAMM", "Programm",
                "ArvisPro"))));
        faelle.put("form-kopf-vertauscht", pruefeDatei(utf8("profil-name = Eigene Begriffe\nprofil-version = 1\n"
                + abschnitt("PROGRAMM", "Programm", "ArvisPro"))));
        faelle.put("form-ohne-stufe-und-schreibweise", pruefeDatei(utf8(KOPF
                + "[PROGRAMM]\nanzeige = Programm\nwort = ArvisPro\n")));
        faelle.put("form-ohne-anzeige", pruefeDatei(utf8(KOPF + "[PROGRAMM]\nstufe = sicher\n"
                + "schreibweise = egal\nwort = ArvisPro\n")));
        faelle.put("form-abschnitte-unsortiert", pruefeDatei(utf8(KOPF + abschnitt("PROGRAMM", "Programm",
                "ArvisPro") + abschnitt("HOST", "Server", "SRV-APP07"))));
        faelle.put("form-ohne-lf-am-ende", pruefeDatei(utf8(E1.substring(0, E1.length() - 1))));
        faelle.put("marke-in-zeile", pruefeDatei(utf8(KOPF + "[PROGRAMM]\nBegriffMarke7Q = x\n")));
        assertEquals(SOLL_V4, zeilen(faelle), "V-4");
    }

    @Test
    void v4_e1LaedtImmer_harteVorbedingung() {
        ProfilZustand z = ProfilLeser.lesen(utf8(E1), PRUEFSUMME);
        assertEquals(ProfilZustand.Art.GELADEN, z.art());
        assertEquals(2, z.eintraege());
        assertTrue(Map.of("HOST", "Server", "PROGRAMM", "Programm").equals(Map.copyOf(z.anzeigenamen())),
                "Anzeigenamen");
    }

    // ------------------------------------------------------------------ V-5: Wortregel des Profil-Erkenners

    private static String satz(String beispiel) {
        return "Dienst " + beispiel + " laeuft";
    }

    /** Fall mit erwartetem Fund: Text und das Wort, wie es im Text steht. */
    private record Treffer(String id, String text, String wort) {
    }

    private static List<Treffer> treffer() {
        return List.of(
                new Treffer("a01", satz("ArvisPro"), "ArvisPro"),
                new Treffer("a02", satz("(ArvisPro)"), "ArvisPro"),
                new Treffer("a03", satz(ANF_UNTEN + "ArvisPro" + ANF_OBEN), "ArvisPro"),
                new Treffer("a04", satz("ArvisPro."), "ArvisPro"),
                new Treffer("a05", satz("ArvisPro,"), "ArvisPro"),
                new Treffer("a06", satz("ArvisPro.exe"), "ArvisPro"),
                new Treffer("a07", satz("ArvisPro/logs"), "ArvisPro"),
                new Treffer("a08", satz("arvispro"), "arvispro"),
                new Treffer("a09", satz("ARVISPRO"), "ARVISPRO"),
                new Treffer("a10", "ArvisPro laeuft", "ArvisPro"),
                new Treffer("a11", "Dienst ArvisPro", "ArvisPro"),
                new Treffer("a12", "ArvisPro", "ArvisPro"),
                new Treffer("a13", "Dienst " + EMOJI + "ArvisPro" + EMOJI + " laeuft", "ArvisPro"),
                new Treffer("a14", satz("-ArvisPro"), "ArvisPro"),
                new Treffer("a15", satz("ArvisPro-"), "ArvisPro"),
                new Treffer("a16", satz("ArvisPro:"), "ArvisPro"),
                new Treffer("a17", "ArvisPro.exe", "ArvisPro"),
                new Treffer("a18", "ArvisPro/logs", "ArvisPro"));
    }

    private static List<String> keineTreffer() {
        return List.of(satz("ArvisPros"), satz("MyArvisPro"), satz("ArvisPro2"), satz("ArvisPro_x"),
                satz("ArvisPro-Server"), satz("Arvis Pro"), satz("ArvisPr"), satz("Arvis"),
                satz("ArvisPro" + FETT_A), satz("x" + EMOJI + "ArvisProx"));
    }

    @Test
    void v5_profilErkennerMitE1_wortregel_hartePruefung() {
        Recognizer e = erkenner(E1);
        for (Treffer t : treffer()) {
            List<Finding> funde = e.detect(t.text());
            assertEquals(1, funde.size(), t.id() + ": Zahl der Funde");
            Finding f = funde.get(0);
            int von = t.text().indexOf(t.wort());
            assertEquals(von, f.start(), t.id() + ": Beginn");
            assertEquals(von + t.wort().length(), f.end(), t.id() + ": Ende");
            assertTrue(t.wort().equals(f.originalValue()), t.id() + ": Wert");
            assertEquals("PROGRAMM", f.type().name(), t.id() + ": Typ");
            assertEquals(0.95, f.confidence(), t.id() + ": Konfidenz");
            assertEquals("profil-wort", f.source(), t.id() + ": Quelle");
            assertEquals(ConfidenceLevel.SICHER, ConfidenceLevel.of(f.confidence()), t.id() + ": Stufe");
        }
        List<String> keine = keineTreffer();
        for (int i = 0; i < keine.size(); i++) {
            assertTrue(e.detect(keine.get(i)).isEmpty(), "kein Fund Nr. " + i);
        }
    }

    @Test
    void v5_ersatzzeichenpaarWirdNieGeschnitten() {
        Recognizer e = erkenner(E1);
        String text = "Dienst " + EMOJI + "ArvisPro" + EMOJI + " laeuft";
        for (Finding f : e.detect(text)) {
            assertFalse(Character.isLowSurrogate(text.charAt(f.start())), "Beginn mitten im Paar");
            assertFalse(f.end() < text.length() && Character.isLowSurrogate(text.charAt(f.end())),
                    "Ende mitten im Paar");
        }
    }

    @Test
    void v5_kandidatenDerAnderenBegriffe() {
        Recognizer e = erkenner(E1_KONTO);
        String text = "Der Dienst svc_abr_export auf SRV-APP07 laeuft; SRV-APP07.kvbsp.local";
        List<Finding> funde = e.detect(text);
        List<String> ist = new ArrayList<>();
        for (Finding f : funde) {
            ist.add(beschreibe(f));
        }
        // svc_abr_export, SRV-APP07 und SRV-APP07 am Anfang des FQDN: der Wortlauf endet am Punkt
        assertEquals(3, funde.size(), "drei Kandidaten: " + ist);
        assertEquals("KONTO[11,25)0.95:profil-wort", ist.get(0));
        assertEquals("HOST[30,39)0.95:profil-wort", ist.get(1));
        assertEquals("HOST[48,57)0.95:profil-wort", ist.get(2));
        // Der Kandidat im FQDN entfaellt in der Lueckenstufe: der Server-Fund bleibt, kein eigener Fund dort
        List<Finding> neu = BegriffeStufenHilfe.prototyp(null, e).apply(text);
        int eigene = 0;
        for (Finding f : neu) {
            if (BegriffeStufenHilfe.QUELLE_EIGENER_BEGRIFF.equals(f.source())) {
                eigene++;
                assertTrue(f.start() < 48, "eigener Fund im FQDN");
            }
        }
        assertEquals(2, eigene, "zwei eigene Funde");
    }

    // ------------------------------------------------------------------ V-6: heute

    /**
     * Gemessen in T-1: Alle AK-26-Texte (Treffer wie Fast-Treffer) sind heute frei. AK-34: Pfad, URL und E-Mail je
     * ein Fund ueber den ganzen Text, ebenso der FQDN (HOST, Quelle fqdn); der Satz mit SRV-APP07 und der Satz mit
     * ArvisPro im Ticket sind frei. AK-37: genau ein PASSWORT-Fund ueber das Passwort.
     */
    private static final String SOLL_V6 = """
            v6.ak26.a01=keine
            v6.ak26.a02=keine
            v6.ak26.a03=keine
            v6.ak26.a04=keine
            v6.ak26.a05=keine
            v6.ak26.a06=keine
            v6.ak26.a07=keine
            v6.ak26.a08=keine
            v6.ak26.a09=keine
            v6.ak26.a10=keine
            v6.ak26.a11=keine
            v6.ak26.a12=keine
            v6.ak26.a13=keine
            v6.ak26.a14=keine
            v6.ak26.a15=keine
            v6.ak26.a16=keine
            v6.ak26.a17=keine
            v6.ak26.a18=keine
            v6.ak26.k0=keine
            v6.ak26.k1=keine
            v6.ak26.k2=keine
            v6.ak26.k3=keine
            v6.ak26.k4=keine
            v6.ak26.k5=keine
            v6.ak26.k6=keine
            v6.ak26.k7=keine
            v6.ak26.k8=keine
            v6.ak26.k9=keine
            v6.ak34.0=PFAD[0,32)0.95:pfad-laufwerk
            v6.ak34.1=URL[0,33)0.95:url
            v6.ak34.2=EMAIL[0,22)0.95:email
            v6.ak34.3=HOST[0,21)0.9:fqdn
            v6.ak34.4=keine
            v6.ak34.5=keine
            v6.ak37=PASSWORT[10,21)0.95:passwort-kontext
            v6.ak37.teil=PASSWORT[10,21)0.95:passwort-kontext
            """;

    @Test
    void v6_heute_ak26TexteFrei_ak34TexteEinFund_ak37PasswortFund() {
        TextScanner standard = TextScanner.standard();
        Map<String, String> ist = new LinkedHashMap<>();
        for (Treffer t : treffer()) {
            ist.put("v6.ak26." + t.id(), beschreibe(standard.scan(t.text())));
        }
        List<String> keine = keineTreffer();
        for (int i = 0; i < keine.size(); i++) {
            ist.put("v6.ak26.k" + i, beschreibe(standard.scan(keine.get(i))));
        }
        String[] ak34 = {"D:\\Apps\\ArvisPro\\logs\\export.log", "https://wiki.kvbsp.local/ArvisPro",
            "arvis@ArvisPro.example", "SRV-APP07.kvbsp.local", "Der Server SRV-APP07 antwortet nicht",
            "Seit dem Update auf Version 4.2 von ArvisPro kann der Export nicht geschrieben werden"};
        for (int i = 0; i < ak34.length; i++) {
            ist.put("v6.ak34." + i, beschreibe(standard.scan(ak34[i])));
        }
        ist.put("v6.ak37", beschreibe(standard.scan("Passwort: Sommer2026!")));
        ist.put("v6.ak37.teil", beschreibe(standard.scan("Passwort: Sommer2026! und Sommer")));
        assertEquals(SOLL_V6, zeilen(ist), "V-6");
    }

    // ------------------------------------------------------------------ V-7: Teilueberlappung

    /** 0 frei, 1 ganz in einem Fund, 2 nur teilweise. */
    static int ueberlappung(int von, int bis, List<Finding> alt) {
        boolean beruehrt = false;
        for (Finding f : alt) {
            if (f.start() <= von && bis <= f.end()) {
                return 1;
            }
            if (von < f.end() && f.start() < bis) {
                beruehrt = true;
            }
        }
        return beruehrt ? 2 : 0;
    }

    private static boolean wortzeichen(int cp) {
        if (Character.isLetterOrDigit(cp) || cp == '_' || cp == '-') {
            return true;
        }
        int typ = Character.getType(cp);
        return typ == Character.NON_SPACING_MARK || typ == Character.COMBINING_SPACING_MARK
                || typ == Character.ENCLOSING_MARK;
    }

    /** Die moeglichen Begriffe eines Textes: Laeufe aus Wortzeichen, Bindestriche am Rand abgeschnitten (P-6). */
    static List<int[]> moeglicheBegriffe(String text) {
        List<int[]> liste = new ArrayList<>();
        int n = text.length();
        int i = 0;
        while (i < n) {
            int cp = text.codePointAt(i);
            if (!wortzeichen(cp)) {
                i += Character.charCount(cp);
                continue;
            }
            int start = i;
            int ende = i;
            while (ende < n && wortzeichen(text.codePointAt(ende))) {
                ende += Character.charCount(text.codePointAt(ende));
            }
            i = ende;
            int s = start;
            int e = ende;
            while (s < e && text.charAt(s) == '-') {
                s++;
            }
            while (e > s && text.charAt(e - 1) == '-') {
                e--;
            }
            if (e - s >= 3 && e - s <= 128 && hatBuchstaben(text, s, e)) {
                liste.add(new int[] {s, e});
            }
        }
        return liste;
    }

    private static boolean hatBuchstaben(String text, int von, int bis) {
        for (int p = von; p < bis; p += Character.charCount(text.codePointAt(p))) {
            if (Character.isLetter(text.codePointAt(p))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Gemessen in T-1 (G-11, AK-35): Zwei Faelle mit Teilueberlappung: {@code ArvisPro-192} vor der IP-Adresse und
     * {@code 47-ArvisPro} hinter ihr. Der IP-Fund bleibt feldgleich; das Stueck des Begriffs ausserhalb bleibt als
     * eigener Fund mit eigenem Typ ungekuerzt ({@code ArvisPro-} mit dem Bindestrich, {@code -ArvisPro} mit dem
     * Bindestrich). Pfad, E-Mail, URL, FQDN und PASSWORT liegen den Begriff ganz ein: kein eigener Fund; im
     * Passwort-Nachbarfall gehoert der Begriff sogar zum Passwort-Fund. Ohne Fund des Bestands (ein Punkt vor einem
     * unbekannten Label) bleibt der Begriff ein eigener Fund.
     */
    private static final String SOLL_V7_GEBAUT = """
            v7.ip-hinten.alt=IP[14,24)0.85:ipv4
            v7.ip-hinten.kandidaten=PROGRAMM[5,17)0.95:profil-wort
            v7.ip-hinten.neu=PROGRAMM[5,14)0.95:eigener-begriff IP[14,24)0.85:ipv4
            v7.ip-vorn.alt=IP[5,15)0.85:ipv4
            v7.ip-vorn.kandidaten=PROGRAMM[13,24)0.95:profil-wort
            v7.ip-vorn.neu=IP[5,15)0.85:ipv4 PROGRAMM[15,24)0.95:eigener-begriff
            v7.pfad-hinten.alt=PFAD[6,28)0.95:pfad-laufwerk
            v7.pfad-hinten.kandidaten=PROGRAMM[16,28)0.95:profil-wort
            v7.pfad-hinten.neu=PFAD[6,28)0.95:pfad-laufwerk
            v7.mail-vorn.alt=EMAIL[5,35)0.95:email
            v7.mail-vorn.kandidaten=PROGRAMM[5,15)0.95:profil-wort
            v7.mail-vorn.neu=EMAIL[5,35)0.95:email
            v7.url-ganz.alt=URL[6,41)0.95:url
            v7.url-ganz.kandidaten=PROGRAMM[31,41)0.95:profil-wort
            v7.url-ganz.neu=URL[6,41)0.95:url
            v7.fqdn-ganz.alt=HOST[6,27)0.9:fqdn
            v7.fqdn-ganz.kandidaten=PROGRAMM[6,15)0.95:profil-wort
            v7.fqdn-ganz.neu=HOST[6,27)0.9:fqdn
            v7.fqdn-hinten.alt=keine
            v7.fqdn-hinten.kandidaten=PROGRAMM[16,30)0.95:profil-wort
            v7.fqdn-hinten.neu=PROGRAMM[16,30)0.95:eigener-begriff
            v7.passwort-teil.alt=PASSWORT[10,21)0.95:passwort-kontext
            v7.passwort-teil.kandidaten=PROGRAMM[10,20)0.95:profil-wort
            v7.passwort-teil.neu=PASSWORT[10,21)0.95:passwort-kontext
            v7.passwort-nachbar.alt=PASSWORT[10,29)0.95:passwort-kontext
            v7.passwort-nachbar.kandidaten=PROGRAMM[21,29)0.95:profil-wort
            v7.passwort-nachbar.neu=PASSWORT[10,29)0.95:passwort-kontext
            """;

    private static void gebautFall(Map<String, String> ist, String id, String begriff, String text) {
        Recognizer e = erkenner(KOPF + abschnitt("PROGRAMM", "Programm", begriff));
        ist.put("v7." + id + ".alt", beschreibe(TextScanner.standard().scan(text)));
        ist.put("v7." + id + ".kandidaten", beschreibe(e.detect(text)));
        ist.put("v7." + id + ".neu", beschreibe(BegriffeStufenHilfe.prototyp(null, e).apply(text)));
    }

    @Test
    void v7_teilueberlappung_gebauteFaelle() {
        Map<String, String> ist = new LinkedHashMap<>();
        gebautFall(ist, "ip-hinten", "ArvisPro-192", "Host ArvisPro-192.0.2.47 erreichbar");
        gebautFall(ist, "ip-vorn", "47-ArvisPro", "Host 192.0.2.47-ArvisPro erreichbar");
        gebautFall(ist, "pfad-hinten", "log-ArvisPro", "Datei C:\\Temp\\x.log-ArvisPro offen");
        gebautFall(ist, "mail-vorn", "ArvisPro-a", "Mail ArvisPro-a@kv-beispiel.example ok");
        gebautFall(ist, "url-ganz", "ArvisPro-x", "Siehe https://wiki.kvbsp.local/ArvisPro-x jetzt");
        gebautFall(ist, "fqdn-ganz", "SRV-APP07", "Siehe SRV-APP07.kvbsp.local jetzt");
        gebautFall(ist, "fqdn-hinten", "kvbsp-ArvisPro", "Siehe SRV-APP07.kvbsp-ArvisPro jetzt");
        gebautFall(ist, "passwort-teil", "Sommer2026", "Passwort: Sommer2026! wurde gesetzt");
        gebautFall(ist, "passwort-nachbar", "ArvisPro", "Passwort: Sommer2026!ArvisPro wurde gesetzt");
        assertEquals(SOLL_V7_GEBAUT, zeilen(ist), "V-7 gebaute Faelle");
    }

    /** 500 erfundene Begriffe: ArvisPro, SRV-APP07, svc_abr_export und 497 Silbenwoerter (fester Seed). */
    private static String inhalt500() {
        Random r = new Random(20261204L);
        String[] kons = {"b", "d", "f", "g", "k", "l", "m", "n", "p", "r", "s", "t", "v", "z"};
        String[] vokale = {"a", "e", "i", "o", "u"};
        Set<String> gesehen = new HashSet<>(List.of("arvispro", "srv-app07", "svc_abr_export"));
        List<String> woerter = new ArrayList<>();
        while (woerter.size() < 497) {
            StringBuilder b = new StringBuilder();
            int silben = 3 + r.nextInt(3);
            for (int i = 0; i < silben; i++) {
                b.append(kons[r.nextInt(kons.length)]).append(vokale[r.nextInt(vokale.length)]);
            }
            String w = Character.toUpperCase(b.charAt(0)) + b.substring(1);
            if (gesehen.add(w.toLowerCase(Locale.ROOT))) {
                woerter.add(w);
            }
        }
        return KOPF + abschnitt("HOST", "Server", "SRV-APP07") + abschnitt("KONTO", "Konto", "svc_abr_export")
                + abschnitt("PROGRAMM", "Programm", prepend("ArvisPro", woerter));
    }

    private static String[] prepend(String erstes, List<String> rest) {
        List<String> liste = new ArrayList<>();
        liste.add(erstes);
        liste.addAll(rest);
        return liste.toArray(new String[0]);
    }

    private static final Set<String> TICKET_WOERTER = Set.of("arvispro", "srv-app07", "svc_abr_export");

    /**
     * Gemessen in T-1. {@code 500er}: Kandidaten des 500er-Satzes (drei Ticket-Woerter und 497 erfundene
     * Silbenwoerter) je Menge: frei, ganz in einem Fund von heute, nur teilweise in einem Fund. Es gibt in keiner
     * der 22 Mengen einen Kandidaten mit Teilueberlappung; die Kandidaten kommen aus den Ticket-Woertern in
     * Negativkorpus (6), Positivkorpus (2), Negativ-Generator (2 859) und Referenz-Ticket (5), die erfundenen
     * Silbenwoerter treffen nirgends. {@code ernte}: Obergrenze, wenn jedes moegliche Wort des Textes (Lauf aus
     * Wortzeichen, 3 bis 128 Einheiten, ein Buchstabe, Bindestriche am Rand abgeschnitten) ein Begriff waere; das
     * sind die Stellen, an denen ein Begriff einen Fund von heute nur teilweise ueberlappen koennte
     * ({@code ernteTypen}: Zahl je Typ des teilweise ueberlappten Funds).
     */
    private static final String SOLL_V7_MENGEN = """
            v7.500er.Teil 1=texte=1000 frei=0 ganz=0 teil=0 davonTicketwoerter=0
            v7.ernte.Teil 1=frei=1781 ganz=16625 teil=29
            v7.ernteTypen.Teil 1={IP=23, PFAD=6, URL=10}
            v7.500er.Teil 1b=texte=1000 frei=0 ganz=0 teil=0 davonTicketwoerter=0
            v7.ernte.Teil 1b=frei=3122 ganz=15364 teil=0
            v7.ernteTypen.Teil 1b={}
            v7.500er.Teil 1c=texte=1000 frei=0 ganz=0 teil=0 davonTicketwoerter=0
            v7.ernte.Teil 1c=frei=5502 ganz=779 teil=108
            v7.ernteTypen.Teil 1c={IK=61, LANR=47}
            v7.500er.Teil 1d=texte=1000 frei=0 ganz=0 teil=0 davonTicketwoerter=0
            v7.ernte.Teil 1d=frei=6193 ganz=185 teil=39
            v7.ernteTypen.Teil 1d={IK=27, LANR=12}
            v7.500er.Teil 1e=texte=1000 frei=0 ganz=0 teil=0 davonTicketwoerter=0
            v7.ernte.Teil 1e=frei=4015 ganz=157 teil=94
            v7.ernteTypen.Teil 1e={IK=53, LANR=41}
            v7.500er.Teil 1f=texte=1000 frei=0 ganz=0 teil=0 davonTicketwoerter=0
            v7.ernte.Teil 1f=frei=10752 ganz=5227 teil=188
            v7.ernteTypen.Teil 1f={IK=43, IP=99, KVNR=8, LANR=38}
            v7.500er.Teil 1g=texte=1000 frei=0 ganz=0 teil=0 davonTicketwoerter=0
            v7.ernte.Teil 1g=frei=8628 ganz=7293 teil=123
            v7.ernteTypen.Teil 1g={EMAIL=17, IK=44, IP=8, KVNR=5, LANR=49}
            v7.500er.Teil 1h=texte=1000 frei=0 ganz=0 teil=0 davonTicketwoerter=0
            v7.ernte.Teil 1h=frei=13512 ganz=693 teil=12
            v7.ernteTypen.Teil 1h={BSNR=3, IK=5, KVNR=1, LANR=3}
            v7.500er.Korpus=texte=327 frei=0 ganz=0 teil=0 davonTicketwoerter=0
            v7.ernte.Korpus=frei=322 ganz=174 teil=1
            v7.ernteTypen.Korpus={LANR=1}
            v7.500er.Korpus Teil 2=texte=101 frei=0 ganz=0 teil=0 davonTicketwoerter=0
            v7.ernte.Korpus Teil 2=frei=26 ganz=4 teil=0
            v7.ernteTypen.Korpus Teil 2={}
            v7.500er.Generatoren=texte=4000 frei=0 ganz=0 teil=0 davonTicketwoerter=0
            v7.ernte.Generatoren=frei=39842 ganz=2 teil=114
            v7.ernteTypen.Generatoren={IK=60, LANR=54}
            v7.500er.KVNR-Korpus=texte=143 frei=0 ganz=0 teil=0 davonTicketwoerter=0
            v7.ernte.KVNR-Korpus=frei=181 ganz=115 teil=2
            v7.ernteTypen.KVNR-Korpus={IK=1, LANR=1}
            v7.500er.KVNR-ohne-Kontext-Korpus=texte=139 frei=0 ganz=0 teil=0 davonTicketwoerter=0
            v7.ernte.KVNR-ohne-Kontext-Korpus=frei=294 ganz=65 teil=0
            v7.ernteTypen.KVNR-ohne-Kontext-Korpus={}
            v7.500er.BSNR-Korpus=texte=98 frei=0 ganz=0 teil=0 davonTicketwoerter=0
            v7.ernte.BSNR-Korpus=frei=118 ganz=14 teil=0
            v7.ernteTypen.BSNR-Korpus={}
            v7.500er.Teil 1i=texte=60000 frei=0 ganz=0 teil=0 davonTicketwoerter=0
            v7.ernte.Teil 1i=frei=106890 ganz=59028 teil=8779
            v7.ernteTypen.Teil 1i={BSNR=2777, EMAIL=109, IK=1210, IP=1515, KVNR=907, LANR=1761, PFAD=329, URL=803}
            v7.500er.Negativkorpus=texte=372 frei=5 ganz=1 teil=0 davonTicketwoerter=6
            v7.ernte.Negativkorpus=frei=1464 ganz=100 teil=0
            v7.ernteTypen.Negativkorpus={}
            v7.500er.Positivkorpus=texte=199 frei=2 ganz=0 teil=0 davonTicketwoerter=2
            v7.ernte.Positivkorpus=frei=405 ganz=857 teil=0
            v7.ernteTypen.Positivkorpus={}
            v7.500er.Negativ-Generator=texte=100000 frei=2859 ganz=0 teil=0 davonTicketwoerter=2859
            v7.ernte.Negativ-Generator=frei=601133 ganz=0 teil=0
            v7.ernteTypen.Negativ-Generator={}
            v7.500er.Positiv-Generator=texte=100000 frei=0 ganz=0 teil=0 davonTicketwoerter=0
            v7.ernte.Positiv-Generator=frei=435465 ganz=250147 teil=0
            v7.ernteTypen.Positiv-Generator={}
            v7.500er.Verletzend-Generator=texte=100000 frei=0 ganz=0 teil=0 davonTicketwoerter=0
            v7.ernte.Verletzend-Generator=frei=498162 ganz=0 teil=0
            v7.ernteTypen.Verletzend-Generator={}
            v7.500er.Mischmenge=texte=100000 frei=0 ganz=0 teil=0 davonTicketwoerter=0
            v7.ernte.Mischmenge=frei=237240 ganz=624823 teil=2535
            v7.ernteTypen.Mischmenge={DBDIENST=7, EMAIL=16, IK=459, IP=634, KVNR=436, LANR=395, \
            PASSWORT=271, PFAD=382, TOKEN=242, URL=214}
            v7.500er.Referenz-Ticket=texte=1 frei=4 ganz=1 teil=0 davonTicketwoerter=5
            v7.ernte.Referenz-Ticket=frei=66 ganz=29 teil=0
            v7.ernteTypen.Referenz-Ticket={}
            """;

    @Test
    void v7_teilueberlappung_ueberDie22Mengen_mitDem500erSatzUndAlleMoeglichenBegriffe() {
        String inhalt = inhalt500();
        ProfilZustand z = ProfilLeser.lesen(utf8(inhalt), PRUEFSUMME);
        assertEquals(ProfilZustand.Art.GELADEN, z.art(), "500er-Satz laedt");
        assertEquals(500, z.eintraege(), "500 Begriffe");
        Recognizer satz = z.erkenner();
        TextScanner standard = TextScanner.standard();
        Map<String, String> ist = new LinkedHashMap<>();
        for (String name : ProfilStandSiegelTest.NAMEN) {
            int[] satzZahl = new int[3];
            int[] ernteZahl = new int[3];
            int ticketWoerter = 0;
            Map<String, Integer> teilTypen = new TreeMap<>();
            List<String> texte = ProfilStandSiegelTest.texte(name);
            for (String text : texte) {
                // Umgestellt durch personennamen-erkennung T-3 (Regel 1, Plan 6.4): alt: standard.scan(text); neu: ohne
                // die Funde der fuenf Quellen des Features (Gemessen: ohne Filter schlaegt der Test an, weil in den
                // Mengen Teil 1c bis 1h, Korpus und Generatoren NAME-Funde entstehen); Erwartungen unveraendert.
                List<Finding> alt = NameStand.ohneNamenFunde(standard.scan(text));
                for (Finding k : satz.detect(text)) {
                    satzZahl[ueberlappung(k.start(), k.end(), alt)]++;
                    if (TICKET_WOERTER.contains(k.originalValue().toLowerCase(Locale.ROOT))) {
                        ticketWoerter++;
                    }
                }
                for (int[] w : moeglicheBegriffe(text)) {
                    int art = ueberlappung(w[0], w[1], alt);
                    ernteZahl[art]++;
                    if (art == 2) {
                        Set<String> typen = new TreeSet<>();
                        for (Finding f : alt) {
                            if (w[0] < f.end() && f.start() < w[1]) {
                                typen.add(f.type().name());
                            }
                        }
                        typen.forEach(t -> teilTypen.merge(t, 1, Integer::sum));
                    }
                }
            }
            ist.put("v7.500er." + name, "texte=" + texte.size() + " frei=" + satzZahl[0] + " ganz=" + satzZahl[1]
                    + " teil=" + satzZahl[2] + " davonTicketwoerter=" + ticketWoerter);
            ist.put("v7.ernte." + name, "frei=" + ernteZahl[0] + " ganz=" + ernteZahl[1] + " teil=" + ernteZahl[2]);
            ist.put("v7.ernteTypen." + name, teilTypen.toString());
        }
        assertEquals(SOLL_V7_MENGEN, zeilen(ist), "V-7 Mengen");
    }

    // ------------------------------------------------------------------ V-9: Laufzeit heute

    private static long mittel(long[] werte) {
        long[] kopie = werte.clone();
        Arrays.sort(kopie);
        return kopie[kopie.length / 2];
    }

    /**
     * V-9: Die elf Eingaben aus {@code ProfilGrenzlastEingaben} mit dem Maximalprofil (je eine Million Zeichen) durch
     * den heutigen {@link ProfilScanner}; Median aus fuenf Laeufen je Eingabe, getrennt fuer den Scan und fuer die
     * drei Schritte Scan, Pseudonymisierung, Rueckuebersetzung. Die Zeiten sind Vergleichswerte fuer AK-51 (Mediane
     * in Millisekunden, gemessen in T-1 auf dem Entwicklungsrechner, ein einzelner Lauf dieses Tests): Scan fuer die
     * Eingaben 0 bis 10: 312, 306, 268, 250, 278, 301, 244, 583, 277, 307, 335. Pseudonymisierung und
     * Rueckuebersetzung: Eingabe 1 (10 000 Funde) 5 und 3, Eingabe 10 (45 454 Funde) 8 und 5, alle anderen hoechstens
     * 1. Zeiten lassen sich nicht festschreiben; eingefroren sind die Fundzahlen und die
     * Schranke von zwei Sekunden je Schritt.
     */
    @Test
    void v9_laufzeitHeute_elfEingabenMitDemMaximalprofil() {
        Recognizer profil = ProfilLeser.lesen(utf8(ProfilGrenzlastEingaben.profilMax()), "ab".repeat(32))
                .erkenner();
        ProfilScanner scanner = new ProfilScanner(TextScanner.standard(), profil);
        Pseudonymizer pseudonymizer = new Pseudonymizer();
        Reidentifier reidentifier = new Reidentifier();
        List<ProfilGrenzlastEingaben.Eingabe> eingaben = ProfilGrenzlastEingaben.eingaben();
        assertEquals(11, eingaben.size(), "elf Eingaben");
        for (int n = 0; n < eingaben.size(); n++) {
            ProfilGrenzlastEingaben.Eingabe e = eingaben.get(n);
            long[] scan = new long[5];
            long[] pseudo = new long[5];
            long[] zurueck = new long[5];
            int funde = -1;
            for (int lauf = 0; lauf < 5; lauf++) {
                long t0 = System.nanoTime();
                List<Finding> liste = scanner.scan(e.text());
                long t1 = System.nanoTime();
                PseudonymizationResult p = pseudonymizer.pseudonymize(e.text(), liste);
                long t2 = System.nanoTime();
                boolean gleich = e.text().equals(reidentifier.restore(p.text(), p.mapping()).text());
                long t3 = System.nanoTime();
                assertTrue(gleich, "Eingabe " + n + ": Roundtrip");
                scan[lauf] = (t1 - t0) / 1_000_000;
                pseudo[lauf] = (t2 - t1) / 1_000_000;
                zurueck[lauf] = (t3 - t2) / 1_000_000;
                funde = liste.size();
            }
            assertEquals(e.funde(), funde, "Eingabe " + n + ": Fundzahl");
            long ms = mittel(scan);
            long ms2 = mittel(pseudo);
            long ms3 = mittel(zurueck);
            assertTrue(ms < 2000 && ms2 < 2000 && ms3 < 2000, "Eingabe " + n + ": ueber zwei Sekunden");
        }
    }

    // ------------------------------------------------------------------ Gegenproben der Messhilfen

    private static Finding f(int von, int bis) {
        String t = "abcdefghijklmnopqrstuvwxyz";
        return new Finding(PROGRAMM, t.substring(von, bis), von, bis, 0.9, "kuenstlich");
    }

    @Test
    void gegenprobe_lage() {
        List<Finding> funde = List.of(f(5, 10));
        assertEquals("FREI", lage(0, 5, funde));
        assertEquals("FREI", lage(10, 12, funde));
        assertEquals("TEIL", lage(3, 7, funde));
        assertEquals("TEIL", lage(8, 12, funde));
        assertEquals("VOLL", lage(6, 9, funde));
        assertEquals("VOLL", lage(5, 10, funde));
    }

    @Test
    void gegenprobe_ueberlappung() {
        List<Finding> funde = List.of(f(5, 10), f(12, 14));
        assertEquals(0, ueberlappung(0, 5, funde), "davor");
        assertEquals(0, ueberlappung(10, 12, funde), "dazwischen");
        assertEquals(1, ueberlappung(6, 9, funde), "ganz innen");
        assertEquals(1, ueberlappung(5, 10, funde), "gleicher Bereich");
        assertEquals(2, ueberlappung(3, 7, funde), "vorn teilweise");
        assertEquals(2, ueberlappung(8, 11, funde), "hinten teilweise");
        assertEquals(2, ueberlappung(8, 13, funde), "zwei Funde teilweise");
        assertEquals(2, ueberlappung(4, 11, funde), "umschliesst");
    }

    @Test
    void gegenprobe_moeglicheBegriffe() {
        String text = "Der Dienst -ArvisPro- (SRV-APP07), v4.2 48213 ab " + EMOJI + "Wort" + EMOJI + " x_y";
        List<String> woerter = new ArrayList<>();
        for (int[] w : moeglicheBegriffe(text)) {
            woerter.add(text.substring(w[0], w[1]));
        }
        assertTrue(List.of("Der", "Dienst", "ArvisPro", "SRV-APP07", "Wort", "x_y").equals(woerter),
                "moegliche Begriffe");
    }

    @Test
    void gegenprobe_zeilenUndBeschreibung() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("a", "1");
        m.put("b", "2");
        assertEquals("a=1\nb=2\n", zeilen(m));
        assertEquals("keine", beschreibe(List.of()));
        assertEquals("PROGRAMM[5,10)0.9:kuenstlich", beschreibe(f(5, 10)));
        assertEquals(List.of(0, 9), vorkommen("ArvisPro und arvispro", "ArvisPro").stream().map(p -> p == 0 ? 0 : 9)
                .toList());
    }

    @Test
    void gegenprobe_pruefeDateiMeldetGeladenUndFehlerhaftOhneInhalt() {
        assertEquals("GELADEN eintraege=2 typen=2", pruefeDatei(utf8(E1)));
        String fehler = pruefeDatei(utf8(KOPF + "[PROGRAMM]\nBegriffMarke7Q = x\n"));
        assertTrue(fehler.startsWith("FEHLERHAFT"), "fehlerhaft");
        assertFalse(fehler.contains("Marke"), "Inhalt in der Meldung");
    }
}
