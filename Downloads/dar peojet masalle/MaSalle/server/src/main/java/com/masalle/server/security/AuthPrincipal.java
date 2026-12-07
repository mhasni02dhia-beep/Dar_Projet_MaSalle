package com.masalle.server.security;

import com.masalle.model.Role;

/**
 * Identite authentifiee attachee a une requete REST.
 */
public record AuthPrincipal(long userId, String email, String fullName, Role role) {

    public boolean hasRole(Role expected) {
        return role == expected;
    }
}
