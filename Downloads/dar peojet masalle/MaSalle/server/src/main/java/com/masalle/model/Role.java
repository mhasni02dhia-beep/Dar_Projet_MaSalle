package com.masalle.model;

/**
 * Roles applicatifs MaSalle.
 * USER reserve, OWNER gere ses salles et les demandes, ADMIN administre la
 * plateforme. Le role est toujours verifie cote serveur.
 */
public enum Role {
    USER("Utilisateur"),
    OWNER("Proprietaire"),
    ADMIN("Administrateur");

    private final String label;

    Role(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    @Override
    public String toString() {
        return label;
    }
}
