package de.skillshield.core.recognizer.name;

import de.skillshield.core.model.FindingType;
import java.util.Objects;

/**
 * Typ der Funde dieses Pakets (Anforderung D-1): {@link #NAME} ist ein Personenname. Der Typ steht bewusst nicht in
 * {@link FindingType}; diese Klasse ist die einzige Stelle, an der der {@code TextScanner} und die Oberflaeche ihn
 * kennen.
 *
 * <p>Der {@code TextScanner} ordnet Kandidaten dieses Typs nach der Lueckenregel als letzte Stufe ein (siehe dessen
 * Javadoc): Sie fuellen nur die Teile ausserhalb der Funde aller anderen Stufen, auch ausserhalb von Profil und
 * eigenen Begriffen, und veraendern keinen bestehenden Fund. Die Zugehoerigkeit entscheidet allein der Typ, nicht die
 * Stelle in der Erkennerliste.
 */
public final class NameTypen {

    /** Personenname (D-1); Platzhalter {@code [[NAME_n]]}. */
    public static final FindingType NAME = new FindingType("NAME");

    private NameTypen() {
    }

    /**
     * Ob der Typ {@link #NAME} ist.
     *
     * @param type der Typ, nicht {@code null}
     * @return {@code true} fuer {@link #NAME}, sonst {@code false}
     * @throws NullPointerException bei {@code null} (Meldung {@code type})
     */
    public static boolean istNametyp(FindingType type) {
        Objects.requireNonNull(type, "type");
        return type.equals(NAME);
    }
}
