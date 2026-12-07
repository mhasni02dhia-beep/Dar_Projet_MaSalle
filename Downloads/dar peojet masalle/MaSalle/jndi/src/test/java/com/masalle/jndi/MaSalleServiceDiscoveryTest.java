package com.masalle.jndi;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Les adresses JNDI sont appliquees a la configuration ; les valeurs
 * explicitement fournies (-D ou MASALLE_*) ne sont jamais ecrasees.
 */
class MaSalleServiceDiscoveryTest {

    private static final List<String> TOUCHED = List.of(
            "masalle.rest.url", "masalle.soap.url", "masalle.rmi.url",
            "masalle.rmi.host", "masalle.rmi.port", "masalle.rmi.name",
            "masalle.jms.url", "masalle.corba.url");

    private java.util.Map<String, String> saved = new java.util.HashMap<>();

    @BeforeEach
    void snapshot() {
        saved.clear();
        for (String name : TOUCHED) {
            saved.put(name, System.getProperty(name));
            System.clearProperty(name);
        }
    }

    @AfterEach
    void restore() {
        for (String name : TOUCHED) {
            String value = saved.get(name);
            if (value == null) {
                System.clearProperty(name);
            } else {
                System.setProperty(name, value);
            }
        }
    }

    @Test
    void applyIfUnsetDoesNotOverwriteExplicitConfiguration() throws Exception {
        // Source directe : on teste la logique applyIfUnset indirectement via
        // discoverAndApply avec un annuaire reel si disponible, sinon test
        // purement en memoire d'une impl LDAP factice n'est pas possible ;
        // on verifie ici les regles de priorite sur les proprietes posees.
        // (Le test d'integration reel LDAP est dans LdapServiceDirectoryTest.)

        LdapServiceDirectory directory = new LdapServiceDirectory(testConfig());
        org.junit.jupiter.api.Assumptions.assumeTrue(directory.checkLdapAvailability(),
                "Aucun annuaire LDAP joignable ; test reel ignore");
        try {
            try { directory.unpublish(); } catch (Exception ignored) { }
            directory.publish(new MaSalleServiceAddresses(
                    "http://192.168.31.195:8080/api",
                    "http://192.168.31.195:8081/ws/reservation",
                    "rmi://192.168.31.195:1099/MaSalleReservationService",
                    "corbaloc::192.168.31.195:2809/RoomService",
                    "tcp://192.168.31.195:61616"));

            // 1. Les proprietes absentes sont remplies depuis LDAP.
            assertTrue(MaSalleServiceDiscovery.discoverAndApply(directory));
            assertEquals("http://192.168.31.195:8080/api", System.getProperty("masalle.rest.url"));
            assertEquals("http://192.168.31.195:8081/ws/reservation", System.getProperty("masalle.soap.url"));
            assertEquals("tcp://192.168.31.195:61616", System.getProperty("masalle.jms.url"));
            assertEquals("corbaloc::192.168.31.195:2809/RoomService", System.getProperty("masalle.corba.url"));
            assertEquals("rmi://192.168.31.195:1099/MaSalleReservationService", System.getProperty("masalle.rmi.url"));
            assertEquals("192.168.31.195", System.getProperty("masalle.rmi.host"));
            assertEquals("1099", System.getProperty("masalle.rmi.port"));
            assertEquals("MaSalleReservationService", System.getProperty("masalle.rmi.name"));

            // 2. Une valeur explicitement posee n'est pas ecrasee.
            System.setProperty("masalle.rest.url", "http://explicit.local/api");
            MaSalleServiceDiscovery.discoverAndApply(directory);
            assertEquals("http://explicit.local/api", System.getProperty("masalle.rest.url"));
        } finally {
            try { directory.unpublish(); } catch (Exception ignored) { }
            directory.close();
        }
    }

    @Test
    void emptyDirectoryReturnsFalse() throws Exception {
        LdapServiceDirectory directory = new LdapServiceDirectory(testConfig());
        org.junit.jupiter.api.Assumptions.assumeTrue(directory.checkLdapAvailability(),
                "Aucun annuaire LDAP joignable ; test reel ignore");
        try { directory.unpublish(); } catch (Exception ignored) { }
        // env MASALLE_* du processus test peuvent interferer ; on verifie le
        // retour booleen de la decouverte sur une entree vide.
        assertTrue(!directory.discover().hasAny());
        directory.close();
    }

    private static LdapConfig testConfig() {
        String baseDn = "dc=masalle,dc=local";
        return new LdapConfig(
                System.getenv().getOrDefault("MASALLE_TEST_LDAP_URL", "ldap://localhost:389"),
                baseDn, "cn=admin," + baseDn,
                System.getenv().getOrDefault("LDAP_ADMIN_PASSWORD", "admin"),
                "cn=MaSalleServicesTest", "ou=services");
    }
}
