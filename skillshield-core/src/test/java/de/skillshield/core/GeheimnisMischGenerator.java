package de.skillshield.core;

import static de.skillshield.core.SynthetischeGeheimnisse.P1;
import static de.skillshield.core.SynthetischeGeheimnisse.P2;
import static de.skillshield.core.SynthetischeGeheimnisse.P3;
import static de.skillshield.core.SynthetischeGeheimnisse.P6;
import static de.skillshield.core.SynthetischeGeheimnisse.P7;
import static de.skillshield.core.SynthetischeGeheimnisse.P_DOLLAR;
import static de.skillshield.core.SynthetischeGeheimnisse.T;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Mischgenerator (Plan geheimnisse-erkennung, Kapitel 7.2, T-9; Anforderung AK-31): 100 000 Texte (fester Seed) aus
 * Bausteinen der bestehenden Erkenner (Pfade aller Formen, URLs mit und ohne Zugangsdaten, E-Mail-Adressen, IPv4,
 * KV-Nummern mit Kontextwort aus {@link SynthetischeKvNummern}) und Geheimnis-Kontexten direkt davor, dahinter,
 * darin und teilweise ueberlappend. Der Generator liefert nur Texte, keine erwarteten Funde: Der Differenztest
 * ({@code GeheimnisDifferenzTest}) prueft je Text, dass jeder Fund von {@code ALT} unveraendert bleibt und jeder
 * weitere Fund ein Geheimnis-Fund ist, der keinen Fund von {@code ALT} ueberlappt.
 *
 * <p>Anordnungen je Text (gleichverteilt gewaehlt): Geheimnis vor dem Bestandsbaustein, dahinter, im Baustein
 * (Zugangsdaten und Parameter in URLs, Passwort im Pfad), Geheimnis-Kontext unmittelbar an den Baustein geklebt
 * (Ueberlappung: der Kontext steht vor dem Baustein ohne Leerraum, der Wert beginnt mit dem Baustein, oder der Wert
 * schliesst unmittelbar an) und mehrere Bausteine und Geheimnisse in mehreren Zeilen.
 *
 * <p>Alle Werte stammen aus {@link SynthetischeGeheimnisse} (JWT, PEM und Praefix-Token entstehen dort zur Laufzeit
 * aus Teilen), alle Hosts, Adressen und Netze sind reserviert (Endung {@code .example}, Dokumentationsnetze). Die
 * KV-Nummern entstehen rechnerisch zur Laufzeit. Der Generator ist deterministisch; Seed und Reihenfolge der
 * Zufallsaufrufe sind eingefroren, sobald der Differenztest die Endzahlen festhaelt.
 */
final class GeheimnisMischGenerator {

    /** Fester Seed der Mischmenge. */
    static final long SEED = 20261128L;

    /** Zahl der Texte der Mischmenge (Plan Kapitel 7.2). */
    static final int ANZAHL = 100_000;

    private static final List<String> SEGMENTE = List.of("Temp", "Users", "svc_x", "Logs", "App", "Daten", "Config",
            "Backup", "Skripte", "Dienste");
    private static final List<String> DATEIEN = List.of("x.log", "a.cfg", "b.ini", "c.txt", "d.xml", "e.json");
    private static final List<String> HOSTS = List.of("host.example", "srv01.kvbsp.local",
            "db-ora01.kv-beispiel.example", "intranet.example", "wiki.kvbsp.local");
    private static final List<String> NETZE = List.of("192.0.2.", "198.51.100.", "203.0.113.");
    private static final List<String> TRENNER = List.of(" ", " ", " ", "\n", ", ", " und ", " - ", ": ", "\t", "");
    private static final List<String> KONTEXTE_PASSWORT = GeheimnisPositivGenerator.PASSWORT_KONTEXTE;
    private static final List<String> KONTEXTE_TOKEN = GeheimnisPositivGenerator.TOKEN_KONTEXTE;

    private GeheimnisMischGenerator() {
    }

    /** Die {@link #ANZAHL} Texte mit dem Seed {@link #SEED}. */
    static List<String> texte() {
        return texte(SEED, ANZAHL);
    }

    /** {@code anzahl} Texte mit dem Seed {@code seed}. */
    static List<String> texte(long seed, int anzahl) {
        Random r = new Random(seed);
        List<String> liste = new ArrayList<>(anzahl);
        for (int i = 0; i < anzahl; i++) {
            liste.add(text(r));
        }
        return liste;
    }

    private static <E> E wahl(Random r, List<E> liste) {
        return liste.get(r.nextInt(liste.size()));
    }

    private static String text(Random r) {
        switch (r.nextInt(6)) {
            case 0:
                return geheimnis(r) + wahl(r, TRENNER) + bestand(r);
            case 1:
                return bestand(r) + wahl(r, TRENNER) + geheimnis(r);
            case 2:
                return darin(r);
            case 3:
                return geklebt(r);
            case 4:
                return bestand(r) + wahl(r, TRENNER) + geheimnis(r) + wahl(r, TRENNER) + bestand(r);
            default:
                return mehrzeilig(r);
        }
    }

    // ------------------------------------------------------------------ Anordnungen

    /** Geheimnis im Bestandsbaustein: Zugangsdaten und Parameter in URLs, Passwort im Pfad oder in der E-Mail. */
    private static String darin(Random r) {
        String host = wahl(r, HOSTS);
        String pfad = pfadTeil(r);
        switch (r.nextInt(8)) {
            case 0:
                return "https://svc_x:" + wert(r) + "@" + host + "/" + pfad;
            case 1:
                return "jdbc:postgresql://" + host + ":5432/db?user=svc_x&password=" + wert(r);
            case 2:
                return "http://" + host + "/api?token=" + T + "&x=1";
            case 3:
                return "C:\\Temp\\password=" + wert(r) + "\\" + wahl(r, DATEIEN);
            case 4:
                return "/var/lib/" + wahl(r, KONTEXTE_PASSWORT) + "=" + wert(r) + "/" + wahl(r, DATEIEN);
            case 5:
                return "pw=" + wert(r) + "@" + host;
            case 6:
                return "ftp://" + wahl(r, KONTEXTE_PASSWORT) + ":" + wert(r) + "@" + host + "/" + pfad + " "
                        + passwort(r);
            default:
                return "\\\\srv01\\freigabe\\" + wahl(r, KONTEXTE_PASSWORT) + ": " + wert(r) + "\\" + wahl(r, DATEIEN);
        }
    }

    /** Geheimnis-Kontext ohne Leerraum an den Baustein geklebt oder Wert, der mit dem Baustein beginnt oder endet. */
    private static String geklebt(Random r) {
        String b = bestand(r);
        switch (r.nextInt(8)) {
            case 0:
                return wahl(r, KONTEXTE_PASSWORT) + ":" + b;
            case 1:
                return wahl(r, KONTEXTE_PASSWORT) + ": " + b + " " + passwort(r);
            case 2:
                return wahl(r, KONTEXTE_TOKEN) + "=" + b;
            case 3:
                return "Passwort: " + wert(r) + "@" + wahl(r, HOSTS);
            case 4:
                return passwort(r) + b;
            case 5:
                return "Passwort: " + P2 + "/" + pfadTeil(r) + " " + b;
            case 6:
                return b + wahl(r, KONTEXTE_PASSWORT) + ": " + wert(r);
            default:
                return "Token: " + b + wahl(r, TRENNER) + token(r);
        }
    }

    private static String mehrzeilig(Random r) {
        int n = 2 + r.nextInt(4);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            if (i > 0) {
                sb.append(r.nextBoolean() ? "\n" : "\r\n");
            }
            sb.append(r.nextInt(3) == 0 ? geheimnis(r) : bestand(r));
            if (r.nextInt(3) == 0) {
                sb.append(wahl(r, TRENNER)).append(geheimnis(r));
            }
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ Bestandsbausteine

    private static String pfadTeil(Random r) {
        return wahl(r, SEGMENTE) + "/" + wahl(r, SEGMENTE) + "/" + wahl(r, DATEIEN);
    }

    private static String bestand(Random r) {
        switch (r.nextInt(14)) {
            case 0:
                return "C:\\" + wahl(r, SEGMENTE) + "\\" + wahl(r, SEGMENTE) + "\\" + wahl(r, DATEIEN);
            case 1:
                return "\\\\" + wahl(r, HOSTS) + "\\" + wahl(r, SEGMENTE) + "\\" + wahl(r, DATEIEN);
            case 2:
                return "/" + wahl(r, List.of("var", "etc", "opt", "home")) + "/" + pfadTeil(r);
            case 3:
                return "~/" + wahl(r, SEGMENTE) + "/" + wahl(r, DATEIEN);
            case 4:
                return "%APPDATA%\\" + wahl(r, SEGMENTE) + "\\" + wahl(r, DATEIEN);
            case 5:
                return "https://" + wahl(r, HOSTS) + "/" + pfadTeil(r);
            case 6:
                return "https://svc_x:" + wert(r) + "@" + wahl(r, HOSTS) + "/";
            case 7:
                return "ftp://" + wahl(r, HOSTS) + "/" + wahl(r, DATEIEN);
            case 8:
                return "svc_x@" + wahl(r, HOSTS);
            case 9:
                return wahl(r, NETZE) + (1 + r.nextInt(254));
            case 10:
                return "LANR " + SynthetischeKvNummern.bildeLanr(r);
            case 11:
                return "IK: " + SynthetischeKvNummern.bildeIk(r);
            case 12:
                return "BSNR " + SynthetischeKvNummern.bildeBsnr(r) + ", KVNR " + SynthetischeKvNummern.zufallsKvnr(r);
            default:
                return "file:///C:/" + wahl(r, SEGMENTE) + "/" + wahl(r, DATEIEN);
        }
    }

    // ------------------------------------------------------------------ Geheimnis-Kontexte

    private static String wert(Random r) {
        switch (r.nextInt(8)) {
            case 0:
                return P1;
            case 1:
                return P2;
            case 2:
                return P3;
            case 3:
                return P6;
            case 4:
                return P7;
            case 5:
                return P_DOLLAR;
            default:
                return SynthetischeGeheimnisse.mischwert(6 + r.nextInt(20));
        }
    }

    private static String passwort(Random r) {
        switch (r.nextInt(8)) {
            case 0:
                return wahl(r, KONTEXTE_PASSWORT) + ": " + wert(r);
            case 1:
                return wahl(r, KONTEXTE_PASSWORT) + "=" + wert(r);
            case 2:
                return "\"" + wahl(r, KONTEXTE_PASSWORT) + "\": \"" + wert(r) + "\"";
            case 3:
                return "Passwort ist " + wert(r);
            case 4:
                return "| Passwort | " + wert(r) + " |";
            case 5:
                return "<password>" + wert(r) + "</password>";
            case 6:
                return "Passwort f" + (char) 0xFC + "r svc_x: " + wert(r);
            default:
                return "Passwort:\n" + wert(r);
        }
    }

    private static String token(Random r) {
        switch (r.nextInt(6)) {
            case 0:
                return wahl(r, KONTEXTE_TOKEN) + ": " + T;
            case 1:
                return "Authorization: Bearer " + T;
            case 2:
                return SynthetischeGeheimnisse.jwt();
            case 3:
                return SynthetischeGeheimnisse.praefixToken(wahl(r, SynthetischeGeheimnisse.praefixe()));
            case 4:
                return SynthetischeGeheimnisse.pemBlock(wahl(r, SynthetischeGeheimnisse.pemPrivateArten()),
                        r.nextBoolean() ? "\n" : "\r\n", r.nextBoolean());
            default:
                return "Secret ist " + T;
        }
    }

    private static String verbindung(Random r) {
        switch (r.nextInt(6)) {
            case 0:
                return "Server=a;Pwd=" + wert(r) + ";Database=b";
            case 1:
                return "Server=a;AccountKey=" + T + ";";
            case 2:
                return "sqlplus scott/" + wert(r) + "@ORCL";
            case 3:
                return "--password " + wert(r);
            case 4:
                return "--password=" + wert(r);
            default:
                return "<add key=\"Password\" value=\"" + wert(r) + "\" />";
        }
    }

    private static String geheimnis(Random r) {
        switch (r.nextInt(3)) {
            case 0:
                return passwort(r);
            case 1:
                return token(r);
            default:
                return verbindung(r);
        }
    }
}
