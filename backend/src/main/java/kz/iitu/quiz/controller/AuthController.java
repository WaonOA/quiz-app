package kz.iitu.quiz.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import kz.iitu.quiz.config.AppUserDetails;
import kz.iitu.quiz.dto.RegisterForm;
import kz.iitu.quiz.exception.FormValidationException;
import kz.iitu.quiz.i18n.SupportedLanguage;
import org.springframework.context.i18n.LocaleContextHolder;
import kz.iitu.quiz.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;

@Controller
@RequiredArgsConstructor
public class AuthController {

    private final UserService userService;
    private final SecurityContextRepository securityContextRepository;

    @GetMapping("/")
    public String home() {
        return "redirect:/dashboard";
    }

    @GetMapping("/login")
    public String login(Authentication authentication, Model model) {
        if (isLoggedIn(authentication)) {
            return "redirect:/dashboard";
        }
        model.addAttribute("mode", "login");
        model.addAttribute("registerForm", new RegisterForm());
        return "auth";
    }

    @GetMapping("/register")
    public String registerPage(Authentication authentication, Model model) {
        if (isLoggedIn(authentication)) {
            return "redirect:/dashboard";
        }
        model.addAttribute("mode", "register");
        model.addAttribute("registerForm", new RegisterForm());
        return "auth";
    }

    @PostMapping("/register")
    public String register(@Valid @ModelAttribute("registerForm") RegisterForm form, BindingResult result,
                           Model model, HttpServletRequest request, HttpServletResponse response) {
        model.addAttribute("mode", "register");
        if (result.hasErrors()) {
            return "auth";
        }
        AppUserDetails principal;
        try {
            // The language the user registered in becomes their saved interface language.
            principal = userService.register(form, SupportedLanguage.of(LocaleContextHolder.getLocale()).getCode());
        } catch (FormValidationException e) {
            for (FormValidationException.FieldMessage error : e.getErrors()) {
                if (error.field() != null) {
                    result.rejectValue(error.field(), error.code(), error.args(), error.code());
                } else {
                    result.reject(error.code(), error.args(), error.code());
                }
            }
            return "auth";
        }

        // Automatic login after registration.
        if (request.getSession(false) != null) {
            request.changeSessionId();
        }
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities()));
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);
        return "redirect:/dashboard";
    }

    private static boolean isLoggedIn(Authentication authentication) {
        return authentication != null && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken);
    }
}
