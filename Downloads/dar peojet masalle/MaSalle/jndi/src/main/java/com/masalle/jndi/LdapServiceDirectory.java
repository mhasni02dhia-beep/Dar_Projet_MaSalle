package com.masalle.jndi;

import javax.naming.Context;
import javax.naming.NameAlreadyBoundException;
import javax.naming.NameNotFoundException;
import javax.naming.NamingException;
import javax.naming.directory.Attribute;
import javax.naming.directory.Attributes;
import javax.naming.directory.BasicAttribute;
import javax.naming.directory.BasicAttributes;
import javax.naming.directory.DirContext;
import javax.naming.directory.InitialDirContext;
import java.util.ArrayList;
import java.util.Hashtable;
import java.util.List;
import java.util.Locale;

/**
 * Annuaire JNDI LDAP reel pour la decouverte des services MaSalle.
 *
 * Une seule entree (defaut {@code cn=MaSalleServices,ou=services,dc=masalle,dc=local})
 * contient un attribut multi-value {@code labeledURI} :
 * <ul>
 *   <li>{@code <url> REST}</li>
 *   <li>{@code <url> SOAP}</li>
 *   <li>{@code <url> RMI}</li>
 *   <li>{@code <url> CORBA}</li>
 *   <li>{@code <url> JMS}</li>
 * </ul>
 * ObjectClass {@code organizationalRole + labeledURIObject} (schemas LDAP
 * courants), attribut {@code cn}, description. Bind / rebind / lookup /
 * verification de disponibilite / erreurs. Ce n'est PAS le registre RMI.
 */
public final class LdapServiceDirectory implements AutoCloseable {

    public static final String LABELED_URI_ATTRIBUTE = "labeledURI";
    public static final String DESCRIPTION_ATTRIBUTE = "description";
    public static final String CN_ATTRIBUTE = "cn";

    public static final String REST_LABEL = "REST";
    public static final String SOAP_LABEL = "SOAP";
    public static final String RMI_LABEL = "RMI";
    public static final String CORBA_LABEL = "CORBA";
    public static final String JMS_LABEL = "JMS";

    private final LdapConfig config;
    private DirContext context;

    public LdapServiceDirectory() {
        this(LdapConfig.fromEnvironment());
    }

    public LdapServiceDirectory(LdapConfig config) {
        this.config = config;
    }

    public static LdapServiceDirectory fromEnvironment() {
        return new LdapServiceDirectory(LdapConfig.fromEnvironment());
    }

    public LdapConfig getConfig() {
        return config;
    }

    public String getServiceDn() {
        return config.serviceDn();
    }

    private DirContext context() throws NamingException {
        if (context != null) {
            return context;
        }
        Hashtable<String, String> env = new Hashtable<>();
        env.put(Context.INITIAL_CONTEXT_FACTORY, "com.sun.jndi.ldap.LdapCtxFactory");
        env.put(Context.PROVIDER_URL, config.url());
        env.put(Context.SECURITY_AUTHENTICATION, "simple");
        if (config.bindDn() != null && !config.bindDn().isBlank()) {
            env.put(Context.SECURITY_PRINCIPAL, config.bindDn());
            env.put(Context.SECURITY_CREDENTIALS, config.password() == null ? "" : config.password());
        }
        env.put(Context.REFERRAL, "follow");
        context = new InitialDirContext(env);
        return context;
    }

    // ------------------------------------------------------------------
    // Bind / rebind
    // ------------------------------------------------------------------

    /** Enregistre (rebind) les adresses publiees ; cree ou=services si absent. */
    public void publish(MaSalleServiceAddresses addresses) throws NamingException {
        if (addresses == null || addresses.isEmpty()) {
            throw new NamingException("Aucune adresse service a publier dans JNDI");
        }
        DirContext ctx = context();
        ensureServiceOu(ctx);

        BasicAttributes attrs = new BasicAttributes();
        BasicAttribute objectClass = new BasicAttribute("objectClass");
        objectClass.add("top");
        objectClass.add("organizationalRole");
        objectClass.add("labeledURIObject");
        attrs.put(objectClass);
        attrs.put(CN_ATTRIBUTE, config.serviceCn());
        attrs.put(DESCRIPTION_ATTRIBUTE, "Services distribues MaSalle (REST/SOAP/RMI/CORBA/JMS)");

        BasicAttribute labeledUri = new BasicAttribute(LABELED_URI_ATTRIBUTE);
        addUri(labeledUri, addresses.restUrl(), REST_LABEL);
        addUri(labeledUri, addresses.soapUrl(), SOAP_LABEL);
        addUri(labeledUri, addresses.rmiUrl(), RMI_LABEL);
        addUri(labeledUri, addresses.corbaUrl(), CORBA_LABEL);
        addUri(labeledUri, addresses.jmsUrl(), JMS_LABEL);
        if (labeledUri.size() == 0) {
            throw new NamingException("Aucune URL valide a publier");
        }
        attrs.put(labeledUri);

        String serviceDn = config.serviceDn();
        // rebind atomique (remplace les valeurs existantes de cette entree).
        ctx.rebind(serviceDn, null, attrs);
    }

    private void ensureServiceOu(DirContext ctx) throws NamingException {
        String ouDn = config.serviceOuDn();
        try {
            ctx.getAttributes(ouDn, new String[]{CN_ATTRIBUTE});
            return; // existe deja
        } catch (NameNotFoundException ignored) {
            // creer
        }
        BasicAttributes ouAttrs = new BasicAttributes();
        BasicAttribute objectClass = new BasicAttribute("objectClass");
        objectClass.add("top");
        objectClass.add("organizationalUnit");
        ouAttrs.put(objectClass);
        ouAttrs.put("ou", config.serviceOuName());
        try {
            ctx.createSubcontext(ouDn, ouAttrs);
        } catch (NameAlreadyBoundException already) {
            // course : cree entre-temps
        }
    }

    private static void addUri(BasicAttribute attribute, String url, String label) throws NamingException {
        if (url == null || url.isBlank()) {
            return;
        }
        String trimmed = url.trim();
        if (trimmed.contains(" ")) {
            throw new NamingException("URL LDAP invalide (espace) : " + trimmed);
        }
        attribute.add(trimmed + " " + label);
    }

    // ------------------------------------------------------------------
    // Lookup
    // ------------------------------------------------------------------

    /** Lit l'entree service et renvoie les adresses (champs absents = null). */
    public MaSalleServiceAddresses discover() throws NamingException {
        DirContext ctx = context();
        Attributes attrs;
        try {
            attrs = ctx.getAttributes(config.serviceDn(),
                    new String[]{LABELED_URI_ATTRIBUTE, DESCRIPTION_ATTRIBUTE, CN_ATTRIBUTE});
        } catch (NameNotFoundException ex) {
            return new MaSalleServiceAddresses(null, null, null, null, null);
        }
        String rest = null;
        String soap = null;
        String rmi = null;
        String corba = null;
        String jms = null;
        Attribute labeledUri = attrs.get(LABELED_URI_ATTRIBUTE);
        if (labeledUri != null) {
            for (int i = 0; i < labeledUri.size(); i++) {
                Object raw = labeledUri.get(i);
                if (raw == null) {
                    continue;
                }
                String value = raw.toString().trim();
                if (value.isEmpty()) {
                    continue;
                }
                String[] urlAndLabel = value.split("\\s+", 2);
                String url = urlAndLabel[0];
                String label = urlAndLabel.length >= 2 ? urlAndLabel[1].trim().toUpperCase(Locale.ROOT) : "";
                switch (label) {
                    case REST_LABEL -> rest = url;
                    case SOAP_LABEL -> soap = url;
                    case RMI_LABEL -> rmi = url;
                    case CORBA_LABEL -> corba = url;
                    case JMS_LABEL -> jms = url;
                    default -> {
                        // label inconnu : on renvoie quand meme l'URL sans mapping si possible
                    }
                }
            }
        }
        return new MaSalleServiceAddresses(rest, soap, rmi, corba, jms);
    }

    /** Vrai si l'annuaire LDAP repond et que l'entree service contient des adresses. */
    public boolean checkServiceDiscovery() {
        try {
            MaSalleServiceAddresses addresses = discover();
            return addresses != null && addresses.hasAny();
        } catch (NamingException ex) {
            return false;
        }
    }

    /** Vrai si le serveur LDAP est joignable (indifferent a la presence de l'entree). */
    public boolean checkLdapAvailability() {
        try {
            context().getAttributes(config.baseDn(), new String[]{CN_ATTRIBUTE});
            return true;
        } catch (NameNotFoundException ex) {
            return true; // serveur joignable, base vide
        } catch (NamingException ex) {
            return false;
        }
    }

    /** Retire l'entree service si elle existe (nettoyage tests / administration). */
    public void unpublish() throws NamingException {
        try {
            context().unbind(config.serviceDn());
        } catch (NameNotFoundException ignored) {
            // absent
        }
    }

    /** Liste les URIs labeledURI brutes (diagnostic). */
    public List<String> listLabeledUris() throws NamingException {
        Attribute attribute = context().getAttributes(config.serviceDn(),
                new String[]{LABELED_URI_ATTRIBUTE}).get(LABELED_URI_ATTRIBUTE);
        List<String> result = new ArrayList<>();
        if (attribute != null) {
            for (int i = 0; i < attribute.size(); i++) {
                result.add(String.valueOf(attribute.get(i)));
            }
        }
        return result;
    }

    @Override
    public synchronized void close() {
        if (context != null) {
            try {
                context.close();
            } catch (NamingException ignored) {
                // arret
            }
            context = null;
        }
    }
}
