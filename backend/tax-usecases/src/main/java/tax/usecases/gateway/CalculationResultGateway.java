package tax.usecases.gateway;

import tax.usecases.boundary.CalculationResult;

import java.util.Optional;
import java.util.UUID;

public interface CalculationResultGateway {

    void save(CalculationResult result, UUID tenantId);

    Optional<CalculationResult> findById(UUID calculationId, UUID tenantId);
}
