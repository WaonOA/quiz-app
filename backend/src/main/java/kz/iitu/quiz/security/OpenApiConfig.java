package kz.iitu.quiz.security;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Swagger UI: log in with POST /api/v1/auth/login, then "Authorize" with the access token. */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI quizOpenApi() {
        return new OpenAPI()
                .info(new Info().title("!Quiz API").version("v1")
                        .description("REST API for the web and mobile clients. Errors: {status, code, args, fieldErrors}; "
                                + "codes are message keys translated by the client. Live: STOMP at /ws-api with "
                                + "'Authorization: Bearer <token>' in the CONNECT frame."))
                .components(new Components().addSecuritySchemes("bearerAuth",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
    }
}
