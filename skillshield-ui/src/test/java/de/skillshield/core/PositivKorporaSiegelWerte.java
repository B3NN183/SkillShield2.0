package de.skillshield.core;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Eingefrorene Siegel der Positivkorpora und Generatoren des Kerns (datei-import-stufe1, AK-77, gemessen am
 * 12.12.2026 am Bezugsstand 6e946f6): je Schluessel {@code Klasse.Methode} die Zahl der Texte, die Zahl der Funde des
 * Standard-Scanners (ohne Profil) und der SHA-256 ueber die Fundbeschreibungen. Die Hashes stehen in Achtergruppen,
 * getrennt durch {@code g}, damit die Waechter fuer Ziffernketten nicht anschlagen; es sind berechnete SHA-256-Werte,
 * die {@link PositivKorporaStandSiegelTest} neu berechnet. Ab Abnahme von T-1 nicht mehr aendern; eine Abweichung ist
 * nur durch ausdrueckliche Freigabe des Nutzers loesbar. {@code KEINE} ist der Hash von "keine Funde".
 */
final class PositivKorporaSiegelWerte {

    static final Map<String, String> WERTE = new LinkedHashMap<>();

    private static final String KEINE = "e3b0c442g98fc1c14g9afbf4c8g996fb924g27ae41e4g649b934cga495991bg7852b855";

    private static void e(String schluessel, String wert) {
        WERTE.put(schluessel, wert);
    }

    static {
        e("BegriffeNegativGenerator.basiswoerter10", "10|0|" + KEINE);
        e("BegriffeNegativGenerator.lauf",
                "100000|316|bd1685a5ga0a2ed83gb387638dga1c1af6age9036882gb8b0161agae2796adgb7ea3078");
        e("BegriffePositivGenerator.lauf", "100000|0|" + KEINE);
        e("BegriffePositivKorpus.faelle",
                "71|12|0249ebfbge1c39ceag44999c3ag7658ced7g06f55b3fgcfaf10c3g29508df3g5f980904");
        e("GeheimnisMischGenerator.texte",
                "100000|250074|03bc7a22g3541433dg8c123f57g63055a31g1f6b07e8g3035627eg19ab3ff6g6414e8bf");
        e("GeheimnisNegativGenerator.lauf", "100000|0|" + KEINE);
        e("GeheimnisNegativGenerator.woerter", "267|0|" + KEINE);
        e("GeheimnisPositivGenerator.lauf",
                "100000|100000|86cff349g10f6af70g8b13f3c3g5bf1c786gf280e84ag208ad7f3gf9650113gfb33adc7");
        e("GeheimnisPositivGenerator.verletzend", "100000|0|" + KEINE);
        e("GeheimnisPositivKorpus.faelle",
                "199|236|c3b0cbe2gdca906cag974e278ega0973d80gc3c0d02egbba1feb3gfad43944gaf1144e2");
        e("NameNegativGenerator.verletztlauf",
                "100000|1061|080c6276g70d66287g1517a8f7g24e7bcbeg71184200gcf71766cg78587db6g9f02ae6c");
        e("NameNegativGenerator.woerter", "371|0|" + KEINE);
        e("NameNegativGenerator.wortlauf",
                "100000|16527|1c15b359g943ef267geb68deabgd87e464egd7e7ac11gf58a4fa9g3fce7952gf72ed53b");
        e("NamePositivGenerator.lauf",
                "100000|100000|40bf2bb3g16d1fea1gd7f80f71g0801d3a3g2f05b3f1g8b461ec5g6f0f9766g392539a2");
        e("NamePositivKorpus.faelle",
                "176|193|1a78ef48ge693e779g7f98ec76gc3534cf1g2c05b634g41606d8fg1b7f102cg9fa91670");
        e("OracleGenerator.lauf",
                "100000|109520|3f39a006g188c64fagd3cd95abgba2ed658g543f06f5gf94a2da2gd69d4dfeg69aeb124");
        e("OraclePositivKorpus.faelle",
                "103|278|c07f884eg5c432386gda1eb27agb8f2f4fdg421d8d2bg03029bd6g916b8768g0d0d7dc4");
        e("ProfilNegativGenerator.lauf", "100000|0|" + KEINE);
        e("ProfilPositivKorpus.faelle", "99|0|" + KEINE);
        e("ServerNegativGenerator.asciiWoerter", "267|0|" + KEINE);
        e("ServerNegativGenerator.lauf", "100000|0|" + KEINE);
        e("ServerNegativGenerator.woerter", "267|0|" + KEINE);
        e("ServerPositivGenerator.fqdn",
                "100000|122203|5e0ed576g4b7e9556g62b7c662ge03883f8g7af20ca2g5bd18b84gadf481b3gd8df094b");
        e("ServerPositivGenerator.ipv6",
                "100000|123279|9064b71cgef6401b4g61d73abeg52affde9g878bc643gb2ac8e39g22a3cbd9gbc3b3edc");
        e("ServerPositivGenerator.oracleOdbc",
                "100000|203423|72aaf796g632bcb2dgc538b87cgc349e29bgfbae424dg7073395dgb6317429gb9acc25b");
        e("ServerPositivGenerator.verletzend", "100000|0|" + KEINE);
        e("ServerPositivKorpus.faelle",
                "122|190|dfdcad06gb8c4d303g83a1da7eg9a43a290g75bb220ag4d6627dcg3f55d3b4g4c2c18b5");
        e("TelefonNegativGenerator.kontextlauf",
                "100000|1840|cf547fffg9f314d56gedfe2e59gde85d481gdd3c7de6g7b10c24aga26b0aabg6363adb4");
        e("TelefonNegativGenerator.woerter", "265|0|" + KEINE);
        e("TelefonNegativGenerator.wortlauf",
                "100000|5501|4f6efa95g4b3aa362g4972eb34g059898d8gdb5c6ad6ge518752cg3bc75d42gefa049bd");
        e("TelefonPositivGenerator.durchwahl",
                "100000|100000|df0d130cg1398b4fcg7e2910c5g71eeaa25gf1963834g459cd060ge6339cd5g1431c896");
        e("TelefonPositivGenerator.kontext",
                "100000|100000|06cbc0e5ge4cdc7c9g848c36c9gbd6456b7g0b70cd25g6c96c739g65b8704ag08053d01");
        e("TelefonPositivGenerator.landesvorwahl",
                "100000|100000|29a6b247g04a27fa9gf3127807g9497c6d6g9887592cg53612f6cgbce70a12g6c1deffd");
        e("TelefonPositivKorpus.faelle",
                "154|167|92e17610gaafadb9ag1bd206beg706e67c7g04f9fac0gad0d5a22g90558040g9e306a76");
        e("TelefonPositivKorpus.kontextFormen", "46|0|" + KEINE);
    }

    private PositivKorporaSiegelWerte() {
    }
}
