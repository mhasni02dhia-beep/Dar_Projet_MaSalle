package com.masalle.jndi;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Test REEL contre un serveur LDAP (OpenLDAP) si disponible :
 * publie (rebind), relit (lookup), verifie disponibilite, retire.
 * Ignore proprement si aucun annuaire LDAP n'ecoute (tests sans Docker).
 */
class LdapServiceDirectoryTest {

    private static LdapConfig testConfig() {
        String url = System.getenv().getOrDefault("MASALLE_TEST_LDAP_URL", "ldap://localhost:389");
        String baseDn = System.getenv().getOrDefault("MASALLE_TEST_LDAP_BASE_DN", "dc=masalle,dc=local");
        String bindDn = System.getenv().getOrDefault("MASALLE_TEST_LDAP_BIND_DN", "cn=admin," + baseDn);
        String password = System.getenv().getOrDefault("MASALLE_TEST_LDAP_PASSWORD",
                System.getenv().getOrDefault("LDAP_ADMIN_PASSWORD", "admin"));
        return new LdapConfig(url, baseDn, bindDn, password,
                "cn=MaSalleServicesTest", "ou=services");
    }

    @Test
    void publishBindThenDiscoverLookupRealLdap() throws Exception {
        LdapServiceDirectory directory = new LdapServiceDirectory(testConfig());
        org.junit.jupiter.api.Assumptions.assumeTrue(directory.checkLdapAvailability(),
                "Aucun annuaire LDAP joignable ; test reel ignore");
        try {
            // Nettoyage d'un residu.
            try { directory.unpublish(); } catch (Exception ignored) { }

            MaSalleServiceAddresses published = new MaSalleServiceAddresses(
                    "http://192.168.31.195:8080/api",
                    "http://192.168.31.195:8081/ws/reservation",
                    "rmi://192.168.31.195:1099/MaSalleReservationService",
                    "corbaloc::192.168.31.195:2809/RoomService",
                    "tcp://192.168.31.195:61616");
            directory.publish(published);

            assertEquals("cn=MaSalleServicesTest,ou=services,dc=masalle,dc=local", directory.getServiceDn());

            MaSalleServiceAddresses discovered = directory.discover();
            assertEquals(published.restUrl(), discovered.restUrl());
            assertEquals(published.soapUrl(), discovered.soapUrl());
            assertEquals(published.rmiUrl(), discovered.rmiUrl());
            assertEquals(published.corbaUrl(), discovered.corbaUrl());
            assertEquals(published.jmsUrl(), discovered.jmsUrl());
            assertTrue(discovered.hasAny());
            assertTrue(directory.checkServiceDiscovery());
            assertTrue(directory.checkLdapAvailability());

            // Les 5 URIs labeledURI sont bien dans l'annuaire.
            java.util.List<String> raw = directory.listLabeledUris();
            assertEquals(5, raw.size());
            assertTrue(raw.stream().anyMatch(u -> u.endsWith(" REST")));
            assertTrue(raw.stream().anyMatch(u -> u.endsWith(" SOAP")));
            assertTrue(raw.stream().anyMatch(u -> u.endsWith(" RMI")));
            assertTrue(raw.stream().anyMatch(u -> u.endsWith(" CORBA")));
            assertTrue(raw.stream().anyMatch(u -> u.endsWith(" JMS")));

            // Rebind : remplace les valeurs existantes.
            directory.publish(new MaSalleServiceAddresses(
                    "http://127.0.0.1:8080/api", null, null, null, null));
            MaSalleServiceAddresses afterRebind = directory.discover();
            assertEquals("http://127.0.0.1:8080/api", afterRebind.restUrl());
            assertFalse(afterRebind.hasAny() && afterRebind.soapUrl() != null);
        } finally {
            try { directory.unpublish(); } catch (Exception ignored) { }
            directory.close();
        }
    }

    @Test
    void discoverOnMissingEntryReturnsEmptyNotThrow() throws Exception {
        LdapServiceDirectory directory = new LdapServiceDirectory(testConfig());
        org.junit.jupiter.api.Assumptions.assumeTrue(directory.checkLdapAvailability(),
                "Aucun annuaire LDAP joignable ; test reel ignore");
        try { directory.unpublish(); } catch (Exception ignored) { }
        MaSalleServiceAddresses empty = directory.discover();
        assertTrue(empty.isEmpty());
        directory.close();
    }
}
