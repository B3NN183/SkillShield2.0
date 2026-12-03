/**
 * Erkennung von Servern, Hosts, Verbindungszielen und IPv6 (Feature server-hosts-erkennung, Endstand T-7).
 *
 * <p>Das Paket enthaelt {@link de.skillshield.core.recognizer.server.ServerTypen} (Typen {@code HOST} und
 * {@code DBDIENST}, Einordnungspruefungen), den {@link de.skillshield.core.recognizer.server.Ipv6Recognizer} (Typ
 * {@code IP}, Quelle {@code ipv6}) und den {@link de.skillshield.core.recognizer.server.ServerRecognizer} mit der
 * FQDN-Regel (D-4), der Oracle-Regel (D-6) und der ODBC/ADO-Regel (D-7), dazu den Wert-Test (D-8) und die
 * Zeichenklassen. Alle Regeln lesen den Text linear von Hand, ohne regulaeren Ausdruck.
 *
 * <p><b>Entscheidungen der Anforderung (Kurzfassung):</b>
 * <ul>
 * <li>D-4: freier FQDN: Namenskette aus mindestens drei Labels, letztes Label eines der internen Suffixe
 * ({@code local}, {@code intern}, {@code lan}, {@code corp}, {@code internal}), Buchstabe im ersten Label, hoechstens
 * 253 Zeichen, Grenzen davor und dahinter; Konfidenz 0,90, Quelle {@code fqdn} ({@code FqdnRegel}).</li>
 * <li>D-5: Kein Hostname nach Kontextwort ohne Profil; Kurznamen ({@code srv-}, {@code dbsrv-}) gehen ueber das
 * Profil.</li>
 * <li>D-6: Oracle-Verbindungsziel hinter den Ankern {@code jdbc:oracle:thin:}, {@code jdbc:oracle:oci:},
 * {@code sqlplus}, {@code sqlldr}, {@code expdp}, {@code impdp}, {@code connect}, {@code conn}; der Port ist Pflicht;
 * Host und Dienst je ein Fund, Konfidenz 0,95, Quellen {@code jdbc-host} und {@code jdbc-dienst}
 * ({@code OracleRegel}).</li>
 * <li>D-7: ODBC/ADO-Zeichenfolge: Host-Schluessel {@code Server}, {@code Data Source}, {@code Host}, Dienst-Schluessel
 * {@code Database}, {@code Initial Catalog}, nur mit mindestens einem zweiten Paar in der Zeile; Konfidenz 0,90,
 * Quellen {@code odbc-host} und {@code odbc-dienst} ({@code OdbcRegel}).</li>
 * <li>D-8: Wert-Test fuer Host und Dienst (Platzhalter, Variablen, {@code localhost}, IPv4, Standardnamen, Zeichen
 * ausserhalb der Menge: kein Fund) ({@code ServerWerttest}).</li>
 * <li>D-9: IPv6: volle Form 0,90, verkuerzte Form 0,85, Quelle {@code ipv6}.</li>
 * <li>D-10: Konfidenztabelle: fqdn 0,90; jdbc-host und jdbc-dienst 0,95; odbc-host und odbc-dienst 0,90; ipv6 0,90
 * (voll) und 0,85 (verkuerzt). Es gibt keine Stufe fraglich: Was die Regel nicht besteht, ist kein Fund.</li>
 * <li>D-11: Lueckenregel: Funde dieses Pakets veraendern nie einen Fund der uebrigen Erkenner. IPv6-Kandidaten
 * fuellen die Luecken des Ergebnisses ohne sie, Server-Kandidaten danach die Luecken darin; mit Profil haben sie
 * Vorrang vor Profil-Funden. Einzelheiten und Beweis stehen im Javadoc von
 * {@code de.skillshield.core.recognizer.TextScanner}. Im Erkenner gilt der Vorrang Oracle vor ODBC vor FQDN.</li>
 * <li>D-12: URLs, UNC-Pfade, E-Mail-Adressen und {@code jdbc:postgresql://} bleiben Funde des Bestands; die Oracle-Form
 * mit Punkt im Ziel bleibt ein EMAIL-Fund.</li>
 * </ul>
 *
 * <p><b>Bekannte Grenzen und ihre Tests</b> (je Grenze ein Test {@code bekannteGrenze_gN_...}; die Texte der Grenzen
 * stehen im Javadoc der jeweiligen Regel und in der Anforderung). Alle Tests liegen im Kern-Testbaum im Paket
 * {@code de.skillshield.core}, ausser {@code TextScannerServerStufenTest} und {@code ServerWerttestTest} (Unterpakete)
 * und {@code BeschriftungenTest} (Modul ui):
 * <table>
 * <caption>Grenze und Test</caption>
 * <tr><th>Grenze</th><th>Inhalt</th><th>Test</th></tr>
 * <tr><td>G-1</td><td>Server in URL, UNC-Pfad, Pfad, E-Mail, {@code jdbc:postgresql://} gehen im Bestandsfund auf</td>
 * <td>FqdnGrenzenTest, OracleGrenzenTest</td></tr>
 * <tr><td>G-2</td><td>Zwei-Label-Namen mit Suffix im freien Text kein Fund; in Verbindung schon</td>
 * <td>FqdnGrenzenTest, OdbcGrenzenTest</td></tr>
 * <tr><td>G-3</td><td>weitere Suffixe nicht erkannt, nicht im Profil erweiterbar</td>
 * <td>FqdnGrenzenTest, ServerProfilTest</td></tr>
 * <tr><td>G-4</td><td>ohne zweites Paar und Kurzname ohne Suffix kein Fund</td>
 * <td>OdbcGrenzenTest, FqdnGrenzenTest</td></tr>
 * <tr><td>G-5</td><td>Kurzname und FQDN haben verschiedene Platzhalter</td><td>ServerProfilTest</td></tr>
 * <tr><td>G-6</td><td>Oracle-Ziel ohne Port, TNS-Alias</td><td>OracleGrenzenTest</td></tr>
 * <tr><td>G-7</td><td>Instanz, Port, andere Schluessel und Formate</td><td>OdbcGrenzenTest</td></tr>
 * <tr><td>G-8</td><td>IPv6-Luecken, einzelner Doppelpunkt, {@code ab1::cd2}</td><td>Ipv6GrenzenTest</td></tr>
 * <tr><td>G-9</td><td>Zone, eingebettete IPv4, Literal, {@code ip6.arpa}</td><td>Ipv6GrenzenTest</td></tr>
 * <tr><td>G-10</td><td>Oracle-Form mit Punkt im Ziel bleibt EMAIL</td><td>OracleGrenzenTest</td></tr>
 * <tr><td>G-11</td><td>Profil-Anzeigename {@code HOST} ohne Wirkung</td><td>BeschriftungenTest (ui)</td></tr>
 * <tr><td>G-12</td><td>nur ASCII-Namen</td>
 * <td>FqdnGrenzenTest, OracleGrenzenTest, OdbcGrenzenTest</td></tr>
 * <tr><td>G-13</td><td>Wert an zweiter Stelle ohne Kontext bleibt stehen</td><td>OdbcGrenzenTest</td></tr>
 * <tr><td>G-13a</td><td>Bindestrich direkt hinter dem Suffix, {@code ...x} hinter Auslassung</td>
 * <td>FqdnGrenzenTest</td></tr>
 * <tr><td>G-14</td><td>Standardnamen und Platzhalter bleiben stehen</td>
 * <td>ServerWerttestTest, OdbcGrenzenTest, OracleGrenzenTest</td></tr>
 * <tr><td>G-15</td><td>IPv6 und Hostname ueberlappen: IPv6 bleibt, HOST nur ausserhalb</td>
 * <td>TextScannerServerStufenTest</td></tr>
 * <tr><td>G-16</td><td>ODBC-Wert in {@code {...}} mit {@code ;} darin wird am {@code ;} geteilt</td>
 * <td>OdbcGrenzenTest</td></tr>
 * <tr><td>G-16a</td><td>Host oder Dienst als letztes Paar vor {@code "}, Werte in Anfuehrungszeichen, Leerzeichen vor
 * dem Port</td><td>OdbcGrenzenTest</td></tr>
 * <tr><td>G-16b</td><td>{@code Data Source=host/dienst} ohne Port kein Fund</td><td>OdbcGrenzenTest</td></tr>
 * <tr><td>G-17</td><td>Oracle-TNS-Deskriptor nicht erfasst</td><td>OracleGrenzenTest</td></tr>
 * <tr><td>G-18</td><td>Passwort in Anfuehrungszeichen mit {@code @} oder {@code /}: Ziel nicht gelesen</td>
 * <td>OracleGrenzenTest</td></tr>
 * </table>
 *
 * <p>Das Paket kennt keinen Netzwerk-, Datei- oder Namensaufloesungszugriff und keinen regulaeren Ausdruck; jede Regel
 * liest den Text linear von Hand. Keine Meldung und kein {@code toString()} enthaelt einen Text.
 */
package de.skillshield.core.recognizer.server;
