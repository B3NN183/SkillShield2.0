package de.skillshield.core.recognizer.server;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import java.util.Objects;

/**
 * Typen der Funde dieses Pakets (Anforderung D-1): {@link #HOST} ist ein Server- oder Rechnername, {@link #DBDIENST}
 * der Name der Datenbank beziehungsweise des Datenbankdienstes in einer Verbindungszeichenfolge. IPv6-Adressen tragen
 * den bestehenden Typ {@code IP} und sind an der Quelle {@link Ipv6Recognizer#QUELLE} erkennbar. Die Typen stehen
 * bewusst nicht in {@link FindingType}; diese Klasse ist die einzige Stelle, an der der {@code TextScanner} und die
 * Oberflaeche sie kennen.
 *
 * <p>Der {@code TextScanner} ordnet Kandidaten dieser Arten nach der Lueckenregel ein (siehe dessen Javadoc): Sie
 * fuellen nur die Teile ausserhalb der Funde aller anderen Erkenner und veraendern keinen bestehenden Fund. Die
 * Zugehoerigkeit entscheidet allein der Typ (und fuer IPv6 die Quelle), nicht die Stelle in der Erkennerliste.
 */
public final class ServerTypen {

    /** Server- oder Rechnername (D-1). */
    public static final FindingType HOST = new FindingType("HOST");

    /** Datenbank- oder Dienstname in einer Verbindungszeichenfolge (D-1). */
    public static final FindingType DBDIENST = new FindingType("DBDIENST");

    private ServerTypen() {
    }

    /**
     * Ob der Typ {@link #HOST} oder {@link #DBDIENST} ist.
     *
     * @param type der Typ, nicht {@code null}
     * @return {@code true} fuer {@link #HOST} und {@link #DBDIENST}, sonst {@code false}
     * @throws NullPointerException bei {@code null} (Meldung {@code type})
     */
    public static boolean istServertyp(FindingType type) {
        Objects.requireNonNull(type, "type");
        return type.equals(HOST) || type.equals(DBDIENST);
    }

    /**
     * Ob der Fund eine IPv6-Adresse dieses Pakets ist: Typ {@code IP} und Quelle {@link Ipv6Recognizer#QUELLE}. Ein
     * IPv4-Fund (Quelle {@code ipv4}) ist keiner.
     *
     * @param finding der Fund, nicht {@code null}
     * @return {@code true} bei Typ {@code IP} mit der Quelle {@code ipv6}
     * @throws NullPointerException bei {@code null} (Meldung {@code finding})
     */
    public static boolean istIpv6Fund(Finding finding) {
        Objects.requireNonNull(finding, "finding");
        return finding.type().equals(FindingType.IP) && Ipv6Recognizer.QUELLE.equals(finding.source());
    }
}
