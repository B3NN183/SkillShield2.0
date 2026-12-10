package de.skillshield.app.paket;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Eingefrorener Stand des Referenz-Tickets (einsatzreife T-1, AK-48; ab Abnahme von T-1 nicht mehr aendern; einmal
 * geaendert durch telefonnummern-erkennung T-4 mit ausdruecklicher Freigabe des Nutzers: Fund der Rufnummer
 * {@code TELEFON[114,127)} in drei Listen, Rufnummer aus den Handarbeitslisten genommen; ein zweites Mal durch
 * personennamen-erkennung T-4 mit Freigabe der Hauptsitzung nach dem Auftrag des Nutzers, Freigabepunkt 2: Fund des
 * Namens {@code NAME[62,75)0.85:name-rolle} in drei Listen, Name aus den Handarbeitslisten genommen). Die
 * Fundlisten sind aus den eingefrorenen Tests der Vorgaenger abgeleitet ({@code ServerReferenzTicketTest}: sieben
 * Funde von heute, zwei Verbindungsfunde, zehn Profil-Funde; {@code BegriffeReferenzTicketTest}: neun Funde, ein
 * Programm-Fund) und in T-1 gegen das heutige Produkt gemessen ({@code ReferenzTicketStandTest}); jeder Eintrag hat
 * die Form {@code TYP[start,ende)konfidenz:quelle}, nie einen Fundwert. Dieselben Listen erwartet der Agent im Fenster
 * (T-5) und {@code ReferenzTicketStandTest} am Ende (T-7); eine Abweichung ist ein Fehlschlag und nur durch
 * ausdrueckliche Freigabe des Nutzers loesbar.
 *
 * <p>Die Werte der Pflichtliste (AK-26) stehen nur hier; kein anderer Test schreibt sie aus. Zwei Werte stehen nicht
 * als Zeichenkette im Quelltext, sondern werden dem Ticket entnommen (die E-Mail-Adresse aus der Klammer der
 * Meldezeile, die Rufnummer nach {@code Tel. }): Der Testdaten-Waechter erlaubt im Quelltext nur reservierte Domains
 * und keine lange Ziffernfolge; das Ticket selbst liegt als Ressource im Kern. Alles ist erfunden. Das Ticket kommt
 * nie ins Paket.
 */
final class ReferenzTicketStand {

    /** Ort der Testfassung relativ zum Modulordner; steht vor den Listen, weil ihre Initialisierung es liest. */
    private static final Path TICKET = Path.of("..", "skillshield-core", "src", "test", "resources", "de",
            "skillshield", "core", "geheimnis", "referenz-ticket.txt");

    /**
     * Fundliste ohne Profil: die neun Funde des Standard-Scanners vor dem Feature telefonnummern-erkennung plus der
     * Fund der Rufnummer (Umgestellt durch telefonnummern-erkennung T-4 mit ausdruecklicher Freigabe des Nutzers,
     * Freigabepunkt 2: der Eintrag {@code TELEFON[114,127)} ist neu, die neun anderen sind unveraendert) plus der
     * Fund des Namens (Umgestellt durch personennamen-erkennung T-4, Freigabepunkt 2: der Eintrag
     * {@code NAME[62,75)} ist neu, die zehn anderen sind unveraendert; elf Funde).
     */
    static final List<String> OHNE_PROFIL = List.of(
            "NAME[62,75)0.85:name-rolle",
            "EMAIL[77,106)0.95:email",
            "TELEFON[114,127)0.9:telefon-kontext",
            "PFAD[291,334)0.95:pfad-unc",
            "IP[419,429)0.85:ipv4",
            "PFAD[443,475)0.95:pfad-laufwerk",
            "PFAD[480,504)0.9:pfad-unix",
            "HOST[553,576)0.95:jdbc-host",
            "DBDIENST[582,589)0.95:jdbc-dienst",
            "PASSWORT[673,684)0.95:passwort-kontext",
            "URL[691,744)0.95:url");

    /**
     * Fundliste mit Profil B der Vorgaenger ({@code profil-b.txt}, Regeln des Beispielprofils): einundzwanzig Funde,
     * die elf von {@link #OHNE_PROFIL} und zehn Profil-Funde (vor telefonnummern-erkennung T-4: neunzehn, ohne den
     * TELEFON-Fund; vor personennamen-erkennung T-4 zwanzig, ohne den NAME-Fund; beide mit Freigabe umgestellt). Das
     * Beispielprofil aus T-4 muss dieselbe Liste liefern.
     */
    static final List<String> BEISPIELPROFIL = List.of(
            "NAME[62,75)0.85:name-rolle",
            "EMAIL[77,106)0.95:email",
            "TELEFON[114,127)0.9:telefon-kontext",
            "ROLLE[170,192)0.8:profil-muster",
            "GRUPPE[204,223)0.95:profil-praefix",
            "PROGRAMM[261,269)0.95:profil-wort",
            "PFAD[291,334)0.95:pfad-unc",
            "KONTO[389,403)0.95:profil-praefix",
            "HOST[408,417)0.8:profil-praefix",
            "IP[419,429)0.85:ipv4",
            "PFAD[443,475)0.95:pfad-laufwerk",
            "PFAD[480,504)0.9:pfad-unix",
            "HOST[509,520)0.8:profil-praefix",
            "HOST[553,576)0.95:jdbc-host",
            "DBDIENST[582,589)0.95:jdbc-dienst",
            "SCHEMA[598,607)0.8:profil-wort",
            "TABELLE[617,631)0.8:profil-muster",
            "KONTO[657,671)0.95:profil-praefix",
            "PASSWORT[673,684)0.95:passwort-kontext",
            "URL[691,744)0.95:url",
            "GRUPPE[761,784)0.95:profil-praefix");

    /**
     * Fundliste ohne Profil, nachdem {@link #GEMERKT} gemerkt wurde: die elf Funde von {@link #OHNE_PROFIL} plus ein
     * PROGRAMM-Fund (vor telefonnummern-erkennung T-4: neun plus einer, ohne den TELEFON-Fund; vor
     * personennamen-erkennung T-4: zehn plus einer, ohne den NAME-Fund).
     */
    static final List<String> MIT_ARVISPRO = List.of(
            "NAME[62,75)0.85:name-rolle",
            "EMAIL[77,106)0.95:email",
            "TELEFON[114,127)0.9:telefon-kontext",
            "PROGRAMM[261,269)0.95:eigener-begriff",
            "PFAD[291,334)0.95:pfad-unc",
            "IP[419,429)0.85:ipv4",
            "PFAD[443,475)0.95:pfad-laufwerk",
            "PFAD[480,504)0.9:pfad-unix",
            "HOST[553,576)0.95:jdbc-host",
            "DBDIENST[582,589)0.95:jdbc-dienst",
            "PASSWORT[673,684)0.95:passwort-kontext",
            "URL[691,744)0.95:url");

    /** Das Wort, das im Ablauf als Programm gemerkt wird (AK-30). */
    static final List<String> GEMERKT = List.of("ArvisPro");

    /** Die Pflichtliste des Schutzes (AK-26): Der Text fuer die KI enthaelt keinen dieser zwanzig Werte. */
    static final List<String> PFLICHT_SCHUTZ = List.of(
            ausTicketKlammer(),
            "Thomas Kr" + (char) 0xFC + "ger",
            ausTicketRufnummer(),
            "KVBSP\\tkrueger",
            "ABR_Sachbearbeitung_RW",
            "GG-ABR-Export-Lesen",
            "GG-ABR-Export-Schreiben",
            "ArvisPro",
            "\\\\srv-fs02.kvbsp.local",
            "svc_abr_export",
            "SRV-APP07",
            "dbsrv-ora01",
            "192.0.2.47",
            "D:\\Apps\\ArvisPro\\logs\\export.log",
            "/var/log/arvis/batch.log",
            "ABRPROD",
            "ABR_STAGE",
            "T_EXPORT_QUEUE",
            "Sommer2026!",
            "wiki.kvbsp.local");

    /**
     * Die Fachbegriffe, die in jeder Fassung unveraendert stehen bleiben (AK-27, neunzehn Werte). Geprueft wird
     * wie in den Vorgaengern das erste Vorkommen: Es darf von keinem Fund beruehrt sein ({@code Export} steht frei im
     * Satz, im Pfad am Ende gehoert es zum Pfad-Fund).
     */
    static final List<String> FACHBEGRIFFE = List.of("Ticket #48213", "Version 4.2", "CHG0012345", "Export",
            "Abrechnungsexport", "Dienst neu gestartet", "Berechtigungsfehler", "Benutzer", "Rolle", "AD-Gruppe",
            "Schema", "Tabelle", "Verbindung", "Doku", "L" + (char) 0xF6 + "sung", "Update",
            "Tempor" + (char) 0xE4 + "res Passwort f" + (char) 0xFC + "r", "jdbc:oracle:thin:@", ":1521");

    /**
     * Handarbeit ohne Profil (P-6): Diese Pflichtwerte bleiben ohne Profil im Text fuer die KI stehen und muessen vom
     * Test von Hand markiert werden (Name, Benutzer, Rolle, zwei Gruppen, Konto, Server, Datenbankserver, Schema,
     * Tabelle). {@link #GEMERKT} kommt dazu (gemerkt statt markiert). Gemessen in T-1; die Rufnummer ist seit
     * telefonnummern-erkennung T-4 ein Fund und steht nicht mehr in der Liste (Umgestellt mit Freigabe des Nutzers;
     * vorher stand sie hinter dem Namen). Auch der Name steht seit personennamen-erkennung T-4 nicht mehr in der Liste:
     * er ist ein NAME-Fund (Umgestellt mit Freigabe der Hauptsitzung, Freigabepunkt 2).
     */
    static final List<String> HANDARBEIT_OHNE_PROFIL = List.of(
            "KVBSP\\tkrueger",
            "ABR_Sachbearbeitung_RW",
            "GG-ABR-Export-Lesen",
            "GG-ABR-Export-Schreiben",
            "svc_abr_export",
            "SRV-APP07",
            "dbsrv-ora01",
            "ABR_STAGE",
            "T_EXPORT_QUEUE");

    /**
     * Handarbeit mit dem Beispielprofil (AK-26 b): nur der Benutzer bleibt stehen (seit telefonnummern-erkennung T-4
     * ohne die Rufnummer, die jetzt ein Fund ist, seit personennamen-erkennung T-4 ohne den Namen, der jetzt ein
     * NAME-Fund ist; beide Umstellungen mit Freigabe).
     */
    static final List<String> HANDARBEIT_MIT_PROFIL = List.of(
            "KVBSP\\tkrueger");

    /** Zahl der Bytes des Tickets (UTF-8, LF). */
    static final int TICKET_BYTES = 854;

    /** SHA-256 des Tickets (UTF-8, LF), Kleinbuchstaben. */
    static final String TICKET_SHA256 = "547955f8e55e2855616ad2ebd0861ca47ecfac9d6f7dbeea274b4c71df259fb0";

    private ReferenzTicketStand() {
    }

    /**
     * Das Referenz-Ticket (Testfassung) aus den Ressourcen des Kerns, strikt als UTF-8 gelesen, Zeilenenden als LF.
     * Der Pfad ist relativ zum Modulordner {@code skillshield-app} (Arbeitsverzeichnis der Tests).
     *
     * @throws IllegalStateException wenn die Datei fehlt oder kein UTF-8 ist (ohne Inhalt in der Meldung)
     */
    static String ticket() {
        try {
            return lfUtf8(Files.readAllBytes(TICKET));
        } catch (IOException e) {
            // Umgestellt durch einsatzreife T-5 (Entscheidung der Hauptsitzung, R5): In der zweiten JVM der
            // Hauptprobe (Arbeitsordner = Probeordner) gibt es den relativen Pfad nicht; dort liegt das Ticket als
            // Ressource in der agent.jar. Die Listen und das Verhalten im Modulordner bleiben unveraendert.
            return ausRessource();
        }
    }

    /** Name der Ressource in der {@code agent.jar} (gleicher Inhalt wie die Testfassung, UTF-8, LF). */
    static final String RESSOURCE = "/referenz-ticket.txt";

    private static String ausRessource() {
        try (InputStream in = ReferenzTicketStand.class.getResourceAsStream(RESSOURCE)) {
            if (in == null) {
                throw new IllegalStateException("Referenz-Ticket nicht lesbar");
            }
            return lfUtf8(in.readAllBytes());
        } catch (IOException e) {
            throw new IllegalStateException("Referenz-Ticket nicht lesbar");
        }
    }

    /**
     * Dekodiert strikt als UTF-8 und bringt Zeilenenden auf LF (so liest der Pruefstand der Vorgaenger).
     *
     * @throws IllegalStateException wenn die Bytes kein gueltiges UTF-8 sind (ohne Inhalt in der Meldung)
     */
    static String lfUtf8(byte[] daten) {
        try {
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(daten)).toString()
                    .replace("\r\n", "\n");
        } catch (CharacterCodingException e) {
            throw new IllegalStateException("kein gueltiges UTF-8");
        }
    }

    /** Die E-Mail-Adresse in der Klammer der Meldezeile. */
    private static String ausTicketKlammer() {
        String t = ticket();
        return t.substring(t.indexOf('(') + 1, t.indexOf(')'));
    }

    /** Die Rufnummer: der Rest der Zeile nach {@code Tel. }. */
    private static String ausTicketRufnummer() {
        String t = ticket();
        int von = t.indexOf("Tel. ") + "Tel. ".length();
        return t.substring(von, t.indexOf('\n', von));
    }
}
