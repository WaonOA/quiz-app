package kz.iitu.quiz.config;

import kz.iitu.quiz.entity.Role;
import kz.iitu.quiz.entity.User;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.io.Serial;
import java.util.Collection;
import java.util.List;

/** Authenticated principal; exposes id, full name and role to controllers and Live messages. */
public class AppUserDetails implements UserDetails {

    @Serial
    private static final long serialVersionUID = 1L;

    private final Long id;
    private final String fullName;
    private final String email;
    private final String passwordHash;
    private final Role role;
    private final boolean guest;
    private final String avatar;
    private final String avatarImage;
    private final String status;
    private final String bio;
    private final String cover;
    /** Saved interface language; updated in place when the user switches language during the session. */
    private volatile String preferredLanguage;

    public AppUserDetails(User user) {
        this.id = user.getId();
        this.fullName = user.getFullName();
        this.email = user.getEmail();
        this.passwordHash = user.getPasswordHash();
        this.role = user.getRole();
        this.guest = user.isGuest();
        this.avatar = user.getAvatar();
        this.avatarImage = user.getAvatarImage();
        this.status = user.getStatus();
        this.bio = user.getBio();
        this.cover = user.getCover();
        this.preferredLanguage = user.getPreferredLanguage();
    }

    public Long getId() {
        return id;
    }

    public String getFullName() {
        return fullName;
    }

    public Role getRole() {
        return role;
    }

    public String getPreferredLanguage() {
        return preferredLanguage;
    }

    public void setPreferredLanguage(String preferredLanguage) {
        this.preferredLanguage = preferredLanguage;
    }

    public String getAvatar() {
        return avatar;
    }

    public String getAvatarImage() {
        return avatarImage;
    }

    public String getStatus() {
        return status;
    }

    public String getBio() {
        return bio;
    }

    public String getCover() {
        return cover;
    }

    public boolean isGuest() {
        return guest;
    }

    public boolean isTeacher() {
        return role == Role.TEACHER;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return email;
    }
}
