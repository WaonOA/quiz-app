package kz.iitu.quiz.config;

import kz.iitu.quiz.i18n.AppLocaleResolver;
import kz.iitu.quiz.i18n.LanguageChangeInterceptor;
import kz.iitu.quiz.service.UserService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.validation.Validator;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Interface language: {@code lang} cookie → {@code Accept-Language} → Russian; {@code ?lang=ru|kk|en} switches it.
 * Bean Validation messages ({@code {validation.title.required}}) come from the same {@code i18n/messages*} files.
 */
@Configuration
public class I18nConfig implements WebMvcConfigurer {

    private final MessageSource messageSource;
    private final ObjectProvider<UserService> userService;

    public I18nConfig(MessageSource messageSource, ObjectProvider<UserService> userService) {
        this.messageSource = messageSource;
        this.userService = userService;
    }

    /** The bean name must be "localeResolver" — that is the name DispatcherServlet looks up. */
    @Bean
    public LocaleResolver localeResolver() {
        return new AppLocaleResolver();
    }

    @Bean
    public LocalValidatorFactoryBean validator() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.setValidationMessageSource(messageSource);
        return validator;
    }

    @Override
    public Validator getValidator() {
        return validator();
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new LanguageChangeInterceptor(userService));
    }
}
