package kz.iitu.quiz.security;

import kz.iitu.quiz.config.AppUserDetails;
import kz.iitu.quiz.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;

/**
 * Turns a verified access token into the same principal the pages use ({@link AppUserDetails}), so
 * {@code @AuthenticationPrincipal AppUserDetails} works in API controllers and the STOMP principal name is the email.
 * Deliberately not a bean: a {@code Converter} bean would also be registered as a Spring MVC converter.
 */
@RequiredArgsConstructor
public class JwtUserConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final UserRepository userRepository;

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        Long id;
        try {
            id = Long.valueOf(jwt.getSubject());
        } catch (NumberFormatException e) {
            throw new InvalidBearerTokenException(InvalidTokenException.CODE);
        }
        AppUserDetails user = userRepository.findById(id).map(AppUserDetails::new)
                .orElseThrow(() -> new InvalidBearerTokenException(InvalidTokenException.CODE));
        return UsernamePasswordAuthenticationToken.authenticated(user, jwt, user.getAuthorities());
    }
}
