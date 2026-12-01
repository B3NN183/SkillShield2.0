package de.skillshield.ui.swing;

import static de.skillshield.ui.swing.SwingAttrappen.edt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import javax.swing.JLabel;
import javax.swing.plaf.basic.BasicHTML;
import org.junit.jupiter.api.Test;

/**
 * {@code Bausteine.etikett} legt das Etikett leer an, schaltet die HTML-Deutung ab und setzt erst dann den Text
 * (profil-grundlage T-7, Haertung aus T-6). Mit der frueheren Fassung {@code new JLabel(text)} entstuende die
 * HTML-Ansicht schon im Konstruktor und dieser Test schluege fehl.
 */
class BausteineEtikettTest {

    @Test
    void etikettMitHtmlBeginnBleibtRohtextOhneHtmlAnsicht() {
        edt(() -> {
            JLabel etikett = Bausteine.etikett("<html><b>x</b>", "n");

            assertNull(etikett.getClientProperty(BasicHTML.propertyKey), "keine HTML-Ansicht");
            assertEquals("<html><b>x</b>", etikett.getText());
            assertEquals("n", etikett.getName());
            assertEquals(Boolean.TRUE, etikett.getClientProperty("html.disable"));
        });
    }

    @Test
    void zurKontrolleDerAltenFassungEntstehtDieHtmlAnsichtImKonstruktor() {
        edt(() -> {
            JLabel alt = new JLabel("<html><b>x</b>");

            assertEquals(true, alt.getClientProperty(BasicHTML.propertyKey) != null,
                    "der Konstruktor mit Text legt die Ansicht an: der Test oben wuerde so scheitern");
        });
    }
}
