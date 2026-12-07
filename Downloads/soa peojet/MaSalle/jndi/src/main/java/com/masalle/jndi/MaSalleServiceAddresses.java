package com.masalle.jndi;

/**
 * Adresses publiees / retrouvees dans l'annuaire JNDI LDAP. Champs vides ou
 * null = service non enregistre / non fourni.
 */
public record MaSalleServiceAddresses(
        String restUrl,
        String soapUrl,
        String rmiUrl,
        String corbaUrl,
        String jmsUrl) {

    public MaSalleServiceAddresses {
        restUrl = blankToNull(restUrl);
        soapUrl = blankToNull(soapUrl);
        rmiUrl = blankToNull(rmiUrl);
        corbaUrl = blankToNull(corbaUrl);
        jmsUrl = blankToNull(jmsUrl);
    }

    public boolean hasAny() {
        return restUrl != null || soapUrl != null || rmiUrl != null || corbaUrl != null || jmsUrl != null;
    }

    public boolean isEmpty() {
        return !hasAny();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
