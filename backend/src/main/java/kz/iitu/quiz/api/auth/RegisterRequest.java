package kz.iitu.quiz.api.auth;

import kz.iitu.quiz.dto.RegisterForm;
import lombok.Getter;
import lombok.Setter;

/** Registration form fields (same validation as the page) plus the client's current interface language. */
@Getter
@Setter
public class RegisterRequest extends RegisterForm {

    private String language;
}
