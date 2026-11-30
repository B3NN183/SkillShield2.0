package de.skillshield.core.profil;

import static de.skillshield.core.profil.ProfilLeserHilfen.KOPF;
import static de.skillshield.core.profil.ProfilLeserHilfen.PRUEFSUMME;
import static de.skillshield.core.profil.ProfilLeserHilfen.bytes;
import static de.skillshield.core.profil.ProfilLeserHilfen.datei;
import static de.skillshield.core.profil.ProfilLeserHilfen.fehler;
import static de.skillshield.core.profil.ProfilLeserHilfen.fehlerListe;
import static de.skillshield.core.profil.ProfilLeserHilfen.gleich;
import static de.skillshield.core.profil.ProfilLeserHilfen.lesen;
import static de.skillshield.core.profil.ProfilLeserHilfen.ressource;
import static de.skillshield.core.profil.ProfilLeserHilfen.utf8;
import static de.skillshield.core.profil.ProfilLeserHilfen.zeichen;
import static de.skillshield.core.profil.ProfilLeserHilfen.zeilen;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.FindingType;
import de.skillshield.core.recognizer.geheimnis.GeheimnisTypen;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Format und Pruefung der Profildatei (Anforderung AK-5, AK-10 bis AK-18, AK-20, AK-38, AK-56; Plan 1.6). Jeder Fall
 * prueft die Fehlerliste exakt als {@code zeile:ART}. Meldungen nennen nur die Nummer des Falls, nie Dateiinhalt. Am
 * Ende stehen die Tests {@code bekannteGrenze...} fuer G-1, G-2, G-13 und G-14.
 */
class ProfilLeserFormatTest {

    private static final String PROGRAMM_A = "profil-version = 1\nprofil-name = Beispiel-KV\n[PROGRAMM]\n"
            + "anzeige = Programm\nstufe = sicher\nwort = ArvisPro\n";

    /** Eine Datei mit Kopf, einem Abschnitt und der Zeile als Zeile 4. */
    private static String mitEintrag(String zeile) {
        return datei("[PROGRAMM]", zeile);
    }

    /** Eine Datei mit Kopf, einem Abschnitt mit einem Eintrag und der Option als Zeile 5. */
    private static String mitOption(String zeile) {
        return datei("[PROGRAMM]", "wort = Abcde", zeile);
    }

    // ------------------------------------------------------------------ gueltige Dateien (AK-5)

    @Test
    void ak5_profilA_ladetFehlerfrei() {
        ProfilZustand z = lesen(ressource("profil-a.txt"));
        assertEquals(ProfilZustand.Art.GELADEN, z.art());
        gleich("Beispiel-KV", z.name(), "A: Name");
        assertEquals(1, z.eintraege());
        gleich(PRUEFSUMME, z.pruefsumme(), "A: Pruefsumme");
        assertEquals(List.of(), z.fehler());
        assertFalse(z.weitereFehler());
        gleich(Map.of("PROGRAMM", "Programm"), z.anzeigenamen(), "A: Anzeigenamen");
        assertEquals(1, z.abschnitte().size());
        Abschnitt a = z.abschnitte().get(0);
        gleich("PROGRAMM", a.typ(), "A: Typ");
        assertEquals(Abschnitt.SICHER, a.konfidenz());
        assertEquals(Abschnitt.Schreibweise.GENAU, a.schreibweise());
        gleich(List.of("ArvisPro"), a.woerter(), "A: Woerter");
        assertEquals(List.of(), a.praefixe());
        assertEquals(List.of(), a.muster());
    }

    @Test
    void ak5_profilB_ladetFehlerfrei_mitNeunEintraegenInSiebenAbschnitten() {
        ProfilZustand z = lesen(ressource("profil-b.txt"));
        assertEquals(ProfilZustand.Art.GELADEN, z.art());
        assertEquals(9, z.eintraege());
        assertEquals(7, z.abschnitte().size());
        gleich(Map.of("PROGRAMM", "Programm", "KONTO", "Konto", "ROLLE", "Rolle", "GRUPPE", "Gruppe",
                "HOST", "Server", "SCHEMA", "Datenbankschema", "TABELLE", "Datenbanktabelle"), z.anzeigenamen(),
                "B: Anzeigenamen");
        Abschnitt host = z.abschnitte().get(4);
        gleich("HOST", host.typ(), "B: Typ HOST");
        assertEquals(Abschnitt.WAHRSCHEINLICH, host.konfidenz());
        assertEquals(Abschnitt.Schreibweise.EGAL, host.schreibweise());
        gleich(List.of("srv-", "dbsrv-"), host.praefixe(), "B: Praefixe HOST");
        Abschnitt schema = z.abschnitte().get(5);
        gleich(Set.of("schema"), schema.kontext(), "B: Kontext SCHEMA");
        assertEquals(Abschnitt.Schreibweise.GROSS, schema.schreibweise());
        Abschnitt tabelle = z.abschnitte().get(6);
        gleich(Set.of("tabelle", "view"), tabelle.kontext(), "B: Kontext TABELLE");
        gleich(List.of("T_*"), tabelle.muster(), "B: Muster TABELLE");
        gleich(List.of("ABR_*_RW", "ABR_*_RO"), z.abschnitte().get(2).muster(), "B: Muster ROLLE");
        int summe = 0;
        for (Abschnitt a : z.abschnitte()) {
            summe += a.eintraege();
        }
        assertEquals(z.eintraege(), summe);
    }

    @Test
    void ak5_nurKopf_ladetMitNullEintraegen() {
        ProfilZustand z = lesen(KOPF);
        assertEquals(ProfilZustand.Art.GELADEN, z.art());
        assertEquals(0, z.eintraege());
        assertEquals(List.of(), z.abschnitte());
        assertEquals(Map.of(), z.anzeigenamen());
    }

    @Test
    void vorgaben_stufeWahrscheinlichSchreibweiseGenauAnzeigeIstDerTypname() {
        ProfilZustand z = lesen(datei("[KONTO]", "praefix = svc_"));
        Abschnitt a = z.abschnitte().get(0);
        assertEquals(Abschnitt.WAHRSCHEINLICH, a.konfidenz());
        assertEquals(Abschnitt.Schreibweise.GENAU, a.schreibweise());
        assertEquals(Set.of(), a.kontext());
        assertEquals(Set.of(), a.ausser());
        gleich("KONTO", a.anzeige(), "Vorgabe: Anzeige");
        gleich(Map.of("KONTO", "KONTO"), z.anzeigenamen(), "Vorgabe: Anzeigenamen");
    }

    @Test
    void stufen_habenDieFestenKonfidenzwerte() {
        assertEquals(0.95, lesen(mitOption("stufe = sicher")).abschnitte().get(0).konfidenz());
        assertEquals(0.80, lesen(mitOption("stufe = wahrscheinlich")).abschnitte().get(0).konfidenz());
        assertEquals(0.50, lesen(mitOption("stufe = fraglich")).abschnitte().get(0).konfidenz());
    }

    // ------------------------------------------------------------------ AK-10 Aufbau

    @Test
    void ak10_gleicheDateiMitUndOhneBomLfCrLfKommentarenUndLeerraum_gleichesErgebnis() {
        ProfilZustand basis = lesen(PROGRAMM_A);
        assertEquals(ProfilZustand.Art.GELADEN, basis.art());
        List<byte[]> varianten = new ArrayList<>();
        varianten.add(bytes(new byte[] {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF}, utf8(PROGRAMM_A)));
        varianten.add(utf8(PROGRAMM_A.replace("\n", "\r\n")));
        varianten.add(bytes(new byte[] {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF},
                utf8(PROGRAMM_A.replace("\n", "\r\n"))));
        varianten.add(utf8("\n# Kommentar\n   # eingerueckt\n\t# mit Tabulator\n\n" + PROGRAMM_A + "\n\n# Ende\n"));
        varianten.add(utf8("profil-version=1\nprofil-name\t=\t  Beispiel-KV  \n   [PROGRAMM]   \n"
                + "  anzeige   =   Programm \n\tstufe=sicher\n  wort =ArvisPro\t\n"));
        varianten.add(utf8(PROGRAMM_A.substring(0, PROGRAMM_A.length() - 1)));
        varianten.add(utf8(PROGRAMM_A.substring(0, PROGRAMM_A.length() - 1) + "\r"));
        varianten.add(utf8(PROGRAMM_A.replace("\n", "\r\n") + "\r\n\r\n"));
        for (int i = 0; i < varianten.size(); i++) {
            ProfilZustand z = lesen(varianten.get(i));
            String id = "Variante " + i;
            assertEquals(ProfilZustand.Art.GELADEN, z.art(), id);
            gleich(basis.name(), z.name(), id);
            assertEquals(basis.eintraege(), z.eintraege(), id);
            assertTrue(basis.abschnitte().equals(z.abschnitte()), id);
            assertTrue(basis.anzeigenamen().equals(z.anzeigenamen()), id);
        }
    }

    @Test
    void ak10_abschnittskopfInKleinbuchstaben_istUngueltigerTypname() {
        assertEquals(List.of("3:UNGUELTIGER_TYPNAME"), fehler(PROGRAMM_A.replace("[PROGRAMM]", "[programm]")));
    }

    @Test
    void ak10_leerraumNurLeerzeichenUndTabulator_geschuetztesLeerzeichenTrimmtNicht() {
        String nbsp = zeichen(0xA0);
        assertEquals(List.of("4:UNGUELTIGER_EINTRAG"), fehler(mitEintrag("wort = Abcde" + nbsp)));
        assertEquals(List.of("5:ZEILE_UNVERSTAENDLICH"), fehler(mitOption(nbsp)));
    }

    // ------------------------------------------------------------------ AK-11

    @Test
    void ak11_kommentarAmZeilenende_istUngueltigerEintrag() {
        assertEquals(List.of("4:UNGUELTIGER_EINTRAG"), fehler(mitEintrag("wort = ArvisPro # Programm")));
        assertEquals(List.of("4:UNGUELTIGER_EINTRAG"), fehler(mitEintrag("wort = ArvisPro#")));
    }

    @Test
    void ak11_rautenzeichenImMuster_istGueltig() {
        ProfilZustand z = lesen(mitEintrag("muster = AB#"));
        assertEquals(ProfilZustand.Art.GELADEN, z.art());
        gleich(List.of("AB#"), z.abschnitte().get(0).muster(), "Muster mit Raute");
    }

    // ------------------------------------------------------------------ AK-12 Kopf

    @Test
    void ak12_kopf_fehlendeAngabeWirdAnZeile1Gemeldet() {
        assertEquals(List.of("1:KOPFANGABE"), fehler("profil-name = Beispiel-KV\n[PROGRAMM]\nwort = Abcde\n"));
        assertEquals(List.of("1:KOPFANGABE"), fehler("profil-version = 1\n[PROGRAMM]\nwort = Abcde\n"));
        assertEquals(List.of("1:KOPFANGABE"), fehler("[PROGRAMM]\nwort = Abcde\n"));
        assertEquals(List.of("1:KOPFANGABE"), fehler(""));
        assertEquals(List.of("1:KOPFANGABE"), fehler("# nur ein Kommentar\n"));
    }

    @Test
    void ak12_kopf_falscheOderDoppelteAngabeWirdAnDerZeileGemeldet() {
        assertEquals(List.of("1:KOPFANGABE"), fehler("profil-version = 2\nprofil-name = Beispiel-KV\n"));
        assertEquals(List.of("1:KOPFANGABE"), fehler("profil-version = 01\nprofil-name = Beispiel-KV\n"));
        assertEquals(List.of("1:KOPFANGABE"), fehler("profil-version =\nprofil-name = Beispiel-KV\n"));
        assertEquals(List.of("3:KOPFANGABE"), fehler(KOPF + "profil-version = 1\n"));
        assertEquals(List.of("3:KOPFANGABE"), fehler(KOPF + "profil-name = Anderer-Name\n"));
        assertEquals(List.of("2:KOPFANGABE"), fehler("profil-version = 1\nprofil-name =\n"));
        assertEquals(List.of("2:KOPFANGABE"), fehler("profil-version = 1\nprofil-name = Beispiel <b>\n"));
        assertEquals(List.of("2:KOPFANGABE"), fehler("profil-version = 1\nprofil-name = A & B\n"));
        assertEquals(List.of("2:KOPFANGABE"), fehler("profil-version = 1\nprofil-name = Name.mit.Punkt\n"));
    }

    @Test
    void ak12_kopf_nameMit60ZeichenIstGueltig_mit61Zeichen_nicht() {
        String name60 = "a".repeat(60);
        assertEquals(ProfilZustand.Art.GELADEN, lesen("profil-version = 1\nprofil-name = " + name60 + "\n").art());
        gleich(name60, lesen("profil-version = 1\nprofil-name = " + name60 + "\n").name(), "Name mit 60 Zeichen");
        assertEquals(List.of("2:KOPFANGABE"), fehler("profil-version = 1\nprofil-name = " + name60 + "a\n"));
    }

    @Test
    void ak12_kopf_namenMitUmlautenZiffernLeerzeichenUndBindestrichSindGueltig() {
        String name = "KV " + zeichen(0xFC) + zeichen(0xDF) + "e-2026 Nord";
        ProfilZustand z = lesen("profil-version = 1\nprofil-name = " + name + "\n");
        assertEquals(ProfilZustand.Art.GELADEN, z.art());
        assertTrue(name.equals(z.name()), "Name");
    }

    @Test
    void p12_kopfschluesselImAbschnitt_istKopfangabeFehler() {
        assertEquals(List.of("5:KOPFANGABE"), fehler(mitOption("profil-version = 1")));
        assertEquals(List.of("5:KOPFANGABE"), fehler(mitOption("profil-name = Anders")));
    }

    // ------------------------------------------------------------------ AK-13 Abschnitte

    @ParameterizedTest(name = "{index}")
    @MethodSource("ungueltigeTypnamen")
    void ak13_ungueltigerTypname(String kopf) {
        assertEquals(List.of("3:UNGUELTIGER_TYPNAME"), fehler(datei(kopf, "wort = Abcde")));
    }

    static Stream<String> ungueltigeTypnamen() {
        return Stream.of("[ArvisPro]", "[PROGRAMM_1]", "[" + "A".repeat(33) + "]", "[1ABC]", "[]", "[ ]",
                "[ PROGRAMM ]", "[PRO GRAMM]", "[PROGRAMM-1]", "[" + "A" + zeichen(0xC4) + "]", "[programm]");
    }

    @ParameterizedTest(name = "{index}")
    @MethodSource("eingebauteTypnamen")
    void ak13_ak38_eingebauterTypname(String name) {
        assertEquals(List.of("3:EINGEBAUTER_TYPNAME"), fehler(datei("[" + name + "]", "wort = Abcde")));
    }

    static Stream<String> eingebauteTypnamen() {
        return Stream.of("PFAD", "EMAIL", "IP", "URL", "IK", "LANR", "KVNR", "BSNR", "PASSWORT", "TOKEN", "TEXT");
    }

    @Test
    void ak38_dieGesperrtenTypnamenDeckenAlleTypenDesBestands() {
        Set<String> gesperrt = Set.of("PFAD", "EMAIL", "IP", "URL", "IK", "LANR", "KVNR", "BSNR", "PASSWORT",
                "TOKEN", "TEXT");
        Set<String> typen = Set.of(FindingType.PFAD.name(), FindingType.EMAIL.name(), FindingType.IP.name(),
                FindingType.URL.name(), FindingType.IK.name(), FindingType.LANR.name(), FindingType.KVNR.name(),
                FindingType.BSNR.name(), FindingType.TEXT.name(), GeheimnisTypen.PASSWORT.name(),
                GeheimnisTypen.TOKEN.name());
        assertEquals(typen, gesperrt);
    }

    @Test
    void ak13_dieFehlerSindDerErsteEintragAmKopfUndNichtDerFolgende() {
        // Eingebauter Typname: der Eintrag darunter erzeugt keinen Folgefehler
        assertEquals(List.of("3:EINGEBAUTER_TYPNAME"), fehler(datei("[PFAD]", "wort = Abcde", "stufe = sicher")));
        // doppelter Abschnitt: kein Folgefehler, auch nicht "ohne Eintrag"
        assertEquals(List.of("5:ABSCHNITT_DOPPELT"),
                fehler(datei("[PROGRAMM]", "wort = Abcde", "[PROGRAMM]")));
        assertEquals(List.of("5:ABSCHNITT_DOPPELT"),
                fehler(datei("[PROGRAMM]", "wort = Abcde", "[PROGRAMM]", "wort = Fghij")));
    }

    @Test
    void ak13_abschnittOhneEintragUndEintragVorDemErstenAbschnitt() {
        assertEquals(List.of("3:ABSCHNITT_OHNE_EINTRAG"), fehler(datei("[PROGRAMM]")));
        assertEquals(List.of("3:ABSCHNITT_OHNE_EINTRAG"), fehler(datei("[PROGRAMM]", "stufe = sicher")));
        assertEquals(List.of("3:ABSCHNITT_OHNE_EINTRAG", "5:ABSCHNITT_OHNE_EINTRAG"),
                fehler(datei("[PROGRAMM]", "# Kommentar", "[ZWEI]")));
        assertEquals(List.of("3:EINTRAG_VOR_ABSCHNITT"), fehler(datei("wort = Abcde", "[PROGRAMM]", "wort = Fghij")));
        assertEquals(List.of("3:EINTRAG_VOR_ABSCHNITT"), fehler(datei("stufe = sicher", "[PROGRAMM]", "wort = Fghij")));
        assertEquals(List.of("3:EINTRAG_VOR_ABSCHNITT"), fehler(datei("praefix = ab", "[PROGRAMM]", "wort = Fghij")));
    }

    @Test
    void ak13_typname32ZeichenIstGueltig_derTypnameWirdUebernommen() {
        String typ = "A" + "B1".repeat(15) + "C";
        assertEquals(32, typ.length());
        ProfilZustand z = lesen(datei("[" + typ + "]", "wort = Abcde"));
        assertEquals(ProfilZustand.Art.GELADEN, z.art());
        gleich(typ, z.abschnitte().get(0).typ(), "Typname mit 32 Zeichen");
    }

    @Test
    void ak13_mehrereAbschnitteMitVerschiedenenTypnamenSindGueltig() {
        ProfilZustand z = lesen(datei("[A]", "wort = Abcde", "[B]", "wort = Fghij", "[C2]", "praefix = kl"));
        assertEquals(ProfilZustand.Art.GELADEN, z.art());
        assertEquals(3, z.abschnitte().size());
        assertEquals(3, z.eintraege());
    }

    // ------------------------------------------------------------------ AK-14 Arten

    @ParameterizedTest(name = "{index}")
    @MethodSource("gueltigeEintraege")
    void ak14_gueltigerEintrag(String zeile) {
        ProfilZustand z = lesen(mitEintrag(zeile));
        assertEquals(List.of(), fehlerListe(z));
        assertEquals(ProfilZustand.Art.GELADEN, z.art());
        assertEquals(1, z.eintraege());
    }

    static Stream<String> gueltigeEintraege() {
        return Stream.of("wort = Abc", "wort = ArvisPro", "wort = " + "a".repeat(128), "praefix = ab",
                "praefix = GG-", "praefix = svc_", "praefix = " + "a".repeat(128), "muster = T_*",
                "muster = ABR_*_RW", "muster = " + "a".repeat(128), "muster = ab", "muster = AB#", "muster = AB#?",
                "muster = a*b*c*dd", "muster = ?ab?", "muster = *ab", "muster = #ab", "muster = ab-*",
                "muster = a**b", "wort = Gr" + zeichen(0xF6) + zeichen(0xDF) + "enordnung", "wort = a-b-c",
                "wort = a_b", "wort = x1234", "praefix = ab-cd-", "wort = Abc" + zeichen(0x301),
                "wort = Arvis" + zeichen(0xE4) + "Pro", "wort =Abc");
    }

    @ParameterizedTest(name = "{index}")
    @MethodSource("ungueltigeEintraege")
    void ak14_ak56_ungueltigerEintrag(String zeile) {
        assertEquals(List.of("4:UNGUELTIGER_EINTRAG"), fehler(mitEintrag(zeile)));
    }

    static Stream<String> ungueltigeEintraege() {
        return Stream.of("wort = Ab", "wort = A", "wort =", "wort = " + "a".repeat(129), "praefix = a",
                "praefix =", "praefix = " + "a".repeat(129), "muster =", "muster = " + "a".repeat(129), "muster = *",
                "muster = a*", "muster = *a", "muster = ??*", "muster = #*", "muster = ?*?", "muster = a*b*c*d*ef",
                "muster = a*b*c*d*", "wort = Arvis Pro", "wort = Arvis\\Pro", "wort = Arvis.Pro", "wort = Arvis/Pro",
                "wort = \"ArvisPro\"", "wort = Arvis'Pro", "wort = Arvis,Pro", "wort = Arvis:Pro", "wort = Arvis;Pro",
                "wort = Arvis(Pro)", "wort = Arvis*", "wort = Arvis?", "wort = Arvis#", "praefix = svc*",
                "praefix = svc?", "praefix = svc#", "muster = (a+)+b", "muster = a+b", "muster = [a-z]*b",
                "muster = ab|cd", "muster = a.b", "muster = a$b", "muster = a^b",
                // P-6: Eintraege, die nie treffen koennen
                "wort = -abc", "wort = abc-", "wort = --abc", "praefix = -ab", "muster = -ab*", "muster = ab*-",
                "muster = ab-", "muster = -ab", "wort = ab" + zeichen(0x1F600) + "c",
                "wort = ab" + zeichen(0x2003) + "c",
                "wort = ab" + zeichen(0xA0) + "c", "muster = ab" + zeichen(0x1F600) + "*");
    }

    @Test
    void ak14_laengeZaehltInCodepoints_nichtInUtf16Einheiten() {
        // 128 Codepoints, je ein Buchstabe ausserhalb der BMP: 256 UTF-16-Einheiten, gueltig
        String buchstabe = zeichen(0x10400);
        assertEquals(ProfilZustand.Art.GELADEN, lesen(mitEintrag("wort = " + buchstabe.repeat(128))).art());
        assertEquals(List.of("4:UNGUELTIGER_EINTRAG"), fehler(mitEintrag("wort = " + buchstabe.repeat(129))));
        assertEquals(List.of("4:UNGUELTIGER_EINTRAG"), fehler(mitEintrag("wort = " + buchstabe.repeat(2))));
        assertEquals(ProfilZustand.Art.GELADEN, lesen(mitEintrag("wort = " + buchstabe.repeat(3))).art());
    }

    // ------------------------------------------------------------------ AK-15 Schluessel

    @Test
    void ak15_domaeneIstReserviert_andereSchluesselSindUnbekannt() {
        assertEquals(List.of("5:ART_NICHT_UNTERSTUETZT"), fehler(mitOption("domaene = KVBSP")));
        assertEquals(List.of("5:ART_NICHT_UNTERSTUETZT"), fehler(mitOption("domaene =")));
        assertEquals(List.of("3:ART_NICHT_UNTERSTUETZT"),
                fehler(datei("domaene = KVBSP", "[PROGRAMM]", "wort = Abcde")));
        assertEquals(List.of("5:UNBEKANNTER_SCHLUESSEL"), fehler(mitOption("foo = bar")));
        assertEquals(List.of("5:UNBEKANNTER_SCHLUESSEL"), fehler(mitOption("Wort = Abcde")));
        assertEquals(List.of("5:UNBEKANNTER_SCHLUESSEL"), fehler(mitOption("wort2 = Abcde")));
        assertEquals(List.of("5:UNBEKANNTER_SCHLUESSEL"), fehler(mitOption("= Abcde")));
        assertEquals(List.of("5:UNBEKANNTER_SCHLUESSEL"), fehler(mitOption("regex = a+")));
        assertEquals(List.of("5:UNBEKANNTER_SCHLUESSEL"), fehler(mitOption("wo rt = Abcde")));
        assertEquals(List.of("3:UNBEKANNTER_SCHLUESSEL"), fehler(datei("foo = bar", "[PROGRAMM]", "wort = Abcde")));
    }

    @Test
    void zeileOhneKommentarKopfOderEintrag_istUnverstaendlich() {
        assertEquals(List.of("5:ZEILE_UNVERSTAENDLICH"), fehler(mitOption("wort Abcde")));
        assertEquals(List.of("5:ZEILE_UNVERSTAENDLICH"), fehler(mitOption("[PROGRAMM")));
        assertEquals(List.of("5:ZEILE_UNVERSTAENDLICH"), fehler(mitOption("PROGRAMM]")));
        assertEquals(List.of("5:ZEILE_UNVERSTAENDLICH"), fehler(mitOption("[")));
        assertEquals(List.of("5:ZEILE_UNVERSTAENDLICH"), fehler(mitOption("]")));
        assertEquals(List.of("5:ZEILE_UNVERSTAENDLICH"), fehler(mitOption("// Kommentar")));
        assertEquals(List.of("5:ZEILE_UNVERSTAENDLICH"), fehler(mitOption("; Kommentar")));
        // Kopf hat Vorrang vor Eintrag, wenn die Zeile mit [ beginnt und mit ] endet
        assertEquals(List.of("5:UNGUELTIGER_TYPNAME"), fehler(mitOption("[A=B]")));
        // Eintrag, wenn die Zeile nicht mit ] endet
        assertEquals(List.of("5:UNBEKANNTER_SCHLUESSEL"), fehler(mitOption("[PROGRAMM] = x")));
    }

    // ------------------------------------------------------------------ AK-16 Optionen

    @ParameterizedTest(name = "{index}")
    @MethodSource("gueltigeOptionen")
    void ak16_gueltigeOption(String zeile) {
        assertEquals(List.of(), fehlerListe(lesen(mitOption(zeile))));
    }

    static Stream<String> gueltigeOptionen() {
        return Stream.of("stufe = sicher", "stufe = wahrscheinlich", "stufe = fraglich", "schreibweise = genau",
                "schreibweise = egal", "schreibweise = gross", "kontext = Schema", "kontext = Tabelle, View",
                "kontext = Tabelle,View", "kontext =  Tabelle ,\tView  ", "kontext = a,a,a",
                "kontext = " + "a".repeat(64),
                "kontext = " + "x".repeat(64) + ", " + "y".repeat(64), "kontext = Schema_1, Tab-le",
                "ausser = Abc, Def", "ausser = a", "ausser = " + "a".repeat(128),
                "anzeige = Datenbank-Schema", "anzeige = " + "a".repeat(40), "anzeige = a", "anzeige = Server 2",
                "anzeige = Gr" + zeichen(0xFC) + zeichen(0xDF) + "e", "stufe=sicher");
    }

    @ParameterizedTest(name = "{index}")
    @MethodSource("ungueltigeOptionen")
    void ak16_ungueltigerOptionswert(String zeile) {
        assertEquals(List.of("5:UNGUELTIGER_OPTIONSWERT"), fehler(mitOption(zeile)));
    }

    static Stream<String> ungueltigeOptionen() {
        return Stream.of("stufe = hoch", "stufe = Sicher", "stufe = SICHER", "stufe =", "stufe = sicher, fraglich",
                "stufe = 1", "schreibweise = Gross", "schreibweise = GROSS", "schreibweise = klein",
                "schreibweise =", "kontext =", "kontext = ,", "kontext = Schema,", "kontext = ,Schema",
                "kontext = Schema,,View", "kontext = " + "a".repeat(65), "kontext = a.b", "kontext = a b",
                "kontext = a;b", "kontext = a:b", "kontext = \"a\"", "kontext = ok, " + "b".repeat(65),
                "ausser =", "ausser = Abc Def", "ausser = Abc;Def", "ausser = " + "a".repeat(129),
                "ausser = a, ", "ausser = svc_*", "anzeige =", "anzeige = " + "a".repeat(41), "anzeige = <b>x</b>",
                "anzeige = a<b", "anzeige = a>b", "anzeige = a & b", "anzeige = a&b", "anzeige = a.b",
                "anzeige = a\"b", "anzeige = a'b", "anzeige = a_b", "anzeige = a/b", "anzeige = a,b");
    }

    @ParameterizedTest(name = "{index}")
    @MethodSource("optionsSchluessel")
    void ak16_jedeOptionZweimalImSelbenAbschnitt_istOptionDoppelt(String schluessel, String wert) {
        String zeile = schluessel + " = " + wert;
        assertEquals(List.of("6:OPTION_DOPPELT"), fehler(datei("[PROGRAMM]", "wort = Abcde", zeile, zeile)));
        // auch mit anderem Wert und auch, wenn der zweite Wert ungueltig waere: Doppelung hat Vorrang
        assertEquals(List.of("6:OPTION_DOPPELT"),
                fehler(datei("[PROGRAMM]", "wort = Abcde", zeile, schluessel + " = a b c !")));
    }

    static Stream<Arguments> optionsSchluessel() {
        return Stream.of(Arguments.of("stufe", "sicher"), Arguments.of("kontext", "Schema"),
                Arguments.of("schreibweise", "egal"), Arguments.of("ausser", "Abc"), Arguments.of("anzeige", "Name"));
    }

    @Test
    void ak16_dieselbeOptionInVerschiedenenAbschnitten_istErlaubt() {
        String text = datei("[A]", "wort = Abcde", "stufe = sicher", "[B]", "wort = Fghij", "stufe = fraglich");
        ProfilZustand z = lesen(text);
        assertEquals(ProfilZustand.Art.GELADEN, z.art());
        assertEquals(Abschnitt.SICHER, z.abschnitte().get(0).konfidenz());
        assertEquals(Abschnitt.FRAGLICH, z.abschnitte().get(1).konfidenz());
    }

    @Test
    void ak16_optionenKontextUndAusserWerdenGefaltetUebernommen() {
        ProfilZustand z = lesen(datei("[A]", "wort = Abcde", "kontext = Schema, TABELLE", "ausser = Svc_Test, Abc",
                "anzeige = Mein Name"));
        Abschnitt a = z.abschnitte().get(0);
        gleich(Set.of("schema", "tabelle"), a.kontext(), "Kontext gefaltet");
        gleich(Set.of("svc_test", "abc"), a.ausser(), "Ausnahmen gefaltet");
        gleich("Mein Name", a.anzeige(), "Anzeige");
    }

    @Test
    void ak16_optionVorDemErstenAbschnitt_istEintragVorAbschnitt() {
        assertEquals(List.of("3:EINTRAG_VOR_ABSCHNITT"), fehler(datei("stufe = sicher", "[A]", "wort = Abcde")));
        assertEquals(List.of("3:EINTRAG_VOR_ABSCHNITT"), fehler(datei("anzeige = X", "[A]", "wort = Abcde")));
    }

    // ------------------------------------------------------------------ AK-17 Dubletten

    @Test
    void ak17_doppelterEintrag_meldetDieZeileDesZweiten() {
        assertEquals(List.of("5:DOPPELTER_EINTRAG"), fehler(datei("[A]", "wort = Abcde", "wort = Abcde")));
        assertEquals(List.of("6:DOPPELTER_EINTRAG"), fehler(datei("[A]", "wort = Abcde", "[B]", "wort = Abcde")));
        assertEquals(List.of("5:DOPPELTER_EINTRAG"), fehler(datei("[A]", "wort = ArvisPro", "wort = arvispro")));
        assertEquals(List.of("5:DOPPELTER_EINTRAG"), fehler(datei("[A]", "wort = ArvisPro", "wort = ARVISPRO")));
        assertEquals(List.of("5:DOPPELTER_EINTRAG"), fehler(datei("[A]", "praefix = svc_", "praefix = SVC_")));
        assertEquals(List.of("5:DOPPELTER_EINTRAG"), fehler(datei("[A]", "muster = AB_*_RW", "muster = ab_*_rw")));
        assertEquals(List.of("5:DOPPELTER_EINTRAG"),
                fehler(datei("[A]", "wort = Gr" + zeichen(0xF6) + zeichen(0xDF) + "e",
                        "wort = GR" + zeichen(0xD6) + zeichen(0xDF) + "E")));
    }

    @Test
    void ak17_gleicherWertVerschiedenerArt_istKeinDuplikat() {
        assertEquals(ProfilZustand.Art.GELADEN,
                lesen(datei("[A]", "wort = Abcde", "praefix = Abcde", "muster = Abcde")).art());
    }

    @Test
    void ak17_dieDritteWiederholungMeldetDieNaechsteZeile() {
        assertEquals(List.of("5:DOPPELTER_EINTRAG", "6:DOPPELTER_EINTRAG"),
                fehler(datei("[A]", "wort = Abcde", "wort = Abcde", "wort = Abcde")));
    }

    // ------------------------------------------------------------------ AK-18 ganz oder gar nicht

    @Test
    void ak18_fehlerInSpaeteremAbschnitt_keinEintragFruehererAbschnitteIstGeladen() {
        ProfilZustand z = lesen(datei("[A]", "wort = Abcde", "[B]", "wort = Fghij", "[C]", "wort = x"));
        assertEquals(ProfilZustand.Art.FEHLERHAFT, z.art());
        assertEquals(List.of("8:UNGUELTIGER_EINTRAG"), fehlerListe(z));
        assertEquals(List.of(), z.abschnitte());
        assertEquals(0, z.eintraege());
        assertEquals(Map.of(), z.anzeigenamen());
        IllegalStateException e1 = assertThrows(IllegalStateException.class, z::name);
        assertEquals("kein Profil geladen", e1.getMessage());
        assertThrows(IllegalStateException.class, z::pruefsumme);
        assertThrows(IllegalStateException.class, z::erkenner);
    }

    // ------------------------------------------------------------------ AK-20 UTF-8

    private static Arguments b(String name, int... werte) {
        return Arguments.of(name, bytes(werte));
    }

    static Stream<Arguments> ungueltigeUtf8Folgen() {
        byte[] a = utf8("# a");
        List<Arguments> liste = new ArrayList<>();
        liste.add(b("ungueltiges Byte FF", 0x23, 0x20, 0xFF, 0x62));
        liste.add(b("ungueltiges Byte FE", 0x23, 0xFE));
        liste.add(b("ueberlang C0 80", 0x23, 0xC0, 0x80));
        liste.add(b("ueberlang C1 BF", 0x23, 0xC1, 0xBF));
        liste.add(b("ueberlang E0 80 80", 0x23, 0xE0, 0x80, 0x80));
        liste.add(b("ueberlang E0 9F BF", 0x23, 0xE0, 0x9F, 0xBF));
        liste.add(b("ueberlang F0 80 80 80", 0x23, 0xF0, 0x80, 0x80, 0x80));
        liste.add(b("ueberlang F0 8F BF BF", 0x23, 0xF0, 0x8F, 0xBF, 0xBF));
        liste.add(b("Ersatzzeichen ED A0 80", 0x23, 0xED, 0xA0, 0x80));
        liste.add(b("Ersatzzeichen ED BF BF", 0x23, 0xED, 0xBF, 0xBF));
        liste.add(b("ueber U+10FFFF F4 90 80 80", 0x23, 0xF4, 0x90, 0x80, 0x80));
        liste.add(b("Startbyte F5", 0x23, 0xF5, 0x80, 0x80, 0x80));
        liste.add(b("Startbyte F8", 0x23, 0xF8, 0x88, 0x80, 0x80, 0x80));
        liste.add(b("Folgebyte ohne Start 80", 0x23, 0x80));
        liste.add(b("Folgebyte ohne Start BF", 0x23, 0xBF));
        liste.add(b("abgeschnitten C3", 0x23, 0xC3));
        liste.add(b("abgeschnitten E2 82", 0x23, 0xE2, 0x82));
        liste.add(b("abgeschnitten F0 9F 98", 0x23, 0xF0, 0x9F, 0x98));
        liste.add(b("Start gefolgt von ASCII", 0x23, 0xC3, 0x41));
        liste.add(b("dritte Stelle falsch", 0x23, 0xE2, 0x82, 0x41));
        liste.add(b("vierte Stelle falsch", 0x23, 0xF0, 0x9F, 0x98, 0x41));
        liste.add(b("zu viele Folgebytes", 0x23, 0xC3, 0xA4, 0x80));
        liste.add(b("NUL", 0x23, 0x00, 0x61));
        liste.add(b("Steuerzeichen U+0007", 0x23, 0x07));
        liste.add(b("Steuerzeichen U+001B", 0x23, 0x1B));
        liste.add(b("Steuerzeichen U+001F", 0x23, 0x1F));
        liste.add(b("Steuerzeichen U+007F", 0x23, 0x7F));
        liste.add(b("Steuerzeichen U+0080", 0x23, 0xC2, 0x80));
        liste.add(b("Steuerzeichen U+0085", 0x23, 0xC2, 0x85));
        liste.add(b("Steuerzeichen U+009F", 0x23, 0xC2, 0x9F));
        liste.add(b("einzelnes CR in der Zeile", 0x23, 0x20, 0x61, 0x0D, 0x62));
        liste.add(b("CR am Zeilenanfang", 0x0D, 0x23));
        liste.add(b("zwei CR vor LF", 0x23, 0x0D, 0x0D));
        liste.add(b("Vorschub U+000C", 0x23, 0x0C));
        liste.add(b("Zeilenanfang U+000B", 0x23, 0x0B));
        liste.add(Arguments.of("Fehler in der Zeile, nicht im Kommentar", bytes(a, new byte[] {(byte) 0xFF})));
        return liste.stream();
    }

    @ParameterizedTest(name = "{index}")
    @MethodSource("ungueltigeUtf8Folgen")
    void ak20_ungueltigesUtf8OderSteuerzeichen_meldetDieZeileDesFehlers(String name, byte[] zeile) {
        byte[] daten = bytes(utf8(KOPF + "[PROGRAMM]\nwort = Abcde\n"), zeile, new byte[] {0x0A});
        ProfilZustand z = lesen(daten);
        assertEquals(List.of("5:UNGUELTIGES_ZEICHEN"), fehlerListe(z), name);
        // dieselbe Zeile mit CR LF als Zeilenende und mit Zeile danach
        byte[] crlf = bytes(utf8("profil-version = 1\r\nprofil-name = Beispiel-KV\r\n[PROGRAMM]\r\n"
                + "wort = Abcde\r\n"), zeile, utf8("\r\n# danach\r\n"));
        // bei "zwei CR vor LF" und "CR am Zeilenanfang" bleibt das Ergebnis dasselbe
        assertEquals(List.of("5:UNGUELTIGES_ZEICHEN"), fehlerListe(lesen(crlf)), name + " (CR LF)");
    }

    @Test
    void ak20_fehlerOhneZeilenendeAmDateiende_undMitBomImmerMitRichtigerZeilennummer() {
        byte[] ohneLf = bytes(utf8(KOPF + "[PROGRAMM]\nwort = Abcde\n# a"), bytes(0xFF));
        assertEquals(List.of("5:UNGUELTIGES_ZEICHEN"), fehlerListe(lesen(ohneLf)));
        byte[] mitBom = bytes(bytes(0xEF, 0xBB, 0xBF), utf8("# a"), bytes(0xFF), utf8("\n" + KOPF));
        assertEquals(List.of("1:UNGUELTIGES_ZEICHEN"), fehlerListe(lesen(mitBom)));
    }

    @Test
    void ak20_dieZeilennummerStimmtAuchWennDavorUngueltigeFolgenAnderenZeilenEndeten() {
        // abgeschnittene Folge direkt vor dem LF zaehlt zur Zeile, in der sie steht; danach wird normal gelesen
        byte[] daten = bytes(utf8(KOPF + "[PROGRAMM]\nwort = Abcde\n# a"), bytes(0xE2, 0x82),
                utf8("\n# b\nfoo = bar\n"));
        assertEquals(List.of("5:UNGUELTIGES_ZEICHEN", "7:UNBEKANNTER_SCHLUESSEL"), fehlerListe(lesen(daten)));
    }

    @Test
    void ak20_derErsteFehlerDerZeileBeendetDieZeile_einFehlerJeZeile() {
        byte[] daten = bytes(utf8(KOPF + "[PROGRAMM]\nwort = Abcde\n"), bytes(0xFF), utf8(" foo = "), bytes(0xC0, 0x80),
                utf8("\n"));
        assertEquals(List.of("5:UNGUELTIGES_ZEICHEN"), fehlerListe(lesen(daten)));
    }

    static Stream<Arguments> gueltigeUtf8Folgen() {
        return Stream.of(b("Umlaut ae", 0xC3, 0xA4), b("geschuetztes Leerzeichen", 0xC2, 0xA0),
                b("Euro", 0xE2, 0x82, 0xAC), b("Emoji", 0xF0, 0x9F, 0x98, 0x80), b("Tabulator", 0x09),
                b("U+00A1", 0xC2, 0xA1),
                b("U+07FF", 0xDF, 0xBF), b("U+0800", 0xE0, 0xA0, 0x80), b("U+D7FF", 0xED, 0x9F, 0xBF),
                b("U+E000", 0xEE, 0x80, 0x80), b("U+FFFF", 0xEF, 0xBF, 0xBF), b("U+10000", 0xF0, 0x90, 0x80, 0x80),
                b("U+10FFFF", 0xF4, 0x8F, 0xBF, 0xBF), b("U+FEFF in der Zeile", 0xEF, 0xBB, 0xBF),
                b("U+2028", 0xE2, 0x80, 0xA8), b("kombinierend U+0301", 0xCC, 0x81));
    }

    @ParameterizedTest(name = "{index}")
    @MethodSource("gueltigeUtf8Folgen")
    void ak20_gueltigeUtf8Folgen_inKommentarenSindErlaubt(String name, byte[] folge) {
        byte[] daten = bytes(utf8(KOPF + "[PROGRAMM]\nwort = Abcde\n# a"), folge, utf8("b\n"));
        ProfilZustand z = lesen(daten);
        assertEquals(List.of(), fehlerListe(z), name);
        assertEquals(ProfilZustand.Art.GELADEN, z.art(), name);
    }

    @Test
    void ak20_umlauteUndEszettInEintraegenUndKommentarenSindGueltig() {
        String text = datei("# Gr" + zeichen(0xFC) + zeichen(0xDF) + "e " + zeichen(0xE4) + zeichen(0xF6),
                "[PROGRAMM]", "wort = Gr" + zeichen(0xF6) + zeichen(0xDF) + "enordnung",
                "praefix = " + zeichen(0xC4) + "rzte-", "kontext = Pr" + zeichen(0xFC) + "fung");
        assertEquals(ProfilZustand.Art.GELADEN, lesen(text).art());
    }

    @Test
    void ak20_einEinzelnesCrAmDateiendeOhneLfIstZeilenende_einCrDavorNicht() {
        String crlfKopf = KOPF.replace("\n", "\r\n");
        assertEquals(ProfilZustand.Art.GELADEN, lesen(crlfKopf.substring(0, KOPF.length() + 1)).art());
        assertEquals(ProfilZustand.Art.GELADEN, lesen("profil-version = 1\r\nprofil-name = Beispiel-KV\r").art());
        assertEquals(List.of("2:UNGUELTIGES_ZEICHEN"), fehler("profil-version = 1\nprofil-name = Beispiel-KV\r\r"));
        assertEquals(List.of("2:UNGUELTIGES_ZEICHEN"), fehler("profil-version = 1\nprofil-name = Beispiel-KV\r\r\n"));
        // eine unlesbare Zeile vor dem ersten Abschnitt: die Kopfangabe wird nicht zusaetzlich als fehlend gemeldet
        assertEquals(List.of("1:UNGUELTIGES_ZEICHEN", "2:ZEILE_UNVERSTAENDLICH"), fehler("\r\r\nfoo\n"));
    }

    /**
     * Die Pruefung stimmt mit dem strengen JDK-Dekodierer ueberein: Eine Bytefolge ohne LF ist genau dann gueltig,
     * wenn das JDK sie meldungsfrei dekodiert und kein Steuerzeichen (ausser Tabulator) entsteht; der dekodierte Text
     * ist gleich.
     */
    @Test
    void utf8Pruefung_stimmtMitDemJdkDekodiererUeberein() throws CharacterCodingException {
        Random zufall = new Random(7_002_026L);
        int gueltig = 0;
        int ungueltig = 0;
        for (int lauf = 0; lauf < 60_000; lauf++) {
            int laenge = 1 + zufall.nextInt(6);
            byte[] d = new byte[laenge];
            for (int i = 0; i < laenge; i++) {
                int art = zufall.nextInt(10);
                int wert;
                if (art < 3) {
                    wert = 0x80 + zufall.nextInt(0x40);
                } else if (art < 5) {
                    wert = 0xC0 + zufall.nextInt(0x40);
                } else if (art < 8) {
                    wert = 0x20 + zufall.nextInt(0x60);
                } else {
                    wert = zufall.nextInt(256);
                }
                if (wert == 0x0A) {
                    wert = 0x41;
                }
                d[i] = (byte) wert;
            }
            String jdk;
            try {
                jdk = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(d)).toString();
            } catch (CharacterCodingException e) {
                jdk = null;
            }
            boolean jdkOk = jdk != null && jdk.codePoints().noneMatch(
                    cp -> cp != '\t' && Character.getType(cp) == Character.CONTROL);
            StringBuilder aus = new StringBuilder();
            boolean ok = ProfilLeser.dekodiere(d, 0, d.length, aus);
            assertEquals(jdkOk, ok, "Lauf " + lauf);
            if (ok) {
                assertTrue(jdk.equals(aus.toString()), "Text Lauf " + lauf);
                gueltig++;
            } else {
                ungueltig++;
            }
        }
        assertTrue(gueltig > 5_000 && ungueltig > 5_000, "beide Ausgaenge kommen vor");
    }

    @Test
    void utf8Pruefung_alleZweiUndDreiByteFolgenStimmenMitDemJdkDekodiererUeberein() throws CharacterCodingException {
        for (int a = 0x80; a < 0x100; a++) {
            for (int b2 = 0; b2 < 0x100; b2++) {
                for (int c : new int[] {0x41, 0x80, 0x9F, 0xA0, 0xBF, 0xC0}) {
                    byte[] d = {(byte) a, (byte) b2, (byte) c};
                    String jdk;
                    try {
                        jdk = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(d)).toString();
                    } catch (CharacterCodingException e) {
                        jdk = null;
                    }
                    boolean jdkOk = jdk != null && jdk.codePoints().noneMatch(
                            cp -> cp != '\t' && Character.getType(cp) == Character.CONTROL);
                    boolean ok = ProfilLeser.dekodiere(d, 0, 3, new StringBuilder());
                    if (jdkOk != ok) {
                        throw new AssertionError("Abweichung bei Folge " + a + " " + b2 + " " + c);
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ Zeilennummern

    @Test
    void zeilennummernZaehlenAb1_leerzeilenUndKommentareZaehlenMit() {
        String text = zeilen("profil-version = 1", "", "# a", "profil-name = Beispiel-KV", "", "[A]", "wort = Abcde",
                "", "foo = x");
        assertEquals(List.of("9:UNBEKANNTER_SCHLUESSEL"), fehler(text));
        assertEquals(List.of("9:UNBEKANNTER_SCHLUESSEL"), fehler(text.replace("\n", "\r\n")));
    }

    @Test
    void eineDateiMitBomZaehltDieErsteZeileAbDemBom() {
        byte[] daten = bytes(bytes(0xEF, 0xBB, 0xBF), utf8("foo = x\n" + KOPF));
        assertEquals(List.of("1:UNBEKANNTER_SCHLUESSEL"), fehlerListe(lesen(daten)));
    }

    @Test
    void einBomInDerDateiMitteIstEinZeichen_keinBom() {
        byte[] daten = bytes(utf8(KOPF + "[A]\nwort = Abcde\n# "), bytes(0xEF, 0xBB, 0xBF), utf8("\n"));
        assertEquals(ProfilZustand.Art.GELADEN, lesen(daten).art());
        byte[] zweimal = bytes(bytes(0xEF, 0xBB, 0xBF, 0xEF, 0xBB, 0xBF), utf8(KOPF));
        assertEquals(List.of("1:UNBEKANNTER_SCHLUESSEL"), fehlerListe(lesen(zweimal)));
    }

    // ------------------------------------------------------------------ bekannte Grenzen (AK-60)

    /** G-1: Es gibt nur die Arten wort, praefix, muster; keine regulaeren Ausdruecke, keine Domaene. */
    @Test
    void bekannteGrenze_g1_nurWortPraefixMuster_keinRegex_keineDomaene() {
        assertEquals(List.of("5:UNBEKANNTER_SCHLUESSEL"), fehler(mitOption("regex = ab+c")));
        assertEquals(List.of("5:UNBEKANNTER_SCHLUESSEL"), fehler(mitOption("regulaer = ab+c")));
        assertEquals(List.of("4:UNGUELTIGER_EINTRAG"), fehler(mitEintrag("muster = (a+)+b")));
        assertEquals(List.of("4:UNGUELTIGER_EINTRAG"), fehler(mitEintrag("muster = ab+")));
        assertEquals(List.of("4:UNGUELTIGER_EINTRAG"), fehler(mitEintrag("muster = [A-Z]*x")));
        assertEquals(List.of("5:ART_NICHT_UNTERSTUETZT"), fehler(mitOption("domaene = KVBSP")));
    }

    /** G-2: Eintraege sind ganze Einzelwoerter; ein Eintrag mit Leerzeichen ist nicht moeglich. */
    @Test
    void bekannteGrenze_g2_keinEintragMitLeerzeichen() {
        assertEquals(List.of("4:UNGUELTIGER_EINTRAG"), fehler(mitEintrag("wort = Arvis Pro")));
        assertEquals(List.of("4:UNGUELTIGER_EINTRAG"), fehler(mitEintrag("praefix = Arvis P")));
        assertEquals(List.of("4:UNGUELTIGER_EINTRAG"), fehler(mitEintrag("muster = Arvis *")));
        assertEquals(List.of("4:UNGUELTIGER_EINTRAG"), fehler(mitEintrag("wort = Arvis\tPro")));
        assertEquals(List.of("5:UNGUELTIGER_OPTIONSWERT"), fehler(mitOption("ausser = Arvis Pro")));
        assertEquals(List.of("5:UNGUELTIGER_OPTIONSWERT"), fehler(mitOption("kontext = Arvis Pro")));
    }

    /** G-13: Keine Kommentare am Zeilenende; das Rautenzeichen im Muster ist eine Ziffer, sonst ein Fehler. */
    @Test
    void bekannteGrenze_g13_keineKommentareAmZeilenende() {
        assertEquals(List.of("4:UNGUELTIGER_EINTRAG"), fehler(mitEintrag("wort = ArvisPro # Programm")));
        assertEquals(List.of("4:UNGUELTIGER_EINTRAG"), fehler(mitEintrag("praefix = svc_ # Konten")));
        assertEquals(List.of("5:UNGUELTIGER_OPTIONSWERT"), fehler(mitOption("stufe = sicher # fest")));
        assertEquals(List.of("5:UNGUELTIGER_OPTIONSWERT"), fehler(mitOption("kontext = Schema # Datenbank")));
        assertEquals(List.of("4:UNGUELTIGER_EINTRAG"), fehler(mitEintrag("wort = Arvis#Pro")));
        assertEquals(List.of("3:ZEILE_UNVERSTAENDLICH", "4:EINTRAG_VOR_ABSCHNITT"),
                fehler(datei("[PROGRAMM] # Abschnitt", "wort = Abcde")));
        assertEquals(ProfilZustand.Art.GELADEN, lesen(mitEintrag("muster = AB#")).art());
    }

    /** G-14: Jeder Fehler sperrt den Scan; ein einzelner Tippfehler in einem unwichtigen Abschnitt lehnt alles ab. */
    @Test
    void bekannteGrenze_g14_einEinzelnerTippfehlerLehntDieGanzeDateiAb() {
        ProfilZustand z = lesen(datei("[A]", "wort = Abcde", "[B]", "wort = Fghij", "[C]", "stufee = sicher",
                "wort = Klmno"));
        assertEquals(ProfilZustand.Art.FEHLERHAFT, z.art());
        assertEquals(List.of("8:UNBEKANNTER_SCHLUESSEL"), fehlerListe(z));
        assertEquals(List.of(), z.abschnitte());
        assertEquals(Map.of(), z.anzeigenamen());
        assertThrows(IllegalStateException.class, z::erkenner);
    }
}
