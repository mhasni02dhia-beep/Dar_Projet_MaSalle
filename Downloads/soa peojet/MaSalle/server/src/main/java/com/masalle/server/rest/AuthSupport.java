package com.masalle.server.rest;

import com.masalle.model.Role;
import com.masalle.server.security.AuthPrincipal;
import com.masalle.server.service.AuthService;
import com.masalle.server.service.exception.ForbiddenException;

/**
 * Verification d'authentification et d'autorisation commune aux ressources
 * protegees. Aucune ressource ne doit lire le token sans passer par ici : le
 * role est toujours verifie cote serveur, jamais uniquement dans l'IHM.
 */
public final class AuthSupport {
    private AuthSupport() {
    }

    public static AuthPrincipal require(AuthService authService, String authorizationHeader) {
        return authService.authenticate(authorizationHeader);
    }

    public static AuthPrincipal requireRole(AuthService authService, String authorizationHeader,
                                            Role... allowedRoles) {
        AuthPrincipal principal = require(authService, authorizationHeader);
        for (Role role : allowedRoles) {
            if (principal.role() == role) {
                return principal;
            }
        }
        throw new ForbiddenException("Acces refuse : votre role ne permet pas cette operation.");
    }
}
