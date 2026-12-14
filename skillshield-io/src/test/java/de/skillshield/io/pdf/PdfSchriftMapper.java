package de.skillshield.io.pdf;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.apache.fontbox.FontBoxFont;
import org.apache.fontbox.ttf.TTFParser;
import org.apache.fontbox.ttf.TrueTypeFont;
import org.apache.pdfbox.io.RandomAccessReadBuffer;
import org.apache.pdfbox.pdmodel.font.CIDFontMapping;
import org.apache.pdfbox.pdmodel.font.FontMapper;
import org.apache.pdfbox.pdmodel.font.FontMapping;
import org.apache.pdfbox.pdmodel.font.FontMappers;
import org.apache.pdfbox.pdmodel.font.PDCIDSystemInfo;
import org.apache.pdfbox.pdmodel.font.PDFontDescriptor;

/**
 * Schriftzuordnung ohne Systemschriften (datei-import-pdf T-1, V-4, D-23): liefert fuer jede nicht eingebettete
 * Schrift die in der JAR von PDFBox mitgelieferte Ersatzschrift (Liberation Sans). Die Standardzuordnung der Bibliothek
 * durchsucht beim ersten Bedarf die Systemschriften (unter Windows auch {@code %LOCALAPPDATA%\Microsoft\Windows\Fonts})
 * und schreibt einen Zwischenspeicher {@code .pdfbox.cache} in den Benutzerordner. Diese Klasse ist nur Testcode und
 * die Vorlage fuer {@code PdfLeser} in T-4. Sie muss installiert sein, bevor die Bibliothek eine Schrift laedt;
 * {@link #installieren()} ruft {@code FontMappers.set} vor dem ersten Zugriff auf {@code FontMappers.instance()}.
 */
public final class PdfSchriftMapper implements FontMapper {

    private static final String ERSATZ = "/org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf";
    private static final List<Logger> LOGGER = new java.util.ArrayList<>();

    private final TrueTypeFont ersatz;

    private PdfSchriftMapper() {
        try (InputStream in = PdfSchriftMapper.class.getResourceAsStream(ERSATZ)) {
            if (in == null) {
                throw new IllegalStateException("Ersatzschrift nicht in der PDFBox-JAR gefunden");
            }
            this.ersatz = new TTFParser().parse(new RandomAccessReadBuffer(in));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static boolean schriftenGesetzt;

    /** Setzt die Zuordnung ohne Systemschriften und schaltet das Protokoll der Bibliothek ab. */
    public static synchronized void installieren() {
        schriftenOhneSystem();
        protokollAus();
    }

    /** Nur die Schriftzuordnung (vor dem ersten Zugriff auf {@code FontMappers.instance()}). */
    public static synchronized void schriftenOhneSystem() {
        if (!schriftenGesetzt) {
            FontMappers.set(new PdfSchriftMapper());
            schriftenGesetzt = true;
        }
    }

    /** Nur das Protokoll: JUL-Logger der Bibliothek auf OFF, ohne Eltern-Handler, mit starker Referenz. */
    public static synchronized void protokollAus() {
        if (LOGGER.isEmpty()) {
            for (String name : List.of("org.apache.pdfbox", "org.apache.fontbox", "org.apache.commons.logging")) {
                Logger l = Logger.getLogger(name);
                l.setLevel(Level.OFF);
                l.setUseParentHandlers(false);
                LOGGER.add(l);
            }
        }
    }

    @Override
    public FontMapping<TrueTypeFont> getTrueTypeFont(String baseFont, PDFontDescriptor fontDescriptor) {
        return new FontMapping<>(ersatz, true);
    }

    @Override
    public FontMapping<FontBoxFont> getFontBoxFont(String baseFont, PDFontDescriptor fontDescriptor) {
        return new FontMapping<>(ersatz, true);
    }

    @Override
    public CIDFontMapping getCIDFont(String baseFont, PDFontDescriptor fontDescriptor, PDCIDSystemInfo cidSystemInfo) {
        return new CIDFontMapping(null, ersatz, true);
    }
}
