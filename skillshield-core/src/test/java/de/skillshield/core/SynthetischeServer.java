package de.skillshield.core;

import java.util.List;

/**
 * Zentrale Testdaten fuer Server, Hosts, Verbindungsziele und IPv6 (Plan server-hosts-erkennung, Kapitel 6.2;
 * Anforderung D-16, AK-52). Alle Namen und Adressen sind erfunden:
 * <ul>
 * <li>Hostnamen nur mit den Endungen aus D-16 ({@code .local}, {@code .intern}, {@code .lan}, {@code .corp},
 * {@code .internal}, {@code .example}, {@code .invalid}, {@code .test}) und dem erfundenen Domaenennamen
 * {@code kvbsp};</li>
 * <li>IPv6 nur aus {@code 2001:db8::/32} (RFC 3849) oder {@code fe80::/10};</li>
 * <li>Beispielpasswoerter nur ueber {@link SynthetischeGeheimnisse#P1} und {@link SynthetischeGeheimnisse#P3}.</li>
 * </ul>
 *
 * <p>Das {@code @}-Zeichen steht getrennt in {@link #AT}, damit keine E-Mail-aehnliche Zeichenfolge im Quelltext
 * steht (Waechter {@code TestdatenSynthetischTest}); der Waechter {@code ServerKorpusWaechterTest} prueft diese Datei
 * mit. Keine Ziffernfolge ab neun Stellen. Lange Ketten (AK-7) und Generatordaten entstehen zur Laufzeit.
 *
 * <p>Ab Abnahme von T-1 eingefroren; es sind nur Ergaenzungen erlaubt.
 */
public final class SynthetischeServer {

    /** Das {@code @}-Zeichen, getrennt gehalten. */
    public static final String AT = "@";

    /** Die erfundene interne Domaene. */
    public static final String DOMAENE = "kvbsp.local";

    /** Das {@code <FQDN>} der Anforderung: der Server des Referenz-Tickets. */
    public static final String FQDN = "dbsrv-ora01." + DOMAENE;

    /** Der Kurzname des Servers (Profil-Praefix {@code dbsrv-}). */
    public static final String KURZNAME = "dbsrv-ora01";

    /** Der Dienstname des Referenz-Tickets. */
    public static final String DIENST = "ABRPROD";

    /** Die Verbindungsangabe des Referenz-Tickets ohne den Rest der Zeile (AK-11). */
    public static final String JDBC_REFERENZ = "jdbc:oracle:thin:" + AT + FQDN + ":1521/" + DIENST;

    /** Das Beispielpasswort des Referenz-Tickets (Verweis). */
    public static final String P1 = SynthetischeGeheimnisse.P1;

    /** Das zweite Beispielpasswort (Verweis). */
    public static final String P3 = SynthetischeGeheimnisse.P3;

    /** IPv6, volle Form aus dem Dokumentationsnetz (AK-23). */
    public static final String IPV6_VOLL = "2001:db8:85a3:0:0:8a2e:370:7334";

    /** IPv6, verkuerzte Form aus dem Dokumentationsnetz (AK-23). */
    public static final String IPV6_KURZ = "2001:db8::1";

    /** IPv6, Link-Local (AK-23). */
    public static final String IPV6_LINK_LOCAL = "fe80::1";

    /** Die fuenf internen Suffixe der Anforderung D-4. */
    public static final List<String> SUFFIXE = List.of("local", "intern", "lan", "corp", "internal");

    private SynthetischeServer() {
    }

    /** Das Referenz-Ticket (Kern-Testressource, LF-normalisiert). */
    public static String ticket() {
        return SynthetischeGeheimnisse.korpusText("referenz-ticket.txt");
    }

    /** Ein Hostname {@code rechner.kvbsp.<suffix>}, zum Beispiel fuer die Suffixfaelle von AK-2. */
    public static String host(String rechner, String suffix) {
        return rechner + ".kvbsp." + suffix;
    }
}
