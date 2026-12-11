package kz.iitu.quiz.service;

import kz.iitu.quiz.config.AppUserDetails;
import kz.iitu.quiz.dto.RegisterForm;
import kz.iitu.quiz.entity.User;
import kz.iitu.quiz.exception.FormValidationException;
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
