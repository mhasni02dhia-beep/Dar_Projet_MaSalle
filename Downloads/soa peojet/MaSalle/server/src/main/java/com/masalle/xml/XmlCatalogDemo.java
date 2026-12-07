package com.masalle.xml;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.ErrorHandler;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;
import javax.xml.validation.Validator;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathExpressionException;
import javax.xml.xpath.XPathFactory;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Demonstration autonome des technologies XML du projet :
 *  1. chargement de rooms.xml ;
 *  2. validation contre rooms.xsd ;
 *  3. recherche XPath par identifiant ;
 *  4. recherche XPath par capacite minimale.
 *
 * Cette classe est independante de la base SQLite : elle montre que le projet
 * maitrise XML, XSD et XPath en plus de REST/SOAP.
 */
public final class XmlCatalogDemo {
    public static final String ROOMS_RESOURCE = "/xml/rooms.xml";
    public static final String XSD_RESOURCE = "/xml/rooms.xsd";

    private XmlCatalogDemo() {
    }

    public static void main(String[] args) {
        System.out.println("==========================================================");
        System.out.println(" MaSalle - demonstration XML / XSD / XPath");
        System.out.println("==========================================================");
        try {
            Path xmlPath = args.length > 0 ? Path.of(args[0]) : null;
            Path xsdPath = args.length > 1 ? Path.of(args[1]) : null;

            String xmlLabel = xmlPath == null ? "classpath:" + ROOMS_RESOURCE : xmlPath.toString();
            String xsdLabel = xsdPath == null ? "classpath:" + XSD_RESOURCE : xsdPath.toString();
            System.out.println("XML : " + xmlLabel);
            System.out.println("XSD : " + xsdLabel);

            ValidationResult validation = validate(readXml(xmlPath), readXsd(xsdPath));
            if (validation.valid()) {
                System.out.println("[OK] Validation XSD reussie : le document respecte rooms.xsd.");
            } else {
                System.out.println("[ECHEC] Validation XSD :");
                validation.errors().forEach(error -> System.out.println("  - " + error));
                return;
            }

            Document document = parse(readXml(xmlPath));

            System.out.println();
            System.out.println("--- XPath 1 : salle dont l'attribut id vaut R102 ---");
            Optional<XmlRoom> room = findById(document, "R102");
            room.ifPresentOrElse(
                    found -> System.out.println("Trouvee : " + format(found)),
                    () -> System.out.println("Aucune salle R102."));

            System.out.println();
            System.out.println("--- XPath 2 : salles de capacite >= 30 ---");
            List<XmlRoom> largeRooms = findByMinCapacity(document, 30);
            if (largeRooms.isEmpty()) {
                System.out.println("Aucune salle.");
            } else {
                largeRooms.forEach(found -> System.out.println("  - " + format(found)));
            }
            System.out.println();
            System.out.println("Nombre total de salles dans rooms.xml : " + findAll(document).size());
            System.out.println("Demonstration terminee.");
        } catch (Exception ex) {
            System.err.println("Erreur pendant la demonstration XML : " + ex.getMessage());
        }
    }

    private static String format(XmlRoom room) {
        return room.id() + " | " + room.name() + " | " + room.roomType()
                + " | capacite=" + room.capacity() + " | statut=" + room.status();
    }

    /**
     * Valide un flux XML contre un flux XSD et collecte toutes les erreurs.
     */
    public static ValidationResult validate(InputStream xmlStream, InputStream xsdStream) {
        List<String> errors = new ArrayList<>();
        try (xmlStream; xsdStream) {
            SchemaFactory schemaFactory = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
            schemaFactory.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            schemaFactory.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            Schema schema = schemaFactory.newSchema(new StreamSource(xsdStream));
            Validator validator = schema.newValidator();
            validator.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            validator.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            validator.setErrorHandler(new ErrorHandler() {
                @Override
                public void warning(SAXParseException exception) {
                    // Les avertissements ne rendent pas le document invalide.
                }

                @Override
                public void error(SAXParseException exception) {
                    errors.add("ligne " + exception.getLineNumber() + " : " + exception.getMessage());
                }

                @Override
                public void fatalError(SAXParseException exception) {
                    errors.add("ligne " + exception.getLineNumber() + " : " + exception.getMessage());
                }
            });
            validator.validate(new StreamSource(xmlStream));
        } catch (SAXException | IOException ex) {
            errors.add(ex.getMessage());
        }
        String message = errors.isEmpty() ? "Document valide" : "Document invalide";
        return new ValidationResult(errors.isEmpty(), message, List.copyOf(errors));
    }

    /**
     * Construit un Document securise (DOCTYPE et entites externes desactives).
     */
    public static Document parse(InputStream xmlStream) throws IOException {
        try (xmlStream) {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            return builder.parse(xmlStream);
        } catch (ParserConfigurationException | SAXException ex) {
            throw new IOException("Impossible de parser le XML : " + ex.getMessage(), ex);
        }
    }

    public static Optional<XmlRoom> findById(Document document, String id) {
        try {
            XPath xpath = newXPath();
            xpath.setXPathVariableResolver(name -> "id".equals(name.getLocalPart()) ? id : null);
            Node node = (Node) xpath.evaluate("/rooms/room[@id=$id]", document, XPathConstants.NODE);
            return node == null ? Optional.empty() : Optional.of(toXmlRoom((Element) node));
        } catch (XPathExpressionException ex) {
            throw new IllegalStateException("Expression XPath invalide", ex);
        }
    }

    public static List<XmlRoom> findByMinCapacity(Document document, int minimumCapacity) {
        try {
            XPath xpath = newXPath();
            xpath.setXPathVariableResolver(name ->
                    "minCapacity".equals(name.getLocalPart()) ? minimumCapacity : null);
            NodeList nodes = (NodeList) xpath.evaluate("/rooms/room[capacity >= $minCapacity]",
                    document, XPathConstants.NODESET);
            List<XmlRoom> rooms = new ArrayList<>();
            for (int i = 0; i < nodes.getLength(); i++) {
                rooms.add(toXmlRoom((Element) nodes.item(i)));
            }
            return rooms;
        } catch (XPathExpressionException ex) {
            throw new IllegalStateException("Expression XPath invalide", ex);
        }
    }

    public static List<XmlRoom> findAll(Document document) {
        try {
            XPath xpath = newXPath();
            NodeList nodes = (NodeList) xpath.evaluate("/rooms/room", document, XPathConstants.NODESET);
            List<XmlRoom> rooms = new ArrayList<>();
            for (int i = 0; i < nodes.getLength(); i++) {
                rooms.add(toXmlRoom((Element) nodes.item(i)));
            }
            return rooms;
        } catch (XPathExpressionException ex) {
            throw new IllegalStateException("Expression XPath invalide", ex);
        }
    }

    private static XPath newXPath() {
        return XPathFactory.newInstance().newXPath();
    }

    private static XmlRoom toXmlRoom(Element element) {
        return new XmlRoom(
                element.getAttribute("id"),
                childText(element, "name"),
                childText(element, "roomType"),
                childText(element, "location"),
                childText(element, "equipment"),
                childText(element, "status"),
                Integer.parseInt(childText(element, "capacity"))
        );
    }

    private static String childText(Element element, String tagName) {
        NodeList children = element.getElementsByTagName(tagName);
        return children.getLength() == 0 ? "" : children.item(0).getTextContent().trim();
    }

    private static InputStream readXml(Path path) throws IOException {
        return path == null
                ? requiredResource(ROOMS_RESOURCE)
                : Files.newInputStream(path);
    }

    private static InputStream readXsd(Path path) throws IOException {
        return path == null
                ? requiredResource(XSD_RESOURCE)
                : Files.newInputStream(path);
    }

    private static InputStream requiredResource(String name) throws IOException {
        InputStream stream = XmlCatalogDemo.class.getResourceAsStream(name);
        if (stream == null) {
            throw new IOException("Ressource introuvable dans le classpath : " + name);
        }
        return stream;
    }

    public record ValidationResult(boolean valid, String message, List<String> errors) {
    }
}
