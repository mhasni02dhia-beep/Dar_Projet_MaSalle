package com.masalle.jndi;

import java.util.function.Supplier;

/**
 * Configuration LDAP/JNDI pour l'annuaire de services MaSalle.
 *
 * Variables d'environnement (aucun secret dans le code) :
 * <ul>
 *   <li>MASALLE_LDAP_URL ou MASALLE_JNDI_URL (defaut ldap://localhost:389)</li>
 *   <li>MASALLE_LDAP_BASE_DN (defaut dc=masalle,dc=local)</li>
 *   <li>MASALLE_LDAP_BIND_DN (defaut cn=admin,&lt;baseDn&gt;)</li>
 *   <li>MASALLE_LDAP_PASSWORD ou LDAP_ADMIN_PASSWORD (defaut vide)</li>
 *   <li>MASALLE_LDAP_SERVICE_RDN (defaut cn=MaSalleServices)</li>
 *   <li>MASALLE_LDAP_SERVICE_OU (defaut ou=services)</li>
 * </ul>
 * Proprietes systeme Java correspondantes : masalle.ldap.url, masalle.ldap.base.dn,
 * masalle.ldap.bind.dn, masalle.ldap.password, masalle.ldap.service.rdn,
 * masalle.ldap.service.ou. Les proprietes systeme ont priorite.
 */
public record LdapConfig(
        String url,
        String baseDn,
        String bindDn,
        String password,
        String serviceRdn,
        String serviceOu) {

    public LdapConfig {
        url = orDefault(url, "ldap://localhost:389");
        baseDn = orDefault(baseDn, "dc=masalle,dc=local");
        bindDn = bindDn == null || bindDn.isBlank() ? "cn=admin," + baseDn : bindDn.trim();
        password = password == null ? "" : password;
        serviceRdn = orDefault(serviceRdn, "cn=MaSalleServices");
        serviceOu = orDefault(serviceOu, "ou=services");
    }

    public static LdapConfig fromEnvironment() {
        String baseDn = read("masalle.ldap.base.dn", () -> firstNonBlank(System.getenv("MASALLE_LDAP_BASE_DN")),
                "dc=masalle,dc=local");
        return new LdapConfig(
                read("masalle.ldap.url", () -> firstNonBlank(
                        System.getenv("MASALLE_LDAP_URL"), System.getenv("MASALLE_JNDI_URL")),
                        "ldap://localhost:389"),
                baseDn,
                read("masalle.ldap.bind.dn", () -> firstNonBlank(System.getenv("MASALLE_LDAP_BIND_DN")), null),
                read("masalle.ldap.password", () -> firstNonBlank(
                        System.getenv("MASALLE_LDAP_PASSWORD"), System.getenv("LDAP_ADMIN_PASSWORD")), ""),
                read("masalle.ldap.service.rdn", () -> firstNonBlank(System.getenv("MASALLE_LDAP_SERVICE_RDN")),
                        "cn=MaSalleServices"),
                read("masalle.ldap.service.ou", () -> firstNonBlank(System.getenv("MASALLE_LDAP_SERVICE_OU")),
                        "ou=services"));
    }

    /** DN complet de l'entree service : cn=MaSalleServices,ou=services,dc=masalle,dc=local */
    public String serviceDn() {
        return serviceRdn + "," + serviceOu + "," + baseDn;
    }

    /** DN complet du conteneur services : ou=services,dc=masalle,dc=local */
    public String serviceOuDn() {
        return serviceOu + "," + baseDn;
    }

    /** Valeur cn=MaSalleServices -> MaSalleServices. */
    public String serviceCn() {
        int eq = serviceRdn.indexOf('=');
        return eq >= 0 ? serviceRdn.substring(eq + 1).trim() : serviceRdn.trim();
    }

    /** ou=services -> services. */
    public String serviceOuName() {
        int eq = serviceOu.indexOf('=');
        return eq >= 0 ? serviceOu.substring(eq + 1).trim() : serviceOu.trim();
    }

    private static String read(String property, Supplier<String> env, String defaultValue) {
        String fromSystem = System.getProperty(property);
        if (fromSystem != null && !fromSystem.isBlank()) {
            return fromSystem.trim();
        }
        String fromEnv = env.get();
        if (fromEnv != null && !fromEnv.isBlank()) {
            return fromEnv.trim();
        }
        return defaultValue;
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return null;
    }

    private static String orDefault(String value, String defaultValue) {
        return value == null || value.isBlank() ? defaultValue : value.trim();
    }
}
