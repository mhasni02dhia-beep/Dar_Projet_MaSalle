package com.masalle.server.rest;

import com.masalle.dto.AuthResponse;
import com.masalle.dto.LoginRequest;
import com.masalle.dto.RegisterRequest;
import com.masalle.dto.UserView;
import com.masalle.server.service.AuthService;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * Authentification REST.
 *
 * POST /api/auth/register  -> cree un compte USER ou OWNER et ouvre une session
 * POST /api/auth/login     -> verifie PBKDF2 et renvoie un token Bearer
 * POST /api/auth/logout    -> revoque la session courante
 * GET  /api/auth/me        -> profil du porteur du token
 *
 * Le role ADMIN ne peut jamais etre obtenu par l'inscription publique : il est
 * cree uniquement par un administrateur existant ou par le compte de demo.
 */
@Path("/auth")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class AuthResource {
    private final AuthService authService;

    @jakarta.inject.Inject
    public AuthResource(AuthService authService) {
        this.authService = authService;
    }

    @POST
    @Path("/register")
    public Response register(RegisterRequest request) {
        AuthResponse response = authService.register(request);
        return Response.status(Response.Status.CREATED).entity(response).build();
    }

    @POST
    @Path("/login")
    public AuthResponse login(LoginRequest request) {
        return authService.login(request);
    }

    @POST
    @Path("/logout")
    public Response logout(@HeaderParam("Authorization") String authorizationHeader) {
        authService.logout(authorizationHeader);
        return Response.noContent().build();
    }

    @GET
    @Path("/me")
    public UserView me(@HeaderParam("Authorization") String authorizationHeader) {
        return authService.currentUser(authorizationHeader);
    }
}
