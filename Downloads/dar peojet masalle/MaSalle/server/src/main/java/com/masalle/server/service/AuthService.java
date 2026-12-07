package com.masalle.server.service;

import com.masalle.dto.AuthResponse;
import com.masalle.dto.LoginRequest;
import com.masalle.dto.RegisterRequest;
import com.masalle.dto.UserView;
import com.masalle.model.NotificationCategory;
import com.masalle.model.Role;
import com.masalle.model.User;
import com.masalle.model.UserStatus;
import com.masalle.server.dao.SessionDao;
import com.masalle.server.dao.UserDao;
import com.masalle.server.security.AuthPrincipal;
import com.masalle.server.security.PasswordHasher;
import com.masalle.server.service.exception.ForbiddenException;
import com.masalle.server.service.exception.UnauthorizedException;
import com.masalle.server.service.exception.ValidationException;
import com.masalle.util.DateTimeUtil;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Authentification et sessions Bearer.
 *
 * - les mots de passe sont haches avec PBKDF2 (jamais en clair) ;
 * - les sessions sont stockees en base et revocables ;
 * - le role ADMIN ne peut jamais etre obtenu via l'inscription publique ;
 * - chaque appel protege verifie le token cote serveur.
 */
public class AuthService {
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final int SESSION_HOURS = 24;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserDao userDao;
    private final SessionDao sessionDao;
    private final NotificationService notificationService;

    public AuthService(UserDao userDao, SessionDao sessionDao, NotificationService notificationService) {
        this.userDao = userDao;
        this.sessionDao = sessionDao;
        this.notificationService = notificationService;
    }

    public AuthResponse register(RegisterRequest request) {
        if (request == null) {
            throw new ValidationException("Le corps de la requete est obligatoire");
        }
        String firstName = required(request.getFirstName(), "Le prenom", 2, 60);
        String lastName = required(request.getLastName(), "Le nom", 2, 60);
        String email = normalizeEmail(request.getEmail());
        String password = requirePassword(request.getPassword());
        String phone = optional(request.getPhone(), 30);
        Role role = request.getRole() == null ? Role.USER : request.getRole();
        if (role == Role.ADMIN) {
            throw new ForbiddenException("L'inscription en tant qu'administrateur est interdite.");
        }
        if (role != Role.USER && role != Role.OWNER) {
            throw new ValidationException("Le role doit etre USER ou OWNER.");
        }
        if (userDao.existsByEmail(email, null)) {
            throw new ValidationException("Un compte utilise deja cet email.");
        }

        User user = new User();
        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setEmail(email);
        user.setPasswordHash(PasswordHasher.hash(password));
        user.setPhone(phone);
        user.setRole(role);
        user.setStatus(UserStatus.ACTIVE);
        user.setCreatedAt(DateTimeUtil.now());
        userDao.create(user);

        notificationService.notifyAdmins("Nouveau compte",
                user.getFullName() + " (" + user.getEmail() + ") vient de creer un compte "
                        + user.getRole().getLabel() + ".",
                NotificationCategory.ACCOUNT, null, null);

        return issueSession(user);
    }

    public AuthResponse login(LoginRequest request) {
        if (request == null) {
            throw new ValidationException("Le corps de la requete est obligatoire");
        }
        String email = normalizeEmail(request.getEmail());
        String password = request.getPassword() == null ? "" : request.getPassword();
        Optional<User> found = userDao.findByEmail(email);
        if (found.isEmpty() || !PasswordHasher.matches(password, found.get().getPasswordHash())) {
            throw new UnauthorizedException("Email ou mot de passe incorrect.");
        }
        User user = found.get();
        if (!user.isActive()) {
            throw new ForbiddenException("Ce compte est desactive. Contactez un administrateur.");
        }
        sessionDao.deleteExpired(DateTimeUtil.now());
        return issueSession(user);
    }

    public void logout(String authorizationHeader) {
        String token = extractToken(authorizationHeader);
        if (token != null) {
            sessionDao.delete(token);
        }
    }

    public AuthPrincipal authenticate(String authorizationHeader) {
        String token = extractToken(authorizationHeader);
        if (token == null) {
            throw new UnauthorizedException("Authentification requise. Envoyez un token Bearer.");
        }
        User user = sessionDao.findActiveUser(token, DateTimeUtil.now())
                .orElseThrow(() -> new UnauthorizedException("Session invalide ou expiree. Reconnectez-vous."));
        return new AuthPrincipal(user.getId(), user.getEmail(), user.getFullName(), user.getRole());
    }

    public UserView currentUser(String authorizationHeader) {
        AuthPrincipal principal = authenticate(authorizationHeader);
        User user = userDao.findById(principal.userId())
                .orElseThrow(() -> new UnauthorizedException("Compte introuvable."));
        return UserView.from(user);
    }

    private AuthResponse issueSession(User user) {
        String token = newToken();
        String createdAt = DateTimeUtil.now();
        String expiresAt = LocalDateTime.now().plusHours(SESSION_HOURS)
                .withNano(0).format(DateTimeUtil.STORAGE_FORMAT);
        sessionDao.create(token, user.getId(), createdAt, expiresAt);
        return new AuthResponse(token, UserView.from(user));
    }

    private String newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    private String extractToken(String authorizationHeader) {
        if (authorizationHeader == null || authorizationHeader.isBlank()) {
            return null;
        }
        String value = authorizationHeader.trim();
        if (value.regionMatches(true, 0, "Bearer ", 0, 7)) {
            value = value.substring(7).trim();
        }
        return value.isBlank() ? null : value;
    }

    public static String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new ValidationException("L'email est obligatoire");
        }
        String value = email.trim().toLowerCase(java.util.Locale.ROOT);
        if (value.length() > 160 || !EMAIL.matcher(value).matches()) {
            throw new ValidationException("Format d'email invalide");
        }
        return value;
    }

    public static String requirePassword(String password) {
        if (password == null || password.length() < 8) {
            throw new ValidationException("Le mot de passe doit contenir au moins 8 caracteres");
        }
        if (password.length() > 200) {
            throw new ValidationException("Le mot de passe est trop long");
        }
        return password;
    }

    private String required(String value, String label, int min, int max) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(label + " est obligatoire");
        }
        String trimmed = value.trim();
        if (trimmed.length() < min || trimmed.length() > max) {
            throw new ValidationException(label + " doit contenir entre " + min + " et " + max + " caracteres");
        }
        return trimmed;
    }

    private String optional(String value, int max) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > max) {
            throw new ValidationException("La valeur ne doit pas depasser " + max + " caracteres");
        }
        return trimmed;
    }
}
