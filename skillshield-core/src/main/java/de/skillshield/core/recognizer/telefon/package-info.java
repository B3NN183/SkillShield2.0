/**
 * Erkennung von Telefon-, Fax- und Mobilnummern (Feature telefonnummern-erkennung, Stand T-4).
 *
 * <p>Das Paket enthaelt {@link de.skillshield.core.recognizer.telefon.TelefonTypen} (Typ {@code TELEFON},
 * Einordnungspruefung) und den {@link de.skillshield.core.recognizer.telefon.TelefonRecognizer}; dazu paketintern das
 * Lesen einer Nummer nach D-7 ({@code Rufnummer}), die Kontextwortlisten D-4 und D-5 ({@code Kontextwoerter}) und die
 * Zeichenklassen ({@code TelefonZeichen}). Alle Regeln lesen
 * den Text linear von Hand, ohne regulaeren Ausdruck, ohne Netzwerk- und Dateizugriff und ohne Nummernliste.
 *
 * <p><b>Konfidenztabelle (D-9).</b>
 * <table>
 * <caption>Quellen und Konfidenzen</caption>
 * <tr><th>Fall</th><th>Konfidenz</th><th>Stufe</th><th>Quelle</th></tr>
 * <tr><td>Kontextwort davor, 6 bis 17 Ziffern (D-4)</td><td>0,90</td><td>sicher</td>
 * <td>{@code telefon-kontext}</td></tr>
 * <tr><td>{@code +49} oder {@code 0049} ohne Kontextwort, 5 bis 13 Ziffern danach (D-6)</td><td>0,90</td>
 * <td>sicher</td><td>{@code telefon-landesvorwahl}</td></tr>
 * <tr><td>Durchwahl-Kontext, 3 bis 17 Ziffern (D-5)</td><td>0,85</td><td>wahrscheinlich</td>
 * <td>{@code telefon-durchwahl}</td></tr>
 * </table>
 * Es gibt keine Stufe fraglich: Was die Regeln nicht besteht, ist kein Fund.
 *
 * <p><b>Lueckenregel (D-10).</b> Funde dieses Pakets veraendern nie einen Fund der uebrigen Erkenner. Der
 * {@code TextScanner} schneidet sie in einer eigenen Stufe hinter den Servern auf die Teile ausserhalb aller Funde
 * des bisherigen Scans zu (Reststuecke ungekuerzt, jede Position bleibt geschuetzt); mit Profil haben sie Vorrang vor
 * Profil-Funden, die ganz in ihnen liegen.
 */
package de.skillshield.core.recognizer.telefon;
