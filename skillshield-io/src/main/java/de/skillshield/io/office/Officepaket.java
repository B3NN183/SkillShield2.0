package de.skillshield.io.office;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateiformat;
import de.skillshield.io.Teilart;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Ein geprueftes Office-Paket ({@code .docx} oder {@code .xlsx}, datei-import-stufe1 T-4, D-23, D-24; AK-20 bis AK-33).
 * {@link #laden} fuehrt die Pruefungen der Reihenfolge aus Plan Kap. 6.2 bis "Paket geprueft" aus (Schritte 4 bis 10);
 * {@link #schreiben} baut aus dem geladenen Paket immer ein neues Archiv: Teile ohne Ersetzung byte-gleich, Teile mit
 * Ersetzung neu aus dem Ereignisstrom ({@link XmlSchreiber}), Eigenschaftsteile durch feste leere Wurzelelemente.
 * Zerlegung in Einheiten, Restsuche und Ersetzungsplan folgen in T-5 und T-6; hier gibt es nur die generische
 * Segment-Ersetzung.
 *
 * <p><b>Pruefreihenfolge in {@link #laden}</b> (der erste Fehler gewinnt):
 * <ol>
 * <li>Archiv: {@link ZipLeser} (M-7, M-8, M-10, M-11).</li>
 * <li>{@code [Content_Types].xml} fehlt oder ist ungueltig: M-7 (XML-Fehler M-12). Jeder Teil hat einen Inhaltstyp;
 * jede Ausnahme-Angabe nennt einen vorhandenen Teil, jede Standard-Endung wird benutzt (sonst M-7).</li>
 * <li>Hauptteil: genau ein Verweis {@code officeDocument} im Paket, sein Ziel ist da und hat den Inhaltstyp des
 * Formats; makrofaehiger Typ M-9, Vorlage, anderes Format, falscher Typ M-7.</li>
 * <li>Jeder Teil nach Positivliste ({@link Paketregeln}): Makros und ActiveX M-9, sonst M-13 mit Teilart.</li>
 * <li>Jeder Teil als XML (M-12), jeder Namensraum zulaessig (M-13 "sonstiges").</li>
 * <li>Jeder Verweis: Typ je Quellteil zulaessig, extern nur Hyperlink, sonst M-13; ein fehlendes Ziel M-7.</li>
 * </ol>
 *
 * <p>Aus den Inhaltstypen und Verweisen werden keine Werte weitergegeben: Ausnahmen tragen nur den Aufzaehlungswert
 * (D-27). Bekannte Grenze G-30: Eine Standard-Endung in {@code [Content_Types].xml}, die kein Teil benutzt, oder eine
 * Ausnahme fuer einen fehlenden Teil macht die Datei zu M-7 (damit der Wert der Restsuche entfallen kann, D-24 b).
 */
public final class Officepaket {

    /** Ein Teil des Pakets mit Inhaltstyp, Einstufung und entpackten Bytes. {@code toString()} nennt keinen Namen. */
    public record Teil(String name, String typ, Paketregeln.Einstufung einstufung, byte[] daten) {
        @Override
        public String toString() {
            return "Teil[" + einstufung.rolle() + ", " + daten.length + " Byte]";
        }
    }

    private static final String INHALTSTYPEN_TEIL = "[content_types].xml";
    private static final String WURZEL_VERWEISE = "_rels/.rels";

    private static final String KOPF = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n";
    private static final String LEER_KERN = KOPF + "<cp:coreProperties xmlns:cp=\""
            + "http://schemas.openxmlformats.org/package/2006/metadata/core-properties\"/>";
    private static final String LEER_ERWEITERT = KOPF + "<Properties xmlns=\""
            + "http://schemas.openxmlformats.org/officeDocument/2006/extended-properties\"/>";
    private static final String LEER_BENUTZER = KOPF + "<Properties xmlns=\""
            + "http://schemas.openxmlformats.org/officeDocument/2006/custom-properties\"/>";

    private final Dateiformat format;
    private final List<Teil> teile;
    private final int hauptteil;
    private final Map<String, Set<String>> verweisKennungen;
    /** Je Quellteil (klein geschrieben) die internen Verweise: Kennung auf Index des Zielteils (T-6). */
    private final Map<String, Map<String, Integer>> verweisZiele;
    /** Teile, die ueber einen Eigenschafts-Verweis erreicht werden, mit der Rolle des Verweistyps (S-1 c). */
    private final Map<Integer, Paketregeln.Rolle> eigenschaftsVerweise;

    private Officepaket(Dateiformat format, List<Teil> teile, int hauptteil,
            Map<String, Set<String>> verweisKennungen, Map<String, Map<String, Integer>> verweisZiele,
            Map<Integer, Paketregeln.Rolle> eigenschaftsVerweise) {
        this.format = format;
        this.teile = List.copyOf(teile);
        this.hauptteil = hauptteil;
        this.verweisKennungen = verweisKennungen;
        this.verweisZiele = verweisZiele;
        this.eigenschaftsVerweise = Map.copyOf(eigenschaftsVerweise);
    }

    /** Das Format. */
    public Dateiformat format() {
        return format;
    }

    /** Die Teile in der Reihenfolge des Archivs (einschliesslich {@code [Content_Types].xml}). */
    public List<Teil> teile() {
        return teile;
    }

    /** Der Index des Hauptteils in {@link #teile()}. */
    public int hauptteilIndex() {
        return hauptteil;
    }

    /**
     * Die Indizes der Beziehungsteile (ohne {@code [Content_Types].xml}) nach Teilname. Wie im Paket gilt jeder
     * Huellenteil ausser den Inhaltstypen als Beziehungsteil, egal wie seine Endung geschrieben ist (S-1).
     */
    List<Integer> beziehungsteile() {
        List<Integer> liste = new ArrayList<>();
        for (int i = 0; i < teile.size(); i++) {
            Teil t = teile.get(i);
            if (t.einstufung().rolle() == Paketregeln.Rolle.HUELLE
                    && !t.name().equalsIgnoreCase("[Content_Types].xml")) {
                liste.add(i);
            }
        }
        liste.sort(Comparator.comparing(i -> teile.get(i).name()));
        return liste;
    }

    /** Die Zahl der Eigenschaftsteile, die beim Schreiben geleert werden (AK-7, AK-31). */
    public int eigenschaften() {
        int n = 0;
        for (Teil t : teile) {
            if (t.einstufung().rolle().geleert()) {
                n++;
            }
        }
        return n;
    }

    /**
     * Die Kennungen der Verweise eines Quellteils (fuer die technische Form von {@code r:id}); leer, wenn der Teil
     * keine Verweise hat.
     *
     * @param teilName der Name des Quellteils
     */
    public Set<String> verweisKennungen(String teilName) {
        return verweisKennungen.getOrDefault(teilName.toLowerCase(Locale.ROOT), Set.of());
    }

    /**
     * Der Index des Zielteils eines internen Verweises (T-6): die Blaetter einer Mappe in der Reihenfolge der
     * Arbeitsmappe. {@code -1}, wenn der Quellteil keinen internen Verweis mit dieser Kennung hat.
     *
     * @param teilName der Name des Quellteils
     * @param kennung  die Kennung des Verweises
     */
    int verweisZiel(String teilName, String kennung) {
        Integer i = verweisZiele.getOrDefault(teilName.toLowerCase(Locale.ROOT), Map.of()).get(kennung);
        return i == null ? -1 : i;
    }

    @Override
    public String toString() {
        return "Officepaket[" + format + ", " + teile.size() + " Teile]";
    }

    // ------------------------------------------------------------------ Laden

    /**
     * Laedt und prueft das Paket.
     *
     * @param bytes  die Bytes der Datei
     * @param format {@code DOCX} oder {@code XLSX}
     * @return das gepruefte Paket
     * @throws DateiAbgelehnt M-7 bis M-13
     */
    public static Officepaket laden(byte[] bytes, Dateiformat format) throws DateiAbgelehnt {
        if (format != Dateiformat.DOCX && format != Dateiformat.XLSX) {
            throw new IllegalArgumentException("Kein Office-Format");
        }
        List<ZipLeser.Teil> zip = ZipLeser.lesen(bytes);
        Map<String, Integer> index = new HashMap<>();
        for (int i = 0; i < zip.size(); i++) {
            index.put(zip.get(i).name().toLowerCase(Locale.ROOT), i);
        }
        Integer ct = index.get(INHALTSTYPEN_TEIL);
        if (ct == null) {
            throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
        }
        Inhaltstypen typen = Inhaltstypen.lesen(zip.get(ct).daten());
        String[] typVon = new String[zip.size()];
        for (int i = 0; i < zip.size(); i++) {
            if (i != ct) {
                typVon[i] = typen.typVon(zip.get(i).name());
            }
        }
        int hauptteil = hauptteilFinden(zip, index, typVon, format);

        List<Teil> teile = new ArrayList<>(zip.size());
        for (int i = 0; i < zip.size(); i++) {
            Paketregeln.Einstufung e = i == ct ? new Paketregeln.Einstufung(Paketregeln.Rolle.HUELLE, null, null)
                    : Paketregeln.einstufen(typVon[i], format);
            if (e.rolle() == Paketregeln.Rolle.ABGELEHNT) {
                throw ablehnen(e);
            }
            if (i != ct && e.rolle() == Paketregeln.Rolle.HAUPTTEIL && i != hauptteil) {
                throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
            }
            // S-2: nur uebliche Teilnamen; die Beziehungsteile pruefen ueber ihren Quellteil
            if (i != ct && e.rolle() != Paketregeln.Rolle.HUELLE
                    && !Paketregeln.teilNameUeblich(format, zip.get(i).name())) {
                throw new DateiAbgelehnt(Ablehnung.NICHT_GEPRUEFT, Teilart.SONSTIGES);
            }
            teile.add(new Teil(zip.get(i).name(), i == ct ? "" : typVon[i], e, zip.get(i).daten()));
        }
        typen.pruefeGegenTeile(zip, ct);
        for (Teil t : teile) {
            XmlLeser.lesen(t.daten(), new NamensraumPruefer());
        }
        Map<String, Set<String>> kennungen = new HashMap<>();
        Map<String, Map<String, Integer>> ziele = new HashMap<>();
        Map<Integer, Paketregeln.Rolle> eigenschaften = new HashMap<>();
        int[] bezuege = new int[teile.size()];
        for (int i = 0; i < teile.size(); i++) {
            Teil t = teile.get(i);
            if (i != ct && t.einstufung().rolle() == Paketregeln.Rolle.HUELLE) {
                verweisePruefen(t, teile, index, format, kennungen, ziele, bezuege, eigenschaften);
            }
        }
        // S-1 b: jeder Teil ausser der Huelle ist das Ziel genau eines zulaessigen Verweises
        for (int i = 0; i < teile.size(); i++) {
            if (i != ct && teile.get(i).einstufung().rolle() != Paketregeln.Rolle.HUELLE && bezuege[i] != 1) {
                throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
            }
        }
        return new Officepaket(format, teile, hauptteil, kennungen, ziele, eigenschaften);
    }

    private static DateiAbgelehnt ablehnen(Paketregeln.Einstufung e) {
        if (e.teilart() != null) {
            return new DateiAbgelehnt(e.grund(), e.teilart());
        }
        return new DateiAbgelehnt(e.grund());
    }

    /** Schritt 7: der Hauptteil ueber den Verweis {@code officeDocument} im Paket. */
    private static int hauptteilFinden(List<ZipLeser.Teil> zip, Map<String, Integer> index, String[] typVon,
            Dateiformat format) throws DateiAbgelehnt {
        Integer wurzel = index.get(WURZEL_VERWEISE);
        if (wurzel == null) {
            throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
        }
        List<Verweis> verweise = Verweis.lesen(zip.get(wurzel).daten());
        int ziel = -1;
        for (Verweis v : verweise) {
            if (v.typ().equals(Paketregeln.TYP_HAUPTTEIL)) {
                if (ziel >= 0 || v.extern()) {
                    throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
                }
                String name = aufloesen("", v.ziel());
                Integer i = name == null ? null : index.get(name.toLowerCase(Locale.ROOT));
                if (i == null) {
                    throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
                }
                ziel = i;
            }
        }
        if (ziel < 0) {
            throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
        }
        String typ = typVon[ziel];
        if (typ == null) {
            throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
        }
        if (!typ.equalsIgnoreCase(Paketregeln.hauptteilTyp(format))) {
            throw new DateiAbgelehnt(Paketregeln.makroTyp(typ) ? Ablehnung.MAKROS : Ablehnung.UNGUELTIG);
        }
        return ziel;
    }

    // ------------------------------------------------------------------ Verweise (Schritt 10)

    private static void verweisePruefen(Teil rels, List<Teil> teile, Map<String, Integer> index, Dateiformat format,
            Map<String, Set<String>> kennungen, Map<String, Map<String, Integer>> ziele, int[] bezuege,
            Map<Integer, Paketregeln.Rolle> eigenschaften) throws DateiAbgelehnt {
        String name = rels.name();
        Map<String, Integer> zielIndizes = new HashMap<>();
        String quellName;
        String quellVerzeichnis;
        Paketregeln.Rolle quellRolle;
        String schluessel;
        if (name.equalsIgnoreCase(WURZEL_VERWEISE)) {
            quellName = "";
            quellVerzeichnis = "";
            quellRolle = null;
            schluessel = "";
        } else {
            quellName = quellteilVon(name);
            Integer q = quellName == null ? null : index.get(quellName.toLowerCase(Locale.ROOT));
            if (q == null || teile.get(q).einstufung().rolle() == Paketregeln.Rolle.HUELLE) {
                throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
            }
            quellRolle = teile.get(q).einstufung().rolle();
            int slash = quellName.lastIndexOf('/');
            quellVerzeichnis = slash < 0 ? "" : quellName.substring(0, slash + 1);
            schluessel = quellName.toLowerCase(Locale.ROOT);
        }
        Set<String> ids = new LinkedHashSet<>();
        for (Verweis v : Verweis.lesen(rels.daten())) {
            ids.add(v.id());
            if (!Paketregeln.verweisIdUeblich(v.id())) {
                throw new DateiAbgelehnt(Ablehnung.NICHT_GEPRUEFT, Teilart.SONSTIGES);
            }
            if (v.extern()) {
                if (!v.typ().equals(Paketregeln.TYP_HYPERLINK)) {
                    throw new DateiAbgelehnt(Ablehnung.NICHT_GEPRUEFT, Teilart.EXTERNE_VERWEISE);
                }
                if (!Paketregeln.verweisTypErlaubt(quellRolle, format, v.typ())) {
                    throw new DateiAbgelehnt(Ablehnung.NICHT_GEPRUEFT, Teilart.SONSTIGES);
                }
                continue;
            }
            if (!Paketregeln.verweisTypErlaubt(quellRolle, format, v.typ())) {
                throw ablehnen(Paketregeln.abgelehnt(v.typ()));
            }
            String ziel = aufloesen(quellVerzeichnis, v.ziel());
            Integer zielIndex = ziel == null ? null : index.get(ziel.toLowerCase(Locale.ROOT));
            if (zielIndex == null) {
                throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
            }
            if (!zielKanonisch(quellVerzeichnis, v.ziel(), teile.get(zielIndex).name())) {
                throw new DateiAbgelehnt(Ablehnung.NICHT_GEPRUEFT, Teilart.SONSTIGES);
            }
            // S-1 a: Verweistyp und Inhaltstyp des Ziels muessen zusammenpassen (und damit die Rolle)
            String erwartet = Paketregeln.zielTyp(format, v.typ());
            if (erwartet == null || !erwartet.equalsIgnoreCase(teile.get(zielIndex).typ())) {
                throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
            }
            bezuege[zielIndex]++;
            zielIndizes.put(v.id(), zielIndex);
            Paketregeln.Rolle eigenschaft = Paketregeln.eigenschaftsRolle(v.typ());
            if (eigenschaft != null) {
                eigenschaften.put(zielIndex, eigenschaft);
            }
        }
        kennungen.put(schluessel, ids);
        ziele.put(schluessel, zielIndizes);
    }

    /**
     * Der Quellteil zu einem Beziehungsteil {@code <ordner>/_rels/<datei>.rels}; {@code null}, wenn der Name nicht
     * dieser Form entspricht.
     */
    static String quellteilVon(String relsName) {
        String klein = relsName.toLowerCase(Locale.ROOT);
        if (!klein.endsWith(".rels") || klein.length() <= 5) {
            return null;
        }
        int slash = relsName.lastIndexOf('/');
        String datei = relsName.substring(slash + 1, relsName.length() - 5);
        String ordner = slash < 0 ? "" : relsName.substring(0, slash);
        String klein2 = ordner.toLowerCase(Locale.ROOT);
        String oberordner;
        if (klein2.equals("_rels")) {
            oberordner = "";
        } else if (klein2.endsWith("/_rels")) {
            oberordner = ordner.substring(0, ordner.length() - 5);
        } else {
            return null;
        }
        return datei.isEmpty() ? null : oberordner + datei;
    }

    /**
     * Ob die Schreibweise des Ziels die kanonische ist: entweder ein absoluter Name oder beliebig viele {@code ../}
     * gefolgt vom Namen ohne {@code .}- und {@code ..}-Segmente (S-2: Das Ziel ist sonst ein freier Text).
     */
    static boolean zielKanonisch(String quellVerzeichnis, String ziel, String teilName) {
        if (ziel.equals("/" + teilName)) {
            return true;
        }
        String rest = ziel;
        String basis = quellVerzeichnis;
        while (rest.startsWith("../")) {
            rest = rest.substring(3);
            if (basis.isEmpty()) {
                return false;
            }
            int slash = basis.lastIndexOf('/', basis.length() - 2);
            basis = slash < 0 ? "" : basis.substring(0, slash + 1);
        }
        if (!(basis + rest).equals(teilName)) {
            return false;
        }
        int start = 0;
        for (int i = 0; i <= rest.length(); i++) {
            if (i == rest.length() || rest.charAt(i) == '/') {
                String segment = rest.substring(start, i);
                if (segment.isEmpty() || segment.equals(".") || segment.equals("..")) {
                    return false;
                }
                start = i + 1;
            }
        }
        return true;
    }

    /**
     * Loest ein Ziel gegen das Verzeichnis des Quellteils auf ({@code ..} und {@code .} werden verrechnet);
     * {@code null} bei leerem Segment oder einem Ziel ausserhalb des Pakets.
     */
    static String aufloesen(String quellVerzeichnis, String ziel) {
        String pfad = ziel.startsWith("/") ? ziel.substring(1) : quellVerzeichnis + ziel;
        List<String> segmente = new ArrayList<>();
        int start = 0;
        for (int i = 0; i <= pfad.length(); i++) {
            if (i == pfad.length() || pfad.charAt(i) == '/') {
                String s = pfad.substring(start, i);
                start = i + 1;
                if (s.isEmpty()) {
                    return null;
                }
                if (s.equals("..")) {
                    if (segmente.isEmpty()) {
                        return null;
                    }
                    segmente.remove(segmente.size() - 1);
                } else if (!s.equals(".")) {
                    segmente.add(s);
                }
            }
        }
        if (segmente.isEmpty()) {
            return null;
        }
        return String.join("/", segmente);
    }

    // ------------------------------------------------------------------ Schreiben

    /**
     * Baut das Paket neu. Teile ohne Ersetzung sind byte-gleich, Eigenschaftsteile sind leere Wurzelelemente, die
     * Huelle ist neu gepackt ({@link ZipSchreiber}). Zum Schluss wird das Ergebnis mit {@link #laden} noch einmal
     * geprueft (Gegenprobe): Ist es nicht lesbar, ist die Datei nicht gespeichert (M-17).
     *
     * @param neu die neuen Texte je {@link Segment} (Textknoten und Attributwerte von Haupt-, Text- und
     *            Beziehungsteilen)
     * @return die Bytes des neuen Archivs
     * @throws DateiAbgelehnt M-17 (Segment unbekannt oder in einem Teil, der nicht ersetzt wird, Gegenprobe), M-18
     *                        (nicht darstellbares Zeichen), M-12
     */
    public byte[] schreiben(Map<Segment, String> neu) throws DateiAbgelehnt {
        byte[] ergebnis = bauen(neu);
        try {
            laden(ergebnis, format);
        } catch (DateiAbgelehnt e) {
            throw new DateiAbgelehnt(Ablehnung.NICHT_GESPEICHERT);
        }
        return ergebnis;
    }

    /**
     * Wie {@link #schreiben}, aber ohne die Gegenprobe des Pakets: Wer das Ergebnis selbst erneut liest (T-5, D-23,
     * {@link Auszug#schreiben}), spart das doppelte Laden.
     *
     * @throws DateiAbgelehnt M-17 (Segment unbekannt oder in einem Teil, der nicht ersetzt wird), M-18, M-12
     */
    byte[] bauen(Map<Segment, String> neu) throws DateiAbgelehnt {
        Map<Integer, Map<Integer, String>> texte = new HashMap<>();
        Map<Integer, Map<Integer, String>> attribute = new HashMap<>();
        for (Map.Entry<Segment, String> e : neu.entrySet()) {
            Segment s = e.getKey();
            if (s.teil() >= teile.size() || !ersetzbar(teile.get(s.teil()))) {
                throw new DateiAbgelehnt(Ablehnung.NICHT_GESPEICHERT);
            }
            Map<Integer, Map<Integer, String>> ziel = s.attribut() ? attribute : texte;
            ziel.computeIfAbsent(s.teil(), k -> new HashMap<>()).put(s.ordinal(), e.getValue());
        }
        List<ZipLeser.Teil> ausgabe = new ArrayList<>(teile.size());
        for (int i = 0; i < teile.size(); i++) {
            Teil t = teile.get(i);
            byte[] daten;
            // S-1 c: geleert wird auch, was ueber einen Eigenschafts-Verweis erreicht wird
            Paketregeln.Rolle rolle = eigenschaftsVerweise.getOrDefault(i, t.einstufung().rolle());
            if (rolle.geleert()) {
                daten = leereWurzel(rolle).getBytes(StandardCharsets.UTF_8);
            } else if (texte.containsKey(i) || attribute.containsKey(i)) {
                daten = XmlSchreiber.schreiben(t.daten(), texte.getOrDefault(i, Map.of()),
                        attribute.getOrDefault(i, Map.of()));
            } else {
                daten = t.daten();
            }
            ausgabe.add(new ZipLeser.Teil(t.name(), daten));
        }
        return ZipSchreiber.schreiben(ausgabe);
    }

    private static boolean ersetzbar(Teil t) {
        Paketregeln.Rolle r = t.einstufung().rolle();
        boolean inhaltstypen = t.name().equalsIgnoreCase("[Content_Types].xml");
        return !inhaltstypen && (r.durchsucht() || r == Paketregeln.Rolle.HUELLE);
    }

    private static String leereWurzel(Paketregeln.Rolle rolle) {
        return switch (rolle) {
            case KERN -> LEER_KERN;
            case ERWEITERT -> LEER_ERWEITERT;
            default -> LEER_BENUTZER;
        };
    }

    // ------------------------------------------------------------------ Hilfsklassen

    /** Prueft alle Namensraeume eines Teils gegen die feste Liste (M-13 "sonstiges"). */
    private static final class NamensraumPruefer implements XmlLeser.Besucher {
        @Override
        public void elementStart(String praefix, String uri, String lokal, List<XmlLeser.Namensraum> deklarationen,
                List<XmlLeser.Attribut> attribute, int tiefe, int elementNr) throws DateiAbgelehnt {
            boolean gut = Paketregeln.namensraumZulaessig(uri);
            for (XmlLeser.Namensraum n : deklarationen) {
                gut &= Paketregeln.namensraumZulaessig(n.uri());
            }
            for (XmlLeser.Attribut a : attribute) {
                gut &= Paketregeln.namensraumZulaessig(a.uri());
            }
            if (!gut) {
                throw new DateiAbgelehnt(Ablehnung.NICHT_GEPRUEFT, Teilart.SONSTIGES);
            }
        }
    }

    /** Ein Eintrag eines Beziehungsteils. */
    private record Verweis(String id, String typ, String ziel, boolean extern) {

        @Override
        public String toString() {
            return "Verweis";
        }

        /** Liest einen Beziehungsteil streng: nur die bekannten Elemente und Attribute, kein Text, keine Kommentare. */
        static List<Verweis> lesen(byte[] daten) throws DateiAbgelehnt {
            List<Verweis> liste = new ArrayList<>();
            Set<String> kennungen = new HashSet<>();
            XmlLeser.lesen(daten, new StrengerBesucher() {
                @Override
                public void elementStart(String praefix, String uri, String lokal,
                        List<XmlLeser.Namensraum> deklarationen, List<XmlLeser.Attribut> attribute, int tiefe,
                        int elementNr) throws DateiAbgelehnt {
                    if (!uri.equals(Paketregeln.NS_BEZIEHUNGEN)) {
                        throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
                    }
                    if (tiefe == 1 && lokal.equals("Relationships") && attribute.isEmpty()) {
                        return;
                    }
                    if (tiefe != 2 || !lokal.equals("Relationship")) {
                        throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
                    }
                    String id = null;
                    String typ = null;
                    String ziel = null;
                    String modus = "Internal";
                    for (XmlLeser.Attribut a : attribute) {
                        if (!a.uri().isEmpty()) {
                            throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
                        }
                        switch (a.lokal()) {
                            case "Id" -> id = a.wert();
                            case "Type" -> typ = a.wert();
                            case "Target" -> ziel = a.wert();
                            case "TargetMode" -> modus = a.wert();
                            default -> throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
                        }
                    }
                    boolean extern = modus.equals("External");
                    if (id == null || typ == null || ziel == null || !extern && !modus.equals("Internal")
                            || !kennung(id) || !kennungen.add(id) || !typZeichen(typ) || !zielZeichen(ziel, extern)) {
                        throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
                    }
                    liste.add(new Verweis(id, typ, ziel, extern));
                }
            });
            return liste;
        }
    }

    /** Fuer die Huellenteile: nur Elemente, kein Text ausser Leerraum, keine Kommentare, keine Anweisungen (M-7). */
    private abstract static class StrengerBesucher implements XmlLeser.Besucher {
        @Override
        public void text(String text, int ordinal) throws DateiAbgelehnt {
            for (int i = 0; i < text.length(); i++) {
                if (!XmlLeser.xmlLeerraum(text.charAt(i))) {
                    throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
                }
            }
        }

        @Override
        public void kommentar(String text) throws DateiAbgelehnt {
            throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
        }

        @Override
        public void anweisung(String ziel, String daten) throws DateiAbgelehnt {
            throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
        }
    }

    /** Eine Kennung: Buchstabe oder Unterstrich, dann Buchstaben, Ziffern, Unterstrich, Punkt, Minus; hoechstens 64. */
    private static boolean kennung(String s) {
        if (s.isEmpty() || s.length() > 64) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean buchstabe = c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z' || c == '_';
            boolean weiter = c >= '0' && c <= '9' || c == '.' || c == '-';
            if (!(buchstabe || i > 0 && weiter)) {
                return false;
            }
        }
        return true;
    }

    private static boolean typZeichen(String s) {
        if (s.isEmpty() || s.length() > 256) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) < 0x20 || s.charAt(i) > 0x7E) {
                return false;
            }
        }
        return true;
    }

    private static boolean zielZeichen(String s, boolean extern) {
        if (s.isEmpty() || s.length() > 2048 || !extern && s.length() > 255) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < 0x20 || c == 0x7F || !extern && c > 0x7E) {
                return false;
            }
        }
        return true;
    }

    /** Die Inhaltstypen aus {@code [Content_Types].xml}: Standardtypen je Endung und Ausnahmen je Teilname. */
    private static final class Inhaltstypen {
        private final Map<String, String> standard = new HashMap<>();
        private final Map<String, String> ausnahmen = new HashMap<>();

        static Inhaltstypen lesen(byte[] daten) throws DateiAbgelehnt {
            Inhaltstypen r = new Inhaltstypen();
            XmlLeser.lesen(daten, new StrengerBesucher() {
                @Override
                public void elementStart(String praefix, String uri, String lokal,
                        List<XmlLeser.Namensraum> deklarationen, List<XmlLeser.Attribut> attribute, int tiefe,
                        int elementNr) throws DateiAbgelehnt {
                    if (!uri.equals(Paketregeln.NS_INHALTSTYPEN)) {
                        throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
                    }
                    if (tiefe == 1 && lokal.equals("Types") && attribute.isEmpty()) {
                        return;
                    }
                    if (tiefe != 2 || attribute.size() != 2) {
                        throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
                    }
                    boolean standardTyp = lokal.equals("Default");
                    if (!standardTyp && !lokal.equals("Override")) {
                        throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
                    }
                    String schluessel = null;
                    String typ = null;
                    for (XmlLeser.Attribut a : attribute) {
                        if (!a.uri().isEmpty()) {
                            throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
                        }
                        if (a.lokal().equals(standardTyp ? "Extension" : "PartName")) {
                            schluessel = a.wert();
                        } else if (a.lokal().equals("ContentType")) {
                            typ = a.wert();
                        } else {
                            throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
                        }
                    }
                    if (schluessel == null || typ == null || !typZeichen(typ) || typ.indexOf('/') <= 0) {
                        throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
                    }
                    String klein = schluessel.toLowerCase(Locale.ROOT);
                    Map<String, String> ziel = standardTyp ? r.standard : r.ausnahmen;
                    boolean formGut = standardTyp ? endung(schluessel) : teilName(schluessel);
                    if (!formGut || ziel.put(klein, typ) != null) {
                        throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
                    }
                }
            });
            return r;
        }

        private static boolean endung(String s) {
            if (s.isEmpty() || s.length() > 16) {
                return false;
            }
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (!(c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z' || c >= '0' && c <= '9')) {
                    return false;
                }
            }
            return true;
        }

        private static boolean teilName(String s) {
            return s.length() > 1 && s.length() <= 256 && s.charAt(0) == '/' && typZeichen(s);
        }

        String typVon(String teilName) throws DateiAbgelehnt {
            String klein = teilName.toLowerCase(Locale.ROOT);
            String typ = ausnahmen.get("/" + klein);
            if (typ != null) {
                return typ;
            }
            int slash = klein.lastIndexOf('/');
            int punkt = klein.lastIndexOf('.');
            if (punkt > slash && punkt < klein.length() - 1) {
                typ = standard.get(klein.substring(punkt + 1));
            }
            if (typ == null) {
                throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
            }
            return typ;
        }

        /**
         * Nur die festen Standard-Endungen mit ihrem festen Typ (S-2, M-13 "sonstiges"); jede Ausnahme nennt einen
         * vorhandenen Teil, jede Standard-Endung wird von einem Teil benutzt (G-30, M-7).
         */
        void pruefeGegenTeile(List<ZipLeser.Teil> zip, int inhaltstypenTeil) throws DateiAbgelehnt {
            for (Map.Entry<String, String> e : standard.entrySet()) {
                String fest = Paketregeln.standardEndungTyp(e.getKey());
                if (fest == null || !fest.equalsIgnoreCase(e.getValue())) {
                    throw new DateiAbgelehnt(Ablehnung.NICHT_GEPRUEFT, Teilart.SONSTIGES);
                }
            }
            Set<String> namen = new HashSet<>();
            Set<String> endungen = new HashSet<>();
            for (int i = 0; i < zip.size(); i++) {
                String klein = zip.get(i).name().toLowerCase(Locale.ROOT);
                if (i != inhaltstypenTeil) {
                    namen.add("/" + klein);
                }
                int punkt = klein.lastIndexOf('.');
                if (punkt > klein.lastIndexOf('/') && punkt < klein.length() - 1) {
                    endungen.add(klein.substring(punkt + 1));
                }
            }
            if (!namen.containsAll(ausnahmen.keySet()) || !endungen.containsAll(standard.keySet())) {
                throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
            }
        }
    }
}
