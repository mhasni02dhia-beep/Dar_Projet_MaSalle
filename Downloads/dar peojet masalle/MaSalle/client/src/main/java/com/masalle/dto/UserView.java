package com.masalle.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.masalle.model.Role;
import com.masalle.model.User;
import com.masalle.model.UserStatus;

/**
 * Representation publique d'un utilisateur : aucun hash de mot de passe.
 *
 * getFullName() est calcule et n'a pas de setter : on ignore les proprietes
 * inconnues pour que le client Jersey puisse relire le JSON renvoye par le
 * serveur (le champ derive "fullName" est present a la serialisation).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class UserView {
    private Long id;
    private String firstName;
    private String lastName;
    private String email;
    private String phone;
    private Role role;
    private UserStatus status;
    private String createdAt;

    public UserView() {
    }

    public static UserView from(User user) {
        if (user == null) {
            return null;
        }
        UserView view = new UserView();
        view.id = user.getId();
        view.firstName = user.getFirstName();
        view.lastName = user.getLastName();
        view.email = user.getEmail();
        view.phone = user.getPhone();
        view.role = user.getRole();
        view.status = user.getStatus();
        view.createdAt = user.getCreatedAt();
        return view;
    }

    public String getFullName() {
        String first = firstName == null ? "" : firstName.trim();
        String last = lastName == null ? "" : lastName.trim();
        String full = (first + " " + last).trim();
        return full.isBlank() ? email : full;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getFirstName() {
        return firstName;
    }

    public void setFirstName(String firstName) {
        this.firstName = firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public UserStatus getStatus() {
        return status;
    }

    public void setStatus(UserStatus status) {
        this.status = status;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }
}
