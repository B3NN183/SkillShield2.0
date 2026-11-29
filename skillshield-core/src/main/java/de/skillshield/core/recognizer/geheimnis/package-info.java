/**
 * Erkennung von Passwoertern und Geheimnissen (Feature geheimnisse-erkennung).
 *
 * <p>Das Paket enthaelt die Typkonstanten {@link de.skillshield.core.recognizer.geheimnis.GeheimnisTypen#PASSWORT}
 * und {@link de.skillshield.core.recognizer.geheimnis.GeheimnisTypen#TOKEN}, den
 * {@link de.skillshield.core.recognizer.geheimnis.PasswortRecognizer} (Passwort nach Kontextwort mit {@code :} oder
 * {@code =}, K2 bis K4, Verbindungsregel) und den {@link de.skillshield.core.recognizer.geheimnis.TokenRecognizer}
 * (Token nach Kontextwort, Schema-Formen, kontextfreie Formen JWT, PEM-Koerper und Praefix-Token, Kommandozeile).
 * Die Regeln stehen im Javadoc dieser beiden Klassen und von {@code Verbindungsregel}; die bekannten Grenzen stehen
 * dort und in der folgenden Tabelle.
 *
 * <p>Einordnung in den Scan (Lueckenregel): Ein Kandidat dieser Typen veraendert nie einen Fund der uebrigen
 * Erkenner. Er schuetzt nur die Positionen, die ausserhalb aller uebrigen Funde liegen; die Einzelheiten und der
 * Beweis stehen im Javadoc von {@code de.skillshield.core.recognizer.TextScanner}.
 *
 * <p><b>Grenze zu Test.</b> Jede bekannte Grenze hat einen Test {@code bekannteGrenze...} (Klasse#Methode); der Test
 * {@code GeheimnisJavadocTest} prueft, dass G-1 bis G-20 in der Tabelle stehen und jeder genannte Test existiert.
 * Die Zeilen ohne G-Nummer sind die Grenzen aus Kapitel 12 des Plans und den Abnahmen von T-5 bis T-9. Weitere
 * Tests derselben Grenze (Varianten, Token-Gegenstuecke) stehen in der Ausnahmeliste des Tests und sind dort einer
 * Zeile dieser Tabelle zugeordnet.
 *
 * <table>
 * <caption>Grenze und Test</caption>
 * <tr>
 * <th>Grenze</th>
 * <th>Test</th>
 * </tr>
 * <tr>
 * <td>G-1</td>
 * <td>PasswortGrenzenTest#bekannteGrenze_g1_passwoerterOhneKontextwortWertVorKontextUndMehrzeilenKontext</td>
 * </tr>
 * <tr>
 * <td>G-2</td>
 * <td>PasswortGrenzenTest#bekannteGrenze_g2_passwoerterNurAusBuchstabenOderZiffernUndMitSonderzeichenNurAmEnde</td>
 * </tr>
 * <tr>
 * <td>G-3</td>
 * <td>PasswortGrenzenTest#bekannteGrenze_g3_derselbeWertAnEinerZweitenStelleOhneKontextBleibtStehen</td>
 * </tr>
 * <tr>
 * <td>G-4</td>
 * <td>VerbindungTest#bekannteGrenze_g4_serviceBusEndpointMitSchema_derUrlFundDecktDenSchluessel</td>
 * </tr>
 * <tr>
 * <td>G-5</td>
 * <td>PasswortGrenzenTest#bekannteGrenze_g5_nichtErfassteAufrufformen_keinFund</td>
 * </tr>
 * <tr>
 * <td>G-6</td>
 * <td>PasswortGrenzenTest#bekannteGrenze_g6_oracleFormMitPunktImZiel_derBestehendeEmailFundDecktDasPasswort</td>
 * </tr>
 * <tr>
 * <td>G-7</td>
 * <td>PasswortGrenzenTest#bekannteGrenze_g7_einPasswortDasAufSatzzeichenEndetBleibtDortSichtbar</td>
 * </tr>
 * <tr>
 * <td>G-8</td>
 * <td>PasswortGrenzenTest#bekannteGrenze_g8_kontextwoerterAusserhalbDerListe</td>
 * </tr>
 * <tr>
 * <td>G-9</td>
 * <td>PasswortGrenzenTest#bekannteGrenze_g9_passwoerterMitDollarProzentKlammerOderKleinerBeginnBleiben</td>
 * </tr>
 * <tr>
 * <td>G-10</td>
 * <td>PasswortGrenzenTest#bekannteGrenze_g10_hashesUndPruefsummenBleiben</td>
 * </tr>
 * <tr>
 * <td>G-11</td>
 * <td>PasswortGrenzenTest#bekannteGrenze_g11_derWertStehtImFundImKlartext_wieJederFundtext</td>
 * </tr>
 * <tr>
 * <td>G-12</td>
 * <td>PasswortGrenzenTest#bekannteGrenze_g12_antwortetDieKiMitDemPlatzhalter_
 * stehtNachDerRueckuebersetzungDasPasswortImText</td>
 * </tr>
 * <tr>
 * <td>G-13</td>
 * <td>PasswortGrenzenTest#bekannteGrenze_g13_wertMitLeerzeichenOhneAnfuehrungNurDasErsteWort</td>
 * </tr>
 * <tr>
 * <td>G-14</td>
 * <td>PasswortGrenzenTest#bekannteGrenze_g14_bezeichnerMitGrossKleinUndZiffernHinterK2BisK4IstEinFund</td>
 * </tr>
 * <tr>
 * <td>G-15</td>
 * <td>PasswortGrenzenTest#bekannteGrenze_g15_dieZuordnungEnthaeltDasGeheimnisImKlartext_einTresorMussSieAusnehmen</td>
 * </tr>
 * <tr>
 * <td>G-16</td>
 * <td>TokenGrenzenTest#bekannteGrenze_g16_herstellerTokenOhneKontextwort_keinFund_mitKontextwortEinFund</td>
 * </tr>
 * <tr>
 * <td>G-17</td>
 * <td>TokenGrenzenTest#bekannteGrenze_g17_pemKoerperIstEinMehrzeiligerFund_rueckuebersetzungZeichengleich</td>
 * </tr>
 * <tr>
 * <td>G-18</td>
 * <td>PasswortGrenzenTest#bekannteGrenze_g18_einBestandsfundImWertBleibt_dasGeheimnisZerfaelltInStuecke</td>
 * </tr>
 * <tr>
 * <td>G-19</td>
 * <td>PasswortGrenzenTest#bekannteGrenze_g19_keinKontextwortInnerhalbEinesVerworfenenWertsOhneLeerraum</td>
 * </tr>
 * <tr>
 * <td>G-20</td>
 * <td>PasswortGrenzenTest#bekannteGrenze_g20_platzhalterartigeWerteMitSonderzeichenOderZiffernBleibenFunde</td>
 * </tr>
 * <tr>
 * <td>ISO-Zeitstempel als Wert</td>
 * <td>PasswortGrenzenTest#bekannteGrenze_isoZeitstempelAlsWert_einPasswortInDieserFormBleibtSichtbar</td>
 * </tr>
 * <tr>
 * <td>K4 Wert mit Leerraum</td>
 * <td>PasswortGrenzenTest#bekannteGrenze_k2bisK4_wertMitLeerraumOhneAnfuehrung_nurDasErsteWort_imElementGarKein</td>
 * </tr>
 * <tr>
 * <td>Auszeichnung mit einem Zeichen</td>
 * <td>PasswortGrenzenTest#bekannteGrenze_auszeichnung_einzelneSterneOderUnterstricheBleibenTeilDesFunds</td>
 * </tr>
 * <tr>
 * <td>T-5 Tabelle mit Leerraum nur nach dem ersten Strich</td>
 * <td>PasswortTabellenTest#bekannteGrenze_tabelleMitLeerraumNurHinterDemErstenStrich_fehlalarm</td>
 * </tr>
 * <tr>
 * <td>T-5 maskierte Anfuehrungszeichen ausserhalb von JSON</td>
 * <td>PasswortGrenzenTest#bekannteGrenze_maskierteAnfuehrungszeichenAusserhalbVonJson_keinFund_wertBleibtLesbar</td>
 * </tr>
 * <tr>
 * <td>T-5 Rueckstrich vor dem Begrenzer</td>
 * <td>PasswortGrenzenTest#bekannteGrenze_offen_rueckstrichVorDemBegrenzer_teileDesWertsKoennenLesbarBleiben</td>
 * </tr>
 * <tr>
 * <td>T-5 leerer Wert in kompaktem JSON</td>
 * <td>PasswortGrenzenTest#bekannteGrenze_offen_leererWertInKompaktemJson_derFundLiestUeberDieNaechstenFelder</td>
 * </tr>
 * <tr>
 * <td>T-6 Schema-Wert mit Padding und Folgezeichen</td>
 * <td>TokenSchemaStrengeTest#bekannteGrenze_schemaWertMitEinemPaddingZeichenUndFolgezeichenNachAnfuehrung_keinFund</td>
 * </tr>
 * <tr>
 * <td>T-6 kompaktes CSV-JSON</td>
 * <td>TokenSchemaStrengeTest#bekannteGrenze_kompaktesCsvJsonMitPadding_fundReichtUeberDasWertendeHinaus</td>
 * </tr>
 * <tr>
 * <td>T-6 maskierter Parameter</td>
 * <td>TokenSchemaStrengeTest#bekannteGrenze_bearerMitMaskiertemParameter_istFund</td>
 * </tr>
 * <tr>
 * <td>T-6 angeklebtes zweites Kontextwort</td>
 * <td>TokenSchemaStrengeTest#bekannteGrenze_angeklebtesZweitesKontextwortHinterSchemaWert_nichtAusgewertet</td>
 * </tr>
 * <tr>
 * <td>T-6 Hex und UUID hinter K2 bis K4</td>
 * <td>TokenSchemaStrengeTest#bekannteGrenze_hexUndUuidHinterK2BisK4UndUmbruch_keinFund</td>
 * </tr>
 * <tr>
 * <td>T-6 Base64 mit Schraegstrich am Anfang</td>
 * <td>TokenSchemaStrengeTest#bekannteGrenze_base64MitSchraegstrichAmAnfang_keinFund</td>
 * </tr>
 * <tr>
 * <td>T-6 Negotiate, NTLM, Digest</td>
 * <td>TokenSchemaStrengeTest#bekannteGrenze_negotiateNtlmDigest_keinFund</td>
 * </tr>
 * <tr>
 * <td>T-6 Typwechsel PASSWORT nach TOKEN</td>
 * <td>TokenSchemaStrengeTest#bekannteGrenze_typwechselPasswortNachToken_keinPositionVerloren</td>
 * </tr>
 * <tr>
 * <td>T-7 PEM zwischen Markierungen unter der Schwelle</td>
 * <td>TokenGrenzenTest#bekannteGrenze_pemZwischenMarkierungenMitKopfzeilenUndMarkupTrennern_unterSchwelle_keinFund</td>
 * </tr>
 * <tr>
 * <td>T-7 Satz zwischen Markierungen mit langem Wort</td>
 * <td>TokenGrenzenTest#bekannteGrenze_langesWortZwischenDenMarkierungen_nurAlleinEinFund</td>
 * </tr>
 * <tr>
 * <td>T-7 Praefix-Token ohne Ziffer</td>
 * <td>TokenGrenzenTest#bekannteGrenze_praefixTokenOhneZiffer_keinFund_beiJedemPraefix</td>
 * </tr>
 * <tr>
 * <td>T-7 Bezeichner mit Hersteller-Praefix und Ziffer</td>
 * <td>TokenGrenzenTest#bekannteGrenze_bezeichnerMitHerstellerPraefixUndZiffer_istEinFund</td>
 * </tr>
 * <tr>
 * <td>T-7 JWE und umgebrochenes JWT</td>
 * <td>TokenGrenzenTest#bekannteGrenze_jweMitFuenfTeilenUmgebrochenesJwtUndAngeklebtesWort_keinFund</td>
 * </tr>
 * <tr>
 * <td>T-7 PuTTY-Schluessel</td>
 * <td>TokenGrenzenTest#bekannteGrenze_puttySchluessel_keinFund</td>
 * </tr>
 * <tr>
 * <td>T-7 oeffentliche BEGIN-Markierung zwischen den Markierungen</td>
 * <td>TokenGrenzenTest#bekannteGrenze_beginMarkierungOeffentlicherArtZwischenBeginUndEndPrivaterArt_keinFund</td>
 * </tr>
 * <tr>
 * <td>T-8 zweites Geheimnis hinter Platzhalter-Wert</td>
 * <td>VerbindungTest#bekannteGrenze_zweitesGeheimnisHinterPlatzhalterWert_bleibtLesbar</td>
 * </tr>
 * <tr>
 * <td>T-8 Laufzeit bei Extremeingaben (etwa 3 bis ueber 6 s je Scan bei 1 Mio. Zeichen, je nach Geraet und Last)</td>
 * <td>GeheimnisGrenzlastTest#bekannteGrenze_laufzeitBeiLangenWoertern_
 * dieselbeFormMitKurzenWoerternBleibtUnterZweiSekunden</td>
 * </tr>
 * <tr>
 * <td>T-8 AccountKey ohne zweites Paar</td>
 * <td>VerbindungTest#bekannteGrenze_accountKeyOhneZweitesPaar_istKeinStamm_keinFund</td>
 * </tr>
 * <tr>
 * <td>T-8 Attributpaare in anderer Anordnung</td>
 * <td>PasswortGrenzenTest#bekannteGrenze_attributpaar_andereAnordnungenSindNichtErfasst</td>
 * </tr>
 * <tr>
 * <td>T-9 Kommandozeile mit anderem Leerraum als einem Leerzeichen</td>
 * <td>GeheimnisRoundtripTest#bekannteGrenze_kommandozeileMitAnderemLeerraum_keinFund</td>
 * </tr>
 * <tr>
 * <td>T-9 Kommandozeile: Option nicht in der Liste (--db-password)</td>
 * <td>GeheimnisRoundtripTest#bekannteGrenze_kommandozeileOptionAusserhalbDerListe_keinFund</td>
 * </tr>
 * <tr>
 * <td>T-4 Verbinderzeichen im Wert hinter dem Zwischenteil</td>
 * <td>PasswortGrenzenTest#bekannteGrenze_s1_einVerbinderZeichenImWertGiltAlsK1DesZwischenteils_
 * derWertBleibtLesbarWieInT4</td>
 * </tr>
 * <tr>
 * <td>T-5 kompakte Tabelle: Restfehlalarme</td>
 * <td>PasswortTabellenTest#bekannteGrenze_kompakteZellen_restfehlalarmeUndStrichFolgeVorDemKontextwort</td>
 * </tr>
 * <tr>
 * <td>T-5 kompakte Tabelle: Wert mit Strich darin</td>
 * <td>PasswortTabellenTest#bekannteGrenze_wertMitStrichDarin_bestehtDerErsteTeilNicht_
 * bleibtDerWertLesbar</td>
 * </tr>
 * <tr>
 * <td>T-5 Tabelle ohne Leerraum: Schlussstrich im Fund</td>
 * <td>PasswortGrenzenTest#bekannteGrenze_k3_tabelleOhneLeerraum_derSchlussstrichGehoertZumFund</td>
 * </tr>
 * <tr>
 * <td>K2 Wert mit Bindestrich und Kleinwort</td>
 * <td>PasswortGrenzenTest#bekannteGrenze_k2_wertMitBindestrichUndKleinwortIstKeinFund_
 * einPasswortDieserFormBleibtSichtbar</td>
 * </tr>
 * <tr>
 * <td>T-5 entfallene Verbinderformen</td>
 * <td>PasswortGrenzenTest#bekannteGrenze_k2bisK4_entfalleneFormen_bleibenSichtbarWieInT4</td>
 * </tr>
 * <tr>
 * <td>T-5 K4 Element mit Attribut</td>
 * <td>PasswortGrenzenTest#bekannteGrenze_k4_elementMitAttribut_istKeinFundUndGleichT4</td>
 * </tr>
 * <tr>
 * <td>T-6 Code-Zuweisung mit Funktionsaufruf</td>
 * <td>TokenSchemaStrengeTest#bekannteGrenze_codeZuweisungMitFunktionsaufrufHinterKontextwort_istFund</td>
 * </tr>
 * <tr>
 * <td>T-6 K4-Wert ueber 256 Zeichen</td>
 * <td>TokenSchemaStrengeTest#bekannteGrenze_elementWertUeber256Zeichen_keinFund</td>
 * </tr>
 * <tr>
 * <td>T-6 Wert mit 4096 Zeichen und Klammern am Ende</td>
 * <td>TokenSchemaStrengeTest#bekannteGrenze_wert4096ZeichenMitAnfuehrungUndKlammernAmEnde_keinFund</td>
 * </tr>
 * <tr>
 * <td>T-6 Schema-Formen: Bearer und Authorization</td>
 * <td>TokenGrenzenTest#bekannteGrenze_tokenUnterSechzehnZeichenHinterBearerUndAuthorization_
 * bleibtSichtbar</td>
 * </tr>
 * <tr>
 * <td>T-7 PEM ohne END-Markierung</td>
 * <td>TokenGrenzenTest#bekannteGrenze_pemOhneEnde_dieFolgendeWortzeileGehoertZumKoerper</td>
 * </tr>
 * <tr>
 * <td>T-9: AccountKey hinter Text in derselben Zeile</td>
 * <td>VerbindungTest#bekannteGrenze_accountKeyMitTextVorDerZeichenfolge_keinFund</td>
 * </tr>
 * <tr>
 * <td>K2 bis K4 und Umbruch: Werte mit sechs oder sieben Zeichen</td>
 * <td>PasswortGrenzenTest#bekannteGrenze_k2bisK4UndUmbruch_wertMitSechsOderSiebenZeichen_keinFund</td>
 * </tr>
 * <tr>
 * <td>T-9: Folge-Kontextwort an den Wert geklebt</td>
 * <td>PasswortGrenzenTest#bekannteGrenze_folgeKontextwortAnDenWertGeklebt_folgewertBleibtLesbar</td>
 * </tr>
 * <tr>
 * <td>T-9 Anker der Verbindungsregel ohne Leerraum davor</td>
 * <td>VerbindungTest#bekannteGrenze_ankerOhneLeerraumDavor_keinFund</td>
 * </tr>
 * <tr>
 * <td>T-7 JWT ohne Trenner an das Vorwort geklebt</td>
 * <td>TokenGrenzenTest#bekannteGrenze_jwtOhneTrennerAnDasVorwortGeklebt_keinFund</td>
 * </tr>
 * <tr>
 * <td>T-8 ODBC-Wert ohne Semikolon, ueber 256 Zeichen, naechste Zeile</td>
 * <td>PasswortGrenzenTest#bekannteGrenze_odbc_wertOhneSemikolonReichtBisZumZeilenende_
 * text_dahinterWirdMitErsetzt</td>
 * </tr>
 * </table>
 */
package de.skillshield.core.recognizer.geheimnis;
