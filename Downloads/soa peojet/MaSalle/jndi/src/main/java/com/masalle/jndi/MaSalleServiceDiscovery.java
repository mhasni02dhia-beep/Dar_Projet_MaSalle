package com.masalle.jndi;

/**
 * Applique les adresses decouvertes dans JNDI LDAP a la configuration systeme
 * du client, SANS ecraser une valeur explicitement fournie (propriete Java
 * {@code -D} ou variable d'environnement MASALLE_*).
 */
public final class MaSalleServiceDiscovery {

    private MaSalleServiceDiscovery() {
    }

    public static boolean jndiEnabled() {
        return Boolean.parseBoolean(firstNonBlank(
                System.getProperty("masalle.jndi.ldap.enabled"),
                System.getenv("MASALLE_JNDI_LDAP_ENABLED"), "false"));
    }

    /**
     * Si {@code masalle.jndi.ldap.enabled=true}, lit l'annuaire LDAP et
     * remplit les proprietes manquantes. Retourne true si des adresses ont
     * ete appliquees. Les erreurs LDAP sont renvoyees en exception typee.
     */
    public static boolean discoverAndApply() throws NamingExceptionAlias {
        if (!jndiEnabled()) {
            return false;
        }
        return discoverAndApply(LdapServiceDirectory.fromEnvironment());
    }

    public static boolean discoverAndApply(LdapServiceDirectory directory) throws NamingExceptionAlias {
        MaSalleServiceAddresses addresses;
        try {
            addresses = directory.discover();
        } catch (javax.naming.NamingException ex) {
            throw new NamingExceptionAlias("Echec lecture JNDI LDAP : " + ex.getMessage(), ex);
        }
        if (addresses == null || addresses.isEmpty()) {
            return false;
        }
        applyIfUnset("masalle.rest.url", "MASALLE_REST_URL", addresses.restUrl());
        applyIfUnset("masalle.soap.url", "MASALLE_SOAP_URL", addresses.soapUrl());
        applyRmiIfUnset(addresses.rmiUrl());
        applyIfUnset("masalle.jms.url", "MASALLE_JMS_URL", addresses.jmsUrl());
        // CORBA : exposer l'adresse sous masalle.corba.url si un module la lit.
        applyIfUnset("masalle.corba.url", "MASALLE_CORBA_URL", addresses.corbaUrl());
        return true;
    }

    private static void applyIfUnset(String property, String env, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        if (System.getProperty(property) != null && !System.getProperty(property).isBlank()) {
            return; // explicite en -D
        }
        String fromEnv = System.getenv(env);
        if (fromEnv != null && !fromEnv.isBlank()) {
            return; // explicite en environnement
        }
        System.setProperty(property, value.trim());
    }

    private static void applyRmiIfUnset(String rmiUrl) {
        if (rmiUrl == null || rmiUrl.isBlank()) {
            return;
        }
        applyIfUnset("masalle.rmi.url", "MASALLE_RMI_URL", rmiUrl.trim());
        // Derive host + port + service si non fournis explicitement.
        try {
            String rest = rmiUrl.trim();
            if (rest.startsWith("rmi://")) {
                String remainder = rest.substring("rmi://".length());
                int slash = remainder.indexOf('/');
                String hostPort = slash >= 0 ? remainder.substring(0, slash) : remainder;
                String service = slash >= 0 ? remainder.substring(slash + 1) : null;
                int colon = hostPort.indexOf(':');
                String host = colon >= 0 ? hostPort.substring(0, colon) : hostPort;
                String port = colon >= 0 ? hostPort.substring(colon + 1) : null;
                if (host != null && !host.isBlank()) {
                    applyIfUnset("masalle.rmi.host", "MASALLE_RMI_HOST", host);
                    // serverHost n'est pas requis si rmi.host explicite
                }
                if (port != null && !port.isBlank()) {
                    applyIfUnset("masalle.rmi.port", "MASALLE_RMI_PORT", port);
                }
                if (service != null && !service.isBlank()) {
                    applyIfUnset("masalle.rmi.name", "MASALLE_RMI_NAME", service);
                }
            }
        } catch (RuntimeException ignored) {
            // adresse RMI non parseable : la propriete masalle.rmi.url reste posee
        }
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return null;
    }

    /** Exception checked simplifiee (evite d'exposer javax.naming.NamingException aux appelants FX). */
    public static final class NamingExceptionAlias extends Exception {
        public NamingExceptionAlias(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
