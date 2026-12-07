package com.masalle.server.service;

import com.masalle.dto.ChangePasswordRequest;
import com.masalle.dto.UpdateProfileRequest;
import com.masalle.dto.UserAdminRequest;
import com.masalle.dto.UserView;
import com.masalle.model.Role;
import com.masalle.model.User;
import com.masalle.model.UserStatus;
import com.masalle.server.dao.SessionDao;
import com.masalle.server.dao.UserDao;
import com.masalle.server.security.PasswordHasher;
import com.masalle.server.service.exception.ConflictException;
import com.masalle.server.service.exception.ForbiddenException;
import com.masalle.server.service.exception.NotFoundException;
import com.masalle.server.service.exception.UnauthorizedException;
import com.masalle.server.service.exception.ValidationException;
import com.masalle.util.DateTimeUtil;

import java.util.List;

/**
 * Gestion des comptes : administration par un ADMIN et operations de profil.
 * Les regles de securite (dernier admin, auto-desactivation) sont verifiees ici,
 * jamais uniquement dans l'IHM.
 */
public class UserService {
    private final UserDao userDao;
    private final SessionDao sessionDao;
    private final NotificationService notificationService;

    public UserService(UserDao userDao, SessionDao sessionDao, NotificationService notificationService) {
        this.userDao = userDao;
        this.sessionDao = sessionDao;
        this.notificationService = notificationService;
    }

    public List<UserView> getAll() {
        return userDao.findAll().stream().map(UserView::from).toList();
    }

    public UserView get(long id) {
        return UserView.from(requireUser(id));
    }

    public UserView create(UserAdminRequest request) {
        if (request == null) {
            throw new ValidationException("Le corps de la requete est obligatoire");
        }
        String email = AuthService.normalizeEmail(request.getEmail());
        if (userDao.existsByEmail(email, null)) {
            throw new ValidationException("Un compte utilise deja cet email.");
        }
        User user = new User();
        user.setFirstName(required(request.getFirstName(), "Le prenom", 2, 60));
        user.setLastName(required(request.getLastName(), "Le nom", 2, 60));
        user.setEmail(email);
        user.setPasswordHash(PasswordHasher.hash(AuthService.requirePassword(request.getPassword())));
        user.setPhone(optional(request.getPhone(), 30));
        user.setRole(request.getRole() == null ? Role.USER : request.getRole());
        user.setStatus(request.getStatus() == null ? UserStatus.ACTIVE : request.getStatus());
        user.setCreatedAt(DateTimeUtil.now());
        userDao.create(user);
        notificationService.notifyUser(user.getId(), "Bienvenue sur MaSalle",
                "Votre compte " + user.getRole().getLabel() + " a ete cree par un administrateur.",
                com.masalle.model.NotificationCategory.ACCOUNT, null, null);
        return UserView.from(user);
    }

    public UserView update(long actingAdminId, long id, UserAdminRequest request) {
        User user = requireUser(id);
        if (request == null) {
            throw new ValidationException("Le corps de la requete est obligatoire");
        }
        String email = AuthService.normalizeEmail(request.getEmail());
        if (userDao.existsByEmail(email, id)) {
            throw new ValidationException("Un autre compte utilise deja cet email.");
        }
        Role newRole = request.getRole() == null ? user.getRole() : request.getRole();
        UserStatus newStatus = request.getStatus() == null ? user.getStatus() : request.getStatus();

        if (user.getRole() == Role.ADMIN && newRole != Role.ADMIN) {
            requireAnotherAdmin("Le dernier administrateur ne peut pas etre retrograde.");
        }
        if (id == actingAdminId && newRole != Role.ADMIN) {
            throw new ForbiddenException("Vous ne pouvez pas retirer votre propre role administrateur.");
        }
        if (id == actingAdminId && newStatus == UserStatus.DISABLED) {
            throw new ForbiddenException("Vous ne pouvez pas desactiver votre propre compte.");
        }
        if (user.getRole() == Role.ADMIN && newStatus == UserStatus.DISABLED) {
            requireAnotherAdmin("Le dernier administrateur ne peut pas etre desactive.");
        }

        user.setFirstName(required(request.getFirstName(), "Le prenom", 2, 60));
        user.setLastName(required(request.getLastName(), "Le nom", 2, 60));
        user.setEmail(email);
        user.setPhone(optional(request.getPhone(), 30));
        user.setRole(newRole);
        user.setStatus(newStatus);
        if (request.getPassword() != null && !request.getPassword().isBlank()) {
            user.setPasswordHash(PasswordHasher.hash(AuthService.requirePassword(request.getPassword())));
        }
        userDao.update(user);
        if (newStatus == UserStatus.DISABLED) {
            sessionDao.deleteByUserId(id);
        }
        return UserView.from(user);
    }

    public UserView updateStatus(long actingAdminId, long id, UserStatus status) {
        if (status == null) {
            throw new ValidationException("Le statut est obligatoire");
        }
        User user = requireUser(id);
        if (id == actingAdminId && status == UserStatus.DISABLED) {
            throw new ForbiddenException("Vous ne pouvez pas desactiver votre propre compte.");
        }
        if (user.getRole() == Role.ADMIN && status == UserStatus.DISABLED) {
            requireAnotherAdmin("Le dernier administrateur ne peut pas etre desactive.");
        }
        userDao.updateStatus(id, status);
        user.setStatus(status);
        if (status == UserStatus.DISABLED) {
            sessionDao.deleteByUserId(id);
        }
        return UserView.from(user);
    }

    public void delete(long actingAdminId, long id) {
        User user = requireUser(id);
        if (id == actingAdminId) {
            throw new ForbiddenException("Vous ne pouvez pas supprimer votre propre compte.");
        }
        if (user.getRole() == Role.ADMIN) {
            requireAnotherAdmin("Le dernier administrateur ne peut pas etre supprime.");
        }
        sessionDao.deleteByUserId(id);
        userDao.delete(id);
    }

    public UserView updateProfile(long userId, UpdateProfileRequest request) {
        if (request == null) {
            throw new ValidationException("Le corps de la requete est obligatoire");
        }
        User user = requireUser(userId);
        String firstName = required(request.getFirstName(), "Le prenom", 2, 60);
        String lastName = required(request.getLastName(), "Le nom", 2, 60);
        String phone = optional(request.getPhone(), 30);
        userDao.updateProfile(userId, firstName, lastName, phone);
        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setPhone(phone);
        return UserView.from(user);
    }

    public void changePassword(long userId, ChangePasswordRequest request) {
        if (request == null) {
            throw new ValidationException("Le corps de la requete est obligatoire");
        }
        User user = requireUser(userId);
        if (!PasswordHasher.matches(request.getCurrentPassword(), user.getPasswordHash())) {
            throw new UnauthorizedException("Le mot de passe actuel est incorrect.");
        }
        userDao.updatePassword(userId, PasswordHasher.hash(
                AuthService.requirePassword(request.getNewPassword())));
    }

    private void requireAnotherAdmin(String message) {
        if (userDao.countByRole(Role.ADMIN) <= 1) {
            throw new ConflictException(message);
        }
    }

    private User requireUser(long id) {
        return userDao.findById(id)
                .orElseThrow(() -> new NotFoundException("Utilisateur introuvable : id=" + id));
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
