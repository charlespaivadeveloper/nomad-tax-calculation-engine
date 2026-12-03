package tax.adapters.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import tax.domain.model.DomainException;
import tax.domain.model.ErrorCode;

import java.util.Optional;
import java.util.UUID;

@RestControllerAdvice
public final class ApiErrorHandler {

    @ExceptionHandler(DomainException.class)
    public ResponseEntity<ApiProblemDetail> handleDomain(DomainException ex, HttpServletRequest req) {
        HttpStatus status = statusFor(ex.code());
        return problem(ex.code(), status.value(), ex.detail(), correlationFrom(req));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiProblemDetail> handleValidation(
            MethodArgumentNotValidException ex, HttpServletRequest req) {
        String detail = Optional.ofNullable(ex.getBindingResult().getFieldError())
                .map(FieldError::getDefaultMessage)
                .orElse("request validation failed");
        return problem(ErrorCode.VALIDATION_ERROR, 400, detail, correlationFrom(req));
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<ApiProblemDetail> handleMissingHeader(
            MissingRequestHeaderException ex, HttpServletRequest req) {
        return problem(ErrorCode.VALIDATION_ERROR, 400,
                "required header missing: " + ex.getHeaderName(), correlationFrom(req));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiProblemDetail> handleUnreadable(
            HttpMessageNotReadableException ex, HttpServletRequest req) {
        return problem(ErrorCode.VALIDATION_ERROR, 400,
                "request body is unreadable or contains unrecognised fields", correlationFrom(req));
    }

    private ResponseEntity<ApiProblemDetail> problem(
            ErrorCode code, int httpStatus, String detail, String correlationId) {
        return ResponseEntity.status(httpStatus)
                .contentType(MediaType.parseMediaType("application/problem+json"))
                .header("X-Correlation-ID", correlationId)
                .body(ApiProblemDetail.of(code, httpStatus, detail, correlationId));
    }

    private HttpStatus statusFor(ErrorCode code) {
        return switch (code) {
            case VALIDATION_ERROR       -> HttpStatus.BAD_REQUEST;
            case RULE_NOT_FOUND         -> HttpStatus.UNPROCESSABLE_ENTITY;
            case RULE_AMBIGUOUS         -> HttpStatus.CONFLICT;
            case IDEMPOTENCY_CONFLICT   -> HttpStatus.CONFLICT;
            case DEPENDENCY_UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
            case TENANT_NOT_FOUND       -> HttpStatus.FORBIDDEN;
            case CALCULATION_NOT_FOUND  -> HttpStatus.NOT_FOUND;
            case UNAUTHENTICATED        -> HttpStatus.UNAUTHORIZED;
        };
    }

    private String correlationFrom(HttpServletRequest req) {
        String v = req.getHeader("X-Correlation-ID");
        return v != null ? v : UUID.randomUUID().toString();
    }
}
