package com.masalle.server.rest;

import com.masalle.dto.ChangePasswordRequest;
import com.masalle.dto.UpdateProfileRequest;
import com.masalle.dto.UserView;
import com.masalle.server.security.AuthPrincipal;
import com.masalle.server.service.AuthService;
import com.masalle.server.service.UserService;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * Profil du compte connecte.
 *
 * GET /api/me            -> profil
 * PUT /api/me            -> mise a jour prenom / nom / telephone
 * PUT /api/me/password   -> changement de mot de passe (ancien mot de passe requis)
 */
@Path("/me")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class UserResource {
    private final AuthService authService;
    private final UserService userService;

    @jakarta.inject.Inject
    public UserResource(AuthService authService, UserService userService) {
        this.authService = authService;
        this.userService = userService;
    }

    @GET
    public UserView me(@HeaderParam("Authorization") String authorizationHeader) {
        return authService.currentUser(authorizationHeader);
    }

    @PUT
    public UserView updateProfile(@HeaderParam("Authorization") String authorizationHeader,
                                  UpdateProfileRequest request) {
        AuthPrincipal principal = AuthSupport.require(authService, authorizationHeader);
        return userService.updateProfile(principal.userId(), request);
    }

    @PUT
    @Path("/password")
    public Response changePassword(@HeaderParam("Authorization") String authorizationHeader,
                                   ChangePasswordRequest request) {
        AuthPrincipal principal = AuthSupport.require(authService, authorizationHeader);
        userService.changePassword(principal.userId(), request);
        return Response.noContent().build();
    }
}
