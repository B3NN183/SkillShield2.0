package de.skillshield.core;

import static de.skillshield.core.SynthetischeTelefon.N2;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.TextScannerStandName;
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
 * Vorabmessung des heutigen Stands (Plan personennamen-erkennung, Kapitel 7.1, T-1; Anforderung OF-A1, OF-A3, AK-1
 * bis AK-18, AK-34): Die Beispiele der Anforderung laufen durch die eingefrorene Kopie
 * {@link TextScannerStandName#ALT} und, mit einem Profil, durch {@link NameStand#altMitProfil(Recognizer)}; je Fall
 * sind die gemessenen Funde (Typ, Bereich, Konfidenz, Quelle) und die Lage der Wertpositionen festgehalten:
 * {@code FREI} (kein Fund auf dem Wert), {@code TEIL} (ein Fund deckt einen Teil ab) oder {@code VOLL} (der Wert ist
 * ganz abgedeckt). Die Werte sind der gemessene Ist-Stand und ab Abnahme von T-1 eingefroren (Plan, Kapitel 6.3);
 * sie sind keine Sollwerte des spaeteren Erkenners. Meldungen nennen nur Fall-ID, Typen, Zahlen und Quellen, nie
 * Texte oder Werte.
 *
 * <p>Fuer alle Faelle ohne Eintrag in {@link #ERWARTET} gilt der Standard: kein Fund und Lage {@code FREI} an jedem
 * Wert. Alle Faelle laufen ohne Profil, mit Profil A und mit Profil B; mit Profil gilt {@link #ERWARTET},
 * ueberschrieben durch {@link #ERWARTET_A} und {@link #ERWARTET_B} (nur die Faelle mit anderem Stand). Der Test
 * haelt ausserdem fest: das Referenz-Ticket ohne und mit Profil (V-1, der Name wird zur Laufzeit aus dem Ticket
 * gelesen, nie als Literal geschrieben), die Platzhalternummern (V-2), die Vorhersage der Zusatzfunde je Menge (V-6;
 * jede Stelle, an der ein Ausloeser aus D-4 bis D-7 vor einem grossgeschriebenen Wort steht, nach Menge, Index,
 * Bereich und Art; Rohbericht in {@code target/name-vorab-zusatzfunde.txt}) und die Laufzeiten der 14
 * Grenzlast-Eingaben (nur Messung, {@code target/name-vorab-grenzlast.txt}). Zahlen und Auswertung der Vermutungen
 * V-1 bis V-11 stehen im Bericht des Tasks.
 */
class NameVorabMessungTest {

    private static final String KEINE = "keine";
    private static final String AT = SynthetischeServer.AT;
    private static final FindingType NAME = new FindingType("NAME");

    // ------------------------------------------------------------------ Faelle und Messung

    private record Fall(String id, String text, List<String> werte) {
    }

    private static Fall roh(String id, String text, String... werte) {
        return new Fall(id, text, List.of(werte));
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
        return TextScannerStandName.ALT::scan;
    }

    private static Recognizer profil(String datei) {
        return ProfilLeser.lesen(ProfilPruefstand.bytes(datei), "ab".repeat(32)).erkenner();
    }

    private static Function<String, List<Finding>> altMitProfilA() {
        return NameStand.altMitProfil(profil("profil-a.txt"));
    }

    private static Function<String, List<Finding>> altMitProfilB() {
        return NameStand.altMitProfil(profil("profil-b.txt"));
    }

    /**
     * Ein Profil mit einem Konto-Wort statt der Domaene: die Art {@code domaene} ist in dieser Version reserviert
     * (AK-16 verlangt sie; sie ist nicht lesbar), ein Konto-Praefix mit Backslash ebenso. Das Wort liegt im Konto
     * der Faelle {@code KVBSP\abeispiel}.
     */
    private static Recognizer profilKonto() {
        String text = "profil-version = 1\nprofil-name = Beispiel-KV\n[KONTO]\nanzeige = Konto\nstufe = sicher\n"
                + "wort = abeispiel\n";
        return ProfilLeser.lesen(text.getBytes(StandardCharsets.UTF_8), "ab".repeat(32)).erkenner();
    }

    // ------------------------------------------------------------------ Festgehaltener Stand

    /** Ohne Profil, gemessen mit {@code ALT} (ab T-1 eingefroren). */
    private static final Map<String, String> ERWARTET = new LinkedHashMap<>();

    /** Mit Profil A: nur die Faelle, die vom Stand ohne Profil abweichen (ab T-1 eingefroren). */
    private static final Map<String, String> ERWARTET_A = new LinkedHashMap<>();

    /** Mit Profil B: nur die Faelle, die vom Stand ohne Profil abweichen (ab T-1 eingefroren). */
    private static final Map<String, String> ERWARTET_B = new LinkedHashMap<>();

    /** Mit einem Konto-Wort (statt der reservierten Art {@code domaene}, AK-16, V-5): nur die Abweichungen. */
    private static final Map<String, String> ERWARTET_KONTO = new LinkedHashMap<>();

    /** Mit eigenen Begriffen (AK-15): ein Baustein-Nachname und {@code Nagios} als Programm; alle Faelle. */
    private static final Map<String, String> ERWARTET_BEGRIFFE = new LinkedHashMap<>();

    static {
        // Gemessen mit ALT in T-1; Faelle ohne Eintrag haben heute keinen Fund und FREI an jedem Wert. Alle Namen der
        // Anforderung sind frei (V-1, V-3 bis V-5); die Eintraege sind Funde des Bestands daneben (kein Fund
        // liegt auf einem Namen, ausser dort, wo der Name in einer Adresse oder einem Begriff steht):
        // AK-3, AK-16: ein Name in einer E-Mail-Adresse oder URL ist ganz vom Bestandsfund bedeckt
        ERWARTET.put("AK-03-12", "EMAIL[5,37)0.95:email VOLL");
        ERWARTET.put("AK-13-9", "URL[6,59)0.95:url VOLL");
        ERWARTET.put("AK-16-email", "EMAIL[8,45)0.95:email VOLL");
        ERWARTET.put("AK-16-nameUndEmail", "EMAIL[27,64)0.95:email FREI/VOLL");
        ERWARTET.put("AK-16-url", "URL[0,48)0.95:url VOLL");
        ERWARTET.put("AK-16-emailMitName", "EMAIL[5,37)0.95:email VOLL");
        ERWARTET.put("OF-A3-urlName", "URL[8,54)0.95:url VOLL");
        ERWARTET.put("OF-A3-nameNachEmail", "EMAIL[0,24)0.95:email VOLL/FREI");
        // V-3: der Pfad-Fund endet am ersten Leerzeichen; "Herr" ist im Fund, der Name davor-nach nicht
        ERWARTET.put("AK-16-pfad", "PFAD[0,13)0.95:pfad-laufwerk FREI/VOLL");
        ERWARTET.put("OF-A3-pfadUnc", "PFAD[16,49)0.95:pfad-unc FREI");
        // Telefon, KV, Passwort, Verbindung, IP neben dem Namen: der Name bleibt frei, der Wert ist ein Fund
        ERWARTET.put("AK-04", "TELEFON[32,45)0.9:telefon-kontext FREI/VOLL");
        ERWARTET.put("AK-06-telefon", "TELEFON[27,40)0.9:telefon-kontext FREI/VOLL");
        ERWARTET.put("AK-10-11", "TELEFON[27,40)0.9:telefon-kontext VOLL");
        ERWARTET.put("AK-17-telefon", "TELEFON[24,37)0.9:telefon-kontext FREI/VOLL");
        ERWARTET.put("AK-17-bsnr", "BSNR[24,33)0.9:bsnr FREI/VOLL");
        ERWARTET.put("AK-17-passwort", "PASSWORT[37,48)0.95:passwort-kontext FREI/VOLL");
        ERWARTET.put("AK-17-verbindung", "HOST[25,29)0.9:odbc-host DBDIENST[39,43)0.9:odbc-dienst FREI/VOLL");
        ERWARTET.put("AK-17-emailNeben", "EMAIL[27,51)0.95:email FREI/VOLL");
        ERWARTET.put("OF-A3-ipHinterName", "IP[18,28)0.85:ipv4 FREI/VOLL");
        ERWARTET.put("OF-A3-telefonDavor", "TELEFON[5,18)0.9:telefon-kontext VOLL/FREI");
        ERWARTET.put("OF-A3-tokenInName", "PASSWORT[36,47)0.95:passwort-kontext FREI");
        // Profil A: ArvisPro ist ein Profil-Fund
        ERWARTET_A.put("AK-03-10", "PROGRAMM[5,13)0.95:profil-wort VOLL");
        ERWARTET_A.put("AK-13-2", "PROGRAMM[36,44)0.95:profil-wort VOLL");
        ERWARTET_A.put("OF-A3-programmName", "PROGRAMM[23,31)0.95:profil-wort FREI/VOLL");
        // Profil B: dasselbe, dazu das Gruppenpraefix GG- in der Loesung
        ERWARTET_B.putAll(ERWARTET_A);
        ERWARTET_B.put("AK-13-8", "GRUPPE[15,38)0.95:profil-praefix FREI");
        // Konto-Wort: ein Teil des Kontos neben dem Namen
        ERWARTET_KONTO.put("AK-16-konto", "KONTO[14,23)0.95:profil-wort TEIL");
        ERWARTET_KONTO.put("AK-16-kontoMitName", "KONTO[25,34)0.95:profil-wort FREI/TEIL");
        // AK-15: ein gemerkter Name oder ein gemerktes Werkzeug ist ein Fund mit Quelle eigener-begriff
        ERWARTET_BEGRIFFE.put("AK-15-herr", "PROGRAMM[5,17)0.95:eigener-begriff VOLL");
        ERWARTET_BEGRIFFE.put("AK-15-melder", "PROGRAMM[8,14)0.95:eigener-begriff VOLL");
        ERWARTET_BEGRIFFE.put("AK-15-gruss", "PROGRAMM[6,18)0.95:eigener-begriff VOLL");
        ERWARTET_BEGRIFFE.put("AK-15-nurName", "PROGRAMM[10,22)0.95:eigener-begriff FREI/VOLL");
    }

    // ------------------------------------------------------------------ AK-1 bis AK-3: Anrede und Titel

    private static List<Fall> anrede() {
        List<Fall> f = new ArrayList<>();
        String[] anreden = {"Herr", "Herrn", "Hr.", "Frau", "Fr.", "Dr.", "Prof."};
        String[] namen = {"Beispielmann", "Beispielmann", "Beispielmann", "Musterfrau", "Musterfrau", "Testmann",
            "Demoberg"};
        for (int i = 0; i < anreden.length; i++) {
            f.add(roh("AK-01-" + (i + 1), "Sehr geehrter " + anreden[i] + " " + namen[i] + ", vielen Dank.",
                    namen[i]));
        }
        f.add(roh("AK-01-titel", "Sehr geehrter Herr Dr. Beispielmann, vielen Dank.", "Beispielmann"));
        f.add(roh("AK-01-titelKette", "Sehr geehrte Frau Prof. Dr. med. Beispielfrau, vielen Dank.",
                "Beispielfrau"));
        f.add(roh("AK-01-kollege", "Kollege Testmann ist erreichbar.", "Testmann"));
        f.add(roh("AK-01-kollegin", "Kollegin Musterfrau ist erreichbar.", "Musterfrau"));
        f.add(roh("AK-02-vorname", "Herr Carl Beispielmann", "Carl Beispielmann"));
        f.add(roh("AK-02-doppelname", "Frau Anna Beispiel-Musterfrau", "Anna Beispiel-Musterfrau"));
        f.add(roh("AK-02-partikel", "Herr Carl von Beispielmann", "Carl von Beispielmann"));
        f.add(roh("AK-02-initiale", "Herr T. Beispielmann", "T. Beispielmann"));
        f.add(roh("AK-02-apostroph", "Frau Dora O'Beispiel", "Dora O'Beispiel"));
        f.add(roh("AK-02-umlaut", "Herr " + SynthetischeNamen.JUERGEN + " Probestein",
                SynthetischeNamen.JUERGEN + " Probestein"));
        f.add(roh("AK-02-genitiv", "Herr Beispielmanns Konto", "Beispielmanns"));
        f.add(roh("AK-02-punkt", "Herr Beispielmann.", "Beispielmann"));
        f.add(roh("AK-02-komma", "Herr Beispielmann, danke", "Beispielmann"));
        f.add(roh("AK-02-klammer", "(Herr Beispielmann)", "Beispielmann"));
        f.add(roh("AK-02-anfuehrung", "\"Herr Beispielmann\"", "Beispielmann"));
        f.add(roh("AK-02-hat", "Herr Beispielmann hat angerufen", "Beispielmann"));
        f.add(roh("AK-02-zeilenende", "Herr Beispielmann\nNaechste Zeile", "Beispielmann"));
        f.add(roh("AK-02-textende", "Herr Beispielmann", "Beispielmann"));
        f.add(roh("AK-02-dreiWoerter", "Herr Carl Maria Beispielmann", "Carl Maria", "Beispielmann"));
        String[] ohneName = {"Herr der Ringe", "Frau und Herr", "Herr", "Herr Administrator", "Frau Doktor",
            "Herr Kollege", "Herr 4711", "Herr tkrueger", "Herr BEISPIELMANN", "Herr ArvisPro",
            "Herr Beispielmann_2", "Herr Beispielmann" + AT + "kv-beispiel.example", "Herr Beispielmann.pdf",
            "Dr. Web meldet einen Fund", "Fr. 12.02.2026", "Fr. 10:30", "Prof. Dr.", "Herr\nBeispielmann",
            "Herrmann Beispielmann", "Herrschaft Zugriff", "Frauenhofer", "xHerr Beispielmann",
            "Kollegen Zugriff gewaehren"};
        String[] ohneNameWert = {"Ringe", "Herr", "Herr", "Administrator", "Doktor", "Kollege", "4711", "tkrueger",
            "BEISPIELMANN", "ArvisPro", "Beispielmann", "Beispielmann", "Beispielmann", "Web", "12.02.2026", "10:30",
            "Dr.", "Beispielmann", "Beispielmann", "Zugriff", "Frauenhofer", "Beispielmann", "Zugriff"};
        for (int i = 0; i < ohneName.length; i++) {
            f.add(roh("AK-03-" + (i + 1), ohneName[i], ohneNameWert[i]));
        }
        return f;
    }

    // ------------------------------------------------------------------ AK-4 bis AK-7: Rollenwoerter

    private static List<Fall> rolle() {
        List<Fall> f = new ArrayList<>();
        f.add(roh("AK-04", "Melder: Anna Beispielfrau, Tel. " + N2, "Anna Beispielfrau", N2));
        String[] woerter = {"Melder", "Melderin", "Ansprechpartner", "Ansprechpartnerin", "Bearbeiter",
            "Bearbeiterin", "Anrufer", "Anruferin", "Ersteller", "Erstellerin", "Antragsteller", "Antragstellerin",
            "Auftraggeber", "Auftraggeberin", "Kontaktperson", "Reporter", "Requester", "Caller", "Assignee",
            "Assigned to", "melder", "MELDER"};
        for (int i = 0; i < woerter.length; i++) {
            f.add(roh("AK-05-" + (i + 1), woerter[i] + ": Carl Testmann", "Carl Testmann"));
        }
        f.add(roh("AK-05-gleich", "Melder = Carl Testmann", "Carl Testmann"));
        f.add(roh("AK-05-leerzeichenDavor", "Melder : Carl Testmann", "Carl Testmann"));
        f.add(roh("AK-05-tab", "Melder:\tCarl Testmann", "Carl Testmann"));
        f.add(roh("AK-05-ohneLeerzeichen", "Melder:Carl Testmann", "Carl Testmann"));
        f.add(roh("AK-06-komma", "Ansprechpartner: Beispielfrau, Anna", "Beispielfrau, Anna"));
        f.add(roh("AK-06-telefon", "Melder: Beispielmann, Tel. " + N2, "Beispielmann", N2));
        f.add(roh("AK-06-ohneRolle", "Beispielfrau, Anna", "Beispielfrau, Anna"));
        f.add(roh("AK-06-exportImport", "Export, Import", "Export, Import"));
        f.add(roh("AK-06-windowsLinux", "Windows, Linux", "Windows, Linux"));
        String[] ohne = {"Melder: unbekannt", "Melder: 4711", "Melder: INC0004711", "Melder: tkrueger",
            "Melder: System", "Melder: Monitoring", "Melder: Nagios", "Bearbeiter: Helpdesk",
            "Ersteller: Support-Team", "Ansprechpartner: Firma Beispielmann GmbH", "Melder: Beispielmann GmbH",
            "Melder: Version 4.2", "Melder: Ticket #48213", "Melder\nAnna Beispielfrau",
            "Melder war Anna Beispielfrau", "Melder Anna Beispielfrau", "Melderliste: Anna Beispielfrau",
            "Melder-Konto: Anna Beispielfrau", "Betroffen: Anna Beispielfrau", "Kontakt: Anna Beispielfrau",
            "**Melder:** Anna Beispielfrau", "Melder: KVBSP\\tkrueger"};
        String[] ohneWert = {"unbekannt", "4711", "INC0004711", "tkrueger", "System", "Monitoring", "Nagios",
            "Helpdesk", "Support-Team", "Firma Beispielmann GmbH", "Beispielmann GmbH", "Version", "Ticket",
            "Anna Beispielfrau", "Anna Beispielfrau", "Anna Beispielfrau", "Anna Beispielfrau",
            "Anna Beispielfrau", "Anna Beispielfrau", "Anna Beispielfrau", "Anna Beispielfrau", "KVBSP"};
        for (int i = 0; i < ohne.length; i++) {
            f.add(roh("AK-07-" + (i + 1), ohne[i], ohneWert[i]));
        }
        return f;
    }

    // ------------------------------------------------------------------ AK-8 bis AK-11: von, Gruss

    private static List<Fall> vonUndGruss() {
        List<Fall> f = new ArrayList<>();
        String[] ausloeser = {"gemeldet von", "gemeldet durch", "erstellt von", "angelegt von", "bearbeitet von",
            "i. A.", "i.A.", "i. V.", "i.V.", "im Auftrag", "im Auftrag von"};
        for (int i = 0; i < ausloeser.length; i++) {
            f.add(roh("AK-08-" + (i + 1), "Das Ticket wurde " + ausloeser[i] + " Anna Beispielfrau.",
                    "Anna Beispielfrau"));
        }
        String[] ohne = {"erstellt von Hand", "erstellt von Skript", "gemeldet von Nagios", "gemeldet von Kunden",
            "bearbeitet von Dritten", "bearbeitet von Support", "erstellt von System", "bearbeitet von 2 Personen",
            "i. A. gilt", "im Auftrag der Geschaeftsfuehrung", "gemeldet von", "gemeldet von\nAnna Beispielfrau",
            "Zugangsdaten erstellt vonAnna"};
        String[] ohneWert = {"Hand", "Skript", "Nagios", "Kunden", "Dritten", "Support", "System", "2",
            "gilt", "Geschaeftsfuehrung", "von", "Anna Beispielfrau", "vonAnna"};
        for (int i = 0; i < ohne.length; i++) {
            f.add(roh("AK-08-ohne-" + (i + 1), ohne[i], ohneWert[i]));
        }
        String[] formeln = {"Viele Grüße", "Beste Grüße", "Liebe Grüße", "Schöne Grüße", "Herzliche Grüße",
            "Freundliche Grüße", "Mit freundlichen Grüßen", "Mit besten Grüßen", "Gruß", "Grüße", "Gruss", "LG",
            "VG", "MfG", "Best regards", "Kind regards", "Regards"};
        for (int i = 0; i < formeln.length; i++) {
            f.add(roh("AK-09-formel-" + (i + 1), formeln[i] + "\nAnna Beispielfrau", "Anna Beispielfrau"));
        }
        f.add(roh("AK-09-leerzeile", "Mit freundlichen Grüßen\n\nAnna Beispielfrau", "Anna Beispielfrau"));
        f.add(roh("AK-09-gleicheZeile", "Viele Grüße, Anna", "Anna"));
        f.add(roh("AK-09-gruss", "Gruß Anna", "Anna"));
        f.add(roh("AK-09-lg", "LG Anna", "Anna"));
        f.add(roh("AK-09-englisch", "Best regards, Carl Testmann", "Carl Testmann"));
        f.add(roh("AK-09-leerraum", "  Viele Grüße\n  Anna Beispielfrau", "Anna Beispielfrau"));
        f.add(roh("AK-09-punkt", "Viele Grüße\nAnna Beispielfrau.", "Anna Beispielfrau"));
        String[] ohneSignatur = {"Viele Grüße\nIhr Helpdesk", "Viele Grüße\nSupport-Team", "Viele Grüße\nIT-Betrieb",
            "Viele Grüße\nAnna Beispielfrau, IT-Betrieb", "Viele Grüße\nAnna Beispielfrau 4711",
            "Viele Grüße\nDein Beispielmann", "Viele Grüße\nAnna Maria Carl Beispielfrau",
            "Viele Grüße\n\n\nAnna Beispielfrau", "Viele Grüße aus dem Rechenzentrum", "Viele Grüße an alle",
            "Danke und viele Grüße\nTel. " + N2, "Ich schicke Viele Grüße Anna"};
        String[] ohneSignaturWert = {"Helpdesk", "Support-Team", "IT-Betrieb", "Anna Beispielfrau", "Anna Beispielfrau",
            "Beispielmann", "Anna Maria", "Anna Beispielfrau", "Rechenzentrum", "alle", N2, "Anna"};
        for (int i = 0; i < ohneSignatur.length; i++) {
            f.add(roh("AK-10-" + (i + 1), ohneSignatur[i], ohneSignaturWert[i]));
        }
        String[] gruss = {"Hallo Anna,", "Hi Anna!", "Hey Carl Testmann,", "Moin Anna,", "Liebe Anna,",
            "Lieber Carl,", "Guten Tag Anna,", "Guten Morgen Anna!", "Guten Abend Anna,"};
        String[] grussWert = {"Anna", "Anna", "Carl Testmann", "Anna", "Anna", "Carl", "Anna", "Anna", "Anna"};
        for (int i = 0; i < gruss.length; i++) {
            f.add(roh("AK-11-" + (i + 1), gruss[i], grussWert[i]));
        }
        String[] ohneGruss = {"Hallo zusammen,", "Hallo Team,", "Hallo Kollegen,", "Hallo Helpdesk,",
            "Liebe Grüße,", "Hallo Welt", "Hallo Anna", "Hallo Server,", "Wir sagen Hallo Anna,",
            "Hallo Herr Beispielmann,"};
        String[] ohneGrussWert = {"zusammen", "Team", "Kollegen", "Helpdesk", "Grüße", "Welt", "Anna", "Server",
            "Anna", "Beispielmann"};
        for (int i = 0; i < ohneGruss.length; i++) {
            f.add(roh("AK-11-ohne-" + (i + 1), ohneGruss[i], ohneGrussWert[i]));
        }
        return f;
    }

    // ------------------------------------------------------------------ AK-12, AK-13: Grenzen und Fachbegriffe

    private static List<Fall> grenzenUndFachbegriffe() {
        List<Fall> f = new ArrayList<>();
        f.add(roh("AK-12-1", "Anna Beispielfrau hat sich ausgesperrt.", "Anna Beispielfrau"));
        f.add(roh("AK-12-2", "Beispielfrau, Anna", "Beispielfrau, Anna"));
        f.add(roh("AK-12-3", "Die Datei von Anna Beispielfrau fehlt.", "Anna Beispielfrau"));
        f.add(roh("AK-12-4", "Berta Muster, geboren am 14.03.1958, Diagnose J45.0.", "Berta Muster"));
        f.add(roh("AK-12-5", "Kollegen Beispielmann", "Beispielmann"));
        String[] fach = {"Ticket #48213 – Berechtigungsfehler Abrechnungsexport",
            "Seit dem Update auf Version 4.2 von ArvisPro kann der Export nicht mehr geschrieben werden",
            "Siehe auch Change CHG0012345", "Windows Server 2022", "Microsoft Teams", "Exchange Online",
            "Dienst neu gestartet", "Lösung: Gruppe GG-ABR-Export-Schreiben ergänzt",
            "Doku: https://wiki.kvbsp.local/display/IT/Abrechnungsexport"};
        String[] fachWert = {"Berechtigungsfehler", "ArvisPro", "CHG0012345", "Windows", "Microsoft Teams",
            "Exchange Online", "Dienst", "Gruppe", "Abrechnungsexport"};
        for (int i = 0; i < fach.length; i++) {
            f.add(roh("AK-13-" + (i + 1), fach[i], fachWert[i]));
        }
        return f;
    }

    // ------------------------------------------------------------------ AK-16, AK-17, OF-A3: Bestand daneben

    private static List<Fall> bestand() {
        List<Fall> f = new ArrayList<>();
        f.add(roh("AK-16-email", "Melder: anna.beispielfrau" + AT + "kv-beispiel.example",
                "anna.beispielfrau" + AT + "kv-beispiel.example"));
        f.add(roh("AK-16-nameUndEmail", "Melder: Anna Beispielfrau <anna.beispielfrau" + AT
                + "kv-beispiel.example>", "Anna Beispielfrau", "anna.beispielfrau" + AT + "kv-beispiel.example"));
        f.add(roh("AK-16-pfad", "D:\\Daten\\Herr Beispielmann\\Export.log", "Beispielmann", "Herr"));
        f.add(roh("AK-16-url", "https://wiki.kv-beispiel.example/Frau-Musterfrau", "Frau-Musterfrau"));
        f.add(roh("AK-16-konto", "Melder: KVBSP\\abeispiel", "KVBSP\\abeispiel"));
        f.add(roh("AK-16-kontoMitName", "Herr Beispielmann (KVBSP\\abeispiel)", "Beispielmann", "KVBSP\\abeispiel"));
        f.add(roh("AK-16-emailMitName", "Herr Beispielmann" + AT + "kv-beispiel.example", "Beispielmann"));
        f.add(roh("AK-17-telefon", "Frau Beispielfrau, Tel. " + N2, "Beispielfrau", N2));
        f.add(roh("AK-17-bsnr", "Herr Beispielmann, BSNR " + SynthetischeKvNummern.BSNR_BEKANNT, "Beispielmann",
                SynthetischeKvNummern.BSNR_BEKANNT));
        f.add(roh("AK-17-passwort", "Melder: Anna Beispielfrau, Passwort: " + SynthetischeGeheimnisse.P1,
                "Anna Beispielfrau", SynthetischeGeheimnisse.P1));
        f.add(roh("AK-17-verbindung", "Herr Beispielmann Server=db01;Database=Demo;", "Beispielmann", "db01"));
        f.add(roh("AK-17-emailNeben", "Melder: Anna Beispielfrau (anna" + AT + "kv-beispiel.example)",
                "Anna Beispielfrau", "anna"));
        f.add(roh("OF-A3-pfadUnc", "Frau Musterfrau \\\\srv-fs02.kvbsp.local\\Abrechnung", "Musterfrau"));
        f.add(roh("OF-A3-urlName", "Melder: https://wiki.kv-beispiel.example/Carl-Testmann", "Carl-Testmann"));
        f.add(roh("OF-A3-nameNachEmail", "anna" + AT + "kv-beispiel.example Herr Beispielmann", "anna",
                "Beispielmann"));
        f.add(roh("OF-A3-ipHinterName", "Herr Beispielmann 192.0.2.47", "Beispielmann", "192.0.2.47"));
        f.add(roh("OF-A3-telefonDavor", "Tel. " + N2 + " Herr Beispielmann", N2, "Beispielmann"));
        f.add(roh("OF-A3-programmName", "Herr Beispielmann sagt ArvisPro", "Beispielmann", "ArvisPro"));
        f.add(roh("OF-A3-tokenInName", "Melder: Anna Beispielfrau Passwort: " + SynthetischeGeheimnisse.P1,
                "Anna Beispielfrau"));
        return f;
    }

    private static List<Fall> alleFaelle() {
        List<Fall> alle = new ArrayList<>();
        for (List<Fall> gruppe : List.of(anrede(), rolle(), vonUndGruss(), grenzenUndFachbegriffe(), bestand())) {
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

    /** Die Faelle, die vom Standard (kein Fund, FREI) abweichen, als Zeilen {@code id|ist} (Rohbericht). */
    private static String istTabelle(List<Fall> faelle, Function<String, List<Finding>> scan) {
        StringBuilder sb = new StringBuilder();
        for (Fall f : faelle) {
            String ist = messe(f, scan);
            if (!ist.equals(standard(f))) {
                sb.append(f.id()).append('|').append(ist).append('\n');
            }
        }
        return sb.toString();
    }

    /** Schreibt die gemessenen Ist-Tabellen (nur Fall-IDs, Funde und Lagen) nach {@code target/name-vorab-ist.txt}. */
    @Test
    void messung_schreibtDieIstTabellen() throws IOException {
        StringBuilder sb = new StringBuilder("Ist-Tabellen der Vorabmessung (Rohbericht, ohne Textinhalt)\n");
        sb.append("\n== ohne Profil\n").append(istTabelle(alleFaelle(), alt()));
        sb.append("\n== Profil A\n").append(istTabelle(alleFaelle(), altMitProfilA()));
        sb.append("\n== Profil B\n").append(istTabelle(alleFaelle(), altMitProfilB()));
        sb.append("\n== Konto\n").append(istTabelle(bestand(), NameStand.altMitProfil(profilKonto())));
        sb.append("\n== Begriffe\n").append(istTabelle(begriffeFaelle(),
                NameStand.altMitProfilUndBegriffen(null, begriffeErkenner())));
        schreibe("name-vorab-ist.txt", sb.toString());
        assertTrue(sb.length() > 100);
    }

    @Test
    void messung_alleFaelle_idsEindeutig() {
        List<Fall> alle = alleFaelle();
        assertEquals(alle.size(), alle.stream().map(Fall::id).distinct().count(), "Ids eindeutig");
    }

    @Test
    void messung_anrede_ak1Bis3_ohneProfil() {
        assertEquals(List.of(), abweichungen(anrede(), alt(), ERWARTET));
    }

    @Test
    void messung_rolle_ak4Bis7_ohneProfil() {
        assertEquals(List.of(), abweichungen(rolle(), alt(), ERWARTET));
    }

    @Test
    void messung_vonUndGruss_ak8Bis11_ohneProfil() {
        assertEquals(List.of(), abweichungen(vonUndGruss(), alt(), ERWARTET));
    }

    @Test
    void messung_grenzenUndFachbegriffe_ak12Ak13_ohneProfil() {
        assertEquals(List.of(), abweichungen(grenzenUndFachbegriffe(), alt(), ERWARTET));
    }

    @Test
    void messung_bestandDaneben_ak16Ak17OfA3_ohneProfil() {
        assertEquals(List.of(), abweichungen(bestand(), alt(), ERWARTET));
    }

    @Test
    void messung_alleFaelle_mitProfilA() {
        assertEquals(List.of(), abweichungen(alleFaelle(), altMitProfilA(), mitUeberschreibung(ERWARTET_A)));
    }

    @Test
    void messung_alleFaelle_mitProfilB() {
        assertEquals(List.of(), abweichungen(alleFaelle(), altMitProfilB(), mitUeberschreibung(ERWARTET_B)));
    }

    @Test
    void messung_bestandDaneben_mitKontoPraefix() {
        assertEquals(List.of(), abweichungen(bestand(), NameStand.altMitProfil(profilKonto()),
                mitUeberschreibung(ERWARTET_KONTO)));
    }

    private static List<Fall> begriffeFaelle() {
        List<Fall> f = new ArrayList<>();
        f.add(roh("AK-15-herr", "Herr Beispielmann", "Beispielmann"));
        f.add(roh("AK-15-melder", "Melder: Nagios", "Nagios"));
        f.add(roh("AK-15-gruss", "Hallo Beispielmann,", "Beispielmann"));
        f.add(roh("AK-15-nurName", "Herr Carl Beispielmann", "Carl", "Beispielmann"));
        return f;
    }

    private static Recognizer begriffeErkenner() {
        return EigeneBegriffe.leer().mitBegriff(SynthetischeNamen.BEISPIELMANN, "PROGRAMM", "Programm")
                .mitBegriff("Nagios", "PROGRAMM", "Programm").erkenner().orElseThrow();
    }

    @Test
    void messung_eigeneBegriffe_ak15_dieBegriffeSindFundeMitQuelleEigenerBegriff() {
        assertEquals(List.of(), abweichungen(begriffeFaelle(),
                NameStand.altMitProfilUndBegriffen(null, begriffeErkenner()), ERWARTET_BEGRIFFE));
    }

    // ------------------------------------------------------------------ V-1, V-2: Referenz-Ticket

    /** Die zehn Funde von heute im Referenz-Ticket ohne Profil (wie {@code ReferenzTicketStand.OHNE_PROFIL}). */
    private static final List<String> HEUTE = List.of("EMAIL[77,106)0.95:email", "TELEFON[114,127)0.9:telefon-kontext",
            "PFAD[291,334)0.95:pfad-unc", "IP[419,429)0.85:ipv4", "PFAD[443,475)0.95:pfad-laufwerk",
            "PFAD[480,504)0.9:pfad-unix", "HOST[553,576)0.95:jdbc-host", "DBDIENST[582,589)0.95:jdbc-dienst",
            "PASSWORT[673,684)0.95:passwort-kontext", "URL[691,744)0.95:url");

    /** Der Bereich des Namens in der Meldezeile: aus dem Ticket gelesen, nie als Literal geschrieben (P-9). */
    private static int[] namensbereich(String ticket) {
        int von = ticket.indexOf("Melder: ") + "Melder: ".length();
        return new int[] {von, ticket.indexOf(" (", von)};
    }

    @Test
    void v1_referenzTicket_ohneProfil_dieZehnFundeVonHeute_derNameIstFrei() {
        String ticket = SynthetischeServer.ticket();
        int[] name = namensbereich(ticket);
        assertEquals(62, name[0], "Anfang des Namens");
        assertEquals(75, name[1], "Ende des Namens");
        List<Finding> funde = TextScannerStandName.ALT.scan(ticket);
        assertEquals(HEUTE, beschreibeListe(funde));
        assertEquals("FREI", lage(name[0], name[1], funde), "Name [62,75)");
        assertEquals("FREI", lage(name[0] - 8, name[0], funde), "Melder: davor");
        assertEquals(List.of(), abweichungen(List.of(roh("ticket", ticket, ticket.substring(name[0], name[1]))),
                alt(), Map.of("ticket", beschreibe(funde) + " FREI")));
    }

    @Test
    void v1_referenzTicket_mitProfilA_elfFunde_mitProfilB_zwanzigFunde_derNameBleibtFrei() {
        String ticket = SynthetischeServer.ticket();
        int[] name = namensbereich(ticket);
        List<Finding> a = altMitProfilA().apply(ticket);
        assertEquals(11, a.size());
        assertTrue(beschreibeListe(a).containsAll(HEUTE), "die zehn Funde bleiben");
        assertEquals("PROGRAMM[261,269)0.95:profil-wort", beschreibeListe(a).stream()
                .filter(b -> b.startsWith("PROGRAMM")).findFirst().orElseThrow());
        assertEquals("FREI", lage(name[0], name[1], a), "Profil A: Name");
        List<Finding> b = altMitProfilB().apply(ticket);
        assertEquals(20, b.size());
        assertTrue(beschreibeListe(b).containsAll(HEUTE), "die zehn Funde bleiben mit Profil B");
        assertEquals("FREI", lage(name[0], name[1], b), "Profil B: Name");
        assertEquals("FREI", lage(name[0] - 8, name[1] + 2, b), "Profil B: nichts vor der E-Mail-Adresse");
    }

    @Test
    void v1_referenzTicket_mitGemerktemArvisPro_elfFunde_derNameIstFrei() {
        String ticket = SynthetischeServer.ticket();
        int[] name = namensbereich(ticket);
        EigeneBegriffe begriffe = EigeneBegriffe.leer().mitBegriff("ArvisPro", "PROGRAMM", "Programm");
        Recognizer erkenner = begriffe.erkenner().orElseThrow();
        List<Finding> alt = NameStand.altMitProfil(erkenner).apply(ticket);
        List<String> erwartet = new ArrayList<>(HEUTE);
        erwartet.add(2, "PROGRAMM[261,269)0.95:eigener-begriff");
        erwartet.sort(Comparator.comparingInt(NameVorabMessungTest::startVon));
        assertEquals(erwartet, beschreibeListe(alt));
        assertEquals(11, alt.size());
        assertEquals("FREI", lage(name[0], name[1], alt));
        // derselbe Stand ueber den ProfilScanner mit standard() (Stand T-1: standard() ist gleich ALT)
        // Umgestellt durch personennamen-erkennung T-4 (Regel 1, Plan 6.4): Ohne Filter ist der Test rot, weil der
        // Name hinter Melder: seit T-4 ein NAME-Fund ist (1 NAME-Fund, NAME[62,75)name-rolle); Erwartung und Stand
        // bleiben, die Scanfunktion wird mit NameStand.ohneNamenFunde umhuellt.
        List<Finding> scanner = NameStand.ohneNamenFunde(
                new ProfilScanner(TextScanner.standard(), text -> List.of(), erkenner).scan(ticket));
        assertEquals(beschreibeListe(alt), beschreibeListe(scanner));
    }

    private static int startVon(String beschrieben) {
        int von = beschrieben.indexOf('[') + 1;
        return Integer.parseInt(beschrieben.substring(von, beschrieben.indexOf(',', von)));
    }

    private static List<Finding> sortiert(List<Finding> funde) {
        List<Finding> liste = new ArrayList<>(funde);
        liste.sort(Comparator.comparingInt(Finding::start));
        return liste;
    }

    @Test
    void v2_platzhalternummern_mitEinemUnterstelltenNameFund_zaehlerGiltUeberAlleTypen() {
        String ticket = SynthetischeServer.ticket();
        int[] name = namensbereich(ticket);
        List<Finding> funde = new ArrayList<>(TextScannerStandName.ALT.scan(ticket));
        funde.add(new Finding(NAME, ticket.substring(name[0], name[1]), name[0], name[1], 0.85, "name-rolle"));
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(ticket, sortiert(funde));
        String ersetzt = p.text();
        for (String platzhalter : List.of("[[NAME_1]]", "[[EMAIL_2]]", "[[TELEFON_3]]", "[[PFAD_4]]", "[[IP_5]]",
                "[[PFAD_6]]", "[[PFAD_7]]", "[[HOST_8]]", "[[DBDIENST_9]]", "[[PASSWORT_10]]", "[[URL_11]]")) {
            assertTrue(ersetzt.contains(platzhalter), "Platzhalter " + platzhalter);
        }
        assertTrue(ersetzt.contains("Melder: [[NAME_1]] ([[EMAIL_2]]), Tel. [[TELEFON_3]]"), "die Meldezeile");
        assertTrue(ticket.equals(new Reidentifier().restore(ersetzt, p.mapping()).text()), "Roundtrip");
    }

    @Test
    void v2_einzelnerNameFundImSatz_heisstName1_undDasTelefonDanachTelefon2() {
        String text = "Melder: Anna Beispielfrau, Tel. " + N2;
        int von = text.indexOf("Anna");
        int tel = text.indexOf(N2);
        List<Finding> funde = List.of(
                new Finding(NAME, "Anna Beispielfrau", von, von + 17, 0.85, "name-rolle"),
                new Finding(new FindingType("TELEFON"), N2, tel, tel + N2.length(), 0.90, "telefon-kontext"));
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        assertEquals("Melder: [[NAME_1]], Tel. [[TELEFON_2]]", p.text());
        ReidentificationResult r = new Reidentifier().restore(p.text(), p.mapping());
        assertTrue(text.equals(r.text()), "Roundtrip");
    }

    // ------------------------------------------------------------------ V-6: Vorhersage der Zusatzfunde

    /** Eine Stelle, an der ein Ausloeser vor einem grossgeschriebenen Wort steht; nur Zahlen und Art. */
    record Treffer(String menge, int index, int start, String art, boolean formgerecht, boolean frei) {

        String zeile() {
            return menge + "#" + index + " wortanfang=" + start + " art=" + art + " form="
                    + (formgerecht ? "ja" : "nein") + " frei=" + (frei ? "ja" : "nein");
        }
    }

    private static boolean grossbuchstabe(int cp) {
        return Character.isUpperCase(cp) || Character.isTitleCase(cp);
    }

    /**
     * Form eines Namenswortes nach D-8 (ohne Ausnahmeliste): zwei bis 30 Buchstaben, grosser Anfang, kein weiterer
     * Grossbuchstabe ausser hinter Bindestrich oder Apostroph, keine Kennung dahinter.
     */
    private static boolean namenswortForm(String n, int p) {
        int e = NamenWaechterTest.wortEnde(n, p);
        int zeichen = n.codePointCount(p, e);
        if (zeichen < 2 || zeichen > 30 || !grossbuchstabe(n.codePointAt(p))) {
            return false;
        }
        for (int i = n.offsetByCodePoints(p, 1); i < e; i = n.offsetByCodePoints(i, 1)) {
            int cp = n.codePointAt(i);
            boolean nachTrenner = n.charAt(i - 1) == '-' || n.charAt(i - 1) == '\'' || n.charAt(i - 1) == (char) 0x2019;
            if (grossbuchstabe(cp) && !nachTrenner) {
                return false;
            }
        }
        if (e < n.length()) {
            char c = n.charAt(e);
            if (Character.isDigit(c) || c == '_' || c == '@' || c == '\\' || c == '/') {
                return false;
            }
            if ((c == '.' || c == '-') && e + 1 < n.length() && Character.isLetterOrDigit(n.charAt(e + 1))) {
                return false;
            }
        }
        return true;
    }

    /** Alle Stellen eines Textes: Ausloeser, dahinter ein Wort mit grossem Anfangsbuchstaben. */
    static List<Treffer> vorhersage(String menge, int index, NamenWaechterTest.Normal nrm,
            Function<String, List<Finding>> alt) {
        List<Treffer> treffer = new ArrayList<>();
        String n = nrm.text();
        List<Finding> bestand = null;
        for (NamenWaechterTest.Stelle s : NamenWaechterTest.ausloeserIn(n)) {
            for (int w : NamenWaechterTest.namenStarts(n, s)) {
                if (!grossbuchstabe(n.codePointAt(w))) {
                    continue;
                }
                if (bestand == null) {
                    bestand = alt.apply(n);
                }
                boolean frei = true;
                for (Finding f : bestand) {
                    if (w >= f.start() && w < f.end()) {
                        frei = false;
                    }
                }
                treffer.add(new Treffer(menge, index, w, s.art().name(), namenswortForm(n, w), frei));
            }
        }
        return treffer;
    }

    private static List<Treffer> vorhersage(String menge, List<String> texte) {
        return vorhersage(menge, texte, alt());
    }

    /** Wie {@link #vorhersage(String, List)}; "frei" richtet sich nach den Funden der Scanfunktion. */
    private static List<Treffer> vorhersage(String menge, List<String> texte,
            Function<String, List<Finding>> scan) {
        List<Treffer> alle = new ArrayList<>();
        for (int i = 0; i < texte.size(); i++) {
            alle.addAll(vorhersage(menge, i, NamenWaechterTest.roh(texte.get(i)), scan));
        }
        return alle;
    }

    /** Die Texte der Mengen: die 22 versiegelten, dazu Korpora und Generatoren der Vorgaenger (20 000 Texte). */
    private static Map<String, Supplier<List<String>>> mengen() {
        Map<String, Supplier<List<String>>> m = new LinkedHashMap<>();
        for (String name : ProfilStandSiegelTest.NAMEN) {
            m.put(name, () -> ProfilStandSiegelTest.texte(name));
        }
        m.put("Server-Negativkorpus", ServerPruefstand::negativSaetze);
        m.put("Server-Positivkorpus",
                () -> ServerPositivKorpus.faelle().stream().map(ServerPositivKorpus.Fall::text).toList());
        m.put("Server-Grenzfaelle", ServerPruefstand::grenzfaelle);
        m.put("Telefon-Negativkorpus", TelefonPruefstand::negativSaetze);
        m.put("Telefon-Positivkorpus",
                () -> TelefonPositivKorpus.faelle().stream().map(TelefonPositivKorpus.Fall::text).toList());
        m.put("Telefon-Grenzfaelle", TelefonPruefstand::grenzfaelle);
        m.put("Begriffe-Negativkorpus", BegriffePruefstand::negativSaetze);
        m.put("Profil-Negativkorpus", ProfilPruefstand::negativSaetze);
        m.put("Server-Gen-Negativ", () -> ServerNegativGenerator.lauf().texte().subList(0, 20_000));
        m.put("Telefon-Gen-Negativ-Wort",
                () -> TelefonNegativGenerator.wortlauf(TelefonNegativGenerator.SEED_WORT, 20_000).texte());
        m.put("Telefon-Gen-Negativ-Kontext",
                () -> TelefonNegativGenerator.kontextlauf(TelefonNegativGenerator.SEED_KONTEXT, 20_000).texte());
        m.put("Telefon-Gen-Positiv-Kontext", () -> TelefonPositivGenerator.kontext(
                TelefonPositivGenerator.SEED_KONTEXT, 20_000).texte().stream()
                .map(TelefonPositivGenerator.Text::text).toList());
        return m;
    }

    /**
     * Die Vorhersage je Menge: Zahl der Stellen mit grossem Wort, davon mit der Form eines Namenswortes (D-8, ohne
     * Ausnahmeliste), davon mit freiem Wortanfang (nicht in einem Fund von ALT). Ist-Stand, gemessen in T-1; die
     * Mengen mit 0 sind nicht genannt.
     */
    private static final Map<String, String> VORHERSAGE = new LinkedHashMap<>();

    static {
        // Gemessen in T-1 (Stellen/Form/frei); ab Abnahme eingefroren. Alle Stellen der KV-Mengen haben einen
        // Anreden-Ausloeser (Herr, Frau, Dr., Prof.); Rollenwoerter (3) und Begruessung (2) kommen nur in wenigen
        // Mengen vor, Kollege, "von" und Signatur gar nicht. Der Referenz-Ticket-Eintrag ist die Meldezeile (V-1).
        // (mit Semikolon getrennt: Schraegstriche zwischen Zahlen waeren fuer den Ziffernketten-Waechter eine Kette)
        VORHERSAGE.put("Teil 1c", "55;25;55");
        VORHERSAGE.put("Teil 1d", "16;2;16");
        VORHERSAGE.put("Teil 1e", "89;4;89");
        VORHERSAGE.put("Teil 1f", "85;34;56");
        VORHERSAGE.put("Teil 1g", "264;207;215");
        VORHERSAGE.put("Teil 1h", "26;19;26");
        VORHERSAGE.put("Korpus", "3;2;3");
        VORHERSAGE.put("Korpus Teil 2", "4;1;4");
        VORHERSAGE.put("Generatoren", "409;318;409");
        VORHERSAGE.put("KVNR-Korpus", "1;1;1");
        VORHERSAGE.put("KVNR-ohne-Kontext-Korpus", "1;1;1");
        VORHERSAGE.put("Referenz-Ticket", "1;1;1");
        VORHERSAGE.put("Telefon-Negativkorpus", "2;2;2");
        VORHERSAGE.put("Telefon-Positivkorpus", "3;3;3");
    }

    private static String zahlen(List<Treffer> treffer) {
        long form = treffer.stream().filter(Treffer::formgerecht).count();
        long frei = treffer.stream().filter(Treffer::frei).count();
        return treffer.size() + ";" + form + ";" + frei;
    }

    @Test
    void v6_vorhersage_jeMenge_istDerGemesseneStand_undSchreibtDenRohbericht() throws IOException {
        Map<String, String> ist = new LinkedHashMap<>();
        Map<String, Integer> jeArt = new LinkedHashMap<>();
        StringBuilder bericht = new StringBuilder("Vorhersage der Zusatzfunde (Rohbericht, ohne Textinhalt)\n");
        bericht.append("Menge: Stellen;Form;frei; je Stelle: Index, Wortanfang, Art, Form, frei\n");
        for (Map.Entry<String, Supplier<List<String>>> e : mengen().entrySet()) {
            List<Treffer> treffer = vorhersage(e.getKey(), e.getValue().get());
            if (!treffer.isEmpty()) {
                ist.put(e.getKey(), zahlen(treffer));
            }
            for (Treffer t : treffer) {
                jeArt.merge(t.art(), 1, Integer::sum);
            }
            bericht.append("\n").append(e.getKey()).append(": ").append(zahlen(treffer)).append('\n');
            int grenze = Math.min(treffer.size(), 60);
            for (Treffer t : treffer.subList(0, grenze)) {
                bericht.append("  ").append(t.zeile()).append('\n');
            }
            if (treffer.size() > grenze) {
                bericht.append("  ... weitere ").append(treffer.size() - grenze).append(" Stellen\n");
            }
        }
        bericht.append("\nStellen je Art: ").append(jeArt).append('\n');
        schreibe("name-vorab-zusatzfunde.txt", bericht.toString());
        assertEquals(VORHERSAGE, ist, "Vorhersage je Menge (Stellen/Form/frei)");
        assertEquals(Map.of("ANREDE", 954, "ROLLE", 3, "GRUSS", 2), jeArt, "Stellen je Art");
    }

    /**
     * V-8: Profil A, Profil B und gemerkte Begriffe liegen in keiner Menge auf dem Wortanfang einer vorhergesagten
     * Stelle (die Zahl der freien Stellen ist mit und ohne Profil und Begriffe gleich). Ein Fund des Profils oder der
     * Begriffe auf einem Wort hinter einem Ausloeser wuerde sonst Vorrang vor NAME haben (D-11).
     */
    @Test
    void v8_profilUndBegriffe_beruehrenKeinenWortanfangEinerVorhergesagtenStelle() {
        Function<String, List<Finding>> mitB = NameStand.altMitProfilUndBegriffen(profil("profil-b.txt"),
                begriffeErkenner());
        int stellen = 0;
        for (Map.Entry<String, Supplier<List<String>>> e : mengen().entrySet()) {
            List<String> texte = e.getValue().get();
            List<Treffer> ohne = vorhersage(e.getKey(), texte);
            if (ohne.isEmpty()) {
                continue;
            }
            stellen += ohne.size();
            assertEquals(zahlen(ohne), zahlen(vorhersage(e.getKey(), texte, altMitProfilA())), e.getKey() + ": A");
            assertEquals(zahlen(ohne), zahlen(vorhersage(e.getKey(), texte, mitB)), e.getKey() + ": B und Begriffe");
        }
        assertTrue(stellen > 0);
    }

    /** V-7: Die Eingaben von {@code LaufzeitUnterLastTest} enthalten keinen Ausloeser (keine NAME-Funde moeglich). */
    @Test
    void v7_eingabenVonLaufzeitUnterLast_enthaltenKeinenAusloeser() {
        assertEquals(List.of(), NamenWaechterTest.ausloeserIn(Anfuehrungszeichen.gemischt(40_000)));
        assertEquals(List.of(), NamenWaechterTest.ausloeserIn("/a/b ".repeat(200_000)));
        assertEquals(List.of(), NamenWaechterTest.ausloeserIn(BegriffeGrenzlastEingaben.eingaben().get(7).text()));
    }

    @Test
    void v6_vorhersage_liestAusloeserUndGrossesWort_ohneTextInDerMeldung() {
        List<Treffer> t = vorhersage("Probe", List.of("Herr Beispielmann ruft an", "Herr der Ringe", "Frau 4711",
                "Melder: Anna Beispielfrau", "Melder: ArvisPro", "Herr BEISPIELMANN", "Hallo Welt"));
        assertEquals(List.of("Probe#0 wortanfang=5 art=ANREDE form=ja frei=ja",
                "Probe#3 wortanfang=8 art=ROLLE form=ja frei=ja",
                "Probe#4 wortanfang=8 art=ROLLE form=nein frei=ja",
                "Probe#5 wortanfang=5 art=ANREDE form=nein frei=ja",
                "Probe#6 wortanfang=6 art=GRUSS form=ja frei=ja"), t.stream().map(Treffer::zeile).toList());
        assertEquals("5;3;5", zahlen(t));
    }

    @Test
    void v6_vorhersage_einWortImBestandsfund_istNichtFrei() {
        String text = "Frau D:\\Daten\\Export.log";
        List<Treffer> t = vorhersage("Probe", List.of(text));
        assertEquals(1, t.size());
        assertFalse(t.get(0).frei(), "der Wortanfang liegt im Fund von ALT");
    }

    // ------------------------------------------------------------------ V-6, V-10: Quelltexte (Grep, nur Zahlen)

    /** Die Ordner, in denen die Quellen nach Ausloesern gesucht werden (relativ zum Kernmodul; fehlende entfallen). */
    private static final List<Path> QUELLORDNER = List.of(Path.of("src", "test"), Path.of("..", "skillshield-io",
            "src", "test"), Path.of("..", "skillshield-vault", "src", "test"), Path.of("..", "skillshield-ui", "src"),
            Path.of("..", "skillshield-app", "src"));

    private static boolean eigeneDatei(String name) {
        return name.startsWith("Name") || name.equals("SynthetischeNamen.java")
                || name.equals("TextScannerStandName.java");
    }

    @Test
    void v6_quelltexte_jedeStelleMitAusloeserUndGrossemWort_nurDateiUndZeile() throws IOException {
        StringBuilder bericht = new StringBuilder("Stellen in Quelltexten (Rohbericht: Datei:Zeile Art, ohne Text)\n");
        int gesamt = 0;
        for (Path ordner : QUELLORDNER) {
            if (!Files.isDirectory(ordner)) {
                continue;
            }
            List<Path> dateien;
            try (Stream<Path> s = Files.walk(ordner)) {
                dateien = s.filter(p -> Files.isRegularFile(p)).sorted().toList();
            }
            for (Path datei : dateien) {
                String name = datei.getFileName().toString();
                boolean text = name.endsWith(".java") || name.endsWith(".txt") || name.endsWith(".md");
                if (!text || eigeneDatei(name)) {
                    continue;
                }
                String inhalt = new String(Files.readAllBytes(datei), StandardCharsets.UTF_8);
                NamenWaechterTest.Normal nrm = NamenWaechterTest.normalisiere(inhalt, !name.endsWith(".md"));
                String n = nrm.text();
                for (NamenWaechterTest.Stelle s : NamenWaechterTest.ausloeserIn(n)) {
                    for (int w : NamenWaechterTest.namenStarts(n, s)) {
                        if (grossbuchstabe(n.codePointAt(w))) {
                            gesamt++;
                            bericht.append(ordner.toString().replace('\\', '/')).append(" | ")
                                    .append(ordner.relativize(datei).toString().replace('\\', '/')).append(':')
                                    .append(nrm.zeile()[w]).append(' ').append(s.art())
                                    .append(namenswortForm(n, w) ? " Form" : "").append('\n');
                        }
                    }
                }
            }
        }
        schreibe("name-vorab-quellen.txt", bericht.toString());
        assertTrue(gesamt > 0, "mindestens die Fundstellen der Anforderung");
    }

    // ------------------------------------------------------------------ V-11: Grenzlast mit ALT

    private static final int MIN_ZEICHEN = 1_000_000;

    private static <T> T begrenzt(Supplier<T> schritt) {
        return assertTimeoutPreemptively(Laufzeitvergleich.HAENGEN, schritt::get);
    }

    private static String wiederholt(String baustein) {
        return baustein.repeat((MIN_ZEICHEN + baustein.length() - 1) / baustein.length());
    }

    /** Die 14 Eingaben aus AK-30 zu je mindestens einer Million Zeichen (Name auf Text, Formeln nach Plan 1.7). */
    static Map<String, String> grenzlastEingaben() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("G01 Herr wiederholt", wiederholt("Herr "));
        m.put("G02 Herr Beispielmann wiederholt", wiederholt("Herr " + SynthetischeNamen.BEISPIELMANN + " "));
        m.put("G03 Melder wiederholt", wiederholt("Melder: "));
        m.put("G04 Melder Anna Beispielfrau LF", wiederholt("Melder: " + SynthetischeNamen.ANNA_BEISPIELFRAU + "\n"));
        // T-6: Bezeichnungen unveraendert, nur in zwei Teilen (der Waechter kennt jetzt die Umschrift als Ausloeser
        // und hielte das Kuerzel LF, einen Zeilenumbruch, fuer ein Namenswort)
        m.put("G05 Viele Gruesse" + " LF", wiederholt("Viele Gr" + (char) 0xFC + (char) 0xDF + "e\n"));
        m.put("G06 Viele Gruesse" + " LF LF", wiederholt("Viele Gr" + (char) 0xFC + (char) 0xDF + "e\n\n"));
        m.put("G07 Hallo Anna und Umbruch", wiederholt("Hallo " + SynthetischeNamen.ANNA + ",\n"));
        m.put("G08 i. A. wiederholt", wiederholt("i. A. "));
        m.put("G09 gemeldet von wiederholt", wiederholt("gemeldet von "));
        m.put("G10 Dr. wiederholt", wiederholt("Dr. "));
        m.put("G11 Herr und ein Wort", "Herr " + "X" + "y".repeat(MIN_ZEICHEN));
        m.put("G12 Melder und Grossbuchstabenwoerter", "Melder: " + wiederholt("AB "));
        m.put("G13 Herr und Leerzeichen", "Herr" + " ".repeat(MIN_ZEICHEN));
        m.put("G14 Melder Anna und Bindestriche", "Melder: " + SynthetischeNamen.ANNA + "-".repeat(MIN_ZEICHEN));
        return m;
    }

    /** Zahl der Funde je Eingabe mit {@code ALT} (gemessen in T-1; ALT kennt keine Namen). */
    private static final Map<String, Integer> GRENZLAST_FUNDE = new LinkedHashMap<>();

    static {
        for (String name : grenzlastEingaben().keySet()) {
            GRENZLAST_FUNDE.put(name, 0);
        }
    }

    static Stream<Arguments> grenzlast() {
        return grenzlastEingaben().entrySet().stream().map(e -> Arguments.of(e.getKey(), e.getValue()));
    }

    private static boolean zeitDateiBegonnen;

    /** Haengt eine Messzeile an {@code target/name-vorab-grenzlast.txt} (je Lauf neu begonnen); nur Zahlen. */
    private static synchronized void zeitNotieren(String name, long scanMs, long pseudoMs, long restoreMs, int funde,
            int laenge) {
        String zeile = name.substring(0, 3) + " scan=" + scanMs + "ms pseudonymisieren=" + pseudoMs
                + "ms rueckuebersetzen=" + restoreMs + "ms funde=" + funde + " zeichen=" + laenge + "\n";
        try {
            Path ziel = Path.of("target", "name-vorab-grenzlast.txt");
            Files.createDirectories(ziel.getParent());
            Files.writeString(ziel, zeile, StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                    zeitDateiBegonnen ? StandardOpenOption.APPEND : StandardOpenOption.TRUNCATE_EXISTING,
                    StandardOpenOption.WRITE);
            zeitDateiBegonnen = true;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void schreibe(String datei, String inhalt) throws IOException {
        Path ziel = Path.of("target", datei);
        Files.createDirectories(ziel.getParent());
        Files.writeString(ziel, inhalt, StandardCharsets.UTF_8);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("grenzlast")
    void v11_grenzlast_mitAlt_scanPseudonymisierungRueckuebersetzung_funde(String name, String text) {
        assertTrue(text.length() >= MIN_ZEICHEN, name.substring(0, 3) + ": Text zu kurz");
        long t0 = System.nanoTime();
        List<Finding> funde = begrenzt(() -> TextScannerStandName.ALT.scan(text));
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
    void v11_grenzlast_vierzehnEingaben_jedeMitDerErwartetenFundzahl() {
        assertEquals(14, grenzlastEingaben().size());
        assertEquals(grenzlastEingaben().keySet(), GRENZLAST_FUNDE.keySet());
    }

    // ------------------------------------------------------------------ Gegenproben

    @Test
    void gegenprobe_dieMessungSchlaegtAn_wennEinErwartungswertNichtStimmt() {
        Fall fall = roh("probe", "Dienst laeuft", "Dienst");
        assertTrue(abweichungen(List.of(fall), alt(), Map.of()).isEmpty(), "Standard kein Fund, FREI");
        List<String> falsch = abweichungen(List.of(fall), alt(), Map.of("probe", "NAME[0,1)0.5:x VOLL"));
        assertEquals(1, falsch.size());
        assertTrue(falsch.get(0).startsWith("probe: ist=keine FREI soll=NAME"), "Meldung nennt Ist und Soll");
    }

    @Test
    void gegenprobe_dieMessungSiehtFundeDerProdukterkenner() {
        Fall fall = roh("probe", "Mail an t.krueger" + AT + "kv-beispiel.example heute", "t.krueger");
        String ist = messe(fall, alt());
        assertTrue(ist.startsWith("EMAIL[") && ist.endsWith(" VOLL"), "E-Mail-Fund, Wert ganz abgedeckt");
    }

    @Test
    void gegenprobe_meldungenNennenKeinenTextOderWert() {
        Fall fall = roh("probe", "Melder: Anna Beispielfrau", "Anna Beispielfrau");
        List<String> meldungen = abweichungen(List.of(fall), alt(), Map.of("probe", "falsch"));
        assertEquals(1, meldungen.size());
        assertTrue(!meldungen.get(0).contains("Beispiel") && !meldungen.get(0).contains("Melder"),
                "Inhalt in der Meldung");
    }

    @Test
    void gegenprobe_lageUnterscheidetFreiTeilVoll() {
        Finding f = new Finding(NAME, "bc", 1, 3, 0.9, "x");
        assertEquals("FREI", lage(3, 5, List.of(f)));
        assertEquals("TEIL", lage(0, 2, List.of(f)));
        assertEquals("VOLL", lage(1, 3, List.of(f)));
    }

    @Test
    void gegenprobe_namensbereichWirdAusDemTicketGelesen() {
        int[] name = namensbereich(SynthetischeServer.ticket());
        assertEquals(13, name[1] - name[0], "dreizehn Zeichen");
    }
}
