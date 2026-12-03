/**
 * Erkennung von Servern, Hosts, Verbindungszielen und IPv6 (Feature server-hosts-erkennung).
 *
 * <p>Stand T-4: {@link de.skillshield.core.recognizer.server.ServerTypen} (Typen {@code HOST} und {@code DBDIENST},
 * Einordnungspruefungen), der {@link de.skillshield.core.recognizer.server.Ipv6Recognizer} (Typ {@code IP}, Quelle
 * {@code ipv6}) und der {@link de.skillshield.core.recognizer.server.ServerRecognizer} mit der FQDN-Regel (Typ
 * {@code HOST}, Quelle {@code fqdn}). Oracle-Ziel und ODBC/ADO folgen in den spaeteren Tasks dieses Features.
 *
 * <p>Konfidenzen (Anforderung D-10): IPv6 volle Form 0,90 (sicher), verkuerzte Form 0,85 (wahrscheinlich); die
 * Konfidenzen der weiteren Quellen (fqdn 0,90, jdbc-host und jdbc-dienst 0,95, odbc-host und odbc-dienst 0,90) stehen
 * bei ihren Erkennern. Es gibt keine Stufe fraglich: Was die Regel nicht besteht, ist kein Fund.
 *
 * <p>Einordnung in den Scan (Lueckenregel, D-11): Funde dieses Pakets veraendern nie einen Fund der uebrigen
 * Erkenner. IPv6-Kandidaten fuellen die Luecken des Ergebnisses ohne sie, Server-Kandidaten danach die Luecken
 * darin; Einzelheiten und Beweis stehen im Javadoc von {@code de.skillshield.core.recognizer.TextScanner}. Das Paket
 * kennt keinen Netzwerk-, Datei- oder Namensaufloesungszugriff und keinen regulaeren Ausdruck; jede Regel liest den
 * Text linear von Hand.
 */
package de.skillshield.core.recognizer.server;
