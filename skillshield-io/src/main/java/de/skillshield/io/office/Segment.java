package de.skillshield.io.office;

/**
 * Ein ersetzbares Stueck Text eines Teils (datei-import-stufe1 T-4, D-21): der Inhalt eines Textknotens
 * ({@code attribut == false}) oder ein ganzer Attributwert ({@code attribut == true}). Gezaehlt wird wie in
 * {@link XmlLeser}: {@code ordinal} ist die laufende Nummer des Textknotens bzw. des Attributwerts im Teil ab 0,
 * {@code teil} der Index des Teils in {@link Officepaket#teile()}. Text ausserhalb der Segmente ist Resttext (D-8,
 * Grenzen G-38, G-43).
 *
 * @param teil      Index des Teils im Paket
 * @param ordinal   laufende Nummer im Teil
 * @param attribut  {@code true} fuer einen Attributwert, {@code false} fuer einen Textknoten
 */
public record Segment(int teil, int ordinal, boolean attribut) {

    public Segment {
        if (teil < 0 || ordinal < 0) {
            throw new IllegalArgumentException("Ungueltiges Segment");
        }
    }
}
