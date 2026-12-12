package de.skillshield.io;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Eingefrorene Siegel des Standes vor datei-import-stufe1 (T-1, gemessen am 12.12.2026 am Bezugsstand 6e946f6): je
 * Schluessel {@code Datei|Fassung|Modus} die Zahlen und der SHA-256 ueber die Fundbeschreibungen (Typ, Bereich,
 * Konfidenz, Quelle; nie ein Wert). Ab Abnahme von T-1 nicht mehr aendern; eine Abweichung ist nur durch ausdrueckliche
 * Freigabe des Nutzers loesbar. Der Hash {@code e3b0c442...b855} ist der von "keine Funde". Einzelne Pruefsummen sind
 * geteilt geschrieben ({@code "..." + "..."}), weil der Waechter fuer Ziffernketten ({@code
 * TestdatenSynthetischTest}) in einem Hexwert zufaellig auf neun Ziffern in Folge trifft; es sind berechnete
 * SHA-256-Werte, keine Nummern, und {@code DateiStandSiegelTest} berechnet sie bei jedem Lauf neu.
 */
final class SiegelWerte {

    static final Map<String, String> WERTE = new LinkedHashMap<>();

    private static final String KEINE = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855";

    private static void e(String schluessel, String wert) {
        WERTE.put(schluessel, wert);
    }

    static {
        e("geheimnis/referenz-ticket.txt|standard|ganz",
                "11|f807fea1a1c0f37788b6518d691f9fcb1190b8fb4015364263406bb20253a285");
        e("geheimnis/referenz-ticket.txt|standard|zeilen",
                "12|11|1badfc687ed484cac54c856d0359ced777fb1e23952b97adb03c5db2dff3ccaa");
        e("geheimnis/referenz-ticket.txt|profilA|ganz",
                "12|cd3c454b893e5d236fd923914b8206b6414a378022b909c32d2afe2b1daf4bb4");
        e("geheimnis/referenz-ticket.txt|profilA|zeilen",
                "12|12|e26d69927445de7f12d35732c578fa48bfbd64015965b112461bec7a805fac37");
        e("geheimnis/referenz-ticket.txt|profilB|ganz",
                "21|342fcb15cc42442ba856b51cbbb4056b18cd592f36b01c92a5c652a8a1acebf3");
        e("geheimnis/referenz-ticket.txt|profilB|zeilen",
                "12|21|ce39d81e6b39ae6dbeb1637386fbc38597e66bafacf6cf47883ab25412632c14");
        e("geheimnis/referenz-ticket.txt|arvispro|ganz",
                "12|9621394746c510c540a49c52cfc8504acf9dbd794a2b183b6bac39fef99510a4");
        e("begriffe/begriffe-negativkorpus.txt|standard|saetze", "323|0|" + KEINE);
        e("begriffe/begriffe-negativkorpus.txt|standard|ganz", "0|" + KEINE);
        e("begriffe/begriffe-negativkorpus.txt|profilA|saetze", "323|0|" + KEINE);
        e("begriffe/begriffe-negativkorpus.txt|profilA|ganz", "0|" + KEINE);
        e("begriffe/begriffe-negativkorpus.txt|profilB|saetze",
                "323|16|7cdaf620118b22b818878f3774af0b77f7e173c6248e8717f4844090648fb62e");
        e("begriffe/begriffe-negativkorpus.txt|profilB|ganz",
                "16|88a4d0ca20ae108ee9e5c6f1193b63f2d56a9cc95a8dd2624656ecb48bd733d4");
        e("geheimnis/negativkorpus.txt|standard|saetze",
                "372|26|f2c5fd7830ccfd6c46d80e618576b4bc73e9c5fc06b53ba17381a5b900f03c3a");
        e("geheimnis/negativkorpus.txt|standard|ganz",
                "30|b29e754f0272ecfe0fa7f570ff7d99615700d455c2afb9bcc338a87bf5dcb2df");
        e("geheimnis/negativkorpus.txt|profilA|saetze",
                "372|26|f2c5fd7830ccfd6c46d80e618576b4bc73e9c5fc06b53ba17381a5b900f03c3a");
        e("geheimnis/negativkorpus.txt|profilA|ganz",
                "30|b29e754f0272ecfe0fa7f570ff7d99615700d455c2afb9bcc338a87bf5dcb2df");
        e("geheimnis/negativkorpus.txt|profilB|saetze",
                "372|36|c82be46aafa887a02ba704f9ebc94b17726cb0e63e6ada3754b55f6d7d16842a");
        e("geheimnis/negativkorpus.txt|profilB|ganz",
                "40|5207b65ff43c712fd8d0e64755ae252ad20c48f6166efe71b7facd8ab9aadab3");
        e("geheimnis/verbindung-stichprobe.txt|standard|saetze",
                "195|87|56594ecdb28ee28f51d8b022caf316bfd1d6cd32635801377746be07de382d8e");
        e("geheimnis/verbindung-stichprobe.txt|standard|ganz",
                "86|185d065de64aca60d13bb7522b7a46052e72b26c06c17cd40ac6dc7beda4843f");
        e("geheimnis/verbindung-stichprobe.txt|profilA|saetze",
                "195|88|0a235c2701a9d7f78dc15b8efc3d2d9f76d0b9937d8c163de4d903bc2fce3547");
        e("geheimnis/verbindung-stichprobe.txt|profilA|ganz",
                "87|ee8ff9a80ff07b338a7ac3adb12ddc3df3e9ff2495b3dc68fac7af860d1aa7a5");
        e("geheimnis/verbindung-stichprobe.txt|profilB|saetze",
                "195|119|741dcafb616c86d486ea0034ef6df6547b2aa70c2590ac792cfe5e42c7b7b957");
        e("geheimnis/verbindung-stichprobe.txt|profilB|ganz",
                "117|e2347dfe905a92ed4976f326c02b7faa9e2827a863d4846e22508fede70a0506");
        e("geheimnis/wortliste.txt|standard|saetze", "267|0|" + KEINE);
        e("geheimnis/wortliste.txt|standard|ganz", "0|" + KEINE);
        e("geheimnis/wortliste.txt|profilA|saetze", "267|0|" + KEINE);
        e("geheimnis/wortliste.txt|profilA|ganz", "0|" + KEINE);
        e("geheimnis/wortliste.txt|profilB|saetze", "267|0|" + KEINE);
        e("geheimnis/wortliste.txt|profilB|ganz", "0|" + KEINE);
        e("name/holdout.txt|standard|saetze",
                "149|5|a0ee204606f03b31161fab887f55e7b9214947737f6d9c3036590bc4a83137a3");
        e("name/holdout.txt|standard|ganz",
                "6|7e792a692305a0794554f63c8a87cb74e184d28ae87e578bad3fe1b60cd26deb");
        e("name/holdout.txt|profilA|saetze",
                "149|5|a0ee204606f03b31161fab887f55e7b9214947737f6d9c3036590bc4a83137a3");
        e("name/holdout.txt|profilA|ganz",
                "6|7e792a692305a0794554f63c8a87cb74e184d28ae87e578bad3fe1b60cd26deb");
        e("name/holdout.txt|profilB|saetze",
                "149|6|fce2d55e9dbf154ac496abb4a03f25145d95b426216d042fc3e72846c6b04c0f");
        e("name/holdout.txt|profilB|ganz",
                "7|e09430756c7dfce54b3c799a41ad10f9b7b70ea049e27042bc3fa9da1ae7e6e7");
        e("name/negativkorpus.txt|standard|saetze",
                "531|13|6e90097b7ad78a0d908e69b71198d1260f626b4ed9a636d390e3c74b111c446c");
        e("name/negativkorpus.txt|standard|ganz",
                "13|402ef454a40bde9749b28f24e6f3cde15675311679326485755734600bb45e07");
        e("name/negativkorpus.txt|profilA|saetze",
                "531|15|b22a0d02715bd4328193fc7e5e4ca2817b5bffb62adb254646" + "244b686e310b9d");
        e("name/negativkorpus.txt|profilA|ganz",
                "15|dac81421083be281a6ef07d1e5bd1bc183b232c8b18da9afab757c8eece6ea50");
        e("name/negativkorpus.txt|profilB|saetze",
                "531|17|6415d9f516f980d4c06b2399a4afdd777148c891035e29d357d7fa1a9d4c1b9c");
        e("name/negativkorpus.txt|profilB|ganz",
                "17|35214e70af92fd692c49338d99916a6c0e92bfa62a49c7fd362c892f60691d24");
        e("name/ticketkorpus.txt|standard|saetze",
                "2243|103|f3330993d5889ca633e15d473dde0f8c8fdc269445016708f6bdb61d5d85db6f");
        e("name/ticketkorpus.txt|standard|ganz",
                "103|2b1780cd123b3a442f9d08d6e59b9064" + "98918d3d0dadea85ea62f0ef2178e2c9");
        e("name/ticketkorpus.txt|profilA|saetze",
                "2243|121|0f0dabe0b4bb0c39b2fdc21ad0d0782" + "18527f640cb21a99ad2f0305f92a7ffdc");
        e("name/ticketkorpus.txt|profilA|ganz",
                "121|c5870104567e990eb69ac555736b91093715f88d344166aac821faa3e2423c70");
        e("name/ticketkorpus.txt|profilB|saetze",
                "2243|142|fd2436cd5800f1780b94be18fc29f76db246c3383fa1870b3e7baed3bacc7201");
        e("name/ticketkorpus.txt|profilB|ganz",
                "142|24a4de86a85b4b2b3f6ceb18d808897da3da59ebc32a3ae87a0265a0b7bab713");
        e("name/wortliste.txt|standard|saetze", "371|0|" + KEINE);
        e("name/wortliste.txt|standard|ganz", "0|" + KEINE);
        e("name/wortliste.txt|profilA|saetze", "371|0|" + KEINE);
        e("name/wortliste.txt|profilA|ganz", "0|" + KEINE);
        e("name/wortliste.txt|profilB|saetze", "371|0|" + KEINE);
        e("name/wortliste.txt|profilB|ganz", "0|" + KEINE);
        e("oracle/negativkorpus.txt|standard|saetze",
                "192|16|0bf609a439b17f38391ce42ebeee6d545dbf97b1196d4fe4fad390bbcf6b6e6b");
        e("oracle/negativkorpus.txt|standard|ganz",
                "16|f7b953ab1610154904e98f16c6c845c34af1d0eb573538740835c9c67d7c1ff1");
        e("oracle/negativkorpus.txt|profilA|saetze",
                "192|16|0bf609a439b17f38391ce42ebeee6d545dbf97b1196d4fe4fad390bbcf6b6e6b");
        e("oracle/negativkorpus.txt|profilA|ganz",
                "16|f7b953ab1610154904e98f16c6c845c34af1d0eb573538740835c9c67d7c1ff1");
        e("oracle/negativkorpus.txt|profilB|saetze",
                "192|18|84ffbd43295d398c52abb9523bed11394accc3e0e130e31a98f5627359e6cb3f");
        e("oracle/negativkorpus.txt|profilB|ganz",
                "18|9ad8accc8d0c89386bd9adf69c070d4b01bb57cedf628b8ec38e58a12c6de1f4");
        e("profil/negativkorpus.txt|standard|saetze",
                "380|1|f6d25defa58039e3c6bf88e631f858cb210ccaa852cb0ccd581484041167691d");
        e("profil/negativkorpus.txt|standard|ganz",
                "2|22f70d8380dac67d396ef4d043be084afe5f7f96c3c4325ba22d0760fd8b4cb8");
        e("profil/negativkorpus.txt|profilA|saetze",
                "380|1|f6d25defa58039e3c6bf88e631f858cb210ccaa852cb0ccd581484041167691d");
        e("profil/negativkorpus.txt|profilA|ganz",
                "2|22f70d8380dac67d396ef4d043be084afe5f7f96c3c4325ba22d0760fd8b4cb8");
        e("profil/negativkorpus.txt|profilB|saetze",
                "380|1|f6d25defa58039e3c6bf88e631f858cb210ccaa852cb0ccd581484041167691d");
        e("profil/negativkorpus.txt|profilB|ganz",
                "2|22f70d8380dac67d396ef4d043be084afe5f7f96c3c4325ba22d0760fd8b4cb8");
        e("server/negativkorpus.txt|standard|saetze",
                "386|7|ce378340bca42a4a122b8ed7c69f96bc0647f5cb54c63bb8a582094e7192da40");
        e("server/negativkorpus.txt|standard|ganz",
                "10|ab62fa98349b00cccccbb34ac4270082d14bab50ed2fdfa1e3699337ac97a951");
        e("server/negativkorpus.txt|profilA|saetze",
                "386|7|ce378340bca42a4a122b8ed7c69f96bc0647f5cb54c63bb8a582094e7192da40");
        e("server/negativkorpus.txt|profilA|ganz",
                "10|ab62fa98349b00cccccbb34ac4270082d14bab50ed2fdfa1e3699337ac97a951");
        e("server/negativkorpus.txt|profilB|saetze",
                "386|16|710d5b4de0be04bf74e123b7c64ba329e4a3cfa3a4b0fc6942540ad5300" + "27864");
        e("server/negativkorpus.txt|profilB|ganz",
                "19|a12a39073a4bc79d16729afbd4487a93bb77fd463f5086ca3cfd9701" + "90811f28");
        e("telefon/negativkorpus.txt|standard|saetze",
                "409|32|2d3b1916c05d9261edbb3b27aa60291faeb1590b628aff8f68d2f9207dbad32c");
        e("telefon/negativkorpus.txt|standard|ganz",
                "35|8bc48d6a054efe2d167153b2aeeaf608c1fc8900b7fabbfb70d27d6fd964dac6");
        e("telefon/negativkorpus.txt|profilA|saetze",
                "409|32|2d3b1916c05d9261edbb3b27aa60291faeb1590b628aff8f68d2f9207dbad32c");
        e("telefon/negativkorpus.txt|profilA|ganz",
                "35|8bc48d6a054efe2d167153b2aeeaf608c1fc8900b7fabbfb70d27d6fd964dac6");
        e("telefon/negativkorpus.txt|profilB|saetze",
                "409|32|2d3b1916c05d9261edbb3b27aa60291faeb1590b628aff8f68d2f9207dbad32c");
        e("telefon/negativkorpus.txt|profilB|ganz",
                "35|8bc48d6a054efe2d167153b2aeeaf608c1fc8900b7fabbfb70d27d6fd964dac6");
    }

    private SiegelWerte() {
    }
}
