package de.skillshield.core.recognizer.server.standoracle;

import de.skillshield.core.model.Finding;
import de.skillshield.core.recognizer.Recognizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Erkennt Server- und Hostnamen sowie Datenbankdienste (Plan server-hosts-erkennung, Kapitel 1.2 und 1.8): Typ
 * {@code HOST} und {@code DBDIENST}. Stand T-6: die FQDN-Regel ({@link FqdnRegel}, Anforderung D-4), die
 * Oracle-Regel ({@link OracleRegel}, D-6 bis D-8) und die ODBC/ADO-Regel ({@link OdbcRegel}, D-7, D-8).
 *
 * <p><b>Konfidenz und Quelle (D-10):</b> FQDN im freien Text: {@code HOST}, 0,90 (sicher), Quelle
 * {@link #QUELLE_FQDN}. Oracle-Ziel: {@code HOST} 0,95, Quelle {@link #QUELLE_JDBC_HOST}; {@code DBDIENST} 0,95,
 * Quelle {@link #QUELLE_JDBC_DIENST}. ODBC/ADO: {@code HOST} 0,90, Quelle {@link #QUELLE_ODBC_HOST};
 * {@code DBDIENST} 0,90, Quelle {@link #QUELLE_ODBC_DIENST}. Es gibt keine Stufe fraglich: Was die Regel nicht
 * besteht, ist kein Fund.
 *
 * <p><b>Vorrang im Erkenner (1.8, P-7):</b> Die Kandidaten werden zuerst von der Oracle-Regel, dann von der
 * ODBC-Regel, dann von der FQDN-Regel gesammelt (Oracle vor ODBC vor FQDN). Ein ODBC-Kandidat, der einen
 * Oracle-Kandidaten ueberlappt, entfaellt; ein FQDN-Kandidat, der einen Oracle- oder ODBC-Kandidaten ueberlappt,
 * entfaellt. Nach Konstruktion liegt ein solcher FQDN-Kandidat ganz in dem anderen (gleicher Bereich wie
 * {@code dbsrv-ora01.kvbsp.local} im Oracle-Ziel oder in {@code Host=db01.kvbsp.local}, oder Teil eines
 * Dienstnamens mit {@code $} oder {@code #}), es geht keine Position verloren. Die Ausgabe ist nach {@code start}
 * sortiert und paarweise ueberlappungsfrei; ein ueberlappender schwaecherer Kandidat (nach Konstruktion
 * ausgeschlossen) wuerde ebenfalls verworfen, damit nie ein zusammengelegter Fund entsteht.
 *
 * <p><b>Einordnung (D-11):</b> Der Erkenner liefert Kandidaten. Der {@code TextScanner} legt sie nach der Lueckenregel
 * in die Luecken aller anderen Funde: Ein Server in einer URL, einem UNC-Pfad, einem Pfad oder einer E-Mail-Adresse
 * bleibt im Bestandsfund (G-1), kein Bestandsfund und kein PASSWORT- oder TOKEN-Fund aendert sich. Ein Profil-Fund,
 * der ganz in einem Fund dieses Erkenners liegt, entfaellt (Vorrang vor dem Profil); der {@code ProfilScanner} bleibt
 * unveraendert. Die Ausgabe ist nach {@code start} sortiert und ueberlappungsfrei.
 *
 * <p>Der Erkenner ist zustandslos, liest den Text linear von Hand (siehe {@link FqdnRegel} und {@link OracleRegel})
 * und nennt in keiner Meldung einen Text. Es gibt keinen Netzwerk-, Datei- oder Namensaufloesungszugriff.
 */
public final class ServerRecognizer implements Recognizer {

    /** Quelle der FQDN-Funde im freien Text (D-10). */
    public static final String QUELLE_FQDN = "fqdn";

    /** Quelle der Host-Funde im Oracle-Verbindungsziel (D-10). */
    public static final String QUELLE_JDBC_HOST = "jdbc-host";

    /** Quelle der Dienst-Funde im Oracle-Verbindungsziel (D-10). */
    public static final String QUELLE_JDBC_DIENST = "jdbc-dienst";

    /** Quelle der Host-Funde in der ODBC/ADO-Zeichenfolge (D-10). */
    public static final String QUELLE_ODBC_HOST = "odbc-host";

    /** Quelle der Dienst-Funde in der ODBC/ADO-Zeichenfolge (D-10). */
    public static final String QUELLE_ODBC_DIENST = "odbc-dienst";

    @Override
    public List<Finding> detect(String text) {
        Objects.requireNonNull(text, "text");
        List<Finding> oracle = new ArrayList<>();
        OracleRegel.finde(text, oracle);
        List<Finding> odbc = new ArrayList<>();
        OdbcRegel.finde(text, odbc);
        List<Finding> fqdn = new ArrayList<>();
        FqdnRegel.finde(text, fqdn);
        List<Finding> alle = new ArrayList<>(oracle.size() + odbc.size() + fqdn.size());
        int bis = 0;
        for (Finding f : oracle) {
            if (f.start() >= bis) {
                alle.add(f);
                bis = f.end();
            }
        }
        // ODBC nur, wo kein Oracle-Kandidat liegt (alle ist hier nur Oracle, sortiert und ueberlappungsfrei)
        List<Finding> odbcFrei = new ArrayList<>(odbc.size());
        bis = 0;
        for (Finding f : odbc) {
            if (f.start() >= bis && !ueberlapptEinen(alle, f)) {
                odbcFrei.add(f);
                bis = f.end();
            }
        }
        alle.addAll(odbcFrei);
        alle.sort(Comparator.comparingInt(Finding::start));
        List<Finding> frei = new ArrayList<>(fqdn.size());
        for (Finding f : fqdn) {
            if (!ueberlapptEinen(alle, f)) {
                frei.add(f);
            }
        }
        alle.addAll(frei);
        alle.sort(Comparator.comparingInt(Finding::start));
        return alle;
    }

    /** Ob der Kandidat einen der (nach {@code start} sortierten, ueberlappungsfreien) Kandidaten ueberlappt. */
    private static boolean ueberlapptEinen(List<Finding> sortiert, Finding f) {
        int lo = 0;
        int hi = sortiert.size();
        while (lo < hi) {
            int mitte = (lo + hi) >>> 1;
            if (sortiert.get(mitte).start() < f.end()) {
                lo = mitte + 1;
            } else {
                hi = mitte;
            }
        }
        // lo ist der erste Kandidat mit start >= f.end(); nur der davor kann f ueberlappen
        return lo > 0 && sortiert.get(lo - 1).end() > f.start();
    }
}
