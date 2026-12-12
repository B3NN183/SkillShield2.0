package de.skillshield.io;

import de.skillshield.io.office.OoxmlBaukasten;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Zufaellige synthetische Dateien mit festem Seed (datei-import-stufe1 T-1, Plan Kap. 8; AK-62): je Format 100 Dateien
 * (Startzahl {@code 20261211L}), zusammengesetzt aus erfundenen Bruchstuecken mit und ohne schuetzenswerten Wert
 * (Adressen reservierter Domains, Dokumentations-IPs, erfundene Server, Pfade, Verbindungstexte, Passwoerter). Bei Word
 * werden Absaetze zufaellig in bis zu vier Laeufe geteilt (auch mitten in einem Wert), mit Tabulatoren und weichen
 * Umbruechen (Trennstellen); bei Excel entstehen gemeinsame Zeichenfolgen, Inline-Texte, Zahlen und verwaiste
 * Zeichenfolgen. {@link Datei#einheiten()} sind die erwarteten Einheitentexte (Word: je nicht leerem Absatz;
 * Excel: erst die gemeinsamen Zeichenfolgen in Tabellenreihenfolge, dann die Inline-Texte je Blatt und Zeile;
 * Textformate: der ganze
 * Text); ein Selbsttest liest sie mit dem JDK unabhaengig nach. Eingefroren (Siegel).
 */
public final class Zufallsdateien {

    /** Die Formate des Pruefstands. */
    public enum PruefFormat { TXT, MD, LOG, CSV, DOCX, XLSX }

    /**
     * Eine Zufallsdatei.
     *
     * @param format      Format
     * @param nr          laufende Nummer 0 bis 99
     * @param bytes       Dateiinhalt
     * @param einheiten   erwartete Einheitentexte
     * @param zeichensatz bei Textformaten der Zeichensatz, sonst leer
     */
    public record Datei(PruefFormat format, int nr, byte[] bytes, List<String> einheiten, String zeichensatz) {
        @Override
        public String toString() {
            return "Datei[" + format + "-" + nr + "]";
        }
    }

    /** Die Startzahl. */
    public static final long SAAT = 20261211L;

    /** Zahl der Dateien je Format. */
    public static final int JE_FORMAT = 100;

    private static final List<String> WOERTER = List.of("Server", "Dienst", "gestartet", "Fehler", "Update",
            "Version 4.2", "Ticket #48213", "Export", "Berechtigung", "Konfiguration", "ge\u00E4ndert", "f\u00FCr",
            "die", "Abrechnung", "L\u00F6schung", "Gr\u00F6\u00DFe", "\u00DCbersicht", "erledigt", "Hinweis", "R&D",
            "\"Test\"", "<intern>", "CHG0012345", "Dienst neu gestartet", "Berechtigungsfehler");

    private static final List<String> WERTE = List.of("max.beispiel@example.org", "192.0.2.47", "198.51.100.8",
            "srv-app07.kvbsp.local", "\\\\srv-fs02.kvbsp.local\\Freigabe\\Export", "/var/log/arvis/batch.log",
            "jdbc:oracle:thin:@dbsrv-ora01.kvbsp.local:1521/ABRPROD", "https://wiki.kvbsp.local/display/IT",
            "Passwort: " + DateiTestHilfe.ticketPasswort(), "KVBSP\\tkrueger", "D:\\Apps\\ArvisPro\\logs\\export.log");

    private Zufallsdateien() {
    }

    private static String fragment(Random r) {
        return r.nextInt(4) == 0 ? WERTE.get(r.nextInt(WERTE.size())) : WOERTER.get(r.nextInt(WOERTER.size()));
    }

    private static String fragmente(Random r, int min, int max) {
        int n = min + r.nextInt(max - min + 1);
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n; i++) {
            if (i > 0) {
                b.append(' ');
            }
            b.append(fragment(r));
        }
        return b.toString();
    }

    /** Erzeugt die Datei Nr. {@code nr} des Formats (Seed aus Startzahl, Format und Nummer). */
    public static Datei erzeuge(PruefFormat format, int nr) {
        Random r = new Random(SAAT * 31 + format.ordinal() * 1000L + nr);
        return switch (format) {
            case DOCX -> docx(nr, r);
            case XLSX -> xlsx(nr, r);
            default -> text(format, nr, r);
        };
    }

    /** Alle 600 Dateien: je Format 100, in der Reihenfolge der Formate. */
    public static List<Datei> alle() {
        List<Datei> liste = new ArrayList<>();
        for (PruefFormat f : PruefFormat.values()) {
            for (int i = 0; i < JE_FORMAT; i++) {
                liste.add(erzeuge(f, i));
            }
        }
        return liste;
    }

    // ------------------------------------------------------------------ Textformate

    private static Datei text(PruefFormat format, int nr, Random r) {
        int zeilen = 3 + r.nextInt(18);
        String[] enden = {"\n", "\r\n", "\r"};
        String ende = enden[r.nextInt(3)];
        boolean gemischt = r.nextInt(5) == 0;
        StringBuilder t = new StringBuilder();
        for (int i = 0; i < zeilen; i++) {
            String zeile = switch (format) {
                case MD -> (r.nextInt(4) == 0 ? "# " : r.nextInt(3) == 0 ? "- " : "") + fragmente(r, 2, 8);
                case LOG -> "2026-12-11 10:" + String.format("%02d", r.nextInt(60)) + ":00 "
                        + new String[] {"INFO", "WARN", "ERROR"}[r.nextInt(3)] + " " + fragmente(r, 2, 8);
                case CSV -> String.join(new String[] {";", ",", "\t"}[nr % 3], fragmente(r, 1, 3),
                        "\"" + fragmente(r, 1, 3).replace("\"", "'") + "\"", Integer.toString(r.nextInt(500)));
                default -> fragmente(r, 3, 10);
            };
            t.append(zeile);
            if (i < zeilen - 1 || r.nextBoolean()) {
                t.append(gemischt ? enden[r.nextInt(3)] : ende);
            }
        }
        String text = t.toString();
        int wahl = r.nextInt(3);
        byte[] bytes;
        String zs;
        if (wahl == 0) {
            bytes = text.getBytes(StandardCharsets.UTF_8);
            zs = "UTF8";
        } else if (wahl == 1) {
            bytes = Textdateien.kodiere(text, Textdateien.Zs.UTF8_MIT_KENNUNG);
            zs = "UTF8_MIT_KENNUNG";
        } else {
            bytes = Textdateien.kodiere(text, Textdateien.Zs.WINDOWS_1252);
            zs = "WINDOWS_1252";
        }
        return new Datei(format, nr, bytes, List.of(text), zs);
    }

    // ------------------------------------------------------------------ Word

    private static Datei docx(int nr, Random r) {
        OoxmlBaukasten.Docx d = new OoxmlBaukasten.Docx();
        d.kern("title", "Zufall " + nr).kern("creator", "Testautor");
        List<String> einheiten = new ArrayList<>();
        int absaetze = 3 + r.nextInt(23);
        for (int a = 0; a < absaetze; a++) {
            StringBuilder xml = new StringBuilder();
            StringBuilder erwartet = new StringBuilder();
            int teile = 1 + r.nextInt(4);
            for (int t = 0; t < teile; t++) {
                String text = fragmente(r, 1, 4) + (t < teile - 1 ? " " : "");
                erwartet.append(text);
                // zufaellig in zwei Laeufe teilen, auch mitten in einem Wert
                if (text.length() > 3 && r.nextInt(3) == 0) {
                    int schnitt = 1 + r.nextInt(text.length() - 1);
                    xml.append(OoxmlBaukasten.Docx.lauf(text.substring(0, schnitt), r.nextBoolean() ? "<w:b/>" : ""));
                    xml.append(OoxmlBaukasten.Docx.lauf(text.substring(schnitt), ""));
                } else {
                    xml.append(OoxmlBaukasten.Docx.lauf(text, r.nextInt(5) == 0 ? "<w:i/>" : ""));
                }
                if (t < teile - 1 && r.nextInt(4) == 0) {
                    boolean tab = r.nextBoolean();
                    xml.append(tab ? "<w:r><w:tab/></w:r>" : "<w:r><w:br/></w:r>");
                    erwartet.append(tab ? "\t" : "\u000B");
                }
            }
            d.absatzXml(xml.toString());
            einheiten.add(erwartet.toString());
        }
        return new Datei(PruefFormat.DOCX, nr, d.bytes(), einheiten, "");
    }

    // ------------------------------------------------------------------ Excel

    private static Datei xlsx(int nr, Random r) {
        OoxmlBaukasten.Xlsx x = new OoxmlBaukasten.Xlsx();
        x.kern("title", "Zufall " + nr).kern("creator", "Testautor");
        List<String> gemeinsam = new ArrayList<>();
        List<String> inline = new ArrayList<>();
        int blaetter = 1 + r.nextInt(3);
        for (int b = 0; b < blaetter; b++) {
            OoxmlBaukasten.Blatt blatt = x.blatt("Tabelle" + (b + 1));
            if (b > 0 && r.nextInt(3) == 0) {
                blatt.zustand("hidden");
            }
            int zeilen = 2 + r.nextInt(12);
            for (int z = 1; z <= zeilen; z++) {
                for (char spalte = 'A'; spalte <= 'C'; spalte++) {
                    String ref = "" + spalte + z;
                    int art = r.nextInt(10);
                    if (art < 6) {
                        String text = fragmente(r, 1, 3);
                        blatt.zelleText(ref, x.gemeinsam(text));
                        x.zaehleVerweis();
                        gemeinsam.add(text);
                    } else if (art < 8) {
                        String text = fragmente(r, 1, 3);
                        blatt.zelleInline(ref, text);
                        inline.add(text);
                    } else {
                        blatt.zelleZahl(ref, Integer.toString(r.nextInt(1000)));
                    }
                }
                if (r.nextInt(8) == 0) {
                    blatt.zeileAusgeblendet(z);
                }
            }
        }
        int verwaist = r.nextInt(3);
        for (int i = 0; i < verwaist; i++) {
            String text = fragmente(r, 1, 3);
            x.gemeinsam(text);
            gemeinsam.add(text);
        }
        List<String> einheiten = new ArrayList<>(gemeinsam);
        einheiten.addAll(inline);
        return new Datei(PruefFormat.XLSX, nr, x.bytes(), einheiten, "");
    }
}
