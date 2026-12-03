package tax.usecases.interactor;

import tax.domain.calculation.TaxCalculationService;
import tax.domain.hash.CanonicalHashUtil;
import tax.domain.model.*;
import tax.usecases.boundary.CalculationResult;
import tax.usecases.boundary.TaxOperationInput;
import tax.usecases.gateway.CalculationResultGateway;
import tax.usecases.port.CalculateTaxUseCase;
import tax.usecases.service.RuleResolutionResult;
import tax.usecases.service.RuleResolutionService;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import static java.util.Objects.requireNonNull;

public final class CalculateTaxInteractor implements CalculateTaxUseCase {

    private final RuleResolutionService resolutionService;
    private final TaxCalculationService calculationService;
    private final CalculationResultGateway resultGateway;
    private final String engineVersion;

    public CalculateTaxInteractor(RuleResolutionService resolutionService,
                                   TaxCalculationService calculationService,
                                   CalculationResultGateway resultGateway,
                                   String engineVersion) {
        this.resolutionService = requireNonNull(resolutionService, "resolutionService");
        this.calculationService = requireNonNull(calculationService, "calculationService");
        this.resultGateway = requireNonNull(resultGateway, "resultGateway");
        if (engineVersion == null || engineVersion.isBlank())
            throw new IllegalArgumentException("engineVersion must not be blank");
        this.engineVersion = engineVersion;
    }

    @Override
    public CalculationResult calculate(TaxOperationInput input) throws DomainException {
        requireNonNull(input, "input must not be null");

        var correlationId = UUID.randomUUID();
        var resolution = resolutionService.resolve(input, correlationId);

        return switch (resolution) {
            case RuleResolutionResult.Failure f ->
                    throw new DomainException(f.error().code(), f.error().detail());
            case RuleResolutionResult.Success s -> {
                var calc = calculationService.calculate(input.taxableBase(), input.currency(), s.snapshots());
                var ruleVersionId = deriveRuleVersionId(s.snapshots());
                var inputHash = computeInputHash(input);
                var calculationId = UUID.randomUUID();

                var result = CalculationResult.builder()
                        .calculationId(calculationId)
                        .status(CalculationStatus.CALCULATED)
                        .currency(input.currency())
                        .components(calc.components())
                        .totalTax(calc.totalTax())
                        .ruleVersionId(ruleVersionId)
                        .engineVersion(engineVersion)
                        .simulationContext(input.simulationContext())
                        .inputCanonicalHash(inputHash)
                        .build();

                resultGateway.save(result, input.tenantId());
                yield result;
            }
        };
    }

    private UUID deriveRuleVersionId(List<TaxRuleSnapshot> snapshots) {
        var sortedIds = snapshots.stream()
                .map(s -> s.id().toString())
                .sorted()
                .collect(Collectors.joining(","));
        return UUID.nameUUIDFromBytes(sortedIds.getBytes(StandardCharsets.UTF_8));
    }

    private String computeInputHash(TaxOperationInput input) {
        return CanonicalHashUtil.computeInputHash(
                input.classificationCode().value(),
                input.currency().name(),
                input.operationDate().toString(),
                input.operationId().value(),
                input.simulationContext().name(),
                input.taxableBase().toPlainString(),
                input.tenantId().toString());
    }
}
