package de.skillshield.io.pdf;

import java.io.IOException;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.contentstream.PDFStreamEngine;
import org.apache.pdfbox.contentstream.operator.Operator;
import org.apache.pdfbox.contentstream.operator.OperatorProcessor;
import org.apache.pdfbox.contentstream.operator.state.Concatenate;
import org.apache.pdfbox.contentstream.operator.state.Restore;
import org.apache.pdfbox.contentstream.operator.state.Save;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSStream;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.fontbox.cmap.CMap;
import org.apache.fontbox.cmap.CMapParser;
import org.apache.pdfbox.io.RandomAccessRead;
import org.apache.pdfbox.pdmodel.graphics.form.PDFormXObject;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.util.Matrix;
import org.apache.pdfbox.util.Vector;

/**
 * Prototypen der zwei eigenen Durchgaenge aus Plan D-16 (datei-import-pdf T-1, Messung V-3, V-6, V-8, V-9): ein
 * Text-Durchgang als Unterklasse des Text-Extraktors mit ersetztem {@code Do} (nur Formulare werden betreten, nie ein
 * Bildobjekt gebaut), mit Haken an den Glyphen und an den Seiten, und ein Zeichen-Durchgang als Unterklasse der
 * Stromengine mit Positivliste der Operatoren, der Bilder zaehlt, ohne eines zu entpacken. Nur Testcode; die
 * Produktklassen entstehen in T-4 und T-5.
 */
final class PdfMessEngines {

    private PdfMessEngines() { }

    /** Das ersetzte {@code Do}: Formulare betreten (Tiefengrenze), Bilder nur zaehlen, nie ein Bildobjekt bauen. */
    static final class DoOhneBild extends OperatorProcessor {
        /** Gesamtzahl der Formularaufrufe je Lauf (gegen Verzweigung ohne Kreis). */
        static final int MAX_FORMULARE = 10_000;
        private final java.util.ArrayDeque<COSStream> offen = new java.util.ArrayDeque<>();
        boolean kreisPruefung = true;
        int bilder;
        int formulare;
        double groessteFlaeche;

        DoOhneBild(PDFStreamEngine engine) {
            super(engine);
        }

        /** Abbruch von aussen (Frist, Kreis, Zaehler): ungeprueft, weil die Bibliothek IOException bei Do schluckt. */
        static final class Abbruch extends RuntimeException {
            private static final long serialVersionUID = 1L;

            Abbruch(String grund) {
                super(grund);
            }
        }

        @Override
        public String getName() {
            return "Do";
        }

        @Override
        public void process(Operator operator, List<COSBase> operanden) throws IOException {
            if (Thread.currentThread().isInterrupted()) {
                throw new Abbruch("Frist");
            }
            if (operanden.isEmpty() || !(operanden.get(0) instanceof COSName name)) {
                return;
            }
            COSDictionary ressourcen = getContext().getResources().getCOSObject();
            COSDictionary objekte = ressourcen.getCOSDictionary(COSName.XOBJECT);
            if (objekte == null || !(objekte.getDictionaryObject(name) instanceof COSStream strom)) {
                return;
            }
            String art = strom.getNameAsString(COSName.SUBTYPE);
            if ("Image".equals(art)) {
                bilder++;
                Matrix m = getContext().getGraphicsState().getCurrentTransformationMatrix();
                double flaeche = Math.abs((double) m.getValue(0, 0) * m.getValue(1, 1)
                        - (double) m.getValue(0, 1) * m.getValue(1, 0));
                groessteFlaeche = Math.max(groessteFlaeche, flaeche);
            } else if ("Form".equals(art)) {
                if (offen.size() >= 20) {
                    throw new Abbruch("Tiefe");
                }
                if (kreisPruefung && offen.stream().anyMatch(o -> o == strom)) {
                    throw new Abbruch("Kreis");
                }
                if (++formulare > MAX_FORMULARE) {
                    throw new Abbruch("Zaehler");
                }
                offen.push(strom);
                try {
                    getContext().showForm(new PDFormXObject(strom));
                } finally {
                    offen.pop();
                }
            }
        }
    }

    /** Das ersetzte Farb-Operatorwort: tut nichts (keine Farbraeume, keine Farbprofile, V-3). */
    static final class Nichts extends OperatorProcessor {
        private final String name;

        Nichts(PDFStreamEngine engine, String name) {
            super(engine);
            this.name = name;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public void process(Operator operator, List<COSBase> operanden) {
            // bewusst leer
        }
    }

    /** Text-Durchgang mit ersetztem {@code Do}, Farb-Operatoren uebersprungen, Glyphen- und Seitenhaken. */
    static final class TextDurchgang extends PDFTextStripper {
        final DoOhneBild bild;
        final List<String> seitenTexte = new ArrayList<>();
        final List<String> glyphLog = new ArrayList<>();
        int glyphen;
        int ohneZuordnung;
        /** Davon Codes einer Type0-Schrift, die in der eigenen ToUnicode-CMap fehlen (dort ist sonst nie null). */
        int ohneZuordnungEinfach;
        private final java.util.IdentityHashMap<PDFont, CMap> cmaps = new java.util.IdentityHashMap<>();
        int ersatzzeichen;
        int privat;
        int gutMitText;
        private int seitenAnfang;

        TextDurchgang(boolean farbenUeberspringen) {
            super();
            setSortByPosition(true);
            setLineSeparator("\n");
            setPageEnd("\n");
            bild = new DoOhneBild(this);
            addOperator(bild);
            if (farbenUeberspringen) {
                for (String n : List.of("CS", "cs", "SC", "SCN", "sc", "scn", "G", "g", "RG", "rg", "K", "k")) {
                    addOperator(new Nichts(this, n));
                }
            }
        }

        @Override
        protected void showGlyph(Matrix textRenderingMatrix, PDFont font, int code, Vector displacement)
                throws IOException {
            glyphen++;
            String u = font.toUnicode(code);
            glyphLog.add(font.getClass().getSimpleName() + " code " + code + " -> "
                    + (u == null ? "null" : u.codePoints().boxed().map(c -> String.format("U+%04X", c))
                            .collect(java.util.stream.Collectors.joining(","))));
            if (u != null && !u.isEmpty() && font instanceof PDType0Font
                    && font.getCOSObject().getDictionaryObject(COSName.TO_UNICODE) instanceof COSStream tu) {
                // Zusammengesetzte Schrift mit ToUnicode, aber ohne Eintrag fuer diesen Code: PDType0Font.toUnicode
                // liefert dann den Code selbst als Zeichen (nie null). Darum wird die CMap selbst befragt.
                CMap cmap = cmaps.get(font);
                if (cmap == null) {
                    try (RandomAccessRead r = tu.createView()) {
                        cmap = new CMapParser().parse(r);
                    }
                    cmaps.put(font, cmap);
                }
                if (cmap.toUnicode(code) == null) {
                    u = null;
                    ohneZuordnungEinfach++;
                }
            }
            if (u == null || u.isEmpty()) {
                ohneZuordnung++;
            } else if (u.codePoints().allMatch(c -> c == 0xFFFD || c == 0xFFFE || c == 0xFFFF)) {
                ersatzzeichen++;
            } else if (u.codePoints().allMatch(TextDurchgang::privat)) {
                privat++;
            } else {
                gutMitText++;
            }
            super.showGlyph(textRenderingMatrix, font, code, displacement);
        }

        private static boolean privat(int c) {
            return c >= 0xE000 && c <= 0xF8FF || c >= 0xF0000;
        }

        @Override
        protected void startPage(PDPage page) throws IOException {
            super.startPage(page);
            seitenAnfang = ((StringWriter) getOutput()).getBuffer().length();
        }

        @Override
        protected void endPage(PDPage page) throws IOException {
            super.endPage(page);
            StringBuffer puffer = ((StringWriter) getOutput()).getBuffer();
            seitenTexte.add(puffer.substring(seitenAnfang));
        }

        /** Liest alle Seiten; die Seitentexte stehen danach in {@link #seitenTexte}. */
        String lies(org.apache.pdfbox.pdmodel.PDDocument doc) throws IOException {
            StringWriter w = new StringWriter();
            writeText(doc, w);
            return w.toString();
        }
    }

    /** Zeichen-Durchgang: Positivliste der Operatoren, zaehlt Bilder und deren groesste Flaeche ohne Entpacken. */
    static final class ZeichenDurchgang extends PDFStreamEngine {
        final DoOhneBild bild;
        int inlineBilder;

        ZeichenDurchgang() {
            addOperator(new Concatenate(this));
            addOperator(new Save(this));
            addOperator(new Restore(this));
            bild = new DoOhneBild(this);
            addOperator(bild);
            addOperator(new OperatorProcessor(this) {
                @Override
                public String getName() {
                    return "BI";
                }

                @Override
                public void process(Operator operator, List<COSBase> operanden) {
                    inlineBilder++;
                }
            });
        }

        void seite(PDPage seite) throws IOException {
            processPage(seite);
        }
    }
}
