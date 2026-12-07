package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

/**
 * Haelt die Menge der Build-Plugins aller {@code pom.xml} fest (einsatzreife T-4, AK-15): Der Auslieferungsordner
 * entsteht ohne neues Plugin (Plan 1.2); jedes weitere Plugin, in der Wurzel oder in einem Modul, in
 * {@code build/plugins}, {@code pluginManagement} oder einem Profil, laesst den Test scheitern. Die Liste ist
 * eingefroren; ein neues Plugin braucht die ausdrueckliche Freigabe des Nutzers und eine bewusste Aenderung hier.
 * Gelesen wird mit dem XML-Parser des JDK ohne DOCTYPE und ohne externe Entitaeten.
 */
class PomPluginlisteTest {

    /** Die freigegebenen Plugins (Stand vor einsatzreife; clean, resources, compiler, surefire, jar, ...). */
    static final Set<String> ERLAUBT = Set.of("maven-clean-plugin", "maven-resources-plugin",
            "maven-compiler-plugin", "maven-surefire-plugin", "maven-jar-plugin", "maven-enforcer-plugin",
            "maven-shade-plugin", "dependency-check-maven");

    private static final List<String> POMS = List.of("pom.xml", "skillshield-core/pom.xml",
            "skillshield-io/pom.xml", "skillshield-vault/pom.xml", "skillshield-ui/pom.xml",
            "skillshield-app/pom.xml");

    /** Die artifactIds aller Plugin-Elemente einer pom (aus allen Stellen, an denen ein Plugin stehen kann). */
    static Set<String> plugins(InputStream pom) throws IOException {
        try {
            DocumentBuilderFactory fabrik = DocumentBuilderFactory.newInstance();
            fabrik.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            fabrik.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            Document dokument = fabrik.newDocumentBuilder().parse(pom);
            Set<String> ids = new TreeSet<>();
            NodeList alle = dokument.getElementsByTagName("plugin");
            for (int i = 0; i < alle.getLength(); i++) {
                for (Node kind = alle.item(i).getFirstChild(); kind != null; kind = kind.getNextSibling()) {
                    if (kind instanceof Element e && "artifactId".equals(e.getTagName())) {
                        ids.add(e.getTextContent().trim());
                    }
                }
            }
            return ids;
        } catch (ParserConfigurationException | SAXException e) {
            throw new IOException("pom nicht lesbar");
        }
    }

    private static Set<String> plugins(String xml) throws IOException {
        return plugins(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void alleBuildPlugins_allerPoms_sindGenauDieFreigegebenen() throws IOException {
        Set<String> gefunden = new TreeSet<>();
        List<String> fehlende = new ArrayList<>();
        for (String pom : POMS) {
            Path datei = Path.of("..", pom);
            if (!Files.isRegularFile(datei)) {
                fehlende.add(pom);
                continue;
            }
            try (InputStream strom = Files.newInputStream(datei)) {
                Set<String> ids = plugins(strom);
                for (String id : ids) {
                    assertTrue(ERLAUBT.contains(id), "Plugin " + id + " in " + pom + " ist nicht freigegeben");
                }
                gefunden.addAll(ids);
            }
        }
        assertEquals(List.of(), fehlende, "alle poms gefunden");
        assertEquals(ERLAUBT, gefunden, "jedes freigegebene Plugin kommt vor, kein weiteres");
    }

    @Test
    void alleModulpomsSindErfasst() throws IOException {
        List<String> ist = new ArrayList<>();
        try (Stream<Path> ordner = Files.list(Path.of(".."))) {
            ordner.filter(p -> Files.isRegularFile(p.resolve("pom.xml")))
                    .forEach(p -> ist.add(p.getFileName().toString() + "/pom.xml"));
        }
        ist.sort(String::compareTo);
        List<String> soll = new ArrayList<>(POMS);
        soll.remove("pom.xml");
        soll.sort(String::compareTo);
        assertEquals(soll, ist, "es gibt kein Modul mit einer pom, die der Test nicht liest");
    }

    @Test
    void selbsttest_einZusaetzlichesPluginWirdGefunden_auchInPluginManagementUndProfil() throws IOException {
        String kopf = "<project><build>";
        String fuss = "</build></project>";
        assertEquals(Set.of("a"), plugins(kopf + "<plugins><plugin><artifactId>a</artifactId></plugin></plugins>"
                + fuss));
        assertEquals(Set.of("b"), plugins(kopf + "<pluginManagement><plugins><plugin><groupId>g</groupId>"
                + "<artifactId>b</artifactId></plugin></plugins></pluginManagement>" + fuss));
        assertEquals(Set.of("c"), plugins("<project><profiles><profile><build><plugins><plugin>"
                + "<artifactId>c</artifactId></plugin></plugins></build></profile></profiles></project>"));
        assertEquals(Set.of(), plugins("<project><dependencies><dependency><artifactId>d</artifactId></dependency>"
                + "</dependencies></project>"), "eine Abhaengigkeit ist kein Plugin");
    }

    @Test
    void selbsttest_einDoctypeWirdAbgelehnt() {
        String xml = "<!DOCTYPE p [<!ENTITY e SYSTEM \"file:///x\">]><project>&e;</project>";
        assertThrows(IOException.class, () -> plugins(xml));
    }
}
