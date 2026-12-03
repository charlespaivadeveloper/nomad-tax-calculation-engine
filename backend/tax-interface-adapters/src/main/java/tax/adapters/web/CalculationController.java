package tax.adapters.web;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import tax.domain.model.DomainException;
import tax.domain.model.ErrorCode;
import tax.usecases.port.CalculateTaxUseCase;
import tax.usecases.port.GetCalculationUseCase;
import tax.usecases.port.ReplayCalculationUseCase;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/v1/tax-calculations")
public final class CalculationController {

    private final CalculateTaxUseCase calculateTaxUseCase;
    private final GetCalculationUseCase getCalculationUseCase;
    private final ReplayCalculationUseCase replayCalculationUseCase;
    private final CalculationRequestMapper requestMapper;
    private final CalculationResponseMapper responseMapper;

    public CalculationController(
            CalculateTaxUseCase calculateTaxUseCase,
            GetCalculationUseCase getCalculationUseCase,
            ReplayCalculationUseCase replayCalculationUseCase,
            CalculationRequestMapper requestMapper,
            CalculationResponseMapper responseMapper) {
        this.calculateTaxUseCase  = calculateTaxUseCase;
        this.getCalculationUseCase = getCalculationUseCase;
        this.replayCalculationUseCase = replayCalculationUseCase;
        this.requestMapper  = requestMapper;
        this.responseMapper = responseMapper;
    }

    @PostMapping
    public ResponseEntity<CalculationResponse> calculate(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @RequestHeader(value = "X-Correlation-ID", required = false) String correlationId,
            @Valid @RequestBody CalculationRequest request,
            @AuthenticationPrincipal Jwt jwt) {

        UUID tenantId = extractTenantId(jwt);
        var input     = requestMapper.toInput(request, tenantId, idempotencyKey);
        var result    = calculateTaxUseCase.calculate(input);
        var response  = responseMapper.toResponse(result);

        return ResponseEntity
                .created(URI.create("/v1/tax-calculations/" + result.calculationId()))
                .header("X-Correlation-ID", resolveCorrelationId(correlationId))
                .body(response);
    }

    @GetMapping("/{id}")
    public ResponseEntity<CalculationResponse> getById(
            @PathVariable UUID id,
            @RequestHeader(value = "X-Correlation-ID", required = false) String correlationId,
            @AuthenticationPrincipal Jwt jwt) {

        UUID tenantId = extractTenantId(jwt);
        var result    = getCalculationUseCase.getById(id, tenantId);
        var response  = responseMapper.toResponse(result);

        return ResponseEntity.ok()
                .header("X-Correlation-ID", resolveCorrelationId(correlationId))
                .body(response);
    }

    @PostMapping("/{id}/replays")
    public ResponseEntity<ReplayResponse> replay(
            @PathVariable UUID id,
            @RequestHeader(value = "X-Correlation-ID", required = false) String correlationId,
            @AuthenticationPrincipal Jwt jwt) {

        UUID tenantId = extractTenantId(jwt);
        var result    = replayCalculationUseCase.replay(id, tenantId);
        var response  = responseMapper.toReplayResponse(result);

        return ResponseEntity.ok()
                .header("X-Correlation-ID", resolveCorrelationId(correlationId))
                .body(response);
    }

    private UUID extractTenantId(Jwt jwt) {
        String claim = jwt.getClaimAsString("tenant_id");
        if (claim == null) {
            throw new DomainException(ErrorCode.TENANT_NOT_FOUND, "tenant_id claim absent from JWT");
        }
        try {
            return UUID.fromString(claim);
        } catch (IllegalArgumentException e) {
            throw new DomainException(ErrorCode.TENANT_NOT_FOUND, "tenant_id claim is not a valid UUID");
        }
    }

    private String resolveCorrelationId(String requested) {
        return requested != null ? requested : UUID.randomUUID().toString();
    }
}
