package de.skillshield.io.bild;

import java.util.List;
import java.util.Locale;

/**
 * Die erfundenen Werte der gezeichneten Pruefbilder (datei-import-screenshots T-4): Adressen in reservierten Domains
 * und Dokumentationsnetzen, Pfade, Server in {@code kvbsp.local}, Namen, Beispielpasswoerter und Beispieltokens sowie
 * die vier KV-Nummernarten. Jeder Wert ist eindeutig erfunden und entspricht keinem gueltigen Format eines echten
 * Anbieters; Tokens tragen die Marke {@code Testwert}. Die Beispielpasswoerter stehen nur hier, zentral (Plan Kap. 10).
 *
 * <p><b>Ziffern.</b> Keine Ziffernfolge ab neun Stellen steht im Quelltext (Testdaten-Waechter): Die KV-Nummern
 * entstehen zur Laufzeit rechnerisch nach den Bildungsregeln des Kerns ({@code SynthetischeKvNummern}: Praefix
 * {@code 00}, bei der KVNR Buchstabe Z und {@code 0000}, bei der BSNR Regionalcode und {@code 00000}); die Rechenwege
 * stehen an den Methoden. Jede Methode ist eine reine Funktion ihrer Nummer {@code n}, also bei jedem Lauf gleich.
 */
final class BildTestwerte {

    /** Das At-Zeichen, getrennt geschrieben, damit im Quelltext keine Adresse steht. */
    static final String AT = "@";

    private static final List<String> LOKAL = List.of("anna.beispielfrau", "carl.testmann", "berta.probestein",
            "dora.demoberg", "emil.musterfeld", "fritz.probeberg", "gerda.testfeld", "hans.beispielhof",
            "iris.demowald", "jonas.musterstein", "klara.probetal", "ludwig.testbach");

    private static final List<String> DOMAINS = List.of("example.org", "example.com", "example.net",
            "kv-beispiel.example", "firma-beispiel.example");

    private static final List<String> VORNAMEN = List.of("Anna", "Carl", "Berta", "Dora", "Emil", "Fritz", "Gerda",
            "Hans", "Iris", "Jonas", "Klara", "Ludwig");

    private static final List<String> NACHNAMEN = List.of("Beispielfrau", "Testmann", "Probestein", "Demoberg",
            "Musterfeld", "Probeberg", "Testfeld", "Beispielhof", "Demowald", "Musterstein", "Probetal", "Testbach");

    /** Die erfundenen Beispielpasswoerter (mehr als zwoelf, alle verschieden). */
    static final List<String> PASSWOERTER = List.of("Sommer2026!", "Wolke#Fuchs7x", "Kaffee-Tasse8", "Herbst2027#",
            "Nebel-Brot9z", "Tulpe_Wand4k", "Mond7Fenster!", "Kiesel#Gold5", "Apfel-Baum3x", "Regen9Stein!",
            "Birke#Tisch6q", "Lampe-Wolke2y", "Sturm4Kiste#", "Wiese!Pilz8m", "Fluss-Nacht7w");

    private static final List<String> SEITEN = List.of("Abrechnungsexport", "Druckerwarteschlange",
            "Zertifikatserneuerung", "Datensicherung", "Terminalserver", "Berechtigungskonzept", "Schnittstellenliste",
            "Wartungsfenster");

    private static final List<String> DATEIEN = List.of("export.log", "batch.log", "dienst.log", "import.log",
            "archiv.log", "druck.log");

    private static final List<String> SERVER = List.of("srv-app", "srv-fs", "dbsrv-ora", "srv-print", "srv-mail",
            "srv-web");

    private static final List<String> DIENSTE = List.of("ABRPROD", "ABRTEST", "EXPPROD", "BERICHT1", "ARCHIV2",
            "STAGE01");

    private static final String BUCHSTABEN = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz";

    private BildTestwerte() { }

    private static int pos(int n, int m) {
        return Math.floorMod(n, m);
    }

    /** Eine Adresse in einer reservierten Domain. */
    static String email(int n) {
        return LOKAL.get(pos(n, LOKAL.size())) + AT + DOMAINS.get(pos(n / 3 + n, DOMAINS.size()));
    }

    /** Eine Adresse aus einem Dokumentationsnetz (RFC 5737). */
    static String ip(int n) {
        String netz = switch (pos(n, 3)) {
            case 0 -> "192.0.2.";
            case 1 -> "198.51.100.";
            default -> "203.0.113.";
        };
        return netz + (10 + pos(n * 7, 200));
    }

    /** Eine Wiki- oder Ticket-Adresse in {@code kvbsp.local}. */
    static String url(int n) {
        if (pos(n, 4) == 3) {
            return "https://tickets.kvbsp.local/browse/IT-" + (200 + pos(n * 13, 700));
        }
        return "https://wiki.kvbsp.local/display/IT/" + SEITEN.get(pos(n, SEITEN.size()));
    }

    /** Ein Pfad: Windows-Laufwerk, Linux oder Netzpfad (UNC), im Wechsel. */
    static String pfad(int n) {
        String datei = DATEIEN.get(pos(n, DATEIEN.size()));
        return switch (pos(n, 3)) {
            case 0 -> "D:\\Apps\\Beispiel\\logs\\" + datei;
            case 1 -> "/var/log/beispiel/" + datei;
            default -> "\\\\srv-fs02.kvbsp.local\\Abrechnung\\Export\\Q" + (1 + pos(n, 4));
        };
    }

    /** Ein Servername mit Domain. */
    static String host(int n) {
        return SERVER.get(pos(n, SERVER.size())) + String.format(Locale.ROOT, "%02d", 1 + pos(n * 3, 19))
                + ".kvbsp.local";
    }

    /** Der Dienstname einer Datenbank. */
    static String dienst(int n) {
        return DIENSTE.get(pos(n, DIENSTE.size()));
    }

    /** Eine Oracle-Verbindungszeichenfolge mit Host und Dienst. */
    static String jdbc(int n) {
        return "jdbc:oracle:thin:@" + host(n) + ":1521/" + dienst(n);
    }

    /** Ein Beispielpasswort. */
    static String passwort(int n) {
        return PASSWOERTER.get(pos(n, PASSWOERTER.size()));
    }

    /** Ein Beispieltoken: die Marke {@code Testwert}, dann Buchstaben mit einzelnen Ziffern dazwischen. */
    static String token(int n) {
        StringBuilder b = new StringBuilder("Testwert");
        int z = n * 31 + 7;
        for (int i = 0; i < 14; i++) {
            z = z * 1103515245 + 12345;
            int w = (z >>> 8) & 0x7FFF;
            b.append(i % 5 == 4 ? (char) ('2' + w % 8) : BUCHSTABEN.charAt(w % BUCHSTABEN.length()));
        }
        return b.toString();
    }

    /**
     * Eine Rufnummer nur in den Formen der Projektregel ({@code SynthetischeTelefon}): {@code 030 23125-NNN} (fuer Film
     * und Fernsehen reservierter Bereich) im Wechsel mit {@code 0123 456 NNN} (nicht vergebene Vorwahl).
     */
    static String telefon(int n) {
        return pos(n, 2) == 0 ? String.format(Locale.ROOT, "030 23125-%03d", 100 + pos(n * 17, 800))
                : String.format(Locale.ROOT, "0123 456 %03d", 100 + pos(n * 29, 800));
    }

    /** Ein erfundener Name aus Vor- und Nachname. */
    static String name(int n) {
        return VORNAMEN.get(pos(n, VORNAMEN.size())) + " " + NACHNAMEN.get(pos(n * 5 + n / 12, NACHNAMEN.size()));
    }

    private static int quersumme(int v) {
        return v / 10 + v % 10;
    }

    /**
     * Ein IK: {@code 00}, sechs Ziffern, Pruefziffer. Stellen 3 bis 8 mit 2, 1, 2, 1, 2, 1 gewichtet, je Produkt die
     * Quersumme, die Summe modulo 10 ist die neunte Stelle.
     */
    static String ik(int n) {
        String sechs = String.format(Locale.ROOT, "%06d", 100000 + pos(n * 7919, 899999));
        int summe = 0;
        for (int i = 0; i < 6; i++) {
            summe += quersumme((sechs.charAt(i) - '0') * (i % 2 == 0 ? 2 : 1));
        }
        return "00" + sechs + (summe % 10);
    }

    /**
     * Eine LANR: {@code 00}, vier Ziffern, Pruefziffer, Fachgruppe. Stellen 1 bis 6 mit 4, 9, 4, 9, 4, 9 gewichtet,
     * Summe S, die siebte Stelle ist (10 minus S modulo 10) modulo 10.
     */
    static String lanr(int n) {
        String vier = String.format(Locale.ROOT, "%04d", 1000 + pos(n * 811, 8999));
        String sechs = "00" + vier;
        int summe = 0;
        for (int i = 0; i < 6; i++) {
            summe += (sechs.charAt(i) - '0') * (i % 2 == 0 ? 4 : 9);
        }
        return sechs + ((10 - summe % 10) % 10) + String.format(Locale.ROOT, "%02d", 1 + pos(n, 9));
    }

    /**
     * Eine KVNR: Buchstabe Z, {@code 0000}, vier Ziffern, Pruefziffer. Z ist 26, dazu die ersten acht Ziffern: zehn
     * Ziffern mit 1, 2, 1, 2 ... gewichtet, je Produkt die Quersumme, die Summe modulo 10 ist die neunte Ziffer.
     */
    static String kvnr(int n) {
        String acht = "0000" + String.format(Locale.ROOT, "%04d", 1000 + pos(n * 613, 8999));
        String zehn = "26" + acht;
        int summe = 0;
        for (int i = 0; i < 10; i++) {
            summe += quersumme((zehn.charAt(i) - '0') * (i % 2 == 0 ? 1 : 2));
        }
        return "Z" + acht + (summe % 10);
    }

    /**
     * Eine BSNR: bekannter Regionalcode (17, 52 oder 43), {@code 00000}, zwei verschiedene Ziffern. Die Nummer ist
     * weder eine gueltige LANR noch ein gueltiges IK (Kommentar der Bildungsregel in {@code SynthetischeKvNummern}).
     */
    static String bsnr(int n) {
        String region = List.of("17", "52", "43").get(pos(n, 3));
        int a = 1 + pos(n / 3, 8);
        int b = (a + 2 + pos(n, 5)) % 10;
        return region + "00000" + a + b;
    }

    /** Die Typen der Marken, im Wechsel (14 Typen, die der Scanner heute liefert, ohne {@code TEXT}). */
    static final List<String> TYPEN = List.of("EMAIL", "IP", "URL", "PFAD", "HOST", "DBDIENST", "PASSWORT", "TOKEN",
            "TELEFON", "NAME", "IK", "LANR", "KVNR", "BSNR");

    /** Der Wert zu einem Typ (bei {@code DBDIENST} der Dienstname, bei {@code HOST} der Servername). */
    static String wert(String typ, int n) {
        return switch (typ) {
            case "EMAIL" -> email(n);
            case "IP" -> ip(n);
            case "URL" -> url(n);
            case "PFAD" -> pfad(n);
            case "HOST" -> host(n);
            case "DBDIENST" -> dienst(n);
            case "PASSWORT" -> passwort(n);
            case "TOKEN" -> token(n);
            case "TELEFON" -> telefon(n);
            case "NAME" -> name(n);
            case "IK" -> ik(n);
            case "LANR" -> lanr(n);
            case "KVNR" -> kvnr(n);
            case "BSNR" -> bsnr(n);
            default -> throw new IllegalArgumentException("Typ unbekannt");
        };
    }
}
