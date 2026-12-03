package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import de.skillshield.core.model.Finding;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.TextScannerStandServer;
import de.skillshield.core.recognizer.server.ServerRecognizer;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Bekannte Grenzen der FQDN-Regel (Plan server-hosts-erkennung, T-4; Anforderung G-1 bis G-4, G-12, G-13a; Plan
 * Kapitel 10; G-13a: Bindestrich direkt hinter dem Suffix, {@code app01.kvbsp.local-} und
 * {@code app01.kvbsp.local-Dienst} sind kein Fund, abschliessende Punkte werden abgezogen, steht danach direkt ein
 * Buchstabe ({@code app01.kvbsp.local...x}), ist es kein Fund):
 * je Grenze ein Test {@code bekannteGrenze...}. Die Tests halten das heutige Verhalten fest, damit eine spaetere
 * Aenderung auffaellt; sie sind keine Zusage, dass die Grenze bestehen bleibt. G-5 steht in {@code ServerProfilTest}
 * (Profil-Fund und FQDN), G-3 mit Profil B ebenfalls dort, G-11 in {@code BeschriftungenTest} (ui). Alle Namen sind
 * erfunden.
 */
class FqdnGrenzenTest {

    private static final ServerRecognizer ERKENNER = new ServerRecognizer();
    private static final Function<String, List<Finding>> STANDARD = TextScanner.standard()::scan;
    private static final String AT = SynthetischeServer.AT;
    private static final String BS = "\\";

    private static List<String> werte(String text) {
        List<String> liste = new ArrayList<>();
        for (Finding f : ERKENNER.detect(text)) {
            liste.add(f.originalValue());
        }
        return liste;
    }

    private static String ersetzt(String text) {
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, STANDARD.apply(text));
        return p.text();
    }

    /**
     * G-1: Ein Server in URL, UNC-Pfad, Pfad und E-Mail-Adresse liegt im Bestandsfund und hat dort keinen eigenen
     * Platzhalter. Der Erkenner liefert den Kandidaten (hinter {@code /}, {@code \} oder {@code :} sieht er eine
     * Kette), der Scan legt ihn nach der Lueckenregel in die Luecken: der Bestandsfund bleibt unveraendert, der
     * Kandidat entfaellt. Mit einem {@code @} davor (E-Mail) liefert der Erkenner nichts.
     */
    @Test
    void bekannteGrenze_g1_serverInUrlUncPfadUndEmail_keinEigenerPlatzhalter() {
        List<String> texte = List.of("https://wiki.kvbsp.local/display/IT",
                BS + BS + "srv-fs02.kvbsp.local" + BS + "Abrechnung",
                "D:" + BS + "Daten" + BS + "srv.kvbsp.local" + BS + "x", "t.krueger" + AT + "srv.kvbsp.local",
                "srv.kvbsp.local:/export");
        List<String> erwartet = List.of("[[URL_1]]", "[[PFAD_1]]", "[[PFAD_1]]", "[[EMAIL_1]]", "[[PFAD_1]]");
        for (int i = 0; i < texte.size(); i++) {
            String text = texte.get(i);
            assertEquals(TextScannerStandServer.ALT.scan(text), STANDARD.apply(text), "Bestandsfund, Text " + i);
            assertEquals(List.of(), ServerPruefstand.serverFunde(STANDARD.apply(text)), "kein HOST, Text " + i);
            assertEquals(erwartet.get(i), ersetzt(text), "Platzhalter, Text " + i);
        }
        assertEquals(List.of("wiki.kvbsp.local"), werte(texte.get(0)), "Kandidat des Erkenners hinter //");
        assertEquals(List.of(), werte(texte.get(3)), "hinter @ kein Kandidat");
    }

    /** G-2: Namen mit zwei Labels sind im freien Text kein Fund (Dateinamen wie appsettings.local). */
    @Test
    void bekannteGrenze_g2_zweiLabelNamenImFreienTextKeinFund() {
        for (String name : List.of("srv01.local", "fileserver.lan", "appsettings.local", "srv01.lan", "config.local")) {
            assertEquals(List.of(), ServerPruefstand.serverFunde(STANDARD.apply("Der Rechner " + name + " ist aus.")));
        }
        assertEquals(List.of("srv01.kvbsp.local"), werte("Der Rechner srv01.kvbsp.local ist aus."));
    }

    /**
     * G-3: Weitere interne Suffixe ({@code kvbsp.de}, eine selbst gewaehlte Endung) werden nicht erkannt; die Liste
     * ist im Code fest. (Mit Profil B wird {@code srv-app07.kvbsp.de} nur bis zum Punkt ersetzt: {@code
     * ServerProfilTest}.)
     */
    @Test
    void bekannteGrenze_g3_weitereSuffixeWerdenNichtErkannt() {
        for (String name : List.of("srv-app07.kvbsp.de", "srv01.kvbsp.home", "srv01.kvbsp.domain", "srv01.kvbsp.ad",
                "srv01.kvbsp.localdomain", "srv01.kvbsp.private", "srv01.kvbsp.example")) {
            assertEquals(List.of(), ServerPruefstand.serverFunde(STANDARD.apply("Der Rechner " + name + " ist aus.")),
                    "Suffix ausserhalb der Liste");
        }
    }

    /**
     * G-4 (FQDN-Teil): Ein Kurzname ohne Suffix ist ohne Profil kein Fund; ein Kontextwort aendert daran nichts
     * (D-5).
     */
    @Test
    void bekannteGrenze_g4_kurznameOhneSuffixOhneProfilKeinFund() {
        for (String text : List.of("Der Dienst laeuft auf SRV-APP07 und dbsrv-ora01.", "Server: dbsrv-ora01",
                "Host dbsrv-ora01 antwortet nicht", "Rechner SRV-APP07 neu gestartet")) {
            assertEquals(List.of(), ServerPruefstand.serverFunde(STANDARD.apply(text)));
        }
    }

    /**
     * G-13a: Ein Bindestrich direkt hinter dem Suffix ({@code app01.kvbsp.local-}, {@code der
     * app01.kvbsp.local-Dienst}) ist kein Fund: das letzte Label ist {@code local-} oder {@code local-Dienst}, kein
     * internes Suffix. Abschliessende Punkte werden dagegen abgezogen.
     */
    @Test
    void bekannteGrenze_g13a_bindestrichDirektHinterDemSuffixKeinFund() {
        for (String text : List.of("der app01.kvbsp.local-Dienst laeuft", "der Rechner app01.kvbsp.local- laeuft",
                "app01.kvbsp.local-")) {
            assertEquals(List.of(), werte(text));
            assertEquals(List.of(), ServerPruefstand.serverFunde(STANDARD.apply(text)));
        }
        assertEquals(List.of("app01.kvbsp.local"), werte("der Rechner app01.kvbsp.local... laeuft"));
        // Auslassung direkt vor einem Buchstaben: die Kette hat leere Labels, kein Fund (Nachtrag T-4 Punkt 6)
        for (String text : List.of("der Rechner app01.kvbsp.local...x laeuft", "app01.kvbsp.local...x")) {
            assertEquals(List.of(), werte(text));
            assertEquals(List.of(), ServerPruefstand.serverFunde(STANDARD.apply(text)));
        }
    }

    /**
     * G-12: Im Fund steht nur ASCII; ein Name mit Umlaut oder anderem Nicht-ASCII-Zeichen ist kein Fund und kein
     * Teilfund.
     */
    @Test
    void bekannteGrenze_g12_nurAscii_nameMitNichtAsciiZeichenKeinFundKeinTeilfund() {
        String ue = String.valueOf((char) 0xFC);
        String sz = String.valueOf((char) 0xDF);
        String ae = String.valueOf((char) 0xE4);
        String kyrillischA = String.valueOf((char) 0x430);
        for (String name : List.of("b" + ue + "ro.kvbsp.local", "app" + ue + "01.kvbsp.local",
                "stra" + sz + "e.kvbsp.local", "app01.kvbsp.l" + ae + "n", "app01." + ue + "kvbsp.local",
                kyrillischA + "pp01.kvbsp.local", "app01.kvbsp.local" + ue)) {
            assertEquals(List.of(), werte("Der Rechner " + name + " ist aus."));
            assertEquals(List.of(), werte(name));
        }
        // ein reiner ASCII-Name hinter einem Leerzeichen bleibt ein Fund
        assertEquals(List.of("app01.kvbsp.local"), werte("B" + ue + "ro app01.kvbsp.local"));
    }
}
