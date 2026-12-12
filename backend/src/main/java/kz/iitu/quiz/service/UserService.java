package kz.iitu.quiz.service;

import kz.iitu.quiz.entity.Avatars;
import java.util.UUID;
import kz.iitu.quiz.entity.Role;
import kz.iitu.quiz.config.AppUserDetails;
import kz.iitu.quiz.dto.RegisterForm;
import kz.iitu.quiz.entity.User;
import kz.iitu.quiz.exception.FormValidationException;
import kz.iitu.quiz.exception.InvalidCredentialsException;
import kz.iitu.quiz.exception.NotFoundException;
import kz.iitu.quiz.i18n.SupportedLanguage;
import kz.iitu.quiz.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserService implements UserDetailsService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        return userRepository.findByEmailIgnoreCase(normalizeEmail(email))
                .map(AppUserDetails::new)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
    }

    @Transactional
    public AppUserDetails register(RegisterForm form, String language) {
        String email = normalizeEmail(form.getEmail());
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new FormValidationException("email", "validation.email.taken");
        }
        if (form.getPassword() == null || form.getPassword().length() < 8) {
            throw new FormValidationException("password", "validation.password.tooShort", 8);
        }
        if (form.getRole() == null) {
            throw new FormValidationException("role", "validation.role.required");
        }
        User user = new User(form.getFullName().trim(), email, passwordEncoder.encode(form.getPassword()), form.getRole());
        user.setPreferredLanguage(SupportedLanguage.fromCode(language).map(SupportedLanguage::getCode).orElse(null));
        return new AppUserDetails(userRepository.save(user));
    }

    /** The email is not a real address and the password is not known to anyone: the account lives in its tokens. */
    @Transactional
    public AppUserDetails registerGuest(String nickname, String avatar, String language) {
        requireKnownAvatar(avatar);
        User user = new User(nickname.trim(), "guest-" + UUID.randomUUID() + "@guest.invalid",
                passwordEncoder.encode(UUID.randomUUID().toString()), Role.STUDENT);
        user.setGuest(true);
        user.setAvatar(avatar);
        user.setPreferredLanguage(SupportedLanguage.fromCode(language).map(SupportedLanguage::getCode).orElse(null));
        return new AppUserDetails(userRepository.save(user));
    }

    /**
     * Checks email + password for the API. The saved language wins; a user without one gets {@code language}
     * saved.
     */
    @Transactional
    public AppUserDetails authenticate(String email, String password, String language) {
        User user = userRepository.findByEmailIgnoreCase(normalizeEmail(email))
                .filter(u -> password != null && passwordEncoder.matches(password, u.getPasswordHash()))
                .orElseThrow(InvalidCredentialsException::new);
        if (SupportedLanguage.fromCode(user.getPreferredLanguage()).isEmpty()) {
            SupportedLanguage.fromCode(language).ifPresent(lang -> user.setPreferredLanguage(lang.getCode()));
        }
        return new AppUserDetails(user);
    }

    public AppUserDetails getUser(Long userId) {
        return userRepository.findById(userId).map(AppUserDetails::new)
                .orElseThrow(() -> new NotFoundException("error.404.text"));
    }

    @Transactional
    public void changeName(Long userId, String fullName) {
        userRepository.findById(userId).ifPresent(user -> user.setFullName(fullName.trim()));
    }

    @Transactional
    public void changeAvatar(Long userId, String avatar) {
        requireKnownAvatar(avatar);
        userRepository.findById(userId).ifPresent(user -> user.setAvatar(avatar));
    }

    private static void requireKnownAvatar(String avatar) {
        if (avatar != null && !Avatars.ALL.contains(avatar)) {
            throw new FormValidationException("avatar", "validation.avatar.unknown");
        }
    }

    /** 400 on {@code currentPassword} when it does not match the saved one. */
    @Transactional
    public void changePassword(Long userId, String currentPassword, String newPassword) {
        User user = userRepository.findById(userId).orElseThrow(() -> new NotFoundException("error.404.text"));
        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new FormValidationException("currentPassword", "validation.currentPassword.wrong");
        }
        user.setPasswordHash(passwordEncoder.encode(newPassword));
    }

    /** Saves the interface language the user picked (ignored if it isn't a supported one). */
    @Transactional
    public void updatePreferredLanguage(Long userId, String language) {
        SupportedLanguage.fromCode(language).ifPresent(lang -> userRepository.findById(userId)
                .ifPresent(user -> user.setPreferredLanguage(lang.getCode())));
    }

    private static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }
}
