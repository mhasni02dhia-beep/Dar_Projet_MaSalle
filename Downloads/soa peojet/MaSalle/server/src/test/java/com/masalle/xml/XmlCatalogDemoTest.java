package com.masalle.xml;

import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests XML : validation XSD, recherche XPath et protection contre les DOCTYPE.
 * Les ressources testees sont celles livrees dans server/src/main/resources/xml.
 */
class XmlCatalogDemoTest {

    private InputStream xmlResource() {
        InputStream stream = XmlCatalogDemo.class.getResourceAsStream(XmlCatalogDemo.ROOMS_RESOURCE);
        assertTrue(stream != null, "rooms.xml doit etre present dans le classpath");
        return stream;
    }

    private InputStream xsdResource() {
        InputStream stream = XmlCatalogDemo.class.getResourceAsStream(XmlCatalogDemo.XSD_RESOURCE);
        assertTrue(stream != null, "rooms.xsd doit etre present dans le classpath");
        return stream;
    }

    private InputStream text(String xml) {
        return new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void roomsXmlIsValidAgainstXsd() {
        XmlCatalogDemo.ValidationResult result = XmlCatalogDemo.validate(xmlResource(), xsdResource());
        assertTrue(result.valid(), () -> "Erreurs XSD : " + result.errors());
        assertTrue(result.errors().isEmpty());
    }

    @Test
    void invalidCapacityFailsValidation() {
        String xml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <rooms>
                    <room id="R1">
                        <name>Salle invalide</name>
                        <roomType>LAB</roomType>
                        <location>Batiment test</location>
                        <equipment>Rien</equipment>
                        <status>AVAILABLE</status>
                        <capacity>0</capacity>
                    </room>
                </rooms>
                """;
        XmlCatalogDemo.ValidationResult result = XmlCatalogDemo.validate(text(xml), xsdResource());
        assertFalse(result.valid(), "Une capacite de 0 doit violer le XSD");
        assertFalse(result.errors().isEmpty());
    }

    @Test
    void invalidRoomTypeAndDuplicateIdFailValidation() {
        String badType = """
                <?xml version="1.0" encoding="UTF-8"?>
                <rooms>
                    <room id="R1">
                        <name>Salle invalide</name>
                        <roomType>GYMNASIUM</roomType>
                        <location>Batiment test</location>
                        <equipment>Rien</equipment>
                        <status>AVAILABLE</status>
                        <capacity>10</capacity>
                    </room>
                </rooms>
                """;
        assertFalse(XmlCatalogDemo.validate(text(badType), xsdResource()).valid());

        String duplicate = """
                <?xml version="1.0" encoding="UTF-8"?>
                <rooms>
                    <room id="R1">
                        <name>Salle 1</name>
                        <roomType>LAB</roomType>
                        <location>Batiment test</location>
                        <equipment>Rien</equipment>
                        <status>AVAILABLE</status>
                        <capacity>10</capacity>
                    </room>
                    <room id="R1">
                        <name>Salle 2</name>
                        <roomType>LAB</roomType>
                        <location>Batiment test</location>
                        <equipment>Rien</equipment>
                        <status>AVAILABLE</status>
                        <capacity>20</capacity>
                    </room>
                </rooms>
                """;
        assertFalse(XmlCatalogDemo.validate(text(duplicate), xsdResource()).valid(),
                "La cle XSD roomIdKey doit refuser les identifiants dupliques");
    }

    @Test
    void xpathFindsRoomByIdAndByMinimumCapacity() throws IOException {
        Document document = XmlCatalogDemo.parse(xmlResource());

        XmlRoom room = XmlCatalogDemo.findById(document, "R102").orElseThrow();
        assertEquals("Salle B204", room.name());
        assertEquals(20, room.capacity());
        assertEquals("MEETING_ROOM", room.roomType());

        List<XmlRoom> largeRooms = XmlCatalogDemo.findByMinCapacity(document, 30);
        assertEquals(4, largeRooms.size());
        assertTrue(largeRooms.stream().anyMatch(r -> r.id().equals("R101")));
        assertTrue(largeRooms.stream().anyMatch(r -> r.id().equals("R105")));
        assertTrue(largeRooms.stream().allMatch(r -> r.capacity() >= 30));

        assertEquals(6, XmlCatalogDemo.findAll(document).size());
    }

    @Test
    void xpathReturnsEmptyWhenRoomDoesNotExist() throws IOException {
        Document document = XmlCatalogDemo.parse(xmlResource());
        assertTrue(XmlCatalogDemo.findById(document, "R999").isEmpty());
    }

    @Test
    void doctypeIsRejected() {
        String xml = """
                <?xml version="1.0"?>
                <!DOCTYPE rooms [<!ENTITY xxe "test">]>
                <rooms/>
                """;
        assertThrows(IOException.class, () -> XmlCatalogDemo.parse(text(xml)));
    }
}
