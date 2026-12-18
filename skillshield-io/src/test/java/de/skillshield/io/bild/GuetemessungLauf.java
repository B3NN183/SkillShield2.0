package de.skillshield.io.bild;

import de.skillshield.core.model.Finding;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.bild.BildFehlalarmKorpus.FehlalarmBild;
import de.skillshield.io.bild.BildPositivKorpus.Fassung;
import de.skillshield.io.bild.BildPositivKorpus.Marke;
import de.skillshield.io.bild.BildPositivKorpus.PositivBild;
import de.skillshield.io.bild.BilderOhneText.OhneText;
import de.skillshield.io.bild.GuetemessungAuswertung.Lage;
import de.skillshield.io.bild.GuetemessungAuswertung.PflichtUrteil;
import de.skillshield.io.bild.GuetemessungAuswertung.Urteil;
import de.skillshield.io.bild.GuetemessungAuswertung.Woerter;
import de.skillshield.io.bild.OcrMessHilfe.Einstellung;
import de.skillshield.io.bild.OcrMessHilfe.Erkannt;
import de.skillshield.io.bild.OcrMessHilfe.Grau;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

/**
 * Die Messreihe der Guete von datei-import-screenshots T-5 (D-17, AK-17, AK-18, AK-26, AK-69 bis AK-73, N-31): erkennt
 * die Pruefbilder aus T-4 mit einer {@link Einstellung} und rechnet die Kennzahlen aus. Das Ergebnis besteht nur aus
 * Zahlen und festen Ursachen (N-30 Nr. 1): kein erkannter Text, kein Fundwert. Nur Testcode; ruft Tesseract nur ueber
 * {@link OcrMessHilfe} auf.
 */
final class GuetemessungLauf {

    /** Wie viel vom Pruefstand gemessen wird. */
    enum Umfang {
        /** Eine kleine, feste Auswahl (normaler Build). */
        KLEIN,
        /** Alle Bilder. */
        VOLL
    }

    /** Die Liste "Muss stehen bleiben" (gleich der Liste in {@code BildKorpusSelbstpruefungTest}, AK-69, AK-70). */
    static final List<String> MUSS_STEHEN_BLEIBEN = List.of("Ticket #48213", "Version 4.2", "CHG0012345", "Export",
            "Abrechnungsexport", "Dienst neu gestartet", "Berechtigungsfehler", "Benutzer", "Rolle", "AD-Gruppe",
            "Schema", "Tabelle", "Verbindung", "Doku", "Lösung", "Update", "Temporäres Passwort für",
            "jdbc:oracle:thin:@", ":1521", "0x80070005", "Wartungsfenster", "Caused by", "Exception in thread",
            "Traceback", "Datei Bearbeiten");

    /**
     * Ein vorbereitetes Pruefbild.
     *
     * @param name Kennung
     * @param grau die Grauwerte
     * @param soll der Soll-Text (leer bei Bildern ohne Text); fuer den Idealwerte-Test der Rechnung ohne Tesseract
     * @param bytes die Bytes der Bilddatei (T-13: die Messung mit dem Produkt liest die Datei selbst)
     */
    record Bild(String name, Grau grau, String soll, byte[] bytes) { }

    /** Ergebnis einer Reihe: Kennzahlen (Name, Wert) und Zeilen zur Ansicht. */
    record Ergebnis(Einstellung einstellung, Umfang umfang, Map<String, Double> werte, List<String> zeilen) {
        double wert(String name) {
            Double d = werte.get(name);
            if (d == null) {
                throw new IllegalArgumentException("Kennzahl fehlt: " + name);
            }
            return d;
        }
    }

    private static final Function<String, List<Finding>> OHNE_PROFIL = DateiTestHilfe.standard();
    private static final Function<String, List<Finding>> MIT_PROFIL = DateiTestHilfe.mitProfil("profil/profil-b.txt");

    private static Map<String, Bild> zwischen;

    private GuetemessungLauf() { }

    private static Bild bild(String name, byte[] bytes, String soll) {
        return new Bild(name, OcrMessHilfe.ausBytes(bytes), soll, bytes);
    }

    private static boolean dabei(Umfang u, int nr, int von, int schritt, int klein) {
        return u == Umfang.VOLL || (nr - von) % schritt == 0 && nr - von < klein * schritt;
    }

    private static synchronized Bild geholt(String schluessel, java.util.function.Supplier<Bild> bauer) {
        if (zwischen == null) {
            zwischen = new LinkedHashMap<>();
        }
        return zwischen.computeIfAbsent(schluessel, k -> bauer.get());
    }

    static Bild positiv(PositivBild b, Fassung f) {
        return geholt("p" + b.nr() + f, () -> bild(b.name() + "-" + f, b.zeichne(f).bytes(),
                String.join("\n", b.zeilen())));
    }

    static Bild fehlalarm(FehlalarmBild b) {
        return geholt("f" + b.nr(), () -> bild(b.name(), b.zeichne().bytes(), String.join("\n", b.zeilen())));
    }

    static Bild ohneText(OhneText b) {
        return geholt("o" + b.nr(), () -> bild(b.name(), b.bytes(), ""));
    }

    static Bild ticket(ReferenzTicketBild.Fassung f) {
        return geholt("t" + f, () -> bild("ticket-" + f, ReferenzTicketBild.zeichne(f).bytes(),
                DateiTestHilfe.kernText("geheimnis/referenz-ticket.txt")));
    }

    static Bild umlaut(int welche) {
        return geholt("u" + welche, () -> bild("umlaut-" + welche, (welche == 0 ? UmlautBilder.deutsch()
                : welche == 1 ? UmlautBilder.englisch() : UmlautBilder.gesamt()).bytes(),
                String.join("\n", welche == 0 ? UmlautBilder.DEUTSCH : welche == 1 ? UmlautBilder.ENGLISCH
                        : UmlautBilder.beide())));
    }

    static Bild tabelle() {
        return geholt("tab", () -> bild("tabelle", TabellenBild.zeichne().bytes(),
                String.join("\n", TabellenBild.zeilen())));
    }

    private static String prozent(double d) {
        return String.format(Locale.ROOT, "%.1f", d * 100);
    }

    private static double anteil(int a, int b) {
        return b == 0 ? 0 : (double) a / b;
    }

    // ------------------------------------------------------------------------------------------------ Reihe

    /** Misst eine Einstellung ueber die Bilder des Umfangs. */
    static Ergebnis messe(Einstellung e, Umfang u) {
        return messe(e, u, b -> OcrMessHilfe.erkenne(e, b.grau()));
    }

    /**
     * Wie {@link #messe(Einstellung, Umfang)}, aber mit einer frei waehlbaren Erkennung. Der Test ohne Tesseract gibt
     * Soll-Text als "erkannten" Text zurueck und prueft damit die Idealwerte der Aggregation.
     */
    static Ergebnis messe(Einstellung e, Umfang u, Function<Bild, Erkannt> erkennung) {
        Map<String, Double> w = new TreeMap<>();
        List<String> z = new ArrayList<>();
        long[] zeit = new long[2];
        int[] bilder = new int[1];
        Function<Bild, Erkannt> lauf = b -> {
            Erkannt r = erkennung.apply(b);
            zeit[0] += r.nanosErkennen() + r.nanosVorbereitung();
            bilder[0]++;
            return r;
        };
        z.add("Einstellung " + e.kennung() + " Umfang " + u);
        Lage[] lagen = new Lage[] {Lage.NULL, Lage.NULL, Lage.NULL}; // Positiv, Fehlalarm, Ticket
        positivReihe(u, lauf, w, z, lagen);
        fehlalarmReihe(u, lauf, w, z, lagen);
        ohneTextReihe(u, lauf, w, z);
        umlautReihe(lauf, w, z);
        tabellenReihe(lauf, w, z);
        ticketReihe(lauf, w, z, lagen);
        // Zum Vergleich: dieselben Zaehler am Soll-Text (so steht der Text in einer Textdatei), je Bild einmal
        Lage soll = Lage.NULL;
        for (PositivBild b : BildPositivKorpus.alle()) {
            if (dabei(u, b.nr(), 1, 5, 8)) {
                String t = String.join("\n", b.zeilen());
                soll = soll.plus(GuetemessungAuswertung.lage(t, OHNE_PROFIL.apply(t)));
            }
        }
        lageSchluessel(w, "lage.soll", soll);
        lageSchluessel(w, "lage.positiv", lagen[0]);
        lageSchluessel(w, "lage.fehlalarm", lagen[1]);
        lageSchluessel(w, "lage.ticket", lagen[2]);
        z.add("Lage (KV-Kontextwort am Zeilenende), Summe je Korpus: Soll-Text Positivkorpus " + lageText(soll)
                + "; Positivkorpus (alle Fassungen) " + lageText(lagen[0]) + "; Fehlalarmkorpus " + lageText(lagen[1])
                + "; Referenz-Ticket A, B, C " + lageText(lagen[2]));
        w.put("zeit.gesamtMs", (double) (zeit[0] / 1_000_000));
        w.put("zeit.bilder", (double) bilder[0]);
        w.put("zeit.proBildMs", bilder[0] == 0 ? 0 : (double) (zeit[0] / 1_000_000) / bilder[0]);
        return new Ergebnis(e, u, w, z);
    }

    private static void lageSchluessel(Map<String, Double> w, String praefix, Lage l) {
        w.put(praefix + ".kontextwoerter", (double) l.kontextwoerter());
        w.put(praefix + ".zeilenende", (double) l.amZeilenende());
        w.put(praefix + ".folgezeileFund", (double) l.folgezeileMitFund());
        w.put(praefix + ".folgezeileNichtLeerFund", (double) l.folgezeileNichtLeerMitFund());
    }

    private static String lageText(Lage l) {
        return "Kontextwoerter " + l.kontextwoerter() + ", am Zeilenende " + l.amZeilenende()
                + ", direkte Folgezeile mit Fund " + l.folgezeileMitFund()
                + ", naechste nicht leere Folgezeile mit Fund " + l.folgezeileNichtLeerMitFund();
    }

    private static void positivReihe(Umfang u, Function<Bild, Erkannt> lauf, Map<String, Double> w, List<String> z,
            Lage[] lagen) {
        List<PositivBild> alle = BildPositivKorpus.alle();
        for (Fassung f : Fassung.values()) {
            int marken = 0;
            int gefunden = 0;
            int teilweise = 0;
            int kv = 0;
            int nicht = 0;
            int bilder = 0;
            double fehler = 0;
            double sollZeichen = 0;
            Lage fassungLage = Lage.NULL;
            Map<String, int[]> jeTyp = new TreeMap<>(); // {marken, gefunden, teilweise, kv, nicht}
            Map<String, Integer> ursachen = new TreeMap<>();
            Map<String, Integer> typUrsachen = new TreeMap<>();
            for (PositivBild b : alle) {
                if (!dabei(u, b.nr(), 1, 5, 8)) {
                    continue;
                }
                bilder++;
                Bild p = positiv(b, f);
                Erkannt r = lauf.apply(p);
                String ocr = GuetemessungAuswertung.bereinigt(r.text());
                List<Finding> funde = OHNE_PROFIL.apply(ocr);
                Lage lage = GuetemessungAuswertung.lage(ocr, funde);
                lagen[0] = lagen[0].plus(lage);
                fassungLage = fassungLage.plus(lage);
                Set<Finding> verbraucht = new HashSet<>();
                for (Marke m : b.marken()) {
                    Urteil ur = GuetemessungAuswertung.urteil(m, b.zeilen(), ocr, funde, verbraucht);
                    marken++;
                    int[] t = jeTyp.computeIfAbsent(m.typ(), k -> new int[5]);
                    t[0]++;
                    switch (ur.ausgang()) {
                        case GEFUNDEN -> {
                            gefunden++;
                            t[1]++;
                        }
                        case TEILWEISE -> {
                            teilweise++;
                            t[2]++;
                            ursachen.merge("teilweise: " + ur.ursache(), 1, Integer::sum);
                            typUrsachen.merge(m.typ() + ": teilweise, " + ur.ursache(), 1, Integer::sum);
                        }
                        case ANDERER_TYP_KV -> {
                            kv++;
                            t[3]++;
                        }
                        case NICHT_GEFUNDEN -> {
                            nicht++;
                            t[4]++;
                            ursachen.merge("nicht gefunden: " + ur.ursache(), 1, Integer::sum);
                            typUrsachen.merge(m.typ() + ": nicht gefunden, " + ur.ursache(), 1, Integer::sum);
                        }
                        default -> throw new IllegalStateException();
                    }
                }
                fehler += GuetemessungAuswertung.zeichenfehler(b.zeilen(), r.text());
                sollZeichen += GuetemessungAuswertung.sollZeichen(b.zeilen());
            }
            String n = "wieder." + f.name().toLowerCase(Locale.ROOT);
            w.put(n + ".bilder", (double) bilder);
            w.put(n + ".marken", (double) marken);
            w.put(n + ".gefunden", (double) gefunden);
            w.put(n + ".anteil", anteil(gefunden, marken));
            w.put(n + ".anteilMitKv", anteil(gefunden + kv, marken));
            w.put(n + ".cer", sollZeichen == 0 ? 0 : fehler / sollZeichen);
            double min = 1;
            String minTyp = "-";
            for (Map.Entry<String, int[]> t : jeTyp.entrySet()) {
                double a = anteil(t.getValue()[1], t.getValue()[0]);
                if (a < min) {
                    min = a;
                    minTyp = t.getKey();
                }
            }
            w.put(n + ".minTyp", min);
            lageSchluessel(w, n + ".lage", fassungLage);
            w.put(n + ".anderesTypKv", (double) kv);
            z.add("Wiederfinden " + f + ": Bilder " + bilder + ", Marken " + marken + ", gefunden " + gefunden
                    + " (" + prozent(anteil(gefunden, marken)) + " %), teilweise " + teilweise + ", gefunden anderer "
                    + "Typ (KV-Kontext am Zeilenende) " + kv + ", nicht gefunden " + nicht + ", schlechtester Typ "
                    + minTyp + " " + prozent(min) + " %, Zeichenfehlerrate " + prozent(sollZeichen == 0 ? 0
                    : fehler / sollZeichen) + " %");
            for (Map.Entry<String, int[]> t : jeTyp.entrySet()) {
                int[] a = t.getValue();
                z.add("  Typ " + t.getKey() + ": Marken " + a[0] + ", gefunden " + a[1] + ", teilweise " + a[2]
                        + ", anderer Typ KV " + a[3] + ", nicht " + a[4]);
            }
            for (Map.Entry<String, Integer> t : ursachen.entrySet()) {
                z.add("  Ursache " + t.getKey() + ": " + t.getValue());
            }
            for (Map.Entry<String, Integer> t : typUrsachen.entrySet()) {
                z.add("  Ursache je Typ " + t.getKey() + ": " + t.getValue());
            }
        }
    }

    private static void fehlalarmReihe(Umfang u, Function<Bild, Erkannt> lauf, Map<String, Double> w,
            List<String> z, Lage[] lagen) {
        int bilder = 0;
        int woerter = 0;
        int zeichen = 0;
        int zeichenRoh = 0;
        int funde = 0;
        int m26 = 0;
        int m3 = 0;
        Map<String, Integer> ursachen = new TreeMap<>();
        Map<String, Integer> jeTyp = new TreeMap<>();
        int[] terme = new int[3 * MUSS_STEHEN_BLEIBEN.size()];
        int bilderMitFund = 0;
        for (FehlalarmBild b : BildFehlalarmKorpus.alle()) {
            if (!dabei(u, b.nr(), 1, 6, 8)) {
                continue;
            }
            bilder++;
            woerter += b.woerter();
            zeichen += GuetemessungAuswertung.sollZeichen(b.zeilen());
            for (String zeile : b.zeilen()) {
                zeichenRoh += zeile.length();
            }
            Bild p = fehlalarm(b);
            Erkannt r = lauf.apply(p);
            String ocr = GuetemessungAuswertung.bereinigt(r.text());
            List<Finding> f = OHNE_PROFIL.apply(ocr);
            lagen[1] = lagen[1].plus(GuetemessungAuswertung.lage(ocr, f));
            funde += f.size();
            bilderMitFund += f.isEmpty() ? 0 : 1;
            for (Finding x : f) {
                ursachen.merge(GuetemessungAuswertung.ursacheFehlalarm(ocr, x), 1, Integer::sum);
                jeTyp.merge(x.type().name(), 1, Integer::sum);
            }
            Woerter wo = GuetemessungAuswertung.woerterAusTsv(r.tsv());
            if (GuetemessungAuswertung.ohneText(ocr)) {
                m3++;
            } else if (wo.ablehnung()) {
                m26++;
            }
            String sollText = String.join("\n", GuetemessungAuswertung.zeilen(
                    GuetemessungAuswertung.vergleichstext(b.zeilen())));
            String ocrEng = GuetemessungAuswertung.vergleichstext(GuetemessungAuswertung.zeilen(ocr));
            List<Finding> fe = OHNE_PROFIL.apply(ocrEng);
            for (int i = 0; i < MUSS_STEHEN_BLEIBEN.size(); i++) {
                String t = MUSS_STEHEN_BLEIBEN.get(i);
                int imSoll = GuetemessungAuswertung.vorkommen(sollText, t);
                int gelesen = Math.min(imSoll, GuetemessungAuswertung.vorkommen(ocrEng, t));
                terme[3 * i] += imSoll;
                terme[3 * i + 1] += gelesen;
                terme[3 * i + 2] += gelesen - Math.min(gelesen,
                        GuetemessungAuswertung.vorkommenOhneFund(ocrEng, t, fe));
            }
        }
        w.put("fa.bilder", (double) bilder);
        w.put("fa.woerter", (double) woerter);
        w.put("fa.funde", (double) funde);
        w.put("fa.je1000", woerter == 0 ? 0 : 1000.0 * funde / woerter);
        w.put("fa.ablehnungM26", (double) m26);
        w.put("fa.ablehnungM3", (double) m3);
        int soll = 0;
        int gelesen = 0;
        int erfasst = 0;
        for (int i = 0; i < MUSS_STEHEN_BLEIBEN.size(); i++) {
            soll += terme[3 * i];
            gelesen += terme[3 * i + 1];
            erfasst += terme[3 * i + 2];
        }
        w.put("muss.soll", (double) soll);
        w.put("muss.gelesen", (double) gelesen);
        w.put("muss.erfasst", (double) erfasst);
        w.put("fa.zeichenVergleichstext", (double) zeichen);
        w.put("fa.zeichenZeilenlaengen", (double) zeichenRoh);
        z.add("Fehlalarm: Bilder " + bilder + ", Woerter " + woerter + ", Zeichen (Vergleichstext) " + zeichen
                + ", Zeichen (Summe der Zeilenlaengen) " + zeichenRoh + ", Funde " + funde
                + " (" + String.format(Locale.ROOT, "%.2f", woerter == 0 ? 0 : 1000.0 * funde / woerter)
                + " je 1000 Woerter), Bilder mit Fund " + bilderMitFund + ", Ablehnung M-26 " + m26 + ", M-3 " + m3);
        for (Map.Entry<String, Integer> t : ursachen.entrySet()) {
            z.add("  Ursache " + t.getKey() + ": " + t.getValue());
        }
        for (Map.Entry<String, Integer> t : jeTyp.entrySet()) {
            z.add("  Typ " + t.getKey() + ": " + t.getValue());
        }
        z.add("Muss stehen bleiben: Vorkommen im Soll-Text " + soll + ", richtig gelesen " + gelesen
                + ", davon von einem Fund erfasst " + erfasst);
        for (int i = 0; i < MUSS_STEHEN_BLEIBEN.size(); i++) {
            if (terme[3 * i] != terme[3 * i + 1] || terme[3 * i + 2] != 0) {
                z.add("  Eintrag " + (i + 1) + " (" + MUSS_STEHEN_BLEIBEN.get(i) + "): Soll " + terme[3 * i]
                        + ", gelesen " + terme[3 * i + 1] + ", erfasst " + terme[3 * i + 2]);
            }
        }
    }

    private static void ohneTextReihe(Umfang u, Function<Bild, Erkannt> lauf, Map<String, Double> w,
            List<String> z) {
        int bilder = 0;
        int m3 = 0;
        int m26 = 0;
        int geladen = 0;
        List<String> geladenZeilen = new ArrayList<>();
        for (OhneText b : BilderOhneText.alle()) {
            if (!dabei(u, b.nr(), 1, 3, 7)) {
                continue;
            }
            bilder++;
            Erkannt r = lauf.apply(ohneText(b));
            String ocr = GuetemessungAuswertung.bereinigt(r.text());
            Woerter wo = GuetemessungAuswertung.woerterAusTsv(r.tsv());
            if (GuetemessungAuswertung.ohneText(ocr)) {
                m3++;
            } else if (wo.ablehnung()) {
                m26++;
            } else {
                geladen++;
                geladenZeilen.add("  geladen: " + b.name() + ", Woerter " + wo.gesamt() + ", unsicher "
                        + wo.unsicher() + ", Zeichen " + ocr.strip().length());
            }
        }
        w.put("ohne.bilder", (double) bilder);
        w.put("ohne.m3", (double) m3);
        w.put("ohne.m26", (double) m26);
        w.put("ohne.geladen", (double) geladen);
        z.add("Bilder ohne Text: Bilder " + bilder + ", M-3 " + m3 + ", M-26 " + m26 + ", geladen (Fehler) "
                + geladen);
        z.addAll(geladenZeilen);
    }

    private static void umlautReihe(Function<Bild, Erkannt> lauf, Map<String, Double> w, List<String> z) {
        String[] namen = {"deutsch", "englisch", "gesamt"};
        List<List<String>> soll = List.of(UmlautBilder.DEUTSCH, UmlautBilder.ENGLISCH, UmlautBilder.beide());
        for (int i = 0; i < 3; i++) {
            Erkannt r = lauf.apply(umlaut(i));
            int fehler = GuetemessungAuswertung.zeichenfehler(soll.get(i), r.text());
            int zeichen = GuetemessungAuswertung.sollZeichen(soll.get(i));
            double cer = anteil(fehler, zeichen);
            w.put("umlaut." + namen[i] + ".cer", cer);
            z.add("Umlaut-Bild " + namen[i] + ": Zeichen " + zeichen + ", Fehler " + fehler + ", Zeichenfehlerrate "
                    + prozent(cer) + " %");
        }
    }

    private static void tabellenReihe(Function<Bild, Erkannt> lauf, Map<String, Double> w, List<String> z) {
        Erkannt r = lauf.apply(tabelle());
        String ocr = GuetemessungAuswertung.bereinigt(r.text());
        int streng = 0;
        int tolerant = 0;
        List<String[]> paare = TabellenBild.paare();
        for (String[] p : paare) {
            streng += GuetemessungAuswertung.tabellenzeileStreng(p[0], p[1], ocr) ? 1 : 0;
            tolerant += GuetemessungAuswertung.tabellenzeileTolerant(p[0], p[1], ocr) ? 1 : 0;
        }
        w.put("tabelle.streng", anteil(streng, paare.size()));
        w.put("tabelle.tolerant", anteil(tolerant, paare.size()));
        z.add("Tabellenbild: Zeilen " + paare.size() + ", Beschriftung und Wert in einer Zeile (genau) " + streng
                + " (" + prozent(anteil(streng, paare.size())) + " %), (mit bis zu 20 % Zeichenfehlern) " + tolerant
                + " (" + prozent(anteil(tolerant, paare.size())) + " %)");
    }

    private static void ticketReihe(Function<Bild, Erkannt> lauf, Map<String, Double> w, List<String> z,
            Lage[] lagen) {
        String ticket = DateiTestHilfe.kernText("geheimnis/referenz-ticket.txt");
        for (ReferenzTicketBild.Fassung f : ReferenzTicketBild.Fassung.values()) {
            Erkannt r = lauf.apply(ticket(f));
            String ocr = GuetemessungAuswertung.bereinigt(r.text());
            for (int variante = 0; variante < 2; variante++) {
                Function<String, List<Finding>> scanner = variante == 0 ? OHNE_PROFIL : MIT_PROFIL;
                String profil = variante == 0 ? "ohne" : "mit";
                List<Finding> sollFunde = scanner.apply(ticket);
                List<Finding> ocrFunde = scanner.apply(ocr);
                if (variante == 0) {
                    Lage l = GuetemessungAuswertung.lage(ocr, ocrFunde);
                    lagen[2] = lagen[2].plus(l);
                    lageSchluessel(w, "lage.ticket." + f, l);
                }
                Set<String> pflicht = new java.util.LinkedHashSet<>();
                Map<String, String> typen = new LinkedHashMap<>();
                for (Finding s : sollFunde) {
                    pflicht.add(s.originalValue());
                    typen.putIfAbsent(s.originalValue(), s.type().name());
                }
                EnumMap<GuetemessungAuswertung.PflichtAusgang, Integer> zaehl = new EnumMap<>(
                        GuetemessungAuswertung.PflichtAusgang.class);
                List<String> luecken = new ArrayList<>();
                for (String wert : pflicht) {
                    PflichtUrteil pu = GuetemessungAuswertung.pflicht(wert, ticket, ocr, ocrFunde);
                    zaehl.merge(pu.ausgang(), 1, Integer::sum);
                    if (pu.ausgang() != GuetemessungAuswertung.PflichtAusgang.ERSETZT) {
                        luecken.add("    Luecke Typ " + typen.get(wert) + ": " + pu.ausgang() + ", Ursache "
                                + pu.ursache());
                    }
                }
                int ersetzt = zaehl.getOrDefault(GuetemessungAuswertung.PflichtAusgang.ERSETZT, 0);
                int mitFalsch = ersetzt
                        + zaehl.getOrDefault(GuetemessungAuswertung.PflichtAusgang.ERSETZT_FALSCH_GELESEN, 0);
                GuetemessungAuswertung.Zusaetzliche zus = GuetemessungAuswertung.zusaetzliche(pflicht, ocr, ocrFunde);
                int zusaetzlich = zus.alle();
                int zusaetzlichKv = zus.kvKontext();
                String n = "ref." + f + "." + profil;
                w.put(n + ".pflicht", (double) pflicht.size());
                w.put(n + ".ersetzt", anteil(ersetzt, pflicht.size()));
                w.put(n + ".ersetztMitFalschGelesen", anteil(mitFalsch, pflicht.size()));
                w.put(n + ".zusaetzlicheFunde", (double) zusaetzlich);
                w.put(n + ".zusaetzlicheFundeAehnlich", (double) zus.aehnlich());
                z.add("Referenz-Ticket " + f + " " + profil + " Profil: Pflichtwerte " + pflicht.size() + ", ersetzt "
                        + ersetzt + " (" + prozent(anteil(ersetzt, pflicht.size())) + " %), davon mit falsch "
                        + "gelesener Stelle zusaetzlich " + (mitFalsch - ersetzt) + " (" + prozent(anteil(mitFalsch,
                        pflicht.size())) + " %), zusaetzliche Funde ohne Pflichtwert " + zusaetzlich + " (davon einem "
                        + "Pflichtwert aehnlich " + zus.aehnlich() + ", davon KV-Kontext ueber Zeilenumbruch "
                        + zusaetzlichKv + ")");
                z.addAll(luecken);
            }
        }
    }
}
