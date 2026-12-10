/**
 * Erkennung von Personennamen hinter eindeutigen Ausloesern (Feature personennamen-erkennung, Stand T-3).
 *
 * <p>Das Paket enthaelt {@link de.skillshield.core.recognizer.name.NameTypen} (Typ {@code NAME},
 * Einordnungspruefung) und den {@link de.skillshield.core.recognizer.name.NameRecognizer}; dazu paketintern die
 * Ausloeserlisten ({@code Ausloeser}), das Lesen einer Namensfolge nach D-8 ({@code Namensfolge}), die geschlossene
 * Ausnahmeliste D-9 ({@code Ausnahmen}) und die Zeichenklassen ({@code NameZeichen}). Alle Regeln lesen den Text
 * linear von Hand, ohne regulaeren Ausdruck, ohne Netzwerk- und Dateizugriff, ohne Woerterbuch und ohne Namenslisten.
 * Ein Name wird nur erkannt, wenn der Text selbst sagt, dass dort ein Name steht; freistehende Namen bleiben stehen
 * (G-1).
 *
 * <p><b>Konfidenztabelle (D-3), Stand T-3.</b>
 * <table>
 * <caption>Quellen und Konfidenzen</caption>
 * <tr><th>Ausloeser</th><th>Konfidenz</th><th>Stufe</th><th>Quelle</th></tr>
 * <tr><td>{@code Herr}, {@code Herrn}, {@code Hr.}, {@code Frau}, {@code Fr.}, {@code Dr.}, {@code Prof.}</td>
 * <td>0,90</td><td>sicher</td><td>{@code name-anrede}</td></tr>
 * <tr><td>{@code Kollege}, {@code Kollegin}</td><td>0,85</td><td>wahrscheinlich</td>
 * <td>{@code name-anrede}</td></tr>
 * </table>
 * Es gibt keine Stufe fraglich: Was die Regeln nicht besteht, ist kein Fund. Die Quellen {@code name-rolle},
 * {@code name-von}, {@code name-signatur} und {@code name-gruss} folgen in spaeteren Tasks.
 *
 * <p><b>Lueckenregel (D-11).</b> Funde dieses Pakets veraendern nie einen Fund der uebrigen Erkenner. Der
 * {@code TextScanner} schneidet sie in einer eigenen letzten Stufe auf die Teile ausserhalb aller Funde des bisherigen
 * Scans zu, auch ausserhalb von Profil und eigenen Begriffen (Reststuecke mit Buchstaben ungekuerzt, Reststuecke ohne
 * Buchstaben entfallen, jede Position mit Buchstaben bleibt geschuetzt).
 */
package de.skillshield.core.recognizer.name;
