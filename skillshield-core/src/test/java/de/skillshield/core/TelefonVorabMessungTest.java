package de.skillshield.core;

import static de.skillshield.core.SynthetischeTelefon.N1;
import static de.skillshield.core.SynthetischeTelefon.N2;
import static de.skillshield.core.SynthetischeTelefon.N3;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.profil.EigeneBegriffe;
import de.skillshield.core.profil.ProfilLeser;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.NameStand;
import de.skillshield.core.recognizer.ProfilScanner;
import de.skillshield.core.recognizer.Recognizer;
import de.skillshield.core.recognizer.TelefonStand;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.TextScannerStandTelefon;
import de.skillshield.core.reidentify.ReidentificationResult;
import de.skillshield.core.reidentify.Reidentifier;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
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
 * Vorabmessung des heutigen Stands (Plan telefonnummern-erkennung, Kapitel 7.1, T-1; Anforderung OF-A1, OF-A3, AK-1
 * bis AK-22, AK-33, AK-34, AK-37): Die Beispiele der Anforderung laufen durch die eingefrorene Kopie
 * {@link TextScannerStandTelefon#ALT} und, mit einem Profil, durch {@link TelefonStand#altMitProfil(Recognizer)}; je
 * Fall sind die gemessenen Funde (Typ, Bereich, Konfidenz, Quelle) und die Lage der Wertpositionen festgehalten:
 * {@code FREI} (kein Fund auf dem Wert), {@code TEIL} (ein Fund deckt einen Teil ab) oder {@code VOLL} (der Wert ist
 * ganz abgedeckt). Die Werte sind der gemessene Ist-Stand und ab Abnahme von T-1 eingefroren (Plan, Kapitel 6.3);
 * sie sind keine Sollwerte des spaeteren Erkenners. Meldungen nennen nur Fall-ID, Typen, Zahlen und Quellen, nie
 * Texte oder Werte.
 *
 * <p>Fuer alle Faelle ohne Eintrag in {@link #ERWARTET} gilt der Standard: kein Fund und Lage {@code FREI} an jedem
 * Wert. Alle Faelle laufen ohne Profil, mit Profil A und mit Profil B; mit Profil gilt {@link #ERWARTET},
 * ueberschrieben durch {@link #ERWARTET_A} und {@link #ERWARTET_B} (nur die Faelle mit anderem Stand). Zahlen,
 * Auswertung der Vermutungen V-1 bis V-13 und die Grenzlast-Laufzeiten stehen im Bericht des Tasks; die
 * Laufzeiten dieses Tests (nur Messung, keine Pruefung) landen in {@code target/telefon-vorab-grenzlast.txt}.
 */
class TelefonVorabMessungTest {

    private static final String KEINE = "keine";
    private static final String UE = String.valueOf((char) 0xFC);
    private static final String AT = SynthetischeServer.AT;
    private static final FindingType TELEFON = new FindingType("TELEFON");

    // ------------------------------------------------------------------ Faelle und Messung

    private record Fall(String id, String text, List<String> werte) {
    }

    private static Fall roh(String id, String text, String... werte) {
        return new Fall(id, text, List.of(werte));
    }

    /** Der Wert steht als ganzer Text. */
    private static Fall pur(String id, String text) {
        return roh(id, text, text);
    }

    /** Text aus Vorlauf, Wert und Nachlauf; der Wert ist der gepruefte Bereich. */
    private static Fall satz(String id, String vorlauf, String wert, String nachlauf) {
        return roh(id, vorlauf + wert + nachlauf, wert);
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
        return TextScannerStandTelefon.ALT::scan;
    }

    private static Recognizer profil(String datei) {
        return ProfilLeser.lesen(ProfilPruefstand.bytes(datei), "ab".repeat(32)).erkenner();
    }

    private static Function<String, List<Finding>> altMitProfilA() {
        return TelefonStand.altMitProfil(profil("profil-a.txt"));
    }

    private static Function<String, List<Finding>> altMitProfilB() {
        return TelefonStand.altMitProfil(profil("profil-b.txt"));
    }

    // ------------------------------------------------------------------ Festgehaltener Stand

    /** Ohne Profil, gemessen mit {@code ALT} (ab T-1 eingefroren). */
    private static final Map<String, String> ERWARTET = new LinkedHashMap<>();

    /** Mit Profil A: nur die Faelle, die vom Stand ohne Profil abweichen (ab T-1 eingefroren). */
    private static final Map<String, String> ERWARTET_A = new LinkedHashMap<>();

    /** Mit Profil B: nur die Faelle, die vom Stand ohne Profil abweichen (ab T-1 eingefroren). */
    private static final Map<String, String> ERWARTET_B = new LinkedHashMap<>();

    static {
        // Gemessen mit ALT in T-1. Alle Faelle der Gruppen AK-1 bis AK-14 und AK-33 (Kontextwoerter, Formen der
        // Nummer, Landesvorwahl, Zeichen und Rand) und alle Faelle ohne Eintrag haben heute keinen Fund (V-3).
        // AK-17 (V-8): IPv4 und IPv6 des Bestands; "1.2.3.4.5" ist heute ein IPv4-Fund ueber alle neun Zeichen
        ERWARTET.put("AK-17-8", "IP[0,9)0.85:ipv4 VOLL");
        ERWARTET.put("AK-17-9", "IP[0,10)0.85:ipv4 VOLL");
        ERWARTET.put("AK-17-10", "IP[5,15)0.85:ipv4 TEIL");
        ERWARTET.put("AK-17-11", "IP[0,11)0.85:ipv6 VOLL");
        // AK-18 (V-4, Abweichung vom Plan): hinter einem KV-Fund mit Kontextwort deckt ein zweiter KV-Fund mit
        // Quelle "...-laenge-abweichend" (0,4) die ganze Nummer hinter "Tel." ab; sie ist heute nicht frei
        ERWARTET.put("AK-18-bsnr", "BSNR[5,14)0.9:bsnr BSNR[20,33)0.4:bsnr-laenge-abweichend VOLL/VOLL");
        ERWARTET.put("AK-18-lanr", "LANR[5,14)0.95:lanr LANR[20,33)0.4:lanr-laenge-abweichend VOLL/VOLL");
        ERWARTET.put("AK-18-ik", "IK[3,12)0.92:ik IK[18,31)0.4:ik-laenge-abweichend VOLL/VOLL");
        ERWARTET.put("AK-18-kvnr", "KVNR[5,15)0.95:kvnr KVNR[21,34)0.4:kvnr-form-abweichend VOLL/VOLL");
        // OF-A1 (V-5): "Tel." hinter dem KV-Kontextwort laesst die Zahl ein KV-Fund (0,8) sein
        ERWARTET.put("OF-A1-bsnrTel", "BSNR[11,20)0.8:bsnr VOLL");
        ERWARTET.put("OF-A1-lanrTel", "LANR[10,19)0.8:lanr VOLL");
        ERWARTET.put("OF-A1-ikTel", "IK[8,17)0.8:ik VOLL");
        ERWARTET.put("OF-A1-kvnrTel", "KVNR[10,20)0.8:kvnr VOLL");
        // OF-A3: TELEFON-Kandidat und KV-Fund ueberlappen kuenftig (KV-Kontextwort vor oder Zahl hinter "Tel.")
        ERWARTET.put("OF-A3-lanrDavor", "LANR[10,19)0.95:lanr VOLL");
        ERWARTET.put("OF-A3-bsnrDavor", "BSNR[10,19)0.9:bsnr VOLL");
        ERWARTET.put("OF-A3-lanrZehn", "LANR[10,22)0.4:lanr-laenge-abweichend VOLL");
        ERWARTET.put("OF-A3-bsnrZehn", "BSNR[11,23)0.4:bsnr-laenge-abweichend VOLL");
        ERWARTET.put("OF-A3-ikZehn", "IK[8,20)0.4:ik-laenge-abweichend VOLL");
        ERWARTET.put("OF-A3-lanrFolgt", "LANR[5,17)0.4:lanr-laenge-abweichend LANR[23,32)0.95:lanr VOLL/VOLL");
        // AK-22: Bestandsfunde neben "Tel. <N2>"; die Nummer selbst bleibt frei
        ERWARTET.put("AK-22-passwort", "PASSWORT[10,21)0.95:passwort-kontext VOLL/FREI");
        ERWARTET.put("AK-22-verbindung", "HOST[7,11)0.9:odbc-host DBDIENST[21,25)0.9:odbc-dienst VOLL/VOLL/FREI");
        ERWARTET.put("AK-22-email", "EMAIL[0,24)0.95:email VOLL/FREI");
        // V-7: "Tel. 192.0.2.47" ist genau der IPv4-Fund
        ERWARTET.put("OF-A1-ip", "IP[5,15)0.85:ipv4 VOLL");
        ERWARTET.put("OF-A1-ipMitZiffern", "IP[5,15)0.85:ipv4 VOLL/FREI");
        // V-6 (G-5): URL und Unix-Pfad decken die ganze Nummer; der Windows-Pfad endet am ersten Leerzeichen
        // (Abweichung vom Plan: nur "+49" liegt im PFAD-Fund, "30 23125123.txt" ist heute frei); die E-Mail-Adresse
        // beginnt hinter dem Plus
        ERWARTET.put("AK-22-url", "URL[0,52)0.95:url VOLL");
        ERWARTET.put("AK-22-urlLeerzeichen", "URL[5,57)0.95:url VOLL/FREI");
        ERWARTET.put("AK-22-pfadWin", "PFAD[0,10)0.95:pfad-laufwerk TEIL");
        ERWARTET.put("AK-22-pfadUnix", "PFAD[0,20)0.8:pfad-unix VOLL");
        ERWARTET.put("AK-22-pfadUnixTel", "PFAD[5,25)0.8:pfad-unix VOLL");
        ERWARTET.put("AK-22-emailLokal", "EMAIL[1,33)0.95:email TEIL");
        ERWARTET.put("AK-22-ipv6", "IP[5,16)0.85:ipv6 VOLL/FREI");
        // Mit Profil A und Profil B ist in keinem Fall ein Profil-Fund dabei: ERWARTET_A und ERWARTET_B bleiben leer.
    }

    // ------------------------------------------------------------------ AK-1 bis AK-9: Nummern mit Kontextwort

    private static List<Fall> kontext() {
        List<Fall> f = new ArrayList<>();
        f.add(satz("AK-01", "Melder: Anna Beispielfrau, Tel. ", N2, ""));
        String[] woerter = {"Tel. ", "Tel: ", "tel ", "TEL. ", "Tel.-Nr.: ", "Tel.Nr. ", "Tel./Fax ", "Tel/Fax: ",
            "Telefon ", "Telefon: ", "Telefon = ", "Telefonnummer: ", "Rufnummer ", "Fax ", "Telefax ", "Faxnummer: ",
            "Mobil ", "Mobil: ", "Mobilnummer ", "Handy ", "Handynummer: ", "R" + UE + "ckruf ",
            "R" + UE + "ckruf unter ", "R" + UE + "ckrufnummer ", "erreichbar unter ", "Phone: ", "Mobile ",
            "Telefon\t"};
        for (int i = 0; i < woerter.length; i++) {
            f.add(satz("AK-02-" + (i + 1), woerter[i], N1, ""));
        }
        String[] formen = {"0123 456 789", "0123/456789", "0123-456789", "(0123) 456789", "0123 / 456 - 789",
            "030 23125 123", "030 23125-123", SynthetischeTelefon.mitEinzelziffer(), "030 23125-123 / 4",
            "+49 30 23125123", "+49 (0) 30 23125123", "+49(0)30-23125-123", "0049 30 23125 123",
            SynthetischeTelefon.AT_NUMMER, SynthetischeTelefon.ohneTrenner(),
            SynthetischeTelefon.landesvorwahlOhneTrenner()};
        for (int i = 0; i < formen.length; i++) {
            f.add(satz("AK-03-" + (i + 1), "Tel. ", formen[i], ""));
        }
        f.add(satz("AK-04-satzende", "Tel. ", N2, "."));
        f.add(satz("AK-04-klammer", "(Tel. ", N2, ")"));
        f.add(satz("AK-04-anfuehrung", "\"Tel. ", N2, "\""));
        f.add(satz("AK-04-semikolon", "Tel. ", N2, ";"));
        f.add(roh("AK-04-zwei", "Tel. " + N2 + ", Fax " + N2, N2));
        f.add(satz("AK-04-stueck", "Tel. ", N2, " 2 St" + UE + "ck"));
        f.add(satz("AK-04-herr", "Tel. ", N2, " Herr Muster"));
        f.add(satz("AK-04-zeilenende", "Tel. ", N2, "\nNaechste Zeile"));
        f.add(satz("AK-04-textende", "Tel. ", N2, ""));
        f.add(roh("AK-04-verschieden", "Tel. " + N1 + ", Fax " + N2, N1, N2));
        String[] zuWenig = {"12345", "2026", "123", "4"};
        String[] zuWenigWort = {"Tel. ", "Mobil ", "Telefon ", "Fax "};
        for (int i = 0; i < zuWenig.length; i++) {
            f.add(satz("AK-05-wenig-" + (i + 1), zuWenigWort[i], zuWenig[i], ""));
        }
        f.add(satz("AK-05-sechs", "Tel. ", "123456", ""));
        f.add(satz("AK-05-siebzehn", "Tel. ", SynthetischeTelefon.ziffern(17), ""));
        f.add(satz("AK-05-siebzehnGruppen", "Tel. ", SynthetischeTelefon.gruppiert(17, 4), ""));
        f.add(satz("AK-05-achtzehn", "Tel. ", SynthetischeTelefon.ziffern(18), ""));
        f.add(satz("AK-05-achtzehnGruppen", "Tel. ", SynthetischeTelefon.gruppiert(18, 3), ""));
        f.add(roh("AK-06-umbruch", "Telefon:\n" + N1, N1));
        f.add(roh("AK-06-tabelle", "Name\tTelefon\tFax\nBeispiel\t" + N1 + "\t" + N2, N1, N2));
        f.add(roh("AK-06-mitteInDerNummer", "Tel. 0123 456\n789", "0123 456", "789"));
        String[] dazwischen = {"Tel. privat: ", "Tel. dienstlich ", "Telefon bitte ", "R" + UE + "ckruf bitte unter ",
            "Telefonanlage ", "Faxger" + (char) 0xE4 + "t ", "Handyvertrag ", "xTel. "};
        for (int i = 0; i < dazwischen.length; i++) {
            f.add(satz("AK-07-" + (i + 1), dazwischen[i], N1, ""));
        }
        f.add(satz("AK-07-mobilitaet", "Mobilit" + (char) 0xE4 + "t ", "123456", ""));
        f.add(satz("AK-07-telefonie", "Telefonie ", "123456", ""));
        String[] ohneNummer = {"Telefon nicht erreichbar", "Tel. erreichbar", "Fax defekt", "Mobil nicht verf"
            + UE + "gbar", "R" + UE + "ckruf erbeten", "Das Telefon klingelt nicht."};
        for (int i = 0; i < ohneNummer.length; i++) {
            f.add(pur("AK-08-" + (i + 1), ohneNummer[i]));
        }
        String[] durchwahl = {"Durchwahl 4567", "Durchwahl: 4567", "Nebenstelle 123", "Durchwahl-Nr.: 4567",
            "Durchwahl: -4567", "Durchwahl " + N2};
        String[] durchwahlWert = {"4567", "4567", "123", "4567", "4567", N2};
        for (int i = 0; i < durchwahl.length; i++) {
            f.add(roh("AK-09-" + (i + 1), durchwahl[i], durchwahlWert[i]));
        }
        String[] keineDurchwahl = {"Durchwahl 12", "Durchwahl 1", "Durchwahl nicht bekannt", "Durchwahl\n4567",
            "intern 4567", "-4567", "App. 4567", "Nebenstellenanlage 4567"};
        for (int i = 0; i < keineDurchwahl.length; i++) {
            f.add(pur("AK-09-ohne-" + (i + 1), keineDurchwahl[i]));
        }
        return f;
    }

    @Test
    void messung_kontextwort_ak1BisAk9_ohneProfil() {
        assertEquals(List.of(), abweichungen(kontext(), alt(), ERWARTET));
    }

    // ------------------------------------------------------------------ AK-10 bis AK-14: Landesvorwahl

    private static List<Fall> landesvorwahl() {
        List<Fall> f = new ArrayList<>();
        f.add(satz("AK-10-1", "Bitte unter ", N3, " zur" + UE + "ckrufen."));
        String[] formen = {"0049 30 23125 123", "+49 (0) 30 23125-123", "+49-30-23125123",
            SynthetischeTelefon.landesvorwahl123(), "+49 30 231", N3};
        for (int i = 0; i < formen.length; i++) {
            f.add(satz("AK-10-form-" + (i + 1), "Bitte unter ", formen[i], " anrufen."));
        }
        f.add(pur("AK-10-textanfang", N3 + " ist erreichbar"));
        f.add(roh("AK-10-textende", "Erreichbar unter " + N3, N3));
        f.add(roh("AK-10-textanfangUndEnde", N3, N3));
        String[] kurz = {"+49", "+49 30", "+49 30 23", "0049", "0049 30 23"};
        for (int i = 0; i < kurz.length; i++) {
            f.add(satz("AK-11-kurz-" + (i + 1), "Wert ", kurz[i], " fertig"));
        }
        f.add(satz("AK-11-vierzehn", "Wert ", SynthetischeTelefon.PLUS49 + SynthetischeTelefon.ziffern(14), " fertig"));
        f.add(satz("AK-11-dreizehn", "Wert ", SynthetischeTelefon.PLUS49 + SynthetischeTelefon.ziffern(13), " fertig"));
        List<String> fremd = SynthetischeTelefon.fremdeLaender();
        for (int i = 0; i < fremd.size(); i++) {
            f.add(satz("AK-12-" + (i + 1), "Wert ", fremd.get(i), " fertig"));
        }
        String[] davor = {"x" + N3, "A" + "0049 30 23125 123", "1" + N3, "ID-" + N3, "/" + N3,
            "\\" + "0049 30 23125 123", "a" + AT + N3, "#" + N3};
        for (int i = 0; i < davor.length; i++) {
            f.add(pur("AK-13-davor-" + (i + 1), davor[i]));
        }
        f.add(pur("AK-13-dahinter-1", "0049abc"));
        f.add(pur("AK-13-dahinter-2", N3 + "abc"));
        f.add(pur("AK-13-dahinter-3", N3 + "_x"));
        f.add(roh("AK-13-klammer", "(" + N3 + ")", N3));
        f.add(roh("AK-13-anfuehrung", "\"" + N3 + "\"", N3));
        f.add(roh("AK-13-doppelpunkt", "Tel:" + N3, N3));
        f.add(roh("AK-13-komma", N3 + ",", N3));
        String[] plus = {"+49 Tage", "+49%", "Preis +49,90 EUR", "Diff +49 / -12", "+4,9", "+49.123.456", "+30 Tage",
            "Wert +" + "12345678"};
        for (int i = 0; i < plus.length; i++) {
            f.add(pur("AK-14-" + (i + 1), plus[i]));
        }
        return f;
    }

    @Test
    void messung_landesvorwahl_ak10Bis14_ohneProfil() {
        assertEquals(List.of(), abweichungen(landesvorwahl(), alt(), ERWARTET));
    }

    // ------------------------------------------------------------------ AK-15 bis AK-17: Fehlalarmschutz

    private static List<Fall> fehlalarm() {
        List<Fall> f = new ArrayList<>();
        String[] ohneWort = {N1, N2, "0123/456789", "(0123) 456789", "01234 567890", SynthetischeTelefon.ohneTrenner(),
            SynthetischeTelefon.ziffern(11), SynthetischeTelefon.REFERENZ};
        for (int i = 0; i < ohneWort.length; i++) {
            f.add(satz("AK-15-" + (i + 1), "Rufen Sie ", ohneWort[i], " an."));
        }
        f.add(satz("AK-15-g1", "Der Kollege erreicht Sie " + UE + "ber ", N1, "."));
        String[] daten = {"Tel. 2026-02-12", "Telefon 12-02-2026", "Fax 12/02/2026", "Tel. 2026/02/12",
            "Tel. 12.02.2026", "Tel. 10:30", "Tel. 10:30:45", "Stand 2026-02-12 10:30",
            "R" + UE + "ckruf 2026-02-12 10:30",
            "Tel. 2026-13-45"};
        String[] datenWert = {"2026-02-12", "12-02-2026", "12/02/2026", "2026/02/12", "12.02.2026", "10:30",
            "10:30:45", "2026-02-12", "2026-02-12", "2026-13-45"};
        for (int i = 0; i < daten.length; i++) {
            f.add(roh("AK-16-" + (i + 1), daten[i], datenWert[i]));
        }
        f.add(satz("AK-16-leerzeichen", "Tel. ", "12 02 2026", ""));
        String[] kennungen = {"Ticket #48213", "#48213", "CHG0012345", "INC0004711", "Version 4.2", "4.2.1",
            "v4.2.1-rc1", "1.2.3.4.5", "192.0.2.47", "Tel. 192.0.2.47", "2001:db8::1", "Port 1521", ":1521",
            "0x80070005", "Fehler 80070005", "HTTP 404", "SHA-256", "UTF-8", "TLS-1.2", "COVID-19", "512 MB",
            "1.024,50 EUR", "PLZ 39104", "IBAN DE89 3704 0044 0532 0130 00",
            "00494f2a-1b2c-4d3e-8f4a-5b6c7d8e9f00", "Windows-10", "Tel. #48213", "Tel. CHG0012345",
            "Tel. [[TELEFON_1]]", "Rufnummer [[TELEFON_1]]"};
        for (int i = 0; i < kennungen.length; i++) {
            f.add(pur("AK-17-" + (i + 1), kennungen[i]));
        }
        return f;
    }

    @Test
    void messung_fehlalarmschutz_ak15Bis17_ohneProfil() {
        assertEquals(List.of(), abweichungen(fehlalarm(), alt(), ERWARTET));
    }

    // ------------------------------------------------------------------ AK-18, AK-22, OF-A1, OF-A3: Bestand daneben

    private static List<Fall> bestand() {
        List<Fall> f = new ArrayList<>();
        f.add(roh("OF-A1-satz", "Der Melder ist unter Tel. " + N1 + " erreichbar.", N1));
        f.add(roh("AK-18-bsnr", "BSNR " + SynthetischeKvNummern.BSNR_BEKANNT + " Tel. " + N2,
                SynthetischeKvNummern.BSNR_BEKANNT, N2));
        f.add(roh("AK-18-lanr", "LANR " + SynthetischeKvNummern.LANR_GUELTIG + " Tel. " + N2,
                SynthetischeKvNummern.LANR_GUELTIG, N2));
        f.add(roh("AK-18-ik", "IK " + SynthetischeKvNummern.IK_GUELTIG + " Tel. " + N2,
                SynthetischeKvNummern.IK_GUELTIG, N2));
        f.add(roh("AK-18-kvnr", "KVNR " + SynthetischeKvNummern.KVNR_GUELTIG + " Tel. " + N2,
                SynthetischeKvNummern.KVNR_GUELTIG, N2));
        f.add(roh("OF-A1-bsnrTel", "BSNR: Tel. " + SynthetischeKvNummern.BSNR_BEKANNT,
                SynthetischeKvNummern.BSNR_BEKANNT));
        f.add(roh("OF-A1-lanrTel", "LANR Tel. " + SynthetischeKvNummern.LANR_GUELTIG,
                SynthetischeKvNummern.LANR_GUELTIG));
        f.add(roh("OF-A1-ikTel", "IK Tel. " + SynthetischeKvNummern.IK_GUELTIG, SynthetischeKvNummern.IK_GUELTIG));
        f.add(roh("OF-A1-kvnrTel", "KVNR Tel. " + SynthetischeKvNummern.KVNR_GUELTIG,
                SynthetischeKvNummern.KVNR_GUELTIG));
        f.add(roh("OF-A3-lanrDavor", "Tel. LANR " + SynthetischeKvNummern.LANR_GUELTIG,
                SynthetischeKvNummern.LANR_GUELTIG));
        f.add(roh("OF-A3-bsnrDavor", "Tel. BSNR " + SynthetischeKvNummern.BSNR_BEKANNT,
                SynthetischeKvNummern.BSNR_BEKANNT));
        f.add(roh("OF-A3-lanrZehn", "LANR Tel. " + N1, N1));
        f.add(roh("OF-A3-bsnrZehn", "BSNR: Tel. " + N1, N1));
        f.add(roh("OF-A3-ikZehn", "IK Tel. " + N1, N1));
        f.add(roh("OF-A3-lanrFolgt", "Tel. " + N1 + " LANR " + SynthetischeKvNummern.LANR_GUELTIG, N1,
                SynthetischeKvNummern.LANR_GUELTIG));
        f.add(roh("AK-22-passwort", "Passwort: " + SynthetischeGeheimnisse.P1 + " und Tel. " + N2,
                SynthetischeGeheimnisse.P1, N2));
        f.add(roh("AK-22-verbindung", "Server=db01;Database=Demo; Tel. " + N2, "db01", "Demo", N2));
        f.add(roh("AK-22-email", "anna" + AT + "kv-beispiel.example Tel. " + N2, "anna", N2));
        f.add(roh("OF-A1-ip", "Tel. 192.0.2.47", "192.0.2.47"));
        f.add(roh("OF-A1-ipMitZiffern", "Tel. 192.0.2.47 12 345", "192.0.2.47", "12 345"));
        f.add(roh("AK-22-url", "https://wiki.kv-beispiel.example/tel/" + N3.replace(' ', '-'),
                N3.replace(' ', '-')));
        f.add(roh("AK-22-urlLeerzeichen", "Link https://wiki.kv-beispiel.example/tel/" + N3.replace(' ', '-')
                + " und Tel. " + N2, N3.replace(' ', '-'), N2));
        f.add(roh("AK-22-pfadWin", "D:\\Tel\\" + N3 + ".txt", N3));
        f.add(roh("AK-22-pfadUnix", "/tel/" + N3.replace(' ', '-'), N3.replace(' ', '-')));
        f.add(roh("AK-22-pfadUnixTel", "Tel. /tel/" + N3.replace(' ', '-'), N3.replace(' ', '-')));
        f.add(roh("AK-22-emailLokal", N3.replace(" ", "") + AT + "kv-beispiel.example", N3.replace(" ", "")));
        f.add(roh("AK-22-ipv6", "Tel. 2001:db8::1 Fax " + N2, "2001:db8::1", N2));
        return f;
    }

    @Test
    void messung_bestandDaneben_ak18Ak22OfA1OfA3_ohneProfil() {
        assertEquals(List.of(), abweichungen(bestand(), alt(), ERWARTET));
    }

    // ------------------------------------------------------------------ AK-33: Zeichen und Rand

    private static List<Fall> zeichen() {
        List<Fall> f = new ArrayList<>();
        String emoji = new String(Character.toChars(0x1F4DE));
        String arabisch = new String(new char[] {0x0660, 0x0661, 0x0662, 0x0663, 0x0664, 0x0665, 0x0666});
        StringBuilder voll = new StringBuilder();
        for (int i = 0; i < 7; i++) {
            voll.append((char) (0xFF10 + i));
        }
        f.add(roh("AK-33-emojiDavor", emoji + "Tel. " + N2 + emoji, N2));
        f.add(roh("AK-33-emojiDazwischen", "Tel. " + emoji + N2, N2));
        f.add(satz("AK-33-arabisch", "Tel. ", arabisch, ""));
        f.add(satz("AK-33-volleBreite", "Tel. ", voll.toString(), ""));
        f.add(satz("AK-33-mischung", "Tel. ", "0123 456" + arabisch, ""));
        f.add(satz("AK-33-grossI", "MOB" + (char) 0x130 + "L ", N1, ""));
        f.add(satz("AK-33-zerlegt", "Ru" + (char) 0x308 + "ckruf ", N1, ""));
        f.add(satz("AK-33-nbsp", "Tel." + (char) 0xA0, N1.replace(' ', (char) 0xA0), ""));
        f.add(roh("AK-33-nurLeerraum", "   \n\t  "));
        f.add(roh("AK-33-leer", ""));
        f.add(satz("AK-33-tabInNummer", "Tel. ", "0123\t456 789", ""));
        f.add(satz("AK-33-fax-nr", "Fax-Nr. ", N1, ""));
        f.add(satz("AK-33-mobil-nr", "Mobil-Nr.: ", N1, ""));
        f.add(satz("AK-33-gross", "TELEFON: ", N1, ""));
        f.add(satz("AK-33-handynr", "Handy-Nr. ", N1, ""));
        return f;
    }

    @Test
    void messung_zeichenUndRand_ak33_ohneProfil() {
        assertEquals(List.of(), abweichungen(zeichen(), alt(), ERWARTET));
    }

    /** Alle Faelle der Gruppen oben; die Ids sind eindeutig. */
    private static List<Fall> alleFaelle() {
        List<Fall> alle = new ArrayList<>();
        for (List<Fall> gruppe : List.of(kontext(), landesvorwahl(), fehlalarm(), bestand(), zeichen())) {
            alle.addAll(gruppe);
        }
        return alle;
    }

    /** Erwartung mit einem Profil: der Stand ohne Profil, ueberschrieben an den Faellen mit anderem Stand. */
    private static Map<String, String> mitUeberschreibung(Map<String, String> profilFunde) {
        Map<String, String> erwartet = new LinkedHashMap<>(ERWARTET);
        erwartet.putAll(profilFunde);
        return erwartet;
    }

    @Test
    void messung_alleFaelle_idsEindeutig() {
        List<Fall> alle = alleFaelle();
        assertEquals(alle.size(), alle.stream().map(Fall::id).distinct().count(), "Ids eindeutig");
    }

    @Test
    void messung_alleFaelle_mitProfilA() {
        assertEquals(List.of(), abweichungen(alleFaelle(), altMitProfilA(), mitUeberschreibung(ERWARTET_A)));
    }

    @Test
    void messung_alleFaelle_mitProfilB() {
        assertEquals(List.of(), abweichungen(alleFaelle(), altMitProfilB(), mitUeberschreibung(ERWARTET_B)));
    }

    // ------------------------------------------------------------------ V-1, V-2: Referenz-Ticket

    /** Die neun Funde von heute im Referenz-Ticket ohne Profil (wie {@code ReferenzTicketStand.OHNE_PROFIL}). */
    private static final List<String> HEUTE = List.of("EMAIL[77,106)0.95:email", "PFAD[291,334)0.95:pfad-unc",
            "IP[419,429)0.85:ipv4", "PFAD[443,475)0.95:pfad-laufwerk", "PFAD[480,504)0.9:pfad-unix",
            "HOST[553,576)0.95:jdbc-host", "DBDIENST[582,589)0.95:jdbc-dienst",
            "PASSWORT[673,684)0.95:passwort-kontext", "URL[691,744)0.95:url");

    /** Die 19 Funde mit Profil B (wie {@code ReferenzTicketStand.BEISPIELPROFIL}). */
    private static final List<String> MIT_PROFIL_B = List.of("EMAIL[77,106)0.95:email",
            "ROLLE[170,192)0.8:profil-muster", "GRUPPE[204,223)0.95:profil-praefix",
            "PROGRAMM[261,269)0.95:profil-wort", "PFAD[291,334)0.95:pfad-unc", "KONTO[389,403)0.95:profil-praefix",
            "HOST[408,417)0.8:profil-praefix", "IP[419,429)0.85:ipv4", "PFAD[443,475)0.95:pfad-laufwerk",
            "PFAD[480,504)0.9:pfad-unix", "HOST[509,520)0.8:profil-praefix", "HOST[553,576)0.95:jdbc-host",
            "DBDIENST[582,589)0.95:jdbc-dienst", "SCHEMA[598,607)0.8:profil-wort",
            "TABELLE[617,631)0.8:profil-muster", "KONTO[657,671)0.95:profil-praefix",
            "PASSWORT[673,684)0.95:passwort-kontext", "URL[691,744)0.95:url", "GRUPPE[761,784)0.95:profil-praefix");

    private static final String RUFNUMMER = SynthetischeTelefon.REFERENZ;

    @Test
    void v1_referenzTicket_ohneProfil_dieNeunFundeVonHeute_dieRufnummerIstFrei() {
        String ticket = SynthetischeServer.ticket();
        List<Finding> funde = TextScannerStandTelefon.ALT.scan(ticket);
        assertEquals(HEUTE, beschreibeListe(funde));
        assertEquals(114, ticket.indexOf(RUFNUMMER), "Anfang der Rufnummer");
        assertEquals("FREI", lage(114, 127, funde), "Rufnummer [114,127)");
        assertEquals(127, 114 + RUFNUMMER.length());
        assertEquals("FREI", lage(110, 114, funde), "Tel. davor");
    }

    @Test
    void v2_referenzTicket_mitProfilA_zehnFunde_mitProfilB_neunzehnFunde_keinerBeruehrtDieRufnummer() {
        String ticket = SynthetischeServer.ticket();
        List<Finding> a = altMitProfilA().apply(ticket);
        assertEquals(10, a.size());
        assertTrue(beschreibeListe(a).containsAll(HEUTE), "die neun Funde bleiben");
        assertEquals("FREI", lage(114, 127, a), "Profil A: Rufnummer");
        assertEquals("PROGRAMM[261,269)0.95:profil-wort", beschreibeListe(a).stream()
                .filter(b -> b.startsWith("PROGRAMM")).findFirst().orElseThrow());
        List<Finding> b = altMitProfilB().apply(ticket);
        assertEquals(MIT_PROFIL_B, beschreibeListe(b));
        assertEquals(19, b.size());
        assertEquals("FREI", lage(106, 127, b), "Profil B: [106,127) frei");
    }

    @Test
    void v2_referenzTicket_mitGemerktemArvisPro_zehnFunde_dieRufnummerIstFrei() {
        String ticket = SynthetischeServer.ticket();
        EigeneBegriffe begriffe = EigeneBegriffe.leer().mitBegriff("ArvisPro", "PROGRAMM", "Programm");
        Recognizer erkenner = begriffe.erkenner().orElseThrow();
        List<Finding> alt = TelefonStand.altMitProfil(erkenner).apply(ticket);
        List<String> erwartet = new ArrayList<>(HEUTE);
        erwartet.add(1, "PROGRAMM[261,269)0.95:eigener-begriff");
        erwartet.sort(Comparator.comparingInt(TelefonVorabMessungTest::startVon));
        assertEquals(erwartet, beschreibeListe(alt));
        assertEquals(10, alt.size());
        assertEquals("FREI", lage(114, 127, alt));
        // dieselbe Fundliste ueber den ProfilScanner mit dem heutigen standard(): ab Task T-4 gleich ALT ohne die
        // Funde des Features
        List<Finding> scanner = new ProfilScanner(TextScanner.standard(), text -> List.of(), erkenner).scan(ticket);
        // Umgestellt durch telefonnummern-erkennung T-4 (Regel 1, Plan 6.4): Der ProfilScanner mit standard() liefert
        // jetzt zusaetzlich den TELEFON-Fund der Rufnummer (Quelle telefon-kontext, Menge Referenz-Ticket, 1 Fund);
        // verglichen wird ohne die Funde dieses Features. Erwartung (alt) unveraendert.
        // Umgestellt durch personennamen-erkennung T-4 (Regel 1): ebenso ohne die Funde des Namens-Features (Menge
        // Referenz-Ticket, 1 Fund: der Name hinter Melder:, Quelle name-rolle). Erwartung (alt) unveraendert.
        assertEquals(beschreibeListe(alt),
                beschreibeListe(NameStand.ohneNamenFunde(TelefonStand.ohneTelefonFunde(scanner))));
    }

    private static int startVon(String beschrieben) {
        int von = beschrieben.indexOf('[') + 1;
        return Integer.parseInt(beschrieben.substring(von, beschrieben.indexOf(',', von)));
    }

    // ------------------------------------------------------------------ V-11: Platzhalternummern

    private static List<Finding> sortiert(List<Finding> funde) {
        List<Finding> liste = new ArrayList<>(funde);
        liste.sort(Comparator.comparingInt(Finding::start));
        return liste;
    }

    @Test
    void v11_platzhalternummern_mitEinemUnterstelltenTelefonFund_zaehlerGiltUeberAlleTypen() {
        String ticket = SynthetischeServer.ticket();
        List<Finding> funde = new ArrayList<>(TextScannerStandTelefon.ALT.scan(ticket));
        funde.add(new Finding(TELEFON, RUFNUMMER, 114, 127, 0.90, "telefon-kontext"));
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(ticket, sortiert(funde));
        String ersetzt = p.text();
        for (String platzhalter : List.of("[[EMAIL_1]]", "[[TELEFON_2]]", "[[PFAD_3]]", "[[IP_4]]", "[[PFAD_5]]",
                "[[PFAD_6]]", "[[HOST_7]]", "[[DBDIENST_8]]", "[[PASSWORT_9]]", "[[URL_10]]")) {
            assertTrue(ersetzt.contains(platzhalter), "Platzhalter " + platzhalter);
        }
        assertTrue(ersetzt.contains("Melder: Thomas Kr" + UE + "ger ([[EMAIL_1]]), Tel. [[TELEFON_2]]"),
                "die Meldezeile");
        assertTrue(ticket.equals(new Reidentifier().restore(ersetzt, p.mapping()).text()), "Roundtrip");
    }

    @Test
    void v11_einzelnerFundImSatz_heisstTelefon1() {
        String text = "Melder: Anna Beispielfrau, Tel. " + N2;
        int von = text.indexOf(N2);
        List<Finding> funde = List.of(new Finding(TELEFON, N2, von, von + N2.length(), 0.90, "telefon-kontext"));
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        assertEquals("Melder: Anna Beispielfrau, Tel. [[TELEFON_1]]", p.text());
        ReidentificationResult r = new Reidentifier().restore(p.text(), p.mapping());
        assertTrue(text.equals(r.text()), "Roundtrip");
    }

    // ------------------------------------------------------------------ V-12: Grenzlast mit ALT (AK-34)

    private static final int MIN_ZEICHEN = 1_000_000;

    private static <T> T begrenzt(Supplier<T> schritt) {
        return assertTimeoutPreemptively(Laufzeitvergleich.HAENGEN, schritt::get);
    }

    private static String wiederholt(String baustein) {
        return baustein.repeat((MIN_ZEICHEN + baustein.length() - 1) / baustein.length());
    }

    /** Die 14 Eingaben aus AK-34 zu je mindestens einer Million Zeichen (Name auf Text). */
    static Map<String, String> grenzlastEingaben() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("G01 Tel. wiederholt", wiederholt("Tel. "));
        m.put("G02 Tel. 1 wiederholt", wiederholt("Tel. 1 "));
        m.put("G03 Tel. 123456 wiederholt", wiederholt("Tel. 123456 "));
        m.put("G04 Tel. und eine Million Ziffern", "Tel." + SynthetischeTelefon.ziffern(MIN_ZEICHEN));
        m.put("G05 0 wiederholt", wiederholt("0 "));
        m.put("G06 0- wiederholt", wiederholt("0-"));
        m.put("G07 +49 wiederholt", wiederholt("+49 "));
        m.put("G08 + wiederholt", wiederholt("+"));
        m.put("G09 ( wiederholt", wiederholt("("));
        m.put("G10 (0) wiederholt", wiederholt("(0) "));
        m.put("G11 Durchwahl wiederholt", wiederholt("Durchwahl "));
        m.put("G12 Durchwahl 123 wiederholt", wiederholt("Durchwahl 123 "));
        m.put("G13 eine Million Ziffern", SynthetischeTelefon.ziffern(MIN_ZEICHEN));
        m.put("G14 1 hinter Tel.", "Tel. " + wiederholt("1 "));
        return m;
    }

    /** Zahl der Funde je Eingabe mit {@code ALT} (gemessen in T-1). */
    private static final Map<String, Integer> GRENZLAST_FUNDE = new LinkedHashMap<>();

    static {
        for (String name : grenzlastEingaben().keySet()) {
            GRENZLAST_FUNDE.put(name, 0);
        }
        // Gemessen in T-1: keine der 14 Eingaben hat mit ALT einen Fund (Scan je 0,24 bis 0,57 s, Pseudonymisierung
        // und Rueckuebersetzung zusammen unter 15 ms; Rechner ohne Last, die Zeiten sind nur Messwerte)
    }

    static Stream<Arguments> grenzlast() {
        return grenzlastEingaben().entrySet().stream().map(e -> Arguments.of(e.getKey(), e.getValue()));
    }

    private static boolean zeitDateiBegonnen;

    /** Haengt eine Messzeile an {@code target/telefon-vorab-grenzlast.txt} (je Lauf neu begonnen); nur Zahlen. */
    private static synchronized void zeitNotieren(String name, long scanMs, long pseudoMs, long restoreMs, int funde,
            int laenge) {
        String zeile = name.substring(0, 3) + " scan=" + scanMs + "ms pseudonymisieren=" + pseudoMs
                + "ms rueckuebersetzen=" + restoreMs + "ms funde=" + funde + " zeichen=" + laenge + "\n";
        try {
            Path ziel = Path.of("target", "telefon-vorab-grenzlast.txt");
            Files.createDirectories(ziel.getParent());
            Files.writeString(ziel, zeile, StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                    zeitDateiBegonnen ? StandardOpenOption.APPEND : StandardOpenOption.TRUNCATE_EXISTING,
                    StandardOpenOption.WRITE);
            zeitDateiBegonnen = true;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("grenzlast")
    void v12_grenzlast_mitAlt_scanPseudonymisierungRueckuebersetzung_funde(String name, String text) {
        assertTrue(text.length() >= MIN_ZEICHEN, name.substring(0, 3) + ": Text zu kurz");
        long t0 = System.nanoTime();
        List<Finding> funde = begrenzt(() -> TextScannerStandTelefon.ALT.scan(text));
        long t1 = System.nanoTime();
        PseudonymizationResult p = begrenzt(() -> new Pseudonymizer().pseudonymize(text, funde));
        long t2 = System.nanoTime();
        ReidentificationResult r = begrenzt(() -> new Reidentifier().restore(p.text(), p.mapping()));
        long t3 = System.nanoTime();
        zeitNotieren(name, (t1 - t0) / 1_000_000, (t2 - t1) / 1_000_000, (t3 - t2) / 1_000_000, funde.size(),
                text.length());
        assertEquals(GRENZLAST_FUNDE.get(name), funde.size(), name.substring(0, 3) + ": Zahl der Funde");
        assertTrue(text.equals(r.text()), name.substring(0, 3) + ": Roundtrip nicht zeichengleich");
        assertTrue(r.unresolved().isEmpty(), name.substring(0, 3) + ": unaufgeloeste Platzhalter");
    }

    @Test
    void v12_grenzlast_vierzehnEingaben_jedeMitDerErwartetenFundzahl() {
        assertEquals(14, grenzlastEingaben().size());
        assertEquals(grenzlastEingaben().keySet(), GRENZLAST_FUNDE.keySet());
    }

    // ------------------------------------------------------------------ Gegenproben

    @Test
    void gegenprobe_dieMessungSchlaegtAn_wennEinErwartungswertNichtStimmt() {
        Fall fall = satz("probe", "Dienst ", N1, " laeuft");
        List<String> ohne = abweichungen(List.of(fall), alt(), Map.of());
        assertTrue(ohne.isEmpty(), "Standard kein Fund, FREI: heute stimmt es");
        List<String> falsch = abweichungen(List.of(fall), alt(), Map.of("probe", "TELEFON[0,1)0.5:x VOLL"));
        assertEquals(1, falsch.size());
        assertTrue(falsch.get(0).startsWith("probe: ist=keine FREI soll=TELEFON"), "Meldung nennt Ist und Soll");
    }

    @Test
    void gegenprobe_dieMessungSiehtFundeDerProdukterkenner() {
        Fall fall = roh("probe", "Mail an t.krueger" + AT + "kv-beispiel.example heute", "t.krueger");
        String ist = messe(fall, alt());
        assertTrue(ist.startsWith("EMAIL[") && ist.endsWith(" VOLL"), "E-Mail-Fund, Wert ganz abgedeckt");
    }

    @Test
    void gegenprobe_meldungenNennenKeinenTextOderWert() {
        Fall fall = satz("probe", "Dienst ", N2, " laeuft");
        List<String> meldungen = abweichungen(List.of(fall), alt(), Map.of("probe", "falsch"));
        assertEquals(1, meldungen.size());
        assertTrue(!meldungen.get(0).contains("23125") && !meldungen.get(0).contains("Dienst"),
                "Inhalt in der Meldung");
    }

    @Test
    void gegenprobe_lageUnterscheidetFreiTeilVoll() {
        Finding f = new Finding(TELEFON, "bc", 1, 3, 0.9, "x");
        assertEquals("FREI", lage(3, 5, List.of(f)));
        assertEquals("TEIL", lage(0, 2, List.of(f)));
        assertEquals("VOLL", lage(1, 3, List.of(f)));
    }

    @Test
    void gegenprobe_hilfsmethodenDerTestdaten() {
        assertEquals(17, SynthetischeTelefon.ziffern(17).length());
        assertTrue(SynthetischeTelefon.ziffern(17).startsWith("0123"));
        assertEquals(String.join(" ", "0123", "4567", "8901", "2"), SynthetischeTelefon.gruppiert(13, 4));
        assertEquals(5, SynthetischeTelefon.bausteine().size());
        assertEquals(5, SynthetischeTelefon.fremdeLaender().size());
    }
}
