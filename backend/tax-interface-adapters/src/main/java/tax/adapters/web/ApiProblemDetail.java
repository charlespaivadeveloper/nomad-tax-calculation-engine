package tax.adapters.web;

import lombok.Builder;
import tax.domain.model.ErrorCode;

@Builder
public record ApiProblemDetail(
        String type,
        String title,
        int status,
        String detail,
        String code,
        String correlationId
) {
    private static final String TYPE_BASE = "https://errors.nomad-tax.example/";

    static ApiProblemDetail of(ErrorCode errorCode, int httpStatus, String detail, String correlationId) {
        return ApiProblemDetail.builder()
                .type(TYPE_BASE + errorCode.name())
                .title(titleFor(errorCode))
                .status(httpStatus)
                .detail(detail)
                .code(errorCode.name())
                .correlationId(correlationId)
                .build();
    }

    private static String titleFor(ErrorCode code) {
        return switch (code) {
            case VALIDATION_ERROR       -> "Validation Error";
            case RULE_NOT_FOUND         -> "Rule Not Found";
            case RULE_AMBIGUOUS         -> "Rule Ambiguous";
            case DEPENDENCY_UNAVAILABLE -> "Dependency Unavailable";
            case TENANT_NOT_FOUND       -> "Tenant Not Found";
            case CALCULATION_NOT_FOUND  -> "Calculation Not Found";
            case IDEMPOTENCY_CONFLICT   -> "Idempotency Conflict";
            case UNAUTHENTICATED        -> "Unauthenticated";
        };
    }
}
