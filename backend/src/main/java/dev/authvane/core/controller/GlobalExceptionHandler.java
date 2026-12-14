package dev.authvane.core.controller;

import dev.authvane.core.dto.TokenRequest;
import jakarta.servlet.http.HttpServletRequest;
import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@Slf4j
@RestControllerAdvice
@RequiredArgsConstructor
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private final ProblemDetailsFactory problemDetailsFactory;

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ProblemDetail> handleApiException(
            ApiException ex, HttpServletRequest request) {
        ErrorCode errorCode = ex.getErrorCode();
        ProblemDetail problem = problemDetailsFactory.create(errorCode, ex.getMessage());

        if (ex.getProperties() != null && !ex.getProperties().isEmpty()) {
            ex.getProperties().forEach(problem::setProperty);
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PROBLEM_JSON);

        return new ResponseEntity<>(problem, headers, errorCode.getHttpStatus());
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {

        ErrorCode errorCode = ErrorCode.VALIDATION_FAILED;
        ProblemDetail problem =
                problemDetailsFactory.create(errorCode, "Validation failed for one or more fields");

        Map<String, String> fieldErrors = new HashMap<>();
        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.put(fieldError.getField(), fieldError.getDefaultMessage());
        }
        problem.setProperty("errors", fieldErrors);

        HttpHeaders problemHeaders = new HttpHeaders();
        problemHeaders.setContentType(MediaType.APPLICATION_PROBLEM_JSON);

        return new ResponseEntity<>(problem, problemHeaders, HttpStatus.BAD_REQUEST);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        if (isUnsupportedTokenGrantType(ex)) {
            ErrorCode errorCode = ErrorCode.UNSUPPORTED_GRANT_TYPE;
            ProblemDetail problem =
                    problemDetailsFactory.create(errorCode, "Unsupported or missing grantType");
            HttpHeaders problemHeaders = new HttpHeaders();
            problemHeaders.setContentType(MediaType.APPLICATION_PROBLEM_JSON);
            return new ResponseEntity<>(problem, problemHeaders, HttpStatus.BAD_REQUEST);
        }
        return super.handleHttpMessageNotReadable(ex, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMediaTypeNotSupported(
            HttpMediaTypeNotSupportedException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        String detail = "Unsupported Content-Type. Expected application/json.";
        if (request instanceof ServletWebRequest servletRequest) {
            String uri = servletRequest.getRequest().getRequestURI();
            if (uri != null && uri.matches("^/v1/[^/]+/auth/token$")) {
                detail = "Send the token request as JSON (Content-Type: application/json).";
            }
        }

        ProblemDetail problem =
                problemDetailsFactory.create(ErrorCode.UNSUPPORTED_MEDIA_TYPE, detail);

        HttpHeaders problemHeaders = new HttpHeaders();
        problemHeaders.setContentType(MediaType.APPLICATION_PROBLEM_JSON);

        return new ResponseEntity<>(problem, problemHeaders, HttpStatus.UNSUPPORTED_MEDIA_TYPE);
    }

    private boolean isUnsupportedTokenGrantType(HttpMessageNotReadableException ex) {
        Throwable current = ex;
        while (current != null) {
            if (current instanceof com.fasterxml.jackson.databind.exc.InvalidTypeIdException itie) {
                if (itie.getBaseType() != null
                        && TokenRequest.class.isAssignableFrom(itie.getBaseType().getRawClass())) {
                    return true;
                }
            } else if ("InvalidTypeIdException".equals(current.getClass().getSimpleName())) {
                String msg = current.getMessage();
                if (msg != null
                        && (msg.contains("grantType")
                                || msg.contains(TokenRequest.class.getName()))) {
                    return true;
                }
            }
            current = current.getCause();
        }
        return false;
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ProblemDetail> handleAccessDenied(AccessDeniedException ex) {
        ErrorCode errorCode = ErrorCode.FORBIDDEN;
        ProblemDetail problem =
                problemDetailsFactory.create(errorCode, "Access to this resource is forbidden");

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        return new ResponseEntity<>(problem, headers, HttpStatus.FORBIDDEN);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ProblemDetail> handleAuthentication(AuthenticationException ex) {
        ErrorCode errorCode = ErrorCode.UNAUTHORIZED;
        ProblemDetail problem =
                problemDetailsFactory.create(
                        errorCode, "Authentication is required or the access token is invalid");

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        return new ResponseEntity<>(problem, headers, HttpStatus.UNAUTHORIZED);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleUnexpectedException(Exception ex) {
        log.error("Unhandled unexpected exception occurred", ex);

        ErrorCode errorCode = ErrorCode.INTERNAL_ERROR;
        ProblemDetail problem =
                problemDetailsFactory.create(errorCode, "An internal server error occurred");

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        return new ResponseEntity<>(problem, headers, HttpStatus.INTERNAL_SERVER_ERROR);
    }
}
