package de.skillshield.io.bild;

import de.skillshield.io.bild.PruefbildMaler.Farben;
import de.skillshield.io.bild.PruefbildMaler.Format;
import de.skillshield.io.bild.PruefbildMaler.Gezeichnet;
import de.skillshield.io.bild.PruefbildMaler.Parameter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Der Positivkorpus der gezeichneten Pruefbilder (datei-import-screenshots T-4, AK-71, Plan Kap. 10): 44 Bilder mit
 * zusammen 200 Marken aller 14 Typen, die der Scanner heute liefert (je Typ mindestens 10), in Fliesstext, Tabelle
 * und Konsole, jedes Bild in vier Fassungen: sauber (dunkel auf hell, Schriftgroesse 11 bis 14, PNG), dunkel (hell auf
 * dunkel, Konsolenschrift), klein (Schriftgroesse 8 bis 9) und JPEG (Qualitaet 75). Eine Marke ist ein Wert mit Typ,
 * Text und Zeile des Soll-Textes; die Selbstpruefung verlangt, dass der Scanner jede Marke im Soll-Text vollstaendig
 * findet (Typ und Fundtext gleich) und dass es im Soll-Text keinen Fund ausser den Marken gibt. Nach jeder Marke steht
 * eine Zeile ohne Ziffer (die Erkenner der KV-Nummern lesen ihr Kontextwort ueber einen Zeilenumbruch hinweg), sonst
 * Fuellzeilen aus den Vorlagen des {@link BildFehlalarmKorpus} (ohne Fund). Eine Verbindungszeichenfolge traegt zwei
 * Marken (Host und Dienst).
 */
final class BildPositivKorpus {

    /** Zahl der Bilder. */
    static final int BILDER = 44;

    /** Die Art des Bildes. */
    enum Art { FLIESSTEXT, TABELLE, KONSOLE }

    /** Die Fassung eines Bildes. */
    enum Fassung { SAUBER, DUNKEL, KLEIN, JPEG75 }

    /**
     * Eine Marke.
     *
     * @param typ Typ des Fundes (Name des {@code FindingType})
     * @param text der Wert, wie er im Bild steht
     * @param zeile Index der Zeile im Soll-Text
     */
    record Marke(String typ, String text, int zeile) { }

    /**
     * Ein Bild des Korpus.
     *
     * @param nr Nummer ab 1
     * @param name Kennung
     * @param art Art
     * @param paare die Zeilen ({@code {text, null}} oder {@code {beschriftung, wert}})
     * @param marken die Marken
     */
    record PositivBild(int nr, String name, Art art, List<String[]> paare, List<Marke> marken) {

        /** Der Soll-Text. */
        List<String> zeilen() {
            return BildFehlalarmKorpus.soll(paare);
        }

        /** Die Zeichenparameter der Fassung. */
        Parameter parameter(Fassung f) {
            String proportional = art == Art.KONSOLE ? "Monospaced" : "Dialog";
            return switch (f) {
                case SAUBER -> Parameter.von(proportional, 11 + nr % 4, Farben.DUNKEL_AUF_HELL, Format.PNG);
                case DUNKEL -> Parameter.von("Monospaced", 12 + nr % 3, Farben.HELL_AUF_DUNKEL, Format.PNG);
                case KLEIN -> Parameter.von(proportional, 8 + nr % 2, Farben.DUNKEL_AUF_HELL, Format.PNG);
                case JPEG75 -> Parameter.von(proportional, 11 + nr % 4, Farben.DUNKEL_AUF_HELL, Format.JPEG75);
            };
        }

        /** Zeichnet die Fassung. */
        Gezeichnet zeichne(Fassung f) {
            return PruefbildMaler.zeichneTabelle(paare, parameter(f));
        }
    }

    /** Ein Eintrag beim Bauen: eine Zeile mit ihren Marken (Typ und Text). */
    private record Eintrag(String[] paar, List<String[]> marken) { }

    private BildPositivKorpus() { }

    /** Die Zeile zu einem Typ in der Art; {@code werte} sind die Werte (bei {@code DBDIENST} Host und Dienst). */
    private static Eintrag eintrag(Art art, String typ, int n) {
        String w = BildTestwerte.wert(typ, n);
        boolean tabelle = art == Art.TABELLE;
        boolean konsole = art == Art.KONSOLE;
        return switch (typ) {
            case "EMAIL" -> zeile(tabelle ? "E-Mail:" : null, konsole ? "$ mail -s Bericht " + w
                    : "Bitte die Rückmeldung an " + w + " senden.", w, typ);
            case "IP" -> zeile(tabelle ? "IP-Adresse:" : null, konsole ? "$ ping -c 2 " + w
                    : "Der Dienst antwortet nicht auf " + w + ".", w, typ);
            case "URL" -> zeile(tabelle ? "Wiki:" : null, konsole ? "$ curl -I " + w
                    : "Die Anleitung steht unter " + w + " bereit.", w, typ);
            case "PFAD" -> zeile(tabelle ? "Protokolldatei:" : null, konsole ? "$ tail -n 20 " + w
                    : "Die Protokolldatei liegt unter " + w + ".", w, typ);
            case "HOST" -> zeile(tabelle ? "Server:" : null, konsole ? "$ nslookup " + w
                    : "Der Export läuft auf dem Server " + w + ".", w, typ);
            case "DBDIENST" -> {
                String ziel = BildTestwerte.jdbc(n);
                String host = BildTestwerte.host(n);
                String dienst = BildTestwerte.dienst(n);
                String satz = konsole ? "url=" + ziel : "Die Verbindung lautet " + ziel + " und bleibt gleich.";
                String[] paar = tabelle ? new String[] {"Verbindung:", ziel} : new String[] {satz, null};
                yield new Eintrag(paar, List.of(new String[] {"HOST", host}, new String[] {"DBDIENST", dienst}));
            }
            case "PASSWORT" -> zeile(tabelle ? "Passwort:" : null, konsole ? "Password: " + w
                    : "Temporäres Passwort für das Dienstkonto: " + w, w, typ);
            case "TOKEN" -> zeile(tabelle ? "API-Key:" : null, konsole ? "api_key=" + w
                    : "Der Zugriff erfolgt mit API-Key: " + w, w, typ);
            case "TELEFON" -> zeile(tabelle ? "Telefon:" : null, konsole ? "Tel. " + w
                    : "Rückfragen bitte unter Tel. " + w + " stellen.", w, typ);
            case "NAME" -> zeile(tabelle ? "Melder:" : null, konsole ? "Melder: " + w
                    : "Der Vorgang wurde von Herrn " + w + " gemeldet.", w, typ);
            case "IK" -> zeile(tabelle ? "IK:" : null, konsole ? "IK: " + w : "Das Institutionskennzeichen IK: " + w
                    + " gehört zum Test.", w, typ);
            case "LANR" -> zeile(tabelle ? "LANR:" : null, konsole ? "LANR: " + w : "Die Arztnummer LANR: " + w
                    + " gehört zum Test.", w, typ);
            case "KVNR" -> zeile(tabelle ? "KVNR:" : null, konsole ? "KVNR: " + w
                    : "Die Versichertennummer KVNR: " + w + " gehört zum Test.", w, typ);
            case "BSNR" -> zeile(tabelle ? "BSNR:" : null, konsole ? "BSNR: " + w
                    : "Die Betriebsstättennummer BSNR: " + w + " gehört zum Test.", w, typ);
            default -> throw new IllegalArgumentException("Typ unbekannt");
        };
    }

    /** Mit Beschriftung zwei Spalten (Beschriftung, Wert), sonst eine Zeile mit dem Text. */
    private static Eintrag zeile(String beschriftung, String text, String wert, String typ) {
        String[] paar = beschriftung != null ? new String[] {beschriftung, wert} : new String[] {text, null};
        List<String[]> marken = new ArrayList<>();
        marken.add(new String[] {typ, wert});
        return new Eintrag(paar, marken);
    }

    private static int artFuellung(Art art) {
        return switch (art) {
            case FLIESSTEXT -> 6;
            case TABELLE -> 0;
            case KONSOLE -> 1;
        };
    }

    private static int artNeutral(Art art) {
        return switch (art) {
            case FLIESSTEXT -> 2;
            case TABELLE -> 0;
            case KONSOLE -> 1;
        };
    }

    /** Alle Bilder in fester Reihenfolge. */
    static List<PositivBild> alle() {
        List<PositivBild> l = new ArrayList<>();
        int zaehler = 0;
        for (int nr = 1; nr <= BILDER; nr++) {
            Art art = Art.values()[(nr - 1) % 3];
            Random r = new Random(20261215L * 29 + nr);
            int marken = nr % 4 == 0 ? 5 : 4;
            List<Eintrag> eintraege = new ArrayList<>();
            for (int i = 0; i < marken; i++) {
                String typ = BildTestwerte.TYPEN.get(zaehler % BildTestwerte.TYPEN.size());
                eintraege.add(eintrag(art, typ, zaehler / BildTestwerte.TYPEN.size() + nr));
                zaehler++;
            }
            Collections.shuffle(eintraege, r);
            // Nach jeder Marke steht eine Zeile ohne Ziffer; weitere Fuellzeilen nur davor oder dahinter (nicht
            // zwischen Marke und dieser Zeile), damit kein Kontextwort einer KV-Nummer in die naechste Zeile reicht.
            int fuell = 7 + r.nextInt(4);
            int start = r.nextInt(5);
            List<List<Eintrag>> luecken = new ArrayList<>();
            for (int i = 0; i <= eintraege.size(); i++) {
                luecken.add(new ArrayList<>());
            }
            for (int i = 0; i < fuell; i++) {
                luecken.get(r.nextInt(luecken.size())).add(
                        new Eintrag(BildFehlalarmKorpus.paar(artFuellung(art), r, start + i), List.of()));
            }
            List<String[]> paare = new ArrayList<>();
            List<Marke> liste = new ArrayList<>();
            for (int i = 0; i <= eintraege.size(); i++) {
                List<Eintrag> folge = new ArrayList<>(luecken.get(i));
                if (i > 0) {
                    folge.add(0, new Eintrag(BildFehlalarmKorpus.neutral(artNeutral(art), nr + i), List.of()));
                    folge.add(0, eintraege.get(i - 1));
                }
                for (Eintrag e : folge) {
                    for (String[] m : e.marken()) {
                        liste.add(new Marke(m[0], m[1], paare.size()));
                    }
                    paare.add(e.paar());
                }
            }
            String name = String.format(Locale.ROOT, "positiv-%02d-%s", nr, art.name().toLowerCase(Locale.ROOT));
            l.add(new PositivBild(nr, name, art, paare, liste));
        }
        return l;
    }
}
