package de.skillshield.core;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import java.util.ArrayList;
import java.util.List;

/**
 * Positivkorpus des Features profil-grundlage (Plan Kapitel 7.2, T-2; Anforderung AK-43): synthetische Faelle mit
 * Fall-ID, Profilausschnitt, Text, markiertem erwartetem Bereich, Typ, Quelle und Stufe. Sie decken jede Art
 * ({@code wort}, {@code praefix}, {@code muster}), jede Option ({@code stufe}, {@code kontext},
 * {@code schreibweise}, {@code ausser}) und Optionskombinationen sowie die Randfaelle aus AK-23 bis AK-33 ab; auch
 * Faelle ohne erwarteten Fund (Grenzen) stehen hier.
 *
 * <p>Schreibweise der Faelle: Im Text markiert {@code <<} bis {@code >>} den erwarteten Bereich eines Funds (die
 * Markierungen sind nicht Teil des Texts); die {@link E}-Angaben zum Fall stehen in der Reihenfolge der Markierungen.
 * {@code {ue}}, {@code {ae}}, {@code {oe}}, {@code {OE}}, {@code {ss}}, {@code {lq}}, {@code {rq}}, {@code {emoji}}
 * und {@code {acc}} stehen fuer Zeichen ausserhalb von ASCII (der Quelltext bleibt ASCII). Kategorien: {@code WORT},
 * {@code PRAEFIX}, {@code OPTION} (ab T-4 aktiv) und {@code MUSTER} (ab T-5 aktiv).
 *
 * <p>Verglichen werden nur Profil-Funde (Quelle {@code profil-...}): Typ, Bereich, Originalwert, Quelle und
 * Konfidenz (Stufe sicher 0,95, wahrscheinlich 0,80, fraglich 0,50). Die Faelle enthalten keinen eingebauten Fund
 * (kein Pfad, keine URL, keine Adresse), damit der Profil-Scanner und der reine Profil-Erkenner dasselbe liefern.
 * Meldungen nennen nur die Fall-ID. Ab Abnahme von T-2 ist die Klasse eingefroren (Plan, Kapitel 6.3).
 */
final class ProfilPositivKorpus {

    static final String WORT = "WORT";
    static final String PRAEFIX = "PRAEFIX";
    static final String OPTION = "OPTION";
    static final String MUSTER = "MUSTER";

    /** Die vier Kategorien in fester Reihenfolge. */
    static final List<String> KATEGORIEN = List.of(WORT, PRAEFIX, OPTION, MUSTER);

    /** Erwartung zu einer Markierung: Typ, Art (Quelle {@code profil-<art>}) und Stufe. */
    record E(String typ, String art, String stufe) {

        @Override
        public String toString() {
            return "E";
        }
    }

    /**
     * Ein Fall.
     *
     * @param id        Fall-ID (Kategorie und laufende Nummer), die einzige Angabe in Testmeldungen
     * @param kategorie eine der {@link #KATEGORIEN}
     * @param profil    die Profildatei (Text, LF), enthaelt Profilwoerter und steht nie in einer Meldung
     * @param text      der Text ohne Markierungen
     * @param funde     die erwarteten Profil-Funde, aufsteigend, ueberlappungsfrei
     */
    record Fall(String id, String kategorie, String profil, String text, List<Finding> funde) {

        /** Nur die ID, nie Profil oder Text. */
        @Override
        public String toString() {
            return "Fall[" + id + "]";
        }
    }

    private static final String KOPF = "profil-version = 1\nprofil-name = Test-KV\n";
    private static final List<Fall> FAELLE = baue();

    private ProfilPositivKorpus() {
    }

    /** Alle Faelle in fester Reihenfolge (unveraenderlich). */
    static List<Fall> faelle() {
        return FAELLE;
    }

    // ------------------------------------------------------------------ Baustein

    /** Ersetzt die Platzhalter durch Zeichen ausserhalb von ASCII. */
    static String u(String s) {
        return s.replace("{ue}", String.valueOf((char) 0xFC)).replace("{ae}", String.valueOf((char) 0xE4))
                .replace("{oe}", String.valueOf((char) 0xF6)).replace("{OE}", String.valueOf((char) 0xD6))
                .replace("{ss}", String.valueOf((char) 0xDF)).replace("{lq}", String.valueOf((char) 0x201E))
                .replace("{rq}", String.valueOf((char) 0x201C))
                .replace("{emoji}", new String(Character.toChars(0x1F600)))
                .replace("{acc}", String.valueOf((char) 0x301));
    }

    private static E w(String typ, String stufe) {
        return new E(typ, "wort", stufe);
    }

    private static E p(String typ, String stufe) {
        return new E(typ, "praefix", stufe);
    }

    private static E m(String typ, String stufe) {
        return new E(typ, "muster", stufe);
    }

    private static String sec(String typ, String... zeilen) {
        return "[" + typ + "]\n" + String.join("\n", zeilen) + "\n";
    }

    private static String mit(String... abschnitte) {
        return KOPF + String.join("", abschnitte);
    }

    private static Fall fall(String id, String kategorie, String profil, String markiert, E... erwartet) {
        String markiertU = u(markiert);
        StringBuilder text = new StringBuilder();
        List<int[]> bereiche = new ArrayList<>();
        int pos = 0;
        while (true) {
            int auf = markiertU.indexOf("<<", pos);
            if (auf < 0) {
                text.append(markiertU, pos, markiertU.length());
                break;
            }
            int zu = markiertU.indexOf(">>", auf);
            if (zu < 0) {
                throw new IllegalStateException("Markierung ohne Ende: " + id);
            }
            text.append(markiertU, pos, auf);
            int start = text.length();
            text.append(markiertU, auf + 2, zu);
            bereiche.add(new int[] {start, text.length()});
            pos = zu + 2;
        }
        if (bereiche.size() != erwartet.length) {
            throw new IllegalStateException("Zahl der Markierungen und Erwartungen verschieden: " + id);
        }
        List<Finding> funde = new ArrayList<>();
        for (int i = 0; i < erwartet.length; i++) {
            int[] b = bereiche.get(i);
            funde.add(new Finding(new FindingType(erwartet[i].typ()), text.substring(b[0], b[1]), b[0], b[1],
                    ProfilPruefstand.Referenz.konfidenz(erwartet[i].stufe()),
                    ProfilPruefstand.QUELLE_PRAEFIX + erwartet[i].art()));
        }
        return new Fall(id, kategorie, u(profil), text.toString(), List.copyOf(funde));
    }

    private static List<Fall> baue() {
        String pa = ProfilPruefstand.text("profil-a.txt");
        String pb = ProfilPruefstand.text("profil-b.txt");
        String a127 = "a".repeat(127);
        String a128 = "a".repeat(128);
        List<Fall> f = new ArrayList<>();

        // ---- WORT (AK-23, AK-24)
        f.add(fall("WORT-01", WORT, pa,
                "Seit dem Update auf Version 4.2 von <<ArvisPro>> kann der Export nicht mehr geschrieben werden.",
                w("PROGRAMM", "sicher")));
        f.add(fall("WORT-02", WORT, pa, "<<ArvisPro>> startet, danach beendet sich <<ArvisPro>>.",
                w("PROGRAMM", "sicher"), w("PROGRAMM", "sicher")));
        f.add(fall("WORT-03", WORT, pa, "Der Dienst (<<ArvisPro>>) l{ae}uft.", w("PROGRAMM", "sicher")));
        f.add(fall("WORT-04", WORT, pa, "Das Modul {lq}<<ArvisPro>>{rq} wurde aktualisiert.",
                w("PROGRAMM", "sicher")));
        f.add(fall("WORT-05", WORT, pa, "Neu: <<ArvisPro>>.", w("PROGRAMM", "sicher")));
        f.add(fall("WORT-06", WORT, pa, "Dienste: <<ArvisPro>>, Batch und Export.", w("PROGRAMM", "sicher")));
        f.add(fall("WORT-07", WORT, pa, "Starte <<ArvisPro>>- und danach den Export.", w("PROGRAMM", "sicher")));
        f.add(fall("WORT-08", WORT, pa, "Datei <<ArvisPro>>.exe fehlt.", w("PROGRAMM", "sicher")));
        f.add(fall("WORT-09", WORT, pa, "Siehe <<ArvisPro>>/logs im Wiki.", w("PROGRAMM", "sicher")));
        f.add(fall("WORT-10", WORT, pa, "<<ArvisPro>> ist gestartet.", w("PROGRAMM", "sicher")));
        f.add(fall("WORT-11", WORT, pa, "Gestartet wurde <<ArvisPro>>", w("PROGRAMM", "sicher")));
        f.add(fall("WORT-12", WORT, pa, "Fehler in {emoji}<<ArvisPro>>{emoji} gemeldet.",
                w("PROGRAMM", "sicher")));
        f.add(fall("WORT-13", WORT, pa, "Zeile eins\n<<ArvisPro>>\tZeile zwei", w("PROGRAMM", "sicher")));
        f.add(fall("WORT-14", WORT, pa, "ArvisPros und MyArvisPro und ArvisPro2 und ArvisPro_x."));
        f.add(fall("WORT-15", WORT, pa, "ArvisPro-Server, arvispro, ARVISPRO, ArvisPr und Arvis."));
        f.add(fall("WORT-16", WORT, pa, "Arvis Pro ist ein anderes Wort."));
        f.add(fall("WORT-17", WORT, pa, "Das Wort ArvisPro{acc} hat einen Akzent."));
        f.add(fall("WORT-18", WORT, mit(sec("TEST", "wort = Abc")), "<<Abc>> und Ab und Abcd.",
                w("TEST", "wahrscheinlich")));
        f.add(fall("WORT-19", WORT, mit(sec("TEST", "stufe = fraglich", "wort = " + a128)),
                "x <<" + a128 + ">> y", w("TEST", "fraglich")));
        f.add(fall("WORT-20", WORT, mit(sec("TEST", "stufe = fraglich", "wort = " + a128)),
                "x " + a128 + "a y"));
        f.add(fall("WORT-21", WORT, mit(sec("TEST", "stufe = sicher", "wort = Gr{oe}{ss}enordnung")),
                "Die <<Gr{oe}{ss}enordnung>> stimmt, Gr{oe}{ss}enordnungen nicht.", w("TEST", "sicher")));
        f.add(fall("WORT-22", WORT, mit(sec("PROGRAMM", "stufe = sicher", "wort = ArvisPro"),
                sec("WERKZEUG", "stufe = fraglich", "wort = Toolbox")), "<<ArvisPro>> und <<Toolbox>>.",
                w("PROGRAMM", "sicher"), w("WERKZEUG", "fraglich")));
        f.add(fall("WORT-23", WORT, mit(sec("TEST", "wort = Alpha", "wort = Beta")),
                "<<Alpha>> <<Beta>> Gamma.", w("TEST", "wahrscheinlich"), w("TEST", "wahrscheinlich")));
        f.add(fall("WORT-24", WORT, pa, ""));
        f.add(fall("WORT-25", WORT, pa, "  \t\n  \n"));
        f.add(fall("WORT-26", WORT, pa, "-- --- -"));

        // ---- PRAEFIX (AK-25)
        String konto = mit(sec("KONTO", "stufe = sicher", "praefix = svc_"));
        f.add(fall("PRAEFIX-01", PRAEFIX, konto, "Der Dienst <<svc_abr_export>> l{ae}uft unter Windows.",
                p("KONTO", "sicher")));
        f.add(fall("PRAEFIX-02", PRAEFIX, konto, "Konto <<svc_x>> ist gesperrt.", p("KONTO", "sicher")));
        f.add(fall("PRAEFIX-03", PRAEFIX, konto, "Das Praefix svc_ allein ist kein Konto."));
        f.add(fall("PRAEFIX-04", PRAEFIX, konto, "xsvc_a und SVC_a und svc und svc-a sind keine Konten."));
        f.add(fall("PRAEFIX-05", PRAEFIX, konto, "(<<svc_backup>>), <<svc_sql>>; <<svc_web>>.",
                p("KONTO", "sicher"), p("KONTO", "sicher"), p("KONTO", "sicher")));
        f.add(fall("PRAEFIX-06", PRAEFIX, konto, "Konto <<svc_x>>- ist gemeint.", p("KONTO", "sicher")));
        f.add(fall("PRAEFIX-07", PRAEFIX, mit(sec("TEST", "praefix = ab")),
                "<<abc>> und <<aber>> nicht ab.", p("TEST", "wahrscheinlich"), p("TEST", "wahrscheinlich")));
        String aa = mit(sec("TEST", "praefix = aa"));
        f.add(fall("PRAEFIX-08", PRAEFIX, aa, "x <<aa" + "b".repeat(254) + ">> y", p("TEST", "wahrscheinlich")));
        f.add(fall("PRAEFIX-09", PRAEFIX, aa, "x aa" + "b".repeat(255) + " y"));
        f.add(fall("PRAEFIX-10", PRAEFIX, mit(sec("KONTO", "stufe = sicher", "praefix = svc_"),
                sec("GRUPPE", "stufe = sicher", "praefix = GG-")),
                "Konto <<svc_x>> in Gruppe <<GG-ABR-Export-Lesen>>.", p("KONTO", "sicher"), p("GRUPPE", "sicher")));
        f.add(fall("PRAEFIX-11", PRAEFIX, mit(sec("TEST", "wort = svc_abc", "praefix = svc_")),
                "<<svc_abc>> und <<svc_abd>>.", w("TEST", "wahrscheinlich"), p("TEST", "wahrscheinlich")));
        f.add(fall("PRAEFIX-12", PRAEFIX, mit(sec("GRUPPE", "stufe = sicher", "praefix = GG-")),
                "<<GG-Lesen>> und GG- und GG.", p("GRUPPE", "sicher")));
        f.add(fall("PRAEFIX-13", PRAEFIX, mit(sec("AAA", "stufe = wahrscheinlich", "praefix = Foo-"),
                sec("BBB", "stufe = sicher", "wort = Foo-Bar")), "<<Foo-Bar>>.", w("BBB", "sicher")));
        // Gleichstand gleicher Stufe: der Typname bestimmt (alphabetisch zuerst), unabhaengig von der Reihenfolge
        f.add(fall("PRAEFIX-14", PRAEFIX, mit(sec("AAA", "stufe = sicher", "praefix = Foo"),
                sec("BBB", "stufe = sicher", "wort = Fooa")), "<<Fooa>> und Foo.", p("AAA", "sicher")));
        f.add(fall("PRAEFIX-15", PRAEFIX, mit(sec("BBB", "stufe = sicher", "wort = Fooa"),
                sec("AAA", "stufe = sicher", "praefix = Foo")), "<<Fooa>> und Foo.", p("AAA", "sicher")));

        // ---- OPTION: stufe (AK-27)
        f.add(fall("OPTION-01", OPTION, mit(sec("TEST", "stufe = sicher", "wort = Beta")), "<<Beta>>",
                w("TEST", "sicher")));
        f.add(fall("OPTION-02", OPTION, mit(sec("TEST", "stufe = wahrscheinlich", "wort = Beta")), "<<Beta>>",
                w("TEST", "wahrscheinlich")));
        f.add(fall("OPTION-03", OPTION, mit(sec("TEST", "stufe = fraglich", "wort = Beta")), "<<Beta>>",
                w("TEST", "fraglich")));
        f.add(fall("OPTION-04", OPTION, mit(sec("TEST", "wort = Beta")), "<<Beta>>", w("TEST", "wahrscheinlich")));

        // ---- OPTION: kontext (AK-28)
        String schema = mit(sec("SCHEMA", "kontext = Schema", "wort = ABR_STAGE"));
        f.add(fall("OPTION-05", OPTION, schema, "Schema <<ABR_STAGE>>", w("SCHEMA", "wahrscheinlich")));
        f.add(fall("OPTION-06", OPTION, schema, "Schema: <<ABR_STAGE>>", w("SCHEMA", "wahrscheinlich")));
        f.add(fall("OPTION-07", OPTION, schema, "schema=<<ABR_STAGE>>", w("SCHEMA", "wahrscheinlich")));
        f.add(fall("OPTION-08", OPTION, schema, "Schema\t<<ABR_STAGE>>", w("SCHEMA", "wahrscheinlich")));
        f.add(fall("OPTION-09", OPTION, schema, "Schema" + " ".repeat(8) + "<<ABR_STAGE>>",
                w("SCHEMA", "wahrscheinlich")));
        f.add(fall("OPTION-10", OPTION, schema, "ABR_STAGE"));
        f.add(fall("OPTION-11", OPTION, schema, "Datenbankschema ABR_STAGE"));
        f.add(fall("OPTION-12", OPTION, schema, "Schema, ABR_STAGE"));
        f.add(fall("OPTION-13", OPTION, schema, "Schema \"ABR_STAGE\""));
        f.add(fall("OPTION-14", OPTION, schema, "Schema\nABR_STAGE"));
        f.add(fall("OPTION-15", OPTION, schema, "Schema" + " ".repeat(9) + "ABR_STAGE"));
        f.add(fall("OPTION-16", OPTION, schema, "Schemas ABR_STAGE"));
        f.add(fall("OPTION-17", OPTION, schema, "Schema <<ABR_STAGE>> und danach ABR_STAGE",
                w("SCHEMA", "wahrscheinlich")));
        f.add(fall("OPTION-18", OPTION, mit(sec("TABELLE", "kontext = Tabelle, View", "wort = Q_ONE")),
                "Tabelle <<Q_ONE>> und View <<Q_ONE>>, aber Q_ONE allein nicht.",
                w("TABELLE", "wahrscheinlich"), w("TABELLE", "wahrscheinlich")));
        f.add(fall("OPTION-19", OPTION, schema, "SCHEMA: <<ABR_STAGE>>", w("SCHEMA", "wahrscheinlich")));

        // ---- OPTION: schreibweise (AK-29)
        f.add(fall("OPTION-20", OPTION, mit(sec("HOST", "schreibweise = egal", "praefix = srv-")),
                "<<srv-a>> <<SRV-APP07>> <<Srv-A>> und xsrv-a.", p("HOST", "wahrscheinlich"),
                p("HOST", "wahrscheinlich"), p("HOST", "wahrscheinlich")));
        f.add(fall("OPTION-21", OPTION, mit(sec("GRUPPE", "praefix = GG-")),
                "<<GG-ABR-Export-Lesen>> und gg-abr.", p("GRUPPE", "wahrscheinlich")));
        f.add(fall("OPTION-22", OPTION, mit(sec("SCHEMA", "schreibweise = gross", "wort = ABR_STAGE")),
                "<<ABR_STAGE>> abr_stage Abr_Stage.", w("SCHEMA", "wahrscheinlich")));
        f.add(fall("OPTION-23", OPTION, mit(sec("TEST", "schreibweise = egal", "wort = Gr{oe}{ss}enordnung")),
                "<<Gr{oe}{ss}enordnung>> <<gr{oe}{ss}enordnung>> <<GR{OE}{ss}ENORDNUNG>> aber GR{OE}SSENORDNUNG nicht.",
                w("TEST", "wahrscheinlich"), w("TEST", "wahrscheinlich"), w("TEST", "wahrscheinlich")));

        // ---- OPTION: ausser (AK-30)
        String kontoAusser = sec("KONTO", "schreibweise = egal", "ausser = svc_test", "praefix = svc_");
        f.add(fall("OPTION-24", OPTION, mit(kontoAusser), "<<svc_abr_export>> svc_test SVC_TEST svc_Test.",
                p("KONTO", "wahrscheinlich")));
        f.add(fall("OPTION-25", OPTION, mit(kontoAusser, sec("PROGRAMM", "stufe = sicher", "wort = svc_test")),
                "<<svc_test>> und <<svc_other>>.", w("PROGRAMM", "sicher"), p("KONTO", "wahrscheinlich")));
        f.add(fall("OPTION-26", OPTION, mit(sec("TEST", "schreibweise = egal", "praefix = x-",
                "ausser = x-eins, x-zwei")), "<<x-drei>> x-eins X-ZWEI <<X-vier>>.",
                p("TEST", "wahrscheinlich"), p("TEST", "wahrscheinlich")));

        // ---- OPTION: Kombinationen (nur wort und praefix; Kombinationen mit muster stehen in MUSTER)
        String kombi = mit(sec("SCHEMA", "stufe = fraglich", "kontext = Schema", "schreibweise = gross",
                "ausser = ABR_TEMP", "wort = ABR_STAGE", "wort = ABR_TEMP"));
        f.add(fall("OPTION-27", OPTION, kombi, "Schema <<ABR_STAGE>>", w("SCHEMA", "fraglich")));
        f.add(fall("OPTION-28", OPTION, kombi, "Schema ABR_TEMP"));
        f.add(fall("OPTION-29", OPTION, kombi, "Schema abr_stage"));
        f.add(fall("OPTION-30", OPTION, kombi, "ABR_STAGE steht ohne Kontext."));
        f.add(fall("OPTION-31", OPTION, mit(sec("KONTO", "kontext = Konto", "schreibweise = egal",
                "praefix = usr-")), "KONTO: <<USR-a>> und Konto <<usr-b>>.", p("KONTO", "wahrscheinlich"),
                p("KONTO", "wahrscheinlich")));

        // ---- MUSTER (AK-26, AK-29, AK-33)
        String rolleRw = mit(sec("ROLLE", "muster = ABR_*_RW"));
        f.add(fall("MUSTER-01", MUSTER, rolleRw, "<<ABR_Sachbearbeitung_RW>> und <<ABR_a_RW>>.",
                m("ROLLE", "wahrscheinlich"), m("ROLLE", "wahrscheinlich")));
        f.add(fall("MUSTER-02", MUSTER, rolleRw, "ABR__RW ABR_a_RWx xABR_a_RW ABR_a_RO abr_a_rw."));
        f.add(fall("MUSTER-03", MUSTER, mit(sec("ROLLE", "muster = ABR_*_RW", "muster = ABR_*_RO")),
                "<<ABR_a_RW>> <<ABR_b_RO>> ABR_c_RX.", m("ROLLE", "wahrscheinlich"), m("ROLLE", "wahrscheinlich")));
        f.add(fall("MUSTER-04", MUSTER, mit(sec("TEST", "muster = AB#?")), "<<AB7x>> ABx7 AB7 AB77x.",
                m("TEST", "wahrscheinlich")));
        f.add(fall("MUSTER-05", MUSTER, mit(sec("TEST", "muster = ab*cd*ef")),
                "<<abXcdYef>> <<abXXcdYYef>> abcdef abXcdef abXcdYefZ.", m("TEST", "wahrscheinlich"),
                m("TEST", "wahrscheinlich")));
        f.add(fall("MUSTER-06", MUSTER, mit(sec("TEST", "muster = *_RW")), "<<Foo_RW>> _RW Foo_RWx.",
                m("TEST", "wahrscheinlich")));
        f.add(fall("MUSTER-07", MUSTER, mit(sec("TEST", "muster = ArvisPro-*")),
                "<<ArvisPro-Server>> ArvisPro- ArvisPro.", m("TEST", "wahrscheinlich")));
        f.add(fall("MUSTER-08", MUSTER, mit(sec("HOST", "schreibweise = egal", "muster = srv-??")),
                "<<SRV-A1>> <<srv-ab>> srv-a srv-abc.", m("HOST", "wahrscheinlich"), m("HOST", "wahrscheinlich")));
        f.add(fall("MUSTER-09", MUSTER, mit(sec("TEST", "muster = v#_#")), "<<v1_2>> v1_x vx_2 v12_2.",
                m("TEST", "wahrscheinlich")));
        f.add(fall("MUSTER-10", MUSTER, mit(sec("ROLLE", "schreibweise = egal", "muster = abr_*_rw")),
                "<<ABR_x_RW>> <<abr_Y_rW>> ABR__RW.", m("ROLLE", "wahrscheinlich"), m("ROLLE", "wahrscheinlich")));
        f.add(fall("MUSTER-11", MUSTER, mit(sec("AAA", "stufe = wahrscheinlich", "praefix = Foo"),
                sec("BBB", "stufe = sicher", "muster = Foo?")), "<<FooX>> und Foo.", m("BBB", "sicher")));
        f.add(fall("MUSTER-12", MUSTER, pb,
                "Gruppe <<GG-ABR-Export-Lesen>>, Rolle <<ABR_Sachbearbeitung_RW>>, Schema <<ABR_STAGE>>, "
                        + "Tabelle <<T_EXPORT_QUEUE>> auf <<dbsrv-ora01>> mit <<svc_abr_export>> von <<ArvisPro>>.",
                p("GRUPPE", "sicher"), m("ROLLE", "wahrscheinlich"), w("SCHEMA", "wahrscheinlich"),
                m("TABELLE", "wahrscheinlich"), p("HOST", "wahrscheinlich"), p("KONTO", "sicher"),
                w("PROGRAMM", "sicher")));
        f.add(fall("MUSTER-13", MUSTER, pb,
                "xsvc_a T_Shirt abr_stage Schema, ABR_STAGE ArvisPro-Server Tabelle: t_export."));
        f.add(fall("MUSTER-14", MUSTER, mit(sec("TEST", "muster = " + a127 + "*")),
                "x <<" + a127 + "XY>> und " + a127, m("TEST", "wahrscheinlich")));
        f.add(fall("MUSTER-15", MUSTER, pb, "View <<T_ARCHIV>> und Tabelle <<T_EXPORT_QUEUE>>.",
                m("TABELLE", "wahrscheinlich"), m("TABELLE", "wahrscheinlich")));
        f.add(fall("MUSTER-16", MUSTER, pb, "<<SRV-APP07>> und <<Dbsrv-ORA01>>.", p("HOST", "wahrscheinlich"),
                p("HOST", "wahrscheinlich")));
        f.add(fall("MUSTER-17", MUSTER, pb, "ABR_STAGE allein steht ohne Kontext."));
        f.add(fall("MUSTER-18", MUSTER, mit(sec("TABELLE", "schreibweise = gross", "muster = T_*")),
                "<<T_EXPORT_QUEUE>>, <<T_ABC-1>>, T_Shirt, T_x.", m("TABELLE", "wahrscheinlich"),
                m("TABELLE", "wahrscheinlich")));
        String tabelle = mit(sec("TABELLE", "stufe = fraglich", "kontext = Tabelle, View", "schreibweise = gross",
                "ausser = T_TEMP", "muster = T_*"));
        f.add(fall("MUSTER-19", MUSTER, tabelle, "Tabelle <<T_EXPORT_QUEUE>>", m("TABELLE", "fraglich")));
        f.add(fall("MUSTER-20", MUSTER, tabelle, "View <<T_ARCHIV>>", m("TABELLE", "fraglich")));
        f.add(fall("MUSTER-21", MUSTER, tabelle, "Tabelle T_TEMP"));
        f.add(fall("MUSTER-22", MUSTER, tabelle, "Tabelle T_Shirt"));
        f.add(fall("MUSTER-23", MUSTER, tabelle, "T_EXPORT_QUEUE steht ohne Kontext."));
        // Muster gegen ein Wort ueber 256 Zeichen: kein Fund (G-3); mit genau 256 Zeichen ein Fund
        String ab = mit(sec("TEST", "muster = AB*"));
        f.add(fall("MUSTER-24", MUSTER, ab, "x AB" + "c".repeat(300) + " y"));
        f.add(fall("MUSTER-25", MUSTER, ab, "x <<AB" + "c".repeat(254) + ">> y", m("TEST", "wahrscheinlich")));
        f.add(fall("MUSTER-26", MUSTER, ab, "x AB" + "c".repeat(255) + " y"));
        // Gleichstand gleicher Stufe zweier Abschnitte mit Muster: der Typname bestimmt (alphabetisch zuerst)
        f.add(fall("MUSTER-27", MUSTER, mit(sec("BBB", "stufe = sicher", "muster = Foo?"),
                sec("AAA", "stufe = sicher", "muster = ?oo?")), "<<FooX>> und Foo.", m("AAA", "sicher")));
        return List.copyOf(f);
    }
}
