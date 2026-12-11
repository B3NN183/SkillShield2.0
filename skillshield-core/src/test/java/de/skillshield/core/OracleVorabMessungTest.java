package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.recognizer.OracleStand;
import de.skillshield.core.recognizer.TextScanner;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Vorabmessung des Ist-Verhaltens vor dem Feature oracle-passwortluecke (Plan Kapitel 4, T-1; Anforderung OF-1, OF-5,
 * OF-6): Jede Beispielzeile aus AK-1 bis AK-11, AK-21 und B-1 bis B-6 laeuft ohne und mit Punkt im Ziel durch
 * {@link OracleStand#ALT} (der Scanner vor dem Feature) und durch {@code TextScanner.standard()}; beide liefern in T-1
 * dasselbe. Die Ist-Werte stehen fest in der Ressource {@code oracle/vorab-ist.txt} ({@link OracleVorabIst#IST}); sie
 * sind die Messung (Bericht {@code messung-t1.txt}). Eine Beschreibung ist die Liste der Funde als {@code P}
 * (PASSWORT), {@code H} (HOST), {@code D} (DBDIENST), {@code E} (EMAIL) oder dem Typnamen, danach {@code pw=voll}
 * (jedes Zeichen des geschuetzten Teils liegt in einem Fund), {@code pw=teil} oder {@code pw=frei}. Bei P, H und D
 * steht die Quelle des Fundes dahinter, bei E die Lage in Klammern (Beginn relativ zum Benutzer, Zeichen bis zum
 * Textende). Meldungen nennen Fall-ID und Zahl, nie den Text.
 *
 * <p>Die Werte des alten Standes sind das Ist-Verhalten; sie aendern sich nie ({@code OracleStand.ALT} ist
 * eingefroren). Ab T-2 vergleicht {@code OracleDifferenzTest} den neuen Stand mit ihnen.
 */
class OracleVorabMessungTest {

    static final String AT = SynthetischeServer.AT;
    static final String P = SynthetischeGeheimnisse.P_ORACLE;

    /** Ziel ohne Punkt (nur Host, Port und Dienst). */
    static final String ZIEL = "dbx:1521/ABRX";

    /** Ziel mit Punkt im Hostnamen. */
    static final String ZIEL_PUNKT = "dbsrv-ora01." + SynthetischeServer.DOMAENE + ":1521/" + SynthetischeServer.DIENST;

    /** Die ersten neun Optionen. */
    static final List<String> OPTIONEN = List.of("-S", "-L", "-M", "-a", "-b", "-c", "-d", "-e", "-f");

    /** Eine Messzeile: Kennung, Text und der Teil des Textes, der geschuetzt sein soll. */
    record Fall(String id, String text, String schutz) {
    }

    static String optionen(int k) {
        return String.join(" ", OPTIONEN.subList(0, k));
    }

    private static String mit(String anker, int k, String rest) {
        return anker + (k == 0 ? "" : " " + optionen(k)) + " " + rest;
    }

    /** Die Messfaelle fuer ein Ziel; {@code z} ist {@link #ZIEL} oder {@link #ZIEL_PUNKT}. */
    static List<Fall> faelle(String z) {
        List<Fall> f = new ArrayList<>();
        String konto = "scott/" + P + AT + z;
        for (int k = 0; k <= 9; k++) {
            f.add(new Fall("optionen-" + k, mit("sqlplus", k, konto), P));
        }
        for (String anker : List.of("sqlplus", "sqlldr", "expdp", "impdp", "connect", "conn")) {
            f.add(new Fall("anker-3-" + anker, mit(anker, 3, konto), P));
            f.add(new Fall("anker-0-" + anker, mit(anker, 0, konto), P));
        }
        f.add(new Fall("satz-conn-3", "Dann conn -S -L -M " + konto + " gestartet", P));
        f.add(new Fall("satz-conn-0", "Dann conn " + konto + " gestartet", P));
        f.add(new Fall("satz-connect-3", "Dann connect -S -L -M " + konto + " gestartet", P));
        f.add(new Fall("satz-sqlplus-3", "Dann sqlplus -S -L -M " + konto + " gestartet", P));
        f.add(new Fall("anfuehrung-doppelt", "sqlplus \"" + konto + "\"", P));
        f.add(new Fall("anfuehrung-einfach", "sqlplus '" + konto + "'", P));
        f.add(new Fall("anfuehrung-expdp", "expdp \"system/" + P + AT + z + "\" directory=dump_dir", P));
        f.add(new Fall("anfuehrung-3-optionen", "sqlplus -S -L -M \"" + konto + "\"", P));
        f.add(new Fall("anfuehrung-as-sysdba", "sqlplus \"" + konto + " as sysdba\"", P));
        f.add(new Fall("anfuehrung-offen", "sqlplus \"" + konto, P));
        f.add(new Fall("anfuehrung-1-option", "sqlplus -S \"" + konto + "\"", P));
        f.add(new Fall("anfuehrung-2-optionen", "sqlplus -S -L \"" + konto + "\"", P));
        f.add(new Fall("anfuehrung-nur-vorn", "sqlplus \"" + konto, P));
        f.add(new Fall("g18-passwort-in-anfuehrung", "sqlplus scott/\"" + SynthetischeGeheimnisse.P_ORACLE_MIT_AT
                + "\"" + AT + z, SynthetischeGeheimnisse.P_ORACLE_MIT_AT));
        f.add(new Fall("d9e-aussen-und-innen", "sqlplus \"scott/\"" + SynthetischeGeheimnisse.P_ORACLE_MIT_AT + "\""
                + AT + z + "\"", SynthetischeGeheimnisse.P_ORACLE_MIT_AT));
        f.add(new Fall("b1-neun-optionen", mit("sqlplus", 9, konto), P));
        f.add(new Fall("b2-option-mit-wert", "sqlplus -c wert " + konto, P));
        f.add(new Fall("b4-maskiert", "sqlplus \\\"" + konto, P));
        f.add(new Fall("b4-leerzeichen-nach-anfuehrung", "sqlplus \" " + konto, P));
        f.add(new Fall("b4-anfuehrung-nach-option-mit-leerzeichen", "sqlplus -S \" " + konto, P));
        f.add(new Fall("b4-zwei-anfuehrungszeichen", "sqlplus \"\"" + konto, P));
        f.add(new Fall("b4-anfuehrung-vor-ziffer", "sqlplus \"1" + konto, P));
        f.add(new Fall("b5-passwort-mit-leerzeichen", "sqlplus -S -L -M scott/" + P + " x" + AT + z, P));
        f.add(new Fall("p4-nur-benutzer-0", "sqlplus scott" + AT + z, "scott"));
        f.add(new Fall("p4-nur-benutzer-3", "sqlplus -S -L -M scott" + AT + z, "scott"));
        f.add(new Fall("p4-nur-benutzer-anfuehrung", "sqlplus \"scott" + AT + z + "\"", "scott"));
        f.add(new Fall("a-jdbc", "jdbc:oracle:thin:scott/" + P + AT + z, P));
        f.add(new Fall("e-ohne-benutzer", "sqlplus -S -L -M /" + P + AT + z, P));
        f.add(new Fall("e-ohne-passwort", "sqlplus -S -L -M scott/" + AT + z, P));
        return f;
    }

    /** Eingaben ohne Ziel (AK-21): kein Fund und keine Ausnahme. */
    static List<Fall> randfaelle() {
        List<Fall> f = new ArrayList<>();
        f.add(new Fall("leer", "", ""));
        f.add(new Fall("nur-anker", "sqlplus", ""));
        f.add(new Fall("optionen-am-ende", "sqlplus -S -L -M", ""));
        f.add(new Fall("benutzer-am-ende", "sqlplus -S -L -M scott/", ""));
        f.add(new Fall("nur-anfuehrung", "sqlplus \"", ""));
        f.add(new Fall("zehntausend-optionen", "sqlplus " + "-S ".repeat(10_000) + "scott/", ""));
        return f;
    }

    /**
     * Die Kurzform eines Fundes; bei EMAIL steht die Lage in Klammern: Beginn relativ zum ersten Zeichen des
     * Benutzers ({@code scott} oder {@code system}, sonst Textanfang) und die Zahl der Zeichen hinter dem Fund bis
     * zum Textende (OF-5: ein negativer Beginn schliesst ein Zeichen vor dem Benutzer ein).
     */
    private static String kurz(Finding f, String text) {
        switch (f.type().name()) {
            case "PASSWORT":
                return "P:" + f.source();
            case "HOST":
                return "H:" + f.source();
            case "DBDIENST":
                return "D:" + f.source();
            case "EMAIL":
                int benutzer = Math.max(0, Math.max(text.indexOf("scott"), text.indexOf("system")));
                return "E(" + (f.start() - benutzer) + "," + (text.length() - f.end()) + ")";
            default:
                return f.type().name();
        }
    }

    /** Die Zahl der Zeichen von {@code schutz} (erstes Vorkommen), die in einem Fund liegen. */
    static int gedeckteZeichen(List<Finding> funde, String text, String schutz) {
        int von = text.indexOf(schutz);
        int innen = 0;
        for (int i = von; i < von + schutz.length(); i++) {
            for (Finding f : funde) {
                if (f.start() <= i && i < f.end()) {
                    innen++;
                    break;
                }
            }
        }
        return innen;
    }

    /** Die Beschreibung der Funde einer Zeile (Klassenbeschreibung). */
    static String beschreibe(List<Finding> funde, String text, String schutz) {
        StringBuilder sb = new StringBuilder();
        for (Finding f : funde) {
            if (sb.length() > 0) {
                sb.append('+');
            }
            sb.append(kurz(f, text));
        }
        if (sb.length() == 0) {
            sb.append('-');
        }
        int von = schutz.isEmpty() ? -1 : text.indexOf(schutz);
        if (von >= 0) {
            int innen = 0;
            for (int i = von; i < von + schutz.length(); i++) {
                for (Finding f : funde) {
                    if (f.start() <= i && i < f.end()) {
                        innen++;
                        break;
                    }
                }
            }
            sb.append(" pw=").append(innen == schutz.length() ? "voll" : innen == 0 ? "frei" : "teil");
        }
        return sb.toString();
    }

    /** Alle Messwerte in der Reihenfolge der Faelle: Schluessel {@code ohne:<id>} und {@code punkt:<id>}. */
    static Map<String, String> messe(java.util.function.Function<String, List<Finding>> scan) {
        Map<String, String> m = new LinkedHashMap<>();
        for (Fall f : faelle(ZIEL)) {
            m.put("ohne:" + f.id(), beschreibe(scan.apply(f.text()), f.text(), f.schutz()));
        }
        for (Fall f : faelle(ZIEL_PUNKT)) {
            m.put("punkt:" + f.id(), beschreibe(scan.apply(f.text()), f.text(), f.schutz()));
        }
        for (Fall f : randfaelle()) {
            m.put("rand:" + f.id(), beschreibe(scan.apply(f.text()), f.text(), f.schutz()));
        }
        return m;
    }

    @Test
    void istWerte_alt_stehenFest_undStandardSchuetztMindestensSoViel() throws IOException {
        Map<String, String> alt = messe(OracleStand.ALT::scan);
        Map<String, String> neu = messe(TextScanner.standard()::scan);
        StringBuilder sb = new StringBuilder();
        alt.forEach((k, v) -> sb.append(k).append(" = ").append(v).append('\n'));
        Path ziel = Path.of("target", "oracle-vorab.txt");
        Files.createDirectories(ziel.getParent());
        Files.writeString(ziel, sb.toString(), StandardCharsets.UTF_8);
        // Umgestellt durch oracle-passwortluecke T-2: alt assertEquals(alt, neu) (T-1: beide gleich); neu: der neue
        // Stand schuetzt ueberall, wo der alte das Passwort ganz schuetzte, ebenfalls ganz, und unterscheidet sich
        // sonst nur in den Faellen mit Anker und drei Optionen oder Anfuehrung (siehe OracleDifferenzTest).
        assertEquals(alt.keySet(), neu.keySet(), "Schluessel alt und neu");
        List<String> geschwaecht = new ArrayList<>();
        alt.forEach((k, v) -> {
            if (v.endsWith("pw=voll") && !neu.get(k).endsWith("pw=voll")) {
                geschwaecht.add(k);
            }
        });
        assertEquals(List.of(), geschwaecht, "Fall-IDs, die neu weniger schuetzen als alt");
        // genauer (Durchlauf 2): neu deckt nie weniger Zeichen des geschuetzten Teils als alt, auch bei "teil"
        List<String> weniger = new ArrayList<>();
        List<Fall> alleFaelle = new ArrayList<>(faelle(ZIEL));
        alleFaelle.addAll(faelle(ZIEL_PUNKT));
        alleFaelle.addAll(randfaelle());
        for (Fall f : alleFaelle) {
            if (!f.schutz().isEmpty() && f.text().contains(f.schutz())
                    && gedeckteZeichen(TextScanner.standard().scan(f.text()), f.text(), f.schutz())
                    < gedeckteZeichen(OracleStand.ALT.scan(f.text()), f.text(), f.schutz())) {
                weniger.add(f.id());
            }
        }
        assertEquals(List.of(), weniger, "Fall-IDs, in denen neu weniger Zeichen deckt als alt");
        assertEquals(OracleVorabIst.IST.keySet(), alt.keySet(), "Schluessel");
        List<String> abweichend = new ArrayList<>();
        alt.forEach((k, v) -> {
            if (!v.equals(OracleVorabIst.IST.get(k))) {
                abweichend.add(k);
            }
        });
        assertEquals(List.of(), abweichend, "Fall-IDs mit abweichendem Ist-Wert");
    }

    @Test
    void passwortOderZiel_inKeinemFallMitMehrAlsZweiOptionenOderAnfuehrung_gefunden_ausserMitPunkt() {
        // Messaussage zu V-1: ohne Punkt im Ziel entsteht in diesen Faellen kein Fund ueber dem Passwort.
        for (Fall f : faelle(ZIEL)) {
            if (OracleStand.betroffen(f.text()) && f.text().contains(P)) {
                String b = beschreibe(OracleStand.ALT.scan(f.text()), f.text(), f.schutz());
                assertFalse(b.contains("P:"), f.id() + ": PASSWORT-Fund heute");
            }
        }
    }

    @Test
    void v1_ohnePunktImZiel_mitAnfuehrungOderDreiOptionen_gibtEsHeuteGarKeinenFund() {
        for (String id : List.of("anfuehrung-doppelt", "anfuehrung-einfach", "anfuehrung-expdp",
                "anfuehrung-3-optionen", "anfuehrung-as-sysdba", "anfuehrung-offen", "optionen-3", "optionen-8",
                "anker-3-conn", "d9e-aussen-und-innen")) {
            assertEquals("- pw=frei", OracleVorabIst.IST.get("ohne:" + id), id);
        }
    }

    @Test
    void v2_mitPunktImZiel_deckt_derEmailFund_dieZeichenfolge_beiDreiBisNeunOptionenUndAnfuehrung() {
        for (int k = 3; k <= 9; k++) {
            assertEquals("E(0,13) pw=voll", OracleVorabIst.IST.get("punkt:optionen-" + k), "k=" + k);
        }
        assertEquals("E(0,13) pw=voll", OracleVorabIst.IST.get("punkt:anker-3-conn"));
    }

    @Test
    void of5_derEmailFundBeginntAmBenutzer_nieAmAnfuehrungszeichen() {
        // Beginn 0 = erstes Zeichen des Benutzers; 14 Zeichen hinter dem Fund = Port, Dienst und das Zeichen danach
        assertEquals("E(0,14) pw=voll", OracleVorabIst.IST.get("punkt:anfuehrung-doppelt"));
        assertEquals("E(0,14) pw=voll", OracleVorabIst.IST.get("punkt:anfuehrung-einfach"));
        assertEquals("E(0,13) pw=voll", OracleVorabIst.IST.get("punkt:anfuehrung-offen"));
    }

    @Test
    void randfaelle_keinFundKeineAusnahme() {
        for (Fall f : randfaelle()) {
            assertTrue(OracleStand.ALT.scan(f.text()).isEmpty(), f.id());
            assertTrue(TextScanner.standard().scan(f.text()).isEmpty(), f.id());
        }
    }

    @Test
    void betroffen_erkenntDieFormen() {
        assertTrue(OracleStand.betroffen("sqlplus -S -L -M scott/x"));
        assertTrue(OracleStand.betroffen("SQLPLUS \"scott/x"));
        assertTrue(OracleStand.betroffen("conn 'scott/x"));
        assertTrue(OracleStand.betroffen("a -b\nsqlplus -a -b -c"));
        assertFalse(OracleStand.betroffen("sqlplus -S -L scott/x"));
        assertFalse(OracleStand.betroffen("sqlplus scott/x"));
        assertFalse(OracleStand.betroffen("sqlplus \" scott/x"));
        assertFalse(OracleStand.betroffen("sqlplus \"1scott"));
        assertFalse(OracleStand.betroffen("mysqlplus -S -L -M x"));
        assertFalse(OracleStand.betroffen("connection -S -L -M x"));
        assertFalse(OracleStand.betroffen(""));
        assertFalse(OracleStand.betroffen("sqlplus"));
    }
}
