package de.skillshield.core.recognizer.server;

import de.skillshield.core.model.Finding;
import de.skillshield.core.recognizer.Recognizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Erkennt Server- und Hostnamen (Plan server-hosts-erkennung, Kapitel 1.2 und 1.8): Typ {@code HOST} (und spaeter
 * {@code DBDIENST}). Stand T-4: nur die FQDN-Regel ({@link FqdnRegel}, Anforderung D-4); das Oracle-Verbindungsziel
 * (D-6) und die ODBC/ADO-Zeichenfolge (D-7) folgen in T-5 und T-6 in diesem Erkenner.
 *
 * <p><b>Konfidenz und Quelle (D-10):</b> FQDN im freien Text: {@code HOST}, 0,90 (sicher), Quelle
 * {@link #QUELLE_FQDN}. Es gibt keine Stufe fraglich: Was die Regel nicht besteht, ist kein Fund.
 *
 * <p><b>Einordnung (D-11):</b> Der Erkenner liefert Kandidaten. Der {@code TextScanner} legt sie nach der Lueckenregel
 * in die Luecken aller anderen Funde: Ein Server in einer URL, einem UNC-Pfad, einem Pfad oder einer E-Mail-Adresse
 * bleibt im Bestandsfund (G-1), kein Bestandsfund und kein PASSWORT- oder TOKEN-Fund aendert sich. Ein Profil-Fund,
 * der ganz in einem Fund dieses Erkenners liegt, entfaellt (Vorrang vor dem Profil); der {@code ProfilScanner} bleibt
 * unveraendert. Die Ausgabe ist nach {@code start} sortiert und ueberlappungsfrei.
 *
 * <p>Der Erkenner ist zustandslos, liest den Text linear von Hand (siehe {@link FqdnRegel}) und nennt in keiner
 * Meldung einen Text. Es gibt keinen Netzwerk-, Datei- oder Namensaufloesungszugriff.
 */
public final class ServerRecognizer implements Recognizer {

    /** Quelle der FQDN-Funde im freien Text (D-10). */
    public static final String QUELLE_FQDN = "fqdn";

    @Override
    public List<Finding> detect(String text) {
        Objects.requireNonNull(text, "text");
        List<Finding> ergebnis = new ArrayList<>();
        FqdnRegel.finde(text, ergebnis);
        return ergebnis;
    }
}
