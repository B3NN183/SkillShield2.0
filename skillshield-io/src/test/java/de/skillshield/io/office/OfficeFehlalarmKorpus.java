package de.skillshield.io.office;

import de.skillshield.io.DateiTestHilfe;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Fehlalarm-Korpus fuer Office-Dateien (datei-import-stufe1 T-1, Plan Kap. 8; AK-71): 20 {@code .docx} und 20
 * {@code .xlsx} ohne schuetzenswerte Werte (Tickets, Tabellen, Kopf- und Fusszeilen mit Seitenzahlfeld, Hyperlinks auf
 * Lesezeichen, mehrere Textabschnitte je Absatz, ausgeblendetes Blatt, Umlaute). Die Saetze stammen aus den
 * Negativkorpora der Vorgaenger ({@code profil/negativkorpus.txt}, {@code geheimnis/wortliste.txt}), von denen jeder
 * Satz 0 Funde liefert (ohne Profil, mit Profil A und B); der Selbsttest misst das je Einheit nach. Der Korpus ist
 * eingefroren (Siegel); ein Fehlalarm im Pruefstand aendert das Produkt, nie den Korpus. Alle Daten sind erfunden.
 */
public final class OfficeFehlalarmKorpus {

    /** Eine Datei des Korpus. */
    public record Datei(String id, boolean docx, byte[] bytes) {
        @Override
        public String toString() {
            return "Datei[" + id + "]";
        }
    }

    /** Zahl der Dateien je Format. */
    public static final int JE_FORMAT = 20;

    private static final List<String> KURZ = List.of("Server", "Export", "offen", "erledigt", "Version 4.2",
            "Ticket #48213", "CHG0012345", "Dienst neu gestartet", "Berechtigungsfehler", "Abrechnungsexport",
            "ja", "nein", "Q3", "Benutzer", "Rolle", "Schema", "Tabelle", "Lösung", "Update", "Doku");

    private OfficeFehlalarmKorpus() {
    }

    /**
     * Die Saetze des Pools. Ein Satz, bei dem heute irgendein Scanner (ohne Profil, Profil A, Profil B) einen Fund
     * liefert, ist kein Satz "ohne schuetzenswerten Wert" und kommt nicht in den Korpus (Messung: {@link
     * #ausgeschlossen()}); der Korpus misst die Fehlalarme der Office-Verarbeitung (Restsuche, Umwandlung), nicht die
     * des Scanners auf Saetzen (das ist AK-79).
     */
    private static List<String> saetze(boolean nurOhneFund) {
        List<java.util.function.Function<String, List<de.skillshield.core.model.Finding>>> scanner = List.of(
                DateiTestHilfe.standard(), DateiTestHilfe.mitProfil("profil/profil-a.txt"),
                DateiTestHilfe.mitProfil("profil/profil-b.txt"));
        List<String> pool = new ArrayList<>();
        for (String korpus : List.of("profil/negativkorpus.txt", "geheimnis/wortliste.txt")) {
            for (String satz : DateiTestHilfe.saetze(korpus)) {
                if (satz.length() >= 12 && satz.length() <= 110 && satz.indexOf('\n') < 0 && satz.indexOf('\t') < 0
                        && satz.indexOf('\\') < 0) {
                    boolean fund = scanner.stream().anyMatch(s -> !s.apply(satz).isEmpty());
                    if (fund != nurOhneFund) {
                        pool.add(satz);
                    }
                }
            }
        }
        return pool;
    }

    /** Zahl der Saetze, die wegen eines Fundes nicht in den Korpus aufgenommen sind (Messwert fuer den Bericht). */
    public static int ausgeschlossen() {
        return saetze(false).size();
    }

    private static String zufallsSatz(List<String> pool, Random r) {
        return pool.get(r.nextInt(pool.size()));
    }

    /** Teilt einen Satz an einem Wortende in zwei bis drei Laeufe; die Laeufe ergeben zusammen den Satz. */
    private static String[] teile(String satz, Random r) {
        List<Integer> stellen = new ArrayList<>();
        for (int i = 1; i < satz.length() - 1; i++) {
            if (satz.charAt(i) == ' ') {
                stellen.add(i + 1);
            }
        }
        if (stellen.size() < 2 || r.nextInt(3) == 0) {
            return new String[] {satz};
        }
        int a = stellen.get(r.nextInt(stellen.size()));
        int b = stellen.get(r.nextInt(stellen.size()));
        if (a == b) {
            return new String[] {satz.substring(0, a), satz.substring(a)};
        }
        int von = Math.min(a, b);
        int bis = Math.max(a, b);
        return new String[] {satz.substring(0, von), satz.substring(von, bis), satz.substring(bis)};
    }

    private static Datei docx(int nr, List<String> pool) {
        Random r = new Random(20261211L + 1000L + nr);
        OoxmlBaukasten.Docx d = new OoxmlBaukasten.Docx();
        d.kern("title", "Betriebshandbuch").kern("creator", "Testautor").app("Company", "Beispielbetrieb");
        String kopf = "Betriebshandbuch Abrechnung " + (nr + 1);
        d.kopfzeile("default", kopf);
        String fuss = "Seite ";
        d.fusszeileMitSeitenzahl("default", fuss);
        int absaetze = 8 + r.nextInt(18);
        for (int i = 0; i < absaetze; i++) {
            String satz = zufallsSatz(pool, r);
            if (i == 2) {
                d.lesezeichen("Abschnitt1", satz);
            } else if (i == 4) {
                d.hyperlinkAnker(satz, "Abschnitt1");
            } else {
                d.absatzLaeufe(teile(satz, r));
            }
        }
        String[][] zellen = new String[3][3];
        for (int z = 0; z < 3; z++) {
            for (int s = 0; s < 3; s++) {
                zellen[z][s] = KURZ.get(r.nextInt(KURZ.size()));
            }
        }
        d.tabelle(zellen);
        if (nr % 3 == 0) {
            String notiz = zufallsSatz(pool, r);
            d.fussnote("Siehe Anmerkung", notiz);
        }
        return new Datei("docx-" + String.format("%02d", nr), true, d.bytes());
    }

    private static Datei xlsx(int nr, List<String> pool) {
        Random r = new Random(20261211L + 2000L + nr);
        OoxmlBaukasten.Xlsx x = new OoxmlBaukasten.Xlsx();
        x.kern("title", "Auswertung").kern("creator", "Testautor").app("Company", "Beispielbetrieb");
        int blaetter = 1 + r.nextInt(3);
        for (int b = 0; b < blaetter; b++) {
            OoxmlBaukasten.Blatt blatt = x.blatt(b == 0 ? "Tabelle1" : b == 1 ? "Daten" : "Archiv");
            if (b == 1) {
                blatt.zustand("hidden");
            }
            int zeilen = 3 + r.nextInt(10);
            for (int z = 1; z <= zeilen; z++) {
                String satz = r.nextInt(3) == 0 ? KURZ.get(r.nextInt(KURZ.size())) : zufallsSatz(pool, r);
                blatt.zelleText("A" + z, x.gemeinsam(satz));
                x.zaehleVerweis();
                blatt.zelleZahl("B" + z, Integer.toString(z * 3 + b));
                if (z == 2 && b == 0) {
                    blatt.zeileAusgeblendet(2);
                }
            }
        }
        x.definierterName("Druckbereich", "Tabelle1!$A$1:$B$3");
        return new Datei("xlsx-" + String.format("%02d", nr), false, x.bytes());
    }

    /**
     * Der Korpus: erst 20 {@code .docx}, dann 20 {@code .xlsx}. Die Einheiten liest der Selbsttest mit dem JDK aus
     * den Dateien (nicht aus einer Liste des Erzeugers).
     */
    public static List<Datei> alle() {
        List<String> pool = saetze(true);
        List<Datei> korpus = new ArrayList<>();
        for (int i = 0; i < JE_FORMAT; i++) {
            korpus.add(docx(i, pool));
        }
        for (int i = 0; i < JE_FORMAT; i++) {
            korpus.add(xlsx(i, pool));
        }
        return korpus;
    }
}
