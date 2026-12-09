package de.skillshield.core.recognizer.telefon;

import de.skillshield.core.model.FindingType;
import java.util.Objects;

/**
 * Typ der Funde dieses Pakets (Anforderung D-1): {@link #TELEFON} ist eine Telefon-, Fax- oder Mobilnummer. Der Typ
 * steht bewusst nicht in {@link FindingType}; diese Klasse ist die einzige Stelle, an der der {@code TextScanner} und
 * die Oberflaeche ihn kennen.
 *
 * <p>Der {@code TextScanner} ordnet Kandidaten dieses Typs nach der Lueckenregel ein (siehe dessen Javadoc): Sie
 * fuellen nur die Teile ausserhalb der Funde aller anderen Erkenner und veraendern keinen bestehenden Fund. Die
 * Zugehoerigkeit entscheidet allein der Typ, nicht die Stelle in der Erkennerliste.
 */
public final class TelefonTypen {

    /** Telefon-, Fax- oder Mobilnummer (D-1); Platzhalter {@code [[TELEFON_n]]}. */
    public static final FindingType TELEFON = new FindingType("TELEFON");

    private TelefonTypen() {
    }

    /**
     * Ob der Typ {@link #TELEFON} ist.
     *
     * @param type der Typ, nicht {@code null}
     * @return {@code true} fuer {@link #TELEFON}, sonst {@code false}
     * @throws NullPointerException bei {@code null} (Meldung {@code type})
     */
    public static boolean istTelefontyp(FindingType type) {
        Objects.requireNonNull(type, "type");
        return type.equals(TELEFON);
    }
}
