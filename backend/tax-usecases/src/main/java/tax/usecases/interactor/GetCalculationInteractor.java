package tax.usecases.interactor;

import tax.domain.model.DomainException;
import tax.domain.model.ErrorCode;
import tax.usecases.boundary.CalculationResult;
import tax.usecases.gateway.CalculationResultGateway;
import tax.usecases.port.GetCalculationUseCase;

import java.util.UUID;

import static java.util.Objects.requireNonNull;

public final class GetCalculationInteractor implements GetCalculationUseCase {

    private final CalculationResultGateway resultGateway;

    public GetCalculationInteractor(CalculationResultGateway resultGateway) {
        this.resultGateway = requireNonNull(resultGateway, "resultGateway");
    }

    @Override
    public CalculationResult getById(UUID calculationId, UUID tenantId) throws DomainException {
        requireNonNull(calculationId, "calculationId must not be null");
        requireNonNull(tenantId, "tenantId must not be null");

        return resultGateway.findById(calculationId, tenantId)
                .orElseThrow(() -> new DomainException(
                        ErrorCode.CALCULATION_NOT_FOUND,
                        "Calculation " + calculationId + " not found for tenant " + tenantId));
    }
}
