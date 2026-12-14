package dev.authvane.core.dto;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Documented
@Constraint(validatedBy = RedirectUriValidator.class)
@Target({
    ElementType.METHOD,
    ElementType.FIELD,
    ElementType.ANNOTATION_TYPE,
    ElementType.PARAMETER,
    ElementType.TYPE_USE
})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidRedirectUri {

    String message() default
            "Invalid redirect URI. Must be an absolute HTTPS URI (or http://localhost / http://127.0.0.1), without a fragment, and at most 2000 characters.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
